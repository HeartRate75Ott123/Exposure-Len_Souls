package com.plumejade.lensouls.client.itemoutline;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 第一人称手持物描边顶点分流（Tee）捕获器（借鉴 ItemGlintRelight 的零重渲染思路）。
 * <p>
 * 在原版 {@code ItemRenderer.render} 渲染物品的同时，把顶点顺手分流一份到可复用的原生缓冲中，
 * 并同步累加 3D AABB 包围盒，实现：
 * <ul>
 *   <li>物品模型 / 自定义 ISTER / GeckoLib 动画只跑一次，不再递归调用 {@code itemRenderer.render}；</li>
 *   <li>手部渲染期间零 FBO 切换，全部延迟到合成阶段一次性回放；</li>
 *   <li>跳过附魔 glint 层，减少无效 draw call；</li>
 *   <li>跨帧复用 {@link ByteBufferBuilder}（仅 {@code clear()} 复位写指针），零每帧原生内存泄漏；</li>
 *   <li>顺带得到精确 3D 包围盒，用于投影屏幕空间局部四边形裁剪。</li>
 * </ul>
 */
final class ItemOutlineMaskCapture {

    /** 单个 RenderType 初始缓冲大小（64 KiB，按需自动扩容） */
    private static final int INITIAL_BUFFER_BYTES = 65536;
    /** 防止某些模组每帧生成动态 RenderType 导致缓冲表无限增长 */
    private static final int MAX_CACHED_RENDER_TYPES = 32;

    private ItemOutlineMaskCapture() {
    }

    /** 判断是否为附魔 glint 层（对物品轮廓剪影毫无帮助，直接跳过不进 mask） */
    static boolean isGlintRenderType(RenderType type) {
        return type == RenderType.glint()
                || type == RenderType.glintTranslucent()
                || type == RenderType.entityGlint()
                || type == RenderType.entityGlintDirect()
                || type == RenderType.armorEntityGlint();
    }

    /**
     * 包装原版 {@link MultiBufferSource}：对非 glint 层返回 {@link TeeVertexConsumer}，
     * 同时写入原版目标与本帧的 {@link MaskSource}。
     */
    static final class TeeBufferSource implements MultiBufferSource {
        private final MultiBufferSource original;
        private final MaskSource maskSource;

        TeeBufferSource(MultiBufferSource original, MaskSource maskSource) {
            this.original = original;
            this.maskSource = maskSource;
        }

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            VertexConsumer real = original.getBuffer(renderType);
            if (isGlintRenderType(renderType)) {
                return real;
            }
            return new TeeVertexConsumer(real, maskSource.getBuffer(renderType), maskSource);
        }
    }

    /**
     * 可跨帧复用的单手顶点收集器 + 3D 包围盒记录器。
     */
    static final class MaskSource {
        private final Map<RenderType, ByteBufferBuilder> buffers = new LinkedHashMap<>();
        private final Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        boolean hasBounds = false;

        void recordVertex(float x, float y, float z) {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) return;
            if (x < minX) minX = x;
            if (y < minY) minY = y;
            if (z < minZ) minZ = z;
            if (x > maxX) maxX = x;
            if (y > maxY) maxY = y;
            if (z > maxZ) maxZ = z;
            hasBounds = true;
        }

        VertexConsumer getBuffer(RenderType renderType) {
            BufferBuilder builder = builders.get(renderType);
            if (builder == null) {
                ByteBufferBuilder raw = buffers.computeIfAbsent(
                        renderType, k -> new ByteBufferBuilder(INITIAL_BUFFER_BYTES));
                builder = new BufferBuilder(raw, renderType.mode(), renderType.format());
                builders.put(renderType, builder);
            }
            return builder;
        }

        boolean isEmpty() {
            return builders.isEmpty();
        }

        /**
         * 将本帧捕获的所有顶点一次性回放到 {@code maskTarget}。
         * 每次 {@code setupRenderState()} 后强制重新绑定 {@code maskTarget}，
         * 避免 Fabulous 图形模式下 {@code ITEM_ENTITY_TARGET} 把 FBO 切走。
         */
        void drawInto(RenderTarget maskTarget) {
            try {
                for (Map.Entry<RenderType, BufferBuilder> entry : builders.entrySet()) {
                    MeshData meshData = entry.getValue().build();
                    if (meshData == null) continue;
                    RenderType type = entry.getKey();
                    boolean drawn = false;
                    try {
                        type.setupRenderState();
                        try {
                            maskTarget.bindWrite(false);
                            BufferUploader.drawWithShader(meshData);
                            drawn = true;
                        } finally {
                            type.clearRenderState();
                        }
                    } finally {
                        if (!drawn) {
                            meshData.close();
                        }
                    }
                }
            } finally {
                clearFrame();
            }
        }

        /** 清空本帧数据并复位所有原生缓冲写指针（不释放、不重新分配） */
        void clearFrame() {
            // 若有未 build 的 builder（例如本帧被取消合成），先复位对应原生缓冲
            builders.clear();
            minX = Float.POSITIVE_INFINITY;
            minY = Float.POSITIVE_INFINITY;
            minZ = Float.POSITIVE_INFINITY;
            maxX = Float.NEGATIVE_INFINITY;
            maxY = Float.NEGATIVE_INFINITY;
            maxZ = Float.NEGATIVE_INFINITY;
            hasBounds = false;

            if (buffers.size() > MAX_CACHED_RENDER_TYPES) {
                for (ByteBufferBuilder raw : buffers.values()) {
                    raw.close();
                }
                buffers.clear();
            } else {
                for (ByteBufferBuilder raw : buffers.values()) {
                    raw.clear();
                }
            }
        }

        void closeBuffers() {
            builders.clear();
            for (ByteBufferBuilder raw : buffers.values()) {
                raw.close();
            }
            buffers.clear();
            minX = Float.POSITIVE_INFINITY;
            minY = Float.POSITIVE_INFINITY;
            minZ = Float.POSITIVE_INFINITY;
            maxX = Float.NEGATIVE_INFINITY;
            maxY = Float.NEGATIVE_INFINITY;
            maxZ = Float.NEGATIVE_INFINITY;
            hasBounds = false;
        }
    }

    /**
     * 双路写入的 {@link VertexConsumer}：把全部 6 个核心顶点属性同步转发到原版与 mask 缓冲，
     * 并在 {@link #addVertex(float, float, float)} 顺手更新 3D 包围盒。
     */
    private static final class TeeVertexConsumer implements VertexConsumer {
        private final VertexConsumer real;
        private final VertexConsumer mask;
        private final MaskSource bounds;

        TeeVertexConsumer(VertexConsumer real, VertexConsumer mask, MaskSource bounds) {
            this.real = real;
            this.mask = mask;
            this.bounds = bounds;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            real.addVertex(x, y, z);
            mask.addVertex(x, y, z);
            bounds.recordVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            real.setColor(red, green, blue, alpha);
            mask.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            real.setUv(u, v);
            mask.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            real.setUv1(u, v);
            mask.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            real.setUv2(u, v);
            mask.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            real.setNormal(x, y, z);
            mask.setNormal(x, y, z);
            return this;
        }
    }
}

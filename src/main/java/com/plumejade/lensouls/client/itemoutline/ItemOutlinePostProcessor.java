package com.plumejade.lensouls.client.itemoutline;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * 第一人称手持物描边：Tee 顶点分流捕获 + 延迟 mask 回放 + 屏幕包围盒局部合成。
 * <p>
 * 流程（借鉴 ItemGlintRelight 的零重渲染与局部裁剪架构）：
 * <ol>
 *   <li>帧首（{@code GameRenderer.render} HEAD）：{@link #beginFrame()} 复位双手的捕获状态与缓冲指针；</li>
 *   <li>手部渲染时（{@code ItemRenderer.render} HEAD）：{@link #wrapBufferSource} 用
 *       {@link ItemOutlineMaskCapture.TeeBufferSource} 包装原版 {@link MultiBufferSource}，
 *       物品只渲染一次、手部渲染期间零 FBO 切换，同时顺手记录 3D AABB 与当时的投影/视图矩阵；</li>
 *   <li>合成阶段（{@code RenderGuiEvent.Pre}，Iris 后处理已结束、HUD 之前）：
 *       一次性切到 {@code maskTarget} 清屏并回放捕获的几何体，再把 3D AABB 投影为紧密的屏幕空间矩形，
 *       仅在物品周围的局部四边形上运行环形采样描边着色器，跳过 75%~90% 的屏幕空白区域。</li>
 * </ol>
 */
public class ItemOutlinePostProcessor {

    private static final HandCapture MAIN_HAND = new HandCapture();
    private static final HandCapture OFF_HAND = new HandCapture();

    private static RenderTarget maskTarget;

    private static int outlineRgb = 0;
    private static int outlineRadius = 6;

    /** 复用临时对象，避免每帧 GC 分配 */
    private static final Matrix4f TMP_MVP = new Matrix4f();
    private static final Vector4f TMP_CORNER = new Vector4f();
    private static final Matrix4f IDENTITY_PROJ = new Matrix4f();
    private static final ScreenRect RECT_MAIN = new ScreenRect();
    private static final ScreenRect RECT_OFF = new ScreenRect();

    /** 单手捕获槽（可跨帧复用） */
    private static final class HandCapture {
        final ItemOutlineMaskCapture.MaskSource maskSource = new ItemOutlineMaskCapture.MaskSource();
        final Matrix4f projection = new Matrix4f();
        final Matrix4f modelView = new Matrix4f();
        boolean active = false;

        void reset() {
            active = false;
            maskSource.clearFrame();
        }
    }

    /** 屏幕空间像素矩形 [x0, y0) ~ [x1, y1) */
    private static final class ScreenRect {
        float x0, y0, x1, y1;
        boolean valid;

        void set(float x0, float y0, float x1, float y1) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.valid = x1 > x0 && y1 > y0;
        }

        void invalidate() {
            this.valid = false;
        }

        boolean overlaps(ScreenRect other) {
            return this.valid && other.valid
                    && this.x0 < other.x1 && this.x1 > other.x0
                    && this.y0 < other.y1 && this.y1 > other.y0;
        }
    }

    /** 由 {@code GameRendererFrameEndMixin} 在 {@code GameRenderer.render} HEAD 调用 */
    public static void beginFrame() {
        MAIN_HAND.reset();
        OFF_HAND.reset();
    }

    private static void ensureTarget(RenderTarget main) {
        if (maskTarget == null) {
            maskTarget = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            maskTarget.setFilterMode(GL11.GL_LINEAR);
        } else if (maskTarget.width != main.width || maskTarget.height != main.height) {
            maskTarget.resize(main.width, main.height, Minecraft.ON_OSX);
            maskTarget.setFilterMode(GL11.GL_LINEAR);
        }
    }

    /**
     * 由 {@code ItemRendererOutlineMixin} 在 {@code ItemRenderer.render} HEAD 以 {@code @ModifyVariable} 调用。
     * 非第一人称或未激活 BOSS 镜魂时直接原样返回 {@code original}，零额外开销。
     */
    public static MultiBufferSource wrapBufferSource(MultiBufferSource original,
                                                     ItemStack stack,
                                                     ItemDisplayContext context) {
        if (original == null || original instanceof ItemOutlineMaskCapture.TeeBufferSource) {
            return original;
        }
        ItemOutlineData data = ItemOutlineDispatcher.getOutline(stack, context);
        if (data == null) {
            return original;
        }

        HandCapture capture = (context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) ? OFF_HAND : MAIN_HAND;
        if (!capture.active) {
            capture.active = true;
            capture.projection.set(RenderSystem.getProjectionMatrix());
            capture.modelView.set(RenderSystem.getModelViewMatrix());
        }
        outlineRgb = data.rgb();
        outlineRadius = data.radiusPixels();

        return new ItemOutlineMaskCapture.TeeBufferSource(original, capture.maskSource);
    }

    /** 由 {@code ItemOutlineCompatEvents} 在 {@code RenderGuiEvent.Pre} 调用 */
    public static void composite(Minecraft mc, RenderTarget main) {
        boolean hasMain = MAIN_HAND.active && !MAIN_HAND.maskSource.isEmpty();
        boolean hasOff = OFF_HAND.active && !OFF_HAND.maskSource.isEmpty();
        if (!hasMain && !hasOff) {
            return;
        }

        var shader = ItemOutlineShaders.itemCompositeShader;
        if (shader == null) {
            beginFrame();
            return;
        }

        ensureTarget(main);
        if (maskTarget == null) {
            beginFrame();
            return;
        }

        // 1. 先根据 3D AABB 投影计算屏幕局部矩形（在 drawInto 清空 maskSource 之前计算）
        float pad = outlineRadius + 4.0f;
        if (hasMain) {
            projectBounds(MAIN_HAND, main.width, main.height, pad, RECT_MAIN);
        } else {
            RECT_MAIN.invalidate();
        }
        if (hasOff) {
            projectBounds(OFF_HAND, main.width, main.height, pad, RECT_OFF);
        } else {
            RECT_OFF.invalidate();
        }

        // 2. 一次性绑定 maskTarget、清屏并回放捕获的手持物几何体
        replayMaskPass(hasMain, hasOff);

        if (!RECT_MAIN.valid && !RECT_OFF.valid) {
            main.bindWrite(true);
            return;
        }

        // 3. 切回主目标，仅在物品周围的局部四边形上跑环形采样描边着色器
        main.bindWrite(true);

        RenderSystem.setShader(() -> shader);
        shader.setSampler("DiffuseSampler", maskTarget.getColorTextureId());

        float r = ((outlineRgb >> 16) & 0xFF) / 255f;
        float g = ((outlineRgb >> 8) & 0xFF) / 255f;
        float b = (outlineRgb & 0xFF) / 255f;
        var color = shader.getUniform("OutlineColor");
        var width = shader.getUniform("OutlineWidth");
        var screenSize = shader.getUniform("ScreenSize");
        if (color != null) color.set(r, g, b);
        if (width != null) width.set((float) outlineRadius);
        if (screenSize != null) screenSize.set((float) main.width, (float) main.height);

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(IDENTITY_PROJ, VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.identity();
        RenderSystem.applyModelViewMatrix();

        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            var bs = mc.renderBuffers().bufferSource();
            var consumer = bs.getBuffer(ItemOutlineRenderTypes.ITEM_OUTLINE_QUAD);

            if (RECT_MAIN.valid && RECT_OFF.valid) {
                if (RECT_MAIN.overlaps(RECT_OFF)) {
                    // 双手包围盒重叠时合并为单个并集矩形，避免重叠区域双重半透明叠加
                    emitRectQuad(consumer,
                            Math.min(RECT_MAIN.x0, RECT_OFF.x0),
                            Math.min(RECT_MAIN.y0, RECT_OFF.y0),
                            Math.max(RECT_MAIN.x1, RECT_OFF.x1),
                            Math.max(RECT_MAIN.y1, RECT_OFF.y1),
                            main.width, main.height);
                } else {
                    emitRectQuad(consumer, RECT_MAIN.x0, RECT_MAIN.y0, RECT_MAIN.x1, RECT_MAIN.y1, main.width, main.height);
                    emitRectQuad(consumer, RECT_OFF.x0, RECT_OFF.y0, RECT_OFF.x1, RECT_OFF.y1, main.width, main.height);
                }
            } else if (RECT_MAIN.valid) {
                emitRectQuad(consumer, RECT_MAIN.x0, RECT_MAIN.y0, RECT_MAIN.x1, RECT_MAIN.y1, main.width, main.height);
            } else {
                emitRectQuad(consumer, RECT_OFF.x0, RECT_OFF.y0, RECT_OFF.x1, RECT_OFF.y1, main.width, main.height);
            }

            bs.endBatch(ItemOutlineRenderTypes.ITEM_OUTLINE_QUAD);
            RenderSystem.disableBlend();
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    /** 将本帧捕获的主/副手顶点以原始手部矩阵回放到 maskTarget */
    private static void replayMaskPass(boolean hasMain, boolean hasOff) {
        RenderSystem.backupProjectionMatrix();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();

        try {
            maskTarget.bindWrite(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            maskTarget.setClearColor(0f, 0f, 0f, 0f);
            maskTarget.clear(Minecraft.ON_OSX);

            if (hasMain) {
                replayHand(MAIN_HAND, modelViewStack);
            }
            if (hasOff) {
                replayHand(OFF_HAND, modelViewStack);
            }
        } finally {
            MAIN_HAND.active = false;
            OFF_HAND.active = false;
            MAIN_HAND.maskSource.clearFrame();
            OFF_HAND.maskSource.clearFrame();
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void replayHand(HandCapture capture, Matrix4fStack modelViewStack) {
        RenderSystem.setProjectionMatrix(capture.projection, VertexSorting.DISTANCE_TO_ORIGIN);
        modelViewStack.set(capture.modelView);
        RenderSystem.applyModelViewMatrix();
        capture.maskSource.drawInto(maskTarget);
    }

    /**
     * 将 3D AABB 的 8 个角点经 {@code projection * modelView} 投影到屏幕像素矩形，并按描边宽度外扩。
     * 若任一角点穿过或紧贴近裁剪面（{@code w <= 1e-4}），安全回退到全屏矩形以避免近距挥砍裁切。
     */
    private static void projectBounds(HandCapture capture, int width, int height, float pad, ScreenRect out) {
        ItemOutlineMaskCapture.MaskSource src = capture.maskSource;
        if (!src.hasBounds) {
            out.set(0f, 0f, width, height);
            return;
        }

        TMP_MVP.set(capture.projection).mul(capture.modelView);

        float minNdcX = Float.POSITIVE_INFINITY;
        float minNdcY = Float.POSITIVE_INFINITY;
        float maxNdcX = Float.NEGATIVE_INFINITY;
        float maxNdcY = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < 8; i++) {
            float cx = ((i & 1) == 0) ? src.minX : src.maxX;
            float cy = ((i & 2) == 0) ? src.minY : src.maxY;
            float cz = ((i & 4) == 0) ? src.minZ : src.maxZ;
            TMP_CORNER.set(cx, cy, cz, 1.0f).mul(TMP_MVP);
            if (TMP_CORNER.w <= 1e-4f) {
                out.set(0f, 0f, width, height);
                return;
            }
            float invW = 1.0f / TMP_CORNER.w;
            float ndcX = TMP_CORNER.x * invW;
            float ndcY = TMP_CORNER.y * invW;
            if (ndcX < minNdcX) minNdcX = ndcX;
            if (ndcY < minNdcY) minNdcY = ndcY;
            if (ndcX > maxNdcX) maxNdcX = ndcX;
            if (ndcY > maxNdcY) maxNdcY = ndcY;
        }

        float x0 = Math.max(0f, (minNdcX * 0.5f + 0.5f) * width - pad);
        float y0 = Math.max(0f, (minNdcY * 0.5f + 0.5f) * height - pad);
        float x1 = Math.min(width, (maxNdcX * 0.5f + 0.5f) * width + pad);
        float y1 = Math.min(height, (maxNdcY * 0.5f + 0.5f) * height + pad);
        out.set(x0, y0, x1, y1);
    }

    /** 按屏幕像素矩形输出 NDC + UV 严格对齐的局部四边形 */
    private static void emitRectQuad(VertexConsumer consumer,
                                     float px0, float py0, float px1, float py1,
                                     int width, int height) {
        float u0 = px0 / width;
        float v0 = py0 / height;
        float u1 = px1 / width;
        float v1 = py1 / height;
        float x0 = u0 * 2.0f - 1.0f;
        float y0 = v0 * 2.0f - 1.0f;
        float x1 = u1 * 2.0f - 1.0f;
        float y1 = v1 * 2.0f - 1.0f;
        consumer.addVertex(x0, y0, 0f).setUv(u0, v0);
        consumer.addVertex(x1, y0, 0f).setUv(u1, v0);
        consumer.addVertex(x1, y1, 0f).setUv(u1, v1);
        consumer.addVertex(x0, y1, 0f).setUv(u0, v1);
    }

    public static void clear() {
        MAIN_HAND.active = false;
        MAIN_HAND.maskSource.closeBuffers();
        OFF_HAND.active = false;
        OFF_HAND.maskSource.closeBuffers();
        RenderTarget target = maskTarget;
        maskTarget = null;
        if (target != null) {
            if (RenderSystem.isOnRenderThread()) {
                target.destroyBuffers();
            } else {
                RenderSystem.recordRenderCall(target::destroyBuffers);
            }
        }
    }
}

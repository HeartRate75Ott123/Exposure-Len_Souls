package com.plumejade.lensouls.jicanggui.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.jicanggui.client.vfx.JicangguiWorldVfx;
import com.plumejade.lensouls.jicanggui.entity.DelayedHazardEntity;
import com.plumejade.lensouls.jicanggui.entity.FakeDebrisEntity;
import com.plumejade.lensouls.jicanggui.entity.FireProjectileEntity;
import com.plumejade.lensouls.jicanggui.entity.IceSpikeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 辅助实体程序化 3D 渲染器集合：
 * <ul>
 *   <li>{@link IceSpikeRenderer}：3D 多棱发光极光冰刺（双层晶芯+外晶锥 + 破土弹性伸展动画）；</li>
 *   <li>{@link FireProjectileRenderer}：炽焰灼白核心 + 熔岩橙红棱面火球；</li>
 *   <li>{@link DebrisRenderer}：采样真实 {@code BlockState} 旋转坠落的无损碎石；</li>
 *   <li>{@link NoopRenderer}：延时判定实体占位渲染（由 GLSL 法阵与 Photon 2 火柱负责视觉）。</li>
 * </ul>
 */
public final class JicangguiAuxRenderers {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private JicangguiAuxRenderers() {
    }

    /**
     * 冰刺专用单通道发光 RenderType：
     * 沿用 {@code RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER} 保留 Iris Bloom 极光发光，
     * 开启 {@code COLOR_DEPTH_WRITE + CULL} 阻挡光影体积云穿透与背面重影，
     * 关闭 {@code sortOnUpload} 消除移动时相交晶面动态跳序轻颤，同时保持原版/Sodium 单批次合批性能。
     */
    private static final class IceRenderTypes extends RenderType {
        private IceRenderTypes() {
            super("", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {});
        }

        static final RenderType ICE_SPIKE_EMISSIVE = create(
                "lensouls_ice_spike_emissive",
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setOverlayState(OVERLAY)
                        .createCompositeState(false)
        );

        /**
         * 火球专用 HDR 自发光 RenderType：
         * 走 {@code RENDERTYPE_BEACON_BEAM_SHADER}（{@link DefaultVertexFormat#BLOCK}）映射到 Iris {@code gbuffers_beaconbeam}，
         * 在 Complementary/Bliss 等光影中稳定写入高动态发光通道并保留深度写遮挡体积云。
         */
        static final RenderType FIRE_PROJECTILE_EMISSIVE = create(
                "lensouls_fire_projectile_emissive",
                DefaultVertexFormat.BLOCK,
                VertexFormat.Mode.QUADS,
                1536,
                false,
                false,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_BEACON_BEAM_SHADER)
                        .setTextureState(new TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(false)
        );
    }

    /** 供「朝之核」复用的火球同款 HDR 自发光管线（Iris {@code gbuffers_beaconbeam} + 真实 Bloom + 深度挡云）。 */
    public static RenderType dawnCoreEmissive() {
        return IceRenderTypes.FIRE_PROJECTILE_EMISSIVE;
    }

    // ------------------------------------------------------------------
    //  3D 破土极光冰刺渲染器（主刺 + 2 根斜生副晶，单通道合批 + 预计算六棱查找表零三角函数开销）
    // ------------------------------------------------------------------
    public static final class IceSpikeRenderer extends EntityRenderer<IceSpikeEntity> {
        /** 光影模式下的亮度柔化系数（非光影固定 1.0，光影下统一乘此系数以缓和 Iris Bloom 泛光过亮）。 */
        private static final float SHADER_BRIGHTNESS_SCALE = 0.70F;

        private static final int HEX_SIDES = 6;
        private static final float[] HEX_COS = new float[HEX_SIDES + 1];
        private static final float[] HEX_SIN = new float[HEX_SIDES + 1];
        private static final float[] HEX_MID_COS = new float[HEX_SIDES];
        private static final float[] HEX_MID_SIN = new float[HEX_SIDES];

        static {
            for (int i = 0; i <= HEX_SIDES; i++) {
                double a = Math.PI * 2.0D * i / HEX_SIDES;
                HEX_COS[i] = (float) Math.cos(a);
                HEX_SIN[i] = (float) Math.sin(a);
            }
            for (int i = 0; i < HEX_SIDES; i++) {
                double aMid = Math.PI * (2.0D * i + 1.0D) / HEX_SIDES;
                HEX_MID_COS[i] = (float) Math.cos(aMid);
                HEX_MID_SIN[i] = (float) Math.sin(aMid);
            }
        }

        public IceSpikeRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(IceSpikeEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
            float prog = entity.getEruptProgress(partialTick);
            if (prog <= 0.01F) return;

            float s = entity.getSpikeScale();
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
            float tilt = entity.getTiltDeg();
            if (Math.abs(tilt) > 0.01F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(tilt));
            }
            poseStack.scale(s, s * prog, s);

            // 单通道统一提交：全部冰刺共享一个缓冲区无中途 flush 断批；先绘晶核再包覆外晶与副刺
            // 光影激活时仅对最终 RGB 乘柔化系数，保持管线、深度写入与合批完全一致
            float brightness = IrisCompat.isShadersActive() ? SHADER_BRIGHTNESS_SCALE : 1.0F;
            VertexConsumer vc = buffer.getBuffer(IceRenderTypes.ICE_SPIKE_EMISSIVE);
            if (entity.isCageCrystal()) {
                // 投技冰牢专用修长冰晶尖枪：仅收窄形态与去掉厚重侧副刺，颜色与不透明度与常态冰刺完全一致，确保光影下辉光强度一致
                drawCrystalSpike(poseStack, vc, 0.14F, 2.35F, 0.95F, 1.00F, 1.00F, 0.95F, brightness);
                drawCrystalSpike(poseStack, vc, 0.28F, 2.80F, 0.28F, 0.90F, 1.00F, 0.78F, brightness);
            } else {
                drawCrystalSpike(poseStack, vc, 0.22F, 2.25F, 0.95F, 1.00F, 1.00F, 0.95F, brightness);
                drawCrystalSpike(poseStack, vc, 0.44F, 2.75F, 0.28F, 0.90F, 1.00F, 0.78F, brightness);

                // 斜生冰簇副刺 1 & 2
                poseStack.pushPose();
                poseStack.translate(0.28F, 0.0F, 0.14F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(-22.0F));
                drawCrystalSpike(poseStack, vc, 0.24F, 1.45F, 0.35F, 0.95F, 1.00F, 0.75F, brightness);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.translate(-0.24F, 0.0F, -0.18F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(18.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(-16.0F));
                drawCrystalSpike(poseStack, vc, 0.22F, 1.25F, 0.18F, 0.72F, 1.00F, 0.75F, brightness);
                poseStack.popPose();
            }

            poseStack.popPose();
        }

        private static void drawCrystalSpike(PoseStack ps, VertexConsumer vc, float baseR, float height,
                                             float r, float g, float b, float a, float brightness) {
            PoseStack.Pose pose = ps.last();
            float midY = height * 0.28F;
            float midR = baseR * 0.85F;
            float slopeH = height - midY;
            float slopeLen = Mth.sqrt(midR * midR + slopeH * slopeH);
            float tipNy = slopeLen > 1.0E-4F ? (midR / slopeLen) : 0.25F;
            float tipNr = slopeLen > 1.0E-4F ? (slopeH / slopeLen) : 0.96F;

            for (int i = 0; i < HEX_SIDES; i++) {
                float c0 = HEX_COS[i], s0 = HEX_SIN[i];
                float c1 = HEX_COS[i + 1], s1 = HEX_SIN[i + 1];
                float nx = HEX_MID_COS[i];
                float nz = HEX_MID_SIN[i];

                float bx0 = c0 * baseR, bz0 = s0 * baseR;
                float bx1 = c1 * baseR, bz1 = s1 * baseR;
                float mx0 = c0 * midR, mz0 = s0 * midR;
                float mx1 = c1 * midR, mz1 = s1 * midR;
                float shade = (i & 1) == 0 ? 0.82F : 1.00F;

                // 外向 CCW 绕序（配合 CULL 剔除背面 + COLOR_DEPTH_WRITE 写入深度缓冲）
                quadLit(vc, pose, bx0, 0, bz0, mx0, midY, mz0, mx1, midY, mz1, bx1, 0, bz1,
                        r * shade * brightness, g * shade * brightness, b * brightness, a,
                        LightTexture.FULL_BRIGHT, nx, 0.12F, nz);
                quadLit(vc, pose, mx0, midY, mz0, 0, height, 0, 0, height, 0, mx1, midY, mz1,
                        Math.min(1.0F, r * shade + 0.15F) * brightness,
                        Math.min(1.0F, g * shade + 0.12F) * brightness,
                        brightness, a,
                        LightTexture.FULL_BRIGHT, nx * tipNr, tipNy, nz * tipNr);
            }
        }

        private static void quadLit(VertexConsumer vc, PoseStack.Pose pose,
                                    float x0, float y0, float z0,
                                    float x1, float y1, float z1,
                                    float x2, float y2, float z2,
                                    float x3, float y3, float z3,
                                    float r, float g, float b, float a,
                                    int light, float nx, float ny, float nz) {
            Matrix4f m = pose.pose();
            vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
            vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
            vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
            vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }

        @Override
        public ResourceLocation getTextureLocation(IceSpikeEntity entity) {
            return WHITE_TEX;
        }
    }

    // ------------------------------------------------------------------
    //  炽焰火弹 / 迫击陨炎渲染器（沿飞行切线定向的流线型火梭 + 实时世界尾迹 + 迫击炽环）
    // ------------------------------------------------------------------
    public static final class FireProjectileRenderer extends EntityRenderer<FireProjectileEntity> {
        public FireProjectileRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(FireProjectileEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
            boolean mortar = entity.isMortar();
            double ix = Mth.lerp(partialTick, entity.xo, entity.getX());
            double iy = Mth.lerp(partialTick, entity.yo, entity.getY()) + 0.26D;
            double iz = Mth.lerp(partialTick, entity.zo, entity.getZ());
            JicangguiWorldVfx.submitProjectileSample(entity.getId(), new Vec3(ix, iy, iz), mortar);

            Vec3 vel = entity.getRenderVelocity();
            double horiz = Math.hypot(vel.x, vel.z);
            float yawRad = (float) Math.atan2(vel.x, vel.z);
            float pitchRad = (float) (-Math.atan2(vel.y, Math.max(1.0E-5D, horiz)));
            float rollDeg = (entity.tickCount + partialTick) * (mortar ? 16.0F : 24.0F);
            float s = mortar ? 0.65F : 0.42F;

            poseStack.pushPose();
            poseStack.translate(0.0F, 0.26F, 0.0F);
            poseStack.mulPose(Axis.YP.rotation(yawRad));
            poseStack.mulPose(Axis.XP.rotation(pitchRad));

            // 使用信标光束发光管线（Iris 映射 gbuffers_beaconbeam，全色彩 HDR 泛光 + 深度写入挡体积云）；
            // 先绘内层灼白炽核，再绘外层半透烈焰流星壳，最后绘双面旋转星环，避免深度剔除遮挡炽核；
            // 所有 alpha 维持 >= 0.54F，避开 Complementary < 0.5 的 Bayer 抖动镂空分支
            boolean shaders = IrisCompat.isShadersActive();
            VertexConsumer vc = buffer.getBuffer(IceRenderTypes.FIRE_PROJECTILE_EMISSIVE);

            // 1. 内层灼白金黄炽核（先写入核心深度）
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(-rollDeg * 0.65F));
            drawCometSpindle(poseStack.last().pose(), vc, s * 0.54F, s * 0.85F, s * (mortar ? 1.68F : 1.52F),
                    1.00F, 0.96F, 0.78F, 0.98F);
            poseStack.popPose();

            // 2. 外层螺旋烈焰流星壳（前圆后尖，包覆内层炽核并写入外轮廓深度挡云）
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(rollDeg));
            if (shaders) {
                drawCometSpindle(poseStack.last().pose(), vc, s * 0.96F, s * 1.10F, s * (mortar ? 2.55F : 2.35F),
                        1.00F, 0.56F, 0.14F, 0.66F);
            } else {
                drawCometSpindle(poseStack.last().pose(), vc, s * 0.96F, s * 1.10F, s * (mortar ? 2.55F : 2.35F),
                        1.00F, 0.40F, 0.06F, 0.78F);
            }
            poseStack.popPose();

            // 3. 迫击陨炎专属：双交叉高速旋转炽焰星环（双面绕序兼容 CULL，上下视角皆可见且不穿云）
            if (mortar) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotationDegrees(38.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(rollDeg * 1.4F));
                if (shaders) {
                    drawFlameRing(poseStack.last().pose(), vc, s * 1.05F, s * 1.38F, 1.00F, 0.68F, 0.20F, 0.74F);
                } else {
                    drawFlameRing(poseStack.last().pose(), vc, s * 1.05F, s * 1.38F, 1.00F, 0.62F, 0.14F, 0.78F);
                }
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotationDegrees(-38.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(-rollDeg * 1.1F));
                if (shaders) {
                    drawFlameRing(poseStack.last().pose(), vc, s * 0.88F, s * 1.18F, 1.00F, 0.92F, 0.54F, 0.68F);
                } else {
                    drawFlameRing(poseStack.last().pose(), vc, s * 0.88F, s * 1.18F, 1.00F, 0.88F, 0.45F, 0.72F);
                }
                poseStack.popPose();
            }

            poseStack.popPose();
        }

        private static void drawCometSpindle(Matrix4f m, VertexConsumer vc, float rad, float frontLen, float tailLen,
                                             float cr, float cg, float cb, float ca) {
            int sides = 6;
            for (int i = 0; i < sides; i++) {
                double a0 = Math.PI * 2.0D * i / sides;
                double a1 = Math.PI * 2.0D * (i + 1) / sides;
                float x0 = (float) (Math.cos(a0) * rad), y0 = (float) (Math.sin(a0) * rad);
                float x1 = (float) (Math.cos(a1) * rad), y1 = (float) (Math.sin(a1) * rad);
                float shade = 0.88F + 0.12F * (i % 2);
                // 前端炽热箭头（朝向 +Z 飞行方向）
                quadEmissive(vc, m,
                        x0, y0, 0.0F,
                        x1, y1, 0.0F,
                        0.0F, 0.0F, frontLen,
                        0.0F, 0.0F, frontLen,
                        Math.min(1.0F, cr * shade + 0.08F), Math.min(1.0F, cg * shade + 0.12F), cb, ca);
                // 后端修长火梭尾椎（朝向 -Z 拖尾方向，保持足够暖色亮度与 >=0.54F Alpha）
                quadEmissive(vc, m,
                        x1, y1, 0.0F,
                        x0, y0, 0.0F,
                        0.0F, 0.0F, -tailLen,
                        0.0F, 0.0F, -tailLen,
                        cr * 0.90F, cg * 0.62F, cb * 0.55F, Math.max(0.54F, ca * 0.80F));
            }
        }

        private static void drawFlameRing(Matrix4f m, VertexConsumer vc, float innerR, float outerR,
                                          float cr, float cg, float cb, float ca) {
            int segs = 14;
            for (int i = 0; i < segs; i++) {
                double a0 = Math.PI * 2.0D * i / segs;
                double a1 = Math.PI * 2.0D * (i + 1) / segs;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                // 顶面与底面双面绕序，配合 CULL + COLOR_DEPTH_WRITE 确保上下视角均可见且不穿云
                quadEmissive(vc, m,
                        c0 * innerR, 0.0F, s0 * innerR,
                        c0 * outerR, 0.0F, s0 * outerR,
                        c1 * outerR, 0.0F, s1 * outerR,
                        c1 * innerR, 0.0F, s1 * innerR,
                        cr, cg, cb, ca);
                quadEmissive(vc, m,
                        c0 * innerR, 0.0F, s0 * innerR,
                        c1 * innerR, 0.0F, s1 * innerR,
                        c1 * outerR, 0.0F, s1 * outerR,
                        c0 * outerR, 0.0F, s0 * outerR,
                        cr, cg, cb, ca);
            }
        }

        @Override
        public ResourceLocation getTextureLocation(FireProjectileEntity entity) {
            return WHITE_TEX;
        }
    }

    // ------------------------------------------------------------------
    //  无损地表假方块碎石渲染器
    // ------------------------------------------------------------------
    public static final class DebrisRenderer extends EntityRenderer<FakeDebrisEntity> {
        public DebrisRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(FakeDebrisEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
            float scale = entity.getScale(partialTick);
            if (scale <= 0.02F) return;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(entity.rotYaw + entity.spinYaw * partialTick));
            poseStack.mulPose(Axis.XP.rotationDegrees(entity.rotPitch + entity.spinPitch * partialTick));
            poseStack.mulPose(Axis.ZP.rotationDegrees(entity.rotRoll + entity.spinRoll * partialTick));
            poseStack.scale(scale, scale, scale);
            poseStack.translate(-0.5D, -0.5D, -0.5D);
            BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
            dispatcher.renderSingleBlock(entity.getBlockState(), poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(FakeDebrisEntity entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    // ------------------------------------------------------------------
    //  占位空渲染器（延时判定区由 GLSL 与 Photon 2 绘制）
    // ------------------------------------------------------------------
    public static final class NoopRenderer<T extends Entity> extends EntityRenderer<T> {
        public NoopRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return WHITE_TEX;
        }
    }

    private static void quadEmissive(VertexConsumer vc, Matrix4f m,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float x3, float y3, float z3,
                                     float r, float g, float b, float a) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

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
     * 冰刺专用半透明发光 RenderType：沿用 {@code RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER} 以写入 Iris Bloom 发光层，
     * 同时开启 {@code COLOR_DEPTH_WRITE} 与背面剔除（{@code CULL}），确保写入 {@code depthtex0} 深度缓冲，
     * 彻底解决部分光影体积云与地平线雾穿透冰刺的问题。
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
                true,
                true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setOverlayState(OVERLAY)
                        .createCompositeState(false)
        );
    }

    // ------------------------------------------------------------------
    //  3D 破土极光冰刺渲染器（主刺 + 2 根斜生副晶，写入 Iris 发光层 + 深度缓冲防光影云层穿透）
    // ------------------------------------------------------------------
    public static final class IceSpikeRenderer extends EntityRenderer<IceSpikeEntity> {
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
            poseStack.scale(s, s * prog, s);

            // 按当前是否开启 Iris 光影自动分流（支持游戏内热切换）：
            // - 光影模式：使用开启 COLOR_DEPTH_WRITE 的发光半透明管线（防体积云穿透）+ 压低亮度防 Bloom 死白；
            // - 非光影模式：完全保留初版高透亮极光冰晶配色与质感
            if (IrisCompat.isShadersActive()) {
                VertexConsumer vc = buffer.getBuffer(IceRenderTypes.ICE_SPIKE_EMISSIVE);
                // 先绘内层极光晶芯（可控青蓝发光核心，R<=0.28 绝不白曝）
                drawCrystalSpike(poseStack, vc, 0.20F, 2.15F, 0.18F, 0.60F, 0.78F, 0.84F, true, true);
                // 再包覆外层深冰蓝六棱主刺（外表面离镜头更近，自然叠加在内芯之上并写入 depthtex0 遮挡光影云层）
                drawCrystalSpike(poseStack, vc, 0.44F, 2.75F, 0.06F, 0.36F, 0.56F, 0.70F, false, true);

                poseStack.pushPose();
                poseStack.translate(0.28F, 0.0F, 0.14F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(-22.0F));
                drawCrystalSpike(poseStack, vc, 0.24F, 1.45F, 0.07F, 0.38F, 0.58F, 0.68F, false, true);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.translate(-0.24F, 0.0F, -0.18F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(18.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(-16.0F));
                drawCrystalSpike(poseStack, vc, 0.22F, 1.25F, 0.04F, 0.28F, 0.48F, 0.68F, false, true);
                poseStack.popPose();
            } else {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
                // 外层冰青六棱锥主刺（初版清透高亮度）
                drawCrystalSpike(poseStack, vc, 0.44F, 2.75F, 0.28F, 0.90F, 1.00F, 0.78F, false, false);
                // 内层纯白晶核
                drawCrystalSpike(poseStack, vc, 0.22F, 2.25F, 0.95F, 1.00F, 1.00F, 0.95F, true, false);

                poseStack.pushPose();
                poseStack.translate(0.28F, 0.0F, 0.14F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(-22.0F));
                drawCrystalSpike(poseStack, vc, 0.24F, 1.45F, 0.35F, 0.95F, 1.00F, 0.75F, false, false);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.translate(-0.24F, 0.0F, -0.18F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(18.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(-16.0F));
                drawCrystalSpike(poseStack, vc, 0.22F, 1.25F, 0.18F, 0.72F, 1.00F, 0.75F, false, false);
                poseStack.popPose();
            }

            poseStack.popPose();
        }

        private static void drawCrystalSpike(PoseStack ps, VertexConsumer vc, float baseR, float height,
                                             float r, float g, float b, float a, boolean core, boolean shadersActive) {
            PoseStack.Pose pose = ps.last();
            int sides = 6;
            float midY = height * 0.28F;
            float midR = baseR * 0.85F;
            float slopeH = height - midY;
            float slopeLen = Mth.sqrt(midR * midR + slopeH * slopeH);
            float tipNy = slopeLen > 1.0E-4F ? (midR / slopeLen) : 0.25F;
            float tipNr = slopeLen > 1.0E-4F ? (slopeH / slopeLen) : 0.96F;

            for (int i = 0; i < sides; i++) {
                double a0 = Math.PI * 2.0D * i / sides;
                double a1 = Math.PI * 2.0D * (i + 1) / sides;
                double aMid = 0.5D * (a0 + a1);
                float nx = (float) Math.cos(aMid);
                float nz = (float) Math.sin(aMid);

                float bx0 = (float) (Math.cos(a0) * baseR), bz0 = (float) (Math.sin(a0) * baseR);
                float bx1 = (float) (Math.cos(a1) * baseR), bz1 = (float) (Math.sin(a1) * baseR);
                float mx0 = (float) (Math.cos(a0) * midR), mz0 = (float) (Math.sin(a0) * midR);
                float mx1 = (float) (Math.cos(a1) * midR), mz1 = (float) (Math.sin(a1) * midR);

                if (shadersActive) {
                    // 光影路径：增强相邻晶面明暗对比 + 严控红通道 + 外向 CCW 绕序配合 CULL/深度写入
                    float shade = 0.72F + 0.28F * (i % 2);
                    float tipR = core ? Math.min(0.32F, r * shade + 0.08F) : Math.min(0.16F, r * shade + 0.05F);
                    float tipG = core ? Math.min(0.74F, g * shade + 0.10F) : Math.min(0.52F, g * shade + 0.10F);
                    float tipB = core ? Math.min(0.88F, b + 0.08F) : Math.min(0.70F, b + 0.10F);
                    quadLit(vc, pose, bx0, 0, bz0, mx0, midY, mz0, mx1, midY, mz1, bx1, 0, bz1,
                            r * shade * 0.85F, g * shade * 0.88F, b * 0.92F, a, LightTexture.FULL_BRIGHT, nx, 0.12F, nz);
                    quadLit(vc, pose, mx0, midY, mz0, 0, height, 0, 0, height, 0, mx1, midY, mz1,
                            tipR, tipG, tipB, Math.min(0.92F, a + 0.04F), LightTexture.FULL_BRIGHT, nx * tipNr, tipNy, nz * tipNr);
                } else {
                    // 非光影路径：完全还原初版清透亮白冰晶视觉
                    float shade = 0.82F + 0.18F * (i % 2);
                    quadEmissive(vc, pose.pose(), bx0, 0, bz0, bx1, 0, bz1, mx1, midY, mz1, mx0, midY, mz0,
                            r * shade, g * shade, b, a);
                    quadEmissive(vc, pose.pose(), mx0, midY, mz0, mx1, midY, mz1, 0, height, 0, 0, height, 0,
                            Math.min(1.0F, r * shade + 0.15F), Math.min(1.0F, g * shade + 0.12F), 1.0F, a);
                }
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

            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));

            // 外层螺旋烈焰流星壳（前圆后尖）
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(rollDeg));
            drawCometSpindle(poseStack.last().pose(), vc, s * 0.96F, s * 1.10F, s * (mortar ? 2.55F : 2.35F),
                    1.00F, 0.38F, 0.05F, 0.80F);
            poseStack.popPose();

            // 内层灼白金黄炽核
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(-rollDeg * 0.65F));
            drawCometSpindle(poseStack.last().pose(), vc, s * 0.52F, s * 0.82F, s * (mortar ? 1.65F : 1.50F),
                    1.00F, 0.97F, 0.74F, 0.98F);
            poseStack.popPose();

            // 迫击陨炎专属：双交叉高速旋转炽焰星环，高空识别度拉满
            if (mortar) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotationDegrees(38.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(rollDeg * 1.4F));
                drawFlameRing(poseStack.last().pose(), vc, s * 1.05F, s * 1.38F, 1.00F, 0.62F, 0.14F, 0.78F);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotationDegrees(-38.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(-rollDeg * 1.1F));
                drawFlameRing(poseStack.last().pose(), vc, s * 0.88F, s * 1.18F, 1.00F, 0.88F, 0.45F, 0.72F);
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
                // 后端修长火梭尾椎（朝向 -Z 拖尾方向）
                quadEmissive(vc, m,
                        x1, y1, 0.0F,
                        x0, y0, 0.0F,
                        0.0F, 0.0F, -tailLen,
                        0.0F, 0.0F, -tailLen,
                        cr * 0.85F, cg * 0.55F, cb * 0.5F, ca * 0.72F);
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
                quadEmissive(vc, m,
                        c0 * innerR, 0.0F, s0 * innerR,
                        c0 * outerR, 0.0F, s0 * outerR,
                        c1 * outerR, 0.0F, s1 * outerR,
                        c1 * innerR, 0.0F, s1 * innerR,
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
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

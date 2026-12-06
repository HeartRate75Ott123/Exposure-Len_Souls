package com.plumejade.lensouls.jicanggui.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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

    // ------------------------------------------------------------------
    //  3D 破土极光冰刺渲染器（主刺 + 2 根斜生副晶，双通道：半透明冰晶棱面 + 低强度 Iris 自发光层）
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
            int blockL = LightTexture.block(packedLight);
            int skyL = LightTexture.sky(packedLight);
            int bodyLight = LightTexture.pack(Math.max(blockL, 7), Math.max(skyL, 7));

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
            poseStack.scale(s, s * prog, s);

            // 通道 1：标准半透明冰晶棱面（真实法线 + 冰蓝渐变，确保光影与非光影下都有清晰立体晶棱）
            VertexConsumer bodyVc = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            drawCrystalSpike(poseStack, bodyVc, 0.44F, 2.75F, 0.16F, 0.66F, 0.92F, 0.64F, bodyLight, false);

            poseStack.pushPose();
            poseStack.translate(0.28F, 0.0F, 0.14F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(-22.0F));
            drawCrystalSpike(poseStack, bodyVc, 0.24F, 1.45F, 0.20F, 0.72F, 0.94F, 0.62F, bodyLight, false);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.translate(-0.24F, 0.0F, -0.18F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(18.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(-16.0F));
            drawCrystalSpike(poseStack, bodyVc, 0.22F, 1.25F, 0.14F, 0.58F, 0.90F, 0.62F, bodyLight, false);
            poseStack.popPose();

            // 通道 2：低强度 RenderType.eyes 加色发光层（写入 Iris gbuffers_spidereyes 发光层，压低 RGB 防 Bloom 过曝发白，
            //        保留通透极光青蓝光晕；非光影下同样平滑叠加出晶亮内芯与冰尖微光）
            VertexConsumer glowVc = buffer.getBuffer(RenderType.eyes(WHITE_TEX));
            // 发光内芯（核心青蓝辉光，压低红通道避免光影泛白）
            drawCrystalSpike(poseStack, glowVc, 0.22F, 2.25F, 0.09F, 0.36F, 0.50F, 0.80F, LightTexture.FULL_BRIGHT, true);
            // 外棱极轻极光覆辉
            drawCrystalSpike(poseStack, glowVc, 0.445F, 2.76F, 0.025F, 0.11F, 0.18F, 0.55F, LightTexture.FULL_BRIGHT, true);

            poseStack.pushPose();
            poseStack.translate(0.28F, 0.0F, 0.14F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(-22.0F));
            drawCrystalSpike(poseStack, glowVc, 0.243F, 1.46F, 0.03F, 0.13F, 0.20F, 0.55F, LightTexture.FULL_BRIGHT, true);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.translate(-0.24F, 0.0F, -0.18F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(18.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(-16.0F));
            drawCrystalSpike(poseStack, glowVc, 0.223F, 1.26F, 0.025F, 0.10F, 0.18F, 0.55F, LightTexture.FULL_BRIGHT, true);
            poseStack.popPose();

            poseStack.popPose();
        }

        private static void drawCrystalSpike(PoseStack ps, VertexConsumer vc, float baseR, float height,
                                             float r, float g, float b, float a, int light, boolean emissivePass) {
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
                float shade = 0.82F + 0.16F * (i % 2);

                float tipR = emissivePass ? Math.min(0.32F, r * shade * 1.45F) : Math.min(0.76F, r * shade + 0.12F);
                float tipG = emissivePass ? Math.min(0.62F, g * shade * 1.32F) : Math.min(0.92F, g * shade + 0.10F);
                float tipB = emissivePass ? Math.min(0.76F, b * 1.25F) : Math.min(0.98F, b + 0.04F);

                // 底座梯形面
                quadLit(vc, pose, bx0, 0, bz0, bx1, 0, bz1, mx1, midY, mz1, mx0, midY, mz0,
                        r * shade * 0.88F, g * shade * 0.90F, b * 0.95F, a, light, nx, 0.12F, nz);
                // 尖锥面
                quadLit(vc, pose, mx0, midY, mz0, mx1, midY, mz1, 0, height, 0, 0, height, 0,
                        tipR, tipG, tipB, a, light, nx * tipNr, tipNy, nz * tipNr);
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

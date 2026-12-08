package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBoltEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 文镜全部辅助/召唤实体零美术资产渲染器：
 * <ul>
 *   <li>{@link PhantomWolfRenderer}：幽灵流光狼（直接复用原版狼模型骨骼 + 高饱和青蓝半透明流光层 + 内部金白体素机械骨骼条）</li>
 *   <li>{@link WenJingDroneRenderer}：棱镜无人机 / 护盾发生器 / 供能节点 / 三阶段六翼（纯程序高饱和黑金青蓝体素建模）</li>
 *   <li>{@link WenJingBoltRenderer}：双层套壳高饱和体素光弹</li>
 *   <li>{@link NoopRenderer}：弹幕控制器 &amp; 延时判定区（统一在 AFTER_LEVEL 批处理渲染）</li>
 * </ul>
 */
public final class WenJingSubRenderers {

    private static final ResourceLocation WHITE_TEX = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private WenJingSubRenderers() {
    }

    // ------------------------------------------------------------------
    //  1. 幽灵流光狼渲染器（原版狼模型 + 同源青蓝流光 + 内部金白机械骨骼条）
    // ------------------------------------------------------------------
    public static final class PhantomWolfRenderer extends EntityRenderer<PhantomWolfEntity> {

        private final ModelPart wolfRoot;

        public PhantomWolfRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
            this.wolfRoot = ctx.bakeLayer(ModelLayers.WOLF);
            this.shadowRadius = 0.0F;
        }

        @Override
        public void render(PhantomWolfEntity entity, float entityYaw, float partialTick, PoseStack ps,
                           MultiBufferSource buf, int packedLight) {
            ps.pushPose();
            float yaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));

            // 1. 先绘制内部极简金/白体素机械骨骼条（无需任何贴图，体现生物改造感）
            VertexConsumer lineVc = buf.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
            int boneCol = entity.getWolfState() == PhantomWolfEntity.STATE_CHARGE ? 0xFFF0FFFF : 0xEEFFD426;
            drawBox(lineVc, ps.last().pose(), -0.06F, 0.36F, -0.45F, 0.06F, 0.46F, 0.40F, boneCol); // 脊椎骨条
            for (float z = -0.25F; z <= 0.25F; z += 0.22F) {
                drawBox(lineVc, ps.last().pose(), -0.20F, 0.30F, z - 0.03F, 0.20F, 0.44F, z + 0.03F, boneCol); // 机械肋骨
            }

            // 2. 再套壳渲染原版狼模型（青蓝高饱和半透明流光，与季沧癸瞬身特效同源风格）
            ps.scale(-1.0F, -1.0F, 1.0F);
            ps.translate(0.0F, -1.501F, 0.0F);

            float limbSwing = entity.walkAnimation.position(partialTick);
            float limbAmt = entity.walkAnimation.speed(partialTick);
            float age = entity.tickCount + partialTick;
            // 原版 WolfModel 局部姿势驱动
            ModelPart root = wolfRoot;
            // 手动摆动四肢保证独立实体也有自然奔跑姿态
            float swing = Mth.cos(limbSwing * 0.6662F) * 1.4F * limbAmt;
            if (root.hasChild("right_hind_leg")) root.getChild("right_hind_leg").xRot = swing;
            if (root.hasChild("left_hind_leg")) root.getChild("left_hind_leg").xRot = -swing;
            if (root.hasChild("right_front_leg")) root.getChild("right_front_leg").xRot = -swing;
            if (root.hasChild("left_front_leg")) root.getChild("left_front_leg").xRot = swing;

            int wolfState = entity.getWolfState();
            int bodyArgb;
            if (wolfState == PhantomWolfEntity.STATE_CHARGE) {
                // 0.5s 蓄力高光提示：高频电光白青脉冲
                float pulse = 0.5F + 0.5F * Mth.sin(age * 1.8F);
                int r = (int) (140 + 115 * pulse);
                int g = 255;
                int b = 255;
                bodyArgb = (0xCC << 24) | (r << 16) | (g << 8) | b;
            } else if (wolfState == PhantomWolfEntity.STATE_LUNGE) {
                bodyArgb = 0xDD40FFFF;
            } else {
                bodyArgb = entity.isEnhanced() ? 0xB800F5FF : 0xA800E8FF;
            }

            VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
            root.render(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, bodyArgb);

            // 3. 外扩 1.08x 极薄青蓝轮廓壳（Toon Rim，增强剪影辨识度）
            ps.scale(1.08F, 1.08F, 1.08F);
            root.render(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0x3800F0FF);

            ps.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(PhantomWolfEntity entity) {
            return WHITE_TEX;
        }
    }

    // ------------------------------------------------------------------
    //  2. 独立浮游无人机 / 护盾发生器 / 供能节点 / 三阶段六翼渲染器
    // ------------------------------------------------------------------
    public static final class WenJingDroneRenderer extends EntityRenderer<WenJingDroneEntity> {

        public WenJingDroneRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
            this.shadowRadius = 0.0F;
        }

        @Override
        public void render(WenJingDroneEntity entity, float entityYaw, float partialTick, PoseStack ps,
                           MultiBufferSource buf, int packedLight) {
            float age = entity.tickCount + partialTick;
            int variant = entity.getVariant();
            boolean hurtFlash = entity.hurtTime > 0;

            ps.pushPose();
            ps.translate(0.0F, 0.45F, 0.0F);
            VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));

            int armorCol = hurtFlash ? 0xFFFF5577 : 0xFF161A26;
            int goldCol = hurtFlash ? 0xFFFFFFFF : 0xFFFFD426;
            int cyanCol = 0xEE00F0FF;
            int coreCol = 0xFFF0FFFF;

            if (variant == WenJingDroneEntity.VARIANT_SIX_WING) {
                // 三阶段【六翼天网】菱形轨道炮浮游翼（可独立受击点杀）
                ps.mulPose(Axis.YP.rotationDegrees(age * 4.0F));
                Matrix4f m = ps.last().pose();
                drawBox(vc, m, -0.24F, -0.62F, -0.14F, 0.24F, 0.62F, 0.14F, armorCol);
                drawBox(vc, m, -0.28F, -0.10F, -0.18F, 0.28F, 0.10F, 0.18F, goldCol);
                drawBox(vc, m, -0.11F, -0.78F, -0.11F, 0.11F, 0.78F, 0.11F, cyanCol);
                drawBox(vc, m, -0.06F, -0.45F, -0.18F, 0.06F, 0.45F, 0.18F, coreCol);
            } else if (variant == WenJingDroneEntity.VARIANT_SHIELD) {
                // 护盾发生器：黑金六角框架 + 旋转双金色光环
                ps.mulPose(Axis.YP.rotationDegrees(age * 3.5F));
                Matrix4f m = ps.last().pose();
                drawBox(vc, m, -0.32F, -0.32F, -0.32F, 0.32F, 0.32F, 0.32F, armorCol);
                drawBox(vc, m, -0.46F, -0.06F, -0.46F, 0.46F, 0.06F, 0.46F, goldCol);
                drawBox(vc, m, -0.20F, -0.20F, -0.20F, 0.20F, 0.20F, 0.20F, coreCol);
                drawBox(vc, m, -0.40F, -0.40F, -0.40F, 0.40F, 0.40F, 0.40F, 0x5500F0FF);
            } else if (variant == WenJingDroneEntity.VARIANT_ENERGY_NODE) {
                // 供能无人机（击破 3 台触发 4s 过载）：高辨识度明金-电青双核脉冲方块
                ps.mulPose(Axis.YP.rotationDegrees(age * 6.0F));
                ps.mulPose(Axis.XP.rotationDegrees(age * 3.0F));
                Matrix4f m = ps.last().pose();
                drawBox(vc, m, -0.22F, -0.22F, -0.22F, 0.22F, 0.22F, 0.22F, coreCol);
                drawBox(vc, m, -0.36F, -0.36F, -0.36F, 0.36F, 0.36F, 0.36F, 0x9900F0FF);
                drawBox(vc, m, -0.48F, -0.05F, -0.05F, 0.48F, 0.05F, 0.05F, goldCol);
                drawBox(vc, m, -0.05F, -0.48F, -0.05F, 0.05F, 0.48F, 0.05F, goldCol);
                drawBox(vc, m, -0.05F, -0.05F, -0.48F, 0.05F, 0.05F, 0.48F, goldCol);
            } else {
                // 棱镜无人机：黑金双翼 + 中央青蓝激光晶体
                ps.mulPose(Axis.YP.rotationDegrees(age * 4.5F));
                Matrix4f m = ps.last().pose();
                drawBox(vc, m, -0.24F, -0.24F, -0.24F, 0.24F, 0.24F, 0.24F, armorCol);
                drawBox(vc, m, -0.52F, -0.08F, -0.14F, -0.28F, 0.08F, 0.14F, goldCol);
                drawBox(vc, m, 0.28F, -0.08F, -0.14F, 0.52F, 0.08F, 0.14F, goldCol);
                drawBox(vc, m, -0.14F, -0.34F, -0.14F, 0.14F, 0.34F, 0.14F, cyanCol);
            }
            ps.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(WenJingDroneEntity entity) {
            return WHITE_TEX;
        }
    }

    // ------------------------------------------------------------------
    //  3. 高速光弹渲染器（双层套壳高饱和体素光弹：纯白内芯 + 1.35x 青蓝/猩红外壳）
    // ------------------------------------------------------------------
    public static final class WenJingBoltRenderer extends EntityRenderer<WenJingBoltEntity> {

        public WenJingBoltRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(WenJingBoltEntity entity, float entityYaw, float partialTick, PoseStack ps,
                           MultiBufferSource buf, int packedLight) {
            ps.pushPose();
            Vec3 vel = entity.getDeltaMovement();
            if (vel.lengthSqr() > 1e-5) {
                float yaw = (float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG);
                float pitch = (float) (Mth.atan2(vel.y, Math.hypot(vel.x, vel.z)) * Mth.RAD_TO_DEG);
                ps.mulPose(Axis.YP.rotationDegrees(yaw));
                ps.mulPose(Axis.XP.rotationDegrees(-pitch));
            }
            boolean exec = entity.getBoltKind() == WenJingBoltEntity.KIND_EXECUTION;
            float r = exec ? 0.16F : 0.10F;
            float len = exec ? 0.65F : 0.38F;
            int col = entity.getBoltColor();
            int outerArgb = (0xAA << 24) | (col & 0xFFFFFF);

            VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
            Matrix4f m = ps.last().pose();
            // 内芯纯白高光
            drawBox(vc, m, -r * 0.65F, -r * 0.65F, -len * 0.85F, r * 0.65F, r * 0.65F, len * 0.85F, 0xFFF0FFFF);
            // 外壳 1.35x 高饱和体素套壳
            drawBox(vc, m, -r * 1.35F, -r * 1.35F, -len, r * 1.35F, r * 1.35F, len, outerArgb);
            ps.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(WenJingBoltEntity entity) {
            return WHITE_TEX;
        }
    }

    // ------------------------------------------------------------------
    //  4. 占位空渲染器（弹幕控制器 & 延时判定区由 AFTER_LEVEL 批处理绘制）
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

    // ------------------------------------------------------------------
    //  通用纯色满亮度体素立方体绘制助手
    // ------------------------------------------------------------------
    private static void drawBox(VertexConsumer vc, Matrix4f m,
                                float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0, 0, 1);
        quad(vc, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a, 0, 0, -1);
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, -1, 0, 0);
        quad(vc, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a, 1, 0, 0);
        quad(vc, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a, 0, 1, 0);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a, 0, -1, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, int a, float nx, float ny, float nz) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
    }
}

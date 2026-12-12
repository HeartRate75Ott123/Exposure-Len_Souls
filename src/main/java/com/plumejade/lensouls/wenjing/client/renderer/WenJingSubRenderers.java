package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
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
import org.joml.Matrix4f;

/**
 * 文镜辅助实体渲染器：
 * <ul>
 *   <li>{@link PhantomWolfRenderer}：幽灵流光狼（复用原版狼模型骨骼 + 高饱和青蓝半透明流光层 + 内部金白体素机械骨骼条）</li>
 *   <li>{@link NoopRenderer}：弹幕控制器、纯着色器光弹与延时判定区（统一在 AFTER_LEVEL GLSL 管线批处理绘制）</li>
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
            int rimArgb;
            float shimmer = 0.5F + 0.5F * Mth.sin(age * 0.45F + entity.getId());
            if (wolfState == PhantomWolfEntity.STATE_CHARGE) {
                // 0.5s 蓄力高光提示：高频电光白青脉冲
                float pulse = 0.5F + 0.5F * Mth.sin(age * 1.9F);
                int r = (int) (150 + 105 * pulse);
                bodyArgb = (0xC8 << 24) | (r << 16) | (0xFF << 8) | 0xFF;
                rimArgb = (0x68 << 24) | 0xF0FFFF;
            } else if (wolfState == PhantomWolfEntity.STATE_LUNGE) {
                bodyArgb = 0xD248FFFF;
                rimArgb = 0x7000F5FF;
            } else {
                int a = (int) (0x92 + shimmer * 0x22);
                bodyArgb = (a << 24) | (entity.isEnhanced() ? 0x00F5FF : 0x00E4FF);
                rimArgb = 0x4E90FFFF;
            }

            VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
            root.render(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, bodyArgb);

            // 3. 外扩 1.07x 电光白青轮廓壳（菲涅尔视觉呼应，增强剪影通透感）
            ps.scale(1.07F, 1.07F, 1.07F);
            root.render(ps, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, rimArgb);

            ps.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(PhantomWolfEntity entity) {
            return WHITE_TEX;
        }
    }

    // ------------------------------------------------------------------
    //  2. 占位空渲染器（纯着色器光弹、弹幕控制器 & 延时判定区由 AFTER_LEVEL 批处理绘制）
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

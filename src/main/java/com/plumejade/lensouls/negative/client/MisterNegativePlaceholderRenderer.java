package com.plumejade.lensouls.negative.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.plumejade.lensouls.negative.entity.MisterNegativeEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * 底片先生 Batch 0 占位渲染器（极简白西装躯干 + 黑面头 + 右侧黑刃方向标，目标高 2.15 格）。
 * <p>
 * 仅用于招式判定、走位与场地灰盒联调；未来重制人形模型就绪后替换为 GeckoLib 渲染器。
 * 严禁在此处调用任何原版粒子。
 */
@OnlyIn(Dist.CLIENT)
public class MisterNegativePlaceholderRenderer extends EntityRenderer<MisterNegativeEntity> {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    public MisterNegativePlaceholderRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.45F;
    }

    @Override
    public ResourceLocation getTextureLocation(MisterNegativeEntity entity) {
        return WHITE_TEX;
    }

    @Override
    public void render(MisterNegativeEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));

        VertexConsumer vc = buffer.getBuffer(RenderType.entitySolid(WHITE_TEX));
        // 腿部（深灰裤，0.0 -> 0.80）
        drawBox(poseStack, vc, -0.24F, 0.00F, -0.14F, 0.24F, 0.80F, 0.14F, 0.86F, 0.88F, 0.90F, packedLight);
        // 躯干（白西装，0.80 -> 1.62）
        drawBox(poseStack, vc, -0.32F, 0.80F, -0.18F, 0.32F, 1.62F, 0.18F, 0.94F, 0.96F, 0.97F, packedLight);
        // 领带前向标识（黑，正面 -Z -> 渲染坐标系 +Z 朝前）
        drawBox(poseStack, vc, -0.05F, 1.05F, 0.18F, 0.05F, 1.60F, 0.21F, 0.05F, 0.07F, 0.09F, packedLight);
        // 头部（黑面，1.64 -> 2.12）
        drawBox(poseStack, vc, -0.23F, 1.64F, -0.23F, 0.23F, 2.12F, 0.23F, 0.06F, 0.08F, 0.10F, packedLight);
        // 白发顶帽块（指示头顶轮廓，2.04 -> 2.15）
        drawBox(poseStack, vc, -0.24F, 2.04F, -0.24F, 0.24F, 2.15F, 0.24F, 0.92F, 0.94F, 0.95F, packedLight);
        // 右侧占位长刃（指示持刀侧与正前方向）
        drawBox(poseStack, vc, -0.48F, 0.86F, 0.05F, -0.38F, 0.98F, 1.45F, 0.10F, 0.14F, 0.17F, packedLight);
        // 刀刃银亮锋线
        drawBox(poseStack, vc, -0.45F, 0.96F, 0.15F, -0.41F, 1.00F, 1.48F, 0.80F, 0.92F, 0.92F, packedLight);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawBox(PoseStack poseStack, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float r, float g, float b, int light) {
        Matrix4f m = poseStack.last().pose();
        // Front (+Z)
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, light);
        // Back (-Z)
        quad(vc, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, r * 0.85F, g * 0.85F, b * 0.85F, light);
        // Top (+Y)
        quad(vc, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, light);
        // Bottom (-Y)
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, r * 0.7F, g * 0.7F, b * 0.7F, light);
        // Right (+X)
        quad(vc, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, r * 0.9F, g * 0.9F, b * 0.9F, light);
        // Left (-X)
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, r * 0.9F, g * 0.9F, b * 0.9F, light);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz,
                             float r, float g, float b, int light) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, 1.0F).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, 1.0F).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, 1.0F).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, 1.0F).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
    }
}

package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * 文镜高饱和呼吸自发光遮罩层：
 * <ul>
 *   <li>常态下能源罐、全息典籍、手枪磁轨呈优雅缓慢呼吸律动；</li>
 *   <li>三阶段超频构筑与大招蓄力期间亮度脉冲增强，呈现高频能量充盈质感；</li>
 *   <li>过载瘫痪时转为不规则短路频闪，直觉传达破防输出窗口。</li>
 * </ul>
 */
public class WenJingEmissiveLayer extends GeoRenderLayer<WenJingEntity> {

    private static final ResourceLocation EMISSIVE_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/wen_jing_emissive.png");

    public WenJingEmissiveLayer(GeoRenderer<WenJingEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, WenJingEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                       float partialTick, int packedLight, int packedOverlay) {
        float age = entity.tickCount + partialTick;
        float rMul = 1.0F;
        float gMul = 1.0F;
        float bMul = 1.0F;
        float fade;

        if (!entity.isAlive() || entity.deathTime > 0) {
            float u = Mth.clamp((entity.deathTime + partialTick - 6.0F) / 28.0F, 0.0F, 1.0F);
            fade = (1.0F - u) * (1.0F - u);
            if (fade <= 0.01F) return;
        } else if (entity.isOverloaded()) {
            // 过载瘫痪：不规则短路闪断 + 偏暖警示色
            float flicker = 0.5F + 0.5F * Mth.sin(age * 1.9F) * Mth.cos(age * 3.1F);
            fade = 0.18F + 0.50F * flicker;
            rMul = 1.0F;
            gMul = 0.72F + 0.25F * flicker;
            bMul = 0.65F;
        } else {
            String act = entity.getActiveActionAnim();
            boolean charging = "p3_sweeping_cannon".equals(act) || "p3_meteor_slam".equals(act)
                    || "cast_barrage".equals(act) || "summon_cast".equals(act);
            float breath = 0.5F + 0.5F * Mth.sin(age * (charging ? 0.50F : 0.16F));
            if (entity.getPhase() >= 3) {
                fade = 0.86F + 0.12F * breath;
            } else {
                fade = (charging ? 0.84F : 0.78F) + (charging ? 0.14F : 0.18F) * breath;
            }
        }

        // 使用非加法 entityTranslucentEmissive：以满亮度 alpha 覆盖渲染，保留饱满青蓝与像素层次，彻底杜绝 RenderType.eyes() 加法过曝死白！
        int a = Mth.clamp((int) (fade * 255.0F), 0, 255);
        int r = Mth.clamp((int) (rMul * 255.0F), 0, 255);
        int g = Mth.clamp((int) (gMul * 255.0F), 0, 255);
        int b = Mth.clamp((int) (bMul * 255.0F), 0, 255);
        int argb = (a << 24) | (r << 16) | (g << 8) | b;

        RenderType glow = RenderType.entityTranslucentEmissive(EMISSIVE_TEX);
        getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, glow,
                bufferSource.getBuffer(glow), partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                argb);
    }
}

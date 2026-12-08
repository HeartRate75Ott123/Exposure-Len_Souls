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
 * 文镜高饱和自发光遮罩层（青蓝能源罐 / 全息典籍 / 手枪磁轨 / 三阶段操作台、星盘、律法重炮、六翼核心）。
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
        float fade = 1.0F;
        if (!entity.isAlive() || entity.deathTime > 0) {
            float u = Mth.clamp((entity.deathTime + partialTick - 6.0F) / 28.0F, 0.0F, 1.0F);
            fade = (1.0F - u) * (1.0F - u);
            if (fade <= 0.01F) return;
        } else if (entity.isOverloaded()) {
            // 过载瘫痪期间能源核心高频闪烁微弱
            fade = 0.25F + 0.35F * (0.5F + 0.5F * Mth.sin((entity.tickCount + partialTick) * 1.4F));
        }
        int ch = Mth.clamp((int) (fade * 255.0F), 0, 255);
        int argb = (ch << 24) | (ch << 16) | (ch << 8) | ch;
        RenderType glow = RenderType.eyes(EMISSIVE_TEX);
        getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, glow,
                bufferSource.getBuffer(glow), partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                argb);
    }
}

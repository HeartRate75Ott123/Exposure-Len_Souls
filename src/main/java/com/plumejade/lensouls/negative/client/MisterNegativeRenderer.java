package com.plumejade.lensouls.negative.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.negative.entity.MisterNegativeEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/** 卷发版 B。剑已挂在右手 grip_r 下，随整个人模缩放。 */
final class MisterNegativeRenderer extends GeoEntityRenderer<MisterNegativeEntity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            LenSouls.MODID, "geo/entity/mister_negative_armed.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            LenSouls.MODID, "textures/entity/mister_negative_armed.png");
    private static final ResourceLocation EMISSIVE = ResourceLocation.fromNamespaceAndPath(
            LenSouls.MODID, "textures/entity/mister_negative_armed_emissive.png");
    private static final ResourceLocation ANIMATIONS = ResourceLocation.fromNamespaceAndPath(
            LenSouls.MODID, "animations/entity/mister_negative.animation.json");

    MisterNegativeRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        withScale(0.6762F); // 50.875 模型单位 × 0.6762 / 16 ≈ 2.15 格
        shadowRadius = 0.45F;
        addRenderLayer(new EmissiveLayer(this));
    }

    // 沿用 GeoModel 的 entityCutoutNoCull，保留翻领和后摆的透明裁边。
    private static final class Model extends GeoModel<MisterNegativeEntity> {
        @Override
        public ResourceLocation getModelResource(MisterNegativeEntity entity) {
            return MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(MisterNegativeEntity entity) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(MisterNegativeEntity entity) {
            return ANIMATIONS;
        }
    }

    private static final class EmissiveLayer extends GeoRenderLayer<MisterNegativeEntity> {
        EmissiveLayer(MisterNegativeRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MisterNegativeEntity entity, BakedGeoModel bakedModel,
                           RenderType renderType, MultiBufferSource buffers, VertexConsumer buffer,
                           float partialTick, int packedLight, int packedOverlay) {
            if (entity.isInvisible()) return;
            RenderType glow = RenderType.entityTranslucentEmissive(EMISSIVE);
            getRenderer().reRender(bakedModel, poseStack, buffers, entity, glow, buffers.getBuffer(glow),
                    partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
    }
}

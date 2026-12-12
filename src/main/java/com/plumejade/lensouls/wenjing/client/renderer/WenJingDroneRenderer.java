package com.plumejade.lensouls.wenjing.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import javax.annotation.Nullable;

/**
 * 文镜四形态浮游构筑无人机 GeckoLib 4 渲染器（棱镜炮台 / 护盾发生器 / 供能节点 / 三阶段六翼浮游刃）。
 * 挂载非加法 {@code entityTranslucentEmissive} 自发光层，保证暗处清晰发光且绝不发白过曝。
 */
public class WenJingDroneRenderer extends GeoEntityRenderer<WenJingDroneEntity> {

    private static final ResourceLocation EMISSIVE_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/wen_jing_drone_emissive.png");

    public WenJingDroneRenderer(EntityRendererProvider.Context context) {
        super(context, new WenJingDroneModel());
        this.shadowRadius = 0.0F;
        this.addRenderLayer(new DroneEmissiveLayer(this));
    }

    @Override
    public RenderType getRenderType(WenJingDroneEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    private static final class DroneEmissiveLayer extends GeoRenderLayer<WenJingDroneEntity> {

        DroneEmissiveLayer(WenJingDroneRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, WenJingDroneEntity entity, BakedGeoModel bakedModel,
                           RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                           float partialTick, int packedLight, int packedOverlay) {
            float age = entity.tickCount + partialTick;
            float breath = 0.84F + 0.16F * Mth.sin(age * 0.24F + entity.getId());
            int a = Mth.clamp((int) (breath * 255.0F), 0, 255);
            int argb = (a << 24) | 0xFFFFFF;
            RenderType glow = RenderType.entityTranslucentEmissive(EMISSIVE_TEX);
            getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, glow,
                    bufferSource.getBuffer(glow), partialTick, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, argb);
        }
    }
}

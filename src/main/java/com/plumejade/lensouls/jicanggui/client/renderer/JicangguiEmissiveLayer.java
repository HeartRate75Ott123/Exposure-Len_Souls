package com.plumejade.lensouls.jicanggui.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * 双阶段自发光遮罩渲染层（仅保留双眼与右手发光，巨剑不启用自发光层）。
 */
public class JicangguiEmissiveLayer extends GeoRenderLayer<JicangguiEntity> {

    private static final ResourceLocation EMISSIVE_P1 =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/jicanggui_stage1_emissive.png");
    private static final ResourceLocation EMISSIVE_P2 =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/jicanggui_stage2_emissive.png");

    public JicangguiEmissiveLayer(GeoRenderer<JicangguiEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, JicangguiEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                       float partialTick, int packedLight, int packedOverlay) {
        // 死亡动画倒地尾段熄灭双目与手部自发光
        if (!entity.isAlive() && entity.deathTime >= 35) return;
        ResourceLocation tex = entity.getPhase() >= 2 ? EMISSIVE_P2 : EMISSIVE_P1;
        RenderType glowType = RenderType.eyes(tex);
        getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, glowType,
                bufferSource.getBuffer(glowType), partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0xFFFFFFFF);
    }
}

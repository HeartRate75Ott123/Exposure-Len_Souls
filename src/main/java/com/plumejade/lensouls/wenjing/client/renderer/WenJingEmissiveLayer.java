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

import java.util.WeakHashMap;

/** Preserve texture color while modulating the opacity of the full-bright overlay. */
public class WenJingEmissiveLayer extends GeoRenderLayer<WenJingEntity> {

    public static final ResourceLocation EMISSIVE_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/wen_jing_emissive.png");

    public static final float MAX_ALPHA = 0.37F;

    public static float breathingAlpha(float age, boolean phaseThree, float charge) {
        float breath = 0.5F + 0.5F * Mth.sin(age * (Mth.TWO_PI / 72F));
        float base = (phaseThree ? 0.25F : 0.18F) + 0.08F * breath;
        float ramp = charge * charge * (3F - 2F * charge);
        return Mth.lerp(ramp, base, Mth.lerp(breath, 0.29F, MAX_ALPHA));
    }

    public static int alphaByte(float alpha) {
        return Math.round(Mth.clamp(alpha, 0F, MAX_ALPHA) * 255F);
    }

    public WenJingEmissiveLayer(GeoRenderer<WenJingEntity> renderer) {
        super(renderer);
    }

    // One renderer serves all bosses. Keep each charge ramp and last living tint separate.
    private final WeakHashMap<WenJingEntity, Glow> glows = new WeakHashMap<>();

    private static final class Glow {
        float lastAge = -1, charge, alpha, green = 1, blue = 1;

        void update(WenJingEntity entity, float age) {
            boolean charging = !entity.isOverloaded() && switch (entity.getActiveActionAnim()) {
                case "p3_sweeping_cannon", "p3_meteor_slam", "cast_barrage", "summon_cast" -> true;
                default -> false;
            };
            float dt = lastAge < 0 ? 0 : Math.max(0, age - lastAge);
            lastAge = age;
            charge = Mth.clamp(charge + (charging ? dt / 6F : -dt / 12F), 0F, 1F);
            if (entity.isOverloaded()) {
                float flicker = 0.5F + 0.5F * Mth.sin(age * 1.9F) * Mth.cos(age * 3.1F);
                alpha = 0.06F + 0.20F * flicker;
                green = 0.72F + 0.25F * flicker;
                blue = 0.65F;
                return;
            }
            green = blue = 1F;
            alpha = breathingAlpha(age, entity.getPhase() >= 3, charge);
        }
    }

    @Override
    public void render(PoseStack poseStack, WenJingEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                       float partialTick, int packedLight, int packedOverlay) {
        Glow glow = glows.computeIfAbsent(entity, ignored -> new Glow());
        boolean dying = !entity.isAlive() || entity.deathTime > 0;
        if (!dying || glow.lastAge < 0) glow.update(entity, entity.tickCount + partialTick);
        float fade = glow.alpha;
        if (dying) {
            float u = Mth.clamp((entity.deathTime + partialTick - 6F) / 28F, 0F, 1F);
            fade *= (1F - u) * (1F - u);
            if (fade <= 0.01F) return;
        }
        int a = alphaByte(fade);
        int r = 255;
        int g = Mth.clamp((int) (glow.green * 255.0F), 0, 255);
        int b = Mth.clamp((int) (glow.blue * 255.0F), 0, 255);
        int argb = (a << 24) | (r << 16) | (g << 8) | b;

        RenderType overlayType = RenderType.entityTranslucentEmissive(EMISSIVE_TEX);
        getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, overlayType,
                bufferSource.getBuffer(overlayType), partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                argb);
    }
}

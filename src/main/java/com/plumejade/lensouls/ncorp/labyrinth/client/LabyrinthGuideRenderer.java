package com.plumejade.lensouls.ncorp.labyrinth.client;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ncorp.labyrinth.Labyrinth;
import com.plumejade.lensouls.ncorp.labyrinth.LabyrinthGuideEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

@OnlyIn(Dist.CLIENT)
public final class LabyrinthGuideRenderer extends GeoEntityRenderer<LabyrinthGuideEntity> {
    private static final ResourceLocation GEO =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "geo/entity/level2_staff_boss.geo.json");
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/entity/level2_staff_boss.png");
    private static final ResourceLocation ANIM =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "animations/entity/level2_staff_boss.animation.json");

    public LabyrinthGuideRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new GeoModel<>() {
            @Override public ResourceLocation getModelResource(LabyrinthGuideEntity anim) { return GEO; }
            @Override public ResourceLocation getTextureResource(LabyrinthGuideEntity anim) { return TEX; }
            @Override public ResourceLocation getAnimationResource(LabyrinthGuideEntity anim) { return ANIM; }
        });
    }

    static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Labyrinth.GUIDE.get(), LabyrinthGuideRenderer::new);
    }
}

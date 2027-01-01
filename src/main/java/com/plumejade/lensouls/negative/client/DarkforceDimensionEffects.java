package com.plumejade.lensouls.negative.client;

import com.plumejade.lensouls.negative.DarkforceDimension;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;

/** Sky and ground share a single depth-tested pass in DarkforceRenderer. */
@OnlyIn(Dist.CLIENT)
public final class DarkforceDimensionEffects extends DimensionSpecialEffects {

    private static final Vec3 FOG_COLOR = new Vec3(0.038, 0.075, 0.133);

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partial, PoseStack pose, double x,
                                double y, double z, Matrix4f view, Matrix4f projection) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partial, LightTexture light,
                                     double x, double y, double z) {
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }

    public DarkforceDimensionEffects() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(DarkforceDimension.ID, new DarkforceDimensionEffects());
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return FOG_COLOR;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }
}

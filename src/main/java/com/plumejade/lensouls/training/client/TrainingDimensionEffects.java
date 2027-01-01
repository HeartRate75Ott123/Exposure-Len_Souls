package com.plumejade.lensouls.training.client;

import com.plumejade.lensouls.training.TrainingDimension;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Matrix4f;

/** 与测绘场地平线匹配的雾色。天空由 TrainingArenaRenderer 绘制。 */
@OnlyIn(Dist.CLIENT)
public final class TrainingDimensionEffects extends DimensionSpecialEffects {

    private static final Vec3 FOG_COL = new Vec3(0.876, 0.893, 0.932);

    public TrainingDimensionEffects() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(TrainingDimension.ID, new TrainingDimensionEffects());
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return FOG_COL;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partial, Matrix4f view, Camera camera,
                             Matrix4f projection, boolean fog, Runnable setup) {
        setup.run();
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
}

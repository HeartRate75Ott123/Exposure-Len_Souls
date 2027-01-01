package com.plumejade.lensouls.negative;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * 暗力维度「失物大厅」常量定义。
 * <p>
 * 45×45 封闭平台（X/Z ∈ [-22, +22]），原型地表 Y=80，净高 20，南侧前室中心 (0, +32)。
 */
public final class DarkforceDimension {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "darkforce");
    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, ID);

    public static final double FLOOR_Y = 80.0;
    public static final int ARENA_HALF_SIZE = DarkforceLayout.RADIUS;
    public static final int CEILING_HEIGHT = DarkforceLayout.HEIGHT;
    public static final double ANTEROOM_CENTER_Z = DarkforceLayout.HALL_Z;
    public static final double BOSS_SPAWN_Z = -4.0;
    public static final double PLAYER_SPAWN_Z = 8.0;

    private DarkforceDimension() {}

    public static boolean in(Level level) {
        return level != null && KEY.equals(level.dimension());
    }
}

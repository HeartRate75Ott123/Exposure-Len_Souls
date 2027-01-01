package com.plumejade.lensouls.training;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * 独立着色器教学维度常量与 8 大奶妈训练关元数据。
 */
public final class TrainingDimension {

    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "training_ground");
    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, ID);

    public static final double FLOOR_Y = 64.0;
    public static final int LANE_SPACING = 512;
    public static final float ARENA_RADIUS = 22.0f;

    public static final String NBT_TRAINING_TEMP = "lensouls:training_temp";
    public static final String NBT_TRAINING_DUMMY = "lensouls:training_dummy";

    private TrainingDimension() {}

    public static boolean in(Level level) {
        return level != null && KEY.equals(level.dimension());
    }

    /** 为每个玩家分配确定性的独立训练场 X 轨道（防止多人互相串场）。 */
    public static double laneCenterX(UUID playerId) {
        int slot = Math.floorMod(playerId.hashCode(), 256);
        return (slot - 128) * (double) LANE_SPACING + 0.5;
    }

    public enum TrainingModule {
        CAMERA_BASICS(0, "camera", 2),
        TOUGHNESS_GOLD(1, "toughness", 2),
        ELEMENT_SYSTEM(2, "element", 3),
        RONIN_ARTS(3, "ronin", 2),
        XUYUSHI_PARRY(4, "xuyushi", 2),
        BARRAGE_STAMINA(5, "barrage", 2),
        ELEMENT_FUSION(6, "fusion", 2),
        LOADOUT_ALBUM(7, "loadout", 2);

        public final int index;
        public final String key;
        public final int totalSteps;

        TrainingModule(int index, String key, int totalSteps) {
            this.index = index;
            this.key = key;
            this.totalSteps = totalSteps;
        }

        public static TrainingModule byIndex(int idx) {
            for (TrainingModule m : values()) {
                if (m.index == idx) return m;
            }
            return CAMERA_BASICS;
        }

        public String titleKey() {
            return "training.lensouls.module." + key + ".title";
        }

        public String descKey() {
            return "training.lensouls.module." + key + ".desc";
        }
    }
}

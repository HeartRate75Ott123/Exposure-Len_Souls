package com.plumejade.lensouls.jicanggui.arena;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * 维度级存档数据：持久化暮色森林（{@code twilightforest:twilight_forest}）的「黎明重燃」解锁状态与动态昼夜时间。
 * <p>
 * 同时维护轻量无锁缓存，供 {@code TwilightDawnLevelMixin} 在高频 {@code getTimeOfDay / isDay / isNight}
 * 查询中零分配读取，避免在世界初始化或区块加载期间递归访问 {@code DimensionDataStorage}。
 */
public final class TwilightDawnSavedData extends SavedData {

    public static final ResourceLocation TWILIGHT_FOREST_DIM =
            ResourceLocation.fromNamespaceAndPath("twilightforest", "twilight_forest");

    public static final long DEFAULT_TWILIGHT_TIME = 13000L;
    private static final String DATA_NAME = "lensouls_twilight_dawn";

    private static final Map<ResourceKey<Level>, Boolean> SERVER_DAWN_RESTORED = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> SERVER_DAWN_TIME = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Boolean> SERVER_CUTSCENE_SUNRISE = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> SERVER_CUTSCENE_TIME = new ConcurrentHashMap<>();

    /** 客户端钩子（由 {@code JicangguiClientEvents.init} 注入，保持服务端零 client 类依赖）。 */
    @Nullable
    public static BooleanSupplier clientDynamicActiveSupplier;
    @Nullable
    public static Function<Float, Float> clientTimeOfDaySupplier;

    private boolean dawnRestored = false;
    private long twilightDayTime = DEFAULT_TWILIGHT_TIME;
    private int dirtyTickCounter = 0;

    public static boolean isTwilightForest(@Nullable Level level) {
        return level != null && TWILIGHT_FOREST_DIM.equals(level.dimension().location());
    }

    public static TwilightDawnSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(TwilightDawnSavedData::new, TwilightDawnSavedData::load, null),
                DATA_NAME);
    }

    public static void syncCacheFrom(ServerLevel level) {
        TwilightDawnSavedData data = get(level);
        SERVER_DAWN_RESTORED.put(level.dimension(), data.dawnRestored);
        SERVER_DAWN_TIME.put(level.dimension(), data.twilightDayTime);
    }

    public static void setCutsceneSunrise(ServerLevel level, boolean active, long dayTime) {
        long normalized = Math.floorMod(dayTime, 24000L);
        if (active) {
            SERVER_CUTSCENE_SUNRISE.put(level.dimension(), Boolean.TRUE);
            SERVER_CUTSCENE_TIME.put(level.dimension(), normalized);
        } else {
            SERVER_CUTSCENE_SUNRISE.remove(level.dimension());
            SERVER_CUTSCENE_TIME.remove(level.dimension());
        }
    }

    public static void clearServerCache() {
        SERVER_DAWN_RESTORED.clear();
        SERVER_DAWN_TIME.clear();
        SERVER_CUTSCENE_SUNRISE.clear();
        SERVER_CUTSCENE_TIME.clear();
    }

    /** 使用与原版 {@code DimensionType#timeOfDay} 完全一致的 24000 tick 日周期公式。 */
    public static float computeVanillaTimeOfDay(double dayTime) {
        double d0 = Mth.frac(dayTime / 24000.0D - 0.25D);
        double d1 = 0.5D - Math.cos(d0 * Math.PI) / 2.0D;
        return (float) (d0 * 2.0D + d1) / 3.0F;
    }

    /** 当前维度是否已解封暮色固定时间，启用标准 24000 tick 昼夜循环。 */
    public static boolean isDynamicTimeActive(@Nullable Level level) {
        if (!isTwilightForest(level)) {
            return false;
        }
        if (level.isClientSide) {
            return clientDynamicActiveSupplier != null && clientDynamicActiveSupplier.getAsBoolean();
        }
        ResourceKey<Level> dim = level.dimension();
        return Boolean.TRUE.equals(SERVER_CUTSCENE_SUNRISE.get(dim))
                || Boolean.TRUE.equals(SERVER_DAWN_RESTORED.get(dim));
    }

    /** 若当前处于暮色动态昼夜（已重燃或 OUTRO 日出演出），返回动态 {@code timeOfDay}；否则返回 {@code null} 回退原版。 */
    @Nullable
    public static Float resolveDynamicTimeOfDay(@Nullable Level level, float partialTick) {
        if (!isTwilightForest(level)) {
            return null;
        }
        if (level.isClientSide) {
            if (clientDynamicActiveSupplier != null
                    && clientDynamicActiveSupplier.getAsBoolean()
                    && clientTimeOfDaySupplier != null) {
                return clientTimeOfDaySupplier.apply(partialTick);
            }
            return null;
        }
        ResourceKey<Level> dim = level.dimension();
        if (Boolean.TRUE.equals(SERVER_CUTSCENE_SUNRISE.get(dim))) {
            long t = SERVER_CUTSCENE_TIME.getOrDefault(dim, DEFAULT_TWILIGHT_TIME);
            return computeVanillaTimeOfDay(t);
        }
        if (Boolean.TRUE.equals(SERVER_DAWN_RESTORED.get(dim))) {
            long t = SERVER_DAWN_TIME.getOrDefault(dim, DEFAULT_TWILIGHT_TIME);
            return computeVanillaTimeOfDay(t);
        }
        return null;
    }

    public boolean isDawnRestored() {
        return dawnRestored;
    }

    public long getTwilightDayTime() {
        return twilightDayTime;
    }

    public void setDawnRestored(ServerLevel level, boolean restored) {
        if (this.dawnRestored != restored) {
            this.dawnRestored = restored;
            this.setDirty();
        }
        SERVER_DAWN_RESTORED.put(level.dimension(), this.dawnRestored);
        SERVER_DAWN_TIME.put(level.dimension(), this.twilightDayTime);
    }

    public void setTwilightDayTime(ServerLevel level, long dayTime) {
        long normalized = Math.floorMod(dayTime, 24000L);
        if (this.twilightDayTime != normalized) {
            this.twilightDayTime = normalized;
            this.setDirty();
        }
        SERVER_DAWN_TIME.put(level.dimension(), this.twilightDayTime);
    }

    public void advanceOneTick(ServerLevel level) {
        this.twilightDayTime = (this.twilightDayTime + 1L) % 24000L;
        SERVER_DAWN_RESTORED.put(level.dimension(), this.dawnRestored);
        SERVER_DAWN_TIME.put(level.dimension(), this.twilightDayTime);
        if (++dirtyTickCounter >= 200) {
            dirtyTickCounter = 0;
            this.setDirty();
        }
    }

    public static TwilightDawnSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        TwilightDawnSavedData data = new TwilightDawnSavedData();
        data.dawnRestored = tag.getBoolean("DawnRestored");
        data.twilightDayTime = tag.contains("TwilightDayTime")
                ? Math.floorMod(tag.getLong("TwilightDayTime"), 24000L)
                : DEFAULT_TWILIGHT_TIME;
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("DawnRestored", dawnRestored);
        tag.putLong("TwilightDayTime", twilightDayTime);
        return tag;
    }
}

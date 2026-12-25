package com.plumejade.lensouls.jicanggui.arena;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * 存档级持久化数据：记录整个存档的「黎明重燃」解锁状态，并统一主世界与暮色森林的昼夜时间。
 * <p>
 * <ul>
 *   <li>数据统一保存在主世界（{@code server.overworld()}），在任意维度（含超平坦测试）完成任意五指悬庭的二次右键，
 *       都会永久解锁本存档暮色森林的动态昼夜流转（并自动兼容迁移旧版存在暮色维度里的存档标志）；</li>
 *   <li>解锁后，暮色森林直接共享主世界的 {@code dayTime()}（睡觉、{@code /time set} 或再次日出演出时，
 *       主世界与暮色始终保持同一时刻）；</li>
 *   <li>演出 2 日出推进阶段（40..132t）提供临时视觉日出覆盖（主世界与暮色皆生效），
 *       并将世界总 {@code dayTime} 严格向前推进至清晨（不倒拨总时间，避免影响折翼诅咒天数统计）。</li>
 * </ul>
 */
public final class TwilightDawnSavedData extends SavedData {

    public static final ResourceLocation TWILIGHT_FOREST_DIM =
            ResourceLocation.fromNamespaceAndPath("twilightforest", "twilight_forest");

    public static final long DEFAULT_TWILIGHT_TIME = 13000L;
    private static final String DATA_NAME = "lensouls_twilight_dawn";

    private static volatile boolean serverDawnRestored = false;
    private static final Set<ResourceKey<Level>> LEGACY_MIGRATED = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceKey<Level>, Boolean> SERVER_CUTSCENE_SUNRISE = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> SERVER_CUTSCENE_TIME = new ConcurrentHashMap<>();

    /** 客户端钩子（由 {@code JicangguiClientEvents.init} 注入，保持服务端零 client 类依赖）。 */
    @Nullable
    public static BooleanSupplier clientDawnRestoredSupplier;
    @Nullable
    public static BooleanSupplier clientCutsceneSunriseActiveSupplier;
    @Nullable
    public static Function<Float, Float> clientCutsceneSunriseTimeOfDaySupplier;

    private boolean dawnRestored = false;

    public static boolean isTwilightForest(@Nullable Level level) {
        return level != null && TWILIGHT_FOREST_DIM.equals(level.dimension().location());
    }

    /** 读取存档级黎明数据（统一保存在主世界；若旧存档曾在暮色维度记录过已解锁，首次读取自动迁移）。 */
    public static TwilightDawnSavedData get(ServerLevel level) {
        return get(level.getServer(), level);
    }

    public static TwilightDawnSavedData get(MinecraftServer server) {
        return get(server, null);
    }

    private static TwilightDawnSavedData get(MinecraftServer server, @Nullable ServerLevel contextLevel) {
        ServerLevel overworld = server.overworld();
        TwilightDawnSavedData global = overworld.getDataStorage().computeIfAbsent(
                new Factory<>(TwilightDawnSavedData::new, TwilightDawnSavedData::load, null),
                DATA_NAME);

        // 兼容迁移旧存档：旧版把 DawnRestored 写在暮色森林自己的 data 里
        if (contextLevel != null && contextLevel != overworld && isTwilightForest(contextLevel)
                && LEGACY_MIGRATED.add(contextLevel.dimension())) {
            TwilightDawnSavedData legacy = contextLevel.getDataStorage().get(
                    new Factory<>(TwilightDawnSavedData::new, TwilightDawnSavedData::load, null),
                    DATA_NAME);
            if (legacy != null && legacy.dawnRestored && !global.dawnRestored) {
                global.dawnRestored = true;
                global.setDirty();
            }
        }
        serverDawnRestored = global.dawnRestored;
        return global;
    }

    public static void syncCacheFrom(ServerLevel level) {
        TwilightDawnSavedData data = get(level);
        serverDawnRestored = data.dawnRestored;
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

    /**
     * 将主世界时间严格向前推进到指定的日内时刻（绝不回拨总 {@code dayTime}，防止诅咒天数异常），
     * 并立即向全服各维度玩家强制同步时间（暮色森林通过 {@code DerivedLevelData} 与主世界天然共享同一时刻）。
     */
    public static void advanceWorldTimeForwardTo(MinecraftServer server, long targetTimeOfDay) {
        ServerLevel overworld = server.overworld();
        long targetMod = Math.floorMod(targetTimeOfDay, 24000L);
        long cur = overworld.getDayTime();
        long curMod = Math.floorMod(cur, 24000L);
        long delta = Math.floorMod(targetMod - curMod, 24000L);
        overworld.setDayTime(cur + delta);
        server.forceTimeSynchronization();
    }

    public static void clearServerCache() {
        serverDawnRestored = false;
        LEGACY_MIGRATED.clear();
        SERVER_CUTSCENE_SUNRISE.clear();
        SERVER_CUTSCENE_TIME.clear();
    }

    /** 使用与原版 {@code DimensionType#timeOfDay} 完全一致的 24000 tick 日周期公式。 */
    public static float computeVanillaTimeOfDay(double dayTime) {
        double d0 = Mth.frac(dayTime / 24000.0D - 0.25D);
        double d1 = 0.5D - Math.cos(d0 * Math.PI) / 2.0D;
        return (float) (d0 * 2.0D + d1) / 3.0F;
    }

    /** 当前维度是否处于动态昼夜覆盖（OUTRO 日出演出期间主世界/暮色皆激活；解锁后暮色森林永久激活）。 */
    public static boolean isDynamicTimeActive(@Nullable Level level) {
        if (level == null) {
            return false;
        }
        if (level.isClientSide) {
            if (clientCutsceneSunriseActiveSupplier != null && clientCutsceneSunriseActiveSupplier.getAsBoolean()) {
                return true;
            }
            return clientDawnRestoredSupplier != null
                    && clientDawnRestoredSupplier.getAsBoolean()
                    && isTwilightForest(level);
        }
        if (!SERVER_CUTSCENE_SUNRISE.isEmpty() && Boolean.TRUE.equals(SERVER_CUTSCENE_SUNRISE.get(level.dimension()))) {
            return true;
        }
        return serverDawnRestored && isTwilightForest(level);
    }

    /**
     * 解析当前维度的动态 {@code timeOfDay}：
     * <ul>
     *   <li>OUTRO 日出演出期：返回平滑日出时间（主世界与暮色皆可见日出）；</li>
     *   <li>暮色森林已解锁黎明：直接读取与主世界共享的 {@code dayTime()}，全维度时间完全一致；</li>
     *   <li>其余情况返回 {@code null} 回退原版。</li>
     * </ul>
     */
    @Nullable
    public static Float resolveDynamicTimeOfDay(@Nullable Level level, float partialTick) {
        float value = resolveDynamicTimeOfDayOrNaN(level, partialTick);
        return Float.isNaN(value) ? null : value;
    }

    /** 无装箱版动态 {@code timeOfDay}：未覆盖时返回 {@link Float#NaN}。 */
    public static float resolveDynamicTimeOfDayOrNaN(@Nullable Level level, float partialTick) {
        if (level == null) {
            return Float.NaN;
        }
        if (level.isClientSide) {
            if (clientCutsceneSunriseActiveSupplier != null
                    && clientCutsceneSunriseActiveSupplier.getAsBoolean()
                    && clientCutsceneSunriseTimeOfDaySupplier != null) {
                return clientCutsceneSunriseTimeOfDaySupplier.apply(partialTick);
            }
            if (clientDawnRestoredSupplier != null
                    && clientDawnRestoredSupplier.getAsBoolean()
                    && isTwilightForest(level)) {
                return computeVanillaTimeOfDay(level.dayTime());
            }
            return Float.NaN;
        }
        if (!SERVER_CUTSCENE_SUNRISE.isEmpty() && Boolean.TRUE.equals(SERVER_CUTSCENE_SUNRISE.get(level.dimension()))) {
            long t = SERVER_CUTSCENE_TIME.getOrDefault(level.dimension(), DEFAULT_TWILIGHT_TIME);
            return computeVanillaTimeOfDay(t);
        }
        if (serverDawnRestored && isTwilightForest(level)) {
            long dayTime = (level instanceof ServerLevel sl)
                    ? sl.getServer().overworld().getDayTime()
                    : level.dayTime();
            return computeVanillaTimeOfDay(dayTime);
        }
        return Float.NaN;
    }

    public boolean isDawnRestored() {
        return dawnRestored;
    }

    public void setDawnRestored(MinecraftServer server, boolean restored) {
        if (this.dawnRestored != restored) {
            this.dawnRestored = restored;
            this.setDirty();
        }
        serverDawnRestored = this.dawnRestored;
    }

    public static TwilightDawnSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        TwilightDawnSavedData data = new TwilightDawnSavedData();
        data.dawnRestored = tag.getBoolean("DawnRestored");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("DawnRestored", dawnRestored);
        return tag;
    }
}

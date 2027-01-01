package com.plumejade.lensouls.combat;

import com.plumejade.lensouls.config.ItemElementActivityLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 攻速 / TaCZ 射速（RPM）归一化系数（Proc Coefficient）。
 * <p>
 * 基准：近战攻速 {@code 1.6}（或 {@code 96 RPM}）= {@code 1.0}；
 * 慢速重武器触发更高，900 RPM 高射速步枪按射速折算，杜绝精力瞬空与快慢武器失衡。
 */
public final class ProcCoefficientHelper {

    private static final float BASE_ATTACK_SPEED = 1.6f;
    private static final float BASE_RPM = 96.0f;

    private static final Map<ResourceLocation, Integer> RPM_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RANGED_HIT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_BARRAGE_RANGED_HIT = new ConcurrentHashMap<>();

    private static volatile boolean taczChecked = false;
    private static Method timelessGetCommonIndex = null;

    private ProcCoefficientHelper() {}

    public static float compute(ServerPlayer player, boolean isRanged) {
        if (player == null) return 1.0f;
        if (!isRanged) {
            double aspd = player.getAttributeValue(Attributes.ATTACK_SPEED);
            if (!Double.isFinite(aspd) || aspd <= 0.05) aspd = BASE_ATTACK_SPEED;
            return Mth.clamp((float) (BASE_ATTACK_SPEED / Math.max(0.2, aspd)), 0.20f, 1.80f);
        }

        ItemStack mainHand = player.getMainHandItem();
        ResourceLocation gunId = ItemElementActivityLoader.resolveGunId(mainHand);
        if (gunId != null) {
            int rpm = lookupTaczRpm(gunId);
            if (rpm > 0) {
                return Mth.clamp(BASE_RPM / rpm, 0.10f, 1.50f);
            }
        }

        // 非 TaCZ 远程（弓/弩/次元枪等）：基于命中间隔平滑折算
        long now = player.level().getGameTime();
        Long prev = LAST_RANGED_HIT.put(player.getUUID(), now);
        if (prev == null || now <= prev) return 1.0f;
        long dt = now - prev;
        if (dt < 8L) {
            return Mth.clamp(dt / 12.5f, 0.18f, 1.25f);
        }
        return Mth.clamp(dt / 12.5f, 0.65f, 1.25f);
    }

    /**
     * 弹幕触发专用的攻速 / TaCZ 射速（RPM）归一化系数。
     * <p>
     * 弹幕触发入口外层有 {@code dedupTicks} 去重限频（例如 3 tick ⇒ 最高 400 RPM）；
     * 对高射速枪按 {@code min(rpm, 1200 / dedupTicks)} 折算，避免「先去重砍频率、再按满射速砍概率」的双重削弱。
     */
    public static float computeForBarrage(ServerPlayer player, boolean isRanged, int dedupTicks) {
        if (player == null) return 1.0f;
        if (!isRanged) {
            double aspd = player.getAttributeValue(Attributes.ATTACK_SPEED);
            if (!Double.isFinite(aspd) || aspd <= 0.05) aspd = BASE_ATTACK_SPEED;
            return Mth.clamp((float) (BASE_ATTACK_SPEED / Math.max(0.2, aspd)), 0.20f, 1.80f);
        }

        ItemStack mainHand = player.getMainHandItem();
        ResourceLocation gunId = ItemElementActivityLoader.resolveGunId(mainHand);
        if (gunId != null) {
            int rpm = lookupTaczRpm(gunId);
            if (rpm > 0) {
                double effRpm = dedupTicks > 0 ? Math.min(rpm, 1200.0 / dedupTicks) : rpm;
                return Mth.clamp((float) (BASE_RPM / Math.max(1.0, effRpm)), 0.20f, 1.50f);
            }
        }

        // 非 TaCZ 远程（弓/弩/次元枪等）：独立记录，避免与 PhotoSetEffects 互相覆盖时间戳
        long now = player.level().getGameTime();
        Long prev = LAST_BARRAGE_RANGED_HIT.put(player.getUUID(), now);
        if (prev == null || now <= prev) return 1.0f;
        long dt = Math.max(Math.max(1L, dedupTicks), now - prev);
        if (dt < 8L) {
            return Mth.clamp(dt / 12.5f, 0.20f, 1.25f);
        }
        return Mth.clamp(dt / 12.5f, 0.65f, 1.25f);
    }

    private static int lookupTaczRpm(ResourceLocation gunId) {
        Integer cached = RPM_CACHE.get(gunId);
        if (cached != null) return cached;

        int rpm = resolveTaczRpmReflect(gunId);
        RPM_CACHE.put(gunId, rpm);
        return rpm;
    }

    private static int resolveTaczRpmReflect(ResourceLocation gunId) {
        if (!taczChecked) {
            synchronized (ProcCoefficientHelper.class) {
                if (!taczChecked) {
                    try {
                        Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI");
                        timelessGetCommonIndex = api.getMethod("getCommonGunIndex", ResourceLocation.class);
                    } catch (Throwable ignored) {
                        timelessGetCommonIndex = null;
                    }
                    taczChecked = true;
                }
            }
        }
        if (timelessGetCommonIndex == null) return 0;
        try {
            Object opt = timelessGetCommonIndex.invoke(null, gunId);
            if (opt instanceof java.util.Optional<?> o && o.isPresent()) {
                Object index = o.get();
                Method getGunData = index.getClass().getMethod("getGunData");
                Object gunData = getGunData.invoke(index);
                if (gunData != null) {
                    try {
                        Method getRpm = gunData.getClass().getMethod("getRoundsPerMinute");
                        Object v = getRpm.invoke(gunData);
                        if (v instanceof Number n) return Math.max(0, n.intValue());
                    } catch (NoSuchMethodException ignored) {
                        // 某些版本可能是重载方法 getRoundsPerMinute(FireMode)
                        try {
                            Method getFireMode = gunData.getClass().getMethod("getFireModeSet");
                            Object modes = getFireMode.invoke(gunData);
                            if (modes instanceof Iterable<?> it) {
                                for (Object mode : it) {
                                    if (mode == null) continue;
                                    Method getRpm = gunData.getClass().getMethod("getRoundsPerMinute", mode.getClass());
                                    Object v = getRpm.invoke(gunData, mode);
                                    if (v instanceof Number n && n.intValue() > 0) return n.intValue();
                                }
                            }
                        } catch (Throwable ignored2) {
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static void clearAll() {
        LAST_RANGED_HIT.clear();
        LAST_BARRAGE_RANGED_HIT.clear();
    }
}

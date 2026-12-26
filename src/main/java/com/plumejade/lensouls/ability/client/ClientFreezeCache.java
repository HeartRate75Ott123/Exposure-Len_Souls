package com.plumejade.lensouls.ability.client;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;

import java.util.UUID;

/**
 * 客户端时间定格状态缓存（含剩余冷却比例供取景框冷却叠加层读取）。
 */
public class ClientFreezeCache {

    private static volatile boolean timeFrozen = false;
    private static final IntOpenHashSet frozenEntities = new IntOpenHashSet();
    private static volatile UUID sourceUuid;
    private static volatile boolean testMode = false;

    private static volatile long syncNanos;
    private static volatile float cooldownRemainingSec;
    private static volatile float cooldownMaxSec = 5.0F;

    public static void updateFreeze(boolean frozen, int[] ids, UUID source) {
        updateFreeze(frozen, ids, source, frozen ? 100 : 0, 100);
    }

    public static void updateFreeze(boolean frozen, int[] ids, UUID source, int cdTicks, int cdMaxTicks) {
        boolean wasFrozen = timeFrozen;
        timeFrozen = frozen;
        sourceUuid = frozen ? source : null;
        frozenEntities.clear();
        if (frozen && ids != null) {
            for (int id : ids) {
                frozenEntities.add(id);
            }
        }
        cooldownMaxSec = Math.max(0.5F, cdMaxTicks / 20.0F);
        cooldownRemainingSec = frozen ? Math.max(0.0F, cdTicks / 20.0F) : 0.0F;
        syncNanos = System.nanoTime();

        if (!wasFrozen && frozen && ids != null && ids.length > 0 && isFreezeSource()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.playSound(com.plumejade.lensouls.sound.ModSounds.TIME_FREEZE.get(), 1.0F, 1.0F);
            }
        }
    }

    /** 当前时间定格剩余冷却比例 [0..1]（0 = 已就绪；仅触发者本人可见）。 */
    public static float getCooldownFraction() {
        if (!timeFrozen || cooldownRemainingSec <= 0.0F || !isFreezeSource()) return 0.0F;
        float elapsed = (System.nanoTime() - syncNanos) / 1.0E9F;
        float left = Math.max(0.0F, cooldownRemainingSec - elapsed);
        return Math.min(1.0F, left / Math.max(0.5F, cooldownMaxSec));
    }

    public static boolean isFrozen(int entityId) {
        if (testMode) {
            var mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.getId() == entityId) return true;
        }
        return timeFrozen && frozenEntities.contains(entityId);
    }

    public static IntOpenHashSet getFrozenEntityIds() {
        return frozenEntities;
    }

    public static boolean hasAnyFrozen() {
        return timeFrozen;
    }

    public static boolean isTimeFrozen() {
        return timeFrozen;
    }

    public static boolean isFreezeSource() {
        if (!timeFrozen) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        if (testMode) return true;
        UUID source = sourceUuid;
        return source != null && source.equals(mc.player.getUUID());
    }

    public static boolean isTestMode() {
        return testMode;
    }

    public static void setTestMode(boolean value) {
        testMode = value;
    }

    public static void toggleTestMode() {
        testMode = !testMode;
    }

    public static void clear() {
        timeFrozen = false;
        sourceUuid = null;
        cooldownRemainingSec = 0.0F;
        frozenEntities.clear();
    }
}

package com.plumejade.lensouls.combat;

import com.plumejade.lensouls.boss.StunPauseHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「破招反击（counter_riposte）」窗口追踪器。
 * <p>
 * 触发源：蓝槽弹反成功、黄金反制窗拍照命中、破刹定身。
 * 窗口内玩家的 {@code counter_riposte} 弹幕获得 ×1.45 独立超载与 25% 穿抗。
 */
public final class CounterRiposteTracker {

    private static final Map<UUID, Long> EXPIRY = new ConcurrentHashMap<>();

    private CounterRiposteTracker() {}

    public static void grant(ServerPlayer player, int ticks) {
        if (player == null || ticks <= 0) return;
        long now = player.level().getGameTime();
        long until = now + ticks;
        EXPIRY.merge(player.getUUID(), until, Math::max);
    }

    public static boolean isActive(ServerPlayer player, @Nullable LivingEntity target) {
        if (target != null && StunPauseHelper.isToughnessBroken(target)) return true;
        if (player == null) return false;
        Long until = EXPIRY.get(player.getUUID());
        if (until == null) return false;
        long now = player.level().getGameTime();
        if (now > until) {
            EXPIRY.remove(player.getUUID(), until);
            return false;
        }
        return true;
    }

    public static void clear(UUID uuid) {
        EXPIRY.remove(uuid);
    }

    public static void clearAll() {
        EXPIRY.clear();
    }
}

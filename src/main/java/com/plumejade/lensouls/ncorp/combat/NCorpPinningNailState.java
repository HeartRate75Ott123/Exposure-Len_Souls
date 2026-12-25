package com.plumejade.lensouls.ncorp.combat;

import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 原作机制「定格尖钉（Pinning Nail）」层数管理器（服务端）。
 * <p>
 * 上限 10 层，8 秒无新叠加自动清零；
 * 命中「沉重猛击第 3 击」或「定格拍摄对象快门」时触发<b>震颤引爆</b>。
 */
public final class NCorpPinningNailState {
    private static final int MAX_STACKS = 10;
    private static final long EXPIRE_MS = 8_000L;

    private record Entry(int stacks, long lastMs) {}
    private static final Map<UUID, Entry> STACKS = new HashMap<>();

    private NCorpPinningNailState() {}

    public static int get(UUID playerId) {
        Entry e = STACKS.get(playerId);
        if (e == null) return 0;
        if (System.currentTimeMillis() - e.lastMs > EXPIRE_MS) {
            STACKS.remove(playerId);
            return 0;
        }
        return e.stacks;
    }

    public static int add(ServerPlayer player, int amount) {
        int next = Math.min(MAX_STACKS, get(player.getUUID()) + Math.max(1, amount));
        STACKS.put(player.getUUID(), new Entry(next, System.currentTimeMillis()));
        // 轻微减速与流血压力（绝不复刻旧版 15s 255 级坐牢迟缓）
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, next >= 6 ? 1 : 0, false, false, true));
        return next;
    }

    /** 触发震颤引爆：返回引爆层数（并扣减最多 6 层，施加短暂定身感）。 */
    public static int detonate(ServerPlayer player) {
        int cur = get(player.getUUID());
        if (cur <= 0) return 0;
        int burst = Math.min(cur, 6);
        int left = cur - burst;
        if (left <= 0) STACKS.remove(player.getUUID());
        else STACKS.put(player.getUUID(), new Entry(left, System.currentTimeMillis()));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 2, false, false, true));
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                ModSounds.LEVEL2_STAFF_PASSIVE.get(), SoundSource.HOSTILE, 1.35F, 1.0F);
        return burst;
    }

    public static void clear(UUID playerId) {
        STACKS.remove(playerId);
    }

    public static void clearAll() {
        STACKS.clear();
    }
}

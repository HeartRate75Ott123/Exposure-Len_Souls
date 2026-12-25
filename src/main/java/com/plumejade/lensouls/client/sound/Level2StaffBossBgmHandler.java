package com.plumejade.lensouls.client.sound;

import com.plumejade.lensouls.entity.Level2StaffBossEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * N公司2级员工 BGM 控制器（客户端）—— 仿 Legendary-Monsters {@code BossMusicPlayer}。
 * <p>
 * 每客户端 tick 检测玩家 32 格内最近的 {@link Level2StaffBossEntity}：
 * <ul>
 *   <li>在范围内 → 确保 BGM 实例在播放（单例复用），目标音量按距离 0~32 线性映射；</li>
 *   <li>离开范围 / 无 Boss → 目标音量归零，实例淡出后自动停止。</li>
 * </ul>
 * 音量平滑由 {@link Level2StaffBgmSound#tick()} 实现。
 */
public class Level2StaffBossBgmHandler {

    private static final double RANGE = 32.0D;
    private static final double FULL_VOLUME_RANGE = 8.0D;

    private static final Set<Level2StaffBossEntity> LIVE_BOSSES =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static Level2StaffBgmSound active;

    private Level2StaffBossBgmHandler() {}

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof Level2StaffBossEntity boss) {
            LIVE_BOSSES.add(boss);
        }
    }

    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof Level2StaffBossEntity boss) {
            LIVE_BOSSES.remove(boss);
        }
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            LIVE_BOSSES.clear();
        }
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        if (LIVE_BOSSES.isEmpty() && active == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Player player = mc.player;
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();

        // 最近的 Boss（保留原 AABB.ofSize(pos, 64, 64, 64) 判定）
        Level2StaffBossEntity nearest = null;
        double bestDist = Double.MAX_VALUE;
        var it = LIVE_BOSSES.iterator();
        while (it.hasNext()) {
            Level2StaffBossEntity e = it.next();
            if (e.isRemoved() || e.level() != mc.level) {
                it.remove();
                continue;
            }
            if (!e.isAlive()) continue;
            if (Math.abs(e.getX() - px) > RANGE || Math.abs(e.getY() - py) > RANGE || Math.abs(e.getZ() - pz) > RANGE) {
                continue;
            }
            double d = player.distanceToSqr(e);
            if (d < bestDist) {
                bestDist = d;
                nearest = e;
            }
        }

        SoundManager sm = mc.getSoundManager();

        if (nearest == null) {
            // 无 Boss 在范围：目标音量归零（实例内淡出后自动 stop）
            if (active != null) {
                active.setTargetVolume(0f);
            }
            return;
        }

        // 目标音量：0~FULL 满音量，FULL~RANGE 线性降为 0
        double dist = Math.sqrt(bestDist);
        float target = (float) net.minecraft.util.Mth.clamp(
                1.0D - (dist - FULL_VOLUME_RANGE) / (RANGE - FULL_VOLUME_RANGE), 0.0D, 1.0D);

        if (active == null) {
            active = new Level2StaffBgmSound(nearest);
            sm.play(active);
        } else if (active.getBoss() != nearest) {
            // 目标 Boss 变化：复用同一实例（同 BGM），仅重绑目标，不重建避免打断
            active.setBoss(nearest);
        }
        // 仿 Legendary-Monsters BossMusicPlayer：声道缺失（如大退重进后 SoundManager 重建清空）时，
        // 每 tick 用 SoundManager.isActive 检测并重新 play 同一实例，避免 BGM 永久静音
        if (!sm.isActive(active)) {
            sm.play(active);
        }
        active.setTargetVolume(target);
    }

    /** 当前播放实例是否 == 传入实例（单例互斥，供 SoundBossMusic.canPlaySound 判断） */
    public static boolean isCurrent(Level2StaffBgmSound sound) {
        return active == sound;
    }

    /** 实例内部淡出完成后清除引用 */
    public static void clearInstance() {
        active = null;
    }

    /** 断线/重进清理 */
    public static void reset(ClientPlayerNetworkEvent.LoggingOut event) {
        LIVE_BOSSES.clear();
        Minecraft mc = Minecraft.getInstance();
        if (active != null) {
            if (mc.getSoundManager() != null) mc.getSoundManager().stop(active);
            active = null;
        }
    }
}

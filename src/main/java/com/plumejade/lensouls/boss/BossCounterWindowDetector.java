package com.plumejade.lensouls.boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 3 层混合黄金破绽窗口检测器（服务端）。
 * <ul>
 *   <li>第 1 层：反射检测第三方 {@code IAnimatedEntity}（前摇 {@code <=25%} / 后摇 {@code >=75%}）；</li>
 *   <li>第 2 层：原版 {@code swinging}、弹幕发射、攻击玩家后反击窗口、高速骤停；</li>
 *   <li>第 3 层：有目标战斗中每 {@code 7.5s}（150 tick）节奏兜底，确保所有有韧性生物都能稳定出现黄金窗口。</li>
 * </ul>
 * 窗口持续 {@value #WINDOW_TICKS} tick（1.1s），强度呈 {@code sin(pi * u)} 钟形曲线：
 * 边缘 1.5× → 正中心 2.5× 韧性伤害倍率。
 */
public final class BossCounterWindowDetector {

    public static final int WINDOW_TICKS = 22;
    private static final int RETRIGGER_COOLDOWN = 65;
    private static final int RHYTHM_FALLBACK_TICKS = 150;

    private static final class WindowState {
        long startTick = -1000L;
        long lastTriggerTick = -1000L;
        long lastCombatTick = -1000L;
        double prevHorizSpeed;
        boolean wasSwinging;
    }

    private static final Map<UUID, WindowState> STATES = new ConcurrentHashMap<>();

    // 反射缓存：IAnimatedEntity / Animation 接口（无硬编译依赖）
    private static boolean reflectionInitialized;
    private static Class<?> animatedEntityClass;
    private static Method getAnimationMethod;
    private static Method getAnimationTickMethod;
    private static Method getDurationMethod;

    private BossCounterWindowDetector() {
    }

    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Projectile proj)) return;
        Entity owner = proj.getOwner();
        if (owner instanceof LivingEntity le && BossToughnessManager.getInstance().has(le)) {
            tryOpenWindow(le, le.level().getGameTime(), true);
        }
    }

    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim instanceof Player)) return;
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity le && BossToughnessManager.getInstance().has(le)) {
            tryOpenWindow(le, le.level().getGameTime(), true);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }

    /** 每服务端 tick 由 {@link BossToughnessManager#tick()} 调用，推进窗口状态。 */
    public static void tickEntity(LivingEntity entity, BossToughnessData data) {
        if (entity == null || entity.level().isClientSide() || data == null) return;
        UUID id = entity.getUUID();
        if (data.isBroken()) {
            STATES.remove(id);
            return;
        }
        long now = entity.level().getGameTime();
        WindowState st = STATES.computeIfAbsent(id, k -> new WindowState());

        // 1. 反射检测 IAnimatedEntity 动画前/后摇
        if (checkAnimatedWindow(entity)) {
            tryOpenWindow(entity, now, false);
        }

        // 2. 原版挥击上升沿 / 高速骤停
        boolean swinging = entity.swinging;
        if (swinging && !st.wasSwinging) {
            tryOpenWindow(entity, now, false);
        }
        st.wasSwinging = swinging;

        Vec3 vel = entity.getDeltaMovement();
        double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
        if (st.prevHorizSpeed > 0.22D && horiz < st.prevHorizSpeed * 0.42D) {
            tryOpenWindow(entity, now, false);
        }
        st.prevHorizSpeed = horiz;

        // 3. 战斗节奏兜底（目标存在且距上次触发超过 7.5s）
        if (entity instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
            if (st.lastCombatTick < 0L) {
                st.lastCombatTick = now;
            }
            long ref = Math.max(st.lastTriggerTick, st.lastCombatTick);
            if (now - ref >= RHYTHM_FALLBACK_TICKS) {
                tryOpenWindow(entity, now, false);
            }
        } else {
            st.lastCombatTick = -1000L;
        }
    }

    public static void remove(UUID entityId) {
        STATES.remove(entityId);
    }

    public static void clear() {
        STATES.clear();
    }

    /** 当前窗口强度 [0..1]（0 = 无窗口，1 = 黄金窗口正中心）。 */
    public static float getWindowFactor(LivingEntity entity) {
        if (entity == null || entity.level() == null) return 0.0F;
        WindowState st = STATES.get(entity.getUUID());
        if (st == null || st.startTick < 0L) return 0.0F;
        long elapsed = entity.level().getGameTime() - st.startTick;
        if (elapsed < 0L || elapsed >= WINDOW_TICKS) return 0.0F;
        float u = (float) elapsed / (float) WINDOW_TICKS;
        return (float) Math.sin(Math.PI * u);
    }

    private static void tryOpenWindow(LivingEntity entity, long now, boolean urgent) {
        BossToughnessData data = BossToughnessManager.getInstance().get(entity);
        if (data == null || data.isBroken()) return;
        WindowState st = STATES.computeIfAbsent(entity.getUUID(), k -> new WindowState());
        long minCd = urgent ? 36L : RETRIGGER_COOLDOWN;
        if (now - st.lastTriggerTick < minCd) return;
        // 避免和已激活的窗口重叠
        if (now - st.startTick < WINDOW_TICKS) return;
        st.startTick = now;
        st.lastTriggerTick = now;
        st.lastCombatTick = now;
    }

    /** 教学场专用：强制开启一次标准黄金破绽窗口（实体未破韧时生效）。 */
    public static void forceOpenWindow(LivingEntity entity) {
        if (entity == null || entity.level() == null || entity.level().isClientSide()) return;
        BossToughnessData data = BossToughnessManager.getInstance().get(entity);
        if (data == null || data.isBroken()) return;
        long now = entity.level().getGameTime();
        WindowState st = STATES.computeIfAbsent(entity.getUUID(), k -> new WindowState());
        st.startTick = now;
        st.lastTriggerTick = now;
        st.lastCombatTick = now;
    }

    private static boolean checkAnimatedWindow(LivingEntity entity) {
        if (!reflectionInitialized) {
            reflectionInitialized = true;
            try {
                animatedEntityClass = Class.forName("com.github.L_Ender.lionfishapi.server.animation.IAnimatedEntity");
                getAnimationMethod = animatedEntityClass.getMethod("getAnimation");
                getAnimationTickMethod = animatedEntityClass.getMethod("getAnimationTick");
                Class<?> animClass = Class.forName("com.github.L_Ender.lionfishapi.server.animation.Animation");
                getDurationMethod = animClass.getMethod("getDuration");
            } catch (Throwable ignored) {
                animatedEntityClass = null;
            }
        }
        if (animatedEntityClass == null || !animatedEntityClass.isInstance(entity)) return false;
        try {
            Object anim = getAnimationMethod.invoke(entity);
            if (anim == null) return false;
            int dur = (int) getDurationMethod.invoke(anim);
            if (dur < 10) return false;
            int tick = (int) getAnimationTickMethod.invoke(entity);
            float p = (float) tick / (float) dur;
            return (p >= 0.02F && p <= 0.25F) || (p >= 0.75F && p <= 0.98F);
        } catch (Throwable ignored) {
            return false;
        }
    }
}

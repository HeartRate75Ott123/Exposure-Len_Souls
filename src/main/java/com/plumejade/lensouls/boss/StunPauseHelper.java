package com.plumejade.lensouls.boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * 定身暂停判定（common：服务端/客户端共用）。
 * <p>
 * 破刹（韧性清空）与时间定格共用「暂停实体刻」逻辑：
 * 判定在 {@code level().isClientSide} 分支内引用客户端类（惰性类加载，
 * 服务端不执行该分支不会加载客户端类）。
 * 多部件 / 多体节实体自动经 {@link BossPartGroupResolver} 跟随根 Boss 同步冻结/解冻。
 */
public final class StunPauseHelper {

    private static final Map<Class<?>, Predicate<Entity>> EXEMPT_CACHE = new ConcurrentHashMap<>();

    private StunPauseHelper() {}

    public static boolean isExemptFromStun(Entity entity) {
        if (entity == null) return false;
        if (entity instanceof com.plumejade.lensouls.entity.Level2StaffBossEntity staff) {
            return staff.isPhaseTransitionInvulnerable();
        }
        if (entity instanceof com.plumejade.lensouls.wenjing.entity.WenJingEntity wj && wj.isTransitioning()) {
            return true;
        }
        if (entity instanceof com.plumejade.lensouls.jicanggui.entity.JicangguiEntity jcg
                && (jcg.isTransitioning() || jcg.isCutsceneLocked() || jcg.isRetreatFading())) {
            return true;
        }
        Predicate<Entity> ext = EXEMPT_CACHE.computeIfAbsent(entity.getClass(), StunPauseHelper::buildExternalExempt);
        return ext.test(entity);
    }

    /**
     * Boss 进入转阶段时彻底退出破韧定身与时间定格（服务端调用）。
     */
    public static void clearStunOnPhaseTransition(LivingEntity entity) {
        if (entity == null || entity.level() == null || entity.level().isClientSide) return;
        BossToughnessManager.getInstance().onStunEnd(entity);
        com.plumejade.lensouls.ability.util.TimeFreezeManager.getInstance().releaseEntity(entity);
    }

    /**
     * 实体是否处于定身暂停（破刹或时间定格）——暂停实体刻用。
     */
    public static boolean isStunPaused(Entity entity) {
        if (entity == null || entity.level() == null) return false;
        Entity root = BossPartGroupResolver.resolveRoot(entity);
        if (root == null) root = entity;
        if (isExemptFromStun(root)) {
            return false;
        }
        if (root.level().isClientSide) {
            return BossToughnessClientCache.isStunned(root.getId())
                    || com.plumejade.lensouls.ability.client.ClientFreezeCache.isFrozen(root.getId());
        }
        if (!(root instanceof LivingEntity living)) return false;
        BossToughnessData data = BossToughnessManager.getInstance().get(living);
        if (data != null && data.isBroken()) return true;
        return com.plumejade.lensouls.ability.util.TimeFreezeManager.getInstance().isEntityFrozen(root);
    }

    /**
     * 实体是否处于破刹（韧性清空）——清除无敌帧专用（时间定格不清）。
     */
    public static boolean isToughnessBroken(Entity entity) {
        if (entity == null || entity.level() == null) return false;
        Entity root = BossPartGroupResolver.resolveRoot(entity);
        if (root == null) root = entity;
        if (isExemptFromStun(root)) {
            return false;
        }
        if (root.level().isClientSide) {
            return BossToughnessClientCache.isStunned(root.getId());
        }
        if (!(root instanceof LivingEntity living)) return false;
        BossToughnessData data = BossToughnessManager.getInstance().get(living);
        return data != null && data.isBroken();
    }

    private static Predicate<Entity> buildExternalExempt(Class<?> cls) {
        String name = cls.getName();
        return switch (name) {
            case "net.mayoi.radiationzonereborn.entity.WastelandsTyrantEntity" ->
                    synchedBoolAny(cls, "DATA_sleep", "DATA_in_phase", "DATA_in_sleep_getup");
            case "com.benji.netherman.common.entity.AzazelEntity" ->
                    synchedIntNonZero(cls, "PHASE_STATE");
            case "com.benji.netherman.common.entity.AzazelHumanEntity" ->
                    synchedIntPositive(cls, "DIALOGUE_TICK");
            case "com.github.wal_bos.wrathofpaimon.paimon.entity.PaimonEntity" ->
                    enumNameContains(cls, "state", "FAKE", "AWAKEN", "CUTSCENE", "MERCY", "REVIVAL", "ABANDON", "INTRO", "DEATH");
            case "org.confluence.mod.common.entity.boss.BrainOfCthulhu" ->
                    boolFieldIsFalse(cls, "phase2");
            case "org.confluence.mod.common.entity.boss.HillOfFlesh" ->
                    boolMethodIsTrue(cls, "isInitializing");
            case "org.confluence.mod.common.entity.boss.EaterOfWorlds" ->
                    boolFieldIsTrue(cls, "restructuring");
            case "com.thedecay.entity.TheDecayEntity" ->
                    boolMethodAny(cls, "isCinematic", "isPhase3Transitioning");
            case "com.thedecay.entity.boss.luna.LunaEntity" ->
                    boolMethodIsTrue(cls, "isFightInvulnerable");
            case "com.thedecay.entity.boss.black.BlackEntity" ->
                    enumNameContains(cls, "getState", "TRANSITION", "INTRO", "DIALOGUE", "DYING", "DEAD", "CUTSCENE");
            case "com.thedecay.entity.sylvaneth.SylvanethEntity",
                 "com.thedecay.entity.mirror.MirrorOfRancorEntity" ->
                    enumNameContains(cls, "getState", "INTRO", "TRANSITION", "DEAD", "DYING", "CUTSCENE");
            case "it.yuruni.dog.entity.boss.DevourerHeadEntity" ->
                    enumNameContains(cls, "getPhase", "INTRO", "TRANSITION", "DYING", "DEPARTING");
            default -> e -> false;
        };
    }

    private static Predicate<Entity> boolMethodIsTrue(Class<?> cls, String methodName) {
        Method m = findNoArgMethod(cls, methodName);
        if (m == null) return e -> false;
        return e -> {
            try { return Boolean.TRUE.equals(m.invoke(e)); } catch (Throwable ignored) { return false; }
        };
    }

    private static Predicate<Entity> boolMethodAny(Class<?> cls, String... methodNames) {
        Method[] methods = new Method[methodNames.length];
        for (int i = 0; i < methodNames.length; i++) methods[i] = findNoArgMethod(cls, methodNames[i]);
        return e -> {
            for (Method m : methods) {
                if (m == null) continue;
                try { if (Boolean.TRUE.equals(m.invoke(e))) return true; } catch (Throwable ignored) {}
            }
            return false;
        };
    }

    private static Predicate<Entity> boolFieldIsTrue(Class<?> cls, String fieldName) {
        Field f = findField(cls, fieldName);
        if (f == null) return e -> false;
        return e -> {
            try { return f.getBoolean(e); } catch (Throwable ignored) { return false; }
        };
    }

    private static Predicate<Entity> boolFieldIsFalse(Class<?> cls, String fieldName) {
        Field f = findField(cls, fieldName);
        if (f == null) return e -> false;
        return e -> {
            try { return !f.getBoolean(e); } catch (Throwable ignored) { return false; }
        };
    }

    private static Predicate<Entity> enumNameContains(Class<?> cls, String methodName, String... tokens) {
        Method m = findNoArgMethod(cls, methodName);
        if (m == null) return e -> false;
        return e -> {
            try {
                Object val = m.invoke(e);
                if (val == null) return false;
                String s = val.toString().toUpperCase(java.util.Locale.ROOT);
                for (String t : tokens) {
                    if (s.contains(t)) return true;
                }
            } catch (Throwable ignored) {}
            return false;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate<Entity> synchedBoolAny(Class<?> cls, String... fieldNames) {
        net.minecraft.network.syncher.EntityDataAccessor[] accessors = resolveAccessors(cls, fieldNames);
        return e -> {
            for (var acc : accessors) {
                if (acc == null) continue;
                try {
                    if (Boolean.TRUE.equals(e.getEntityData().get(acc))) return true;
                } catch (Throwable ignored) {}
            }
            return false;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate<Entity> synchedIntNonZero(Class<?> cls, String fieldName) {
        net.minecraft.network.syncher.EntityDataAccessor acc = resolveAccessor(cls, fieldName);
        if (acc == null) return e -> false;
        return e -> {
            try {
                Object v = e.getEntityData().get(acc);
                return v instanceof Integer i && i != 0;
            } catch (Throwable ignored) { return false; }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate<Entity> synchedIntPositive(Class<?> cls, String fieldName) {
        net.minecraft.network.syncher.EntityDataAccessor acc = resolveAccessor(cls, fieldName);
        if (acc == null) return e -> false;
        return e -> {
            try {
                Object v = e.getEntityData().get(acc);
                return v instanceof Integer i && i > 0;
            } catch (Throwable ignored) { return false; }
        };
    }

    private static net.minecraft.network.syncher.EntityDataAccessor<?>[] resolveAccessors(Class<?> cls, String[] names) {
        var arr = new net.minecraft.network.syncher.EntityDataAccessor<?>[names.length];
        for (int i = 0; i < names.length; i++) arr[i] = resolveAccessor(cls, names[i]);
        return arr;
    }

    private static net.minecraft.network.syncher.EntityDataAccessor<?> resolveAccessor(Class<?> cls, String fieldName) {
        Field f = findField(cls, fieldName);
        if (f == null) return null;
        try {
            Object v = f.get(null);
            return v instanceof net.minecraft.network.syncher.EntityDataAccessor<?> acc ? acc : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findNoArgMethod(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}

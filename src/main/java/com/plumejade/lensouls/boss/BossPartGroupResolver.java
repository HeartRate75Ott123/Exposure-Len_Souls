package com.plumejade.lensouls.boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.entity.PartEntity;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 多部件 / 多体节 Boss 实体组解析器。
 * <p>
 * 将任意子部件、体节或手掌实体统一解析回其根节点 Boss 实体：
 * <ul>
 *   <li>NeoForge 原生 {@link PartEntity} → {@code getParent()}</li>
 *   <li>神明吞噬者 {@code DevourerSegmentEntity} / {@code DevourerTailEntity} → {@code resolveHead()}</li>
 *   <li>汇流 {@code BossWormPart} → {@code getOwner()} / {@code encounterOwner()}</li>
 *   <li>汇流 {@code WallOfFleshPart} / {@code BaseLivingBossPart}（含 {@code SkeletronHand} 等）→ {@code encounterOwner()}</li>
 * </ul>
 * 全部第三方类型仅通过类名与方法缓存反射访问，缺失模组时零报错。
 */
public final class BossPartGroupResolver {

    private static final Method MISSING = resolveMissingSentinel();
    private static final Map<Class<?>, Method> OWNER_METHOD_CACHE = new ConcurrentHashMap<>();

    private BossPartGroupResolver() {}

    private static Method resolveMissingSentinel() {
        try {
            return BossPartGroupResolver.class.getDeclaredMethod("missingSentinel");
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    @SuppressWarnings("unused")
    private static void missingSentinel() {}

    /** 解析至根实体（最多跳 4 层防环）。 */
    public static Entity resolveRoot(Entity entity) {
        if (entity == null) return null;
        Entity cur = entity;
        for (int i = 0; i < 4; i++) {
            Entity next = resolveOneStep(cur);
            if (next == null || next == cur || next.isRemoved()) {
                return cur;
            }
            cur = next;
        }
        return cur;
    }

    /** 解析至根 {@link LivingEntity}；若根非 LivingEntity 则退回原实体。 */
    public static LivingEntity resolveRootLiving(LivingEntity entity) {
        if (entity == null) return null;
        Entity root = resolveRoot(entity);
        return root instanceof LivingEntity le ? le : entity;
    }

    private static Entity resolveOneStep(Entity entity) {
        if (entity instanceof PartEntity<?> part) {
            return part.getParent();
        }
        Class<?> cls = entity.getClass();
        Method m = OWNER_METHOD_CACHE.computeIfAbsent(cls, BossPartGroupResolver::findOwnerMethod);
        if (m == MISSING) return null;
        try {
            Object owner = m.invoke(entity);
            return owner instanceof Entity e ? e : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findOwnerMethod(Class<?> cls) {
        String name = cls.getName();
        boolean isDoG = name.startsWith("it.yuruni.dog.entity.segment.");
        boolean isConf = name.startsWith("org.confluence.mod.common.entity.boss.");
        boolean isBfBoss = name.startsWith("net.unusual.block_factorys_bosses.");
        if (!isDoG && !isConf && !isBfBoss) {
            return MISSING;
        }
        String[] candidates = isDoG
                ? new String[]{"resolveHead"}
                : isBfBoss
                ? new String[]{"getParent", "getOwner"}
                : new String[]{"getOwner", "encounterOwner"};
        for (String methodName : candidates) {
            Method found = findNoArgMethod(cls, methodName);
            if (found != null) {
                found.setAccessible(true);
                return found;
            }
        }
        return MISSING;
    }

    private static Method findNoArgMethod(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                return c.getDeclaredMethod(name);
            } catch (NoSuchMethodException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}

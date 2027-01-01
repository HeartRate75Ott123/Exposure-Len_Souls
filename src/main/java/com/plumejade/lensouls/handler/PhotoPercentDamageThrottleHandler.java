package com.plumejade.lensouls.handler;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

/**
 * 照片弹幕「最大生命百分比伤害」10tick 内置间隔。
 * <p>
 * 带 {@code lensouls:photo_percent} 标记的弹幕（湮灭激光 5%/tick、云筑激光 1%/tick、
 * 利维坦射线、焰魔火球）对同一目标在 10tick 内的后续命中直接把伤害置 0——主动拦截，
 * 不依赖"不清无敌帧"的被动机制（否则其它弹幕帮忙清帧就会绕过）。
 * 键按 (弹幕实体, 目标) 区分：不同弹幕对同一目标、或同一弹幕对不同目标互不影响。
 */
public class PhotoPercentDamageThrottleHandler {

    /** 内置间隔（tick） */
    private static final int INTERVAL = 10;

    /** key=(弹幕实体Id<<32)|目标Id → 最近一次允许结算的 gameTime（仅服务端） */
    private static final Long2LongOpenHashMap LAST_ALLOWED = new Long2LongOpenHashMap();
    private static long lastPrune = Long.MIN_VALUE;

    @SubscribeEvent
    public static void onStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        LAST_ALLOWED.clear();
        lastPrune = Long.MIN_VALUE;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) return;

        Entity direct = event.getSource().getDirectEntity();
        if (direct == null) return;
        var tag = direct.getPersistentData();
        if (!tag.getBoolean("lensouls:photo_proj") || !tag.getBoolean("lensouls:photo_percent")) return;

        LivingEntity target = event.getEntity();
        long now = target.level().getGameTime();
        long key = ((long) direct.getId() << 32) | (target.getId() & 0xFFFFFFFFL);

        long last = LAST_ALLOWED.getOrDefault(key, now - INTERVAL);
        if (now - last < INTERVAL) {
            // 间隔内：该百分比弹幕本次不造成伤害（不取消、不影响其它弹幕）
            event.setNewDamage(0f);
            return;
        }

        LAST_ALLOWED.put(key, now);
        // 去蒸发保护：旧版带 % maxHP 的第三方弹幕放行时，封顶为攻击者面板 × 2.5（最低 12）
        if (event.getSource().getEntity() instanceof LivingEntity owner) {
            double atk = owner.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            float cap = (float) Math.max(12.0, atk * 2.5);
            if (event.getNewDamage() > cap) {
                event.setNewDamage(cap);
            }
        }
        // 同一 gameTime 内新写入的时间绝不可能早于本轮清理阈值。
        if (LAST_ALLOWED.size() > 256 && lastPrune != now) {
            lastPrune = now;
            prune(now - 40);
        }
    }

    private static void prune(long olderThan) {
        var it = LAST_ALLOWED.long2LongEntrySet().fastIterator();
        while (it.hasNext()) {
            if (it.next().getLongValue() < olderThan) it.remove();
        }
    }

    private PhotoPercentDamageThrottleHandler() {}
}

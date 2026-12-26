package com.plumejade.lensouls.boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 定身暂停判定（common：服务端/客户端共用）。
 * <p>
 * 破刹（韧性清空）与时间定格共用「暂停实体刻」逻辑：
 * 判定在 {@code level().isClientSide} 分支内引用客户端类（惰性类加载，
 * 服务端不执行该分支不会加载客户端类）。
 */
public final class StunPauseHelper {

    private StunPauseHelper() {}

    public static boolean isExemptFromStun(Entity entity) {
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
        return false;
    }

    /**
     * Boss 进入转阶段时彻底退出破韧定身与时间定格（服务端调用）：
     * <ul>
     *   <li>解除破韧定身（恢复重力、重置韧性、同步客户端清除红描边/红光效）；</li>
     *   <li>移出时间定格实体集（同步客户端清除蓝描边/蓝光效）。</li>
     * </ul>
     */
    public static void clearStunOnPhaseTransition(LivingEntity entity) {
        if (entity == null || entity.level() == null || entity.level().isClientSide) return;
        BossToughnessManager.getInstance().onStunEnd(entity);
        com.plumejade.lensouls.ability.util.TimeFreezeManager.getInstance().releaseEntity(entity);
    }

    /**
     * 实体是否处于定身暂停（破刹或时间定格）——暂停实体刻用。
     * <p>
     * 客户端：破刹（韧性清空）或时停定身集（{@code ClientFreezeCache}）；
     * 时间定格定身期间客户端实体照常 tick 会造成拉扯，同样跳过。
     */
    public static boolean isStunPaused(Entity entity) {
        if (entity == null || entity.level() == null) return false;
        if (isExemptFromStun(entity)) {
            return false;
        }
        if (entity.level().isClientSide) {
            return BossToughnessClientCache.isStunned(entity.getId())
                    || com.plumejade.lensouls.ability.client.ClientFreezeCache.isFrozen(entity.getId());
        }
        if (!(entity instanceof LivingEntity living)) return false;
        BossToughnessData data = BossToughnessManager.getInstance().get(living);
        if (data != null && data.isBroken()) return true;
        return com.plumejade.lensouls.ability.util.TimeFreezeManager.getInstance().isEntityFrozen(entity);
    }

    /**
     * 实体是否处于破刹（韧性清空）——清除无敌帧专用（时间定格不清）。
     */
    public static boolean isToughnessBroken(Entity entity) {
        if (entity == null || entity.level() == null) return false;
        if (isExemptFromStun(entity)) {
            return false;
        }
        if (entity.level().isClientSide) {
            return BossToughnessClientCache.isStunned(entity.getId());
        }
        if (!(entity instanceof LivingEntity living)) return false;
        BossToughnessData data = BossToughnessManager.getInstance().get(living);
        return data != null && data.isBroken();
    }
}

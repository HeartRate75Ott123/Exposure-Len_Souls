package com.plumejade.lensouls.wenjing.combat;

import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * 文镜时间轴驱动招式抽象基类（支持三阶段门控、类别冷却、情境权重与安全打断收尾）。
 */
public abstract class WenJingAction {

    public enum Category {
        GUN_MELEE,
        BLINK,
        CONSTRUCT,
        SUMMON,
        TELEGRAPH_AOE,
        BARRAGE,
        ULTIMATE,
        TRANSITION
    }

    protected final String id;
    protected final String animName;
    protected final int durationTicks;
    protected final int cooldownTicks;
    protected final double minRange;
    protected final double maxRange;
    protected final int weight;
    protected final int minPhase;
    protected final int maxPhase;
    protected final Category category;

    protected int tick;
    protected boolean finished;

    protected WenJingAction(String id, String animName, int durationTicks, int cooldownTicks,
                            double minRange, double maxRange, int weight,
                            int minPhase, int maxPhase, Category category) {
        this.id = id;
        this.animName = animName;
        this.durationTicks = durationTicks;
        this.cooldownTicks = cooldownTicks;
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.weight = weight;
        this.minPhase = minPhase;
        this.maxPhase = maxPhase;
        this.category = category;
    }

    public String getId() { return id; }
    public String getAnimName() { return animName; }
    public int getDurationTicks() { return durationTicks; }
    public int getCooldownTicks() { return cooldownTicks; }
    public Category getCategory() { return category; }
    public boolean isFinished() { return finished || tick >= durationTicks; }

    public boolean canUse(WenJingEntity boss, LivingEntity target, double dist) {
        int p = boss.getPhase();
        if (p < minPhase || p > maxPhase) return false;
        return dist >= minRange && dist <= maxRange;
    }

    public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
        return weight;
    }

    public final void start(WenJingEntity boss, @Nullable LivingEntity target) {
        this.tick = 0;
        this.finished = false;
        onStart(boss, target);
    }

    public final void tickAction(WenJingEntity boss, @Nullable LivingEntity target) {
        onTick(boss, target, tick);
        tick++;
        if (tick >= durationTicks) {
            finished = true;
        }
    }

    public final void stop(WenJingEntity boss, boolean interrupted) {
        onStop(boss, interrupted);
    }

    protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {}
    protected abstract void onTick(WenJingEntity boss, @Nullable LivingEntity target, int tick);
    protected void onStop(WenJingEntity boss, boolean interrupted) {}
}

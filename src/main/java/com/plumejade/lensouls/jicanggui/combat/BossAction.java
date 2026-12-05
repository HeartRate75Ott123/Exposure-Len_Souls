package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * 时间轴驱动的 Boss 招式抽象基类（支持距离过滤、冷却、权重、以及派生连招分支 {@link #tryBranchNextAction}）。
 */
public abstract class BossAction {

    protected final String id;
    protected final String animName;
    protected final int durationTicks;
    protected final int cooldownTicks;
    protected final double minRange;
    protected final double maxRange;
    protected final int weight;
    protected final int requiredPhase; // 1 = P1, 2 = P2, 0 = 任意/转阶段

    protected int tick;
    protected boolean finished;

    protected BossAction(String id, String animName, int durationTicks, int cooldownTicks,
                         double minRange, double maxRange, int weight, int requiredPhase) {
        this.id = id;
        this.animName = animName;
        this.durationTicks = durationTicks;
        this.cooldownTicks = cooldownTicks;
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.weight = weight;
        this.requiredPhase = requiredPhase;
    }

    public String getId() { return id; }
    public String getAnimName() { return animName; }
    public int getDurationTicks() { return durationTicks; }
    public int getCooldownTicks() { return cooldownTicks; }
    public double getMinRange() { return minRange; }
    public double getMaxRange() { return maxRange; }
    public int getWeight() { return weight; }
    public int getRequiredPhase() { return requiredPhase; }
    public int getTick() { return tick; }
    public boolean isFinished() { return finished || tick >= durationTicks; }

    public boolean canUse(JicangguiEntity boss, LivingEntity target, double dist) {
        if (requiredPhase != 0 && boss.getPhase() != requiredPhase) return false;
        return dist >= minRange && dist <= maxRange;
    }

    public void start(JicangguiEntity boss, @Nullable LivingEntity target) {
        this.tick = 0;
        this.finished = false;
        onStart(boss, target);
    }

    public void step(JicangguiEntity boss, @Nullable LivingEntity target) {
        onTick(boss, target, tick);
        tick++;
    }

    public void stop(JicangguiEntity boss, boolean interrupted) {
        boss.setSwordTrailActive(false);
        boss.setGuardReduction(0.0F);
        onStop(boss, interrupted);
    }

    protected void finishEarly() {
        this.finished = true;
    }

    protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
    }

    protected abstract void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t);

    protected void onStop(JicangguiEntity boss, boolean interrupted) {
    }

    /** 派生连招钩子：每 tick 检查是否立刻无缝衔接下一招。 */
    @Nullable
    public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
        return null;
    }

    /** 快捷转向目标（锁定 yBodyRot 与 yHeadRot）。 */
    protected static void faceTarget(JicangguiEntity boss, @Nullable LivingEntity target, float maxTurnDeg) {
        if (target == null) return;
        double dx = target.getX() - boss.getX();
        double dz = target.getZ() - boss.getZ();
        float desired = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float delta = net.minecraft.util.Mth.wrapDegrees(desired - boss.yBodyRot);
        float step = net.minecraft.util.Mth.clamp(delta, -maxTurnDeg, maxTurnDeg);
        float next = boss.yBodyRot + step;
        boss.setYRot(next);
        boss.yBodyRot = next;
        boss.yHeadRot = next;
    }

    /** 沿当前朝向赋予水平冲刺速度。 */
    protected static void dashForward(JicangguiEntity boss, double speed, double yVel) {
        var fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
        boss.setDeltaMovement(fwd.x * speed, yVel, fwd.z * speed);
        boss.hasImpulse = true;
    }
}

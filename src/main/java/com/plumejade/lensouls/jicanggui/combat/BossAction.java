package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * 时间轴驱动的 Boss 招式抽象基类（支持招式分类、情境感知动态权重、防越位突进、以及派生连招分支）。
 */
public abstract class BossAction {

    /** 招式战术类别（用于类别共享冷却与节奏编排，防止连环投技/无限瞬身/无限远程复读）。 */
    public enum ActionCategory {
        MELEE,
        QUICKSTEP,
        NAV_STEP,
        MOBILITY,
        GRAB,
        RANGED_ZONE,
        COUNTER,
        ULTIMATE,
        TRANSITION
    }

    /** 选招瞬间的战局态势快照，用于让招式根据玩家行为、移动趋势与连段节奏动态调权。 */
    public record CombatContext(
            double dist,
            double absAngleDeg,
            boolean targetBlocking,
            boolean targetUsingItem,
            boolean targetFrozen,
            int recentMeleeHits,
            int kitingTicks,
            int huggingTicks,
            float hpRatio,
            int phase2Ticks,
            double targetRadialSpeed,
            double targetLateralSpeed,
            int comboDepth
    ) {
        public static CombatContext capture(JicangguiEntity boss, LivingEntity target, int comboDepth) {
            double dist = boss.distanceTo(target);
            double dx = target.getX() - boss.getX();
            double dz = target.getZ() - boss.getZ();
            float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
            double absAngle = Math.abs(Mth.wrapDegrees(desiredYaw - boss.yBodyRot));

            boolean blocking = target instanceof Player p && p.isBlocking();
            boolean usingItem = target instanceof Player p && p.isUsingItem() && !p.isBlocking();
            boolean frozen = target.getTicksFrozen() >= 80;

            return new CombatContext(
                    dist,
                    absAngle,
                    blocking,
                    usingItem,
                    frozen,
                    boss.getRecentMeleeHitsCount(),
                    boss.getTimeTargetKitingTicks(),
                    boss.getTimeTargetHuggingTicks(),
                    boss.getHealth() / Math.max(1.0F, boss.getMaxHealth()),
                    boss.getPhase2ElapsedTicks(),
                    boss.getTargetRadialSpeed(target),
                    boss.getTargetLateralSpeed(target),
                    comboDepth
            );
        }
    }

    protected final String id;
    protected final String animName;
    protected final int durationTicks;
    protected final int cooldownTicks;
    protected final double minRange;
    protected final double maxRange;
    protected final int weight;
    protected final int requiredPhase; // 1 = P1, 2 = P2, 0 = 任意/转阶段
    protected final ActionCategory category;

    protected int tick;
    protected boolean finished;

    protected BossAction(String id, String animName, int durationTicks, int cooldownTicks,
                         double minRange, double maxRange, int weight, int requiredPhase) {
        this(id, animName, durationTicks, cooldownTicks, minRange, maxRange, weight, requiredPhase, ActionCategory.MELEE);
    }

    protected BossAction(String id, String animName, int durationTicks, int cooldownTicks,
                         double minRange, double maxRange, int weight, int requiredPhase,
                         ActionCategory category) {
        this.id = id;
        this.animName = animName;
        this.durationTicks = durationTicks;
        this.cooldownTicks = cooldownTicks;
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.weight = weight;
        this.requiredPhase = requiredPhase;
        this.category = category;
    }

    public String getId() { return id; }
    public String getAnimName() { return animName; }
    /** 实际播放的动画剪辑名（支持在 onStart 按真实滑行方向动态切换前/后/左/右垫步动作）。 */
    public String getActiveAnimName() { return animName; }
    public int getDurationTicks() { return durationTicks; }
    public int getCooldownTicks() { return cooldownTicks; }
    public double getMinRange() { return minRange; }
    public double getMaxRange() { return maxRange; }
    public int getWeight() { return weight; }
    public int getRequiredPhase() { return requiredPhase; }
    public ActionCategory getCategory() { return category; }
    public int getTick() { return tick; }
    public boolean isFinished() { return finished || tick >= durationTicks; }

    public boolean canUse(JicangguiEntity boss, LivingEntity target, double dist) {
        if (requiredPhase != 0 && boss.getPhase() != requiredPhase) return false;
        return dist >= minRange && dist <= maxRange;
    }

    /** 根据战局上下文计算动态权重（返回 <= 0 表示当前情境不选用）。 */
    public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
        return weight;
    }

    /** 招式收招后的非出招间隙（>=4t 时会自动由四向寻路小闪无缝填充步法游走/寻路，绝不原地发呆）。 */
    public int getRecoveryTicks(JicangguiEntity boss) {
        boolean p2 = boss.getPhase() == 2;
        var rand = boss.getRandom();
        return switch (category) {
            case QUICKSTEP, NAV_STEP, MOBILITY -> 0;
            case MELEE -> p2 ? 0 : rand.nextInt(3);
            case COUNTER -> p2 ? 1 : 4 + rand.nextInt(3);
            case RANGED_ZONE -> p2 ? 1 : 4 + rand.nextInt(3);
            case GRAB -> p2 ? 2 : 6 + rand.nextInt(3);
            case ULTIMATE -> 5 + rand.nextInt(3);
            case TRANSITION -> 1;
        };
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

    /** 比例阻尼平滑转向目标并同步客户端 CombatYaw（偏角大时敏捷跟进，接近正对时柔顺收束）。 */
    public static void faceTarget(JicangguiEntity boss, @Nullable LivingEntity target, float maxTurnDeg) {
        if (target == null) return;
        double dx = target.getX() - boss.getX();
        double dz = target.getZ() - boss.getZ();
        if (dx * dx + dz * dz < 1.0E-5D) return;
        float desired = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float delta = Mth.wrapDegrees(desired - boss.yBodyRot);
        float step;
        if (maxTurnDeg >= 175.0F || Math.abs(delta) < 1.5F) {
            step = delta;
        } else {
            step = Mth.clamp(delta * 0.62F, -maxTurnDeg, maxTurnDeg);
        }
        float next = Mth.wrapDegrees(boss.yBodyRot + step);
        boss.setCombatYaw(next);
    }

    /** 转向指定世界坐标点（用于火球预判落点与动画朝向 100% 对齐）。 */
    public static void facePoint(JicangguiEntity boss, Vec3 point, float maxTurnDeg) {
        double dx = point.x - boss.getX();
        double dz = point.z - boss.getZ();
        if (dx * dx + dz * dz < 1.0E-5D) return;
        float desired = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float delta = Mth.wrapDegrees(desired - boss.yBodyRot);
        float step = (maxTurnDeg >= 175.0F || Math.abs(delta) < 1.5F)
                ? delta
                : Mth.clamp(delta * 0.65F, -maxTurnDeg, maxTurnDeg);
        boss.setCombatYaw(Mth.wrapDegrees(boss.yBodyRot + step));
    }

    /** 沿当前朝向赋予水平冲刺速度。 */
    protected static void dashForward(JicangguiEntity boss, double speed, double yVel) {
        Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
        boss.setDeltaMovement(fwd.x * speed, yVel, fwd.z * speed);
        boss.hasImpulse = true;
    }

    /**
     * 朝当前锁定朝向进行带地面阻力补偿的防越位突进：
     * 已贴近 {@code stopDist} 内时自动降速急停，避免冲过头穿身导致抓空/刺空；
     * 同时也支持锁定方向让玩家通过侧闪躲开。
     */
    protected static void lungeForward(JicangguiEntity boss, @Nullable LivingEntity target,
                                       double stopDist, double minSpeed, double maxSpeed, double yVel) {
        Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
        double spd;
        if (target != null) {
            double dx = target.getX() - boss.getX();
            double dz = target.getZ() - boss.getZ();
            double horiz = Math.hypot(dx, dz);
            if (horiz <= stopDist) {
                spd = 0.12D;
            } else {
                double dragComp = boss.onGround() ? 1.48D : 1.08D;
                spd = Mth.clamp((horiz - stopDist) * 0.42D * dragComp, minSpeed, maxSpeed);
            }
        } else {
            spd = minSpeed;
        }
        double nextY = yVel > -99.0D ? yVel : boss.getDeltaMovement().y;
        boss.setDeltaMovement(fwd.x * spd, nextY, fwd.z * spd);
        boss.hasImpulse = true;
    }

    /** 沿指定水平单位方向施加物理迅步滑行速度（小闪垫步专用，视觉连贯且不穿墙）。 */
    protected static void glideAlong(JicangguiEntity boss, Vec3 horizDir, double speed, double yVel) {
        double nextY = yVel > -99.0D ? yVel : boss.getDeltaMovement().y;
        boss.setDeltaMovement(horizDir.x * speed, nextY, horizDir.z * speed);
        boss.hasImpulse = true;
    }

    /** 按真实滑行方向相对正前方/右方的投影，映射出对应的前/后/左/右垫步动画名。 */
    protected static String resolveStepAnim(Vec3 glideDir, Vec3 fwd, Vec3 right, String prefix) {
        double dotF = glideDir.x * fwd.x + glideDir.z * fwd.z;
        double dotR = glideDir.x * right.x + glideDir.z * right.z;
        if (Math.abs(dotF) >= Math.abs(dotR)) {
            return prefix + (dotF >= 0.0D ? "_step_fwd" : "_step_back");
        }
        return prefix + (dotR >= 0.0D ? "_step_right" : "_step_left");
    }

    /** 将服务端实测水平速度按前瞻 tick 缩放并限幅，用于火球与地面法阵预判落点。 */
    protected static Vec3 clampHorizontalLead(Vec3 vel, double ticks, double maxLen) {
        Vec3 lead = new Vec3(vel.x * ticks, 0.0D, vel.z * ticks);
        double len = lead.horizontalDistance();
        return len > maxLen ? lead.scale(maxLen / len) : lead;
    }

    /** 探测沿某水平方向滑出指定距离是否会撞墙，用于小闪左右侧翼选路。 */
    protected static boolean isGlidePathClear(JicangguiEntity boss, Vec3 horizDir, double probeDist) {
        Vec3 check = boss.position().add(horizDir.x * probeDist, 0.2D, horizDir.z * probeDist);
        var box = boss.getDimensions(boss.getPose()).makeBoundingBox(check.x, check.y, check.z);
        return boss.level().noCollision(boss, box);
    }
}

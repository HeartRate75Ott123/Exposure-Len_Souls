package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * 四向小闪寻路与步法游走（{@code p1_nav_step} / {@code p2_nav_step}）：
 * <p>
 * 用于替代原版步行/跑步滑行，填补非出招间隙（收招喘息期、目标拉远或被柱子/墙角遮挡时）：
 * <ul>
 *   <li>借助原版 A* {@link Path} 计算真实绕障方向，而非傻直线撞墙；</li>
 *   <li>根据滑行方向相对朝向的投影精准映射 {@code step_fwd / step_back / step_left / step_right} 四向动画；</li>
 *   <li>自动检测 1 格台阶并微跃跨越，落脚即归还调度权给招式引擎，彻底消灭原地发呆。</li>
 * </ul>
 */
public final class NavStepAction extends BossAction {

    private static final int EMERALD_COLOR = 0xFF54FF9A;
    private static final int FROST_COLOR = 0xFF5CF4FF;

    private final boolean phase2;
    private String resolvedAnim;
    private Vec3 glideDir = new Vec3(0.0D, 0.0D, 1.0D);
    private double speedMult = 1.0D;
    private boolean stepUpNeeded;

    public NavStepAction(boolean phase2) {
        super(
                phase2 ? "p2_nav_step" : "p1_nav_step",
                phase2 ? "p2_step_fwd" : "p1_step_fwd",
                phase2 ? 7 : 8,
                0,
                0.0D,
                999.0D,
                0,
                phase2 ? 2 : 1,
                ActionCategory.NAV_STEP
        );
        this.phase2 = phase2;
        this.resolvedAnim = phase2 ? "p2_step_fwd" : "p1_step_fwd";
    }

    @Override
    public String getActiveAnimName() {
        return resolvedAnim;
    }

    @Override
    protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
        if (target == null) {
            finishEarly();
            return;
        }
        faceTarget(boss, target, 180.0F);
        Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
        Vec3 right = HitboxHelper.horizontalRight(fwd);
        double dist = boss.distanceTo(target);
        boolean hasLos = boss.getSensing().hasLineOfSight(target);

        double lat = boss.getTargetLateralSpeed(target);
        double side = Math.abs(lat) > 0.04D
                ? (lat > 0.0D ? 1.0D : -1.0D)
                : (boss.getRandom().nextBoolean() ? 1.0D : -1.0D);

        Vec3 pathDir = computePathfindingDir(boss, target);
        if (!hasLos || dist > 4.8D) {
            // 视线被障碍遮挡或距离偏远：严格沿 A* 寻路节点方向前窜/斜窜贴近目标
            Vec3 baseDir = pathDir != null ? pathDir : fwd;
            glideDir = pickClearOrBase(boss, baseDir, right.scale(side), right.scale(-side), 2.2D);
            speedMult = Mth.clamp(dist / 3.8D, 0.92D, phase2 ? 1.38D : 1.28D);
        } else if (dist < 2.5D) {
            // 过于贴脸时微撤半步/斜退拉出舒适挥剑距离
            Vec3 pDir = fwd.scale(-0.72D).add(right.scale(side * 0.69D)).normalize();
            Vec3 aDir = fwd.scale(-0.72D).add(right.scale(-side * 0.69D)).normalize();
            glideDir = pickClearOrBase(boss, pDir, aDir, right.scale(side), 2.1D);
            speedMult = 0.88D;
        } else {
            // 中近距非出招喘息期：顺滑横向侧步游走切角，既有呼吸感又绝不站桩发呆
            Vec3 pDir = fwd.scale(0.18D).add(right.scale(side * 0.98D)).normalize();
            Vec3 aDir = fwd.scale(0.18D).add(right.scale(-side * 0.98D)).normalize();
            glideDir = pickClearOrBase(boss, pDir, aDir, pathDir != null ? pathDir : fwd, 2.5D);
            speedMult = phase2 ? 1.08D : 0.96D;
        }

        stepUpNeeded = needsStepUp(boss, glideDir);
        resolvedAnim = resolveStepAnim(glideDir, fwd, right, phase2 ? "p2" : "p1");
        boss.playBossSound(JicangguiSounds.DASH.get(), 0.60F, phase2 ? 1.46F : 1.40F);
    }

    @Override
    protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
        faceTarget(boss, target, 45.0F);
        double base = phase2 ? 0.94D : 0.84D;
        if (t == 1) {
            double yVel = stepUpNeeded ? 0.44D : 0.14D;
            glideAlong(boss, glideDir, base * speedMult, yVel);
            boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F,
                    phase2 ? FROST_COLOR : EMERALD_COLOR, 6);
        } else if (t == 2) {
            glideAlong(boss, glideDir, (base * 0.90D) * speedMult, -100.0D);
        } else if (t == 3) {
            glideAlong(boss, glideDir, (base * 0.72D) * speedMult, -100.0D);
        } else if (t == 4) {
            glideAlong(boss, glideDir, (base * (phase2 ? 0.34D : 0.48D)) * speedMult, -100.0D);
            if (phase2) faceTarget(boss, target, 70.0F);
        } else if (!phase2 && t == 5) {
            glideAlong(boss, glideDir, (base * 0.18D) * speedMult, -100.0D);
            faceTarget(boss, target, 70.0F);
        }
    }

    /** 使用原版 PathNavigation 计算真实 A* 寻路路径，取出前方第一个有效路径节点方向。 */
    @Nullable
    private static Vec3 computePathfindingDir(JicangguiEntity boss, LivingEntity target) {
        Path path = boss.getNavigation().createPath(target, 0);
        if (path == null || path.getNodeCount() == 0) return null;
        double bx = boss.getX();
        double bz = boss.getZ();
        int count = path.getNodeCount();
        for (int i = 0; i < Math.min(count, 4); i++) {
            Node node = path.getNode(i);
            double dx = (node.x + 0.5D) - bx;
            double dz = (node.z + 0.5D) - bz;
            double len = Math.hypot(dx, dz);
            if (len >= 1.05D) {
                return new Vec3(dx / len, 0.0D, dz / len);
            }
        }
        Node last = path.getNode(count - 1);
        double dx = (last.x + 0.5D) - bx;
        double dz = (last.z + 0.5D) - bz;
        double len = Math.hypot(dx, dz);
        return len > 0.15D ? new Vec3(dx / len, 0.0D, dz / len) : null;
    }

    private static Vec3 pickClearOrBase(JicangguiEntity boss, Vec3 primary, Vec3 alt1, Vec3 alt2, double dist) {
        if (isGlidePathClear(boss, primary, dist) || needsStepUp(boss, primary)) return primary;
        if (isGlidePathClear(boss, alt1, dist) || needsStepUp(boss, alt1)) return alt1;
        if (isGlidePathClear(boss, alt2, dist) || needsStepUp(boss, alt2)) return alt2;
        return primary;
    }

    /** 检测滑行方向前方 1 格是否为可跨越的 1 格高台阶（脚部受阻但上方 2 格通畅）。 */
    private static boolean needsStepUp(JicangguiEntity boss, Vec3 dir) {
        Vec3 probe = boss.position().add(dir.x * 0.95D, 0.15D, dir.z * 0.95D);
        BlockPos feet = BlockPos.containing(probe.x, probe.y, probe.z);
        var level = boss.level();
        boolean feetBlocked = !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty();
        if (!feetBlocked) return false;
        boolean headClear = level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty();
        return headClear;
    }
}

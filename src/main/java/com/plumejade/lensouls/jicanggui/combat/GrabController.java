package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.GrabSyncPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 服务端权威投技控制器（4 种招牌投技 + 硬超时与断线/死亡防卡死协议 + 挣扎减伤 QTE）。
 * <p>
 * 保证任何异常终止（Boss 死亡、转阶段、招式中断、目标切创造/死亡/离线/超距 12 格或硬超时）
 * 都会立刻补发 {@code GrabSyncPayload(false, ...)} 归还玩家重力与操控权。
 */
public final class GrabController {

    public enum GrabPose {
        /** P1 投技①：瞬身单手掐脖举高喷火（赤炎焚面） */
        IGNI_BURN,
        /** P1 投技②：掐脖提拉 → 暴力重踢轰飞 */
        CHOKE_KICK,
        /** P1 投技③：按压控制 → 巨剑斩首处决（支持挣扎 QTE 减伤） */
        BEHEAD_EXECUTION,
        /** P2 投技：极冰锁喉冻僵 → 放大熔岩巨剑贯穿 */
        FROST_PIERCE
    }

    private static final int MAX_HARD_TIMEOUT = 60;

    private final JicangguiEntity boss;
    @Nullable
    private UUID targetUuid;
    @Nullable
    private GrabPose pose;
    private int remainingTicks;
    private int elapsedTicks;
    private int struggleCount;

    public GrabController(JicangguiEntity boss) {
        this.boss = boss;
    }

    public boolean isGrabbing() {
        return targetUuid != null;
    }

    public int getStruggleCount() {
        return struggleCount;
    }

    /** 获取挣扎 QTE 带来的减伤系数（最多减免 30% 终结伤害）。 */
    public float getStruggleDamageMultiplier() {
        int clamped = Math.min(8, struggleCount);
        return 1.0F - (clamped / 8.0F) * 0.30F;
    }

    public boolean startGrab(LivingEntity target, GrabPose pose, int durationTicks) {
        if (target == null || !target.isAlive() || boss.isTransitioning()) return false;
        if (target instanceof ServerPlayer sp && (sp.isCreative() || sp.isSpectator())) return false;
        if (isGrabbing()) releaseGrab();

        this.targetUuid = target.getUUID();
        this.pose = pose;
        this.remainingTicks = Math.min(MAX_HARD_TIMEOUT, Math.max(4, durationTicks));
        this.elapsedTicks = 0;
        this.struggleCount = 0;
        boss.setGrabbedEntityId(target.getId());
        syncTarget(target);
        return true;
    }

    public void onPlayerStruggle(ServerPlayer sp) {
        if (targetUuid == null || !targetUuid.equals(sp.getUUID())) return;
        struggleCount++;
    }

    @Nullable
    public LivingEntity getGrabbedTarget() {
        if (targetUuid == null || !(boss.level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(targetUuid);
        return e instanceof LivingEntity le ? le : null;
    }

    public void tick() {
        if (targetUuid == null) return;
        LivingEntity target = getGrabbedTarget();

        // 严格防卡死条件检查
        if (target == null
                || !target.isAlive()
                || target.isRemoved()
                || !boss.isAlive()
                || boss.isRemoved()
                || boss.isTransitioning()
                || remainingTicks <= 0
                || target.distanceToSqr(boss) > 144.0D
                || (target instanceof ServerPlayer sp && (sp.hasDisconnected() || sp.isCreative() || sp.isSpectator()))) {
            releaseGrab();
            return;
        }

        syncTarget(target);
        remainingTicks--;
        elapsedTicks++;
    }

    private void syncTarget(LivingEntity target) {
        Vec3 anchor = computeAnchorPos(target);
        target.setDeltaMovement(Vec3.ZERO);
        target.hasImpulse = true;
        target.fallDistance = 0.0F;
        target.teleportTo(anchor.x, anchor.y, anchor.z);

        if (target instanceof ServerPlayer sp) {
            boolean lookAtBoss = pose == GrabPose.IGNI_BURN || pose == GrabPose.BEHEAD_EXECUTION || pose == GrabPose.FROST_PIERCE;
            PacketDistributor.sendToPlayer(sp, new GrabSyncPayload(
                    true, boss.getId(), anchor.x, anchor.y, anchor.z, lookAtBoss, pose != null ? pose.ordinal() : 0));
        }
    }

    /**
     * 计算目标脚部锚点坐标：以目标脖颈高度（约 {@code bbHeight * 0.76}，玩家 1.8m ≈ 1.37 格）
     * 精准对齐 Boss 右手掌心（{@code hand_r_anchor} 的骨骼 FK 轨迹），避免变成“托脚”。
     */
    private Vec3 computeAnchorPos(LivingEntity target) {
        Vec3 forward = HitboxHelper.horizontalForward(boss.yBodyRot);
        Vec3 right = HitboxHelper.horizontalRight(forward);
        double neckOffset = Mth.clamp(target.getBbHeight() * 0.76D, 0.45D, 1.85D);
        if (pose == null) {
            double feetY = Math.max(0.05D, 2.0D - neckOffset);
            return boss.position().add(forward.scale(1.15D)).add(0.0D, feetY, 0.0D);
        }
        return switch (pose) {
            case IGNI_BURN -> {
                // 段 1（抬臂掐脖喷火，T<41）：略拉远至 fwd=1.32 使第一人称能完整看清 Boss 上半身与右臂轮廓
                // 段 2（T=41..42 短蓄内收）：轻微向 Boss 左侧回拉，制造“先蓄再甩”反差
                // 段 3（T=43..45 松手右甩前冲弧）：沿右臂 FK 甩动方向大幅向 Boss 右前方扫出，让第一人称清晰看到有力右甩
                double lift = Mth.clamp(elapsedTicks / 6.0D, 0.0D, 1.0D);
                double ease = 1.0D - (1.0D - lift) * (1.0D - lift);
                double fwdDist = Mth.lerp(ease, 1.36D, 1.32D);
                double rightOff = 0.16D;
                double handY = Mth.lerp(ease, 1.92D, 2.38D);

                int actTick = boss.getActionTick();
                if (actTick >= 41 && actTick <= 42) {
                    double coil = Mth.clamp((actTick - 40) / 2.0D, 0.0D, 1.0D);
                    fwdDist = Mth.lerp(coil, 1.32D, 1.24D);
                    rightOff = Mth.lerp(coil, 0.16D, -0.06D);
                    handY = Mth.lerp(coil, 2.38D, 2.44D);
                } else if (actTick >= 43) {
                    double fling = Mth.clamp((actTick - 42) / 3.0D, 0.0D, 1.0D);
                    double flingEase = fling * fling * (3.0D - 2.0D * fling);
                    fwdDist = Mth.lerp(flingEase, 1.24D, 1.68D);
                    rightOff = Mth.lerp(flingEase, -0.06D, 1.05D);
                    handY = Mth.lerp(flingEase, 2.44D, 1.98D);
                }

                double feetY = Math.max(0.05D, handY - neckOffset);
                yield boss.position()
                        .add(forward.scale(fwdDist))
                        .add(right.scale(rightOff))
                        .add(0.0D, feetY, 0.0D);
            }
            case CHOKE_KICK -> {
                // 掐脖稍提离地（掌心 ≈ 1.92 格），使目标胸腹正好对准随后回旋重踢的踢击高度
                double feetY = Math.max(0.05D, 1.92D - neckOffset);
                yield boss.position()
                        .add(forward.scale(1.18D))
                        .add(right.scale(0.12D))
                        .add(0.0D, feetY, 0.0D);
            }
            case BEHEAD_EXECUTION -> {
                double lift = Mth.clamp(elapsedTicks / 5.0D, 0.0D, 1.0D);
                double handY = Mth.lerp(lift, 1.80D, 2.06D);
                double feetY = Math.max(0.05D, handY - neckOffset);
                yield boss.position()
                        .add(forward.scale(1.14D))
                        .add(right.scale(0.10D))
                        .add(0.0D, feetY, 0.0D);
            }
            case FROST_PIERCE -> {
                // 段 1（锁喉冻结期 elapsed 0..13）：右手掐脖提离地面并对齐寒冰右掌（FK: F≈1.15, R≈-0.18, Y≈2.10）
                // 段 2（巨剑贯穿定身期 elapsed 14+）：右手松开瞬间将冻僵目标定格在 1.5x 熔岩巨剑刺穿中轴上（F≈1.78, Y≈0.32）
                double lift = Mth.clamp(elapsedTicks / 5.0D, 0.0D, 1.0D);
                double impale = Mth.clamp((elapsedTicks - 13) / 4.0D, 0.0D, 1.0D);
                double impaleEase = impale * impale * (3.0D - 2.0D * impale);

                double fwdDist = Mth.lerp(impaleEase, Mth.lerp(lift, 1.15D, 1.24D), 1.78D);
                double rightOff = Mth.lerp(impaleEase, -0.18D, 0.24D);
                double holdFeetY = Math.max(0.12D, Mth.lerp(lift, 1.92D, 2.12D) - neckOffset);
                double feetY = Mth.lerp(impaleEase, holdFeetY, 0.30D);
                yield boss.position()
                        .add(forward.scale(fwdDist))
                        .add(right.scale(rightOff))
                        .add(0.0D, feetY, 0.0D);
            }
        };
    }

    public void releaseGrab() {
        LivingEntity target = getGrabbedTarget();
        this.targetUuid = null;
        this.pose = null;
        this.remainingTicks = 0;
        this.elapsedTicks = 0;
        boss.setGrabbedEntityId(-1);

        if (target instanceof ServerPlayer sp && !sp.hasDisconnected()) {
            PacketDistributor.sendToPlayer(sp, new GrabSyncPayload(
                    false, boss.getId(), target.getX(), target.getY(), target.getZ(), false, 0));
        }
    }
}

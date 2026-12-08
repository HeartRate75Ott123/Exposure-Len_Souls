package com.plumejade.lensouls.jicanggui.combat;

import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 精确几何判定库（扇形 / 旋转有向包围盒 OBB / 环形 / 直线火道），拒绝粗暴 AABB 判定。
 * 所有伤害均严格过滤队友/不可选中实体，支持可选的烈焰灼烧、深度冰冻与破盾效果。
 */
public final class HitboxHelper {

    public enum ElementTag {
        NONE,
        FIRE,
        FROST
    }

    private HitboxHelper() {
    }

    /** 根据 yBodyRot 计算水平前向量（Minecraft 坐标系：yaw=0 朝 +Z，yaw=90 朝 -X）。 */
    public static Vec3 horizontalForward(float yawDeg) {
        double rad = Math.toRadians(yawDeg);
        return new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
    }

    /** 水平右向量（垂直于 forward，右手系）。 */
    public static Vec3 horizontalRight(Vec3 forward) {
        return new Vec3(-forward.z, 0.0D, forward.x);
    }

    /** 精确扇形判定：水平距离 <= radius，高度差在 [yMin, yMax]，夹角 <= halfAngleDeg。 */
    public static List<LivingEntity> hitSector(JicangguiEntity boss, double radius, double halfAngleDeg,
                                               double yMinOffset, double yMaxOffset,
                                               float damage, double knockback, double liftY,
                                               ElementTag element, boolean breakShield) {
        List<LivingEntity> hits = new ArrayList<>();
        Vec3 origin = boss.position();
        Vec3 forward = horizontalForward(boss.yBodyRot);
        double cosLimit = Math.cos(Math.toRadians(halfAngleDeg));
        AABB search = new AABB(origin.x - radius - 1.0, origin.y + yMinOffset - 1.0, origin.z - radius - 1.0,
                origin.x + radius + 1.0, origin.y + yMaxOffset + 2.5, origin.z + radius + 1.0);

        for (LivingEntity target : boss.level().getEntitiesOfClass(LivingEntity.class, search)) {
            if (!isValidTarget(boss, target)) continue;
            Vec3 rel = target.position().subtract(origin);
            double dy = target.getY() - origin.y;
            if (dy < yMinOffset || dy > yMaxOffset) continue;

            double horizSq = rel.x * rel.x + rel.z * rel.z;
            double effectiveRadius = radius + target.getBbWidth() * 0.5D;
            if (horizSq > effectiveRadius * effectiveRadius) continue;

            if (horizSq > 1.0E-4D) {
                double horizDist = Math.sqrt(horizSq);
                double dot = (rel.x * forward.x + rel.z * forward.z) / horizDist;
                if (dot < cosLimit) continue;
            }
            applyHit(boss, target, damage, knockback, liftY, element, breakShield);
            hits.add(target);
        }
        return hits;
    }

    /** 精确旋转有向包围盒（OBB）判定：投影到 Boss 局部正交基 (forward, right, up)。 */
    public static List<LivingEntity> hitOBB(JicangguiEntity boss, double forwardOffset,
                                            double halfWidth, double height, double halfLength,
                                            float damage, double knockback, double liftY,
                                            ElementTag element, boolean breakShield) {
        return hitOBBAt(boss, boss.position(), boss.yBodyRot, forwardOffset, halfWidth, height, halfLength,
                damage, knockback, liftY, element, breakShield);
    }

    /** 指定中心与朝向的 OBB 判定（适用于地面长条预警红毯与十字火道）。 */
    public static List<LivingEntity> hitOBBAt(JicangguiEntity boss, Vec3 origin, float yawDeg,
                                              double forwardOffset, double halfWidth, double height, double halfLength,
                                              float damage, double knockback, double liftY,
                                              ElementTag element, boolean breakShield) {
        List<LivingEntity> hits = new ArrayList<>();
        Vec3 forward = horizontalForward(yawDeg);
        Vec3 right = horizontalRight(forward);
        Vec3 center = origin.add(forward.scale(forwardOffset));
        double bound = Math.hypot(halfWidth, halfLength) + 2.0D;
        AABB search = new AABB(center.x - bound, origin.y - 1.5, center.z - bound,
                center.x + bound, origin.y + height + 2.0, center.z + bound);

        for (LivingEntity target : boss.level().getEntitiesOfClass(LivingEntity.class, search)) {
            if (!isValidTarget(boss, target)) continue;
            Vec3 rel = target.position().add(0, target.getBbHeight() * 0.5D, 0).subtract(center);
            double dy = target.getY() - origin.y;
            if (dy < -1.2D || dy > height + 0.6D) continue;

            double pad = target.getBbWidth() * 0.45D;
            double projF = rel.x * forward.x + rel.z * forward.z;
            double projR = rel.x * right.x + rel.z * right.z;
            if (Math.abs(projF) <= halfLength + pad && Math.abs(projR) <= halfWidth + pad) {
                applyHit(boss, target, damage, knockback, liftY, element, breakShield);
                hits.add(target);
            }
        }
        return hits;
    }

    /** 精确环形判定：水平距离在 [innerRadius, outerRadius] 且高度差在 [-1.2, height]（支持跳跃躲避）。 */
    public static List<LivingEntity> hitRing(JicangguiEntity boss, Vec3 center,
                                             double innerRadius, double outerRadius, double height,
                                             float damage, double knockback, double liftY,
                                             ElementTag element, boolean breakShield) {
        List<LivingEntity> hits = new ArrayList<>();
        AABB search = new AABB(center.x - outerRadius - 1.5, center.y - 1.5, center.z - outerRadius - 1.5,
                center.x + outerRadius + 1.5, center.y + height + 1.5, center.z + outerRadius + 1.5);

        for (LivingEntity target : boss.level().getEntitiesOfClass(LivingEntity.class, search)) {
            if (!isValidTarget(boss, target)) continue;
            double dy = target.getY() - center.y;
            if (dy < -1.2D || dy > height) continue;

            double dx = target.getX() - center.x;
            double dz = target.getZ() - center.z;
            double dist = Math.hypot(dx, dz);
            double pad = target.getBbWidth() * 0.4D;
            if (dist + pad >= innerRadius && dist - pad <= outerRadius) {
                applyHit(boss, target, damage, knockback, liftY, element, breakShield);
                hits.add(target);
            }
        }
        return hits;
    }

    /** 纯几何抓投检测（不直接扣血，返回前方 OBB 内最近的合法目标）。 */
    public static LivingEntity findGrabTarget(JicangguiEntity boss, double forwardOffset,
                                              double halfWidth, double halfLength, double height) {
        Vec3 origin = boss.position();
        Vec3 forward = horizontalForward(boss.yBodyRot);
        Vec3 right = horizontalRight(forward);
        Vec3 center = origin.add(forward.scale(forwardOffset));
        double bound = Math.hypot(halfWidth, halfLength) + 1.8D;
        AABB search = new AABB(center.x - bound, origin.y - 1.0, center.z - bound,
                center.x + bound, origin.y + height + 1.5, center.z + bound);

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity target : boss.level().getEntitiesOfClass(LivingEntity.class, search)) {
            if (!isValidTarget(boss, target)) continue;
            if (target instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            Vec3 rel = target.position().subtract(center);
            double dy = target.getY() - origin.y;
            if (dy < -1.0D || dy > height) continue;

            double projF = rel.x * forward.x + rel.z * forward.z;
            double projR = rel.x * right.x + rel.z * right.z;
            double pad = target.getBbWidth() * 0.5D;
            if (Math.abs(projF) <= halfLength + pad && Math.abs(projR) <= halfWidth + pad) {
                double d2 = target.distanceToSqr(boss);
                if (d2 < bestDistSq) {
                    bestDistSq = d2;
                    best = target;
                }
            }
        }
        return best;
    }

    public static boolean isValidTarget(JicangguiEntity boss, LivingEntity target) {
        if (target == boss || !target.isAlive() || target.isRemoved()) return false;
        if (target instanceof Player p && p.isSpectator()) return false;
        return !boss.isAlliedTo(target);
    }

    public static void applyHit(JicangguiEntity boss, LivingEntity target, float damage,
                                double knockback, double liftY, ElementTag element, boolean breakShield) {
        if (breakShield && target instanceof Player p && p.isBlocking()) {
            p.disableShield();
        }
        DamageSource src = boss.damageSources().mobAttack(boss);
        if (element == ElementTag.FIRE) {
            target.igniteForSeconds(4.0F);
        } else if (element == ElementTag.FROST) {
            target.setTicksFrozen(Math.max(target.getTicksFrozen(), Math.min(260, target.getTicksFrozen() + 130)));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
        }
        target.hurt(src, damage);

        if (knockback > 0.0D || liftY != 0.0D) {
            Vec3 dir = target.position().subtract(boss.position());
            double len = Math.hypot(dir.x, dir.z);
            double nx = len > 1.0E-4D ? dir.x / len : horizontalForward(boss.yBodyRot).x;
            double nz = len > 1.0E-4D ? dir.z / len : horizontalForward(boss.yBodyRot).z;
            target.setDeltaMovement(nx * knockback, Math.max(target.getDeltaMovement().y, liftY), nz * knockback);
            target.hurtMarked = true;
        }
    }
}

package com.plumejade.lensouls.wenjing.combat;

import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBarrageEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBoltEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingHazardEntity;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 文镜全套三阶段技能模组实现（速度预判瞄准 + 真实枪口吸附 + 分阶段立体高度升空 + 双机编队 + 帧级音效卡点）。
 */
public final class WenJingActions {

    private WenJingActions() {
    }

    public static void registerAll(WenJingActionManager mgr) {
        mgr.register("gun_burst", GunBurstAction::new);
        mgr.register("grapple_vault", GrappleVaultAction::new);
        mgr.register("z_step_blink", ZStepBlinkAction::new);
        mgr.register("holo_construct", HoloConstructAction::new);
        mgr.register("railgun_grid", RailgunGridAction::new);
        mgr.register("rune_blast_array", RuneBlastArrayAction::new);
        mgr.register("summon_wolves", SummonWolvesAction::new);
        mgr.register("petal_barrage", PetalBarrageAction::new);
        mgr.register("dogleg_lances", DoglegLancesAction::new);
        mgr.register("sinusoidal_curtain", SinusoidalCurtainAction::new);
        mgr.register("phase_2_transition", Phase2TransitionAction::new);
        mgr.register("phase_3_transition", Phase3TransitionAction::new);
        mgr.register("p3_matrix_cannon", MatrixCannonAction::new);
        mgr.register("p3_six_wing_skynet", SixWingSkynetAction::new);
        mgr.register("p3_wolf_phase_salvo", WolfPhaseSalvoAction::new);
        mgr.register("p3_repulse_blink", P3RepulseBlinkAction::new);
        mgr.register("p3_overclock_meteor", OverclockMeteorAction::new);
    }

    /** 右手瞄准态精确枪口世界坐标（与 wen_jing.geo.json 的 Right Arm / pistol_r / loc_gun_muzzle 对齐）。 */
    private static Vec3 aimedMuzzlePos(WenJingEntity boss) {
        float rad = boss.getYRot() * Mth.DEG_TO_RAD;
        double fwdX = -Mth.sin(rad);
        double fwdZ = Mth.cos(rad);
        double rgtX = -Mth.cos(rad);
        double rgtZ = -Mth.sin(rad);
        return boss.position().add(fwdX * 0.90D + rgtX * 0.36D, 1.44D, fwdZ * 0.90D + rgtZ * 0.36D);
    }

    /** 受限真实速度预判瞄准（使用服务端真实差分速度 boss.getTrackedTargetVel()，彻底治好马枪！）。 */
    private static Vec3 leadAimDir(WenJingEntity boss, @Nullable LivingEntity target, double boltSpeed, double leadFactor) {
        return leadAimDir(boss, aimedMuzzlePos(boss), target, boltSpeed, leadFactor);
    }

    private static Vec3 leadAimDir(WenJingEntity boss, Vec3 from, @Nullable LivingEntity target, double boltSpeed, double leadFactor) {
        if (target != null && target.isAlive()) {
            Vec3 to = target.position().add(0, target.getBbHeight() * 0.55, 0);
            double dist = from.distanceTo(to);
            double flightTicks = Mth.clamp(dist / Math.max(0.5D, boltSpeed), 0.0D, 14.0D);
            Vec3 tv = boss.getTrackedTargetVel();
            Vec3 predicted = to.add(tv.x * flightTicks * leadFactor, tv.y * flightTicks * 0.25D, tv.z * flightTicks * leadFactor);
            Vec3 d = predicted.subtract(from);
            if (d.lengthSqr() > 1e-4) return d.normalize();
        }
        float rad = boss.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
    }

    // ------------------------------------------------------------------
    //  1. 招牌体术：【枪斗·钩锁飞跃】（43 ticks / 2.15s，6 拍帧级卡点音效 + 真实枪口吸附）
    // ------------------------------------------------------------------
    private static final class GrappleVaultAction extends WenJingAction {
        private boolean grappleConnected = false;
        private boolean abortedToBlink = false;
        private boolean grappleSnapped = false;
        private Vec3 p0 = Vec3.ZERO;
        private Vec3 p1 = Vec3.ZERO;
        private Vec3 p2 = Vec3.ZERO;

        GrappleVaultAction() {
            super("grapple_vault", "grapple_vault", 43, 125, 0.0D, 6.2D, 34, 1, 2, Category.GUN_MELEE);
        }

        @Override
        public boolean canUse(WenJingEntity boss, LivingEntity target, double dist) {
            return !boss.isAerialChaseMode() && super.canUse(boss, target, dist);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            grappleConnected = false;
            abortedToBlink = false;
            grappleSnapped = false;
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (abortedToBlink) {
                finished = true;
                return;
            }
            if (target == null || !target.isAlive()) {
                finished = true;
                return;
            }

            // ① 三连点射（t=4, 6, 9：留出 2t 过渡 + 0.10s 平滑抬臂后开火，消除首枪歪到腰胯）
            if (t <= 10) {
                boss.faceEntity(target, 36.0F);
                if (t == 4 || t == 6 || t == 9) {
                    int shotIdx = (t == 4 ? 0 : (t == 6 ? 1 : 2));
                    double lead = shotIdx == 0 ? 0.15D : (shotIdx == 1 ? 0.72D : 0.35D);
                    float turnDeg = shotIdx == 0 ? 3.2F : (shotIdx == 1 ? 3.8F : 4.6F);
                    Vec3 muzzle = aimedMuzzlePos(boss);
                    Vec3 dir = leadAimDir(boss, muzzle, target, 2.20D, lead);
                    WenJingBoltEntity.spawn(sl, boss, muzzle, dir.scale(2.20D),
                            WenJingBoltEntity.KIND_PISTOL, 5.5F, 0x00DCFF, false, 0.22F)
                            .setHoming(target, turnDeg, 9 + shotIdx);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, muzzle, muzzle.add(dir.scale(9.5)),
                            0.85F, 0x00DCFF, 5, boss.getId());
                    WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.PISTOL_SHOT.getId().getPath(),
                            1.00F + shotIdx * 0.08F, 1.15F);
                }
                if (t >= 1 && t <= 8) {
                    Vec3 away = boss.position().subtract(target.position());
                    Vec3 hAway = away.horizontalDistanceSqr() > 1e-4 ? new Vec3(away.x, 0, away.z).normalize() : Vec3.ZERO;
                    boss.setDeltaMovement(hAway.x * 0.22D, boss.getDeltaMovement().y, hAway.z * 0.22D);
                    boss.hurtMarked = true;
                }
                return;
            }

            // ② 钩锁突刺（t=10 干脆出索音，t=13 命中锁喉音或未命中无缝切空间裂隙瞬步）
            if (t == 10) {
                boss.faceEntity(target, 45.0F);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.GRAPPLE_FIRE.getId().getPath(), 1.05F, 1.05F);
            }
            if (t == 13) {
                double dist = boss.distanceTo(target);
                if (dist <= 9.8D) {
                    grappleConnected = true;
                    boss.setGrappleTargetId(target.getId());
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 7, 4, false, false, false));
                    WenJingEntity.broadcastSound(sl, target.position(), WenJingSounds.GRAPPLE_HIT.getId().getPath(), 1.05F, 1.10F);
                } else {
                    abortedToBlink = true;
                    Vec3 toT = target.position().subtract(boss.position());
                    Vec3 side = new Vec3(-toT.z, 0, toT.x).normalize().scale(4.5D);
                    Vec3 safe = boss.isAerialChaseMode()
                            ? WenJingEntity.findSafeAirPos(sl, boss.position(), boss.position().add(side), 1.5D)
                            : WenJingEntity.findSafeGroundPos(sl, boss.position(), boss.position().add(side));
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, boss.position(), Vec3.ZERO, 1.0F, 0, 12, boss.getId());
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, boss.position().add(0, 1.15, 0), Vec3.ZERO, 1.1F, 0x00DCFF, 8, 0);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, safe.add(0, 1.15, 0), Vec3.ZERO, 1.1F, 0x00DCFF, 8, 0);
                    WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BLINK_STEP.getId().getPath());
                    boss.teleportTo(safe.x, safe.y, safe.z);
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.hurtMarked = true;
                    boss.setActiveAction("blink_z");
                    finished = true;
                    return;
                }
            }

            // ③ 越顶空翻（16..28t：二次贝塞尔 + 分色阶梯残影 + u=0.45 断索电弧音！）
            if (t == 16 && grappleConnected) {
                p0 = boss.position();
                Vec3 dRaw = target.position().subtract(p0);
                Vec3 dirH = dRaw.horizontalDistanceSqr() > 1e-4 ? new Vec3(dRaw.x, 0, dRaw.z).normalize()
                        : new Vec3(-Mth.sin(boss.getYRot() * Mth.DEG_TO_RAD), 0, Mth.cos(boss.getYRot() * Mth.DEG_TO_RAD));
                Vec3 rawLanding = target.position().add(dirH.scale(4.2D));
                p2 = WenJingEntity.findSafeGroundPos(sl, target.position(), rawLanding);
                p1 = target.position().add(0.0D, 5.8D, 0.0D);

                boss.setNoGravity(true);
                boss.setVaulting(true);
                WenJingEntity.broadcastSound(sl, p0, WenJingSounds.THRUSTER_SONIC.getId().getPath(), 1.05F, 1.10F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, p0.add(0, 1.2, 0), p1, 1.1F, 0x00DCFF, 10, 0);
            }

            if (t >= 16 && t <= 28 && grappleConnected) {
                double tNorm = (t - 16) / 12.0D;
                double u = (1.0D - Math.cos(Math.PI * tNorm)) * 0.5D;
                double omt = 1.0D - u;
                Vec3 pos = p0.scale(omt * omt).add(p1.scale(2.0D * omt * u)).add(p2.scale(u * u));
                boss.setPos(pos);
                boss.setDeltaMovement(Vec3.ZERO);

                if (!grappleSnapped && u >= 0.45D) {
                    grappleSnapped = true;
                    boss.setGrappleTargetId(-1);
                    Vec3 snapPos = pos.lerp(target.position().add(0, 1.1, 0), 0.5D);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GRAPPLE_SNAP_SPARK, snapPos, Vec3.ZERO, 1.05F, 0x00DCFF, 10, 0);
                    WenJingEntity.broadcastSound(sl, snapPos, WenJingSounds.LANCE_REDIRECT.getId().getPath(), 1.22F, 0.85F);
                }

                if (t == 19 || t == 22 || t == 25) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, pos, Vec3.ZERO, 1.0F, 0, 13, boss.getId());
                }
                return;
            }

            // ④ 落地转身（t=29：猩红闪光 + 玩家身周机誓四向收缩锁敌准星 + “叮——”）
            if (t == 29) {
                boss.setNoGravity(false);
                boss.setVaulting(false);
                boss.setGrappleTargetId(-1);
                boss.setPos(p2);
                boss.faceEntity(target, 180.0F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RED_DANGER_FLASH, boss.position().add(0, 1.55, 0),
                        target.position().add(0, 1.1, 0), 1.4F, 0xFF1E42, 6, 0);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.DANGER_LOCK_DING.getId().getPath(), 1.12F, 1.15F);
                return;
            }
            if (t > 29 && t < 34) {
                boss.faceEntity(target, 55.0F);
                return;
            }

            // ⑤ 背身处决（t=34：2.55 格/t 真实速度预判 + 轻追踪破盾重炮 + 命中 6% 吸血）
            if (t == 34) {
                boss.faceEntity(target, 60.0F);
                Vec3 muzzle = aimedMuzzlePos(boss);
                Vec3 dir = leadAimDir(boss, muzzle, target, 2.55D, 0.55D);
                WenJingBoltEntity.spawn(sl, boss, muzzle, dir.scale(2.55D),
                        WenJingBoltEntity.KIND_EXECUTION, 14.0F, 0xFF1E42, true, 0.78F)
                        .setHoming(target, 2.4F, 8);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.EXECUTION_BEAM_RIPPLE, muzzle, muzzle.add(dir.scale(16.0)),
                        1.4F, 0xFF1E42, 12, boss.getId());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, muzzle, Vec3.ZERO, 0.95F, 0, 8, 0);
                WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.CHARGED_EXECUTION.getId().getPath(), 1.0F, 1.45F);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.setNoGravity(false);
            boss.setVaulting(false);
            boss.setGrappleTargetId(-1);
        }
    }

    // ------------------------------------------------------------------
    //  2. 高机动三维位移：【高步进瞬步 · 三维 Z 字三连闪 + 空间裂隙 + 残影预瞄补射 + 流光狼同调】
    // ------------------------------------------------------------------
    private static final class ZStepBlinkAction extends WenJingAction {
        ZStepBlinkAction() {
            super("z_step_blink", "blink_z", 24, 62, 0.0D, 52.0D, 24, 1, 3, Category.BLINK);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            if (boss.isAerialChaseMode()) {
                return dist > 14.0D ? weight + 28 : weight + 14;
            }
            return weight;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            // 三维折跃：地面态贴地 Z 闪 + 二段升空；空战态全程锚定目标空域三维绕翼压制
            if (t == 3 || t == 9 || t == 15) {
                Vec3 oldPos = boss.position();
                Vec3 aim = leadAimDir(boss, target, 1.62D, 0.45D);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, oldPos, Vec3.ZERO, 1.0F, 0, 18, boss.getId());
                boss.scheduleAfterimageShot(oldPos.add(0, 1.55, 0), aim, 16, 4.5F);

                double sign = (t == 9) ? -1.0D : 1.0D;
                Vec3 toT = target.position().subtract(oldPos);
                Vec3 fwd = toT.horizontalDistanceSqr() > 1e-4 ? new Vec3(toT.x, 0, toT.z).normalize() : new Vec3(1, 0, 0);
                Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
                double curDist = boss.distanceTo(target);
                Vec3 dest;
                if (boss.isAerialChaseMode()) {
                    double advance = curDist > 11.0D ? Math.min(8.5D, curDist * 0.45D) : (curDist < 5.5D ? -2.2D : 1.8D);
                    boolean highAltitude = boss.getLastTargetAirGap() > 6.0D;
                    double airLift = highAltitude
                            ? ((t == 9) ? 1.2D : -1.4D)
                            : ((t == 9) ? 2.6D : (t == 3 ? 0.9D : (boss.getPhase() >= 3 ? 1.55D : 1.10D)));
                    double desiredY = Mth.lerp(t == 3 ? 0.55D : 0.85D, oldPos.y, target.getY() + airLift);
                    Vec3 rawAir = new Vec3(
                            oldPos.x + fwd.x * advance + right.x * (sign * 4.6D),
                            desiredY,
                            oldPos.z + fwd.z * advance + right.z * (sign * 4.6D));
                    dest = WenJingEntity.findSafeAirPos(sl, oldPos, rawAir, 1.5D);
                    if (dest.distanceToSqr(oldPos) < 4.0D) {
                        // 若与目标间有树冠/屋檐阻挡导致原地截断，改以目标位置为基准寻找空域侧翼落点
                        Vec3 flankAir = target.position()
                                .subtract(fwd.scale(Math.min(7.5D, Math.max(4.5D, curDist * 0.45D))))
                                .add(right.scale(sign * 3.8D))
                                .add(0.0D, airLift, 0.0D);
                        dest = WenJingEntity.findSafeAirPos(sl, target.position(), flankAir, 1.5D);
                    }
                    boss.setTargetHoverHeight((float) airLift);
                } else {
                    double desiredDist = curDist > 10.5D ? 3.4D : -1.4D;
                    Vec3 rawDest = oldPos.add(fwd.scale(desiredDist)).add(right.scale(sign * 4.4D));
                    Vec3 safeGround = WenJingEntity.findSafeGroundPos(sl, oldPos, rawDest);
                    // 第二段（t=9）立体升空至 +2.2 格，第三段（t=15）按阶段回到目标高度
                    double airLift = (t == 9) ? 2.2D : (boss.getPhase() >= 3 ? 1.35D : 0.0D);
                    dest = safeGround.add(0.0D, airLift, 0.0D);
                    boss.setTargetHoverHeight((float) airLift);
                }

                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, oldPos.add(0, 1.15, 0), Vec3.ZERO, 1.15F, 0x00DCFF, 8, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, dest.add(0, 1.15, 0), Vec3.ZERO, 1.15F, 0x00DCFF, 8, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, oldPos.add(0, 1.2, 0), dest.add(0, 1.2, 0), 1.05F, 0x00DCFF, 10, 0);
                WenJingEntity.broadcastSound(sl, oldPos, WenJingSounds.BLINK_STEP.getId().getPath(), 1.00F + (t / 15.0F) * 0.14F, 1.05F);
                boss.teleportTo(dest.x, dest.y, dest.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                boss.faceEntity(target, 180.0F);

                if (t == 3) {
                    boss.syncBlinkPhantomWolves(target);
                }
            }
            if (t == 16) {
                boss.faceEntity(target, 180.0F);
                Vec3 muzzle = aimedMuzzlePos(boss);
                Vec3 d = leadAimDir(boss, muzzle, target, 1.85D, 0.50D);
                WenJingBoltEntity.spawn(sl, boss, muzzle, d.scale(1.85D),
                        WenJingBoltEntity.KIND_PISTOL, 6.0F, 0x00DCFF, false, 0.20F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, muzzle, muzzle.add(d.scale(11.0)),
                        0.85F, 0x00DCFF, 5, boss.getId());
                WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.PISTOL_SHOT.getId().getPath(), 1.08F, 1.05F);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            if (boss.isAerialChaseMode()) {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.60F : 1.10F);
            } else {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.35F : 0.0F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  3. 常态预判三连点射（逐发精准卡点音效 + 真实枪口吸附 + 抛壳）
    // ------------------------------------------------------------------
    private static final class GunBurstAction extends WenJingAction {
        GunBurstAction() {
            super("gun_burst", "gun_burst", 18, 34, 3.0D, 36.0D, 20, 1, 2, Category.GUN_MELEE);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return boss.isAerialChaseMode() ? weight + 14 : weight;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 40.0F);
            if (t == 4 || t == 7 || t == 11) {
                int idx = (t == 4 ? 0 : (t == 7 ? 1 : 2));
                double lead = idx == 0 ? 0.55D : (idx == 1 ? 0.85D : 0.25D);
                Vec3 muzzle = aimedMuzzlePos(boss);
                Vec3 dir = leadAimDir(boss, muzzle, target, 2.15D, lead);
                WenJingBoltEntity.spawn(sl, boss, muzzle, dir.scale(2.15D),
                        WenJingBoltEntity.KIND_PISTOL, 6.0F, 0x00DCFF, false, 0.18F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, muzzle, muzzle.add(dir.scale(12.0)),
                        0.82F, 0x00DCFF, 5, boss.getId());
                WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.PISTOL_SHOT.getId().getPath(),
                        0.98F + idx * 0.08F, 1.15F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  4. 全息速构（双机战术编队部署！上限 4 台，满编时空中变形切换阵型）
    // ------------------------------------------------------------------
    private static final class HoloConstructAction extends WenJingAction {
        HoloConstructAction() {
            super("holo_construct", "summon_cast", 24, 145, 0.0D, 48.0D, 20, 1, 3, Category.CONSTRUCT);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return boss.isAerialChaseMode() ? weight + 12 : weight;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (target != null) boss.faceEntity(target, 24.0F);
            if (t == 4) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BOOK_FLIP.getId().getPath(), 1.05F, 0.95F);
            }
            if (t == 14) {
                List<WenJingDroneEntity> existing = new java.util.ArrayList<>(4);
                sl.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(WenJingDroneEntity.class),
                        boss.getBoundingBox().inflate(36.0D),
                        d -> d.isAlive() && !d.isDeconstructing() && (d.getVariant() == WenJingDroneEntity.VARIANT_PRISM
                                || d.getVariant() == WenJingDroneEntity.VARIANT_SHIELD), existing, 4);
                boolean hasShield = existing.stream().anyMatch(d -> d.getVariant() == WenJingDroneEntity.VARIANT_SHIELD);

                int slots = Math.max(0, 4 - existing.size());
                int toSpawn = Math.min(2, slots);
                if (toSpawn > 0) {
                    double baseAng = Math.toRadians(boss.getYRot() + 90.0F);
                    for (int i = 0; i < toSpawn; i++) {
                        int variant;
                        if (i == 0 && !hasShield && (boss.getPhase() >= 2 || boss.getRandom().nextFloat() < 0.55F)) {
                            variant = WenJingDroneEntity.VARIANT_SHIELD;
                            hasShield = true;
                        } else {
                            variant = WenJingDroneEntity.VARIANT_PRISM;
                        }
                        double ang = baseAng + (i == 0 ? -0.95D : 0.95D);
                        Vec3 pos = boss.position().add(Math.cos(ang) * 3.1D, 2.7D, Math.sin(ang) * 3.1D);
                        WenJingDroneEntity.spawn(sl, boss, variant, pos, ang, 340);
                    }
                    WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.HOLO_CONSTRUCT.getId().getPath(), 1.0F, 1.10F);
                } else if (!existing.isEmpty()) {
                    // 满编 4 台时，让 1 台空中丝滑变形切换战术形态
                    WenJingDroneEntity targetDrone = existing.get(boss.getRandom().nextInt(existing.size()));
                    int nextVar = targetDrone.getVariant() == WenJingDroneEntity.VARIANT_PRISM
                            ? WenJingDroneEntity.VARIANT_SHIELD
                            : WenJingDroneEntity.VARIANT_PRISM;
                    targetDrone.morphToVariant(nextVar);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  5. 有预警 + 战术升空：轨道炮网格（推进器加力升空至 3.6 格滞空瞄准 -> 3 道交叉高能切割）
    // ------------------------------------------------------------------
    private static final class RailgunGridAction extends WenJingAction {
        RailgunGridAction() {
            super("railgun_grid", "summon_cast", 30, 100, 4.0D, 34.0D, 22, 1, 3, Category.TELEGRAPH_AOE);
        }

        @Override
        public boolean canUse(WenJingEntity boss, LivingEntity target, double dist) {
            return super.canUse(boss, target, dist);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return weight;
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            boss.getNavigation().stop();
            boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 2.4F : 3.6F);
            if (boss.level() instanceof ServerLevel sl) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.THRUSTER_SONIC.getId().getPath(), 1.18F, 0.78F);
            }
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 28.0F);
            if (t == 6) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.RAILGUN_CHARGE.getId().getPath(), 1.02F, 1.05F);
                float baseYaw = boss.getYRot();
                // 融合真实玩家速度预判中心（Y 轴独立限幅防高空急升降甩偏）
                Vec3 tv = boss.getTrackedTargetVel();
                Vec3 center = target.position().add(tv.x * 8.5D, Mth.clamp(tv.y * 4.5D, -2.2D, 2.2D), tv.z * 8.5D);
                double targetAirGap = WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ());
                boolean aerialGrid = boss.isAerialChaseMode() || targetAirGap > 2.2D;
                int count = boss.getPhase() >= 2 ? 3 : 2;
                for (int i = 0; i < count; i++) {
                    float yaw = baseYaw + (i - (count - 1) * 0.5F) * 46.0F;
                    float rad = yaw * Mth.DEG_TO_RAD;
                    Vec3 dir = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
                    Vec3 start = center.subtract(dir.scale(11.0D));
                    WenJingHazardEntity.spawnRailgunLine(sl, boss, start, yaw, 0.95F, 22.0F, 24, 10.0F, aerialGrid);
                }
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            if (boss.isAerialChaseMode()) {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.60F : 1.10F);
            } else {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.35F : 0.0F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  6. 有预警：符文爆破阵（玩家脚下预判连续铺设 4 个圆形法阵，延迟 1.0s 喷发能量柱）
    // ------------------------------------------------------------------
    private static final class RuneBlastArrayAction extends WenJingAction {
        RuneBlastArrayAction() {
            super("rune_blast_array", "summon_cast", 26, 88, 2.0D, 32.0D, 22, 1, 3, Category.TELEGRAPH_AOE);
        }

        @Override
        public boolean canUse(WenJingEntity boss, LivingEntity target, double dist) {
            if (boss.isAerialChaseMode() && boss.getLastTargetAirGap() > 6.0D) return false;
            return super.canUse(boss, target, dist);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return boss.isAerialChaseMode() ? Math.max(4, weight / 3) : weight;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 24.0F);
            if (t == 2) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BOOK_FLIP.getId().getPath(), 1.05F, 0.95F);
            }
            if (t == 4 || t == 8 || t == 12 || t == 16) {
                int idx = (t - 4) / 4;
                Vec3 vel = boss.getTrackedTargetVel();
                Vec3 lead = new Vec3(vel.x, 0, vel.z).scale(7.5D + idx * 3.5D);
                Vec3 pos = WenJingEntity.findSafeGroundPos(sl, target.position(), target.position().add(lead));
                WenJingHazardEntity.spawnRunePillar(sl, boss, pos, 20, 2.3F, 9.5F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  7. 生物改造：召唤 3 只错峰协同幽灵流光狼（二阶段起）
    // ------------------------------------------------------------------
    private static final class SummonWolvesAction extends WenJingAction {
        SummonWolvesAction() {
            super("summon_wolves", "summon_cast", 24, 180, 0.0D, 36.0D, 24, 2, 2, Category.SUMMON);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (t == 12) {
                List<PhantomWolfEntity> existing = new java.util.ArrayList<>(3);
                sl.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(PhantomWolfEntity.class),
                        boss.getBoundingBox().inflate(42.0D), LivingEntity::isAlive, existing, 3);
                int toSpawn = Math.max(0, 3 - existing.size());
                if (toSpawn > 0) {
                    boolean[] usedSlot = new boolean[3];
                    for (PhantomWolfEntity w : existing) {
                        int s = Math.floorMod(w.getPackSlot(), 3);
                        usedSlot[s] = true;
                    }
                    WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.WOLF_SUMMON.getId().getPath());
                    boolean aerial = boss.isAerialChaseMode()
                            || (target != null && WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ()) > 2.2D);
                    Vec3 anchor = (aerial && target != null) ? target.position() : boss.position();
                    double radius = aerial ? 4.8D : 3.2D;
                    int spawned = 0;
                    for (int slot = 0; slot < 3 && spawned < toSpawn; slot++) {
                        if (usedSlot[slot]) continue;
                        double ang = (slot - 1) * 1.05D + Math.toRadians(boss.getYRot() + 90.0F);
                        double yOff = aerial ? ((slot - 1) * 0.85D + 0.6D) : 0.0D;
                        Vec3 raw = anchor.add(Math.cos(ang) * radius, yOff, Math.sin(ang) * radius);
                        Vec3 spawn = aerial
                                ? WenJingEntity.findSafeAirPos(sl, anchor, raw, 1.2D)
                                : WenJingEntity.findSafeGroundPos(sl, boss.position(), raw);
                        if (aerial && target != null && spawn.distanceToSqr(target.position()) < 2.25D) {
                            spawn = WenJingEntity.findSafeAirPos(sl, boss.position(),
                                    boss.position().add(Math.cos(ang) * 3.2D, yOff, Math.sin(ang) * 3.2D), 1.2D);
                        }
                        PhantomWolfEntity.spawn(sl, boss, target, spawn, (slot - 1) * 0.9D, false, slot);
                        spawned++;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  8. 3A 弹幕：【秘仪万花筒 · 双螺旋花瓣雨】（立体三层 + 3 台供能节点逐破清弹）
    // ------------------------------------------------------------------
    private static final class PetalBarrageAction extends WenJingAction {
        private final List<WenJingDroneEntity> nodes = new ArrayList<>();

        PetalBarrageAction() {
            super("petal_barrage", "cast_barrage", 130, 165, 0.0D, 36.0D, 26, 2, 2, Category.BARRAGE);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            nodes.clear();
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (target != null) boss.faceEntity(target, 12.0F);
            if (t == 6) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PETAL_BARRAGE_CAST.getId().getPath());
                WenJingBarrageEntity barrage = WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DUAL_HELIX_PETAL, 120, boss.getYRot(), 5.5F);
                boss.registerChannelBarrage(barrage, 3, false);
                for (int i = 0; i < 3; i++) {
                    double ang = i * (Math.PI * 2.0D / 3.0D);
                    Vec3 pos = boss.position().add(Math.cos(ang) * 3.2D, 2.5D, Math.sin(ang) * 3.2D);
                    nodes.add(WenJingDroneEntity.spawn(sl, boss, WenJingDroneEntity.VARIANT_ENERGY_NODE, pos, ang, 135));
                }
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.clearChannelBarrage();
            for (WenJingDroneEntity n : nodes) {
                if (n.isAlive()) n.beginDeconstruct();
            }
            nodes.clear();
        }
    }

    // ------------------------------------------------------------------
    //  9. 3A 弹幕 + 战术升空：【相位折跃 · 八方锁链光枪】（升空 4.2 格半圆光翼扇面波浪出击）
    // ------------------------------------------------------------------
    private static final class DoglegLancesAction extends WenJingAction {
        DoglegLancesAction() {
            super("dogleg_lances", "summon_cast", 26, 85, 4.0D, 48.0D, 24, 2, 3, Category.BARRAGE);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return boss.isAerialChaseMode() ? weight + 20 : weight;
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            boss.getNavigation().stop();
            boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 2.5F : 4.2F);
            if (boss.level() instanceof ServerLevel sl) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.THRUSTER_SONIC.getId().getPath(), 1.24F, 0.72F);
            }
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 32.0F);
            if (t == 8) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.LANCE_CHARGE.getId().getPath());
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DOGLEG_LANCES, 20, boss.getYRot(), 7.0F);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            if (boss.isAerialChaseMode()) {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.60F : 1.10F);
            } else {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.35F : 0.0F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  10. 3A 弹幕 + 战术升空：【星轨律动 · 立体弧光幕墙】
    // ------------------------------------------------------------------
    private static final class SinusoidalCurtainAction extends WenJingAction {
        SinusoidalCurtainAction() {
            super("sinusoidal_curtain", "cast_barrage", 64, 112, 4.0D, 36.0D, 22, 2, 3, Category.BARRAGE);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return weight;
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            boss.getNavigation().stop();
            boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 2.2F : 3.2F);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 24.0F);
            if (t == 8) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PETAL_BARRAGE_CAST.getId().getPath());
                float yaw = boss.getYRot();
                float rad = yaw * Mth.DEG_TO_RAD;
                Vec3 rgt = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position().add(rgt.scale(-2.6D)),
                        WenJingBarrageEntity.MODE_SINUSOIDAL_CURTAIN, 52, yaw, 5.5F);
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position().add(rgt.scale(2.6D)),
                        WenJingBarrageEntity.MODE_SINUSOIDAL_CURTAIN, 52, yaw, 5.5F);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            if (boss.isAerialChaseMode()) {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.60F : 1.10F);
            } else {
                boss.setTargetHoverHeight(boss.getPhase() >= 3 ? 1.35F : 0.0F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  阶段转场：二阶段【相位猎群】 & 三阶段【超频构筑】（5 拍黄金速构汇聚演出！）
    // ------------------------------------------------------------------
    private static final class Phase2TransitionAction extends WenJingAction {
        Phase2TransitionAction() {
            super("phase_2_transition", "summon_cast", 28, 0, 0, 99, 0, 1, 3, Category.TRANSITION);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            boss.setTransitioning(true);
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            boss.setDeltaMovement(Vec3.ZERO);
            if (t == 2) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PHASE_SHIFT.getId().getPath());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, boss.position().add(0, 1.3, 0), Vec3.ZERO, 2.2F, 0x00DCFF, 22, 2);
            }
            if (t == 14) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.WOLF_SUMMON.getId().getPath());
                boolean aerial = boss.isAerialChaseMode()
                        || (target != null && WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ()) > 2.2D);
                Vec3 anchor = (aerial && target != null) ? target.position() : boss.position();
                double radius = aerial ? 4.8D : 3.6D;
                for (int i = 0; i < 3; i++) {
                    double ang = i * (Math.PI * 2.0D / 3.0D);
                    double yOff = aerial ? ((i - 1) * 0.85D + 0.6D) : 0.0D;
                    Vec3 raw = anchor.add(Math.cos(ang) * radius, yOff, Math.sin(ang) * radius);
                    Vec3 pos = aerial
                            ? WenJingEntity.findSafeAirPos(sl, anchor, raw, 1.2D)
                            : WenJingEntity.findSafeGroundPos(sl, boss.position(), raw);
                    if (aerial && target != null && pos.distanceToSqr(target.position()) < 2.25D) {
                        pos = WenJingEntity.findSafeAirPos(sl, boss.position(),
                                boss.position().add(Math.cos(ang) * 3.4D, yOff, Math.sin(ang) * 3.4D), 1.2D);
                    }
                    PhantomWolfEntity.spawn(sl, boss, target, pos, (i - 1) * 0.95D, false, i);
                }
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            // 无敌解除统一交由 WenJingEntity.tick() 按 phaseTransitionLockTicks 收尾，不提前截断保护窗
        }
    }

    private static final class Phase3TransitionAction extends WenJingAction {
        Phase3TransitionAction() {
            super("phase_3_transition", "summon_cast", 32, 0, 0, 99, 0, 1, 3, Category.TRANSITION);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            boss.setTransitioning(true);
            boss.setConstructState(WenJingEntity.CONSTRUCT_ASSEMBLING);
            boss.setTargetHoverHeight(1.45F);
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (t == 2) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.CONSTRUCT_ASSEMBLE.getId().getPath());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, boss.position().add(0, 1.8, 0), Vec3.ZERO, 2.8F, 0xFFD426, 28, 3);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, boss.position(), Vec3.ZERO, 1.25F, 0, 16, 0);
            }
            // 分 4 拍从四周向构造体核心汇聚黄金速构线框 + 机械拼装卡点音
            if (t == 6 || t == 12 || t == 18 || t == 24) {
                double ang = (t / 6.0D) * Math.PI * 0.5D;
                Vec3 offset = new Vec3(Math.cos(ang) * 1.45D, 1.85D, Math.sin(ang) * 1.45D);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.HOLO_WIREFRAME_BUILD, boss.position().add(offset),
                        Vec3.ZERO, 1.15F, 0xFFD426, 12, 0);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.HOLO_CONSTRUCT.getId().getPath(),
                        0.92F + (t / 24.0F) * 0.35F, 0.72F);
            }
            if (t == 30) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.METEOR_SHOCKWAVE, boss.position().add(0, 0.2, 0),
                        Vec3.ZERO, 7.5F, 0xFFD426, 14, 0);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PHASE_SHIFT.getId().getPath(), 1.15F, 1.05F);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            if (boss.isAlive()) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
                boss.setTargetHoverHeight(1.35F);
            }
            // 无敌解除统一交由 WenJingEntity.tick() 按 phaseTransitionLockTicks 收尾，不提前截断保护窗
        }
    }

    // ------------------------------------------------------------------
    //  11. 三阶段专属：【矩阵斩舰炮】（自动占点 + 蓄力前段追瞄 -> 扇形锁边预警 -> 机身随动 1.5s 3D 俯仰横扫）
    // ------------------------------------------------------------------
    private static final class MatrixCannonAction extends WenJingAction {
        private float lockedCenterYaw;
        private boolean cannonSpawned;

        MatrixCannonAction() {
            super("p3_matrix_cannon", "p3_sweeping_cannon", 66, 145, 0.0D, 46.0D, 28, 3, 3, Category.TELEGRAPH_AOE);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            lockedCenterYaw = boss.getYRot();
            cannonSpawned = false;
            boss.setTargetHoverHeight(0.95F);
            boss.setSweepCannonPitch(0.0F);
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (t == 1 && target != null) {
                // 若距离过远或与玩家高差过大，先战术瞬步占点（空战态直接锁定与玩家同高的空中炮位，地面态贴地占点）
                double horizDist = Math.hypot(boss.getX() - target.getX(), boss.getZ() - target.getZ());
                double dyAbs = Math.abs(boss.getY() - target.getY());
                if (horizDist > 15.0D || horizDist < 4.5D || dyAbs > 3.2D) {
                    Vec3 away = boss.position().subtract(target.position());
                    Vec3 dirH = away.horizontalDistanceSqr() > 1e-4
                            ? new Vec3(away.x, 0.0D, away.z).normalize()
                            : new Vec3(1.0D, 0.0D, 0.0D);
                    Vec3 dest;
                    if (boss.isAerialChaseMode()) {
                        Vec3 rawAir = target.position().add(dirH.scale(9.5D)).add(0.0D, 0.5D, 0.0D);
                        dest = WenJingEntity.findSafeAirPos(sl, target.position(), rawAir, 1.5D);
                    } else {
                        Vec3 ideal = WenJingEntity.findSafeGroundPos(sl, target.position(), target.position().add(dirH.scale(9.5D)));
                        dest = ideal.add(0.0D, 0.85D, 0.0D);
                    }
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, boss.position().add(0, 1.3, 0), Vec3.ZERO, 1.25F, 0x00DCFF, 9, 0);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, dest.add(0, 1.3, 0), Vec3.ZERO, 1.25F, 0xFFD426, 9, 0);
                    WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BLINK_STEP.getId().getPath(), 1.05F, 1.0F);
                    boss.teleportTo(dest.x, dest.y, dest.z);
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.hurtMarked = true;
                }
                boss.faceEntity(target, 180.0F);
                lockedCenterYaw = boss.getYRot();
                updateChargePitch(boss, target, 1.0F);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.RAILGUN_CHARGE.getId().getPath(), 0.92F, 1.15F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.TACTICAL_LOCK_RETICLE, target.position().add(0, 1.1, 0),
                        Vec3.ZERO, 1.15F, 0xFF1E42, 18, 0);
            } else if (t >= 2 && t < 18 && target != null && target.isAlive()) {
                // 蓄力前段（0.10s..0.85s）限角平滑追瞄目标，防止玩家刚起手绕侧就全程空扫
                boss.faceEntity(target, 10.0F);
                lockedCenterYaw = boss.getYRot();
                updateChargePitch(boss, target, 0.22F);
            } else if (t == 18 && !cannonSpawned) {
                // 0.90s 锁死起扫角（留出 0.60s 清晰扇形红毯闪避窗，t=30 准点点火与动画 1.55s 后坐力严格对齐）
                if (target != null && target.isAlive()) {
                    boss.faceEntity(target, 12.0F);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.TACTICAL_LOCK_RETICLE, target.position().add(0, 1.1, 0),
                            Vec3.ZERO, 1.05F, 0xFF1E42, 12, 0);
                }
                lockedCenterYaw = boss.getYRot();
                cannonSpawned = true;
                float startYaw = lockedCenterYaw - 55.0F;
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.DANGER_LOCK_DING.getId().getPath(), 1.18F, 1.05F);
                WenJingHazardEntity.spawnSweepingCannon(sl, boss, boss.position(), startYaw, 110.0F, 22.0F, 12, 30, 12.0F);
            } else if (t > 18 && t < 30 && cannonSpawned) {
                // 锁边后 0.60s 机身预转至起扫侧（-26°），配合右臂炮初始 -20° 贴近 -55° 起扫线
                boss.faceYaw(lockedCenterYaw - 26.0F, 4.0F);
            } else if (t >= 30 && t <= 60 && cannonSpawned) {
                // 扫射期间机身由 -26° 平滑随动至 +18°（44°），叠加炮臂 64° 摆幅，总计 ~108° 贴合 110° 光束
                float u = (t - 30) / 30.0F;
                float desiredBody = Mth.lerp(u, lockedCenterYaw - 26.0F, lockedCenterYaw + 18.0F);
                boss.faceYaw(desiredBody, 12.0F);
            } else if (t > 60 && target != null && target.isAlive()) {
                boss.faceEntity(target, 10.0F);
            }

            if ((t == 36 || t == 50) && target != null && target.isAlive()) {
                // 伴生 5 发软追踪光刃：以实时指向目标的 3D 方向为扇形中心，杜绝绕背时朝天上脱锁飞走
                Vec3 origin = boss.position().add(0, 1.95, 0);
                Vec3 toTgt = target.position().add(0, target.getBbHeight() * 0.55D, 0).subtract(origin);
                double hd = Math.max(4.0D, Math.hypot(toTgt.x, toTgt.z));
                float aimYaw = (float) (Mth.atan2(toTgt.z, toTgt.x) * Mth.RAD_TO_DEG) - 90.0F;
                double aimY = Mth.clamp(toTgt.y / hd, -0.65D, 0.65D);
                for (int i = -2; i <= 2; i++) {
                    float yaw = aimYaw + i * 18.0F;
                    float rad = yaw * Mth.DEG_TO_RAD;
                    Vec3 dir = new Vec3(-Mth.sin(rad), aimY, Mth.cos(rad)).normalize();
                    WenJingBoltEntity.spawn(sl, boss, origin, dir.scale(0.84D),
                            WenJingBoltEntity.KIND_DRONE_LASER, 5.5F, 0xFFD028, false, 0.15F)
                            .setHoming(target, 7.0F, 22);
                }
            }
        }

        private static void updateChargePitch(WenJingEntity boss, LivingEntity target, float lerpFactor) {
            Vec3 muzzleRef = boss.position().add(0.0D, 1.65D, 0.0D);
            double hd = Math.max(6.0D, Math.hypot(target.getX() - muzzleRef.x, target.getZ() - muzzleRef.z));
            float desired = (float) Mth.clamp((target.getY() + 0.90D - muzzleRef.y) / hd, -0.65D, 0.65D);
            boss.setSweepCannonPitch(Mth.lerp(lerpFactor, boss.getSweepCannonPitch(), desired));
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.setTargetHoverHeight(boss.isAerialChaseMode() ? 1.60F : 1.35F);
            boss.setSweepCannonPitch(0.0F);
        }
    }

    // ------------------------------------------------------------------
    //  12. 三阶段专属：【六翼天网 · 终焉星象矩阵】（拉升至 2.8 格 + 六边形金网 + 奇偶翼交叉刃雨）
    // ------------------------------------------------------------------
    private static final class SixWingSkynetAction extends WenJingAction {
        private final List<WenJingDroneEntity> wings = new ArrayList<>();

        SixWingSkynetAction() {
            super("p3_six_wing_skynet", "cast_barrage", 185, 210, 0.0D, 48.0D, 30, 3, 3, Category.BARRAGE);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            wings.clear();
            boss.setConstructState(WenJingEntity.CONSTRUCT_WINGS_DEPLOYED);
            boss.setTargetHoverHeight(2.8F);
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (t == 2) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.HOLO_CONSTRUCT.getId().getPath());
                Vec3 center = target != null ? boss.position().lerp(target.position(), 0.45D) : boss.position();
                for (int i = 0; i < 6; i++) {
                    double ang = i * (Math.PI / 3.0D);
                    Vec3 wPos = center.add(Math.cos(ang) * 9.5D, 2.7D, Math.sin(ang) * 9.5D);
                    wings.add(WenJingDroneEntity.spawn(sl, boss, WenJingDroneEntity.VARIANT_SIX_WING, wPos, ang, 185, i));
                }
            }
            if (t == 20) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PETAL_BARRAGE_CAST.getId().getPath());
                WenJingBarrageEntity mainBarrage = WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DUAL_HELIX_PETAL, 160, boss.getYRot(), 6.0F);
                boss.registerChannelBarrage(mainBarrage, 3, true);
            }
            if (t == 42 || t == 96 || t == 146) {
                if (target != null) {
                    boss.faceEntity(target, 180.0F);
                    WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                            WenJingBarrageEntity.MODE_SINUSOIDAL_CURTAIN, 36, boss.getYRot(), 5.5F);
                }
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.clearChannelBarrage();
            boss.setTargetHoverHeight(boss.isAerialChaseMode() ? 1.60F : 1.35F);
            if (boss.getPhase() >= 3 && boss.isAlive()) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
            }
            for (WenJingDroneEntity w : wings) {
                if (w.isAlive()) w.beginDeconstruct();
            }
            wings.clear();
        }
    }

    // ------------------------------------------------------------------
    //  13. 三阶段专属：【狼群相位齐射】
    // ------------------------------------------------------------------
    private static final class WolfPhaseSalvoAction extends WenJingAction {
        WolfPhaseSalvoAction() {
            super("p3_wolf_phase_salvo", "summon_cast", 26, 165, 4.0D, 38.0D, 22, 3, 3, Category.SUMMON);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return boss.getTargetKitingTicks() > 35 ? weight + 18 : weight;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 32.0F);
            if (t == 8) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.WOLF_SUMMON.getId().getPath());
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.LANCE_CHARGE.getId().getPath(), 1.12F, 0.85F);
                boolean aerial = boss.isAerialChaseMode()
                        || WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ()) > 2.2D;
                Vec3 anchor = aerial ? target.position() : boss.position();
                double radius = aerial ? 5.2D : 4.2D;
                for (int i = 0; i < 4; i++) {
                    double ang = i * (Math.PI * 0.5D) + Math.PI * 0.25D;
                    double yOff = aerial ? (((i % 2 == 0) ? 0.45D : 1.35D) - (i >= 2 ? 0.7D : 0.0D)) : 0.0D;
                    Vec3 raw = anchor.add(Math.cos(ang) * radius, yOff, Math.sin(ang) * radius);
                    Vec3 pos = aerial
                            ? WenJingEntity.findSafeAirPos(sl, anchor, raw, 1.2D)
                            : WenJingEntity.findSafeGroundPos(sl, boss.position(), raw);
                    if (aerial && pos.distanceToSqr(target.position()) < 2.25D) {
                        pos = WenJingEntity.findSafeAirPos(sl, boss.position(),
                                boss.position().add(Math.cos(ang) * 3.8D, yOff, Math.sin(ang) * 3.8D), 1.2D);
                    }
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, pos, Vec3.ZERO, 1.0F, 0, 16, boss.getId());
                    PhantomWolfEntity.spawn(sl, boss, target, pos, (i - 1.5D) * 0.8D, true, i);
                }
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DOGLEG_LANCES, 20, boss.getYRot(), 7.5F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  14. 三阶段贴身反制：【过载脉冲震退 + 侧后三维瞬步】（彻底解决 P3 贴脸木桩！）
    // ------------------------------------------------------------------
    private static final class P3RepulseBlinkAction extends WenJingAction {
        P3RepulseBlinkAction() {
            super("p3_repulse_blink", "blink_z", 18, 95, 0.0D, 6.2D, 30, 3, 3, Category.BLINK);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 45.0F);
            if (t == 4) {
                // 能量震荡脉冲推开贴身玩家
                Vec3 c = boss.position();
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, c.add(0, 1.2, 0), Vec3.ZERO, 2.6F, 0x00DCFF, 12, 0);
                WenJingEntity.broadcastSound(sl, c, WenJingSounds.PHASE_SHIFT.getId().getPath(), 1.25F, 0.95F);
                AABB box = boss.getBoundingBox().inflate(5.2D, 2.5D, 5.2D);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box,
                        x -> x.isAlive() && !x.isSpectator() && x != boss && !boss.isAlliedTo(x))) {
                    Vec3 away = e.position().subtract(c);
                    Vec3 h = away.horizontalDistanceSqr() > 1e-4 ? new Vec3(away.x, 0, away.z).normalize() : new Vec3(1, 0, 0);
                    boolean dealt = e.hurt(sl.damageSources().mobAttack(boss), 6.0F);
                    if (dealt) {
                        boss.onAttackHitTarget();
                    }
                    e.push(h.x * 1.15D, boss.isAerialChaseMode() ? -0.42D : 0.35D, h.z * 1.15D);
                    e.hurtMarked = true;
                }
            }
            if (t == 10) {
                Vec3 oldPos = boss.position();
                Vec3 away = oldPos.subtract(target.position());
                Vec3 dir = away.horizontalDistanceSqr() > 1e-4 ? new Vec3(away.x, 0, away.z).normalize() : new Vec3(0, 0, 1);
                Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(boss.getRandom().nextBoolean() ? 4.5D : -4.5D);
                double repulseAirY = boss.getLastTargetAirGap() > 6.0D ? -1.6D : 1.2D;
                Vec3 safe = boss.isAerialChaseMode()
                        ? WenJingEntity.findSafeAirPos(sl, oldPos, oldPos.add(dir.scale(6.5D)).add(side).add(0.0D, repulseAirY, 0.0D), 1.5D)
                        : WenJingEntity.findSafeGroundPos(sl, oldPos, oldPos.add(dir.scale(6.5D)).add(side)).add(0, 1.6D, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, oldPos, Vec3.ZERO, 1.0F, 0, 14, boss.getId());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, oldPos.add(0, 1.4, 0), Vec3.ZERO, 1.35F, 0xFFD426, 9, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, safe.add(0, 1.4, 0), Vec3.ZERO, 1.35F, 0xFFD426, 9, 0);
                WenJingEntity.broadcastSound(sl, oldPos, WenJingSounds.BLINK_STEP.getId().getPath(), 0.92F, 1.15F);
                boss.teleportTo(safe.x, safe.y, safe.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                boss.faceEntity(target, 180.0F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  15. 终结技：【超频瞬步·坠星】（地面经典砸地 + 高空捕空破飞带着砸地双路径；高空缠斗 >= 20s 全阶段主动发起）
    // ------------------------------------------------------------------
    private static final class OverclockMeteorAction extends WenJingAction {
        /** 实体触地后等待客户端 3-tick LivingEntity.lerpTo 插值与 yOld->y 渲染对齐的缓冲 tick，确保视觉脚底贴地后再触发二段音效与冲击波 */
        private static final int IMPACT_SYNC_DELAY_TICKS = 3;

        private boolean aerialSlamMode = false;
        private boolean forcedByAerialTimer = false;
        private boolean interceptResolved = false;
        private boolean grabbedTarget = false;
        private boolean landedForImpact = false;
        private boolean slamImpacted = false;
        private boolean voidSafeFallback = false;
        @Nullable
        private UUID grabbedUuid = null;
        private Vec3 diveOrigin = Vec3.ZERO;
        private Vec3 impactGround = Vec3.ZERO;
        private Vec3 interceptStart = Vec3.ZERO;
        private Vec3 interceptTargetPos = Vec3.ZERO;
        private int diveStartTick = 28;
        private int impactTick = 35;
        private int impactDetonateTick = 38;
        private int finishTick = 80;

        OverclockMeteorAction() {
            super("p3_overclock_meteor", "p3_meteor_slam", 160, 220, 0.0D, 68.0D, 55, 1, 3, Category.ULTIMATE);
        }

        @Override
        public boolean canUse(WenJingEntity boss, LivingEntity target, double dist) {
            if (boss.isAerialSlamForced()) {
                return dist <= 68.0D;
            }
            return boss.getPhase() >= 3 && dist <= 52.0D && boss.canUnlockMeteor();
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            aerialSlamMode = false;
            forcedByAerialTimer = boss.isAerialSlamForced();
            interceptResolved = false;
            grabbedTarget = false;
            landedForImpact = false;
            slamImpacted = false;
            voidSafeFallback = false;
            grabbedUuid = null;
            diveOrigin = boss.position();
            impactGround = boss.position();
            interceptStart = boss.position();
            interceptTargetPos = boss.position();
            diveStartTick = 28;
            impactTick = 35;
            impactDetonateTick = 38;
            finishTick = 80;

            boss.resetAerialCombatTicks(0);
            if (boss.getPhase() >= 3) {
                if (boss.getHealth() / Math.max(1.0F, boss.getMaxHealth()) < 0.22F) {
                    boss.markMeteorUsed();
                }
                boss.resetP3MeteorPressure();
            }
            boss.getNavigation().stop();
            boss.setNoGravity(true);
            boss.setDeltaMovement(Vec3.ZERO);
            boss.hurtMarked = true;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;

            if (t == 1) {
                if (boss.getPhase() >= 3) {
                    boss.setConstructState(WenJingEntity.CONSTRUCT_HIDDEN);
                }
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, boss.position().add(0, 1.4, 0), Vec3.ZERO, 1.6F, 0x00DCFF, 10, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, boss.position().add(0, 1.5, 0), Vec3.ZERO, 2.2F, 0x00DCFF, 16, 0);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BLINK_STEP.getId().getPath(), 0.90F, 1.15F);
                boss.setNoGravity(true);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                return;
            }
            if (t >= 2 && t < 12) {
                boss.setDeltaMovement(Vec3.ZERO);
                return;
            }
            // 在 t=12 锁阵瞬间实时决定地面/捕空路径，消除 t=1..11 期间玩家突然起飞导致的地面路径空中砸空气穿帮
            if (t == 12) {
                if (target != null && target.isAlive()) {
                    double airGap = WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ());
                    aerialSlamMode = forcedByAerialTimer || airGap > 4.0D || (boss.isAerialChaseMode() && airGap > 2.8D);
                } else {
                    aerialSlamMode = forcedByAerialTimer;
                }
            }

            if (aerialSlamMode) {
                tickAerialSlam(sl, boss, target, t);
            } else {
                tickGroundMeteor(sl, boss, target, t);
            }
        }

        private void tickGroundMeteor(ServerLevel sl, WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 12) {
                if (target == null) {
                    finished = true;
                    return;
                }
                impactGround = WenJingEntity.findSafeGroundPos(sl, target.position(), target.position());
                double probedY = WenJingEntity.probeSlamGroundY(sl, impactGround.x, impactGround.y + 0.5D, impactGround.z);
                if (!Double.isNaN(probedY) && probedY < impactGround.y - 0.5D) {
                    impactGround = new Vec3(impactGround.x, probedY, impactGround.z);
                }
                diveOrigin = WenJingEntity.findSafeAirPos(sl, impactGround, impactGround.add(0, 12.0D, 0), 3.0D);
                boss.teleportTo(diveOrigin.x, diveOrigin.y, diveOrigin.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hasImpulse = true;
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, diveOrigin.add(0, 1.2, 0), Vec3.ZERO, 1.6F, 0xFFD426, 10, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.TACTICAL_LOCK_RETICLE, impactGround.add(0, 1.1, 0), Vec3.ZERO, 1.6F, 0xFF1E42, 16, 0);
                WenJingEntity.broadcastSound(sl, impactGround, WenJingSounds.DANGER_LOCK_DING.getId().getPath(), 0.95F, 1.20F);
                for (int i = 0; i < 4; i++) {
                    double ang = i * (Math.PI * 0.5D);
                    Vec3 gp = WenJingEntity.findSafeGroundPos(sl, impactGround, impactGround.add(Math.cos(ang) * 3.8D, 0, Math.sin(ang) * 3.8D));
                    WenJingHazardEntity.spawnRunePillar(sl, boss, gp, 16, 2.4F, 10.0F);
                }
            }
            if (t > 12 && t < 27) {
                boss.setPos(diveOrigin);
                boss.setDeltaMovement(Vec3.ZERO);
            }
            // t=27：真正开始俯冲瞬间触发一段俯冲音爆
            if (t == 27) {
                WenJingEntity.broadcastSound(sl, diveOrigin, WenJingSounds.METEOR_DIVE.getId().getPath(), 1.0F, 1.15F);
            }
            if (t >= 28 && t <= 35 && !landedForImpact) {
                double u = (t - 27) / 8.0D;
                double ease = 0.60D * u + 0.40D * u * u;
                Vec3 pos = diveOrigin.lerp(impactGround, ease);
                if (t == 35 || pos.y <= impactGround.y + 0.15D) {
                    landedForImpact = true;
                    impactTick = t;
                    impactDetonateTick = t + IMPACT_SYNC_DELAY_TICKS;
                    finishTick = impactDetonateTick + 42;
                    boss.setNoGravity(false);
                    boss.setFlyingHigh(false);
                    boss.teleportTo(impactGround.x, impactGround.y, impactGround.z);
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.hasImpulse = true;
                    boss.hurtMarked = true;
                    return;
                } else {
                    boss.setPos(pos);
                    boss.hasImpulse = true;
                    boss.setDeltaMovement(Vec3.ZERO);
                    if (t == 30 || t == 33) {
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, pos, Vec3.ZERO, 1.0F, 0, 12, boss.getId());
                    }
                }
            }
            if (landedForImpact && !slamImpacted) {
                boss.setPos(impactGround);
                boss.setDeltaMovement(Vec3.ZERO);
                if (t >= impactDetonateTick) {
                    slamImpacted = true;
                    WenJingHazardEntity.spawnMeteorShockwave(sl, boss, impactGround, 18.0F, 14.0F);
                    WenJingEntity.broadcastSound(sl, impactGround, WenJingSounds.METEOR_IMPACT.getId().getPath(), 1.0F, 2.20F);
                    boss.setActiveAction("overload_stun");
                }
            }
            if (slamImpacted && t > impactDetonateTick && t < finishTick && (t - impactDetonateTick) % 10 == 0) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, boss.position().add(0, 1.3, 0), Vec3.ZERO, 0.9F, 0x00DCFF, 10, 0);
            }
            if (t >= finishTick) {
                finished = true;
            }
        }

        private void tickAerialSlam(ServerLevel sl, WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 12) {
                if (target == null || !target.isAlive()) {
                    finished = true;
                    return;
                }
                diveOrigin = WenJingEntity.findSafeAirPos(sl, target.position(), target.position().add(0.0D, 5.2D, 0.0D), 2.5D);
                boss.teleportTo(diveOrigin.x, diveOrigin.y, diveOrigin.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                boss.faceEntity(target, 180.0F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WARP_RIFT, diveOrigin.add(0, 1.2, 0), Vec3.ZERO, 1.65F, 0xFFD426, 12, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RED_DANGER_FLASH, diveOrigin.add(0, 1.35, 0),
                        target.position().add(0, 1.0, 0), 1.45F, 0xFF1E42, 10, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.TACTICAL_LOCK_RETICLE, target.position().add(0, 1.05, 0),
                        Vec3.ZERO, 1.55F, 0xFF1E42, 13, 0);
                WenJingEntity.broadcastSound(sl, target.position(), WenJingSounds.DANGER_LOCK_DING.getId().getPath(), 1.05F, 1.25F);
                return;
            }

            if (t > 12 && t < 25) {
                if (target != null && target.isAlive()) {
                    Vec3 hoverGoal = target.position().add(0.0D, 4.8D, 0.0D);
                    Vec3 nextHover = new Vec3(
                            Mth.lerp(0.24D, diveOrigin.x, hoverGoal.x),
                            Mth.lerp(0.30D, diveOrigin.y, Math.min(sl.getMaxBuildHeight() - 4.0D, hoverGoal.y)),
                            Mth.lerp(0.24D, diveOrigin.z, hoverGoal.z));
                    if (sl.noCollision(boss, boss.getBoundingBox().move(nextHover.subtract(boss.position())))) {
                        diveOrigin = nextHover;
                    }
                    boss.faceEntity(target, 40.0F);
                }
                boss.setPos(diveOrigin);
                boss.setDeltaMovement(Vec3.ZERO);
                return;
            }

            if (t == 25) {
                interceptStart = boss.position();
                if (target != null && target.isAlive()) {
                    Vec3 tv = boss.getTrackedTargetVel();
                    Vec3 rawTarget = target.position().add(tv.x * 2.0D, Mth.clamp(tv.y * 1.5D, -1.5D, 1.5D), tv.z * 2.0D);
                    Vec3 lungeDelta = rawTarget.subtract(interceptStart);
                    if (lungeDelta.lengthSqr() > 14.0D * 14.0D) {
                        rawTarget = interceptStart.add(lungeDelta.normalize().scale(14.0D));
                    }
                    interceptTargetPos = WenJingEntity.findSafeAirPos(sl, interceptStart, rawTarget, 0.5D);
                    boss.faceEntity(target, 180.0F);
                } else {
                    interceptTargetPos = interceptStart.add(0.0D, -4.5D, 0.0D);
                }
                WenJingEntity.broadcastSound(sl, interceptStart, WenJingSounds.METEOR_DIVE.getId().getPath(), 1.08F, 1.25F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, interceptStart, Vec3.ZERO, 1.0F, 0, 12, boss.getId());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, interceptStart.add(0, 1.2, 0),
                        interceptTargetPos.add(0, 1.0, 0), 1.35F, 0xFF1E42, 10, 0);
            }

            if (t >= 25 && t <= 27 && !interceptResolved) {
                double u = (t - 24) / 3.0D;
                Vec3 nextPos = interceptStart.lerp(interceptTargetPos, u);
                BlockHitResult clip = sl.clip(new ClipContext(
                        boss.position().add(0, 0.8D, 0), nextPos.add(0, 0.8D, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
                if (clip.getType() == HitResult.Type.BLOCK) {
                    nextPos = clip.getLocation().add(0.0D, 0.1D, 0.0D);
                }
                boss.setPos(nextPos);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                if (t == 26) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, nextPos, Vec3.ZERO, 1.0F, 0, 12, boss.getId());
                }

                LivingEntity caught = findAerialCatchTarget(sl, boss, target);
                if (caught != null) {
                    interceptResolved = true;
                    if (caught.isPassenger()) {
                        caught.stopRiding();
                    }
                    WenJingEntity.applyFlightSuppression(caught, 100, true);
                    boolean dealtCatch = caught.hurt(sl.damageSources().mobAttack(boss), 4.0F);
                    if (dealtCatch) {
                        boss.onAttackHitTarget();
                    }
                    WenJingEntity.broadcastSound(sl, caught.position(), WenJingSounds.GRAPPLE_HIT.getId().getPath(), 1.10F, 1.35F);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, caught.position().add(0, 1.0, 0), Vec3.ZERO, 1.35F, 0xFF1E42, 10, 1);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RED_DANGER_FLASH, boss.position().add(0, 1.2, 0),
                            caught.position().add(0, 1.0, 0), 1.3F, 0xFF1E42, 8, 0);

                    if (caught.isAlive()) {
                        grabbedTarget = true;
                        grabbedUuid = caught.getUUID();
                        boss.setGrappleTargetId(caught.getId());
                        setupAerialDiveTrajectory(sl, boss, t, true);
                        syncDraggedVictim(sl, boss, caught);
                    } else {
                        releaseAerialGrab(boss);
                        setupAerialDiveTrajectory(sl, boss, t, false);
                    }
                    return;
                }

                if (t == 27) {
                    interceptResolved = true;
                    // 玩家成功闪避空中截击：保留 120t 计时（若继续赖在天上 14 秒后再度抓人），文镜顺势独自下砸地面
                    boss.resetAerialCombatTicks(120);
                    setupAerialDiveTrajectory(sl, boss, t, false);
                }
                return;
            }

            if (t >= diveStartTick && !landedForImpact && !slamImpacted) {
                // 先于本帧位移校验防传送/跨维/离线断链，避免 140+ 格超高空单步大跨度误判超距松手
                LivingEntity activeVictim = null;
                if (grabbedTarget) {
                    LivingEntity victim = resolveGrabbed(sl);
                    if (victim == null || !victim.isAlive() || victim.isRemoved()
                            || victim.level() != sl
                            || (victim instanceof ServerPlayer sp && (sp.hasDisconnected() || sp.isSpectator()))
                            || victim.distanceToSqr(boss) > 256.0D) {
                        releaseAerialGrab(boss);
                    } else {
                        activeVictim = victim;
                    }
                }
                int totalDiveTicks = Math.max(1, impactTick - diveStartTick);
                double u = Mth.clamp((t - diveStartTick + 1) / (double) totalDiveTicks, 0.0D, 1.0D);
                double ease = 0.65D * u + 0.35D * u * u;
                Vec3 nextPos = diveOrigin.lerp(impactGround, ease);
                BlockHitResult diveClip = sl.clip(new ClipContext(
                        boss.position().add(0, 0.5D, 0), nextPos.add(0, 0.5D, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
                // 仅命中实心顶面时才提前触地，避免高空俯冲擦碰侧面边缘或树叶导致半空误爆二段音效
                if (diveClip.getType() == HitResult.Type.BLOCK
                        && diveClip.getDirection() == Direction.UP
                        && sl.getBlockState(diveClip.getBlockPos()).blocksMotion()) {
                    impactGround = new Vec3(diveClip.getLocation().x, diveClip.getLocation().y, diveClip.getLocation().z);
                    voidSafeFallback = false;
                    enterAerialTouchdown(sl, boss, activeVictim, t);
                    return;
                }
                boolean reachedGround = t >= impactTick - 1
                        || nextPos.y <= impactGround.y + 0.15D
                        || (!voidSafeFallback && boss.onGround() && boss.getY() <= impactGround.y + 0.5D);
                if (reachedGround) {
                    enterAerialTouchdown(sl, boss, activeVictim, t);
                    return;
                }
                boss.setPos(nextPos);
                boss.hasImpulse = true;
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                if ((t - diveStartTick) % 2 == 0) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, nextPos, Vec3.ZERO, 1.0F, 0, 11, boss.getId());
                }
                if (activeVictim != null) {
                    syncDraggedVictim(sl, boss, activeVictim);
                }
                return;
            }

            if (landedForImpact && !slamImpacted) {
                boss.setPos(impactGround);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.hurtMarked = true;
                if (t < impactDetonateTick) {
                    if (grabbedTarget) {
                        LivingEntity victim = resolveGrabbed(sl);
                        if (victim != null && victim.isAlive()) {
                            syncVictimOnGround(sl, boss, victim);
                        } else {
                            releaseAerialGrab(boss);
                        }
                    }
                    return;
                }
                slamImpacted = true;

                UUID excludedUuid = null;
                if (grabbedTarget) {
                    LivingEntity victim = resolveGrabbed(sl);
                    if (victim != null && victim.isAlive()) {
                        excludedUuid = victim.getUUID();
                        Vec3 fwd = Vec3.directionFromRotation(0.0F, boss.getYRot());
                        Vec3 landSpot = impactGround.add(fwd.scale(0.90D));
                        if (!sl.noCollision(victim, victim.getBoundingBox().move(landSpot.subtract(victim.position())))) {
                            landSpot = impactGround;
                        }
                        victim.teleportTo(landSpot.x, landSpot.y, landSpot.z);
                        victim.setDeltaMovement(fwd.x * 0.45D, voidSafeFallback ? -0.35D : 0.22D, fwd.z * 0.45D);
                        victim.fallDistance = 0.0F;
                        victim.hurtMarked = true;
                        // 地面砸地刷新 5 秒（100t）权威禁飞强制拖入地面战；无底虚空降级时压缩至 0.6s 短失衡，防掉虚空必死
                        if (voidSafeFallback) {
                            WenJingEntity.capFlightSuppression(victim, 12);
                        } else {
                            WenJingEntity.applyFlightSuppression(victim, 100, false);
                        }

                        float slamDmg = boss.getPhase() >= 3 ? 16.0F : 11.0F;
                        // 清除空中截击轻伤留下的 10t 受击无敌帧，防止低中空快速砸地吞掉终结伤害与吸血
                        victim.invulnerableTime = 0;
                        boolean dealtSlam = victim.hurt(sl.damageSources().mobAttack(boss), slamDmg);
                        if (dealtSlam) {
                            boss.onAttackHitTarget();
                            boss.onLifestealHit(boss.getPhase() >= 3 ? 0.08F : 0.05F, victim.position().add(0, 0.9, 0));
                        }
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, victim.position().add(0, 0.9, 0), Vec3.ZERO, 1.55F, 0x00DCFF, 12, 1);
                    }
                    releaseAerialGrab(boss);
                }

                float waveDmg = boss.getPhase() >= 3 ? 14.0F : 10.0F;
                if (voidSafeFallback) {
                    boss.setNoGravity(true);
                    WenJingHazardEntity.spawnMeteorShockwave(sl, boss, impactGround, 15.5F, waveDmg, true, excludedUuid);
                } else {
                    boss.setNoGravity(false);
                    boss.setFlyingHigh(false);
                    WenJingHazardEntity.spawnMeteorShockwave(sl, boss, impactGround, 18.0F, waveDmg, false, excludedUuid);
                }
                WenJingEntity.broadcastSound(sl, impactGround, WenJingSounds.METEOR_IMPACT.getId().getPath(), 1.0F, 2.20F);
                boss.setActiveAction("overload_stun");
            }

            if (slamImpacted && t > impactDetonateTick && t < finishTick) {
                if (voidSafeFallback) {
                    boss.setDeltaMovement(0.0D, -0.02D, 0.0D);
                    boss.hurtMarked = true;
                }
                if ((t - impactDetonateTick) % 10 == 0) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, boss.position().add(0, 1.3, 0), Vec3.ZERO, 0.9F, 0x00DCFF, 10, 0);
                }
            }

            if (t >= finishTick) {
                finished = true;
            }
        }

        private void enterAerialTouchdown(ServerLevel sl, WenJingEntity boss, @Nullable LivingEntity activeVictim, int t) {
            landedForImpact = true;
            impactTick = t;
            impactDetonateTick = t + IMPACT_SYNC_DELAY_TICKS;
            finishTick = impactDetonateTick + 36;
            boss.setNoGravity(voidSafeFallback);
            if (!voidSafeFallback) {
                boss.setFlyingHigh(false);
            }
            boss.teleportTo(impactGround.x, impactGround.y, impactGround.z);
            boss.setDeltaMovement(Vec3.ZERO);
            boss.hasImpulse = true;
            boss.hurtMarked = true;
            if (activeVictim != null && activeVictim.isAlive()) {
                syncVictimOnGround(sl, boss, activeVictim);
            }
        }

        private void syncVictimOnGround(ServerLevel sl, WenJingEntity boss, LivingEntity victim) {
            if (victim.isPassenger()) {
                victim.stopRiding();
            }
            WenJingEntity.applyFlightSuppression(victim, 100, true);
            Vec3 fwd = Vec3.directionFromRotation(0.0F, boss.getYRot());
            Vec3 landSpot = impactGround.add(fwd.scale(0.90D));
            if (!sl.noCollision(victim, victim.getBoundingBox().move(landSpot.subtract(victim.position())))) {
                landSpot = impactGround;
            }
            victim.teleportTo(landSpot.x, landSpot.y, landSpot.z);
            victim.setDeltaMovement(Vec3.ZERO);
            victim.fallDistance = 0.0F;
            victim.hurtMarked = true;
        }

        private void setupAerialDiveTrajectory(ServerLevel sl, WenJingEntity boss, int curTick, boolean hasVictim) {
            diveOrigin = boss.position();
            double slamY = WenJingEntity.probeSlamGroundY(sl, diveOrigin.x, diveOrigin.y, diveOrigin.z);
            if (Double.isNaN(slamY)) {
                voidSafeFallback = true;
                double drop = hasVictim ? 16.0D : 14.0D;
                impactGround = new Vec3(diveOrigin.x, Math.max(sl.getMinBuildHeight() + 10.0D, diveOrigin.y - drop), diveOrigin.z);
            } else {
                voidSafeFallback = false;
                impactGround = new Vec3(diveOrigin.x, slamY, diveOrigin.z);
            }
            double dropDist = Math.max(0.0D, diveOrigin.y - impactGround.y);
            int diveTicks = dropDist <= 1.2D
                    ? 1
                    : (hasVictim
                        ? Mth.clamp((int) Math.ceil(dropDist / 3.2D), 3, 45)
                        : Mth.clamp((int) Math.ceil(dropDist / 3.5D), 3, 40));
            diveStartTick = curTick + 1;
            impactTick = diveStartTick + diveTicks;
            impactDetonateTick = impactTick + IMPACT_SYNC_DELAY_TICKS;
            finishTick = impactDetonateTick + 36;
        }

        @Nullable
        private LivingEntity findAerialCatchTarget(ServerLevel sl, WenJingEntity boss, @Nullable LivingEntity target) {
            if (target != null && target.isAlive() && !target.isSpectator() && boss.distanceToSqr(target) <= 3.8D * 3.8D) {
                return target;
            }
            AABB box = boss.getBoundingBox().inflate(3.4D);
            List<LivingEntity> nearby = sl.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !e.isSpectator() && e != boss && !boss.isAlliedTo(e)
                            && (e instanceof net.minecraft.world.entity.player.Player || e == target));
            return nearby.isEmpty() ? null : nearby.get(0);
        }

        private void syncDraggedVictim(ServerLevel sl, WenJingEntity boss, LivingEntity victim) {
            if (victim.isPassenger()) {
                victim.stopRiding();
            }
            WenJingEntity.applyFlightSuppression(victim, 100, true);
            Vec3 fwd = Vec3.directionFromRotation(0.0F, boss.getYRot());
            Vec3 carry = boss.position().add(fwd.scale(0.85D)).add(0.0D, -0.35D, 0.0D);
            if (carry.y < impactGround.y + 0.05D) {
                carry = new Vec3(carry.x, impactGround.y + 0.05D, carry.z);
            }
            if (!sl.noCollision(victim, victim.getBoundingBox().move(carry.subtract(victim.position())))) {
                carry = boss.position();
            }
            victim.teleportTo(carry.x, carry.y, carry.z);
            victim.setDeltaMovement(0.0D, -1.4D, 0.0D);
            victim.fallDistance = 0.0F;
            victim.hurtMarked = true;
        }

        @Nullable
        private LivingEntity resolveGrabbed(ServerLevel sl) {
            if (grabbedUuid == null) return null;
            Entity e = sl.getEntity(grabbedUuid);
            return e instanceof LivingEntity le ? le : null;
        }

        private void releaseAerialGrab(WenJingEntity boss) {
            grabbedTarget = false;
            grabbedUuid = null;
            boss.setGrappleTargetId(-1);
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            releaseAerialGrab(boss);
            if (interrupted || !voidSafeFallback || !boss.isAlive()) {
                boss.setNoGravity(false);
            }
            if (boss.getPhase() >= 3 && boss.isAlive()) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
                boss.setTargetHoverHeight(boss.isAerialChaseMode() ? 1.60F : 1.35F);
            } else if (boss.isAlive()) {
                boss.setTargetHoverHeight(boss.isAerialChaseMode() ? 1.10F : 0.0F);
                if (!boss.isAerialChaseMode()) {
                    boss.setFlyingHigh(false);
                }
            } else {
                boss.setFlyingHigh(false);
            }
        }
    }
}

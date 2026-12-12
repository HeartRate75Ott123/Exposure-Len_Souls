package com.plumejade.lensouls.wenjing.combat;

import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBarrageEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBoltEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingHazardEntity;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 文镜全套三阶段技能模组实现（精准对齐设计时间轴与数学轨迹）。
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
        mgr.register("p3_overclock_meteor", OverclockMeteorAction::new);
    }

    private static Vec3 aimDir(WenJingEntity boss, @Nullable LivingEntity target) {
        if (target != null && target.isAlive()) {
            Vec3 from = boss.position().add(0, 1.55, 0);
            Vec3 to = target.position().add(0, target.getBbHeight() * 0.55, 0);
            Vec3 d = to.subtract(from);
            if (d.lengthSqr() > 1e-4) return d.normalize();
        }
        float rad = boss.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
    }

    // ------------------------------------------------------------------
    //  1. 招牌体术：【枪斗·钩锁飞跃】（43 ticks / 2.15s，鬼泣 5 风格交互技）
    // ------------------------------------------------------------------
    private static final class GrappleVaultAction extends WenJingAction {
        private boolean grappleConnected = false;
        private boolean abortedToBlink = false;
        private boolean grappleSnapped = false;
        private Vec3 p0 = Vec3.ZERO;
        private Vec3 p1 = Vec3.ZERO;
        private Vec3 p2 = Vec3.ZERO;

        GrappleVaultAction() {
            super("grapple_vault", "grapple_vault", 43, 140, 0.0D, 6.2D, 36, 1, 2, Category.GUN_MELEE);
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

            // ① 三连点射（0 ~ 10t：第 2、5、8 tick 发射 1.8 格/t 高速光弹 + 同步向后滑步 1.5 格）
            if (t <= 10) {
                boss.faceEntity(target, 32.0F);
                if (t == 2 || t == 5 || t == 8) {
                    Vec3 muzzle = boss.position().add(0, 1.55, 0);
                    Vec3 dir = aimDir(boss, target);
                    WenJingBoltEntity.spawn(sl, boss, muzzle, dir.scale(1.80D),
                            WenJingBoltEntity.KIND_PISTOL, 5.5F, 0x00F0FF, false, 0.22F);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, muzzle, muzzle.add(dir.scale(9.0)),
                            0.85F, 0x00F0FF, 5, 0);
                    if (t == 2) {
                        WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.PISTOL_BURST.getId().getPath());
                    }
                }
                if (t >= 1 && t <= 8) {
                    Vec3 away = boss.position().subtract(target.position());
                    Vec3 hAway = away.horizontalDistanceSqr() > 1e-4 ? new Vec3(away.x, 0, away.z).normalize() : Vec3.ZERO;
                    boss.setDeltaMovement(hAway.x * 0.20D, boss.getDeltaMovement().y, hAway.z * 0.20D);
                    boss.hurtMarked = true;
                }
                return;
            }

            // ② 钩锁突刺（10 ~ 16t：第 10t 弹出能量钩锁；第 13t 判定命中或未命中无缝转横向瞬步）
            if (t == 11) {
                boss.faceEntity(target, 45.0F);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.GRAPPLE_FIRE.getId().getPath());
            }
            if (t == 13) {
                double dist = boss.distanceTo(target);
                if (dist <= 9.5D) {
                    grappleConnected = true;
                    boss.setGrappleTargetId(target.getId());
                    // 0.35s 强减速/微硬直（不锁视角，允许玩家抬头看空翻并转身防御）
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 7, 4, false, false, false));
                    WenJingEntity.broadcastSound(sl, target.position(), WenJingSounds.GRAPPLE_HIT.getId().getPath());
                } else {
                    // 未命中：立即中断后续动作，无缝接一次横向瞬步避免原地尬演！
                    abortedToBlink = true;
                    Vec3 toT = target.position().subtract(boss.position());
                    Vec3 side = new Vec3(-toT.z, 0, toT.x).normalize().scale(4.5D);
                    Vec3 safe = WenJingEntity.findSafeGroundPos(sl, boss.position(), boss.position().add(side));
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, boss.position(), Vec3.ZERO, 1.0F, 0x00F0FF, 12, boss.getId());
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, boss.position().add(0, 1.2, 0), safe.add(0, 1.2, 0), 1.0F, 0x00F0FF, 10, 0);
                    boss.teleportTo(safe.x, safe.y, safe.z);
                    boss.setActiveAction("blink_z");
                    finished = true;
                    return;
                }
            }

            // ③ 越顶空翻（16 ~ 28t：二次贝塞尔曲线 + Ease-In-Out + 防卡墙射线校验 + tick 19/22/25 残影）
            if (t == 16 && grappleConnected) {
                p0 = boss.position();
                Vec3 dRaw = target.position().subtract(p0);
                Vec3 dirH = dRaw.horizontalDistanceSqr() > 1e-4 ? new Vec3(dRaw.x, 0, dRaw.z).normalize()
                        : new Vec3(-Mth.sin(boss.getYRot() * Mth.DEG_TO_RAD), 0, Mth.cos(boss.getYRot() * Mth.DEG_TO_RAD));
                Vec3 rawLanding = target.position().add(dirH.scale(4.0D));
                p2 = WenJingEntity.findSafeGroundPos(sl, target.position(), rawLanding);
                p1 = target.position().add(0.0D, 5.8D, 0.0D);

                boss.setNoGravity(true);
                boss.setVaulting(true);
                WenJingEntity.broadcastSound(sl, p0, WenJingSounds.THRUSTER_SONIC.getId().getPath());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, p0.add(0, 1.2, 0), p1, 1.1F, 0x00F0FF, 10, 0);
            }

            if (t >= 16 && t <= 28 && grappleConnected) {
                double tNorm = (t - 16) / 12.0D;
                // Ease-In-Out: u = (1 - cos(pi * tNorm)) / 2
                double u = (1.0D - Math.cos(Math.PI * tNorm)) * 0.5D;
                double omt = 1.0D - u;
                Vec3 pos = p0.scale(omt * omt).add(p1.scale(2.0D * omt * u)).add(p2.scale(u * u));
                boss.setPos(pos);
                boss.setDeltaMovement(Vec3.ZERO);

                // u = 0.45 即将越顶瞬间主动断开能量钩锁化作电火花
                if (!grappleSnapped && u >= 0.45D) {
                    grappleSnapped = true;
                    boss.setGrappleTargetId(-1);
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GRAPPLE_SNAP_SPARK,
                            pos.lerp(target.position().add(0, 1.1, 0), 0.5D), Vec3.ZERO, 1.0F, 0x00F0FF, 10, 0);
                }

                // tick 19 / 22 / 25（u ≈ 0.25 / 0.50 / 0.75）烘焙三段定格真实骨骼流光残影！
                if (t == 19 || t == 22 || t == 25) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, pos, Vec3.ZERO, 1.0F, 0x00F0FF, 12, boss.getId());
                }
                return;
            }

            // ④ 落地转身（28 ~ 33t：精准落于玩家正后方 4 格 + 猩红十字闪光 + “叮——”防背刺锁定音）
            if (t == 29) {
                boss.setNoGravity(false);
                boss.setVaulting(false);
                boss.setGrappleTargetId(-1);
                boss.setPos(p2);
                boss.faceEntity(target, 180.0F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.RED_DANGER_FLASH, boss.position().add(0, 1.55, 0),
                        target.position().add(0, 1.1, 0), 1.4F, 0xFF1E42, 8, 0);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.DANGER_LOCK_DING.getId().getPath());
                return;
            }
            if (t > 29 && t < 34) {
                boss.faceEntity(target, 45.0F);
                return;
            }

            // ⑤ 背身处决（第 34 tick 射出高伤破盾穿透蓄力弹 + 35 ~ 43t 甩枪收势反打窗口）
            if (t == 34) {
                boss.faceEntity(target, 45.0F);
                Vec3 muzzle = boss.position().add(0, 1.55, 0);
                Vec3 dir = aimDir(boss, target);
                WenJingBoltEntity.spawn(sl, boss, muzzle, dir.scale(2.15D),
                        WenJingBoltEntity.KIND_EXECUTION, 14.0F, 0xFF1E42, true, 0.75F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.EXECUTION_BEAM_RIPPLE, muzzle, muzzle.add(dir.scale(14.0)),
                        1.4F, 0x00F0FF, 12, 0);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, muzzle, Vec3.ZERO, 0.9F, 0, 8, 0);
                WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.CHARGED_EXECUTION.getId().getPath());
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
    //  2. 高机动位移：【高步进瞬步·Z字三连闪 + 残影 0.8s 延迟补射 + 流光狼同调瞬步】
    // ------------------------------------------------------------------
    private static final class ZStepBlinkAction extends WenJingAction {
        ZStepBlinkAction() {
            super("z_step_blink", "blink_z", 24, 70, 0.0D, 32.0D, 24, 1, 3, Category.BLINK);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            // 节奏清晰的 Z 字三连折线瞬移（ticks 3, 9, 15；第 16t 落地稳身补射）
            if (t == 3 || t == 9 || t == 15) {
                Vec3 oldPos = boss.position();
                Vec3 aim = aimDir(boss, target);
                // 原地烘焙真实骨骼残影并安排 0.8 秒（16t）后延迟补射一发低伤害光弹
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, oldPos, Vec3.ZERO, 1.0F, 0x00F0FF, 18, boss.getId());
                boss.scheduleAfterimageShot(oldPos.add(0, 1.55, 0), aim, 16, 4.5F);

                // Z 字折线落点
                double sign = (t == 9) ? -1.0D : 1.0D;
                Vec3 toT = target.position().subtract(oldPos);
                Vec3 fwd = toT.horizontalDistanceSqr() > 1e-4 ? new Vec3(toT.x, 0, toT.z).normalize() : new Vec3(1, 0, 0);
                Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
                double desiredDist = boss.distanceTo(target) > 10.0D ? 3.2D : -1.2D;
                Vec3 rawDest = oldPos.add(fwd.scale(desiredDist)).add(right.scale(sign * 4.2D));
                Vec3 safe = WenJingEntity.findSafeGroundPos(sl, oldPos, rawDest);

                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, oldPos.add(0, 1.2, 0), safe.add(0, 1.2, 0), 1.05F, 0x00F0FF, 10, 0);
                WenJingEntity.broadcastSound(sl, oldPos, WenJingSounds.BLINK_STEP.getId().getPath());
                boss.teleportTo(safe.x, safe.y, safe.z);
                boss.faceEntity(target, 180.0F);

                if (t == 3) {
                    boss.syncBlinkPhantomWolves(target);
                }
            }
            if (t == 16) {
                // 末段落地本体同步补一发压制弹（与 blink_z 0.80s 枪口后坐力精准对齐）
                boss.faceEntity(target, 180.0F);
                Vec3 muzzle = boss.position().add(0, 1.55, 0);
                Vec3 d = aimDir(boss, target);
                WenJingBoltEntity.spawn(sl, boss, muzzle, d.scale(1.75D),
                        WenJingBoltEntity.KIND_PISTOL, 6.0F, 0x00F0FF, false, 0.20F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, muzzle, muzzle.add(d.scale(10.0)), 0.85F, 0x00F0FF, 5, 0);
                WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.PISTOL_SHOT.getId().getPath());
            }
        }
    }

    // ------------------------------------------------------------------
    //  3. 常态三连点射（中距离压制）
    // ------------------------------------------------------------------
    private static final class GunBurstAction extends WenJingAction {
        GunBurstAction() {
            super("gun_burst", "gun_burst", 16, 40, 3.0D, 26.0D, 20, 1, 2, Category.GUN_MELEE);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 35.0F);
            if (t == 3 || t == 6 || t == 9) {
                Vec3 muzzle = boss.position().add(0, 1.55, 0);
                Vec3 dir = aimDir(boss, target);
                WenJingBoltEntity.spawn(sl, boss, muzzle, dir.scale(1.80D),
                        WenJingBoltEntity.KIND_PISTOL, 6.0F, 0x00F0FF, false, 0.18F);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GUN_MUZZLE_TRACER, muzzle, muzzle.add(dir.scale(11.0)), 0.8F, 0x00F0FF, 5, 0);
                if (t == 3) {
                    WenJingEntity.broadcastSound(sl, muzzle, WenJingSounds.PISTOL_BURST.getId().getPath());
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  4. 全息速构（1.0s 拼装棱镜无人机或护盾发生器）
    // ------------------------------------------------------------------
    private static final class HoloConstructAction extends WenJingAction {
        HoloConstructAction() {
            super("holo_construct", "summon_cast", 24, 150, 0.0D, 36.0D, 18, 1, 3, Category.CONSTRUCT);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (target != null) boss.faceEntity(target, 20.0F);
            if (t == 4) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BOOK_FLIP.getId().getPath());
            }
            if (t == 16) {
                List<WenJingDroneEntity> existing = sl.getEntitiesOfClass(WenJingDroneEntity.class, boss.getBoundingBox().inflate(32.0D),
                        d -> d.isAlive() && (d.getVariant() == WenJingDroneEntity.VARIANT_PRISM || d.getVariant() == WenJingDroneEntity.VARIANT_SHIELD));
                if (existing.size() < 3) {
                    boolean spawnShield = boss.getRandom().nextFloat() < 0.35F;
                    int variant = spawnShield ? WenJingDroneEntity.VARIANT_SHIELD : WenJingDroneEntity.VARIANT_PRISM;
                    double ang = boss.getRandom().nextDouble() * Math.PI * 2.0D;
                    Vec3 pos = boss.position().add(Math.cos(ang) * 2.8D, 2.6D, Math.sin(ang) * 2.8D);
                    WenJingDroneEntity.spawn(sl, boss, variant, pos, ang, 320);
                    WenJingEntity.broadcastSound(sl, pos, WenJingSounds.HOLO_CONSTRUCT.getId().getPath());
                } else {
                    // 场上已有 3 台时，让其中一台在空中丝滑变形切换形态（棱镜炮台 ↔ 护盾发生器），展现机械构筑质感！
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
    //  5. 有预警：轨道炮网格（1.2s 红金扫描预警框 -> 3 道交叉高能光束切割）
    // ------------------------------------------------------------------
    private static final class RailgunGridAction extends WenJingAction {
        RailgunGridAction() {
            super("railgun_grid", "summon_cast", 28, 110, 4.0D, 34.0D, 22, 1, 3, Category.TELEGRAPH_AOE);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 25.0F);
            if (t == 6) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.RAILGUN_CHARGE.getId().getPath());
                float baseYaw = boss.getYRot();
                Vec3 center = target.position();
                int count = boss.getPhase() >= 2 ? 3 : 2;
                for (int i = 0; i < count; i++) {
                    float yaw = baseYaw + (i - (count - 1) * 0.5F) * 48.0F;
                    float rad = yaw * Mth.DEG_TO_RAD;
                    Vec3 dir = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
                    Vec3 start = center.subtract(dir.scale(11.0D));
                    WenJingHazardEntity.spawnRailgunLine(sl, boss, start, yaw, 0.95F, 22.0F, 24, 10.0F);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  6. 有预警：符文爆破阵（玩家脚下预判连续铺设 4 个圆形法阵，延迟 1.0s 喷发能量柱）
    // ------------------------------------------------------------------
    private static final class RuneBlastArrayAction extends WenJingAction {
        private Vec3 predictedVel = Vec3.ZERO;

        RuneBlastArrayAction() {
            super("rune_blast_array", "summon_cast", 26, 95, 2.0D, 32.0D, 22, 1, 3, Category.TELEGRAPH_AOE);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 20.0F);
            if (t == 2) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BOOK_FLIP.getId().getPath());
            }
            if (t == 4 || t == 8 || t == 12 || t == 16) {
                int idx = (t - 4) / 4;
                predictedVel = target.getDeltaMovement();
                Vec3 lead = new Vec3(predictedVel.x, 0, predictedVel.z).scale(6.0D + idx * 3.0D);
                Vec3 pos = WenJingEntity.findSafeGroundPos(sl, target.position(), target.position().add(lead));
                WenJingHazardEntity.spawnRunePillar(sl, boss, pos, 20, 2.3F, 9.5F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  7. 生物改造：召唤 3 只幽灵流光狼（二阶段起）
    // ------------------------------------------------------------------
    private static final class SummonWolvesAction extends WenJingAction {
        SummonWolvesAction() {
            super("summon_wolves", "summon_cast", 24, 190, 0.0D, 36.0D, 24, 2, 2, Category.SUMMON);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (t == 12) {
                int aliveWolves = sl.getEntitiesOfClass(PhantomWolfEntity.class, boss.getBoundingBox().inflate(42.0D), LivingEntity::isAlive).size();
                int toSpawn = Math.max(0, 3 - aliveWolves);
                if (toSpawn > 0) {
                    WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.WOLF_SUMMON.getId().getPath());
                    for (int i = 0; i < toSpawn; i++) {
                        double ang = (i - 1) * 1.05D + Math.toRadians(boss.getYRot() + 90.0F);
                        Vec3 spawn = WenJingEntity.findSafeGroundPos(sl, boss.position(),
                                boss.position().add(Math.cos(ang) * 3.2D, 0, Math.sin(ang) * 3.2D));
                        PhantomWolfEntity.spawn(sl, boss, target, spawn, (i - 1) * 0.9D, false);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  8. 无预警长弹幕：【花瓣双螺旋弹幕】（6s~8s + 3 台可击破供能无人机 -> 全破 4s 过载硬直！）
    // ------------------------------------------------------------------
    private static final class PetalBarrageAction extends WenJingAction {
        private final List<WenJingDroneEntity> nodes = new ArrayList<>();

        PetalBarrageAction() {
            super("petal_barrage", "cast_barrage", 130, 170, 0.0D, 36.0D, 26, 2, 2, Category.BARRAGE);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            nodes.clear();
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            if (target != null) boss.faceEntity(target, 10.0F);
            if (t == 6) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PETAL_BARRAGE_CAST.getId().getPath());
                WenJingBarrageEntity barrage = WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DUAL_HELIX_PETAL, 120, boss.getYRot(), 5.5F);
                boss.registerChannelBarrage(barrage, 3, false);
                for (int i = 0; i < 3; i++) {
                    double ang = i * (Math.PI * 2.0D / 3.0D);
                    Vec3 pos = boss.position().add(Math.cos(ang) * 3.0D, 2.5D, Math.sin(ang) * 3.0D);
                    nodes.add(WenJingDroneEntity.spawn(sl, boss, WenJingDroneEntity.VARIANT_ENERGY_NODE, pos, ang, 135));
                }
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.clearChannelBarrage();
            for (WenJingDroneEntity n : nodes) {
                if (n.isAlive()) n.discard();
            }
            nodes.clear();
        }
    }

    // ------------------------------------------------------------------
    //  9. 无预警：【折线追踪光矢】（8 枚分两批，斜向佯攻 -> 急停闪环 -> 直线高速穿刺）
    // ------------------------------------------------------------------
    private static final class DoglegLancesAction extends WenJingAction {
        DoglegLancesAction() {
            super("dogleg_lances", "summon_cast", 24, 95, 4.0D, 36.0D, 24, 2, 3, Category.BARRAGE);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 30.0F);
            if (t == 8) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.LANCE_CHARGE.getId().getPath());
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DOGLEG_LANCES, 20, boss.getYRot(), 7.0F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  10. 无预警：【正弦波扫射幕墙】（DNA 双链交织 S 型弹幕墙）
    // ------------------------------------------------------------------
    private static final class SinusoidalCurtainAction extends WenJingAction {
        SinusoidalCurtainAction() {
            super("sinusoidal_curtain", "cast_barrage", 64, 120, 4.0D, 36.0D, 22, 2, 3, Category.BARRAGE);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 22.0F);
            if (t == 8) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PETAL_BARRAGE_CAST.getId().getPath());
                float yaw = boss.getYRot();
                float rad = yaw * Mth.DEG_TO_RAD;
                Vec3 rgt = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
                // 左右两侧发射两组交错正弦双链
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position().add(rgt.scale(-2.6D)),
                        WenJingBarrageEntity.MODE_SINUSOIDAL_CURTAIN, 52, yaw, 5.5F);
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position().add(rgt.scale(2.6D)),
                        WenJingBarrageEntity.MODE_SINUSOIDAL_CURTAIN, 52, yaw, 5.5F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  阶段转场：二阶段【相位猎群】 & 三阶段【超频构筑】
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
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, boss.position().add(0, 1.3, 0), Vec3.ZERO, 2.0F, 0x00F0FF, 22, 2);
            }
            if (t == 14) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.WOLF_SUMMON.getId().getPath());
                for (int i = 0; i < 3; i++) {
                    double ang = i * (Math.PI * 2.0D / 3.0D);
                    Vec3 pos = WenJingEntity.findSafeGroundPos(sl, boss.position(),
                            boss.position().add(Math.cos(ang) * 3.6D, 0, Math.sin(ang) * 3.6D));
                    PhantomWolfEntity.spawn(sl, boss, target, pos, (i - 1) * 0.95D, false);
                }
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.setTransitioning(false);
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
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl)) return;
            boss.setDeltaMovement(Vec3.ZERO);
            if (t == 2) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.CONSTRUCT_ASSEMBLE.getId().getPath());
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, boss.position().add(0, 1.8, 0), Vec3.ZERO, 2.8F, 0xFFD426, 28, 3);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, boss.position(), Vec3.ZERO, 1.3F, 0, 16, 0);
            }
            if (t == 30) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
            boss.setTransitioning(false);
        }
    }

    // ------------------------------------------------------------------
    //  11. 三阶段专属：【矩阵斩舰炮】（1.5s 4 格红带预警 -> 恒定角速度横扫 + 3s 灼烧线 + 左臂散射光球）
    // ------------------------------------------------------------------
    private static final class MatrixCannonAction extends WenJingAction {
        MatrixCannonAction() {
            super("p3_matrix_cannon", "p3_sweeping_cannon", 66, 150, 0.0D, 36.0D, 28, 3, 3, Category.TELEGRAPH_AOE);
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            if (t == 1) {
                boss.faceEntity(target, 180.0F);
                float startYaw = boss.getYRot() - 55.0F;
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.RAILGUN_CHARGE.getId().getPath());
                WenJingHazardEntity.spawnSweepingCannon(sl, boss, boss.position(), startYaw, 110.0F, 22.0F, 30, 34, 12.0F);
            }
            // 横扫中左臂星盘同步撒出两波低速散射光球封锁跳跃高度
            if (t == 36 || t == 50) {
                Vec3 origin = boss.position().add(0, 2.2, 0);
                for (int i = -2; i <= 2; i++) {
                    float yaw = boss.getYRot() + i * 20.0F;
                    float rad = yaw * Mth.DEG_TO_RAD;
                    Vec3 dir = new Vec3(-Mth.sin(rad), -0.05D, Mth.cos(rad)).normalize();
                    WenJingBoltEntity.spawn(sl, boss, origin, dir.scale(0.55D),
                            WenJingBoltEntity.KIND_DRONE_LASER, 5.5F, 0xFFD426, false, 0.15F);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  12. 三阶段专属：【六翼天网】（隐藏背部六翼，在场地六顶点生成 6 台独立浮游翼 + 9s 复合长弹幕 + 破 3 过载！）
    // ------------------------------------------------------------------
    private static final class SixWingSkynetAction extends WenJingAction {
        private final List<WenJingDroneEntity> wings = new ArrayList<>();

        SixWingSkynetAction() {
            super("p3_six_wing_skynet", "cast_barrage", 185, 220, 0.0D, 38.0D, 30, 3, 3, Category.BARRAGE);
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            wings.clear();
            boss.setConstructState(WenJingEntity.CONSTRUCT_WINGS_DEPLOYED);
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
                    Vec3 wPos = center.add(Math.cos(ang) * 9.5D, 2.6D, Math.sin(ang) * 9.5D);
                    wings.add(WenJingDroneEntity.spawn(sl, boss, WenJingDroneEntity.VARIANT_SIX_WING, wPos, ang, 185));
                }
            }
            // 1.0s 悬停就位后：9 秒花瓣双螺旋 + 正弦波复合长弹幕，本体获得 50% 减伤护盾，击毁任意 3 翼触发 4s 过载！
            if (t == 20) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.PETAL_BARRAGE_CAST.getId().getPath());
                WenJingBarrageEntity mainBarrage = WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DUAL_HELIX_PETAL, 160, boss.getYRot(), 6.0F);
                boss.registerChannelBarrage(mainBarrage, 3, true);
            }
            if (t == 40 || t == 95 || t == 145) {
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
            if (boss.getPhase() >= 3) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
            }
            for (WenJingDroneEntity w : wings) {
                if (w.isAlive()) w.discard();
            }
            wings.clear();
        }
    }

    // ------------------------------------------------------------------
    //  13. 三阶段专属：【狼群相位齐射】（4 道流光残影冲出 4 只强化幽灵狼 + 折线追踪光矢同步夹击）
    // ------------------------------------------------------------------
    private static final class WolfPhaseSalvoAction extends WenJingAction {
        WolfPhaseSalvoAction() {
            super("p3_wolf_phase_salvo", "summon_cast", 26, 175, 4.0D, 38.0D, 22, 3, 3, Category.SUMMON);
        }

        @Override
        public int dynamicWeight(WenJingEntity boss, LivingEntity target, double dist) {
            return boss.getTargetKitingTicks() > 40 ? weight + 18 : weight;
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;
            boss.faceEntity(target, 30.0F);
            if (t == 8) {
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.WOLF_SUMMON.getId().getPath());
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.LANCE_CHARGE.getId().getPath());
                for (int i = 0; i < 4; i++) {
                    double ang = i * (Math.PI * 0.5D) + Math.PI * 0.25D;
                    Vec3 pos = WenJingEntity.findSafeGroundPos(sl, boss.position(),
                            boss.position().add(Math.cos(ang) * 4.2D, 0, Math.sin(ang) * 4.2D));
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, pos, Vec3.ZERO, 1.0F, 0x00F0FF, 16, boss.getId());
                    PhantomWolfEntity.spawn(sl, boss, target, pos, (i - 1.5D) * 0.8D, true);
                }
                WenJingBarrageEntity.spawn(sl, boss, target, boss.position(),
                        WenJingBarrageEntity.MODE_DOGLEG_LANCES, 20, boss.getYRot(), 7.5F);
            }
        }
    }

    // ------------------------------------------------------------------
    //  14. 三阶段终结技（<15% 血量解锁）：【超频瞬步·坠星】（消失 0.6s -> 12 格高空砸法阵 -> 解除构造体流星砸地 + 2s 散热硬直）
    // ------------------------------------------------------------------
    private static final class OverclockMeteorAction extends WenJingAction {
        private Vec3 diveOrigin = Vec3.ZERO;
        private Vec3 impactGround = Vec3.ZERO;

        OverclockMeteorAction() {
            super("p3_overclock_meteor", "p3_meteor_slam", 78, 280, 0.0D, 40.0D, 45, 3, 3, Category.ULTIMATE);
        }

        @Override
        public boolean canUse(WenJingEntity boss, LivingEntity target, double dist) {
            float ratio = boss.getHealth() / Math.max(1.0F, boss.getMaxHealth());
            return boss.getPhase() == 3 && ratio < 0.15F;
        }

        @Override
        protected void onStart(WenJingEntity boss, @Nullable LivingEntity target) {
            boss.markMeteorUsed();
            boss.getNavigation().stop();
        }

        @Override
        protected void onTick(WenJingEntity boss, @Nullable LivingEntity target, int t) {
            if (!(boss.level() instanceof ServerLevel sl) || target == null) return;

            // 0..12t (0.6s)：解体为流光粒子原地隐遁
            if (t == 1) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_HIDDEN);
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, boss.position().add(0, 1.5, 0), Vec3.ZERO, 2.2F, 0x00F0FF, 16, 0);
                WenJingEntity.broadcastSound(sl, boss.position(), WenJingSounds.BLINK_STEP.getId().getPath());
                boss.setNoGravity(true);
            }
            // 第 12t：瞬移至玩家正上方 12 格高空并砸下一轮圆形符文爆破阵
            if (t == 12) {
                impactGround = WenJingEntity.findSafeGroundPos(sl, target.position(), target.position());
                diveOrigin = impactGround.add(0, 12.0D, 0);
                boss.teleportTo(diveOrigin.x, diveOrigin.y, diveOrigin.z);
                boss.setDeltaMovement(Vec3.ZERO);
                for (int i = 0; i < 4; i++) {
                    double ang = i * (Math.PI * 0.5D);
                    Vec3 gp = WenJingEntity.findSafeGroundPos(sl, impactGround, impactGround.add(Math.cos(ang) * 3.8D, 0, Math.sin(ang) * 3.8D));
                    WenJingHazardEntity.spawnRunePillar(sl, boss, gp, 16, 2.4F, 10.0F);
                }
                WenJingEntity.broadcastSound(sl, diveOrigin, WenJingSounds.METEOR_DIVE.getId().getPath());
            }
            // 12..28t (0.8s)：高空蓄势
            if (t > 12 && t < 28) {
                boss.setPos(diveOrigin);
                boss.setDeltaMovement(Vec3.ZERO);
            }
            // 28..35t：化作青蓝流星高速俯冲砸地
            if (t >= 28 && t <= 35) {
                double u = (t - 28) / 7.0D;
                Vec3 pos = diveOrigin.lerp(impactGround, u * u);
                boss.setPos(pos);
                boss.setDeltaMovement(Vec3.ZERO);
                if (t == 30 || t == 33) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BONE_AFTERIMAGE, pos, Vec3.ZERO, 1.0F, 0x00F0FF, 12, boss.getId());
                }
            }
            // 第 36t：轰然砸地引发纯地面全屏冲击波，随后进入 2 秒（36..76t）单膝跪地散热斩杀窗口！
            if (t == 36) {
                boss.setNoGravity(false);
                boss.setPos(impactGround);
                WenJingHazardEntity.spawnMeteorShockwave(sl, boss, impactGround, 18.0F, 14.0F);
                WenJingEntity.broadcastSound(sl, impactGround, WenJingSounds.METEOR_IMPACT.getId().getPath());
                boss.setActiveAction("overload_stun");
            }
            if (t > 36 && t % 10 == 0) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.OVERLOAD_SPARKS, boss.position().add(0, 1.3, 0), Vec3.ZERO, 0.9F, 0x00F0FF, 10, 0);
            }
        }

        @Override
        protected void onStop(WenJingEntity boss, boolean interrupted) {
            boss.setNoGravity(false);
            if (boss.getPhase() >= 3 && boss.isAlive()) {
                boss.setConstructState(WenJingEntity.CONSTRUCT_ACTIVE);
            }
        }
    }
}

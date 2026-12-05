package com.plumejade.lensouls.jicanggui.action;

import com.plumejade.lensouls.jicanggui.combat.BossAction;
import com.plumejade.lensouls.jicanggui.combat.BossActionManager;
import com.plumejade.lensouls.jicanggui.combat.GrabController;
import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.entity.DelayedHazardEntity;
import com.plumejade.lensouls.jicanggui.entity.FireProjectileEntity;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 阶段一（100% ~ 50% HP）：绿刀 × 火手 —— 疾风巨剑·烈焰诡术。
 * 包含 11 个完整时间轴招式：高频瞬身、剑术连段（含双派生）、瞬身绕背居合、剑脊格挡反击、
 * 火手弹幕、三模式绯红几何判定阵、以及三大招牌投技（瞬身掐脖喷火 / 掐脖踢飞追斩 / 断首处决）。
 */
public final class Phase1Actions {

    private static final int EMERALD_COLOR = 0xFF54FF9A;
    private static final int FLAME_COLOR = 0xFFFF5A10;
    private static final int CRIMSON_WARN = 0xFFFF1E38;

    private Phase1Actions() {
    }

    public static void registerAll(BossActionManager mgr) {
        mgr.register("p1_blink_step", BlinkStepAction::new);
        mgr.register("p1_heavy_cleave", HeavyCleaveAction::new);
        mgr.register("p1_drag_upcut", DragUpcutAction::new);
        mgr.register("p1_delayed_slam", DelayedSlamAction::new);
        mgr.register("p1_gale_combo", GaleComboAction::new);
        mgr.register("p1_blink_backslash", BlinkBackslashAction::new);
        mgr.register("p1_guard_counter", GuardCounterAction::new);
        mgr.register("p1_fire_barrage", FireBarrageAction::new);
        mgr.register("p1_crimson_judgement", CrimsonJudgementAction::new);
        mgr.register("p1_grab_igni", GrabIgniAction::new);
        mgr.register("p1_grab_kick", GrabKickAction::new);
        mgr.register("p1_grab_behead", GrabBeheadAction::new);
    }

    // ------------------------------------------------------------------
    //  1. 折线瞬身（高机动穿插，连段起手发动机）
    // ------------------------------------------------------------------
    private static final class BlinkStepAction extends BossAction {
        BlinkStepAction() {
            super("p1_blink_step", "dash_blink_p1", 14, 24, 3.0D, 24.0D, 22, 1);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 35.0F);
            if (t == 3 && target != null) {
                Vec3 start = boss.position();
                double angle = boss.getRandom().nextBoolean() ? 65.0D : -65.0D;
                double dist = 3.2D + boss.getRandom().nextDouble() * 1.4D;
                Vec3 dest = boss.findSafeBlinkPos(target, dist, angle);
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.15F, 1.05F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, start.add(0, 1.3D, 0), boss.yBodyRot, 0.0F, 1.3F, EMERALD_COLOR, 14);
                // 沿路径留 3 个真实骨骼残影
                for (int i = 0; i < 3; i++) {
                    Vec3 p = start.lerp(dest, i / 3.0D);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, p, boss.yBodyRot, 0.0F, 1.0F,
                            i % 2 == 0 ? EMERALD_COLOR : FLAME_COLOR, 11);
                }
                boss.teleportTo(dest.x, dest.y, dest.z);
                faceTarget(boss, target, 180.0F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, dest.add(0, 1.3D, 0), boss.yBodyRot, 0.0F, 1.3F, FLAME_COLOR, 14);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 11 && target != null && boss.distanceTo(target) <= 6.5D) {
                int r = boss.getRandom().nextInt(100);
                if (r < 42) return "p1_gale_combo";
                if (r < 72) return "p1_heavy_cleave";
                return "p1_grab_igni";
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  2. 肩扛重劈（含双派生：近距拖地回撩 / 中距慢刀延迟砸地）
    // ------------------------------------------------------------------
    private static final class HeavyCleaveAction extends BossAction {
        HeavyCleaveAction() {
            super("p1_heavy_cleave", "p1_heavy_cleave", 32, 30, 0.0D, 6.2D, 24, 1);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 11) faceTarget(boss, target, 24.0F);
            if (t == 11) {
                dashForward(boss, 0.95D, 0.14D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.25F, 0.95F);
            }
            if (t == 14) {
                Vec3 impact = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(2.8D));
                HitboxHelper.hitOBB(boss, 2.6D, 1.45D, 3.0D, 2.5D,
                        13.0F, 0.75D, 0.25D, HitboxHelper.ElementTag.NONE, true);
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.15F, 1.05F);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.6D, 0), boss.yBodyRot, -70.0F, 1.65F, EMERALD_COLOR, 12);
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, impact, boss.yBodyRot, 0.0F, 3.8F, EMERALD_COLOR, 14);
                boss.broadcastVfx(VfxKind.DEBRIS_CONE, impact, boss.yBodyRot, 0.0F, 1.25F, 0, 20);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, impact, 0.0F, 0.0F, 0.55F, 0, 8);
            }
            if (t == 19) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 22 && target != null) {
                double d = boss.distanceTo(target);
                int roll = boss.getRandom().nextInt(100);
                if (d <= 5.0D && roll < 52) return "p1_drag_upcut";
                if (d <= 7.5D && roll < 82) return "p1_delayed_slam";
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  3. 派生 A：拖地回撩（挑空快招）
    // ------------------------------------------------------------------
    private static final class DragUpcutAction extends BossAction {
        DragUpcutAction() {
            super("p1_drag_upcut", "p1_drag_upcut", 26, 25, 0.0D, 5.0D, 0, 1); // 仅派生触发
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 8) faceTarget(boss, target, 28.0F);
            if (t == 7) {
                dashForward(boss, 0.85D, 0.08D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.2F, 1.15F);
            }
            if (t == 10) {
                HitboxHelper.hitSector(boss, 4.8D, 75.0D, -0.5D, 3.6D,
                        11.0F, 0.55D, 0.68D, HitboxHelper.ElementTag.NONE, false);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.4D, 0), boss.yBodyRot, 55.0F, 1.6F, EMERALD_COLOR, 12);
                boss.broadcastVfx(VfxKind.DEBRIS_CONE, boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(2.0D)),
                        boss.yBodyRot, 0.0F, 0.9F, 0, 16);
            }
            if (t == 15) boss.setSwordTrailActive(false);
        }
    }

    // ------------------------------------------------------------------
    //  4. 派生 B：慢刀延迟砸地（抓提前翻滚）
    // ------------------------------------------------------------------
    private static final class DelayedSlamAction extends BossAction {
        DelayedSlamAction() {
            super("p1_delayed_slam", "p1_delayed_slam", 42, 40, 0.0D, 7.0D, 10, 1);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 23) faceTarget(boss, target, 18.0F);
            if (t == 10) {
                Vec3 land = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(3.0D));
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, land, boss.yBodyRot, 4.6F, 1.0F, 16, CRIMSON_WARN);
                boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 0.85F, 1.15F);
            }
            if (t == 23) {
                dashForward(boss, 1.05D, 0.12D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.35F, 0.82F);
            }
            if (t == 26) {
                Vec3 impact = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(2.6D));
                HitboxHelper.hitRing(boss, impact, 0.0D, 4.8D, 3.0D,
                        16.0F, 1.05D, 0.48D, HitboxHelper.ElementTag.NONE, true);
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.4F, 0.88F);
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, impact, boss.yBodyRot, 0.0F, 5.2F, EMERALD_COLOR, 16);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, impact, 0.0F, 0.0F, 1.7F, 0, 24);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, impact, 0.0F, 0.0F, 0.9F, 0, 12);
            }
            if (t == 31) boss.setSwordTrailActive(false);
        }
    }

    // ------------------------------------------------------------------
    //  5. 疾风三连斩（大横扫 → 反向斜斩 → 破空突刺）
    // ------------------------------------------------------------------
    private static final class GaleComboAction extends BossAction {
        GaleComboAction() {
            super("p1_gale_combo", "p1_gale_combo", 46, 36, 0.0D, 7.5D, 26, 1);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 8 || (t >= 15 && t < 20) || (t >= 27 && t < 32)) {
                faceTarget(boss, target, 26.0F);
            }
            // Hit 1：右向左 240° 大范围横扫
            if (t == 8) {
                dashForward(boss, 0.90D, 0.04D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.25F, 1.05F);
            }
            if (t == 11) {
                HitboxHelper.hitSector(boss, 5.2D, 120.0D, -0.5D, 2.8D,
                        10.5F, 0.55D, 0.15D, HitboxHelper.ElementTag.NONE, false);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.55D, 0), boss.yBodyRot, 6.0F, 1.85F, EMERALD_COLOR, 12);
            }
            // Hit 2：垫步反手斜斩
            if (t == 20) {
                dashForward(boss, 0.95D, 0.08D);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.25F, 1.12F);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 10);
            }
            if (t == 23) {
                HitboxHelper.hitSector(boss, 5.4D, 125.0D, -0.5D, 3.0D,
                        11.5F, 0.65D, 0.22D, HitboxHelper.ElementTag.NONE, false);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.65D, 0), boss.yBodyRot, -18.0F, 1.95F, EMERALD_COLOR, 12);
            }
            // Hit 3：全力突进巨剑刺击
            if (t == 32) {
                dashForward(boss, 1.55D, 0.06D);
                boss.playBossSound(JicangguiSounds.THRUST.get(), 1.35F, 1.0F);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, FLAME_COLOR, 10);
            }
            if (t == 35) {
                HitboxHelper.hitOBB(boss, 3.2D, 1.15D, 2.4D, 3.4D,
                        14.0F, 1.15D, 0.32D, HitboxHelper.ElementTag.NONE, true);
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(4.0D)),
                        boss.yBodyRot, 0.0F, 2.8F, EMERALD_COLOR, 12);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.6F, 0, 8);
            }
            if (t == 39) boss.setSwordTrailActive(false);
        }
    }

    // ------------------------------------------------------------------
    //  6. 瞬身绕背居合斩（消失留残影 → 背后长条预警 → 260° 极速拔刀斩）
    // ------------------------------------------------------------------
    private static final class BlinkBackslashAction extends BossAction {
        BlinkBackslashAction() {
            super("p1_blink_backslash", "p1_blink_backslash", 36, 55, 4.0D, 18.0D, 20, 1);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 6) faceTarget(boss, target, 30.0F);
            if (t == 7 && target != null) {
                Vec3 start = boss.position();
                // 瞬身到玩家背后 3.0 格
                Vec3 behind = boss.findSafeBlinkPos(target, 3.0D, 180.0D);
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.25F, 1.1F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, start.add(0, 1.3D, 0), boss.yBodyRot, 0.0F, 1.4F, EMERALD_COLOR, 14);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, start, boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 12);
                boss.teleportTo(behind.x, behind.y, behind.z);
                faceTarget(boss, target, 180.0F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, behind.add(0, 1.3D, 0), boss.yBodyRot, 0.0F, 1.4F, EMERALD_COLOR, 14);
                // 背后地面预警红毯
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.RECT_LANE, behind, boss.yBodyRot, 6.2F, 3.4F, 11, CRIMSON_WARN);
            }
            if (t >= 8 && t < 16) faceTarget(boss, target, 24.0F);
            if (t == 16) {
                dashForward(boss, 1.35D, 0.06D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.35F, 1.22F);
            }
            if (t == 19) {
                HitboxHelper.hitSector(boss, 5.8D, 130.0D, -0.5D, 3.0D,
                        14.5F, 0.95D, 0.32D, HitboxHelper.ElementTag.NONE, true);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.55D, 0), boss.yBodyRot, 0.0F, 2.25F, EMERALD_COLOR, 14);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.65F, 0, 8);
            }
            if (t == 24) boss.setSwordTrailActive(false);
        }
    }

    // ------------------------------------------------------------------
    //  7. 剑脊格挡反击（减伤 85%，挨打立刻弹刀闪光 + 瞬发突刺反击）
    // ------------------------------------------------------------------
    private static final class GuardCounterAction extends BossAction {
        private boolean countered;

        GuardCounterAction() {
            super("p1_guard_counter", "p1_guard_counter", 34, 65, 0.0D, 4.8D, 14, 1);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            countered = false;
            boss.playBossSound(JicangguiSounds.PARRY_STANCE.get(), 1.15F, 1.0F);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 26.0F);
            if (t >= 3 && t <= 18 && !countered) {
                boss.setGuardReduction(0.85F);
                if (boss.consumeHurtForCounter()) {
                    countered = true;
                    boss.setGuardReduction(0.0F);
                    boss.playBossSound(JicangguiSounds.PARRY_SUCCESS.get(), 1.4F, 1.05F);
                    boss.playBossSound(JicangguiSounds.THRUST.get(), 1.3F, 1.15F);
                    Vec3 sparkPos = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(1.1D)).add(0, 1.8D, 0);
                    boss.broadcastVfx(VfxKind.PARRY_SPARK, sparkPos, boss.yBodyRot, 0.0F, 1.8F, 0xFFFFF8B8, 12);
                    boss.setSwordTrailActive(true);
                    dashForward(boss, 1.45D, 0.08D);
                    HitboxHelper.hitOBB(boss, 3.0D, 1.35D, 2.8D, 3.4D,
                            15.5F, 1.25D, 0.35D, HitboxHelper.ElementTag.NONE, true);
                    boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.75F, 0, 9);
                    tick = 24; // 跳过余下格挡，直接进入收招
                }
            } else {
                boss.setGuardReduction(0.0F);
            }
            if (t == 21 && !countered) {
                boss.setSwordTrailActive(true);
                dashForward(boss, 1.05D, 0.05D);
                boss.playBossSound(JicangguiSounds.THRUST.get(), 1.2F, 1.0F);
                HitboxHelper.hitOBB(boss, 2.8D, 1.1D, 2.5D, 3.0D,
                        10.0F, 0.75D, 0.2D, HitboxHelper.ElementTag.NONE, false);
            }
            if (t == 27) boss.setSwordTrailActive(false);
        }
    }

    // ------------------------------------------------------------------
    //  8. 火手连珠弹幕·弧羽三变（横扫展翼弧 → 腾空钳形俯冲 → 蓄力五瓣精准高抛陨炎阵）
    // ------------------------------------------------------------------
    private static final class FireBarrageAction extends BossAction {
        private Vec3 wave1AimSpot;
        private Vec3 wave2AimSpot;

        FireBarrageAction() {
            super("p1_fire_barrage", "p1_fire_barrage", 34, 60, 5.5D, 26.0D, 20, 1);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            wave1AimSpot = null;
            wave2AimSpot = null;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 24.0F);
            if (target == null) return;

            Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
            Vec3 right = HitboxHelper.horizontalRight(fwd);

            // 第一段（T=5..9）：贴合右手自右向左横扫动作，逐颗甩出 5 颗展翼收束火弹
            if (t >= 5 && t <= 9) {
                int idx = t - 5;
                if (idx == 0) {
                    wave1AimSpot = target.position().add(0.0D, 1.05D, 0.0D);
                    boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.08F, 1.04F);
                }
                if (idx % 2 == 0) {
                    boss.playBossSound(JicangguiSounds.THROW_DART.get(), 0.90F, 0.92F + idx * 0.04F);
                }
                Vec3 aimSpot = wave1AimSpot != null ? wave1AimSpot : target.position().add(0.0D, 1.05D, 0.0D);
                double u = idx / 4.0D;             // 0 -> 1（右 -> 左）
                double sweep = 1.0D - 2.0D * u;    // +1(右) -> -1(左)

                // 出生点沿右手横扫的 3D 半圆弧推进
                Vec3 p0 = boss.position()
                        .add(fwd.scale(0.95D + 0.35D * Math.sin(u * Math.PI)))
                        .add(right.scale(sweep * 0.92D + 0.22D))
                        .add(0.0D, 1.92D + 0.16D * Math.sin(u * Math.PI), 0.0D);
                if (idx == 0 || idx == 3) {
                    boss.broadcastVfx(VfxKind.PHASE_TRANS_IGNITE, p0, boss.yBodyRot, 0.0F, 0.72F, FLAME_COLOR, 9);
                }

                Vec3 aimFwd = horizontalToward(boss.position(), aimSpot, fwd);
                Vec3 aimRight = HitboxHelper.horizontalRight(aimFwd);
                double dist = Mth.clamp(p0.distanceTo(aimSpot), 5.5D, 26.0D);

                // 目标散开留足走位间隙，中间控制点向外大弧展翼再柔和收拢
                double targetLat = sweep * (1.55D + dist * 0.14D);
                Vec3 p2 = aimSpot.add(aimRight.scale(targetLat)).add(0.0D, Math.abs(sweep) * 0.18D, 0.0D);
                Vec3 mid = p0.lerp(p2, 0.48D);
                double bowLat = sweep * (2.60D + dist * 0.24D);
                double bowUp = 0.85D + (1.0D - Math.abs(sweep)) * 0.45D;
                Vec3 p1 = mid.add(aimRight.scale(bowLat)).add(0.0D, bowUp, 0.0D);

                // 飞行时长提快约 25%（10 格约 1.05s），兼具节奏张力与充足闪避空间
                int arcTicks = Mth.clamp((int) Math.round(11.0D + dist * 1.00D), 16, 32);
                boss.level().addFreshEntity(FireProjectileEntity.createCurved(
                        boss.level(), boss, p0, p1, p2, arcTicks, 0.26F, 0.016F, 7.0F, 1.45F));
            }

            // 第二段（T=13 & T=15）：贴合腾空高举下劈，分两批打出高位钳形交叉俯冲弧（共 4 颗）
            if (t == 13 || t == 15) {
                boolean outer = (t == 13);
                if (outer) {
                    wave2AimSpot = target.position().add(0.0D, 1.00D, 0.0D);
                    boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.15F, 1.16F);
                    Vec3 highHand = boss.position().add(fwd.scale(0.75D)).add(right.scale(0.22D)).add(0.0D, 2.88D, 0.0D);
                    boss.broadcastVfx(VfxKind.PHASE_TRANS_IGNITE, highHand, boss.yBodyRot, 0.0F, 0.90F, FLAME_COLOR, 10);
                }
                boss.playBossSound(JicangguiSounds.THROW_DART.get(), 0.96F, outer ? 1.05F : 1.14F);

                Vec3 aimSpot = wave2AimSpot != null ? wave2AimSpot : target.position().add(0.0D, 1.00D, 0.0D);
                Vec3 aimFwd = horizontalToward(boss.position(), aimSpot, fwd);
                Vec3 aimRight = HitboxHelper.horizontalRight(aimFwd);

                for (double side : new double[]{-1.0D, 1.0D}) {
                    Vec3 p0 = boss.position()
                            .add(fwd.scale(outer ? 0.75D : 1.05D))
                            .add(right.scale(side * (outer ? 0.68D : 0.44D) + 0.16D))
                            .add(0.0D, outer ? 2.88D : 2.52D, 0.0D);
                    double dist = Mth.clamp(p0.distanceTo(aimSpot), 5.5D, 26.0D);

                    // 外翼凌空划大弧交叉掠过目标双侧（X 钳形），内翼稍低护翼下压，留出明确安全通道
                    double targetLat = outer
                            ? -side * (1.25D + dist * 0.06D)
                            : side * (1.15D + dist * 0.04D);
                    Vec3 p2 = aimSpot.add(aimRight.scale(targetLat));
                    Vec3 mid = p0.lerp(p2, 0.44D);
                    double bowLat = side * ((outer ? 3.40D : 2.30D) + dist * 0.20D);
                    double bowUp = (outer ? 2.65D : 2.15D) + Math.min(1.6D, dist * 0.08D);
                    Vec3 p1 = mid.add(aimRight.scale(bowLat)).add(0.0D, bowUp, 0.0D);

                    int arcTicks = Mth.clamp((int) Math.round((outer ? 14.5D : 13.0D) + dist * 1.04D), 19, 35);
                    boss.level().addFreshEntity(FireProjectileEntity.createCurved(
                            boss.level(), boss, p0, p1, p2, arcTicks, 0.30F, 0.022F, 8.0F, 1.55F));
                }
            }

            // 第三段蓄力（T=19）：大扭腰拉弓聚火，右手星芒预警
            if (t == 19) {
                Vec3 chargePos = boss.position().add(right.scale(0.88D)).add(0.0D, 1.98D, 0.0D);
                boss.broadcastVfx(VfxKind.PARRY_SPARK, chargePos, boss.yBodyRot, 0.0F, 1.45F, 0xFFFFB84D, 10);
                boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 0.78F, 1.24F);
            }

            // 第三段重投（T=22）：精准反解抛物线五瓣陨炎阵（中心 1 + 四角梅花 4，落点同步 GLSL 预警圈）
            if (t == 22) {
                boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.22F, 0.88F);
                boss.playBossSound(JicangguiSounds.THROW_DART.get(), 1.12F, 0.82F);

                // 轻度预判玩家走位（上限 2.2 格，避免冲刺跳跃导致全阵跑偏）
                Vec3 tv = target.getDeltaMovement();
                Vec3 lead = new Vec3(tv.x * 5.0D, 0.0D, tv.z * 5.0D);
                double leadLen = lead.horizontalDistance();
                if (leadLen > 2.2D) {
                    lead = lead.scale(2.2D / leadLen);
                }
                Vec3 centerRaw = target.position().add(lead);
                Vec3 aimFwd = horizontalToward(boss.position(), centerRaw, fwd);
                Vec3 aimRight = HitboxHelper.horizontalRight(aimFwd);

                // 五瓣梅花阵：中心 1 颗 + 四斜角（±42°, ±138°）4 颗，半径 4.8 格，四向留有清晰闪避走廊
                double petalR = 4.8D;
                double[][] offsets = {
                        {0.0D, 0.0D},
                        {Math.cos(Math.toRadians(42.0D)) * petalR,  Math.sin(Math.toRadians(42.0D)) * petalR},
                        {Math.cos(Math.toRadians(42.0D)) * petalR, -Math.sin(Math.toRadians(42.0D)) * petalR},
                        {-Math.cos(Math.toRadians(42.0D)) * petalR,  Math.sin(Math.toRadians(42.0D)) * petalR},
                        {-Math.cos(Math.toRadians(42.0D)) * petalR, -Math.sin(Math.toRadians(42.0D)) * petalR}
                };
                int[] staggers = {0, 2, 2, 5, 5};
                double[] launchSlots = {0.0D, 1.0D, -1.0D, 0.55D, -0.55D};
                float gravity = 0.050F; // 配合 +25% 飞行速度按比例提高重力，保持同等饱满的高抛穹顶弧高
                float mortarRadius = 2.25F;

                for (int i = 0; i < 5; i++) {
                    double offF = offsets[i][0];
                    double offR = offsets[i][1];
                    double lx = centerRaw.x + aimFwd.x * offF + aimRight.x * offR;
                    double lz = centerRaw.z + aimFwd.z * offF + aimRight.z * offR;
                    double ly = boss.findSurfaceY(lx, target.getY(), lz);
                    Vec3 land = new Vec3(lx, ly, lz);

                    Vec3 origin = boss.position()
                            .add(fwd.scale(1.05D))
                            .add(right.scale(0.32D + launchSlots[i] * 0.28D))
                            .add(0.0D, 2.38D + (i == 0 ? 0.22D : 0.0D), 0.0D);

                    double horizDist = Math.hypot(land.x - origin.x, land.z - origin.z);
                    int flightTicks = Mth.clamp((int) Math.round(22.0D + horizDist * 0.72D), 24, 38) + staggers[i];

                    int zoneId = boss.broadcastTrackedTelegraph(
                            TelegraphZonePayload.Shape.CIRCLE, land, 0.0F, mortarRadius, 1.0F, flightTicks, FLAME_COLOR);
                    FireProjectileEntity mortar = FireProjectileEntity.createBallisticMortar(
                            boss.level(), boss, origin, land, flightTicks, gravity,
                            9.5F, mortarRadius, 2.05F, 55, 3.5F)
                            .bindTelegraphZone(boss, zoneId);
                    boss.level().addFreshEntity(mortar);
                }
            }
        }

        private static Vec3 horizontalToward(Vec3 from, Vec3 to, Vec3 fallback) {
            double dx = to.x - from.x;
            double dz = to.z - from.z;
            double len = Math.hypot(dx, dz);
            if (len < 1.0E-4D) return fallback;
            return new Vec3(dx / len, 0.0D, dz / len);
        }
    }

    // ------------------------------------------------------------------
    //  9. 绯红判定阵·烈焰裁决（3 种几何红色预警区逼玩家高强度走位！）
    // ------------------------------------------------------------------
    private static final class CrimsonJudgementAction extends BossAction {
        private int pattern; // 0 = 连环爆破圈, 1 = 交叉烈焰十字道, 2 = 环形内外封锁阵

        CrimsonJudgementAction() {
            super("p1_crimson_judgement", "p1_crimson_judgement", 54, 90, 3.0D, 24.0D, 22, 1);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            pattern = boss.getRandom().nextInt(3);
            boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 1.35F, 1.0F);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 18.0F);
            if (target == null) return;

            if (pattern == 0) {
                // 模式 A：玩家走位路径连续铺设 4 个圆形红色法阵爆破圈
                if (t == 8 || t == 14 || t == 20 || t == 26) {
                    Vec3 lead = target.position().add(target.getDeltaMovement().scale(8.0D));
                    double ox = (boss.getRandom().nextDouble() - 0.5D) * 2.2D;
                    double oz = (boss.getRandom().nextDouble() - 0.5D) * 2.2D;
                    double y = boss.findSurfaceY(lead.x + ox, target.getY(), lead.z + oz);
                    Vec3 spot = new Vec3(lead.x + ox, y, lead.z + oz);
                    boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, spot, 0.0F, 3.1F, 1.2F, 22, CRIMSON_WARN);
                    boss.level().addFreshEntity(DelayedHazardEntity.createFlamePillar(boss.level(), boss, spot, 22, 3.1F, 13.5F));
                }
            } else if (pattern == 1) {
                // 模式 B：玩家脚下生成巨大交叉“×”与“+”双重烈焰火道
                if (t == 10) {
                    Vec3 center = new Vec3(target.getX(), boss.findSurfaceY(target.getX(), target.getY(), target.getZ()), target.getZ());
                    float yaw = boss.yBodyRot + 45.0F;
                    boss.broadcastTelegraph(TelegraphZonePayload.Shape.CROSS, center, yaw, 9.5F, 2.6F, 26, CRIMSON_WARN);
                    boss.level().addFreshEntity(DelayedHazardEntity.createCrossFire(boss.level(), boss, center, yaw, 26, 9.5F, 2.6F, 14.5F));
                }
                if (t == 22) {
                    Vec3 center = new Vec3(target.getX(), boss.findSurfaceY(target.getX(), target.getY(), target.getZ()), target.getZ());
                    boss.broadcastTelegraph(TelegraphZonePayload.Shape.CROSS, center, boss.yBodyRot, 9.5F, 2.6F, 24, FLAME_COLOR);
                    boss.level().addFreshEntity(DelayedHazardEntity.createCrossFire(boss.level(), boss, center, boss.yBodyRot, 24, 9.5F, 2.6F, 14.5F));
                }
            } else {
                // 模式 C：以 Boss 为中心的外圈红环（逼玩家钻入近身安全区）+ 随后补发圆心爆破
                if (t == 10) {
                    boss.broadcastTelegraph(TelegraphZonePayload.Shape.RING, boss.position(), 0.0F, 10.5F, 4.2F, 26, CRIMSON_WARN);
                }
                if (t == 36) {
                    HitboxHelper.hitRing(boss, boss.position(), 4.2D, 10.5D, 4.5D,
                            15.0F, 0.8D, 0.45D, HitboxHelper.ElementTag.FIRE, true);
                    for (int i = 0; i < 8; i++) {
                        double ang = Math.PI * 2.0D * i / 8.0D;
                        Vec3 p = boss.position().add(Math.cos(ang) * 7.2D, 0, Math.sin(ang) * 7.2D);
                        boss.broadcastVfx(VfxKind.FLAME_PILLAR, p, 0.0F, 0.0F, 1.65F, FLAME_COLOR, 22);
                    }
                    boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.85F, 0, 12);
                    boss.playBossSound(JicangguiSounds.FLAME_JET.get(), 1.35F, 0.95F);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  10. 投技①：《瞬身掐脖喷火 / 赤炎焚面》
    // ------------------------------------------------------------------
    private static final class GrabIgniAction extends BossAction {
        private boolean grabbed;
        private Vec3 throwLandSpot;

        GrabIgniAction() {
            super("p1_grab_igni", "p1_grab_igni", 58, 125, 2.5D, 13.0D, 16, 1);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            grabbed = false;
            throwLandSpot = null;
            boss.playBossSound(JicangguiSounds.GRAB_WARN.get(), 1.4F, 1.0F);
            Vec3 warn = boss.position().add(0, 2.0D, 0);
            boss.broadcastVfx(VfxKind.GRAB_WARN_SPARK, warn, boss.yBodyRot, 0.0F, 2.1F, CRIMSON_WARN, 14);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 11) faceTarget(boss, target, 32.0F);

            // T=11：瞬身贴脸擒拿冲刺
            if (t == 11 && target != null) {
                Vec3 start = boss.position();
                if (boss.distanceTo(target) > 4.2D) {
                    Vec3 close = boss.findSafeBlinkPos(target, 2.3D, 0.0D);
                    boss.playBossSound(JicangguiSounds.DASH.get(), 1.25F, 1.1F);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, start, boss.yBodyRot, 0.0F, 1.0F, FLAME_COLOR, 12);
                    boss.teleportTo(close.x, close.y, close.z);
                    faceTarget(boss, target, 180.0F);
                }
                dashForward(boss, 1.35D, 0.05D);
            }

            // T=12..17：抓投判定窗口
            if (!grabbed && t >= 12 && t <= 17) {
                LivingEntity victim = HitboxHelper.findGrabTarget(boss, 1.9D, 1.35D, 1.75D, 2.6D);
                if (victim != null && boss.getGrabController().startGrab(victim, GrabController.GrabPose.IGNI_BURN, 36)) {
                    grabbed = true;
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.playBossSound(JicangguiSounds.GRAB_HIT.get(), 1.35F, 1.0F);
                    boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.55F, 0, 8);
                }
            }

            // 扑空提前结束
            if (t == 19 && !grabbed) {
                boss.playBossSound(JicangguiSounds.GRAB_MISS.get(), 1.1F, 1.0F);
                finishEarly();
                return;
            }

            if (grabbed) {
                boss.setDeltaMovement(0.0D, boss.getDeltaMovement().y, 0.0D);
                // T=20..44：贴脸高频九头蛇喷火！
                if (t == 20) {
                    boss.playBossSound(JicangguiSounds.FLAME_JET.get(), 1.45F, 1.0F);
                }
                if (t >= 20 && t <= 44) {
                    Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                    Vec3 right = HitboxHelper.horizontalRight(fwd);
                    // 从 Boss 火焰右手掌心（对齐掐脖位置）直接贯穿玩家胸面部喷射，并包裹全身火涡
                    Vec3 jetOrigin = boss.position().add(fwd.scale(0.68D)).add(right.scale(0.16D)).add(0.0D, 2.36D, 0.0D);
                    LivingEntity v = boss.getGrabController().getGrabbedTarget();
                    float jetYaw = boss.yBodyRot;
                    float jetPitch = -4.0F;
                    if (v != null) {
                        Vec3 aim = v.position().add(0.0D, v.getBbHeight() * 0.65D, 0.0D).subtract(jetOrigin);
                        double horiz = Math.hypot(aim.x, aim.z);
                        if (horiz > 0.05D) {
                            jetYaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90.0D);
                            jetPitch = (float) (-Math.toDegrees(Math.atan2(aim.y, horiz)));
                        }
                    }
                    if (t % 2 == 0) {
                        boss.broadcastVfx(VfxKind.IGNI_FLAME_JET, jetOrigin, jetYaw, jetPitch, 1.25F, FLAME_COLOR, 10);
                    }
                    if (t % 5 == 0 && v != null) {
                        HitboxHelper.applyHit(boss, v, 3.2F, 0.0D, 0.0D, HitboxHelper.ElementTag.FIRE, true);
                        boss.broadcastVfx(VfxKind.FIRE_MORTAR_BURST, v.position().add(0.0D, v.getBbHeight() * 0.55D, 0.0D),
                                boss.yBodyRot, 0.0F, 1.15F, FLAME_COLOR, 10);
                        boss.broadcastVfx(VfxKind.CAMERA_SHAKE, jetOrigin, 0.0F, 0.0F, 0.48F, 0, 6);
                    }
                }
                // T=46：狠狠甩飞并在落点预判追击延迟火柱！
                if (t == 46) {
                    LivingEntity v = boss.getGrabController().getGrabbedTarget();
                    boss.getGrabController().releaseGrab();
                    if (v != null) {
                        Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                        HitboxHelper.applyHit(boss, v, 6.0F, 1.65D, 0.45D, HitboxHelper.ElementTag.FIRE, true);
                        Vec3 land = boss.position().add(fwd.scale(7.2D));
                        throwLandSpot = new Vec3(land.x, boss.findSurfaceY(land.x, boss.getY(), land.z), land.z);
                        boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, throwLandSpot, 0.0F, 3.4F, 1.2F, 16, CRIMSON_WARN);
                        boss.level().addFreshEntity(DelayedHazardEntity.createFlamePillar(boss.level(), boss, throwLandSpot, 16, 3.4F, 11.0F));
                        boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.3F, 0.85F);
                        boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.8F, 0, 10);
                    }
                }
            }
        }

        @Override
        protected void onStop(JicangguiEntity boss, boolean interrupted) {
            if (interrupted) boss.getGrabController().releaseGrab();
        }
    }

    // ------------------------------------------------------------------
    //  11. 投技②：《掐脖重踢追斩》
    // ------------------------------------------------------------------
    private static final class GrabKickAction extends BossAction {
        private boolean grabbed;
        @Nullable
        private UUID kickedVictimUuid;
        @Nullable
        private Vec3 prevChasePos;
        private Vec3 measuredChaseVel = Vec3.ZERO;

        GrabKickAction() {
            super("p1_grab_kick", "p1_grab_kick", 48, 110, 0.0D, 6.5D, 15, 1);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            grabbed = false;
            kickedVictimUuid = null;
            prevChasePos = null;
            measuredChaseVel = Vec3.ZERO;
            boss.playBossSound(JicangguiSounds.GRAB_WARN.get(), 1.35F, 1.08F);
            boss.broadcastVfx(VfxKind.GRAB_WARN_SPARK, boss.position().add(0, 2.0D, 0), boss.yBodyRot, 0.0F, 1.9F, CRIMSON_WARN, 12);
        }

        @Nullable
        private LivingEntity resolveChaseTarget(JicangguiEntity boss, @Nullable LivingEntity fallback) {
            if (kickedVictimUuid != null && boss.level() instanceof ServerLevel sl) {
                Entity e = sl.getEntity(kickedVictimUuid);
                if (e instanceof LivingEntity le && le.isAlive()) {
                    return le;
                }
            }
            return fallback;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 11) faceTarget(boss, target, 30.0F);
            if (t == 11) dashForward(boss, 1.35D, 0.04D);

            if (!grabbed && t >= 12 && t <= 16) {
                LivingEntity victim = HitboxHelper.findGrabTarget(boss, 1.85D, 1.3D, 1.65D, 2.5D);
                if (victim != null && boss.getGrabController().startGrab(victim, GrabController.GrabPose.CHOKE_KICK, 14)) {
                    grabbed = true;
                    kickedVictimUuid = victim.getUUID();
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.playBossSound(JicangguiSounds.GRAB_HIT.get(), 1.3F, 1.08F);
                }
            }
            if (t == 18 && !grabbed) {
                boss.playBossSound(JicangguiSounds.GRAB_MISS.get(), 1.05F, 1.0F);
                finishEarly();
                return;
            }
            // T=22：暴力回旋重踢轰飞（约 5.5~6.5 格凌空飞退，保证强打击感与二段稳定追斩）
            if (grabbed && t == 22) {
                LivingEntity v = boss.getGrabController().getGrabbedTarget();
                boss.getGrabController().releaseGrab();
                if (v != null) {
                    kickedVictimUuid = v.getUUID();
                    prevChasePos = v.position();
                    measuredChaseVel = Vec3.ZERO;
                    HitboxHelper.applyHit(boss, v, 9.0F, 0.88D, 0.42D, HitboxHelper.ElementTag.NONE, true);
                    boss.playBossSound(JicangguiSounds.SLAM.get(), 1.35F, 1.2F);
                    boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, v.position().add(0.0D, 0.9D, 0.0D), boss.yBodyRot, 0.0F, 3.6F, 0xFFF5FAFF, 14);
                    boss.broadcastVfx(VfxKind.DEBRIS_CONE, boss.position(), boss.yBodyRot, 0.0F, 1.3F, 0, 18);
                    boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.85F, 0, 10);
                }
            }

            // T=23..33：用服务端真实位移差分测量 ServerPlayer 的实际速度（ServerPlayer.getDeltaMovement 在服务端恒为 0）
            LivingEntity chase = grabbed ? resolveChaseTarget(boss, target) : null;
            if (grabbed && t >= 23 && t <= 33 && chase != null) {
                Vec3 curPos = chase.position();
                if (prevChasePos != null) {
                    Vec3 raw = curPos.subtract(prevChasePos);
                    if (raw.horizontalDistanceSqr() < 9.0D) {
                        measuredChaseVel = measuredChaseVel.scale(0.35D).add(raw.scale(0.65D));
                    }
                }
                prevChasePos = curPos;
            }

            // T=25..33：全程强锁敌跃空追击 + T=31 凌空翠绿瞬步兜底贴身，彻底杜绝砍空气！
            if (grabbed && t >= 25 && t <= 33) {
                if (t == 25) {
                    boss.playBossSound(JicangguiSounds.LEAP.get(), 1.25F, 1.05F);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 11);
                    boss.broadcastVfx(VfxKind.DASH_BLINK, boss.position().add(0.0D, 1.2D, 0.0D), boss.yBodyRot, 0.0F, 1.25F, EMERALD_COLOR, 12);
                    boss.setSwordTrailActive(true);
                }
                if (chase != null) {
                    faceTarget(boss, chase, 180.0F);
                    int rem = Math.max(1, 34 - t);
                    Vec3 pred = chase.position().add(
                            measuredChaseVel.x * Math.min(4.0D, rem * 0.72D),
                            0.0D,
                            measuredChaseVel.z * Math.min(4.0D, rem * 0.72D));

                    // T=27：在预判落点铺设短促红圈预警
                    if (t == 27) {
                        double sy = boss.findSurfaceY(pred.x, chase.getY(), pred.z);
                        boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, new Vec3(pred.x, sy, pred.z),
                                0.0F, 4.4F, 1.0F, 7, CRIMSON_WARN);
                    }

                    // T=31（下劈启动前 3 tick）：若因地形/翻滚/后退导致距离仍大于 3.2 格，直接凌空瞬步贴脸接下劈！
                    double curHoriz = Math.hypot(chase.getX() - boss.getX(), chase.getZ() - boss.getZ());
                    if (t == 31 && curHoriz > 3.2D) {
                        Vec3 start = boss.position();
                        Vec3 close = boss.findSafeBlinkPos(chase, 1.85D, 0.0D);
                        boss.playBossSound(JicangguiSounds.DASH.get(), 1.2F, 1.15F);
                        boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, start, boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 10);
                        boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, start.lerp(close, 0.5D), boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 10);
                        boss.teleportTo(close.x, close.y + 0.25D, close.z);
                        faceTarget(boss, chase, 180.0F);
                        boss.broadcastVfx(VfxKind.DASH_BLINK, boss.position().add(0.0D, 1.0D, 0.0D), boss.yBodyRot, 0.0F, 1.2F, EMERALD_COLOR, 10);
                        boss.setDeltaMovement(0.0D, -0.25D, 0.0D);
                        boss.hasImpulse = true;
                    } else {
                        Vec3 toPred = pred.subtract(boss.position());
                        double horiz = Math.hypot(toPred.x, toPred.z);
                        double needTravel = Math.max(0.0D, horiz - 1.55D);
                        double vx = 0.0D;
                        double vz = 0.0D;
                        if (horiz > 0.12D && needTravel > 0.05D) {
                            // 补偿地面/空气阻力，确保稳定追进至 1.55 格完美劈砍距离
                            double dragComp = boss.onGround() ? 1.75D : 1.25D;
                            double spd = Mth.clamp((needTravel / rem) * dragComp, 0.18D, 2.05D);
                            vx = (toPred.x / horiz) * spd;
                            vz = (toPred.z / horiz) * spd;
                        }
                        double vy;
                        if (t == 25) {
                            vy = 0.38D;
                        } else if (t >= 30) {
                            vy = Mth.clamp((chase.getY() - boss.getY()) * 0.45D - 0.28D, -0.95D, 0.05D);
                        } else {
                            vy = boss.getDeltaMovement().y;
                        }
                        boss.setDeltaMovement(vx, vy, vz);
                        boss.hasImpulse = true;
                    }
                } else if (t == 25) {
                    dashForward(boss, 1.35D, 0.38D);
                }
            }
            if (grabbed && t == 34) {
                faceTarget(boss, chase, 180.0F);
                boss.setDeltaMovement(0.0D, Math.min(0.0D, boss.getDeltaMovement().y), 0.0D);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.35F, 0.9F);
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.3F, 0.95F);
                Vec3 impact = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(1.9D));
                double groundY = boss.findSurfaceY(impact.x, boss.getY(), impact.z);
                if (chase != null) {
                    double dChase = Math.hypot(chase.getX() - boss.getX(), chase.getZ() - boss.getZ());
                    if (dChase <= 4.5D) {
                        // 防止一段踢击或其他 DoT 残留无敌帧吞掉二段追斩伤害
                        if (chase.invulnerableTime > 0) chase.invulnerableTime = 0;
                        groundY = Math.min(groundY, chase.getY());
                    }
                }
                Vec3 vfxSpot = new Vec3(impact.x, groundY, impact.z);
                // 竖直窗口从 groundY-1.0 起向上覆盖 5.2 格，斜坡/微浮空目标也不会漏判
                HitboxHelper.hitRing(boss, vfxSpot.subtract(0.0D, 1.0D, 0.0D), 0.0D, 4.8D, 5.2D,
                        13.5F, 0.9D, 0.35D, HitboxHelper.ElementTag.NONE, true);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.6D, 0), boss.yBodyRot, -65.0F, 2.0F, EMERALD_COLOR, 14);
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, vfxSpot, boss.yBodyRot, 0.0F, 4.6F, EMERALD_COLOR, 14);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, vfxSpot, 0.0F, 0.0F, 1.5F, 0, 22);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, vfxSpot, 0.0F, 0.0F, 0.9F, 0, 10);
            }
            if (t == 39) boss.setSwordTrailActive(false);
        }

        @Override
        protected void onStop(JicangguiEntity boss, boolean interrupted) {
            if (interrupted) boss.getGrabController().releaseGrab();
        }
    }

    // ------------------------------------------------------------------
    //  12. 投技③：《断首处决 / 斩首投技》（全屏斩击暗角闪线 + 挣扎 QTE 减伤）
    // ------------------------------------------------------------------
    private static final class GrabBeheadAction extends BossAction {
        private boolean grabbed;

        GrabBeheadAction() {
            super("p1_grab_behead", "p1_grab_behead", 56, 140, 0.0D, 5.8D, 14, 1);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            grabbed = false;
            boss.playBossSound(JicangguiSounds.GRAB_WARN.get(), 1.45F, 0.9F);
            boss.broadcastVfx(VfxKind.GRAB_WARN_SPARK, boss.position().add(0, 2.1D, 0), boss.yBodyRot, 0.0F, 2.3F, CRIMSON_WARN, 16);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 11) faceTarget(boss, target, 28.0F);
            if (t == 11) dashForward(boss, 1.28D, 0.03D);

            if (!grabbed && t >= 12 && t <= 16) {
                LivingEntity victim = HitboxHelper.findGrabTarget(boss, 1.85D, 1.35D, 1.7D, 2.5D);
                if (victim != null && boss.getGrabController().startGrab(victim, GrabController.GrabPose.BEHEAD_EXECUTION, 30)) {
                    grabbed = true;
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.playBossSound(JicangguiSounds.GRAB_HIT.get(), 1.4F, 0.92F);
                }
            }
            if (t == 18 && !grabbed) {
                boss.playBossSound(JicangguiSounds.GRAB_MISS.get(), 1.05F, 0.95F);
                finishEarly();
                return;
            }
            if (grabbed) {
                boss.setDeltaMovement(0.0D, boss.getDeltaMovement().y, 0.0D);
                if (t == 28) {
                    // 高举巨剑十字反光预警
                    boss.broadcastVfx(VfxKind.PARRY_SPARK, boss.position().add(0, 3.6D, 0), boss.yBodyRot, 0.0F, 2.4F, 0xFFFFF5D0, 14);
                    boss.playBossSound(JicangguiSounds.PARRY_STANCE.get(), 1.25F, 1.25F);
                }
                if (t == 36) {
                    boss.setSwordTrailActive(true);
                    boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.5F, 0.78F);
                }
                // T=39：断首一斩！！全屏暗角斩线 + 重震屏 + 挣扎减伤结算
                if (t == 39) {
                    LivingEntity v = boss.getGrabController().getGrabbedTarget();
                    float mult = boss.getGrabController().getStruggleDamageMultiplier();
                    boss.getGrabController().releaseGrab();
                    if (v != null) {
                        HitboxHelper.applyHit(boss, v, 21.0F * mult, 1.35D, 0.25D, HitboxHelper.ElementTag.NONE, true);
                        boss.broadcastVfx(VfxKind.BEHEAD_SCREEN_CUT, v.position().add(0, 1.4D, 0), boss.yBodyRot, 0.0F, 1.0F, CRIMSON_WARN, 16);
                        boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.6D, 0), boss.yBodyRot, -28.0F, 2.5F, EMERALD_COLOR, 16);
                        boss.broadcastVfx(VfxKind.CAMERA_SHAKE, v.position(), 0.0F, 0.0F, 1.35F, 0, 16);
                    }
                }
                if (t == 45) boss.setSwordTrailActive(false);
            }
        }

        @Override
        protected void onStop(JicangguiEntity boss, boolean interrupted) {
            if (interrupted) boss.getGrabController().releaseGrab();
        }
    }
}

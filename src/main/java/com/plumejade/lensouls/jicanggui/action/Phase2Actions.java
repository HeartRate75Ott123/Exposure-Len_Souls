package com.plumejade.lensouls.jicanggui.action;

import com.plumejade.lensouls.jicanggui.combat.BossAction;
import com.plumejade.lensouls.jicanggui.combat.BossActionManager;
import com.plumejade.lensouls.jicanggui.combat.GrabController;
import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.entity.DelayedHazardEntity;
import com.plumejade.lensouls.jicanggui.entity.FireProjectileEntity;
import com.plumejade.lensouls.jicanggui.entity.IceSpikeEntity;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import com.plumejade.lensouls.mixin.ForcedFreezePenetrationMixin;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 阶段二（50% ~ 0% HP）：熔岩火刀（凌空放大至 2.2x ~ 3.5x）× 极光冰手（捶地破土冰刺 + 深度冰冻）。
 * 全面对标参考视频的超宽炽焰月牙巨弧、大范围纵劈红毯与冰火终极奥义！
 */
public final class Phase2Actions {

    private static final int MAGMA_COLOR = 0xFFFF5208;
    private static final int FROST_COLOR = 0xFF5CF4FF;
    private static final int CRIMSON_WARN = 0xFFFF1E38;

    private Phase2Actions() {
    }

    public static void registerAll(BossActionManager mgr) {
        mgr.register("p2_quick_step", P2QuickStepAction::new);
        mgr.register("p2_blink_rush", P2BlinkRushAction::new);
        mgr.register("p2_colossal_crescent", ColossalCrescentAction::new);
        mgr.register("p2_magma_cleave", MagmaCleaveLaneAction::new);
        mgr.register("p2_frost_slam", FrostSlamWaveAction::new);
        mgr.register("p2_ice_spike_hunt", IceSpikeHuntAction::new);
        mgr.register("p2_inferno_cyclone", InfernoCycloneAction::new);
        mgr.register("p2_grab_frost_pierce", GrabFrostPierceAction::new);
        mgr.register("p2_apocalypse", ApocalypseFrostfireAction::new);
    }

    // ------------------------------------------------------------------
    //  0. 二阶段物理小闪垫步（7t 专属冰火四向迅步：前窜拦截 / 左右侧滑绕盾 / 撤步诱空，落脚必接招）
    // ------------------------------------------------------------------
    private static final class P2QuickStepAction extends BossAction {
        private enum StepMode { STEP_IN, SIDE_GLIDE, STEP_BACK }

        private StepMode stepMode = StepMode.SIDE_GLIDE;
        private String resolvedAnim = "p2_step_fwd";
        private Vec3 glideDir = new Vec3(0.0D, 0.0D, 1.0D);
        private double speedMult = 1.0D;

        P2QuickStepAction() {
            super("p2_quick_step", "p2_step_fwd", 7, 6, 0.0D, 10.0D, 24, 2, ActionCategory.QUICKSTEP);
        }

        @Override
        public String getActiveAnimName() {
            return resolvedAnim;
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            if (ctx.dist() > 5.0D || (ctx.dist() > 3.5D && ctx.targetRadialSpeed() > 0.06D)) {
                return 46; // 消除中距死区 & 拦截后撤风筝，高频前窜切入巨刃斩程
            }
            int w = ctx.comboDepth() >= 2 ? 44 : (ctx.comboDepth() == 1 ? 32 : 24);
            if (ctx.targetBlocking()) w += 12;
            if (ctx.recentMeleeHits() >= 2) w += 10;
            if (ctx.absAngleDeg() > 60.0D) w += 10;
            if (Math.abs(ctx.targetLateralSpeed()) > 0.07D) w += 8;
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            faceTarget(boss, target, 180.0F);
            Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
            Vec3 right = HitboxHelper.horizontalRight(fwd);
            double d = target != null ? boss.distanceTo(target) : 4.5D;
            double radial = boss.getTargetRadialSpeed(target);
            double lat = boss.getTargetLateralSpeed(target);
            double side = Math.abs(lat) > 0.04D
                    ? (lat > 0.0D ? 1.0D : -1.0D)
                    : (boss.getRandom().nextBoolean() ? 1.0D : -1.0D);

            if (d > 5.0D || (d > 3.6D && radial > 0.08D)) {
                stepMode = StepMode.STEP_IN;
                speedMult = net.minecraft.util.Mth.clamp((d - 2.3D) / 2.5D, 1.08D, 1.52D);
                glideDir = pickClearDir(boss,
                        fwd.scale(0.92D).add(right.scale(side * 0.39D)).normalize(),
                        fwd.scale(0.92D).add(right.scale(-side * 0.39D)).normalize(),
                        fwd, 3.0D);
            } else if (d < 3.4D && (boss.getRecentMeleeHitsCount() >= 1 || boss.getRandom().nextInt(100) < 22)) {
                stepMode = StepMode.STEP_BACK;
                speedMult = 1.20D;
                glideDir = pickClearDir(boss,
                        fwd.scale(-0.88D).add(right.scale(side * 0.47D)).normalize(),
                        fwd.scale(-0.88D).add(right.scale(-side * 0.47D)).normalize(),
                        right.scale(side), 2.8D);
            } else {
                stepMode = StepMode.SIDE_GLIDE;
                speedMult = 1.60D;
                // 大幅冰火横向侧滑步（~77°），真实横移约 4.2~5.0 格
                Vec3 pDir = fwd.scale(0.22D).add(right.scale(side * 0.975D)).normalize();
                Vec3 aDir = fwd.scale(0.22D).add(right.scale(-side * 0.975D)).normalize();
                glideDir = pickClearDir(boss, pDir, aDir, pickClearDir(boss, pDir, aDir, fwd, 2.2D), 3.6D);
            }

            resolvedAnim = resolveStepAnim(glideDir, fwd, right, "p2");
            boss.playBossSound(JicangguiSounds.DASH.get(), 0.92F, 1.38F);
        }

        private static Vec3 pickClearDir(JicangguiEntity boss, Vec3 primary, Vec3 alt, Vec3 fallback, double dist) {
            if (isGlidePathClear(boss, primary, dist)) return primary;
            if (isGlidePathClear(boss, alt, dist)) return alt;
            return fallback;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 45.0F);
            if (t == 1) {
                glideAlong(boss, glideDir, 1.18D * speedMult, 0.18D);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, FROST_COLOR, 7);
            } else if (t == 2) {
                glideAlong(boss, glideDir, 1.08D * speedMult, -100.0D);
            } else if (t == 3) {
                glideAlong(boss, glideDir, 0.88D * speedMult, -100.0D);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, MAGMA_COLOR, 6);
            } else if (t == 4) {
                glideAlong(boss, glideDir, 0.42D * speedMult, -100.0D);
                faceTarget(boss, target, 75.0F);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            // T=5 落脚立刻 100% 衔接二阶段进攻招
            if (t != 5 || target == null) return null;
            var mgr = boss.getActionManager();
            double d = boss.distanceTo(target);
            boolean blocking = target instanceof net.minecraft.world.entity.player.Player p && p.isBlocking();
            boolean frozen = target.getTicksFrozen() >= 80;

            if ((blocking || frozen) && d >= 2.0D && d <= 11.5D && mgr.isActionReady("p2_grab_frost_pierce")) {
                return "p2_grab_frost_pierce";
            }
            if (stepMode == StepMode.STEP_BACK) {
                String[] bPool = {"p2_magma_cleave", "p2_frost_slam", "p2_colossal_crescent", "p2_ice_spike_hunt"};
                int[] bWeights = {
                        (d >= 3.5D && d <= 16.0D) ? 34 : 0,
                        d <= 14.5D ? 28 : 0,
                        d <= 9.5D ? 22 : 0,
                        d >= 4.5D ? 18 : 0
                };
                return pickReadyBranch(boss, bPool, bWeights);
            }
            if (d > 9.5D && mgr.isActionReady("p2_blink_rush")) {
                return "p2_blink_rush";
            }
            String[] pool = {"p2_colossal_crescent", "p2_frost_slam", "p2_inferno_cyclone", "p2_magma_cleave", "p2_grab_frost_pierce"};
            int[] weights = {
                    d <= 9.5D ? 34 : 0,
                    d <= 14.5D ? 26 : 0,
                    d <= 10.0D ? 20 : 0,
                    (d >= 3.5D && d <= 16.0D) ? 18 : 0,
                    (d >= 2.0D && d <= 11.5D) ? 16 : 0
            };
            String picked = pickReadyBranch(boss, pool, weights);
            if (picked != null) return picked;
            if (d > 8.5D && mgr.isActionReady("p2_blink_rush")) return "p2_blink_rush";
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  1. 二阶段大闪瞬身（专职 9+ 格跨场突进 / 贴脸承压大后撤，与小闪清晰分层）
    // ------------------------------------------------------------------
    private static final class P2BlinkRushAction extends BossAction {
        private boolean retreatMode;

        P2BlinkRushAction() {
            super("p2_blink_rush", "dash_blink", 14, 30, 0.0D, 46.0D, 16, 2, ActionCategory.MOBILITY);
        }

        @Override
        public boolean canUse(JicangguiEntity boss, LivingEntity target, double dist) {
            if (!super.canUse(boss, target, dist)) return false;
            if (dist < 8.5D) {
                if (dist > 5.5D && boss.getTargetRadialSpeed(target) > 0.16D) return true;
                return dist < 4.5D && (boss.getRecentMeleeHitsCount() >= 2 || boss.getTimeTargetHuggingTicks() >= 50);
            }
            return true;
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            if (ctx.dist() >= 9.0D) {
                int w = 30;
                if (ctx.kitingTicks() > 22) w += 14;
                if (ctx.targetUsingItem()) w += 12;
                return w;
            }
            return ctx.recentMeleeHits() >= 2 ? 15 : 9;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            retreatMode = target != null && boss.distanceTo(target) < 4.5D;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 42.0F);
            if (t == 2 && target != null) {
                Vec3 start = boss.position();
                double sign = boss.getRandom().nextBoolean() ? 1.0D : -1.0D;
                double angle = retreatMode
                        ? sign * (24.0D + boss.getRandom().nextDouble() * 14.0D)
                        : sign * (44.0D + boss.getRandom().nextDouble() * 20.0D);
                double dist = retreatMode
                        ? (8.4D + boss.getRandom().nextDouble() * 1.6D)
                        : (3.4D + boss.getRandom().nextDouble() * 1.0D);
                Vec3 dest = boss.findSafeBlinkPos(target, dist, angle);
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.3F, 1.12F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, start.add(0, 1.4D, 0), boss.yBodyRot, 0.0F, 1.6F, FROST_COLOR, 14);
                for (int i = 0; i < 4; i++) {
                    Vec3 p = start.lerp(dest, i / 4.0D);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, p, boss.yBodyRot, 0.0F, 1.0F,
                            i % 2 == 0 ? MAGMA_COLOR : FROST_COLOR, 11);
                }
                boss.teleportTo(dest.x, dest.y, dest.z);
                faceTarget(boss, target, 180.0F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, dest.add(0, 1.4D, 0), boss.yBodyRot, 0.0F, 1.6F, MAGMA_COLOR, 14);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t != 8 || target == null) return null;
            var mgr = boss.getActionManager();
            double d = boss.distanceTo(target);

            if (retreatMode) {
                String[] pool = {"p2_magma_cleave", "p2_ice_spike_hunt", "p2_frost_slam"};
                int[] weights = {(d >= 3.5D && d <= 16.0D) ? 44 : 0, d >= 4.5D ? 34 : 0, 22};
                return pickReadyBranch(boss, pool, weights);
            }

            if (d <= 9.0D) {
                boolean blocking = target instanceof net.minecraft.world.entity.player.Player p && p.isBlocking();
                boolean frozen = target.getTicksFrozen() >= 80;
                if ((blocking || frozen) && d >= 2.0D && mgr.isActionReady("p2_grab_frost_pierce")) {
                    return "p2_grab_frost_pierce";
                }
                String[] pool = {"p2_colossal_crescent", "p2_frost_slam", "p2_inferno_cyclone", "p2_grab_frost_pierce"};
                int[] weights = {36, 28, 20, d >= 2.0D ? 16 : 0};
                return pickReadyBranch(boss, pool, weights);
            }
            String[] fPool = {"p2_magma_cleave", "p2_ice_spike_hunt", "p2_frost_slam", "p2_quick_step"};
            int[] fWeights = {36, 32, 22, d <= 9.6D ? 20 : 0};
            return pickReadyBranch(boss, fPool, fWeights);
        }
    }

    @Nullable
    private static String pickReadyBranch(JicangguiEntity boss, String[] pool, int[] weights) {
        var mgr = boss.getActionManager();
        int total = 0;
        for (int i = 0; i < pool.length; i++) {
            if (weights[i] > 0 && mgr.isActionReady(pool[i])) total += weights[i];
        }
        if (total <= 0) return null;
        int r = boss.getRandom().nextInt(total);
        int acc = 0;
        for (int i = 0; i < pool.length; i++) {
            if (weights[i] <= 0 || !mgr.isActionReady(pool[i])) continue;
            acc += weights[i];
            if (r < acc) return pool[i];
        }
        return null;
    }

    // ------------------------------------------------------------------
    //  2. 《凌空巨刃·焚天大回旋》（剑身放大至 2.8x 腾空两段 300° 超宽烈焰月牙！）
    // ------------------------------------------------------------------
    private static final class ColossalCrescentAction extends BossAction {
        private boolean hitAny;

        ColossalCrescentAction() {
            super("p2_colossal_crescent", "p2_colossal_crescent", 48, 62, 0.0D, 9.5D, 22, 2, ActionCategory.MELEE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.absAngleDeg() > 75.0D) w += 12; // 300° 巨弧反绕背
            if (ctx.dist() > 6.0D && ctx.targetRadialSpeed() > 0.16D) w -= 7;
            return Math.max(5, w);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            hitAny = false;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 11 || (t >= 20 && t < 27)) faceTarget(boss, target, 30.0F);
            if (t == 7) {
                boss.playBossSound(JicangguiSounds.LEAP.get(), 1.3F, 0.95F);
                dashForward(boss, 0.75D, 0.42D);
                boss.setSwordTrailActive(true);
            }
            // 第一段 2.8x 凌空超宽 300° 炽焰月牙横扫
            if (t == 13) {
                boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.5F, 0.92F);
                boss.broadcastVfx(VfxKind.COLOSSAL_SLASH_WAVE, boss.position().add(0, 2.0D, 0), boss.yBodyRot, 6.0F, 3.2F, MAGMA_COLOR, 18);
                boss.broadcastVfx(VfxKind.SLASH_ARC_MAGMA, boss.position().add(0, 1.9D, 0), boss.yBodyRot, -4.0F, 3.0F, MAGMA_COLOR, 16);
                if (!HitboxHelper.hitSector(boss, 7.6D, 150.0D, -1.5D, 4.2D,
                        15.0F, 0.85D, 0.25D, HitboxHelper.ElementTag.FIRE, true).isEmpty()) {
                    hitAny = true;
                }
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.75F, 0, 10);
            }
            // 第二段反向凌空大斜斩 + 落地炎浪
            if (t == 28) {
                dashForward(boss, 0.95D, 0.12D);
                boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.5F, 0.86F);
                boss.broadcastVfx(VfxKind.COLOSSAL_SLASH_WAVE, boss.position().add(0, 1.8D, 0), boss.yBodyRot, -18.0F, 3.3F, MAGMA_COLOR, 18);
                if (!HitboxHelper.hitSector(boss, 8.0D, 155.0D, -1.5D, 4.2D,
                        16.5F, 1.05D, 0.32D, HitboxHelper.ElementTag.FIRE, true).isEmpty()) {
                    hitAny = true;
                }
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, boss.position(), boss.yBodyRot, 0.0F, 6.5F, MAGMA_COLOR, 16);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.9F, 0, 12);
            }
            if (t == 38) {
                boss.setSwordTrailActive(false);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, boss.position(), 0.0F, 0.0F, 1.4F, 0, 18);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (target == null) return null;
            double d = boss.distanceTo(target);
            var mgr = boss.getActionManager();
            if (t == 38 && !hitAny && d > 8.5D) {
                if (mgr.isActionReady("p2_blink_rush")) return "p2_blink_rush";
                if (d <= 16.0D && mgr.isActionReady("p2_magma_cleave")) return "p2_magma_cleave";
            }
            // 两连回旋结束后高连贯追击：冰冻接锁喉，拉远接裂地焚潮/大闪，近距接霜棘捶地或小闪垫步早取消后摇
            if (t == 40) {
                if (target.getTicksFrozen() >= 80 && d >= 2.0D && d <= 11.5D
                        && mgr.isActionReady("p2_grab_frost_pierce")
                        && boss.getRandom().nextInt(100) < 48) {
                    return "p2_grab_frost_pierce";
                }
                if (d >= 6.5D && d <= 15.0D && mgr.isActionReady("p2_magma_cleave")
                        && boss.getRandom().nextInt(100) < 48) {
                    return "p2_magma_cleave";
                }
                if (d < 6.5D && mgr.isActionReady("p2_frost_slam")
                        && boss.getRandom().nextInt(100) < 35) {
                    return "p2_frost_slam";
                }
                if (d <= 10.0D && mgr.isActionReady("p2_quick_step")
                        && boss.getRandom().nextInt(100) < 84) {
                    return "p2_quick_step";
                }
                if (d > 8.5D && mgr.isActionReady("p2_blink_rush")) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  3. 《三倍巨剑·裂地焚潮》（3.2x 巨剑凌空高举 + 14 格长红毯 → 连环冲天火柱！）
    // ------------------------------------------------------------------
    private static final class MagmaCleaveLaneAction extends BossAction {
        private float lockedYaw;

        MagmaCleaveLaneAction() {
            super("p2_magma_cleave", "p2_magma_cleave", 52, 78, 3.5D, 16.0D, 22, 2, ActionCategory.RANGED_ZONE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.kitingTicks() > 25) w += 10;
            if (ctx.targetUsingItem()) w += 10;
            return w;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 14) {
                faceTarget(boss, target, 30.0F);
                lockedYaw = boss.yBodyRot;
            }
            if (t == 12) {
                boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 1.35F, 0.92F);
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.RECT_LANE, boss.position(), lockedYaw, 14.5F, 3.6F, 16, CRIMSON_WARN);
            }
            if (t == 24) {
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.6F, 0.78F);
            }
            if (t == 28) {
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.55F, 0.82F);
                boss.playBossSound(JicangguiSounds.FLAME_JET.get(), 1.35F, 0.95F);
                HitboxHelper.hitOBBAt(boss, boss.position(), lockedYaw, 7.2D, 2.0D, 4.5D, 7.5D,
                        19.0F, 1.25D, 0.52D, HitboxHelper.ElementTag.FIRE, true);
                boss.broadcastVfx(VfxKind.SLASH_ARC_MAGMA, boss.position().add(0, 2.2D, 0), lockedYaw, -78.0F, 3.6F, MAGMA_COLOR, 18);
                Vec3 fwd = HitboxHelper.horizontalForward(lockedYaw);
                for (int i = 1; i <= 6; i++) {
                    Vec3 p = boss.position().add(fwd.scale(i * 2.25D));
                    p = new Vec3(p.x, boss.findSurfaceY(p.x, boss.getY(), p.z), p.z);
                    boss.broadcastVfx(VfxKind.FLAME_PILLAR, p, lockedYaw, 0.0F, 1.55F, MAGMA_COLOR, 24);
                    if (i % 2 == 1) {
                        boss.broadcastVfx(VfxKind.DEBRIS_CONE, p, lockedYaw, 0.0F, 1.25F, 0, 20);
                    }
                }
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 1.2F, 0, 14);
            }
            if (t == 36) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            // 纵劈收招无缝变招：贴脸转火轮旋风/回旋斩，中距小闪垫步，远距大闪追击
            if (t == 40 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 5.2D && mgr.isActionReady("p2_inferno_cyclone")
                        && boss.getRandom().nextInt(100) < 48) {
                    return "p2_inferno_cyclone";
                }
                if (d <= 6.5D && mgr.isActionReady("p2_colossal_crescent")
                        && boss.getRandom().nextInt(100) < 36) {
                    return "p2_colossal_crescent";
                }
                if (d <= 10.0D && mgr.isActionReady("p2_quick_step")
                        && boss.getRandom().nextInt(100) < 82) {
                    return "p2_quick_step";
                }
                if (d > 9.0D && mgr.isActionReady("p2_blink_rush")
                        && boss.getRandom().nextInt(100) < 65) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  4. 《冰手捶地·霜棘奔涌》（捶地召唤三路扇形 18 根 3D 极光冰刺 + 深度冰冻！）
    // ------------------------------------------------------------------
    private static final class FrostSlamWaveAction extends BossAction {
        FrostSlamWaveAction() {
            super("p2_frost_slam", "p2_frost_slam", 44, 72, 0.0D, 14.5D, 22, 2, ActionCategory.RANGED_ZONE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.recentMeleeHits() >= 2) w += 10; // 近身冰震环反制贪刀
            if (ctx.dist() >= 4.0D && ctx.dist() <= 12.0D) w += 4;
            return w;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 16) faceTarget(boss, target, 24.0F);
            if (t == 8) {
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.RECT_LANE, boss.position(), boss.yBodyRot, 13.0F, 2.2F, 12, FROST_COLOR);
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.RECT_LANE, boss.position(), boss.yBodyRot - 28.0F, 12.0F, 2.0F, 12, FROST_COLOR);
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.RECT_LANE, boss.position(), boss.yBodyRot + 28.0F, 12.0F, 2.0F, 12, FROST_COLOR);
            }
            if (t == 18) {
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.45F, 0.9F);
                boss.playBossSound(JicangguiSounds.ICE_SPIKE_WAVE.get(), 1.5F, 1.0F);
                HitboxHelper.hitRing(boss, boss.position(), 0.0D, 4.5D, 2.8D,
                        12.0F, 0.95D, 0.38D, HitboxHelper.ElementTag.FROST, true);
                boss.broadcastVfx(VfxKind.FROST_RING, boss.position(), boss.yBodyRot, 0.0F, 6.2F, FROST_COLOR, 20);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, boss.position(), 0.0F, 0.0F, 1.6F, 0, 22);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.95F, 0, 12);

                // 三路扇形依次钻出 18 根 3D 极光冰刺！
                float[] angles = {-28.0F, 0.0F, 28.0F};
                for (float ang : angles) {
                    Vec3 dir = HitboxHelper.horizontalForward(boss.yBodyRot + ang);
                    for (int step = 1; step <= 6; step++) {
                        Vec3 p = boss.position().add(dir.scale(step * 2.15D));
                        double y = boss.findSurfaceY(p.x, boss.getY(), p.z);
                        Vec3 spot = new Vec3(p.x, y, p.z);
                        int warmup = step * 2; // 逐根向前奔涌！
                        float scale = 0.95F + step * 0.09F;
                        boss.level().addFreshEntity(IceSpikeEntity.create(boss.level(), boss, spot, warmup, scale, 13.0F, false));
                    }
                }
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 34 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                // 冰刺成功冻住玩家后，高概率直接派生极冰锁喉贯穿收割
                if (target.getTicksFrozen() >= 80 && d >= 2.0D && d <= 11.5D
                        && mgr.isActionReady("p2_grab_frost_pierce")
                        && boss.getRandom().nextInt(100) < 55) {
                    return "p2_grab_frost_pierce";
                }
                // 否则高概率接小闪垫步或大闪追击早取消收招
                if (d <= 10.0D && mgr.isActionReady("p2_quick_step")
                        && boss.getRandom().nextInt(100) < 80) {
                    return "p2_quick_step";
                }
                if (d > 9.0D && mgr.isActionReady("p2_blink_rush")
                        && boss.getRandom().nextInt(100) < 60) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  5. 《极寒追迹·破土冰棘阵》（玩家脚下连续 4 根追踪单刺 + 瞬身 2.3x 炽焰斜斩夹击！）
    // ------------------------------------------------------------------
    private static final class IceSpikeHuntAction extends BossAction {
        IceSpikeHuntAction() {
            super("p2_ice_spike_hunt", "p2_ice_spike_hunt", 50, 84, 4.5D, 22.0D, 20, 2, ActionCategory.RANGED_ZONE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.kitingTicks() > 30) w += 12;
            if (ctx.targetUsingItem()) w += 12;
            return w;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 32.0F);
            if (target == null) return;

            if (t == 8 || t == 14 || t == 20 || t == 26) {
                boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.05F, 1.2F);
                Vec3 lead = clampHorizontalLead(boss.getMeasuredTargetVelocity(), 8.5D, 3.5D);
                Vec3 pred = target.position().add(lead);
                double y = boss.findSurfaceY(pred.x, target.getY(), pred.z);
                Vec3 spot = new Vec3(pred.x, y, pred.z);
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, spot, 0.0F, 2.0F, 1.5F, 13, FROST_COLOR);
                boss.level().addFreshEntity(IceSpikeEntity.create(boss.level(), boss, spot, 13, 1.35F, 14.0F, true));
            }
            // T=30：瞬身贴脸 2.3x 熔岩巨剑横斩夹击！
            if (t == 30) {
                Vec3 start = boss.position();
                Vec3 dest = boss.findSafeBlinkPos(target, 3.2D, 35.0D);
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.25F, 1.15F);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, start, boss.yBodyRot, 0.0F, 1.0F, FROST_COLOR, 12);
                boss.teleportTo(dest.x, dest.y, dest.z);
                faceTarget(boss, target, 180.0F);
                boss.setSwordTrailActive(true);
                dashForward(boss, 1.2D, 0.06D);
                boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.45F, 1.02F);
            }
            if (t == 34) {
                HitboxHelper.hitSector(boss, 6.8D, 140.0D, -0.8D, 3.5D,
                        15.5F, 1.0D, 0.28D, HitboxHelper.ElementTag.FIRE, true);
                boss.broadcastVfx(VfxKind.COLOSSAL_SLASH_WAVE, boss.position().add(0, 1.7D, 0), boss.yBodyRot, -6.0F, 2.7F, MAGMA_COLOR, 16);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.85F, 0, 10);
            }
            if (t == 41) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 42 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (target.getTicksFrozen() >= 80 && d >= 2.0D && d <= 11.5D
                        && mgr.isActionReady("p2_grab_frost_pierce") && boss.getRandom().nextInt(100) < 55) {
                    return "p2_grab_frost_pierce";
                }
                if (d <= 6.5D && mgr.isActionReady("p2_colossal_crescent") && boss.getRandom().nextInt(100) < 40) {
                    return "p2_colossal_crescent";
                }
                if (d <= 10.0D && mgr.isActionReady("p2_quick_step") && boss.getRandom().nextInt(100) < 80) {
                    return "p2_quick_step";
                }
                if (d > 9.0D && mgr.isActionReady("p2_blink_rush") && boss.getRandom().nextInt(100) < 60) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  6. 《炽焰火轮·旋风连斩》（2.3x 火焰巨剑 3 周高速旋风推进 + 结尾冰手震地环！）
    // ------------------------------------------------------------------
    private static final class InfernoCycloneAction extends BossAction {
        InfernoCycloneAction() {
            super("p2_inferno_cyclone", "p2_inferno_cyclone", 54, 88, 0.0D, 10.0D, 18, 2, ActionCategory.MELEE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.huggingTicks() > 35 || ctx.absAngleDeg() > 75.0D) w += 10;
            return w;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 38) faceTarget(boss, target, 24.0F);
            if (t == 9) {
                boss.setSwordTrailActive(true);
            }
            if (t >= 10 && t <= 36) {
                dashForward(boss, 0.62D, 0.04D);
                if (t % 6 == 4) {
                    boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.35F, 1.05F + (t - 10) * 0.008F);
                    HitboxHelper.hitRing(boss, boss.position(), 0.0D, 6.2D, 3.4D,
                            8.5F, 0.45D, 0.14D, HitboxHelper.ElementTag.FIRE, false);
                    boss.broadcastVfx(VfxKind.COLOSSAL_SLASH_WAVE, boss.position().add(0, 1.65D, 0),
                            boss.yBodyRot + (t * 48.0F), 0.0F, 2.55F, MAGMA_COLOR, 12);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, MAGMA_COLOR, 8);
                    // 向外甩出火星火弹
                    if (t % 12 == 4) {
                        Vec3 dir = HitboxHelper.horizontalForward(boss.yBodyRot + t * 35.0F);
                        boss.level().addFreshEntity(FireProjectileEntity.create(
                                boss.level(), boss, boss.position().add(0, 1.6D, 0), dir.scale(1.05D), 7.5F, false, false));
                    }
                }
            }
            // T=42：结尾冰拳砸地释放冰环 + 冰刺
            if (t == 42) {
                boss.setSwordTrailActive(false);
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.4F, 0.92F);
                boss.playBossSound(JicangguiSounds.ICE_SPIKE_WAVE.get(), 1.25F, 1.1F);
                HitboxHelper.hitRing(boss, boss.position(), 0.0D, 6.8D, 3.2D,
                        14.0F, 1.15D, 0.45D, HitboxHelper.ElementTag.FROST, true);
                boss.broadcastVfx(VfxKind.FROST_RING, boss.position(), boss.yBodyRot, 0.0F, 7.0F, FROST_COLOR, 20);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, boss.position(), 0.0F, 0.0F, 1.6F, 0, 20);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.95F, 0, 12);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 46 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (target.getTicksFrozen() >= 80 && d >= 2.0D && d <= 11.5D
                        && mgr.isActionReady("p2_grab_frost_pierce") && boss.getRandom().nextInt(100) < 52) {
                    return "p2_grab_frost_pierce";
                }
                if (d <= 10.0D && mgr.isActionReady("p2_quick_step") && boss.getRandom().nextInt(100) < 82) {
                    return "p2_quick_step";
                }
                if (d > 9.0D && mgr.isActionReady("p2_blink_rush") && boss.getRandom().nextInt(100) < 65) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  7. 二阶段投技：《极冰锁喉·熔刃贯穿》（三段电影级演出：右手冻结冰牢 → 1.5x 熔岩巨剑贯穿定身 → 抽剑爆炎轰飞）
    // ------------------------------------------------------------------
    private static final class GrabFrostPierceAction extends BossAction {
        private boolean grabbed;
        private boolean pierced;
        private final List<IceSpikeEntity> iceCage = new ArrayList<>();

        GrabFrostPierceAction() {
            super("p2_grab_frost_pierce", "p2_grab_frost_pierce", 52, 125, 2.0D, 11.5D, 15, 2, ActionCategory.GRAB);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetBlocking()) w += 12;
            if (ctx.targetFrozen()) w += 12;
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            grabbed = false;
            pierced = false;
            clearIceCage();
            boss.playBossSound(JicangguiSounds.GRAB_WARN.get(), 1.45F, 1.1F);
            boss.broadcastVfx(VfxKind.GRAB_WARN_SPARK, boss.position().add(0, 2.1D, 0), boss.yBodyRot, 0.0F, 2.2F, FROST_COLOR, 14);
        }

        private void spawnIceCage(JicangguiEntity boss, LivingEntity victim) {
            clearIceCage();
            Vec3 center = victim.position();
            double baseY = boss.findSurfaceY(center.x, boss.getY(), center.z);
            Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
            Vec3 right = HitboxHelper.horizontalRight(fwd);

            // 按 Boss 局部正交基布置 4 根修长冰牢晶柱：
            // ① 前侧左右各 1 根位于玩家第一人称左右视野边缘（±38°~42°），尖端升至眼高附近，
            //    第一人称清晰可见“被寒冰晶牢锁住”，同时正中央留出完整无遮挡走廊直视季沧癸与熔岩巨剑；
            // ② 后侧左右各 1 根在第三人称下补全环抱冰牢形态，第一人称位于相机背后零干扰。
            double[][] offsets = {
                    {-0.56D, -0.48D, 0.84D, 11.0D}, // 前左框景晶柱（第一人称右侧边缘）
                    {-0.56D,  0.48D, 0.84D, 11.0D}, // 前右框景晶柱（第一人称左侧边缘）
                    { 0.46D, -0.56D, 0.76D, 10.0D}, // 后左包夹晶柱
                    { 0.46D,  0.56D, 0.76D, 10.0D}  // 后右包夹晶柱
            };
            for (double[] spec : offsets) {
                Vec3 offset = fwd.scale(spec[0]).add(right.scale(spec[1]));
                Vec3 pos = new Vec3(center.x + offset.x, baseY, center.z + offset.z);
                // 令每根晶柱的局部 +Z 朝向玩家中心，配合正 X 倾角向玩家肩侧微微合拢成牢笼感
                float yawToCenter = (float) Math.toDegrees(Math.atan2(-offset.x, -offset.z));
                IceSpikeEntity crystal = IceSpikeEntity.createVisualCrystal(
                        boss.level(), pos, yawToCenter, (float) spec[3], 2, 22, (float) spec[2]);
                boss.level().addFreshEntity(crystal);
                iceCage.add(crystal);
            }
        }

        private void shatterIceCage(JicangguiEntity boss, @Nullable LivingEntity victim) {
            if (boss.level() instanceof ServerLevel sl) {
                BlockParticleOption iceDebris = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
                Vec3 center = victim != null ? victim.position().add(0.0D, 1.0D, 0.0D) : boss.position().add(0.0D, 1.2D, 0.0D);
                // 收束碎冰粒子数量：清脆一炸即散，不糊屏遮挡熔岩巨剑贯胸瞬间
                sl.sendParticles(iceDebris, center.x, center.y, center.z, 14, 0.58D, 0.72D, 0.58D, 0.22D);
                sl.sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y, center.z, 10, 0.65D, 0.75D, 0.65D, 0.12D);
            }
            clearIceCage();
        }

        private void clearIceCage() {
            for (IceSpikeEntity spike : iceCage) {
                if (spike != null && !spike.isRemoved()) {
                    spike.discard();
                }
            }
            iceCage.clear();
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 9) faceTarget(boss, target, 32.0F);
            if (!grabbed && t == 9 && target != null) {
                if (boss.distanceTo(target) > 4.2D) {
                    Vec3 dest = boss.findSafeBlinkPos(target, 2.3D, 0.0D);
                    boss.playBossSound(JicangguiSounds.DASH.get(), 1.25F, 1.15F);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, FROST_COLOR, 12);
                    boss.teleportTo(dest.x, dest.y, dest.z);
                    faceTarget(boss, target, 180.0F);
                    lungeForward(boss, target, 1.35D, 0.65D, 1.15D, 0.10D);
                } else {
                    faceTarget(boss, target, 24.0F);
                    boss.playBossSound(JicangguiSounds.DASH.get(), 1.2F, 1.15F);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, FROST_COLOR, 10);
                    lungeForward(boss, target, 1.35D, 0.72D, 1.35D, 0.12D);
                }
            }
            if (!grabbed && t >= 10 && t <= 12) {
                if (t == 10) faceTarget(boss, target, 14.0F);
                lungeForward(boss, target, 1.40D, 0.48D, 1.15D, -100.0D);
            }
            if (!grabbed && t >= 11 && t <= 16) {
                LivingEntity victim = HitboxHelper.findGrabTarget(boss, 1.9D, 1.4D, 1.8D, 2.6D);
                if (victim != null && boss.getGrabController().startGrab(victim, GrabController.GrabPose.FROST_PIERCE, 30)) {
                    grabbed = true;
                    boss.setDeltaMovement(Vec3.ZERO);
                    // 先灭火并挂载极寒穿透标记，确保原版燃烧与皮革防冻不会清零 ticksFrozen，立刻拉满原版冰冻状态与冻伤覆盖层
                    victim.clearFire();
                    victim.getPersistentData().putLong(
                            ForcedFreezePenetrationMixin.FORCE_FREEZE_UNTIL_TAG, boss.level().getGameTime() + 40L);
                    victim.setTicksFrozen(300);
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
                    boss.playBossSound(JicangguiSounds.GRAB_HIT.get(), 1.4F, 1.05F);
                    // 0.75s 紧凑极冰冻结接棒锁喉，按距 T=28 剩余帧数自适应微调语速，确保碎冰前已彻底放完不串音
                    float freezePitch = Mth.clamp(15.5F / Math.max(10, 28 - t), 1.00F, 1.30F);
                    boss.playBossSound(JicangguiSounds.ICE_FREEZE.get(), 1.65F, freezePitch);
                    spawnIceCage(boss, victim);
                    // 抓中瞬间仅在脚底地面铺开 1 道干净的贴地寒霜环（去掉重复叠环的 ICE_SPIKE_ERUPT）
                    double groundY = boss.findSurfaceY(victim.getX(), boss.getY(), victim.getZ());
                    boss.broadcastVfx(VfxKind.FROST_RING, new Vec3(victim.getX(), groundY, victim.getZ()),
                            boss.yBodyRot, 0.0F, 2.4F, FROST_COLOR, 12);
                }
            }
            if (t == 18 && !grabbed) {
                boss.setDeltaMovement(boss.getDeltaMovement().scale(0.35D));
                boss.playBossSound(JicangguiSounds.GRAB_MISS.get(), 1.1F, 1.0F);
                finishEarly();
                return;
            }
            if (!grabbed) return;

            boss.setDeltaMovement(0.0D, boss.getDeltaMovement().y, 0.0D);
            LivingEntity v = boss.getGrabController().getGrabbedTarget();

            // 段 1（T=11..27）：右手寒冰极速冻结演出（持续清火 + 穿透防冻 + 满原版冰冻值，去掉脏乱白烟与胸口套娃圆环，只保留清透雪花点缀）
            if (t >= 11 && t <= 27 && v != null) {
                v.clearFire();
                v.getPersistentData().putLong(
                        ForcedFreezePenetrationMixin.FORCE_FREEZE_UNTIL_TAG, boss.level().getGameTime() + 30L);
                v.setTicksFrozen(300);
                if (t >= 15 && t <= 25 && t % 2 == 0 && boss.level() instanceof ServerLevel sl) {
                    Vec3 vc = v.position().add(0.0D, v.getBbHeight() * 0.45D, 0.0D);
                    sl.sendParticles(ParticleTypes.SNOWFLAKE, vc.x, vc.y, vc.z, 3, 0.48D, 0.55D, 0.48D, 0.03D);
                }
                if (t == 17 || t == 22) {
                    v.invulnerableTime = 0;
                    HitboxHelper.applyHit(boss, v, 1.5F, 0.0D, 0.0D, HitboxHelper.ElementTag.FROST, false);
                    v.setTicksFrozen(300);
                }
            }

            // 蓄力预兆（T=25）：左手后拉 1.4x 熔岩巨剑开启刀光（极轻刀光呼吸引子，确保不污染 T=28 碎冰纯净度）
            if (t == 25) {
                boss.setSwordTrailActive(true);
                boss.playLayeredSound(JicangguiSounds.SWING_FLAME.get(), 0.20F, 0.92F);
            }

            // 段 2（T=28）：1.5x 熔岩巨剑直刺贯穿冰雕胸口！清脆碎冰 + 穿背定向炽焰贯刺束（先冻再燃）
            if (t == 28 && !pierced) {
                pierced = true;
                shatterIceCage(boss, v);
                // 寒冰破碎独占绝对主干（此前 ICE_FREEZE 已收尾放完）；THRUST 退为极轻低频贯胸实感
                boss.playBossSound(JicangguiSounds.ICE_SHATTER.get(), 1.75F, 1.0F);
                boss.playLayeredSound(JicangguiSounds.THRUST.get(), 0.22F, 0.85F);
                if (v != null) {
                    float mult = boss.getGrabController().getStruggleDamageMultiplier();
                    v.invulnerableTime = 0;
                    HitboxHelper.applyHit(boss, v, 8.0F * mult, 0.0D, 0.0D, HitboxHelper.ElementTag.FIRE, true);
                    Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                    Vec3 chest = v.position().add(0.0D, v.getBbHeight() * 0.56D, 0.0D);
                    Vec3 exitBack = chest.add(fwd.scale(0.55D));
                    // 方向 B：穿背定向炽焰贯刺束替代原本胸口叠放的十字星芒/浮空环/圆球爆燃
                    boss.broadcastVfx(VfxKind.PIERCE_FLAME_SPEAR, exitBack, boss.yBodyRot, 0.0F, 1.15F, MAGMA_COLOR, 10);
                    boss.broadcastVfx(VfxKind.CAMERA_SHAKE, chest, 0.0F, 0.0F, 0.85F, 0, 8);
                }
            }

            // 贯穿定身灼烧期（T=29..33）：精简炽焰与熔滴粒子，保持被熔岩巨剑贯胸定身的清晰剪影
            if (pierced && t >= 29 && t <= 33 && v != null && boss.level() instanceof ServerLevel sl) {
                Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                Vec3 chest = v.position().add(0.0D, v.getBbHeight() * 0.56D, 0.0D);
                Vec3 exitBack = chest.add(fwd.scale(0.75D));
                sl.sendParticles(ParticleTypes.FLAME, exitBack.x, exitBack.y, exitBack.z, 3, 0.18D, 0.22D, 0.18D, 0.10D);
                if (t % 2 == 1) {
                    sl.sendParticles(ParticleTypes.LAVA, chest.x, chest.y, chest.z, 1, 0.18D, 0.18D, 0.18D, 0.05D);
                }
            }

            // 段 3（T=34）：剑身熔岩爆裂 + 抽剑轰飞（精简为单一流动火柱 + 单道贴地冲击环，去除多余爆燃球与飞天泥块）
            if (t == 34) {
                float mult = boss.getGrabController().getStruggleDamageMultiplier();
                boss.getGrabController().releaseGrab();
                if (v != null) {
                    v.invulnerableTime = 0;
                    // 终结爆炎适度收束，保留轰飞收尾冲击同时给 T=28 的 ICE_SHATTER 冰屑余韵留出清晰空间
                    boss.playLayeredSound(JicangguiSounds.FLAME_JET.get(), 0.52F, 0.95F);
                    boss.playLayeredSound(JicangguiSounds.SLAM.get(), 0.48F, 0.88F);
                    HitboxHelper.applyHit(boss, v, 14.0F * mult, 1.85D, 0.48D, HitboxHelper.ElementTag.FIRE, true);
                    double groundY = boss.findSurfaceY(v.getX(), boss.getY(), v.getZ());
                    Vec3 groundPos = new Vec3(v.getX(), groundY, v.getZ());
                    boss.broadcastVfx(VfxKind.FLAME_PILLAR, groundPos, boss.yBodyRot, 0.0F, 1.25F, MAGMA_COLOR, 14);
                    boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, groundPos, boss.yBodyRot, 0.0F, 3.6F, MAGMA_COLOR, 10);
                    boss.broadcastVfx(VfxKind.CAMERA_SHAKE, v.position(), 0.0F, 0.0F, 1.20F, 0, 12);
                }
            }
            if (t == 39) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (grabbed && t == 42 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 10.0D && mgr.isActionReady("p2_quick_step") && boss.getRandom().nextInt(100) < 82) {
                    return "p2_quick_step";
                }
                if (d > 9.0D && mgr.isActionReady("p2_blink_rush") && boss.getRandom().nextInt(100) < 65) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }

        @Override
        protected void onStop(JicangguiEntity boss, boolean interrupted) {
            clearIceCage();
            boss.setSwordTrailActive(false);
            if (interrupted) boss.getGrabController().releaseGrab();
        }
    }

    // ------------------------------------------------------------------
    //  8. 二阶段终极奥义：《冰封火葬·苍穹陨刃》（极寒冲击环 + 环形冰刺阵 + 3.5x 苍穹陨炎巨刃砸落！）
    // ------------------------------------------------------------------
    private static final class ApocalypseFrostfireAction extends BossAction {
        private Vec3 impactSpot;

        ApocalypseFrostfireAction() {
            super("p2_apocalypse", "p2_apocalypse", 84, 240, 0.0D, 24.0D, 14, 2, ActionCategory.ULTIMATE);
        }

        @Override
        public boolean canUse(JicangguiEntity boss, LivingEntity target, double dist) {
            // 进入二阶段至少 6 秒后再允许释放终极奥义，避免开场直接交大
            return super.canUse(boss, target, dist) && boss.getPhase2ElapsedTicks() >= 120;
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.hpRatio() <= 0.28F) w += 10; // 残血阶段提升终极奥义压迫感
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            impactSpot = target != null ? target.position() : boss.position();
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 15) faceTarget(boss, target, 24.0F);

            // T=14：冰手捶地扩散全场地极寒环 + 外圈冰刺阵
            if (t == 14) {
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.5F, 0.85F);
                boss.playBossSound(JicangguiSounds.ICE_SPIKE_WAVE.get(), 1.55F, 0.92F);
                HitboxHelper.hitRing(boss, boss.position(), 1.5D, 10.5D, 1.6D,
                        12.0F, 0.85D, 0.35D, HitboxHelper.ElementTag.FROST, true);
                boss.broadcastVfx(VfxKind.FROST_RING, boss.position(), 0.0F, 0.0F, 11.0F, FROST_COLOR, 26);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.9F, 0, 12);

                for (int i = 0; i < 10; i++) {
                    double ang = Math.PI * 2.0D * i / 10.0D;
                    Vec3 p = boss.position().add(Math.cos(ang) * 7.8D, 0.0D, Math.sin(ang) * 7.8D);
                    double y = boss.findSurfaceY(p.x, boss.getY(), p.z);
                    boss.level().addFreshEntity(IceSpikeEntity.create(boss.level(), boss, new Vec3(p.x, y, p.z), 4 + (i % 3) * 2, 1.45F, 13.0F, false));
                }
            }

            // T=25：腾空跃起，锁定玩家区域铺开巨型复合魔法阵红区！
            if (t == 25) {
                boss.playBossSound(JicangguiSounds.LEAP.get(), 1.5F, 0.82F);
                boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 1.55F, 0.88F);
                boss.setSwordTrailActive(true);
                if (target != null) {
                    Vec3 lead = clampHorizontalLead(boss.getMeasuredTargetVelocity(), 5.5D, 2.5D);
                    Vec3 aim = target.position().add(lead);
                    double y = boss.findSurfaceY(aim.x, target.getY(), aim.z);
                    impactSpot = new Vec3(aim.x, y, aim.z);
                } else {
                    impactSpot = boss.position();
                }
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, impactSpot, 0.0F, 8.8F, 2.0F, 33, CRIMSON_WARN);
                boss.broadcastTelegraph(TelegraphZonePayload.Shape.CROSS, impactSpot, boss.yBodyRot, 9.2F, 2.4F, 33, MAGMA_COLOR);
            }

            // T=26..53：凌空追随并悬停在目标上方蓄力 3.5x 苍穹陨刃
            if (t >= 26 && t <= 53) {
                Vec3 hover = impactSpot.add(0.0D, 0.0D, 0.0D);
                Vec3 move = hover.subtract(boss.position());
                boss.setDeltaMovement(move.x * 0.14D, 0.0D, move.z * 0.14D);
                faceTarget(boss, target, 20.0F);
            }

            // T=55：极速闪落砸向落点中心
            if (t == 55) {
                boss.teleportTo(impactSpot.x, impactSpot.y, impactSpot.z);
                boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.7F, 0.72F);
            }

            // T=58：苍穹陨刃总爆发！！冰火双环 + 全屏闪线 + 漫天假方块与 8 根火柱！
            if (t == 58) {
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.7F, 0.75F);
                boss.playBossSound(JicangguiSounds.FLAME_JET.get(), 1.6F, 0.85F);
                HitboxHelper.hitRing(boss, impactSpot, 0.0D, 9.2D, 5.5D,
                        24.0F, 1.75D, 0.68D, HitboxHelper.ElementTag.FIRE, true);
                boss.broadcastVfx(VfxKind.APOCALYPSE_IMPACT, impactSpot, boss.yBodyRot, 0.0F, 9.5F, MAGMA_COLOR, 36);
                boss.broadcastVfx(VfxKind.BEHEAD_SCREEN_CUT, impactSpot.add(0, 2.0D, 0), boss.yBodyRot, 0.0F, 1.3F, MAGMA_COLOR, 18);
                boss.broadcastVfx(VfxKind.FROST_RING, impactSpot, 0.0F, 0.0F, 10.0F, FROST_COLOR, 26);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, impactSpot, 0.0F, 0.0F, 2.4F, 0, 30);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, impactSpot, 0.0F, 0.0F, 1.65F, 0, 24);
                for (int i = 0; i < 8; i++) {
                    double ang = Math.PI * 2.0D * i / 8.0D;
                    Vec3 p = impactSpot.add(Math.cos(ang) * 5.2D, 0.0D, Math.sin(ang) * 5.2D);
                    boss.broadcastVfx(VfxKind.FLAME_PILLAR, p, 0.0F, 0.0F, 1.9F, MAGMA_COLOR, 26);
                }
            }
            if (t == 66) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 72 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 9.5D && mgr.isActionReady("p2_quick_step") && boss.getRandom().nextInt(100) < 60) {
                    return "p2_quick_step";
                }
                if (d > 9.0D && mgr.isActionReady("p2_blink_rush") && boss.getRandom().nextInt(100) < 60) {
                    return "p2_blink_rush";
                }
            }
            return null;
        }
    }
}

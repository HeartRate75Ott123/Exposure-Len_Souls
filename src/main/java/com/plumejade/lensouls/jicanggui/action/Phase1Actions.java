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
        mgr.register("p1_quick_step", QuickStepAction::new);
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
    //  0. 一阶段物理小闪垫步（8t 专属四向迅步：前窜拦截 / 左右侧滑绕盾 / 撤步诱空，落脚必接招）
    // ------------------------------------------------------------------
    private static final class QuickStepAction extends BossAction {
        private enum StepMode { STEP_IN, SIDE_GLIDE, STEP_BACK }

        private StepMode stepMode = StepMode.SIDE_GLIDE;
        private String resolvedAnim = "p1_step_fwd";
        private Vec3 glideDir = new Vec3(0.0D, 0.0D, 1.0D);
        private double speedMult = 1.0D;

        QuickStepAction() {
            super("p1_quick_step", "p1_step_fwd", 8, 18, 0.0D, 9.5D, 22, 1, ActionCategory.QUICKSTEP);
        }

        @Override
        public String getActiveAnimName() {
            return resolvedAnim;
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            if (ctx.dist() > 4.4D || (ctx.dist() > 3.3D && ctx.targetRadialSpeed() > 0.06D)) {
                return 42; // 消除中距死区 & 拦截后撤风筝，不原地发呆
            }
            int w = ctx.comboDepth() >= 2 ? 32 : (ctx.comboDepth() == 1 ? 24 : 20);
            if (ctx.targetBlocking()) w += 10;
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
            double d = target != null ? boss.distanceTo(target) : 4.0D;
            double radial = boss.getTargetRadialSpeed(target);
            double lat = boss.getTargetLateralSpeed(target);
            double side = Math.abs(lat) > 0.04D
                    ? (lat > 0.0D ? 1.0D : -1.0D)
                    : (boss.getRandom().nextBoolean() ? 1.0D : -1.0D);

            if (d > 4.6D || (d > 3.5D && radial > 0.08D)) {
                stepMode = StepMode.STEP_IN;
                speedMult = Mth.clamp((d - 2.0D) / 2.3D, 1.05D, 1.48D);
                glideDir = pickClearDir(boss,
                        fwd.scale(0.92D).add(right.scale(side * 0.39D)).normalize(),
                        fwd.scale(0.92D).add(right.scale(-side * 0.39D)).normalize(),
                        fwd, 2.8D);
            } else if (d < 3.3D && (boss.getRecentMeleeHitsCount() >= 1 || boss.getRandom().nextInt(100) < 22)) {
                stepMode = StepMode.STEP_BACK;
                speedMult = 1.15D;
                glideDir = pickClearDir(boss,
                        fwd.scale(-0.88D).add(right.scale(side * 0.47D)).normalize(),
                        fwd.scale(-0.88D).add(right.scale(-side * 0.47D)).normalize(),
                        right.scale(side), 2.6D);
            } else {
                stepMode = StepMode.SIDE_GLIDE;
                speedMult = 1.48D;
                // 大幅横向侧滑步（~77°），真实横移约 3.8~4.5 格，拉出鲜明的绕盾切角身位
                Vec3 pDir = fwd.scale(0.22D).add(right.scale(side * 0.975D)).normalize();
                Vec3 aDir = fwd.scale(0.22D).add(right.scale(-side * 0.975D)).normalize();
                glideDir = pickClearDir(boss, pDir, aDir, pickClearDir(boss, pDir, aDir, fwd, 2.1D), 3.4D);
            }

            // 根据防撞墙后最终选定的真实滑行方向映射四向动作（保证动作倾斜与移动方向 100% 同步）
            resolvedAnim = resolveStepAnim(glideDir, fwd, right, "p1");
            boss.playBossSound(JicangguiSounds.DASH.get(), 0.85F, 1.34F);
        }

        private static Vec3 pickClearDir(JicangguiEntity boss, Vec3 primary, Vec3 alt, Vec3 fallback, double dist) {
            if (isGlidePathClear(boss, primary, dist)) return primary;
            if (isGlidePathClear(boss, alt, dist)) return alt;
            return fallback;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 40.0F);
            // T=1..5：贴地微跃摆脱方块高摩擦，横向侧滑实测可达 ~4 格，仅留 2 个轻残影与大闪瞬移清晰分层
            if (t == 1) {
                glideAlong(boss, glideDir, 1.06D * speedMult, 0.18D);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 7);
            } else if (t == 2) {
                glideAlong(boss, glideDir, 0.98D * speedMult, -100.0D);
            } else if (t == 3) {
                glideAlong(boss, glideDir, 0.82D * speedMult, -100.0D);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, FLAME_COLOR, 6);
            } else if (t == 4) {
                glideAlong(boss, glideDir, 0.56D * speedMult, -100.0D);
            } else if (t == 5) {
                // 尾段刹车踩实并瞬时锁敌准备接刀
                glideAlong(boss, glideDir, 0.22D * speedMult, -100.0D);
                faceTarget(boss, target, 70.0F);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            // T=6 落脚立刻 100% 衔接下一记进攻招（小闪本身就是节奏呼吸，落位绝不发呆）
            if (t != 6 || target == null) return null;
            var mgr = boss.getActionManager();
            double d = boss.distanceTo(target);
            boolean blocking = target instanceof net.minecraft.world.entity.player.Player p && p.isBlocking();

            if (blocking && d <= 4.1D && mgr.isActionReady("p1_grab_behead")) return "p1_grab_behead";
            if (blocking && d <= 6.0D && mgr.isActionReady("p1_grab_kick")) return "p1_grab_kick";

            if (stepMode == StepMode.STEP_BACK) {
                String[] bPool = {"p1_delayed_slam", "p1_guard_counter", "p1_heavy_cleave", "p1_gale_combo", "p1_grab_igni", "p1_crimson_judgement"};
                int[] bWeights = {
                        d <= 6.8D ? 26 : 0,
                        (d <= 4.5D && boss.getRecentMeleeHitsCount() >= 1) ? 24 : 0,
                        d <= 6.0D ? 22 : 0,
                        d <= 7.0D ? 20 : 0,
                        (d >= 4.2D && d <= 13.5D) ? 18 : 0,
                        d >= 2.5D ? 14 : 0
                };
                return pickReadyP1Branch(boss, bPool, bWeights);
            }

            if (d > 7.5D && mgr.isActionReady("p1_blink_backslash")) {
                return "p1_blink_backslash";
            }

            String[] pool = {"p1_gale_combo", "p1_heavy_cleave", "p1_delayed_slam", "p1_grab_kick", "p1_grab_behead", "p1_grab_igni"};
            int[] weights = {
                    d <= 7.0D ? 32 : 0,
                    d <= 6.0D ? 30 : 0,
                    d <= 6.8D ? 18 : 0,
                    (d >= 1.5D && d <= 6.2D) ? 15 : 0,
                    d <= 4.2D ? 12 : 0,
                    (d >= 4.2D && d <= 13.5D) ? 12 : 0
            };
            String picked = pickReadyP1Branch(boss, pool, weights);
            if (picked != null) return picked;
            if (d > 7.5D && mgr.isActionReady("p1_blink_step")) return "p1_blink_step";
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  1. 一阶段大闪瞬身（专职 8+ 格远距跨场突进 / 贴脸承压大后撤开弹幕阵，与小闪清晰分层）
    // ------------------------------------------------------------------
    private static final class BlinkStepAction extends BossAction {
        private boolean retreatMode;

        BlinkStepAction() {
            super("p1_blink_step", "dash_blink_p1", 14, 36, 0.0D, 44.0D, 16, 1, ActionCategory.MOBILITY);
        }

        @Override
        public boolean canUse(JicangguiEntity boss, LivingEntity target, double dist) {
            if (!super.canUse(boss, target, dist)) return false;
            // 中近距交由方向小闪垫步；大闪用于远距追击、快速拉远拦截或贴脸承压大后撤
            if (dist < 7.8D) {
                if (dist > 5.0D && boss.getTargetRadialSpeed(target) > 0.16D) return true;
                return dist < 4.5D && (boss.getRecentMeleeHitsCount() >= 2 || boss.getTimeTargetHuggingTicks() >= 50);
            }
            return true;
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            if (ctx.dist() >= 8.0D) {
                int w = 28;
                if (ctx.kitingTicks() > 25) w += 14;
                if (ctx.targetUsingItem()) w += 10;
                return w;
            }
            return ctx.recentMeleeHits() >= 2 ? 14 : 9;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            retreatMode = target != null && boss.distanceTo(target) < 4.5D;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 38.0F);
            if (t == 3 && target != null) {
                Vec3 start = boss.position();
                double sign = boss.getRandom().nextBoolean() ? 1.0D : -1.0D;
                double angle = retreatMode
                        ? sign * (24.0D + boss.getRandom().nextDouble() * 14.0D)
                        : sign * (42.0D + boss.getRandom().nextDouble() * 20.0D);
                double dist = retreatMode
                        ? (8.2D + boss.getRandom().nextDouble() * 1.6D)
                        : (3.0D + boss.getRandom().nextDouble() * 1.1D);
                Vec3 dest = boss.findSafeBlinkPos(target, dist, angle);
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.2F, 1.02F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, start.add(0, 1.3D, 0), boss.yBodyRot, 0.0F, 1.35F, EMERALD_COLOR, 14);
                for (int i = 0; i < 3; i++) {
                    Vec3 p = start.lerp(dest, i / 3.0D);
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, p, boss.yBodyRot, 0.0F, 1.0F,
                            i % 2 == 0 ? EMERALD_COLOR : FLAME_COLOR, 11);
                }
                boss.teleportTo(dest.x, dest.y, dest.z);
                faceTarget(boss, target, 180.0F);
                boss.broadcastVfx(VfxKind.DASH_BLINK, dest.add(0, 1.3D, 0), boss.yBodyRot, 0.0F, 1.35F, FLAME_COLOR, 14);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t != 10 || target == null) return null;
            var mgr = boss.getActionManager();
            double d = boss.distanceTo(target);

            if (retreatMode) {
                String[] rPool = {"p1_fire_barrage", "p1_crimson_judgement", "p1_grab_igni"};
                int[] rWeights = {d >= 5.5D ? 44 : 0, d >= 2.5D ? 36 : 0, (d >= 4.2D && d <= 13.5D) ? 20 : 0};
                return pickReadyP1Branch(boss, rPool, rWeights);
            }

            if (d <= 6.8D) {
                boolean blocking = target instanceof net.minecraft.world.entity.player.Player p && p.isBlocking();
                if (blocking && d <= 4.0D && mgr.isActionReady("p1_grab_behead")) return "p1_grab_behead";
                if (blocking && d <= 6.0D && mgr.isActionReady("p1_grab_kick")) return "p1_grab_kick";

                String[] pool = {"p1_gale_combo", "p1_heavy_cleave", "p1_delayed_slam", "p1_grab_kick", "p1_grab_behead", "p1_grab_igni"};
                int[] weights = {
                        32,
                        28,
                        16,
                        (d >= 1.5D && d <= 6.2D) ? 14 : 0,
                        d <= 4.2D ? 10 : 0,
                        d >= 4.2D ? 12 : 0
                };
                return pickReadyP1Branch(boss, pool, weights);
            }
            String[] fPool = {"p1_fire_barrage", "p1_crimson_judgement", "p1_grab_igni", "p1_quick_step"};
            int[] fWeights = {35, 30, d <= 13.5D ? 20 : 0, d <= 9.0D ? 20 : 0};
            return pickReadyP1Branch(boss, fPool, fWeights);
        }
    }

    @Nullable
    private static String pickReadyP1Branch(JicangguiEntity boss, String[] pool, int[] weights) {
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
    //  2. 肩扛重劈（命中/距离/举盾感知三向派生：快撩 / 慢砸 / 破盾断首投）
    // ------------------------------------------------------------------
    private static final class HeavyCleaveAction extends BossAction {
        private boolean hitTarget;

        HeavyCleaveAction() {
            super("p1_heavy_cleave", "p1_heavy_cleave", 32, 52, 0.0D, 6.0D, 20, 1, ActionCategory.MELEE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetBlocking()) w += 10; // 重劈自带破盾
            if (ctx.dist() > 4.4D && ctx.targetRadialSpeed() > 0.14D) w -= 8; // 少对着全速后撤的玩家挥空重劈
            return Math.max(4, w);
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            hitTarget = false;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 11) faceTarget(boss, target, 24.0F);
            if (t == 11) {
                lungeForward(boss, target, 1.8D, 0.65D, 1.05D, 0.14D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.25F, 0.95F);
            }
            if (t == 14) {
                Vec3 impact = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(2.8D));
                hitTarget = !HitboxHelper.hitOBB(boss, 2.6D, 1.45D, 3.0D, 2.5D,
                        13.0F, 0.75D, 0.25D, HitboxHelper.ElementTag.NONE, true).isEmpty();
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
            if (target == null) return null;
            double d = boss.distanceTo(target);
            var mgr = boss.getActionManager();

            // 挥空时较高概率取消追击（远距直接追，中距受节流约束不乱连消）
            if (t == 20 && !hitTarget && d > 5.0D) {
                if (d > 8.5D && mgr.isActionReady("p1_blink_step")) return "p1_blink_step";
                if (boss.getRandom().nextInt(100) < 60) {
                    if (d <= 16.5D && mgr.isActionReady("p1_blink_backslash")) return "p1_blink_backslash";
                    if (d <= 9.0D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step")) return "p1_quick_step";
                }
            }

            if (t == 22) {
                int roll = boss.getRandom().nextInt(100);
                // 玩家龟缩举盾且仍在近身，高概率直接变招断首处决
                boolean blocking = target instanceof net.minecraft.world.entity.player.Player p && p.isBlocking();
                if (blocking && d <= 3.9D && roll < 60 && mgr.isActionReady("p1_grab_behead")) {
                    return "p1_grab_behead";
                }
                // 近距保留流畅派生（快撩 / 慢砸 / 偶发侧滑），其余自然收招后立刻接下一招不发呆
                if (d <= 5.2D) {
                    if (roll < 30 && mgr.isActionReady("p1_drag_upcut")) return "p1_drag_upcut";
                    if (roll < 52 && mgr.isActionReady("p1_delayed_slam")) return "p1_delayed_slam";
                    if (roll < 64 && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step")) return "p1_quick_step";
                } else if (d <= 7.5D && (hitTarget || roll < 50)) {
                    if (mgr.isActionReady("p1_delayed_slam")) return "p1_delayed_slam";
                } else if (d > 6.5D && d <= 16.5D && roll < 50 && mgr.isActionReady("p1_blink_backslash")) {
                    return "p1_blink_backslash";
                }
            }
            // 未派生连招时，在节流允许下中等概率接小闪（远距高概率大闪追击杜绝发呆）
            if (t == 24) {
                if (d <= 9.5D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 45) {
                    return "p1_quick_step";
                }
                if (d > 8.5D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 85) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  3. 派生 A：拖地回撩（挑空快招）
    // ------------------------------------------------------------------
    private static final class DragUpcutAction extends BossAction {
        private boolean hitTarget;

        DragUpcutAction() {
            super("p1_drag_upcut", "p1_drag_upcut", 26, 35, 0.0D, 5.0D, 0, 1, ActionCategory.MELEE); // 仅派生触发
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            hitTarget = false;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 8) faceTarget(boss, target, 28.0F);
            if (t == 7) {
                lungeForward(boss, target, 1.6D, 0.55D, 0.95D, 0.08D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.2F, 1.15F);
            }
            if (t == 10) {
                hitTarget = !HitboxHelper.hitSector(boss, 4.8D, 75.0D, -0.5D, 3.6D,
                        11.0F, 0.55D, 0.68D, HitboxHelper.ElementTag.NONE, false).isEmpty();
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.4D, 0), boss.yBodyRot, 55.0F, 1.6F, EMERALD_COLOR, 12);
                boss.broadcastVfx(VfxKind.DEBRIS_CONE, boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(2.0D)),
                        boss.yBodyRot, 0.0F, 0.9F, 0, 16);
            }
            if (t == 15) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 18 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (hitTarget && d >= 1.5D && d <= 5.8D && mgr.isActionReady("p1_grab_kick") && boss.getRandom().nextInt(100) < 32) {
                    return "p1_grab_kick";
                }
                if (d > 7.5D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 80) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  4. 派生 B：慢刀延迟砸地（抓提前翻滚 + 破盾）
    // ------------------------------------------------------------------
    private static final class DelayedSlamAction extends BossAction {
        private boolean hitTarget;

        DelayedSlamAction() {
            super("p1_delayed_slam", "p1_delayed_slam", 42, 65, 0.0D, 6.8D, 14, 1, ActionCategory.MELEE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetBlocking()) w += 8;
            if (ctx.huggingTicks() > 40) w += 6;
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            hitTarget = false;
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
                lungeForward(boss, target, 1.8D, 0.65D, 1.15D, 0.12D);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.SWING_GREEN.get(), 1.35F, 0.82F);
            }
            if (t == 26) {
                Vec3 impact = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(2.6D));
                hitTarget = !HitboxHelper.hitRing(boss, impact, 0.0D, 4.8D, 3.0D,
                        16.0F, 1.05D, 0.48D, HitboxHelper.ElementTag.NONE, true).isEmpty();
                boss.playBossSound(JicangguiSounds.SLAM.get(), 1.4F, 0.88F);
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, impact, boss.yBodyRot, 0.0F, 5.2F, EMERALD_COLOR, 16);
                boss.broadcastVfx(VfxKind.DEBRIS_RING, impact, 0.0F, 0.0F, 1.7F, 0, 24);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, impact, 0.0F, 0.0F, 0.9F, 0, 12);
            }
            if (t == 31) boss.setSwordTrailActive(false);
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (target == null) return null;
            double d = boss.distanceTo(target);
            var mgr = boss.getActionManager();
            if (t == 32 && !hitTarget && d > 6.5D && boss.getRandom().nextInt(100) < 60) {
                if (d <= 16.5D && mgr.isActionReady("p1_blink_backslash")) return "p1_blink_backslash";
                if (mgr.isActionReady("p1_blink_step")) return "p1_blink_step";
            }
            if (t == 34) {
                if (d <= 9.5D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 35) {
                    return "p1_quick_step";
                }
                if (d > 8.0D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 80) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  5. 疾风三连斩（大横扫 → 反向斜斩 → 破空突刺，克制绕背 + 反贪刀派生）
    // ------------------------------------------------------------------
    private static final class GaleComboAction extends BossAction {
        GaleComboAction() {
            super("p1_gale_combo", "p1_gale_combo", 46, 64, 0.0D, 7.0D, 22, 1, ActionCategory.MELEE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            // 玩家绕侧/绕背时，240° 大横扫是最优解
            if (ctx.absAngleDeg() > 75.0D) w += 12;
            return w;
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 8 || (t >= 15 && t < 20) || (t >= 27 && t < 32)) {
                faceTarget(boss, target, 26.0F);
            }
            // Hit 1：右向左 240° 大范围横扫
            if (t == 8) {
                lungeForward(boss, target, 1.8D, 0.60D, 0.95D, 0.06D);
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
                lungeForward(boss, target, 1.8D, 0.65D, 1.00D, 0.08D);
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
                lungeForward(boss, target, 1.9D, 0.85D, 1.50D, 0.08D);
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

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 39 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 4.4D && boss.getRecentMeleeHitsCount() >= 2
                        && mgr.isActionReady("p1_guard_counter")
                        && boss.getRandom().nextInt(100) < 42) {
                    return "p1_guard_counter";
                }
                if (d <= 9.5D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step")
                        && boss.getRandom().nextInt(100) < 42) {
                    return "p1_quick_step";
                }
                if (d > 7.8D && mgr.isActionReady("p1_blink_step")
                        && boss.getRandom().nextInt(100) < 80) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  6. 瞬身绕背居合斩（专治喝药/拉弓/风筝：消失留残影 → 背后红毯 → 拔刀斩）
    // ------------------------------------------------------------------
    private static final class BlinkBackslashAction extends BossAction {
        BlinkBackslashAction() {
            super("p1_blink_backslash", "p1_blink_backslash", 36, 75, 4.5D, 18.0D, 18, 1, ActionCategory.MOBILITY);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetUsingItem()) w += 18; // 喝药/吃食物/拉弓高优先级突袭
            if (ctx.kitingTicks() > 35) w += 10;
            return w;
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
                lungeForward(boss, target, 1.8D, 0.80D, 1.35D, 0.08D);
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

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 27 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 5.8D && boss.getRandom().nextInt(100) < 55) {
                    String[] pool = {"p1_drag_upcut", "p1_heavy_cleave", "p1_quick_step"};
                    int[] w = {38, 32, mgr.isP1CancelReady() ? 30 : 0};
                    return pickReadyP1Branch(boss, pool, w);
                }
                if (d <= 9.0D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 42) {
                    return "p1_quick_step";
                }
                if (d > 8.0D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 80) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  7. 剑脊格挡反击（智能反贪刀：清残留受击、区分近战弹反与远程偏转突袭、先突进后判伤）
    // ------------------------------------------------------------------
    private static final class GuardCounterAction extends BossAction {
        private boolean meleeParried;
        private int riposteStep;
        private boolean rangedDeflected;

        GuardCounterAction() {
            super("p1_guard_counter", "p1_guard_counter", 34, 95, 0.0D, 4.8D, 6, 1, ActionCategory.COUNTER);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            // 玩家正在喝药/拉弓或已拉开距离时不傻站着架刀
            if (ctx.targetUsingItem() || ctx.dist() > 4.6D) return 0;
            if (ctx.recentMeleeHits() >= 2) return 34; // 强反制贴脸贪刀连砍
            if (ctx.recentMeleeHits() == 1 && ctx.dist() <= 3.8D) return 18;
            if (ctx.huggingTicks() > 50) return 12;
            return 4;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            meleeParried = false;
            riposteStep = 0;
            rangedDeflected = false;
            // 彻底清空起手前残留的受击记录，杜绝刚架刀就误触弹空气
            boss.clearCounterHurt();
            boss.playBossSound(JicangguiSounds.PARRY_STANCE.get(), 1.15F, 1.0F);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (!meleeParried) {
                faceTarget(boss, target, 28.0F);
                if (t >= 3 && t <= 18) {
                    boss.setGuardReduction(0.88F);
                    // ① 近战打中架刀：立刻弹刀闪光，进入 3-tick 先突进后判伤的强化反击
                    if (boss.consumeMeleeHurtForCounter()) {
                        meleeParried = true;
                        riposteStep = 1;
                        boss.setGuardReduction(0.0F);
                        faceTarget(boss, target, 180.0F);
                        boss.playBossSound(JicangguiSounds.PARRY_SUCCESS.get(), 1.4F, 1.05F);
                        Vec3 sparkPos = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(1.1D)).add(0, 1.8D, 0);
                        boss.broadcastVfx(VfxKind.PARRY_SPARK, sparkPos, boss.yBodyRot, 0.0F, 1.85F, 0xFFFFF8B8, 12);
                        return;
                    }
                    // ② 远程箭矢/法术打中架刀：只偏转格挡，绝不原地刺空气，随后通过分支瞬身惩罚远程
                    if (boss.consumeRangedHurtForCounter()) {
                        rangedDeflected = true;
                        boss.playBossSound(JicangguiSounds.PARRY_SUCCESS.get(), 1.25F, 1.25F);
                        Vec3 sparkPos = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(1.0D)).add(0, 1.8D, 0);
                        boss.broadcastVfx(VfxKind.PARRY_SPARK, sparkPos, boss.yBodyRot, 0.0F, 1.5F, 0xFFE8FFF8, 10);
                    }
                } else {
                    boss.setGuardReduction(0.0F);
                }

                // 未被近战触发时的常规收尾突刺（对齐动画 0.9s~1.1s 刺击帧，先突进再结算伤害）
                if (t == 18) {
                    boss.setSwordTrailActive(true);
                    lungeForward(boss, target, 1.65D, 0.65D, 1.20D, 0.08D);
                    boss.playBossSound(JicangguiSounds.THRUST.get(), 1.2F, 1.0F);
                }
                if (t == 19) {
                    lungeForward(boss, target, 1.65D, 0.45D, 0.95D, -100.0D);
                }
                if (t == 21) {
                    HitboxHelper.hitOBB(boss, 2.8D, 1.25D, 2.5D, 3.1D,
                            10.5F, 0.75D, 0.2D, HitboxHelper.ElementTag.NONE, false);
                    boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.55D, 0), boss.yBodyRot, 0.0F, 1.5F, EMERALD_COLOR, 10);
                }
                if (t == 27) boss.setSwordTrailActive(false);
                return;
            }

            // 弹刀反击阶段：先完成 2 tick 真实位移拉近，第 3 tick 精准结算强化突刺 OBB（不再同帧空刺或粗暴跳帧）
            boss.setGuardReduction(0.0F);
            if (riposteStep == 1) {
                faceTarget(boss, target, 180.0F);
                boss.setSwordTrailActive(true);
                boss.playBossSound(JicangguiSounds.THRUST.get(), 1.35F, 1.15F);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 10);
                lungeForward(boss, target, 1.55D, 0.95D, 1.55D, 0.10D);
            } else if (riposteStep == 2) {
                faceTarget(boss, target, 32.0F);
                lungeForward(boss, target, 1.55D, 0.70D, 1.20D, -100.0D);
            } else if (riposteStep == 3) {
                HitboxHelper.hitOBB(boss, 2.8D, 1.45D, 2.8D, 3.3D,
                        15.5F, 1.25D, 0.35D, HitboxHelper.ElementTag.NONE, true);
                boss.broadcastVfx(VfxKind.SLASH_ARC_EMERALD, boss.position().add(0, 1.6D, 0), boss.yBodyRot, -8.0F, 2.0F, EMERALD_COLOR, 12);
                boss.broadcastVfx(VfxKind.SHOCKWAVE_RING,
                        boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(3.0D)),
                        boss.yBodyRot, 0.0F, 3.2F, EMERALD_COLOR, 12);
                boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.8F, 0, 9);
            } else if (riposteStep == 6) {
                boss.setSwordTrailActive(false);
            } else if (riposteStep >= 10) {
                finishEarly();
            }
            riposteStep++;
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (target == null) return null;
            double d = boss.distanceTo(target);
            var mgr = boss.getActionManager();
            // 偏转远程弹射物后，如果目标在 4.5 格外，直接取消架刀瞬身惩罚远程玩家
            if (rangedDeflected && !meleeParried) {
                if (d >= 4.5D && d <= 18.0D && mgr.isActionReady("p1_blink_backslash")) {
                    return "p1_blink_backslash";
                }
                if (d >= 4.2D && d <= 13.5D && mgr.isActionReady("p1_grab_igni")) {
                    return "p1_grab_igni";
                }
                if (d >= 4.5D && mgr.isActionReady("p1_blink_step")) {
                    return "p1_blink_step";
                }
            }
            // 架刀期间若玩家后撤拉开或开始喝药/拉弓，立刻取消防御变招追击，绝不傻站刺空气
            if (!meleeParried && t >= 8 && t <= 16 && (d > 6.2D || target.isUsingItem())) {
                boss.setGuardReduction(0.0F);
                if (d <= 18.0D && mgr.isActionReady("p1_blink_backslash")) return "p1_blink_backslash";
                if (d >= 4.2D && d <= 13.5D && mgr.isActionReady("p1_grab_igni")) return "p1_grab_igni";
                if (d <= 9.0D && mgr.isActionReady("p1_quick_step")) return "p1_quick_step";
                if (mgr.isActionReady("p1_blink_step")) return "p1_blink_step";
            }
            if (!meleeParried && t == 27) {
                if (d <= 9.5D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 42) {
                    return "p1_quick_step";
                }
                if (d > 8.0D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 80) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  8. 火手连珠弹幕·弧羽三变（横扫展翼弧 → 腾空钳形俯冲 → 蓄力五瓣精准高抛陨炎阵）
    // ------------------------------------------------------------------
    private static final class FireBarrageAction extends BossAction {
        private Vec3 wave1AimSpot;
        private Vec3 wave2AimSpot;

        FireBarrageAction() {
            super("p1_fire_barrage", "p1_fire_barrage", 34, 76, 5.5D, 26.0D, 18, 1, ActionCategory.RANGED_ZONE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.kitingTicks() > 30 || ctx.dist() > 10.0D) w += 12;
            if (ctx.targetUsingItem()) w += 8;
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            wave1AimSpot = null;
            wave2AimSpot = null;
            faceTarget(boss, target, 180.0F);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (target == null) return;

            // 第一段（T=5..9）：起手先将身体朝向精准对准预判靶点，再基于同一朝向生成出手弧与飞弹轨迹
            if (t >= 5 && t <= 9) {
                int idx = t - 5;
                if (idx == 0) {
                    Vec3 lead = clampHorizontalLead(boss.getMeasuredTargetVelocity(), 4.5D, 1.8D);
                    wave1AimSpot = target.position().add(lead).add(0.0D, 1.05D, 0.0D);
                    boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.08F, 1.04F);
                }
                Vec3 aimSpot = wave1AimSpot != null ? wave1AimSpot : target.position().add(0.0D, 1.05D, 0.0D);
                facePoint(boss, aimSpot, 180.0F);
                Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                Vec3 right = HitboxHelper.horizontalRight(fwd);

                if (idx % 2 == 0) {
                    boss.playBossSound(JicangguiSounds.THROW_DART.get(), 0.90F, 0.92F + idx * 0.04F);
                }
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
                return;
            }

            // 第二段（T=13 & T=15）：腾空高举下劈前同步刷新朝向并对齐落点
            if (t == 13 || t == 15) {
                boolean outer = (t == 13);
                if (outer) {
                    Vec3 lead = clampHorizontalLead(boss.getMeasuredTargetVelocity(), 5.0D, 2.0D);
                    wave2AimSpot = target.position().add(lead).add(0.0D, 1.00D, 0.0D);
                    boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.15F, 1.16F);
                }
                Vec3 aimSpot = wave2AimSpot != null ? wave2AimSpot : target.position().add(0.0D, 1.00D, 0.0D);
                facePoint(boss, aimSpot, 180.0F);
                Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                Vec3 right = HitboxHelper.horizontalRight(fwd);

                if (outer) {
                    Vec3 highHand = boss.position().add(fwd.scale(0.75D)).add(right.scale(0.22D)).add(0.0D, 2.88D, 0.0D);
                    boss.broadcastVfx(VfxKind.PHASE_TRANS_IGNITE, highHand, boss.yBodyRot, 0.0F, 0.90F, FLAME_COLOR, 10);
                }
                boss.playBossSound(JicangguiSounds.THROW_DART.get(), 0.96F, outer ? 1.05F : 1.14F);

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
                return;
            }

            // 第三段重投（T=22）：先用服务端实测速度算预判中心并立即正对之，确保身体与五瓣火球 100% 同轴
            if (t == 22) {
                Vec3 lead = clampHorizontalLead(boss.getMeasuredTargetVelocity(), 6.5D, 2.4D);
                Vec3 centerRaw = target.position().add(lead);
                facePoint(boss, centerRaw, 180.0F);
                Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                Vec3 right = HitboxHelper.horizontalRight(fwd);

                boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.22F, 0.88F);
                boss.playBossSound(JicangguiSounds.THROW_DART.get(), 1.12F, 0.82F);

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
                float gravity = 0.050F;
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
                return;
            }

            faceTarget(boss, target, 36.0F);
            // 第三段蓄力（T=19）：大扭腰拉弓聚火，右手星芒预警
            if (t == 19) {
                Vec3 right = HitboxHelper.horizontalRight(HitboxHelper.horizontalForward(boss.yBodyRot));
                Vec3 chargePos = boss.position().add(right.scale(0.88D)).add(0.0D, 1.98D, 0.0D);
                boss.broadcastVfx(VfxKind.PARRY_SPARK, chargePos, boss.yBodyRot, 0.0F, 1.45F, 0xFFFFB84D, 10);
                boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 0.78F, 1.24F);
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 28 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 6.2D && mgr.isActionReady("p1_gale_combo") && boss.getRandom().nextInt(100) < 38) {
                    return "p1_gale_combo";
                }
                if (d <= 9.5D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 42) {
                    return "p1_quick_step";
                }
                if (d > 8.5D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 75) {
                    return "p1_blink_step";
                }
            }
            return null;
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
            super("p1_crimson_judgement", "p1_crimson_judgement", 54, 96, 2.5D, 24.0D, 18, 1, ActionCategory.RANGED_ZONE);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.dist() > 7.5D) w += 6;
            if (ctx.absAngleDeg() > 80.0D) w += 6;
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            int last = boss.getLastCrimsonPattern();
            double d = target != null ? boss.distanceTo(target) : 8.0D;
            // 按距离智能选阵，并禁止连续重复同一种几何红区
            int preferred;
            if (d >= 4.8D && d <= 10.5D && last != 2 && boss.getRandom().nextInt(100) < 55) {
                preferred = 2; // 玩家处于中距外环区，铺外圈红环逼其近身
            } else if (d < 5.0D && last != 1 && boss.getRandom().nextInt(100) < 60) {
                preferred = 1; // 贴身铺交叉十字烈焰逼退
            } else {
                preferred = boss.getRandom().nextInt(3);
                if (preferred == last) {
                    preferred = (preferred + 1 + boss.getRandom().nextInt(2)) % 3;
                }
            }
            pattern = preferred;
            boss.setLastCrimsonPattern(pattern);
            boss.playBossSound(JicangguiSounds.ZONE_TELEGRAPH.get(), 1.35F, 1.0F);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            faceTarget(boss, target, 18.0F);
            if (target == null) return;

            if (pattern == 0) {
                // 模式 A：玩家走位路径连续铺设 4 个圆形红色法阵爆破圈（基于服务端实测速度预判）
                if (t == 8 || t == 14 || t == 20 || t == 26) {
                    Vec3 velLead = clampHorizontalLead(boss.getMeasuredTargetVelocity(), 8.5D, 3.2D);
                    Vec3 lead = target.position().add(velLead);
                    double ox = (boss.getRandom().nextDouble() - 0.5D) * 1.8D;
                    double oz = (boss.getRandom().nextDouble() - 0.5D) * 1.8D;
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

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t == 40 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 6.0D && mgr.isActionReady("p1_heavy_cleave") && boss.getRandom().nextInt(100) < 32) {
                    return "p1_heavy_cleave";
                }
                if (d <= 9.0D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 38) {
                    return "p1_quick_step";
                }
                if (d > 8.5D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 75) {
                    return "p1_blink_step";
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------
    //  10. 投技①：《瞬身掐脖喷火 / 赤炎焚面》
    // ------------------------------------------------------------------
    private static final class GrabIgniAction extends BossAction {
        private boolean grabbed;
        private Vec3 throwLandSpot;

        GrabIgniAction() {
            super("p1_grab_igni", "p1_grab_igni", 58, 135, 4.2D, 13.5D, 15, 1, ActionCategory.GRAB);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetBlocking()) w += 10;
            if (ctx.targetUsingItem()) w += 12;
            return w;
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
                // T=20..38：贴脸高频喷火（提前在 T=38 收火并缩短末段喷焰时长，为 T=41..46 的蓄力松手右甩清出干净第一人称视野）
                if (t == 20) {
                    boss.playBossSound(JicangguiSounds.FLAME_JET.get(), 1.45F, 1.0F);
                }
                if (t >= 20 && t <= 38) {
                    Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                    Vec3 right = HitboxHelper.horizontalRight(fwd);
                    // 从 Boss 火焰右手掌心（对齐掐脖位置）直接贯穿玩家胸面部喷射，并包裹全身火涡
                    Vec3 jetOrigin = boss.position().add(fwd.scale(0.68D)).add(right.scale(0.16D)).add(0.0D, 2.36D, 0.0D);
                    LivingEntity v = boss.getGrabController().getGrabbedTarget();
                    float jetYaw = boss.yBodyRot;
                    float jetPitch = -4.0F;
                    if (v != null) {
                        Vec3 aim = v.position().add(0.0D, v.getBbHeight() * 0.56D, 0.0D).subtract(jetOrigin);
                        double horiz = Math.hypot(aim.x, aim.z);
                        if (horiz > 0.05D) {
                            jetYaw = (float) (Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90.0D);
                            jetPitch = (float) (-Math.toDegrees(Math.atan2(aim.y, horiz)));
                        }
                    }
                    if (t % 2 == 0) {
                        int jetDur = t >= 36 ? 5 : 9;
                        boss.broadcastVfx(VfxKind.IGNI_FLAME_JET, jetOrigin, jetYaw, jetPitch, 1.18F, FLAME_COLOR, jetDur);
                    }
                    if (t % 5 == 0 && v != null) {
                        int burstDur = t >= 35 ? 5 : 9;
                        HitboxHelper.applyHit(boss, v, 4.0F, 0.0D, 0.0D, HitboxHelper.ElementTag.FIRE, true);
                        boss.broadcastVfx(VfxKind.FIRE_MORTAR_BURST, v.position().add(0.0D, v.getBbHeight() * 0.48D, 0.0D),
                                boss.yBodyRot, 0.0F, 1.05F, FLAME_COLOR, burstDur);
                        boss.broadcastVfx(VfxKind.CAMERA_SHAKE, jetOrigin, 0.0F, 0.0F, 0.45F, 0, 5);
                    }
                }
                // T=46：随右臂挥甩轨迹向右前方狠狠松手甩飞，并在真实右前落点追击延迟火柱！
                if (t == 46) {
                    LivingEntity v = boss.getGrabController().getGrabbedTarget();
                    boss.getGrabController().releaseGrab();
                    if (v != null) {
                        Vec3 fwd = HitboxHelper.horizontalForward(boss.yBodyRot);
                        Vec3 right = HitboxHelper.horizontalRight(fwd);
                        Vec3 flingDir = fwd.scale(0.72D).add(right.scale(0.69D)).normalize();
                        HitboxHelper.applyHit(boss, v, 6.0F, 0.0D, 0.0D, HitboxHelper.ElementTag.FIRE, true);
                        v.setDeltaMovement(flingDir.x * 1.75D, Math.max(v.getDeltaMovement().y, 0.44D), flingDir.z * 1.75D);
                        v.hurtMarked = true;
                        Vec3 land = boss.position().add(flingDir.scale(7.2D));
                        throwLandSpot = new Vec3(land.x, boss.findSurfaceY(land.x, boss.getY(), land.z), land.z);
                        boss.broadcastTelegraph(TelegraphZonePayload.Shape.CIRCLE, throwLandSpot, 0.0F, 3.4F, 1.2F, 16, CRIMSON_WARN);
                        boss.level().addFreshEntity(DelayedHazardEntity.createFlamePillar(boss.level(), boss, throwLandSpot, 16, 3.4F, 11.0F));
                        boss.playBossSound(JicangguiSounds.ARM_SWING.get(), 1.35F, 0.85F);
                        boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.8F, 0, 10);
                    }
                }
            }
        }

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            // 保留 T=46..53 完整松手右甩收势，仅末尾 T=54 且目标已被甩极远时顺势大闪追进防发呆
            if (grabbed && t == 54 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d > 9.0D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 70) {
                    return "p1_blink_step";
                }
            }
            return null;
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
            super("p1_grab_kick", "p1_grab_kick", 48, 125, 1.5D, 6.2D, 15, 1, ActionCategory.GRAB);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetBlocking()) w += 10;
            if (ctx.dist() >= 2.2D && ctx.dist() <= 5.4D) w += 4;
            return w;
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
            if (t < 9) faceTarget(boss, target, 32.0F);

            // T=9..13：对齐动画 0.45s~0.75s 伸手突抓，改为带离地微跃与阻力补偿的多帧滑步疾冲（彻底杜绝原地抓空）
            if (!grabbed && t == 9) {
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.2F, 1.12F);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, FLAME_COLOR, 11);
                if (target != null && boss.distanceTo(target) > 5.4D) {
                    // 前摇期间若玩家高速拉开过远，短距残影瞬步贴近至 2.7 格后再扑抓
                    Vec3 start = boss.position();
                    Vec3 close = boss.findSafeBlinkPos(target, 2.7D, 0.0D);
                    boss.broadcastVfx(VfxKind.DASH_BLINK, start.add(0, 1.2D, 0), boss.yBodyRot, 0.0F, 1.15F, FLAME_COLOR, 10);
                    boss.teleportTo(close.x, close.y, close.z);
                    faceTarget(boss, target, 180.0F);
                    lungeForward(boss, target, 1.35D, 0.60D, 1.05D, 0.12D);
                } else {
                    faceTarget(boss, target, 24.0F);
                    lungeForward(boss, target, 1.35D, 0.72D, 1.48D, 0.14D);
                }
            }
            if (!grabbed && t >= 10 && t <= 13) {
                // T=10 轻度修正方向，T=11 起锁死直线方向以便玩家侧闪公平躲避
                if (t == 10) faceTarget(boss, target, 14.0F);
                if (t == 11) {
                    boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, EMERALD_COLOR, 9);
                }
                lungeForward(boss, target, 1.40D, 0.48D, 1.25D, -100.0D);
            }

            if (!grabbed && t >= 11 && t <= 16) {
                LivingEntity victim = HitboxHelper.findGrabTarget(boss, 1.85D, 1.35D, 1.75D, 2.5D);
                if (victim != null && boss.getGrabController().startGrab(victim, GrabController.GrabPose.CHOKE_KICK, 14)) {
                    grabbed = true;
                    kickedVictimUuid = victim.getUUID();
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.playBossSound(JicangguiSounds.GRAB_HIT.get(), 1.3F, 1.08F);
                }
            }
            if (t == 18 && !grabbed) {
                boss.setDeltaMovement(boss.getDeltaMovement().scale(0.35D));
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

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (grabbed && t == 42 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 9.5D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 35) {
                    return "p1_quick_step";
                }
                if (d > 8.5D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 75) {
                    return "p1_blink_step";
                }
            }
            return null;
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
            super("p1_grab_behead", "p1_grab_behead", 56, 145, 0.0D, 4.2D, 14, 1, ActionCategory.GRAB);
        }

        @Override
        public int computeDynamicWeight(JicangguiEntity boss, LivingEntity target, CombatContext ctx) {
            int w = weight;
            if (ctx.targetBlocking()) w += 14; // 近身破盾处决王牌
            if (ctx.huggingTicks() > 35) w += 6;
            return w;
        }

        @Override
        protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
            grabbed = false;
            boss.playBossSound(JicangguiSounds.GRAB_WARN.get(), 1.45F, 0.9F);
            boss.broadcastVfx(VfxKind.GRAB_WARN_SPARK, boss.position().add(0, 2.1D, 0), boss.yBodyRot, 0.0F, 2.3F, CRIMSON_WARN, 16);
        }

        @Override
        protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (t < 9) faceTarget(boss, target, 30.0F);

            // T=9..12：近身重踏爆发突步（带离地小跨步摆脱地面摩擦，自动在 1.35 格急停防穿身）
            if (!grabbed && t == 9) {
                faceTarget(boss, target, 22.0F);
                boss.playBossSound(JicangguiSounds.DASH.get(), 1.15F, 0.95F);
                boss.broadcastVfx(VfxKind.GEO_AFTERIMAGE, boss.position(), boss.yBodyRot, 0.0F, 1.0F, CRIMSON_WARN, 10);
                lungeForward(boss, target, 1.35D, 0.65D, 1.28D, 0.11D);
            }
            if (!grabbed && t >= 10 && t <= 12) {
                if (t == 10) faceTarget(boss, target, 12.0F);
                lungeForward(boss, target, 1.35D, 0.42D, 1.05D, -100.0D);
            }

            if (!grabbed && t >= 11 && t <= 16) {
                LivingEntity victim = HitboxHelper.findGrabTarget(boss, 1.80D, 1.35D, 1.75D, 2.5D);
                if (victim != null && boss.getGrabController().startGrab(victim, GrabController.GrabPose.BEHEAD_EXECUTION, 30)) {
                    grabbed = true;
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.playBossSound(JicangguiSounds.GRAB_HIT.get(), 1.4F, 0.92F);
                }
            }
            if (t == 18 && !grabbed) {
                boss.setDeltaMovement(boss.getDeltaMovement().scale(0.35D));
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

        @Nullable
        @Override
        public String tryBranchNextAction(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
            if (grabbed && t == 48 && target != null) {
                double d = boss.distanceTo(target);
                var mgr = boss.getActionManager();
                if (d <= 9.0D && mgr.isP1CancelReady() && mgr.isActionReady("p1_quick_step") && boss.getRandom().nextInt(100) < 30) {
                    return "p1_quick_step";
                }
                if (d > 8.5D && mgr.isActionReady("p1_blink_step") && boss.getRandom().nextInt(100) < 75) {
                    return "p1_blink_step";
                }
            }
            return null;
        }

        @Override
        protected void onStop(JicangguiEntity boss, boolean interrupted) {
            if (interrupted) boss.getGrabController().releaseGrab();
        }
    }
}

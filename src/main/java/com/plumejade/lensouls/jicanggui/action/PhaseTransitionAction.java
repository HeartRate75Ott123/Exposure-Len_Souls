package com.plumejade.lensouls.jicanggui.action;

import com.plumejade.lensouls.jicanggui.combat.BossAction;
import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * 50% HP 锁血无敌转阶段演出（60 tick）：
 * <ul>
 *   <li>T=0~10：释放击退震波清场 + 震起环形假方块；</li>
 *   <li>T=14~34：火焰右手沿绿巨剑护手向剑尖抹擦，烈焰涌入剑身；</li>
 *   <li>T=35：爆发临界！贴图与发光层切至 Stage 2（熔岩火剑 + 极光冰手），冰火双环爆裂 + 强震屏；</li>
 *   <li>T=42~48：巨剑首次 2.2x 放大凌空挥舞示威，进入二阶段！</li>
 * </ul>
 */
public final class PhaseTransitionAction extends BossAction {

    public PhaseTransitionAction() {
        super("phase_trans_1_to_2", "phase_trans_1_to_2", 60, 0, 0.0D, 999.0D, 0, 0, ActionCategory.TRANSITION);
    }

    @Override
    protected void onStart(JicangguiEntity boss, @Nullable LivingEntity target) {
        boss.setDeltaMovement(Vec3.ZERO);
        boss.setSwordTrailActive(false);
    }

    @Override
    protected void onTick(JicangguiEntity boss, @Nullable LivingEntity target, int t) {
        boss.setDeltaMovement(0.0D, boss.getDeltaMovement().y, 0.0D);
        faceTarget(boss, target, 10.0F);

        if (t == 6) {
            boss.playBossSound(JicangguiSounds.SLAM.get(), 1.3F, 0.85F);
            HitboxHelper.hitRing(boss, boss.position(), 0.0D, 6.5D, 3.5D,
                    4.0F, 1.45D, 0.45D, HitboxHelper.ElementTag.NONE, true);
            boss.broadcastVfx(VfxKind.SHOCKWAVE_RING, boss.position(), boss.yBodyRot, 0.0F, 6.5F, 0xFFE8FFF2, 18);
            boss.broadcastVfx(VfxKind.DEBRIS_RING, boss.position(), 0.0F, 0.0F, 1.4F, 0, 22);
            boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 0.7F, 0, 12);
        }

        // 右手燃火沿剑身抹擦
        if (t == 15) {
            boss.playBossSound(JicangguiSounds.FLAME_JET.get(), 1.15F, 1.05F);
        }
        if (t >= 15 && t <= 33 && t % 3 == 0) {
            Vec3 p = boss.position().add(HitboxHelper.horizontalForward(boss.yBodyRot).scale(1.1D)).add(0, 1.85D, 0);
            boss.broadcastVfx(VfxKind.PHASE_TRANS_IGNITE, p, boss.yBodyRot, 0.0F, 1.25F, 0xFFFF6E10, 12);
        }

        // T=35：爆发临界点 —— 切换至 Stage 2（火刀 × 冰手）
        if (t == 35) {
            boss.setPhase(2);
            boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.5F, 0.8F);
            boss.playBossSound(JicangguiSounds.ICE_SPIKE_WAVE.get(), 1.25F, 1.15F);
            HitboxHelper.hitRing(boss, boss.position(), 0.0D, 8.5D, 4.0D,
                    8.0F, 1.65D, 0.55D, HitboxHelper.ElementTag.FIRE, true);
            boss.broadcastVfx(VfxKind.PHASE_TRANS_BURST, boss.position(), boss.yBodyRot, 0.0F, 8.5F, 0xFFFF5A08, 30);
            boss.broadcastVfx(VfxKind.FROST_RING, boss.position(), boss.yBodyRot, 0.0F, 6.0F, 0xFF5CF4FF, 24);
            boss.broadcastVfx(VfxKind.DEBRIS_RING, boss.position(), 0.0F, 0.0F, 2.0F, 0, 26);
            boss.broadcastVfx(VfxKind.CAMERA_SHAKE, boss.position(), 0.0F, 0.0F, 1.35F, 0, 20);
        }

        // T=41..47：熔岩巨剑 2.2x 凌空甩剑示威
        if (t == 41) {
            boss.setSwordTrailActive(true);
            boss.playBossSound(JicangguiSounds.SWING_FLAME.get(), 1.35F, 0.92F);
        }
        if (t == 44) {
            boss.broadcastVfx(VfxKind.SLASH_ARC_MAGMA, boss.position().add(0, 1.6D, 0), boss.yBodyRot, 0.0F, 2.1F, 0xFFFF5208, 14);
        }
        if (t == 49) {
            boss.setSwordTrailActive(false);
        }
    }

    @Override
    protected void onStop(JicangguiEntity boss, boolean interrupted) {
        boss.finishPhaseTransition();
    }
}

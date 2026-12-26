package com.plumejade.lensouls.client.fx;

import net.minecraft.world.phys.Vec3;

/**
 * 夺魂索命屏幕后处理：柔和墨翠/淡紫暗角呼吸 + 从断脉胸口扩散的一圈丝滑涟漪。
 * <p>
 * 与 {@link SoulSeverRenderer} 的「锁魂 → 断脉 → 剥离」节奏对齐：
 * <ul>
 *   <li>仅在前 0.16s 锁魂期跟随目标胸口，断脉后锁定世界坐标扩散，避免目标移动时屏幕涟漪跟着抽跳；</li>
 *   <li>淡入与淡出均采用平滑包络，配合 {@code screen_fx.fsh} 低频呼吸暗角，无抽闪、不糊眼。</li>
 * </ul>
 */
public final class SoulSeverScreenFx implements ScreenFxEffect {

    private static final float SUCCESS_DURATION = 1.12F;
    private static final float FAIL_DURATION = 0.58F;
    private static final float LOCK_FOLLOW_TIME = 0.16F;

    private final int targetId;
    private Vec3 targetPos;
    private final float height;
    private final boolean success;
    private float t;

    public SoulSeverScreenFx(int targetId, Vec3 targetPos, float height, boolean success) {
        this.targetId = targetId;
        this.targetPos = targetPos;
        this.height = Math.max(0.9F, height);
        this.success = success;
    }

    private float duration() {
        return success ? SUCCESS_DURATION : FAIL_DURATION;
    }

    @Override
    public boolean update(float dt) {
        t += dt;
        return t < duration();
    }

    @Override
    public void apply(ScreenFxManager.State s) {
        float dur = duration();
        float u = Math.min(1.0F, t / dur);

        // 平滑双段包络：柔顺入场、缓慢褪去
        float env = smoothstep(0.0F, 0.16F, u) * (1.0F - smoothstep(0.42F, 1.0F, u));
        float tintStrength = success ? 0.17F : 0.11F;
        s.addTint(success ? 0.12F : 0.48F, success ? 0.62F : 0.30F,
                success ? 0.50F : 0.72F, tintStrength * env);

        // 仅锁魂前段跟随实体，断脉后锁定坐标，防止屏幕涟漪随目标抖动
        if (t <= LOCK_FOLLOW_TIME) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            var target = level == null ? null : level.getEntity(targetId);
            if (target != null && target.isAlive()) {
                targetPos = WorldFx.position(target);
            }
        }

        // 成功：断脉瞬间（0.10s）向外推出一圈柔和苍翠光学涟漪；失败：极轻短促紫圈
        float rippleStart = success ? 0.08F : 0.0F;
        float rippleSpan = success ? 0.68F : 0.46F;
        if (t >= rippleStart && t < rippleStart + rippleSpan) {
            float ru = (t - rippleStart) / rippleSpan;
            float rEase = 1.0F - (1.0F - ru) * (1.0F - ru);
            float rEnv = smoothstep(0.0F, 0.12F, ru) * (1.0F - smoothstep(0.30F, 1.0F, ru));
            Vec3 chest = targetPos.add(0.0, height * 0.54, 0.0);
            float[] p = ScreenProjector.project(chest);
            if (p[2] > 0.5F && rEnv > 0.005F) {
                s.rippleX = p[0];
                s.rippleY = p[1];
                s.rippleRadius = 0.03F + rEase * (success ? 0.40F : 0.24F);
                s.rippleStrength = rEnv * (success ? 0.28F : 0.15F);
                s.rippleR = success ? 0.34F : 0.68F;
                s.rippleG = success ? 0.94F : 0.48F;
                s.rippleB = success ? 0.74F : 0.92F;
            }
        }

        // 断脉瞬间极克制柔闪（淡入快、柔和回落，不刺眼）
        if (success && t >= 0.08F && t < 0.30F) {
            float fu = (t - 0.08F) / 0.22F;
            float f = smoothstep(0.0F, 0.28F, fu) * (1.0F - smoothstep(0.28F, 1.0F, fu)) * 0.09F;
            s.flashR = 0.42F;
            s.flashG = 0.96F;
            s.flashB = 0.78F;
            s.flash = Math.max(s.flash, f);
        }
    }

    private static float smoothstep(float e0, float e1, float x) {
        float v = Math.max(0.0F, Math.min(1.0F, (x - e0) / Math.max(1.0E-5F, e1 - e0)));
        return v * v * (3.0F - 2.0F * v);
    }
}

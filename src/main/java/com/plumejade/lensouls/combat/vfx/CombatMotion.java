package com.plumejade.lensouls.combat.vfx;

import net.minecraft.util.Mth;

/** 动画只读战斗状态。时间归一化后，起止速度均为零。 */
public final class CombatMotion {
    private CombatMotion() {}

    public static float ease(float phase) {
        float t = Mth.clamp(phase, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    public static float approach(float current, boolean show, float dt, float enter, float exit) {
        return Mth.clamp(current + (show ? dt / enter : -dt / exit), 0f, 1f);
    }
}

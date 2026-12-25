package com.plumejade.lensouls.ncorp.client.fx;

import com.plumejade.lensouls.client.fx.ScreenFxEffect;
import com.plumejade.lensouls.client.fx.ScreenFxManager;

/**
 * 右键经验罐头进维前的渐强全向模糊过渡（与 {@code PhotoShotScreenFx} 叠加）。
 * 1.45s 内的峰值正好覆盖服务端 ~24 tick (1.2s) 传送帧。
 */
public final class CanEntryScreenFx implements ScreenFxEffect {
    private static final float DURATION = 1.65F;
    private float t;

    @Override
    public boolean update(float dt) {
        t += dt;
        return t < DURATION;
    }

    @Override
    public void apply(ScreenFxManager.State s) {
        float u = Math.min(1.0F, t / DURATION);
        float rise = sstep(0.18F, 0.72F, u);
        float fall = 1.0F - sstep(0.82F, 1.0F, u);
        float blur = rise * fall;
        s.fadeBlur = Math.max(s.fadeBlur, blur);
        s.chroma = Math.max(s.chroma, blur * 0.45F);
        float redFlash = sstep(0.55F, 0.74F, u) * (1.0F - sstep(0.76F, 0.96F, u)) * 0.65F;
        if (redFlash > s.flash) {
            s.flashR = 0.24F;
            s.flashG = 0.02F;
            s.flashB = 0.04F;
            s.flash = redFlash;
        }
    }

    private static float sstep(float e0, float e1, float x) {
        float v = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return v * v * (3.0F - 2.0F * v);
    }
}

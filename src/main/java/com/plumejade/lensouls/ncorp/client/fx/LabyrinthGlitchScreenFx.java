package com.plumejade.lensouls.ncorp.client.fx;

import com.plumejade.lensouls.client.fx.ScreenFxEffect;
import com.plumejade.lensouls.client.fx.ScreenFxManager;

/**
 * 血腥长廊 / 对话抽搐 / 经验错位换位时触发的短促 Glitch 故障屏效。
 */
public final class LabyrinthGlitchScreenFx implements ScreenFxEffect {
    private final float duration;
    private final float peakStrength;
    private float t;

    public LabyrinthGlitchScreenFx(float duration, float peakStrength) {
        this.duration = Math.max(0.08F, duration);
        this.peakStrength = Math.max(0.05F, Math.min(1.0F, peakStrength));
    }

    @Override
    public boolean update(float dt) {
        t += dt;
        return t < duration;
    }

    @Override
    public void apply(ScreenFxManager.State s) {
        float u = Math.min(1.0F, t / duration);
        float env = sstep(0.0F, 0.12F, u) * (1.0F - sstep(0.68F, 1.0F, u));
        // 带一点脉冲撕裂抖动
        float pulse = 0.72F + 0.28F * (float) Math.abs(Math.sin(t * 42.0F));
        s.glitch = Math.max(s.glitch, env * pulse * peakStrength);
    }

    private static float sstep(float e0, float e1, float x) {
        float v = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return v * v * (3.0F - 2.0F * v);
    }
}

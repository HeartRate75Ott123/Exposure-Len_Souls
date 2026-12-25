package com.plumejade.lensouls.ncorp.client.fx;

import com.plumejade.lensouls.client.fx.ScreenFxEffect;
import com.plumejade.lensouls.client.fx.ScreenFxManager;

/**
 * 进入「镜像迷宫」后的自定义类反胃波纹扭曲（纯 GLSL 后处理，绝不挂原版反胃药水 Effect）。
 */
public final class LabyrinthNauseaScreenFx implements ScreenFxEffect {
    private static final float DURATION = 3.15F;
    private float t;

    @Override
    public boolean update(float dt) {
        t += dt;
        return t < DURATION;
    }

    @Override
    public void apply(ScreenFxManager.State s) {
        float u = Math.min(1.0F, t / DURATION);
        float fadeIn = sstep(0.0F, 0.14F, u);
        float fadeOut = 1.0F - sstep(0.45F, 1.0F, u);
        float amp = fadeIn * fadeOut * fadeOut;
        s.nauseaWarp = Math.max(s.nauseaWarp, amp * 0.95F);
        s.chroma = Math.max(s.chroma, amp * 0.35F);
    }

    private static float sstep(float e0, float e1, float x) {
        float v = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return v * v * (3.0F - 2.0F * v);
    }
}

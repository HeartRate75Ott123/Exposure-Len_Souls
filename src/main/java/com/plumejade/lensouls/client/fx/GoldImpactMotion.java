package com.plumejade.lensouls.client.fx;

/** 黄削韧的时间轴，单位为秒。镜头先反顶，在核心释放时到达峰值。 */
final class GoldImpactMotion {
    static final float RELEASE = 0.070F;
    static final float INNER_DELAY = 0.025F;
    static final float END = 0.550F;
    static final float SHAKE_START = 0.035F;
    static final float SHAKE_DURATION = 0.260F;

    private GoldImpactMotion() {}

    private static float between(float t, float start, float end, float from, float to) {
        float u = Math.clamp((t - start) / (end - start), 0F, 1F);
        return from + (to - from) * u * u * (3F - 2F * u);
    }

    static float core(float t) {
        if (t < RELEASE) return between(t, 0F, 0.045F, 1F, 0.72F);
        if (t < 0.115F) return between(t, RELEASE, 0.115F, 0.72F, 1.28F);
        if (t < 0.175F) return between(t, 0.115F, 0.175F, 1.28F, 0.94F);
        if (t < 0.240F) return between(t, 0.175F, 0.240F, 0.94F, 1.03F);
        return between(t, 0.240F, 0.300F, 1.03F, 1F);
    }

    static float frame(float age) {
        if (age < 0.170F) {
            float remaining = Math.clamp(1F - age / 0.170F, 0F, 1F);
            return 1.16F - 0.92F * remaining * remaining * remaining;
        }
        return between(age, 0.170F, 0.305F, 1.16F, 1.04F);
    }

    static float kick(float t) {
        if (t < RELEASE - SHAKE_START) return between(t, 0F, RELEASE - SHAKE_START, 0F, -1F);
        if (t < 0.090F) return between(t, RELEASE - SHAKE_START, 0.090F, -1F, 0.38F);
        if (t < 0.145F) return between(t, 0.090F, 0.145F, 0.38F, -0.13F);
        if (t < 0.195F) return between(t, 0.145F, 0.195F, -0.13F, 0.045F);
        return between(t, 0.195F, SHAKE_DURATION, 0.045F, 0F);
    }
}

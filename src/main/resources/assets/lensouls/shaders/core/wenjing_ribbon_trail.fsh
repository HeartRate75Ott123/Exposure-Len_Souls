#version 150

// ============================================================================
//  文镜 - 3A 级高速推进尾焰 / 流光丝带 / 钩锁电弧索着色器
//  vUV.x = 沿轨迹 (0 尾部 -> 1 头部), vUV.y = 宽度 (0 -> 1, 中心 0.5)
//  Mode: 0 = 推进器尾焰 & 瞬步流光丝带, 1 = 高压锯齿钩锁电弧索, 2 = 光矢/幽灵狼极速残带
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Intensity;
uniform float Mode;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void main() {
    float u = vUV.x;
    float v = vUV.y;
    float radial = abs(v - 0.5) * 2.0;

    vec3 white = vec3(0.95, 1.0, 1.0);
    vec3 mainCol = vColor.rgb;
    vec3 col;
    float alpha;

    if (Mode > 0.5 && Mode < 1.5) {
        // ---- 1: 高压钩锁锯齿电弧索 ----
        float bolt = noise(vec2(u * 14.0 - Time * 24.0, 3.7)) - 0.5;
        float bolt2 = noise(vec2(u * 28.0 + Time * 32.0, 9.1)) - 0.5;
        float centerOff = bolt * 0.42 + bolt2 * 0.22;
        float d = abs((v - 0.5) * 2.0 - centerOff);

        float arcCore = exp(-pow(d / 0.16, 2.0));
        float arcHalo = smoothstep(0.85, 0.10, d);
        float surge = 0.72 + 0.28 * sin(u * 30.0 - Time * 36.0);

        col = mix(mainCol, white, clamp(arcCore * 1.15, 0.0, 1.0)) * surge * Intensity;
        alpha = clamp((arcCore * 1.0 + arcHalo * 0.55) * vColor.a, 0.0, 0.98);
    } else {
        // ---- 0 / 2: 卡通阶梯收窄高速流光丝带（Hi-Fi Rush / 机甲推进质感） ----
        // 阶梯收窄宽度包络（头宽尾锐）
        float widthEnv = smoothstep(0.0, 0.18, u) * mix(0.22, 1.0, pow(u, 0.65));
        float r = radial / max(0.06, widthEnv);
        if (r > 1.0) discard;

        float streak = noise(vec2(u * 10.0 - Time * 16.0, v * 6.0));
        float core = smoothstep(0.45, 0.10, r);
        float wing = smoothstep(1.0, 0.35, r + (streak - 0.5) * 0.24);
        float headFlare = smoothstep(0.75, 1.0, u) * 0.45;
        float tailCut = smoothstep(0.0, 0.14 + streak * 0.10, u);

        vec3 edgeCol = mainCol * 0.75 + vec3(0.0, 0.15, 0.45);
        col = mix(edgeCol, mainCol, clamp(wing, 0.0, 1.0));
        col = mix(col, white, clamp(core * 0.95 + headFlare, 0.0, 1.0));
        col *= (1.12 + 0.45 * core) * Intensity;

        alpha = clamp((core * 0.95 + wing * 0.62) * tailCut * vColor.a, 0.0, 0.96);
    }

    if (alpha < 0.015) discard;
    fragColor = vec4(col * alpha, alpha);
}

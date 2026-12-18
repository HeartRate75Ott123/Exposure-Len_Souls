#version 150

// ============================================================================
//  文镜 - 3A 级反死白推进尾焰丝带 / 高压钩锁电弧索 / 光枪与幽灵狼刀弧残带着色器
//  vUV.x = 沿轨迹 (0 尾部 -> 1 头部), vUV.y = 宽度 (0 -> 1, 中心 0.5)
//  Mode: 0 = 推进器流光尾迹 & 瞬步残带, 1 = 高压锯齿钩锁电弧索 & 磁浮肩电弧, 2 = 光枪极速刀弧, 3 = 能源虹吸单向脉动流光丝带, 4 = 幽灵流光狼紫色风灵飘带 & 尾迹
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

    vec3 hiCol = vec3(0.82, 0.98, 1.00);
    vec3 mainCol = vColor.rgb;
    vec3 col;
    float alpha;

    if (Mode > 3.5) {
        // ---- Mode 4: 幽灵流光狼紫色风灵飘带（柔滑紫白风核 + 流动风噪尾羽，零青白硬编码，兼容屏幕混合不炸白） ----
        float flow1 = noise(vec2(u * 9.5 - Time * 12.0, v * 3.8));
        float flow2 = noise(vec2(u * 19.0 - Time * 18.0 + 3.1, v * 7.2));
        float windStreak = flow1 * 0.65 + flow2 * 0.35;

        // 尾部轻盈羽化，头端锋利收束
        float widthEnv = smoothstep(0.0, 0.22, u) * mix(0.28, 1.0, pow(clamp(u, 0.0, 1.0), 0.55));
        float r = radial / max(0.12, widthEnv);
        if (r > 1.15) discard;

        float core = exp(-pow(r / 0.28, 2.0));
        float body = 1.0 - smoothstep(0.20, 1.06, r + (windStreak - 0.5) * 0.34);
        float wispHalo = exp(-pow(r / 0.72, 2.0)) * (0.30 + 0.28 * flow1);
        float headFlare = smoothstep(0.74, 1.0, u) * 0.26;
        float tailFeath = smoothstep(0.0, 0.16 + flow1 * 0.10, u);

        vec3 deepEdge = mix(vec3(0.14, 0.04, 0.26), mainCol * 0.38, 0.45);
        vec3 coreCol  = mix(mainCol, vec3(0.90, 0.78, 1.00), 0.78);
        col = mix(deepEdge, mainCol, clamp(body * 0.94 + flow2 * 0.18, 0.0, 1.0));
        col = mix(col, coreCol, clamp(core * 0.72 + headFlare * body, 0.0, 0.84));
        col = clamp(col * (0.86 + 0.24 * windStreak) * Intensity, vec3(0.0), vec3(1.02));

        alpha = clamp((core * 0.86 + body * 0.62 + wispHalo * 0.34) * tailFeath * vColor.a, 0.0, 0.90);
        if (alpha < 0.015) discard;
        fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(0.96)), alpha);
        return;
    }

    if (Mode > 2.5) {
        // ---- Mode 3: 能源虹吸单向脉动流光丝带（u=真实弧长进度 0..1，动态首尾羽化由顶点 alpha 驱动，零拉伸回弹） ----
        float flowNoise = noise(vec2(u * 8.0 - Time * 7.5, v * 3.5));

        float core = exp(-pow(radial / 0.24, 2.0));
        float body = smoothstep(0.96, 0.18, radial + (flowNoise - 0.5) * 0.16);
        float outerHalo = exp(-pow(radial / 0.68, 2.0)) * 0.44;

        // 沿 u=0 -> u=1 恒速奔涌的双频单向能量波节（受控峰值，防原版死白与 Iris HDR 滤色负值）
        float pulse1 = pow(0.5 + 0.5 * sin(u * 18.0 - Time * 14.0), 2.4);
        float pulse2 = pow(0.5 + 0.5 * sin(u * 34.0 - Time * 22.0 + 1.3), 3.6);
        float energy = 0.68 + pulse1 * 0.26 + pulse2 * 0.22;

        vec3 deepEdge = mainCol * vec3(0.45, 0.08, 0.16);
        vec3 coreTint = mix(vec3(1.00, 0.84, 0.86), vec3(1.00, 0.92, 0.70), pulse2 * 0.55);
        col = mix(deepEdge, mainCol, clamp(body * 0.92 + flowNoise * 0.16, 0.0, 1.0));
        col = mix(col, coreTint, clamp(core * 0.68 + pulse2 * 0.28 * body, 0.0, 0.82));
        col = clamp(col * energy * Intensity, vec3(0.0), vec3(1.02));

        alpha = clamp((core * 0.90 + body * 0.66 + outerHalo * 0.36) * vColor.a, 0.0, 0.92);
        if (alpha < 0.015) discard;
        fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(0.96)), alpha);
        return;
    } else if (Mode > 0.5 && Mode < 1.5) {
        // ---- Mode 1: 高压钩锁锯齿电弧索 / 磁浮肩电弧 ----
        float bolt = noise(vec2(u * 14.0 - Time * 24.0, 3.7)) - 0.5;
        float bolt2 = noise(vec2(u * 28.0 + Time * 32.0, 9.1)) - 0.5;
        float centerOff = bolt * 0.42 + bolt2 * 0.22;
        float d = abs((v - 0.5) * 2.0 - centerOff);

        float arcCore = exp(-pow(d / 0.14, 2.0));
        float arcHalo = smoothstep(0.84, 0.10, d);
        float surge = 0.74 + 0.26 * sin(u * 28.0 - Time * 32.0);

        vec3 deepEdge = mainCol * vec3(0.18, 0.30, 0.65);
        col = mix(deepEdge, mainCol, arcHalo);
        col = mix(col, hiCol, clamp(arcCore * 0.80, 0.0, 0.86)) * surge * Intensity;
        alpha = clamp((arcCore * 0.92 + arcHalo * 0.48) * vColor.a, 0.0, 0.92);
    } else {
        // ---- Mode 0 / 2: 反死白流光丝带 & 幽灵狼/光枪刀弧残带 ----
        float widthEnv = smoothstep(0.0, 0.18, u) * mix(0.20, 1.0, pow(u, 0.62));
        float r = radial / max(0.06, widthEnv);
        if (r > 1.0) discard;

        float streak = noise(vec2(u * 10.0 - Time * 16.0, v * 6.0));
        float core = smoothstep(0.36, 0.08, r);
        float wing = smoothstep(1.0, 0.32, r + (streak - 0.5) * 0.22);
        float headFlare = smoothstep(0.76, 1.0, u) * 0.35;
        float tailCut = smoothstep(0.0, 0.14 + streak * 0.08, u);

        vec3 edgeCol = mainCol * vec3(0.18, 0.28, 0.62);
        col = mix(edgeCol, mainCol, clamp(wing, 0.0, 1.0));
        col = mix(col, hiCol, clamp(core * 0.72 + headFlare, 0.0, 0.84));
        col *= (0.92 + 0.22 * core) * Intensity;

        alpha = clamp((core * 0.86 + wing * 0.56) * tailCut * vColor.a, 0.0, 0.90);
    }

    if (alpha < 0.015) discard;
    fragColor = vec4(col * alpha, alpha);
}

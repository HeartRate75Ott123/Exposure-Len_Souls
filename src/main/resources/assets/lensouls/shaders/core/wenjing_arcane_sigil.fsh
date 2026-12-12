#version 150

// ============================================================================
//  文镜 - 3A 级秘仪几何法阵 / 冲击波 / 机誓齿轮环着色器（全程平滑抗锯齿连续几何，零碎断片！）
//  vUV ∈ [0,1]^2 (圆心 0.5, 0.5)
//  Mode: 0 = 常驻/符文柱 机誓齿轮 × 秘仪八角法阵（平滑连续齿轮波纹，绝不断裂）
//        1 = 坠星纯地面全屏冲击波环（锐利平滑前沿 + 尾随渐隐波纹 + 内圈金环）
//        2 = 爆发/炮口/折点/猩红锁敌 双层旋转菱形星芒环
//        3 = 备用平滑能量脉冲环
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 扩散/消散进度
uniform float Intensity;
uniform float Mode;

float ring(float r, float radius, float halfW) {
    return smoothstep(halfW, halfW * 0.22, abs(r - radius));
}

void main() {
    vec2 p = vUV * 2.0 - 1.0;
    float r = length(p);
    if (r > 1.0) discard;
    float ang = atan(p.y, p.x);

    vec3 cyan  = vec3(0.02, 0.88, 1.00);
    vec3 gold  = vec3(1.00, 0.82, 0.22);
    vec3 white = vec3(0.92, 0.99, 1.00);
    vec3 col = vColor.rgb;
    float alpha = 0.0;

    if (Mode < 0.5) {
        // ---- 0: 平滑连续机誓齿轮 × 秘仪八角法阵（取消硬截断 step 虚线，斜视角不碎断！） ----
        float gearAng = ang + Time * 0.65;
        float teeth = 0.5 + 0.5 * sin(gearAng * 12.0);
        teeth = smoothstep(0.25, 0.75, teeth);
        float outerRing = ring(r, 0.86 + teeth * 0.042, 0.036);
        float thinOuter = ring(r, 0.77, 0.020);

        // 中圈连续青蓝八角秘仪框（逆时针缓转）
        float octAng = ang - Time * 0.95;
        float octR = 0.60 / max(0.76, cos(mod(octAng, 0.785398) - 0.392699));
        float octLine = ring(r, octR * 0.90, 0.028);

        // 内圈平滑明暗律动细环（连续不断裂）
        float innerPulse = 0.55 + 0.45 * sin((ang + Time * 2.0) * 8.0);
        float innerRing = ring(r, 0.40, 0.024) * innerPulse;

        // 中心柔光核
        float coreRing = ring(r, 0.20, 0.022);
        float coreGlow = exp(-r * 7.5) * 0.30;

        float goldMask = clamp(outerRing + thinOuter * 0.75, 0.0, 1.0);
        float cyanMask = clamp(octLine + innerRing * 0.85 + coreRing + coreGlow, 0.0, 1.0);
        float fieldFill = smoothstep(0.84, 0.16, r) * 0.10;

        col = gold * goldMask * 0.95 + cyan * (cyanMask * 0.95 + fieldFill)
                + white * (outerRing * octLine * 0.55 + coreGlow * 0.35);
        alpha = clamp(goldMask * 0.82 + cyanMask * 0.80 + fieldFill, 0.0, 0.90);
    } else if (Mode < 1.5) {
        // ---- 1: 坠星纯地面全屏冲击波（平滑连续高辨识度前沿，无锯齿碎块） ----
        float front = clamp(Progress, 0.08, 0.96);
        float lifeFade = Progress > 0.76 ? (1.0 - (Progress - 0.76) / 0.24) : 1.0;

        float waveCore = ring(r, front, 0.042);
        float trailBand = smoothstep(front - 0.24, front, r) * smoothstep(front + 0.025, front - 0.01, r);
        float ripple = (0.5 + 0.5 * sin((front - r) * 36.0 - Time * 14.0)) * trailBand;
        float innerEcho = ring(r, front * 0.72, 0.024) * 0.75;

        col = mix(cyan, white, clamp(waveCore * 0.82 + ripple * 0.25, 0.0, 0.92));
        col = mix(col, gold, clamp(innerEcho * 0.80, 0.0, 0.85));
        alpha = clamp((waveCore * 0.95 + trailBand * 0.44 + ripple * 0.28 + innerEcho * 0.58) * lifeFade, 0.0, 0.94);
    } else if (Mode < 2.5) {
        // ---- 2: 爆发 / 炮口 / 折点 / 猩红锁敌 旋转菱形环 ----
        float lifeFade = Progress > 0.72 ? (1.0 - (Progress - 0.72) / 0.28) : 1.0;
        float a1 = ang + Time * 3.8;
        float a2 = ang - Time * 2.8;
        vec2 rp1 = mat2(cos(a1), -sin(a1), sin(a1), cos(a1)) * p;
        float diamond1 = abs(rp1.x) + abs(rp1.y);
        float dRing1 = smoothstep(0.068, 0.018, abs(diamond1 - (0.44 + Progress * 0.44)));

        float cRing = ring(r, 0.34 + Progress * 0.50, 0.036);
        float spokes = pow(abs(cos(a2 * 2.0)), 10.0) * smoothstep(0.92, 0.20, r) * smoothstep(0.14, 0.28, r);

        col = mix(vColor.rgb, white, clamp(dRing1 * 0.48 + spokes * 0.38, 0.0, 0.78));
        col = mix(col, gold, clamp(cRing * 0.45, 0.0, 0.55));
        alpha = clamp((dRing1 * 0.90 + cRing * 0.76 + spokes * 0.55) * lifeFade, 0.0, 0.92);
    } else {
        // ---- 3: 备用平滑双环能量波 ----
        float lifeFade = Progress > 0.78 ? (1.0 - (Progress - 0.78) / 0.22) : 1.0;
        float r1 = ring(r, 0.78, 0.036);
        float r2 = ring(r, 0.46 + 0.16 * sin(Time * 3.0), 0.028);
        col = mix(vColor.rgb, white, clamp(r1 * 0.45, 0.0, 0.65));
        alpha = clamp((r1 * 0.80 + r2 * 0.55) * lifeFade, 0.0, 0.82);
    }

    col *= Intensity;
    alpha *= vColor.a;
    if (alpha < 0.015) discard;
    fragColor = vec4(col * alpha, alpha);
}

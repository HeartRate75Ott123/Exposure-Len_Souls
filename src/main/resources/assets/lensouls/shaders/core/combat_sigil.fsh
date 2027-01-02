#version 150

// 虚与实 & 浪人剑技 极坐标 SDF 冲击波 / 聚压旋阵 / 音爆环 / 命中切痕着色器
// vUV 位于 [-1, 1] x [-1, 1]
// SgMode 0: 地面/碰撞面撕裂冲击波（完美力击熔金裂波 / 飞弹赤蚀冲击波 / 弹反冲击涟漪）
// SgMode 1: 向心聚压对数螺旋气旋（浪人力击脚底蓄压，对标文镜风系狼 Mode 9）
// SgMode 2: 高速音爆压缩环（SgProgress >= 0 扩张；SgProgress < 0 向心聚焦完美窗锋环）
// SgMode 3: 精准斜斩切痕 & 命中微星闪（零粗糙直线）

in vec2 vUV;
in vec4 vColor;

uniform float SgTime;
uniform float SgProgress;
uniform float SgMode;
uniform float SgIntensity;

out vec4 fragColor;

float sgHash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float sgVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = sgHash21(i);
    float b = sgHash21(i + vec2(1.0, 0.0));
    float c = sgHash21(i + vec2(0.0, 1.0));
    float d = sgHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float sgFbm2(vec2 p) {
    return sgVnoise(p) * 0.65 + sgVnoise(p * 2.13 + vec2(3.1, -1.9)) * 0.35;
}

void main() {
    vec2 p = vUV;
    float r = length(p);
    vec3 tint = vColor.rgb;
    vec3 darkRim = tint * vec3(0.24, 0.14, 0.18);
    vec3 hiCol = mix(tint, vec3(1.00, 0.96, 0.86), 0.80);

    if (SgMode > 2.5) {
        // ---- Mode 3: 精准斜斩切痕 & 中心微星闪 ----
        float k = clamp(SgProgress, 0.0, 1.0);
        float boxGuard = (1.0 - smoothstep(0.84, 1.0, abs(p.x)))
                       * (1.0 - smoothstep(0.84, 1.0, abs(p.y)));
        if (boxGuard < 0.005) discard;

        // 沿 35° 斜向切痕 + 中心极短十字反光
        float cs = 0.81915;
        float sn = 0.57358;
        vec2 q = vec2(p.x * cs + p.y * sn, -p.x * sn + p.y * cs);
        float stretch = mix(0.45, 0.96, 1.0 - (1.0 - k) * (1.0 - k));
        float along = abs(q.x) / max(0.08, stretch);
        float taper = max(0.0, 1.0 - along * along);
        float n = sgVnoise(vec2(q.x * 7.5 - SgTime * 9.0, q.y * 5.0));

        float thickness = (0.048 + 0.052 * (1.0 - k)) * (0.20 + 0.80 * taper);
        float dLine = abs(q.y + (n - 0.5) * 0.025);
        float outerCut = (1.0 - smoothstep(thickness * 0.65, thickness * 2.15, dLine)) * smoothstep(0.0, 0.25, taper);
        float dCore = dLine / max(0.012, thickness * 0.42);
        float coreCut = exp(-(dCore * dCore)) * taper;

        // 极短瞬闪中心十字芒
        float flashEnv = 1.0 - smoothstep(0.0, 0.48, k);
        float crossFlash = exp(-abs(q.y) * 28.0) * exp(-abs(q.x) * 4.5)
                         + exp(-abs(q.x) * 28.0) * exp(-abs(q.y) * 7.5) * 0.55;
        crossFlash *= flashEnv;

        float lifeFade = smoothstep(0.0, 0.08, k) * (1.0 - smoothstep(0.32, 1.0, k));
        vec3 col = mix(darkRim, tint, clamp(outerCut * 0.95, 0.0, 1.0));
        col = mix(col, hiCol, clamp(coreCut * 0.88 + crossFlash * 0.72, 0.0, 0.95));
        col *= SgIntensity * (1.08 + 0.35 * flashEnv);

        float alpha = clamp((outerCut * 0.78 + coreCut * 0.82 + crossFlash * 0.65) * lifeFade * boxGuard * vColor.a, 0.0, 0.96);
        if (alpha < 0.012) discard;
        vec3 premul = darkRim * (outerCut * (1.0 - coreCut) * 0.55 * lifeFade * boxGuard * vColor.a)
                    + col * (clamp(coreCut + outerCut * 0.65 + crossFlash * 0.55, 0.0, 1.0) * lifeFade * boxGuard * vColor.a);
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.24)), alpha);
        return;
    }

    if (r > 1.0) discard;
    float edgeGuard = 1.0 - smoothstep(0.84, 1.0, r);
    vec2 dir2 = r > 1e-4 ? (p / r) : vec2(1.0, 0.0);
    float ang = r > 1e-4 ? atan(p.y, p.x) : 0.0;

    if (SgMode < 0.5) {
        // ---- Mode 0: 地面/碰撞面撕裂冲击波 ----
        float k = clamp(SgProgress, 0.0, 1.0);
        float spread = 1.0 - (1.0 - k) * (1.0 - k);
        float waveR = mix(0.16, 0.88, spread);

        float rayN = sgFbm2(dir2 * 4.4 + vec2(SgTime * 0.9, -SgTime * 1.1));
        float fineN = sgVnoise(dir2 * 10.5 - vec2(r * 5.0 - SgTime * 6.5));
        float localR = r + (rayN - 0.5) * 0.075;

        // 锋利前缘波环 + 向内翻卷的撕裂尾迹
        float frontW = mix(0.085, 0.042, k);
        float dFront = (localR - waveR) / frontW;
        float frontRing = exp(-(dFront * dFront));
        float wakeSpan = mix(0.24, 0.34, spread);
        float wakeStart = min(waveR - 0.02, max(0.01, waveR - wakeSpan));
        float innerWake = smoothstep(wakeStart, waveR - 0.01, localR)
                        * (1.0 - smoothstep(waveR - 0.01, waveR + 0.055, localR))
                        * (0.42 + 0.58 * fineN);
        float dDark = (localR - waveR) / (frontW * 1.9);
        float outerDark = exp(-(dDark * dDark)) * 0.85;

        float lifeFade = smoothstep(0.0, 0.08, k) * (1.0 - smoothstep(0.38, 1.0, k));
        float bodyW = clamp(frontRing * 0.92 + innerWake * 0.62, 0.0, 1.0);
        float rimW = clamp(max(outerDark, innerWake * 0.78), 0.0, 1.0);

        vec3 col = mix(darkRim, tint, clamp(innerWake * 0.85 + frontRing * 0.75, 0.0, 1.0));
        col = mix(col, hiCol, clamp(frontRing * 0.82 + fineN * 0.18 * frontRing, 0.0, 0.92));
        col *= SgIntensity * (1.05 + 0.28 * frontRing);

        float alpha = clamp(max(rimW * 0.76, bodyW) * lifeFade * edgeGuard * vColor.a, 0.0, 0.94);
        if (alpha < 0.012) discard;
        vec3 premul = darkRim * (rimW * (1.0 - bodyW) * lifeFade * edgeGuard * vColor.a)
                    + col * (bodyW * lifeFade * edgeGuard * vColor.a);
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.22)), alpha);
        return;
    }

    if (SgMode < 1.5) {
        // ---- Mode 1: 向心聚压对数螺旋气旋（浪人力击脚底蓄压，对标文镜风系狼 Mode 9） ----
        float charge = clamp(SgProgress, 0.0, 1.0);
        float logR = log(max(r, 0.06));
        float spin = SgTime * (3.6 + 2.8 * charge);

        // 3 条向心卷吸的弯月形对数螺旋气刃 + 次级细流
        float spA = ang * 3.0 - logR * 4.4 - spin;
        float spB = ang * 4.0 - logR * 5.2 - spin * 1.28 + 1.2;
        float bladeA = pow(max(0.0, 0.5 + 0.5 * cos(spA)), 3.2);
        float bladeB = pow(max(0.0, 0.5 + 0.5 * cos(spB)), 4.4) * (0.28 + 0.45 * charge);
        float radialEnv = smoothstep(0.14, 0.34, r) * (1.0 - smoothstep(0.56, 0.96, r));
        float blades = clamp((bladeA + bladeB) * radialEnv, 0.0, 1.0);

        // 外缘向心收拢细风弧 + 克制底环
        float outerWisps = pow(max(0.0, 0.5 + 0.5 * cos(ang * 5.0 + logR * 3.0 - spin * 0.75)), 5.0)
                         * smoothstep(0.54, 0.78, r) * (1.0 - smoothstep(0.82, 0.98, r)) * 0.65;
        float rimBand = (1.0 - smoothstep(0.012, 0.052, abs(r - mix(0.84, 0.66, charge))))
                      * (0.35 + 0.65 * pow(max(0.0, 0.5 + 0.5 * cos(ang * 3.0 - spin * 0.9)), 2.0));

        float energy = clamp(blades * 0.88 + outerWisps * 0.52 + rimBand * (0.38 + 0.32 * charge), 0.0, 1.0);
        if (energy < 0.015) discard;

        vec3 col = mix(darkRim, tint, clamp(energy * 0.92, 0.0, 1.0));
        col = mix(col, hiCol, clamp(pow(max(0.0, blades), 2.0) * 0.68 + rimBand * 0.55, 0.0, 0.88));
        col *= SgIntensity;

        float alpha = clamp(energy * edgeGuard * vColor.a, 0.0, 0.84);
        if (alpha < 0.012) discard;
        fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(1.16)), alpha);
        return;
    }

    // ---- Mode 2: 高速音爆压缩锥环（SgProgress >= 0 扩张；SgProgress < 0 完美窗向心聚焦锋环） ----
    bool converge = SgProgress < 0.0;
    float k = clamp(abs(SgProgress), 0.0, 1.0);
    float easeK = 1.0 - (1.0 - k) * (1.0 - k);
    float ringR = converge ? mix(0.90, 0.16, easeK) : mix(0.18, 0.90, easeK);

    float rayN = sgVnoise(dir2 * 8.0 + vec2(SgTime * 2.2, -SgTime * 2.2));
    float d = abs(r - ringR + (rayN - 0.5) * 0.028);
    float dSharp = d / 0.036;
    float dSkirt = d / 0.115;
    float sharp = exp(-(dSharp * dSharp));
    float skirt = exp(-(dSkirt * dSkirt)) * (0.45 + 0.55 * rayN);
    float arcMod = 0.72 + 0.28 * cos(ang * 4.0 - SgTime * 6.0);

    float lifeFade = converge
        ? (smoothstep(0.0, 0.12, k) * (1.0 - smoothstep(0.68, 1.0, k)))
        : (smoothstep(0.0, 0.08, k) * (1.0 - smoothstep(0.32, 1.0, k)));

    vec3 col = mix(darkRim, tint, clamp(skirt * 0.95, 0.0, 1.0));
    col = mix(col, hiCol, clamp(sharp * 0.88, 0.0, 0.94));
    col *= SgIntensity * (1.05 + 0.30 * sharp);

    float bodyW = clamp((sharp * 0.94 + skirt * 0.52) * arcMod, 0.0, 1.0);
    float alpha = clamp(bodyW * lifeFade * edgeGuard * vColor.a, 0.0, 0.94);
    if (alpha < 0.012) discard;
    fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(1.22)), alpha);
}

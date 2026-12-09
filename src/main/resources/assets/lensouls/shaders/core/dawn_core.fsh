#version 150

// 朝之核 — 炫酷着色器环绕 + 魔化渐变特效（AFTER_LEVEL 阶段绘制，原版 / Sodium / Iris 全兼容）
// CorePass 0: 100% 周期无缝平滑流光轨道弧环（随 CoreCorruption 从圣金平滑侵蚀为恶魔猩红）
// CorePass 1: 面向相机的日冕光晕 -> 魔化日蚀黑红裂环 + 旋转魔焰星芒
// CorePass 2: 从季沧癸举起右掌缠绕涌入朝之核的螺旋魔化能量丝带
// CorePass 3: 魔化期间浮现的暗红仪式符环（脚下召唤阵 + 核周收缩魔环）

in vec2 vUV;
in vec4 vColor;

out vec4 fragColor;

uniform float CoreTime;
uniform float CorePhase;
uniform float CorePulse;
uniform float CoreMode;
uniform float CorePass;
uniform float CoreCorruption;

const float TWO_PI = 6.28318530718;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// 100% 周期连续的环形流光彗尾函数：u ∈ [0, 1] 绕环无限平滑，绝不产生接缝硬切
float ringComet(float u, float headPos, float tailWidth, float headWidth) {
    float behind = fract(headPos - u);
    float ahead  = fract(u - headPos);
    float circDist = min(behind, ahead);

    float head = exp(-pow(circDist / headWidth, 2.0));
    float tailWindow = smoothstep(0.0, 0.14, behind) * smoothstep(1.0, 0.25, behind);
    float tail = exp(-behind / tailWidth) * tailWindow;

    return head * 0.95 + tail * 0.72;
}

void main() {
    float t = CoreTime;
    // 单调积分相位（由客户端每帧 phase += dt * speed 累积，绝不用 t * 可变speed 导致抽搐频闪）
    float ph = CorePhase;
    float pulse = clamp(CorePulse, 0.5, 3.2);
    bool postDeath = (CoreMode > 1.5);
    float corrupt = clamp(CoreCorruption, 0.0, 1.0);

    // 连续平滑三段色阶：圣金晨曦 (corrupt=0) -> 灼橙侵染 (corrupt=0.45) -> 深渊魔红余烬 (corrupt=1.0)
    vec3 goldOuter = postDeath ? vec3(1.00, 0.88, 0.48) : vec3(1.00, 0.62, 0.08);
    vec3 goldMid   = postDeath ? vec3(1.00, 0.96, 0.78) : vec3(1.00, 0.88, 0.34);
    vec3 goldCore  = vec3(1.00, 0.99, 0.92);

    vec3 scorchOuter = vec3(1.00, 0.28, 0.06);
    vec3 scorchMid   = vec3(1.00, 0.58, 0.16);
    vec3 scorchCore  = vec3(1.00, 0.92, 0.64);

    vec3 demonOuter  = vec3(0.66, 0.03, 0.07);
    vec3 demonMid    = vec3(0.98, 0.16, 0.09);
    vec3 demonCore   = vec3(1.00, 0.72, 0.40);

    float c1 = smoothstep(0.0, 0.52, corrupt);
    float c2 = smoothstep(0.42, 1.0, corrupt);
    vec3 colOuter = mix(mix(goldOuter, scorchOuter, c1), demonOuter, c2);
    vec3 colMid   = mix(mix(goldMid,   scorchMid,   c1), demonMid,   c2);
    vec3 colCore  = mix(mix(goldCore,  scorchCore,  c1), demonCore,  c2);

    if (CorePass < 0.5) {
        // ---- Pass 0: 无缝平滑流光轨道弧环（随魔化加速、涌现黑红裂纹脉冲）----
        float across = abs(vUV.y - 0.5) * 2.0;
        float widthMask = exp(-across * across * mix(5.2, 4.0, corrupt));
        float spine = exp(-across * across * 20.0);

        float h1 = fract(ph * 0.55);
        float h2 = fract(ph * 0.55 + 0.5);

        float comet1 = ringComet(vUV.x, h1, mix(0.26, 0.34, corrupt), mix(0.095, 0.075, corrupt));
        float comet2 = ringComet(vUV.x, h2, mix(0.22, 0.30, corrupt), mix(0.085, 0.068, corrupt)) * 0.78;

        // 周期连续侵蚀波纹：全程由积分相位 ph 驱动，丝滑加速绝不抽搐
        float ang = vUV.x * TWO_PI;
        float taintWave = 0.5 + 0.5 * sin(ang * 5.0 - ph * 3.2 + sin(ang * 2.0 + ph * 1.4) * 1.4);
        float taintMask = smoothstep(0.35, 0.85, taintWave) * corrupt;
        float baseWave = 0.24 + 0.08 * sin(ang * 2.0 - ph * 2.4) + 0.16 * taintMask;

        float energy = clamp(baseWave + comet1 + comet2, 0.0, 1.65);
        vec3 col = mix(colOuter, colMid, smoothstep(0.15, 0.85, energy));
        col = mix(col, colCore, clamp(spine * 0.72 + smoothstep(0.75, 1.45, energy) * 0.68, 0.0, 1.0));
        // 高魔化期暗血阴影撕裂暗纹
        float voidCrack = smoothstep(0.72, 0.95, 0.5 + 0.5 * sin(ang * 9.0 + ph * 4.2)) * smoothstep(0.35, 0.95, corrupt);
        col = mix(col, vec3(0.22, 0.01, 0.03), voidCrack * 0.52);

        float alpha = clamp(widthMask * energy * (0.62 + 0.14 * pulse), 0.0, 0.95);
        if (alpha < 0.008) discard;
        fragColor = vec4(col * vColor.rgb, alpha * vColor.a);
    } else if (CorePass < 1.5) {
        // ---- Pass 1: 贴核日冕光晕 -> 魔化期演化为「日蚀猩红魔环 + 狂暴螺旋魔焰芒」----
        vec2 p = vUV * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;

        float ang = atan(p.y, p.x);
        float swirlAng = ang + r * (2.4 * corrupt) - ph * 0.55;
        float n = vnoise2(vec2(cos(swirlAng) * 3.5 + t * 0.65, sin(swirlAng) * 3.5 - t * 0.52));

        float radialGlow = exp(-r * r * mix(5.0, 3.8, corrupt)) * 0.56;
        float dOuter = (r - mix(0.54, 0.44, corrupt)) * 9.5;
        float outerRing = exp(-(dOuter * dOuter)) * (0.18 + 0.28 * corrupt);

        // 魔化日蚀炽红锐环（corrupt > 0.25 时从核缘清晰燃起）
        float eclipseR = mix(0.20, 0.34, corrupt);
        float dEclipse = (r - eclipseR) * 18.0;
        float eclipseRing = exp(-(dEclipse * dEclipse)) * smoothstep(0.18, 0.85, corrupt) * 0.85;
        // 核内暗红蚀空对比（使魔化后呈现出深邃“黑日/魔瞳”视觉焦点）
        float eclipseHollow = smoothstep(eclipseR + 0.04, eclipseR - 0.12, r) * smoothstep(0.38, 1.0, corrupt);

        float rays4 = pow(abs(cos(ang * 2.0 + ph * 0.55)), mix(14.0, 9.0, corrupt)) * exp(-r * 2.5) * 0.36;
        float rays8 = pow(abs(cos(ang * 4.0 - ph * 0.42 + n * 1.2 * corrupt)), mix(22.0, 11.0, corrupt)) * exp(-r * 3.1) * (0.18 + 0.28 * corrupt);
        float coronaMist = n * exp(-r * 2.4) * corrupt * 0.42;

        float glow = (radialGlow + outerRing + eclipseRing + rays4 + rays8 + coronaMist) * (0.82 + 0.16 * pulse);
        float edgeFade = smoothstep(1.0, 0.64, r);

        vec3 col = mix(colOuter, colMid, smoothstep(0.88, 0.24, r));
        col = mix(col, colCore, clamp(smoothstep(0.38, 0.05, r) * (1.0 - eclipseHollow * 0.85) + rays4 * 0.55 + eclipseRing * 0.85, 0.0, 1.0));
        col = mix(col, vec3(0.16, 0.01, 0.025), eclipseHollow * 0.72);

        float alpha = clamp(glow * edgeFade, 0.0, 0.82);
        if (alpha < 0.008) discard;
        fragColor = vec4(col * vColor.rgb, alpha * vColor.a);
    } else if (CorePass < 2.5) {
        // ---- Pass 2: 季沧癸掌心 -> 朝之核 螺旋魔化能量丝带（u=0 掌心 -> u=1 核体）----
        float u = vUV.x;
        float across = abs(vUV.y - 0.5) * 2.0;
        float widthMask = exp(-across * across * 4.8);
        float spine = exp(-across * across * 18.0);
        // 掌心与核体两端柔滑羽化衔接，避免硬接缝
        float endFade = smoothstep(0.0, 0.16, u) * smoothstep(1.0, 0.84, u);

        // 高速自下而上涌向朝之核的双股脉冲能量流（常量频率，丝滑流动不抽搐）
        float flow1 = pow(0.5 + 0.5 * sin(u * TWO_PI * 2.2 - t * 7.5), 2.2);
        float flow2 = pow(0.5 + 0.5 * sin(u * TWO_PI * 4.4 - t * 11.5 + 1.4), 3.0);
        float energy = (0.35 + flow1 * 0.85 + flow2 * 0.55) * endFade;

        vec3 col = mix(vec3(0.52, 0.02, 0.05), vec3(1.00, 0.18, 0.08), clamp(energy * 0.9, 0.0, 1.0));
        col = mix(col, vec3(1.00, 0.78, 0.42), clamp(spine * 0.75 + flow2 * 0.45, 0.0, 1.0));

        float alpha = clamp(widthMask * energy * 0.92, 0.0, 0.94);
        if (alpha < 0.008) discard;
        fragColor = vec4(col * vColor.rgb, alpha * vColor.a);
    } else {
        // ---- Pass 3: 暗红魔化仪式符环（脚下绽放 + 核周收缩魔阵）----
        vec2 p = vUV * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0 || r < 0.05) discard;
        float ang = atan(p.y, p.x);

        float dC1 = (r - 0.86) * 24.0;
        float dC2 = (r - 0.62) * 20.0;
        float dC3 = (r - 0.36) * 26.0;
        float outerCircle = exp(-(dC1 * dC1));
        float midCircle   = exp(-(dC2 * dC2)) * 0.75;
        float innerCircle = exp(-(dC3 * dC3)) * 0.60;

        // 双向旋转仪式刻纹齿轮
        float runeBand = smoothstep(0.64, 0.72, r) * smoothstep(0.84, 0.76, r);
        float runePattern = smoothstep(0.25, 0.85, sin(ang * 12.0 + t * 1.9) * sin(ang * 6.0 - t * 2.6 + 0.5));
        float innerSpokes = pow(abs(cos(ang * 3.0 - t * 1.1)), 18.0) * smoothstep(0.86, 0.36, r) * smoothstep(0.32, 0.42, r) * 0.75;

        float pattern = outerCircle + midCircle + innerCircle + runeBand * runePattern * 0.85 + innerSpokes;
        float edgeFade = smoothstep(1.0, 0.90, r);

        vec3 col = mix(vec3(0.72, 0.04, 0.07), vec3(1.00, 0.24, 0.10), clamp(pattern, 0.0, 1.0));
        col = mix(col, vec3(1.00, 0.80, 0.44), clamp(outerCircle * 0.65 + runeBand * runePattern * 0.45, 0.0, 1.0));

        float alpha = clamp(pattern * edgeFade * 0.84, 0.0, 0.88);
        if (alpha < 0.008) discard;
        fragColor = vec4(col * vColor.rgb, alpha * vColor.a);
    }
}

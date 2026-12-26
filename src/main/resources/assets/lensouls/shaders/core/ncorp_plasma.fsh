#version 150

// ============================================================================
//  N公司2级员工 二阶段假体专属黏稠血浆与拉丝核心着色器 (Iris 兼容)
//  PlasmaMode:
//    0 = 血浆溢裂液膜 / 飞溅液泡（有机细胞裂解边缘 + 暗核 + 湿润菲涅尔高光）
//    1 = 黏液撕裂拉丝束（沿 UV.x 脉动流动 + 表面张力高光脊）
//    2 = 地面腐蚀血泊贴花（有机液斑扩散 + 干涸腐蚀溶解）
// ============================================================================

in vec2 vUv;
in vec4 vCol;
in vec3 vNorm;
in vec3 vLocalPos;

uniform float PlasmaTime;
uniform float PlasmaProgress; // 0..1 生命周期进度
uniform float PlasmaMode;

out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += vnoise2(p) * a;
        p = p * 2.07 + vec2(13.7, 29.3);
        a *= 0.5;
    }
    return v;
}

void main() {
    float k = clamp(PlasmaProgress, 0.0, 1.0);
    vec3 viewDir = normalize(-vLocalPos);
    vec3 N = normalize(vNorm);
    float ndotv = abs(dot(N, viewDir));
    float rim = pow(1.0 - clamp(ndotv, 0.0, 1.0), 2.2);

    vec3 darkClot = vec3(0.12, 0.004, 0.016);
    vec3 arterial = vec3(0.88, 0.032, 0.105);
    vec3 hotSpec  = vec3(1.00, 0.58, 0.64);

    if (PlasmaMode < 0.5) {
        // ── 0: 假体破绽血浆液膜 / 球泡爆裂 ──
        vec2 p = vUv * 2.0 - 1.0;
        float r = length(p);
        vec2 warp = vec2(
            fbm(vUv * 4.5 + vec2(PlasmaTime * 1.4, -PlasmaTime * 0.9)),
            fbm(vUv * 4.5 + vec2(-PlasmaTime * 1.1, PlasmaTime * 1.6) + 5.2)
        );
        float organic = fbm(vUv * 5.2 + warp * 1.35);
        float radial = 1.0 - smoothstep(0.28, 0.98, r + (organic - 0.5) * 0.42);
        // 随生命周期有机细胞撕裂消散，不是生硬淡出
        float dissolve = smoothstep(k * 0.88 - 0.12, k * 0.88 + 0.16, organic * 0.72 + radial * 0.55);
        float mask = radial * dissolve;
        if (mask <= 0.02) discard;

        // 表面张力高光脊 + 暗黑凝血核心
        float ridge = smoothstep(0.55, 0.82, organic) * (1.0 - r * 0.45);
        float edgeHot = smoothstep(0.05, 0.25, mask) * (1.0 - smoothstep(0.25, 0.65, mask));
        vec3 col = mix(darkClot, arterial, smoothstep(0.18, 0.72, organic + rim * 0.4));
        col += hotSpec * (ridge * 0.62 + edgeHot * 0.48 + rim * 0.35);
        col *= vCol.rgb;
        float alpha = clamp(mask * vCol.a * (1.0 - k * 0.35), 0.0, 1.0);
        fragColor = vec4(col, alpha);
    } else if (PlasmaMode < 1.5) {
        // ── 1: 二阶段黏液撕裂拉丝束 ──
        float across = abs(vUv.y * 2.0 - 1.0);
        float flow = fbm(vec2(vUv.x * 6.5 - PlasmaTime * 3.8, vUv.y * 3.0 + PlasmaTime * 0.8));
        float pulse = 0.72 + 0.28 * sin(vUv.x * 16.0 - PlasmaTime * 11.0);
        float coreMask = 1.0 - smoothstep(0.35, 0.98, across + (flow - 0.5) * 0.35);
        float tear = smoothstep(k * 0.85 - 0.10, k * 0.85 + 0.18, flow * 0.68 + (1.0 - across) * 0.52);
        float mask = coreMask * tear;
        if (mask <= 0.02) discard;

        float sheen = exp(-pow(across - 0.22, 2.0) * 18.0) * (0.6 + 0.4 * flow);
        vec3 col = mix(darkClot, arterial, clamp(0.35 + flow * 0.75, 0.0, 1.0));
        col += hotSpec * (sheen * 0.75 + rim * 0.30) * pulse;
        col *= vCol.rgb;
        float alpha = clamp(mask * vCol.a * (1.0 - k * k * 0.5), 0.0, 1.0);
        fragColor = vec4(col, alpha);
    } else {
        // ── 2: 地面腐蚀血泊贴花 ──
        vec2 p = vUv * 2.0 - 1.0;
        float r = length(p);
        float n1 = fbm(vUv * 4.8 + vec2(PlasmaTime * 0.25, -PlasmaTime * 0.18));
        float n2 = fbm(vUv * 9.5 - vec2(PlasmaTime * 0.40, PlasmaTime * 0.30));
        float spread = smoothstep(0.0, 0.22, k);
        float edge = 1.0 - smoothstep(0.25 * spread, 0.92 * spread + 0.05, r + (n1 - 0.5) * 0.45);
        float dryOut = 1.0 - smoothstep(0.55, 1.0, k + (n1 - 0.5) * 0.35);
        float mask = edge * dryOut;
        if (mask <= 0.02) discard;

        float gloss = smoothstep(0.62, 0.88, n2) * (0.55 + 0.45 * rim);
        vec3 col = mix(darkClot, arterial, smoothstep(0.25, 0.78, n1) * 0.85);
        col += hotSpec * gloss * 0.55;
        col *= vCol.rgb;
        fragColor = vec4(col, clamp(mask * vCol.a, 0.0, 0.92));
    }
}

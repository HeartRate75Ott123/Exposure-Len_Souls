#version 150

// ============================================================================
//  季沧癸 - 风格化高饱和月牙刀光 / 剑气着色器 (对标高质量动作 RPG 刀光)
//  vUV.x = 沿挥砍弧方向 (0 = 尾部消散, 1 = 锋利剑尖前沿)
//  vUV.y = 沿剑身宽度 (0 = 剑根内侧, 1 = 剑尖外刃)
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 生命周期（实时剑轨传 0.0）
uniform float PhaseMode;  // 0.0 = P1 翠绿物理, 1.0 = P2 炽焰熔岩, 2.0 = 极光冰霜
uniform float Intensity;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p *= 2.05;
        a *= 0.5;
    }
    return v;
}

void main() {
    float u = vUV.x; // 0 tail -> 1 head
    float v = vUV.y; // 0 inner -> 1 outer blade edge

    // 沿弧高速拉伸的撕裂风纹/焰纹噪声
    float streak = fbm(vec2(u * 4.5 - Time * 5.2, v * 11.0 + u * 2.0));
    float fineStreak = noise(vec2(u * 14.0 - Time * 9.0, v * 26.0));

    // 月牙尖端收束 & 内外羽化（外刃锋利硬边，内侧撕裂消散）
    float headCut = smoothstep(1.0, 0.88, u);
    float tailFade = smoothstep(0.0, 0.58 + streak * 0.25, u);
    float outerEdge = smoothstep(1.0, 0.91, v);
    float innerTear = smoothstep(0.08 + (1.0 - u) * 0.35 + streak * 0.22, 0.62, v);

    // 生命周期消散侵蚀
    float dissolve = smoothstep(Progress * 0.92, Progress * 0.92 + 0.28, streak * 0.6 + u * 0.55);
    float mask = headCut * tailFade * outerEdge * innerTear * dissolve;
    if (mask < 0.01) discard;

    // 紧贴外刃的炽白高光核心带（制造锐利动漫刀光切割感）
    float razorCore = smoothstep(0.72, 0.92, v) * smoothstep(1.0, 0.94, v) * smoothstep(0.25, 0.85, u);
    float midBand = smoothstep(0.42, 0.78, v) * (0.75 + 0.45 * fineStreak);

    // 按阶段硬切高饱和三段色阶
    vec3 rimCol;
    vec3 mainCol;
    vec3 coreCol;
    if (PhaseMode < 0.5) {
        // P1 翠绿巨剑：深青影边 -> 高饱和翡翠绿 -> 炽白青芯
        rimCol  = vec3(0.04, 0.34, 0.28);
        mainCol = vec3(0.22, 1.00, 0.58);
        coreCol = vec3(0.95, 1.00, 0.97);
    } else if (PhaseMode < 1.5) {
        // P2 熔岩火剑：深绯黑灼边 -> 霓虹熔岩橙红 -> 灼白金芯
        rimCol  = vec3(0.62, 0.05, 0.08);
        mainCol = vec3(1.00, 0.38, 0.04);
        coreCol = vec3(1.00, 0.96, 0.72);
    } else {
        // 极光冰霜：深靛蓝边 -> 极光冰青 -> 纯白晶芯
        rimCol  = vec3(0.12, 0.24, 0.85);
        mainCol = vec3(0.30, 0.94, 1.00);
        coreCol = vec3(0.98, 1.00, 1.00);
    }

    vec3 col = mix(rimCol, mainCol, clamp(midBand, 0.0, 1.0));
    col = mix(col, coreCol, clamp(razorCore * 1.15 + fineStreak * 0.18 * u, 0.0, 1.0));
    col *= (1.15 + 0.55 * razorCore) * Intensity;

    float alpha = clamp(mask * vColor.a * (1.0 - Progress * 0.75), 0.0, 1.0);
    fragColor = vec4(col * alpha, alpha);
}

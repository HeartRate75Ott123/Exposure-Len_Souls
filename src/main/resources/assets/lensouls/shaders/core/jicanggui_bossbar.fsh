#version 150

// ============================================================================
//  季沧癸 - 定制动态能量流 Boss 血条着色器 (嵌入像素风冰火堕落冒险家血条槽内)
//  vUV.x ∈ [0,1] (左->右血量进度), vUV.y ∈ [0,1] (上->下)
//  功能：暗黑熔岩槽底 + 受击残影延迟扣血条 + 流动冰火/翠焰能量 + 50% 转阶段刻度 + 血量前沿高光火花
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float Time;
uniform float HpRatio;     // 当前真实血量比例 0..1
uniform float GhostRatio;  // 延迟回落的受击残影血量比例 0..1
uniform float PhaseMix;    // 0.0 = 阶段一 (绿刀×火手), 1.0 = 阶段二 (冰手×熔岩火刀)
uniform float HurtFlash;   // 受击瞬间闪白脉冲 0..1

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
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

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p *= 2.02;
        a *= 0.5;
    }
    return v;
}

void main() {
    float x = vUV.x;
    float y = vUV.y;

    // 1. 槽内深渊暗底（微弱涌动的黑曜暗纹 + 上下内阴影）
    float bevel = smoothstep(0.0, 0.22, y) * smoothstep(1.0, 0.78, y);
    float bgSmoke = fbm(vec2(x * 6.0 - Time * 0.45, y * 3.0));
    vec3 col = vec3(0.05, 0.055, 0.075) + vec3(0.04, 0.03, 0.05) * bgSmoke;
    col *= (0.65 + 0.35 * bevel);

    // 2. 延迟扣血残影条（金红灼热残影，魂系打击感！）
    if (x <= GhostRatio && x > HpRatio) {
        float gPulse = 0.78 + 0.22 * sin(Time * 14.0 + x * 24.0);
        vec3 ghostCol = mix(vec3(0.95, 0.72, 0.25), vec3(1.0, 0.94, 0.72), bevel);
        col = ghostCol * gPulse;
    }

    // 3. 当前真实血量流动能量体
    if (x <= HpRatio) {
        // 像素风微栅格化 + 流体涡旋噪声
        float flow1 = fbm(vec2(x * 9.5 - Time * 1.45, y * 4.2 + sin(x * 7.0 + Time) * 0.28));
        float flow2 = fbm(vec2(x * 16.0 + Time * 1.15, y * 5.5 - Time * 0.65));
        float energy = clamp(flow1 * 0.65 + flow2 * 0.55, 0.0, 1.0);

        // 阶段一配色：左翠绿剑气 -> 右炽焰橙红（呼应 绿刀 × 火手）
        vec3 p1Left  = mix(vec3(0.06, 0.58, 0.34), vec3(0.32, 1.00, 0.60), energy);
        vec3 p1Right = mix(vec3(0.86, 0.20, 0.05), vec3(1.00, 0.68, 0.16), energy);
        vec3 p1Col = mix(p1Left, p1Right, smoothstep(0.18, 0.85, x));

        // 阶段二配色：左极光寒冰 -> 右狂暴黑曜熔岩（呼应 冰手 × 熔岩火刀 + 冰火血条框！）
        vec3 p2Left  = mix(vec3(0.08, 0.45, 0.92), vec3(0.45, 0.96, 1.00), energy);
        vec3 p2Right = mix(vec3(0.75, 0.08, 0.06), vec3(1.00, 0.56, 0.06), energy);
        // 冰火交汇中心涌动白金电弧
        float clash = exp(-pow((x - 0.5 + (flow1 - 0.5) * 0.12) / 0.075, 2.0));
        vec3 p2Col = mix(p2Left, p2Right, smoothstep(0.34, 0.66, x));
        p2Col += vec3(1.0, 0.95, 0.82) * clash * 0.55;

        vec3 fillCol = mix(p1Col, p2Col, PhaseMix);

        // 纵向高光玻璃光泽带 + 底部深色厚重感
        float sheen = exp(-pow((y - 0.28) / 0.18, 2.0)) * 0.38;
        float sweep = exp(-pow(fract(x * 0.85 - Time * 0.38) - 0.5, 2.0) / 0.008) * 0.35;
        fillCol = fillCol * (0.68 + 0.42 * bevel) + vec3(1.0) * (sheen + sweep);

        // 血量前沿炽白能量刃光（随血量边缘灼烧跳动）
        float tipDist = max(0.0, HpRatio - x);
        float frontGlow = exp(-tipDist * 42.0) * (0.85 + 0.25 * sin(Time * 22.0 + y * 10.0));
        fillCol += vec3(1.0, 0.97, 0.86) * frontGlow * 0.85;

        // 受击瞬间闪白冲击
        fillCol = mix(fillCol, vec3(1.0, 0.98, 0.94), HurtFlash * 0.65);

        col = fillCol;
    }

    // 4. 50% 转阶段阈值菱形分割刻度（阶段一时高亮提醒）
    if (PhaseMix < 0.95) {
        float notchDist = abs(x - 0.50);
        float notch = smoothstep(0.009, 0.002, notchDist) * (1.0 - PhaseMix);
        col = mix(col, vec3(1.0, 0.92, 0.68), notch * 0.85);
    }

    fragColor = vec4(col, vColor.a);
}

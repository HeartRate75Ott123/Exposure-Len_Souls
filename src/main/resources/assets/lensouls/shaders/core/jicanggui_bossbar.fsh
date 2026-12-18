#version 150

// ============================================================================
//  季沧癸 - 定制动态能量流 Boss 血条着色器 (适配 376×64 宽幅冰火浪潮×兜帽冒险家血条槽)
//  vUV.x ∈ [0,1] (左->右血量进度), vUV.y ∈ [0,1] (上->下)
//  功能：深海黑曜暗底 + 抗锯齿受击延迟扣血残影 + 宽幅流体浪潮能量 + 50% 镶嵌式金钻卡扣 + 前沿刃光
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
        p = p * 2.02 + vec2(11.3, 6.7);
        a *= 0.5;
    }
    return v;
}

// 镶嵌在血槽上下内缘的平滑抗锯齿 50% 转阶段金钻卡扣（正对中央兜帽徽章下方）
void applyPhaseNotch(inout vec3 col, float x, float y, float markX, float strength) {
    float dx = abs(x - markX) * 7.2;
    float dTop = dx + y * 1.15;
    float dBot = dx + (1.0 - y) * 1.15;
    float d = min(dTop, dBot);

    float aa = max(0.018, fwidth(d) * 1.35);
    float outline = smoothstep(0.32 + aa, 0.26 - aa, d);
    float fill    = smoothstep(0.24 + aa, 0.18 - aa, d);
    float spec    = smoothstep(0.14 + aa, 0.06 - aa, d);

    col = mix(col, vec3(0.04, 0.045, 0.07), outline * 0.90 * strength);
    col = mix(col, vec3(0.96, 0.78, 0.34),  fill * 0.96 * strength);
    col = mix(col, vec3(1.00, 0.96, 0.80),  spec * 0.72 * strength);
}

void main() {
    float x = vUV.x;
    float y = vUV.y;
    float aaX = max(0.0032, fwidth(x) * 1.25);

    // 立体内凹槽阴影（顶部深槽影 + 底部微反光 + 左右内缘收暗）
    float topShadow = smoothstep(0.0, 0.24, y);
    float botShadow = smoothstep(1.0, 0.78, y);
    float edgeVignette = smoothstep(0.0, 0.020, x) * smoothstep(1.0, 0.980, x);
    float cavity = topShadow * botShadow * (0.76 + 0.24 * edgeVignette);

    // 1. 槽内深渊暗底（适配 284×24 宽幅比例的深海暗纹）
    float bgSmoke = fbm(vec2(x * 10.5 - Time * 0.42, y * 2.2));
    float bgWave = exp(-pow((y - (0.52 + 0.12 * sin(x * 11.0 - Time * 0.85))) / 0.24, 2.0));
    vec3 col = vec3(0.032, 0.038, 0.058)
             + vec3(0.028, 0.032, 0.048) * bgSmoke
             + vec3(0.020, 0.055, 0.075) * bgWave * 0.30;
    col *= (0.58 + 0.42 * cavity);

    // 2. 受击延迟扣血残影条（平滑抗锯齿金红灼热残影）
    float ghostMask = smoothstep(GhostRatio + aaX, GhostRatio - aaX, x)
                    * smoothstep(HpRatio - aaX, HpRatio + aaX, x);
    if (ghostMask > 0.001) {
        float gPulse = 0.82 + 0.18 * sin(Time * 13.0 + x * 28.0);
        vec3 ghostCol = mix(vec3(0.92, 0.34, 0.16), vec3(1.00, 0.86, 0.46), smoothstep(0.18, 0.82, y));
        col = mix(col, ghostCol * gPulse * (0.72 + 0.28 * cavity), ghostMask);
    }

    // 3. 当前真实血量流动能量体（宽幅浪潮丝滑流体 + 冰火对撞）
    float hpMask = smoothstep(HpRatio + aaX, HpRatio - aaX, x);
    if (hpMask > 0.001) {
        // 适配宽槽比例的流体涡旋噪声与双浪脉动
        float flow1 = fbm(vec2(x * 13.5 - Time * 1.40, y * 2.6 + sin(x * 9.0 + Time * 1.05) * 0.24));
        float flow2 = fbm(vec2(x * 22.0 + Time * 1.05, y * 3.4 - Time * 0.60));
        float energy = smoothstep(0.16, 0.86, flow1 * 0.60 + flow2 * 0.46);

        // 呼应外框浪潮缠绕感的槽内流动浪带
        float waveY1 = 0.50 + 0.16 * sin(x * 14.0 - Time * 3.0 + flow1 * 1.8);
        float tideRibbon = exp(-pow((y - waveY1) / 0.14, 2.0));

        // 阶段一配色：左翠绿剑气 -> 右炽焰橙红（呼应 绿刀 × 火手）
        vec3 p1Left  = mix(vec3(0.05, 0.52, 0.32), vec3(0.28, 0.96, 0.58), energy);
        vec3 p1Right = mix(vec3(0.84, 0.18, 0.06), vec3(1.00, 0.66, 0.16), energy);
        vec3 p1Col = mix(p1Left, p1Right, smoothstep(0.18, 0.84, x));
        p1Col += mix(vec3(0.32, 1.00, 0.72), vec3(1.00, 0.82, 0.36), smoothstep(0.25, 0.75, x)) * tideRibbon * 0.22;

        // 阶段二配色：左极光寒冰 -> 右狂暴黑曜熔岩（呼应 左冰右火浪潮外框！）
        vec3 p2Left  = mix(vec3(0.06, 0.38, 0.86), vec3(0.36, 0.94, 1.00), energy);
        vec3 p2Right = mix(vec3(0.74, 0.08, 0.06), vec3(1.00, 0.54, 0.08), energy);
        float clashCenter = 0.50 + (flow1 - 0.50) * 0.09;
        float clash = exp(-pow((x - clashCenter) / 0.055, 2.0));
        vec3 p2Col = mix(p2Left, p2Right, smoothstep(0.35, 0.65, x));
        p2Col += mix(vec3(0.45, 0.96, 1.00), vec3(1.00, 0.78, 0.30), smoothstep(0.35, 0.65, x)) * tideRibbon * 0.24;
        p2Col += vec3(1.00, 0.96, 0.84) * clash * 0.50;

        vec3 fillCol = mix(p1Col, p2Col, PhaseMix);

        // 顶部玻璃高光线 + 柔和流光扫过
        float topGlass = exp(-pow((y - 0.20) / 0.09, 2.0)) * 0.26;
        float sweepPos = fract(Time * 0.30);
        float sweep = exp(-pow(x - sweepPos, 2.0) / 0.0020) * 0.24;
        fillCol = fillCol * (0.64 + 0.40 * cavity) + vec3(1.00, 0.98, 0.94) * (topGlass + sweep * (0.60 + 0.40 * tideRibbon));

        // 血量前沿利落炽白能量切刃
        float tipDist = max(0.0, HpRatio - x);
        float frontGlow = exp(-tipDist * 68.0) * (0.84 + 0.16 * sin(Time * 20.0 + y * 9.0));
        fillCol += vec3(1.00, 0.96, 0.84) * frontGlow * 0.72;

        // 受击瞬间干净高光反馈
        fillCol = mix(fillCol, vec3(1.00, 0.98, 0.94), HurtFlash * 0.52);

        col = mix(col, fillCol, hpMask);
    }

    // 4. 50% 转阶段阈值镶嵌式金钻卡扣（阶段一时高亮提醒，正对中央兜帽徽章）
    if (PhaseMix < 0.95) {
        applyPhaseNotch(col, x, y, 0.50, 1.0 - PhaseMix);
    }

    fragColor = vec4(col, vColor.a);
}

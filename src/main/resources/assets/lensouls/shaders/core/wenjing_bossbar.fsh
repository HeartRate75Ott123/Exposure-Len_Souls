#version 150

// ============================================================================
//  文镜 - 3A 级丝滑动态能量流 Boss 血条着色器 (嵌入 376x64 机誓×秘仪像素血条框内槽)
//  vUV.x ∈ [0,1] (左->右血量进度), vUV.y ∈ [0,1] (上->下)
//  特性：
//    - 零像素量化锯齿、零硬方格噪点、零摩尔纹，全程连续解析抗锯齿
//    - 三阶段高对比度流体（P1 深靛电青 / P2 相位深蓝高频流 / P3 淬金×电青双螺旋）
//    - <15% 绝命终结技解锁态自动切换高频超频脉冲
//    - 70% / 35% 镶嵌式上下边缘精工金钻刻度卡扣（平滑抗锯齿）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float HpRatio;      // 当前真实血量比例 0..1
uniform float GhostRatio;   // 受击延迟扣血残影 0..1
uniform float PhaseMix;     // 0.0 = 一阶段, 0.5 = 二阶段, 1.0 = 三阶段
uniform float OverloadMix;  // 0..1 能源过载瘫痪短路警告
uniform float HurtFlash;    // 0..1 受击瞬间闪白冲击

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
        p = p * 2.03 + vec2(13.7, 7.3);
        a *= 0.5;
    }
    return v;
}

// 镶嵌在血槽上下内缘的平滑抗锯齿精工金钻卡扣
void applyRimNotch(inout vec3 col, float x, float y, float markX, vec3 goldCol) {
    float dx = abs(x - markX) * 5.6;
    float dTop = dx + y * 1.18;
    float dBot = dx + (1.0 - y) * 1.18;
    float d = min(dTop, dBot);

    float aa = max(0.018, fwidth(d) * 1.35);
    float outline = smoothstep(0.30 + aa, 0.25 - aa, d);
    float fill    = smoothstep(0.22 + aa, 0.17 - aa, d);
    float spec    = smoothstep(0.13 + aa, 0.06 - aa, d);

    col = mix(col, vec3(0.04, 0.05, 0.08), outline * 0.90);
    col = mix(col, goldCol, fill * 0.96);
    col = mix(col, vec3(1.00, 0.96, 0.78), spec * 0.65);
}

void main() {
    float x = vUV.x;
    float y = vUV.y;
    vec2 uv = vec2(x, y);
    float aaX = max(0.0035, fwidth(x) * 1.25);

    // 立体内凹槽阴影（顶部深槽影 + 底部微反光 + 左右内缘收暗）
    float topShadow = smoothstep(0.0, 0.24, y);
    float botShadow = smoothstep(1.0, 0.78, y);
    float edgeVignette = smoothstep(0.0, 0.024, x) * smoothstep(1.0, 0.976, x);
    float cavity = topShadow * botShadow * (0.76 + 0.24 * edgeVignette);

    // 1. 黑曜科技底槽（丝滑暗靛流体，零方格锯齿）
    float bgFlow = fbm(vec2(uv.x * 5.5 - Time * 0.32, uv.y * 2.8));
    float bgRibbon = exp(-pow((y - (0.50 + 0.12 * sin(uv.x * 8.0 - Time * 0.9))) / 0.22, 2.0));
    vec3 col = vec3(0.022, 0.032, 0.058)
             + vec3(0.008, 0.046, 0.088) * bgFlow
             + vec3(0.004, 0.075, 0.120) * bgRibbon * 0.35;
    col *= (0.56 + 0.44 * cavity);

    // 2. 受击延迟扣血残影条（平滑抗锯齿明金-绯红残迹）
    float ghostMask = smoothstep(GhostRatio + aaX, GhostRatio - aaX, x)
                    * smoothstep(HpRatio - aaX, HpRatio + aaX, x);
    if (ghostMask > 0.001) {
        float gWave = 0.84 + 0.16 * sin(uv.x * 26.0 + Time * 10.0);
        vec3 ghostCol = mix(vec3(0.86, 0.15, 0.28), vec3(1.00, 0.78, 0.24), smoothstep(0.15, 0.85, y));
        col = mix(col, ghostCol * gWave * (0.70 + 0.30 * cavity), ghostMask);
    }

    // 3. 当前真实血量流动能量体（平滑抗锯齿前沿 + 高对比丝滑流体）
    float hpMask = smoothstep(HpRatio + aaX, HpRatio - aaX, x);
    if (hpMask > 0.001) {
        // 三阶段 <15% 绝命超频态加速系数
        float desperate = smoothstep(0.18, 0.12, HpRatio) * smoothstep(0.70, 0.98, PhaseMix);
        float flowSpd = 1.0 + desperate * 1.15;

        float f1 = fbm(vec2(uv.x * 9.0 - Time * 1.35 * flowSpd, uv.y * 3.2 + sin(uv.x * 6.0 + Time * 1.1) * 0.22));
        float f2 = fbm(vec2(uv.x * 16.5 + Time * 0.95 * flowSpd, uv.y * 4.2 - Time * 0.55));
        float energy = smoothstep(0.16, 0.86, f1 * 0.58 + f2 * 0.46);

        // 丝滑横向高能电流主脉
        float coreWaveY = 0.50 + 0.15 * sin(uv.x * 12.0 - Time * 3.2 * flowSpd + f1 * 1.6);
        float coreRibbon = exp(-pow((y - coreWaveY) / 0.14, 2.0));
        float subWaveY = 0.50 - 0.13 * sin(uv.x * 16.0 - Time * 4.4 * flowSpd);
        float subRibbon = exp(-pow((y - subWaveY) / 0.09, 2.0)) * 0.45;

        // 一阶段（秘仪校律）：深靛蓝底 -> 饱满电青核心 -> 清澈青丝
        vec3 p1Col = mix(vec3(0.015, 0.19, 0.46), vec3(0.00, 0.74, 0.94), energy);
        p1Col += vec3(0.14, 0.88, 1.00) * (coreRibbon * 0.34 + subRibbon * 0.18);

        // 二阶段（相位猎群）：深海蓝紫底 -> 锋利相位电青 -> 丝滑相位脉冲波
        vec3 p2Col = mix(vec3(0.05, 0.14, 0.56), vec3(0.04, 0.80, 0.98), energy);
        float phaseRipple = smoothstep(0.58, 0.96, sin(uv.x * 22.0 - Time * 5.8 + f1 * 3.2));
        p2Col += vec3(0.20, 0.92, 1.00) * (coreRibbon * 0.28 + phaseRipple * 0.24 + subRibbon * 0.16);

        // 三阶段（超频构筑）：机誓淬金 × 秘仪电青丝滑双螺旋反应炉
        float helix = 0.5 + 0.5 * sin(uv.x * 17.0 - Time * 4.2 * flowSpd + (uv.y - 0.5) * 5.4);
        vec3 p3Cyan = mix(vec3(0.00, 0.38, 0.76), vec3(0.06, 0.88, 1.00), energy);
        vec3 p3Gold = mix(vec3(0.66, 0.36, 0.04), vec3(0.98, 0.80, 0.18), energy);
        vec3 p3Col = mix(p3Cyan, p3Gold, smoothstep(0.22, 0.78, helix));
        float seam = exp(-pow((helix - 0.5) / 0.11, 2.0)) * (0.30 + 0.25 * desperate);
        p3Col += vec3(1.00, 0.94, 0.72) * seam;

        vec3 fillCol;
        if (PhaseMix < 0.5) {
            fillCol = mix(p1Col, p2Col, PhaseMix * 2.0);
        } else {
            fillCol = mix(p2Col, p3Col, (PhaseMix - 0.5) * 2.0);
        }

        // <15% 终结技超频呼吸高亮
        if (desperate > 0.01) {
            float ocPulse = 0.5 + 0.5 * sin(Time * 14.0 - uv.x * 16.0);
            fillCol += vec3(0.95, 0.75, 0.22) * desperate * ocPulse * 0.24;
        }

        // 过载瘫痪期间：平滑流动的绯红琥珀短路警报波（无锯齿方格）
        if (OverloadMix > 0.01) {
            float ovWave = 0.5 + 0.5 * sin(uv.x * 24.0 - Time * 18.0 + f1 * 4.0);
            float alarm = 0.55 + 0.45 * sin(Time * 18.0);
            vec3 ovCol = mix(vec3(0.86, 0.12, 0.22), vec3(0.98, 0.74, 0.18), smoothstep(0.35, 0.75, ovWave));
            fillCol = mix(fillCol, ovCol, OverloadMix * (0.52 + 0.34 * alarm));
        }

        // 细腻顶部玻璃反光线 + 柔和流光扫过
        float topGlass = exp(-pow((y - 0.18) / 0.075, 2.0)) * 0.22;
        float sweepPos = fract(Time * (0.28 + 0.18 * desperate));
        float sweep = exp(-pow(x - sweepPos, 2.0) / 0.0022) * 0.22;

        fillCol = fillCol * (0.62 + 0.42 * cavity)
                + vec3(0.72, 0.95, 1.00) * (topGlass + sweep * (0.55 + 0.45 * coreRibbon));

        // 血量前沿利落电光切刃
        float tipDist = max(0.0, HpRatio - x);
        float frontEdge = exp(-tipDist * 75.0) * (0.82 + 0.18 * sin(Time * 20.0 + y * 8.0));
        fillCol += mix(vec3(0.78, 0.97, 1.00), vec3(1.00, 0.88, 0.45), desperate) * frontEdge * 0.65;

        // 受击瞬间干净高光反馈
        fillCol = mix(fillCol, vec3(0.90, 0.98, 1.00), HurtFlash * 0.42);

        col = mix(col, fillCol, hpMask);
    }

    // 4. 70%（二阶段）与 35%（三阶段）镶嵌式上下内缘精工金钻刻度卡扣
    if (HpRatio > 0.70) {
        applyRimNotch(col, x, y, 0.70, vec3(0.92, 0.76, 0.34));
    }
    if (HpRatio > 0.35) {
        applyRimNotch(col, x, y, 0.35, vec3(1.00, 0.78, 0.22));
    }

    fragColor = vec4(col, vColor.a);
}

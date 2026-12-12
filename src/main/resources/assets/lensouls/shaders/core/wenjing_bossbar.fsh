#version 150

// ============================================================================
//  文镜 - 精工像素风动态能量流 Boss 血条着色器 (嵌入 188x32 机誓×秘仪像素血条框内槽)
//  vUV.x ∈ [0,1] (左->右血量进度), vUV.y ∈ [0,1] (上->下)
//  升级特性：
//    - 像素对齐深邃内凹槽底 + 锐利玻璃反光高光带（告别模糊泛白团块）
//    - 三阶段高对比度能量流（P1 深靛电青电路 / P2 相位深蓝高频流 / P3 机誓流金×秘仪电青双螺旋）
//    - 70% / 35% 镶嵌式上下边缘精工金钻刻度卡扣（彻底替代敷衍的竖直黄线！）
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
        p *= 2.02;
        a *= 0.5;
    }
    return v;
}

// 镶嵌在血槽上下内缘的精工金钻卡扣（带 1px 暗黑曜石金属描边，与像素外框融为一体）
void applyRimNotch(inout vec3 col, float x, float y, float markX, vec3 goldCol) {
    float dx = abs(x - markX) * 5.2;
    float dTop = dx + y * 1.15;
    float dBot = dx + (1.0 - y) * 1.15;
    float d = min(dTop, dBot);

    float outline = smoothstep(0.32, 0.25, d);
    float fill    = smoothstep(0.24, 0.17, d);
    float spec    = smoothstep(0.14, 0.06, d);

    col = mix(col, vec3(0.05, 0.06, 0.09), outline * 0.88);
    col = mix(col, goldCol, fill * 0.96);
    col = mix(col, vec3(1.0, 0.97, 0.80), spec * 0.65);
}

void main() {
    float x = vUV.x;
    float y = vUV.y;

    // 轻微像素格量化坐标，让内部能量质感与 188x32 像素风金属边框完美统一
    vec2 pxUV = vec2(floor(x * 136.0) / 136.0, floor(y * 12.0) / 12.0);
    vec2 uv = mix(vec2(x, y), pxUV, 0.52);

    // 立体内凹槽阴影（顶部深槽影 + 底部微反光 + 左右内缘收暗）
    float topShadow = smoothstep(0.0, 0.22, y);
    float botShadow = smoothstep(1.0, 0.78, y);
    float edgeVignette = smoothstep(0.0, 0.025, x) * smoothstep(1.0, 0.975, x);
    float cavity = topShadow * botShadow * (0.78 + 0.22 * edgeVignette);

    // 1. 黑曜科技底槽（细腻暗青像素格电路纹理）
    float cellGrid = step(0.86, fract(pxUV.x * 34.0)) * 0.25 + step(0.82, fract(pxUV.y * 4.0)) * 0.25;
    float circuitPulse = step(0.88, fract(pxUV.x * 18.0 - floor(Time * 4.0) * 0.06)) * step(0.42, abs(y - 0.5));
    float bgFlow = fbm(vec2(uv.x * 6.5 - Time * 0.35, uv.y * 3.0));
    vec3 col = vec3(0.026, 0.036, 0.062)
             + vec3(0.010, 0.048, 0.082) * bgFlow
             + vec3(0.00, 0.16, 0.22) * (cellGrid * 0.30 + circuitPulse * 0.45);
    col *= (0.58 + 0.42 * cavity);

    // 2. 受击延迟扣血残影条（锋利明金-绯红能量残迹）
    if (x <= GhostRatio && x > HpRatio) {
        float gStripe = 0.78 + 0.22 * sin(pxUV.x * 48.0 + Time * 14.0);
        vec3 ghostCol = mix(vec3(0.88, 0.16, 0.28), vec3(1.00, 0.78, 0.24), smoothstep(0.18, 0.82, y));
        col = ghostCol * gStripe * (0.68 + 0.32 * cavity);
    }

    // 3. 当前真实血量流动能量体（高对比深浅层次，绝不泛白发糊）
    if (x <= HpRatio) {
        float f1 = fbm(vec2(uv.x * 11.0 - Time * 1.45, uv.y * 3.6 + sin(uv.x * 7.0 + Time) * 0.20));
        float f2 = fbm(vec2(uv.x * 20.0 + Time * 1.05, uv.y * 5.0 - Time * 0.65));
        float energy = smoothstep(0.18, 0.88, f1 * 0.60 + f2 * 0.48);

        // 细锐横向高能电流丝（替代过去一团糊的泛白光斑）
        float coreRibbon = exp(-pow((y - (0.50 + 0.14 * sin(uv.x * 14.0 - Time * 3.4))) / 0.13, 2.0));
        float microSpark = step(0.86, hash21(vec2(floor(x * 68.0 - Time * 10.0), floor(y * 8.0)))) * 0.32;

        // 一阶段（秘仪校律）：深靛蓝底 -> 高饱和电青核心 -> 明亮青丝
        vec3 p1Col = mix(vec3(0.015, 0.20, 0.46), vec3(0.00, 0.76, 0.94), energy);
        p1Col += vec3(0.18, 0.92, 1.00) * coreRibbon * 0.34;
        p1Col += vec3(0.65, 0.96, 1.00) * microSpark * 0.45;

        // 二阶段（相位猎群）：深海蓝紫底 -> 锋利相位电青 -> 高速相位脉冲纹
        vec3 p2Col = mix(vec3(0.04, 0.14, 0.56), vec3(0.06, 0.82, 0.98), energy);
        float phaseRipple = smoothstep(0.66, 0.96, sin(uv.x * 28.0 - Time * 6.5 + f1 * 3.5));
        p2Col += vec3(0.24, 0.95, 1.00) * (coreRibbon * 0.28 + phaseRipple * 0.26);
        p2Col += vec3(0.70, 0.98, 1.00) * microSpark * 0.55;

        // 三阶段（超频构筑）：机誓淬金 × 秘仪电青高对比双螺旋反应炉！
        float helix = 0.5 + 0.5 * sin(uv.x * 19.0 - Time * 4.4 + (uv.y - 0.5) * 5.6);
        vec3 p3Cyan = mix(vec3(0.00, 0.42, 0.78), vec3(0.10, 0.90, 1.00), energy);
        vec3 p3Gold = mix(vec3(0.68, 0.38, 0.04), vec3(0.98, 0.80, 0.18), energy);
        vec3 p3Col = mix(p3Cyan, p3Gold, smoothstep(0.24, 0.76, helix));
        float seam = exp(-pow((helix - 0.5) / 0.10, 2.0)) * 0.34;
        p3Col += vec3(1.00, 0.95, 0.78) * seam;

        vec3 fillCol;
        if (PhaseMix < 0.5) {
            fillCol = mix(p1Col, p2Col, PhaseMix * 2.0);
        } else {
            fillCol = mix(p2Col, p3Col, (PhaseMix - 0.5) * 2.0);
        }

        // 过载瘫痪期间：绯红琥珀短路警报条
        if (OverloadMix > 0.01) {
            float glitch = step(0.58, hash21(vec2(floor(x * 24.0), floor(Time * 16.0))));
            float alarm = 0.5 + 0.5 * sin(Time * 20.0);
            vec3 ovCol = mix(vec3(0.88, 0.12, 0.22), vec3(0.98, 0.74, 0.16), glitch);
            fillCol = mix(fillCol, ovCol, OverloadMix * (0.58 + 0.32 * alarm));
        }

        // 锐利细长顶缘玻璃反光线 + 细腻扫光脉冲（严格控制在顶部 2px 带宽，绝不糊成一片白）
        float topGlass = exp(-pow((y - 0.17) / 0.065, 2.0)) * 0.24;
        float sweep = exp(-pow(fract(x * 0.95 - Time * 0.34) - 0.5, 2.0) / 0.0012) * 0.22;
        float scanLine = 0.92 + 0.08 * sin(y * 36.0);

        fillCol = fillCol * (0.62 + 0.42 * cavity) * scanLine
                + vec3(0.75, 0.96, 1.00) * (topGlass + sweep * (0.5 + 0.5 * coreRibbon));

        // 血量前沿利落电光能量切刃（紧贴当前血量边界）
        float tipDist = max(0.0, HpRatio - x);
        float frontEdge = exp(-tipDist * 82.0) * (0.80 + 0.20 * sin(Time * 22.0 + y * 10.0));
        fillCol += vec3(0.82, 0.98, 1.00) * frontEdge * 0.72;

        // 受击瞬间干净高光反馈
        fillCol = mix(fillCol, vec3(0.92, 0.99, 1.00), HurtFlash * 0.48);

        col = fillCol;
    }

    // 4. 70%（二阶段）与 35%（三阶段）镶嵌式上下内缘精工金钻刻度卡扣（绝不用敷衍的竖通黄线！）
    if (HpRatio > 0.70) {
        applyRimNotch(col, x, y, 0.70, vec3(0.92, 0.76, 0.34));
    }
    if (HpRatio > 0.35) {
        applyRimNotch(col, x, y, 0.35, vec3(1.00, 0.78, 0.22));
    }

    fragColor = vec4(col, vColor.a);
}

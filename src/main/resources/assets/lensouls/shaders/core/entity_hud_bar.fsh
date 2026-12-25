#version 150

// ============================================================================
//  特化实体 HUD 液态血条 & 生物韧性条着色器（高光璀璨流体版）
//  HudBarMode:
//    0.0 = 血条（璀璨宝石红/绯红液态流动 + 弯月液面前沿 + 内部折射波带 + 延迟掉血残影）
//    1.0 = 生物韧性条常态（璀璨淬金流光能量）
//    2.0 = 生物韧性破防定身态（电青冰蓝虚弱脉冲）
//    3.0 = 生物韧性削韧无敌白霸体（银白高能护膜）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float HudTime;
uniform float HudFillRatio;
uniform float HudGhostRatio;
uniform float HudBarMode;
uniform float HudHurtFlash;
uniform vec2 HudBarSize;
uniform float HudAlpha;

float hudHash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float hudNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hudHash21(i), hudHash21(i + vec2(1.0, 0.0)), f.x),
        mix(hudHash21(i + vec2(0.0, 1.0)), hudHash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

float hudFbm2(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * hudNoise2(p);
        p = p * 2.04 + vec2(11.3, 6.7);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec2 sz = max(HudBarSize, vec2(8.0, 4.0));
    float x = vUV.x;
    float y = vUV.y;
    vec2 px = vUV * sz;
    float aaX = max(0.004, 1.15 / sz.x);

    // 立体玻璃内槽明暗
    float topCav = smoothstep(0.0, 0.22, y);
    float botCav = smoothstep(1.0, 0.80, y);
    float cavity = 0.72 + 0.28 * topCav * botCav;

    // 1. 深邃通透暗底槽（带微弱流体底纹，不死黑）
    float bgFlow = hudFbm2(vec2(x * 7.0 - HudTime * 0.35, y * 2.5));
    vec3 col = vec3(0.055, 0.062, 0.088) + vec3(0.032, 0.036, 0.052) * bgFlow;
    col *= cavity;

    // 液态弯月波浪前沿（血条在非满/非空态呈现细腻动态液面波动）
    float isHp = step(HudBarMode, 0.5);
    float edgeLive = smoothstep(0.015, 0.05, HudFillRatio) * smoothstep(0.995, 0.96, HudFillRatio);
    float waveAmp = (0.0085 * isHp + 0.003 * (1.0 - isHp)) * edgeLive;
    float waveEdge = clamp(
        HudFillRatio + waveAmp * sin(y * 8.5 - HudTime * 5.2 + sin(HudTime * 2.3) * 0.8),
        0.0, 1.0
    );

    // 2. 延迟扣血残影（与 waveEdge 严丝合缝，零黑缝）
    float ghostMask = smoothstep(HudGhostRatio + aaX, HudGhostRatio - aaX, x)
                    * smoothstep(waveEdge - aaX, waveEdge + aaX, x);
    if (ghostMask > 0.001) {
        float gPulse = 0.86 + 0.14 * sin(HudTime * 11.0 + x * 24.0);
        vec3 gCol = isHp > 0.5
            ? mix(vec3(0.98, 0.42, 0.28), vec3(1.00, 0.86, 0.52), smoothstep(0.15, 0.85, y))
            : mix(vec3(0.95, 0.84, 0.45), vec3(1.00, 0.96, 0.80), smoothstep(0.15, 0.85, y));
        col = mix(col, gCol * gPulse * (0.78 + 0.22 * cavity), ghostMask);
    }

    // 3. 主液态能量体（高饱和、高亮泽、多层折射丝带）
    float fillMask = smoothstep(waveEdge + aaX, waveEdge - aaX, x);
    if (fillMask > 0.001) {
        float aspect = sz.x / max(1.0, sz.y);
        float uScale = clamp(aspect * 0.65, 3.0, 11.0);

        // 双层对流液体涡旋
        float f1 = hudFbm2(vec2(x * uScale - HudTime * 1.15, y * 2.6 + sin(x * 8.0 + HudTime * 1.6) * 0.22));
        float f2 = hudFbm2(vec2(x * uScale * 1.7 + HudTime * 0.82, y * 3.4 - HudTime * 0.55));
        float liq = smoothstep(0.14, 0.88, f1 * 0.56 + f2 * 0.48);

        // 双道液态内部折射光带（营造晶莹流动液体感）
        float waveY1 = 0.48 + 0.18 * sin(x * 11.0 - HudTime * 3.4 + f1 * 2.4);
        float dy1 = (y - waveY1) / 0.14;
        float ribbon1 = exp(-(dy1 * dy1));
        float waveY2 = 0.54 - 0.16 * cos(x * 16.0 - HudTime * 4.6 + f2 * 2.0);
        float dy2 = (y - waveY2) / 0.11;
        float ribbon2 = exp(-(dy2 * dy2));

        // 细微漂浮液泡高光点
        vec2 bubGrid = vec2(x * uScale * 2.4 - HudTime * 0.9, y * 3.5 + sin(x * 12.0 + HudTime) * 0.2);
        vec2 bubCell = floor(bubGrid);
        vec2 bubF = fract(bubGrid) - 0.5;
        float bubRnd = hudHash21(bubCell);
        float bub = step(0.76, bubRnd) * exp(-dot(bubF, bubF) * 28.0) * 0.42;

        vec3 fillCol;
        vec3 hiCol;

        if (HudBarMode < 0.5) {
            // 血条：璀璨红宝石 -> 炽烈鲜绯红 -> 玫瑰炽光（高亮透亮，不暗沉！）
            vec3 cDeep  = vec3(0.58, 0.05, 0.12);
            vec3 cMid   = vec3(0.94, 0.13, 0.22);
            vec3 cBright = vec3(1.00, 0.36, 0.32);
            fillCol = mix(cDeep, cMid, smoothstep(0.05, 0.65, liq));
            fillCol = mix(fillCol, cBright, smoothstep(0.58, 0.95, liq) * 0.72);
            hiCol = vec3(1.00, 0.76, 0.72);
            fillCol += vec3(1.00, 0.48, 0.42) * (ribbon1 * 0.36 + ribbon2 * 0.22);
            fillCol += vec3(1.00, 0.86, 0.82) * bub;
        } else if (HudBarMode < 1.5) {
            // 生物韧性常态：耀眼琥珀淬金流体
            vec3 cDeep  = vec3(0.62, 0.36, 0.04);
            vec3 cMid   = vec3(0.96, 0.68, 0.12);
            vec3 cBright = vec3(1.00, 0.90, 0.44);
            fillCol = mix(cDeep, cMid, smoothstep(0.05, 0.65, liq));
            fillCol = mix(fillCol, cBright, smoothstep(0.55, 0.95, liq) * 0.75);
            hiCol = vec3(1.00, 0.96, 0.78);
            fillCol += vec3(1.00, 0.88, 0.48) * (ribbon1 * 0.36 + ribbon2 * 0.20);
            fillCol += vec3(1.00, 0.98, 0.85) * bub;
        } else if (HudBarMode < 2.5) {
            // 生物韧性破防定身：冰裂电青虚弱脉冲
            float pulse = 0.72 + 0.28 * sin(HudTime * 9.0 - x * 14.0);
            fillCol = mix(vec3(0.10, 0.42, 0.74), vec3(0.32, 0.92, 1.00), liq) * pulse;
            hiCol = vec3(0.84, 0.98, 1.00);
            fillCol += hiCol * (ribbon1 * 0.38);
        } else {
            // 生物韧性削韧无敌白霸体：流动高能银白护膜
            float shimmer = 0.78 + 0.22 * sin(HudTime * 14.0 + x * 20.0);
            fillCol = mix(vec3(0.68, 0.78, 0.92), vec3(0.98, 0.99, 1.00), liq) * shimmer;
            hiCol = vec3(1.00, 1.00, 1.00);
            fillCol += hiCol * (ribbon1 * 0.35);
        }

        // 顶部晶莹玻璃液面高光 + 周期斜向流光掠过
        float dTopG = (y - 0.18) / 0.085;
        float topGlass = exp(-(dTopG * dTopG)) * 0.38;
        float dBotB = (y - 0.88) / 0.10;
        float botBounce = exp(-(dBotB * dBotB)) * 0.16;
        float sweepPos = fract(HudTime * 0.36);
        float dSwp = (x - sweepPos) / 0.075;
        float sweep = exp(-(dSwp * dSwp)) * 0.30;

        fillCol = fillCol * (0.76 + 0.32 * cavity)
                + hiCol * (topGlass + botBounce + sweep * (0.55 + 0.45 * ribbon1));

        // 液面前沿炽亮光泽切刃
        float tipDist = max(0.0, waveEdge - x);
        float frontGlow = exp(-tipDist * 38.0) * (0.85 + 0.15 * sin(HudTime * 16.0 + y * 9.0));
        fillCol += mix(hiCol, vec3(1.00, 0.98, 0.96), 0.55) * frontGlow * 0.72;

        // 受击瞬间清脆闪白反馈
        fillCol = mix(fillCol, vec3(1.00, 0.98, 0.96), clamp(HudHurtFlash, 0.0, 1.0) * 0.55);

        col = mix(col, fillCol, fillMask);
    }

    // 4. 1px 细腻银灰框线（无敌白霸体时高亮银白）
    float bEdge = max(
        max(step(px.x, 0.85), step(sz.x - 0.85, px.x)),
        max(step(px.y, 0.85), step(sz.y - 0.85, px.y))
    );
    vec3 frameCol = HudBarMode > 2.5 ? vec3(0.96, 0.99, 1.00) : vec3(0.72, 0.80, 0.90);
    col = mix(col, frameCol, bEdge * 0.78);

    fragColor = vec4(col, HudAlpha * vColor.a);
}

#version 150

// ============================================================================
//  Len Souls - 弱点透镜·超自然光学自动对焦着色器（SDF 精密矢量，扁平克制）
//
//  设计语言：高级相机自动对焦系统（区别于破坏性技能，克制辉光、极锐利可读）
//    1. 四角独立切角对焦框（带外侧短定位刻度耳，机械收拢急停）
//    2. 两段不同半径的精密青银对焦弧（反向轻转至锁焦瞬间咬合停顿）
//    3. 中心小型实心菱形 + 极细四向光学轴线（锁焦确认青白闪）
//    4. 统一色表：暗部 #194951 / 主体 #52C5D5 / 高光 #D3F5FA
//
//  GLSL 150 安全规范：全部自定义符号带 wf 前缀，smoothstep 严格 edge0 < edge1。
// ============================================================================

in vec2 wfUv;
out vec4 fragColor;

uniform float WfTime;
uniform float WfProgress;
uniform float WfAlpha;
uniform float WfSeed;

float wfSat(float x) {
    return clamp(x, 0.0, 1.0);
}

// 角度差绝对值（0..PI）
float wfAngDist(float a, float b) {
    return abs(atan(sin(a - b), cos(a - b)));
}

// 线段 SDF（精确无锯齿几何）
float wfSegDist(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float denom = max(1.0e-5, dot(ba, ba));
    float h = clamp(dot(pa, ba) / denom, 0.0, 1.0);
    return length(pa - ba * h);
}

// 精密抗锯齿线填充（严格 edge0 < edge1）
float wfStroke(float d, float halfW, float aa) {
    return 1.0 - smoothstep(max(0.0, halfW - aa), halfW + aa, d);
}

void main() {
    float u = wfSat(WfProgress);
    vec2 p = wfUv;
    float r = length(p);
    if (r > 1.02) discard;

    // 4 拍光学机械曲线：
    //   0.00..0.30 快速机械收拢并轻微过冲回弹（精准对焦咬合感）
    //   0.28..0.46 青白确认闪
    //   0.46..0.72 稳态定格可读
    //   0.72..1.00 利落轻扩淡出
    float lockRaw = wfSat(u / 0.30);
    float invLock = 1.0 - lockRaw;
    float lockEase = 1.0 - invLock * invLock * invLock;
    // 锁焦终点极短微回弹（过冲 -0.028 后回稳）
    float snapBounce = sin(wfSat((u - 0.24) / 0.16) * 3.1415926) * 0.030 * (1.0 - step(0.40, u));
    float exitExpand = smoothstep(0.72, 1.0, u);
    float env = smoothstep(0.0, 0.06, u) * (1.0 - smoothstep(0.74, 1.0, u));
    if (env < 0.004) discard;

    float confirm = smoothstep(0.24, 0.32, u) * (1.0 - smoothstep(0.34, 0.56, u));
    float aa = clamp(fwidth(r) * 1.10, 0.004, 0.022);

    // 统一色表：暗部 #194951 / 主体 #52C5D5 / 高光 #D3F5FA
    vec3 colDark  = vec3(0.098, 0.286, 0.318);
    vec3 colMain  = vec3(0.322, 0.773, 0.835);
    vec3 colHi    = vec3(0.827, 0.961, 0.980);
    vec3 colInk   = vec3(0.024, 0.090, 0.115);

    // ---- 1) 四角独立切角光学对焦框（利用对称象限 abs(p)） ----
    vec2 ap = abs(p);
    float boxR = mix(0.84, 0.50, lockEase) - snapBounce + exitExpand * 0.14;
    float armLen = 0.21;
    float bevel = 0.055; // 45° 外切角，工业精密感
    // 三段构成一枚切角对焦臂：水平臂 -> 45° 切角 -> 竖直臂
    vec2 vH0 = vec2(boxR - armLen, boxR);
    vec2 vH1 = vec2(boxR - bevel, boxR);
    vec2 vV1 = vec2(boxR, boxR - bevel);
    vec2 vV0 = vec2(boxR, boxR - armLen);
    float dBracket = min(
        wfSegDist(ap, vH0, vH1),
        min(wfSegDist(ap, vH1, vV1), wfSegDist(ap, vV1, vV0))
    );
    // 外侧短定位刻度耳（体现精密光学仪器）
    float dEar = wfSegDist(ap, vec2(boxR + 0.032, boxR - 0.032), vec2(boxR + 0.088, boxR - 0.088));
    float bracketFill = wfStroke(dBracket, 0.023, aa);
    float bracketBorder = wfStroke(dBracket, 0.039, aa * 1.3);
    float earFill = wfStroke(dEar, 0.012, aa) * 0.78;

    // ---- 2) 两段不同半径的精密光学对焦弧（反向轻转至锁焦瞬间停顿） ----
    float ang = atan(p.y, p.x);
    float rotOuter = (1.0 - lockEase) * 0.68 - exitExpand * 0.28 + WfSeed * 0.35;
    float rotInner = -(1.0 - lockEase) * 0.85 + exitExpand * 0.34 + WfSeed * 0.35;

    float rOuter = boxR * 0.79;
    float rInner = boxR * 0.60;
    // 外弧：对置两段 68° 弧线
    float daOut = min(wfAngDist(ang, 0.7854 + rotOuter), wfAngDist(ang, -2.3562 + rotOuter));
    float outerSpan = 1.0 - smoothstep(0.56, 0.62, daOut);
    float outerArc = wfStroke(abs(r - rOuter), 0.016, aa) * outerSpan;
    float outerArcInk = wfStroke(abs(r - rOuter), 0.028, aa * 1.3) * outerSpan;
    // 外弧附带极细刻度点（每 15° 一个小刻度）
    float tickPhase = abs(sin((ang - rotOuter) * 12.0));
    float outerTicks = wfStroke(abs(r - (rOuter + 0.030)), 0.014, aa)
                     * smoothstep(0.86, 0.96, tickPhase) * outerSpan * 0.65;

    // 内弧：错开 90° 的两段 54° 更细对焦弧
    float daIn = min(wfAngDist(ang, -0.7854 + rotInner), wfAngDist(ang, 2.3562 + rotInner));
    float innerSpan = 1.0 - smoothstep(0.42, 0.48, daIn);
    float innerArc = wfStroke(abs(r - rInner), 0.011, aa) * innerSpan * 0.85;

    // ---- 3) 极细四向光学轴线（仅留在内外弧之间，绝不穿过中心菱形） ----
    float axisH = wfStroke(ap.y, 0.0085, aa)
                * smoothstep(0.14, 0.17, ap.x) * (1.0 - smoothstep(boxR * 0.46, boxR * 0.50, ap.x));
    float axisV = wfStroke(ap.x, 0.0085, aa)
                * smoothstep(0.14, 0.17, ap.y) * (1.0 - smoothstep(boxR * 0.46, boxR * 0.50, ap.y));
    float axesMark = max(axisH, axisV) * 0.72;

    // ---- 4) 中心小型实心菱形 + 锁焦确认青白闪环 ----
    float diaD = ap.x + ap.y;
    float coreR = mix(0.052, 0.092, lockEase) + confirm * 0.018;
    float coreFill = 1.0 - smoothstep(max(0.0, coreR - aa), coreR + aa, diaD);
    float coreBorder = (1.0 - smoothstep(max(0.0, coreR + 0.016 - aa), coreR + 0.024 + aa, diaD)) * (1.0 - coreFill);

    // 锁焦确认瞬间的一圈极干净扁平脉冲细环（无廉价大光球）
    float pulseU = wfSat((u - 0.26) / 0.34);
    float pulseR = mix(0.12, boxR * 1.18, 1.0 - (1.0 - pulseU) * (1.0 - pulseU));
    float pulseRing = wfStroke(abs(r - pulseR), 0.013, aa * 1.4)
                    * smoothstep(0.0, 0.12, pulseU) * (1.0 - smoothstep(0.28, 1.0, pulseU)) * 0.85;

    // ---- 5) 暗部描边压底 + 克制高光合成（白天亮背景依然极度锐利） ----
    float inkLayer = max(max(bracketBorder, outerArcInk), coreBorder) * 0.72;
    float bodyLayer = clamp(bracketFill + earFill + outerArc + outerTicks + innerArc + axesMark, 0.0, 1.0);
    // 轻微的光学边缘暗晕（非常克制，只增强立体感不糊背景）
    float subtleGlow = exp(-dBracket * 22.0) * 0.18 + exp(-abs(diaD - coreR) * 26.0) * (0.14 + 0.24 * confirm);

    vec3 mainTone = mix(colMain, colHi, clamp(confirm * 0.62 + coreFill * 0.55 + pulseRing * 0.65, 0.0, 1.0));
    vec3 col = mix(colInk, colDark, clamp(subtleGlow * 1.4, 0.0, 1.0));
    float shapeMask = clamp(max(bodyLayer, max(coreFill, pulseRing)), 0.0, 1.0);
    col = mix(col, mainTone, shapeMask);
    // 确认闪瞬间在四角内侧与中心菱形给一抹极锐利的青白反光
    col += colHi * (confirm * (bracketFill * 0.24 + coreFill * 0.35) + pulseRing * 0.22);

    float alpha = clamp(max(inkLayer, max(shapeMask * 0.94, subtleGlow * 0.65)), 0.0, 0.96) * env * WfAlpha;
    if (alpha < 0.004) discard;
    fragColor = vec4(min(col * alpha, vec3(1.18)), alpha);
}

#version 150

// ============================================================================
//  Len Souls - N公司2级员工 光学取景对焦蓄力（SDF 预乘 Alpha，Iris 兼容）
//
//  极简纯净光学构图（去掉背景红光圈，仅保留冷银白精密取景结构 + 中心曝光闪光）：
//    Mode 0 = 主镜头口取景对焦盘
//      1. 四角 45° 切角冷白 [ ] 取景角标（机械急停收拢 + 微回弹，带克制暗钢细边防白天融背景）
//      2. 内侧极细双段冷银对焦弧 + 四向镂空光学轴线（干净通透）
//      3. 0.70..0.88 极短促单色冷白水平微切片错位（0.88 后骤然静止定格）
//      4. 中心曝光闪光（随蓄焦收束渐亮，临发 0.76..1.00 爆发锐利冷白星芒与横向快门光晕）
//    Mode 1 = 镜前深度引导副框（纯白小号 [ ] 角标 + 中心细点，沿光轴回缩合焦）
//
//  GLSL 150 安全规范：全部自定义符号带 nf 前缀，smoothstep 严格 edge0 < edge1，
//  无 pow 负底数，子函数严禁 discard / 写 fragColor。
// ============================================================================

in vec2 nfUv;
out vec4 fragColor;

uniform float NfProgress;
uniform float NfTime;
uniform float NfAlpha;
uniform float NfPhase;
uniform float NfMode;

float nfSat(float nfX) {
    return clamp(nfX, 0.0, 1.0);
}

float nfHash21(vec2 nfP) {
    vec3 nfP3 = fract(vec3(nfP.xyx) * 0.1031);
    nfP3 += dot(nfP3, nfP3.yzx + 33.33);
    return fract((nfP3.x + nfP3.y) * nfP3.z);
}

float nfAngDist(float nfA, float nfB) {
    return abs(atan(sin(nfA - nfB), cos(nfA - nfB)));
}

float nfSegDist(vec2 nfP, vec2 nfA, vec2 nfB) {
    vec2 nfPa = nfP - nfA;
    vec2 nfBa = nfB - nfA;
    float nfDen = max(1.0e-5, dot(nfBa, nfBa));
    float nfH = clamp(dot(nfPa, nfBa) / nfDen, 0.0, 1.0);
    return length(nfPa - nfBa * nfH);
}

float nfStroke(float nfD, float nfHalfW, float nfAa) {
    return 1.0 - smoothstep(max(0.0, nfHalfW - nfAa), nfHalfW + nfAa, nfD);
}

float nfBracketDist(vec2 nfAp, float nfBoxR, float nfArmLen, float nfBevel) {
    vec2 nfH0 = vec2(nfBoxR - nfArmLen, nfBoxR);
    vec2 nfH1 = vec2(nfBoxR - nfBevel, nfBoxR);
    vec2 nfV1 = vec2(nfBoxR, nfBoxR - nfBevel);
    vec2 nfV0 = vec2(nfBoxR, nfBoxR - nfArmLen);
    return min(
        nfSegDist(nfAp, nfH0, nfH1),
        min(nfSegDist(nfAp, nfH1, nfV1), nfSegDist(nfAp, nfV1, nfV0))
    );
}

vec4 nfMainDisc(vec2 nfP, float nfU, float nfTime, float nfPhase) {
    float nfP2 = nfSat(nfPhase);
    float nfBoxGuard = 1.0 - smoothstep(0.90, 0.99, max(abs(nfP.x), abs(nfP.y)));
    if (nfBoxGuard < 0.002) {
        return vec4(0.0);
    }

    float nfEnvIn = smoothstep(0.0, 0.08, nfU);
    float nfEnvOut = 1.0 - smoothstep(0.97, 1.0, nfU);
    float nfEnv = nfEnvIn * (0.28 + 0.72 * nfEnvOut);

    // 0.00..0.72 机械收拢急停 + 微回弹
    float nfLockRaw = nfSat(nfU / 0.72);
    float nfInvL = 1.0 - nfLockRaw;
    float nfLockEase = 1.0 - nfInvL * nfInvL * nfInvL;
    float nfBounce = sin(nfSat((nfU - 0.66) / 0.10) * 3.1415926) * 0.018 * (1.0 - step(0.76, nfU));

    // 0.70..0.88 极短促冷白水平微切片错位（0.88 后骤然静止定格）
    float nfGWin = smoothstep(0.70, 0.74, nfU) * (1.0 - smoothstep(0.84, 0.89, nfU));
    float nfGTick = floor(nfTime * 24.0);
    float nfBand = floor(nfP.y * 11.0);
    float nfBRand = nfHash21(vec2(nfBand, nfGTick));
    float nfGAct = step(0.68 - 0.12 * nfP2, nfBRand);
    float nfGAmp = (0.032 + 0.020 * nfP2) * nfGWin;
    float nfSliceDx = (nfBRand - 0.5) * 2.0 * nfGAmp * nfGAct;

    vec2 nfQ = vec2(nfP.x + nfSliceDx, nfP.y);
    float nfR = length(nfQ);
    float nfAa = clamp(fwidth(length(nfP)) * 1.12, 0.005, 0.024);
    float nfAng = atan(nfQ.y, nfQ.x);
    vec2 nfAp = abs(nfQ);

    // 纯净冷银白光学色表（无背景红光圈，仅保留极克制暗钢细边防白天融背景）
    vec3 nfColInk    = vec3(0.045, 0.055, 0.072);
    vec3 nfColSilver = vec3(0.845, 0.905, 0.965);
    vec3 nfColWhite  = vec3(0.955, 0.980, 1.000);

    // ---- 1) 四角 45° 切角冷白 [ ] 取景角标 ----
    float nfBoxR = mix(0.74, 0.42, nfLockEase) - nfBounce * 0.7;
    float nfArmLen = nfBoxR * 0.40;
    float nfBevel = 0.048;
    float nfDBr = nfBracketDist(nfAp, nfBoxR, nfArmLen, nfBevel);
    float nfBrFill = nfStroke(nfDBr, 0.021, nfAa);
    float nfBrInk  = nfStroke(nfDBr, 0.037, nfAa * 1.3);

    // ---- 2) 内侧双段反向急停极细冷银对焦弧（镂空通透） ----
    float nfRotIn = -(1.0 - nfLockEase) * 1.05;
    float nfRArcI = nfBoxR * 0.66;
    float nfDaI = min(nfAngDist(nfAng, -0.7854 + nfRotIn), nfAngDist(nfAng, 2.3562 + nfRotIn));
    float nfSpanI = 1.0 - smoothstep(0.42, 0.49, nfDaI);
    float nfArcI = nfStroke(abs(nfR - nfRArcI), 0.012, nfAa) * nfSpanI * 0.88;
    float nfArcIInk = nfStroke(abs(nfR - nfRArcI), 0.023, nfAa * 1.3) * nfSpanI * 0.68;

    // ---- 3) 镂空四向极细光学轴线 ----
    float nfAxisH = nfStroke(nfAp.y, 0.0065, nfAa)
                  * smoothstep(0.11, 0.14, nfAp.x)
                  * (1.0 - smoothstep(nfBoxR * 0.56, nfBoxR * 0.62, nfAp.x));
    float nfAxisV = nfStroke(nfAp.x, 0.0065, nfAa)
                  * smoothstep(0.11, 0.14, nfAp.y)
                  * (1.0 - smoothstep(nfBoxR * 0.56, nfBoxR * 0.62, nfAp.y));
    float nfAxes = max(nfAxisH, nfAxisV) * 0.78;

    // ---- 4) 中心曝光闪光（蓄力收束渐亮，临发 0.76..1.00 爆发锐利星芒 + 横向快门光晕） ----
    float nfCharge = smoothstep(0.15, 0.90, nfU);
    float nfFlash = smoothstep(0.76, 0.94, nfU);
    float nfDiaD = nfAp.x + nfAp.y;
    float nfCoreR = 0.030 + 0.042 * nfFlash;
    float nfCoreGain = 0.38 + 0.62 * nfFlash;
    float nfCorePin = (1.0 - smoothstep(max(0.0, nfCoreR - nfAa), nfCoreR + nfAa, nfDiaD)) * nfCoreGain;
    float nfCoreInk = (1.0 - smoothstep(max(0.0, nfCoreR + 0.014 - nfAa), nfCoreR + 0.022 + nfAa, nfDiaD))
                    * (1.0 - nfCorePin) * nfCoreGain * 0.75;

    float nfCenterGlow = exp(-(nfR * nfR) * mix(34.0, 16.0, nfFlash)) * (0.14 + 0.44 * nfFlash);

    float nfFlareX = exp(-nfAp.x * mix(6.5, 2.8, nfFlash))
                   * nfStroke(nfAp.y, 0.0065 + 0.0075 * nfFlash, nfAa)
                   * (0.20 * nfCharge + 0.80 * nfFlash);
    float nfFlareY = exp(-nfAp.y * mix(8.5, 4.4, nfFlash))
                   * nfStroke(nfAp.x, 0.0055 + 0.0055 * nfFlash, nfAa)
                   * (0.14 * nfCharge + 0.68 * nfFlash);
    float nfFlare = max(nfFlareX, nfFlareY);

    float nfPulseU = nfSat((nfU - 0.74) / 0.24);
    float nfPulseR = mix(0.10, nfBoxR * 1.05, 1.0 - (1.0 - nfPulseU) * (1.0 - nfPulseU));
    float nfPulseRing = nfStroke(abs(nfR - nfPulseR), 0.010, nfAa * 1.2)
                      * smoothstep(0.0, 0.14, nfPulseU) * (1.0 - smoothstep(0.32, 1.0, nfPulseU)) * 0.72;

    float nfScan = 0.94 + 0.06 * sin(nfP.y * 92.0 + nfTime * 6.0);

    // ---- 合成：暗钢细边压底 + 纯冷白结构 + 中心闪光 ----
    float nfInkMask = nfSat(max(max(nfBrInk, nfArcIInk), nfCoreInk) * 0.76);
    float nfStructMask = nfSat(nfBrFill + nfArcI + nfAxes + nfPulseRing * 0.85);
    float nfFlashMask = nfSat(nfCorePin + nfFlare);
    float nfSolid = nfSat(max(nfStructMask, nfFlashMask));

    vec3 nfSurf = mix(nfColSilver, nfColWhite, nfSat(nfBrFill * 0.55 + nfFlashMask * 0.85 + nfPulseRing * 0.50));
    vec3 nfCol = mix(nfColInk, nfSurf, nfSolid) * nfScan;
    nfCol += nfColWhite * (nfCenterGlow * 0.85 + nfFlare * 0.35 + nfCorePin * nfFlash * 0.30);

    float nfA = nfSat(max(nfInkMask, max(nfSolid * 0.96, nfCenterGlow * 0.88))) * nfEnv * nfBoxGuard;
    return vec4(min(nfCol * nfA, vec3(1.25)), nfA);
}

vec4 nfFrontReticle(vec2 nfP, float nfU) {
    float nfBoxGuard = 1.0 - smoothstep(0.90, 0.99, max(abs(nfP.x), abs(nfP.y)));
    if (nfBoxGuard < 0.002) {
        return vec4(0.0);
    }

    float nfEnv = smoothstep(0.0, 0.12, nfU) * (1.0 - smoothstep(0.92, 1.0, nfU));
    float nfLockRaw = nfSat(nfU / 0.72);
    float nfInvL = 1.0 - nfLockRaw;
    float nfLockEase = 1.0 - nfInvL * nfInvL * nfInvL;

    float nfR = length(nfP);
    float nfAa = clamp(fwidth(nfR) * 1.15, 0.006, 0.026);
    vec2 nfAp = abs(nfP);

    vec3 nfColInk    = vec3(0.045, 0.055, 0.072);
    vec3 nfColSilver = vec3(0.845, 0.905, 0.965);
    vec3 nfColWhite  = vec3(0.955, 0.980, 1.000);

    float nfBoxR = mix(0.72, 0.48, nfLockEase);
    float nfDBr = nfBracketDist(nfAp, nfBoxR, nfBoxR * 0.42, 0.055);
    float nfBrFill = nfStroke(nfDBr, 0.024, nfAa);
    float nfBrInk  = nfStroke(nfDBr, 0.042, nfAa * 1.3);

    float nfDotFill = 1.0 - smoothstep(0.028, 0.050, nfR);
    float nfDotInk  = (1.0 - smoothstep(0.050, 0.072, nfR)) * (1.0 - nfDotFill);

    float nfInkMask = nfSat(max(nfBrInk, nfDotInk) * 0.72);
    float nfSolid = nfSat(max(nfBrFill, nfDotFill));
    vec3 nfSurf = mix(nfColSilver, nfColWhite, nfSat(nfBrFill * 0.45 + nfDotFill * 0.85));
    vec3 nfCol = mix(nfColInk, nfSurf, nfSolid);

    float nfA = nfSat(max(nfInkMask, nfSolid * 0.92)) * nfEnv * nfBoxGuard;
    return vec4(min(nfCol * nfA, vec3(1.18)), nfA);
}

void main() {
    float nfU = nfSat(NfProgress);
    vec4 nfRes = NfMode < 0.5
        ? nfMainDisc(nfUv, nfU, NfTime, NfPhase)
        : nfFrontReticle(nfUv, nfU);
    float nfA = nfRes.a * nfSat(NfAlpha);
    if (nfA < 0.004) discard;
    fragColor = vec4(nfRes.rgb * nfSat(NfAlpha), nfA);
}

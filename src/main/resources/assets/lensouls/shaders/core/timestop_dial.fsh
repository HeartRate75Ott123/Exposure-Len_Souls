#version 150

// ============================================================================
//  Len Souls - 时间定格·银冰精密钟表盘 & 脚底冰晶静止环着色器
//
//  TdMode:
//    0.0 = 实体身后银冰钟表盘（带明暗厚度与局部冰晶折射的 3 段断续主弧 +
//          4 枚加粗几何切面主刻度 + 8 枚纤细副刻度 + 急停双机械指针 + 解冻切线滑离）
//    1.0 = 脚底静止冰晶环（带内部六角冰晶纹理 + 暗银冰底衬 + 冷色外缘高光）
//
//  统一色表：暗部 #435874 / 主体 #B7D6F0 / 高光 #F1F9FF
//  GLSL 150 安全规范：全部自定义符号带 td 前缀，smoothstep 严格 edge0 < edge1。
// ============================================================================

in vec2 tdUv;
out vec4 fragColor;

uniform float TdTime;
uniform float TdMode;
uniform float TdEnter;
uniform float TdRelease;
uniform float TdAlpha;
uniform float TdMinAng;
uniform float TdHrAng;
uniform float TdSeed;
uniform float TdHasCore;

float tdSat(float x) {
    return clamp(x, 0.0, 1.0);
}

float tdAngDist(float a, float b) {
    return abs(atan(sin(a - b), cos(a - b)));
}

float tdSegDist(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(1.0e-5, dot(ba, ba)), 0.0, 1.0);
    return length(pa - ba * h);
}

float tdHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

float tdVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = tdHash21(i);
    float b = tdHash21(i + vec2(1.0, 0.0));
    float c = tdHash21(i + vec2(0.0, 1.0));
    float d = tdHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// 冰晶折面纹理（锐利多面体切光感，绝不杂乱闪烁）
float tdIceFacet(vec2 p) {
    float f1 = abs(sin(p.x * 7.5 + p.y * 4.2 + TdSeed * 2.1));
    float f2 = abs(sin(-p.x * 5.2 + p.y * 8.6 - TdSeed * 1.3));
    float n = tdVnoise(p * 5.5 + vec2(TdSeed, TdSeed * 0.7));
    return tdSat(0.55 * (1.0 - abs(f1 - f2)) + 0.45 * n);
}

float tdStroke(float d, float halfW, float aa) {
    return 1.0 - smoothstep(max(0.0, halfW - aa), halfW + aa, d);
}

// ============================================================================
//  Mode 0: 实体身后银冰精密钟表盘
// ============================================================================
vec4 evalDialMode(vec3 colDark, vec3 colMain, vec3 colHi, vec3 colIce, vec3 colInk) {
    vec2 p = tdUv;
    float r = length(p);
    if (r > 1.02) return vec4(0.0);

    float enter = tdSat(TdEnter);
    float rel = tdSat(TdRelease);
    float aa = clamp(fwidth(r) * 1.15, 0.004, 0.022);

    // 解冻时环体沿切线微扩滑离，呈现“时间恢复流动”
    float ang = atan(p.y, p.x);
    float radScale = 1.0 + rel * 0.14;
    float rr = r / radScale;

    // 柔和方向光（左上方冷光 -> 右下方深银影），给银冰表环造出立体厚度
    vec2 lightDir = normalize(vec2(-0.62, 0.78));
    vec2 norm2d = r > 1.0e-4 ? (p / r) : vec2(0.0, 1.0);
    float rimLight = 0.5 + 0.5 * dot(norm2d, lightDir);
    float facet = tdIceFacet(p * 1.35);

    // ---- 1) 3 段带厚度的银冰断续外主弧（不再是单薄细线） ----
    float arcA[3];
    float arcSpan[3];
    float arcR[3];
    float arcW[3];
    arcA[0] = 0.95 + TdSeed * 0.25 + (1.0 - enter) * 0.45 + rel * 0.55;
    arcA[1] = 3.05 + TdSeed * 0.25 - (1.0 - enter) * 0.45 - rel * 0.55;
    arcA[2] = 5.10 + TdSeed * 0.25 + (1.0 - enter) * 0.40 + rel * 0.48;
    arcSpan[0] = 0.78 * enter * (1.0 - 0.35 * rel);
    arcSpan[1] = 0.70 * enter * (1.0 - 0.35 * rel);
    arcSpan[2] = 0.62 * enter * (1.0 - 0.35 * rel);
    arcR[0] = 0.80;
    arcR[1] = 0.76;
    arcR[2] = 0.84;
    arcW[0] = 0.036;
    arcW[1] = 0.028;
    arcW[2] = 0.024;

    float outerBody = 0.0;
    float outerBevel = 0.0;
    float outerShadow = 0.0;
    float outerSpec = 0.0;
    for (int i = 0; i < 3; i++) {
        float da = tdAngDist(ang, arcA[i]);
        float spanMask = 1.0 - smoothstep(max(0.0, arcSpan[i] - 0.06), arcSpan[i] + 0.02, da);
        float dR = rr - arcR[i];
        float adR = abs(dR);
        float body = tdStroke(adR, arcW[i], aa) * spanMask;
        // 环体厚度明暗坡面：外沿受光、内沿沉暗，营造精工斜面倒角质感
        float bevelGrad = tdSat(0.5 + dR / max(0.005, arcW[i] * 1.4));
        float crispEdge = tdStroke(abs(adR - arcW[i] * 0.78), 0.0055, aa) * spanMask;
        float shadow = tdStroke(adR, arcW[i] + 0.018, aa * 1.4) * spanMask;
        outerBody = max(outerBody, body);
        outerBevel = max(outerBevel, body * bevelGrad);
        outerSpec = max(outerSpec, crispEdge * (0.45 + 0.55 * facet));
        outerShadow = max(outerShadow, shadow);
    }

    // 极细内轨辅助线（衬托钟表精密结构感）
    float rail = tdStroke(abs(rr - 0.645), 0.0075, aa) * 0.52 * enter;

    // ---- 2) 12 刻度：4 枚厚重几何切面主刻度 + 8 枚纤细锐利副刻度 ----
    float tickIn = smoothstep(0.18, 0.62, enter);
    float majorBody = 0.0;
    float majorBevel = 0.0;
    float minorBody = 0.0;
    float tickShadow = 0.0;

    if (tickIn > 0.01) {
        // 12 等分极坐标折返（零循环高效精确计算）
        float stepAng = 0.52359878; // PI / 6 (30 deg)
        float relShift = rel * 0.24;
        float shiftedAng = ang - relShift;
        float idx = floor(shiftedAng / stepAng + 0.5);
        float localAng = shiftedAng - idx * stepAng;
        // 切向局部坐标：x 沿径向，y 沿切向
        vec2 lp = vec2(rr * cos(localAng), rr * sin(localAng));
        float isMajor = 1.0 - step(0.5, mod(abs(idx), 3.0));

        // 主刻度：0.58..0.75 之间带切角尖端的厚重银冰楔块
        float majW = mix(0.025, 0.013, tdSat((lp.x - 0.58) / 0.17));
        float majX = smoothstep(0.565, 0.585, lp.x) * (1.0 - smoothstep(0.735, 0.755, lp.x));
        float majY = 1.0 - smoothstep(max(0.0, majW - aa), majW + aa, abs(lp.y));
        float majS = (1.0 - smoothstep(majW, majW + 0.016, abs(lp.y)))
                   * smoothstep(0.555, 0.575, lp.x) * (1.0 - smoothstep(0.745, 0.765, lp.x));
        majorBody = majX * majY * isMajor * tickIn;
        majorBevel = majorBody * tdSat(0.5 + lp.y / max(0.006, majW * 1.6));
        tickShadow = majS * isMajor * tickIn;

        // 副刻度：0.65..0.73 之间纤细锐利针线
        float minX = smoothstep(0.642, 0.654, lp.x) * (1.0 - smoothstep(0.722, 0.736, lp.x));
        float minY = tdStroke(abs(lp.y), 0.0065, aa);
        minorBody = minX * minY * (1.0 - isMajor) * tickIn * 0.78;
    }

    // ---- 3) 急停双机械指针（长锐分针 + 厚切面时针 + 中心冰晶轴心 / 有胸口菱形时中心镂空套框） ----
    float hasCore = tdSat(TdHasCore);
    float handIn = smoothstep(0.14, 0.52, enter);
    vec2 minDir = vec2(cos(TdMinAng), sin(TdMinAng));
    vec2 hrDir = vec2(cos(TdHrAng), sin(TdHrAng));

    float minStart = mix(-0.09, 0.285, hasCore) * radScale;
    float minEnd = mix(0.56, 0.58, hasCore) * radScale;
    float hrStart = mix(-0.06, 0.285, hasCore) * radScale;
    float hrEnd = mix(0.37, 0.46, hasCore) * radScale;

    float dMin = tdSegDist(p, minDir * minStart, minDir * minEnd);
    float dHr = tdSegDist(p, hrDir * hrStart, hrDir * hrEnd);
    // 指针尾部略粗、尖端收锐
    float minAlong = tdSat(dot(p, minDir) / max(0.05, minEnd));
    float hrAlong = tdSat(dot(p, hrDir) / max(0.05, hrEnd));
    float minW = mix(0.016, 0.0065, minAlong);
    float hrW = mix(0.023, 0.011, hrAlong);

    // 有胸口韧性菱形核心时，r < 0.285 区域彻底镂空让位给蓝态菱形，仅留纤细中空承托内环承接双指针
    float coreClear = mix(1.0, smoothstep(0.240, 0.285, rr), hasCore);
    float minFill = tdStroke(dMin, minW, aa) * handIn * coreClear;
    float hrFill = tdStroke(dHr, hrW, aa) * handIn * coreClear;
    float handShadow = max(tdStroke(dMin, minW + 0.014, aa * 1.3), tdStroke(dHr, hrW + 0.014, aa * 1.3)) * handIn * coreClear;

    // 中心精工轴心菱钻（无韧性核心时完整显示） / 中空承托细环（有韧性核心时框住胸口菱形）
    float hubVis = 1.0 - hasCore;
    float hubD = abs(p.x) + abs(p.y);
    float hubFill = (1.0 - smoothstep(max(0.0, 0.056 - aa), 0.056 + aa, hubD)) * handIn * hubVis;
    float hubOuter = tdStroke(abs(r - 0.105), 0.010, aa) * handIn * 0.80 * hubVis;
    float coreCollar = tdStroke(abs(rr - 0.285), 0.0075, aa) * handIn * 0.68 * hasCore;
    hubOuter = max(hubOuter, coreCollar);

    // ---- 4) 局部冰晶折射面（静谧的薄冰光晕，仅随时间极缓慢微呼吸，绝不喧宾夺主） ----
    float stillBreath = 0.96 + 0.04 * sin(TdTime * 1.35 + TdSeed);
    float frostBand = exp(-abs(rr - 0.78) * 16.0) * (0.25 + 0.75 * facet) * 0.24 * enter * stillBreath;
    // 4 处极克制的静止冰晶折射小棱面
    float shardGlint = 0.0;
    for (int s = 0; s < 4; s++) {
        float sa = TdSeed * 0.7 + float(s) * 1.570796 + 0.68 + rel * 0.42;
        vec2 sc = vec2(cos(sa), sin(sa)) * (0.91 + 0.04 * sin(float(s) * 2.1));
        vec2 dp = p - sc * radScale;
        float sd = abs(dp.x * 1.35) + abs(dp.y * 0.85);
        shardGlint = max(shardGlint, (1.0 - smoothstep(0.032 - aa, 0.032 + aa, sd)) * 0.72 * tickIn);
    }

    // ---- 5) 银冰质感着色合成 ----
    float shadowMask = max(max(outerShadow, tickShadow), handShadow) * 0.62;
    float metalShade = clamp(0.28 + 0.52 * rimLight + 0.28 * outerBevel + 0.22 * facet, 0.0, 1.0);
    vec3 silverCol = mix(colDark, colMain, metalShade);
    silverCol = mix(silverCol, colIce, clamp(facet * 0.35 + frostBand * 0.8, 0.0, 0.55));
    silverCol = mix(silverCol, colHi, clamp(outerSpec * 0.85 + majorBevel * 0.45 + hubFill * 0.85, 0.0, 0.95));

    float solidMask = clamp(max(max(outerBody, rail), max(max(majorBody, minorBody), max(max(minFill, hrFill), max(hubFill, max(hubOuter, shardGlint))))), 0.0, 1.0);
    vec3 handCol = mix(colMain, colHi, clamp(minFill * 0.72 + hubFill * 0.90 + hrFill * 0.35, 0.0, 1.0));
    float isHand = max(max(minFill, hrFill), hubFill);
    vec3 surfCol = mix(silverCol, handCol, isHand);

    vec3 col = mix(colInk, surfCol, solidMask);
    col += colIce * frostBand * 0.65 + colHi * (outerSpec * 0.25 + shardGlint * 0.22);

    float alpha = clamp(max(shadowMask, max(solidMask * 0.94, frostBand * 0.80)), 0.0, 0.95) * TdAlpha;
    if (alpha < 0.004) return vec4(0.0);
    return vec4(min(col * alpha, vec3(1.18)), alpha);
}

// ============================================================================
//  Mode 1: 脚底冰晶纹理静止环（贴地薄冰、六角晶纹、暗银冰底衬）
// ============================================================================
vec4 evalFootRingMode(vec3 colDark, vec3 colMain, vec3 colHi, vec3 colIce, vec3 colInk) {
    vec2 p = tdUv;
    float r = length(p);
    if (r > 1.02) return vec4(0.0);

    float enter = tdSat(TdEnter);
    float rel = tdSat(TdRelease);
    float aa = clamp(fwidth(r) * 1.15, 0.004, 0.024);

    float ang = atan(p.y, p.x);
    float ringR = mix(0.68, 0.84, enter) + rel * 0.12;
    float dOuter = abs(r - ringR);
    float dInner = abs(r - ringR * 0.74);

    // 六角冰晶内部纹理（夹在内外薄环之间的冰霜环带）
    float ringBand = smoothstep(ringR * 0.66, ringR * 0.74, r) * (1.0 - smoothstep(ringR - 0.01, ringR + 0.02, r));
    float hexWave = abs(cos(ang * 6.0 + TdSeed));
    float crystalVeins = pow(max(0.0, hexWave), 8.0) * ringBand * 0.58;
    float iceFacet = tdIceFacet(p * 2.4) * ringBand;
    float frostPlate = ringBand * (0.20 + 0.34 * iceFacet);

    // 外主环（有银冰厚度感）与细内环
    float outerLine = tdStroke(dOuter, 0.028, aa);
    float outerHi = tdStroke(abs(r - (ringR + 0.012)), 0.006, aa) * 0.75;
    float innerLine = tdStroke(dInner, 0.011, aa) * 0.62;
    float shadowRing = tdStroke(dOuter, 0.044, aa * 1.4) * 0.50;

    float solid = clamp(max(outerLine, max(innerLine, crystalVeins)), 0.0, 1.0);
    vec3 crystalCol = mix(colDark, colMain, clamp(0.35 + 0.55 * iceFacet + 0.35 * outerLine, 0.0, 1.0));
    crystalCol = mix(crystalCol, colIce, clamp(crystalVeins * 0.70, 0.0, 0.75));
    crystalCol = mix(crystalCol, colHi, clamp(outerHi + crystalVeins * 0.40, 0.0, 0.90));

    vec3 col = mix(colInk, crystalCol, clamp(max(solid, frostPlate * 1.4), 0.0, 1.0));
    float alpha = clamp(max(shadowRing, max(solid * 0.88, frostPlate * 0.85)), 0.0, 0.90) * TdAlpha * (1.0 - rel * 0.85);
    if (alpha < 0.004) return vec4(0.0);
    return vec4(min(col * alpha, vec3(1.12)), alpha);
}

void main() {
    // 统一色表：暗部 #435874 / 主体 #B7D6F0 / 高光 #F1F9FF
    vec3 colDark = vec3(0.263, 0.345, 0.455);
    vec3 colMain = vec3(0.718, 0.839, 0.941);
    vec3 colHi   = vec3(0.945, 0.976, 1.000);
    vec3 colIce  = vec3(0.420, 0.780, 0.980);
    vec3 colInk  = vec3(0.065, 0.110, 0.175);

    vec4 res = (TdMode < 0.5)
        ? evalDialMode(colDark, colMain, colHi, colIce, colInk)
        : evalFootRingMode(colDark, colMain, colHi, colIce, colInk);
    if (res.a < 0.004) discard;
    fragColor = res;
}

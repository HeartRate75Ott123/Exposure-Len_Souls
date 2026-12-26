#version 150

// ============================================================================
//  Len Souls - 药水玻璃板滤镜·统一泛用光学对焦注入法印着色器
//
//  单药水 / 多药水 / 任意模组药水全部统一采用「超自然光学·冷银镜青」注入法印，
//  彻底避免杂色混合发脏或极暗药水隐形：
//    1. 冷银断续光学咬合环（外 -> 内快速收束）：8 枚精密径向刻度 + 4 枚向心注入矢；
//    2. 中心光学显影菱晶：咬合瞬间亮起确认注入落定；
//    3. 光学镜青注入扩散波（内 -> 外柔和荡开）：带极细棱镜玻璃折射微边。
//
//  GLSL 150 安全规范：全部自定义符号带 of 前缀，smoothstep 严格 edge0 < edge1。
// ============================================================================

in vec2 ofUv;
out vec4 fragColor;

uniform float OfProgress;
uniform float OfAlpha;
uniform float OfSeed;

float ofSat(float x) {
    return clamp(x, 0.0, 1.0);
}

float ofStroke(float d, float halfW, float aa) {
    return 1.0 - smoothstep(max(0.0, halfW - aa), halfW + aa, d);
}

vec3 ofPrism(float phase) {
    return 0.54 + 0.46 * cos(6.2831853 * (vec3(0.0, 0.3333, 0.6667) + phase));
}

void main() {
    vec2 p = ofUv;
    float r = length(p);
    if (r > 1.02) discard;

    float u = ofSat(OfProgress);
    float aa = clamp(fwidth(r) * 1.15, 0.004, 0.024);
    float ang = atan(p.y, p.x);

    // 统一泛用「超自然光学·冷银镜青」色表（单/多/任意模组药水一致清晰高级）
    vec3 colInk    = vec3(0.045, 0.082, 0.120);
    vec3 colSilver = vec3(0.765, 0.870, 0.945);
    vec3 colLens   = vec3(0.380, 0.825, 0.915);
    vec3 colHi     = vec3(0.910, 0.980, 1.000);

    // ---- 1) 咬合收束光学环（0.00 -> 0.42 快速向心收拢，0.42 -> 0.84 平滑退去） ----
    float sqRaw = ofSat(u / 0.42);
    float sqInv = 1.0 - sqRaw;
    float sqEase = 1.0 - sqInv * sqInv * sqInv;
    float squeezeR = mix(0.88, 0.44, sqEase);
    float squeezeEnv = smoothstep(0.0, 0.08, u) * (1.0 - smoothstep(0.42, 0.84, u));

    float rotSq = (1.0 - sqEase) * 0.65 + OfSeed * 0.4;
    float gapMask = 0.35 + 0.65 * smoothstep(-0.22, 0.28, cos((ang - rotSq) * 4.0));
    float sqRing = ofStroke(abs(r - squeezeR), 0.025, aa) * gapMask * squeezeEnv;
    float sqRingInk = ofStroke(abs(r - squeezeR), 0.044, aa * 1.35) * gapMask * squeezeEnv;
    float sqInner = ofStroke(abs(r - squeezeR * 0.80), 0.009, aa) * squeezeEnv * 0.65;

    // 8 枚精密径向光学刻度（4 向心注入箭簇 + 4 细刻度）
    float step8 = 0.78539816;
    float shAng = ang - rotSq;
    float idx8 = floor(shAng / step8 + 0.5);
    float locA = shAng - idx8 * step8;
    vec2 lp = vec2(r * cos(locA), r * sin(locA));
    float isCard = 1.0 - step(0.5, mod(abs(idx8), 2.0));

    float arrowT = ofSat((lp.x - (squeezeR + 0.025)) / 0.125);
    float arrowHalfW = mix(0.006, 0.032, arrowT);
    float arrowX = smoothstep(squeezeR + 0.015, squeezeR + 0.030, lp.x)
                 * (1.0 - smoothstep(squeezeR + 0.135, squeezeR + 0.155, lp.x));
    float arrowY = 1.0 - smoothstep(max(0.0, arrowHalfW - aa), arrowHalfW + aa, abs(lp.y));
    float arrows = arrowX * arrowY * isCard * squeezeEnv;
    float arrowsInk = arrowX * (1.0 - smoothstep(arrowHalfW, arrowHalfW + 0.016, abs(lp.y))) * isCard * squeezeEnv;

    float subTick = smoothstep(squeezeR + 0.015, squeezeR + 0.026, lp.x)
                  * (1.0 - smoothstep(squeezeR + 0.090, squeezeR + 0.105, lp.x))
                  * ofStroke(abs(lp.y), 0.009, aa) * (1.0 - isCard) * squeezeEnv * 0.82;

    // ---- 2) 光学镜青注入扩散波（0.16 -> 1.00 从中心向外荡开） ----
    float spRaw = ofSat((u - 0.16) / 0.84);
    float spEase = 1.0 - (1.0 - spRaw) * (1.0 - spRaw);
    float spreadR = mix(0.22, 0.94, spEase);
    float spreadEnv = smoothstep(0.0, 0.12, spRaw) * (1.0 - smoothstep(0.32, 1.0, spRaw));

    float spRing = ofStroke(abs(r - spreadR), mix(0.034, 0.020, spRaw), aa * 1.2) * spreadEnv;
    float spRingInk = ofStroke(abs(r - spreadR), mix(0.056, 0.036, spRaw), aa * 1.5) * spreadEnv * 0.65;
    float spWake = smoothstep(max(0.0, spreadR - 0.24), spreadR, r)
                 * (1.0 - smoothstep(spreadR - 0.01, spreadR + 0.025, r))
                 * spreadEnv * 0.30;
    float spPrism = exp(-abs(r - (spreadR + 0.028)) * 52.0) * spreadEnv * 0.62;
    vec3 prismCol = ofPrism(ang * 0.35 + u * 0.75 + OfSeed * 0.2);

    // ---- 3) 中心光学显影菱晶（咬合瞬间确认） ----
    float coreFlash = smoothstep(0.14, 0.32, u) * (1.0 - smoothstep(0.40, 0.76, u));
    float diaD = abs(p.x) + abs(p.y);
    float diaR = mix(0.16, 0.22, smoothstep(0.20, 0.65, u));
    float coreOutline = ofStroke(abs(diaD - diaR), 0.015, aa) * coreFlash;
    float coreCenter = (1.0 - smoothstep(max(0.0, 0.068 - aa), 0.068 + aa, diaD)) * coreFlash;
    float coreGlow = exp(-(r * r) * 18.0) * coreFlash * 0.34;

    // ---- 4) 暗部描边压底 + 冷银骨架 + 镜青棱镜波环合成 ----
    float inkMask = clamp(max(max(sqRingInk, arrowsInk), spRingInk) * 0.70, 0.0, 0.78);
    float silverMask = clamp(sqRing + sqInner + subTick + arrows, 0.0, 1.0);
    float lensMask = clamp(spRing + coreOutline * 0.85 + coreCenter * 0.90, 0.0, 1.0);

    vec3 ringTone = mix(colSilver, colHi, 0.22);
    vec3 waveTone = mix(colLens, colHi, clamp(coreCenter * 0.78 + spRing * 0.34, 0.0, 1.0));
    vec3 surfCol = mix(ringTone, waveTone, clamp(lensMask / max(0.001, silverMask + lensMask), 0.0, 1.0));
    float solidMask = clamp(max(silverMask, lensMask), 0.0, 1.0);

    vec3 col = mix(colInk, surfCol, solidMask);
    col += colLens * (spWake * 0.82 + coreGlow * 0.72) + prismCol * spPrism * 0.70 + colHi * (coreCenter * 0.26 + arrows * 0.16);

    float alpha = clamp(max(inkMask, max(solidMask * 0.94, max(spWake * 0.70, max(coreGlow * 0.72, spPrism * 0.58)))), 0.0, 0.96) * OfAlpha;
    if (alpha < 0.004) discard;
    fragColor = vec4(min(col * alpha, vec3(1.20)), alpha);
}

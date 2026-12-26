#version 150

// ============================================================================
//  LenSouls - 3A 元素活性魂炎 / DoT 侵蚀 / 元素斩击专用着色器
//  预乘混合管线 (GL_ONE, GL_ONE_MINUS_SRC_ALPHA)：
//    暗边/暗核高 alpha 低亮度（压黑反衬），炽热细芯高亮度低吸收（自发光锐化）
//
//  vUV.x 编码材质槽位：mode = floor((vUV.x + 0.25) * 0.5), u = vUV.x - 2.0 * mode
//    0 = 火·常驻/DoT 灼魂焰（领域扰动撕裂火舌 + 炭黑绯边 + 熔金白芯）
//    1 = 水·常驻/DoT 凛渊流（深靛底 + 双层焦散亮纹 + 浪沫破边）
//    2 = 土·常驻/DoT 曜岩脉（黑曜岩暗底 + 折面裂纹 + 琥珀金岩脉）
//    3 = 末影·常驻/DoT 虚空蚀（纯黑虚空核 + 霓虹电紫/冷白撕裂双刃）
//    4 = 火·命中炽焰月牙斩痕（外刃白金锋芒 + 内侧焦炭撕裂消散）
//    5 = 水·命中流体水刃弧（高压水刃前沿 + 焦散泡沫拖尾）
//    6 = 土·命中岩晶劈斩弧（棱角玄武岩震荡体 + 熔金断层裂纹）
//    7 = 末影·命中空间斩裂弧（纯黑裂隙芯 + 高对比电紫冷白边）
//    8 = 元素抑制·抽干褪色灰烬束（鲜艳元素色被压暗抽成死灰炭丝）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float ElTime;
uniform float ElProgress;
uniform float ElAlpha;

float vhash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = vhash21(i);
    float b = vhash21(i + vec2(1.0, 0.0));
    float c = vhash21(i + vec2(0.0, 1.0));
    float d = vhash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float vfbm2(vec2 p) {
    float acc = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        acc += amp * vnoise2(p);
        p = p * 2.06 + vec2(1.7, -2.3);
        amp *= 0.5;
    }
    return acc;
}

float vvoronoiEdge(vec2 p) {
    vec2 g = floor(p);
    vec2 f = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 o = vec2(float(x), float(y));
            vec2 r = o + vec2(vhash21(g + o), vhash21(g + o + vec2(17.3, 41.9))) - f;
            float d = dot(r, r);
            if (d < d1) {
                d2 = d1;
                d1 = d;
            } else if (d < d2) {
                d2 = d;
            }
        }
    }
    return sqrt(max(0.0, d2)) - sqrt(max(0.0, d1));
}

void main() {
    float elMode = floor((vUV.x + 0.25) * 0.5);
    float u = clamp(vUV.x - 2.0 * elMode, 0.0, 1.0);
    float v = vUV.y;
    float x = v * 2.0 - 1.0;
    float ax = abs(x);
    float endEnv = smoothstep(0.0, 0.14, u) * smoothstep(1.0, 0.84, u);
    float edgeSafe = 1.0 - smoothstep(0.84, 1.0, ax);

    // ---- Mode 8: 元素抑制·抽干褪色灰烬束 ----
    if (elMode > 7.5) {
        float prog = clamp(ElProgress, 0.0, 1.0);
        float n1 = vfbm2(vec2(u * 6.0 - ElTime * 4.5, x * 2.6 + 2.1));
        float tear = smoothstep(prog * 0.85, prog * 0.85 + 0.25, n1 * 0.72 + (1.0 - ax) * 0.45);
        float body = (1.0 - smoothstep(0.45, 0.92, ax + (n1 - 0.5) * 0.42)) * endEnv * edgeSafe * tear;
        if (body < 0.015) discard;

        float drain = smoothstep(0.12, 0.72, prog);
        vec3 ashDark = vec3(0.09, 0.10, 0.12);
        vec3 ashSilver = vec3(0.62, 0.68, 0.76);
        vec3 baseTint = mix(vColor.rgb, ashDark, drain);
        float hotRemnant = exp(-ax * ax * 9.0) * (1.0 - drain * 0.85);
        vec3 outRgb = mix(ashDark, baseTint, smoothstep(0.15, 0.75, body));
        outRgb = mix(outRgb, ashSilver, smoothstep(0.55, 0.92, n1) * drain * 0.55);
        outRgb += vColor.rgb * hotRemnant * 0.55;

        float outA = clamp(body * vColor.a * ElAlpha * 0.92, 0.0, 0.92);
        fragColor = vec4(clamp(outRgb * outA + vColor.rgb * hotRemnant * outA * 0.35, vec3(0.0), vec3(1.25)), outA);
        return;
    }

    // ---- Mode 4..7: 活性命中四元素专属斩击/撕裂刃弧 ----
    if (elMode > 3.5) {
        float prog = clamp(ElProgress, 0.0, 1.0);
        // u: 0 尾部 -> 1 锋利前沿; v: 0 内侧撕裂 -> 1 外刃高光
        float headCut = smoothstep(1.0, 0.88, u);
        float tailCurve = smoothstep(0.0, 0.42, u);
        float outerCut = smoothstep(1.0, 0.92, v);

        if (elMode < 4.5) {
            // Mode 4: FIRE SLASH 炽焰月牙斩痕
            vec2 warp = vec2(
                vfbm2(vec2(u * 3.8 - ElTime * 6.5, v * 3.2)),
                vfbm2(vec2(u * 4.5 - ElTime * 8.2, v * 4.4 + 3.7))
            );
            float flameN = vfbm2(vec2(u * 5.2 - ElTime * 9.5, v * 6.5) + warp * 0.95);
            float fineN = vnoise2(vec2(u * 16.0 - ElTime * 14.0, v * 18.0));

            float innerTear = smoothstep(0.06 + (1.0 - u) * 0.30 + (1.0 - flameN) * 0.34, 0.66, v);
            float dissolve = smoothstep(prog * 0.95, prog * 0.95 + 0.26, flameN * 0.62 + v * 0.46 + u * 0.18);
            float mask = headCut * tailCurve * outerCut * innerTear * dissolve;
            if (mask < 0.015) discard;

            float razor = smoothstep(0.74, 0.93, v) * smoothstep(1.0, 0.94, v) * smoothstep(0.18, 0.82, u);
            float heat = clamp(v * 0.68 + flameN * 0.38 + fineN * 0.16 - prog * 0.38, 0.0, 1.0);
            vec3 cChar   = vec3(0.14, 0.018, 0.012);
            vec3 cScarl  = vec3(0.92, 0.16, 0.02);
            vec3 cGold   = vec3(1.00, 0.66, 0.10);
            vec3 cWhite  = vec3(1.00, 0.98, 0.86);

            vec3 col = mix(cChar, cScarl, smoothstep(0.08, 0.36, heat));
            col = mix(col, cGold, smoothstep(0.36, 0.72, heat));
            col = mix(col, cWhite, clamp(razor * 1.15 + smoothstep(0.76, 0.96, heat) * 0.65, 0.0, 1.0));

            float lifeFade = 1.0 - smoothstep(0.45, 1.0, prog);
            float a = clamp(mask * vColor.a * ElAlpha * (0.88 - 0.18 * prog) * lifeFade, 0.0, 0.94);
            // 暗焦边走预乘吸收，炽白刀刃叠额外发光增益
            vec3 premul = col * a + cWhite * razor * a * 0.42 * (1.0 - prog);
            fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.38)), a);
            return;
        } else if (elMode < 5.5) {
            // Mode 5: WATER SLASH 凛渊流体水刃弧
            float flowA = vfbm2(vec2(u * 5.0 - ElTime * 7.5, v * 5.2));
            float flowB = vfbm2(vec2(u * 8.5 - ElTime * 11.0 + flowA * 1.4, v * 9.0 - flowA * 0.8));
            float caustic = exp(-abs(flowB - 0.52) * 14.0) * smoothstep(0.20, 0.88, v);
            float foam = smoothstep(0.58, 0.86, vnoise2(vec2(u * 20.0 - ElTime * 15.0, v * 14.0 + flowA * 2.0)));

            float innerTear = smoothstep(0.08 + (1.0 - u) * 0.28 + (1.0 - flowA) * 0.30, 0.64, v);
            float dissolve = smoothstep(prog * 0.92, prog * 0.92 + 0.26, flowA * 0.58 + v * 0.48 + u * 0.16);
            float mask = headCut * tailCurve * outerCut * innerTear * dissolve;
            if (mask < 0.015) discard;

            float crest = smoothstep(0.76, 0.93, v) * smoothstep(1.0, 0.95, v) * smoothstep(0.15, 0.85, u);
            vec3 cDeep  = vec3(0.03, 0.11, 0.28);
            vec3 cCyan  = vec3(0.10, 0.74, 0.98);
            vec3 cAqua  = vec3(0.68, 0.96, 1.00);
            vec3 cWhite = vec3(0.96, 1.00, 1.00);

            vec3 col = mix(cDeep, cCyan, smoothstep(0.18, 0.72, v * 0.75 + flowA * 0.35));
            col = mix(col, cAqua, clamp(caustic * 0.88 + foam * 0.32 * (1.0 - v * 0.4), 0.0, 1.0));
            col = mix(col, cWhite, clamp(crest * 1.10 + caustic * 0.35, 0.0, 1.0));

            float lifeFade = 1.0 - smoothstep(0.48, 1.0, prog);
            float a = clamp(mask * vColor.a * ElAlpha * 0.90 * lifeFade, 0.0, 0.92);
            vec3 premul = col * a + cAqua * (crest * 0.38 + caustic * 0.22) * a;
            fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.32)), a);
            return;
        } else if (elMode < 6.5) {
            // Mode 6: EARTH CLEAVE 曜岩断层劈斩弧
            float cell = vvoronoiEdge(vec2(u * 8.5 - ElTime * 2.2, v * 4.5 + 1.3));
            float grain = vnoise2(vec2(u * 14.0, v * 12.0));
            float vein = 1.0 - smoothstep(0.03, 0.15, cell);
            // 锯齿折面轮廓，消除平滑曲线感
            float facetEdge = abs(fract(u * 6.0 + 0.25) - 0.5) * 0.24;
            float innerTear = smoothstep(0.12 + facetEdge + (1.0 - u) * 0.25, 0.56, v);
            float dissolve = smoothstep(prog * 0.90, prog * 0.90 + 0.24, (1.0 - cell) * 0.45 + v * 0.55 + grain * 0.20);
            float mask = headCut * tailCurve * outerCut * innerTear * dissolve;
            if (mask < 0.015) discard;

            float blade = smoothstep(0.78, 0.94, v) * smoothstep(1.0, 0.95, v);
            vec3 cBasalt = vec3(0.11, 0.07, 0.04);
            vec3 cOchre  = vec3(0.56, 0.36, 0.11);
            vec3 cAmber  = vec3(1.00, 0.76, 0.20);
            vec3 cGoldHi = vec3(1.00, 0.96, 0.78);

            vec3 col = mix(cBasalt, cOchre, smoothstep(0.25, 0.80, v + grain * 0.22));
            col = mix(col, cAmber, clamp(vein * 0.95 + blade * 0.65, 0.0, 1.0));
            col = mix(col, cGoldHi, clamp(vein * blade * 1.10 + pow(max(0.0, vein), 2.2) * 0.55, 0.0, 1.0));

            float lifeFade = 1.0 - smoothstep(0.50, 1.0, prog);
            float a = clamp(mask * vColor.a * ElAlpha * 0.94 * lifeFade, 0.0, 0.95);
            vec3 premul = col * a + cAmber * (vein * 0.30 + blade * 0.28) * a;
            fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.32)), a);
            return;
        } else {
            // Mode 7: ENDER SLASH 虚空空间斩裂弧（纯黑中心裂口 + 电紫冷白双刃）
            float shear = vnoise2(vec2(u * 12.0 - ElTime * 14.0, 2.7)) - 0.5;
            float fineJ = vnoise2(vec2(u * 26.0 + ElTime * 19.0, v * 12.0)) - 0.5;
            float distMid = abs(x + shear * 0.28 + fineJ * 0.08);
            float zipWidth = mix(0.68, 0.06, smoothstep(0.35, 1.0, prog)) * smoothstep(0.0, 0.16, u) * smoothstep(1.0, 0.84, u);
            float riftMask = 1.0 - smoothstep(zipWidth, zipWidth + 0.22, distMid);
            if (riftMask < 0.015) discard;

            float voidCore = 1.0 - smoothstep(zipWidth * 0.35, zipWidth * 0.78, distMid);
            float twinRim = exp(-((distMid - zipWidth * 0.78) / 0.11) * ((distMid - zipWidth * 0.78) / 0.11));
            float outerArc = smoothstep(zipWidth + 0.22, zipWidth * 0.75, distMid) * (0.45 + 0.55 * abs(fineJ) * 2.0);

            vec3 cVoid   = vec3(0.025, 0.006, 0.055);
            vec3 cViolet = vec3(0.68, 0.18, 1.00);
            vec3 cWhite  = vec3(0.95, 0.88, 1.00);

            vec3 col = mix(cViolet, cVoid, voidCore);
            col = mix(col, cWhite, clamp(twinRim * 0.85, 0.0, 0.92));

            float lifeFade = 1.0 - smoothstep(0.55, 1.0, prog);
            float a = clamp((voidCore * 0.92 + twinRim * 0.88 + outerArc * 0.45) * vColor.a * ElAlpha * lifeFade * edgeSafe, 0.0, 0.95);
            vec3 premul = col * a + cViolet * twinRim * 0.42 * a + cWhite * pow(max(0.0, twinRim), 2.2) * 0.32 * a;
            fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.36)), a);
            return;
        }
    }

    // ---- Mode 0..3: 常驻活性魂炎 & DoT 贴身气焰 ----
    if (elMode < 0.5) {
        // Mode 0: FIRE 灼魂焰（领域扰动撕裂火舌 + 暗绯底衬 + 熔金白芯）
        vec2 p = vec2(u * 4.4 - ElTime * 3.8, x * 1.45);
        vec2 warp = vec2(
            vfbm2(p * 1.15 + vec2(-ElTime * 1.8, 1.3)),
            vfbm2(p * 1.35 + vec2(-ElTime * 2.5, 5.7))
        );
        float flameN = vfbm2(p * 1.75 + warp * 1.15);
        float fineN = vnoise2(vec2(u * 12.0 - ElTime * 9.5, x * 4.2 + warp.x * 2.0));

        float spine = x + (warp.x - 0.5) * 0.62;
        float dist = abs(spine);
        // 沿程前宽后尖 + 噪声撕裂火舌边缘
        float widthEnv = (0.82 - 0.36 * u * u) * (0.68 + 0.58 * flameN);
        float body = (1.0 - smoothstep(widthEnv - 0.24, widthEnv + 0.10, dist)) * endEnv * edgeSafe;
        float tipErode = smoothstep(0.22 + u * 0.32, 0.62 + u * 0.24, flameN * 0.78 + fineN * 0.26 + (1.0 - dist) * 0.38);
        float mask = body * tipErode;
        if (mask < 0.015) discard;

        float coreLine = exp(-(dist / max(0.08, widthEnv * 0.32)) * (dist / max(0.08, widthEnv * 0.32))) * (1.0 - u * 0.45);
        float heat = clamp((1.0 - dist * 0.85) * 0.65 + flameN * 0.38 + fineN * 0.16 - u * 0.22, 0.0, 1.0);
        vec3 cChar   = vec3(0.18, 0.02, 0.01);
        vec3 cOrange = vec3(0.98, 0.28, 0.02);
        vec3 cGold   = vec3(1.00, 0.72, 0.12);
        vec3 cWhite  = vec3(1.00, 0.97, 0.84);

        vec3 col = mix(cChar, cOrange, smoothstep(0.10, 0.42, heat));
        col = mix(col, cGold, smoothstep(0.42, 0.76, heat));
        col = mix(col, cWhite, clamp(coreLine * 0.95 + smoothstep(0.80, 0.98, heat) * 0.45, 0.0, 1.0));

        float a = clamp(mask * vColor.a * ElAlpha * 0.90, 0.0, 0.92);
        vec3 premul = col * a + cGold * coreLine * 0.35 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.32)), a);
        return;
    } else if (elMode < 1.5) {
        // Mode 1: WATER 凛渊流（深靛底 + 锐利焦散折射亮带 + 轻盈浪沫边）
        float t = ElTime * 2.1;
        float wave = sin(u * 9.0 - t * 2.2) * 0.16;
        float flowA = vfbm2(vec2(u * 4.2 - t * 1.4, x * 2.2 + wave));
        float flowB = vfbm2(vec2(u * 7.8 - t * 2.3 + flowA * 1.2, x * 4.5 - flowA * 0.9));
        float caustic = exp(-abs(flowB - 0.50) * 15.0);
        float dist = abs(x + wave + (flowA - 0.5) * 0.34);

        float widthEnv = 0.74 + 0.18 * sin(u * 6.283 - t);
        float body = (1.0 - smoothstep(widthEnv - 0.26, widthEnv + 0.12, dist)) * endEnv * edgeSafe;
        if (body < 0.015) discard;

        float crest = exp(-((dist - widthEnv * 0.42) / 0.12) * ((dist - widthEnv * 0.42) / 0.12)) * (0.55 + 0.45 * flowA);
        vec3 cDeep  = vec3(0.03, 0.12, 0.30);
        vec3 cCyan  = vec3(0.10, 0.72, 0.96);
        vec3 cAqua  = vec3(0.86, 0.98, 1.00);

        vec3 col = mix(cDeep, cCyan, smoothstep(0.15, 0.85, body * 0.82 + flowA * 0.25));
        col = mix(col, cAqua, clamp(caustic * 0.82 + crest * 0.55, 0.0, 0.95));

        float a = clamp((body * 0.78 + caustic * body * 0.28) * vColor.a * ElAlpha, 0.0, 0.88);
        vec3 premul = col * a + cAqua * (caustic * 0.26 + crest * 0.18) * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.26)), a);
        return;
    } else if (elMode < 2.5) {
        // Mode 2: EARTH 曜岩脉（黑曜岩暗底 + 折面切割 + 琥珀金地脉裂纹）
        float t = ElTime * 0.75;
        float cell = vvoronoiEdge(vec2(u * 6.5 - t, x * 2.8 + 1.1));
        float vein = 1.0 - smoothstep(0.025, 0.13, cell);
        float stepCut = abs(fract(u * 5.0 - t * 0.45) - 0.5) * 0.30;
        float widthEnv = 0.78 - stepCut;
        float body = (1.0 - smoothstep(widthEnv - 0.10, widthEnv + 0.06, ax)) * endEnv * edgeSafe;
        if (body < 0.015) discard;

        float pulse = 0.74 + 0.26 * sin(u * 12.0 - ElTime * 3.2);
        vec3 cBasalt = vec3(0.10, 0.065, 0.035);
        vec3 cStone  = vec3(0.46, 0.30, 0.10);
        vec3 cAmber  = vec3(0.98, 0.72, 0.18);
        vec3 cHot    = vec3(1.00, 0.95, 0.74);

        vec3 col = mix(cBasalt, cStone, smoothstep(0.25, 0.85, 1.0 - ax));
        col = mix(col, cAmber, clamp(vein * 0.95, 0.0, 1.0));
        col = mix(col, cHot, clamp(pow(max(0.0, vein), 2.4) * 0.72 * pulse, 0.0, 0.88));

        float a = clamp(body * vColor.a * ElAlpha * 0.92, 0.0, 0.94);
        vec3 premul = col * a + cAmber * vein * 0.32 * pulse * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.28)), a);
        return;
    } else {
        // Mode 3: ENDER 虚空蚀（纯黑负空间核心 + 高对比电紫/冷白撕裂边缘）
        float t = ElTime * 3.6;
        float jitter = vnoise2(vec2(u * 9.0 - t, 4.2)) - 0.5;
        float crack = vnoise2(vec2(u * 20.0 + t * 1.6, x * 6.0)) - 0.5;
        float dist = abs(x + jitter * 0.42 + crack * 0.12);

        float widthEnv = 0.56 + 0.20 * sin(u * 8.0 - t * 0.9);
        float mask = (1.0 - smoothstep(widthEnv, widthEnv + 0.24, dist)) * endEnv * edgeSafe;
        if (mask < 0.015) discard;

        float voidCore = 1.0 - smoothstep(widthEnv * 0.22, widthEnv * 0.68, dist);
        float rimArc = exp(-((dist - widthEnv * 0.70) / 0.11) * ((dist - widthEnv * 0.70) / 0.11)) * (0.72 + 0.28 * abs(crack) * 2.0);

        vec3 cVoid   = vec3(0.025, 0.006, 0.055);
        vec3 cViolet = vec3(0.68, 0.16, 1.00);
        vec3 cWhite  = vec3(0.94, 0.86, 1.00);

        vec3 col = mix(cViolet, cVoid, voidCore);
        col = mix(col, cWhite, clamp(rimArc * 0.82, 0.0, 0.90));

        float a = clamp((voidCore * 0.88 + rimArc * 0.86 + mask * 0.28) * vColor.a * ElAlpha * endEnv * edgeSafe, 0.0, 0.94);
        vec3 premul = col * a + cViolet * rimArc * 0.36 * a + cWhite * pow(max(0.0, rimArc), 2.4) * 0.26 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.32)), a);
        return;
    }
}

#version 150

// 虚与实 & 浪人剑技 3D 体积核心着色器（预乘 Alpha，Iris 兼容）
// CvMode 0: 3D 锥管流体喷射鞘（周期化无接缝 + 域扭曲 fBM + 锯齿状撕裂尾部侵蚀）
// CvMode 1: 真视角菲涅尔 3D 薄晶弧盾穹壳（中心极透不挡准星 + 锐利晶棱边缘 + 受击涟漪）
// CvMode 2: 360° 有机裂解爆裂穹壳（暗凝核 + 3 阶域扭曲 fBM 裂解溶解 + 炽亮裂纹脊）
// CvMode 3: 贴身柔顺环流气膜（增益常驻 / 切槽残影弧）

in vec2 vUV;
in vec4 vColor;
in vec3 vViewNormal;
in vec3 vViewDir;

uniform float CvTime;
uniform float CvProgress;
uniform float CvMode;
uniform float CvIntensity;

out vec4 fragColor;

float cvHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float cvVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = cvHash21(i);
    float b = cvHash21(i + vec2(1.0, 0.0));
    float c = cvHash21(i + vec2(0.0, 1.0));
    float d = cvHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float cvFbm3(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * cvVnoise(p);
        p = p * 2.07 + vec2(1.7, -2.3);
        a *= 0.5;
    }
    return v;
}

float cvHexDist(vec2 p) {
    p = abs(p);
    float c = dot(p, vec2(0.5, 0.8660254));
    return max(c, p.x);
}

float cvHexEdge(vec2 uv, float scale) {
    vec2 p = uv * scale;
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(p, r) - h;
    vec2 b = mod(p - h, r) - h;
    vec2 gv = dot(a, a) < dot(b, b) ? a : b;
    return 0.5 - cvHexDist(gv);
}

vec3 cvHexCell(vec2 uv, float scale) {
    vec2 p = uv * scale;
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(p, r) - h;
    vec2 b = mod(p - h, r) - h;
    vec2 gv = dot(a, a) < dot(b, b) ? a : b;
    vec2 id = floor((p - gv) / h + 0.5);
    return vec3(0.5 - cvHexDist(gv), id);
}

void main() {
    vec3 N = normalize(vViewNormal);
    vec3 V = normalize(vViewDir);
    float ndotv = abs(dot(N, V));
    float fres = pow(clamp(1.0 - ndotv, 0.0, 1.0), 2.2);
    float k = clamp(CvProgress, 0.0, 1.0);
    vec3 tint = vColor.rgb;

    if (CvMode < 0.5) {
        // ---- Mode 0: 3D 锥管流体喷射鞘（穿透龙矢 / 飞弹尾焰 / 远程苍蓝光矛） ----
        float u = vUV.x;
        float v = clamp(vUV.y, 0.0, 1.0);
        float ang = u * 6.2831853;
        vec2 cyl = vec2(cos(ang) * 1.32 + sin(ang) * 0.62, v * 3.6);

        vec2 warp = vec2(
            cvFbm3(cyl * 1.35 + vec2(CvTime * 2.6, -CvTime * 6.8)),
            cvFbm3(cyl * 1.75 + vec2(-CvTime * 2.1, -CvTime * 8.2) + 4.3)
        );
        float turb = cvFbm3(cyl * 2.05 + warp * 1.20 + vec2(v * 1.9, -CvTime * 10.5));
        float fine = cvVnoise(vec2(cyl.x * 3.8 + warp.x * 2.4, v * 10.0 - CvTime * 14.5));

        float baseIn = smoothstep(0.0, 0.10, v);
        float tipThresh = mix(0.14, 0.86, pow(max(0.0, v), 1.15)) + k * 0.48;
        float body = smoothstep(tipThresh - 0.18, tipThresh + 0.14, turb * 0.80 + fine * 0.28);
        float tipFade = 1.0 - smoothstep(0.74, 1.0, v);
        float mask = baseIn * body * tipFade;
        if (mask < 0.015) discard;

        float heat = clamp((1.0 - v * 0.72) * 0.64 + turb * 0.36 + fine * 0.16 - k * 0.30, 0.0, 1.0);
        vec3 darkRim = tint * vec3(0.24, 0.12, 0.18);
        vec3 midCol = tint;
        vec3 warmCol = mix(tint, vec3(1.00, 0.90, 0.70), 0.56);
        vec3 hotCol = vec3(1.00, 0.99, 0.94);

        vec3 col = mix(darkRim, midCol, smoothstep(0.06, 0.38, heat));
        col = mix(col, warmCol, smoothstep(0.36, 0.68, heat));
        col = mix(col, hotCol, smoothstep(0.66, 0.93, heat));
        col *= CvIntensity * (1.02 + 0.36 * fine);

        float alpha = clamp(mask * vColor.a * (1.0 - k * 0.68), 0.0, 0.96);
        fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(1.22)), alpha);
        return;
    }

    if (CvMode < 1.5) {
        // ---- Mode 1: 六角棱晶力场小弧盾（弹反架势 / 远程开盾 / 弹反涟漪 / 第三人称护膜） ----
        bool closed = vUV.x > 1.5;
        float uNorm = closed ? fract(vUV.x - 2.0) : clamp(vUV.x, 0.0, 1.0);
        float h = clamp(vUV.y, 0.0, 1.0);

        if (!closed) {
            vec2 q = vec2((uNorm - 0.5) * 2.0, (h - 0.5) * 2.0);
            float hexSdf = max(abs(q.y) * 1.04, abs(q.x) * 0.86 + abs(q.y) * 0.44);
            float shieldMask = 1.0 - smoothstep(0.90, 0.97, hexSdf);
            if (shieldMask < 0.008) discard;

            float centerDist = length(q);
            float aperture = smoothstep(0.14, 0.28, centerDist);
            float dAim = (centerDist - 0.20) / 0.022;
            float aimRing = exp(-(dAim * dAim)) * 0.36;

            vec3 hexInfo = cvHexCell(vec2(q.x * 1.32, q.y * 1.0), 4.4);
            float hexD = hexInfo.x;
            float cellRand = cvHash21(hexInfo.yz + vec2(3.7, 9.1));
            float hexLine = 1.0 - smoothstep(0.026, 0.088, hexD);
            float hexBack = 1.0 - smoothstep(0.06, 0.15, hexD);

            float angQ = atan(q.y, q.x);
            float frameBack = smoothstep(0.70, 0.89, hexSdf) * shieldMask;
            float outerWire = (1.0 - smoothstep(0.014, 0.048, abs(hexSdf - 0.88))) * shieldMask;
            float innerWire = (1.0 - smoothstep(0.012, 0.038, abs(hexSdf - 0.74))) * shieldMask;
            float cornerNode = pow(max(0.0, abs(cos(angQ * 3.0))), 6.0) * smoothstep(0.68, 0.88, hexSdf) * shieldMask;
            float flowBorder = 0.62 + 0.38 * sin(angQ * 3.0 - CvTime * 6.2);
            float diagSheen = smoothstep(0.70, 0.96, 0.5 + 0.5 * sin(q.x * 4.4 + q.y * 3.6 - CvTime * 4.2));

            float hitRing = 0.0;
            float starFlash = 0.0;
            float tileFlash = 0.0;
            float tileKeep = 1.0;
            if (k > 0.01) {
                float easeK = 1.0 - (1.0 - k) * (1.0 - k);
                float ringR = mix(0.05, 1.12, easeK);
                float dRing = (hexSdf - ringR) / 0.12;
                hitRing = exp(-(dRing * dRing)) * (1.0 - k * 0.50);

                float flashEnv = 1.0 - smoothstep(0.0, 0.45, k);
                float crossArm = exp(-abs(q.y) * 20.0) * exp(-abs(q.x) * 3.2)
                               + exp(-abs(q.x) * 20.0) * exp(-abs(q.y) * 3.2);
                float diamond = exp(-((abs(q.x) + abs(q.y)) * 4.2));
                starFlash = clamp((crossArm * 0.95 + diamond * 0.85) * flashEnv, 0.0, 1.2);

                float shatterThresh = max(0.0, (k - 0.14) * 1.18 - (1.0 - hexSdf) * 0.30);
                float diff = cellRand - shatterThresh;
                tileFlash = (1.0 - smoothstep(0.0, 0.18, abs(diff))) * smoothstep(0.10, 0.24, k) * (1.0 - k * 0.55);
                tileKeep = mix(1.0, smoothstep(-0.08, 0.04, diff), smoothstep(0.14, 0.26, k));
                if (tileKeep < 0.01 && starFlash < 0.02 && hitRing < 0.02) discard;
            }

            float latMask = mix(0.22, 0.62, smoothstep(0.20, 0.78, hexSdf));
            vec3 darkNavy = vec3(0.02, 0.12, 0.28);
            float backA = vColor.a * shieldMask * tileKeep * (
                0.04 * aperture
                + frameBack * 0.58
                + hexBack * mix(0.06, 0.26, aperture)
                + innerWire * 0.24
            );

            vec3 cyanBase = tint;
            vec3 cyanBright = mix(tint, vec3(0.95, 0.99, 1.0), 0.84);
            float glowWeight = clamp(
                hexLine * latMask * aperture
                + outerWire * 0.92
                + innerWire * 0.45
                + cornerNode * 0.78
                + aimRing
                + hitRing * 0.95
                + tileFlash * 0.85
                + starFlash * 0.95
                + diagSheen * 0.18 * aperture,
                0.0, 1.35
            );
            float energyA = glowWeight * vColor.a * shieldMask * max(tileKeep, clamp(hitRing + starFlash, 0.0, 1.0));
            float finalA = clamp(max(backA, energyA), 0.0, 0.95);
            if (finalA < 0.010) discard;

            vec3 energyCol = mix(cyanBase, cyanBright, clamp(
                outerWire * 0.72
                + cornerNode * 0.58
                + hitRing * 0.68
                + starFlash * 0.80
                + tileFlash * 0.64
                + flowBorder * 0.22,
                0.0, 0.90
            ));
            vec3 premul = darkNavy * backA * (1.0 - clamp(glowWeight, 0.0, 0.72))
                        + energyCol * (energyA * min(CvIntensity, 1.48));
            fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.26)), finalA);
            return;
        }

        // 第三人称闭合 3D 菲涅尔冰蓝护膜（边缘叠加克制六角晶格，与第一人称同语言）
        float vEnv = smoothstep(0.0, 0.16, h) * (1.0 - smoothstep(0.84, 1.0, h));
        if (vEnv < 0.008) discard;

        float ang = uNorm * 6.2831853;
        vec2 domeCoord = vec2(cos(ang) * 2.2, h * 3.2);
        float grain = cvFbm3(domeCoord + vec2(CvTime * 0.85, -CvTime * 1.15));
        float hexD = cvHexEdge(vec2(uNorm * 2.6, h * 1.45), 6.5);
        float hexLine = (1.0 - smoothstep(0.032, 0.10, hexD)) * (0.20 + 0.80 * fres);
        float diagWave = 0.5 + 0.5 * sin(uNorm * 12.566 + h * 11.0 - CvTime * 5.2);
        float sheen = smoothstep(0.68, 0.95, diagWave) * (0.28 + 0.72 * fres);
        float rimBand = 1.0 - smoothstep(0.0, 0.14, min(h, 1.0 - h));

        float crispRim = smoothstep(0.36, 0.88, fres);
        vec3 deepCol = tint * vec3(0.14, 0.28, 0.44);
        vec3 midCol = mix(deepCol, tint, clamp(0.34 + 0.52 * fres + 0.22 * grain, 0.0, 1.0));
        vec3 hiCol = mix(tint, vec3(0.92, 0.99, 1.0), 0.76);
        vec3 col = mix(midCol, hiCol, clamp(crispRim * 0.72 + rimBand * 0.44 + hexLine * 0.42 + sheen * 0.34, 0.0, 0.94));
        col *= CvIntensity;

        float a = vColor.a * vEnv * (
            0.030
            + 0.46 * fres
            + 0.24 * hexLine
            + 0.26 * rimBand * (0.45 + 0.55 * grain)
            + 0.16 * sheen
        );
        a = clamp(a, 0.0, 0.72);
        if (a < 0.010) discard;
        fragColor = vec4(clamp(col * a, vec3(0.0), vec3(1.16)), a);
        return;
    }

    if (CvMode < 2.5) {
        // ---- Mode 2: 360° 有机裂解爆裂穹壳（爆裂飞弹赤蚀崩裂 / 飞弹能量核 / 架势破散核） ----
        float ang = vUV.x * 6.2831853;
        float lat = clamp(vUV.y, 0.0, 1.0);
        vec2 sp = vec2(cos(ang) * 1.45 + sin(ang) * 0.55, lat * 3.1);

        vec2 warp = vec2(
            cvFbm3(sp * 1.5 + vec2(CvTime * 2.1, -CvTime * 1.6)),
            cvFbm3(sp * 1.6 + vec2(-CvTime * 1.8, CvTime * 2.4) + 5.1)
        );
        float org = cvFbm3(sp * 2.1 + warp * 1.32);
        float rimF = pow(clamp(1.0 - ndotv, 0.0, 1.0), 1.85);

        // 随生命周期有机撕裂出越来越大的破口，边缘烧亮裂纹脊
        float thresh = k * 0.94;
        float diss = smoothstep(thresh - 0.14, thresh + 0.16, org * 0.72 + rimF * 0.38 + 0.16);
        if (diss < 0.02) discard;

        float crack = smoothstep(0.04, 0.24, diss) * (1.0 - smoothstep(0.24, 0.58, diss));
        float ridge = smoothstep(0.54, 0.84, org);

        vec3 darkCore = tint * vec3(0.14, 0.03, 0.06);
        vec3 midCol = tint;
        vec3 hotCrack = mix(tint, vec3(1.00, 0.92, 0.72), 0.82);

        vec3 col = mix(darkCore, midCol, clamp(0.26 + org * 0.72 + rimF * 0.36, 0.0, 1.0));
        col = mix(col, hotCrack, clamp(crack * 0.88 + ridge * 0.34 + rimF * 0.24, 0.0, 0.95));
        col *= CvIntensity * (1.05 + 0.30 * crack);

        float alpha = clamp(diss * vColor.a * (1.0 - k * 0.38), 0.0, 0.96);
        fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(1.24)), alpha);
        return;
    }

    // ---- Mode 3: 贴身柔顺环流气膜（红槽增伤环身流气 / 切槽单弧虚影） ----
    float u = vUV.x;
    float v = clamp(vUV.y, 0.0, 1.0);
    float ang = u * 6.2831853;
    vec2 flowCoord = vec2(cos(ang) * 1.6 + sin(ang) * 0.7, v * 2.8);
    float f1 = cvFbm3(flowCoord + vec2(CvTime * 2.8, -CvTime * 3.6));
    float f2 = cvVnoise(vec2(cos(ang) * 3.2 - CvTime * 2.6, sin(ang) * 3.2 + v * 5.0 - CvTime * 4.4));

    float vEnv = smoothstep(0.0, 0.22, v) * (1.0 - smoothstep(0.76, 1.0, v));
    float strand = smoothstep(0.24, 0.76, f1 * 0.70 + f2 * 0.30);
    float mask = vEnv * strand;
    if (mask < 0.012) discard;

    vec3 darkRim = tint * vec3(0.22, 0.06, 0.12);
    vec3 hiCol = mix(tint, vec3(1.00, 0.92, 0.80), 0.72);
    vec3 col = mix(darkRim, tint, clamp(0.35 + f1 * 0.75, 0.0, 1.0));
    col = mix(col, hiCol, clamp(smoothstep(0.62, 0.90, f2) * 0.65 + fres * 0.30, 0.0, 0.82));
    col *= CvIntensity;

    float alpha = clamp(mask * vColor.a * (0.45 + 0.55 * fres), 0.0, 0.82);
    if (alpha < 0.010) discard;
    fragColor = vec4(clamp(col * alpha, vec3(0.0), vec3(1.12)), alpha);
}

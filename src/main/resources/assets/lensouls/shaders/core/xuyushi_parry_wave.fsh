#version 150

// 虚与实 · 蓝槽近战弹反气浪着色器（预乘 Alpha，全羽化零硬边，厚重体积云团，无极角接缝）
// vUV 位于 [-1.0, 1.0] x [-1.0, 1.0]
// PwMode < 0.5: 弹反架势（羽化旋涌青蓝气浪环 + 柔和气压晕 + 准星透光孔，无杂乱划光）
// PwMode >= 0.5: 弹反成功（接触耀斑 + 4 阶厚重体积感翻涌气浪穹环 + 慢推中空消散）

in vec2 vUV;
in vec4 vColor;

uniform float PwTime;
uniform float PwMode;
uniform float PwProgress;
uniform float PwIntensity;

out vec4 fragColor;

float pwHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float pwVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = pwHash21(i);
    float b = pwHash21(i + vec2(1.0, 0.0));
    float c = pwHash21(i + vec2(0.0, 1.0));
    float d = pwHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float pwFbm3(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * pwVnoise(p);
        p = p * 2.08 + vec2(1.7, -2.3);
        a *= 0.5;
    }
    return v;
}

float pwFbm4(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * pwVnoise(p);
        p = p * 2.07 + vec2(1.9, -2.4);
        a *= 0.5;
    }
    return v;
}

vec2 pwRot2(vec2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
}

void main() {
    vec2 p = vUV;
    float r = length(p);
    if (r > 1.0) discard;

    // 宽羽化边界保护：气浪绝不裁切在圆形边框上
    float edgeGuard = 1.0 - smoothstep(0.74, 1.0, r);
    vec2 dir2 = r > 1e-4 ? (p / r) : vec2(1.0, 0.0);
    float ang = r > 1e-4 ? atan(p.y, p.x) : 0.0;

    vec3 deepTeal = vec3(0.012, 0.12, 0.20);
    vec3 shadowTeal = vec3(0.05, 0.30, 0.42);
    vec3 cyanMist = vec3(0.32, 0.84, 0.93);
    vec3 hotWhite = vec3(0.92, 0.99, 1.0);

    if (PwMode < 0.5) {
        // ---- Mode 0: 近战弹反架势（配合 3D 穹壳弹性缩放，纯净羽化旋涌气压环） ----
        float dep = clamp(PwProgress, 0.0, 1.0);
        float depEase = 1.0 - (1.0 - dep) * (1.0 - dep);
        float fieldR = mix(0.60, 0.78, depEase);

        vec2 wobDir = pwRot2(dir2, PwTime * 1.10);
        float wob = (pwFbm3(wobDir * 2.3 + vec2(PwTime * 0.65, -PwTime * 0.80)) - 0.5) * 0.08;
        float rn = (r + wob) / max(0.18, fieldR);

        // 宽羽化中心透光孔（准星处完全通透）与宽羽化外缘
        float innerAperture = smoothstep(0.24, 0.56, rn);
        float outerFeather = 1.0 - smoothstep(0.62, 1.24, rn);
        float ringEnvelope = innerAperture * outerFeather;
        if (ringEnvelope < 0.004) discard;

        // 顺时针旋涌双频域扭曲水汽雾带
        vec2 swirlA = pwRot2(dir2 * (1.40 + rn * 1.30), PwTime * 1.85 + rn * 1.45);
        vec2 swirlB = pwRot2(dir2 * (2.55 + rn * 1.85), -PwTime * 1.35 - rn * 1.05);
        float warp = pwFbm3(swirlA * 1.4 + vec2(PwTime * 0.5, -PwTime * 0.4));
        float mist = pwFbm3(swirlB * 1.25 + warp * 1.20);
        float swirlWisps = ringEnvelope * smoothstep(0.18, 0.80, mist);

        // 柔和云雾调制的压缩气晕（无生硬实线圈）
        float dCrest = (rn - 0.84) / 0.12;
        float softCrest = exp(-(dCrest * dCrest)) * (0.38 + 0.62 * mist) * outerFeather;

        // 2~3 道半透明渐隐的细旋风弧丝
        float dArc = (rn - 0.72) / 0.042;
        float arcA = smoothstep(0.35, 0.92, 0.5 + 0.5 * cos(ang * 3.0 - PwTime * 4.4));
        float arcB = smoothstep(0.45, 0.95, 0.5 + 0.5 * cos(ang * 2.0 + PwTime * 3.1 + 1.3));
        float innerArcs = exp(-(dArc * dArc)) * max(arcA, arcB * 0.72) * 0.46 * ringEnvelope;

        float backW = clamp(swirlWisps * 0.62 + softCrest * 0.48 + innerArcs * 0.25, 0.0, 0.84);
        float glowW = clamp(swirlWisps * 0.50 + softCrest * 0.54 + innerArcs * 0.48, 0.0, 1.02);

        float backA = backW * edgeGuard * vColor.a * 0.78;
        float glowA = glowW * edgeGuard * vColor.a;
        float finalA = clamp(max(backA, glowA), 0.0, 0.86);
        if (finalA < 0.006) discard;

        vec3 bodyCol = mix(shadowTeal, cyanMist, clamp(mist * 0.92 + softCrest * 0.42, 0.0, 1.0));
        vec3 col = mix(bodyCol, hotWhite, clamp(softCrest * 0.52 + innerArcs * 0.48, 0.0, 0.90));
        vec3 premul = deepTeal * backA * (1.0 - clamp(glowW * 0.55, 0.0, 0.55))
                    + col * (glowA * PwIntensity * 0.78);
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.18)), finalA);
        return;
    }

    // ---- Mode 1: 弹反成功厚重爆裂气浪（慢推阻尼曲线 + 4 阶立体自阴影翻涌雾团 + 羽化外缘） ----
    float k = clamp(PwProgress, 0.0, 1.0);
    float heavy = pow(max(k, 0.0001), 0.62) * 0.72 + (1.0 - (1.0 - k) * (1.0 - k)) * 0.28;
    float waveR = mix(0.10, 0.80, heavy);
    float innerR = mix(0.0, 0.68, smoothstep(0.22, 0.94, k));

    vec2 radDir = pwRot2(dir2, k * 0.42);
    float wob = (pwFbm3(radDir * 2.8 + vec2(PwTime * 0.35, -PwTime * 0.28)) - 0.5) * mix(0.065, 0.042, k);

    // 4 阶域扭曲厚重翻涌云团 + 径向自阴影浮雕明暗（还原高密度气压墙质感）
    vec2 flowCoord = dir2 * (2.3 + r * 2.1) - dir2 * (heavy * 3.9);
    vec2 warp = vec2(
        pwFbm3(flowCoord + vec2(PwTime * 0.75, -PwTime * 0.60)),
        pwFbm3(flowCoord * 1.35 + vec2(-PwTime * 0.68, PwTime * 0.88) + 4.2)
    );
    vec2 cloudUv = flowCoord * 1.25 + warp * 1.48;
    float cloud = pwFbm4(cloudUv);
    float cloudLead = pwFbm4(cloudUv - dir2 * 0.22);
    float relief = clamp((cloud - cloudLead) * 2.5 + 0.52, 0.0, 1.0);

    float shear = pwFbm3(vec2(dir2.x * 5.2 - dir2.y * 2.2, dir2.y * 5.2 + dir2.x * 2.2) * (0.72 + r * 0.88) - dir2 * (heavy * 4.6));
    float rayStreak = pow(max(0.0, shear), 1.85);

    // 宽羽化湍流外缘 + 延迟中空内缘（内部保持厚实雾墙，外缘自然羽化不生硬）
    float plumeR = waveR + (cloud - 0.45) * mix(0.15, 0.22, k);
    float outerFeather = 1.0 - smoothstep(plumeR - 0.16, plumeR + 0.18, r);
    float innerFeather = k < 0.20 ? 1.0 : smoothstep(max(0.0, innerR - 0.22), innerR + 0.14, r - (cloud - 0.5) * 0.13);
    float mistVolume = outerFeather * innerFeather * clamp(0.34 + cloud * 0.82 + rayStreak * 0.24, 0.0, 1.0);

    // 厚实压缩气压波脊 + 漂浮于羽雾外沿的细腻断弧
    float crestW = mix(0.115, 0.085, k);
    float dCrest = (r - (waveR + wob)) / crestW;
    float crestBand = exp(-(dCrest * dCrest)) * (0.45 + 0.55 * cloud) * smoothstep(0.03, 0.16, k);

    float dInnerArc = (r - (waveR * 0.88 + wob * 0.7)) / 0.032;
    float innerBreak = smoothstep(0.30, 0.86, 0.5 + 0.5 * cos(ang * 4.0 + heavy * 2.6 + cloud * 1.4));
    float innerRing = exp(-(dInnerArc * dInnerArc)) * innerBreak * 0.42 * smoothstep(0.08, 0.26, k);

    float leadR = min(0.92, waveR * 1.08);
    float dLead = (r - leadR) / 0.024;
    float leadBreak = smoothstep(0.24, 0.84, 0.5 + 0.5 * cos(ang * 3.0 - heavy * 3.2));
    float leadRing = exp(-(dLead * dLead)) * leadBreak * 0.36 * smoothstep(0.16, 0.36, k);

    // 接触瞬间（k < 0.28）柔羽化横长十字耀斑 + 高斯光核
    float flareEnv = 1.0 - smoothstep(0.0, 0.28, k);
    float flareX = exp(-abs(p.y) * 18.0) * exp(-abs(p.x) * 2.3);
    float flareY = exp(-abs(p.x) * 17.0) * exp(-abs(p.y) * 4.6) * 0.58;
    float flareCore = exp(-(r * r) * 15.0);
    float contactFlare = clamp((flareX * 1.08 + flareY + flareCore * 1.20) * flareEnv, 0.0, 1.38);

    // 更厚重的持留包络：前 56% 保持饱满气墙，后段缓慢沉稳消散
    float lifeFade = 1.0 - smoothstep(0.56, 1.0, k);
    float ringFade = 1.0 - smoothstep(0.66, 1.0, k);

    float backW = clamp((mistVolume * 0.92 + crestBand * 0.52) * lifeFade, 0.0, 0.94);
    float glowW = clamp(mistVolume * 0.68 * lifeFade + (crestBand * 0.60 + innerRing + leadRing) * ringFade + contactFlare, 0.0, 1.34);

    float backA = backW * edgeGuard * vColor.a * 0.88;
    float glowA = glowW * edgeGuard * vColor.a;
    float finalA = clamp(max(backA, glowA), 0.0, 0.95);
    if (finalA < 0.006) discard;

    // 体积明暗着色：云团背光暗青底 + 受光冰青脊 + 压气高光缘
    vec3 darkTrough = mix(deepTeal, shadowTeal, clamp(cloud * 0.85, 0.0, 1.0));
    vec3 litCloud = mix(darkTrough, cyanMist, clamp(relief * 0.82 + rayStreak * 0.25 + (1.0 - k) * 0.16, 0.0, 1.0));
    float hiMix = clamp(crestBand * 0.58 * relief + innerRing * 0.52 + leadRing * 0.58 + contactFlare * 0.94 + smoothstep(0.72, 0.96, relief * cloud) * 0.28, 0.0, 0.95);
    vec3 col = mix(litCloud, hotWhite, hiMix);

    vec3 premul = deepTeal * backA * (1.0 - clamp(glowW * 0.44, 0.0, 0.44))
                + col * (glowA * PwIntensity * (0.84 + 0.24 * flareEnv));
    fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.26)), finalA);
}

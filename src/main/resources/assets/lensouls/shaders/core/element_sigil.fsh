#version 150

// ============================================================================
//  LenSouls - 3A 元素命中冲击/裂隙 & 秘仪抑制封锁阵着色器
//  vUV ∈ [0,1]^2 (圆心 0.5, 0.5)
//  SgMode:
//    0 = 命中第1拍瞬爆锚点（压黑暗晕 + 锐利十字星芒 + 炽白针点核）
//    1 = 火元素破边热浪冲击环（非圆锯齿火舌前沿 + 焦暗尾雾）
//    2 = 水元素焦散水波环（双层水纹 + 高光泡沫碎边）
//    3 = 土元素多边形岩晶裂震波（八角折面冲击 + 放射状熔金地裂纹）
//    4 = 末影空间裂隙（纯黑梭形虚空撕裂口 + 霓虹电紫/冷白双刃 + 拉链合拢）
//    5 = 元素抑制·触发瞬间秘仪镇压掐灭阵（玄银刻度锁环急缩咬合 + 抽色灰化压暗波）
//    6 = 元素抑制·持续态碎裂玄银封锁环（双层慢速反向断环 + 暗底压制 + 4处卡口残色）
//    7 = 弱点透镜·战术光学锁定准星（四角括号急缩 + 刻度焦环 + 确认亮核）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float SgTime;
uniform float SgProgress;
uniform float SgMode;
uniform float SgIntensity;

float shash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float snoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = shash21(i);
    float b = shash21(i + vec2(1.0, 0.0));
    float c = shash21(i + vec2(0.0, 1.0));
    float d = shash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float sring(float r, float rad, float hw) {
    return smoothstep(hw, hw * 0.18, abs(r - rad));
}

void main() {
    vec2 p = vUV * 2.0 - 1.0;
    float r = length(p);
    float prog = clamp(SgProgress, 0.0, 1.0);

    // ---- Mode 4: 末影空间裂隙（不裁圆外，按梭形裁切） ----
    if (SgMode > 3.5 && SgMode < 4.5) {
        float openIn = smoothstep(0.0, 0.18, prog);
        float zipOut = 1.0 - smoothstep(0.38, 1.0, prog);
        float openEnv = openIn * zipOut;
        if (openEnv < 0.01) discard;

        float jitter = (snoise2(vec2(p.y * 8.0 - SgTime * 14.0, 2.3)) - 0.5) * 0.09;
        float yProfile = max(0.0, 1.0 - p.y * p.y);
        float slitW = max(0.02, 0.30 * openEnv) * pow(max(1.0e-4, yProfile), 0.62);
        float dx = abs(p.x + jitter * yProfile);
        if (dx > slitW + 0.22 || abs(p.y) > 0.98) discard;

        float voidCore = smoothstep(slitW + 0.02, slitW * 0.22, dx) * yProfile;
        float rimGlow = smoothstep(0.10, 0.010, abs(dx - slitW)) * yProfile;
        float outerArc = smoothstep(slitW + 0.22, slitW, dx) * yProfile
                * (0.45 + 0.55 * snoise2(vec2(p.y * 18.0 + SgTime * 24.0, dx * 10.0)));
        float scan = 0.76 + 0.24 * sin(p.y * 34.0 - SgTime * 26.0);

        vec3 cVoid   = vec3(0.02, 0.005, 0.05);
        vec3 cViolet = vec3(0.68, 0.18, 1.00);
        vec3 cWhite  = vec3(0.95, 0.88, 1.00);

        vec3 col = mix(cViolet, cVoid, voidCore);
        col = mix(col, cWhite, clamp(rimGlow * 0.80, 0.0, 0.90));
        col *= SgIntensity;

        float a = clamp((voidCore * 0.94 + rimGlow * 0.92 * scan + outerArc * 0.44) * openEnv * vColor.a, 0.0, 0.96);
        if (a < 0.012) discard;
        vec3 premul = col * a + cViolet * rimGlow * 0.40 * a + cWhite * pow(max(0.0, rimGlow), 2.2) * 0.32 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.38)), a);
        return;
    }

    if (r > 1.0) discard;
    float ang = r > 1.0e-4 ? atan(p.y, p.x) : 0.0;

    // ---- Mode 0: 命中第1拍瞬爆锚点（压黑暗晕 + 十字星芒 + 炽白核） ----
    if (SgMode < 0.5) {
        float life = smoothstep(0.0, 0.12, prog) * (1.0 - smoothstep(0.28, 1.0, prog));
        if (life < 0.01) discard;
        float expand = mix(0.35, 1.0, 1.0 - pow(max(1.0e-4, 1.0 - prog), 2.4));
        vec2 q = p / max(0.25, expand);
        float qr = length(q);

        // 先压暗外圈，把十字星芒和白芯衬得极锐利
        float darkHalo = exp(-qr * qr * 6.0) * smoothstep(0.08, 0.34, qr) * 0.62;
        float starH = exp(-abs(q.y) * 19.0) * exp(-abs(q.x) * 2.4);
        float starV = exp(-abs(q.x) * 24.0) * exp(-abs(q.y) * 3.8);
        float diag = exp(-abs(q.x - q.y) * 24.0) * exp(-qr * 4.5) * 0.45
                   + exp(-abs(q.x + q.y) * 24.0) * exp(-qr * 4.5) * 0.45;
        float star = clamp(starH + starV * 0.78 + diag, 0.0, 1.35);
        float core = exp(-qr * qr * 36.0);

        vec3 darkCol = vColor.rgb * 0.12;
        vec3 col = mix(darkCol, vColor.rgb, clamp(star * 0.90, 0.0, 1.0));
        col = mix(col, vec3(1.0, 0.99, 0.96), clamp(core * 1.15 + star * 0.45, 0.0, 1.0));

        float a = clamp((darkHalo + star * 0.88 + core * 0.96) * life * vColor.a, 0.0, 0.96);
        if (a < 0.012) discard;
        vec3 premul = col * a + vec3(1.0, 0.98, 0.94) * (core * 0.45 + star * 0.25) * a * SgIntensity;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.42)), a);
        return;
    }

    // ---- Mode 1: 火元素破边热浪冲击环 ----
    if (SgMode < 1.5) {
        float ease = 1.0 - pow(max(1.0e-4, 1.0 - prog), 3.0);
        float waveR = mix(0.14, 0.88, ease);
        vec2 angCoord = vec2(cos(ang) * 2.2, sin(ang) * 2.2);
        float wisp = snoise2(angCoord * 1.8 + vec2(SgTime * 2.5, -prog * 4.0));
        float fine = snoise2(angCoord * 4.5 - vec2(SgTime * 4.0, prog * 6.0));
        float rr = r + (wisp - 0.5) * (0.14 + 0.10 * prog) + (fine - 0.5) * 0.05;

        float crestW = mix(0.055, 0.12, prog);
        float crest = exp(-((rr - waveR) / crestW) * ((rr - waveR) / crestW));
        float behind = max(0.0, waveR - rr);
        float charWake = exp(-behind * 7.0) * smoothstep(waveR + 0.03, waveR - 0.03, rr) * (0.45 + 0.55 * wisp);

        float life = smoothstep(0.0, 0.08, prog) * pow(max(1.0e-4, 1.0 - prog), 1.35);
        float edgeF = smoothstep(1.0, 0.80, r);
        float heat = clamp(crest * 0.88 + fine * 0.24 - prog * 0.35, 0.0, 1.0);

        vec3 cChar   = vec3(0.15, 0.02, 0.01);
        vec3 cOrange = vec3(1.00, 0.32, 0.03);
        vec3 cGold   = vec3(1.00, 0.80, 0.20);
        vec3 cWhite  = vec3(1.00, 0.98, 0.88);

        vec3 col = mix(cChar, cOrange, smoothstep(0.12, 0.48, heat));
        col = mix(col, cGold, smoothstep(0.48, 0.82, heat));
        col = mix(col, cWhite, clamp(pow(max(0.0, crest), 2.2) * 0.72 * (1.0 - prog * 0.6), 0.0, 0.85));

        float a = clamp((crest * 0.94 + charWake * 0.66) * life * edgeF * vColor.a, 0.0, 0.94);
        if (a < 0.012) discard;
        vec3 premul = col * a + cGold * crest * 0.32 * a * SgIntensity;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.36)), a);
        return;
    }

    // ---- Mode 2: 水元素焦散水波环 ----
    if (SgMode < 2.5) {
        float ease = 1.0 - pow(max(1.0e-4, 1.0 - prog), 2.8);
        float waveR = mix(0.16, 0.90, ease);
        float ripple = 0.038 * sin(ang * 5.0 - SgTime * 5.0) + 0.022 * cos(ang * 9.0 + SgTime * 3.8);
        float rr = r + ripple;

        float c1d = (rr - waveR) / mix(0.042, 0.095, prog);
        float c2d = (rr - waveR * 0.70) / 0.052;
        float crest1 = exp(-c1d * c1d);
        float crest2 = exp(-c2d * c2d) * 0.62;
        float foamN = snoise2(vec2(cos(ang) * 4.0 + SgTime * 2.0, sin(ang) * 4.0 - prog * 5.0));
        float wake = smoothstep(waveR - 0.24, waveR, rr) * smoothstep(waveR + 0.02, waveR - 0.02, rr) * (0.35 + 0.65 * foamN);

        float life = smoothstep(0.0, 0.08, prog) * pow(max(1.0e-4, 1.0 - prog), 1.30);
        float edgeF = smoothstep(1.0, 0.84, r);

        vec3 cDeep = vec3(0.04, 0.16, 0.36);
        vec3 cCyan = vec3(0.14, 0.78, 0.98);
        vec3 cAqua = vec3(0.90, 0.99, 1.00);

        vec3 col = mix(cDeep, cCyan, clamp(wake * 0.85 + crest2 * 0.75 + crest1 * 0.65, 0.0, 1.0));
        col = mix(col, cAqua, clamp(crest1 * 0.82 + foamN * crest1 * 0.28, 0.0, 0.94));

        float a = clamp((crest1 * 0.90 + crest2 * 0.56 + wake * 0.48) * life * edgeF * vColor.a, 0.0, 0.90);
        if (a < 0.012) discard;
        vec3 premul = col * a + cAqua * crest1 * 0.28 * a * SgIntensity;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.30)), a);
        return;
    }

    // ---- Mode 3: 土元素多边形岩晶裂震波 ----
    if (SgMode < 3.5) {
        float ease = 1.0 - pow(max(1.0e-4, 1.0 - prog), 2.6);
        // 八角折面半径，彻底告别圆环感
        float octScale = cos(mod(ang + 0.392699, 0.785398) - 0.392699);
        float polyR = r * max(0.76, octScale);
        float front = mix(0.18, 0.84, ease);

        float rim = sring(polyR, front, mix(0.055, 0.095, prog));
        float innerRim = sring(polyR, front * 0.62, 0.036) * 0.68;
        // 放射状锯齿岩裂纹
        float crackAng = ang + (snoise2(vec2(r * 6.0, ang * 3.0)) - 0.5) * 0.24;
        float spokes = pow(max(0.0, abs(cos(crackAng * 4.0))), 26.0)
                * smoothstep(0.10, 0.22, polyR) * smoothstep(front + 0.04, front - 0.04, polyR);
        float bodyPlate = smoothstep(front + 0.02, front - 0.06, polyR) * smoothstep(front - 0.30, front - 0.08, polyR) * 0.36;

        float life = smoothstep(0.0, 0.08, prog) * pow(max(1.0e-4, 1.0 - prog), 1.35);
        vec3 cBasalt = vec3(0.11, 0.07, 0.04);
        vec3 cAmber  = vec3(0.98, 0.72, 0.18);
        vec3 cGoldHi = vec3(1.00, 0.96, 0.76);

        vec3 col = mix(cBasalt, cAmber, clamp(rim * 0.92 + innerRim * 0.75 + spokes * 0.95, 0.0, 1.0));
        col = mix(col, cGoldHi, clamp(spokes * 0.68 + pow(max(0.0, rim), 2.0) * 0.55, 0.0, 0.90));

        float a = clamp((bodyPlate + rim * 0.94 + innerRim * 0.62 + spokes * 0.92) * life * vColor.a, 0.0, 0.94);
        if (a < 0.012) discard;
        vec3 premul = col * a + cAmber * (rim * 0.28 + spokes * 0.34) * a * SgIntensity;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.32)), a);
        return;
    }

    // ---- Mode 5: 元素抑制·触发瞬间秘仪镇压掐灭阵 ----
    if (SgMode < 5.5) {
        // 0..0.38 急速向心咬合锁死；0.38..1.0 抽色压暗消散
        float snap = 1.0 - pow(max(1.0e-4, 1.0 - clamp(prog / 0.42, 0.0, 1.0)), 3.0);
        float drain = smoothstep(0.18, 0.78, prog);
        float life = smoothstep(0.0, 0.07, prog) * (1.0 - smoothstep(0.58, 1.0, prog));
        if (life < 0.01) discard;

        float lockR = mix(0.92, 0.48, snap);
        float rotA = ang + snap * 1.15;
        float rotB = ang - snap * 1.45;

        // 外圈冷玄银精密刻度环 + 8 枚向心锁齿
        float teeth = smoothstep(0.42, 0.85, cos(rotA * 8.0));
        float outerLock = sring(r, lockR, 0.044) * (0.68 + 0.32 * teeth);
        float inwardTeeth = smoothstep(lockR + 0.01, lockR - 0.02, r)
                * smoothstep(lockR - 0.14, lockR - 0.06, r) * pow(max(0.0, teeth), 2.5);
        // 内圈反向旋转断弧（缺口制造封印机械感）
        float brokenArc = sring(r, lockR * 0.72, 0.026) * smoothstep(-0.15, 0.25, cos(rotB * 3.0));
        // 4 道十字镇压锁钳
        float clamps = pow(max(0.0, abs(cos(rotA * 2.0))), 28.0)
                * smoothstep(lockR - 0.16, lockR - 0.04, r) * smoothstep(lockR + 0.12, lockR + 0.02, r);
        // 抽干吸色暗灰底波（先压暗目标身上的鲜艳元素光）
        float darkDisc = smoothstep(lockR + 0.08, lockR * 0.35, r) * (0.48 - 0.18 * drain);
        float quenchWave = sring(r, mix(0.88, 0.12, smoothstep(0.08, 0.68, prog)), 0.065);

        vec3 cObsidian = vec3(0.07, 0.08, 0.10);
        vec3 cSilver   = vec3(0.70, 0.77, 0.86);
        vec3 cColdHi   = vec3(0.92, 0.96, 1.00);
        // 被抑制元素色迅速褪成灰烬
        vec3 fadingEl  = mix(vColor.rgb, vec3(0.32, 0.34, 0.38), drain);

        vec3 col = mix(cObsidian, cSilver, clamp(outerLock * 0.90 + brokenArc * 0.78 + inwardTeeth * 0.75, 0.0, 1.0));
        col = mix(col, fadingEl, clamp(quenchWave * 0.72 * (1.0 - drain * 0.7), 0.0, 0.80));
        col = mix(col, cColdHi, clamp(clamps * 0.95 + outerLock * teeth * 0.45, 0.0, 0.92));

        float a = clamp((darkDisc + outerLock * 0.94 + inwardTeeth * 0.82 + brokenArc * 0.76 + clamps * 0.92 + quenchWave * 0.62)
                * life * vColor.a, 0.0, 0.95);
        if (a < 0.012) discard;
        vec3 premul = col * a + cColdHi * clamps * 0.26 * a * SgIntensity;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.28)), a);
        return;
    }

    // ---- Mode 6: 元素抑制·持续态碎裂玄银封锁环（替代塑料腰环） ----
    if (SgMode < 6.5) {
        float rotOuter = ang + SgTime * 0.55;
        float rotInner = ang - SgTime * 0.85;

        // 暗沉铅灰底环：保证白天与光影下也有厚重镇压感
        float shadowBand = sring(r, 0.80, 0.115) * 0.52;
        // 外断环：4 段精密玄银弧，留出清晰机械缺口
        float segOuter = smoothstep(-0.08, 0.18, cos(rotOuter * 4.0));
        float outerArc = sring(r, 0.84, 0.036) * segOuter;
        // 细密压制刻度齿
        float ticks = smoothstep(0.45, 0.85, sin(rotOuter * 24.0))
                * smoothstep(0.70, 0.76, r) * smoothstep(0.84, 0.79, r);
        // 内断环：3 段反向缓慢旋转的封印弧
        float segInner = smoothstep(0.10, 0.35, cos(rotInner * 3.0));
        float innerArc = sring(r, 0.68, 0.024) * segInner;
        // 4 处卡口锁扣：仅在此处漏出克制的被抑制元素残色，一眼分辨抑制的是哪种元素
        float notchMask = pow(max(0.0, abs(cos((rotOuter + 0.392699) * 2.0))), 26.0)
                * smoothstep(0.68, 0.76, r) * smoothstep(0.95, 0.86, r);
        float emberPulse = 0.65 + 0.35 * sin(SgTime * 4.2 + ang * 2.0);

        vec3 cDark   = vec3(0.06, 0.07, 0.09);
        vec3 cSilver = vec3(0.66, 0.73, 0.82);
        vec3 cIce    = vec3(0.88, 0.94, 1.00);
        // 元素残色压低 25% 饱和亮度，避免误认成亮闪闪的增益 Buff
        vec3 cSealEl = mix(vColor.rgb, cSilver, 0.22);

        vec3 col = mix(cDark, cSilver, clamp(outerArc * 0.92 + innerArc * 0.76 + ticks * 0.62, 0.0, 1.0));
        col = mix(col, cSealEl, clamp(notchMask * 0.92 * emberPulse, 0.0, 0.92));
        col = mix(col, cIce, clamp(outerArc * 0.24 + notchMask * 0.25, 0.0, 0.55));

        float a = clamp((shadowBand + outerArc * 0.92 + innerArc * 0.78 + ticks * 0.58 + notchMask * 0.94)
                * vColor.a * SgIntensity, 0.0, 0.92);
        if (a < 0.012) discard;
        vec3 premul = col * a + cSealEl * notchMask * 0.28 * emberPulse * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.22)), a);
        return;
    }

    // ---- Mode 7: 弱点透镜·战术光学锁定准星 ----
    float lock = smoothstep(0.0, 0.36, prog);
    float life = smoothstep(0.0, 0.06, prog) * (1.0 - smoothstep(0.55, 1.0, prog));
    if (life < 0.01) discard;

    float shrink = mix(0.88, 0.44, lock);
    vec2 ap = abs(p);
    float boxD = max(ap.x, ap.y);
    float brackets = smoothstep(0.042, 0.010, abs(boxD - shrink))
            * smoothstep(shrink * 0.38, shrink * 0.54, min(ap.x, ap.y));
    float dial = sring(r, shrink * 0.74, 0.022)
            * (0.45 + 0.55 * smoothstep(0.25, 0.80, sin((ang + SgTime * 2.6) * 16.0)));
    float confirm = smoothstep(0.26, 0.38, prog) * (1.0 - smoothstep(0.42, 0.72, prog));
    float coreDot = exp(-r * r * 72.0) * (0.75 + 0.55 * confirm);
    float darkBack = smoothstep(shrink * 0.92, shrink * 0.20, r) * 0.22;

    vec3 cDark  = vec3(0.03, 0.09, 0.14);
    vec3 cCyan  = vec3(0.24, 0.86, 0.96);
    vec3 cWhite = vec3(0.92, 0.99, 1.00);

    vec3 col = mix(cDark, cCyan, clamp(brackets * 0.95 + dial * 0.85, 0.0, 1.0));
    col = mix(col, cWhite, clamp(coreDot * 1.10 + brackets * 0.35 + confirm * 0.35, 0.0, 0.95));

    float a = clamp((darkBack + brackets * 0.94 + dial * 0.78 + coreDot * 0.96) * life * vColor.a, 0.0, 0.94);
    if (a < 0.012) discard;
    vec3 premul = col * a + cWhite * (coreDot * 0.42 + confirm * brackets * 0.26) * a * SgIntensity;
    fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.34)), a);
}

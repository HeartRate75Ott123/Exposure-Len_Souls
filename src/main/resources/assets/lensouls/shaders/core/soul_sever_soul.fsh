#version 150

// ============================================================================
//  Len Souls - 夺魂索命专属流体着色器（零硬边 / 零折线 / 零翻面抽搐）
//
//  SsMode:
//    0.0 = 胸口冥玉摄魂印 + 断脉光刃（失败态为三段柔和碎裂紫弧化雾）
//    1.0 = 离体命魂（多层域扭曲 fBM 流体幽焰 + 玉白通透灵核 + 丝滑曳尾）
//    2.0 = 胸口到命魂的流体烟丝桥（3 缕纤细水墨青烟丝，拉远后自中段扯断回卷）
//
//  混合模式：WorldFxPass 预乘 Alpha（GL_ONE, GL_ONE_MINUS_SRC_ALPHA）
//  GLSL 150 安全规范：
//    - 全部自定义符号带 ss 前缀，避免内置函数/保留字冲突；
//    - 所有 smoothstep 严格保证 edge0 < edge1（绝不反序）；
//    - 零 pow() 负底数风险，全部平方写作 x * x。
// ============================================================================

in vec2 ssUv;
out vec4 fragColor;

uniform float SsTime;
uniform float SsProgress;
uniform float SsMode;
uniform float SsSuccess;
uniform float SsAlpha;
uniform float SsSeed;
uniform float SsAspect;
uniform float SsSnap;

float ssSat(float x) {
    return clamp(x, 0.0, 1.0);
}

vec2 ssRot(vec2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
}

float ssHash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float ssVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = ssHash21(i);
    float b = ssHash21(i + vec2(1.0, 0.0));
    float c = ssHash21(i + vec2(0.0, 1.0));
    float d = ssHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float ssFbm(vec2 p) {
    float val = 0.0;
    float amp = 0.52;
    mat2 rotM = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        val += amp * ssVnoise(p);
        p = rotM * p * 2.04 + vec2(11.3, 7.1);
        amp *= 0.50;
    }
    return val;
}

float ssBoxGuard(vec2 uv, float edgeStart, float edgeEnd) {
    float gx = 1.0 - smoothstep(edgeStart, edgeEnd, abs(uv.x));
    float gy = 1.0 - smoothstep(edgeStart, edgeEnd, abs(uv.y));
    return gx * gy;
}

// 计算单段柔和圆弧的亮丝与柔晕（端点平滑羽化，绝无硬切角）
vec2 ssSoftArc(vec2 p, float radius, float centerAng, float halfSpan) {
    float r = length(p);
    float a = atan(p.y, p.x);
    float da = abs(atan(sin(a - centerAng), cos(a - centerAng)));
    float spanMask = 1.0 - smoothstep(halfSpan * 0.52, halfSpan, da);
    float rd = abs(r - radius);
    float line = exp(-rd * 28.0) * spanMask;
    float halo = exp(-rd * 8.5) * spanMask;
    return vec2(line, halo);
}

// ============================================================================
//  Mode 0: 胸口冥玉摄魂印 + 断脉光刃（成功） / 三段柔和紫弧碎散（失败）
// ============================================================================
vec4 evalSealMode(vec3 colInk, vec3 colDeep, vec3 colMid, vec3 colCore) {
    float u = ssSat(SsProgress);
    float suc = ssSat(SsSuccess);
    float aspect = max(1.0, SsAspect);
    vec2 p = vec2(ssUv.x * aspect, ssUv.y);
    float guard = ssBoxGuard(ssUv, 0.72, 0.98);

    // 连续柔雾暗底（不随扇区跳变，白天浅色场景也能柔和压出层次）
    float r = length(p);
    vec2 flowUv = p * 2.05 + vec2(SsSeed * 3.7, -SsTime * 0.55);
    float n1 = ssFbm(flowUv);
    float n2 = ssFbm(flowUv * 1.65 + vec2(n1 * 1.35, -SsTime * 0.75));
    float mistSpread = mix(0.46, 0.90, smoothstep(0.0, 0.65, u));
    float mistRad = exp(-(r * r) / max(0.08, mistSpread * mistSpread * 0.44));
    float mistNoise = smoothstep(0.22, 0.84, n2);
    float mistMask = mistRad * (0.45 + 0.55 * mistNoise) * (1.0 - smoothstep(0.42, 1.0, u));

    if (suc > 0.5) {
        // ---- 成功态：锁魂收束 -> 断脉一闪 -> 印裂化烟 ----
        float lockIn = smoothstep(0.0, 0.22, u);
        float splitP = smoothstep(0.22, 0.70, u);
        float dissolve = smoothstep(0.32, 0.96, u);

        // 沿 7 度微倾角柔和切开上下两半（用平滑过渡避免中缝硬线）
        vec2 rp = ssRot(p, 0.12);
        float halfBlend = smoothstep(-0.04, 0.04, rp.y) * 2.0 - 1.0;
        vec2 sp = rp - vec2(halfBlend * splitP * 0.05, halfBlend * splitP * 0.11);

        // 域扭曲侵蚀：后段丝丝缕缕化烟消融
        float erode = smoothstep(dissolve * 0.86 - 0.16, dissolve * 0.86 + 0.26, n2);
        float sealEnv = smoothstep(0.0, 0.10, u) * (1.0 - smoothstep(0.54, 0.98, u)) * erode;

        // 1) 外层微旋冥玉环（4 处柔和呼吸缺口）
        vec2 ringP = ssRot(sp, SsTime * 0.52 + SsSeed);
        float ringR = mix(0.60, 0.43, lockIn) + splitP * 0.14;
        float ringDist = abs(length(ringP) - ringR);
        float ang = atan(ringP.y, ringP.x);
        float arcGap = smoothstep(-0.35, 0.45, sin(ang * 4.0 + 0.6));
        float outerRing = exp(-ringDist * 26.0) * (0.35 + 0.65 * arcGap);
        float outerHalo = exp(-ringDist * 8.0) * 0.34 * (0.55 + 0.45 * arcGap);

        // 2) 内层旋转星菱（柔边丝绸发光）
        vec2 diaP = ssRot(sp, -SsTime * 0.80 + 0.785398 + SsSeed * 0.5);
        float diaD = abs(diaP.x) + abs(diaP.y);
        float diaR = mix(0.39, 0.28, lockIn) + splitP * 0.08;
        float diaEdge = exp(-abs(diaD - diaR) * 28.0);
        float diaInner = exp(-abs(diaD - diaR * 0.56) * 32.0) * 0.58;
        float centerStar = exp(-length(sp) * 8.5) * (0.55 + 0.45 * (1.0 - splitP));

        // 3) 横向断脉光刃（超修长针尖收束，零硬边截断）
        float snap = ssSat(SsSnap);
        float bladeReach = mix(0.55, aspect * 0.90, smoothstep(0.08, 0.30, u));
        float bx = abs(rp.x) / max(0.25, bladeReach);
        float by = abs(rp.y);
        float taper = 1.0 + 2.5 * bx * bx;
        float bladeMask = 1.0 - smoothstep(0.28, 1.0, bx);
        float bladeCore = exp(-by * 42.0 * taper) * bladeMask * snap;
        float bladeMid = exp(-by * 12.5 * (0.78 + 0.62 * bx)) * bladeMask * snap * 0.64;
        float bladeMist = exp(-by * 5.0) * (1.0 - smoothstep(0.16, 0.96, bx)) * (0.65 + 0.35 * n1) * snap * 0.30;

        // 4) 切口扩散的苍翠余波柔环
        float waveP = smoothstep(0.14, 0.78, u);
        float waveR = 0.22 + waveP * 0.76;
        float waveRing = exp(-abs(r - waveR) * 13.0) * (1.0 - waveP) * (0.55 + 0.45 * n1) * 0.62;

        float inkAlpha = mistMask * 0.50;
        float glowSum = (outerRing * 0.80 + outerHalo + diaEdge * 0.86 + diaInner + centerStar * 0.74) * sealEnv
                      + waveRing
                      + bladeMid + bladeMist;
        float coreSum = (diaEdge * 0.40 + centerStar * 0.52) * sealEnv + bladeCore * 1.15;

        vec3 rgb = colInk * inkAlpha
                 + mix(colDeep, colMid, ssSat(0.35 + 0.65 * n2)) * glowSum * 0.95
                 + colCore * coreSum * 1.05;
        float alpha = ssSat(inkAlpha * 0.78 + glowSum * 0.68 + coreSum * 0.78);
        alpha *= guard * SsAlpha;
        rgb *= guard * SsAlpha;
        return vec4(min(rgb, vec3(1.25)), alpha);
    } else {
        // ---- 失败态：3 段独立柔边紫弧向外轻弹化雾（零硬切扇区缝！） ----
        float formIn = smoothstep(0.0, 0.16, u);
        float shatter = smoothstep(0.14, 0.74, u);
        float dissolve = smoothstep(0.26, 0.96, u);
        float erode = smoothstep(dissolve * 0.85 - 0.15, dissolve * 0.85 + 0.25, n2);
        float env = formIn * (1.0 - smoothstep(0.46, 0.98, u)) * erode;

        float fRingR = mix(0.36, 0.45, shatter);
        float lineSum = 0.0;
        float haloSum = 0.0;
        for (int k = 0; k < 3; k++) {
            float cAng = SsSeed + float(k) * 2.0943951 + 0.42;
            vec2 push = vec2(cos(cAng), sin(cAng)) * (shatter * 0.18);
            vec2 aRes = ssSoftArc(p - push, fRingR, cAng, 0.78 - shatter * 0.14);
            lineSum += aRes.x;
            haloSum += aRes.y;
        }

        // 中心一缕短促紫雾反震柔晕
        float coreRebound = exp(-(r * r) * 14.0) * (1.0 - smoothstep(0.12, 0.52, u)) * formIn * (0.65 + 0.35 * n1);

        float inkAlpha = mistMask * 0.42;
        float glowSum = (lineSum * 0.82 + haloSum * 0.36) * env + coreRebound * 0.58;
        float coreSum = (lineSum * 0.34 * env + coreRebound * 0.32);

        vec3 rgb = colInk * inkAlpha
                 + mix(colDeep, colMid, ssSat(0.30 + 0.70 * n1)) * glowSum * 0.94
                 + colCore * coreSum * 0.88;
        float alpha = ssSat(inkAlpha * 0.74 + glowSum * 0.64 + coreSum * 0.60);
        alpha *= guard * SsAlpha;
        rgb *= guard * SsAlpha;
        return vec4(min(rgb, vec3(1.15)), alpha);
    }
}

// ============================================================================
//  Mode 1: 离体命魂（多层域扭曲 fBM 流体幽焰 + 玉白通透灵核 + 丝滑曳尾）
//  UV 约定：+y 朝向命魂飘行前方，-y 朝向流体曳尾后方
// ============================================================================
vec4 evalDetachedSoulMode(vec3 colInk, vec3 colDeep, vec3 colMid, vec3 colCore) {
    float u = ssSat(SsProgress);
    float tailPull = ssSat(SsSnap);
    vec2 p = ssUv;
    float guard = ssBoxGuard(ssUv, 0.66, 0.96);

    // 命魂核心微靠上半区，给下方留出优雅舒展的烟尾空间
    vec2 headPos = vec2(0.0, 0.24);
    vec2 q = p - headPos;

    // 柔和泪滴流线形：前圆润、后随速度优雅拉长并收尖
    float below = ssSat(-q.y * 1.15);
    float yStretch = mix(1.0, 1.0 / (1.0 + 0.78 * tailPull), below);
    float xTaper = 1.0 + below * (0.45 + 0.95 * tailPull);

    // 2 层域扭曲流体（沿 -y 方向自然流淌翻涌）
    vec2 flowCoord = vec2(q.x * 2.45, q.y * 1.95) + vec2(SsSeed * 5.1, SsTime * 2.25);
    float warpA = ssFbm(flowCoord) - 0.5;
    float warpB = ssFbm(flowCoord * 1.75 + vec2(warpA * 1.85, SsTime * 1.40 + 3.7)) - 0.5;

    float sway = (warpA * 0.22 + warpB * 0.14) * (0.30 + 1.20 * below);
    vec2 fluidQ = vec2((q.x + sway) * xTaper, q.y * yStretch);
    float fd = length(fluidQ);

    // 后段化烟消融（形态侵蚀 + 淡出双通道叠加）
    float dissipate = smoothstep(0.42, 0.98, u);
    float smokeField = ssFbm(vec2(q.x * 3.1 + warpA * 1.25, q.y * 2.5 + SsTime * 2.7) + vec2(SsSeed * 2.3, 4.1));
    float wispMask = smoothstep(0.16 + dissipate * 0.52, 0.74 + dissipate * 0.20, smokeField + (0.48 - fd * 0.58));

    // 1) 幽冥深墨青外霭（大范围柔和托底，让白天草地也有清晰深邃感）
    float inkMist = exp(-fd * fd * 4.4) * (0.48 + 0.52 * smokeField) * (1.0 - dissipate * 0.78);

    // 2) 苍翠灵焰主形体（严格 edge0 < edge1，柔滑渐变如水墨灵烟！）
    float flameEnvelope = 1.0 - smoothstep(0.12, 0.64, fd + warpB * 0.22);
    float flameBody = flameEnvelope * (0.42 + 0.58 * wispMask) * (1.0 - dissipate * 0.45);

    // 3) 曳尾流光丝缕（两条柔光水墨尾烟，非硬线）
    float tailWindow = smoothstep(-0.94, -0.10, q.y) * (1.0 - smoothstep(0.02, 0.36, q.y));
    float ridge1 = exp(-abs(q.x + sway * 1.05) * (7.5 + 8.5 * below)) * tailWindow * smoothstep(0.22, 0.76, smokeField);
    float ridge2 = exp(-abs(q.x - sway * 0.85 + 0.10 * sin(q.y * 5.0 + SsTime * 3.0)) * (9.5 + 8.0 * below))
                 * tailWindow * smoothstep(0.30, 0.82, smokeField) * 0.55;
    float tailRibbons = (ridge1 + ridge2) * (0.48 + 0.52 * tailPull) * (1.0 - dissipate * 0.82);

    // 4) 玉白通透灵核 + 极柔玉晕光环（拒绝生硬细白圈）
    float headR = length(q + vec2(warpA * 0.035, warpB * 0.035));
    float coreScale = mix(0.21, 0.13, dissipate);
    float pulse = 0.94 + 0.06 * sin(SsTime * 3.8 + SsSeed * 6.0);
    float innerCore = exp(-(headR * headR) / max(0.004, coreScale * coreScale * 0.62)) * (1.0 - dissipate * 0.86) * pulse;
    float softCorona = exp(-abs(headR - coreScale * 1.25) * 11.0) * (0.42 + 0.58 * smokeField) * (1.0 - dissipate * 0.82) * 0.38;

    float inkA = inkMist * 0.42;
    float flameA = flameBody * 0.92 + tailRibbons * 0.78 + softCorona * 0.65;
    float coreA = innerCore * 1.08 + ridge1 * 0.35 * (1.0 - dissipate * 0.85);

    vec3 flameCol = mix(colDeep, colMid, ssSat(0.32 + 0.68 * smokeField + tailRibbons * 0.32));
    vec3 rgb = colInk * inkA
             + flameCol * flameA
             + colCore * coreA;
    float alpha = ssSat(inkA * 0.68 + flameA * 0.76 + coreA * 0.86);
    alpha *= guard * SsAlpha;
    rgb *= guard * SsAlpha;
    return vec4(min(rgb, vec3(1.25)), alpha);
}

// ============================================================================
//  Mode 2: 胸口 -> 离体命魂 的流体烟丝桥（3 缕纤细水墨青烟，中段扯断回卷）
//  ssUv.x: -1 = 胸口, +1 = 命魂；ssUv.y: -1..+1 横向柔纱
// ============================================================================
vec4 evalFluidTetherMode(vec3 colInk, vec3 colDeep, vec3 colMid, vec3 colCore) {
    float along = ssUv.x * 0.5 + 0.5;
    float across = ssUv.y;
    float snap = ssSat(SsSnap);

    // 两端平滑融入胸口与命魂，横向外缘严格归零
    float endSoft = smoothstep(0.0, 0.15, along) * (1.0 - smoothstep(0.85, 1.0, along));
    float sideSoft = 1.0 - smoothstep(0.68, 0.96, abs(across));

    // 中段扯断窗口：snap 0 -> 1 时从 along = 0.46 处向两侧断开、末端如烟变细回卷
    float breakDist = abs(along - 0.46);
    float gapRadius = smoothstep(0.24, 0.96, snap) * 0.55;
    float snapCut = smoothstep(gapRadius - 0.06, gapRadius + 0.16, breakDist);
    float tensionFlash = exp(-abs(snap - 0.32) * 10.0) * exp(-breakDist * 5.5) * 0.48;

    // 中段自然收细（像被拉伸的细青烟）
    float neck = mix(0.62, 1.0, 4.0 * (along - 0.5) * (along - 0.5));
    float travel = along * 4.2 - SsTime * 2.5 + SsSeed * 4.0;
    float f1 = ssFbm(vec2(travel, across * 2.1 + SsSeed)) - 0.5;
    float f2 = ssFbm(vec2(travel * 1.7 + 4.2, across * 3.0 - SsTime * 1.3)) - 0.5;

    // 3 缕纤细错落飘荡的流体青烟丝（细而灵动，绝不臃肿发厚）
    float s1Center = sin(along * 5.2 - SsTime * 3.2 + SsSeed) * 0.14 * neck + f1 * 0.22;
    float s2Center = sin(along * 7.6 - SsTime * 4.0 + SsSeed + 2.1) * 0.28 * neck + f2 * 0.26;
    float s3Center = -sin(along * 6.2 - SsTime * 2.8 + SsSeed + 4.0) * 0.25 * neck - f1 * 0.24;

    float thinMul = mix(1.0, 1.65, smoothstep(0.0, 0.58, snap));
    float d1 = abs(across - s1Center) * thinMul;
    float d2 = abs(across - s2Center) * thinMul;
    float d3 = abs(across - s3Center) * thinMul;

    float strand1 = exp(-d1 * d1 * 95.0);
    float strand2 = exp(-d2 * d2 * 62.0) * 0.72;
    float strand3 = exp(-d3 * d3 * 52.0) * 0.58;
    float softGlow = (exp(-d1 * d1 * 18.0) + exp(-d2 * d2 * 14.0) * 0.55 + exp(-d3 * d3 * 12.0) * 0.45)
                   * (0.45 + 0.55 * ssSat(f1 + 0.5)) * 0.34;
    float veilMist = exp(-(across * across) * 6.0) * (0.40 + 0.60 * ssSat(f2 + 0.5)) * 0.22;

    float wisp = (strand1 + strand2 + strand3) * (0.72 + 0.28 * ssSat(f2 + 0.5));
    float core = exp(-d1 * d1 * 240.0) * 0.72 + exp(-d2 * d2 * 180.0) * 0.36 + tensionFlash * exp(-d1 * d1 * 48.0);

    float mask = endSoft * sideSoft * snapCut * SsAlpha;
    float inkA = veilMist * 0.48 * mask;
    float midA = (wisp * 0.80 + softGlow + veilMist * 0.32) * mask;
    float coreA = core * 0.88 * mask;

    vec3 rgb = colInk * inkA
             + mix(colDeep, colMid, ssSat(0.36 + 0.64 * wisp)) * midA
             + colCore * coreA;
    float alpha = ssSat(inkA * 0.65 + midA * 0.72 + coreA * 0.82);
    return vec4(min(rgb, vec3(1.20)), alpha);
}

void main() {
    float suc = ssSat(SsSuccess);
    vec3 colInk  = mix(vec3(0.11, 0.05, 0.18), vec3(0.03, 0.16, 0.14), suc);
    vec3 colDeep = mix(vec3(0.40, 0.18, 0.66), vec3(0.08, 0.48, 0.40), suc);
    vec3 colMid  = mix(vec3(0.68, 0.46, 0.94), vec3(0.26, 0.90, 0.68), suc);
    vec3 colCore = mix(vec3(0.92, 0.86, 1.00), vec3(0.90, 1.00, 0.96), suc);

    vec4 res;
    if (SsMode < 0.5) {
        res = evalSealMode(colInk, colDeep, colMid, colCore);
    } else if (SsMode < 1.5) {
        res = evalDetachedSoulMode(colInk, colDeep, colMid, colCore);
    } else {
        res = evalFluidTetherMode(colInk, colDeep, colMid, colCore);
    }

    if (res.a < 0.003) discard;
    fragColor = res;
}

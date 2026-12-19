#version 150

// ============================================================================
//  文镜 - 3A 级秘仪几何法阵 / 冲击波 / 机誓锁敌准星 / 瞬步空间裂隙着色器
//  vUV ∈ [0,1]^2 (圆心 0.5, 0.5)
//  Mode: 0 = 常驻/符文柱 机誓齿轮 × 秘仪八角法阵（平滑连续，零碎断）
//        1 = 坠星纯地面冲击波 / 破防坍缩震荡波
//        2 = 爆发 / 炮口加速环 / 折点菱环
//        3 = 备用平滑双环能量波
//        4 = 机誓四向收缩几何锁敌准星框（直角括号 + 旋转细刻度环）
//        5 = 三维 Z 字瞬步竖直空间折跃裂隙（暗靛虚空核 + 电青/金双刃边）
//        6 = 圆形预警法阵; 7 = 长条预警; 8 = 110° 扇形扫射预警
//        9 = 幽灵流光狼紫色风魂漩涡阵（零青蓝、零机誓金：极坐标对数螺旋风刃 + 暗紫魂雾核 + 外缘风丝）
//        10 = 演出专用柔边单向气浪冲击环（快出慢收、纯主题色、轻微角向破边与空气尾雾，零回弹）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 扩散/收缩/消散进度
uniform float Intensity;
uniform float Mode;

float ring(float r, float radius, float halfW) {
    return smoothstep(halfW, halfW * 0.22, abs(r - radius));
}

void main() {
    vec2 p = vUV * 2.0 - 1.0;
    float r = length(p);

    vec3 cyan  = vec3(0.02, 0.84, 0.98);
    vec3 gold  = vec3(0.98, 0.80, 0.20);
    vec3 white = vec3(0.84, 0.97, 1.00);
    vec3 col = vColor.rgb;
    float alpha = 0.0;

    if (Mode > 9.5) {
        // ---- Mode 10: 演出专用柔边单向气浪冲击环（快出慢收、边扩边散、零回弹、零混金发黄） ----
        if (r > 1.0) discard;
        float prog = clamp(Progress, 0.0, 1.0);
        float ease = 1.0 - pow(1.0 - prog, 3.2);
        float waveR = mix(0.08, 0.90, ease);
        float ang = r > 1e-4 ? atan(p.y, p.x) : 0.0;

        // 连续周期角向气流起伏（在 ±π 处零接缝，打破 360° 死板塑料圈感）
        float wisp = 0.78
                + 0.14 * sin(ang * 3.0 + Time * 1.4)
                + 0.08 * cos(ang * 5.0 - Time * 2.1 + 1.3)
                + 0.06 * sin(ang * 9.0 + Time * 0.9 - 0.7);
        float radJitter = (wisp - 0.78) * (0.045 + 0.055 * prog);
        float rr = r + radJitter;

        // 锋面随扩散自然变宽变软，内侧拖出渐隐空气尾雾，外侧附极薄晕边
        float crestW = mix(0.042, 0.105, prog);
        float crest = exp(-pow((rr - waveR) / crestW, 2.0));
        float behind = max(0.0, waveR - rr);
        float innerTail = exp(-behind * mix(8.8, 4.4, prog))
                * smoothstep(waveR + crestW * 0.6, waveR - crestW * 0.2, rr);
        float outerHalo = exp(-pow(max(0.0, rr - waveR) / (crestW * 1.65), 2.0)) * 0.42;

        float lifeFade = smoothstep(0.0, 0.08, prog) * pow(1.0 - prog, 1.40);
        float edgeFeather = smoothstep(1.0, 0.82, r);
        float energy = (crest * 1.18 + innerTail * 0.46 + outerHalo) * clamp(wisp, 0.58, 1.18);

        vec3 c = mix(vColor.rgb, vec3(0.95, 0.99, 1.0), clamp(crest * 0.62 * (1.0 - prog * 0.60), 0.0, 0.68));
        c *= Intensity * 1.10;
        float a = clamp(energy * lifeFade * edgeFeather * vColor.a, 0.0, 0.94);
        if (a < 0.012) discard;
        fragColor = vec4(c * a, a);
        return;
    }

    if (Mode > 8.5) {
        // ---- Mode 9: 幽灵流光狼紫色风魂漩涡阵（零青蓝、零机誓金，完全响应 vColor.rgb） ----
        if (r > 1.0) discard;
        float ang = r > 1e-4 ? atan(p.y, p.x) : 0.0;

        // 强化狼品紫（高红通道）自动增强外层高能风刃密度
        float enhancedBoost = smoothstep(0.70, 0.86, vColor.r);
        vec3 deepPurple = vec3(0.14, 0.04, 0.26);      // #240B42 深渊暗紫底
        vec3 mainPurple = vColor.rgb;                   // #9B4DFF 灵能主紫 / #D946EF 强化品紫
        vec3 windTip    = vec3(0.90, 0.78, 1.00);      // #E6C8FF 淡薰衣草风芒

        // 顺时针向心卷吸的 3~4 条弯月形对数螺旋风刃（与 3D 螺旋上升风带同向顺时针，无齿轮、纯流体风感）
        float logR = log(max(r, 0.06));
        float spiralA = ang * 3.0 - logR * 4.6 - Time * 4.2;
        float spiralB = ang * 4.0 - logR * 5.4 - Time * 5.6 + 1.1;
        float crescentA = pow(0.5 + 0.5 * cos(spiralA), 3.4);
        float crescentB = pow(0.5 + 0.5 * cos(spiralB), 4.2) * (0.34 + 0.46 * enhancedBoost);
        float radialEnv = smoothstep(0.06, 0.26, r) * (1.0 - smoothstep(0.44, 0.98, r));
        float windBlades = clamp((crescentA + crescentB) * radialEnv, 0.0, 1.0);

        // 中心柔和暗紫魂雾核（随角度顺时针微旋呼吸）
        float mistSwirl = 0.74 + 0.26 * sin(ang * 2.0 - logR * 2.4 - Time * 2.8);
        float soulCore = exp(-r * r * 6.8) * mistSwirl;
        float innerMist = (1.0 - smoothstep(0.10, 0.78, r)) * 0.34;

        // 外缘向外飘散的细风弧（消除圆形边界的生硬感）
        float outerWisps = pow(0.5 + 0.5 * cos(ang * 5.0 + logR * 3.2 - Time * 3.1), 5.0)
                * smoothstep(0.58, 0.80, r) * (1.0 - smoothstep(0.84, 1.0, r)) * 0.72;
        float rimBand = 1.0 - smoothstep(0.009, 0.042, abs(r - 0.86));
        float rimArc = rimBand * (0.38 + 0.62 * pow(0.5 + 0.5 * cos(ang * 3.0 - Time * 3.6), 2.0));

        if (Progress < -0.01) {
            // 向心聚拢蓄势风环（进入预备攻击态专用：风刃自外向内收缩凝聚，兼容 setScreenBlend）
            float prog = clamp(-Progress, 0.0, 1.0);
            float lifeFade = smoothstep(0.0, 0.14, prog) * (1.0 - smoothstep(0.55, 1.0, prog));
            float ease = 1.0 - pow(1.0 - prog, 1.8);
            float waveR = mix(0.95, 0.22, ease);
            float waveRing = (1.0 - smoothstep(0.016, 0.072, abs(r - waveR)))
                    * (0.68 + 0.32 * cos(ang * 3.0 - Time * 7.5));
            float wake = (1.0 - smoothstep(waveR, waveR + 0.28, r)) * smoothstep(waveR - 0.03, waveR + 0.02, r)
                    * (0.38 + 0.62 * crescentA);

            vec3 c = mix(deepPurple, mainPurple, clamp(wake * 0.88 + windBlades * 0.50, 0.0, 1.0));
            c = mix(c, windTip, clamp(waveRing * 0.80 + outerWisps * 0.32, 0.0, 0.90));
            c *= Intensity;

            float a = clamp((waveRing * 0.94 + wake * 0.54 + outerWisps * 0.28) * lifeFade * vColor.a, 0.0, 0.88);
            if (a < 0.015) discard;
            fragColor = vec4(clamp(c * a, vec3(0.0), vec3(0.96)), a);
            return;
        }

        if (Progress > 0.01) {
            // 瞬态初始风压轻环 / 扑咬与击杀紫风扩散环（兼容 setScreenBlend，严格钳位防 Iris 负值黑斑）
            float prog = clamp(Progress, 0.0, 1.0);
            float lifeFade = smoothstep(0.0, 0.12, prog) * (1.0 - smoothstep(0.32, 1.0, prog));
            float waveR = mix(0.24, 0.94, 1.0 - pow(1.0 - prog, 1.6));
            float waveRing = (1.0 - smoothstep(0.015, 0.068, abs(r - waveR)))
                    * (0.72 + 0.28 * cos(ang * 3.0 - Time * 6.0));
            float wake = smoothstep(waveR - 0.24, waveR, r) * (1.0 - smoothstep(waveR - 0.02, waveR + 0.03, r))
                    * (0.35 + 0.65 * crescentA);

            vec3 c = mix(deepPurple, mainPurple, clamp(wake * 0.85 + windBlades * 0.45, 0.0, 1.0));
            c = mix(c, windTip, clamp(waveRing * 0.76 + outerWisps * 0.35, 0.0, 0.88));
            c *= Intensity;

            float a = clamp((waveRing * 0.92 + wake * 0.48 + outerWisps * 0.34) * lifeFade * vColor.a, 0.0, 0.88);
            if (a < 0.015) discard;
            fragColor = vec4(clamp(c * a, vec3(0.0), vec3(0.96)), a);
            return;
        }

        // 常驻贴脚漩涡阵（配合 defaultBlendFunc：暗紫魂雾实感压暗地面 + 亮紫/淡薰衣草弯月风刃浮出）
        vec3 c = mix(deepPurple, mainPurple, clamp(windBlades * 0.92 + outerWisps * 0.70 + rimArc * 0.55, 0.0, 1.0));
        c = mix(c, windTip, clamp(pow(windBlades, 1.8) * 0.74 + outerWisps * 0.42 + rimArc * 0.38, 0.0, 0.88));
        c *= Intensity;

        float a = clamp((soulCore * 0.68 + innerMist + windBlades * 0.88 + outerWisps * 0.64 + rimArc * 0.52) * vColor.a, 0.0, 0.92);
        if (a < 0.015) discard;
        fragColor = vec4(clamp(c * a, vec3(0.0), vec3(1.18)), a);
        return;
    }

    if (Mode > 7.5) {
        // ---- Mode 8: 矩阵斩舰炮 110° 贴地扇形扫射预警（vUV.x = 扫角 0 起扫 -> 1 终扫，vUV.y = 径向 0 近 -> 1 远） ----
        float flash = smoothstep(0.76, 1.0, Progress) * (0.5 + 0.5 * sin(Time * 44.0));
        vec3 baseCol = mix(vColor.rgb, vec3(1.0, 0.96, 0.88), flash * 0.62);

        // 锐利起止边轨（起扫边 u≈0 加亮提示首波扫射方向）+ 远端弧边
        float startRail = smoothstep(0.036, 0.008, vUV.x);
        float endRail = smoothstep(0.964, 0.992, vUV.x);
        float outerArc = smoothstep(0.950, 0.992, vUV.y);
        float innerArc = smoothstep(0.045, 0.008, vUV.y);
        float rails = max(max(startRail, endRail * 0.88), max(outerArc * 0.92, innerArc * 0.55));

        // 沿扫射方向（u: 0 -> 1）流动的斜向警示箭头，直观传达左->右横扫意图
        float sweepCoord = fract(vUV.x * 6.5 - Time * 2.4 - abs(vUV.y - 0.5) * 0.35);
        float sweepArrow = smoothstep(0.0, 0.14, sweepCoord) * smoothstep(0.30, 0.16, sweepCoord)
                * smoothstep(0.08, 0.18, vUV.y) * smoothstep(0.94, 0.84, vUV.y) * (1.0 - rails);

        // 随蓄力径向推进的充能波与高亮弧线前沿
        float fill = smoothstep(Progress + 0.04, Progress - 0.04, vUV.y) * (0.18 + 0.24 * Progress);
        float frontArc = smoothstep(0.038, 0.0, abs(vUV.y - Progress)) * 0.88;

        float a = clamp(0.14 + fill + rails * 0.90 + sweepArrow * 0.34 + frontArc, 0.0, 0.94);
        vec3 c = baseCol + vec3(1.0, 0.97, 0.90) * (startRail * 0.48 + endRail * 0.26 + outerArc * 0.30 + frontArc * 0.48);
        a *= vColor.a * smoothstep(0.0, 0.14, Progress + 0.08);
        if (a < 0.015) discard;
        fragColor = vec4(c * a, a);
        return;
    }

    if (Mode > 6.5) {
        // ---- Mode 7: 1:1 对齐季沧癸长条红毯预警光学质感（配合 defaultBlendFunc：深邃压暗玻璃底 + HDR 炽亮双轨/前沿/V 型箭头） ----
        float sideDist = abs(vUV.x - 0.5) * 2.0;
        float flash = smoothstep(0.80, 1.0, Progress) * (0.5 + 0.5 * sin(Time * 42.0));
        vec3 baseCol = mix(vColor.rgb, vec3(1.0, 0.96, 0.88), flash * 0.65);

        float rail = smoothstep(0.82, 0.95, sideDist);
        float endCap = smoothstep(0.94, 0.99, vUV.y) + smoothstep(0.06, 0.01, vUV.y);

        float chevronCoord = fract((vUV.y * 5.0 - sideDist * 0.45) - Time * 2.4);
        float chevron = smoothstep(0.0, 0.14, chevronCoord) * smoothstep(0.32, 0.18, chevronCoord) * (1.0 - rail);

        float fill = smoothstep(Progress + 0.04, Progress - 0.03, vUV.y) * (0.26 + 0.32 * Progress);
        float frontLine = smoothstep(0.04, 0.0, abs(vUV.y - Progress)) * 0.92;

        float a = clamp(0.18 + fill + rail * 0.94 + endCap * 0.72 + chevron * 0.44 + frontLine, 0.0, 1.0);
        vec3 c = baseCol + vec3(1.0) * (rail * 0.34 + frontLine * 0.54);
        a *= vColor.a * smoothstep(0.0, 0.12, Progress + 0.08);
        if (a < 0.015) discard;
        fragColor = vec4(c * a, a);
        return;
    }

    if (Mode > 5.5) {
        // ---- Mode 6: 文镜秘仪圆形预警法阵（对齐季沧癸预乘压暗玻璃底 + 0..0.72 充能扩满 + 0.72..1.0 临爆向心蓄压满弓） ----
        if (r > 1.0) discard;
        float ang = atan(p.y, p.x);

        // 0.0..0.72 蓄力扩满判定边界；0.72..1.0 临爆锁边 + 内环向心蓄压 + 高频白闪
        float chargeU = clamp(Progress / 0.72, 0.0, 1.0);
        float waveR = 1.0 - pow(max(0.0, 1.0 - chargeU), 1.45);
        float lockU = clamp((Progress - 0.72) / 0.28, 0.0, 1.0);
        float lockEase = lockU * lockU * (3.0 - 2.0 * lockU);

        float flash = smoothstep(0.72, 1.0, Progress) * (0.5 + 0.5 * sin(Time * 46.0));
        vec3 baseCol = mix(vColor.rgb, vec3(0.92, 0.98, 1.0), flash * 0.58 + lockEase * 0.14);

        // 外边界忠实锁定在 r = 0.95..1.0，绝不虚胖或缩丢真实判定范围
        float outerRing = smoothstep(0.90, 0.96, r) * smoothstep(1.0, 0.975, r) * (0.94 + 0.16 * lockEase);
        float subOuter = smoothstep(0.020, 0.0, abs(r - 0.85)) * (0.55 + 0.25 * lockEase);
        float ticks = smoothstep(0.52, 0.82, sin(ang * 16.0 + Time * 3.0))
                * smoothstep(0.76, 0.86, r) * smoothstep(0.94, 0.88, r);

        // 内八角法阵在临爆期向心微缩并加速旋转，制造明确的“吸气蓄压”视觉张力
        float octScale = mix(0.56, 0.44, lockEase);
        float octR = octScale / max(0.76, cos(mod(ang - Time * 1.6 - lockEase * 1.5, 0.785398) - 0.392699));
        float innerOct = smoothstep(0.032, 0.0, abs(r - octR * 0.88));
        float crossSpokes = pow(max(0.0, abs(cos((ang + Time * 0.85) * 4.0))), 22.0)
                * smoothstep(0.88, 0.20, r) * smoothstep(0.12, 0.22, r) * (0.42 + 0.20 * lockEase);

        // 阶段 1：随 chargeU 从圆心扩满整个判定区的充能底波 + 锐利亮前沿
        float fillWave = smoothstep(waveR + 0.03, waveR - 0.05, r) * (0.24 + 0.26 * chargeU);
        float waveEdge = smoothstep(0.044, 0.0, abs(r - waveR)) * (1.0 - lockEase * 0.55) * 0.92;
        float waveTrail = smoothstep(waveR - 0.26, waveR, r) * smoothstep(waveR + 0.025, waveR - 0.01, r)
                * (0.26 + 0.18 * chargeU) * (1.0 - lockEase * 0.50);

        // 阶段 2（临爆 0.72..1.0）：高能蓄压收束环从外环向内紧缩至 0.68，与爆后二次外扩形成满弓→爆发反差
        float lockRingR = mix(0.95, 0.68, lockEase);
        float lockRing = smoothstep(0.042, 0.0, abs(r - lockRingR)) * smoothstep(0.0, 0.18, lockU) * 0.95;

        // 严格对齐季沧癸 & Mode 7 的预乘压暗玻璃管线：低 alpha 区域自然压暗地面，高 alpha 亮边锐利不炸白
        float a = clamp(0.16 + fillWave + waveTrail + outerRing + subOuter + waveEdge
                + ticks * 0.68 + innerOct * 0.66 + crossSpokes + lockRing, 0.0, 0.96);
        vec3 c = baseCol + vec3(1.0, 0.97, 0.90) * (outerRing * 0.34 + waveEdge * 0.44 + lockRing * 0.48 + innerOct * 0.18);
        c = mix(c, gold, clamp(ticks * 0.32 + lockRing * 0.25, 0.0, 0.45));
        c = clamp(c, vec3(0.0), vec3(1.38));

        a *= vColor.a * smoothstep(0.0, 0.10, Progress + 0.06);
        if (a < 0.015) discard;
        fragColor = vec4(c * a, a);
        return;
    }

    if (Mode > 4.5) {
        // ---- Mode 5: 三维 Z 字瞬步竖直空间折跃裂隙 ----
        // 梭形宽度随生命周期先撑开后如拉链收合
        float openEnv = sin(clamp(Progress, 0.0, 1.0) * 3.1415926);
        float maxW = max(0.04, 0.34 * openEnv);
        float yProfile = max(0.0, 1.0 - p.y * p.y);
        float slitW = maxW * pow(yProfile, 0.65);
        float dx = abs(p.x);
        if (dx > slitW + 0.16 || abs(p.y) > 0.98) discard;

        float voidCore = smoothstep(slitW, slitW * 0.25, dx);
        float rimGlow = smoothstep(0.095, 0.012, abs(dx - slitW)) * yProfile;
        float scan = 0.72 + 0.28 * sin(p.y * 28.0 - Time * 22.0);
        float outerHalo = smoothstep(slitW + 0.16, slitW, dx) * yProfile * 0.40;

        vec3 voidCol = vec3(0.04, 0.06, 0.22);
        col = voidCol * voidCore + mix(vColor.rgb, gold, 0.35 * (1.0 - yProfile)) * (rimGlow * 1.15 * scan + outerHalo);
        col = mix(col, white, clamp(rimGlow * 0.55, 0.0, 0.65));
        alpha = clamp((voidCore * 0.72 + rimGlow * 0.95 + outerHalo) * openEnv * vColor.a, 0.0, 0.92);
        col *= Intensity;
        if (alpha < 0.015) discard;
        fragColor = vec4(col * alpha, alpha);
        return;
    }

    if (r > 1.0) discard;
    float ang = atan(p.y, p.x);

    if (Mode > 3.5) {
        // ---- Mode 4: 机誓四向收缩几何锁敌准星框（直角括号 + 旋转细刻度环） ----
        float shrink = mix(0.86, 0.36, clamp(Progress, 0.0, 1.0));
        float lifeFade = Progress > 0.85 ? (1.0 - (Progress - 0.85) / 0.15) : 1.0;

        // 四个象限的直角瞄准括号
        vec2 ap = abs(p);
        float boxDist = max(ap.x, ap.y);
        float onSquare = smoothstep(0.036, 0.008, abs(boxDist - shrink));
        float cornerOnly = smoothstep(shrink * 0.38, shrink * 0.56, min(ap.x, ap.y));
        float brackets = onSquare * cornerOnly;

        // 旋转细刻度圆环 + 十字准丝
        float ticks = smoothstep(0.2, 0.8, sin((ang + Time * 2.4) * 16.0));
        float fineRing = ring(r, shrink * 0.78, 0.022) * (0.45 + 0.55 * ticks);
        float crossHair = (smoothstep(0.022, 0.005, ap.x) * smoothstep(shrink * 0.95, shrink * 0.45, ap.y)
                         + smoothstep(0.022, 0.005, ap.y) * smoothstep(shrink * 0.95, shrink * 0.45, ap.x)) * 0.55;
        float centerDot = smoothstep(0.075, 0.02, r) * (0.65 + 0.35 * sin(Time * 24.0));

        float lockFlash = smoothstep(0.75, 1.0, Progress);
        vec3 baseC = mix(vColor.rgb, vec3(1.0, 0.16, 0.28), lockFlash * 0.65);
        col = mix(baseC, white, clamp(brackets * 0.45 + centerDot * 0.60, 0.0, 0.72));
        col = mix(col, gold, fineRing * 0.40);
        alpha = clamp((brackets * 0.94 + fineRing * 0.72 + crossHair * 0.58 + centerDot * 0.85) * lifeFade, 0.0, 0.92);
    } else if (Mode < 0.5) {
        // ---- Mode 0: 平滑连续机誓齿轮 × 秘仪八角法阵 ----
        float gearAng = ang + Time * 0.70;
        float teeth = smoothstep(0.25, 0.75, 0.5 + 0.5 * sin(gearAng * 12.0));
        float outerRing = ring(r, 0.86 + teeth * 0.042, 0.034);
        float thinOuter = ring(r, 0.77, 0.018);

        float octAng = ang - Time * 0.95;
        float octR = 0.60 / max(0.76, cos(mod(octAng, 0.785398) - 0.392699));
        float octLine = ring(r, octR * 0.90, 0.026);

        float innerPulse = 0.55 + 0.45 * sin((ang + Time * 2.0) * 8.0);
        float innerRing = ring(r, 0.40, 0.022) * innerPulse;
        float coreRing = ring(r, 0.20, 0.020);
        float coreGlow = exp(-r * 8.0) * 0.24;

        float goldMask = clamp(outerRing + thinOuter * 0.75, 0.0, 1.0);
        float cyanMask = clamp(octLine + innerRing * 0.85 + coreRing + coreGlow, 0.0, 1.0);
        float fieldFill = smoothstep(0.84, 0.16, r) * 0.08;

        col = gold * goldMask * 0.90 + cyan * (cyanMask * 0.90 + fieldFill)
                + white * (outerRing * octLine * 0.38 + coreGlow * 0.28);
        alpha = clamp(goldMask * 0.78 + cyanMask * 0.76 + fieldFill, 0.0, 0.86);
    } else if (Mode < 1.5) {
        // ---- Mode 1: 坠星纯地面冲击波 / 破防坍缩震荡波 ----
        float front = clamp(Progress, 0.08, 0.96);
        float lifeFade = Progress > 0.76 ? (1.0 - (Progress - 0.76) / 0.24) : 1.0;

        float waveCore = ring(r, front, 0.040);
        float trailBand = smoothstep(front - 0.22, front, r) * smoothstep(front + 0.025, front - 0.01, r);
        float ripple = (0.5 + 0.5 * sin((front - r) * 34.0 - Time * 14.0)) * trailBand;
        float innerEcho = ring(r, front * 0.72, 0.022) * 0.75;

        col = mix(vColor.rgb, white, clamp(waveCore * 0.58 + ripple * 0.18, 0.0, 0.74));
        col = mix(col, gold, clamp(innerEcho * 0.78, 0.0, 0.82));
        alpha = clamp((waveCore * 0.90 + trailBand * 0.40 + ripple * 0.24 + innerEcho * 0.54) * lifeFade, 0.0, 0.88);
    } else if (Mode < 2.5) {
        // ---- Mode 2: 爆发 / 炮口加速环 / 折点菱环 ----
        float lifeFade = Progress > 0.72 ? (1.0 - (Progress - 0.72) / 0.28) : 1.0;
        float a1 = Time * 3.8;
        float a2 = ang - Time * 2.8;
        vec2 rp1 = mat2(cos(a1), -sin(a1), sin(a1), cos(a1)) * p;
        float diamond1 = abs(rp1.x) + abs(rp1.y);
        float dRing1 = smoothstep(0.065, 0.016, abs(diamond1 - (0.44 + Progress * 0.44)));

        float cRing = ring(r, 0.34 + Progress * 0.50, 0.034);
        float spokes = pow(abs(cos(a2 * 2.0)), 10.0) * smoothstep(0.92, 0.20, r) * smoothstep(0.14, 0.28, r);

        col = mix(vColor.rgb, white, clamp(dRing1 * 0.38 + spokes * 0.30, 0.0, 0.65));
        col = mix(col, gold, clamp(cRing * 0.45, 0.0, 0.55));
        alpha = clamp((dRing1 * 0.88 + cRing * 0.72 + spokes * 0.50) * lifeFade, 0.0, 0.88);
    } else {
        // ---- Mode 3: 平滑双环能量波 ----
        float lifeFade = Progress > 0.78 ? (1.0 - (Progress - 0.78) / 0.22) : 1.0;
        float r1 = ring(r, 0.78, 0.034);
        float r2 = ring(r, 0.46 + 0.16 * sin(Time * 3.0), 0.026);
        col = mix(vColor.rgb, white, clamp(r1 * 0.35, 0.0, 0.55));
        alpha = clamp((r1 * 0.78 + r2 * 0.52) * lifeFade, 0.0, 0.80);
    }

    col *= Intensity;
    alpha *= vColor.a;
    if (alpha < 0.015) discard;
    fragColor = vec4(col * alpha, alpha);
}

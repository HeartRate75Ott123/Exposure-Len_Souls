#version 150

// ============================================================================
//  文镜 - 3A 级全息菲涅尔能量体 & 程序化六角蜂巢弧面护盾着色器
//  Mode: 0 = Boss 分色阶梯骨骼残影（背面剔除防过曝 + 向上消融）
//        1 = 幽灵流光狼（深渊暗紫半透内核 + 幽紫/品紫灵能主色 + 淡薰衣草风芒菲涅尔 + 螺旋风丝旋凝/风散）
//        2 = 幽灵流光狼蓄力/扑咬高频风灵脉冲态
//        3 = 3D 弧面六角蜂巢护盾穹顶（正面高度通透 + 边缘 Hexagonal SDF 蜂巢 + 受击扩散涟漪）
//        4 = 护盾 0.45s 崩解碎裂态（Progress 0->1 蜂巢格向外溶解消散）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
in vec3 vViewNormal;
in vec3 vViewDir;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // Mode 0: 残影寿命; Mode 3: 受击脉冲强度(0..1); Mode 4: 破盾溶解进度(0..1)
uniform float Intensity;
uniform float Mode;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

// 解析六边形蜂巢 SDF：返回 (到六边形边界距离, 单元随机ID)
vec2 hexGrid(vec2 p) {
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(p, r) - h;
    vec2 b = mod(p - h, r) - h;
    vec2 gv = dot(a, a) < dot(b, b) ? a : b;
    vec2 id = p - gv;
    float edgeDist = 0.5 - max(abs(gv.x), dot(abs(gv), normalize(r)));
    return vec2(edgeDist, hash21(floor(id * 2.0 + 0.5)));
}

void main() {
    vec3 N = normalize(vViewNormal);
    vec3 V = normalize(vViewDir);
    float ndotv = abs(dot(N, V));

    // 真视角菲涅尔：中心极清透，边缘利落电青高光（严控亮度防惨白）
    float fresnel = pow(clamp(1.0 - ndotv, 0.0, 1.0), 2.5);
    float crispRim = smoothstep(0.42, 0.92, fresnel);

    if (Mode > 2.5) {
        // ---- Mode 3 (激活态) / Mode 4 (破盾崩解态): 3D 弧面六角蜂巢护盾穹顶 ----
        float h = clamp(vUV.y, 0.0, 1.0);
        float botFade = smoothstep(0.0, 0.16, h);
        float topFade = smoothstep(1.0, 0.86, h);
        float domeFade = botFade * topFade;

        // 六边形蜂巢晶格（U 环向 18 格，V 经向 7 格，随时间微流）
        vec2 hexUV = vec2(vUV.x * 18.0 + Time * 0.18, h * 7.5);
        vec2 hx = hexGrid(hexUV);
        float hexEdge = smoothstep(0.085, 0.015, hx.x);
        float hexCellId = hx.y;

        // 破盾溶解（Mode 4）：蜂巢格按随机阈值 + 高度波自下而上碎裂消散
        float shatterMask = 1.0;
        float shatterGlow = 0.0;
        if (Mode > 3.5) {
            float thresh = Progress * 1.25;
            float cellVal = hexCellId * 0.72 + h * 0.28;
            if (cellVal < thresh - 0.12) discard;
            shatterMask = smoothstep(thresh - 0.12, thresh + 0.08, cellVal);
            shatterGlow = smoothstep(0.14, 0.0, abs(cellVal - thresh)) * (1.0 - Progress * 0.5);
        }

        // 上升扫描能带 + 受击扩散涟漪（Progress 在 Mode 3 表示受击脉冲 0..1）
        float scanWave = exp(-pow(fract(h * 1.15 - Time * 0.42) - 0.5, 2.0) / 0.012);
        float hitPulse = Mode < 3.5 ? clamp(Progress, 0.0, 1.0) : 0.0;
        float hitRing = hitPulse > 0.01
                ? exp(-pow((h - (1.0 - hitPulse)) / 0.11, 2.0)) * hitPulse
                : 0.0;
        float hitCellFlash = hitPulse * smoothstep(0.45, 0.95, sin(hexCellId * 18.0 + Time * 24.0)) * 0.55;

        // 顶部透光星环冠与底部贴地收口线
        float topCrown = smoothstep(0.055, 0.012, abs(h - 0.85));
        float botRim   = smoothstep(0.050, 0.010, abs(h - 0.14));

        // 蜂巢显影权重：正面几乎透明不挡人物，掠射边缘/扫描带/受击涟漪处清晰浮现蜂巢
        float hexVis = clamp(fresnel * 1.15 + scanWave * 0.55 + hitRing * 0.95 + shatterGlow * 1.2, 0.0, 1.0);

        vec3 baseTint = vColor.rgb;
        vec3 deepCol  = baseTint * vec3(0.12, 0.36, 0.62);
        vec3 midCol   = mix(vec3(0.02, 0.78, 0.96), baseTint, 0.55);
        vec3 rimCol   = mix(vec3(0.55, 0.94, 1.00), vec3(1.00, 0.86, 0.32), hitRing * 0.55 + topCrown * 0.65);

        vec3 col = mix(deepCol, midCol, 0.28 + 0.52 * fresnel + 0.25 * scanWave);
        col = mix(col, rimCol, clamp(hexEdge * hexVis * 0.78 + crispRim * 0.55 + hitRing * 0.65 + shatterGlow * 0.85, 0.0, 0.92));
        col += vec3(0.95, 0.84, 0.36) * (topCrown * 0.45 + botRim * 0.25 + hitCellFlash * 0.35);
        col *= Intensity;

        float a = vColor.a * domeFade * shatterMask * (
            0.055
            + 0.42 * fresnel
            + 0.34 * hexEdge * hexVis
            + 0.16 * scanWave
            + 0.26 * (topCrown + botRim * 0.6)
            + 0.38 * hitRing
            + 0.45 * shatterGlow
        );
        a = clamp(a, 0.0, 0.64);
        if (a < 0.01) discard;
        fragColor = vec4(col, a);
        return;
    }

    // ---- Mode 0 (Boss 分色阶梯残影) / Mode 1 & 2 (幽灵流光狼全紫色系风灵菲涅尔能量体) ----
    float h = clamp(vUV.y, 0.0, 1.0);
    // Mode 0 保持原机械全息流纹；Mode 1/2 改用跨方块连续斜向风流脉络（vUV.x 为实体局部斜向坐标）
    float flow = Mode < 0.5
            ? (0.5 + 0.5 * sin(h * 22.0 + vUV.x * 6.0 - Time * 9.0))
            : (0.5 + 0.5 * sin(h * 16.0 + vUV.x * 5.8 - Time * (Mode > 1.5 ? 16.5 : 10.5))
               * (0.72 + 0.28 * cos(vUV.x * 9.2 - h * 6.0 + Time * 7.0)));
    float scanBar = smoothstep(0.70, 0.96, flow);

    // 脚底羽化 + 残影/幽灵狼出生风丝旋凝与消散风灵溶解
    float footFade = smoothstep(0.0, 0.18, h);
    float wipeFade = 1.0;
    float wipeEdge = 0.0;
    if (Mode < 0.5) {
        float wipeH = smoothstep(0.32, 1.0, Progress) * 1.16;
        wipeFade = smoothstep(wipeH - 0.12, wipeH + 0.16, h);
        wipeEdge = smoothstep(0.15, 0.0, abs(h - wipeH)) * smoothstep(0.28, 0.48, Progress) * (1.0 - Progress);
    } else {
        // 幽灵狼：双频螺旋风波扰动，彻底消除笔直水平机械扫描线，呈斜向缠绕紫白风丝消融感
        footFade = mix(0.34, 1.0, smoothstep(0.0, 0.30, h));
        float windWave = sin(vUV.x * 5.6 + h * 7.0 - Time * 10.5) * 0.078
                       + sin(vUV.x * 11.2 - h * 4.6 + Time * 14.2) * 0.034;
        if (Progress < -0.001) {
            float appear = clamp(1.0 + Progress, 0.0, 1.0);
            float waveAmp = sin(appear * 3.1415926);
            float appearH = mix(-0.16, 1.24, appear) + windWave * waveAmp;
            wipeFade = 1.0 - smoothstep(appearH - 0.11, appearH + 0.16, h);
            wipeEdge = (1.0 - smoothstep(0.0, 0.16, abs(h - appearH))) * smoothstep(0.0, 0.12, appear) * (1.0 - appear * 0.85);
        } else if (Progress > 0.001) {
            float diss = clamp(Progress, 0.0, 1.0);
            float waveAmp = sin(diss * 3.1415926);
            float wipeH = mix(-0.16, 1.22, diss) + windWave * waveAmp;
            wipeFade = smoothstep(wipeH - 0.12, wipeH + 0.16, h);
            wipeEdge = (1.0 - smoothstep(0.0, 0.17, abs(h - wipeH))) * smoothstep(0.0, 0.10, diss) * (1.0 - diss * 0.45);
        }
    }

    vec3 mainTint = vColor.rgb;
    vec3 deepCol;
    vec3 midCol;
    vec3 rimCol;
    if (Mode < 0.5) {
        // Mode 0 (Boss 分色残影)：保持原青蓝三段色阶不变
        deepCol = mix(vec3(0.03, 0.12, 0.36), mainTint * 0.38, 0.45);
        midCol  = mix(vec3(0.02, 0.72, 0.94), mainTint, 0.65);
        rimCol  = mix(midCol, vec3(0.72, 0.96, 1.00), 0.72);
    } else {
        // Mode 1 & 2 (幽灵流光狼全紫色系)：深渊暗紫 #240B42 -> 灵能主紫 #9B4DFF / 品紫 #D946EF -> 淡薰衣草风芒 #E6C8FF
        deepCol = mix(vec3(0.14, 0.04, 0.26), mainTint * 0.34, 0.38);
        midCol  = mix(vec3(0.61, 0.30, 1.00), mainTint, 0.78);
        rimCol  = mix(midCol, vec3(0.90, 0.78, 1.00), 0.76);
    }

    vec3 col = mix(deepCol, midCol, 0.25 + 0.52 * fresnel + 0.22 * scanBar);
    col = mix(col, rimCol, clamp(crispRim * 0.78 + wipeEdge * 0.68 + scanBar * 0.20, 0.0, 0.90));

    if (Mode > 1.5) {
        // 幽灵狼蓄力/扑咬态：高频紫白风灵脉动（零青色、零金色）
        float pulse = 0.5 + 0.5 * sin(Time * 24.0);
        col = mix(col, vec3(0.94, 0.76, 1.00), 0.16 + 0.26 * pulse * fresnel);
    }

    col *= Intensity;

    float baseAlpha = vColor.a * footFade * wipeFade * (0.20 + 0.64 * fresnel + 0.16 * scanBar + 0.30 * wipeEdge);
    baseAlpha = clamp(baseAlpha, 0.0, 0.74);
    if (baseAlpha < 0.012) discard;

    fragColor = vec4(col, baseAlpha);
}

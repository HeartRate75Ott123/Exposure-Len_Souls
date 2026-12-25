#version 150

// ============================================================================
//  特化实体 HUD 面板底板着色器（方案 A：终末地 × 终焉莉莉 折角战术玻璃）
//  - 右上 + 左下 45° 抗锯齿切角
//  - 深炭靛蓝半透明磨砂底 + 极淡流光扫描纹 + 1px 冷银细框 + 左上/右下亮白 L 角标
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float HudTime;
uniform vec2 HudPanelSize;
uniform float HudChamfer;
uniform float HudAlpha;

// 计算右上 + 左下 45° 切角矩形的有符号距离（像素空间，<0 在内部）
float hudChamferSdf(vec2 p, vec2 sz, float c) {
    float dBox = max(max(-p.x, p.x - sz.x), max(-p.y, p.y - sz.y));
    // 右上切角: (sz.x - p.x) + p.y < c  =>  p.x - p.y > sz.x - c
    float dTR = ((p.x - p.y) - (sz.x - c)) * 0.70710678;
    // 左下切角: p.x + (sz.y - p.y) < c  =>  p.y - p.x > sz.y - c
    float dBL = ((p.y - p.x) - (sz.y - c)) * 0.70710678;
    return max(dBox, max(dTR, dBL));
}

void main() {
    vec2 sz = max(HudPanelSize, vec2(4.0, 4.0));
    vec2 p = vUV * sz;
    float c = min(HudChamfer, min(sz.x, sz.y) * 0.35);

    float dist = hudChamferSdf(p, sz, c);
    float aa = 0.75;
    float inside = 1.0 - smoothstep(-aa, aa, dist);
    if (inside <= 0.001) discard;

    // 1. 深炭靛蓝磨砂底（顶部略亮、底部略沉，在纯白与纯黑场景均保证高对比度）
    float gradY = clamp(vUV.y, 0.0, 1.0);
    vec3 baseCol = mix(vec3(0.068, 0.082, 0.118), vec3(0.042, 0.050, 0.074), gradY);

    // 极细腻对角玻璃微光扫过（周期克制，不抢文字视线）
    float diagPos = fract(HudTime * 0.11) * 2.8 - 0.9;
    float diagCoord = vUV.x * 0.85 + vUV.y * 0.35;
    float dDiag = (diagCoord - diagPos) / 0.16;
    float sheen = exp(-(dDiag * dDiag)) * 0.075;
    baseCol += vec3(0.68, 0.82, 1.00) * sheen;

    // 顶部极细柔和玻璃高光线（终焉莉莉清透质感）
    float topGlow = exp(-max(0.0, p.y - 1.2) * 0.45) * 0.12;
    baseCol += vec3(0.76, 0.86, 0.98) * topGlow;

    // 2. 1px 抗锯齿银白细框
    float borderMask = smoothstep(-1.55, -0.85, dist) * inside;
    vec3 borderCol = mix(vec3(0.66, 0.74, 0.86), vec3(0.88, 0.93, 0.99), 1.0 - gradY * 0.55);

    // 3. 左上与右下亮白 L 型战术定位角标（终末地/方舟骨架）
    float armLen = clamp(min(sz.x, sz.y) * 0.24, 5.0, 10.0);
    float tlArm = ((p.x < armLen && p.y < 1.7) || (p.y < armLen && p.x < 1.7)) ? 1.0 : 0.0;
    float brArm = ((p.x > sz.x - armLen && p.y > sz.y - 1.5) || (p.y > sz.y - armLen && p.x > sz.x - 1.5)) ? 1.0 : 0.0;
    float cornerTick = max(tlArm, brArm * 0.85) * inside;

    vec3 outCol = mix(baseCol, borderCol, borderMask * 0.78);
    outCol = mix(outCol, vec3(0.95, 0.98, 1.00), cornerTick * 0.92);

    float baseAlpha = 0.80;
    float outAlpha = mix(baseAlpha, 0.96, max(borderMask * 0.75, cornerTick)) * inside * HudAlpha * vColor.a;
    fragColor = vec4(outCol, outAlpha);
}

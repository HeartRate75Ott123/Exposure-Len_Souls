#version 150

// ============================================================================
//  季沧癸 - 几何地面预警判定区 / 魔法阵着色器
//  vUV ∈ [0,1]^2（圆/环以 0.5,0.5 为圆心；长条红毯以 x=横向, y=纵向推进）
//  ShapeMode: 0 = 圆形法阵, 1 = 长条危险红毯, 2 = 环形预警
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 倒计时进度（1 = 立刻引爆！）
uniform float ShapeMode;
uniform float InnerRatio; // 环形模式下的内圈安全半径比

void main() {
    vec3 baseCol = vColor.rgb;
    float flash = smoothstep(0.80, 1.0, Progress) * (0.5 + 0.5 * sin(Time * 42.0));
    vec3 col = mix(baseCol, vec3(1.0, 0.96, 0.88), flash * 0.65);

    float alpha = 0.0;

    if (ShapeMode < 0.5) {
        // ---- 0: 圆形收缩/扩张填充魔法阵 ----
        vec2 p = vUV * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;
        float ang = atan(p.y, p.x);

        // 锋利外边界亮环 + 旋转几何符文刻度
        float outerRing = smoothstep(0.90, 0.96, r) * smoothstep(1.0, 0.975, r);
        float ticks = smoothstep(0.55, 0.80, sin(ang * 12.0 + Time * 2.8)) * smoothstep(0.78, 0.88, r) * smoothstep(0.95, 0.89, r);
        float innerHex = smoothstep(0.035, 0.0, abs(r - 0.52 - 0.05 * cos(ang * 6.0 - Time * 2.2)));

        // 随 Progress 从圆心扩散填满整个判定区的能量波
        float fillWave = smoothstep(Progress + 0.03, Progress - 0.04, r) * (0.28 + 0.30 * Progress);
        float waveEdge = smoothstep(0.045, 0.0, abs(r - Progress)) * 0.95;

        alpha = clamp(0.16 + fillWave + outerRing * 0.95 + waveEdge + ticks * 0.65 + innerHex * 0.45, 0.0, 1.0);
        col += vec3(1.0) * (outerRing * 0.35 + waveEdge * 0.55);
    } else if (ShapeMode < 1.5) {
        // ---- 1: 长条形冲锋/重劈红毯（带前进箭头条纹 + 发光双侧导轨） ----
        float sideDist = abs(vUV.x - 0.5) * 2.0; // 0 center -> 1 side edge
        float rail = smoothstep(0.82, 0.95, sideDist);
        float endCap = smoothstep(0.94, 0.99, vUV.y) + smoothstep(0.06, 0.01, vUV.y);

        // 沿前进方向滚动的 V 型危险箭头条纹
        float chevronCoord = fract((vUV.y * 5.0 - sideDist * 0.45) - Time * 2.4);
        float chevron = smoothstep(0.0, 0.14, chevronCoord) * smoothstep(0.32, 0.18, chevronCoord) * (1.0 - rail);

        // 从起点向终点推进的充能填充
        float fill = smoothstep(Progress + 0.04, Progress - 0.03, vUV.y) * (0.26 + 0.32 * Progress);
        float frontLine = smoothstep(0.04, 0.0, abs(vUV.y - Progress)) * 0.9;

        alpha = clamp(0.16 + fill + rail * 0.92 + endCap * 0.7 + chevron * 0.42 + frontLine, 0.0, 1.0);
        col += vec3(1.0) * (rail * 0.3 + frontLine * 0.5);
    } else {
        // ---- 2: 环形判定区（内圈安全，外环危险） ----
        vec2 p = vUV * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0 || r < InnerRatio) discard;
        float ang = atan(p.y, p.x);

        float outerBorder = smoothstep(0.92, 0.975, r);
        float innerBorder = smoothstep(InnerRatio + 0.06, InnerRatio + 0.01, r);
        float bandPos = (r - InnerRatio) / max(0.01, 1.0 - InnerRatio);
        float fillWave = smoothstep(Progress + 0.04, Progress - 0.04, bandPos) * (0.28 + 0.30 * Progress);
        float runePulse = (0.5 + 0.5 * sin(ang * 16.0 - Time * 3.5)) * 0.25;

        alpha = clamp(0.18 + fillWave + outerBorder * 0.95 + innerBorder * 0.95 + runePulse, 0.0, 1.0);
        col += vec3(1.0) * ((outerBorder + innerBorder) * 0.35);
    }

    alpha *= vColor.a * smoothstep(0.0, 0.12, Progress + 0.08);
    fragColor = vec4(col * alpha, alpha);
}

#version 150

// 时间定格冷却取景框叠加层（方案 A：冷银霜角 + 准星 12 刻度环 + 发光剩余弧线与游走亮尖）
uniform vec2  TsScreenSize;
uniform float TsTime;
uniform float TsAlpha;
uniform float TsProgress; // 剩余冷却比例 [0..1]

in vec2 tsUv;
out vec4 fragColor;

const float TS_PI = 3.14159265;
const float TS_TAU = 6.28318530;

void main() {
    float aspect = TsScreenSize.x / max(TsScreenSize.y, 1.0);
    vec2 p = (tsUv - 0.5) * vec2(aspect, 1.0);
    float dist = length(p);

    // 1. 柔和冷银霜角暗晕（中心完全清透，仅四角轻霜提示冷却态）
    vec2 eq = (tsUv - 0.5) / vec2(0.58, 0.62);
    float vig = smoothstep(0.58, 1.38, length(eq));
    float frostBreath = 0.88 + 0.12 * sin(TsTime * 2.2);
    float frostA = vig * 0.34 * frostBreath;
    vec3 frostCol = mix(vec3(0.42, 0.68, 0.90), vec3(0.80, 0.92, 1.00), vig * 0.65);

    // 2. 准星 12 刻度细圈
    float ringR = 0.145;
    float ringD = (dist - ringR) / 0.0022;
    float baseRing = exp(-ringD * ringD) * 0.28;

    float angRaw = atan(p.x, p.y); // 从 12 点钟方向顺时针 [0..TAU]
    float ang = mod(angRaw + TS_TAU, TS_TAU);
    float sector = fract((ang / TS_TAU) * 12.0 + 0.5) - 0.5;
    float tickAng = abs(sector) * (TS_TAU / 12.0) * ringR;
    float tickLine = 1.0 - smoothstep(0.0014, 0.0032, tickAng);
    float majorTick = step(0.92, cos(ang * 3.0)) + step(0.99, abs(sin(ang * 3.0)));
    float tickIn = ringR - (majorTick > 0.5 ? 0.015 : 0.009);
    float tickOut = ringR + (majorTick > 0.5 ? 0.015 : 0.009);
    float tickBand = smoothstep(tickIn - 0.002, tickIn + 0.002, dist)
                   * (1.0 - smoothstep(tickOut - 0.002, tickOut + 0.002, dist));
    float ticks = tickLine * tickBand * (majorTick > 0.5 ? 0.62 : 0.36);

    // 3. 发光剩余冷却弧线 + 游走尖端亮珠
    float prog = clamp(TsProgress, 0.0, 1.0);
    float normAng = ang / TS_TAU;
    // 软化弧尾与弧头；prog == 0 时完全归零避免 12 点钟残留亮点
    float arcMask = (1.0 - smoothstep(prog - 0.012, prog + 0.006, normAng)) * smoothstep(0.01, 0.04, prog);
    float arcGlowD = (dist - ringR) / 0.0042;
    float arcGlow = exp(-arcGlowD * arcGlowD) * arcMask * 0.92;
    float arcHaloD = (dist - ringR) / 0.013;
    float arcHalo = exp(-arcHaloD * arcHaloD) * arcMask * 0.24;

    float tipAng = prog * TS_TAU;
    vec2 tipPos = vec2(sin(tipAng), cos(tipAng)) * ringR;
    float tipDist = length(p - tipPos);
    float tipD1 = tipDist / 0.008;
    float tipD2 = tipDist / 0.022;
    float tipDot = (exp(-tipD1 * tipD1) * 1.15 + exp(-tipD2 * tipD2) * 0.38)
                 * smoothstep(0.01, 0.04, prog);

    float uiAmt = baseRing + ticks + arcGlow + arcHalo + tipDot;
    vec3 uiCol = mix(vec3(0.68, 0.87, 1.00), vec3(0.95, 0.99, 1.00), clamp(arcGlow + tipDot, 0.0, 1.0));

    vec3 outRgb = mix(frostCol, uiCol, clamp(uiAmt * 1.25, 0.0, 1.0));
    float outA = clamp(max(frostA, uiAmt * 0.88), 0.0, 1.0) * TsAlpha;
    if (outA < 0.005) discard;

    fragColor = vec4(outRgb, outA);
}

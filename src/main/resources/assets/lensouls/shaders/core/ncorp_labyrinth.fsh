#version 150

// ============================================================================
//  镜像迷宫（N公司暗房血腥走廊 & 猩红荧光灯大厅）程序化 PBR 风格着色器
//  vMeta.x = 材质ID:
//    0 = 湿润暗红血泊反光地面
//    1 = 工业混凝土暗红钢墙（带竖向接缝/剥落污渍）
//    2 = 天花板暗钢顶棚
//    3 = 高饱和猩红条形荧光灯管（带呼吸与轻微故障频闪）
//    4 = 工业档案架 / 立柱剪影
//    5 = 出口信标门光幕
//  vMeta.y = 局部坐标编码 / 辅助明度
//  vLocalPos = 相对相机的世界空间偏移（加上 LabPlayerPos 可得伪世界坐标）
// ============================================================================

in vec2 vMeta;
in vec4 vCol;
in vec3 vNorm;
in vec3 vLocalPos;

uniform float LabTime;
uniform float LabPhase;     // 0=常暗压抑, 1=战斗猩红脉动
uniform vec3  LabPlayerPos; // 相对走廊原点偏移的玩家/相机世界基准 (x - originX, y - floor, z)

out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm2(vec2 p) {
    float val = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        val += vnoise2(p) * amp;
        p = p * 2.03 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return val;
}

void main() {
    float matId = vMeta.x;
    vec3 worldP = vLocalPos + LabPlayerPos;
    float dist = length(vLocalPos);
    // 猩红荧光灯距离雾（复刻参考图远景深红黑化层次）
    float fogFactor = clamp(exp(-dist * 0.022), 0.0, 1.0);
    vec3 fogCol = mix(vec3(0.09, 0.008, 0.015), vec3(0.16, 0.012, 0.022), LabPhase * 0.65);

    // 荧光灯周期性轻微神经质频闪
    float flick = 0.92 + 0.08 * sin(LabTime * 7.5 + worldP.z * 0.3);
    float glitchFlick = step(0.985, hash21(vec2(floor(LabTime * 16.0), floor(worldP.z * 0.12))));
    flick *= mix(1.0, 0.42, glitchFlick);

    vec3 outCol = vCol.rgb;
    float alpha = vCol.a;

    if (matId < 0.5) {
        // ── 0: 湿润暗红血泊反光地面 ──
        float puddle = fbm2(worldP.xz * 0.18 + vec2(0.0, 3.7));
        float streak = fbm2(vec2(worldP.x * 0.9, worldP.z * 0.14));
        float wet = smoothstep(0.38, 0.72, puddle);
        // 地面反射猩红条形灯管的带状倒影
        float tubeZ = abs(fract(worldP.z / 12.0 + 0.5) - 0.5) * 12.0;
        float tubeReflect = exp(-tubeZ * tubeZ * 0.16) * (0.65 + 0.35 * sin(worldP.x * 0.5 + LabTime * 1.4));
        // 大厅中心血泊暗纹
        float hallDist = length(vec2(worldP.x, worldP.z - 144.0));
        float hallRing = exp(-abs(hallDist - 12.0) * 0.55) * 0.25 + exp(-hallDist * 0.05) * 0.35;
        // 走廊血迹拖拽
        float dragBlood = smoothstep(0.50, 0.85, fbm2(vec2(worldP.x * 0.65, worldP.z * 0.11))) * (1.0 - smoothstep(110.0, 130.0, worldP.z));

        vec3 baseDark = vec3(0.045, 0.012, 0.016);
        vec3 deepCrimson = vec3(0.28, 0.018, 0.032);
        vec3 brightRed = vec3(0.68, 0.055, 0.095);

        outCol = mix(baseDark, deepCrimson, clamp(wet * 0.8 + streak * 0.25 + dragBlood * 0.6, 0.0, 1.0));
        outCol += brightRed * tubeReflect * (0.30 + wet * 0.55) * flick;
        outCol += deepCrimson * hallRing * (0.75 + 0.25 * sin(LabTime * 2.2) * LabPhase);

        // 细微地板接缝（混凝土板）
        float gridX = smoothstep(0.95, 1.0, abs(fract(worldP.x * 0.25) - 0.5) * 2.0);
        float gridZ = smoothstep(0.95, 1.0, abs(fract(worldP.z * 0.25) - 0.5) * 2.0);
        outCol *= 1.0 - max(gridX, gridZ) * 0.38;
        outCol = mix(fogCol, outCol, fogFactor);
    } else if (matId < 1.5) {
        // ── 1: 工业混凝土暗红钢墙 ──
        float grime = fbm2(vec2(worldP.z * 0.24 + worldP.x * 0.24, worldP.y * 0.45));
        float drip = smoothstep(0.58, 0.90, vnoise2(vec2((worldP.z + worldP.x) * 1.1, worldP.y * 0.12)));
        float seam = smoothstep(0.94, 1.0, abs(fract((worldP.z + worldP.x) * 0.16) - 0.5) * 2.0);
        float hBand = smoothstep(0.96, 1.0, abs(fract(worldP.y * 0.35) - 0.5) * 2.0);
        // 来自顶部猩红灯管的漫射红晕
        float topWash = smoothstep(0.5, 8.5, worldP.y);
        float lDist = abs(fract(worldP.z / 12.0 + 0.5) - 0.5) * 12.0;
        float lampX = exp(-(lDist * lDist) * 0.12);

        vec3 concrete = vec3(0.065, 0.030, 0.036) * (0.7 + 0.6 * grime);
        concrete = mix(concrete, vec3(0.18, 0.015, 0.025), drip * 0.55);
        concrete += vec3(0.45, 0.04, 0.075) * topWash * (0.28 + 0.55 * lampX) * flick;
        concrete *= 1.0 - max(seam, hBand) * 0.45;
        outCol = mix(fogCol, concrete, fogFactor);
    } else if (matId < 2.5) {
        // ── 2: 天花板暗钢顶棚 ──
        float rib = smoothstep(0.86, 1.0, abs(fract(worldP.z * 0.25) - 0.5) * 2.0);
        float lDist = abs(fract(worldP.z / 12.0 + 0.5) - 0.5) * 12.0;
        float lampWash = exp(-(lDist * lDist) * 0.15);
        vec3 ceilCol = vec3(0.032, 0.012, 0.018);
        ceilCol += vec3(0.32, 0.028, 0.052) * lampWash * flick;
        ceilCol *= 1.0 - rib * 0.45;
        outCol = mix(fogCol, ceilCol, fogFactor);
    } else if (matId < 3.5) {
        // ── 3: 高饱和猩红条形荧光灯管 ──
        float core = vMeta.y;
        vec3 hotRed = mix(vec3(0.95, 0.10, 0.18), vec3(1.0, 0.55, 0.58), clamp(core, 0.0, 1.0));
        outCol = hotRed * (0.88 + 0.25 * flick);
        alpha = clamp(vCol.a * (0.82 + 0.18 * flick), 0.0, 1.0);
    } else if (matId < 4.5) {
        // ── 4: 档案架 / 工业立柱剪影 ──
        float shelf = smoothstep(0.82, 0.96, abs(fract(worldP.y * 1.1) - 0.5) * 2.0);
        float edgeGlow = smoothstep(0.2, 1.0, vMeta.y);
        vec3 rack = mix(vec3(0.022, 0.010, 0.014), vec3(0.07, 0.022, 0.028), shelf);
        rack += vec3(0.34, 0.03, 0.055) * edgeGlow * flick * 0.45;
        outCol = mix(fogCol, rack, fogFactor);
    } else {
        // ── 5: 出口信标门光幕 ──
        float pulse = 0.72 + 0.28 * sin(LabTime * 4.2 + worldP.y * 2.6);
        float scan = 0.5 + 0.5 * sin(worldP.y * 18.0 - LabTime * 6.0);
        outCol = mix(vec3(0.75, 0.12, 0.20), vec3(1.0, 0.78, 0.80), scan * 0.45) * pulse;
        alpha = vCol.a * (0.65 + 0.35 * pulse);
    }

    fragColor = vec4(max(outCol, 0.0), alpha);
}

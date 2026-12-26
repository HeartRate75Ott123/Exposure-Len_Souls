#version 150

// ============================================================================
//  镜像迷宫（N公司暗房血腥走廊 & 猩红荧光灯大厅）程序化 PBR 风格着色器
//  vMeta.x = 材质ID:
//    0 = 湿润暗红血泊反光地面（精准对齐走廊灯管与圆厅 6 盏吊灯的倒影 + 抗锯齿地缝）
//    1 = 工业混凝土暗红钢墙（平墙 X/Z 投影 + 圆墙真圆柱弧长展开 + 抗锯齿板缝与警戒线）
//    2 = 天花板暗钢顶棚（抗锯齿工字肋条 + 精准灯具洗光）
//    3 = 高饱和猩红条形荧光灯管（柔和电流呼吸，无整屏区块频闪）
//    4 = 工业档案架（vMeta.y > 0.70，竖向分格+层板+档案暗槽）/ 钢构立柱与横梁（三平面拉丝钢板）
//    5 = 出口信标门 / 战斗猩红封锁闸幕（对称人字警戒纹 + 边缘柔和羽化）
//    6 = 柔边体积猩红光锥 / 灯管柔光晕（Additive，掠角与边界自动归零）
//    7 = 深红虚空底幕
//  vMeta.y = 材质子标记 / 局部辅助权重
//  vLocalPos = 相对相机的世界空间偏移（加上 LabPlayerPos 可得走廊坐标系世界位置）
// ============================================================================

in vec2 vMeta;
in vec4 vCol;
in vec3 vNorm;
in vec3 vLocalPos;

uniform float LabTime;
uniform float LabPhase;     // 0=常暗压抑, 1=战斗猩红脉动
uniform vec3  LabPlayerPos; // 相对走廊原点偏移的相机基准 (x - originX, y - floor, z)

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

// 屏幕空间抗锯齿网格线（基于 fwidth 自动在远景平滑衰减，彻底消除摩尔纹闪烁）
float aaGridLine(float coord, float lineWidth) {
    float fw = max(fwidth(coord), 0.0005);
    float distToEdge = abs(fract(coord + 0.5) - 0.5);
    float halfW = lineWidth * 0.5;
    float coverage = 1.0 - smoothstep(halfW - fw * 0.75, halfW + fw * 0.75, distToEdge);
    float fade = 1.0 - smoothstep(0.30, 0.85, fw);
    return coverage * fade;
}

// 2D 点到线段距离平方
float segDistSq2D(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
    vec2 d = pa - ba * h;
    return dot(d, d);
}

// 大厅顶部 6 盏真实吊灯在 XZ 平面投影的精准光强分布（与 LabyrinthArt.HALL_TUBES_REL 一致）
float hallTubeLight(vec2 xz, float falloff) {
    vec2 p = xz - vec2(0.0, 144.0);
    float d0 = segDistSq2D(p, vec2(-16.5, -12.0), vec2(-6.5, -14.0));
    float d1 = segDistSq2D(p, vec2(  6.0, -12.0), vec2(16.5, -10.0));
    float d2 = segDistSq2D(p, vec2(-18.5,   6.0), vec2(-8.0,   6.0));
    float d3 = segDistSq2D(p, vec2(  7.5,   9.0), vec2(18.5,   8.0));
    float d4 = segDistSq2D(p, vec2( -7.0,  16.5), vec2( 7.0,  16.5));
    float d5 = segDistSq2D(p, vec2( -5.2,  -1.5), vec2( 5.2,  -1.5));

    float sum = exp(-d0 * falloff)
              + exp(-d1 * falloff)
              + exp(-d2 * falloff)
              + exp(-d3 * falloff)
              + exp(-d4 * falloff)
              + exp(-d5 * falloff);
    return clamp(sum, 0.0, 1.25);
}

void main() {
    float matId = vMeta.x;
    vec3 worldP = vLocalPos + LabPlayerPos;
    float dist = length(vLocalPos);
    vec3 viewDir = normalize(-vLocalPos + vec3(1e-6));
    vec3 N = normalize(vNorm + vec3(0.0, 1e-6, 0.0));
    float ndotv = abs(dot(N, viewDir));
    float fresnelBase = max(0.0, 1.0 - clamp(ndotv, 0.0, 1.0));
    float fresnel = fresnelBase * fresnelBase * fresnelBase;

    // 猩红荧光灯距离雾
    float fogFactor = clamp(exp(-dist * 0.019), 0.0, 1.0);
    vec3 fogCol = mix(vec3(0.085, 0.008, 0.015), vec3(0.165, 0.014, 0.024), LabPhase * 0.68);

    // 柔和的全局荧光灯微呼吸（彻底移除 8.3 格硬切块闪，杜绝墙地大面积闪烁）
    float lampPulse = 0.96 + 0.04 * sin(LabTime * 3.6);
    float hallBlend = smoothstep(108.0, 119.0, worldP.z);

    vec3 outCol = vCol.rgb;
    float alpha = vCol.a;

    if (matId < 0.5) {
        // ── 0: 湿润暗红血泊反光地面（精准对齐灯管倒影 + 抗锯齿地缝） ──
        float puddle = fbm2(worldP.xz * 0.17 + vec2(0.0, 3.7));
        float streak = fbm2(vec2(worldP.x * 0.85, worldP.z * 0.13));
        float wet = smoothstep(0.36, 0.70, puddle);

        float hallDist = length(vec2(worldP.x, worldP.z - 144.0));
        float hallZone = 1.0 - smoothstep(10.0, 33.0, hallDist);
        float ripple = (sin(hallDist * 2.2 - LabTime * 2.4) * 0.5 + 0.5) * hallZone;

        // 走廊灯管在 z = 6, 18, 30... 正下方形成带状倒影（不再偏移 6 格！）
        float corLampZ = abs(fract(worldP.z / 12.0) - 0.5) * 12.0;
        float corSpanX = exp(-max(abs(worldP.x) - 2.6, 0.0) * 0.55);
        float corReflect = exp(-corLampZ * corLampZ * 0.16) * corSpanX * (0.82 + 0.18 * sin(worldP.x * 0.45 + LabTime * 1.1));

        // 圆厅内精准使用 6 盏吊灯投影形成地面血泊倒影
        float hallReflect = hallTubeLight(worldP.xz, 0.045);
        float tubeReflect = mix(corReflect, hallReflect, hallBlend);

        // 大厅中心同心血泊与暗房刻度环
        float hallRing = exp(-abs(hallDist - 12.0) * 0.60) * 0.28
                       + exp(-abs(hallDist - 22.5) * 0.55) * 0.18
                       + exp(-hallDist * 0.055) * 0.36;
        float dragBlood = smoothstep(0.48, 0.84, fbm2(vec2(worldP.x * 0.62, worldP.z * 0.11)))
                        * (1.0 - smoothstep(108.0, 122.0, worldP.z));

        vec3 baseDark = vec3(0.038, 0.010, 0.014);
        vec3 deepCrimson = vec3(0.28, 0.016, 0.032);
        vec3 brightRed = vec3(0.76, 0.062, 0.105);

        outCol = mix(baseDark, deepCrimson, clamp(wet * 0.82 + streak * 0.22 + dragBlood * 0.56, 0.0, 1.0));
        outCol += brightRed * tubeReflect * (0.28 + wet * 0.60) * lampPulse;
        outCol += brightRed * fresnel * (0.16 + wet * 0.52) * (0.78 + 0.22 * ripple) * lampPulse;
        outCol += deepCrimson * hallRing * (0.78 + 0.26 * sin(LabTime * 2.4) * LabPhase);

        // 抗锯齿工业混凝土地板接缝
        float gridX = aaGridLine(worldP.x * 0.25, 0.045);
        float gridZ = aaGridLine(worldP.z * 0.25, 0.045);
        outCol *= 1.0 - max(gridX, gridZ) * 0.40;
        outCol = mix(fogCol, outCol, fogFactor);
    } else if (matId < 1.5) {
        // ── 1: 工业混凝土暗红钢墙（圆墙真圆柱弧长展开 + 抗锯齿板缝与警戒线） ──
        float wallU;
        if (vMeta.y > 0.5) {
            // 圆厅弧墙：分支切口在正南门洞（无墙），整圈 100% 连续零撕裂零拉伸
            wallU = atan(worldP.x, worldP.z - 144.0) * 30.8;
        } else {
            wallU = abs(N.x) > 0.5 ? worldP.z : worldP.x;
        }

        float grime = fbm2(vec2(wallU * 0.24, worldP.y * 0.42));
        float drip = smoothstep(0.56, 0.88, vnoise2(vec2(wallU * 1.15, worldP.y * 0.12)));
        float seam = aaGridLine(wallU * 0.18, 0.055);
        float hBand = aaGridLine(worldP.y * 0.34, 0.040);

        // 暗房 1.15 格高度的细猩红警戒虚线（抗锯齿过渡，不再硬切闪烁）
        float warnLine = exp(-abs(worldP.y - 1.15) * 15.0);
        float dashFw = max(fwidth(wallU * 0.32), 0.01);
        float dashFrac = fract(wallU * 0.32);
        float warnDash = smoothstep(0.28 - dashFw, 0.28 + dashFw, dashFrac)
                       * (1.0 - smoothstep(0.96 - dashFw, 0.96 + dashFw, dashFrac));
        warnDash = mix(warnDash, 0.68, smoothstep(0.25, 0.70, dashFw));

        float topWash = smoothstep(0.6, 8.8, worldP.y);
        // 走廊按 z = 6, 18, 30... 对齐灯管；圆厅按 6 盏吊灯位置洗光
        float corLampZ = abs(fract(worldP.z / 12.0) - 0.5) * 12.0;
        float corWash = exp(-(corLampZ * corLampZ) * 0.12);
        float hallWash = 0.35 + 0.65 * hallTubeLight(worldP.xz, 0.012);
        float lampWash = mix(corWash, hallWash, hallBlend);

        vec3 concrete = vec3(0.062, 0.026, 0.033) * (0.68 + 0.60 * grime);
        concrete = mix(concrete, vec3(0.19, 0.014, 0.024), drip * 0.50);
        concrete += vec3(0.45, 0.036, 0.070) * topWash * (0.24 + 0.56 * lampWash) * lampPulse;
        concrete += vec3(0.74, 0.06, 0.11) * warnLine * warnDash * (0.35 + 0.45 * LabPhase) * lampPulse;
        concrete *= 1.0 - max(seam, hBand) * 0.44;
        outCol = mix(fogCol, concrete, fogFactor);
    } else if (matId < 2.5) {
        // ── 2: 天花板暗钢顶棚 ──
        float ribX = aaGridLine(worldP.x * 0.25, 0.09);
        float ribZ = aaGridLine(worldP.z * 0.25, 0.09);
        float corLampZ = abs(fract(worldP.z / 12.0) - 0.5) * 12.0;
        float corWash = exp(-(corLampZ * corLampZ) * 0.15);
        float hallWash = hallTubeLight(worldP.xz, 0.030);
        float lampWash = mix(corWash, hallWash, hallBlend);

        vec3 ceilCol = vec3(0.028, 0.010, 0.016);
        ceilCol += vec3(0.32, 0.026, 0.050) * lampWash * lampPulse;
        ceilCol *= 1.0 - max(ribX, ribZ) * 0.40;
        outCol = mix(fogCol, ceilCol, fogFactor);
    } else if (matId < 3.5) {
        // ── 3: 高饱和猩红条形荧光灯管（仅灯管自身带轻微电流呼吸） ──
        float tubeId = floor(worldP.z * 0.08 + worldP.x * 0.05);
        float gentleHum = 0.92 + 0.08 * sin(LabTime * 6.0 + tubeId * 2.1)
                        + 0.04 * sin(LabTime * 19.0 + tubeId * 5.7);
        float core = clamp(vMeta.y, 0.0, 1.0);
        vec3 hotRed = mix(vec3(0.95, 0.08, 0.16), vec3(1.0, 0.58, 0.62), core);
        outCol = hotRed * (0.94 + 0.18 * gentleHum);
        alpha = 1.0;
    } else if (matId < 4.5) {
        // ── 4: 档案架正面（vMeta.y > 0.70）vs 工业钢构立柱/横梁/侧顶板 ──
        vec2 horizTan = normalize(vec2(-N.z, N.x) + vec2(1e-5, 0.0));
        float faceU = dot(worldP.xz, horizTan);
        if (vMeta.y > 0.70) {
            // 档案架正面：精确切向 1:1 比例的水平层板 + 竖向柜格隔板 + 暗色档案插槽
            float shelfBar = aaGridLine(worldP.y * 1.15, 0.14);
            float bayBar = aaGridLine(faceU * 0.85, 0.10);
            float frameMask = max(shelfBar, bayBar);

            float folderCell = hash21(vec2(floor(faceU * 3.4), floor(worldP.y * 1.15)));
            float slotShade = 0.55 + 0.45 * folderCell;
            vec3 recessedSlot = vec3(0.018, 0.007, 0.010) * slotShade;
            vec3 steelFrame = vec3(0.072, 0.022, 0.030);

            vec3 rackCol = mix(recessedSlot, steelFrame, frameMask);
            float topRim = smoothstep(2.0, 5.8, worldP.y);
            rackCol += vec3(0.28, 0.024, 0.046) * (0.14 + 0.24 * topRim + fresnel * 0.28) * lampPulse;
            outCol = mix(fogCol, rackCol, fogFactor);
        } else {
            // 工业钢构（立柱/横梁/桁架/门框/柜顶）：三平面+切向坐标，旋转立柱与水平面均无拉伸
            vec2 triUV = abs(N.y) > 0.5
                    ? worldP.xz
                    : vec2(faceU, worldP.y);
            float brush = fbm2(triUV * vec2(0.85, 0.35));
            float panelJoint = max(aaGridLine(triUV.x * 0.50, 0.05), aaGridLine(triUV.y * 0.50, 0.05));
            float dirShade = 0.76 + 0.24 * clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
            float tone = clamp(vMeta.y, 0.2, 0.65);

            vec3 steel = mix(vec3(0.024, 0.010, 0.014), vec3(0.068, 0.020, 0.028), tone * 0.9 + brush * 0.35);
            steel *= dirShade * (1.0 - panelJoint * 0.28);
            steel += vec3(0.30, 0.026, 0.050) * (fresnel * 0.34 + 0.08 * smoothstep(2.0, 9.0, worldP.y)) * lampPulse;
            outCol = mix(fogCol, steel, fogFactor);
        }
    } else if (matId < 5.5) {
        // ── 5: 出口信标门 / 战斗猩红封锁闸幕（对称人字警戒纹 + 边缘柔和羽化） ──
        float pulse = 0.76 + 0.24 * sin(LabTime * 4.2 + worldP.y * 2.4);
        float scan = 0.5 + 0.5 * sin(worldP.y * 14.0 - LabTime * 5.8);
        float chevron = aaGridLine((abs(worldP.x) * 0.45 + worldP.y * 0.42) - LabTime * 0.32, 0.26);

        // 水平与竖向边缘柔和衰减（出口门宽度 2.2 / 封锁门宽度 4.81，用 vMeta.y 区分）
        float gateHalfW = vMeta.y > 0.95 ? 2.2 : 4.81;
        float gateTopY = vMeta.y > 0.95 ? 5.0 : 7.70;
        float edgeX = 1.0 - smoothstep(gateHalfW * 0.72, gateHalfW, abs(worldP.x));
        float edgeY = smoothstep(0.0, 0.35, worldP.y) * (1.0 - smoothstep(gateTopY - 0.55, gateTopY, worldP.y));
        float borderGlow = smoothstep(gateHalfW * 0.78, gateHalfW * 0.92, abs(worldP.x))
                         * (1.0 - smoothstep(gateHalfW * 0.94, gateHalfW, abs(worldP.x))) * 0.35;

        vec3 gateBase = mix(vec3(0.72, 0.06, 0.14), vec3(1.0, 0.42, 0.48), scan * 0.36 + chevron * 0.34 + borderGlow);
        outCol = gateBase * (0.85 + 0.30 * vMeta.y) * pulse;
        alpha = vCol.a * (0.58 + 0.32 * pulse) * clamp(edgeX * edgeY + borderGlow * edgeY, 0.0, 1.0);
    } else if (matId < 6.5) {
        // ── 6: 柔边体积猩红光锥 / 灯管柔光晕（Additive，掠角与边界自动归零） ──
        float edgeMask = clamp(vMeta.y, 0.0, 1.0);
        float angleSoft = smoothstep(0.08, 0.55, ndotv);
        float hFade = clamp(smoothstep(0.35, 7.6, worldP.y), 0.0, 1.0);
        float mote = fbm2(vec2(worldP.x * 0.85 + worldP.z * 0.45, worldP.y * 0.72 - LabTime * 0.32));
        float haze = 0.52 + 0.48 * mote;
        outCol = vec3(0.96, 0.09, 0.19) * (0.72 + 0.36 * edgeMask) * haze * lampPulse;
        alpha = vCol.a * edgeMask * angleSoft * hFade * fogFactor * (0.72 + 0.28 * LabPhase);
    } else {
        // ── 7: 深红虚空底幕（仅填充未渲染天空像素） ──
        vec3 dir = normalize(vLocalPos + vec3(0.0, 1e-6, 0.0));
        float grad = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        float cloud = fbm2(dir.xz * 3.2 + vec2(LabTime * 0.03, -LabTime * 0.02));
        vec3 abyss = mix(vec3(0.052, 0.004, 0.009), vec3(0.14, 0.012, 0.022), grad * 0.7 + cloud * 0.3);
        outCol = abyss * (0.85 + 0.25 * LabPhase);
        alpha = 1.0;
    }

    fragColor = vec4(max(outCol, 0.0), alpha);
}

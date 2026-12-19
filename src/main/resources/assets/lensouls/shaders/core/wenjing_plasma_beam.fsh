#version 150

// ============================================================================
//  文镜 - 3A 级反死白高能等离子激光 / 斩舰炮 / 轨道炮 / 符文柱 / 3D 离子喷焰着色器
//  vUV.x = 沿轴向 (0 起点/喷口 -> 1 末端), vUV.y = 垂直宽度 (0 -> 1, 中心 0.5)
//  Mode: 0 = 青蓝轨道炮 / 矩阵斩舰炮 / 狙击激光（暗靛外鞘 -> 饱和电青 -> 极细亮核）
//        1 = 猩红青蓝背身处决弹 / 狙击锁敌红丝
//        2 = 秘仪符文能量柱（淬金外缘 -> 电青柱身 -> 细白核）
//        3 = 背包/尾翼单段 3D 锥形离子喷焰（Mach Diamonds 马赫环 + 头宽尾尖收束）
//        4 = 真实贴面熔融焦痕带（炭黑焦边压暗地表 + 电青白热 -> 炽金 -> 暗烬退火裂槽，配合 defaultBlendFunc）
//        5 = 背包双推进器几何收尖柔性平流尾焰（外缘与尾端零硬边羽化，防滤色叠加出碎块）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 生命周期衰减（Mode 3 表示加力燃烧强度 0..1）
uniform float Intensity;
uniform float Mode;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p *= 2.04;
        a *= 0.5;
    }
    return v;
}

void main() {
    float u = vUV.x;
    float radial = abs(vUV.y - 0.5) * 2.0;

    if (Mode > 4.5) {
        // ---- Mode 5: 几何收尖柔性平流离子尾焰（边缘/尾端严格归零羽化，彻底消除叠层方块与硬切边） ----
        float afterburner = clamp(Progress, 0.0, 1.0);
        float flicker = 0.94 + 0.06 * sin(Time * 44.0 + u * 16.0);
        float r = radial / flicker;

        // 外缘严格归零包络，不依赖 r>1.0 硬裁切，多层滤色重叠也不出方块碎块
        float edgeEnv = smoothstep(1.0, 0.48, r);
        if (edgeEnv <= 0.001) discard;

        float turb = fbm(vec2(u * 7.5 - Time * 24.0, vUV.y * 3.6));
        // 马赫环集中在高压喷口前中段，后段平滑过渡为流动等离子尾流
        float machZone = smoothstep(0.03, 0.12, u) * smoothstep(0.68, 0.18, u);
        float machWave = pow(max(0.0, sin(u * 20.0 - Time * 18.0)), 5.0) * machZone;
        float machDiamond = machWave * exp(-(r * r) / (0.34 * 0.34));

        float innerCore = exp(-(r * r) / (0.24 * 0.24)) * smoothstep(0.92, 0.08, u);
        float midFlame = smoothstep(0.92, 0.16, r + (turb - 0.5) * 0.16) * edgeEnv;
        float nozzleHot = exp(-u * 6.0) * smoothstep(0.90, 0.14, r) * edgeEnv;

        float headFade = smoothstep(0.0, 0.045, u);
        float tailFade = smoothstep(1.0, 0.48, u);
        float tipFade = headFade * tailFade * tailFade;

        vec3 outerCol = mix(vec3(0.04, 0.16, 0.65), vec3(0.88, 0.45, 0.06), afterburner * 0.45);
        vec3 mainCol  = mix(vec3(0.00, 0.80, 0.98), vec3(1.00, 0.82, 0.22), afterburner * 0.35);
        vec3 coreCol  = vec3(0.76, 0.98, 1.00);

        vec3 col = mix(outerCol, mainCol, clamp(midFlame * 0.88 + turb * 0.16, 0.0, 1.0));
        col = mix(col, coreCol, clamp(innerCore * 0.72 + machDiamond * 0.82 + nozzleHot * 0.52, 0.0, 0.88));
        col = clamp(col * Intensity, vec3(0.0), vec3(1.08));

        float a = clamp((innerCore * 0.80 + midFlame * 0.56 + machDiamond * 0.46) * edgeEnv * tipFade * vColor.a, 0.0, 0.88);
        if (a < 0.008) discard;
        fragColor = vec4(clamp(col * a, vec3(0.0), vec3(0.96)), a);
        return;
    }

    if (Mode > 3.5) {
        // ---- Mode 4: 真实贴面炭黑熔融焦痕带（vUV.x = 世界弧长锁死地形，vColor.r = 冷却进度，vColor.g = 端头羽化） ----
        float age = clamp(vColor.r, 0.0, 1.0);
        float tipMask = clamp(vColor.g, 0.0, 1.0);

        float nEdge = fbm(vec2(u * 2.3, vUV.y * 3.6));
        float nCrack = fbm(vec2(u * 5.8 + 4.1, vUV.y * 7.2));
        float warpedR = radial + (nEdge - 0.5) * 0.28;
        if (warpedR > 1.0) discard;

        // 1) 炭黑烧蚀焦边：全程压暗地表，末段平滑消散
        float charFade = smoothstep(1.0, 0.64, age) * tipMask;
        float charBody = smoothstep(0.98, 0.34, warpedR);
        float innerTrough = smoothstep(0.56, 0.14, warpedR);

        // 2) 高热熔融裂芯：0..0.18 电青白热 -> 0.18..0.52 炽金琥珀 -> 0.52..0.82 暗红余烬裂纹 -> 熄灭
        float coolWave = smoothstep(0.84, 0.10, age + (nCrack - 0.5) * 0.26);
        float moltenCore = exp(-pow(warpedR / mix(0.15, 0.32, coolWave), 2.0)) * coolWave;
        float crackGlow = smoothstep(0.46, 0.72, nCrack) * innerTrough * coolWave;
        float pulse = 0.88 + 0.12 * sin(Time * 7.0 + u * 4.5);

        vec3 charCol = vec3(0.03, 0.035, 0.05);
        vec3 cyanHot = vec3(0.32, 0.96, 1.00);
        vec3 amberHot = vec3(1.00, 0.62, 0.12);
        vec3 emberCol = vec3(0.66, 0.12, 0.04);

        vec3 heatCol = mix(emberCol, amberHot, smoothstep(0.18, 0.58, coolWave));
        heatCol = mix(heatCol, cyanHot, smoothstep(0.68, 0.96, coolWave));

        float heatAmt = clamp((moltenCore * 1.12 + crackGlow * 0.52) * pulse, 0.0, 1.0);
        vec3 col = mix(charCol, clamp(heatCol * Intensity, vec3(0.0), vec3(1.15)), heatAmt);

        float alpha = clamp((charBody * 0.80 + heatAmt * 0.42) * charFade * vColor.a, 0.0, 0.92);
        if (alpha < 0.015) discard;
        fragColor = vec4(col, alpha);
        return;
    }

    if (Mode > 2.5) {
        // ---- Mode 3: 背包双推进器 3D 锥形离子喷焰（含马赫环 Mach Diamonds） ----
        float afterburner = clamp(Progress, 0.0, 1.0);
        // 喷口宽 -> 尾部锐利收束成焰锥，带高频高速喷流抖动
        float flicker = 0.92 + 0.08 * sin(Time * 48.0 + u * 18.0);
        float coneWidth = pow(clamp(1.0 - u, 0.0, 1.0), 0.72) * flicker;
        float r = radial / max(0.04, coneWidth);
        if (r > 1.0) discard;

        float turb = fbm(vec2(u * 8.0 - Time * 26.0, vUV.y * 4.0));
        // 马赫环（沿轴 3~4 枚周期亮菱结，喷气/离子发动机标志性 3A 细节）
        float machWave = pow(max(0.0, sin(u * 22.0 - Time * 18.0)), 6.0) * smoothstep(0.88, 0.08, u);
        float machDiamond = machWave * exp(-pow(r / 0.38, 2.0));

        float innerCore = exp(-(r * r) / (0.24 * 0.24)) * smoothstep(0.95, 0.12, u);
        float edgeEnv = smoothstep(1.0, 0.66, r);
        float midFlame = smoothstep(0.96, 0.18, r + (turb - 0.5) * 0.20) * edgeEnv;
        float nozzleHot = exp(-u * 5.5) * smoothstep(0.95, 0.15, r) * edgeEnv;
        float tipFade = smoothstep(1.0, 0.75, u) * smoothstep(0.0, 0.05, u);

        vec3 outerCol = mix(vec3(0.04, 0.16, 0.65), vec3(0.88, 0.45, 0.06), afterburner * 0.45);
        vec3 mainCol  = mix(vec3(0.00, 0.80, 0.98), vec3(1.00, 0.82, 0.22), afterburner * 0.35);
        vec3 coreCol  = vec3(0.76, 0.98, 1.00);

        vec3 col = mix(outerCol, mainCol, clamp(midFlame * 0.88 + turb * 0.18, 0.0, 1.0));
        col = mix(col, coreCol, clamp(innerCore * 0.72 + machDiamond * 0.85 + nozzleHot * 0.55, 0.0, 0.90));
        col *= Intensity;

        float a = clamp((innerCore * 0.82 + midFlame * 0.58 + machDiamond * 0.50) * edgeEnv * tipFade * vColor.a, 0.0, 0.92);
        if (a < 0.015) discard;
        fragColor = vec4(clamp(col * a, vec3(0.0), vec3(0.96)), a);
        return;
    }

    // ---- Mode 0 / 1 / 2: 反死白 Hue-Shifted 高能等离子光柱 ----
    float lifeEnv = Progress > 0.76 ? clamp((1.0 - Progress) / 0.24, 0.0, 1.0) : 1.0;
    float widthScale = mix(0.24, 1.0, lifeEnv);
    float r = radial / max(0.05, widthScale);
    if (r > 1.0) discard;

    float speed = Mode > 1.5 ? 6.0 : 10.5;
    float plasma = fbm(vec2(u * 6.5 - Time * speed, vUV.y * 4.5 + sin(u * 8.0 - Time * 6.5) * 0.32));
    // 沿轴螺旋等离子能量纹与推进波节
    float helixArc = pow(0.5 + 0.5 * sin(u * 26.0 - Time * 24.0 + vUV.y * 6.283), 4.0);
    float pulseWave = pow(0.5 + 0.5 * sin(u * 18.0 - Time * 22.0), 3.0);

    // 更柔和的两端羽化与高斯外鞘，消除激光/供能线首尾突兀硬切
    float core = exp(-pow(r / 0.15, 2.0));
    float midSheath = smoothstep(0.92, 0.22, r + (plasma - 0.5) * 0.18);
    float outerEdge = exp(-pow(r / 0.62, 2.0)) * (0.42 + 0.28 * plasma) * smoothstep(1.0, 0.72, r);

    float endFade = smoothstep(0.0, 0.10, u) * smoothstep(1.0, 0.86, u);

    vec3 rimCol;
    vec3 mainCol;
    vec3 coreCol = vec3(0.80, 0.98, 1.00);
    if (Mode < 0.5) {
        // 机誓轨道炮 / 矩阵斩舰炮：深靛蓝外鞘 -> 高饱和电青 -> 细锐冰青亮芯
        rimCol = vec3(0.04, 0.14, 0.58);
        mainCol = mix(vec3(0.00, 0.80, 0.98), vColor.rgb, 0.35);
    } else if (Mode < 1.5) {
        // 背身处决弹 / 猩红锁敌丝：深绯红边 -> 猩红电青双色波 -> 粉白细芯
        rimCol = vec3(0.68, 0.04, 0.16);
        mainCol = mix(vec3(0.96, 0.14, 0.30), vec3(0.04, 0.86, 1.00), 0.22 + 0.32 * pulseWave);
        coreCol = vec3(1.00, 0.88, 0.90);
    } else {
        // 秘仪符文能量柱 / 熔融切痕：深琥珀淬金边 -> 饱满电青主体 -> 暖白细核
        rimCol = vec3(0.82, 0.50, 0.06);
        mainCol = mix(vec3(0.00, 0.82, 0.98), vec3(0.98, 0.80, 0.20), 0.25 * helixArc);
        coreCol = vec3(0.96, 0.96, 0.82);
    }

    vec3 col = mix(rimCol, mainCol, clamp(midSheath * 0.88 + 0.22 * plasma, 0.0, 1.0));
    col = mix(col, coreCol, clamp(core * 0.82 + helixArc * 0.20 * midSheath, 0.0, 0.88));
    col *= (0.86 + 0.22 * core + 0.14 * pulseWave) * Intensity;

    float alpha = clamp((core * 0.88 + midSheath * 0.60 + outerEdge * 0.36) * endFade * lifeEnv * vColor.a, 0.0, 0.92);
    if (alpha < 0.015) discard;

    // 预乘输出配合滤色混合 (GL_ONE, GL_ONE_MINUS_SRC_COLOR)，多层交叉永不死白！
    fragColor = vec4(col * alpha, alpha);
}

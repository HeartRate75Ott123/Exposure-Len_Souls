#version 150

// ============================================================================
//  文镜 - 3A 级高能等离子激光 / 矩阵斩舰炮 / 轨道炮 / 符文柱着色器
//  vUV.x = 沿光束轴向 (0 炮口 -> 1 末端), vUV.y = 垂直光束宽度 (0 -> 1, 中心 0.5)
//  Mode: 0 = 青蓝轨道炮/斩舰炮, 1 = 猩红青蓝背身处决弹, 2 = 符文爆破冲天光柱
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 生命周期衰减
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
    float radial = abs(vUV.y - 0.5) * 2.0; // 0 center -> 1 outer edge

    // 阶梯收尾衰减（最后 22% 迅速收束坍缩）
    float lifeEnv = Progress > 0.78 ? clamp((1.0 - Progress) / 0.22, 0.0, 1.0) : 1.0;
    float widthScale = mix(0.28, 1.0, lifeEnv);
    float r = radial / max(0.05, widthScale);
    if (r > 1.0) discard;

    // 高速流动等离子丝纹 + 阶梯体素量化外鞘
    float speed = Mode > 1.5 ? 6.5 : 11.0;
    float plasma = fbm(vec2(u * 6.5 - Time * speed, vUV.y * 5.0 + sin(u * 8.0 - Time * 7.0) * 0.35));
    float voxelStep = hash21(floor(vec2(u * 22.0 - Time * speed * 1.4, vUV.y * 8.0)));

    // 沿轴高速推进的能量冲击波节
    float pulseWave = pow(0.5 + 0.5 * sin(u * 24.0 - Time * 28.0), 4.0);

    // 极亮白芯 + 中层电光鞘 + 锐利边缘光晕
    float core = exp(-pow(r / 0.26, 2.0));
    float midSheath = smoothstep(0.95, 0.22, r + (plasma - 0.5) * 0.22);
    float outerHalo = smoothstep(1.0, 0.55, r) * (0.45 + 0.35 * plasma + 0.20 * voxelStep);

    // 端点柔和防硬切
    float endFade = smoothstep(0.0, 0.03, u) * smoothstep(1.0, 0.92, u);

    vec3 mainCol;
    vec3 rimCol;
    vec3 coreCol = vec3(0.96, 1.0, 1.0);
    if (Mode < 0.5) {
        // 机誓轨道炮 / 矩阵斩舰炮：深电光蓝边 -> 极亮主青 -> 纯白内核
        rimCol = vec3(0.02, 0.42, 0.95);
        mainCol = mix(vec3(0.0, 0.94, 1.0), vColor.rgb, 0.35);
    } else if (Mode < 1.5) {
        // 背身蓄力处决弹：危险猩红边 -> 电青明红双色波 -> 炽白内核
        rimCol = vec3(1.0, 0.12, 0.26);
        mainCol = mix(vec3(1.0, 0.22, 0.36), vec3(0.0, 0.94, 1.0), 0.35 + 0.35 * pulseWave);
        coreCol = vec3(1.0, 0.95, 0.95);
    } else {
        // 秘仪符文能量柱：明金符文边 -> 高饱和青蓝柱身 -> 纯白核
        rimCol = vec3(1.0, 0.83, 0.15);
        mainCol = vec3(0.0, 0.94, 1.0);
    }

    vec3 col = mix(rimCol, mainCol, clamp(midSheath + 0.25 * plasma, 0.0, 1.0));
    col = mix(col, coreCol, clamp(core * 1.15 + pulseWave * 0.28 * midSheath, 0.0, 1.0));
    col *= (1.15 + 0.65 * core + 0.30 * pulseWave) * Intensity;

    float alpha = clamp((core * 0.98 + midSheath * 0.68 + outerHalo * 0.42) * endFade * lifeEnv * vColor.a, 0.0, 1.0);
    if (alpha < 0.015) discard;

    fragColor = vec4(col * alpha, alpha);
}

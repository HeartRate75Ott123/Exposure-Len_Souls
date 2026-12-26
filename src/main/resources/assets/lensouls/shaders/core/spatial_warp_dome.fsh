#version 150

// 空间扭曲：暖金色极通透 3D 折射穹顶（内部极清澈、边缘金琥珀 Fresnel 辉光 + 淡淡经纬接缝 + 两道金隙折光）
uniform float SwTime;
uniform float SwAlpha;
uniform float SwOpen;
uniform float SwInside;

in vec2 swUv;
in vec3 swLocalPos;
in vec3 swNormal;

out vec4 fragColor;

void main() {
    // 使用球心到顶点的视线近似 Fresnel（Position 在世界/相机相对坐标系下传入球心相对向量时最准）
    vec3 n = normalize(swNormal);
    vec3 viewDir = normalize(-swLocalPos);
    float ndv = abs(dot(n, viewDir));
    float fresnel = pow(max(0.0, 1.0 - ndv), 2.85);
    float rimSharp = pow(max(0.0, 1.0 - ndv), 6.2);

    // 柔和缓慢流动的暖金空间接缝（低对比，绝不恢复旧铁丝网）
    float latD = abs(fract(swUv.y * 6.0) - 0.5) / 0.018;
    float lonD = abs(fract(swUv.x * 10.0) - 0.5) / 0.016;
    float latLine = exp(-latD * latD);
    float lonLine = exp(-lonD * lonD);
    float seams = max(latLine, lonLine) * (0.14 + 0.28 * fresnel);

    // 展开瞬间扫过的空间折叠涟漪
    float openD = (swUv.y - SwOpen) / 0.085;
    float openWave = exp(-openD * openD) * (1.0 - smoothstep(0.85, 1.0, SwOpen));

    // 两道克制的金色空间折光流带（带外完全归零，保持穹顶内部极通透）
    float glint1 = pow(max(0.0, 1.0 - abs(sin(swUv.x * 6.28318 * 1.0 + swUv.y * 2.4 - SwTime * 0.45))), 14.0);
    float glint2 = pow(max(0.0, 1.0 - abs(sin(swUv.x * 6.28318 * 2.0 - swUv.y * 3.1 + SwTime * 0.32))), 18.0);
    float glints = (glint1 * 0.42 + glint2 * 0.28) * (0.25 + 0.75 * fresnel);

    float breath = 0.88 + 0.12 * sin(SwTime * 1.8 + swUv.y * 5.0);
    float insideScale = mix(1.0, 0.72, SwInside);

    vec3 deepAmber = vec3(0.95, 0.62, 0.10);
    vec3 warmGold = vec3(1.00, 0.82, 0.34);
    vec3 hotCore = vec3(1.00, 0.96, 0.78);

    float amt = (fresnel * 0.56 + rimSharp * 0.78 + seams * 0.22 + glints * 0.30 + openWave * 0.55) * breath * insideScale;
    vec3 rgb = mix(deepAmber, warmGold, fresnel * 0.65 + glints * 0.35);
    rgb = mix(rgb, hotCore, clamp(rimSharp * 0.82 + openWave * 0.45, 0.0, 1.0));

    float outA = clamp(amt * SwAlpha, 0.0, 0.92);
    if (outA < 0.008) discard;

    fragColor = vec4(rgb * outA * 1.18, outA);
}

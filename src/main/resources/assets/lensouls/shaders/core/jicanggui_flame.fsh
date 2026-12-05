#version 150

// ============================================================================
//  季沧癸 - 体积翻涌火焰喷射 / 灼烧火涡着色器（赤炎焚面专用）
//  vUV.x = 沿圆周 / 螺旋方向 (0..1，可重复平铺)
//  vUV.y = 沿喷射轴 / 火焰上升方向 (0 = 掌心喷口, 1 = 末端火舌消散)
//  vColor.rgb = 色温调制 (白热芯 / 炽橙主焰 / 绯红热浪)
//  vColor.a   = 层透明度
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float Time;
uniform float Progress;
uniform float Intensity;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p = p * 2.07 + vec2(1.7, -2.3);
        a *= 0.5;
    }
    return v;
}

void main() {
    float u = vUV.x;
    float v = vUV.y;

    // 周期化圆周坐标，避免圆柱/锥体接缝出现明显竖线
    float ang = u * 6.2831853;
    vec2 cylCoord = vec2(cos(ang) * 1.35 + sin(ang) * 0.65, v * 3.4);

    // 高速沿轴喷涌 + 螺旋扭曲的领域扰动火焰噪声
    vec2 warp = vec2(
        fbm(cylCoord * 1.4 + vec2(Time * 2.4, -Time * 5.8)),
        fbm(cylCoord * 1.8 + vec2(-Time * 1.9, -Time * 7.2) + 4.1)
    );
    float flameN = fbm(cylCoord * 2.1 + warp * 1.25 + vec2(v * 2.0, -Time * 8.6));
    float fineN  = noise(vec2(u * 10.0 + warp.x * 2.5, v * 9.0 - Time * 13.5));

    // 柔和喷口淡入 + 锯齿状撕裂火舌末端侵蚀（彻底消除低面数几何硬边！）
    float baseIn = smoothstep(0.0, 0.14, v);
    float tipThreshold = mix(0.18, 0.86, pow(v, 1.15)) + Progress * 0.42;
    float body = smoothstep(tipThreshold - 0.18, tipThreshold + 0.14, flameN * 0.82 + fineN * 0.28);

    // 末端渐隐包络
    float tipFade = smoothstep(1.0, 0.72, v);
    float mask = baseIn * body * tipFade;
    if (mask < 0.015) discard;

    // 四段黑体色温：深绯红灼边 -> 烈焰橙红 -> 熔金黄 -> 炽白等离子核心
    float heat = clamp((1.0 - v * 0.78) * 0.68 + flameN * 0.42 + fineN * 0.18 - Progress * 0.35, 0.0, 1.0);
    vec3 colCrimson = vec3(0.55, 0.04, 0.01);
    vec3 colOrange  = vec3(1.00, 0.28, 0.02);
    vec3 colGold    = vec3(1.00, 0.74, 0.12);
    vec3 colWhite   = vec3(1.00, 0.99, 0.88);

    vec3 fireCol = mix(colCrimson, colOrange, smoothstep(0.08, 0.40, heat));
    fireCol = mix(fireCol, colGold, smoothstep(0.38, 0.70, heat));
    fireCol = mix(fireCol, colWhite, smoothstep(0.68, 0.94, heat));

    fireCol *= vColor.rgb * Intensity * (1.05 + 0.45 * fineN);
    float alpha = clamp(mask * vColor.a * (1.0 - Progress * 0.72), 0.0, 1.0);
    fragColor = vec4(fireCol * alpha, alpha);
}

#version 150

// 专职双频滚动风噪连续拖尾丝带（头锐尾羽化 + 深色压边防白天发灰 + 反死白预乘）
// vUV.x = 沿轨迹进度 (0 尾部 -> 1 头部), vUV.y = 宽度 (-1..1, 中心 0)
in vec2 vUV;
in vec4 vColor;
uniform float FlowTime;
out vec4 fragColor;

float cfHash21(vec2 p) {
    vec3 q = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float cfVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = cfHash21(i);
    float b = cfHash21(i + vec2(1.0, 0.0));
    float c = cfHash21(i + vec2(0.0, 1.0));
    float d = cfHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    float u = clamp(vUV.x, 0.0, 1.0);
    float v = vUV.y;
    float radial = abs(v);

    float flowA = cfVnoise(vec2(u * 8.5 - FlowTime * 11.0, v * 2.4 + 1.3));
    float flowB = cfVnoise(vec2(u * 17.5 - FlowTime * 16.5 + 3.7, v * 4.8));
    float streak = flowA * 0.64 + flowB * 0.36;

    // 尾部柔和收尖羽化，头部利落收束
    float wEnv = smoothstep(0.0, 0.24, u) * (1.0 - smoothstep(0.92, 1.0, u) * 0.45);
    float r = radial / max(0.10, wEnv);
    if (r > 1.12) discard;

    float warpR = r + (streak - 0.5) * 0.32;
    float outerRim = 1.0 - smoothstep(0.55, 1.08, warpR);
    float body = 1.0 - smoothstep(0.18, 0.86, warpR);
    float core = exp(-r * r * 11.0) * (0.75 + 0.25 * flowB);
    float headFlare = smoothstep(0.70, 0.98, u) * 0.28;
    float tailCut = smoothstep(0.0, 0.16 + flowA * 0.12, u);

    vec3 mainCol = vColor.rgb;
    vec3 darkEdge = mainCol * vec3(0.22, 0.16, 0.26);
    vec3 hiCol = mix(mainCol, vec3(0.96, 0.98, 1.00), 0.78);

    vec3 col = mix(darkEdge, mainCol, clamp(body * 0.92 + flowB * 0.18, 0.0, 1.0));
    col = mix(col, hiCol, clamp(core * 0.76 + headFlare * body, 0.0, 0.86));
    col *= (0.90 + 0.26 * streak);

    float rimW = outerRim * 0.65;
    float bodyW = clamp(body * 0.78 + core * 0.62, 0.0, 1.0);
    float alpha = clamp(max(rimW, bodyW) * tailCut * vColor.a, 0.0, 0.92);
    if (alpha < 0.012) discard;

    vec3 premul = darkEdge * (rimW * (1.0 - body) * tailCut * vColor.a)
                + col * (bodyW * tailCut * vColor.a);
    fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.12)), alpha);
}


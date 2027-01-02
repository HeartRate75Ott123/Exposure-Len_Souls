#version 150

// 虚与实 · 红/蓝增益第一人称屏幕边缘常驻叠层着色器（预乘 Alpha）
// vUV: (0,0) 左上 -> (1,1) 右下；屏幕中心 75% x 72% 严格保持 0.0 透明。

in vec2 vUV;
in vec4 vColor;

uniform float EdgeTime;
uniform float EdgeAspect;
uniform vec4 EdgeRed;   // x: strength, y: remaining(0..1), z: hitPulse(0..1), w: activatePulse(0..1)
uniform vec4 EdgeBlue;  // x: strength, y: remaining(0..1), z: drRippleProg(0..1), w: deployPulse(0..1)

out vec4 fragColor;

float edHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float edVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = edHash21(i);
    float b = edHash21(i + vec2(1.0, 0.0));
    float c = edHash21(i + vec2(0.0, 1.0));
    float d = edHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float edFbm2(vec2 p) {
    return edVnoise(p) * 0.65 + edVnoise(p * 2.09 + vec2(1.9, -2.7)) * 0.35;
}

float edHexDist(vec2 p) {
    p = abs(p);
    float c = dot(p, vec2(0.5, 0.8660254));
    return max(c, p.x);
}

float edHexEdge(vec2 uv, float scale) {
    vec2 p = uv * scale;
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(p, r) - h;
    vec2 b = mod(p - h, r) - h;
    vec2 gv = dot(a, a) < dot(b, b) ? a : b;
    return 0.5 - edHexDist(gv);
}

void main() {
    vec2 centered = (vUV - 0.5) * 2.0;

    // 中心 75% x 72% 安全区严格 0.0 透明；外侧用更柔和的曲线过渡，消除硬矩形内框感
    vec2 qBox = max(abs(centered) - vec2(0.75, 0.72), vec2(0.0));
    float edgeMetric = length(qBox / vec2(0.25, 0.28));
    float bandLin = smoothstep(0.0, 1.0, clamp(edgeMetric, 0.0, 1.0));
    float band = bandLin * bandLin * (0.45 + 0.55 * bandLin);
    if (bandLin < 0.004) discard;

    float outerRim = smoothstep(0.74, 1.0, max(abs(centered.x), abs(centered.y)));
    float rimLine = smoothstep(0.94, 0.996, max(abs(centered.x), abs(centered.y)));

    // 双增益共存分区：左上/双侧偏蓝晶护边，右下/外缘偏绯红锋芒
    float dual = clamp(min(EdgeRed.x, EdgeBlue.x) * 2.2, 0.0, 1.0);
    float diag = (vUV.x - 0.5) * 0.85 + (vUV.y - 0.45) * 0.95;

    vec3 outPremul = vec3(0.0);
    float aR = 0.0;
    float aB = 0.0;

    // ---- 红槽攻击增益：深绯红锋芒暗角 + 锐利流动丝纹（白昼天空下高饱和清晰可辨） ----
    if (EdgeRed.x > 0.004) {
        float lifeR = 0.54 + 0.46 * clamp(EdgeRed.y, 0.0, 1.0);
        float soloMaskR = smoothstep(0.05, 0.40, vUV.y) * 0.66 + 0.34;
        float zoneR = mix(soloMaskR, smoothstep(-0.18, 0.32, diag), dual * 0.84);

        vec2 silkCoord = vec2(centered.x * 2.6 + EdgeTime * 0.55, centered.y * 2.2 - EdgeTime * 1.15);
        float silk = edFbm2(silkCoord + vec2(0.0, edVnoise(silkCoord * 1.8) * 0.65));
        float streak = smoothstep(0.42, 0.82, edFbm2(vec2(centered.x * 5.2 - centered.y * 2.0, centered.y * 4.0 - EdgeTime * 2.4)));

        float pulseR = clamp(EdgeRed.z * 0.95 + EdgeRed.w * 0.75, 0.0, 1.35);
        float backWeightR = band * (0.42 + 0.30 * silk) + rimLine * 0.46;
        float glowWeightR = band * (0.28 + 0.40 * silk + 0.34 * streak) + rimLine * 0.56;

        vec3 darkRed = vec3(0.36, 0.015, 0.07);
        vec3 baseRed = vec3(0.90, 0.09, 0.22);
        vec3 hotRed = vec3(1.0, 0.56, 0.42);
        vec3 colR = mix(darkRed, baseRed, clamp(0.46 + silk * 0.48 + outerRim * 0.34, 0.0, 1.0));
        colR = mix(colR, hotRed, clamp(streak * 0.32 + rimLine * 0.36 + pulseR * 0.52, 0.0, 0.90));

        float strengthR = zoneR * EdgeRed.x * lifeR;
        float backAR = clamp(backWeightR * strengthR * 0.56, 0.0, 0.48);
        aR = clamp(max(backAR, glowWeightR * strengthR * (0.52 + 0.28 * pulseR)), 0.0, 0.58);
        outPremul += darkRed * backAR * (1.0 - clamp(glowWeightR * 0.58, 0.0, 0.58))
                   + colR * (aR * (0.86 + 0.28 * pulseR));
    }

    // ---- 蓝槽护盾减伤：冰蓝六角晶格力场边框 + 受击波纹（深海蓝衬底防白昼发虚） ----
    if (EdgeBlue.x > 0.004) {
        float lifeB = 0.56 + 0.44 * clamp(EdgeBlue.y, 0.0, 1.0);
        // 单蓝槽时底边中段略轻，避免抢快捷栏视觉
        float botEase = 1.0 - 0.30 * smoothstep(0.76, 1.0, vUV.y) * (1.0 - smoothstep(0.0, 0.42, abs(centered.x)));
        float zoneB = mix(botEase, smoothstep(-0.18, 0.32, -diag), dual * 0.84);

        float aspect = max(0.5, EdgeAspect);
        vec2 hexUv = vec2((vUV.x - 0.5) * aspect, vUV.y - 0.5);
        float hexD = edHexEdge(hexUv, 11.0);
        float hexLine = 1.0 - smoothstep(0.028, 0.095, hexD);
        float hexBack = 1.0 - smoothstep(0.06, 0.16, hexD);
        float shimmer = 0.62 + 0.38 * sin(centered.x * 3.8 - centered.y * 2.9 + EdgeTime * 2.4);

        // 受击减伤触发时边缘荡开冰蓝波纹（EdgeBlue.z: 0 -> 1）
        float ripple = 0.0;
        if (EdgeBlue.z > 0.01) {
            float rk = clamp(EdgeBlue.z, 0.0, 1.0);
            float wavePos = mix(1.05, 0.08, 1.0 - (1.0 - rk) * (1.0 - rk));
            float dWave = (bandLin - wavePos) / 0.18;
            ripple = exp(-(dWave * dWave)) * (1.0 - rk * 0.68) * smoothstep(0.0, 0.16, bandLin);
        }

        float deployB = clamp(EdgeBlue.w, 0.0, 1.0);
        float backWeightB = band * (0.30 + 0.40 * hexBack) + rimLine * 0.44;
        float glowWeightB = band * (0.18 + 0.62 * hexLine * shimmer) + rimLine * 0.56;

        vec3 darkNavy = vec3(0.015, 0.14, 0.32);
        vec3 deepBlue = vec3(0.04, 0.38, 0.72);
        vec3 iceBlue = vec3(0.18, 0.80, 1.0);
        vec3 hiBlue = vec3(0.88, 0.98, 1.0);
        vec3 colB = mix(deepBlue, iceBlue, clamp(0.42 + 0.52 * hexLine + 0.22 * outerRim, 0.0, 1.0));
        colB = mix(colB, hiBlue, clamp(rimLine * 0.46 + ripple * 0.68 + deployB * 0.35, 0.0, 0.90));

        float strengthB = zoneB * EdgeBlue.x * lifeB;
        float backAB = clamp(backWeightB * strengthB * 0.56, 0.0, 0.46);
        float maxCapB = ripple > 0.05 ? 0.62 : 0.58;
        aB = clamp(max(backAB, (glowWeightB + ripple * 0.60 * (0.45 + 0.55 * hexLine)) * strengthB * (0.50 + 0.28 * deployB)), 0.0, maxCapB);
        outPremul += darkNavy * backAB * (1.0 - clamp(glowWeightB * 0.58, 0.0, 0.58))
                   + colB * (aB * (0.86 + 0.26 * deployB + 0.30 * ripple));
    }

    float outAlpha = clamp(aR + aB * (1.0 - aR * 0.5), 0.0, 0.64);
    float finalAlpha = clamp(outAlpha * vColor.a, 0.0, 0.64);
    if (finalAlpha < 0.004) discard;
    fragColor = vec4(clamp(outPremul * vColor.a, vec3(0.0), vec3(1.18)), finalAlpha);
}

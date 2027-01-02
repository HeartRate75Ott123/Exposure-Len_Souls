#version 150

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float CsTime;
uniform float CsProgress;
uniform float CsPalette;
uniform float CsIntensity;

float csHash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float csVnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = csHash21(i);
    float b = csHash21(i + vec2(1.0, 0.0));
    float c = csHash21(i + vec2(0.0, 1.0));
    float d = csHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float csFbm3(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * csVnoise(p);
        p *= 2.05;
        a *= 0.5;
    }
    return v;
}

void main() {
    float u = vUV.x;
    float v = vUV.y;

    float streak = csFbm3(vec2(u * 4.2 - CsTime * 5.6, v * 8.5 + u * 2.1));
    float fineStreak = csVnoise(vec2(u * 12.0 - CsTime * 9.5, v * 20.0));

    // 饱满厚实的哥特黑暗幻想刃形：尾端撕裂拖长，前锋锐利收束，外缘保留深暗压边防白天发灰
    // Sweep the hot edge first, then let the trailing metal split into strands.
    float age = clamp(CsProgress,0.0,1.0);
    float travel = 1.13 * (1.0 - pow(1.0-clamp(age/0.34,0.0,1.0),2.0));
    float front = 1.0-smoothstep(travel-0.14,travel,u);
    float tipLight = exp2(-abs(u-travel+0.09)*19.0);
    float ends = smoothstep(0.0,0.18,u)*(1.0-smoothstep(0.88,1.0,u));
    float edgeV = v+0.022*(streak-0.5);
    float tear = 0.035+(1.0-u)*0.17+streak*0.18;
    float outerEdge = 1.0-smoothstep(0.94,1.0,v);
    float breakup = smoothstep(0.23,0.94,age);
    float dissolve = smoothstep(breakup-0.18,breakup+0.15,streak*0.52+u*0.29+v*0.34);
    float shape = front*ends*dissolve;
    float rimMask = shape*smoothstep(tear-0.13,tear+0.07,v)*outerEdge;
    float bodyMask = shape*smoothstep(tear,tear+0.17,v)*outerEdge;
    if (rimMask < 0.004) discard;

    float razorCore = exp2(-abs(edgeV-0.887)*21.0);
    float hairline = exp2(-abs(edgeV-0.65-0.065*streak)*54.0);
    float fibres = smoothstep(0.56,0.87,fineStreak+0.10*sin(v*94.0+streak*3.5));
    float midBand = smoothstep(0.23,0.87,v)*(0.63+0.32*streak+0.32*fibres);

    vec3 rimCol;
    vec3 mainCol;
    vec3 coreCol;
    if (CsPalette < 0.5) {
        // 0: 虚与实 · 深绯黑金刃（暗黑哥特）
        rimCol  = vec3(0.24, 0.02, 0.07);
        mainCol = vec3(0.90, 0.13, 0.28);
        coreCol = vec3(1.00, 0.90, 0.62);
    } else if (CsPalette < 1.5) {
        // 1: 虚与实 · 深渊冰青晶盾/刃
        rimCol  = vec3(0.04, 0.13, 0.24);
        mainCol = vec3(0.22, 0.82, 1.00);
        coreCol = vec3(0.94, 0.98, 1.00);
    } else if (CsPalette < 2.5) {
        // 2: 浪人 · 完美力击熔金巨弧（终焉圣金）
        rimCol  = vec3(0.30, 0.12, 0.02);
        mainCol = vec3(1.00, 0.70, 0.11);
        coreCol = vec3(1.00, 0.96, 0.82);
    } else if (CsPalette < 3.5) {
        // 3: 浪人 · 迅击青白疾风（幽月苍风）
        rimCol  = vec3(0.03, 0.18, 0.24);
        mainCol = vec3(0.26, 0.90, 0.94);
        coreCol = vec3(0.94, 1.00, 1.00);
    } else {
        // 4: 浪人 · 普通力击幽钢暖银
        rimCol  = vec3(0.12, 0.15, 0.20);
        mainCol = vec3(0.70, 0.77, 0.86);
        coreCol = vec3(0.96, 0.98, 1.00);
    }

    vec3 bodyCol = mix(rimCol, mainCol, clamp(midBand, 0.0, 1.0));
    bodyCol = mix(bodyCol, coreCol, clamp(razorCore*1.55+hairline*0.58+tipLight*0.35,0.0,1.0));
    bodyCol *= (1.02+0.36*razorCore+0.32*tipLight)*CsIntensity*vColor.r;

    float lifeFade = smoothstep(0.0,0.055,age)*(1.0-smoothstep(0.28,1.0,age));
    float rimWeight = rimMask * 0.90;
    float bodyWeight = bodyMask * 0.98;
    float alpha = clamp(max(rimWeight, bodyWeight) * vColor.a * lifeFade, 0.0, 1.0);
    vec3 premul = rimCol * (rimWeight * (1.0 - bodyMask) * vColor.a * lifeFade)
            + bodyCol * (bodyWeight * vColor.a * lifeFade);
    fragColor = vec4(premul, alpha);
}

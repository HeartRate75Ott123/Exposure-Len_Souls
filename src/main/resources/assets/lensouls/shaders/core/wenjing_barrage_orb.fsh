#version 150

// ============================================================================
//  文镜 - 3A 级差异化多弹型几何弹幕着色器（暗靛描边 + 滤色反死白 + 零硬边截断）
//  Mode: 0 = 秘仪针弹（修长尖晶矢，平滑边界窗零截断）
//        1 = 机誓星环大玉（外圈淬金精密光环 + 半透深蓝星核 + 中心微亮星点）
//        2 = 几何花瓣晶（尖瓣菱晶切面 + 暗边清晰可读 + 精致内芒）
//        3 = 相位光枪耀斑 / 抛壳光棱 / 通用晶体辉斑
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Intensity;
uniform float Mode;

void main() {
    vec2 p = vUV * 2.0 - 1.0;
    float r = length(p);
    if (r >= 1.0) discard;

    // 统一径向柔边窗：确保所有弹型与辉光在 r->1.0 贴片边缘平滑归零，彻底杜绝突兀截断！
    float edgeWindow = smoothstep(1.0, 0.70, r);

    vec3 mainCol = vColor.rgb;
    float purpleBias = clamp((min(mainCol.r, mainCol.b) - max(mainCol.g, 0.35)) * 4.0, 0.0, 1.0);
    vec3 darkEdge = mix(mainCol * vec3(0.16, 0.24, 0.52), vec3(0.14, 0.04, 0.26), purpleBias);
    vec3 hiTarget = mix(vec3(0.84, 0.98, 1.00), vec3(0.90, 0.78, 1.00), purpleBias);
    vec3 hiCore = mix(mainCol, hiTarget, 0.72);
    vec3 col = vec3(0.0);
    float alpha = 0.0;

    if (Mode < 0.5) {
        // ---- Mode 0: 秘仪针弹（沿 U 方向修长尖晶矢） ----
        vec2 q = vec2(p.x, p.y * 1.85);
        float d = abs(q.x) * 0.84 + abs(q.y) * 0.88;
        if (d >= 1.0) discard;
        float outline = smoothstep(0.98, 0.74, d);
        float body = smoothstep(0.74, 0.34, d);
        float spine = exp(-abs(q.y) * 7.5) * smoothstep(0.92, 0.12, abs(q.x));

        col = mix(darkEdge, mainCol, body);
        col = mix(col, hiCore, clamp(spine * 0.78, 0.0, 0.85));
        alpha = clamp((outline * 0.84 + spine * 0.44) * edgeWindow * vColor.a, 0.0, 0.92);
    } else if (Mode < 1.5) {
        // ---- Mode 1: 机誓星环大玉 ----
        float ang = atan(p.y, p.x);
        float tickMark = 0.84 + 0.16 * sin(ang * 8.0 + Time * 4.5);
        float outerRing = smoothstep(0.14, 0.03, abs(r - 0.66)) * tickMark;
        float innerRing = smoothstep(0.09, 0.02, abs(r - 0.38));
        float darkFill = smoothstep(0.68, 0.18, r) * 0.42;
        float centerStar = exp(-r * r * 20.0);
        float halo = exp(-r * r * 5.8) * 0.32 * edgeWindow;

        col = darkEdge * darkFill + mainCol * (outerRing * 0.95 + innerRing * 0.65 + halo);
        col = mix(col, hiCore, clamp(centerStar * 0.84 + outerRing * 0.24, 0.0, 0.86));
        alpha = clamp((outerRing * 0.90 + innerRing * 0.62 + centerStar * 0.86 + darkFill * 0.52 + halo) * edgeWindow * vColor.a, 0.0, 0.92);
    } else if (Mode < 2.5) {
        // ---- Mode 2: 几何花瓣晶 ----
        float l1 = abs(p.x) + abs(p.y);
        float petal = l1 * 0.92 + r * 0.20;
        if (petal >= 1.0) discard;
        float rimBand = smoothstep(0.98, 0.74, petal);
        float midFacet = smoothstep(0.72, 0.34, petal);
        float edgeAccent = smoothstep(0.08, 0.015, abs(l1 - 0.58));
        float coreDot = smoothstep(0.30, 0.08, l1);

        col = mix(darkEdge, mainCol, midFacet * 0.92);
        col += mix(mainCol, hiCore, 0.55) * edgeAccent * 0.52;
        col = mix(col, hiCore, clamp(coreDot * 0.70, 0.0, 0.80));
        alpha = clamp((rimBand * 0.84 + edgeAccent * 0.40 + coreDot * 0.48) * edgeWindow * vColor.a, 0.0, 0.92);
    } else {
        // ---- Mode 3: 通用星芒辉斑 / 抛壳光棱 / 弹着火花（彻底消除 quad 硬边截断） ----
        float l1 = abs(p.x) + abs(p.y);
        float core = smoothstep(0.36, 0.08, l1);
        float facet = smoothstep(0.72, 0.34, l1);
        float softHalo = exp(-r * r * 6.8) * 0.56 * edgeWindow;
        float star = (exp(-abs(p.x) * 16.0) * exp(-abs(p.y) * 5.0)
                    + exp(-abs(p.y) * 16.0) * exp(-abs(p.x) * 5.0)) * 0.42 * edgeWindow;

        col = mix(darkEdge, mainCol, clamp(facet + softHalo, 0.0, 1.0));
        col = mix(col, hiCore, clamp(core * 0.74 + star * 0.54, 0.0, 0.84));
        alpha = clamp((core * 0.86 + facet * 0.58 + softHalo * 0.52 + star * 0.46) * edgeWindow * vColor.a, 0.0, 0.92);
    }

    col *= Intensity;
    if (alpha < 0.012) discard;
    fragColor = vec4(col * alpha, alpha);
}

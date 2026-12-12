#version 150

// ============================================================================
//  文镜 - 3A 级高密度几何弹幕体素辉光着色器 (500+ 同屏弹幕单次批处理零卡顿)
//  vUV ∈ [0,1]^2: 中心极亮白芯 + 旋转菱形/方形体素晶体切面 + 加法混合高饱和外晕
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Intensity;

void main() {
    vec2 p = vUV * 2.0 - 1.0;
    float r = length(p);
    if (r > 1.0) discard;

    // 菱形晶体切面距离 (L1) + 圆形辉光距离 (L2) 结合，兼具尖锐体素感与饱满光晕
    float l1 = abs(p.x) + abs(p.y);
    float coreDiamond = smoothstep(0.46, 0.16, l1);
    float midFacet = smoothstep(0.76, 0.42, l1);
    float facetRim = smoothstep(0.08, 0.015, abs(l1 - 0.62));

    // 柔和加法光晕（开不开光影都通透立体）
    float softHalo = exp(-r * r * 5.2) * 0.72;
    // 十字微星芒
    float star = exp(-abs(p.x) * 14.0) * exp(-abs(p.y) * 3.8) + exp(-abs(p.y) * 14.0) * exp(-abs(p.x) * 3.8);
    star *= 0.42 * smoothstep(1.0, 0.2, r);

    vec3 mainCol = vColor.rgb;
    vec3 white = vec3(0.96, 1.0, 1.0);

    vec3 col = mainCol * (midFacet * 0.95 + softHalo * 1.15);
    col += mix(mainCol, white, 0.65) * facetRim * 0.75;
    col = mix(col, white * 1.25, clamp(coreDiamond * 1.05 + star * 0.65, 0.0, 1.0));
    col *= Intensity;

    float alpha = clamp((coreDiamond * 0.98 + midFacet * 0.78 + softHalo * 0.65 + star * 0.55) * vColor.a, 0.0, 1.0);
    if (alpha < 0.015) discard;
    fragColor = vec4(col * alpha, alpha);
}

#version 150

// ============================================================================
//  文镜 - 3A 级全息菲涅尔流光体着色器 (骨骼残影 / 幽灵狼 / 3D 立体能量护盾罩)
//  特性：清透低过曝菲涅尔轮廓 + 细腻平滑扫光 + 优雅高度淡出（无杂乱白块噪点）
//  Mode: 0 = Boss 残影（标准透明混合，清透电青）
//        1 = 幽灵狼常态/扑杀
//        2 = 幽灵狼蓄力脉冲
//        3 = 3D 立体八棱能量护盾罩（顶底柔化羽化 + 棱线微光 + 流畅能量波纹）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
in vec3 vViewNormal;
in vec3 vViewDir;
out vec4 fragColor;

uniform float Time;
uniform float Progress;   // 0..1 生命周期
uniform float Intensity;
uniform float Mode;

void main() {
    vec3 N = normalize(vViewNormal);
    vec3 V = normalize(vViewDir);
    float ndotv = abs(dot(N, V));

    // 真视角菲涅尔：中心清透，边缘利落电青高光（绝不冲白过曝）
    float fresnel = pow(clamp(1.0 - ndotv, 0.0, 1.0), 2.35);
    float crispRim = smoothstep(0.45, 0.90, fresnel);

    if (Mode > 2.5) {
        // ---- Mode 3: 3D 立体能量护盾罩（八棱圆柱，顶底柔化防切地） ----
        float h = clamp(vUV.y, 0.0, 1.0);
        float edgeFade = smoothstep(0.0, 0.24, h) * smoothstep(1.0, 0.76, h);
        // 细腻上升能量波纹 + 垂直棱线光筋
        float wave = 0.5 + 0.5 * sin(h * 18.0 - Time * 4.5);
        float waveBand = smoothstep(0.62, 0.96, wave);
        float ribDist = min(fract(vUV.x), 1.0 - fract(vUV.x));
        float ribLine = smoothstep(0.09, 0.01, ribDist);
        // 顶部与底部各有一圈细腻青金能量环带
        float topRing = smoothstep(0.07, 0.015, abs(h - 0.80));
        float botRing = smoothstep(0.07, 0.015, abs(h - 0.20));

        vec3 shieldDeep = vec3(0.02, 0.42, 0.68);
        vec3 shieldCyan = mix(vec3(0.04, 0.82, 0.96), vColor.rgb, 0.35);
        vec3 shieldRim  = vec3(0.58, 0.95, 1.00);
        vec3 shieldGold = vec3(0.98, 0.84, 0.34);

        vec3 col = mix(shieldDeep, shieldCyan, 0.35 + 0.45 * fresnel + 0.20 * waveBand);
        col = mix(col, shieldRim, clamp(crispRim * 0.68 + ribLine * 0.42, 0.0, 0.85));
        col = mix(col, shieldGold, clamp((topRing + botRing) * 0.55, 0.0, 0.65));
        col *= Intensity;

        float a = vColor.a * edgeFade * (0.14 + 0.48 * fresnel + 0.22 * ribLine + 0.14 * waveBand + 0.24 * (topRing + botRing));
        a = clamp(a, 0.0, 0.56);
        if (a < 0.01) discard;
        fragColor = vec4(col, a);
        return;
    }

    // ---- Mode 0 / 1 / 2: 骨骼残影 & 幽灵流光狼 ----
    float h = clamp(vUV.y, 0.0, 1.0);
    // 细腻单向全息扫描波（无杂乱方格噪点）
    float scanWave = 0.5 + 0.5 * sin(h * 26.0 - Time * 9.5);
    float scanBar = smoothstep(0.76, 0.98, scanWave);

    // 脚底柔化 + 残影末段自下而上平滑消融幕帘
    float footFade = smoothstep(0.0, 0.16, h);
    float wipeFade = 1.0;
    float wipeEdge = 0.0;
    if (Mode < 0.5) {
        float wipeH = smoothstep(0.35, 1.0, Progress) * 1.15;
        wipeFade = smoothstep(wipeH - 0.14, wipeH + 0.18, h);
        wipeEdge = smoothstep(0.16, 0.0, abs(h - wipeH)) * smoothstep(0.30, 0.50, Progress) * (1.0 - Progress);
    } else {
        footFade = mix(0.45, 1.0, footFade);
    }

    // 饱和电青三段色阶（严格控亮，杜绝过曝惨白）
    vec3 deepCyan   = vec3(0.01, 0.38, 0.58);
    vec3 brightCyan = mix(vec3(0.04, 0.84, 0.96), vColor.rgb, 0.35);
    vec3 rimCyan    = vec3(0.56, 0.96, 1.00);

    vec3 col = mix(deepCyan, brightCyan, 0.32 + 0.45 * fresnel + 0.18 * scanBar);
    col = mix(col, rimCyan, clamp(crispRim * 0.72 + wipeEdge * 0.55 + scanBar * 0.15, 0.0, 0.88));

    if (Mode > 1.5) {
        float pulse = 0.5 + 0.5 * sin(Time * 22.0);
        col = mix(col, rimCyan, 0.25 + 0.25 * pulse);
    }

    col *= Intensity;

    float baseAlpha = vColor.a * footFade * wipeFade * (0.28 + 0.58 * fresnel + 0.14 * scanBar + 0.28 * wipeEdge);
    baseAlpha = clamp(baseAlpha, 0.0, 0.72);
    if (baseAlpha < 0.012) discard;

    fragColor = vec4(col, baseAlpha);
}

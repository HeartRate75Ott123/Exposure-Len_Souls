#version 150

// 终焉圣骸 · 五指悬庭 动态天穹片元着色器
// 视觉语言：天顶苍白圣辉薄雾 + 中层翻涌铁青/灰紫厚云海 + 地平线深绯红暮色余烬 + 细碎微光星尘。
// 随 SkyIntensity（与结构 BGM 音量同步）叠加「形态合拢 + 不透明度淡入」双重平滑过渡。

in vec2 vScreen;

uniform float SkyTime;
uniform float SkyIntensity;
uniform vec2 SkyScreenSize;
uniform float SkyTanHalfFov;
uniform float SkyAspect;
uniform vec3 SkyCamForward;
uniform vec3 SkyCamUp;
uniform vec3 SkyCamRight;
uniform vec3 SkyArenaDir;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

// 注意：GLSL 内置函数 noise1~noise4 是保留名（内置 noise2 返回 vec2），
// 用户自定义同名函数会触发 "overloaded functions must have the same return type"，故改名。
float fskyNoise(vec2 p) {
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
    float amp = 0.52;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 5; i++) {
        v += amp * fskyNoise(p);
        p = rot * p * 2.04 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return v;
}

void main() {
    float intensity = clamp(SkyIntensity, 0.0, 1.0);
    if (intensity <= 0.002) {
        discard;
    }

    // 重建世界空间视射线
    vec3 ray = normalize(
        SkyCamForward
        + SkyCamRight * (vScreen.x * SkyAspect * SkyTanHalfFov)
        + SkyCamUp * (vScreen.y * SkyTanHalfFov)
    );

    float y = ray.y;
    float upMask = clamp(y, 0.0, 1.0);
    float horizonBand = exp(-abs(y) * 5.2);
    float lowHorizon = exp(-max(y + 0.04, 0.0) * 7.5);

    // 1. 基底天穹渐变：深铅紫天顶 -> 灰蓝暮云中空 -> 深绯暗红地平线
    vec3 colZenith   = vec3(0.095, 0.105, 0.145);
    vec3 colMidSky   = vec3(0.165, 0.155, 0.205);
    vec3 colCrimson  = vec3(0.460, 0.145, 0.135);
    vec3 colAbyssLow = vec3(0.055, 0.045, 0.065);

    vec3 sky = mix(colMidSky, colZenith, smoothstep(0.05, 0.78, upMask));
    sky = mix(sky, colCrimson, horizonBand * 0.68);
    if (y < 0.0) {
        sky = mix(sky, colAbyssLow, smoothstep(0.0, -0.45, y));
    }

    // 2. 圣骸苍白圣光晕（朝向结构/高天方向柔和扩散，呼应天使巨掌与光环）
    vec3 holyDir = normalize(vec3(SkyArenaDir.x * 0.45, 0.72, SkyArenaDir.z * 0.45 - 0.18));
    float holyDot = max(dot(ray, holyDir), 0.0);
    float holyHalo = pow(holyDot, 3.2) * 0.34 + pow(holyDot, 14.0) * 0.28;
    vec3 colPaleGold = vec3(0.84, 0.86, 0.90);
    sky += colPaleGold * holyHalo * smoothstep(-0.08, 0.25, y);

    // 3. 恶魔侧地平线余烬暖光（偏东南/东方暗红辉光，呼应黑石残掌）
    vec3 emberDir = normalize(vec3(0.75, 0.04, 0.45));
    float emberDot = max(dot(ray, emberDir), 0.0);
    float emberGlow = pow(emberDot, 3.5) * lowHorizon * 0.45;
    sky += vec3(0.72, 0.20, 0.12) * emberGlow;

    // 4. 双层翻涌暮色云海（平面投影 + FBM 卷云，随 SkyIntensity 形态推进合拢）
    float cloudProj = max(y + 0.14, 0.055);
    vec2 uvBase = ray.xz / cloudProj;
    float t = SkyTime * 0.012;

    float c1 = fbm(uvBase * 0.72 + vec2(t * 1.1, -t * 0.65));
    float c2 = fbm(uvBase * 1.55 - vec2(t * 0.8, t * 0.55) + vec2(c1 * 0.65));
    float cloudDensity = smoothstep(0.46 - intensity * 0.12, 0.80, c1 * 0.62 + c2 * 0.48);
    cloudDensity *= smoothstep(-0.06, 0.16, y) * (1.0 - smoothstep(0.76, 0.98, y) * 0.38);

    // 云层受光：云腹暗冷铅灰，边缘带苍白月辉与地平绯红反射
    vec3 cloudDark  = vec3(0.085, 0.088, 0.120);
    vec3 cloudEdge  = mix(vec3(0.62, 0.65, 0.72), vec3(0.68, 0.27, 0.22), horizonBand * 0.78);
    float rimLight  = smoothstep(0.28, 0.78, c2) * (0.45 + 0.55 * holyDot);
    vec3 cloudColor = mix(cloudDark, cloudEdge, rimLight * 0.72);
    sky = mix(sky, cloudColor, cloudDensity * 0.82);

    // 5. 形态推进 + 不透明度双重淡入（先由高天与地平线柔和渗入，再完全包裹天穹）
    float formReveal = smoothstep(0.0, 1.0, intensity * 1.25 - (1.0 - horizonBand) * (1.0 - intensity) * 0.35);
    float alpha = clamp(intensity * (0.35 + 0.65 * formReveal), 0.0, 1.0);

    fragColor = vec4(sky, alpha);
}

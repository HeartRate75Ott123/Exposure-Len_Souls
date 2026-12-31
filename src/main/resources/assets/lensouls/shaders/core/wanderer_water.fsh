#version 150

uniform sampler2D Sampler0;
uniform float WandererTime;
uniform vec2 WandererMouse;
uniform float WandererMotion;
uniform float WandererMode;
uniform float WandererAlpha;

in vec2 vTexCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    vec2 q = fract(p * vec2(123.34, 456.21));
    q += dot(q, q + 45.32);
    return fract(q.x * q.y);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm2(vec2 p) {
    float acc = 0.0;
    float amp = 0.5;
    for (int k = 0; k < 3; k++) {
        acc += amp * vnoise2(p);
        p = p * 2.03 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return acc;
}

float speckLayer(vec2 uv, float t, float scaleVal, float seedOffset) {
    vec2 gv = uv * scaleVal;
    gv.y += t * 0.14;
    gv.x += sin(t * 0.35 + uv.y * 5.0 + seedOffset) * 0.18;
    vec2 cid = floor(gv);
    vec2 loc = fract(gv) - 0.5;
    float rnd = hash21(cid + seedOffset);
    if (rnd < 0.84) return 0.0;
    vec2 off = vec2(hash21(cid * 1.7 + 3.1) - 0.5, hash21(cid * 2.3 + 9.4) - 0.5) * 0.58;
    float d = length(loc - off);
    float twinkle = 0.55 + 0.45 * sin(t * (1.3 + rnd * 2.4) + rnd * 37.0);
    float glow = exp(-d * d * 42.0) * twinkle;
    return glow * ((rnd - 0.84) / 0.16);
}

void main() {
    float m = clamp(WandererMotion, 0.0, 1.0);
    float t = WandererTime * m;
    vec2 uv = vTexCoord;

    // Gentle camera-pan parallax respecting edges
    vec2 pan = WandererMouse * vec2(0.0085, 0.0065) * m;

    if (WandererMode < 0.5) {
        // Mode 0: Deep mirror-water reflection & shattered window caustics (Archive / Info / Loading / Twilight Title)
        float waterMask = smoothstep(0.06, 0.65, uv.y) * 0.75 + 0.25;
        float w1 = sin(uv.y * 34.0 - t * 1.25 + fbm2(vec2(uv.x * 4.5, uv.y * 8.0 - t * 0.28)) * 4.2);
        float w2 = sin(uv.y * 62.0 + t * 0.92 + uv.x * 9.0);
        vec2 ripple = vec2((w1 * 0.0042 + w2 * 0.0014) * waterMask, w2 * 0.0009 * waterMask) * m;

        vec2 fetchUv = clamp(uv + pan + ripple, vec2(0.002), vec2(0.998));
        vec4 baseTex = texture(Sampler0, fetchUv);

        // Soft secondary shimmer sample for luminous water reflection depth
        vec2 shimmerUv = clamp(uv + pan - ripple * 0.65 + vec2(0.0, 0.003), vec2(0.002), vec2(0.998));
        vec4 shimmerTex = texture(Sampler0, shimmerUv);

        float luma = dot(baseTex.rgb, vec3(0.299, 0.587, 0.114));
        float causticWave = 0.5 + 0.5 * sin(uv.y * 28.0 - t * 1.6 + fbm2(uv * 6.0 + vec2(t * 0.18, -t * 0.22)) * 5.0);
        float caustic = smoothstep(0.32, 0.88, luma) * causticWave * 0.14 * m;

        vec3 col = mix(baseTex.rgb, shimmerTex.rgb, 0.18 * m);
        col += vec3(0.62, 0.86, 0.98) * caustic;

        // Subtle drifting watercolor mist across dark pockets
        float mist = fbm2(vec2(uv.x * 2.6 + t * 0.055, uv.y * 2.2 - t * 0.035));
        float mistMask = smoothstep(0.45, 0.92, mist) * (1.0 - smoothstep(0.35, 0.85, luma));
        col += vec3(0.09, 0.19, 0.30) * mistMask * 0.36;

        // Floating luminous water specks
        float sp1 = speckLayer(uv + pan * 1.4, t * 0.85, 7.5, 11.3);
        float sp2 = speckLayer(uv + pan * 2.2, t * 1.15, 13.0, 47.9);
        col += vec3(0.76, 0.93, 1.0) * (sp1 * 0.34 + sp2 * 0.22) * (0.45 + 0.55 * m);

        // Soft organic ink vignette at extreme edges
        vec2 edge = (uv - 0.5) * vec2(1.15, 1.05);
        float vig = smoothstep(0.42, 0.95, dot(edge, edge));
        col = mix(col, vec3(0.035, 0.075, 0.135), vig * 0.42);

        fragColor = vec4(col, baseTex.a * clamp(WandererAlpha, 0.0, 1.0));
    } else if (WandererMode > 1.5) {
        // Mode 2: Twilight Archway & Mirror-Pool Title (crisp unwarped gothic stone above, rippling water floor below)
        float floorMask = smoothstep(0.79, 0.86, uv.y);
        float w1 = sin(uv.y * 58.0 - t * 1.45 + fbm2(vec2(uv.x * 6.0, uv.y * 12.0 - t * 0.35)) * 3.8);
        vec2 ripple = vec2(w1 * 0.0046 * floorMask, sin(uv.x * 16.0 + t * 1.1) * 0.0008 * floorMask) * m;
        vec2 fetchUv = clamp(uv + pan + ripple, vec2(0.002), vec2(0.998));
        vec4 baseTex = texture(Sampler0, fetchUv);

        float luma = dot(baseTex.rgb, vec3(0.299, 0.587, 0.114));
        float breath = 0.5 + 0.5 * sin(t * 0.72 + uv.y * 2.5);
        float windowGlow = smoothstep(0.50, 0.96, luma) * (0.05 + 0.07 * breath) * m;
        float poolCaustic = floorMask * smoothstep(0.25, 0.85, luma) * (0.5 + 0.5 * w1) * 0.16 * m;

        vec3 col = baseTex.rgb + vec3(0.74, 0.90, 1.0) * (windowGlow + poolCaustic);
        float sp1 = speckLayer(uv + pan * 1.6, t * 0.82, 7.0, 15.1);
        float sp2 = speckLayer(uv + pan * 2.5, t * 1.10, 12.5, 59.3);
        col += vec3(0.80, 0.95, 1.0) * (sp1 * 0.36 + sp2 * 0.24) * (0.4 + 0.6 * m);

        fragColor = vec4(col, baseTex.a * clamp(WandererAlpha, 0.0, 1.0));
    } else {
        // Mode 1: Luminous watercolor atmosphere (subtle air-breath drift, caustic veil, floating pale dust)
        float breeze = fbm2(vec2(uv.x * 3.2 - t * 0.14, uv.y * 2.4 + t * 0.07));
        vec2 drift = vec2((breeze - 0.5) * 0.0045, sin(uv.x * 5.0 + t * 0.65) * 0.0016) * m;
        vec2 fetchUv = clamp(uv + pan + drift, vec2(0.002), vec2(0.998));
        vec4 baseTex = texture(Sampler0, fetchUv);

        // Gentle diagonal breathing light shaft
        float beamPhase = sin((uv.x * 2.4 - uv.y * 1.1) * 3.14159 - t * 0.32) * 0.5 + 0.5;
        float beam = smoothstep(0.55, 1.0, beamPhase) * 0.045 * m;

        // Subtle floating mineral-blue / ivory bokeh dust
        float sp1 = speckLayer(uv + pan * 1.8, t * 0.72, 6.5, 21.7);
        float sp2 = speckLayer(uv + pan * 2.6, t * 0.98, 11.5, 73.1);
        vec3 col = baseTex.rgb + vec3(0.88, 0.95, 1.0) * beam;
        col = mix(col, vec3(0.32, 0.64, 0.84), clamp(sp1 * 0.20, 0.0, 0.22) * m);
        col += vec3(0.95, 0.98, 1.0) * sp2 * 0.22 * m;

        fragColor = vec4(col, baseTex.a * clamp(WandererAlpha, 0.0, 1.0));
    }
}

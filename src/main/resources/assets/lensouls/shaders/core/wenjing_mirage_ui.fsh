#version 150

// ============================================================================
//  文镜幻境 - 3A 级「黑白灰水墨 × 水彩晕彩 × 银冰碎晶 × 终末地切角 FUI」对话框着色器
//  vUV.x ∈ [0,1] (左->右), vUV.y ∈ [0,1] (上->下)
// ============================================================================

in vec2 vUV;
in vec4 vColor;
in vec3 vLocalPos;
out vec4 fragColor;

uniform float Time;
uniform float Aspect;     // width / height
uniform float Mode;       // 0.0 = 主对话框 (45° 非对称切角 + 右缘水墨消融), 1.0 = 平行四边形战术选项条
uniform float Hover;      // 0..1 选项悬停冰青水彩墨浪进度
uniform float SpeakerMix; // 0.0 = 文镜 (银冰电青×浅靛晕彩), 1.0 = 主角 (冷月银白×淡青晕彩)

float uiHash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(0.1031, 0.1173, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec2 uiHash2(vec2 p) {
    vec3 q = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

float uiNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(uiHash(i), uiHash(i + vec2(1.0, 0.0)), f.x),
               mix(uiHash(i + vec2(0.0, 1.0)), uiHash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float uiFbm(vec2 p) {
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    float s = 0.0, amp = 0.52;
    for (int i = 0; i < 4; i++) {
        s += amp * uiNoise(p);
        p = rot * p * 2.04 + vec2(1.7, 3.1);
        amp *= 0.50;
    }
    return s;
}

// Fast crystalline Voronoi edge for subtle silver-ice facet reflections
float uiCrystalEdge(vec2 p) {
    vec2 n = floor(p), f = fract(p);
    float d1 = 8.0, d2 = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 r = g + uiHash2(n + g) - f;
            float d = dot(r, r);
            if (d < d1) { d2 = d1; d1 = d; }
            else if (d < d2) { d2 = d; }
        }
    }
    return sqrt(d2) - sqrt(d1);
}

void main() {
    float t = Time;
    float asp = max(1.2, Aspect);
    vec2 uv = vUV;
    // Aspect-corrected coordinates: p.x in [0, asp], p.y in [0, 1]
    vec2 p = vec2(uv.x * asp, uv.y);

    // ------------------------------------------------------------------------
    // 1. Domain-warped monochrome ink-wash & watercolor pigment fields
    // ------------------------------------------------------------------------
    vec2 warp = vec2(
        uiFbm(p * 1.45 + vec2(t * 0.045, -t * 0.030)),
        uiFbm(p * 1.45 + vec2(-t * 0.035 + 4.2, t * 0.040 + 1.9))
    );
    float inkWash = uiFbm(p * 2.15 + (warp - 0.5) * 1.35 + vec2(t * 0.025, 0.0));
    float fineBleed = uiFbm(p * 4.8 - (warp - 0.5) * 0.95 - vec2(0.0, t * 0.035));
    // Watercolor wet-edge pigment ridge (cauliflowering / backrun ring)
    float wetRidge = smoothstep(0.46, 0.52, inkWash) * (1.0 - smoothstep(0.52, 0.60, inkWash));
    // Tactile fine rice-paper tooth grain
    float paperTooth = (uiHash(floor(p * 185.0)) - 0.5) * 0.045;

    // Diagonal wind-swept silver-ice / ink brush strokes (-32 deg, inspired by Arc Resonance!)
    vec2 diagP = mat2(0.848, 0.530, -0.530, 0.848) * p;
    float brushStreak = smoothstep(0.62, 0.92, uiNoise(vec2(diagP.x * 1.8 - t * 0.16, diagP.y * 16.0)));
    float crystal = 1.0 - smoothstep(0.0, 0.045, uiCrystalEdge(p * 2.2 + vec2(0.0, -t * 0.02)));

    // ------------------------------------------------------------------------
    // 2. Monochrome Charcoal -> Cool Slate Gray -> Misty Silver-White Palette
    // ------------------------------------------------------------------------
    vec3 colCharcoal = vec3(0.032, 0.046, 0.068);
    vec3 colSlate    = vec3(0.115, 0.155, 0.205);
    vec3 colSilver   = vec3(0.760, 0.835, 0.890);
    vec3 colIceCyan  = vec3(0.298, 0.922, 1.000); // #4CEBFF
    vec3 colIndigo   = vec3(0.380, 0.480, 0.950); // subtle Arc Resonance iris violet-indigo

    // Keep text reading area rich dark charcoal-gray while letting silver-white mist swirl around margins & right edge
    float edgeLighten = smoothstep(0.32, 0.96, uv.x) * 0.42 + smoothstep(0.42, 0.0, uv.y) * 0.18;
    vec3 mono = mix(colCharcoal, colSlate, smoothstep(0.22, 0.78, inkWash));
    mono = mix(mono, colSilver, smoothstep(0.54, 0.92, inkWash * 0.65 + fineBleed * 0.45) * (0.14 + edgeLighten * 0.36));
    mono += colSilver * wetRidge * 0.12 + vec3(paperTooth);

    // ------------------------------------------------------------------------
    // 3. Organic Ice-Cyan & Subtle Indigo Watercolor Bloom ("晕彩")
    // ------------------------------------------------------------------------
    float cyanPool = exp(-uv.x * 3.8) * (0.55 + 0.55 * inkWash);
    float irisPool = smoothstep(0.42, 0.82, fineBleed) * exp(-abs(uv.x - 0.22) * 3.6) * (1.0 - SpeakerMix * 0.75);
    vec3 bloomCol = mix(colIceCyan, colIndigo, smoothstep(0.35, 0.78, warp.y) * 0.35 * (1.0 - SpeakerMix));
    vec3 col = mono;
    col = mix(col, bloomCol, clamp(cyanPool * 0.36 + irisPool * 0.22, 0.0, 0.58));

    // Restrained diagonal silver-ice brush highlights & crystalline prism micro-glint
    col += mix(colSilver, colIceCyan, 0.45) * brushStreak * (0.07 + 0.11 * smoothstep(0.25, 0.95, uv.x));
    col += mix(colSilver, colIceCyan, 0.60) * crystal * (0.045 + 0.085 * exp(-uv.x * 2.2) + 0.06 * smoothstep(0.6, 1.0, uv.x));

    // ------------------------------------------------------------------------
    // 4. Analytical SDF Shape, Chamfers, Ink-Dissolve Edge & FUI Borders
    // ------------------------------------------------------------------------
    float mask = 0.0;
    float alpha = vColor.a;

    if (Mode > 1.5) {
        // === FULLSCREEN WATERCOLOR INK-WASH CLOSING TRANSITION (Portal LEAVE -> End) ===
        // Hover carries progress prog in [0, 1]; organic ink creeps inward from margins to deep void #05080F!
        float prog = clamp(Hover, 0.0, 1.0);
        vec2 c = (uv - 0.5) * vec2(asp / max(1.0, asp * 0.5625), 1.0);
        float edgeDist = length(c) * 1.42; // 0 at center, ~1.1 at corners
        float inkField = edgeDist + (inkWash - 0.5) * 0.58 + (fineBleed - 0.5) * 0.24;
        float front = mix(1.48, -0.45, prog);
        float cover = smoothstep(front - 0.24, front + 0.14, inkField);
        float wetCrest = smoothstep(front - 0.28, front - 0.04, inkField)
                       * (1.0 - smoothstep(front - 0.04, front + 0.24, inkField));
        // Guarantee complete deep-void cover at final 12% of transition before dimension swap
        float finalSeal = smoothstep(0.84, 0.99, prog);
        float outA = clamp(max(cover, finalSeal), 0.0, 1.0) * vColor.a;
        vec3 deepVoid = vec3(0.020, 0.031, 0.059); // #05080F matching End void
        vec3 inkBody  = mix(deepVoid, vec3(0.048, 0.115, 0.175), smoothstep(0.32, 0.82, inkWash) * (1.0 - finalSeal));
        vec3 crestCol = mix(vec3(0.14, 0.44, 0.58), colIceCyan, 0.42) * (1.0 - finalSeal);
        vec3 outCol   = mix(inkBody, crestCol, clamp(wetCrest * 0.72, 0.0, 0.78));
        if (outA < 0.004) discard;
        fragColor = vec4(outCol, outA);
        return;
    }

    if (Mode < 0.5) {
        // === DIALOGUE PANEL: 45-deg asymmetric chamfer (top-right + bottom-left) + organic right-edge ink fade ===
        float pad = 0.015;
        // Signed distance to box [0, asp] x [0, 1] with top-right chamfer (0.20) and bottom-left chamfer (0.14)
        float dL = -p.x;
        float dR = p.x - asp;
        float dT = -p.y;
        float dB = p.y - 1.0;
        float dTR = ((p.x - (asp - 0.20)) + (0.20 - p.y)) * 0.7071 - 0.1414;
        float dBL = (((0.14 - p.x) + (p.y - (1.0 - 0.14))) * 0.7071) - 0.0990;
        float sdf = max(max(max(dL, dR), max(dT, dB)), max(dTR, dBL));

        float aa = max(0.008, fwidth(sdf) * 1.25);
        mask = 1.0 - smoothstep(-aa, aa, sdf);

        // Organic watercolor ink-wash dissolve along the right 32% of the panel ("左实右虚 + 水墨晕开")
        float inkDissolve = 1.0 - smoothstep(0.64, 1.02, uv.x + (inkWash - 0.52) * 0.26 + (fineBleed - 0.5) * 0.10);
        float panelAlpha = mix(0.92, 0.62, smoothstep(0.0, 0.72, uv.x)) * mix(0.32, 1.0, inkDissolve);

        // Crisp 3px glowing ice-cyan left accent bar (p.x <= 0.042, above bottom-left chamfer)
        float leftBar = (1.0 - smoothstep(0.036, 0.048, p.x)) * step(p.y, 0.87);
        float leftGlow = exp(-p.x * 9.5) * (0.42 + 0.25 * inkWash);
        col += colIceCyan * leftGlow * 0.55;
        col = mix(col, mix(colIceCyan, vec3(0.92, 0.99, 1.0), 0.30), leftBar);

        // Razor-thin SDF border: bright silver-cyan along top & chamfers, fading gracefully rightward
        float border = (1.0 - smoothstep(0.0, 0.016, abs(sdf))) * mask;
        float borderFade = mix(0.88, 0.16, smoothstep(0.08, 0.96, uv.x));
        float topBoost = smoothstep(0.12, 0.0, uv.y) * 0.35;
        col = mix(col, mix(colSilver, colIceCyan, 0.35 + 0.35 * exp(-uv.x * 3.0)), border * clamp(borderFade + topBoost, 0.0, 0.95));

        alpha *= mask * max(panelAlpha, leftBar * 0.96);
    } else {
        // === SLANTED PARALLELOGRAM TACTICAL CHOICE / RETRY BAR ===
        float slant = 0.28;
        float shift = (1.0 - uv.y) * slant;
        float xMin = shift;
        float xMax = asp - (slant - shift);
        float dL = xMin - p.x;
        float dR = p.x - xMax;
        float dT = -p.y;
        float dB = p.y - 1.0;
        float sdf = max(max(dL, dR), max(dT, dB));

        float aa = max(0.010, fwidth(sdf) * 1.25);
        mask = 1.0 - smoothstep(-aa, aa, sdf);

        // Organic watercolor ice-cyan ink-wave sweeping left -> right on hover!
        float waveFront = Hover * 1.22 - (uv.x + (inkWash - 0.5) * 0.22);
        float sweep = smoothstep(-0.08, 0.22, waveFront) * Hover;
        float sweepCrest = smoothstep(-0.06, 0.04, waveFront) * (1.0 - smoothstep(0.04, 0.20, waveFront)) * Hover;
        col = mix(col, mix(colIceCyan, colSilver, 0.32), sweep * 0.36);
        col += vec3(0.75, 0.97, 1.0) * sweepCrest * 0.55;

        // Far-left slanted ice-cyan bar
        float leftBar = 1.0 - smoothstep(0.06, 0.09, p.x - xMin);
        col = mix(col, mix(colIceCyan, vec3(0.95, 0.99, 1.0), 0.25 + 0.35 * Hover), leftBar);

        // Crisp silver-cyan perimeter border
        float border = (1.0 - smoothstep(0.0, 0.028, abs(sdf))) * mask;
        col = mix(col, mix(colSilver, colIceCyan, 0.40 + 0.50 * Hover), border * (0.62 + 0.35 * Hover));

        float baseA = mix(0.84, 0.94, Hover);
        alpha *= mask * baseA;
    }

    if (alpha < 0.004) discard;
    fragColor = vec4(col, alpha);
}

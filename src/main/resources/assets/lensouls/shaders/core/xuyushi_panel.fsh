#version 150

uniform sampler2D Sampler0;
uniform float XysTime;
uniform vec2 XysMouse;
uniform float XysBlueMode;
uniform vec2 XysHover;

in vec2 vTexCoord;
out vec4 fragColor;

float xysHash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float xysDiamondDist(vec2 uv, vec2 center, vec2 aspectScale) {
    vec2 d = abs((uv - center) * aspectScale);
    return d.x + d.y;
}

// Continuous [0, 1) parameter running clockwise around a diamond centered at origin
float xysDiamondPerim(vec2 uv, vec2 center, vec2 aspectScale) {
    vec2 p = (uv - center) * aspectScale;
    float d = max(1e-4, abs(p.x) + abs(p.y));
    vec2 n = p / d;
    if (n.x >= 0.0 && n.y < 0.0) return (n.x) * 0.25;               // top -> right
    if (n.x >= 0.0 && n.y >= 0.0) return 0.25 + (1.0 - n.x) * 0.25; // right -> bottom
    if (n.x < 0.0 && n.y >= 0.0) return 0.50 + (-n.x) * 0.25;       // bottom -> left
    return 0.75 + (1.0 + n.x) * 0.25;                               // left -> top
}

// Dual-stream silky flowing rim shimmer along a diamond perimeter
float xysRimFlow(float perim, float timeSec, float speed, float width) {
    float a = fract(perim - timeSec * speed);
    float b = fract(perim + 0.5 - timeSec * speed);
    float dA = min(a, 1.0 - a);
    float dB = min(b, 1.0 - b);
    float streakA = exp(-dA * dA / (width * width));
    float streakB = exp(-dB * dB / (width * width));
    return clamp(streakA + streakB * 0.85, 0.0, 1.3);
}

float xysMoteLayer(vec2 uv, float t, float scaleY, float seedOff, float speed) {
    vec2 p = vec2(uv.x * scaleY * 1.77, uv.y * scaleY + t * speed);
    vec2 cell = floor(p);
    vec2 f = fract(p) - 0.5;
    float rnd = xysHash21(cell + seedOff);
    if (rnd < 0.86) return 0.0;
    vec2 drift = vec2(
        sin(t * 0.9 + rnd * 23.0) * 0.22,
        cos(t * 0.7 + rnd * 17.0) * 0.16
    );
    float d = length(f - drift);
    float twinkle = 0.55 + 0.45 * sin(t * 2.4 + rnd * 41.0);
    return (1.0 - smoothstep(0.02, 0.16, d)) * twinkle;
}

void main() {
    vec2 uv = vTexCoord;
    vec4 tex = texture(Sampler0, uv);
    vec3 col = tex.rgb;

    float aspect = 1.77;
    vec2 aspectVec = vec2(aspect, 1.0);

    // 1. Diagonal rift shimmer matching Scheme B's seam
    float seam = (uv.x - 0.5) + (uv.y - 0.5) * 0.27;
    float absSeam = abs(seam);
    float seamCore = exp(-absSeam * 140.0);
    float seamHalo = exp(-absSeam * 28.0);
    float pulseWave = 0.65 + 0.35 * sin(uv.y * 12.0 + XysTime * 2.2);
    float travel = exp(-pow(abs(fract(uv.y * 0.85 + XysTime * 0.26) - 0.5), 1.35) * 18.0);
    vec3 seamTint = mix(vec3(1.0, 0.88, 0.68), vec3(0.76, 0.93, 1.0), XysBlueMode);
    col += seamTint * (seamCore * (0.28 + 0.35 * travel) + seamHalo * 0.065 * pulseWave);

    // 2. Metallic champagne-gold filigree specular gleam + subtle cursor glint
    float lum = dot(col, vec3(0.299, 0.587, 0.114));
    float maxC = max(col.r, max(col.g, col.b));
    float minC = min(col.r, min(col.g, col.b));
    float isGold = smoothstep(0.32, 0.58, lum) * (1.0 - smoothstep(0.24, 0.50, (maxC - minC) * 1.1));
    float sweepCoord = uv.x * 0.92 + uv.y * 0.38 - fract(XysTime * 0.14) * 1.9 + 0.35;
    float gleam = exp(-sweepCoord * sweepCoord * 52.0);
    float cursorDist = length((uv - XysMouse) * aspectVec);
    float cursorGlint = exp(-cursorDist * cursorDist * 14.0);
    col += vec3(1.0, 0.90, 0.70) * isGold * (gleam * 0.28 + cursorGlint * 0.16);

    // 3. Central diamond crest breathing aura (follows live body Red / Blue mode)
    float dCenter = xysDiamondDist(uv, vec2(0.50, 0.50), aspectVec);
    float breath = 0.75 + 0.25 * sin(XysTime * 2.0);
    float crestRing = exp(-pow(abs(dCenter - 0.16), 1.2) * 32.0);
    float crestSoft = exp(-dCenter * dCenter * 18.0);
    vec3 auraCol = mix(vec3(0.95, 0.28, 0.38), vec3(0.32, 0.80, 1.0), XysBlueMode);
    col += auraCol * (crestSoft * 0.14 + crestRing * 0.12) * breath;

    // 4. Left / Right diamond sockets: constant flowing rim light + silky hover intensification
    float hRed = clamp(XysHover.x, 0.0, 1.0);
    float hBlue = clamp(XysHover.y, 0.0, 1.0);

    vec2 cLeft = vec2(0.256, 0.50);
    vec2 cRight = vec2(0.744, 0.50);
    float dLeft = xysDiamondDist(uv, cLeft, aspectVec);
    float dRight = xysDiamondDist(uv, cRight, aspectVec);
    float pLeft = xysDiamondPerim(uv, cLeft, aspectVec);
    float pRight = xysDiamondPerim(uv, cRight, aspectVec);

    // Sharp flowing rim aligned to the inner socket diamond (~0.19) + outer filigree halo (~0.23)
    float redRimBand = exp(-pow(abs(dLeft - 0.192), 1.15) * 95.0);
    float redOuterHalo = exp(-pow(abs(dLeft - 0.220), 1.25) * 40.0) * smoothstep(0.11, 0.16, dLeft);
    float redFlowA = xysRimFlow(pLeft, XysTime, 0.22, 0.085 + 0.035 * hRed);
    float redFlowB = xysRimFlow(pLeft, -XysTime + 1.3, 0.11, 0.11);
    float redPulse = 0.78 + 0.22 * sin(XysTime * 2.1);
    vec3 redBase = mix(vec3(0.95, 0.24, 0.34), vec3(1.0, 0.72, 0.62), redFlowA * 0.48 + hRed * 0.25);
    col += redBase * redRimBand * (0.28 + 0.52 * redFlowA + 0.22 * redFlowB + 0.48 * hRed);
    col += vec3(0.94, 0.22, 0.34) * redOuterHalo * (0.14 * redPulse + 0.30 * hRed + 0.12 * redFlowA);
    // Subtle inner socket fill bloom strictly driven by continuous hRed
    col += vec3(0.96, 0.28, 0.38) * (1.0 - smoothstep(0.08, 0.195, dLeft)) * (0.04 * redPulse + 0.14 * hRed);

    float blueRimBand = exp(-pow(abs(dRight - 0.192), 1.15) * 95.0);
    float blueOuterHalo = exp(-pow(abs(dRight - 0.220), 1.25) * 40.0) * smoothstep(0.11, 0.16, dRight);
    float blueFlowA = xysRimFlow(pRight, -XysTime, 0.22, 0.085 + 0.035 * hBlue);
    float blueFlowB = xysRimFlow(pRight, XysTime + 0.9, 0.11, 0.11);
    float bluePulse = 0.78 + 0.22 * sin(XysTime * 2.1 + 1.57);
    vec3 blueBase = mix(vec3(0.26, 0.78, 1.00), vec3(0.76, 0.96, 1.0), blueFlowA * 0.50 + hBlue * 0.25);
    col += blueBase * blueRimBand * (0.28 + 0.52 * blueFlowA + 0.22 * blueFlowB + 0.48 * hBlue);
    col += vec3(0.28, 0.78, 1.00) * blueOuterHalo * (0.14 * bluePulse + 0.30 * hBlue + 0.12 * blueFlowA);
    col += vec3(0.28, 0.80, 1.00) * (1.0 - smoothstep(0.08, 0.195, dRight)) * (0.04 * bluePulse + 0.14 * hBlue);

    // 5. Restrained drifting motes (masked outside dark weapon icon sockets)
    float socketClear = smoothstep(0.11, 0.17, dLeft) * smoothstep(0.11, 0.17, dRight);
    float mA = xysMoteLayer(uv, XysTime, 11.0, 3.1, 0.16);
    float mB = xysMoteLayer(uv, XysTime, 17.0, 11.7, 0.24);
    float sideMix = smoothstep(-0.04, 0.04, seam);
    vec3 moteCol = mix(vec3(1.0, 0.54, 0.50), vec3(0.62, 0.90, 1.0), sideMix);
    col += moteCol * (mA * 0.24 + mB * 0.16) * socketClear;

    fragColor = vec4(clamp(col, 0.0, 1.0), tex.a);
}

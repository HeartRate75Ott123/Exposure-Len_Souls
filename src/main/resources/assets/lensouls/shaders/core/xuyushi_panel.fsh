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

    // 1. Diagonal rift shimmer matching Scheme B's seam (top ~0.635, bottom ~0.365)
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

    // 4. Left / Right diamond socket resonance (intensifies cleanly on hover)
    float dLeft = xysDiamondDist(uv, vec2(0.256, 0.50), aspectVec);
    float dRight = xysDiamondDist(uv, vec2(0.744, 0.50), aspectVec);
    float leftRing = exp(-pow(abs(dLeft - 0.22), 1.25) * 44.0) * smoothstep(0.11, 0.16, dLeft);
    float rightRing = exp(-pow(abs(dRight - 0.22), 1.25) * 44.0) * smoothstep(0.11, 0.16, dRight);
    float leftPulse = 0.70 + 0.30 * sin(XysTime * 1.8);
    float rightPulse = 0.70 + 0.30 * sin(XysTime * 1.8 + 1.57);
    col += vec3(0.94, 0.24, 0.34) * leftRing * (0.09 * leftPulse + 0.24 * XysHover.x);
    col += vec3(0.30, 0.79, 1.00) * rightRing * (0.09 * rightPulse + 0.24 * XysHover.y);

    // 5. Restrained drifting motes (masked outside dark weapon icon sockets)
    float socketClear = smoothstep(0.11, 0.17, dLeft) * smoothstep(0.11, 0.17, dRight);
    float mA = xysMoteLayer(uv, XysTime, 11.0, 3.1, 0.16);
    float mB = xysMoteLayer(uv, XysTime, 17.0, 11.7, 0.24);
    float sideMix = smoothstep(-0.04, 0.04, seam);
    vec3 moteCol = mix(vec3(1.0, 0.54, 0.50), vec3(0.62, 0.90, 1.0), sideMix);
    col += moteCol * (mA * 0.24 + mB * 0.16) * socketClear;

    fragColor = vec4(clamp(col, 0.0, 1.0), tex.a);
}

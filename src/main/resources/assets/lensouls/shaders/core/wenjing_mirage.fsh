#version 150
uniform vec4 MirageEye;    // camera xyz (relative to lane origin & floor), session seconds
uniform vec4 MirageScene;  // x=darkness/hall(0..1), y=bossPhase(1..3), z=foldProgress(0..1), w=edgeProximity
uniform vec4 MirageCue;    // x=timeFreeze(0..1), y=epilogueMist(0..1), z=epilogueFade(0..1), w=exitGleam(0..1)
uniform vec4 MirageShard;  // takeoff xz, seed, engraved
in vec3 mrWorld;
in vec3 mrRay;
in vec4 mrPigment;
in vec2 mrKind;
in vec3 mrNormal;
out vec4 fragColor;

const vec3 mrPaper       = vec3(0.953, 0.969, 0.976);
const vec3 mrDayInk      = vec3(0.118, 0.228, 0.298);
const vec3 mrAbyssZenith = vec3(0.012, 0.024, 0.048);
const vec3 mrAbyssHoriz  = vec3(0.042, 0.094, 0.152);
const vec3 mrAbyssWater  = vec3(0.015, 0.036, 0.068);
const vec3 mrIceCyan     = vec3(0.298, 0.922, 1.000); // #4CEBFF Arc Resonance Ice Cyan
const vec3 mrSilver      = vec3(0.840, 0.925, 0.968);
const vec3 mrBrass       = vec3(0.920, 0.720, 0.420);
const float mrTau        = 6.2831853;

float mrHash(vec2 p){
    vec3 q = fract(p.xyx * vec3(0.1031, 0.117, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
vec2 mrHash2(vec2 p){
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}
float mrNoise(vec2 p){
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mrHash(i), mrHash(i + vec2(1.0, 0.0)), f.x),
               mix(mrHash(i + vec2(0.0, 1.0)), mrHash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float mrWash(vec2 p){
    mat2 turn = mat2(1.57, 1.29, -1.29, 1.57);
    float n = 0.54 * mrNoise(p);
    p = turn * p; n += 0.27 * mrNoise(p);
    p = turn * p; n += 0.13 * mrNoise(p);
    return n + 0.06 * mrNoise(turn * p);
}
float mrLine(float d, float w){
    return 1.0 - smoothstep(w, w + max(0.0005, fwidth(d) * 1.25), abs(d));
}
float mrLineFw(float d, float w, float fw){
    return 1.0 - smoothstep(w, w + max(0.0005, fw * 1.25), abs(d));
}

// Fast 3x3 Voronoi crystalline edge distance for AAA silver-ice micro-fractures
float mrIceCrack(vec2 p){
    vec2 n = floor(p);
    vec2 f = fract(p);
    float d1 = 8.0, d2 = 8.0;
    for(int j = -1; j <= 1; j++){
        for(int i = -1; i <= 1; i++){
            vec2 g = vec2(float(i), float(j));
            vec2 o = mrHash2(n + g);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if(d < d1){ d2 = d1; d1 = d; }
            else if(d < d2){ d2 = d; }
        }
    }
    return sqrt(d2) - sqrt(d1);
}

vec3 mrSky(vec3 ray, float t){
    float dark = clamp(MirageScene.x, 0.0, 1.0);
    float lat = ray.y;
    float lon = atan(ray.x, ray.z);
    float paper = mrWash(ray.xy * vec2(6.5, 11.0) + ray.z * 2.2);

    // --- Act 1: Pure Misty Chinese Ink Mountains + Crisp Silver-Ice Sky (ZERO geometric triangles!) ---
    vec3 daySky = mix(mrPaper, vec3(0.84, 0.91, 0.94), smoothstep(0.0, 0.90, lat) * (0.34 + paper * 0.34));
    for(int i = 0; i < 3; i++){
        float k = float(i);
        vec2 st = vec2(lon * (4.0 + k * 1.6) + 19.7 * k, lat * 1.4 + t * 0.003);
        float ridge = mrWash(st) * (0.32 - 0.06 * k) - 0.035 - 0.016 * k;
        float h = ridge * (0.38 + 0.62 * smoothstep(0.08, 0.88, abs(sin(lon)))) - lat;
        float mistBand = smoothstep(-0.008, 0.024, h) * (1.0 - smoothstep(0.0, 0.25, h));
        daySky = mix(daySky, mix(mrDayInk, vec3(0.58, 0.72, 0.78), paper * 0.8), mistBand * (0.12 + 0.07 * k));
    }

    // Ultra-delicate horizon calibration hairline
    float datum = mrLine(lat - 0.016, 0.0012);
    daySky = mix(daySky, vec3(0.28, 0.52, 0.64), datum * 0.16);

    // --- Act 3: Deep Obsidian Silver-Ice Abyssal Sky ---
    vec3 abyssSky = mix(mrAbyssHoriz, mrAbyssZenith, smoothstep(-0.01, 0.64, lat));
    float mist = mrWash(vec2(lon * 2.8 + t * 0.010, lat * 4.5 - t * 0.012));
    float mist2 = mrWash(vec2(lon * 5.6 - t * 0.008, lat * 8.0 + mist * 1.4));
    abyssSky += vec3(0.022, 0.088, 0.142) * mist * smoothstep(0.0, 0.42, lat) * (1.0 - smoothstep(0.45, 0.90, lat));
    abyssSky += vec3(0.020, 0.065, 0.105) * smoothstep(0.48, 0.86, mist2) * smoothstep(0.02, 0.35, lat);

    // High-zenith Endfield astronomical calibration ring & delicate silver tracery
    if(lat > 0.22){
        vec2 dome = ray.xz / max(0.24, lat + 0.14);
        float dr = length(dome);
        float da = atan(dome.y, dome.x);
        float rot1 = da + t * 0.042;
        float rot2 = da - t * 0.028;
        float ring1 = mrLine(dr - 0.78, 0.0065) + mrLine(dr - 0.98, 0.0038) * smoothstep(-0.1, 0.45, sin(rot1 * 4.0));
        float ring2 = mrLine(dr - 0.48, 0.0045) * (0.65 + 0.35 * sin(rot2 * 12.0));
        float domeTicks = mrLine(dr - 0.84, 0.025) * smoothstep(0.84, 0.96, sin(rot1 * 36.0)) * 0.55;
        float roseMask = (ring1 + ring2 * 0.75 + domeTicks) * smoothstep(0.24, 0.58, lat) * (0.55 + 0.45 * paper);
        abyssSky += mix(mrIceCyan * 0.65, mrSilver, 0.45) * roseMask * 0.42;
    }

    // Crisp drifting starlight dust
    vec2 starGrid = vec2(lon, lat) * vec2(132.0, 98.0);
    float star = step(0.966, mrHash(floor(starGrid))) * (1.0 - smoothstep(0.0, 0.13, length(fract(starGrid) - 0.5)));
    abyssSky += vec3(0.68, 0.94, 1.0) * star * (0.35 + 0.45 * sin(t * 1.9 + starGrid.x)) * smoothstep(0.03, 0.32, lat);

    // Phase 2 & 3 subtle combat mood accents
    float p2 = clamp(MirageScene.y - 1.0, 0.0, 1.0);
    float p3 = clamp(MirageScene.y - 2.0, 0.0, 1.0);
    abyssSky += vec3(0.055, 0.028, 0.125) * mist * p2 * smoothstep(0.05, 0.62, lat);
    abyssSky += vec3(0.58, 0.24, 0.12) * mrLine(mist - 0.51, 0.006) * p3 * smoothstep(0.08, 0.55, lat) * 0.68;

    // Epilogue gentle silver-white mist recovery
    float epi = clamp(MirageCue.y, 0.0, 1.0);
    abyssSky = mix(abyssSky, mix(vec3(0.14, 0.22, 0.30), mrPaper * 0.80, 0.52), epi * 0.65);

    // Time-freeze crisp ice-cyan tension sheen
    abyssSky += vec3(0.06, 0.16, 0.22) * MirageCue.x * smoothstep(0.0, 0.55, lat);

    // Organic ink-tide sky sweep during Act 2 transition (NOT flat alpha fade!)
    float skyWave = smoothstep(0.0, 1.0, clamp(dark * 1.38 - (1.0 - lat) * 0.28 + (paper - 0.5) * 0.32, 0.0, 1.0));
    float skyBlend = mix(skyWave, dark, smoothstep(0.85, 1.0, dark));
    float skySeam = skyBlend * (1.0 - skyBlend) * 4.0 * smoothstep(0.02, 0.98, dark);

    vec3 col = mix(daySky, abyssSky, skyBlend);
    col += mix(mrDayInk * 0.5, mrIceCyan * 0.28, paper) * skySeam * 0.32;
    vec3 horizCol = mix(mrPaper, mrAbyssHoriz, dark);
    return mix(horizCol, col, smoothstep(-0.02, 0.085, lat));
}

vec3 mrWater(vec2 p, float t){
    float dark = clamp(MirageScene.x, 0.0, 1.0);
    float d = length(p - vec2(0.0, 280.0));
    vec3 V = normalize(-mrRay);
    float fres = pow(clamp(1.0 - max(V.y, 0.0), 0.0, 1.0), 2.8);
    float camDist = length(mrRay);
    // Keep fwidth(d) above both per-fragment exits; fwidth(d - c) == fwidth(d).
    float fwD = fwidth(d);
    vec3 fogCol = mix(mrPaper, mrAbyssHoriz, dark);
    if (camDist >= 148.0) return fogCol;
    // --- Act 1: Rice-Paper Mirror Floor with SEAMLESS, FLOWING WATERCOLOR INK WASH bleeding inward from both sides ---
    vec3 dayFloor = vec3(0.0);
    if (dark < 1.0 || p.y < 235.0) {
        float bankSign = sign(p.x);
        float bankPhase = bankSign * 1.15; // desync left & right banks so they never breathe symmetrically
        float flowA = mrWash(vec2(p.x * 0.20, p.y * 0.34 - t * 0.13) + vec2(sin(t * 0.21 + bankPhase) * 0.20, 0.0));
        float flowB = mrWash(vec2(p.x * 0.32 + flowA * 0.62, p.y * 0.22 + t * 0.08) + vec2(bankPhase, 0.0));
        float slowWave = mix(flowA, flowB, 0.5);
        float paperCloud = mrWash(vec2(p.x * 0.09 + sin(t * 0.12 + p.y * 0.035) * 0.18, p.y * 0.085 - t * 0.055) + slowWave * 0.28);
        float inkTendril = mrWash(vec2(p.x * 0.44 + cos(t * 0.24 + p.y * 0.09 + bankPhase) * 0.24, p.y * 0.24 - t * 0.15) + vec2(paperCloud * 1.45, flowB * 0.72));
        float halfW = mix(7.5, 6.5, smoothstep(178.0, 195.0, p.y));
        float boundary = abs(p.x) - halfW;

        dayFloor = mix(mrPaper, vec3(0.88, 0.93, 0.95), 0.05 + slowWave * 0.09 + paperCloud * 0.07);

        // Continuous seamless watercolor bank: deep slate-ink outside -> feathering smoothly across boundary -> wispy inward tide!
        // ZERO hard ruler line, ZERO detached snake ribbon!
        float tide = sin(t * 0.62 + p.y * 0.14 + bankPhase + flowA * 2.4) * 0.58
                   + sin(t * 1.02 - p.y * 0.24 + flowB * 2.9) * 0.30;
        float edgeReach = halfW - (2.15 + inkTendril * 2.20 + (paperCloud - 0.5) * 1.05 + tide);
        float outerReach = halfW + 2.8 - paperCloud * 1.6;
        // Broad continuous watercolor gradient from outside corridor inward (no gap at boundary!)
        float bankWash = smoothstep(edgeReach, outerReach, abs(p.x));
        float deepBank = smoothstep(halfW - 0.95 + (flowA - 0.5) * 0.9, halfW + 2.4, abs(p.x));
        // Secondary softer misty bleed extending gently further inward
        float mistReach = edgeReach - (1.05 + 0.45 * sin(t * 0.48 + p.y * 0.10 - bankPhase) + flowB * 0.75);
        float innerMist = smoothstep(mistReach, halfW + 0.4, abs(p.x)) * (0.42 + 0.58 * inkTendril);

        vec3 mistTint = vec3(0.73, 0.84, 0.88);
        vec3 washTint = mix(vec3(0.56, 0.72, 0.79), mrDayInk * 1.15, smoothstep(0.28, 0.82, inkTendril));
        vec3 deepTint = mix(mrDayInk * 0.96, vec3(0.32, 0.50, 0.58), paperCloud * 0.65);

        dayFloor = mix(dayFloor, mistTint, clamp(innerMist * 0.26, 0.0, 0.28));
        dayFloor = mix(dayFloor, washTint, clamp(bankWash * (0.28 + 0.24 * slowWave), 0.0, 0.48));
        dayFloor = mix(dayFloor, deepTint, clamp(deepBank * (0.22 + 0.20 * flowA), 0.0, 0.40));

        // Ultra-delicate dissolving painterly edge shimmer (only wakes warmly when player walks close to boundary!)
        float edgeBreath = 0.25 + 0.75 * smoothstep(0.30, 0.78, slowWave);
        float softDatum = exp(-abs(boundary) * 3.8) * 0.09 * edgeBreath;
        float edgeGlow = exp(-abs(boundary) * 1.1) * (0.03 + 0.28 * MirageScene.w);
        dayFloor = mix(dayFloor, mrDayInk, softDatum);
        dayFloor = mix(dayFloor, mrIceCyan * 0.65, edgeGlow);

        // Subtle flowing ink guide path down the center
        float ribbon = abs(p.x + 0.26 * sin(p.y * 0.17 - t * 0.20));
        float track = exp(-abs(ribbon - 0.44) * 14.0) * 0.09 * (0.6 + 0.4 * paperCloud);
        dayFloor = mix(dayFloor, mrDayInk, track);
    }
    if (p.y <= 155.0) return mix(dayFloor, fogCol, smoothstep(54.0, 148.0, camDist));
    // --- Act 3: AAA Obsidian Silver-Ice Mirror Floor with Voronoi Micro-Fractures & Endfield Perimeter Ring ---
    float r1 = mrNoise(p * vec2(0.95, 1.35) + vec2(t * 0.11, -t * 0.18));
    float r2 = mrNoise(p * vec2(2.40, 1.95) - vec2(t * 0.15, t * 0.09));
    float r3 = mrNoise(p * vec2(5.60, 5.00) + vec2(t * 0.22, -t * 0.20));
    float nx = (r1 - 0.5) * 0.08 + (r2 - 0.5) * 0.045 + (r3 - 0.5) * 0.022;
    float nz = (r2 - 0.5) * 0.08 - (r1 - 0.5) * 0.045 + (r3 - 0.5) * 0.022;
    vec3 waterN = normalize(vec3(nx, 1.0, nz));
    vec3 R = reflect(-V, waterN);

    vec3 reflSky = mix(mrAbyssHoriz * 1.18, mrAbyssZenith * 0.85, smoothstep(0.0, 0.55, max(R.y, 0.0)));
    float glint = pow(clamp(dot(waterN, normalize(vec3(0.18, 0.92, 0.34))), 0.0, 1.0), 54.0);
    float microSpark = smoothstep(0.83, 0.96, r2 * 0.5 + r3 * 0.5) * fres;

    vec3 darkFloor = mix(mrAbyssWater, reflSky, 0.36 + 0.50 * fres);
    darkFloor += vec3(0.06, 0.26, 0.38) * glint * (0.45 + 0.55 * fres);
    darkFloor += vec3(0.32, 0.82, 0.96) * microSpark * 0.36;

    // AAA Voronoi Crystalline Frost Micro-Fractures
    float crackFade = 1.0 - smoothstep(14.0, 68.0, camDist);
    float crackGlow = 0.0;
    if(crackFade > 0.01){
        float cLarge = mrIceCrack(p * 0.16);
        float cFine  = mrIceCrack(p * 0.42 + vec2(3.7, -2.1));
        float crackLine1 = 1.0 - smoothstep(0.0, 0.026, cLarge);
        float crackLine2 = (1.0 - smoothstep(0.0, 0.032, cFine)) * 0.55;
        float crackShimmer = 0.45 + 0.55 * sin(p.x * 0.35 + p.y * 0.28 - t * 0.9);
        crackGlow = (crackLine1 + crackLine2) * (0.20 + 0.65 * fres) * crackShimmer * crackFade;
        darkFloor += mix(mrSilver, mrIceCyan, 0.55) * crackGlow * 0.42;
    }

    float deepInk = mrWash(p * 0.055 + vec2(0.0, -t * 0.022));
    darkFloor = mix(darkFloor, vec3(0.008, 0.020, 0.042), smoothstep(0.36, 0.76, deepInk) * 0.36);

    // Endfield Precision Circular Perimeter Calibration Ring (NO transition floor ticks!)
    if (dark > 0.001 && abs(d - 47.0) < 2.5 + fwD * 2.0) {
        float ang = atan(p.y - 280.0, p.x);
        float outerRing = mrLineFw(d - 47.6, 0.075, fwD) * 0.72 + mrLineFw(d - 46.1, 0.024, fwD) * 0.35;
        float fineTicks = mrLineFw(d - 46.85, 0.48, fwD) * smoothstep(0.84, 0.95, sin(ang * 36.0)) * 0.34;
        float majorTicks = mrLineFw(d - 46.65, 0.95, fwD) * smoothstep(0.96, 0.995, sin(ang * 6.0)) * 0.48;
        darkFloor += mix(mrIceCyan, mrSilver, 0.42) * (outerRing + fineTicks + majorTicks) * dark;
    }
    darkFloor += mrIceCyan * exp(-abs(d - 47.8) * 0.95) * (0.14 + 0.48 * MirageScene.w) * dark;

    // Gentle center guiding silver-cyan stream through Act 2 corridor (NO rectangular corrTicks!)
    float corrMask = smoothstep(176.0, 194.0, p.y) * (1.0 - smoothstep(232.0, 248.0, p.y));
    if(corrMask > 0.01){
        float guideCenter = exp(-abs(p.x) * 2.4) * corrMask;
        float guideWave = 0.55 + 0.45 * sin(p.y * 0.38 - t * 2.6);
        darkFloor += mix(mrIceCyan, mrSilver, 0.48) * guideCenter * guideWave * 0.36;
    }

    // Epilogue gentle brightening
    darkFloor = mix(darkFloor, vec3(0.14, 0.22, 0.30), clamp(MirageCue.y, 0.0, 1.0) * 0.48);

    // --- ORGANIC INK-TIDE & FROST-CRYSTALLIZATION TRANSITION FRONT (replaces flat alpha mix!) ---
    float tideNoise = (mrWash(p * 0.072) - 0.5) * 22.0 + (mrWash(p * 0.20) - 0.5) * 8.0;
    float spatialDark = smoothstep(176.0, 232.0, p.y + tideNoise);
    float floorBlend = mix(spatialDark, 1.0, smoothstep(0.88, 1.0, dark));
    floorBlend = mix(0.0, floorBlend, smoothstep(0.0, 0.12, smoothstep(155.0, 235.0, p.y)));
    float frontSeam = floorBlend * (1.0 - floorBlend) * 4.0;

    vec3 col = mix(dayFloor, darkFloor, floorBlend);
    // Luminous ice-cyan frost crystallization edge along the advancing dark-ink front!
    col = mix(col, mrDayInk * 0.65, frontSeam * 0.35);
    col += mrIceCyan * frontSeam * (0.20 + crackGlow * 1.45);

    return mix(col, fogCol, smoothstep(54.0, 148.0, camDist));
}

void main(){
    float t = MirageEye.w;
    float kind = mrKind.x;
    vec3 col = mrPigment.rgb;
    float a = mrPigment.a;

    if(kind < 0.5){
        // 0: SKY
        col = mrSky(normalize(mrRay), t);
    } else if(kind < 1.5){
        // 1: WATER / OBSIDIAN SILVER-ICE FLOOR
        col = mrWater(mrWorld.xz, t);
    } else if(kind < 2.5){
        // 2: WATERCOLOR INK FIGURE BODY
        vec3 N = normalize(mrNormal);
        vec3 V = normalize(-mrRay);
        float ndotv = abs(dot(N, V));
        float rim = pow(clamp(1.0 - ndotv, 0.0, 1.0), 1.35);
        float wash = mrWash(mrWorld.xy * 1.8 + vec2(mrWorld.z * 0.65, -t * 0.04));
        float vertical = smoothstep(0.0, 1.75, mrWorld.y);
        vec3 lightTint = mix(mrPaper, col, 0.34 + 0.16 * wash + 0.12 * vertical);
        vec3 deepInk = mix(col * 0.85, col * 0.46, rim);
        col = mix(lightTint, deepInk, smoothstep(0.08, 0.86, rim) * 0.82 + 0.18 * (1.0 - wash));
        float ankleFade = smoothstep(-0.02, 0.34, mrWorld.y);
        a *= mix(0.76, 0.96, rim) * mix(0.42, 1.0, ankleFade);
    } else if(kind < 3.5){
        // 3: MIRROR REFLECTION of ink silhouettes (bright paper wash in Act 1, fluid ink dispersion on dark mirror in Act 3!)
        float dark = clamp(MirageScene.x, 0.0, 1.0);
        float depth = abs(mrWorld.y);
        vec3 N = normalize(mrNormal);
        vec3 V = normalize(-mrRay);
        float rim = pow(clamp(1.0 - abs(dot(N, V)), 0.0, 1.0), 1.45);
        float w1 = mrWash(vec2(mrWorld.x * 2.2, depth * 5.2) - vec2(0.0, t * 0.34));
        float w2 = mrWash(vec2(mrWorld.x * 4.8 + w1 * 1.15, depth * 8.4) + vec2(t * 0.14, -t * 0.22));
        float inkSmoke = mix(w1, w2, 0.45);

        vec3 dayCol = mix(mrPaper, col, 0.46);
        vec3 darkHeart = mix(mrAbyssWater * 0.90, col * 0.52, 0.55 + 0.35 * inkSmoke);
        vec3 darkRim   = mix(col * 1.18, mix(mrSilver, mrIceCyan, 0.48), 0.36);
        vec3 darkCol   = mix(darkHeart, darkRim, smoothstep(0.18, 0.88, rim) * 0.85 + 0.15 * w2);

        col = mix(dayCol, darkCol, dark);
        float distFade = 1.0 - smoothstep(0.10, 2.25, depth + (inkSmoke - 0.5) * 0.48 * dark);
        float dayAlpha  = distFade * 0.36 * (0.72 + 0.28 * w1);
        float darkAlpha = distFade * mix(0.44, 0.70, rim) * (0.62 + 0.38 * inkSmoke);
        a *= mix(dayAlpha, darkAlpha, dark);
    } else if(kind < 4.5){
        // 4: LIGHT / GEOMETRIC ACCENTS
        col *= mrKind.y;
    } else if(kind < 5.5){
        // 5: TOP of porcelain debris shard
        col = mix(mrPaper, mrIceCyan, 0.20 + 0.15 * sin(t * 2.0 + MirageShard.z));
    } else if(kind < 6.5){
        // 6: EDGE of porcelain debris shard
        float vein = mrWash(mrWorld.xy * 4.5 + mrWorld.z * 2.8 + MirageShard.z);
        col = mix(vec3(0.88, 0.95, 0.98), vec3(0.06, 0.15, 0.24), smoothstep(0.32, 0.72, vein));
        col += mrLine(vein - 0.50, 0.022) * mrIceCyan;
        col += mrLine(vein - 0.60, 0.012) * mrBrass * MirageShard.w;
    } else if(kind < 7.5){
        // 7: PORTAL_INK — Minimalist Watercolor Ink Rift (Plan B: pure organic ink wash tear, ZERO pixel blocks, ZERO atan seam!)
        vec2 uv = mrNormal.xy; // local [-1, 1] x [-1, 1]
        float isCoreLayer = smoothstep(0.3, 0.7, mrKind.y);
        vec2 ell = uv * vec2(1.42, 0.98);
        float dist = length(ell);
        float swAng = t * 0.18 - dist * 1.35;
        float cs = cos(swAng), sn = sin(swAng);
        vec2 swUv = mat2(cs, -sn, sn, cs) * ell;
        float w1 = mrWash(swUv * 2.4 + vec2(0.0, -t * 0.14));
        float w2 = mrWash(ell * 4.6 + vec2(w1 * 1.35, -t * 0.22));
        float w3 = mrWash(ell * 8.2 - vec2(w2 * 0.95, t * 0.16));
        float rWarp = dist + (w1 - 0.5) * 0.34 + (w2 - 0.5) * 0.15 + (w3 - 0.5) * 0.06;

        float inside = 1.0 - smoothstep(0.28, 0.78, rWarp);
        float washBleed = (1.0 - smoothstep(0.42, 1.04, rWarp)) * smoothstep(0.14, 0.72, rWarp);
        float wetRim = exp(-abs(rWarp - 0.64) * 7.8) * (0.55 + 0.45 * w2) * (1.0 - smoothstep(0.82, 1.02, dist));
        float outerVeil = (1.0 - smoothstep(0.15, 0.98, dist + (w1 - 0.5) * 0.38)) * (0.45 + 0.55 * w2);

        vec3 abyssHeart = mix(vec3(0.006, 0.014, 0.032), vec3(0.06, 0.22, 0.34), w1 * w2 * 1.35);
        vec3 inkMistCol = mix(vec3(0.10, 0.32, 0.46), mix(mrSilver, mrIceCyan, 0.62), smoothstep(0.25, 0.85, w2));
        vec3 coreCol = abyssHeart + inkMistCol * (wetRim * 0.62 + washBleed * 0.28)
                     + mrIceCyan * inside * (1.0 - smoothstep(0.0, 0.55, dist)) * 0.08;
        float coreA = clamp(inside * 0.92 + washBleed * 0.52 + wetRim * 0.48, 0.0, 1.0);

        vec3 veilCol = mix(vec3(0.06, 0.20, 0.32), inkMistCol, 0.55);
        float veilA = outerVeil * 0.34;

        col = mix(veilCol, coreCol, isCoreLayer);
        a *= mix(veilA, coreA, isCoreLayer);
    } else if(kind < 8.5){
        // 8: BILLBOARDED WATERCOLOR INK BLOOM (paper-washed in Act 1, rich indigo-cyan ink splash in Act 3!)
        float dark = clamp(MirageScene.x, 0.0, 1.0);
        vec2 uv = mrNormal.xy;
        float seed = mrKind.y;
        float r = length(uv * vec2(0.95, 1.04));
        float n1 = mrWash(uv * 2.2 + vec2(seed * 7.3, t * 0.04));
        float n2 = mrWash(uv * 4.8 - vec2(t * 0.03, seed * 4.1));
        float edge = r + (n1 - 0.5) * 0.48 + (n2 - 0.5) * 0.22;
        float body = 1.0 - smoothstep(0.14, 0.88, edge);
        float wetRim = smoothstep(0.46, 0.74, edge) * (1.0 - smoothstep(0.74, 0.92, edge));

        vec3 dayCol  = mix(mix(mrPaper, col, 0.52), col * 0.72, wetRim * 0.75);
        vec3 darkBody = mix(mrAbyssWater * 0.65, col * 0.88, 0.68);
        vec3 darkRim  = mix(col * 1.18, mix(mrSilver, mrIceCyan, 0.45), 0.34);
        vec3 darkCol  = mix(darkBody, darkRim, clamp(wetRim * 0.88, 0.0, 1.0));

        col = mix(dayCol, darkCol, dark);
        float dayA  = body * 0.44 + wetRim * 0.26;
        float darkA = body * 0.56 + wetRim * 0.42;
        a *= mix(dayA, darkA, dark);
    } else if(kind < 9.5){
        // 9: INVERTED-HULL CALLIGRAPHIC BRUSHSTROKE OUTLINE
        float brush = mrWash(mrWorld.xy * 3.8 + vec2(mrWorld.z * 1.9, -t * 0.05));
        col = col * mix(0.32, 0.52, brush);
        float ankleFade = smoothstep(-0.02, 0.32, mrWorld.y);
        a *= (0.72 + 0.26 * brush) * mix(0.30, 1.0, ankleFade);
    } else if(kind < 10.5){
        // 10: FLOOR WATERCOLOR INK PUDDLE / RING ("墨圈", identical in Act 1, luminous ink-water ring in Act 3!)
        float dark = clamp(MirageScene.x, 0.0, 1.0);
        vec2 uv = mrNormal.xy;
        float seed = mrKind.y;
        float r = length(uv);
        float n1 = mrWash(uv * 2.6 + vec2(seed * 5.7, t * 0.06));
        float n2 = mrWash(uv * 5.4 - vec2(t * 0.05, seed * 3.1));
        float blot = r + (n1 - 0.5) * 0.38 + (n2 - 0.5) * 0.15;
        float pool = 1.0 - smoothstep(0.15, 0.85, blot);
        float wetEdge = smoothstep(0.52, 0.78, blot) * (1.0 - smoothstep(0.78, 0.94, blot));
        float pulse = fract(t * 0.28 + seed * 0.37);
        float ring = smoothstep(0.08, 0.0, abs(blot - (0.18 + 0.68 * pulse))) * sin(pulse * 3.14159);

        vec3 dayCol = mix(mix(mrPaper, col, 0.55), col * 0.70, wetEdge * 0.8 + ring * 0.5);
        vec3 darkPoolCol = mix(mrAbyssWater * 0.75, col * 0.72, 0.62);
        vec3 darkEdgeCol = mix(col * 1.12, mix(mrSilver, mrIceCyan, 0.45), 0.35);
        vec3 darkCol = mix(darkPoolCol, darkEdgeCol, clamp(wetEdge * 0.85 + ring * 0.78, 0.0, 1.0));

        col = mix(dayCol, darkCol, dark);
        float dayA  = pool * 0.36 + wetEdge * 0.28 + ring * 0.34;
        float darkA = pool * 0.34 + wetEdge * 0.42 + ring * 0.48;
        a *= mix(dayA, darkA, dark);
    } else if(kind < 11.5){
        // 11: UNHINGED GLITCH INK (Scene 5)
        float band = floor(mrWorld.y * 13.0 + floor(t * 16.0) * 1.7);
        float burst = step(0.68, mrHash(vec2(band, floor(t * 14.0))));
        float scan = 0.5 + 0.5 * sin(mrWorld.y * 65.0 + t * 42.0);
        float tear = mrHash(vec2(floor(mrWorld.x * 8.0), band + floor(t * 20.0)));
        if(burst > 0.5 && tear > 0.78) discard;
        vec3 glitchCol = mix(col, vec3(0.05, 0.95, 1.0), burst * step(0.45, tear));
        glitchCol = mix(glitchCol, vec3(0.98, 0.16, 0.58), burst * step(0.72, mrHash(vec2(band, floor(t * 19.0)))));
        col = mix(glitchCol * (0.65 + 0.35 * scan), mrPaper, 0.15 * (1.0 - burst));
        a *= mix(0.82, 1.0, burst) * smoothstep(-0.02, 0.20, mrWorld.y);
    } else if(kind < 12.5){
        // 12: SOFT RADIAL BOKEH MOTE
        vec2 uv = mrNormal.xy;
        float r = length(uv);
        float soft = exp(-r * r * 3.8) * (1.0 - smoothstep(0.65, 1.0, r));
        a *= soft;
    } else if(kind < 13.5){
        // 13: AAA PRISMATIC SILVER-ICE & OBSIDIAN-INK CRYSTAL SHARDS
        vec3 N = normalize(mrNormal);
        vec3 V = normalize(-mrRay);
        float ndotv = abs(dot(N, V));
        float fresnel = pow(clamp(1.0 - ndotv, 0.0, 1.0), 2.1);
        vec3 L = normalize(vec3(0.35, 0.85, -0.40));
        vec3 H = normalize(L + V);
        float spec = pow(clamp(abs(dot(N, H)), 0.0, 1.0), 36.0);
        float isObsidian = step(0.5, mrKind.y);
        vec3 iceBase = mix(col * 0.85, mrSilver, 0.55);
        vec3 obsBase = vec3(0.03, 0.055, 0.095);
        vec3 baseCol = mix(iceBase, obsBase, isObsidian);
        vec3 rimCol = mix(mrIceCyan, vec3(0.96, 0.99, 1.0), 0.40 * (1.0 - isObsidian));
        col = mix(baseCol, rimCol, clamp(fresnel * 1.15, 0.0, 1.0)) + vec3(0.85, 0.97, 1.0) * spec * 0.95;
        float baseAlpha = mix(0.28, 0.80, isObsidian);
        a *= clamp(baseAlpha + fresnel * 0.68 + spec * 0.35, 0.0, 0.98);
    } else {
        // 14: KINETIC DIAGONAL WIND-SWEPT ICE/INK STREAK
        vec2 uv = mrNormal.xy;
        float along = 1.0 - smoothstep(0.0, 1.0, abs(uv.x));
        float across = exp(-uv.y * uv.y * 5.2) * (1.0 - smoothstep(0.7, 1.0, abs(uv.y)));
        a *= along * across;
    }

    if(a < 0.004) discard;
    fragColor = vec4(col, a);
}

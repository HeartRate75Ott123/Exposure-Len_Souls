#version 150

uniform float RcbTime;
uniform float RcbAspect;
uniform float RcbProgress;
uniform float RcbMode;     // 0.0 = Power Strike (力击), 1.0 = Swift Strike (迅击)
uniform float RcbPerfect;  // 0..1 active inside perfect window
uniform float RcbFlash;    // 0..1 blade-sweep burst when entering perfect window
uniform float RcbStamina;  // 0..1 stamina ratio
uniform float RcbAlpha;    // 0..1 fade in/out

in vec2 vRcbUv;
in vec4 vRcbColor;
out vec4 fragColor;

float rcbHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float rcbVNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = rcbHash21(i);
    float b = rcbHash21(i + vec2(1.0, 0.0));
    float c = rcbHash21(i + vec2(0.0, 1.0));
    float d = rcbHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float rcbFbm(vec2 p) {
    float sum = 0.0;
    float amp = 0.52;
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    for (int i = 0; i < 3; i++) {
        sum += amp * rcbVNoise(p);
        p = rot * p * 2.08 + vec2(1.7, 3.1);
        amp *= 0.48;
    }
    return sum;
}

float rcbSdfParallelogram(vec2 p, float halfW, float halfH, float skew) {
    float sx = p.x + p.y * skew;
    vec2 q = abs(vec2(sx, p.y)) - vec2(halfW, halfH);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
}

// Diamond rim notch (Wenjing BossBar inspired marker)
float rcbRimNotch(vec2 p, float nx, float ny, float r) {
    vec2 q = abs(vec2(p.x - nx, p.y - ny));
    return q.x + q.y - r;
}

void main() {
    float aspect = max(2.0, RcbAspect);
    vec2 uv = vRcbUv;
    vec2 p = vec2((uv.x - 0.5) * aspect, (uv.y - 0.5));

    // Layout inside quad (y in [-0.5, 0.5]):
    // Main charge bar occupies y in [-0.34, 0.22], stamina micro-rail occupies y in [0.30, 0.44]
    float skew = -0.34;
    float barCenterY = -0.06;
    float barHalfH = 0.28;
    float barHalfW = aspect * 0.465;

    vec2 bp = vec2(p.x, p.y - barCenterY);
    float barDist = rcbSdfParallelogram(bp, barHalfW, barHalfH, skew);

    // Normalized coordinate along slanted bar [0..1]
    float sx = (bp.x + bp.y * skew) / max(0.01, barHalfW * 2.0) + 0.5;
    float sy = bp.y / max(0.01, barHalfH * 2.0) + 0.5;

    float aa = max(0.015, fwidth(barDist));
    float barMask = 1.0 - smoothstep(-aa, aa, barDist);

    // Stamina thin industrial rail right beneath main bar
    vec2 sp = vec2(p.x + 0.14, p.y - 0.36);
    float stamDist = rcbSdfParallelogram(sp, barHalfW * 0.96, 0.075, skew);
    float stamMask = 1.0 - smoothstep(-aa, aa, stamDist);
    float stamSx = (sp.x + sp.y * skew) / max(0.01, barHalfW * 1.92) + 0.5;

    if (barMask < 0.005 && stamMask < 0.005) discard;

    float isSwift = clamp(RcbMode, 0.0, 1.0);
    float prog = clamp(RcbProgress, 0.0, 1.0);
    float perf = clamp(RcbPerfect, 0.0, 1.0)*(1.0-isSwift);
    float flash = clamp(RcbFlash, 0.0, 1.0);

    // --- Background: Endfield heavy graphite + rice-paper ink grain + diagonal hazard micro-stripes ---
    float grain = rcbFbm(vec2(sx * 14.0, sy * 4.5) + vec2(RcbTime * 0.10, 0.0));
    float inkWarp = rcbFbm(vec2(sx * 7.5 - RcbTime * 0.45, sy * 3.2 + sin(RcbTime * 0.6) * 0.25));
    float stripe = step(0.55, fract((sx * 24.0 + sy * 1.35) - RcbTime * 0.15));
    float paperTooth = (rcbHash21(floor(uv * vec2(aspect * 36.0, 36.0))) - 0.5) * 0.035;

    vec3 bgCol = mix(vec3(0.045, 0.056, 0.078), vec3(0.082, 0.098, 0.128), grain * 0.65);
    bgCol += vec3(0.018, 0.022, 0.030) * stripe;
    bgCol += vec3(paperTooth);

    // Zone markers before filling
    float zoneGlow = 0.0;
    vec3 zoneTint = vec3(1.0);
    float notchMask = 0.0;

    if (isSwift < 0.5) {
        // Power Strike perfect window: [0.55/1.15 .. 0.90/1.15] = [0.4783 .. 0.7826]
        float inZone = smoothstep(0.474, 0.482, sx) * (1.0 - smoothstep(0.779, 0.787, sx));
        float diagGold = step(0.50, fract(sx * 32.0 + sy * 1.6 - RcbTime * 0.35));
        zoneTint = mix(vec3(0.86, 0.67, 0.22), vec3(1.0, 0.90, 0.56), 0.35 + 0.65 * perf);
        bgCol = mix(bgCol, bgCol + zoneTint * (0.14 + 0.10 * diagGold + 0.14 * perf), inZone);
        zoneGlow = inZone * (0.28 + 0.45 * perf);

        // Crisp vertical gold zone hairlines
        float edgeL = exp(-pow(abs(sx - 0.4783) * 180.0, 1.4));
        float edgeR = exp(-pow(abs(sx - 0.7826) * 180.0, 1.4));
        bgCol += zoneTint * (edgeL + edgeR) * (0.55 + 0.45 * perf);

        // Wenjing-style diamond notches on top and bottom edges marking perfect band
        float nTopL = 1.0 - smoothstep(-0.01, 0.02, rcbRimNotch(bp, (0.4783 - 0.5) * barHalfW * 2.0 + barHalfH * skew, -barHalfH, 0.095));
        float nTopR = 1.0 - smoothstep(-0.01, 0.02, rcbRimNotch(bp, (0.7826 - 0.5) * barHalfW * 2.0 + barHalfH * skew, -barHalfH, 0.095));
        notchMask = clamp(nTopL + nTopR, 0.0, 1.0);
    } else {
        // Swift Strike 3-tier speed zones: ramp [0..0.233], peak +75% [0.233..0.833], falloff [0.833..1.0]
        float inPeak = smoothstep(0.229, 0.237, sx) * (1.0 - smoothstep(0.829, 0.837, sx));
        float streak = step(0.62, fract(sx * 28.0 - RcbTime * 0.9 + sy * 0.8));
        zoneTint = vec3(0.26, 0.88, 0.96);
        bgCol += zoneTint * inPeak * (0.09 + 0.08 * streak);

        float tL = exp(-pow(abs(sx - 0.2333) * 180.0, 1.4));
        float tR = exp(-pow(abs(sx - 0.8333) * 180.0, 1.4));
        bgCol += vec3(0.55, 0.94, 1.0) * (tL + tR) * 0.50;
    }

    // --- Active fluid fill with Wenjing ink wet-edge + diagonal brushed streaks ---
    float edgeWave = (inkWarp - 0.5) * 0.026;
    float fillFront = prog + edgeWave * (prog > 0.01 ? 1.0 : 0.0);
    float fillMask = 1.0 - smoothstep(fillFront - 0.012, fillFront + 0.008, sx);
    float crest = exp(-pow(abs(sx - prog) * 42.0, 1.5)) * smoothstep(0.0, 0.04, prog);
    float brush = rcbFbm(vec2(sx * 20.0 - RcbTime * (isSwift > 0.5 ? 2.6 : 1.1), sy * 1.8));
    float wetEdge = smoothstep(0.28, 0.72, inkWarp);

    vec3 powerRamp = mix(vec3(0.22, 0.44, 0.72), vec3(0.72, 0.86, 0.98), clamp(sx * 1.4, 0.0, 1.0));
    vec3 powerPerfect = mix(vec3(0.88, 0.65, 0.16), vec3(1.0, 0.95, 0.72), 0.55 + 0.45 * brush);
    vec3 powerOver = mix(vec3(0.68, 0.34, 0.12), vec3(0.92, 0.62, 0.24), brush * 0.7);
    vec3 pFill = mix(mix(powerRamp, powerOver, smoothstep(0.783, 0.85, prog)), powerPerfect, perf);

    vec3 swiftFill = mix(vec3(0.08, 0.46, 0.62), vec3(0.42, 0.95, 1.0), clamp(0.35 + brush * 0.65, 0.0, 1.0));
    vec3 fillCol = mix(pFill, swiftFill, isSwift);
    fillCol += vec3(0.22, 0.26, 0.30) * wetEdge * 0.30;

    // Bright leading edge blade sheen
    vec3 crestCol = mix(mix(vec3(0.85, 0.95, 1.0), vec3(1.0, 0.96, 0.78), perf), vec3(0.80, 1.0, 1.0), isSwift);
    vec3 barCol = mix(bgCol, fillCol, fillMask);
    barCol += crestCol * crest * (0.75 + 0.55 * max(perf, isSwift * 0.4));

    // Perfect-window entry sweep flash
    if (flash > 0.005) {
        float sweepX = 0.84 - flash * 0.41;
        float sweepBand = exp(-pow(abs(sx - sweepX) * 18.0, 2.0));
        barCol += vec3(1.0, 0.94, 0.68) * (sweepBand * 0.78 + 0.08) * flash;
    }

    // Luminous meniscus and inner bevel; keep the timing marks visible over a filled rail.
    float lens = exp2(-abs(sy-0.33)*8.0);
    float filaments = smoothstep(0.57,0.80,brush+0.13*sin(sy*22.0+sx*6.0-RcbTime*5.0));
    barCol *= 0.73+0.23*smoothstep(0.0,0.22,sy)+0.12*lens;
    barCol += crestCol*(0.17*lens+0.18*filaments)*fillMask;
    barCol += zoneTint*zoneGlow*0.16;
    if (isSwift < 0.5) {
        float boundary = min(abs(sx-0.4783),abs(sx-0.7826));
        float approach = smoothstep(0.34,0.4783,prog)*(1.0-smoothstep(0.78,0.85,prog));
        barCol += zoneTint*exp2(-boundary*135.0)*(0.32+0.51*approach);
    }

    // Crisp industrial bevel border (brightens on perfect/flash)
    float border = smoothstep(-aa * 2.2 - 0.025, -aa * 0.4, barDist);
    vec3 rimCol = mix(
        mix(vec3(0.42, 0.50, 0.62), vec3(1.0, 0.88, 0.52), max(perf, flash * 0.8)),
        vec3(0.48, 0.92, 1.0),
        isSwift
    );
    barCol = mix(barCol, rimCol, border * 0.88);
    barCol = mix(barCol, vec3(1.0, 0.94, 0.70), notchMask * 0.92);
    // Subtle dark base vignette for Endfield heavy contrast
    barCol *= 0.88 + 0.12 * (1.0 - abs(sy - 0.5) * 1.6);

    float barAlpha = barMask * (0.94 + 0.06 * fillMask);

    // --- Stamina rail ---
    float stamRatio = clamp(RcbStamina, 0.0, 1.0);
    float stamFill = 1.0 - smoothstep(stamRatio - 0.01, stamRatio + 0.01, stamSx);
    vec3 stamTrack = vec3(0.05, 0.06, 0.08);
    vec3 stamGood = vec3(0.32, 0.86, 0.56);
    vec3 stamLow = vec3(0.95, 0.28, 0.30);
    float lowMix = 1.0 - smoothstep(0.18, 0.32, stamRatio);
    vec3 stamCol = mix(stamTrack, mix(stamGood, stamLow, lowMix), stamFill);
    // Micro segment ticks every 20%
    float segGap = step(0.96, fract(stamSx * 5.0));
    stamCol = mix(stamCol, stamTrack, segGap * 0.55);

    float outA = max(barAlpha, stamMask * 0.88) * clamp(RcbAlpha, 0.0, 1.0);
    vec3 outCol = stamMask > barMask ? stamCol : barCol;
    if (barMask > 0.01 && stamMask > 0.01) {
        outCol = mix(stamCol, barCol, barMask);
    }

    fragColor = vec4(clamp(outCol, 0.0, 1.0), outA);
}

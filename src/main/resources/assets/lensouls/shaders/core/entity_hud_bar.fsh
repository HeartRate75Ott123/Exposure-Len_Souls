#version 150

// 0 = health, 1..3 = normal to immune poise. Break light is independent of fill.
in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float HudTime;
uniform float HudFillRatio;
uniform float HudGhostRatio;
uniform float HudBarMode;
uniform float HudHurtFlash;
uniform vec2 HudBarSize;
uniform float HudAlpha;
uniform float HudEmptyAge;
uniform float HudRim;

float hudHash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float hudNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hudHash21(i), hudHash21(i + vec2(1.0, 0.0)), f.x),
        mix(hudHash21(i + vec2(0.0, 1.0)), hudHash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void main() {
    float x = vUV.x, y = vUV.y;
    float t = HudTime * 0.72;
    float px = fwidth(x);
    float h = HudBarSize.y;
    float u = x * HudBarSize.x / h;
    bool hp = HudBarMode < 0.5;
    float immunity = clamp((HudBarMode - 1.0) * 0.5, 0.0, 1.0);
    float live = smoothstep(0.0, 0.035, min(HudFillRatio, 1.0 - HudFillRatio));
    float front = HudFillRatio + live * sin(6.7*y - 3.6*t) * 0.065*h/HudBarSize.x;
    float kick = sin((1.0-HudHurtFlash)*9.42)*HudHurtFlash*HudHurtFlash;
    if (hp) front = clamp(front + kick*live*0.14*h/HudBarSize.x, 0.0, 1.0);
    float fill = 1.0 - smoothstep(front - 0.5*px, front + 0.5*px, x);
    float trail = 1.0 - smoothstep(HudGhostRatio - 0.5*px, HudGhostRatio + 0.5*px, x);
    vec3 bed = vec3(0.038,0.050,0.068);
    vec3 echo = hp ? vec3(0.83,0.43,0.34) : vec3(0.42,0.76,0.97);
    vec3 col = mix(bed, echo, trail);
    float drift = hudNoise2(vec2(u * 0.78 - t * 0.68, y * 1.6));
    float flow = hudNoise2(vec2(u * 1.15 + 0.45*t, y * 2.1 + drift));
    float crest = y - 0.48 - 0.17*sin(u*1.8 - 2.0*t) - 0.42*(drift-0.5);
    crest += kick*0.14*sin(3.8*u + HudHurtFlash*9.0);
    float ribbon = exp(-crest * crest * 44.0);
    float shade = clamp(0.12 + 0.48*drift + 0.27*flow + 0.23*ribbon, 0.0, 1.0);
    vec3 deep = hp ? vec3(0.36,0.012,0.065) : vec3(0.013,0.14,0.46);
    vec3 bright = hp ? vec3(1.0,0.105,0.19) : vec3(0.02,0.69,1.0);
    vec3 liquid = mix(deep, bright, shade);
    liquid += (hp ? vec3(0.24,0.13,0.085) : vec3(0.15,0.26,0.25)) * ribbon;
    liquid += live * exp(-abs(front-x)/px*0.48) * 0.35;
    col = mix(col, liquid, fill);
    if (immunity > 0.0) {
        float sheen = pow(0.5+0.5*cos(6.283*(x - t*0.42 + y*0.055)), 8.0);
        vec3 violet = mix(vec3(0.24,0.048,0.48), vec3(0.68,0.31,1.0), shade);
        violet += vec3(0.20,0.16,0.22) * (0.6*ribbon + 0.4*sheen);
        col = mix(col, mix(bed, violet, fill), immunity);
    }
    float flash = hp ? HudHurtFlash : HudHurtFlash * fill;
    col = mix(col, vec3(1.0,0.94,0.89), flash * mix(0.35, 0.12, immunity));
    if (!hp && HudFillRatio <= 0.0) col = bed;
    // Keep the number and the centre of the empty track free of red light.
    float py = fwidth(y);
    if (!hp && HudRim > 0.0) {
        float age = max(HudEmptyAge, 0.0);
        float pulse = 0.5 - 0.5*cos(age * 3.92699082);
        float hit = 0.82 * exp(-age*18.0);
        float ends = smoothstep(0.24, 0.49, abs(x-0.5));
        float distancePx = min(min(x,1.0-x)/px,min(y,1.0-y)/py);
        float glow = exp(-distancePx/1.9) * ends * (0.47+0.65*pulse+hit);
        col += vec3(1.0,0.15,0.085) * glow * HudRim;
    }
    float cavity = smoothstep(0.0,0.23,y) * (1.0-smoothstep(0.81,1.0,y));
    fragColor = vec4(col * (0.68 + 0.32*cavity), HudAlpha * vColor.a);
}

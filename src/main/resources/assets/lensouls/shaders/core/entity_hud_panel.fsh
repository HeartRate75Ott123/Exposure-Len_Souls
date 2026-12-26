#version 150
in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;
uniform vec2 HudPanelSize;
uniform float HudChamfer;
uniform float HudAlpha;
uniform float HudFocus;

// Six overlapping leaves. The low contrast seam is anchored to the housing.
float hudIris(vec2 q, float aa) {
    float r = length(q) * (1.0 - 0.085 * HudFocus);
    float angle = atan(q.y, q.x + 0.00001);
    float phase = mod(angle + 0.35 + 0.18 * HudFocus, 1.04719755);
    vec2 blade = vec2(cos(phase), sin(phase)) * r;
    float seam = blade.y - 0.28 * blade.x - 0.19;
    float shade = 0.053 * exp(-abs(seam) * 3.4) * sign(seam)
                - 0.042 * (1.0 - smoothstep(0.0, aa * 1.6, abs(seam)));
    return (0.019 + shade) * smoothstep(0.32, 0.42, r) * (1.0 - smoothstep(0.92, 1.24, r));
}

void main() {
    vec2 p = vUV * HudPanelSize;
    vec2 side = min(p, HudPanelSize - p);
    float px = max(fwidth(p.x), 0.0001);
    float corner = (HudPanelSize.x - p.x + p.y - HudChamfer) * 0.707107;
    float d = min(min(side.x, side.y), corner) / px;
    float coverage = smoothstep(-0.5, 0.5, d);
    float line = 1.0 - smoothstep(0.5, 1.5, d);
    bool mainPanel = HudChamfer > 0.0;
    vec3 base = mix(vec3(0.132,0.153,0.176), vec3(0.068,0.082,0.102), vUV.y);
    if (mainPanel) {
        vec2 q = (p - HudPanelSize * vec2(0.945,0.46)) / HudPanelSize.y;
        base += hudIris(q, px / HudPanelSize.y);
    } else {
        base *= 0.71;
    }
    vec2 grain = floor(p / px);
    base += (fract(52.982 * fract(dot(grain, vec2(0.06711,0.00584)))) - 0.5) * 0.018;
    vec3 rim = mix(vec3(0.67,0.72,0.76),vec3(0.34,0.39,0.44), vUV.y);
    vec3 col = mix(base, rim, line * (mainPanel ? 0.88 : 0.36));
    fragColor = vec4(col, coverage * HudAlpha * vColor.a * (mainPanel ? 0.94 : 0.87));
}

#version 150

in vec2 vUV;
in vec4 vColor;
in float vAge;
in float vVariant;
out vec4 fragColor;

// Along the strip: 0..1 for the split brushstroke, 2..3 for detached embers.
void main() {
    bool ember = vUV.x > 1.5;
    float u = clamp(vUV.x - (ember ? 2.0 : 0.0), 0.0, 1.0);
    float v = vUV.y;
    float edge = clamp(fwidth(v) * 0.55, 0.025, 0.32);
    float taper = 4.0 * u * (1.0 - u);
    float feather = 0.085;
    float sd;
    if (ember) {
        sd = abs(v) - 0.31 * taper * taper;
    } else {
        // The tip climbs ahead of the trailing hook. Erosion follows the bright front.
        float erode = smoothstep(0.23, 0.435, vAge);
        float tip = 0.12 + 0.88 * smoothstep(0.0, 0.235, vAge);
        float tail = 0.62 * smoothstep(0.23, 0.485, vAge);
        float p = (u - tail) / (tip - tail);
        float wave = 19.0 * p - 11.0 * vAge + vVariant * 2.1;
        float axis = v - 0.10 * sin(7.0 * p + 6.0 * vAge) - 0.04 * sin(wave);
        float shoulder = smoothstep(0.03, 0.56, p) * (1.0 - smoothstep(0.64, 0.99, p));
        float ragged = 0.062 * sin(wave) + 0.028 * sin(2.7 * wave + v * 3.0);
        float width = (0.044 + 0.43 * shoulder + ragged * shoulder) * (1.0 - 0.59 * erode);
        sd = abs(axis) - width * smoothstep(0.0, 0.16, p);
        // A soft outer shoulder and a sharper leading edge. Keep the fork and cuts crisp.
        float outside = smoothstep(-0.18, 0.12, sd);
        feather = (0.04 + 0.19 * smoothstep(-0.38, 0.32, axis) + 0.11 * erode)
                  * shoulder * outside;
        // Split only the hooked end. Asymmetric bites shear the crest into pointed tongues.
        float fork = 0.17 - 1.02 * abs(p - 0.39 + 0.048 * vVariant);
        sd = max(sd, fork - abs(axis + 0.025 - 0.69 * (p - 0.39)));
        float bite = 0.095 - abs(axis - 0.10 - 1.48 * (p - 0.75));
        sd = max(sd, min(bite, (p - 0.72 - 0.024 * vVariant) * 1.85));
        float nick = abs(p - 0.55 + 0.16 * axis) * 3.8;
        sd = max(sd, -nick - 0.95 * (axis + 0.24));
        sd = max(sd, 5.0 * max(-p, p - 1.0));
        float cut = min(abs(u - 0.42 + axis * 0.15), abs(u - 0.72 - axis * 0.21));
        sd = max(sd, 4.5 * (0.16 * erode - 0.026 - cut));
        taper *= smoothstep(0.0, 0.10, p) * (1.0 - smoothstep(0.86, 1.0, p));
    }
    float blur = sqrt(edge * edge + feather * feather);
    float coverage = 1.0 - smoothstep(-blur, blur, sd);
    float halo = exp2(-abs(sd) * (10.0 - 14.0 * feather));
    float env = vColor.a * smoothstep(0.0, 0.23, taper) * (1.0 - smoothstep(0.82, 1.0, abs(v)));
    float core = smoothstep(0.015, 0.23, -sd);
    vec3 hot = mix(vColor.rgb * 1.14, vec3(1.0), core * 0.19);
    vec3 rim = pow(vColor.rgb, vec3(5.0));
    hot = mix(rim, hot, smoothstep(0.03, 0.42, u));
    // WorldFxPass blends ONE, ONE_MINUS_SRC_ALPHA.
    fragColor = vec4(hot * coverage + rim * halo * 0.45,
                     coverage + (1.0 - coverage) * halo * 0.19) * env;
}

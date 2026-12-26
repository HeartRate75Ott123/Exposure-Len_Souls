#version 150

// Sampler0 = 破定/时停能量包裹纹理
// Sampler1 = 实体模型纹理（alpha==0 剔除透明面）
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform float GlintTone;     // 0.0 = 破定猩红, 1.0 = 时停冰蓝（中间值用于蓝红交接平滑混色）
uniform float GlintStrength; // 0.0..1.0 整体强度（用于 2.4s 淡入淡出）

in vec2 texCoord0;
in vec2 texCoord1;

out vec4 fragColor;

void main() {
    vec4 entityTex = texture(Sampler1, texCoord1);
    if (entityTex.a < 0.05) discard;

    float strVal = clamp(GlintStrength, 0.0, 1.0);
    if (strVal <= 0.005) discard;

    // 双层反向流光采样，保持顺滑的附魔包裹感（无斜纹/方块故障条）
    vec4 g0 = texture(Sampler0, texCoord0);
    vec4 g1 = texture(Sampler0, texCoord0 * vec2(0.73, 1.31) + vec2(0.37, 0.19));
    float energyRaw = clamp(max(g0.r, max(g0.g, g0.b)) * 0.72 + max(g1.r, max(g1.g, g1.b)) * 0.48, 0.0, 1.0);

    // 柔和呼吸脉动（~0.9 Hz）
    float breath = 0.78 + 0.22 * sin(GameTime * 24000.0 * 0.28);
    float boosted = clamp((0.36 + 0.90 * pow(max(0.0, energyRaw), 0.85)) * breath, 0.0, 1.0);

    float hiMix = pow(max(0.0, energyRaw), 1.30);
    vec3 deepRed = vec3(0.76, 0.04, 0.08);
    vec3 hotRed = vec3(1.0, 0.26, 0.20);
    vec3 redTint = mix(deepRed, hotRed, hiMix);

    vec3 deepBlue = vec3(0.05, 0.28, 0.86);
    vec3 hotBlue = vec3(0.32, 0.88, 1.00);
    vec3 blueTint = mix(deepBlue, hotBlue, hiMix);

    vec3 tint = mix(redTint, blueTint, clamp(GlintTone, 0.0, 1.0));
    float outAlpha = boosted * strVal;

    fragColor = vec4(tint * outAlpha * 1.18, outAlpha) * ColorModulator;
}

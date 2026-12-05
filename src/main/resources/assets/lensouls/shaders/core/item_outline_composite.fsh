#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 ScreenSize;
uniform vec3 OutlineColor;
uniform float OutlineWidth;

in vec2 texCoord0;

out vec4 fragColor;

// 预计算单位圆方向表（零 sin/cos、零循环内除法、零 maxR=16 空转）
// 内环 8 方向（r * 0.34），中环 16 方向（r * 0.68，偏转半步交错），外环 20 方向（r * 1.00）
// 配合 maskTarget 的 GL_LINEAR 过滤：内/中环覆盖全部实心描边带并提前 return，外环自然抗锯齿渐隐。
const vec2 RING_INNER[8] = vec2[](
    vec2( 1.000000,  0.000000), vec2( 0.707107,  0.707107),
    vec2( 0.000000,  1.000000), vec2(-0.707107,  0.707107),
    vec2(-1.000000,  0.000000), vec2(-0.707107, -0.707107),
    vec2( 0.000000, -1.000000), vec2( 0.707107, -0.707107)
);

const vec2 RING_MID[16] = vec2[](
    vec2( 0.980785,  0.195090), vec2( 0.831470,  0.555570),
    vec2( 0.555570,  0.831470), vec2( 0.195090,  0.980785),
    vec2(-0.195090,  0.980785), vec2(-0.555570,  0.831470),
    vec2(-0.831470,  0.555570), vec2(-0.980785,  0.195090),
    vec2(-0.980785, -0.195090), vec2(-0.831470, -0.555570),
    vec2(-0.555570, -0.831470), vec2(-0.195090, -0.980785),
    vec2( 0.195090, -0.980785), vec2( 0.555570, -0.831470),
    vec2( 0.831470, -0.555570), vec2( 0.980785, -0.195090)
);

const vec2 RING_OUTER[20] = vec2[](
    vec2( 1.000000,  0.000000), vec2( 0.951057,  0.309017),
    vec2( 0.809017,  0.587785), vec2( 0.587785,  0.809017),
    vec2( 0.309017,  0.951057), vec2( 0.000000,  1.000000),
    vec2(-0.309017,  0.951057), vec2(-0.587785,  0.809017),
    vec2(-0.809017,  0.587785), vec2(-0.951057,  0.309017),
    vec2(-1.000000,  0.000000), vec2(-0.951057, -0.309017),
    vec2(-0.809017, -0.587785), vec2(-0.587785, -0.809017),
    vec2(-0.309017, -0.951057), vec2( 0.000000, -1.000000),
    vec2( 0.309017, -0.951057), vec2( 0.587785, -0.809017),
    vec2( 0.809017, -0.587785), vec2( 0.951057, -0.309017)
);

void main() {
    // 物品本体像素直接跳过（保留 0.05..0.20 抗锯齿过渡，同时避免半透明物品内部被着色）
    float center = texture(DiffuseSampler, texCoord0).a;
    if (center > 0.20) discard;
    float innerMask = 1.0 - smoothstep(0.05, 0.20, center);

    vec2 texel = 1.0 / max(ScreenSize, vec2(1.0));
    float radius = max(OutlineWidth, 1.0);

    // 1. 内环（~0.34r）：命中即在实心亮环内，立即输出并返回
    vec2 stepInner = texel * (radius * 0.34);
    for (int i = 0; i < 8; i++) {
        vec2 uv = clamp(texCoord0 + RING_INNER[i] * stepInner, vec2(0.0), vec2(1.0));
        if (texture(DiffuseSampler, uv).a > 0.15) {
            fragColor = vec4(OutlineColor, 0.95 * innerMask);
            return;
        }
    }

    // 2. 中环（~0.72r）：覆盖实心亮环主体（< 0.8r），命中立即输出并返回
    vec2 stepMid = texel * (radius * 0.72);
    for (int i = 0; i < 16; i++) {
        vec2 uv = clamp(texCoord0 + RING_MID[i] * stepMid, vec2(0.0), vec2(1.0));
        if (texture(DiffuseSampler, uv).a > 0.15) {
            fragColor = vec4(OutlineColor, 0.95 * innerMask);
            return;
        }
    }

    // 3. 外环（1.0r）：取最大覆盖度做柔和外缘渐隐
    vec2 stepOuter = texel * radius;
    float outerMax = 0.0;
    for (int i = 0; i < 20; i++) {
        vec2 uv = clamp(texCoord0 + RING_OUTER[i] * stepOuter, vec2(0.0), vec2(1.0));
        outerMax = max(outerMax, texture(DiffuseSampler, uv).a);
    }

    if (outerMax <= 0.05) discard;

    float alpha = 0.95 * smoothstep(0.05, 0.75, outerMax) * innerMask;
    if (alpha <= 0.005) discard;
    fragColor = vec4(OutlineColor, alpha);
}

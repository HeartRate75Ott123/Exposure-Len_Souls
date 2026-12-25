#version 150

// ============================================================================
//  N公司2级员工 Boss 血条动态着色器
//  一阶段：暗红胶片曝光液流 + 受击闪白 + 掉血缓降白影
//  二阶段（BarPhase >= 0.5）：全局故障抖动盲打模式！
//    · 水平切片剧烈错位抖动 + RGB 色偏撕裂
//    · 高频乱跳的伪造血量条带完全遮蔽真实 HP，玩家只能盲打！
// ============================================================================

in vec2 vUv;
in vec4 vCol;

uniform float BarTime;
uniform float BarHp;
uniform float BarGhost;
uniform float BarPhase;
uniform float BarHurt;

out vec4 fragColor;

float h21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec2 uv = vUv;
    float p2 = clamp(BarPhase, 0.0, 1.0);

    // 二阶段：强故障抖动切片错位，让玩家无法判断真实剩余血量！
    float sliceTick = floor(BarTime * 22.0);
    float band = floor(uv.y * 8.0);
    float bandRand = h21(vec2(band, sliceTick));
    float barShift = (bandRand - 0.5) * 0.42 * p2;
    float shiftedX = clamp(uv.x + barShift, 0.0, 1.0);

    // 胶片微粒与暗红流动
    float wave = 0.5 + 0.5 * sin(shiftedX * 22.0 - BarTime * 5.2 + uv.y * 4.0);
    float filmGrain = h21(uv * vec2(180.0, 28.0) + vec2(sliceTick, BarTime * 9.0));

    // 底槽暗炭色
    vec3 bg = vec3(0.06, 0.02, 0.028);

    // 一阶段：真实血量 + 缓降白影
    float hpMask = 1.0 - smoothstep(BarHp - 0.008, BarHp + 0.004, uv.x);
    float ghostMask = (1.0 - smoothstep(BarGhost - 0.008, BarGhost + 0.004, uv.x)) * (1.0 - hpMask);
    vec3 p1Col = mix(vec3(0.45, 0.04, 0.08), vec3(0.86, 0.14, 0.22), wave * 0.65 + (1.0 - uv.y) * 0.35);
    vec3 res1 = mix(bg, vec3(0.95, 0.72, 0.70), ghostMask * 0.85);
    res1 = mix(res1, p1Col, hpMask);
    // 胶片横向暗纹
    res1 *= 0.86 + 0.14 * sin(uv.y * 38.0);

    // 二阶段：完全扰乱的伪造血量片段 + RGB 撕裂 + 血浆脉动（盲打！）
    float fakeEdge = 0.18 + 0.78 * h21(vec2(sliceTick * 0.73, band * 1.9));
    float fakeEdge2 = 0.22 + 0.72 * h21(vec2(sliceTick * 0.41 + 9.0, 3.7));
    float fakeMask = step(shiftedX, fakeEdge);
    float spikeBlock = step(0.82, h21(vec2(floor(uv.x * 14.0), sliceTick * 1.3 + band)));
    float splitR = step(clamp(shiftedX + 0.055 * p2, 0.0, 1.0), fakeEdge2);
    float splitB = step(clamp(shiftedX - 0.055 * p2, 0.0, 1.0), fakeEdge);

    vec3 p2Col = bg;
    p2Col.r += 0.88 * max(fakeMask, splitR * 0.75) * (0.75 + 0.25 * wave);
    p2Col.g += 0.07 * fakeMask + 0.45 * spikeBlock;
    p2Col.b += 0.16 * splitB + 0.28 * spikeBlock;
    // 随机乱码暗红/亮白横条遮蔽
    float deadBar = step(0.76, bandRand);
    p2Col = mix(p2Col, vec3(0.96, 0.18, 0.26) * (0.65 + 0.35 * filmGrain), deadBar * 0.75);
    p2Col += (filmGrain - 0.5) * 0.28 * p2;

    vec3 finalRgb = mix(res1, p2Col, p2);
    // 受击闪白
    finalRgb = mix(finalRgb, vec3(1.0, 0.90, 0.90), clamp(BarHurt, 0.0, 1.0) * 0.65);

    fragColor = vec4(max(finalRgb, 0.0), vCol.a);
}

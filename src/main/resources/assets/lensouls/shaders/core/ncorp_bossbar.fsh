#version 150

// ============================================================================
//  N公司2级员工 Boss 血条动态着色器
//  一阶段：暗红胶片曝光液流 + 受击闪白 + 掉血缓降白影
//  二阶段（BarPhase >= 0.5）：全局故障抖动盲打模式！
//    · 水平切片剧烈错位抖动 + RGB 色偏撕裂 + 信号断流黑条
//    · 高频乱跳的伪造血量片段完全脱离真实 BarHp，玩家无法看清任何真实血量！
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

    // 二阶段：多层不等高水平切片剧烈错位，彻底扭曲血条边界
    float sliceTick = floor(BarTime * 20.0);
    float fastTick = floor(BarTime * 34.0);
    float band = floor(uv.y * 9.0);
    float bandRand = h21(vec2(band, sliceTick));
    float barShift = (bandRand - 0.5) * 0.58 * p2;
    float shiftedX = clamp(uv.x + barShift, 0.0, 1.0);

    // 胶片微粒与暗红流动
    float wave = 0.5 + 0.5 * sin(shiftedX * 22.0 - BarTime * 5.2 + uv.y * 4.0);
    float filmGrain = h21(uv * vec2(180.0, 28.0) + vec2(sliceTick, BarTime * 11.0));

    // 底槽暗炭色
    vec3 bg = vec3(0.055, 0.018, 0.026);

    // 一阶段：真实血量 + 缓降白影
    float hpMask = 1.0 - smoothstep(BarHp - 0.008, BarHp + 0.004, uv.x);
    float ghostMask = (1.0 - smoothstep(BarGhost - 0.008, BarGhost + 0.004, uv.x)) * (1.0 - hpMask);
    vec3 p1Col = mix(vec3(0.45, 0.04, 0.08), vec3(0.86, 0.14, 0.22), wave * 0.65 + (1.0 - uv.y) * 0.35);
    vec3 res1 = mix(bg, vec3(0.95, 0.72, 0.70), ghostMask * 0.85);
    res1 = mix(res1, p1Col, hpMask);
    res1 *= 0.86 + 0.14 * sin(uv.y * 38.0);

    // 二阶段：完全脱离真实 BarHp 的剧烈乱跳伪造血量 + RGB 色偏撕裂 + 信号丢失遮蔽
    float macroJump = h21(vec2(floor(BarTime * 7.5), 4.17));
    float fakeEdge = clamp(0.08 + 0.90 * mix(macroJump, h21(vec2(sliceTick * 0.73, band * 1.9)), 0.62), 0.06, 0.98);
    float fakeEdge2 = clamp(0.10 + 0.88 * h21(vec2(fastTick * 0.41 + 9.0, band * 0.7 + 3.7)), 0.08, 0.98);
    float fakeMask = step(shiftedX, fakeEdge);

    // 随机断裂的像素块与反向空洞（即使盯着看也无法估出真实长度）
    float blockNoise = h21(vec2(floor(uv.x * 16.0), sliceTick * 1.3 + band * 2.7));
    float spikeBlock = step(0.80, blockNoise);
    float voidCut = step(0.84, h21(vec2(floor(uv.x * 11.0) + 5.0, fastTick + band * 3.1)));
    float splitR = step(clamp(shiftedX + 0.075 * p2, 0.0, 1.0), fakeEdge2);
    float splitB = step(clamp(shiftedX - 0.075 * p2, 0.0, 1.0), fakeEdge);

    vec3 p2Col = bg;
    float filled = fakeMask * (1.0 - voidCut * 0.78);
    p2Col.r += 0.92 * max(filled, splitR * 0.82) * (0.72 + 0.28 * wave);
    p2Col.g += 0.06 * filled + 0.48 * spikeBlock;
    p2Col.b += 0.22 * splitB + 0.34 * spikeBlock;

    // 高频暗红/亮白故障扫描条 + 偶发整条黑断信号丢失
    float deadBar = step(0.75, bandRand);
    float blackoutBand = step(0.88, h21(vec2(band * 2.3, fastTick * 0.5)));
    p2Col = mix(p2Col, vec3(0.98, 0.16, 0.26) * (0.65 + 0.35 * filmGrain), deadBar * 0.78);
    p2Col *= 1.0 - blackoutBand * 0.85;
    p2Col += (filmGrain - 0.5) * 0.32 * p2;

    // 胶片撕裂扫描线
    p2Col *= 0.82 + 0.18 * sin(uv.y * 54.0 + BarTime * 28.0);

    vec3 finalRgb = mix(res1, p2Col, p2);
    // 受击闪白（二阶段减弱闪白强度，保留命中反馈但不泄露真实比例）
    float hurtGain = mix(0.65, 0.30, p2);
    finalRgb = mix(finalRgb, vec3(1.0, 0.90, 0.90), clamp(BarHurt, 0.0, 1.0) * hurtGain);

    fragColor = vec4(max(finalRgb, 0.0), vCol.a);
}

#version 150

// 胸口自适应双层嵌套菱形韧性核心 + 黄金窗口三层变形镜头光晕
// TcState: 0=冷银常态, 1=紫晶无敌/受挡, 2=红破定(破定瞬间猩红 -> 持续期暗红低频呼吸)
// TcBlue:  0..1 时停冰蓝独立正交权重（优先覆盖并支持 蓝<->红/银/紫 丝滑过渡，不经紫/红跳变）
uniform float TcTime;
uniform float TcProgress;
uniform float TcState;
uniform float TcGold;
uniform float TcAlign;
uniform float TcAlpha;
uniform float TcPulse;
uniform float TcFlareShift;
uniform float TcFlareOpen;
uniform float TcCrack;
uniform float TcBlue;
uniform float TcBlueCrack;

in vec2 tcUv;
out vec4 fragColor;

void main() {
    vec2 p = vec2(tcUv.x * 4.80, tcUv.y);
    float lsBlue = clamp(TcBlue, 0.0, 1.0);
    float lsBlueCk = clamp(TcBlueCrack, 0.0, 1.0);
    float lsRed = smoothstep(1.35, 1.95, TcState);
    float lsViolet = smoothstep(0.30, 0.88, TcState) * (1.0 - lsRed);
    float lsGold = smoothstep(0.04, 0.22, TcGold) * (1.0 - max(lsRed, lsViolet)) * (1.0 - lsBlue);
    float lsLock = smoothstep(0.0, 1.0, TcAlign) * lsGold;

    // 轻微受击缩放脉冲（主尺寸缩放由 CPU 端按 B 方案精确控制）
    float lsPop = 1.0 - 0.06 * sin(3.14159 * clamp(TcPulse, 0.0, 1.0));
    vec2 dp = p * lsPop;
    vec2 lsAbs = abs(dp);
    float lsD = lsAbs.x + lsAbs.y;
    float lsAA = clamp(fwidth(lsD) * 0.68, 0.004, 0.068);
    float lsRadius = 0.525 + 0.032 * lsLock;

    // 外框厚度只缩小约 10%（相对旧 0.055 补偿 0.75 缩放至 0.066）
    float lsEdge = max(lsD - lsRadius, max(lsAbs.x, lsAbs.y) - lsRadius + 0.045);
    float lsBand = 1.0 - smoothstep(0.066 - lsAA, 0.066 + lsAA, abs(lsEdge));
    float lsSplit = smoothstep(0.028 - lsAA, 0.028 + lsAA, abs(lsAbs.x - lsAbs.y));
    // 破定 / 时停入场第一/二阶段外框局部断裂槽口
    float lsBreakAmt = max(TcCrack * lsRed * (1.0 - lsBlue), lsBlueCk * lsBlue);
    float lsBreakGap = mix(1.0, smoothstep(0.055, 0.095, abs(dp.x)) * smoothstep(0.055, 0.095, abs(dp.y)), lsBreakAmt);
    float lsNotch = mix(1.0, lsSplit, 1.0 - smoothstep(0.025, 0.062, lsAA)) * lsBreakGap;

    float lsFill = smoothstep(TcProgress - lsAA, TcProgress + lsAA, 0.5 - dp.y / 1.10);
    float lsRim = lsBand * lsNotch * mix(0.16, 1.0, max(lsFill, max(lsRed, lsBlue)));
    float lsCore = 1.0 - smoothstep(0.222 - lsAA, 0.222 + lsAA, lsD + lsLock * 0.032);

    // 色彩层级：冷银(白态) / #A875F5+#DEC5FF(紫态) / 猩红->暗红呼吸(红态) / 冰青->深钴蓝呼吸(蓝时停) / 饱和金黄(金态)
    vec3 lsSilver = vec3(0.80, 0.87, 0.94);
    vec3 lsPurpleBase = vec3(0.659, 0.459, 0.961);
    vec3 lsPurpleHi = vec3(0.871, 0.773, 1.000);
    vec3 lsPurple = mix(lsPurpleBase, lsPurpleHi, clamp(TcPulse * 0.85, 0.0, 1.0));
    vec3 lsCrimson = vec3(1.0, 0.13, 0.21);
    vec3 lsDarkRed = vec3(0.56, 0.065, 0.11);
    vec3 lsRedCol = mix(lsDarkRed, lsCrimson, clamp(TcCrack * 1.15 + TcPulse * 0.35, 0.0, 1.0));
    vec3 lsGoldCol = vec3(1.0, 0.72, 0.06);

    vec3 lsIceBright = vec3(0.28, 0.86, 1.00);
    vec3 lsDeepBlue = vec3(0.09, 0.42, 0.90);
    vec3 lsBlueCol = mix(lsDeepBlue, lsIceBright, clamp(lsBlueCk * 1.15 + TcPulse * 0.35, 0.0, 1.0));

    vec3 lsBase = mix(lsSilver, lsPurple, lsViolet);
    lsBase = mix(lsBase, lsRedCol, lsRed);
    lsBase = mix(lsBase, lsGoldCol, lsGold);
    lsBase = mix(lsBase, lsBlueCol, lsBlue);

    vec3 lsInk = mix(lsBase * 0.17, vec3(0.36, 0.15, 0.015), lsGold);
    lsInk = mix(lsInk, vec3(0.16, 0.02, 0.035), lsRed * (1.0 - TcCrack));
    lsInk = mix(lsInk, vec3(0.025, 0.085, 0.21), lsBlue * (1.0 - lsBlueCk));

    float lsPlate = 1.0 - smoothstep(0.072, 0.115 + lsAA, lsEdge);
    float lsLit = max(lsCore, lsRim);
    // 破定红态与时停蓝态持续期低频呼吸；常态与金态平稳微脉动
    float lsHoldTone = max(lsRed * (1.0 - TcCrack), lsBlue * (1.0 - lsBlueCk));
    float lsBreath = mix(0.97 + 0.03 * sin(TcTime * 2.4), 0.82 + 0.18 * sin(TcTime * 1.85), lsHoldTone);
    vec3 lsEnamel = mix(lsInk, lsBase * lsBreath, lsLit);
    // 限制金态白色高光面积，蓝态略带冰青核心反射
    vec3 lsCoreSpec = mix(vec3(0.12, 0.14, 0.16), vec3(0.16, 0.11, 0.02), lsGold);
    lsCoreSpec = mix(lsCoreSpec, vec3(0.08, 0.17, 0.22), lsBlue);
    lsEnamel += lsCoreSpec * lsCore * (0.55 + 0.35 * TcPulse);
    float lsBodyA = lsPlate * clamp(0.54 + 0.45 * lsLit, 0.0, 1.0);

    // 黄金窗口三层变形镜头横向光晕（总跨度 4~5x 菱形宽，两端渐进收束，带视角光学位移与入窗展开）
    float openSpan = mix(0.24, 1.0, clamp(TcFlareOpen, 0.0, 1.0));
    float fx = p.x - TcFlareShift * 0.38;
    float ax = abs(fx);
    float ay = abs(p.y);
    float tipTaper = 1.0 + 0.95 * pow(max(0.0, ax / (3.8 * openSpan + 0.05)), 1.35);

    // 1) 核心光线：锐利饱和金黄横线，极小范围暖白中心
    float coreLine = exp(-ay * 25.0 * tipTaper) * (1.0 - smoothstep(0.20, 2.75 * openSpan, ax));
    float centerPin = exp(-ay * 34.0) * exp(-ax * 3.6);
    vec3 coreCol = mix(vec3(1.0, 0.78, 0.10), vec3(1.0, 0.95, 0.72), clamp(centerPin * 0.55, 0.0, 0.55));

    // 2) 中层光带：琥珀柔光，主体宽度较旧版提升约 60%，两端收束
    float midBand = exp(-ay * 8.8 * (0.75 + 0.35 * tipTaper)) * (1.0 - smoothstep(0.35, 3.75 * openSpan, ax));
    vec3 midCol = vec3(1.0, 0.56, 0.05);

    // 3) 外层余辉：大范围低透明度暖金色渐变
    float outerGlow = exp(-ay * 3.4) * exp(-ax * 0.52 / (openSpan + 0.08)) * (1.0 - smoothstep(3.1 * openSpan, 4.70 * openSpan, ax));
    vec3 outerCol = vec3(0.95, 0.62, 0.12);

    float goldStrength = lsGold * (0.55 + 0.45 * TcGold) * (0.88 + 0.36 * lsLock);
    vec3 flareRgb = (coreCol * coreLine * 1.05 + midCol * midBand * 0.56 + outerCol * outerGlow * 0.24) * goldStrength;
    float flareA = clamp((coreLine * 0.82 + midBand * 0.42 + outerGlow * 0.18) * goldStrength, 0.0, 0.92);

    float lsGlow = (0.11 + 0.14 * TcPulse + 0.16 * lsBreakAmt) * exp(-abs(lsEdge) * 8.5);
    float lsHaloA = min(0.95, lsGlow + flareA);
    float lsA = lsBodyA + (1.0 - lsBodyA) * lsHaloA;
    if (lsA < 0.004) discard;

    vec3 haloCol = lsBase * lsGlow + flareRgb;
    vec3 lsRGB = min(lsEnamel, vec3(1.0)) * lsBodyA + min(haloCol, vec3(1.25)) * (1.0 - lsBodyA);
    fragColor = vec4(lsRGB, lsA) * TcAlpha;
}
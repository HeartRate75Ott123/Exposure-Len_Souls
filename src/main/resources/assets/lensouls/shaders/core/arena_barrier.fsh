#version 150

// ============================================================================
//  五指悬庭 — 黑暗幻想「恶魔红 · 上升血雾」纯程序化结界着色器（零美术贴图）
//  - BarrierPass < 0.5 : 360° 无缝圆柱血雾结界（柔滑多级 FBM 烟舌前沿拔起，绝无生硬硬切）
//  - BarrierPass >= 0.5: 广场地表因果过渡特效（预兆暗红余烬 -> 核心爆裂扩散血浪 -> 边界点燃火环）
// ============================================================================

in vec2 vUV;
in vec4 vColor;

out vec4 fragColor;

uniform float BarrierTime;
uniform float BarrierProgress;
uniform float BarrierMode;
uniform float BarrierShaders;
uniform vec3 BarrierPlayerRel;
uniform float BarrierPass;
uniform float BarrierWave;

float hash31(vec3 p) {
    p = fract(p * vec3(443.8975, 397.2973, 491.1871));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));

    float nx00 = mix(n000, n100, f.x);
    float nx10 = mix(n010, n110, f.x);
    float nx01 = mix(n001, n101, f.x);
    float nx11 = mix(n011, n111, f.x);

    float nxy0 = mix(nx00, nx10, f.y);
    float nxy1 = mix(nx01, nx11, f.y);
    return mix(nxy0, nxy1, f.z);
}

float fbm3(vec3 p) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < 4; i++) {
        v += a * vnoise3(p);
        p = p * 2.03 + vec3(13.7, 7.3, 19.1);
        a *= 0.50;
    }
    return v;
}

void main() {
    float t = BarrierTime;
    bool shadersActive = BarrierShaders > 0.5;

    // ========================================================================
    //  Pass 1: 广场地表因果过渡（92..104t 边界暗红余烬预兆 -> 104..114t 扩散血浪 -> 114..144t 边界烈焰火环）
    // ========================================================================
    if (BarrierPass > 0.5) {
        // vUV ∈ [0, 1]^2 映射到 [-41, +41] 格
        vec2 rel = (vUV * 2.0 - 1.0) * 41.0;
        float r = length(rel);
        if (r > 40.8) discard;

        float ang = atan(rel.y, rel.x);
        float n = fbm3(vec3(rel.x * 0.16, rel.y * 0.16, t * 0.75));
        float nFine = fbm3(vec3(rel.x * 0.34 - t * 0.6, rel.y * 0.34 + t * 0.5, t * 1.15));

        float rimDist = abs(r - 38.2);
        float intensity = 0.0;
        float hot = 0.0;

        if (BarrierWave < 0.0) {
            // 预兆期 (-1..0)：朝之核临爆时，结界外缘地面隐隐苏醒暗红血纹余烬
            float pre = clamp(BarrierWave + 1.0, 0.0, 1.0);
            float dRim = rimDist / (1.8 + pre * 1.4);
            float rimBand = exp(-(dRim * dRim));
            float flicker = 0.55 + 0.45 * sin(ang * 8.0 + t * 4.5 + n * 5.0);
            intensity = rimBand * pre * pre * (0.38 + 0.62 * n) * flicker * 0.58;
            hot = rimBand * pre * smoothstep(0.55, 0.90, nFine) * 0.45;
        } else if (BarrierWave <= 1.0) {
            // 扩张血浪期 (0..1)：自中心向 r=38.2 席卷广场的沸腾猩红能量波前 + 脉络拖尾
            float w = clamp(BarrierWave, 0.0, 1.0);
            float frontR = pow(max(0.0, w), 0.72) * 38.6;
            float waveR = frontR + (n - 0.5) * 3.6;

            float dCrest = (r - waveR) / 2.2;
            float crest = exp(-(dCrest * dCrest));
            // 血浪掠过后地面残留短暂消散的猩红地脉拖尾
            float wake = smoothstep(waveR + 1.0, waveR - 1.2, r) * exp(-max(0.0, waveR - r) * 0.14);
            float veins = smoothstep(0.42, 0.84, nFine);
            float dRimAnt = rimDist / 2.4;
            float rimAnticipate = exp(-(dRimAnt * dRimAnt)) * (0.28 + 0.72 * smoothstep(0.68, 1.0, w));

            intensity = crest * (0.85 + 0.35 * nFine) + wake * (0.24 + 0.48 * veins) + rimAnticipate * (0.45 + 0.55 * n);
            hot = crest * (0.72 + 0.28 * veins) + rimAnticipate * smoothstep(0.76, 1.0, w) * 0.78;
        } else {
            // 边界点燃火环期 (1..2)：血浪撞击 38.2 格边界轰然引燃结界基座并柔和融入升腾血雾
            float post = clamp(BarrierWave - 1.0, 0.0, 1.0);
            float rem = max(0.0, 1.0 - post);
            float fade = pow(rem, 1.65);
            float dRimPost = rimDist / (2.9 - post * 0.9);
            float rimBand = exp(-(dRimPost * dRimPost));
            float innerGlow = smoothstep(38.5, 31.5, r) * smoothstep(26.0, 38.2, r) * 0.28;
            float blaze = 0.55 + 0.65 * nFine;
            intensity = (rimBand * blaze + innerGlow * n) * fade * 1.15;
            hot = rimBand * smoothstep(0.35, 0.85, nFine) * pow(rem, 2.1) * 0.95;
        }

        float alpha = clamp(intensity * 0.82, 0.0, 0.86);
        if (alpha < 0.005) discard;

        vec3 colDeep = vec3(0.48, 0.025, 0.045);
        vec3 colCrimson = vec3(0.95, 0.11, 0.08);
        vec3 colEmber = vec3(1.00, 0.56, 0.18);
        vec3 col = mix(colDeep, colCrimson, clamp(intensity, 0.0, 1.0));
        col = mix(col, colEmber, clamp(hot, 0.0, 1.0));
        if (shadersActive) {
            col *= 1.16;
        }
        fragColor = vec4(col * vColor.rgb, alpha * vColor.a);
        return;
    }

    // ========================================================================
    //  Pass 0: 360° 无缝圆柱「恶魔红 · 上升血雾」单向结界
    // ========================================================================
    float u = vUV.x;
    float v = vUV.y;
    float prog = clamp(BarrierProgress, 0.0, 1.0);
    bool shatterMode = BarrierMode > 0.5;

    float angle = u * 6.2831853;
    float ca = cos(angle);
    float sa = sin(angle);
    float worldY = v * 160.0;

    // 无缝 3D 圆柱域坐标（彻底杜绝 u=0/1 接缝）
    vec3 cylA = vec3(ca * 4.2, worldY * 0.048 - t * 0.42, sa * 4.2);
    float warp = fbm3(cylA * 0.85 + vec3(0.0, -t * 0.22, 0.0));

    // 主血雾层（厚重翻涌上升）+ 细丝血焰层（锐利上涌魂流）
    vec3 cylB = vec3(ca * 7.5 + (warp - 0.5) * 2.1, worldY * 0.075 - t * 0.78, sa * 7.5 + (warp - 0.5) * 2.1);
    float bloodMist = fbm3(cylB);

    vec3 cylWisp = vec3(ca * 13.0 + (bloodMist - 0.5) * 2.6, worldY * 0.036 - t * 1.15, sa * 13.0 - (bloodMist - 0.5) * 2.6);
    float wispRaw = fbm3(cylWisp);
    float bloodWisps = smoothstep(0.46, 0.84, wispRaw);

    // 1. 柔滑多层次拔起过渡（无硬 discard 断层：FBM 烟舌羽化 + 方位起伏波 + 抢跑血焰丝 + 整体淡入）
    float riseMask = 1.0;
    float riseEdge = 0.0;
    float aheadWisp = 0.0;
    float settlePulse = 0.0;
    if (!shatterMode && prog < 0.999) {
        if (prog <= 0.001) discard;
        // 爆发后缓停的非线性高度曲线，避免匀速卷帘感
        float riseH = 1.0 - pow(1.0 - prog, 2.25);
        // 360° 方位有机起伏（各方向血雾错落奔涌而非机械平齐）
        float angWave = (sin(angle * 3.0 + warp * 3.2) * 0.042 + cos(angle * 5.0 - t * 2.4) * 0.024) * (1.0 - prog * 0.70);
        float plumeEdge = riseH + (bloodMist - 0.5) * 0.16 + (wispRaw - 0.5) * 0.11 + angWave;

        // 宽幅柔和羽化前沿（彻底告别生硬平面裁切）
        float softFront = smoothstep(plumeEdge + 0.12, plumeEdge - 0.06, v);
        // 抢先蹿升的细长血焰魂丝，领先主体雾墙向上舔舐
        aheadWisp = smoothstep(plumeEdge + 0.24, plumeEdge - 0.02, v)
                  * smoothstep(0.55, 0.88, wispRaw)
                  * (1.0 - smoothstep(0.78, 1.0, prog));

        // 沿烟舌浪尖燃烧的灼热猩红-暗金点燃波峰
        float dEdge = (v - plumeEdge) / 0.058;
        riseEdge = exp(-(dEdge * dEdge))
                 * (0.55 + 0.45 * bloodWisps)
                 * (1.0 - smoothstep(0.84, 1.0, prog));

        // 起始阶段整体透明度柔顺绽放，绝不首帧突兀闪现
        float globalBloom = smoothstep(0.0, 0.18, prog);
        riseMask = clamp(softFront * globalBloom + aheadWisp * 0.42 * globalBloom, 0.0, 1.0);

        // 结界合拢尾段 (0.82..1.0) 一道轻柔自上而下的封印锁定余韵波
        if (prog > 0.82) {
            float lockU = (prog - 0.82) / 0.18;
            float sweepV = mix(0.85, 0.05, lockU);
            float dSweep = (v - sweepV) / 0.10;
            settlePulse = exp(-(dSweep * dSweep)) * sin(lockU * 3.14159) * 0.36;
        }
    }

    // 2. 战后 OUTRO 烟雾消融退散
    float shatterEdge = 0.0;
    if (shatterMode) {
        float dissolve = (1.0 - prog) * 1.18 + v * 0.14;
        float mistVal = bloodMist * 0.65 + warp * 0.35;
        if (mistVal < dissolve) {
            discard;
        }
        shatterEdge = smoothstep(0.14, 0.0, mistVal - dissolve);
    }

    // 3. 底部焦红烈焰基带 + 中高层翻涌血雾密度
    float baseFlame = exp(-worldY * 0.11) * (0.75 + 0.55 * bloodWisps);
    float lowerDensity = exp(-worldY * 0.022);

    // 4. 顶部自然不规则烟雾羽化（解决高空圆形硬切边问题：主体清晰，最顶柔和散入暮色天空）
    float topCutoff = 0.84 + (warp - 0.5) * 0.22 + (bloodMist - 0.5) * 0.12;
    float topFeather = smoothstep(topCutoff + 0.14, topCutoff - 0.18, v);
    topFeather *= smoothstep(1.0, 0.92, v);

    // 5. 玩家靠近边界 (< 7 格) 浮现炽红血纹涟漪
    vec3 wallRel = vec3(ca * 38.2, worldY, sa * 38.2);
    float distToPlayer = length(wallRel - BarrierPlayerRel);
    float nearBoost = smoothstep(7.0, 0.5, distToPlayer);
    float nearRipple = (0.5 + 0.5 * sin(distToPlayer * 2.8 - t * 6.5)) * nearBoost;

    // 6. 黑暗幻想「恶魔血红」高对比度色阶（暗黑红烟腹 -> 深猩红血雾 -> 灼红余烬魂丝）
    vec3 colCharSmoke  = vec3(0.12, 0.015, 0.022);
    vec3 colDeepBlood  = vec3(0.58, 0.045, 0.055);
    vec3 colDemonRed   = vec3(0.92, 0.110, 0.085);
    vec3 colEmberCore  = vec3(1.00, 0.420, 0.150);

    vec3 col = mix(colCharSmoke, colDeepBlood, smoothstep(0.24, 0.72, bloodMist));
    col = mix(col, colDemonRed, clamp(bloodWisps * 0.82 + lowerDensity * 0.32 + aheadWisp * 0.65, 0.0, 1.0));
    col = mix(col, colEmberCore, clamp(baseFlame * 0.72 + nearRipple * 0.65 + riseEdge * 0.92 + settlePulse * 0.75 + shatterEdge * 0.75, 0.0, 1.0));

    if (shadersActive) {
        col *= 1.18;
    }

    // 7. 浓郁但通透的分层透明度：底部浓厚 -> 中层血雾 -> 顶缘羽化消融
    float bodyAlpha = mix(0.54, 0.24, pow(clamp(v, 0.0, 1.0), 0.58));
    float mistMod = 0.58 + 0.62 * bloodMist + 0.32 * bloodWisps;
    float alpha = (bodyAlpha * mistMod + baseFlame * 0.24 + nearBoost * 0.26 + nearRipple * 0.14) * riseMask
                + riseEdge * 0.34
                + settlePulse * 0.22;
    alpha *= topFeather;

    if (shatterMode) {
        alpha = clamp(alpha * prog + shatterEdge * 0.42 * topFeather, 0.0, 0.84);
    } else {
        alpha = clamp(alpha, 0.0, 0.82);
    }

    if (alpha < 0.004) {
        discard;
    }

    fragColor = vec4(col * vColor.rgb, alpha * vColor.a);
}

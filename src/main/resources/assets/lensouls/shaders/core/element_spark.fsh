#version 150

// ============================================================================
//  LenSouls - 3A 元素 GPU 程序化微粒着色器（替代 Photon 2 默认白圆点）
//  单批次合批渲染 5 种元素专属微粒形态：
//    vUV.x 编码类型：kind = floor((vUV.x + 0.25) * 0.5), u = vUV.x - 2.0 * kind
//    0 = 锐利拉丝火星 / 高速星火针（白热细芯 + 鲜明元素边 + 尖尾）
//    1 = 焦炭余烬 / 抑制冷灰烬片（不规则暗炭片 + 边缘余火）
//    2 = 晶莹水滴 / 寒霜星芒（深蓝影边 + 亮青水珠高光）
//    3 = 棱角碎岩 / 琥珀晶屑（黑曜岩暗面 + 金色切边高光）
//    4 = 虚空暗裂片（纯黑菱核 + 霓虹电紫/冷白锐边）
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float SpTime;

void main() {
    float kind = floor((vUV.x + 0.25) * 0.5);
    vec2 p = vec2(clamp(vUV.x - 2.0 * kind, 0.0, 1.0), vUV.y) * 2.0 - 1.0;

    if (kind < 0.5) {
        // 0: 锐利拉丝火星 / 星火针（沿 X 轴方向尖锐收束）
        float ax = abs(p.x);
        float ay = abs(p.y);
        float taper = max(0.06, 1.0 - ax * ax);
        float d = ay / taper;
        float body = smoothstep(1.0, 0.22, d) * smoothstep(1.0, 0.72, ax);
        if (body < 0.015) discard;

        float core = exp(-d * d * 8.5) * smoothstep(0.95, 0.15, ax);
        vec3 darkRim = vColor.rgb * 0.28;
        vec3 col = mix(darkRim, vColor.rgb, smoothstep(0.08, 0.65, body));
        col = mix(col, vec3(1.0, 0.98, 0.92), clamp(core * 0.92, 0.0, 0.95));

        float a = clamp(body * vColor.a * 0.92, 0.0, 0.94);
        vec3 premul = col * a + vec3(1.0, 0.96, 0.86) * core * 0.45 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.40)), a);
        return;
    } else if (kind < 1.5) {
        // 1: 焦炭余烬 / 抑制冷灰烬片
        float r = length(p);
        float ang = r > 1.0e-4 ? atan(p.y, p.x) : 0.0;
        float edge = 0.68 + 0.18 * sin(ang * 3.0 + 1.1) + 0.10 * cos(ang * 5.0 - 0.7);
        float mask = 1.0 - smoothstep(edge - 0.16, edge + 0.08, r);
        if (mask < 0.015) discard;

        float smolder = smoothstep(edge * 0.42, edge * 0.88, r) * (0.65 + 0.35 * sin(SpTime * 9.0 + ang * 2.0));
        vec3 cAsh = vec3(0.10, 0.09, 0.10);
        vec3 col = mix(cAsh, vColor.rgb, clamp(smolder * 0.88, 0.0, 0.92));
        float a = clamp(mask * vColor.a * 0.90, 0.0, 0.92);
        vec3 premul = col * a + vColor.rgb * smolder * 0.28 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.25)), a);
        return;
    } else if (kind < 2.5) {
        // 2: 晶莹水滴 / 寒霜星芒
        // 轻微水滴形（+X 尖，-X 圆润）
        float squeeze = mix(0.72, 1.38, clamp((p.x + 1.0) * 0.5, 0.0, 1.0));
        vec2 dp = vec2(p.x, p.y * squeeze);
        float r = length(dp);
        float body = 1.0 - smoothstep(0.62, 0.96, r);
        float glint = exp(-abs(p.x) * 10.0) * exp(-abs(p.y) * 2.8) * 0.55
                    + exp(-abs(p.y) * 10.0) * exp(-abs(p.x) * 2.8) * 0.55;
        float mask = max(body, glint * 0.75);
        if (mask < 0.015) discard;

        float spec = exp(-length(p - vec2(-0.22, 0.22)) * 5.2);
        vec3 cDeep = vec3(0.05, 0.22, 0.44);
        vec3 col = mix(cDeep, vColor.rgb, smoothstep(0.20, 0.85, body));
        col = mix(col, vec3(0.95, 1.0, 1.0), clamp(spec * 0.90 + glint * 0.65, 0.0, 0.96));

        float a = clamp(mask * vColor.a * 0.90, 0.0, 0.92);
        vec3 premul = col * a + vec3(0.86, 0.98, 1.0) * (spec * 0.35 + glint * 0.24) * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.32)), a);
        return;
    } else if (kind < 3.5) {
        // 3: 棱角碎岩 / 琥珀晶屑（不对称菱形切面）
        float diamond = abs(p.x) * 0.92 + abs(p.y) * 1.12 + 0.14 * p.x * p.y;
        float mask = 1.0 - smoothstep(0.68, 0.88, diamond);
        if (mask < 0.015) discard;

        float bevel = smoothstep(0.40, 0.72, diamond) * smoothstep(0.90, 0.66, diamond);
        float facetLight = smoothstep(-0.3, 0.45, p.x * 0.6 + p.y * 0.8);
        vec3 cBasalt = vec3(0.11, 0.075, 0.045);
        vec3 col = mix(cBasalt, vColor.rgb * 0.85, facetLight * 0.75);
        col = mix(col, mix(vColor.rgb, vec3(1.0, 0.96, 0.76), 0.55), clamp(bevel * 1.05, 0.0, 0.95));

        float a = clamp(mask * vColor.a * 0.94, 0.0, 0.95);
        vec3 premul = col * a + vColor.rgb * bevel * 0.30 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.28)), a);
        return;
    } else {
        // 4: 虚空暗裂片（纯黑菱核 + 霓虹电紫/冷白锐边）
        float diamond = abs(p.x) * 0.78 + abs(p.y) * 1.25;
        float mask = 1.0 - smoothstep(0.70, 0.96, diamond);
        if (mask < 0.015) discard;

        float voidCore = 1.0 - smoothstep(0.32, 0.62, diamond);
        float rim = exp(-pow(abs(diamond - 0.66) / 0.14, 2.0));
        vec3 cVoid = vec3(0.025, 0.006, 0.055);
        vec3 col = mix(vColor.rgb, cVoid, voidCore);
        col = mix(col, vec3(0.96, 0.90, 1.0), clamp(rim * 0.80, 0.0, 0.90));

        float a = clamp((voidCore * 0.92 + rim * 0.90 + mask * 0.35) * vColor.a, 0.0, 0.95);
        vec3 premul = col * a + vColor.rgb * rim * 0.38 * a + vec3(0.95, 0.88, 1.0) * pow(max(0.0, rim), 2.2) * 0.25 * a;
        fragColor = vec4(clamp(premul, vec3(0.0), vec3(1.36)), a);
        return;
    }
}

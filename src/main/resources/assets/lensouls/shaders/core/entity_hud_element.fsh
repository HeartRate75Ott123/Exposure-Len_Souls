#version 150

// ============================================================================
//  特化实体 HUD 左侧元素方块着色器（璀璨高能四元素 + 扇形/方格切分 + 晶裂弱点）
//  元素编码: 0 = 火(FIRE), 1 = 水(WATER), 2 = 土(EARTH), 3 = 末影(ENDER)
//  几何规则:
//    - 活性 & 弱点共存: 左下->右上对角线切开; 左上活性等分扇形, 右下弱点对称扇形+晶裂
//    - 缺弱点(仅活性): 1整方 / 2左右分 / 3三三角 / 4四方格(2x2), 无裂痕
//    - 缺活性(仅弱点): 同上 1/2/3/4 切分, 全区晶裂
// ============================================================================

in vec2 vUV;
in vec4 vColor;
out vec4 fragColor;

uniform float HudTime;
uniform vec2 HudBoxSize;
uniform float HudActCount;
uniform float HudWeakCount;
uniform vec4 HudActElems;
uniform vec4 HudWeakElems;
uniform float HudAlpha;

float hudHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.53);
    return fract(p.x * p.y);
}

vec2 hudHash22(vec2 p) {
    float n = sin(dot(p, vec2(127.1, 311.7))) * 43758.5453;
    float m = sin(dot(p, vec2(269.5, 183.3))) * 43758.5453;
    return fract(vec2(n, m));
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

float hudFbm2(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * hudNoise2(p);
        p = p * 2.03 + vec2(9.2, 5.7);
        a *= 0.5;
    }
    return v;
}

// Voronoi 最近距离 & 次近与最近差值（x=F1，y=F2-F1 用于水焦散与弱点晶裂！）
vec2 hudVoronoi(vec2 x, float jitter, float animSpd) {
    vec2 n = floor(x);
    vec2 f = fract(x);
    float md1 = 8.0;
    float md2 = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hudHash22(n + g);
            if (animSpd > 0.001) {
                o = 0.5 + 0.44 * sin(HudTime * animSpd + 6.2831 * o);
            } else {
                o = 0.5 + jitter * (o - 0.5);
            }
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < md1) {
                md2 = md1;
                md1 = d;
            } else if (d < md2) {
                md2 = d;
            }
        }
    }
    return vec2(sqrt(md1), sqrt(md2) - sqrt(md1));
}

// 点到线段的像素距离（用于无锯齿内部分割线）
float hudSegDist(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float denom = max(0.0001, dot(ba, ba));
    float h = clamp(dot(pa, ba) / denom, 0.0, 1.0);
    return length(pa - ba * h);
}

// 4 元素高燃璀璨程序化纹理
vec3 hudElemColor(int elemId, vec2 uv, out vec3 glowAccent) {
    float t = HudTime;
    if (elemId == 0) {
        // ── 火 FIRE：炽烈太阳焰流 + 上升跃动火舌 + 火星余烬 ──
        vec2 q = vec2(uv.x * 4.2, uv.y * 4.2 + t * 1.35);
        float w1 = hudFbm2(q);
        float w2 = hudFbm2(vec2(uv.x * 6.5 + w1 * 1.4, uv.y * 6.0 + t * 2.1 - w1 * 1.2));
        float flame = smoothstep(0.15, 0.90, w1 * 0.45 + w2 * 0.65);

        vec3 c0 = vec3(0.76, 0.10, 0.04);
        vec3 c1 = vec3(1.00, 0.42, 0.06);
        vec3 c2 = vec3(1.00, 0.92, 0.42);
        vec3 res = mix(c0, c1, smoothstep(0.08, 0.62, flame));
        res = mix(res, c2, smoothstep(0.56, 0.94, flame));

        // 炽热流光火纹 + 上升火星
        float dRidge = (w2 - 0.56) / 0.09;
        float ridge = exp(-(dRidge * dRidge));
        res += vec3(1.00, 0.96, 0.72) * ridge * 0.45;
        vec2 spG = vec2(uv.x * 9.0 + sin(t * 2.0 + uv.y * 6.0) * 0.35, uv.y * 9.0 + t * 2.8);
        vec2 spF = fract(spG) - 0.5;
        float spR = hudHash21(floor(spG));
        float spark = step(0.84, spR) * exp(-dot(spF, spF) * 26.0);
        res += vec3(1.00, 0.98, 0.80) * spark * 0.85;
        glowAccent = vec3(1.00, 0.74, 0.28);
        return res;
    } else if (elemId == 1) {
        // ── 水 WATER：澄澈宝蓝 + 耀眼天青双层焦散光网 + 银青碎浪 ──
        vec2 v1 = hudVoronoi(uv * 4.4 + vec2(t * 0.25, -t * 0.20), 0.85, 1.15);
        vec2 v2 = hudVoronoi(uv * 6.8 - vec2(t * 0.30, t * 0.22), 0.85, 1.45);
        float caust1 = exp(-v1.y * 8.5);
        float caust2 = exp(-v2.y * 10.5) * 0.65;
        float swell = hudFbm2(vec2(uv.x * 4.8 - t * 0.65, uv.y * 4.8 + t * 0.45));

        vec3 c0 = vec3(0.05, 0.30, 0.76);
        vec3 c1 = vec3(0.10, 0.72, 0.98);
        vec3 c2 = vec3(0.76, 0.97, 1.00);
        vec3 res = mix(c0, c1, smoothstep(0.15, 0.82, swell));
        res += mix(c1, c2, 0.65) * clamp(caust1 * 0.85 + caust2 * 0.55, 0.0, 1.2);

        // 流动高光细波
        float dSheen = (uv.y - (0.5 + 0.22 * sin(uv.x * 8.0 - t * 2.2))) / 0.14;
        float sheen = exp(-(dSheen * dSheen));
        res += vec3(0.78, 0.98, 1.00) * sheen * 0.28;
        glowAccent = vec3(0.45, 0.95, 1.00);
        return res;
    } else if (elemId == 2) {
        // ── 土 EARTH：暖曜岩晶底 + 璀璨金缮熔金晶脉 + 棱面斜向扫光 ──
        vec2 vCell = hudVoronoi(uv * 4.2 + vec2(0.3, 0.7), 0.88, 0.0);
        float strata = hudFbm2(vec2(uv.x * 5.2 + uv.y * 2.6, uv.y * 5.2 - uv.x * 1.4));
        // 晶面明暗折角
        float facet = clamp(0.45 + 0.55 * (1.0 - vCell.x) + strata * 0.32, 0.0, 1.0);
        // 璀璨金缮晶脉（沿晶格边界流动发光！）
        float veinPulse = 0.68 + 0.32 * sin(t * 2.8 + uv.x * 7.0 - uv.y * 5.0);
        float goldVein = exp(-vCell.y * 13.0) * veinPulse;

        vec3 cRock = mix(vec3(0.34, 0.21, 0.09), vec3(0.74, 0.50, 0.18), facet);
        vec3 cGold = vec3(1.00, 0.86, 0.36);
        vec3 res = cRock + cGold * goldVein * 0.95;

        // 棱面斜向流光扫过
        float glintPos = fract(t * 0.32) * 2.6 - 0.8;
        float dGlint = ((uv.x + uv.y * 0.7) - glintPos) / 0.15;
        float glint = exp(-(dGlint * dGlint));
        res += vec3(1.00, 0.94, 0.66) * glint * (0.28 + 0.45 * facet);
        glowAccent = vec3(1.00, 0.86, 0.38);
        return res;
    } else {
        // ── 末影 ENDER：深邃星渊紫 + 霓虹紫罗兰×星辉青紫极光涡旋 + 闪烁星尘 ──
        vec2 dCenter = uv - vec2(0.5, 0.5);
        float rad = length(dCenter);
        float ang = atan(dCenter.y, dCenter.x);
        float swirl = sin(ang * 3.0 + rad * 11.0 - t * 2.4) * 0.5 + 0.5;
        float neb = hudFbm2(vec2(uv.x * 5.0 + cos(t * 0.7) * 0.4, uv.y * 5.0 + sin(t * 0.6) * 0.4));
        float aurora = smoothstep(0.18, 0.88, swirl * 0.52 + neb * 0.58);

        vec3 c0 = vec3(0.24, 0.06, 0.48);
        vec3 c1 = vec3(0.74, 0.18, 0.98);
        vec3 c2 = vec3(0.42, 0.86, 1.00);
        vec3 res = mix(c0, c1, aurora);
        // 空间极光青紫丝带
        float dRift = (neb - 0.54 + 0.12 * sin(t * 1.9 + uv.x * 6.0)) / 0.085;
        float rift = exp(-(dRift * dRift));
        res += mix(vec3(0.96, 0.58, 1.00), c2, 0.45) * rift * 0.62;

        // 闪烁星尘微点
        vec2 stG = uv * 10.5;
        vec2 stCell = floor(stG);
        vec2 stF = fract(stG) - 0.5;
        float stRnd = hudHash21(stCell);
        float twink = 0.45 + 0.55 * sin(t * 5.5 + stRnd * 40.0);
        float star = step(0.78, stRnd) * exp(-dot(stF, stF) * 34.0) * twink;
        res += vec3(0.95, 0.90, 1.00) * star * 1.05;
        glowAccent = vec3(0.92, 0.56, 1.00);
        return res;
    }
}

float hudPickElem(vec4 arr, int idx) {
    if (idx <= 0) return arr.x;
    if (idx == 1) return arr.y;
    if (idx == 2) return arr.z;
    return arr.w;
}

void main() {
    vec2 sz = max(HudBoxSize, vec2(8.0, 8.0));
    vec2 uv = vUV;
    vec2 px = uv * sz;

    int nAct = int(floor(HudActCount + 0.5));
    int nWeak = int(floor(HudWeakCount + 0.5));
    bool hasAct = nAct > 0;
    bool hasWeak = nWeak > 0;

    int elemId = 0;
    bool isWeak = false;
    float minDivDist = 999.0;
    float mainDiagDist = 999.0;

    if (hasAct && hasWeak) {
        // 对角线 BL(0,1) -> TR(1,0): u + v = 1
        mainDiagDist = hudSegDist(px, vec2(0.0, sz.y), vec2(sz.x, 0.0));
        bool upper = (uv.x + uv.y) < 1.0;

        if (upper) {
            isWeak = false;
            float denom = max(0.0001, uv.x + uv.y);
            float tRay = clamp(uv.x / denom, 0.0, 0.9999);
            int idx = clamp(int(floor(tRay * float(nAct))), 0, nAct - 1);
            elemId = int(floor(hudPickElem(HudActElems, idx) + 0.5));
            for (int k = 1; k < 4; k++) {
                if (k >= nAct) break;
                float tk = float(k) / float(nAct);
                vec2 pDiag = vec2(tk * sz.x, (1.0 - tk) * sz.y);
                minDivDist = min(minDivDist, hudSegDist(px, vec2(0.0, 0.0), pDiag));
            }
        } else {
            isWeak = true;
            float du = 1.0 - uv.x;
            float dv = 1.0 - uv.y;
            float denom = max(0.0001, du + dv);
            float tRay = clamp(dv / denom, 0.0, 0.9999);
            int idx = clamp(int(floor(tRay * float(nWeak))), 0, nWeak - 1);
            elemId = int(floor(hudPickElem(HudWeakElems, idx) + 0.5));
            for (int k = 1; k < 4; k++) {
                if (k >= nWeak) break;
                float tk = float(k) / float(nWeak);
                vec2 pDiag = vec2(tk * sz.x, (1.0 - tk) * sz.y);
                minDivDist = min(minDivDist, hudSegDist(px, sz, pDiag));
            }
        }
    } else if (hasAct || hasWeak) {
        isWeak = hasWeak;
        int n = hasAct ? nAct : nWeak;
        vec4 arr = hasAct ? HudActElems : HudWeakElems;
        int idx = 0;

        if (n == 1) {
            idx = 0;
        } else if (n == 2) {
            idx = (uv.x < 0.5) ? 0 : 1;
            minDivDist = abs(px.x - sz.x * 0.5);
        } else if (n == 3) {
            // 3 个锐利纯三角形: 顶边中点 (0.5, 0) 连到底部左右角 (0, 1) 与 (1, 1)
            bool leftTri = (2.0 * uv.x + uv.y) < 1.0;
            bool rightTri = (2.0 * (1.0 - uv.x) + uv.y) < 1.0;
            idx = leftTri ? 0 : (rightTri ? 2 : 1);
            minDivDist = min(
                hudSegDist(px, vec2(sz.x * 0.5, 0.0), vec2(0.0, sz.y)),
                hudSegDist(px, vec2(sz.x * 0.5, 0.0), vec2(sz.x, sz.y))
            );
        } else {
            // 4 个小方格 (2x2)
            int cx = (uv.x < 0.5) ? 0 : 1;
            int cy = (uv.y < 0.5) ? 0 : 1;
            idx = cy * 2 + cx;
            minDivDist = min(abs(px.x - sz.x * 0.5), abs(px.y - sz.y * 0.5));
        }
        elemId = int(floor(hudPickElem(arr, idx) + 0.5));
    }

    vec3 glowAccent = vec3(1.0);
    vec3 col = hudElemColor(elemId, uv, glowAccent);

    // 柔和内暗角 + 顶部清透玻璃光泽（增强立体感而不显脏暗）
    float edgeV = smoothstep(0.0, 0.14, uv.x) * smoothstep(1.0, 0.86, uv.x)
                * smoothstep(0.0, 0.14, uv.y) * smoothstep(1.0, 0.86, uv.y);
    col *= (0.82 + 0.24 * edgeV);
    float dGlass = (uv.y - 0.10) / 0.11;
    float glassTop = exp(-(dGlass * dGlass)) * 0.18;
    col += vec3(0.95, 0.98, 1.00) * glassTop;

    // ── 弱点区：高辨识度晶裂纹路（锐利暗黑裂口 + 裂隙内透出元素灼光） ──
    if (isWeak) {
        // 轻微压低整体明度 10%，用高亮晶裂高光反衬出“破损脆弱感”
        col *= 0.88;
        vec2 warp = vec2(hudNoise2(uv * 8.0) - 0.5, hudNoise2(uv * 8.0 + 17.3) - 0.5) * 0.14;
        vec2 c1 = hudVoronoi((uv + warp) * 3.6 + vec2(1.4, 2.1), 0.92, 0.0);
        vec2 c2 = hudVoronoi((uv + warp * 0.7) * 6.8 + vec2(5.2, 3.7), 0.90, 0.0);

        float mainCrack = 1.0 - smoothstep(0.018, 0.055, c1.y);
        float subCrack  = (1.0 - smoothstep(0.012, 0.042, c2.y)) * smoothstep(0.28, 0.02, c1.y) * 0.85;
        float crackCore = clamp(max(mainCrack, subCrack), 0.0, 1.0);

        // 裂口边缘炽光微晕（仿佛晶体被击裂透出内能，酷炫且极易识别）
        float crackGlow = (1.0 - smoothstep(0.04, 0.14, c1.y)) * (1.0 - crackCore);
        float crackPulse = 0.78 + 0.22 * sin(HudTime * 4.0 + uv.x * 9.0 + uv.y * 7.0);
        col += mix(glowAccent, vec3(1.00, 0.98, 0.96), 0.45) * crackGlow * 0.62 * crackPulse;
        col = mix(col, vec3(0.03, 0.03, 0.05), crackCore * 0.92);
    }

    // ── 内部分割线（暗槽 + 银白细线） ──
    if (minDivDist < 2.2) {
        float darkSub = 1.0 - smoothstep(0.75, 1.55, minDivDist);
        float liteSub = 1.0 - smoothstep(0.15, 0.70, minDivDist);
        col = mix(col, vec3(0.04, 0.05, 0.08), darkSub * 0.88);
        col = mix(col, vec3(0.86, 0.92, 0.98), liteSub * 0.75);
    }

    // ── 主对角切割光刃（活性/弱点共存时） ──
    if (mainDiagDist < 3.0) {
        float darkMain = 1.0 - smoothstep(1.15, 2.20, mainDiagDist);
        float liteMain = 1.0 - smoothstep(0.25, 0.95, mainDiagDist);
        col = mix(col, vec3(0.03, 0.04, 0.06), darkMain * 0.96);
        col = mix(col, vec3(0.96, 0.98, 1.00), liteMain * 0.95);
    }

    // ── 方案 A 外框 + 左上/右下亮白 L 型战术角标 ──
    float dEdge = min(min(px.x, sz.x - px.x), min(px.y, sz.y - px.y));
    float outerBorder = 1.0 - smoothstep(0.55, 1.25, dEdge);
    float innerDark = (1.0 - smoothstep(1.30, 2.00, dEdge)) * (1.0 - outerBorder);
    col = mix(col, vec3(0.04, 0.05, 0.08), innerDark * 0.75);
    col = mix(col, vec3(0.78, 0.85, 0.94), outerBorder * 0.88);

    float arm = clamp(sz.x * 0.22, 4.0, 9.0);
    float tlTick = ((px.x < arm && px.y < 1.8) || (px.y < arm && px.x < 1.8)) ? 1.0 : 0.0;
    float brTick = ((px.x > sz.x - arm && px.y > sz.y - 1.8) || (px.y > sz.y - arm && px.x > sz.x - 1.8)) ? 1.0 : 0.0;
    col = mix(col, vec3(0.98, 0.99, 1.00), max(tlTick, brTick) * 0.95);

    fragColor = vec4(col, HudAlpha * vColor.a);
}

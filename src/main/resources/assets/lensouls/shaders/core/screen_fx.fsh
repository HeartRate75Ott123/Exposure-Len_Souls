#version 150

// ============================================================================
//  Len Souls - 屏幕后处理特效（统一一张）
//
//  在 AFTER_LEVEL（Iris 合成之后、清深度之前）画全屏四边形，输入是主帧缓冲的
//  颜色拷贝（DiffuseSampler），输出直接覆盖主帧缓冲。子效果全部由 uniform 驱动：
//    · 破碎镜面（SHARD）—— Voronoi 裂片错位 + 彩虹色散裂纹 + 碎片亮度差
//    · 径向拉伸（WARP）—— UV 向中心推进 + 沿径向多 tap 拖尾（隧道感）
//    · 色散（CHROMA）
//    · 径向速度线（STREAK，弱化使用）
//    · 扩散圆环（RIPPLE，可走彩虹棱镜色）
//    · 暗角染色（TINT，带呼吸脉冲）
//    · RGB 脉冲（RGB，三通道错拍呼吸 + 朝外推的彩色脉冲环，边缘最强）
//    · 椭圆羽化蒙版（MASK，把上面这些子效果裁进一个边缘羽化的椭圆里，
//      前沿可推进/后退 —— 时空回溯"四周覆盖 / 中心褪去"用的就是这一层）
//    · 全屏闪光（FLASH，画在蒙版之后：白场始终整屏，负责盖住传送那一帧）
// ============================================================================

in vec2 vUV;
out vec4 fragColor;

uniform sampler2D DiffuseSampler;
uniform sampler2D RecallSampler;
uniform float FxHistory;
uniform vec4 FxShutter;

uniform vec2  FxScreenSize;
uniform float FxTime;

uniform float FxWarp;
uniform vec2  FxWarpCenter;
uniform float FxChroma;
uniform float FxStreak;

uniform float FxShard;       // 0..1 破碎镜面强度
uniform float FxShardPhase;  // 0..1 碎裂推进（0=完好，1=全脱落）
uniform float FxShardRestore; // 0..1 复位：碎块错位与裂缝平滑收回原位
uniform float FxPrism;       // 0..1 涟漪是否走彩虹棱镜色

uniform float FxRgb;           // 0..1 RGB 脉冲（三通道错拍呼吸 + 色相跑马灯，边缘最强）

uniform float FxBlurH;         // 0..1 横向失焦（只沿 X 方向扩散）
uniform float FxViewfinder;    // 0..1 取景框整体不透明度
uniform float FxViewfinderOpen; // 0..1 取景框开合（0 = 刚出现/外扩，1 = 定格收紧）


uniform float FxFlash;
uniform vec3  FxFlashColor;

uniform vec4  FxTint;
uniform vec4  FxRipple;      // xy=中心，z=半径，w=强度
uniform vec3  FxRippleColor;

// ── 椭圆羽化蒙版 ────────────────────────────────────────────────────────────
//  FxMask       0..1  蒙版强度（0 = 不裁切，整屏都是特效；1 = 完全按椭圆裁切）
//  FxMaskEdge         羽化带中心处的"椭圆归一化半径"：0 = 屏幕中心，1 = 椭圆边界
//  FxMaskSoft         羽化带半宽（以椭圆归一化半径为单位）
//  FxMaskAlpha  0..1  蒙版内特效的整体不透明度（0 = 只剩原画面，1 = 全实）
//  FxMaskRadius       椭圆半轴（uv 归一化：0.5 = 半屏）
//  FxMaskCenter       椭圆中心（uv）
//  前沿(FxMaskEdge)小 → 只剩外圈有特效；前沿大 → 圈外也退干净，整屏回到原画面。
//  因此同一个公式，前沿从大到小收 = 从四周向中心覆盖；从小到大推 = 中心先褪、逐圈向外退。
//  FxMaskAlpha 与前沿正交：前沿管"盖到哪"，它管"盖到的地方有多实"，入场两者一起走才不突兀。
uniform float FxMask;
uniform float FxMaskEdge;
uniform float FxMaskSoft;
uniform float FxMaskAlpha;
uniform vec2  FxMaskRadius;
uniform vec2  FxMaskCenter;

// ── 镜像迷宫 / 经验罐头扩展效果 ─────────────────────────────────────────────
uniform float FxNauseaWarp;  // 0..1 自定义低频流体波纹扭曲 + 暗红呼吸边缘（不挂原版反胃）
uniform float FxGlitch;      // 0..1 水平条带 UV 错位 + RGB 红青色偏撕裂 + 扫描线雪花
uniform float FxFadeBlur;    // 0..1 全向多 tap 模糊（入维过渡）
uniform vec2 FxPlasma;       // 覆盖进度、跨维连续时间
uniform vec4 FxParryDistort; // x=圆环半径(按屏高归一化), y=径向空间折射, z=热浪扰动, w=棱镜色散
uniform vec2 FxParryCenter;  // 3D 气浪投影到屏幕的 UV 中心

float saturate(float x) { return clamp(x, 0.0, 1.0); }

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

vec3 sceneAt(vec2 uv) {
    return texture(DiffuseSampler, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
}

/** 棱镜彩虹（0..1 三通道相位错开） */
vec3 rainbow(float phase) {
    return 0.5 + 0.5 * cos(6.2831853 * (vec3(0.0, 0.3333, 0.6667) + phase));
}

// ── 取景框用的 SDF 线工具（屏幕中心坐标系，已做宽高比校正） ──

/** 一条线（d = 到线心的有符号距离），halfW = 半宽，边缘 0.0025 软化（抗锯齿） */
float vfLine(float d, float halfW) {
    return 1.0 - smoothstep(halfW, halfW + 0.0025, abs(d));
}

/** 沿某方向从 0 到 -len 的一段（两端都软化），用于取景框四角的"臂" */
float vfSpan(float v, float len) {
    return smoothstep(-len - 0.0035, -len + 0.0035, v) * (1.0 - smoothstep(-0.0035, 0.0035, v));
}

/** 5 波段能量守恒柯西光谱色散采样（仅在碎片倒角边带调用，每通道权重之和恒为 1.0） */
vec3 spectralSample(sampler2D tex, vec2 uv, vec2 shift) {
    vec3 c0 = texture(tex, clamp(uv - shift * 1.00, vec2(0.001), vec2(0.999))).rgb; // 红
    vec3 c1 = texture(tex, clamp(uv - shift * 0.50, vec2(0.001), vec2(0.999))).rgb; // 琥珀
    vec3 c2 = texture(tex, clamp(uv,                vec2(0.001), vec2(0.999))).rgb; // 绿
    vec3 c3 = texture(tex, clamp(uv + shift * 0.50, vec2(0.001), vec2(0.999))).rgb; // 青
    vec3 c4 = texture(tex, clamp(uv + shift * 1.00, vec2(0.001), vec2(0.999))).rgb; // 蓝紫
    return c0 * vec3(0.50, 0.05, 0.00)
         + c1 * vec3(0.35, 0.25, 0.00)
         + c2 * vec3(0.15, 0.40, 0.15)
         + c3 * vec3(0.00, 0.25, 0.35)
         + c4 * vec3(0.00, 0.05, 0.50);
}

/** 倒角断面定向光学棱镜光谱（外刃暖金红 -> 中段镜青 -> 内沿晶体靛紫，克制不花哨） */
vec3 prismSpectrum(float pos) {
    float p = clamp(pos, 0.0, 1.0);
    vec3 warm = vec3(1.00, 0.52, 0.28);
    vec3 cyan = vec3(0.36, 0.94, 0.98);
    vec3 cool = vec3(0.48, 0.56, 1.00);
    vec3 mid = mix(warm, cyan, smoothstep(0.05, 0.52, p));
    return mix(mid, cool, smoothstep(0.48, 0.96, p));
}

/**
 * 真实不规则多边形玻璃碎裂（极坐标非线性径向压缩 + 周期无缝 Voronoi）：
 * - 中心冲击点密碎、外围大块，碎片面积差异 8~12 倍，彻底告别均匀瓷砖感；
 * - 极坐标雅可比还原屏幕空间倒角法线，划分「外切刃 / 内倒角棱镜带 / 全内反射压边」三层厚玻璃断面；
 * - 前摇（phase 0..1）：裂纹从中心蛛网状向外蔓延，每片获得独立倒角折射、边缘色散与菲涅尔反光；
 * - 落点（phase > 1）：碎片由内向外沿裂纹断开、缩小、独立旋转飞离，
 *   碎片内部映着传送前一刹那的旧世界（RecallSampler），裂开空出的区域背后 100% 露出清晰新世界。
 */
vec2 shatterGlass(vec2 uv, float strength, float phase, float restore,
                  out float shardMask, out float bevelSpec, out float fresnelVal,
                  out float dispAmt, out float crackedMask, out vec2 refractDir,
                  out vec2 prismDir, out float bevelBand, out float bevelPos,
                  out float tirDark, out float prismGlow) {
    vec2 aspect = vec2(FxScreenSize.x / max(FxScreenSize.y, 1.0), 1.0);
    vec2 sq = vec2(uv.x * aspect.x, uv.y);
    vec2 impact = vec2(0.5 * aspect.x + 0.035, 0.5 - 0.025);
    vec2 rel = sq - impact;
    float rad = length(rel);
    float ang = atan(rel.y, rel.x);

    // 极坐标非线性压缩：中心密碎尖锐，外围宽大不规则玻璃块
    float angSegs = 9.0;
    float rLog = log(1.0 + rad * 5.2) * 2.55;
    float aCoord = (ang / 6.2831853 + 0.5) * angSegs;
    vec2 gp = vec2(rLog, aCoord);
    vec2 gi = floor(gp);
    vec2 gf = fract(gp);

    float d1 = 8.0;
    float d2 = 8.0;
    vec2 bestCell = vec2(0.0);
    vec2 rBest = vec2(0.0);
    vec2 rSecond = vec2(0.0);

    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(float(x), float(y));
            vec2 cell = gi + g;
            // 角度方向周期环绕，彻底消除 ±PI 接缝
            vec2 wrappedCell = vec2(cell.x, mod(cell.y + angSegs * 4.0, angSegs));
            vec2 o = hash22(wrappedCell + vec2(3.7, 9.1));
            // 径向与角向抖动幅度不同，拉出更自然的放射状尖楔碎片
            o = vec2(0.16 + 0.68 * o.x, 0.14 + 0.72 * o.y);
            vec2 rv = g + o - gf;
            float d = length(rv);
            if (d < d1) {
                d2 = d1;
                rSecond = rBest;
                d1 = d;
                rBest = rv;
                bestCell = wrappedCell;
            } else if (d < d2) {
                d2 = d;
                rSecond = rv;
            }
        }
    }

    // 精确到最近裂纹边界的有符号垂直距离（比简单 d2 - d1 锐利平整得多）
    vec2 midEdge = 0.5 * (rBest + rSecond);
    vec2 edgeN = normalize(rSecond - rBest + vec2(1.0e-5));
    float edgeDist = dot(midEdge, edgeN);

    vec2 h = hash22(bestCell + vec2(17.3, 41.7));
    vec2 h2 = hash22(bestCell + vec2(53.1, 11.9));
    vec2 radDir = rad > 1.0e-4 ? (rel / rad) : (h * 2.0 - 1.0);
    vec2 tanDir = vec2(-radDir.y, radDir.x);
    // 极坐标雅可比映射到屏幕空间：获得严格垂直于每条多边形裂纹的倒角法线
    float dR = 13.26 / (1.0 + rad * 5.2);
    float dT = angSegs / (6.2831853 * max(rad, 0.035));
    vec2 screenEdgeN = normalize(radDir * (edgeN.x * dR) + tanDir * (edgeN.y * dT) + vec2(1.0e-5));

    float keep = 1.0 - clamp(restore, 0.0, 1.0);

    // 前摇裂纹由中心向四周蔓延前沿
    float pCharge = clamp(phase, 0.0, 1.0);
    float reach = pCharge * 1.48;
    float radialGrow = 1.0 - smoothstep(reach - 0.24, reach + 0.04, rad);
    crackedMask = radialGrow * strength * keep;

    // 落点由内向外错峰引爆飞散（中心先炸开露出新世界，外围大片玻璃紧随飞离）
    float burst = max(phase - 1.0, 0.0);
    float delay = clamp(rad * 0.44 + (h.y - 0.5) * 0.14, 0.0, 0.56);
    float fly = smoothstep(delay, delay + 0.64, burst);
    float flyEase = fly * fly * (3.0 - 2.0 * fly);

    // 每片独立的玻璃折射方向 + 沿真实切边法线展开的倒角棱镜方向
    vec2 tiltDir = normalize((h * 2.0 - 1.0) + radDir * 0.55);
    refractDir = tiltDir;
    prismDir = normalize(screenEdgeN * 0.82 + tiltDir * 0.18 + vec2(1.0e-5));
    float refractMag = (0.008 + 0.014 * h2.x) * crackedMask + 0.020 * flyEase * keep;

    // 落点飞离：沿裂纹切开缝隙并向外平移 + 绕片心微旋（缩小露出清晰新世界）
    float gapOpen = flyEase * (0.34 + 0.22 * h.x) * keep;
    float crackLineW = mix(0.016, 0.032, pCharge);

    float inPiece = 1.0;
    if (burst > 0.001) {
        inPiece = smoothstep(gapOpen, gapOpen + 0.024, edgeDist)
                * (1.0 - smoothstep(0.62, 0.98, flyEase));
    }
    shardMask = inPiece * strength * keep;

    // 三层厚玻璃断面结构（统一基于屏幕空间法线受光，落点严格随碎片退散、绝不留空心丝）
    float signedEdge = edgeDist - gapOpen;
    float activeEdge = abs(signedEdge);
    float pieceEdgeFade = burst > 0.001 ? smoothstep(0.04, 0.26, inPiece) : 1.0;
    float bevelLight = 0.45 + 0.55 * dot(screenEdgeN, normalize(vec2(-0.55, 0.83)));

    // ① 外切刃（收窄防洗白，保留锋利玻璃高光）
    float rimW = crackLineW * 0.55;
    bevelSpec = (1.0 - smoothstep(rimW * 0.15, rimW * 1.15, activeEdge))
              * bevelLight * crackedMask * pieceEdgeFade;

    // ② 内倒角棱镜带（仅位于碎片内侧，承接 5 波段色散与定向光学火彩）
    float bevelW = mix(0.052, 0.092, pCharge) + 0.028 * flyEase * keep;
    float bevelNorm = signedEdge / max(bevelW, 1.0e-4);
    bevelPos = clamp(bevelNorm, 0.0, 1.0);
    float innerFadeIn = smoothstep(-crackLineW * 0.25, crackLineW * 0.45, signedEdge);
    float innerFadeOut = 1.0 - smoothstep(bevelW * 0.30, bevelW, signedEdge);
    bevelBand = innerFadeIn * innerFadeOut * crackedMask * pieceEdgeFade;

    // ③ 全内反射压边（紧贴倒角内沿的微弱深青吸光，衬出实体玻璃厚度）
    float heelDark = smoothstep(0.32, 0.72, bevelPos) * (1.0 - smoothstep(0.76, 1.22, bevelNorm));
    float unlitRim = (1.0 - bevelLight) * (1.0 - smoothstep(0.0, bevelW * 0.55, activeEdge));
    tirDark = clamp(heelDark * 0.65 + unlitRim * 0.50, 0.0, 1.0) * crackedMask * pieceEdgeFade;

    // 掠射角菲涅尔玻璃反光（大片外围玻璃与正在倾斜飞离的碎片更明显）
    float tiltAngle = clamp(0.18 * crackedMask + 0.72 * flyEase * (0.65 + 0.35 * h2.y), 0.0, 1.0);
    float sheenLine = exp(-abs(dot(rel, normalize(vec2(0.75, -0.66))) - (h.x - 0.5) * 0.65 - flyEase * 0.28) * 18.0);
    fresnelVal = (0.12 + 0.36 * tiltAngle * tiltAngle + 0.26 * sheenLine * tiltAngle) * inPiece * crackedMask;

    // 边缘棱镜色散强度（集中在内倒角带与倾斜切刃，碎片平坦内部保持通透清晰）
    float bevelDisp = bevelBand * (0.72 + 0.28 * tiltAngle);
    dispAmt = (0.0016 * crackedMask + 0.020 * bevelDisp + 0.0045 * bevelSpec + 0.0032 * flyEase * inPiece) * strength;

    // 定向光学火彩权重（仅在受光倒角面与高速翻转边亮起）
    float litAngle = pow(clamp(bevelLight, 0.0, 1.0), 1.65);
    prismGlow = bevelBand * (0.40 + 0.60 * litAngle) * (0.68 + 0.32 * tiltAngle);

    // 计算碎片内部的采样 UV（整体微折射 + 倒角斜面楔形折偏；落点叠加径向飞移与微旋）
    float spin = (h.x - 0.5) * 0.42 * flyEase * keep;
    float cs = cos(spin);
    float sn = sin(spin);
    vec2 spun = vec2(rel.x * cs - rel.y * sn, rel.x * sn + rel.y * cs);
    vec2 flyShift = radDir * (0.14 + 0.18 * h2.x) * flyEase * keep;
    vec2 bevelBend = prismDir * (0.011 * bevelBand * (0.65 + 0.35 * h2.y) * keep);
    vec2 refractedSq = impact + mix(rel, spun, flyEase) - flyShift + tiltDir * refractMag + bevelBend;
    return vec2(refractedSq.x / aspect.x, refractedSq.y);
}

/** 径向拉伸 + 沿径向拖尾 */
vec3 warpedSample(vec2 uv, float warp, vec2 center) {
    if (warp <= 0.001) return sceneAt(uv);

    vec2 aspect = vec2(FxScreenSize.x / max(FxScreenSize.y, 1.0), 1.0);
    vec2 d = (uv - center) * aspect;
    vec2 dirv = normalize(d + vec2(1.0e-5));

    vec2 base = center + (uv - center) * (1.0 - 0.10 * warp);

    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 6; i++) {
        float fi = float(i) / 5.0;
        vec2 suv = base + (dirv * fi * (warp * 0.075)) / aspect;
        float w = 1.0 - 0.72 * fi;
        acc += sceneAt(suv) * w;
        wsum += w;
    }
    return acc / max(wsum, 1.0e-3);
}

float lsClotField(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = smoothstep(vec2(0.0), vec2(1.0), fract(p));
    return mix(mix(hash22(cell).x, hash22(cell + vec2(1,0)).x, f.x),
               mix(hash22(cell + vec2(0,1)).x, hash22(cell + 1.0).x, f.x), f.y);
}

// 沿用 ncorp_plasma 的暗核、动脉红和液膜高光。前沿按画幅合拢，液泡保持等比。
vec3 lsExitPlasma(vec3 scene, vec2 uv, vec2 ratio) {
    float k = FxPlasma.x;
    float t = FxPlasma.y;
    vec2 p = (uv - 0.5) * ratio;
    vec2 q = p * 4.6 + vec2(0.0, t * 0.75);
    vec2 flow = vec2(lsClotField(q + t * 0.46), lsClotField(q - t * 0.31 + 7.9));
    q += 1.25 * (flow - 0.5);
    float pulp = 0.56 * lsClotField(q) + 0.29 * lsClotField(q * 2.07 + 13.7)
               + 0.15 * lsClotField(q * 4.28 + 4.1);
    vec2 edge = abs(uv * 2.0 - 1.0);
    float radius = mix(max(edge.x, edge.y), length(edge), 0.70);
    float front = radius - 1.29 + k * 1.45;
    float film = front + (pulp - 0.5) * 0.65 + (flow.x - 0.5) * 0.16;
    // 从液膜前沿甩出的大小液滴
    vec2 grid = p * 16.0 + vec2(0.0, t * 2.6);
    vec2 seed = hash22(floor(grid));
    float drop = length(fract(grid) - 0.5 + (seed - 0.5) * 0.55);
    float bead = 0.21 * seed.x * seed.x - drop - 0.25 * (1.0 - smoothstep(-0.32, -0.04, front));
    film = max(film, bead * 0.32);
    float seal = smoothstep(0.84, 0.99, k);
    float mask = mix(smoothstep(-0.012, 0.012, film), 1.0, seal) * smoothstep(0.0, 0.16, k);
    float ridge = exp(-abs(film) * 20.0) * (1.0 - seal);
    float gloss = exp(-abs(film - 0.014) * 145.0) * smoothstep(0.23, 0.76, flow.y) * (1.0 - seal);
    vec3 ink = mix(vec3(0.12, 0.004, 0.016), vec3(0.88, 0.032, 0.105),
                   saturate(0.70 * ridge + 0.62 * smoothstep(0.34, 0.86, pulp)));
    ink *= 1.0 - 0.48 * seal;
    ink += vec3(1.00, 0.58, 0.64) * gloss;
    if (k >= 0.99) return ink;
    return mix(scene, ink, mask);
}

void main() {
    vec2 center = FxWarpCenter;
    vec2 aspect = vec2(FxScreenSize.x / max(FxScreenSize.y, 1.0), 1.0);

    // 屏幕抖动不走这里：{@code CameraShake} 直接抖相机角度（后处理里偏移采样太不明显，实测看不出）
    vec2 uv = vUV;
    vec2 lsOffset = (vUV - FxShutter.xy) * aspect;
    float lsRadius = length(lsOffset);
    float lsPhase = FxShutter.z;
    float lsPower = (FxShard > 0.001 ? 0.0 : FxShutter.w) * (1.0 - smoothstep(0.12, 0.42, lsRadius));
    float lsWave = lsPower > 0.001 ? exp(-abs(lsRadius - (0.035 + 0.38 * lsPhase)) * 60.0) : 0.0;
    uv += lsOffset / aspect * (0.032 * lsPower * lsWave * (1.0 - lsPhase));

    // ---- 虚与实 · 近战弹反气浪空间折射与热浪扰动（全羽化无硬边） ----
    float pdChroma = 0.0;
    vec2 pdChromaDir = vec2(1.0, 0.0);
    if (FxParryDistort.y > 0.001 || FxParryDistort.z > 0.001) {
        vec2 pdOff = (vUV - FxParryCenter) * aspect;
        float pdR = length(pdOff);
        vec2 pdDir = pdR > 1.0e-4 ? (pdOff / pdR) : vec2(1.0, 0.0);
        float pdTarget = max(0.02, FxParryDistort.x);
        float pdBandW = mix(0.065, 0.135, clamp(pdTarget * 2.2, 0.0, 1.0));
        float pdDiff = (pdR - pdTarget) / pdBandW;
        float pdEnv = exp(-(pdDiff * pdDiff)) * smoothstep(0.015, 0.065, pdR);
        float pdLens = (-pdDiff) * exp(-0.65 * pdDiff * pdDiff);

        vec2 pdHeatCoord = pdOff * 14.0 - pdDir * (FxTime * 3.8) + vec2(0.0, -FxTime * 2.4);
        vec2 pdHaze = vec2(
            lsClotField(pdHeatCoord) - 0.5,
            lsClotField(pdHeatCoord * 1.35 + vec2(7.3, 4.1)) - 0.5
        ) * 2.0;
        float pdTrail = smoothstep(max(0.01, pdTarget - 0.22), pdTarget, pdR)
                      * (1.0 - smoothstep(pdTarget, pdTarget + 0.12, pdR));

        vec2 pdShift = (pdDir * (pdLens * 0.036 * FxParryDistort.y)
                      + pdHaze * (0.011 * FxParryDistort.z * max(pdEnv, pdTrail * 0.72))) / aspect;
        uv = clamp(uv + pdShift, vec2(0.001), vec2(0.999));
        pdChroma = FxParryDistort.w * pdEnv;
        pdChromaDir = pdDir / aspect;
    }

    // ---- 镜像迷宫：自定义类反胃波纹扭曲（双频正弦流体摆动 + 轻微旋涡） ----
    if (FxNauseaWarp > 0.001) {
        float nw = saturate(FxNauseaWarp);
        vec2 cOff = uv - vec2(0.5);
        float cLen = length(cOff);
        float waveX = sin(uv.y * 11.0 + FxTime * 3.4) * 0.018
                    + sin(uv.y * 23.0 - FxTime * 5.2) * 0.007;
        float waveY = cos(uv.x * 9.5 + FxTime * 2.9) * 0.016
                    + cos(uv.x * 19.0 - FxTime * 4.7) * 0.006;
        float swirl = sin(FxTime * 2.4 + cLen * 6.0) * 0.085 * nw;
        float cs = cos(swirl);
        float sn = sin(swirl);
        vec2 rotOff = vec2(cOff.x * cs - cOff.y * sn, cOff.x * sn + cOff.y * cs);
        uv = vec2(0.5) + rotOff * (1.0 - 0.055 * nw * (0.5 + 0.5 * sin(FxTime * 3.8)))
           + vec2(waveX, waveY) * nw;
    }

    // ---- 镜像迷宫：Glitch 水平条带错位 ----
    float glitchBar = 0.0;
    float glitchSeed = floor(FxTime * 24.0);
    if (FxGlitch > 0.001) {
        float band = floor(uv.y * 26.0);
        vec2 bh = hash22(vec2(band, glitchSeed));
        float fxBarActive = step(1.0 - clamp(FxGlitch * 0.85, 0.0, 0.92), bh.x);
        float shift = (bh.y - 0.5) * 0.11 * FxGlitch * fxBarActive;
        uv.x = fract(uv.x + shift);
        glitchBar = fxBarActive;
    }

    // ---- 真实不规则玻璃碎裂（时空回溯：前摇裂纹折射 / 落点碎片映旧世界、背后透清晰新世界） ----
    float shardMask = 0.0;
    float bevelSpec = 0.0;
    float fresnelVal = 0.0;
    float dispAmt = 0.0;
    float crackedMask = 0.0;
    vec2 refractDir = vec2(1.0, 0.0);
    vec2 prismDir = vec2(1.0, 0.0);
    float bevelBand = 0.0;
    float bevelPos = 0.0;
    float tirDark = 0.0;
    float prismGlow = 0.0;
    vec2 shardUv = uv;
    if (FxShard > 0.001) {
        shardUv = shatterGlass(uv, FxShard, FxShardPhase, FxShardRestore,
                shardMask, bevelSpec, fresnelVal, dispAmt, crackedMask, refractDir,
                prismDir, bevelBand, bevelPos, tirDark, prismGlow);
        // 前摇阶段（未传送）直接让主采样走玻璃折射 UV；落点阶段（已传送）主背景保持清晰正常的新世界！
        if (FxHistory < 0.5) {
            uv = mix(uv, shardUv, crackedMask);
        }
    }

    vec2 d = (uv - center) * aspect;
    float r = length(d);

    // ---- 拉伸 + 色散 ----
    vec3 col;
    if (FxChroma > 0.001) {
        float ca = 0.035 * FxChroma;
        vec2 uvR = center + (uv - center) * (1.0 - ca);
        vec2 uvB = center + (uv - center) * (1.0 + ca);
        col.r = warpedSample(uvR, FxWarp, center).r;
        col.g = warpedSample(uv, FxWarp, center).g;
        col.b = warpedSample(uvB, FxWarp, center).b;
    } else {
        col = warpedSample(uv, FxWarp, center);
    }

    if (pdChroma > 0.001) {
        vec2 cOff = pdChromaDir * (0.0075 * pdChroma);
        col.r = mix(col.r, sceneAt(uv - cOff).r, 0.78);
        col.b = mix(col.b, sceneAt(uv + cOff).b, 0.78);
    }

    // ---- 横向失焦（镜头散光/脱焦：只沿水平方向做多 tap 扩散，垂直方向不动） ----
    if (FxBlurH > 0.001) {
        // 峰值约 ±3% 屏宽（5 个 tap × 0.006），再大就成了"糊成一片"
        float amt = FxBlurH * 0.006;
        vec3 acc = col;
        float wsum = 1.0;
        for (int i = 1; i <= 5; i++) {
            float fi = float(i) / 5.0;
            float w = 1.0 - 0.68 * fi;
            acc += sceneAt(uv + vec2(amt * fi, 0.0)) * w;
            acc += sceneAt(uv - vec2(amt * fi, 0.0)) * w;
            wsum += 2.0 * w;
        }
        col = acc / wsum;
    }

    // ---- 全向渐强模糊（进维切场过渡） ----
    if (FxFadeBlur > 0.001) {
        float b = saturate(FxFadeBlur) * 0.016;
        vec3 bAcc = col * 0.22;
        float bW = 0.22;
        vec2 dirs[8] = vec2[8](
            vec2(1.0, 0.0), vec2(-1.0, 0.0), vec2(0.0, 1.0), vec2(0.0, -1.0),
            vec2(0.707, 0.707), vec2(-0.707, 0.707), vec2(0.707, -0.707), vec2(-0.707, -0.707)
        );
        for (int k = 0; k < 8; k++) {
            bAcc += sceneAt(uv + dirs[k] * b * 0.55) * 0.055;
            bAcc += sceneAt(uv + dirs[k] * b * 1.15) * 0.0425;
            bW += 0.0975;
        }
        col = bAcc / bW;
        // 同步轻压暗，平滑遮住维度加载帧
        col *= 1.0 - 0.58 * saturate(FxFadeBlur);
    }

    // ---- 镜像迷宫 Glitch RGB 撕裂 + 暗红噪点扫描线 ----
    if (FxGlitch > 0.001) {
        float gSplit = FxGlitch * (0.014 + 0.022 * glitchBar);
        float rS = sceneAt(uv + vec2(gSplit, 0.0)).r;
        float bS = sceneAt(uv - vec2(gSplit, 0.0)).b;
        col.r = mix(col.r, rS, saturate(FxGlitch * 0.95));
        col.b = mix(col.b, bS, saturate(FxGlitch * 0.95));
        float scan = 0.5 + 0.5 * sin(uv.y * FxScreenSize.y * 0.9 + FxTime * 48.0);
        float grain = hash22(uv * 320.0 + vec2(glitchSeed * 1.7, FxTime * 13.0)).x;
        col += vec3(0.45, 0.03, 0.06) * glitchBar * FxGlitch * 0.35;
        col *= 1.0 - 0.22 * FxGlitch * scan;
        col += (grain - 0.5) * 0.14 * FxGlitch;
    }

    // ---- 类反胃暗红呼吸暗角 ----
    if (FxNauseaWarp > 0.001) {
        float nVig = smoothstep(0.25, 0.95, r);
        float nPulse = 0.68 + 0.32 * sin(FxTime * 4.5);
        col = mix(col, vec3(0.18, 0.015, 0.028), saturate(FxNauseaWarp * nVig * nPulse * 0.62));
    }

    // ---- 真实玻璃碎裂合成（档位 A·克制晶体光学）：倒角 5 波段色散 + 全内反射压边 + 定向火彩 + 锐利冷银切刃 ----
    if (FxShard > 0.001) {
        float prismCtrl = saturate(FxPrism);
        float prismScale = 0.45 + 0.55 * prismCtrl;
        vec2 dispVec = (prismDir / aspect) * (dispAmt * prismScale);
        vec3 glassTint = vec3(0.84, 0.94, 1.00);
        vec3 tirTint = vec3(0.76, 0.88, 0.96);
        vec3 causticCol = prismSpectrum(bevelPos + (refractDir.x - refractDir.y) * 0.08);
        vec3 rimCol = mix(vec3(0.76, 0.92, 1.00), vec3(0.98, 0.99, 1.00), clamp(bevelSpec * 1.25, 0.0, 1.0));

        if (FxHistory > 0.5) {
            // 落点：底层 col 保持清晰正常的新世界；前景仍在空中的玻璃碎片映出传送前的旧世界（RecallSampler）
            vec2 hUv = clamp(shardUv, vec2(0.002), vec2(0.998));
            float inBounds = smoothstep(0.0, 0.03, shardUv.x) * smoothstep(0.0, 0.03, shardUv.y)
                           * smoothstep(0.0, 0.03, 1.0 - shardUv.x) * smoothstep(0.0, 0.03, 1.0 - shardUv.y);
            float pieceMix = clamp(shardMask * inBounds, 0.0, 1.0);

            // 双界面折射：飞离碎片外轮廓极窄半透明区轻折射背后新世界，消除 2D 贴片感
            float edgeRim = 4.0 * pieceMix * (1.0 - pieceMix);
            if (edgeRim > 0.01) {
                vec2 bgShift = (prismDir / aspect) * (0.0095 * edgeRim * prismScale);
                vec3 bgRef;
                bgRef.r = sceneAt(vUV - bgShift).r;
                bgRef.g = sceneAt(vUV).g;
                bgRef.b = sceneAt(vUV + bgShift).b;
                col = mix(col, bgRef, clamp(edgeRim * 0.72, 0.0, 0.72));
            }

            vec3 oldWorld;
            if (bevelBand > 0.01) {
                oldWorld = spectralSample(RecallSampler, hUv, dispVec);
            } else {
                oldWorld.r = texture(RecallSampler, clamp(hUv - dispVec, vec2(0.001), vec2(0.999))).r;
                oldWorld.g = texture(RecallSampler, hUv).g;
                oldWorld.b = texture(RecallSampler, clamp(hUv + dispVec, vec2(0.001), vec2(0.999))).b;
            }
            // 全内反射厚玻璃压边 + 轻微冷玻璃染色 + 掠射角菲涅尔反光
            oldWorld *= mix(vec3(1.0), tirTint, tirDark * 0.42);
            oldWorld = mix(oldWorld, oldWorld * glassTint + vec3(0.11, 0.18, 0.26), fresnelVal * 0.60);
            oldWorld += vec3(0.88, 0.96, 1.00) * fresnelVal * 0.28;

            col = mix(col, oldWorld, pieceMix);
            // 克制晶体定向火彩 + 防洗白冷银切刃高光（钳制峰值避免光影 Bloom 过曝）
            vec3 edgeAdd = causticCol * (prismGlow * (0.24 + 0.11 * prismCtrl) * inBounds)
                         + rimCol * ((bevelSpec * 0.42 + bevelSpec * bevelSpec * 0.18) * inBounds);
            col += min(edgeAdd * FxShard, vec3(0.68));
        } else {
            // 前摇：内倒角 5 波段真实色散 + 全内反射微压边 + 克制火彩 + 锐利冷银切刃
            vec3 dispCol;
            if (bevelBand > 0.01) {
                dispCol = spectralSample(DiffuseSampler, uv, dispVec);
            } else {
                dispCol.r = sceneAt(uv - dispVec).r;
                dispCol.g = col.g;
                dispCol.b = sceneAt(uv + dispVec).b;
            }
            float dispMix = clamp(crackedMask * (0.78 + 0.18 * bevelBand), 0.0, 0.96);
            col = mix(col, dispCol, dispMix);
            col *= mix(vec3(1.0), tirTint, tirDark * 0.34);
            col += vec3(0.84, 0.94, 1.00) * fresnelVal * 0.22;
            vec3 edgeAdd = causticCol * (prismGlow * (0.22 + 0.11 * prismCtrl))
                         + rimCol * (bevelSpec * 0.40 + bevelSpec * bevelSpec * 0.18);
            col += min(edgeAdd * FxShard, vec3(0.64));
        }
    }

    // ---- 径向速度线（弱化：只做极细的辅助动感） ----
    if (FxStreak > 0.001) {
        float mask = smoothstep(0.12, 0.55, r) * (1.0 - smoothstep(0.72, 1.05, r));
        if (mask > 0.0) {
            float ang = atan(d.y, d.x);
            float n1 = sin(ang * 74.0 + FxTime * 9.0) * 0.5 + 0.5;
            float n2 = sin(ang * 29.0 - FxTime * 5.0 + 1.7) * 0.5 + 0.5;
            float streak = pow(n1, 9.0) * 0.55 + pow(n2, 11.0) * 0.35;
            col += vec3(0.62, 0.88, 1.00) * streak * mask * FxStreak * 0.32;
        }
    }

    // ---- 扩散圆环（可切彩虹棱镜色） ----
    if (FxRipple.w > 0.001) {
        vec2 rd = (vUV - FxRipple.xy) * aspect;
        float rr = length(rd);
        float w = max(0.006, FxRipple.z * 0.10 + 0.012);
        // 平方写成乘法：GLSL 的 pow(x,y) 在 x<0 时未定义，而环内侧 (rr - 半径) 恒为负
        float rt = (rr - FxRipple.z) / w;
        if (FxShard < 0.001) {
            float lsBend = exp(-rt * rt) * FxRipple.w;
            vec2 lsLens = vUV + rd / aspect * (0.105 * lsBend);
            col = mix(col, sceneAt(lsLens), clamp(lsBend * 1.8, 0.0, 0.65));
        }
        float ring = exp(-rt * rt);
        float ripplePrism = FxShard > 0.001 ? saturate(FxPrism) * 0.28 : saturate(FxPrism);
        vec3 ringColor = mix(FxRippleColor, rainbow(rr * 2.2 + FxTime * 0.35), ripplePrism);
        col += ringColor * ring * FxRipple.w;
    }

    // ---- 暗角染色（低频柔和呼吸，杜绝旧版 16 rad/s 抽闪） ----
    if (FxTint.a > 0.001) {
        float vig = smoothstep(0.28, 1.02, r * 1.10);
        float pulse = 0.92 + 0.08 * sin(FxTime * 3.0);
        col = mix(col, FxTint.rgb, saturate(FxTint.a * vig * pulse));
    }

    // ---- RGB 脉冲（定身冲击：三通道错拍呼吸 + 朝外推的彩色脉冲环） ----
    //    放在暗角之后：暗角压在边缘，RGB 脉冲必须最后加，才不会被压成灰蓝。
    //    中心几乎不动（免得糊住准星），越靠边越明显。
    if (FxRgb > 0.001) {
        float rim = smoothstep(0.18, 1.02, r);
        // 从中心朝外连续推进的脉冲波（一亮一暗，节拍由 FxTime 决定）
        float wave = pow(0.5 + 0.5 * cos(r * 6.0 - FxTime * 15.0), 3.0);
        // 色相轮转：同一帧里不同半径是不同颜色，像 RGB 跑马灯
        vec3 tone = rainbow(FxTime * 0.8 - r * 0.35);
        float amt = FxRgb * wave * mix(0.12, 1.0, rim);
        col += tone * amt * 0.26;

        // 三通道各自呼吸（相位差 120°）：要的是"RGB"，不是单纯提亮
        vec3 breath = 0.5 + 0.5 * cos(FxTime * 11.0 + vec3(0.0, 2.0944, 4.1888));
        col *= 1.0 + (breath - 0.5) * FxRgb * 0.30 * mix(0.25, 1.0, rim);
    }

    // ---- 取景框（银白：四角臂 + 细画幅边框 + 中央圆环 + 圆内十字 + 环外刻度） ----
    if (FxViewfinder > 0.001) {
        vec2 p = (vUV - 0.5) * aspect;

        float bx = max(aspect.x * 0.5 - 0.072, 0.10);
        float by = max(0.5 - 0.072, 0.10);

        // 1) 四角臂（视觉主角：相机取景器的"括号"）
        float armLen = 0.090;
        float cw = 0.0017;
        // Each arm reaches at most 0.0935; both half-extents are >= 0.10.
        vec2 vfCornerDelta = abs(p) - vec2(bx, by);
        float arms = max(vfLine(vfCornerDelta.y, cw) * vfSpan(vfCornerDelta.x, armLen),
                         vfLine(vfCornerDelta.x, cw) * vfSpan(vfCornerDelta.y, armLen));

        // 2) 细画幅边框（很淡，只把"画幅"交代清楚）
        float insideX = 1.0 - smoothstep(bx - 0.004, bx + 0.004, abs(p.x));
        float insideY = 1.0 - smoothstep(by - 0.004, by + 0.004, abs(p.y));
        float border = max(vfLine(p.y - by, 0.0010) * insideX,
                           vfLine(p.x - bx, 0.0010) * insideY) * 0.34;

        // 3) 中央圆环（出现时略大 → 定格收紧）
        //    只保留<b>一个</b>圈：再加内圈会变成"同心双环"，不如单圈干净
        float ringR = mix(0.205, 0.150, saturate(FxViewfinderOpen));
        float rp = length(p);
        float ring = vfLine(rp - ringR, 0.0024);

        // 4) 圆内十字（端点收在圆环内侧，不穿出去）
        float reach = ringR * 0.82;
        float crossH = vfLine(p.y, 0.0016) * (1.0 - smoothstep(reach - 0.004, reach + 0.004, abs(p.x)));
        float crossV = vfLine(p.x, 0.0016) * (1.0 - smoothstep(reach - 0.004, reach + 0.004, abs(p.y)));

        // 5) 环外四个刻度
        float tickIn = ringR + 0.014;
        float tickOut = ringR + 0.040;
        float tickV = vfLine(p.x, 0.0013)
                * smoothstep(tickIn, tickIn + 0.004, abs(p.y))
                * (1.0 - smoothstep(tickOut - 0.004, tickOut, abs(p.y)));
        float tickH = vfLine(p.y, 0.0013)
                * smoothstep(tickIn, tickIn + 0.004, abs(p.x))
                * (1.0 - smoothstep(tickOut - 0.004, tickOut, abs(p.x)));

        float lines = max(max(arms, border),
                          max(ring, max(max(crossH, crossV), max(tickV, tickH))));

        // 画幅外轻微压暗（取景器里更亮、取景器外更沉）
        float outside = smoothstep(0.0, 0.045, max(abs(p.x) - bx, abs(p.y) - by));
        col *= 1.0 - 0.24 * FxViewfinder * outside;

        vec3 silver = vec3(0.86, 0.91, 1.00);
        float breathe = 0.90 + 0.10 * sin(FxTime * 3.4);
        col += silver * lines * FxViewfinder * 1.05 * breathe;
    }

    // ---- 椭圆羽化蒙版（时空回溯：进入从四周覆盖、退出从中心向四周褪去） ----
    //  做法：算一个"椭圆归一化半径" me（me=0 屏心、me=1 椭圆边界、>1 椭圆外），
    //  再用 smoothstep(前沿-羽化, 前沿+羽化, me) 得到"特效保留量"，
    //  羽化带以内的部分退回"未处理"的原画面（sceneAt(vUV)，即拷贝纹理的原始像素）。
    //  前沿由 Java 侧推进：进入时从大到小收（外圈先盖、逐圈漫向中心），
    //  退出时从小到大推（中心先褪、逐圈向外退干净），两端都不会出现硬边。
    if (FxMask > 0.001) {
        vec2 mq = (vUV - FxMaskCenter) / max(FxMaskRadius, vec2(1.0e-3));
        float me = length(mq);
        float msoft = max(FxMaskSoft, 1.0e-3);
        float keep = smoothstep(FxMaskEdge - msoft, FxMaskEdge + msoft, me);
        keep = mix(1.0, keep, saturate(FxMask));
        // 再乘一层整体不透明度：入场时前沿推进 + 由淡到浓同时进行（退出时恒为 1）
        keep *= saturate(FxMaskAlpha);
        col = mix(sceneAt(vUV), col, keep);
    }

    // ---- 全屏闪光 ----
    if (lsPower > 0.001 && FxShard < 0.001) {
        float lsSnap = smoothstep(0.08, 0.18, lsPhase) * (1.0 - smoothstep(0.2, 0.69, lsPhase));
        float lsBeam = exp(-abs(lsOffset.y) * 205.0) * lsSnap;
        col *= 1.0 - 0.15 * lsPower * (1.0 - smoothstep(0.02, 0.18, lsPhase));
        col = mix(col, vec3(1.0, 0.68, 0.06), lsPower * (0.46 * lsBeam + 0.13 * lsWave * (1.0 - lsPhase)));
    }
    if (FxFlash > 0.001) {
        col = mix(col, FxFlashColor, saturate(FxFlash));
    }

    if (FxPlasma.x > 0.001) col = lsExitPlasma(col, vUV, aspect);
    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    fragColor = vec4(max(col + dither, 0.0), 1.0);
}

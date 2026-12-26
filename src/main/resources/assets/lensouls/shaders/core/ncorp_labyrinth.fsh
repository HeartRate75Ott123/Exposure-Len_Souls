#version 150

// 猩红档案馆：0 地面，1 墙，2 顶棚，3 灯管，4 钢构/柜体，5 闸门，6 光幕，7 天空。
// 建筑使用场景坐标生成纹理，钢构 Color.rg 为面内坐标，柜体 Color.b 区分柜高。
uniform float LabHall;
uniform float LabVictory;
in vec2 vMeta;
in vec4 vCol;
in vec3 vNorm;
in vec3 vLocalPos;

uniform float LabTime;
uniform float LabPhase;     // 0=常暗压抑, 1=战斗猩红脉动
uniform vec3  LabPlayerPos; // 相对走廊原点偏移的相机基准 (x - originX, y - floor, z)

out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm2(vec2 p) {
    float val = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        val += vnoise2(p) * amp;
        p = p * 2.03 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return val;
}

// 屏幕空间抗锯齿网格线（基于 fwidth 自动在远景平滑衰减，彻底消除摩尔纹闪烁）
float aaGridLine(float coord, float lineWidth) {
    float fw = max(fwidth(coord), 0.0005);
    float distToEdge = abs(fract(coord + 0.5) - 0.5);
    float halfW = lineWidth * 0.5;
    float coverage = 1.0 - smoothstep(halfW - fw * 0.75, halfW + fw * 0.75, distToEdge);
    float fade = 1.0 - smoothstep(0.30, 0.85, fw);
    return coverage * fade;
}

// 2D 点到线段距离平方
float segDistSq2D(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
    vec2 d = pa - ba * h;
    return dot(d, d);
}

// 灯具端点与 LabyrinthArt.HALL_TUBES_REL 同序；y 为灯管中心高度。
const vec3 labA[6] = vec3[6](
    vec3(-16.5,9.5,-12), vec3(6,9.4,-12), vec3(-18.5,10.2,6),
    vec3(7.5,10.3,9), vec3(-7,11.2,16.5), vec3(-5.2,11,-1.5));
const vec3 labB[6] = vec3[6](
    vec3(-6.5,9.1,-14), vec3(16.5,9.7,-10), vec3(-8,10.2,6),
    vec3(18.5,10,8), vec3(7,11.2,16.5), vec3(5.2,11,-1.5));

float labIgnite(float id) {
    return mix(0.19, 1.0, smoothstep(0.0, 0.29, LabHall - id * 0.14));
}

float labCorridor(float z) {
    return mix(0.24, 1.0, smoothstep(0.0, 0.55, LabTime - 0.018 * z));
}

// 光照与亮管共享启动时间。圆厅以最近灯段决定灯管和光晕的编号。
float labLampPower(vec2 xz) {
    if (xz.y < 119.0) return labCorridor(xz.y);
    vec2 p = xz - vec2(0,144);
    float best = 1e5;
    float id = 0.0;
    for (int i = 0; i < 6; ++i) {
        float d = segDistSq2D(p, labA[i].xz, labB[i].xz);
        if (d < best) {
            best = d;
            id = float(i);
        }
    }
    return labIgnite(id);
}

float labWash(vec2 xz, float hallBlend, float falloff) {
    float wash = 0.0;
    if (hallBlend < 1.0) {
        float z = clamp(floor(xz.y / 12.0) * 12.0 + 6.0, 6.0, 102.0);
        float dz = min(abs(xz.y - z), abs(xz.y - 113.68));
        wash = exp(-dz * dz * 0.115) * labCorridor(z);
    }
    if (hallBlend > 0.0) {
        vec2 p = xz - vec2(0,144);
        float hall = 0.0;
        for (int i = 0; i < 6; ++i) {
            float d = segDistSq2D(p, labA[i].xz, labB[i].xz);
            hall += exp(-d * falloff) * labIgnite(float(i));
        }
        wash = mix(wash, min(hall, 1.25), hallBlend);
    }
    return wash;
}

// 将镜像灯段投到 y=-0.02 地面。灯下的漫反射保持静止，高光随眼位移动。
vec2 labProject(vec3 lamp, float eyeH) {
    return mix(LabPlayerPos.xz, lamp.xz, eyeH / (eyeH + lamp.y + 0.02));
}

float labHighlight(vec2 p, float rough) {
    float eyeH = max(LabPlayerPos.y + 0.02, 0.05);
    float spread = 0.09 + rough * 0.26;
    float spec = 0.0;
    float invWidth = 1.0 / (spread * spread);
    if (LabPlayerPos.z < 116.0) {
        vec2 hit = LabPlayerPos.xz + (p - LabPlayerPos.xz) * (1.0 + 7.45 / eyeH);
        float z = clamp(floor(hit.y / 12.0) * 12.0 + 6.0, 6.0, 102.0);
        vec2 delta = vec2(max(abs(hit.x) - 2.66, 0.0), hit.y - z) * (eyeH / (eyeH + 7.45));
        spec = labCorridor(z) / (1.0 + dot(delta, delta) * invWidth);
        spec *= 1.0 - smoothstep(109.0,116.0,LabPlayerPos.z);
    }
    if (abs(LabPlayerPos.z - 113.68) < 40.0) {
        vec2 a = labProject(vec3(-4.70,7.66,113.68),eyeH);
        vec2 b = labProject(vec3( 4.70,7.66,113.68),eyeH);
        float reach = 1.0 - smoothstep(24.0,40.0,abs(LabPlayerPos.z - 113.68));
        spec = max(spec, reach * labCorridor(113.68) / (1.0 + segDistSq2D(p,a,b) * invWidth));
    }
    if (LabPlayerPos.z > 106.0) {
        float hallSpec = 0.0;
        for (int i = 0; i < 6; ++i) {
            vec2 a = labProject(labA[i] + vec3(0,0,144), eyeH);
            vec2 b = labProject(labB[i] + vec3(0,0,144), eyeH);
            float d = segDistSq2D(p, a, b);
            hallSpec = max(hallSpec, labIgnite(float(i)) / (1.0 + d * invWidth));
        }
        spec = max(spec, hallSpec * smoothstep(106.0,114.0,LabPlayerPos.z));
    }
    return spec;
}

float labBox(vec2 local, vec2 size, vec2 aa) {
    vec2 m = 1.0 - smoothstep(size - aa, size + aa, abs(local));
    return m.x * m.y;
}

// Color.rg 为柜面局部 UV。先计算连续坐标的导数，再分格，防止格边导数突跳。
vec3 labDrawers(vec3 enamel, vec3 uv, float wash) {
    vec2 cells = mix(vec2(7,7), vec2(10,9), step(0.5, uv.b));
    vec2 coord = (uv.rg - 0.035) * cells / 0.93;
    vec2 aa = max(fwidth(coord) * 0.65, vec2(0.001));
    float fade = 1.0 - smoothstep(0.08, 0.36, max(aa.x,aa.y));
    float inset = labBox(coord - cells * 0.5, cells * 0.5, aa);
    vec2 q = fract(coord) - 0.5;
    float seed = hash21(floor(coord) + vec2(round(uv.b * 255.0), 0.0));
    float front = labBox(q, vec2(0.476,0.467), aa);
    float lip = front - labBox(q + vec2(0.0,0.023), vec2(0.467,0.445), aa);
    vec3 drawer = enamel * (0.22 + front * (0.63 + 0.21 * seed + 0.15 * q.y));
    vec3 metal = vec3(0.27,0.21,0.18) + wash * vec3(0.28,0.07,0.04);
    drawer += lip * metal * 0.52;
    vec2 tag = q - vec2(0.0,0.17);
    drawer = mix(drawer, metal * 0.68, labBox(tag,vec2(0.18,0.102),aa));
    drawer = mix(drawer, vec3(0.61,0.46,0.32) * (0.50 + 0.48 * seed),
                 labBox(tag,vec2(0.149,0.073),aa));
    drawer *= 1.0 - 0.38 * labBox(tag + vec2(0.025,0),vec2(0.09,0.011),aa);
    vec2 pull = q + vec2(0,0.15);
    drawer *= 1.0 - 0.78 * labBox(pull + vec2(0,0.05),vec2(0.22,0.065),aa);
    drawer = mix(drawer, metal, labBox(pull,vec2(0.197,0.036),aa));
    drawer += metal * 0.65 * labBox(pull - vec2(0,0.027),vec2(0.19,0.012),aa);
    return mix(enamel * 0.82, drawer, inset * fade);
}

void main() {
    float matId = vMeta.x;
    vec3 worldP = vLocalPos + LabPlayerPos;
    float dist = length(vLocalPos);
    vec3 viewDir = normalize(-vLocalPos + vec3(1e-6));
    vec3 N = normalize(vNorm + vec3(0.0, 1e-6, 0.0));
    float ndotv = abs(dot(N, viewDir));
    float fresnelBase = max(0.0, 1.0 - ndotv);
    float fresnel = fresnelBase * fresnelBase * fresnelBase;
    float battle = smoothstep(0.0,1.0,LabPhase);
    float quiet = smoothstep(0.0,1.0,LabVictory);
    float fogFactor = exp(-dist * 0.016);
    vec3 fogCol = mix(vec3(0.126,0.048,0.046) + battle * vec3(0.048,0,0),
                      vec3(0.081,0.079,0.092), quiet);
    float lampPulse = 0.985 + 0.015 * sin(LabTime * 3.6);
    float hallBlend = smoothstep(111.0, 119.0, worldP.z);
    vec3 red = mix(vec3(1.0,0.185,0.135), vec3(0.36,0.265,0.26), quiet)
             * (1.0 + 0.17 * battle) * lampPulse;
    vec3 outCol = vCol.rgb;
    float alpha = vCol.a;

    if (matId < 0.5) {
        // 地面只用场景 XZ，走廊、门槛和所有扇形共用同一张连续湿度场。
        vec2 p = worldP.xz;
        float footprint = length(fwidth(p));
        float fine = 1.0 - smoothstep(0.016,0.09,footprint);
        float grain = (vnoise2(p * 19.0) - 0.5) * fine;
        float mottling = fbm2(p * 1.78);
        float damp = fbm2(p * 0.23 + vec2(3.2,8.7)) + 0.37 * (mottling - 0.44) + 0.05 * grain;
        float wet = smoothstep(0.477,0.526,damp);
        float radius = length(p - vec2(0,144));
        float rim = smoothstep(7.0,19.0,radius);
        wet *= 0.32 + 0.68 * rim;
        float wash = labWash(p,hallBlend,0.034);
        float concrete = 0.76 + 0.54 * mottling + grain * 0.41;
        vec3 base = mix(vec3(0.158,0.137,0.132), vec3(0.108,0.055,0.052), wet) * concrete;
        base += red * (0.018 + 0.143 * wash) * concrete;
        vec2 bump = vec2(grain, mottling - 0.44) * vec2(0.27,0.62);
        // 仅在战斗切换时扰动积液，不在平时持续播放规则波纹。
        float wave = 4.0 * battle * (1.0 - battle) * (1.0 - quiet) * hallBlend;
        bump.y += 0.08 * wet * wave * sin(radius * 3.4 - battle * 12.0);
        float shine = labHighlight(p + bump, 1.0 - wet);
        base += red * (0.081 + wet * (0.58 + fresnel * 0.26)) * shine;
        base += vec3(0.058,0.042,0.038) * wet * fresnel;

        vec2 tile = (p + vec2(2,0)) * 0.25;
        float groove = max(aaGridLine(tile.x,0.011),aaGridLine(tile.y,0.011));
        float bevel = max(aaGridLine(tile.x+0.009,0.005),aaGridLine(tile.y+0.009,0.005));
        base *= 1.0 + (0.19 * bevel - 0.52 * groove) * (1.0 - 0.54 * wet);
        float side = abs(p.x);
        float pillar = abs(mod(p.y,12.0) - 6.0);
        float recess = 0.40 * (1.0 - smoothstep(0.42,0.87,pillar))
                     + 0.36 * smoothstep(2.54,2.9,pillar);
        float wallDist = mix(5.33 - side - recess, 29.70 - radius, hallBlend);
        // 门洞处没有圆墙，避免在通道横向刷一条黑边。
        wallDist = max(wallDist, (1.0 - smoothstep(4.0,5.0,side)) * (1.0 - smoothstep(114.0,119.0,p.y)));
        base *= 0.43 + 0.57 * smoothstep(-0.06,0.91,wallDist);
        outCol = mix(fogCol,base,fogFactor);
    } else if (matId < 1.5) {
        // 不按弧墙段重置 UV，也不用 atan 展开，避免圆柱接缝和轴向拉伸。
        vec2 wallP = worldP.xz;
        float wash = labWash(worldP.xz,hallBlend,0.008);
        float h = worldP.y / (vMeta.y > 0.5 ? 13.4 : 8.4);
        float stain = vnoise2(wallP * 1.38 + worldP.y * vec2(0.031,0.054));
        float slice = worldP.y * 3.1;
        vec2 layer = worldP.xz * 4.3 + floor(slice) * vec2(13.1, 5.8);
        float chips = mix(vnoise2(layer), vnoise2(layer + vec2(13.1, 5.8)),
                          smoothstep(0.0,1.0,fract(slice)));
        float ao = smoothstep(0.18,1.4,worldP.y) * (1.0 - smoothstep(0.89,1.0,h));
        vec3 plaster = vec3(0.134,0.104,0.104) * (0.77 + 0.28 * stain + 0.16 * chips);
        plaster += red * (0.014 + 0.30 * wash) * (0.30 + 0.70 * smoothstep(0.0,0.9,h));
        outCol = mix(fogCol,plaster * (0.33 + 0.67 * ao),fogFactor);
    } else if (matId < 2.5) {
        float wash = labWash(worldP.xz,hallBlend,0.062);
        float rib = max(aaGridLine(worldP.x * 0.25,0.022),aaGridLine(worldP.z * 0.25,0.022));
        vec3 roof = vec3(0.068,0.057,0.062) + red * (0.016 + 0.17 * wash);
        outCol = mix(fogCol,roof * (1.0 - 0.45 * rib),fogFactor);
    } else if (matId < 3.5) {
        float power = labLampPower(worldP.xz);
        float core = abs(N.y) * clamp(vMeta.y,0.0,1.0);
        vec3 hot = mix(vec3(1.0,0.085,0.076),vec3(1.0,0.72,0.63),core);
        outCol = mix(hot,vec3(0.53,0.42,0.40),quiet) * power * lampPulse;
        alpha = 1.0;
    } else if (matId < 4.5) {
        float wash = labWash(worldP.xz,hallBlend,0.010);
        float side = dot(N, vec3(0.38,0.64,0.46));
        float ao = 0.52 + 0.48 * smoothstep(0.0,0.73,worldP.y);
        float tone = clamp(vMeta.y,0.28,0.62);
        float patina = vnoise2(worldP.xz * 2.3 + vec2(0.83,-1.35) * worldP.y);
        vec3 steel = vec3(0.154,0.144,0.150) * (0.36 + tone + 0.16 * patina + side * 0.38);
        steel += red * (0.014 + 0.148 * wash) * (0.74 + 0.42 * side);
        steel += vec3(0.060,0.041,0.044) * fresnel;
        vec2 uv = vCol.rg;
        vec2 widthUV = max(fwidth(uv),vec2(0.00001));
        vec2 border = min(uv,1.0 - uv);
        vec2 wear = 1.0 - smoothstep(vec2(0.0),vec2(0.007) + widthUV, border);
        float edge = max(wear.x,wear.y) * (1.0 - smoothstep(10.0,33.0,dist));
        if (vMeta.y > 0.70) {
            steel = labDrawers(steel * 0.84,vCol.rgb,wash);
        }
        steel += vec3(0.139,0.107,0.092) * edge * (0.28 + 0.70 * patina);
        outCol = mix(fogCol,steel * ao,fogFactor);
    } else if (matId < 5.5) {
        // ── 5: 出口信标门 / 战斗猩红封锁闸幕（对称人字警戒纹 + 边缘柔和羽化） ──
        float pulse = 0.76 + 0.24 * sin(LabTime * 4.2 + worldP.y * 2.4);
        float scan = 0.5 + 0.5 * sin(worldP.y * 14.0 - LabTime * 5.8);
        float chevron = aaGridLine((abs(worldP.x) * 0.45 + worldP.y * 0.42) - LabTime * 0.32, 0.26);

        // 水平与竖向边缘柔和衰减（出口门宽度 2.2 / 封锁门宽度 4.81，用 vMeta.y 区分）
        float gateHalfW = vMeta.y > 0.95 ? 2.2 : 4.81;
        float gateTopY = vMeta.y > 0.95 ? 5.0 : 7.70;
        float edgeX = 1.0 - smoothstep(gateHalfW * 0.72, gateHalfW, abs(worldP.x));
        float edgeY = smoothstep(0.0, 0.35, worldP.y) * (1.0 - smoothstep(gateTopY - 0.55, gateTopY, worldP.y));
        float borderGlow = smoothstep(gateHalfW * 0.78, gateHalfW * 0.92, abs(worldP.x))
                         * (1.0 - smoothstep(gateHalfW * 0.94, gateHalfW, abs(worldP.x))) * 0.35;

        vec3 gateBase = mix(vec3(0.72, 0.06, 0.14), vec3(1.0, 0.42, 0.48), scan * 0.36 + chevron * 0.34 + borderGlow);
        outCol = gateBase * (0.85 + 0.30 * vMeta.y) * pulse;
        alpha = vCol.a * (0.58 + 0.32 * pulse) * clamp(edgeX * edgeY + borderGlow * edgeY, 0.0, 1.0);
    } else if (matId < 6.5) {
        // ── 6: 柔边体积猩红光锥 / 灯管柔光晕（Additive，掠角与边界自动归零） ──
        float edgeMask = smoothstep(0.0, 1.0, vMeta.y);
        float angleSoft = smoothstep(0.08, 0.55, ndotv);
        float hFade = clamp(smoothstep(0.35, 7.6, worldP.y), 0.0, 1.0);
        float mote = fbm2(vec2(worldP.x * 0.85 + worldP.z * 0.45, worldP.y * 0.72 - LabTime * 0.32));
        float haze = 0.52 + 0.48 * mote;
        outCol = red * (0.72 + 0.36 * edgeMask) * haze * labLampPower(worldP.xz);
        alpha = vCol.a * edgeMask * angleSoft * hFade * fogFactor * (0.72 + 0.28 * LabPhase);
    } else {
        // ── 7: 深红虚空底幕（仅填充未渲染天空像素） ──
        vec3 dir = normalize(vLocalPos + vec3(0.0, 1e-6, 0.0));
        float grad = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        float cloud = fbm2(dir.xz * 3.2 + vec2(LabTime * 0.03, -LabTime * 0.02));
        vec3 abyss = mix(vec3(0.052, 0.004, 0.009), vec3(0.14, 0.012, 0.022), grad * 0.7 + cloud * 0.3);
        outCol = abyss * (0.85 + 0.25 * LabPhase);
        alpha = 1.0;
    }

    fragColor = vec4(max(outCol, 0.0), alpha);
}

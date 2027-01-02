#version 150

in vec3 tgRay;
uniform vec3 TgEye;       // relative to this lane, in blocks
uniform vec2 TgPlayer;    // player xz relative to lane center
uniform vec4 TgShadow;    // target x/z, width, contact
uniform float TgTime;
uniform float TgRadius;
out vec4 fragColor;

const float TAU = 6.28318530718;
const vec3 INK = vec3(0.135, 0.190, 0.282);
const vec3 BLUE = vec3(0.145, 0.300, 0.625);
const vec3 RED = vec3(0.835, 0.167, 0.201);
const vec3 MIST = vec3(0.876, 0.893, 0.932);

float tgHash(vec2 p) {
    vec3 v = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    v += dot(v, v.yzx + 33.33);
    return fract((v.x + v.y) * v.z);
}
float tgBand(float x, float w, float aa) {
    return clamp((w + 0.5 * aa - abs(x)) / aa, 0.0, 1.0) * min(1.0, 2.0 * w / aa);
}
float tgBell(float x) { return exp2(-x*x); }
float tgRepeat(float x, float period) { return x - period * floor(x / period + 0.5); }

// One travelling wash of light ties the left sky to the quiet central lane.
float tgLightAxis(vec3 p) { return dot(p,vec3(-0.52,-0.92,0.86)) + 0.33*sin(TgTime*0.125); }
vec3 tgSky(vec3 rd) {
    float left = max(0.0,dot(rd,normalize(vec3(-1.21,0.69,-1.0))));
    float wash = tgBell((tgLightAxis(TgEye+rd*20.0)+11.5)*0.19);
    vec3 sky = mix(MIST,vec3(0.657,0.728,0.808),smoothstep(0.0,0.84,rd.y));
    return sky + vec3(0.187,0.155,0.105)*left*left*(0.65+0.62*wash);
}

// Engraved scale, with signed readings every five divisions.
float tgLabel(vec2 xy, float mark, float aa) {
    if (abs(xy.y)>0.22 || abs(xy.x)>0.44 || abs(mark)>3.0) return 0.0;
    float x = xy.x, y = xy.y;
    float s = 0.0;
    if (mark != 0.0) {
        s = tgBand(x+0.295,0.075,aa) * tgBand(y,0.021,aa);
        if (mark > 0.0) s = max(s,tgBand(x+0.295,0.021,aa) * tgBand(y,0.075,aa));
    }
    if (abs(mark) >= 2.0) s = max(s,tgBand(x+0.055,0.021,aa) * tgBand(y,0.14,aa));
    x -= 0.165;
    if (abs(mark)==1.0 || abs(mark)==3.0) {
        s = max(s,tgBand(tgRepeat(y,0.13),0.021,aa)*tgBand(x,0.098,aa));
        s = max(s,tgBand(x+(y>0.0 ? 0.08 : -0.08),0.021,aa)*tgBand(y,0.13,aa));
    } else {
        s = max(s,tgBand(max(abs(x)-0.08,abs(y)-0.13),0.021,aa));
    }
    return s;
}

// Each concentric array needs only one box test. Crossing the cylinder
// identifies the candidate sector, even when the viewer strafes.
vec3 tgPiers(vec3 col, vec3 eye, vec3 rd, float radius, float count,
             float phase, float span, float height, float px) {
    float eyeR = length(eye.xz);
    if (eyeR > radius - span || abs(rd.y) > 0.99995) return col;
    vec2 bearing = normalize(rd.xz);
    float along = dot(eye.xz, bearing);
    float travel = sqrt(max(0.0, along * along + radius * radius - eyeR * eyeR)) - along;
    vec2 crossing = eye.xz + bearing * travel;
    float slot = floor(atan(crossing.x, -crossing.y) * count / TAU - phase + 0.5) + phase;
    float theta = slot * TAU / count;
    vec2 n = vec2(sin(theta), -cos(theta));
    vec2 anchor = radius * n;
    // Slightly turn each bank toward its cardinal axis to separate the two planes.
    float turn = 0.47 * sin(2.0*theta);
    n = vec2(sin(theta - turn), -cos(theta - turn));
    vec2 t = vec2(-n.y, n.x);
    bool rear = radius > 50.0;
    float h = height * (rear ? (0.58 + 0.55 * tgHash(floor(n * 40.0))) : 1.0);
    vec3 ro = vec3(dot(eye.xz-anchor,t), eye.y - h * 0.5, dot(eye.xz-anchor,n));
    vec3 ray = vec3(dot(rd.xz,t), rd.y, dot(rd.xz,n));
    vec3 extent = vec3(span, h * 0.5, span * 0.79);
    vec3 inv = (step(vec3(0.0), ray) * 2.0 - 1.0) / max(abs(ray), vec3(0.00001));
    vec3 mid = -ro * inv, wid = extent * abs(inv);
    vec3 lo = mid - wid, hi = mid + wid;
    float a = max(max(lo.x, lo.y), lo.z);
    float b = min(min(hi.x, hi.y), hi.z);
    if (a > b || a < 0.0) return col;
    vec3 q = ro + ray * a;
    float y = q.y + h * 0.5;
    float side = step(lo.z, lo.x);
    float aa = max(0.002, a * px);
    vec2 norm = mix(-n, t * sign(q.x), side);
    float u = mix(q.x / extent.x, q.z / extent.z, side);
    if (n.x > 0.0) u = -u;
    // Two values per pier. The blue datum is continuous, only the front is numbered.
    float sun = max(0.0, dot(norm, vec2(-0.81, -0.58)));
    vec3 wall = vec3(0.674,0.727,0.798) + vec3(0.20,0.174,0.14)*sun - side*0.088;
    if (a == lo.y) wall = vec3(0.95,0.95,0.956);
    if (!rear) wall = mix(wall,BLUE+0.16-side*0.074,tgBand(y-5.0,0.43,aa));
    if (!rear && side < 0.5 && a != lo.y) {
        float scaleLine = tgBand(tgRepeat(y-8.75, 1.25), 0.014, aa);
        float major = tgBand(tgRepeat(y-8.75,2.5), 0.035, aa);
        float lx = (u + 0.256) * span * (n.x > 0.0 ? -1.0 : 1.0);
        float label = tgLabel(vec2(lx,tgRepeat(y-8.75,2.5)),floor((y-8.75)/2.5+0.5),aa);
        wall = mix(wall,INK,label * 0.68);
        wall = mix(wall, INK, max(scaleLine*tgBand(u+0.715,0.064,aa/span),
                                major*tgBand(u+0.63,0.14,aa/span)) * 0.64);
    }
    float fade = smoothstep(-1.4, 5.6, y + 0.6 * sin(TgTime*0.19 + theta*4.0));
    float air = rear ? 0.26 : 0.87;
    vec3 fogCol = MIST + vec3(0.055,0.043,0.03)*max(0.0,-rd.x);
    return mix(col, mix(fogCol,wall,fade * air),smoothstep(span,span+4.0,radius-eyeR));
}

// Only the approach, the close-range circle, the 7-block entry radius and the
// outer limit are marked. There is no reflective pass or surface microtexture.
vec3 tgDeck(vec2 p, vec2 dp, float ar) {
    float r = length(p);
    vec2 f = abs(p);
    float aa = max(dp.x, dp.y);
    float axis = tgLightAxis(vec3(p.x,0.0,p.y));
    float wash = tgBell((axis-1.4)*0.38);
    vec3 c = vec3(0.799,0.833,0.878) + vec3(0.119,0.101,0.075)*wash;
    float lane = 1.0-smoothstep(0.76,0.76+dp.x,f.x);
    c += 0.038 * lane;
    float seam = tgBand(f.x-0.76,0.009,dp.x);
    seam = max(seam,tgBand(f.y-4.1,0.014,dp.y)*(1.0-lane));
    c = mix(c,INK,0.46*seam);

    float closeRing = tgBand(r-3.5,0.045,ar)*smoothstep(0.73,0.73+dp.x,f.x);
    float entry = tgBand(r-7.0,0.043,ar);
    float limit = tgBand(r-TgRadius+0.28,0.125,ar);
    float mark = max(closeRing,max(entry*0.75,limit));
    // One pair of clipped guide bands points inwards from the spawn side.
    float zStart = 3.32+max(0.0,2.76-f.x);
    float stripe = tgBand(f.x-2.53,0.225,dp.x)*smoothstep(zStart-aa,zStart+aa,p.y)
                 * (1.0-smoothstep(6.35,6.35+dp.y,p.y));
    mark = max(mark,stripe);
    float arrow = tgBand(p.y - 3.36 - f.x*0.68,0.049,aa)*tgBand(p.x,0.195,dp.x);
    mark = max(mark,arrow);
    // Sparse ticks and four cardinal marks on the entry ring.
    float angle = atan(p.x,p.y+0.000001);
    float tick = tgBand(r-7.12,0.093,ar)*tgBand(r*tgRepeat(angle,TAU/48.0),0.016,aa);
    mark = max(mark,tick*(1.0-smoothstep(0.07,0.19,aa)));
    c = mix(c,BLUE+0.058*wash,mark);
    // 玩家接近边界时，仅在脚边最近的一小段外圈蓝线上轻柔提亮提示
    float tgPlayerR = length(TgPlayer);
    float tgEdgeNear = smoothstep(TgRadius - 2.4, TgRadius - 0.65, tgPlayerR);
    float tgArcDist = length(p - TgPlayer) / 4.2;
    float tgLocalArc = exp2(-tgArcDist * tgArcDist);
    c = mix(c, vec3(0.30, 0.58, 1.0), limit * tgEdgeNear * tgLocalArc * 0.85);
    float node = max(min(f.x,f.y),dot(vec2(min(f.x,f.y),abs(r-7.0)),vec2(0.5,0.866)));
    c = mix(c,RED,tgBand(node,0.145,aa));
    vec2 relative = (p-TgShadow.xy)/max(0.5,TgShadow.z);
    float ink = tgBell(length(relative*vec2(1.4,2.3)));
    return mix(c,INK,0.34*ink*TgShadow.w);
}

void main() {
    vec3 rd = normalize(tgRay);
    float px = max(length(dFdx(rd)),length(dFdy(rd)));
    float travel = max(0.025,TgEye.y) / max(0.0001,-rd.y);
    vec2 p = TgEye.xz + rd.xz * min(travel,150.0);
    vec2 dp = max(fwidth(p),vec2(0.0005));
    float ar = max(fwidth(length(p)),0.0005);
    vec3 col = MIST;
    if (rd.y >= 0.0) {
        col = tgSky(rd);
        col = tgPiers(col,TgEye,rd,71.0,16.0,0.5,1.74,19.0,px);
        col = tgPiers(col,TgEye,rd,30.0,12.0,0.5,2.47,17.8,px);
    } else if (travel < 51.0) {
        col = mix(tgDeck(p,dp,ar),MIST,smoothstep(15.0,51.0,travel));
    }
    float haze = 1.0-smoothstep(0.0,0.059,abs(rd.y));
    col = mix(col,MIST+vec3(0.053,0.038,0.025)*max(0.0,-rd.x),haze);
    fragColor = vec4(col,1.0);
}

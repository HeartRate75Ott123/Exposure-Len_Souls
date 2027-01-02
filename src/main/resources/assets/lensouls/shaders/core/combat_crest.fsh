#version 150
in vec2 vUV;
uniform vec4 CrestState;
uniform vec4 CrestTimers;
uniform vec4 CrestPulse;
out vec4 fragColor;

float crestEdge(float d,float aa) { return 1.0-smoothstep(-aa,aa,d); }
float crestBand(float r,float k,float w,float aa) { return crestEdge(abs(r-k)-w,aa); }

void main() {
    float side = CrestState.x, show = CrestState.y, t = CrestState.z;
    float cd = CrestTimers.x, guard = CrestTimers.w;
    vec2 p = (vUV-0.5)*2.0;
    float aa = max(fwidth(p.x),0.006)*0.65;
    float r = length(p);
    float angle = fract(atan(p.x,-p.y+0.00001)/6.2831853+1.0);
    float sector = abs(fract(angle*8.0+0.5)-0.5);
    float split = smoothstep(0.045,0.11,sector);
    vec3 red = vec3(1,0.17,0.27), blue = vec3(0.19,0.71,1);
    vec3 silver = vec3(0.89,0.82,0.63);
    vec3 metal = vec3(0.05,0.075,0.12);
    vec3 tint = mix(silver,side>0.0 ? red : blue,abs(side));
    float backing = crestEdge(r-0.755,aa);
    vec3 col = metal*backing;
    float a = backing*0.89;
    float ring = crestBand(r,0.735,0.062,aa)*split;
    col = mix(col,mix(metal,tint,0.72),ring);
    a = max(a,ring);
    float outer = crestBand(r,0.876,0.037,aa);
    // 两条计时独立取样，仅交叉淡化颜色，避免伪造倒计时。
    float feather = aa * 0.23;
    float coolArc = smoothstep(angle-feather,angle+feather,1.0-cd);
    float guardArc = smoothstep(angle-feather,angle+feather,guard);
    vec3 coolCol = mix(metal,tint,coolArc)*0.86;
    vec3 iceCol = mix(metal,vec3(0.74,0.98,1),guardArc)*1.4;
    col += outer*mix(coolCol,iceCol,CrestPulse.w);
    a = max(a,outer);
    // Split swept fins. The lit inner seam measures each buff independently.
    float left = step(p.x,0.0);
    float strength = 0.5+side*(left-0.5);
    float life = mix(CrestTimers.z,CrestTimers.y,left);
    vec3 fin = mix(blue,red,left);
    vec2 q = vec2(abs(p.x),p.y);
    q.x -= 0.085*strength+0.10*CrestPulse.y;
    q.y += q.x*0.76;
    float wing = crestEdge(max(max(0.23-q.x,q.x-0.82),abs(q.y-0.30)-0.22+q.x*0.19),aa);
    float seam = crestEdge(max(max(0.24-q.x,q.x-0.80),abs(q.y-0.51)-0.065),aa);
    col = mix(col,fin*(0.29+0.74*strength),wing);
    col = mix(col,mix(metal,fin*(1.0+CrestPulse.z),smoothstep(q.x-aa,q.x+aa,0.24+0.56*life)*smoothstep(0.0,0.06,life)),seam);
    a = max(a,max(wing,seam));
    float rot = side*0.32+0.24*CrestState.w;
    vec2 s = mat2(cos(rot),-sin(rot),sin(rot),cos(rot))*p;
    float spear = min(max(abs(s.x)-0.052,abs(s.y)-0.65),
            abs(s.x)+abs(s.y+0.31)*0.43-0.183);
    spear = min(spear,abs(s.x)+abs(s.y-0.47)*0.62-0.12);
    float shaft = crestEdge(spear,aa);
    col = mix(col,metal,crestEdge(spear-0.06,aa));
    col = mix(col,mix(tint,vec3(1),0.24+0.31*step(0.0,s.x)),shaft);
    float shimmer = exp2(-abs(p.x+p.y*0.45+1.4-CrestState.w*2.8)*9.0);
    col += a*(shimmer*CrestState.w+0.48*CrestPulse.y+0.4*CrestPulse.x);
    col += fin*wing*smoothstep(0.0,0.065,life)*(0.20+0.12*sin(6.2831853*t+q.x*6.0));
    fragColor = vec4(col,a)*show;
}

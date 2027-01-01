#version 150
in vec3 dfRay;
in vec3 dfLocal;
flat in vec4 dfData;
uniform vec3 DfEye;
uniform float DfTime;
uniform float DfTick;
uniform float DfClosed;
uniform vec3 DfShadow;
out vec4 fragColor;

float dfHash(vec2 q) {
    vec3 p = fract(q.xyx * vec3(.1031,.1030,.0973));
    p += dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z);
}
float dfNoise(vec2 q) {
    vec2 cell = floor(q);
    vec2 t = fract(q);
    t = t*t*(3.0-2.0*t);
    return mix(mix(dfHash(cell),dfHash(cell+vec2(1,0)),t.x),
               mix(dfHash(cell+vec2(0,1)),dfHash(cell+vec2(1,1)),t.x),t.y);
}
float dfSq(float a) { return a*a; }

// Seamless projection on the dome. Two slowly advected scales, no depth samples or ray marching.
vec3 dfMist(vec3 r, float phase) {
    vec2 q = r.xz * (2.5/(1.08+max(-.34,r.y)));
    float mist = dfNoise(q*1.8 + vec2(sin(DfTime*.07),cos(DfTime*.049))*.48);
    float wisps = dfNoise(q*4.2 + mist*1.4 + .33*vec2(cos(DfTime*.09),sin(DfTime*.11)));
    float cloud = dfNoise(q*9.6 + wisps*1.7 + .57*sin(DfTime*.09));
    float fine = dfNoise(q*24.0 + cloud*1.7 - .32*cos(DfTime*.14));
    float horizon = exp2(-max(r.y,0.0)*3.85);
    float light = (.4 + .32*mist + .22*wisps + .136*cloud + .063*fine) * horizon + .065*wisps;
    vec3 col = mix(vec3(.011,.024,.053), vec3(.023,.055,.108),phase);
    col += light * mix(vec3(.097,.165,.255),vec3(.328,.488,.626),phase);
    col += vec3(.095,.12,.14)*exp2(-dfSq(r.y+.04)*63.0)*phase*(.26+.74*mist);
    return col;
}

vec3 dfFloor(vec2 p, vec3 ray, float phase) {
    vec2 foot = max(fwidth(p),vec2(.001));
    vec2 cell = abs(fract(p*.2+.5)-.5)*5.0;
    vec2 seam = mix(cell, abs(abs(p)-.088), 1.0-step(vec2(.3),abs(p)));
    vec2 gap = 1.0-smoothstep(vec2(.009),.024+foot*.68,seam);
    gap *= min(vec2(1),.067/foot);
    float joint = max(gap.x,gap.y);
    float micro = dfNoise(p * vec2(23,37));
    float wear = dfNoise(p*vec2(1.23,3.71));
    float broad = dfNoise(p*.46);
    float grain = mix(.5,micro,1.0-smoothstep(.027,.12,max(foot.x,foot.y)));
    float satin = .18 + .55*wear + .49*grain;
    vec3 col = mix(vec3(.015,.037,.071),vec3(.046,.090,.15),phase);
    col *= .81 + .19*broad + .11*grain + .08*dfHash(floor(p/5.0));
    float grazing = dfSq(1.0-abs(ray.y));
    float band = dfNoise(ray.xz * 9.2 + (wear-.5)*.27);
    float ripples = smoothstep(.43,.96,band) * satin * satin;
    col += vec3(.148,.254,.377) * (.52+.48*phase)
           * (grazing*(.12+.21*broad+.74*ripples) + ripples*.18);
    // Reflect the silver door lip analytically, not the entire scene.
    float distZ = abs(p.y-22.68);
    float mirrorX = ray.x*distZ + p.x*abs(ray.z);
    float refl = exp2(-abs(mirrorX)*2.4 - distZ*.39)*abs(ray.z);
    col += vec3(.38,.59,.8)*refl*satin;
    col += vec3(.019,.031,.049) * (grain-.38);
    col *= .84+.2*wear;
    col += vec3(.014,.021,.035) * (dfHash(floor(p*56.0))-.5)
            * (1.0-smoothstep(.017,.11,max(foot.x,foot.y)));
    col *= 1.0-.67*joint;
    float edge = 22.5-max(abs(p.x),abs(p.y));
    if (dfData.y == 1.0) edge = 2.5-abs(p.x);
    if (dfData.y == 2.0) edge = min(8.5-abs(p.x),5.5-abs(p.y-32.0));
    if (abs(p.x)<1.5 && abs(p.y-22.5)<2.0 && DfClosed<.5) edge = 2.0;
    if (abs(p.x)<2.5 && abs(p.y-26.5)<2.0 && dfData.y==2.0) edge = 2.0;
    float rim = 1.0-smoothstep(0.0,2.0,edge);
    col = mix(col,vec3(.082,.138,.206)*(.71+.52*wear),rim*.73);
    float edgeAA = max(foot.x,foot.y);
    col += vec3(.135,.214,.288)*(1.0-smoothstep(.01,.12+edgeAA,edge))*min(1.0,.16/edgeAA);
    vec2 shadow = p-DfShadow.xy;
    col *= 1.0-.78*DfShadow.z*exp2(-dot(shadow,shadow)*1.4);
    return col;
}

vec3 dfWall(vec3 r, float phase) {
    vec2 uv = dfData.w == 0.0 ? dfLocal.zy : (dfData.w == 1.0 ? dfLocal.xz : dfLocal.xy);
    vec2 lines = abs(fract(uv)-.5);
    float tile = dfHash(floor(uv));
    float rough = dfNoise(uv*4.7);
    float shade = .48+.15*tile+.26*rough-.09*smoothstep(.462,.5,max(lines.x,lines.y));
    float height = DfEye.y+dfRay.y;
    vec3 face = vec3(.086,.154,.242)*shade*(.15+dfData.z*.0046)*(.55+.45*phase);
    float fog = smoothstep(30.0,95.0,length(dfRay))*.94;
    fog += (1.0-smoothstep(-2.0,11.0,height))*(.48+.34*phase);
    fog += (1.0-phase)*.32;
    if (dfData.y == 3.0) fog = .5+.38*fog;
    if (dfData.y >= 6.0) fog = .6+.31*fog;
    return mix(face,dfMist(r,phase),min(1.0,fog));
}

// Procedural monochrome contact prints: a pale rim, three softened ridgelines, dark foreground.
vec3 dfPrint(float id) {
    vec2 uv = dfLocal.xy;
    vec2 edge = min(uv,1.0-uv);
    float tint = .56+.27*cos(id*2.1);
    float value = .81;
    if (edge.x>.042 && uv.y>.14 && uv.y<.94) {
        float a = dfNoise(vec2(uv.x*5.0,id));
        float b = dfNoise(vec2(uv.x*9.0,id+41.0));
        value = .15 + .48*uv.y;
        if (uv.y < .38+.39*a) value = .28;
        if (uv.y < .22+.34*b) value = .095;
        value += .06*dfNoise(uv*16.0);
    }
    return vec3(.78,.889,1.0)*value*tint;
}

void main() {
    int kind = int(dfData.x);
    float phase = smoothstep(14.0,68.0,DfTick);
    vec3 ray = normalize(dfRay);
    vec3 col;
    if (kind == 0) {
        col = dfMist(ray,phase);
        // A restrained overhead cue only in the last three metres of flight.
        col += vec3(.09,.145,.19)*smoothstep(17.0,20.0,DfEye.y)*smoothstep(.23,.91,ray.y);
    } else if (kind == 1) {
        col = dfFloor(dfLocal.xz,ray,phase);
    } else if (kind == 2 || kind == 7) {
        col = dfWall(ray,phase);
    } else if (kind == 3) {
        float edge = max(abs(dfLocal.x)-1.5,dfLocal.y-4.0);
        float lip = 1.0-smoothstep(.016,.052+fwidth(edge)*.7,edge);
        col = vec3(.028,.061,.107) + vec3(.495,.657,.78)*lip;
    } else if (kind == 4) {
        col = vec3(.006,.012,.028)+vec3(.045,.08,.144)*dfNoise(dfLocal.xy*3.0);
    } else if (kind == 5) {
        col = dfPrint(dfData.y);
        col += vec3(.051,.079,.107);
    } else {
        float u = dfLocal.x;
        float v = dfLocal.y;
        float fleck = dfNoise(vec2(u*3.3,v*102.0-DfTime*2.0));
        float ridge = u - .58*sin(v*24.0+dfData.z+DfTime*.78);
        float shine = exp2(-24.0*ridge*ridge)*dfSq(max(0.0,cos(v*36.0-DfTime*.91)));
        shine += smoothstep(.81,.99,fleck)*smoothstep(.52,.97,abs(u));
        col = vec3(.006,.014,.03) + vec3(.037,.069,.11)*u*u
            + vec3(.67,.844,1.0)*shine*(.34+fleck)*(.34+.66*phase);
    }
    // Sub-LSB stationary dither breaks banding on the near-black sky.
    col += (fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711,.005837))))-.5)/255.0;
    fragColor = vec4(col,1.0);
}

#version 150
in vec2 vUV;
in vec4 vColor;
uniform float FlowTime;
out vec4 fragColor;

float flowHash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(0.1031,0.1030,0.0973));
    q += dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}

float flowGrain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.0-2.0*f);
    return mix(mix(flowHash(i),flowHash(i+vec2(1,0)),f.x),
               mix(flowHash(i+vec2(0,1)),flowHash(i+vec2(1)),f.x),f.y);
}

void main() {
    // Each strip carries its material in a disjoint U interval. V runs from -1 to 1.
    float kind = floor(vUV.x*0.5);
    float u = clamp(vUV.x-2.0*kind,0.0,1.0);
    float v = vUV.y;
    float envelope = max(0.0,4.0*u*(1.0-u));
    float aa = clamp(fwidth(v),0.008,0.28);
    if (kind > 2.5) {
        float glint = smoothstep(0.78,0.98,u);
        vec3 facet = mix(vColor.rgb*(0.25+u),vec3(1.0,0.98,0.88),0.75*glint);
        facet += vColor.rgb*0.4*exp2(-abs(v)*7.0);
        float opacity = vColor.a*(0.48+0.5*u);
        fragColor = vec4(facet*(0.88+0.45*v)*opacity,opacity);
        return;
    }
    float core, body, haze;
    if (kind < 0.5) {
        // Tapered filaments, compact hot centre and a broad optical skirt.
        float d = abs(v)/max(0.06,sqrt(envelope));
        core = 1.0-smoothstep(0.02,0.095+aa,d);
        body = exp2(-d*7.0);
        haze = exp2(-d*d*4.5);
    } else {
        float phase = 5.5*u-FlowTime*3.7;
        float fold = flowGrain(vec2(phase,v*3.2+u*2.4))-0.5;
        float grain = flowGrain(vec2(phase*1.8,v*12.0+fold*3.0));
        float ridge = v+0.29+fold*0.09;
        float d = abs(ridge);
        float taper = sqrt(envelope);
        float w = (0.47+fold*0.33+grain*0.28)*taper;
        core = (1.0-smoothstep(0.01,0.065+aa,d))*taper;
        body = (1.0-smoothstep(w*0.22,w+aa,d))*(0.52+grain*0.48);
        haze = exp2(-d*3.5)*taper;
        if (kind > 1.5) {
            // The broken back of the blade is dark even against bright sky.
            float cut = smoothstep(-0.29-aa,-0.27+aa,v);
            body = mix(body*0.25,body,cut);
            core += 0.32*exp2(-abs(ridge-0.21-fold*0.14)*36.0);
            float wake = exp2(-abs(ridge-0.51-fold*0.19)*26.0)*taper;
            body += wake*(0.32+grain*0.55);
            haze += 0.36*wake;
        }
    }
    float fade = vColor.a*smoothstep(0.0,0.22,envelope)*(1.0-smoothstep(0.78,1.0,abs(v)));
    vec3 tint = vColor.rgb;
    vec3 ink = tint*mix(0.32,1.0,body);
    if (kind > 1.5) ink *= 0.14+0.86*exp2(-abs(v+0.29)*7.0);
    vec3 light = mix(tint,vec3(1.0,0.98,0.93),0.84);
    float opacity = clamp(body+core*0.55+haze*0.18,0.0,1.0);
    fragColor = vec4((ink*body+light*core*1.28+tint*haze*0.46)*fade,opacity*fade);
}

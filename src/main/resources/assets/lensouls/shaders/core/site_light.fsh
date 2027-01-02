#version 150
uniform float SiteTime;
in vec2 lensPos;
flat in vec4 lensData;
out vec4 fragColor;

float lsGauss(float d,float widthPx){
    float q=d/widthPx;
    return exp(-q*q);
}
float lsBox(vec2 p,vec2 halfSize){
    return 1.0-smoothstep(-0.012,0.012,max(abs(p.x)-halfSize.x,abs(p.y)-halfSize.y));
}
void main(){
    vec2 p=lensPos;
    int k=int(lensData.r*255.0+0.5);
    int tone=int(lensData.g*255.0+0.5);
    float t=SiteTime;
    float r=length(p);
    if(k<=3){
        vec3 tint=tone==0?vec3(.46,.875,1.):tone==1?vec3(1.,.835,.54):vec3(.77,.675,1.);
        float a=lensData.b;
        float age=lensData.a;
        float pulse=.5+.5*sin(2.65*t);
        if(k==3){
            fragColor=vec4(.09,.06,.16,.5*lsGauss(r,.38));
            return;
        }
        float snap=k==2?1.-smoothstep(.03,.84,age):0.;
        if(k==2 && age>.83){
            float stamp=lsGauss(length(vec2(p.x*.44,p.y-.38*p.x)),.039);
            fragColor=vec4(tint,.52*stamp);
            return;
        }
        float radius=.32+.025*pulse-.075*a;
        float split=.064*(1.-a);
        float rimA=length(p-vec2(split,.0))-radius;
        float rimB=length(p+vec2(split,.0))-radius-.054*(1.-a);
        float aa=max(.012,.74*fwidth(r));
        float rims=lsGauss(rimA,aa)+.79*lsGauss(rimB,aa);
        float inner=lsGauss(r,.16+.017*pulse+.06*a);
        float core=1.-smoothstep(.045,.12+.028*a,r);
        float bloom=lsGauss(r,.51+.075*pulse);
        float flare=lsGauss(r,.13+.48*snap)*snap;
        float power=core+inner*.97+bloom*.44+rims*.86+flare*1.8;
        vec3 luminous=mix(tint,vec3(1.),clamp(core+.31*inner+.65*flare,0.,1.));
        float cut=lsGauss(r-radius-.028,.085)*.43;
        float opacity=clamp(power+cut,0.,1.)*(1.-smoothstep(.73,1.,r));
        fragColor=vec4(luminous*clamp(power/(power+cut+.001)+.1,0.,1.),opacity*(k==2?.2+.8*snap:1.));
        return;
    }
    // The teaching chest is an individual reflected surface. Its film cannot be looted.
    if(k==4 || k==5){
        float body=lsBox(p+vec2(0,.38),vec2(.97,.59));
        float lid=lsBox(p-vec2(0,.58),vec2(.97,.37));
        float brass=step(.79,abs(p.x))+.7*step(.89,abs(p.y));
        vec3 metal=mix(vec3(.08,.065,.13),vec3(.72,.68,.90),min(brass,1.));
        if(k==4){
            metal=mix(metal,vec3(.96,.82,.5),lsBox(p-vec2(0,.18),vec2(.145,.2)));
            metal*=1.-.95*lsBox(p-vec2(0,.17),vec2(.04,.085));
        } else {
            metal*=.52;
            float film=lsBox(p-vec2(0,.51),vec2(.51,.285));
            float holes=step(.19,abs(p.y-.51))*step(.56,fract((p.x+.5)*8.));
            metal=mix(metal,vec3(.77,.71,.94)*(1.-holes),film);
        }
        fragColor=vec4(metal,max(body,lid));
    } else if(k==6){
        float route=abs(p.y-.53*abs(p.x)-.16*sin(p.x*6.)+.34);
        float ink=step(p.y,0.);
        fragColor=vec4(vec3(mix(ink,1.-ink,lsGauss(route,.052))),.92);
    } else if(k==7){
        float u=abs(p.x)-.55;
        float head=1.-smoothstep(.21,.24,length(vec2(u*1.8,p.y-.31)));
        float coat=lsBox(vec2(u,p.y+.5),vec2(.21-.085*p.y,.52));
        float grain=.045*sin(450.*p.y);
        fragColor=vec4(vec3(.08+grain+.79*max(head,coat)),.97);
    } else if(k==8){
        float w=.22+.09*sin(6.*p.y+t);
        float bend=p.x+.22*sin(p.y*4.-t)+.16*cos(7.*p.y+2.*t);
        float vapor=lsGauss(bend,w)*(.58+.37*sin(11.*p.y+4.*t));
        fragColor=vec4(.81,.76,.99,vapor*(1.-smoothstep(.75,1.,abs(p.y))));
    } else {
        float seam=lsGauss(p.x+.013*sin(10.*p.y+2.*t),.018);
        float edge=min(1.-abs(p.x),1.-p.y);
        float flood=lsGauss(edge,.15)*.72+lsGauss(edge,.035);
        vec3 hue=p.x<0.?vec3(1.,.82,.51):vec3(.76,.69,1.);
        fragColor=vec4(hue,k==10?min(1.,.14+.35*seam+flood):.88*seam);
    }
}

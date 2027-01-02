#version 150
uniform sampler2D FsNoise;
uniform vec3 FsEye;
uniform vec4 FsStage;
uniform float FsTime;
uniform float FsActor;
in vec3 fsRay;
in vec3 fsPoint;
flat in int fsKind;
out vec4 fragColor;

float esNoise(vec2 esP) { return textureLod(FsNoise,(esP+.5)/256.,0.).r; }
float esBell(float esX) { return exp2(-esX*esX); }

// The same erosion front shades the opening, the shafts below it and the illuminated stone.
float esInk(vec2 esP,float esBreak) {
    vec2 esQ = esP*vec2(.44,.18)+vec2(.008,-.011)*FsTime;
    float esW = esNoise(esQ);
    float esV = esNoise(esQ*2.7+esW*1.9);
    return esP.x+.26*esP.y+4.2*(esW-.5)+2.5*(esV-.5)
        +1.12*(esNoise(esQ*7.+esV*1.3)-.5)-mix(18.,1.3,esBreak);
}

// Six monoliths around a 44-block radius. Compute only the nearest angular sector.
vec3 esHall(vec3 esR,float esEnd) {
    vec2 esD = esR.xz/max(.0001,length(esR.xz));
    float esB = dot(FsEye.xz,esD);
    float esT = sqrt(max(.0,1936.+esB*esB-dot(FsEye.xz,FsEye.xz)))-esB;
    vec2 esHit = FsEye.xz+esD*esT;
    float esY = FsEye.y+esT*esR.y/max(.015,length(esR.xz));
    float esA = atan(esHit.x,-esHit.y);
    float esU = (fract(esA*.95492966)-.5)*46.0767;
    float esX = abs(esU);
    float esHaze = esBell((esY-3.)*.049);
    float esLift = smoothstep(-12.,2.,esY);
    float esCloud = esNoise(esHit*.047+esY*.026+FsTime*.007);
    float esRock = esNoise(vec2(esU*2.7,esY*.21));
    float esEdge = 1.-smoothstep(2.81,2.99,esX);
    float esPlane = .18+.37*smoothstep(-2.5,2.7,esU)+.07*esRock;
    esPlane += .31*esBell((esX-2.52)*9.)-.14*esBell((esX-2.27)*15.);
    esPlane -= .23*esBell((esX-1.46)*11.);
    float esMist = .21+.72*esHaze*(.55+.52*esCloud);
    float esDistant = (.41+.23*esCloud+.32*esBell((esY-22.)*.045))*(1.-smoothstep(36.,52.,esY));
    float esWall = mix(esDistant,.035+esPlane*.38,esEdge);
    esWall += .24*esBell((esX-3.01)*8.)+.085*esBell((esX-3.)*1.4);
    vec3 esHallCol = vec3(.014,.024,.031)+vec3(.082,.119,.14)*esLift*(esWall+.21*esMist);
    esHallCol += vec3(.056,.081,.098)*esMist*esHaze;
    return mix(esHallCol,vec3(.013,.008,.023)+vec3(.051,.027,.074)*esMist*(.21+.61*esWall),esEnd);
}

vec3 esVault(vec3 esR,float esBreak,float esEnd,float esClose) {
    vec3 esSky = esHall(esR,esEnd);
    float esCap = clamp((47.-FsEye.y)/max(.0001,esR.y),0.,180.);
    vec2 esAt = FsEye.xz+esR.xz*esCap;
    float esRad = length(esAt);
    float esSeal = 1.-esClose;
    if (esR.y>0. && esRad<53.) {
        float esLens = 13.6*esSeal;
        float esEdge = esRad-esLens;
        vec2 esPolar = esAt/max(.01,esRad);
        float esFlaw = esNoise(esAt*.17+esPolar*5.8*smoothstep(.0,9.,esRad));
        float esNotch = esBreak*(1.7*smoothstep(.47,.87,esFlaw)+.45*esNoise(esAt*1.32));
        float esLip = esEdge+esNotch;
        float esLit = 1.-smoothstep(-.045,.07,esLip);
        float esErode = esInk(esAt*.66,esBreak);
        float esClean = 1.-smoothstep(-.37,.32,esErode);
        vec3 esOpening = mix(vec3(.024,.01,.037),vec3(.74,.838,.89)*(.96+.06*esNoise(esAt*.24)),esClean);
        esOpening += vec3(.33,.14,.44)*esBell(esErode*1.66)*esBreak;
        esOpening = mix(esOpening,vec3(.006,.004,.013),esEnd);
        float esMould = .29*esBell((esEdge-.82)*2.)+.76*esBell((esEdge-1.28)*11.);
        esMould += .24*esBell((esEdge-2.4)*1.6)+.18*esBell((esEdge-3.18)*6.);
        vec3 esCeil = vec3(.018,.028,.036)+vec3(.13,.18,.207)*esMould;
        esCeil *= 1.-.74*esEnd;
        vec3 esDisc = mix(esCeil,esOpening,esLit);
        float esRim = esBell(esLip/(.12+.31*esFlaw));
        float esGap = smoothstep(.19,.44,esFlaw);
        esDisc += esSeal*(esRim*mix(vec3(.41,.47,.5),vec3(1.37),esEnd)*mix(1.,esGap,esBreak)
            +mix(vec3(.18,.23,.26),vec3(.32,.22,.42),esEnd)*esBell(esLip*.41)*(.24+.91*esFlaw));
        esSky = mix(esSky,esDisc,1.-smoothstep(23.,53.,esRad));
    }

    // Vary the light across the chord traversed by the ray, not across the screen.
    float esAcross = dot(esR.xz,esR.xz);
    float esT = clamp(-dot(FsEye.xz,esR.xz)/max(.0001,esAcross),0.,esCap);
    vec3 esP = FsEye+esR*esT;
    float esH = clamp(esP.y/47.,0.,1.);
    vec2 esQ = esP.xz/(.86+.20*esH);
    esQ.x += esBreak*.52*sin(esP.y*.14+esQ.y*.6);
    float esBend = esInk(esQ,esBreak);
    float esBlind = smoothstep(-1.1,1.1,esBend);
    float esRise = smoothstep(.4,16.,esP.y+max(0.,esR.y)*5.);
    float esReach = smoothstep(.0,5.,esT+max(0.,esR.y)*8.)*smoothstep(-.6,1.1,esP.y);
    float esL = length(esQ);
    float esBody = 1.-smoothstep(3.6,8.65,esL);
    float esSlow = esNoise(esQ*.52+FsTime*.009);
    float esRay = esNoise(esQ*1.86+FsTime*.016);
    float esFine = esNoise(esQ*6.-FsTime*.009);
    float esStream = .57*esSlow+.31*esRay+.12*esFine;
    float esStrength = (.092+.60*esRise)*esReach*esSeal*(1.-smoothstep(32.,48.,esP.y));
    esStrength *= mix(smoothstep(10.5,15.,esRad),1.,esEnd);
    float esBroad = esBody*(.28+1.22*esStream)*(.99-.94*esBlind)+.13*esBell(esL*.066);
    vec3 esLight = vec3(.81,.921,1.)*esBroad;
    esLight += vec3(.22,.082,.31)*esBell(esBend*.52)*esBody*esBreak;
    float esThreads = smoothstep(.61,.82,esSlow*.36+esRay*.48+esFine*.16);
    vec3 esAfter = vec3(.82,.77,.98)*(.033+.8*esThreads)*esBody
                 + vec3(.154,.076,.212)*esBell(esL*.091)*(.42+.54*esRay);
    esSky += esStrength*mix(esLight,esAfter,esEnd);
    // Motes on a concentric shell, rising only in the light.
    float esB = dot(FsEye.xz,esR.xz);
    float esK = esB*esB-esAcross*(dot(FsEye.xz,FsEye.xz)-64.);
    if (esK>0.) {
        float esFar = (sqrt(esK)-esB)/max(.0001,esAcross);
        vec3 esPos = FsEye+esR*esFar;
        vec2 esDust = vec2(atan(esPos.x,esPos.z)*12.7324,esPos.y*1.24-FsTime*.053);
        float esSeed = esNoise(floor(esDust));
        float esPin = esBell(length(fract(esDust)-.5)*17.)*step(.982,esSeed);
        esSky += vec3(.47,.49,.56)*esPin*esStrength*smoothstep(.0,6.,esFar)*(1.-smoothstep(19.,32.,esPos.y));
    }
    return esSky;
}

void main() {
    float esBreak = clamp(FsStage.z-1.,0.,1.);
    float esEnd = max(0.,FsStage.z-2.);
    float esClose = smoothstep(.04,.43,FsStage.w);
    float esFade = smoothstep(.30,.5,FsStage.w);
    vec3 esR = normalize(fsRay);
    if (fsKind==0) {
        vec3 esSky = esVault(esR,esBreak,esEnd,esClose);
        fragColor = vec4(mix(esSky,vec3(.021,.024,.047),esFade),1.);
        return;
    }
    vec2 esP = fsPoint.xz;
    float esRadius = length(esP);
    float esPixel = max(.008,fwidth(esRadius));
    float esAA = min(.24,esPixel*.63);
    float esBroad = esNoise(esP*.33);
    float esGrain = esNoise(esP*28.)-.5;
    float esLod = 1.-smoothstep(.025,.12,length(fwidth(esP)));
    vec3 esStone = mix(vec3(.0392,.0784,.0941),vec3(.027,.016,.043),esEnd);
    float esMineral = esNoise(esP*2.7+esBroad*2.4);
    float esVeins = esNoise(esP*9.4+esMineral*2.1);
    float esBand = smoothstep(22.84,22.92,esRadius);
    esStone *= (.82+.20*esBroad+.16*esMineral+.23*esGrain*esLod)*(1.-.36*esBand);
    float esPool = esBell(esRadius*.149)*(.75+.16*esBroad+.12*esMineral+.09*esVeins);
    float esErode = esInk(esP*1.05,esBreak);
    float esLight = 1.-.85*smoothstep(-1.,1.,esErode);
    float esView = .4+.6*esBell(esP.x*.51+esP.y*.08);
    esStone += vec3(.21,.266,.308)*esPool*esLight*(1.-esEnd);
    esStone += vec3(.072,.032,.106)*esBell(esErode*.42)*esPool*esBreak;
    esStone += vec3(.064,.082,.095)*esView*esBell(esRadius*.082)*(1.-esEnd)*esLight;
    esStone += vec3(.095,.059,.14)*esEnd*(1.-esClose)*esPool*(.38+.49*esView);
    float esAngle8 = atan(esP.y,esP.x)*1.27323954+.24;
    float esJoin = abs(fract(esAngle8)-.5)*esRadius*.7854;
    float esSeam = min(esJoin,abs(esRadius-22.9));
    float esJointAA = max(.011,length(fwidth(esP))*.55);
    esStone *= 1.-.32*esBell(esSeam/esJointAA)*min(1.,.018/esJointAA)*smoothstep(2.6,5.4,esRadius);
    esStone *= 1.-FsActor*(.44*esBell(esRadius*.9)+.38*esBell(esRadius*2.1));
    if (esRadius>17.) {
        // Four uneven fissures. Keep the central combat floor uninterrupted.
        float esAngle = atan(esP.y,esP.x)*.63661977+2.;
        float esId = floor(esAngle);
        float esDepth = 25.-esRadius;
        float esLength = mix(1.33,4.8+esId*.71,esBreak);
        float esSide = (fract(esAngle)-.32-.36*fract(esId*.67))*esRadius*1.57;
        esSide += .47*abs(fract(esDepth*.51+esId)*2.-1.)+.19*esDepth+.16*esNoise(esP*4.);
        float esTaper = 1.-smoothstep(.0,esLength,esDepth);
        float esCrack = abs(esSide)-esTaper*(.036+.092*esBreak);
        if (esDepth>1.45 && esId<2.) esCrack = min(esCrack,abs(esSide-.86*(esDepth-1.45))-.041*esTaper);
        float esMetal = esBell((esRadius-23.8)/max(.041,esPixel*.62));
        float esGap = 1.-esBreak*(1.-smoothstep(.17,.49,abs(esSide)));
        esStone += vec3(.74,.665,.498)*esMetal*esGap*(1.-esEnd)*(.63+.37*min(1.,.07/esAA));
        esStone += vec3(.13,.052,.236)*esBell(esCrack/(esAA+.041))*esTaper*(.34+.66*esBreak);
        esStone *= 1.-.94*(1.-smoothstep(-esAA,esAA,esCrack))*esTaper;
    }
    if (fsKind==2) esStone *= .49*smoothstep(-5.,0.,fsPoint.y);
    fragColor = vec4(mix(esStone,vec3(.058,.061,.075),esFade),1.);
}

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
uniform float FsTint;
uniform vec4 FsPlayer;
uniform vec4 FsGhost;

float hdNoise(vec2 hdQ) { return textureLod(FsNoise,(hdQ+.5)/256.,0.).r; }
// Close the angular seam without repeating recognisable cloud shapes around the arena.
float hdCloud(vec2 hdQ,float hdCycle,float hdJoin) {
    if (hdJoin>=1.) return hdNoise(hdQ);
    return mix(hdNoise(hdQ+vec2(hdCycle,0)),hdNoise(hdQ),hdJoin);
}
float hdBell(float hdX) { return exp2(-hdX*hdX); }

// Angular sectors live in world space, with unequally spaced shoulders fading into the fog.
float hdWatcher(vec2 hdAt,float hdY,float hdPhase) {
    float hdAngle = atan(hdAt.y,hdAt.x)*.95492966+3.;
    float hdCell = floor(hdAngle);
    float hdShift = .22+.37*fract(hdCell*.713);
    float hdX = abs(fract(hdAngle)-hdShift)*19.;
    float hdAmount = mix(1.,hdPhase,mod(hdCell,2.));
    hdY *= .89+.24*fract(hdCell*.863+.23);
    float hdHead = hdBell(hdX*5.6)*hdBell((hdY-1.72)*5.1);
    float hdSlope = hdY+.38*hdX;
    float hdCoat = (1.-smoothstep(.19,.48,hdX))*smoothstep(.51,1.33,hdY)*(1.-smoothstep(1.46,1.69,hdSlope));
    return max(hdHead,hdCoat)*hdAmount*smoothstep(3.,6.,distance(hdAt,FsEye.xz));
}

// Fold the view ray about the wet surface. The soft image has no geometry or depth of its own.
float hdEcho(vec4 hdWho,vec2 hdDir,vec3 hdR,vec2 hdP,float hdSplit) {
    vec2 hdDelta = hdWho.xy-hdP;
    float hdAlong = dot(hdDelta,hdDir);
    float hdAcross = dot(hdDelta,vec2(-hdDir.y,hdDir.x))+hdSplit;
    float hdH = hdAlong*abs(hdR.y)/max(.025,length(hdR.xz));
    float hdFacing = dot(hdDir,vec2(-sin(hdWho.w),cos(hdWho.w)));
    float hdShape = hdBell(hdAcross*(3.92-abs(hdFacing)))*hdBell((hdH-.96)*1.09)
                  + .65*hdBell(hdAcross*4.3)*hdBell((hdH-1.81)*4.8);
    return hdWho.z*hdShape*smoothstep(-.14,.19,hdAlong);
}

void main() {
    vec3 hdR = normalize(fsRay);
    vec2 hdD = hdR.xz/max(.0001,length(hdR.xz));
    float hdPhase = FsStage.z-1.;
    float hdNear = smoothstep(16.,20.9,length(FsEye.xz));
    float hdStart = 18.-2.5*hdPhase-.7*hdNear;
    vec3 hdTint = mix(vec3(.045,.18,.32),vec3(.32,.055,.066),FsTint);
    vec2 hdDrift = vec2(.041,-.017)*FsTime;
    float hdB = dot(FsEye.xz,hdD);
    float hdC = dot(FsEye.xz,FsEye.xz);
    float hdRad = 20.6-2.1*hdPhase;
    float hdT = -hdB+sqrt(max(0.,hdB*hdB+hdRad*hdRad-hdC));
    vec2 hdAt = FsEye.xz+hdD*hdT;
    float hdY = FsEye.y+max(3.8,hdT)*hdR.y/max(.02,length(hdR.xz));
    vec2 hdShell = FsEye.xz+hdD*(-hdB+sqrt(max(.0,hdB*hdB+529.-hdC)));
    vec2 hdQ = vec2(atan(hdShell.y,hdShell.x)*4.0743665,clamp(hdY,-4.,24.)*.41);
    vec2 hdWind = vec2(.41*sin(FsTime*.067),hdDrift.y);
    float hdJoin = smoothstep(-12.8,-9.,hdQ.x);
    float hdLow = hdCloud(hdQ+hdWind,25.6,hdJoin);
    float hdMid = hdCloud(hdQ*2.-hdWind+hdLow*1.56,51.2,hdJoin);
    float hdWisps = hdCloud(hdQ*4.+hdMid*1.9+hdWind,102.4,hdJoin);
    float hdMist = .43*hdLow+.31*hdMid+.17*hdWisps+.09*hdCloud(hdQ*8.+hdWisps,204.8,hdJoin);
    float hdHorizon = hdBell(max(0.,hdY-.61)/(1.21+5.4*hdMist))*(1.-smoothstep(.24,.82,hdR.y));
    // The upper light and its wet reflection share the same direction.
    vec3 hdLight = vec3(.072,.462,-.884);
    float hdBloom = max(0.,dot(hdR,hdLight));
    hdBloom *= hdBloom;
    vec3 hdSky = vec3(.031,.042,.055)+vec3(.032,.041,.046)*hdLow;
    hdSky += vec3(.093,.117,.118)*hdBloom*hdBloom*hdBloom*(.67+.58*hdMist)*(1.-.23*hdPhase);
    hdSky += vec3(.144,.177,.202)*hdHorizon*(.19+1.24*hdMist);
    float hdSidelight = smoothstep(.13,.94,abs(hdShell.x)*.04348);
    float hdDye = hdSidelight*(.17+.64*hdMist)*hdHorizon*hdBell((hdY-.27)*.48);
    hdSky += hdTint*hdDye;

    // A second bank has independent parallax and a very low, uneven crest.
    float hdBank = max(0.,-hdB+sqrt(max(0.,hdB*hdB+hdStart*hdStart-hdC)));
    float hdStep = min(hdBank,fsKind==0 ? 55. : length(fsRay.xz)*mix(.87,1.,smoothstep(17.,21.,length(fsPoint.xz))));
    vec2 hdLayer = FsEye.xz+hdStep*hdD;
    float hdAlt = FsEye.y+hdStep*hdR.y/max(.02,length(hdR.xz));
    vec2 hdCurl = hdLayer*.32+vec2(.22,.68)*clamp(hdAlt,-1.,9.)+hdDrift;
    float hdMass = hdNoise(hdCurl+hdMist*.68);
    float hdTuft = hdNoise(hdCurl*2.7+hdMass*1.28-hdDrift*1.6);
    float hdFog = .62*hdMass+.38*hdTuft;
    float hdCrest = .31+1.48*hdFog*hdFog;
    float hdRoll = hdBell(max(.0,hdAlt-.09)/hdCrest)*smoothstep(.12,.74,hdFog)*smoothstep(.5,5.,hdStep);
    vec3 hdAsh = vec3(.245,.278,.293)+hdTint*(.026+.28*hdSidelight);
    if (fsKind==0) {
        float hdBody = hdWatcher(hdAt,hdY,hdPhase)*smoothstep(.0,1.5,hdT);
        hdSky *= 1.-hdBody*(.12+.24*hdMist);
        hdSky += hdTint*.09*hdBody*(1.-hdBody);
        fragColor = vec4(mix(hdSky,hdAsh,hdRoll*.59),1.);
        return;
    }
    vec2 hdP = fsPoint.xz;
    float hdDist = length(hdP);
    float hdFoot = length(fwidth(hdP));
    float hdFine = 1.-smoothstep(.024,.127,hdFoot);
    float hdWet = hdNoise(hdP*vec2(.39,.58));
    float hdStreak = hdNoise(hdP*vec2(1.53,2.7)+hdWet*1.8);
    vec3 hdPit = textureLod(FsNoise,(hdP*vec2(4.8,8.1)+hdStreak+.5)/256.,0.).rgb;
    float hdGrain = hdNoise(hdP*vec2(18.,29.)+hdPit.r*.87);
    float hdMicro = mix(.5,hdGrain,hdFine);
    float hdPores = mix(.5,hdPit.r,1.-smoothstep(.1,.45,hdFoot));
    float hdFilm = .45*hdWet+.24*hdStreak+.19*hdPores+.12*hdMicro;
    float hdWater = smoothstep(.53,.605,hdFilm);
    float hdGraze = max(.0,1.-abs(hdR.y));
    float hdMask = .17+.22*hdWet+.61*hdWater;
    vec3 hdStone = vec3(.06275,.07059,.08627)*(.73+.31*hdWet+.14*hdStreak);
    vec2 hdBump = (hdPit.gb-.5)*(.075+.23*(1.-hdWater))*hdFine;
    vec3 hdRef = normalize(vec3(hdR.x+hdBump.x,-hdR.y+hdBump.y,hdR.z));
    float hdHighlight = max(0.,dot(hdRef,hdLight));
    float hdGloss = pow(hdHighlight,12.+34.*hdWet);
    hdStone += vec3(.115,.149,.172)*hdGloss*hdMask*(.32+.93*hdMicro);
    hdStone += (hdSky*.52+hdTint*hdDye*.72)*hdMask*hdGraze*hdGraze;
    hdStone += (.032*(hdMicro-.5)+.019*(hdPores-.5))*(1.-.56*hdWater);
    float hdOffset = (hdStreak-.5)*.13;
    float hdFigure = hdEcho(FsGhost,hdD,hdR,hdP,hdOffset);
    float hdSelf = hdEcho(FsPlayer,hdD,hdR,hdP,-hdOffset);
    hdStone *= 1.-(.28+.31*hdMask)*(hdSelf+hdFigure);
    hdStone += hdPhase*.037*vec3(hdEcho(FsGhost,hdD,hdR,hdP,hdOffset+.095),0.,
                                    hdEcho(FsGhost,hdD,hdR,hdP,hdOffset-.095));
    float hdContact = length(hdP-FsGhost.xy);
    hdStone *= 1.-FsActor*(.48*hdBell(hdContact*2.74)+.37*hdBell(hdContact*.96));
    float hdPool = hdNoise(hdP*.41+hdDrift+hdMid);
    float hdF = smoothstep(hdStart-1.2,21.,hdDist+(hdPool-.5)*2.);
    hdF += (1.-hdF)*smoothstep(8.-2.*hdPhase,hdStart,hdDist)*(.43+.43*hdPool);
    float hdVeil = smoothstep(6.,21.,length(fsRay))*(.19+.39*hdMid);
    hdF = max(hdF,hdVeil)*smoothstep(.54,3.35,length(fsRay));
    hdF = max(hdF,smoothstep(20.58,21.,hdDist));
    vec3 hdResult = mix(hdStone,hdSky,fsKind==2 ? 1. : hdF);
    float hdSpread = mix(smoothstep(3.1,hdStart,hdStep)*.41+.18,.59,smoothstep(17.,21.,hdDist));
    fragColor = vec4(mix(hdResult,hdAsh,hdRoll*hdSpread),1.);
}

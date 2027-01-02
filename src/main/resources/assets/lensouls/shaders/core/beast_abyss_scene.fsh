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

uniform float FsLift;
float baNoise(vec2 baP) { return textureLod(FsNoise,(baP+.5)/256.,0.).r; }
float baBell(float baX) { return exp2(-baX*baX); }

// Broad rock shelves receding behind one another. The edges are ridges in world space.
// The central gap stays clear even when the player walks out to a flank.
float baWall(vec3 baR,float baDepthZ,float baGap,float baSeed) {
    float baT = (FsEye.z+baDepthZ)/max(.001,-baR.z);
    vec2 baAt = FsEye.xy+baR.xy*baT;
    float baX = abs(baAt.x)/baDepthZ;
    float baY = baAt.y/baDepthZ;
    float baSide = step(0.,baAt.x);
    float baV = baY*4.7+.81*baSide+baSeed;
    float baSlope = baNoise(vec2(baV,baSeed*8.3));
    float baCut = baNoise(vec2(floor(baV*4.2),8.+baSeed));
    float baChips = baNoise(vec2(baV*19.,baSide*8.1));
    float baEdge = baGap+.122*baSlope+.023*baCut+.022*baChips+.16*baY;
    baEdge += baSide*(baSeed>10. ? .16 : -.11)+.062*floor(baY*3.1+baSide*.61);
    float baRidge = baX+.091*baY+.041*baSlope+.008*baChips;
    float baSteps = baNoise(vec2(floor(baRidge*13.),baSeed+baSide));
    float baRoof = .25+.44*(baRidge-baGap)+.15*baSteps+.093*baNoise(vec2(baRidge*15.,baSide));
    float baShape = smoothstep(-.011,.011,baX-baEdge)*(1.-smoothstep(baRoof-.021,baRoof+.023,baY));
    float baStrata = baNoise(vec2(baRidge*31.,baV*1.4+baSeed));
    float baStone = .56+.23*baSteps+.18*baStrata;
    return baShape*baStone*smoothstep(.11,.47,-baR.z)*smoothstep(-.13,.19,baY)
                    *(1.-smoothstep(.08,.68,baY));
}

vec3 baDepth(vec3 baR,float baEnd,float baOpen) {
    float baT = FsTime*.015;
    vec3 baA = FsEye+baR*103.;
    vec2 baQ = vec2(baA.x*.037+baA.z*.013,baA.y*.125+baA.z*.018);
    float baMass = baNoise(baQ+vec2(baT*.6,baT));
    float baWisp = baNoise(baQ*2.31+baMass*1.62+vec2(-baT*.39,baT));
    float baFine = baNoise(baQ*5.79+baWisp*1.84+baT);
    float baFold = baNoise(baQ*12.+baFine*1.78);
    float baFog = .37*baMass+.29*baWisp+.21*baFine+.13*baFold;
    float baNorth = smoothstep(-.4,.99,-baR.z);
    float baH = baA.y+5.-baNorth*10.+7.2*(baFog-.5);
    float baAir = baBell(baH*.029);
    float baLight = baBell(baH*.059)*(.21+.96*baFog);
    vec3 baSky = vec3(.0196,.0235,.0471);
    if (baEnd<1.) {
        vec3 baCloud = vec3(.051,.065,.104)*smoothstep(-.4,.23,baR.y)*(.36+baFog);
        baCloud += vec3(.19,.228,.274)*baAir*(.27+.84*baNorth);
        baCloud += vec3(.53,.589,.63)*baLight*(.18+.77*baNorth);
        float baFar = baWall(baR,167.,.46,21.);
        float baNear = baWall(baR,94.,.82,7.);
        baCloud *= (1.-.44*baFar)*(1.-.54*baNear);
        vec2 baLow = vec2(FsEye.x+baR.x*47.,FsEye.y+baR.y*47.)*vec2(.114,.31);
        float baRoll = baNoise(baLow+baWisp*.86+vec2(-baT,baT));
        baCloud += vec3(.107,.136,.161)*baBell((baH+9.)*.052)*baRoll;
        baSky += baCloud*(1.-baEnd);
    }
    if (baEnd>0.) {
        vec3 baToCore = vec3(0.,7.5,-14.25)-FsEye;
        float baRange = max(1.,length(baToCore));
        float baCos = dot(baToCore/baRange,baR);
        float baEdge = baRange/sqrt(baRange*baRange+23.*23.);
        float baRho = baCos-baEdge;
        float baUmbra = smoothstep(-.017,.042,baRho);
        vec2 baCorona = baR.xy*6.+vec2(baR.z*3.,baT*.18);
        float baRoll = baNoise(baCorona);
        float baFlame = baNoise(baCorona*3.6+1.24*baRoll);
        float baRim = baRho+.007*(baFlame-.52);
        vec3 baNight = vec3(.029,.019,.052)*(.42+.64*baMass);
        baNight += vec3(.139,.062,.196)*baBell(baRim*(11.-6.*baRoll))*(.49+.49*baFlame);
        baNight += vec3(.163,.137,.214)*baBell(baRim*46.)*(.17+.8*baRoll);
        baNight += vec3(.32,.307,.39)*baBell(baRim*126.)*smoothstep(.56,.84,baFlame*.57+.43*baRoll);
        baSky = mix(baSky,baSky*(1.-.78*baUmbra)+baNight*(1.-.94*baUmbra),baEnd);
    }
    vec3 baDust = FsEye+baR*34.;
    vec2 baUv = vec2(atan(baDust.z,baDust.x)*19.09859,baDust.y*.68+FsTime*.046-FsLift);
    vec2 baId = textureLod(FsNoise,(floor(baUv)+.5)/256.,0.).rg;
    float baDot = baBell(length(fract(baUv)-.5)*21.)*step(.991,baId.x);
    baSky += vec3(.183,.195,.21)*baDot*baBell(baDust.y*.053)*(.36+baId.y*.47);
    // Low bank behind the forearms, matched by the fading abdomen on the actor.
    float baToBank = (-19.-FsEye.z)/min(-.001,baR.z);
    vec2 baBank = FsEye.xy+baToBank*baR.xy;
    float baCover = (1.-smoothstep(5.3,12.,abs(baBank.x)))*(1.-smoothstep(0.,4.7,baBank.y));
    baCover *= smoothstep(-5.,-1.,baBank.y)*smoothstep(.04,.42,-baR.z);
    baSky = mix(baSky,mix(vec3(.504,.573,.68),vec3(.034,.019,.058),baEnd),baCover);
    return mix(vec3(.021,.024,.047),baSky,baOpen);
}

// Only large, worn facets on the lip. The centres of the two palms are +/-13, -14.25.
vec3 baLedge(vec2 baP, float baEnd) {
    float baGap = min(FsStage.x-length(baP),baP.y-FsStage.y);
    float baMass = baNoise(baP*.234);
    float baWorn = baNoise(baP*1.52+baMass);
    float baChip = baNoise(baP*5.4+baWorn*.68);
    float baPixel = length(fwidth(baP));
    float baDetail = 1.-smoothstep(.024,.15,baPixel);
    float baGrain = (baNoise(baP*24.)-.5)*baDetail;
    float baLip = 1.-smoothstep(.12,4.45,baGap+.82*(baMass-.5));
    float baEdge = 1.-smoothstep(.0,.42,baGap);
    float baAngle = atan(baP.y,baP.x)*2.546479+.42;
    float baSector = baAngle+.157*baMass+.066*baWorn+.017*baChip;
    float baSlab = baNoise(vec2(floor(baSector),35.));
    float baWidth = abs(fract(baSector)-.5);
    float baSplit = smoothstep(.482,.499,baWidth);
    vec3 baRock = vec3(.112,.138,.16)*(.68+.45*baMass+.19*baWorn);
    float baChisel = abs(baWorn-.48);
    float baSurface = .055+.058*baSlab+.04*baMass+.085*baChip+.075*baChisel;
    baRock = mix(baRock,vec3(.85,.91,1.)*baSurface,baLip);
    baRock += (.032*baGrain+.022*(baChip-.5))*(1.+baLip);
    baRock *= 1.-.76*baLip*baSplit;
    baRock += vec3(.051,.061,.073)*baLip*baBell((baWidth-.474)*61.);
    baRock += vec3(.077,.101,.128)*baEdge*(.24+.86*baWorn);
    baRock += vec3(.052,.062,.074)*baBell((baP.y+15.)*.195)*(.46+.77*baMass);
    baRock *= 1.-.32*baEnd;
    if (fsKind==2) {
        float baWallGrain = baNoise(baP*.92+fsPoint.y*.063);
        float baLayer = baNoise(vec2(baAngle*4.,fsPoint.y*1.3+baWorn));
        float baTerm = smoothstep(-7.65,.06,fsPoint.y);
        float baSlit = abs(fract(baAngle+.031*baLayer)-.5);
        baRock *= (.31+.53*baWallGrain+.23*baSlab+.4*baLayer)*baTerm;
        baRock *= 1.-.77*smoothstep(.47,.5,baSlit);
        baRock += vec3(.12,.145,.172)*(1.-baTerm)*(.64+.42*baLayer)*(1.-.68*baEnd);
    } else {
        vec2 baClaw = vec2(abs(baP.x)-13.,baP.y+14.25);
        float baShade = baBell(length(baClaw*vec2(.235,.294)));
        float baPress = baBell(length((baClaw-vec2(0.,.95))*vec2(.41,.51)));
        float baDigit = baBell(length((baClaw-vec2(.12,2.36))*vec2(.35,.82)));
        float baShadow = min(.92,.44*baShade+.51*baPress+.41*baDigit);
        baRock *= 1.-FsActor*smoothstep(.73,.84,FsStage.w)*baShadow;
        float baJ = .64*(baWorn-.5)+.21*(baChip-.5);
        float baCrack = abs(abs(baClaw.x+baJ-.43)-(.58*baClaw.y+.65));
        float baTaper = 1.-smoothstep(1.5,5.86,length(baClaw));
        float baAA = max(.027,.33*baPixel);
        baRock *= 1.-.77*baTaper*baBell(baCrack/baAA)*min(1.,.055/baAA);
    }
    return baRock;
}

void main() {
    float baEnd = clamp(FsStage.z-4.,0.,1.);
    float baOpen = smoothstep(.5,.84,FsStage.w);
    if (fsKind==0) {
        fragColor = vec4(baDepth(normalize(fsRay),baEnd,baOpen),1.);
        return;
    }
    fragColor = vec4(mix(vec3(.058,.061,.075),baLedge(fsPoint.xz,baEnd),baOpen),1.);
}

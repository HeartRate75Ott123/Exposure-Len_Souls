#version 150
uniform vec3 FaEye;
uniform vec4 FaPose;
uniform float FaRed;
uniform sampler2D FaSkin;
uniform sampler2D FaLight;
uniform sampler2D FaAir;
uniform vec2 FaClock;
in vec3 faPoint;
in vec3 faNormal;
in vec2 faUv;
out vec4 fragColor;

void main() {
    vec4 faBase = texture(FaSkin,faUv);
    if (faBase.a < .10) discard;
    vec4 faGlow = texture(FaLight,faUv);
    vec3 faN = normalize(faNormal);
    float faKey = max(dot(faN,vec3(-.42,.79,.44)),0.0);
    float faSide = max(dot(faN,vec3(.74,.14,-.65)),0.0);
    vec3 faRim = FaPose.z < .5 ? mix(vec3(.11,.29,.55),vec3(.54,.08,.09),FaRed) : vec3(.19,.22,.27);
    vec3 faCol = faBase.rgb*(.54+faKey*.57) + faSide*faRim;
    float faVis = FaPose.w;
    if (FaPose.z < .5) {
        float faEdge = 1.-abs(dot(faN,normalize(FaEye-faPoint)));
        faCol += vec3(.13,.184,.213)*faEdge*faEdge*smoothstep(.68,2.,faPoint.y);
        faCol *= .62+.38*smoothstep(0.,.28,faPoint.y);
    } else if (FaPose.z < 3.5) {
        float faUnder = smoothstep(.34,2.53,faPoint.y);
        float faDim = smoothstep(1.,2.,FaClock.y)*smoothstep(-.35,.48,faPoint.x);
        faCol *= (.77+.27*faUnder)*mix(vec3(1.),vec3(.85,.77,.91),faDim);
        faCol += vec3(.09,.117,.14)*max(0.,faN.y)*faUnder;
    } else {
        float faHeight = smoothstep(3.0,29.0,faPoint.y);
        float faDepth = smoothstep(14.0,53.0,distance(FaEye,faPoint));
        float faEnd = smoothstep(4.,5.,FaClock.y);
        float faBack = smoothstep(16.,26.,-faPoint.z);
        float faHaze = .01+.084*faHeight+.086*faDepth*faHeight+.11*faBack;
        vec3 faAir = mix(vec3(.31,.37,.48),vec3(.11,.077,.172),faEnd);
        float faShadow = smoothstep(.0,.96,faPoint.y);
        faCol *= mix(.47,1.,faShadow);
        faCol *= mix(vec3(.93,.977,1.),vec3(.73,.72,.86),faEnd);
        faCol = mix(faCol,faAir,faHaze);
        float faWidth = 1.-smoothstep(6.5,12.,abs(faPoint.x));
        float faBaseFog = faWidth*(1.-smoothstep(1.1,6.3,faPoint.y));
        if (faBaseFog>0.) {
            vec2 faQ = faPoint.xy*vec2(.35,.66)+vec2(.028,.019)*FaClock.x;
            float faFold = textureLod(FaAir,(faQ+.5)/256.,0.).r;
            float faCloud = textureLod(FaAir,(faQ*3.1+faFold+.5)/256.,0.).r;
            vec3 faMist = mix(vec3(.504,.573,.68),vec3(.034,.019,.058),faEnd);
            float faBlend = max(.39+.39*faFold+.22*faCloud,1.-smoothstep(.58,2.2,faPoint.y));
            faCol = mix(faCol,faMist,faBaseFog*faBlend);
        }
        float faRimPower = max(0.,dot(faN,vec3(.0,-.69,-.723)));
        faCol += mix(vec3(.096,.129,.178),vec3(.119,.072,.15),faEnd)*faRimPower*faShadow;
        faVis = smoothstep(.0,.38,faVis*1.38-.95*faHeight);
    }
    if (faVis < .002) discard;
    faCol = max(faCol,faGlow.rgb*faGlow.a*1.16);
    fragColor = vec4(faCol,faVis);
}

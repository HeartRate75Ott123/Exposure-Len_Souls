#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 DfView;
uniform vec3 DfEye;
uniform float DfTime;
uniform float DfTick;
uniform float DfClosed;
out vec3 dfRay;
out vec3 dfLocal;
flat out vec4 dfData;

mat2 dfTurn(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c,s,-s,c);
}

void main() {
    vec4 info = floor(Color * 255.0 + 0.5);
    int kind = int(info.x);
    float id = info.y;
    float drift = smoothstep(28.0,76.0,DfTick);
    float t = DfTime;
    vec3 p = Position;
    dfLocal = p;
    dfData = info;
    if (kind == 0) {
        dfRay = p;
        gl_Position = DfView * vec4(p * 24.0,1.0);
        gl_Position.z = gl_Position.w;
        return;
    }
    if (kind == 2 || kind == 6 || kind == 7) {
        // Walls remain outside the playable area. Far silhouettes only emerge as the fog opens.
        float s = mod(id,2.0) == 0.0 ? 1.0 : -1.0;
        float beat = t * .21 + id * 3.7;
        if (kind == 6) {
            float k = info.z;
            float h = p.y;
            float f = h * 10.3 + beat + k * .79;
            float belly = sin(3.14159*h);
            float w = (.11 + .93 * belly*belly) * (1.0 - .35*k);
            w *= .49 + .51*drift;
            float twist = f * 1.72;
            float ribbon = w * p.z;
            dfLocal = vec3(p.z,h,k);
            p = vec3(p.x + s * (sin(f)*1.8 + sin(f*1.54)*.73 + 4.0*h) + ribbon*cos(twist),
                     -9.5 + h*(22.0 + k*2.5) + ribbon*.3*sin(f),
                     3.5 + 1.45*cos(f*.81) + h*2.8 + ribbon*sin(twist));
        }
        if (kind == 7) {
            p.y += sin(beat) * .72 + (1.0-drift)*5.0;
            p.z += drift*1.7;
        }
        p.xy = dfTurn(s * drift * (.36 + .18*sin(id*1.7) + .046*sin(beat))) * p.xy;
        p.yz = dfTurn(drift * (.32 + .09*cos(beat))) * p.yz;
        p.xz = dfTurn(s * drift * (.49 + .22*sin(id))) * p.xz;
        vec2 facing = -normalize(UV0);
        p.xz = mat2(facing.y,-facing.x,facing.x,facing.y) * p.xz;
        p.xz += UV0 * (1.0 + drift * .13);
        p.y += 5.5 + drift * (9.0 + 3.1*cos(id*2.91) + .85*sin(beat));
        if (id == 3.0) p.y += drift*7.0;
        if (id >= 6.0) p.y += 13.0;
    } else if (kind == 4 || kind == 5) {
        dfLocal = vec3(UV0,0);
        if (kind == 5) {
            float a = t*.29 + id*2.96;
            vec2 card = (UV0-.5)*vec2(1.7,1.275) * (.54 + .52*fract(id*.71));
            if (mod(id,3.0)>.5) card *= smoothstep(14.0,41.0,DfTick);
            card = dfTurn(.56*sin(a*.82) + id*.34)*card;
            vec2 right = normalize(vec2(-p.z,p.x));
            right = dfTurn(.85*cos(a))*right;
            p.xz += right*card.x + vec2(cos(a),sin(a))*.69;
            p.y += card.y + .69*sin(a*1.22) + drift*(1.4+1.8*cos(id));
        }
    }
    dfRay = p - DfEye;
    gl_Position = DfView * vec4(dfRay,1.0);
    if (kind == 4 && DfClosed < .5) gl_Position = vec4(0,0,2,1);
}

#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 vUV;
out vec4 vColor;
out vec3 vLocalPos;
out vec3 vViewNormal;
out vec3 vViewDir;

void main() {
    vUV = UV0;
    vColor = Color;
    vLocalPos = Position;
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    vViewNormal = normalize(mat3(ModelViewMat) * Normal);
    vViewDir = normalize(-viewPos.xyz);
    gl_Position = ProjMat * viewPos;
}

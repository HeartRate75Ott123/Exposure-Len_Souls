#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 vMeta;
out vec4 vCol;
out vec3 vNorm;
out vec3 vLocalPos;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vMeta = UV0;
    vCol = Color;
    vNorm = Normal;
    vLocalPos = Position;
}

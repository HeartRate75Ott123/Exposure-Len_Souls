#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 LabPlayerPos;

out vec2 vMeta;
out vec4 vCol;
out vec3 vNorm;
out vec3 vLocalPos;

void main() {
    // Static architecture uses scene coordinates. Dynamic passes are camera-relative.
    vLocalPos = UV0.x < 4.5 ? Position - LabPlayerPos : Position;
    gl_Position = ProjMat * ModelViewMat * vec4(vLocalPos, 1.0);
    vMeta = UV0;
    vCol = Color;
    vNorm = Normal;
}

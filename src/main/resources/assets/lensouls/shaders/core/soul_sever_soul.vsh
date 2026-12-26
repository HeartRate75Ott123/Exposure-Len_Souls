#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 ssUv;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    ssUv = UV0 * 2.0 - 1.0;
}

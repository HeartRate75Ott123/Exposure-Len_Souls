#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 SwCenter;

out vec2 swUv;
out vec3 swLocalPos;
out vec3 swNormal;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    swUv = UV0;
    swLocalPos = Position;
    vec3 delta = Position - SwCenter;
    swNormal = length(delta) > 1.0e-5 ? normalize(delta) : vec3(0.0, 1.0, 0.0);
}

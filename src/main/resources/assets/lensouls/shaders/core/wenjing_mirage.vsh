#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 MirageEye;
out vec3 mrWorld;
out vec3 mrRay;
out vec4 mrPigment;
out vec2 mrKind;
out vec3 mrNormal;
void main(){
    mrRay = Position;
    mrWorld = Position + MirageEye.xyz;
    mrPigment = Color;
    mrKind = UV0;
    mrNormal = Normal;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}

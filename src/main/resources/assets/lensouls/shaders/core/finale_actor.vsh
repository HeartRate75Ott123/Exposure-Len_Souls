#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 FaView;
uniform vec3 FaEye;
uniform vec4 FaPose;
out vec3 faPoint;
out vec3 faNormal;
out vec2 faUv;

void main() {
    faPoint = Position * vec3(-1,1,-1) * FaPose.x;
    faPoint.z += FaPose.y;
    if (FaPose.z > .5 && FaPose.z < 3.5) faPoint.y += .3;
    faNormal = Color.rgb*2.0-1.0;
    faUv = UV0;
    gl_Position = FaView * vec4(faPoint-FaEye,1);
}

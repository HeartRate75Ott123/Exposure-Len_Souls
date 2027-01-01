#version 150

in vec3 Position;
uniform mat4 TgInverseViewProjection;
out vec3 tgRay;

void main() {
    // Two points on the view ray cancel view translations (bobbing, zoom).
    vec4 a = TgInverseViewProjection * vec4(Position.xy, -1.0, 1.0);
    vec4 b = TgInverseViewProjection * vec4(Position.xy,  0.0, 1.0);
    tgRay = b.xyz * a.w - a.xyz * b.w;
    gl_Position = vec4(Position.xy, 1.0, 1.0);
}

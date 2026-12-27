#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 vUV;
out vec4 vColor;
out float vAge;
out float vVariant;

void main() {
    // UV.y stores -(1+age), age, +(1+age) along the three rails. Age stays below 0.5.
    vVariant = floor(UV0.x * 0.25);
    vUV = vec2(UV0.x - 4.0 * vVariant, abs(UV0.y) < 0.75 ? 0.0 : sign(UV0.y));
    vAge = fract(abs(UV0.y));
    vColor = Color;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}

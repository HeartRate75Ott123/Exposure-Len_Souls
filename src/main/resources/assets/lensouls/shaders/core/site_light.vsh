#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 SiteVP;
out vec2 lensPos;
flat out vec4 lensData;
void main(){
    gl_Position=SiteVP*vec4(Position,1.0);
    lensPos=UV0;
    lensData=Color;
}

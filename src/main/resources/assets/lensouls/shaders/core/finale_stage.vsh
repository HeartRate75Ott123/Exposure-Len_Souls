#version 150
in vec3 Position;
in vec4 Color;
uniform mat4 FsView;
uniform vec3 FsEye;
uniform vec4 FsStage;
out vec3 fsRay;
out vec3 fsPoint;
flat out int fsKind;

void main() {
    fsKind = int(Color.r*255.0+.5);
    if (fsKind == 0) {
        fsRay = Position;
        fsPoint = vec3(0);
        gl_Position = FsView * vec4(fsRay * 24.0,1);
        gl_Position.z = gl_Position.w;
        return;
    }
    float fsBroken = smoothstep(.50,.75,FsStage.w);
    vec3 fsP = vec3(Position.x * FsStage.x,Position.y * 5.8,max(Position.z * FsStage.x,FsStage.y));
    float fsShelf = fract(sin(floor(atan(Position.z,Position.x+.00001)*2.546479+.42)+.25)*2384.17);
    float fsBite = sin(17.*Position.x-31.*Position.z)+.54*cos(24.*Position.x+13.*Position.z);
    if (Position.y==0. && length(Position.xz)>.99) {
        // Wear stays on the lip, within a fraction of one block of the actual walkable floor.
        fsP.y -= (.12+.069*fsBite)*fsBroken*smoothstep(-15.,-13.,fsP.z);
        fsP.xz *= 1.+.005*fsBroken*fsBite;
    }
    if (Position.y < 0.0) {
        float fsDepth = -Position.y;
        float fsLayer = sin(fsP.x*1.1+fsP.z*.64);
        float fsBlock = sign(fsDepth-.33);
        fsP.y += fsDepth*(.65*fsLayer-fsBroken*(.81+1.91*fsShelf));
        fsP.y += fsBroken*(1.-fsDepth)*(.74*fsShelf+.21*fsBite);
        fsP.xz *= 1.+fsDepth*(-.07+.04*sin(fsP.z*.8-fsP.x*.38));
        fsP.xz *= 1.+fsBroken*(.089*fsShelf+.021*fsLayer-.031-fsDepth*.073-.019*fsBlock);
    }
    fsPoint = fsP;
    fsRay = fsP - FsEye;
    gl_Position = FsView * vec4(fsRay,1);
}

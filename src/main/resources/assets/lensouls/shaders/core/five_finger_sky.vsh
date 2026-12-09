#version 150

// 终焉圣骸 · 五指悬庭天穹 — 全屏远平面深度掩码顶点着色器
// z = 1.0 配合 GL_LEQUAL 深度测试，仅绘制未被地形/建筑/实体遮挡的天空像素（Iris/Sodium/原版全兼容）。

in vec3 Position;

out vec2 vScreen;

void main() {
    vScreen = Position.xy;
    gl_Position = vec4(Position.xy, 1.0, 1.0);
}

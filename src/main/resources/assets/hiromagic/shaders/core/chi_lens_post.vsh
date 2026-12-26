#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

out vec2 lensCenter;
out vec4 lensColor;

void main() {
    // Position 已是裁剪空间坐标，全屏三角形直接写出。
    gl_Position = vec4(Position, 1.0);
    lensCenter = UV0;
    lensColor = Color;
}

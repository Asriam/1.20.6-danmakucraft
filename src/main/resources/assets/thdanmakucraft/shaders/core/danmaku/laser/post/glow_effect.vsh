#version 150

// 全螢幕 blit 用的頂點著色器（跟 thunder_laser 同一套）：
// BLIT_SCREEN 只有 Position，所以 UV 直接從 Position.xy 取。

in vec3 Position;

out vec2 texCoord;

void main() {
    vec2 screenPos = Position.xy * 2.0 - 1.0;
    gl_Position = vec4(screenPos.x, screenPos.y, 1.0, 1.0);
    texCoord = Position.xy;
}

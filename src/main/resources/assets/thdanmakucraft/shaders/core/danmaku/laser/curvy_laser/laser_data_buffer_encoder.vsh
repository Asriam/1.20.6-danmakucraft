#version 150

in vec2 Position;
in vec4 ObjectData;

uniform ivec2 BufferTextureSize;
out vec2 texCoord;
out vec4 vObjectData;

void main()
{
    // Pixel Coordinates -> NDC
    vec2 Pos = Position.xy / BufferTextureSize;
    vec2 screenPos = Pos/*vec2(Pos.x, 1.0f- Pos.y)*/ * 2.0 - 1.0;

    gl_Position = vec4(screenPos, 1.0, 1.0);
    gl_PointSize = 1.0;   // 每個 vertex = 一格像素

    // 傳遞 Pixel Coordinates
    texCoord = Position.xy / BufferTextureSize;
    vObjectData = ObjectData;
}
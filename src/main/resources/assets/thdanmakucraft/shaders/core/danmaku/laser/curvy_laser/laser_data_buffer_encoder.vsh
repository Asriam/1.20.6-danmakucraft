#version 150

in vec3 Position;
in vec4 ObjectData;

uniform ivec2 BufferTextureSize;
out vec2 texCoord;
out vec4 vObjectData;

void main()
{
    // Pixel Coordinates -> NDC
    vec2 screenPos = (Position.xy / BufferTextureSize) * 2.0 - 1.0;

    gl_Position = vec4(screenPos, 1.0, 1.0);
    gl_PointSize = 1.0;   // 每個 vertex = 一格像素

    // 傳遞 Pixel Coordinates
    texCoord = Position.xy;
    vObjectData = ObjectData;
}
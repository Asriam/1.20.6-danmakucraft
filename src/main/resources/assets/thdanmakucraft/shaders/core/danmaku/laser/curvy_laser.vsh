#version 150

in vec3 Position;
in vec4 Color;
in vec4 Color2;
in vec4 VEC4;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 vRayDirection;
out vec4 vColor;
out vec4 vCore;
out vec4 vParams;

void main() {
    vec2 size = vec2(
        2.0 / ProjMat[0][0],
        2.0 / ProjMat[1][1]
    );
    vec4 viewPos = vec4(vec2(Position.xy - 0.5f) * size,-1.0f, 1.0);
    gl_Position = ProjMat * viewPos;
    vRayDirection = viewPos.xyz;
    vColor = Color;
    vCore = Color2;
    vParams = VEC4;
}

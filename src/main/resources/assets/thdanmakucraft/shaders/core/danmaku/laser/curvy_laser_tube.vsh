#version 150

in vec3 Position;
in vec3 Normal;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vColor;
out vec3 vNormalVS;
out vec3 vViewDir;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;

    // 法線轉到 view space，fragment 才能做 fresnel / 邊緣光
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    vNormalVS = viewRot * Normal;
    vViewDir = -viewPos.xyz;
    vColor = Color;
}

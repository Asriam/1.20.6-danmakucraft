#version 150

#moj_import <thdanmakucraft:ray_casting_shapes.glsl>
// 曲線雷射：只畫一個 quad，在 fragment 裡把膠囊沿著 Nodes 陣列做空間扭曲。
uniform mat4 ProjMat;
uniform mat4 ModelViewMat;
uniform int NodeCount;

in vec3 vRayDirection;
in vec4 vColor;
in vec4 vCore;
in vec4 params;

out vec4 fragColor;

void main() {
    fragColor = vec4(0.0f);
}


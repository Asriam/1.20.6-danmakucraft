#version 330 core

#moj_import <thdanmakucraft:rotation_matrix.glsl>

uniform mat4 ProjMat;
uniform mat4 ModelViewMat;
uniform vec2 ScreenSize;

in vec3 Position;
//in int VertexIndex;
in vec3 Position2;
in vec3 Rotation;
in vec3 Scale;
in vec4 Color;
in vec4 Color2;
in vec4 VEC4;
in int Shape;

// 相機到這個頂點的射線（view space）
out vec3 vRayDirection;
// 傳給 fragment shader 的資料
flat out vec3 ObjectPosition;
flat out vec3 ObjectRotation;
flat out vec3 ObjectRadius;
flat out vec4 BulletColor;
flat out vec4 CoreColor;
flat out vec4 params;
flat out mat4 inversedPojMat;
flat out int ShapeType;

flat out mat3 RotationMatrix;
flat out vec3 CenterVS;
//out vec3 roLocal;
//out vec3 rdLocal;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;
    vRayDirection = viewPos.xyz;
    ObjectPosition = Position2;
    ObjectRotation = Rotation;
    ObjectRadius = Scale;
    BulletColor = Color;
    CoreColor = Color2;
    params = VEC4;
    inversedPojMat = inverse(ProjMat);
    ShapeType = Shape;

    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    RotationMatrix = viewRot * rotationMatrixFromEulerAngle(ObjectRotation);
    CenterVS = (ModelViewMat * vec4(ObjectPosition, 1.0)).xyz;
}

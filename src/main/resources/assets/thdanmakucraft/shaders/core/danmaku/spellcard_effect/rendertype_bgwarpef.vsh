#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec3 Position2;
in vec3 Scale;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 vRayDirection;
flat out mat4 uInvProjection;
flat out mat4 uInvModelView;
flat out vec3 EllipsoidPosition;
flat out vec3 EllipsoidRadius;
flat out vec4 vertexColor;

void main() {
    mat3 normalMat = mat3(transpose(inverse(ModelViewMat)));
    vec2 size = vec2(
        2.0 / ProjMat[0][0],
        2.0 / ProjMat[1][1]
    );
    vec4 viewPos = vec4(vec2(Position.xy - 0.5f) * size,-1.0f, 1.0);
    gl_Position = ProjMat * viewPos;
    vRayDirection = viewPos.xyz;
    vertexColor = Color;
    EllipsoidPosition = Position2;
    EllipsoidRadius = Scale;
    //normal = normalize(normalMat * Normal);
    uInvProjection = inverse(ProjMat);
    uInvModelView = inverse(ModelViewMat);
    //normal2 = mat3(uInvModelView) * normal;
}

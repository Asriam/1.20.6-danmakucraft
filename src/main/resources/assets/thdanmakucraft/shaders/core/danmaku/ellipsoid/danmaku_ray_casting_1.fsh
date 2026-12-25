#version 150

#moj_import <thdanmakucraft:ray_casting_shapes.glsl>
#moj_import <thdanmakucraft:ray_marching_flame.glsl>
#moj_import <thdanmakucraft:ray_marching_shapes.glsl>
uniform sampler2D DepthBuffer;

uniform vec2 ScreenSize;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Timer;

in vec3 vRayDirection;

flat in vec3 ObjectPosition;
flat in vec3 ObjectRotation;
flat in vec3 ObjectScale;
flat in vec4 BulletColor;
flat in vec4 CoreColor;
flat in mat4 inversedPojMat;
flat in vec4 params;
flat in int ShapeType;

flat in mat3 RotationMatrix;
flat in vec3 CenterVS;

out vec4 fragColor;

vec3 clipToView(vec2 uv, float depth) {
    vec4 clipPos = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 viewPos = inversedPojMat * clipPos;
    return viewPos.xyz / viewPos.w;
}

float GetCameraDistance(vec2 uv, float rawDepth)
{
    // Raw Depth: [0, 1] -> NDC: [-1, 1]
    vec4 clipPos = vec4(
    uv * 2.0 - 1.0,
    rawDepth * 2.0 - 1.0,
    1.0
    );

    // Reconstruct View Space Position
    vec4 viewPos = inversedPojMat * clipPos;

    viewPos.xyz /= viewPos.w;

    // Euclidean Distance
    return length(viewPos.xyz);
}

void main()
{
    vec2 texCoord = gl_FragCoord.xy/ScreenSize;
    UvDepthNormal e1;
    vec4 flameColor = vec4(0.0);
    float gradient = 1.0f;
    vec4 params_ = params;
    switch (ShapeType) {
        //case 1: e1 = RayCastingElliposid(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectRadius, true) ; break;
        //case 2: e1 = RayCastingElliposid(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectRadius, true); break;
        case 3: {
            //e1 = RayCastingCube(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectRadius, true);
            e1 = RayCastingCube(ProjMat, vRayDirection, RotationMatrix, CenterVS, ObjectScale, true);
            float alpha = pow(max(abs((e1.uv.x)*2.0f-1.0f), abs((e1.uv.y)*2.0f-1.0f)), params.y);
            gl_FragDepth = e1.depth;
            fragColor = vec4(BulletColor.rgb, BulletColor.a*alpha) + vec4(CoreColor.rgb, CoreColor.a*(1.0f - alpha));
            return;
        }
        case 4: e1 = RayCastingPaperStar(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectScale, 0.55f, true); break;
        case 5: e1 = RayCastingEighthNote(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectScale, true); break;
        case 6: e1 = RayCastingEighthRest(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectScale, true); break;
        case 7: e1 = RayCastingQuarterRest(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectScale, true); break;
        case 8: {
            UvDepthNormalColor flame = RayMarchVolumetricFlame(ModelViewMat, ProjMat, vRayDirection,
                    ObjectPosition, ObjectRotation, ObjectScale, Timer *  0.1f,
                    BulletColor, CoreColor, true);
            e1.uv = flame.uv;
            e1.depth = flame.depth;
            e1.normal = flame.normal;
            flameColor = flame.color;
            break;
        }
        case 12: e1 = RayCastingCylinder(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectScale, true) ; break;
        case 13: e1 = RayCastingCone(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectScale, true) ; break;
        case 14: {
            //e1 = RayMarchingTorus(ProjMat, vRayDirection, RotationMatrix, CenterVS, ObjectRadius, true);
            e1 = RayCastingTorus(ProjMat, vRayDirection, RotationMatrix, CenterVS, vec3(1.0f,1.0f,1.0f), ObjectScale.x, ObjectScale.y, false, true);
            break;
        }
        case 64: {
            //e1 = RayCastingPartialEllipsoid(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectRadius, -1.0f, 0.0f, true, true);
            e1 = RayCastingPartialEllipsoid(ProjMat, vRayDirection, RotationMatrix, CenterVS, ObjectScale, -1.0f, 0.0f, true, true);
            gradient = pow((e1.uv.y - 0.5f)*2.0f,0.4f);
            break;
        }
        case 65: {
            //e1 = RayCastingPartialEllipsoid(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectRadius, -1.0f, 0.0f, false, true);
            e1 = RayCastingPartialEllipsoid(ProjMat, vRayDirection, RotationMatrix, CenterVS, ObjectScale, -1.0f, 0.0f, false, true);
            gradient = pow((e1.uv.y - 0.5f)*2.0f,0.4f);
            break;
        }
        case 66: {
            e1 = RayCastingPartialEllipsoid2(
                ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation,
                vec3(ObjectScale.xy,ObjectScale.z),
                -1.0f+params.x*2.0f, -1.0f+params.y*2.0f,
                false, true
            );
            params_ = vec4(0.0f, 1.0f, 0.3f, 1.0f);
            break;
        }
        default : {
            //e1 = RayCastingElliposid(ModelViewMat, ProjMat, vRayDirection, ObjectPosition, ObjectRotation, ObjectRadius, true);
            e1 = RayCastingElliposid(ProjMat, vRayDirection, RotationMatrix, CenterVS, ObjectScale, false, true);
            break;
        }
    }
    gl_FragDepth = e1.depth;
    vec3 viewAngle = normalize(-vRayDirection);
    float rimStrength = 1 - max(dot(viewAngle, e1.normal),0.0f);
    //vec4 params = vec4(0.5f,1.5f,0.2f,0.3f);
    float rimFactor  = pow(rimStrength-params_.z, params_.w);
    float rimFactor2 = pow(rimStrength+1.0f-params_.x, params_.y);
    vec4 rim  = vec4(rimFactor);
    vec4 rim2 = vec4(rimFactor2);
    float sceneDepth  = GetCameraDistance(texCoord,texture(DepthBuffer, texCoord).r);
    float bubbleDepth = GetCameraDistance(texCoord,gl_FragDepth);
    float distance = abs(bubbleDepth - sceneDepth);
    float threshold = 0.3f;
    float normalizedDistance = clamp(distance / threshold, 0.0, 1.0);
    vec4 intersection = mix(vec4(1), vec4(0), pow(normalizedDistance,2));
    vec4 BubbleColor = BulletColor * gradient;
    vec4 outColor = max(vec4(1.0-(clamp(rim,0.0f,1.0f)+max(intersection,0.0f))),0.0f)*1.6f*BubbleColor + max(vec4(1.0-(rim2+clamp(intersection,0.0f,1.0f))),0.0f)*1.6f*(CoreColor*2.0f-1.0f);
    fragColor = outColor;

    if (ShapeType == 8) {
        // 體積火焰：顏色已經在 RayMarchVolumetricFlame 內用 BulletColor / CoreColor 混好
        fragColor = vec4(flameColor.rgb * 2.6,
                         clamp(flameColor.a * BulletColor.a * 2.0f, 0.0, 1.0));
    }
}


#version 120

#moj_import <thdanmakucraft:rotation_matrix.glsl>
// -----------------------------------------------------------------------------
// -----------------------------------------------------------------------------
// Torus (donut) ray casting (sphere tracing, local Z = 環的軸)
//   _size.x = major radius（管中心到環心的距離）
//   _size.y = radial radius（管在 XY 平面裡的粗細）
//   _size.z = axial radius（管的厚度：Z 方向，可單獨拉扁 / 拉胖）
//   甜甜圈繞著 local Z 軸、躺在 XY 平面上；管截面是橢圓。
//   uv: u = 繞 Z 的大圈角度、v = 繞管的小圈角度
// -----------------------------------------------------------------------------

float intersectSDF(float distA, float distB) {
    return max(distA, distB);
}

float unionSDF(float distA, float distB) {
    return min(distA, distB);
}

float differenceSDF(float distA, float distB) {
    return max(distA, -distB);
}

float smoothUnionSDF(float d1, float d2, float k) {
    float h = clamp(0.5 + 0.5 * (d2 - d1) / k, 0.0, 1.0);
    return mix(d2, d1, h) - k * h * (1.0 - h);
}

/** 橢圓截面甜甜圈 SDF：軸 = Z，管截面是 (radial, z) 平面上的橢圓。 */
float TorusSDF(vec3 p, float majorR, float radialR, float axialR) {
    vec2 q = vec2(length(p.xy) - majorR, p.z);
    vec2 r = max(vec2(radialR, axialR), vec2(1.0e-4));
    return (length(q / r) - 1.0) * min(r.x, r.y);
}

/** SDF 梯度（四面體取樣）→ local 空間法線。 */
vec3 TorusNormal(vec3 p, float majorR, float radialR, float axialR) {
    const vec2 e = vec2(0.0015, -0.0015);
    return normalize(
    e.xyy * TorusSDF(p + e.xyy, majorR, radialR, axialR) +
    e.yyx * TorusSDF(p + e.yyx, majorR, radialR, axialR) +
    e.yxy * TorusSDF(p + e.yxy, majorR, radialR, axialR) +
    e.xxx * TorusSDF(p + e.xxx, majorR, radialR, axialR));
}

float EllipsoidSDF( in vec3 p, in vec3 r )
{
    float k1 = length(p/r);
    return (k1-1.0)*min(min(r.x,r.y),r.z);
}



UvDepthNormal RayMarchingTorus(mat4 ProjectionMat, vec3 vRayDirection,
                            mat3 R, vec3 centerVS, vec3 _size, bool shouldDiscard) {
    vec3 ro = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rd = normalize(transpose(R) * normalize(vRayDirection));

    float majorR = max(abs(_size.x), 1.0e-4);
    float radialR = clamp(abs(_size.y), 1.0e-4, majorR * 0.999);   // 管粗細不能超過 major，否則自交
    float axialR = max(abs(_size.z), 1.0e-4);                      // 厚度（Z 方向）

    // 包圍球快速剔除
    float bound = majorR + max(radialR, axialR);
    float b = dot(ro, rd);
    float cc = dot(ro, ro) - bound * bound;
    float hh = b * b - cc;

    float tHit = 0.0;
    bool hit = false;

    if (hh >= 0.0) {
        hh = sqrt(hh);
        float tStart = max(-b - hh, 0.0);
        float tEnd = -b + hh;
        float t = tStart;

        for (int i = 0; i < 96; i++) {
            float d = TorusSDF(ro + rd * t, majorR, radialR, axialR);
            if (d < 0.0015) {
                tHit = t;
                hit = true;
                break;
            }
            t += max(d * 0.85, 0.0015);
            if (t > tEnd) {
                break;
            }
        }
    }

    if (!hit) {
        if(shouldDiscard) discard;
        return notHitResult();
    }

    float tUse = hit ? tHit : 0.0;
    vec3 hitLocal = ro + rd * tUse;

    vec3 normalLocal = hit ? TorusNormal(hitLocal, majorR, radialR, axialR) : vec3(0.0, 0.0, 1.0);
    if (dot(normalLocal, rd) > 0.0) {
        normalLocal = -normalLocal;
    }

    vec3 hitVS = centerVS + R * hitLocal;
    vec3 normalVS = normalize(R * normalLocal);

    // ------------------------------------------------------------------ UV
    // 極座標兩圈：u = 繞 Z 的大圈、v = 繞管的小圈（v 依橢圓兩個半徑正規化，貼圖不會被拉變形）
    vec2 tube = vec2(length(hitLocal.xy) - majorR, hitLocal.z);
    float u = atan(hitLocal.y, hitLocal.x) * (0.5 / PI) + 0.5;
    float v = atan(tube.y / max(axialR, 1.0e-4), tube.x / max(radialR, 1.0e-4)) * (0.5 / PI) + 0.5;
    vec2 torusUV = vec2(u, v);

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);
    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }
    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = torusUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

UvDepthNormal RayCastingTorus(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection, vec3 centerPos, vec3 rotation, vec3 _size, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;
    return RayMarchingTorus(ProjectionMat, vRayDirection, R, centerVS, _size, shouldDiscard);
}
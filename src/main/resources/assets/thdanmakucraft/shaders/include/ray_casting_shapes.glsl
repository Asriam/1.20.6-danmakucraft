#version 120

#moj_import <thdanmakucraft:rotation_matrix.glsl>
#define PI 3.14159265359

struct UvDepthNormal{
    bool hit;
    vec2 uv;
    float depth;
    vec3 normal;
    vec3 normalLocal;
};

UvDepthNormal notHitResult(){
    UvDepthNormal result;
    result.hit = false;
    return result;
}

UvDepthNormal RayCastingElliposid(mat4 ProjectionMat, vec3 vRayDirection, mat3 R, vec3 centerVS, vec3 _radius, bool invert, bool shouldDiscard){
    // 相機射線（view space，相機在原點）
    vec3 roVS = vec3(0.0);
    vec3 rdVS = normalize(vRayDirection);

    // View -> Ellipsoid Local
    vec3 roLocal = transpose(R) * (roVS - centerVS);
    vec3 rdLocal = transpose(R) * rdVS;

    // 避免半徑為 0 造成除以零（NaN 會讓整個 ellipsoid 消失）
    vec3 radius = max(abs(_radius), vec3(1.0e-4));

    // Ellipsoid -> Unit Sphere
    vec3 ro = roLocal / radius;
    vec3 rd = rdLocal / radius;

    // Ray Intersection（rd 除以 radius 後長度不再是 1，所以要用一般二次式
    // a*t^2 + 2b*t + c = 0，不能假設 a = 1）
    float a = dot(rd, rd);
    float b = dot(ro, rd);
    float c = dot(ro, ro) - 1.0;

    float h = b * b - a * c;

    if (h < 0.0){
        if (shouldDiscard) discard;
        return notHitResult();
    }

    h = sqrt(h);

    float t = (-b - h) / a;

    if (t < 0.0 || invert)
    t = (-b + h) / a;

    if (t < 0.0){
        if (shouldDiscard) discard;
        return notHitResult();
    }

    // Local Hit Position
    vec3 hitLocal = roLocal + rdLocal * t;

    // Local Normal
    vec3 normalLocal = normalize(
    hitLocal /
    (radius * radius)
    );

    if (invert)
    normalLocal = -normalLocal;

    // Local -> View Normal
    vec3 normalVS = normalize(R * normalLocal);

    // Local -> View Hit Position
    vec3 hitVS = centerVS + R * hitLocal;

    // ------------------------------------------------------------------ UV
    // ellipsoid 是「單位球」經過半徑縮放 + 旋轉的結果，所以把命中點除以半徑
    // 就得到單位球上的方向，再轉成經緯度（equirectangular）UV：
    //   u = 0..1 繞 Y 軸一圈（經度）
    //   v = 0..1 從 +Y 到 -Y（緯度）
    // 這裡用 local space，所以紋理會跟著橢圓一起旋轉。
    vec3 unitDir = normalize(hitLocal / radius);
    float u = atan(unitDir.y, unitDir.x) * (0.5 / PI) + 0.5;
    float v = clamp(acos(clamp(unitDir.z, -1.0, 1.0)) / PI, 0.0, 1.0);
    vec2 ellipsoidUV = vec2(u, v);

    // 之後要貼圖時可以直接用：
    //   vec4 tex = texture(Sampler0, ellipsoidUV);
    // （記得在 .json 的 samplers 加上 Sampler0，並在 Java 端 setShaderTexture(0, ...)）

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (clipPos.w <= 0.0){
        if (shouldDiscard) discard;
        return notHitResult();
    }

    float depth = clipPos.z / clipPos.w;
    UvDepthNormal result;
    result.hit = true;
    result.uv = ellipsoidUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

UvDepthNormal RayCastingElliposid(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection, vec3 centerPos, vec3 rotation, vec3 _radius, bool invert, bool shouldDiscard){
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;
    return RayCastingElliposid(ProjectionMat, vRayDirection, R, centerVS, _radius, invert, shouldDiscard);
}

UvDepthNormal RayCastingElliposid(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection, vec3 centerPos, vec3 rotation, vec3 _radius, bool shouldDiscard){
    return RayCastingElliposid(ModelViewMat,ProjectionMat,vRayDirection,centerPos,rotation,_radius,false,shouldDiscard);
}
// -----------------------------------------------------------------------------
// Cube (box) ray casting
// -----------------------------------------------------------------------------

/** 1/x，把 0 換成極小值，避免 slab test 出現 NaN。 */
vec3 RayCastingSafeInverse(vec3 v) {
    vec3 safe = v;
    if (abs(safe.x) < 1.0e-8) safe.x = safe.x < 0.0 ? -1.0e-8 : 1.0e-8;
    if (abs(safe.y) < 1.0e-8) safe.y = safe.y < 0.0 ? -1.0e-8 : 1.0e-8;
    if (abs(safe.z) < 1.0e-8) safe.z = safe.z < 0.0 ? -1.0e-8 : 1.0e-8;
    return 1.0 / safe;
}

/**
 * 軸對齊 box 的 slab test。
 *
 * @param tNear 近交點距離（可能為負，代表在射線起點後方）
 * @param tFar  遠交點距離
 * @return 射線與 box 有沒有交集（射線起點在 box 內也算有）
 */
bool RayCastingCubeAabb(vec3 ro, vec3 rd, vec3 boxMin, vec3 boxMax,
                        out float tNear, out float tFar) {
    vec3 invRd = RayCastingSafeInverse(rd);
    vec3 t0 = (boxMin - ro) * invRd;
    vec3 t1 = (boxMax - ro) * invRd;
    vec3 tSmall = min(t0, t1);
    vec3 tBig = max(t0, t1);

    tNear = max(max(tSmall.x, tSmall.y), tSmall.z);
    tFar = min(min(tBig.x, tBig.y), tBig.z);
    return tFar >= max(tNear, 0.0);
}

/** 單位 cube（半邊長 = 1）求交；tHit / normalLocal / hitLocal 都是 local space。 */
bool RayCastingUnitCube(vec3 ro, vec3 rd,
                        out float tHit, out vec3 normalLocal, out vec3 hitLocal) {
    float tNear;
    float tFar;
    if (!RayCastingCubeAabb(ro, rd, vec3(-1.0), vec3(1.0), tNear, tFar)) {
        return false;
    }

    // 起點在 cube 外就用近交點，在裡面就用遠交點（離開的那一面）
    tHit = tNear >= 0.0 ? tNear : tFar;
    hitLocal = ro + rd * tHit;

    // 用「最靠近哪個面」決定法線
    vec3 unit = clamp(hitLocal, vec3(-1.0), vec3(1.0));
    vec3 absUnit = abs(unit);
    normalLocal = vec3(0.0);
    if (absUnit.x >= absUnit.y && absUnit.x >= absUnit.z) {
        normalLocal.x = unit.x < 0.0 ? -1.0 : 1.0;
    } else if (absUnit.y >= absUnit.z) {
        normalLocal.y = unit.y < 0.0 ? -1.0 : 1.0;
    } else {
        normalLocal.z = unit.z < 0.0 ? -1.0 : 1.0;
    }
    return true;
}

/** 依命中面把 local 座標（[-1,1]）攤平成 0..1 UV，六個面各自使用完整貼圖。 */
vec2 RayCastingCubeUv(vec3 localUnit, vec3 normalLocal) {
    vec3 p = localUnit * 0.5f + 0.5f;
    vec3 n = abs(normalLocal);

    if (n.x >= n.y && n.x >= n.z) {
        return vec2(normalLocal.x < 0.0 ? 1.0 - p.z : p.z, p.y);
    }
    if (n.y >= n.z) {
        return vec2(p.x, normalLocal.y < 0.0 ? 1.0 - p.z : p.z);
    }
    return vec2(normalLocal.z < 0.0 ? 1.0 - p.x : p.x, p.y);
}

/**
 * Cube 版 ray casting，參數與回傳都跟 {@code RayCastingElliposid} 一致。
 *
 * <p>{@code _size} 是 cube 的「半邊長」（各軸可分開，所以也能畫長方體）；
 * 回傳的 uv 是命中面攤平後的 0..1 座標，depth 是 [0,1] 的深度，
 * normal 是 view space 的法線。</p>
 */
UvDepthNormal RayCastingCube(mat4 ProjectionMat, vec3 vRayDirection, mat3 R, vec3 centerVS, vec3 _size, bool shouldDiscard) {
    vec3 roVS = vec3(0.0);
    vec3 rdVS = normalize(vRayDirection);

    // View -> Cube Local
    vec3 roLocal = transpose(R) * (roVS - centerVS);
    vec3 rdLocal = normalize(transpose(R) * rdVS);

    vec3 halfSize = max(abs(_size), vec3(1.0e-4));

    // Cube -> Unit Cube（slab test 在單位 cube 上做）
    vec3 ro = roLocal / halfSize;
    vec3 rd = rdLocal / halfSize;

    float tHit;
    vec3 normalLocal;
    vec3 hitLocal;
    bool hit = RayCastingUnitCube(ro, rd, tHit, normalLocal, hitLocal);

    if (shouldDiscard && !hit) {
        discard;
    }

    // 沒打到的時候給一組安全值，避免 NaN 流出去
    if (!hit) {
        tHit = 0.0;
        normalLocal = vec3(0.0, 0.0, 1.0);
        hitLocal = ro;
    }

    // 回到 cube 的 local 空間（世界單位）
    vec3 hitLocalWorld = hitLocal * halfSize;
    vec3 normalVS = normalize(R * normalLocal);
    vec3 hitVS = centerVS + R * hitLocalWorld;

    vec2 cubeUV = RayCastingCubeUv(hitLocal, normalLocal);

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }

    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = cubeUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

UvDepthNormal RayCastingCube(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                             vec3 centerPos, vec3 rotation, vec3 _size, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;
    return RayCastingCube(ProjectionMat, vRayDirection, R, centerVS, _size, shouldDiscard);
    /*vec3 roVS = vec3(0.0);
    vec3 rdVS = normalize(vRayDirection);

    // View -> Cube Local
    vec3 roLocal = transpose(R) * (roVS - centerVS);
    vec3 rdLocal = normalize(transpose(R) * rdVS);

    vec3 halfSize = max(abs(_size), vec3(1.0e-4));

    // Cube -> Unit Cube（slab test 在單位 cube 上做）
    vec3 ro = roLocal / halfSize;
    vec3 rd = rdLocal / halfSize;

    float tHit;
    vec3 normalLocal;
    vec3 hitLocal;
    bool hit = RayCastingUnitCube(ro, rd, tHit, normalLocal, hitLocal);

    if (shouldDiscard && !hit) {
        discard;
    }

    // 沒打到的時候給一組安全值，避免 NaN 流出去
    if (!hit) {
        tHit = 0.0;
        normalLocal = vec3(0.0, 0.0, 1.0);
        hitLocal = ro;
    }

    // 回到 cube 的 local 空間（世界單位）
    vec3 hitLocalWorld = hitLocal * halfSize;
    vec3 normalVS = normalize(R * normalLocal);
    vec3 hitVS = centerVS + R * hitLocalWorld;

    vec2 cubeUV = RayCastingCubeUv(hitLocal, normalLocal);

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }

    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = cubeUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;*/
}

// -----------------------------------------------------------------------------
// Analytic 5-point star ray casting（圓潤輪廓 + 圓潤橫截面）
// -----------------------------------------------------------------------------

/**
 * 星形輪廓在 theta 方向的半徑。
 *
 * @param roundness 0 = 星角較尖（餘弦輪廓），1 = 非常圓潤（平滑花瓣狀星形）
 */
float StarRadiusAt(float theta, float outerRadius, float innerRatio, float roundness) {
    float base = 0.5 + 0.5 * cos(5.0 * theta);   // 1 = 尖端方向，0 = 內凹方向
    float shaped = mix(base, smoothstep(0.0, 1.0, base), clamp(roundness, 0.0, 1.0));
    return outerRadius * (innerRatio + (1.0 - innerRatio) * shaped);
}

/** 星形輪廓上一點（local xy）。 */
vec2 StarBoundary(float theta, float outerRadius, float innerRatio, float roundness) {
    float r = StarRadiusAt(theta, outerRadius, innerRatio, roundness);
    return vec2(cos(theta), sin(theta)) * r;
}

/**
 * 厚度剖面：s = 0 是中心、s = 1 是輪廓，回傳 0..1 的高度比例。
 *
 * <p>用 (1 - s²)²：中心與輪廓兩端的導數都是 0，所以橫截面是
 * 平順的透鏡形（不是菱形），中心沒有尖點、邊緣也不會出現折線。</p>
 */
float StarProfile(float s) {
    float q = 1.0 - s * s;
    return q * q;
}

/** 厚度剖面對 s 的導數。 */
float StarProfileDerivative(float s) {
    return -4.0 * s * (1.0 - s * s);
}

/** Möller–Trumbore 射線-三角形交集。 */
bool RayCastingTriangle(vec3 ro, vec3 rd, vec3 a, vec3 b, vec3 c,
                        out float tHit, out vec3 normal) {
    vec3 e1 = b - a;
    vec3 e2 = c - a;
    vec3 p = cross(rd, e2);
    float det = dot(e1, p);
    if (abs(det) < 1.0e-8) {
        return false;
    }
    float invDet = 1.0 / det;
    vec3 tv = ro - a;
    float u = dot(tv, p) * invDet;
    if (u < 0.0 || u > 1.0) {
        return false;
    }
    vec3 q = cross(tv, e1);
    float v = dot(rd, q) * invDet;
    if (v < 0.0 || u + v > 1.0) {
        return false;
    }
    float t = dot(e2, q) * invDet;
    if (t <= 0.0) {
        return false;
    }
    tHit = t;
    normal = normalize(cross(e1, e2));
    return true;
}

/**
 * 用命中位置直接算「平滑曲面」的法線（不是三角面的法線）。
 *
 * <p>曲面參數化：S(theta, s) = (s·R(theta)·cos, s·R(theta)·sin, ±H·profile(s))，
 * 法線 = cross(∂S/∂theta, ∂S/∂s)，所以即使幾何是分段的，打光也是平滑的。</p>
 */
vec3 StarSmoothNormal(vec3 hitLocal, float outerRadius, float innerRatio, float roundness,
                      float capHeight, vec3 rdLocal) {
    float theta = atan(hitLocal.y, hitLocal.x);
    float c = cos(theta);
    float sn = sin(theta);
    float r = StarRadiusAt(theta, outerRadius, innerRatio, roundness);

    float rho = length(hitLocal.xy);
    float s = clamp(rho / max(r, 1.0e-4), 0.001, 1.0);

    const float e = 0.001;
    float dr = (StarRadiusAt(theta + e, outerRadius, innerRatio, roundness)
              - StarRadiusAt(theta - e, outerRadius, innerRatio, roundness)) / (2.0 * e);

    float zSign = hitLocal.z < 0.0 ? -1.0 : 1.0;
    float df = StarProfileDerivative(s);

    vec3 dTheta = s * vec3(c * dr - sn * r, sn * dr + c * r, 0.0);
    vec3 dS = vec3(c * r, sn * r, zSign * capHeight * df);

    vec3 n = normalize(cross(dTheta, dS));
    if (dot(n, rdLocal) > 0.0) {
        n = -n;
    }
    return n;
}

/**
 * 五角星 ray casting：解析求交（不用 ray marching）。
 *
 * <p>輪廓是半徑隨角度連續變化的「圓潤五角星」曲線；
 * 厚度方向用 {@link StarProfile} 的弧面（透鏡形橫截面），
 * 幾何以 64 段扇形逼近、法線用解析曲面算，所以輪廓與明暗都是平滑的。</p>
 *
 * @param _size      (星形半徑, 星形半徑, 中心高度)
 * @param innerRatio 內外半徑比（0.45 左右）
 * @param roundness  輪廓圓潤度：0 = 星角較尖，1 = 很圓潤
 */
UvDepthNormal RayCastingStar(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                             vec3 centerPos, vec3 rotation, vec3 _size,
                             float innerRatio, float roundness, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    // 相機射線（view space，相機在原點）-> star local
    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = normalize(transpose(R) * normalize(vRayDirection));

    vec3 halfSize = max(abs(_size), vec3(1.0e-4));
    float outer = halfSize.x;
    float capHeight = halfSize.z;
    float ratio = clamp(innerRatio, 0.05, 0.95);
    float round_ = clamp(roundness, 0.0, 1.0);

    const int SEGMENTS = 64;
    const float MID_S = 0.55;

    float bestT = 1.0e30;
    bool hit = false;

    // 包圍球快速剔除
    float boundRadius = length(vec3(outer, outer, capHeight));
    float b = dot(roLocal, rdLocal);
    float cc = dot(roLocal, roLocal) - boundRadius * boundRadius;
    float hh = b * b - cc;

    // height-field 固體：只看得到面向相機的那一層，另一層永遠被遮住
    float zSign = roLocal.z >= 0.0 ? 1.0 : -1.0;

    if (hh >= 0.0) {
        // 輪廓取樣點（兩個環共用，中環直接縮放即可）
        vec2 rim[SEGMENTS + 1];
        for (int j = 0; j <= SEGMENTS; j++) {
            float theta = float(j) * PI * 2.0 / float(SEGMENTS);
            rim[j] = StarBoundary(theta, outer, ratio, round_);
        }

        vec3 apex = vec3(0.0, 0.0, capHeight * zSign);
        float midZ = capHeight * StarProfile(MID_S) * zSign;

        for (int j = 0; j < SEGMENTS; j++) {
            float tHit;
            vec3 normal;

            vec3 a = vec3(rim[j] * MID_S, midZ);
            vec3 b = vec3(rim[j + 1] * MID_S, midZ);
            vec3 c = vec3(rim[j], 0.0);
            vec3 d = vec3(rim[j + 1], 0.0);

            // 中心扇形（apex -> 中環）
            if (RayCastingTriangle(roLocal, rdLocal, apex, a, b, tHit, normal) && tHit < bestT) {
                bestT = tHit;
                hit = true;
            }
            // 中環 -> 輪廓（兩個三角形組成的四邊形）
            if (RayCastingTriangle(roLocal, rdLocal, a, c, d, tHit, normal) && tHit < bestT) {
                bestT = tHit;
                hit = true;
            }
            if (RayCastingTriangle(roLocal, rdLocal, a, d, b, tHit, normal) && tHit < bestT) {
                bestT = tHit;
                hit = true;
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }
    if (!hit) {
        bestT = 0.0;
    }

    vec3 hitLocal = roLocal + rdLocal * bestT;
    vec3 normalLocal = hit
            ? StarSmoothNormal(hitLocal, outer, ratio, round_, capHeight, rdLocal)
            : vec3(0.0, 0.0, 1.0);

    vec3 normalVS = normalize(R * normalLocal);
    vec3 hitVS = centerVS + R * hitLocal;

    // ------------------------------------------------------------------ UV
    // 平面投影；背面做鏡像，貼圖方向才不會反
    vec2 starUV = hitLocal.xy / (outer * 2.0) + 0.5;
    if (normalLocal.z < 0.0) {
        starUV.x = 1.0 - starUV.x;
    }

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }

    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = starUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}
// -----------------------------------------------------------------------------
// Lucky paper star ray casting（10 個平面摺痕）
// -----------------------------------------------------------------------------

/** 星形多邊形的第 i 個頂點（i = 0..9；偶數 = 尖端、奇數 = 內凹點）。 */
vec2 PaperStarVertex(int i, float outerRadius, float innerRatio) {
    float angle = float(i) * PI * 0.2 + PI * 0.5;
    float radius = ((i / 2) * 2 == i) ? outerRadius : outerRadius * innerRatio;
    return vec2(cos(angle), sin(angle)) * radius;
}

/**
 * 幸運星（lucky paper star）ray casting。
 *
 * <p>正面/背面各由 10 個平面三角形組成（中心一個尖點、輪廓是五角星多邊形）：
 * 相鄰面法線不同，所以星角是凸摺線（ridge）、內凹點是凹摺線（valley），
 * 就是紙摺幸運星那種「一顆一顆面」的樣子。每個方向只要 10 次三角形求交。</p>
 *
 * @param _size      (星形半徑, 星形半徑, 中心尖點高度)
 * @param innerRatio 內外半徑比（0.45 左右）
 */
UvDepthNormal RayCastingPaperStar(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                  vec3 centerPos, vec3 rotation, vec3 _size,
                                  float innerRatio, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = normalize(transpose(R) * normalize(vRayDirection));

    vec3 halfSize = max(abs(_size), vec3(1.0e-4));
    float outer = halfSize.x;
    float peak = halfSize.z;
    float ratio = clamp(innerRatio, 0.05, 0.95);

    float bestT = 1.0e30;
    vec3 bestNormal = vec3(0.0, 0.0, 1.0);
    bool hit = false;

    // 包圍球快速剔除
    float boundRadius = length(vec3(outer, outer, peak));
    float b = dot(roLocal, rdLocal);
    float cc = dot(roLocal, roLocal) - boundRadius * boundRadius;
    float hh = b * b - cc;

    if (hh >= 0.0) {
        // height field：只看面向相機的那一側
        float zSign = roLocal.z >= 0.0 ? 1.0 : -1.0;
        vec3 apex = vec3(0.0, 0.0, peak * zSign);

        for (int i = 0; i < 10; i++) {
            vec2 v0 = PaperStarVertex(i, outer, ratio);
            vec2 v1 = PaperStarVertex(i + 1, outer, ratio);
            float tHit;
            vec3 normal;
            if (RayCastingTriangle(roLocal, rdLocal, apex, vec3(v0, 0.0), vec3(v1, 0.0),
                                   tHit, normal) && tHit < bestT) {
                bestT = tHit;
                bestNormal = normal;
                hit = true;
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }
    if (!hit) {
        bestT = 0.0;
    }

    // 平面法線：保留摺線的硬邊（這是紙摺感的重點）
    if (dot(bestNormal, rdLocal) > 0.0) {
        bestNormal = -bestNormal;
    }

    vec3 hitLocal = roLocal + rdLocal * bestT;
    vec3 normalVS = normalize(R * bestNormal);
    vec3 hitVS = centerVS + R * hitLocal;

    // ------------------------------------------------------------------ UV
    // 平面投影；背面做鏡像，貼圖方向才不會反
    vec2 starUV = hitLocal.xy / (outer * 2.0) + 0.5;
    if (bestNormal.z < 0.0) {
        starUV.x = 1.0 - starUV.x;
    }

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }

    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = starUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = bestNormal;
    return result;
}
// -----------------------------------------------------------------------------
// 3D single 8th note (♪) ray marching
// -----------------------------------------------------------------------------

/** 球體 SDF。 */
float NoteSdfSphere(vec3 p, float r) {
    return length(p) - r;
}

/** 橢圓體 SDF（近似，但對 sphere tracing 夠用）。 */
float NoteSdfEllipsoid(vec3 p, vec3 r) {
    vec3 rr = max(r, vec3(1.0e-4));
    float k0 = length(p / rr);
    float k1 = length(p / (rr * rr));
    return k0 * (k0 - 1.0) / max(k1, 1.0e-6);
}

/** 膠囊（線段 + 半徑）SDF。 */
float NoteSdfCapsule(vec3 p, vec3 a, vec3 b, float r) {
    vec3 pa = p - a;
    vec3 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1.0e-8), 0.0, 1.0);
    return length(pa - ba * h) - r;
}

/** 平滑聯集（smooth min）。 */
float NoteSmoothMin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / max(k, 1.0e-4), 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

/** 二次貝茲曲線。 */
vec3 NoteBezier(vec3 p0, vec3 p1, vec3 p2, float t) {
    float u = 1.0 - t;
    return u * u * p0 + 2.0 * u * t * p1 + t * t * p2;
}

/** 三次貝茲曲線。 */
vec3 NoteCubicBezier(vec3 p0, vec3 p1, vec3 p2, vec3 p3, float t) {
    float u = 1.0 - t;
    return u * u * u * p0 + 3.0 * u * u * t * p1 + 3.0 * u * t * t * p2 + t * t * t * p3;
}

/** 圓角盒 SDF（精確、Lipschitz-safe，適合 elongated 的緞帶片段）。 */
float NoteSdfRoundBox(vec3 q, vec3 halfExtents, float radius) {
    vec3 b = max(halfExtents, vec3(1.0e-4));
    float r = clamp(radius, 0.0, min(b.x, min(b.y, b.z)) * 0.9);
    vec3 d = abs(q) - b + r;
    return length(max(d, vec3(0.0))) + min(max(d.x, max(d.y, d.z)), 0.0) - r;
}

/**
 * 沿 a->b 方向的緞帶片段：先在 xy 平面算 2D 膠囊距離，再往 z 擠出並磨圓。
 *
 * <p>這樣整條符尾是連續的「薄片」，不會像一節一節的圓柱或輪胎。</p>
 */
float NoteSdfRibbon(vec3 p, vec3 a, vec3 b, float halfWidth, float halfThickness) {
    vec3 mid = (a + b) * 0.5;
    vec3 d = b - a;
    vec2 dir = normalize(d.xy + vec2(1.0e-6, 0.0));
    vec2 nrm = vec2(-dir.y, dir.x);

    vec3 q = p - mid;
    float along = dot(q.xy, dir);
    float across = dot(q.xy, nrm);

    float halfLen = max(length(d.xy) * 0.5, 0.05);
    float thickness = max(halfThickness, 0.02);
    float width = max(halfWidth, 0.02);

    return NoteSdfRoundBox(vec3(along, across, q.z),
                           vec3(halfLen * 1.35, width, thickness),
                           min(width, thickness) * 0.85);
}

/**
 * 3D 八分音符 SDF（設計空間：x, y ∈ [-1, 1]，z 是厚度方向）。
 *
 * <p>由三個部分平滑聯集而成：
 * 1. 符頭：傾斜的橢圓體
 * 2. 符幹：細膠囊
 * 3. 符尾：沿二次貝茲曲線、半徑逐漸變細的膠囊鏈（單個 8 分音符只有一條尾巴）
 * </p>
 */
float SdEighthNote(vec3 p) {
    // 旋轉常數（符頭微微傾斜）
    const float CA = 0.9393727;   // cos(0.35)
    const float SA = 0.3428978;   // sin(0.35)

    // ---- 符頭：胖胖的橢圓體 ----
    vec3 hp = p - vec3(-0.38, -0.62, 0.0);
    hp = vec3(CA * hp.x + SA * hp.y, -SA * hp.x + CA * hp.y, hp.z);
    float head = NoteSdfEllipsoid(hp, vec3(0.46, 0.36, 0.30));

    // ---- 符幹：粗圓柱（膠囊）----
    float stem = NoteSdfCapsule(p, vec3(0.10, -0.42, 0.0), vec3(0.10, 0.92, 0.0), 0.10);

    // ---- 符尾：沿三次貝茲曲線的寬緞帶（圓角盒分段）----
    vec3 p0 = vec3(0.10, 0.92, 0.0);
    vec3 p1 = vec3(0.72, 1.08, 0.0);
    vec3 p2 = vec3(1.00, 0.35, 0.0);
    vec3 p3 = vec3(0.58, 0.10, 0.0);

    float flag = 1.0e9;
    for (int i = 0; i < 6; i++) {
        float t0 = float(i) / 6.0;
        float t1 = float(i + 1) / 6.0;
        vec3 a = NoteCubicBezier(p0, p1, p2, p3, t0);
        vec3 b = NoteCubicBezier(p0, p1, p2, p3, t1);

        float mid = 0.5 * (t0 + t1);
        float halfWidth = mix(0.30, 0.05, mid * mid);
        float halfThickness = mix(0.17, 0.05, mid);

        flag = NoteSmoothMin(flag, NoteSdfRibbon(p, a, b, halfWidth, halfThickness), 0.06);
    }

    float d = NoteSmoothMin(head, stem, 0.12);
    d = NoteSmoothMin(d, flag, 0.08);
    return d;
}

/** SDF 梯度（四面體取樣）→ local 空間法線。 */
vec3 SdEighthNoteNormal(vec3 p) {
    const vec2 e = vec2(0.0015, -0.0015);
    return normalize(
        e.xyy * SdEighthNote(p + e.xyy) +
        e.yyx * SdEighthNote(p + e.yyx) +
        e.yxy * SdEighthNote(p + e.yxy) +
        e.xxx * SdEighthNote(p + e.xxx));
}

/**
 * 八分音符 ray casting（sphere tracing）。
 *
 * <p>在「設計空間」（除以 {@code _size}）裡 march，所以非均勻縮放也不會讓距離場失真；
 * 先跟包圍球求交縮小範圍，命中後用梯度算法線、平面投影算 UV。</p>
 *
 * @param _size (半寬, 半高, 半厚)；音符在設計空間佔 x,y ∈ [-1,1]
 */
UvDepthNormal RayCastingEighthNote(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                   vec3 centerPos, vec3 rotation, vec3 _size,
                                   bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = normalize(transpose(R) * normalize(vRayDirection));

    vec3 size = max(abs(_size), vec3(1.0e-4));

    // 設計空間的射線（吸收非均勻縮放）
    vec3 roD = roLocal / size;
    vec3 rdD = normalize(rdLocal / size);

    const float BOUND = 1.6;
    float b = dot(roD, rdD);
    float cc = dot(roD, roD) - BOUND * BOUND;
    float hh = b * b - cc;

    float tHit = 0.0;
    bool hit = false;

    if (hh >= 0.0) {
        hh = sqrt(hh);
        float tStart = max(-b - hh, 0.0);
        float tEnd = -b + hh;
        float t = tStart;

        for (int i = 0; i < 96; i++) {
            float d = SdEighthNote(roD + rdD * t);
            if (d < 0.002) {
                tHit = t;
                hit = true;
                break;
            }
            t += max(d * 0.85, 0.002);
            if (t > tEnd) {
                break;
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }
    if (!hit) {
        tHit = 0.0;
    }

    vec3 hitD = roD + rdD * tHit;
    vec3 hitLocal = hitD * size;

    // 設計空間 -> local 的法線轉換（非均勻縮放用 inverse-transpose）
    vec3 normalLocal = normalize(SdEighthNoteNormal(hitD) / size);
    if (dot(normalLocal, rdLocal) > 0.0) {
        normalLocal = -normalLocal;
    }

    vec3 normalVS = normalize(R * normalLocal);
    vec3 hitVS = centerVS + R * hitLocal;

    // ------------------------------------------------------------------ UV
    // 平面投影（設計空間 x,y ∈ [-1,1]）
    vec2 noteUV = clamp(hitD.xy * 0.5 + 0.5, 0.0, 1.0);

    // Depth
    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }

    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = noteUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}
// -----------------------------------------------------------------------------
// 8th rest / quarter rest ray marching
// -----------------------------------------------------------------------------

/** 2D 線段距離（休止符用）。 */
float NoteSegment2D(vec2 q, vec2 a, vec2 b, float r) {
    vec2 pa = q - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1.0e-8), 0.0, 1.0);
    return length(pa - ba * h) - r;
}

/** 2D 圓距離。 */
float NoteCircle2D(vec2 q, vec2 c, float r) {
    return length(q - c) - r;
}

/** 用 4 段折線近似一條三次貝茲筆畫，寬度沿筆畫從 w0 漸變到 w1（端點細 → 尖頭）。 */
float NoteBezierStroke(vec2 q, vec3 p0, vec3 p1, vec3 p2, vec3 p3, float w0, float w1) {
    float d = 1.0e9;
    vec3 prev = p0;
    for (int i = 1; i <= 4; i++) {
        float t = float(i) / 4.0;
        vec3 cur = NoteCubicBezier(p0, p1, p2, p3, t);
        float w = mix(w0, w1, (float(i) - 0.5) / 4.0);
        d = min(d, NoteSegment2D(q, prev.xy, cur.xy, w));
        prev = cur;
    }
    return d;
}
/** 3D 圓管筆畫：沿三次貝茲曲線串接膠囊（截面是正圓 → 最圓潤）。 */
float NoteBezierTube(vec3 p, vec3 p0, vec3 p1, vec3 p2, vec3 p3, float w0, float w1) {
    float d = 1.0e9;
    vec3 prev = p0;
    for (int i = 1; i <= 4; i++) {
        float t = float(i) / 4.0;
        vec3 cur = NoteCubicBezier(p0, p1, p2, p3, t);
        float w = mix(w0, w1, (float(i) - 0.5) / 4.0);
        d = min(d, NoteSdfCapsule(p, prev, cur, w));
        prev = cur;
    }
    return d;
}
/**
 * 8 分休止符（𝄾）：左上圓點 + 往右下的斜線，最後擠出成薄片。
 */
float SdEighthRest(vec3 p) {
    float d2 = NoteSmoothMin(
        NoteCircle2D(p.xy, vec2(-0.50, 0.55), 0.20),
        NoteSegment2D(p.xy, vec2(-0.36, 0.40), vec2(0.45, -0.85), 0.10),
        0.10);
    return max(d2, abs(p.z) - 0.09) - 0.02;
}

/** Catmull-Rom 插值（給定 4 個控制點與 u ∈ [0,1]）。 */
vec2 NoteCatmullRom(vec2 p0, vec2 p1, vec2 p2, vec2 p3, float u) {
    float u2 = u * u;
    float u3 = u2 * u;
    return 0.5 * ((2.0 * p1)
                + (-p0 + p2) * u
                + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * u2
                + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * u3);
}

/** 4 分休止符中心線的第 k 個控制點（k 會被 clamp 到 0..7）。 */
vec2 RestStarControlPoint(int k) {
    if (k <= 0) { return vec2(-0.05,  1.05); }
    if (k == 1) { return vec2( 0.26,  0.62); }
    if (k == 2) { return vec2(-0.24,  0.16); }
    if (k == 3) { return vec2( 0.24, -0.28); }
    if (k == 4) { return vec2(-0.06, -0.55); }
    if (k == 5) { return vec2(-0.34, -0.80); }
    if (k == 6) { return vec2( 0.05, -1.00); }
    return vec2(0.30, -0.80);
}

/** 中心線 c(t)：t = 0 頂端、t = 1 底端（連續的 Catmull-Rom 曲線）。 */
vec2 RestCenter(float t) {
    float s = clamp(t, 0.0, 1.0) * 7.0;
    int i = int(floor(s));
    if (i > 6) { i = 6; }
    float u = s - float(i);
    return NoteCatmullRom(RestStarControlPoint(i - 1), RestStarControlPoint(i),
                          RestStarControlPoint(i + 1), RestStarControlPoint(i + 2), u);
}

/** 半徑剖面 r(t) = sqrt(1 - (2t - 1)^2) / 2 * maxRadius（頂端與底端為 0）。 */
float RestRadius(float t, float maxRadius) {
    float x = 2.0 * clamp(t, 0.0, 1.0) - 1.0;
    return sqrt(max(1.0 - x * x, 0.0)) * 0.5 * maxRadius;
}

/** 某個 t 的球到 p 的距離（球心 = c(t)、半徑 = r(t)）。 */
float RestBallDistance(vec3 p, float t, float maxRadius) {
    vec2 c = RestCenter(t);
    return length(vec3(p.xy - c, p.z)) - RestRadius(t, maxRadius);
}

/**
 * 半徑剖面：r(t) = pow(sqrt(1 - (2t - 1)^2), power) * maxRadius。
 *
 * <p>t = 0（曲線頂端）→ r = 0；t = 0.5（中間）→ r = maxRadius；t = 1（底端）→ r = 0。</p>
 *
 * @param power 1 = 你原本的圓弧剖面；< 1 兩端更胖、> 1 兩端更尖
 */
float NoteRadiusProfile(float t, float maxRadius, float power) {
    float s = sin(t*PI)/2;
    return pow(s, max(power, 0.001)) * maxRadius;
}

/**
 * 4 分休止符（𝄽）：上鉤 → 右下斜 → 回左 → 右下尖，擠出成薄片。
 */
float SdQuarterRest(vec3 p) {
    // 你給的公式：中間最粗 = RMAX/2，頂端/底端 = 0
    const float RMAX = 0.30;

    // 先粗搜 8 個 t 找到最近的區間
    float bestT = 0.0;
    float bestD = 1.0e9;
    for (int i = 0; i <= 8; i++) {
        float t = float(i) / 8.0;
        float d = RestBallDistance(p, t, RMAX);
        if (d < bestD) {
            bestD = d;
            bestT = t;
        }
    }

    // 再在 bestT 附近用三分搜尋細修 → 連續的最近點，不會有一節一節的感覺
    float lo = max(bestT - 0.125, 0.0);
    float hi = min(bestT + 0.125, 1.0);
    for (int i = 0; i < 6; i++) {
        float m1 = mix(lo, hi, 1.0 / 3.0);
        float m2 = mix(lo, hi, 2.0 / 3.0);
        if (RestBallDistance(p, m1, RMAX) < RestBallDistance(p, m2, RMAX)) {
            hi = m2;
        } else {
            lo = m1;
        }
    }

    return RestBallDistance(p, 0.5 * (lo + hi), RMAX);
}

/** 休止符 SDF 選擇：kind = 1 → 8 分休止符、kind = 2 → 4 分休止符。 */
float SdRestShape(vec3 p, int kind) {
    if (kind == 1) {
        return SdEighthRest(p);
    }
    return SdQuarterRest(p);
}

/** 休止符 SDF 梯度 → local 法線。 */
vec3 SdRestShapeNormal(vec3 p, int kind) {
    const vec2 e = vec2(0.0015, -0.0015);
    return normalize(
        e.xyy * SdRestShape(p + e.xyy, kind) +
        e.yyx * SdRestShape(p + e.yyx, kind) +
        e.yxy * SdRestShape(p + e.yxy, kind) +
        e.xxx * SdRestShape(p + e.xxx, kind));
}

/**
 * 休止符的 ray casting（sphere tracing），設計空間與八分音符一致。
 *
 * @param kind 1 = 8 分休止符、2 = 4 分休止符
 */
UvDepthNormal RayCastingRest(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                             vec3 centerPos, vec3 rotation, vec3 _size,
                             int kind, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = normalize(transpose(R) * normalize(vRayDirection));

    vec3 size = max(abs(vec3(_size.x*2.0f,_size.y,_size.z)), vec3(1.0e-4));

    vec3 roD = roLocal / size;
    vec3 rdD = normalize(rdLocal / size);

    const float BOUND = 1.3;
    float b = dot(roD, rdD);
    float cc = dot(roD, roD) - BOUND * BOUND;
    float hh = b * b - cc;

    float tHit = 0.0;
    bool hit = false;

    if (hh >= 0.0) {
        hh = sqrt(hh);
        float tStart = max(-b - hh, 0.0);
        float tEnd = -b + hh;
        float t = tStart;

        for (int i = 0; i < 96; i++) {
            float d = SdRestShape(roD + rdD * t, kind);
            if (d < 0.002) {
                tHit = t;
                hit = true;
                break;
            }
            t += max(d * 0.85, 0.002);
            if (t > tEnd) {
                break;
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }
    if (!hit) {
        tHit = 0.0;
    }

    vec3 hitD = roD + rdD * tHit;
    vec3 hitLocal = hitD * size;

    vec3 normalLocal = normalize(SdRestShapeNormal(hitD, kind) / size);
    if (dot(normalLocal, rdLocal) > 0.0) {
        normalLocal = -normalLocal;
    }

    vec3 normalVS = normalize(R * normalLocal);
    vec3 hitVS = centerVS + R * hitLocal;

    vec2 restUV = clamp(hitD.xy * 0.5 + 0.5, 0.0, 1.0);

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }

    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = restUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

/** 8 分休止符 ray casting。 */
UvDepthNormal RayCastingEighthRest(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                   vec3 centerPos, vec3 rotation, vec3 _size,
                                   bool shouldDiscard) {
    return RayCastingRest(ModelViewMat, ProjectionMat, vRayDirection, centerPos, rotation,
                          _size, 1, shouldDiscard);
}

/** 4 分休止符 ray casting。 */
UvDepthNormal RayCastingQuarterRest(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                    vec3 centerPos, vec3 rotation, vec3 _size,
                                    bool shouldDiscard) {
    return RayCastingRest(ModelViewMat, ProjectionMat, vRayDirection, centerPos, rotation,
                          _size, 2, shouldDiscard);
}
// -----------------------------------------------------------------------------
// Cylinder ray casting (analytic, local Y axis)
//   _size.x = radius, _size.y = half height, _size.z unused
//   caps are included; uv: side = (angle, height), cap = planar
// -----------------------------------------------------------------------------
UvDepthNormal RayCastingCylinder(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                 vec3 centerPos, vec3 rotation, vec3 _size, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 ro = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rd = normalize(transpose(R) * normalize(vRayDirection));

    float radius = max(abs(_size.x), 1.0e-4);
    float halfH = max(abs(_size.y), 1.0e-4);
    float r2 = radius * radius;

    float bestT = 1.0e30;
    bool hit = false;
    vec3 normalLocal = vec3(0.0, 1.0, 0.0);

    // side wall: x^2 + z^2 = r^2, clipped to |y| <= halfH
    float a = rd.x * rd.x + rd.z * rd.z;
    float b = ro.x * rd.x + ro.z * rd.z;
    float c = ro.x * ro.x + ro.z * ro.z - r2;
    float disc = b * b - a * c;
    if (a > 1.0e-8 && disc >= 0.0) {
        float sd = sqrt(disc);
        float invA = 1.0 / a;
        float t0 = (-b - sd) * invA;
        float t1 = (-b + sd) * invA;
        for (int i = 0; i < 2; i++) {
            float t = (i == 0) ? t0 : t1;
            if (t < 0.0 || t >= bestT) {
                continue;
            }
            float y = ro.y + rd.y * t;
            if (y < -halfH || y > halfH) {
                continue;
            }
            bestT = t;
            normalLocal = normalize(vec3(ro.x + rd.x * t, 0.0, ro.z + rd.z * t));
            hit = true;
        }
    }

    // caps at y = +/- halfH
    if (abs(rd.y) > 1.0e-8) {
        float invY = 1.0 / rd.y;

        float tB = (-halfH - ro.y) * invY;
        if (tB >= 0.0 && tB < bestT) {
            float x = ro.x + rd.x * tB;
            float z = ro.z + rd.z * tB;
            if (x * x + z * z <= r2) {
                bestT = tB;
                normalLocal = vec3(0.0, -1.0, 0.0);
                hit = true;
            }
        }

        float tT = (halfH - ro.y) * invY;
        if (tT >= 0.0 && tT < bestT) {
            float x = ro.x + rd.x * tT;
            float z = ro.z + rd.z * tT;
            if (x * x + z * z <= r2) {
                bestT = tT;
                normalLocal = vec3(0.0, 1.0, 0.0);
                hit = true;
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }

    float tHit = hit ? bestT : 0.0;
    vec3 hitLocal = ro + rd * tHit;
    vec3 hitVS = centerVS + R * hitLocal;
    vec3 normalVS = normalize(R * normalLocal);

    vec2 uv;
    if (abs(normalLocal.y) > 0.5) {
        uv = clamp(vec2(hitLocal.x / (2.0 * radius) + 0.5,
                        hitLocal.z / (2.0 * radius) + 0.5), 0.0, 1.0);
    } else {
        uv = vec2(atan(hitLocal.z, hitLocal.x) * (0.5 / PI) + 0.5,
                  clamp((hitLocal.y + halfH) / (2.0 * halfH), 0.0, 1.0));
    }

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);
    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }
    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = uv;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

// -----------------------------------------------------------------------------
// Cone ray casting (analytic, local Y axis)
//   base at y = -halfH (radius = _size.x), apex at y = +halfH
//   _size.x = base radius, _size.y = half height, _size.z unused
// -----------------------------------------------------------------------------
UvDepthNormal RayCastingCone(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                             vec3 centerPos, vec3 rotation, vec3 _size, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 ro = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rd = normalize(transpose(R) * normalize(vRayDirection));

    float baseR = max(abs(_size.x), 1.0e-4);
    float halfH = max(abs(_size.y), 1.0e-4);
    float k = baseR / (2.0 * halfH);
    float k2 = k * k;
    float baseR2 = baseR * baseR;

    float bestT = 1.0e30;
    bool hit = false;
    vec3 normalLocal = vec3(0.0, 1.0, 0.0);

    // side: x^2 + z^2 = k^2 * (halfH - y)^2
    float dy0 = halfH - ro.y;
    float ddy = -rd.y;
    float a = rd.x * rd.x + rd.z * rd.z - k2 * ddy * ddy;
    float b = 2.0 * (ro.x * rd.x + ro.z * rd.z) - 2.0 * k2 * dy0 * ddy;
    float c = ro.x * ro.x + ro.z * ro.z - k2 * dy0 * dy0;

    if (abs(a) > 1.0e-8) {
        float disc = b * b - 4.0 * a * c;
        if (disc >= 0.0) {
            float sd = sqrt(disc);
            float inv2A = 1.0 / (2.0 * a);
            for (int i = 0; i < 2; i++) {
                float t = (-b + (i == 0 ? -sd : sd)) * inv2A;
                if (t < 0.0 || t >= bestT) {
                    continue;
                }
                float y = ro.y + rd.y * t;
                if (y < -halfH || y > halfH) {
                    continue;
                }
                vec3 p = ro + rd * t;
                vec3 n = vec3(p.x, k2 * (halfH - p.y), p.z);
                bestT = t;
                normalLocal = length(n) > 1.0e-6 ? normalize(n) : vec3(0.0, 1.0, 0.0);
                hit = true;
            }
        }
    } else if (abs(b) > 1.0e-8) {
        float t = -c / b;
        if (t >= 0.0 && t < bestT) {
            float y = ro.y + rd.y * t;
            if (y >= -halfH && y <= halfH) {
                vec3 p = ro + rd * t;
                vec3 n = vec3(p.x, k2 * (halfH - p.y), p.z);
                bestT = t;
                normalLocal = length(n) > 1.0e-6 ? normalize(n) : vec3(0.0, 1.0, 0.0);
                hit = true;
            }
        }
    }

    // base cap at y = -halfH
    if (abs(rd.y) > 1.0e-8) {
        float tB = (-halfH - ro.y) / rd.y;
        if (tB >= 0.0 && tB < bestT) {
            float x = ro.x + rd.x * tB;
            float z = ro.z + rd.z * tB;
            if (x * x + z * z <= baseR2) {
                bestT = tB;
                normalLocal = vec3(0.0, -1.0, 0.0);
                hit = true;
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }

    float tHit = hit ? bestT : 0.0;
    vec3 hitLocal = ro + rd * tHit;
    vec3 hitVS = centerVS + R * hitLocal;
    vec3 normalVS = normalize(R * normalLocal);

    vec2 uv;
    if (abs(normalLocal.y) > 0.5) {
        uv = clamp(vec2(hitLocal.x / (2.0 * baseR) + 0.5,
                        hitLocal.z / (2.0 * baseR) + 0.5), 0.0, 1.0);
    } else {
        float ang = atan(hitLocal.z, hitLocal.x) * (0.5 / PI) + 0.5;
        float v = clamp((halfH - hitLocal.y) / (2.0 * halfH), 0.0, 1.0);   // 0 = apex, 1 = base
        uv = vec2(ang, v);
    }

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);
    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }
    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = uv;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

// -----------------------------------------------------------------------------
// Partial ellipsoid ray casting (analytic, clipped by two local-space planes)
//   _radius = the ellipsoid radii (same as RayCastingElliposid)
//   startU / cutU = unit-space Y band bounds (unitY = localY / radius.y)
//                   keeps the part with startU <= unitY <= cutU
//   invert = true  -> take the far intersection (back face) and flip the normal
//   both flat cut faces are included (upper = +Y, lower = -Y)
// -----------------------------------------------------------------------------

UvDepthNormal RayCastingPartialEllipsoid( mat4 ProjectionMat, vec3 vRayDirection,
                                         mat3 R, vec3 centerVS, vec3 _radius,
                                         float startU, float cutU, bool invert, bool shouldDiscard) {
    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = transpose(R) * normalize(vRayDirection);

    vec3 radius = max(abs(_radius), vec3(1.0e-4));

    // ellipsoid -> unit sphere
    vec3 ro = roLocal / radius;
    vec3 rd = rdLocal / radius;

    float a = dot(rd, rd);
    float b = dot(ro, rd);
    float c = dot(ro, ro) - 1.0;
    float disc = b * b - a * c;

    bool hit = false;
    float tHit = 0.0;

    if (startU < cutU && disc >= 0.0) {
        float sd = sqrt(disc);
        float invA = 1.0 / a;
        float ts0 = (-b - sd) * invA;
        float ts1 = (-b + sd) * invA;

        float tLo = ts0;
        float tHi = ts1;

        if (abs(rd.z) < 1.0e-8) {
            // ray is parallel to the cutting planes
            if (ro.z < startU || ro.z > cutU) {
                tLo = 1.0;
                tHi = 0.0;
            }
        } else {
            // the set of t with startU <= y(t) <= cutU is the interval between the two plane hits
            float tStart = (startU - ro.z) / rd.z;
            float tCut = (cutU - ro.z) / rd.z;
            tLo = max(tLo, min(tStart, tCut));
            tHi = min(tHi, max(tStart, tCut));
        }

        if (tHi >= tLo) {
            hit = true;
            tHit = invert ? tHi : ((tLo >= 0.0) ? tLo : tHi);
        }
    }

    if (shouldDiscard && (!hit || tHit < 0.0)) {
        discard;
    }

    vec3 hitUnit = ro + rd * tHit;
    bool onCut = abs(hitUnit.y - cutU) < 1.0e-4;
    bool onStart = abs(hitUnit.y - startU) < 1.0e-4;

    vec3 normalLocal;
    if (onCut) {
        // upper cut face points +Y
        normalLocal = vec3(0.0, 1.0, 0.0);
    } else if (onStart) {
        // lower cut face points -Y
        normalLocal = vec3(0.0, -1.0, 0.0);
    } else {
        vec3 n = hitUnit / radius;
        normalLocal = length(n) > 1.0e-6 ? normalize(n) : vec3(0.0, 0.0, 1.0);
    }

    if (invert) {
        normalLocal = -normalLocal;
    }

    vec3 hitLocal = hitUnit * radius;
    vec3 hitVS = centerVS + R * hitLocal;
    vec3 normalVS = normalize(R * normalLocal);

    vec2 uv;
    if (onCut || onStart) {
        float planeU = onCut ? cutU : startU;
        float rxz = sqrt(max(1.0 - planeU * planeU, 1.0e-8));
        uv = clamp(vec2(hitUnit.x / (2.0 * rxz) + 0.5,
                        hitUnit.z / (2.0 * rxz) + 0.5), 0.0, 1.0);
    } else {
        vec3 unitDir = normalize(hitUnit);
        uv = vec2(atan(unitDir.y, unitDir.x) * (0.5 / PI) + 0.5,
                  clamp(acos(clamp(unitDir.z, -1.0, 1.0)) / PI, 0.0, 1.0));
    }

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);
    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }
    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = uv;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}

UvDepthNormal RayCastingPartialEllipsoid(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                        vec3 centerPos, vec3 rotation, vec3 _radius,
                                        float startU, float cutU, bool invert, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;
    return RayCastingPartialEllipsoid(ProjectionMat, vRayDirection, R, centerVS, _radius, startU, cutU, invert, shouldDiscard);
}

// -----------------------------------------------------------------------------
// Partial ellipsoid #2
//   沿「local Z」截取 startU..cutU（unit Z = localZ / radius.z），再把截取段在 Z 軸上
//   拉伸到跟 _radius.z 一樣高：截取段會被映射到整顆橢球的 Z 範圍（-1..1）。
//   startU / cutU = unit-space Z band bounds
//   invert = true -> 取遠端交點（背面）並翻轉法線
// -----------------------------------------------------------------------------
UvDepthNormal RayCastingPartialEllipsoid2(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
                                          vec3 centerPos, vec3 rotation, vec3 _radius,
                                          float startU, float cutU, bool invert, bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = transpose(R) * normalize(vRayDirection);

    vec3 radius = max(abs(_radius), vec3(1.0e-4));

    // 截取段（unit Z）與拉伸量：把 [startU, cutU] 映射到 [-1, 1]
    float span = max(cutU - startU, 1.0e-4);
    float midZ = (startU + cutU) * 0.5;
    float stretch = 2.0 / span;

    // ellipsoid -> unit sphere
    vec3 ro = roLocal / radius;
    vec3 rd = rdLocal / radius;

    // 換到「拉伸前」的座標：z_pre = z / stretch + midZ（x, y 不變）。
    // 這樣在拉伸前空間求交、只取 z_pre ∈ [startU, cutU]，再把 z 拉回 [-1, 1]，
    // 就等於「截取那一段、並把它的 Z 高拉成 radius.z」。
    ro.z = ro.z / stretch + midZ;
    rd.z = rd.z / stretch;

    float a = dot(rd, rd);
    float b = dot(ro, rd);
    float c = dot(ro, ro) - 1.0;
    float disc = b * b - a * c;

    bool hit = false;
    float tHit = 0.0;

    if (startU < cutU && disc >= 0.0) {
        float sd = sqrt(disc);
        float invA = 1.0 / a;
        float ts0 = (-b - sd) * invA;
        float ts1 = (-b + sd) * invA;

        float tLo = ts0;
        float tHi = ts1;

        if (abs(rd.z) < 1.0e-8) {
            // 射線平行切面
            if (ro.z < startU || ro.z > cutU) {
                tLo = 1.0;
                tHi = 0.0;
            }
        } else {
            // startU <= z_pre(t) <= cutU 的 t 區間
            float tStart = (startU - ro.z) / rd.z;
            float tCut = (cutU - ro.z) / rd.z;
            tLo = max(tLo, min(tStart, tCut));
            tHi = min(tHi, max(tStart, tCut));
        }

        if (tHi >= tLo) {
            hit = true;
            tHit = invert ? tHi : ((tLo >= 0.0) ? tLo : tHi);
        }
    }

    if (shouldDiscard && (!hit || tHit < 0.0)) {
        discard;
    }

    // 拉伸前的命中點（單位球 / 切面）
    vec3 pre = ro + rd * tHit;
    bool onCut = abs(pre.z - cutU) < 1.0e-4;
    bool onStart = abs(pre.z - startU) < 1.0e-4;

    // 拉伸後（單位空間）：Z 由 [startU, cutU] 變成 [-1, 1]
    vec3 hitUnit = vec3(pre.x, pre.y, (pre.z - midZ) * stretch);

    vec3 normalLocal;
    if (onCut) {
        normalLocal = vec3(0.0, 0.0, 1.0);
    } else if (onStart) {
        normalLocal = vec3(0.0, 0.0, -1.0);
    } else {
        normalLocal = length(pre) > 1.0e-6 ? normalize(pre) : vec3(0.0, 0.0, 1.0);
    }

    // 法線跟著拉伸反向縮放：F = diag(1, 1, stretch) -> F^-T = diag(1, 1, 1/stretch)
    normalLocal = normalize(vec3(normalLocal.x, normalLocal.y, normalLocal.z / stretch));

    if (invert) {
        normalLocal = -normalLocal;
    }

    vec3 hitLocal = hitUnit * radius;
    vec3 hitVS = centerVS + R * hitLocal;
    vec3 normalVS = normalize(R * normalLocal);

    vec2 uv;
    if (onCut || onStart) {
        // 平切面：用 x/y 平面座標
        float planeU = onCut ? cutU : startU;
        float rxy = sqrt(max(1.0 - planeU * planeU, 1.0e-8));
        uv = clamp(vec2(pre.x / (2.0 * rxy) + 0.5,
                        pre.y / (2.0 * rxy) + 0.5), 0.0, 1.0);
    } else {
        // 球面：以 Z 為極軸的經緯度
        vec3 unitDir = normalize(pre);
        uv = vec2(atan(unitDir.y, unitDir.x) * (0.5 / PI) + 0.5,
                  clamp(acos(clamp(unitDir.z, -1.0, 1.0)) / PI, 0.0, 1.0));
    }

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);
    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }
    float depth = clipPos.z / clipPos.w;

    UvDepthNormal result;
    result.uv = uv;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    return result;
}
// ---------------------------------------------------------------------------------------------------------
#define TORUS_EPSILON 1.0e-5

// ------------------------------------------------------------
// Quartic Polynomial
// p(t) = at^4 + bt^3 + ct^2 + dt + e
// ------------------------------------------------------------

float quartic(vec4 c, float e, float t) {
    return ((((c.x * t + c.y) * t + c.z) * t + c.w) * t + e);
}

// ------------------------------------------------------------
// Cubic Polynomial
// p'(t) = 4at^3 + 3bt^2 + 2ct + d
// ------------------------------------------------------------

float cubicDerivative(vec4 c, float t) {
    return ((4.0 * c.x * t + 3.0 * c.y) * t
    + 2.0 * c.z) * t + c.w;
}

// ------------------------------------------------------------
// Find Root In Interval
// Bisection
// ------------------------------------------------------------

float bisectQuartic(
vec4 c,
float e,
float lo,
float hi
) {
    float flo = quartic(c, e, lo);

    for (int i = 0; i < 24; i++) {
        float mid = 0.5 * (lo + hi);
        float fm = quartic(c, e, mid);

        if ((flo < 0.0) == (fm < 0.0)) {
            lo = mid;
            flo = fm;
        } else {
            hi = mid;
        }
    }

    return 0.5 * (lo + hi);
}

// ------------------------------------------------------------
// Solve Quartic
//
// roots are sorted by ascending t.
// Returns number of roots.
// ------------------------------------------------------------

int solveQuartic(vec4 c, float e, float tMin, float tMax, out vec4 roots) {
    roots = vec4(1.0e30);

    // Derivative cubic critical points.
    // Find derivative roots through interval subdivision.

    float points[5];

    points[0] = tMin;
    points[4] = tMax;

    // Conservative critical point search.
    // A cubic has at most three real roots.
    float derivativeScale = max(
    max(abs(c.x), abs(c.y)),
    max(abs(c.z), abs(c.w))
    );

    if (derivativeScale < 1.0e-20) {
        return 0;
    }

    // Find derivative roots using a bounded scan.
    // This scan is only for the cubic derivative,
    // not for ray marching the geometry.

    float prevT = tMin;
    float prevF = cubicDerivative(c, prevT);

    int criticalCount = 0;

    for (int i = 1; i <= 64; i++) {
        float t = mix(tMin, tMax, float(i) / 64.0);
        float f = cubicDerivative(c, t);

        if ((prevF < 0.0 && f > 0.0) ||
        (prevF > 0.0 && f < 0.0)) {

            float root = prevT;

            float lo = prevT;
            float hi = t;
            float flo = prevF;

            for (int j = 0; j < 16; j++) {
                float mid = 0.5 * (lo + hi);
                float fm = cubicDerivative(c, mid);

                if ((flo < 0.0) == (fm < 0.0)) {
                    lo = mid;
                    flo = fm;
                } else {
                    hi = mid;
                }
            }

            root = 0.5 * (lo + hi);

            if (criticalCount < 3) {
                points[criticalCount + 1] = root;
                criticalCount++;
            }
        }

        prevT = t;
        prevF = f;
    }

    points[criticalCount + 1] = tMax;

    int count = 0;

    for (int i = 0; i < 4; i++) {
        if (i > criticalCount) break;

        float lo = points[i];
        float hi = points[i + 1];

        float flo = quartic(c, e, lo);
        float fhi = quartic(c, e, hi);

        if (abs(flo) < TORUS_EPSILON) {
            if (count < 4) {
                roots[count++] = lo;
            }
        }

        if ((flo < 0.0 && fhi > 0.0) ||
        (flo > 0.0 && fhi < 0.0)) {

            float root = bisectQuartic(c, e, lo, hi);

            if (count < 4) {
                roots[count++] = root;
            }
        }
    }

    if (count < 4 &&
    abs(quartic(c, e, tMax)) < TORUS_EPSILON) {
        roots[count++] = tMax;
    }

    return count;
}

// ------------------------------------------------------------
// Torus Normal
//
// Torus axis: Y
// ------------------------------------------------------------

vec3 torusNormal(vec3 p, float R, float r) {
    float s = dot(p, p) + R * R - r * r;

    vec3 n = vec3(
        p.x * (s - 2.0 * R * R),
        p.y * s,
        p.z * (s - 2.0 * R * R)
    );

    return normalize(n);
}

// ------------------------------------------------------------
// Ray Casting Torus
// ------------------------------------------------------------

UvDepthNormal RayCastingTorus(
    mat4 ProjectionMat, vec3 vRayDirection,
    mat3 R, vec3 centerVS, vec3 ModelScale,
    float MajorRadius, float MinorRadius,
    bool invert, bool shouldDiscard) {

    // --------------------------------------------------------
    // Camera Ray (View Space)
    // --------------------------------------------------------

    vec3 roVS = vec3(0.0);
    vec3 rdVS = normalize(vRayDirection);

    // --------------------------------------------------------
    // View -> Torus Local
    // --------------------------------------------------------

    vec3 roLocal = transpose(R) * (roVS - centerVS);
    vec3 rdLocal = transpose(R) * rdVS;

    // --------------------------------------------------------
    // Torus Model Scale
    // --------------------------------------------------------

    vec3 scale = max(abs(ModelScale), vec3(1.0e-4));

    vec3 ro = roLocal / scale;
    vec3 rd = rdLocal / scale;

    // --------------------------------------------------------
    // Torus Parameters
    // --------------------------------------------------------

    float Rmajor = max(abs(MajorRadius), 1.0e-4);
    float rminor = max(abs(MinorRadius), 1.0e-4);

    // --------------------------------------------------------
    // Bounding Sphere
    // --------------------------------------------------------

    float boundRadius = Rmajor + rminor;

    float ba = dot(rd, rd);
    float bb = dot(ro, rd);
    float bc = dot(ro, ro) - boundRadius * boundRadius;

    float bh = bb * bb - ba * bc;

    if (bh < 0.0) {
        if (shouldDiscard) discard;
        return notHitResult();
    }

    float sqrtBH = sqrt(bh);

    float tMin = max(0.0, (-bb - sqrtBH) / ba);
    float tMax = (-bb + sqrtBH) / ba;

    if (tMax < 0.0) {
        if (shouldDiscard) discard;
        return notHitResult();
    }

    // --------------------------------------------------------
    // Quartic Coefficients
    // --------------------------------------------------------

    float a = dot(rd, rd);
    float b = 2.0 * dot(ro, rd);

    float k = dot(ro, ro)
    + Rmajor * Rmajor
    - rminor * rminor;

    float c = dot(ro, ro);
    float d = 0.0;

    float A = a * a;

    float B = 2.0 * a * b;

    float C = b * b + 2.0 * a * k
    - 4.0 * Rmajor * Rmajor
    * (rd.x * rd.x + rd.z * rd.z);

    float D = 2.0 * b * k
    - 8.0 * Rmajor * Rmajor
    * (ro.x * rd.x + ro.z * rd.z);

    float E = k * k
    - 4.0 * Rmajor * Rmajor
    * (ro.x * ro.x + ro.z * ro.z);

    // --------------------------------------------------------
    // Solve Quartic
    // --------------------------------------------------------

    vec4 roots;

    int rootCount = solveQuartic(
    vec4(A, B, C, D),
    E,
    tMin,
    tMax,
    roots
    );

    if (rootCount == 0) {
        if (shouldDiscard) discard;
        return notHitResult();
    }

    // --------------------------------------------------------
    // Select Intersection
    // --------------------------------------------------------

    float t = -1.0;

    if (invert) {
        for (int i = 3; i >= 0; i--) {
            if (i < rootCount && roots[i] >= 0.0) {
                t = roots[i];
                break;
            }
        }
    } else {
        for (int i = 0; i < 4; i++) {
            if (i < rootCount && roots[i] >= 0.0) {
                t = roots[i];
                break;
            }
        }
    }

    if (t < 0.0) {
        if (shouldDiscard) discard;
        return notHitResult();
    }

    // --------------------------------------------------------
    // Local Hit Position
    // --------------------------------------------------------

    vec3 hitLocal = roLocal + rdLocal * t;

    vec3 hitScaled = hitLocal / scale;

    // --------------------------------------------------------
    // Local Normal
    // --------------------------------------------------------

    vec3 normalScaled = torusNormal(
    hitScaled,
    Rmajor,
    rminor
    );

    // Inverse transpose for non-uniform scale.
    vec3 normalLocal = normalize(
    normalScaled / scale
    );

    if (invert) {
        normalLocal = -normalLocal;
    }

    // --------------------------------------------------------
    // Local -> View Normal
    // --------------------------------------------------------

    vec3 normalVS = normalize(R * normalLocal);

    // --------------------------------------------------------
    // Local -> View Hit Position
    // --------------------------------------------------------

    vec3 hitVS = centerVS + R * hitLocal;

    // --------------------------------------------------------
    // Torus UV
    //
    // U: Around the main ring.
    // V: Around the tube cross-section.
    // --------------------------------------------------------

    float theta = atan(hitScaled.z, hitScaled.x);

    float radial = length(hitScaled.xz) - Rmajor;

    float phi = atan(hitScaled.y, radial);

    vec2 torusUV = vec2(
    theta / (2.0 * PI) + 0.5,
    phi / (2.0 * PI) + 0.5
    );

    // --------------------------------------------------------
    // Depth
    // --------------------------------------------------------

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);

    if (clipPos.w <= 0.0) {
        if (shouldDiscard) discard;
        return notHitResult();
    }

    float depth = clipPos.z / clipPos.w;

    // --------------------------------------------------------
    // Result
    // --------------------------------------------------------

    UvDepthNormal result;

    result.hit = true;
    result.uv = torusUV;
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;

    return result;
}

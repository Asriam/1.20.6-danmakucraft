// -----------------------------------------------------------------------------
// Volumetric flame ray marching（多輸出 Color）
// -----------------------------------------------------------------------------
#moj_import <thdanmakucraft:rotation_matrix.glsl>
struct UvDepthNormalColor{
    vec2 uv;
    float depth;
    vec3 normal;
    vec3 normalLocal;
    vec4 color;   // rgb = 發光顏色、a = 不透明度
};


/** 3D value noise 用的 hash。 */
float FlameHash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

/** 3D value noise（三線性插值）。 */
float FlameNoise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);

    float n000 = FlameHash(i + vec3(0.0, 0.0, 0.0));
    float n100 = FlameHash(i + vec3(1.0, 0.0, 0.0));
    float n010 = FlameHash(i + vec3(0.0, 1.0, 0.0));
    float n110 = FlameHash(i + vec3(1.0, 1.0, 0.0));
    float n001 = FlameHash(i + vec3(0.0, 0.0, 1.0));
    float n101 = FlameHash(i + vec3(1.0, 0.0, 1.0));
    float n011 = FlameHash(i + vec3(0.0, 1.0, 1.0));
    float n111 = FlameHash(i + vec3(1.0, 1.0, 1.0));

    return mix(
    mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
    mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y),
    f.z);
}

/**
 * 火焰密度場（local 空間：y ∈ [-1, 1]，底部在 -1、尖端在 +1）。
 *
 * <p>越往上越窄的水滴形 + 兩層 value noise 擾動 + 時間往上捲動。</p>
 */
float FlameDensity(vec3 p, float time) {
    // 搖擺（越靠頂端擺幅越大）
    float sway = clamp((p.y + 1.0) * 0.5, 0.0, 1.0);
    p.x += sin(time * 2.1 + sway * 3.0) * 0.10 * sway;
    p.z += cos(time * 1.6 + sway * 2.4) * 0.07 * sway;

    float h = clamp((p.y + 1.0) * 0.5, 0.0, 1.0);

    // 水滴形：底部略縮、中間最寬、頂端收成尖
    float taper = pow(max(1.0 - h, 0.0), 0.75) * 0.85 + 0.08;
    taper *= 1.0 + 0.18 * smoothstep(0.0, 0.3, h);
    float radial = length(p.xz) / max(taper, 1.0e-3);

    float body = 1.0 - smoothstep(0.15, 1.0, radial);
    body *= 1.0 - smoothstep(0.55, 1.0, h);
    body *= smoothstep(-1.02, -0.94, p.y);

    // 亂流：垂直拉伸的兩層 noise，做出向上竄的細絲
    vec3 q = vec3(p.x * 3.2, p.y * 1.5, p.z * 3.2) + vec3(0.0, -time * 2.8, 0.0);
    float n1 = FlameNoise(q);
    float n2 = FlameNoise(q * 2.3 + vec3(n1) * 1.4);
    float turb = n1 * 0.62 + n2 * 0.38;

    body *= 0.25 + 1.15 * smoothstep(0.15, 0.9, turb);

    return clamp(body, 0.0, 1.0);
}

/** 火焰顏色：底部白黃 → 中段橘 → 頂端紅。 */
vec3 FlameEmission(float height) {
    vec3 core = vec3(1.0, 0.96, 0.80);
    vec3 mid = vec3(1.0, 0.45, 0.06);
    vec3 tip = vec3(0.85, 0.10, 0.02);

    if (height < 0.55) {
        return mix(core, mid, height / 0.55);
    }
    return mix(mid, tip, (height - 0.55) / 0.45);
}

/**
 * 體積火焰 ray marching，回傳 UV / 深度 / 法線 / **顏色**。
 *
 * <p>沿射線做 front-to-back 吸收：
 * acc += transmittance * emission * alpha；transmittance *= (1 - alpha)。
 * 因為是體積效果，depth 取「第一次遇到密度」的位置，用來做深度測試。</p>
 *
 * @param time 動畫時間（可以用頂點的 VEC4.x 傳進來）
 */
UvDepthNormalColor RayMarchVolumetricFlame(mat4 ModelViewMat, mat4 ProjectionMat, vec3 vRayDirection,
vec3 centerPos, vec3 rotation, vec3 _size,
float time, vec4 outerColor, vec4 innerColor,
bool shouldDiscard) {
    mat3 viewRot = mat3(ModelViewMat[0].xyz, ModelViewMat[1].xyz, ModelViewMat[2].xyz);
    mat3 R = viewRot * rotationMatrixFromEulerAngle(rotation);
    vec3 centerVS = (ModelViewMat * vec4(centerPos, 1.0)).xyz;

    vec3 roLocal = transpose(R) * (vec3(0.0) - centerVS);
    vec3 rdLocal = normalize(transpose(R) * normalize(vRayDirection));

    vec3 size = max(abs(_size), vec3(1.0e-4));
    vec3 roD = roLocal / size;
    vec3 rdD = normalize(rdLocal / size);

    const float BOUND = 1.6;
    float b = dot(roD, rdD);
    float cc = dot(roD, roD) - BOUND * BOUND;
    float hh = b * b - cc;

    vec3 acc = vec3(0.0);
    float trans = 1.0;
    float depthD = 0.0;
    bool hit = false;

    if (hh >= 0.0) {
        hh = sqrt(hh);
        float tStart = max(-b - hh, 0.0);
        float tEnd = -b + hh;

        const int STEPS = 12;
        float stepLen = (tEnd - tStart) / float(STEPS);

        for (int i = 0; i < STEPS; i++) {
            float t = tStart + stepLen * (float(i) + 0.5);
            vec3 posD = roD + rdD * t;
            float density = FlameDensity(posD, time);

            if (density > 0.01) {
                float h = clamp((posD.y + 1.0) * 0.5, 0.0, 1.0);
                float flicker = 0.85 + 0.15 * sin(time * 8.0 + h * 10.0);
                // 內圈（hot core）：密度高 + 偏下方 → CoreColor；其餘外圈 → BulletColor
                float hot = smoothstep(0.45, 0.95, density) * (1.0 - smoothstep(0.25, 0.75, h));
                vec3 emission = mix(outerColor.rgb, innerColor.rgb, hot);
                emission *= (0.45 + 1.15 * hot) * flicker;
                float a = 1.0 - exp(-density * 2.2 * stepLen);

                acc += trans * emission * a;
                trans *= 1.0 - a;

                if (!hit) {
                    hit = true;
                    depthD = t;
                }
                if (trans < 0.03) {
                    break;
                }
            }
        }
    }

    if (shouldDiscard && !hit) {
        discard;
    }

    vec3 hitD = roD + rdD * depthD;
    vec3 hitLocal = hitD * size;
    vec3 hitVS = centerVS + R * hitLocal;

    vec3 normalD;
    if (hit) {
        const vec2 e = vec2(0.004, -0.004);
        normalD = normalize(
        e.xyy * FlameDensity(hitD + e.xyy, time) +
        e.yyx * FlameDensity(hitD + e.yyx, time) +
        e.yxy * FlameDensity(hitD + e.yxy, time) +
        e.xxx * FlameDensity(hitD + e.xxx, time));
        if (dot(normalD, rdD) > 0.0) {
            normalD = -normalD;
        }
    } else {
        normalD = -rdD;
    }

    vec3 normalLocal = normalize(normalD / size);
    vec3 normalVS = normalize(R * normalLocal);

    vec4 clipPos = ProjectionMat * vec4(hitVS, 1.0);
    if (shouldDiscard && clipPos.w <= 0.0) {
        discard;
    }
    float depth = clipPos.z / clipPos.w;

    UvDepthNormalColor result;
    result.uv = clamp(hitD.xy * 0.5 + 0.5, 0.0, 1.0);
    result.depth = clamp(depth * 0.5 + 0.5, 0.0, 1.0);
    result.normal = normalVS;
    result.normalLocal = normalLocal;
    result.color = vec4(acc, clamp(1.0 - trans, 0.0, 1.0));
    return result;
}

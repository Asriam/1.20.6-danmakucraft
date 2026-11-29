#version 150

// 最終合成：原始畫面 + 外發光
// glow 有自己的 alpha，不會被 base 的 alpha 遮罩；輸出 alpha = base.a + glow.a
// 模糊半徑以「世界空間」為準：鏡頭拉遠時螢幕半徑自動縮小，看起來不會散開。
uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepth;
uniform sampler2D SceneDepth;
uniform mat4 ProjMat;

in vec2 texCoord;

out vec4 fragColor;

/** 發光 RGB 強度。 */
const float GLOW_STRENGTH = 0.8f;
/** 發光 alpha 增益。 */
const float GLOW_ALPHA_GAIN = 1.0f;
/** 世界空間的模糊半徑（方塊單位）。 */
const float WORLD_GLOW_RADIUS = 3.6f;
/** 螢幕空間半徑的上下限（pixel）。 */
const float GLOW_MIN_PX = 0.0;
const float GLOW_MAX_PX = 40.0;

float linearizeDepth(float rawDepth, float near, float far) {
    float ndc = rawDepth * 2.0 - 1.0;
    return 2.0 * near * far / (far + near - ndc * (far - near));
}

/** 估算這一帶的物件距離（取附近最近的值，避免背景深度把半徑拉爆）。 */
float nearbyDistance(vec2 uv, vec2 texel, float near, float far) {
    float raw = texture(DiffuseDepth, uv).r;

    raw = min(raw, texture(DiffuseDepth, uv + vec2( texel.x * 3.0, 0.0)).r);
    raw = min(raw, texture(DiffuseDepth, uv + vec2(-texel.x * 3.0, 0.0)).r);
    raw = min(raw, texture(DiffuseDepth, uv + vec2(0.0,  texel.y * 3.0)).r);
    raw = min(raw, texture(DiffuseDepth, uv + vec2(0.0, -texel.y * 3.0)).r);

    return linearizeDepth(raw, near, far);
}

const float PI = 3.1415926;
const float PI2 = 6.28318531;

vec4 glowSample(vec2 uv, vec2 texel, float radiusPx) {
    vec4 sum = vec4(0.0);
    float total = 0.0;

    for (int ring = 1; ring <= 8; ring++) {
        float radius = radiusPx * float(ring) / 3.0;
        float weight = 1.0 / float(ring);

        int num = 8;
        for (int i=0; i<num; i++){
            sum += texture(DiffuseSampler, uv + vec2(radius*cos(PI2/num*i), radius*sin(PI2/num*i)) * texel) * weight;
        }
        total += weight * num;
    }

    return sum / max(total, 1.0e-4);
}

void main() {
    /*float depth = texture(DiffuseDepth, texCoord).r;
    float sceneDepth = texture(SceneDepth, texCoord).r;
    if (depth > sceneDepth) discard;*/

    vec2 screen = vec2(textureSize(DiffuseSampler, 0));
    vec2 texel = 1.0 / max(screen, vec2(1.0));

    // 從投影矩陣取 near / far，換算成世界距離
    float near = ProjMat[3][2] / (ProjMat[2][2] - 1.0);
    float far  = ProjMat[3][2] / (ProjMat[2][2] + 1.0);

    float dist = max(nearbyDistance(texCoord, texel, near, far), 0.001);

    // 世界半徑 → 螢幕半徑（pixel）
    float focal = 0.5 * screen.y * ProjMat[1][1];
    float radiusPx = clamp(WORLD_GLOW_RADIUS * focal / dist, GLOW_MIN_PX, GLOW_MAX_PX);

    vec4 base = texture(DiffuseSampler, texCoord);
    vec4 glow = glowSample(texCoord, texel, radiusPx);

    // glow 不再被 base 的 alpha 吃掉，兩邊 alpha 相加
    float outAlpha = clamp(base.a + glow.a * GLOW_ALPHA_GAIN, 0.0, 1.0);

    fragColor = vec4(base.rgb + glow.rgb * GLOW_STRENGTH, outAlpha);
    //fragColor = glow;
    //fragColor = vec4(vec3(linearizeDepth(texture(DiffuseDepth, texCoord).r,near,far)),1.0f);
}

#version 150

// 最終合成：原始畫面 + 外發光（在 shader 內做環狀取樣，不需要額外 bloom target）
uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepth;
uniform sampler2D SceneDepth;

in vec2 texCoord;

out vec4 fragColor;

/** 發光 RGB 強度。 */
const float GLOW_STRENGTH = 0.8f;
/** 發光 alpha 增益。 */
const float GLOW_ALPHA_GAIN = 1.0;
/** 取樣半徑（texel）。 */
const float GLOW_RADIUS = 12.0;
const float PI = 3.1415926;
const float PI2 = 6.28318531;

vec4 glowSample(vec2 uv, float glowRadius) {
    vec2 texel = 1.0 / vec2(textureSize(DiffuseSampler, 0));

    vec4 sum = vec4(0.0);
    float total = 0.0;

    for (int ring = 1; ring <= 8; ring++) {
        float radius = glowRadius * float(ring);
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
    float depth = texture(DiffuseDepth, texCoord).r;
    //float depth2 = pow(depth,1000);

    float sceneDepth = texture(SceneDepth, texCoord).r;
    //if (depth > sceneDepth) discard;

    vec4 base = texture(DiffuseSampler, texCoord);
    vec4 glow = glowSample(texCoord,GLOW_RADIUS);

    // glow 有自己的 alpha，不會被 base 的 alpha 遮罩；兩邊 alpha 相加
    float outAlpha = clamp(base.a + glow.a * GLOW_ALPHA_GAIN, 0.0, 1.0);

    fragColor = vec4(base.rgb + glow.rgb * GLOW_STRENGTH, outAlpha);

    //fragColor = glow;
    //fragColor = vec4(vec3(depth2),base.a);
}

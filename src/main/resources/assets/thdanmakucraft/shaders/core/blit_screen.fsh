#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepth;
uniform sampler2D SceneSampler;
uniform sampler2D SceneDepth;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    // 深度貼圖取樣要用 .r（.a 在 depth texture 上通常是 1.0，會讓比較失效）
    float depth = texture(DiffuseDepth, texCoord).r;
    float sceneDepth = texture(SceneDepth, texCoord).r;
    if (depth > sceneDepth) discard;

    fragColor = texture(DiffuseSampler, texCoord);
}

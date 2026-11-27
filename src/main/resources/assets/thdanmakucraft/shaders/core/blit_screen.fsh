#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepth;
uniform sampler2D SceneSampler;
uniform sampler2D SceneDepth;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float depth = texture(DiffuseDepth, texCoord).a;
    float sceneDepth = texture(SceneDepth, texCoord).a;
    if (depth > sceneDepth) discard;
    fragColor = texture(DiffuseSampler, texCoord);
}

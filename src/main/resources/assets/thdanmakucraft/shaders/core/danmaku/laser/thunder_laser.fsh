#version 150

// ============================================================================
// LuaSTG「ZZS_S5_thunder_shader2.hlsl」的 GLSL 移植
//
// 貼圖對應：
//   Sampler0 = laser_tex      （光束本體）
//   Sampler1 = noise_tex      （擾動）
//   Sampler2 = noise2_tex     （擾動）
//   Sampler3 = colorRamp_tex  （色階表，用 alpha 當索引）
//
// 座標：texCoord 就是原本的 input.uv（0..1 橫跨整條雷射的 render target）。
// ScreenTexSize 對應原本的 screen_tex_size —— 注意它是「雷射 render target 的尺寸」，
// 不是視窗尺寸（LuaSTG 那邊是 setFloat2("screen_tex_size", laserWidth, laserHeight)）。
// noise 貼圖尺寸改用 textureSize() 直接問，效果等於原本 engine_data 傳進來的值。
// ============================================================================

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;

uniform vec2 ScreenTexSize;
uniform float Timer;
uniform float LaserSpeed;
uniform float LaserWidth;
uniform vec4 ColorIn;
uniform vec4 ColorEnd;
uniform float Strength;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

// ---------------------------------------------------------------- AsrianUvLib

vec2 uvRotate(vec2 uv, vec2 center, vec2 size, float angle) {
    vec2 delta = uv - center;
    vec2 position = center + delta / size;
    vec2 delta2 = position - center;
    float rot = radians(angle);
    vec2 trans = vec2(cos(rot), sin(rot));
    return vec2(delta2.x * trans.x - delta2.y * trans.y,
                delta2.x * trans.y + delta2.y * trans.x) + center;
}

vec2 uvScale(vec2 uv, vec2 center, vec2 size) {
    return uvRotate(uv, center, size, 0.0);
}

vec2 uvWarp(vec2 uv, vec4 uvColor, vec2 warpSize) {
    float mixed = (uvColor.r + uvColor.g + uvColor.b) / 3.0;
    return uv + (mixed - 0.5) * warpSize;
}

// warp2 原本是「位移」寫成「縮放」：mixedSize = 1 - mixed * (-warpSize * 0.4)
vec2 uvWarp2(vec2 uv, vec4 uvColor, vec2 center, vec2 warpSize) {
    float mixed = (uvColor.r + uvColor.g + uvColor.b) / 3.0;
    vec2 mixedSize = vec2(1.0) + mixed * warpSize * 0.4;
    return uvScale(uv, center, mixedSize);
}

vec2 uvWarp3(vec2 uv, vec4 uvColor, vec2 warpSize) {
    float mixed = (uvColor.r + uvColor.g + uvColor.b) / 3.0;
    return uv + mixed * warpSize;
}

// ---------------------------------------------------------------- 取樣

vec4 drawTile(sampler2D tex, vec2 uv, vec2 noiseSize, vec2 translation, vec2 size, float angle) {
    vec2 trans = vec2(translation.x, -translation.y);
    vec2 ratio = ScreenTexSize / noiseSize;
    vec2 uv2 = uvRotate(uv * ratio, vec2(0.5) * ratio, size, angle) + trans;
    return texture(tex, uv2);
}

vec4 colorRamp(vec4 targetColor) {
    if (targetColor.a < 0.01) {
        return vec4(0.0);
    }
    return texture(Sampler3, vec2(targetColor.a - 1.0 + Strength, 0.0));
}

vec4 drawLaser(vec2 uv) {
    vec2 noiseSize = vec2(textureSize(Sampler1, 0));
    vec2 noise2Size = vec2(textureSize(Sampler2, 0));

    vec4 noise1 = drawTile(Sampler1, uv, noiseSize,
            vec2(-Timer / 30.0 * LaserSpeed, Timer / 60.0), vec2(4.0, 3.0), 0.0);
    vec4 noise2 = drawTile(Sampler1, uv, noiseSize,
            vec2(Timer / 30.0 * LaserSpeed, -Timer / 60.0), vec2(4.0, 2.0), 0.0);
    vec4 noise3 = drawTile(Sampler2, uv, noise2Size,
            vec2(Timer / 30.0 * LaserSpeed, Timer / 120.0), vec2(2.0, 1.0), 0.0);
    vec4 noise4 = drawTile(Sampler2, uv, noise2Size,
            vec2(Timer / 30.0 * LaserSpeed, 0.6 + Timer / 30.0), vec2(2.0, 1.0), 0.0);
    vec4 noise5 = drawTile(Sampler2, uv, noise2Size,
            vec2(-Timer / 30.0 * LaserSpeed + 0.3, 0.6 + Timer / 30.0), vec2(2.0, 1.0), 0.0);
    vec4 noise6 = drawTile(Sampler2, uv, noise2Size,
            vec2(Timer / 30.0 * LaserSpeed, 0.63), vec2(2.0, 1.0), 0.0);
    vec4 noise7 = drawTile(Sampler2, uv, noise2Size,
            vec2(-Timer / 60.0 * LaserSpeed + 0.6, -0.6 + Timer / 30.0), vec2(2.0, 1.0), 0.0);

    float value = pow(abs(sin(uv.x * 3.1415926)), 0.3);
    float wobble = 7.0 * sin(uv.x * 3.1415926);

    vec2 uv1 = uvScale(uv, vec2(0.5), vec2(1.0, 0.04));
    uv1 = uvWarp2(uv1, (noise1 + noise2) / 2.0, vec2(0.5),
            vec2(wobble, 46.0 * LaserWidth * value));

    vec2 uv2 = uvScale(uv, vec2(0.5), vec2(1.0, 0.18));
    uv2 = uvWarp2(uv2, noise1 / 2.0, vec2(0.5),
            vec2(wobble, LaserWidth * value));

    vec2 uv3 = uvScale(uv, vec2(0.5), vec2(1.0, 0.6));
    uv3 = uvWarp2(uv3, noise1 / 2.0, vec2(0.5),
            vec2(wobble, LaserWidth * value));

    vec4 laser0 = texture(Sampler0, uv3);
    vec4 laser1 = texture(Sampler0, uvWarp(uv1, noise6, vec2(0.8, 2.0 * LaserWidth)));
    vec4 laser2 = texture(Sampler0, uvWarp(uvWarp(uv2, noise4, vec2(1.0, -6.0 * LaserWidth)),
            noise3, vec2(0.6, 0.6)));
    vec4 laser3 = texture(Sampler0, uvWarp(uvWarp(uv2, noise5, vec2(-0.6 * value, 7.0 * LaserWidth)),
            noise3, vec2(0.4, 0.3)));
    vec4 laser4 = texture(Sampler0, uvWarp(uv1, noise3, vec2(0.0, 2.2 * LaserWidth)));
    vec4 laser5 = texture(Sampler0, uvWarp(uvWarp(uv2, noise7, vec2(-0.6 * value, 6.0 * LaserWidth)),
            noise3, vec2(0.4 * value, 0.3)));

    // 原本註解掉的兩行：
    //   colorRamp(laser1 + laser2 + laser3) + colorRamp(laser1 + laser4) * 0.4
    // 保留在下面給對照
    // return colorRamp(laser1 + laser2 + laser3) + colorRamp(laser1 + laser4) * 0.4;

    return colorRamp(laser5) * 0.8
         + colorRamp(laser0 + laser1) * 0.4
         + colorRamp(laser0 + laser2 + laser3) * 1.0;
}

void main() {
    vec4 tex = drawLaser(texCoord);

    tex.a = tex.a * tex.a * tex.a;
    if (tex.a < 0.3) {
        discard;
    }

    // 原本：lerp(input.uv, colorIn, colorEnd)
    // HLSL 會把 float2 推廣成 float4(x, y, 0, 0)，所以 r 用 uv.x、g 用 uv.y、
    // b / a 維持 colorIn 的值。
    vec4 fade = vec4(mix(ColorIn.r, ColorEnd.r, texCoord.x),
                     mix(ColorIn.g, ColorEnd.g, texCoord.y),
                     ColorIn.b,
                     ColorIn.a);

    fragColor = min(vec4(tex.rgb * tex.a, tex.a), vec4(1.0)) * fade;
}

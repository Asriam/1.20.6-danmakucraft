#version 150

// ============================================================================
// ZZS_S5_thunder_shader2.hlsl 的 GLSL 逐行移植。
//
// 這個 shader 在 LuaSTG 裡是「post effect」：貼在雷射的 render target 上，
// uv = 0..1 橫跨整條雷射。所有 uniform 名稱都跟原版相同，方便用同一組數值驅動。
//
// 貼圖：
//   laser_tex      = ZZS_S5_thunder_base.png
//   noise_tex      = ZZS_S5_noise_1.png   （LuaSTG 設為 linear + wrap）
//   noise2_tex     = ZZS_S5_noise_2.png   （linear + wrap）
//   colorRamp_tex  = ZZS_S5_thunder_color{1,2,3}.png
//
// 要「畫面一樣」的三個重點：
//   1. screen_tex_size 要送跟 LuaSTG 一樣的值（雷射效果本身的寬高），不是視窗大小。
//   2. uv 方向：LuaSTG 的 post effect uv 原點在左上；如果畫面上看起來上下顛倒，
//      把你 quad 的 V 翻過來（或採樣時用 vec2(uv.x, 1.0 - uv.y)）。
//   3. noise 兩張要 repeat 取樣，不然平鋪的擾動會變成拉伸。
// ============================================================================

uniform sampler2D laser_tex;
uniform sampler2D noise_tex;
uniform sampler2D noise2_tex;
uniform sampler2D colorRamp_tex;

uniform vec2 screen_tex_size;    // 原本的 engine_data.screen_tex_size
ivec2 noise_tex_size = ivec2(128,128);     // 原本的 engine_data.noise_tex_size
ivec2 noise2_tex_size = ivec2(512,512);    // 原本的 engine_data.noise2_tex_size

uniform float timer;             // user_data.timer
uniform float laserSpeed;        // user_data.laserSpeed
uniform float laserWidth;        // user_data.laserWidth
uniform vec4 colorIn;            // user_data.colorIn
uniform vec4 colorEnd;           // user_data.colorEnd
uniform float strength;          // user_data.strength

in vec2 texCoord;                // PS_Input.uv
out vec4 fragColor;

// ---------------------------------------------------------------- _rotate / _scale

vec2 normalizeUv(vec2 uv){
    return vec2(clamp(uv.x,0.0f,0.9999f),clamp(uv.y,0.0f,0.9999f));
}

// 原版 _rotate()：先把 uv 以 center 為中心、用 size 反向縮放，再旋轉 angle 度。
vec2 _rotate(vec2 uv, vec2 center, vec2 size, float angle) {
    vec2 delta = uv - center;
    vec2 position = center + delta * 1.0 / size;
    vec2 delta2 = position - center;
    float rot = radians(angle);
    vec2 trans = vec2(cos(rot), sin(rot));
    return vec2(delta2.x * trans.x - delta2.y * trans.y,
                delta2.x * trans.y + delta2.y * trans.x) + center;
}

vec2 _scale(vec2 uv, vec2 center, vec2 size) {
    return _rotate(uv, center, size, 0.0);
}

// ---------------------------------------------------------------- warp 系列

vec2 _warp(vec2 uv, vec4 uvColor, vec2 warpSize) {
    float mixed = (uvColor.r + uvColor.g + uvColor.b) / 3.0;
    return uv + (mixed - vec2(0.5, 0.5)) * warpSize;
}

// 原版是「把位移寫成縮放」：mixedSize = 1 - mixed * (-warpSize * 0.4)
vec2 _warp2(vec2 uv, vec4 uvColor, vec2 center, vec2 warpSize) {
    float mixed = (uvColor.r + uvColor.g + uvColor.b) / 3.0;
    vec2 mixedSize = vec2(1.0) - mixed * (-warpSize) * 0.4;
    return _scale(uv, center, mixedSize);
}

vec2 _warp3(vec2 uv, vec4 uvColor, vec2 warpSize) {
    float mixed = (uvColor.r + uvColor.g + uvColor.b) / 3.0;
    return uv + (mixed - vec2(0.0, 0.0)) * warpSize;
}

// ---------------------------------------------------------------- drawTile / _colorRamp

vec4 drawTile(sampler2D tex, vec2 uv, vec2 noiseSize, vec2 translation, vec2 size, float angle) {
    vec2 trans = vec2(translation.x, -translation.y);
    vec2 ratio = screen_tex_size / noiseSize;
    vec2 uv2 = _rotate(uv * ratio, vec2(0.5, 0.5) * ratio, size, angle) + trans;
    return texture(tex, uv2);
}

vec4 _colorRamp(vec4 targetColor) {
    float r = targetColor.a;
    if (targetColor.a < 0.01) {
        return vec4(0.0);
    }
    return texture(colorRamp_tex, normalizeUv(vec2(r - 1.0 + (strength*pow(texCoord.x,0.8f)), 0.0)));
}

// HLSL 的 lerp(float2 t, float4 a, float4 b)：
// t 會被推廣成 float4(t.x, t.y, 0, 0)，所以只有 r / g 兩個通道真的有插值。
vec4 lerpUV(vec2 t, vec4 a, vec4 b) {
    vec4 tt = vec4(t.x, t.y, 0.0, 0.0);
    return a + tt * (b - a);
}

// ---------------------------------------------------------------- drawLaser

vec4 drawLaser(vec2 uv) {
    float _timer = timer + pow(texCoord.x,2)*12.0f;
    float _laserWidth = 1.0f * pow(texCoord.x,0.8f);
    vec4 noise1 = drawTile(noise_tex, uv, noise_tex_size,
            vec2(-_timer / 30.0 * laserSpeed, _timer / 60.0), vec2(4.0, 3.0), 0.0);
    vec4 noise2 = drawTile(noise_tex, uv, noise_tex_size,
            vec2(_timer / 30.0 * laserSpeed, -_timer / 60.0), vec2(4.0, 2.0), 0.0);
    vec4 noise3 = drawTile(noise2_tex, uv, noise2_tex_size,
            vec2(_timer / 30.0 * laserSpeed, _timer / 120.0), vec2(2.0, 1.0), 0.0);
    vec4 noise4 = drawTile(noise2_tex, uv, noise2_tex_size,
            vec2(_timer / 30.0 * laserSpeed, 0.6 + _timer / 30.0), vec2(2.0, 1.0), 0.0);
    vec4 noise5 = drawTile(noise2_tex, uv, noise2_tex_size,
            vec2(-_timer / 30.0 * laserSpeed + 0.3, 0.6 + _timer / 30.0), vec2(2.0, 1.0), 0.0);
    vec4 noise6 = drawTile(noise2_tex, uv, noise2_tex_size,
            vec2(_timer / 30.0 * laserSpeed, 0.63), vec2(2.0, 1.0), 0.0);
    vec4 noise7 = drawTile(noise2_tex, uv, noise2_tex_size,
            vec2(-_timer / 60.0 * laserSpeed + 0.6, -0.6 + _timer / 30.0), vec2(2.0, 1.0), 0.0);

    float value = pow(abs(sin(uv.x * 3.1415926)), 0.3);

    vec2 uv1 = _scale(uv, vec2(0.5, 0.5), vec2(1.0, 0.04));
    uv1 = _warp2(uv1, (noise1 + noise2) / 2.0, vec2(0.5, 0.5),
            vec2(7.0 * sin(uv.x * 3.1415926), 46.0 * _laserWidth * value));
    vec2 uv2 = _scale(uv, vec2(0.5, 0.5), vec2(1.0, 0.18));
    uv2 = _warp2(uv2, noise1 / 2.0, vec2(0.5, 0.5),
            vec2(7.0 * sin(uv.x * 3.1415926), 1.0 * _laserWidth * value));
    vec2 uv3 = _scale(uv, vec2(0.5, 0.5), vec2(1.0, 0.6));
    uv3 = _warp2(uv3, noise1 / 2.0, vec2(0.5, 0.5),
            vec2(7.0 * sin(uv.x * 3.1415926), 1.0 * _laserWidth * value));
    vec4 laser0_col = texture(laser_tex, normalizeUv(uv3)) * 1.0;
    vec4 laser1_col = texture(laser_tex, normalizeUv(_warp(uv1, noise6, vec2(0.8, 2.0 * _laserWidth)))) * 1.0;
    vec4 laser2_col = texture(laser_tex, normalizeUv(_warp(_warp(uv2, noise4, vec2(1.0, -6.0 * _laserWidth)), noise3, vec2(0.6, 0.6)))) * 1.0;
    vec4 laser3_col = texture(laser_tex, normalizeUv(_warp(_warp(uv2, noise5, vec2(-0.6 * value, 7.0 * _laserWidth)), noise3, vec2(0.4, 0.3)))) * 1.0;
    vec4 laser4_col = texture(laser_tex, normalizeUv(_warp(uv1, noise3, vec2(0.0, 2.2 * _laserWidth)))) * 1.0;
    vec4 laser5_col = texture(laser_tex, normalizeUv(_warp(_warp(uv2, noise7, vec2(-0.6 * value, 6.0 * _laserWidth)), noise3, vec2(0.4 * value, 0.3)))) * 1.0;

    // 原版註解掉的兩行，留著方便對照：
    // finalCol = _colorRamp(laser5_col) * 0.8
    //          + _colorRamp(laser0_col + laser1_col) * 0.4
    //          + _colorRamp(laser0_col + laser2_col + laser3_col) * 1.0;
    return _colorRamp(laser5_col) * 0.8
         + _colorRamp(laser0_col + laser1_col) * 0.4
         + _colorRamp(laser0_col + laser2_col + laser3_col) * 1.0;
    //return _colorRamp(laser0_col + laser2_col + laser3_col);
}

// ---------------------------------------------------------------- main

void main() {
    // 原版的 viewport 裁切是註解掉的，這裡保持一樣的行為：
    // vec2 xy = texCoord * screen_tex_size;
    // if (xy.x < viewport.x || xy.x > viewport.z || xy.y < viewport.y || xy.y > viewport.w) {
    //     discard;
    // }
    noise_tex_size = textureSize(noise_tex,0);
    noise_tex_size = textureSize(noise2_tex,0);

    vec4 tex_col = drawLaser(texCoord);

    tex_col.a = tex_col.a * tex_col.a * pow(texCoord.x,0.8f);
    if (tex_col.a < 0.01f) {
        discard;
    }

    fragColor = min(vec4(tex_col.rgb * tex_col.a, tex_col.a), vec4(1.0))
    * lerpUV(texCoord, colorIn, colorEnd);

    fragColor = tex_col * pow(texCoord.x,0.4f);
}

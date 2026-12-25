#version 150

// ============================================================================
// ZZS_S5_glow_effect.hlsl 的 GLSL 移植（LuaSTG post effect）
//
//   screen_tex        = 要加光暈的來源貼圖（LuaSTG 的 tex）
//   screen_tex_size   = 來源貼圖尺寸（原本 engine_data.screen_tex_size）
//   glow_color        = 光暈顏色（RGBA，alpha 最後會乘在輸出上）
//   glow_strength     = 光暈強度
//   glow_door         = 亮度門檻：只有平均亮度超過它的取樣點才計入光暈
//
// 跟原版一樣是「盒子模糊兩層」：
//   1. r = 3, 6x6  取樣 → × 0.4 × strength（近距離的柔光）
//   2. r = 12, 10x10 取樣 → pow(…, 1.6) × strength（大範圍的輝光）
// 最後乘上 glow_color.a。
// ============================================================================

uniform sampler2D screen_tex;

vec2 screen_tex_size;
uniform vec4 glow_color;
uniform float glow_strength;
uniform float glow_door;

in vec2 texCoord;
out vec4 fragColor;

const float border_inner = 1.0;

vec2 ClampSamplePoint(vec2 pos) {
    return pos;
}

vec4 BoxBlur(vec2 uv, float r, int count) {
    vec2 xy = uv * screen_tex_size;
    vec4 total_color = vec4(0.0);
    vec2 uv_scale = vec2(1.0) / screen_tex_size;

    int t = max(int(floor(float(count))), 1);
    if (t < 2) {
        return texture(screen_tex, uv);
    }

    float num1 = 2.0;
    float num2 = num1 * 2.0 / float(t - 1);

    for (int i = 0; i < t; i++) {
        for (int j = 0; j < t; j++) {
            vec2 sample_point = ClampSamplePoint(
                    xy + vec2((-num1 + num2 * float(i)) * r, (num1 - num2 * float(j)) * r));
            vec4 sample_color = texture(screen_tex, sample_point * uv_scale);

            vec4 col = vec4(0.0);
            if ((sample_color.r + sample_color.g + sample_color.b) / 3.0 > glow_door) {
                col = glow_color;
            }
            total_color += col;
        }
    }

    // 原版是除以 pow(times, 2)；這裡用實際的取樣次數 t，times < 1 時才不會爆掉
    return total_color / (float(t) * float(t));
}

void main() {
    screen_tex_size = textureSize(screen_tex,0);

    vec4 screen_col = texture(screen_tex, texCoord);

    screen_col += BoxBlur(texCoord, 3.0, 6) * 0.4 * glow_strength;
    screen_col += pow(BoxBlur(texCoord, 12.0, 10), vec4(1.6)) * glow_strength;

    fragColor = screen_col * glow_color.a;
}

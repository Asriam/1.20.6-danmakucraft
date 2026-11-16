#version 150

// Shadertoy WsccDH 的 Buffer A 移植：
// 燃燒反應 + 速度場平流（ping-pong feedback，Sampler0 = 上一幀的狀態）
uniform sampler2D Sampler0;
uniform vec2 SimSize;
uniform float Timer;
uniform float Reset;

out vec4 fragColor;

const float TSCALE = 10.0;

#define T0(uv) texture(Sampler0, (0.5 + 0.5 * (uv) * SimSize.y / SimSize.xy))

// Hash functions by Dave Hoskins
float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

vec2 hash21(float p) {
    vec3 p3 = fract(vec3(p) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

vec3 initCond(vec2 uv) {
    // 冷氧氣 + 圓形區域內的燃氣
    return mix(vec3(0.0, 1.0, 0.0), vec3(0.2, 0.05, 0.0),
               smoothstep(0.5, 0.35, length(uv - vec2(-1.5, 0.0))));
}

vec2 velocityField(vec2 uv) {
    // 卡門渦街：多個 Kaufmann profile 的渦流疊加
    vec2 v = vec2(0.0);
    float cx0 = 0.5 * Timer * TSCALE;
    float xScale = 0.5;

    for (float cx = fract(cx0) - 3.0; cx < fract(cx0) + 3.0; cx += xScale) {
        for (float cy = -0.5; cy < 0.51; cy += 1.0) {
            float id = cx - cx0 + 0.25 * sign(cy);
            vec2 c = vec2(cx + 0.25 * xScale * sign(cy), cy * 0.8);
            c += 0.3 * (2.0 * hash21(id) - 1.0);
            float r0 = 0.15 + 0.2 * hash11(id);
            vec2 uv2 = uv - c;
            float denom = r0 * r0 + dot(uv2, uv2);
            v += sign(cy) * vec2(-uv2.y, uv2.x) / denom * xScale;
        }
    }
    return v;
}

void main() {
    vec2 uv = (2.0 * gl_FragCoord.xy - SimSize.xy) / SimSize.y;

    if (Reset > 0.5) {
        fragColor = vec4(initCond(uv), 1.0);
        return;
    }

    // Transport the fluid according to current velocity
    vec4 state = T0(uv - 0.002 * TSCALE * velocityField(uv));

    // Fake combustion：燃氣 + 氧氣 → 熱（高溫時燃燒效率更高）
    float heat = state.r * state.g * (5.0e1 * state.b + 0.5) * 0.01 * TSCALE;
    state.b += heat;
    state.r -= heat;
    state.g -= heat;
    state = max(state, vec4(0.0));

    // 一點耗散/混合
    state.rgb = mix(state.rgb, initCond(uv), 0.015 * TSCALE);

    fragColor = state;
}

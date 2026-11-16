#version 150

// Shadertoy WsccDH 的 Image pass 移植：
// heat = 模擬貼圖的 b 通道 → 溫度 → 黑體色階 → tone mapping
uniform sampler2D FlameTex;

in vec2 vUv;

out vec4 fragColor;

vec3 rgb(int r, int g, int b) {
    return pow(vec3(r, g, b) / 255.0, vec3(2.2));
}

vec3 colorFromTemperature(float t) {
    // Mitchell Charity 的黑體色資料
    vec3 col = vec3(0.0);
    col = mix(col, rgb(0xff, 0x38, 0x00), clamp(t / 1000.0, 0.0, 1.0));
    col = mix(col, rgb(0xff, 0x89, 0x12), clamp((t - 1000.0) / 1000.0, 0.0, 1.0));
    col = mix(col, rgb(0xff, 0xb4, 0x6b), clamp((t - 2000.0) / 1000.0, 0.0, 1.0));
    col = mix(col, rgb(0xff, 0xd1, 0xa3), clamp((t - 3000.0) / 1000.0, 0.0, 1.0));
    col = mix(col, rgb(0xff, 0xe4, 0xce), clamp((t - 4000.0) / 1000.0, 0.0, 1.0));
    col = mix(col, rgb(0xff, 0xf3, 0xef), clamp((t - 5000.0) / 1000.0, 0.0, 1.0));
    col = mix(col, rgb(0xf5, 0xf3, 0xff), clamp((t - 6000.0) / 1000.0, 0.0, 1.0));
    return col * t / 3000.0;
}

void main() {
    // 模擬是水平做的，Image 轉成垂直
    float heat = texture(FlameTex, vUv.yx).b;
    float temperature = 1.1e5 * heat;

    vec3 col = 1.5 * colorFromTemperature(temperature);

    // Tone mapping + gamma
    col = mix(col, 1.0 - (4.0 / 27.0) / (col * col), step(2.0 / 3.0, col));
    col = pow(col, vec3(1.0 / 2.2));

    // 火焰沒有熱量的地方完全透明
    float alpha = smoothstep(0.02, 0.5, heat);
    fragColor = vec4(col, alpha);
}

#version 150

in vec4 vColor;
in vec3 vNormalVS;
in vec3 vViewDir;

uniform vec4 ColorModulator;

out vec4 fragColor;

void main() {
    vec3 n = normalize(vNormalVS);
    vec3 v = normalize(vViewDir);

    // 正對相機的面 = 管子的正面（亮），輪廓邊緣再加一圈 rim
    float ndv = abs(dot(n, v));
    float core = pow(ndv, 3.0);
    float rim = pow(1.0 - ndv, 2.0);

    float intensity = 0.25 + 0.85 * core + 0.75 * rim;
    float alpha = clamp(vColor.a * (0.30 + 0.85 * core + 0.60 * rim), 0.0, 1.0);

    fragColor = vec4(vColor.rgb * intensity * ColorModulator.rgb, alpha * ColorModulator.a);
}

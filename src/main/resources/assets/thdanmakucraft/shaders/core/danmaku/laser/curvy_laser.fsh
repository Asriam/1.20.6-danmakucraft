#version 150

#moj_import <thdanmakucraft:ray_casting_helper.glsl>
// 曲線雷射：只畫一個 quad，在 fragment 裡把膠囊沿著 Nodes 陣列做空間扭曲。
uniform mat4 ProjMat;
uniform mat4 ModelViewMat;
uniform int NodeCount;
uniform float Nodes[512];   // xyz = view space 位置，w = 半徑

in vec3 vRayDirection;
in vec4 vColor;
in vec4 vCore;
in vec4 params;

out vec4 fragColor;

vec4 node(int index){
    int _index = index*4;
    return vec4(
        Nodes[_index],
        Nodes[_index+1],
        Nodes[_index+2],
        Nodes[_index+3]
    );
}

float rrr(float t){
    return sqrt(1-pow(t*2-1,2));
}

/** 沿整條折線的 swept capsule SDF（半徑在節點之間線性插值）。 */
float sdCurve(vec3 p) {
    float d = 1.0e9;
    int count = min(128,NodeCount);
    for (int i = 0; i < count; i++) {
        vec4 node1 = node(i);
        vec4 node2 = node(i+2);

        if(node2.x == 0.0f){
            break;
        }
        vec3 a = node1.xyz;
        vec3 b = node2.xyz;
        float ra = node1.w;
        float rb = node2.w;

        vec3 pa = p - a;
        vec3 ba = b - a;
        float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1.0e-6), 0.0, 1.0);
        d = min(d, length(pa - ba * h) - mix(ra, rb, h));
    }
    return d;
}

void main() {
    // DEBUG: NodeCount 沒傳進來 → 洋紅色
    /*if (NodeCount < 2) {
        fragColor = vec4(1.0, 0.0, 1.0, 1.0);
        gl_FragDepth = 0.5;
        return;
    }*/

    vec3 ro = vec3(0.0);
    vec3 rd = normalize(vRayDirection);

    float t = 0.0;
    bool hit = false;
    for (int i = 0; i < 32; i++) {
        float d = sdCurve(ro + rd * t);
        if (d < 0.002) {
            hit = true;
            break;
        }
        t += max(d * 0.8, 0.002);
        if (t > 128.0) {
            discard;
            break;
        }
    }

    /*if (!hit) {
        // DEBUG: 有 quad 但 SDF 沒命中 → 藍色（正常版本這裡是 discard）
        fragColor = vec4(0.0, 0.2, 1.0, 1.0);
        gl_FragDepth = 0.5;
        return;
    }*/

    vec3 hitPos = ro + rd * t;

    const vec2 e = vec2(0.003, -0.003);
    vec3 n = normalize(
        e.xyy * sdCurve(hitPos + e.xyy) +
        e.yyx * sdCurve(hitPos + e.yyx) +
        e.yxy * sdCurve(hitPos + e.yxy) +
        e.xxx * sdCurve(hitPos + e.xxx));
    if (dot(n, rd) > 0.0) {
        n = -n;
    }

    vec4 clip = ProjMat * vec4(hitPos, 1.0);
    if (clip.w <= 0.0) {
        discard;
    }
    gl_FragDepth = clamp(clip.z / clip.w * 0.5 + 0.5, 0.0, 1.0);

    if (gl_FragDepth > 0.9999f){
        discard;
    }

    float rim = max(dot(normalize(-rd), n), 0.0);
    vec3 col = mix(vColor.rgb, vCore.rgb, pow(rim, 2.0));


    fragColor = vec4(-rd, rim);

    //fragColor = vec4(1.0f);
}

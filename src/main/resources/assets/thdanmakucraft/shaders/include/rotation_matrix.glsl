#version 120

const float PI = 3.1415926;
mat3 rotationMatrixFromEulerAngle(vec3 theta)
{
    vec3 c = cos(theta);
    vec3 s = sin(theta);

    return mat3(
    c.y * c.z,
    c.y * s.z,
    -s.y,

    s.x * s.y * c.z - c.x * s.z,
    s.x * s.y * s.z + c.x * c.z,
    s.x * c.y,

    c.x * s.y * c.z + s.x * s.z,
    c.x * s.y * s.z - s.x * c.z,
    c.x * c.y
    );
}

mat3 rotateX(float theta) {
    float c = cos(theta);
    float s = sin(theta);
    return mat3(
    1, 0, 0,
    0, c, -s,
    0, s, c
    );
}

mat3 rotateY(float theta) {
    float c = cos(theta);
    float s = sin(theta);
    return mat3(
    c, 0, s,
    0, 1, 0,
    -s, 0, c
    );
}

mat3 rotateZ(float theta) {
    float c = cos(theta);
    float s = sin(theta);
    return mat3(
    c, -s, 0,
    s, c, 0,
    0, 0, 1
    );
}
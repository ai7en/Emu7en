// Однопроходный перенос Sharp-Shimmerless-2 (zadpos, форк SteveLTN), лицензия CC0 / public domain.
// https://github.com/SteveLTN/Sharp-Shimmerless-Shader-2
// Пиксель кадра считается прямоугольником: смешиваются только выходные пиксели на его границах,
// поэтому картинка чёткая и не мерцает при прокрутке на дробном масштабе.
#pragma parameter gamma "Смешивание в линейном свете (0 — быстрее)" 1.0 0.0 1.0 1.0
uniform float gamma;

vec3 sampleAt(vec2 texel) {
    return texture2D(u_tex, clamp(texel, vec2(0.5), u_native_resolution - 0.5) / u_native_resolution).rgb;
}

void main() {
    vec2 scale = max(u_resolution / u_native_resolution, vec2(1.0));
    // Центр выходного пикселя в координатах кадра.
    vec2 texel = (floor(v_uv * u_resolution) + 0.5) * u_native_resolution / u_resolution;
    vec2 edge = floor(texel + 0.5);
    vec2 w = clamp((texel - edge) * scale + 0.5, 0.0, 1.0);

    if (gamma < 0.5) {
        // Одна выборка: веса задаёт аппаратная билинейная фильтрация.
        gl_FragColor = vec4(sampleAt(edge - 0.5 + w), 1.0);
        return;
    }
    vec3 a = sampleAt(edge + vec2(-0.5, -0.5));
    vec3 b = sampleAt(edge + vec2(0.5, -0.5));
    vec3 c = sampleAt(edge + vec2(-0.5, 0.5));
    vec3 d = sampleAt(edge + vec2(0.5, 0.5));
    vec3 color = mix(mix(a * a, b * b, w.x), mix(c * c, d * d, w.x), w.y);
    gl_FragColor = vec4(sqrt(color), 1.0);
}

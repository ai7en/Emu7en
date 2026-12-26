// Перенос sharp-shimmerless-curvature-scanlines из Sharp-Shimmerless-Shader (zadpos), лицензия CC0 / public domain.
// https://github.com/zadpos/Sharp-Shimmerless-Shader
#pragma parameter curvature "Выпуклость" 0.1 0.0 1.0 0.01
#pragma parameter ratio_y "Толщина горизонтальных линий" 0.3 0.0 1.0 0.01
#pragma parameter opacity_y "Затемнение горизонтальных линий" 0.3 0.0 1.0 0.01
uniform float curvature;
uniform float ratio_y;
uniform float opacity_y;

void main() {
    vec2 step_size = u_native_resolution / u_resolution; // пикселей кадра в выходном пикселе
    float aspect = u_resolution.x / u_resolution.y;
    vec2 radial = v_uv - 0.5;
    radial.x *= aspect;
    radial *= 1.0 + curvature * (dot(radial, radial) - 0.25);
    radial.x /= aspect;
    vec2 pixel = (radial + 0.5) * u_resolution;
    vec2 tl = step_size * (pixel - 0.5);
    vec2 br = step_size * (pixel + 0.5);
    vec2 texel_tl = floor(tl);
    vec2 texel_br = floor(br);
    vec2 width = vec2(1.0, 1.0 - ratio_y); // доля пикселя кадра без линии
    vec2 light = vec2(1.0, 1.0 - opacity_y); // яркость линии
    vec2 area_tl = mix(width - fract(tl) + light * (1.0 - width), light * (1.0 - width), step(width, fract(tl)));
    vec2 area_br = mix(fract(br), width + light * (fract(br) - width), step(width, fract(br)));
    vec2 ratio = area_br / max(area_tl + area_br, vec2(0.0001));
    ratio = mix(ratio, vec2(1.0), step(texel_br, texel_tl));
    vec2 lit = (fract(br) + clamp(width - fract(tl), 0.0, 1.0)) / step_size;
    lit = mix(lit, width / step_size, step(width, fract(br)));
    lit = mix(lit, clamp((width - fract(tl)) / step_size, 0.0, 1.0), step(texel_br, texel_tl));
    lit = light + (1.0 - light) * lit;
    vec2 texel = clamp(texel_br - 0.5 + ratio, vec2(0.5), u_native_resolution - 0.5);
    float factor = lit.x * lit.y;
    // Всё, что вышло за край изогнутого экрана, чёрное.
    vec2 border = clamp(pixel, 0.0, 1.0) * clamp(u_resolution - pixel, 0.0, 1.0);
    factor *= border.x * border.y;
    gl_FragColor = vec4(factor * texture2D(u_tex, texel / u_native_resolution).rgb, 1.0);
}

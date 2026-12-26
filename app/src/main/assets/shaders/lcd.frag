// Сетка ЖК-экрана: тонкий зазор между пикселями кадра.
#pragma parameter strength "Заметность сетки" 0.35 0.0 1.0 0.05
#pragma parameter gap "Ширина зазора" 1.0 0.5 2.0 0.25
#pragma parameter brightness "Яркость" 1.1 0.5 1.6 0.05
uniform float strength;
uniform float gap;
uniform float brightness;

void main() {
    vec2 p = v_uv * u_native_resolution;
    vec2 scale = u_resolution / u_native_resolution;
    // Доля выходного пикселя, попавшая в зазор у края пикселя кадра.
    vec2 line = clamp(gap - fract(p) * scale, 0.0, 1.0);
    float shade = 1.0 - strength * max(line.x, line.y);
    vec3 color = texture2D(u_tex, (floor(p) + 0.5) / u_native_resolution).rgb;
    gl_FragColor = vec4(color * shade * brightness, 1.0);
}

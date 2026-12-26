// Строчная развёртка: затемнение между строками кадра.
#pragma parameter strength "Сила строк" 0.35 0.0 1.0 0.05
#pragma parameter brightness "Яркость" 1.15 0.5 1.6 0.05
uniform float strength;
uniform float brightness;

void main() {
    vec2 p = v_uv * u_native_resolution;
    float d = fract(p.y) - 0.5;
    float shade = 1.0 - strength * 4.0 * d * d;
    vec3 color = texture2D(u_tex, (floor(p) + 0.5) / u_native_resolution).rgb;
    gl_FragColor = vec4(color * shade * brightness, 1.0);
}

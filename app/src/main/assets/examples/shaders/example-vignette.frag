// Пример шейдера Emu7en: чёткие пиксели и затемнение краёв. Можно менять как угодно (CC0).
#pragma parameter strength "Затемнение краёв" 0.35 0.0 1.0 0.05
uniform float strength;

void main() {
    // Центр ближайшего пикселя кадра, чтобы картинка не размывалась.
    vec2 uv = (floor(v_uv * u_native_resolution) + 0.5) / u_native_resolution;
    vec3 color = texture2D(u_tex, uv).rgb;
    vec2 p = v_uv - 0.5;
    gl_FragColor = vec4(color * (1.0 - strength * 2.0 * dot(p, p)), 1.0);
}

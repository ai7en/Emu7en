// Чёткое масштабирование (sharp bilinear): ровные пиксели при дробном масштабе.
#pragma parameter sharpness "Чёткость" 1.0 0.0 1.0 0.05
uniform float sharpness;

void main() {
    vec2 scale = max(floor(u_resolution / u_native_resolution), vec2(1.0));
    scale = mix(vec2(1.0), scale, sharpness);
    vec2 p = v_uv * u_native_resolution;
    vec2 region = 0.5 - 0.5 / scale;
    vec2 center = fract(p) - 0.5;
    vec2 f = (center - clamp(center, -region, region)) * scale + 0.5;
    gl_FragColor = vec4(texture2D(u_tex, (floor(p) + f) / u_native_resolution).rgb, 1.0);
}

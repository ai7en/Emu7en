# Шейдеры

Шейдер Emu7en — один фрагментный шейдер **GLSL ES 1.00** в файле `.frag` или `.glsl`
(до 256 КБ, один проход). Пример: [`example-vignette.frag`](../app/src/main/assets/examples/shaders/example-vignette.frag).

## Как добавить

- положить файл в `Emu7en/shaders`;
- во время игры: панель «Шейдер» → добавить файл;
- пакетом: настройки → «Добавить пакет (.zip)».

Выбор и параметры запоминаются для консоли или отдельно для игры.

## Что даёт приложение

Эти объявления добавляются сами, если их нет в файле (вместе с `#version 100` и точностью):

| Имя | Что это |
| --- | --- |
| `uniform sampler2D u_tex` | кадр игры, фильтр линейный |
| `uniform vec2 u_resolution` | размер картинки на экране в пикселях |
| `uniform vec2 u_native_resolution` | размер кадра консоли |
| `uniform float u_time` | номер кадра |
| `varying vec2 v_uv` | координата 0…1, (0, 0) — левый верхний угол |

Результат пиши в `gl_FragColor`. Нужна функция `void main`.

Из-за линейного фильтра растянутый кадр размывается. Для чётких пикселей бери центр пикселя:

```glsl
vec2 uv = (floor(v_uv * u_native_resolution) + 0.5) / u_native_resolution;
```

## Параметры

Строка `#pragma parameter` создаёт ползунок в приложении:

```glsl
#pragma parameter strength "Затемнение краёв" 0.35 0.0 1.0 0.05
//                имя      подпись           по умолч. мин макс шаг
uniform float strength;
```

`uniform float` для каждого параметра объяви сам. Параметр, у которого минимум равен максимуму,
показывается как заголовок раздела.

## Что не подойдёт

- файлы RetroArch `.glsl` с разделами `VERTEX` и `FRAGMENT`: их надо переписать под таблицу выше;
- пресеты `.glslp`, `.slang` и многопроходные шейдеры;
- `#version` кроме `100`.

Если шейдер не собрался, приложение покажет ошибку компилятора и оставит картинку без шейдера.

## Пример

```glsl
void main() {
    vec2 uv = (floor(v_uv * u_native_resolution) + 0.5) / u_native_resolution;
    vec3 color = texture2D(u_tex, uv).rgb;
    float line = mod(floor(v_uv.y * u_native_resolution.y * 2.0), 2.0);
    gl_FragColor = vec4(color * mix(0.75, 1.0, line), 1.0);
}
```

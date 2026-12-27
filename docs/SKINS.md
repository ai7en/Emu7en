# Скины (макеты кнопок)

Скин — zip-архив с файлом `info.json` и картинками в корне архива (без папок внутри).
Расширение: `.emuskin`; также читаются `.deltaskin` и `.manicskin`.

Готовые примеры для всех систем: [`app/src/main/assets/examples/skins`](../app/src/main/assets/examples/skins).
Они нарисованы скриптом [`tools/make_skins.py`](../tools/make_skins.py).

## Как добавить

- положить файл в `Emu7en/skins` (если в настройках включена папка Emu7en);
- настройки → «Оформление кнопок» → «Добавить макет из файла»;
- пакетом: zip с несколькими скинами и шейдерами → «Добавить пакет (.zip)».

Потом выбрать скин для консоли там же в настройках.

## info.json

```json
{
  "name": "Мой GBA",
  "identifier": "com.example.skin.gba",
  "gameTypeIdentifier": "com.ai7en.emu7en.gba",
  "representations": {
    "iphone": {
      "edgeToEdge": {
        "portrait": {
          "assets": { "resizable": "portrait.png" },
          "mappingSize": { "width": 390, "height": 844 },
          "extendedEdges": { "top": 5, "bottom": 5, "left": 5, "right": 5 },
          "screens": [ { "outputFrame": { "x": 14, "y": 14, "width": 362, "height": 241 } } ],
          "items": [
            { "inputs": { "up": "up", "down": "down", "left": "left", "right": "right" },
              "frame": { "x": 16, "y": 528, "width": 168, "height": 168 } },
            { "inputs": ["a"], "frame": { "x": 301, "y": 551, "width": 70, "height": 70 } },
            { "inputs": ["menu"], "frame": { "x": 140, "y": 280, "width": 52, "height": 52 } }
          ]
        }
      }
    }
  }
}
```

Раздел называется `iphone` по историческим причинам формата, на Android он тоже обязателен.

### Консоль

Определяется по последнему слову `gameTypeIdentifier` (после точки):

| Окончание | Консоль |
| --- | --- |
| `gb` | Game Boy |
| `gbc` | Game Boy Color и Game Boy |
| `gba` | Game Boy Advance |
| `nes` | NES |
| `snes` | SNES |
| `md` или `genesis` | Mega Drive |
| `ms` | Master System |
| `gg` | Game Gear |
| `pce` | PC Engine |
| `pico8` | PICO-8 |

### Ориентации

`portrait` и `landscape` — по желанию, хотя бы одна. Внутри `iphone` может быть несколько вариантов
(например, `standard` и `edgeToEdge`): берётся тот, чьи пропорции ближе к экрану.
Макет вписывается в экран целиком и прижимается к низу.

### Поля макета

| Поле | Что это |
| --- | --- |
| `mappingSize` | Размер макета в условных единицах. Все координаты считаются в них. Ширина 390 в портрете примерно равна dp телефона. |
| `assets` | Картинка фона: `resizable` (или `large`, `medium`, `small`). PNG, JPG или PDF. |
| `screens[0].outputFrame` | Окно игры. Можно заменить на `gameScreenFrame`. Если его нет, в портрете игра встаёт над макетом, в альбоме макет рисуется поверх игры. |
| `items` | Кнопки. |
| `items[].frame` | Где кнопка на картинке. |
| `items[].extendedEdges` | Насколько расширить зону касания. Общее значение задаётся в `extendedEdges` макета. |
| `items[].asset.normal` | Необязательная отдельная картинка кнопки поверх фона. |

### Кнопки (`inputs`)

| Значение | Действие |
| --- | --- |
| `a`, `b`, `x`, `y` | кнопки |
| `c`, `z` | только Mega Drive |
| `l`, `r` (`l1`, `r1`) | шифты |
| `start`, `select`, `mode` | служебные |
| `up`, `down`, `left`, `right` | направления |
| `menu` | меню эмулятора |
| `toggleFastForward` | ускорение |

- Крестовина — объект `{"up":"up","down":"down","left":"left","right":"right"}`: палец можно вести по диагонали.
- Обычная кнопка — массив: `["a"]`. Несколько значений нажимаются вместе: `["a","b"]`.
- PC Engine: кнопка «I» — это `a`, кнопка «II» — `b`, «Run» — `start`.
- PICO-8: кнопка «O» — это `b`, кнопка «X» — `a`, «Pause» — `start`.
- Master System и Game Gear: кнопка «1» — это `b`, кнопка «2» — `a`, пауза — `start`.
- Если кнопки `menu` нет, приложение покажет свою в углу.

## Советы

- Кнопки делай не меньше 48×48 единиц и с зазорами от 8.
- Картинку фона рисуй втрое крупнее `mappingSize` (390×844 → 1170×2532).
- Окно игры залей чёрным: картинка вписывается в него с сохранением пропорций.
- Ограничения: архив до 64 МБ, каждый файл внутри до 16 МБ.
- Публикуй только то, что нарисовал сам или на что есть разрешение.

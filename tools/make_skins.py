#!/usr/bin/env python3
"""Рисует собственные скины Emu7en (Soft Glass) в app/src/main/assets/examples/skins.

Нужны Pillow и шрифт Inter (OFL) или DejaVu. Запуск: python3 tools/make_skins.py
"""
import io
import json
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/examples/skins"
SCALE = 3      # пикселей картинки на единицу макета
SUPER = 2      # сглаживание: рисуем крупнее и уменьшаем
UNIT = SCALE * SUPER

FONTS = [
    "/usr/share/fonts/opentype/inter/Inter-SemiBold.otf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]

# код: (тип игры, подпись, соотношение экрана, верх и низ фона, два пятна, акцент кнопок)
SYSTEMS = {
    "gb": ("gb", "GB", 10 / 9, (30, 44, 36), (12, 18, 16), (120, 160, 90), (60, 120, 100), (176, 208, 110)),
    "gbc": ("gbc", "GBC", 10 / 9, (48, 30, 72), (16, 12, 30), (150, 90, 220), (40, 160, 170), (186, 140, 255)),
    "gba": ("gba", "GBA", 3 / 2, (32, 36, 86), (12, 14, 34), (90, 100, 230), (170, 80, 190), (140, 156, 255)),
    "nes": ("nes", "NES", 4 / 3, (46, 40, 44), (16, 14, 16), (190, 60, 66), (110, 110, 130), (240, 96, 96)),
    "snes": ("snes", "SNES", 4 / 3, (54, 50, 74), (18, 17, 28), (140, 120, 210), (100, 130, 200), (180, 166, 240)),
    "md": ("md", "MD", 4 / 3, (24, 28, 40), (8, 9, 14), (40, 90, 200), (180, 40, 60), (96, 140, 255)),
    "sms": ("ms", "SMS", 4 / 3, (52, 26, 30), (16, 10, 12), (210, 60, 60), (90, 50, 110), (255, 112, 100)),
    "gg": ("gg", "GG", 4 / 3, (20, 40, 58), (8, 14, 22), (30, 140, 200), (60, 70, 170), (80, 196, 240)),
    "pce": ("pce", "PC Engine", 4 / 3, (46, 40, 42), (16, 14, 15), (190, 106, 60), (119, 110, 130), (240, 157, 96)),
    "pico8": ("pico8", "PICO-8", 1, (46, 40, 46), (15, 14, 16), (190, 60, 103), (110, 116, 130), (240, 96, 133)),
}

# Надписи B и A, подпись Start; консоли без Select.
FACE_LABELS = {"sms": ("1", "2"), "gg": ("1", "2"), "pce": ("II", "I"), "pico8": ("p8o", "p8x")}
START_LABELS = {"sms": "PAUSE", "pce": "RUN", "pico8": "PAUSE"}
NO_SELECT = ("sms", "gg", "pico8")
# Значки кнопок из шрифта PICO-8 (CC0): такими же игры пишут подсказки.
PICO8_GLYPHS = {
    "p8o": (".XXXXX.", "XX...XX", "XX.X.XX", "XX...XX", ".XXXXX."),
    "p8x": (".XXXXX.", "XX.X.XX", "XXX.XXX", "XX.X.XX", ".XXXXX."),
}


def rect(x, y, w, h):
    return {"x": round(x, 1), "y": round(y, 1), "width": round(w, 1), "height": round(h, 1)}


def circle(inputs, label, cx, cy, d):
    return {"inputs": inputs, "label": label, "frame": rect(cx - d / 2, cy - d / 2, d, d)}


def pill(inputs, label, x, y, w, h=52):
    return {"inputs": inputs, "label": label, "frame": rect(x, y, w, h)}


def dpad(cx, cy, d):
    directions = {name: name for name in ("up", "down", "left", "right")}
    return {"inputs": directions, "label": "dpad", "frame": rect(cx - d / 2, cy - d / 2, d, d)}


def face(code, cx, cy, compact):
    """Правая группа кнопок вокруг точки (cx, cy); compact — узкая боковая колонка."""
    if code == "snes":
        # Расстояние до центра не меньше диаметра: зоны соседних кнопок не пересекаются.
        offset, d = (54, 54) if compact else (58, 58)
        return [circle(["x"], "X", cx, cy - offset, d), circle(["b"], "B", cx, cy + offset, d),
                circle(["y"], "Y", cx - offset, cy, d), circle(["a"], "A", cx + offset, cy, d)]
    if code == "md":
        # Два наклонных ряда с зазорами, как на геймпаде.
        pitch, rise, row, d = (58, 18, 62, 50) if compact else (62, 20, 66, 54)
        buttons = []
        for names, lift in ((("a", "b", "c"), -row / 2), (("x", "y", "z"), row / 2)):
            for i, name in enumerate(names):
                buttons.append(circle([name], name.upper(), cx + (i - 1) * pitch, cy - (i - 1) * rise - lift, d))
        return buttons
    first, second = FACE_LABELS.get(code, ("B", "A"))
    d, dx, dy = (66, 34, 26) if compact else (70, 37, 26)
    return [circle(["b"], first, cx - dx, cy + dy, d), circle(["a"], second, cx + dx, cy - dy, d)]


def portrait(code, aspect):
    width, height = 390, 844
    screen = rect(14, 14, 362, 362 / aspect)
    top = screen["y"] + screen["height"] + 22
    items = []
    if code in ("gba", "snes"):
        items += [pill(["l"], "L", 16, top, 110), pill(["r"], "R", 264, top, 110)]
    items += [circle(["menu"], "menu", 166, top + 26, 52), circle(["toggleFastForward"], "fast", 224, top + 26, 52)]
    if code == "md":
        items += [dpad(90, 616, 150), *face(code, 278, 622, False)]
    else:
        items += [dpad(100, 612, 168)]
        items += face(code, 294 if code == "snes" else 299, 612, False)
    start = START_LABELS.get(code, "START")
    if code in NO_SELECT:
        items.append(pill(["start"], start, 149, 762, 92))
    else:
        select = "MODE" if code == "md" else "SELECT"
        items += [pill(["select"], select, 94, 762, 92), pill(["start"], start, 204, 762, 92)]
    return width, height, screen, items


def landscape(code, aspect):
    width, height = 844, 390
    screen_height = 370 if aspect < 1.2 else 320 if aspect > 1.4 else 342
    screen_width = screen_height * aspect
    screen = rect((width - screen_width) / 2, 10, screen_width, screen_height)
    side = screen["x"]
    left, right = side / 2, width - side / 2
    items = []
    if code in ("gba", "snes"):
        items += [pill(["l"], "L", 12, 14, 92), circle(["menu"], "menu", side - 40, 40, 52),
                  pill(["r"], "R", width - 104, 14, 92), circle(["toggleFastForward"], "fast", width - side + 40, 40, 52)]
    else:
        items += [circle(["menu"], "menu", 40, 40, 52), circle(["toggleFastForward"], "fast", width - 40, 40, 52)]
    items.append(dpad(left, 204, min(160, side - 24)))
    items += face(code, right, 204, True)
    items.append(pill(["start"], START_LABELS.get(code, "START"), right - 46, 326, 92))
    if code not in NO_SELECT:
        items.append(pill(["select"], "MODE" if code == "md" else "SELECT", left - 46, 326, 92))
    return width, height, screen, items


def px(value):
    return int(round(value * UNIT))


def box(frame, grow=0.0):
    return [px(frame["x"] - grow), px(frame["y"] - grow),
            px(frame["x"] + frame["width"] + grow), px(frame["y"] + frame["height"] + grow)]


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def background(size, top, bottom, first, second):
    w, h = size
    column = Image.new("RGB", (1, 256))
    for y in range(256):
        column.putpixel((0, y), mix(top, bottom, y / 255))
    image = column.resize(size, Image.BILINEAR).convert("RGBA")
    # Мягкие цветные пятна считаются в уменьшенном размере: так размытие быстрое.
    small = (w // 16, h // 16)
    for color, cx, cy, radius, alpha in ((first, 0.1, 0.58, 0.6, 120), (second, 0.95, 0.88, 0.7, 110)):
        layer = Image.new("RGBA", small, color + (0,))
        r = radius * min(small)
        ImageDraw.Draw(layer).ellipse(
            [cx * small[0] - r, cy * small[1] - r, cx * small[0] + r, cy * small[1] + r], fill=color + (alpha,))
        layer = layer.filter(ImageFilter.GaussianBlur(r / 2))
        image.alpha_composite(layer.resize(size, Image.BILINEAR))
    return image


def glass(image, mask_of, frame, accent, strength=1.0):
    """Стеклянная деталь: тень, полупрозрачная заливка с бликом и светлая кромка."""
    pad = px(18)
    region = box(frame)
    size = (region[2] - region[0] + pad * 2, region[3] - region[1] + pad * 2)
    origin = (region[0] - pad, region[1] - pad)
    mask = Image.new("L", size, 0)
    mask_of(ImageDraw.Draw(mask), [pad, pad, size[0] - pad, size[1] - pad])

    shadow = Image.new("RGBA", size, (0, 0, 0, 0))
    moved = Image.new("L", size, 0)
    moved.paste(mask, (0, px(5)))
    shadow.putalpha(moved.filter(ImageFilter.GaussianBlur(px(6))).point(lambda v: v * 130 // 255))
    image.alpha_composite(shadow, origin)

    fill = Image.new("RGBA", size)
    draw = ImageDraw.Draw(fill)
    inner = size[1] - pad * 2
    for y in range(size[1]):
        t = min(1.0, max(0.0, (y - pad) / max(1, inner)))
        color = mix(mix(accent, (255, 255, 255), 0.45), accent, t)
        draw.line([(0, y), (size[0], y)], fill=color + (int((120 - 60 * t) * strength),))
    fill.putalpha(Image.composite(fill.getchannel("A"), Image.new("L", size, 0), mask))
    image.alpha_composite(fill, origin)

    edge = Image.new("L", size, 0)
    eroded = mask.filter(ImageFilter.MinFilter(px(1.2) | 1))
    edge.paste(mask, (0, 0))
    edge.paste(0, (0, 0), eroded)
    rim = Image.new("RGBA", size, (255, 255, 255, 0))
    rim.putalpha(edge.point(lambda v: v * 120 // 255))
    image.alpha_composite(rim, origin)


def rounded(radius):
    return lambda draw, area: draw.rounded_rectangle(area, radius=radius, fill=255)


def ellipse(draw, area):
    draw.ellipse(area, fill=255)


def cross(draw, area):
    x0, y0, x1, y1 = area
    arm = (x1 - x0) * 0.34
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    draw.rounded_rectangle([cx - arm / 2, y0, cx + arm / 2, y1], radius=arm * 0.3, fill=255)
    draw.rounded_rectangle([x0, cy - arm / 2, x1, cy + arm / 2], radius=arm * 0.3, fill=255)


def font(size):
    for path in FONTS:
        if Path(path).exists():
            return ImageFont.truetype(path, px(size))
    raise SystemExit("Не найден шрифт: " + ", ".join(FONTS))


def draw_item(image, item, accent):
    frame = item["frame"]
    label = item["label"]
    cx, cy = px(frame["x"] + frame["width"] / 2), px(frame["y"] + frame["height"] / 2)
    white = (255, 255, 255, 235)
    if label == "dpad":
        glass(image, ellipse, frame, mix(accent, (0, 0, 0), 0.55), 0.55)
        inset = frame["width"] * 0.07
        inner = rect(frame["x"] + inset, frame["y"] + inset, frame["width"] - inset * 2, frame["height"] - inset * 2)
        glass(image, cross, inner, accent)
        draw = ImageDraw.Draw(image)
        reach, tip = frame["width"] * 0.32, frame["width"] * 0.045
        for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
            x, y = cx + px(dx * reach), cy + px(dy * reach)
            t = px(tip)
            points = [(x + dx * t, y + dy * t), (x - dx * t + dy * t, y - dy * t + dx * t),
                      (x - dx * t - dy * t, y - dy * t - dx * t)]
            draw.polygon(points, fill=white)
        return
    is_round = frame["width"] == frame["height"]
    shape = ellipse if is_round else rounded(px(frame["height"] / 2))
    small = label in ("menu", "fast")
    glass(image, shape, frame, accent, 0.65 if small else 1.0)
    draw = ImageDraw.Draw(image)
    if label == "menu":
        for dy in (-7, 0, 7):
            draw.rounded_rectangle([cx - px(10), cy + px(dy) - px(1.5), cx + px(10), cy + px(dy) + px(1.5)],
                                   radius=px(1.5), fill=white)
    elif label == "fast":
        for dx in (-8, 4):
            draw.polygon([(cx + px(dx), cy - px(8)), (cx + px(dx + 10), cy), (cx + px(dx), cy + px(8))], fill=white)
    elif label in PICO8_GLYPHS:
        cell = px(5)
        left, top = cx - cell * 7 / 2, cy - cell * 5 / 2
        for row, line in enumerate(PICO8_GLYPHS[label]):
            for column, dot in enumerate(line):
                if dot == "X":
                    x, y = left + column * cell, top + row * cell
                    draw.rectangle([x, y, x + cell - 1, y + cell - 1], fill=white)
    else:
        size = 14 if len(label) > 2 else 24
        draw.text((cx, cy), label, font=font(size), fill=white, anchor="mm")


def render(code, layout):
    _, title, _, top, bottom, first, second, accent = SYSTEMS[code]
    width, height, screen, items = layout
    image = background((px(width), px(height)), top, bottom, first, second)
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle(box(screen, 8), radius=px(20), fill=(0, 0, 0, 255))
    draw.rounded_rectangle(box(screen, 8), radius=px(20), outline=(255, 255, 255, 60), width=px(1))
    if height > width:
        draw.text((px(width / 2), px(822 + 6)), f"Emu7en · {title}", font=font(12),
                  fill=(255, 255, 255, 110), anchor="mm")
    for item in items:
        draw_item(image, item, accent)
    final = image.convert("RGB").resize((width * SCALE, height * SCALE), Image.LANCZOS)
    buffer = io.BytesIO()
    final.save(buffer, "JPEG", quality=88, optimize=True, progressive=False)
    return buffer.getvalue()


def describe(layout, asset):
    width, height, screen, items = layout
    return {
        "assets": {"resizable": asset},
        "mappingSize": {"width": width, "height": height},
        "extendedEdges": {"top": 5, "bottom": 5, "left": 5, "right": 5},
        "screens": [{"outputFrame": screen}],
        "items": [{"inputs": i["inputs"], "frame": i["frame"]} for i in items],
    }


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for code, (game_type, title, aspect, *_) in SYSTEMS.items():
        layouts = {"portrait": portrait(code, aspect), "landscape": landscape(code, aspect)}
        info = {
            "name": f"Emu7en · {title}",
            "identifier": f"com.ai7en.emu7en.skin.{code}",
            "gameTypeIdentifier": f"com.ai7en.emu7en.{game_type}",
            "representations": {"iphone": {"edgeToEdge": {
                name: describe(layout, f"{name}.jpg") for name, layout in layouts.items()
            }}},
        }
        files = {"info.json": json.dumps(info, ensure_ascii=False, indent=1).encode()}
        files.update({f"{name}.jpg": render(code, layout) for name, layout in layouts.items()})
        with zipfile.ZipFile(OUT / f"emu7en-{code}.emuskin", "w") as archive:
            for name, data in files.items():
                entry = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
                entry.compress_type = zipfile.ZIP_DEFLATED
                archive.writestr(entry, data)
        print(code, sum(len(d) for d in files.values()) // 1024, "KB")


if __name__ == "__main__":
    main()

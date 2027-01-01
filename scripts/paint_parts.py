"""Shared pieces for painting the box models: material swatches (block/part/*) and a few surface helpers.

A swatch holds bands 1-4 px thick, one tone per row in the top half and per column in the bottom left, so any small
rod or bar of a model is lit from the top left along its own edges; the bottom right is a 6x6 bevelled cap.
The layout is the one model_kit.boxes.swatch() cuts from.
"""
from __future__ import annotations

from PIL import Image

from paint_electric_group_textures import BRIGHT, DARK_IRON, GRAPHITE, GRIP, PORCELAIN, RUSTY_STEEL
from paint_lime_group_textures import IRON as PLATE, dots, mix, rect
from paint_metals_group_textures import BRASS, LEAD, ZINC
from paint_power_group_textures import DARK_OAK

RGBA = tuple[int, int, int, int]


def tones(palette: dict[str, RGBA], keys: str) -> tuple[RGBA, ...]:
    """glint, light, face, shade, dark"""
    return tuple(palette[key] for key in keys)


MATERIALS: dict[str, tuple[RGBA, ...]] = {
    'copper': tones(BRIGHT, 'whlmd'),
    'brass': ((255, 248, 164, 255), (246, 230, 120, 255), BRASS['l'], BRASS['m'], BRASS['d']),
    'steel': tones(PLATE, '01245'),
    'iron': tones(PLATE, '12345'),
    'dark_iron': tones(DARK_IRON, '12345'),
    'rusty_steel': tones(RUSTY_STEEL, '12345'),
    'graphite': tones(GRAPHITE, 'whlmd'),
    'porcelain': tones(PORCELAIN, 'wabcd'),
    'aluminium': ((252, 254, 255, 255), (232, 238, 244, 255), (208, 216, 226, 255), (172, 182, 196, 255), (130, 140, 156, 255)),
    'lead': ((190, 201, 218, 255), LEAD['h'], LEAD['l'], LEAD['m'], LEAD['d']),
    'zinc': tones(ZINC, 'hstmd'),
    'ebony': ((120, 104, 96, 255), GRIP['i'], (66, 54, 48, 255), GRIP['j'], GRIP['J']),
    'red_paint': ((250, 150, 120, 255), (226, 84, 62, 255), (190, 50, 38, 255), (146, 32, 28, 255), (96, 20, 22, 255)),
    'dark_oak': tones(DARK_OAK, 'abcde'),
    'arc': ((255, 255, 255, 255), (255, 255, 246, 255), (255, 252, 226, 255), (255, 246, 196, 255), (255, 232, 150, 255)),
    'stoneware': ((222, 208, 180, 255), (200, 184, 154, 255), (174, 156, 126, 255), (142, 124, 98, 255), (104, 88, 68, 255)),
    'oil': ((255, 226, 140, 255), (240, 190, 84, 255), (214, 152, 48, 255), (176, 114, 28, 255), (126, 76, 18, 255)),
    'frost': ((255, 255, 255, 255), (238, 248, 255, 255), (214, 234, 248, 255), (178, 208, 232, 255), (138, 176, 208, 255)),
}
# Tone index of each row of a band, by thickness.
BANDS = {1: '1', 2: '13', 3: '024', 4: '0234'}


def swatch(material: str) -> Image.Image:
    look = MATERIALS[material]
    img = Image.new('RGBA', (16, 16), look[2])
    at = 0
    for thick, keys in BANDS.items():
        for i, key in enumerate(keys):
            rect(img, 0, at + i, 15, at + i, look[int(key)])
            rect(img, at + i, 10, at + i, 15, look[int(key)])
        at += thick
    rect(img, 10, 10, 15, 15, look[2])
    rect(img, 10, 10, 15, 10, look[0])
    rect(img, 10, 11, 10, 15, look[1])
    rect(img, 10, 15, 15, 15, look[4])
    rect(img, 15, 11, 15, 15, look[3])
    dots(img, look[1], (12, 12), (13, 11))
    return img


def nozzle() -> Image.Image:
    """Bolted gas flange, 6x6 in the middle of the block face, open in the centre."""
    img = Image.new('RGBA', (16, 16), PLATE['5'])
    bevel(img, 5, 5, 10, 10, PLATE)
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        dots(img, PLATE['0'], (x, y))
    rect(img, 6, 6, 9, 9, PLATE['5'])
    rect(img, 7, 6, 8, 9, PLATE['7'])
    rect(img, 6, 7, 9, 8, PLATE['7'])
    dots(img, PLATE['6'], (8, 9), (9, 8))
    dots(img, PLATE['4'], (6, 6), (9, 6), (6, 9), (9, 9))
    return img


def bevel(img: Image.Image, x0: int, y0: int, x1: int, y1: int, p: dict[str, RGBA], face: str = '3') -> None:
    """Raised plate: lit top and left edges, shaded bottom and right."""
    rect(img, x0, y0, x1, y1, p[face])
    rect(img, x0, y0, x1, y0, p['1'])
    rect(img, x0, y0, x0, y1, p['2'])
    rect(img, x0, y1, x1, y1, p['5'])
    rect(img, x1, y0 + 1, x1, y1, p['4'])


def shade_columns(img: Image.Image, profile: str, dark: RGBA = (20, 16, 18, 255), step: float = 0.11) -> None:
    """Round an upright vessel: darken each column by its digit (2 = untouched, below = lighter)."""
    px = img.load()
    for x, ch in enumerate(profile):
        t = int(ch) - 2
        for y in range(16):
            if px[x, y][3]:
                a = px[x, y][3]
                px[x, y] = (*mix(px[x, y], dark if t > 0 else (255, 255, 255, 255), abs(t) * (step if t > 0 else 0.10))[:3], a)


def shade_rows(img: Image.Image, profile: str, dark: RGBA = (20, 16, 18, 255), step: float = 0.11) -> None:
    px = img.load()
    for y, ch in enumerate(profile):
        t = int(ch) - 2
        for x in range(16):
            if px[x, y][3]:
                a = px[x, y][3]
                px[x, y] = (*mix(px[x, y], dark if t > 0 else (255, 255, 255, 255), abs(t) * (step if t > 0 else 0.10))[:3], a)


def turned(img: Image.Image) -> Image.Image:
    """Transpose: rows become columns, so a horizontal pattern runs down (light stays top left)."""
    return img.transpose(Image.Transpose.TRANSPOSE)


def clear(img: Image.Image, x0: int, y0: int, x1: int, y1: int) -> None:
    rect(img, x0, y0, x1, y1, (0, 0, 0, 0))


# Needle and red mark of the three dials (pixels inside the 4x4 face, 1-4).
NEEDLES = {(0, 0): (((3, 2), (2, 3)), (4, 1)), (6, 0): (((3, 3), (4, 2)), (4, 3)), (0, 6): (((2, 2), (3, 3)), (4, 4))}


def gauge() -> Image.Image:
    """Three little brass pressure gauges, 6x6 each, with different needles."""
    img = Image.new('RGBA', (16, 16), BRASS['m'])
    for (x0, y0), (needle, red) in NEEDLES.items():
        rect(img, x0, y0, x0 + 5, y0 + 5, BRASS['l'])
        rect(img, x0, y0, x0 + 5, y0, BRASS['h'])
        rect(img, x0, y0 + 1, x0, y0 + 5, BRASS['h'])
        rect(img, x0 + 1, y0 + 5, x0 + 5, y0 + 5, BRASS['d'])
        rect(img, x0 + 5, y0 + 1, x0 + 5, y0 + 5, BRASS['m'])
        dots(img, BRASS['d'], (x0, y0), (x0 + 5, y0), (x0, y0 + 5), (x0 + 5, y0 + 5))
        rect(img, x0 + 1, y0 + 1, x0 + 4, y0 + 4, (250, 246, 230, 255))
        dots(img, (96, 90, 92, 255), (x0 + 1, y0 + 2), (x0 + 2, y0 + 1))
        dots(img, (206, 40, 30, 255), (x0 + red[0], y0 + red[1]))
        dots(img, (24, 22, 25, 255), *((x0 + x, y0 + y) for x, y in needle))
    return img


def dial_glass() -> Image.Image:
    img = Image.new('RGBA', (16, 16), (214, 234, 240, 30))
    dots(img, (255, 255, 255, 150), (0, 1), (1, 0))
    dots(img, (255, 255, 255, 90), (0, 2), (2, 0))
    return img


def sight(body: RGBA, glare: RGBA, edge: RGBA) -> Image.Image:
    """Thin upright gauge glass: any 1 px wide slice reads as a tube."""
    img = Image.new('RGBA', (16, 16), body)
    for y in range(16):
        if y % 5 < 2:
            rect(img, 0, y, 15, y, glare)
    rect(img, 0, 15, 15, 15, edge)
    return img


def parts() -> dict[str, Image.Image]:
    return {**{name: swatch(name) for name in MATERIALS}, 'nozzle': nozzle(), 'gauge': gauge(), 'dial_glass': dial_glass(),
            'sight_glass': sight((226, 240, 242, 90), (255, 255, 255, 170), (150, 180, 192, 150)),
            'sight_liquor': sight((96, 160, 196, 215), (150, 200, 226, 225), (52, 104, 150, 235))}

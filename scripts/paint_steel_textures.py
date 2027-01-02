#!/usr/bin/env python3
"""Paint what scripts/generate_x_steel_data.py shows: enamel slip and enamelled tanks, dies, the head of an ingot, and glazes that
fit, craze or flake on test tiles and crocks.

Run:  python scripts/paint_steel_textures.py
"""
from __future__ import annotations

import random

from PIL import Image

from paint_textures import BLOCK, ITEM, K, paint, rows, save

SIDE = 16
CLEAR = (0, 0, 0, 0)
# the net of cracks in a crazed glaze, and the patches where a glaze has sprung off
NET = [(4, 5), (5, 6), (6, 6), (7, 5), (8, 4), (6, 7), (6, 8), (7, 9), (8, 10), (9, 9), (10, 8), (11, 8), (9, 11), (9, 12), (5, 9), (4, 10), (10, 6), (11, 5), (10, 7), (5, 11)]
OFF = [(3, 3), (4, 3), (5, 3), (3, 4), (4, 4), (3, 5), (10, 10), (11, 10), (12, 10), (11, 11), (12, 11), (12, 12), (11, 12), (10, 12), (7, 8), (8, 8), (7, 9), (8, 7)]


# an open coil standing on its end
SPRING = rows(
    "....kkkkkkkk....",
    "...khhlllllmk...",
    "...kkkkkkkddk...",
    "...kddkkkkkkk...",
    "...khhlllllmk...",
    "...kkkkkkkddk...",
    "...kddkkkkkkk...",
    "...khhlllllmk...",
    "...kkkkkkkddk...",
    "...kddkkkkkkk...",
    "...khhlllllmk...",
    "...kkkkkkkddk...",
    "...kddkkkkkkk...",
    "...khhlllllmk...",
    "....kkkkkkkk....",
    "................",
)
SPRUNG = {'k': K, 'h': (232, 236, 240, 255), 'l': (188, 196, 206, 255), 'm': (138, 146, 158, 255), 'd': (84, 92, 106, 255)}


def glaze(fit: int) -> Image.Image:
    """A glassy layer over a test tile; the game gives it the colour of the glaze."""
    img = Image.new('RGBA', (SIDE, SIDE), CLEAR)
    for y in range(4, 12):
        for x in range(4, 12):
            tone = 255 if x + y < 11 else 224 if x + y < 18 else 196
            img.putpixel((x, y), (tone, tone, tone, 205))
    for x, y in ((5, 5), (6, 5), (5, 6)):
        img.putpixel((x, y), (255, 255, 255, 255))
    if fit == 1:
        for x, y in NET:
            if 4 <= x < 12 and 4 <= y < 12:
                img.putpixel((x, y), (60, 48, 40, 230))
    if fit == 2:
        for x, y in OFF + [(x + 1, y) for x, y in OFF]:
            if 4 <= x < 12 and 4 <= y < 12:
                img.putpixel((x, y), CLEAR)
    return img


def spoilt(img: Image.Image, fit: int) -> Image.Image:
    """A glazed crock whose glaze has crazed (1) or flaked (2)."""
    out = img.convert('RGBA').copy()
    for x, y in NET if fit == 1 else [(x + dx, y + 1) for x, y in OFF for dx in (0, 1)]:
        if not (0 <= x < SIDE and 0 <= y < SIDE):
            continue
        r, g, b, a = out.getpixel((x, y))
        if a and r + g + b > 150:
            out.putpixel((x, y), (r // 3, g // 3, b // 3, 255) if fit == 1 else (150, 104, 74, 255))
    return out


def enamel(chipped: bool, top: bool) -> Image.Image:
    rng = random.Random(41 + top)
    img = Image.new('RGBA', (SIDE, SIDE))
    for y in range(SIDE):
        for x in range(SIDE):
            tone = rng.choice((232, 236, 236, 240))
            img.putpixel((x, y), (tone - 4, tone, tone + 4, 255))
    edge = (52, 74, 128, 255)
    if top:
        for i in range(SIDE):
            for x, y in ((i, 0), (i, 15), (0, i), (15, i)):
                img.putpixel((x, y), edge)
        for y in range(5, 11):
            for x in range(5, 11):
                img.putpixel((x, y), edge if x in (5, 10) or y in (5, 10) else (22, 24, 30, 255))
    else:
        for x in range(SIDE):
            img.putpixel((x, 0), edge)
            img.putpixel((x, 1), (84, 108, 164, 255))
            img.putpixel((x, 15), edge)
            img.putpixel((x, 8), (206, 212, 220, 255))
        for y in range(3, 7):
            img.putpixel((3, y), (255, 255, 255, 255))
    if chipped:
        for cx, cy, r in ((4, 11, 2), (11, 5, 2), (13, 13, 1), (7, 3, 1)):
            for y in range(cy - r - 1, cy + r + 2):
                for x in range(cx - r - 1, cx + r + 2):
                    d = abs(x - cx) + abs(y - cy)
                    if 0 <= x < SIDE and 0 <= y < SIDE and d <= r + 1:
                        img.putpixel((x, y), (198, 200, 204, 255) if d == r + 1 else (126, 76, 48, 255) if (x + y) % 3 == 0 else (58, 58, 64, 255))
    return img


def slip() -> Image.Image:
    img = Image.new('RGBA', (SIDE, SIDE), CLEAR)
    bowl = ['', '', '', '', '', '   KKKKKKKKKK', '  KwwwWWWWwwgK', '  KBwwwwwwwgbK', '  KBBggggggbbK', '  KBBBBbbbbbbK', '   KBBBbbbbbK', '    KKBbbbKK', '      KKKK']
    tones = {'K': K, 'w': (226, 232, 238, 255), 'W': (250, 252, 255, 255), 'g': (188, 198, 210, 255), 'B': (168, 116, 78, 255), 'b': (124, 82, 54, 255)}
    for y, row in enumerate(bowl):
        for x, key in enumerate(row):
            if key != ' ':
                img.putpixel((x, y), tones[key])
    return img


def die(sunk: bool) -> Image.Image:
    """A block of steel seen from above: scribed with the outline, or cut out to it."""
    img = Image.new('RGBA', (SIDE, SIDE), CLEAR)
    for y in range(2, 14):
        for x in range(1, 15):
            rim = x in (1, 14) or y in (2, 13)
            tone = 176 if y < 5 else 150 if y < 10 else 122
            img.putpixel((x, y), K if rim else (tone, tone + 3, tone + 8, 255))
    for x in range(2, 14):
        img.putpixel((x, 12), (86, 90, 98, 255))
    shape = [(x, 6) for x in range(4, 12)] + [(3, 7), (12, 7), (3, 8), (12, 8)] + [(x, 9) for x in range(4, 7)] + [(x, 9) for x in range(9, 12)] + [(7, 10), (8, 10)]
    if sunk:
        for y in range(6, 11):
            row = [x for x, at in shape if at == y]
            for x in range(min(row), max(row) + 1):
                img.putpixel((x, y), (40, 42, 50, 255) if y < 8 else (64, 68, 78, 255))
    else:
        for x, y in shape:
            img.putpixel((x, y), (232, 236, 240, 255))
    return img


def head(bar: Image.Image) -> Image.Image:
    """The end of a steel bar with the black pipe in it."""
    out = bar.convert('RGBA').copy()
    solid = [(x, y) for y in range(SIDE) for x in range(SIDE) if out.getpixel((x, y))[3]]
    tip = max(solid, key=lambda p: p[0] - p[1])
    for dx, dy, tone in ((-2, 1, (18, 16, 18)), (-1, 1, (18, 16, 18)), (-2, 2, (18, 16, 18)), (-3, 2, (40, 34, 34)), (-3, 3, (40, 34, 34)), (-4, 3, (74, 62, 56)), (-1, 2, (74, 62, 56))):
        x, y = tip[0] + dx, tip[1] + dy
        if 0 <= x < SIDE and 0 <= y < SIDE and out.getpixel((x, y))[3]:
            out.putpixel((x, y), (*tone, 255))
    return out


def jar_side(fit: int) -> Image.Image:
    """The glazed jar's wall with a net of cracks, or with the glaze off in patches."""
    out = Image.open(BLOCK / 'glazed_jar_side.png').convert('RGBA')
    rng = random.Random(11)
    if fit == 1:
        for x0, y0 in ((2, 1), (7, 3), (12, 2), (4, 8), (10, 9), (14, 11), (1, 13)):
            x, y = x0, y0
            for _ in range(7):
                r, g, b, a = out.getpixel((x % 16, y % 16))
                out.putpixel((x % 16, y % 16), (r // 3, g // 3, b // 3, a))
                x, y = x + rng.choice((-1, 0, 1)), y + rng.choice((0, 1, 1))
    else:
        for cx, cy, w in ((3, 2, 2), (11, 4, 3), (6, 9, 3), (14, 12, 2), (1, 13, 2)):
            for y in range(cy - w, cy + w + 1):
                for x in range(cx - w, cx + w + 1):
                    if abs(x - cx) + abs(y - cy) <= w:
                        tone = rng.choice(((158, 108, 76), (146, 98, 68), (170, 118, 84)))
                        out.putpixel((x % 16, y % 16), (*tone, 255))
    return out


def hot_tops() -> Image.Image:
    """A ring of pale firebrick in an iron band, seen from above and in front."""
    img = Image.new('RGBA', (SIDE, SIDE), CLEAR)
    brick = [(222, 204, 166, 255), (200, 178, 138, 255), (168, 144, 108, 255)]
    for y in range(3, 14):
        for x in range(1, 15):
            d = ((x - 7.5) / 6.6) ** 2 + ((y - 6.5) / 3.6) ** 2
            wall = ((x - 7.5) / 6.6) ** 2 + ((y - 9.5) / 3.6) ** 2
            if d <= 1:
                hole = ((x - 7.5) / 3.6) ** 2 + ((y - 6.5) / 1.8) ** 2
                img.putpixel((x, y), (46, 30, 26, 255) if hole <= 1 else brick[0] if (x + y) % 4 else brick[1])
            elif y > 6 and wall <= 1:
                img.putpixel((x, y), (86, 90, 98, 255) if y == 10 else brick[1] if x % 4 else brick[2])
    solid = {(x, y) for y in range(SIDE) for x in range(SIDE) if img.getpixel((x, y))[3]}
    for x, y in solid:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + dx, y + dy) not in solid and 0 <= x + dx < SIDE and 0 <= y + dy < SIDE:
                img.putpixel((x + dx, y + dy), K)
    return img


def taps() -> Image.Image:
    """A tap with its square shank across a round die in a stock."""
    img = Image.new('RGBA', (SIDE, SIDE), CLEAR)
    steel = [(206, 212, 222, 255), (160, 168, 182, 255), (108, 116, 132, 255)]
    for i in range(1, 15):                                    # the tap, corner to corner
        for w, tone in ((-1, 0), (0, 1), (1, 2)):
            x, y = i + (w > 0), 15 - i + (w < 0)
            if 0 <= x < SIDE and 0 <= y < SIDE:
                img.putpixel((x, y), K if w and i % 2 == 0 and i < 9 else steel[tone])
    for y in range(SIDE):                                     # the die
        for x in range(SIDE):
            d = (x - 10.5) ** 2 + (y - 10.5) ** 2
            if d <= 20:
                img.putpixel((x, y), K if d > 14.5 else steel[0 if x + y < 20 else 1] if d > 3 else CLEAR if d < 1 else K)
    return img


def pipe() -> Image.Image:
    """The gas pipe's sheet in brighter drawn steel."""
    img = Image.open(BLOCK / 'gas_pipe.png').convert('RGBA')
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = img.getpixel((x, y))
            light = (r + g + b) / 3
            img.putpixel((x, y), (min(255, int(light * 0.95 + 18)), min(255, int(light + 24)), min(255, int(light * 1.08 + 34)), a))
    return img


if __name__ == '__main__':
    save(jar_side(1), BLOCK / 'glazed_jar_side_crazed.png')
    save(jar_side(2), BLOCK / 'glazed_jar_side_flaked.png')
    save(hot_tops(), ITEM / 'hot_tops.png')
    save(taps(), ITEM / 'taps_and_dies.png')
    save(paint(SPRUNG, SPRING), ITEM / 'steel_spring.png')
    save(pipe(), BLOCK / 'screwed_pipe.png')
    for fit in range(3):
        save(glaze(fit), ITEM / f'tile/glaze_{fit}.png')
    for name in ('ash', 'lead', 'salt'):
        crock = Image.open(ITEM / f'crock_{name}_glaze.png')
        save(spoilt(crock, 1), ITEM / f'crock_{name}_glaze_crazed.png')
        save(spoilt(crock, 2), ITEM / f'crock_{name}_glaze_flaked.png')
    for chipped in (False, True):
        for top in (False, True):
            save(enamel(chipped, top), BLOCK / f"enamelled_tank_{'top' if top else 'side'}{'_chipped' if chipped else ''}.png")
    save(slip(), ITEM / 'enamel_slip.png')
    save(die(False), ITEM / 'die_blank.png')
    save(die(True), ITEM / 'forging_die.png')
    save(head(Image.open(ITEM / 'steel_bar.png')), ITEM / 'steel_bar_head.png')

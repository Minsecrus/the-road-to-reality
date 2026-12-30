#!/usr/bin/env python3
"""Paint the textures of the metalwork and electricity left over from M4 (scripts/texture_requests/metal_tail.md): the
vacuum pump and its lamps, the cannon, the rail chair and the welded rails.

Run:  python scripts/paint_metal_tail_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_metal_tail.png. Same input, same output.
"""
from __future__ import annotations

import re
from random import Random

from PIL import Image

from paint_gaps_early_textures import draw
from paint_life_textures import outline, ramp, stroke
from paint_lime_group_textures import dots, rect
from paint_m2_textures import atlas, pal
from paint_textures import BLOCK, CLEAR, ITEM, PREVIEW, ROOT, save

RGBA = tuple[int, int, int, int]
REQUESTS = ROOT / 'scripts/texture_requests/metal_tail.md'
BOARD = ((150, 104, 66, 255), (126, 84, 52, 255), (104, 68, 42, 255), (74, 46, 30, 255))
SILVER = ((250, 252, 255, 255), (206, 212, 222, 255), (160, 168, 182, 255), (108, 116, 132, 255))


def full(color: RGBA) -> Image.Image:
    return Image.new('RGBA', (16, 16), color)


# ---------------------------------------------------------------------------
# Vacuum pump
# ---------------------------------------------------------------------------

def pump_board() -> Image.Image:
    """Varnished upright boards."""
    img, rng = full(BOARD[1]), Random('pump board')
    for x in range(16):
        for y in range(16):
            if rng.random() < 0.16:
                rect(img, x, y, x, min(15, y + 2), BOARD[2 if x % 3 else 0])
    for x in (0, 5, 10):
        rect(img, x, 0, x, 15, BOARD[0])
        rect(img, (x - 1) % 16, 0, (x - 1) % 16, 15, BOARD[3])
    rect(img, 0, 0, 15, 0, BOARD[0])
    rect(img, 0, 15, 15, 15, BOARD[3])
    return img


def mercury_glass(level: int) -> Image.Image:
    """Glass above row `level`, mercury below it, lit from the left."""
    img = full((214, 230, 236, 255))
    for x in range(16):
        tone = 0 if x % 6 in (0, 1) else 1 if x % 6 < 4 else 2
        rect(img, x, 0, x, level - 1, ((236, 246, 250, 255), (204, 222, 230, 255), (164, 188, 200, 255))[tone])
        rect(img, x, level, x, 15, SILVER[tone + (0 if x % 6 != 5 else 1)])
    rect(img, 0, level, 15, level, SILVER[0])
    return img


def mercury_top() -> Image.Image:
    img = full(SILVER[1])
    for y in range(16):
        for x in range(16):
            dots(img, SILVER[0 if (x + y) % 7 < 2 else 1 if (x + y) % 7 < 5 else 2], (x, y))
    return img


def fall_tube() -> Image.Image:
    """Beads of mercury with air between them."""
    img = full((214, 230, 236, 255))
    for y in range(16):
        rect(img, 0, y, 15, y, SILVER[0] if y % 3 == 0 else SILVER[2] if y % 3 == 1 else (220, 236, 242, 255))
    return img


def bulb() -> Image.Image:
    img = full((206, 230, 238, 72))
    rect(img, 0, 0, 15, 0, (240, 250, 252, 170))
    for x in (2, 6, 10, 14):
        rect(img, x, 0, x, 15, (244, 252, 254, 150))
    dots(img, (40, 32, 34, 255), (12, 1), (12, 2), (11, 2), (10, 2), (10, 1))
    return img


def filament_pack() -> Image.Image:
    clay = {**ramp((206, 176, 152), (178, 144, 120), (146, 112, 92), (110, 80, 66)), **pal(s=(240, 236, 224), t=(190, 182, 166), b=(48, 42, 42))}
    return draw(clay, '', '', '', '....11122', '..111222223', '.11122222333', '.12222sb2333', '122222bts2334', '12222222b2334', '.2222233333s4',
                '.223333333bt', '..3333344444', '....44444')


def carbon_filament() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    dark, lit, wire = (52, 48, 54, 255), (112, 108, 118, 255), (196, 202, 212, 255)
    stroke(img, dark, (4, 11), (4, 5), (6, 3), (9, 3), (11, 5), (11, 11))
    stroke(img, lit, (4, 9), (4, 5), (6, 3), (8, 3))
    for x in (4, 11):
        rect(img, x, 11, x, 13, wire)
    return outline(img)


def items() -> dict[str, Image.Image]:
    return {'filament_pack': filament_pack(), 'carbon_filament': carbon_filament()}


def blocks() -> dict[str, Image.Image]:
    return {
        'mercury_vacuum_pump_board': pump_board(), 'mercury_vacuum_pump_cistern': mercury_glass(12), 'mercury_vacuum_pump_reservoir': mercury_glass(3),
        'mercury_vacuum_pump_mercury': mercury_top(), 'mercury_vacuum_pump_fall': fall_tube(), 'mercury_vacuum_pump_bulb': bulb(),
    }


def main() -> None:
    painted = {**{f'item/{name}': img for name, img in items().items()}, **{f'block/{name}': img for name, img in blocks().items()}}
    requested = set(re.findall(r'`assets/trtr/textures/([a-z0-9_/]+)\.png`', REQUESTS.read_text(encoding='utf-8')))
    if requested != set(painted):
        raise ValueError(f'request list and script differ: {sorted(requested ^ set(painted))}')
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        folder, _, file = name.partition('/')
        save(img, {'item': ITEM, 'block': BLOCK}[folder] / f'{file}.png')
    save(atlas([(name.partition('/')[2], img) for name, img in painted.items()], scale=8), PREVIEW / 'atlas_metal_tail.png')
    print(f'{len(painted)} metal_tail textures painted')


if __name__ == '__main__':
    main()

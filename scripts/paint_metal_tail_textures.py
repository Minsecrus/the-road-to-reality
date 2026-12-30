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


# ---------------------------------------------------------------------------
# The gun, its shot, rail chairs, welded rails
# ---------------------------------------------------------------------------

IRON = ramp((150, 154, 164), (112, 115, 125), (82, 84, 94), (58, 59, 68), (36, 36, 44))


def gun_iron() -> Image.Image:
    """Cast iron, lit from above, a few sand pits."""
    img, rng = full(IRON['3']), Random('gun iron')
    for y in range(16):
        rect(img, 0, y, 15, y, IRON['33323'[y % 5]])
    for _ in range(26):
        dots(img, IRON[rng.choice('244')], (rng.randrange(16), rng.randrange(16)))
    return img


def gun_muzzle() -> Image.Image:
    """The face of the barrel (columns 5-10, rows 4-8) with the bore in the middle."""
    img = full(IRON['3'])
    rect(img, 5, 4, 10, 4, IRON['1'])
    rect(img, 5, 5, 5, 8, IRON['2'])
    rect(img, 6, 5, 9, 7, IRON['5'])
    rect(img, 7, 5, 8, 7, (14, 13, 17, 255))
    return img


def gun_wood() -> Image.Image:
    img, rng = full((134, 94, 58, 255)), Random('gun wood')
    tones = ((158, 114, 72, 255), (134, 94, 58, 255), (112, 76, 46, 255), (82, 54, 34, 255))
    for y in range(16):
        x = 0
        while x < 16:
            length = rng.randrange(3, 9)
            rect(img, x, y, min(15, x + length), y, tones[1 if rng.random() < 0.55 else rng.choice((0, 2))])
            x += length + 1
    for y in (0, 5, 10):
        rect(img, 0, y, 15, y, tones[0])
        rect(img, 0, (y - 1) % 16, 15, (y - 1) % 16, tones[3])
    return img


def gun_wheel() -> Image.Image:
    """Solid wooden trucks: the two wheels lie at rows 12-15 of the side view."""
    img = gun_wood()
    for x0 in (2, 9):
        rect(img, x0, 11, x0 + 5, 15, (112, 76, 46, 255))
        rect(img, x0, 11, x0 + 4, 11, (158, 114, 72, 255))
        rect(img, x0, 15, x0 + 5, 15, (82, 54, 34, 255))
        rect(img, x0 + 2, 13, x0 + 3, 13, IRON['2'])
        rect(img, x0 + 2, 14, x0 + 3, 14, IRON['4'])
    return img


def welded_rail() -> Image.Image:
    """Sleepers with a chair under each rail; the rails run through without a joint, a weld bead half way."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y in (1, 5, 9, 13):
        rect(img, 0, y, 15, y, (142, 102, 64, 255))
        rect(img, 0, y + 1, 15, y + 1, (100, 68, 42, 255))
        for x in (1, 11):
            rect(img, x, y, x + 3, y + 1, IRON['4'])
    for x in (2, 12):
        rect(img, x, 0, x, 15, (226, 230, 238, 255))
        rect(img, x + 1, 0, x + 1, 15, (150, 156, 170, 255))
        rect(img, x, 7, x + 1, 7, (190, 164, 140, 255))
        dots(img, (120, 98, 84, 255), (x - 1, 7), (x + 2, 7))
    return img


def cannon_casting() -> Image.Image:
    return draw(IRON, '', '', '...........34', '.........33234', '.......3322344', '......33223345', '.....3322334', '....33223345',
                '...3322334', '..33223345', '.332233445', '.32233445', '.4334445', '..44555')


def cannon_barrel() -> Image.Image:
    bright = {**IRON, 'b': (18, 17, 21, 255), 'r': (206, 210, 220, 255)}
    return draw(bright, '', '', '...........rr', '.........23rbbr', '.......22234rbr', '......1222344r', '.....1222334', '....12223345',
                '...12223344', '..212233445', '.2212233445', '.223233445', '..33334455', '.3.44455')


def cannon_ball() -> Image.Image:
    return draw(IRON, '', '', '', '.....2222', '...22112233', '..2211222334', '..2112223334', '.221222233344', '.222222333344', '.322223333445',
                '.332333333445', '..33333334455'[:12], '..4333334455', '...44444555', '.....4555')


def rail_chair() -> Image.Image:
    return draw({**IRON, 'h': (24, 22, 28, 255)}, '', '', '', '..112....112', '..123....123', '..1233..2233', '..1233..2234', '..12233.2234', '..1222332334',
                '.112222222334', '11h222222223h34', '2222222222223344', '3333333333333445'[:16], '.44444444444455')


def items() -> dict[str, Image.Image]:
    return {'filament_pack': filament_pack(), 'carbon_filament': carbon_filament(), 'cannon_casting': cannon_casting(), 'cannon_barrel': cannon_barrel(),
            'cannon_ball': cannon_ball(), 'rail_chair': rail_chair()}


def blocks() -> dict[str, Image.Image]:
    return {
        'mercury_vacuum_pump_board': pump_board(), 'mercury_vacuum_pump_cistern': mercury_glass(12), 'mercury_vacuum_pump_reservoir': mercury_glass(3),
        'mercury_vacuum_pump_mercury': mercury_top(), 'mercury_vacuum_pump_fall': fall_tube(), 'mercury_vacuum_pump_bulb': bulb(),
        'gun_carriage_iron': gun_iron(), 'gun_carriage_muzzle': gun_muzzle(), 'gun_carriage_wood': gun_wood(), 'gun_carriage_wheel': gun_wheel(),
        'welded_rail': welded_rail(),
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

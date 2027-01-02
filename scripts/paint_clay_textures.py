#!/usr/bin/env python3
"""Paint the items of scripts/generate_x_clay_data.py: test tiles (a grey body the game tints, its outline and cracks, its pores)
and the tool shapes of the wooden pattern, which are the copper tool heads turned to wood.

Run:  python scripts/paint_clay_textures.py
"""
from __future__ import annotations

import random

from PIL import Image

from paint_textures import ITEM, K, save

SIDE = 16
SHADE = [(232, 232, 232), (214, 214, 214), (196, 196, 196)]
# the cracks of each grade, as (x, y) on the tile face
HAIR = [(6, 4), (6, 5), (7, 6), (7, 7)]
OPEN = HAIR + [(8, 8), (8, 9), (9, 10), (9, 11), (10, 7), (11, 6), (11, 5)]
WOOD = [(70, 48, 26), (122, 88, 50), (164, 124, 74), (196, 156, 100), (222, 188, 132)]


def face(x: int, y: int) -> bool:
    return 3 <= x <= 12 and 3 <= y <= 12


def gone(x: int, y: int) -> bool:
    """What has parted in a tile that fell to pieces: two gaps right across it."""
    return y - 3 == (x - 3) // 2 + 2 or (y > 7 and x == 9 - (y - 8) // 2)


def body(crack: int) -> Image.Image:
    img = Image.new('RGBA', (SIDE, SIDE), (0, 0, 0, 0))
    for y in range(SIDE):
        for x in range(SIDE):
            if face(x, y) and not (crack == 3 and gone(x, y)):
                tone = SHADE[0 if x + y < 11 else 1 if x + y < 20 else 2]
                img.putpixel((x, y), (*tone, 255))
    return img


def edge(crack: int) -> Image.Image:
    img = Image.new('RGBA', (SIDE, SIDE), (0, 0, 0, 0))
    solid = {(x, y) for y in range(SIDE) for x in range(SIDE) if face(x, y) and not (crack == 3 and gone(x, y))}
    for x, y in solid:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + dx, y + dy) not in solid:
                img.putpixel((x + dx, y + dy), K)
    for x in (5, 10):                                  # the two scratches whose distance was measured while the tile was wet
        img.putpixel((x, 3), (90, 70, 56, 255))
    for x, y in {1: HAIR, 2: OPEN}.get(crack, []):
        img.putpixel((x, y), (58, 40, 30, 255))
    return img


def pores(grade: int) -> Image.Image:
    img = Image.new('RGBA', (SIDE, SIDE), (0, 0, 0, 0))
    cells = [(x, y) for y in range(4, 12) for x in range(4, 12)]
    for x, y in random.Random(7).sample(cells, {1: 5, 2: 14}[grade]):
        img.putpixel((x, y), (60, 42, 32, 150 if grade == 1 else 200))
    return img


def wooden(head: Image.Image) -> Image.Image:
    img = head.convert('RGBA')
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = img.getpixel((x, y))
            if a == 0:
                continue
            light = (0.3 * r + 0.59 * g + 0.11 * b) / 255
            img.putpixel((x, y), (*WOOD[min(4, int(light * 6))], a) if light > 0.12 else K)
    return img


def raw_brick() -> Image.Image:
    """An unfired rectangular tempered clay brick, damp grey-brown with sand specks."""
    img = Image.new('RGBA', (SIDE, SIDE), (0, 0, 0, 0))
    pal = {'a': (184, 152, 126, 255), 'b': (158, 128, 104, 255), 'c': (130, 104, 84, 255),
           'd': (102, 80, 64, 255), 's': (212, 198, 168, 255), 'k': K}
    rows = (
        '................',
        '................',
        '................',
        '....kkkkkkkk....',
        '..kkaaaaaabakk..',
        '.kaaaasaaabbbbk.',
        '.kabbabbbbbbcck.',
        '.kbbbbbbsbbccck.',
        '.kccbbccccccddk.',
        '.kccccscccddddk.',
        '.kccddddddddddk.',
        '..kkddddddddkk..',
        '....kkkkkkkk....',
        '................',
        '................',
        '................',
    )
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), pal[ch])
    return img


def brick_mold(large: bool, filled: bool) -> Image.Image:
    """Gang brick mold: wooden 4-cavity (2x2) or iron-bound 6-cavity (3x2), empty or packed with wet clay."""
    img = Image.new('RGBA', (SIDE, SIDE), (0, 0, 0, 0))
    w1, w2, w3 = (196, 154, 98, 255), (156, 118, 70, 255), (112, 80, 44, 255)
    m1, m2 = (168, 174, 182, 255), (102, 108, 116, 255)
    c1, c2, c3 = (176, 146, 120, 255), (148, 120, 98, 255), (118, 94, 76, 255)
    x0, x1 = (1, 14) if large else (2, 13)
    y0, y1 = (3, 12) if large else (3, 12)
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            border = x in (x0, x1) or y in (y0, y1)
            div_y = y == 7 or y == 8
            div_x = (x in (5, 10)) if large else (x in (7, 8))
            if border:
                if large and ((x in (x0, x1) and y in (y0, y0 + 1, y1 - 1, y1)) or (y in (y0, y1) and x in (x0 + 1, x1 - 1))):
                    col = m1 if y == y0 else m2
                else:
                    col = w1 if y == y0 or x == x0 else w3
                img.putpixel((x, y), col)
            elif div_x or div_y:
                img.putpixel((x, y), w2 if (x + y) % 2 == 0 else w3)
            elif filled:
                img.putpixel((x, y), c1 if y in (y0 + 1, 9) else c2 if (x + y) % 3 else c3)
    # Outline around non-empty frame
    solid = {(x, y) for y in range(SIDE) for x in range(SIDE) if img.getpixel((x, y))[3] > 0}
    for x, y in list(solid):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if 0 <= nx < SIDE and 0 <= ny < SIDE and (nx, ny) not in solid:
                if not filled and (x0 < nx < x1 and y0 < ny < y1):
                    continue
                img.putpixel((nx, ny), K)
    return img


if __name__ == '__main__':
    for grade in range(4):
        save(body(grade), ITEM / f'tile/body_{grade}.png')
        save(edge(grade), ITEM / f'tile/edge_{grade}.png')
    for grade in (1, 2):
        save(pores(grade), ITEM / f'tile/pores_{grade}.png')
    for tool in ('pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'sword', 'plate'):
        save(wooden(Image.open(ITEM / f'copper_{tool}_head.png')), ITEM / f'wooden_pattern_{tool}.png')
    save(wooden(Image.open(ITEM / 'tin_ingot.png')), ITEM / 'wooden_pattern_ingot.png')
    save(raw_brick(), ITEM / 'raw_brick.png')
    save(brick_mold(False, False), ITEM / 'brick_mold.png')
    save(brick_mold(False, True), ITEM / 'brick_mold_filled.png')
    save(brick_mold(True, False), ITEM / 'large_brick_mold.png')
    save(brick_mold(True, True), ITEM / 'large_brick_mold_filled.png')

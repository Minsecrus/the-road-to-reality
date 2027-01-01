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


if __name__ == '__main__':
    for grade in range(4):
        save(body(grade), ITEM / f'tile/body_{grade}.png')
        save(edge(grade), ITEM / f'tile/edge_{grade}.png')
    for grade in (1, 2):
        save(pores(grade), ITEM / f'tile/pores_{grade}.png')
    for tool in ('pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'sword', 'plate'):
        save(wooden(Image.open(ITEM / f'copper_{tool}_head.png')), ITEM / f'wooden_pattern_{tool}.png')
    save(wooden(Image.open(ITEM / 'tin_ingot.png')), ITEM / 'wooden_pattern_ingot.png')

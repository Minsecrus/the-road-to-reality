#!/usr/bin/env python3
"""Paint the textures of the overhead power lines (com.trtr.grid): poles, lattice steel, the oil circuit breaker, wire coils.

Run:  python scripts/paint_lines_textures.py
Writes 16x16 PNGs and the preview scripts/_texture_inspect/atlas_lines.png. The coils are grey bodies tinted by their metal
(item/tint/) under an untinted outline with the rope ties.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_electric_group_textures import GREEN_IRON, plate, rivets
from paint_lime_group_textures import rect
from paint_m2_textures import pal
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, save

TAR = pal(a=(116, 92, 70), b=(94, 72, 54), c=(76, 57, 43), d=(60, 44, 34), e=(42, 31, 25))
ARM = pal(a=(170, 152, 126), b=(148, 129, 104), c=(124, 106, 84), d=(98, 82, 64), e=(70, 58, 46))
ZINC = pal(a=(214, 222, 228), b=(186, 196, 206), c=(162, 173, 185), d=(136, 147, 160), e=(104, 114, 128), f=(74, 82, 96))
GREY = pal(w=(255, 255, 255), a=(232, 232, 232), b=(204, 204, 204), c=(168, 168, 168), d=(126, 126, 126), e=(88, 88, 88))
TIE = pal(a=(214, 178, 112), b=(166, 124, 70))


def pole() -> Image.Image:
    """Creosoted spruce: dark, with long drying cracks."""
    rng = Random('utility pole')
    img = Image.new('RGBA', (16, 16))
    tones = [TAR[k] for k in 'bccbdcbbcddcbccd']
    for x in range(16):
        for y in range(16):
            tone = tones[x]
            if rng.random() < 0.16:
                tone = TAR[rng.choice('abcd')]
            img.putpixel((x, y), tone)
    for x, y0, y1 in ((3, 2, 11), (9, 7, 15), (13, 0, 5), (6, 12, 16)):
        for y in range(y0, y1):
            img.putpixel((x, y), TAR['e'])
            img.putpixel((x - 1, y), TAR['a'])
    return img


def pole_top() -> Image.Image:
    img = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            ring = math.hypot(x - 7.5, y - 7.8)
            img.putpixel((x, y), TAR['e'] if ring > 7.6 else ARM['cbdb'[int(ring * 1.1) % 4]])
    for i in range(6):  # the check that opens as the butt dries
        img.putpixel((8 + i, 7 - i // 2), TAR['e'])
    return img


def crossarm() -> Image.Image:
    rng = Random('crossarm')
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        base = 'abbcbbdbcabbcbde'[y]
        run = 0
        for x in range(16):
            if run == 0:
                run, tone = rng.randrange(3, 9), base if rng.random() < 0.7 else rng.choice('abcd')
            img.putpixel((x, y), ARM[tone])
            run -= 1
    for x, y in ((4, 5), (11, 12)):  # bolt heads with a rust stain under them
        rect(img, x, y, x + 1, y + 1, ZINC['e'])
        img.putpixel((x, y), ZINC['b'])
        img.putpixel((x, y + 2), (132, 82, 52, 255))
    return img


def galvanised() -> Image.Image:
    """Hot-dip zinc: flat grey broken by spangle."""
    rng = Random('spangle')
    seeds = [(rng.uniform(0, 16), rng.uniform(0, 16), rng.choice('bbccccd')) for _ in range(16)]
    img = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            def far(seed):
                dx, dy = abs(x - seed[0]), abs(y - seed[1])
                return math.hypot(min(dx, 16 - dx), min(dy, 16 - dy))
            near = min(seeds, key=far)
            img.putpixel((x, y), ZINC[near[2]] if rng.random() > 0.06 else ZINC['a'])
    return img


def bars(*lines) -> Image.Image:
    """Angle-iron members on a clear ground: each two pixels wide, lit above."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for (x0, y0), (x1, y1) in lines:
        steps = max(abs(x1 - x0), abs(y1 - y0))
        for i in range(steps + 1):
            x, y = round(x0 + (x1 - x0) * i / steps), round(y0 + (y1 - y0) * i / steps)
            for dy, tone in ((0, 'b'), (1, 'e')):
                if 0 <= x < 16 and 0 <= y + dy < 16:
                    img.putpixel((x, y + dy), ZINC[tone])
    return img


def lattice() -> Image.Image:
    img = bars(((0, 0), (15, 15)), ((0, 15), (15, 0)), ((0, 0), (15, 0)))
    rect(img, 6, 6, 9, 9, ZINC['c'])  # gusset plate where the braces cross
    rect(img, 6, 6, 9, 6, ZINC['a'])
    rect(img, 6, 9, 9, 9, ZINC['f'])
    img.putpixel((7, 7), ZINC['f'])
    img.putpixel((8, 8), ZINC['f'])
    return img


def truss() -> Image.Image:
    """The arm of the tower, drawn four pixels high: bracing in a zigzag."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for band in range(4):
        for x in range(16):
            y = band * 4 + [3, 2, 1, 0, 0, 1, 2, 3][x % 8]
            img.putpixel((x, y), ZINC['b' if x % 8 < 4 else 'd'])
    return img


def breaker_side() -> Image.Image:
    img = plate(GREEN_IRON, 'oil breaker')
    rivets(img, GREEN_IRON, (2, 2), (7, 2), (12, 2), (2, 12), (7, 12), (12, 12))
    rect(img, 1, 6, 14, 6, GREEN_IRON['4'])  # welded seam
    rect(img, 1, 5, 14, 5, GREEN_IRON['1'])
    return img


def breaker_front() -> Image.Image:
    img = breaker_side()
    rect(img, 2, 7, 6, 10, (206, 170, 84, 255))  # brass plate
    rect(img, 2, 10, 6, 10, (138, 104, 44, 255))
    for x in (3, 5):
        img.putpixel((x, 8), (88, 62, 26, 255))
    rect(img, 11, 4, 13, 12, GREEN_IRON['6'])  # oil glass
    rect(img, 12, 5, 12, 11, (222, 186, 92, 255))
    rect(img, 12, 5, 12, 6, (196, 220, 224, 255))
    return img


# ---- coils of conductor: a flat ring of turns seen a little from above, two rope ties, the free end sticking out

def coil(cored: bool) -> tuple[Image.Image, Image.Image]:
    body, line = Image.new('RGBA', (16, 16), CLEAR), Image.new('RGBA', (16, 16), CLEAR)
    inside = set()
    for x in range(16):
        for y in range(16):
            dx, dy = (x - 7.5) / 7, (y - 7.4) / 6.4
            ring = math.hypot(dx, dy)
            if 0.40 <= ring <= 1:
                turn = int((ring - 0.40) / 0.6 * 5)
                shade = 'cadbe'[turn] if dx + dy < 0.35 else 'dbece'[turn]
                if dx + dy < -0.75:
                    shade = {'c': 'b', 'a': 'w', 'd': 'c', 'b': 'a', 'e': 'd'}[shade]
                body.putpixel((x, y), GREY[shade])
                inside.add((x, y))
    end = [(12, 13), (13, 13), (14, 14)] if cored else [(12, 13), (13, 13), (14, 13)]
    for x, y in end:
        body.putpixel((x, y), GREY['a'])
        inside.add((x, y))
    for x, y in inside:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            at = (x + dx, y + dy)
            if at not in inside and 0 <= at[0] < 16 and 0 <= at[1] < 16:
                line.putpixel(at, K)
    for x, y0, y1 in ((3, 4, 7), (11, 3, 6)):
        for y in range(y0, y1):
            line.putpixel((x, y), TIE['a'])
            line.putpixel((x + 1, y), TIE['b'])
    if cored:  # the steel strand shows where the aluminium is cut back
        line.putpixel((14, 14), (70, 74, 84, 255))
        line.putpixel((15, 14), (112, 118, 130, 255))
        line.putpixel((15, 15), K)
        for x, y in ((7, 1), (8, 1), (7, 13), (8, 13)):  # a painted band tells the drum apart
            line.putpixel((x, y), (178, 48, 42, 255))
    return body, line


def main() -> None:
    blocks = {'utility_pole': pole(), 'utility_pole_top': pole_top(), 'crossarm_timber': crossarm(), 'galvanised_steel': galvanised(),
              'lattice_bracing': lattice(), 'lattice_truss': truss(), 'crossarm_brace': bars(((0, 15), (15, 0))),
              'oil_circuit_breaker_side': breaker_side(), 'oil_circuit_breaker_front': breaker_front()}
    items = {}
    for name, cored in (('conductor_coil', False), ('steel_cored_coil', True)):
        items[f'tint/{name}'], items[f'tint/{name}_outline'] = coil(cored)
    for name, img in blocks.items():
        save(img, BLOCK / f'{name}.png')
    for name, img in items.items():
        save(img, ITEM / f'{name}.png')
    sheets = list(blocks.items()) + [(name, Image.alpha_composite(items[f'tint/{name}'], items[f'tint/{name}_outline'])) for name in ('conductor_coil', 'steel_cored_coil')]
    atlas = Image.new('RGBA', (6 * 136, (len(sheets) + 5) // 6 * 136), (120, 140, 160, 255))
    for index, (_, img) in enumerate(sheets):
        atlas.alpha_composite(img.resize((128, 128), Image.NEAREST), (index % 6 * 136, index // 6 * 136))
    PREVIEW.mkdir(parents=True, exist_ok=True)
    atlas.save(PREVIEW / 'atlas_lines.png')


if __name__ == '__main__':
    main()

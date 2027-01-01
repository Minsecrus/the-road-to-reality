#!/usr/bin/env python3
"""Paint what generate_x_life_grown_data.py asks for (docs/020): the heating pipe and its fins, the meal in a bolting chest,
the three siftings of flour, and the grey crust of an over-tapped spruce or jungle face.

Run:  python scripts/paint_grown_textures.py
16x16 RGBA, deterministic. The siftings and the dry faces are drawn from the existing flour and tapped-log sprites, so
they stay in the same hand.
"""

from __future__ import annotations

import random

from PIL import Image

from paint_textures import BLOCK, ITEM, save


def recolour(source: Image.Image, shade) -> Image.Image:
    """shade(luminance 0..255, x, y) -> (r, g, b) for every opaque, non-outline pixel; the outline stays."""
    out = source.copy()
    for y in range(16):
        for x in range(16):
            r, g, b, a = source.getpixel((x, y))
            if a == 0 or r + g + b < 30:
                continue
            out.putpixel((x, y), (*shade((r + g + b) / 3, x, y), a))
    return out


def scale(colour, lum, top=248):
    return tuple(max(0, min(255, round(c * (0.55 + 0.45 * lum / top)))) for c in colour)


flour = Image.open(ITEM / 'flour.png').convert('RGBA')
rng = random.Random('siftings')
save(recolour(flour, lambda lum, x, y: scale((250, 248, 240), lum)), ITEM / 'white_flour.png')
specks = {(x, y) for x in range(16) for y in range(16) if rng.random() < 0.18}
save(recolour(flour, lambda lum, x, y: scale((150, 122, 80) if (x, y) in specks else (222, 204, 162), lum)), ITEM / 'middlings.png')
flakes = {(x, y) for x in range(16) for y in range(16) if rng.random() < 0.35}
save(recolour(flour, lambda lum, x, y: scale((196, 140, 80) if (x, y) in flakes else (160, 104, 56), lum)), ITEM / 'bran.png')

# Meal heaped in the chest: off-white with darker flecks of husk.
meal = Image.new('RGBA', (16, 16))
rng = random.Random('meal')
for y in range(16):
    for x in range(16):
        base = (226, 214, 184) if rng.random() > 0.12 else (172, 142, 96)
        lift = rng.randint(-10, 10)
        meal.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in base), 255))
save(meal, BLOCK / 'bolter_meal.png')

# Cast iron: dark grey, a lighter seam where the light falls, a few spots of rust.
IRON = [(58, 58, 62), (72, 72, 76), (88, 88, 92), (104, 103, 106)]
rng = random.Random('heating pipe')
pipe = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        shade = IRON[min(3, max(0, 1 + (1 if x in (6, 7) else 0) - (1 if x in (9, 10) else 0) + rng.choice((0, 0, 0, -1, 1))))]
        if rng.random() < 0.04:
            shade = (118, 72, 44)
        pipe.putpixel((x, y), (*shade, 255))
save(pipe, BLOCK / 'heating_pipe.png')
fin = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        edge = x in (0, 15) or y in (0, 15)
        ring = abs(x - 7.5) < 3 and abs(y - 7.5) < 3
        shade = IRON[3] if edge else IRON[0] if ring else IRON[2 if (x + y) % 5 else 1]
        fin.putpixel((x, y), (*shade, 255))
save(fin, BLOCK / 'heating_pipe_fin.png')


def dry_face(name: str, cut_from: int, crust) -> None:
    """The wet cut of a tapped face crusted over: the bright pixels of the cut turn grey-white, with a crack down it."""
    source = Image.open(BLOCK / f'{name}.png').convert('RGBA')
    out = source.copy()
    rng = random.Random(name + ' dry')
    for y in range(16):
        for x in range(16):
            r, g, b, a = source.getpixel((x, y))
            lum = (r + g + b) / 3
            if lum < cut_from:
                continue
            tone = crust[0] if rng.random() > 0.25 else crust[1]
            out.putpixel((x, y), (*tone, a))
    save(out, BLOCK / f'{name}_dry.png')


dry_face('tapped_spruce_log', 120, ((176, 172, 160), (140, 134, 122)))
dry_face('tapped_jungle_log', 160, ((168, 164, 150), (126, 120, 106)))


# ---- the brewing crock and what comes out of it
def noise(seed: str, base, spread=10, specks=None, speck=None, clear=False) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            colour = speck if specks and rng.random() < specks else base
            lift = rng.randint(-spread, spread)
            img.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in colour), 255))
    return img


save(noise('crock side', (150, 92, 58), 8, 0.05, (120, 70, 42)), BLOCK / 'brewing_crock_side.png')
save(noise('crock inner', (96, 58, 36), 6), BLOCK / 'brewing_crock_inner.png')
TOPS = {'water': ((70, 110, 160), None), 'mash': ((170, 132, 70), (120, 90, 44)), 'ale': ((214, 186, 120), (240, 228, 196)),
        'vinegar': ((196, 170, 96), (220, 210, 180)), 'milk': ((236, 234, 224), None), 'cheese': ((232, 206, 110), (210, 180, 80)),
        'rot': ((120, 130, 96), (70, 86, 60))}
for name, (base, speck) in TOPS.items():
    save(noise('crock ' + name, base, 8, 0.25 if speck else None, speck), BLOCK / f'brewing_crock_{name}.png')
bubbles = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
rng = random.Random('bubbles')
for _ in range(14):
    x, y = rng.randrange(1, 15), rng.randrange(1, 15)
    bubbles.putpixel((x, y), (250, 246, 230, 230))
    bubbles.putpixel((x + 1 if x < 15 else x, y), (220, 214, 196, 180))
save(bubbles, BLOCK / 'brewing_crock_bubbles.png')

oil = Image.open(ITEM / 'plant_oil.png').convert('RGBA')
save(recolour(oil, lambda lum, x, y: scale((206, 140, 50), lum)), ITEM / 'ale.png')
save(recolour(oil, lambda lum, x, y: scale((214, 196, 150), lum)), ITEM / 'vinegar.png')
save(recolour(oil, lambda lum, x, y: scale((214, 222, 170), lum)), ITEM / 'whey.png')
save(recolour(flour, lambda lum, x, y: scale((222, 196, 140), lum)), ITEM / 'yeast.png')
husk = {(x, y) for x in range(16) for y in range(16) if random.Random('draff').random() < 0.0} | {(x, y) for x in range(16) for y in range(16) if (x * 7 + y * 3) % 5 == 0}
save(recolour(flour, lambda lum, x, y: scale((150, 104, 60) if (x, y) in husk else (112, 76, 44), lum)), ITEM / 'spent_grain.png')

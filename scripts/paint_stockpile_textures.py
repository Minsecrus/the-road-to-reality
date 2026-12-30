#!/usr/bin/env python3
"""Paint the textures of the bulk pile (scripts/texture_requests/stockpile.md).

Run:  python scripts/paint_stockpile_textures.py
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/block and a preview sheet (tiled 3x3, plain and
tinted) at scripts/_texture_inspect/atlas_stockpile.png. The three pile textures are grey: the block colour handler
multiplies them by the colour of the goods, so their lightest tone is near white.
"""
from __future__ import annotations

from random import Random

from PIL import Image, ImageChops

from paint_ironworks_textures import COAL_LAYOUT, COAL_LUMPS, HOT, stamp
from paint_m2_textures import pal
from paint_textures import BLOCK, CLEAR, PREVIEW, save

GREY = pal(_5=(255, 255, 255), _1=(236, 236, 236), _2=(208, 208, 208), _3=(174, 174, 174), _4=(136, 136, 136), _0=(92, 92, 92))
GRAINS = {'a': ('51', '23'), 'b': ('512', '134'), 'c': ('12', '34'), 'd': ('.1', '23', '4.'), 'e': ('1',), 'f': ('11', '23', '34')}


def lumps() -> Image.Image:
    img = Image.new('RGBA', (16, 16), GREY['0'])
    for lump, x, y in COAL_LAYOUT:
        stamp(img, GREY, COAL_LUMPS[lump], x, y)
    return img


def grains() -> Image.Image:
    """Broken grains on a jittered grid, so that none lines up with the next and the tile closes on itself."""
    rng = Random('grains')
    img = Image.new('RGBA', (16, 16), GREY['4'])
    for row in range(6):
        for column in range(5):
            x = column * 3.2 + (row % 2) * 1.6 + rng.uniform(-0.6, 0.6)
            y = row * 2.67 + rng.uniform(-0.5, 0.5)
            stamp(img, GREY, GRAINS[rng.choice('abcdf')], round(x) % 16, round(y) % 16)
    for _ in range(9):
        img.putpixel((rng.randrange(16), rng.randrange(16)), GREY['0'])
    return img


def powder() -> Image.Image:
    """Ripples left by powder that slid: light on the upper side of each, shade below, a few loose specks."""
    import math
    rng = Random('powder')
    img = Image.new('RGBA', (16, 16), GREY['1'])
    for x in range(16):
        for y in range(16):
            wave = math.sin(2 * math.pi * (y / 8 + 0.18 * math.sin(2 * math.pi * x / 16)))
            value = wave + rng.uniform(-0.55, 0.55)
            img.putpixel((x, y), GREY['5' if value > 1.0 else '1' if value > -0.35 else '2' if value > -1.2 else '3'])
    return img


def fire() -> Image.Image:
    """Embers in the gaps of `lumps`, dying away towards the edges; everything else clear."""
    base = lumps()
    gaps = {(x, y) for x in range(16) for y in range(16) if base.getpixel((x, y)) == GREY['0']}
    img = Image.new('RGBA', (16, 16), CLEAR)
    for x, y in gaps:
        near = sum(((x + dx) % 16, (y + dy) % 16) in gaps for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        img.putpixel((x, y), HOT['o' if near >= 3 else 'R' if near == 2 else 'r'])
    for x, y in gaps:
        for at in (((x + 1) % 16, y), (x, (y + 1) % 16)):
            if at not in gaps and base.getpixel(at) == GREY['4']:
                img.putpixel(at, HOT['r'])
    return img


def preview(painted: dict[str, Image.Image]) -> Image.Image:
    tints = [(255, 255, 255), (0x33, 0x33, 0x3A), (0xF2, 0xF0, 0xE8), (0x3F, 0xA7, 0x77), (0xE8, 0xD4, 0x4A)]
    scale, side = 4, 48 * 4
    sheet = Image.new('RGBA', (side * len(tints), side * len(painted)), (90, 90, 100, 255))
    for row, img in enumerate(painted.values()):
        for column, tint in enumerate(tints):
            shown = ImageChops.multiply(img, Image.new('RGBA', (16, 16), (*tint, 255)))
            tiled = Image.new('RGBA', (48, 48), CLEAR)
            for i in range(9):
                tiled.paste(shown, (i % 3 * 16, i // 3 * 16))
            tiled = tiled.resize((side, side), Image.NEAREST)
            sheet.paste(tiled, (column * side, row * side), tiled)
    return sheet


def main() -> None:
    painted = {'bulk_pile_lumps': lumps(), 'bulk_pile_grains': grains(), 'bulk_pile_powder': powder(), 'bulk_pile_fire': fire()}
    for name, img in painted.items():
        save(img, BLOCK / f'{name}.png')
    save(preview(painted), PREVIEW / 'atlas_stockpile.png')
    print(f'{len(painted)} stockpile textures painted')


if __name__ == '__main__':
    main()

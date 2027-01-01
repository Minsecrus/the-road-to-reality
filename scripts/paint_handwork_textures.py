#!/usr/bin/env python3
"""Paint the block textures of the early workplaces (scripts/generate_x_handwork_data.py): the two sides of the scraping
job, the mesh of the sieve and the silt washing out of it, the chips where ore is broken on a rock.

Run:  python scripts/paint_handwork_textures.py
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/block/handwork.
"""
from __future__ import annotations

from random import Random

from PIL import Image

from paint_m2_textures import pal
from paint_textures import BLOCK, CLEAR, save

FLESH = pal(a=(238, 214, 178), b=(216, 158, 134), c=(194, 124, 106), d=(162, 82, 72), e=(124, 56, 52))
CLEAN = pal(a=(252, 244, 222), b=(238, 224, 192), c=(220, 200, 162), d=(206, 184, 146))
MESH = pal(a=(232, 216, 138), b=(186, 166, 88), c=(128, 110, 54))
SILT = pal(a=(160, 130, 92), b=(128, 100, 68), c=(98, 74, 50), d=(74, 56, 40))
CHIP = pal(a=(178, 176, 170), b=(140, 138, 134), c=(104, 102, 100))


def patches(img: Image.Image, rng: Random, colour, count: int, long: int, high: int) -> None:
    """Ragged streaks lying across the hide; the sheet closes on itself."""
    for _ in range(count):
        x, y, width = rng.randrange(16), rng.randrange(16), rng.randint(long // 2, long)
        for row in range(rng.randint(1, high)):
            for dx in range(rng.randint(0, 1), width - rng.randint(0, 1)):
                img.putpixel(((x + dx + row) % 16, (y + row) % 16), colour)


def flesh() -> Image.Image:
    """The flesh side of a raw hide: pink membrane with shreds of red meat and lumps of yellow fat left on it."""
    rng = Random('flesh side')
    img = Image.new('RGBA', (16, 16), FLESH['b'])
    patches(img, rng, FLESH['c'], 9, 6, 2)
    patches(img, rng, FLESH['d'], 7, 5, 2)
    patches(img, rng, FLESH['e'], 4, 2, 1)
    patches(img, rng, FLESH['a'], 7, 4, 2)
    return img


def clean() -> Image.Image:
    """Scraped: even, pale, with the faint lines the blade left."""
    rng = Random('clean side')
    img = Image.new('RGBA', (16, 16), CLEAN['b'])
    patches(img, rng, CLEAN['a'], 7, 8, 1)
    patches(img, rng, CLEAN['c'], 6, 7, 1)
    patches(img, rng, CLEAN['d'], 2, 3, 1)
    return img


def mesh() -> Image.Image:
    """Bast strands a texel wide with holes between, each passing over one and under the next."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for x in range(16):
        for y in range(16):
            warp, weft = x % 2 == 0, y % 2 == 0
            if warp and weft:
                img.putpixel((x, y), MESH['a' if (x // 2 + y // 2) % 2 else 'b'])
            elif warp or weft:
                img.putpixel((x, y), MESH['b' if (x + y) // 2 % 2 else 'c'])
    return img


def silt(share: float) -> Image.Image:
    """What is left of the mud; the same grains go in the same order, so each sheet is a part of the one before."""
    rng = Random('silt')
    img = Image.new('RGBA', (16, 16), CLEAR)
    for x in range(16):
        for y in range(16):
            lot, tone = rng.random(), rng.choice('abbbcccd')
            if lot < share:
                img.putpixel((x, y), SILT[tone])
    return img


def chips() -> Image.Image:
    """Splinters of rock thrown out around the place the hammer falls."""
    rng = Random('chips')
    img = Image.new('RGBA', (16, 16), CLEAR)
    for _ in range(26):
        x, y = rng.randrange(1, 15), rng.randrange(1, 15)
        if (x - 7.5) ** 2 + (y - 7.5) ** 2 > 52:
            continue
        img.putpixel((x, y), CHIP[rng.choice('aabbc')])
        if rng.random() < 0.4:
            img.putpixel((x + rng.choice((0, 1)), y + 1 if y < 14 else y), CHIP['c'])
    return img


def main() -> None:
    sheets = {'hide_flesh': flesh(), 'hide_clean': clean(), 'sieve_mesh': mesh(), 'silt_1': silt(0.3), 'silt_2': silt(0.62),
              'silt_3': silt(0.95), 'rock_chips': chips()}
    for name, img in sheets.items():
        save(img, BLOCK / 'handwork' / f'{name}.png')


if __name__ == '__main__':
    main()

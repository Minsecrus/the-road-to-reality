#!/usr/bin/env python3
"""Placeholder textures for the final round of the early modules (scripts/texture_requests/final_early.md).

Run:  python scripts/paint_final_early_textures.py
Writes only the PNGs that do not exist yet, so a painted texture is never overwritten. Same input, same output.
The real art is painted from the descriptions in the request file; until then these keep the build and the
resource check whole.
"""
from __future__ import annotations

import random
import re
from pathlib import Path

from PIL import Image

REPO = Path(__file__).resolve().parents[1]
TEXTURES = REPO / 'src/main/resources/assets/trtr/textures'
REQUESTS = Path(__file__).resolve().parent / 'texture_requests/final_early.md'


def rock_glow() -> Image.Image:
    """Bright crack lines on black: drawn additively, black shows nothing. Branching random walks from three seeds."""
    rng = random.Random('rock_glow')
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 255))
    for start in ((2, 3), (12, 2), (6, 12)):
        for _ in range(2):
            x, y = start
            dx, dy = rng.choice(((1, 0), (0, 1), (1, 1), (-1, 1)))
            for _ in range(rng.randint(6, 11)):
                if 0 <= x < 16 and 0 <= y < 16:
                    v = rng.randint(200, 255)
                    img.putpixel((x, y), (v, v, v, 255))
                if rng.random() < 0.35:
                    dx, dy = rng.choice(((1, 0), (0, 1), (1, 1), (-1, 1), (1, -1)))
                x, y = x + dx, y + dy
    return img


def noise(seed: str, rgb: tuple[int, int, int]) -> Image.Image:
    """A flat noisy square in the colour the description names: only a stand-in."""
    rng = random.Random(seed)
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            n = rng.randint(-18, 18)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in rgb) + (255,))
    return img


SPECIAL = {'block/rock_glow': rock_glow}
# Stand-in colours by path; anything not listed is mid grey.
COLOURS: dict[str, tuple[int, int, int]] = {
    'item/bone_awl': (226, 214, 186), 'item/bone_shovel': (214, 200, 170), 'item/bark_rope': (128, 84, 52),
    'item/cable': (168, 150, 118), 'item/wild_root': (150, 116, 78), 'item/roasted_root': (112, 70, 36),
    'item/ember_pot': (170, 86, 52), 'item/compost': (70, 50, 32), 'item/wooden_clogs': (196, 160, 110),
    'item/magnesium_hydroxide': (240, 240, 236), 'item/magnesia': (222, 214, 196), 'item/raw_magnesia_brick': (200, 196, 186),
    'item/magnesia_brick': (170, 132, 98), 'block/magnesia_bricks': (160, 124, 92),
    'item/tinplate': (206, 212, 216), 'item/tin_can': (184, 190, 196), 'item/packed_can': (168, 174, 180),
    'item/canned_meat': (164, 84, 66), 'item/copper_pot': (200, 116, 76), 'item/tinned_copper_pot': (204, 176, 156),
    'item/berry_preserve': (140, 28, 40), 'item/foul_water_bottle': (134, 122, 70),
    'item/guano': (96, 78, 58), 'item/chrome_charge': (92, 92, 92), 'item/chrome_clinker': (206, 170, 52), 'item/chrome_salt': (58, 116, 74),
}


def requested() -> list[str]:
    if not REQUESTS.exists():
        return []
    return re.findall(r'`assets/trtr/textures/([a-z0-9_/]+)\.png`', REQUESTS.read_text(encoding='utf-8'))


def main() -> None:
    made = 0
    for name in requested():
        target = TEXTURES / f'{name}.png'
        if target.exists():
            continue
        target.parent.mkdir(parents=True, exist_ok=True)
        image = SPECIAL[name]() if name in SPECIAL else noise(name, COLOURS.get(name, (128, 128, 128)))
        image.save(target)
        made += 1
    print(f'final_early placeholders: {made} written')


if __name__ == '__main__':
    main()

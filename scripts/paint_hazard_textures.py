#!/usr/bin/env python3
"""Paint the textures of the hazards (scripts/texture_requests/hazards.md).

Run:  python scripts/paint_hazard_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_hazards.png. Same input, same output.
"""
from __future__ import annotations

import re

from PIL import Image

from paint_forge_group_textures import JAR, JAR_PALETTE
from paint_gaps_early_textures import draw
from paint_lime_group_textures import dots
from paint_m2_textures import atlas, pal
from paint_textures import BLOCK, ITEM, PREVIEW, ROOT, save

REQUESTS = ROOT / 'scripts/texture_requests/hazards.md'


def oil_jar() -> Image.Image:
    """The clay jar with its mouth turned to the eye: oil to the brim, the end of a sodium stick standing in it."""
    mouth = ('................', '.....aaabbc.....', '...aaOOOOOobc...', '...aOYYwsSoobc..', '...bbOOOoooccd..', '....bbbccccdd...')
    oil = pal(O=(236, 184, 64), o=(196, 140, 40), Y=(252, 220, 120), w=(244, 246, 250), s=(196, 204, 214), S=(140, 150, 166))
    img = draw({**JAR_PALETTE, **{key: value for key, value in oil.items() if key not in 'sS'}, 's': JAR_PALETTE['s'], 'S': JAR_PALETTE['S']},
               *[row.replace('sS', 'oo') for row in mouth], *JAR[6:])
    dots(img, oil['s'], (8, 3))
    dots(img, oil['S'], (9, 3))
    dots(img, oil['Y'], (5, 5))
    dots(img, oil['O'], (5, 6), (5, 7))
    dots(img, oil['o'], (5, 8))
    return img


PAINTED = {
    'item/oil_jar': oil_jar,
}


def main() -> None:
    requested = set(re.findall(r'`assets/trtr/textures/([a-z0-9_/]+)\.png`', REQUESTS.read_text(encoding='utf-8')))
    if requested != set(PAINTED):
        raise ValueError(f'request list and script differ: {sorted(requested ^ set(PAINTED))}')
    images = {name: paint() for name, paint in PAINTED.items()}
    for name, img in images.items():
        folder, _, file = name.partition('/')
        save(img, {'item': ITEM, 'block': BLOCK}[folder] / f'{file}.png')
    save(atlas([(name.partition('/')[2], img) for name, img in images.items()], scale=16), PREVIEW / 'atlas_hazards.png')
    print(f'{len(images)} hazard textures painted')


if __name__ == '__main__':
    main()

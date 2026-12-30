#!/usr/bin/env python3
"""Paint the textures of the last gaps (docs/034): jaw plates, the stainless tank, the steel beam, the silvered mirror.

Run:  python scripts/paint_last_gaps_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_last_gaps.png. Same input, same output.
"""
from __future__ import annotations

from PIL import Image

from paint_gaps_early_textures import draw
from paint_life_textures import ramp
from paint_m2_textures import atlas, pal
from paint_textures import BLOCK, ITEM, PREVIEW, save

STEEL = ramp((226, 232, 240), (176, 184, 196), (130, 138, 152), (90, 97, 112), (58, 63, 76))


def jaw_plate() -> Image.Image:
    """A thick slab leaning back, upright teeth down its face: each tooth lit on the left, a dark groove between."""
    face = '.1g21g21g21g234'
    return draw({**STEEL, 'g': (44, 48, 60, 255)},
                '', '..111111111111', '.1222g2222g2233', '.1222222222223', *((face,) * 8),
                '.23333g3333g344', '..444444444444')


def items() -> dict[str, Image.Image]:
    return {'jaw_plate': jaw_plate()}


def blocks() -> dict[str, Image.Image]:
    return {}


def main() -> None:
    painted = {**{f'item/{name}': img for name, img in items().items()}, **{f'block/{name}': img for name, img in blocks().items()}}
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        folder, _, file = name.partition('/')
        save(img, {'item': ITEM, 'block': BLOCK}[folder] / f'{file}.png')
    save(atlas([(name.partition('/')[2], img) for name, img in painted.items()], scale=8), PREVIEW / 'atlas_last_gaps.png')
    print(f'{len(painted)} last_gaps textures painted')


if __name__ == '__main__':
    main()

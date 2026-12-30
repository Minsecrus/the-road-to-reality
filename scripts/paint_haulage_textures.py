#!/usr/bin/env python3
"""Paint the textures of the cableway and the barge.

Run:  python scripts/paint_haulage_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_haulage.png. Same input, same output.
"""
from __future__ import annotations

from PIL import Image

from paint_life_textures import ramp
from paint_gaps_early_textures import draw
from paint_m2_textures import atlas
from paint_textures import ITEM, PREVIEW, save

STEEL = ramp((214, 220, 228), (160, 168, 180), (112, 120, 134), (74, 80, 94), (44, 48, 60), r=(190, 150, 96), R=(140, 102, 62))


def wire_rope() -> Image.Image:
    """A flat coil standing on edge, strands slantwise, tied with two bands of cord; the free end sticks out."""
    return draw(STEEL, '', '.....122312', '...1231223123', '..123344443r23', '..23455555Rr31', '.124555..554R12', '.2345......5423', '.1345......5412',
                '.2345......5423', '.3345......5431', '.23rR5....55423', '..2Rr345554433', '..332rR4443312', '...3323342231223', '.....443343.2331')


def items() -> dict[str, Image.Image]:
    return {'wire_rope': wire_rope()}


def main() -> None:
    painted = items()
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        save(img, ITEM / f'{name}.png')
    save(atlas(list(painted.items()), scale=16), PREVIEW / 'atlas_haulage.png')
    print(f'{len(painted)} haulage textures painted')


if __name__ == '__main__':
    main()

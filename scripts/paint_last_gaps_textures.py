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
STAINLESS = ramp((240, 246, 250), (206, 216, 224), (178, 190, 202), (146, 160, 174), (108, 122, 138))


def jaw_plate() -> Image.Image:
    """A thick slab leaning back, upright teeth down its face: each tooth lit on the left, a dark groove between."""
    face = '.1g21g21g21g234'
    return draw({**STEEL, 'g': (44, 48, 60, 255)},
                '', '..111111111111', '.1222g2222g2233', '.1222222222223', *((face,) * 8),
                '.23333g3333g344', '..444444444444')


def welded(x: int, y: int) -> tuple:
    """Polished sheet: soft upright bands of reflected light, one round weld above the middle."""
    if y in (0, 15):
        return STAINLESS['1' if y == 0 else '5']
    if y == 7:
        return STAINLESS['4']
    if y == 8:
        return STAINLESS['1' if x % 3 else '2']
    return STAINLESS['2112233344333222'[x]] if (x * 5 + y * 11) % 23 else STAINLESS['2']


def stainless_top(x: int, y: int) -> tuple:
    """The lid, brushed in a ring, round an open hatch (6-9) like the iron tank's."""
    if 5 <= x <= 10 and 5 <= y <= 10:
        if 6 <= x <= 9 and 6 <= y <= 9:
            return (30, 34, 42, 255) if x + y > 13 else (18, 20, 26, 255)
        return STAINLESS['1' if x == 5 or y == 5 else '4']
    if x in (0, 15) or y in (0, 15):
        return STAINLESS['1' if x == 0 or y == 0 else '4']
    return STAINLESS['2' if (x - 7.5) * (y - 7.5) > 0 else '3'] if (x * 3 + y * 7) % 11 else STAINLESS['1']


def mirror(lit: bool):
    """Silver behind glass: two slanting glints on a cool field, the frame's shadow along the top and left; full of sky when lit."""
    field = ('dcf0ff', 'c2e2fb', 'a6cff2') if lit else ('9fb2c2', '8698aa', '6f8194')
    glint, shade = ('ffffff', '8fbbe4') if lit else ('d8e4ec', '596a7c')

    def rule(x: int, y: int) -> tuple:
        band = x + y
        key = shade if x == 2 or y == 2 else glint if band in (11, 12, 15) else field[0 if band < 14 else 1 if band < 21 else 2]
        return (*bytes.fromhex(key), 255)
    return rule


def painted(rule) -> Image.Image:
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), rule(x, y))
    return img


def items() -> dict[str, Image.Image]:
    return {'jaw_plate': jaw_plate()}


def blocks() -> dict[str, Image.Image]:
    return {'stainless_tank_side': painted(welded), 'stainless_tank_top': painted(stainless_top),
            'silvered_mirror': painted(mirror(False)), 'silvered_mirror_lit': painted(mirror(True))}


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

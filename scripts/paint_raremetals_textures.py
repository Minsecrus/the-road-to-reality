#!/usr/bin/env python3
"""Paint the textures of the rare metals (com.trtr.raremetals): molybdenite, ammonium molybdate.

Run:  python scripts/paint_raremetals_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and preview sheets at
scripts/_texture_inspect/atlas_raremetals*.png. Same input, same output.
"""
from __future__ import annotations

from PIL import Image


from paint_geology_textures import dots, host_grey, tiling_sheet
from paint_life_textures import pile, ramp
from paint_m2_textures import art, atlas, pal, stamp
from paint_textures import BLOCK, ITEM, PREVIEW, save


def molybdenite_ore() -> Image.Image:
    """A milky quartz vein through grey porphyry; in it soft six-sided flakes, lead grey with a violet cast, split into leaves."""
    img = host_grey()
    quartz = pal(a=(250, 248, 244), b=(228, 225, 220), c=(200, 197, 194), d=(166, 164, 165))
    stamp(img, quartz, art(
        '.....dbaabc.....', '....dbaabcd.....', '....cbabbc......', '...dbaabcd......', '...cbaabc.......', '..dbaabbcd......', '.dbbaabbbc......', '.cbaababbcd.....',
        '.dbbaaabbbc.....', '..cbbaaabbcd....', '...cbbaaabbc....', '...dcbbaabbcd...', '....dcbbaabbc...', '.....dbbaabbcd..', '.....dcbaabbc...', '......dbaabcd...'), 0, 0)
    # Hexagonal plates seen a little from above: a bright flat face, then the edges of the leaves under it.
    flake = pal(w=(214, 218, 230), a=(172, 177, 194), b=(136, 140, 160), c=(82, 85, 104), d=(52, 54, 70))
    big = ('..wwaa..', '.waaaab.', 'waaaabbc', 'caaabbcd', '.dccccd.', '..dddd..')
    mid = ('.waa.', 'waabb', 'caabc', '.dcd.')
    thin = ('waab', 'dccd')
    for shape, x, y in ((big, 7, 5), (mid, 1, 1), (mid, 12, 13), (thin, 0, 9), (thin, 10, 1), (thin, 5, 13)):
        stamp(img, flake, shape, x, y)
    dots(img, (214, 182, 88), (14, 4), (15, 4), (1, 13))
    dots(img, (150, 118, 52), (15, 5), (2, 14))
    return img


def ammonium_molybdate() -> Image.Image:
    """Short clear prisms with a slant end, faintly green; a spill of small ones in front."""
    salt = ramp((255, 255, 255), (232, 242, 230), (200, 218, 202), (156, 180, 164), (108, 134, 122), y=(236, 222, 128), Y=(206, 186, 86))
    tall = ('..1..', '.112.', '11233', '1.233'.replace('.', '1'), '11233', '11234', '11234', '11234', '12344')
    lean = ('....1.', '...112', '..11223', '.112234', '1122344', '122344', '.2344', '..44')
    low = ('.1..', '1123', '1123', '1234')
    img = pile(salt, (tall, 6, 1), (lean, 1, 5), (low, 11, 6), (low, 5, 10), (low, 10, 10), (('12', '34'), 2, 13))
    return img


def main() -> None:
    blocks = {'molybdenite_ore': molybdenite_ore()}
    items = {'ammonium_molybdate': ammonium_molybdate()}
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f'{name} is not fully opaque')
    for folder, group in ((BLOCK, blocks), (ITEM, items)):
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
    save(atlas([*blocks.items(), *items.items()], scale=16), PREVIEW / 'atlas_raremetals.png')
    save(tiling_sheet(list(blocks.items())), PREVIEW / 'atlas_raremetals_tiling.png')
    print(f'{len(blocks) + len(items)} rare metals textures painted')


if __name__ == '__main__':
    main()

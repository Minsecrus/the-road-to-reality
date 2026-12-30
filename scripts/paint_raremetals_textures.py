#!/usr/bin/env python3
"""Paint the textures of the rare metals (com.trtr.raremetals): molybdenite, ammonium molybdate, selenium, the selenium cell.

Run:  python scripts/paint_raremetals_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and preview sheets at
scripts/_texture_inspect/atlas_raremetals*.png. Same input, same output.
"""
from __future__ import annotations

from PIL import Image


from paint_geology_textures import dots, host_grey, tiling_sheet
from paint_life_textures import LOW, heap, outline, pile, ramp, stroke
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


def selenium() -> Image.Image:
    """The precipitate: a soft low heap, brick red where it is loose, grey and glossy where it has been pressed."""
    red = ramp((226, 122, 104), (188, 74, 64), (142, 46, 48), (98, 28, 38), (62, 18, 30), g=(150, 146, 158), G=(98, 94, 110), w=(226, 226, 236))
    img = heap(red, LOW, 0.4, 'selenium')
    dots(img, red['1'][:3], (5, 8), (8, 7), (3, 11), (9, 10))
    for points, tone in (((((10, 9), (12, 10))), 'g'), (((6, 11), (8, 12)), 'g'), (((11, 11), (13, 11)), 'G'), (((7, 13), (9, 13)), 'G')):
        stroke(img, red[tone], *points)
    dots(img, red['w'][:3], (10, 9), (6, 11))
    return outline(img)


BRASS_RIM = {'h': (246, 218, 134), 'l': (212, 172, 84), 'm': (166, 126, 56), 'd': (112, 80, 38)}


def selenium_cell() -> Image.Image:
    """Seen from the front: iron plate, brass ring, and in it the thin grey-violet film with a slant of light across it."""
    img = Image.new('RGBA', (16, 16), (92, 96, 108, 255))
    for y in range(16):
        for x in range(16):
            if x in (2, 3) or y in (2, 3):
                dots(img, (138, 144, 158), (x, y))
            if x in (12, 13) or y in (12, 13):
                dots(img, (64, 68, 80), (x, y))
    film = ((104, 86, 104), (82, 66, 86), (62, 50, 70), (48, 38, 56))
    for y in range(4, 12):
        for x in range(4, 12):
            dots(img, film[min(3, max(0, (x + y - 7) // 3))], (x, y))
    for x, y in ((5, 9), (6, 8), (7, 7), (8, 6), (9, 5)):
        dots(img, (176, 156, 176), (x, y))
        dots(img, (134, 114, 136), (x + 1, y))
    return img


def selenium_cell_edge() -> Image.Image:
    """Row 0 the edge of the iron plate, the rest brass: a lit top line, wear, a dull foot."""
    img = Image.new('RGBA', (16, 16), (*BRASS_RIM['l'], 255))
    for x in range(16):
        dots(img, (112, 118, 132) if x % 5 else (84, 90, 102), (x, 0))
        for y in range(1, 16):
            tone = 'h' if y % 4 == 1 and x % 6 != 4 else 'm' if y % 4 == 0 else 'd' if (x * 3 + y * 5) % 23 == 0 else 'l'
            dots(img, BRASS_RIM[tone], (x, y))
    dots(img, BRASS_RIM['h'], (0, 0))
    dots(img, BRASS_RIM['l'], (1, 0), (0, 1))
    dots(img, BRASS_RIM['d'], (1, 1))
    return img


def main() -> None:
    blocks = {'molybdenite_ore': molybdenite_ore(), 'selenium_cell': selenium_cell(), 'selenium_cell_edge': selenium_cell_edge()}
    items = {'ammonium_molybdate': ammonium_molybdate(), 'selenium': selenium()}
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

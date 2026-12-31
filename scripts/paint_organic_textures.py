#!/usr/bin/env python3
"""Paint the textures of the coal-tar chapter (scripts/texture_requests/organic.md).

Run:  python scripts/paint_organic_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_organic.png. Same input, same output.
"""
from __future__ import annotations

import re

from PIL import Image

from paint_gaps_early_textures import draw
from paint_lime_group_textures import dots
from paint_m2_textures import atlas, pal
from paint_textures import BLOCK, ITEM, PREVIEW, ROOT, save

REQUESTS = ROOT / 'scripts/texture_requests/organic.md'


def naphthalene() -> Image.Image:
    """A pressed cake of white flakes: papery white with cool blue-grey partings, a few loose flakes by it."""
    tones = pal(a=(252, 252, 250), b=(232, 236, 240), c=(204, 212, 222), d=(168, 178, 192))
    img = draw(tones,
               '', '', '',
               '....aababaa',
               '...aabababaab',
               '..aabbacbabbaa',
               '..abacbababcaba',
               '..aabababacbaba',
               '..babacbababaab',
               '..abababacbabba',
               '...ccbcdbcbccd',
               '', '',
               '..ab...ba....ab')
    dots(img, tones['c'], (5, 5), (9, 7), (12, 8))
    return img


def carbolic_acid() -> Image.Image:
    """A sheaf of long pale needles, faintly pink where the air has got at them, tied through the middle."""
    tones = pal(w=(250, 246, 240), p=(240, 220, 216), r=(216, 178, 174), t=(122, 96, 72))
    img = draw(tones,
               '', '',
               '...........ww',
               '..........wwp',
               '........wwwpp',
               '.......wwwpp.w',
               '......wwwppww',
               '.....wwtttwp',
               '....wwpttwwp',
               '....wppwwwp',
               '...wppwwwr',
               '..wppwwwrr',
               '..ppwwwrr',
               '..p.wwrr.r',
               '.....rr')
    return img


def powder_heap(light, mid, dark, deep) -> Image.Image:
    """A poured heap of fine powder, lit from the upper left."""
    tones = pal(a=light, b=mid, c=dark, d=deep)
    img = draw(tones,
               '', '', '', '', '',
               '.......ab',
               '......aabb',
               '.....aababb',
               '....aabbabbc',
               '...aababbacbc',
               '..aabbababbccc',
               '..ababbacbbcbc',
               '.babbcbbcbccdcd',
               '.bcbcbccdccdcdd')
    dots(img, tones['a'], (9, 6), (6, 9), (11, 9))
    return img


def mauveine() -> Image.Image:
    return powder_heap((206, 130, 214), (156, 78, 168), (112, 48, 126), (74, 28, 86))


def alizarin() -> Image.Image:
    return powder_heap((238, 120, 84), (206, 74, 48), (160, 48, 34), (112, 30, 24))


def salicylic_acid() -> Image.Image:
    """A paper packet of white powder, folded at the ends, the druggist's band round it."""
    tones = pal(p=(238, 230, 210), q=(214, 204, 180), r=(186, 174, 148), w=(252, 252, 250), b=(176, 88, 78), c=(146, 66, 58))
    img = draw(tones,
               '', '', '',
               '..qpqppppppqpq',
               '..pqpppppppqpp',
               '..pppwwwwwppp',
               '..ppwwwwwwwpp',
               '..bbbbbbbbbbbb',
               '..cbcbbbbcbcbb',
               '..ppwwwwwwwpp',
               '..pppwwwwwppp',
               '..pqpppppppqpp',
               '..qpqppppppqpq',
               '...rrqqqqqqrr')
    return img


def bakelite_resin() -> Image.Image:
    """A glassy amber lump with a bright broken edge and one deep glint."""
    tones = pal(a=(238, 186, 96), b=(206, 142, 56), c=(168, 104, 36), d=(126, 72, 24), w=(250, 232, 190))
    img = draw(tones,
               '', '', '', '',
               '......abb',
               '....aawabbc',
               '...aawwabbcc',
               '..aawaabbbccc',
               '..abaabbbcccd',
               '..babbbccccdd',
               '...bbccbccdd',
               '....ccccdd',
               '.....cdd')
    return img


def bakelite() -> Image.Image:
    """The moulded sheet: deep brown, wood-flour mottling, a bevelled catch-light on two edges."""
    tones = pal(e=(142, 96, 58), f=(96, 60, 34), g=(72, 44, 26), h=(52, 30, 18), m=(112, 74, 44))
    img = draw(tones,
               '', '',
               '..eeeeeeeeeeee',
               '..effffmffffge',
               '..efmffffmfffg',
               '..effffffffmfg',
               '..efffmfffffgg',
               '..emfffffmffgg',
               '..effffffffggg',
               '..egggggggggge',
               '..ehhhhhhhhhhe',
               '', '')
    dots(img, tones['m'], (6, 7), (10, 4))
    return img


def recoloured_cloth(light, lit, mid, dark) -> Image.Image:
    """The folded cloth, dyed: its four tones swapped for the dye's."""
    img = Image.open(ITEM / 'cloth.png').convert('RGBA').copy()
    mapping = {(250, 246, 234, 255): lit, (230, 222, 202, 255): light, (202, 192, 168, 255): mid, (160, 150, 126, 255): dark}
    px = img.load()
    for y in range(16):
        for x in range(16):
            p = px[x, y]
            if p in mapping:
                px[x, y] = (*mapping[p], 255)
    return img


def mauve_cloth() -> Image.Image:
    return recoloured_cloth((178, 110, 188), (200, 140, 206), (142, 80, 154), (104, 52, 116))


def turkey_red_cloth() -> Image.Image:
    return recoloured_cloth((206, 84, 62), (226, 112, 86), (170, 58, 44), (126, 38, 30))


TAR = ((38, 36, 34), (46, 44, 42), (30, 28, 27), (72, 70, 66), (94, 92, 86))


def tarmac() -> Image.Image:
    """Rolled tar macadam, tileable: near-black binder, grey stone poking through, a dull sheen in patches."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            patch = (x // 3 * 5 + y // 3 * 3 + (x // 3) * (y // 3)) % 7  # coarse patches, not static
            px[x, y] = (*TAR[0 if patch < 3 else 1 if patch < 6 else 2], 255)
    for spot in ((1, 2), (4, 1), (7, 3), (11, 1), (14, 4), (2, 6), (6, 7), (10, 6), (13, 9), (3, 10), (8, 11), (12, 13), (1, 13), (5, 14), (15, 11), (9, 15)):
        dots(img, (*TAR[3], 255), spot)
    for glint in ((5, 2), (12, 6), (2, 11), (9, 12), (14, 14)):
        dots(img, (*TAR[4], 255), glint)
    return img


PAINTED = {
    'item/naphthalene': naphthalene,
    'item/carbolic_acid': carbolic_acid,
    'item/mauveine': mauveine,
    'item/alizarin': alizarin,
    'item/salicylic_acid': salicylic_acid,
    'item/bakelite_resin': bakelite_resin,
    'item/bakelite': bakelite,
    'item/mauve_cloth': mauve_cloth,
    'item/turkey_red_cloth': turkey_red_cloth,
    'block/tarmac': tarmac,
}


def main() -> None:
    requested = set(re.findall(r'`assets/trtr/textures/([a-z0-9_/]+)\.png`', REQUESTS.read_text(encoding='utf-8')))
    if requested != set(PAINTED):
        raise ValueError(f'request list and script differ: {sorted(requested ^ set(PAINTED))}')
    images = {name: paint() for name, paint in PAINTED.items()}
    for name, img in images.items():
        folder, _, file = name.partition('/')
        save(img, {'item': ITEM, 'block': BLOCK}[folder] / f'{file}.png')
    save(atlas([(name.partition('/')[2], img) for name, img in images.items()], scale=16), PREVIEW / 'atlas_organic.png')
    print(f'{len(images)} organic textures painted')


if __name__ == '__main__':
    main()

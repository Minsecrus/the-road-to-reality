#!/usr/bin/env python3
"""Paint the textures of the medicine chapter (scripts/texture_requests/pharma.md).

Run:  python scripts/paint_pharma_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_pharma.png. Same input, same output.
"""
from __future__ import annotations

import re

from PIL import Image

from paint_gaps_early_textures import draw
from paint_lime_group_textures import dots
from paint_m2_textures import atlas, pal
from paint_textures import ITEM, PREVIEW, ROOT, save

REQUESTS = ROOT / 'scripts/texture_requests/pharma.md'


def acetanilide() -> Image.Image:
    """A stack of glistening white leaflets seen edge-on, dark partings between the plates."""
    tones = pal(a=(252, 252, 248), b=(224, 230, 228), c=(186, 194, 192), d=(118, 128, 126))
    img = draw(tones,
               '',
               '......aaaab',
               '.....aaabbbc',
               '....aaabbbccd',
               '.....abbbccd',
               '',
               '..aaaabbbc',
               '.aaaabbbccd',
               '..aaabbbccd',
               '',
               '.....aaaabbb',
               '....aaaabbbcc',
               '.....aabbbccd')
    dots(img, tones['a'], (3, 7), (6, 11))
    return img


def aspirin() -> Image.Image:
    """A corked glass tube standing upright, a stack of white tablets inside, the druggist's paper band round it."""
    tones = pal(k=(126, 94, 62), g=(208, 224, 226), h=(158, 178, 184), w=(252, 252, 250), v=(220, 220, 214),
                p=(228, 212, 172), q=(188, 168, 122))
    img = draw(tones,
               '.....kkkk',
               '.....kkkk',
               '....ggwwhh',
               '....gwwvwh',
               '....gwvwvh',
               '....gwwvwh',
               '....ppppqq',
               '....ppppqq',
               '....ppppqq',
               '....gwvwvh',
               '....gwwvwh',
               '....gwvwvh',
               '....gwwvwh',
               '....ghhhhh',
               '.....hhhh')
    return img


def sulfanilamide() -> Image.Image:
    """A flat dusting tin, perforated lid, with a little white powder spilled out at the corner."""
    tones = pal(m=(180, 186, 192), n=(140, 148, 156), o=(100, 108, 116), w=(252, 252, 250), v=(224, 226, 222))
    img = draw(tones,
               '', '',
               '..mmmmmmmmmm',
               '..mnononononm',
               '..mmmmmmmmmm',
               '..nnnnnnnnnn',
               '..nnnnnnnnnn',
               '..oooooooooo',
               '........wwvv',
               '.......wwwvvw',
               '......wwvwwvvw',
               '.....wvwwvvwwv')
    dots(img, tones['w'], (4, 3), (8, 3), (12, 3))
    return img


def penicillin() -> Image.Image:
    """A small vial: rubber stopper, aluminium crimp, a pale yellow cake of powder in the bottom."""
    tones = pal(c=(96, 92, 88), a=(192, 198, 202), g=(214, 230, 232), h=(162, 184, 188),
                y=(242, 228, 162), z=(206, 188, 112))
    img = draw(tones,
               '', '',
               '......ccc',
               '......ccc',
               '.....aaaaa',
               '....gggggh',
               '...ggggghhh',
               '...ggggghhh',
               '...gyyyyzzh',
               '...gyyyyzzh',
               '...gyyyzzzh',
               '...gyyzzzzh',
               '...gzzzzzzh',
               '....hhhhhh')
    return img


def mould_culture() -> Image.Image:
    """A shallow glass dish: pale broth with a blue-green colony of Penicillium, white fuzz at its edge."""
    tones = pal(g=(206, 224, 226), h=(156, 178, 184), b=(228, 226, 198), m=(108, 140, 80), n=(66, 96, 50),
                w=(242, 244, 232))
    img = draw(tones,
               '',
               '...gggggggg',
               '.gbbbbbbbbbbg',
               '.gbwwwwwwwwbg',
               '.gbwmmmmmmwbg',
               '.gwmmnnnnmmwg',
               '.gwmnnnnnnmwg',
               '.gwmnnnnnnmwg',
               '.gwmmnnnnmmwg',
               '.gbwmmmmmmwbg',
               '.gbwwwwwwwwbg',
               '.gbbbbbbbbbbg',
               '...hhhhhhhh')
    dots(img, tones['m'], (6, 6), (9, 8))
    return img


PAINTED = {
    'item/acetanilide': acetanilide,
    'item/aspirin': aspirin,
    'item/sulfanilamide': sulfanilamide,
    'item/penicillin': penicillin,
    'item/mould_culture': mould_culture,
}


def main() -> None:
    requested = set(re.findall(r'`assets/trtr/textures/([a-z0-9_/]+)\.png`', REQUESTS.read_text(encoding='utf-8')))
    if requested != set(PAINTED):
        raise ValueError(f'request list and script differ: {sorted(requested ^ set(PAINTED))}')
    images = {name: paint() for name, paint in PAINTED.items()}
    for name, img in images.items():
        save(img, ITEM / f'{name.partition("/")[2]}.png')
    save(atlas([(name.partition('/')[2], img) for name, img in images.items()], scale=16), PREVIEW / 'atlas_pharma.png')
    print(f'{len(images)} medicine textures painted')


if __name__ == '__main__':
    main()

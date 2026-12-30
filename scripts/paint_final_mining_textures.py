#!/usr/bin/env python3
"""Paint the textures of the final round of the mining line (scripts/texture_requests/final_mining.md).

Run:  python scripts/paint_final_mining_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_final_mining.png. Same input, same output. Rocks are made like those of
paint_geology_textures.py: periodic noise for the ground, hand-placed mineral stamps on it, light from the top left.
"""
from __future__ import annotations

import re

from PIL import Image

from paint_geology_textures import blend, dots, host_oxidized, noise, ranked, scatter, tiling_sheet
from paint_m2_textures import atlas, pal
from paint_textures import BLOCK, ITEM, PREVIEW, ROOT, save


# ---- rocks and ores

def serpentinite() -> Image.Image:
    """Dark bottle-green rock, mottled and slick, cut by thin pale greasy slip surfaces."""
    img = ranked(blend((1, noise(901, 4, 6)), (0.5, noise(902, 16, 16))),
                 ((38, 58, 44), 20), ((52, 78, 58), 34), ((68, 98, 72), 30), ((90, 122, 90), 16))
    px = img.load()
    for (x0, y0), n in (((0, 4), 9), ((7, 10), 9), ((10, 1), 6)):
        for i in range(n):
            x, y = (x0 + i) % 16, (y0 + i // 3) % 16
            px[x, y] = (134, 166, 122, 255)
            px[x, (y + 1) % 16] = (30, 46, 36, 255)
    dots(img, (24, 26, 28), (3, 12), (12, 6), (14, 13))  # grains of chromite
    return img


def asbestos_vein() -> Image.Image:
    """Serpentinite cut by cross-fibre veins: bands of silky pale green-white fibres standing across each vein."""
    img = serpentinite()
    px = img.load()
    fibre = ((236, 242, 222), (214, 228, 200), (188, 210, 178))
    for y0, width in ((2, 2), (8, 3), (13, 1)):
        for x in range(16):
            wobble = (x // 5) % 2
            for dy in range(width):
                y = (y0 + dy + wobble) % 16
                px[x, y] = (*fibre[(x + dy) % 3], 255)
            px[x, (y0 + width + wobble) % 16] = (40, 62, 46, 255)
    return img


def rocks() -> dict[str, Image.Image]:
    return {'serpentinite': serpentinite(), 'asbestos_vein': asbestos_vein(), **azurite_ore()}


# Azurite: deep blue nodules and crusts with a fleck of malachite green, on the same weathered host as smithsonite.
AZURE = pal(_1=(150, 196, 255), _2=(64, 118, 222), _3=(38, 76, 176), _4=(26, 46, 120), _5=(18, 26, 70), g=(54, 168, 110))
AZURITE_SHAPES = {
    's': ('12', '34'),
    'm': ('.12.', '1223', '2g34', '.45.'),
    'l': ('..12..', '.11234', '112g34', '223344', '.3445.', '..55..'),
    'x': ('...122..', '.1122334', '11223g34', '2g233445', '3233445.', '.344555.', '..455...'),
}
AZURITE_GRADES = {'poor': 'mmss', 'medium': 'llmss', 'rich': 'xxlmm'}


def azurite_ore() -> dict[str, Image.Image]:
    out = {}
    for grade, sizes in AZURITE_GRADES.items():
        img = host_oxidized()
        scatter(img, AZURE, [AZURITE_SHAPES[size] for size in sizes], 911, overlap=0.12 if grade == 'rich' else 0.0)
        out[f'azurite_ore_{grade}'] = img
    return out


BRASS = {'a': (250, 224, 140), 'b': (212, 168, 76), 'c': (156, 112, 44), 'd': (92, 62, 26), 'g': (224, 240, 244), 'h': (172, 206, 216),
         'w': (110, 170, 200), 'r': (226, 74, 60), 'y': (240, 214, 70), 'v': (96, 92, 214), 'k': (60, 56, 52), 'm': (128, 122, 116), 'o': (206, 110, 66), 'p': (140, 66, 40), 's': (236, 228, 204), 't': (196, 184, 152)}


def sprite(*rows: str) -> Image.Image:
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != '.':
                img.putpixel((x, y), (*BRASS[key], 255))
    return img


def items() -> dict[str, Image.Image]:
    burette = sprite('.......gh.......', '.......gh..k....', '.......gm..k....', '.......gh..k....', '.......gm..k....', '.....kkghkkk....',
                     '.......gm..k....', '.......wh..k....', '.......wm..k....', '.......wh..k....', '......bwb..k....', '.......ac..k....',
                     '.......h...k....', '.......w...k....', '...........k....', '....mmmmmmmkmm..')
    spectroscope = sprite('................', '................', 'ab..............', 'bbab............', '.cbbab.......ba.', '...cbbab..babbc.',
                          '.....cbbggbbc...', '.......ghhg.....', '......gghhgg....', '.....cbbbbbbc...', '.......dccd..r..', '........cd..y...',
                          '........cd.v....', '.......bbcd.....', '.....abbbbccd...', '.....dddddddd...')
    microscope = sprite('.........dkd....', '.........abc....', '........abc.....', '........abc.....', '.......abcdd....', '.......abc.cd...',
                        '......abc...cd..', '......bcd...cd..', '......ghd...cd..', '.....g......cd..', '...kkkkkkkkkcd..', '.......h....cd..',
                        '......ghm..ccd..', '..........bcd...', '...abbbbbbbbccd.', '...ddddddddddd..')
    chisel = sprite('................', '............yy..', '...........yyo..', '..........yoop..', '.........yoop...', '........yoop....', '.......yoop.....',
                    '......yoop......', '......oop.......', '....kkkp........', '...sskk.........', '..stsk..........', '..tts...........', '..tt............',
                    '................', '................')
    return {'copper_chisel': chisel, 'burette': burette, 'spectroscope': spectroscope, 'microscope': microscope}


def main() -> None:
    solid, sprites = rocks(), items()
    for name, img in solid.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f'{name} is not fully opaque')
    files = {**{f'block/{name}': img for name, img in solid.items()}, **{f'item/{name}': img for name, img in sprites.items()}}
    request = (ROOT / 'scripts/texture_requests/final_mining.md').read_text(encoding='utf-8')
    wanted = set(re.findall(r'`((?:block|item)/\w+)\.png`', request))
    if wanted != set(files):
        raise ValueError(f'missing {sorted(wanted - set(files))}, unrequested {sorted(set(files) - wanted)}')
    for path, img in files.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{path}: not a 16x16 RGBA texture')
        folder, name = path.split('/')
        save(img, (BLOCK if folder == 'block' else ITEM) / f'{name}.png')
    save(atlas(list(files.items()), scale=8), PREVIEW / 'atlas_final_mining.png')
    save(tiling_sheet(list(solid.items())), PREVIEW / 'atlas_final_mining_tiling.png')
    print(f'{len(files)} final-round mining textures painted')


if __name__ == '__main__':
    main()

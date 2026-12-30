#!/usr/bin/env python3
"""Paint the textures of the final round of the mining line (scripts/texture_requests/final_mining.md).

Run:  python scripts/paint_final_mining_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_final_mining.png. Same input, same output. Rocks are made like those of
paint_geology_textures.py: periodic noise for the ground, hand-placed mineral stamps on it, light from the top left;
item maps hold the interior only, the outline is added.
"""
from __future__ import annotations

import re

from PIL import Image

from paint_forge_group_textures import BRASS
from paint_gaps_early_textures import draw
from paint_geology_textures import blend, dots, host_oxidized, noise, ranked, scatter, tiling_sheet
from paint_life_textures import BONE
from paint_m2_textures import COPPER, atlas, pal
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
    fibre = ((242, 248, 230), (218, 232, 206), (190, 212, 182), (158, 186, 154))
    pile = '0102011201021121'  # one tone a column: threads side by side, each running across the vein
    for y0, width in ((2, 2), (8, 3), (13, 1)):
        for x in range(16):
            wobble = (x // 5) % 2
            for dy in range(width):
                y = (y0 + dy + wobble) % 16
                px[x, y] = (*fibre[int(pile[x]) + (dy == width - 1 and width > 1)], 255)
            px[x, (y0 + width + wobble) % 16] = (40, 62, 46, 255)
    return img


def rocks() -> dict[str, Image.Image]:
    return {'serpentinite': serpentinite(), 'asbestos_vein': asbestos_vein(), **azurite_ore()}


# Azurite: deep blue nodules and crusts with a fleck of malachite green, on the same weathered host as smithsonite.
AZURE = pal(_1=(150, 196, 255), _2=(64, 118, 222), _3=(38, 76, 176), _4=(26, 46, 120), _5=(18, 26, 70), g=(54, 168, 110))
AZURITE_SHAPES = {
    's': ('12', '34'),
    'm': ('.12.', '1223', '2234', '.45.'),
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


TUBE = pal(w=(255, 255, 255), g=(206, 232, 240), j=(146, 184, 200), t=(74, 104, 124), u=(150, 204, 238), U=(92, 152, 208), q=(58, 104, 160))
STAND = pal(A=(214, 218, 224), B=(150, 156, 166), C=(96, 102, 112), D=(58, 62, 72))
INSTRUMENT = {**TUBE, **STAND, **{key: BRASS[tone] for key, tone in zip('abcd', 'hlmd')}}


def burette() -> Image.Image:
    """The graduated tube on the left, its clamp reaching over from the rod; drawn full to the middle."""
    return draw(INSTRUMENT, '', '...wgj....A', '...wgt....B', '...wgj....B', '..AAAABBBBBC', '..BCCCCCCCBD', '...wgj....B', '...uuU....B', '...uUt....B', '...uuU....B',
                '...uUt....B', '.abbbcc...B', '....U.....C', '.AAABBBBBBBCC', '.CCCCCCCCCDDD')


def spectroscope() -> Image.Image:
    """Slit tube and telescope meet over a round table; the light leaves the prism between them split in colours."""
    light = pal(R=(236, 72, 56), Y=(250, 214, 72), G=(84, 190, 96), V=(88, 96, 224))
    img = draw(INSTRUMENT, '', '.ab........ab', '.bbab....abbc', '..cbbab.abbc', '...ccbbabbc', '.....cwgcc', '.....wggj', '....wgggjj', '....gggjjjt', '..aabbbbbbcc', '...dccccccd',
               '......bcd', '......bcd', '....abbbbcd', '...bccccccdd')
    for y, tone in ((7, 'R'), (8, 'Y'), (9, 'G'), (10, 'V')):
        for x in range(12, 15 if y < 10 else 14):
            img.putpixel((x, y), light[tone])
    dots(img, light['R'][:3], (10, 7))
    dots(img, light['Y'][:3], (11, 8))
    return img


def microscope() -> Image.Image:
    return draw(INSTRUMENT, '', '........aab', '........dcd', '.......abbc', '.......abbc', '......abbccb', '......abbc.bc', '.....abbc...bc', '.....dccd...bc', '......wg....bc', '..AAABBBBBCCbc',
                '..CCCCCCCDDDbc', '.....wgj...bcd', '..aaabbbbbbccd', '..cccccccddddd')


def copper_chisel() -> Image.Image:
    """The shape of the iron chisel, shorter in the blade, with a polished bevel and a pale bone grip."""
    metal = {**{key: COPPER[tone] for key, tone in zip('hlmd', 'hlmd')}, 'e': (255, 226, 190, 255), **{key: BONE[key] for key in '1234'}}
    return draw(metal, '', '...........eee', '..........ehhl', '.........hhllm', '........hhllm', '.......hhllm', '......hhllm', '......dllm', '.....112dd', '....11223',
                '...112234', '..112234', '.112234', '.12234', '..334')


def items() -> dict[str, Image.Image]:
    return {'copper_chisel': copper_chisel(), 'burette': burette(), 'spectroscope': spectroscope(), 'microscope': microscope()}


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

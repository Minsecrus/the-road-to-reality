#!/usr/bin/env python3
"""Paint the textures of content added after the model upgrade: scripts/texture_requests/second_pass.md and later gap lists.

Run:  python scripts/paint_second_pass_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_second_pass.png. Same input, same output; palettes are those of the older scripts.
"""
from __future__ import annotations

from PIL import Image

from paint_forge_group_textures import item, pieces
from paint_ironworks_textures import FITTING, PLATE, bolts, buff_wall, hoop, shadow
from paint_lime_group_textures import dots, mix, rect
from paint_m2_textures import art, atlas, pal
from paint_textures import BLOCK, ITEM, K, PREVIEW, save
from paint_upgrade_fire_textures import CASTING, ground

# ---- items: ironworks

# Washed coal: even lumps, blue-black and wet, one hard glint each, water still dripping off.
WET_COAL = {'k': K, **pal(w=(236, 244, 255), h=(136, 146, 170), l=(80, 86, 106), m=(50, 53, 68), d=(30, 31, 42), u=(120, 178, 230))}
COAL_LUMP = ('..hhl.', '.whhlm', 'hhhlmm', 'hllmmd', 'mmmddd')
COAL_LUMP_LOW = ('.hhhl..', 'whhhlmm', 'hhllmmd', 'mmmmddd')

# Colliery refuse: flat shale chips slid into a heap, brassy pyrite in them, coal dust between.
REFUSE = {'k': K, **pal(a=(178, 172, 164), b=(140, 134, 130), c=(106, 101, 100), d=(74, 70, 73), x=(36, 34, 40), y=(255, 232, 124), Y=(196, 152, 48))}
COAL_REFUSE = art(
    '................', '................', '................', '......aaab......', '.....abbbcd.....', '....xaabbcdx....',
    '...aaabxccaab...', '..abbYybdabbcd..', '..xbccdxaabccd..', '.aaabxabbbcydxa.', '.abbcdabbcYdxab.', '.bbyccdbccdaabc.',
    '.xcYdxaabxabbcd.', '.xddxxbccdxcddx.', '................', '................')

GOVERNOR = art(
    '................', '.......yG.......', '......yYGg......', '.....m.yG.m.....', '....m..yG..m....', '...m...yG...m...',
    '..hhl..yG..hhl..', '.hwhlm.yG.hwhlm.', '.hhlmm.yG.hhlmm.', '.llmmd.yG.llmmd.', '..mdd..yG..mdd..', '......yYGg......',
    '.....gGGGgx.....', '....hhhllmmd....', '....dmmmmddd....', '................')

FEED_PUMP = art(
    '................', '..........whl...', '.........hhlm...', '...wh..hhlm.....', '...whhhllm......', '...hhllmm.......',
    '..hhhhllmmd.....', '..llmmmmddd.yG..', '...whllmmd..yG..', '...whllmmd.yYGg.', '...whllmmdyYGGgh', '...whllmmdgGGgxm',
    '...whllmmd.ggx..', '..hhhhllmmmd....', '..dmmmmmdddd....', '................')


def items() -> dict[str, Image.Image]:
    washed = pieces((WET_COAL, COAL_LUMP, 5, 1), (WET_COAL, COAL_LUMP, 9, 5), (WET_COAL, COAL_LUMP, 1, 7), (WET_COAL, COAL_LUMP_LOW, 7, 10))
    dots(washed, WET_COAL['u'], (2, 13), (4, 14))
    pump = item(FITTING, tuple(row[:15] + '.' for row in FEED_PUMP))
    return {'washed_coal': washed, 'coal_refuse': item(REFUSE, COAL_REFUSE), 'centrifugal_governor': item(FITTING, GOVERNOR), 'boiler_feed_pump': pump}


# ---- blocks: the Deacon reactor (scripts/generate_m4e_latechem_data.py)

VERDIGRIS = pal(a=(142, 214, 176), b=(84, 172, 134), c=(50, 124, 100), d=(34, 84, 74))
TEMPER = [(204, 164, 96, 255), (168, 112, 84, 255), (124, 82, 122, 255), (84, 96, 156, 255), (98, 122, 150, 255)]  # straw to blue


def retort(hot: bool) -> Image.Image:
    """Cast tube with a riveted joint ring in the middle; hot, the scale runs through the temper colours."""
    img = ground(CASTING, '2', '213', 'retort', 0.35, 5)
    if hot:
        for y in range(16):
            for x in range(16):
                near = min(abs(x - 7.5), 7.5)  # hottest in the middle, over the fire
                img.putpixel((x, y), mix(img.getpixel((x, y)), TEMPER[min(4, int(near * 5 / 8))], 0.55))
    rect(img, 7, 0, 8, 15, CASTING['1'])
    rect(img, 9, 0, 9, 15, CASTING['4'])
    for y in range(1, 16, 4):
        dots(img, CASTING['0'], (7, y))
        dots(img, CASTING['4'], (8, y + 1))
    return img


def disc_picture(rings: tuple[tuple[float, tuple], ...]) -> Image.Image:
    """Concentric rings filling the sheet, each (outer radius, (lit, plain, shaded)), lit from the top left."""
    img = Image.new('RGBA', (16, 16), rings[-1][1][1])
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            radius = (dx * dx + dy * dy) ** 0.5
            tones = next((t for r, t in rings if radius <= r), rings[-1][1])
            img.putpixel((x, y), tones[0 if dx + dy < -4 else 2 if dx + dy > 4 else 1])
    return img


def flange() -> Image.Image:
    iron = (PLATE['1'], PLATE['3'], PLATE['4'])
    hole = ((14, 12, 16, 255), (22, 20, 24, 255), (40, 38, 46, 255))
    img = disc_picture(((3.4, hole), (4.6, (PLATE['6'], PLATE['5'], PLATE['2'])), (99, iron)))
    bolts(img, PLATE['0'], PLATE['6'], (3, 3), (12, 3), (3, 11), (12, 11), (7, 1), (7, 13), (1, 7), (14, 7))
    return img


def door(charged: bool) -> Image.Image:
    """The charge door: a dished iron cover with a clamp bar; a mica window with the green salt behind it."""
    rim, dish = (CASTING['0'], CASTING['1'], CASTING['3']), (CASTING['1'], CASTING['2'], CASTING['3'])
    img = disc_picture(((5.6, dish), (99, rim)))
    rect(img, 1, 7, 14, 7, PLATE['1'])
    rect(img, 1, 8, 14, 9, PLATE['4'])
    window = [VERDIGRIS[k] for k in 'abcd'] if charged else [CASTING['3']] * 4
    rect(img, 5, 5, 10, 10, PLATE['6'])
    rect(img, 6, 6, 9, 9, window[1])
    dots(img, window[0], (6, 6), (7, 6), (6, 7))
    dots(img, window[2], (9, 7), (8, 9), (7, 8))
    dots(img, window[3], (9, 9), (9, 8))
    bolts(img, PLATE['0'], PLATE['6'], (2, 7), (13, 7))
    return img


def setting(stained: bool) -> Image.Image:
    """Mortared firebrick, a hoop round the top course; in front the copper salt has run down from the door."""
    img = buff_wall()
    hoop(img, 9, (2, 7, 12) if not stained else (1, 14))
    if stained:
        for x, y0, y1 in ((5, 10, 13), (6, 9, 12), (9, 10, 14), (10, 9, 11), (11, 11, 12)):
            for y in range(y0, y1 + 1):
                img.putpixel((x, y), mix(img.getpixel((x, y)), VERDIGRIS['b' if y < y1 else 'c'], 0.62))
        dots(img, VERDIGRIS['a'], (6, 10), (9, 11))
    return img


def setting_top() -> Image.Image:
    img = buff_wall()
    shadow(img, 0.4, (0, 2, 15, 13))
    return img


def blocks() -> dict[str, Image.Image]:
    return {'deacon_reactor_front': setting(True), 'deacon_reactor_side': setting(False), 'deacon_reactor_top': setting_top(),
            'deacon_retort': retort(False), 'deacon_retort_hot': retort(True), 'deacon_flange': flange(),
            'deacon_door': door(False), 'deacon_door_charged': door(True)}


def main() -> None:
    named = []
    for folder, group in ((BLOCK, blocks()), (ITEM, items())):
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
            named.append((name, img))
    save(atlas(named), PREVIEW / 'atlas_second_pass.png')
    print(f'{len(named)} second-pass textures painted: ' + ' '.join(name for name, _ in named))


if __name__ == '__main__':
    main()

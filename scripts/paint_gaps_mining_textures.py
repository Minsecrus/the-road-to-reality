#!/usr/bin/env python3
"""Paint the textures of what docs/034 added to mining, geology, dressing, power and knowledge (scripts/texture_requests/gaps_mining.md).

Run:  python scripts/paint_gaps_mining_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and preview sheets at
scripts/_texture_inspect/atlas_gaps_mining*.png. Same input, same output. Rocks are made like those of
paint_geology_textures.py: periodic noise for the ground, hand-placed mineral stamps on it, light from the top left.
"""
from __future__ import annotations

import random

from PIL import Image

from paint_forge_group_textures import IRON
from paint_gaps_early_textures import draw
from paint_geology_textures import blend, cells, dots, gabbro, host_skarn, noise, ranked, scatter, tiling_sheet
from paint_life_textures import pile
from paint_lime_group_textures import mix
from paint_m2_textures import art, atlas, pal, stamp
from paint_textures import BLOCK, CLEAR, ITEM, PREVIEW, WOOD, save

RGB = tuple[int, int, int]


# ---- items

STEEL = {**IRON, **pal(w=(255, 255, 255), h=(222, 230, 240), l=(168, 178, 194), m=(112, 122, 140), d=(64, 72, 90))}


def plug_and_feathers() -> Image.Image:
    """The plug between its two feathers, whose ears curl outward at the top."""
    return draw({**STEEL, 'a': IRON['h'], 'b': IRON['l'], 'c': IRON['m'], 'e': IRON['d']},
                '', '.....whhlm', '.....hllmd', '.aab.whlm.aab', 'abb..whlm..bbc', '.bbc.whlm.abc', '..bc.whlm.abc', '..bc.whlm.abc', '..bc.whlm.abc', '...bc.hl.abc',
                '...bc.hl.abc', '...bc.hl.abc', '...bce..abce', '....ce..bce', '....c....c')


def drill_steel() -> Image.Image:
    """A long bar: chisel bit at the lower left, the struck end mushroomed."""
    return draw(STEEL, '', '...........whl', '..........whllm', '...........llmmd', '..........hlmmd', '.........hlmmd', '........hlm.d', '.......hlm', '......hlm', '.....hlm', '....hlm',
                '..whlm', '.whhlm', '.whlmd', '.hlmd')


def pneumatic_drill() -> Image.Image:
    """Cast body on the diagonal, T-handle at the top, the hose coming off behind it, the steel in the chuck."""
    body = {**STEEL, **pal(a=(140, 144, 156), b=(98, 101, 113), c=(66, 68, 80), e=(42, 43, 52), y=(236, 200, 84), Y=(178, 138, 48), r=(74, 58, 52), R=(44, 34, 32))}
    return draw(body, '', '........ab', '.........bb..rr', '..........bbcrRr', '.........abbc..R', '........abbbcb.r', '.......abbbc.cbr', '......yabbcc..cb', '.....yYbbcc....c',
                '......Ybcce', '.....hlYce', '....hlm', '...hlm', '..hlm', '.hlm', '.lm')


def grinding_balls() -> Image.Image:
    ball = ('..hhl..', '.hwhll.', 'hwhllmm', 'hhllmmd', 'lllmmmd', '.lmmmd.', '..mdd..')
    small = ('.hhl.', 'hwhlm', 'hhllm', 'lllmd', '.mmd.')
    return pile(STEEL, (small, 6, 1), (ball, 0, 6), (small, 11, 7), (ball, 6, 8))


def blue_glass() -> Image.Image:
    """A pane tilted towards the light, see-through in the middle; its ground edge is paler."""
    pane = {**pal(e=(150, 190, 255), E=(92, 132, 226), d=(28, 44, 132)), 'w': (240, 248, 255, 255), 'g': (52, 86, 214, 190), 'G': (36, 62, 184, 205)}
    return draw(pane, '', '', '...eeeeeeeeeE', '...ewwgggggGE', '...ewgggggGgE', '...eggggggggE', '...egggggwggE', '...eggggwgggE', '...egggwggGgE', '...egggggggGE', '...eGgggggGGE',
                '...eggGggGGGE', '...EEEEEEEEEd')


def barometer() -> Image.Image:
    board = {**WOOD, **pal(y=(255, 236, 140), Y=(206, 164, 62), g=(214, 236, 240), q=(236, 240, 248), Q=(168, 178, 196), t=(66, 52, 40))}
    return draw(board, '', '.....HHHHL', '....HLLLLLM', '....HyygyyM', '....HytgtYM', '....HyygyyM', '....HytqtYM', '....HyyqyYM', '....HLLqLLM', '....HLLqLLM', '....HLLqLLM', '....HLLQLLM',
                '....HyqqQYM', '....HYqQQYM', '.....MMMMD')


def hand_plane() -> Image.Image:
    return draw({**WOOD, 'h': STEEL['h'], 'm': STEEL['m'], **pal(s=(250, 226, 172), S=(214, 178, 116))},
                '', '', '.......hm', '..s....hmL', '.sSs...Hhm...HL', '.S.sS..HLm..HLM', '..sS.S.HLLm.HLM', '......SHLLM.HLLM', '.HHHHHsHHLLHHLLM', '.HLLLLLSLLLLLLLM', '.HLMLLLLLLMMLLMM',
                '.LLLLLMMLLLLLLMM', '.MMMMMMMMMMMMMMD')


def items() -> dict[str, Image.Image]:
    return {'plug_and_feathers': plug_and_feathers(), 'drill_steel': drill_steel(), 'pneumatic_drill': pneumatic_drill(), 'grinding_balls': grinding_balls(),
            'blue_glass': blue_glass(), 'barometer': barometer(), 'hand_plane': hand_plane()}


# ---- rocks and ores

def nitre_earth_top() -> Image.Image:
    """Seen from above the bloom lies over the earth in patches."""
    img = ranked(blend((1, noise(803, 4, 4)), (0.5, noise(804, 16, 16))), ((126, 108, 88), 14), ((150, 134, 114), 16), ((206, 200, 186), 20), ((232, 230, 222), 30), ((255, 255, 255), 20))
    dots(img, (104, 88, 72), (3, 5), (11, 2), (8, 12), (14, 9))
    return img


def nitre_earth() -> Image.Image:
    """Dry cave earth; fine white needles stand out of its upper third and drift down in single hairs."""
    img = ranked(blend((1, noise(801, 5, 6)), (0.6, noise(802, 16, 16))), ((104, 88, 72), 18), ((126, 108, 88), 40), ((146, 127, 104), 30), ((166, 147, 122), 12))
    rng = random.Random('nitre earth')
    for x in range(16):
        reach = 2 + rng.randrange(4)
        for y in range(reach):
            tone = (255, 255, 255) if (x + y) % 3 == 0 else (228, 226, 218) if y < reach - 1 else (190, 180, 162)
            dots(img, tone, (x, y))
    for x, y in ((2, 8), (3, 9), (7, 7), (12, 8), (11, 9), (6, 12), (14, 12), (9, 14)):
        dots(img, (226, 222, 210), (x, y))
        dots(img, (92, 76, 62), (x + 1, y + 1))
    return img


def alunite_ore() -> Image.Image:
    img = ranked(blend((1, noise(811, 4, 5)), (0.4, noise(812, 16, 16))), ((204, 184, 178), 16), ((222, 204, 198), 36), ((236, 222, 216), 34), ((248, 239, 234), 14))
    stamp(img, pal(a=(190, 112, 74), b=(208, 146, 112)), art(
        '..........b.....', '..........a.....', 'b.........ab....', 'ab.........a....', '.a..........b...', '.ab..........a..', '..a..........ab.', '...b...........a',
        '...a............', '...ab...b.......', '.....a..a.......', '.....ab.ab......', '.......b.a......', '..........b.....', '..........a.....', '..........a.....'), 0, 0)
    dots(img, (178, 158, 154), (6, 3), (7, 4), (14, 11), (13, 10), (2, 14))
    return img


ICE = pal(_1=(255, 255, 255), _2=(236, 242, 248), _3=(212, 222, 234), _4=(178, 192, 210))


def cryolite_ore() -> Image.Image:
    """Blocky, glassy masses like wet ice, each with one bright face; brown siderite rhombs between them."""
    grid = cells(((3, 3), (10.5, 2.5), (14.5, 9), (7, 9.5), (1.5, 11.5), (11, 14)))
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            i, _, border, dx, dy = grid[y][x]
            tone = '4' if border < 0.8 else '1' if dx + dy < -2 - i % 2 else '3' if dx + dy > 2.5 else '2'
            img.putpixel((x, y), ICE[tone])
    dots(img, (255, 255, 255), (3, 4), (4, 3), (10, 4), (11, 3), (7, 11), (8, 10))
    scatter(img, pal(_1=(214, 164, 108), _2=(168, 112, 66), _3=(118, 74, 44)), [('.1.', '122', '.23'), ('12', '23'), ('12', '23')], 822)
    return img


def scheelite_ore() -> Image.Image:
    base = host_skarn()
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), mix(base.getpixel((x, y)), (30, 38, 34, 255), 0.42))
    honey = pal(_1=(255, 246, 206), _2=(240, 214, 146), _3=(208, 170, 96), _4=(152, 114, 60), _5=(58, 58, 44))
    scatter(img, honey, [('.122.', '12233', '22334', '.3445'), ('.12.', '1223', '2334', '.45.'), ('.12.', '1234', '.345'), ('12', '34'), ('12', '35'), ('2', '4')], 831)
    return img


def garnierite_ore() -> Image.Image:
    img = ranked(blend((1, noise(841, 5, 5)), (0.5, noise(842, 16, 16))), ((132, 88, 44), 18), ((158, 110, 58), 40), ((182, 134, 76), 30), ((204, 160, 100), 12))
    stamp(img, pal(a=(206, 242, 170), b=(134, 206, 120), c=(84, 158, 88), d=(48, 104, 62)), art(
        '..........abc...', '.ab........bbc..', 'abbbc......dbbc.', 'bbbcd.......dbb.', 'dbcd.........db.', '.dd..........dbc', 'c.....abb.....db', 'd....abbbbc....d',
        '....abbcbbbc....', '....bbbbbcd.....', '....dbbcdd......', '.....dbbc.......', '......dbbc...ab.', '.......dbb..abbc', '........dbc.dbcd', '.........bbc.dd.'), 0, 0)
    return img


def pentlandite_ore() -> Image.Image:
    img = gabbro().convert('RGBA')
    metal = pal(_1=(255, 246, 214), _2=(226, 204, 156), _3=(188, 160, 114), _4=(138, 112, 80), _5=(74, 60, 50), g=(204, 204, 196))
    big = ('..1223..', '.1122334', '112g2334', '12223345', '.2333g45', '.334445.', '...55...')
    mid = ('.122.', '12g34', '22335', '.345.')
    scatter(img, metal, [big, big, mid, mid, ('12', '34'), ('23', '45')], 851, 0.15)
    return img


def crust(points: tuple, light: tuple[RGB, ...], crack: RGB, seed: int) -> Image.Image:
    """Dried polygons with a raised, lit rim to the upper left of each crack."""
    grid, grain = cells(points), noise(seed, 16, 16)
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            _, _, border, dx, dy = grid[y][x]
            if border < 0.75:
                color = crack
            else:
                tone = 0 if border < 2 and dx + dy < 0 else 2 if border < 2 else 1
                color = light[min(3, tone + (grain[y][x] > 0.78))]
            img.putpixel((x, y), (*color, 255))
    return img


def natron_crust() -> Image.Image:
    img = crust(((3.5, 2.5), (11, 3.5), (15, 10.5), (7.5, 9.5), (2, 13), (11.5, 15)), ((252, 250, 244), (232, 229, 220), (212, 207, 196), (194, 188, 176)), (140, 130, 116), 861)
    dots(img, (255, 255, 255), (5, 4), (12, 5), (8, 11), (3, 13), (13, 12))
    return img


def borax_crust() -> Image.Image:
    img = ranked(blend((1, noise(871, 4, 5)), (0.5, noise(872, 16, 16))), ((112, 110, 104), 24), ((132, 129, 121), 44), ((150, 147, 138), 32))
    glass = pal(_1=(255, 255, 255), _2=(236, 242, 244), _3=(204, 216, 224), _4=(156, 170, 182), _5=(98, 100, 102))
    stub, block, small = ('.112.', '11223', '12233', '12334', '.3445'), ('1122', '1223', '2334', '.455'), ('12', '34')
    scatter(img, glass, [stub, stub, stub, block, block, block, block, small, small, small], 873, 0.12)
    return img


def mirabilite_crust() -> Image.Image:
    """Long clear needles criss-crossing over their own flour."""
    img = ranked(blend((1, noise(881, 4, 4)), (0.7, noise(882, 16, 16))), ((206, 212, 218), 22), ((224, 229, 233), 40), ((240, 243, 245), 38))
    px = img.load()
    for (x0, y0), (dx, dy), n in (((1, 13), (1, -1), 11), ((6, 15), (1, -1), 9), ((2, 2), (2, 1), 6), ((9, 9), (2, 1), 5), ((14, 1), (0, 1), 8), ((3, 6), (1, 0), 7), ((0, 9), (1, 1), 6)):
        for i in range(n):
            x, y = x0 + dx * i, y0 + dy * i
            for step in range(max(1, abs(dx))):
                px[(x + step) % 16, y % 16] = (255, 255, 255, 255)
                px[(x + step) % 16, (y + 1) % 16] = (150, 172, 196, 255)
    return img


def quartz_sand() -> Image.Image:
    img = ranked(blend((0.5, noise(891, 4, 8)), (1, noise(892, 16, 16))), ((216, 210, 198), 16), ((232, 227, 217), 42), ((242, 239, 231), 32), ((252, 250, 245), 10))
    dots(img, (255, 255, 255), (3, 2), (11, 5), (6, 9), (14, 12), (2, 14))
    dots(img, (196, 188, 174), (8, 3), (13, 8), (4, 11), (9, 14), (0, 6))
    return img


def diatomite() -> Image.Image:
    """Chalky, very fine lake bed: thin level laminae, a few darker silt partings."""
    img = ranked(blend((1, noise(893, 2, 16)), (0.45, noise(894, 16, 16))), ((206, 202, 186), 18), ((222, 219, 205), 40), ((234, 232, 221), 32), ((245, 244, 236), 10))
    for y, spans in {3: ((0, 6), (10, 13)), 8: ((4, 11),), 13: ((0, 2), (7, 15))}.items():
        for start, end in spans:
            dots(img, (184, 178, 158), *((x, y) for x in range(start, end + 1)))
    return img


def salt_spring() -> Image.Image:
    img = ranked(blend((1, noise(901, 3, 6)), (0.25, noise(902, 16, 16))), ((112, 140, 126), 24), ((130, 158, 142), 42), ((150, 176, 158), 26), ((178, 200, 182), 8))
    for x, y in ((5, 5), (10, 9), (6, 11)):  # rings where it wells up
        dots(img, (206, 224, 208), (x, y), (x + 1, y), (x - 1, y + 1))
        dots(img, (92, 120, 110), (x + 2, y + 1), (x, y + 2), (x + 1, y + 2))
    return img


def salt_spring_rim() -> Image.Image:
    img = ranked(blend((1, noise(911, 5, 5)), (0.6, noise(912, 16, 16))), ((84, 68, 54), 26), ((104, 86, 68), 44), ((122, 103, 82), 30))
    salt = pal(_1=(255, 255, 255), _2=(236, 234, 228), _3=(206, 202, 194), _4=(150, 140, 126))
    scatter(img, salt, [('.112.', '11223', '.2334'), ('.12.', '1123', '2334'), ('112', '234'), ('112', '234'), ('12', '34'), ('12', '34'), ('1', '3'), ('1', '3')], 913)
    return img


def sulfur(molten: bool) -> Image.Image:
    if molten:  # honey-red melt with light streaks down the fall
        return ranked(blend((1, noise(921, 8, 3)), (0.2, noise(922, 16, 16))), ((170, 72, 18), 18), ((214, 112, 26), 40), ((244, 160, 44), 30), ((255, 214, 96), 12))
    return ranked(blend((1, noise(923, 5, 5)), (0.4, noise(924, 16, 16))), ((196, 158, 34), 16), ((228, 194, 52), 42), ((246, 220, 88), 30), ((255, 243, 160), 12))


def dim_torch() -> Image.Image:
    """The vanilla layout: stick in columns 7-8 from row 8, a small dull flame on it, a wisp of smoke above."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y in range(9, 16):
        for x, key in ((7, 'L'), (8, 'M')):
            img.putpixel((x, y), WOOD['D' if (x + y) % 5 == 0 else key])
    for (x, y), tone in {(7, 8): (150, 62, 24), (8, 8): (96, 38, 22), (7, 7): (232, 134, 44), (8, 7): (190, 86, 30), (7, 6): (206, 98, 34), (8, 6): (146, 62, 28)}.items():
        img.putpixel((x, y), (*tone, 255))
    for (x, y), tone in {(8, 5): (92, 88, 90), (7, 4): (120, 116, 118), (8, 2): (146, 143, 146)}.items():
        img.putpixel((x, y), (*tone, 255))
    return img


def rocks() -> dict[str, Image.Image]:
    return {'nitre_earth': nitre_earth(), 'nitre_earth_top': nitre_earth_top(), 'alunite_ore': alunite_ore(), 'cryolite_ore': cryolite_ore(), 'scheelite_ore': scheelite_ore(), 'garnierite_ore': garnierite_ore(),
            'pentlandite_ore': pentlandite_ore(), 'natron_crust': natron_crust(), 'borax_crust': borax_crust(), 'mirabilite_crust': mirabilite_crust(), 'quartz_sand': quartz_sand(), 'diatomite': diatomite(),
            'salt_spring': salt_spring(), 'salt_spring_rim': salt_spring_rim(), 'sulfur_cake': sulfur(False), 'sulfur_molten': sulfur(True)}


def main() -> None:
    solid, sprites = rocks(), items()
    for name, img in solid.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f'{name} is not fully opaque')
    files = {BLOCK: {**solid, 'dim_torch': dim_torch()}, ITEM: sprites}
    for folder, group in files.items():
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
    save(atlas([pair for group in files.values() for pair in group.items()], scale=8), PREVIEW / 'atlas_gaps_mining.png')
    save(tiling_sheet(list(solid.items())), PREVIEW / 'atlas_gaps_mining_tiling.png')
    print(f'{sum(len(group) for group in files.values())} mining gap textures painted')


if __name__ == '__main__':
    main()

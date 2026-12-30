#!/usr/bin/env python3
"""Paint the textures of what docs/034 added to the early modules (scripts/texture_requests/gaps_early.md, and the
docs/020 gaps at the end of each table of life.md).

Run:  python scripts/paint_gaps_early_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and preview sheets at
scripts/_texture_inspect/atlas_gaps_early*.png. Same input, same output. Palettes and helpers are those of the older
scripts; item maps hold the interior only, the outline is added.
"""
from __future__ import annotations

import random

from PIL import Image

from paint_forge_group_textures import FIRED_CLAY, IRON, JAR, JAR_PALETTE, RAW_CLAY
from paint_life_textures import (
    ASH, BONE, CLOTH, DOME, GRASS, GREEN, LEATHERS, PEELED, ROPE, WITHE, clip, grown, heap, mirror, outline, pile, ramp, speckle, stroke,
)
from paint_lime_group_textures import CROCK, CROCK_FIRED, GLASS, MORTAR_BOARD, MORTAR_LIME, brickwork, dots, mix, rect, runs
from paint_m2_textures import COPPER, atlas, pal
from paint_metals_group_textures import BRASS
from paint_power_group_textures import per_pixel, planks
from paint_settlement_group_textures import well_curb
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, WOOD, paint, save

RGBA = tuple[int, int, int, int]
WHITE: RGBA = (255, 255, 255, 255)


def draw(palette: dict, *lines: str) -> Image.Image:
    """A map with its right and lower margins left off, outlined."""
    assert len(lines) <= 16 and all(len(line) <= 16 for line in lines), [line for line in lines if len(line) > 16]
    full = [line.ljust(16, '.') for line in lines] + ['.' * 16] * (16 - len(lines))
    return outline(paint(palette, tuple(full)))


def loose(shades: dict, shapes: tuple, places: tuple) -> Image.Image:
    """Kernels lying over one another, told apart by their own shading; one outline round the whole heap."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i, (x, y) in enumerate(places):
        clip(img, shades, shapes[i % len(shapes)], x, y)
    return outline(img)


# ---------------------------------------------------------------------------
# Items: lime and glass, bronze, lead and silver
# ---------------------------------------------------------------------------

BELL = ('.......ab', '......a..c', '......abbc', '....aabbbccd', '...aabbbbbccd', '...aabbbbbccd', '...aabbbbbccd', '...aabbbbbccd', '...aabbbbbccd',
        '..aabbbbbbbccd', '..aabbbbbbbccd', '.aabbbbbbbbbccd', '.eddddddddddde')
MOLD = ('......aaab', '....aaXXXXbb', '...aaXXxxXXbc', '...abaaaaabbc', '..aabbbbbbbbcc', '..abbbbbbbbbcc', '.aabbbbbbbbbbcc',
        '.abbbbcbbbbbbcd', '.abbbbbbbbbcbcd', '.abbbbbbbbbbccd', '.bbbcbbbbbbbccd', '..bbbbbbbbcccd', '..ccbbbbbcccdd', '...dcccccdddd')
LITHARGE = ramp((255, 226, 112), (250, 184, 58), (222, 136, 34), (172, 92, 26), (120, 58, 20))
AMALGAM = ramp((255, 255, 255), (222, 228, 238), (182, 190, 206), (138, 146, 166), (94, 100, 122))


def wood_tar() -> Image.Image:
    """The pottery jar, full to the lip with tar; one run of it down the side."""
    rows = [row.replace('XXXXXX', 'TwtTTT') for row in JAR]
    img = outline(paint({**JAR_PALETTE, **pal(T=(40, 30, 32), t=(78, 62, 62), w=(214, 206, 210))}, tuple(rows)))
    for y, tone in zip(range(3, 11), 'tTtTtTTT'):
        img.putpixel((9, y), {'t': (78, 62, 62, 255), 'T': (40, 30, 32, 255)}[tone])
        img.putpixel((10, y), (30, 22, 25, 255) if y < 9 else img.getpixel((10, y)))
    dots(img, (214, 206, 210, 255), (9, 8))
    return img


def raw_lime_mortar() -> Image.Image:
    """The lime mortar of the older board, sandier, with the hard white grains of unslaked lime that will pop."""
    sand = {**MORTAR_LIME, **pal(_1=(222, 208, 180), _2=(196, 180, 150), _3=(164, 148, 120), _4=(128, 112, 90), g=(164, 148, 120))}
    img = paint(sand, MORTAR_BOARD)
    for x, y in ((6, 5), (9, 7), (5, 8), (11, 9), (7, 9), (3, 9)):
        dots(img, (112, 98, 80, 255), (x + 1, y + 1))
        dots(img, WHITE, (x, y), (x + 1, y))
    return img


def barilla() -> Image.Image:
    img = outline(heap(ramp((236, 236, 230), (212, 213, 208), (184, 186, 183), (152, 155, 154), (118, 121, 123)), DOME, 0.5, 'barilla'))
    slag = ramp((150, 156, 160), (96, 102, 108), (64, 68, 76), (42, 44, 52))
    img.alpha_composite(pile(slag, (('.12.', '1233', '2344'), 2, 11), (('.11.', '1223', '2344', '.44.'), 9, 7), (('12', '34'), 6, 9), (('122', '234'), 11, 12)))
    return img


def borax() -> Image.Image:
    shades = ramp((255, 255, 255), (236, 242, 246), (208, 219, 229), (172, 187, 203), (132, 149, 171))
    tall = ('..11..', '.1122.', '111223', '112233', '112233', '112233', '122334', '.2344.')
    broad = ('.1112..', '1111223', '1122233', '1122334', '1223344', '.23344.')
    small = ('.12.', '1123', '1233', '2334', '.34.')
    return pile(shades, (tall, 6, 1), (small, 1, 5), (broad, 1, 8), (broad, 8, 8), (small, 6, 10))


def glassmakers_soap() -> Image.Image:
    return draw({**CLOTH, **pal(s=(112, 104, 120), m=(68, 62, 76), d=(38, 34, 44))},
                '', '..1.........12', '.1112....111223', '..111222112223', '..1122mm222223', '...12mssm2223', '...1mssmdd223', '..11msmddd222',
                '..1mssmddddm22', '.112mmdddddd223', '.1222dmddmd22233', '..2332222223334', '...333..333344', '....3.....44')


def magnifier() -> Image.Image:
    """Lens in a turned wooden ring, the handle to the lower left."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i in range(6):
        for dx, key in enumerate('HLM'):
            img.putpixel((1 + i + dx, 14 - i), WOOD[key])
    for y in range(16):
        for x in range(16):
            dx, dy = x - 9.5, y - 5.5
            radius = (dx * dx + dy * dy) ** 0.5
            if radius <= 3.4:
                img.putpixel((x, y), GLASS['w'] if (x, y) in ((8, 3), (7, 4), (7, 5), (8, 4), (11, 8)) else GLASS['G'] if dx + dy > 2.5 else GLASS['g'])
            elif radius <= 4.8:
                img.putpixel((x, y), WOOD['H' if dx + dy < -2.5 else 'M' if dx + dy > 2.5 else 'L'])
    return outline(img)


def litharge() -> Image.Image:
    """Scales like roof tiles on a heap, each with a lit edge."""
    img = heap(LITHARGE, DOME, 0.2, 'litharge')
    for row, y in enumerate(range(5, 14, 2)):
        for x in range(1 + row % 2 * 2, 15, 4):
            if img.getpixel((x, y))[3] and img.getpixel((min(15, x + 2), y))[3] and y < 13:
                tone = 1 + (x > 6) + (x > 10)
                clip(img, LITHARGE, (f'{tone}{tone}{tone + 1}', f'.{tone + 2}{tone + 2}'), x, y)
    return outline(img)


def amalgam() -> Image.Image:
    return draw({**AMALGAM, 'w': WHITE}, '', '', '......1122', '....11122233', '...1w112223334', '..11ww12232334', '..11w1222323344', '.11122233222344', '.12222322223344',
                '.12332222233445', '.22322223334445', '..2223333344455', '..3333334444', '....444455')


def brass_fitting() -> Image.Image:
    parts = {**BRASS, 'w': (255, 255, 224, 255), 'X': (62, 46, 22, 255)}
    bushing = ('..hhhh..', '.hXXXXm.', '.hhXXmm.', '.lhhlmm.', '.lhllmd.', '.lhllmd.', 'hwhlllmd', '.lllmmd.')
    nut = ('..hhhl..', '.hwhlmm.', 'hhXXXXmm', 'hlXXXXmd', 'hlXXXXmd', 'llhXXmmd', '.llmmmd.', '..mmdd..')
    return pile(parts, (bushing, 1, 1), (nut, 7, 7))


# ---------------------------------------------------------------------------
# Items: crops and food
# ---------------------------------------------------------------------------

RICE = ramp((255, 240, 186), (236, 206, 128), (206, 164, 84), (156, 114, 54))
KERNEL = ramp((255, 226, 132), (240, 182, 72), (204, 134, 44), (148, 88, 30))
HEAPED = ((7, 3), (5, 5), (9, 5), (3, 7), (7, 7), (11, 7), (2, 9), (5, 9), (9, 9), (12, 9), (1, 11), (4, 11), (7, 11), (10, 11), (12, 11))


def cotton_seeds() -> Image.Image:
    seed = {**ramp((150, 112, 84), (102, 72, 54), (68, 46, 38), (44, 30, 28)), **pal(w=(255, 255, 255), W=(214, 216, 222))}
    one, two = ('.ww..', 'w12W.', 'w1223', '.2334', '..34.'), ('..wwW', '.122W', '12233', '2334.', '.44..')
    return pile(seed, (one, 6, 0), (two, 1, 4), (one, 10, 4), (two, 5, 7), (one, 1, 10), (two, 10, 10))


def cotton_fiber() -> Image.Image:
    return draw({**ramp((255, 255, 255), (232, 236, 242), (202, 209, 220), (164, 173, 190)), **pal(b=(150, 108, 62), B=(98, 66, 40))},
                '', '......111', '....1111122', '...11111222111', '..1111122211112', '..1111221111122',
                '.11122111111122', '.112111111221223', '.12111112221223', '.11111122111223', '..1112221112233', '...223b2222333', '....bb.bBb.3b', '.....bbBBbb', '......bB')


def millet() -> Image.Image:
    """One nodding ear: the stem comes up from the lower left and the head hangs over to the right."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    stroke(img, GREEN['2'], (3, 14), (4, 8), (6, 4), (9, 2))
    stroke(img, GREEN['3'], (4, 14), (5, 9))
    stroke(img, GREEN['1'], (4, 11), (1, 8))
    head = ramp((255, 238, 136), (244, 204, 74), (210, 156, 44), (154, 104, 32))
    for x, y in ((8, 1), (10, 2), (8, 3), (11, 4), (9, 5), (12, 6), (10, 7), (12, 8), (10, 9), (12, 10), (11, 12)):
        clip(img, head, ('12', '34') if x < 11 else ('23', '34'), x, y)
        dots(img, head['1'], (x, y))
    return outline(img)


def rapeseed() -> Image.Image:
    seed = ramp((176, 166, 178), (92, 80, 96), (58, 48, 62), (36, 28, 40))
    return pile(seed, *((('122', '233', '334') if i % 3 else ('12', '34'), x, y) for i, (x, y) in enumerate(
        ((7, 2), (3, 4), (10, 4), (6, 6), (1, 8), (10, 8), (13, 7), (4, 10), (8, 11), (12, 12)))), (('.2.', '213', '.3.'), 1, 12))


def sesame() -> Image.Image:
    seed = ramp((255, 252, 234), (244, 230, 194), (218, 196, 150), (170, 144, 102))
    up, side, slant = ('.1.', '122', '123', '.3.'), ('.112', '1223', '.33.'), ('11.', '122', '.23')
    return pile(seed, (up, 6, 1), (side, 10, 3), (slant, 2, 4), (up, 6, 6), (side, 1, 9), (slant, 10, 8), (up, 13, 7), (side, 5, 12), (up, 11, 11))


def sugar_beet() -> Image.Image:
    return draw({**ramp((255, 252, 240), (236, 226, 204), (204, 188, 160), (158, 138, 112)), **pal(g=(138, 196, 78), G=(82, 142, 50), D=(48, 96, 38), p=(196, 120, 132))},
                '..g...g....g', '.ggG..gG..ggG', '..gGG.gG.gGG', '...gGDgGDgG', '....GDgGDGD', '.....DGGDDp', '....1122233', '...112222334', '...112222334', '...221222334',
                '...112223334', '....1322334', '....112234', '.....12334', '......234', '.......3')


def butter() -> Image.Image:
    return draw(ramp((255, 250, 200), (255, 236, 146), (240, 208, 98), (204, 162, 62), w=(255, 255, 236)),
                '', '', '', '....1w11111111', '...1w111111111', '..1111113111133', '.11111131111333', '.22222232222333', '.22222232222333', '.2w222232222333', '.22222232222333',
                '.2222223222233', '.333333433333')


def cheese() -> Image.Image:
    return draw(ramp((255, 240, 156), (252, 212, 92), (222, 168, 56), (170, 116, 40), r=(196, 128, 62), R=(138, 82, 42), h=(196, 140, 44), H=(255, 228, 124)),
                '', '', '..........rr', '........111rr', '......111111r', '....11111111rr', '..11111111111r', '.1111111111111r', '.2222222222222R', '.22hh222222222R',
                '.22hH2222hh222R', '.222222h22H222R', '.22222222222hhR', '.rrrrrrrrrrrrRR')


def flatbread() -> Image.Image:
    dough = ramp((255, 236, 190), (238, 204, 144), (208, 164, 102), (158, 112, 64), s=(150, 90, 44), S=(98, 56, 32))
    return draw(dough, '', '', '.....111112', '...1111221122', '..111s12211s123', '..11sSs11122s22', '.111ss111221122', '.12111221ssS1223', '.112211112ss223', '.1s1121s1112223',
                '..1ss111s222s33', '..2221112222333', '...4333223334', '.....444444')


def fried_meat() -> Image.Image:
    return draw(ramp((236, 168, 104), (190, 112, 58), (142, 74, 38), (96, 46, 28), w=(255, 236, 196), f=(248, 214, 150), F=(214, 164, 96)),
                '', '', '....ffff', '..ff1122ff', '.ff1w22312ff', '.f1w22322312ff', '.f122322231222f', '.f12322w2312223', '.F2322w23122323',
                '..F322231223233', '...F33222332334', '....FF33333344F', '......FF4444FF', '........FFFF')


def potted_meat() -> Image.Image:
    cap = ['....kkkkkkkk....', '...kwwwwwwwvk...', '..kwwwwwwwvvVk..', '...kvwvvvvVVk...']
    return paint({**CROCK_FIRED, **pal(w=(255, 253, 242), v=(240, 230, 206), V=(204, 188, 158))}, tuple(cap + list(CROCK[4:])))


# ---------------------------------------------------------------------------
# Items: textiles, tools, protection
# ---------------------------------------------------------------------------

def folded(shades: dict, weave) -> Image.Image:
    """A folded length of cloth, the shape of the older `cloth` sprite with a weave of its own."""
    rows = []
    for y, (x0, x1) in enumerate(((4, 13), (3, 13), (3, 13), (2, 13), (2, 13), (1, 12), (1, 12)), 2):
        rows.append('.' * x0 + ''.join(weave(x, y) for x in range(x0, x1 + 1)) + '34'[y > 5] * (14 - x1 if y > 2 else 0))
    edge = ['.33333333333343', '.' + ''.join(weave(x, 9) for x in range(1, 12)) + '343', '.44444444444434', '.' + ''.join(weave(x, 11) for x in range(1, 12)) + '34', '.444444444444']
    return draw(shades, '', '', *rows, *edge)


def felt() -> Image.Image:
    return draw(ramp((248, 246, 240), (226, 222, 214), (198, 193, 186), (160, 155, 150), (120, 116, 114)),
                '', '', '....1.111.11.1', '...11121112111', '...121111112111', '..1111121111123', '..1121111121134', '.11111112111234', '.12111211112344',
                '.32323323233444', '.33433343343445', '.4344434434445', '..4.44.444.5')


def asbestos_fibre() -> Image.Image:
    """Silky fibres standing on the chip of serpentine they grew in."""
    return draw(ramp((244, 250, 240), (206, 220, 206), (160, 180, 166), (116, 138, 126), a=(110, 142, 104), b=(76, 106, 78), c=(50, 74, 58)),
                '', '..1..1.12..2.2', '..12.1212.12.3', '...12121231223', '...1212132123', '...1213213233', '....12132123', '....12132133', '....21321324', '.....213213',
                '.....baabbc', '....baabbbcc', '....bbabbccc', '.....bbcccc')


def flail() -> Image.Image:
    """The staff on the usual diagonal, the beater hanging from its thong."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i in range(11):
        for dx, key in enumerate('HLM'):
            img.putpixel((i + dx, 14 - i), WOOD[key])
    for y in range(6, 14):
        for dx, key in enumerate('HLM'):
            img.putpixel((12 + dx, y), WOOD['L' if key == 'H' and y in (8, 11) else key])
    img = outline(img)
    for x, y, tone in ((11, 3, 'a'), (12, 2, 'a'), (13, 3, 'b'), (13, 4, 'c'), (13, 5, 'c')):
        img.putpixel((x, y), LEATHERS[tone])
    return img


def bone_fish_hook() -> Image.Image:
    return draw({**BONE, **{key.upper(): ROPE[key] for key in 'abcd'}},
                '', '..........AABB', '.........A....B', '........AB....B', '........BAC...B', '........12...C', '........12..C', '........12', '....1...12', '...112..13',
                '...12...23', '...12...23', '...122.223', '....22223', '.....334')


def obsidian_flake() -> Image.Image:
    return draw(ramp((132, 124, 156), (78, 70, 98), (48, 41, 62), (28, 23, 38), w=(246, 242, 255), v=(186, 176, 216)),
                '', '...........vw', '..........v2w', '.........v13w', '........v124w', '.......v1243w', '......v12433w', '.....v124334w', '....v1243344w', '....11433444w',
                '...12344334w', '...1244334w', '..1243444w', '..234444w', '...344ww')


def plough(h: tuple, l: tuple, m: tuple, d: tuple) -> Image.Image:
    """The wooden ard with a metal share socketed over its point."""
    return draw({**WOOD, **pal(h=h, l=l, m=m, d=d)},
                '', 'HHL..........HL', '.LLM.......HHLM', '..HLM....HHLLM', '..HLM...HLLMM', '...HLM.HLLM', '...HLMHLLM', '....HLLLM', '....HLLMM', '....HLLM', '....HLLhhl',
                '.....HLhhllm', '......hhlllmm', '......hllllmmmm', '.......mmmmdddd')


def iron_sickle() -> Image.Image:
    return draw({**WOOD, 'h': IRON['h'], 'l': IRON['l'], 'm': IRON['m'], 'd': IRON['d'], 'w': IRON['w']},
                '', '.....whhhh', '...whhlllmmm', '..whl.....lmm', '..h.........lmm', '............lmm', '............hlm', '............hlm', '...........whlm', '...........hlm',
                '.........whlmd', '.......HHhlmd', '......HLMmd', '.....HLM', '....HLM', '....LM')


def filter_mask() -> Image.Image:
    img = draw(CLOTH, '', '.2............2', '.3............3', '..2..........3', '..311111112223', '...1111111222', '...1111112222', '...3333333344', '...1111112222', '...1111122223',
               '...3333333444', '....11122223', '..3..122223..4', '.3............4')
    img.alpha_composite(pile(IRON, (('..hhl..', '.hddmm.', 'hdmdmdm', 'hmdmdmd', 'ldmdmdd', '.lmdmd.', '..mdd..'), 5, 8)))
    return img


def waxed_apron() -> Image.Image:
    wax = {**pal(a=(250, 226, 146), b=(222, 188, 98), c=(184, 146, 66), d=(130, 98, 44), w=(255, 252, 224)), 's': ROPE['a'], 'S': ROPE['c']}
    return draw(wax, '', '......SssS', '.....S....S', '.....aabbbc', '.....awbbbc', '.....awbbbc', '.sSsaawbbbccSsS', '...aawbbbbbcc', '...awbbbbwbbc', '...awddddddbc', '...abdaawbdbc',
                '...abdawbbdbc', '...abbddddbcc', '...bbbbbwbccd', '...cccccccddd')


def goggles() -> Image.Image:
    lens = {**LEATHERS, **pal(w=(255, 255, 255), g=(168, 214, 222), j=(112, 164, 182), J=(70, 114, 138))}
    return draw(lens, '', '....dccccccd', '..dc........cd', '.c............d', '..abbb....abbb', '.aggjjb..aggjjc', 'agwggjjbagwggjjc', 'agwgjjjcagwgjjjc', 'aggjjjJccgjjjjJd',
                'bgjjjJJd.bjjjJJd', '.bjJJJd..bjJJJd', '..cddd....cddd')


def items() -> dict[str, Image.Image]:
    wax = pal(a=(255, 232, 140), b=(244, 200, 88), c=(212, 156, 54), d=(160, 108, 38), e=(212, 156, 54))
    rough = pal(a=(230, 164, 108), b=(192, 120, 72), c=(150, 88, 54), d=(104, 60, 40), e=(230, 164, 108))
    sooty = {**FIRED_CLAY, 'X': (30, 22, 22, 255), 'x': (14, 10, 12, 255)}
    twill = lambda x, y: '1223'[(x + 2 * (y % 2)) % 4]
    fine = lambda x, y: '1' if (x + y) % 7 < 2 else '23'[(x + y) % 2]
    long_grain, short_grain, upright = ('.112', '1223', '.33.'), ('12', '23', '34'), ('.12', '123', '234')
    dull = draw(rough, '', *BELL, '.......cdd')
    dots(dull, rough['c'], (6, 6), (8, 8), (5, 10), (9, 11))
    dots(dull, rough['a'], (7, 7), (9, 9))
    model = draw(wax, '', '......abbc', '......abbc', '.......bc', *BELL[3:])
    return {
        'raw_lime_mortar': raw_lime_mortar(), 'barilla': barilla(), 'borax': borax(), 'glassmakers_soap': glassmakers_soap(), 'magnifier': magnifier(),
        'wood_tar': wood_tar(), 'bell_wax_model': model, 'raw_bell_mold': draw(RAW_CLAY, '', *MOLD), 'bell_mold': draw(sooty, '', *MOLD), 'dull_bell': dull,
        'litharge': litharge(), 'amalgam': amalgam(), 'brass_fitting': brass_fitting(),
        'rice': loose(RICE, (long_grain, upright, long_grain), HEAPED), 'cotton_seeds': cotton_seeds(), 'cotton_fiber': cotton_fiber(), 'millet': millet(),
        'rapeseed': rapeseed(), 'sesame': sesame(), 'sugar_beet': sugar_beet(),
        'threshed_grain': loose(KERNEL, (('.12.', '1223', '.34.'), ('12', '23', '34'), ('.12', '223', '34.')), HEAPED),
        'flail': flail(), 'bone_fish_hook': bone_fish_hook(), 'felt': felt(),
        'canvas': folded(ramp((226, 198, 146), (200, 168, 114), (166, 134, 86), (120, 92, 58)), twill),
        'asbestos_fibre': asbestos_fibre(), 'asbestos_cloth': folded(ramp((246, 252, 244), (210, 222, 210), (180, 196, 184), (128, 148, 138)), fine),
        'butter': butter(), 'cheese': cheese(), 'flatbread': flatbread(), 'fried_meat': fried_meat(), 'potted_meat': potted_meat(),
        'obsidian_flake': obsidian_flake(),
        'copper_plough': plough((255, 190, 140), COPPER['h'][:3], COPPER['l'][:3], COPPER['m'][:3]),
        'iron_plough': plough(IRON['h'][:3], IRON['l'][:3], IRON['m'][:3], IRON['d'][:3]),
        'iron_sickle': iron_sickle(), 'filter_mask': filter_mask(), 'waxed_apron': waxed_apron(), 'goggles': goggles(),
    }


# ---------------------------------------------------------------------------
# Crops: four stages each, no outline
# ---------------------------------------------------------------------------

def field(palette: dict, *stages: tuple) -> list[Image.Image]:
    return [grown(palette, *stage) for stage in stages]


def spread(plant: tuple, places: tuple) -> tuple:
    """The same plant at several places, every other one mirrored."""
    return tuple((plant if i % 2 == 0 else mirror(plant), x, 16 - len(plant) - lift) for i, (x, lift) in enumerate(places))


PADDY = {**ramp((176, 224, 96), (124, 190, 66), (80, 146, 52), (48, 100, 42)), **{k: GRASS[k] for k in 'aged'}}
RICE_0 = ('1..1.', '.1.21', '.212.', '..23.')
RICE_1 = ('1....1.', '.1..1.1', '.21.2.1', '1.2.21.', '.1223.2', '..2323.', '..233..', '...33..')
RICE_2 = ('...11..', '..1..1.', '1.2..1.', '.12..21', '..2.12.', '1.212..', '.2.23.1', '..3232.', '..2323.', '..333..', '...34..', '...4...')
RICE_3 = ('..aag..', '.g..ea.', '.g...ag', '.2...ea', 'g.g..ag', '.1g...e', '..2g...', 'g..2..1', '.1.2.1.', '..2222.', '..e23..', '..d33..', '...3d..', '...dd..')

SHRUB = {**ramp((146, 194, 92), (100, 154, 64), (66, 114, 50), (42, 78, 38)), **pal(w=(255, 255, 255), W=(214, 220, 230), b=(142, 102, 62), B=(94, 66, 44),
                                                                                    f=(255, 240, 176), F=(240, 196, 150), o=(182, 160, 78), O=(140, 112, 58))}
LOBED = ('1.1.1', '12121', '.223.', '..3..')
COTTON_0 = ('11.12', '12323', '..3..', '..3..')
COTTON_1 = ('...1.1.', '1.1121.', '1212231', '.22.3.1', '..3323.', '...33..', '...3...', '...3...')
COTTON_STEMS = ('...B...', '.B.b.B.', '..Bb.B.', '...bB..', '...b...', '.B.b...', '..Bb.B.', '...bB..', '...b...', '...B...', '...B...')
BOLL = ('.wwW.', 'wwwwW', 'wwWwW', '.bWb.', '..B..')
BLOSSOM = ('fF', 'Ff')

GRASSY = {**ramp((150, 190, 84), (104, 150, 60), (70, 112, 48), (44, 76, 36)), **pal(y=(255, 226, 104), Y=(230, 174, 54), z=(178, 122, 40), s=(196, 172, 92), S=(150, 122, 60))}
MILLET_1 = ('..1..', '1.2.1', '.12.1', '..21.', '1.2..', '.13..', '..3.1', '..31.', '..3..')
MILLET_2 = ('...11', '..1.2', '1.2..', '.12..', '..2.1', '..31.', '1.3..', '.13.1', '..31.', '..3..', '..4..', '..4..')
MILLET_3 = ('..sss.', '.s..yY', '.s.yYz', 'S..Yyz', '1S.yYz', '.2.Yz.', '.3..z.', 's3.1..', '.S1...', '.3s..1', '.3..1.', '.31S..', '.4S...', '.S....', '.S....')

RAPE = {**ramp((158, 202, 128), (112, 164, 100), (76, 126, 80), (48, 88, 60)), **pal(y=(255, 240, 92), Y=(250, 206, 40), z=(206, 152, 28))}
RAPE_0 = ('1.11.', '12122', '.232.', '..3..')
RAPE_1 = ('..11...', '11222.1', '1222122', '.233223', '..3323.', '...33..', '...3...')
RAPE_2 = ('...1...', '..121..', '...2.y.', '.1.2.21', '..122..', '...2.1.', '11.32..', '12232..', '.2333.1', '...3.12', '...322.', '...4...')
RAPE_3 = ('..yy...', '.yYyYy.', 'yYzYyYy', '.zyYyYz', 'yYyzYy.', '.Yz2zYy', '..z2.z.', '...22..', '.1.2.1.', '..122..', '11.3.12', '.2232..', '...33..', '...3...', '...4...')

OIL = {**ramp((164, 204, 104), (118, 168, 74), (82, 128, 58), (54, 90, 44)), **pal(f=(255, 246, 252), F=(226, 194, 222), p=(222, 206, 122), P=(182, 156, 78), q=(132, 104, 52))}
SESAME_1 = ('..1..', '.121.', '1.2.1', '.12.2', '..32.', '1.3..', '.23..', '..3..')
SESAME_2 = ('..1..', '.1.1.', '..2f.', '.f2Ff', 'Ff21.', '.12fF', '..2F.', 'fF21.', '.F2.1', '.1321', '1.32.', '.23..', '..3..')
SESAME_3 = ('..1..', '.121.', 'p.2.p', 'Pp2pP', '.P2P.', 'p.2.p', 'Pp2pP', 'qP2Pq', 'p.3.p', 'Pp3pP', 'qP3Pq', '1.3.1', '.231.', '..3..', '..4..')

BEET = {**ramp((166, 214, 96), (112, 172, 66), (72, 126, 50), (44, 86, 40)), **pal(p=(214, 132, 140), P=(164, 84, 100), w=(255, 250, 236), W=(224, 210, 184), V=(176, 156, 130))}
BEET_0 = ('1...1', '12.12', '.2p3.', '..p..')
BEET_1 = ('.11..1.', '.12.122', '1.2p23.', '12.p3.1', '.23p.12', '..2p23.', '...p...')
BEET_2 = ('..11...11.', '.1122.1122', '.1232.1233', '1.223p223.', '122.3p3.12', '12232p3122', '.1223p2233', '..233p233.', '....3p3...', '....ppP...')
BEET_3 = ('..11...11.', '.1122.1122', '.1232.1233', '1.223p223.', '122.3p3.12', '12232p3122', '.1223p2233', '..233p233.', '...wwwW...', '..wwwwWV..', '..wwwWWV..', '...VVVV...')


def crops() -> dict[str, Image.Image]:
    even = ((0, 0), (5, 0), (11, 0))
    cotton = [grown(SHRUB, *spread(COTTON_0, ((2, 0), (10, 0)))), grown(SHRUB, *spread(COTTON_1, ((0, 0), (8, 0)))),
              grown(SHRUB, *spread(COTTON_STEMS, ((1, 0), (9, 0))), *((LOBED, x, y) for x, y in ((0, 4), (4, 3), (8, 4), (12, 3), (2, 7), (6, 8), (10, 7), (14, 8), (4, 11), (12, 11))),
                    *((BLOSSOM, x, y) for x, y in ((3, 4), (11, 5), (7, 9)))),
              grown({**SHRUB, '1': SHRUB['o'], '2': SHRUB['3'], '3': SHRUB['4']}, *spread(COTTON_STEMS, ((1, 0), (9, 0))), *((LOBED, x, y) for x, y in ((4, 5), (12, 6), (0, 9), (8, 10), (4, 12), (12, 12))),
                    *((BOLL, x, y) for x, y in ((1, 2), (9, 1), (5, 6), (13, 7), (0, 9), (9, 9))))]
    stages = {
        'rice': field(PADDY, spread(RICE_0, ((0, 0), (6, 0), (11, 0))), spread(RICE_1, ((0, 0), (5, 0), (10, 0))), spread(RICE_2, ((-1, 0), (4, 0), (9, 0), (12, 0))),
                      (*((RICE_3, x, 2) for x in (0, 5, 10)), (RICE_3, 13, 4), (RICE_3, 3, 5))),
        'cotton': cotton,
        'millet': field(GRASSY, spread(('..1', '1.2', '.23', '..3'), ((0, 0), (4, 0), (8, 0), (12, 0))), spread(MILLET_1, ((0, 0), (5, 0), (11, 0))),
                        spread(MILLET_2, ((0, 0), (4, 0), (8, 0), (12, 0))), (*((MILLET_3, x, y) for x, y in ((0, 1), (5, 2), (10, 1))), (MILLET_3, 14, 3))),
        'rapeseed': field(RAPE, spread(RAPE_0, ((1, 0), (6, 0), (11, 0))), spread(RAPE_1, ((-1, 0), (5, 0), (10, 0))), spread(RAPE_2, ((-1, 0), (4, 0), (9, 0))),
                          spread(RAPE_3, ((-1, 0), (5, 0), (10, 0)))),
        'sesame': field(OIL, spread(('.1.', '121', '.3.'), ((1, 0), (6, 0), (11, 0))), spread(SESAME_1, even), spread(SESAME_2, even), spread(SESAME_3, even)),
        'sugar_beet': field(BEET, spread(BEET_0, ((1, 0), (9, 0))), spread(BEET_1, ((0, 0), (8, 0))), spread(BEET_2, ((-2, 0), (6, 0))), spread(BEET_3, ((-2, 0), (6, 0)))),
    }
    return {f'{crop}_stage{i}': img for crop, images in stages.items() for i, img in enumerate(images)}


# ---------------------------------------------------------------------------
# Blocks
# ---------------------------------------------------------------------------

LIMEWASH = ((252, 251, 246, 255), (241, 239, 231, 255), (225, 222, 212, 255), (201, 197, 186, 255), (170, 165, 155, 255))
FLOOR = pal(_1=(214, 184, 140), _2=(198, 166, 121), _3=(178, 146, 103), _4=(142, 112, 78), s=(248, 226, 130), S=(182, 142, 54))
EARTH = pal(_1=(136, 98, 68), _2=(114, 80, 55), _3=(94, 64, 44), _4=(70, 47, 34), p=(152, 146, 136), P=(104, 98, 92), r=(176, 138, 92))
MUD = pal(_1=(104, 76, 58), _2=(86, 62, 48), _3=(72, 51, 41), _4=(56, 40, 34), p=(122, 116, 110), P=(76, 70, 68), r=(96, 70, 54))
TABBY = pal(_1=(244, 240, 228), _2=(228, 222, 206), _3=(208, 200, 182), _4=(178, 168, 150), p=(206, 164, 128), P=(158, 152, 144))
FUR = pal(_1=(178, 126, 80), _2=(150, 100, 60), _3=(122, 78, 46), _4=(92, 57, 35), _5=(64, 39, 26))
FROST = pal(w=(255, 255, 255), f=(226, 242, 252), g=(186, 216, 238))
SALT = pal(_1=(252, 250, 248), _2=(234, 230, 228), _3=(210, 205, 206), _4=(178, 172, 176), r=(206, 150, 116))


def earthen(palette: dict, base: str, accents: str, seed: str, chance: float, stones: tuple = (), roots: tuple = ()) -> Image.Image:
    rng = random.Random(seed)
    img = paint(palette, tuple(runs(rng, base, accents, chance, 4) for _ in range(16)))
    for x, y in stones:
        dots(img, palette['P'], (x + 1, y + 1), (x, y + 1))
        dots(img, palette['p'], (x, y), (x + 1, y))
    for points in roots:
        stroke(img, palette['r'], *points)
    return img


def whitewashed_bricks() -> Image.Image:
    """The bond shows as faint relief; where the wash is thin a brick shows through."""
    hi, face, soft, joint, _ = LIMEWASH
    img = brickwork({'red': (hi, face, soft), 'dark': (face, face, soft), 'warm': (hi, hi, face)}, soft, joint)
    for x, y in ((3, 1), (4, 1), (12, 5), (6, 10), (7, 10), (14, 13)):
        img.putpixel((x, y), mix(img.getpixel((x, y)), (196, 116, 84, 255), 0.42))
    return img


def whitewashed_stone() -> Image.Image:
    """The rubble of the well curb under the wash, the joints still drawn, grey where the brush missed."""
    rubble = well_curb()

    def tone(x: int, y: int) -> RGBA:
        r, g, b, _ = rubble.getpixel((x, y))
        grey = round((3 * r + 5 * g + 2 * b) / 10)
        thin = (x, y) in ((3, 2), (4, 2), (4, 3), (12, 7), (13, 7), (7, 13), (8, 13), (8, 14))
        return mix((grey, grey, grey - 4, 255), LIMEWASH[0], 0.3 if thin else 0.72)
    return per_pixel(tone)


def whitewashed_planks() -> Image.Image:
    hi, face, soft, joint, deep = LIMEWASH
    img = planks({'a': hi, 'b': face, 'c': soft, 'e': deep, 'f': (150, 134, 112, 255)}, 4, 'whitewash')
    for x, y in ((3, 1), (4, 1), (5, 1), (11, 6), (12, 6), (1, 9), (2, 9), (8, 13), (9, 13), (10, 13)):
        img.putpixel((x, y), (206, 186, 152, 255))
    return img


def threshing_floor() -> Image.Image:
    img = earthen(FLOOR, '2', '1123', 'threshing', 0.4)
    for crack in (((1, 5), (3, 6), (4, 8)), ((10, 1), (11, 3), (13, 4)), ((8, 12), (10, 11), (11, 13))):
        stroke(img, FLOOR['4'], *crack)
    dots(img, FLOOR['s'], (6, 3), (14, 9), (3, 13), (9, 7))
    dots(img, FLOOR['S'], (7, 3), (2, 10), (12, 14))
    return img


def threshing_side() -> Image.Image:
    return per_pixel(lambda x, y: FLOOR['12'[(x * 5 + 3) % 7 > 4]] if y == 0 else FLOOR['34'[(x * 3) % 5 > 2]] if y == 1 else EARTH['23'[(x * 7 + y * 3) % 5 > 2]])


def straw() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    for tone, a, b in (('g', (1, 2), (4, 1)), ('e', (7, 4), (9, 7)), ('a', (12, 2), (14, 4)), ('g', (3, 8), (6, 9)), ('a', (10, 10), (14, 9)), ('e', (1, 12), (3, 14)),
                       ('a', (6, 13), (10, 14)), ('g', (12, 12), (13, 15)), ('e', (5, 5), (3, 6))):
        stroke(img, GRASS[tone], a, b)
    dots(img, GRASS['a'], (8, 1), (0, 6), (15, 13), (8, 11), (11, 6))
    return img


def stakes() -> Image.Image:
    """Four stakes, four pixels each: rows 0-1 are the axed ends, the foot is wet and slimed."""
    wet = {'a': (128, 110, 74, 255), 'b': (102, 86, 58, 255), 'c': (76, 64, 46, 255), 'd': (54, 46, 36, 255)}
    rng = random.Random('stakes')

    def tone(x: int, y: int) -> RGBA:
        key = 'babc'[x % 4]
        if y < 2:
            return PEELED['a' if (x + y) % 3 else 'b']
        if rng.random() < 0.14:
            key = chr(ord(key) + 1)
        return wet[key] if y > 9 + (x // 4 * 5) % 3 else PEELED[key]
    img = per_pixel(tone)
    dots(img, (92, 122, 58, 255), (1, 13), (2, 14), (6, 12), (9, 14), (13, 13), (14, 12), (5, 15))
    return img


def wattle() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            over = (x // 4 + y // 3) % 2 == 0
            if y % 3 != 2:
                img.putpixel((x, y), WITHE['12'[y % 3]] if over and x % 4 else WITHE['23'[y % 3]] if over or x % 4 != 1 else WITHE['4'])
            elif x % 4 == 1:
                img.putpixel((x, y), WITHE['4'])
    return img


def fish() -> Image.Image:
    """Side (rows 0-1), back (rows 2-3) and tail fin (columns 6-7) of a silver fish."""
    skin = pal(a=(255, 255, 255), b=(214, 228, 232), c=(150, 176, 184), d=(92, 116, 124), e=(24, 24, 28), f=(236, 128, 78))
    img = Image.new('RGBA', (16, 16), skin['b'])
    clip(img, skin, ('cecccccd', 'babfaacc', 'dcddcddc', 'cddcdd'), 0, 0)
    rect(img, 6, 3, 7, 3, CLEAR)
    return img


def lining(inner: bool) -> Image.Image:
    img = earthen(TABBY, '2', '1132', 'tabby lining', 0.42)
    dots(img, TABBY['p'], (3, 2), (11, 5), (6, 9), (14, 12), (1, 14))
    dots(img, TABBY['P'], (8, 3), (2, 7), (13, 8), (9, 13), (5, 15))
    if inner:  # the walls show rows 6-13; water stands to row 8
        for x in range(16):
            for y in range(8, 16):
                img.putpixel((x, y), mix(img.getpixel((x, y)), (112, 132, 96, 255) if y > 8 else (92, 84, 70, 255), 0.34 if y > 8 else 0.62))
    else:
        rect(img, 0, 6, 15, 6, TABBY['1'])
        rect(img, 0, 7, 15, 7, TABBY['3'])
    return img


def turned_wood() -> Image.Image:
    rng = random.Random('spinning wheel')
    img = paint(PEELED, tuple(runs(rng, 'bbab'[y % 4], 'aabc', 0.45, 7) for y in range(16)))
    dots(img, PEELED['d'], (3, 5), (4, 5), (11, 10), (12, 10))
    return img


def ice_box_side() -> Image.Image:
    board = pal(a=(176, 144, 102), b=(152, 120, 82), c=(126, 97, 64), e=(74, 54, 38), f=(74, 54, 38))
    img = planks(board, 4, 'ice box', vertical=True)
    for y, tone in ((10, 'a'), (11, 'c')):  # a batten
        rect(img, 0, y, 15, y, board[tone])
    rect(img, 0, 12, 15, 12, board['e'])
    for x in (2, 6, 10, 14):
        dots(img, (70, 70, 78, 255), (x, 10))
    felt_tones = ((214, 210, 204, 255), (188, 183, 178, 255))
    for x in range(16):
        img.putpixel((x, 7), felt_tones[(x * 3 + 1) % 5 > 2])
    dots(img, FROST['f'], (3, 13), (11, 14))
    dots(img, FROST['g'], (3, 14), (15, 13))
    return img


def ice_box_top() -> Image.Image:
    board = pal(a=(192, 160, 116), b=(168, 136, 95), c=(142, 112, 76), e=(88, 65, 45), f=(88, 65, 45))
    img = planks(board, 4, 'ice lid')
    for x in (3, 11):
        rect(img, x, 1, x, 14, board['a'])
        rect(img, x + 1, 1, x + 1, 14, board['c'])
        dots(img, (70, 70, 78, 255), (x, 3), (x, 12))
    for i in range(1, 15):
        for x, y in ((i, 1), (i, 14), (1, i), (14, i)):
            if (i * 5 + x + y) % 7 < 5:
                img.putpixel((x, y), FROST['fwg'[(i * 3 + x) % 3]])
    dots(img, FROST['f'], (2, 2), (13, 2), (2, 13), (13, 13), (5, 2), (12, 6), (2, 7))
    rect(img, 0, 15, 15, 15, board['c'])
    return img


def rime() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    clip(img, FROST, ('wfwwfwfwwfwwfwfw', 'f.wg.f.wf.g.wf.g', '..g....g....g...'), 0, 0)
    return img


def fur() -> Image.Image:
    """Tufts four pixels wide lying down the hide, each row half a tuft on."""
    tuft = ('2123', '1223', '2234', '3.45')
    img = Image.new('RGBA', (16, 16), FUR['3'])
    for row in range(-1, 5):
        for col in range(5):
            clip(img, FUR, tuft if (row * 3 + col) % 4 else ('3234', '2334', '2345', '4.55'), col * 4 - (row % 2) * 2, row * 3 + 1)
    return img


def hide_skin() -> Image.Image:
    skin = pal(_1=(240, 220, 184), _2=(224, 200, 160), _3=(202, 176, 136), _4=(164, 134, 96))
    img = earthen(skin, '2', '1123', 'bed skin', 0.4)
    rect(img, 8, 0, 8, 15, skin['3'])
    for y in range(1, 16, 3):
        dots(img, skin['4'], (7, y), (9, y))
    return img


def roll_ends() -> Image.Image:
    img = Image.new('RGBA', (16, 16), FUR['3'])
    spiral = ('.4333333', '43333334', '33sssss3', '33s444s3', '33s4ss43', '33s44443', '433sssss', '.4333333')
    clip(img, {**FUR, 's': (224, 200, 160, 255)}, spiral, 0, 0)
    return img


def salt_block(worn: bool) -> Image.Image:
    if worn:  # licked: long soft streaks
        rng = random.Random('licked')
        return paint(SALT, tuple(runs(rng, '1' if y % 5 < 3 else '2', '12', 0.4, 6) for y in range(16)))
    img = Image.new('RGBA', (16, 16), SALT['3'])
    rng = random.Random('salt lick')
    grain = (('112', '123', '234'), ('1122', '1223', '2334'), ('122', '233', '.44'))
    for row in range(6):
        for col in range(5):
            clip(img, SALT, grain[rng.randrange(3)], (col * 4 + row % 2 * 2 - 1) % 16, row * 3 - 1)
    dots(img, SALT['r'], (4, 3), (12, 6), (2, 11), (9, 13))
    return img


def blocks() -> dict[str, Image.Image]:
    clods = ((2, 3), (10, 7), (5, 12), (13, 14))
    return {
        'whitewashed_bricks': whitewashed_bricks(), 'whitewashed_stone': whitewashed_stone(), 'whitewashed_planks': whitewashed_planks(),
        'threshing_floor': threshing_floor(), 'threshing_floor_side': threshing_side(), 'threshing_floor_straw': straw(),
        'fish_weir': stakes(), 'fish_weir_wattle': wattle(), 'fish_weir_fish': fish(),
        'irrigation_channel': earthen(EARTH, '2', '1233', 'channel', 0.5, clods, (((0, 9), (3, 10), (4, 8)), ((8, 2), (11, 3), (12, 5)))),
        'irrigation_channel_inner': earthen(MUD, '2', '1233', 'channel bed', 0.45, ((4, 5), (11, 10), (7, 14))),
        'lined_irrigation_channel': lining(False), 'lined_irrigation_channel_inner': lining(True),
        'spinning_wheel': turned_wood(), 'ice_box_side': ice_box_side(), 'ice_box_top': ice_box_top(), 'ice_box_frost': rime(),
        'bedroll': fur(), 'bedroll_skin': hide_skin(), 'bedroll_ends': roll_ends(), 'salt_lick': salt_block(False), 'salt_lick_worn': salt_block(True),
    }


def painted_names() -> set[str]:
    """What this script owns, for paint_life_textures.py, whose request list names the life part of it too."""
    return {f'item/{name}' for name in items()} | {f'block/{name}' for name in {**blocks(), **crops()}}


def main() -> None:
    groups = {'items': (ITEM, items()), 'blocks': (BLOCK, blocks()), 'crops': (BLOCK, crops())}
    for sheet, (folder, group) in groups.items():
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
        save(atlas(list(group.items()), scale=7), PREVIEW / f'atlas_gaps_early_{sheet}.png')
    print(', '.join(f'{len(group)} {sheet}' for sheet, (_, group) in groups.items()) + ' painted')


if __name__ == '__main__':
    main()

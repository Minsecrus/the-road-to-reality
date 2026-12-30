#!/usr/bin/env python3
"""Paint the textures of the final round of the early modules (scripts/texture_requests/final_early.md).

Run:  python scripts/paint_final_early_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_final_early.png. Same input, same output. Palettes and helpers are those of the older
scripts; item maps hold the interior only, the outline is added.
"""
from __future__ import annotations

import math
import re

from PIL import Image

from paint_forge_group_textures import JAR, JAR_PALETTE, TIN
from paint_gaps_early_textures import WHITE, draw
from paint_ironworks_textures import grained
from paint_life_textures import BONE, DOME, GRASS, LOW, ROPE, clip, heap, outline, pile, ramp, stroke
from paint_lime_group_textures import brickwork, dots, rect
from paint_m2_textures import COPPER, atlas, pal
from paint_textures import BLOCK, CLEAR, ITEM, PREVIEW, ROOT, WOOD, save

RGBA = tuple[int, int, int, int]
REQUESTS = ROOT / 'scripts/texture_requests/final_early.md'


def blank() -> Image.Image:
    return Image.new('RGBA', (16, 16), CLEAR)


# ---------------------------------------------------------------------------
# Blocks
# ---------------------------------------------------------------------------

BLACK: RGBA = (0, 0, 0, 255)
HOT, WARM, FAINT = (255, 255, 255, 255), (176, 176, 176, 255), (92, 92, 92, 255)
# Every crack leaves the face where another comes in on the far side, so hot faces join up.
CRACKS = (
    (((0, 4), (2, 4), (4, 6), (5, 6), (7, 8), (10, 8), (12, 6), (13, 6), (15, 4)), HOT),
    (((11, 0), (11, 1), (10, 2), (10, 3), (12, 5)), HOT),
    (((7, 9), (6, 10), (6, 12), (8, 14), (11, 15)), HOT),
    (((4, 5), (4, 3), (3, 2), (3, 1)), WARM),
    (((10, 9), (12, 11), (14, 11)), WARM),
    (((5, 12), (3, 13), (2, 13)), WARM),
    (((9, 2), (8, 2)), FAINT), (((14, 12), (14, 13)), FAINT), (((1, 14), (1, 14)), FAINT), (((3, 0), (3, 0)), FAINT),
)


def rock_glow() -> Image.Image:
    """Branching cracks, white on pure black: drawn additively, so black shows nothing and grey glows faintly."""
    img = Image.new('RGBA', (16, 16), BLACK)
    for points, tone in CRACKS:
        stroke(img, tone, *points)
    dots(img, WARM, (0, 4), (15, 4), (13, 9), (1, 9))
    dots(img, FAINT, (7, 5), (2, 10), (14, 1))
    return img


MAGNESIA_TONES = {
    'red': ((186, 142, 106, 255), (164, 120, 86, 255), (140, 98, 68, 255)),
    'dark': ((164, 120, 88, 255), (142, 100, 71, 255), (118, 81, 57, 255)),
    'warm': ((206, 164, 124, 255), (182, 139, 101, 255), (157, 115, 81, 255)),
}


def magnesia_bricks() -> Image.Image:
    img = brickwork(MAGNESIA_TONES, (58, 42, 36, 255), (42, 30, 28, 255))
    dots(img, MAGNESIA_TONES['dark'][2], (5, 1), (10, 5), (2, 9), (8, 13), (13, 13))
    dots(img, MAGNESIA_TONES['warm'][0], (11, 1), (6, 5), (5, 9), (12, 9), (2, 13))
    return img


# ---------------------------------------------------------------------------
# Items: bone, bark, roots, wood
# ---------------------------------------------------------------------------

def bone_awl() -> Image.Image:
    return draw({**BONE, 'p': (255, 255, 246, 255)},
                '', '.............p', '............p', '...........p2', '..........p3', '.........123', '........123', '.......1123',
                '......11233', '.....11233', '..1111233', '.11212233', '.12233234', '..223.34', '...34')


def bone_shovel() -> Image.Image:
    """A shoulder blade: wide worn edge, its spine running down to the neck, which is lashed to the handle."""
    bone = {**BONE, **{key.upper(): ROPE[key] for key in 'abcd'}, **{'h': WOOD['H'], 'l': WOOD['L'], 'm': WOOD['M']}}
    return draw(bone, '', '.....111..11', '...1111111122', '...2111111422', '....2111143122', '....2211431222', '.....2143122222', '......2312222233', '.......22222333',
                '......AB3334433', '.....hDAB', '....hlmDC', '...hlm', '..hlm', '..lm')


BARK_ROPE = ramp((196, 138, 96), (156, 98, 66), (116, 68, 46), (76, 42, 31), p=(228, 182, 134))


def bark_rope() -> Image.Image:
    """A hank bound at the waist, one end hanging loose: flat strips, the pale inner face turning up at each twist."""
    return draw(BARK_ROPE, '', '....1pp321', '..1pp3221pp3', '.1p34...41pp', '.p23......23', '.p23......12', '.12p3....1p3', '..21pp31pp3', '....444444p3',
                '....1222334p3', '..1pp344pp313', '.1p34...41p323', '.223.....123.3', '..21pp33pp3', '...3321223')


CABLE = ramp((226, 212, 180), (190, 174, 144), (148, 133, 110), (98, 86, 74), (56, 48, 44))


def cable() -> Image.Image:
    """Two fat turns lying on one another. The strands run slantwise across each, with a dark groove between them."""
    turn = ('.12411241124', '1124112411243', '1241124112434', '2411341134133', '.3343334333')
    img = draw(CABLE, '', '', '....11241124', '..11241124112', '.1245555555243', '.2455555555513', *turn)
    front = blank()
    clip(front, CABLE, turn, 1, 9)
    clip(front, CABLE, ('12', '23', '.4'), 13, 12)
    img.alpha_composite(outline(front))
    return img


ROOT_SKIN = ramp((230, 198, 150), (200, 162, 114), (164, 124, 84), (120, 86, 58), e=(84, 58, 40), E=(58, 40, 30), s=(150, 170, 84), S=(98, 118, 54))


def wild_root() -> Image.Image:
    img = draw(ROOT_SKIN, '', '...........s', '..........sS', '........112S', '.......11223', '....11.12233', '...1212122334', '..12232234334', '..122221223344',
               '.112433212234', '.1222221223E', '.21222334eE', '..23122e4E', '..eE2334E', '....e44')
    hair = ROOT_SKIN['3']
    for points in (((3, 5), (2, 4)), ((1, 8), (0, 7)), ((13, 8), (14, 9), (14, 10)), ((12, 11), (13, 12), (13, 13)), ((9, 13), (10, 14)), ((1, 12), (0, 13)), ((12, 5), (13, 4))):
        stroke(img, hair, *points)
    return img


def roasted_root() -> Image.Image:
    """The tuber of `wild_root`, its skin burnt black and burst along its length."""
    img = draw({**ramp((112, 84, 66), (76, 55, 46), (50, 36, 33), (30, 22, 23)), **pal(y=(255, 240, 160), Y=(252, 206, 92), o=(226, 152, 50), O=(162, 92, 34))},
               '', '', '', '.........112', '.......112223', '.....11yYYo23', '...112yyYYoO3', '..11yyYyYYoO34', '..1yyyYYYooO34', '.12yYyYYooO334', '.12YYYYooO2334', '.22oYooOO2334', '..22OOO22334', '...2233344')
    for points, tone in ((((3, 5), (2, 4), (3, 3), (3, 2)), (232, 230, 226, 255)), (((6, 3), (5, 2), (6, 1), (6, 0)), (206, 204, 202, 255))):
        stroke(img, tone, *points)
    return img


def wooden_clogs() -> Image.Image:
    """Seen from the side and a little above: heel, dark opening, cord over the instep, toe turned up to a point."""
    wood = {**ramp((250, 220, 166), (226, 186, 126), (188, 144, 90), (136, 96, 58)), **pal(X=(70, 46, 34), x=(104, 70, 46)), 's': ROPE['c'], 'S': ROPE['d']}
    clog = ('...........1', '.11..1s1..12', '1XXXX1s11122', '1xXXX2s12223', '22222222223', '23333333333', '.44....444')
    return pile(wood, (clog, 3, 1), (clog, 1, 8))


# ---------------------------------------------------------------------------
# Items: heaps
# ---------------------------------------------------------------------------

HUMUS = ramp((122, 88, 62), (94, 66, 48), (70, 49, 38), (52, 37, 31), (38, 27, 25))


def compost() -> Image.Image:
    """Low and crumbly: clods stand out of the slope, chopped straw lies across it."""
    img = heap(HUMUS, LOW, 0.5, 'compost')
    for clod, x, y in ((('11', '24'), 5, 8), (('112', '234'), 8, 7), (('12', '34'), 2, 11), (('112', '244'), 6, 11), (('23', '45'), 11, 11), (('12', '34'), 9, 10)):
        clip(img, HUMUS, clod, x, y)
    for tone, a, b in (('g', (3, 10), (5, 9)), ('a', (10, 9), (12, 10)), ('e', (10, 13), (12, 12)), ('g', (3, 13), (5, 12)), ('a', (7, 9), (8, 9))):
        stroke(img, GRASS[tone], a, b)
    dots(img, (124, 148, 70, 255), (8, 12), (9, 12))
    return outline(img)


def guano() -> Image.Image:
    """Dark crumbs under chalky crusts that have run down the lumps in tongues."""
    return draw({**ramp((132, 104, 76), (102, 78, 56), (76, 57, 43), (52, 39, 33)), **pal(w=(250, 244, 226), W=(222, 212, 186), v=(184, 172, 144))},
                '', '', '......wwW', '.....wwwWWv', '....1wwWWv23', '....2wWv2W23', '...112Wv23v3', '..wW122v2233', '.wwWW1223wWv', '.wWWv223wwWWv', '.1Wv223 1wWv34'.replace(' ', '2'),
                '.12v2321W2v344', '.2123223v23344', '.3233343334444')


PASTE = ramp((255, 255, 255), (240, 247, 250), (214, 228, 236), (174, 194, 208), (132, 154, 174))


def magnesium_hydroxide() -> Image.Image:
    """A soft dollop whose tip has curled over, slumped into a wet skirt with water standing round it."""
    return draw({**PASTE, 'a': (164, 200, 224, 255), 'b': (120, 164, 198, 255)},
                '', '', '', '.....111', '....11113', '....112323', '....11223', '...1111223', '..11111223', '..1112122233', '.111133222223', '.112331122334', '.a1111222234ba', 'aa33222334bbab', '.aabbabbaabbb')


def magnesia() -> Image.Image:
    """Hard separate grains, each with its own lit corner; a few have rolled off."""
    grain = ramp((255, 250, 236), (232, 222, 200), (200, 186, 160), (156, 138, 114), (112, 96, 80))
    img = heap(grain, DOME, 0.25, 'magnesia')
    for row, y in enumerate(range(5, 14, 2)):
        for x in range(row % 2, 15, 3):
            tone = 1 + (x > 5) + (x > 10)
            for dx, dy, k in ((0, 0, tone), (1, 0, tone + 1), (0, 1, tone + 1), (1, 1, tone + 2), (2, 1, tone + 2)):
                if x + dx < 16 and img.getpixel((x + dx, y + dy))[3]:
                    img.putpixel((x + dx, y + dy), grain[str(min(5, k))])
    dots(img, (190, 150, 108, 255), (6, 7), (9, 9), (4, 11), (11, 12))
    clip(img, grain, ('12',), 0, 14)
    dots(img, grain['2'], (1, 10))
    return outline(img)


def chrome_charge() -> Image.Image:
    """Black sand and white soda half turned together: the powder lies in folds through the sand."""
    return draw(ramp((112, 112, 124), (66, 66, 76), (42, 42, 50), (26, 26, 32), w=(255, 255, 255), W=(222, 226, 232), v=(170, 176, 188)),
                '', '', '', '.......wW', '......wwWv', '.....2wWv23', '....123WW2wW', '...wW2133wWv3', '..wwWW32wWv234', '..1vWWwwWv2324', '.12 3vWWv32wWv4'.replace(' ', '2'), '.2132333wwWv34', '.wW23w3wWWv3w4', '.vWW3323vv3444')


# ---------------------------------------------------------------------------
# Items: chrome
# ---------------------------------------------------------------------------

def chrome_clinker() -> Image.Image:
    """Half melted: knobs run together, gas pits with a lit lower lip, rust-red where the iron came out."""
    return draw({**ramp((255, 246, 140), (244, 208, 54), (204, 154, 32), (142, 98, 28)), **pal(r=(212, 98, 44), R=(152, 54, 32), X=(62, 38, 26), D=(100, 38, 28))},
                '', '', '.......112', '..11..12223', '.112312XX234', '.12X2332112rr', '.2X1223412rrRR', '..12rr23423RD', '.1rrRRD341122', '11rRRD412X2234', '122DD4122XX134', '2X22312233124', '2212X42rR3344', '.33344.33RD4', '..44....444')


def chrome_salt() -> Image.Image:
    """Eight-sided crystals, as chrome alum grows: each lit on the upper left facet, dark on the lower right."""
    green = ramp((132, 226, 164), (48, 142, 92), (24, 96, 66), (13, 62, 48), (8, 38, 34), w=(226, 255, 236))
    big = ('...1...', '..123..', '.12w34.', '1122344', '2233445', '.33445.', '..345..', '...5...')
    small = ('..1..', '.w23.', '12334', '23345', '.345.', '..5..')
    return pile(green, (small, 9, 2), (big, 1, 3), (small, 10, 8), (small, 5, 9), (('.1.', '123', '.4.'), 1, 12))


# ---------------------------------------------------------------------------
# Items: magnesia bricks
# ---------------------------------------------------------------------------

RAW_MAGNESIA = ramp((226, 221, 210), (199, 193, 181), (170, 163, 151), c=(148, 141, 129), d=(120, 113, 103), x=(140, 124, 106))
FIRED_MAGNESIA = ramp((214, 168, 126), (178, 132, 94), (142, 100, 70), c=(116, 80, 56), d=(88, 59, 43), x=(120, 82, 58))


def raw_magnesia_brick() -> Image.Image:
    """Matte, a corner gone and two crumbs beside it."""
    img = grained(RAW_MAGNESIA, 'raw_magnesia', 16, RAW_MAGNESIA['3'], RAW_MAGNESIA['x'], RAW_MAGNESIA['1'])
    interior = blank()
    for y in range(16):
        for x in range(16):
            if img.getpixel((x, y))[:3] != (0, 0, 0) and img.getpixel((x, y))[3]:
                interior.putpixel((x, y), img.getpixel((x, y)))
    for point in ((13, 3), (14, 3), (1, 7), (1, 12), (6, 3)):
        interior.putpixel(point, CLEAR)
    interior.putpixel((13, 13), RAW_MAGNESIA['2'])
    return outline(interior)


# ---------------------------------------------------------------------------
# Items: tinplate, cans, pots
# ---------------------------------------------------------------------------

TINNED = {**TIN, **pal(e=(66, 76, 94), X=(40, 44, 54), x=(74, 82, 98))}


def tinplate() -> Image.Image:
    """A sheet too thin to lie flat: it arches a little, and the light runs over it in one bright band."""
    return draw({**TINNED, 'h': (230, 238, 246, 255)}, '', '', '......hhhh', '....hhhwwhhhll', '...hllhwwhllllm', '...hllhwwhlllm', '...hlhwwhllmlm', '..hllhwwhlllmm', '..hlhwwhllllm', '.hllhwwhlllmm',
                '.hlhwwhlllmlm', '.hlhwwhlllmm', '.mmmmddddmmm', '.dd......ddd')


CAN_BODY = 'lhwhlllmmd'
CAN_RIB = 'mlhlmmmdde'


def can(top: tuple[str, ...], bands: str) -> Image.Image:
    """A can ten pixels wide; `bands` names each row of the wall: . plain, r pressed rib, b bottom seam."""
    wall = tuple({'.': '...' + CAN_BODY, 'r': '...' + CAN_RIB, 'b': '....' + CAN_RIB[1:9]}[band] for band in bands)
    return draw(TINNED, '', *top, *wall)


OPEN_TOP = ('.....hhhhhl', '...hhXXXXXXll', '...wXXXXXXXXl', '...wXXXXxxxxl', '...hwxxxxxxhl', '...mlwwwhhlmd')
SHUT_TOP = ('.....hhhhhl', '...hhmmmmmmhl', '...wmlllllllh', '...wllllllllh', '...hwllllllhl', '...mlwwwhhlmd')


def tin_can() -> Image.Image:
    return can(OPEN_TOP, '.r.r.r.b')


def packed_can() -> Image.Image:
    """Shut: the lid lies in the rim, with a dull blob of solder over the vent hole in its middle."""
    img = can(SHUT_TOP, '.r.r.r.b')
    lead = pal(w=(255, 255, 255), a=(188, 192, 202), b=(146, 150, 162), c=(92, 96, 108))
    clip(img, lead, ('.aab.', 'awwabc', 'aabbbc', '.cccc'), 5, 1)
    return img


def canned_meat() -> Image.Image:
    """The label goes round between two bare rims, with a pale panel and a joint of meat on it."""
    img = can(SHUT_TOP, '.......b')
    paper = pal(a=(214, 108, 78), b=(186, 76, 54), c=(148, 54, 42), d=(104, 36, 32), w=(248, 228, 190), W=(214, 186, 146), m=(150, 74, 44), M=(104, 46, 32))
    clip(img, paper, ('babbbbcccd', 'bawwwwwWcd', 'bawwmmwWcd', 'bawmmMwWcd', 'bawwwwwWcd', 'babbbbcccd'), 3, 7)
    return img


POT = ('', '', '', '', '.....rrrrrs', '...rriiiiiiss', '..rijjjoooo is'.replace(' ', 'i'), 'hhrijoooooqqisll', 'h.rrijooqqqissmm', 'lm.hrrrrssssm.dm', '..mhhlllllmmmd', '...lhlllllmmd', '....llmmmmdd')


def pot(inside: dict[str, RGBA]) -> Image.Image:
    return draw({**COPPER, **inside, 'r': (255, 200, 156, 255), 's': COPPER['h']}, *(row.ljust(16, '.') for row in POT))


def copper_pot() -> Image.Image:
    return pot(pal(i=(118, 62, 38), j=(158, 88, 52), o=(196, 118, 72), q=(226, 148, 98)))


def tinned_copper_pot() -> Image.Image:
    return pot(pal(i=(112, 122, 140), j=(168, 180, 196), o=(216, 226, 236), q=(255, 255, 255)))


# ---------------------------------------------------------------------------
# Items: vessels and food
# ---------------------------------------------------------------------------

def ember_pot() -> Image.Image:
    """The jar of the older set under a clay lid that does not quite meet the rim."""
    lid = ('................', '......aabb......', '....aabbbbcc....', '...aabbbbbbccd..', '....RYOwYORO....')
    glow = pal(R=(214, 62, 26), O=(250, 134, 38), Y=(255, 214, 96), w=(255, 250, 208))
    img = draw({**JAR_PALETTE, **glow}, *lid, *JAR[5:])
    dots(img, (240, 122, 66, 255), (6, 5), (7, 5), (8, 5))
    dots(img, (250, 134, 38, 255), (9, 5))
    dots(img, (214, 62, 26, 255), (9, 6), (10, 7))
    return img


def berry_preserve() -> Image.Image:
    """Dark jam on a broad pointed leaf, three whole berries standing in it, a run of it over the edge."""
    jam = {**ramp((214, 52, 70), (160, 24, 46), (116, 14, 38), (74, 8, 30)), 'w': WHITE,
           **pal(g=(134, 188, 78), G=(92, 146, 56), D=(56, 100, 42), y=(190, 222, 126), a=(150, 96, 170), b=(96, 48, 122), c=(58, 26, 80))}
    img = draw(jam, '', '', '', '', '', '....1ww122', '...1w112223..GG', '.g1112222233GGG', 'gg1122233333GG', 'gy122223333G4D', 'ggy1333334GGD', '.gg23yyGGyGD', '..g34GGGGGD', '...23GDDD')
    berry = ('.ab.', 'awbc', 'abbc', '.cc.')
    for x, y in ((4, 8), (9, 6), (5, 3)):
        layer = blank()
        clip(layer, jam, berry, x, y)
        img.alpha_composite(layer)
    return outline(img)


def foul_water_bottle() -> Image.Image:
    glass = pal(w=(255, 255, 255), g=(196, 220, 230), j=(140, 168, 184), a=(196, 176, 92), b=(164, 142, 68), c=(130, 110, 52), d=(94, 78, 42), s=(62, 50, 32), t=(222, 206, 132))
    return draw(glass, '', '.....wggj', '......gj', '......wj', '.....wggj', '....wgggjj', '...wggggggj', '...wtttaabj', '..wabsbbbbcj', '..wabbbbsbcj', '..gasbbbbccj', '..gbbbscbbcj', '..jbbcbbcsdj', '...jcscccdj', '....jjjjjj')


def items() -> dict[str, Image.Image]:
    return {
        'bone_awl': bone_awl(), 'bone_shovel': bone_shovel(), 'bark_rope': bark_rope(), 'cable': cable(), 'wild_root': wild_root(), 'roasted_root': roasted_root(),
        'ember_pot': ember_pot(), 'compost': compost(), 'wooden_clogs': wooden_clogs(), 'magnesium_hydroxide': magnesium_hydroxide(), 'magnesia': magnesia(),
        'raw_magnesia_brick': raw_magnesia_brick(), 'magnesia_brick': grained(FIRED_MAGNESIA, 'magnesia_brick', 8, FIRED_MAGNESIA['x'], FIRED_MAGNESIA['1']),
        'tinplate': tinplate(), 'tin_can': tin_can(), 'packed_can': packed_can(), 'canned_meat': canned_meat(),
        'copper_pot': copper_pot(), 'tinned_copper_pot': tinned_copper_pot(), 'berry_preserve': berry_preserve(), 'foul_water_bottle': foul_water_bottle(),
        'guano': guano(), 'chrome_charge': chrome_charge(), 'chrome_clinker': chrome_clinker(), 'chrome_salt': chrome_salt(),
    }


def blocks() -> dict[str, Image.Image]:
    return {'rock_glow': rock_glow(), 'magnesia_bricks': magnesia_bricks()}


def main() -> None:
    painted = {**{f'item/{name}': img for name, img in items().items()}, **{f'block/{name}': img for name, img in blocks().items()}}
    requested = set(re.findall(r'`assets/trtr/textures/([a-z0-9_/]+)\.png`', REQUESTS.read_text(encoding='utf-8')))
    if requested != set(painted):
        raise ValueError(f'request list and script differ: {sorted(requested ^ set(painted))}')
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        folder, _, file = name.partition('/')
        save(img, {'item': ITEM, 'block': BLOCK}[folder] / f'{file}.png')
    save(atlas([(name.partition('/')[2], img) for name, img in painted.items()], scale=8), PREVIEW / 'atlas_final_early.png')
    print(f'{len(painted)} final_early textures painted')


if __name__ == '__main__':
    main()

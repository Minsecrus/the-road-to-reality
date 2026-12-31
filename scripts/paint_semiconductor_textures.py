#!/usr/bin/env python3
"""Paint the textures of the semiconductor works (com.trtr.semiconductor): machine sheets in block/semi/, a few faces of
single machines, and the items.

Run:  python scripts/paint_semiconductor_textures.py        (before paint_looks_textures.py)
Preview sheets: scripts/_texture_inspect/atlas_semiconductor*.png. Same input, same output.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_electric_group_textures import DARK_IRON, HEAT, lit
from paint_electric_machine_textures import full
from paint_lime_group_textures import disc, dots, mix, rect
from paint_m2_textures import atlas, pal, stamp
from paint_parts import bevel, shade_columns
from paint_textures import BLOCK, ITEM, PREVIEW, save
from paint_life_textures import outline

RGBA = tuple[int, int, int, int]
CLEAR: RGBA = (0, 0, 0, 0)

# Hammered grey-green enamel, the colour of laboratory apparatus in the fifties.
ENAMEL = pal(**{'a': (206, 218, 208), 'b': (182, 198, 188), 'c': (160, 178, 168), 'd': (134, 154, 146), 'e': (104, 122, 118), 'f': (76, 92, 90)})
STONE = pal(a=(128, 124, 130), b=(104, 100, 108), c=(84, 80, 90), d=(62, 58, 68), w=(170, 166, 170))
SI = pal(w=(196, 206, 224), a=(148, 158, 180), b=(112, 122, 146), c=(82, 90, 114), d=(58, 64, 86), e=(38, 42, 60))
GE = pal(w=(238, 240, 246), a=(198, 202, 212), b=(164, 168, 182), c=(130, 134, 150), d=(98, 102, 118), e=(68, 72, 88))
QUARTZ = (206, 228, 236)


def art(*lines: str) -> tuple[str, ...]:
    """Rows of a small sprite; short ones are filled up with nothing."""
    width = max(map(len, lines))
    return tuple(line.ljust(width, '.') for line in lines)


def grain(img: Image.Image, seed: str, lighter: RGBA, darker: RGBA, share: float = 0.12) -> Image.Image:
    rng = Random(seed)
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < share:
                dots(img, lighter, (x, y))
            elif r > 1 - share:
                dots(img, darker, (x, y))
    return img


def framed(img: Image.Image, light: RGBA, dark: RGBA) -> Image.Image:
    rect(img, 0, 0, 15, 0, light)
    rect(img, 0, 0, 0, 15, light)
    rect(img, 0, 15, 15, 15, dark)
    rect(img, 15, 1, 15, 15, dark)
    return img


def enamel(dark: bool = False, top: bool = False) -> Image.Image:
    base, hi, lo = ('d', 'c', 'e') if dark else ('b', 'a', 'c') if top else ('c', 'b', 'd')
    img = grain(full(ENAMEL[base]), f'enamel{dark}{top}', ENAMEL[hi], ENAMEL[lo], 0.10)
    return framed(img, ENAMEL['b' if dark else 'a'], ENAMEL['f' if dark else 'e'])


def casting() -> Image.Image:
    img = grain(full(DARK_IRON['3']), 'casting', DARK_IRON['2'], DARK_IRON['4'], 0.16)
    shade_columns(img, '4332222222223345')
    rect(img, 0, 0, 15, 0, DARK_IRON['1'])
    rect(img, 0, 15, 15, 15, DARK_IRON['5'])
    return img


def quartz() -> Image.Image:
    """Clear walls: nearly nothing in the middle, bright along the edges, one slant of light."""
    img = full((*QUARTZ, 26))
    for y in range(16):
        for x, a in ((0, 150), (1, 70), (14, 60), (15, 130)):
            dots(img, (*QUARTZ, a), (x, y))
    for y in range(16):
        for x, a in ((4, 90), (5, 150), (6, 60)):
            dots(img, (250, 254, 255, a), (x, y))
    rect(img, 0, 0, 15, 0, (236, 248, 252, 170))
    rect(img, 0, 15, 15, 15, (170, 200, 212, 150))
    return img


def quartz_top() -> Image.Image:
    img = full((*QUARTZ, 70))
    return framed(img, (244, 252, 255, 190), (160, 190, 204, 170))


def dials() -> Image.Image:
    """The upper half of the sheet: two round meters over two black knobs."""
    img = full(ENAMEL['d'])
    rect(img, 0, 0, 15, 0, ENAMEL['a'])
    rect(img, 0, 7, 15, 7, ENAMEL['f'])
    for cx in (4, 12):
        disc(img, cx, 3, 2.4, lambda dx, dy, d: (246, 242, 224, 255) if d < 1.8 else (52, 50, 54, 255))
        dots(img, (190, 40, 34, 255), (cx, 2), (cx if cx == 4 else cx - 1, 3))
        rect(img, cx - 1, 6, cx, 6, (30, 28, 32, 255))
        dots(img, (120, 116, 122, 255), (cx - 1, 6))
    dots(img, (232, 70, 50, 255), (8, 2))
    dots(img, (90, 200, 110, 255), (8, 5))
    rect(img, 0, 8, 15, 15, ENAMEL['d'])
    return img


def sight(kind: str) -> Image.Image:
    """A porthole, 16x16: the bolts of its rim, and what is behind the glass."""
    img = full(DARK_IRON['3'])
    bevel(img, 0, 0, 15, 15, DARK_IRON)
    looks = {'cold': ((46, 52, 62, 255), (70, 80, 92, 255)), 'warm': (HEAT['r'], HEAT['o']), 'melt': (HEAT['y'], HEAT['W'])}
    low, high = looks[kind]
    disc(img, 8, 8, 6.4, lambda dx, dy, d: mix(low, high, max(0.0, min(1.0, (5 - d) / 5))) if d < 5.4 else DARK_IRON['1' if lit(dx, dy) > 0 else '5'])
    if kind == 'melt':  # the crystal hangs in the glare; a ring of light runs round its foot
        rect(img, 6, 3, 9, 8, (70, 40, 44, 255))
        rect(img, 5, 9, 10, 9, (120, 60, 40, 255))
        rect(img, 4, 10, 11, 10, HEAT['W'])
    else:
        dots(img, (214, 232, 240, 255) if kind == 'cold' else HEAT['Y'], (5, 5), (6, 4), (5, 6))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        dots(img, DARK_IRON['0'], (x, y))
    return img


def mantle(hot: bool) -> Image.Image:
    """Glass cloth quilted over the heating wire."""
    a, b, c = ((226, 214, 190, 255), (204, 190, 164, 255), (170, 154, 130, 255)) if not hot else ((255, 206, 130, 255), (240, 160, 84, 255), (190, 106, 60, 255))
    img = full(b)
    for y in range(16):
        for x in range(16):
            if (x + y) % 4 == 0 or (x - y) % 4 == 0:
                dots(img, c, (x, y))
            elif (x + y) % 4 == 2 and (x - y) % 4 == 2:
                dots(img, a, (x, y))
    return img


def chloride() -> Image.Image:
    img = grain(full((214, 232, 206, 170)), 'chloride', (232, 244, 222, 176), (190, 212, 186, 176), 0.08)
    rect(img, 0, 0, 15, 0, (244, 252, 236, 200))
    return img


def rings() -> Image.Image:
    """Short bits of glass tube tipped in anyhow, with gaps between them."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    rng = Random('rings')
    for y in range(0, 16, 3):
        for x in range(-1, 16, 3):
            ox, oy = x + rng.randrange(2), y + rng.randrange(2)
            for dx, dy, tone in ((0, 0, 255), (1, 0, 232), (0, 1, 206), (2, 1, 180), (1, 2, 156)):
                dots(img, (tone - 40, tone - 14, tone - 8, 255), ((ox + dx) % 16, (oy + dy) % 16))
    return img


def crystal(p: dict[str, RGBA], seed: str) -> Image.Image:
    """A ground flank of a crystal: metal bright along the left, faint growth rings across."""
    img = full(p['b'])
    for x, key in enumerate('awabbbbccbbcccdd'):
        rect(img, x, 0, x, 15, p[key])
    rng = Random(seed)
    for y in range(1, 16, 3):
        for x in range(16):
            if rng.random() < 0.7:
                dots(img, p['c' if x < 11 else 'd'], (x, y))
    return img


def glowing(core: str, rim: str) -> Image.Image:
    img = full(HEAT[core])
    for y in range(16):
        for x in range(16):
            dots(img, HEAT[rim] if x in (0, 15) else HEAT['W'] if (x * 5 + y * 3) % 11 == 0 else HEAT[core], (x, y))
    return img


def vent() -> Image.Image:
    img = full(ENAMEL['d'])
    for y in range(1, 15, 3):
        rect(img, 1, y, 14, y, ENAMEL['f'])
        rect(img, 1, y + 1, 14, y + 1, (40, 48, 50, 255))
        rect(img, 1, y + 2, 14, y + 2, ENAMEL['a'])
    return framed(img, ENAMEL['b'], ENAMEL['f'])


def filter_face(state: str) -> Image.Image:
    """Pleated paper behind a frame; blowing, a red ribbon streams from the bottom bar."""
    img = full(ENAMEL['d'])
    if state == 'empty':
        rect(img, 1, 1, 14, 14, (34, 38, 42, 255))
        for i in range(2, 14, 3):
            rect(img, i, 2, i, 13, (58, 64, 68, 255))
    else:
        for x in range(1, 15):
            tone = ((250, 250, 244), (226, 228, 224), (196, 200, 198), (228, 230, 224))[x % 4]
            rect(img, x, 1, x, 14, (*tone, 255))
        for y in (5, 10):
            rect(img, 1, y, 14, y, (178, 182, 180, 255))
    framed(img, ENAMEL['a'], ENAMEL['f'])
    if state == 'running':
        for x, y in ((3, 13), (4, 13), (5, 12), (6, 12), (7, 13), (10, 13), (11, 12), (12, 12)):
            dots(img, (214, 54, 44, 255), (x, y))
    return img


def lamp(on: bool) -> Image.Image:
    img = full((250, 252, 255, 255) if on else (196, 204, 208, 255))
    rect(img, 0, 0, 15, 0, (255, 255, 255, 255))
    rect(img, 0, 15, 15, 15, (150, 160, 168, 255))
    for x in (0, 15):
        rect(img, x, 0, x, 15, (120, 126, 132, 255))
    return img


def table() -> Image.Image:
    img = full((206, 212, 218, 255))
    rng = Random('table')
    for y in range(16):  # brushed steel: the strokes run left to right
        for x in range(0, 16, 4):
            tone = rng.choice((198, 206, 212, 220))
            rect(img, x, y, x + 3, y, (tone, tone + 5, tone + 10, 255))
    return framed(img, (236, 242, 246, 255), (150, 158, 168, 255))


def lead_liner() -> Image.Image:
    img = grain(full((116, 122, 134, 255)), 'liner', (136, 142, 154, 255), (96, 102, 114, 255), 0.14)
    rect(img, 0, 0, 15, 0, (160, 166, 178, 255))
    return img


def bath() -> Image.Image:
    img = full((150, 204, 206, 150))
    for x, y in ((2, 3), (3, 3), (4, 3), (9, 6), (10, 6), (11, 6), (5, 11), (6, 11), (12, 12), (13, 12)):
        dots(img, (222, 246, 246, 190), (x, y))
    return img


def granite() -> Image.Image:
    img = grain(full(STONE['b']), 'granite', STONE['a'], STONE['c'], 0.24)
    rng = Random('granite flecks')
    for _ in range(10):
        dots(img, STONE['w'], (rng.randrange(16), rng.randrange(16)))
        dots(img, STONE['d'], (rng.randrange(16), rng.randrange(16)))
    return framed(img, STONE['w'], STONE['d'])


def furnace_front() -> Image.Image:
    img = enamel()
    rect(img, 1, 12, 14, 12, ENAMEL['e'])
    rect(img, 1, 13, 14, 13, ENAMEL['a'])
    for x in (2, 13):
        dots(img, ENAMEL['a'], (x, 3))
        dots(img, ENAMEL['f'], (x, 4))
    return img


def collar() -> Image.Image:
    """Fire clay round the mouth of the tube."""
    img = full((226, 216, 200, 255))
    disc(img, 8, 7, 5, lambda dx, dy, d: (196, 180, 158, 255) if d > 3.6 else (90, 74, 66, 255))
    return framed(img, (246, 240, 228, 255), (170, 156, 138, 255))


def mouth(hot: bool) -> Image.Image:
    img = full((54, 46, 46, 255))
    disc(img, 8, 7, 4, lambda dx, dy, d: (HEAT['W' if d < 1.2 else 'Y' if d < 2.4 else 'o'] if hot else (38, 34, 38, 255) if d < 2.6 else (82, 72, 70, 255)))
    return img


def cupboard(drawers: bool) -> Image.Image:
    img = enamel()
    if drawers:
        for y in (9, 11, 13):
            rect(img, 1, y, 14, y, ENAMEL['e'])
            rect(img, 6, y + 1, 9, y + 1, (70, 72, 78, 255))
    else:
        rect(img, 7, 10, 7, 15, ENAMEL['f'])
        rect(img, 8, 10, 8, 15, ENAMEL['a'])
        for x in (5, 10):
            rect(img, x, 12, x, 13, (70, 72, 78, 255))
    return img


def mask_plate() -> Image.Image:
    """Chrome on glass: rows of tiny squares."""
    img = full((92, 84, 96, 255))
    for y in range(2, 14, 2):
        for x in range(2, 14, 2):
            dots(img, (206, 220, 232, 255), (x, y))
    return framed(img, (196, 206, 216, 255), (120, 124, 136, 255))


def beam() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            dots(img, (150, 110, 255, 60 + 5 * (15 - y)), (x, y))
    return img


def solar(kind: str) -> Image.Image:
    img = full((196, 204, 214, 255))
    if kind == 'back':
        return framed(grain(full((222, 224, 222, 255)), 'back', (236, 238, 236, 255), (204, 206, 206, 255)), (246, 246, 246, 255), (170, 172, 174, 255))
    for ty in range(2):
        for tx in range(4):
            x0, y0 = tx * 4, ty * 8
            if kind == 'empty':
                rect(img, x0, y0, x0 + 2, y0 + 6, (120, 126, 136, 255))
                continue
            rect(img, x0, y0, x0 + 2, y0 + 6, (30, 42, 92, 255))
            rect(img, x0, y0, x0 + 2, y0, (58, 78, 146, 255))
            rect(img, x0, y0, x0, y0 + 6, (48, 64, 126, 255))
            for y in (2, 4):
                rect(img, x0, y0 + y, x0 + 2, y0 + y, (96, 112, 160, 255))
    return img


# ---------------------------------------------------------------------------
# Items
# ---------------------------------------------------------------------------

def item(p: dict[str, RGBA], *lines: str, x: int = 0, y: int = 0, line: bool = True) -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    stamp(img, p, art(*lines), x, y)
    return outline(img) if line else img


GLASS = pal(w=(255, 255, 255), a=(226, 242, 246), b=(190, 218, 226), c=(150, 184, 196), d=(108, 142, 156), k=(74, 98, 112))


def fused_quartz() -> Image.Image:
    return item(GLASS, '....wwab....', '..wwaaabbc..', '.waaawabbbc.', 'waabbaabbbcc', 'wabbbbaabbcd', 'aabwbbbbbccd', 'abwbbbcbbcdd', '.bbbbccbccd.', '..cbbcccdd..', '....cddd....', x=2, y=3)


def quartz_tube() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i in range(11):
        x, y = 2 + i, 12 - i
        for k, key in enumerate('kwabck'):
            px, py = x + k // 2, y + (k + 1) // 2 - 1
            if 0 <= px < 16 and 0 <= py < 16:
                dots(img, GLASS[key], (px, py))
    dots(img, GLASS['k'], (12, 1), (13, 1), (14, 2), (2, 13), (3, 14), (1, 12))
    dots(img, GLASS['d'], (13, 2), (3, 13))
    return img


def quartz_crucible() -> Image.Image:
    return item(GLASS, '..bwwwwwab..', '.bdkkkkkkdb.', 'wbbdddddbbcd', 'wabbbbbbbbcd', 'waabbbbbbccd', '.aabwbbbbcd.', '.wabwbbbccd.', '..abbbbbcd..', '...bbbccd...', '....cdd.....', x=2, y=3)


BOTTLE = ('....dkk....', '....wbk....', '....acd....', '...wabcd...', '..wabbbcd..', '.wabbbbbcd.', '.wablllbcd.', '.wabllLbcd.', '.wablLLbcd.', '.aablllbcd.', '.abFFFFFcd.', '.abFFFFfcd.', '.abFFFffcd.', '..cdddddk..')


def bottle(fill: tuple[int, int, int] | None, label: tuple[int, int, int] = (238, 230, 204)) -> Image.Image:
    fill_light = fill or (206, 228, 234)
    p = {**GLASS, **pal(l=label, L=tuple(max(0, c - 40) for c in label), F=fill_light, f=tuple(max(0, c - 26) for c in fill_light))}
    return item(p, *BOTTLE, x=2, y=1)


def powder(a, b, c, d) -> Image.Image:
    p = pal(a=a, b=b, c=c, d=d)
    return item(p, '.....ab.....', '...aaabb....', '..aababbc...', '.aabaabbbc..', '.abaabbbcbc.', 'aabbabbcbbcd', 'abbbbbcbccdd', '.ccccdcdddd.', x=2, y=6)


def bar(p: dict[str, RGBA], round_end: bool) -> Image.Image:
    """A bar lying slantwise, its near end cut square (or, a grown rod, round)."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i in range(9):
        x, y = 3 + i, 10 - i
        for k, key in enumerate('wabcde'):
            dots(img, p[key], (x + (k + 1) // 2, y + k // 2))
    rect(img, 1, 11, 4, 13, p['b'])
    dots(img, p['w'], (1, 11), (2, 11), (1, 12))
    dots(img, p['d'], (4, 13), (3, 13), (4, 12))
    if round_end:
        dots(img, CLEAR, (1, 13))
        dots(img, p['a'], (2, 12), (3, 12))
    return outline(img)


def boule(p: dict[str, RGBA]) -> Image.Image:
    """As it comes off the puller: a thread of seed, the shoulder, the body with its growth rings, the pointed tail."""
    return item(p, '......ww........', '......ac........', '......ac........', '.....wabd.......', '....waabcd......', '...waabbbcd.....', '...wabbbccd.....', '...waabbbcd.....',
                '...wabbbccd.....', '...waabbbcd.....', '...wabbbccd.....', '...waabbbcd.....', '....abbccd......', '.....bccd.......', '......cd........', x=2, y=0)


def seed(p: dict[str, RGBA]) -> Image.Image:
    return item(p, '....wa', '...wabd', '..wabd.', '.wabd..', 'wabd...', '.bd....', x=5, y=5)


def pellet_body() -> Image.Image:
    grey = pal(a=(255, 255, 255), b=(222, 222, 222), c=(180, 180, 180), d=(132, 132, 132))
    img = Image.new('RGBA', (16, 16), CLEAR)
    for x, y in ((3, 8), (8, 9), (6, 4), (10, 5)):
        stamp(img, grey, art('.ab.', 'abbc', 'bbcd', '.cd.'), x, y)
    return img


def wafer_body() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    disc(img, 8, 8, 6.2, lambda dx, dy, d: (255, 255, 255, 255) if lit(dx, dy) > 0.6 and d > 2 else (232, 232, 232, 255) if lit(dx, dy) > -0.2 else (202, 202, 202, 255))
    rect(img, 5, 14, 10, 14, CLEAR)
    for i in (5, 8, 11):  # scribed streets
        for t in range(3, 13):
            if math.hypot(t - 7.5, i - 7.5) < 5.6:
                dots(img, (176, 176, 176, 255), (t, i), (i, t))
    return img


def germanium_wafer() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    stamp(img, GE, art('..wwaab.....', '.waaabbbc...', 'waaabbbbcc..', 'aaabbbbbccd.', '.abbbbbcccdd', '..bbbbcccdd.', '...bccccdd..', '....ccdd....'), 2, 4)
    return outline(img)


def jar_of_resist() -> Image.Image:
    p = pal(k=(60, 34, 26), d=(96, 52, 30), c=(140, 76, 34), b=(184, 108, 46), a=(222, 152, 80), w=(252, 212, 150), l=(238, 228, 200), L=(190, 172, 140), s=(70, 66, 70), S=(110, 106, 112))
    return item(p, '...SSSs...', '...Ssss...', '..wabcdk..', '.wabbbcdk.', '.abllllck.', '.ablLLlck.', '.abllllck.', '.abbbbcdk.', '.abbbccdk.', '..cddddk..', x=3, y=3)


def photomask() -> Image.Image:
    p = pal(w=(250, 254, 255), a=(206, 222, 232), b=(168, 186, 200), k=(64, 58, 76), K=(98, 90, 112))
    return item(p, 'wwwwwwwwwwwb', 'waaaaaaaaaab', 'wakkkkkkkkab', 'wakakKkakkab', 'wakkkkkkkkab', 'wakkakkkakab', 'wakKkkkKkkab', 'wakkakkakkab', 'wakkkkkkkkab', 'waaaaaaaaaab', 'bbbbbbbbbbbb', x=2, y=2)


def whisker() -> Image.Image:
    """Two of them: a straight shank, an S of spring, and the ground point."""
    p = pal(w=(255, 236, 172), a=(232, 188, 102), b=(192, 138, 62), c=(140, 92, 42))
    img = Image.new('RGBA', (16, 16), CLEAR)
    for x0, y0 in ((1, 1), (8, 3)):
        stamp(img, p, art('.wa..', '.wa..', '.wab.', '..wab', '...ab', '..wab', '.wab.', 'wab..', 'ab...', 'wab..', '.bb..', '..c..'), x0, y0)
    return outline(img)


METAL = pal(w=(255, 255, 255), a=(222, 226, 232), b=(184, 190, 200), c=(142, 148, 162), d=(100, 106, 122), k=(62, 66, 80), g=(240, 206, 110), G=(196, 150, 60), r=(210, 60, 48))


def header() -> Image.Image:
    """The base of a can: a rim of steel, a bead of glass, three gilt leads."""
    return item(METAL, '..wwaaab..', '.waddddbc.', 'waddwddbbc', 'aaddddbbcd', '.bbbbbccd.', '...g.g.g..', '...g.g.g..', '..gG.g.Gg.', '..g..g..g.', '..g..g..g.', x=3, y=3)


def diode_glass() -> Image.Image:
    p = {**GLASS, **pal(g=(240, 206, 110), G=(196, 150, 60), m=(130, 134, 150), r=(210, 60, 48))}
    img = Image.new('RGBA', (16, 16), CLEAR)
    stamp(img, p, art('............g', '...........G.', '..........g..', '......wab.G..', '.....wrabg...', '....wargcd...', '...waGmcd....', '...abmcd.....', '..gbccd......', '.G.cdd.......', '.g...........', 'G............'), 1, 2)
    return outline(img)


def point_contact() -> Image.Image:
    """The first production type: a brass cartridge with a hole in its flank to adjust the whiskers through."""
    p = pal(w=(255, 244, 190), a=(236, 206, 118), b=(204, 164, 74), c=(158, 118, 50), d=(108, 78, 36), k=(48, 40, 44), g=(214, 218, 226), G=(150, 156, 168))
    return item(p, '..waabbc..', '..waabbc..', '.wwaabbcd.', '.waakkbcd.', '.waakkbcd.', '.waaabbcd.', '.waaabbcd.', '.bbbbccdd.', '..dkkkkd..', '...g..g...', '...g..g...', '...G..G...', x=3, y=2)


def alloy_can() -> Image.Image:
    """Glass bulb painted black, a red dot at the collector."""
    p = pal(w=(150, 150, 162), a=(96, 96, 108), b=(58, 58, 68), c=(36, 36, 44), k=(18, 18, 24), g=(226, 230, 236), G=(160, 166, 178), r=(224, 58, 46))
    return item(p, '...aab....', '..wabbc...', '.wabbbck..', '.wabrbck..', '.wabbbck..', '.abbbbck..', '.abbbcck..', '..bccck...', '..g.g.g...', '..g.g.g...', '..G.g.G...', '.G..g..G..', x=3, y=2)


def planar_can() -> Image.Image:
    return item(METAL, '..wwaabb..', '.wwaaabbc.', '.waaabbcd.', '.waaabbcd.', '.waaabbcd.', 'wwaaabbccd', 'abbbbcccdd', '..g..g.g..', '..g..g.g..', '..G..g.G..', '.G...g..G.', x=3, y=2)


def power_diode() -> Image.Image:
    p = {**METAL, **pal(o=(232, 150, 96), O=(190, 104, 60), q=(136, 70, 44), p=(244, 238, 226), P=(206, 196, 178))}
    return item(p, '....gG....', '....gG....', '...wpPd...', '...wpPd...', '..wabbcd..', '.waabbbcd.', 'wwaabbbccd', 'daabbbccdk', '...oOOq...', '...oOq....', '...oOOq...', '...oOq....', x=3, y=2)


def solar_cell() -> Image.Image:
    p = pal(a=(110, 130, 190), b=(58, 78, 146), c=(34, 48, 102), d=(22, 32, 74), s=(210, 218, 228))
    return item(p, 'aaaaaaaaaaab', 'assssssssssb', 'abbbbcccccdb', 'abbbbbccccdb', 'assssssssssb', 'abbbbbccccdb', 'abbbbbbcccdb', 'assssssssssb', 'abbbbbbbccdb', 'abbbbbbbbcdb', 'dddddddddddd', x=2, y=2)


def chip() -> Image.Image:
    """Ceramic body, a gold lid in the middle, seven legs a side."""
    p = pal(w=(250, 246, 240), a=(224, 216, 206), b=(190, 180, 170), c=(150, 140, 134), g=(250, 220, 120), G=(206, 160, 66), s=(216, 222, 230), S=(150, 158, 172))
    img = Image.new('RGBA', (16, 16), CLEAR)
    stamp(img, p, art('.s.s.s.s.s.s.', '.s.s.s.s.s.s.', 'wwwwwwwwwwwwa', 'waaaggggaaaab', 'aaaaggGGaaabb', '.aaaggGGaaabb', 'aaaaGGGGaaabc', 'bbbbbbbbbbbcc', '.S.S.S.S.S.S.', '.S.S.S.S.S.S.'), 1, 3)
    return outline(img)


def rf_coil() -> Image.Image:
    p = pal(w=(255, 224, 184), a=(240, 170, 114), b=(206, 120, 72), c=(156, 80, 50), d=(104, 50, 36))
    return item(p, '....wab.....', '..wab.bab...', '.wa.....bc..', '.ab.....bc..', '..babbabcc..', '..wab.bab...', '.wa.....bc..', '.ab.....bc..', '..babbabccab', '.......cccbc', 'wabbbbbbc...', x=2, y=3)


def filter_pack() -> Image.Image:
    p = pal(w=(255, 255, 250), a=(234, 236, 230), b=(206, 210, 206), c=(168, 174, 172), m=(150, 122, 88), M=(108, 84, 60))
    return item(p, 'mmmmmmmmmmmM', 'mwabwabwabcM', 'mwabwabwabcM', 'mwabwabwabcM', 'mcccccccccccM'[:12], 'mwabwabwabcM', 'mwabwabwabcM', 'mcccccccccccM'[:12], 'mwabwabwabcM', 'mwabwabwabcM', 'MMMMMMMMMMMM', x=2, y=2)


def clean_suit() -> Image.Image:
    p = pal(w=(255, 255, 255), a=(238, 242, 246), b=(210, 218, 226), c=(174, 184, 196), d=(132, 144, 160))
    return item(p, '...waab...', '..waddbb..', '..wadddb..', '.wwaabbbb.', 'wwaaabbbbc', 'waaaabbbbc', 'wa.aabb.bc', 'wa.aabb.bc', 'ab.aabb.cc', '...aabb...', '..waabbb..', '..wa..bc..', '..wa..bc..', '..ab..cc..', x=3, y=1)


def hot_probe() -> Image.Image:
    """A meter in the hand and two needles on leads, one of them red with heat."""
    p = pal(k=(44, 42, 50), K=(74, 72, 82), w=(250, 246, 228), r=(206, 48, 38), s=(222, 228, 236), S=(150, 158, 170), h=(255, 150, 70), H=(220, 80, 40), b=(96, 60, 40))
    return item(p, 'kkkkkkk.....', 'kwwwwwk.....', 'kwwrwwk.....', 'kwrwwwk.....', 'kkkkkkkr....', 'KKKKKKkr....', 'KkKKkKk.r.b.', '.b......b.r.', '..b....KK..r', '...bb..KK.bb', '....s..h..bb', '....S..H....', '....S..H....', x=2, y=1)


def four_point() -> Image.Image:
    p = {**METAL, **pal(k=(44, 42, 50), K=(82, 80, 92), h=(120, 118, 130), y=(236, 200, 96))}
    return item(p, '......kKk...', '.....kKKk...', '....kKhk....', '...kKhk.....', '..kkkkkkkk..', '.kyyyyyyyyk.', '.kKKKKKKKKk.', '..a.a..a.a..', '..b.b..b.b..', '..b.b..b.b..', '..c.c..c.c..', '..d.d..d.d..', x=2, y=2)


def wire_saw() -> Image.Image:
    p = pal(k=(66, 42, 30), m=(148, 98, 58), M=(110, 70, 42), s=(230, 236, 242), S=(166, 174, 186), f=(120, 128, 142), F=(84, 90, 104))
    return item(p, '.ffffffffF...', 'fF......FF...', 'f........F...', 'f........F...', 'f........FmM.', 'sSsSsSsSsSmmM', '..........mM.', '..........MM.', x=1, y=4)


def main() -> None:
    semi = {
        'enamel': enamel(), 'enamel_top': enamel(top=True), 'enamel_dark': enamel(dark=True), 'casting': casting(), 'quartz': quartz(), 'quartz_top': quartz_top(),
        'dials': dials(), 'sight': sight('cold'), 'sight_running': sight('warm'), 'melt': sight('melt'), 'mantle': mantle(False), 'mantle_running': mantle(True),
        'chloride': chloride(), 'rings': rings(), 'silicon': crystal(SI, 'si'), 'germanium': crystal(GE, 'ge'), 'rod_hot': glowing('Y', 'y'), 'coil_hot': glowing('o', 'r'),
        'vent': vent(), 'filter': filter_face('still'), 'filter_running': filter_face('running'), 'filter_empty': filter_face('empty'), 'lamp': lamp(False),
        'lamp_running': lamp(True), 'table': table(), 'liner': lead_liner(), 'bath': bath(), 'granite': granite()}
    single = {
        'diffusion_furnace_front': furnace_front(), 'diffusion_furnace_collar': collar(), 'diffusion_furnace_mouth': mouth(False), 'diffusion_furnace_mouth_running': mouth(True),
        'etching_sink_front': cupboard(False), 'clean_bench_front': cupboard(True), 'mask_aligner_plate': mask_plate(), 'mask_aligner_beam': beam(),
        'solar_panel_cells': solar('cells'), 'solar_panel_empty': solar('empty'), 'solar_panel_back': solar('back')}
    items = {
        'fused_quartz': fused_quartz(), 'quartz_tube': quartz_tube(), 'quartz_crucible': quartz_crucible(), 'reagent_bottle': bottle(None),
        'trichlorosilane_bottle': bottle((226, 236, 206), (232, 120, 84)), 'germanium_tetrachloride_bottle': bottle((214, 228, 240), (126, 170, 214)),
        'pure_germanium_dioxide': powder((255, 255, 255), (242, 244, 246), (214, 220, 228), (174, 182, 196)),
        'germanium_bar': bar(GE, False), 'silicon_rod': bar(SI, True), 'germanium_crystal': boule(GE), 'silicon_crystal': boule(SI),
        'germanium_seed': seed(GE), 'silicon_seed': seed(SI), 'germanium_wafer': germanium_wafer(), 'photoresist': jar_of_resist(), 'photomask': photomask(),
        'cat_whisker': whisker(), 'transistor_header': header(), 'crystal_diode': diode_glass(), 'point_contact_transistor': point_contact(),
        'alloy_transistor': alloy_can(), 'planar_transistor': planar_can(), 'power_diode': power_diode(), 'solar_cell': solar_cell(), 'integrated_circuit': chip(),
        'rf_coil': rf_coil(), 'filter_pack': filter_pack(), 'clean_suit': clean_suit(), 'hot_probe': hot_probe(), 'four_point_probe': four_point(), 'wire_saw': wire_saw(),
        # grey: paint_looks_textures.py splits these two into a body to be tinted and an outline
        'silicon_wafer': outline(wafer_body()), 'doping_pellet': outline(pellet_body())}
    for name, img in {**semi, **single, **items}.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
    for name, img in semi.items():
        save(img, BLOCK / 'semi' / f'{name}.png')
    for name, img in single.items():
        save(img, BLOCK / f'{name}.png')
    for name, img in items.items():
        save(img, ITEM / f'{name}.png')
    save(atlas([*semi.items(), *single.items()], scale=10), PREVIEW / 'atlas_semiconductor_blocks.png')
    save(atlas(list(items.items()), scale=12), PREVIEW / 'atlas_semiconductor_items.png')
    print(f'{len(semi) + len(single) + len(items)} semiconductor textures painted')


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
"""Paint the textures of the rubber and plastics module (docs/046).

Run:  python scripts/paint_polymer_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_polymer.png. Same input, same output.
"""
from __future__ import annotations

from math import atan2, hypot, tau
from random import Random

from PIL import Image

from paint_gaps_early_textures import draw
from paint_life_textures import ramp
from paint_m2_textures import atlas, paint
from paint_textures import BLOCK, ITEM, PREVIEW, save
from paint_upgrade_world_textures import pipe_sheet

# Smoked sheet amber a-d, raw latex white w-u, black rubber K k g, red R S, PE ivory e f h,
# PVC bone v V, PTFE white P p, steel i j, cloth L M N, leaf greens G H I, brass B C.
KIT = dict(a=(205, 158, 92), b=(172, 124, 62), c=(132, 90, 44), d=(92, 60, 30),
           w=(246, 243, 232), v=(226, 221, 204), u=(196, 190, 172),
           K=(28, 28, 32), k=(52, 52, 58), g=(78, 78, 86),
           R=(206, 76, 54), S=(150, 46, 38),
           e=(238, 240, 232), f=(214, 218, 208), h=(184, 188, 178),
           V=(206, 200, 178), P=(250, 251, 252), p=(222, 226, 230),
           i=(176, 184, 198), j=(112, 120, 136),
           L=(206, 198, 176), M=(170, 160, 136), N=(128, 118, 96),
           G=(96, 158, 70), H=(64, 118, 48), I=(40, 82, 34),
           B=(238, 204, 112), C=(180, 140, 62), Y=(244, 216, 90), O=(120, 86, 48), Q=(84, 58, 34), q=(216, 136, 88))
RUBBER = ramp((205, 158, 92), (172, 124, 62), (132, 90, 44), (92, 60, 30), (56, 36, 20), **KIT)
DARK = ramp((78, 78, 86), (52, 52, 58), (38, 38, 44), (28, 28, 32), (16, 16, 20), **KIT)
PALE = ramp((238, 240, 232), (214, 218, 208), (184, 188, 178), (150, 154, 146), (112, 116, 110), **KIT)


def seeds() -> Image.Image:
    """A pinch of thin dandelion achenes, each with its little pappus."""
    return draw(PALE, '', '....w..O...w', '...OwO.w.OwO', '....O..O..O', '.O..............', '..O..w.O.w', '.w.O.O.wO.O',
                '..O.w.O..w', '....O....O', '..O....O....w', '.OwO..OwO..OwO', '..O....O....O')


def rubber_root() -> Image.Image:
    """A forked tan root, milky beads where it is snapped."""
    return draw(RUBBER, '', '......GH', '.....GHI', '......QI', '.....OQ', '.....OQQ', '....OQQQb', '....OQQw', '...OQQQ',
                '...OQw.Q', '..OQQ..QQ', '..OQ...OQ', '.OQw....Qw', '.OQ.....Q', '.Ow')


def crushed_root() -> Image.Image:
    """The same root through the rolls: shredded fibre, wet with latex."""
    return draw(RUBBER, '', '..QOQ.wQO.QQ', '.OQwQOQQOQQw', '..QQOQwQQOQ', '.wOQQQOQQQQO', '..QOwQQOQwQ', '.OQQQQwQQOQQ',
                '..wQOQQQQQw', '.QQOQwOQOQQ', '..OQQQQwQQO')


def coagulum() -> Image.Image:
    """A curdled lump of raw rubber, pale and knobbly."""
    return draw(RUBBER, '', '.....aab', '...aawaabb', '..awaaabbab', '..aabawabbab', '.aabbaabbabb', '.abwabbaabbc',
                '.aabbabbwbbc', '.abbbaabbbcc', '..bbwbbabcc', '...bbbbccc', '.....bcc')


def rubber_sheet_item() -> Image.Image:
    """A ribbed crepe sheet, folded over once."""
    return draw(RUBBER, '', '..aaaaaaaaab', '.awawawawaab', '.aabababbbbc', '.abbbbbbbbbc', '..bbbbbbbbc', '.babababbbc',
                '.bwbwbwbwbbc', '.bbbbbbbbbbc', '.bcbcbcbccc', '..cccccccc')


def cured(tone) -> Image.Image:
    """A clean-cut block of cured rubber."""
    key = tone
    return draw(key, '', '...11111112', '..1111111223', '.11111111233', '.12222222233', '.12222222234', '.12222222234',
                '.12222222334', '.22333333344', '.23333333444', '..344444444')


def ebonite() -> Image.Image:
    """A hard black slab, one corner polished to a shine."""
    return draw(DARK, '', '...11111112', '..11w111.223', '.11111111233', '.12222222233', '.12222222234', '.122i2222234',
                '.12222222334', '.22333333344', '.23333333444', '..344444444')


def carbon_black() -> Image.Image:
    """A soft heap of soot, blacker than charcoal."""
    return draw(DARK, '', '', '', '......34', '....33343', '...3334433', '..334443343', '.33444344433', '.34444444443',
                '344444444444', '444444444444')


def rubberised_fabric() -> Image.Image:
    """Cloth with its rubbered face turned back at one corner."""
    return draw(RUBBER, '', '.LMLMLMLMLM', '.MLMLMLMLML', '.LMLMLMLMLM', '.MLMLbbbbbb', '.LMLMbaabbc', '.MLMLbabbbc',
                '.LMLMbbbbbc', '.MLMLbbbbcc', '.LMLMbccccc', '.MLMLM')


def hose() -> Image.Image:
    """A coiled black hose with brass unions."""
    return draw(DARK, '', '...2222223', '..2333333323', '.23.......23', '.23........23', '.B3........2B', '.C2........3C',
                '.23........23', '..23......23', '...23333332', '....222222')


def gasket() -> Image.Image:
    """A flat ring with four bolt holes."""
    return draw(DARK, '', '....22222', '..222333222', '..23..w..32', '.23.......32', '.2w..222..w2', '.23..2.3..32',
                '.23..233..32', '.2w...3...w2', '..23.....32', '..223...322', '....22333')


def belt() -> Image.Image:
    """An endless band folded flat, canvas plies showing at the cut edge."""
    return draw(DARK, '', '..2222222223', '.23333333332', '.2LMLMLMLML3', '.23333333323', '.32.......23', '.23.......32',
                '.2333333333', '.3LMLMLMLM2', '.2333333332', '..322222223')


def solid_tyre() -> Image.Image:
    """A thick black band on a red steel rim."""
    return draw(DARK, '.....22222', '...222333222', '..2333333333', '..33RRRRRR33', '.23RRSSSSR32', '.23RS...SR32', '.23RS...SR32',
                '.23RS...SR32', '.23RSSSSSR32', '..33RRRRR33', '..2333333332', '...22233322')


def ring(tones, tread=lambda turn, radius: 0, band=None, hole=3.2) -> Image.Image:
    """A tyre seen from the side, lit from the upper left. `tones` run from light to dark; `tread` darkens or lightens a
    pixel by its turn (0 to 1) and radius; `band` = (radius, colour) paints the sidewall."""
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            radius = hypot(dx, dy)
            if not hole <= radius <= 7.6:
                continue
            light = 1.4 + (dx + dy) / 6 + (0.9 if radius < hole + 0.9 else 0)
            colour = tones[max(0, min(len(tones) - 1, round(light + tread((atan2(dy, dx) / tau) % 1, radius))))]
            if radius > 6.75 or radius < hole + 0.45:
                colour = (14, 14, 18)
            elif band and abs(radius - band[0]) < 0.55:
                colour = band[1][0 if dx + dy < 2 else 1]
            img.putpixel((x, y), (*colour, 255))
    return img


def lugs(count, depth=1.6, inner=5.2):
    """Tread blocks round the crown."""
    return lambda turn, radius: depth if radius > inner and int(turn * count * 2) % 2 else 0


BLACK = [(112, 112, 122), (84, 84, 94), (62, 62, 70), (44, 44, 52), (30, 30, 36)]
GREY = [(150, 146, 138), (124, 120, 114), (102, 98, 94), (82, 78, 76), (62, 60, 58)]
GUM = [(238, 214, 160), (218, 184, 122), (196, 156, 94), (166, 124, 70), (132, 94, 52)]
PALE_GUM = [(250, 248, 240), (232, 228, 214), (210, 206, 190), (184, 178, 162), (150, 146, 132)]


def green_tyre() -> Image.Image:
    """A pale uncured carcass, the plies showing."""
    return ring(GUM, lambda turn, radius: 1 if int(turn * 32 + radius) % 2 else 0)


def pneumatic_tyre() -> Image.Image:
    """The natural-rubber tyre of lorries and tractors: coarse blocks round the crown."""
    return ring(BLACK, lugs(9, 2.4))


def gloves() -> Image.Image:
    """A pair of long amber gauntlets."""
    return draw(RUBBER, '', '..ab....ab', '..aab..baa', '..aab..baa', '..abb..bba', '..abb..bba', '.aabb..bbaa',
                '.babab.babab', '.babab.babab', '.aabbb.bbbaa', '..abb...bba', '...bb...bb')


def boots() -> Image.Image:
    """Two black wellingtons."""
    return draw(DARK, '', '..22...22', '..k2...k2', '..22...22', '..k2...k2', '..22...22', '..22...22', '..222..222',
                '..2222.2222', '..2232.2232', '..3333.3333')


def apron() -> Image.Image:
    """A rubbered cloth apron on its neck loop."""
    return draw(DARK, '', '.....333', '....3...3', '....22222', '....2k2k2', '..2222222222', '.2a22222222a', '.2.22k2k22.2',
                '...2222222', '...22k2k22', '...2222222', '...2222222', '....22222')


def resin(key, letter) -> Image.Image:
    """A heap of pale polymer powder."""
    return draw(key, '', '', '', '......' + letter * 2, '....' + letter * 5, '...' + letter * 8, '..' + letter * 10,
                '.' + letter * 12, '.' + letter * 12, letter * 14, letter * 14)


def buna() -> Image.Image:
    """A dark synthetic slab, duller than ebonite."""
    return draw(DARK, '', '...gggggggk', '..ggggggggkk', '.gggggggggkk', '.gkkkkkkkkkk', '.gkkkkkkkkk2', '.gkkkkkkkkk2',
                '.gkkkkkkkk22', '.kk222222222', '..2222222222')


def sbr_crumb() -> Image.Image:
    """SBR as it leaves the pot: a heap of pale, knobbly crumb."""
    return draw(PALE, '', '', '.....112', '....11122', '...1w11212', '..112122122', '..12212w212', '.122122122122',
                '.1221w221221', '122212212222', '222222222222')


def sbr_tread_block() -> Image.Image:
    """SBR tread stock: the cured black block with a pale shoulder stripe where the batch was chalked."""
    img = cured(DARK)
    rng = Random('sbr tread')
    for _ in range(10):
        x, y = rng.randrange(2, 12), rng.randrange(2, 11)
        if img.getpixel((x, y))[3] > 0:
            img.putpixel((x, y), (70, 70, 78, 255))
    for i in range(6):
        x, y = 3 + i, 3 + i
        if img.getpixel((x, y))[3] > 0:
            img.putpixel((x, y), (214, 218, 208, 255))
    return img


def buna_tread_block() -> Image.Image:
    """Buna tread: the dull slab, flecked where the black never quite mixed in."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    img.paste(buna(), (0, 0))
    rng = Random('buna tread')
    for _ in range(9):
        x, y = rng.randrange(2, 12), rng.randrange(2, 10)
        if img.getpixel((x, y))[3] > 0:
            img.putpixel((x, y), (16, 16, 20, 255))
    return img


def sbr_green_tyre() -> Image.Image:
    """The SBR carcass before the press: paler gum over the same plies."""
    return ring(PALE_GUM, lambda turn, radius: 1 if int(turn * 32 + radius) % 2 else 0)


def sbr_tyre() -> Image.Image:
    """The SBR tyre of motor cars: fine tread and a white wall."""
    return ring(BLACK, lugs(20, 0.8, 6), band=(4.9, ((236, 234, 226), (196, 194, 188))))


def buna_tyre() -> Image.Image:
    """The stopgap tyre: grey, bald, and cracked already."""
    return ring(GREY, lambda turn, radius: 3 if any(abs(turn - crack) * radius < 0.13 for crack in (0.07, 0.31, 0.46, 0.7, 0.9)) else 0)


def film() -> Image.Image:
    """A rolled length of clear film, light catching the roll."""
    return draw(PALE, '', '..111112', '..1w11122', '..1111222', '..1w11222', '..111222233333', '..1112222.2222',
                '..1w1122', '..1111222', '..111222', '..11222', '...122')


def coil_former() -> Image.Image:
    """A ribbed bobbin standing on end."""
    return draw(PALE, '', '...v1111v', '...1vvvv1', '....1111', '....1vv1', '....1111', '....1vv1', '....1111',
                '....1vv1', '....1111', '...1vvvv1', '...v1111v')


def ptfe_sheet() -> Image.Image:
    """A dead-white sintered slab."""
    return draw(PALE, '', '...PPPPPPPp', '..PPPPPPPppp', '.PPPPPPPpppp', '.PppppppppppP', '.Pppppppppppp', '.Pppppppppppp',
                '.ppppppppppp2', '.pp222222222', '..2222222222')


# ---------------------------------------------------------------- the fibres (docs/046)
GOLD = ramp((244, 216, 120), (222, 186, 84), (192, 152, 56), (156, 118, 40), (118, 86, 28), **KIT)


def crystal_heap(key, letter, sparkle='w') -> Image.Image:
    """A heap of crystals, a few facets catching the light."""
    return draw(key, '', '', '', '......' + letter * 2, '....' + letter + sparkle + letter * 3,
                '...' + letter * 3 + sparkle + letter * 4, '..' + letter * 6 + sparkle + letter * 3,
                '.' + letter * 4 + sparkle + letter * 7, '.' + letter * 12,
                letter * 6 + sparkle + letter * 7, letter * 14)


def nylon_chips_item() -> Image.Image:
    """Little ivory pellets, each with its shadowed edge."""
    return draw(PALE, '', '', '..11.2.11', '..11..11.2', '.2..11..11', '..11.211..1', '.11..11..11',
                '..2.11.2.1', '.11..11..2', '..11..11.11', '.2.11..11')


def filament() -> Image.Image:
    """A flanged bobbin of fresh-spun filament, a limp tail hanging off it."""
    return draw(PALE, '', '...jjjjjjj', '...j11111j', '...j1w111j', '...j11111j', '...j111w1j', '...j11111j',
                '...jjjjjjj', '......1', '.....1', '.....1...1', '......111')


def hank(key) -> Image.Image:
    """A wound hank of yarn, the skein tied at the waist."""
    return draw(key, '', '..1111222', '.112211222', '.121121122', '.211212212', '.121121221', '..3333333',
                '.112211222', '.122112122', '.211221212', '.122112212', '..2221222', '...22222')


def cloth_bolt(key) -> Image.Image:
    """A folded bolt of cloth, the weave showing along the top."""
    return draw(key, '', '.1212121212', '.2121212121', '.1111111112', '.1222222223', '.1222222223', '.2111111112',
                '.2222222233', '.1111111122', '.2222222233', '..333333333')


def nylon_rope_item() -> Image.Image:
    """A coiled pale rope, the lay of the strands showing."""
    return draw(PALE, '', '...222222', '..21121122', '.221....212', '.12......21', '.21......12', '.12......21',
                '.221....122', '..21211212', '...222122', '.....2..2', '.....22.22')


def nylon_belt_item() -> Image.Image:
    """The cord belt folded flat: black rubber, pale nylon plies at the cut."""
    return draw(DARK, '', '..2222222223', '.23333333332', '.2eeefeeefe3', '.23333333323', '.32.......23', '.23.......32',
                '.2333333333', '.3eeefeeef2', '.2333333332', '..322222223')


def nylon_rod() -> Image.Image:
    """A slim rod over its shoulder, the pale line down to the hook."""
    return draw(RUBBER, '', '..........Qw', '.........Q.w', '........Q..w', '.......Q...w', '......Q....w',
                '.....Q.....w', '....Q......w', '...Q.......w', '..Q......ww', '.Q', 'Q')


def nylon_green_tyre_item() -> Image.Image:
    """The nylon-cord carcass: pale gum with the golden cord of the finished tyre showing."""
    return ring(PALE_GUM, lambda turn, radius: 1 if int(turn * 20 + radius) % 2 else 0, band=(4.9, ((222, 186, 84), (156, 118, 40))))


def nylon_tyre_item() -> Image.Image:
    """The heavy hauler's tyre: coarse lugs and a tan sidewall ring where cotton walls were white."""
    return ring(BLACK, lugs(12, 2.0), band=(4.9, ((222, 186, 84), (156, 118, 40))))


def cable_item() -> Image.Image:
    """A coil of black cable, copper showing at the cut ends."""
    return draw(DARK, '', '...222222', '..22333322', '.223....322', '.23......23', '.23......23', '.23......23',
                '.223....322', '..22333322', '...22222q2', '.........q')


# ---------------------------------------------------------------- blocks

def plastic(tones, seed: str, streaks: int = 5) -> Image.Image:
    """A blow-moulded surface: one tone, faint vertical streaks."""
    light, base, dark = tones
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16), (*base, 255))
    for tone, count in ((light, streaks), (dark, streaks + 1)):
        for _ in range(count):
            x, y, h = rng.randrange(16), rng.randrange(16), rng.randrange(3, 8)
            for i in range(h):
                img.putpixel((x, (y + i) % 16), (*tone, 255))
    return img


PAIL_TONES = ((132, 176, 206), (104, 150, 184), (82, 124, 158))
PE_TONES = ((240, 242, 234), (222, 226, 216), (198, 202, 192))
# Hard polythene: the classic blue blow-moulded drum, and the dark grey works tank.
DRUM_TONES = ((96, 134, 192), (72, 106, 162), (54, 82, 130))
HDPE_TONES = ((104, 110, 120), (82, 88, 98), (62, 68, 78))


def drum_side() -> Image.Image:
    """The blue drum: blow-moulded streaks with two rolling ribs."""
    img = plastic(DRUM_TONES, 'drum side')
    for x in range(16):
        for y in (4, 11):
            img.putpixel((x, y), (116, 152, 204, 255))
            img.putpixel((x, y + 1), (46, 70, 112, 255))
    return img


def hdpe_tank_side() -> Image.Image:
    """The works tank: dark grey, a fill-level sight stripe down one side."""
    img = plastic(HDPE_TONES, 'hdpe side')
    for y in range(16):
        img.putpixel((13, y), (214, 218, 222, 255) if y % 4 else (150, 154, 160, 255))
    return img


def pail_top() -> Image.Image:
    img = plastic(PAIL_TONES, 'pail top')
    for x in range(16):
        for y in range(16):
            if 3 <= x <= 12 and 3 <= y <= 12:
                img.putpixel((x, y), (46, 60, 72, 255))
    return img


def tank_top(rim) -> Image.Image:
    img = plastic(rim, 'tank top')
    for x in range(5, 11):
        for y in range(5, 11):
            img.putpixel((x, y), (40, 44, 50, 255))
    return img


def steel_side() -> Image.Image:
    """The lined tank's shell: riveted grey plate with a white band naming the lining."""
    rng = Random('ptfe shell')
    img = Image.new('RGBA', (16, 16), (150, 158, 170, 255))
    for y in range(16):
        for x in range(16):
            if rng.random() < 0.1:
                img.putpixel((x, y), (128, 136, 150, 255))
    for x in range(16):
        img.putpixel((x, 4), (112, 120, 134, 255))
        img.putpixel((x, 11), (112, 120, 134, 255))
        if x % 4 == 1:
            img.putpixel((x, 3), (90, 96, 108, 255))
            img.putpixel((x, 12), (90, 96, 108, 255))
        img.putpixel((x, 7), (244, 246, 248, 255))
        img.putpixel((x, 8), (244, 246, 248, 255))
    return img


def film_block() -> Image.Image:
    """Translucent sheeting: mostly thin alpha, brighter creases."""
    rng = Random('film sheet')
    img = Image.new('RGBA', (16, 16), (236, 240, 236, 88))
    for _ in range(7):
        x, y, h = rng.randrange(16), rng.randrange(16), rng.randrange(4, 10)
        for i in range(h):
            img.putpixel((x, (y + i) % 16), (250, 252, 250, 150))
    for _ in range(4):
        x, y = rng.randrange(16), rng.randrange(16)
        img.putpixel((x, y), (210, 216, 212, 60))
    return img


def cable_block() -> Image.Image:
    """The sheath: near-black with a dull sheen line."""
    rng = Random('cable')
    img = Image.new('RGBA', (16, 16), (34, 33, 38, 255))
    for y in range(16):
        for x in range(16):
            if rng.random() < 0.12:
                img.putpixel((x, y), (44, 44, 50, 255))
    for x in range(16):
        img.putpixel((x, 5), (58, 58, 66, 255))
    return img


def worn_cable(open_to_copper: bool) -> Image.Image:
    """Rubber left in the sun: bloomed grey, crossed by cracks, and in the end the copper showing in the bottom of them."""
    img = cable_block()
    px = img.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            lift = 26 if open_to_copper else 16
            px[x, y] = (r + lift, g + lift, b + lift - 6, a)
    rng = Random('cracks')
    for x in range(1, 16, 3 if open_to_copper else 5):
        at = x
        for y in range(16):
            px[at % 16, y] = (18, 17, 20, 255)
            if open_to_copper and y % 5 in (1, 2, 3):
                px[at % 16, y] = (206, 120, 70, 255) if y % 5 == 2 else (150, 82, 46, 255)
            at += rng.choice((-1, 0, 0, 1))
    return img


def tapped_log(ready: bool) -> Image.Image:
    """Jungle bark with a herring-bone cut and the cup under it; full of white latex when ready."""
    bark = ramp((110, 84, 50), (92, 68, 40), (74, 54, 32), (58, 42, 26), (40, 28, 18), **KIT)
    rng = Random('jungle bark')
    img = Image.new('RGBA', (16, 16), (92, 68, 40, 255))
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.18:
                img.putpixel((x, y), (74, 54, 32, 255))
            elif r < 0.26:
                img.putpixel((x, y), (110, 84, 50, 255))
    # the cuts: pale sapwood chevrons bleeding latex
    for i in range(6):
        for dx in (0, 1):
            img.putpixel((2 + i + dx, 3 + i), (196, 176, 136, 255))
            img.putpixel((13 - i - dx, 3 + i), (196, 176, 136, 255))
        img.putpixel((2 + i, 4 + i), (246, 243, 232, 255))
        img.putpixel((13 - i, 4 + i), (246, 243, 232, 255))
    # the spout and cup
    img.putpixel((8, 9), (246, 243, 232, 255))
    img.putpixel((7, 9), (246, 243, 232, 255))
    for x in range(5, 11):
        for y in range(11, 15):
            img.putpixel((x, y), (120, 76, 40, 255))
    for x in range(6, 10):
        for y in range(12, 14):
            img.putpixel((x, y), (246, 243, 232, 255) if ready else (60, 38, 22, 255))
    return img


def crop_stage(stage: int) -> Image.Image:
    """The rubber dandelion: a rosette, then buds, then yellow bloom, then the pale seed head over a fat root."""
    pad = '....'
    rows = [
        ('', '', '', '', '', '', '', '', '', '', '', '', '..G..G', '...GG.G', '..G.GG', '...GG'),
        ('', '', '', '', '', '', '', '', '..H...G', '...G.G', '...GG.H', '..G.GG', '..H.GG.G', '...GGG', '..GGGG', '...GG'),
        ('', '', '', '..Y..', '..YY....Y', '...Y...YY', '..GG...Y', '...G..G', '...GG.G', '..G.GGH', '...GGG.G',
         '..H.GG', '..GGGG', '...GG', '...GG'),
        ('', '..ww....w', '.wwww..ww', '..ww...www', '...G...ww', '..GG..G', '...G..G', '...GGGG', '..G.GG',
         '...GGG', '..GGGGG', '...GG', '...ww', '..wOw', '...O'),
    ][stage]
    rows = tuple(pad + row if row else row for row in rows)
    return draw(ramp((96, 158, 70), (64, 118, 48), (40, 82, 34), (28, 60, 26), (18, 40, 18), **KIT), *rows)


PVC_PAL = {'a': (236, 232, 214, 255), 'b': (222, 217, 196, 255), 'c': (206, 200, 178, 255), 'd': (182, 175, 152, 255),
           'e': (150, 143, 122, 255), 'w': (246, 243, 230, 255), 's': (164, 158, 138, 255),
           'K': (14, 14, 16, 255), 'k': (30, 30, 34, 255)}


def pvc_pipe_sheet() -> Image.Image:
    return pipe_sheet(PVC_PAL, 'bwabcd', 'wabbbcdd' 'abbcccde', 'pvc_pipe', {'b': 'a', 'c': 's'},
                      ('wabbbbbc', 'abbwabcd', 'bbabbbcd', 'bwbbsbcd', 'bbbbbcdd', 'bsbbbccd', 'bccccdde', 'cddddeee'),
                      ('wabbbbbc', 'abddddcd', 'bdKKKKbd', 'bdKKKeac', 'bdKKeeac', 'bdKeeeac', 'bcaaaabd', 'cddccdde'))


# The hard-polythene pressure pipe: black with the blue stripe water pipe carries to this day.
HDPE_PAL = {'a': (64, 68, 76, 255), 'b': (52, 56, 64, 255), 'c': (42, 46, 54, 255), 'd': (34, 37, 44, 255),
            'e': (26, 28, 34, 255), 'w': (84, 90, 100, 255), 's': (74, 122, 186, 255),
            'K': (10, 10, 12, 255), 'k': (24, 24, 28, 255)}


def hdpe_pipe_sheet() -> Image.Image:
    # the second edge column is the continuous blue stripe along the barrel
    return pipe_sheet(HDPE_PAL, 'bwabcd', 'wabbbcdd' 'ssssssss', 'hdpe_pipe', {'b': 'a'},
                      ('wabbbbbc', 'abbwabcd', 'bbasbbcd', 'bwbbsbcd', 'bbbbsbdd', 'bsbbbccd', 'bccccdde', 'cddddeee'),
                      ('wabbbbbc', 'abddddcd', 'bdKKKKbd', 'bdKKKeac', 'bdKKeeac', 'bdKeeeac', 'bcaaaabd', 'cddccdde'))


def items() -> dict[str, Image.Image]:
    return {'kok_saghyz_seeds': seeds(), 'rubber_root': rubber_root(), 'crushed_rubber_root': crushed_root(),
            'rubber_coagulum': coagulum(), 'rubber_sheet': rubber_sheet_item(), 'vulcanised_rubber': cured(DARK),
            'reinforced_rubber': pneumatic_tread_block(), 'ebonite': ebonite(), 'carbon_black': carbon_black(),
            'rubberised_fabric': rubberised_fabric(), 'rubber_hose': hose(), 'gasket': gasket(), 'rubber_belt': belt(),
            'solid_tyre': solid_tyre(), 'green_tyre': green_tyre(), 'pneumatic_tyre': pneumatic_tyre(),
            'rubber_gloves': gloves(), 'rubber_boots': boots(), 'rubber_apron': apron(),
            'polyethylene': resin(PALE, 'e'), 'pvc_resin': resin(PALE, 'V'), 'ptfe_resin': resin(PALE, 'P'),
            'buna_rubber': buna(), 'film': film(), 'coil_former': coil_former(), 'ptfe_sheet': ptfe_sheet(),
            'insulated_cable': cable_item(),
            'sbr_rubber': sbr_crumb(), 'sbr_tread': sbr_tread_block(), 'buna_tread': buna_tread_block(),
            'sbr_green_tyre': sbr_green_tyre(), 'sbr_tyre': sbr_tyre(), 'buna_tyre': buna_tyre(),
            'hdpe': resin(PALE, 'f'),
            'adipic_acid': crystal_heap(PALE, 'v'), 'terephthalic_acid': resin(PALE, 'P'),
            'phenylenediamine': crystal_heap(RUBBER, 'v', sparkle='a'), 'ppta_resin': resin(GOLD, '2'),
            'nylon_chips': nylon_chips_item(), 'nylon_filament': filament(), 'nylon_yarn': hank(PALE),
            'nylon_cloth': cloth_bolt(PALE), 'aramid_yarn': hank(GOLD), 'aramid_cloth': cloth_bolt(GOLD),
            'nylon_rope': nylon_rope_item(), 'nylon_belt': nylon_belt_item(), 'nylon_fishing_rod': nylon_rod(),
            'nylon_green_tyre': nylon_green_tyre_item(), 'nylon_tyre': nylon_tyre_item()}


def pneumatic_tread_block() -> Image.Image:
    """Tread stock: a black block flecked with grey where the filler shows."""
    img = cured(DARK)
    rng = Random('tread stock')
    for _ in range(10):
        x, y = rng.randrange(2, 12), rng.randrange(2, 11)
        if img.getpixel((x, y))[3] > 0:
            img.putpixel((x, y), (70, 70, 78, 255))
    return img


def blocks() -> dict[str, Image.Image]:
    out = {'tapped_jungle_log': tapped_log(False), 'tapped_jungle_log_ready': tapped_log(True),
           'film_sheet': film_block(), 'insulated_cable': cable_block(), 'insulated_cable_crazed': worn_cable(False), 'insulated_cable_cracked': worn_cable(True), 'pvc_pipe': pvc_pipe_sheet(),
           'plastic_pail_side': plastic(PAIL_TONES, 'pail side'), 'plastic_pail_inner': plastic(
               ((104, 150, 184), (82, 124, 158), (64, 100, 130)), 'pail inner'), 'plastic_pail_top': pail_top(),
           'plastic_tank_side': plastic(PE_TONES, 'tank side'), 'plastic_tank_top': tank_top(PE_TONES),
           'plastic_tank_inner': plastic(((222, 226, 216), (198, 202, 192), (170, 174, 166)), 'tank inner'),
           'ptfe_lined_tank_side': steel_side(), 'ptfe_lined_tank_top': tank_top(((226, 230, 236), (204, 210, 218), (180, 186, 196))),
           'ptfe_lined_tank_inner': plastic(((250, 251, 252), (236, 238, 242), (218, 222, 228)), 'ptfe inner'),
           'hdpe_pipe': hdpe_pipe_sheet(),
           'plastic_drum_side': drum_side(), 'plastic_drum_top': tank_top(DRUM_TONES),
           'plastic_drum_inner': plastic(((110, 140, 186), (88, 116, 160), (68, 92, 130)), 'drum inner'),
           'hdpe_tank_side': hdpe_tank_side(), 'hdpe_tank_top': tank_top(HDPE_TONES),
           'hdpe_tank_inner': plastic(((104, 110, 120), (84, 90, 100), (66, 72, 82)), 'hdpe inner')}
    for stage in range(4):
        out[f'kok_saghyz_stage{stage}'] = crop_stage(stage)
    return out


def main() -> None:
    painted_items, painted_blocks = items(), blocks()
    for table, folder in ((painted_items, ITEM), (painted_blocks, BLOCK)):
        for name, img in table.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
    save(atlas(list(painted_items.items()) + list(painted_blocks.items()), scale=12), PREVIEW / 'atlas_polymer.png')
    print(f'{len(painted_items) + len(painted_blocks)} polymer textures painted')


if __name__ == '__main__':
    main()

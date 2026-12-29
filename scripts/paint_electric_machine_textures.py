#!/usr/bin/env python3
"""Paint the block textures of the electric module, one per face or part of the models in electric_models.py.

Run:  python scripts/paint_electric_machine_textures.py
Writes textures/block/part/*.png (material swatches, shared with the synthesis module), textures/block/<block>_<face>.png,
and the previews scripts/_texture_inspect/atlas_electric_machines*.png.

Faces are projected straight on (model_kit.boxes.projected): on a side face row r shows the height 16 - r, on a top face
column = x and row = z. The comments give the rows and columns each box of the model uses.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_electric_group_textures import (
    BLACK_IRON, BLISTER, BLUE_STEEL, BRIGHT, CARBON, CATHODE_COPPER, DARK_IRON, FLUID, GRAPHITE, GREEN_IRON, HEAT,
    MAHOGANY, METER, PITCH_BOX, PORCELAIN, SALT, SLATE, concrete, firebricks, lit, plate, rivets, strap,
)
from paint_lime_group_textures import (
    BUFF_JOINT, BUFF_JOINT_LO, BUFF_TONES, FIREBRICK, IRON as PLATE, LONG_BOND, boards, brickwork, disc, dots, mix,
    rect, runs, wood_rim,
)
from paint_lime_group_textures import BOARD
from paint_m2_textures import FURNACE, art, atlas, pal, stamp
from paint_metals_group_textures import BRASS, LEAD, SILVER, SOOT
from paint_parts import MATERIALS, bevel, parts, shade_columns, shade_rows, turned
from paint_power_group_textures import DARK_OAK, SALT_GLAZE, planks, polar, ware
from paint_textures import BLOCK, PREVIEW, ROOT, paint, save

RGBA = tuple[int, int, int, int]
Look = dict[str, Image.Image]
BLANK: RGBA = (0, 0, 0, 0)


def full(color: RGBA) -> Image.Image:
    return Image.new('RGBA', (16, 16), color)


def alpha(color: RGBA, a: int) -> RGBA:
    return (*color[:3], a)


# ---------------------------------------------------------------------------
# Switchgear
# ---------------------------------------------------------------------------

GREY = pal(w=(255, 255, 255), h=(248, 248, 248), l=(228, 228, 228), m=(184, 184, 184), d=(134, 134, 134))


def strand() -> Image.Image:
    """Twisted wire, drawn in grey: the block and item colour handlers tint it with the metal it is made of."""
    img = full(GREY['m'])
    for i in range(16):
        dots(img, GREY['wlh'[i % 3]], (i, 7))
        dots(img, GREY['mdm'[i % 3]], (i, 8))
    for i in range(16):
        if i not in (7, 8):
            dots(img, GREY['wlh'[i % 3]], (7, i))
            dots(img, GREY['mdm'[i % 3]], (8, i))
    return img


def insulator(rows: str) -> Image.Image:
    """Glazed porcelain turned on the wheel; each row takes one tone key, columns 5-10 round it."""
    img = full(PORCELAIN['b'])
    order = 'wabcde'
    for y, key in enumerate(rows):
        for x in range(16):
            step = {5: -1, 6: -1, 7: 0, 8: 0, 9: 1, 10: 2}.get(x, 0)
            if key in 'pqr':
                dots(img, PORCELAIN['pqr'[max(0, min(2, 'pqr'.index(key) + (step > 0) - (step < 0)))]], (x, y))
            else:
                dots(img, PORCELAIN[order[max(0, min(5, order.index(key) + step))]], (x, y))
    return img


def insulator_top() -> Image.Image:
    img = full(PORCELAIN['a'])
    disc(img, 8, 8, 4.6, lambda dx, dy, d: PORCELAIN['w' if lit(dx, dy) > 0.4 else 'a' if lit(dx, dy) > -0.3 else 'c'])
    disc(img, 8, 8, 2.4, lambda dx, dy, d: PORCELAIN['c' if d > 1.5 else 'b'])
    return img


def busbar_faces() -> Look:
    side = full(GREY['l'])
    rect(side, 0, 7, 15, 7, GREY['h'])
    rect(side, 0, 8, 15, 8, GREY['m'])
    dots(side, GREY['w'], (2, 7), (3, 7), (12, 7))
    for x, key in zip(range(6, 10), 'hllm'):  # the riser
        rect(side, x, 0, x, 6, GREY[key])
    top = full(GREY['l'])
    for x, key in zip(range(5, 11), 'hlllld'):
        rect(top, x, 0, x, 15, GREY[key])
    for y, key in zip(range(5, 11), 'hlllld'):
        rect(top, 0, y, 4, y, GREY[key])
        rect(top, 11, y, 15, y, GREY[key])
    rect(top, 6, 6, 9, 9, GREY['l'])
    dots(top, GREY['w'], (6, 6), (7, 1), (7, 2), (1, 6), (2, 6), (13, 7), (8, 13))
    for x, y in ((7, 3), (3, 7), (12, 8), (8, 12)):
        dots(top, GREY['m'], (x, y))
    return {'bar': side, 'bar_top': top, 'insulator': insulator('bbbbbbbwacdebdwc'.replace(' ', '')), 'insulator_top': insulator_top()}


def knife_switch_faces() -> Look:
    from paint_electric_group_textures import paint_slate
    top = paint_slate()
    rect(top, 1, 14, 14, 14, SLATE['d'])
    rect(top, 1, 15, 14, 15, SLATE['d'])
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        dots(top, BRASS['h'], (x, y))
        dots(top, BRASS['d'], (x + 1, y + 1), (x + 1, y))
    side = full(SLATE['c'])
    rng = Random('slate edge')
    for y, base, accents in ((12, 'a', 'ab'), (13, 'b', 'bc'), (14, 'c', 'cb'), (15, 'e', 'ed')):
        for x, ch in enumerate(runs(rng, base, accents, 0.5, 4)):
            dots(side, SLATE[ch], (x, y))
    return {'top': top, 'side': side}


def tube(frame: RGBA, body: RGBA, glare: RGBA, rows: tuple[int, int], cols: tuple[int, int]) -> Image.Image:
    """Lying glass tube: bright upper wall, clear middle, dark lower wall."""
    img = full(BLANK)
    y0, y1 = rows
    rect(img, cols[0], y0, cols[1], y1, body)
    rect(img, cols[0], y0, cols[1], y0, glare)
    rect(img, cols[0], y1, cols[1], y1, frame)
    return img


def fuse_box_faces() -> Look:
    p = PORCELAIN
    side = full(p['b'])
    for y, key in zip(range(11, 16), 'wabcd'):
        rect(side, 0, y, 15, y, p[key])
    rect(side, 1, 12, 1, 15, p['a'])
    rect(side, 14, 12, 14, 15, p['d'])
    for x in range(4, 12, 2):
        dots(side, p['c'], (x, 13))
    top = full(p['a'])
    rect(top, 1, 2, 14, 2, p['w'])
    rect(top, 1, 2, 1, 13, p['w'])
    rect(top, 14, 3, 14, 13, p['c'])
    rect(top, 2, 13, 14, 13, p['c'])
    rect(top, 4, 5, 11, 10, p['c'])
    rect(top, 4, 5, 11, 5, p['d'])
    dots(top, DARK_IRON['2'], (7, 3), (7, 12))
    glass = tube((120, 150, 164, 150), (206, 230, 236, 60), (255, 255, 255, 190), (6, 9), (4, 11))
    dots(glass, (255, 255, 255, 220), (6, 7), (7, 7), (5, 7))
    blown = tube((70, 64, 66, 200), (92, 84, 84, 130), (190, 190, 192, 190), (6, 9), (4, 11))
    for x, y, a in ((7, 7, 225), (8, 7, 235), (7, 8, 235), (8, 8, 225), (9, 8, 190), (6, 7, 180)):
        dots(blown, (34, 28, 28, a), (x, y))
    return {'side': side, 'top': top, 'glass': glass, 'glass_blown': blown}


# Dial, 8x8, columns and rows 4-11: scale ticks (t), red end of the scale (r), needle (n), its brass boss (b), letter (x).
DIAL_ART = (
    "..tfftf.",
    "ftffffft",
    "fxfffffr",
    "xfxffnfr",
    "xxxfnfff",
    "xfxfnfff",
    "xfxnffff",
    "xfxbbfff",
)
VOLT_ART = (
    "..tfftf.",
    "ftffnfft",
    "tfffnffr",
    "xfxffnfr",
    "xfxffnff",
    "xfxffnff",
    "xfxffnff",
    "fxfffbbf",
)


def meter_case(seed: str) -> Image.Image:
    """Polished board with a little grain; no seams, the bezel and the corner screws carry the detail."""
    rng = Random(seed)
    o = DARK_OAK
    return paint(o, tuple(runs(rng, 'c', 'bbd', 0.35, 5) for _ in range(16)))


def meter_faces(face: tuple[str, ...], ink: RGBA, thin: bool) -> Look:
    o = DARK_OAK
    side = meter_case('meter side')
    rect(side, 0, 2, 15, 2, o['a'])
    rect(side, 0, 13, 15, 13, o['e'])
    rect(side, 0, 14, 15, 14, o['a'])
    rect(side, 0, 15, 15, 15, o['e'])
    dots(side, BRASS['l'], (4, 4), (11, 4), (4, 11), (11, 11))
    dial = side.copy()
    rect(dial, 4, 4, 11, 11, METER['f'])
    key = {'f': METER['f'], 't': METER['t'], 'r': (206, 40, 30, 255), 'n': METER['n'], 'b': BRASS['m'], 'x': ink}
    stamp(dial, key, face, 4, 4)
    dots(dial, METER['s'], (4, 4), (5, 4), (11, 4), (4, 11), (11, 11), (10, 11), (4, 5), (11, 10))
    back = side.copy()
    rect(back, 4, 5, 11, 10, o['e'])
    rect(back, 4, 5, 11, 5, o['f'])
    if thin:  # a coil of fine wire; the ammeter has one thick strap instead
        for i in range(5, 11):
            rect(back, i, 6, i, 9, BRIGHT['l' if i % 2 else 'd'])
        rect(back, 5, 6, 10, 6, BRIGHT['h'])
    else:
        rect(back, 4, 7, 11, 7, BRIGHT['h'])
        rect(back, 4, 8, 11, 8, BRIGHT['m'])
        dots(back, BRASS['h'], (5, 7), (10, 7))
    top = meter_case('meter top')
    rect(top, 2, 5, 13, 5, o['a'])
    rect(top, 2, 5, 2, 12, o['a'])
    rect(top, 13, 6, 13, 12, o['e'])
    rect(top, 3, 12, 13, 12, o['e'])
    glass = full((214, 234, 240, 26))
    dots(glass, (255, 255, 255, 120), (9, 4), (10, 5), (11, 6), (10, 4), (11, 5))
    return {'dial': dial, 'side': side, 'back': back, 'top': top, 'glass': glass}


def telegraph_faces() -> Look:
    p = MAHOGANY
    top = boards(p, 'telegraph', seams=())
    rect(top, 1, 1, 14, 1, p['w'])
    rect(top, 1, 1, 1, 14, p['a'])
    rect(top, 14, 2, 14, 14, p['d'])
    rect(top, 1, 14, 14, 14, p['d'])
    rect(top, 3, 2, 12, 2, p['c'])
    # Brass strips let into the board join the posts, the key and the coils.
    for x in (2, 13):
        rect(top, x, 5, x, 9, BRASS['m'])
        dots(top, BRASS['h'], (x, 5))
    side = full(p['b'])
    for y, key in ((13, 'w'), (14, 'b'), (15, 'd')):
        rect(side, 0, y, 15, y, p[key])
    dots(side, p['a'], (4, 14), (5, 14), (10, 14))
    dots(side, p['c'], (7, 14), (8, 14), (13, 14))
    silk = pal(g=(120, 200, 130), G=(58, 146, 84), q=(34, 100, 62), Q=(20, 64, 44))
    coil = full(silk['q'])
    for y in range(16):
        for x0 in (3, 9):
            for x, light, dark in zip(range(x0, x0 + 4), 'gGGq', 'GqqQ'):
                dots(coil, silk[light if y % 2 == 0 else dark], (x, y))
    return {'top': top, 'side': side, 'coil': coil}


# ---------------------------------------------------------------------------
# Lamps
# ---------------------------------------------------------------------------

GLASS = pal(w=(255, 255, 255), a=(226, 240, 242), b=(196, 218, 224), c=(150, 180, 192), d=(104, 134, 148))
WARM = pal(w=(255, 255, 244), a=(255, 246, 204), b=(255, 232, 160), c=(250, 208, 118), d=(226, 172, 84))


def bulb_side(p: dict[str, RGBA], body: int, edge: int, glare: int) -> Image.Image:
    """Neck row 10, shoulder rows 9 and 3, belly rows 4-8 (columns 4-11), tip row 2."""
    img = full(BLANK)
    rect(img, 4, 2, 11, 10, alpha(p['a'], body))
    rect(img, 4, 4, 4, 8, alpha(p['b'], edge))
    rect(img, 11, 4, 11, 8, alpha(p['d'], edge))
    rect(img, 4, 8, 11, 8, alpha(p['c'], edge))
    rect(img, 4, 4, 11, 4, alpha(p['w'], edge))
    rect(img, 5, 9, 10, 9, alpha(p['c'], edge))
    rect(img, 5, 3, 10, 3, alpha(p['w'], edge))
    rect(img, 6, 10, 9, 10, alpha(p['d'], edge))
    rect(img, 7, 2, 8, 2, alpha(p['w'], glare))
    dots(img, alpha(p['w'], glare), (5, 5), (5, 6), (6, 5))
    dots(img, alpha(p['w'], glare // 2), (5, 7), (10, 7))
    return img


def bulb_top(p: dict[str, RGBA], body: int, edge: int) -> Image.Image:
    img = full(BLANK)
    rect(img, 4, 4, 11, 11, alpha(p['a'], body))
    rect(img, 4, 4, 11, 4, alpha(p['w'], edge))
    rect(img, 4, 4, 4, 11, alpha(p['w'], edge))
    rect(img, 4, 11, 11, 11, alpha(p['c'], edge))
    rect(img, 11, 5, 11, 11, alpha(p['c'], edge))
    dots(img, alpha(p['w'], min(255, edge + 40)), (7, 7), (6, 6), (7, 6))
    return img


# Columns 4-11, rows 3-10: two lead-in wires and a looped carbon hairpin.
HAIRPIN = art(
    "................",
    "................",
    "................",
    "......ffff......",
    ".....f....f.....",
    ".....f....f.....",
    ".....f....f.....",
    ".....f....f.....",
    "......l..l......",
    "......l..l......",
    ".......ll.......",
    "................",
    "................",
    "................",
    "................",
    "................",
)


def incandescent_faces() -> Look:
    p, b = PORCELAIN, BRASS
    holder = full(p['b'])
    for y, keys in ((13, 'wwaabbcc'), (14, 'aabbccdd'), (15, 'bbccddde')):
        for x, key in enumerate(keys):
            dots(holder, p[key], (4 + x, y))
    holder_top = full(p['a'])
    disc(holder_top, 8, 8, 5.7, lambda dx, dy, d: p['w' if lit(dx, dy) > 0.3 else 'a' if lit(dx, dy) > -0.5 else 'c'])
    rect(holder_top, 5, 11, 10, 11, p['c'])
    rect(holder_top, 11, 5, 11, 10, p['c'])
    dots(holder_top, b['d'], (4, 7), (11, 8))
    socket = full(b['m'])
    for y, keys in ((11, 'hhlm'), (12, 'lmdd')):  # screw thread
        for x, key in enumerate(keys):
            dots(socket, b[key], (6 + x, y))
    rect(socket, 6, 6, 9, 9, b['m'])
    rect(socket, 6, 6, 9, 6, b['h'])
    rect(socket, 6, 6, 6, 9, b['l'])
    lead = (150, 154, 164, 255)
    return {
        'holder': holder, 'holder_top': holder_top, 'socket': socket,
        'filament': paint({'f': (34, 28, 30, 255), 'l': lead}, HAIRPIN),
        'filament_dim': paint({'f': (250, 122, 34, 255), 'l': lead}, HAIRPIN),
        'filament_on': paint({'f': (255, 252, 220, 255), 'l': (255, 206, 120, 255)}, HAIRPIN),
        'glass': bulb_side(GLASS, 46, 120, 210), 'glass_top': bulb_top(GLASS, 60, 130),
        'glass_on': bulb_side(WARM, 120, 175, 240), 'glass_on_top': bulb_top(WARM, 130, 185),
    }


def arc_lamp_faces() -> Look:
    b = BLACK_IRON
    iron = full(b['3'])
    for y, keys in ((1, '1'), (2, '1'), (13, '1'), (14, '2'), (15, '5')):
        rect(iron, 0, y, 15, y, b[keys])
    rect(iron, 0, 3, 15, 12, b['3'])
    for x in (3, 7, 12):
        dots(iron, b['0'], (x, 13), (x, 2))
    dots(iron, b['4'], (4, 13), (8, 13), (4, 2), (8, 2))
    iron_top = plate(b, 'arc lamp top', edge=False)
    rect(iron_top, 3, 3, 12, 3, b['1'])
    rect(iron_top, 3, 3, 3, 12, b['1'])
    rect(iron_top, 12, 4, 12, 12, b['5'])
    rect(iron_top, 4, 12, 12, 12, b['5'])
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        dots(iron_top, b['0'], (x, y))

    def globe(p: dict[str, RGBA], body: int, edge: int, glare: int) -> Image.Image:
        img = full(BLANK)
        rect(img, 4, 3, 11, 12, alpha(p['a'], body))
        rect(img, 4, 3, 11, 3, alpha(p['c'], edge))
        rect(img, 4, 12, 11, 12, alpha(p['d'], edge))
        rect(img, 4, 3, 4, 12, alpha(p['b'], edge))
        rect(img, 11, 3, 11, 12, alpha(p['d'], edge))
        for y in range(4, 9):
            dots(img, alpha(p['w'], glare), (5, y))
        dots(img, alpha(p['w'], glare // 2), (6, 4), (6, 5), (10, 10), (10, 11))
        return img

    flare = full(BLANK)
    disc(flare, 8, 8, 4, lambda dx, dy, d: alpha((255, 250, 214, 255), 220 if d < 1.6 else 120 if d < 2.8 else 46))
    for i in range(4, 12):
        dots(flare, alpha((255, 255, 240, 255), 190), (i, i), (15 - i, i))
    return {'iron': iron, 'iron_top': iron_top, 'glass': globe(GLASS, 38, 110, 180), 'glass_on': globe(WARM, 105, 165, 235),
            'flare': flare}


# ---------------------------------------------------------------------------
# Batteries
# ---------------------------------------------------------------------------

def voltaic_faces() -> Look:
    wood = planks(DARK_OAK, 4, 'voltaic_pile')
    rect(wood, 3, 2, 12, 2, DARK_OAK['a'])
    looks = {
        'C': [BRIGHT[key] for key in 'whllmmdx'],
        'Z': [(214, 218, 222, 255), (188, 194, 200, 255), (160, 166, 174, 255), (152, 158, 166, 255), (138, 144, 153, 255),
              (122, 128, 138, 255), (100, 106, 116, 255), (84, 90, 100, 255)],
        'W': [(250, 247, 234, 255), (244, 240, 226, 255), (232, 228, 212, 255), (226, 221, 204, 255), (214, 210, 194, 255),
              (198, 194, 180, 255), (176, 173, 162, 255), (158, 156, 148, 255)],
    }
    discs = full(DARK_OAK['d'])
    for y, layer in zip(range(3, 14), 'CZWCZWCZWCZ'):
        for x, color in enumerate(looks[layer]):
            dots(discs, color, (4 + x, y))
    top = full(DARK_OAK['c'])
    disc(top, 8, 8, 4.4, lambda dx, dy, d: BRIGHT['h' if lit(dx, dy) > 0.4 else 'l' if lit(dx, dy) > -0.4 else 'm'])
    return {'wood': wood, 'discs': discs, 'disc_top': top}


def daniell_faces() -> Look:
    g = SALT_GLAZE
    jar = ware(g, 'daniell jar', speck=0.05, glint=0.02, mottle=0.3)
    rect(jar, 0, 5, 15, 5, g['w'])
    rect(jar, 0, 6, 15, 6, g['a'])
    rect(jar, 0, 7, 15, 7, g['e'])
    rect(jar, 0, 12, 15, 12, g['s'])
    rect(jar, 0, 13, 15, 13, (82, 48, 30, 255))
    shade_columns(jar, '2221112223344455')
    inside = ware({**g, 'a': g['c'], 'b': g['d'], 'c': g['e'], 'w': g['b']}, 'daniell inside', speck=0.05, glint=0.02)
    rim = full(g['b'])
    rect(rim, 2, 2, 13, 2, g['w'])
    rect(rim, 2, 2, 2, 13, g['w'])
    rect(rim, 13, 3, 13, 13, g['d'])
    rect(rim, 3, 13, 13, 13, g['d'])
    liquor = full(FLUID['U'])
    rng = Random('daniell liquor')
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'U', 'Uvv', 0.45, 3)):
            dots(liquor, FLUID[ch], (x, y))
    rect(liquor, 4, 4, 11, 4, FLUID['V'])
    rect(liquor, 4, 4, 4, 11, FLUID['v'])
    dots(liquor, FLUID['u'], (5, 5), (6, 5), (10, 10), (11, 10), (5, 10), (10, 5))
    clay = pal(a=(226, 156, 116), b=(196, 124, 86), c=(166, 98, 66), d=(130, 74, 50), e=(84, 46, 34))
    cup = full(clay['b'])
    for x, key in zip(range(6, 10), 'abcd'):
        rect(cup, x, 0, x, 15, clay[key])
    rect(cup, 6, 4, 9, 4, clay['a'])
    dots(cup, clay['c'], (7, 7), (6, 10), (8, 6))
    cup_top = full(clay['b'])
    rect(cup_top, 6, 6, 9, 6, clay['a'])
    rect(cup_top, 6, 6, 6, 9, clay['a'])
    rect(cup_top, 9, 7, 9, 9, clay['c'])
    rect(cup_top, 7, 9, 9, 9, clay['c'])
    rect(cup_top, 7, 7, 8, 8, FLUID['V'])
    return {'jar': jar, 'jar_inside': inside, 'jar_rim': rim, 'liquor': liquor, 'cup': cup, 'cup_top': cup_top}


def lead_acid_faces() -> Look:
    p = PITCH_BOX
    tray = boards({**p, 'a': p['a'], 'b': p['b'], 'c': p['c'], 'e': p['f']}, 'battery tray', seams=(3, 7, 15))
    rect(tray, 0, 11, 15, 11, (120, 112, 108, 255))
    rect(tray, 0, 15, 15, 15, p['f'])
    for x in (1, 14):
        dots(tray, DARK_IRON['0'], (x, 13))
        rect(tray, x, 12, x, 12, DARK_IRON['2'])
        rect(tray, x, 14, x, 14, DARK_IRON['4'])

    def grid(light: RGBA, face: RGBA, dark: RGBA) -> Image.Image:
        img = full(face)
        for x in range(16):
            for y in range(16):
                if x % 3 == 0:
                    dots(img, light, (x, y))
                elif y % 3 == 2:
                    dots(img, dark, (x, y))
        rect(img, 0, 5, 15, 5, light)
        return img

    lid = full(p['c'])
    rect(lid, 0, 2, 15, 2, p['a'])
    top = full(p['c'])
    rect(top, 1, 1, 14, 1, p['a'])
    rect(top, 1, 1, 1, 14, p['a'])
    rect(top, 14, 2, 14, 14, p['e'])
    rect(top, 2, 14, 14, 14, p['e'])
    for x, y in ((7, 3), (8, 3), (3, 8), (4, 8), (12, 8), (5, 13), (6, 13)):
        dots(top, p['b'], (x, y))
    rect(top, 7, 2, 7, 6, p['e'])
    # Glass box seen through its front: columns 1-14, rows 3-14; an acid line at row 5.
    glass = full((206, 226, 230, 30))
    rect(glass, 1, 3, 14, 3, (240, 250, 252, 150))
    rect(glass, 1, 3, 1, 14, (240, 250, 252, 150))
    rect(glass, 14, 3, 14, 14, (110, 140, 150, 170))
    rect(glass, 2, 5, 13, 5, (190, 214, 216, 110))
    for y in range(6, 11):
        dots(glass, (255, 255, 255, 120), (3, y))
    dots(glass, (255, 255, 255, 90), (4, 6), (4, 7), (11, 9), (11, 10), (12, 8))
    return {'tray': tray, 'lid': lid, 'lid_top': top, 'glass': glass,
            'plate_negative': grid(LEAD['h'], LEAD['l'], LEAD['m']),
            'plate_positive': grid((150, 104, 78, 255), (108, 66, 48, 255), (72, 42, 34, 255))}


# ---------------------------------------------------------------------------
# Rotating machines
# ---------------------------------------------------------------------------

def windings(vertical: bool = False, period: int = 2) -> Image.Image:
    """Copper turns side by side: a lit and a shaded pixel per turn."""
    img = full(BRIGHT['l'])
    for y in range(16):
        rect(img, 0, y, 15, y, BRIGHT['hm'[y % 2]] if period == 2 else BRIGHT['hlm'[y % 3]])
    for x, y in ((3, 0), (4, 0), (9, 4), (10, 4), (6, 8), (12, 10), (2, 12), (13, 6)):
        dots(img, BRIGHT['w'], (x, y))
        dots(img, BRIGHT['d'], ((x + 5) % 16, y + 1))
    return turned(img) if vertical else img


def dynamo_faces() -> Look:
    g = GREEN_IRON
    # Limbs: columns 1-3 and 12-14, rows 3-13; yoke rows 0-2; bed rows 14-15; pedestals columns 5-10, rows 10-13.
    frame = plate(g, 'dynamo frame', edge=False)
    rect(frame, 0, 0, 15, 0, g['1'])
    rect(frame, 0, 2, 15, 2, g['5'])
    for x0 in (1, 12):
        rect(frame, x0, 3, x0, 13, g['1'])
        rect(frame, x0 + 2, 3, x0 + 2, 13, g['5'])
    for y, t in ((10, '1'), (13, '4')):
        rect(frame, 5, y, 10, y, g[t])
    rect(frame, 5, 10, 5, 13, g['1'])
    rect(frame, 10, 11, 10, 13, g['5'])
    rect(frame, 0, 14, 15, 14, g['1'])
    rect(frame, 0, 15, 15, 15, g['5'])
    rivets(frame, g, (2, 1), (8, 1), (13, 1))
    dots(frame, BRASS['l'], (6, 1), (7, 1), (9, 1))
    bed = plate(g, 'dynamo bed', edge=False)
    rect(bed, 1, 0, 1, 15, g['1'])
    rect(bed, 14, 0, 14, 15, g['5'])
    rivets(bed, g, (2, 1), (12, 1), (2, 13), (12, 13))
    yoke = plate(g, 'dynamo yoke', edge=False)
    rect(yoke, 1, 4, 14, 4, g['1'])
    rect(yoke, 1, 4, 1, 10, g['1'])
    rect(yoke, 14, 5, 14, 10, g['5'])
    rect(yoke, 1, 10, 14, 10, g['5'])
    rivets(yoke, g, (2, 5), (12, 5), (2, 8), (12, 8))
    rect(yoke, 5, 6, 10, 9, g['2'])
    rect(yoke, 5, 6, 10, 6, g['0'])
    coil = windings()
    rect(coil, 0, 4, 15, 4, (52, 40, 32, 255))
    rect(coil, 0, 5, 15, 5, (150, 120, 84, 255))
    rect(coil, 0, 11, 15, 11, (92, 70, 48, 255))
    drum = windings()
    for x in (3, 4, 11):
        rect(drum, x, 0, x, 15, PLATE['3'] if x != 4 else PLATE['5'])
    shade_rows(drum, '2222211223345555', dark=(40, 16, 10, 255))
    drum_top = windings(vertical=True)
    rect(drum_top, 0, 3, 15, 3, PLATE['2'])
    rect(drum_top, 0, 11, 15, 11, PLATE['4'])

    def end(dx: float, dy: float, d: float) -> RGBA:
        turn = (math.degrees(math.atan2(dy, dx)) + 360) % 30
        s = lit(dx, dy)
        if d > 3.2:
            return BRIGHT[('h' if turn < 15 else 'm') if s > -0.2 else ('l' if turn < 15 else 'd')]
        return PLATE['2' if s > 0.3 else '3' if s > -0.4 else '5']

    drum_end = full(BRIGHT['m'])
    disc(drum_end, 8, 8, 6.5, end)
    bars = full(BRASS['l'])
    for y in range(16):
        rect(bars, 0, y, 15, y, BRASS['ld'[y % 2]])
    rect(bars, 0, 6, 15, 6, BRASS['h'])
    bars_end = full(BRASS['m'])
    disc(bars_end, 8, 8, 3, lambda dx, dy, d: BRASS['h' if lit(dx, dy) > 0.5 else 'l' if lit(dx, dy) > -0.3 else 'd'])
    bearing = full(g['3'])
    bevel(bearing, 6, 6, 9, 9, {**g, '3': g['2']})
    dots(bearing, BRASS['h'], (7, 6), (6, 7))
    dots(bearing, BRASS['m'], (8, 9), (9, 8))
    return {'frame': frame, 'bed': bed, 'yoke_top': yoke, 'field_coil': coil, 'armature': drum, 'armature_top': drum_top,
            'armature_end': drum_end, 'commutator': bars, 'commutator_top': turned(bars), 'commutator_end': bars_end, 'bearing': bearing}


def motor_faces() -> Look:
    b = BLACK_IRON
    # Ribbed barrel: columns are the length (z 3-12), rows 2-13 its height.
    body = full(b['3'])
    for y in range(16):
        rect(body, 0, y, 15, y, b[('1', '4')[y % 2]] if 3 < y < 13 else b['3'])
    rect(body, 0, 2, 15, 2, b['0'])
    rect(body, 0, 13, 15, 15, b['4'])
    rect(body, 0, 13, 15, 13, b['2'])
    rect(body, 3, 0, 3, 15, b['2'])
    rect(body, 12, 0, 12, 15, b['5'])
    rect(body, 6, 6, 9, 8, BRASS['m'])
    rect(body, 6, 6, 9, 6, BRASS['h'])
    dots(body, BRASS['d'], (7, 7), (8, 7), (9, 8))
    top = full(b['3'])
    for x in range(2, 14):
        rect(top, x, 0, x, 15, b[('1', '4')[x % 2]])
    rect(top, 0, 3, 15, 3, b['1'])
    rect(top, 0, 12, 15, 12, b['5'])

    def bell(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d > 5.6:
            return b['0' if s > 0.75 else '1' if s > 0.2 else '3' if s > -0.5 else '5']
        if d > 3.0:
            turn = (math.degrees(math.atan2(dy, dx)) + 382.5) % 60
            if 14 < turn < 46:  # six windows onto the windings
                return BRIGHT['h' if s > 0.6 else 'l' if s > -0.1 else 'm' if s > -0.7 else 'd']
            return b['1' if s > 0.3 else '2' if s > -0.3 else '4']
        return b['2' if s > 0 else '4']

    end = full(b['4'])
    disc(end, 8, 8, 8.6, bell)
    for x, y in ((2, 4), (13, 4), (2, 11), (13, 11), (4, 2), (11, 2), (4, 13), (11, 13)):
        dots(end, b['0'], (x, y))
    rim = full(b['3'])
    shade_rows(rim, '2222112223344455')
    hub = full(PLATE['3'])
    disc(hub, 8, 8, 3, lambda dx, dy, d: PLATE['0' if lit(dx, dy) > 0.5 else '2' if lit(dx, dy) > -0.3 else '4'])
    box = full(b['3'])
    rect(box, 5, 0, 10, 0, b['1'])
    rect(box, 5, 1, 10, 1, b['3'])
    box_top = full(b['3'])
    bevel(box_top, 5, 5, 10, 10, b)
    for x, y in ((6, 6), (9, 6), (6, 9), (9, 9)):
        dots(box_top, b['0'], (x, y))
    return {'body': body, 'body_top': top, 'end': end, 'rim': rim, 'hub': hub, 'box': box, 'box_top': box_top}


def turbine_faces() -> Look:
    b = BLUE_STEEL
    volute = plate(b, 'turbine', edge=False)
    px = volute.load()
    pitch = 3.4
    for y in range(16):
        for x in range(16):
            dx, dy, r, angle = polar(x, y)
            if r < 1.6:
                continue
            arm = (r - 0.6 - pitch * ((angle + math.pi * 0.5) % (2 * math.pi)) / (2 * math.pi)) % pitch
            s = lit(dx, dy)
            if arm < 0.95:
                px[x, y] = b['6']
            elif arm > pitch - 1.0:
                px[x, y] = b['1' if s > 0.3 else '2' if s > -0.4 else '4']
            elif arm < 1.9 and r < 8:
                px[x, y] = b['3' if s > 0.2 else '4' if s > -0.4 else '5']
    for x, n in enumerate((3, 2, 2, 3, 4, 3, 2, 1, 1, 2, 3, 2, 2, 3, 4, 3)):
        for i in range(n):
            px[x, 14 - i] = mix(px[x, 14 - i], (18, 44, 74, 255), 0.5 - 0.1 * i)
    rivets(volute, b, (2, 4), (13, 4), (2, 11), (12, 11))
    side = plate(b, 'turbine side', edge=False)
    # Lapped plate with one seam round the casing (columns are z 3-12).
    rect(side, 7, 2, 7, 14, b['1'])
    rect(side, 8, 2, 8, 14, b['5'])
    for y in (3, 6, 9, 12):
        rivets(side, b, (5, y), (10, y))
    rect(side, 0, 2, 15, 2, b['1'])
    rect(side, 0, 13, 15, 13, b['4'])
    rect(side, 0, 14, 15, 15, b['5'])
    dots(side, FLUID['U'], (4, 12), (11, 11), (11, 12), (4, 13))
    dots(side, FLUID['u'], (4, 11))
    top = turned(side)
    flange = full(b['3'])
    shade_rows(flange, '1222122223344455')
    rect(flange, 0, 0, 15, 0, b['1'])
    inlet = full(b['3'])
    bevel(inlet, 3, 3, 12, 12, b)
    for x, y in ((4, 4), (8, 3), (11, 4), (3, 8), (12, 7), (4, 11), (7, 12), (11, 11)):
        dots(inlet, b['0'], (x, y))
    disc(inlet, 8, 8, 3.6, lambda dx, dy, d: b['7'] if d > 2.9 else FLUID['V' if d > 2.0 else 'v' if (dx + dy) > -0.5 else 'U'])
    dots(inlet, FLUID['u'], (7, 7))
    hub = full(b['4'])

    def ring(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d > 2.4:
            return b['1' if s > 0.3 else '3' if s > -0.4 else '5']
        return b['6']

    disc(hub, 8, 8, 4.3, ring)
    for x, y in ((6, 5), (10, 6), (9, 10), (5, 9)):
        dots(hub, b['0'], (x, y))
    return {'side': side, 'top': top, 'volute': volute, 'flange': flange, 'inlet': inlet, 'hub': hub}


# ---------------------------------------------------------------------------
# Cells
# ---------------------------------------------------------------------------

def tub(seed: str, top: int, hoops: tuple[int, ...] = (), palette: dict[str, RGBA] = BOARD) -> Image.Image:
    """Side of a wooden tub: upright staves from row `top` down, iron hoops."""
    img = boards(palette, seed, vertical=True, seams=(3, 7, 11, 15))
    rect(img, 0, top, 15, top, palette['a'])
    px = img.load()
    for x in range(16):
        px[x, 15] = mix(px[x, 15], (30, 20, 14, 255), 0.45)
    for y in hoops:
        rect(img, 0, y, 15, y, DARK_IRON['1'])
        rect(img, 0, y + 1, 15, y + 1, DARK_IRON['4'])
        for x in (1, 9):
            dots(img, DARK_IRON['0'], (x, y))
            dots(img, DARK_IRON['6'], (x + 1, y + 1))
    return img


def tap(img: Image.Image, x: int, y: int) -> None:
    """Little lead cock in the front of a tub."""
    stamp(img, {**LEAD, 'w': (190, 201, 218, 255), 'x': (30, 32, 42, 255)}, ('.wh.', 'hlmx', '.lm.', '.mx.'), x, y)


def label(img: Image.Image, x: int, y: int, marks: tuple[str, ...], ink: RGBA) -> None:
    """Enamel plate with a sign, 6x5."""
    rect(img, x, y, x + 5, y + 4, (238, 236, 224, 255))
    rect(img, x, y + 4, x + 5, y + 4, (176, 172, 158, 255))
    rect(img, x + 5, y, x + 5, y + 4, (198, 194, 180, 255))
    stamp(img, {'x': ink}, marks, x + 1, y + 1)


def sheet_lead(seed: str, dark: bool = False) -> Image.Image:
    rng = Random(seed)
    p = {'h': LEAD['l'], 'l': LEAD['m'], 'm': (74, 84, 104, 255), 'd': LEAD['d']} if dark else LEAD
    img = full(p['l'])
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'l', 'lmmh', 0.4, 4)):
            dots(img, p[ch], (x, y))
    return img


def liquor(shades: tuple[RGBA, RGBA, RGBA, RGBA], seed: str) -> Image.Image:
    """glint, light, face, deep"""
    rng = Random(seed)
    img = full(shades[2])
    for y in range(16):
        for x, ch in enumerate(runs(rng, '2', '1233', 0.45, 4)):
            dots(img, shades[int(ch)], (x, y))
    for x, y in ((3, 4), (4, 4), (10, 9), (11, 9), (5, 12), (12, 3)):
        dots(img, shades[0], (x, y))
    return img


def electrode(p: dict[str, RGBA], seed: str, marks: tuple[tuple[str, int, int], ...] = ()) -> Image.Image:
    """Hanging plate: lit upper edge, lugs, a wet dark line; p uses h l m d."""
    rng = Random(seed)
    img = full(p['l'])
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'l', 'lmmh', 0.4, 3)):
            dots(img, p[ch], (x, y))
    for y in range(0, 4):
        rect(img, 0, y, 15, y, p['h' if y < 3 else 'l'])
    rect(img, 0, 8, 15, 8, p['d'])
    for key, x, y in marks:
        dots(img, p[key], (x, y))
    return img


def edge_of(p: dict[str, RGBA]) -> Image.Image:
    img = full(p['m'])
    rect(img, 0, 0, 15, 3, p['h'])
    rect(img, 0, 4, 15, 7, p['l'])
    return img


def rim_wood() -> Image.Image:
    img = full(BOARD['b'])
    wood_rim(img)
    rect(img, 2, 2, 13, 13, BOARD['b'])
    return img


def copper_refining_faces() -> Look:
    side = tub('refining tub', 5, (7, 13))
    front = side.copy()
    label(front, 5, 9, ('.xx.', 'x...', '.xx.'), (170, 84, 48, 255))
    tap(front, 12, 11)
    blue = (FLUID['u'], FLUID['U'], (44, 104, 164, 255), FLUID['v'])
    return {
        'side': side, 'front': front, 'rim': rim_wood(), 'lining': sheet_lead('refining lining', dark=True),
        'liquor': liquor(blue, 'refining liquor'),
        'anode': electrode(BLISTER, 'blister', (('h', 4, 5), ('h', 9, 4), ('h', 11, 6), ('d', 5, 6), ('d', 10, 5), ('d', 7, 4))),
        'anode_edge': edge_of(BLISTER),
        'cathode': electrode(CATHODE_COPPER, 'cathode', (('h', 5, 5), ('h', 10, 6))), 'cathode_edge': edge_of(CATHODE_COPPER),
    }


ZINC_SHEET = pal(h=(255, 255, 255), l=(226, 238, 246), m=(190, 208, 222), d=(150, 172, 190))
DULL_LEAD = {'h': LEAD['h'], 'l': LEAD['m'], 'm': (72, 80, 100, 255), 'd': LEAD['d']}


def zinc_faces() -> Look:
    # Lead sheet dressed over a timber frame: posts at both ends, a wiped seam between.
    side = sheet_lead('winning side')
    for x0 in (0, 14):
        rect(side, x0, 5, x0, 15, BOARD['a'])
        rect(side, x0 + 1, 5, x0 + 1, 15, BOARD['c'])
    rect(side, 0, 5, 15, 5, LEAD['h'])
    rect(side, 0, 10, 15, 10, BOARD['a'])
    rect(side, 0, 11, 15, 11, BOARD['d'])
    rect(side, 0, 15, 15, 15, BOARD['d'])
    crust = {'w': SALT['w'], 'b': SALT['b'], 'c': SALT['c']}
    stamp(side, crust, ('wwb.wbwwb..wwbww', 'wb...w.wb...w.wb', 'c......b.......b'), 0, 5)
    front = side.copy()
    label(front, 5, 9, ('xxx.', '.x..', 'xxx.'), (70, 92, 126, 255))
    tap(front, 11, 12)
    rim = full(LEAD['l'])
    rect(rim, 0, 0, 15, 0, LEAD['h'])
    rect(rim, 0, 0, 0, 15, LEAD['h'])
    rect(rim, 15, 1, 15, 15, LEAD['m'])
    rect(rim, 1, 15, 15, 15, LEAD['m'])
    for x, y in ((3, 0), (4, 0), (4, 1), (11, 15), (12, 15), (12, 14), (0, 9), (0, 10), (1, 10), (15, 4), (15, 5), (14, 5)):
        dots(rim, SALT['w'], (x, y))
    acid = ((150, 176, 184, 255), (92, 114, 122, 255), (66, 84, 92, 255), (46, 58, 66, 255))
    cathode = electrode(ZINC_SHEET, 'zinc sheet', (('d', 4, 11), ('d', 5, 12), ('m', 10, 10)))
    return {'side': side, 'front': front, 'rim': rim, 'lining': sheet_lead('winning lining', dark=True), 'liquor': liquor(acid, 'winning liquor'),
            'anode': electrode(DULL_LEAD, 'lead anode', (('h', 5, 6), ('d', 9, 5))), 'anode_edge': edge_of(DULL_LEAD),
            'cathode': cathode, 'cathode_edge': edge_of(ZINC_SHEET)}


def electrolyser_faces() -> Look:
    b = BLACK_IRON
    # Tank rows 10-15.
    side = plate(b, 'electrolyser', edge=False)
    rect(side, 0, 10, 15, 10, b['1'])
    rect(side, 0, 15, 15, 15, b['5'])
    rivets(side, b, (1, 11), (5, 11), (9, 11), (13, 11), (1, 13), (5, 13), (9, 13), (13, 13))
    front = side.copy()
    rect(front, 5, 11, 10, 14, b['2'])
    for x, ink in ((3, (212, 44, 34, 255)), (12, (52, 104, 220, 255))):  # north face: the cathode is the operator's left
        rect(front, x - 1, 11, x + 1, 13, (238, 236, 224, 255))
        dots(front, ink, (x - 1, 12), (x, 12), (x + 1, 12))
    dots(front, (52, 104, 220, 255), (12, 11), (12, 13))
    rim = plate(b, 'electrolyser rim', edge=False)
    rect(rim, 0, 0, 15, 0, b['1'])
    rect(rim, 0, 0, 0, 15, b['1'])
    rect(rim, 15, 1, 15, 15, b['5'])
    rect(rim, 1, 15, 15, 15, b['5'])
    for i in range(1, 15, 4):
        dots(rim, b['0'], (i, 0), (i, 15), (0, i), (15, i))
    lining = full(b['5'])
    lye = ((190, 222, 230, 255), (112, 160, 176, 255), (78, 126, 146, 255), (54, 94, 114, 255))
    red = pal(q=(250, 96, 74), Q=(212, 44, 34), r=(142, 22, 22))
    blue = pal(q=(112, 164, 250), Q=(52, 104, 220), r=(26, 58, 148))

    def bell(band: dict[str, RGBA]) -> Image.Image:
        # Rows 5-13. The bells stand at columns 1-6 and 9-14 (north, south) and 4-11 (east, west): shade the row, not the column.
        img = full(PLATE['3'])
        for y, t in zip(range(5, 14), '1223qQr34'):
            rect(img, 0, y, 15, y, band[t] if t in band else PLATE[t])
        for x in (1, 5, 9, 13):
            dots(img, PLATE['0'], (x, 6), (x, 12))
            dots(img, PLATE['5'], (x + 1, 7), (x + 1, 13))
        for x in (6, 11, 14):
            for y in (5, 6, 7, 8, 12, 13):
                dots(img, PLATE['4'], (x, y))
        return img

    top = full(PLATE['2'])
    for y in range(16):
        rect(top, 0, y, 15, y, PLATE['2' if y in (3, 4) else '3'])
    for x in (1, 9):
        rect(top, x, 4, x, 11, PLATE['1'])
        rect(top, x, 4, x + 5, 4, PLATE['1'])
        rect(top, x + 5, 5, x + 5, 11, PLATE['5'])
        rect(top, x, 11, x + 5, 11, PLATE['5'])
        rivets(top, PLATE, (x + 1, 5), (x + 4, 9))
    return {'side': side, 'front': front, 'rim': rim, 'lining': lining, 'liquor': liquor(lye, 'lye'), 'bell_hydrogen': bell(red),
            'bell_oxygen': bell(blue), 'bell_top': top}


def diaphragm_faces() -> Look:
    from paint_metals_group_textures import CONCRETE as C
    side = concrete(311)
    rect(side, 0, 4, 15, 4, C['1'])
    rect(side, 0, 5, 15, 5, C['4'])
    rect(side, 0, 8, 15, 8, C['5'])
    rect(side, 0, 15, 15, 15, C['5'])
    # Perforated steel cathode box shows through the wall as a slotted plate.
    rect(side, 3, 10, 12, 13, PLATE['4'])
    rect(side, 3, 10, 12, 10, PLATE['5'])
    for x in range(4, 12, 2):
        rect(side, x, 11, x, 12, PLATE['7'])
    front = side.copy()
    rect(front, 3, 10, 12, 13, C['3'])
    rect(front, 3, 9, 12, 9, C['5'])
    label(front, 5, 10, ('.xx.', 'x...', '.xxx'), (74, 124, 60, 255))
    lid = concrete(313)
    for i in (1,):
        rect(lid, i, i, 14, i, C['1'])
        rect(lid, i, i, i, 14, C['1'])
    rect(lid, 14, 2, 14, 14, C['5'])
    rect(lid, 2, 14, 14, 14, C['5'])
    for x in (3, 7, 11):
        for y in (4, 10):
            rect(lid, x - 1, y - 1, x + 2, y + 2, PITCH_BOX['c'])
    fibre = pal(w=(255, 255, 252), a=(240, 238, 230), b=(218, 215, 204), c=(186, 182, 170), z=(120, 116, 108))
    felt = full(fibre['a'])
    stamp(felt, fibre, ('wwawwwwawwawwwaw', 'abbcaabcabbacbbz'), 0, 6)
    return {'side': side, 'front': front, 'lid': lid, 'diaphragm': felt}


def mercury_faces() -> Look:
    p = PLATE
    # Trough rows 10-15 between the end boxes (rows 7-15, columns 0-2 and 13-15 on the long sides).
    front = plate(p, 'mercury trough', edge=False)
    rect(front, 0, 10, 15, 10, p['1'])
    rect(front, 0, 15, 15, 15, p['5'])
    for x in (4, 8, 11):
        rect(front, x, 11, x, 15, p['2'])
        rect(front, x + 1, 11, x + 1, 15, p['5'])
    side = plate(p, 'mercury end', edge=False)
    rect(side, 0, 7, 15, 7, p['1'])
    rect(side, 1, 7, 1, 15, p['1'])
    rect(side, 14, 8, 14, 15, p['5'])
    rect(side, 0, 15, 15, 15, p['5'])
    rivets(side, p, (2, 8), (12, 8), (2, 13), (12, 13))
    endbox = plate(p, 'mercury endbox', edge=False)
    for x0 in (0, 13):
        bevel(endbox, x0, 7, x0 + 2, 15, p)
        dots(endbox, p['0'], (x0 + 1, 8), (x0 + 1, 13))
        rect(endbox, x0 + 1, 10, x0 + 1, 11, SILVER['w'])
    endbox_top = plate(p, 'mercury endbox top', edge=False)
    for x0 in (0, 13):
        bevel(endbox_top, x0, 1, x0 + 2, 14, p)
        dots(endbox_top, p['0'], (x0 + 1, 3), (x0 + 1, 12))
    rim = full(p['2'])
    rect(rim, 0, 2, 15, 2, p['1'])
    rect(rim, 0, 13, 15, 13, p['4'])
    for x in (4, 8, 12):
        dots(rim, p['0'], (x, 2), (x, 13))
    s = {**SILVER, 'x': (70, 76, 104, 255)}
    pool = full(s['h'])
    # The pool mirrors the three blocks above it.
    for y in range(16):
        for x in range(16):
            under = any(a <= x < a + 3 for a in (3, 7, 10))
            dots(pool, s['m' if under and y % 3 else 'd' if under else 'w' if (x + y) % 5 else 'h'], (x, y))
    block = full(GRAPHITE['m'])
    rng = Random('graphite block')
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'm', 'mll', 0.35, 3)):
            dots(block, GRAPHITE[ch], (x, y))
    rect(block, 0, 8, 15, 8, GRAPHITE['h'])
    rect(block, 0, 11, 15, 11, GRAPHITE['x'])
    block_top = full(GRAPHITE['l'])
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'l', 'lmh', 0.35, 3)):
            dots(block_top, GRAPHITE[ch], (x, y))
    rect(block_top, 0, 3, 15, 3, GRAPHITE['h'])
    rect(block_top, 0, 12, 15, 12, GRAPHITE['d'])
    return {'side': side, 'front': front, 'rim': rim, 'lining': full(p['5']), 'pool': pool, 'endbox': endbox, 'endbox_top': endbox_top,
            'block': block, 'block_top': block_top}


def plating_faces() -> Look:
    p = {**BOARD, **{'a': (178, 136, 92, 255), 'b': (150, 110, 70, 255), 'c': (128, 92, 58, 255), 'd': (100, 70, 44, 255),
                     'e': (66, 46, 30, 255)}}
    side = tub('plating tub', 5, (7, 13), p)
    stains = pal(a=(116, 170, 124), b=(84, 136, 102))
    for x, n in ((3, 3), (4, 5), (10, 2), (11, 4)):
        for i in range(n):
            px = side.load()
            px[x, 8 + i % 5] = mix(px[x, 8 + i % 5], stains['b'], 0.6 - 0.08 * i)
    front = side.copy()
    label(front, 5, 9, ('x..x', '.xx.', 'x..x'), (60, 120, 90, 255))
    rim = full(p['b'])
    rect(rim, 0, 1, 15, 1, p['a'])
    rect(rim, 0, 1, 0, 14, p['a'])
    rect(rim, 15, 2, 15, 14, p['d'])
    rect(rim, 0, 14, 15, 14, p['d'])
    green = ((176, 226, 184, 255), (104, 170, 132, 255), (78, 142, 110, 255), (56, 110, 88, 255))
    nickel = pal(h=(246, 238, 206), l=(214, 204, 168), m=(178, 168, 136), d=(132, 124, 100))
    return {'side': side, 'front': front, 'rim': rim, 'lining': sheet_lead('plating lining'), 'liquor': liquor(green, 'plating liquor'),
            'anode': electrode(nickel, 'nickel anode', (('h', 4, 6), ('h', 11, 7)))}


def crust(seed: str, hot: bool) -> Image.Image:
    """Frozen salt over a melt: white flakes, cracks; glowing cracks when the pot is hot."""
    rng = Random(seed)
    img = full(SALT['b'])
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'a', 'wwbc', 0.6, 3)):
            dots(img, SALT[ch], (x, y))
    crack = HEAT if hot else {'O': (150, 154, 162, 255), 'o': (126, 130, 140, 255), 'R': (112, 116, 126, 255), 'y': (160, 164, 172, 255)}
    for line in (((2, 5), (3, 6), (4, 6), (5, 7), (6, 7), (7, 8), (8, 9), (9, 9), (10, 10), (11, 11), (12, 11)),
                 ((11, 3), (11, 4), (10, 5), (10, 6), (9, 7), (8, 8)), ((4, 12), (5, 11), (5, 10), (6, 9), (7, 9)), ((13, 7), (12, 8), (11, 9))):
        for i, (x, y) in enumerate(line):
            dots(img, crack['O' if i % 3 == 1 else 'o'], (x, y))
            if hot:
                dots(img, crack['Ro'[i % 2]], (x, y + 1))
                if i % 4 == 2:
                    dots(img, crack["y"], (x, y))
    return img


def downs_faces() -> Look:
    p = PLATE
    profile = '4322112223344556'
    side = Image.new('RGBA', (16, 16))
    for x, ch in enumerate(profile):
        rect(side, x, 0, x, 15, p[ch])
    for y in (6, 14):
        for x, ch in enumerate(profile):
            dots(side, p[str(max(0, int(ch) - 1))], (x, y))
            dots(side, p[str(min(7, int(ch) + 3))], (x, y + 1))
        for x in (3, 7, 11):
            dots(side, p['0'], (x, y))
    # Heat has scaled the lower shell.
    px = side.load()
    for x in range(16):
        for y in range(10, 14):
            px[x, y] = mix(px[x, y], (120, 70, 50, 255), 0.16 + 0.06 * (y - 10))
    front = side.copy()
    label(front, 5, 9, ('x..x', 'xx.x', 'x.xx'), (150, 96, 30, 255))
    bricks = firebricks()
    collar = bricks.copy()
    for x, ch in enumerate(profile):
        for y in (4, 5):
            if int(ch) > 3:
                collar.load()[x, y] = mix(collar.load()[x, y], SOOT, 0.12 * (int(ch) - 3))
    rect(collar, 0, 4, 15, 4, FIREBRICK['1'])
    for x in (3, 7, 11):
        rect(collar, x, 4, x, 5, BUFF_JOINT)
    top = full(FIREBRICK['2'])

    def ring(dx: float, dy: float, d: float) -> RGBA:
        turn = (math.degrees(math.atan2(dy, dx)) + 371.25) % 360
        if turn % 30 < 6:
            return BUFF_JOINT
        s = lit(dx, dy)
        return FIREBRICK['1' if s > 0.6 else '2' if s > -0.1 else '3' if s > -0.7 else '4']

    disc(top, 8, 8, 12, ring)
    for x0, x1, y0, y1 in ((1, 14, 1, 1), (1, 14, 14, 14), (1, 1, 1, 14), (14, 14, 1, 14)):
        rect(top, x0, y0, x1, y1, p['2' if (x0, y0) == (1, 1) else '4'])
    bell = full(p['2'])
    for x, ch in zip(range(5, 11), '012345'):
        rect(bell, x, 2, x, 3, p[ch])
    bevel(bell, 5, 5, 10, 10, p, '2')
    receiver = plate(DARK_IRON, 'sodium receiver', edge=False)
    rect(receiver, 0, 0, 15, 0, DARK_IRON['1'])
    rect(receiver, 0, 2, 15, 2, DARK_IRON['5'])
    rect(receiver, 5, 1, 10, 1, (236, 224, 180, 255))
    dots(receiver, (255, 250, 224, 255), (6, 1), (7, 1))
    dots(receiver, DARK_IRON['0'], (12, 6), (15, 6), (12, 9), (15, 9))
    return {'side': side, 'front': front, 'collar': collar, 'collar_top': top, 'bell': bell, 'receiver': receiver,
            'bath': crust('downs', False), 'bath_running': crust('downs', True)}


def magnesium_faces() -> Look:
    p = PLATE
    side = plate(p, 'magnesium_cell', edge=False)
    rect(side, 0, 4, 15, 4, p['1'])
    rect(side, 0, 15, 15, 15, p['5'])
    # Stiffening ribs, rows 5-15.
    for x in (1, 6, 10, 14):
        rect(side, x, 5, x, 15, p['1'])
        rect(side, (x + 1) % 16, 5, (x + 1) % 16, 15, p['5'])
        dots(side, p['0'], (x, 6), (x, 13))
    front = side.copy()
    rect(front, 3, 7, 12, 13, p['3'])
    rect(front, 3, 7, 12, 7, p['1'])
    rect(front, 3, 13, 12, 13, p['5'])
    label(front, 5, 8, ('x..x', 'xxxx', 'x..x'), (120, 116, 60, 255))
    brick = firebricks()
    rim = brick.copy()
    rect(rim, 0, 0, 15, 0, p['1'])
    rect(rim, 0, 0, 0, 15, p['1'])
    rect(rim, 15, 1, 15, 15, p['4'])
    rect(rim, 1, 15, 15, 15, p['4'])
    slab = full(GRAPHITE['m'])
    rng = Random('magnesium slab')
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'm', 'mld', 0.4, 3)):
            dots(slab, GRAPHITE[ch], (x, y))
    rect(slab, 0, 1, 15, 1, GRAPHITE['h'])
    rect(slab, 0, 8, 15, 8, SALT['c'])
    slab_top = full(GRAPHITE['l'])
    rect(slab_top, 0, 4, 15, 4, GRAPHITE['h'])
    rect(slab_top, 0, 11, 15, 11, GRAPHITE['d'])
    return {'side': side, 'front': front, 'brick': brick, 'rim': rim, 'slab': slab, 'slab_top': slab_top,
            'bath': crust('magnesium', False), 'bath_running': crust('magnesium', True)}


def hall_faces() -> Look:
    p = PLATE
    # Shell rows 8-15 with cradle ribs.
    side = plate(p, 'hall side', edge=False)
    rect(side, 0, 8, 15, 8, p['1'])
    rect(side, 0, 9, 15, 9, p['4'])
    rect(side, 0, 15, 15, 15, p['6'])
    for x in (2, 7, 12):
        rect(side, x, 9, x, 15, p['0'])
        rect(side, x + 1, 9, x + 1, 15, p['3'])
        rect(side, x + 2, 9, x + 2, 15, p['6'])
    front = side.copy()
    rect(front, 4, 10, 11, 14, p['3'])
    rect(front, 4, 10, 11, 10, p['1'])
    # Collector bar end and tap hole.
    rect(front, 5, 12, 10, 13, DARK_IRON['5'])
    rect(front, 5, 12, 10, 12, DARK_IRON['1'])
    dots(front, MATERIALS['aluminium'][0], (7, 13), (8, 13))
    dots(front, MATERIALS['aluminium'][2], (7, 14))
    carbon = full(CARBON['d'])
    rng = Random('carbon lining')
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'd', 'dmx', 0.45, 3)):
            dots(carbon, CARBON[ch], (x, y))
    for x, y in ((2, 3), (7, 1), (12, 5), (4, 11), (9, 9), (14, 13)):
        dots(carbon, CARBON['l'], (x, y))
    rim = full(p['3'])
    rect(rim, 0, 0, 15, 0, p['1'])
    rect(rim, 0, 0, 0, 15, p['1'])
    rect(rim, 15, 1, 15, 15, p['5'])
    rect(rim, 1, 15, 15, 15, p['5'])
    anode = full(CARBON['m'])
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'm', 'mld', 0.45, 3)):
            dots(anode, CARBON[ch], (x, y))
    rect(anode, 0, 6, 15, 6, CARBON['h'])
    rect(anode, 0, 9, 15, 10, (196, 196, 194, 255))
    for x in range(0, 16, 3):
        dots(anode, (226, 226, 222, 255), (x, 9))
        dots(anode, CARBON['l'], (x + 1, 9))
    anode_top = full(CARBON['l'])
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'l', 'lmh', 0.45, 3)):
            dots(anode_top, CARBON[ch], (x, y))
    # Loose alumina thrown on top of the blocks to feed the pot.
    for x, y in ((3, 7), (4, 7), (4, 8), (6, 6), (6, 8), (9, 8), (10, 8), (10, 7), (12, 9), (12, 4), (5, 12), (11, 12)):
        dots(anode_top, (236, 236, 232, 255), (x, y))
    return {'side': side, 'front': front, 'carbon': carbon, 'rim': rim, 'crust': crust('hall', False), 'crust_running': crust('hall', True),
            'anode': anode, 'anode_top': anode_top}


# ---------------------------------------------------------------------------
# Furnaces
# ---------------------------------------------------------------------------

def resistance_faces() -> Look:
    d = DARK_IRON
    side = firebricks()
    for x in (1, 13):
        strap(side, d, x, (1, 6, 11, 14))
    front = side.copy()
    back = firebricks()
    for x in (1, 13):
        strap(back, d, x, (1, 6, 11, 14))
    # Terminal board: two copper studs on slate, with the grid element between them.
    rect(back, 4, 5, 11, 13, SLATE['c'])
    rect(back, 4, 5, 11, 5, SLATE['a'])
    rect(back, 4, 5, 4, 13, SLATE['b'])
    rect(back, 4, 13, 11, 13, SLATE['e'])
    for x in (5, 9):
        stamp(back, BRIGHT, ('wh', 'lm'), x, 7)
        rect(back, x, 9, x + 1, 13, BRIGHT['m'])
        rect(back, x, 9, x, 13, BRIGHT['h'])
    top = brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO, LONG_BOND)
    for y in (3, 12):
        rect(top, 0, y, 15, y, d['1'])
        rect(top, 0, y + 1, 15, y + 1, d['4'])
        for x in (1, 7, 14):
            dots(top, d['0'], (x, y))
    rect(top, 6, 6, 9, 9, d['3'])
    rect(top, 6, 6, 9, 6, d['1'])
    dots(top, d['7'], (7, 7), (8, 8), (7, 8), (8, 7))
    bottom = plate(d, 'resistance bottom')
    door = plate(d, 'resistance door', edge=False)
    rect(door, 3, 2, 12, 2, d['1'])
    rect(door, 3, 2, 3, 11, d['1'])
    rect(door, 12, 3, 12, 11, d['5'])
    rect(door, 3, 11, 12, 11, d['5'])
    rivets(door, d, (4, 3), (10, 3), (4, 10), (10, 10))
    cold = full((40, 30, 28, 255))
    for y in range(4, 10):
        for x in range(5, 11):
            dots(cold, (74, 54, 46, 255) if y % 2 else (46, 36, 34, 255), (x, y))
    hot = full(HEAT['o'])
    for y, keys in zip(range(4, 10), ('oOyyOo', 'RoOOoR', 'yYWWYy', 'oOyyOo', 'yYWWYy', 'RoOOoR')):
        for x, key in enumerate(keys):
            dots(hot, HEAT[key], (5 + x, y))
    mica = full((236, 208, 150, 46))
    for x, y in ((6, 7), (7, 6), (8, 5), (7, 7), (8, 6), (9, 5)):
        dots(mica, (255, 246, 220, 110), (x, y))
    rect(mica, 8, 4, 8, 9, (120, 92, 60, 110))
    return {'side': side, 'front': front, 'back': back, 'top': top, 'bottom': bottom, 'door': door, 'window': cold, 'window_running': hot,
            'mica': mica}


def arc_furnace_faces() -> Look:
    p = PLATE
    profile = '4322112223344556'
    side = Image.new('RGBA', (16, 16))
    for x, ch in enumerate(profile):
        rect(side, x, 0, x, 15, p[ch])
    for y in (6, 12):
        for x, ch in enumerate(profile):
            dots(side, p[str(max(0, int(ch) - 1))], (x, y))
            dots(side, p[str(min(7, int(ch) + 3))], (x, y + 1))
        for x in (2, 5, 8, 11, 14):
            dots(side, p['0'], (x, y))
    # Scorch above the taphole and round the door.
    px = side.load()
    for x in range(16):
        for y in range(6, 14):
            r = math.hypot(x - 7.5, (y - 9) * 1.2)
            if r < 6:
                px[x, y] = mix(px[x, y], (64, 40, 34, 255), 0.34 * (1 - r / 7))
    ring = full(p['3'])
    for x, ch in enumerate(profile):
        dots(ring, p[str(max(0, int(ch) - 1))], (x, 5))
    roof_side = firebricks()
    rect(roof_side, 0, 4, 15, 4, FIREBRICK['2'])
    for x in (2, 6, 10, 13):
        dots(roof_side, BUFF_JOINT, (x, 4))
    bricks = brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO, LONG_BOND)

    def roof(hot: bool) -> Image.Image:
        img = bricks.copy()
        for x0, y0, x1, y1, t in ((0, 0, 15, 1, '1'), (0, 0, 1, 15, '1'), (0, 14, 15, 15, '4'), (14, 0, 15, 15, '4')):
            rect(img, x0, y0, x1, y1, p[t])
        for cx, cy in ((8, 5), (5.5, 10), (10.5, 10)):  # electrode ports
            disc(img, cx, cy, 2.4, lambda dx, dy, d: HEAT['o' if d < 2 else 'R'] if hot else FURNACE['z' if d < 2 else 'e'])
        return img

    def door(hot: bool) -> Image.Image:
        # Columns 4-11, rows 7-12.
        img = plate(DARK_IRON, 'arc door', edge=False)
        bevel(img, 4, 7, 11, 12, DARK_IRON)
        for x, y in ((4, 7), (11, 7), (4, 12), (11, 12)):
            dots(img, DARK_IRON['0'], (x, y))
        rect(img, 6, 9, 9, 11, HEAT['r'] if hot else DARK_IRON['7'])
        return img

    glow = full(HEAT['Y'])
    for y in range(16):
        for x in range(16):
            dots(glow, HEAT['WYyY'[(x * 3 + y * 5) % 4]], (x, y))
    spout = firebricks()
    return {'side': side, 'ring': ring, 'roof_side': roof_side, 'roof': roof(False), 'roof_running': roof(True), 'door': door(False),
            'door_running': door(True), 'glow': glow, 'spout': spout, 'bottom': plate(DARK_IRON, 'arc bottom')}


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def blocks() -> dict[str, Look]:
    red, blue = (206, 40, 30, 255), (36, 84, 196, 255)
    return {
        'overhead_wire': {'strand': strand(), 'insulator': insulator('bbbbbbbbbwacwdac'), 'insulator_top': insulator_top()},
        'busbar': busbar_faces(),
        'knife_switch': knife_switch_faces(),
        'fuse_box': fuse_box_faces(),
        'ammeter': meter_faces(DIAL_ART, red, False),
        'voltmeter': meter_faces(VOLT_ART, blue, True),
        'telegraph': telegraph_faces(),
        'incandescent_lamp': incandescent_faces(),
        'arc_lamp': arc_lamp_faces(),
        'voltaic_pile': voltaic_faces(),
        'daniell_cell': daniell_faces(),
        'lead_acid_battery': lead_acid_faces(),
        'dynamo': dynamo_faces(),
        'electric_motor': motor_faces(),
        'water_turbine': turbine_faces(),
        'copper_refining_cell': copper_refining_faces(),
        'zinc_electrowinning_cell': zinc_faces(),
        'water_electrolyser': electrolyser_faces(),
        'diaphragm_cell': diaphragm_faces(),
        'mercury_cell': mercury_faces(),
        'plating_bath': plating_faces(),
        'downs_cell': downs_faces(),
        'magnesium_cell': magnesium_faces(),
        'hall_heroult_cell': hall_faces(),
        'resistance_furnace': resistance_faces(),
        'arc_furnace': arc_furnace_faces(),
    }


def write_all(looks: dict[str, Look], sheet: str, per_sheet: int = 64) -> None:
    named = [(f'{block}_{face}', img) for block, faces in looks.items() for face, img in faces.items()]
    for name, img in named:
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: {img.size} {img.mode}')
        save(img, BLOCK / f'{name}.png')
    for i in range(0, len(named), per_sheet):
        path = PREVIEW / f'{sheet}{"" if i == 0 else f"_{i // per_sheet + 1}"}.png'
        save(atlas(named[i:i + per_sheet]), path)
        print(f'wrote {len(named[i:i + per_sheet])} textures; atlas {path.relative_to(ROOT).as_posix()}')


def main() -> None:
    for name, img in parts().items():
        save(img, BLOCK / 'part' / f'{name}.png')
    write_all(blocks(), 'atlas_electric_machines')


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
"""Paint the textures of the vacuum module (com.trtr.vacuum): block faces under textures/block/vacuum/, three material
swatches, and the item pictures.

Run:  python scripts/paint_vacuum_textures.py        (before paint_looks_textures.py)
Preview: scripts/_texture_inspect/atlas_vacuum*.png. Same input, same output.
"""
from __future__ import annotations

import math

from PIL import Image

import paint_parts
from paint_life_textures import outline
from paint_lime_group_textures import dots, rect
from paint_m2_textures import atlas
from paint_textures import BLOCK, ITEM, PREVIEW, save

Color = tuple
paint_parts.MATERIALS.update({
    'nickel': ((250, 248, 236, 255), (224, 220, 204, 255), (190, 186, 172, 255), (148, 144, 134, 255), (106, 102, 96, 255)),
    'glow': ((255, 255, 236, 255), (255, 248, 190, 255), (255, 224, 120, 255), (255, 180, 70, 255), (240, 130, 40, 255)),
    'mercury': ((255, 255, 255, 255), (232, 238, 246, 255), (188, 198, 212, 255), (138, 148, 166, 255), (92, 100, 118, 255)),
})

ENAMEL = ((150, 166, 160), (128, 146, 142), (108, 126, 124), (86, 102, 102), (62, 76, 78))   # grey-green shop enamel
SLATE = ((92, 98, 108), (74, 80, 90), (58, 63, 73), (44, 48, 57), (32, 35, 43))
STEEL = ((232, 238, 246), (196, 204, 216), (156, 166, 180), (114, 124, 140), (74, 82, 98))
BRASS = ((255, 238, 160), (232, 196, 100), (190, 148, 66), (140, 102, 44), (94, 66, 30))
COPPER = ((255, 204, 164), (232, 146, 96), (194, 104, 62), (142, 70, 44), (96, 44, 32))
NICKEL = ((250, 248, 236), (218, 214, 198), (178, 174, 160), (132, 128, 120), (90, 86, 82))
WOLFRAM = ((210, 216, 228), (160, 168, 184), (118, 126, 144), (82, 88, 106), (54, 58, 74))
WOOD = ((176, 132, 84), (146, 104, 64), (116, 80, 48), (86, 58, 36), (60, 40, 26))
GLASS = ((248, 255, 255), (206, 232, 236), (160, 198, 208), (116, 156, 172), (78, 112, 130))
FIRE = ((255, 255, 230), (255, 236, 150), (255, 190, 80), (238, 124, 44), (190, 70, 30))
PORCELAIN = ((255, 255, 252), (236, 236, 230), (208, 208, 204), (170, 172, 174), (126, 130, 136))
WHITE = ((255, 255, 255), (240, 244, 248), (214, 222, 230), (178, 188, 200), (134, 146, 162))
INK = (30, 34, 42)


def canvas(color=(0, 0, 0, 0)) -> Image.Image:
    return Image.new('RGBA', (16, 16), tuple(color) if len(color) == 4 else (*color, 255))


def noise(x: int, y: int, seed: int = 0) -> float:
    return (math.sin(x * 12.9898 + y * 78.233 + seed * 37.719) * 43758.5453) % 1


def grain(palette, seed: int, base: int = 2, rough: float = 0.14) -> Image.Image:
    img = canvas(palette[base])
    for y in range(16):
        for x in range(16):
            n = noise(x, y, seed)
            if n < rough:
                img.putpixel((x, y), (*palette[base + 1], 255))
            elif n > 1 - rough:
                img.putpixel((x, y), (*palette[base - 1], 255))
    return img


def px(img, color, *points):
    for x, y in points:
        if 0 <= x < 16 and 0 <= y < 16:
            img.putpixel((x, y), tuple(color) if len(color) == 4 else (*color, 255))


def box(img, x0, y0, x1, y1, palette, face=2):
    """A bevelled panel: light on the top and left edges, dark on the others."""
    rect(img, x0, y0, x1, y1, (*palette[face], 255))
    for x in range(x0, x1 + 1):
        px(img, palette[face - 1], (x, y0))
        px(img, palette[face + 1], (x, y1))
    for y in range(y0, y1 + 1):
        px(img, palette[face - 1], (x0, y))
        px(img, palette[face + 1], (x1, y))


def line(img, color, x0, y0, x1, y1):
    steps = max(abs(x1 - x0), abs(y1 - y0), 1)
    px(img, color, *[(round(x0 + (x1 - x0) * i / steps), round(y0 + (y1 - y0) * i / steps)) for i in range(steps + 1)])


def disc(img, cx, cy, r, palette, hole=0.0):
    """A turned disc lit from the top left."""
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            d = math.hypot(dx, dy)
            if hole <= d <= r:
                slant = (dx + dy) / (r * 1.42)
                rim = d > r - 1
                px(img, palette[min(4, max(0, round(2 + slant * 1.6 + (0.6 if rim and slant > 0 else -0.6 if rim else 0))))], (x, y))


# ------------------------------------------------------------------------------------------------ block faces

def enamel():
    img = grain(ENAMEL, 1, rough=0.1)
    for x in range(16):
        px(img, ENAMEL[1], (x, 0))
        px(img, ENAMEL[4], (x, 15))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        px(img, ENAMEL[0], (x, y))
        px(img, ENAMEL[4], (x, min(15, y + 1)))
    return img


def slate():
    img = grain(SLATE, 2, rough=0.16)
    for i in range(16):
        px(img, SLATE[1], (i, 0), (0, i))
        px(img, SLATE[3], (i, 15), (15, i))
    line(img, SLATE[1], 3, 11, 8, 9)
    return img


def glass(tint=(190, 226, 234), alpha=48, glare=130):
    img = canvas((*tint, alpha))
    for y in range(16):
        for x in range(16):
            if (x * 2 + y) % 13 in (0, 1):
                px(img, (255, 255, 255, glare if (x * 2 + y) % 13 == 0 else glare // 2), (x, y))
            elif x in (0, 15) or y in (0, 15):
                px(img, (*[min(255, c + 20) for c in tint], alpha + 40), (x, y))
    return img


def head(running=False):
    img = grain(STEEL, 5, base=3, rough=0.12)
    disc(img, 8, 7, 5.2, STEEL)
    disc(img, 8, 7, 3.4, WOLFRAM)
    if running:
        for r, tone in ((4.4, 1), (2.6, 2), (1.6, 1)):
            for a in range(0, 360, 6):
                px(img, STEEL[tone], (int(8 + r * math.cos(math.radians(a))), int(7 + r * math.sin(math.radians(a)))))
    else:
        for dx, dy in ((0, -2.4), (2.4, 0), (0, 2.4), (-2.4, 0)):      # the four hammers round the rod
            x, y = int(8 + dx), int(7 + dy)
            px(img, STEEL[0], (x, y))
            px(img, STEEL[4], (x - 1 if dx else x, y - 1 if dy else y))
        for a in range(45, 360, 90):
            px(img, STEEL[4], (int(8 + 4.4 * math.cos(math.radians(a))), int(7 + 4.4 * math.sin(math.radians(a)))))
    px(img, FIRE[1] if running else INK, (7, 6), (8, 6), (7, 7), (8, 7))
    return img


def drum(running=False):
    img = canvas(STEEL[2])
    for x in range(16):
        for y in range(16):
            tone = 1 if y % 2 == 0 else 3
            px(img, WOLFRAM[tone if not running else 2 - (y % 3 == 0)], (x, y))
    for y in range(16):
        px(img, BRASS[1], (12, y))
        px(img, BRASS[3], (15, y))
    return img


def flame():
    img = canvas()
    shape = {1: (8, 8), 2: (7, 8), 3: (7, 8), 4: (7, 9), 5: (6, 9), 6: (6, 9), 7: (6, 9), 8: (5, 10), 9: (5, 10), 10: (5, 10), 11: (6, 9), 12: (6, 9), 13: (7, 8), 14: (7, 8)}
    for y, (a, b) in shape.items():
        for x in range(a, b + 1):
            edge = x in (a, b)
            px(img, (96, 150, 255, 255) if edge else (170, 214, 255, 255) if y < 8 else (236, 250, 255, 255), (x, y))
    return img


def drawers():
    img = grain(ENAMEL, 7, rough=0.08)
    for y0 in (7, 11):
        for x0 in (1, 8):
            box(img, x0, y0, x0 + 6, y0 + 3 - (y0 == 11), ENAMEL)
            px(img, BRASS[1], (x0 + 3, y0 + 1))
            px(img, BRASS[3], (x0 + 3, y0 + 2 - (y0 == 11)))
    return img


def grid():
    img = canvas()
    for y in range(16):
        for x in range(16):
            if y % 2 == 0:
                px(img, WOLFRAM[1], (x, y))
            elif x in (9, 11, 3, 5, 10):
                px(img, COPPER[2], (x, y)) if x in (9, 11, 3, 5) else None
    return img


def panel():
    """Front of the exhaust bench: a meter, four switches, a red tap."""
    img = enamel()
    box(img, 1, 9, 14, 14, ENAMEL, 2)
    disc(img, 4, 11.5, 2.2, WHITE)
    line(img, INK, 4, 12, 5, 10)
    for i, x in enumerate((8, 10, 12)):
        px(img, BRASS[1], (x, 11))
        px(img, INK, (x, 12))
    px(img, (226, 84, 62), (13, 13))
    px(img, FIRE[1], (8, 10))
    return img


def hood():
    """Sheet iron, brushed along its length, with two seams of rivets."""
    img = canvas(STEEL[2])
    for y in range(16):
        streak = noise(0, y, 9)
        for x in range(16):
            tone = STEEL[2]
            shade = -6 if streak < 0.35 else 7 if streak > 0.7 else 0
            px(img, tuple(c + shade for c in tone), (x, y))
    for x in range(16):
        px(img, STEEL[1], (x, 0))
        px(img, STEEL[3], (x, 15))
        if x % 4 == 1:
            px(img, STEEL[3], (x, 4), (x, 11))
            px(img, STEEL[1], (x, 3), (x, 10))
    return img


def pulley(running=False):
    img = canvas(STEEL[3])
    disc(img, 8, 9, 5.6, STEEL)
    if running:
        disc(img, 8, 9, 4.2, tuple((c[0] - 30, c[1] - 30, c[2] - 26) for c in STEEL))
    else:
        disc(img, 8, 9, 4.2, (SLATE[1], SLATE[2], SLATE[3], SLATE[3], SLATE[4]))
        for a in range(0, 360, 60):
            line(img, STEEL[1], 7 if 90 < a < 270 else 8, 9 if a > 180 else 8, round(7.5 + 4 * math.cos(math.radians(a))), round(8.5 + 4 * math.sin(math.radians(a))))
    disc(img, 8, 9, 1.6, BRASS)
    return img


def pump_face():
    img = enamel()
    disc(img, 8, 9, 4.6, ENAMEL)
    for a in range(20, 360, 45):
        px(img, STEEL[0], (int(8 + 4 * math.cos(math.radians(a))), int(9 + 4 * math.sin(math.radians(a)))))
    disc(img, 8, 9, 2.1, BRASS)                 # the oil level glass
    px(img, (198, 150, 60), (7, 9), (8, 9))
    px(img, GLASS[1], (7, 8), (8, 8))
    return img


def plain(palette, seed):
    img = grain(palette, seed, rough=0.08)
    for y in range(16):
        px(img, palette[1], (5, y), (6, y))
        px(img, palette[3], (10, y), (11, y))
    return img


def heater(on=False):
    img = enamel()
    rect(img, 4, 13, 11, 15, (*INK, 255))
    for x in range(4, 12):
        px(img, FIRE[1 + (x % 2)] if on else SLATE[1], (x, 14))
    px(img, BRASS[1], (3, 14), (12, 14))
    return img


def board():
    img = grain(WOOD, 11, rough=0.12)
    for x in range(16):
        for y in (3, 8, 13):
            if noise(x, y, 3) > 0.3:
                px(img, WOOD[3], (x, y))
    return img


def scale():
    img = board()
    rect(img, 4, 1, 12, 14, (*WHITE[1], 255))
    for y in range(1, 15):
        for x in (6, 11):
            px(img, INK if y % 3 == 0 else WHITE[3], (x, y))
        if y % 3 == 0:
            px(img, INK, (7, y), (10, y))
    return img


def xray_panel():
    img = enamel()
    box(img, 1, 9, 14, 14, SLATE, 1)
    disc(img, 4, 11.5, 2.2, WHITE)
    line(img, (190, 50, 38), 4, 12, 3, 10)
    px(img, BRASS[1], (8, 11), (8, 10))
    px(img, BRASS[3], (8, 12))
    # the warning: a yellow plate with a black bar
    rect(img, 10, 10, 13, 13, (240, 200, 60, 255))
    px(img, INK, (11, 11), (12, 11), (11, 12), (12, 12))
    return img


def screen(on=False):
    tones = ((236, 255, 246), (190, 246, 226), (134, 220, 200)) if on else ((216, 218, 204), (200, 202, 188), (180, 182, 170))
    img = canvas(tones[1])
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 6.5)
            n = noise(x, y, 13)
            px(img, tones[0] if (d < 4 if on else n > 0.86) else tones[2] if d > 7 or n < 0.12 else tones[1], (x, y))
    if on:                                     # the bones of a hand
        for x0, top in ((5, 4), (7, 3), (9, 4), (11, 6)):
            line(img, (52, 96, 92), x0, top, 7 + (x0 - 7) // 2, 9)
        line(img, (52, 96, 92), 7, 9, 7, 12)
        line(img, (52, 96, 92), 8, 9, 8, 12)
    return img


def cage(on=False, coil=False):
    """The drawn wire: zigzag on a glass stem, or a short coil hung between two leads."""
    img = canvas()
    wire, lead = (FIRE[0], FIRE[2]) if on else (WOLFRAM[1], WOLFRAM[3])
    line(img, COPPER[2], 6, 11, 5, 7)
    line(img, COPPER[2], 9, 11, 10, 7)
    if coil:
        for x in range(5, 11):
            px(img, wire if x % 2 else lead, (x, 6))
            px(img, lead if x % 2 else wire, (x, 7))
            if on:
                px(img, (*FIRE[1], 120), (x, 5), (x, 8))
    else:
        for x, (a, b) in zip(range(5, 11), ((7, 4), (4, 9), (9, 4), (4, 9), (9, 4), (4, 7))):
            line(img, wire if x % 2 else lead, x, a, x, b)
    return img


def tube(on=False):
    img = canvas((250, 254, 255) if on else (226, 230, 228))
    for y in range(16):
        for x in range(16):
            row = y % 4
            if on:
                px(img, (255, 255, 255) if row in (1, 2) else (226, 244, 255), (x, y))
            else:
                px(img, (242, 246, 244) if row == 0 else (206, 212, 212) if row == 3 else (228, 232, 230), (x, y))
    for y in range(16):
        px(img, BRASS[2], (1, y), (14, y))
        px(img, SLATE[2] if not on else (170, 160, 190), (2, y), (13, y))
    return img


BLOCKS = {
    'enamel': enamel, 'slate': slate, 'glass': glass, 'glass_hot': lambda: glass((255, 206, 128), 90, 150), 'glass_blue': lambda: glass((112, 132, 255), 150, 150),
    'head': head, 'head_running': lambda: head(True), 'drum': drum, 'drum_running': lambda: drum(True), 'flame': flame, 'drawers': drawers, 'grid': grid,
    'panel': panel, 'hood': hood, 'pulley': pulley, 'pulley_running': lambda: pulley(True), 'pump_face': pump_face, 'drum_steel': lambda: plain(STEEL, 21),
    'drum_frost': lambda: plain(WHITE, 22), 'drum_glass': lambda: plain(GLASS, 23), 'heater': heater, 'heater_on': lambda: heater(True), 'board': board,
    'scale': scale, 'xray_panel': xray_panel, 'screen': screen, 'screen_on': lambda: screen(True), 'cage': cage, 'cage_on': lambda: cage(True),
    'coil': lambda: cage(coil=True), 'coil_on': lambda: cage(True, True), 'tube': tube, 'tube_on': lambda: tube(True),
}


# ------------------------------------------------------------------------------------------------ items

def rod(palette, x0, y0, x1, y1, width):
    """A bar lying from the lower left to the upper right, three tones across."""
    img = canvas()
    for i in range(width):
        line(img, palette[1 if i == 0 else 3 if i == width - 1 else 2], x0 + i, y0 + i, x1 + i, y1 + i)
        line(img, palette[1 if i == 0 else 3 if i == width - 1 else 2], x0 + i, y0 + i + 1, x1 + i, y1 + i + 1)
    return img


def pressing_mold():
    img = canvas()
    box(img, 2, 9, 13, 13, STEEL)
    box(img, 4, 5, 11, 8, STEEL, 1)
    rect(img, 6, 9, 9, 10, (*INK, 255))
    box(img, 7, 1, 8, 5, STEEL, 2)
    box(img, 4, 1, 11, 2, WOLFRAM, 2)
    px(img, STEEL[4], (3, 11), (12, 11))
    return outline(img)


def pressed_bar():
    img = rod(tuple((c[0] - 6, c[1] - 6, c[2] - 10) for c in WOLFRAM), 2, 10, 11, 1, 3)
    for x, y in ((4, 10), (6, 8), (9, 6), (11, 4), (7, 6)):
        px(img, WOLFRAM[4], (x, y))
    outlined = outline(img)
    px(outlined, WOLFRAM[2], (3, 14), (6, 14), (10, 10))   # it crumbles
    return outlined


def sintered_bar():
    img = rod(STEEL, 2, 10, 11, 1, 3)
    line(img, STEEL[0], 4, 9, 7, 6)
    px(img, STEEL[0], (10, 3))
    return outline(img)


def diamond_die():
    img = canvas()
    disc(img, 8, 8, 6.2, BRASS)
    disc(img, 8, 8, 3, STEEL)
    px(img, (170, 246, 240), (7, 6), (8, 6), (6, 7), (9, 7), (7, 9), (6, 8))
    px(img, (90, 200, 204), (9, 8), (8, 9))
    px(img, INK, (7, 7), (8, 7), (7, 8), (8, 8))
    return outline(img)


def coil_of(palette, turns=4):
    """A hank of wire seen a little from above, its end sticking out."""
    img = canvas()
    for i in range(turns):
        y = 5 + i * 2
        for x in range(3, 13):
            sag = round(1.6 * math.sin((x - 3) / 9 * math.pi))
            px(img, palette[3], (x, y - sag))
            px(img, palette[0 if 4 < x < 8 else 1], (x, y + sag))
        px(img, palette[2], (3, y), (12, y))
    line(img, palette[1], 12, 4, 14, 2)
    return outline(img)


def seal_wire():
    img = canvas()
    for x0, y0 in ((2, 9), (4, 11), (6, 13)):
        line(img, COPPER[1], x0, y0, x0 + 3, y0 - 3)
        line(img, STEEL[0], x0 + 3, y0 - 3, x0 + 5, y0 - 5)
        line(img, COPPER[2], x0 + 6, y0 - 6, x0 + 8, y0 - 8)
    return outline(img)


def sleeve():
    img = canvas()
    for y in range(3, 14):
        for x, tone in zip(range(6, 10), (1, 0, 1, 2)):
            px(img, (PORCELAIN if 5 <= y <= 11 else NICKEL)[tone + (0 if 5 <= y <= 11 else 1)], (x, y))
    line(img, COPPER[2], 7, 14, 7, 15)
    line(img, COPPER[2], 9, 14, 9, 15)
    return outline(img)


def anode(palette, ribs=True):
    """A sheet cylinder with its seam and two bent lugs."""
    img = canvas()
    for y in range(3, 13):
        for x, tone in zip(range(4, 12), (1, 0, 1, 1, 2, 2, 3, 3)):
            px(img, palette[tone], (x, y))
    for x in range(5, 11):
        px(img, palette[4], (x, 3))
        px(img, INK, (x, 4)) if 5 < x < 10 else None
    if ribs:
        for x in range(4, 12):
            px(img, palette[3], (x, 8))
    px(img, palette[2], (3, 12), (3, 13), (12, 12), (12, 13))
    return outline(img)


def target():
    img = rod(COPPER, 2, 11, 8, 5, 3)
    for x, y in ((9, 3), (10, 3), (11, 3), (9, 4), (10, 4), (11, 4), (12, 4), (10, 5), (11, 5), (12, 5), (11, 6), (12, 6), (12, 7)):
        px(img, WOLFRAM[1 if x + y < 15 else 2], (x, y))
    px(img, WOLFRAM[0], (9, 3), (10, 4))
    return outline(img)


def getter(palette):
    img = canvas()
    for a in range(0, 360, 12):
        x, y = 7.5 + 4 * math.cos(math.radians(a)), 6.5 + 3.2 * math.sin(math.radians(a))
        px(img, NICKEL[1 if a > 180 else 3], (round(x), round(y)))
    disc(img, 8, 7, 2.4, palette)
    line(img, NICKEL[2], 8, 10, 8, 14)
    return outline(img)


def flask(fill=None, neck=GLASS):
    """The round bulb of a blown flask."""
    img = canvas()
    for y in range(6, 15):
        for x in range(2, 14):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 10)
            if d <= 5:
                edge = d > 4
                if fill and not edge:
                    px(img, fill[1 if x + y < 17 else 2], (x, y))
                else:
                    px(img, (*GLASS[1 if x + y < 17 else 2], 235 if edge else 120), (x, y))
    for y in range(1, 6):
        px(img, neck[1], (6, y))
        px(img, (*neck[2], 150), (7, y), (8, y))
        px(img, neck[3], (9, y))
    px(img, neck[1], (5, 1), (10, 1))
    px(img, GLASS[0], (5, 8), (4, 9), (5, 9))
    return img


def dewar(open_tube=False, full=False):
    img = canvas()
    for y in range(3, 15):
        for x, tone in zip(range(4, 12), (2, 0, 0, 1, 2, 2, 3, 4)):
            px(img, STEEL[tone], (x, y))
    for x in range(4, 12):
        px(img, GLASS[1], (x, 2))
        px(img, STEEL[4], (x, 14))
    rect(img, 6, 2, 9, 3, (*((150, 206, 255) if full else INK), 255))
    if full:
        px(img, (236, 248, 255), (5, 1), (8, 0), (10, 1), (7, 1), (12, 3))
        px(img, (190, 226, 250), (9, 1), (3, 2))
    if open_tube:
        line(img, GLASS[1], 8, 15, 8, 15)
        px(img, GLASS[0], (12, 13), (13, 13), (14, 12))
    return outline(img)


def stem():
    img = canvas()
    for y in range(7, 14):
        for x, tone in zip(range(6, 10), (0, 1, 2, 3)):
            px(img, GLASS[tone], (x, y))
    px(img, GLASS[1], (5, 13), (10, 13), (5, 12), (10, 12), (5, 7), (10, 7))
    for x, top in ((5, 1), (7, 3), (8, 3), (10, 1)):
        line(img, NICKEL[1], x, top, x, 6)
        px(img, COPPER[2], (x, 14), (x, 15))
    return outline(img)


def envelope(inside, base, tip=False, tall=False, wide=5, body=GLASS, alpha=110, mirror=None):
    """A valve: a glass envelope over its electrodes, standing in a base with pins. inside(img) paints the electrodes."""
    img = canvas()
    top, foot = 1 if tall else 2, 11
    for y in range(top, foot + 1):
        half = min(wide, 1.5 + (y - top) * 1.6) if y < top + 3 else wide if y < foot - 1 else wide - 1
        for x in range(16):
            d = abs(x + 0.5 - 8)
            if d <= half:
                edge = d > half - 1 or y == top
                px(img, (*body[1 if x < 8 else 3], 255) if edge else (*body[2], alpha), (x, y))
    inside(img)
    if mirror:
        for x in range(6, 10):                      # the getter film in the dome
            px(img, mirror[1 if x < 8 else 2], (x, top + 1))
        px(img, mirror[0], (6, top + 2), (7, top + 2))
    px(img, body[0], (8 - int(wide) + 1, top + 3), (8 - int(wide) + 1, top + 4))
    if tip:
        line(img, GLASS[1], 8, 0, 8, top)
    if base:
        for y in range(12, 14):
            for x, tone in zip(range(4, 12), (1, 0, 1, 2, 2, 2, 3, 4)):
                px(img, base[tone], (x, y))
        for x in (5, 7, 9, 11):
            px(img, BRASS[1], (x - (x > 8), 14))
            px(img, BRASS[3], (x - (x > 8), 15))
    else:
        for x in (6, 9):
            line(img, COPPER[2], x, 12, x, 15)
    return img


def filament(img, tone=WOLFRAM):
    line(img, tone[0], 7, 5, 7, 10)
    line(img, tone[2], 8, 5, 8, 10)


def plate(palette, x0=5, x1=10, y0=5, y1=9):
    def paint(img):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                px(img, palette[1 if x < 7 else 2 if x < 9 else 3], (x, y))
        px(img, INK, (7, y0), (8, y0))
        line(img, palette[3], 7, y1 + 1, 7, 11)
    return paint


def gridded(paint):
    def both(img):
        paint(img)
        for y in (6, 8):
            px(img, WOLFRAM[0], (6, y), (7, y), (8, y), (9, y))
            px(img, INK, (7, y), (8, y))
    return both


BAKELITE = ((120, 82, 66), (88, 58, 48), (62, 40, 36), (44, 28, 28), (30, 20, 22))
MIRROR = ((250, 252, 255), (206, 212, 222), (152, 160, 176), (104, 112, 130), (70, 76, 94))


def xray_tube():
    img = canvas()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d <= 4.6:
                px(img, (*GLASS[1 if x + y < 15 else 3], 255) if d > 3.7 else (*GLASS[2], 110), (x, y))
    for x in (*range(0, 4), *range(12, 16)):
        px(img, GLASS[1], (x, 6))
        px(img, (*GLASS[2], 130), (x, 7), (x, 8))
        px(img, GLASS[3], (x, 9))
    line(img, COPPER[1], 0, 7, 6, 7)
    line(img, COPPER[3], 0, 8, 6, 8)
    px(img, WOLFRAM[1], (7, 6), (7, 7), (8, 8), (7, 8), (8, 9))
    line(img, NICKEL[1], 11, 7, 15, 7)
    line(img, NICKEL[3], 11, 8, 15, 8)
    px(img, FIRE[1], (10, 7), (10, 8))
    px(img, GLASS[0], (5, 5), (6, 5))
    return outline(img)


def cathode_ray_tube():
    img = canvas()
    # The flared bulb points to the left, its face lit with a trace; the neck and base to the right.
    for x in range(1, 9):
        half = 6.5 - max(0, x - 2) * 0.72
        for y in range(16):
            d = abs(y + 0.5 - 8)
            if d <= half:
                edge = d > half - 1
                px(img, (*GLASS[1 if y < 8 else 3], 255) if edge else (*GLASS[2], 140), (x, y))
    for y in range(3, 13):
        px(img, (30, 66, 60), (1, y), (2, y))
    for y, x in ((4, 2), (5, 1), (6, 2), (7, 2), (8, 1), (9, 2), (10, 2), (11, 1)):
        px(img, (150, 255, 190), (x, y))
    for x in range(9, 13):
        px(img, GLASS[1], (x, 6))
        px(img, (*GLASS[2], 140), (x, 7), (x, 8))
        px(img, GLASS[3], (x, 9))
    px(img, NICKEL[1], (9, 7), (11, 7), (12, 7))
    px(img, NICKEL[3], (9, 8), (11, 8), (12, 8))
    for y in range(5, 11):
        px(img, BAKELITE[0 if y < 7 else 2], (13, y), (14, y))
    px(img, BRASS[1], (15, 6), (15, 9))
    return outline(img)


def dud():
    img = envelope(plate(NICKEL), BAKELITE, body=((230, 232, 240), (176, 180, 196), (126, 130, 150), (90, 94, 114), (60, 64, 80)), alpha=170)
    for x, y in ((5, 4), (6, 5), (6, 6), (7, 7), (9, 3), (10, 4), (9, 5), (4, 8), (5, 9)):
        px(img, INK, (x, y))
    px(img, (0, 0, 0, 0), (11, 3), (12, 4), (12, 5), (11, 4))
    return outline(img)


def lamp(paint, tip, wide=5):
    img = envelope(paint, PORCELAIN, tip=tip, wide=wide)
    return outline(img)


def zigzag(img):
    for x, (a, b) in zip(range(5, 11), ((7, 5), (5, 9), (9, 5), (5, 9), (9, 5), (5, 7))):
        line(img, WOLFRAM[1 if x % 2 else 3], x, a, x, b)


def coiled(img):
    line(img, COPPER[2], 6, 11, 5, 7)
    line(img, COPPER[2], 9, 11, 10, 7)
    for x in range(5, 11):
        px(img, WOLFRAM[0 if x % 2 else 3], (x, 6))
        px(img, WOLFRAM[3 if x % 2 else 0], (x, 7))


def fluorescent_blank():
    img = rod(WHITE, 2, 11, 11, 2, 3)
    for x, y in ((2, 11), (2, 12), (3, 12), (3, 13), (4, 13), (3, 11), (11, 2), (11, 3), (12, 3), (12, 4), (13, 4), (12, 5)):
        px(img, BRASS[1 if x + y < 15 else 2], (x, y))
    line(img, GLASS[1], 13, 7, 15, 7)
    return outline(img)



ITEMS = {
    'pressing_mold': pressing_mold, 'pressed_metal_bar': pressed_bar, 'sintered_metal_bar': sintered_bar, 'diamond_die': diamond_die,
    'fine_wire': lambda: coil_of(WOLFRAM), 'seal_wire': seal_wire, 'coated_cathode': sleeve, 'nickel_anode': lambda: anode(NICKEL),
    'molybdenum_anode': lambda: anode(WOLFRAM, ribs=False), 'tungsten_target': target,
    'magnesium_getter': lambda: getter(STEEL), 'barium_getter': lambda: getter(((230, 220, 196), (196, 180, 148), (150, 134, 106), (110, 96, 76), (76, 64, 52))),
    'screen_flask': lambda: outline(flask(((250, 255, 250), (226, 240, 228), (192, 212, 198)))), 'open_dewar': lambda: dewar(open_tube=True), 'dewar_flask': dewar,
    'liquid_air_flask': lambda: dewar(full=True), 'valve_stem': stem,
    'valve_blank': lambda: outline(envelope(plate(NICKEL), None, tip=True)),
    'tungsten_lamp_blank': lambda: lamp(zigzag, True), 'gas_lamp_blank': lambda: lamp(coiled, True, 6), 'fluorescent_blank': fluorescent_blank,
    'vacuum_diode': lambda: outline(envelope(plate(NICKEL, 6, 9), BAKELITE, wide=4, mirror=MIRROR)),
    'triode': lambda: outline(envelope(gridded(plate(NICKEL)), BAKELITE, mirror=MIRROR)),
    'rectifier_valve': lambda: outline(envelope(plate(WOLFRAM, 5, 10, 4, 9), PORCELAIN, tall=True)),
    'power_triode': lambda: outline(envelope(gridded(plate(WOLFRAM, 4, 11, 4, 9)), BRASS, tall=True, wide=6)),
    'xray_tube': xray_tube, 'cathode_ray_tube': cathode_ray_tube, 'dud_valve': dud,
}


def main() -> None:
    blocks = {f'vacuum/{name}': paint() for name, paint in BLOCKS.items()}
    blocks.update({f'part/{name}': paint_parts.swatch(name) for name in ('nickel', 'glow', 'mercury')})
    items = {name: paint() for name, paint in ITEMS.items()}
    for folder, group in ((BLOCK, blocks), (ITEM, items)):
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            path = folder / f'{name}.png'
            path.parent.mkdir(parents=True, exist_ok=True)
            save(img, path)
    save(atlas(list(blocks.items()), scale=8), PREVIEW / 'atlas_vacuum_blocks.png')
    save(atlas(list(items.items()), scale=10), PREVIEW / 'atlas_vacuum_items.png')
    print(f'{len(blocks) + len(items)} vacuum textures painted')


if __name__ == '__main__':
    main()

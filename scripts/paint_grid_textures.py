#!/usr/bin/env python3
"""Paint the block textures of alternating current: alternator, induction motor, transformer coil, mercury rectifier,
capacitor bank, synchroscope. Each is drawn for the boxes of the models in generate_x_grid_data.py.

Run:  python scripts/paint_grid_textures.py        (before paint_looks_textures.py, which blurs the turning parts)
Writes textures/block/<block>_<face>.png, the sheets two blocks share in textures/block/grid/, and the preview
scripts/_texture_inspect/atlas_grid.png.

Faces are projected straight on (model_kit.boxes.projected): on a side face row r shows the height 16 - r, on a top face
column = x and row = z; on the east and west faces the column runs along z.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_electric_group_textures import BRIGHT, DARK_IRON, GRAPHITE, MAHOGANY, SLATE, lit, paint_slate, plate, rivets
from paint_electric_machine_textures import GLASS, HAIRPIN, Look, alpha, bulb_side, bulb_top, full, windings, write_all
from paint_lime_group_textures import IRON, boards, disc, dots, mix, rect
from paint_m2_textures import pal
from paint_metals_group_textures import BRASS, SILVER
from paint_parts import bevel, shade_rows, turned
from paint_textures import BLOCK, paint, save

RGBA = tuple[int, int, int, int]
BLANK: RGBA = (0, 0, 0, 0)

# Machine paints, digits as in the other irons: 0 glint, 1 lit edge, 2-3 face, 4-5 shade, 6-7 gap.
TEAL = pal(_0=(196, 222, 222), _1=(118, 156, 160), _2=(86, 124, 130), _3=(66, 102, 109), _4=(51, 82, 90), _5=(37, 61, 69), _6=(24, 40, 47), _7=(13, 21, 26))
OXIDE = pal(_0=(238, 196, 180), _1=(182, 104, 88), _2=(148, 72, 62), _3=(122, 54, 49), _4=(98, 42, 40), _5=(72, 31, 32), _6=(46, 20, 22), _7=(24, 11, 13))
TANK = pal(_0=(222, 228, 226), _1=(160, 172, 170), _2=(130, 143, 143), _3=(110, 123, 125), _4=(90, 102, 106), _5=(67, 77, 82), _6=(42, 49, 54), _7=(22, 26, 30))
# Rolled sheet with 3% silicon: bluish, each sheet kept apart from the next by a coat of paper and varnish.
SHEET = pal(a=(196, 204, 214), b=(158, 167, 180), c=(126, 135, 149), d=(92, 100, 114), e=(58, 64, 76))
BOARD = pal(a=(232, 208, 160), b=(208, 180, 130), c=(182, 152, 104), d=(146, 118, 78), e=(104, 82, 54))
VIOLET = pal(w=(250, 244, 255), a=(226, 200, 255), b=(190, 146, 255), c=(146, 96, 240), d=(98, 58, 196))


# ---------------------------------------------------------------------------
# Shared by the coil and the rectifier (textures/block/grid)
# ---------------------------------------------------------------------------

def laminations() -> Image.Image:
    """The edges of the sheets, one to a column, with the bolts that clamp the stack."""
    img = full(SHEET['c'])
    for x, key in enumerate('cdcbdcbdbcdcbdcd'):
        rect(img, x, 0, x, 15, SHEET[key])
    for x, y, key in ((4, 2, 'a'), (7, 9, 'a'), (9, 5, 'a'), (6, 13, 'b'), (11, 11, 'a'), (5, 7, 'e'), (10, 1, 'e'), (8, 14, 'e')):
        rect(img, x, y, x, y + 1, SHEET[key])
    return img


def flat_sheet() -> Image.Image:
    """The face of the outermost sheet: smooth, with the grain of rolling; rows 3-5 and 13-15 are the yokes."""
    rng = Random('core sheet')
    img = full(SHEET['b'])
    for y in range(16):
        for x in range(16):
            dots(img, SHEET['bbbca'[rng.randrange(5)] if rng.random() < 0.3 else 'b'], (x, y))
    for top, low in ((3, 5), (13, 15)):
        rect(img, 0, top, 15, top, SHEET['a'])
        rect(img, 0, low, 15, low, SHEET['d'])
        for x in (5, 13):
            dots(img, IRON['0'], (x, top + 1))
            dots(img, SHEET['e'], (x + 1, top + 1), (x, low))
    return img


def winding(period: int, tape: bool) -> Image.Image:
    """Turns lying one above the other: thick bars, or fine wire under cotton with a tape round every few."""
    img = windings(period=period)
    if tape:
        for y in range(16):
            for x in range(16):
                dots(img, mix(img.getpixel((x, y)), (120, 52, 34, 255), 0.28), (x, y))
        for x in (3, 8, 13):
            rect(img, x, 0, x, 15, BOARD['b'])
            for y in range(1, 16, 2):
                dots(img, BOARD['d'], (x, y))
    else:
        for y in range(2, 16, 3):
            rect(img, 0, y, 15, y, BRIGHT['d'])
    return img


def cheek() -> Image.Image:
    """Pressed board: the former the wire is wound on."""
    img = boards(BOARD, 'coil cheek', seams=())
    rect(img, 0, 0, 15, 0, BOARD['a'])
    rect(img, 0, 15, 15, 15, BOARD['d'])
    return img


def shared() -> dict[str, Image.Image]:
    return {'laminations': laminations(), 'sheet': flat_sheet(), 'winding_few': winding(3, False), 'winding_many': winding(2, True), 'cheek': cheek()}


# ---------------------------------------------------------------------------
# Rotating machines
# ---------------------------------------------------------------------------

def around(dx: float, dy: float, sectors: int, turn: float = 0) -> float:
    """Where in its sector a pixel lies, 0-1."""
    return ((math.degrees(math.atan2(dy, dx)) + 360 + turn) % 360) * sectors / 360 % 1


def frame_side(p: dict[str, RGBA], seed: str, length: tuple[int, int]) -> Image.Image:
    """The barrel of a machine lying along the columns: two cast rings and the bare core between them."""
    img = plate(p, seed, edge=False)
    a, b = length
    rect(img, a, 0, a, 15, p['1'])
    rect(img, a + 1, 0, a + 1, 15, p['4'])
    rect(img, b - 1, 0, b - 1, 15, p['2'])
    rect(img, b, 0, b, 15, p['5'])
    for x in range(a + 2, b - 1):
        rect(img, x, 0, x, 15, SHEET['bd'[x % 2]])
    for y in (3, 8, 12):  # tie bolts across the core
        rect(img, a + 1, y, b - 1, y, p['1'])
        rect(img, a + 1, y + 1, b - 1, y + 1, p['5'])
    return img


def alternator_faces() -> Look:
    p = TEAL
    side = frame_side(p, 'alternator frame', (4, 11))
    shade_rows(side, '2122222222233444')
    top = turned(frame_side(p, 'alternator top', (4, 11)))
    bed = plate(p, 'alternator bed', edge=False)
    rect(bed, 0, 15, 15, 15, p['5'])
    rect(bed, 0, 13, 15, 13, p['1'])

    def ring(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d > 5.4:
            return p['0' if s > 0.85 else '1' if s > 0.35 else '2' if s > -0.2 else '4' if s > -0.7 else '5']
        return p['6']

    end = full(p['4'])
    disc(end, 8, 8, 9.5, ring)
    for i in range(8):
        angle = math.radians(22.5 + 45 * i)
        dots(end, p['0' if i in (3, 4, 5) else '1'], (int(8 + 6.3 * math.cos(angle)), int(8 + 6.3 * math.sin(angle))))

    def turns(dx: float, dy: float, d: float) -> RGBA:
        s, at = lit(dx, dy), around(dx, dy, 12)
        if d > 3.4:
            return BRIGHT[('h' if at < 0.5 else 'l') if s > 0.2 else ('l' if at < 0.5 else 'm') if s > -0.5 else ('m' if at < 0.5 else 'd')]
        return DARK_IRON['7']

    coils_end = full(BRIGHT['d'])
    disc(coils_end, 8, 8, 6.2, turns)
    coils = windings(vertical=True)
    shade_rows(coils, '2222211223345555', dark=(40, 16, 10, 255))

    def poles(dx: float, dy: float, d: float) -> RGBA:
        """Six poles on a spider: a steel shoe outside, its field coil below, shadow between them."""
        s, at = lit(dx, dy), around(dx, dy, 6, 30)
        if d < 1.6:
            return IRON['1' if s > 0 else '3']
        if not 0.2 < at < 0.86:
            return DARK_IRON['7']
        if d > 2.9:
            return IRON['1' if s > 0.3 else '2' if s > -0.4 else '4']
        return BRIGHT['h' if s > 0.3 else 'l' if s > -0.4 else 'm']

    rotor_end = full(DARK_IRON['7'])
    disc(rotor_end, 8, 8, 4.2, poles)
    rotor = full(IRON['3'])
    for y in range(16):
        rect(rotor, 0, y, 15, y, IRON['3' if y % 3 else '5'])
    rings = full(DARK_IRON['6'])  # two brass rings on an insulating sleeve; columns along z
    for x, key in ((13, 'h'), (15, 'l'), (0, 'h'), (2, 'l')):
        rect(rings, x, 0, x, 15, BRASS[key])
    shade_rows(rings, '2222211122334444')
    rings_end = full(BRASS['m'])
    disc(rings_end, 8, 8, 2.3, lambda dx, dy, d: BRASS['h' if lit(dx, dy) > 0.4 else 'l' if lit(dx, dy) > -0.4 else 'd'])
    return {'frame': side, 'frame_top': top, 'frame_end': end, 'bed': bed, 'coils': coils, 'coils_top': turned(windings(vertical=True)),
            'coils_end': coils_end, 'rotor': rotor, 'rotor_end': rotor_end, 'rings': rings, 'rings_top': turned(rings), 'rings_end': rings_end}


def motor_faces() -> Look:
    p = OXIDE
    # Cooling ribs run along the barrel: a lit and a shaded row each; the plate with the maker's name in the middle.
    body = full(p['3'])
    for y in range(16):
        rect(body, 0, y, 15, y, p['14'[y % 2]])
    rect(body, 4, 0, 4, 15, p['1'])
    rect(body, 11, 0, 11, 15, p['5'])
    shade_rows(body, '2222222222233344')
    rect(body, 6, 6, 9, 8, BRASS['m'])
    rect(body, 6, 6, 9, 6, BRASS['h'])
    dots(body, BRASS['d'], (7, 7), (9, 7), (6, 8), (8, 8))
    top = full(p['3'])
    for x in range(16):
        rect(top, x, 0, x, 15, p['14'[x % 2]])
    rect(top, 0, 4, 15, 4, p['0'])
    rect(top, 0, 11, 15, 11, p['5'])

    def bell(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        return p['0' if s > 0.8 else '1' if s > 0.3 else '2' if s > -0.3 else '4' if s > -0.75 else '5']

    end = full(p['4'])
    disc(end, 8, 8, 9.5, bell)

    def stator(dx: float, dy: float, d: float) -> RGBA:
        s, at = lit(dx, dy), around(dx, dy, 18)
        if d > 3.9:
            return BRIGHT[('h' if at < 0.5 else 'm') if s > -0.1 else ('l' if at < 0.5 else 'd')]
        return DARK_IRON['7']

    coils_end = full(BRIGHT['d'])
    disc(coils_end, 8, 8, 6.2, stator)
    coils = windings(vertical=True)
    shade_rows(coils, '2222211223345555', dark=(40, 16, 10, 255))

    def cage(dx: float, dy: float, d: float) -> RGBA:
        """The squirrel cage: a copper ring that joins the ends of the bars, dark sheet inside it."""
        s, at = lit(dx, dy), around(dx, dy, 10)
        if d > 2.9:
            return BRIGHT['w' if at < 0.35 and s > 0 else 'h' if s > 0.2 else 'l' if s > -0.4 else 'm']
        if d > 1.7:
            return SHEET['c' if s > 0 else 'e']
        return IRON['1' if s > 0 else '3']

    cage_end = full(DARK_IRON['7'])
    disc(cage_end, 8, 8, 4.3, cage)
    cage_side = full(SHEET['d'])
    for y in range(0, 16, 2):
        rect(cage_side, 0, y, 15, y, BRIGHT['l'])

    def blades(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d < 1.5:
            return IRON['1' if s > 0 else '3']
        return (IRON['1'] if s > 0 else IRON['3']) if around(dx, dy, 8) < 0.5 else DARK_IRON['5']

    fan = full(DARK_IRON['5'])
    disc(fan, 8, 8, 4.4, blades)
    rail = plate(DARK_IRON, 'motor rail', edge=False)
    rect(rail, 0, 14, 15, 14, DARK_IRON['1'])
    rect(rail, 0, 15, 15, 15, DARK_IRON['5'])
    box = plate(p, 'motor box', edge=False)
    rect(box, 0, 0, 15, 0, p['1'])
    rect(box, 0, 1, 15, 1, p['3'])
    box_top = full(p['3'])
    bevel(box_top, 5, 5, 10, 10, p)
    dots(box_top, p['0'], (6, 6), (9, 6), (6, 9), (9, 9))
    return {'body': body, 'body_top': top, 'end': end, 'coils': coils, 'coils_end': coils_end, 'cage': cage_side, 'cage_end': cage_end,
            'fan_end': fan, 'rail': rail, 'box': box, 'box_top': box_top}


# ---------------------------------------------------------------------------
# Mercury rectifier
# ---------------------------------------------------------------------------

def rectifier_faces() -> Look:
    glass = full(alpha(GLASS['a'], 34))
    for y in range(16):  # the bulb is columns 4-11, rows 2-11; the arms take columns 1-3 and 12-14
        for x, key, a in ((4, 'b', 120), (11, 'c', 130), (1, 'b', 110), (14, 'c', 120)):
            dots(glass, alpha(GLASS[key], a), (x, y))
    rect(glass, 5, 4, 5, 8, (255, 255, 255, 190))
    dots(glass, (255, 255, 255, 220), (6, 3), (2, 5), (13, 5))
    dots(glass, (255, 255, 255, 120), (6, 9), (10, 5), (9, 4))
    rect(glass, 4, 11, 11, 11, alpha(GLASS['d'], 110))
    glass_top = full(alpha(GLASS['a'], 60))
    disc(glass_top, 8, 4, 4.4, lambda dx, dy, d: alpha(GLASS['w' if lit(dx, dy) > 0.5 else 'b'], 150 if d > 3 else 70))
    lit_glass = full(alpha(VIOLET['b'], 70))
    for y in range(16):
        for x, key, a in ((4, 'a', 140), (11, 'c', 140), (1, 'a', 130), (14, 'c', 130)):
            dots(lit_glass, alpha(VIOLET[key], a), (x, y))
    rect(lit_glass, 5, 4, 5, 8, alpha(VIOLET['w'], 210))
    dots(lit_glass, alpha(VIOLET['w'], 230), (6, 3), (2, 5), (13, 5))
    lit_top = full(alpha(VIOLET['b'], 90))
    disc(lit_top, 8, 4, 4.4, lambda dx, dy, d: alpha(VIOLET['w' if lit(dx, dy) > 0.5 else 'b'], 170 if d > 3 else 110))
    mercury = full(SILVER['l'])
    for x, y, key in ((6, 2, 'w'), (7, 2, 'w'), (5, 3, 'h'), (9, 3, 'm'), (8, 4, 'w'), (10, 5, 'd'), (5, 5, 'm'), (7, 5, 'h'), (4, 14, 'w'), (9, 14, 'm')):
        dots(mercury, SILVER[key], (x, y))
    rect(mercury, 0, 12, 15, 12, SILVER['h'])
    rect(mercury, 0, 13, 15, 13, SILVER['m'])
    # The arc: a bright cathode spot dancing on the mercury, and the violet column that rises from it to the anodes.
    arc = full(BLANK)
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            wide = 0.9 + 0.32 * max(0, 11 - y)
            near = abs(dx) / wide
            if 2 <= y <= 11 and near < 1.6:
                dots(arc, alpha(VIOLET['w' if near < 0.4 else 'a' if near < 0.8 else 'b' if near < 1.2 else 'c'],
                                235 if near < 0.8 else 165 if near < 1.2 else 95), (x, y))
    dots(arc, (255, 255, 255, 255), (7, 11), (8, 11), (7, 10), (8, 10))
    return {'glass': glass, 'glass_top': glass_top, 'glass_running': lit_glass, 'glass_top_running': lit_top, 'mercury': mercury, 'arc': arc}


# ---------------------------------------------------------------------------
# Capacitor bank
# ---------------------------------------------------------------------------

def capacitor_faces() -> Look:
    p = TANK
    # Three flat tins in a rack. From the front each is 4 wide (columns 1-4, 6-9, 11-14); from the side they show one broad wall.
    front = plate(p, 'capacitor front', edge=False)
    for x0 in (1, 6, 11):
        rect(front, x0, 0, x0, 15, p['1'])
        rect(front, x0 + 3, 0, x0 + 3, 15, p['5'])
        rect(front, x0, 5, x0 + 3, 5, p['0'])
        rect(front, x0 + 1, 9, x0 + 2, 10, BRASS['l'])
        dots(front, BRASS['d'], (x0 + 2, 10))
        rect(front, x0, 14, x0 + 3, 14, p['5'])
    side = plate(p, 'capacitor side', edge=False)
    rect(side, 0, 5, 15, 5, p['0'])
    for x in (4, 7, 10):  # pressed ribs that let the oil give off its heat
        rect(side, x, 7, x, 12, p['1'])
        rect(side, x + 1, 7, x + 1, 12, p['5'])
    rect(side, 0, 14, 15, 14, p['5'])
    # A drop of oil weeping under a seam.
    rect(side, 12, 6, 12, 8, mix(p['4'], (70, 50, 20, 255), 0.5))
    lid = plate(p, 'capacitor lid', edge=False)
    for x0 in (1, 6, 11):
        bevel(lid, x0, 3, x0 + 3, 12, {**p, '3': p['2']})
        dots(lid, p['0'], (x0, 3), (x0 + 3, 12))
    rack = plate(DARK_IRON, 'capacitor rack', edge=False)
    rect(rack, 0, 13, 15, 13, DARK_IRON['1'])
    rect(rack, 0, 15, 15, 15, DARK_IRON['5'])
    return {'front': front, 'side': side, 'lid': lid, 'rack': rack}


# ---------------------------------------------------------------------------
# Synchroscope: two lamps between two lines
# ---------------------------------------------------------------------------

GLOW = {
    'ember': pal(w=(255, 190, 110), a=(236, 150, 78), b=(206, 116, 56), c=(168, 88, 44), d=(120, 62, 36)),
    'dim': pal(w=(255, 226, 150), a=(255, 206, 118), b=(246, 178, 86), c=(222, 142, 60), d=(176, 104, 44)),
    'bright': pal(w=(255, 255, 230), a=(255, 244, 190), b=(255, 226, 140), c=(250, 200, 100), d=(222, 160, 70)),
    'full': pal(w=(255, 255, 255), a=(255, 255, 236), b=(255, 248, 204), c=(255, 234, 164), d=(246, 208, 120)),
}


def synchroscope_faces() -> Look:
    panel = paint_slate()
    # On the slate: the diagram a switchman reads, line A and line B with a lamp across them, in white lead.
    ink = (236, 238, 232, 255)
    rect(panel, 2, 13, 13, 13, SLATE['d'])
    for x in (4, 11):
        rect(panel, x, 3, x, 4, ink)
    rect(panel, 6, 3, 9, 3, ink)
    dots(panel, ink, (5, 3), (10, 3))
    for x, y in ((2, 2), (13, 2), (2, 12), (13, 12)):
        dots(panel, BRASS['h'], (x, y))
        dots(panel, BRASS['d'], (x, y + 1))
    base = full(MAHOGANY['b'])
    rect(base, 0, 14, 15, 14, MAHOGANY['w'])
    rect(base, 0, 15, 15, 15, MAHOGANY['d'])
    base_top = boards(MAHOGANY, 'synchroscope', seams=())
    rect(base_top, 0, 4, 15, 4, MAHOGANY['a'])
    rect(base_top, 0, 11, 15, 11, MAHOGANY['d'])
    looks = {'panel': panel, 'base': base, 'base_top': base_top}
    # One bulb, drawn on columns 4-11 like the carbon lamp's and laid on both lamps with explicit UVs.
    looks['bulb'] = bulb_side(GLASS, 56, 130, 220)
    looks['bulb_top'] = bulb_top(GLASS, 70, 130)
    looks['filament'] = paint({'f': GRAPHITE['d'], 'l': GRAPHITE['h']}, HAIRPIN)
    for name, tones in GLOW.items():
        strength = {'ember': 70, 'dim': 110, 'bright': 150, 'full': 200}[name]
        looks[f'bulb_{name}'] = bulb_side(tones, strength, min(255, strength + 50), 240)
        looks[f'bulb_top_{name}'] = bulb_top(tones, strength, min(255, strength + 50))
        looks[f'filament_{name}'] = paint({'f': tones['w'], 'l': tones['c']}, HAIRPIN)
    return looks


def main() -> None:
    for name, img in shared().items():
        save(img, BLOCK / 'grid' / f'{name}.png')
    write_all({'alternator': alternator_faces(), 'induction_motor': motor_faces(), 'mercury_rectifier': rectifier_faces(),
               'capacitor_bank': capacitor_faces(), 'synchroscope': synchroscope_faces()}, 'atlas_grid')


if __name__ == '__main__':
    main()

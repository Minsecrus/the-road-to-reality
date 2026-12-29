#!/usr/bin/env python3
"""Paint the block textures of the synthesis module, one per face or part of the models in synthesis_models.py.

Run:  python scripts/paint_synthesis_machine_textures.py
Writes textures/block/<block>_<face>.png and the previews scripts/_texture_inspect/atlas_synthesis_machines*.png.
The material swatches (textures/block/part/*) come from paint_electric_machine_textures.py.

Faces are projected straight on: on a side face row r shows the height 16 - r, on a top face column = x, row = z.
Round vessels are drawn as columns of one tone, so the facets of the model read as one curved wall.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_electric_group_textures import BRIGHT, DARK_IRON, HEAT, RUSTY_STEEL, SALT, SODA_TIDE, firebricks, lit, plate, rivets
from paint_electric_machine_textures import BLANK, Look, full, sheet_lead, write_all
from paint_geology_textures import blend, noise, ranked
from paint_lime_group_textures import (
    BUFF_JOINT, BUFF_JOINT_LO, BUFF_TONES, FIREBRICK, FIRECLAY, IRON as PLATE, LONG_BOND, brickwork, disc, dots, mix, rect, runs,
)
from paint_m2_textures import pal, stamp
from paint_metals_group_textures import BRASS, LEAD, SOLDER, SOOT
from paint_parts import bevel, shade_columns, shade_rows, turned
from paint_power_group_textures import GREY_WARE, SALT_GLAZE, ware

RGBA = tuple[int, int, int, int]
CURVE = '3221112223334445'


def drum_wall(p: dict[str, RGBA], seed: str, seams: tuple[int, ...] = (), heads: bool = True) -> Image.Image:
    """Upright cylinder of riveted plate; each seam is a lapped edge with its rivet row."""
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16))
    for x, ch in enumerate(CURVE):
        rect(img, x, 0, x, 15, p[ch])
    for _ in range(9):
        x, y, n = rng.randrange(16), rng.randrange(16), rng.randint(2, 4)
        for i in range(n):
            dots(img, p[str(min(6, int(CURVE[x]) + 1))], (x, y + i))
    for y in seams:
        for x, ch in enumerate(CURVE):
            dots(img, p[str(max(0, int(ch) - 1))], (x, y))
            dots(img, p[str(min(7, int(ch) + 2))], (x, y + 1))
        if heads:
            for x in range(2, 16, 4):
                dots(img, p['0' if x < 10 else '1'], (x, y))
    return img


def band_wall(p: dict[str, RGBA], rows: dict[int, int], heads: tuple[int, ...] = ()) -> Image.Image:
    """Hoop or flange edge: rows gives the tone step of each row."""
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x, ch in enumerate(CURVE):
            dots(img, p[str(max(0, min(7, int(ch) + rows.get(y, 0))))], (x, y))
    for y in heads:
        for x in range(2, 16, 4):
            dots(img, p['0' if x < 10 else '1'], (x, y))
    return img


def cover(p: dict[str, RGBA], radius: float, bolts: int = 0, bolt_r: float = 6.4, hole: float = 0, seed: str = 'cover') -> Image.Image:
    """Round plate seen from above."""
    img = plate(p, seed, edge=False)

    def shade(dx: float, dy: float, d: float) -> RGBA | None:
        s = lit(dx, dy)
        if d > radius - 1.1:
            return p['1' if s > 0.3 else '3' if s > -0.4 else '5']
        if hole and d < hole:
            return p['7' if d < hole - 0.8 else '5' if s > 0 else '2']
        return None

    disc(img, 8, 8, radius, shade)
    for i in range(bolts):
        t = 2 * math.pi * (i + 0.5) / bolts
        x, y = int(8 + bolt_r * math.cos(t)), int(8 + bolt_r * math.sin(t))
        dots(img, p['6'], (x + 1, y + 1))
        dots(img, p['0'], (x, y))
    return img


def tint_rows(img: Image.Image, rows: range, color: RGBA, amount) -> None:
    px = img.load()
    for y in rows:
        for x in range(16):
            px[x, y] = mix(px[x, y], color, amount(x, y))


# ---------------------------------------------------------------------------

def gas_producer_faces() -> Look:
    d = DARK_IRON
    side = firebricks()
    tint_rows(side, range(3, 16), SOOT, lambda x, y: max(0, (y - 9) * 0.05))
    front = firebricks()
    px = front.load()
    for y in range(16):
        for x in range(16):
            reach = math.hypot((x - 7.5) * 0.85, y - 9)
            if reach < 8:
                px[x, y] = mix(px[x, y], SOOT, 0.6 * (1 - reach / 9.5))
    rect(front, 5, 14, 10, 15, d['7'])  # ash pit
    rect(front, 5, 13, 10, 13, FIREBRICK['1'])
    back = side.copy()
    rect(back, 4, 4, 11, 11, d['3'])
    rect(back, 4, 4, 11, 4, d['1'])
    rect(back, 4, 5, 4, 11, d['1'])
    rect(back, 11, 5, 11, 11, d['5'])
    rect(back, 5, 11, 11, 11, d['5'])
    top = plate(d, 'producer top')
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12), (7, 1), (7, 13), (1, 7), (13, 7)):
        rivets(top, d, (x, y))
    band = full(d['3'])
    for y, t in ((2, '1'), (4, '1'), (5, '4'), (13, '1'), (14, '4')):
        rect(band, 0, y, 15, y, d[t])
    for y in (4, 13):
        rivets(band, d, (2, y), (6, y), (9, y), (13, y))
    band_top = full(d['2'])
    hopper = full(d['3'])
    rect(hopper, 0, 1, 15, 1, d['2'])
    shade_columns(hopper, '2222111222334444')
    hopper_top = cover(d, 4.6, 6, 3.4, seed='hopper')
    # Door: columns 4-11, rows 6-12; peep plate in the middle, hinge straps from the right.
    door = plate(d, 'producer door', edge=False)
    bevel(door, 4, 6, 11, 12, d, '2')
    rect(door, 6, 9, 9, 10, d['7'])
    rect(door, 5, 8, 10, 8, d['1'])
    for y in (7, 11):
        rect(door, 9, y, 11, y, PLATE['2'])
        dots(door, PLATE['0'], (11, y))
    embers = full(HEAT['o'])
    for y in range(16):
        for x in range(16):
            dots(embers, HEAT['OyoRYoOR'[(x * 3 + y * 5 + x * y) % 8]], (x, y))
    return {'side': side, 'front': front, 'back': back, 'top': top, 'band': band, 'band_top': band_top, 'hopper': hopper,
            'hopper_top': hopper_top, 'door': door, 'embers': embers}


def shift_converter_faces() -> Look:
    d = DARK_IRON
    side = drum_wall(d, 'shift side', (12,))
    flange = band_wall(d, {8: -1, 9: 2, 7: 1, 10: 1}, ())
    for x in range(0, 16, 4):
        for y in (8, 10):
            dots(flange, d['0'], (x + 2, y))
            dots(flange, PLATE['2'], (x + 2, 9))
    flange_top = cover(d, 7.8, 10, 6.6, seed='shift flange')
    head = cover(d, 5.6, 8, 4.4, seed='shift head')
    bottom = plate(d, 'shift bottom')
    # The firebox below has blued and rusted the lowest course.
    tint_rows(side, range(11, 16), (120, 62, 44, 255), lambda x, y: 0.10 + (y - 11) * 0.07)
    port = full(BRASS['m'])
    # Columns 5-10, rows 3-7.
    stamp(port, {**BRASS, 'r': HEAT['r'], 'R': HEAT['R'], 'o': HEAT['o']}, ('dhhhld', 'hRoRrl', 'hoRRrm', 'lRRrrm', 'dllmmd'), 5, 3)
    return {'side': side, 'flange': flange, 'flange_top': flange_top, 'head': head, 'bottom': bottom, 'port': port}


def gas_scrubber_faces() -> Look:
    p = PLATE
    side = drum_wall(p, 'gas_scrubber', (4,))
    px = side.load()
    for dy, line in enumerate(SODA_TIDE):
        for x, ch in enumerate(line):
            if ch != '.':
                px[x, 9 + dy] = mix(px[x, 9 + dy], SALT[ch], 0.92 - 0.03 * x)
    ring = band_wall(p, {0: -1, 1: 1, 7: -1, 8: 1, 14: -1, 15: 2}, (0, 7, 14))
    ring_top = full(p['2'])
    top = cover(p, 7.9, 8, 6.5, seed='scrubber top')

    def packing(dx: float, dy: float, dist: float) -> RGBA:
        x, y = int(dx + 8), int(dy + 8)
        if x % 3 == 0 or y % 3 == 0:  # grate over the coke
            return p['3' if x % 3 == 0 else '4']
        return ((58, 54, 56, 255), (38, 35, 38, 255), (84, 80, 82, 255))[(x * 5 + y * 3) % 3]

    disc(top, 8, 8, 4.6, packing)
    return {'side': side, 'ring': ring, 'ring_top': ring_top, 'top': top}


def stoneware_faces() -> Look:
    glaze = {key: mix(SALT_GLAZE[key], GREY_WARE[key], 0.45) for key in 'abcdesw'}
    acid = pal(a=(206, 168, 60), b=(176, 128, 40), c=(134, 90, 34))
    side = ware(glaze, 'stoneware side', speck=0.05, glint=0.02, mottle=0.35)
    shade_columns(side, CURVE, (52, 42, 36, 255))
    px = side.load()
    for x, n in ((2, 2), (3, 5), (4, 3), (7, 1), (8, 4), (9, 2), (12, 5), (13, 3)):
        for top in (2, 10):  # weeping out of the joint above
            for i in range(n):
                if top + i < 16:
                    px[x, top + i] = mix(px[x, top + i], acid['c' if i == 0 else 'a' if i < n * 0.5 else 'b'], 0.74 - 0.45 * i / n)
    for y in (2, 9):
        for x in range(16):
            px[x, y] = mix(px[x, y], (30, 22, 20, 255), 0.4)
    collar = ware(glaze, 'stoneware collar', speck=0.04, glint=0.03, mottle=0.25)
    shade_columns(collar, CURVE, (52, 42, 36, 255))
    cpx = collar.load()
    for y, light in ((0, True), (1, False), (7, True), (8, None), (9, False), (14, True), (15, False)):
        for x in range(16):
            if light is not None:
                cpx[x, y] = mix(cpx[x, y], (250, 240, 220, 255) if light else (40, 30, 26, 255), 0.3)
    collar_top = ware(glaze, 'stoneware ledge', speck=0.05, glint=0.02, mottle=0.35)
    top = ware(glaze, 'stoneware top', speck=0.05, glint=0.02, mottle=0.3)

    def mouth(dx: float, dy: float, d: float) -> RGBA | None:
        s = lit(dx, dy)
        if d > 6:
            return glaze['w' if s > 0.4 else 'a' if s > -0.2 else 'c']
        if d > 5:
            return glaze['d' if s > 0 else 'b']
        x, y = int(dx + 8), int(dy + 8)  # broken flint packing down the tower
        return ((96, 88, 84, 255), (72, 64, 62, 255), (120, 112, 104, 255), (50, 44, 44, 255))[(x * 3 + y * 7 + x * y) % 4]

    disc(top, 8, 8, 7.4, mouth)
    outlet = ware(glaze, 'stoneware outlet', speck=0.03, glint=0.02, mottle=0.2)
    disc(outlet, 8, 8, 3.3, lambda dx, dy, d: glaze['w' if lit(dx, dy) > 0.3 else 'b' if lit(dx, dy) > -0.4 else 'd'] if d > 2.2
         else (34, 26, 24, 255))
    return {'side': side, 'collar': collar, 'collar_top': collar_top, 'top': top, 'outlet': outlet}


def lead_scrubber_faces() -> Look:
    side = sheet_lead('scrubber lead')
    shade_columns(side, '2211122222333444')
    for y in range(16):  # wiped seam
        for x, key in ((7, 'whl'[y % 3]), (8, 'mmd'[y % 3])):
            dots(side, SOLDER[key], (x, y))
        dots(side, LEAD['d'], (9, y))
    for y in (2, 11):  # lead sags over the rails
        rect(side, 2, y, 13, y, LEAD['h'])
    front = side.copy()
    rect(front, 5, 7, 10, 11, LEAD['l'])
    rect(front, 5, 7, 10, 7, LEAD['h'])
    rect(front, 5, 11, 10, 11, LEAD['d'])
    top = sheet_lead('scrubber top')
    rect(top, 2, 2, 13, 2, LEAD['h'])
    rect(top, 2, 2, 2, 13, LEAD['h'])
    rect(top, 13, 3, 13, 13, LEAD['d'])
    rect(top, 3, 13, 13, 13, LEAD['d'])
    # Charging hatch with the liquor standing below it.
    rect(top, 4, 4, 11, 11, LEAD['m'])
    rect(top, 5, 5, 10, 10, (34, 40, 54, 255))
    rect(top, 5, 8, 10, 10, (58, 84, 98, 255))
    dots(top, (120, 158, 168, 255), (6, 9), (9, 8))
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):
        dots(top, SOLDER['h'], (x, y))
    outlet = sheet_lead('lead outlet')
    disc(outlet, 8, 8, 3.4, lambda dx, dy, d: LEAD['h' if lit(dx, dy) > 0.2 else 'l' if lit(dx, dy) > -0.4 else 'm'] if d > 2.2
         else (26, 28, 38, 255))
    return {'side': side, 'front': front, 'top': top, 'outlet': outlet}


def compressor_faces() -> Look:
    d = DARK_IRON
    base = plate(d, 'compressor base', edge=False)
    rect(base, 0, 14, 15, 14, d['1'])
    rect(base, 0, 15, 15, 15, d['5'])
    for x in (1, 5, 10, 14):
        dots(base, d['0'], (x, 14))
    base_top = plate(d, 'compressor top')
    rivets(base_top, d, (1, 1), (13, 1), (1, 13), (13, 13))
    for x, y in ((5, 9), (6, 9), (6, 10), (9, 13), (10, 13)):  # oil
        dots(base_top, (24, 20, 18, 255), (x, y))
    cylinder = full(PLATE['3'])
    shade_rows(cylinder, '2222222012344555')
    fin = full(d['3'])
    end = full(PLATE['3'])

    def face(dx: float, dy: float, r: float) -> RGBA:
        s = lit(dx, dy)
        if r > 2.6:
            return PLATE['1' if s > 0.3 else '2' if s > -0.3 else '4']
        return BRASS['l' if s > 0 else 'm'] if r < 1.3 else PLATE['3']

    disc(end, 7, 9, 4.4, face)       # south face: columns 4-9, rows 6-11
    for x, y in ((5, 7), (8, 7), (5, 10), (8, 10)):
        dots(end, PLATE['0'], (x, y))
    disc(fin, 7, 9, 5.8, lambda dx, dy, r: d['1' if lit(dx, dy) > 0.35 else '3' if lit(dx, dy) > -0.4 else '5'])
    return {'base': base, 'base_top': base_top, 'cylinder': cylinder, 'cylinder_end': end, 'fin': fin}


def ammonia_converter_faces() -> Look:
    p = PLATE
    side = Image.new('RGBA', (16, 16))
    for x, ch in enumerate(CURVE):
        rect(side, x, 0, x, 15, p[ch])
    # Temper colours climb from straw to blue where the catalyst bed sits (rows 5-12).
    tones = {5: (178, 172, 156, 255), 6: (190, 160, 106, 255), 7: (150, 98, 116, 255), 8: (92, 86, 156, 255), 9: (58, 104, 180, 255),
             10: (92, 86, 156, 255), 11: (150, 98, 116, 255), 12: (190, 160, 106, 255), 13: (178, 172, 156, 255)}
    px = side.load()
    grain = noise(343, 5, 3)
    for y in range(5, 14):
        for x, ch in enumerate(CURVE):
            row = max(5, min(13, y + (1 if grain[y][x] > 0.62 else -1 if grain[y][x] < 0.3 else 0)))
            px[x, y] = mix(mix(tones[row], (16, 14, 26, 255), max(0, int(ch) - 2) * 0.15), p[ch], 0.30)
    flange = band_wall(p, {2: -1, 3: 0, 4: 2, 14: -1, 15: 3})
    for x in range(2, 16, 4):
        dots(flange, p['0'], (x, 3))
        dots(flange, p['6'], (x + 1, 3))
    flange_top = cover(p, 7.9, 0, seed='converter flange')
    head = cover(p, 4.4, 8, 3.2, seed='converter head')
    return {'side': side, 'flange': flange, 'flange_top': flange_top, 'head': head}


def condenser_faces() -> Look:
    d = DARK_IRON
    frame = plate(d, 'condenser frame', edge=False)
    for y, t in ((0, '1'), (1, '4'), (14, '1'), (15, '5')):
        rect(frame, 0, y, 15, y, d[t])
    rivets(frame, d, (1, 0), (7, 0), (13, 0), (1, 14), (7, 14), (13, 14))
    top = plate(d, 'condenser top')
    rivets(top, d, (1, 1), (13, 1), (1, 13), (13, 13))
    bevel(top, 4, 4, 11, 11, d)
    # Copper header let into the lid.
    disc(top, 8, 8, 3, lambda dx, dy, r: BRIGHT['h' if lit(dx, dy) > 0.3 else 'l' if lit(dx, dy) > -0.4 else 'd'] if r > 1.8 else d['7'])
    frost = pal(w=(255, 255, 255), a=(226, 242, 252), b=(180, 212, 236), c=(130, 170, 204))
    tray = full(d['4'])
    rng = Random('condenser tray')
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'a', 'wbbc', 0.6, 3)):
            if 1 <= x <= 14 and 1 <= y <= 14:
                dots(tray, frost[ch], (x, y))
    core = full(d['4'])
    for x, ch in zip(range(5, 11), '223445'):
        rect(core, x, 0, x, 15, d[ch])
    cpx = core.load()
    for y in range(5, 15):
        for x in range(5, 11):
            t = min(0.95, (y - 4) * 0.12)
            if (x * 7 + y * 3) % 5 or y > 11:
                cpx[x, y] = mix(cpx[x, y], frost['wab'[(x + y * 2) % 3]], t)
    return {'frame': frame, 'frame_top': top, 'tray': tray, 'core': core}


def ammonia_burner_faces() -> Look:
    p = PLATE
    # Side: columns are z 1-12, rows 1-15. Air louvres in the lower half.
    side = plate(p, 'burner side', edge=False)
    rect(side, 0, 1, 15, 1, p['1'])
    rect(side, 0, 13, 15, 15, p['5'])
    for x in (2, 12):
        rect(side, x, 1, x, 14, p['1'])
        rect(side, x + 1, 1, x + 1, 14, p['5'])
        for y in (3, 7, 11):
            dots(side, p['0'], (x, y))
    for y in (8, 10, 12):
        rect(side, 5, y, 10, y, p['7'])
        rect(side, 5, y + 1, 10, y + 1, p['1'])
    top = plate(p, 'burner top', edge=False)
    rect(top, 0, 2, 15, 2, p['1'])
    rect(top, 0, 3, 15, 3, p['5'])
    rect(top, 0, 11, 15, 11, p['1'])
    rect(top, 0, 12, 15, 12, p['5'])
    rivets(top, p, (4, 2), (11, 2), (4, 11), (11, 11))

    def end(hole: bool) -> Image.Image:
        img = full(p['3'])

        def shade(dx: float, dy: float, r: float) -> RGBA:
            s = lit(dx, dy)
            if r > 6.6:
                return p['1' if s > 0.3 else '3' if s > -0.4 else '5']
            return p['2' if s > 0.4 else '3' if s > -0.5 else '4']

        disc(img, 8, 8, 11, shade)
        for i in range(8):
            t = 2 * math.pi * (i + 0.5) / 8
            x, y = int(8 + 6.2 * math.cos(t)), int(8 + 6.2 * math.sin(t))
            dots(img, p['6'], (x + 1, y + 1))
            dots(img, p['0'], (x, y))
        if hole:
            rect(img, 4, 4, 11, 11, p['4'])
        return img

    ring = full(p['2'])
    disc(ring, 8, 8, 8, lambda dx, dy, r: p['0' if lit(dx, dy) > 0.6 else '1' if lit(dx, dy) > 0 else '3' if lit(dx, dy) > -0.6 else '5'])
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11), (7, 3), (3, 8), (12, 7), (8, 12)):
        dots(ring, p['0'], (x, y))

    def gauze(hot: bool) -> Image.Image:
        img = full(HEAT['o'] if hot else p['5'])
        cold = ((214, 220, 230, 255), (150, 158, 172, 255), (70, 74, 86, 255))
        for y in range(16):
            for x in range(16):
                wire = (x + y) % 2 == 0
                r = math.hypot(x - 7.5, y - 7.5)
                if hot:
                    key = ('W' if wire else 'O') if r < 1.8 else ('y' if wire else 'o') if r < 3 else ('o' if wire else 'R')
                    dots(img, HEAT[key], (x, y))
                else:
                    dots(img, cold[0 if wire and r < 2 else 1 if wire else 2], (x, y))
        return img

    def pane(body: RGBA) -> Image.Image:
        img = full(body)
        for x, y in ((5, 8), (6, 7), (7, 6), (8, 5), (5, 7), (6, 6), (7, 5)):
            dots(img, (255, 255, 255, 120), (x, y))
        dots(img, (255, 255, 255, 80), (10, 9), (9, 10))
        return img

    return {'side': side, 'body_top': top, 'front': end(True), 'back': end(False), 'window_ring': ring, 'gauze': gauze(False),
            'gauze_running': gauze(True), 'window_glass': pane((196, 218, 224, 46)), 'window_glass_running': pane((255, 206, 130, 56))}


def digester_faces() -> Look:
    p = PLATE
    mud = pal(a=(186, 84, 52), b=(152, 58, 38), c=(112, 40, 30), w=(214, 206, 198))
    side = drum_wall(p, 'bayer side', (5, 10))
    front = drum_wall(p, 'bayer front', (5, 10))
    for img, run in ((side, ((3, 4, 9), (4, 4, 6), (11, 9, 5))), (front, ((3, 4, 7), (12, 5, 9), (13, 6, 5), (2, 9, 4)))):
        px = img.load()
        for x, top, n in run:
            for i in range(n):
                y = top + i
                if y < 15:
                    px[x, y] = mix(px[x, y], mud['c' if i == 0 else 'a' if i % 3 else 'b'], 0.9 - 0.05 * i)
                    if i % 2 and x + 1 < 16:
                        px[x + 1, y] = mix(px[x + 1, y], mud['w'], 0.35)
    dome = cover(p, 7.6, 8, 6.6, seed='bayer dome')
    lap = band_wall(p, {2: -1, 3: 1, 1: -1})
    manhole = cover(p, 4.2, 6, 3, seed='bayer manhole')
    rect(manhole, 4, 7, 11, 8, p['5'])
    return {'side': side, 'front': front, 'dome': dome, 'lap': lap, 'manhole': manhole}


def rotary_kiln_faces() -> Look:
    r = RUSTY_STEEL
    patch = blend((1, noise(351, 4, 5)), (0.6, noise(352, 16, 16)))
    shell = full(r['3'])
    px = shell.load()
    profile = '1111234334455666'  # rows 1-12: the drum from top to bottom
    for y in range(16):
        for x in range(16):
            px[x, y] = r[profile[y]]
            if patch[y][x] > 0.98:
                px[x, y] = mix(px[x, y], (198, 104, 50, 255), 0.5)
            elif patch[y][x] < 0.5:
                px[x, y] = mix(px[x, y], PLATE['4'], 0.35)
    for x in (0, 5, 10, 15):
        for y in range(1, 13):
            dots(shell, r[str(min(7, int(profile[y]) + 2))], (x, y))
        for y in (2, 5, 8, 11):
            dots(shell, r['0'], (max(0, x - 1), y))
    top = full(r['2'])
    tpx = top.load()
    for y in range(16):
        for x in range(16):
            tpx[x, y] = r['1' if x < 6 else '2' if x < 10 else '3']
            if patch[x][y] > 0.98:
                tpx[x, y] = mix(tpx[x, y], (198, 104, 50, 255), 0.5)
    for y in (0, 5, 10, 15):
        rect(top, 0, y, 15, y, r['5'])
        for x in (3, 7, 11):
            dots(top, r['0'], (x, y))

    def end(inside) -> Image.Image:
        """Drum end, centre column 8, row 7: steel rim, brick lining, then the bore."""
        img = full(r['3'])

        def shade(dx: float, dy: float, d: float) -> RGBA:
            s = lit(dx, dy)
            if d > 5.4:
                return r['1' if s > 0.3 else '3' if s > -0.4 else '5']
            if d > 3.4:
                turn = (math.degrees(math.atan2(dy, dx)) + 371) % 45
                return BUFF_JOINT if turn < 9 else FIREBRICK['1' if s > 0.5 else '2' if s > -0.2 else '3']
            return inside(dx, dy, d)

        disc(img, 8, 7, 9, shade)
        return img

    cold = lambda dx, dy, d: (74, 58, 48, 255) if dy > 1.4 else (30, 24, 24, 255) if d < 2.4 else (52, 40, 36, 255)
    hot = lambda dx, dy, d: HEAT['R'] if d > 2.6 else HEAT['o'] if d > 1.6 else HEAT['O']
    white = lambda dx, dy, d: (236, 234, 226, 255) if dy > 0.8 else (40, 32, 32, 255) if d < 2.4 else (64, 50, 44, 255)
    flame = full(BLANK)
    stamp(flame, {key: HEAT[key] for key in 'WYyOo'}, ('..OO..', '.OyyO.', 'oOYYyO', 'OyWWYo', '.OYYO.', '..oO..'), 5, 4)
    tyre = full(PLATE['3'])
    disc(tyre, 8, 7, 10, lambda dx, dy, d: PLATE['1' if lit(dx, dy) > 0.3 else '3' if lit(dx, dy) > -0.4 else '5'])
    tyre_edge = full(PLATE['3'])
    shade_rows(tyre_edge, '0112222223334455')
    gear = full(PLATE['4'])

    def tooth(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d > 6.2 and (math.degrees(math.atan2(dy, dx)) + 360) % 24 < 9:
            return PLATE['6']
        return PLATE['1' if s > 0.3 else '3' if s > -0.4 else '5']

    disc(gear, 8, 7, 10, tooth)
    gear_edge = full(PLATE['3'])
    for y in range(16):  # teeth across the rim, two pixels and a gap
        rect(gear_edge, 0, y, 15, y, PLATE['6' if y % 3 == 2 else '1' if y % 3 == 0 and y < 9 else '3'])
    bed = plate(DARK_IRON, 'kiln bed', edge=False)
    rect(bed, 0, 15, 15, 15, DARK_IRON['3'])
    return {'shell': shell, 'shell_top': top, 'mouth': end(cold), 'mouth_running': end(hot), 'discharge': end(white), 'flame': flame,
            'tyre': tyre, 'tyre_edge': tyre_edge, 'gear': gear, 'gear_edge': gear_edge, 'gear_top': turned(gear_edge), 'bed': bed,
            'bed_top': plate(DARK_IRON, 'kiln bed top')}


def retort_faces() -> Look:
    def cast(seed: str) -> Image.Image:
        img = sheet_lead(seed)
        shade_columns(img, CURVE)
        return img

    pot = cast('retort pot')
    # Fire below: soot licks up the pot (rows 9-15).
    px = pot.load()
    for x in range(16):
        reach = (5, 6, 4, 5, 6, 7, 5, 4, 5, 6, 7, 6, 4, 5, 6, 5)[x]
        for i in range(reach):
            px[x, 15 - i] = mix(px[x, 15 - i], (34, 28, 30, 255), 0.62 - 0.08 * i)
    rim_edge = cast('retort rim')
    rect(rim_edge, 0, 8, 15, 8, LEAD['h'])
    for x in range(1, 16, 3):
        dots(rim_edge, SOLDER['w'], (x, 8))
    lid = cast('retort lid')
    rect(lid, 0, 4, 15, 4, LEAD['h'])
    lid_top = sheet_lead('retort lid top')
    disc(lid_top, 8, 9, 5.6, lambda dx, dy, d: LEAD['h' if lit(dx, dy) > 0.5 else 'l' if lit(dx, dy) > -0.4 else 'm'])
    rim = sheet_lead('retort ledge')
    disc(rim, 8, 9, 7.6, lambda dx, dy, d: LEAD['h' if lit(dx, dy) > 0.2 else 'm'] if d > 6 else LEAD['l'])
    for i in range(10):
        t = 2 * math.pi * i / 10
        dots(rim, SOLDER['w'], (int(8 + 5.9 * math.cos(t)), int(9 + 5.9 * math.sin(t))))
    outlet = sheet_lead('retort outlet')
    disc(outlet, 8, 8, 3.4, lambda dx, dy, d: LEAD['h' if lit(dx, dy) > 0.2 else 'l' if lit(dx, dy) > -0.4 else 'm'] if d > 2.2
         else (26, 28, 38, 255))
    return {'pot': pot, 'rim': rim, 'rim_edge': rim_edge, 'lid': lid, 'lid_top': lid_top, 'outlet': outlet}


def thermite_faces() -> Look:
    f = FIRECLAY
    clay = ranked(blend((1, noise(361, 5, 5)), (0.8, noise(362, 16, 16))), (f['3'][:3], 24), (f['2'][:3], 52), (f['1'][:3], 24))
    pot = clay.copy()
    shade_columns(pot, CURVE, (78, 62, 50, 255), 0.14)
    px = pot.load()
    for x, n in enumerate((4, 5, 4, 3, 4, 5, 6, 5, 4, 3, 4, 5, 4, 3, 4, 5)):  # scorched rim, rows 1-6
        for y in range(1, 1 + n):
            px[x, y] = mix(px[x, y], (44, 28, 24, 255), 0.86 - 0.74 * (y - 1) / n)
    for y in (3, 7, 11):
        for x in range(16):
            px[x, y] = mix(px[x, y], (96, 74, 58, 255), 0.35)
    rim = clay.copy()
    rpx = rim.load()
    for y in range(16):
        for x in range(16):
            rpx[x, y] = mix(rpx[x, y], (54, 34, 28, 255), 0.45 + 0.2 * ((x * 5 + y * 3) % 4 == 0))
    inside = clay.copy()
    ipx = inside.load()
    grain = noise(363, 6, 6)
    for y in range(16):
        for x in range(16):
            ipx[x, y] = mix(ipx[x, y], (30, 20, 20, 255), 0.62 + 0.25 * grain[y][x])
    for x, y in ((6, 6), (9, 9), (7, 10), (10, 6), (5, 9)):  # beads of metal left in the skull
        dots(inside, PLATE['2'], (x, y))
    tap = pot.copy()
    disc(tap, 8, 8, 3.2, lambda dx, dy, d: f['x'] if d > 2 else (52, 32, 26, 255))
    return {'pot': pot, 'rim': rim, 'inside': inside, 'tap_hole': tap}


def ladle_faces() -> Look:
    d = DARK_IRON
    shell = drum_wall(d, 'ladle shell', ())
    for x in (5, 10):  # plate laps
        rect(shell, x, 3, x, 14, d['1' if x == 5 else '2'])
        rect(shell, x + 1, 3, x + 1, 14, d['5' if x == 5 else '6'])
    for x, n in ((7, 8), (8, 11), (9, 5)):  # skull run down from the lip
        for y in range(3, 3 + n):
            dots(shell, (96, 60, 48, 255) if (x + y) % 3 else (150, 92, 60, 255), (x, y))
    belt = band_wall(d, {5: -1, 6: 1, 12: -1, 13: 1}, (5, 12))
    bricks = brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO, LONG_BOND)
    brick = bricks.copy()
    bpx = brick.load()
    for y in range(16):
        for x in range(16):
            bpx[x, y] = mix(bpx[x, y], SOOT, 0.32 if y < 6 else 0.5)
    rim = bricks.copy()
    rect(rim, 2, 2, 13, 2, d['1'])
    rect(rim, 2, 2, 2, 13, d['1'])
    rect(rim, 13, 3, 13, 13, d['4'])
    rect(rim, 3, 13, 13, 13, d['4'])
    lip = full(SOOT)
    for x in range(6, 10):
        dots(lip, FIREBRICK['3'], (x, 14))
        dots(lip, (120, 70, 48, 255), (x, 15))
    trunnion = full(PLATE['3'])
    disc(trunnion, 8, 8.5, 2.6, lambda dx, dy, r: PLATE['0' if lit(dx, dy) > 0.5 else '2' if lit(dx, dy) > -0.3 else '5'])
    melt = full(HEAT['Y'])
    rng = Random('melt')
    for y in range(16):
        for x, ch in enumerate(runs(rng, 'Y', 'WWyO', 0.55, 4)):
            dots(melt, HEAT[ch], (x, y))
    for x, y in ((5, 5), (6, 5), (5, 6), (10, 9), (11, 9), (10, 10), (8, 11)):  # slag islands
        dots(melt, (150, 70, 34, 255), (x, y))
    return {'shell': shell, 'belt': belt, 'brick': brick, 'rim': rim, 'lip': lip, 'trunnion': trunnion, 'melt': melt}


def tube_furnace_faces() -> Look:
    white = {'w': (255, 255, 255, 255), 'a': (243, 247, 250, 255), 'b': (224, 231, 239, 255), 'c': (196, 206, 220, 255),
             'd': (156, 168, 188, 255), 'e': (112, 124, 146, 255)}
    side = brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO, LONG_BOND)
    front = firebricks()
    px = front.load()
    for y in range(4, 16):  # arched fire mouth below the tube, sooted
        for x in range(16):
            if math.hypot(x - 7.5, (y - 16) * 1.05) < 4.4:
                px[x, y] = (26, 20, 20, 255)
            elif math.hypot(x - 7.5, (y - 16) * 1.05) < 7:
                px[x, y] = mix(px[x, y], SOOT, 0.45)
    for a in range(200, 341, 28):
        x, y = 8 + 4.9 * math.cos(math.radians(a)), 16 + 4.9 * math.sin(math.radians(a))
        dots(front, FIREBRICK['1'], (int(x), int(y)))
    top = firebricks()
    for y in (4, 11):
        rect(top, 0, y, 15, y, BUFF_JOINT)
    tube = full(white['b'])
    for y, key in zip(range(5, 11), 'wabbcd'):
        rect(tube, 0, y, 15, y, white[key])
    dots(tube, white['c'], (1, 7), (14, 8))
    tube_top = turned(tube)
    end = full(white['c'])
    disc(end, 8, 8, 3.6, lambda dx, dy, d: white['w' if lit(dx, dy) > 0.2 else 'b' if lit(dx, dy) > -0.4 else 'd'] if d > 1.9
         else (44, 34, 36, 255))
    dots(end, HEAT['r'], (8, 8), (7, 8))
    clamp = plate(DARK_IRON, 'tube clamp', edge=False)
    bevel(clamp, 4, 4, 11, 11, DARK_IRON)
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        dots(clamp, DARK_IRON['0'], (x, y))
    return {'side': side, 'front': front, 'top': top, 'tube': tube, 'tube_top': tube_top, 'tube_end': end, 'clamp': clamp}


def blocks() -> dict[str, Look]:
    return {
        'gas_producer': gas_producer_faces(),
        'shift_converter': shift_converter_faces(),
        'gas_scrubber': gas_scrubber_faces(),
        'stoneware_scrubber': stoneware_faces(),
        'lead_scrubber': lead_scrubber_faces(),
        'gas_compressor': compressor_faces(),
        'ammonia_converter': ammonia_converter_faces(),
        'ammonia_condenser': condenser_faces(),
        'ammonia_burner': ammonia_burner_faces(),
        'bayer_digester': digester_faces(),
        'rotary_kiln': rotary_kiln_faces(),
        'lead_retort': retort_faces(),
        'thermite_pot': thermite_faces(),
        'steel_ladle': ladle_faces(),
        'tube_furnace': tube_furnace_faces(),
    }


if __name__ == '__main__':
    write_all(blocks(), 'atlas_synthesis_machines')

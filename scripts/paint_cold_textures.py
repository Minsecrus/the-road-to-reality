#!/usr/bin/env python3
"""Paint the block textures of the refrigeration module (com.trtr.cold; docs/051).

Run:  python scripts/paint_cold_textures.py
Writes textures/block/<block>_<face>.png and the preview scripts/_texture_inspect/atlas_cold.png.

The machines are riveted iron like the rest of the chemical works; what marks them out is the cold:
bare metal gone pale blue where the rime sits, and the copper of the condenser's water branches. Faces are
projected straight on — on a side face row r shows height 16 - r, on a top face column = x and row = z.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_electric_group_textures import BLACK_IRON, DARK_IRON, plate, rivets
from paint_electric_machine_textures import Look, full, write_all
from paint_lime_group_textures import IRON, disc, dots, mix, rect
from paint_m2_textures import art, pal, stamp
from paint_metals_group_textures import BRASS
from paint_power_group_textures import DARK_OAK, planks
from paint_textures import BLOCK, paint, save

RGBA = tuple[int, int, int, int]

# Rime and chilled metal: the module's own colours.
RIME = pal(w=(252, 255, 255), a=(230, 243, 248), b=(204, 226, 237), c=(172, 202, 219), d=(136, 168, 190), e=(100, 130, 154))
# White vitreous enamel, the finish of every domestic cabinet of the 1920s.
ENAMEL = pal(_0=(255, 255, 255), _1=(246, 248, 250), _2=(234, 238, 243), _3=(220, 226, 233), _4=(198, 206, 216),
             _5=(170, 180, 193), _6=(134, 146, 162), _7=(96, 108, 124))
# Charcoal packed between the boards of an insulated wall.
CHARCOAL = pal(a=(72, 70, 70), b=(54, 52, 53), c=(40, 38, 39), d=(27, 26, 27), e=(16, 15, 16))

CURVE = '3221112223334445'


def drum(p: dict[str, RGBA], seed: str, seams: tuple[int, ...] = ()) -> Image.Image:
    """Upright riveted cylinder: each column one tone, so the model's facets read as a curved wall."""
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16))
    for x, ch in enumerate(CURVE):
        rect(img, x, 0, x, 15, p[ch])
    for _ in range(7):
        x, y, n = rng.randrange(16), rng.randrange(16), rng.randint(2, 4)
        for i in range(n):
            dots(img, p[str(min(6, int(CURVE[x]) + 1))], (x, y + i))
    for y in seams:
        for x, ch in enumerate(CURVE):
            dots(img, p[str(max(0, int(ch) - 1))], (x, y))
            dots(img, p[str(min(7, int(ch) + 2))], (x, y + 1))
        for x in range(2, 16, 4):
            dots(img, p['0' if x < 10 else '1'], (x, y))
    return img


def frosting(img: Image.Image, p: dict[str, RGBA], seed: str, density: float = 0.22) -> None:
    """Speckle of rime creeping over cold metal."""
    rng = Random(seed)
    px = img.load()
    for y in range(16):
        for x in range(16):
            if rng.random() < density:
                px[x, y] = mix(px[x, y], p['abc'[rng.randrange(3)]], 0.55 + 0.35 * rng.random())


def lit(dx: float, dy: float) -> float:
    return -(dx + dy) / ((math.hypot(dx, dy) or 1) * math.sqrt(2))


def wheel(p: dict[str, RGBA], spokes: int = 6) -> Image.Image:
    """Flywheel seen face on: heavy rim, six spokes, hub; the gaps show the machine's dark frame behind."""
    img = Image.new('RGBA', (16, 16), p['6'])

    def shade(dx: float, dy: float, d: float) -> RGBA | None:
        if d > 7.9:
            return None
        if d > 5.6:  # the rim
            return p['1' if lit(dx, dy) > 0.25 else '4' if lit(dx, dy) < -0.3 else '2']
        if d < 2.6:  # the hub
            return p['1' if lit(dx, dy) > 0 else '3']
        near = abs(((math.atan2(dy, dx) * spokes / math.pi) + 1) % 2 - 1)
        return p['2' if near < 0.18 else '4'] if near < 0.34 else p['5']

    disc(img, 8, 8, 8, shade)
    return img


def fins(p: dict[str, RGBA], seed: str) -> Image.Image:
    """Edge-on view of a stack of plate fins on a tube."""
    img = Image.new('RGBA', (16, 16), p['4'])
    rng = Random(seed)
    for y in range(0, 16, 3):
        rect(img, 0, y, 15, y + 1, p['1'])
        rect(img, 0, y + 2, 15, y + 2, p['6'])
        for x in range(16):
            if rng.random() < 0.15:
                dots(img, p['3'], (x, y + 1))
    rect(img, 0, 7, 15, 8, p['5'])  # the tube running through them
    for x in range(1, 16, 5):
        dots(img, p['0'], (x, 7))
    return img


def headers(p: dict[str, RGBA], seed: str) -> Image.Image:
    """Top of the coil: the two header pipes and the bends between them."""
    img = plate(p, seed)
    for z in (5, 10):
        rect(img, 0, z, 15, z + 1, p['2'])
        rect(img, 0, z + 2, 15, z + 2, p['5'])
    for x in (2, 7, 12):
        rect(img, x, 6, x + 1, 11, p['1'])
        rect(img, x + 2, 6, x + 2, 11, p['5'])
    return img


LATCH = art(
    '................', '................', '................', '................',
    '................', '.....dddd.......', '....dmmmmd......', '....dmwwmd......',
    '....dmmmmd......', '.....dddd.......', '................', '................',
    '................', '................', '................', '................')


def cabinet_front() -> Image.Image:
    """Enamelled door: a panelled rebate, the hinge side shaded, a brass latch."""
    img = plate(ENAMEL, 'refrigerator-front', edge=False)
    rect(img, 0, 0, 15, 0, ENAMEL['0'])
    rect(img, 0, 15, 15, 15, ENAMEL['5'])
    rect(img, 15, 0, 15, 15, ENAMEL['4'])
    for x, y in ((2, 2), (2, 13), (13, 2), (13, 13)):
        dots(img, ENAMEL['5'], (x, y))
    rect(img, 2, 2, 2, 13, ENAMEL['5'])
    rect(img, 2, 2, 13, 2, ENAMEL['5'])
    rect(img, 13, 3, 13, 13, ENAMEL['1'])
    rect(img, 3, 13, 13, 13, ENAMEL['1'])
    rect(img, 0, 0, 1, 15, ENAMEL['3'])  # the hinge stile
    stamp(img, {'d': BRASS['d'], 'm': BRASS['m'], 'w': BRASS['h']}, LATCH, 4, 2)
    return img


def cabinet_side() -> Image.Image:
    img = plate(ENAMEL, 'refrigerator-side', edge=False)
    rect(img, 0, 0, 15, 0, ENAMEL['0'])
    rect(img, 0, 15, 15, 15, ENAMEL['5'])
    for y in (4, 11):
        rect(img, 1, y, 14, y, ENAMEL['4'])
        rect(img, 1, y + 1, 14, y + 1, ENAMEL['1'])
    return img


def cabinet_top() -> Image.Image:
    img = plate(ENAMEL, 'refrigerator-top', edge=False)
    rect(img, 0, 0, 15, 0, ENAMEL['1'])
    rect(img, 0, 0, 0, 15, ENAMEL['1'])
    rect(img, 15, 0, 15, 15, ENAMEL['4'])
    rect(img, 0, 15, 15, 15, ENAMEL['4'])
    frosting(img, RIME, 'refrigerator-top-rime', 0.12)
    return img


def tank_side() -> Image.Image:
    """Brine tank: riveted plate with a lagged band round the middle."""
    img = plate(DARK_IRON, 'ice-plant-side')
    rect(img, 0, 3, 15, 9, DARK_OAK['c'])
    for y in (3, 9):
        rect(img, 0, y, 15, y, DARK_OAK['e'])
    for x in range(0, 16, 4):
        rect(img, x, 4, x, 8, DARK_OAK['b'])
    rivets(img, DARK_IRON, *[(x, 1) for x in range(2, 15, 4)], *[(x, 12) for x in range(2, 15, 4)])
    frosting(img, RIME, 'ice-plant-rime', 0.10)
    return img


def tank_top() -> Image.Image:
    """Lid of a can: a plate with a lifting ring."""
    img = plate(BLACK_IRON, 'ice-plant-lid')

    def ring(dx: float, dy: float, d: float) -> RGBA | None:
        return BRASS['m' if lit(dx, dy) < 0 else 'h'] if 2.6 < d < 4.0 else None

    disc(img, 8, 8, 4.2, ring)
    frosting(img, RIME, 'ice-plant-lid-rime', 0.25)
    return img


def can_ice() -> Image.Image:
    """A can frozen through: clear ice with the frame of the mould round it."""
    img = Image.new('RGBA', (16, 16), RIME['b'])
    rng = Random('ice-cake')
    for y in range(16):
        for x in range(16):
            near = min(2, (abs(x - 7.5) + abs(y - 7.5)) / 4)
            tone = 'wab'[int(near)] if rng.random() < 0.75 else 'abc'[rng.randrange(3)]
            dots(img, RIME[tone], (x, y))
    rect(img, 0, 0, 15, 0, BLACK_IRON['1'])
    rect(img, 0, 0, 0, 15, BLACK_IRON['1'])
    rect(img, 15, 0, 15, 15, BLACK_IRON['4'])
    rect(img, 0, 15, 15, 15, BLACK_IRON['4'])
    for i in range(3, 14, 4):
        dots(img, RIME['w'], (i, i), (15 - i, i))
    return img


def machine_side() -> Image.Image:
    img = plate(DARK_IRON, 'compressor-side')
    rect(img, 0, 5, 15, 5, DARK_IRON['1'])
    rect(img, 0, 6, 15, 6, DARK_IRON['5'])
    rivets(img, DARK_IRON, *[(x, 2) for x in range(2, 15, 4)], *[(x, 9) for x in range(2, 15, 4)],
           *[(x, 13) for x in range(2, 15, 4)])
    return img


def machine_top() -> Image.Image:
    """Crankcase cover: a plate with an oil cup and an inspection lid."""
    img = plate(DARK_IRON, 'compressor-top')
    rect(img, 4, 4, 11, 11, DARK_IRON['2'])
    rect(img, 4, 4, 11, 4, DARK_IRON['1'])
    rect(img, 4, 11, 11, 11, DARK_IRON['5'])
    rivets(img, DARK_IRON, (3, 3), (12, 3), (3, 12), (12, 12))

    def cup(dx: float, dy: float, d: float) -> RGBA | None:
        return BRASS['h' if lit(dx, dy) > 0 else 'd'] if d < 2.2 else None

    disc(img, 8, 8, 2.1, cup)
    return img


def machine_front() -> Image.Image:
    """The cylinder head's cover plate, bolted round the edge."""
    img = plate(DARK_IRON, 'compressor-front')

    def face(dx: float, dy: float, d: float) -> RGBA | None:
        if d > 6.6:
            return None
        if d > 6.0:
            return DARK_IRON['6']
        return DARK_IRON['1' if lit(dx, dy) > 0.3 else '4' if lit(dx, dy) < -0.3 else '3']

    disc(img, 8, 8, 6.8, face)
    for angle in range(0, 360, 45):
        x = 8 + 5.6 * math.cos(math.radians(angle))
        y = 8 + 5.6 * math.sin(math.radians(angle))
        dots(img, DARK_IRON['0'], (int(x), int(y)))
    return img


def shell() -> Image.Image:
    return drum(DARK_IRON, 'condenser-shell', seams=(4, 10))


def head() -> Image.Image:
    img = drum(BLACK_IRON, 'condenser-head')
    for x in range(2, 16, 4):
        dots(img, DARK_IRON['0'], (x, 0), (x, 14))
    return img


def shell_top() -> Image.Image:
    img = plate(DARK_IRON, 'condenser-top')

    def cover(dx: float, dy: float, d: float) -> RGBA | None:
        if d > 6.2:
            return None
        return DARK_IRON['1' if lit(dx, dy) > 0.3 else '5' if lit(dx, dy) < -0.3 else '3']

    disc(img, 8, 8, 6.4, cover)
    for angle in range(0, 360, 60):
        x = 8 + 5.2 * math.cos(math.radians(angle))
        y = 8 + 5.2 * math.sin(math.radians(angle))
        dots(img, DARK_IRON['0'], (int(x), int(y)))
    return img


def valve_body() -> Image.Image:
    """Cast body: a turned barrel with a flange at each end and frost below the throttle."""
    img = drum(DARK_IRON, 'valve-body', seams=(2, 12))
    rect(img, 0, 6, 15, 6, DARK_IRON['5'])
    rect(img, 0, 7, 15, 7, DARK_IRON['1'])
    frosting(img, RIME, 'valve-frost', 0.16)
    for x, ch in enumerate(CURVE):
        dots(img, DARK_IRON[str(max(0, int(ch) - 1))], (x, 0))
    return img


def line() -> Image.Image:
    """The line itself: a bright drawn tube, a little rime along it."""
    img = Image.new('RGBA', (16, 16), IRON['3'])
    for y in range(16):
        rect(img, 0, y, 15, y, IRON['3'])
    for x in range(16):
        dots(img, IRON['1'], (x, 1), (x, 2))
        dots(img, IRON['2'], (x, 3), (x, 4))
        dots(img, IRON['4'], (x, 6))
        dots(img, IRON['5'], (x, 7))
    for x in range(1, 16, 3):
        dots(img, RIME['b'], (x, 2), (x + 1, 5))
    rect(img, 0, 8, 15, 15, IRON['2'])  # the flange region the collars sample
    for x in range(0, 16, 2):
        dots(img, IRON['0'], (x, 9))
        dots(img, IRON['5'], (x + 1, 14))
    return img


def panel_side() -> Image.Image:
    """Double boarding with the charcoal packing showing between the two skins."""
    img = planks(DARK_OAK, 8, 'insulating-panel')
    rng = Random('packing')
    rect(img, 0, 6, 15, 9, CHARCOAL['c'])
    for x in range(16):
        for y in range(6, 10):
            dots(img, CHARCOAL['abcd'[rng.randrange(4)]], (x, y))
    rect(img, 0, 5, 15, 5, DARK_OAK['e'])   # the lower edge of the outer board, in shade
    rect(img, 0, 10, 15, 10, DARK_OAK['a'])  # the lit top edge of the inner board
    for x in range(1, 16, 5):                # the nails that hold the two skins together
        dots(img, DARK_OAK['f'], (x, 3), (x + 2, 12))
    return img


def panel_top() -> Image.Image:
    img = planks(DARK_OAK, 8, 'insulating-panel-top', vertical=True)
    for x in (4, 11):
        rect(img, x, 0, x, 15, DARK_OAK['e'])
        rect(img, x + 1, 0, x + 1, 15, DARK_OAK['a'])
    return img


def rime(seed: str, depth: int = 5) -> Image.Image:
    """A see-through skin of rime: a crust along the top edge with icicles hanging off it."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    rng = Random(seed)
    for x in range(16):
        run = depth - rng.randrange(3)
        for y in range(run):
            tone = 'wab'[min(2, y)] if rng.random() < 0.7 else 'abc'[rng.randrange(3)]
            dots(img, RIME[tone], (x, y))
        if rng.random() < 0.45:
            for y in range(run, run + rng.randint(1, 4)):
                dots(img, RIME['bcd'[min(2, y - run)]], (x, y % 16))
    for _ in range(14):  # a few flecks further down the face
        dots(img, RIME['abc'[rng.randrange(3)]], (rng.randrange(16), rng.randint(depth + 2, 15)))
    return img


def blocks() -> dict[str, Look]:
    chilled_fin = fins(DARK_IRON, 'coil-fin')
    frosting(chilled_fin, RIME, 'coil-fin-rime', 0.12)
    return {
        'ammonia_compressor': {'side': machine_side(), 'top': machine_top(), 'front': machine_front(), 'wheel': wheel(DARK_IRON)},
        'refrigerant_condenser': {'shell': shell(), 'head': head(), 'top': shell_top()},
        'expansion_valve': {'body': valve_body()},
        'evaporator_coil': {'fin': chilled_fin, 'top': headers(IRON, 'coil-top'), 'rime': rime('coil-rime', 6)},
        'refrigerator': {'front': cabinet_front(), 'side': cabinet_side(), 'top': cabinet_top(), 'rime': rime('cabinet-rime', 4)},
        'ice_plant': {'side': tank_side(), 'top': tank_top(), 'ice': can_ice()},
        'insulating_panel': {'top': panel_top()},
    }


def main() -> None:
    write_all(blocks(), 'atlas_cold')
    # Two sheets whose name carries no face: the line and the panel's side.
    for name, img in (('refrigerant_line', line()), ('insulating_panel', panel_side())):
        save(img, BLOCK / f'{name}.png')
        print(f'wrote {name}.png')


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
"""Paint the textures of the settlers, environment and mineworks modules.

Run:  python scripts/paint_settlement_group_textures.py
Writes every texture listed in scripts/texture_requests/settlers.md,
environment.md and mineworks.md under src/main/resources/assets/trtr/textures/
and labelled preview sheets at scripts/_texture_inspect/atlas_settlement_group*.png.

The block models carry no explicit UVs, so a box shows the pixels under its own
coordinates (vanilla BlockElement.uvsByFace). Layouts that follow from that:
  * flag cloth shows columns 0-6 from the north and 9-15 from the south, rows
    1-6, so the mark is painted once in each of those windows;
  * the safety lamp shows columns 5-10, rows 7-15 on its sides and rows 5-10 on
    its lid; its carrying ring shows columns 7-8, rows 5-6;
  * the bird cage shows columns 4-11, rows 5-15 (rows 4-11 on its lid);
  * the outer sides of the windlass posts show columns 6-9, rows 0-11, which
    are also the middle of the drum;
  * the wheelbarrow wheel shows columns 0-3 and 12-15, rows 11-15 on its sides
    and columns 6-9 on its tread.
The settler skin is the vanilla 64x64 wide-armed player layout (PlayerModel).
"""

from __future__ import annotations

import math
import random
import re
from collections.abc import Callable

from PIL import Image, ImageDraw, ImageFont

from paint_life_textures import (
    CANDLE, CLOTH, DOME, EARTH, LOW, PEELED, WITHE, clip, heap, item, outline, pile, ramp, speckle, straw_hat,
)
from paint_m2_textures import (
    BRICK_TONES, COPPER, FIRE, FIRED_CLAY, MORTAR, MORTAR_DARK, RAW_CLAY, ROPE, SLAB, SPLIT_WOOD,
    Palette, art, atlas, over, paint_bricks, pal, stamp,
)
from paint_power_group_textures import (
    BRASS, DARK_OAK, IRON, LYE_WOOD, OAK, PALE_OAK, WET_OAK, dots, mix, per_pixel, planks, polar, riveted,
)
from paint_textures import BLOCK, CLEAR, ITEM, PREVIEW, ROOT, STONE, TEX, WOOD, paint, save

RGBA = tuple[int, int, int, int]
ENTITY = TEX / "entity"
REQUESTS = [ROOT / "scripts" / "texture_requests" / f"{name}.md" for name in ("settlers", "environment", "mineworks")]

# Block textures whose models are cutout and whose backgrounds are meant to be see-through.
CUTOUT = {
    "caged_bird", "caged_bird_dead", "safety_lamp", "safety_lamp_lit", "safety_lamp_gas", "safety_lamp_cap",
    "safety_lamp_blue", "spent_torch", "sump_gauge", "wooden_rail", "wooden_rail_corner",
}


def blend(img: Image.Image, target: RGBA, amount: Callable[[int, int], float]) -> Image.Image:
    """Mix every pixel towards target by amount(x, y) in 0..1."""
    px = img.load()
    return per_pixel(lambda x, y: mix(px[x, y], target, amount(x, y)))


# ---------------------------------------------------------------------------
# Settlers: items
# ---------------------------------------------------------------------------

TAG = {**SPLIT_WOOD, "y": ROPE["a"], "Y": ROPE["b"], "w": ROPE["c"], "o": SPLIT_WOOD["a"]}


def work_tag() -> Image.Image:
    return item(
        TAG,
        "................",
        "...y.....yY.....",
        "...YY...yY......",
        "....yY.yY.......",
        ".....aYYwpq.....",
        "....aapYwpqr....",
        "....apkkkpqr....",
        "....appaapqr....",
        "....aDDDDDqr....",
        "....apaaapqr....",
        "....aDDDDpqr....",
        "....apaappqr....",
        "....aDDDDDqr....",
        "....apaaapqr....",
        "....qqrrrrrb....",
        "................",
    )


def charge_sheet() -> Image.Image:
    return item(
        {**SPLIT_WOOD, **pal(c=(50, 44, 42), C=(120, 98, 74))},
        "................",
        ".aaaaaaaaaaaaq..",
        ".apppapppppppqr.",
        ".apccpcpccpcpqr.",
        ".appppppppppppr.",
        ".apcpccpcpccpqr.",
        ".appppppppppppr.",
        ".appppppcccpppr.",
        ".apccpppcpcppqr.",
        ".apppppcpppcppr.",
        ".apcpcpcpppcppr.",
        ".apppppcpcpcpqr.",
        ".apccpcpcCcpcpr.",
        ".aqpppcccccccqr.",
        "..rrrrrrrrrrrr..",
        "................",
    )


COIN = (
    "..hhhh..",
    ".hhlllm.",
    "hhlmmllm",
    "hlmkkhlm",
    "hlmkkhlm",
    "hllhhllm",
    ".mllllmd",
    "..mmmd..",
)


def coin() -> Image.Image:
    return pile(COPPER, (COIN, 7, 1), (COIN, 1, 3), (COIN, 6, 7))


# Four round cavities (#) gated onto one shallow runner (+).
COIN_CAVITY = (
    "....++....",
    ".##.++.##.",
    "####++####",
    "####++####",
    ".##.++.##.",
    "....++....",
    ".##.++.##.",
    "####++####",
    "####++####",
    ".##.++.##.",
)


def paint_coin_mold(clay: Palette) -> Image.Image:
    img = paint(clay, SLAB)
    px = img.load()
    cells = {(x + 3, y + 3): ch for y, row in enumerate(COIN_CAVITY) for x, ch in enumerate(row) if ch != "."}
    for (x, y), ch in cells.items():
        if ch == "+":
            px[x, y] = clay["d" if x == 7 else "c"]
        else:
            lip = (x - 1, y) not in cells or (x, y - 1) not in cells
            px[x, y] = clay["X" if lip else "x"]
    for x, y in cells:
        for q in ((x + 1, y), (x, y + 1)):
            if q not in cells and px[q] == clay["b"]:
                px[q] = clay["a"]
    return img


# Flag cloths: 1 lit, 2 face, 3 shade, 4 hem.
FLAGS: dict[str, Palette] = {
    "storage": pal(_1=(222, 178, 104), _2=(200, 154, 82), _3=(174, 130, 66), _4=(128, 92, 46)),
    "gather": pal(_1=(158, 202, 92), _2=(130, 176, 74), _3=(106, 148, 60), _4=(72, 106, 44)),
    "field": pal(_1=(255, 236, 146), _2=(242, 214, 108), _3=(220, 186, 82), _4=(170, 134, 50)),
    "forest": pal(_1=(70, 118, 68), _2=(52, 96, 54), _3=(40, 78, 46), _4=(26, 54, 34)),
    "heap": pal(_1=(100, 98, 102), _2=(80, 78, 82), _3=(64, 62, 67), _4=(42, 41, 45)),
}
MARK = pal(
    D=(70, 42, 24), B=(134, 88, 48), L=(236, 206, 140),
    c=(250, 232, 178), d=(94, 60, 30),
    a=(134, 76, 24), A=(186, 116, 36), b=(98, 94, 34),
    l=(176, 220, 120), m=(126, 180, 84), t=(206, 158, 98),
    r=(214, 72, 22), o=(246, 134, 34), y=(255, 206, 84), Y=(255, 244, 176),
)
MARKS_7 = {
    "storage": (".......", "DDDDDDD", "DBBBBBD", "DDDLDDD", "DBBLBBD", "DBBBBBD", "DDDDDDD"),
    "gather": ("..ddd..", ".d...d.", ".d...d.", "ccccccc", "dcdcdcd", ".cdcdc.", ".ddddd."),
    "field": ("...a...", ".a.A.a.", "..aAa..", ".a.A.a.", "..aAa..", "...b...", "...b..."),
    "forest": ("...l...", "..llm..", ".llmmm.", "..lmm..", ".llmmm.", "lllmmmm", "...t..."),
    "heap": ("...r...", "..rr...", "..roor.", ".rooyr.", ".royyor", ".royYor", "..ryyr."),
}
# Five pixels wide: one mark fills the 7x6 window a flag face samples.
MARKS_5 = {
    "storage": ("DDDDD", "DBBBD", "DDLDD", "DBBBD", "DDDDD"),
    "gather": (".ddd.", "d...d", "ccccc", "dcdcd", ".ddd."),
    "field": ("..a..", "a.A.a", ".aAa.", "a.A.a", ".aAa.", "..b.."),
    "forest": ("..l..", ".llm.", ".lmm.", "llmmm", "..t.."),
    "heap": ("..r..", ".ror.", "rooyr", "royYr", ".ryr."),
}

FLAG_ITEM = art(
    "................",
    "..HL............",
    "..HL11111111112.",
    "..LM31222222221.",
    "..HL3222222222..",
    "..HL322222222...",
    "..HM32222222....",
    "..HL322222222...",
    "..LL3222222223..",
    "..HL33222222233.",
    "..HM44444444444.",
    "..HL............",
    "..HL............",
    "..HM............",
    "..LM............",
    "................",
)


def flag_item(kind: str) -> Image.Image:
    img = paint({**WOOD, **FLAGS[kind]}, FLAG_ITEM)
    clip(img, MARK, MARKS_7[kind], 5, 3)
    return outline(img)


# ---------------------------------------------------------------------------
# Settlers: blocks
# ---------------------------------------------------------------------------

def flag_block(kind: str) -> Image.Image:
    """Coarse tabby cloth; the mark sits in both windows the thin cloth box samples."""
    cloth, rng = FLAGS[kind], random.Random(f"{kind}_flag")

    def tone(x: int, y: int) -> RGBA:
        key = "2" if (x + y) % 2 else "1" if rng.random() < 0.35 else "2"
        if y % 2 and rng.random() < 0.3:
            key = "3"
        if x in (6, 7, 8, 9):  # against the pole
            key = "3"
        if y in (6, 7, 8):  # lower hem
            key = "4" if y == 6 else "3"
        return cloth[key]

    img = per_pixel(tone)
    for x0 in (1, 10):
        stamp(img, MARK, MARKS_5[kind], x0, 1)
    return img


def flag_pole() -> Image.Image:
    """Peeled log. Every pair of columns a pole can show runs light to dark."""
    rng = random.Random("flag_pole")
    columns = "acbabcbacbabcbac"
    runs = {x: [(rng.randrange(16), rng.randint(2, 5)) for _ in range(2)] for x in range(16)}

    def tone(x: int, y: int) -> RGBA:
        key = columns[x]
        if any((y - start) % 16 < length for start, length in runs[x]):
            key = {"a": "b", "b": "c", "c": "d"}[key]
        return PEELED[key]

    return per_pixel(tone)


OLD_OAK = {key: mix(OAK[key], LYE_WOOD[key], 0.35) for key in "abcdef"}


def market_stall_counter() -> Image.Image:
    img = planks(OLD_OAK, 8, "market_stall_counter", shift=3)
    # One butt joint per board, nailed on both sides.
    spots = {"e": tuple((5, y) for y in range(5, 12)) + tuple((12, y % 16) for y in range(13, 20)),
             "f": ((5, 11), (12, 3))}
    img = dots(img, OLD_OAK, spots)
    return riveted(img, IRON, ((3, 7), (7, 7), (10, 0), (14, 0)))


AWNING_RED = pal(_1=(200, 72, 58), _2=(176, 52, 44), _3=(150, 40, 36), _4=(120, 30, 30))


def market_stall_awning() -> Image.Image:
    rng = random.Random("market_stall_awning")

    def tone(x: int, y: int) -> RGBA:
        stripe = AWNING_RED if x % 8 < 4 else CLOTH
        key = "1" if (x + y) % 2 and rng.random() < 0.45 else "2"
        if x % 4 == 3:
            key = "3" if y % 2 else "2"
        elif rng.random() < 0.12:
            key = "3"
        return stripe[key]

    return per_pixel(tone)


# ---------------------------------------------------------------------------
# Environment
# ---------------------------------------------------------------------------

SCALE = (226, 218, 200, 255)
DAMP = (44, 36, 36, 255)


def pond_side() -> Image.Image:
    """Brick wall with a lime tide mark two thirds of the way up and a damp foot below it."""
    bricks = paint_bricks()
    px, rng = bricks.load(), random.Random("pond_side")
    mortar = {MORTAR, MORTAR_DARK}
    tide = [5, 5, 4, 4, 5, 5, 5, 6, 6, 5, 5, 4, 5, 5, 6, 6]

    def tone(x: int, y: int) -> RGBA:
        base, below = px[x, y], y - tide[x]
        if base in mortar:
            if below == 0:
                return mix(base, SCALE, 0.85)
            return mix(base, SCALE, 0.5 - 0.09 * below) if 0 < below <= 5 else base
        if below == 0:
            return mix(base, SCALE, 0.55 if rng.random() < 0.75 else 0.3)
        return mix(base, DAMP, 0.2) if below > 0 else base

    return per_pixel(tone)


def pond_bottom() -> Image.Image:
    """Bricks laid flat in basket weave, dark with damp."""
    rng = random.Random("pond_bottom")
    joint = mix(MORTAR_DARK, DAMP, 0.55)
    shades = {name: [mix(c, DAMP, 0.42) for c in tones] for name, tones in BRICK_TONES.items()}
    names = {(i, j): rng.choice(("red", "red", "dark", "warm")) for i in range(4) for j in range(4)}

    def tone(x: int, y: int) -> RGBA:
        upright = (x // 8 + y // 8) % 2
        along, across = (y % 8, x % 4) if upright else (x % 8, y % 4)
        if across == 3 or along == 7:
            return joint
        hi, face, lo = shades[names[x // 4, y // 8 + 2] if upright else names[x // 8, y // 4]]
        if across == 0:
            return hi if along < 5 else face
        if across == 2:
            return lo if along else face
        return lo if rng.random() < 0.15 else face

    return per_pixel(tone)


def pond_top(liquid: Image.Image) -> Image.Image:
    """Two-pixel brick rim, mitred corners, shadow of the rim on the liquid."""
    img = liquid.copy()
    px = img.load()
    tones = [BRICK_TONES[name] for name in ("red", "warm", "red", "dark")]
    for y in range(16):
        for x in range(16):
            ring = min(x, y, 15 - x, 15 - y)
            if ring > 1:
                if ring == 2 and (x == 2 or y == 2):
                    px[x, y] = mix(px[x, y], DAMP, 0.45)
                continue
            flat = y in (0, 1, 14, 15) and not (x in (0, 1, 14, 15) and ring == min(x, 15 - x) and ring != min(y, 15 - y))
            along = x if flat else y
            hi, face, lo = tones[(along // 4 + (0 if flat else 1)) % 4]
            if along % 4 == 3:
                px[x, y] = MORTAR_DARK
            elif flat:
                px[x, y] = hi if y in (0, 14) else face if y == 1 else lo
            else:
                px[x, y] = hi if x in (0, 14) else face if x == 1 else lo
    return img


MILK = {**pal(_1=(232, 238, 234), _2=(212, 222, 219), _3=(194, 207, 206), _4=(174, 190, 192)),
        "w": (255, 255, 252, 255), "W": (232, 230, 220, 255), "s": (146, 164, 170, 255)}
MILK_MAP = art(
    "3333333333333333",
    "3333333333333333",
    "3332233333223333",
    "3322112333322333",
    "3333223ww3333333",
    "332233wwWs332233",
    "3322333ss3221123",
    "3333322333332233",
    "3ww3221122333333",
    "3wWs3322333ww333",
    "33ss333333wwWs33",
    "33332233333ss333",
    "3322112233333223",
    "3333223ww3322333",
    "33333333s3333333",
    "3333333333333333",
)
MUD = pal(_1=(140, 129, 108), _2=(118, 108, 91), _3=(100, 91, 78), _4=(82, 75, 66),
          a=(206, 194, 164), b=(186, 173, 144), c=(158, 146, 120))
MUD_MAP = art(
    "3333333333333333",
    "3333333333333333",
    "3333223333344333",
    "3322112233333333",
    "3333223333322333",
    "3443333332211233",
    "3333333333322333",
    "3333322334433333",
    "3322112233333333",
    "3333223333333223",
    "3333333443322113",
    "33c33333333ccc33",
    "33bccc33cccbbcc3",
    "33abbbccbbbaabb3",
    "33aababbaabaaba3",
    "3333333333333333",
)


def lumps(seed: str, count: int, spread: tuple[float, float], squash: float = 1.0) -> list[list[tuple[int, float, float]]]:
    """Wrapping cell pattern: grid[y][x] = (lump id, lean towards the light -1..1, distance to the seam)."""
    rng = random.Random(seed)
    cell = 16 / count
    seeds = [((i + 0.5 + rng.uniform(-0.38, 0.38)) * cell, (j + 0.5 + rng.uniform(-0.38, 0.38)) * cell, rng.uniform(*spread))
             for j in range(count) for i in range(count)]
    grid = []
    for y in range(16):
        row = []
        for x in range(16):
            near = []
            for n, (cx, cy, size) in enumerate(seeds):
                dx = (x + 0.5 - cx + 8) % 16 - 8
                dy = ((y + 0.5 - cy + 8) % 16 - 8) * squash
                near.append((math.hypot(dx, dy) - size, n, dx, dy, size))
            near.sort()
            d1, n, dx, dy, size = near[0]
            row.append((n, -(dx + dy) / (cell * 0.75), near[1][0] - d1))
        grid.append(row)
    return grid


CAKE = pal(_1=(192, 187, 146), _2=(170, 165, 124), _3=(148, 143, 107), _4=(124, 119, 90), _5=(98, 94, 73),
           p=(112, 108, 88), q=(92, 88, 74), r=(76, 73, 63), y=(236, 216, 74), Y=(200, 176, 52))


def sulfide_waste() -> Image.Image:
    grid, rng = lumps("sulfide_waste/3", 4, (0.0, 1.0)), random.Random("sulfide_waste")
    damp = {5, 14}

    def tone(x: int, y: int) -> RGBA:
        n, lean, seam = grid[y][x]
        v = 2.4 - 1.5 * lean + rng.uniform(-0.55, 0.55)
        if seam < 0.55:
            v += 1.5
        if n in damp:
            return CAKE["pqr"[max(0, min(2, int(v - 1)))]]
        return CAKE[str(max(1, min(5, round(v))))]

    img = per_pixel(tone)
    return dots(img, CAKE, {"y": ((3, 2), (11, 5), (6, 9), (14, 12), (2, 13), (9, 14)), "Y": ((4, 2), (11, 6), (7, 9), (1, 7), (9, 1))})


SLAG_BRICK = pal(s=(112, 128, 154), a=(82, 88, 102), b=(58, 61, 71), c=(47, 49, 57), d=(35, 36, 43), p=(20, 20, 24),
                 j=(150, 147, 140), J=(124, 121, 116))


def slag_bricks() -> Image.Image:
    rng = random.Random("slag_bricks")

    def tone(x: int, y: int) -> RGBA:
        course, row = divmod(y, 4)
        at = (x + (4 if course % 2 else 0)) % 8
        if row == 3 or at == 7:
            return SLAG_BRICK["J" if rng.random() < 0.3 else "j"]
        if row == 0:
            return SLAG_BRICK["a" if at < 6 else "b"]
        if row == 1:
            return SLAG_BRICK["a" if at == 0 else "c" if rng.random() < 0.3 else "b"]
        return SLAG_BRICK["c" if at == 0 else "d"]

    img = per_pixel(tone)
    return dots(img, SLAG_BRICK, {
        "s": ((1, 0), (2, 0), (2, 1), (10, 0), (6, 4), (7, 4), (13, 4), (3, 8), (4, 8), (4, 9), (11, 8), (5, 12), (14, 12), (13, 12)),
        "p": ((4, 1), (13, 1), (11, 2), (1, 5), (9, 6), (6, 9), (13, 10), (1, 13), (8, 14)),
    })


def slag_paving() -> Image.Image:
    grid, rng = lumps("slag_paving", 6, (0.0, 0.8), squash=1.25), random.Random("slag_paving")
    dark = ramp((104, 106, 114), (78, 79, 87), (60, 60, 67), (42, 42, 48))
    grey = ramp((164, 158, 148), (136, 130, 121), (112, 107, 99), (80, 76, 71))
    rust = ramp((118, 108, 102), (94, 84, 80), (74, 66, 63), (50, 45, 44))
    kinds = [rng.choice((dark, dark, dark, grey, rust)) for _ in range(36)]

    def tone(x: int, y: int) -> RGBA:
        n, lean, seam = grid[y][x]
        v = 2.4 - 1.3 * lean + (0.9 if seam < 0.5 and lean < 0 else 0) + rng.uniform(-0.3, 0.3)
        return kinds[n][str(max(1, min(4, round(v))))]

    return per_pixel(tone)


GROUND_SLAG = ramp((168, 172, 180), (138, 141, 149), (110, 112, 120), (84, 85, 93), (60, 61, 68))
IRON_RED = ramp((186, 66, 46), (156, 46, 35), (126, 33, 28), (97, 24, 22), (68, 17, 17))


def ground_slag() -> Image.Image:
    glint, pit = (222, 230, 240, 255), (44, 44, 50, 255)
    return outline(speckle(heap(GROUND_SLAG, LOW, 0.5, "ground_slag"), (6, 9, glint), (4, 12, glint), (9, 10, glint), (12, 12, glint),
                           (7, 11, pit), (10, 12, pit), (5, 10, pit)))


def iron_red_pigment() -> Image.Image:
    return outline(heap(IRON_RED, DOME, 0.34, "iron_red_pigment"))


# ---------------------------------------------------------------------------
# Mineworks: ventilation furnace and fan
# ---------------------------------------------------------------------------

BRICKWORK = {
    "h": BRICK_TONES["warm"][0], "f": BRICK_TONES["warm"][1], "l": BRICK_TONES["warm"][2],
    "b": BRICK_TONES["dark"][1], "B": BRICK_TONES["dark"][2], "z": MORTAR_DARK, "Z": (52, 38, 33, 255),
    **pal(K=(18, 14, 14), J=(30, 25, 24), i=(116, 110, 106), I=(80, 75, 72), g=(56, 51, 50)),
}
VENT_ARCH = art(
    "................",
    "....zzzzzzzz....",
    "...zhfzhhzhfz...",
    "..zhfzfllfzfhz..",
    "..zfzKKKKKKzfz..",
    "..zzKKKKKKKKzz..",
    "..zhKKKKKKKKhz..",
    "..zfKKKKKKKKfz..",
    "..zlKKKKKKKKlz..",
    "..zzKKKKKKKKzz..",
    "..zhKKKKKKKKhz..",
    "..zfKJgKKgJKfz..",
    "..zlgiIgIiIglz..",
    "..zzIiiIiIiIzz..",
    "..zhfflzhfflhz..",
    "..zzzzzzzzzzzz..",
)
VENT_FIRE = art(
    "................",
    "................",
    "................",
    "................",
    ".....cccrcc.....",
    "....ccrcrRrc....",
    "....crRrRoRr....",
    "....rRoRoORr....",
    "....RoOooOoR....",
    "....oOyOyOoR....",
    "....oOyyyOOo....",
    "....oyYYYyOo....",
    "....RocOyRcR....",
    "....cRrcRorc....",
    "................",
    "................",
)
def ventilation_furnace(alight: bool) -> Image.Image:
    img = over(paint_bricks(), BRICKWORK, VENT_ARCH)
    if alight:
        img = over(img, FIRE, VENT_FIRE)
        img = dots(img, FIRE, {"G": ((3, 7), (12, 7), (3, 11), (12, 11)), "g": ((3, 8), (12, 8), (3, 10), (12, 10), (3, 12), (12, 12))})
    return img


def ventilation_furnace_top() -> Image.Image:
    """Brick top; soot fades outwards from a square flue."""
    soot = (26, 22, 22, 255)
    bricks = blend(paint_bricks(), soot, lambda x, y: {5: 0.78, 4: 0.6, 3: 0.34, 2: 0.14}.get(min(x, y, 15 - x, 15 - y), 0.0))
    return over(bricks, BRICKWORK, art(
        "", "", "", "",
        "....zzzzzzzz....",
        "....zKKKKKKz....",
        "....zKKKKKKz....",
        "....zKKKKKKz....",
        "....zKKKKKKz....",
        "....zKKKKKJz....",
        "....zKKKJJgz....",
        "....zzzzzzzz....",
        "", "", "", "",
    ))


# Upper right quarter of the fan, columns 8-13, rows 2-7; the other blades are quarter turns of it.
FAN_BLADE = (
    "..aab.",
    ".abbbc",
    ".abbce",
    ".bbce.",
    "abce..",
    ".e....",
)


def mine_fan_front() -> Image.Image:
    iron = pal(K=(24, 19, 17), J=(38, 30, 26), h=(150, 152, 158), m=(78, 68, 62), d=(46, 38, 36))

    def tone(x: int, y: int) -> RGBA:
        ring = min(x, y, 15 - x, 15 - y)
        if ring == 0:
            return OAK["a" if y == 0 or x == 0 else "d"]
        if ring == 1:
            return OAK["b" if x == 1 or y == 1 else "c"]
        dx, dy, r, _ = polar(x, y)
        if r > 6.6:
            return OAK["d" if dx + dy < 0 else "e"]
        return iron["J" if r > 5.8 else "K"]

    img = per_pixel(tone)
    px = img.load()
    for j, row in enumerate(FAN_BLADE):
        for i, ch in enumerate(row):
            dx, dy = i + 0.5, j - 5.5
            for _ in range(4):
                if ch != ".":
                    px[int(7.5 + dx), int(7.5 + dy)] = PALE_OAK[ch]
                dx, dy = -dy, dx
    stamp(img, iron, (".mm.", "mhmd", "mmdd", ".dd."), 6, 6)
    return img


def mine_fan_side() -> Image.Image:
    boards = planks(OAK, 4, "mine_fan_side", vertical=True, shift=1)
    batten = art(
        "", "", "", "", "",
        "eeeeeeeeeeeeeeee",
        "aaaaaabaaaaaaaba",
        "bbcbbbbbbccbbbbb",
        "bbbbccbbbbbbbccb",
        "dcddddddcddddddd",
        "ffffffffffffffff",
        "", "", "", "", "",
    )
    img = over(boards, OAK, batten)
    return riveted(img, IRON, ((1, 1), (14, 1), (1, 13), (14, 13), (3, 7), (12, 7)))


TAR = pal(a=(74, 66, 62), b=(52, 45, 43), c=(38, 32, 31), d=(24, 20, 20))


def brattice() -> Image.Image:
    """Upright rough boards, every joint covered by a strip of tarred canvas."""
    boards = planks(DARK_OAK, 8, "brattice", vertical=True, shift=1)
    lift = {DARK_OAK[k]: mix(DARK_OAK[k], OAK[k], 0.45) for k in "abcdef"}
    boards = per_pixel(lambda x, y: lift[boards.getpixel((x, y))])
    rng = random.Random("brattice")
    px = boards.load()
    for x0 in (5, 13):
        for y in range(16):
            for i, key in enumerate("abcd"):
                if i < 3 and rng.random() < 0.22:
                    key = chr(ord(key) + 1)
                px[(x0 + i) % 16, y] = TAR[key]
    return riveted(boards, IRON, ((6, 2), (6, 10), (14, 6), (14, 14)))


# ---------------------------------------------------------------------------
# Mineworks: bird, lamps, torch, gauge
# ---------------------------------------------------------------------------

BIRD = {
    "1": WITHE["1"], "2": WITHE["2"], "3": WITHE["3"], "4": WITHE["4"],
    **pal(Y=(255, 232, 92), y=(246, 200, 48), o=(206, 148, 28), e=(26, 20, 18), b=(238, 128, 40), p=(150, 106, 62), P=(104, 72, 42)),
}
CAGE = art(
    "", "", "", "",
    "....12121213....",
    "....21111113....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....1.2..2.3....",
    "....23333334....",
)


def caged_bird(alive: bool) -> Image.Image:
    img = paint(BIRD, CAGE)
    clip(img, BIRD, ("pppPPP",), 5, 11)
    if alive:
        clip(img, BIRD, ("..YY..", "..YYeb", ".yYYY.", "yyyYo.", "oyyo.."), 5, 6)
    else:
        clip(img, BIRD, (".b.b..", "yYYYYe", "oyyyyb"), 5, 12)
    return img


LAMP = {**BRASS, **pal(w=(206, 120, 70), v=(150, 80, 48), u=(104, 56, 36), n=(24, 18, 17), N=(38, 27, 24),
                       O=(255, 150, 40), y=(255, 214, 96), Y=(255, 246, 190), r=(206, 78, 24),
                       c=(188, 222, 255), C=(122, 176, 244), b=(64, 118, 236), B=(36, 70, 190))}
LAMP_BODY = art(
    "", "", "", "", "",
    ".....BGqqGg.....",
    ".....GgGggq.....",
    ".....BBGGGg.....",
    ".....Gggggq.....",
    ".....wnunun.....",
    ".....vununu.....",
    ".....wnunun.....",
    ".....vununu.....",
    ".....wnunun.....",
    ".....BGGGgq.....",
    ".....ggqqqq.....",
)
# Light inside the gauze, columns 6-9, rows 9-13; '.' keeps the dark gauze.
LAMP_LIGHT = {
    "safety_lamp": ("....", "....", "....", "....", "...."),
    "safety_lamp_lit": ("....", "....", "....", ".Or.", ".yO."),
    "safety_lamp_gas": ("....", "....", ".cC.", "CyOC", "CYOC"),
    "safety_lamp_cap": ("CcCb", "ccCC", "cCCC", "CcOC", "CyOb"),
    "safety_lamp_blue": (".Cb.", ".Cb.", ".cb.", ".cC.", ".cC."),
}


def safety_lamp(state: str) -> Image.Image:
    img = paint({**LAMP, "B": BRASS["B"]}, LAMP_BODY)
    clip(img, LAMP, LAMP_LIGHT[state], 6, 9)
    if state == "safety_lamp_cap":  # threads stay visible in front of the glow
        img = dots(img, {"m": mix(LAMP["C"], LAMP["v"], 0.4)}, {"m": ((7, 9), (9, 10), (6, 11), (8, 11))})
    return img


def spent_torch() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    shades = {**WOOD, **pal(a=(86, 82, 82), b=(48, 45, 46), c=(30, 28, 29), d=(18, 17, 18), s=(70, 48, 30), S=(46, 31, 21))}
    clip(img, shades, ("ab", "cd", "bd", "sS", "LM", "LM", "MM", "LD", "LM", "MD"), 7, 6)
    return img


def sump_gauge() -> Image.Image:
    """Whitewashed staff on columns 6-9: a tick every second row, long ones every eighth."""
    white = ("fffffb", "f2efe6", "e6e1d4", "c9c2b2")
    wet = ("a39a84", "8d8570", "7a7260", "5f584a")
    soaked = ("5e5444", "4f4639", "42392f", "322b24")
    img = Image.new("RGBA", (16, 16), CLEAR)
    for y in range(16):
        base = white if y < 11 else wet if y == 11 else soaked
        for i in range(4):
            rgb = base[i]
            if y % 2 and y < 12 and i >= (0 if y % 8 == 3 else 2):
                rgb = "1c1a1c" if y < 11 else "26221f"
            elif y % 2 and y >= 12 and i >= 2:
                rgb = "1a1613"
            img.putpixel((6 + i, y), (*bytes.fromhex(rgb), 255))
    return img


# ---------------------------------------------------------------------------
# Mineworks: rails
# ---------------------------------------------------------------------------

RAIL = {**{key: DARK_OAK[key] for key in "bcdef"}, "a": mix(DARK_OAK["a"], OAK["b"], 0.2),
        "H": PALE_OAK["a"], "L": PALE_OAK["b"], "M": PALE_OAK["d"], "D": PALE_OAK["e"]}
WOODEN_RAIL = art(
    "..HM........HM..",
    ".bLDaabababbHDb.",
    ".dHDeededdeeLDe.",
    "..LM........HM..",
    "..HM........HM..",
    ".aHDbababaabLDc.",
    ".eLDdeededdeHDe.",
    "..HM........HM..",
    "..HM........LM..",
    ".bHDabbaabbaHDb.",
    ".dHDeddeeddeHDe.",
    "..LM........HM..",
    "..HM........HM..",
    ".aHDababbabaLDc.",
    ".eLDeeddedeeHDe.",
    "..HM........HM..",
)


def wooden_rail_corner() -> Image.Image:
    """South-to-east bend about the bottom right corner: short straight timbers on radial sleepers."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    outer = ((3.0, 16.0), (3.0, 11.6), (6.3, 6.3), (11.6, 3.0), (16.0, 3.0))
    inner = ((13.0, 16.0), (13.0, 14.4), (14.4, 13.0), (16.0, 13.0))
    for y in range(16):
        for x in range(16):
            cx, cy = x + 0.5, y + 0.5
            r, angle = math.hypot(16 - cx, 16 - cy), math.degrees(math.atan2(16 - cy, 16 - cx))
            for mid in (10.0, 33.0, 57.0, 80.0):
                off = r * math.sin(math.radians(angle - mid))
                if abs(off) < 1.0 and 4.6 < r < 15.4:
                    px[x, y] = RAIL["b" if off > 0 else "d"]
            for line in (outer, inner):
                for (x0, y0), (x1, y1) in zip(line, line[1:]):
                    ux, uy, length = x1 - x0, y1 - y0, math.hypot(x1 - x0, y1 - y0)
                    along = ((cx - x0) * ux + (cy - y0) * uy) / length
                    side = ((cx - x0) * uy - (cy - y0) * ux) / length  # positive on the inside of the bend
                    if -0.4 <= along <= length + 0.4 and abs(side) < 1.0:
                        px[x, y] = RAIL["M" if side < 0 else "H"]
    for x, y in ((3, 11), (6, 6), (11, 3)):  # joints between the timbers
        px[x, y] = RAIL["D"]
    return img


# ---------------------------------------------------------------------------
# Mineworks: windlass, chute, barrow, waste rock
# ---------------------------------------------------------------------------

def windlass() -> Image.Image:
    """Posts on the outer columns, drum between them with a coil of rope either side of the axle iron."""
    rng = random.Random("windlass")
    drum = "abbccdbaabb"
    post = {0: "a", 1: "c", 14: "a", 15: "c", 6: "a", 7: "b", 8: "b", 9: "c"}

    def tone(x: int, y: int) -> RGBA:
        if y < 11 and (2 <= x <= 5 or 10 <= x <= 13):
            # Turns of rope two pixels wide, laid tight, twisting down the drum.
            left = x % 2 == 0
            key = ("a" if (y + x // 2) % 2 else "b") if left else ("b" if (y + x // 2) % 2 else "c")
            return ROPE["d" if y in (4, 5) and not left else chr(ord(key) + (y in (4, 5)))]
        key = post[x] if x in post and y < 12 else drum[y] if y < 11 else "dbcbd"[y - 11]
        if rng.random() < 0.18:
            key = chr(ord(key) + 1)
        return OAK[key]

    crank = art(
        "",
        "......HLM.......",
        "......LJD.......",
        "......MDLL......",
        "........MD......",
        "", "", "", "", "", "", "", "", "", "", "",
    )
    return over(per_pixel(tone), IRON, crank)


CHUTE = {key: mix(OLD_OAK[key], WET_OAK[key], 0.35) for key in "abcdef"}
CHUTE_WEAR = {"p": (222, 202, 166, 255), "P": (196, 170, 128, 255), "i": (150, 150, 154, 255)}


def ore_chute() -> Image.Image:
    """Boards along the slope; ore has polished pale scratches down the middle."""
    img = planks(CHUTE, 4, "ore_chute", vertical=True, shift=2)
    px = img.load()
    for x0 in (0, 1, 14, 15):  # side boards, seen on edge from above
        for y in range(16):
            px[x0, y] = CHUTE["a" if x0 in (0, 14) else "d"]
    rng = random.Random("ore_chute/2")
    for x, y, length in ((3, 1, 5), (4, 9, 4), (7, 4, 6), (8, 11, 5), (6, 13, 5), (11, 0, 4), (12, 7, 6), (10, 5, 3), (8, 1, 2)):
        for i in range(length):
            key = "P" if i in (0, length - 1) else "i" if rng.random() < 0.15 else "p"
            px[x, (y + i) % 16] = CHUTE_WEAR[key]
    return riveted(img, IRON, ((0, 3), (0, 11), (15, 3), (15, 11)))


BARROW = {**OAK, **{k: IRON[k] for k in "HLMDJ"}, "K": (24, 17, 13, 255),
          "w": DARK_OAK["a"], "W": DARK_OAK["c"], "v": DARK_OAK["d"], "V": DARK_OAK["e"]}
WHEELBARROW = art(
    "dddcddWwwVddcddd",
    "cccccdWwwVdccccc",
    "fffffeVVVVefffff",
    "bHHLLLWwwVLLLMMb",
    "bLffffeeeeffffDb",
    "bLaaabaaaabaaaDb",
    "bHHLLLLLLLLLLMDb",
    "bLaabaaaaabaaaDb",
    "bLbbcccbbbbbccDb",
    "bLffefffffeeffDb",
    "bLaaaaabaaaaaaDb",
    "VwwWwwwwwwwwVwwW",
    "wbKWWWwwwWWWwbKW",
    "wKHWVVVVVVVVwKHW",
    "wKbWLLWwwWLMwKbW",
    "VWWVffWwwVffVWWV",
)
# Each letter is one stone, dots are the fines packed between them; the map wraps.
WASTE_ROCK = art(
    "AAAA.BBBBB..CCCA",
    "AAAAxBBBBBBxCCCC",
    "AAAA.BBBBBB.CCCC",
    ".AA.D.BBBB.E.CC.",
    "F.xDDD.x..EEE.xF",
    "FF.DDDD.GG.EEE.F",
    "FF.DDDD.GGG.E.FF",
    "F.H.DD.GGGGGx.FF",
    ".HHHx.IGGGGG.J..",
    "HHHHH.II.GG.JJJx",
    "HHHHH.IIIx.JJJJJ",
    ".HHH.K.II.LJJJJ.",
    "M.x.KKK..LLL.J.M",
    "MM.KKKKK.LLLL.xM",
    "MM.KKKKKxLLLL.NN",
    "Ax..KKK.B.LL..N.",
)


def waste_rock() -> Image.Image:
    """Tightly packed grey stones of mixed size with earthy fines in the joints."""
    warm = {str(i): STONE[key] for i, key in enumerate("ston", 1)}
    cool = ramp((172, 174, 176), (142, 144, 147), (112, 114, 118), (84, 85, 89))
    dark = ramp((146, 140, 130), (118, 113, 104), (94, 89, 81), (70, 66, 59))
    kinds = {**dict.fromkeys("AGKN", warm), **dict.fromkeys("CDJM", cool), **dict.fromkeys("BEFHIL", dark)}
    rng = random.Random("waste_rock")

    def tone(x: int, y: int) -> RGBA:
        stone = WASTE_ROCK[y][x]
        if stone in ".x":  # a grain of earth, or the dark hollow under a stone
            return EARTH["2" if stone == "x" else "4" if WASTE_ROCK[y - 1][x] not in ".x" else "3"]
        same = lambda dx, dy: WASTE_ROCK[(y + dy) % 16][(x + dx) % 16] == stone
        step = 2 - (not same(0, -1)) - (not same(-1, 0) and same(0, 1)) + (not same(0, 1)) + (not same(1, 0))
        if step == 2 and rng.random() < 0.25:
            step = 3
        return kinds[stone][str(max(1, min(4, step)))]

    return per_pixel(tone)


# ---------------------------------------------------------------------------
# Mineworks: items
# ---------------------------------------------------------------------------

def copper_gauze() -> Image.Image:
    """Square of woven wire; the top right corner curls over and shows its underside."""
    wire = {**COPPER, **pal(h=(255, 178, 122), l=(226, 128, 74), m=(178, 88, 48), o=(52, 26, 18))}
    img = Image.new("RGBA", (16, 16), CLEAR)
    for y in range(2, 14):
        for x in range(2, 14):
            if x - y > 6:
                continue
            across, down = y % 2 == 0, x % 2 == 0
            key = ("h" if (x + y) % 4 == 0 else "m") if across and down else "l" if across else "m" if down else "o"
            if x == 13 or y == 13:
                key = "m" if key in "hl" else "d"
            img.putpixel((x, y), wire[key])
    clip(img, wire, ("oh.....", "olh....", "omlh...", "omllh..", "odmllh.", "oddmmlh", "ooooooo"), 7, 2)
    return outline(img)


def candle_cap() -> Image.Image:
    img = straw_hat()
    wax = {**CANDLE, "m": EARTH["2"], "M": EARTH["3"], "D": EARTH["4"], "W": CANDLE["w"]}
    stub = pile(wax, ((".r.", "roo", "oYo", ".W.", "124", "134", "124", "mMD"), 11, 1))
    img.alpha_composite(stub)
    clip(img, wax, ("mmMMD", "mMMDD"), 10, 9)
    return img


# ---------------------------------------------------------------------------
# Settler skin
# ---------------------------------------------------------------------------

# Near-grey on purpose: the renderer multiplies the whole skin by the settler's dye colour.
SKIN = pal(
    s=(246, 241, 236), S=(230, 224, 218), t=(208, 202, 196), T=(184, 178, 173),  # skin
    h=(136, 131, 127), H=(116, 111, 108), j=(97, 93, 91), J=(80, 77, 75),  # hair
    w=(255, 255, 255), e=(46, 44, 46), n=(200, 192, 186), m=(140, 132, 128),  # eyes, nose, mouth
    _1=(226, 226, 226), _2=(209, 209, 209), _3=(193, 193, 193), _4=(172, 172, 172),  # tunic
    q=(126, 125, 126), Q=(108, 107, 108),  # darker cuffs and hem
    b=(92, 89, 88), B=(72, 70, 69), l=(150, 146, 142),  # rope belt, lace
    _5=(172, 171, 172), _6=(158, 157, 158), _7=(142, 141, 142), _8=(124, 123, 124),  # trousers
    x=(94, 91, 90), X=(78, 75, 74), z=(62, 60, 59),  # shoes
)

Faces = dict[str, tuple[int, int, int, int]]


def box_faces(u: int, v: int, w: int, h: int, d: int) -> Faces:
    """Vanilla ModelPart.Cube unwrap at texOffs(u, v): face -> (x, y, width, height)."""
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }


# Base layer of PlayerModel.createMesh(NONE, slim=false); the second layer stays transparent.
PARTS: dict[str, Faces] = {
    "head": box_faces(0, 0, 8, 8, 8),
    "body": box_faces(16, 16, 8, 12, 4),
    "right_arm": box_faces(40, 16, 4, 12, 4),
    "left_arm": box_faces(32, 48, 4, 12, 4),
    "right_leg": box_faces(0, 16, 4, 12, 4),
    "left_leg": box_faces(16, 48, 4, 12, 4),
}

HEAD = {
    "top": ("HhhhhhHj", "hhHhhHhH", "hHhhhhHH", "hhhHhhhH", "HhhhHhhj", "hHhhhhHH", "hhhhHhHj", "HhhHhhhH"),
    "bottom": ("TTTTTTTT",) * 2 + ("TttttttT",) * 5 + ("TTTTTTTT",),
    "front": (
        "HhhhhhHj",
        "hhHhhhHH",
        "HsssssSj",
        "smmssmmS",
        "SwesSewt",
        "ssSnnSSt",
        "SSsmmStt",
        "tSSSSttT",
    ),
    # Read left to right as seen from outside: the face is at the right edge of "right".
    "right": (
        "jHhhhHhh",
        "HhhHhhhH",
        "jHhhhhHh",
        "JjHhhHSs",
        "JjHHtssS",
        "JjHtTtSs",
        "JjttttSS",
        "TTTttttt",
    ),
    "back": (
        "HhhhHhhj",
        "hHhhhhHH",
        "HhhHhhHj",
        "hHhhhHhj",
        "HHhhHHHj",
        "jHHhHHjJ",
        "jjHjHjjJ",
        "TtttttTT",
    ),
}
HEAD["left"] = tuple(row[::-1] for row in HEAD["right"])

BODY = {
    "top": ("23tttt32", "23tTTt32", "23tTTt32", "23tttt32"),
    "bottom": ("77777777",) * 4,
    "front": (
        "12qssq23",
        "122qtq33",
        "1222l233",
        "12232q33",
        "1222l323",
        "12222333",
        "12322233",
        "22232334",
        "bbbBbbBB",
        "1223Bb34",
        "2322b334",
        "qqqqqqQQ",
    ),
    "back": (
        "12222223",
        "12322233",
        "12222323",
        "12232233",
        "12222233",
        "13222323",
        "12223233",
        "22322334",
        "bbBbbbBB",
        "12322334",
        "22223334",
        "qqqqqqQQ",
    ),
    "right": ("2333", "2323", "2333", "3233", "2333", "2334", "3233", "3334", "bBbB", "3334", "3344", "qqQQ"),
}
BODY["left"] = BODY["right"]

ARM = {
    "top": ("1112", "1122", "1222", "2223"),
    "bottom": ("tttT", "tTTT", "tTTT", "TTTT"),
    "front": ("1223", "1223", "1233", "1223", "1323", "1223", "2233", "2234", "qqqQ", "sSSt", "sSSt", "StSt"),
    "side": ("1222", "1223", "1223", "1323", "1223", "1223", "1232", "2234", "qqqQ", "SSSt", "SSSt", "SSSt"),
}
LEG = {
    "top": ("6666",) * 4,
    "bottom": ("zzzz",) * 4,
    "front": ("7777", "5667", "5667", "5677", "5667", "5667", "5767", "6667", "6778", "Xxxz", "xxXz", "XXzz"),
    "side": ("7778", "6667", "6677", "6667", "6767", "6667", "6677", "6677", "7788", "xXXz", "xxXz", "XXzz"),
}


def settler_skin() -> Image.Image:
    img = Image.new("RGBA", (64, 64), CLEAR)
    px = img.load()
    maps = {
        "head": HEAD, "body": BODY,
        **{part: {**ARM, "right": ARM["side"], "left": ARM["side"], "back": ARM["side"]} for part in ("right_arm", "left_arm")},
        **{part: {**LEG, "right": LEG["side"], "left": LEG["side"], "back": LEG["side"]} for part in ("right_leg", "left_leg")},
    }
    for part, faces in PARTS.items():
        for face, (x0, y0, w, h) in faces.items():
            rows = maps[part][face]
            if len(rows) != h or any(len(row) != w for row in rows):
                raise ValueError(f"settler {part}.{face} is not {w}x{h}")
            for dy, row in enumerate(rows):
                for dx, key in enumerate(row):
                    px[x0 + dx, y0 + dy] = SKIN[key]
    return img


def settler_sheet(skin: Image.Image) -> Image.Image:
    """Skin at 6x with its UV boxes named, then the assembled figure under a few in-game tints."""
    scale, pad = 6, 16
    sheet = Image.new("RGBA", (64 * scale + 5 * 116 + 3 * pad, 64 * scale + 2 * pad + 18), (36, 34, 32, 255))
    draw = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype(r"C:\Windows\Fonts\consola.ttf", 11)
    except OSError:
        font = ImageFont.load_default()
    draw.rectangle((pad, pad, pad + 64 * scale - 1, pad + 64 * scale - 1), fill=(84, 84, 84, 255))
    sheet.alpha_composite(skin.resize((64 * scale,) * 2, Image.Resampling.NEAREST), (pad, pad))
    draw.text((pad, pad + 64 * scale + 4), "entity/settler 64x64, player layout, wide arms", fill=(220, 214, 200, 255), font=font)

    def view(face: str) -> Image.Image:
        figure = Image.new("RGBA", (16, 32), CLEAR)
        flip = face == "back"
        for part, (x, y) in {"head": (4, 0), "body": (4, 8), "right_arm": (0, 8), "left_arm": (12, 8), "right_leg": (4, 20), "left_leg": (8, 20)}.items():
            u, v, w, h = PARTS[part][face]
            figure.alpha_composite(skin.crop((u, v, u + w, v + h)), (16 - x - w if flip else x, y))
        return figure

    for i, (label, tint) in enumerate((("untinted", 0xFFFFFF), ("c9a27a", 0xC9A27A), ("7f8f6a", 0x7F8F6A), ("6f8fa8", 0x6F8FA8), ("trader b8433a", 0xB8433A))):
        rgb = tint.to_bytes(3, "big")
        for j, face in enumerate(("front", "back")):
            figure = view(face)
            figure = Image.merge("RGBA", [band.point(lambda c, t=t: c * t // 255) for band, t in zip(figure.split(), (*rgb, 255))])
            sheet.alpha_composite(figure.resize((96, 192), Image.Resampling.NEAREST), (64 * scale + 2 * pad + i * 116, pad + j * 196))
        draw.text((64 * scale + 2 * pad + i * 116, pad + 64 * scale + 10), label, fill=(220, 214, 200, 255), font=font)
    return sheet


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_items() -> dict[str, Image.Image]:
    return {
        "work_tag": work_tag(),
        "charge_sheet": charge_sheet(),
        "coin": coin(),
        "raw_coin_mold": paint_coin_mold(RAW_CLAY),
        "coin_mold": paint_coin_mold(FIRED_CLAY),
        **{f"{kind}_flag": flag_item(kind) for kind in FLAGS},
        "ground_slag": ground_slag(),
        "iron_red_pigment": iron_red_pigment(),
        "copper_gauze": copper_gauze(),
        "candle_cap": candle_cap(),
    }


def build_settler_blocks() -> dict[str, Image.Image]:
    return {
        "flag_pole": flag_pole(),
        **{f"{kind}_flag": flag_block(kind) for kind in FLAGS},
        "market_stall_counter": market_stall_counter(),
        "market_stall_awning": market_stall_awning(),
    }


def build_environment_blocks() -> dict[str, Image.Image]:
    return {
        "pond_side": pond_side(),
        "pond_bottom": pond_bottom(),
        "neutralization_pond_top": pond_top(paint(MILK, MILK_MAP)),
        "tailings_pond_top": pond_top(paint(MUD, MUD_MAP)),
        "sulfide_waste": sulfide_waste(),
        "slag_bricks": slag_bricks(),
        "slag_paving": slag_paving(),
    }


def build_mineworks_blocks() -> dict[str, Image.Image]:
    return {
        "ventilation_furnace": ventilation_furnace(False),
        "ventilation_furnace_lit": ventilation_furnace(True),
        "ventilation_furnace_top": ventilation_furnace_top(),
        "mine_fan_front": mine_fan_front(),
        "mine_fan_side": mine_fan_side(),
        "brattice": brattice(),
        "caged_bird": caged_bird(True),
        "caged_bird_dead": caged_bird(False),
        **{state: safety_lamp(state) for state in LAMP_LIGHT},
        "spent_torch": spent_torch(),
        "sump_gauge": sump_gauge(),
        "wooden_rail": paint(RAIL, WOODEN_RAIL),
        "wooden_rail_corner": wooden_rail_corner(),
        "windlass": windlass(),
        "ore_chute": ore_chute(),
        "wheelbarrow": paint(BARROW, WHEELBARROW),
        "waste_rock": waste_rock(),
    }


def requested() -> set[str]:
    row = re.compile(r"^\| `(?:trtr:|assets/trtr/)(?:textures/)?((?:item|block|entity)/\w+)", re.M)
    return {name for path in REQUESTS for name in row.findall(path.read_text(encoding="utf-8"))}


def main() -> None:
    items, settlers = build_items(), build_settler_blocks()
    works = build_environment_blocks() | build_mineworks_blocks()
    skin = settler_skin()
    painted = {f"item/{n}": img for n, img in items.items()} | {f"block/{n}": img for n, img in (settlers | works).items()}
    painted["entity/settler"] = skin
    if painted.keys() != requested():
        raise ValueError(f"not requested: {sorted(painted.keys() - requested())}; unpainted: {sorted(requested() - painted.keys())}")
    for name, img in painted.items():
        size = (64, 64) if name.startswith("entity/") else (16, 16)
        if img.size != size or img.mode != "RGBA":
            raise ValueError(f"{name}: {img.size} {img.mode}")
    for name, img in (settlers | works).items():
        if name not in CUTOUT and img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, settlers | works), (ENTITY, {"settler": skin})):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    named = [(f"{name} (block)", img) for name, img in settlers.items()]
    save(atlas(list(items.items()) + named), PREVIEW / "atlas_settlement_group.png")
    save(atlas(list(works.items())), PREVIEW / "atlas_settlement_group_2.png")
    save(settler_sheet(skin), PREVIEW / "atlas_settlement_group_settler.png")
    print(f"{len(items)} items, {len(settlers) + len(works)} blocks, 1 entity skin")


if __name__ == "__main__":
    main()

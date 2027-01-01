#!/usr/bin/env python3
"""Paint the textures of the settlers, environment and mineworks modules.

Run:  python scripts/paint_settlement_group_textures.py
Writes every texture listed in scripts/texture_requests/settlers.md,
environment.md and mineworks.md under src/main/resources/assets/trtr/textures/
and labelled preview sheets at scripts/_texture_inspect/atlas_settlement_group*.png.

The block models carry no explicit UVs, so a box shows the pixels under its own
coordinates (vanilla BlockElement.uvsByFace). Layouts that follow from that:
  * the shaped models (flags, ponds, lamp, cage, fan, furnace, windlass, barrow) are painted by the
    paint_upgrade_* scripts; what remains here is the flat item and cube art.
The settler skin is the vanilla 64x64 wide-armed player layout (PlayerModel).
"""

from __future__ import annotations

import math
import random
import re

from PIL import Image, ImageDraw, ImageFont

from paint_life_textures import (
    CANDLE, CLOTH, DOME, EARTH, LOW, PEELED, clip, heap, item, outline, pile, ramp, speckle, straw_hat,
)
from paint_m2_textures import (
    BRICK_TONES, COPPER, FIRED_CLAY, MORTAR, MORTAR_DARK, RAW_CLAY, ROPE, SLAB, SPLIT_WOOD,
    Palette, art, atlas, paint_bricks, pal, stamp,
)
from paint_power_group_textures import (
    DARK_OAK, IRON, LYE_WOOD, OAK, PALE_OAK, WET_OAK, dots, mix, per_pixel, planks, riveted,
)
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, STONE, TEX, WOOD, paint, save

RGBA = tuple[int, int, int, int]
ENTITY = TEX / "entity"
REQUESTS = [ROOT / "scripts" / "texture_requests" / f"{name}.md" for name in ("settlers", "environment", "mineworks")]

# Block textures whose models are cutout and whose backgrounds are meant to be see-through.
CUTOUT = {
    "spent_torch", "sump_gauge", "wooden_rail", "wooden_rail_corner",
}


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


def like(metal: Palette, light: tuple[int, int, int]) -> Palette:
    """The tones of a palette kept, step by step, in another metal: light is the colour of its brightest tone."""
    top = max(sum(tone[:3]) for tone in metal.values())
    return {key: tone if sum(tone[:3]) == 0 else (*(min(255, round(c * (sum(tone[:3]) / top) ** 0.9)) for c in light), tone[3])
            for key, tone in metal.items()}


def coin(metal: Palette = COPPER) -> Image.Image:
    return pile(metal, (COIN, 7, 1), (COIN, 1, 3), (COIN, 6, 7))


def work_order() -> Image.Image:
    """A thin board on a loop of cord: a hammer in charcoal and two strokes under it."""
    return item(
        {**SPLIT_WOOD, **pal(c=(50, 44, 42), N=(96, 98, 106)), "y": ROPE["a"], "Y": ROPE["b"]},
        "................",
        "......yyYY......",
        ".....y....Y.....",
        "....y......Y....",
        "..aaaaaaaaaaaq..",
        "..apNpppppNpqr..",
        "..apppppppppqr..",
        "..appcccccccqr..",
        "..appcccccccqr..",
        "..apppppccppqr..",
        "..apppppccppqr..",
        "..apppppccppqr..",
        "..apppppppppqr..",
        "..apccccpcccqr..",
        "..qrrrrrrrrrrr..",
        "................",
    )


PAPER = {"k": K, **pal(a=(252, 243, 216), p=(236, 221, 184), q=(208, 188, 144), r=(170, 146, 104), c=(58, 52, 50), C=(140, 122, 100))}


def stock_card() -> Image.Image:
    """A board on a nail: a crate drawn in charcoal and the tally under it, four strokes and one across."""
    return item(
        {**SPLIT_WOOD, **pal(c=(50, 44, 42), C=(120, 98, 74), N=(96, 98, 106)), "y": ROPE["a"], "Y": ROPE["b"]},
        "................",
        ".......NN.......",
        "......yNNY......",
        ".....y....Y.....",
        "..aaaaaaaaaaaaq.",
        "..appcccccccpqr.",
        "..appcpppppcpqr.",
        "..appcccccccpqr.",
        "..appcpppppcpqr.",
        "..appcccccccpqr.",
        "..apppppppppCqr.",
        "..apcpcpcpcCpqr.",
        "..apcpcpcCcppqr.",
        "..apcpcCcpcppqr.",
        "..qrrrrrrrrrrrr.",
        "................",
    )


def supply_contract() -> Image.Image:
    """A sheet of paper: lines of writing, two names at the foot and the red seal beside them."""
    return item(
        {**PAPER, **pal(s=(196, 52, 40), S=(146, 30, 28))},
        "................",
        "...aaaaaaaaaq...",
        "...appppppppqr..",
        "...apcccccppqr..",
        "...appppppppqr..",
        "...apccpccccqr..",
        "...appppppppqr..",
        "...apcccccpcqr..",
        "...appppppppqr..",
        "...apccccpppqr..",
        "...appppppppqr..",
        "...apCCppsspqr..",
        "...appppssSsqr..",
        "...apCCCsSSsqr..",
        "...qqqqqqssqqr..",
        "....rrrrrrrrrr..",
    )


def blueprint() -> Image.Image:
    """Bark paper with both ends still curling: three courses of a wall on the ground line, a peg at either end."""
    return item(
        PAPER,
        "................",
        ".aaaaaaaaaaaaaa.",
        ".qrqqqqqqqqqqrq.",
        "..appppppppppq..",
        "..acppppppppcq..",
        "..acpccccccpcq..",
        "..acpcpcppcpcq..",
        "..acpccccccpcq..",
        "..acpcppcpcpcq..",
        "..acpccccccpcq..",
        "..acpcpcppcpcq..",
        "..accccccccccq..",
        "..appppppppppq..",
        ".aaaaaaaaaaaaaa.",
        ".qrqqqqqqqqqqrq.",
        "................",
    )


def survey_drawing() -> Image.Image:
    """A flat sheet with a house in plan and the two corners it was measured from, a measuring cord across it."""
    img = item(
        PAPER,
        "................",
        "................",
        ".pppppppppppppa.",
        ".pkppppppppppqa.",
        ".ppcccccccccpqa.",
        ".ppcppppcpppcqa.",
        ".ppcppppcpppcqa.",
        ".ppcppppppppcqa.",
        ".ppcpppccccccqa.",
        ".ppcppppppppcqa.",
        ".ppcppppcpppcqa.",
        ".ppccccpcccccqa.",
        ".ppppppppppppka.",
        ".qqqqqqqqqqqqqa.",
        ".aaaaaaaaaaaaaa.",
        "................",
    )
    clip(img, {"y": ROPE["a"], "Y": ROPE["b"]}, ("y.........", ".yY.......", "...yY.....", ".....yY...", ".......yY.", ".........y"), 3, 5)
    return img


RING = ("..hhhl..", ".hl..lm.", "hl....lm", "h......m", "l......m", "lm....md", ".lm.....", "..mmd...")


def copper_ring() -> Image.Image:
    """Rings bent from bar, their ends not joined, threaded on a knotted cord."""
    img = pile(COPPER, (RING, 1, 1), (RING, 7, 2), (RING, 4, 7))
    clip(img, {"y": ROPE["a"], "Y": ROPE["b"], "z": ROPE["c"]}, ("..yyy.", ".y...Y", "y....Y", "Y...z.", ".Y.z..", "..z..."), 5, 5)
    return img


def brake_gear() -> Image.Image:
    """Two pairs of curved wooden brake blocks on an iron cross rod, as they hang between the wheels."""
    iron = {"i": IRON["H"], "I": IRON["M"], "j": IRON["D"]}
    return item(
        {**SPLIT_WOOD, **iron},
        "................",
        "................",
        "..aap......paa..",
        ".aapq......qpaa.",
        ".appq......qppa.",
        ".apqiiiiiiiiqpa.",
        ".apqIIIjjIIIqpa.",
        ".appq..ij..qppa.",
        ".aapq..ij..qpaa.",
        "..aap..ij..paa..",
        "..aaqiiIjiiqaa..",
        "..apqIIIjIIqpa..",
        "..apq......qpa..",
        "..aapq....qpaa..",
        "...aap....paa...",
        "................",
    )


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
    "mine": pal(_1=(92, 98, 112), _2=(70, 76, 90), _3=(55, 60, 73), _4=(35, 39, 50)),
    "quarry": pal(_1=(226, 226, 222), _2=(204, 204, 200), _3=(180, 180, 177), _4=(132, 132, 131)),
    "route": pal(_1=(88, 96, 176), _2=(66, 72, 148), _3=(51, 55, 120), _4=(33, 35, 82)),
}
MARK = pal(
    D=(70, 42, 24), B=(134, 88, 48), L=(236, 206, 140),
    c=(250, 232, 178), d=(94, 60, 30),
    a=(134, 76, 24), A=(186, 116, 36), b=(98, 94, 34),
    l=(176, 220, 120), m=(126, 180, 84), t=(206, 158, 98),
    r=(214, 72, 22), o=(246, 134, 34), y=(255, 206, 84), Y=(255, 244, 176),
    w=(244, 243, 236), W=(200, 202, 206), e=(66, 63, 60), g=(158, 153, 144), G=(126, 121, 113),
)
MARKS_7 = {
    "storage": (".......", "DDDDDDD", "DBBBBBD", "DDDLDDD", "DBBLBBD", "DBBBBBD", "DDDDDDD"),
    "gather": ("..ddd..", ".d...d.", ".d...d.", "ccccccc", "dcdcdcd", ".cdcdc.", ".ddddd."),
    "field": ("...a...", ".a.A.a.", "..aAa..", ".a.A.a.", "..aAa..", "...b...", "...b..."),
    "forest": ("...l...", "..llm..", ".llmmm.", "..lmm..", ".llmmm.", "lllmmmm", "...t..."),
    "heap": ("...r...", "..rr...", "..roor.", ".rooyr.", ".royyor", ".royYor", "..ryyr."),
    "mine": (".wwwww.", "wwWwWww", "w..w..w", "...w...", "...w...", "...W...", "...W..."),
    "quarry": ("..BBD..", "..BBD..", "...D...", "eeeDeee", "eggeGGe", "egggGGe", "eeeeeee"),
    "route": ("..www..", ".w.w.w.", "w..w..w", "wwwWwww", "w..w..w", ".w.w.w.", "..www.."),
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


ASHLAR = pal(_1=(206, 202, 193), _2=(180, 176, 167), _3=(160, 156, 147), _4=(134, 130, 122), j=(98, 94, 87), J=(112, 107, 99))


def ashlar() -> Image.Image:
    """Dressed blocks in half bond, two courses to the tile: fine joints, a lit arris, slanting chisel strokes."""
    rng = random.Random("ashlar")
    strokes = {(x + i, y - i) for y in range(16) for x in range(16) if rng.random() < 0.055 for i in range(rng.randint(2, 3))}

    def tone(x: int, y: int) -> RGBA:
        course, row = divmod(y, 8)
        at = (x + 4 * course) % 8
        if row == 7 or at == 7:
            return ASHLAR["J" if (x * 5 + y * 3) % 7 == 0 else "j"]
        if row == 0 or at == 0:
            return ASHLAR["1"]
        if row == 6 or at == 6:
            return ASHLAR["4"]
        return ASHLAR["3" if (x, y) in strokes else "2"]

    return per_pixel(tone)


ROAD_EARTH = pal(_1=(176, 142, 98), _2=(156, 123, 83), _3=(138, 106, 70), _4=(114, 86, 57), p=(170, 162, 148), P=(110, 100, 88))


def packed_earth_road() -> Image.Image:
    """Rammed yellow-brown earth: two shallow ruts, a few pebbles trodden in."""
    rng = random.Random("packed_earth_road")
    ruts = {3: 1, 4: 1, 5: -1, 11: 1, 12: 1, 13: -1}

    def tone(x: int, y: int) -> RGBA:
        v = 2 + ruts.get(x, 0) * (rng.random() < 0.8) + (rng.random() < 0.16) - (rng.random() < 0.14)
        return ROAD_EARTH[str(max(1, min(4, v)))]

    pebbles = ((1, 2), (8, 5), (14, 9), (6, 12), (9, 14))
    return dots(per_pixel(tone), ROAD_EARTH, {"p": pebbles, "P": tuple((x, y + 1) for x, y in pebbles)})


def gravel_road() -> Image.Image:
    """Stones of all sizes rolled in tight, yellow earth in the gaps."""
    grid, rng = lumps("gravel_road", 6, (0.0, 1.1)), random.Random("gravel_road")
    kinds = [rng.choice((ramp((190, 188, 182), (158, 156, 150), (128, 126, 121), (98, 96, 92)),
                         ramp((164, 166, 172), (132, 134, 141), (104, 106, 113), (78, 80, 87)),
                         ramp((184, 172, 154), (152, 141, 125), (122, 112, 99), (92, 84, 74)))) for _ in range(36)]

    def tone(x: int, y: int) -> RGBA:
        n, lean, seam = grid[y][x]
        if seam < 0.55 and lean < 0.15:
            return ROAD_EARTH["4" if seam < 0.3 else "3"]
        return kinds[n][str(max(1, min(4, round(2.4 - 1.4 * lean + rng.uniform(-0.25, 0.25)))))]

    return per_pixel(tone)


def stone_slab_road() -> Image.Image:
    """Four big slabs of no particular shape, worn smooth, with dark joints."""
    grid, rng = lumps("stone_slab_road_3", 2, (0.0, 0.6)), random.Random("stone_slab_road")
    kinds = [ramp((206, 204, 198), (178, 176, 170), (160, 158, 152), (134, 132, 127)),
             ramp((194, 196, 200), (166, 168, 173), (148, 150, 155), (122, 124, 130)),
             ramp((204, 198, 186), (175, 169, 157), (157, 151, 140), (131, 125, 115)),
             ramp((198, 198, 194), (170, 170, 166), (152, 152, 148), (126, 126, 122))]

    def tone(x: int, y: int) -> RGBA:
        n, lean, seam = grid[y][x]
        if seam < 0.8:
            return (78, 73, 66, 255) if rng.random() < 0.8 else (94, 88, 78, 255)
        if seam < 2.4:
            return kinds[n]["1" if lean > 0.1 else "4" if lean < -0.3 else "2"]
        return kinds[n]["3" if rng.random() < 0.12 else "2"]

    return per_pixel(tone)


BARK = pal(a=(142, 108, 74), b=(116, 85, 56), c=(92, 66, 43), d=(68, 48, 32), W=(74, 62, 48), X=(56, 47, 38), Y=(42, 36, 30), g=(76, 92, 56))


def mooring_post() -> Image.Image:
    """Packed: 0,0 8x2 the rim of the head, 0,2 6x14 the shaft (black and slimy where the water stands),
    8,8 8x8 the end grain; the rest is bark for the particles."""
    rng = random.Random("mooring_post")
    columns = "abcbadcbabcbadcb"

    def tone(x: int, y: int) -> RGBA:
        if x >= 8 and y >= 8:
            r = max(abs(x - 11.5), abs(y - 11.5)) * 0.6 + math.hypot(x - 11.5, y - 11.5) * 0.4
            return BARK["c"] if r > 3.3 else PEELED["b" if r > 2.6 else "d" if r > 1.9 else "c" if r > 1 else "e"]
        if y < 2:
            return PEELED["b" if y == 0 else "c"]
        key = columns[x]
        if rng.random() < 0.2:
            key = {"a": "b", "b": "c", "c": "d", "d": "c"}[key]
        if y >= 10 or y == 9 and x % 3 != 1:
            return BARK["g"] if y in (9, 10) and rng.random() < 0.3 else BARK[{"a": "W", "b": "X", "c": "X", "d": "Y"}[key]]
        return BARK[key]

    return per_pixel(tone)


SIGN_MARK = pal(l=(150, 200, 96), g=(104, 160, 66), V=(66, 112, 46), G=(80, 134, 54), s=(226, 224, 216), t=(186, 183, 174), o=(140, 136, 128),
                p=(224, 196, 142), P=(150, 112, 66), w=(240, 226, 188), q=(190, 164, 116), c=(52, 46, 44), k=(38, 34, 36), K=(84, 78, 80))
HERB_AND_MORTAR = (
    "...ll....p..",
    "..lggG....p.",
    ".lgVgG.sssps",
    ".gVgGG.tttto",
    ".VgGG..ttto.",
    "V.......to..",
    ".......ttoo.",
)
WRITING_BOARD = (
    "wwwwwwwww...",
    "wcccccwwq.k.",
    "wwwwwwwwqKk.",
    "wcccwccwqKk.",
    "wwwwwwwwqKk.",
    "wccccwwwqKk.",
    "qqqqqqqqq...",
)


def sign_board(name: str, mark: tuple[str, ...]) -> Image.Image:
    """The board is rows 1-8, columns 1-14, with its edges round it: dark old wood, the mark painted on."""
    dark = {"a": OLD_OAK["c"], "b": OLD_OAK["d"], "c": mix(OLD_OAK["d"], OLD_OAK["e"], 0.5), "d": OLD_OAK["e"], "e": OLD_OAK["f"], "f": OLD_OAK["f"]}
    img = planks(dark, 5, name, shift=0)
    px = img.load()
    for y in range(1, 9):
        px[1, y], px[14, y] = dark["d"], dark["e"]
    for x in range(1, 15):
        px[x, 1], px[x, 8] = dark["a"], dark["e"]
    clip(img, SIGN_MARK, mark, 2, 1)
    return img


CLOCK_FACE = pal(w=(236, 226, 200), W=(214, 202, 174), k=(48, 42, 40), h=(244, 214, 128), l=(214, 170, 78), d=(150, 108, 44), D=(98, 68, 32))
# 0,0 10x10 the front with its dial, pins round the rim; 0,10 10x2 mouldings; 0,12 3x3 the lamp out, 3,12 3x3 alight; 6,12 4x4 brass
CLOCK_SHEET = (
    "FfffffffffE",
    "fFlhlhlhDEE",
    "flwwkwwwdEE",
    "fhwwkwwWlEE",
    "flwwkwwWdEE",
    "fhwwkkkWlEE",
    "flwwwwwWdEE",
    "fhWwwwWWlEE",
    "fDldldldDEE",
    "EEEEEEEEEEE",
    "mmmmmmmmmm",
    "MMMMMMMMMM",
    "gGgyYyhhhl",
    "GgGYOYhlld",
    "gGgyYyhlld",
    "......ldddd",
)


def watchman_clock() -> Image.Image:
    """A watchman's clock: an old oak case, a brass dial with a ring of pins, an oil lamp on top."""
    wood = {"F": OLD_OAK["a"], "f": OLD_OAK["b"], "E": OLD_OAK["e"], "m": OLD_OAK["a"], "M": OLD_OAK["d"]}
    lamp = pal(g=(118, 134, 138), G=(92, 106, 112), y=(255, 206, 104), Y=(255, 236, 170), O=(255, 252, 224))
    img = planks(OLD_OAK, 6, "watchman_clock", vertical=True, shift=12)
    stamp(img, {**CLOCK_FACE, **wood, **lamp}, tuple(row[:10] for row in CLOCK_SHEET), 0, 0)
    return img


HIDE = pal(h=(238, 222, 186), i=(224, 204, 164), j=(204, 180, 138), n=(176, 148, 108), p=(74, 48, 32))
LACQUER = pal(r=(168, 66, 46), R=(146, 52, 38), q=(124, 42, 32), Q=(84, 28, 24))


def watch_drum() -> Image.Image:
    """The barrel unrolled: u runs along the drum from the front head (5) to the back one (16), v round it. Hide turned
    over both ends and pegged down, red staves between, a rope lashing the barrel to its cradle."""
    rng = random.Random("watch_drum")

    def tone(x: int, y: int) -> RGBA:
        if x in (6, 14):
            return HIDE["p" if y % 2 else "n"]
        if x < 7 or x > 14:
            return HIDE["i" if rng.random() < 0.7 else "j"]
        if x in (10, 11):
            return ROPE["b" if (x + y) % 2 else "c"]
        return LACQUER["Q" if y % 3 == 1 else "r" if y % 3 == 2 else "R" if rng.random() < 0.8 else "q"]

    return per_pixel(tone)


DRUM_HEAD = (
    "...pnnp...",
    ".pnhhhhnp.",
    ".nhhiiihn.",
    "phhijjiihp",
    "nhiijnjiin",
    "nhijnnjiin",
    "phiijjiihp",
    ".nhiiiihn.",
    ".pnhiihnp.",
    "...pnnp...",
)
DISH = ("CCcC", "Cssc", "CsSC", "cCCC")


def watch_drum_head() -> Image.Image:
    """3,2 10x10 the head, pegged round the rim and worn where it is beaten; 0,0 1x8 the stick of incense, 0,10 its tip
    out and 0,11 alight; 1,0 1x6 the beater's handle, 1,8 2x2 its knob; 0,12 12x4 the cradle; 12,12 4x4 the dish with its ash."""
    small = pal(t=(112, 58, 48), T=(92, 44, 38), g=(150, 144, 136), o=(255, 178, 84), C=(168, 92, 60), c=(140, 72, 46), s=(190, 184, 174), S=(160, 154, 146))
    img = planks(OLD_OAK, 4, "watch_drum_head")
    stamp(img, HIDE, DRUM_HEAD, 3, 2)
    stamp(img, small, tuple("tTttTtTt"), 0, 0)
    stamp(img, small, ("g", "o"), 0, 10)
    stamp(img, OAK, tuple("abaabc"), 1, 0)
    stamp(img, HIDE, ("ij", "jn"), 1, 8)
    stamp(img, small, DISH, 12, 12)
    return img


CURB = pal(_1=(176, 172, 162), _2=(146, 142, 133), _3=(120, 116, 108), _4=(92, 88, 81), j=(62, 58, 52), m=(104, 128, 62), M=(76, 98, 48))


def well_curb() -> Image.Image:
    """Rough-hewn blocks in uneven courses, moss in the joints."""
    rng = random.Random("well_curb")
    courses = ((0, 5, (0, 6, 11)), (5, 11, (3, 10)), (11, 16, (1, 7, 12)))  # top row, end, where a stone begins

    def tone(x: int, y: int) -> RGBA:
        top, end, starts = next(c for c in courses if c[0] <= y < c[1])
        begin = max((s for s in starts if s <= x), default=starts[-1] - 16)
        width = min((s for s in starts if s > x), default=starts[0] + 16) - begin
        across, down = x - begin, y - top
        corner = across in (0, width - 2) and down in (0, end - top - 2)
        if across == width - 1 or down == end - top - 1 or corner and rng.random() < 0.5:
            return CURB[rng.choice("mMMjj") if rng.random() < 0.5 else "j"]
        v = 2 - (down == 0) - (across == 0) + (down == end - top - 2) + (across == width - 2) + rng.choice((0, 0, 0, 1, -1))
        return CURB[str(max(1, min(4, v)))]

    return per_pixel(tone)


# ---------------------------------------------------------------------------
# Settlers: the trading screen
# ---------------------------------------------------------------------------

def trade_background() -> Image.Image:
    """176x219 at the corner of a 256x256 sheet, in the manner of the game's own containers. The frames stand where
    com.trtr.settler.TradeMenu puts its slots (a game test compares the two): the goods on a wooden shelf, each over a
    price tag, the slot for what the player sells, the player's own things."""
    width, height = 176, 219
    img = Image.new("RGBA", (256, 256), CLEAR)
    draw = ImageDraw.Draw(img)
    black, light, face, dark = (0, 0, 0, 255), (255, 255, 255, 255), (198, 198, 198, 255), (85, 85, 85, 255)
    draw.rectangle((0, 0, width - 1, height - 1), fill=face)
    draw.rectangle((1, 1, width - 3, 2), fill=light)
    draw.rectangle((1, 1, 2, height - 3), fill=light)
    draw.rectangle((2, height - 3, width - 2, height - 2), fill=dark)
    draw.rectangle((width - 3, 2, width - 2, height - 2), fill=dark)
    draw.point(((3, 3),), fill=light)
    draw.point(((width - 4, height - 4),), fill=dark)
    draw.point(((1, height - 2), (2, height - 3), (width - 2, 1), (width - 3, 2)), fill=face)
    draw.rectangle((0, 0, width - 1, height - 1), outline=black)
    for corner, inner in (((0, 0), ((1, 0), (0, 1), (1, 1))), ((width - 1, 0), ((width - 2, 0), (width - 1, 1), (width - 2, 1))),
                          ((0, height - 1), ((1, height - 1), (0, height - 2), (1, height - 2))),
                          ((width - 1, height - 1), ((width - 2, height - 1), (width - 1, height - 2), (width - 2, height - 2)))):
        for x, y in (corner, *inner):
            img.putpixel((x, y), CLEAR)
        img.putpixel(inner[2], black)

    def well(x: int, y: int, w: int, h: int, fill: RGBA) -> None:
        draw.rectangle((x, y, x + w - 1, y + h - 1), fill=fill)
        draw.line((x, y, x + w - 2, y), fill=(55, 55, 55, 255))
        draw.line((x, y, x, y + h - 2), fill=(55, 55, 55, 255))
        draw.line((x + 1, y + h - 1, x + w - 1, y + h - 1), fill=light)
        draw.line((x + w - 1, y + 1, x + w - 1, y + h - 1), fill=light)

    def slot(x: int, y: int) -> None:
        well(x - 1, y - 1, 18, 18, (139, 139, 139, 255))

    well(4, 15, 168, 66, OLD_OAK["c"])
    rng = random.Random("trade_shelf")
    for y in range(16, 80):
        for x in range(5, 171):
            row = (y - 16) % 32
            key = "a" if row == 0 else "f" if row == 31 else "e" if row == 30 else "b" if row % 8 else "d"
            if key == "b" and rng.random() < 0.2:
                key = "c"
            img.putpixel((x, y), OLD_OAK[key])
    for index in range(12):
        x, y = 10 + index % 6 * 28, 18 + index // 6 * 32
        slot(x, y)
        draw.rectangle((x - 5, y + 18, x + 20, y + 27), fill=(94, 66, 40, 255))
        draw.rectangle((x - 4, y + 18, x + 19, y + 26), fill=(240, 229, 198, 255))
        draw.line((x - 4, y + 26, x + 19, y + 26), fill=(206, 188, 146, 255))
    slot(10, 88)
    for row in range(3):
        for column in range(9):
            slot(8 + column * 18, 137 + row * 18)
    for column in range(9):
        slot(8 + column * 18, 195)
    return img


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
        "coin_silver": coin(like(COPPER, (222, 230, 242))),
        "coin_gold": coin(like(COPPER, (255, 214, 82))),
        "work_order": work_order(),
        "stock_card": stock_card(),
        "supply_contract": supply_contract(),
        "blueprint": blueprint(),
        "copper_ring": copper_ring(),
        "brake_gear": brake_gear(),
        "survey_drawing": survey_drawing(),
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
        "market_stall_counter": market_stall_counter(),
        "market_stall_awning": market_stall_awning(),
        "ashlar": ashlar(),
        "packed_earth_road": packed_earth_road(),
        "gravel_road": gravel_road(),
        "stone_slab_road": stone_slab_road(),
        "mooring_post": mooring_post(),
        "infirmary_sign": sign_board("infirmary_sign", HERB_AND_MORTAR),
        "school_sign": sign_board("school_sign", WRITING_BOARD),
        "well_curb": well_curb(),
        "watchman_clock": watchman_clock(),
        "watch_drum": watch_drum(),
        "watch_drum_head": watch_drum_head(),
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
        "brattice": brattice(),
        "spent_torch": spent_torch(),
        "sump_gauge": sump_gauge(),
        "wooden_rail": paint(RAIL, WOODEN_RAIL),
        "wooden_rail_corner": wooden_rail_corner(),
        "ore_chute": ore_chute(),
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
    save(trade_background(), TEX / "gui/container/trade.png")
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

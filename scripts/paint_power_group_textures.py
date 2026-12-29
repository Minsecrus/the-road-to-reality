#!/usr/bin/env python3
"""Paint the 16x16 textures of the power and fluids modules.

Run:  python scripts/paint_power_group_textures.py
Writes every texture listed in scripts/texture_requests/power.md and fluids.md
under src/main/resources/assets/trtr/textures/ and labelled preview sheets at
scripts/_texture_inspect/atlas_power_group.png (machines) and
atlas_power_group_2.png (vessels, pipes, gas, items).

The block models carry no explicit UVs, so a box shows the pixels under its own
coordinates. Three layouts follow from that:
  * rods and pipe arms show columns 6-9 when vertical and rows 6-9 when
    horizontal, so shafts and pipes are painted as a cross of two cylinders;
  * wheel rims show columns 4-11 on the sides and rows 4-11 on top, so their
    paddles are painted symmetrically about the diagonal;
  * a jar or tank shows its rim at the same pixels as the top of its wall.
"""

from __future__ import annotations

import math
import random
from collections.abc import Callable

from PIL import Image

from paint_m2_textures import (
    COPPER, FIRED_CLAY, LEATHER, ORE_CONCENTRATE, RAW_CLAY, ROPE, SPLIT_WOOD,
    Palette, art, atlas, over, paint_bricks, pal, stamp,
)
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, STONE, WOOD, paint, save

RGBA = tuple[int, int, int, int]


# ---------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------

def mix(p: RGBA, q: RGBA, t: float) -> RGBA:
    return (*(round(a + (b - a) * t) for a, b in zip(p[:3], q[:3])), 255)


# Wood ramps all use a..f: top edge, face, streak, shade, deep shade, gap.
OAK = {
    "a": mix(SPLIT_WOOD["p"], SPLIT_WOOD["q"], 0.25),
    "b": mix(SPLIT_WOOD["q"], SPLIT_WOOD["r"], 0.15),
    "c": mix(SPLIT_WOOD["q"], SPLIT_WOOD["r"], 0.6),
    "d": SPLIT_WOOD["b"],
    "e": SPLIT_WOOD["B"],
    "f": SPLIT_WOOD["D"],
}
PALE_OAK = {"a": SPLIT_WOOD["a"], "b": SPLIT_WOOD["p"], "c": mix(SPLIT_WOOD["p"], SPLIT_WOOD["q"], 0.55),
            "d": SPLIT_WOOD["q"], "e": SPLIT_WOOD["r"], "f": SPLIT_WOOD["B"]}
DARK_OAK = pal(a=(134, 95, 58), b=(110, 76, 46), c=(92, 62, 37), d=(72, 47, 29), e=(50, 33, 21), f=(34, 23, 16))
WET_OAK = pal(a=(136, 108, 72), b=(110, 85, 56), c=(92, 70, 46), d=(72, 54, 37), e=(50, 38, 28), f=(32, 26, 21))
LYE_WOOD = pal(a=(202, 190, 166), b=(178, 166, 142), c=(156, 145, 124), d=(128, 119, 103), e=(98, 90, 78), f=(66, 60, 53))

IRON = pal(H=(158, 160, 166), L=(118, 120, 127), M=(88, 90, 97), D=(62, 63, 69), J=(38, 38, 43))
CAST_IRON = pal(H=(116, 118, 124), L=(82, 84, 90), M=(60, 61, 67), D=(42, 42, 47), J=(25, 25, 29))
LEAD = pal(H=(174, 184, 198), L=(146, 156, 172), M=(122, 132, 149), D=(97, 106, 123), J=(70, 77, 92))
BRASS = pal(B=(250, 224, 134), G=(216, 178, 80), g=(174, 134, 52), q=(118, 86, 32))
REDSTONE = pal(R=(232, 44, 26), r=(158, 20, 14), P=(255, 126, 104))
CLOTH = pal(_1=(246, 240, 222), _2=(228, 219, 196), _3=(204, 192, 165), _4=(168, 155, 128), _5=(122, 110, 88))

# Machine maps: oak a-f, iron H L M D J, stone s t o n z, rope y Y w W, water u v, hole K, wet stain x X.
MACHINE = {
    **OAK, **IRON,
    "s": STONE["s"], "t": STONE["t"], "o": STONE["o"], "n": STONE["n"], "z": STONE["c"],
    "y": ROPE["a"], "Y": ROPE["b"], "w": ROPE["c"], "W": ROPE["d"],
    "K": (28, 20, 15, 255), "x": WET_OAK["c"], "X": WET_OAK["d"],
    "u": (112, 164, 200, 255), "v": (58, 104, 148, 255),
}

# Clay bodies: a..e light to dark, s dark speck, w glint.
SALT_GLAZE = pal(a=(202, 180, 142), b=(178, 154, 117), c=(155, 131, 97), d=(124, 102, 74), e=(86, 69, 50),
                 s=(110, 80, 52), w=(228, 214, 184))
BROWN_GLAZE = pal(a=(196, 140, 94), b=(164, 110, 70), c=(134, 86, 54), d=(100, 62, 40), e=(64, 40, 28),
                  s=(88, 52, 34), w=(230, 186, 140))
GREY_WARE = pal(a=(192, 184, 172), b=(170, 161, 149), c=(150, 141, 130), d=(122, 114, 104), e=(86, 79, 72),
                s=(116, 100, 84), w=(214, 208, 198))
RED_WARE = {**{key: FIRED_CLAY[key] for key in "abcd"}, "e": FIRED_CLAY["x"], "s": (108, 58, 42, 255),
            "w": FIRED_CLAY["a"]}
ASH_GLAZE = pal(a=(168, 160, 92), b=(130, 122, 62), c=(102, 94, 46), d=(74, 66, 34), w=(226, 226, 176))


# ---------------------------------------------------------------------------
# Surface helpers
# ---------------------------------------------------------------------------

def per_pixel(fn: Callable[[int, int], RGBA]) -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = fn(x, y)
    return img


def planks(palette: Palette, width: int, seed: str, vertical: bool = False, shift: int = 0) -> Image.Image:
    """Boards of `width` px: lit top edge, streaked face, dark gap. Wraps at the tile edge."""
    rng = random.Random(seed)
    grid = [["b"] * 16 for _ in range(16)]
    for top in range(0, 16, width):
        rows = [r for r in range(top, top + width) if r < 16]
        for x in range(16):
            grid[rows[0]][x] = "b" if rng.random() < 0.16 else "a"
            grid[rows[-1]][x] = "e" if rng.random() < 0.15 else "f"
        for r in rows[1:-1]:
            for _ in range(2):
                x0, length = rng.randrange(16), rng.randint(2, 5)
                for x in range(x0, x0 + length):
                    grid[r][x % 16] = "c"
            if width > 4 and rng.random() < 0.6:
                x0 = rng.randrange(16)
                for x in range(x0, x0 + 3):
                    grid[r][x % 16] = "a"
    if vertical:
        return per_pixel(lambda x, y: palette[grid[(x + shift) % 16][y]])
    return per_pixel(lambda x, y: palette[grid[(y + shift) % 16][x]])


def ware(palette: Palette, seed: str, speck: float = 0.05, glint: float = 0.03, mottle: float = 0.3) -> Image.Image:
    """Fired clay: small two-pixel mottles, a few iron specks and glaze glints."""
    rng = random.Random(seed)
    grid = [["b"] * 16 for _ in range(16)]
    for _ in range(int(256 * mottle / 2)):
        x, y, tone = rng.randrange(16), rng.randrange(16), rng.choice("aacc")
        grid[y][x] = grid[y][(x + 1) % 16] = tone
    for key, share in (("s", speck), ("w", glint)):
        for _ in range(int(256 * share)):
            grid[rng.randrange(16)][rng.randrange(16)] = key
    return per_pixel(lambda x, y: palette[grid[y][x]])


def ramp(palette: Palette, keys: str) -> dict[RGBA, tuple[RGBA, RGBA]]:
    """Colour -> (one step lighter, one step darker) along keys, which run light to dark."""
    tones = [palette[key] for key in keys]
    return {tone: (tones[max(i - 1, 0)], tones[min(i + 1, len(tones) - 1)]) for i, tone in enumerate(tones)}


def step(img: Image.Image, palette: Palette, keys: str, where: Callable[[int, int], int]) -> Image.Image:
    """Shift pixels along the ramp: positive where() darkens by that many steps, negative lightens."""
    out, tones = img.copy(), ramp(palette, keys)
    px = out.load()
    for y in range(16):
        for x in range(16):
            n = where(x, y)
            for _ in range(abs(n)):
                if px[x, y] in tones:
                    px[x, y] = tones[px[x, y]][n > 0]
    return out


def dots(img: Image.Image, palette: Palette, spots: dict[str, tuple[tuple[int, int], ...]]) -> Image.Image:
    out = img.copy()
    px = out.load()
    for key, places in spots.items():
        for x, y in places:
            px[x, y] = palette[key]
    return out


def edge_distance(x: int, y: int) -> int:
    return min(x, y, 15 - x, 15 - y)


RIVET = ("H.", "MJ")


def riveted(img: Image.Image, palette: Palette, spots: tuple[tuple[int, int], ...]) -> Image.Image:
    out = img.copy()
    for x, y in spots:
        stamp(out, palette, ("H", "J"), x, y)
    return out


# ---------------------------------------------------------------------------
# Power: shafts, cams, wheels
# ---------------------------------------------------------------------------

def paint_wooden_shaft() -> Image.Image:
    """Upright pole on columns 6-9; the same grain laid flat on the rows either side of it."""
    rng = random.Random("wooden_shaft")
    flat = "bcacabaabdcabcbd"

    def tone(x: int, y: int) -> RGBA:
        upright = 6 <= x <= 9
        key = "abbd"[x - 6] if upright else flat[y]
        if key == "b" and rng.random() < 0.3:
            key = "c"
        end = y in (0, 15) if upright else x in (0, 15)
        return OAK[chr(ord(key) + 1)] if end else OAK[key]

    return per_pixel(tone)


def paint_iron_shaft() -> Image.Image:
    rng = random.Random("iron_shaft")
    columns = "DMLMDMLHMDMLHMDJ"

    def tone(x: int, y: int) -> RGBA:
        key = columns[x]
        if rng.random() < 0.14:
            key = {"H": "L", "L": "M", "M": "D", "D": "D", "J": "D"}[key]
        return IRON[key]

    return per_pixel(tone)


CAM = {**DARK_OAK, **pal(p=(214, 176, 122), P=(172, 130, 82))}
# Lobes are cut from rows 2-4, 7-9 and 11-13; columns 6-9 are the worn noses.
CAMSHAFT_CAM = art(
    "bbcbbbbbcbbbbcbb",
    "eeeeeeeeeeeeeeee",
    "babaPapppPabPaba",
    "bbcbPbPppPbbPbcb",
    "cdccdcPPPdcddccd",
    "eefeeeeeeeeefeee",
    "bbabbabbbbabbbab",
    "ababPapppPaaPbab",
    "bcbbPbPppPcbPbbb",
    "dccddcPPPdccdcdc",
    "eeeefeeeeeefeeee",
    "aabaPapppPabPaab",
    "bbbcPbPppPbbPcbb",
    "cddcdcPPPdcddccd",
    "eeeeeefeeeeeeeee",
    "bcbbbbbbcbbbbbcb",
)


def polar(x: int, y: int) -> tuple[float, float, float, float]:
    dx, dy = x - 7.5, y - 7.5
    return dx, dy, math.hypot(dx, dy), math.atan2(dy, dx)


def spoke_offset(dx: float, dy: float, count: int, turn: float = 0.0) -> float:
    """Perpendicular distance from the nearest of `count` spokes radiating from the centre."""
    pitch = 2 * math.pi / count
    angle = (math.atan2(dy, dx) - turn + pitch / 2) % pitch - pitch / 2
    return math.hypot(dx, dy) * math.sin(angle)


def lit(dx: float, dy: float, keys: str) -> str:
    """Pick from three keys by how far the pixel faces the top-left light."""
    lean = (dx + dy) / (math.hypot(dx, dy) or 1)
    return keys[0] if lean < -0.6 else keys[2] if lean > 0.6 else keys[1]


# Solid wheel in a 14 px box: rows 5-10 double as the edge of the rim.
FLYWHEEL = art(
    "ffffffffffffffff",
    "ffffHHLLLLLLffff",
    "ffHHLMMMMMMLLfff",
    "ffHLabbbbbbcMMff",
    "fHLabceaaecbcMMf",
    "fHMbceeabeecbMMf",
    "fHMbeeeabeeecDMf",
    "fLMaaaaHLbbbbDMf",
    "fLMccccLDccccDMf",
    "fLMbeeeabeeecDMf",
    "fLMbceeabeecbDDf",
    "fLMcbceabecbcDDf",
    "ffMMcbbbbbbcDDff",
    "ffLMMDDDDDDDDDff",
    "ffffMMMMMDDDffff",
    "ffffffffffffffff",
)

# Closed, the plates meet between rows 7 and 8; open, the jaws show at rows 5 and 10.
CLUTCH = art(
    "bbbcbbbbbbcbbbbb",
    "eeeeeeeeeeeeeeee",
    "aaaaaaaaaaaaaaba",
    "bcbbbbcbbbcbbbbb",
    "aaaaaaabaaaaaaaa",
    "bbffbbffbbffbbff",
    "ccbbbbbbbccbbbbc",
    "bbffbbffbbffbbff",
    "ffaaffaaffaaffaa",
    "cbbbccbbbbbbbccb",
    "ffbbffbbffbbffbb",
    "dddddcddddddcddd",
    "abbbbbbabbbbbabb",
    "cccdccccccdccccc",
    "eeeeeeeeeeeeeeee",
    "bbbbcbbbbbbbbcbb",
)

PULLEY_PAL = {**OAK, "p": (232, 200, 146, 255), "P": (206, 166, 108, 255)}
# Rows 7-8 are the belt groove on the rim and one pair of spokes on the face.
PULLEY = art(
    "ffffffffffffffff",
    "fffeeeeeeeeeefff",
    "ffeaaaaaaaaabeff",
    "feaabbbbbbbbcbef",
    "feabcddPpddcbbef",
    "feabbbbPpbbbbcef",
    "fedddddddddddddf",
    "fePppppppppppPPe",
    "fePPPpPPPPpPPPPe",
    "feaaaaaaaaaaaaef",
    "febbbbcPpcbbbcef",
    "febbcddPpddcbcef",
    "febcbbbbbbbbccef",
    "ffecccccccccceff",
    "fffeeeeeeeeeefff",
    "ffffffffffffffff",
)


def paint_undershot_face() -> Image.Image:
    p = WET_OAK

    def tone(x: int, y: int) -> RGBA:
        dx, dy, r, _ = polar(x, y)
        if r < 2.3:
            return p[lit(dx, dy, "abc")]
        if 4.7 <= r < 5.9:
            return p[lit(dx, dy, "abc")]
        if r >= 5.9:
            # Flat paddle boards standing out from the rim.
            off = spoke_offset(dx, dy, 12)
            return p["a"] if -0.95 < off <= 0.0 else p["c"] if 0 < off < 0.95 else p["f"]
        off = spoke_offset(dx, dy, 8)
        return p["b"] if abs(off) < 0.55 else p["f"]

    return per_pixel(tone)


def paint_undershot_rim() -> Image.Image:
    """Paddle, gap, paddle, gap counted inwards from the tile edge, so it reads the same both ways."""
    p = WET_OAK
    rng = random.Random("undershot_rim")

    def tone(x: int, y: int) -> RGBA:
        k = edge_distance(x, y)
        near = k in (y, x)
        key = {0: "a", 1: "c", 2: "f", 3: "e", 4: "a", 5: "c", 6: "b", 7: "b"}[k]
        if k < 6 and not near:
            key = {"a": "b", "c": "d"}.get(key, key)
        if key == "b" and rng.random() < 0.3:
            key = "c"
        return p[key]

    return dots(per_pixel(tone), {**p, "g": (92, 104, 58, 255)}, {"g": ((5, 1), (11, 14), (10, 4), (1, 9), (14, 6), (4, 10))})


def paint_overshot_face() -> Image.Image:
    p = {**WET_OAK, "u": MACHINE["u"], "v": MACHINE["v"]}

    def tone(x: int, y: int) -> RGBA:
        dx, dy, r, _ = polar(x, y)
        if r < 2.3:
            return p[lit(dx, dy, "abc")]
        if r >= 8.3:
            return p["f"]
        if r >= 7.2:
            return p[lit(dx, dy, "abc")]
        if r >= 4.9:
            # Bucket boards lean back from the radius.
            pitch = 2 * math.pi / 12
            lean = (math.atan2(dy, dx) - 0.28 * (r - 4.9)) % pitch
            return p["a"] if lean < pitch * 0.45 else p["e"]
        if r >= 4.1:
            return p[lit(dx, dy, "bcd")]
        return p["b"] if abs(spoke_offset(dx, dy, 8)) < 0.55 else p["f"]

    img = per_pixel(tone)
    return dots(img, p, {"u": ((9, 2), (12, 4)), "v": ((10, 2), (13, 6))})


# Buckets on a 4 px grid, split by the middle shroud, so sides and top agree.
BUCKET = ("aaaa", "affe", "afvc", "dccc")
BUCKET_WET = ("aaab", "affe", "auvc", "dccc")


def paint_overshot_rim() -> Image.Image:
    img = Image.new("RGBA", (16, 16), WET_OAK["b"])
    palette = {**WET_OAK, "u": MACHINE["u"], "v": MACHINE["v"]}
    for row in range(4):
        for col in range(4):
            stamp(img, palette, BUCKET_WET if (row * 3 + col) % 4 == 1 else BUCKET, col * 4, row * 4)
    return img


def paint_windmill_sail() -> Image.Image:
    """Four sails set crosswise: a spar on each diagonal, canvas on its clockwise side, battens every 3 px."""
    p = {**OAK, **CLOTH}

    def tone(x: int, y: int) -> RGBA:
        dx, dy, r, _ = polar(x, y)
        if r < 2.0:
            return p[lit(dx, dy, "abd")]
        pitch = math.pi / 2
        angle = (math.atan2(dy, dx) - math.pi / 4 + 0.22) % pitch - 0.22
        across, along = r * math.sin(angle), r * math.cos(angle)
        if angle < math.pi / 2 - 0.22 and abs(across) < 0.6:
            return p["b"]
        if 0.6 <= across < 5.2 and along > 2.4:
            if int(along + 0.4) % 3 == 0:
                return p["c"]
            return p["1" if across < 2 else "2" if across < 4 else "3"]
        return p["f"]

    return per_pixel(tone)


WINDMILL_FRAME = art(
    "ffabffffacffffab",
    "ffbcfeffacffefbd",
    "aaabaaaaabaaaaba",
    "bdddcbbdddcbbdcd",
    "fecdfeffadffefbd",
    "ffacffffacffffac",
    "ffbdffffacffffbd",
    "aaabaaaaabaaaaba",
    "bcddcccdddccccdd",
    "ffacffffacffffac",
    "feacffefadffefbd",
    "ffbdffffacffffac",
    "aaabaaaaabaaaaba",
    "cdddbccdddcbccdd",
    "ffacfeffacffefac",
    "ffbdffffacffffbd",
)

# ---------------------------------------------------------------------------
# Power: hand crank, whim, gearbox
# ---------------------------------------------------------------------------

GEARBOX_FRAME = art(
    "aaaaaaaaaaaaaaab",
    "abbbbbcbbbbbbbcd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "acffffffffffffbd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "acffffffffffffbd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "abffffffffffffcd",
    "accbbccbbbbccbcd",
    "bddddddddddddddd",
)
GEAR_FACE = (
    ".....ab.....",
    ".ab..bc..ab.",
    ".bbbabbbabc.",
    "..bbccccbb..",
    "..bceeeecb..",
    "abbceadecbbc",
    "bcbcebdecbcd",
    "..bceeeecc..",
    "..bbccccbc..",
    ".abbbbbbbcc.",
    ".bc..bc..cd.",
    ".....cd.....",
)

GEARBOX_END_OVER = art(
    "M..............M",
    "................",
    "................",
    "................",
    ".....HLLLLM.....",
    "....HLDDDDMM....",
    "....LDKKKKLM....",
    "....LDKKKKLM....",
    "....LDKKKKLM....",
    "....LDKKKKLD....",
    "....MMLLLLMD....",
    ".....MMMDDD.....",
    "................",
    "................",
    "................",
    "M..............M",
)

# The stump shows rows 6-15 on its sides and columns/rows 2-13 on top.
HAND_CRANK_OVER = art(
    "................",
    "................",
    "..aaaaaaaaaaaa..",
    "..a..........d..",
    "..a..........d..",
    "..a..HLLLLM..d..",
    "..a..LDDDDM..d..",
    "..a..LDKKLM..d..",
    "..a..LDKKLM..d..",
    "..a..MLLLMD..d..",
    "..a..MDDDDD..d..",
    "..a..........d..",
    "..a..........d..",
    "..dddddddddddd..",
    "................",
    "................",
)

WHIM_ROPE = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "yYyyYyyYyyYyyYyy",
    "wWYwWYwWYwWYwWYw",
    "yyYyyYyyYyyYyyYy",
    "WwYWwYWwYWwYWwYW",
    "................",
)


def paint_post(seed: str, columns: str) -> Image.Image:
    """Round timber: per-column tone with vertical cracks."""
    rng = random.Random(seed)
    grid = [[key] * 16 for key in columns]
    for x in range(16):
        y0, length = rng.randrange(16), rng.randint(3, 7)
        for y in range(y0, y0 + length):
            grid[x][y % 16] = chr(min(ord(grid[x][y % 16]) + 1, ord("e")))
    return per_pixel(lambda x, y: OAK[grid[x][y]])


# ---------------------------------------------------------------------------
# Power: trip hammer, stamp mill, millstone, saw
# ---------------------------------------------------------------------------

# Rows 0-4 are the sides of the block, rows 5-10 / columns 5-10 its polished sole.
TRIP_HAMMER_HEAD = art(
    "LLLLLHLLLLMLLLLL",
    "MMDMMLMMDMDMMMDM",
    "MMMMMLMMMMDMDMMM",
    "DMMDMLMDMMDMMMMD",
    "DDDDDMDDDDJDDDDD",
    "MLLMMPHHHPLMLLMM",
    "MMMDMHpPPHLMMMDM",
    "MDMMMHPPHPLMMMMM",
    "MMMMMHPHPPLMDMMM",
    "MMDMMPHPPpLMMMMM",
    "DDDDDLLLLLMDDDDD",
    "LLMLLLLMLLLLLLML",
    "MMMMDMMMMDMMMMMM",
    "MDMMMMMMMMMMMDMM",
    "MMMMMDMMMDMMMMMD",
    "JJJDJJJJJJJDJJJJ",
)
HAMMER_IRON = {**IRON, "P": (188, 191, 198, 255), "p": (222, 225, 230, 255)}

STAMP_MILL_TOP = art(
    "aaaaaaaaaaaaaaab",
    "abbbbcbbbbbcbbcd",
    "abffffffffffffcd",
    "abaaaaaaaaaaaacd",
    "abccbcccbbcccbcd",
    "abddddddddddddcd",
    "abHLLDHLLDHLLDcd",
    "abLacDLacDLacDcd",
    "abLcdDLcdDLcdDcd",
    "abMDDJMDDJMDDJcd",
    "abffffffffffffcd",
    "abaaaaaaaaaaaacd",
    "abddddddddddddcd",
    "abffffffffffffcd",
    "accbbbccccbbcccd",
    "bddddddddddddddd",
)
STAMP_MILL_FRONT = art(
    "aaaaaaaaaaaaaaab",
    "bbcbbbbbccbbbbbd",
    "acddddddddddddbd",
    "acfacffacffacfbd",
    "acaaaaaaaaaaaabd",
    "acddddddddddddbd",
    "acfacffacffacfbd",
    "acfacfHLMDfacfbd",
    "acfacfLMMDfacfbd",
    "acHLMDLMDDHLMDbd",
    "acLMMDJJJJLMMDbd",
    "acLMDDffffLMDDbd",
    "ssJJJJssstJJJJst",
    "stttsttottsttttn",
    "ottottttoottoton",
    "nnonnnnonnnnonnn",
)
STAMP_MILL_SIDE = art(
    "aaaaaaaaaaaaaaab",
    "bbcbbbbbccbbbbbd",
    "acffffeacdffffbd",
    "acffffeacdffffbd",
    "acaaaaaacaaaaabd",
    "acddddbacddddcbd",
    "acffffeacdffffbd",
    "acffffeacdffffbd",
    "acaaaaaacaaaaabd",
    "acddddbacddddcbd",
    "acffffHLMDffffbd",
    "acffffLMDDffffbd",
    "ssttssJJJJstssst",
    "sttottsttttotttn",
    "ottttoottottooon",
    "nnnonnnnnonnnnnn",
)

# Rows 1-7 are the runner stone, row 8 the gap, rows 9-15 the bed stone.
MILLSTONE_SIDE = art(
    "tstttsttttstttst",
    "ssstssssstssstss",
    "ttnttottnttottnt",
    "tonttttottttottt",
    "ttttnttttnttttnt",
    "ottotttotttottto",
    "oottoontoottoono",
    "nonnnonnnnonnnon",
    "zzzzzzzzzzzzzzzz",
    "sstssssstsssstss",
    "tttnttttnttttntt",
    "ttottttottnttttt",
    "tnttttnttttottnt",
    "ttttottttotttttt",
    "oototoottooototo",
    "nnonnnnnonnnnonn",
)
MILLSTONE_TOP = art(
    "oooooooooooooooo",
    "oottsssssssssttn",
    "ottssstnsssntttn",
    "otsnttttnttnttsn",
    "ossttnttnttntttn",
    "ossttntttntntnon",
    "osnnttnnnnttnttn",
    "ostttnnKKnnttton",
    "ostttnKKKnntttnn",
    "osttnnnKKnnnntton"[:16],
    "osnntntnnnttttnn",
    "osttntntttntttnn",
    "ottntttnttttntnn",
    "otttnttnttttonnn",
    "ottttttntttonnnn",
    "nnnnnnnnnnnnnnnn",
)

SAW_TABLE_OVER = art(
    "................",
    "......afff......",
    "......aKKe......",
    ".M....aKKe....M.",
    ".J....aKKe....J.",
    "......aKKe......",
    ".....yaKKe......",
    "......aKKey.....",
    "....y.aKKe......",
    "......aKKe.y....",
    "......aKKey.....",
    ".M...yaKKe....M.",
    ".J....aKKe....J.",
    "......aKKe......",
    "......addd......",
    "................",
)
# The model only shows rows 0-3; the rest is the same blade seen whole.
SAW_BLADE = art(
    "KKHKKKHKKKHKKKHK",
    "KHLMKHLMKHLMKHLM",
    "HLLLHLLLHLLLHLLL",
    "MLMMMMLMMMMLMMMM",
    "LLLHLLLLLLHLLLLL",
    "MMLLMMMMLLLMMMML",
    "MMMMMLLLMMMMLLMM",
    "LMMMMMMMMMLMMMMM",
    "MMLLLMMMMMMMLLLM",
    "MMMMMMMLLLMMMMMM",
    "LLMMMMMMMMMMMMLL",
    "MMMDDMMMMMMDDMMM",
    "MMMDKLMMMMMDKLMM",
    "MMMMLLMMMMMMLLMM",
    "DDDDDDDDDDDDDDDD",
    "JJJJJJJJJJJJJJJJ",
)

# ---------------------------------------------------------------------------
# Power: chain pump, winch
# ---------------------------------------------------------------------------

STRAPS = art(
    "................",
    "LLLLLLLLLLLLLLLM",
    "DHDDDDHDDHDDDDHD",
    "ffffffffffffffff",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "LLLLLLLLLLLLLLLM",
    "DHDDDDHDDHDDDDHD",
    "ffffffffffffffff",
    "................",
)
CHAIN_PUMP_SPOUT = art(
    "................",
    "................",
    "................",
    "................",
    "...eeeeeeeeee...",
    "...eaaaaaaaae...",
    "...eaKKKKKKde...",
    "...ebKKKKKKde...",
    "...ebKKvvKKde...",
    "...ecvuuuuvde...",
    "..eabbbbubbbbe..",
    "..edddddvddddf..",
    "....fxxXuXxff...",
    ".....xxXvxX.....",
    ".....xXXuxX.....",
    "....xxxXXxxX....",
)
CHAIN_WHEEL = (
    "...LM..LM...",
    ".LMDJLMDJLM.",
    ".MJabbbbcMJ.",
    ".DabbccbbcL.",
    "LMbbeeeeccJM",
    "MJbceHLebcLD",
    "LMbceMDeccJM",
    "MJbbeeeeccLD",
    ".LbbbccbbcJ.",
    ".MJcbbccdLM.",
    ".DJLMDJLMDJ.",
    "...MD..MD...",
)

WINCH_SIDE_OVER = (
    "...abbbbc...",
    ".abbbbbbbbc.",
    ".bdddddddcc.",
    "abbbbccbbbbc",
    "bbbHLLLMbbcc",
    "ddcLJJJDcddd",
    "bbbLJHJDbbbc",
    "bbcLJJJDbbcd",
    "dddMDDDDcddd",
    ".bbbbbcbbcd.",
    ".cdccccccdd.",
    "...ccddde...",
)


def paint_winch_top() -> Image.Image:
    img = paint(MACHINE, GEARBOX_FRAME)
    px = img.load()
    across = "eWwYyyYYYwwWe"  # light over the round of the drum, row 2 to 13
    darker = {"y": "Y", "Y": "w", "w": "W", "W": "e", "e": "e"}
    for y in range(2, 14):
        tone = across[y - 2]
        for x in range(3, 13):
            turn = (x + (y > 7)) % 3
            px[x, y] = MACHINE[tone if turn else darker[tone]]
        for x, key in ((2, "a"), (13, "c")):
            px[x, y] = MACHINE["f" if y in (2, 13) else "d" if y > 10 else key]
    return img


WINCH_FRONT_OVER = (
    "wYyYyYYyYYyw",
    "WwYwYwYYwYwW",
    "eeeeeewweeee",
    "ffffffyWffff",
    "ffffffYWffff",
    "fffffHHLMfff",
    "ffffffLMffff",
    "ffLfffLMDfff",
    "fHLDfffLMDff",
    "fLMDffHLMDff",
    "ffLLHLLMDfff",
    "fffMMMDDffff",
)

# ---------------------------------------------------------------------------
# Power: woodworking bench, barrel
# ---------------------------------------------------------------------------

BENCH_TOP_OVER = art(
    "................",
    "..........e.....",
    "..yy......e.....",
    ".y..y.....e.....",
    ".y.YY.....e.....",
    "..Y.......e.....",
    ".....eeeeeeee...",
    "............yy..",
    "...........y..Y.",
    ".......yY....Y..",
    "......y..Y.LLLLL",
    ".......YY..LffDD",
    "...........LfHMf",
    ".yy........LfMDf",
    "y..Y.....ddLbbcM",
    "..Y......ddDDDDD",
)
BENCH_SIDE = art(
    "aaaaabaaaaaaabaa",
    "bbbcbbbbbbbccbbb",
    "ccbbbbbccbbbbbbc",
    "eeeeeeeeeeeeeeee",
    "abdfffffffffabdf"[:3] + "fbbbfffbcf" + "abd",
    "abd" + "fbfbfffbcf" + "abd",
    "acd" + "fbbbfffbcf" + "abd",
    "abd" + "fHLMfffMDf" + "acd",
    "abd" + "fHLMfffHLf" + "abd",
    "abd" + "fLHLfffHLf" + "abd",
    "bcd" + "fHLffffHLf" + "abd",
    "abd" + "ffHffffLHf" + "abd",
    "aaa" + "aaabaaaaba" + "aac",
    "bcb" + "ddcdddddcd" + "bcd",
    "abd" + "ffffffffff" + "abd",
    "bcd" + "ffffffffff" + "bcd",
)

BARREL_HOOPS = art(
    "eeeeeeeeeeeeeeee",
    "................",
    "MMLLHHLLLLMMMMDD",
    "DDMMLMMMMHJMDDDJ",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "MMLLHHLLLLMMMMDD",
    "DDMMLHJMMMMMDDDJ",
    "................",
    "eeeeeeeeeeeeeeee",
)
BARREL_END = art(
    "ffffMMLLLLMMffff",
    "ffMLaaabaaaaMMff",
    "fMabfeeeeeefbcMf",
    "fLafbbebbbebfcDf",
    "Mbfabbebbbebbfcd"[:15] + "D",
    "LaebbcebcbebbeCD".replace("C", "b"),
    "LaebbbeffbebceCD".replace("C", "b"),
    "Laecbbfaafebbecd"[:15] + "D",
    "LbebbbfbdfebbecD",
    "LaebcbeffbebbebD",
    "MbebbbebbbebcecD",
    "MbfbbbebcbebbfcD",
    "fMcfbbebbbebfcDf",
    "fMbcfeeeeeefccDf",
    "ffMMcbccbcccDDff",
    "ffffDDDDDDDDffff",
)

# ---------------------------------------------------------------------------
# Power: items
# ---------------------------------------------------------------------------

WOODEN_GEAR = art(
    "......kkkk......",
    "..kk.kHHLk.kk...",
    ".kHLkkHLMkkHLk..",
    ".kLHHHHLLLLLMMk.",
    "..kHHLLLLLLLMk..",
    ".kkHLLMMMMLLMkk.",
    "kHHHLMkkkkHLLLMk",
    "kHLLLMk..kHLLMMk",
    "kLLLLMk..kHLMMMk",
    "kMMMLMkkkkHLMDDk",
    ".kkLLLHHHHLMDkk.",
    "..kLLLLLLMMMDk..",
    ".kHLMLLLLMMDMMk.",
    "..kMkkLLMkkMDk..",
    "...k.kMMDk.kk...",
    "......kkkk......",
)
WHEEL_PADDLE = art(
    "................",
    ".kkkkkkkkkkkkkk.",
    "kHHHHHLHHHHHHHLk",
    "kHLLLLLLMMLLLLMk",
    "kHLMMLLLLLLLLLMk",
    "kLLLLLLLLLMMMLMk",
    "kMDDMMDDDMMDDMDk",
    "kHHHLHHHHHLHHHLk",
    "kHLLLLLMMLLLLLMk",
    "kLMMLLLLLLLMMLMk",
    "kMMMMMMMMMMMMMDk",
    ".kkkkkHLLMkkkkk.",
    ".....kHkkMk.....",
    ".....kHLLMk.....",
    ".....kMMMDk.....",
    "......kkkk......",
)
BARREL_STAVE = art(
    "....kkk....kkk..",
    "...kHMk...kHMk..",
    "...kDDk...kDDk..",
    "..kHLMk..kHLMk..",
    "..kHLMk..kHLMk..",
    ".kHLLMk.kHLLMk..",
    ".kHLMk..kHLMk...",
    ".kHLMk..kHMLk...",
    ".kHMLk..kHLMk...",
    ".kHLMk..kHLMk...",
    ".kHLLMk.kHLLMk..",
    "..kLLMk..kLLMk..",
    "..kLLMk..kLLMk..",
    "...kDDk...kDDk..",
    "...kLMk...kLMk..",
    "....kkk....kkk..",
)
BARREL_HOOP = art(
    "................",
    "................",
    "....kkkkkkkk....",
    "..kkDDDMMDDDkk..",
    ".kDDJkkkkkkJDDk.",
    "kLJkk......kkJDk",
    "kHLk........kDDk",
    "kHLMk......kMDJk",
    "kHLLMkkkkkkMMDJk",
    "kLHLLLHkMMMMDDJk",
    ".kLHLLLHkMMMDJk.",
    "..kkHLLLMMMDkk..",
    "....kkkkkkkk....",
    "................",
    "................",
    "................",
)
BELT = {**LEATHER, "k": K, "y": ROPE["a"]}
DRIVE_BELT = art(
    "................",
    "....kkkkkkkk....",
    "..kkaaaabbbbkk..",
    ".kaadeeeeeedbbk.",
    "kaadeaaabbbedbbk",
    "kadeabeeeebcedbk",
    "kadeabeddebcedbk",
    "kaadeabbbccedbbk",
    "kbaaddeeeeddbbck",
    "kbbaaabkabbbbcck",
    "kbbbbykybbbbccdk",
    "kbbbbbykbbbbccdk",
    "kcbbbykybbbcccdk",
    ".kcbbbykbbcccdk.",
    "..kkcbbkbcccdk..",
    "....kkkkkkkkk...",
)


def paint_wheel_spoke() -> Image.Image:
    """Two squared bars, each with a pale narrow tenon at its upper end."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    palette = {**WOOD, "y": SPLIT_WOOD["a"], "Y": SPLIT_WOOD["p"]}
    for x, y in ((8, 0), (12, 5)):
        stamp(img, palette, (".kk",), x, y)
        for i in range(1, 3):
            stamp(img, palette, ("kyYk",), x - i + 1, y + i)
        stamp(img, palette, ("kkLMk",), x - 3, y + 3)
        for i in range(4, 9):
            stamp(img, palette, ("kHLMk",), x - i, y + i)
        stamp(img, palette, ("kLMk", ".kk."), x - 8, y + 9)
    return img


# ---------------------------------------------------------------------------
# Fluids: jars, wooden vessels
# ---------------------------------------------------------------------------

def paint_earthen_jar() -> Image.Image:
    """The wall is columns 4-11, rows 6-15; soot gathers towards the foot."""
    img = ware(RED_WARE, "earthen_jar", speck=0.02, glint=0.0, mottle=0.34)
    img = step(img, RED_WARE, "abcde", lambda x, y: (y == 9) + (x in (10, 11)) + (y == 15) - (y == 6))
    soot = art(*[""] * 11, "...s......s.....", ".s..s...ss...s..", "s.sss.sss.s.s.ss", "ssdsssssdssssdss", "ddsddsdddsdddsdd")
    return over(img, {"s": RED_WARE["s"], "d": (84, 46, 36, 255)}, soot)


GLAZE_RUNS = art(
    "bbbbbabbbbbbabbb",
    "bcbbbbbbcbbbbbbc",
    "bbbabbbbbbbabbbb",
    "bbbbbcbbbabbbbcb",
    "abbbbbbbbbbbbbbb",
    "bbbcbbabbbbcbbab",
    "awwaaaawwaaaaawa",
    "bwbbbabbbwbbabbb",
    "bbbbcbbwbbbbcbbb",
    "bcbbbbbbbbcbbbbc",
    "bbbabbbbbbbbabbb",
    "cbbbbcbbbcbbbbcb",
    "dbbcdbbd.dbbcd.d",
    ".cbd.cbd..cbd...",
    ".dbd.dwd..dbd...",
    "..d...d....d....",
)

WOODEN_BUCKET_HOOP = art(
    *[""] * 8,
    "................",
    "eeeeeeeeeeeeeeee",
    "xyxxyxxxyxxyxxyx",
    "zxxzxxzzxxzxxzxx",
    "eeeeeeeeeeeeeeee",
    *[""] * 3,
)
WITHY = {"x": SPLIT_WOOD["b"], "y": SPLIT_WOOD["r"], "z": SPLIT_WOOD["B"], "e": SPLIT_WOOD["D"]}

RUSTY = pal(h=(176, 118, 82), l=(128, 88, 70), m=(100, 68, 56), d=(74, 50, 44), r=(150, 82, 46), e=(30, 20, 15))
RUSTY_HOOPS = art(
    "................",
    "................",
    "................",
    "lhllrlhlllrllhll",
    "dmrdmmdmrmdmmdrm",
    "eeeeeeeeeeeeeeee",
    "................",
    "................",
    "................",
    "................",
    "................",
    "llhlllrlhlllrhll",
    "mrdmmdmmdrmdmmdm",
    "eeeeeeeeeeeeeeee",
    "................",
    "................",
)

LYE = {**LYE_WOOD, "g": (150, 153, 150, 255), "G": (124, 128, 127, 255), "p": (218, 198, 158, 255), "P": (112, 92, 66, 255)}
LEACHING_OVER = art(
    "................",
    ".....g......g...",
    "..p..g..p...gp..",
    "..P.gg..P...gP..",
    "....gG......gg..",
    "....g........g..",
    ".g..g....g...g..",
    ".gg.......g..G..",
    ".gg.......g.....",
    ".gG...g..gg.....",
    "..g...gg.Gg..g..",
    "..g...Gg..g..gg.",
    "..p...gp......p.",
    "gGPggGgPGggGggPG",
    "GggGgGGgGgGGgGgG",
    "................",
)

SETTLING = {**OAK, **pal(m=(122, 92, 58), n=(98, 72, 45), q=(76, 55, 35), y=(196, 172, 128))}
SETTLING_OVER = art(
    *[""] * 10,
    "..n....nn.....n.",
    "nnmnnyynmnnnynmn",
    "mnnmmnmmnnmmmnnm",
    "nnqnnnnqnnnnqnnn",
    "nqnnqnnnnqnnnnqn",
    "qqqqqqqqqqqqqqqq",
)

# ---------------------------------------------------------------------------
# Fluids: stoneware
# ---------------------------------------------------------------------------


def paint_stoneware_vat() -> Image.Image:
    """Rim roll at rows 2-3, two throwing rings; wall is rows 2-15."""
    img = ware(SALT_GLAZE, "stoneware_vat", speck=0.07, glint=0.035)
    return step(img, SALT_GLAZE, "wabcde", lambda x, y: {2: -1, 3: 1, 9: 1, 14: 1, 15: 2}.get(y, 0))


SALT = pal(_1=(252, 252, 250), _2=(230, 232, 232), _3=(204, 204, 202))
SALT_CRUST = art(
    "1121112111221112",
    "1213.2112.312112",
    "21....3......312",
    "12............21",
    "113..........211",
    "21............31",
    "12...........211",
    "113...........12",
    "21............31",
    "112..........311",
    "1213........3121",
    "2112113211211211",
    "121.3.21.3.21312",
    "21.....3.....311",
    "1123.23...321121",
    "2111121121112112",
)

GLINT = {**GREY_WARE, "1": (255, 255, 255, 255), "2": (222, 232, 238, 255), "3": (182, 196, 206, 255)}
CRYSTAL_BITS = {
    "big": (".12.", "1123", "2133", ".33."),
    "small": (".1.", "123", ".3."),
    "chip": ("12", "23"),
}


def paint_crystallising_pond() -> Image.Image:
    img = ware(GREY_WARE, "crystallising_pond", speck=0.0, glint=0.0, mottle=0.22)
    img = step(img, GREY_WARE, "wabcde", lambda x, y: (y == 15) - (y in (0, 8)))
    for bit, x, y in (("small", 3, 3), ("big", 10, 4), ("chip", 6, 10), ("small", 12, 11), ("chip", 1, 13), ("chip", 7, 1)):
        stamp(img, GLINT, CRYSTAL_BITS[bit], x, y)
    return img


RETORT_KEYS = "wabcdezZ"
RETORT = {**SALT_GLAZE, "z": (58, 47, 38, 255), "Z": (38, 32, 28, 255)}


def paint_retort() -> Image.Image:
    """Body is rows 5-15; the soot line wanders between rows 9 and 12."""
    img = ware(RETORT, "retort", speck=0.05, glint=0.015)
    line = (10, 10, 9, 9, 10, 11, 11, 10, 9, 9, 10, 11, 12, 11, 10, 10)

    def soot(x: int, y: int) -> int:
        below = y - line[x]
        return (1 if y >= 5 else 0) + (y == 5) + (0 if below < 0 else min(below, 4) + 1)

    return step(img, RETORT, RETORT_KEYS, soot)


TOWER = {**SALT_GLAZE, **pal(K=(20, 19, 21), J=(38, 37, 42), M=(62, 62, 70), L=(92, 93, 104))}
TOWER_OVER = art(
    "................",
    "................",
    "...eeeeeeeeee...",
    "...eddddddddw...",
    "...edKJbKMbKw...",
    "...edMLbJKbJw...",
    "...edJMbMLbMw...",
    "...edccccccca...",
    "...edKJbKJbKw...",
    "...edLMbJMbLw...",
    "...edMJbKLbJw...",
    "...edccccccca...",
    "...edJKbMJbKw...",
    "...ewwwwwwwww...",
    "................",
    "................",
)


def paint_absorption_tower() -> Image.Image:
    img = ware(SALT_GLAZE, "absorption_tower", speck=0.06, glint=0.03)
    img = step(img, SALT_GLAZE, "wabcde", lambda x, y: {0: -1, 1: 0, 14: 1, 15: 2}.get(y, 0) + (x > 13) - (x == 0))
    return over(img, TOWER, TOWER_OVER)


# ---------------------------------------------------------------------------
# Fluids: metal tanks
# ---------------------------------------------------------------------------

LEAD_PAL = {**LEAD, "S": (188, 197, 208, 255), "T": (164, 174, 188, 255)}
LEAD_TANK = art(
    "LLLLHLLLLLLLHLLL",
    "LMMMMMMSTDMMMMMD",
    "LMMMMMMSSDMMMMMD",
    "LMMDDMMTSDMMMMMD",
    "LMDMMLMSSJMMMMMD",
    "LMDMMLMSTDMMDDMD",
    "LMMLLMMSSDMDMMLD",
    "LMMMMMMTSDMDMMLD",
    "LMMMMMMSSJMMLLMD",
    "LMMMMMMSTDMMMMMD",
    "LMMMDDMTSDMMMMMD",
    "LMMDMMLSSDMMMMMD",
    "LMMDMMLSTDMDDMMD",
    "LMMMLLMSSJDMMLMD",
    "LMMMMMMTSDMLLMMD",
    "DDDDDJDDDDDDDDJD",
)

IRON_TANK = art(
    "LLLLLLLLLLLLLLLM",
    "LMMMMMMMMMMMMMMD",
    "LMMMMMMMMMMMMMMD",
    "LMMMDDDDDDDDMMMD",
    "LMMDMMMMMMMMLMMD",
    "LMMDMMMLLMMMLMMD",
    "LMMDMMLMMMMMLMMD",
    "LMMDMMMMMMMMLMMD",
    "LMMDMMMMMMDMLMMD",
    "LMMDMMMMMDDMLMMD",
    "LMMDMDMMMMMMLMMD",
    "LMMDMMMMMMMMLMMD",
    "LMMMLLLLLLLLMMMD",
    "LMMMMMMMMMMMMMMD",
    "LMMMMMMMMMMMMMMD",
    "MDDDDDDDDDDDDDDJ",
)
TANK_RIVETS = ((2, 1), (6, 1), (9, 1), (13, 1), (2, 5), (13, 5), (2, 9), (13, 9), (2, 13), (6, 13), (9, 13), (13, 13))

# Bell plate on rows 0-9, the water seal on 10-11, the lip of the lower tank below.
GAS_HOLDER = art(
    "LLLLLLLLDLLLLLLL",
    "MMMMMMMMJLMMMMMM",
    "MMMMMMMMJLMMMMMM",
    "MMMMLLMMJLMMMDMM",
    "MMMLMMMMJLMMDDMM",
    "MMMMMMMMJLMMMMMM",
    "MMMMMDMMJLMMMMMM",
    "MMMMDDMMJLMMLLMM",
    "MMMMMMMMJLMMMMMM",
    "DDDDDDDDJDDDDDDD",
    "vvuvvvvvvuuvvvvv",
    "VVVVvVVVVVVVvVVV",
    "LLLLLLLLLLLLLLLL",
    "MMMMMMMMMMMMMMMM",
    "MMMMMMMMMMMMMMMM",
    "DDDDDDDDDDDDDDDD",
)
HOLDER = {**IRON, "u": (96, 128, 142, 255), "v": (44, 68, 82, 255), "V": (26, 42, 54, 255)}
HOLDER_RIVETS = ((2, 1), (6, 1), (10, 1), (14, 1), (2, 7), (6, 7), (10, 7), (14, 7), (6, 4), (10, 4), (1, 13), (5, 13), (9, 13), (13, 13))

COIL = {"h": (250, 182, 132, 255), **{key: COPPER[key] for key in "lmd"},
        "e": (66, 34, 22, 255), "g": (92, 164, 132, 255), "G": (56, 114, 92, 255)}
# Coil turns are the boxes at rows 2-3, 7-8 and 12-13; the core shows between them.
CONDENSER = art(
    "dmmdmmmmdmmmgmmd",
    "eeedeeeeeedeGeee",
    "hhlhhhhlhhhhlhhh",
    "lmllmllllmlllmll",
    "eeeeeeeeeeeeeeee",
    "mmgmmdmmmmmdmmmm",
    "mdGgmmmmdmmmmmgm",
    "hhhhlhhhhhlhhhhl",
    "llmlllmlgllmllll",
    "eeeeeeeeGeeeeeee",
    "mmmdmmmmgmmmdmmm",
    "mdmmmmdmmmmmmmmd",
    "hlhhhhhhlhhhhhlh",
    "llllmlllllmlllml",
    "eeeeeeeeeeeeeeee",
    "mmmmdmmmmmgGmmmm",
)

# ---------------------------------------------------------------------------
# Fluids: pipes, pump, valves
# ---------------------------------------------------------------------------


def pipe_cross(palette: Palette, tones: str, collar: dict[int, str], seed: str, wear: dict[str, str] | None = None) -> Image.Image:
    """Two crossing cylinders. `tones` is the profile across the pipe (index 0-15);
    `collar` replaces the profile on rings counted from the open ends."""
    rng = random.Random(seed)

    def tone(x: int, y: int) -> RGBA:
        across, along = (x, y) if abs(x - 7.5) < abs(y - 7.5) else (y, x)
        ring = min(along, 15 - along)
        key = collar.get(ring, tones)[across]
        if wear and key in wear and rng.random() < 0.13:
            key = wear[key]
        return palette[key]

    return per_pixel(tone)


#                  0123456789abcdef
PIPE_CERAMIC = "ccccbbabcdddcccc"
PIPE_CERAMIC_COLLAR = "bbbbbbwabcccbbbb"
PIPE_LEAD = "MMMMMLHLMDDDMMMM"
PIPE_LEAD_WIPE = "LLLLLSSSTMMMLLLL"
PIPE_CAST = "DDDDMLHMMDJJDDDD"
FLANGE_FACE = "MHMMHMHLMHMMHMMM"
FLANGE_BACK = "MMMMMMLMMDDDMMMM"
FLANGE_SHADE = "JJJJJJDJJJJJJJJJ"
PIPE_GAS = "KKKKKKJHDKKKKKKK"
PIPE_GAS_TAR = "KKKKKTUTTKKKKKKK"

PUMP = {**CAST_IRON, **BRASS}
# Body: rows 4-15. Flange: columns and rows 5-10. Rod: columns 6-9, rows 0-3.
PUMP_MAP = art(
    "MMMMMMBGggMMMMMM",
    "MMMMMMBGgqMMMMMM",
    "LLLLLLBGgqLLLLLL",
    "LMMMMMGggqMMMMMD",
    "LLLLHLLLLLLLLLLM",
    "LMMMMHLLLLMDMMMD",
    "LMMMLLHDDHMDDMMD",
    "LMDMLMDJJDMDDMMD",
    "LMMMLMDJJDMDDMMD",
    "LMMMLLHDDHMDDDMD",
    "LMMMMMDDDDDDMMMD",
    "JJJJJJJJJJJJJJJJ",
    "BBGBBGGBBGGGBGGg",
    "GgGGgGGgGGgGggGg",
    "qqqqqqqqqqqqqqqq",
    "LMHMMMHMMHMMMHMD",
)

VALVE_PAL = {**CAST_IRON, **REDSTONE, "W": (92, 12, 10, 255)}
# Handwheel rim at rows 0-1, columns 4-11; bright stem below it.
HANDWHEEL = art(
    "...WPRPPRRRRW...",
    "...WRrrRRrrrW...",
    "....WWWHLWWW....",
    ".......HL.......",
    ".......LM.......",
    *[""] * 11,
)
ACTUATOR = art(
    "................",
    "......JJJJ......",
    "......RRRr......",
    "......RPPr......",
    "......RPRr......",
    "......rrrW......",
    *[""] * 10,
)

# ---------------------------------------------------------------------------
# Fluids: brickwork
# ---------------------------------------------------------------------------


def soot_over(img: Image.Image, amount: Callable[[int, int], float]) -> Image.Image:
    out = img.copy()
    px = out.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = mix(px[x, y], (30, 24, 23, 255), amount(x, y))
    return out


def paint_chimney() -> Image.Image:
    """Flue mouth is the ring 2-3 px in; soot fades down from the top and in from the bore."""
    rng = random.Random("chimney")
    down = (0.66, 0.66, 0.62, 0.58, 0.46, 0.4, 0.34, 0.3, 0.26, 0.24, 0.22, 0.2, 0.2, 0.22, 0.3, 0.4)

    def soot(x: int, y: int) -> float:
        middle = max(0.0, 0.16 - 0.04 * abs(x - 7.5))
        return min(0.75, down[y] + middle + rng.choice((0.0, 0.0, 0.08)))

    return soot_over(paint_bricks(), soot)


FLUE_PAL = {**IRON, **pal(_1=(240, 238, 232), _2=(208, 202, 194), _3=(168, 154, 146))}
FLUE_DOOR = art(
    "................",
    "................",
    "....2.12..1.....",
    "...3JJJJJJJJ2...",
    "..2JHLLLLLLLJ1..",
    "...JLMMMMMMDJ2..",
    "..HLMMDDDDMDJ...",
    "..DJLMDMMLMDJ1..",
    "...JLMDMMLMHLL..",
    "..1JLMDMMLMDDJ..",
    "..HLMMLLLLMDJ2..",
    "..DJLMMMMMMDJ1..",
    "..21MDDDDDDDJ12.",
    ".2112JJJJJJJ2112",
    "..12211212121123"[:16],
    "....2..3.2...2..",
)

# ---------------------------------------------------------------------------
# Fluids: filter rack and switches
# ---------------------------------------------------------------------------

FILTER_RACK = {**PALE_OAK, **CLOTH}
FILTER_RACK_MAP = art(
    "aaaaabaaaaaaabaa",
    "bcbbbbbccbbbbbce",
    "acffffffffffffae",
    "ab121212121212be",
    "abaaaaabaaaaaabe",
    "acdcddddcdddcdce",
    "ab131213121312be",
    "ab323132313231ce",
    "ac131213121312be",
    "ab323132313231be",
    "ab131213121312be",
    "ac434243424342ce",
    "abaaaabaaaaaaabe",
    "acddcdddddcdddbe",
    "bcbbbccbbbbbbbce",
    "deeeeeeeeeeeeeef",
)

# Every switch: housing at 5-10 / 5-10, its stem at columns 7-8 above row 5.
FLOAT_SWITCH = {**OAK, **REDSTONE, **pal(_1=(226, 188, 134), _2=(196, 152, 98), _3=(152, 110, 66), z=(40, 26, 17))}
FLOAT_OVER = art(
    ".......zz.......",
    "......z12z......",
    "......z23z......",
    "......z12z......",
    "....zzz23zzz....",
    "....zaaaaabz....",
    "....zabbbcdz....",
    "....zab12cdz....",
    "....zac23bdz....",
    "....zbbRrcdz....",
    "....zcddddez....",
    "....zzzzzzzz....",
    *[""] * 4,
)
HYDRO = {**OAK, **REDSTONE, **pal(_1=(214, 236, 240), _2=(158, 198, 208), _3=(104, 146, 160), w=(246, 240, 220),
                                  W=(214, 202, 172), t=(66, 54, 48), z=(40, 26, 17))}
HYDRO_OVER = art(
    "......zw1z......",
    "......zt2z......",
    "......zw1z......",
    "......zt2z......",
    "....zzzw2zzz....",
    "....z1ttw23z....",
    "....z1wwW23z....",
    "....z1ttw23z....",
    "....z1wwW23z....",
    "....z2ttwRrz....",
    "....z3333r3z....",
    "....zzzzzzzz....",
    *[""] * 4,
)
PRESSURE = {**BRASS, **REDSTONE, **pal(w=(246, 242, 226), W=(210, 202, 178), t=(46, 40, 38), z=(70, 48, 18))}
PRESSURE_SWITCH = art(
    "gggGggggggggGggg",
    "gGggggGggggggggG",
    "zzzzzzzzzzzzzzzz",
    "GBBGBBGBGBBGBBGB",
    "gqggqgqggqgqggqg",
    "ggqzGBBBBGzqgggg",
    "gGqGwwwwWWgqggGg",
    "ggqBwtwwwWgqgggg",
    "gggBwwtwwWgqGggg",
    "gGqBwwwttWgqgggg",
    "ggqGWwwRrWgqgggG",
    "ggqzgggggqzqgggg",
    "gqqqqqqqqqqqqqgg",
    "ggggGggggggGgggg",
    "GgggggggGggggggg",
    "gggggGggggggggGg",
)

# ---------------------------------------------------------------------------
# Fluids: items
# ---------------------------------------------------------------------------

CLOTH_K = {**CLOTH, "k": K}
FILTER_CLOTH = art(
    "................",
    "..kkkkkkkkkkkk..",
    ".k112112112113k.",
    ".k121221221223k.",
    ".k212112112123k.",
    ".k121221221213k.",
    ".k112112112443k.",
    ".k1212212241134k",
    ".k2121122411214k",
    ".k1212224112124k",
    ".k1121241121214k",
    ".k2224412112134k",
    ".k3444444444444k",
    ".k1212121212134k",
    ".k3333333333344k",
    "..kkkkkkkkkkkkk.",
)

CRYSTAL_PAL = {"k": K, **pal(w=(255, 255, 255), a=(232, 238, 243), b=(202, 212, 222), c=(162, 175, 190), d=(120, 134, 152))}
CRYSTALS = art(
    "................",
    "................",
    ".......kk.......",
    "......kwck......",
    ".....kwwbck.....",
    ".....kwabck.kk..",
    "..kk.kwabckkwck.",
    ".kwckkwabckwabck",
    "kwwbckwabckwabck",
    "kwabckkbckwwabdk",
    "kwabkwwkckwabcdk",
    "kwakwwabckwabkkk",
    "kabkwaabbckbkwck",
    "kbckwabbccdkwbck",
    ".kdkabbccddkbcdk",
    "..kkkkkkkkkkkkk.",
)

ASH = {"k": K, **pal(_1=(226, 222, 214), _2=(200, 195, 186), _3=(174, 169, 160), _4=(146, 141, 133), _5=(114, 109, 103),
                    x=(38, 34, 34), X=(66, 60, 58))}
ASH_FLECKS = ((6, 7, "x"), (9, 9, "x"), (10, 9, "X"), (4, 10, "x"), (7, 12, "x"), (8, 12, "X"), (12, 11, "x"), (3, 12, "X"), (12, 13, "x"))

# Round belly and narrow neck of raw_jar; g/G/w is the ash slurry over damp clay.
JAR = {**RAW_CLAY, **pal(g=(196, 194, 188), G=(164, 161, 154), w=(224, 222, 216), q=(134, 130, 123))}
UNFIRED_GLAZED_JAR = art(
    "................",
    ".....kkkkkk.....",
    "....kwXXXXgk....",
    "....kwggggGk....",
    ".....kwgGqk.....",
    ".....kwgGqk.....",
    "...kkwwgggGkk...",
    "..kwwgggGggGqk..",
    ".kwwggwgggggGqk.",
    ".kwgggggggGgGqk.",
    ".kggGgggwggGGqk.",
    ".kgbggGgggGbGqk.",
    ".kabbgbbGgbbcdk.",
    "..kabbbbbbbccdk"[:15],
    "...kkbccccddkk..",
    ".....kkkkkk.....",
)


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_power() -> dict[str, Image.Image]:
    frame = paint(MACHINE, GEARBOX_FRAME)

    def framed(inner: tuple[str, ...]) -> Image.Image:
        img = frame.copy()
        stamp(img, MACHINE, inner, 2, 2)
        return img

    pump_boards = over(planks(OAK, 4, "chain_pump", vertical=True), MACHINE, STRAPS)
    staves = step(planks(OAK, 4, "barrel", vertical=True), OAK, "abcdef", lambda x, y: (x in (0, 1, 14, 15)) + (y in (1, 14)))
    stump = planks(OAK, 8, "hand_crank", vertical=True, shift=3)
    return {
        "wooden_shaft": paint_wooden_shaft(),
        "iron_shaft": paint_iron_shaft(),
        "camshaft_cam": paint(CAM, CAMSHAFT_CAM),
        "flywheel": paint(MACHINE, FLYWHEEL),
        "clutch": paint(MACHINE, CLUTCH),
        "pulley": paint(PULLEY_PAL, PULLEY),
        "gearbox_side": framed(GEAR_FACE),
        "gearbox_end": over(planks(OAK, 4, "gearbox_end"), MACHINE, GEARBOX_END_OVER),
        "hand_crank": over(stump, MACHINE, HAND_CRANK_OVER),
        "animal_whim": over(paint_post("animal_whim", "dcbbaabbbbccbbcd"), MACHINE, WHIM_ROPE),
        "undershot_wheel_face": paint_undershot_face(),
        "undershot_wheel_rim": paint_undershot_rim(),
        "overshot_wheel_face": paint_overshot_face(),
        "overshot_wheel_rim": paint_overshot_rim(),
        "windmill_sail": paint_windmill_sail(),
        "windmill_frame": paint(OAK, WINDMILL_FRAME),
        "trip_hammer_head": paint(HAMMER_IRON, TRIP_HAMMER_HEAD),
        "stamp_mill_top": paint(MACHINE, STAMP_MILL_TOP),
        "stamp_mill_side": paint(MACHINE, STAMP_MILL_SIDE),
        "stamp_mill_front": paint(MACHINE, STAMP_MILL_FRONT),
        "millstone_side": paint(MACHINE, MILLSTONE_SIDE),
        "millstone_top": paint(MACHINE, MILLSTONE_TOP),
        "saw_table": over(planks(OAK, 8, "saw_table", vertical=True), MACHINE, SAW_TABLE_OVER),
        "saw_blade": paint(MACHINE, SAW_BLADE),
        "chain_pump_top": framed(CHAIN_WHEEL),
        "chain_pump_side": pump_boards,
        "chain_pump_front": over(pump_boards, MACHINE, CHAIN_PUMP_SPOUT),
        "winch_top": paint_winch_top(),
        "winch_side": framed(WINCH_SIDE_OVER),
        "winch_front": framed(WINCH_FRONT_OVER),
        "woodworking_bench_top": over(planks(OAK, 8, "bench_top"), MACHINE, BENCH_TOP_OVER),
        "woodworking_bench_side": paint(MACHINE, BENCH_SIDE),
        "barrel_side": over(staves, MACHINE, BARREL_HOOPS),
        "barrel_end": paint(MACHINE, BARREL_END),
    }


def build_fluids() -> dict[str, Image.Image]:
    trough = planks(WET_OAK, 4, "wooden_trough", shift=1)
    cast_pipe = pipe_cross(CAST_IRON, PIPE_CAST, {0: FLANGE_FACE, 1: FLANGE_BACK, 2: FLANGE_SHADE}, "cast_iron_pipe", {"M": "D"})
    gas_iron = {**CAST_IRON, "K": (18, 18, 21, 255), "T": (12, 11, 12, 255), "U": (74, 70, 68, 255)}
    glazed = ware(RED_WARE, "earthen_jar", speck=0.02, glint=0.0, mottle=0.34)
    pan = ware(GREY_WARE, "evaporating_pan", speck=0.05, glint=0.02)
    return {
        "earthen_jar": paint_earthen_jar(),
        "glazed_jar": over(step(glazed, RED_WARE, "abcde", lambda x, y: y > 14), ASH_GLAZE, GLAZE_RUNS),
        "wooden_bucket": over(planks(PALE_OAK, 4, "wooden_bucket", vertical=True, shift=1), WITHY, WOODEN_BUCKET_HOOP),
        "large_barrel": over(planks(DARK_OAK, 4, "large_barrel", vertical=True), RUSTY, RUSTY_HOOPS),
        "stoneware_vat": paint_stoneware_vat(),
        "lead_tank": paint(LEAD_PAL, LEAD_TANK),
        "iron_tank": riveted(paint(IRON, IRON_TANK), IRON, TANK_RIVETS),
        "leaching_tank": over(planks(LYE_WOOD, 5, "leaching_tank"), LYE, LEACHING_OVER),
        "evaporating_pan": over(pan, SALT, SALT_CRUST),
        "crystallising_pond": paint_crystallising_pond(),
        "filter_rack": paint(FILTER_RACK, FILTER_RACK_MAP),
        "settling_tank": over(planks(OAK, 4, "settling_tank"), SETTLING, SETTLING_OVER),
        "retort": paint_retort(),
        "condenser": paint(COIL, CONDENSER),
        "absorption_tower": paint_absorption_tower(),
        "wooden_trough": trough,
        "ceramic_pipe": pipe_cross(BROWN_GLAZE, PIPE_CERAMIC, {0: PIPE_CERAMIC_COLLAR, 1: PIPE_CERAMIC_COLLAR, 2: "eeeeeedeeeeeeeee"}, "ceramic_pipe", {"b": "a", "c": "s"}),
        "lead_pipe": pipe_cross(LEAD_PAL, PIPE_LEAD, {2: PIPE_LEAD_WIPE, 3: PIPE_LEAD_WIPE, 4: "DDDDDMLMDJJJDDDD"}, "lead_pipe", {"M": "L", "L": "M"}),
        "cast_iron_pipe": cast_pipe,
        "pump": paint(PUMP, PUMP_MAP),
        "valve": over(cast_pipe, VALVE_PAL, HANDWHEEL),
        "redstone_valve": over(cast_pipe, VALVE_PAL, ACTUATOR),
        "chimney": paint_chimney(),
        "flue": over(paint_bricks(), FLUE_PAL, FLUE_DOOR),
        "gas_pipe": pipe_cross(gas_iron, PIPE_GAS, {0: PIPE_GAS_TAR, 1: PIPE_GAS_TAR}, "gas_pipe", {"H": "L"}),
        "gas_holder": riveted(paint(HOLDER, GAS_HOLDER), IRON, HOLDER_RIVETS),
        "float_switch": over(planks(OAK, 4, "float_switch"), FLOAT_SWITCH, FLOAT_OVER),
        "hydrometer_switch": over(planks(OAK, 4, "hydrometer_switch"), HYDRO, HYDRO_OVER),
        "pressure_switch": paint(PRESSURE, PRESSURE_SWITCH),
    }


def build_items() -> dict[str, Image.Image]:
    ash = paint(ASH, ORE_CONCENTRATE)
    ash_px = ash.load()
    for x, y, key in ASH_FLECKS:
        ash_px[x, y] = ASH[key]
    return {
        "wooden_gear": paint(WOOD, WOODEN_GEAR),
        "wheel_spoke": paint_wheel_spoke(),
        "wheel_paddle": paint(WOOD, WHEEL_PADDLE),
        "barrel_stave": paint(WOOD, BARREL_STAVE),
        "barrel_hoop": paint({**IRON, "k": K}, BARREL_HOOP),
        "drive_belt": paint(BELT, DRIVE_BELT),
        "filter_cloth": paint(CLOTH_K, FILTER_CLOTH),
        "crystals": paint(CRYSTAL_PAL, CRYSTALS),
        "hearth_ash": ash,
        "unfired_glazed_jar": paint(JAR, UNFIRED_GLAZED_JAR),
    }


def main() -> None:
    power, fluids, items = build_power(), build_fluids(), build_items()
    for name, img in (power | fluids).items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((BLOCK, power | fluids), (ITEM, items)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    for file, group in (("atlas_power_group.png", power), ("atlas_power_group_2.png", fluids | items)):
        save(atlas(list(group.items())), PREVIEW / file)
        print(f"atlas {(PREVIEW / file).relative_to(ROOT).as_posix()}")
    print(f"{len(power) + len(fluids)} blocks, {len(items)} items")


if __name__ == "__main__":
    main()

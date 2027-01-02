#!/usr/bin/env python3
"""Paint the 16x16 textures of the upgraded power, dressing, mineworks and rockbreak models.

Run:  python scripts/paint_upgrade_mech_textures.py
Writes textures/block/mech_*.png and the two layers of item/tailings, and labelled atlases at
scripts/_texture_inspect/atlas_upgrade_mech*.png. The models that use them are built with
scripts/model_kit/mech.py.

Materials come as three sheets each:
  mech_<name>_beam    strips along the grain for beams 6, 4, 3, 2 and 1 texels wide (rows 0, 6, 10, 13, 15),
                      each with its own lit and shaded edge
  mech_<name>_end     the matching end faces: 6x6 at (0, 0), 4x4 at (6, 0), 3x3 at (10, 0), 2x2 at (13, 0),
                      1x1 at (15, 0) and 8x8 at (0, 8)
  mech_<name>_boards  a tiling face of boards or plate
Palettes are the ones the rest of the mod uses.
"""
from __future__ import annotations

import math
import random

from PIL import Image

from paint_forge_group_textures import ROCK, ROCK_MAP
from paint_m2_textures import COPPER, FIRE, LEATHER, MALACHITE, ROPE, Palette, art, atlas, over, paint_bricks, pal, stamp
from paint_power_group_textures import (
    BRASS, CAST_IRON, CLOTH, DARK_OAK, IRON, OAK, PALE_OAK, WET_OAK, dots, mix, per_pixel, planks, polar,
)
from paint_textures import BLOCK, CLEAR, ITEM, PREVIEW, ROOT, STONE, paint, save

RGBA = tuple[int, int, int, int]


# ---------------------------------------------------------------------------
# Materials
# ---------------------------------------------------------------------------

STRIPS = ("abbcbd", "abcd", "abd", "ac", "b")
IRON_KEYS = dict(zip("abcdef", "HLMMDJ"))
IRON_WOOD = {key: IRON[tone] for key, tone in IRON_KEYS.items()}
CAST_WOOD = {key: CAST_IRON[tone] for key, tone in IRON_KEYS.items()}
# Brass as a bar metal, and split withies (the palette of the baskets) as a wood.
BRASS_BAR = {"H": BRASS["B"], "L": mix(BRASS["B"], BRASS["G"], 0.6), "M": BRASS["G"], "D": BRASS["g"], "J": BRASS["q"]}
BRASS_WOOD = {key: BRASS_BAR[tone] for key, tone in IRON_KEYS.items()}
WITHY = pal(a=(178, 166, 88), b=(152, 142, 72), c=(136, 128, 60), d=(100, 90, 44), e=(66, 56, 32), f=(40, 34, 22))


def beam_sheet(palette: Palette, seed: str, streaks: int = 3) -> Image.Image:
    """Strips of timber or bar, grain along x, wrapping at the sides."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), palette["b"])
    px = img.load()
    y = 0
    for strip in STRIPS:
        for row, key in enumerate(strip):
            for x in range(16):
                px[x, y + row] = palette[key]
            for _ in range(streaks if 0 < row < len(strip) - 1 else 1):
                x0, length = rng.randrange(16), rng.randint(2, 5)
                for x in range(x0, x0 + length):
                    px[x % 16, y + row] = palette[chr(min(ord(key) + 1, ord("e")))]
        y += len(strip)
    return img


END_6 = ("bbbbbc", "bcaacd", "babbad", "babcad", "bcaacd", "cdddde")
END_4 = ("bbbc", "bcad", "babd", "cdde")
END_3 = ("bbc", "bad", "cde")
END_8 = ("bbbbbbbc", "bcaaaacd", "bacbbcad", "babccbad", "babcdbad", "bacbbcad", "bcaaaacd", "cdddddde")
END_FILL = ("abab", "bacb", "abbc", "bcab")


def end_sheet(palette: Palette) -> Image.Image:
    img = Image.new("RGBA", (16, 16), palette["b"])
    for y in range(0, 16, 4):
        for x in range(0, 16, 4):
            stamp(img, palette, END_FILL, x, y)
    for lines, x, y in ((END_6, 0, 0), (END_4, 6, 0), (END_3, 10, 0), (("bc", "cd"), 13, 0), (("c",), 15, 0), (END_8, 0, 8)):
        stamp(img, palette, lines, x, y)
    return img


BAR_6 = ("HLLLLM", "LMMMMD", "LMMMMD", "LMMMMD", "LMMMMD", "MDDDDJ")
BAR_4 = ("HLLM", "LMMD", "LMMD", "MDDJ")
BAR_8 = ("HLLLLLLM", "LMMMMMMD", "LMMMMMMD", "LMMDDMMD", "LMMDDMMD", "LMMMMMMD", "LMMMMMMD", "MDDDDDDJ")


def bar_end_sheet(metal: Palette) -> Image.Image:
    img = Image.new("RGBA", (16, 16), metal["M"])
    for lines, x, y in ((BAR_6, 0, 0), (BAR_4, 6, 0), (("HLM", "LMD", "MDJ"), 10, 0), (("LM", "MD"), 13, 0), (("M",), 15, 0),
                        (BAR_8, 0, 8)):
        stamp(img, metal, lines, x, y)
    return img


def plate_sheet(metal: Palette, seed: str, light: bool) -> Image.Image:
    """Rolled plate: soft horizontal wear, two rivet rows a tile."""
    rng = random.Random(seed)
    grid = [["L" if light else "M"] * 16 for _ in range(16)]
    for _ in range(26):
        y, x0, length, tone = rng.randrange(16), rng.randrange(16), rng.randint(2, 5), rng.choice("HMMM" if light else "LLDM")
        for x in range(x0, x0 + length):
            grid[y][x % 16] = tone
    for y in (1, 9):
        for x in range(2, 16, 4):
            grid[y][x], grid[y + 1][x], grid[y][x + 1], grid[y + 1][x + 1] = "H", "D", "D", "D" if light else "J"
    return per_pixel(lambda x, y: metal[grid[y][x]])


def round_sheet(tone, palette: Palette) -> Image.Image:
    """A cap for round parts of any size centred on the sheet: tone(radius, dx, dy) -> palette key."""
    def pick(x: int, y: int) -> RGBA:
        dx, dy, r, _ = polar(x, y)
        return palette[tone(r, dx, dy)]
    return per_pixel(pick)


def leaning(dx: float, dy: float) -> float:
    """-1 facing the top left light, 1 facing away."""
    return (dx + dy) / (math.hypot(dx, dy) * math.sqrt(2) or 1)


def log_end(r: float, dx: float, dy: float) -> str:
    if abs(dx - dy) < 0.6 and 0 < dx < 2:
        return "d"  # drying crack
    lean = leaning(dx, dy)
    key = "cabcbabcbabb"[int(r)]
    return "b" if key == "a" and lean > 0.6 else key


def turned(r: float, dx: float, dy: float) -> str:
    """A faced-off metal boss: bright centre mark, tool rings."""
    if r < 1:
        return "J"
    lean = leaning(dx, dy)
    ring = int(r) % 2
    return ("H" if ring else "L") if lean < -0.5 else ("D" if ring else "M") if lean > 0.5 else ("L" if ring else "M")


def spoked(rim: float, hub: float, count: int, half: float, keys: str = "abcf"):
    """A wheel painted on a cap: rim, spokes, hub over a dark ground. keys: lit, face, shaded, ground."""
    def tone(r: float, dx: float, dy: float) -> str:
        lean = leaning(dx, dy)
        solid = keys[0] if lean < -0.45 else keys[2] if lean > 0.45 else keys[1]
        if r < hub:
            return solid
        if r >= rim:
            return keys[2] if r < rim + 1 else solid
        pitch = 2 * math.pi / count
        angle = (math.atan2(dy, dx) + pitch / 2) % pitch - pitch / 2
        off = r * math.sin(angle)
        return keys[0] if -half <= off < 0 else keys[1] if 0 <= off < half else keys[3]
    return tone


def rope_sheet() -> Image.Image:
    """Turns of rope laid side by side, four texels a turn, strands slanting."""
    def tone(x: int, y: int) -> RGBA:
        turn_row = y % 4
        strand = (x + turn_row + (y // 4) * 3) % 4
        return ROPE["d" if turn_row == 3 else "abbc"[strand] if turn_row < 2 else "bccd"[strand]]
    return per_pixel(tone)


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_materials() -> dict[str, Image.Image]:
    result = {}
    for name, palette in (("oak", OAK), ("dark", DARK_OAK), ("wet", WET_OAK), ("pale", PALE_OAK), ("withy", WITHY)):
        result[f"mech_{name}_beam"] = beam_sheet(palette, name)
        result[f"mech_{name}_end"] = end_sheet(palette)
        if name not in ("pale", "withy"):
            result[f"mech_{name}_boards"] = planks(palette, 4, f"mech_{name}_boards")
        if name != "withy":
            result[f"mech_{name}_round"] = round_sheet(log_end, palette)
    for name, metal, wood in (("iron", IRON, IRON_WOOD), ("cast", CAST_IRON, CAST_WOOD), ("brass", BRASS_BAR, BRASS_WOOD)):
        result[f"mech_{name}_beam"] = beam_sheet(wood, name, streaks=2)
        result[f"mech_{name}_end"] = bar_end_sheet(metal)
        result[f"mech_{name}_boards"] = plate_sheet(metal, name, light=name == "iron")
        result[f"mech_{name}_round"] = round_sheet(turned, metal)
    result["mech_rope_coil"] = rope_sheet()
    return result


# ---------------------------------------------------------------------------
# Shared surfaces
# ---------------------------------------------------------------------------

def scatter(palette: Palette, seed: str, base: str, marks: str, count: int, wide: float = 0.5) -> list[list[str]]:
    """Tiling ground of one key with short marks of others."""
    rng = random.Random(seed)
    grid = [[base] * 16 for _ in range(16)]
    for _ in range(count):
        x, y, key = rng.randrange(16), rng.randrange(16), rng.choice(marks)
        grid[y][x] = key
        if rng.random() < wide:
            grid[y][(x + 1) % 16] = key
    return grid


def from_grid(palette: Palette, grid: list[list[str]]) -> Image.Image:
    return per_pixel(lambda x, y: palette[grid[y][x]])


def stone_sheet() -> Image.Image:
    """Pick-dressed block: slanting tool marks, a chipped lit corner here and there."""
    grid = scatter(STONE, "mech_stone", "t", "sstoo", 46)
    for x, y in ((2, 3), (9, 1), (13, 6), (5, 9), (11, 11), (1, 13), (7, 14)):
        for i in range(3):
            grid[(y + i) % 16][(x - i) % 16] = "n" if i == 1 else "o"
    return from_grid(STONE, grid)


ORE = {**STONE, "g": MALACHITE["2"], "G": MALACHITE["4"], "r": (150, 104, 74, 255), "R": (110, 72, 52, 255),
       "y": (214, 180, 84, 255), "D": (40, 37, 34, 255)}
# Broken ore, tiling: lumps with a lit top left and a dark foot.
ORE_HEAP = art(
    "sstDttonDgGDsstD",
    "ttonDtonDGDsttoD",
    "tonDrDnDsstDtonD",
    "DnDrrRDsttonDnDs",
    "stDRRDsttoonDrrD",
    "tonDDtDtoonDrrRR",
    "onDystDDonDgDRRD",
    "nDsytonDDDggGDDs",
    "DsttonnDstDGGDst",
    "sttonDDstonDDstt",
    "ttonDrDtonnDsttn",
    "tonDrrRDnnDyDonD",
    "onDsDRRDDDsyoDDs",
    "DDsttDDstDtoonDt",
    "ttttonDttoDonDtt",
    "Dtonn"+"DtonnDDsDtt",
)


def ore_sheet() -> Image.Image:
    return paint(ORE, ORE_HEAP)


WATER = pal(a=(150, 196, 222), b=(98, 152, 190), c=(72, 122, 164), d=(54, 98, 140), e=(40, 76, 114))


def water_sheet() -> Image.Image:
    rng = random.Random("mech_water")
    grid = [["c"] * 16 for _ in range(16)]
    for _ in range(18):
        x0, y, length, key = rng.randrange(16), rng.randrange(16), rng.randint(3, 6), rng.choice("bbdd")
        for x in range(x0, x0 + length):
            grid[y][x % 16] = key
    for x, y in ((3, 2), (4, 2), (11, 6), (12, 6), (6, 11), (7, 11), (14, 13)):
        grid[y][x] = "a"
    return from_grid(WATER, grid)


# ---------------------------------------------------------------------------
# Power
# ---------------------------------------------------------------------------

def flange(r: float, dx: float, dy: float) -> str:
    if 2.0 < r < 3.1 and min(abs(dx), abs(dy)) < 0.6:
        return "H" if dx + dy < 0 else "J"
    return "J" if 1.9 < r <= 2.2 else turned(r, dx, dy)


# Around the drum of a belt wheel: the belt has polished the middle rows (5 to 10 of the sheet).
BELT_ROWS = "bbbbbdbaaabdbbbb"


def belt_drum() -> Image.Image:
    rng = random.Random("belt_drum")
    return per_pixel(lambda x, y: OAK["c" if BELT_ROWS[y] == "b" and rng.random() < 0.3 else BELT_ROWS[y]])


def gearbox_inside() -> Image.Image:
    """Dark case behind the cog wheels: their shadow and a few grease glints."""
    p = {**DARK_OAK, "k": (24, 17, 13, 255), "K": (17, 12, 10, 255)}

    def tone(r: float, dx: float, dy: float) -> str:
        shadow = math.hypot(dx - 0.8, dy - 0.8)
        return "K" if shadow < 5.6 else "e" if edge(dx, dy) else "k" if (dx + 2 * dy) % 5 < 1 else "f"

    def edge(dx: float, dy: float) -> bool:
        return max(abs(dx), abs(dy)) > 5
    return round_sheet(tone, p)


def canvas() -> Image.Image:
    """Sailcloth: soft weave, a seam every eight texels, one patch."""
    rng = random.Random("mech_canvas")

    def tone(x: int, y: int) -> RGBA:
        if x % 8 == 7:
            return CLOTH["3" if y % 2 else "4"]
        return CLOTH[rng.choice("112" if (x + y) % 4 else "223")]
    return dots(per_pixel(tone), CLOTH, {"3": ((2, 9), (3, 9), (4, 9), (2, 10), (3, 10), (4, 10), (2, 11), (3, 11), (4, 11)),
                                         "4": ((5, 9), (5, 10), (5, 11), (2, 12), (3, 12), (4, 12), (5, 12))})


def rubber() -> Image.Image:
    """Vulcanised rubber, near black, with the shine of a moulded skin."""
    rng = random.Random("mech_rubber")
    shades = {"a": (64, 62, 64), "b": (50, 48, 51), "c": (40, 38, 41), "d": (30, 29, 31)}
    rows = "abbcbbccbbcbbccd"
    return per_pixel(lambda x, y: shades[chr(min(ord(rows[y]) + (rng.random() < 0.12), ord("d")))] + (255,))


def bellows_leather() -> Image.Image:
    """Hide with fine vertical folds; the grain runs along x so Boards can turn it."""
    rng = random.Random("mech_bellows")
    rows = "abcdabbdabcdabbd"
    return per_pixel(lambda x, y: LEATHER[chr(min(ord(rows[y]) + (rng.random() < 0.14), ord("e")))])


def hammer_face() -> Image.Image:
    bright = {**IRON, "P": (188, 191, 198, 255), "p": (222, 225, 230, 255)}
    rng = random.Random("hammer_face")
    return per_pixel(lambda x, y: bright[rng.choice("PPHHpL") if 5 < x < 11 and 5 < y < 11 else "L"])


def millstone_cap(meal: bool) -> Image.Image:
    """Dressed face with furrows running out from the eye; the bed stone carries meal along its edge."""
    p = {**STONE, "w": (232, 220, 186, 255), "W": (206, 190, 150, 255), "K": (24, 20, 18, 255)}
    rng = random.Random("millstone")

    def tone(r: float, dx: float, dy: float) -> str:
        if r < 1.9:
            return "K"
        if r < 2.8:
            return "c" if leaning(dx, dy) < 0 else "n"
        if r > 6.0:
            if meal:
                return rng.choice("wwW")
            return "s" if leaning(dx, dy) < -0.2 else "o" if leaning(dx, dy) > 0.5 else "t"
        pitch = math.pi / 4
        phase = (math.atan2(dy, dx) + 0.09 * r) % pitch
        return "n" if phase * r < 0.95 else "s" if phase * r < 1.8 else rng.choice("tto")
    return round_sheet(tone, p)


def millstone_rim() -> Image.Image:
    """Side of the runner, rows 4 to 9: dressed stone inside an iron hoop."""
    img = stone_sheet()
    px = img.load()
    for x in range(16):
        px[x, 4] = STONE["s" if x % 5 else "t"]
        px[x, 6], px[x, 7] = IRON["L" if x % 7 else "H"], IRON["D" if x % 6 else "M"]
        px[x, 9] = STONE["n"]
    return img


SAW = {**IRON, "P": (188, 191, 198, 255), "p": (222, 225, 230, 255)}


def saw_blade() -> Image.Image:
    """A mill saw blade seven texels wide with raked teeth on its left edge; the rest of the sheet is plain steel."""
    rng = random.Random("mech_saw")
    teeth = ("..p", ".pP", "pPH", "PPL")

    def tone(x: int, y: int) -> RGBA:
        if x < 3:
            key = teeth[y % 4][x]
            return CLEAR if key == "." else SAW[key]
        if x == 6:
            return SAW["D"]
        if x in (4,) and y in (1, 13):
            return SAW["J"]
        return SAW["L" if rng.random() < 0.55 else "M"]
    return per_pixel(tone)


BENCH = {**OAK, **IRON, "y": (232, 206, 150, 255), "Y": (206, 172, 112, 255), "g": (84, 56, 32, 255)}
# Seen from above, north (the vise side) at the top: a hand saw, chalk line, shavings, dog holes.
BENCH_TOP_OVER = art(
    "................",
    ".f..f..f..f..f..",
    "................",
    "..gg............",
    ".ggggLLLL.......",
    ".g.ggLMMMHHHH...",
    ".ggggLMMMMMMHHH.",
    "..ggJDJDJDJDJDJ.",
    "................",
    ".........y......",
    "........yYy.yy..",
    "........Yy..Yy..",
    "...........y....",
    "..........Yy..y.",
    ".............yY.",
    "................",
)
VISE_JAW = ("abbbc", "bHLbd", "bLJbd", "bbbbd", "cdddd")


def bench_vise() -> Image.Image:
    img = planks(DARK_OAK, 4, "vise")
    stamp(img, {**DARK_OAK, **IRON}, VISE_JAW, 1, 1)
    return img


def barrel_staves() -> Image.Image:
    return planks(OAK, 4, "barrel", vertical=True)


def barrel_head(shoulder: bool) -> Image.Image:
    boards = planks(OAK, 4, "barrel_head", vertical=True, shift=2)
    px = boards.load()

    def tone(x: int, y: int) -> RGBA:
        dx, dy, r, _ = polar(x, y)
        lean = leaning(dx, dy)
        if shoulder:
            return OAK["a" if lean < -0.3 else "c" if lean > 0.4 else "b"]
        if r > 5.9:
            return OAK["a" if lean < -0.3 else "d" if lean > 0.4 else "b"]
        if r > 4.9:
            return OAK["f" if lean < 0.3 else "e"]
        if math.hypot(x - 8, y - 11) < 1.3:
            return OAK["e" if (x, y) == (8, 11) else "f" if y == 12 else "d"]
        return px[x, y]
    return per_pixel(tone)


# ---------------------------------------------------------------------------
# Dressing
# ---------------------------------------------------------------------------

EMBER = pal(a=(255, 178, 62), b=(236, 104, 26), c=(172, 48, 16), d=(96, 28, 16), e=(44, 18, 16), f=(26, 14, 14))
BLACK_SAND = pal(a=(104, 104, 116), b=(66, 64, 74), c=(48, 46, 54), d=(34, 32, 38), e=(150, 150, 164))
PALE_SAND = pal(a=(222, 210, 180), b=(200, 186, 154), c=(178, 163, 132), d=(152, 138, 110), e=(240, 232, 208))


def grains(palette: Palette, seed: str) -> Image.Image:
    return from_grid(palette, scatter(palette, seed, "b", "aaccccdde", 150, wide=0.2))


def ember_beam() -> Image.Image:
    """Billets burning through: charred skin, glowing cracks along the grain."""
    rng = random.Random("mech_ember")
    base = beam_sheet({**EMBER, "a": EMBER["d"], "b": EMBER["d"], "c": EMBER["e"], "d": EMBER["e"], "e": EMBER["f"]}, "ember")
    px = base.load()
    for _ in range(20):
        x0, y, length = rng.randrange(16), rng.randrange(16), rng.randint(2, 5)
        for i in range(length):
            px[(x0 + i) % 16, y] = EMBER["a" if 0 < i < length - 1 else "b" if i else "c"]
    return base


def ember_end() -> Image.Image:
    return end_sheet({"a": EMBER["a"], "b": EMBER["c"], "c": EMBER["b"], "d": EMBER["d"], "e": EMBER["f"], "f": EMBER["f"]})


def mortar_rim(r: float, dx: float, dy: float) -> str:
    lean = leaning(dx, dy)
    return "s" if lean < 0.1 else "t" if lean < 0.7 else "o"


def mortar_meal(r: float, dx: float, dy: float) -> str:
    """Ground ore in the hollow, piled on the shaded side."""
    n = (int(dx * 3 + 40) * 7 + int(dy * 5 + 40) * 11) % 6
    return "gGdDdb"[n] if r < 2.8 else "KKddDK"[n]


MORTAR_BITS = {**STONE, "g": (196, 176, 130, 255), "G": MALACHITE["2"], "b": (150, 128, 90, 255), "d": (106, 92, 70, 255),
               "D": (76, 68, 54, 255), "K": (48, 45, 41, 255)}


def pan_floor(r: float, dx: float, dy: float) -> str:
    """Ore crushed along the track of the runners, bare worn stone inside and out."""
    n = (int(dx * 2 + 40) * 5 + int(dy * 2 + 40) * 9 + int(dx * dy)) % 7
    if 2.6 < r < 6.3:
        return "gdDbKgD"[n]
    return "s" if n == 0 else "t"


def runner_face(r: float, dx: float, dy: float) -> str:
    """Side of a stone runner: dressed in rings, iron box round the axle."""
    if max(abs(dx), abs(dy)) < 1.6:
        return "L" if dx + dy < 0 else "J"
    if max(abs(dx), abs(dy)) < 2.6:
        return "H" if dx + dy < 0 else "D"
    lean = leaning(dx, dy)
    if r > 4.2:
        return "s" if lean < -0.2 else "o" if lean > 0.4 else "t"
    return "n" if int(r * 2 + dx) % 3 == 0 else "t"


def jaw_plate() -> Image.Image:
    """Vertical chilled-iron teeth, worn bright."""
    rows = "HPLD"
    metal = {**IRON, "P": (188, 191, 198, 255)}
    rng = random.Random("jaw_plate")
    return per_pixel(lambda x, y: metal["M" if rng.random() < 0.08 else rows[x % 4]])


def drum_end(r: float, dx: float, dy: float) -> str:
    """Dished end of the mill drum with a ring of bolts."""
    angle = (math.degrees(math.atan2(dy, dx)) + 382.5) % 45
    if 4.2 < r < 5.6 and abs(angle - 22.5) < 9:
        return "H" if dx + dy < 0 else "J"
    lean = leaning(dx, dy)
    if r > 5.6:
        return "L" if lean < 0 else "D"
    return "D" if 2.2 < r < 3.1 else "M" if lean < 0.4 else "D"


def buddle_bed(r: float, dx: float, dy: float) -> str:
    """Sand settled by weight: black by the cone, paling outwards, with the brush marks across it."""
    sweep = (math.degrees(math.atan2(dy, dx)) + 6 * r) % 30 < 7
    tones = "ddcbqqpPwwww"
    key = tones[min(int(r * 1.45), 11)]
    lighter = {"d": "c", "c": "b", "b": "a", "q": "p", "p": "P", "P": "w", "w": "P"}
    return lighter[key] if sweep else key


BUDDLE = {**BLACK_SAND, "q": (118, 106, 92, 255), "p": (152, 138, 110, 255), "P": (182, 168, 138, 255), "w": (206, 194, 164, 255)}


def buddle_staves() -> Image.Image:
    return planks(WET_OAK, 4, "buddle", vertical=True, shift=1)


JIG = {**ORE, "c": COPPER["l"], "C": COPPER["m"], "h": COPPER["h"], "u": WATER["b"], "v": WATER["c"]}
# Copper mesh with a bed of coarse ore on it, awash; rows 2 to 8 of the sheet are seen.
JIG_BED = art(
    "cCcCcCcCcCcCcCcC",
    "CvCvCvCvCvCvCvCv",
    "cuhCstCcuCcCuCcC",
    "CstoDonDvCstDvCv",
    "stoDrrDgGCtonDcC",
    "toDyrRDGDsttoDvv",
    "uDstDDstDtoDrrDC",
    "CstooDtonDDyDRDv",
    "utoDDuDDvCstDDuC",
    "CDDvCvCuCvDDCvCv",
    "cCcCcCcCcCcCcCcC",
    "CvCvCvCvCvCvCvCv",
    "cCcCcCcCcCcCcCcC",
    "CvCvCvCvCvCvCvCv",
    "cCcCcCcCcCcCcCcC",
    "CvCvCvCvCvCvCvCv",
)

DECK = {**OAK, "K": BLACK_SAND["b"], "k": BLACK_SAND["c"], "r": (150, 104, 74, 255), "R": (118, 82, 60, 255),
        "g": (176, 170, 158, 255), "G": (150, 144, 132, 255), "p": mix(OAK["a"], (255, 255, 255, 255), 0.35)}


def table_deck() -> Image.Image:
    """Seen from above, player's side at the top: heavy black band along the far edge, then red, then grey tails."""
    rng = random.Random("mech_deck")

    def tone(x: int, y: int) -> RGBA:
        # The bands open out from the feed corner (top right of the sheet as seen from the north is x = 3).
        reach = (x - 3) / 13
        if y >= 14 or x < 3:
            return DECK["b"]
        heavy, middle, light = 12.8 - 1.4 * reach, 11.4 - 4.2 * reach, 9.8 - 8.0 * reach
        if y > heavy:
            return DECK[rng.choice("Kkk")]
        if y > middle:
            return DECK[rng.choice("rRr")] if y > (heavy + middle) / 2 or reach < 0.6 else DECK["p"]
        if y > light:
            return DECK[rng.choice("gGg")]
        return DECK["p" if rng.random() < 0.7 else "a"]
    return per_pixel(tone)


FROTH = pal(a=(214, 222, 232), b=(150, 160, 176), c=(108, 116, 134), d=(76, 82, 98), e=(50, 54, 66), y=(196, 170, 88))
FROTH_BUBBLES = {
    "big": (".bbb.", "babcd", "bacdd", "bcdde", ".dee."),
    "mid": (".bb.", "bacd", "bcde", ".de."),
    "low": ("bab", "bcd", "ede"),
}


def froth() -> Image.Image:
    """Mineral froth: packed bubbles with a metallic skin, wrapping at the tile edge."""
    img = Image.new("RGBA", (16, 16), FROTH["d"])
    px = img.load()
    for y in range(16):
        for x in range(16):
            if (x * 5 + y * 3) % 4 == 0:
                px[x, y] = FROTH["e"]
    for shape, x, y in (("low", 5, 4), ("low", 13, 9), ("low", 1, 13), ("low", 9, 13), ("low", 12, 0), ("mid", 0, 6), ("mid", 9, 3), ("mid", 4, 9),
                        ("mid", 13, 12), ("big", 1, 0), ("big", 11, 5), ("big", 7, 8), ("mid", 6, 0), ("mid", 4, 13), ("low", 0, 10), ("low", 7, 5)):
        stamp(img, FROTH, FROTH_BUBBLES[shape], x, y)
    return dots(img, FROTH, {"y": ((2, 7), (10, 11), (14, 6))})


def copper_coil() -> Image.Image:
    """Insulated copper wire laid side by side, two texels a turn."""
    rng = random.Random("mech_coil")
    return per_pixel(lambda x, y: COPPER[("h" if rng.random() < 0.3 else "l") if y % 2 == 0 else ("d" if rng.random() < 0.3 else "m")])


def build_dressing() -> dict[str, Image.Image]:
    return {
        "mech_ember_beam": ember_beam(),
        "mech_ember_end": ember_end(),
        "mech_black_sand": grains(BLACK_SAND, "black_sand"),
        "mech_pale_sand": grains(PALE_SAND, "pale_sand"),
        "mech_mortar_rim": round_sheet(mortar_rim, STONE),
        "mech_mortar_bowl": per_pixel(lambda x, y: STONE["c" if y > 10 else "n" if (x + y) % 3 else "o"]),
        "mech_mortar_meal": round_sheet(mortar_meal, MORTAR_BITS),
        "mech_pan_floor": round_sheet(pan_floor, MORTAR_BITS),
        "mech_runner_face": round_sheet(runner_face, {**STONE, **IRON}),
        "mech_jaw_plate": jaw_plate(),
        "mech_drum_end": round_sheet(drum_end, IRON),
        "mech_buddle_bed": round_sheet(buddle_bed, BUDDLE),
        "mech_buddle_staves": buddle_staves(),
        "mech_jig_bed": paint(JIG, JIG_BED),
        "mech_table_deck": table_deck(),
        "mech_froth": froth(),
        "mech_copper_coil": copper_coil(),
    }


def build_shared() -> dict[str, Image.Image]:
    return {"mech_stone": stone_sheet(), "mech_ore": ore_sheet(), "mech_water": water_sheet(), "mech_canvas": canvas()}


def build_power() -> dict[str, Image.Image]:
    return {
        "mech_flange": round_sheet(flange, IRON),
        "mech_belt_drum": belt_drum(),
        "mech_pulley_face": round_sheet(spoked(4.6, 2.6, 4, 1.2), OAK),
        "mech_gear_face": round_sheet(spoked(3.2, 2.2, 4, 0.9, "abde"), OAK),
        "mech_gearbox_inside": gearbox_inside(),
        "mech_bellows_leather": bellows_leather(),
        "mech_rubber": rubber(),
        "mech_hammer_face": hammer_face(),
        "mech_millstone_top": millstone_cap(False),
        "mech_millstone_bed": millstone_cap(True),
        "mech_millstone_rim": millstone_rim(),
        "mech_millstone_gap": Image.new("RGBA", (16, 16), (38, 34, 30, 255)),
        "mech_saw_blade": saw_blade(),
        "mech_bench_top": over(planks(OAK, 5, "mech_bench"), BENCH, BENCH_TOP_OVER),
        "mech_bench_vise": bench_vise(),
        "mech_barrel_staves": barrel_staves(),
        "mech_barrel_head": barrel_head(False),
        "mech_barrel_shoulder": barrel_head(True),
    }


# ---------------------------------------------------------------------------
# Mineworks
# ---------------------------------------------------------------------------

def darken(img: Image.Image, amount) -> Image.Image:
    """Towards soot black by amount(x, y) in 0..1."""
    px = img.load()
    return per_pixel(lambda x, y: mix(px[x, y], (22, 16, 14, 255), amount(x, y)))


def bricks_soot() -> Image.Image:
    rng = random.Random("bricks_soot")
    return darken(paint_bricks(), lambda x, y: min(1, 0.55 + 0.3 * rng.random()))


# One row of flames six texels high, wrapping; the grate fire is built from pieces of it.
FLAMES = art(
    "...o......O....o",
    "o.oOo..o.oOo..oO",
    "OoOyo.oOooyOo.oO",
    "yOyYOoOyOOYyOoOy",
    "yOYwYOyYyyYwYOyY",
    "YyYwwYYwYYwwwYyY",
    "", "", "", "", "", "", "", "", "", "",
)
FLAME = {**FIRE, "Y": (255, 232, 140, 255), "w": (255, 250, 214, 255)}
ASHES = pal(a=(178, 172, 164), b=(146, 141, 134), c=(118, 113, 107), d=(84, 79, 75), e=(52, 47, 45))


def flue(hot: bool) -> Image.Image:
    p = pal(k=(14, 11, 11), K=(26, 20, 18), r=(120, 36, 16), R=(196, 74, 24))
    rng = random.Random("flue")
    return per_pixel(lambda x, y: p[rng.choice("rrRk" if hot else "kkkK")])


def fan_blade() -> Image.Image:
    """Thin board feathered towards one edge."""
    img = planks(OAK, 4, "fan_blade")
    px = img.load()
    for y in range(3, 16, 4):
        for x in range(16):
            px[x, y] = OAK["d"]
    return img


def brattice_top() -> Image.Image:
    """Sawn ends of the upright boards with the canvas strips between them (columns as on the sides)."""
    tar = pal(a=(72, 66, 64), b=(54, 49, 48), c=(38, 34, 34), d=(24, 21, 22))
    rng = random.Random("brattice_top")

    def tone(x: int, y: int) -> RGBA:
        column = (x - 5) % 8
        if y in (0, 1, 14, 15) and column < 4:
            return tar["abcd"[column]]
        if column == 4:
            return DARK_OAK["f"]
        return mix(DARK_OAK["abcb"[(y // 2 + x) % 4]], OAK["b"], 0.35 if rng.random() < 0.8 else 0.1)
    return per_pixel(tone)


def cage_bars() -> Image.Image:
    """Upright withies three texels apart."""
    def tone(x: int, y: int) -> RGBA:
        return WITHY["a" if y % 5 else "c"] if x % 3 == 0 else CLEAR
    return per_pixel(tone)


# Feathers on the left, folded wing below, the side of the head at (13, 0) and beak and legs at (13, 4).
BIRD = pal(Y=(255, 236, 110), y=(246, 206, 56), o=(214, 158, 32), O=(170, 118, 24), e=(26, 20, 18), b=(244, 140, 44), B=(204, 100, 26),
           w=(250, 244, 214))
BIRD_SHEET = art(
    "YYyYYyyYYyYyyyyY",
    "YyyYyyoYyyyoyyey",
    "yyoyyyyyoyyyyyyy",
    "yyyyoyyyyyoyyyoy",
    "YyyyyyyoyyyyybbB",
    "yoyyoyyyyyoyybBB",
    "yyyyyyoyoyyyybbB",
    "yoyoyyyyyyyoyyyy",
    "oyyooyyooyyoyyoy",
    "yoOoyoOoyoOoyoOo",
    "oOoOoOoOoOoOoOoO",
    "OooOOooOOooOOooO",
    "wOOwwOOwwOOwwOOw",
    "OwwOOwwOOwwOOwwO",
    "oOOooOOooOOooOOo",
    "OooOOooOOooOOooO",
)


def gauze() -> Image.Image:
    """Copper wire gauze: half the texels are meshes one looks through."""
    def tone(x: int, y: int) -> RGBA:
        if (x + y) % 2:
            return CLEAR
        return COPPER["l" if (x + 2 * y) % 5 < 2 else "m"]
    return per_pixel(tone)


LAMP_FLAME = {**pal(Y=(255, 246, 190), y=(255, 214, 96), O=(255, 150, 40), r=(206, 78, 24), c=(196, 226, 255), C=(122, 176, 244), b=(64, 118, 236)),
              ".": CLEAR}
# Four flames of 4x6 side by side: clean, a pale cap, the cap filling the gauze, a long blue flame.
LAMP_FLAMES = art(
    "................",
    "........cCCc.Cb.",
    ".........cCCb.Cb"[:16],
    ".....cc.CccC.cb.",
    ".O..cCCcCcCC.cb.",
    ".yO.CyOCCyOCbcC.",
    ".Yr.CYOCbYObbcCb",
    "", "", "", "", "", "", "", "", "",
)


def build_mineworks() -> dict[str, Image.Image]:
    return {
        "mech_bricks": paint_bricks(),
        "mech_bricks_soot": bricks_soot(),
        "mech_fire": paint(FLAME, FLAMES),
        "mech_ash": grains(ASHES, "ash"),
        "mech_flue": flue(False),
        "mech_hot_flue": flue(True),
        "mech_fan_blade": fan_blade(),
        "mech_brattice_top": brattice_top(),
        "mech_cage_bars": cage_bars(),
        "mech_bird": paint(BIRD, BIRD_SHEET),
        "mech_gauze": gauze(),
        "mech_lamp_flame": paint(LAMP_FLAME, LAMP_FLAMES),
    }


# ---------------------------------------------------------------------------
# Rock breaking
# ---------------------------------------------------------------------------

CLAY = pal(a=(178, 156, 124), b=(150, 128, 98), c=(122, 102, 78), d=(92, 76, 58))


DUST = (196, 192, 184, 255)


def drill_face() -> Image.Image:
    """The drilled side: a pale collar of rock dust round the bore, streaks of dust below it."""
    img = paint(ROCK, ROCK_MAP)
    px = img.load()
    lit = [(x, 5) for x in range(5, 10)] + [(5, y) for y in range(6, 10)] + [(x, 10) for x in range(6, 10)]
    streak = [(7, 11), (8, 11), (8, 12), (7, 13), (6, 11), (4, 7), (7, 4)]
    for x, y in lit:
        px[x, y] = DUST
    for x, y in streak:
        px[x, y] = mix(px[x, y], DUST, 0.55)
    for x, y in [(10, y) for y in range(6, 11)]:
        px[x, y] = mix(px[x, y], (60, 60, 60, 255), 0.45)
    for x in range(6, 10):
        for y in range(6, 10):
            px[x, y] = CLEAR
    return img


def drill_bore() -> Image.Image:
    p = pal(k=(16, 15, 15), K=(28, 27, 26), m=(44, 42, 40))
    return per_pixel(lambda x, y: p["m" if (x + 2 * y) % 7 == 0 else "K" if (x + y) % 3 == 0 else "k"])


def drill_plug() -> Image.Image:
    img = from_grid(CLAY, scatter(CLAY, "plug", "b", "aacc", 90))
    px = img.load()
    for x, y in ((9, 6), (9, 7), (9, 8), (9, 9), (6, 9), (7, 9), (8, 9)):
        px[x, y] = CLAY["d"]
    return img


ARCH = pal(a=(216, 214, 204), b=(190, 188, 178), c=(164, 162, 152), d=(110, 108, 102), m=(76, 74, 70))


def arch_blocks(rows_: int, seed: str, bond: int) -> Image.Image:
    """Dressed blocks in running bond with a lit top left arris and dark joints."""
    rng = random.Random(seed)
    height = 16 // rows_

    def tone(x: int, y: int) -> RGBA:
        row = y // height
        u, v = (x + row * bond) % 8, y % height
        if v == height - 1 or u == 7:
            return ARCH["m" if (v == height - 1 and u == 7) or rng.random() < 0.7 else "d"]
        if v == 0 or u == 0:
            return ARCH["a"]
        if u == 6 or v == height - 2:
            return ARCH["c"]
        return ARCH["b" if rng.random() < 0.8 else "c"]
    return per_pixel(tone)


def build_rockbreak() -> dict[str, Image.Image]:
    return {
        "mech_drill_rock": paint(ROCK, ROCK_MAP),
        "mech_drill_face": drill_face(),
        "mech_drill_bore": drill_bore(),
        "mech_drill_plug": drill_plug(),
        "mech_arch_top": arch_blocks(2, "arch_top", 4),
        "mech_arch_soffit": darken(arch_blocks(4, "arch_soffit", 4), lambda x, y: 0.12),
    }


# ---------------------------------------------------------------------------
# Items
# ---------------------------------------------------------------------------

HEAP = pal(k=(0, 0, 0), _1=(244, 244, 244), _2=(216, 216, 216), _3=(182, 182, 182), _4=(142, 142, 142), x=(52, 48, 48), X=(86, 82, 80),
           w=(236, 244, 248))
# A slumped heap of wet sand. Layer 0 is grey and tinted with the composition; layer 1 keeps its own colours.
TAILINGS_HEAP = art(
    "", "", "", "", "", "", "", "",
    "......11122.....",
    "....1111122222..",
    "...11111222222..",
    "..111112222223..",
    "..1111222223333.",
    ".11122222333334.",
    ".22222333333444.",
    "",
)
TAILINGS_OUTLINE = art(
    "", "", "", "", "", "", "",
    "......kkkkk.....",
    "....kk.....kk...",
    "...k.w....x..k..",
    "..k.w..x.....k..",
    ".k.........X.k..",
    ".k...x...x....k.",
    "k...........X..k",
    "k..X..X..x.....k",
    ".kkkkkkkkkkkkkk.",
)


def build_items() -> dict[str, Image.Image]:
    return {"tailings": paint(HEAP, TAILINGS_HEAP), "tailings_outline": paint(HEAP, TAILINGS_OUTLINE)}


CUTOUT = {"mech_saw_blade", "mech_drill_face", "mech_fire", "mech_cage_bars", "mech_gauze", "mech_lamp_flame"}


def main() -> None:
    groups = {"": build_materials() | build_shared(), "_power": build_power(), "_dressing": build_dressing(),
              "_mineworks": build_mineworks() | build_rockbreak()}
    for suffix, blocks in groups.items():
        for name, img in blocks.items():
            if name not in CUTOUT and img.getextrema()[3] != (255, 255):
                raise ValueError(f"block texture {name} is not fully opaque")
            save(img, BLOCK / f"{name}.png")
        path = PREVIEW / f"atlas_upgrade_mech{suffix}.png"
        save(atlas(list(blocks.items())), path)
        print(f"{len(blocks)} blocks, atlas {path.relative_to(ROOT).as_posix()}")
    for name, img in build_items().items():
        save(img, ITEM / f"{name}.png")


if __name__ == "__main__":
    main()

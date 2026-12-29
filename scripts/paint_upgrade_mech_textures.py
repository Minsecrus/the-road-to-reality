#!/usr/bin/env python3
"""Paint the 16x16 textures of the upgraded power, dressing, mineworks and rockbreak models.

Run:  python scripts/paint_upgrade_mech_textures.py
Writes textures/block/mech_*.png plus the replaced sheets of the group, and labelled atlases at
scripts/_texture_inspect/atlas_upgrade_mech*.png. The models that use them are built with
scripts/mech_shapes.py.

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

from paint_m2_textures import COPPER, FIRE, LEATHER, MALACHITE, ROPE, Palette, art, atlas, over, paint_bricks, pal, stamp
from paint_power_group_textures import (
    BRASS, CAST_IRON, CLOTH, DARK_OAK, IRON, OAK, WET_OAK, dots, mix, per_pixel, planks, polar, step,
)
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, STONE, WOOD, paint, save

RGBA = tuple[int, int, int, int]


# ---------------------------------------------------------------------------
# Materials
# ---------------------------------------------------------------------------

STRIPS = ("abbcbd", "abcd", "abd", "ac", "b")
IRON_KEYS = dict(zip("abcdef", "HLMMDJ"))
IRON_WOOD = {key: IRON[tone] for key, tone in IRON_KEYS.items()}
CAST_WOOD = {key: CAST_IRON[tone] for key, tone in IRON_KEYS.items()}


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


def plate_sheet(metal: Palette, seed: str) -> Image.Image:
    """Rolled plate: soft horizontal wear, two rivet rows a tile."""
    rng = random.Random(seed)
    grid = [["M"] * 16 for _ in range(16)]
    for _ in range(26):
        y, x0, length, tone = rng.randrange(16), rng.randrange(16), rng.randint(2, 5), rng.choice("LLDM")
        for x in range(x0, x0 + length):
            grid[y][x % 16] = tone
    for y in (1, 9):
        for x in range(2, 16, 4):
            grid[y][x], grid[y + 1][x], grid[y][x + 1], grid[y + 1][x + 1] = "H", "D", "D", "J"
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
    for name, palette in (("oak", OAK), ("dark", DARK_OAK), ("wet", WET_OAK)):
        result[f"mech_{name}_beam"] = beam_sheet(palette, name)
        result[f"mech_{name}_end"] = end_sheet(palette)
        result[f"mech_{name}_boards"] = planks(palette, 4, f"mech_{name}_boards")
        result[f"mech_{name}_round"] = round_sheet(log_end, palette)
    for name, metal, wood in (("iron", IRON, IRON_WOOD), ("cast", CAST_IRON, CAST_WOOD)):
        result[f"mech_{name}_beam"] = beam_sheet(wood, name, streaks=2)
        result[f"mech_{name}_end"] = bar_end_sheet(metal)
        result[f"mech_{name}_boards"] = plate_sheet(metal, name)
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


def bellows_leather() -> Image.Image:
    """Hide with fine vertical folds; the grain runs along x so Boards can turn it."""
    rng = random.Random("mech_bellows")
    rows = "abcdabbdabcdabbd"
    return per_pixel(lambda x, y: LEATHER[chr(min(ord(rows[y]) + (rng.random() < 0.14), ord("e")))])


def nozzle_mouth(r: float, dx: float, dy: float) -> str:
    return "J" if r < 1 else turned(r, dx, dy)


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
        "mech_nozzle_mouth": round_sheet(nozzle_mouth, CAST_IRON),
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


CUTOUT = {"mech_saw_blade"}


def main() -> None:
    groups = {"": build_materials() | build_shared(), "_power": build_power()}
    for suffix, blocks in groups.items():
        for name, img in blocks.items():
            if name not in CUTOUT and img.getextrema()[3] != (255, 255):
                raise ValueError(f"block texture {name} is not fully opaque")
            save(img, BLOCK / f"{name}.png")
        path = PREVIEW / f"atlas_upgrade_mech{suffix}.png"
        save(atlas(list(blocks.items())), path)
        print(f"{len(blocks)} blocks, atlas {path.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

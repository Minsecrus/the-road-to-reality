#!/usr/bin/env python3
"""Paint the textures of the upgraded block models of the world group: fluids, life, settlers, environment,
knowledge and geology.

Run:  python scripts/paint_upgrade_world_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and one labelled atlas per module at
scripts/_texture_inspect/atlas_upgrade_world_<module>.png.

Same conventions as the other paint scripts, whose palettes and surface helpers are reused. Unlike the first round
of textures these belong to models with real geometry (world_model_kit.py), so a block has several:
  * <id>_side, <id>_inner, <id>_top of an open vessel are laid out in block pixels: the side shows column x at row
    16 - y, the top shows its rim where the wall stands and the floor inside it;
  * pipes, valves and other small parts are packed as named regions, listed above each painter; the generators name
    the same regions in their UVs.
"""

from __future__ import annotations

import math
import random
from collections.abc import Callable

from PIL import Image

from paint_life_textures import (
    BARK, CANDLE, CLOTH as LINEN, EARTH, LAMP, OVEN, OVEN_GLOW, TIMBER, TROUGH, VAT, WITHE, mottle, outline,
)
from paint_m2_textures import (
    COPPER, FIRED_CLAY, GRASS, HIDE, RAW_CLAY, ROPE, SPLIT_WOOD,
    Palette, atlas, over, paint_bricks, pal, stamp,
)
from paint_power_group_textures import (
    ASH_GLAZE, BRASS, BROWN_GLAZE, CAST_IRON, CLOTH, DARK_OAK, GREY_WARE, IRON, LEAD, LYE_WOOD, OAK, PALE_OAK,
    REDSTONE, RED_WARE, SALT_GLAZE, WET_OAK, dots, mix, per_pixel, planks, riveted, soot_over, step, ware,
)
from paint_settlement_group_textures import CAKE, FLAGS, MARK, MARKS_7, OLD_OAK, pond_side
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, STONE, paint, save

RGBA = tuple[int, int, int, int]
Where = Callable[[int, int], bool]

# ---------------------------------------------------------------------------
# Shared helpers
# ---------------------------------------------------------------------------

WOOD_KEYS, WARE_KEYS, METAL_KEYS = "abcdef", "wabcde", "HLMDJ"


def art(*lines: str) -> tuple[str, ...]:
    """A 16 x 16 map; missing rows and short rows are transparent."""
    if len(lines) > 16 or any(len(line) > 16 or " " in line for line in lines):
        raise ValueError(f"bad map: {[line for line in lines if len(line) > 16 or ' ' in line] or len(lines)}")
    return tuple(line.ljust(16, ".") for line in lines) + ("." * 16,) * (16 - len(lines))


def square(low: float, high: float | None = None) -> Where:
    top = 16 - low if high is None else high
    return lambda x, y: low <= x < top and low <= y < top


def octagon(low: int, high: int, cut: int = 3) -> Where:
    """The outline of world_model_kit.round_solid (cut 3 or 2), or the hole of a round_ring (cut 1): a square less its
    stepped corners."""
    def inside(x: int, y: int) -> bool:
        u, v = min(x - low, high - 1 - x), min(y - low, high - 1 - y)
        return u >= 0 and v >= 0 and (min(u, v) >= 1 or max(u, v) >= cut)
    return inside


def layered(under: Image.Image, upper: Image.Image, where: Where) -> Image.Image:
    out, px = under.copy(), upper.load()
    target = out.load()
    for y in range(16):
        for x in range(16):
            if where(x, y):
                target[x, y] = px[x, y]
    return out


def darker(img: Image.Image, palette: Palette, keys: str, by: int = 1, lip: int = 0) -> Image.Image:
    """The inside of a wall: darker all over, darkest under the rim's shadow (rows up to `lip`) and at the foot."""
    return step(img, palette, keys, lambda x, y: by + (y == lip) + (y == 15))


def mouth(rim: Image.Image, floor: Image.Image, hole: Where, palette: Palette, keys: str) -> Image.Image:
    """Top view of a vessel: the rim with a lit outer edge, the floor inside with the wall's shadow on it."""
    def shadow(x: int, y: int) -> int:
        if not hole(x, y):
            return (hole(x - 1, y) or hole(x, y - 1)) - (hole(x + 1, y) or hole(x, y + 1)) * 0
        return (not hole(x - 1, y)) + (not hole(x, y - 1))
    return step(layered(rim, floor, hole), palette, keys, shadow)


def blank() -> Image.Image:
    return Image.new("RGBA", (16, 16), CLEAR)


def columns(palette: Palette, tones: str, seed: str, wear: dict[str, str] | None = None, share: float = 0.12) -> Image.Image:
    """A cylinder standing upright: one tone per column, a few worn pixels."""
    rng = random.Random(seed)
    tones = (tones * 16)[:16]

    def tone(x: int, y: int) -> RGBA:
        key = tones[x]
        return palette[wear[key] if wear and key in wear and rng.random() < share else key]
    return per_pixel(tone)


def rows_of(palette: Palette, tones: str, seed: str, wear: dict[str, str] | None = None, share: float = 0.12) -> Image.Image:
    return columns(palette, tones, seed, wear, share).transpose(Image.Transpose.TRANSPOSE)


# ---------------------------------------------------------------------------
# Fluids: jars, wooden vessels, tanks
# ---------------------------------------------------------------------------

RED = {**RED_WARE, "k": (46, 22, 18, 255), "K": (30, 15, 13, 255)}
SOOT_FOOT = art(*[""] * 11, "................", ".s..s...s....s..", "s.ss.ss.ss.s..ss", "ssdsssssdssssdss", "ddsddsdddsdddsdd")


def jar_turning(x: int, y: int) -> int:
    """Roundness of the belly (columns 3-12): lit left third, dark right edge; a throwing groove round the shoulder."""
    return {4: -1, 5: -1, 6: -1, 11: 1, 12: 2}.get(x, 0) + (y == 9) + (y >= 15)


def paint_earthen_side() -> Image.Image:
    img = step(ware(RED, "earthen_jar", speck=0.02, glint=0.0, mottle=0.34), RED, "abcde", jar_turning)
    return over(img, {"s": RED["s"], "d": (84, 46, 36, 255)}, SOOT_FOOT)


def jar_mouth(palette: Palette, keys: str, seed: str) -> Image.Image:
    """Lip 4-11, mouth 6-9; the shoulder shows round the lip."""
    img = step(ware(palette, seed, speck=0.0, glint=0.0, mottle=0.2), palette, keys,
               lambda x, y: (x > 10 or y > 10) + (x in (5, 10) and 6 <= y < 10) - (x == 4 or y == 4))
    return over(img, {"k": (46, 26, 20, 255), "K": (28, 16, 14, 255)},
                art(*[""] * 6, "......KKKk", "......KKkk", "......Kkkk", "......kkkk", *[""] * 6))


GLAZE_EDGE = (12, 13, 12, 11, 12, 14, 13, 11, 12, 13, 11, 12, 13, 12, 11, 12)


def paint_glazed_side() -> Image.Image:
    """Ash glaze over the red body: it stops in runs above the foot, and gathers light along the shoulder."""
    body = step(ware(RED, "glazed_jar", speck=0.02, glint=0.0, mottle=0.3), RED, "abcde", jar_turning)
    glaze = step(ware(ASH_GLAZE, "glaze", speck=0.0, glint=0.02, mottle=0.3), ASH_GLAZE, "wabcd", jar_turning)
    glaze = step(glaze, ASH_GLAZE, "wabcd", lambda x, y: (GLAZE_EDGE[x] - 1 == y) - (y == 8 and x in (5, 6, 7)))
    return layered(body, glaze, lambda x, y: y < GLAZE_EDGE[x])


ASH_GLAZE.setdefault("s", ASH_GLAZE["c"])

HOOP = {"x": SPLIT_WOOD["b"], "y": SPLIT_WOOD["r"], "z": SPLIT_WOOD["B"], "e": SPLIT_WOOD["D"]}
BUCKET_HOOPS = art(
    *[""] * 5, "xyxxyxxxyxxyxxyx", "zxxzxxzzxxzxxzxx", "eeeeeeeeeeeeeeee",
    *[""] * 4, "yxxyxxyxxxyxxyxx", "xzxxzxxzxxxzxxzz", "eeeeeeeeeeeeeeee", "")


def staves(palette: Palette, seed: str, shift: int = 0, width: int = 4) -> Image.Image:
    return planks(palette, width, seed, vertical=True, shift=shift)


def end_grain(palette: Palette, gaps: int = 4, shift: int = 0) -> Image.Image:
    """Stave ends seen from above, for a rim: pale, with a joint every few pixels in both directions."""
    rng = random.Random(f"end{gaps}{shift}")
    return per_pixel(lambda x, y: palette["d" if (x + shift) % gaps == gaps - 1 and (y + shift) % gaps == gaps - 1
                                          else rng.choice("aaab") if (x + y) % 5 else "c"])


def wooden(palette: Palette, name: str, hole: Where, shift: int = 0, lip: int = 0) -> dict[str, Image.Image]:
    """side (no hoops yet), inner and top of a stave vessel."""
    side = staves(palette, name, shift)
    floor = step(planks(palette, 4, name + "_floor", shift=2), palette, WOOD_KEYS, lambda x, y: 1)
    return {f"{name}_side": side, f"{name}_inner": darker(side, palette, WOOD_KEYS, 1, lip),
            f"{name}_top": mouth(end_grain(palette, shift=shift), floor, hole, palette, WOOD_KEYS)}


RUSTY = pal(h=(176, 118, 82), l=(128, 88, 70), m=(100, 68, 56), d=(74, 50, 44), r=(150, 82, 46), e=(30, 20, 15))
BARREL_HOOPS = art(
    "", "", "",
    "lhllrlhlllrllhll", "mrdmmdmrmdmmdrmd", "eeeeeeeeeeeeeeee",
    "", "", "", "",
    "hllrllhlllrlhlll", "dmmdmrdmmdmmdrmd", "eeeeeeeeeeeeeeee")

VAT_RUNS = (6, 7, 6, 5, 6, 8, 7, 6, 5, 6, 7, 9, 7, 6, 5, 6)


def paint_vat() -> dict[str, Image.Image]:
    """Salt-glazed stoneware, the shoulder dipped in brown glaze that has run."""
    tan = {**SALT_GLAZE}
    brown = {**BROWN_GLAZE}
    turn = lambda x, y: (x in (13, 14)) + (x == 15) * 2 - (x in (3, 4)) + (y in (9, 12)) + (y == 15)
    body = step(ware(tan, "stoneware_vat", speck=0.05, glint=0.02), tan, WARE_KEYS, turn)
    dip = step(ware(brown, "vat_dip", speck=0.02, glint=0.04), brown, WARE_KEYS,
               lambda x, y: turn(x, y) - (y == 2) + (y == 4) + (VAT_RUNS[x] - 1 == y))
    side = layered(body, dip, lambda x, y: y < VAT_RUNS[x])
    inner = darker(step(ware(brown, "vat_inner", speck=0.02, glint=0.01), brown, WARE_KEYS, lambda x, y: y > 9), brown, WARE_KEYS, 1, 2)
    floor = step(ware(brown, "vat_floor", speck=0.02, glint=0.0), brown, WARE_KEYS, lambda x, y: 2)
    rim = step(ware(brown, "vat_rim", speck=0.02, glint=0.05), brown, WARE_KEYS, lambda x, y: -(x < 2 or y < 2))
    return {"stoneware_vat_side": side, "stoneware_vat_inner": inner,
            "stoneware_vat_top": mouth(rim, floor, square(3), brown, WARE_KEYS)}


LEADED = {**LEAD, "S": (188, 197, 208, 255), "T": (164, 174, 188, 255)}
LEAD_SHEET = art(
    "HLLLLLLHLLLLLHLL",
    "LMMMMMMSTDMMMMMM",
    "MMMMMMMSSDMMMMMM",
    "MMMDDMMTSDMMMLMM",
    "MMDMMLMSSJMMMMMM",
    "MMDMMLMSTDMMDDMM",
    "MMMLLMMSSDMDMMLM",
    "MMMMMMMTSDMDMMLM",
    "MMMMMMMSSJMMLLMM",
    "MLMMMMMSTDMMMMMM",
    "MMMMDDMTSDMMMMMM",
    "MMMDMMLSSDMMMMLM",
    "MMMDMMLSTDMDDMMM",
    "MMMMLLMSSJDMMLMM",
    "MMMMMMMTSDMLLMMM",
    "DDDDDDDDJDDDDDDD",
)
LEAD_LIP = art("HLLHLLLLHLLLLHLL", "MLMMLMMDMMLMMMLM", "DD.DJ.DD.DDD.JDD", ".D..D....D.....D")


def paint_lead_tank() -> dict[str, Image.Image]:
    """A boarded box lined with sheet lead; the sheet is dressed over the rim and nailed down."""
    side = step(planks(OAK, 5, "lead_tank", shift=1), OAK, WOOD_KEYS,
                lambda x, y: (x in (2, 13)) - (x in (0, 14)) + (x in (1, 15)))
    side = over(side, LEADED, LEAD_LIP)
    for x in (3, 8, 12):
        stamp(side, LEADED, ("S",), x, 1)
    inner = step(paint(LEADED, LEAD_SHEET), LEADED, "SHLMDJ", lambda x, y: 1 + (y == 1))
    floor = step(paint(LEADED, LEAD_SHEET), LEADED, "SHLMDJ", lambda x, y: 1)
    rim = per_pixel(lambda x, y: LEADED["H" if x < 1 or y < 1 else "D" if x > 14 or y > 14 else "L" if (x * 3 + y) % 7 else "M"])
    return {"lead_tank_side": side, "lead_tank_inner": inner, "lead_tank_top": mouth(rim, floor, square(2), LEADED, "SHLMDJ")}


def bolts(img: Image.Image, spots, palette: Palette = IRON) -> Image.Image:
    return riveted(img, palette, tuple(spots))


def metal(palette: Palette, seed: str, share: float = 0.08) -> Image.Image:
    """Dull rolled plate."""
    rng = random.Random(seed)
    img = per_pixel(lambda x, y: palette["M"])
    px = img.load()
    for _ in range(int(256 * share)):
        x, y, key = rng.randrange(16), rng.randrange(16), rng.choice("LDD")
        for i in range(rng.randint(1, 3)):
            px[(x + i) % 16, y] = palette[key]
    return img


def paint_iron_tank() -> dict[str, Image.Image]:
    """Two courses of riveted plate; top plate with a ring of rivets round an open hatch (6-9)."""
    seams = {1: "H", 2: "D", 8: "H", 9: "J", 14: "D", 15: "J"}
    plate = metal(IRON, "iron_tank")
    side = per_pixel(lambda x, y: IRON[seams[y]] if y in seams else plate.getpixel((x, y)))
    side = step(side, IRON, METAL_KEYS, lambda x, y: (x == 5 and 2 < y < 8) + (x == 11 and 9 < y < 14))
    side = bolts(side, [(x, y) for y in (6, 10) for x in range(2, 16, 4)])
    for x, y0, y1 in ((8, 10, 13), (13, 4, 7), (3, 11, 14)):
        for y in range(y0, y1):
            side.putpixel((x, y), (112, 78, 62, 255) if y > y0 else (134, 86, 60, 255))
    top = step(metal(IRON, "iron_tank_top"), IRON, METAL_KEYS,
               lambda x, y: (x > 14 or y > 14) - (x < 1 or y < 1) + (4 <= x < 12 and 4 <= y < 12 and not (5 <= x < 11 and 5 <= y < 11)))
    top = bolts(top, [(2, 4), (4, 2), (7, 1), (11, 2), (13, 4), (14, 8), (13, 11), (11, 13), (8, 14), (4, 13), (2, 11), (1, 7)])
    dark = {"K": (16, 16, 19, 255), "k": (27, 27, 32, 255), "H": IRON["H"], "L": IRON["L"]}
    top = over(top, dark, art(*[""] * 5, ".....LLLLLH", ".....LKKKKL", ".....LKKKkL", ".....LKKkkL", ".....LKkkkL", ".....HLLLLL", *[""] * 5))
    return {"iron_tank_side": side, "iron_tank_top": top}


LYE = {**LYE_WOOD, "g": (150, 153, 150, 255), "G": (124, 128, 127, 255), "r": (150, 112, 74, 255), "R": (120, 84, 54, 255)}
LYE_RUNS = art(
    "",
    "....g......g....",
    "....gg.....gG...",
    "....gG...g.g....",
    ".....g...g.gg...",
    "...g.....G..g...",
    "...g........G...",
    "...G............",
    "",
    "......g....g....",
    "......gG...g....",
    ".......g..gG....",
    "..g.......g.....",
    ".ggG.gg..ggG..g.",
    "gGgGgGGgGgGGgGgG",
    "",
)


def paint_leaching() -> dict[str, Image.Image]:
    """Bleached boards with alkali runs; a square tank on corner posts, liquor-stained inside."""
    boards = step(planks(LYE_WOOD, 5, "leaching_tank", shift=3), LYE_WOOD, WOOD_KEYS,
                  lambda x, y: (x in (0, 14)) * -1 + (x in (1, 15)) + 2 * (x in (2, 13)))
    stain = step(planks(WET_OAK, 5, "leaching_inner", shift=3), WET_OAK, WOOD_KEYS, lambda x, y: (y == 2) + (y > 11))
    floor = step(planks(WET_OAK, 4, "leaching_floor"), WET_OAK, WOOD_KEYS, lambda x, y: 2)
    return {"leaching_tank_side": over(boards, LYE, LYE_RUNS), "leaching_tank_inner": stain,
            "leaching_tank_top": mouth(end_grain(LYE_WOOD, 5), floor, square(2), WET_OAK, WOOD_KEYS)}


SALT = pal(_1=(252, 252, 250), _2=(230, 232, 232), _3=(204, 204, 202), _4=(178, 180, 182))
PAN_FLOOR = art(
    "1121112111221112",
    "1213.2112.312112",
    "21....3.2....312",
    "12..2......3..21",
    "113.....12...211",
    "21....2113....31",
    "12..3.12321..211",
    "113....231....12",
    "21..1...3..2..31",
    "112.21.....12311",
    "1213.3..2..23121",
    "21....21.......1",
    "12.2.121.3.2..12",
    "21.....3......11",
    "1123.23...321121",
    "2111121121112112",
)
PAN_DRIPS = art(*[""] * 11, "2121121112112121", "31231213.2312132", ".3.12.3...2..13.", "...23......3....", "")


def paint_pan() -> dict[str, Image.Image]:
    """Shallow glazed pan, white with salt where the brine has dried."""
    ware_ = ware(GREY_WARE, "evaporating_pan", speck=0.05, glint=0.02)
    side = over(step(ware_, GREY_WARE, WARE_KEYS, lambda x, y: (y >= 14)), SALT, PAN_DRIPS)
    floor = step(ware_, GREY_WARE, WARE_KEYS, lambda x, y: (x in (1, 2) or y in (1, 2)))
    return {"evaporating_pan_side": side, "evaporating_pan_top": over(floor, SALT, PAN_FLOOR)}


GLINT = {"1": (255, 255, 255, 255), "2": (222, 232, 238, 255), "3": (182, 196, 206, 255), "4": (146, 162, 176, 255)}
CRYSTAL_BITS = {"big": (".12.", "1123", "2133", ".33."), "small": (".1.", "123", ".3."), "chip": ("12", "23")}


def blockwork(palette: Palette, seed: str, height: int = 4, length: int = 8) -> Image.Image:
    """Squared stone laid in courses."""
    rng = random.Random(seed)
    face = ware(palette, seed, speck=0.0, glint=0.0, mottle=0.3)

    def tone(x: int, y: int) -> RGBA:
        course = y // height
        along = (x + course * length // 2) % length
        if y % height == height - 1 or along == length - 1:
            return palette["e"]
        if y % height == 0 or along == 0:
            return palette["a"] if rng.random() < 0.8 else palette["b"]
        return face.getpixel((x, y))
    return per_pixel(tone)


def paint_pond_basin() -> dict[str, Image.Image]:
    side = blockwork(GREY_WARE, "crystallising_pond")
    inner = step(ware(GREY_WARE, "pond_inner", speck=0.0, glint=0.0), GREY_WARE, WARE_KEYS, lambda x, y: 1 + (y == 8) + (y > 13))
    for bit, x, y in (("small", 3, 11), ("chip", 7, 9), ("small", 11, 12), ("chip", 9, 13), ("chip", 1, 10)):
        stamp(inner, GLINT, CRYSTAL_BITS[bit], x, y)
    floor = step(ware(GREY_WARE, "pond_floor", speck=0.0, glint=0.0), GREY_WARE, WARE_KEYS, lambda x, y: 1)
    rim = blockwork(GREY_WARE, "pond_rim", 8, 8)
    top = mouth(rim, floor, square(2), GREY_WARE, WARE_KEYS)
    for bit, x, y in (("big", 9, 9), ("small", 3, 5), ("chip", 7, 4), ("small", 4, 11), ("chip", 12, 4), ("chip", 6, 8), ("chip", 12, 13)):
        stamp(top, GLINT, CRYSTAL_BITS[bit], x, y)
    string = paint({**GLINT, "y": ROPE["b"], "Y": ROPE["c"]}, art(
        "................", "................", "................", "................", "................", "................",
        "................", "................",
        "...y......y.....", "..12.....Y1.....", "..123...1123....", ".1124...2134....", ".2134...1343....", "..34.....34.....",
        "................", "................"))
    return {"crystallising_pond_side": side, "crystallising_pond_inner": inner, "crystallising_pond_top": top,
            "crystallising_pond_string": string}


def paint_filter_rack() -> dict[str, Image.Image]:
    """Posts of peeled pole; a cloth slung in the frame, darker and damp towards the middle."""
    pole = step(staves(PALE_OAK, "filter_rack", 1), PALE_OAK, WOOD_KEYS, lambda x, y: (y in (3, 12)) + (x % 4 == 2))
    rng = random.Random("filter_cloth")

    def cloth(x: int, y: int) -> RGBA:
        reach = max(abs(x - 7.5), abs(y - 7.5))
        key = 1 + (x + y) % 2 + (reach < 5.6) + (reach < 3.4)
        return CLOTH[str(min(5, key + (rng.random() < 0.08)))]
    return {"filter_rack": pole, "filter_rack_cloth": per_pixel(cloth)}


SLUDGE = pal(a=(150, 116, 78), b=(122, 92, 58), c=(98, 72, 45), d=(76, 55, 35), e=(56, 41, 27), s=(98, 72, 45), w=(176, 144, 104))


def paint_settling() -> dict[str, Image.Image]:
    """A strapped wooden tank; the settled mud shows inside and stains the wall up to the overflow."""
    boards = step(planks(OAK, 4, "settling_tank", shift=0), OAK, WOOD_KEYS, lambda x, y: (y == 15))
    side = step(boards, OAK, WOOD_KEYS, lambda x, y: (x in (4, 13)) * 1)
    for x in (2, 11):
        for y in range(16):
            side.putpixel((x, y), IRON["L" if y % 5 else "H"])
            side.putpixel((x + 1, y), IRON["D"])
        stamp(side, IRON, ("H", "J"), x, 6)
        stamp(side, IRON, ("H", "J"), x, 12)
    inner = step(planks(WET_OAK, 4, "settling_inner"), WET_OAK, WOOD_KEYS, lambda x, y: (y == 4) + (y > 9))
    mud = ware(SLUDGE, "sludge", speck=0.0, glint=0.02, mottle=0.5)
    top = mouth(end_grain(OAK), step(mud, SLUDGE, WARE_KEYS, lambda x, y: (x + 2 * y) % 9 == 0), square(2), {**SLUDGE, "f": SLUDGE["e"]}, WARE_KEYS)
    return {"settling_tank_side": side, "settling_tank_inner": inner, "settling_tank_top": top}


# ---------------------------------------------------------------------------
# Fluids: still, condenser, tower
# ---------------------------------------------------------------------------

SOOTED = {**SALT_GLAZE, "z": (58, 47, 38, 255), "Z": (38, 32, 28, 255)}
SOOT_LINE = (12, 12, 11, 12, 13, 13, 12, 11, 12, 12, 13, 14, 13, 12, 12, 13)


def paint_retort() -> dict[str, Image.Image]:
    """Body: boiler with a sooty foot (rows 8-15) and a luted shoulder. Head: glazed cap; the beak is rows 0-3."""
    turn = lambda x, y: (x in (12, 13)) + 2 * (x > 13) - (x in (3, 4)) + (x < 2)
    body = ware(SOOTED, "retort", speck=0.05, glint=0.015)
    body = step(body, SOOTED, "wabcdezZ", lambda x, y: turn(x, y) + max(0, min(4, y - SOOT_LINE[x] + 1)) + (y == 8) - (y == 9))
    lute = {"1": RAW_CLAY["a"], "2": RAW_CLAY["b"], "3": RAW_CLAY["c"]}
    body = over(body, lute, art(*[""] * 6, "1212112121121211", "2322323223232322", *[""] * 8))
    head = step(ware(BROWN_GLAZE, "retort_head", speck=0.02, glint=0.05), BROWN_GLAZE, WARE_KEYS,
                lambda x, y: {0: -1, 3: 2, 4: 1}.get(y, 0) + (x in (10, 11)) - (x in (5, 6)))
    top = step(ware(BROWN_GLAZE, "retort_top", speck=0.02, glint=0.04), BROWN_GLAZE, WARE_KEYS,
               lambda x, y: (x > 10 or y > 10) - (x < 6 and y < 9) + (6 <= x < 10 and 6 <= y < 10) * (1 if x + y > 14 else -1))
    return {"retort_body": body, "retort_head": head, "retort_top": top}


COIL = {"h": (250, 182, 132, 255), **{key: COPPER[key] for key in "lmd"},
        "e": (66, 34, 22, 255), "g": (92, 164, 132, 255), "G": (56, 114, 92, 255)}
COOLING = pal(a=(150, 184, 200), b=(104, 146, 170), c=(78, 118, 146), d=(58, 92, 120), e=(42, 68, 94))


def paint_condenser() -> dict[str, Image.Image]:
    """Stoneware cooling tub; top: water (3-12) with the coil's shadow; coil: a copper tube seen from the side."""
    turn = lambda x, y: (x in (12, 13)) + 2 * (x > 13) - (x in (3, 4))
    tub = step(ware(GREY_WARE, "condenser", speck=0.03, glint=0.03), GREY_WARE, WARE_KEYS,
               lambda x, y: turn(x, y) + {6: -1, 7: 1, 11: 1, 15: 1}.get(y, 0))
    rng = random.Random("cooling")
    water = per_pixel(lambda x, y: COOLING["a" if (x + 2 * y) % 11 == 0 and rng.random() < 0.7 else
                                          "d" if 4 <= x < 12 and 4 <= y < 12 and not (6 <= x < 10 and 6 <= y < 10) else
                                          rng.choice("bccc")])
    rim = step(ware(GREY_WARE, "condenser_rim", speck=0.0, glint=0.03), GREY_WARE, WARE_KEYS, lambda x, y: -(x < 2 or y < 2) + (x > 13 or y > 13))
    top = layered(rim, water, octagon(3, 13, 1))
    coil = rows_of(COIL, "hlmdhlmdhlmdhlmd", "coil", {"m": "l", "l": "m"}, 0.14)
    coil = dots(coil, COIL, {"g": ((2, 6), (3, 6), (11, 2), (6, 13), (13, 10)), "G": ((2, 7), (11, 3), (7, 13), (13, 11))})
    return {"condenser_tub": tub, "condenser_top": top, "condenser_coil": coil}


COKE = pal(K=(20, 19, 21), J=(38, 37, 42), M=(62, 62, 70), L=(92, 93, 104), H=(124, 126, 138))


def packing(seed: str) -> Image.Image:
    """Lumps of coke, each two or three pixels with a lit top left."""
    rng = random.Random(seed)
    img = per_pixel(lambda x, y: COKE["K"])
    for y in range(0, 16, 3):
        for x in range(-(y % 2), 16, 4):
            stamp(img, COKE, rng.choice([("LM.", "MJJ"), ("HLM", "MJJ"), (".LM", "MMJ"), ("LMJ", "JJ.")]), x + rng.randint(0, 1), y)
    return img


SIGHT = {**SALT_GLAZE, **IRON, "1": (206, 226, 228, 255)}
SIGHT_GLASS = art(
    "", "",
    ".....HLLLLM.....",
    "....HJJJJJJD....",
    "....LJ1...JD....",
    "....LJ1...JD....",
    "....LJ....JD....",
    "....LJ....JD....",
    "....LJ....JD....",
    "....LJ....JD....",
    "....LJ...1JD....",
    "....LJ...1JD....",
    "....MJJJJJJD....",
    ".....DDDDDJ.....",
    "", "")


def paint_tower() -> dict[str, Image.Image]:
    """A stoneware section with bolted flanges; the window shows the coke, the open end shows it from above."""
    turn = lambda x, y: (x in (12, 13)) + 2 * (x > 13) - (x in (3, 4))
    side = step(ware(SALT_GLAZE, "absorption_tower", speck=0.05, glint=0.03), SALT_GLAZE, WARE_KEYS,
                lambda x, y: turn(x, y) + {0: -1, 1: 1, 2: 2, 14: -1, 15: 2}.get(y, 0))
    side = bolts(side, [(x, y) for y in (0, 14) for x in (4, 11)])
    window = layered(side, packing("sight"), lambda x, y: 6 <= x < 10 and 4 <= y < 12)
    window = over(window, SIGHT, SIGHT_GLASS)
    rim = step(ware(SALT_GLAZE, "tower_rim", speck=0.03, glint=0.03), SALT_GLAZE, WARE_KEYS, lambda x, y: -(x < 1 or y < 1) + (x > 14 or y > 14))
    rim = bolts(rim, [(x, y) for x, y in ((4, 0), (10, 0), (4, 14), (10, 14), (1, 4), (1, 10), (14, 4), (14, 10))])
    return {"absorption_tower_side": side, "absorption_tower_window": window,
            "absorption_tower_top": layered(rim, packing("tower_top"), octagon(2, 14, 1))}


# ---------------------------------------------------------------------------
# Fluids: pipes, valves, pump. Regions of a pipe texture (u, v, width, height):
#   0,0   w x 16  the pipe, running down the texture (w = 6, or 4 for thin pipes); lit from the left
#   6,0   2 x 8   edge of a flange or socket, lying across the pipe
#   8,0   8 x 8   a fitting: elbow, tee or end
#   8,8   8 x 8   the pipe seen end-on: flange face round the bore
# ---------------------------------------------------------------------------

def pipe_sheet(palette: Palette, tones: str, edge: str, seed: str, wear: dict[str, str], fitting: tuple[str, ...], bore: tuple[str, ...]) -> Image.Image:
    img = columns(palette, tones.ljust(16, tones[-1]), seed, wear)
    px = img.load()
    for y in range(16):
        for x in (6, 7):
            px[x, y] = palette[edge[y % 8] if x == 6 else edge[y % 8 + 8]]
    stamp(img, palette, fitting, 8, 0)
    stamp(img, palette, bore, 8, 8)
    return img


PIPE_SHEETS = {
    "ceramic_pipe": (BROWN_GLAZE, "bwabcd", "wabbbcdd" "abbcccde", {"b": "a", "c": "s"},
                     ("wabbbbbc", "abbwabcd", "bbabbbcd", "bwbbsbcd", "bbbbbcdd", "bsbbbccd", "bccccdde", "cddddeee"),
                     ("wabbbbbc", "abddddcd", "bdKKKKbd", "bdKKKeac", "bdKKeeac", "bdKeeeac", "bcaaaabd", "cddccdde")),
    "lead_pipe": (LEADED, "LSHMDJ", "SHLLMMDD" "LMMMMDDJ", {"M": "L", "H": "L"},
                  ("HLLLLLMD", "LSSTLMMD", "LSTLMMDD", "LTLMLMMD", "LLMMMMDD", "LMMLMMDJ", "MMMMDDDJ", "DDDDDJJJ"),
                  ("LLLLLLMD", "LMDDDDMD", "LDKKKKLD", "LDKKKkLD", "LDKKkkLD", "LDKkkkLD", "MMLLLLMJ", "DDDDDDJJ")),
    "cast_iron_pipe": (CAST_IRON, "MHLMDJ", "HLLMMMDD" "MMMDDDJJ", {"M": "D", "L": "M"},
                       ("HLLLLLLM", "LHDMMHDD", "LJMMMJMD", "LMMLMMMD", "LMMMMDMD", "LHMMMHMD", "LJDDDJDD", "MDDDDDDJ"),
                       ("LHLLLLHM", "HJMDDMJD", "LMKKKKMD", "LDKKKkLD", "LDKKkkLD", "LMKkkkMD", "HJMLLMHD", "MDDDDDJJ")),
    "gas_pipe": ({**CAST_IRON, "R": (106, 70, 50, 255), "G": (34, 34, 38, 255)}, "GHMGJJ", "LMMGGGJJ" "MGGGJJJJ", {"G": "J", "M": "R"},
                 ("LMMMGGGJ", "MLMGGGGJ", "MMGGRGGJ", "MGGGGGJJ", "GGGGGGJJ", "GRGGGJJJ", "GGGJJJJJ", "JJJJJJJJ"),
                 ("LMMMGGGJ", "MGJJJJGJ", "MJKKKKMJ", "GJKKKKMJ", "GJKKKkMJ", "GJKKkkMJ", "GGMMMMGJ", "JJJJJJJJ")),
}


def paint_pipes() -> dict[str, Image.Image]:
    out = {}
    for name, (palette, tones, edge, wear, fitting, bore) in PIPE_SHEETS.items():
        holes = {"K": (14, 14, 16, 255), "k": (30, 30, 34, 255)}
        out[name] = pipe_sheet({**palette, **holes}, tones, edge, name, wear, fitting, bore)
    return out


VALVE_PAL = {**CAST_IRON, **REDSTONE, "W": (92, 12, 10, 255), "K": (18, 10, 10, 255), "z": (70, 44, 40, 255), "Z": (48, 30, 28, 255)}
# valve:   0,0 8x8 body with its gland nut; 8,0 8x8 bonnet and stem (stem 11-12); 0,8 16x2 wheel rod; 0,10 4x4 hub
VALVE_SHEET = art(
    "HLLLLLLMLLLLHLLM",
    "LMMHLMMDLMMMHDMD",
    "LMLMMDMDLMMMHDMD",
    "LHMDDLMDLHMMHDHD",
    "LLMDJLDDLJMMHDJD",
    "LMDLLMDDLMMMHDMD",
    "LMMDDDDJLMMMLDMD",
    "MDDDDDDJMDDDDDDJ",
    "PRRPRRRRRPRRRRrR",
    "rrWrrrWrrrrWrrrW",
    "RPRr............",
    "PLDr............",
    "RDJr............",
    "rrrW............",
    "", "")
# redstone_valve: 0,0 8x8 housing; 8,0 6x4 lamp
ACTUATOR = {
    "off": art("HLLLLLLMzzzzzz..", "LMMMMMMDzZzzZz..", "LMzzzzMDzzZZzZ..", "LMzZZzMDZZZZZZ..", "LMzZZzMD........", "LMZZZZMD........",
               "LMMMMMMD........", "MDDDDDDJ........", *[""] * 8),
    "on": art("HLLLLLLMRRPPRR..", "LMMMMMMDRPPPRr..", "LMRRRRMDRRPRRr..", "LMRPPrMDrRRrrr..", "LMRPRrMD........", "LMRrrrMD........",
              "LMMMMMMD........", "MDDDDDDJ........", *[""] * 8),
}

PUMP_PAL = {**CAST_IRON, **BRASS, "K": (16, 16, 18, 255), "k": (30, 30, 34, 255)}
PUMP_FLANGE = art(
    "", "", "", "",
    "....LHLLLLHM....",
    "....HJMMMMJD....",
    "....LMDJJDMD....",
    "....LMJKKkLD....",
    "....LMJKkkLD....",
    "....LMDkkLMD....",
    "....HJMLLMHD....",
    "....MDDDDDJJ....",
    "", "", "", "")
# 0,0 8x8 spoked wheel; 8,0 8x4 brass band; 8,4 8x4 crank housing; 0,8 16x4 shaft lying down; 0,12 8x4 foot
PUMP_DRIVE = art(
    ".LHHLLL.BGBBGBGG",
    "LMDDDDMLGggGggGg",
    "HDkMMkDMgqggqggq",
    "LDMHLMDMqqqqqqqq",
    "LDMLMMDDHLLLLLLM",
    "LDkMMkDDLHMMMMHD",
    "LMDDDDDDLMMMMMMD",
    ".LMDDDD.MDDDDDDJ",
    "LLHLLLLHLLLLHLLL",
    "HHLHHHHLHHHHLHHH",
    "MMMMMMMMMMMMMMMM",
    "DDJDDDDDJDDDDJDD",
    "LLLLLLLM........",
    "MMHMMHMD........",
    "DDJDDJDD........",
    "JJJJJJJJ........",
)


def paint_pump() -> dict[str, Image.Image]:
    rng = random.Random("pump_body")
    ribs = "LHMMDJLHMMDJLHMM"
    barrel = per_pixel(lambda x, y: IRON[ribs[x] if rng.random() > 0.08 else "M"])
    barrel = step(barrel, IRON, METAL_KEYS, lambda x, y: (y > 10) + (y > 12) - (y == 5))
    flange = over(metal(CAST_IRON, "pump_flange"), PUMP_PAL, PUMP_FLANGE)
    gilt = {**PUMP_PAL, "H": BRASS["B"], "L": BRASS["G"], "M": BRASS["g"], "D": BRASS["q"], "J": (84, 60, 24, 255)}
    outlet = over(per_pixel(lambda x, y: BRASS["G" if y < 8 else "g"]), gilt, PUMP_FLANGE)
    return {"pump_body": barrel, "pump_flange": flange, "pump_outlet": outlet, "pump_drive": paint(PUMP_PAL, PUMP_DRIVE)}


# ---------------------------------------------------------------------------
# Fluids: flues, gas holder
# ---------------------------------------------------------------------------

def paint_flues() -> dict[str, Image.Image]:
    bricks = paint_bricks()
    bore = soot_over(bricks, lambda x, y: 0.72 + 0.1 * ((x * 5 + y * 3) % 3 == 0))
    lip = soot_over(bricks, lambda x, y: 0.25 + 0.3 * square(4)(x, y))
    return {"chimney_inner": bore, "chimney_top": layered(lip, per_pixel(lambda x, y: (18, 14, 14, 255)), square(5)),
            "flue_side": soot_over(bricks, lambda x, y: 0.12 + 0.12 * (y < 2)),
            "flue_top": soot_over(step(blockwork(GREY_WARE, "flue_top", 8, 16), GREY_WARE, WARE_KEYS, lambda x, y: 1), lambda x, y: 0.12)}


SEAL = {**IRON, "u": (96, 128, 142, 255), "v": (44, 68, 82, 255), "V": (26, 42, 54, 255)}


def paint_gas_holder() -> dict[str, Image.Image]:
    """Tank: riveted ring with a stiffener. Bell: lapped sheets, lighter, with a wet foot. Top: water seal round the bell."""
    turn = lambda x, y: (x in (12, 13)) + 2 * (x > 13) - (x in (3, 4))
    tank = step(metal(IRON, "gas_tank"), IRON, METAL_KEYS, lambda x, y: turn(x, y) + {9: -1, 10: 1, 12: -1, 13: 1, 15: 1}.get(y, 0))
    tank = bolts(tank, [(x, 10) for x in range(2, 16, 4)])
    pale = {**IRON, "M": IRON["L"], "L": IRON["H"], "H": (190, 192, 198, 255), "D": IRON["M"], "J": IRON["D"]}
    bell = step(metal(pale, "gas_bell", 0.05), pale, METAL_KEYS, lambda x, y: turn(x, y) + (x in (5, 10)) + (y == 3) - (y == 2))
    bell = bolts(bell, [(x, 4) for x in (4, 7, 11)], pale)
    bell = over(bell, {"r": (124, 92, 74, 255), "R": (96, 72, 62, 255)}, art(*[""] * 8, "...r.....r..r...", "rrRrrrRrrrrRrrRr", *[""] * 6))
    roof = step(metal(pale, "gas_roof", 0.05), pale, METAL_KEYS,
                lambda x, y: (x + y > 21) - (x + y < 9) + (x == 8) * (y != 8) + (y == 8) * (x != 8))
    roof = bolts(roof, [(4, 4), (11, 4), (4, 10), (11, 10), (7, 3), (7, 11)], pale)
    rng = random.Random("seal")
    water = per_pixel(lambda x, y: SEAL[rng.choice("vvvvVu")])
    rim = step(metal(IRON, "tank_rim", 0.03), IRON, METAL_KEYS, lambda x, y: -(x < 1 or y < 1))
    return {"gas_holder_tank": tank, "gas_holder_bell": bell,
            "gas_holder_top": layered(layered(rim, water, octagon(1, 15)), roof, octagon(2, 14))}


# ---------------------------------------------------------------------------
# Fluids: sensors. Regions:
#   float_switch(_on):    0,0 8x8 mounting plate; 8,0 6x6 housing face; 8,6 6x2 housing edge; 0,8 8x2 arm; 0,10 4x4 ball; 4,10 2x2 lamp
#   hydrometer_switch:    0,0 8x8 plate; 8,0 6x2 brass cap edge; 8,2 6x6 cap face; 0,8 4x4 bulb; 4,8 2x7 stem; 8,8 4x8 glass tube
#   pressure_switch(_n):  0,0 10x10 dial (n = 0, 1, 2 needle); 10,0 6x6 brass back; 0,10 16x3 brass edge
# ---------------------------------------------------------------------------

SENSOR = {**OAK, **REDSTONE, "G": BRASS["G"], "B": BRASS["B"], "g": BRASS["g"], "q": BRASS["q"], "z": (70, 34, 30, 255), "Z": (48, 24, 22, 255),
          "1": COPPER["h"], "2": COPPER["l"], "3": COPPER["m"], "4": COPPER["d"], "K": (30, 24, 20, 255)}


def paint_float(lit: bool) -> Image.Image:
    lamp = "PR/Rr" if lit else "zz/zZ"
    a, b = lamp.split("/")
    return paint(SENSOR, art(
        "aaabaaaaBBGGGg..",
        "bGbbbcGdBGgggq..",
        "bbbcbbbdGgBGgq..",
        "bcbbbbbdGgGqgq..",
        "bbbbccbdGggggq..",
        "bGbbbbGdgqqqqq..",
        "bbcbbbbdBGGBGg..",
        "ddeddedegqqgqq..",
        "GBGGBGGg........",
        "qgqqgqqq........",
        "1122" + a + "..........",
        "1223" + b + "..........",
        "2233............",
        "3344............",
        "", ""))


GLASSY = {**SENSOR, "w": (246, 240, 220, 255), "t": (66, 54, 48, 255), "o": (214, 236, 240, 255), "O": (158, 198, 208, 255), "v": (104, 146, 160, 255)}
HYDROMETER = art(
    "aaabaaaaBBGBGg..",
    "bGbbbcGdgqgqqq..",
    "bbbcbbbdBBGGGg..",
    "bcbbbbbdBGGggq..",
    "bbbbccbdGGqqgq..",
    "bGbbbbGdGgqqgq..",
    "bbcbbbbdGggggq..",
    "ddeddedegqqqqq..",
    "PRRrtw..oOOO....",
    "RRrrww..o..v....",
    "Rrrrtw..o..v....",
    "rrrZww..o..v....",
    "....tw..o..v....",
    "....ww..o..v....",
    "....tw..o..v....",
    "........vvvv....",
)

GAUGE = {**BRASS, **REDSTONE, "w": (246, 242, 226, 255), "W": (214, 206, 182, 255), "t": (46, 40, 38, 255), "z": (70, 48, 18, 255)}
DIAL_FACE = (
    "..BBBGGG........",
    ".BqwwwwqG.......",
    "BqwtwwtwqG......",
    "BwtwwwwtWg......",
    "BwwwwwwwWg......",
    "GtwwwwwWtg......",
    "GwwwwwwWWg......",
    "GqwwwwWWqq......",
    ".GqWWWWqq.......",
    "..ggggqq........",
)
NEEDLES = {0: ((2, 6), (3, 6), (4, 5)), 1: ((4, 2), (4, 3), (4, 4)), 2: ((7, 6), (6, 6), (5, 5))}


def paint_gauge(needle: int) -> Image.Image:
    img = blank()
    stamp(img, GAUGE, DIAL_FACE, 0, 0)
    stamp(img, GAUGE, ("BGGGGg", "GggggQ".replace("Q", "q"), "GgqqGq", "GgqqGq", "GgGGgq", "gqqqqq"), 10, 0)
    stamp(img, GAUGE, ("BBGBBGGBBGBBGGBG", "gGggGgggGggGgggG", "qqqqqqqqqqqqqqqq"), 0, 10)
    for x, y in NEEDLES[needle]:
        img.putpixel((x, y), GAUGE["R"])
    img.putpixel((5, 5), GAUGE["t"])
    return img


def build_fluids() -> dict[str, Image.Image]:
    bucket = wooden(PALE_OAK, "wooden_bucket", octagon(4, 12, 1), shift=1, lip=4)
    bucket["wooden_bucket_side"] = over(bucket["wooden_bucket_side"], HOOP, BUCKET_HOOPS)
    barrel = wooden(DARK_OAK, "large_barrel", octagon(3, 13, 1))
    barrel["large_barrel_side"] = over(barrel["large_barrel_side"], RUSTY, BARREL_HOOPS)
    trough = planks(WET_OAK, 4, "wooden_trough", shift=1)
    return {
        "earthen_jar_side": paint_earthen_side(), "earthen_jar_top": jar_mouth(RED, "abcde", "earthen_lip"),
        "glazed_jar_side": paint_glazed_side(), "glazed_jar_top": jar_mouth(ASH_GLAZE, "wabcd", "glazed_lip"),
        **bucket, "wooden_bucket_rope": columns(ROPE, "abcdabcdabcdabcd", "bucket_rope", {"b": "c", "c": "b"}, 0.4),
        **barrel, **paint_vat(), **paint_lead_tank(), **paint_iron_tank(), **paint_leaching(), **paint_pan(),
        **paint_pond_basin(), **paint_filter_rack(), **paint_settling(), **paint_retort(), **paint_condenser(), **paint_tower(),
        "wooden_trough": trough, "wooden_trough_inner": step(trough, WET_OAK, WOOD_KEYS, lambda x, y: 1 + (y == 15)),
        **paint_pipes(), "valve": paint(VALVE_PAL, VALVE_SHEET),
        "redstone_valve": paint(VALVE_PAL, ACTUATOR["off"]), "redstone_valve_on": paint(VALVE_PAL, ACTUATOR["on"]),
        **paint_pump(), **paint_flues(), **paint_gas_holder(),
        "float_switch": paint_float(False), "float_switch_on": paint_float(True), "hydrometer_switch": paint(GLASSY, HYDROMETER),
        **{f"pressure_switch_{n}": paint_gauge(n) for n in NEEDLES},
    }


# ---------------------------------------------------------------------------
# Life: stone, bark, baskets, grass
# ---------------------------------------------------------------------------

GRIT = {**STONE, "S": (206, 201, 190, 255), "x": (44, 40, 35, 255), "f": (238, 230, 210, 255), "F": (216, 204, 178, 255)}


def paint_quern() -> dict[str, Image.Image]:
    """Side: runner stone on rows 7-10, bed stone on 11-15, flour in the joint. Top: eye, furrows, floury rim."""
    base = mottle(GRIT, "t", "quern", (("o", 14, 2, 1), ("s", 12, 2, 1), ("n", 8, 1, 1), ("o", 10, 1, 2)))
    side = over(base, GRIT, art(*[""] * 7, "sSSssSSssSssSSss", "", "o..o..o...o..o..", "nnonnnonnnnonnno",
                                "fFSfsFfSsfFsSfFs", "sS.ss.SsssS.ss.s", "", "o...o...o....o..", "nnnonnnnonnnnonn"))

    def furrow(x: int, y: int) -> RGBA:
        dx, dy = x - 7.5, y - 7.5
        r, turn = math.hypot(dx, dy), math.atan2(dy, dx)
        if r < 1.8:
            return GRIT["x"]
        if r < 2.6:
            return GRIT["n"]
        if r > 6.3:
            return GRIT["fFsS"[(x * 3 + y * 5) % 4]]
        if r > 5.6:
            return GRIT["o" if dx + dy > 0 else "S"]
        return GRIT["o"] if (turn + r * 0.16) % (math.pi / 4) < 0.24 else base.getpixel((x, y))
    return {"quern_side": side, "quern_top": per_pixel(furrow)}


def paint_bark_box() -> dict[str, Image.Image]:
    """Bark bent into a drum and sewn; a flat lid with a stitched edge and a toggle."""
    skin = mottle(BARK, "2", "bark_box", (("3", 20, 3, 1), ("1", 9, 3, 1), ("4", 5, 2, 1)))
    side = over(skin, BARK, art(*[""] * 5, "1111211112111121", "2cC22cC22cC22cC2", "3333333333333333", "4444444444444444", "",
                                "......cc........", ".....C4.C.......", "......cc........", ".....C4.C.......", "......cc........", "4334443344433444"))

    def lid(x: int, y: int) -> RGBA:
        r = math.hypot(x - 7.5, y - 7.5)
        if 5.2 < r < 6.4 and (x + y) % 3 == 0:
            return BARK["c"]
        return BARK["1" if r > 6.4 and x + y < 15 else "3" if r > 6.4 or int(r * 1.3) % 3 == 0 else "2"]
    top = over(per_pixel(lid), BARK, art(*[""] * 6, "......pppp", "......qrrq", "......3333"))
    return {"bark_box_side": side, "bark_box_top": top}


def paint_basket() -> dict[str, Image.Image]:
    upper, lower = "12112234", "23323345"
    weave = per_pixel(lambda x, y: WITHE[(lower if y % 2 else upper)[(x + (4 if y // 2 % 2 else 0)) % 8]])
    inner = step(weave, WITHE, "12345", lambda x, y: 1 + (y > 12))
    rim = per_pixel(lambda x, y: WITHE["12"[(x + y) // 2 % 2] if (x + y) % 4 else "4"])
    return {"wicker_basket": weave, "wicker_basket_inner": inner,
            "wicker_basket_top": mouth(rim, step(weave, WITHE, "12345", lambda x, y: 1), octagon(3, 13, 1), WITHE, "12345")}


RAWHIDE = {**HIDE, "x": (62, 42, 30, 255), "X": (46, 31, 23, 255)}


def paint_boiling_pit() -> dict[str, Image.Image]:
    """A pit banked with earth and stones; the hide lining is pegged over the rim, hair side down."""
    earth = mottle(EARTH, "2", "pit", (("3", 18, 2, 1), ("1", 12, 2, 1), ("4", 8, 1, 1)))
    side = over(earth, EARTH, art(*[""] * 10, "..pp......pp....", ".pppP....ppPP..p", ".pPPP.pp.pPPP.pp", "PPPP4.pPP.PP4.PP", "4PP4..PPP4.44.P4", "4444444444444444"))
    skin = mottle(RAWHIDE, "P", "lining", (("p", 14, 2, 1), ("h", 9, 2, 1), ("P", 6, 3, 1)))
    inner = step(skin, RAWHIDE, "pPhfFDxX", lambda x, y: 1 + (y > 12) + (y == 11) + ((x * 7 + y) % 9 == 0))
    rim = over(earth, RAWHIDE, art(
        "", "..ppPpppPpPppp..", ".pphPpPPphPpPhp.", ".pP..........Pp.", ".ph..........hP.", ".Pp..........pP.", ".pP..........Pp.", ".pp..........hP.",
        ".hP..........Pp.", ".pP..........pP.", ".Pp..........Ph.", ".pp..........pP.", ".ph..........PP.", ".pPpPhPpPPphPPP.", "..PPphPPpPPhPP..", ""))
    floor = step(skin, RAWHIDE, "pPhfFDxX", lambda x, y: 3 + (x < 4 or y < 4))
    top = layered(rim, floor, square(3))
    rng = random.Random("pitwater")
    water = per_pixel(lambda x, y: EARTH["l" if (x * 3 + y * 5) % 17 == 0 else rng.choice("WWWwv")])
    water = over(water, EARTH, art("", "", "", "", ".....ll..", "......l...", "", "...........gg...", "....g......gG...", "....G...........", "", "..........ll....", "", "...ll..........."))
    return {"boiling_pit_side": side, "boiling_pit_inner": inner, "boiling_pit_top": top, "boiling_pit_water": water}


def straw(seed: str, vertical: bool = True) -> Image.Image:
    """Combed dry grass: every stalk keeps its tone for a few pixels."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    for a in range(16):
        b = 0
        while b < 16:
            key, length = rng.choice("aagggee"), rng.randint(3, 7)
            for i in range(b, min(16, b + length)):
                px[(a, i) if vertical else (i, a)] = GRASS[key]
            b += length
    return img


def paint_thatch() -> dict[str, Image.Image]:
    """Roof in ragged courses running down the slope (rows), its fringe, and the poles underneath."""
    rng = random.Random("courses")
    drop = [rng.choice((0, 0, 1)) for _ in range(16)]
    tone = [rng.choice("aagge") for _ in range(16)]
    thatch = per_pixel(lambda x, y: GRASS[tone[(x + y // 5 * 5) % 16]])
    top = step(thatch, GRASS, "aged", lambda x, y: {0: 3, 1: 1, 4: -1}.get((y - drop[x]) % 5, 0) if (y - drop[x]) % 5 else 2)
    under = step(straw("under"), GRASS, "aged", lambda x, y: 1 + (y % 5 == 0))
    pole = {"a": (150, 110, 68, 255), "b": (120, 84, 50, 255), "d": (60, 41, 26, 255)}
    for y in (2, 7, 12):
        for x in range(16):
            under.putpixel((x, y), pole["a" if x % 5 else "b"])
            under.putpixel((x, y + 1), pole["b"])
            under.putpixel((x, y + 2), pole["d"])
    fringe = straw("fringe")
    px = fringe.load()
    for x in range(16):
        for y in range(16):
            if y >= 2 + (x * 7 % 5 + drop[x]) % 4:
                px[x, y] = CLEAR
    return {"lean_to_thatch": top, "lean_to_under": under, "lean_to_fringe": fringe}


def paint_grass_bed() -> dict[str, Image.Image]:
    """Rolls of dry grass seen from the side (rows 11-15) and end-on (four rolls, 4 px each)."""
    top = straw("bed", vertical=False)
    top = step(top, GRASS, "aged", lambda x, y: (y % 4 == 3) * 2 - (y % 4 == 0))
    for x in (3, 12):
        for y in range(16):
            for i, key in enumerate("rR"):
                top.putpixel((x + i, y), GRASS[key if y % 4 != 3 else "R"])
    ends = per_pixel(lambda x, y: GRASS["aagd"[int(math.hypot(x % 4 - 1.5, y % 4 - 1.5) * 1.6)]])
    ends = step(ends, GRASS, "aged", lambda x, y: (x * 5 + y * 3) % 7 == 0)
    return {"grass_bed": top, "grass_bed_ends": ends}


# ---------------------------------------------------------------------------
# Life: rack, pot, oven, vats
# ---------------------------------------------------------------------------

# Three strips, 3 px of face and 1 px of edge each, hung from row 0.
STRIPS = art("1123112311230000", "1223122311230000", "1f23112312230000", "1223122312f30000", "11231f2311230000", "12231f3312230000",
             "12f3112311230000", "1233122312330000", "2233123322330000", "2333223323330000")


def meat(shades: tuple[tuple[int, int, int], ...], fat: tuple[int, int, int]) -> Image.Image:
    a, b, c = shades
    return paint({**pal(_1=a, _2=b, _3=c, f=fat), "0": CLEAR}, STRIPS)


def paint_pot() -> dict[str, Image.Image]:
    """Cord-marked cooking pot: rows 5-15; soot climbs the round bottom. Top: lip 4-11, dark mouth 5-10."""
    clay = {**RED, "S": (74, 42, 33, 255), "t": (46, 31, 28, 255)}
    turn = lambda x, y: (x in (4, 5)) * -1 + (x == 11) + 2 * (x >= 12) + {5: -1, 6: 1, 8: 1}.get(y, 0)
    side = step(ware(clay, "claypot", speck=0.0, glint=0.0, mottle=0.3), clay, "abcde", turn)
    side = step(side, clay, "abcde", lambda x, y: (y in (7, 9) and (x + y) % 2 == 0))
    side = over(side, clay, art(*[""] * 11, "..s....s.....s..", "s.Ss..sSs...sSs.", "SsSSssSSSs.sSSSs", "SStSSSStSSSSStSS", "ttSttttSttttSttt"))
    lip = step(ware(clay, "potlip", speck=0.0, glint=0.0, mottle=0.2), clay, "abcde", lambda x, y: (x > 10 or y > 10) - (x < 5 or y < 5))
    hole = per_pixel(lambda x, y: (28, 18, 16, 255) if x + y < 15 else (48, 28, 23, 255))
    return {"clay_pot_side": side, "clay_pot_inner": soot_over(step(side, clay, "abcde", lambda x, y: 2), lambda x, y: 0.35),
            "clay_pot_top": layered(lip, hole, octagon(5, 11, 1))}


ARCH_RING = art(
    "", "", "",
    "....mmmmmmmm....",
    "...mbamabmabm...",
    "..mabmbbmbbmcm..",
    "..mbcm....mbcm..",
    "..mmm......mmm..",
    ".mabm......mabm.",
    ".mbcm......mbcm.",
    ".mmmm......mmmm.",
    ".mabm......mabm.",
    "aaaaabaaaabaaaab",
    "bccbcccbccccbccc",
    "mmmmmmmmmmmmmmmm",
    "")


def paint_oven() -> dict[str, Image.Image]:
    """Brick shell; the arch leaves the mouth (columns 4-11, rows 5-11) to the model. Bread sheet: dough 0,0 8x8,
    crust 8,0 8x8, ash bed 0,8 8x8, embers 8,8 8x8."""
    bricks = paint_bricks()
    soot = lambda x, y: max(0.0, 0.5 - 0.12 * max(0, 5 - y)) if 3 <= x < 13 and y < 5 else 0.0
    front = over(soot_over(bricks, soot), OVEN, ARCH_RING)
    inner = soot_over(bricks, lambda x, y: 0.62 + 0.1 * ((x * 3 + y * 7) % 4 == 0))
    glow = {**OVEN_GLOW}
    lit = per_pixel(lambda x, y: mix(inner.getpixel((x, y)), glow["o" if y > 8 else "R"], 0.28 + 0.035 * max(0, y - 4)))
    slab = soot_over(blockwork(GREY_WARE, "oven_top", 8, 8), lambda x, y: 0.1 + 0.25 * (math.hypot(x - 7.5, y - 7.5) < 4.5))
    top = over(slab, OVEN, art(*[""] * 5, ".....mmmmmm.....", ".....mKKKKm.....", ".....mKKKJm.....", ".....mKKJJm.....", ".....mKJJIm.....", ".....mmmmmm....."))
    loaf = {**pal(a=(250, 240, 214), b=(236, 220, 184), c=(212, 190, 148), d=(178, 152, 112), A=(232, 176, 98), B=(204, 138, 62), C=(166, 102, 42), D=(118, 68, 30),
                  _1=(150, 146, 140), _2=(116, 112, 108), _3=(80, 76, 74), _4=(50, 46, 46)), **{k: glow[k] for k in "rRoOyY"}}
    bread = paint(loaf, art(
        "aaaabaabAABAABBB", "aabbabbbABACABBC", "abaaabbcBABCBACC", "aabbbabcABBCABBC", "ababbbbcBACBACBC", "bbabbbccABCBBBCD", "bbbbcbcdBBBCBCCD", "ccdccddd" "CDCDDCDD",
        "1121322" "1" "OyoROoRr", "2132123" "2" "oORroyOR", "1213412" "1" "RoyYOoRo", "3122132" "3" "rRoOyRrR", "2134121" "2" "oRrRoOyo", "1221321" "4" "yoROoRrR", "2312213" "1" "ORoyOoRo", "3243232" "3" "rRrRoRrr"))
    fire = paint(glow, art(
        "................", "................", "................", ".......r........", "...r...R....r...", "...R..rRr...R...", "..rRr.RoR..rRr..", "..RoR.RoRr.RoR..",
        ".rRoRrRoORrRoRr.", ".RoORRoOoRRoORR.", ".RoOoRoOOoRoOoR.", "rRoyOooOyOooyoRr", "RooyyOoyyOoyyooR", "RoOyYyOyYyOyYyoR", "RoOYYYyYYYyYYyOR", "roOyYYYyYYYyyOor"))
    return {"brick_oven_side": bricks, "brick_oven_front": front, "brick_oven_top": top, "brick_oven_inner": inner,
            "brick_oven_inner_lit": lit, "brick_oven_bread": bread, "brick_oven_fire": fire}


def paint_trough() -> dict[str, Image.Image]:
    boards = planks({**TROUGH, "f": TROUGH["e"]}, 6, "manure_pen", shift=2)
    rng = random.Random("dung")
    dung = per_pixel(lambda x, y: TROUGH[rng.choice("122233334")])
    for x, y, dx, dy in ((2, 3, 1, 1), (5, 9, 1, -1), (9, 4, 1, 0), (11, 10, 1, 1), (7, 12, 1, 0), (12, 6, 0, 1), (3, 7, 1, 0), (6, 2, 0, 1), (8, 7, 1, 1), (1, 12, 1, -1), (13, 2, -1, 1)):
        for i in range(3):
            dung.putpixel(((x + dx * i) % 16, (y + dy * i) % 16), TROUGH["s" if i < 2 else "S"])
    return {"manure_pen_side": boards, "manure_pen_fill": dung}


VAT_HOOPS = art(*[""] * 7, "xXyxxXyxxXyxxXyx", "yYXyyYXyyYXyyYXy", "", "", "", "", "XyxxXyxxXyxxXyxx", "YXyyYXyyYXyyYXyy", "")


def paint_tanning_pit() -> dict[str, Image.Image]:
    """Staves bound with withes, black-brown inside from the bark liquor; scraps of bark on the bottom."""
    wood = {**VAT, "e": (52, 34, 21, 255), "f": VAT["o"]}
    side = over(staves(wood, "tanning_pit", 0), VAT, VAT_HOOPS)
    stained = {"a": VAT["l"], "b": VAT["m"], "c": VAT["n"], "d": (58, 34, 19, 255), "e": VAT["o"], "f": (34, 20, 13, 255)}
    inner = step(staves(stained, "tanning_inner", 0), stained, WOOD_KEYS, lambda x, y: (y == 6) + (y > 12))
    floor = over(planks(stained, 4, "tanning_floor"), {**BARK}, art("", "", "", "", ".....33.........", ".....23...2.....", "..........33....", "....2...........", "....33......3...", ".........2..2...", ".......2333.....", "", "....." "33"))
    return {"tanning_pit_side": side, "tanning_pit_inner": inner,
            "tanning_pit_top": mouth(end_grain(wood), floor, octagon(2, 14, 1), stained, WOOD_KEYS)}


def paint_loom() -> dict[str, Image.Image]:
    """Warp: one thread every other pixel. Cloth: plain weave with a selvedge."""
    warp = per_pixel(lambda x, y: CLEAR if x % 2 else LINEN["1" if (x // 2 + y // 3) % 3 else "2"])
    cloth = per_pixel(lambda x, y: LINEN["1" if (x + y) % 2 else "2"] if (x * 5 + y * 3) % 13 else LINEN["3"])
    return {"hand_loom_warp": warp, "hand_loom_cloth": cloth}


# oil_press_parts: 0,0 8x8 a bag of crushed seed; 8,0 4x8 wedge (thin end down); 12,0 4x4 wedge head; 0,8 8x4 clay bowl;
#                  8,8 8x8 oil; 0,12 4x4 bowl floor
PRESS = {**TIMBER, **pal(_1=(176, 152, 104), _2=(146, 122, 78), _3=(114, 92, 56), _4=(82, 64, 40)),
         "A": FIRED_CLAY["a"], "B": FIRED_CLAY["b"], "C": FIRED_CLAY["c"], "D": FIRED_CLAY["d"]}
PRESS_PARTS = art(
    "12123123wwvuwwvv", "21232324wwvuwvuu", "12123233wvvuvuvu", "23212324wwvuvvuu", "12323133wvvu....", "21213244wwuu....", "32323234wvvu....", "33443444vvuu....",
    "AAABAABBhhOohOoO", "BABBBBCCOhooOOoo", "BBBCBCCDoOoOooOo", "CCDCCDDDOoohOoOO", "DDDD....oOOoohOo", "DCDD....OoOoOoOO", "DDCD....hoooOOoo", "DDDD....OOoOoooO")


def paint_press() -> dict[str, Image.Image]:
    log = {**TIMBER, "f": TIMBER["e"]}
    side = step(planks(log, 8, "oil_press", shift=4), log, WOOD_KEYS, lambda x, y: (y == 15) - (y == 4))

    def rings(x: int, y: int) -> RGBA:
        r = max(abs(x - 7.5), abs(y - 8)) * 0.6 + math.hypot(x - 7.5, y - 8) * 0.4
        crack = abs(x - y) < 1 and 8 < x < 13 or x == 7 and y < 5
        return log["e" if r > 7 or crack else "b" if r > 6 else "u" if int(r * 1.3) % 2 else "c"]
    return {"oil_press_log": side, "oil_press_end": per_pixel(rings), "oil_press_parts": paint(PRESS, PRESS_PARTS)}


# oil_lamp: 0,0 8x4 saucer wall; 8,0 8x8 saucer from above; 0,8 6x6 oil; 6,8 2x2 dead wick; 6,10 2x2 glowing wick
LAMP_SHEET = art(
    "aaaaaabbaaaaaabb", "bbabbbccadddddbc", "bbbcbbcdadxxxdbc", "ccccccddadxxxdbd", "........adxxddbd", "........bdddddcd", "........bbbbbccd", "........bccccddd",
    "OOOOOOwW........", "OogoooWw........", "OoooOoyY........", "OooooorR........".replace("R", "y"), "OOoooo..........", "OOOOoo..........")
FLAME = art("................", "................", "................", "................", "................", ".......r........", ".......o........", "......roo.......",
            "......oyo.......", "......oyyr......", ".....royYo......", ".....oyYYo......", ".....oyYYo......", ".....ryYyr......", "......owo.......", ".......w........")
# tallow_candle: 0,0 4x8 wax side with drips; 4,0 4x4 wax from above; 8,0 8x2 dish edge; 8,2 8x8 dish; 4,4 1x2 wick
CANDLE_SHEET = art(
    "12341121aaabbbcc", "11242w42ccccdddd", "21332332abbbbbbc", "22341233bccccccd", "1124w...bccccccd", "2134w...bccccccd", "2234....bccccccd", "2344....bccccccd",
    "........bccccccd", "........cddddddd")


def build_life() -> dict[str, Image.Image]:
    lamp = {**LAMP}
    return {
        **paint_quern(), **paint_bark_box(), **paint_basket(), **paint_boiling_pit(), **paint_thatch(), **paint_grass_bed(),
        "meat_rack_raw": meat(((232, 104, 92), (200, 62, 58), (152, 38, 42)), (250, 206, 190)),
        "meat_rack_half": meat(((196, 90, 72), (158, 56, 46), (112, 36, 34)), (222, 168, 138)),
        "meat_rack_dried": meat(((170, 78, 56), (128, 50, 38), (88, 32, 27)), (150, 66, 48)),
        "meat_rack_smoked": meat(((206, 138, 56), (96, 56, 36), (56, 34, 27)), (232, 170, 74)),
        **paint_pot(), **paint_oven(), **paint_trough(), **paint_tanning_pit(), **paint_loom(), **paint_press(),
        "oil_lamp": paint(lamp, LAMP_SHEET), "lamp_flame": paint({**OVEN_GLOW, "w": LAMP["w"]}, FLAME),
        "tallow_candle": paint({**CANDLE, **{k: FIRED_CLAY[k] for k in "abcd"}}, CANDLE_SHEET),
    }


# ---------------------------------------------------------------------------
# Settlers: banners, market stall
# ---------------------------------------------------------------------------

def paint_banner(kind: str) -> Image.Image:
    """Cloth on columns 2-13, rows 1-13, cut to a swallowtail; the mark is a charcoal-lined 9 x 9 in the middle."""
    cloth, rng = FLAGS[kind], random.Random(f"{kind}_banner")
    tail = (13, 13, 12, 12, 11, 10, 10, 11, 12, 12, 13, 13)
    folds = {2: -1, 3: 0, 6: 1, 7: 0, 11: 1, 12: 0, 13: 1}

    def tone(x: int, y: int) -> RGBA:
        if not 2 <= x <= 13 or not 1 <= y <= tail[x - 2]:
            return CLEAR
        if y == tail[x - 2]:
            return cloth["4"]
        key = 2 + folds.get(x, 0) * (y % 3 != 0) + (y == 1) - ((x + y) % 2 and rng.random() < 0.25)
        return cloth[str(max(1, min(4, int(key))))]
    img = per_pixel(tone)
    stamp(img, MARK, MARKS_7[kind], 4, 3)
    return img


# market_stall_goods: 0,0 8x8 apples; 8,0 8x8 sack; 0,8 8x8 crate; 8,8 8x8 rolled cloth end and side
GOODS = {**PALE_OAK, **pal(r=(206, 60, 44), R=(168, 38, 34), o=(238, 120, 88), l=(110, 150, 60), _1=(214, 190, 140), _2=(190, 162, 110), _3=(156, 128, 82), _4=(116, 92, 58),
                           u=(108, 142, 176), U=(78, 108, 144), w=(196, 214, 226), x=(52, 74, 104))}
GOODS_SHEET = art(
    "orRorRor11212123", "rRRrrRrR12222233", "RlrRoRRl12122323", "orRrrRor21222334", "rRRRlrRR12232233", "RorRorRr21223234", "lrRRrRRo22323334", "RRlRRRRR33343444",
    "aaaaaaaauuwuuuuU", "bbcbbbcbuwwwuuUU", "ddddddddwwxwwuUu", "aabaaaaauwwwuuuU", "bcbbbcbbuuwuuUuU", "eeeeeeeeUuuuUuUU", "aaabaaaaUUuUuUUx", "bbbcbbcbxUUxUxxx")
STALL_FRONT = art(
    "", "", "", "", "", "", "", "",
    "...kkkkkkkkkk...", "...kwKKwKwwKk...", "...kKKKKKKKKk...", "...kwwKKwKKKk...", "...kKKwKKwwKk...", "...kkkkkkkkkk...", "", "")


def paint_stall() -> dict[str, Image.Image]:
    front = planks(OLD_OAK, 8, "market_stall_counter", shift=3)
    front = over(front, {"k": OAK["e"], "K": (54, 56, 58, 255), "w": (212, 212, 204, 255)}, STALL_FRONT)
    awning = per_pixel(lambda x, y: (200, 72, 58, 255) if x % 8 < 4 and y < 2 else (176, 52, 44, 255) if x % 8 < 4 else CLOTH["1" if y < 2 else "2"])
    px = awning.load()
    for x in range(16):
        for y in range(16):
            if y > 3 or y == 3 and x % 4 in (0, 3):
                px[x, y] = CLEAR
            elif y == 3 or y == 2 and x % 4 in (0, 3):
                px[x, y] = (120, 30, 30, 255) if x % 8 < 4 else CLOTH["4"]
    return {"market_stall_front": front, "market_stall_valance": awning, "market_stall_goods": paint(GOODS, GOODS_SHEET)}


def build_settlers() -> dict[str, Image.Image]:
    return {**{f"{kind}_flag": paint_banner(kind) for kind in FLAGS}, **paint_stall()}


# ---------------------------------------------------------------------------
# Environment: ponds, waste
# ---------------------------------------------------------------------------

def paint_environment() -> dict[str, Image.Image]:
    inner = soot_over(pond_side(), lambda x, y: 0.34 + 0.05 * (y > 2))
    rng = random.Random("lime_heap")
    lime = pal(_1=(252, 251, 246), _2=(234, 232, 224), _3=(208, 205, 195), _4=(178, 174, 164))
    heap = per_pixel(lambda x, y: lime[rng.choice("1112223" if (x + y) % 5 else "3344")])
    slurry = pal(a=(150, 166, 168), b=(120, 138, 142), c=(98, 114, 120), d=(80, 94, 100))
    rng = random.Random("tailings_water")
    water = per_pixel(lambda x, y: slurry["a" if (x + 3 * y) % 13 == 0 else rng.choice("bbbccd")])
    # sulfide cake crusted over: a pale skin with yellow bloom, cracked where it dried
    rng = random.Random("sulfide_top")
    skin = per_pixel(lambda x, y: CAKE[rng.choice("111222")])
    cracks = art("....3......4....", "...34.....34....", "33334....3343...", "....4333334.4333", ".....4...4...4..", "....34...4....4.", "...34.....4....4", "3334......34....",
                 "...43......43333", "...4.4....4.....", "..34..433334....", "334....4...43...", "...4...34....433", "...43...4....4..", "....4...34..34..", "....34...4334...")
    skin = over(skin, CAKE, cracks)
    skin = dots(skin, CAKE, {"y": ((2, 1), (7, 5), (13, 2), (11, 9), (1, 9), (6, 13), (14, 13)), "Y": ((3, 1), (7, 6), (12, 9), (6, 14))})
    # paving: trodden slag over a bed of gravel and earth
    rng = random.Random("slag_bed")
    bed = pal(a=(146, 136, 122), b=(120, 110, 98), c=(98, 86, 74), d=(74, 62, 52), s=(104, 106, 114), t=(60, 60, 67), u=(42, 42, 48))
    lip = [rng.choice((4, 5, 5, 6)) for _ in range(16)]
    side = per_pixel(lambda x, y: bed[rng.choice("sttttu")] if y < lip[x] else bed["d"] if y == lip[x] else bed[rng.choice("abbbccd")])
    return {"pond_inner": inner, "neutralization_pond_lime": heap, "tailings_pond_water": water, "sulfide_waste_top": skin, "slag_paving_side": side}


# ---------------------------------------------------------------------------
# Knowledge: assay bench. Parts: 0,0 8x4 brass; 0,4 4x4 pan; 4,4 4x4 cupel; 8,0 4x8 red bottle; 12,0 4x8 blue bottle;
# 8,8 4x8 yellow bottle; 0,8 8x8 paper; 12,8 4x4 cork; 12,12 4x4 fireclay tile
# ---------------------------------------------------------------------------

BENCH = {**OAK, **{"B": BRASS["B"], "G": BRASS["G"], "g": BRASS["g"], "q": BRASS["q"]}, "K": (40, 28, 20, 255), "h": (238, 224, 186, 255), "H": (208, 188, 146, 255),
         **pal(_1=(250, 246, 234), _2=(226, 218, 200), _3=(188, 176, 156), _4=(140, 126, 110), x=(74, 66, 60),
               r=(222, 96, 80), R=(168, 54, 48), s=(248, 190, 176), u=(120, 164, 230), U=(70, 104, 176), v=(200, 222, 248),
               y=(240, 208, 96), Y=(190, 146, 48), z=(252, 240, 184), p=(180, 132, 84), P=(136, 92, 56))}
BENCH_PARTS = art(
    "BBGBBGBGsrrRvuuU", "GgGggGggsrrRvuuU", "gqggqggqsrrRvuuU", "qqqqqqqqrrRRuuUU", "BGGg1223rsrRuvuU", "GqqG2x43rrRRuuUU", "GqqG24x3rRRRuUUU", "gGGq3334RRRRUUUU",
    "11112111zyyYpppP", "1xx1x212zyyYppPP", "11111112zyyYpPPP", "1x1xx112yyYYPPPP", "11111122yzyY2232", "1xxx1x12yyYY2323", "11111222yYYY3233", "22222222YYYY3334")
DRAWERS = art(
    "", "",
    ".KKKKK..........", ".KabbK..........", ".KbGcK..........", ".KcddK..........", ".KKKKK..........", ".KabbK..........", ".KbGcK..........", ".KcddK..........",
    ".KKKKK..........", ".KabbK..........", ".KbGcK..........", ".KcddK..........", ".KKKKK..........", "")


def paint_bench() -> dict[str, Image.Image]:
    top = planks(OAK, 8, "assay_bench")
    stain = {"s": OAK["d"], "S": OAK["e"], "w": mix(OAK["a"], (250, 246, 234, 255), 0.4)}
    top = over(top, stain, art("", "", "..........ss....", ".........s..s...", ".........s..s...", "..........ss....", "", "....w...........", "...www..........", "....w.......S...", "...........SSS..", "............S...", "", "", "", ""))
    side = step(planks(OAK, 8, "assay_side", vertical=True), OAK, WOOD_KEYS, lambda x, y: (y == 15) + (y == 6))
    front = over(side.transpose(Image.Transpose.FLIP_LEFT_RIGHT), BENCH, DRAWERS).transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    return {"assay_bench_top": top, "assay_bench_side": side, "assay_bench_front": front, "assay_bench_parts": paint(BENCH, BENCH_PARTS)}


# ---------------------------------------------------------------------------
# Geology: float stones as items, turf and bog-iron faces
# ---------------------------------------------------------------------------

FLOAT_ITEMS = {
    # quartz cobble with stubby brown-black tin crystals
    "cassiterite_float": (pal(a=(250, 249, 247), b=(228, 226, 222), c=(204, 201, 198), d=(168, 165, 164), e=(126, 122, 122),
                              t=(142, 98, 60), T=(82, 52, 34), u=(44, 28, 22)), art(
        "", "", "......aab.......", "....aabbbbc.....", "...aabtTbbccd...", "..aabtTTubbccd..", "..abbTTuubbccd..", ".aabbbuubbtTcdd.", ".abbbbbbbtTTudd.",
        ".bbtTbbbbTuuude.", ".bbTuubbbbuucde.", ".ccuubbbccccdde.", "..cccccccdddee..", "...ddddddeeee...", "", "")),
    # galena: stepped cubes, bright cleavage faces
    "galena_float": (pal(w=(236, 241, 250), a=(190, 198, 214), b=(146, 154, 174), c=(106, 113, 134), d=(72, 77, 96), e=(46, 49, 64)), art(
        "", "", ".....wwwww......", ".....waaab......", "..wwwwaaabbb....", "..waabaaabccc...", "..waabbbbbcddd..", "..waabcccccwwwd.", ".wwbbbccddwaace",
        ".wabccddddwabce", ".wabcdwwwdwbbce", ".abbcdwaacbccde", "..bccdwabbcddee.", "...ddddbccdeee..", "......dddeee....", "")),
    # hematite: kidney lumps, dark red with a scratched blood-red streak
    "hematite_float": (pal(a=(200, 122, 110), b=(158, 72, 64), c=(120, 44, 42), d=(84, 29, 31), e=(54, 20, 24), r=(226, 58, 46), R=(182, 36, 34)), art(
        "", "", "", "....aabb........", "...aabbbc.aab...", "..aabbbccaabbc..", "..abbccccabbbcd.", ".abbbccdcbbccdd.", ".abbrccddbccdde.", ".bbrRccdddcddee",
        ".bbRccdaabbddee", ".bccccaabbccdee.", "..ccddabbccddee.", "...dddbbcddeee..", ".....eeeeeee....", "")),
    # magnetite: black, sharp-edged, with metallic glints and a rust stain
    "magnetite_float": (pal(w=(176, 186, 204, ), a=(124, 132, 148), b=(82, 88, 102), c=(56, 60, 72), d=(36, 38, 48), e=(20, 21, 28), r=(140, 84, 46), R=(96, 56, 34)), art(
        "", "", "........aa......", "......aabbc.....", "....waabbbcc....", "...wabbbbccdd...", "...abbbbcccddd..", "..aabbrccccdddd.", "..abbrRcawcddd.",
        ".aabbbRcabccdde", ".abbbcccbccddde", ".bbccccccccddee.", "..bccccddddddee.", "...cddddddeeee..", ".....eeeeee.....", "")),
}


def paint_float_item(palette: Palette, lines: tuple[str, ...]) -> Image.Image:
    return outline(paint(palette, lines))


def build_geology_items() -> dict[str, Image.Image]:
    return {name: paint_float_item(palette, lines) for name, (palette, lines) in FLOAT_ITEMS.items()}


def build_geology() -> dict[str, Image.Image]:
    """Turf: living sphagnum over the peat. Bog iron: the crust is a hand thick, wet peaty mud below it."""
    moss = pal(a=(150, 150, 76), b=(120, 124, 58), c=(92, 96, 46), d=(66, 66, 36), r=(142, 74, 52), R=(104, 52, 40), k=(46, 32, 22), f=(148, 116, 68))
    turf = mottle(moss, "c", "sphagnum", (("b", 22, 2, 1), ("d", 16, 2, 1), ("a", 12, 1, 1), ("k", 9, 2, 1), ("r", 7, 1, 1), ("R", 6, 2, 1), ("f", 6, 1, 2), ("k", 4, 3, 2)))
    rng = random.Random("bog_iron_side")
    rust = pal(a=(198, 140, 66), b=(166, 108, 48), c=(131, 80, 38), d=(94, 58, 32), m=(77, 62, 48), n=(62, 49, 38), o=(48, 37, 29), s=(110, 72, 42))
    foot = [8, 9, 9, 10, 9, 8, 7, 7, 8, 9, 10, 11, 10, 9, 8, 8]
    knob = [0, 1, 2, 3, 1, 0, 2, 3]

    def crust(x: int, y: int) -> RGBA:
        if y >= foot[x]:
            return rust["o" if y == foot[x] else "s" if rng.random() < 0.07 else rng.choice("mnnno")]
        shade = knob[(x + (y // 4) * 3) % 8] + (y % 4 == 3) * 2 - (y % 4 == 0)
        return rust["abcd"[max(0, min(3, shade))]]
    return {"peat_top": turf, "bog_iron_side": per_pixel(crust)}


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

BLOCKS = {"fluids": build_fluids, "life": build_life, "settlers": build_settlers, "environment": paint_environment,
          "knowledge": paint_bench, "geology": build_geology}
ITEMS = {"geology": build_geology_items}


def main() -> None:
    count = 0
    for folder, table, suffix in ((BLOCK, BLOCKS, ""), (ITEM, ITEMS, "_items")):
        for module, build in table.items():
            group = build()
            for name, img in group.items():
                save(img, folder / f"{name}.png")
            save(atlas(list(group.items())), PREVIEW / f"atlas_upgrade_world_{module}{suffix}.png")
            count += len(group)
    print(f"{count} textures")


if __name__ == "__main__":
    main()

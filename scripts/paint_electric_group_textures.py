#!/usr/bin/env python3
"""Paint the 16x16 textures of the electric and synthesis modules.

Run:  python scripts/paint_electric_group_textures.py
Writes every texture listed in scripts/texture_requests/{electric,synthesis}.md as
RGBA PNGs under src/main/resources/assets/trtr/textures/, plus labelled previews
scripts/_texture_inspect/atlas_electric_group.png (electric blocks),
atlas_electric_group_2.png (synthesis blocks) and atlas_electric_group_items.png.

Every block of these modules has one texture on all faces. Full cubes therefore use
layouts that also make sense seen from above. The small models carry no explicit UVs,
so a box shows the pixels under its own coordinates (side rows count 16 - y); the
comments on their maps say which pixels are which part.
"""

from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_forge_group_textures import DIAL, INGOT, IRON, diagonal, item, outline, pieces
from paint_geology_textures import blend, noise, ranked
from paint_lime_group_textures import (
    BUFF_JOINT, BUFF_JOINT_LO, BUFF_TONES, FIREBRICK, FIRECLAY, IRON as PLATE, LONG_BOND,
    boards, brickwork, disc, dots, mix, rect, rivet, runs, wood_rim,
)
from paint_m2_textures import COPPER, FURNACE, art, atlas, over, pal, stamp
from paint_metals_group_textures import (
    BRASS, CONCRETE, LEAD, SILVER, SOLDER, SOOT, ZINC, lying_drum,
)
from paint_power_group_textures import DARK_OAK, GREY_WARE, SALT_GLAZE, planks, polar, ware
from paint_textures import BLOCK, ITEM, K, PREVIEW, ROOT, paint, save

RGBA = tuple[int, int, int, int]
Palette = dict[str, RGBA]

# ---------------------------------------------------------------------------
# Palettes. Metal plates use the digits of the dressing machines' iron:
# 0 rivet glint, 1 lit edge, 2-3 face, 4-5 shade, 6-7 gap.
# ---------------------------------------------------------------------------

DARK_IRON = pal(_0=(178, 182, 190), _1=(118, 121, 130), _2=(88, 91, 99), _3=(70, 72, 80), _4=(55, 57, 64), _5=(41, 42, 49),
                _6=(27, 28, 33), _7=(14, 14, 17))
BLACK_IRON = pal(_0=(138, 140, 148), _1=(88, 89, 96), _2=(64, 65, 71), _3=(50, 51, 56), _4=(40, 40, 45), _5=(30, 30, 34),
                 _6=(20, 20, 23), _7=(10, 10, 12))
BLUE_STEEL = pal(_0=(208, 220, 234), _1=(140, 158, 180), _2=(104, 122, 146), _3=(82, 98, 121), _4=(65, 79, 100),
                 _5=(48, 59, 77), _6=(32, 40, 53), _7=(17, 21, 29))
GREEN_IRON = pal(_0=(188, 212, 184), _1=(104, 144, 106), _2=(74, 112, 79), _3=(56, 91, 63), _4=(43, 73, 51), _5=(31, 54, 39),
                 _6=(20, 36, 27), _7=(11, 19, 15))

RUSTY_STEEL = pal(_0=(232, 200, 170), _1=(200, 146, 106), _2=(172, 112, 74), _3=(146, 88, 56), _4=(118, 69, 45), _5=(91, 53, 37),
                  _6=(58, 35, 28), _7=(30, 20, 18))

BRIGHT = pal(w=(255, 228, 196), h=(252, 186, 132), l=(228, 146, 90), m=(188, 106, 60), d=(130, 68, 38), x=(84, 42, 26))
GRAPHITE = {"k": K, **pal(w=(170, 173, 180), h=(122, 124, 131), l=(88, 90, 96), m=(66, 67, 73), d=(46, 47, 52), x=(30, 30, 34),
                          X=(16, 16, 19))}
CARBON = {"k": K, **pal(h=(108, 103, 100), l=(78, 74, 73), m=(55, 53, 53), d=(38, 36, 37), x=(24, 22, 23))}
PORCELAIN = pal(w=(255, 255, 255), a=(243, 247, 250), b=(224, 231, 239), c=(196, 206, 220), d=(156, 168, 188), e=(112, 124, 146),
                p=(166, 108, 66), q=(126, 78, 48), r=(84, 50, 32))
SALT = pal(w=(255, 255, 255), a=(240, 242, 244), b=(218, 222, 226), c=(186, 192, 200), d=(146, 152, 162))
SLATE = pal(a=(152, 158, 168), b=(124, 130, 140), c=(110, 116, 127), d=(92, 98, 109), e=(60, 64, 74))
MAHOGANY = pal(a=(176, 98, 62), b=(144, 72, 45), c=(120, 56, 36), d=(90, 40, 27), e=(58, 25, 18), w=(222, 152, 108))
PITCH_BOX = pal(a=(92, 86, 84), b=(62, 58, 57), c=(48, 45, 45), d=(35, 33, 33), e=(22, 20, 21), f=(12, 11, 12))
GRIP = pal(i=(96, 78, 66), j=(48, 40, 37), J=(24, 20, 20))
FLUID = pal(u=(96, 168, 220), U=(56, 124, 186), v=(36, 88, 146), V=(24, 60, 106))
# Heat, hottest first.
HEAT = pal(W=(255, 253, 236), Y=(255, 240, 160), y=(255, 204, 84), O=(255, 156, 44), o=(240, 112, 26), R=(196, 62, 18),
           r=(140, 36, 14), c=(74, 24, 16))
STEEL = {"k": K, **pal(w=(248, 252, 255), h=(214, 228, 244), l=(158, 178, 204), m=(108, 128, 158), d=(62, 78, 106))}


# ---------------------------------------------------------------------------
# Surface helpers
# ---------------------------------------------------------------------------

def plate(palette: Palette, seed: str, edge: bool = True) -> Image.Image:
    """Flat metal plate, the same treatment as iron_plate() for any 0-7 palette."""
    rng = Random(seed)
    img = paint(palette, tuple(runs(rng, "3", "3324", 0.35, 4) for _ in range(16)))
    if edge:
        rect(img, 0, 0, 15, 0, palette["1"])
        rect(img, 0, 0, 0, 15, palette["2"])
        rect(img, 0, 15, 15, 15, palette["5"])
        rect(img, 15, 1, 15, 15, palette["5"])
    return img


def rivets(img: Image.Image, palette: Palette, *points: tuple[int, int]) -> None:
    for x, y in points:
        dots(img, palette["5"], (x + 1, y + 1))
        dots(img, palette["0"], (x, y))


def shell(palette: Palette, seed: str, profile: str) -> Image.Image:
    """Upright cylinder wall: one tone per column, with a few short scale streaks."""
    rng = Random(seed)
    img = Image.new("RGBA", (16, 16))
    for x, ch in enumerate(profile):
        rect(img, x, 0, x, 15, palette[ch])
    for _ in range(9):
        x, y, n = rng.randrange(16), rng.randrange(16), rng.randint(2, 4)
        rect(img, x, y, x, y + n - 1, palette[str(min(6, int(profile[x]) + 1))])
    return img


def hoop(img: Image.Image, palette: Palette, profile: str, y: int, heads: tuple[int, ...] = ()) -> None:
    """Two-pixel band round an upright cylinder, shadow below, optional bolt heads."""
    for x, ch in enumerate(profile):
        t = int(ch)
        dots(img, palette[str(max(1, t - 1))], (x, y))
        dots(img, palette[str(min(6, t + 1))], (x, y + 1))
        dots(img, palette[str(min(7, t + 3))], (x, y + 2))
    for x in heads:
        dots(img, palette["0"], (x, y))
        dots(img, palette["6"], (x, y + 1))


def lit(dx: float, dy: float) -> float:
    """1 facing the top-left light, -1 facing away."""
    return -(dx + dy) / ((math.hypot(dx, dy) or 1) * math.sqrt(2))


ROUND = "3221122333444556"

# ---------------------------------------------------------------------------
# Electric: conductors and switchgear (box models)
# ---------------------------------------------------------------------------

# Wire: rows 7-8 and columns 7-8. Insulator: columns 6-9, rows 12-15 (its top is 6-9 / 6-9).
WIRE = {**PORCELAIN, "h": COPPER["h"], "l": COPPER["l"], "m": COPPER["m"], "D": COPPER["d"]}
OVERHEAD_WIRE = art(
    "ccccccdlmdcccccc",
    "ccccccdhmdcccccc",
    "ccccccdlDdcccccc",
    "ccccccdlmdcccccc",
    "ccccccdhmdcccccc",
    "ccccccdlDdcccccc",
    "ddddddwlmcdddddd",
    "lhllhllhllhllhll",
    "mmDmmDmmDmmDmmDm",
    "ddddddblDddddddd",
    "ccccccdhmdcccccc",
    "ccccccdlmdcccccc",
    "ccccccwwacdccccc",
    "cccccceabdeccccc",
    "ccccccpppqcccccc",
    "ccccccqqqrcccccc",
)

# Bar: rows 5-10 across, columns 5-10 along. Stand: columns 6-9, rows 10-15.
BUSBAR_PALETTE = {**PORCELAIN, **{key.upper(): BRIGHT[key] for key in "whlmdx"}, "0": PLATE["0"], "3": PLATE["3"], "5": PLATE["5"]}
BUSBAR = art(
    "DDDDDHLLLLMDDDDD",
    "DDDDDHL00LMDDDDD",
    "DDDDDHL35LMDDDDD",
    "DDDDDHLLHLMDDDDD",
    "DDDDDHLLLLMDDDDD",
    "HHHHHHHHHHHHHHHH",
    "HWWHHHWWHHHHWHHH",
    "L00LLLLHLLLLL00L",
    "L35LHLLLLLHLL35L",
    "MMMMMLMMLMMMMMMM",
    "DDDDDMMMMDDDDDDD",
    "DDDDDHwabcMDDDDD",
    "DDDDDHeeeeMDDDDD",
    "DDDDDHwabcMDDDDD",
    "DDDDDHwabcMDDDDD",
    "DDDDDHbccdMDDDDD",
)


def paint_slate() -> Image.Image:
    img = ranked(blend((1, noise(301, 3, 8)), (0.5, noise(302, 16, 16))),
                 (SLATE["d"][:3], 18), (SLATE["c"][:3], 40), (SLATE["b"][:3], 42))
    rect(img, 1, 1, 14, 1, SLATE["a"])
    rect(img, 1, 1, 1, 14, SLATE["a"])
    rect(img, 14, 2, 14, 15, SLATE["d"])
    rect(img, 1, 14, 14, 14, SLATE["d"])
    rect(img, 1, 15, 14, 15, SLATE["e"])
    return img


# Blade box: its sides are columns 3-12, rows 1-3; its top is columns 7-8, rows 3-12.
KNIFE_SWITCH = art(
    "................",
    "...HHHiiiiHHH...",
    "...LLLjjjjLLL...",
    "...MMMLLMMMMM...",
    "...e.0GLMg3.e...",
    "...e.GgHMgq.e...",
    ".....eeiJeee....",
    "......iijJ......",
    "......ijjJe.....",
    "......ijjJe.....",
    "......jJJJe.....",
    ".....GgHMgq.....",
    ".....0GLMg3e....",
    ".....qqqqqqe....",
    "......eeeeee....",
    "................",
)
KNIFE_SWITCH_PALETTE = {**SLATE, **GRIP, **{key.upper(): BRIGHT[key] for key in "hlmd"},
                        "G": BRASS["l"], "g": BRASS["m"], "q": BRASS["d"], "0": BRASS["h"], "3": BRASS["d"]}

# Block: rows 1-15, columns 1-14. Raised cap: columns 6-9, rows 2-3 (side) and 6-9 (top).
FUSE_BOX_PALETTE = {**PORCELAIN, "H": BRASS["h"], "L": BRASS["l"], "M": BRASS["m"], "D": BRASS["d"],
                    "s": (150, 156, 166, 255), "S": (98, 104, 116, 255)}
FUSE_BOX = art(
    "bbbbbbbbbbbbbbbb",
    "wwwwwwwwwwwwwwwb",
    "waaaaaaaaaaaaacc",
    "wabbbbbbbbbbbbcc",
    "wadddddddddddbcc",
    "wdeHLeeeeeeHLwcc",
    "wdHLDMwaabHLDMcc",
    "wdLDMMssssLDMMcc",
    "wdLMMDSSSSLMMDcc",
    "wdeMDeccccdMDwcc",
    "wbwwwwwwwwwwwbcc",
    "wabbbbbbbbbbbbcc",
    "wabbabbbbbabbbcc",
    "wabbbbbbbbbbbbcd",
    "wccccccccccccccd",
    "cddddddddddddddd",
)

# Meters: sides show rows 4-15, the top rows 1-14.
METER = {**{key.upper(): DARK_OAK[key] for key in "abcdef"}, **pal(f=(250, 246, 230), s=(222, 214, 192), t=(96, 90, 92), n=(24, 22, 25)),
         "h": BRASS["h"], "l": BRASS["l"], "m": BRASS["m"], "d": BRASS["d"]}
METER_CASE = art(
    "EEEEEEEEEEEEEEEE",
    "EAAAAAAAAAAAAAAE",
    "EABBBCCBBBBBCBDE",
    "EACBBBBBBCCBBBDE",
    "EABBhhhhhhllBBDE",
    "EABhsssttsssmCDE",
    "EAhstssssssfsmDE",
    "EAhsffffffffsmDE",
    "EAhtffffffffsmDE",
    "EAhsffffffffsmDE",
    "EAlsffffffffsmDE",
    "EAlsffffffffsdDE",
    "EAlsffffffffsdDE",
    "EABmfffnnfffmCDE",
    "EDDDmmmmmdddDDDE",
    "EEEEEEEEEEEEEEEE",
)
NEEDLE = ((8, 12), (9, 11), (10, 10), (11, 9), (12, 8))


def paint_meter(letter: tuple[str, ...], ink: RGBA) -> Image.Image:
    img = paint(METER, METER_CASE)
    dots(img, METER["t"], (11, 6), (6, 5), (4, 6))
    dots(img, METER["n"], *NEEDLE)
    stamp(img, {"x": ink}, letter, 4, 8)
    return img


LETTER_A = (".x..", "x.x.", "xxx.", "x.x.", "x.x.")
LETTER_V = ("x.x.", "x.x.", "x.x.", "x.x.", ".x..")

# Column: columns 4-11, rows 4-15. Foot: columns 3-12, rows 14-15.
PILE_LAYERS = "CZWCZWCZ"


def paint_voltaic_pile() -> Image.Image:
    wood = DARK_OAK
    img = planks(wood, 4, "voltaic_pile")
    looks = {
        "C": [BRIGHT[key] for key in "whllmd"],
        "Z": [(214, 218, 222, 255), (178, 184, 190, 255), (152, 158, 166, 255), (152, 158, 166, 255), (122, 128, 138, 255),
              (84, 90, 100, 255)],
        "W": [(250, 247, 234, 255), (238, 234, 218, 255), (226, 221, 204, 255), (226, 221, 204, 255), (198, 194, 180, 255),
              (158, 156, 148, 255)],
    }
    for i, layer in enumerate(PILE_LAYERS):
        y = 4 + i
        for j, color in enumerate(looks[layer]):
            dots(img, color, (5 + j, y))
        dots(img, wood["a"], (4, y))
        dots(img, wood["d"], (11, y))
    # Bottom rail of the frame, then the foot. Row 12 is also the front ledge of the foot.
    rect(img, 4, 12, 11, 12, wood["b"])
    rect(img, 4, 13, 11, 13, wood["e"])
    rect(img, 3, 14, 12, 14, wood["a"])
    rect(img, 3, 15, 12, 15, wood["d"])
    rect(img, 3, 3, 12, 3, wood["b"])
    rect(img, 3, 3, 3, 13, wood["b"])
    rect(img, 12, 3, 12, 13, wood["c"])
    return img


# Jar: columns 3-12, rows 3-15. Rod: columns 7-8, rows 2-3.
DANIELL = {**SALT_GLAZE, **FLUID, **{key: ZINC[key] for key in "h"}, "n": ZINC["n"], "m": ZINC["d"], "p": (196, 128, 88, 255),
           "q": (156, 94, 62, 255), "K": (20, 34, 52, 255), "z": (112, 68, 42, 255), "Z": (82, 48, 30, 255)}
DANIELL_CELL = art(
    "cccccccccccccccc",
    "cccccccccccccccc",
    "dddddddhnddddddd",
    "dddaawwhnaaabddd",
    "dddabbuuuubbcddd",
    "dddbuupppqUbcddd",
    "dddwupKKKKqUcddd",
    "dddaupKhnKqvcddd",
    "dddbupKnmKqvcddd",
    "dddbUpKKKKqvdddd",
    "dddbbUqqqqvcdddd",
    "dddbbbUvvvccdddd",
    "dddabbbbccccdddd",
    "dddzzzzzzzzZZddd",
    "dddabbbbbcccdddd",
    "dddcddddddddeddd",
)

# ---------------------------------------------------------------------------
# Electric: battery and machines (cubes)
# ---------------------------------------------------------------------------


def paint_lead_acid_battery() -> Image.Image:
    p = PITCH_BOX
    img = boards({**p, "a": p["b"], "b": p["c"], "c": p["d"], "e": p["f"]}, "battery", seams=(3, 7, 11, 15))
    rect(img, 0, 0, 15, 0, p["a"])
    rect(img, 0, 0, 0, 15, p["a"])
    rect(img, 1, 1, 15, 1, p["b"])
    rect(img, 15, 0, 15, 15, p["e"])
    # Open top: plates hang side by side from two straps.
    rect(img, 2, 3, 13, 11, p["f"])
    for x in range(2, 14, 2):
        dark = x % 4 == 0
        for y in range(5, 11):
            dots(img, LEAD["m" if dark else "h" if y == 5 else "l"], (x, y))
    rect(img, 2, 4, 6, 4, LEAD["h"])
    rect(img, 9, 4, 13, 4, LEAD["h"])
    rect(img, 2, 5, 6, 5, LEAD["m"])
    rect(img, 9, 5, 13, 5, LEAD["m"])
    for x in (3, 10):
        stamp(img, LEAD, ("hhl", "hlm", "llm", "hlm"), x, 1)
    rect(img, 2, 12, 13, 12, p["a"])
    dots(img, p["a"], (3, 14), (4, 14), (9, 13), (10, 13))
    dots(img, DARK_IRON["1"], (1, 13), (14, 13))
    return img


def paint_dynamo() -> Image.Image:
    g = GREEN_IRON
    img = plate(g, "dynamo")
    rivets(img, g, (1, 1), (13, 1), (1, 13), (13, 13))
    rect(img, 1, 4, 14, 11, g["7"])
    # Pole shoes above and below the armature.
    rect(img, 2, 3, 10, 3, g["1"])
    rect(img, 2, 4, 10, 4, g["5"])
    rect(img, 2, 12, 10, 12, g["2"])
    # Shaft in its bearings.
    rect(img, 0, 7, 15, 7, PLATE["1"])
    rect(img, 0, 8, 15, 8, PLATE["4"])
    # Armature: copper turns lying along the drum.
    for y, tones in zip(range(5, 12), ("hw", "lh", "lh", "ml", "ml", "dm", "xd")):
        for x in range(3, 10):
            dots(img, BRIGHT[tones[x % 2]], (x, y))
    for x in (2, 10):
        for y, t in zip(range(5, 12), "0123455"):
            dots(img, PLATE[t], (x, y))
    # Commutator: brass bars with dark slots, a carbon brush above and below.
    for y, keys in zip(range(5, 12), ("hh", "lh", "dd", "ll", "dd", "mm", "dd")):
        for i, key in enumerate(keys):
            dots(img, BRASS[key], (11 + i, y))
    rect(img, 11, 3, 12, 4, GRAPHITE["l"])
    dots(img, GRAPHITE["d"], (12, 3), (12, 4))
    rect(img, 11, 12, 12, 12, GRAPHITE["d"])
    return img


def paint_electric_motor() -> Image.Image:
    b = BLACK_IRON
    img = plate(b, "motor")
    rivets(img, b, (1, 1), (13, 1), (1, 13), (13, 13))

    def bell(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d > 7.0:
            return b["6"]
        if d > 6.0:
            return b["0" if s > 0.75 else "1" if s > 0.2 else "3" if s > -0.5 else "5"]
        if d > 3.5:
            # Eight windows onto the windings.
            turn = (math.degrees(math.atan2(dy, dx)) + 382.5) % 45
            if 10 < turn < 35:
                return BRIGHT["h" if s > 0.6 else "l" if s > -0.1 else "m" if s > -0.7 else "d"]
            return b["2" if s > 0 else "4"]
        if d > 2.4:
            return b["6"]
        return PLATE["0" if s > 0.5 else "1" if s > -0.3 else "3"]

    disc(img, 8, 8, 7.6, bell)
    dots(img, PLATE["0"], (7, 7))
    dots(img, PLATE["2"], (8, 7), (7, 8))
    dots(img, PLATE["6"], (8, 8))
    return img


def paint_water_turbine() -> Image.Image:
    b = BLUE_STEEL
    img = plate(b, "turbine", edge=False)
    px = img.load()
    # Volute: the seam winds outwards one pitch per turn round the shaft.
    pitch = 3.6
    for y in range(16):
        for x in range(16):
            dx, dy, r, angle = polar(x, y)
            if r < 1.6:
                continue
            arm = (r - 0.6 - pitch * ((angle + math.pi * 0.5) % (2 * math.pi)) / (2 * math.pi)) % pitch
            s = lit(dx, dy)
            if arm < 0.95:
                px[x, y] = b["6"]
            elif arm > pitch - 1.0:
                px[x, y] = b["1" if s > 0.3 else "2" if s > -0.4 else "4"]
            elif arm < 1.9 and r < 8:
                px[x, y] = b["3" if s > 0.2 else "4" if s > -0.4 else "5"]
    disc(img, 8, 8, 2.1, lambda dx, dy, d: PLATE["0" if lit(dx, dy) > 0.5 else "2" if lit(dx, dy) > -0.5 else "4"])
    # Damp climbing the casing from the bottom.
    reach = (4, 3, 3, 4, 5, 4, 3, 2, 2, 3, 4, 3, 3, 4, 5, 4)
    for x, n in enumerate(reach):
        for i in range(n):
            px[x, 15 - i] = mix(px[x, 15 - i], (18, 44, 74, 255), 0.55 - 0.08 * i)
    dots(img, FLUID["u"], (4, 11), (14, 11), (10, 12), (1, 13), (7, 14))
    dots(img, FLUID["U"], (4, 12), (14, 12), (10, 13), (1, 14))
    rivets(img, b, (1, 1), (13, 1), (0, 7))
    return img


# ---------------------------------------------------------------------------
# Electric: cells. Seen from above: a wooden tub, plates on edge, two bus bars.
# ---------------------------------------------------------------------------

def paint_plate_cell(anode: Palette, cathode: Palette, bar: Palette, liquor: tuple[RGBA, RGBA]) -> Image.Image:
    """Wooden tub with plates in pairs of columns: anode, liquor, cathode, liquor; palettes use h l m d."""
    img = Image.new("RGBA", (16, 16), liquor[1])
    wood_rim(img)
    for x in range(2, 14):
        slot = (x - 2) % 6
        for y in range(2, 14):
            if slot in (2, 5):
                color = liquor[0 if (x + y * 2) % 5 == 0 else 1]
            else:
                look = anode if slot < 2 else cathode
                color = look["l" if slot in (0, 3) else "m"]
                if y == 5:
                    color = look["h" if slot in (0, 3) else "l"]
                elif y in (9, 13):
                    color = look["m" if slot in (0, 3) else "d"]
            img.putpixel((x, y), color)
    for y in (3, 11):
        rect(img, 0, y, 15, y, bar["h"])
        rect(img, 0, y + 1, 15, y + 1, bar["m"])
        rect(img, 3, y, 5, y, bar["w"])
    return img


BLISTER = pal(h=(134, 98, 78), l=(98, 66, 52), m=(74, 48, 40), d=(50, 32, 28))
CATHODE_COPPER = pal(h=(255, 204, 176), l=(246, 160, 128), m=(212, 116, 88), d=(172, 84, 62))


def paint_copper_refining() -> Image.Image:
    img = paint_plate_cell(BLISTER, CATHODE_COPPER, BRIGHT, (FLUID["U"], FLUID["v"]))
    # Blisters on the anodes.
    dots(img, BLISTER["h"], (3, 7), (2, 9), (8, 8), (9, 6), (3, 13), (8, 13))
    dots(img, BLISTER["d"], (2, 7), (3, 6), (9, 8), (8, 6), (9, 9))
    return img


def paint_zinc_electrowinning() -> Image.Image:
    lead = {**LEAD, "h": LEAD["l"], "l": LEAD["m"], "m": (72, 80, 100, 255), "d": LEAD["d"]}
    sheet = pal(h=(255, 255, 255), l=(234, 243, 249), m=(196, 212, 224), d=(156, 176, 194))
    img = paint_plate_cell(lead, sheet, BRIGHT, ((74, 92, 100, 255), (46, 58, 66, 255)))
    crust = {"w": SALT["w"], "b": SALT["b"], "c": SALT["c"]}
    for x, y, lines in ((1, 2, ("w..", "wwb", ".b.")), (7, 3, ("wwb", "bw.")), (12, 3, ("wwb", ".bw")), (3, 11, ("wb", ".w")),
                        (6, 10, (".w.", "wwb", ".c.")), (11, 11, ("ww", "bc")), (0, 11, ("w", "b"))):
        stamp(img, crust, lines, x, y)
    return img


# Gas bell with its pipe; q, Q, r are the coloured band.
BELL = (
    ".12..",
    ".13..",
    ".124.",
    "11234",
    "12234",
    "12235",
    "qQQQr",
    "qQQQr",
    "12235",
    "12345",
    "12345",
)


def paint_water_electrolyser() -> Image.Image:
    b = BLACK_IRON
    img = plate(b, "electrolyser")
    rect(img, 1, 2, 14, 12, b["6"])
    rect(img, 1, 13, 14, 13, b["1"])
    rivets(img, b, (1, 14), (5, 14), (9, 14), (13, 14))
    rect(img, 1, 12, 14, 12, FLUID["V"])
    dots(img, FLUID["U"], (1, 12), (8, 12), (14, 12))
    red = pal(q=(250, 96, 74), Q=(212, 44, 34), r=(142, 22, 22))
    blue = pal(q=(112, 164, 250), Q=(52, 104, 220), r=(26, 58, 148))
    for x, band in ((2, red), (9, blue)):
        stamp(img, {**DARK_IRON, "1": PLATE["2"], "2": PLATE["3"], "3": PLATE["4"], "4": PLATE["5"], "5": DARK_IRON["5"], **band},
              BELL, x, 1)
    return img


def concrete(seed: int) -> Image.Image:
    return ranked(blend((1, noise(seed, 6, 6)), (1.1, noise(seed + 1, 16, 16))),
                  (CONCRETE["4"][:3], 20), (CONCRETE["3"][:3], 58), (CONCRETE["2"][:3], 22))


def rod(img: Image.Image, x: int, y0: int, y1: int, end: bool = True) -> None:
    """Upright graphite rod, 3px wide with the dark side to the right."""
    for y in range(y0, y1 + 1):
        for i, key in enumerate("hmd"):
            dots(img, GRAPHITE[key], (x + i, y))
    if end:
        for i, key in enumerate("whl"):
            dots(img, GRAPHITE[key], (x + i, y0))


def paint_diaphragm_cell() -> Image.Image:
    img = concrete(311)
    rect(img, 0, 0, 15, 0, CONCRETE["1"])
    rect(img, 0, 15, 15, 15, CONCRETE["5"])
    for x in (2, 7, 12):
        rect(img, x - 1, 1, x + 2, 5, CONCRETE["5"])
        rod(img, x, 0, 5)
        rect(img, x - 1, 6, x + 2, 6, CONCRETE["5"])
    # Asbestos diaphragm pinched between lid and body.
    fibre = pal(w=(255, 255, 252), a=(240, 238, 230), b=(218, 215, 204), c=(186, 182, 170), z=(82, 80, 78))
    stamp(img, fibre, (
        "zzzzzzzzzzzzzzzz",
        "wwawwwwawwawwwaw",
        "awbawwabawbawabw",
        "abbaawabaabaabba",
        "bbcbabbcbabbcabc",
        "czcbczccbczccbcz",
        "zzzczzzzczzzzczz",
    ), 0, 7)
    return img


def paint_mercury_cell() -> Image.Image:
    img = plate(PLATE, "mercury_cell")
    rivets(img, PLATE, (0, 1), (14, 1), (0, 13), (14, 13), (7, 14), (4, 14), (10, 14))
    rect(img, 2, 2, 13, 12, PLATE["7"])
    for x, w in ((2, 3), (6, 4), (11, 3)):
        for dy, (left, face, right) in enumerate(("whl", "hlm", "hlm", "lmd", "mdx")):
            rect(img, x, 2 + dy, x + w - 1, 2 + dy, GRAPHITE[face])
            dots(img, GRAPHITE[left], (x, 2 + dy))
            dots(img, GRAPHITE[right], (x + w - 1, 2 + dy))
    dots(img, BRIGHT["h"], (3, 1), (7, 1), (11, 1))
    dots(img, BRIGHT["m"], (4, 1), (8, 1), (12, 1))
    # The pool mirrors the blocks above it.
    pool = {**SILVER, "x": (70, 76, 104, 255)}
    stamp(img, pool, (
        "wwwwwwwwwwww",
        "mddwmdddwmdd",
        "hmmwhmmmwhmm",
        "wwwwwhhhhwww",
        "hhllllwwwwhl",
    ), 2, 8)
    return img


def heat_disc(img: Image.Image, cx: float, cy: float, rings: tuple[tuple[float, RGBA], ...]) -> None:
    """Concentric rings, outermost first."""
    def shade(dx: float, dy: float, d: float) -> RGBA:
        color = rings[0][1]
        for r, ring in rings:
            if d <= r:
                color = ring
        return color

    disc(img, cx, cy, rings[0][0], shade)


def paint_downs_cell() -> Image.Image:
    img = plate(PLATE, "downs_cell")
    rivets(img, PLATE, (1, 1), (13, 1), (1, 13), (13, 13))
    disc(img, 8, 8, 7.6, lambda dx, dy, d: BUFF_JOINT_LO)

    def collar(dx: float, dy: float, d: float) -> RGBA:
        turn = (math.degrees(math.atan2(dy, dx)) + 371.25) % 360
        if turn % 30 < 6 and d > 5.6:
            return BUFF_JOINT
        s = lit(dx, dy)
        return FIREBRICK["1" if s > 0.6 else "2" if s > -0.1 else "3" if s > -0.7 else "4"]

    disc(img, 8, 8, 7.0, collar)
    crust = {0: "w", 1: "a", 2: "b", 3: "a", 4: "c"}
    disc(img, 8, 8, 5.4, lambda dx, dy, d: SALT[crust[int(dx * 7 + dy * 3 + 64) % 5]])
    heat_disc(img, 8, 8, ((3.8, HEAT["R"]), (3.0, HEAT["r"])))
    dots(img, HEAT["o"], (5, 6), (6, 5), (10, 9), (9, 10), (7, 4), (11, 8), (5, 9))
    dots(img, SALT["b"], (4, 8), (11, 5), (5, 10))

    disc(img, 8, 8, 2.3, lambda dx, dy, d: GRAPHITE["h" if lit(dx, dy) > 0.6 else "m" if lit(dx, dy) > -0.4 else "x"])
    dots(img, GRAPHITE["w"], (7, 6), (6, 7))
    return img


def paint_magnesium_cell() -> Image.Image:
    img = plate(PLATE, "magnesium_cell")
    rivets(img, PLATE, (0, 0), (14, 0), (0, 14), (14, 14), (7, 0), (7, 14), (0, 7), (14, 7))
    bricks = brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO)
    img.paste(bricks.crop((2, 2, 14, 14)), (2, 2))
    rect(img, 4, 4, 11, 12, FURNACE["z"])
    stamp(img, {**SALT, **HEAT}, (
        "wwawwawa",
        "awbwwabw",
        "wabaawba",
        "cbcoccbc",
        "oOcoOoco",
        "RoORooRo",
        "rRoRRroR",
        "crRrrRrc",
    ), 4, 5)
    return img


HALL_CRUST = art(
    "................",
    "................",
    "................",
    "...wabbawwaRb...",
    "...awwbabwbRc...",
    "...baabwabrOb...",
    "...rRrabbRobb...",
    "...bcOoRrRcbw...",
    "...wabcRocbab...",
    "...awwbRcbabc...",
    "...babroabwcr...",
    "...cabRcbacRb...",
    "...bbrRbbbcoc...",
    "................",
    "................",
    "................",
)


def paint_hall_heroult() -> Image.Image:
    img = plate(PLATE, "hall_heroult")
    rivets(img, PLATE, (3, 0), (7, 0), (11, 0), (3, 14), (7, 14), (11, 14))
    rect(img, 1, 1, 14, 13, CARBON["d"])
    for x, y in ((1, 2), (1, 7), (2, 11), (13, 3), (14, 8), (13, 12), (5, 1), (10, 1), (4, 13), (9, 13)):
        dots(img, CARBON["l"], (x, y))
    rect(img, 1, 1, 14, 1, CARBON["m"])
    rect(img, 2, 2, 13, 13, CARBON["x"])
    crust = pal(w=(246, 246, 242), a=(222, 222, 218), b=(198, 199, 198), c=(162, 163, 166), d=(122, 122, 128))
    return over(img, {**HEAT, **crust}, HALL_CRUST)


def paint_plating_bath() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    wood_rim(img)
    rect(img, 2, 2, 13, 13, LEAD["l"])
    rect(img, 2, 2, 13, 2, LEAD["d"])
    rect(img, 2, 2, 2, 13, LEAD["m"])
    rect(img, 2, 13, 13, 13, LEAD["h"])
    liquor = pal(a=(150, 206, 160), b=(92, 158, 122), c=(70, 132, 104), d=(48, 100, 82))
    rng = Random("plating_bath")
    stamp(img, liquor, ["d" * 10] + [runs(rng, "c", "bbd", 0.4, 4)[:10] for _ in range(9)], 3, 3)
    dots(img, liquor["a"], (4, 5), (5, 5), (10, 11), (11, 11), (4, 10))
    # Bar resting on the rim, with a hook hanging from it.
    rect(img, 0, 6, 15, 6, BRIGHT["h"])
    rect(img, 0, 7, 15, 7, BRIGHT["m"])
    rect(img, 3, 8, 12, 8, liquor["d"])
    dots(img, BRIGHT["w"], (2, 6), (3, 6), (11, 6))
    stamp(img, {**BRIGHT, "z": (34, 74, 62, 255)}, (
        ".hhlx",
        ".hlmx",
        "..hmz",
        "..hmz",
        "hzhmz",
        "hllmz",
        ".mdz.",
    ), 6, 5)
    return img


# ---------------------------------------------------------------------------
# Electric: furnaces, telegraph, lamps
# ---------------------------------------------------------------------------

def firebricks() -> Image.Image:
    return brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO)


def strap(img: Image.Image, palette: Palette, x: int, heads: tuple[int, ...]) -> None:
    """Upright iron strap, 2px, with its shadow to the right."""
    rect(img, x, 0, x, 15, palette["1"])
    rect(img, x + 1, 0, x + 1, 15, palette["4"])
    px = img.load()
    for y in range(16):
        px[(x + 2) % 16, y] = mix(px[(x + 2) % 16, y], SOOT, 0.35)
    for y in heads:
        dots(img, palette["0"], (x, y))
        dots(img, palette["6"], (x + 1, y))


def paint_resistance_furnace() -> Image.Image:
    img = firebricks()
    for x in (1, 13):
        strap(img, DARK_IRON, x, (1, 6, 11, 14))
    stamp(img, {**DARK_IRON, **HEAT}, (
        "11111115",
        "1rRooRr5",
        "1RoOOoR5",
        "1oOYyOo5",
        "1oOyyOo5",
        "1RoOOoR5",
        "1rRooRr5",
        "25555555",
    ), 4, 2)
    # Two copper studs on a slate terminal plate.
    rect(img, 4, 11, 11, 15, SLATE["e"])
    rect(img, 4, 11, 11, 11, SLATE["c"])
    for x in (4, 9):
        stamp(img, BRIGHT, ("whl", "hlm", "lmd"), x, 12)
    return img


def paint_arc_furnace() -> Image.Image:
    img = plate(PLATE, "arc_furnace")
    bricks = brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO, LONG_BOND)
    img.paste(bricks.crop((0, 0, 14, 5)), (1, 0))
    # Glow under the roof.
    stamp(img, {**HEAT, "z": FURNACE["z"]}, (
        "zrRRrRRRrRRrRz",
        "roOyOoOyOoOyOr",
        "RyYWYyYWYyWYyR",
        "roOYOooYOooYoR",
        "zrRoRrRoRrRoRz",
    ), 1, 5)
    for x in (2, 7, 11):
        rod(img, x, 0, 6, end=False)
        dots(img, HEAT["O"], (x, 7))
        dots(img, HEAT["W"], (x + 1, 7), (x + 1, 8))
        dots(img, HEAT["Y"], (x + 2, 7), (x, 8))
        dots(img, HEAT["O"], (x - 1, 4), (x + 3, 4))
        dots(img, HEAT["Y"], (x - 1, 5), (x + 3, 5))
    rect(img, 0, 10, 15, 10, PLATE["1"])
    rect(img, 0, 11, 15, 11, PLATE["3"])
    rect(img, 0, 12, 15, 12, PLATE["5"])
    for x in range(1, 15, 3):
        rivets(img, PLATE, (x, 10), (x, 13))
    return img


# Base: rows 1-15, columns 1-14. Key lever: columns 6-9, row 3 (ends), columns 4-11, row 3 (sides), rows 4-11 (top).
TELEGRAPH_PALETTE = {
    **{key.upper(): BRASS[key] for key in "hlmd"}, **pal(g=(120, 200, 130), G=(58, 146, 84), q=(34, 100, 62), Q=(20, 64, 44)),
    **GRIP, "z": MAHOGANY["e"], "s": PLATE["1"], "S": PLATE["4"],
}
TELEGRAPH = art(
    "................",
    "................",
    "................",
    "....HHHLLLMM....",
    "..sSz.iijJ.sSz..",
    ".sssSziijJsssSz.",
    ".gGGqzjjJJgGGqz.",
    ".GqqQz.HLzGqqQz.",
    ".gGGqz.HLzgGGqz.",
    ".GqqQzHHLMGqqQz.",
    ".gGGqzLLMDgGGqz.",
    ".GqqQz.HLzGqqQz.",
    ".sssSz.LMzsssSz.",
    "..zzzz..zz.zzzz.",
    "................",
    "................",
)


def paint_telegraph() -> Image.Image:
    img = boards(MAHOGANY, "telegraph", seams=())
    rect(img, 1, 1, 14, 1, MAHOGANY["w"])
    rect(img, 1, 1, 1, 14, MAHOGANY["a"])
    rect(img, 14, 2, 14, 14, MAHOGANY["d"])
    rect(img, 1, 14, 14, 14, MAHOGANY["d"])
    rect(img, 1, 15, 14, 15, MAHOGANY["e"])
    return over(img, TELEGRAPH_PALETTE, TELEGRAPH)


# Bulb: columns 4-11, rows 3-11. Holder: columns 6-9, rows 12-15 (its underside 6-9 / 6-9).
LAMP = {**PORCELAIN, **pal(G=(248, 253, 252), g=(216, 234, 236), j=(188, 212, 218), J=(142, 170, 182), x=(98, 124, 138), n=(28, 24, 26),
                           t=(236, 214, 168)),
        "H": BRASS["h"], "L": BRASS["l"], "M": BRASS["m"], "D": BRASS["d"]}
INCANDESCENT_LAMP = art(
    "jjjjjjjjjjjjjjjj",
    "jjjjjjjjjjjjjjjj",
    "jjjjjjjjjjjjjjjj",
    "jjjjJGGgggjJjjjj",
    "jjjjGGgnngjjjjjj",
    "jjjjGgnttnjjjjjj",
    "jjjjGgnttnjJjjjj",
    "jjjjGgnttnjJjjjj",
    "jjjjggnggnjJjjjj",
    "jjjjgjnggnjJjjjj",
    "jjjjjjnjjnJxjjjj",
    "jjjjxJHLLMJxjjjj",
    "jjjjjjLLMDjjjjjj",
    "jjjjjjwabdjjjjjj",
    "jjjjjjwabdjjjjjj",
    "jjjjjjbcdejjjjjj",
)

ARC_LAMP_PALETTE = {**BLACK_IRON, **LAMP, **HEAT, "h": GRAPHITE["h"], "m": GRAPHITE["d"], "e": (255, 250, 214, 255)}
ARC_LAMP = art(
    "3333333333333333",
    "3333333333333333",
    "3333333333333333",
    "3333111222453333",
    "33331GghmgJ53333",
    "33332GghmjJ53333",
    "33332gehmeJ53333",
    "33332eWWWWe53333",
    "33332eYWWYe53333",
    "33332gehmeJ53333",
    "33332gjhmjJ53333",
    "3333254hm4553333",
    "3333331124333333",
    "3333330235333333",
    "3333331246333333",
    "3333334566333333",
)

# ---------------------------------------------------------------------------
# Electric items
# ---------------------------------------------------------------------------

NEUTRAL = {"k": K, **pal(w=(255, 255, 255), h=(232, 232, 232), l=(200, 200, 201), m=(160, 160, 162), d=(114, 114, 118))}
METAL_BUTTON = art(
    "................",
    "................",
    "................",
    "................",
    "......hhhh......",
    "....hhwwhhll....",
    "...hhwwhhhlll...",
    "...hwwhhhlllm...",
    "..hhwhhhlllllm..",
    "..hhhhhlllllmm..",
    "..lllhlllllmmm..",
    "..dmlllllmmmmd..",
    "...dmmmmmmmdd...",
    ".....dddddd.....",
    "................",
    "................",
)

SLIME = {"k": K, **pal(_1=(116, 114, 120), _2=(80, 78, 85), _3=(58, 56, 62), _4=(38, 37, 42), w=(178, 178, 188), s=(228, 234, 246),
                       g=(255, 216, 92))}
ANODE_SLIME = art(
    "................",
    "................",
    "................",
    "................",
    "......1112......",
    "....11ww1222....",
    "...11w122g233...",
    "...1222222233...",
    "..11s22332223...",
    "..12223332s2334.",
    ".112g22222233g4.",
    ".12222s233322334",
    ".223332222g3344.",
    "..344333333444..",
    "....44444444....",
    "................",
)

INSULATOR = {"k": K, **PORCELAIN}
PORCELAIN_INSULATOR = art(
    "................",
    ".....waaabc.....",
    "....wwaaabbc....",
    "....waaabbcc....",
    ".....pppqqr.....",
    ".....pqqqrr.....",
    "....waaabbcc....",
    "..wwaaaabbbccd..",
    ".wwaaaabbbbbccd.",
    ".abbbbbbcccccde.",
    "....eeddeeee....",
    "...waaabbbccd...",
    "..wwaaabbbbccd..",
    "..abbbbbccccde..",
    "....eeeeeeee....",
    "................",
)

DRAW_PLATE = art(
    "................",
    "................",
    "................",
    ".hhhhhhhhhhhhhh.",
    ".hllllllllllllm.",
    ".hlkkklllllllmm.",
    ".hlkkkhkkllllmm.",
    ".hlkkkhkkhklllm.",
    ".hllhhhhhhlhkhm.",
    ".hlllllllllllmm.",
    ".hlllllwllllmmm.",
    ".mmmmmmmmmmmmmm.",
    ".dddddddddddddd.",
    "................",
    "................",
    "................",
)

SOFT_WIRE = {"k": K, **pal(h=(196, 202, 212), m=(130, 137, 150)), "H": BRASS["h"], "L": BRASS["l"], "M": BRASS["m"], "D": BRASS["d"]}
FUSE_LINK = art(
    "................",
    "................",
    "...........HHL..",
    "..........HL.LM.",
    "..........HLLMM.",
    "..........LLMD..",
    ".........hMMD...",
    "........hm......",
    ".......hm.......",
    "......hm........",
    "...HHhm.........",
    "..HLLLM.........",
    ".HL.LMD.........",
    ".LLLMD..........",
    "..MMD...........",
    "................",
)


def green_rod(u: int, v: int) -> str | None:
    """Pressed rod: flat ends, crumbs missing along both edges."""
    if abs(u) > 11 or not 12 <= v <= 18:
        return None
    if (v == 12 and u % 7 in (2, 3)) or (v == 18 and u % 9 in (4, 5)):
        return None
    if (u * 5 + v * 3) % 17 == 0:
        return "x"
    if (u * 3 + v * 7) % 19 == 0:
        return "h"
    return "lllmmdd"[v - 12]


def graphite_rod(u: int, v: int) -> str | None:
    """Machined rod; the top-right end steps down to a threaded nipple."""
    if u < -12 or u > 13 or not 12 <= v <= 18:
        return None
    if u > 5:
        if not 13 <= v <= 17:
            return None
        return ("whhll" if u % 4 < 2 else "mmddx")[v - 13]
    if u in (4, 5):
        return "mddxxxx"[v - 12]
    return "hwhlmdx"[v - 12]


BEARING = {**IRON, "W": (255, 255, 255, 255), "s": (190, 206, 226, 255), "S": (118, 134, 162, 255)}


def paint_ground_bearing() -> Image.Image:
    img = Image.new("RGBA", (16, 16))

    def ring(dx: float, dy: float, d: float) -> RGBA | None:
        s = lit(dx, dy)
        if d > 5.4:
            return BEARING["w" if s > 0.85 else "h" if s > 0.2 else "l" if s > -0.5 else "m"]
        if d > 4.5:
            return BEARING["d"]
        if d > 2.6:
            # Mirror finish: bright and dark bands instead of a smooth ramp.
            band = int((math.degrees(math.atan2(dy, dx)) + 360 + 20) // 30) % 6
            return BEARING["WsSWWs"[band]]
        return None

    disc(img, 8, 8, 6.9, ring)
    return outline(img)


# ---------------------------------------------------------------------------
# Synthesis blocks
# ---------------------------------------------------------------------------

def paint_gas_producer() -> Image.Image:
    img = firebricks()
    px = img.load()
    for y in range(16):
        for x in range(16):
            reach = math.hypot((x - 7.5) * 0.85, y - 7.5 + (1.5 if y < 7 else 0))
            if reach < 7.0:
                px[x, y] = mix(px[x, y], SOOT, 0.62 * (1 - reach / 9.0))
    d = DARK_IRON
    for y in (1, 13):
        rect(img, 0, y, 15, y, d["1"])
        rect(img, 0, y + 1, 15, y + 1, d["4"])
        for x in (1, 6, 9, 14):
            dots(img, d["0"], (x, y))
            dots(img, d["6"], (x, y + 1))
    stamp(img, {**d, **HEAT}, (
        "66666666",
        "61111156",
        "61222356",
        "02233356",
        "61277356",
        "02233356",
        "62333456",
        "6rRooRr6",
    ), 4, 4)
    return img


def paint_shift_converter() -> Image.Image:
    d = DARK_IRON
    img = shell(d, "shift_converter", ROUND)
    hoop(img, d, ROUND, 0, (2, 6, 10, 14))
    # Flange: two rings bolted face to face.
    for x, ch in enumerate(ROUND):
        t = int(ch)
        for y, step in ((11, -1), (12, 0), (13, 4), (14, -1), (15, 1)):
            dots(img, d[str(max(1, min(7, t + step)))], (x, y))
    for x in (2, 6, 10, 14):
        dots(img, d["0"], (x, 11))
        dots(img, d["5"], (x, 12))
        dots(img, PLATE["2"], (x, 13))

    def port(dx: float, dy: float, dist: float) -> RGBA:
        s = lit(dx, dy)
        if dist > 2.6:
            return d["7"]
        if dist > 1.5:
            return BRASS["h" if s > 0.6 else "l" if s > -0.2 else "m" if s > -0.7 else "d"]
        return HEAT["R"]

    disc(img, 8, 7, 3.3, port)
    dots(img, HEAT["O"], (7, 6))
    dots(img, HEAT["o"], (8, 6), (7, 7))
    return img


SODA_TIDE = (
    "..........a.....",
    "aab.abwa.awab.wa",
    "bwwabcwwaabcbwab",
    ".cb.b..cb.b..c.b",
    "..b......b......",
)


def paint_gas_scrubber() -> Image.Image:
    img = shell(PLATE, "gas_scrubber", ROUND)
    # Lapped plates: one riveted seam above the liquor line.
    for x, ch in enumerate(ROUND):
        t = int(ch)
        dots(img, PLATE[str(max(0, t - 1))], (x, 1))
        dots(img, PLATE[str(min(7, t + 3))], (x, 5))
        dots(img, PLATE[str(min(7, t + 2))], (x, 0), (x, 15))
    for x in (1, 5, 9, 13):
        dots(img, PLATE["0"], (x, 3))
        dots(img, PLATE[str(min(7, int(ROUND[x]) + 3))], (x, 4), (x + 1, 4))
    px = img.load()
    for dy, line in enumerate(SODA_TIDE):
        for x, ch in enumerate(line):
            if ch != ".":
                px[x, 9 + dy] = mix(px[x, 9 + dy], SALT[ch], 0.92 - 0.03 * x)
    return img


def paint_stoneware_scrubber() -> Image.Image:
    glaze = {key: mix(SALT_GLAZE[key], GREY_WARE[key], 0.45) for key in "abcdesw"}
    img = ware(glaze, "stoneware_scrubber", speck=0.05, glint=0.02, mottle=0.35)
    px = img.load()
    for x, ch in enumerate(ROUND):
        for y in range(16):
            shade = int(ch) - 2
            if shade > 0:
                px[x, y] = mix(px[x, y], (52, 42, 36, 255), shade * 0.13)
            elif shade < 0:
                px[x, y] = mix(px[x, y], (250, 240, 220, 255), 0.16)
    # Socket of the section: a thick rolled lip and its shadow.
    for y, target, amount in ((0, (250, 240, 220, 255), 0.30), (3, (40, 30, 26, 255), 0.30), (4, (30, 22, 20, 255), 0.62),
                              (5, (40, 30, 26, 255), 0.22), (15, (30, 22, 20, 255), 0.55)):
        for x in range(16):
            px[x, y] = mix(px[x, y], target, amount)
    # Acid weeping out of the joint.
    acid = pal(a=(206, 168, 60), b=(176, 128, 40), c=(134, 90, 34))
    for x, n in ((1, 2), (2, 4), (3, 9), (4, 6), (5, 2), (8, 1), (9, 3), (10, 5), (11, 10), (12, 7), (13, 3)):
        for i in range(n):
            tone = acid["c" if i == 0 else "a" if i < n * 0.5 else "b"]
            px[x, 5 + i] = mix(px[x, 5 + i], tone, 0.74 - 0.45 * i / n)
    return img


def paint_lead_scrubber() -> Image.Image:
    profile = "lhhllllllmmmmmdd"
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    rng = Random("lead_scrubber")
    keys = "hlmd"
    for x, key in enumerate(profile):
        for y in range(16):
            i = keys.index(key)
            if rng.random() < 0.10:
                i = min(3, i + 1)
            px[x, y] = LEAD[keys[i]]
    # Sheet dressed over the hoops: a swelling with iron showing at its lower edge.
    for y in (2, 11):
        for x, key in enumerate(profile):
            i = keys.index(key)
            px[x, y] = LEAD[keys[max(0, i - 1)]]
            px[x, y + 1] = LEAD[keys[i]]
            px[x, y + 2] = DARK_IRON["2" if i < 2 else "4"]
            px[x, y + 3] = LEAD["d"]
    # Wiped seam.
    for y in range(16):
        px[7, y] = SOLDER["w" if y % 5 == 1 else "h" if y % 3 else "l"]
        px[8, y] = SOLDER["m" if y % 4 else "d"]
        px[9, y] = LEAD["d"]
    for y in (4, 8, 13):
        px[6, y] = SOLDER["l"]
    dots(img, LEAD["d"], (3, 7), (12, 8), (13, 1))
    dots(img, LEAD["h"], (4, 8), (5, 1), (2, 15))
    return img


GAUGE = {**DIAL, "H": BRASS["h"], "L": BRASS["l"], "M": BRASS["m"], "D": BRASS["d"], "z": DARK_IRON["7"]}
GAUGE_FACE = (
    "..zzzzz..",
    ".zHHHLLz.",
    "zHFtftFMz",
    "zHtfffrMz",
    "zHffcrfMz",
    "zLtffftMz",
    "zLFfffFDz",
    ".zMMMDDz.",
    "..zLMDz..",
)


def paint_gas_compressor() -> Image.Image:
    b = DARK_IRON
    img = plate(b, "gas_compressor")
    # Cooling fins between two cast flanges.
    for y in range(2, 14):
        rect(img, 2, y, 13, y, b[("1", "3", "7")[(y - 2) % 3]])
    for y in range(2, 14, 3):
        dots(img, b["2"], (12, y), (13, y))
        dots(img, b["0"], (2, y), (3, y))
    rivets(img, b, (0, 2), (0, 7), (0, 12), (14, 2), (14, 7), (14, 12))
    stamp(img, GAUGE, GAUGE_FACE, 4, 4)
    return img


def paint_ammonia_converter() -> Image.Image:
    p = PLATE
    img = Image.new("RGBA", (16, 16), p["3"])
    # Flange ring, then the forged wall inside it.
    rect(img, 0, 0, 15, 0, p["1"])
    rect(img, 0, 0, 0, 15, p["1"])
    rect(img, 15, 1, 15, 15, p["5"])
    rect(img, 0, 15, 15, 15, p["5"])
    rect(img, 3, 3, 12, 12, p["6"])
    rect(img, 4, 12, 12, 12, p["1"])
    rect(img, 12, 4, 12, 12, p["2"])
    for a in (1, 5, 9, 13):
        for x, y in ((a, 1), (a, 13), (1, a), (13, a)):
            stamp(img, p, ("01", "14"), x, y)
            dots(img, p["6"], (x + 1, y + 1))
    # Temper colours, hottest in the middle.
    tones = ((178, 172, 156, 255), (190, 160, 106, 255), (150, 98, 116, 255), (92, 86, 156, 255), (58, 104, 180, 255),
             (104, 160, 214, 255))
    grain = blend((1, noise(341, 6, 6)), (0.6, noise(342, 16, 16)))
    px = img.load()
    for y in range(4, 12):
        for x in range(4, 12):
            r = polar(x, y)[2] + (grain[y][x] - 0.8) * 1.0
            px[x, y] = mix(tones[max(0, 5 - int(max(0.0, r) / 0.92))], p["3"], 0.12)
    return img


def paint_ammonia_condenser() -> Image.Image:
    img = plate(DARK_IRON, "ammonia_condenser")
    rivets(img, DARK_IRON, (0, 0), (14, 0), (0, 14), (14, 14))
    rect(img, 2, 2, 13, 13, DARK_IRON["7"])
    rows = (2, 5, 8, 11)
    for i, y in enumerate(rows):
        for x in range(2, 14):
            for j, key in enumerate("hl"):
                dots(img, BRIGHT[key], (x, y + j))
            if x % 4 == 1:
                dots(img, BRIGHT["w"], (x, y))
        rect(img, 2, y + 2, 13, y + 2, DARK_IRON["7"])
        # Return bends, left and right by turns.
        if i < 3:
            x = 12 if i % 2 == 0 else 2
            rect(img, x, y + 1, x + 1, y + 3, BRIGHT["l" if x == 2 else "m"])
    # Frost grows along the lower, colder turns.
    frost = pal(w=(255, 255, 255), a=(226, 242, 252), b=(180, 212, 236), c=(130, 170, 204))
    stamp(img, frost, (
        "..........a.",
        "wa.aw.awwawa",
        "awaabawabaab",
        ".b.c.b..cb.b",
        "wawwawawwaww",
        "abaawbaabawa",
        "b.cb..bc.b.c",
    ), 2, 7)
    dots(img, frost["a"], (9, 5), (12, 5), (5, 6), (3, 13))
    dots(img, frost["b"], (1, 9), (14, 12), (1, 12), (14, 8))
    return img


def paint_ammonia_burner() -> Image.Image:
    p = PLATE
    img = plate(p, "ammonia_burner")
    rivets(img, p, (1, 1), (13, 1), (1, 13), (13, 13))

    def window(dx: float, dy: float, d: float) -> RGBA:
        s = lit(dx, dy)
        if d > 6.2:
            return p["6"]
        if d > 4.7:
            return p["0" if s > 0.7 else "1" if s > 0.1 else "3" if s > -0.6 else "5"]
        if d > 4.0:
            return HEAT["c"]
        # Gauze: a weave of hot wire over the glow.
        x, y = int(dx + 8), int(dy + 8)
        wire = (x + y) % 2 == 0
        if d > 3.1:
            return HEAT["o" if wire else "r"]
        if d > 1.8:
            return HEAT["y" if wire else "o"]
        return HEAT["W" if wire else "O"]

    disc(img, 8, 8, 6.6, window)
    for x, y in ((7, 2), (7, 13), (2, 7), (13, 7), (4, 4), (11, 4), (4, 11), (11, 11)):
        dots(img, p["0"], (x, y))
        dots(img, p["6"], (x + 1, y))
    return img


def paint_bayer_digester() -> Image.Image:
    p = PLATE
    img = shell(p, "bayer_digester", ROUND)
    # Two riveted laps.
    for y in (1, 9):
        for x, ch in enumerate(ROUND):
            t = int(ch)
            dots(img, p[str(max(0, t - 1))], (x, y))
            dots(img, p[str(min(7, t + 3))], (x, y + 3))
        for x in (1, 5, 9, 13):
            dots(img, p["0"], (x, y + 1))
            dots(img, p[str(min(7, int(ROUND[x]) + 3))], (x, y + 2))
    # Red mud weeping from the upper lap; caustic bleaches the edge of the run.
    mud = pal(a=(186, 84, 52), b=(152, 58, 38), c=(112, 40, 30), w=(214, 206, 198))
    px = img.load()
    for dy, line in enumerate((
        ".cbbc..",
        ".wabcw.",
        "..abc..",
        "..abb..",
        ".wabbc.",
        "...abc.",
        "...abbw",
        "..wabc.",
        "...abc.",
        "....ab.",
        "....ab.",
        "....b..",
    )):
        for dx, ch in enumerate(line):
            if ch != ".":
                x, y = 5 + dx, 4 + dy
                px[x, y] = mix(px[x, y], mud[ch], 0.55 if ch == "w" else 0.92 - 0.035 * dy)
    for x, y, t in ((2, 4, 0.7), (2, 5, 0.6), (2, 6, 0.4), (13, 12, 0.8), (13, 13, 0.7), (13, 14, 0.5)):
        px[x, y] = mix(px[x, y], mud["b"], t)
    return img


def paint_rotary_kiln() -> Image.Image:
    img = lying_drum("3211222233344455")
    px = img.load()
    # The shell outside the gear is recoloured to rusty steel, tone for tone.
    tone_of = {PLATE[key]: key for key in "01234567"}
    patch = blend((1, noise(351, 4, 5)), (0.6, noise(352, 16, 16)))
    for y in range(16):
        for x in range(2, 14):
            old = px[x, y]
            if x in (4, 11) or not 5 <= x <= 10:
                px[x, y] = RUSTY_STEEL[tone_of[old]]
                if patch[y][x] > 0.98:
                    px[x, y] = mix(px[x, y], (198, 104, 50, 255), 0.55)
            elif patch[y][x] > 1.02:
                px[x, y] = mix(old, (150, 82, 44, 255), 0.45)
    # Brick lining end-on at both rims.
    for x0 in (0, 14):
        for y in range(16):
            tone = "4" if y > 11 else "3" if y > 7 else "2" if y > 3 else "1"
            color = BUFF_JOINT if y % 4 == 3 else FIREBRICK[tone]
            dots(img, color, (x0, y), (x0 + 1, y))
    rect(img, 2, 0, 2, 15, RUSTY_STEEL["6"])
    rect(img, 13, 0, 13, 15, RUSTY_STEEL["6"])
    return img


LEAD_RETORT = art(
    "zzzzzzzzzzzzzzzz",
    "zzzzzyhhhhhhhyzz",
    "zzzzyhhllllllmyz",
    "zzzyhhlmddddllmy",
    "zzyhhllmdyyydlmd",
    "zyhhllllmdyzylmd",
    "zyhlhlllmmdyylmd",
    "yhhlllllmmdyylmd",
    "hhhhhhhhhhhhylmd",
    "lmmmmmmmmmmdylmd",
    "yddddddddddyylmd",
    "yhhlllllmmdyhlmm",
    "yhlhllllmmdylmdd",
    "hhllllmlmmmdylmd",
    "hlllllllmmmdylmd",
    "mmmmmmmmdddddddd",
)
LEAD_RETORT_PALETTE = {**LEAD, "h": (190, 201, 218, 255), "l": (142, 154, 176, 255), "m": (104, 115, 138, 255), "d": (68, 77, 98, 255),
                       "y": (24, 25, 32, 255), "z": (46, 48, 58, 255)}


def paint_thermite_pot() -> Image.Image:
    f = FIRECLAY
    img = ranked(blend((1, noise(361, 5, 5)), (0.8, noise(362, 16, 16))),
                 (f["3"][:3], 24), (f["2"][:3], 52), (f["1"][:3], 24))
    px = img.load()
    for x, ch in enumerate(ROUND):
        shade = int(ch) - 3
        if shade > 0:
            for y in range(16):
                px[x, y] = mix(px[x, y], (78, 62, 50, 255), shade * 0.13)
    # Scorched rim.
    burn = (5, 6, 5, 4, 5, 6, 7, 6, 5, 4, 5, 6, 5, 4, 5, 6)
    for x, n in enumerate(burn):
        for y in range(n):
            px[x, y] = mix(px[x, y], (44, 28, 24, 255), 0.88 - 0.72 * y / n)
    for x in range(16):
        px[x, 2] = mix(px[x, 2], (20, 14, 14, 255), 0.55)
    dots(img, HEAT["R"], (3, 0), (4, 0), (10, 0), (12, 1))
    dots(img, HEAT["o"], (11, 0))
    # Tap hole with its plug.
    disc(img, 8, 11, 3.2, lambda dx, dy, d: f["x"] if d > 2.4 else f["1" if lit(dx, dy) > 0 else "3"])
    disc(img, 8, 11, 1.6, lambda dx, dy, d: (92, 58, 42, 255))
    dots(img, (134, 86, 60, 255), (7, 10))
    dots(img, (52, 32, 26, 255), (8, 11))
    for y, x in ((14, 7), (15, 7), (14, 8)):
        px[x, y] = mix(px[x, y], (96, 70, 54, 255), 0.5)
    return img


def paint_steel_ladle() -> Image.Image:
    d = DARK_IRON
    img = shell(d, "steel_ladle", ROUND)
    # Lining bricks on end along the rim.
    for x in range(16):
        tone = 1 if x < 6 else 2 if x < 11 else 3
        for y in range(3):
            dots(img, BUFF_JOINT if x % 4 == 3 else FIREBRICK[str(tone + (y > 0))], (x, y))
        dots(img, d["7"], (x, 3))
    # Pouring lip: an iron spout let into the lining, black where the metal runs.
    stamp(img, {**d, **{key.upper(): FIREBRICK[str(i)] for i, key in ((2, "b"), (4, "c"))}, "n": SOOT, "s": PLATE["1"]}, (
        "1BnnnnC5",
        "1BnnnnC5",
        "1BBnnCC5",
        "s1BBCC54",
        ".s1BC54.",
        "..s154..",
        "...66...",
    ), 4, 0)
    # Belt with the trunnion the crane hooks on to.
    hoop(img, d, ROUND, 8, (1, 4, 11, 14))
    stamp(img, {**d, "s": PLATE["0"], "t": PLATE["2"], "u": PLATE["4"], "v": PLATE["5"]}, (
        ".7777.",
        "7sttu7",
        "7tstu7",
        "7tuuv7",
        "7uvvv7",
        ".7777.",
    ), 5, 7)
    hoop(img, d, ROUND, 13, ())
    return img


def paint_tube_furnace() -> Image.Image:
    img = firebricks()
    for y, key in zip(range(4, 12), "zwabbcdz"):
        color = (52, 38, 30, 255) if key == "z" else PORCELAIN[key]
        rect(img, 0, y, 15, y, color)
    dots(img, PORCELAIN["a"], (2, 5), (9, 5), (10, 5))
    dots(img, PORCELAIN["w"], (4, 6), (5, 6), (12, 6))
    dots(img, PORCELAIN["c"], (3, 8), (8, 7), (13, 8), (14, 8))
    # Iron clamps where the tube leaves the brick.
    for x in (0, 14):
        for y, t in zip(range(4, 12), "10123456"):
            dots(img, DARK_IRON[t], (x, y))
            dots(img, DARK_IRON[str(min(7, int(t) + 2))], (x + 1, y))
    return img


# ---------------------------------------------------------------------------
# Synthesis items
# ---------------------------------------------------------------------------

MAGNETITE = {"k": K, **pal(w=(196, 200, 210), _1=(112, 115, 126), _2=(74, 76, 86), _3=(52, 53, 61), _4=(34, 34, 40))}
PELLET = (".12.", "1w23", "2233", ".34.")
PELLET_BIG = (".112.", "1w223", "12233", "22334", ".344.")


def paint_shift_catalyst() -> Image.Image:
    m = MAGNETITE
    return pieces((m, PELLET, 6, 1), (m, PELLET, 2, 4), (m, PELLET_BIG, 9, 3), (m, PELLET_BIG, 5, 6), (m, PELLET_BIG, 1, 9),
                  (m, PELLET, 11, 8), (m, PELLET_BIG, 8, 10))


RAW_CATALYST = {**pal(_1=(140, 138, 138), _2=(104, 102, 104), _3=(76, 75, 78), _4=(52, 51, 55), w=(246, 242, 228), y=(214, 200, 168)),
                "k": K}
RAW_BIG = ("..112..", ".1w122.", "1122w33", "12y2233", "2223y34", ".23w344", "..444..")
RAW_MID = (".112.", "1w223", "122y3", "2w334", ".344.")
RAW_SMALL = (".12.", "1y23", "2w34", ".34.")

GLASSY = {"k": K, **pal(w=(236, 246, 255), h=(150, 164, 190), _1=(84, 90, 108), _2=(54, 57, 70), _3=(36, 37, 47), _4=(22, 22, 29))}
SHARD_BIG = ("..h1...", ".hw12..", ".h1123.", "hw12233", "1122234", ".223344", "..334..")
SHARD_MID = (".h1..", "hw12.", "h1123", "12234", ".334.")


def paint_platinum_gauze() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    s = SILVER

    def weave(dx: float, dy: float, d: float) -> RGBA:
        side = lit(dx, dy)
        if d > 5.7:
            return s["w" if side > 0.4 else "h" if side > -0.2 else "l" if side > -0.7 else "m"]
        x, y = int(dx + 8), int(dy + 8)
        if x % 2 and y % 2:
            return (62, 66, 88, 255)
        if x % 2 or y % 2:
            return s["l" if (x + y) % 4 == 1 else "m"]
        return s["w" if dx + dy < 2 else "h"]

    disc(img, 8, 8, 6.8, weave)
    return outline(img)


# Short sleeve: open mouth up, thin wall.
LINER = {**IRON, "x": (30, 32, 38, 255), "X": (62, 66, 76, 255), "s": (118, 124, 134, 255)}
SOFT_IRON_LINER = art(
    "................",
    ".....hhhhhh.....",
    "...hhxxxxxxhh...",
    "..hxxxxxXXXsll..",
    "..hxxxXXXsssll..",
    "..hhXXXssssllm..",
    "..lwhhssssllmm..",
    "..lhllhhllmmmd..",
    "..lhlllllmmmdd..",
    "..lhlllllmmmdd..",
    "..lhlllllmmmdd..",
    "..lhlllllmmmdd..",
    "..lhlllllmmmdd..",
    "...llllllmmdd...",
    ".....mmmmdd.....",
    "................",
)

# Oblique block: top face h/l, front m, end d.
GREEN_ANODE = art(
    "................",
    "................",
    "....hhhhhh.hhhh.",
    "...hllhlllhlldd.",
    "..hllllllxllldd.",
    ".hllxlllhlllddx.",
    ".hlllhlllllhddx.",
    ".hhhhhhhhhhhddd.",
    ".mmmmmmmmmmmdxd.",
    ".mxmmmdmmmxmddx.",
    ".mmmlmmmmmmmdd..",
    ".mmmmmmxmlmmdx..",
    ".dmxmmmmmmmdx...",
    "..dddxd.ddxd....",
    "................",
    "................",
)
CARBON_ANODE = art(
    "................",
    "................",
    "....hhhhhhhhhhh.",
    "...hlllXXXXllld.",
    "..hlllXxxxxXhdd.",
    ".hllllXxddxhddd.",
    ".hlllllhhhhlddx.",
    ".wwwwwwwwwwhddx.",
    ".hmmmmmmmmmmddx.",
    ".hmmmmmmlmmmddx.",
    ".hmmlmmmmmmmddx.",
    ".hmmmmmmmmmmdx..",
    ".hmmmmmmmlmmx...",
    ".ddddddddddx....",
    "................",
    "................",
)

REGULUS = {**NEUTRAL, **pal(h=(232, 238, 246), l=(186, 196, 210), m=(136, 147, 166), d=(88, 98, 118), a=(255, 253, 244), b=(230, 226, 214),
                            c=(196, 190, 178), e=(150, 144, 134), x=(110, 100, 92))}
THERMITE_REGULUS = art(
    "................",
    "................",
    "................",
    "......hhhlaa....",
    "....hhwwhhaaab..",
    "...hwwwhhaabxbc.",
    "..hwwhhhlaabbbc.",
    "..hwhhhllabbcbe.",
    ".hhhhhllaabxbcc.",
    ".hhhhlllabbbcce.",
    ".lllllllbbcbxce.",
    ".mlllllmmbbccee.",
    "..dmmmmmmbccee..",
    "...ddmmmdddee...",
    ".....dddddd.....",
    "................",
)

PRILLS = {"k": K, **pal(w=(255, 255, 255), W=(230, 236, 242), g=(188, 198, 212), a=(228, 210, 172), b=(200, 178, 136), c=(164, 140, 100),
                        d=(120, 98, 68), r=(178, 66, 48))}
NITRATE_SACK = art(
    "................",
    "................",
    ".......wW.......",
    "....wWwwgwWw....",
    "..aawgwWwwWgwbb.",
    "..abwWwwgwWwWbc.",
    "..aabbbgbbbbbcc.",
    "...abaabbbbccd..",
    "...aabbbbbbbcd..",
    "...abrrrrrrbcd..",
    "...abbbbbbbbcd..",
    "...aabrrrrbbcd..",
    "..aabbbbbbbbccd.",
    "..abbbbbbbbcccd.",
    "...ccccccccddd..",
    "................",
)

COKE = {"k": K, **pal(_1=(176, 178, 184), _2=(134, 136, 143), _3=(98, 100, 108), _4=(66, 67, 75), x=(38, 38, 44))}
COKE_LUMP = art(
    "................",
    "................",
    ".....112........",
    "....11x2212.....",
    "...11221x222....",
    "..11x122222x3...",
    "..1222x1232233..",
    ".112122222x333..",
    ".12x2232x22334..",
    ".122222333x3344.",
    ".22x33x2233334..",
    ".2332233x33x44..",
    "..3x33333444x4..",
    "...4433x4444....",
    ".....444.44.....",
    "................",
)

PITCH = {"k": K, **pal(w=(240, 244, 255), h=(142, 148, 172), l=(76, 78, 98), m=(46, 46, 60), d=(29, 28, 38), x=(17, 16, 22))}
PITCH_LUMP = art(
    "................",
    "................",
    "................",
    "......hhhl......",
    "....hhwwhllm....",
    "...hwwwhllmmm...",
    "...hwwhllmmmmd..",
    "..hhhllmmmhmmd..",
    "..lllmmmmhwhmdd.",
    ".hlmmmmmmmhmddd.",
    ".lmmmmmddmmmddx.",
    ".lmmhmddddmdddx.",
    ".mmmmddddddddxx.",
    "..mddddddxxxxx..",
    "...xxxxxxxxxx...",
    "................",
)


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def electric_blocks() -> dict[str, Image.Image]:
    return {
        "overhead_wire": paint(WIRE, OVERHEAD_WIRE),
        "busbar": paint(BUSBAR_PALETTE, BUSBAR),
        "knife_switch": over(paint_slate(), KNIFE_SWITCH_PALETTE, KNIFE_SWITCH),
        "fuse_box": paint(FUSE_BOX_PALETTE, FUSE_BOX),
        "ammeter": paint_meter(LETTER_A, (206, 40, 30, 255)),
        "voltmeter": paint_meter(LETTER_V, (36, 84, 196, 255)),
        "voltaic_pile": paint_voltaic_pile(),
        "daniell_cell": paint(DANIELL, DANIELL_CELL),
        "lead_acid_battery": paint_lead_acid_battery(),
        "dynamo": paint_dynamo(),
        "electric_motor": paint_electric_motor(),
        "water_turbine": paint_water_turbine(),
        "copper_refining_cell": paint_copper_refining(),
        "zinc_electrowinning_cell": paint_zinc_electrowinning(),
        "water_electrolyser": paint_water_electrolyser(),
        "diaphragm_cell": paint_diaphragm_cell(),
        "mercury_cell": paint_mercury_cell(),
        "downs_cell": paint_downs_cell(),
        "magnesium_cell": paint_magnesium_cell(),
        "hall_heroult_cell": paint_hall_heroult(),
        "plating_bath": paint_plating_bath(),
        "resistance_furnace": paint_resistance_furnace(),
        "arc_furnace": paint_arc_furnace(),
        "telegraph": paint_telegraph(),
        "incandescent_lamp": paint(LAMP, INCANDESCENT_LAMP),
        "arc_lamp": paint(ARC_LAMP_PALETTE, ARC_LAMP),
    }


def synthesis_blocks() -> dict[str, Image.Image]:
    return {
        "gas_producer": paint_gas_producer(),
        "shift_converter": paint_shift_converter(),
        "gas_scrubber": paint_gas_scrubber(),
        "stoneware_scrubber": paint_stoneware_scrubber(),
        "lead_scrubber": paint_lead_scrubber(),
        "gas_compressor": paint_gas_compressor(),
        "ammonia_converter": paint_ammonia_converter(),
        "ammonia_condenser": paint_ammonia_condenser(),
        "ammonia_burner": paint_ammonia_burner(),
        "bayer_digester": paint_bayer_digester(),
        "rotary_kiln": paint_rotary_kiln(),
        "lead_retort": paint(LEAD_RETORT_PALETTE, LEAD_RETORT),
        "thermite_pot": paint_thermite_pot(),
        "steel_ladle": paint_steel_ladle(),
        "tube_furnace": paint_tube_furnace(),
    }


def build_items() -> dict[str, Image.Image]:
    return {
        "metal_button": item(NEUTRAL, METAL_BUTTON),
        "anode_slime": item(SLIME, ANODE_SLIME),
        "porcelain_insulator": item(INSULATOR, PORCELAIN_INSULATOR),
        "draw_plate": item(IRON, DRAW_PLATE),
        "fuse_link": item(SOFT_WIRE, FUSE_LINK),
        "green_electrode": diagonal(CARBON, green_rod),
        "graphite_electrode": diagonal(GRAPHITE, graphite_rod),
        "ground_bearing": paint_ground_bearing(),
        "shift_catalyst": paint_shift_catalyst(),
        "raw_iron_catalyst": pieces((RAW_CATALYST, RAW_MID, 9, 2), (RAW_CATALYST, RAW_BIG, 2, 1), (RAW_CATALYST, RAW_BIG, 8, 7),
                                    (RAW_CATALYST, RAW_MID, 2, 9), (RAW_CATALYST, RAW_SMALL, 6, 6)),
        "iron_catalyst": pieces((GLASSY, SHARD_MID, 9, 1), (GLASSY, SHARD_BIG, 2, 1), (GLASSY, SHARD_BIG, 8, 7),
                                (GLASSY, SHARD_MID, 2, 9)),
        "platinum_gauze": paint_platinum_gauze(),
        "soft_iron_liner": item(LINER, SOFT_IRON_LINER),
        "green_anode": item(CARBON, GREEN_ANODE),
        "carbon_anode": item(GRAPHITE, CARBON_ANODE),
        "alloy_steel_ingot": item(STEEL, INGOT),
        "thermite_regulus": item(REGULUS, THERMITE_REGULUS),
        "ammonium_nitrate": item(PRILLS, NITRATE_SACK),
        "coke_standin": item(COKE, COKE_LUMP),
        "pitch_standin": item(PITCH, PITCH_LUMP),
    }


def main() -> None:
    electric, synthesis, items = electric_blocks(), synthesis_blocks(), build_items()
    blocks = {**electric, **synthesis}
    for name, img in {**items, **blocks}.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{name}: {img.size} {img.mode}")
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, blocks)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    for suffix, group in (("", electric), ("_2", synthesis), ("_items", items)):
        sheet = PREVIEW / f"atlas_electric_group{suffix}.png"
        save(atlas(list(group.items())), sheet)
        print(f"wrote {len(group)} textures; atlas {sheet.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

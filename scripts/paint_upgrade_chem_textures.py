#!/usr/bin/env python3
"""Paint the 16x16 textures of the chemworks devices, salts and products.

Run:  python scripts/paint_upgrade_chem_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and labelled preview sheets
scripts/_texture_inspect/atlas_upgrade_chem.png (blocks) and atlas_upgrade_chem_items.png.
The cement items and the concrete blocks are still painted by paint_metals_group_textures.py.

A device sprite is an elevation: the machine seen straight on from the front, from the side or from above,
at one pixel per model unit. Row r shows height 16 - r, so what the model puts at y 12..13 is painted in row 3.
Front columns count from the viewer's left. Side columns run front to back only for the kiln and the sulfur
burner; the other sides are symmetrical. The boxes are listed in scripts/generate_m4b_chemworks_data.py;
look at the result with scripts/render_models.py.
Only the sulfur burner has a block state for its fire, so no other machine may look lit, full or running. The two
recovery towers keep no contents at all and always show their acid.
"""

from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_forge_group_textures import item, pieces
from paint_lime_group_textures import BUFF_TONES, FIREBRICK, boards, brickwork, disc, dots, mix, rect
from paint_m2_textures import art, atlas, pal, stamp
from paint_power_group_textures import DARK_OAK, IRON as SHELL, LEAD as SHEET, LYE_WOOD, OAK, PALE_OAK, SALT_GLAZE
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, paint, save

RGBA = tuple[int, int, int, int]
WHITE: RGBA = (255, 255, 255, 255)
HOLE: RGBA = (22, 21, 26, 255)

# Ramps, light to dark.
LEAD = ((188, 197, 208, 255), SHEET["H"], SHEET["L"], SHEET["M"], SHEET["D"], SHEET["J"], (50, 55, 68, 255))
IRON = ((188, 190, 196, 255), SHELL["H"], SHELL["L"], SHELL["M"], SHELL["D"], SHELL["J"], (24, 24, 28, 255))
WARE = ((228, 214, 184, 255), SALT_GLAZE["a"], SALT_GLAZE["b"], SALT_GLAZE["c"], SALT_GLAZE["d"], SALT_GLAZE["e"],
        (58, 47, 38, 255))
TIMBER = (OAK["a"], OAK["b"], OAK["c"], OAK["d"], OAK["e"], OAK["f"])
BUFF_JOINT, BUFF_JOINT_LO = (98, 78, 56, 255), (78, 60, 43, 255)
SULFUR = pal(w=(255, 248, 178), a=(250, 226, 84), b=(226, 188, 48), c=(178, 138, 38), d=(122, 88, 32))
CRUST = pal(w=(250, 251, 249), W=(222, 226, 226), v=(188, 194, 198))
SOOT: RGBA = (28, 22, 21, 255)

Ramp = tuple[RGBA, ...]


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def blank(color: RGBA = CLEAR) -> Image.Image:
    return Image.new("RGBA", (16, 16), color)


def tint(img: Image.Image, amount: float, color: RGBA, *boxes: tuple[int, int, int, int]) -> None:
    px = img.load()
    for x0, y0, x1, y1 in boxes:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                px[x, y] = mix(px[x, y], color, amount)


def pipe(img: Image.Image, ramp: Ramp, x0: int, y0: int, profile: str, length: int, lying: bool = False) -> None:
    """Straight round body: one ramp step per pixel across it. x0, y0 is its first pixel."""
    px = img.load()
    for i, step in enumerate(profile):
        for j in range(length):
            x, y = (x0 + j, y0 + i) if lying else (x0 + i, y0 + j)
            px[x, y] = ramp[int(step)]


def grain(img: Image.Image, ramp: Ramp, seed: str, chance: float, box: tuple[int, int, int, int] = (0, 0, 15, 15)) -> None:
    """Short horizontal streaks one step lighter or darker than what they lie on."""
    rng = Random(seed)
    px = img.load()
    x0, y0, x1, y1 = box
    for y in range(y0, y1 + 1):
        x = x0
        while x <= x1:
            if rng.random() < chance:
                shift = rng.choice((-1, 1))
                for _ in range(rng.randint(1, 3)):
                    if x <= x1 and px[x, y] in ramp:
                        px[x, y] = ramp[max(0, min(len(ramp) - 1, ramp.index(px[x, y]) + shift))]
                    x += 1
            x += rng.randint(1, 3)


def frame(img: Image.Image, light: RGBA, plain: RGBA, dark: RGBA, x0: int, y0: int, x1: int, y1: int) -> None:
    """One pixel wide raised border, lit from the top left."""
    rect(img, x0, y0, x1, y0, light)
    rect(img, x0, y0, x0, y1, light)
    rect(img, x0 + 1, y1, x1, y1, dark)
    rect(img, x1, y0 + 1, x1, y1, dark)
    dots(img, plain, (x1, y0), (x0, y1))


def socket(img: Image.Image, ramp: Ramp, low: int = 6, high: int = 9) -> None:
    """Pipe connection in the middle of a side: a collar around a dark bore."""
    rect(img, low, low, high, high, ramp[3])
    frame(img, ramp[0], ramp[2], ramp[4], low, low, high, high)
    if high - low > 3:
        frame(img, ramp[4], ramp[4], ramp[2], low + 1, low + 1, high - 1, high - 1)
        rect(img, low + 1, low + 1, high - 1, high - 1, HOLE)
        dots(img, ramp[5], (high - 1, high - 1), (high - 2, high - 1), (high - 1, high - 2))
    else:
        rect(img, low + 1, low + 1, high - 1, high - 1, HOLE)


def stubs(img: Image.Image, ramp: Ramp, *starts: tuple[int, int]) -> None:
    """The connecting pipes seen from the side: starts are (first column, width), always four pixels high."""
    for x, width in starts:
        pipe(img, ramp, x, 6, "1235", width, lying=True)


def annulus(img: Image.Image, r0: float, r1: float, ramp: Ramp, plain: int, bevel: int = 1) -> None:
    """Ring seen from above, lit from the top left."""
    def shade(dx: float, dy: float, d: float) -> RGBA | None:
        if d < r0:
            return None
        lean = -(dx + dy) / (d or 1)
        return ramp[max(0, plain - bevel) if lean > 0.6 else min(len(ramp) - 1, plain + bevel) if lean < -0.6 else plain]

    disc(img, 8, 8, r1, shade)


def studs(img: Image.Image, ramp: Ramp, *points: tuple[int, int]) -> None:
    for x, y in points:
        dots(img, ramp[0], (x, y))


# ---------------------------------------------------------------------------
# Nitre bed: grey weathered boards, dark compost, white bloom creeping out
# ---------------------------------------------------------------------------

def paint_bed_side() -> Image.Image:
    img = boards(LYE_WOOD, "nitre_bed", seams=(1, 5, 9, 13))
    # Damp rises from the ground, manure seeps through the seams.
    tint(img, 0.35, (62, 48, 34, 255), (0, 14, 15, 15))
    tint(img, 0.22, (62, 48, 34, 255), (0, 13, 15, 13), (3, 10, 6, 12), (10, 6, 12, 8), (8, 11, 9, 12))
    bloom = {**CRUST}
    for x, y, lines in ((3, 9, ("wWw.", ".v..")), (9, 9, (".wWwv", "..v..")), (5, 13, ("Ww", ".v")), (11, 13, ("wWv",)),
                        (4, 5, ("Ww.w",)), (10, 5, ("wv",))):
        stamp(img, bloom, lines, x, y)
    # Corner posts stand one pixel proud.
    for x in (0, 14):
        rect(img, x, 0, x, 15, LYE_WOOD["a"])
        rect(img, x + 1, 0, x + 1, 15, LYE_WOOD["d"])
        dots(img, LYE_WOOD["b"], (x, 7), (x, 8), (x, 12))
        dots(img, LYE_WOOD["e"], (x + 1, 9), (x + 1, 10), (x, 15), (x + 1, 15))
        dots(img, CRUST["W"], (x, 13), (x + 1, 14))
    rect(img, 2, 5, 2, 15, LYE_WOOD["f"])
    return img


COMPOST = {**pal(s=(44, 32, 25), t=(62, 46, 34), u=(82, 61, 45), v=(106, 81, 59), y=(214, 180, 98), Y=(158, 124, 62),
                 g=(150, 146, 140), w=(250, 251, 249), W=(206, 210, 208))}
BED_TOP = art(
    "................",
    "................",
    "..wWttusttWwWv..",
    "..WvuttyYtuvwW..",
    "..tuvuuvuutstv..",
    "..usuvvuYyuvut..",
    "..ttvguuvvutus..",
    "..yYuuvtuuvuyt..",
    "..tuvuuvyYvuYu..",
    "..stuvyuvuuvtt..",
    "..wtuuYvugvuuW..",
    "..WwtvuuvutuwW..",
    "..vWutuvsttuWv..",
    "..wvWtustwWtvw..",
    "................",
    "................",
)


def paint_bed_top() -> Image.Image:
    img = blank(LYE_WOOD["c"])
    rect(img, 0, 1, 15, 1, LYE_WOOD["a"])
    rect(img, 1, 1, 1, 14, LYE_WOOD["a"])
    rect(img, 1, 14, 14, 14, LYE_WOOD["b"])
    rect(img, 14, 1, 14, 14, LYE_WOOD["b"])
    dots(img, LYE_WOOD["c"], (5, 1), (6, 1), (10, 1), (4, 14), (9, 14), (10, 14), (1, 5), (1, 9), (14, 7), (14, 11))
    for x in (0, 14):  # end grain of the posts
        for y in (0, 14):
            stamp(img, LYE_WOOD, ("bd", "dc"), x, y)
    stamp(img, COMPOST, BED_TOP, 0, 0)
    return img


# ---------------------------------------------------------------------------
# Bell jar
# ---------------------------------------------------------------------------

def paint_bell_glass() -> Image.Image:
    body, wall, edge = (186, 230, 204, 74), (158, 212, 184, 150), (112, 172, 142, 215)
    light, glint = (230, 252, 240, 190), (250, 255, 252, 235)
    img = blank(body)
    rect(img, 3, 6, 3, 14, wall)
    rect(img, 12, 6, 12, 14, edge)
    rect(img, 11, 7, 11, 13, wall)
    # Window reflection: a long bar and a short one, broken by the glazing bar.
    rect(img, 5, 7, 5, 12, light)
    rect(img, 4, 8, 4, 10, light)
    dots(img, glint, (5, 8), (5, 9), (4, 9))
    dots(img, body, (5, 11))
    dots(img, light, (10, 12), (10, 13), (7, 7), (8, 7))
    # Shoulder, neck and knob.
    rect(img, 4, 4, 11, 4, light)
    rect(img, 4, 5, 11, 5, wall)
    rect(img, 3, 6, 12, 6, light)
    dots(img, edge, (11, 4), (11, 5), (12, 6))
    dots(img, glint, (5, 4), (6, 4))
    rect(img, 7, 3, 8, 3, edge)
    for y, row in ((1, "lwwe"), (2, "wwee")):
        for x, ch in enumerate(row):
            dots(img, {"l": glint, "w": wall, "e": edge}[ch], (6 + x, y))
    # Ground foot, thick and greenish.
    rect(img, 2, 15, 13, 15, (146, 204, 174, 225))
    dots(img, glint, (3, 15), (4, 15), (5, 15))
    dots(img, edge, (12, 15), (13, 15), (9, 15))
    return img


def paint_bell_dish() -> Image.Image:
    img = blank(WARE[2])
    rect(img, 0, 0, 7, 0, WARE[1])
    rect(img, 1, 1, 6, 1, WARE[0])
    # Scorched floor of the dish with a rim of sublimed sulfur.
    stamp(img, {**SULFUR, "x": WARE[5], "X": WARE[6], "o": WARE[4], "p": WARE[3]},
          ("pbabop", "bcxxcb", "axXXxo", "bxXxcb", "ocxccp", "pobaop"), 5, 5)
    # Elevation of the dish: rim and bowl, stem, foot.
    pipe(img, WARE, 5, 10, "101234", 1)
    pipe(img, WARE, 5, 11, "213345", 1)
    dots(img, SULFUR["b"], (6, 10), (9, 10))
    dots(img, SULFUR["c"], (6, 11))
    pipe(img, WARE, 7, 12, "24", 3)
    pipe(img, WARE, 6, 15, "1245", 1)
    return img


# ---------------------------------------------------------------------------
# Sulfur burner: refractory bricks, iron tie band, iron gas outlet on the crown
# ---------------------------------------------------------------------------

def burner_wall() -> Image.Image:
    return brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO)


def tie_band(img: Image.Image, y: int, *bolts: int) -> None:
    rect(img, 0, y, 15, y, IRON[2])
    dots(img, IRON[3], (3, y), (8, y), (13, y))
    for x in bolts:
        dots(img, IRON[0], (x, y))
        dots(img, IRON[5], (x + 1, y))
    tint(img, 0.45, SOOT, (0, y + 1, 15, y + 1))


def yellowed(img: Image.Image, *points: tuple[int, int, float]) -> None:
    px = img.load()
    for x, y, amount in points:
        px[x, y] = mix(px[x, y], SULFUR["a"], amount)


def outlet_side(img: Image.Image) -> None:
    """Crown course in row 2 and the iron collar in rows 0-1, seen from any side."""
    rect(img, 0, 0, 15, 1, BUFF_JOINT_LO)
    rect(img, 0, 2, 15, 2, BUFF_TONES["warm"][1])
    dots(img, BUFF_JOINT, (2, 2), (6, 2), (10, 2), (13, 2))
    pipe(img, IRON, 5, 0, "102234", 1)
    pipe(img, IRON, 5, 1, "213345", 1)


def paint_burner_side() -> Image.Image:
    img = burner_wall()
    outlet_side(img)
    tie_band(img, 4, 1, 13)
    yellowed(img, (5, 2, 0.6), (6, 3, 0.5), (7, 3, 0.7), (8, 3, 0.6), (7, 5, 0.35), (8, 6, 0.4), (9, 3, 0.4), (8, 7, 0.25),
             (1, 6, 0.4), (0, 7, 0.45), (1, 8, 0.4), (0, 9, 0.3), (2, 6, 0.25))
    tint(img, 0.25, SOOT, (0, 15, 15, 15))
    return img


def paint_burner_front(lit: bool) -> Image.Image:
    img = burner_wall()
    outlet_side(img)
    # Arch of bricks on edge over the mouth (columns 3-12, rows 6-12).
    lo = BUFF_JOINT_LO
    for i, x in enumerate(range(2, 14, 2)):
        hi, face, dark = BUFF_TONES[("warm", "red", "dark")[i % 3]]
        rect(img, x, 4, x, 5, hi)
        rect(img, x + 1, 4, x + 1, 5, dark)
        dots(img, face, (x, 5))
    rect(img, 2, 3, 13, 3, lo)
    rect(img, 2, 6, 2, 12, lo)
    rect(img, 13, 6, 13, 12, lo)
    dots(img, BUFF_TONES["red"][2], (3, 6), (12, 6))
    rect(img, 3, 13, 12, 13, IRON[2])  # iron sill
    dots(img, IRON[0], (3, 13), (4, 13), (5, 13))
    rect(img, 3, 14, 12, 14, IRON[5])
    tint(img, 0.42, SOOT, (4, 4, 11, 5))
    tint(img, 0.25, SOOT, (5, 3, 10, 3))
    yellowed(img, (3, 5, 0.6), (4, 4, 0.5), (12, 5, 0.55), (11, 4, 0.45), (1, 7, 0.4), (14, 8, 0.4), (14, 7, 0.3), (1, 6, 0.3))
    if lit:
        glow = (120, 150, 255, 255)
        tint(img, 0.3, glow, (2, 6, 2, 12), (13, 6, 13, 12), (3, 5, 12, 5), (3, 13, 12, 13))
        tint(img, 0.12, glow, (1, 6, 1, 12), (14, 6, 14, 12), (3, 4, 12, 4), (3, 14, 12, 14))
        yellowed(img, (6, 5, 0.5), (7, 5, 0.6), (8, 5, 0.6), (9, 5, 0.5), (6, 13, 0.6), (7, 13, 0.7), (8, 13, 0.7), (9, 13, 0.6))
    return img


def paint_burner_top() -> Image.Image:
    img = burner_wall()
    tint(img, 0.3, SOOT, (0, 0, 15, 15))
    crown = burner_wall()
    img.paste(crown.crop((2, 2, 14, 14)), (2, 2))
    rect(img, 2, 2, 13, 2, BUFF_TONES["warm"][0])
    rect(img, 13, 3, 13, 13, BUFF_TONES["dark"][2])
    rect(img, 2, 13, 13, 13, BUFF_TONES["dark"][2])
    yellowed(img, (4, 5, 0.6), (4, 6, 0.7), (6, 4, 0.6), (7, 4, 0.7), (11, 6, 0.5), (11, 9, 0.6), (8, 11, 0.7), (9, 11, 0.5),
             (3, 7, 0.4), (12, 10, 0.4), (4, 11, 0.5))
    rect(img, 5, 5, 10, 10, IRON[3])
    frame(img, IRON[0], IRON[2], IRON[4], 5, 5, 10, 10)
    rect(img, 6, 6, 9, 9, HOLE)
    dots(img, SULFUR["c"], (6, 9), (9, 6))
    dots(img, IRON[5], (9, 9), (8, 9), (9, 8))
    return img


def paint_burner_hearth(lit: bool) -> Image.Image:
    """Rows 0-6: back wall and cheeks. Rows 8-14: floor, with the sulfur tray in rows 9-13. Row 15: tray edge."""
    img = burner_wall()
    tint(img, 0.62, SOOT, (0, 0, 15, 15))
    tint(img, 0.45, SOOT, (0, 0, 15, 1), (0, 8, 15, 8))
    rect(img, 4, 9, 11, 13, IRON[4])
    frame(img, IRON[2], IRON[3], IRON[5], 4, 9, 11, 13)
    rect(img, 0, 15, 15, 15, IRON[2])
    dots(img, IRON[0], (4, 15), (5, 15))
    dots(img, IRON[4], (9, 15), (10, 15), (11, 15))
    if lit:
        blue = (92, 116, 255, 255)
        for y, amount in enumerate((0.12, 0.2, 0.28, 0.38, 0.46, 0.52, 0.5)):
            tint(img, amount, blue, (1 + (y < 2), y, 14 - (y < 2), y))
        tint(img, 0.3, blue, (0, 8, 15, 14))
        stamp(img, {**SULFUR, "o": (236, 140, 40, 255), "O": (190, 84, 26, 255)},
              ("aobwaO", "owabao", "Oabwbo"), 5, 10)
        yellowed(img, (5, 6, 0.5), (7, 6, 0.6), (8, 6, 0.6), (10, 6, 0.5), (4, 15, 0.4), (7, 15, 0.5))
    else:
        # Spent tray: cinder and a yellow crust that crept up the rim.
        stamp(img, {**SULFUR, "x": (52, 44, 42, 255), "X": (38, 33, 34, 255), "r": (120, 62, 44, 255)},
              ("cbxxrc", "xXrxXb", "bxXxcb"), 5, 10)
        dots(img, SULFUR["b"], (4, 10), (11, 12), (8, 13))
    return img


FLAME = pal(a=(58, 58, 196), b=(84, 104, 246), c=(136, 166, 255), d=(214, 230, 255), y=(255, 236, 150))
BURNER_FLAME = art(
    ".....c......b...",
    ".b..cb...c..cb..",
    ".cb.bdc.bcb.bc.b",
    "bdc.cdbabdcbcdab",
    "bddbcydcbdyccddb",
    "acydbdyacdydbcya",
    *["................"] * 10,
)


# ---------------------------------------------------------------------------
# Lead chamber: lead sheets hung in a timber frame
# ---------------------------------------------------------------------------

def lead_sheeting(seed: str, seams: tuple[int, ...] = ()) -> Image.Image:
    """Soft, dented sheet with wiped solder seams running down it."""
    img = blank(LEAD[3])
    grain(img, LEAD, seed, 0.28)
    for x in seams:
        rect(img, x, 0, x, 15, LEAD[1])
        rect(img, x + 1, 0, x + 1, 15, LEAD[2])
        rect(img, (x + 2) % 16, 0, (x + 2) % 16, 15, LEAD[4])
        for y in (2, 7, 12):
            dots(img, LEAD[0], (x, y), (x + 1, (y + 1) % 16))
    return img


def timber_frame(img: Image.Image) -> None:
    for y in (0, 14):
        rect(img, 0, y, 15, y, TIMBER[0])
        rect(img, 0, y + 1, 15, y + 1, TIMBER[2])
        dots(img, TIMBER[1], (4, y), (5, y), (9, y), (12, y))
        dots(img, TIMBER[3], (3, y + 1), (7, y + 1), (8, y + 1), (12, y + 1))
    for x in (0, 14):
        rect(img, x, 0, x, 15, TIMBER[0])
        rect(img, x + 1, 0, x + 1, 15, TIMBER[2])
        dots(img, TIMBER[1], (x, 3), (x, 4), (x, 8), (x, 12))
        dots(img, TIMBER[3], (x + 1, 5), (x + 1, 6), (x + 1, 11))
        for y in (0, 14):  # pegged joints
            dots(img, TIMBER[4], (x + 1, y + 1))
            dots(img, TIMBER[1], (x + 1, y))
    # Shadow the frame casts on the sheet.
    tint(img, 0.35, LEAD[6], (2, 2, 13, 2), (2, 3, 2, 13))


def paint_chamber_side() -> Image.Image:
    img = lead_sheeting("chamber_side", (3, 11))
    rect(img, 4, 11, 4, 13, LEAD[4])
    timber_frame(img)
    socket(img, LEAD, 5, 10)
    tint(img, 0.35, LEAD[6], (6, 11, 11, 11), (11, 6, 11, 11))
    return img


def paint_chamber_front() -> Image.Image:
    img = lead_sheeting("chamber_front", (3, 11))
    timber_frame(img)
    # Sight glass, stained brown by the fume.
    rect(img, 5, 4, 10, 8, LEAD[2])
    frame(img, LEAD[0], LEAD[2], LEAD[5], 5, 4, 10, 8)
    stamp(img, pal(a=(178, 168, 134), b=(136, 112, 78), c=(100, 76, 54), d=(66, 50, 42), w=(236, 246, 236)),
          ("wabc", "abcd", "bcdd"), 6, 5)
    tint(img, 0.35, LEAD[6], (6, 9, 11, 9), (11, 5, 11, 9))
    # Draw-off spout and what has dripped from it.
    stamp(img, {str(i): c for i, c in enumerate(LEAD)}, ("02", "35"), 7, 11)
    dots(img, HOLE, (8, 12))
    dots(img, CRUST["W"], (7, 13))
    dots(img, CRUST["v"], (8, 13), (9, 13))
    return img


def paint_chamber_top() -> Image.Image:
    img = lead_sheeting("chamber_top", (3, 11))
    rect(img, 3, 4, 12, 4, LEAD[1])
    rect(img, 3, 5, 12, 5, LEAD[4])
    timber_frame(img)
    socket(img, LEAD, 5, 10)
    dots(img, LEAD[5], (3, 13), (8, 13), (9, 13))
    return img


# ---------------------------------------------------------------------------
# Glover tower: acid brick foot, square lead shaft, flint packing, acid tank on top
# ---------------------------------------------------------------------------

FLINTS = pal(_0=(18, 18, 22), _1=(150, 156, 168), _2=(98, 104, 118), _3=(64, 68, 80), _4=(40, 42, 52), t=(176, 160, 128))


def tower_shaft(seed: str) -> Image.Image:
    img = lead_sheeting(seed)
    rect(img, 2, 3, 2, 12, LEAD[1])
    rect(img, 3, 3, 3, 12, LEAD[2])
    rect(img, 13, 3, 13, 12, LEAD[5])
    rect(img, 12, 3, 12, 12, LEAD[4])
    # Foot of dark acid bricks.
    blue = pal(a=(150, 104, 96), b=(118, 76, 74), c=(88, 54, 58), j=(48, 34, 36))
    stamp(img, blue, ("aaabjaaaabjaaaab", "bbbcjbbbbcjbbbbc", "jaabjjaabbjjaabj"), 0, 13)
    # Collar and tank wall.
    rect(img, 0, 2, 15, 2, LEAD[1])
    rect(img, 0, 3, 15, 3, LEAD[4])
    studs(img, LEAD, (3, 2), (6, 2), (9, 2), (12, 2))
    dots(img, LEAD[5], (4, 2), (7, 2), (10, 2), (13, 2))
    pipe(img, LEAD, 2, 0, "012222233345", 1)
    pipe(img, LEAD, 2, 1, "123333333445", 1)
    tint(img, 0.4, LEAD[6], (2, 4, 13, 4))
    return img


def streaks(img: Image.Image, color: RGBA, amount: float, *runs: tuple[int, int, int]) -> None:
    """Acid runs down a wall: (column, first row, length), fading out."""
    px = img.load()
    for x, y, n in runs:
        for i in range(n):
            px[x, y + i] = mix(px[x, y + i], color, amount * (1 - i / (n + 1)))


def paint_glover_side() -> Image.Image:
    img = tower_shaft("glover")
    streaks(img, (44, 40, 44, 255), 0.75, (4, 4, 6), (5, 4, 3), (11, 4, 8), (10, 4, 4), (8, 10, 3))
    stubs(img, LEAD, (0, 2), (14, 2))
    socket(img, LEAD)
    return img


def paint_glover_front() -> Image.Image:
    img = tower_shaft("glover_front")
    streaks(img, (44, 40, 44, 255), 0.75, (3, 4, 7), (12, 4, 8), (4, 4, 4), (11, 4, 3), (6, 11, 2), (9, 11, 2))
    stubs(img, LEAD, (0, 2), (14, 2))
    # Opening in the lead shell: broken flints with acid trickling over them.
    rect(img, 5, 5, 10, 10, FLINTS["0"])
    for x, y, lines in ((5, 5, ("12", "33")), (7, 5, ("1t2", "234", ".4.")), (9, 7, ("12", "34")), (5, 7, ("122", "t34")),
                        (7, 8, ("12", "23", "44")), (5, 9, ("12", "34")), (9, 9, ("t2", "34")), (10, 5, ("2", "4"))):
        stamp(img, FLINTS, lines, x, y)
    rect(img, 4, 4, 11, 4, LEAD[5])
    rect(img, 4, 5, 4, 10, LEAD[5])
    rect(img, 4, 11, 11, 11, LEAD[0])
    rect(img, 11, 5, 11, 10, LEAD[1])
    return img


def paint_glover_top() -> Image.Image:
    img = blank(LEAD[3])
    # Brick foot and collar show around the tank.
    rect(img, 0, 0, 15, 15, LEAD[4])
    frame(img, LEAD[1], LEAD[2], LEAD[4], 1, 1, 14, 14)
    rect(img, 2, 2, 13, 13, LEAD[1])
    frame(img, LEAD[0], LEAD[1], LEAD[3], 2, 2, 13, 13)
    # Acid lies in the tank; it drips through the holes onto the packing.
    acid = pal(a=(138, 122, 76), b=(108, 92, 58), c=(78, 66, 46), d=(52, 44, 36), w=(222, 214, 170))
    rect(img, 3, 3, 12, 12, acid["b"])
    rect(img, 3, 3, 12, 3, acid["d"])
    rect(img, 3, 4, 3, 12, acid["c"])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10), (8, 11), (11, 8), (4, 8), (7, 4)):
        dots(img, acid["d"], (x, y))
        dots(img, acid["a"], (x + 1, y))
    dots(img, acid["w"], (5, 7), (6, 7), (9, 10), (10, 7), (4, 11))
    dots(img, acid["a"], (6, 6), (9, 9), (11, 11), (8, 5), (6, 11))
    stamp(img, {"0": LEAD[0], "2": LEAD[2], "x": HOLE, "5": LEAD[5]}, ("02", "x5"), 7, 7)
    rect(img, 0, 6, 0, 9, LEAD[2])
    rect(img, 15, 6, 15, 9, LEAD[2])
    return img


# ---------------------------------------------------------------------------
# Gay-Lussac tower: slim round lead shaft in iron hoops, a gauge glass in front
# ---------------------------------------------------------------------------

NITROUS = (214, 196, 122, 255)
ROUND5 = "1012233445"
ROUND6 = "210122334456"


def paint_gay_lussac_side(front: bool) -> Image.Image:
    img = blank(LEAD[4])
    pipe(img, LEAD, 3, 2, ROUND5, 12)
    grain(img, LEAD, f"gay{front}", 0.16, (4, 2, 11, 13))
    streaks(img, NITROUS, 0.7, (5, 6, 4), (6, 3, 2), (10, 6, 3), (9, 11, 3), (4, 11, 2), (11, 3, 2), (6, 11, 3))
    tint(img, 0.35, LEAD[6], (3, 6, 12, 6), (3, 11, 12, 11))
    for y in (5, 10):
        pipe(img, IRON, 2, y, ROUND6, 1)
        dots(img, IRON[0], (3, y), (8, y), (12, y))
    # Tray, domed cap and vent.
    pipe(img, LEAD, 2, 14, "011222233344", 1)
    pipe(img, LEAD, 2, 15, "233333344455", 1)
    pipe(img, LEAD, 5, 1, "012345", 1)
    pipe(img, LEAD, 6, 0, "0235", 1)
    stubs(img, LEAD, (0, 3), (13, 3))
    if front:
        rect(img, 6, 4, 9, 11, LEAD[4])  # shadow behind the glass
        rect(img, 6, 4, 6, 11, LEAD[2])
        for y in (4, 6, 8, 10):  # painted scale
            dots(img, WHITE, (10, y))
            dots(img, CRUST["v"], (11, y))
        for y in (3, 12):  # stoneware fittings
            pipe(img, WARE, 6, y, "0124", 1)
        rect(img, 6, 13, 9, 13, WARE[4])
    else:
        socket(img, LEAD)
    return img


def paint_gay_lussac_top() -> Image.Image:
    img = blank(LEAD[3])
    frame(img, LEAD[0], LEAD[1], LEAD[4], 2, 2, 13, 13)
    rect(img, 6, 0, 9, 3, WARE[1])
    rect(img, 9, 0, 9, 3, WARE[3])
    annulus(img, 5, 6.7, IRON, 2)
    annulus(img, 3.6, 5.4, LEAD, 2)
    annulus(img, 0, 3.6, LEAD, 1)
    rect(img, 0, 6, 1, 9, LEAD[2])
    rect(img, 14, 6, 15, 9, LEAD[2])
    rect(img, 6, 14, 9, 15, LEAD[2])
    stamp(img, {"0": LEAD[0], "2": LEAD[2], "x": HOLE, "5": LEAD[5], "3": LEAD[3]}, ("0023", "0xx3", "2xx5", "3355"), 6, 6)
    return img


def paint_gauge_glass() -> Image.Image:
    """Cutout: columns 0-1 face the viewer, 2-3 the other sides. The top half is clear, amber acid stands below."""
    img = blank()
    glass, shade = (226, 250, 238, 255), (150, 204, 176, 255)
    stamp(img, {"w": WHITE, "g": glass, "d": shade, "l": (250, 226, 140, 255), "a": (232, 188, 82, 255), "b": (198, 148, 52, 255),
                "c": (150, 104, 38, 255)}, (
        "wdgd", "g.g.", "w.d.", "g.g.", "lagb", "wbab", "abac", "abbc"), 0, 4)
    return img


# ---------------------------------------------------------------------------
# Contact converter: riveted iron shell on legs, three bolted flanges, catalyst drawer and manhole
# ---------------------------------------------------------------------------

TEMPER = pal(s=(196, 158, 84), p=(132, 82, 120), b=(72, 88, 150))
SHELL6 = "211122334455"
SHELL7 = "21111222233344"


def paint_converter_side(front: bool) -> Image.Image:
    img = blank(IRON[4])
    pipe(img, IRON, 2, 3, SHELL6, 10)
    grain(img, IRON, f"converter{front}", 0.14, (3, 3, 12, 12))
    # Heat colours above the fire: straw, purple, then blue nearest the flame.
    for y, tone, amount in ((8, "s", 0.22), (9, "s", 0.42), (10, "p", 0.45), (11, "b", 0.5)):
        tint(img, amount, TEMPER[tone], (2, y, 13, y))
    for y in (3, 7, 12):
        pipe(img, IRON, 1, y, SHELL7, 1)
        dots(img, IRON[0], (3, y), (7, y))
        dots(img, IRON[1], (11, y))
    tint(img, 0.35, IRON[6], (2, 4, 13, 4), (2, 8, 13, 8))
    pipe(img, IRON, 4, 2, "11222334", 1)
    pipe(img, IRON, 5, 1, "112334", 1)
    pipe(img, IRON, 6, 0, "0235", 1)
    # Legs, scorched black.
    for x in (3, 11):
        pipe(img, IRON, x, 13, "35", 3)
        dots(img, IRON[6], (x, 13), (x + 1, 13))
    rect(img, 5, 13, 10, 15, IRON[5])
    stubs(img, IRON, (0, 2), (14, 2))
    if front:
        look = {str(i): c for i, c in enumerate(IRON)} | {
            "x": HOLE, "Y": (250, 224, 134, 255), "G": (216, 178, 80, 255), "g": (150, 112, 44, 255), "r": (92, 82, 64, 255),
            "o": (158, 146, 118, 255)}
        # Catalyst drawer with a brass pull.
        stamp(img, look, ("011112", "1YGGg4", "244445"), 5, 4)
        # Manhole: round plate on four dogs, a mica peephole in the middle.
        stamp(img, look, ("5011.5", "012334", "13orx4", "533455"), 5, 8)
        dots(img, look["0"], (5, 8), (10, 8))
        dots(img, look["2"], (9, 8))
    else:
        socket(img, IRON)
    return img


def paint_converter_top() -> Image.Image:
    img = blank(IRON[4])
    annulus(img, 0, 7.6, IRON, 2)
    disc(img, 8, 8, 6.2, lambda dx, dy, d: IRON[4] if d > 5.4 else None)
    annulus(img, 0, 5.4, IRON, 3)
    for i in range(8):
        a = math.pi / 8 + i * math.pi / 4
        x, y = math.floor(8 + 6.7 * math.cos(a)), math.floor(8 + 6.7 * math.sin(a))
        dots(img, IRON[0], (x, y))
    rect(img, 4, 4, 11, 11, IRON[3])
    frame(img, IRON[1], IRON[2], IRON[5], 4, 4, 11, 11)
    frame(img, IRON[1], IRON[2], IRON[4], 5, 5, 10, 10)
    rect(img, 0, 6, 1, 9, IRON[2])
    rect(img, 14, 6, 15, 9, IRON[2])
    rect(img, 6, 14, 9, 15, IRON[2])
    rect(img, 6, 6, 9, 9, IRON[2])
    frame(img, IRON[0], IRON[1], IRON[4], 6, 6, 9, 9)
    rect(img, 7, 7, 8, 8, HOLE)
    return img


# ---------------------------------------------------------------------------
# Carbonating tower: stoneware rings with cooling ribs, white soda crusts
# ---------------------------------------------------------------------------

def paint_carbonating_side(front: bool) -> Image.Image:
    img = blank(WARE[4])
    pipe(img, WARE, 3, 0, "1011223344", 14)
    grain(img, WARE, f"carbonating{front}", 0.2, (4, 2, 11, 13))
    pipe(img, WARE, 3, 0, "0001112233", 1)  # lip
    tint(img, 0.3, WARE[6], (3, 2, 12, 2), (3, 4, 12, 4), (3, 8, 12, 8), (3, 12, 12, 12))
    for y in (3, 7, 11):
        pipe(img, WARE, 2, y, "110012233445", 1)
    # Bicarbonate creeps out of the joints and hangs from the ribs.
    for x, y, lines in ((4, 3, ("wWwv", ".Wv.", ".v..")), (9, 3, ("Wwv", ".v.")), (3, 7, ("Ww.", ".v.")), (10, 7, ("wWv", "Wv.", "v..")),
                        (4, 11, ("wWwW", "WvW.", "v...")), (10, 11, ("Ww", ".v")), (5, 0, ("Ww.wv",))):
        stamp(img, CRUST, lines, x, y)
    # Plinth of paving tiles.
    rect(img, 0, 14, 15, 14, WARE[3])
    rect(img, 0, 15, 15, 15, WARE[5])
    dots(img, WARE[5], (1, 14), (6, 14), (11, 14))
    dots(img, WARE[1], (2, 14), (7, 14), (12, 14))
    stubs(img, WARE, (0, 3), (13, 3))
    if front:
        # Scraping door on an iron strap, and the trough under it.
        rect(img, 5, 8, 10, 10, OAK["b"])
        frame(img, OAK["a"], OAK["b"], OAK["e"], 5, 8, 10, 10)
        rect(img, 5, 9, 10, 9, IRON[2])
        dots(img, IRON[0], (5, 9), (8, 9))
        dots(img, IRON[5], (10, 9), (9, 9))
        pipe(img, WARE, 5, 12, "011223", 1)
        pipe(img, WARE, 5, 13, "233345", 1)
        dots(img, CRUST["w"], (6, 12), (7, 12), (9, 12))
        dots(img, CRUST["W"], (7, 13), (10, 12))
    else:
        socket(img, WARE)
    return img


def paint_carbonating_top() -> Image.Image:
    img = blank(WARE[3])
    rect(img, 1, 1, 14, 14, WARE[3])
    frame(img, WARE[2], WARE[3], WARE[5], 1, 1, 14, 14)
    annulus(img, 4, 7, WARE, 2)
    rect(img, 3, 3, 12, 12, WARE[1])
    frame(img, WARE[0], WARE[1], WARE[3], 3, 3, 12, 12)
    # Perforated tray in the mouth of the tower, damp, with soda crust along the wall.
    rect(img, 4, 4, 11, 11, WARE[4])
    rect(img, 4, 4, 11, 4, WARE[6])
    rect(img, 4, 5, 4, 11, WARE[5])
    for x, y in ((6, 6), (9, 6), (6, 9), (9, 9)):
        dots(img, HOLE, (x, y))
        dots(img, WARE[3], (x + 1, y + 1))
    dots(img, CRUST["w"], (4, 7), (4, 8), (5, 11), (11, 5), (11, 9), (11, 10), (8, 11))
    dots(img, CRUST["W"], (5, 8), (4, 10), (10, 5), (10, 10), (9, 11), (11, 8))
    dots(img, CRUST["v"], (7, 11), (5, 10), (10, 11), (11, 6))
    rect(img, 0, 6, 1, 9, WARE[2])
    rect(img, 14, 6, 15, 9, WARE[2])
    rect(img, 6, 14, 9, 15, WARE[2])
    # The trough, rows 0-2, dusted with what the scraper left.
    rect(img, 5, 0, 10, 2, WARE[4])
    frame(img, WARE[0], WARE[1], WARE[3], 5, 0, 10, 3)
    dots(img, CRUST["w"], (6, 1), (9, 2))
    dots(img, CRUST["v"], (7, 2), (9, 1))
    return img


# ---------------------------------------------------------------------------
# Bleach chamber: tarred boards, lead roof, white dust round the door
# ---------------------------------------------------------------------------

TARRED = {**DARK_OAK}


def bleach_wall(seed: str) -> Image.Image:
    img = boards(TARRED, seed, vertical=True, seams=(3, 6, 9, 12))
    for x in (0, 14):
        rect(img, x, 4, x, 13, OAK["b"])
        rect(img, x + 1, 4, x + 1, 13, OAK["d"])
        dots(img, OAK["c"], (x, 7), (x, 8), (x, 11))
    tint(img, 0.45, SOOT, (2, 4, 13, 4), (2, 4, 2, 13))
    # Sill.
    rect(img, 0, 14, 15, 14, OAK["b"])
    rect(img, 0, 15, 15, 15, OAK["e"])
    dots(img, OAK["a"], (1, 14), (2, 14), (6, 14), (7, 14), (12, 14))
    dots(img, OAK["d"], (4, 14), (9, 14), (10, 14))
    # Lead roof: eaves in row 3, steps in rows 2 and 1.
    for y, tone in ((0, 4), (1, 1), (2, 2), (3, 2)):
        rect(img, 0, y, 15, y, LEAD[tone])
    dots(img, LEAD[0], (2, 3), (7, 3), (12, 3), (5, 2), (10, 2), (7, 1))
    dots(img, LEAD[5], (3, 3), (8, 3), (13, 3), (6, 2), (11, 2), (8, 1))
    return img


def paint_bleach_side() -> Image.Image:
    img = bleach_wall("bleach_side")
    socket(img, LEAD, 5, 10)
    dots(img, CRUST["W"], (5, 11), (7, 11), (9, 11), (3, 13), (4, 13), (8, 13), (11, 13))
    dots(img, CRUST["v"], (6, 11), (10, 12), (8, 12), (12, 13), (7, 13))
    return img


def paint_bleach_front() -> Image.Image:
    img = bleach_wall("bleach_front")
    door = boards(PALE_OAK, "bleach_door", vertical=True, seams=(6, 9))
    img.paste(door.crop((4, 5, 12, 14)), (4, 5))
    frame(img, LEAD[1], LEAD[2], LEAD[4], 4, 5, 11, 13)
    for y in (7, 11):  # strap hinges
        rect(img, 4, y, 9, y, IRON[4])
        dots(img, IRON[1], (4, y), (7, y))
        dots(img, IRON[5], (5, y + 1), (6, y + 1), (8, y + 1))
    stamp(img, {str(i): c for i, c in enumerate(IRON)}, ("0", "3"), 10, 9)
    # Bleaching powder sifts out along the bottom of the door and lies on the sill.
    dots(img, CRUST["w"], (5, 13), (6, 13), (8, 13), (9, 13), (6, 12), (3, 13), (12, 13), (5, 14), (6, 14), (9, 14))
    dots(img, CRUST["W"], (7, 13), (10, 13), (9, 12), (4, 14), (7, 14), (8, 14), (11, 14), (12, 12), (3, 12))
    dots(img, CRUST["v"], (5, 12), (10, 12), (3, 14), (12, 14))
    return img


def paint_bleach_top() -> Image.Image:
    img = lead_sheeting("bleach_top")
    # Sheets overlap downhill from the ridge; rolls run down the slope.
    for y, tone in ((0, 4), (3, 1), (5, 5), (6, 0), (9, 4), (10, 2), (12, 5), (13, 2), (15, 5)):
        rect(img, 0, y, 15, y, LEAD[tone])
    for x in (4, 10):
        rect(img, x, 0, x, 15, LEAD[1])
        rect(img, x + 1, 0, x + 1, 15, LEAD[5])
        dots(img, LEAD[0], (x, 1), (x, 6), (x, 7), (x, 11))
    dots(img, CRUST["v"], (6, 1), (7, 0), (8, 0), (13, 14), (2, 14))
    return img


# ---------------------------------------------------------------------------
# Lead evaporating pan
# ---------------------------------------------------------------------------

def paint_pan_side() -> Image.Image:
    img = blank(IRON[4])
    grain(img, IRON, "pan_bars", 0.3)
    # Rolled rim, wall blackened by the fire below, iron bearer.
    rect(img, 0, 11, 15, 11, LEAD[1])
    dots(img, LEAD[0], (1, 11), (2, 11), (3, 11), (8, 11), (9, 11))
    dots(img, LEAD[3], (5, 11), (12, 11), (13, 11), (15, 11))
    rect(img, 0, 12, 15, 12, LEAD[3])
    rect(img, 0, 13, 15, 13, LEAD[3])
    rect(img, 0, 14, 15, 14, LEAD[4])
    dots(img, LEAD[2], (2, 12), (3, 12), (9, 12), (10, 13), (6, 13))
    streaks(img, CRUST["w"], 0.85, (4, 11, 3), (7, 11, 2), (11, 11, 4), (12, 11, 2), (1, 12, 2))
    tint(img, 0.5, SOOT, (0, 14, 15, 14))
    tint(img, 0.25, SOOT, (0, 13, 15, 13))
    rect(img, 0, 15, 15, 15, IRON[4])
    dots(img, IRON[2], (1, 15), (2, 15), (6, 15), (11, 15), (12, 15))
    return img


def paint_pan_top() -> Image.Image:
    img = lead_sheeting("pan_top")
    frame(img, LEAD[0], LEAD[1], LEAD[2], 0, 0, 15, 15)
    frame(img, LEAD[2], LEAD[2], LEAD[1], 1, 1, 14, 14)
    rect(img, 2, 2, 13, 2, LEAD[5])
    rect(img, 2, 3, 2, 13, LEAD[5])
    # Tide marks of lead sulfate where the acid dried back, a damp middle.
    px = img.load()
    for y in range(3, 14):
        for x in range(3, 14):
            d = max(abs(x - 8), abs(y - 8)) + 0.4 * min(abs(x - 8), abs(y - 8)) + (0.7 if (x * 3 + y * 5) % 7 < 2 else 0)
            if d < 3.6:
                px[x, y] = LEAD[5 if (x * 5 + y * 3) % 11 < 2 else 4]
            elif d < 4.7:
                px[x, y] = CRUST["W" if (x + 2 * y) % 5 else "v"]
            elif 6.2 < d < 6.9:
                px[x, y] = mix(px[x, y], CRUST["w"], 0.55)
    dots(img, LEAD[1], (6, 6), (7, 6), (6, 7))
    dots(img, CRUST["w"], (3, 12), (12, 4), (11, 12), (4, 5))
    dots(img, LEAD[0], (4, 0), (5, 0), (0, 6), (0, 7))
    return img


# ---------------------------------------------------------------------------
# Rotary cement kiln: drum with its axis front to back
# ---------------------------------------------------------------------------

DUST = pal(_1=(206, 204, 198), _2=(176, 174, 169))
MEAL = pal(_1=(246, 234, 210), _2=(226, 210, 180), _3=(196, 178, 148))
OXIDE = (150, 84, 58, 255)       # red lead paint and rust on the drum shell
DRUM_PROFILE = "2111223345"      # rows 3-12
TYRE_PROFILE = "101112233445"    # rows 2-13
GEAR_PROFILE = "1110111222333445"  # rows 0-15


def kiln_gear_edge(img: Image.Image) -> None:
    """The girth gear seen from the front or back: it shows beyond the hood in the outer columns."""
    for y in range(16):
        for x in range(16):
            dots(img, IRON[2 if x + y < 13 else 3 if x + y < 19 else 4], (x, y))


def paint_kiln_front() -> Image.Image:
    img = blank()
    kiln_gear_edge(img)
    rect(img, 2, 2, 13, 13, IRON[3])
    frame(img, IRON[1], IRON[2], IRON[4], 2, 2, 13, 13)
    for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
        dots(img, IRON[0], (x, y))
    # Iron ring around the mouth (rows and columns 4 and 11), brick lining, black bore.
    for y in range(3, 13):
        for x in range(3, 13):
            d = math.hypot(x - 7.5, y - 7.5)
            lean = -(x - 7.5) - (y - 7.5)
            if 4.1 < d <= 5.3:
                dots(img, IRON[0 if lean > 4 else 1 if lean > 0 else 2 if lean > -4 else 4], (x, y))
            elif 2.4 < d <= 4.1:
                odd = int((math.degrees(math.atan2(y - 7.5, x - 7.5)) + 360) // 45) % 2
                dots(img, FIREBRICK[str((1 if lean > 2 else 2 if lean > -2 else 3) + odd)], (x, y))
            elif d <= 2.4:
                dots(img, (16, 13, 14, 255) if lean > -2 else (44, 32, 28, 255), (x, y))
    tint(img, 0.35, SOOT, (5, 2, 10, 2), (6, 3, 9, 3))
    # Clinker dust on the lip.
    dots(img, pal(a=(98, 108, 98))["a"], (6, 12), (8, 12), (9, 13), (7, 13))
    dots(img, DUST["2"], (7, 12), (6, 13))
    rect(img, 2, 15, 4, 15, IRON[4])
    rect(img, 11, 15, 13, 15, IRON[4])
    return img


def paint_kiln_side() -> Image.Image:
    """Columns run from the hood (left) to the drive coupling (right)."""
    img = blank(IRON[5])
    pipe(img, IRON, 2, 3, DRUM_PROFILE, 13, lying=True)
    tint(img, 0.42, OXIDE, (2, 3, 14, 12))
    for y in (4, 7, 10):  # riveted ring seams
        dots(img, IRON[0 if y < 9 else 2], (4, y), (13, y))
    for x in (11,):  # riding tyre, polished where the rollers run
        pipe(img, IRON, x, 2, TYRE_PROFILE, 2, lying=True)
        for y in range(2, 14):
            step = int(TYRE_PROFILE[y - 2])
            dots(img, IRON[max(0, step - 1)], (x, y))
            if 3 <= y <= 12:
                tint(img, 0.35, SOOT, (x + 2, y, x + 2, y))
    for y, step in enumerate(GEAR_PROFILE):  # girth gear
        tooth = y % 3 != 2
        dots(img, IRON[max(0, int(step) - 1) if tooth else min(6, int(step) + 2)], (7, y))
        dots(img, IRON[int(step) if tooth else min(6, int(step) + 2)], (8, y))
        if 3 <= y <= 12:
            tint(img, 0.35, SOOT, (9, y, 9, y))
    # Hood: an angle-iron edge in front of the plate.
    rect(img, 0, 2, 0, 13, IRON[1])
    rect(img, 1, 2, 1, 13, IRON[3])
    dots(img, IRON[0], (1, 4), (1, 8), (1, 12))
    # Rollers and bed beam.
    stamp(img, {str(i): c for i, c in enumerate(IRON)}, ("12", "35"), 11, 12)
    rect(img, 1, 14, 14, 14, IRON[2])
    rect(img, 1, 15, 14, 15, IRON[4])
    dots(img, IRON[1], (2, 14), (5, 14), (6, 14), (13, 14))
    dots(img, DUST["2"], (2, 13), (9, 14), (10, 14), (1, 14))
    # Meal hopper (rows 0-3, columns 12-15) and the coupling.
    pipe(img, IRON, 12, 0, "1123", 4)
    rect(img, 12, 0, 15, 0, IRON[0])
    dots(img, MEAL["1"], (13, 0), (14, 0))
    dots(img, MEAL["2"], (13, 1), (14, 2))
    pipe(img, IRON, 15, 6, "1235", 1, lying=True)
    return img


def paint_kiln_top() -> Image.Image:
    img = blank(IRON[5])
    across = "4322112334"
    pipe(img, IRON, 3, 2, across, 13)
    tint(img, 0.42, OXIDE, (3, 2, 12, 14))
    for y in (4, 10):
        dots(img, IRON[0], *((x, y) for x in (5, 7, 9)))
    pipe(img, IRON, 2, 11, "432111112344", 2)
    for x in range(16):
        tooth = x % 3 != 2
        step = (4, 3, 2, 2, 1, 1, 1, 1, 1, 1, 1, 2, 2, 3, 3, 4)[x]
        dots(img, IRON[step if tooth else step + 2], (x, 7), (x, 8))
    tint(img, 0.35, SOOT, (3, 9, 12, 9))
    # Hood from above, sooty over the mouth.
    rect(img, 2, 0, 13, 0, IRON[1])
    rect(img, 2, 1, 13, 1, IRON[3])
    dots(img, IRON[0], (3, 0), (12, 0))
    tint(img, 0.4, SOOT, (5, 0, 10, 1))
    # Bed beams under the drum.
    rect(img, 2, 14, 2, 15, IRON[4])
    rect(img, 13, 14, 13, 15, IRON[4])
    # Open hopper with meal dust in the corners.
    rect(img, 5, 12, 10, 15, IRON[1])
    rect(img, 10, 12, 10, 15, IRON[3])
    rect(img, 6, 13, 9, 14, IRON[6])
    dots(img, MEAL["3"], (6, 14), (9, 14))
    dots(img, MEAL["2"], (9, 13))
    for x, y, tone in ((5, 4, "1"), (8, 5, "2"), (6, 9, "2"), (9, 10, "1"), (4, 10, "2"), (7, 2, "2"), (8, 3, "1"), (10, 5, "2")):
        dots(img, DUST[tone], (x, y))
    return img


def paint_kiln_back() -> Image.Image:
    img = blank()
    kiln_gear_edge(img)
    # End plate of the drum with its bolt circle, tyre rim around it.
    rect(img, 2, 2, 13, 13, IRON[4])
    disc(img, 8, 8, 6.6, lambda dx, dy, d: IRON[1 if -dx - dy > 4 else 2 if -dx - dy > -4 else 4] if d > 5.6 else IRON[5])
    annulus(img, 0, 5.2, IRON, 3)
    for i in range(8):
        a = math.pi / 8 + i * math.pi / 4
        dots(img, IRON[0], (math.floor(8 + 4.1 * math.cos(a)), math.floor(8 + 4.1 * math.sin(a))))
    rect(img, 6, 6, 9, 9, IRON[2])
    frame(img, IRON[0], IRON[1], IRON[4], 6, 6, 9, 9)
    dots(img, IRON[5], (7, 8), (8, 8), (7, 7), (8, 7))
    # Hopper and bed.
    pipe(img, IRON, 5, 0, "112234", 4)
    rect(img, 5, 0, 10, 0, IRON[0])
    dots(img, MEAL["1"], (6, 0), (7, 0), (8, 0))
    dots(img, MEAL["2"], (9, 0), (7, 1), (8, 2))
    for x in (2, 11):
        rect(img, x, 12, x + 2, 12, IRON[2])
        rect(img, x, 13, x + 2, 13, IRON[4])
        rect(img, x, 14, x + 2, 14, IRON[2])
        rect(img, x, 15, x + 2, 15, IRON[4])
    return img


def paint_formwork_top() -> Image.Image:
    """The shuttering from above: board edges on two sides, struts wedged between them."""
    img = boards(PALE_OAK, "formwork_top", vertical=True, seams=(3, 8, 13))
    tint(img, 0.3, PALE_OAK["f"], (0, 2, 15, 13))
    for y in (0, 14):
        rect(img, 0, y, 15, y, PALE_OAK["a"])
        rect(img, 0, y + 1, 15, y + 1, PALE_OAK["d"])
        dots(img, PALE_OAK["c"], (3, y), (4, y), (11, y))
        dots(img, PALE_OAK["e"], (6, y + 1), (12, y + 1))
    for x in (2, 11):
        rect(img, x, 2, x, 13, PALE_OAK["a"])
        rect(img, x + 1, 2, x + 1, 13, PALE_OAK["b"])
        rect(img, x + 2, 2, x + 2, 13, PALE_OAK["e"])
        for y in (1, 14):
            dots(img, SHELL["L"], (x, y))
            dots(img, SHELL["J"], (x + 1, y))
    cement = pal(_1=(190, 190, 186), _2=(162, 162, 159), _3=(130, 129, 126))
    for x, y, lines in ((5, 3, (".11.", "1122", ".2..")), (8, 9, ("12.", "1221", ".23.")), (0, 10, ("1", "2")), (14, 5, ("12", ".2"))):
        stamp(img, cement, lines, x, y)
    return img


# ---------------------------------------------------------------------------
# Items
# ---------------------------------------------------------------------------

EARTH = {"k": K, **pal(_1=(164, 144, 122), _2=(134, 115, 95), _3=(104, 88, 72), _4=(76, 63, 52), _5=(52, 42, 36),
                       w=(252, 253, 252), W=(212, 216, 218))}
NITRE_DIRT = art(
    "................",
    "................",
    "................",
    "......w.........",
    ".....wW1w.......",
    "....112Ww12.....",
    "....12312233....",
    "...w1342wW34....",
    "..1Ww1231w23....",
    "..123w123423w...",
    ".112wW12334wW4..",
    ".1233w23345W344.",
    ".233423wW234345.",
    ".334453w3344455.",
    ".44554455445555.",
    "................",
)
NITRE = {"k": K, **pal(w=(255, 255, 255), _1=(232, 240, 250), _2=(198, 212, 232), _3=(154, 172, 200), _4=(112, 130, 162))}
NEEDLE_UP = ("..1.", "..w1", ".w12", ".w12", ".112", "w123", "w123", "1123", "123.", "123.")
NEEDLE_RIGHT = (".......11", ".....ww12", "...ww1123", ".ww11223.", "w112233..", "1223.....")
NEEDLE_LEFT = ("11.......", "1ww......", "2111w....", ".3211ww..", "..332111w", "....33221", "......334")
NEEDLE_SMALL = (".w1", "w12", "112", "123")

CAKE = {"k": K, **pal(w=(250, 249, 244), _1=(226, 225, 218), _2=(200, 199, 193), _3=(170, 170, 167), _4=(136, 137, 138),
                      _5=(104, 106, 110), y=(214, 204, 166))}
SALT_CAKE = art(
    "................",
    "................",
    ".......w1w......",
    ".....w1111112...",
    "...w11y11211112.",
    "..w111111111123.",
    ".w1211111y1.33..",
    ".1111211111.w1..",
    ".21111111112.12.",
    ".42211121122.234",
    ".533221222.w1234",
    ".454332234.12334",
    "..45443344.3444.",
    "...455444455....",
    ".....55555......",
    "................",
)

MIXED = {"k": K, **pal(w=(252, 252, 250), W=(214, 218, 222), v=(170, 176, 184), a=(212, 200, 172), b=(180, 166, 138),
                       c=(140, 126, 102), x=(38, 36, 40), X=(66, 63, 68), z=(22, 21, 24))}
ASH_CHARGE = art(
    "................",
    "................",
    "................",
    "......xX........",
    ".....xXwW.......",
    "....ab.WWvx.....",
    "...aabbxvxXx....",
    "...abbcxXaabx...",
    "..xbccwWxabbc...",
    ".xXxxwwWvxbccxx.",
    ".wWxXxWvvxxxwWx.",
    ".WWvabxxxXxwwWv.",
    "xXxaabbxwWxWWvvx",
    "zxxabbcxWvvxxxXz",
    ".zzxxzzxxzzxxzz.",
    "................",
)

CINDER = {"k": K, **pal(_1=(150, 148, 152), _2=(104, 102, 108), _3=(74, 72, 79), _4=(50, 48, 55), _5=(34, 32, 38), x=(14, 13, 17),
                        y=(188, 176, 104), w=(214, 214, 212))}
BLACK_ASH = art(
    "................",
    "................",
    "......1122......",
    "....112x2233....",
    "...12w23x3344...",
    "..122333x3y44...",
    ".112x3x3334434..",
    ".12xx33344x445..",
    ".2233y33xx4455..",
    ".233334x44445x5.",
    ".33x33444w45x55.",
    ".344x34445x4555.",
    "..4444x44555x5..",
    "...5545555x55...",
    ".....555555.....",
    "................",
)

SODA = {"k": K, **pal(w=(255, 255, 255), _1=(242, 243, 242), _2=(222, 225, 226), _3=(192, 197, 201), _4=(158, 164, 170))}
SODA_ASH = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......w1.......",
    "......w111......",
    ".....w1112......",
    "....w1111222....",
    "...w111112222...",
    "..w11111212223..",
    "..1111112222333.",
    ".w1121111222333.",
    ".11111222223334.",
    ".22333333344444.",
    "................",
)

LYE = {"k": K, **pal(w=(255, 255, 255), _1=(238, 244, 246), _2=(212, 224, 230), _3=(174, 192, 204), _4=(132, 154, 172))}
PELLET = (".112.", "1w122", "11223", "12234", ".334.")
PELLET_SMALL = (".12.", "1w23", "1234", ".34.")

BLEACH = {"k": K, **pal(w=(255, 255, 250), _1=(240, 246, 226), _2=(218, 228, 198), _3=(188, 202, 164), _4=(150, 166, 128),
                        t=(200, 158, 100), T=(158, 114, 68), U=(116, 78, 46), i=(150, 153, 160), I=(88, 90, 98))}
BLEACHING_POWDER = art(
    "................",
    "................",
    ".......w1.......",
    ".....w1112......",
    "....w1111223....",
    "...w1121112233..",
    "..w11111221233..",
    ".TT1112211223TU.",
    ".tTTTTTTTTTTTUU.",
    ".itttTttTTtTUUI.",
    ".IiiiiiiiiIIIII.",
    ".tttTtttTTtTTUU.",
    "..tttTttTTTTUU..",
    "..iiiiiiiIIIII..",
    "...tttTtTTTUU...",
    "................",
)

GAUZE = {"k": K, **pal(w=(255, 255, 255), _1=(226, 230, 238), _2=(184, 190, 202), _3=(138, 145, 160), _4=(94, 100, 116),
                       d=(58, 62, 76))}


def paint_platinum_net() -> Image.Image:
    """Fine wire gauze, a square with one corner folded over; the meshes are open."""
    img = blank()
    px = img.load()
    for y in range(2, 15):
        for x in range(1, 15):
            if x - y > 6 or (x in (1, 14) and y in (2, 14)):
                continue
            warp, weft = x % 2 == 1, y % 2 == 0
            if warp and weft:
                px[x, y] = GAUZE["w" if (x + y) % 4 == 1 else "1"]
            elif warp or weft:
                px[x, y] = GAUZE["2" if x + y < 17 else "3"]
    # Selvedge.
    for y in range(2, 15):
        px[1, y] = GAUZE["1"]
        px[14, y] = GAUZE["4"] if y > 7 else px[14, y]
    for x in range(1, 15):
        px[x, 14] = GAUZE["4"]
        if x <= 8:
            px[x, 2] = GAUZE["1"]
    # The folded corner lies over the net: denser, and in its own shadow.
    for i in range(6):
        for x in range(9, 9 + i + 1):
            y = 2 + i
            px[x, y + 1] = GAUZE["1" if (x + y) % 2 else "2"]
        px[8 + i, 2 + i] = GAUZE["w"]
        px[8, 3 + i] = GAUZE["d"] if i else GAUZE["3"]
    for x in range(9, 15):
        px[x, 9] = GAUZE["d"]
    edge = {(x, y) for y in range(16) for x in range(16) if px[x, y][3]}
    for x, y in sorted(edge):
        for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
            outside = 0 <= nx < 16 and 0 <= ny < 16 and (nx in (0, 15) or ny in (1, 15) or nx - ny > 6)
            if outside and px[nx, ny][3] == 0:
                px[nx, ny] = K
    return img


VANADIUM = {"k": K, **pal(x=(224, 142, 60), w=(255, 214, 140), _1=(240, 166, 78), _2=(210, 124, 46), _3=(166, 86, 32), _4=(116, 54, 26), _5=(78, 36, 20))}
# Extruded rods: the cut end is the light oval.
ROD_UP = (".ww.", "wwww", "2ww3", "1234", "1234", "1234", ".34.")
ROD_LYING = (".w1111..", "wwx2222.", "wwx33334", "wwx44445", ".w4555..")
ROD_TURNED = ("..1111w.", ".2222xww", "33333xww", "44444xww", "..5555w.")

# Converter slag with vanadium: near-black spinel lump, bronze glints. The same lump ground, mixed with soda, and fired brick-brown.
SPINEL = {"k": K, **pal(w=(206, 172, 116), _1=(122, 112, 108), _2=(86, 78, 78), _3=(60, 53, 56), _4=(41, 36, 41), _5=(27, 23, 29), o=(17, 14, 19))}
VANADIUM_SLAG = art(
    "................",
    "................",
    "......1122......",
    "....11w22233....",
    "...112223o334...",
    "..1w2233333w44..",
    "..122o33w33444..",
    ".11223333334o45.",
    ".2233w33o334445.",
    ".223333333w4455.",
    ".33o333w4444o55.",
    ".3333o444445555.",
    "..344444w44555..",
    "...4445445555...",
    ".....555555.....",
    "................",
)
HEAP = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......11.......",
    "......1w12......",
    ".....112223.....",
    "....11222323....",
    "...1w12232334...",
    "..112223233344..",
    "..122w22333w344.",
    ".11222323334344.",
    ".22323333444455.",
    ".33444445555555.",
    "................",
)
SPINEL_MIX = {**SPINEL, **pal(w=(250, 250, 246), _1=(222, 222, 218), _2=(120, 112, 112), _3=(74, 66, 70), _4=(150, 148, 146), _5=(40, 34, 40))}
ROASTED = {"k": K, **pal(w=(240, 206, 122), _1=(198, 128, 84), _2=(164, 92, 60), _3=(128, 66, 46), _4=(94, 46, 36), _5=(64, 31, 28), o=(44, 21, 21))}


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_items() -> dict[str, Image.Image]:
    return {
        "nitre_dirt": item(EARTH, NITRE_DIRT),
        "saltpeter": pieces((NITRE, NEEDLE_UP, 7, 1), (NITRE, NEEDLE_LEFT, 1, 4), (NITRE, NEEDLE_RIGHT, 6, 6),
                            (NITRE, NEEDLE_SMALL, 2, 10), (NITRE, NEEDLE_LEFT, 5, 8)),
        "salt_cake": item(CAKE, SALT_CAKE),
        "black_ash_charge": item(MIXED, ASH_CHARGE),
        "black_ash": item(CINDER, BLACK_ASH),
        "soda_ash": item(SODA, SODA_ASH),
        "caustic_soda": pieces((LYE, PELLET_SMALL, 8, 1), (LYE, PELLET, 3, 3), (LYE, PELLET, 9, 5), (LYE, PELLET_SMALL, 1, 9),
                               (LYE, PELLET, 5, 9), (LYE, PELLET_SMALL, 11, 11)),
        "bleaching_powder": item(BLEACH, BLEACHING_POWDER),
        "platinum_net": paint_platinum_net(),
        "vanadium_catalyst": pieces((VANADIUM, ROD_UP, 8, 1), (VANADIUM, ROD_LYING, 1, 4), (VANADIUM, ROD_TURNED, 7, 6),
                                    (VANADIUM, ROD_UP, 2, 8), (VANADIUM, ROD_LYING, 6, 10)),
        "vanadium_slag": item(SPINEL, VANADIUM_SLAG),
        "ground_vanadium_slag": item(SPINEL, HEAP),
        "vanadium_charge": item(SPINEL_MIX, HEAP),
        "roasted_vanadium_slag": item(ROASTED, VANADIUM_SLAG),
    }


def build_blocks() -> dict[str, Image.Image]:
    return {
        "nitre_bed_side": paint_bed_side(),
        "nitre_bed_top": paint_bed_top(),
        "bell_jar_glass": paint_bell_glass(),
        "bell_jar_dish": paint_bell_dish(),
        "sulfur_burner_front": paint_burner_front(False),
        "sulfur_burner_front_lit": paint_burner_front(True),
        "sulfur_burner_side": paint_burner_side(),
        "sulfur_burner_top": paint_burner_top(),
        "sulfur_burner_hearth": paint_burner_hearth(False),
        "sulfur_burner_hearth_lit": paint_burner_hearth(True),
        "sulfur_burner_flame": paint(FLAME, BURNER_FLAME),
        "lead_chamber_front": paint_chamber_front(),
        "lead_chamber_side": paint_chamber_side(),
        "lead_chamber_top": paint_chamber_top(),
        "glover_tower_front": paint_glover_front(),
        "glover_tower_side": paint_glover_side(),
        "glover_tower_top": paint_glover_top(),
        "gay_lussac_tower_front": paint_gay_lussac_side(True),
        "gay_lussac_tower_side": paint_gay_lussac_side(False),
        "gay_lussac_tower_top": paint_gay_lussac_top(),
        "gay_lussac_tower_glass": paint_gauge_glass(),
        "contact_converter_front": paint_converter_side(True),
        "contact_converter_side": paint_converter_side(False),
        "contact_converter_top": paint_converter_top(),
        "carbonating_tower_front": paint_carbonating_side(True),
        "carbonating_tower_side": paint_carbonating_side(False),
        "carbonating_tower_top": paint_carbonating_top(),
        "bleach_chamber_front": paint_bleach_front(),
        "bleach_chamber_side": paint_bleach_side(),
        "bleach_chamber_top": paint_bleach_top(),
        "lead_evaporating_pan_side": paint_pan_side(),
        "lead_evaporating_pan_top": paint_pan_top(),
        "cement_kiln_front": paint_kiln_front(),
        "cement_kiln_side": paint_kiln_side(),
        "cement_kiln_top": paint_kiln_top(),
        "cement_kiln_back": paint_kiln_back(),
        "formwork_top": paint_formwork_top(),
    }


SEE_THROUGH = {"bell_jar_glass", "gay_lussac_tower_glass", "sulfur_burner_flame"}


def main() -> None:
    items, blocks = build_items(), build_blocks()
    for name, img in {**items, **blocks}.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{name}: {img.size} {img.mode}")
    for name, img in blocks.items():
        if name not in SEE_THROUGH and img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, blocks)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    for suffix, group in (("", blocks), ("_items", items)):
        path = PREVIEW / f"atlas_upgrade_chem{suffix}.png"
        save(atlas(list(group.items())), path)
        print(f"wrote {len(group)} textures; atlas {path.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

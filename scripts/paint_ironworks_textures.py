#!/usr/bin/env python3
"""Paint the 16x16 textures of the ironworks module (M4a).

Run:  python scripts/paint_ironworks_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and labelled
preview sheets at scripts/_texture_inspect/atlas_ironworks*.png.
The sprites are the ones listed in scripts/texture_requests/ironworks.md.

Same conventions as the other paint scripts, whose palettes, brick bonds and
map helpers are reused. The block textures here are the faces of the masonry
furnace parts; their models cut the painted mouths into the block
(scripts/ironworks_models.py). The machines are built from the surfaces of
paint_upgrade_fire_textures.py.
- row 0 of a top texture touches the front face, and its columns run the other
  way round (front column c meets top column 15 - c);
- the side texture is also the back, and mirrored between left and right, so it
  shows nothing that belongs to one end only.
"""

from __future__ import annotations

import math
from collections.abc import Callable
from random import Random

from PIL import Image

from paint_forge_group_textures import IRON, diagonal, item, outline
from paint_lime_group_textures import (
    BRICK_ITEM, BUFF_TONES, FIREBRICK, FIRECLAY, IRON as PLATE, WHITE_JOINT, WHITE_JOINT_LO,
    brickwork, disc, dots, mix, rect, runs, with_specks,
)
from paint_m2_textures import (
    BRICK_TONES, COPPER, FIRE, SPLIT_WOOD, Palette, art, atlas, over, pal, stamp,
)
from paint_metals_group_textures import PIG_IRON, POWDER_HEAP, SOOT
from paint_power_group_textures import BRASS as GILT, CAST_IRON, OAK
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, WOOD, paint, save

RGBA = tuple[int, int, int, int]
Tones = dict[str, tuple[RGBA, RGBA, RGBA]]

# ---------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------

# Frames and beds: the cast iron of the power module, lifted a step so it stands clear of the recesses.
CAST = {key: mix(tone, (255, 255, 255, 255), 0.12) for key, tone in CAST_IRON.items()}
STEEL = pal(S=(240, 246, 252), T=(198, 208, 222), U=(154, 165, 185), V=(110, 120, 141), W=(70, 78, 97), X=(38, 42, 54))

# Machine maps: wrought iron 0-7, steel S-X, cast iron H L M D J, oak a-f, copper p-t with glint P,
# brass Y G g x, red paint R n, abrasive A B C, dark recess k, hole K, outline z.
MACH: Palette = {
    **PLATE, **STEEL, **CAST, **OAK,
    "P": (255, 208, 168, 255), "p": COPPER["h"], "q": COPPER["l"], "r": COPPER["m"], "s": COPPER["d"], "t": (62, 33, 22, 255),
    "Y": GILT["B"], "G": GILT["G"], "g": GILT["g"], "x": GILT["q"],
    "R": (196, 52, 32, 255), "n": (126, 28, 22, 255),
    "A": (184, 180, 170, 255), "B": (152, 148, 140, 255), "C": (120, 116, 110, 255),
    "k": (27, 26, 31, 255), "K": (12, 11, 14, 255), "z": (46, 40, 40, 255),
}
HOT = {**FIRE, "W": (255, 252, 226, 255), "q": (96, 26, 16, 255)}

SILICA_TONES: Tones = {
    "red": ((250, 243, 214, 255), (238, 227, 190, 255), (218, 204, 162, 255)),
    "dark": ((240, 229, 194, 255), (226, 212, 171, 255), (204, 188, 145, 255)),
    "warm": ((255, 250, 228, 255), (245, 236, 204, 255), (226, 213, 173, 255)),
}
SILICA_JOINT, SILICA_JOINT_LO = (190, 173, 130, 255), (172, 155, 114, 255)
SILICA_GRAIN = (212, 190, 140, 255)
DOLOMITE_TONES: Tones = {
    "red": ((230, 228, 222, 255), (206, 204, 198, 255), (180, 177, 171, 255)),
    "dark": ((212, 209, 202, 255), (188, 185, 178, 255), (162, 158, 152, 255)),
    "warm": ((242, 241, 237, 255), (220, 218, 213, 255), (194, 191, 186, 255)),
}
TAR, TAR_LO = (52, 45, 43, 255), (38, 32, 32, 255)
MOLDING_SAND = pal(_0=(120, 102, 86), _1=(98, 83, 71), _2=(80, 68, 59), _3=(64, 54, 48), _4=(49, 41, 38), _5=(34, 28, 28))

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def tube_h(img: Image.Image, palette: Palette, x0: int, x1: int, y: int, profile: str) -> None:
    """Lying cylinder: one palette key per row, starting at row y."""
    for i, key in enumerate(profile):
        rect(img, x0, y + i, x1, y + i, palette[key])


def tube_v(img: Image.Image, palette: Palette, x: int, y0: int, y1: int, profile: str) -> None:
    """Upright cylinder: one palette key per column, starting at column x."""
    for i, key in enumerate(profile):
        rect(img, x + i, y0, x + i, y1, palette[key])


def ring(img: Image.Image, cx: float, cy: float, radii: tuple[float, ...], tones: tuple[tuple[RGBA, RGBA, RGBA], ...]) -> None:
    """Nested discs, outermost first; each has a (lit, plain, shaded) triple for the top-left light."""
    def shade(dx: float, dy: float, d: float) -> RGBA:
        lean = (dx + dy) / (d or 1)
        look = tones[max(i for i, r in enumerate(radii) if d <= r)]
        return look[0] if lean < -0.75 else look[2] if lean > 0.75 else look[1]

    disc(img, cx, cy, radii[0], shade)


def trio(palette: Palette, keys: str) -> tuple[RGBA, RGBA, RGBA]:
    return palette[keys[0]], palette[keys[1]], palette[keys[2]]


def shadow(img: Image.Image, amount: float, *boxes: tuple[int, int, int, int], color: RGBA = SOOT) -> None:
    """Blend inclusive boxes towards a dark (or glowing) colour."""
    px = img.load()
    for x0, y0, x1, y1 in boxes:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                px[x, y] = mix(px[x, y], color, amount)


def glow(img: Image.Image, cx: float, cy: float, r: float, amount: float, keep: Callable[[int, int], bool] | None = None) -> None:
    """Orange light falling on what surrounds a fire, fading out at radius r."""
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if d < r and (keep is None or keep(x, y)):
                px[x, y] = mix(px[x, y], FIRE["o"], amount * (1 - d / r))


def heat(img: Image.Image, *boxes: tuple[int, int, int, int]) -> None:
    """Turn ironwork red hot, keeping its light and shade."""
    px = img.load()
    for x0, y0, x1, y1 in boxes:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                t = min(1.0, sum(px[x, y][:3]) / 480)
                px[x, y] = mix(HOT["q"], (232, 104, 48, 255), t * t)


def bolts(img: Image.Image, light: RGBA, dark: RGBA, *points: tuple[int, int]) -> None:
    """Rivet or bolt head: a light pixel with its shadow below."""
    for x, y in points:
        dots(img, light, (x, y))
        dots(img, dark, (x, y + 1))


def hoop(img: Image.Image, y: int, studs: tuple[int, ...] = ()) -> None:
    """Iron band around brickwork on rows y and y + 1, with a shadow below."""
    rect(img, 0, y, 15, y, PLATE["3"])
    rect(img, 0, y + 1, 15, y + 1, PLATE["5"])
    shadow(img, 0.45, (0, y + 2, 15, y + 2))
    for x in studs:
        dots(img, PLATE["0"], (x, y))
        dots(img, PLATE["6"], (x, y + 1))


def buckstay(img: Image.Image, x: int, y0: int = 0, y1: int = 15, studs: tuple[int, ...] = ()) -> None:
    """Upright iron stay on columns x and x + 1, with a shadow to its right."""
    rect(img, x, y0, x, y1, PLATE["2"])
    rect(img, x + 1, y0, x + 1, y1, PLATE["5"])
    shadow(img, 0.35, (x + 2, y0, x + 2, y1))
    for y in studs:
        dots(img, PLATE["0"], (x, y))
        dots(img, PLATE["6"], (x + 1, y), (x, y + 1))


# ---------------------------------------------------------------------------
# Blocks: heaps
# ---------------------------------------------------------------------------

# Bituminous coal: brownish black and dull, one brighter cleat face per lump.
COAL = pal(_1=(84, 80, 80), _2=(58, 55, 56), _3=(42, 40, 41), _4=(29, 27, 29), _0=(15, 14, 16), _5=(108, 104, 106))
COAL_LUMPS = {
    "A": (".1122.", "112223", "122334", "223344", ".3444."),
    "B": ("5512.", "11233", "12334", ".344."),
    "C": (".55112.", "1112223", "1222334", "2233344", ".34444."),
    "D": ("112", "123", "234", ".4."),
    "E": ("12", "24"),
}
COAL_LAYOUT = (("C", 0, 0), ("B", 8, 0), ("D", 13, 2), ("A", 4, 5), ("B", 11, 5), ("D", 0, 6), ("C", 7, 9), ("A", 0, 10),
               ("D", 14, 9), ("B", 12, 12), ("E", 6, 14), ("E", 3, 4), ("E", 9, 4))


def paint_coal_heap(lit: bool) -> Image.Image:
    img = Image.new("RGBA", (16, 16), COAL["0"])
    for lump, x, y in COAL_LAYOUT:
        stamp(img, COAL, COAL_LUMPS[lump], x, y)
    if lit:
        # Fire shows in the gaps between lumps and dies away towards the lump edges.
        px = img.load()
        gaps = [(x, y) for y in range(16) for x in range(16) if px[x, y] == COAL["0"]]
        for x, y in gaps:
            near = sum(((x + dx) % 16, (y + dy) % 16) in gaps for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            px[x, y] = HOT["o" if near >= 3 else "R" if near == 2 else "r"]
        for x, y in gaps:
            for nx, ny in (((x + 1) % 16, y), ((x - 1) % 16, y), (x, (y + 1) % 16)):
                if px[nx, ny] in (COAL["4"], COAL["3"]):
                    px[nx, ny] = (78, 28, 22, 255)
    return img


COKE_HEAP = pal(_1=(206, 208, 213), _2=(166, 169, 177), _3=(128, 131, 140), _4=(92, 95, 104), _5=(64, 66, 74), _0=(34, 34, 40),
                a=(214, 206, 194), b=(180, 172, 160))
COKE_LUMPS = {
    "A": (".1122.", "112533", "152234", "223354", ".3444."),
    "B": (".112.", "11253", "12334", ".344."),
    "C": ("..1122.", "1112523", "1522334", "2235344", ".33444."),
    "D": ("112", "153", "234", ".4."),
}


def paint_coked_heap() -> Image.Image:
    img = Image.new("RGBA", (16, 16), COKE_HEAP["0"])
    for lump, x, y in (("A", 0, 1), ("C", 7, 0), ("D", 13, 4), ("B", 3, 6), ("A", 9, 6), ("D", 0, 7), ("C", 0, 11), ("B", 8, 11),
                       ("D", 13, 10), ("D", 5, 14)):
        stamp(img, COKE_HEAP, COKE_LUMPS[lump], x, y)
    stamp(img, COKE_HEAP, ("ab", "ba"), 6, 4)
    stamp(img, COKE_HEAP, ("bab",), 7, 10)
    stamp(img, COKE_HEAP, ("ba",), 14, 14)
    dots(img, COKE_HEAP["a"], (2, 6), (12, 11), (15, 9), (6, 0))
    return img


# ---------------------------------------------------------------------------
# Blocks: brickwork
# ---------------------------------------------------------------------------

def red_wall() -> Image.Image:
    return brickwork(BRICK_TONES, WHITE_JOINT, WHITE_JOINT_LO)


def buff_wall() -> Image.Image:
    return with_specks(brickwork(BUFF_TONES, WHITE_JOINT, WHITE_JOINT_LO))


def silica_wall() -> Image.Image:
    img = brickwork(SILICA_TONES, SILICA_JOINT, SILICA_JOINT_LO)
    rng = Random("silica")
    px = img.load()
    for _ in range(22):
        x, y = rng.randrange(16), rng.randrange(16)
        if px[x, y] not in (SILICA_JOINT, SILICA_JOINT_LO):
            px[x, y] = SILICA_GRAIN if rng.random() < 0.5 else SILICA_TONES["warm"][0]
    return img


def dolomite_wall() -> Image.Image:
    img = brickwork(DOLOMITE_TONES, TAR, TAR_LO)
    # Tar has crept out of the joints; chalky chips elsewhere.
    shadow(img, 0.45, (3, 2, 4, 2), (9, 6, 9, 6), (13, 8, 14, 8), (6, 12, 6, 12), (1, 10, 1, 10), (11, 14, 12, 14), color=TAR)
    dots(img, DOLOMITE_TONES["dark"][2], (5, 1), (10, 5), (2, 9), (8, 13), (13, 13))
    dots(img, DOLOMITE_TONES["warm"][0], (11, 1), (6, 5), (5, 9), (12, 9), (2, 13))
    return img


def wall_top(tones: Tones, joint: RGBA, order: str = "warm red dark warm red dark red warm") -> Image.Image:
    """Top of a one-brick wall: headers between two rows of stretchers."""
    img = Image.new("RGBA", (16, 16), joint)
    boxes = ((0, 0, 7, 3), (8, 0, 7, 3), (4, 12, 7, 3), (12, 12, 7, 3), (0, 4, 3, 7), (4, 4, 3, 7), (8, 4, 3, 7), (12, 4, 3, 7))
    for (x, y, w, h), tone in zip(boxes, order.split()):
        hi, face, lo = tones[tone]
        rect(img, x, y, x + w - 1, y + h - 1, face)
        rect(img, x, y, x + w - 2, y, hi)
        rect(img, x, y, x, y + h - 2, hi)
        rect(img, x + 1, y + h - 1, x + w - 1, y + h - 1, lo)
    return img


# Voussoirs and jambs of an arch: a/b/c brick shades, j joint, z reveal.
def arch_palette(tones: Tones, joint: RGBA, reveal: RGBA = (46, 34, 31, 255)) -> Palette:
    hi, face, lo = tones["warm"]
    return {"a": hi, "b": face, "c": lo, "d": tones["dark"][2], "j": joint, "z": reveal}


RED_ARCH = arch_palette(BRICK_TONES, WHITE_JOINT_LO)
BUFF_ARCH = arch_palette(BUFF_TONES, WHITE_JOINT_LO)

# ---------------------------------------------------------------------------
# Blocks: coke ovens
# ---------------------------------------------------------------------------

BEEHIVE_ARCH = art(
    "................",
    "....jjjjjjjj....",
    "..jjabjaajabjj..",
    ".jajbcjbbjbcjbj.",
    ".jbjzzzzzzzzjcj.",
    ".jbz........zcj.",
    ".jjz........zjj.",
    ".jaz........zbj.",
    ".jbz........zcj.",
    ".jjz........zjj.",
    ".jaz........zbj.",
    ".jbz........zcj.",
    ".jjz........zjj.",
    ".jaz........zbj.",
    ".jbz........zcj.",
    ".jjz........zjj.",
)
# Two iron leaves with strap hinges and ring handles.
BEEHIVE_DOOR = ("z344643z", "24446345", "11111111", "55565555", "24446345", "24046045", "24446345", "11111111", "55565555",
                "24446345", "55556556")


def paint_beehive_side() -> Image.Image:
    img = red_wall()
    # Tar smoke has licked up the brick between two damp patches.
    shadow(img, 0.24, (2, 0, 4, 2), (3, 4, 4, 5), (9, 0, 12, 1), (10, 2, 11, 6), (14, 9, 15, 10), (6, 12, 8, 13))
    return img


def paint_beehive_top() -> Image.Image:
    img = wall_top(BRICK_TONES, WHITE_JOINT_LO, "red warm warm red dark warm dark red")
    ring(img, 8, 8, (5.9, 5.0, 3.8, 3.0), (
        (RED_ARCH["z"],) * 3, trio(PLATE, "134"), trio(PLATE, "655"), (FIRE["c"], MACH["K"], MACH["K"])))
    shadow(img, 0.30, (6, 0, 9, 1), (3, 13, 6, 13), (13, 5, 14, 8))
    return img


def paint_beehive_front(lit: bool) -> Image.Image:
    img = over(paint_beehive_side(), RED_ARCH, BEEHIVE_ARCH)
    stamp(img, MACH, BEEHIVE_DOOR, 4, 5)
    if lit:
        glow(img, 8, 5, 6.5, 0.5)
        stamp(img, HOT, ("...oOyyOo...", "..RoYWWYORR.", ".RO.oOOoRoR.", ".R...oy...R."), 2, 4)
        stamp(img, HOT, ("O", "y", "O", "O", "y", "O", "O", "O", "O", "o"), 8, 6)
        for y in range(6, 16):
            dots(img, HOT["O" if y < 9 else "o"], (3, y), (12, y))
            dots(img, HOT["R"], (4, y), (11, y))
        dots(img, HOT["y"], (3, 15), (12, 15), (3, 6), (12, 6))
    return img


def paint_byproduct_side() -> Image.Image:
    img = buff_wall()
    buckstay(img, 2, studs=(3, 12))
    buckstay(img, 12, studs=(3, 12))
    return img


BYPRODUCT_DOOR = art(
    "................",
    "...zzzzzzzzzz...",
    "...z11111112z...",
    "...z1zzzzzz5z...",
    "...z12333345z...",
    "..z0111111124z..",
    "..z5555555556z..",
    "...z12444445z...",
    "...z12403445z...",
    "...z12465445z...",
    "..z0111111124z..",
    "..z5555555556z..",
    "...z12333445z...",
    "...z1zzzzzz5z...",
    "...z55555556z...",
    "...zzzzzzzzzz...",
)


def paint_byproduct_front(lit: bool) -> Image.Image:
    img = over(buff_wall(), MACH, BYPRODUCT_DOOR)
    if lit:
        heat(img, (5, 4, 10, 4), (5, 7, 10, 9), (5, 12, 10, 12))
        for y in (3, 13):
            stamp(img, HOT, ("oyWWyo",), 5, y)
        for y in (4, 7, 8, 9, 12):
            dots(img, HOT["O"], (4, y), (11, y))
            dots(img, HOT["R"], (3, y), (12, y))
        stamp(img, HOT, ("OY", "oO"), 7, 8)
    return img


def paint_byproduct_top() -> Image.Image:
    img = wall_top(BUFF_TONES, WHITE_JOINT_LO, "red dark dark warm warm red warm dark")
    ring(img, 8, 8, (6.0, 5.2, 3.2, 2.3), (
        (BUFF_ARCH["z"],) * 3, trio(PLATE, "134"), trio(PLATE, "655"), (MACH["K"],) * 3))
    bolts(img, PLATE["0"], PLATE["6"], (7, 3), (11, 5), (12, 8), (4, 5), (3, 8), (8, 11), (5, 10), (10, 10))
    return img


# ---------------------------------------------------------------------------
# Blocks: blast furnace parts, all set in mortared firebrick
# ---------------------------------------------------------------------------

def paint_hearth_side() -> Image.Image:
    img = buff_wall()
    hoop(img, 1, (3, 8, 13))
    hoop(img, 12, (3, 8, 13))
    return img


def paint_hearth_front(lit: bool) -> Image.Image:
    img = paint_hearth_side()
    hole = (HOT["Y"], HOT["W"], HOT["y"]) if lit else (MACH["K"], MACH["K"], FIRE["c"])
    ring(img, 8, 7.5, (4.0, 3.2, 1.9), ((BUFF_ARCH["z"],) * 3, trio(PLATE, "134"), hole))
    if lit:
        glow(img, 8, 7.5, 7.5, 0.8, lambda x, y: math.hypot(x - 7.5, y - 7) > 4 and 3 < y < 12)
        dots(img, HOT["W"], (7, 7), (8, 7), (7, 6), (8, 6))
    return img


def paint_hearth_top() -> Image.Image:
    img = wall_top(BUFF_TONES, WHITE_JOINT_LO, "dark red red warm red warm dark red")
    rect(img, 0, 0, 15, 0, PLATE["3"])
    rect(img, 0, 15, 15, 15, PLATE["5"])
    rect(img, 0, 0, 0, 15, PLATE["3"])
    rect(img, 15, 0, 15, 15, PLATE["5"])
    # Shallow crucible, glazed with old slag.
    ring(img, 8, 8, (5.8, 4.9, 3.6), (
        (BUFF_ARCH["z"],) * 3, (FIREBRICK["3"], FIREBRICK["4"], FIREBRICK["2"]), ((40, 34, 32, 255), (58, 50, 46, 255), (76, 66, 58, 255))))
    dots(img, (106, 120, 104, 255), (6, 7), (9, 9), (8, 10))
    dots(img, (138, 98, 62, 255), (7, 9), (10, 7))
    return img


def paint_cramped_side(rows: tuple[int, ...]) -> Image.Image:
    """Firebrick held to its neighbours by iron cramps let into the face."""
    img = buff_wall()
    for y in rows:
        for x in (0, 12):
            rect(img, x, y, x + 3, y, PLATE["3"])
            rect(img, x, y + 1, x + 3, y + 1, PLATE["6"])
        dots(img, PLATE["1"], (3, y), (12, y))
    return img


def paint_tuyere_front(lit: bool) -> Image.Image:
    img = paint_cramped_side((9,))
    rim = trio({"z": BUFF_ARCH["z"]}, "zzz")
    bore = (HOT["O"], HOT["Y"], HOT["W"]) if lit else (MACH["K"], MACH["K"], FIRE["c"])
    ring(img, 8, 8, (6.0, 5.1, 3.9, 3.0, 2.1), (rim, trio(MACH, "Pqr"), trio(MACH, "rss"), trio(MACH, "pqr"), bore))
    if lit:
        glow(img, 8, 8, 5.4, 0.45, lambda x, y: math.hypot(x - 7.5, y - 7.5) > 2.1)
        dots(img, HOT["W"], (7, 7), (8, 7), (7, 8), (8, 8))
    return img


def paint_tuyere_top() -> Image.Image:
    """The copper pipe lies in a channel from the front to the back of the wall."""
    img = wall_top(BUFF_TONES, WHITE_JOINT_LO)
    rect(img, 4, 0, 11, 15, BUFF_ARCH["z"])
    tube_v(img, MACH, 5, 0, 15, "rpqqrs")
    for y in (3, 11):
        tube_v(img, MACH, 4, y, y, "rpPpqqrs")
        tube_v(img, MACH, 4, y + 1, y + 1, "ssrrrsst")
    return img


CLAY_PLUG = {**BUFF_ARCH, "p": FIRECLAY["2"], "q": FIRECLAY["3"], "P": FIRECLAY["4"], "m": FIRECLAY["1"], "n": (112, 98, 82, 255),
             "o": (84, 72, 62, 255)}
TAP_ARCH = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "...jjjjjjjjjj...",
    "..jjabjaajabjj..",
    ".jajbcjbbjbcjbj.",
    ".jbjzzzzzzzzjcj.",
    ".jjzPppppqpPzjj.",
    ".jazppqnnqqqzbj.",
    ".jbzpqnmpoqqzcj.",
    ".jjzpqnpqoqqzjj.",
    ".jazpqqooqqPzbj.",
    ".jbzqqpqqqPPzcj.",
)


def paint_tap_front(lit: bool) -> Image.Image:
    img = over(paint_cramped_side((2,)), CLAY_PLUG, TAP_ARCH)
    if lit:
        glow(img, 8, 13, 7.5, 0.5)
        stamp(img, HOT, ("..RoooooR...", ".RoOyyyyOoR.", ".oOyYWWYyOo.", ".oyYWWWWYyo.", ".OYWWWWWWYO.", "oYWWWWWWWWYo"), 2, 10)
    return img


NOTCH = art(
    "................",
    "................",
    "................",
    "................",
    "....zzzzzzzz....",
    "....z111112z....",
    "....z1KKKK5z....",
    "....z1KKKK5z....",
    "....z1KKKK5z....",
    "....z1KKKK5z....",
    "....z345556z....",
    "....zvuuvwwz....",
    "......uvw.......",
    "......vuw.......",
    ".......vw.......",
    ".......w........",
)
SLAG_TEARS = {**MACH, **pal(u=(132, 146, 124), v=(100, 114, 96), w=(68, 80, 68))}


def paint_notch_front(lit: bool) -> Image.Image:
    img = over(paint_cramped_side((2,)), SLAG_TEARS, NOTCH)
    dots(img, FIRE["c"], (8, 9), (9, 9), (9, 8))
    if lit:
        glow(img, 8, 9, 8.0, 0.6, lambda x, y: not (4 <= x <= 11 and 4 <= y <= 11))
        stamp(img, HOT, ("OyyO", "yWWy", "yWWy", "yYWy", "OyYO", "oyYo", "oOyO", ".OyO", ".oyo", ".oOo"), 6, 6)
    return img


def paint_wall_part_top(order: str) -> Image.Image:
    img = wall_top(BUFF_TONES, WHITE_JOINT_LO, order)
    dots(img, (156, 106, 58, 255), (3, 1), (13, 2), (5, 6), (9, 9), (1, 8), (14, 13), (6, 13))
    # Iron cramp across the joint with the next block.
    rect(img, 6, 7, 9, 7, PLATE["3"])
    rect(img, 6, 8, 9, 8, PLATE["6"])
    dots(img, PLATE["0"], (6, 7), (9, 7))
    return img


def paint_stove_grille(img: Image.Image, lit: bool) -> None:
    """Three by three flues of chequer brick, seen between upright iron bars."""
    rect(img, 2, 2, 13, 13, BUFF_ARCH["z"])
    rect(img, 3, 3, 12, 12, PLATE["5"])
    rect(img, 3, 3, 12, 3, PLATE["1"])
    rect(img, 3, 3, 3, 12, PLATE["2"])
    for row in range(3):
        for col in range(3):
            x, y = 4 + 3 * col, 4 + 3 * row
            if lit:
                rect(img, x, y, x + 1, y + 1, HOT["y" if row else "O"])
                dots(img, HOT["Y" if row == 2 else "y"], (x, y + 1), (x + 1, y + 1))
            else:
                rect(img, x, y, x + 1, y + 1, MACH["K"])
                dots(img, (44, 34, 30, 255), (x + 1, y + 1))
            if row < 2:
                rect(img, x, y + 2, x + 1, y + 2, HOT["R"] if lit else FIREBRICK["2"])
            if col < 2:
                rect(img, x + 2, 4, x + 2, 11, PLATE["2"])
    if lit:
        glow(img, 8, 9, 8.0, 0.35, lambda x, y: not 3 < x < 12 or not 3 < y < 12)


def paint_stove_side() -> Image.Image:
    img = buff_wall()
    for x in (3, 11):
        buckstay(img, x, studs=(5, 9))
    return img


def paint_stove_front(lit: bool) -> Image.Image:
    img = buff_wall()
    paint_stove_grille(img, lit)
    return img


def paint_stove_top() -> Image.Image:
    img = wall_top(BUFF_TONES, WHITE_JOINT_LO, "warm dark red warm dark red red warm")
    paint_stove_grille(img, False)
    return img


# ---------------------------------------------------------------------------
# Blocks: casting bed
# ---------------------------------------------------------------------------

def paint_sand(seed: str) -> Image.Image:
    rng = Random(seed)
    return paint(MOLDING_SAND, tuple(runs(rng, "2", "1334", 0.55, 3) for _ in range(16)))


def paint_sand_side() -> Image.Image:
    img = paint_sand("sand_side")
    rect(img, 0, 0, 15, 0, MOLDING_SAND["0"])
    dots(img, MOLDING_SAND["1"], (3, 0), (4, 0), (10, 0), (13, 0))
    # Tamped layers.
    for y, key in ((5, "4"), (10, "4"), (15, "5")):
        rect(img, 0, y, 15, y, MOLDING_SAND[key])
        dots(img, MOLDING_SAND["3"], (2 + y % 4, y), (8, y), (13 - y % 3, y))
    dots(img, MOLDING_SAND["0"], (2, 7), (12, 3), (9, 12), (5, 13), (14, 8))
    return img


def paint_sand_top() -> Image.Image:
    img = paint_sand("sand_top")
    s = MOLDING_SAND
    for y in range(13):
        rect(img, 4, y, 11, y, s["4"])
        dots(img, s["5"], (4, y), (5, y))
        dots(img, s["1"], (12, y))
        dots(img, s["3"], (11, y), (10, y))
    rect(img, 4, 12, 11, 12, s["3"])
    rect(img, 4, 13, 12, 13, s["0"])
    dots(img, s["0"], (12, 1), (12, 2), (12, 6), (12, 9), (12, 10))
    dots(img, s["3"], (7, 3), (8, 3), (7, 7), (9, 9), (6, 10))
    dots(img, s["0"], (1, 2), (14, 5), (2, 9), (14, 11), (7, 15), (2, 14))
    # Vent holes pricked beside the trough.
    dots(img, s["5"], (2, 4), (2, 11), (14, 2), (14, 8))
    return img


# ---------------------------------------------------------------------------
# Blocks: steel furnaces
# ---------------------------------------------------------------------------

PUDDLING_DOOR = art(
    "................",
    "................",
    "................",
    ".zzzzzzzzzzzzzz.",
    ".z111111111112z.",
    ".z1zzzzzzzzzz5z.",
    ".z1z22232333z5z.",
    ".z1z23333345z5z.",
    ".z1z03333305z5z.",
    ".z1z233KK345z5z.",
    ".z1z344KK455z5z.",
    ".z1zzzzzzzzzz5z.",
    "z01111111111124z",
    "z45555555555556z",
    ".zzzzzzzzzzzzzz.",
    "................",
)


def paint_puddling_side() -> Image.Image:
    img = red_wall()
    hoop(img, 12)
    buckstay(img, 3, studs=(2, 8))
    buckstay(img, 11, studs=(2, 8))
    return img


def paint_puddling_front(lit: bool) -> Image.Image:
    img = over(red_wall(), MACH, PUDDLING_DOOR)
    if lit:
        heat(img, (4, 6, 11, 10))
        stamp(img, HOT, (".oOyyyyOo.", "O........O", "O........O", "O........O", "y...WW...y", "y..OWWO..y", "OYWWWWWWYO"), 3, 5)
        glow(img, 8, 9, 8.0, 0.35, lambda x, y: y < 5 or y > 11 or x < 3 or x > 12)
    return img


def paint_puddling_top() -> Image.Image:
    """Low arched roof of headers, tied across by two iron rods."""
    img = wall_top(BRICK_TONES, WHITE_JOINT_LO, "dark warm red dark red warm red dark")
    shadow(img, 0.22, (0, 5, 15, 6), (5, 7, 10, 8))
    for y in (3, 11):
        rect(img, 0, y, 15, y, PLATE["2"])
        rect(img, 0, y + 1, 15, y + 1, PLATE["6"])
        for x in (1, 13):
            stamp(img, PLATE, ("01", "05"), x, y - 1)
            dots(img, PLATE["6"], (x, y + 1), (x + 1, y + 1))
    return img


CRUCIBLE_LID = art(
    "................",
    ".....zzzzzz.....",
    "...zz111222zz...",
    "..z111aabb224z..",
    "..z1aaaaabbb4z..",
    ".z11aabbbbbc45z.",
    ".z1aabb11bbcc5z.",
    ".z1aab1zz2bcc5z.",
    ".z2abb1zz5bcc5z.",
    ".z2abbz55zbcc5z.",
    ".z2bbbbzzbccc6z.",
    "..z3bbbbbccc5z..",
    "..z44bcccc556z..",
    "...zz455566zz...",
    ".....zzzzzz.....",
    "................",
)
ASH_DOOR = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "..zzzzzzzzzzzz..",
    "..z0111111112z..",
    "..z1333333345z..",
    "..z13KKKKKK45z..",
    "..z1333333300z..",
    "..z13KKKKKK05z..",
    "..z1444444445z..",
    "..z4555555556z..",
    "..zzzzzzzzzzzz..",
)


def paint_crucible_side() -> Image.Image:
    img = buff_wall()
    hoop(img, 3, (2, 8, 13))
    return img


def paint_crucible_front(lit: bool) -> Image.Image:
    img = over(paint_crucible_side(), MACH, ASH_DOOR)
    if lit:
        heat(img, (4, 9, 11, 13))
        stamp(img, HOT, ("OyYYyO",), 5, 10)
        stamp(img, HOT, ("yYWWYy",), 5, 12)
        for x in (4, 11):
            dots(img, HOT["o"], (x, 10), (x, 12))
        rect(img, 3, 15, 12, 15, HOT["R"])
        rect(img, 5, 15, 10, 15, HOT["O"])
        glow(img, 8, 15, 8.0, 0.3, lambda x, y: x < 2 or x > 13 or y < 7)
    return img


OPEN_HEARTH_DOORS = art(
    "................",
    "................",
    "................",
    "1111111111111112",
    "5555555555555556",
    "1zzzz1zzzz1zzzz2",
    "2122521225212255",
    "21ab521ab521ab55",
    "21KK521KK521KK55",
    "21bb521bb521bb55",
    "2455524555245555",
    "2zzzz2zzzz2zzzz5",
    "0111111111111112",
    "5555555555555556",
    "................",
    "................",
)


def paint_open_hearth_side() -> Image.Image:
    img = silica_wall()
    for x in (3, 11):
        buckstay(img, x)
    for y in (3, 12):
        rect(img, 0, y, 15, y, PLATE["1"])
        rect(img, 0, y + 1, 15, y + 1, PLATE["5"])
    bolts(img, PLATE["0"], PLATE["7"], *((x, y) for x in (3, 11) for y in (3, 12)))
    return img


def paint_open_hearth_front(lit: bool) -> Image.Image:
    look = {**MACH, "a": SILICA_TONES["warm"][1], "b": SILICA_TONES["dark"][1]}
    img = over(silica_wall(), look, OPEN_HEARTH_DOORS)
    if lit:
        for x in (1, 6, 11):
            heat(img, (x, 6, x + 3, 6), (x, 7, x, 9), (x + 3, 7, x + 3, 9), (x, 10, x + 3, 10))
            stamp(img, HOT, ("OYYO",), x, 5)
            stamp(img, HOT, ("OWYO",), x, 8)
            stamp(img, HOT, ("yWWy",), x, 11)
        glow(img, 8, 8, 11.0, 0.22, lambda x, y: y < 3 or y > 13)
    return img


def paint_open_hearth_top() -> Image.Image:
    """Sprung roof: ribs of silica brick across the bath, tied by iron rods."""
    img = silica_wall().transpose(Image.Transpose.TRANSPOSE)
    for y in (0, 14):
        rect(img, 0, y, 15, y, PLATE["2"])
        rect(img, 0, y + 1, 15, y + 1, PLATE["5"])
    rect(img, 0, 7, 15, 7, PLATE["2"])
    rect(img, 0, 8, 15, 8, PLATE["5"])
    bolts(img, PLATE["0"], PLATE["6"], *((x, y) for x in (1, 6, 10, 14) for y in (0, 14)))
    return img


# ---------------------------------------------------------------------------
# Items: palettes
# ---------------------------------------------------------------------------

# Black cast iron and bright machined steel, on the forge group's h/l/m/d keys.
CAST_ITEM = {"k": K, **pal(w=(196, 200, 208), h=(146, 148, 157), l=(104, 106, 115), m=(74, 75, 84), d=(46, 46, 54), x=(20, 19, 23))}
STEEL_ITEM = {"k": K, **pal(w=(255, 255, 255), h=(230, 238, 249), l=(180, 192, 211), m=(122, 134, 158), d=(72, 82, 106), x=(28, 31, 42))}
# Cast iron with machined surfaces (S-W) or a sandy core skin (s e E).
MACHINED = {**CAST_ITEM, **pal(S=(255, 255, 255), T=(226, 235, 247), U=(176, 189, 209), V=(118, 131, 156), W=(66, 76, 100),
                               s=(184, 156, 114), e=(136, 110, 80), E=(62, 48, 40))}
FITTING = {**IRON, **pal(Y=(255, 248, 204), y=(255, 232, 136), G=(224, 180, 68), g=(166, 120, 38), x=(106, 72, 24)),
           **pal(W=(240, 252, 254), b=(186, 212, 220), J=(104, 134, 152), u=(132, 196, 236), v=(66, 138, 200), V=(36, 84, 142)),
           **pal(f=(250, 246, 232), F=(214, 206, 184), t=(60, 52, 52), r=(214, 48, 36))}

# ---------------------------------------------------------------------------
# Items: raw materials and refractories
# ---------------------------------------------------------------------------

COKE = {"k": K, **pal(h=(224, 227, 233), l=(178, 182, 191), m=(132, 136, 147), d=(90, 93, 104), x=(46, 47, 56))}
COKE_MAP = art(
    "................",
    "......hhll......",
    "....hhlllxmm....",
    "...hlxlllmmmm...",
    "..hllllmmlmxmd..",
    "..hlmmmmllmmmd..",
    ".hlxmmlhlmmxmdd.",
    ".hllmmhlxmmmmdd.",
    ".hlmxmllmmmdmd..",
    "..lmmmmmxmmmdd..",
    "..hllxmmmmdmmdd.",
    ".hlllmmdmxdmdd..",
    ".lxmmmmddmmxd...",
    "..mmmxdd.dddd...",
    "...ddd....dd....",
    "................",
)

# Pitch breaks like glass: black, with curved bright ridges and one hard glint.
PITCH = {"k": K, **pal(w=(214, 220, 236), h=(122, 126, 148), l=(74, 76, 94), m=(46, 46, 60), d=(30, 29, 40), x=(18, 17, 24))}
COAL_TAR_PITCH = art(
    "................",
    "......hhh.......",
    "....hhwwllm.....",
    "..hhhwwllmmmm...",
    ".hhllllllmmmdd..",
    ".hlmmmmhhhmmddx.",
    ".lmmmmhwhlmdddx.",
    "..mmmhhllmmddxx.",
    ".hlmmmmmmmdhhdx.",
    ".lmmdddddhhlmdx.",
    ".mmddhhhlllmdxx.",
    "..mdhwllmmddxx..",
    "..ddhlmmmddxx...",
    "...dddmddxxx....",
    ".....dxxx.......",
    "................",
)

RAW_SILICA = {"k": K, **pal(_1=(232, 230, 225), _2=(208, 205, 198), _3=(180, 177, 169), c=(158, 154, 146), d=(132, 128, 121), x=(255, 255, 255))}
SILICA_BRICK = {"k": K, **pal(_1=(253, 243, 206), _2=(241, 225, 174), _3=(214, 194, 139), c=(196, 175, 120), d=(166, 145, 94), x=(255, 253, 238))}
RAW_DOLOMITE = {"k": K, **pal(_1=(178, 175, 168), _2=(150, 147, 141), _3=(124, 121, 116), c=(108, 105, 101), d=(88, 85, 82), x=(100, 96, 92))}
DOLOMITE_BRICK = {"k": K, **pal(_1=(242, 241, 237), _2=(216, 214, 209), _3=(186, 183, 178), c=(162, 159, 154), d=(134, 131, 127), x=(172, 168, 162))}


def grained(palette: Palette, seed: str, count: int, *tones: RGBA) -> Image.Image:
    """Brick item with single grains scattered over its faces."""
    img = paint(palette, BRICK_ITEM)
    px = img.load()
    rng = Random(seed)
    spots = [(x, y) for y in range(16) for x in range(16) if px[x, y][3] and px[x, y] != K]
    for x, y in rng.sample(spots, count):
        px[x, y] = tones[rng.randrange(len(tones))]
    return img


def paint_raw_dolomite_brick() -> Image.Image:
    img = grained(RAW_DOLOMITE, "raw_dolomite", 14, RAW_DOLOMITE["3"], RAW_DOLOMITE["x"], RAW_DOLOMITE["1"])
    # A crumbled corner and two crumbs beside the brick.
    stamp(img, RAW_DOLOMITE, ("k1", ".k"), 0, 7)
    img.putpixel((0, 7), CLEAR)
    stamp(img, RAW_DOLOMITE, ("kkk", "k2k", "kkk"), 12, 12)
    stamp(img, RAW_DOLOMITE, ("1",), 13, 13)
    return img


SPIEGEL = {**PIG_IRON, **pal(w=(255, 255, 255), y=(196, 216, 244), v=(134, 158, 200), x=(74, 92, 134))}
SPIEGELEISEN = art(
    "................",
    "................",
    ".....hhh........",
    "...hhlllh..ww...",
    "..hllmlllhwwyy..",
    ".hllllllwwwyyx..",
    ".hlmllhwwyyyvx..",
    "..hllllwyyvxwyx.",
    "..mlllwwvxwwyvx.",
    ".hllmlwyxwwyyvd.",
    ".hlllwwyxwyyvxd.",
    ".mlmlwyvxwyvxwd.",
    "..mmlyyxwwyvwd..",
    "...dmvxdwyvxd...",
    "....ddd..ddd....",
    "................",
)

GLASSY_SLAG = {"k": K, **pal(_1=(160, 172, 156), _2=(116, 130, 115), _3=(84, 98, 87), _4=(59, 71, 65), _5=(39, 47, 45),
                             w=(228, 240, 228), o=(42, 52, 48))}
SLAG_LUMP = art(
    "................",
    ".....1122.......",
    "...1111223......",
    "..11w12223344...",
    "..1w122o233344..",
    ".11122221223344.",
    ".12o22133223o45.",
    ".12222w233333445",
    ".122ow2233o3344.",
    ".2231223333w445.",
    "..23o233w334445.",
    "..3233w33o4445..",
    "...3333334o455..",
    "....44o444555...",
    "......4555......",
    "................",
)

DAMP_SAND = {"k": K, **pal(_1=(122, 104, 88), _2=(90, 76, 66), _3=(66, 55, 50), _4=(44, 37, 36), c=(22, 20, 22), s=(166, 144, 118))}


def paint_molding_sand() -> Image.Image:
    heap = paint(DAMP_SAND, POWDER_HEAP)
    stamp(heap, DAMP_SAND, ("s",), 5, 9)
    for x, y in ((8, 8), (4, 11), (10, 10), (7, 12), (12, 12), (2, 13), (9, 13)):
        dots(heap, DAMP_SAND["c"], (x, y))
    dots(heap, DAMP_SAND["s"], (3, 12), (8, 10), (6, 13), (11, 13))
    # Pressed lumps that hold together.
    stamp(heap, DAMP_SAND, (".12", "123", "234"), 12, 12)
    return outline(heap)


# ---------------------------------------------------------------------------
# Items: moulding
# ---------------------------------------------------------------------------

FLASK_ITEM = {**WOOD, **pal(_1=(128, 110, 94), _2=(104, 88, 76), _3=(60, 50, 45), x=(26, 21, 22), q=(136, 116, 98), X=(10, 9, 10))}
MOLDING_FLASK = art(
    "................",
    "..HHHHHHHHHHHH..",
    "..HLLLLLLLLLLM..",
    "..HLDDDDDDDDLM..",
    "..HLDDDDDDDDLM..",
    ".HHL........LMH.",
    ".HML........LMM.",
    ".HML........LMM.",
    ".MML........LMD.",
    "..HL........LM..",
    "..HHHHHHHHHHHM..",
    "..HLLLLLLLLLLM..",
    "..LLMMLLLLMLLM..",
    "..LLLLLMMLLLMM..",
    "..MMMMMMMMMMMD..",
    "................",
)
SAND_MOLD = art(
    "................",
    "..HHHHHHHHHHHH..",
    "..HLLLLLLLLLLM..",
    "..HL21221222LM..",
    "..HL1xxxx1XXLM..",
    ".HHL2x333qXXLMH.",
    ".HML2x333x3qLMM.",
    ".HML1x333q12LMM.",
    ".MML2qqqq122LMD.",
    "..HL12212221LM..",
    "..HHHHHHHHHHHM..",
    "..HLLLLLLLLLLM..",
    "..LLMMLLLLMLLM..",
    "..LLLLLMMLLLMM..",
    "..MMMMMMMMMMMD..",
    "................",
)
WOODEN_PATTERN = art(
    "................",
    "......aap.......",
    "......apr.......",
    "......apr.......",
    "....aaapraaa....",
    "..aaqqrprrqqaa..",
    ".aaqrrrprrrrqap.",
    ".aqrrpaaapprrqp.",
    ".aprrpppppprrqp.",
    ".aapqrrrrrrqppq.",
    ".paaapppppppqqr.",
    ".rqpppppppqqqrr.",
    "..rrqqqqqqqrrr..",
    "....rrrrrrrr....",
    "................",
    "................",
)

# ---------------------------------------------------------------------------
# Items: castings
# ---------------------------------------------------------------------------

CAST_IRON_POT = art(
    "................",
    "....hhhhhhhh....",
    "..hhlxxxxxxmmm..",
    "..mhhhhhhhhmmd..",
    "....dmmmmmmd....",
    "...hlllmmmmmd...",
    "..hlllllmmmmmd..",
    ".hlwlllmmmmmmdd.",
    ".hlwllllmmmmmdd.",
    ".hllllllmmmmmdd.",
    ".lllllmmmmmmddd.",
    "..mmmmmmmmmddd..",
    "...mmmmmmdddd...",
    "...lm..lm..md...",
    "...md..md..dd...",
    "................",
)
FIRE_GRATE = art(
    "................",
    ".hhhhhhhhhhhhhh.",
    ".hllllllllllllm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hm.hm.hm.hm.hm.",
    ".hllllllllllllm.",
    ".mmmmmmmmmmmmmd.",
    ".dddddddddddddd.",
    "................",
)


def paint_gear_blank() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    c = CAST_ITEM
    # The edge of the disc shows below its face.
    disc(img, 8, 8.8, 6.3, lambda dx, dy, d: c["d"])
    ring(img, 8, 7, (6.3, 5.3, 3.3, 2.4, 1.2), (trio(c, "hll"), trio(c, "mmm"), trio(c, "whl"), trio(c, "llm"), trio(c, "xxx")))
    dots(img, c["l"], (4, 6), (10, 10), (11, 5))
    dots(img, c["d"], (4, 9), (9, 3), (11, 8))
    return outline(img)


def paint_cut_gear() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    c = MACHINED
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = math.hypot(dx, dy)
            turn = (math.atan2(dy, dx) / (2 * math.pi) * 8 + 0.5) % 1
            if d <= 5.3 or (d <= 7.4 and 0.24 < turn < 0.76):
                lean = (dx + dy) / (d or 1)
                if d > 6.2:
                    key = "T" if lean < 0.5 else "U"
                elif d > 5.3:
                    key = "U" if lean < 0.5 else "V"
                elif d > 4.2:
                    key = "h" if lean < -0.5 else "m" if lean > 0.6 else "l"
                else:
                    key = "m"
                px[x, y] = c[key]
    ring(img, 8, 8, (2.9, 2.1, 1.5), (trio(c, "TUV"), trio(c, "lmd"), trio(c, "xxx")))
    return outline(img)


def paint_mill_roll() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    tube_h(img, IRON, 1, 14, 6, "hlmd")
    tube_h(img, IRON, 3, 12, 3, "hwhhllmmdd")
    # Chilled working face between two shoulders.
    for x in (3, 12):
        tube_h(img, IRON, x, x, 3, "lhlllmmddd")
    dots(img, IRON["d"], (2, 6), (2, 7), (2, 8), (13, 9))
    dots(img, IRON["w"], (6, 5), (9, 4), (10, 4))
    dots(img, IRON["h"], (5, 7), (8, 8), (10, 6))
    return outline(img)


ROUGH_CYLINDER = art(
    "................",
    "....hhhhhhhh....",
    "..hhseeeeeeslh..",
    ".hlseEEEEEEesll.",
    ".hlseEEEEEEEelm.",
    ".hllsseEEeeesmm.",
    ".mmllllllllmmmd.",
    "..dmmmmmmmmddd..",
    "...hllllmmmmd...",
    "...hlllmlmmmd...",
    "...hllllmmmmd...",
    "...hlmllmmdmd...",
    ".hhllllllllmmmm.",
    ".mmmmmmmmmmmddd.",
    "..ddddddddddd...",
    "................",
)
BORED_CYLINDER = art(
    "................",
    "....TTTTTTTT....",
    "..TTWWWWWWWWUU..",
    ".TUWVUTSSTUVWUU.",
    ".TUWVUTSSSTUVUV.",
    ".TUUVUTSSTUVUVV.",
    ".mmUUUUUUUUVVmd.",
    "..dmmmmmmmmddd..",
    "...hllllmmmmd...",
    "...hlllmlmmmd...",
    "...hllllmmmmd...",
    "...hlmllmmdmd...",
    ".hhllllllllmmmm.",
    ".mmmmmmmmmmmddd.",
    "..ddddddddddd...",
    "................",
)

FRAME_BODY = (
    ".lmmmmmmmmmmmdd.",
    ".ldhldhldhldmdd.",
    ".ldhldhldhldmdd.",
    ".ldmldmldmldmd..",
    ".mmmmmmmmmmmdd..",
    ".hlmd...hlmmdd..",
    ".hlmd...hlmmd...",
    ".hlmd...hlmmd...",
    ".hllmd..hllmmd..",
    ".mmddd..mmmddd..",
    "................",
)
MACHINE_FRAME = art(
    "................",
    "................",
    "....hhhhhhhhhhh.",
    "...hlllmlllllmd.",
    "..hhhhhhhhhhhmd.",
    *FRAME_BODY,
)
# Two planed ways with the rough channel between them.
MACHINED_FRAME = art(
    "................",
    "................",
    "....SSSSSSSSSSS.",
    "...dddddddddddV.",
    "..SSSSSSSSSSSUV.",
    ".UUUUUUUUUUUUVd.",
    *FRAME_BODY[1:],
)

# ---------------------------------------------------------------------------
# Items: furnace tools
# ---------------------------------------------------------------------------

RABBLE = art(
    "................",
    ".........hhl....",
    ".........hlhll..",
    ".........hlmhll.",
    "........hlm.hlm.",
    ".......hlm..hlm.",
    "......hlm...hlm.",
    ".....hlm....mmd.",
    "....hlm.........",
    "...hlm..........",
    "..hlm...........",
    ".hlm............",
    ".lm.............",
    "................",
    "................",
    "................",
)
SAMPLING_SPOON = art(
    "................",
    ".........hhhh...",
    "........hdxxdl..",
    "........hxxxxl..",
    "........hdxxdl..",
    "........lhhhlm..",
    "........hllmm...",
    ".......hlmdd....",
    "......hl........",
    ".....hl.........",
    "....hl..........",
    "...hl...........",
    "..hl............",
    ".hhl............",
    ".hm.............",
    "................",
)

# ---------------------------------------------------------------------------
# Items: rolled sections, seen end-on with the length running away up and right
# ---------------------------------------------------------------------------


def extrude(palette: Palette, profile: tuple[str, ...], length: int, x0: int, y0: int, face: str = "h", top: str = "l",
            side: str = "m", under: str = "d") -> Image.Image:
    """Sweep a cross-section along (+1, -1); `#` is metal, any other letter overrides the colour of a top surface."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    solid = {(x, y) for y, line in enumerate(profile) for x, ch in enumerate(line) if ch != "."}
    for t in range(length, -1, -1):
        for x, y in sorted(solid):
            ch = profile[y][x]
            if t == 0:
                key = face
            elif (x, y - 1) not in solid:
                key = top if ch == "#" else ch
            elif (x + 1, y) not in solid:
                key = side
            else:
                key = under
            px[x0 + x + t, y0 + y - t] = palette[key]
    return outline(img)


def paint_angle_iron() -> Image.Image:
    return extrude(STEEL_ITEM, ("##.....", "##.....", "##.....", "##.....", "##.....", "#######", "#######"), 7, 1, 8)


def paint_i_beam() -> Image.Image:
    return extrude(STEEL_ITEM, ("#######", "...#...", "...#...", "...#...", "...#...", "...#...", "#######"), 7, 1, 8)


def paint_steel_rail() -> Image.Image:
    return extrude(STEEL_ITEM, (".www.", ".###.", "..#..", "..#..", "..#..", "#####"), 9, 1, 9)


# ---------------------------------------------------------------------------
# Items: boiler fittings
# ---------------------------------------------------------------------------

SAFETY_VALVE = art(
    "................",
    "................",
    ".hhhhhhhhhhhhhh.",
    ".mmmmmmmmmmmmmd.",
    ".yg..yGg...hl...",
    ".yg..yGg..hllm..",
    ".yg..yGg.hhlmmd.",
    ".yg.yyGggxhlmmd.",
    ".yyyYyGGggxmmdd.",
    ".gGGYyGGggx.....",
    "..ggYyGGggx.....",
    "....yGGGgx......",
    "...yyGGGggx.....",
    "...GGGGgggx.....",
    "....xxxxxx......",
    "................",
)
WATER_GAUGE = art(
    "................",
    "......yGGg......",
    ".....yYGGgx.....",
    ".yGGGyYGGgx.....",
    ".gggxyGGGgx.....",
    "......WbbJ......",
    "......WbbJ......",
    "......WbbJ......",
    "......WuuJ......",
    "......WvvV......",
    "......uvvV......",
    ".....yYGGgx.....",
    ".yGGGyYGGgx.....",
    ".gggxyGGGgx.....",
    "......gggx......",
    "................",
)


def paint_pressure_gauge() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    f = FITTING
    stamp(img, f, ("yGgx", "yGgx", "GGgx"), 6, 12)
    ring(img, 8, 7, (6.4, 5.4, 4.5), (trio(f, "yGg"), trio(f, "xgG"), trio(f, "Fff")))
    dots(img, f["t"], (4, 7), (5, 4), (8, 3), (10, 4), (11, 7), (5, 9), (10, 9))
    # Needle and its hub.
    dots(img, f["r"], (9, 6), (10, 5), (8, 6))
    dots(img, f["t"], (7, 7), (8, 7))
    dots(img, f["t"], (7, 10), (8, 10))
    return outline(img)


# ---------------------------------------------------------------------------
# Items: precision parts
# ---------------------------------------------------------------------------

BUSHING = {**COPPER, **pal(w=(255, 214, 178), x=(112, 60, 36), X=(54, 27, 18))}
TURNED_BUSHING = art(
    "................",
    "................",
    "................",
    "..wwwwwwwwwwww..",
    ".whhwhhhhhhhhwh.",
    ".hxxhhhhhhhhhhl.",
    ".xXXxhhlllllllh.",
    ".xXXxhllllllllh.",
    ".xXXxhllllllllh.",
    ".xXXxllllllllll.",
    ".hxxlmmmmmmmmml.",
    ".lhlmmmmmmmmmmm.",
    "..dddddddddddd..",
    "................",
    "................",
    "................",
)
CRUDE_SCREW = {**IRON, **pal(h=(188, 188, 190), l=(134, 136, 142), m=(94, 95, 103), d=(56, 58, 65), r=(150, 92, 60))}
# Columns where the hand-filed thread stands up: the pitch wanders.
CRUDE_CRESTS = {2, 3, 4, 7, 8, 10, 11, 12}


def crude_lead_screw(u: int, v: int) -> str | None:
    if abs(u) > 13:
        return None
    if abs(u) >= 11:
        return "hlmmd"[v - 13] if 13 <= v <= 17 else None
    x = (u + v) // 2
    if x in CRUDE_CRESTS:
        return "r" if x in (4, 10) and v == 15 else "hhlllmmd"[v - 11] if 11 <= v <= 18 else None
    return "r" if x == 6 and v == 14 else "mmddd"[v - 13] if 13 <= v <= 17 else None


def lead_screw(u: int, v: int) -> str | None:
    if abs(u) > 13:
        return None
    if abs(u) >= 11:
        return "hlmmd"[v - 13] if 13 <= v <= 17 else None
    if (u + v) // 2 % 3 == 0 or (u + v + 2) // 2 % 3 == 0:
        return "whhllmmd"[v - 11] if 11 <= v <= 18 else None
    return "lmmdd"[v - 13] if 13 <= v <= 17 else None


def precision_lead_screw(u: int, v: int) -> str | None:
    if abs(u) > 13:
        return None
    if abs(u) >= 10:
        return "whlmd"[v - 13] if 13 <= v <= 17 else None
    if (u + v) // 2 % 2:
        return "wwhhllmd"[v - 11] if 11 <= v <= 18 else None
    return "lmmdd"[v - 13] if 13 <= v <= 17 else None


def steel_shaft(u: int, v: int) -> str | None:
    if 9 < abs(u) <= 13:
        return "whlmd"[v - 13] if 13 <= v <= 17 else None
    if abs(u) <= 9 and 11 <= v <= 19:
        if -1 <= u <= 8 and 14 <= v <= 16:
            return "xxd"[v - 14]
        return "whhhllmmd"[v - 11]
    return None


HOUSING = art(
    "................",
    "....hhhhhhhh....",
    "...hllllllmmm...",
    "..hlllllllmmmm..",
    "..hllllllllmmm..",
    "..hllllllllmmm..",
    ".whllllllllmmwm.",
    ".dddddddddddddd.",
    ".hhllllllllmmmm.",
    "..hllllllllmmm..",
    "..hlllllllmmmd..",
    "..hlllllllmmmd..",
    ".hhhlllllllmmmm.",
    ".hwlllllllmmwmd.",
    ".dddddddddddddd.",
    "................",
)


def paint_bearing() -> Image.Image:
    img = paint(CAST_ITEM, HOUSING)
    s = STEEL_ITEM
    ring(img, 8, 7.5, (4.9, 4.3, 3.0, 2.3), (trio(CAST_ITEM, "xxx"), trio(s, "whl"), trio(s, "dmh"), trio(s, "kkk")))
    return outline(img)


VALVE_GEAR = art(
    "................",
    "................",
    "................",
    "....wwwwwww.....",
    "...whhhhhlm.....",
    "..whhhhhlmm.....",
    ".wwwwwwwmmm.hhh.",
    ".whhhhhlmmmhl.m.",
    ".whdxxdlmmmmm.m.",
    ".whxxxxlmmm.mmd.",
    ".whxxxllmm......",
    ".whhhhhlm.......",
    ".mmmmmmmm.......",
    "................",
    "................",
    "................",
)


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def furnace_blocks() -> dict[str, Image.Image]:
    return {
        "coal_heap": paint_coal_heap(lit=False),
        "coal_heap_lit": paint_coal_heap(lit=True),
        "coked_heap": paint_coked_heap(),
        "silica_bricks": silica_wall(),
        "dolomite_bricks": dolomite_wall(),
        "beehive_oven_top": paint_beehive_top(),
        "beehive_oven_side": paint_beehive_side(),
        "beehive_oven_front": paint_beehive_front(lit=False),
        "beehive_oven_front_lit": paint_beehive_front(lit=True),
        "byproduct_oven_top": paint_byproduct_top(),
        "byproduct_oven_side": paint_byproduct_side(),
        "byproduct_oven_front": paint_byproduct_front(lit=False),
        "byproduct_oven_front_lit": paint_byproduct_front(lit=True),
        "blast_furnace_hearth_top": paint_hearth_top(),
        "blast_furnace_hearth_side": paint_hearth_side(),
        "blast_furnace_hearth_front": paint_hearth_front(lit=False),
        "blast_furnace_hearth_front_lit": paint_hearth_front(lit=True),
        "blast_tuyere_top": paint_tuyere_top(),
        "blast_tuyere_side": paint_cramped_side((9,)),
        "blast_tuyere_front": paint_tuyere_front(lit=False),
        "blast_tuyere_front_lit": paint_tuyere_front(lit=True),
        "iron_tap_hole_top": paint_wall_part_top("red dark warm red dark warm red dark"),
        "iron_tap_hole_side": paint_cramped_side((2,)),
        "iron_tap_hole_front": paint_tap_front(lit=False),
        "iron_tap_hole_front_lit": paint_tap_front(lit=True),
        "slag_notch_top": paint_wall_part_top("dark warm red dark warm red dark warm"),
        "slag_notch_side": paint_cramped_side((2, 13)),
        "slag_notch_front": paint_notch_front(lit=False),
        "slag_notch_front_lit": paint_notch_front(lit=True),
        "hot_blast_stove_top": paint_stove_top(),
        "hot_blast_stove_side": paint_stove_side(),
        "hot_blast_stove_front": paint_stove_front(lit=False),
        "hot_blast_stove_front_lit": paint_stove_front(lit=True),
        "sand_bed_top": paint_sand_top(),
        "sand_bed_side": paint_sand_side(),
        "puddling_furnace_top": paint_puddling_top(),
        "puddling_furnace_side": paint_puddling_side(),
        "puddling_furnace_front": paint_puddling_front(lit=False),
        "puddling_furnace_front_lit": paint_puddling_front(lit=True),
        "crucible_steel_furnace_top": over(buff_wall(), {**MACH, **BUFF_ARCH}, CRUCIBLE_LID),
        "crucible_steel_furnace_side": paint_crucible_side(),
        "crucible_steel_furnace_front": paint_crucible_front(lit=False),
        "crucible_steel_furnace_front_lit": paint_crucible_front(lit=True),
        "open_hearth_top": paint_open_hearth_top(),
        "open_hearth_side": paint_open_hearth_side(),
        "open_hearth_front": paint_open_hearth_front(lit=False),
        "open_hearth_front_lit": paint_open_hearth_front(lit=True),
    }


def build_items() -> dict[str, Image.Image]:
    return {
        "coke": item(COKE, COKE_MAP),
        "coal_tar_pitch": item(PITCH, COAL_TAR_PITCH),
        "raw_silica_brick": grained(RAW_SILICA, "raw_silica", 16, RAW_SILICA["x"], RAW_SILICA["3"], (196, 200, 206, 255)),
        "silica_brick": grained(SILICA_BRICK, "silica", 22, SILICA_BRICK["x"], (222, 200, 142, 255), SILICA_BRICK["1"]),
        "raw_dolomite_brick": paint_raw_dolomite_brick(),
        "dolomite_brick": grained(DOLOMITE_BRICK, "dolomite", 8, DOLOMITE_BRICK["x"], DOLOMITE_BRICK["1"]),
        "spiegeleisen": item(SPIEGEL, SPIEGELEISEN),
        "blast_furnace_slag": item(GLASSY_SLAG, SLAG_LUMP),
        "molding_sand": paint_molding_sand(),
        "molding_flask": item(FLASK_ITEM, MOLDING_FLASK),
        "wooden_pattern": item(SPLIT_WOOD, WOODEN_PATTERN),
        "sand_mold": item(FLASK_ITEM, SAND_MOLD),
        "cast_iron_pot": item(CAST_ITEM, CAST_IRON_POT),
        "fire_grate": item(CAST_ITEM, FIRE_GRATE),
        "gear_blank": paint_gear_blank(),
        "mill_roll": paint_mill_roll(),
        "rough_cylinder": item(MACHINED, ROUGH_CYLINDER),
        "machine_frame": item(CAST_ITEM, MACHINE_FRAME),
        "rabble": item(IRON, RABBLE),
        "sampling_spoon": item({**IRON, "x": (22, 22, 27, 255)}, SAMPLING_SPOON),
        "angle_iron": paint_angle_iron(),
        "i_beam": paint_i_beam(),
        "steel_rail": paint_steel_rail(),
        "safety_valve": item(FITTING, SAFETY_VALVE),
        "pressure_gauge": paint_pressure_gauge(),
        "water_gauge": item(FITTING, WATER_GAUGE),
        "turned_bushing": item(BUSHING, TURNED_BUSHING),
        "crude_lead_screw": diagonal(CRUDE_SCREW, crude_lead_screw),
        "lead_screw": diagonal(IRON, lead_screw),
        "precision_lead_screw": diagonal(STEEL_ITEM, precision_lead_screw),
        "steel_shaft": diagonal(STEEL_ITEM, steel_shaft),
        "bored_cylinder": item(MACHINED, BORED_CYLINDER),
        "cut_gear": paint_cut_gear(),
        "machined_frame": item(MACHINED, MACHINED_FRAME),
        "bearing": paint_bearing(),
        "valve_gear": item(STEEL_ITEM, VALVE_GEAR),
    }


def main() -> None:
    furnaces, items = furnace_blocks(), build_items()
    for name, img in items.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{name}: not a 16x16 RGBA item texture")
        save(img, ITEM / f"{name}.png")
    for name, img in furnaces.items():
        if img.size != (16, 16) or img.mode != "RGBA" or img.getextrema()[3] != (255, 255):
            raise ValueError(f"{name}: not an opaque 16x16 RGBA block texture")
        save(img, BLOCK / f"{name}.png")
    for suffix, group in (("", furnaces), ("_items", items)):
        sheet = PREVIEW / f"atlas_ironworks{suffix}.png"
        save(atlas(list(group.items())), sheet)
        print(f"wrote {len(group)} textures; atlas {sheet.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

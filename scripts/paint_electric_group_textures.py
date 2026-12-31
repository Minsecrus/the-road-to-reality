#!/usr/bin/env python3
"""Paint the 16x16 item textures of the electric and synthesis modules, and hold the palettes and surface helpers
their block painters share.

Run:  python scripts/paint_electric_group_textures.py
Writes textures/item/*.png and the preview scripts/_texture_inspect/atlas_electric_group_items.png.

The blocks are painted by paint_electric_machine_textures.py and paint_synthesis_machine_textures.py.
"""

from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_forge_group_textures import INGOT, IRON, diagonal, item, outline, pieces
from paint_geology_textures import blend, noise, ranked
from paint_lime_group_textures import BUFF_JOINT, BUFF_JOINT_LO, BUFF_TONES, brickwork, disc, dots, mix, rect, runs
from paint_m2_textures import art, atlas, pal
from paint_metals_group_textures import BRASS, CONCRETE, SILVER, SOOT
from paint_power_group_textures import CRYSTALS, DARK_OAK
from paint_textures import ITEM, K, PREVIEW, ROOT, paint, save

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


def lit(dx: float, dy: float) -> float:
    """1 facing the top-left light, -1 facing away."""
    return -(dx + dy) / ((math.hypot(dx, dy) or 1) * math.sqrt(2))


def paint_slate() -> Image.Image:
    img = ranked(blend((1, noise(301, 3, 8)), (0.5, noise(302, 16, 16))),
                 (SLATE["d"][:3], 18), (SLATE["c"][:3], 40), (SLATE["b"][:3], 42))
    rect(img, 1, 1, 14, 1, SLATE["a"])
    rect(img, 1, 1, 1, 14, SLATE["a"])
    rect(img, 14, 2, 14, 15, SLATE["d"])
    rect(img, 1, 14, 14, 14, SLATE["d"])
    rect(img, 1, 15, 14, 15, SLATE["e"])
    return img


METER = {**{key.upper(): DARK_OAK[key] for key in "abcdef"}, **pal(f=(250, 246, 230), s=(222, 214, 192), t=(96, 90, 92), n=(24, 22, 25)),
         "h": BRASS["h"], "l": BRASS["l"], "m": BRASS["m"], "d": BRASS["d"]}


BLISTER = pal(h=(134, 98, 78), l=(98, 66, 52), m=(74, 48, 40), d=(50, 32, 28))
CATHODE_COPPER = pal(h=(255, 204, 176), l=(246, 160, 128), m=(212, 116, 88), d=(172, 84, 62))


def concrete(seed: int) -> Image.Image:
    return ranked(blend((1, noise(seed, 6, 6)), (1.1, noise(seed + 1, 16, 16))),
                  (CONCRETE["4"][:3], 20), (CONCRETE["3"][:3], 58), (CONCRETE["2"][:3], 22))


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


# ---------------------------------------------------------------------------
# Electric items
# ---------------------------------------------------------------------------

# ---- Forms of the goods whose substance is only in their composition (ProductForm in the Java code).
# The body is grey and gets the colour of the substance from the game, so its lights are near white and its shades
# middle grey; the black outline, glass, cork and slag are a second, untinted layer.

FORM_GREY = pal(w=(255, 255, 255), h=(240, 240, 240), l=(212, 212, 212), m=(168, 168, 168), d=(124, 124, 124), a=(246, 246, 246),
                b=(222, 222, 222), c=(182, 182, 182))

BUTTON_FORM = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "......hhh.......",
    "....hwwhhl......",
    "...hwwhhhll.....",
    "...hwhhhllm.....",
    "..hhhhhlllm.....",
    "..lhhllllmm.hh..",
    "..mllllmmmdhwhl.",
    "...mmmmmdd.hhlm.",
    "....dddd...lmmd.",
    "................",
    "................",
)
# Broken, not cast: flat facets with sharp edges, and a chip lying by.
LUMP_FORM = art(
    "................",
    "................",
    ".......wwh......",
    ".....wwwhhll....",
    "...wwwwhhlllm...",
    "..wwwwhhlllmmm..",
    "..lhhhwlllmmmd..",
    ".lllhhhwmmmmdd..",
    ".mllllhhhwdddd..",
    ".mmlllllhhmddd..",
    "..mmllllllmmdd..",
    "..dmmmlllmmmd.h.",
    "...ddmmmmmdd.whl",
    ".....dddd...lhmd",
    ".............md.",
    "................",
)
POWDER_FORM = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......ww.......",
    "......wwhh......",
    ".....wwhhhl.....",
    "....whhhlhll....",
    "...whhhhhlllm...",
    "..whhlhhhhllmm..",
    "..hhhhhhlhllmmm.",
    ".hhlhhhhhlllmmd.",
    ".lhhhlhhllmllmd.",
    "..mlmmllmmmmdd..",
    "................",
)
# Chunks under oil, columns 4-11 inside the glass.
JAR_FORM = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "......wwh.......",
    ".....wwhhl......",
    ".....hhhlmwh....",
    ".....lllmwwhl...",
    "....whhmmhhlm...",
    "....hhllmllmm...",
    "....llmmdlmmd...",
    "................",
    "................",
)
JAR_SHELL = (
    "................",
    "......CCCc......",
    "......CcBB......",
    ".....gggggG.....",
    "......oooo......",
    ".....ooooooO....",
    "....wooooooOg...",
    "....wooooooOg...",
    "....wooooooOg...",
    "....wooooooOg...",
    "....oooooooOg...",
    "....oooooooOg...",
    "....oooooooOg...",
    "....OOOOOOOOg...",
    "................",
    "................",
)
JAR_SHELL_PALETTE = pal(C=(196, 150, 96), c=(164, 118, 70), B=(120, 82, 48), g=(196, 220, 226), G=(150, 180, 192), w=(255, 255, 255),
                        o=(214, 166, 78), O=(170, 122, 50))
FLASK_FORM = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "...wwwwhhhhl....",
    "...whwwhhlllm...",
    "...hwhhhllllm...",
    "...hhhhllllmm...",
    "...lhhllllmmd...",
    "....lllmmmmd....",
    ".....mmddd......",
    "................",
)
FLASK_SHELL = (
    "................",
    "......CcB.......",
    "......CcB.......",
    ".....gggggG.....",
    "......w.G.......",
    "......w.G.......",
    ".....wa.aG......",
    "....wa...aG.....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
)
FLASK_SHELL_PALETTE = pal(C=(196, 150, 96), c=(164, 118, 70), B=(120, 82, 48), g=(214, 232, 238), G=(150, 180, 192), w=(255, 255, 255),
                          a=(190, 212, 220))


def form(lines: tuple[str, ...], shell: tuple[str, ...] | None = None, colors: Palette | None = None) -> tuple[Image.Image, Image.Image]:
    """(grey body, untinted layer): the shell shows wherever the body leaves room, the outline runs round both."""
    body = paint(FORM_GREY, tuple(line.replace("k", ".") for line in lines))
    over_layer = paint(colors, shell) if shell else Image.new("RGBA", (16, 16))
    whole = over_layer.copy()
    whole.alpha_composite(body)
    solid, top = whole.load(), over_layer.load()
    grey = body.load()
    for y in range(16):
        for x in range(16):
            if grey[x, y][3]:
                top[x, y] = (0, 0, 0, 0)
    lined = outline(whole.copy()).load()
    for y in range(16):
        for x in range(16):
            if lined[x, y][3] and not solid[x, y][3]:
                top[x, y] = lined[x, y]
            if y < len(lines) and x < len(lines[y]) and lines[y][x] == "k":
                top[x, y] = K
    return body, over_layer


def forms() -> dict[str, tuple[Image.Image, Image.Image]]:
    """Order and names are those of ProductForm."""
    return {
        "button": form(BUTTON_FORM),
        "ingot": form(INGOT),
        "lump": form(LUMP_FORM),
        "powder": form(POWDER_FORM),
        "crystals": form(CRYSTALS),
        "jar": form(JAR_FORM, JAR_SHELL, JAR_SHELL_PALETTE),
        "flask": form(FLASK_FORM, FLASK_SHELL, FLASK_SHELL_PALETTE),
    }


INSULATOR = {"k": K, **PORCELAIN}
# the same body before the fire: dull, pinkish grey, without the bright glaze lights
RAW_INSULATOR = {key: tone if key == "k" else (round(tone[0] * 0.72 + 40), round(tone[1] * 0.66 + 34), round(tone[2] * 0.58 + 30), tone[3]) for key, tone in INSULATOR.items()}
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


SODA_TIDE = (
    "..........a.....",
    "aab.abwa.awab.wa",
    "bwwabcwwaabcbwab",
    ".cb.b..cb.b..c.b",
    "..b......b......",
)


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

# Square billet with a chilled end, unlike the cast ingot of the other metals.
STEEL_INGOT = art(
    "................",
    "................",
    ".........hhhh...",
    ".......hhwwwhh..",
    ".....hhwwwhhllm.",
    "...hhwwwhhllmmd.",
    ".hhwwwhhllmmddd.",
    ".hwwhhllmmdddmd.",
    ".wdhllmmddmmmd..",
    ".hldmmddmmmd....",
    ".hlldddmmmd.....",
    ".mllmdmmd.......",
    "..mmmdmd........",
    "....mdd.........",
    "................",
    "................",
)

# The metal side (h l m d w) is tinted, the slag crust (a b c e x) is not.
REGULUS_CRUST = pal(a=(255, 253, 244), b=(230, 226, 214), c=(196, 190, 178), e=(150, 144, 134), x=(110, 100, 92))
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

# A big telephone dry cell: zinc can in a paper sleeve, pitch seal on top, carbon rod with its brass cap.
CELL = {"k": K, **pal(w=(236, 240, 244), z=(190, 198, 206), m=(150, 160, 170), d=(106, 116, 128), x=(66, 74, 86),
                      a=(214, 92, 60), b=(182, 66, 42), c=(138, 44, 32), y=(240, 214, 150), n=(48, 44, 46), g=(236, 196, 96), h=(176, 128, 48))}
DRY_CELL = art(
    "................",
    ".......gh.......",
    ".....nngGnn.....".replace("G", "h"),
    "....nnnnnnnn....",
    "....wzzzmmdx....",
    "....aaabbbcc....",
    "....aaabbbcc....",
    "....ayyyyybc....",
    "....aybbbybc....",
    "....ayyyyybc....",
    "....aaabbbcc....",
    "....aaabbbcc....",
    "....aaabbbcc....",
    "....wzzzmmdx....",
    ".....zzmmdx.....",
    "................",
)
# The same cell run down: the sleeve stained and split where the can has been eaten through.
SPENT = {**CELL, **pal(a=(150, 104, 84), b=(122, 82, 66), c=(92, 60, 50), y=(176, 160, 126), o=(226, 232, 224), p=(120, 170, 150))}
SPENT_CELL = art(
    "................",
    ".......gh.......",
    ".....nnghnn.....",
    "....nnnnnnnn....",
    "....wzzdmmdx....",
    "....aaabbbcc....",
    "....aanbbbcc....",
    "....aonyyybc....",
    "...poonobybc....",
    "...oponyyybc....",
    "....oonbbbcc....",
    "....aoabbbcc....",
    "....aaabbncc....",
    "....wzpzmndx....",
    "...oozpmmdx.....",
    "................",
)
LAMP_BOX = {"k": K, **pal(a=(176, 118, 70), b=(146, 92, 52), c=(116, 70, 40), d=(82, 48, 30), s=(206, 212, 220), t=(146, 154, 166), u=(92, 100, 114),
                          l=(96, 108, 122), L=(62, 72, 86), i=(214, 224, 232), r=(66, 52, 46))}
LAMP_LIT = {**LAMP_BOX, **pal(l=(255, 226, 132), L=(250, 178, 70), i=(255, 252, 226))}
HAND_LAMP = art(
    "................",
    "....rrrrrrrr....",
    "...rr......rr...",
    "...ut......ut...",
    "..aaaaaaaaaaab..",
    "..abbbbbbbbbbc..",
    "..abbbsssstbbc..",
    "..abbslliLltbc..",
    "..abbslillLubc..",
    "..abbsllllLubc..",
    "..abbslllLLubc..",
    "..abbbtuuuubbc..",
    "..abbbbbbbbbbc..",
    "..acccccccccdd..",
    "..dddddddddddd..",
    "................",
)


def build_items() -> dict[str, Image.Image]:
    steel_body, steel_outline = form(STEEL_INGOT)
    regulus_body, regulus_crust = form(
        tuple("".join(ch if ch in "whlmd" else "." for ch in line) for line in THERMITE_REGULUS),
        tuple("".join(ch if ch in "abcex" else "." for ch in line) for line in THERMITE_REGULUS), REGULUS_CRUST)
    return {
        "porcelain_insulator": item(INSULATOR, PORCELAIN_INSULATOR),
        "raw_porcelain_insulator": item(RAW_INSULATOR, PORCELAIN_INSULATOR),
        "draw_plate": item(IRON, DRAW_PLATE),
        "fuse_link": item(SOFT_WIRE, FUSE_LINK),
        "dry_cell": item(CELL, DRY_CELL),
        "spent_dry_cell": item(SPENT, SPENT_CELL),
        "hand_lamp": item(LAMP_BOX, HAND_LAMP),
        "hand_lamp_on": item(LAMP_LIT, HAND_LAMP),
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
        "alloy_steel_ingot": steel_body,
        "alloy_steel_ingot_outline": steel_outline,
        "thermite_regulus": regulus_body,
        "thermite_regulus_crust": regulus_crust,
        **{f"form/{name}": body for name, (body, _) in forms().items()},
        **{f"form/{name}_outline": top for name, (_, top) in forms().items()},
        "ammonium_nitrate": item(PRILLS, NITRATE_SACK),
        "coke_standin": item(COKE, COKE_LUMP),
        "pitch_standin": item(PITCH, PITCH_LUMP),
    }


def main() -> None:
    items = build_items()
    for name, img in items.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{name}: {img.size} {img.mode}")
        save(img, ITEM / f"{name}.png")
    sheet = PREVIEW / "atlas_electric_group_items.png"
    save(atlas(list(items.items())), sheet)
    print(f"wrote {len(items)} textures; atlas {sheet.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

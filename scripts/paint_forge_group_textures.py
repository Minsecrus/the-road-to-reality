#!/usr/bin/env python3
"""Paint the 16x16 textures of the forge, bronze, civ, rockbreak and knowledge modules.

Run:  python scripts/paint_forge_group_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and labelled
preview sheets at scripts/_texture_inspect/atlas_forge_group*.png.
The sprites are the ones listed in scripts/texture_requests/{forge,bronze,civ,rockbreak,knowledge}.md.

Same conventions as paint_m2_textures.py, whose palettes and copper tool maps
are reused. Item maps here hold only the fill: `item` adds the 1px outline.
"""

from __future__ import annotations

from collections.abc import Callable
from math import hypot
from random import Random

from PIL import Image

from paint_m2_textures import (
    BOARD, CHARCOAL, COPPER, COPPER_AXE, COPPER_AXE_HEAD, COPPER_HOE, COPPER_HOE_HEAD, COPPER_KNIFE, COPPER_KNIFE_HEAD,
    COPPER_PICKAXE, COPPER_PICKAXE_HEAD, COPPER_SHOVEL, COPPER_SHOVEL_HEAD, FIRE, FIRED_CLAY, FURNACE, ORE_CONCENTRATE,
    RAW_CLAY, ROPE, SPLIT_WOOD, STONEWARE, Palette, art, atlas, over, paint_bricks, paint_charcoal, pal, stamp,
)
from paint_textures import BLOCK, CLEAR, FIBER, ITEM, K, PREVIEW, ROOT, WOOD, paint, save

# ---------------------------------------------------------------------------
# Palettes. Metals share the keys h/l/m/d, so any metal can use any metal map.
# ---------------------------------------------------------------------------

IRON = {"k": K, **pal(h=(214, 218, 224), l=(150, 156, 166), m=(96, 102, 112), d=(52, 56, 64), w=(242, 246, 250))}
TIN = {"k": K, **pal(h=(252, 254, 255), l=(208, 220, 232), m=(150, 166, 184), d=(96, 110, 130), w=(255, 255, 255))}
BRONZE = {"k": K, **pal(h=(255, 224, 144), l=(218, 168, 84), m=(162, 112, 48), d=(104, 66, 28), w=(255, 244, 200))}
BRASS = {"k": K, **pal(h=(255, 232, 136), l=(224, 180, 68), m=(166, 120, 38), d=(106, 72, 24), w=(255, 248, 204))}
IRON_TOOL = {**IRON, **WOOD, **FIBER}

DRESSED = {"k": K, **pal(a=(226, 220, 204), b=(196, 190, 174), c=(158, 152, 138), d=(116, 110, 98), e=(78, 74, 66))}
PAPER = {"k": K, **pal(a=(252, 244, 220), b=(236, 224, 192), c=(208, 192, 154), d=(164, 146, 108), i=(66, 58, 70), I=(120, 108, 116))}
GLASS = {"k": K, **pal(G=(238, 250, 252), g=(190, 216, 224), j=(140, 172, 186), J=(94, 122, 140))}

# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def outline(img: Image.Image) -> Image.Image:
    """Black pixel on every transparent 4-neighbour of a filled pixel."""
    src, out = img.copy().load(), img.load()
    for y in range(16):
        for x in range(16):
            if src[x, y][3]:
                continue
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if 0 <= nx < 16 and 0 <= ny < 16 and src[nx, ny][3] and src[nx, ny] != K:
                    out[x, y] = K
                    break
    return img


def item(palette: Palette, lines: tuple[str, ...]) -> Image.Image:
    return outline(paint(palette, lines))


def diagonal(palette: Palette, fn: Callable[[int, int], str | None]) -> Image.Image:
    """Fill by position on the handheld diagonal: u = x - y runs bottom-left to
    top-right (-15..15), v = x + y runs across it (15 = centre line)."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for y in range(16):
        for x in range(16):
            ch = fn(x - y, x + y)
            if ch:
                px[x, y] = palette[ch]
    return outline(img)


def pieces(*parts: tuple[Palette, tuple[str, ...], int, int]) -> Image.Image:
    """Small fills outlined one by one, back to front, so overlaps stay readable."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    for palette, lines, x0, y0 in parts:
        layer = Image.new("RGBA", (16, 16), CLEAR)
        px = layer.load()
        for dy, line in enumerate(lines):
            for dx, ch in enumerate(line):
                if ch != ".":
                    px[x0 + dx, y0 + dy] = palette[ch]
        img.alpha_composite(outline(layer))
    return img


def bar(palette: Palette, points: list[tuple[int, int]], keys: str = "hm") -> Image.Image:
    """Two-pixel-thick bent bar on its own outlined layer; light on the upper or left pixel."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        n = max(abs(x1 - x0), abs(y1 - y0))
        dx, dy = (1, 0) if abs(y1 - y0) >= abs(x1 - x0) else (0, 1)
        for i in range(n + 1):
            x, y = x0 + round((x1 - x0) * i / n), y0 + round((y1 - y0) * i / n)
            px[x + dx, y + dy] = palette[keys[1]]
            px[x, y] = palette[keys[0]]
    return outline(img)


def mix(color: tuple[int, ...], target: tuple[int, int, int], amount: float) -> tuple[int, int, int, int]:
    return (*(round(c + (t - c) * amount) for c, t in zip(color[:3], target)), 255)


# ---------------------------------------------------------------------------
# Forge items
# ---------------------------------------------------------------------------

BLOOM = {"k": K, **pal(a=(158, 156, 156), b=(116, 114, 116), c=(82, 80, 84), d=(54, 52, 58),
                       r=(178, 98, 48), R=(116, 58, 30), s=(26, 26, 34), w=(186, 200, 222))}
IRON_BLOOM = art(
    "................",
    "......aabb......",
    "....aaabbbcc....",
    "...aarRbaabbc...",
    "..aabRRbaabbbc..",
    "..abbbbbbwsbbcc.",
    ".aabbwssbsssrcd.",
    ".abrbsssbbbrRcd.",
    ".abRRbsbbaabbcd.",
    ".bbbbbbbrabbbcd.",
    ".bbabbarRRbwscd.",
    "..baabbbRbbsscd.",
    "..cbbwsbbbbsccd.",
    "...ccssccrccdd..",
    "....ccc.ddddd...",
    "................",
)

WROUGHT_IRON_BAR = art(
    "................",
    "..........hhh...",
    ".........hhllm..",
    "........hhlhlmd.",
    ".......hhlllmmd.",
    "......hllhlmmd..",
    ".....hhlllmdd...",
    "....hhlhlmmd....",
    "...hhlllmmd.....",
    "..hllhlmdd......",
    ".hhlllmmd.......",
    ".mmmllmd........",
    ".mddmmd.........",
    ".mddmd..........",
    "..mmm...........",
    "................",
)

IRON_PLATE = art(
    "................",
    "................",
    "................",
    "....hhhhhhhhhhh.",
    "....hllllhllllm.",
    "...hllmllllllmm.",
    "...hlllllmmllmd.",
    "..hlhhlllllllmd.",
    "..hlllllhllllmd.",
    ".hllmllllllmlmd.",
    ".hlllllmllllmd..",
    ".mmmmmmmmmmmmd..",
    ".ddddddddddddd..",
    "................",
    "................",
    "................",
)

IRON_PIPE = art(
    "................",
    "..........hhl...",
    ".........hhlll..",
    "........hhlldmm.",
    ".......hhlldmmd.",
    "......hhlldmmdd.",
    ".....hhlldmmdd..",
    "....hhlldmmdd...",
    "..hhhlldmmdd....",
    ".hhkkhdmmdd.....",
    ".hkkkklmdd......",
    ".lkkkklmd.......",
    ".lkkkkmd........",
    ".mlkkmd.........",
    "..mmm...........",
    "................",
)

NAIL_DOWN_RIGHT = ("..h....", ".hl....", "hlhl...", "..mhl..", "...mhl.", "....mhm", ".....md")
NAIL_DOWN_LEFT = ("...hl..", "....ll.", "...hlmm", "..hlm..", ".hlm...", "hlm....", "dm.....")
NAIL_UPRIGHT = ("hhlm", ".hm.", ".hm.", ".hm.", ".lm.", ".ld.", ".d..")
NAIL_LYING = ("h......", "hhhhll.", "lmmmmmd", "m......")

IRON_NAILS = pieces(
    (IRON, NAIL_DOWN_RIGHT, 1, 1),
    (IRON, NAIL_DOWN_LEFT, 8, 1),
    (IRON, NAIL_LYING, 7, 11),
    (IRON, NAIL_UPRIGHT, 1, 8),
)

LINK_OPEN = (".hhhl.", "hl..lm", "h....m", "h....m", "ll..mm", ".lmmd.")
CHAIN_BACK = {**IRON, **pal(h=(168, 174, 184), l=(120, 126, 136), m=(78, 84, 94), d=(46, 50, 58))}


def paint_iron_chain() -> Image.Image:
    img = pieces((IRON, LINK_OPEN, 1, 9), (IRON, LINK_OPEN, 9, 1), (CHAIN_BACK, LINK_OPEN, 5, 5))
    # The outer links pass over the middle one on one side each.
    stamp(img, IRON, ("m",), 6, 11)
    stamp(img, IRON, ("m", "m"), 6, 10)
    stamp(img, IRON, ("h", "h"), 9, 4)
    return img


SCRAP = {**IRON, **pal(b=(104, 128, 190), B=(66, 76, 132), p=(132, 92, 140))}
SCRAP_BIG = (
    "...h.....",
    "..hhl....",
    ".hhllm.h.",
    ".hlllmhl.",
    "hllmlllb.",
    "hlllmmlbB",
    ".lllmmpB.",
    "..lm.bB..",
)
SCRAP_LONG = (
    ".....h.",
    "...hhl.",
    ".hhllmb",
    "hllmmpB",
    ".lm.mB.",
)
SCRAP_SMALL = (
    ".hh..",
    "hllb.",
    "hlmpB",
    ".mmB.",
)

GREEN_WOOD = {**ROPE, **pal(H=(206, 196, 122), M=(134, 120, 60), x=(98, 84, 76), X=(56, 47, 44), r=(150, 74, 36), R=(96, 44, 28))}


def paint_wooden_tongs() -> Image.Image:
    img = bar(GREEN_WOOD, [(4, 14), (9, 1)], "HM")
    img.alpha_composite(bar(GREEN_WOOD, [(1, 11), (14, 6)], "HM"))
    px = img.load()
    charred = {GREEN_WOOD["H"]: "rx", GREEN_WOOD["M"]: "RX"}
    for y in range(16):
        for x in range(16):
            if px[x, y] in charred and x - y >= 3:
                px[x, y] = GREEN_WOOD[charred[px[x, y]][x - y > 4]]
    stamp(img, GREEN_WOOD, ("aba", "bab", "cbc"), 5, 8)
    return img


def paint_iron_tongs() -> Image.Image:
    img = bar(IRON, [(4, 14), (9, 7), (8, 4), (10, 1), (13, 1)], "lm")
    img.alpha_composite(bar(IRON, [(1, 11), (8, 6), (11, 7), (14, 5), (14, 2)], "hl"))
    stamp(img, IRON, ("wh", "hd"), 8, 6)
    return img


PUNCH = art(
    "................",
    ".............h..",
    "............hm..",
    "...........hlm..",
    "..........hlm...",
    ".........hllm...",
    "........hllm....",
    ".......hllmd....",
    "......dllmd.....",
    ".....HHdmd......",
    "...HHHLLd.......",
    "..HHLLLMM.......",
    ".HHLLLMMD.......",
    ".HLLLMMD........",
    "..LMMDD.........",
    "................",
)

BOX = {**FIRED_CLAY, **pal(w=(240, 226, 196), v=(214, 196, 160), u=(170, 150, 116))}
CARBURISING_BOX = art(
    "................",
    "......aabc......",
    "......abcd......",
    "...aaaaddaaab...",
    "..aabbbbbbbbbc..",
    "..abbbbbbbbbcc..",
    ".wwvwwwvwwvvwvu.",
    ".wvvuvvvuvvuvuu.",
    "..dddddddddddd..",
    "..abbbbbbbbbcd..",
    "..abbbbcbbbbcd..",
    "..abcbbbbbbccd..",
    "..abbbbbbcbccd..",
    "..bbccbbbbcccd..",
    "..ccccccccccdd..",
    "................",
)

SAW_HEAD = art(
    "................",
    "............hh..",
    "...........hlll.",
    "..........hll...",
    ".........hllll..",
    "........hlll....",
    ".......hlllll...",
    "......hllll.....",
    ".....hlllll.....",
    "....hlll........",
    "...hllll........",
    "...ml...........",
    "..mm............",
    ".mm.............",
    "................",
    "................",
)
SAW = art(
    "................",
    "............hh..",
    "...........hlll.",
    "..........hll...",
    ".........hllll..",
    "........hlll....",
    ".......hlllll...",
    "......hllll.....",
    "...HHHmllll.....",
    "..HHLLLMl.......",
    ".HHLkkLMl.......",
    ".HLkkkLM........",
    ".HLkkLMM........",
    ".HLLLMMD........",
    "..MMMDD.........",
    "................",
)


def file_blade(u: int, v: int) -> str | None:
    """Flat bar with a square tip; the cut grooves cross at 45 degrees to its axis."""
    if u > 11 or not 12 <= v <= 18:
        return None
    if v <= 13:
        return "h"
    if v >= 17:
        return "d"
    x, y = (u + v) // 2, (v - u) // 2
    return "h" if x % 2 and y % 2 else "m" if x % 2 or y % 2 else "d"


def file_head(u: int, v: int) -> str | None:
    if u >= -4:
        return file_blade(u, v)
    if u >= -11 and 14 <= v <= 16:
        return "lmd"[v - 14]
    return None


def file_tool(u: int, v: int) -> str | None:
    if u >= -1:
        return file_blade(u, v)
    if u >= -3 and 14 <= v <= 16:
        return "lmd"[v - 14]
    # Turned handle, rounded at both ends.
    lo, hi = (12, 18) if -10 <= u <= -5 else (13, 17)
    if -12 <= u < -3 and lo <= v <= hi:
        return "HHLLMMD"[v - 12]
    return None


def chisel_blade(u: int, v: int) -> str | None:
    if u > 12 or not 13 <= v <= 17:
        return None
    if u >= 10:
        return "w"
    if u >= 7:
        return "whhhl"[v - 13]
    return "hllmd"[v - 13]


def chisel_head(u: int, v: int) -> str | None:
    if u >= -7:
        return chisel_blade(u, v)
    # Mushroomed striking end.
    if u >= -10 and 11 <= v <= 19 and not (u == -10 and v in (12, 18)):
        return "whhllmmdd"[v - 11]
    return None


def chisel_tool(u: int, v: int) -> str | None:
    if u >= 1:
        return chisel_blade(u, v)
    if u >= -1 and 12 <= v <= 18:
        return "lllmmdd"[v - 12]
    if u >= -12 and 12 <= v <= 18 and not (u == -12 and v in (12, 18)):
        return "HHLLMMD"[v - 12]
    return None


HAMMER_HEAD = art(
    "................",
    "................",
    "................",
    ".hhhhhhhhhh.....",
    ".hllllllllhh....",
    ".hlllllllllhh...",
    ".hlllkkkllllhhh.",
    ".hlllkkkhlllllm.",
    ".hlllkkkhllllmd.",
    ".hllllhhllmmmd..",
    ".hllllllmmmdd...",
    ".mmmmmmmmmdd....",
    ".dddddddddd.....",
    "................",
    "................",
    "................",
)
FORGING_HAMMER = art(
    "......hh........",
    ".....hhlh.......",
    "....hhlllh......",
    "...hhlllllh.....",
    "...hllllllhh....",
    "....mlllllllhh..",
    ".....mllllllllh.",
    "......mlllllllm.",
    ".....HLmllllllm.",
    "....HHLMmllllmd.",
    "...HHLMM.mllmd..",
    "..HHLMM...mmd...",
    ".HHLMM.....d....",
    ".HLMM...........",
    "..MM............",
    "................",
)

# ---------------------------------------------------------------------------
# Bronze items
# ---------------------------------------------------------------------------

TIN_SAND = {"k": K, **pal(_1=(206, 214, 230), _2=(112, 92, 76), _3=(76, 60, 50), _4=(50, 39, 34), _5=(30, 24, 23))}

INGOT = art(
    "................",
    "................",
    "................",
    ".........hhhh...",
    "......hhhlllhh..",
    "...hhhllllllllh.",
    ".hhlllllllllllm.",
    ".hhhllllllllmmd.",
    ".lmhhhlllmmmmdd.",
    ".lmmmhhmmmdddd..",
    ".mmmmmdmddddd...",
    "..mmmmdddd......",
    "....mmdd........",
    "................",
    "................",
    "................",
)

TENNANTITE = {"k": K, **pal(_1=(206, 210, 216), _2=(150, 154, 162), _3=(106, 109, 118), _4=(70, 72, 81), _5=(44, 45, 53),
                            t=(134, 158, 116), T=(88, 112, 84))}
TENNANTITE_CHUNK = art(
    "................",
    ".....1122.......",
    "....1122233.....",
    "...112222334....",
    "...12222t33444..",
    "..112223Tt3444..",
    "..122233334455..",
    ".1222333114445..",
    ".22t3331122344..",
    ".2tT3311222334..",
    ".333311222t3345.",
    ".3344122223T345.",
    "..344222333445..",
    "..4554333.4455..",
    "....55444..55...",
    "................",
)

# S and s are plain clay on the raw jar and soot on the fired one.
JAR = art(
    "................",
    ".....aaabbc.....",
    "....aXXXXXXc....",
    "....aaaabbcd....",
    ".....dddddd.....",
    ".....abbbcd.....",
    "...aaabbbbccd...",
    "..aabbbbbbbccd..",
    ".aabbbbbbbbbccd.",
    ".aabbbbbbbbbccd.",
    ".abbbbbbbbbbccd.",
    ".abbbbbbbbbcccd.",
    "..bbsbbsbbsccd..",
    "..sbssbsscsSsS..",
    "....sSssSSSS....",
    "................",
)
RAW_JAR_PALETTE = {**RAW_CLAY, "s": RAW_CLAY["c"], "S": RAW_CLAY["d"]}
JAR_PALETTE = {**FIRED_CLAY, **pal(s=(112, 58, 42), S=(70, 38, 32))}

# ---------------------------------------------------------------------------
# Civ items
# ---------------------------------------------------------------------------

BEAD_GREEN = pal(a=(188, 206, 176), b=(140, 164, 130), c=(100, 124, 96), d=(66, 86, 68), X=(28, 34, 28))
BEAD_CREAM = pal(a=(255, 250, 232), b=(232, 220, 188), c=(196, 180, 144), d=(146, 128, 96), X=(58, 46, 34))
BEAD = (".aab.", "aabbc", "abXXc", "bbXXd", ".ccd.")
CORD_LEFT = ("..a", ".b.", "ab.", ".ab")
CORD_RIGHT = ("..ab", "...a", "..b.", "..a.")

POTSHERD_PALETTE = {"k": K, **pal(a=(222, 134, 94), b=(188, 98, 64), c=(150, 72, 46), d=(98, 44, 30),
                                  y=(238, 186, 146), Y=(202, 144, 106))}
POTSHERD = art(
    "................",
    "....aaa.........",
    "...aabbbaa......",
    "...abdddbbbaaa..",
    "..aabaaadddbbby.",
    "..abbbbbaaaddby.",
    "..abdddbbbbaby..",
    ".aabaaadddbbby..",
    ".abbbbbbaaaddy..",
    ".abdddbbbbbay...",
    ".aybaaadddbYy...",
    "..yybbbbbYyY....",
    "...Yyybbyy......",
    ".....YyyY.......",
    "................",
    "................",
)

OCHRE_PALETTE = {"k": K, **pal(a=(226, 124, 76), b=(194, 84, 48), c=(156, 58, 36), d=(108, 38, 28), y=(240, 158, 104))}
OCHRE = art(
    "................",
    ".....aaab.......",
    "...ayaabbbc.....",
    "..aaabbbabbc....",
    ".aaybbbbbbbcc...",
    ".aabbbcbbyybccd.",
    ".abbabbbbcbbccd.",
    ".abbbyybbbbbccd.",
    ".bbcbbbbbbbccdd.",
    ".cbbbbbcbbcccd..",
    "..ccbcccccddd...",
    "....cccdddd.....",
    "................",
    "................",
    "................",
    "................",
)
# Powder rubbed off beside the lump, without an outline.
OCHRE_DUST = art(*["................"] * 12, "..............b.", ".....b....bbbbbc", "....bbabbabbbcb.", "......cbbcbbc...")

# ---------------------------------------------------------------------------
# Rockbreak items
# ---------------------------------------------------------------------------


def wooden_wedge(u: int, v: int) -> str | None:
    """Triangle in side view: split faces taper from the butt end down to the bottom-left edge."""
    half = (u + 14) * 0.27
    if not -12 <= u <= 9 or abs(v - 15) > half:
        return None
    if u >= 8:
        return "rq"[v % 4 < 2]
    if v - 15 < 2 - half:
        return "a"
    if v - 15 > half - 2:
        return "r"
    return "q" if v % 6 == 0 or (v % 6 == 3 and u % 8 < 3) else "p"


POWDER = {"k": K, **pal(_1=(104, 104, 114), _2=(70, 70, 78), _3=(48, 48, 54), _4=(32, 31, 36),
                        w=(214, 214, 210), y=(232, 212, 120))}
BLACK_POWDER = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......12.......",
    "......1w23......",
    ".....122322.....",
    "....2132y233....",
    "...123223324....",
    "..12y23233w34...",
    "..2232w3243343..",
    ".12332332433y34.",
    ".23w34y333434334",
    ".33433434w33443.",
    "................",
)

FUSE = {"k": K, **pal(a=(240, 236, 224), b=(206, 200, 184), c=(140, 132, 118), p=(84, 78, 80))}


def paint_fuse() -> Image.Image:
    """Two turns of thin cord with one frayed end leaving at the bottom right."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = x - 6.5, y - 6.5
            r = hypot(dx, dy)
            if 2.5 < r < 5.9:
                twist = (x + y) % 3 == 0 if dx * dy < 0 else (x - y) % 3 == 0
                px[x, y] = FUSE["c" if 3.9 <= r < 4.7 else "b" if twist or dx + dy > 5 else "a"]
    stamp(img, FUSE, ("ab....", ".ab.b.", "..aba.", "..babp", "...ap.", "..b..."), 9, 9)
    return outline(img)


DRILL = {**IRON, **pal(p=(196, 120, 250), P=(134, 66, 206), q=(236, 196, 255))}


def rock_drill(u: int, v: int) -> str | None:
    if u >= 12:
        return "w" if u == 13 and v == 15 else "whl"[v - 14] if u == 12 and 14 <= v <= 16 else None
    if u < -12 or not 14 <= v <= 16:
        return None
    if u >= 8:
        return "whl"[v - 14]
    if u % 8 in (2, 3, 4):
        return "qpP"[v - 14]
    return "hlm"[v - 14]


BLANK = {"k": K, **pal(a=(222, 208, 168), b=(194, 178, 138), c=(156, 140, 104), d=(112, 98, 70), e=(78, 68, 50))}
STONE_BLANK = art(
    "................",
    "................",
    "................",
    "......aaaaaa....",
    "...aaaabbbbaaa..",
    "..aabbbbabbbbbb.",
    ".aabbbcbbbbbbbb.",
    ".abbabbbbbbcbbc.",
    ".cabbbbbabbbbcd.",
    ".dcabbcbbbbcccd.",
    ".bddcccccccddde.",
    ".cbbdddddddbbc..",
    "..ecccbbbbbcccd.",
    "..deeccccccdee..",
    "....ddeeeedd....",
    "................",
)

SQUARED_STONE = art(
    "................",
    "................",
    ".....aaaaaaaaaa.",
    "....aabaabaaacd.",
    "...aabaabaaaccd.",
    "..aaaaaaaaadcdd.",
    ".abbbbbbbbbcddd.",
    ".abcbbcbbcbdcdd.",
    ".abbcbbcbbbddcd.",
    ".abbbbbbbbbcddd.",
    ".abcbbcbbcbdcd..",
    ".abbcbbcbbbdd...",
    ".abbbbbbbbbd....",
    ".cccccccccc.....",
    "................",
    "................",
)

CUT_STONE_SLAB = art(
    "................",
    "................",
    "................",
    "................",
    ".......aa.......",
    ".....aabbaa.....",
    "...aabbbbbbaa...",
    ".aabbbcbbbbbbaa.",
    ".aabbbbbbbcbbbd.",
    ".caabbbbbbbbbdd.",
    ".cccaabbcbbddde.",
    "..cccaabbddde...",
    "....cccadde.....",
    "......cce.......",
    "................",
    "................",
)

MILLSTONE_WHEEL = art(
    "................",
    ".....aaaaaa.....",
    "...aabbcbbbaa...",
    "..acbbbcbbbcba..",
    "..abcbbcbbcbbb..",
    ".abbbcbcbcbbbbc.",
    ".abbbbkkkkbbbbc.",
    ".bcccck..kccccc.",
    ".bbbbbk..kbbbbc.",
    ".bbbbbkkkkbbbcc.",
    ".cbbbcbcbbcbbcd.",
    "..cbcbbcbbbcbd..",
    "..dcbbbcbbbccd..",
    "...ddccccccdd...",
    ".....dddddd.....",
    "................",
)

# ---------------------------------------------------------------------------
# Knowledge items
# ---------------------------------------------------------------------------

SAMPLE_BAR = ("hhl", "hkm", "hlm", "hlm", "hlm", "hlm", "hlm", "hlm", "lmd")


def paint_sample_bars() -> Image.Image:
    img = pieces(
        (ROPE, ("...aabba...", ".aab...bba.", "ab.......ab", "b.........c", "a.........b", "b.........c"), 2, 1),
        (COPPER, SAMPLE_BAR, 2, 6),
        (BRONZE, SAMPLE_BAR, 6, 6),
        (TIN, SAMPLE_BAR, 10, 6),
    )
    # The cord runs through the holes near the top of the bars.
    for x, key in ((3, "b"), (5, "a"), (7, "b"), (9, "a"), (11, "b")):
        stamp(img, ROPE, (key,), x, 7)
    return img


TOUCH = {"k": K, **pal(a=(112, 114, 126), b=(66, 68, 78), c=(46, 47, 55), d=(30, 30, 37),
                       y=(255, 212, 84), Y=(204, 150, 40), w=(238, 242, 248), W=(162, 170, 184))}
TOUCHSTONE = art(
    "................",
    "................",
    "......aaaa......",
    "...aaabbbbbb....",
    "..aabbbbbbbyYc..",
    ".aabbbbbbyyYbbc.",
    ".abbbbbyyYbbbcc.",
    ".abbbyyYbbbwWcc.",
    ".abbyYbbbwwWbcd.",
    ".bbbbbbwwWbbccd.",
    ".bbbbwwWbbbcccd.",
    "..bbbWbbbbcccd..",
    "...cccbccccdd...",
    ".....ddddd......",
    "................",
    "................",
)

COAL = {"k": K, **pal(a=(118, 122, 138), b=(78, 80, 93), c=(54, 54, 64), d=(34, 33, 40))}
LAMP = {**FIRED_CLAY, **pal(o=(240, 112, 26), O=(255, 176, 56), y=(255, 240, 160))}
COAL_BLOCK = (
    ".aaaaaaaa",
    "abbbcbbcc",
    "aaaaaaacd",
    "bcccbcccd",
    "bccccccdd",
    "cccbccddd",
    "ddddddddd",
)


def paint_blowpipe_kit() -> Image.Image:
    img = pieces(
        (COAL, COAL_BLOCK, 1, 8),
        (LAMP, ("..o..", "..O..", ".oyO.", ".OyO.", "..y..", "abbbc", ".cdd."), 11, 8),
    )
    img.alpha_composite(bar(BRASS, [(1, 2), (3, 2), (10, 5), (11, 7)], "hm"))
    return img


def flame_wire(u: int, v: int) -> str | None:
    if u < -2:
        if u < -12 or not 13 <= v <= 17 or (u == -12 and v in (13, 17)):
            return None
        return "HHLMD"[v - 13]
    if u < 7 and v == 15:
        return "l"
    if u < 7 and v == 16:
        return "m"
    return None


WIRE_LOOP = (".hhl.", "h...l", "h...m", "l...m", ".lmm.")

CARD = {"k": K, **pal(a=(236, 176, 136), b=(206, 140, 100), c=(168, 104, 70), d=(120, 68, 46),
                      _1=(150, 30, 18), _2=(102, 16, 14), _3=(222, 58, 34), _4=(172, 32, 24), _5=(255, 152, 50), _6=(226, 104, 24),
                      _7=(255, 232, 110), _8=(240, 196, 60), _9=(255, 255, 250), _0=(246, 236, 206))}
FIRE_COLOUR_CARD = art(
    "................",
    "................",
    "................",
    "................",
    ".aaaaaaaaaaaaab.",
    ".bbbbbbbbbbbbbc.",
    ".11b33b55b77b99.",
    ".12b34b56b78b90.",
    ".12b34b56b78b90.",
    ".22b44b66b88b00.",
    ".bbbbbbbbbbbbbc.",
    ".cccccccccccccd.",
    "................",
    "................",
    "................",
    "................",
)

CONE = {"k": K, **pal(a=(252, 240, 214), b=(230, 212, 178), c=(192, 170, 134), d=(144, 122, 92),
                      _1=(212, 150, 110), _2=(176, 112, 78), _3=(130, 78, 54))}
PYROMETRIC_CONE = art(
    "................",
    ".........ab.....",
    ".........abc....",
    "........aabc....",
    "........abbc....",
    ".......aabbc....",
    ".......abbcc....",
    ".......abbcd....",
    "......aabbcd....",
    "......abbbcd....",
    "......abbccd....",
    "...11kabbbcdk1..",
    "..111kkkkkkk112.",
    ".11111111111122.",
    "..222222222233..",
    "................",
)

BALANCE_PALETTE = {**BRASS, **pal(D=(66, 42, 28), W=(98, 64, 40), H=(140, 96, 58))}
BALANCE = art(
    ".......kk.......",
    "......khlk......",
    ".kkkkkkhlkkkkkk.",
    "khhhhhhhllllllmk",
    ".kkkkkkhmkkkkkk.",
    "..k...khmk...k..",
    "..k...khmk...k..",
    ".k.k..khmk..k.k.",
    ".k.k..khmk..k.k.",
    "kkkkkkkhmkkkkkkk",
    "khhllkkhmkkhhllk",
    ".kmmk.khmk.kmmk.",
    "..kkkkkhmkkkkk..",
    "...kHHHHHHHWk...",
    "..kHWWWWWWWDDk..",
    "..kkkkkkkkkkkk..",
)

FLOAT = {**GLASS, **PAPER, **pal(t=(70, 60, 60), _1=(160, 164, 172), _2=(104, 108, 118), _3=(64, 66, 76), x=(206, 230, 236))}


def hydrometer(u: int, v: int) -> str | None:
    if u >= -1:
        if u > 12 or not 14 <= v <= 16:
            return None
        if u == 12:
            return "G" if v == 14 else "j"
        if v == 14:
            return "a"
        return "t" if u % 4 == 1 and v == 15 or u % 4 == 0 and v == 16 else "bc"[v - 15]
    # Bulb: ellipse along the diagonal with a lead-shot weight at its lower end.
    du, dv = (u + 5.5) / 5.6, (v - 15) / 5.2
    if du * du + dv * dv > 1:
        return None
    if u <= -7:
        x, y = (u + v) // 2, (v - u) // 2
        return "1" if x % 2 and y % 2 else "3" if v > 17 or not (x % 2 or y % 2) else "2"
    if v <= 11:
        return "G"
    if v == 12 and u in (-4, -6):
        return "G"
    return "g" if v < 17 else "j" if v < 19 else "J"


THERMO = {"k": K, **pal(G=(252, 255, 255), g=(214, 234, 240), j=(158, 188, 200), t=(74, 72, 82),
                        s=(248, 250, 255), S=(176, 182, 196), T=(112, 118, 136), e=(188, 212, 220))}


def thermometer(u: int, v: int) -> str | None:
    if u >= -6:
        if u > 12 or not 13 <= v <= 17:
            return None
        if v == 15:
            return "T" if u <= 5 else "e"
        if v == 16:
            return "t" if u % 4 == 0 else "g"
        return {13: "G", 14: "S" if u <= 4 else "g", 17: "j"}[v]
    # Mercury bulb: a round bead at the lower end.
    r = hypot(u + 8.5, v - 15)
    if r > 4.3:
        return None
    return "s" if v <= 13 else "S" if v <= 16 else "T"


LITMUS = {**PAPER, **pal(p=(250, 156, 168), P=(228, 98, 118), q=(178, 58, 82), u=(150, 182, 246), U=(92, 128, 220), V=(56, 82, 168))}
LITMUS_PAPER = art(
    "................",
    "...pP...........",
    "...pPkpP.uU.....",
    ".pPpPkpPkuUkuU..",
    ".pPpPkpPkuUkuUu.",
    ".pPpPkpPkuUkuUU.",
    ".pPpPkpPkuUkuUU.",
    ".pPpPkpPkuUkuUU.",
    ".qqqqkqqkVVkVVV.",
    ".aaaaaaaaaaaaab.",
    ".abbbbbbbbbbbbc.",
    ".abiIiiIbiIibbc.",
    ".abbbbbbbbbbbbc.",
    ".cccccccccccccd.",
    "................",
    "................",
)

DIAL = {**IRON, **pal(f=(250, 246, 230), F=(224, 216, 192), t=(84, 80, 84), r=(216, 50, 36), c=(60, 50, 48), C=(98, 82, 74))}
PYROMETER = art(
    "...kkkkk........",
    ".kkhhhhlkk......",
    ".khfftfflk......",
    "khffffffrlk.....",
    "khtffffrfmk.....",
    "khfffrrffmk.....",
    "khtffkrftmk.....",
    "klffffffFmk.....",
    ".klffffFmk......",
    ".kkmmmmmkkkkk...",
    "...kkCckkCCCck..",
    "....kCckCckkCck.",
    ".....kCCck.kCck.",
    "......kkk..khlk.",
    "...........khmk.",
    "...........klmk.",
)

REAGENT = {**GLASS, **PAPER, **pal(y=(255, 244, 158), Y=(236, 212, 92), z=(196, 164, 56), o=(186, 134, 84), O=(136, 90, 52))}
ASSAY_REAGENT = art(
    "................",
    "......ooO.......",
    "......oOO.......",
    ".....GGggj......",
    "......GgJ.......",
    "......GgJ.......",
    "....GGgggjJ.....",
    "...GgyyyyYjJ....",
    "...GyyyyYYzJ....",
    "...aaaaaabbc....",
    "...aiIiiIibc....",
    "...aIiibiIbc....",
    "...bbbbbbccc....",
    "...GyyYYYzzJ....",
    "....jzzzzzJ.....",
    "................",
)

ASSAY_SLIP = art(
    "................",
    "....aaaaaaaaa...",
    "...aaaaaaaaaab..",
    "...aiiIiiIaaab..",
    "...aaaaaaaaaab..",
    "...aiIiiaaiIib..",
    "...aaaaaaaaaab..",
    "...aiiIaaaiiIb..",
    "...aaaaaaaaaab..",
    "...aIiiIiaiIib..",
    "...aaaaaaaaaab..",
    "...aaaaaaIiiib..",
    "...abaaaaaaabb..",
    "...bbbabbbabb...",
    "....c.bbc.bc....",
    "................",
)

BOOK = {**ROPE, **pal(H=(196, 128, 76), L=(158, 94, 52), M=(118, 66, 36), D=(76, 40, 24),
                      p=(248, 236, 204), P=(206, 188, 148), x=(80, 80, 92), X=(38, 37, 44))}
NOTEBOOK = art(
    "................",
    "..HHHHHHHHHHL...",
    ".HLLLLLLaLLLMp..",
    ".HLMMMMMaMMLMP..",
    ".HMLLLLLbLLMMp..",
    ".HMLLLLkkkLMMP..",
    ".HMLLLkxxXkMMp..",
    ".aabaababaabbc..",
    ".HMLLkxxXkLMMP..",
    ".HMLLkxXkLLMMp..",
    ".HMLkxxXkLLMMP..",
    ".HMLkkkbLLLMMp..",
    ".HLMMMMMaMMLMP..",
    ".LLLLLLLbLLMDP..",
    "..MMMMMMMMMMMp..",
    "................",
)

# ---------------------------------------------------------------------------
# Blocks: plain grey rock, shared by the drill holes and the tennantite ore
# ---------------------------------------------------------------------------

ROCK = pal(a=(150, 150, 150), b=(130, 130, 130), c=(114, 114, 114), d=(98, 98, 98))
ROCK_MAP = art(
    "bbbaaabbbccbbbbb",
    "bbbbbbbbccccbbba",
    "abbbccbbbbbbbaaa",
    "bbbccccbbbbbbbbb",
    "bbbbbbbaaabbbccb",
    "cbbbbbaaaabbcdcc",
    "ccbbbbbbbbbbbccb",
    "bbbaabbbccbbbbbb",
    "bbaaaabcdccbbbab",
    "bbbbbbbbccbbbaaa",
    "bccbbbbbbbbbbbbb",
    "ccdccbbbaabbbbbc",
    "bccbbbbaaabbccbb",
    "bbbbbbbbbbbccdcb",
    "aabbbccbbbbbccbb",
    "abbbccccbaabbbbb",
)


def drilled(plug: Palette, lines: tuple[str, ...]) -> Image.Image:
    img = paint(ROCK, ROCK_MAP)
    rim = pal(r=(172, 172, 172), R=(160, 160, 160), s=(104, 104, 104), S=(90, 90, 90))
    stamp(img, rim, (".rrr.", "r...s", "r...s", "R...S", ".sSS."), 5, 5)
    stamp(img, plug, lines, 6, 6)
    return img


HOLE = pal(K=(14, 13, 14), J=(34, 32, 32), I=(52, 49, 48))
TAMP = pal(a=(168, 146, 116), b=(142, 120, 92), c=(116, 96, 72), f=(240, 234, 214))
EMBER = pal(Y=(255, 246, 170), y=(255, 196, 64), o=(244, 116, 28), r=(168, 48, 20), R=(120, 40, 24))
EMBER_HALO = (
    ".......",
    "..RrR..",
    ".RrorR.",
    ".royor.",
    ".RrorR.",
    "..RrR..",
    ".......",
)

ORE_GREY = pal(_1=(208, 212, 220), _2=(160, 165, 174), _3=(108, 111, 121), _4=(66, 68, 78), _5=(48, 49, 58))
ORE_BLEBS = (
    (1, 1, (".33..", "31234", "32344", ".445.")),
    (9, 0, ("33....", "31233.", ".42123", "..4434")),
    (6, 6, (".333..", "312133", "321234", "432344", ".4455.")),
    (0, 10, ("33..", "3123", "4234", ".45.")),
    (12, 7, (".33", "324", "244")),
    (11, 12, (".333.", "31223", "42344", ".445.")),
    (5, 13, ("33..", "4233", "..44")),
)


def paint_tennantite_ore() -> Image.Image:
    img = paint(ROCK, ROCK_MAP)
    for x, y, lines in ORE_BLEBS:
        stamp(img, ORE_GREY, lines, x, y)
    return img


# ---------------------------------------------------------------------------
# Blocks: forge hearth. The model is 12px tall, so sides show rows 4-15.
# ---------------------------------------------------------------------------

SOOT_DEPTH = (7, 6, 6, 7, 8, 7, 6, 6, 8, 9, 7, 6, 7, 7, 6, 8)


def paint_hearth_side() -> Image.Image:
    img = paint_bricks()
    px = img.load()
    for x, depth in enumerate(SOOT_DEPTH):
        for y in range(depth):
            px[x, y] = mix(px[x, y], (22, 18, 18), min(0.82, 0.28 + 0.16 * (depth - 1 - y)))
    return img


TUYERE = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "......zzzz......",
    ".....zaabbz.....",
    "....zabbbccz....",
    "...zabKKKKcdz...",
    "...zabKKKKcdz...",
    "...zbbKKKJcdz...",
    "...zbcKKJIddz...",
    "....zccddddz....",
    ".....zdddez.....",
    "......zzzz......",
)

RIM = pal(r=(206, 104, 72), s=(176, 78, 54), t=(138, 56, 40), u=(172, 80, 60), v=(142, 60, 46), w=(108, 44, 34),
          x=(222, 128, 84), y=(194, 98, 62), z=(152, 70, 46), n=(92, 72, 60), i=(30, 22, 20))
HEARTH_RIM = art(
    "rrrrnuuuunxxxxxn",
    "rsssnuvvvnxyyyyn",
    "stttnvwwwnyzzzzn",
    "nnnniiiiiiiinnnn",
    "xxyi........irrs",
    "xyzi........irst",
    "xyzi........irst",
    "yzzi........istt",
    "nnni........innn",
    "uuvi........iuuv",
    "uvwi........iuvw",
    "vwwi........ivww",
    "nnnniiiiiiiinnnn",
    "nrrrrrnxxxxnuuuu",
    "nrssssnxyyynuvvv",
    "nsttttnyzzznvwww",
)
ASH = pal(_1=(186, 182, 176), _2=(146, 142, 138), _3=(108, 104, 102))
ASH_SPECKS = ((4, 4, "2"), (5, 4, "1"), (6, 4, "2"), (4, 5, "2"), (11, 5, "2"), (11, 4, "3"), (6, 8, "2"), (7, 8, "1"), (8, 8, "2"),
              (7, 9, "3"), (11, 8, "2"), (4, 11, "2"), (5, 11, "3"), (4, 10, "3"), (10, 11, "2"), (11, 11, "1"), (11, 10, "2"))
GLOW = [FIRE[key] for key in "crRoOyY"]


def paint_hearth_top(lit: bool) -> Image.Image:
    img = paint_charcoal()
    px = img.load()
    if lit:
        shade = {CHARCOAL[key]: step for key, step in {"0": 1.6, "1": 1, "2": 0, "3": -0.6, "4": -1.8}.items()}
        for y in range(16):
            for x in range(16):
                heat = 6.4 - hypot(x - 7.5, y - 7.5) * 0.85 + shade[px[x, y]]
                px[x, y] = GLOW[max(0, min(6, round(heat)))]
    else:
        for x, y, key in ASH_SPECKS:
            px[x, y] = ASH[key]
    stamp(img, RIM, HEARTH_RIM, 0, 0)
    return img


# ---------------------------------------------------------------------------
# Blocks: anvils
# ---------------------------------------------------------------------------

GRANITE = pal(h=(212, 182, 166), a=(182, 142, 124), b=(156, 114, 97), c=(130, 92, 78), d=(98, 68, 58), w=(224, 212, 202), n=(74, 56, 52))


def paint_granite(seed: int, base: str, specks: str) -> Image.Image:
    img = Image.new("RGBA", (16, 16), GRANITE[base])
    px = img.load()
    rng = Random(seed)
    for key in specks:
        x, y = rng.randrange(16), rng.randrange(16)
        px[x, y] = GRANITE[key]
        if key in "abc" or rng.random() < 0.35:
            px[(x + 1) % 16, y] = GRANITE[key]
    return img


# The stone body is 14x12x14: sides show columns 1-14, rows 4-15.
ANVIL_SIDE = art(
    "................",
    "................",
    "................",
    "................",
    "hhhhahhhhhhahhhh",
    "haaaaaadaaaaaadc",
    "ha...ha....ha.cd",
    "h...hd....hd..cd",
    "ha...........dcd",
    "hc....h.....h.dn",
    "ha...hd....hd.cd",
    "h.............cd",
    "ha.h......h..ccd",
    "hahd.....hd...dd",
    "hccccdcccccdccdn",
    "dddnddddddndddnn",
)
ANVIL_TOP = art(
    "hhhhhhhhhhhhhhhh",
    "hhhhahhhhhhahhhd",
    "hh............cd",
    "hh............cd",
    "ha............cd",
    "hh............cd",
    "hh............cd",
    "hh............cd",
    "ha............cd",
    "hh............cd",
    "hh............cd",
    "hh............cd",
    "hh............cd",
    "ha............cd",
    "hacccdccccccdcdd",
    "dddddddddddddddd",
)
WORN = pal(_1=(228, 212, 200), _2=(208, 184, 170), _3=(172, 142, 128), _4=(120, 92, 82))
WORN_PATCH = (
    "...2222...",
    ".22112212.",
    "2114121122",
    "2114331112",
    "2211112412",
    "2141112341",
    "2143211122",
    "2211141122",
    ".21213422.",
    "...2222...",
)

FORGED = pal(_1=(146, 152, 164), _2=(112, 118, 130), _3=(90, 95, 106), _4=(70, 74, 85), _5=(48, 51, 60))
# Head rows 0-5, waist rows 6-11, foot rows 12-15; also used on the foot's top.
HAMMER_DENTS = ((1, 1), (6, 2), (11, 1), (14, 3), (3, 6), (9, 7), (13, 8), (0, 8), (5, 9), (2, 13), (8, 12), (12, 13))
WELD_SEAMS = ((5, "4545544545544545"), (11, "5445454455454545"))


def paint_iron_anvil() -> Image.Image:
    img = Image.new("RGBA", (16, 16), FORGED["3"])
    for x, y in HAMMER_DENTS:
        stamp(img, FORGED, (".44.", "4332", ".22."), x, y)
    stamp(img, FORGED, ("2122212221222122",), 0, 0)
    for y, seam in WELD_SEAMS:
        stamp(img, FORGED, (seam, "2322322322232232"), 0, y)
    stamp(img, FORGED, ("4454445444544454",), 0, 15)
    return img


FACE = pal(h=(232, 236, 242), a=(204, 209, 217), b=(178, 184, 194), c=(148, 154, 165), d=(104, 110, 121), K=(22, 22, 27), J=(42, 43, 50))
# The working face shows rows 3-12.
IRON_ANVIL_TOP = art(
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
    "hhhhhhhhhhhhhhhc",
    "hbbbabbbbbabbbbd",
    "hbbabbbcbabbbbbd",
    "habbbbbabbbdddbd",
    "hbbbbbabbbbdKKhd",
    "hbbcbabbbabdKKhd",
    "hbbbabbbabbbhhbd",
    "hbabbbbabbcbbbbd",
    "habbbcabbbbbbabd",
    "cddddddddddddddd",
    "cccccccccccccccc",
    "cccccccccccccccc",
    "cccccccccccccccc",
)

# Heat along the bar, from the centre outwards; the model shows columns 4-11.
HEAT = ((255, 240, 160), (255, 216, 92), (252, 160, 46), (212, 80, 24), (164, 46, 18), (128, 34, 18), (100, 28, 18), (84, 24, 18))


def paint_workpiece() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for y in range(16):
        for x in range(16):
            color = (*HEAT[int(abs(x - 7.5))], 255)
            # A lit upper edge and a cooler lower edge every four rows, plus scale flecks.
            if y % 4 == 3:
                color = mix(color, (255, 250, 210), 0.18)
            elif y % 4 == 2:
                color = mix(color, (96, 22, 10), 0.25)
            if (x * 5 + y * 3) % 17 == 0 and y % 4 != 3:
                color = mix(color, (90, 24, 14), 0.35)
            px[x, y] = color
    return img


# ---------------------------------------------------------------------------
# Blocks: quench oil pot (12x12x12: sides columns 2-13, rows 4-15)
# ---------------------------------------------------------------------------

POT = pal(a=(214, 150, 106), b=(180, 114, 76), c=(146, 88, 57), d=(108, 62, 41), e=(72, 40, 28),
          o=(44, 27, 14), O=(82, 50, 18), q=(142, 92, 30), Q=(194, 138, 52), y=(250, 220, 146))
QUENCH_SIDE = art(
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
    "aaaaaaaaaaaabbbc",
    "bbabbbbbbbbbccdd",
    "dddoOddoOdddoOee",
    "ccaoObboObbcoodd",
    "bbaoobbooobbcodd",
    "bbaaobbbOobbccdd",
    "bbabobbboobcccdd",
    "bbabbbcbbobbccdd",
    "bbabbbbbbbbbccdd",
    "bbabcbbbbbbcccdd",
    "ccbbbbbbcbbcccdd",
    "dddddddddddddeee",
)
QUENCH_TOP = art(
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
    "bbaaaaaaaaaaabbb",
    "bbabbbbbbbbbbcbb",
    "bbabeeeeeeeebcbb",
    "bbabeooooooObcbb",
    "bbabeoOOOOOOacbb",
    "bbabeoOyyQOOacbb",
    "bbabeoOyQqOOacbb",
    "bbabeoOQqOOOacbb",
    "bbabeoOOOOOqacbb",
    "bbabeOOOOOqqacbb",
    "bbabbaaaaaaaacbb",
    "bbbccccccccccdbb",
    "bbbbbbbbbbbbbbbb",
    "bbbbbbbbbbbbbbbb",
)
QUENCH_BOTTOM = art(
    "ccccccccccccccc" "c",
    "cbbbbbbbbbbbbbbc",
    "cbbbbbcbbbbbbbbc",
    "cbbdddddddddcbbc",
    "cbdcccccccccacbc",
    "cbdcbbbbbbbcabbc",
    "cbdcbbbcbbbcabbc",
    "cbdcbbbbbbbcabbc",
    "cbdcbcbbbbbcabbc",
    "cbdcbbbbbcbcabbc",
    "cbdcbbbbbbbcabbc",
    "cbdcccccccccabbc",
    "cbcaaaaaaaaaabbc",
    "cbbbbbbbbcbbbbbc",
    "cbbcbbbbbbbbbbbc",
    "cccccccccccccccc",
)

# ---------------------------------------------------------------------------
# Blocks: rubble, timber, masonry
# ---------------------------------------------------------------------------

RUBBLE = pal(s=(184, 184, 180), t=(152, 152, 148), o=(122, 122, 118), n=(92, 92, 88), _0=(40, 39, 37), _1=(58, 56, 53))
RUBBLE_STONES = {
    "A": (".sss..", "stttto", "sttoon", ".tooon", "..nn.."),
    "B": ("..ss.", ".stto", "sttoo", "ttoon", ".onn."),
    "C": ("ssss...", "sttttoo", ".ttooon", "..oonn."),
    "D": (".ss.", "stto", "toon", ".nn."),
    "E": ("ss.", "ston", ".on."),
    "F": ("ss", "tn"),
}


def paint_rubble() -> Image.Image:
    img = Image.new("RGBA", (16, 16), RUBBLE["0"])
    px = img.load()
    for x, y in ((6, 2), (12, 6), (5, 9), (9, 14), (0, 5), (15, 11), (4, 15), (10, 9)):
        px[x, y] = RUBBLE["1"]
    for name, x, y in (
        ("A", 0, 0), ("D", 6, 0), ("C", 10, 1), ("E", 7, 4), ("B", 1, 5), ("D", 11, 5), ("F", 15, 5), ("C", 5, 8),
        ("B", 12, 9), ("D", 0, 10), ("A", 4, 12), ("E", 10, 12), ("F", 1, 14), ("F", 10, 15), ("E", 13, 14),
    ):
        stamp(img, RUBBLE, RUBBLE_STONES[name], x, y)
    return img


TIMBER = pal(a=(222, 188, 134), b=(200, 162, 108), c=(176, 138, 88), d=(142, 106, 64), e=(98, 68, 40), f=(66, 44, 27))
# The prop shows columns 5-10; the beam shows rows 0-5 and 4-11.
TIMBER_SIDE = art(
    "bacbbabbcbabbdcb",
    "bacbbabbcbabbdcb",
    "bacdbabccbabbdca",
    "bbcdbacddcabbdca",
    "bbcdbcdefdcbbcca",
    "bbcdbcdeedcabcba",
    "bacdbacddcaabcbb",
    "bacbbabccbaabcbb",
    "bacbbabbbbabbcbb",
    "bacbdabbcbebbcbb",
    "cacbdbabcbebbcdb",
    "cdcbdbabcbebadeb",
    "cdcbbbabcbdbadeb",
    "bdcbbabbcbdbacdb",
    "bacbbabbcbabbccb",
    "bacbbabbcbabbdcb",
)


def paint_timber_end() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, (y - 7.5) * 1.05
            r = hypot(dx, dy)
            if min(x, y) == 0 or max(x, y) == 15:
                key = "f" if (x + y) % 5 else "e"
            elif r < 1:
                key = "e"
            elif r > 9:
                key = "d"
            elif int(r + 0.2) % 2:
                key = "a" if dx + dy < 0 else "b"
            else:
                key = "c" if r < 6 else "d"
            px[x, y] = TIMBER[key]
    # Drying checks run out from the pith.
    for x, y in ((8, 6), (9, 5), (9, 4), (10, 3), (6, 8), (5, 9), (4, 9)):
        px[x, y] = TIMBER["e"]
    return img


MASONRY = pal(a=(218, 214, 204), b=(190, 187, 178), c=(164, 161, 153), d=(130, 127, 120), m=(76, 74, 72), n=(60, 58, 57))
# Course joints as x at the course's mid height; they lean away from the crown of the arch.
ARCH_JOINTS = ((3, 11), (0, 7), (4, 13))
ARCH_HEIGHTS = (5, 5, 6)
CHIPS = ((3, 2), (9, 3), (13, 6), (5, 7), (9, 9), (1, 12), (11, 13), (7, 13), (14, 1), (2, 6))


def paint_masonry_arch() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    joint = [[False] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            # Courses sag by 3px towards the springing of the arch.
            v = (y - round((x - 7.5) ** 2 / 56.25 * 3)) % 16
            course = 0
            while v >= ARCH_HEIGHTS[course]:
                v -= ARCH_HEIGHTS[course]
                course += 1
            height = ARCH_HEIGHTS[course]
            joints = {round(j + (j - 7.5) * 0.09 * (v - height / 2)) % 16 for j in ARCH_JOINTS[course]}
            joint[y][x] = v == height - 1 or x in joints
    for y in range(16):
        for x in range(16):
            if joint[y][x]:
                key = "n" if joint[(y - 1) % 16][x] and joint[(y + 1) % 16][x] else "m"
            elif joint[(y - 1) % 16][x]:
                key = "a"
            elif joint[(y + 1) % 16][x] or joint[y][(x + 1) % 16]:
                key = "d" if joint[(y + 1) % 16][x] and joint[y][(x + 1) % 16] else "c"
            else:
                key = "a" if joint[y][(x - 1) % 16] else "b"
            px[x, y] = MASONRY[key]
    for x, y in CHIPS:
        if not joint[y][x]:
            px[x, y] = MASONRY["c"]
    return img


# ---------------------------------------------------------------------------
# Blocks: assay bench (14px tall: sides show rows 2-15)
# ---------------------------------------------------------------------------

BENCH = {**BOARD, **pal(k=(44, 30, 22), h=(255, 232, 136), l=(224, 180, 68), m=(166, 120, 38),
                        w=(246, 232, 200), v=(192, 170, 130), X=(50, 38, 32), x=(30, 22, 20),
                        G=(226, 244, 246), g=(160, 200, 208), y=(240, 212, 96), Y=(196, 158, 56),
                        r=(216, 96, 80), R=(160, 56, 50), u=(110, 152, 226), U=(66, 98, 170),
                        z=(38, 26, 20), Z=(56, 39, 28), i=(178, 184, 194), I=(118, 124, 136))}
BENCH_TOP = art(
    "aabaaaaabaaaaaab",
    "bGgkGgkGgkGgkbbb",
    "bgykgrkgukgYkbcb",
    "bkkkkkkkkkkkkbbb",
    "eedeeeeeedeeeeee",
    "aahhhaaabaahhhaa",
    "bhmmmlbhlbhmmmlb",
    "bhmmmlhhllhmmmlb",
    "blmmmmklmklmmmmk",
    "bblllkkkkkblllkk",
    "eeekkkeeeeeekkke",
    "aabaaaabaakkkkaa",
    "bbbcbbbbbkwwwvkb",
    "bcbbbbcbbkwxXvkb",
    "bbbbbbbbbkvXXvkc",
    "eeeedeeeeekkkkee",
)
BENCH_SIDE = art(
    "aabaaaaabaaaaaab",
    "aabaaaaabaaaaaab",
    "aaaabaaaaaabaaaa",
    "bbcbbbbbbcbbbbcb",
    "eeeeeeeeeeeeeeee",
    "eabczzzzzzzzabce",
    "eabcGzzzzzzzabce",
    "eabcgzzGzzzzabce",
    "eabcrRzgziiIabce",
    "ebbcrRzuUziZabce",
    "eabcrRzuUzIzabce",
    "eabcyYzuUzIzabce",
    "eabbaaaaaaaaabce",
    "eabceeeeeeeeabce",
    "eabcZZZZZZZZabce",
    "eccdZZZZZZZZccde",
)
BENCH_BOTTOM = art(
    "cddcccdccccdcddc",
    "daabccccccccaabd",
    "daabkcdccccdaabk",
    "dbbckccccccdbbck",
    "ekkkkeeeeeeeekkk",
    "ccccccdccccccccc",
    "cdccccccccddcccc",
    "ccccdcccccccccdc",
    "cccccccddccccccc",
    "eeeeeeeeeeeeeeee",
    "cccdcccccccdcccc",
    "ccccccccdccccccc",
    "daabcdccccccaabd",
    "daabkcccdcccaabk",
    "dbbckcccccccbbck",
    "ekkkkeeeeeeeekkk",
)


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_items() -> dict[str, Image.Image]:
    heads = {"pickaxe": COPPER_PICKAXE_HEAD, "axe": COPPER_AXE_HEAD, "shovel": COPPER_SHOVEL_HEAD,
             "hoe": COPPER_HOE_HEAD, "knife": COPPER_KNIFE_HEAD}
    tools = {"pickaxe": COPPER_PICKAXE, "axe": COPPER_AXE, "shovel": COPPER_SHOVEL, "hoe": COPPER_HOE, "knife": COPPER_KNIFE}
    forge = {
        "iron_bloom": item(BLOOM, IRON_BLOOM),
        "wrought_iron_bar": item(IRON, WROUGHT_IRON_BAR),
        "iron_plate": item(IRON, IRON_PLATE),
        "iron_pipe": item(IRON, IRON_PIPE),
        "iron_nails": IRON_NAILS,
        "iron_chain": paint_iron_chain(),
        "iron_scrap": pieces((SCRAP, SCRAP_BIG, 1, 1), (SCRAP, SCRAP_LONG, 8, 6), (SCRAP, SCRAP_SMALL, 3, 11)),
        "wooden_tongs": paint_wooden_tongs(),
        "iron_tongs": paint_iron_tongs(),
        "punch": item(IRON_TOOL, PUNCH),
        "carburising_box": item(BOX, CARBURISING_BOX),
        **{f"iron_{kind}_head": paint(IRON, lines) for kind, lines in heads.items()},
        "iron_saw_head": item(IRON, SAW_HEAD),
        "iron_file_head": diagonal(IRON, file_head),
        "iron_chisel_head": diagonal(IRON, chisel_head),
        "iron_hammer_head": item(IRON, HAMMER_HEAD),
        **{f"iron_{kind}": paint(IRON_TOOL, lines) for kind, lines in tools.items()},
        "iron_saw": item(IRON_TOOL, SAW),
        "iron_file": diagonal(IRON_TOOL, file_tool),
        "iron_chisel": diagonal(IRON_TOOL, chisel_tool),
        "forging_hammer": item(IRON_TOOL, FORGING_HAMMER),
    }
    bronze = {
        "tin_concentrate": paint(TIN_SAND, ORE_CONCENTRATE),
        "tin_ingot": item(TIN, INGOT),
        "bronze_ingot": item(BRONZE, INGOT),
        "tennantite_chunk": item(TENNANTITE, TENNANTITE_CHUNK),
        "raw_jar": item(RAW_JAR_PALETTE, JAR),
        "jar": item(JAR_PALETTE, JAR),
    }
    ochre = item(OCHRE_PALETTE, OCHRE)
    stamp(ochre, OCHRE_PALETTE, OCHRE_DUST, 0, 0)
    civ = {
        "stone_bead": pieces((ROPE, CORD_LEFT, 1, 11), (ROPE, CORD_RIGHT, 10, 0),
                             (BEAD_GREEN, BEAD, 1, 7), (BEAD_GREEN, BEAD, 10, 3), (BEAD_CREAM, BEAD, 6, 7)),
        "potsherd": item(POTSHERD_PALETTE, POTSHERD),
        "ochre": ochre,
    }
    rockbreak = {
        "wooden_wedge": diagonal(SPLIT_WOOD, wooden_wedge),
        "black_powder": item(POWDER, BLACK_POWDER),
        "fuse": paint_fuse(),
        "creative_rock_drill": diagonal(DRILL, rock_drill),
        "stone_blank": item(BLANK, STONE_BLANK),
        "squared_stone": item(DRESSED, SQUARED_STONE),
        "cut_stone_slab": item(DRESSED, CUT_STONE_SLAB),
        "millstone_wheel": item(DRESSED, MILLSTONE_WHEEL),
    }
    wire = diagonal(IRON_TOOL, flame_wire)
    wire.alpha_composite(pieces((IRON, WIRE_LOOP, 10, 1)))
    knowledge = {
        "sample_bars": paint_sample_bars(),
        "touchstone": item(TOUCH, TOUCHSTONE),
        "blowpipe_kit": paint_blowpipe_kit(),
        "flame_test_wire": wire,
        "fire_colour_card": item(CARD, FIRE_COLOUR_CARD),
        "pyrometric_cone": item(CONE, PYROMETRIC_CONE),
        "balance": paint(BALANCE_PALETTE, BALANCE),
        "hydrometer": diagonal(FLOAT, hydrometer),
        "litmus_paper": item(LITMUS, LITMUS_PAPER),
        "mercury_thermometer": diagonal(THERMO, thermometer),
        "pyrometer": paint(DIAL, PYROMETER),
        "assay_reagent": item(REAGENT, ASSAY_REAGENT),
        "assay_slip": item(PAPER, ASSAY_SLIP),
        "notebook": item(BOOK, NOTEBOOK),
    }
    return forge | bronze | civ | rockbreak | knowledge


def build_blocks() -> dict[str, Image.Image]:
    hearth_side = paint_hearth_side()
    anvil_side = paint_granite(7, "b", "aaaaaaaaaaaaccccccccccccddddddwwwwwwwwwnnnnnnn")
    stamp(anvil_side, GRANITE, ANVIL_SIDE, 0, 0)
    anvil_top = paint_granite(11, "a", "bbbbbbbbbbbbbbcccccchhhhhhhhhwwwwwwwwnnnnn")
    stamp(anvil_top, GRANITE, ANVIL_TOP, 0, 0)
    stamp(anvil_top, WORN, WORN_PATCH, 3, 3)
    drill_lit = drilled(TAMP, ("aab", "bbb", "bbc"))
    stamp(drill_lit, EMBER, EMBER_HALO, 4, 4)
    stamp(drill_lit, EMBER, ("Y",), 7, 7)
    return {
        "forge_hearth_side": hearth_side,
        "forge_hearth_front": over(hearth_side, FURNACE, TUYERE),
        "forge_hearth_top": paint_hearth_top(lit=False),
        "forge_hearth_top_lit": paint_hearth_top(lit=True),
        "stone_anvil_side": anvil_side,
        "stone_anvil_top": anvil_top,
        "iron_anvil": paint_iron_anvil(),
        "iron_anvil_top": paint(FACE, IRON_ANVIL_TOP),
        "workpiece": paint_workpiece(),
        "quench_oil_side": paint(POT, QUENCH_SIDE),
        "quench_oil_top": paint(POT, QUENCH_TOP),
        "quench_oil_bottom": paint(POT, QUENCH_BOTTOM),
        "tennantite_ore": paint_tennantite_ore(),
        "rubble": paint_rubble(),
        "drill_hole": drilled(HOLE, ("KKK", "KKJ", "KJI")),
        "drill_hole_tamped": drilled(TAMP, ("aab", "bfb", "bbc")),
        "drill_hole_lit": drill_lit,
        "timber_prop_side": paint(TIMBER, TIMBER_SIDE),
        "timber_prop_end": paint_timber_end(),
        "masonry_arch": paint_masonry_arch(),
        "assay_bench_top": paint(BENCH, BENCH_TOP),
        "assay_bench_side": paint(BENCH, BENCH_SIDE),
        "assay_bench_bottom": paint(BENCH, BENCH_BOTTOM),
    }


def main() -> None:
    items, blocks = build_items(), build_blocks()
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, blocks)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    for suffix, group in (("", items), ("_blocks", blocks)):
        sheet = PREVIEW / f"atlas_forge_group{suffix}.png"
        save(atlas(list(group.items())), sheet)
        print(f"wrote {len(group)} textures; atlas {sheet.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

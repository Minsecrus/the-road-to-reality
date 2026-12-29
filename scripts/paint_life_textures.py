#!/usr/bin/env python3
"""Paint the TRTR life module (docs/020) 16x16 textures.

Run:  python scripts/paint_life_textures.py
Writes every texture listed in scripts/texture_requests/life.md as RGBA PNG under
src/main/resources/assets/trtr/textures/ and labelled preview sheets at
scripts/_texture_inspect/atlas_life_*.png.

Same conventions as paint_m2_textures.py: hand-placed character maps, 3-5 shades
per material, light from the top left. Item maps here hold only the interior; the
1px black outline is added by `outline`. Everything is deterministic.
"""

from __future__ import annotations

import math
import random
import re

from PIL import Image

from paint_m2_textures import (
    FIRED_CLAY, GRASS, HIDE, LEATHER, RAW_CLAY, ROPE, SCRAPED, SPLIT_WOOD,
    art, atlas, over, paint_bricks, pal, stamp,
)
from paint_textures import BLOCK, CLEAR, FIBER, FLINT, ITEM, K, PREVIEW, ROOT, STONE, WOOD, paint, save

RGBA = tuple[int, int, int, int]
Palette = dict[str, RGBA]
REQUESTS = ROOT / "scripts" / "texture_requests" / "life.md"


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def ramp(*shades: tuple[int, int, int], **extra: tuple[int, int, int]) -> Palette:
    """Digits 1..n, light to dark, plus named accents."""
    return {"k": K, **{str(i): (*rgb, 255) for i, rgb in enumerate(shades, 1)}, **pal(**extra)}


def outline(img: Image.Image) -> Image.Image:
    """Black pixel on every transparent pixel that touches the sprite edge-on."""
    src, out = img.load(), img.copy()
    px = out.load()
    for y in range(16):
        for x in range(16):
            if src[x, y][3]:
                continue
            for i, j in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if 0 <= i < 16 and 0 <= j < 16 and src[i, j][3]:
                    px[x, y] = K
                    break
    return out


def item(palette: Palette, *lines: str) -> Image.Image:
    return outline(paint(palette, art(*lines)))


def pile(palette: Palette, *parts: tuple[tuple[str, ...], int, int]) -> Image.Image:
    """Small maps layered back to front, each with its own outline."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    for lines, x, y in parts:
        layer = Image.new("RGBA", (16, 16), CLEAR)
        clip(layer, palette, lines, x, y)
        img.alpha_composite(outline(layer))
    return img


def clip(img: Image.Image, palette: Palette, lines: tuple[str, ...], x0: int, y0: int, wrap: bool = False) -> None:
    """Draw a small map, cut off at the tile edge (optionally wrapping sideways only)."""
    px = img.load()
    for dy, line in enumerate(lines):
        for dx, ch in enumerate(line):
            x, y = x0 + dx, y0 + dy
            if wrap:
                x %= 16
            if ch != "." and 0 <= x < 16 and 0 <= y < 16:
                px[x, y] = palette[ch]


def mirror(lines: tuple[str, ...]) -> tuple[str, ...]:
    return tuple(line[::-1] for line in lines)


def stroke(img: Image.Image, color: RGBA, *points: tuple[int, int]) -> None:
    """1px polyline."""
    px = img.load()
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        steps = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(steps + 1):
            px[round(x0 + (x1 - x0) * i / steps), round(y0 + (y1 - y0) * i / steps)] = color


def grown(palette: Palette, *parts: tuple[tuple[str, ...], int, int]) -> Image.Image:
    """Crop sprite: plants stamped back to front, wrapping sideways, no outline."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    for lines, x, y in parts:
        clip(img, palette, lines, x, y, wrap=True)
    return img


# ---------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------

BONE = ramp((252, 246, 226), (232, 220, 188), (202, 186, 148), (156, 138, 102))
BARK = ramp((156, 118, 84), (120, 87, 60), (88, 61, 41), (58, 39, 27),
            p=(232, 194, 142), q=(206, 162, 108), r=(168, 122, 78),
            c=(222, 200, 142), C=(162, 136, 82))
LEATHERS = {**LEATHER, "k": K, "s": (232, 204, 150, 255), "S": (186, 152, 100, 255),
            "r": ROPE["a"], "R": ROPE["c"], **WOOD}
CLOTH = ramp((250, 246, 234), (230, 222, 202), (202, 192, 168), (160, 150, 126), (118, 108, 90))
STRAW = {**GRASS}
WITHE = ramp((178, 166, 88), (136, 128, 60), (100, 90, 44), (66, 56, 32), (40, 34, 22))
GOURD = ramp((246, 216, 156), (222, 182, 114), (188, 144, 82), (142, 102, 56), s=(108, 98, 48), S=(74, 66, 34))
TOOLS = {**FLINT, **WOOD, **FIBER}


# ---------------------------------------------------------------------------
# Items: raw materials
# ---------------------------------------------------------------------------

def sinew() -> Image.Image:
    return item(
        ramp((255, 244, 236), (242, 216, 206), (214, 176, 166), (166, 124, 118)),
        "................",
        ".....112222.....",
        "...1121123322...",
        "..112332222333..",
        "..123.....2232..",
        ".1213......3123.",
        ".1223......2133.",
        ".2123......3123.",
        ".1232......2133.",
        ".2213.....21233.",
        "..22312211223 3.".replace(" ", "3"),
        "..322311232334..",
        "....333333.2134.",
        "...........3.12.",
        "............4.3.",
        "................",
    )


def horn() -> Image.Image:
    return item(
        ramp((250, 238, 208), (226, 204, 162), (188, 156, 112), (132, 96, 64), (82, 55, 39), (46, 32, 27)),
        "................",
        "............6...",
        "............66..",
        "............56..",
        "............566.",
        "...........4556.",
        "...........4556.",
        "..........34556.",
        ".........234456.",
        "..11...2233456..",
        ".112122223344...",
        ".32112222334....",
        ".332222333 4....".replace(" ", "4"),
        "..3322333.......",
        "................",
        "................",
    )


def bark() -> Image.Image:
    return item(
        BARK,
        "................",
        "...12.....112...",
        "..1123qr.12233..",
        "..2123pqr12334..",
        "..1223pqr21234..",
        "..1133ppq12334..",
        "..2123pqr22134..",
        "..1223pqr12234..",
        "..1132ppr12334..",
        "..2123pqr21234..",
        "..1223pqq12134..",
        "..1233ppr12334..",
        "..1123pqr22234..",
        "...233qqr1234...",
        "....3..rr.33....",
        "................",
    )


def resin() -> Image.Image:
    return item(
        ramp((255, 244, 178), (255, 206, 88), (234, 154, 42), (190, 104, 24), (132, 64, 16)),
        "................",
        ".......3........",
        "......323.......",
        "......3234......",
        ".....32334......",
        ".....311334.....",
        "....32113334....",
        "...322133334....",
        "...321233 3344..".replace(" ", "3"),
        "..3212333323344.",
        "..3223333223344.",
        "..3333332223344.",
        "..4333322233445.",
        "...44333333445..",
        ".....4445555....",
        "................",
    )


def ochre() -> Image.Image:
    return item(
        ramp((230, 134, 78), (198, 90, 48), (156, 62, 35), (108, 40, 26), o=(246, 178, 82)),
        "................",
        "......1112......",
        "....111o2223....",
        "...1121223334...",
        "..1122233o1233..",
        "..12o23321123344",
        ".11223321122o34.",
        ".122332112233344",
        ".2233o1122333 4.".replace(" ", "4"),
        ".22333322333o44.",
        "..3333233 3444..".replace(" ", "3"),
        "...44333444.....",
        "......44........",
        "..12.......122..",
        "..34...o3..344..",
        "................",
    )


def withe() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    for key, points in (
        ("3", ((1, 10), (7, 8), (10, 1))),
        ("2", ((5, 14), (8, 8), (14, 6))),
        ("3", ((3, 14), (7, 8), (14, 4))),
        ("2", ((1, 12), (7, 8), (12, 1))),
        ("1", ((2, 13), (7, 7), (13, 2))),
        ("1", ((6, 9), (9, 5))),
        ("2", ((7, 9), (10, 6))),
        ("3", ((8, 9), (11, 6))),
    ):
        stroke(img, WITHE[key], *points)
    img = outline(img)
    for x, y, key in ((6, 6, "b"), (7, 7, "a"), (8, 8, "b"), (9, 9, "c"), (7, 6, "a"), (8, 7, "b"), (9, 8, "c")):
        img.putpixel((x, y), ROPE[key])
    return img


PITCH = {**WOOD, **ramp((196, 184, 180), (92, 74, 66), (60, 45, 41), (38, 28, 27))}


def pitch_glue() -> Image.Image:
    return item(
        PITCH,
        "................",
        "........2222....",
        ".......211223...",
        "......21122333..",
        "......21223334..",
        "......22233334..",
        "......22333344..",
        ".......3333144..",
        ".......334444...",
        "......HL4434....",
        ".....HLM..4.....",
        "....HLM.........",
        "...HLM..........",
        "..HLM...........",
        "..LM............",
        "................",
    )


# ---------------------------------------------------------------------------
# Items: flint and stone tools
# ---------------------------------------------------------------------------

def spear_point() -> Image.Image:
    return item(
        FLINT,
        "................",
        ".......hm.......",
        "......hlmm......",
        "......hlmd......",
        ".....hhlmmd.....",
        ".....lhlmdm.....",
        "....hhllmmmd....",
        "....lhhlmdmd....",
        "....hhllmmdd....",
        "....lhhlmdmd....",
        "....hhllmmmd....",
        ".....lhlmdm.....",
        ".....hhlmmd.....",
        "......hlmd......",
        "......llmd......",
        "................",
    )


def arrowhead() -> Image.Image:
    return item(
        FLINT,
        "................",
        "................",
        ".......hm.......",
        ".......hm.......",
        "......hlmd......",
        "......hlmd......",
        ".....hhlmmd.....",
        ".....hllmdd.....",
        "....hhhlmmmd....",
        "....hllhmdmd....",
        "...hhlllmmmmd...",
        "...hll.lm.mdd...",
        "...hl..lm..md...",
        ".......hd.......",
        "................",
        "................",
    )


def flint_scraper() -> Image.Image:
    return item(
        FLINT,
        "................",
        "................",
        "................",
        "......hhhll.....",
        "....hhhllllmm...",
        "...hhllllhllmm..",
        "..hhlllhhlllmm..",
        "..hlllhhllllmmm.",
        ".hhllhhllllmmmm.",
        ".hlllhlllllmmmd.",
        ".hlllllllmmmmmd.",
        ".hhmhhmhhmhhmdd.",
        "..hmmhmmhmmhmd..",
        "...ddmddmddmd...",
        "................",
        "................",
    )


def hand_axe() -> Image.Image:
    return item(
        {**FLINT, **pal(c=(222, 212, 186), C=(178, 164, 136), D=(134, 120, 98))},
        "................",
        "............hh..",
        "..........hhlm..",
        ".........hllmm..",
        ".......hhlhmmd..",
        "......hlllhmmd..",
        ".....hllhlmdm...",
        "....hhlllhmmmd..",
        "...hhlhllmmdmd..",
        "..hhllhlhmmmd...",
        "..hllllhmmdmd...",
        ".chlhllmmmmd....",
        ".cclhmmmdmmd....",
        ".cCcCmmmmdd.....",
        "..CCDDmddd......",
        "................",
    )


def flint_spear() -> Image.Image:
    return item(
        TOOLS,
        "..............hh",
        "............hhlm",
        "...........hhlmm",
        "...........hlmmd",
        "..........hllmd.",
        "..........glmd..",
        ".........gfed...",
        "........Hgfe....",
        ".......HMe......",
        "......HM........",
        ".....HM.........",
        "....HM..........",
        "...HM...........",
        "..HM............",
        ".HM.............",
        "HM..............",
    )


def spear_thrower() -> Image.Image:
    return item(
        {**TOOLS, **BONE},
        "................",
        ".........11.....",
        ".........123....",
        "..........1231..",
        "...........1233.",
        "..........g1233.",
        ".........gfe33..",
        "........HgeM....",
        ".......HLM......",
        "......HLM.......",
        ".....HLM........",
        "....HLM.........",
        "...gfM..........",
        "..HgeM..........",
        "..LMM...........",
        "................",
    )


GROUND = ramp((222, 230, 214), (172, 188, 166), (130, 148, 128), (94, 111, 95), (62, 75, 66))


def rough_stone_axe() -> Image.Image:
    return item(
        {**STONE, **WOOD, **FIBER},
        "................",
        "....ss.......HL.",
        "...sstos....HLM.",
        "..sstttot..HLM..",
        "..stosttogfLM...",
        ".sttttnogfeM....",
        ".stottogfeno....",
        "..tttogfettoon..",
        ".stnt.HLMotono..",
        ".sto.HLM.nonnc..",
        "..n.HLM...nnc...",
        "...HLM..........",
        "..HLM...........",
        ".HLM............",
        ".LM.............",
        "................",
    )


def ground_stone_axe() -> Image.Image:
    return item(
        {**GROUND, **WOOD, **FIBER},
        "................",
        "....111......HL.",
        "...11222....HLM.",
        "..112223...HLM..",
        ".11222233gfLM...",
        ".1122233gfeM....",
        ".112233gfe33....",
        ".12223gfe2334...",
        ".1223.HLM3344...",
        "..13.HLM..445...",
        "....HLM.........",
        "...HLM..........",
        "..HLM...........",
        ".HLM............",
        ".LM.............",
        "................",
    )


def bone_needle() -> Image.Image:
    return item(
        BONE,
        "................",
        "............11..",
        "...........1.23.",
        "...........123..",
        "..........123...",
        ".........123....",
        "........123.....",
        ".......12.......",
        "......12........",
        ".....12.........",
        "....12..........",
        "...12...........",
        "..12............",
        ".12.............",
        ".2..............",
        "................",
    )


def digging_stick() -> Image.Image:
    return item(
        {**WOOD, **pal(b=(96, 60, 34), c=(74, 62, 58), C=(44, 36, 35), x=(26, 21, 21))},
        "..............c.",
        ".............cC.",
        "............cCx.",
        "...........cCCx.",
        "..........bcCx..",
        ".........HbbC...",
        "........HLLMb...",
        "..HL...HLLMM....",
        "..LLL.HLLMM.....",
        "...LMHLLMM......",
        "....HLLMM.......",
        "...HLLMM........",
        "..HLLMM.........",
        ".HLLMM..........",
        ".LLMM...........",
        "..MM............",
    )


# ---------------------------------------------------------------------------
# Items: containers and heat
# ---------------------------------------------------------------------------

def water_skin() -> Image.Image:
    return item(
        LEATHERS,
        "................",
        "......abc.......",
        ".....aabbc......",
        ".....rRrRr......",
        "......bbc.rR....",
        ".....abbbc.R....",
        "....aabbbbs.....",
        "...aabbbbbcd....",
        "..aaabbbbbcs....",
        "..aabbbbbbbcd...",
        ".aaabbbbbbbcsd..",
        ".aabbbbbbbbccd..",
        ".abbbbbbbbbcsd..",
        ".bbbbbbbbbccdd..",
        "..ccbbbbcccdd...",
        "................",
    )


def gourd() -> Image.Image:
    return item(
        GOURD,
        ".......ss.......",
        "........S.......",
        "......1S23......",
        ".....112233.....",
        ".....112233.....",
        ".....122233.....",
        "......2233......",
        ".....112233.....",
        "...1112222333...",
        "..111223222334..",
        "..112222222334..",
        "..122222322334..",
        "..122322223344..",
        "...2222233344...",
        ".....3333444....",
        "................",
    )


def hot_stone() -> Image.Image:
    return item(
        ramp((178, 170, 160), (146, 134, 122), (114, 100, 90), (82, 68, 62), (56, 45, 42),
             r=(142, 56, 38), R=(200, 80, 40), O=(236, 126, 54), Y=(252, 180, 92)),
        "................",
        "................",
        ".....111122.....",
        "...1112222333...",
        "..1122rrrr2334..",
        "..122rRRRRr334..",
        ".112rRROORRr344.",
        ".122rROYYORr344.",
        ".122rROYOORr344.",
        ".222rRROORRr345.",
        ".2233rRRRRr3445.",
        "..3333rrrr3445..",
        "...3334444445...",
        ".....444555.....",
        "................",
        "................",
    )


def ember_jar() -> Image.Image:
    return item(
        {**BARK, **pal(d=(120, 40, 18), R=(206, 78, 24), O=(248, 150, 46), Y=(255, 222, 122))},
        "................",
        ".....pppqqq.....",
        "...ppqdddddqr...",
        "...pdRROORRdr...",
        "...pdROYYORdr...",
        "...qqdRROOdqr...",
        "...2qqqrrrrr4...",
        "...1122322334...",
        "...cCcCcCcCcC...",
        "...1212322334...",
        "...1122323334...",
        "...1212322344...",
        "...cCcCcCcCcC...",
        "...2122322334...",
        "....22333344....",
        "................",
    )


POT = art(
    "................",
    "....aaaaaabb....",
    "..aaWWWWWWWWbb..",
    "..aWwwwwwwwwWc..",
    "..awwwwwwwwwwc..",
    "..bbwwwwwwwwcc..",
    "...cbbbbbbccc...",
    "...dcccccccdd...",
    "..aabbbbbbbccd..",
    ".aabbbbbbbbbccd.",
    ".aabbbbbbbbbccd.",
    ".abbbbbbbbbcccd.",
    ".bbbbbbbbbbcccd.",
    "..cbbbbbbccccd..",
    "....cccccddd....",
    "................",
)


def pot(clay: Palette, deep: RGBA, inner: RGBA) -> Image.Image:
    return outline(paint({**clay, "W": deep, "w": inner}, POT))


def brine_pot() -> Image.Image:
    img = pot(FIRED_CLAY, (92, 108, 112, 255), (134, 156, 160, 255))
    stamp(img, pal(h=(212, 226, 226), l=(164, 186, 190)), ("hhh...", "..ll..", "l...hh"), 5, 3)
    return img


STEAMER = art(
    "................",
    "....aaaaaaab....",
    "..aaXXXXXXXXbb..",
    ".aaXxxxxxxxxXbb.",
    ".aXcccXccXcccXb.",
    ".aXccccccccccXc.",
    ".aXcXccXccXccXc.",
    ".aacccccccccccc.",
    ".abaccXccXcccbc.",
    ".abbaaaaaaabbcd.",
    ".abbbbbbbbbbccd.",
    ".abbbbbbbbbbccd.",
    ".abbbbbbbbbcccd.",
    ".bbbbbbbbbccccd.",
    "...cccccccdd....",
    "................",
)


BOWL = art(
    "................",
    "................",
    "................",
    "....HHHHHHHH....",
    "..HH11111111HL..",
    ".HL1111111111LM.",
    ".HL1111111111LM.",
    ".HHL11111111LLM.",
    ".LLHHLLLLLLLLMD.",
    ".LLLLLLLLLLLMMD.",
    "..LLLLLLLLMMMD..",
    "..MLLLLLLMMMMD..",
    "...MMLLMMMMMD...",
    ".....MMMMMD.....",
    ".....DDDDDD.....",
    "................",
)


def stew() -> Image.Image:
    img = outline(paint({**WOOD, "1": (150, 84, 40, 255)}, BOWL))
    stamp(img, pal(s=(178, 104, 50), o=(120, 62, 30), O=(236, 140, 50), P=(202, 98, 34), y=(238, 206, 128),
                   Y=(200, 158, 82), m=(116, 52, 34), M=(168, 86, 62), g=(110, 146, 58)),
          ("..OssyYs..", "sOPsgYysMm", "syYsMmsOPs", ".sssmsgPo."), 3, 4)
    return img


def porridge() -> Image.Image:
    img = outline(paint({**WOOD, "1": (236, 218, 178, 255)}, BOWL))
    stamp(img, pal(h=(250, 240, 212), s=(214, 190, 142), d=(188, 158, 108), g=(166, 128, 78)),
          (".shhh.....", "hh..s.g.hh", ".g.hhhs..s", ".sds..ssd."), 3, 4)
    return img


# ---------------------------------------------------------------------------
# Items: food
# ---------------------------------------------------------------------------

DRIED = ramp((198, 100, 72), (152, 62, 45), (112, 40, 32), (76, 27, 24))
SMOKED = ramp((232, 164, 62), (92, 54, 38), (64, 38, 29), (42, 26, 22), a=(184, 114, 44))
STRIP = art(
    "................",
    "...........111..",
    ".........112233.",
    "........1223234.",
    ".......12332234.",
    ".......1222334..",
    "......11323234..",
    ".....123223334..",
    ".....12233234...",
    "...11222332 4...".replace(" ", "4"),
    "..1123323234....",
    "..123322334.....",
    ".12232323 4.....".replace(" ", "4"),
    ".1223323344.....",
    "..33444.44......",
    "................",
)


def smoked_meat() -> Image.Image:
    img = outline(paint(SMOKED, STRIP))
    for x, y in ((8, 5), (7, 6), (6, 8), (4, 10), (3, 11), (10, 3), (12, 2), (3, 12)):
        img.putpixel((x, y), SMOKED["a"])
    return img


def salted_meat() -> Image.Image:
    return item(
        ramp((236, 176, 168), (212, 146, 140), (180, 114, 110), (134, 80, 80),
             w=(255, 255, 255), W=(216, 224, 232), f=(252, 236, 222), g=(218, 190, 176)),
        "................",
        "................",
        "....ffffff......",
        "..ffwW1122fff...",
        ".ff1121w1222wf..",
        ".f1w12222wW223g.",
        ".f12221122w223g.",
        ".fW122wW212233g.",
        ".fw2212w2221w3g.",
        ".g22w2222wW233g.",
        "..g23w21222w3g..",
        "..gg3222w2233g..",
        "....gggW3333g...",
        ".......wgggg....",
        "................",
        "................",
    )


def steamed_bun() -> Image.Image:
    return item(
        ramp((255, 255, 252), (248, 242, 230), (228, 216, 196), (192, 176, 154)),
        "................",
        "................",
        "................",
        "......1223......",
        "....11132233....",
        "...1113121322...",
        "..111311212322..",
        "..113111121232..",
        ".11311111121223.",
        ".11111111112223.",
        ".11111111122223.",
        ".21111111222233.",
        ".22222222222334.",
        "..333333333344..",
        "................",
        "................",
    )


# ---------------------------------------------------------------------------
# Items: powders, salts and earths
# ---------------------------------------------------------------------------

DOME = {5: (6, 8), 6: (5, 10), 7: (4, 11), 8: (3, 11), 9: (3, 12), 10: (2, 13), 11: (2, 13), 12: (1, 14), 13: (1, 14)}
PEAK = {3: (7, 8), 4: (6, 8), 5: (6, 9), 6: (5, 10), 7: (5, 10), 8: (4, 11), 9: (4, 11), 10: (3, 12), 11: (2, 13),
        12: (1, 14), 13: (1, 14)}
LOW = {7: (6, 9), 8: (4, 11), 9: (3, 12), 10: (2, 13), 11: (1, 13), 12: (1, 14), 13: (1, 14)}


def heap(shades: Palette, spans: dict[int, tuple[int, int]], grain: float, seed: str) -> Image.Image:
    """Cone of powder: shade bands fan out from the peak, broken up by `grain`."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), CLEAR)
    top = min(spans)
    for y, (left, right) in spans.items():
        for x in range(left, right + 1):
            across = (x - left + 0.5) / (right - left + 1)
            v = 0.6 + 3.6 * across + 0.05 * (y - top) + rng.uniform(-grain, grain)
            img.putpixel((x, y), shades[str(max(1, min(5, 1 + int(v))))])
    return img


def speckle(img: Image.Image, *dots: tuple[int, int, RGBA]) -> Image.Image:
    for x, y, color in dots:
        img.putpixel((x, y), color)
    return img


FLOUR = ramp((255, 251, 238), (246, 236, 212), (230, 214, 182), (206, 186, 150), (172, 152, 118))
LIME = ramp((255, 255, 255), (242, 245, 246), (218, 223, 226), (184, 191, 197), (142, 150, 158))
GYPSUM = ramp((255, 246, 243), (240, 224, 221), (218, 198, 197), (188, 166, 168), (148, 129, 133))
ASH = ramp((226, 224, 218), (204, 201, 194), (178, 174, 167), (147, 143, 137), (112, 108, 103))
THOMAS = ramp((138, 122, 108), (110, 96, 85), (86, 74, 66), (64, 55, 49), (46, 39, 36))
SOOT = ramp((92, 93, 104), (66, 66, 75), (48, 47, 55), (34, 33, 39), (23, 22, 26))


def flour() -> Image.Image:
    return outline(heap(FLOUR, DOME, 0.12, "flour"))


def agricultural_lime() -> Image.Image:
    """Chalk: a taller heap with a few unbroken lumps at the foot."""
    img = outline(heap(LIME, PEAK, 0.45, "lime"))
    lump = (".11.", "1123", "1234", ".34.")
    part = pile(LIME, (lump, 1, 11), ((".12.", "1234", ".34."), 11, 11))
    img.alpha_composite(part)
    return img


def gypsum_powder() -> Image.Image:
    return outline(heap(GYPSUM, LOW, 0.3, "gypsum"))


def wood_ash() -> Image.Image:
    img = heap(ASH, LOW, 0.7, "ash")
    black, ember = (44, 41, 42, 255), (80, 74, 72, 255)
    return outline(speckle(img, (6, 9, black), (10, 10, black), (3, 11, black), (8, 12, black), (12, 12, black),
                           (7, 9, ember), (5, 13, ember), (11, 10, ember), (8, 8, ember)))


def thomas_phosphate() -> Image.Image:
    img = heap(THOMAS, DOME, 0.55, "thomas")
    glint = (176, 164, 152, 255)
    return outline(speckle(img, (6, 7, glint), (5, 10, glint), (9, 9, glint), (8, 12, glint)))


def charcoal_powder() -> Image.Image:
    return outline(heap(SOOT, DOME, 0.45, "charcoal"))


CUBE = ("1112", "1223", "1223", "2334")
CUBE_S = ("112", "123", "234")


def salt() -> Image.Image:
    shades = ramp((255, 255, 255), (228, 234, 238), (184, 194, 203), (134, 145, 157))
    img = Image.new("RGBA", (16, 16), CLEAR)
    for lines, x, y in (
        (CUBE_S, 7, 3), (CUBE, 4, 5), (CUBE, 8, 5), (CUBE_S, 6, 6),
        (CUBE, 2, 8), (CUBE, 10, 8), (CUBE, 6, 8), (CUBE_S, 4, 9),
        (CUBE_S, 1, 11), (CUBE, 11, 10), (CUBE, 4, 10), (CUBE, 8, 10), (CUBE_S, 12, 11), (CUBE_S, 3, 11), (CUBE_S, 7, 11),
    ):
        clip(img, shades, lines, x, y)
    return outline(img)


def granules(shades: Palette, seed: str) -> Image.Image:
    """Heap of round 2px pellets with dark gaps."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), CLEAR)
    keys = "123456"
    for row, (y, left, count) in enumerate(((3, 7, 1), (5, 5, 3), (7, 4, 4), (9, 3, 5), (11, 2, 6), (13, 1, 7))):
        for i in range(count):
            x = left + 2 * i
            base = min(3, int(3.2 * (i + 0.5) / count + rng.uniform(-0.5, 0.6)))
            base = max(0, base)
            for dx, dy, extra in ((0, 0, 0), (1, 0, 1), (0, 1, 1), (1, 1, 2)):
                if 0 <= y + dy < 15:
                    img.putpixel((x + dx, y + dy), shades[keys[base + extra]])
    return outline(img)


SUPERPHOSPHATE = ramp((236, 236, 230), (206, 206, 200), (176, 176, 172), (144, 144, 142), (112, 112, 113), (84, 84, 88))
POTASH = ramp((255, 214, 200), (240, 164, 146), (218, 122, 108), (184, 86, 78), (142, 60, 58), (102, 42, 44))


def ammonium_sulfate() -> Image.Image:
    shades = ramp((255, 255, 255), (230, 241, 253), (192, 215, 241), (146, 177, 217), (102, 132, 178))
    img = heap(shades, PEAK, 1.05, "ammonium")
    white = shades["1"]
    return outline(speckle(img, (10, 8, white), (11, 11, white), (8, 6, white), (12, 12, white), (9, 10, white)))


def nitre_fertilizer() -> Image.Image:
    """Needles lying every which way over a pale heap."""
    shades = ramp((255, 255, 255), (232, 236, 230), (196, 204, 198), (150, 160, 156), (104, 114, 114))
    img = heap({**shades, **{str(i): shades[str(min(5, i + 1))] for i in range(1, 6)}}, LOW, 0.4, "nitre")
    for key, a, b in (
        ("3", (3, 9), (1, 6)), ("2", (12, 9), (14, 6)), ("3", (6, 7), (4, 3)), ("2", (9, 7), (11, 3)),
        ("1", (8, 8), (7, 2)), ("1", (3, 12), (7, 8)), ("1", (6, 12), (12, 10)), ("1", (9, 9), (13, 12)),
        ("1", (4, 9), (8, 11)), ("2", (10, 13), (13, 9)), ("1", (2, 11), (5, 13)),
    ):
        stroke(img, shades[key], a, b)
    return outline(img)


def manure() -> Image.Image:
    return item(
        ramp((140, 101, 62), (106, 74, 44), (78, 52, 31), (54, 36, 23), s=(232, 200, 100), S=(178, 138, 58)),
        "................",
        "................",
        ".......12.......",
        "......1123......",
        ".....s12233.....",
        "....112sS334....",
        "....2233Ss34....",
        "...1122333344...",
        "..112s22233334..",
        "..122Ss233sS34..",
        ".11222S3333Ss44.",
        ".12sS222333333 4".replace(" ", "4")[:15],
        ".2233s333334444.",
        "..33334444444...",
        "................",
        "................",
    )


def river_mud() -> Image.Image:
    return item(
        ramp((214, 218, 212), (150, 140, 122), (119, 107, 90), (89, 78, 65), (62, 53, 45)),
        "................",
        "................",
        "................",
        "......2222......",
        "....22112233....",
        "...2211223333...",
        "...2122333334...",
        "..222333323344..",
        "..223333213344..",
        ".22333332334445.",
        ".23312333334445.",
        ".331123333444451",
        "2333333344445533",
        ".33444444555544.",
        "................",
        "................",
    )


# ---------------------------------------------------------------------------
# Items: farming
# ---------------------------------------------------------------------------

def barley() -> Image.Image:
    img = item(
        ramp((255, 232, 146), (232, 192, 86), (190, 144, 54), (134, 98, 38), t=(170, 160, 74), T=(118, 116, 50)),
        "................",
        "................",
        "................",
        ".........12.....",
        "........1223....",
        ".......112 23...".replace(" ", "2"),
        "......1231233...",
        ".....12221233...",
        ".....1232133....",
        "....1222123.....",
        "....123133......",
        "....22233.......",
        "....t33.........",
        "...tT...........",
        "..tT............",
        "................",
    )
    long, short = (244, 214, 118, 255), (184, 142, 60, 255)
    for color, a, b in (
        (short, (4, 7), (4, 2)), (long, (6, 5), (7, 0)), (short, (8, 3), (10, 0)), (long, (10, 2), (13, 0)),
        (short, (12, 4), (15, 2)), (long, (12, 6), (15, 5)), (short, (11, 9), (15, 8)), (long, (3, 9), (1, 4)),
    ):
        stroke(img, color, a, b)
    return img


BEAN = (".1122..", "11b1223", "1bB1b23", "22.2B33", ".....3.")


def bean() -> Image.Image:
    shades = ramp((252, 238, 204), (228, 202, 154), (184, 150, 102), b=(150, 78, 46), B=(98, 48, 32))
    one = (".11222.", "11bB223", "1bB1b23", "1122B33", ".2..33.")
    two = (".1122.", "11b223", "1B1b23", "2bB133", ".2233.", "..33..")
    return pile(shades, (one, 2, 1), (two, 9, 5), (mirror(one), 2, 9))


def flax_seeds() -> Image.Image:
    shades = ramp((255, 214, 158), (184, 108, 56), (136, 74, 38), (92, 48, 27))
    up = (".2.", "213", "223", "234", ".4.")
    side = (".223.", "21234", ".334.")
    return pile(shades, (up, 6, 1), (side, 10, 4), (side, 1, 5), (up, 7, 6), (up, 2, 9), (side, 6, 12), (up, 11, 9))


def hemp_seeds() -> Image.Image:
    shades = ramp((214, 220, 184), (164, 174, 130), (120, 131, 94), (82, 92, 66))
    seed = (".12.", "1223", "2334", ".34.")
    other = (".22.", "2132", "3224", ".43.")
    return pile(shades, (seed, 6, 1), (other, 1, 4), (seed, 11, 4), (seed, 6, 6), (other, 1, 9), (other, 11, 9), (seed, 6, 11))


def gourd_seeds() -> Image.Image:
    shades = ramp((255, 246, 218), (238, 216, 170), (208, 178, 126), (160, 128, 82))
    up = (".12.", "1123", "1213", "1223", "2323", ".33.")
    side = (".1122.", "112223", "122333", ".3333.")
    return pile(shades, (up, 3, 1), (side, 8, 2), (up, 10, 7), (side, 3, 10), (up, 6, 5))


def flax_fiber() -> Image.Image:
    return item(
        ramp((255, 242, 192), (236, 212, 142), (206, 174, 100), (160, 128, 66), t=(150, 98, 58), T=(104, 64, 38)),
        "................",
        "......1122......",
        ".....112233.....",
        ".....12..23.....",
        ".....112233.....",
        ".....tttTTT.....",
        "....12132323....",
        "....12132233....",
        "...1213212323...",
        "...1213212334...",
        "..121321213234..",
        "..121321321334..",
        "..12132132.234..",
        "..1.2.2132.2.3..",
        "..1...1..3...3..",
        "................",
    )


def hemp_fiber() -> Image.Image:
    """Fat twisted skein lying along the diagonal, looped at both ends."""
    shades = ramp((206, 196, 160), (170, 158, 122), (134, 122, 92), (98, 88, 66), (68, 60, 46))
    img = Image.new("RGBA", (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            along, across = (x - y) / math.sqrt(2), (x + y - 15) / math.sqrt(2)
            if (along / 8.2) ** 2 + (across / 4.1) ** 2 > 1:
                continue
            twist = int((along - across * 0.9 + 40) % 3)
            img.putpixel((x, y), shades[str(1 + twist + (across > 0.6) + (across > 2.6))])
    for x, y in ((12, 3), (3, 12)):
        img.putpixel((x, y), CLEAR)
    img = outline(img)
    for x, y, key in ((5, 7, "1"), (6, 8, "2"), (7, 9, "3"), (8, 10, "4"), (6, 7, "1"), (7, 8, "2"), (8, 9, "3"), (9, 10, "4")):
        img.putpixel((x, y), BARK["C" if key in "34" else "c"])
    return img


def wooden_plough() -> Image.Image:
    return item(
        {**WOOD, **pal(c=(96, 78, 68), C=(58, 46, 42))},
        "................",
        "HHL..........HL.",
        ".LLM.......HHLM.",
        "..HLM....HHLLM..",
        "..HLM...HLLMM...",
        "...HLM.HLLM.....",
        "...HLMHLLM......",
        "....HLLLM.......",
        "....HLLMM.......",
        "....HLLM........",
        "....HLLLM.......",
        ".....HLLLM......",
        "......HLLLLM....",
        ".......MLLLLcc..",
        "........MMMMccC.",
        "................",
    )


def flint_sickle() -> Image.Image:
    return item(
        TOOLS,
        "................",
        "......HHHHHL....",
        "....HHLLLLLLHL..",
        "...HLLMMMMMMLLM.",
        "..HLMhl.hl.lmLM.",
        "..HLlm.lm.md.LM.",
        ".HLMh........M..",
        ".HLMlm..........",
        ".HLM............",
        ".HLMhl..........",
        "..HLMm..........",
        "..HLM...........",
        ".gfeM...........",
        ".HLM............",
        ".LM.............",
        "................",
    )


# ---------------------------------------------------------------------------
# Items: clothing and leather
# ---------------------------------------------------------------------------

def leather_apron() -> Image.Image:
    return item(
        LEATHERS,
        "................",
        "......SssS......",
        ".....S....S.....",
        ".....aabbbc.....",
        ".....abbbbc.....",
        ".....abbbbc.....",
        ".sSsaabbbbccSsS.",
        "...aabbbbbbcc...",
        "...abbbbbbbbc...",
        "...abddddddbc...",
        "...abdaabbdbc...",
        "...abdbbbbdbc...",
        "...abbddddbcc...",
        "...bbbbbbbccd...",
        "...cccccccddd...",
        "................",
    )


GLOVE = (
    "..aeb..",
    ".aeaec.",
    ".aeaeb.",
    ".aeaeb.",
    ".abbbbc",
    "aabbbbc",
    "babbbc.",
    ".bbbcc.",
    ".ddddd.",
    ".aabbc.",
    "aabbbcc",
    "abbbbcd",
)


def leather_gloves() -> Image.Image:
    return pile(LEATHERS, (GLOVE, 8, 1), (mirror(tuple(r.translate(str.maketrans("ac", "ca")) for r in GLOVE)), 1, 3))


BOOT = (
    "aabc....",
    "SsSs....",
    "abbc....",
    "abbc....",
    "abbbc...",
    "abbbbcc.",
    "abbbbbbc",
    "bcccccdd",
    "HHHLLLLM",
    "LMM.MMMD",
)


def thick_boots() -> Image.Image:
    return pile(LEATHERS, (BOOT, 7, 1), (BOOT, 1, 5))


def straw_hat() -> Image.Image:
    return item(
        ramp((255, 242, 176), (240, 214, 130), (212, 178, 90), (164, 128, 58), t=(150, 92, 58), T=(106, 62, 40)),
        "................",
        "................",
        "................",
        "......1112......",
        "....11212123....",
        "....12121233....",
        "....21212123....",
        "....ttttTTTT....",
        "..112121212233..",
        ".11212121212123.",
        ".12121212121233.",
        ".21212121212323.",
        "..332323232344..",
        "....44444444....",
        "................",
        "................",
    )


def cloth_mask() -> Image.Image:
    img = item(
        {**CLOTH, "b": (176, 206, 222, 255)},
        "................",
        ".2............2.",
        ".3............3.",
        "..2..........3..",
        "..311111112223..",
        "...1111111222...",
        "...3333333344...",
        "...1111112222...",
        "...1111122223...",
        "...3333333444...",
        "...1111b22223...",
        "...111b222b23...",
        "..322222b33334..",
        "..2..........3..",
        ".3............3.",
        "................",
    )
    return img


SWOLLEN_MAP = art(
    "..ppp......ppp..",
    ".phhhpppppphhfP.",
    ".phhfhhhhhffffP.",
    ".pfhhhfhhffwfFP.",
    "..phhffwhfffFP..",
    "..phhhfffhffFP..",
    "..phfhfhffwfFP..",
    "..phhwfffhffFP..",
    "..phhffhfffFFP..",
    "..phfhfffwffFP..",
    "..phhffhffffFP..",
    ".phhfwfffhfFfFP.",
    ".phhffhffffffFP.",
    ".pfhfFPPPPPFfFP.",
    "..PPP......PPP..",
    "................",
)
LIMED = pal(h=(255, 255, 255), f=(238, 242, 240), F=(212, 220, 220), w=(196, 206, 208), p=(226, 232, 230), P=(170, 181, 184))
LIMP_MAP = art(
    "................",
    ".hhp........hh..",
    ".hfFhhpp.hhhfFP.",
    "..hffFffhfffFP..",
    "..hfFfffFffFfP..",
    "...hfFffFfFffP..",
    "...hfFfFffFfFP..",
    "...hfFfFfFffFP..",
    "...hfFffFfFffP..",
    "..hffFfFffFfFP..",
    "..hfFffFfFffFP..",
    "..hfFfFffFfFffP.",
    ".hffFfPhfFfPfFP.",
    ".hfFP..hfP.hfFP.",
    ".PPP....P...PP..",
    "................",
)
DELIMED = pal(h=(255, 246, 220), f=(242, 226, 188), F=(214, 192, 148), p=(228, 208, 166), P=(172, 146, 104))

SHEET = art(
    "................",
    "....1111........",
    "..11222211111...",
    "..12222222222 3.".replace(" ", "2"),
    "..12212222222223",
    "...1222222232 3.".replace(" ", "2"),
    "...122222222223.",
    "...12222122223..",
    "..122322222223..",
    ".1122222222222 3".replace(" ", "2")[:16],
    ".12222223222223.",
    ".1222222222113..",
    ".122122222 1134.".replace(" ", "2"),
    "..23322333434...",
    "....33..44......",
    "................",
)
TANNED = ramp((198, 122, 74), (158, 86, 46), (122, 61, 32), (84, 40, 22))
TAWED = ramp((255, 252, 242), (242, 231, 211), (214, 199, 172), (170, 152, 124))


# ---------------------------------------------------------------------------
# Items: alum, textiles, fats and light
# ---------------------------------------------------------------------------

def alum() -> Image.Image:
    shades = ramp((255, 255, 255), (218, 233, 242), (180, 201, 216), (134, 158, 180), (98, 120, 146))
    big = ("...12...", "..1122..", ".111222.", "11112222", "33334444", ".333444.", "..3344..", "...35...")
    small = ("..12..", ".1122.", "111222", "333444", ".3344.", "..35..")
    return pile(shades, (small, 9, 1), (small, 0, 8), (big, 3, 2), (small, 8, 8))


def spindle() -> Image.Image:
    return item(
        {**WOOD, **CLOTH, **STONE},
        ".............HL.",
        "............HLM.",
        "...........HLM..",
        ".........12LM...",
        "........12123...",
        ".......121213...",
        "...ss.1212123...",
        "..ssto212123....",
        "..sttoo2123.....",
        "...ttoon23......",
        "....toonn.......",
        "...HLoonnc......",
        "..HLM.nnnc......",
        ".HLM...nc.......",
        ".LM.............",
        "................",
    )


def thread() -> Image.Image:
    return item(
        CLOTH,
        "................",
        "................",
        ".....112122.....",
        "...1121211223...",
        "..121211212233..",
        "..212112123123..",
        ".12112121231223.",
        ".21121213121233.",
        ".13312131212123.",
        ".21133312121233.",
        ".22121133121333.",
        "..221212133334..",
        "..322121222341..",
        "...3323323 4.21.".replace(" ", "4"),
        ".....3344.....2.",
        "................",
    )


def cloth() -> Image.Image:
    """Folded length: weave on top, the folded edges showing at the front."""
    return item(
        CLOTH,
        "................",
        "................",
        "....1212121212..",
        "...121212121213.",
        "...212121212123.",
        "..1212121212123.",
        "..2121212121233.",
        ".12121212121233.",
        ".21212121212343.",
        ".33333333333433.",
        ".11112111121343.",
        ".33333333333433.",
        ".12111121112 4..".replace(" ", "3"),
        ".33333333334....",
        "................",
        "................",
    )


def filter_cloth() -> Image.Image:
    """Open weave: 1px threads with real gaps showing dark between them."""
    shades = ramp((214, 208, 190), (180, 172, 152), (142, 134, 116), h=(62, 56, 48))
    img = Image.new("RGBA", (16, 16), CLEAR)
    for y in range(2, 14):
        for x in range(2, 14):
            col, row = (x - 2) % 3, (y - 2) % 3
            if col == 2 and row == 2:
                key = "h"
            elif row == 2:
                key = "2" if (x - 2) // 3 % 2 else "3"
            elif col == 2:
                key = "3" if (y - 2) // 3 % 2 else "2"
            else:
                key = "1" if (col + row + (x - 2) // 3 + (y - 2) // 3) % 2 else "2"
            img.putpixel((x, y), shades[key])
    for x, y in ((3, 1), (6, 1), (9, 1), (12, 1), (4, 14), (7, 14), (10, 14), (13, 14), (1, 4), (1, 7), (1, 10), (14, 3), (14, 6), (14, 9), (14, 12)):
        img.putpixel((x, y), shades["3"])
    return outline(img)


def raw_fat() -> Image.Image:
    return item(
        ramp((255, 250, 244), (250, 230, 220), (232, 196, 188), (194, 146, 144), r=(214, 112, 108)),
        "................",
        "................",
        "....1112........",
        "...111122112....",
        "..1121123112 2..".replace(" ", "2"),
        "..112r2311122 3.".replace(" ", "2"),
        ".111r2231121223.",
        ".11223311r12233.",
        ".12211121 r2234.".replace(" ", "2"),
        ".21111122r12334.",
        ".22111r23122344.",
        "..322r23222344..",
        "...33333333 4...".replace(" ", "4"),
        ".....4444.......",
        "................",
        "................",
    )


def tallow() -> Image.Image:
    return item(
        ramp((255, 252, 220), (252, 236, 178), (232, 206, 134), (190, 158, 90), (142, 112, 60)),
        "................",
        "................",
        "................",
        ".....111111.....",
        "...1112222222...",
        "..111122222223..",
        ".11112222222223.",
        ".21122222222233.",
        ".32222222222334.",
        ".33322222233344.",
        ".23333333333444.",
        ".22333333334445.",
        "..333333344445..",
        "....33444455....",
        "................",
        "................",
    )


def plant_oil() -> Image.Image:
    return item(
        {**FIRED_CLAY, **pal(_1=(255, 246, 176), _2=(255, 212, 76), _3=(230, 166, 40), _4=(180, 116, 24))},
        "................",
        "................",
        "...aaaaaaab.....",
        ".aa44444444bb...",
        ".a4333333334c...",
        ".a4311223334caa.",
        ".b4333332234c.b.",
        ".aab333333bcc.b.",
        ".abbaaaabbbcd.c.",
        ".aabbbbbbbccd.c.",
        "..abbbbbbbcdcc..",
        "..abbbbbbccd....",
        "...bbbbbccd.....",
        "...ccccccdd.....",
        "................",
        "................",
    )


def raw_oil_lamp() -> Image.Image:
    return item(
        RAW_CLAY,
        "................",
        "................",
        "................",
        "................",
        "....aaaaaaa.....",
        "..aaXXXXXXXaa...",
        ".aaXXxxxxxxXXaa.",
        ".aXxxxxxxxxxxXXa",
        ".aXxxxxxxxxxaaab",
        ".aaaxxxxxxaabbc.",
        ".abbaaaaaabbccd.",
        "..bbbbbbbbbccd..",
        "...cbbbbbccdd...",
        ".....ccccdd.....",
        "................",
        "................",
    )


# ---------------------------------------------------------------------------
# Blocks: helpers
# ---------------------------------------------------------------------------

def mottle(palette: Palette, base: str, seed: str, dashes: tuple[tuple[str, int, int, int], ...]) -> Image.Image:
    """Tileable fill: (key, count, width, height) dashes scattered over a base colour."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), palette[base])
    px = img.load()
    for key, count, w, h in dashes:
        for _ in range(count):
            x0, y0 = rng.randrange(16), rng.randrange(16)
            for dy in range(h):
                for dx in range(w):
                    px[(x0 + dx) % 16, (y0 + dy) % 16] = palette[key]
    return img


# ---------------------------------------------------------------------------
# Blocks: resin tapping
# ---------------------------------------------------------------------------

# Bark shades sit on the vanilla spruce log so the tapped trunk section blends in.
SPRUCE = pal(a=(85, 58, 31), b=(77, 51, 23), c=(59, 39, 19), d=(49, 30, 11), e=(46, 24, 9),
             w=(236, 206, 150), v=(210, 172, 112), u=(170, 128, 76), x=(38, 20, 8),
             r=(255, 236, 150), R=(250, 186, 62), o=(222, 136, 32), O=(168, 90, 18))
SPRUCE_BARK = art(
    "cbcdccbccecbcdcc",
    "cbcdcabccdcbcecb",
    "ccbeccbcddcaccdb",
    "dcbecbccdccaccdb",
    "dcbccbccecbbcdcc",
    "dcaccbdcecbccecc",
    "ccacdbdccccbcecb",
    "cbccdccdcbcccdcb",
    "cbcdeccdcbcdccca",
    "cbcdecbdcbcdcbca",
    "ccbdccbcccbecbcc",
    "dcbccabcdcbeccbc",
    "dcccbaccdcccdcbd",
    "ecbcbccceccbdcbd",
    "ecbcbdccecabdccc",
    "ccbccdcbccacccdc",
)
SPRUCE_CUT = art(
    "................",
    "................",
    "................",
    ".xx..........xx.",
    ".wwx........xww.",
    ".vwwx......xwwv.",
    "..vwwx....xwwv..",
    "...vwwx..xwwv...",
    "....vwwxxwwv....",
    ".....vwwwwu.....",
    "......vwwu......",
    ".......vu.......",
    ".......xx.......",
    "................",
    "................",
    "................",
)
SPRUCE_RUN = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "...R............",
    "....R......R....",
    ".....R....R.....",
    "......RooR......",
    "......oRRo......",
    "......rRRoO.....",
    "......rRRoO.....",
    "......ORRoO.....",
    ".......RoO......",
    ".......RoO......",
    "........O.......",
)


# ---------------------------------------------------------------------------
# Blocks: stone, bark and basketry
# ---------------------------------------------------------------------------

def quern() -> Image.Image:
    shades = {**STONE, **pal(S=(206, 201, 190), T=(178, 172, 161), x=(44, 40, 35))}
    img = mottle(shades, "t", "quern", (("o", 16, 2, 1), ("s", 10, 2, 1), ("n", 14, 1, 1), ("o", 12, 1, 2), ("n", 5, 2, 1)))
    px = img.load()
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if r < 1:
                px[x, y] = shades["x"]
            elif r < 1.7:
                px[x, y] = shades["n"]
            elif r < 4.6:
                px[x, y] = shades["S" if (x + y) < 13 else "T"]
            elif r < 5.6:
                px[x, y] = shades["o" if (x + y) < 15 else "s"]
    return img


BARK_BOX = art(
    "2232222322223222",
    "3223332232222332",
    "2222223222332222",
    "2332222223222223",
    "2222332222222322",
    "4444444444444444",
    "1111111111111111",
    "2cC22cC22cC22cC2",
    "2cC22cC22cC22cC2",
    "3333333333333333",
    "2232122221223212",
    "1222223222222223",
    "2233222221332222",
    "2212222322222212",
    "3222212223322222",
    "4334443344433444",
)


def wicker_basket() -> Image.Image:
    img = Image.new("RGBA", (16, 16), WITHE["5"])
    upper, lower = "12112234", "23323345"
    px = img.load()
    for band in range(8):
        shift = 4 if band % 2 else 0
        for x in range(16):
            i = (x + shift) % 8
            px[x, band * 2] = WITHE[upper[i]]
            px[x, band * 2 + 1] = WITHE[lower[i]]
    return img


EARTH = pal(_1=(158, 122, 86), _2=(130, 97, 66), _3=(104, 75, 50), _4=(76, 53, 36),
            p=(166, 160, 150), P=(120, 114, 106),
            h=(150, 98, 60), f=(110, 69, 41), F=(82, 50, 30), D=(58, 35, 22), E=(40, 25, 18),
            w=(96, 122, 140), W=(76, 101, 121), v=(58, 80, 100), l=(150, 176, 188), z=(42, 58, 74),
            g=(134, 138, 138), G=(98, 102, 106))


def pit(filled: bool) -> Image.Image:
    img = mottle(EARTH, "2", "pit", (("3", 16, 2, 1), ("1", 13, 2, 1), ("4", 8, 1, 1), ("3", 8, 1, 2)))
    stamp(img, EARTH, art(
        "................",
        "...pP...........",
        "..hhhhhhhhhhhh..",
        "..hDDDDDDDDDDh..",
        "..hDEEEEEEEEFh..",
        "..hDEEEEEEEFFh..",
        "..hDEEFEEEEFfh..",
        "..hDEEEEEFEFfh..",
        "..hDEEEEEEEFfh..",
        "..hDEFFFFFFffh..",
        "..hDFFffffffff..",
        "..hfhhhhhhhhfh..",
        "...F4F44F44F4...",
        "............pP..",
        "..pP............",
        "................",
    ), 0, 0)
    if filled:
        stamp(img, EARTH, art(
            "................",
            "................",
            "................",
            "...zzzzzzzzzz...",
            "...zvvvvvvvvW...",
            "...zvllvvWWWW...",
            "...zvvWWWgGWW...",
            "...zvWWWgGGWW...",
            "...zWgGWWWWllW..".replace("W..", "..."),
            "...zWGGWWllWW...",
            "...WWWWWWWgGw...",
            "................",
            "................",
            "................",
            "................",
            "................",
        ), 0, 0)
    return img


# ---------------------------------------------------------------------------
# Blocks: grass and poles
# ---------------------------------------------------------------------------

def lean_to() -> Image.Image:
    """Three ragged thatch courses; columns 14..1 are the pole, which is all the posts show."""
    rng = random.Random("thatch")
    img = Image.new("RGBA", (16, 16), GRASS["g"])
    px = img.load()
    for top, height in ((0, 5), (5, 5), (10, 6)):
        for x in range(16):
            tone = rng.choice("aagggee")
            drop = rng.choice((0, 0, 1))
            for i in range(height):
                y = top + i
                if i < 1:
                    key = "d"
                elif i == 1:
                    key = "e" if tone != "a" else "g"
                elif i == height - 1 and drop:
                    key = "d"
                else:
                    key = tone
                px[x, y] = GRASS[key]
    pole = pal(a=(150, 110, 68), b=(120, 84, 50), c=(88, 60, 36), d=(60, 41, 26), r=(206, 182, 124), R=(142, 112, 66))
    for y in range(16):
        knot = y in (6, 13)
        for x, key in ((14, "b"), (15, "a"), (0, "b"), (1, "c")):
            px[x, y] = pole["d" if knot and x in (15, 0) else key]
    for y in (1, 2):
        for x, key in ((14, "r"), (15, "r"), (0, "R"), (1, "R")):
            px[x, y] = pole[key]
    for x in range(2, 14):
        px[x, 7] = pole["b" if x % 5 else "a"]
        px[x, 8] = pole["d"]
    return img


def grass_bed() -> Image.Image:
    """Four flattened bundles lying side by side, tied with twisted grass."""
    rng = random.Random("bed")
    straw = {**GRASS, **pal(v=(150, 146, 66), V=(112, 108, 50), s=(94, 68, 30))}
    img = Image.new("RGBA", (16, 16), straw["g"])
    px = img.load()
    for bundle in range(4):
        y0 = bundle * 4
        for i, tones in enumerate(("aaag", "ggav", "gegV", "eded")):
            x = rng.randrange(4)
            end = x + 16
            while x < end:
                length = rng.randint(2, 5)
                key = rng.choice(tones)
                for dx in range(length):
                    px[(x + dx) % 16, y0 + i] = straw[key]
                x += length
        tie = 3 if bundle % 2 else 11
        for i, key in enumerate("rrRs"):
            px[tie, y0 + i] = straw[key]
            px[tie + 1, y0 + i] = straw["R" if i < 3 else "s"]
    return img


PEELED = pal(a=(214, 178, 130), b=(188, 150, 104), c=(158, 121, 80), d=(120, 88, 56), e=(84, 59, 38))
MEAT_RACK = art(
    "aabaaaaabaaaabaa",
    "bbbbccbbbbbcbbbb",
    "cdcccccdcccccdcc",
    "abbcabbbcabbcabb",
    "abccabbbcabbcabb",
    "abbcabccbabbcabc",
    "abdcabbcbacbcabb",
    "adeccabbcabbcabb",
    "abdcaabbcabdbabb",
    "abbcabbbcadecabc",
    "accbabbcbabdcabb",
    "abbcabbcbabbcacb",
    "abbcacbbcabbcabb",
    "abbbabdbcabccabd",
    "cabcadecbabbcade",
    "abbcabdbcacbcabd",
)
# Strips fill columns 3-12 (all the model shows), rows 3-11; dark gaps between.
MEAT_STRIPS = art(
    "g1233g1223g1233g",
    "g1233g1223g1233g",
    "g1233g1223g1233g",
    "g1123g1223g1223g",
    "g1223g1123g1f23g",
    "g1f23g1223g1233g",
    "g1f33g1233g1123g",
    "g1223g1f23g1223g",
    "g1123g1f33g12f3g",
    "g1233g1223g12f3g",
    "g2233g1123g1233g",
    "g.23.g2233g2233g",
    "g....g.23.g.23.g",
    "ggggggggggggg ggg".replace(" ", ""),
    "gggggggggggggggg",
    "gggggggggggggggg",
)
DRIED_STRIPS = art(
    "g.123gg123gg123g",
    "g.123gg123gg123g",
    "gg223gg123g.123g",
    "gg123g.123g.13gg",
    "gg13ggg223g.123g",
    "gg123gg13gg.123g",
    "g.123gg123gg223g",
    "g.12ggg123gg13gg",
    "gg123g.12ggg123g",
    "gg123g.123gg123g",
    "gg23ggg123g.123g",
    "ggg3ggg23ggg23gg",
    "gggggggg3gggg3gg",
    "gggggggggggggggg",
    "gggggggggggggggg",
    "gggggggggggggggg",
)


def strips(lines: tuple[str, ...], palette: Palette) -> Image.Image:
    img = Image.new("RGBA", (16, 16), palette["g"])
    stamp(img, palette, lines, 0, 0)
    return img


# ---------------------------------------------------------------------------
# Blocks: pots, ovens, vats
# ---------------------------------------------------------------------------

def clay_pot() -> Image.Image:
    shades = {**FIRED_CLAY, **pal(s=(112, 58, 40), S=(74, 42, 33), t=(46, 31, 28), T=(30, 22, 22))}
    img = mottle(shades, "b", "claypot", (("a", 9, 3, 1), ("c", 9, 3, 1), ("y", 8, 2, 1)))
    px = img.load()
    for x in range(16):
        px[x, 4] = shades["a"]
        px[x, 5] = shades["a" if x % 7 else "b"]
        px[x, 6] = shades["d"]
        px[x, 7] = shades["c"]
    stamp(img, shades, (
        "...s......s.....",
        "s.sSs..s.sSs..s.",
        "SsSSSssSsSSSssSs",
        "SStSSSSStSSStSSS",
        "tStttSttttStttSt",
        "tTtttTttTttttTtt",
    ), 0, 10)
    return img


OVEN = pal(a=(222, 128, 84), b=(194, 98, 62), c=(152, 70, 46), m=(72, 55, 46),
           K=(18, 13, 12), J=(32, 22, 19), I=(56, 36, 28))
OVEN_ARCH = art(
    "................",
    "................",
    "....mmmmmmmm....",
    "...mabmabmabm...",
    "..mabcmbcmbccm..",
    "..mbcmmmmmmbcm..",
    "..mmmKKKKKKmmm..",
    ".mabmKKKKKKmabm.",
    ".mbcmKKKKKKmbcm.",
    ".mmmmKKKKKKmmmm.",
    ".mabmKKKKKKmabm.",
    ".mbcmJKKKKJmbcm.",
    ".mmmmIJJIJImmmm.",
    ".maaaaabbbbbbcm.",
    ".mbcccccccccccm.",
    ".mmmmmmmmmmmmmm.",
)
OVEN_GLOW = pal(r=(150, 40, 16), R=(206, 72, 20), o=(244, 122, 30), O=(255, 168, 54), y=(255, 214, 100),
                Y=(255, 244, 176), g=(232, 146, 86), G=(248, 178, 108))
OVEN_FIRE = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....rrrrrr.....",
    "....rRRooRRr....",
    "....rRooOORr....",
    "....RooOyOoR....",
    "....RoOyyOoR....",
    "....oOyYYyOo....",
    "....oOyYYYyo....",
    "....oyOyYOyo....",
    "...GGGGGGGgg....",
    "................",
    "................",
)

TROUGH = {**pal(a=(132, 100, 68), b=(106, 78, 52), c=(82, 59, 39), d=(58, 41, 28), e=(38, 27, 20),
                _1=(120, 86, 52), _2=(92, 64, 38), _3=(68, 46, 28), _4=(48, 32, 21)),
          "s": GRASS["a"], "S": GRASS["e"]}
MANURE_PEN = art(
    "eeeeeeeeeeeeeeee",
    "aabaaaabaaabaaaa",
    "bd4443444344443b",
    "bd3s2322332sS23b",
    "bd2Ss12232s2323b",
    "bd23Ss2sS3S2s23b",
    "bd3223123322Ss3b",
    "bdsS2322s3123s3b",
    "bd3Ss23Ss2sS233b",
    "bd232s23Ss23sS3b",
    "aabaaaasaaabsaaa",
    "bbbcbSbbbcbSbbcb",
    "bcbbbbcccbbbbbbb",
    "eeedeeeeeedeeeee",
    "abbbacbbbbabbbba",
    "bcccbbbccbbbccbb",
)

VAT = {**pal(a=(178, 134, 86), b=(150, 108, 66), c=(118, 82, 48), d=(76, 51, 31),
             l=(126, 84, 46), m=(94, 58, 30), n=(68, 40, 22), o=(46, 27, 17), h=(168, 124, 76)),
       "x": WITHE["1"], "X": WITHE["2"], "y": WITHE["3"], "Y": WITHE["4"]}


def tanning_pit() -> Image.Image:
    """Rows 0-5: liquor inside the rim. Rows 6-15: the stave wall the sides show."""
    img = Image.new("RGBA", (16, 16), VAT["b"])
    px = img.load()
    for y in range(6, 16):
        for x in range(16):
            px[x, y] = VAT["abcd"[x % 4]]
    for x, y in ((1, 7), (5, 11), (9, 8), (13, 12), (6, 15), (10, 11), (2, 12), (14, 7)):
        px[x, y] = VAT["c"]
    for y in (8, 13):
        for x in range(16):
            px[x, y] = VAT["xXyx"[x % 4]]
            px[x, y + 1] = VAT["yYXy"[x % 4]]
    stamp(img, VAT, (
        "aabaaabaaabaaaba",
        "annnnnnnnnnnnnnd",
        "anmmmlhlmmmmmmnd",
        "anmlmmmmmmhllmnd",
        "aommmmlmmmmmmmnd",
        "bdddddddddddddd" + "d",
    ), 0, 0)
    return img


def hand_loom() -> Image.Image:
    """Columns 0-1, 14-15 and rows 0-1 are the frame; the rest is the warp with cloth begun at the foot."""
    shades = {**PEELED, **{k: CLOTH[k] for k in "12345"}, "x": (74, 62, 50, 255)}
    return paint(shades, art(
        "aabaaaabaaabaaab",
        "ccdccccccdcccccc",
        "abeeeeeeeeeeeebc",
        "ac1x2x1x2x1x2xbc",
        "ab1x2x1x2x1x2xbd",
        "ab1x1x2x1x1x2xbc",
        "db1x2x1x2x1x2xac",
        "ec1x2x1x1x2x2xbc",
        "ab1x2x1x2x1x2xbc",
        "abbbbcbbbbbcbbbc",
        "acdddddddddddddc",
        "ab1x2x1x2x1x2xbe",
        "ab12121212121 bd".replace(" ", "2"),
        "ac21212121212 bc".replace(" ", "3"),
        "ab12121212121 bc".replace(" ", "2"),
        "ab33333333333 bc".replace(" ", "4"),
    ))


TIMBER = pal(a=(118, 86, 56), b=(94, 66, 41), c=(72, 49, 30), d=(50, 34, 22), e=(30, 21, 15),
             w=(222, 184, 124), v=(190, 148, 90), u=(142, 104, 60),
             o=(196, 142, 40), O=(142, 92, 26), q=(92, 58, 22), h=(246, 212, 104))
OIL_PRESS = art(
    "aabaaaabaaaaabaa",
    "bbbcbbbbbccbbbbb",
    "cbbbbccbbbbbbccb",
    "dcddcdddcdddcddd",
    "aaabaaaaaabaaaab",
    "bcbbbbbccbbbbbbc",
    "bbbbccbbbbbccbbb",
    "ccdccccccdcccccd",
    "ewwweewwweewwwee",
    "ewvueewvueewvuee",
    "eevueeevueeevuee",
    "aaabaohOaaaabaaa",
    "bbcbboOqbbccbbbb",
    "bbbbcohOqbbbbbcb",
    "cccbbcoOqccbbbcc",
    "dddcddOqdddddcdd",
)


# ---------------------------------------------------------------------------
# Blocks: lights
# ---------------------------------------------------------------------------

# The lamp model shows a 6x6 top at (5, 5) and a 6x4 wall at (5, 12); the candle a 4x4 top
# at (6, 6) and a 4x9 side at (6, 7). The rest of each tile only feeds particles.
LAMP = {**FIRED_CLAY, **pal(o=(150, 96, 32), O=(112, 66, 24), w=(38, 28, 24), W=(88, 72, 56),
                            r=(226, 92, 24), y=(255, 204, 72), Y=(255, 246, 180), g=(214, 146, 50), G=(246, 184, 88))}
LAMP_MAP = art(
    "bbbbbbbbbbbbbbbb",
    "bbbccccccccccbbb",
    "bbcccccccccccdbb",
    "bcccdddddddddcdb",
    "bccddddddddddddb",
    "bcddaaaaaaddddcb",
    "bcddaaOOOabdddcb",
    "bcddaOooOObbddcb",
    "bcddaOooOwWbddcb",
    "bcddaaOOOwbcddcb",
    "bcdddabbbbccddcb",
    "bccddddddddddccb",
    "bbccaaaaaaabccbb",
    "bbbcbbbbbbbccbbb",
    "bbbcccbbbbcccbbb",
    "bbbbcddccdddbbbb",
)
LAMP_FLAME = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".........r......",
    "......gg.yr.....",
    ".....ggggyyr....",
    ".....ggGrYYr....",
    "......ggryYr....",
    ".......GGGG.....",
    "................",
    "......GGGGG.....",
    "................",
    "................",
    "................",
)
CANDLE = pal(_1=(255, 250, 216), _2=(250, 234, 178), _3=(230, 204, 134), _4=(190, 158, 92), _5=(148, 118, 66),
             b=(122, 96, 58), B=(100, 78, 47), w=(52, 38, 28),
             r=(232, 110, 28), o=(255, 168, 48), y=(255, 222, 104), Y=(255, 250, 206))
CANDLE_MAP = art(
    "bbbbbbbBbbbbbbbb",
    "bbbbbbbrbbbbbbbb",
    "bbBbbbbrrbbbbBbb",
    "bbbbbbroorbbbbbb",
    "bbbbbbroyrbbbbbb",
    "bBbbbboyYobbbbBb",
    "bbbbb2oYYo4bbbbb",
    "bbbbb12ww34bbbbb",
    "bbBbb112334bbbbb",
    "bbbbb112234bbBbb",
    "bbbbb213234bbbbb",
    "bbbbb122244bbbbb",
    "bBbbb212334bbbBb",
    "bbbbb122334bbbbb",
    "bbbb21223344bbbb",
    "bbbB33344455Bbbb",
)


# ---------------------------------------------------------------------------
# Crops
# ---------------------------------------------------------------------------

GREEN = ramp((158, 204, 84), (112, 162, 56), (76, 120, 42), (48, 82, 32))
BARLEY = {**GREEN, **{k: GRASS[k] for k in "aged"}}
BARLEY_1 = ("..1..", "..1.1", "1.2.1", "1.2.2", "2.32.", ".232.", "..33.", "..3..")
BARLEY_2 = ("1...1", "1.1.1", ".112.", ".213.", ".112.", ".213.", "..3..", "1.3..", ".23.1", "..32.", "..3..", "..3..", "..4..")
BARLEY_3 = ("a...a", "a.a.g", "a.a.g", ".age.", ".gad.", ".age.", ".gad.", ".age.", "..e..", "..e.a", "a.ge.", ".ge..", "..d..", "..d..", "..d..")


def barley_stages() -> list[Image.Image]:
    return [
        grown(BARLEY, (("..1..", "1.2.1", ".232.", "..3.."), 0, 12), (("1...", ".2.1", ".32.", ".3.."), 6, 12),
              (("..1..", "1.2.1", ".232.", "..3.."), 11, 12)),
        grown(BARLEY, (BARLEY_1, 0, 8), (mirror(BARLEY_1), 5, 9), (BARLEY_1, 11, 8), (BARLEY_1, 8, 10), (mirror(BARLEY_1), 14, 10)),
        grown(BARLEY, (BARLEY_2, 2, 5), (mirror(BARLEY_2), 10, 5), (BARLEY_2, 0, 3), (mirror(BARLEY_2), 6, 3), (BARLEY_2, 12, 4)),
        grown(BARLEY, (BARLEY_3, 2, 4), (mirror(BARLEY_3), 9, 4), (BARLEY_3, 15, 2), (mirror(BARLEY_3), 5, 1), (BARLEY_3, 11, 2)),
    ]


BEANS = {**ramp((150, 206, 92), (104, 164, 62), (68, 122, 46), (42, 82, 34)),
         **pal(p=(206, 194, 104), q=(164, 146, 68), r=(120, 92, 46), y=(196, 190, 84), Y=(154, 146, 58),
               f=(250, 240, 250), F=(212, 168, 214))}
TRIFOLIATE = ("...1...", "..122..", "..223..", "11.3.12", "122.123", ".23..3.")
POD = ("p.", "pq", "pq", "qr", ".r")


def bean_stages() -> list[Image.Image]:
    old = {**BEANS, "1": BEANS["y"], "2": BEANS["Y"]}
    sprout = ("11.12", "12323", "..3..", "..3..")
    small = ("...1...", "..122..", "11.3.12", "12232 3".replace(" ", "2"), "..23...", "..3....", "..3....")
    young = grown(BEANS, (small, 0, 9), (mirror(small), 8, 10), (("..3.", ".3..", ".3..", ".3.."), 11, 12))
    stems = (".3..", ".3..", "..3.", "..3.", ".3..", ".3..", ".4..", ".4..")
    bush = grown(BEANS, (stems, 2, 8), (stems, 7, 8), (stems, 12, 8), (TRIFOLIATE, 13, 8), (TRIFOLIATE, 5, 8),
                 (TRIFOLIATE, 9, 5), (TRIFOLIATE, 1, 5))
    clip(bush, BEANS, ("fF", "Ff"), 7, 5)
    clip(bush, BEANS, ("fF",), 15, 6)
    clip(bush, BEANS, ("Ff",), 4, 11)
    ripe = grown(BEANS, (stems, 2, 8), (stems, 7, 8), (stems, 12, 8), (TRIFOLIATE, 13, 7), (TRIFOLIATE, 5, 7),
                 (TRIFOLIATE, 9, 3), (TRIFOLIATE, 1, 3))
    clip(ripe, old, TRIFOLIATE, 5, 1, wrap=True)
    clip(ripe, old, TRIFOLIATE, 13, 2, wrap=True)
    for x, y in ((1, 9), (5, 10), (9, 9), (13, 10), (7, 7)):
        clip(ripe, BEANS, POD, x, y)
    return [grown(BEANS, (sprout, 1, 12), (sprout, 9, 12)), young, bush, ripe]


FLAX = ramp((156, 198, 122), (110, 158, 92), (74, 118, 70), (48, 82, 52),
            b=(150, 182, 250), B=(88, 122, 222), c=(252, 240, 170), t=(226, 192, 112), T=(168, 128, 64))


def flax_stem(height: int, head: tuple[str, ...], phase: int) -> tuple[str, ...]:
    """3px wide: thin stem, narrow leaves alternating left and right."""
    body = []
    for i in range(height):
        side = (i + phase) % 4
        body.append({0: "1" + "23"[i > height // 2] + ".", 2: "." + "23"[i > height // 2] + "1"}.get(side, "." + "23"[i > height // 2] + "."))
    return (*head, *body)


def flax_stages() -> list[Image.Image]:
    bud, flower, boll = (".1.",), (".b.", "bcB", ".B."), (".t.", "tTT")
    def field(specs: tuple[tuple[int, int, tuple[str, ...]], ...]) -> Image.Image:
        return grown(FLAX, *((flax_stem(16 - top - len(head), head, x), x, top) for x, top, head in specs))
    return [
        field(((1, 12, ()), (5, 13, ()), (9, 12, ()), (13, 13, ()))),
        field(((0, 8, ()), (3, 9, ()), (6, 7, ()), (9, 9, ()), (12, 8, ()), (14, 10, ()))),
        field(((0, 4, bud), (3, 5, bud), (5, 3, bud), (8, 5, bud), (11, 3, bud), (13, 5, bud))),
        field(((2, 4, boll), (7, 5, boll), (12, 4, boll), (15, 2, flower), (4, 1, flower), (9, 1, flower), (13, 7, boll))),
    ]


HEMP = ramp((132, 186, 84), (88, 144, 58), (56, 104, 44), (34, 70, 32),
            s=(206, 196, 128), S=(158, 148, 82), t=(112, 108, 58))
PALM = ("...1...", ".1.1.1.", "..121..", "1122211", "..3.3..")
PALM_S = ("..1..", "1.1.1", ".121.", "2.3.2")


def hemp_stages() -> list[Image.Image]:
    def stalk(top: int) -> tuple[str, ...]:
        return tuple("2" if y < 9 else "3" for y in range(top, 16))
    seed_head = (".s.", "sSs", ".sS", "sSt", ".Ss", "sSt", ".t.")
    s0 = grown(HEMP, (stalk(13), 3, 13), (stalk(13), 11, 13), (PALM_S, 1, 11), (PALM_S, 9, 11))
    s1 = grown(HEMP, (stalk(8), 3, 8), (stalk(9), 11, 9), (PALM, 0, 11), (PALM, 8, 11), (PALM_S, 1, 7), (PALM_S, 9, 8))
    s2 = grown(HEMP, (stalk(3), 3, 3), (stalk(4), 11, 4), (PALM, 12, 10), (PALM, 4, 10), (PALM, 0, 7), (PALM, 8, 7),
               (PALM, 0, 3), (PALM, 8, 4), (PALM_S, 1, 1), (PALM_S, 9, 2))
    s3 = grown(HEMP, (stalk(1), 3, 1), (stalk(1), 11, 1), (PALM, 12, 11), (PALM, 4, 11), (PALM, 0, 9), (PALM, 8, 9),
               (PALM, 13, 6), (PALM, 4, 7), (PALM, 0, 5), (PALM, 8, 5), (seed_head, 2, 0), (seed_head, 10, 0),
               (("sS", "St"), 6, 5), (("sS", "St"), 14, 5))
    return [s0, s1, s2, s3]


VINE = {**ramp((150, 196, 92), (106, 156, 64), (72, 116, 48), (46, 80, 36), w=(252, 250, 236), W=(222, 214, 170)),
        "A": GOURD["1"], "B": GOURD["2"], "C": GOURD["3"], "D": GOURD["4"], "E": (92, 62, 36, 255)}
BROAD = (".11.12.", "1112122", "1122223", "1223233", ".22333.", "..34...")
BROAD_S = (".1.1.", "11122", "12223", ".233.")


def gourd_vine_stages() -> list[Image.Image]:
    s0 = grown(VINE, (("11.12", "12323", "..3..", "..4.."), 5, 12))
    creep = ("3.......3.......", ".3.....3.3....33", "..33333...3333..", "................")
    s1 = grown(VINE, (creep, 0, 12), (BROAD_S, 1, 9), (BROAD_S, 9, 10), (("1", "3"), 7, 11))
    climb = ("....3.......3...", "...3.......3....", "...3......3.....", "....3.....3.....", ".....3...3......",
             "......333.......", ".....3...3......", "...33.....33....", "..3.........33..", "33............33")
    s2 = grown(VINE, (climb, 0, 6), (BROAD, 9, 9), (BROAD, 0, 10), (BROAD, 5, 6), (BROAD_S, 12, 5), (BROAD_S, 1, 6))
    clip(s2, VINE, (".w.", "wWw", ".w."), 4, 4)
    clip(s2, VINE, (".w.", "wWw", ".w."), 12, 12)
    fruit = ("..4...", "..3...", ".ECE..", "EABCE.", "EABCE.", ".EBE..", "EABCE.", "ABBBCE", "ABBBCE", "ABBCDE", "EBCDE.", ".EEE..")
    s3 = grown(VINE, (climb, 0, 6), (BROAD, 10, 9), (BROAD, 15, 10), (BROAD, 9, 2), (BROAD, 0, 3), (BROAD_S, 12, 6), (BROAD_S, 1, 8),
               (fruit, 5, 4))
    return [s0, s1, s2, s3]


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_items() -> dict[str, Image.Image]:
    return {
        "sinew": sinew(),
        "horn": horn(),
        "bark": bark(),
        "resin": resin(),
        "ochre": ochre(),
        "withe": withe(),
        "charcoal_powder": charcoal_powder(),
        "pitch_glue": pitch_glue(),
        "spear_point": spear_point(),
        "arrowhead": arrowhead(),
        "flint_scraper": flint_scraper(),
        "hand_axe": hand_axe(),
        "flint_spear": flint_spear(),
        "spear_thrower": spear_thrower(),
        "rough_stone_axe": rough_stone_axe(),
        "ground_stone_axe": ground_stone_axe(),
        "bone_needle": bone_needle(),
        "digging_stick": digging_stick(),
        "water_skin": water_skin(),
        "gourd": gourd(),
        "hot_stone": hot_stone(),
        "ember_jar": ember_jar(),
        "salt": salt(),
        "dried_meat": outline(paint(DRIED, STRIP)),
        "smoked_meat": smoked_meat(),
        "salted_meat": salted_meat(),
        "flour": flour(),
        "stew": stew(),
        "porridge": porridge(),
        "steamed_bun": steamed_bun(),
        "raw_clay_pot": pot(RAW_CLAY, RAW_CLAY["X"], RAW_CLAY["x"]),
        "brine_pot": brine_pot(),
        "raw_steamer": outline(paint(RAW_CLAY, STEAMER)),
        "steamer": outline(paint(FIRED_CLAY, STEAMER)),
        "wood_ash": wood_ash(),
        "barley": barley(),
        "bean": bean(),
        "flax_seeds": flax_seeds(),
        "hemp_seeds": hemp_seeds(),
        "gourd_seeds": gourd_seeds(),
        "flax_fiber": flax_fiber(),
        "hemp_fiber": hemp_fiber(),
        "manure": manure(),
        "river_mud": river_mud(),
        "agricultural_lime": agricultural_lime(),
        "gypsum_powder": gypsum_powder(),
        "superphosphate": granules(SUPERPHOSPHATE, "super"),
        "ammonium_sulfate": ammonium_sulfate(),
        "potash_fertilizer": granules(POTASH, "potash"),
        "nitre_fertilizer": nitre_fertilizer(),
        "thomas_phosphate": thomas_phosphate(),
        "wooden_plough": wooden_plough(),
        "flint_sickle": flint_sickle(),
        "leather_apron": leather_apron(),
        "leather_gloves": leather_gloves(),
        "thick_boots": thick_boots(),
        "straw_hat": straw_hat(),
        "cloth_mask": cloth_mask(),
        "limed_hide": outline(paint(LIMED, SWOLLEN_MAP)),
        "delimed_hide": outline(paint(DELIMED, LIMP_MAP)),
        "tanned_leather": outline(paint(TANNED, SHEET)),
        "tawed_leather": outline(paint(TAWED, SHEET)),
        "alum": alum(),
        "spindle": spindle(),
        "thread": thread(),
        "cloth": cloth(),
        "filter_cloth": filter_cloth(),
        "raw_fat": raw_fat(),
        "tallow": tallow(),
        "plant_oil": plant_oil(),
        "raw_oil_lamp": raw_oil_lamp(),
    }


def build_blocks() -> dict[str, Image.Image]:
    tapped = over(paint(SPRUCE, SPRUCE_BARK), SPRUCE, SPRUCE_CUT)
    oven = over(paint_bricks(), OVEN, OVEN_ARCH)
    lamp = paint(LAMP, LAMP_MAP)
    raw = pal(_1=(232, 104, 92), _2=(200, 62, 58), _3=(152, 38, 42), f=(250, 206, 190), g=(58, 20, 22))
    dried = pal(_1=(170, 78, 56), _2=(128, 50, 38), _3=(88, 32, 27), g=(40, 24, 20))
    smoked = pal(_1=(220, 150, 56), _2=(88, 52, 36), _3=(56, 34, 27), g=(26, 18, 16))
    return {
        "tapped_spruce_log": tapped,
        "tapped_spruce_log_ready": over(tapped, SPRUCE, SPRUCE_RUN),
        "quern": quern(),
        "bark_box": paint(BARK, BARK_BOX),
        "wicker_basket": wicker_basket(),
        "boiling_pit": pit(False),
        "boiling_pit_water": pit(True),
        "lean_to": lean_to(),
        "grass_bed": grass_bed(),
        "meat_rack": paint(PEELED, MEAT_RACK),
        "meat_rack_raw": strips(MEAT_STRIPS, raw),
        "meat_rack_dried": strips(DRIED_STRIPS, dried),
        "meat_rack_smoked": strips(DRIED_STRIPS, smoked),
        "clay_pot": clay_pot(),
        "brick_oven": oven,
        "brick_oven_lit": over(oven, OVEN_GLOW, OVEN_FIRE),
        "manure_pen": paint(TROUGH, MANURE_PEN),
        "tanning_pit": tanning_pit(),
        "hand_loom": hand_loom(),
        "oil_press": paint(TIMBER, OIL_PRESS),
        "oil_lamp": lamp,
        "oil_lamp_lit": over(lamp, LAMP, LAMP_FLAME),
        "tallow_candle": paint(CANDLE, CANDLE_MAP),
    }


def build_crops() -> dict[str, Image.Image]:
    stages = {"barley": barley_stages(), "bean": bean_stages(), "flax": flax_stages(), "hemp": hemp_stages(),
              "gourd_vine": gourd_vine_stages()}
    return {f"{crop}_stage{i}": img for crop, images in stages.items() for i, img in enumerate(images)}


def requested() -> set[str]:
    return set(re.findall(r"textures/((?:item|block)/\w+)\.png", REQUESTS.read_text(encoding="utf-8")))


def main() -> None:
    items, blocks, crops = build_items(), build_blocks(), build_crops()
    painted = {f"item/{n}": img for n, img in items.items()} | {f"block/{n}": img for n, img in (blocks | crops).items()}
    if painted.keys() != requested():
        raise ValueError(f"not in life.md: {sorted(painted.keys() - requested())}; unpainted: {sorted(requested() - painted.keys())}")
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{name}: {img.size} {img.mode}")
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, blocks), (BLOCK, crops)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    named = list(items.items())
    sheets = {"items_1": named[:36], "items_2": named[36:], "blocks": list(blocks.items()), "crops": list(crops.items())}
    for sheet, group in sheets.items():
        save(atlas(group, cols=4 if sheet == "crops" else 8), PREVIEW / f"atlas_life_{sheet}.png")
    print(f"{len(items)} items, {len(blocks)} blocks, {len(crops)} crop stages")


if __name__ == "__main__":
    main()

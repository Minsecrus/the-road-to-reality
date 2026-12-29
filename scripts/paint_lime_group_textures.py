#!/usr/bin/env python3
"""Paint the TRTR lime-and-glass and ore-dressing 16x16 textures.

Run:  python scripts/paint_lime_group_textures.py
Writes every texture listed in scripts/texture_requests/lime.md and dressing.md as
RGBA PNGs, plus labelled previews scripts/_texture_inspect/atlas_lime_group.png
(lime) and atlas_lime_group_2.png (dressing).

Conventions follow paint_m2_textures.py: character maps and small palettes, 1px
outline on items, light from the top left. Glass uses partial alpha and a dark
green outline. Seeded noise keeps the output identical between runs.
"""

from __future__ import annotations

import math
from random import Random
from typing import Callable

from PIL import Image

from paint_textures import BLOCK, CLEAR, FIBER, ITEM, K, PREVIEW, ROOT, STONE, WOOD, paint, save
from paint_m2_textures import (
    BOARD, BRICK_TONES, COPPER, FIRE, FIRED_CLAY, FURNACE, KILN_STONES, LID, MORTAR, MORTAR_DARK, RAW_CLAY,
    SPLIT_WOOD, art, atlas, over, paint_bricks, pal, stamp,
)

RGBA = tuple[int, int, int, int]
Palette = dict[str, RGBA]


# ---------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------

LIME = {"k": K, **pal(w=(255, 255, 255), _1=(250, 248, 240), _2=(230, 227, 216), _3=(202, 198, 186),
                      _4=(168, 163, 150), x=(134, 128, 116))}
HYDRAULIC = {"k": K, **pal(_1=(212, 201, 176), _2=(188, 175, 148), _3=(158, 145, 120), _4=(126, 114, 92),
                           x=(94, 84, 66))}
PUTTY = {"k": K, **pal(w=(255, 255, 255), _1=(252, 253, 251), _2=(230, 234, 234), _3=(198, 205, 208),
                       _4=(158, 166, 172)), "s": (226, 234, 238, 190)}
MORTAR_LIME = {**WOOD, **pal(_1=(234, 231, 222), _2=(210, 206, 195), _3=(180, 175, 163), _4=(146, 140, 128),
                             g=(140, 122, 92))}
MORTAR_HYDRAULIC = {**WOOD, **pal(_1=(168, 163, 153), _2=(138, 133, 123), _3=(110, 105, 96), _4=(84, 79, 72),
                                  g=(204, 186, 146))}
FIRECLAY = {"k": K, **pal(_1=(226, 215, 195), _2=(206, 193, 171), _3=(180, 165, 142), _4=(144, 130, 109),
                          x=(122, 107, 87))}
FIREBRICK = {"k": K, **pal(_1=(244, 220, 158), _2=(220, 188, 120), _3=(188, 152, 88), _4=(148, 114, 62),
                           x=(112, 80, 46))}
ASH = {"k": K, **pal(_1=(206, 205, 201), _2=(180, 179, 175), _3=(150, 148, 145), _4=(118, 116, 114),
                     x=(44, 41, 42))}
POTASH = {"k": K, **pal(w=(255, 255, 255), _1=(238, 232, 214), _2=(214, 204, 180), _3=(180, 167, 140),
                        _4=(142, 129, 104))}
BATCH = {"k": K, **pal(w=(252, 251, 246), W=(222, 219, 208), _1=(238, 220, 164), _2=(220, 198, 138),
                       _3=(192, 168, 110), _4=(154, 131, 82))}
TAILINGS = {"k": K, **pal(_1=(204, 203, 192), _2=(176, 175, 165), _3=(144, 143, 135), _4=(108, 108, 104),
                          w=(234, 238, 238), x=(58, 56, 58))}

# Glass: g/G thin and thick wall (translucent), e edge, d shade, w rim highlight.
GLASS: Palette = {
    "k": (34, 66, 52, 255),
    "w": (244, 255, 249, 255),
    "e": (204, 240, 218, 235),
    "g": (186, 230, 204, 105),
    "G": (148, 206, 174, 150),
    "d": (96, 156, 126, 205),
}

BOWL = {**FIRED_CLAY, **pal(a=(206, 148, 108), b=(172, 112, 76), c=(136, 82, 54), d=(98, 56, 38))}
GLAZE_ASH = {**BOWL, **pal(w=(206, 220, 196), _1=(170, 188, 158), _2=(142, 162, 132), _3=(112, 132, 106))}
GLAZE_LEAD = {**BOWL, **pal(w=(255, 238, 160), _1=(250, 200, 84), _2=(234, 162, 48), _3=(198, 118, 34))}
CROCK_FIRED = {"k": K, **pal(a=(188, 166, 140), b=(152, 130, 107), c=(118, 98, 79), d=(82, 66, 53),
                             x=(104, 84, 66), X=(36, 27, 22), r=(140, 100, 66), R=(100, 68, 44))}

IRON = pal(_0=(226, 228, 230), _1=(190, 193, 198), _2=(154, 157, 164), _3=(122, 125, 133), _4=(94, 96, 105),
           _5=(66, 67, 76), _6=(40, 40, 48), _7=(20, 19, 23))
GRANITE = pal(_1=(178, 176, 172), _2=(150, 148, 145), _3=(124, 122, 120), _4=(98, 96, 95), _5=(70, 68, 68),
              _6=(46, 44, 45))
WET_BOARD = pal(a=(134, 106, 74), b=(110, 85, 58), c=(90, 68, 46), d=(68, 50, 34), e=(42, 30, 22),
                s=(168, 150, 114), S=(136, 118, 86))
WATER = pal(_1=(150, 192, 204), _2=(88, 136, 154), _3=(60, 100, 120), _4=(42, 72, 90))
RUBBLE = pal(_1=(176, 162, 142), _2=(142, 128, 110), _3=(108, 96, 82), _4=(74, 64, 55), _0=(38, 31, 27))
RUBBLE_LIT = pal(_1=(150, 82, 58), _2=(116, 54, 40), _3=(86, 36, 28), _4=(58, 25, 21), _0=(28, 16, 14))
FROTH = pal(_1=(206, 214, 224), _2=(138, 145, 157), _3=(94, 99, 110), _4=(62, 65, 74), _5=(38, 40, 47))


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int, color: RGBA) -> None:
    """Fill the inclusive rectangle, wrapping at the tile edge."""
    px = img.load()
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x % 16, y % 16] = color


def dots(img: Image.Image, color: RGBA, *points: tuple[int, int]) -> None:
    px = img.load()
    for x, y in points:
        px[x % 16, y % 16] = color


def disc(img: Image.Image, cx: float, cy: float, r: float,
         shade: Callable[[float, float, float], RGBA | None]) -> None:
    """Colour each pixel whose centre lies within r; shade(dx, dy, distance) may return None to skip."""
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            d = math.hypot(dx, dy)
            if d <= r:
                color = shade(dx, dy, d)
                if color:
                    px[x, y] = color


def mix(a: RGBA, b: RGBA, t: float) -> RGBA:
    return (*(round(a[i] + (b[i] - a[i]) * t) for i in range(3)), 255)


def runs(rng: Random, base: str, accents: str, chance: float, longest: int = 5) -> str:
    """One 16px row of base tone with short horizontal runs of accent tones."""
    row = [base] * 16
    x = 0
    while x < 16:
        if rng.random() < chance:
            tone, length = rng.choice(accents), rng.randint(2, longest)
            for i in range(length):
                row[(x + i) % 16] = tone
            x += length
        x += rng.randint(1, 3)
    return "".join(row)


def transpose(img: Image.Image) -> Image.Image:
    return img.transpose(Image.Transpose.TRANSPOSE)


# ---------------------------------------------------------------------------
# Lime items
# ---------------------------------------------------------------------------

QUICKLIME = art(
    "................",
    "................",
    "......kkkk......",
    "....kk1112kkk...",
    "...k1112221123k.",
    "..k1112x2111233k",
    "..k112x2211x234k",
    ".k1112x221x2334k",
    ".k11122x2x22334k",
    "k111222xx223344k",
    "k1122x2x2233x44k",
    "k122x222x23x344k",
    ".k2x22333x33444k",
    ".kk22333k34444k.",
    "...kkkkk.kkkkk..",
    "................",
)

SLAKED_LIME = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "......kkkk......",
    "....kk1112kk....",
    "...k11111222kk..",
    "..k11112122223k.",
    ".k111121222233k.",
    ".k1121222222333k",
    "k12222222323334k",
    "k22232333333444k",
    ".kkkkkkkkkkkkkk.",
)

FRESH_LIME_PUTTY = art(
    ".....s..........",
    "....ss...s......",
    "....s....ss.....",
    ".....s....s.....",
    ".....s...s......",
    "....s....s......",
    "......kkkk......",
    "...kkk1112kk....",
    "..k11331112kkk..",
    ".k1111233211122k",
    ".k1122211332223k",
    "k11333111223322k",
    "k1122331112233k.",
    "k22333222333334k",
    ".kk4433444444kk.",
    "...kkkkkkkkkk...",
)

LIME_PUTTY = art(
    "................",
    "................",
    "................",
    "................",
    "......kkkk......",
    "....kk2222kk....",
    "...k22ww2222k...",
    "..k22wwww2223k..",
    "..k2wwww222233k.",
    ".k22www22222333k",
    ".k22222222w2333k",
    "k22222222ww3334k",
    "k32222222223334k",
    "k33322223333344k",
    ".k443333333444k.",
    "..kkkkkkkkkkkk..",
)

MORTAR_BOARD = art(
    "................",
    "................",
    "................",
    "......kkkk......",
    "....kk1112kk....",
    "...k111g2223k...",
    "..k11g12222g3k..",
    "..k1112g222333k.",
    ".k11222223g2334k",
    ".k2g22322333g44k",
    "kkkkkkkkkkkkkkkk",
    "kHHHLHHHHHLLLLMk",
    "kMMMMMMMMMMMMMDk",
    ".kkkkkkMDkkkkkk.",
    "......kMDk......",
    ".......kk.......",
)

LIMEWASH = {**WOOD, **pal(w=(252, 252, 248), W=(222, 226, 224), e=(206, 182, 124), i=(150, 153, 160),
                          I=(94, 96, 105))}
LIMEWASH_MAP = art(
    ".....kkkkkk.....",
    "...kkeeeeeekk...",
    "..kekk....kkek..",
    ".kek........kek.",
    ".kekkkkkkkkkkek.",
    ".kHHHHHHHHHHLLk.",
    ".kHWWWWWWWWWWLk.",
    ".kHwwwwWWwwwwLk.",
    ".kLHwwwwwwwwLMk.",
    ".kHLLwLLLLwLLMk.",
    "..kHLwHLLMwLMk..",
    "..kiiwiiiiiIIk..",
    "..kHLwHLLMHLMk..",
    "...kLMHLLMLDk...",
    "...kIIIIIIIIk...",
    "....kkkkkkkk....",
)

FIRECLAY_BALL = art(
    "................",
    "................",
    ".....kkkkkk.....",
    "...kk112222kk...",
    "..k1111222223k..",
    "..k1111222233k..",
    ".k111122222333k.",
    ".k1112222x2333k.",
    ".k112222223334k.",
    ".k222222233334k.",
    ".k22x222333344k.",
    "..k2223333344k..",
    "..k3333344444k..",
    "...kk444444kk...",
    ".....kkkkkk.....",
    "................",
)

CHAMOTTE = art(
    "................",
    "................",
    ".....kkkkkkk....",
    "...kk1111222kk..",
    "..k111112x2233k.",
    ".k11112x222x33k.",
    ".k1122x2222x333k",
    ".k122x2222x3334k",
    "k222xx222x33334k",
    "k22x22xx233x344k",
    "k2x2222233x3444k",
    ".k222223333x44k.",
    ".kk33333334444k.",
    "...kk444444kkk..",
    ".....kkkkkk.....",
    "................",
)

GROG = art(
    "................",
    "................",
    "................",
    "......kkkk......",
    ".....k112xk.....",
    "....kx123xkk....",
    "...k11x3x112k...",
    "..k1122x1122xk..",
    "..k223xx2233xk..",
    ".kx33x11x33x12k.",
    ".k11xx1223x1223k",
    "k1122x2233x2233k",
    "k2233xx33xxx334k",
    "kx33x44x344xx44k",
    ".kkkkkkkkkkkkkk.",
    "................",
)

# Oblique brick: top face 1, front face 2/3, end face c/d.
BRICK_ITEM = art(
    "................",
    "................",
    "................",
    "....kkkkkkkkkkk.",
    "...k11111111112k",
    "..k111x1111112ck",
    ".k11111111x12cck",
    "k11111111112ccck",
    "k22222222223ccck",
    "k2222x222223ccdk",
    "k22222222x23cdk.",
    "k22x22222233dk..",
    "k33333333333k...",
    ".kkkkkkkkkkk....",
    "................",
    "................",
)
RAW_BRICK = {**FIRECLAY, **pal(_1=(214, 203, 184), _2=(188, 175, 154), _3=(162, 148, 127), c=(142, 128, 108),
                               d=(118, 104, 86), x=(146, 131, 110))}
FIRED_BRICK = {**FIREBRICK, "c": FIREBRICK["3"], "d": FIREBRICK["4"], "x": (166, 116, 62, 255)}

WOOD_ASH = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "......kkkk......",
    "....kk1112kk....",
    "...k11121222k...",
    "..k11xx122123k..",
    ".k112x2222x233k.",
    ".k1212212232333k",
    "k21x222232xx333k",
    "k22323x23333444k",
    ".kkkkkkkkkkkkkk.",
    "................",
)

POTASH_MAP = art(
    "................",
    "................",
    "................",
    "................",
    "....k....k......",
    "...kwk..kwkk....",
    "...k1kkk1w2kkk..",
    "..k1w211123w2k..",
    ".k1w13w122w123k.",
    ".k113113311233k.",
    "k1w2312w3312w33k",
    "k112311231w2334k",
    "k23w2323w233344k",
    "k33444344434444k",
    ".kkkkkkkkkkkkkk.",
    "................",
)

GLASS_BATCH = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......kk.......",
    ".....kkwwkk.....",
    "....k1wwww2k....",
    "...k112wWw22k...",
    "..k1ww122222Wk..",
    ".k11wwW2222wW3k.",
    ".k1122222Ww2233k",
    "k122wW223wW2333k",
    "k22333W23333444k",
    ".kkkkkkkkkkkkkk.",
    "................",
)

BLOWPIPE_MAP = art(
    "............kkk.",
    "...........khhkk",
    "..........khhxlk",
    "..........kllmmk",
    ".........khlmkk.",
    "........khlmk...",
    ".......khlmk....",
    "......khlmk.....",
    ".....kglmk......",
    "....kgfek.......",
    "...kgfek........",
    "..khfek.........",
    ".khhlk..........",
    "khxlmk..........",
    "kllmk...........",
    ".kkk............",
)

GLASS_FLASK = art(
    "................",
    ".....kkkkkk.....",
    ".....kweeek.....",
    "......kwdk......",
    "......kwdk......",
    "......kwdk......",
    ".....kwggdk.....",
    "...kkwggggdkk...",
    "..kwwggggggGdk..",
    "..kwwgggggGGdk..",
    ".kwwgggggggGGdk.",
    ".kwggggggggGGdk.",
    "..kggggggwGGdk..",
    "..kdgggwwGGddk..",
    "...kkddddddkk...",
    ".....kkkkkk.....",
)

GLASS_RETORT = art(
    "................",
    ".....kkkkk......",
    "....kwwweekk....",
    "...kwggggGeekk..",
    "..kwggkkkGGGeek.",
    "..kwgggGkkkGGedk",
    ".kwwgggGGk.kkGdk",
    "kwwgggggGGk.kwdk",
    "kwggggggGGdkkwdk",
    "kwggggggGGdk.kwk",
    "kggggggwGGdk.kdk",
    "kgggggwGGddk..k.",
    ".kdgggGGGdk.....",
    "..kkddddkk......",
    "....kkkk........",
    "................",
)

GLASS_TUBE = art(
    "................",
    "................",
    "....kkkkkkkkkkk.",
    "...kwwwwewwwwwek",
    "..kwgggddddddddk",
    "..kwgdkkkkkkkkk.",
    "..kwdk..........",
    "..kwdk..........",
    "..kwdk..........",
    "..kedk..........",
    "..kwdk..........",
    "..kwdk..........",
    "..kwdk..........",
    "..kwdk..........",
    "..keek..........",
    "...kk...........",
)

GLASS_LENS = art(
    "......kkkkk.....",
    "....kkwwwedkk...",
    "...kwwwggeGddk..",
    "..kwwwggggeGddk.",
    "..kwwgggggeGddk.",
    ".kwwgggggggeGdk.",
    ".kwwgggggggeGdk.",
    ".kwggggggggeGdk.",
    ".kwggggggwgeGdk.",
    ".kwgggggwwgeGdk.",
    "..kwgggwwgeGddk.",
    "..kegggwggeGdk..",
    "...kegggGeGddk..",
    "....kkdeeGkk....",
    "......kkkk......",
    "................",
)

LAMP_CHIMNEY = art(
    ".....kkkkkk.....",
    "....kwddddek....",
    "....kweeeedk....",
    "....kwgggGdk....",
    "....kwgggGdk....",
    "....kwgggGdk....",
    "....kwgggGdk....",
    "...kwwgggGGdk...",
    "..kwwggggggGdk..",
    "..kwwggggggGdk..",
    "..kwwgggggGGdk..",
    "..kwggggggGGdk..",
    "...kwgggGGGdk...",
    "....kwggGGdk....",
    "....kweeeedk....",
    ".....kkkkkk.....",
)

GLASS_CYLINDER = art(
    "................",
    "..........kkkk..",
    ".........kwwgGk.",
    "........kwwgggGk",
    ".......kwwgggGdk",
    "......kwwgggGGdk",
    ".....kwwgggGGdk.",
    "....kwwgggGGdk..",
    "...kwwgggGGdk...",
    "..kwwgggGGdk....",
    ".kwwgggGGdk.....",
    "kwwgggGGdk......",
    "kwgggGGdk.......",
    "kgggGGdk........",
    ".kGGddk.........",
    "..kkkk..........",
)

GLAZE_BOWL = art(
    "................",
    "................",
    "................",
    "................",
    "....kkkkkkkk....",
    "..kkaaaaaaabkk..",
    ".kaa12222223bck.",
    "ka1122w222333bck",
    "kb12222ww2333cdk",
    "kab2333333332cdk",
    "kaab2bbbb2bb2cdk",
    ".kab2bbbb2bccdk.",
    ".kabbbbbbbcccdk.",
    "..kabbbbbcccdk..",
    "...kkbccccdkk...",
    ".....kkkkkk.....",
)

CROCK = art(
    "....kkkkkkkk....",
    "...krrrrrrrRk...",
    "...krXXXXXXRk...",
    "...kRrrrrrRRk...",
    "....kRRRRRRk....",
    "...kabbbbbcdk...",
    "..kaabbbbbbcdk..",
    "..kabbbbbbbcdk..",
    "..kxxxxxxxxxdk..",
    "..kabbbbbbbcdk..",
    "..kabbbbbbbcdk..",
    "..kabbbbbbbcdk..",
    "..kabbbbbbccdk..",
    "..kabbbbbbccdk..",
    "...kbbbbbccdk...",
    "....kkkkkkkk....",
)
CROCK_RAW = {**RAW_CLAY, "x": RAW_CLAY["c"]}

# ---------------------------------------------------------------------------
# Dressing items
# ---------------------------------------------------------------------------

TAILINGS_MAP = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "......kkkkk.....",
    "....kk11122kk...",
    "...k1w1122x23k..",
    "..k1w1x2222233k.",
    ".k111222232x233k",
    ".k12x22233223x3k",
    "k22233x33334444k",
    "k44444444444444k",
    ".kkkkkkkkkkkkkk.",
)

REAGENT = {**FIRED_CLAY, **pal(o=(222, 144, 42), O=(255, 208, 104), q=(166, 92, 26), r=(222, 146, 104),
                               R=(150, 76, 48))}
FLOTATION_REAGENT = art(
    "................",
    "................",
    "................",
    ".....kkkkkk.....",
    "...kkoOOoookk...",
    "..kroOOoooqqrk..",
    "..kRqoooqqqqRk..",
    "..kkRroqrroRkk..",
    "..kabbobbbqcdk..",
    ".kaabbqbbbbccdk.",
    ".kaabbbbbbbccdk.",
    ".kabbbbbbbcccdk.",
    "..kabbbbbcccdk..",
    "...kbbccccddk...",
    "....kkkkkkkk....",
    "................",
)

GOLD_PAN = {**WOOD, **pal(s=(52, 46, 46), S=(82, 72, 66), y=(255, 214, 72))}
GOLD_PAN_MAP = art(
    "................",
    "................",
    "....kkkkkkkk....",
    "..kkHHHHHHHLkk..",
    ".kHHDDMMMMDDLLk.",
    "kHLDMMMMMMMMMLLk",
    "kHDMMMLLLLLLMMLk",
    "kHDMLLLLLLLLLMLk",
    "kHMLLLLSsLLLLLLk",
    "kHMLLSsssysSLLLk",
    "kLHMSsyssssssLMk",
    ".kLHMSssssySLMk.",
    ".kMLHLLLLLLLMDk.",
    "..kkMMMMMMMDkk..",
    "....kkkkkkkk....",
    "................",
)

LODESTONE = {"k": K, **pal(w=(196, 202, 212), _1=(126, 130, 140), _2=(94, 97, 107), _3=(68, 70, 79),
                           _4=(49, 50, 58), _5=(33, 33, 40), i=(176, 180, 188), I=(112, 115, 125))}
HAND_LODESTONE = art(
    "................",
    "................",
    "...kkkkk........",
    "..k112233kk.....",
    ".k11223334kkkkk.",
    ".k12w23344kIkiik",
    "k12233344kiikikk",
    "k2233w444kIkiiIk",
    "k2333444kiiIkkk.",
    "k3344455kIkiiik.",
    "k3444455kiikIkk.",
    ".k445555kIkkiik.",
    ".kk5555kkikkikk.",
    "...kkkk..kk.kk..",
    "................",
    "................",
)


# ---------------------------------------------------------------------------
# Rock and clay blocks
# ---------------------------------------------------------------------------

def bedded(palette: Palette, beds: str, seed: str, chance: float) -> Image.Image:
    """Sedimentary rock: one base tone per row, broken by short runs of the neighbouring tones."""
    rng = Random(seed)
    near = {"1": "2", "2": "13", "3": "24", "4": "3", "5": "4"}
    return paint(palette, tuple(runs(rng, tone, near[tone], chance) for tone in beds))


def paint_limestone() -> Image.Image:
    palette = pal(_1=(230, 224, 206), _2=(216, 209, 190), _3=(200, 192, 172), _4=(178, 170, 150),
                  w=(244, 240, 228), s=(164, 154, 134))
    img = bedded(palette, "2122322412223224", "limestone", 0.55)
    shell = (".ww.", "wssw")
    stamp(img, palette, shell, 3, 4)
    stamp(img, palette, shell, 11, 9)
    stamp(img, palette, ("ws", ".w"), 6, 12)
    stamp(img, palette, ("sw",), 13, 1)
    return img


def paint_marly_limestone() -> Image.Image:
    palette = pal(_1=(204, 191, 156), _2=(188, 174, 138), _3=(170, 155, 119), _4=(142, 125, 90), _5=(112, 96, 67))
    img = bedded(palette, "2232332223323322", "marly", 0.6)
    # Wavy clay seams: y offset per column.
    px = img.load()
    for y0, wave in ((3, "0001111000011110"), (8, "1110000111000011"), (13, "0011100000111000")):
        for x, step in enumerate(wave):
            y = y0 + int(step)
            px[x, y] = palette["5" if (x * 7 + y0) % 5 else "4"]
            if (x + y0) % 3:
                px[x, y + 1] = palette["4"]
    return img


def paint_fireclay() -> Image.Image:
    palette = pal(_1=(216, 206, 189), _2=(204, 193, 175), _3=(191, 179, 160), _4=(174, 161, 141), r=(142, 126, 104))
    img = paint(palette, art(
        "2222333222112222",
        "2112233322222223",
        "1112222333222333",
        "2122222223333322",
        "2222111222233222",
        "3222211122222222",
        "3332222222211122",
        "2333222222111122",
        "2222232222221222",
        "2222333322222223",
        "1122233332222333",
        "1112222233322222",
        "2122222222222211",
        "2222211122332111",
        "3322111222333222",
        "3332222222233322",
    ))
    # A few root traces.
    dots(img, palette["r"], (4, 2), (4, 3), (12, 8), (13, 9), (13, 10), (7, 12))
    dots(img, palette["4"], (5, 4), (12, 7), (7, 13), (3, 1), (6, 11))
    return img


def paint_tabby() -> Image.Image:
    palette = pal(_1=(238, 234, 223), _2=(225, 220, 207), _3=(208, 202, 187), _4=(186, 179, 163), g=(150, 128, 92),
                  G=(196, 172, 126), p=(162, 158, 152), P=(122, 118, 113), b=(172, 126, 92), B=(130, 92, 66))
    rng = Random("tabby")
    img = paint(palette, tuple(runs(rng, tone, "13" if tone == "2" else "2", 0.5, 3) for tone in "2222222322222223"))
    # Faint lift lines left by ramming.
    for y in (7, 15):
        for x in range(16):
            if (x * 5 + y) % 7 not in (0, 3):
                dots(img, palette["4"], (x, y))
    dots(img, palette["g"], (1, 2), (9, 1), (14, 5), (4, 10), (12, 13), (7, 9), (0, 13))
    dots(img, palette["G"], (6, 0), (2, 5), (11, 4), (15, 10), (9, 12), (3, 14), (13, 0), (6, 6))
    stamp(img, palette, (".pp", "ppP", ".PP"), 4, 2)
    stamp(img, palette, ("bb", "bB"), 11, 9)
    stamp(img, palette, ("pp", "pP"), 1, 11)
    stamp(img, palette, ("bB",), 8, 5)
    stamp(img, palette, ("ppP",), 13, 2)
    stamp(img, palette, ("bB",), 6, 13)
    return img


# ---------------------------------------------------------------------------
# Brick blocks
# ---------------------------------------------------------------------------

BUFF_TONES = {
    "red": ((236, 209, 146, 255), (212, 178, 110, 255), (176, 140, 80, 255)),
    "dark": ((218, 184, 122, 255), (190, 152, 90, 255), (152, 116, 64, 255)),
    "warm": ((246, 226, 170, 255), (226, 198, 134, 255), (190, 156, 94, 255)),
}
BUFF_JOINT, BUFF_JOINT_LO = (98, 78, 56, 255), (78, 60, 43, 255)
WHITE_JOINT, WHITE_JOINT_LO = (240, 237, 229, 255), (218, 214, 204, 255)
WET_JOINT, WET_JOINT_LO, WET_GLOSS = (124, 123, 121, 255), (102, 101, 100, 255), (178, 184, 188, 255)

Course = tuple[int, tuple[tuple[int, str], ...]]
RUNNING_BOND: tuple[Course, ...] = (
    (0, ((7, "red"), (7, "warm"))),
    (4, ((7, "dark"), (7, "red"))),
    (0, ((7, "warm"), (7, "dark"))),
    (4, ((7, "red"), (7, "warm"))),
)
LONG_BOND: tuple[Course, ...] = (
    (0, ((11, "red"), (3, "dark"))),
    (8, ((11, "warm"), (3, "red"))),
    (3, ((11, "dark"), (3, "warm"))),
    (11, ((11, "red"), (3, "dark"))),
)


def brickwork(tones: dict[str, tuple[RGBA, RGBA, RGBA]], joint: RGBA, joint_lo: RGBA,
              courses: tuple[Course, ...] = RUNNING_BOND) -> Image.Image:
    """4px courses: 3px of brick with a lit top edge, then a bed joint; same shading as paint_bricks()."""
    img = Image.new("RGBA", (16, 16), joint)
    px = img.load()
    for row, (x, bricks) in enumerate(courses):
        y = row * 4
        for length, tone in bricks:
            hi, face, lo = tones[tone]
            for i in range(length):
                px[(x + i) % 16, y] = hi if i < length - 1 else face
                px[(x + i) % 16, y + 1] = face if i else hi
                px[(x + i) % 16, y + 2] = lo if i else face
            x += length + 1
        for i in range(16):
            px[i, y + 3] = joint_lo
    return img


def with_specks(img: Image.Image) -> Image.Image:
    dots(img, (156, 106, 58, 255), (2, 1), (12, 1), (9, 5), (5, 9), (13, 10), (8, 13), (1, 14))
    return img


def wet(img: Image.Image) -> Image.Image:
    px = img.load()
    for y in range(16):
        for x in range(16):
            if px[x, y] in (WET_JOINT, WET_JOINT_LO) and (x + y * 3) % 11 < 3:
                px[x, y] = WET_GLOSS
    return img


def sooty(img: Image.Image) -> Image.Image:
    """Smoke stain fading down from the top edge, longer in a few columns."""
    img = img.copy()
    px = img.load()
    reach = (3, 4, 4, 5, 3, 4, 6, 6, 5, 4, 3, 5, 6, 4, 3, 4)
    for x in range(16):
        for y in range(reach[x]):
            px[x, y] = mix(px[x, y], (28, 22, 21, 255), 0.42 * (1 - y / reach[x]) + 0.06)
    return img


HEARTH = {**FURNACE, **pal(a=(222, 128, 84), b=(194, 98, 62), c=(152, 70, 46), z=(58, 42, 35))}
DRAW_HOLE = art(
    "................",
    "................",
    "................",
    ".....zzzzzz.....",
    "...zzabzabbzz...",
    "..zabczabczabz..",
    "..zbczKKKKzbcz..",
    ".zzzzKKKKKKzzzz.",
    ".zabzKKKKKKzabz.",
    ".zbczKKKKKKzbcz.",
    ".zzzzKKKKKKzzzz.",
    ".zabzKKKKKKzabz.",
    ".zbczKKKKKKzbcz.",
    ".zzzzJKKKKJzzzz.",
    ".zabzJJIJJIzabz.",
    ".zbczIIJIIIzbcz.",
)
DRAW_FIRE = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "......gggg......",
    ".....gRooRg.....",
    "....gRoOOoRg....",
    "....goOOyOog....",
    "....goOyyOog....",
    "....GOyyyyOG....",
    "....GOyYYyOG....",
    "....GOyYYyOG....",
    "....GoOyyOoG....",
    "....gcOcrOcg....",
    "....grcOrcrg....",
)
FLUE_TOP = art(
    "................",
    "................",
    "................",
    "...zzzzzzzzzz...",
    "...zccccccccz...",
    "...zcIIIIIIbz...",
    "...zcIKKKKJbz...",
    "...zcIKKKKJbz...",
    "...zcIKKKKJbz...",
    "...zcIKKKKJbz...",
    "...zcJJJJJJbz...",
    "...zbaaaaaabz...",
    "...zzzzzzzzzz...",
    "................",
    "................",
    "................",
)

GLORY_FRAME = {**FURNACE, **pal(a=(252, 236, 190), b=(230, 204, 144), c=(194, 160, 100), d=(150, 116, 66),
                                e=(104, 76, 44), z=(78, 60, 43))}
GLORY_HOLE = art(
    "................",
    "................",
    "....zzzzzzzz....",
    "...zaaaabbbbz...",
    "..zaabKKKKbbcz..",
    "..zabKKKKKKbcz..",
    "..zaKKKKKKKKcz..",
    "..zaKKKKKKKKcz..",
    "..zbKKKKKKKKcz..",
    "..zbKKKKKKKJcz..",
    "..zbbKKKKJJccz..",
    "..zbbbJJJIccdz..",
    "...zbccccccdz...",
    "....zzzzzzzz....",
    "................",
    "................",
)
GLORY_FIRE = art(
    "................",
    "................",
    "................",
    "................",
    "......OOOO......",
    ".....OyYYyO.....",
    "....OyYWWYyO....",
    "....yYWWWWYy....",
    "....yYWWWWYy....",
    "....OyYWWYyO....",
    ".....OyYYyO.....",
    "......OOOo......",
    "................",
    "................",
    "................",
    "................",
)
GLORY_LIGHT = {**FIRE, **pal(O=(255, 176, 60), y=(255, 222, 110), Y=(255, 246, 180), W=(255, 255, 236))}

OVEN_ROOF = art(
    "................",
    "................",
    "..zzzzzzzzzzzz..",
    "..zaaaaaaaaaaz..",
    "..zabbbbbbbbbz..",
    "..zabbbbcbbbbz..",
    "..zabcbbzbbbbz..",
    "..zabbbbczbbbz..",
    "..zabbbbbbzcbz..",
    "..zacbbbbbbbbz..",
    "..zabbbbbbcbbz..",
    "..zabbcbbbbbbz..",
    "..zcccccccccdz..",
    "..zzzzzzzzzzzz..",
    "................",
    "................",
)
ROOF = {**FIRED_CLAY, "z": (58, 38, 31, 255)}
OVEN_DOOR = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    ".zzzzzzzzzzzzzz.",
    ".zaaaaaaabbbbbz.",
    ".zcccccccccccdz.",
    ".zzKKKKKKKKKKzz.",
    ".zcKKKKKKKKKKcz.",
    ".zcKKKKKKKKKKcz.",
    ".zcKKKKKKKKKJcz.",
    ".zcJJJIJJJIJJcz.",
    ".zzbbbbbbcccczz.",
    "................",
    "................",
)
OVEN_GLOW = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "...pppqqqqppp...",
    "...pqqrrrrqqp...",
    "...qrrssssrrq...",
    "...qrssssssrq...",
    "...pcrqcrsqcp...",
    "................",
    "................",
    "................",
)
DULL_RED = pal(p=(86, 22, 16), q=(128, 32, 20), r=(174, 50, 26), s=(214, 82, 38), c=(48, 22, 18))

PIT_SHADOW = (112, 106, 100, 255)


def paint_pit_top() -> Image.Image:
    img = Image.new("RGBA", (16, 16), MORTAR)
    tones = list(BRICK_TONES.values())
    # Header bricks laid around the rim: (x, y, w, h).
    bricks = [(0, 0, 5, 3), (6, 0, 4, 3), (11, 0, 5, 3), (0, 13, 5, 3), (6, 13, 4, 3), (11, 13, 5, 3),
              (0, 4, 3, 4), (0, 9, 3, 3), (13, 4, 3, 3), (13, 8, 3, 4)]
    for i, (x, y, w, h) in enumerate(bricks):
        hi, face, lo = tones[(i * 2 + i // 3) % 3]
        rect(img, x, y, x + w - 1, y + h - 1, face)
        rect(img, x, y, x + w - 1, y, hi)
        rect(img, x, y + h - 1, x + w - 1, y + h - 1, lo)
    stamp(img, {**PUTTY, "n": PIT_SHADOW, "m": MORTAR_DARK}, (
        "nnnnnnnnnn",
        "n333333333",
        "n332222232",
        "n3221ww122",
        "n321ww2212",
        "n322211122",
        "n223221w12",
        "n32232ww12",
        "n322211122",
        "n322222222",
    ), 3, 3)
    return img


ROUGH = {**STONE, "4": (74, 68, 60, 255)}


def rough_stones(*stones: tuple[str, int, int]) -> Image.Image:
    img = Image.new("RGBA", (16, 16), (92, 86, 76, 255))
    for name, x, y in stones:
        stamp(img, ROUGH, tuple("".join("4" if c != "." else "." for c in row) for row in KILN_STONES[name]), x + 1, y + 1)
    for name, x, y in stones:
        stamp(img, ROUGH, KILN_STONES[name], x, y)
    return img


def paint_pit_side() -> Image.Image:
    img = rough_stones(("C", 0, 4), ("A", 8, 4), ("D", 14, 5), ("A", 13, 9), ("C", 6, 8), ("B", 2, 10),
                       ("A", 9, 13), ("B", 4, 14), ("D", 15, 14))
    top = brickwork(BRICK_TONES, MORTAR, MORTAR_DARK).crop((0, 0, 16, 4))
    img.paste(top, (0, 0))
    lime = {"w": (250, 249, 244, 255), "v": (220, 218, 210, 255)}
    stamp(img, lime, ("wwww.", ".wwv.", ".wv..", ".w...", ".w...", ".v..."), 2, 0)
    stamp(img, lime, (".wwwww", "..wwv.", "..wv..", "...w..", "...w..", "...w..", "...v.."), 8, 0)
    stamp(img, lime, ("w", "v"), 5, 7)
    stamp(img, lime, ("wv",), 13, 9)
    stamp(img, lime, ("w",), 7, 11)
    return img


PIT_BOTTOM = art(
    "ssttttc4sttttttc",
    "sttotttcsttottoc",
    "sttttottcttttooc",
    "tttttttoctttoonc",
    "tottttoocooonncc",
    "ttottooncccccc4s",
    "ooooonnccsstttcs",
    "cccccccsstttttoc",
    "ssttt4csttottttc",
    "stttotcsttttottc",
    "sttttocttttttooc",
    "tttotoctottttonc",
    "ttttoocttttooonc",
    "ottoonctoooonncc",
    "ooonnccoonnccc4t",
    "ccccc4ccccc4cccc",
)


# ---------------------------------------------------------------------------
# Dressing: shared wood and iron
# ---------------------------------------------------------------------------

def boards(palette: Palette, seed: str, vertical: bool = False, seams: tuple[int, ...] = (3, 7, 11, 15)) -> Image.Image:
    """Sawn boards with grain streaks; the row under each seam is the lit upper edge."""
    rng = Random(seed)
    lines = []
    for y in range(16):
        if y in seams:
            lines.append(runs(rng, "e", "d", 0.3, 2))
        elif (y - 1) % 16 in seams:
            lines.append(runs(rng, "a", "b", 0.35, 3))
        else:
            lines.append(runs(rng, "b", "bcc", 0.45, 4))
    img = paint(palette, tuple(lines))
    return transpose(img) if vertical else img


def wood_box(seed: str) -> Image.Image:
    """Horizontal boards between two corner posts: the wall of a wooden machine."""
    img = boards(BOARD, seed)
    for x in (0, 14):
        rect(img, x, 0, x, 15, BOARD["a"])
        rect(img, x + 1, 0, x + 1, 15, BOARD["c"])
    rect(img, 2, 0, 2, 15, BOARD["e"])
    rect(img, 13, 0, 13, 15, BOARD["e"])
    dots(img, BOARD["n"], (0, 2), (0, 10), (14, 5), (14, 13))
    return img


def wood_rim(img: Image.Image) -> None:
    """Top edge of a wooden box: a 2px board frame around whatever is inside."""
    b = BOARD
    rect(img, 0, 0, 15, 0, b["a"])
    rect(img, 0, 1, 15, 1, b["b"])
    rect(img, 0, 14, 15, 14, b["b"])
    rect(img, 0, 15, 15, 15, b["d"])
    rect(img, 0, 1, 0, 14, b["a"])
    rect(img, 1, 1, 1, 14, b["b"])
    rect(img, 14, 1, 14, 14, b["b"])
    rect(img, 15, 1, 15, 14, b["d"])
    dots(img, b["c"], (4, 1), (5, 1), (10, 1), (11, 0), (7, 14), (8, 14), (12, 14), (1, 6), (1, 7), (14, 9), (14, 10))
    dots(img, b["n"], (1, 1), (14, 1), (1, 14), (14, 14))


def rivet(img: Image.Image, *points: tuple[int, int]) -> None:
    for x, y in points:
        dots(img, IRON["5"], (x + 1, y + 1))
        dots(img, IRON["0"], (x, y))


def iron_plate(seed: str, corners: bool = True) -> Image.Image:
    rng = Random(seed)
    img = paint(IRON, tuple(runs(rng, "3", "3324", 0.35, 4) for _ in range(16)))
    rect(img, 0, 0, 15, 0, IRON["1"])
    rect(img, 0, 0, 0, 15, IRON["2"])
    rect(img, 0, 15, 15, 15, IRON["5"])
    rect(img, 15, 1, 15, 15, IRON["5"])
    if corners:
        rivet(img, (2, 2), (12, 2), (2, 12), (12, 12))
    return img


LUMPS = {
    "A": (".112.", "11223", "12233", "22334", ".344."),
    "B": (".12.", "1223", "2234", ".34."),
    "C": (".1122.", "112223", "122334", ".2344."),
    "D": ("12.", "123", ".34"),
}
LUMP_LAYOUT = (
    ("C", 0, 0), ("B", 6, 1), ("A", 10, 0), ("D", 15, 3), ("B", 3, 4), ("A", 7, 5), ("C", 12, 5),
    ("A", 0, 8), ("D", 5, 9), ("B", 8, 10), ("C", 11, 9), ("D", 4, 12), ("B", 0, 13), ("C", 6, 13), ("A", 12, 12),
)


def rubble(palette: Palette, tints: tuple[Palette, ...] = ()) -> Image.Image:
    img = Image.new("RGBA", (16, 16), palette["0"])
    looks = (palette, *tints)
    for i, (lump, x, y) in enumerate(LUMP_LAYOUT):
        stamp(img, looks[i % len(looks)], LUMPS[lump], x, y)
    return img


GREY_RUBBLE = {**RUBBLE, **pal(_1=(170, 168, 162), _2=(136, 134, 129), _3=(102, 100, 97), _4=(70, 68, 67))}


# ---------------------------------------------------------------------------
# Dressing: hand devices
# ---------------------------------------------------------------------------

def paint_sorting_top() -> Image.Image:
    slate = pal(_1=(170, 173, 176), _2=(148, 151, 155), _3=(131, 134, 139), _4=(108, 111, 117), x=(196, 199, 201))
    rng = Random("sorting")
    img = paint(slate, tuple(runs(rng, "2", "2313", 0.4, 6) for _ in range(16)))
    rect(img, 0, 0, 15, 0, slate["1"])
    rect(img, 0, 0, 0, 15, slate["1"])
    rect(img, 0, 15, 15, 15, slate["4"])
    rect(img, 15, 0, 15, 15, slate["4"])
    dots(img, slate["x"], *((3 + i, 12 - i // 2) for i in range(7)))
    dots(img, slate["4"], *((3 + i, 13 - i // 2) for i in range(7)))
    chips = {**GREY_RUBBLE, **pal(g=(76, 196, 124), G=(32, 146, 88), b=(152, 122, 88), B=(104, 82, 60), z=(84, 86, 92))}
    stamp(img, chips, ("12.", "234", ".zz"), 3, 3)
    stamp(img, chips, ("gg.", "gGz", ".z."), 10, 2)
    stamp(img, chips, ("bb", "BB", "zz"), 7, 6)
    stamp(img, chips, ("12", "34", ".z"), 12, 9)
    stamp(img, chips, ("b", "z"), 2, 8)
    stamp(img, chips, ("gz",), 11, 13)
    return img


LEG = art(
    "abbcbabbcdabbcbd",
    "abbcbabbcdabbcbd",
    "abccbabbbdabbcbd",
    "abbcbabbcdacbcbd",
    "abbbbabcccabbbbd",
    "abbcbbbbcdabbcbd",
    "accdcabbcdabbcbd",
    "acddcabbcdabbccd",
    "abccbabbcdaccdcd",
    "abbcbabccdacddcd",
    "abbcbabbcdabccbd",
    "abbbbabbcdabbcbd",
    "abbcbbbbcdabbcbd",
    "abbcbabbbdabbbbd",
    "abccbabbcdabbcbd",
    "abbcbabbcdabccbd",
)


def granite(seed: str) -> Image.Image:
    rng = Random(seed)
    tones = "2333333332334"
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), GRANITE[rng.choice(tones)])
    return img


def paint_mortar_side() -> Image.Image:
    img = granite("mortar")
    # Slanting chisel strokes: a dark groove with a lit lower lip.
    for i, (x, y) in enumerate(((2, 7), (6, 6), (10, 7), (4, 10), (8, 10), (12, 10), (2, 13), (6, 13), (10, 13),
                                (0, 3), (4, 2), (8, 3), (12, 2), (14, 6), (14, 13))):
        for j in range(3):
            dots(img, GRANITE["5"], (x + j, y + 2 - j))
            dots(img, GRANITE["2"], (x + j + 1, y + 2 - j))
    rect(img, 0, 6, 15, 6, GRANITE["1"])  # the block is 10px high: this is its visible top edge
    rect(img, 0, 15, 15, 15, GRANITE["5"])
    return img


def paint_mortar_top() -> Image.Image:
    img = granite("mortar_top")
    rect(img, 2, 2, 13, 2, GRANITE["1"])
    rect(img, 2, 2, 2, 13, GRANITE["1"])
    rect(img, 2, 13, 13, 13, GRANITE["4"])
    rect(img, 13, 3, 13, 13, GRANITE["4"])
    bowl = pal(a=(34, 33, 37), b=(52, 51, 56), c=(74, 73, 79), d=(108, 107, 114))

    def shade(dx: float, dy: float, d: float) -> RGBA:
        s = dx + dy
        if d > 4.0:
            return GRANITE["6" if s < 0 else "1"]
        return bowl["a" if s < -2 else "b" if s < 1 else "c" if s < 3.6 else "d"]

    disc(img, 8, 8, 4.9, shade)
    ore = pal(a=(206, 190, 152), b=(164, 146, 110), g=(76, 196, 124))
    stamp(img, ore, (".ab.", "aabg", "bgbb", ".bb."), 6, 7)
    return img


def paint_sluice() -> Image.Image:
    img = boards(WET_BOARD, "sluice", vertical=True, seams=(3, 7, 11, 15))
    # Silt settled along the seams, in long unbroken streaks.
    for x, y0, y1 in ((3, 1, 7), (7, 6, 13), (11, 0, 4), (11, 10, 15), (15, 3, 9)):
        rect(img, x, y0, x, y1, WET_BOARD["s"])
        dots(img, WET_BOARD["S"], (x, y0), (x, y1), (x, (y0 + y1) // 2), (x + 1, y0 + 2), (x + 1, y0 + 3), (x - 1, y1 - 1))
    return img


def paint_riffle() -> Image.Image:
    # Model faces sample rows 2, 7, 12 (top of each bar) and rows 12-13 (its sides).
    wood = pal(a=(236, 206, 152), b=(212, 177, 120), c=(184, 146, 92), d=(142, 106, 62), s=(46, 40, 40), S=(78, 66, 58))
    rng = Random("riffle")
    lines = []
    for y in range(16):
        kind = (y - 2) % 5 if y < 15 else 2
        lines.append(runs(rng, "a", "b", 0.3, 3) if kind == 0 else runs(rng, "s", "S", 0.4, 2) if kind == 1
                     else runs(rng, "c", "d", 0.4, 3) if kind == 2 else runs(rng, "b", "c", 0.4, 4))
    return paint(wood, tuple(lines))


HEAP_WOOD = {**SPLIT_WOOD, **pal(_0=(30, 20, 13), c=(126, 88, 52), h=(160, 116, 68))}
HEAP_WOOD_LIT = pal(a=(255, 214, 98), p=(248, 142, 40), q=(222, 88, 24), r=(255, 236, 150), b=(120, 40, 22),
                    B=(78, 28, 20), D=(48, 20, 16), _0=(36, 14, 12), c=(150, 48, 22), h=(255, 240, 166))
# c bark, h heart; five visible rows because the heap model is 12px high.
LOG_ENDS = ((".ccc.", "caapc", "cahpc", "cppqB", ".BBB."), (".ccc.", "capac", "cphqc", "caqpB", ".BBB."),
            (".ccc.", "caapc", "cphac", "cpqpB", ".BBB."))


def paint_heap_side(lit: bool) -> Image.Image:
    ore, wood = (RUBBLE_LIT, HEAP_WOOD_LIT) if lit else (RUBBLE, HEAP_WOOD)
    img = rubble(ore, () if lit else (GREY_RUBBLE,))
    px = img.load()
    if lit:
        for y in range(16):
            for x in range(16):
                if px[x, y] == ore["0"]:
                    heat = (x * 7 + y * 3) % 5 + (2 if y > 7 else 0)
                    px[x, y] = FIRE["O"] if heat > 5 else FIRE["o"] if heat > 2 else FIRE["r"]
    else:
        dots(img, (232, 204, 92, 255), (4, 6), (13, 7))
    rect(img, 0, 10, 15, 15, wood["0"])
    if lit:
        rect(img, 0, 10, 15, 10, FIRE["r"])
        dots(img, FIRE["O"], (5, 10), (10, 10), (15, 10), (0, 10))
        dots(img, FIRE["y"], (10, 11), (15, 15), (5, 15))
    for i, end in enumerate(LOG_ENDS):
        stamp(img, wood, end, i * 5 + i // 2, 11)
    return img


def paint_heap_top(lit: bool) -> Image.Image:
    if not lit:
        img = rubble(RUBBLE, (GREY_RUBBLE,))
        dots(img, (250, 228, 120, 255), (3, 1), (13, 2), (8, 6), (2, 10), (13, 10), (8, 14))
        dots(img, (206, 168, 58, 255), (4, 1), (13, 3), (9, 6), (2, 11), (14, 10), (8, 15), (9, 14))
        return img
    img = rubble(RUBBLE_LIT)
    px = img.load()
    # Sulfur bloom: concentric rings that coat the lumps but leave the glowing gaps open.
    bloom = {RUBBLE_LIT[k]: c for k, c in pal(_1=(255, 250, 206), _2=(244, 226, 118), _3=(214, 180, 66),
                                              _4=(150, 104, 40)).items()}
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 7.6, (y + 0.5 - 7.6) * 1.08)
            if px[x, y] == RUBBLE_LIT["0"]:
                if (x * 5 + y * 3) % 3 == 0:
                    px[x, y] = FIRE["o"]
            elif d < 1.8 or 3.4 < d < 5.0 or 6.9 < d < 8.0:
                px[x, y] = bloom[px[x, y]]
    return img


HEAP_BOTTOM = art(
    "0D00DD0000D00D00",
    "bbabbbbabbbbbabb",
    "aapappaaaappaaap",
    "ppqpppppqqppppqp",
    "qBBqqBBqqqBBqqBB",
    "BDBBBDBBBBDBBBDB",
    "00D0000DD000D000",
    "bbbbabbbbbbabbbb",
    "bBbbbbBBbbbbbBbb",
    "BBDBbbbBBbBBDBBb",
    "DBBBDBBBDBBBBDBB",
    "0D000D0000DD0000",
    "abbbbabbbabbbbab",
    "paaappapaaappapa",
    "qppqqpppqqpppqpp",
    "BqBBBqqBBBqqBBBq",
)


# ---------------------------------------------------------------------------
# Dressing: powered machines
# ---------------------------------------------------------------------------

def paint_mill_top() -> Image.Image:
    img = boards(WET_BOARD, "mill_top")

    def pan(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 7.2:
            return GRANITE["1" if s > 2 else "3" if s > -5 else "4"]
        if d > 6.1:
            return GRANITE["2" if s > -3 else "3"]
        if d > 5.4:
            return GRANITE["6" if s > -2 else "5"]
        if d > 3.0:
            return RUBBLE["4"] if (round(dx * 2) + round(dy * 3)) % 4 else RUBBLE["2"]
        if d > 2.3:
            return GRANITE["4" if s > 0 else "1"]
        return GRANITE["2"]

    disc(img, 8, 8, 8.1, pan)
    # Wooden post, axle, and the runner standing on edge in the groove.
    rect(img, 8, 7, 14, 7, WOOD["H"])
    rect(img, 8, 8, 14, 8, WOOD["M"])
    stamp(img, WOOD, ("DHLD", "HHLM", "LLMM", "DMMD"), 6, 6)
    stamp(img, {**GRANITE, "h": WOOD["H"], "m": WOOD["M"]}, (
        ".666.",
        "61126",
        "61236",
        "61236",
        "6hhh6",
        "6mmm6",
        "61236",
        "61236",
        "62336",
        ".666.",
    ), 10, 3)
    return img


def paint_mill_side(front: bool) -> Image.Image:
    img = Image.new("RGBA", (16, 16), (44, 38, 34, 255))
    # Frame posts behind the runner.
    for x in (0, 14):
        rect(img, x, 0, x, 9, BOARD["b"])
        rect(img, x + 1, 0, x + 1, 9, BOARD["d"])

    def runner(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 5.4:
            return GRANITE["1" if s > 3 else "4" if s > -3 else "5"]
        if d > 4.6:
            return GRANITE["4"]
        return GRANITE["2" if s > 1.5 else "3" if s > -3 else "4"]

    disc(img, 8, 7, 6.4, runner)
    dots(img, GRANITE["4"], (5, 4), (10, 5), (6, 9), (11, 8), (8, 3))
    dots(img, GRANITE["1"], (6, 4), (4, 6), (9, 4))
    stamp(img, WOOD, ("HLLD", "LLMD", "LMMD", "DDDD"), 6, 5)
    # Pan wall.
    rng = Random("pan")
    for y, tone in zip(range(10, 16), "123335"):
        for x, c in enumerate(runs(rng, tone, {"1": "2", "2": "13", "3": "24", "5": "4"}[tone], 0.5, 3)):
            img.putpixel((x, y), GRANITE[c])
    rect(img, 0, 9, 15, 9, GRANITE["6"])
    dots(img, GRANITE["5"], (4, 12), (5, 11), (10, 13), (11, 12), (14, 11), (1, 14), (2, 13))
    if front:
        rect(img, 0, 5, 15, 5, WOOD["H"])
        rect(img, 0, 6, 15, 6, WOOD["L"])
        rect(img, 0, 7, 15, 7, WOOD["M"])
        rect(img, 0, 8, 15, 8, (30, 24, 20, 255))
        dots(img, WOOD["M"], (2, 6), (3, 6), (11, 5), (12, 6), (13, 6))
        # Squared end of the draw bar, pointing at the viewer, with an iron ring.
        stamp(img, {**SPLIT_WOOD, "k": (52, 34, 22, 255), "i": IRON["1"], "I": IRON["4"]}, (
            "kkkkkk", "kaappk", "kpqqpk", "kpqrqk", "kBqqBk", "kkkkkk"), 5, 3)
        stamp(img, IRON, ("1..4", "2444"), 6, 9)
    return img


def paint_jaw_top() -> Image.Image:
    img = iron_plate("jaw_top", corners=False)
    rivet(img, (1, 1), (7, 1), (13, 1), (1, 13), (7, 13), (13, 13))
    rect(img, 2, 3, 13, 12, IRON["6"])
    for y in range(4, 12):
        # Teeth: ridges run down the jaws towards the slot, so they show as stripes.
        ridge = y % 2 == 0
        for i, (hi, lo) in enumerate((("0", "3"), ("1", "4"), ("2", "5"), ("4", "6"))):
            tone = IRON[hi if ridge else lo]
            dots(img, tone, (3 + i, y))
            dots(img, IRON[str(min(6, int(hi if ridge else lo) + 1))], (12 - i, y))
        dots(img, IRON["4"] if ridge else IRON["7"], (7, y))
        dots(img, IRON["7"] if ridge else IRON["5"], (8, y))
    return img


def paint_jaw_side() -> Image.Image:
    img = iron_plate("jaw_side", corners=False)
    rivet(img, (1, 1), (13, 1), (1, 13), (13, 13))
    disc(img, 8.8, 8.8, 6.2, lambda dx, dy, d: IRON["5"])

    def wheel(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 5.2:
            return IRON["6"]
        if d > 3.7:
            return IRON["1" if s > 2 else "2" if s > -3 else "3"]
        if abs(dx) < 1 or abs(dy) < 1:
            return IRON["2"]
        return IRON["6"]

    disc(img, 8, 8, 6.3, wheel)
    # Off-centre hub: the eccentric.
    stamp(img, IRON, (".55.", "5015", "5135", ".55."), 7, 5)
    return img


def paint_jaw_front() -> Image.Image:
    img = iron_plate("jaw_front", corners=False)
    rect(img, 1, 6, 14, 6, IRON["5"])
    rect(img, 1, 7, 14, 7, IRON["2"])
    rivet(img, (2, 2), (7, 2), (12, 2), (1, 9), (13, 9), (1, 13), (13, 13))
    rect(img, 3, 9, 12, 15, IRON["6"])
    rect(img, 4, 10, 11, 15, IRON["7"])
    look = {**GREY_RUBBLE, "0": IRON["7"]}
    for lump, x, y in (("D", 7, 11), ("D", 4, 12), ("D", 10, 12)):
        stamp(img, look, LUMPS[lump], x, y)
    stamp(img, look, ("12.12.12", "23423423"), 4, 14)
    rect(img, 3, 9, 3, 15, IRON["5"])
    rect(img, 12, 10, 12, 15, IRON["2"])
    return img


DRUM = "5433221122334456"


def paint_drum(top: bool) -> Image.Image:
    """Lying cylinder, lit from above; drawn as the side view (axis horizontal) and transposed for the top."""
    rng = Random("drum")
    profile = DRUM if top else "3211222333444556"
    img = paint(IRON, tuple(runs(rng, t, t, 0, 3) for t in profile))
    for x in (2, 12):
        for y, tone in enumerate(profile):
            t = int(tone)
            dots(img, IRON[str(max(0, t - 1))], (x, y), (x + 1, y))
            dots(img, IRON[str(min(6, t + 2))], (x + 2, y), (x - 1, y))
        for y in range(1, 16, 3):
            dots(img, IRON["0"], (x, y))
            dots(img, IRON["5"], (x + 1, y))
    seam = 9
    rect(img, 5, seam, 10, seam, IRON["4"])
    if top:
        for x in (5, 7, 9):
            rivet(img, (x, seam - 2))
    else:
        rect(img, 0, 15, 15, 15, IRON["6"])
    return transpose(img) if top else img


def paint_drum_front() -> Image.Image:
    img = Image.new("RGBA", (16, 16), IRON["6"])
    rect(img, 0, 12, 15, 12, BOARD["a"])
    rect(img, 0, 13, 15, 14, BOARD["b"])
    rect(img, 0, 15, 15, 15, BOARD["d"])

    def cap(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 7.0:
            return IRON["1" if s > 3 else "3" if s > -4 else "5"]
        if d > 6.3:
            return IRON["5"]
        if d > 3.6:
            return IRON["2" if s > 2 else "3" if s > -5 else "4"]
        if d > 2.9:
            return IRON["5"]
        if d > 1.9:
            return IRON["0" if s > 0 else "2"]
        return IRON["7"]

    disc(img, 8, 8, 7.9, cap)
    for i in range(8):
        a = math.pi / 8 + i * math.pi / 4
        rivet(img, (math.floor(8 + 5.0 * math.cos(a)), math.floor(8 + 5.0 * math.sin(a))))
    return img


def paint_buddle_top() -> Image.Image:
    img = boards(WET_BOARD, "buddle_top")
    sand = pal(_0=(44, 39, 40), _1=(70, 60, 56), _2=(108, 93, 78), _3=(150, 132, 105), _4=(190, 174, 142),
               _5=(214, 202, 174))

    def pool(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 7.0:
            return BOARD["a" if s > 1 else "b" if s > -5 else "c"]
        if d > 6.3:
            return BOARD["e" if s > -2 else "d"]
        jitter = 0.28 * (((round(dx * 2) * 3 + round(dy * 2) * 5) % 3) - 1)
        for limit, tone in ((2.4, "0"), (3.3, "1"), (4.3, "2"), (5.3, "3")):
            if d + jitter < limit:
                return sand[tone]
        return sand["4"]

    disc(img, 8, 8, 8.0, pool)
    dots(img, sand["5"], (4, 4), (11, 12), (3, 9))
    # Rake arm from the centre post, tines trailing.
    rect(img, 8, 7, 14, 7, WOOD["H"])
    rect(img, 8, 8, 14, 8, WOOD["M"])
    dots(img, WOOD["D"], (10, 9), (12, 9), (14, 9), (10, 10), (12, 10))
    stamp(img, WOOD, ("DHLD", "HHLM", "LLMM", "DMMD"), 6, 6)
    return img


def paint_buddle_side(front: bool) -> Image.Image:
    img = boards(BOARD, "buddle", vertical=True)
    rect(img, 0, 0, 15, 0, BOARD["a"])
    rect(img, 0, 15, 15, 15, BOARD["e"])
    rect(img, 0, 9, 15, 9, IRON["2"])
    rect(img, 0, 10, 15, 10, IRON["4"])
    rect(img, 0, 11, 15, 11, BOARD["e"])
    dots(img, IRON["0"], (2, 9), (10, 9))
    dots(img, IRON["6"], (3, 10), (11, 10))
    if front:
        slurry = pal(_0=(38, 30, 26), a=(206, 194, 164), b=(176, 162, 130), c=(140, 126, 98), e=BOARD["e"][:3],
                     l=BOARD["a"][:3], m=BOARD["c"][:3])
        stamp(img, slurry, (
            "e000000e",
            "e000000e",
            "e000000e",
            "e0abab0e",
            "eabaabbe",
            "llaabbll",
            "mmabbbmm",
            "eeabbcee",
            "..abbc..",
            "..abbc..",
            "..abbc..",
            "..aabc..",
            "..abbc..",
            "..abbc..",
            ".aabbcc.",
            "aabbbbcc",
        ), 4, 0)
    return img


def paint_jig_top() -> Image.Image:
    img = Image.new("RGBA", (16, 16), WATER["4"])
    for y in range(2, 14):
        for x in range(2, 14):
            if x % 2 == 0 and y % 2 == 0:
                dots(img, COPPER["h"], (x, y))
            elif x % 2 == 0 or y % 2 == 0:
                dots(img, COPPER["l"] if x + y < 15 else COPPER["m"], (x, y))
    # Bed of ore grains banked against the lower left half, thinning to bare screen.
    grains = pal(a=(196, 184, 160), b=(150, 138, 118), c=(100, 90, 80), d=(58, 52, 52), g=(76, 196, 124), G=(32, 146, 88))
    stamp(img, grains, (
        "abd.........",
        "bcdab.......",
        "dabbcd......",
        "abcdabd.....",
        "bcdggcdab...",
        "dabgGdabcd..",
        "abcdabdbcdab",
        "bcdabcdabdbc",
        "dabdcdabcdda",
        "abcdabdcdabb",
        "bcdabcdabbcd",
        "dabdcdabcdgG",
    ), 2, 2)
    dots(img, WATER["1"], (9, 3), (10, 3), (13, 7), (6, 3))
    dots(img, WATER["2"], (11, 3), (13, 9), (13, 5), (7, 5))
    wood_rim(img)
    rect(img, 2, 2, 13, 2, WATER["3"])
    rect(img, 2, 2, 2, 13, WATER["3"])
    return img


def paint_jig_side(front: bool) -> Image.Image:
    img = wood_box("jig")
    px = img.load()
    # Water stain creeping up from the bottom and dripping from the rim.
    height = (7, 6, 6, 5, 7, 8, 7, 5, 4, 5, 6, 8, 7, 6, 6, 7)
    for x in range(16):
        for y in range(16 - height[x], 16):
            px[x, y] = mix(px[x, y], (44, 44, 44, 255), 0.36)
    for x, n in ((4, 4), (9, 2), (11, 5)):
        for y in range(n):
            px[x, y] = mix(px[x, y], (44, 44, 44, 255), 0.36)
    if front:
        rect(img, 5, 0, 10, 9, BOARD["e"])
        rect(img, 6, 0, 9, 8, (34, 26, 20, 255))
        rect(img, 7, 0, 7, 9, IRON["0"])
        rect(img, 8, 0, 8, 9, IRON["3"])
        stamp(img, {**IRON, "a": BOARD["a"], "b": BOARD["b"], "d": BOARD["d"]},
              ("aaaaaaaa", "bbb13bbb", "dddddddd"), 4, 2)
        stamp(img, IRON, ("111122", "344445"), 5, 8)
        rect(img, 5, 10, 10, 10, BOARD["e"])
    return img


def paint_table_top() -> Image.Image:
    deck = pal(a=(228, 200, 152), b=(212, 181, 131), c=(176, 142, 95))
    img = Image.new("RGBA", (16, 16), deck["a"])
    px = img.load()
    # Ore bands fan out from the feed box: heavy and dark at the top, pale tailings at the bottom.
    bands = ((13, None), (27, (50, 45, 48, 255)), (32, None), (45, (112, 88, 72, 255)), (50, None),
             (64, (168, 142, 104, 255)), (91, None))
    for y in range(16):
        for x in range(16):
            angle = math.degrees(math.atan2(y - 0.5, x + 0.5))
            ore = next(tone for limit, tone in bands if angle < limit)
            riffle = (y * 4 + x) % 16 < 4
            px[x, y] = mix(ore, deck["c"], 0.45 if riffle else 0) if ore else deck["c" if riffle else "a"]
    rect(img, 0, 0, 15, 0, BOARD["b"])
    rect(img, 0, 0, 0, 15, BOARD["b"])
    rect(img, 0, 15, 15, 15, BOARD["d"])
    rect(img, 15, 1, 15, 15, BOARD["d"])
    stamp(img, WOOD, ("DDDD", "DLMD", "DMMD", "DDDD"), 0, 0)  # feed box
    return img


def paint_table_side(front: bool) -> Image.Image:
    dark = (46, 36, 29, 255)
    img = Image.new("RGBA", (16, 16), dark)
    b = BOARD
    # Deck edge.
    rect(img, 0, 0, 15, 0, (222, 192, 142, 255))
    rect(img, 0, 1, 15, 1, (184, 150, 102, 255))
    rect(img, 0, 2, 15, 2, b["e"])
    # Rails.
    for y in (4, 13):
        rect(img, 0, y, 15, y, b["a"])
        rect(img, 0, y + 1, 15, y + 1, b["c"])
        rect(img, 0, y + 2, 15, y + 2, (30, 23, 19, 255))
    if not front:
        for i in range(8):  # brace
            dots(img, b["b"], (4 + i, 12 - i))
            dots(img, b["d"], (4 + i, 13 - i) if i else (3, 12))
    for x in (0, 13):
        rect(img, x, 3, x, 15, b["a"])
        rect(img, x + 1, 3, x + 1, 15, b["b"])
        rect(img, x + 2, 3, x + 2, 15, b["d"])
    dots(img, b["n"], (1, 4), (1, 13), (14, 4), (14, 13))
    if front:
        disc(img, 6.5, 9.5, 4.1, lambda dx, dy, d: IRON["6"] if d > 3.4 else
             IRON["1" if -dx - dy > 1.5 else "2" if -dx - dy > -2 else "3"])
        # Rod from the off-centre pin up to the deck.
        for x, y in ((7, 8), (8, 7), (9, 6), (10, 5), (11, 4), (11, 3)):
            dots(img, IRON["5"], (x + 1, y + 1))
            dots(img, IRON["0"], (x, y), )
            dots(img, IRON["3"], (x + 1, y))
        stamp(img, IRON, ("66", "06"), 7, 8)
        dots(img, IRON["5"], (6, 9), (5, 10))
    return img


BUBBLES = {"X": (".223.", "21133", "21334", "33344", ".344."), "L": (".23.", "2133", "2334", ".34."), "S": ("13", "34")}


def paint_froth() -> Image.Image:
    img = Image.new("RGBA", (16, 16), FROTH["5"])
    for name, x, y in (("X", 2, 2), ("L", 7, 2), ("S", 11, 3), ("S", 13, 2), ("L", 2, 7), ("X", 10, 5), ("S", 6, 5),
                       ("X", 3, 10), ("L", 10, 10), ("S", 8, 10), ("S", 8, 12), ("S", 13, 12), ("S", 2, 13), ("S", 12, 13),
                       ("S", 14, 9), ("S", 5, 8)):
        stamp(img, FROTH, BUBBLES[name], x, y)
    return img


def paint_flotation_top() -> Image.Image:
    img = paint_froth()
    dots(img, (168, 152, 96, 255), (6, 3), (11, 11), (4, 11))
    wood_rim(img)
    rect(img, 2, 2, 13, 2, BOARD["e"])
    rect(img, 2, 2, 2, 13, BOARD["e"])
    stamp(img, IRON, (".66.", "6016", "6136", ".66."), 6, 6)
    return img


def paint_flotation_side(front: bool) -> Image.Image:
    img = wood_box("flotation")
    if not front:
        rect(img, 0, 0, 15, 1, FROTH["5"])
        for name, x, y in (("S", 4, 3), ("L", 0, 0), ("X", 3, 0), ("L", 8, 0), ("S", 9, 4), ("X", 11, 0), ("S", 12, 5),
                           ("S", 1, 4)):
            stamp(img, FROTH, BUBBLES[name], x, y)
        return img
    # Skimming lip: a slot under the rim, froth rolling over a sloping sill.
    rect(img, 2, 1, 13, 1, BOARD["e"])
    rect(img, 2, 2, 13, 4, FROTH["5"])
    for name, x, y in (("L", 2, 1), ("X", 5, 1), ("L", 10, 1), ("S", 12, 3)):
        stamp(img, FROTH, BUBBLES[name], x, y)
    rect(img, 1, 5, 14, 5, (214, 182, 136, 255))
    rect(img, 1, 6, 14, 6, BOARD["b"])
    rect(img, 1, 7, 14, 7, (44, 32, 23, 255))
    stamp(img, FROTH, BUBBLES["L"], 3, 4)
    stamp(img, FROTH, BUBBLES["S"], 4, 8)
    stamp(img, FROTH, BUBBLES["L"], 9, 5)
    return img


def paint_separator_top() -> Image.Image:
    img = iron_plate("sep_top", corners=False)
    rivet(img, (1, 1), (13, 1), (1, 13), (13, 13))
    # Funnel: four sloping faces around the throat.
    px = img.load()
    for y in range(3, 13):
        for x in range(3, 13):
            ring = min(x - 3, y - 3, 12 - x, 12 - y)
            if ring == 0:
                px[x, y] = IRON["0"] if y == 3 or x == 3 else IRON["2"]
            elif ring >= 3:
                px[x, y] = IRON["7"]
            else:
                side = min((y - 3, "6"), (x - 3, "5"), (12 - x, "3"), (12 - y, "2"))
                px[x, y] = IRON[side[1]]
    return img


def paint_separator_side() -> Image.Image:
    img = iron_plate("sep_side", corners=False)
    rect(img, 1, 1, 14, 10, IRON["6"])
    rect(img, 2, 2, 13, 9, (28, 26, 31, 255))
    # Drum seen from the side: copper winding between iron cheeks, on a shaft.
    rect(img, 1, 5, 14, 5, IRON["1"])
    rect(img, 1, 6, 14, 6, IRON["4"])
    for y, tones in zip(range(2, 10), ("hl", "hl", "lm", "lm", "lm", "md", "md", "dd")):
        for x in range(4, 12):
            dots(img, COPPER[tones[x % 2]], (x, y))
    for x in (3, 12):
        rect(img, x, 2, x, 9, IRON["2"])
        dots(img, IRON["0"], (x, 2), (x, 3))
        dots(img, IRON["4"], (x, 8), (x, 9))
    # Two chutes: magnetics left, tailings right.
    for x, grains in ((2, ("4554", "5445")), (10, ("abab", "babb"))):
        rect(img, x - 1, 11, x + 4, 11, IRON["1"])
        rect(img, x, 12, x + 3, 13, IRON["7"])
        rect(img, x - 1, 12, x - 1, 14, IRON["5"])
        rect(img, x + 4, 12, x + 4, 14, IRON["5"])
        stamp(img, {**IRON, **pal(a=(206, 194, 164), b=(166, 152, 122))}, grains, x, 13)
    return img


def paint_separator_bottom() -> Image.Image:
    img = iron_plate("sep_bottom")
    rect(img, 1, 7, 14, 7, IRON["5"])
    rect(img, 1, 8, 14, 8, IRON["2"])
    rivet(img, (7, 2), (7, 12), (2, 9), (7, 9), (12, 9), (2, 5), (7, 5), (12, 5))
    return img


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def lime_items() -> dict[str, Image.Image]:
    return {
        "quicklime": paint(LIME, QUICKLIME),
        "hydraulic_lime": paint(HYDRAULIC, QUICKLIME),
        "slaked_lime": paint(LIME, SLAKED_LIME),
        "fresh_lime_putty": paint(PUTTY, FRESH_LIME_PUTTY),
        "lime_putty": paint(PUTTY, LIME_PUTTY),
        "lime_mortar": paint(MORTAR_LIME, MORTAR_BOARD),
        "hydraulic_mortar": paint(MORTAR_HYDRAULIC, MORTAR_BOARD),
        "limewash": paint(LIMEWASH, LIMEWASH_MAP),
        "fireclay_ball": paint(FIRECLAY, FIRECLAY_BALL),
        "chamotte": paint(FIREBRICK, CHAMOTTE),
        "grog": paint(FIREBRICK, GROG),
        "raw_refractory_brick": paint(RAW_BRICK, BRICK_ITEM),
        "refractory_brick": paint(FIRED_BRICK, BRICK_ITEM),
        "wood_ash": paint(ASH, WOOD_ASH),
        "potash": paint(POTASH, POTASH_MAP),
        "glass_batch": paint(BATCH, GLASS_BATCH),
        "blowpipe": paint({**COPPER, **WOOD, **FIBER, "x": (30, 16, 12, 255)}, BLOWPIPE_MAP),
        "glass_flask": paint(GLASS, GLASS_FLASK),
        "glass_retort": paint(GLASS, GLASS_RETORT),
        "glass_tube": paint(GLASS, GLASS_TUBE),
        "glass_lens": paint(GLASS, GLASS_LENS),
        "lamp_chimney": paint(GLASS, LAMP_CHIMNEY),
        "glass_cylinder": paint(GLASS, GLASS_CYLINDER),
        "ash_glaze": paint(GLAZE_ASH, GLAZE_BOWL),
        "lead_glaze": paint(GLAZE_LEAD, GLAZE_BOWL),
        "raw_crock": paint(CROCK_RAW, CROCK),
        "crock": paint(CROCK_FIRED, CROCK),
    }


def lime_blocks() -> dict[str, Image.Image]:
    buff = with_specks(brickwork(BUFF_TONES, BUFF_JOINT, BUFF_JOINT_LO))
    red = paint_bricks()
    hearth = sooty(red)
    hearth_front = over(hearth, HEARTH, DRAW_HOLE)
    glory = over(buff, GLORY_FRAME, GLORY_HOLE)
    oven = brickwork(BRICK_TONES, MORTAR, MORTAR_DARK, LONG_BOND)
    oven_front = over(oven, {**FURNACE, "z": ROOF["z"]}, OVEN_DOOR)
    return {
        "limestone": paint_limestone(),
        "marly_limestone": paint_marly_limestone(),
        "fireclay": paint_fireclay(),
        "tabby": paint_tabby(),
        "refractory_bricks": buff,
        "mortared_bricks": brickwork(BRICK_TONES, WHITE_JOINT, WHITE_JOINT_LO),
        "mortared_bricks_wet": wet(brickwork(BRICK_TONES, WET_JOINT, WET_JOINT_LO)),
        "mortared_refractory_bricks": with_specks(brickwork(BUFF_TONES, WHITE_JOINT, WHITE_JOINT_LO)),
        "mortared_refractory_bricks_wet": wet(with_specks(brickwork(BUFF_TONES, WET_JOINT, WET_JOINT_LO))),
        "kiln_hearth_top": over(red, HEARTH, FLUE_TOP),
        "kiln_hearth_side": hearth,
        "kiln_hearth_front": hearth_front,
        "kiln_hearth_front_lit": over(hearth_front, FIRE, DRAW_FIRE),
        "glass_furnace_top": over(buff, {**GLORY_FRAME, "a": (244, 222, 170, 255)}, LID),
        "glass_furnace_side": buff,
        "glass_furnace_front": glory,
        "glass_furnace_front_lit": over(glory, GLORY_LIGHT, GLORY_FIRE),
        "annealing_oven_top": over(oven, ROOF, OVEN_ROOF),
        "annealing_oven_side": oven,
        "annealing_oven_front": oven_front,
        "annealing_oven_front_lit": over(oven_front, DULL_RED, OVEN_GLOW),
        "slaking_pit_top": paint_pit_top(),
        "slaking_pit_side": paint_pit_side(),
        "slaking_pit_bottom": paint(ROUGH, PIT_BOTTOM),
    }


def dressing_items() -> dict[str, Image.Image]:
    return {
        "tailings": paint(TAILINGS, TAILINGS_MAP),
        "flotation_reagent": paint(REAGENT, FLOTATION_REAGENT),
        "gold_pan": paint(GOLD_PAN, GOLD_PAN_MAP),
        "hand_lodestone": paint(LODESTONE, HAND_LODESTONE),
    }


def dressing_blocks() -> dict[str, Image.Image]:
    return {
        "ore_sorting_table_top": paint_sorting_top(),
        "ore_sorting_table_leg": paint(BOARD, LEG),
        "ore_mortar_side": paint_mortar_side(),
        "ore_mortar_top": paint_mortar_top(),
        "ore_sluice": paint_sluice(),
        "ore_sluice_riffle": paint_riffle(),
        "roast_heap_side": paint_heap_side(False),
        "roast_heap_top": paint_heap_top(False),
        "roast_heap_bottom": paint(HEAP_WOOD, HEAP_BOTTOM),
        "roast_heap_side_lit": paint_heap_side(True),
        "roast_heap_top_lit": paint_heap_top(True),
        "edge_runner_mill_top": paint_mill_top(),
        "edge_runner_mill_side": paint_mill_side(False),
        "edge_runner_mill_front": paint_mill_side(True),
        "jaw_crusher_top": paint_jaw_top(),
        "jaw_crusher_side": paint_jaw_side(),
        "jaw_crusher_front": paint_jaw_front(),
        "ball_mill_top": paint_drum(True),
        "ball_mill_side": paint_drum(False),
        "ball_mill_front": paint_drum_front(),
        "buddle_top": paint_buddle_top(),
        "buddle_side": paint_buddle_side(False),
        "buddle_front": paint_buddle_side(True),
        "ore_jig_top": paint_jig_top(),
        "ore_jig_side": paint_jig_side(False),
        "ore_jig_front": paint_jig_side(True),
        "shaking_table_top": paint_table_top(),
        "shaking_table_side": paint_table_side(False),
        "shaking_table_front": paint_table_side(True),
        "flotation_cell_top": paint_flotation_top(),
        "flotation_cell_side": paint_flotation_side(False),
        "flotation_cell_front": paint_flotation_side(True),
        "magnetic_separator_top": paint_separator_top(),
        "magnetic_separator_side": paint_separator_side(),
        "magnetic_separator_bottom": paint_separator_bottom(),
    }


# Also requested by another module (geology, life): never replace a file that is already there.
SHARED = {"fireclay", "wood_ash"}


def main() -> None:
    sheets = (
        ("atlas_lime_group", lime_items(), lime_blocks()),
        ("atlas_lime_group_2", dressing_items(), dressing_blocks()),
    )
    count = 0
    for sheet, items, blocks in sheets:
        for name, img in blocks.items():
            if img.getextrema()[3] != (255, 255):
                raise ValueError(f"block texture {name} is not fully opaque")
        for folder, group in ((ITEM, items), (BLOCK, blocks)):
            for name, img in group.items():
                if img.size != (16, 16) or img.mode != "RGBA":
                    raise ValueError(f"{name}: {img.size} {img.mode}")
                path = folder / f"{name}.png"
                if name in SHARED and path.exists():
                    group[name] = Image.open(path).convert("RGBA")  # preview what the game will show
                    print(f"kept existing {path.relative_to(ROOT).as_posix()}")
                    continue
                save(img, path)
                count += 1
        path = PREVIEW / f"{sheet}.png"
        save(atlas([*items.items(), *blocks.items()]), path)
        print(f"{len(items)} items, {len(blocks)} blocks; atlas {path.relative_to(ROOT).as_posix()}")
    print(f"wrote {count} textures")


if __name__ == "__main__":
    main()

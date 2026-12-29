#!/usr/bin/env python3
"""Paint the 16x16 textures of the bloomery, leadsilver and chemworks modules.

Run:  python scripts/paint_metals_group_textures.py
Writes every texture listed in scripts/texture_requests/{bloomery,leadsilver,chemworks}.md
as RGBA PNGs under src/main/resources/assets/trtr/textures/, plus labelled previews
scripts/_texture_inspect/atlas_metals_group.png (items) and atlas_metals_group_blocks.png.

Same conventions as the other paint scripts, whose palettes, brick bonds and iron
plates are reused. Item maps hold only the fill: `item` adds the 1px outline.
"""

from __future__ import annotations

import math

from PIL import Image

from paint_forge_group_textures import GLASS, HEARTH_RIM, INGOT, IRON, RIM, diagonal, item, pieces
from paint_geology_textures import blend, noise, ranked
from paint_lime_group_textures import (
    FIREBRICK, FIRECLAY, IRON as PLATE, LIME, LONG_BOND, WHITE_JOINT, WHITE_JOINT_LO,
    boards, brickwork, disc, dots, iron_plate, mix, rect, rivet, rubble, sooty,
)
from paint_m2_textures import (
    BRICK_TONES, FIRE, FIRED_CLAY, FURNACE, MORTAR, MORTAR_DARK, RAW_CLAY, STONEWARE,
    art, atlas, over, paint_bricks, pal, stamp,
)
from paint_power_group_textures import PALE_OAK
from paint_textures import BLOCK, ITEM, K, PREVIEW, ROOT, paint, save

RGBA = tuple[int, int, int, int]

SOOT: RGBA = (28, 22, 21, 255)
RUST = pal(r=(178, 98, 48), R=(116, 58, 30))

# ---------------------------------------------------------------------------
# Metal palettes: h/l/m/d light to dark, as in the forge group
# ---------------------------------------------------------------------------

LEAD = {"k": K, **pal(h=(172, 184, 204), l=(126, 138, 160), m=(90, 101, 123), d=(58, 66, 86), t=(98, 104, 116))}
CRUDE_LEAD = {"k": K, **pal(h=(158, 164, 174), l=(120, 126, 138), m=(88, 94, 106), d=(58, 63, 74), x=(52, 56, 66),
                            w=(236, 244, 255))}
SOLDER = {"k": K, **pal(w=(255, 255, 255), h=(236, 240, 244), l=(204, 211, 219), m=(158, 166, 178), d=(108, 116, 130))}
SILVER = {"k": K, **pal(w=(255, 255, 255), h=(238, 243, 252), l=(210, 218, 236), m=(158, 167, 196), d=(98, 105, 140))}
ZINC = {"k": K, **pal(h=(230, 244, 252), s=(208, 228, 240), l=(180, 204, 222), t=(156, 182, 204), n=(136, 162, 186),
                      m=(116, 142, 168), d=(76, 98, 124))}
BRASS = {"k": K, **pal(h=(255, 248, 164), l=(236, 212, 86), m=(178, 148, 44), d=(112, 88, 24))}

# ---------------------------------------------------------------------------
# Bloomery items
# ---------------------------------------------------------------------------

ROASTED = {"k": K, **pal(_1=(188, 122, 120), _2=(146, 80, 84), _3=(110, 54, 64), _4=(76, 36, 48), x=(42, 18, 28),
                         r=(208, 112, 60), R=(168, 78, 46))}
ROASTED_BACK = ("..1122..", ".1rR233.", "112x2334", "12x22x34", "22233344", ".33344..")
ROASTED_LEFT = ("..112...", ".1Rr22..", "112R23x.", "1x222334", "22x23x34", "2332334.", ".34444..")
ROASTED_RIGHT = ("..122..", ".1rR23.", "112x334", "12x2R34", "2233x44", ".3444..")

PIG_IRON = {"k": K, **pal(h=(232, 235, 236), l=(192, 196, 200), m=(146, 150, 158), d=(96, 100, 110),
                          w=(255, 255, 255), x=(104, 112, 130), y=(176, 186, 202))}
PIG_IRON_MAP = art(
    "................",
    "................",
    ".....hhh........",
    "...hhlllh..hh...",
    "..hllmlllhhllh..",
    ".hlllllllllmlm..",
    ".hlmllhllllllm..",
    "..hllllllmlmwyx.",
    "..mlllhlllwxywx.",
    ".hllmllllmywxyd.",
    ".hlllllhmwxywxd.",
    ".mlmllllmyxwxyd.",
    "..mmllmmdxywxd..",
    "...dmmddddxyd...",
    "....ddd..ddd....",
    "................",
)

LIME_FLUX = art(
    "................",
    "................",
    "................",
    "................",
    "......112.......",
    ".....11223......",
    ".....1223.12....",
    "....x334x1123...",
    "...112x3x2234...",
    "..11223x12x3xx..",
    "..12233x1223x2..",
    ".1x33xx1x23x123.",
    ".112x122x3x1223.",
    ".2233x233x22334.",
    ".33344x3344x344.",
    "................",
)

# ---------------------------------------------------------------------------
# Lead, silver, zinc and mercury items
# ---------------------------------------------------------------------------

LEAD_INGOT = art(
    "................",
    "................",
    "................",
    ".........tttt...",
    "......ttthllmt..",
    "...ttthlllllllm.",
    ".hhhllllllllllm.",
    ".hlhhllllllmmmd.",
    ".llmhhllmmmmmdd.",
    ".lmmmhhmmmdddd..",
    ".mmmmmdmddddd...",
    "..mmmmdddd......",
    "....mmdd........",
    "................",
    "................",
    "................",
)
CRUDE_LEAD_INGOT = art(
    "................",
    "................",
    "................",
    ".........hhlh...",
    "......hhlwlxmh..",
    "...hhllllxmllll.",
    ".hhlxlmwllllwlm.",
    ".hlhllllmllxmmd.",
    ".xmhhxllwmmmmdd.",
    ".lmmwhhmmmdxdd..",
    ".mwmxmdmwdddd...",
    "..mmmmdxdd......",
    "....mmdd........",
    "................",
    "................",
    "................",
)
# Mirror bands across the top face.
SILVER_INGOT = art(
    "................",
    "................",
    "................",
    ".........wwww...",
    "......wwwhhwwl..",
    "...wwwhhhwwlllm.",
    ".wwhhhhhwwlllmm.",
    ".hwwhhhwwlllmmd.",
    ".lmwwwwwlllmmdd.",
    ".lhmmwwmmmdddd..",
    ".lhmmmdmmdddd...",
    "..lmmmdddd......",
    "....mmdd........",
    "................",
    "................",
    "................",
)
# Angular spangles instead of a plain face.
ZINC_INGOT = art(
    "................",
    "................",
    "................",
    ".........hhhh...",
    "......hhhssllh..",
    "...hhhttlssttlh.",
    ".hhsstttlllsttm.",
    ".hhhslltssllnmd.",
    ".nmhhhltsslnmdd.",
    ".nnmmhhnnmdmdd..",
    ".mnnmmdnmddmd...",
    "..mmnmdddd......",
    "....mmdd........",
    "................",
    "................",
    "................",
)

# Rolled sheet; the near right corner curls back and shows its lit underside.
LEAD_SHEET = art(
    "................",
    "................",
    ".....hhhhhhhhhh.",
    ".....hlllllllll.",
    "....hlllllllllm.",
    "....hllllhllllm.",
    "...hlllllllllm..",
    "...hllmlllllll..",
    "..hllllllllddhh.",
    "..hllllllldhhlm.",
    ".hllllllldhhlmd.",
    ".hllhllldhhlmd..",
    ".mlllllldhlmd...",
    ".dmmmmmmdlmd....",
    "................",
    "................",
)


def solder_stick(u: int, v: int) -> str | None:
    """Thin cast stick with a slightly swollen pour end."""
    if not -12 <= u <= 12 or not 13 <= v <= 17 or (abs(u) == 12 and v != 15 and v != 14 and v != 16):
        return None
    if v == 13 and u > -6 and u % 10 < 4:
        return "w"
    return "hwlmd"[v - 13]


CAKE = {"k": K, **pal(a=(222, 152, 106), b=(180, 110, 70), c=(140, 82, 52), d=(102, 57, 38), e=(68, 40, 31),
                      g=(166, 176, 194), G=(114, 124, 144))}
LIQUATION_CAKE = art(
    "................",
    "................",
    "................",
    "................",
    ".....aaaaaa.....",
    "...aabbgggbaa...",
    "..abgGbbgGbbba..",
    ".aabggbbbbbgGba.",
    ".abbbbbggGbbbba.",
    ".aabgGbbgbbggaa.",
    ".caaabbbbbbaaad.",
    ".dccaaaaaaaaccd.",
    ".dcccGcccccGcde.",
    "..ddccccccccde..",
    "....ddddddee....",
    "................",
)

SILVER_BUTTON = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "......hhll......",
    ".....hwwhll.....",
    "....hwwhhlml....",
    "....hwhhllml....",
    "....hhhllmmm....",
    "....llllmmmm....",
    ".....mmmmdl.....",
    "......dddd......",
    "................",
    "................",
    "................",
)

BONE_ASH_PALETTE = {"k": K, **pal(_1=(248, 246, 240), _2=(224, 221, 214), _3=(192, 189, 183), _4=(154, 151, 147),
                                  f=(238, 222, 180), F=(180, 150, 100), x=(96, 88, 84))}
BONE_ASH = art(
    "................",
    "................",
    "................",
    "................",
    ".........fF.....",
    ".........ffF....",
    "......1112fF....",
    "....11122ff2....",
    "...1112223F23...",
    "..1f112x222233..",
    "..1ff11222x233..",
    ".112fF22222fF33.",
    ".122x223222ffF3.",
    ".2222233x233334.",
    ".33334333344444.",
    "................",
)

# Dish of pressed bone ash; bowl keys _1.._3 let the spent one keep its shape.
CUPEL_PALETTE = {"k": K, **pal(a=(250, 246, 232), b=(228, 221, 202), c=(196, 187, 166), d=(158, 148, 128),
                               _1=(170, 160, 140), _2=(192, 183, 162), _3=(212, 204, 185), s=(228, 221, 202), S=(196, 187, 166))}
SPENT_CUPEL_PALETTE = {"k": K, **pal(a=(244, 226, 178), b=(226, 190, 122), c=(192, 150, 90), d=(142, 104, 64),
                                     _1=(92, 48, 24), _2=(138, 74, 28), _3=(196, 112, 32), s=(232, 160, 58), S=(178, 104, 42))}
CUPEL = art(
    "................",
    "................",
    "................",
    "................",
    ".....aaaaaa.....",
    "...aasbbbbsaa...",
    "..abs111111sba..",
    ".aas11112222sbb.",
    ".aas11222233sbc.",
    ".aabs223333sbbc.",
    ".babaassssaabcd.",
    ".bbbbaaaabbbccd.",
    "..bbsbbbbSbccd..",
    "..cbbbSbbbccdd..",
    "....ccccccdd....",
    "................",
)

FLASK = {**GLASS, "g": (190, 216, 224, 150), "k": K,
         **pal(o=(186, 134, 84), O=(136, 90, 52), w=(255, 255, 255), s=(222, 228, 240), S=(174, 182, 200),
               T=(122, 130, 152), U=(78, 84, 106))}
MERCURY_FLASK = art(
    "................",
    "......ooOO......",
    "......oOOO......",
    ".....GGggjJ.....",
    "......GgjJ......",
    "......GgjJ......",
    "....GGggggjJ....",
    "...GGgggggggJ...",
    "..GGgswwwwsgjJ..",
    "..GswwwwssssTJ..",
    "..GsSSwwsSSTTJ..",
    "..GSwwSSSSTTUJ..",
    "..GSwSSSTTTUUJ..",
    "...GSSTTTTUUJ...",
    "....jTUUUUUJ....",
    "................",
)

SULFUR = {"k": K, **pal(w=(255, 255, 204), _1=(255, 246, 116), _2=(250, 226, 48), _3=(224, 188, 32), _4=(170, 134, 26))}
# Blunt double pyramids: lit left facets, shaded right and lower facets.
SULFUR_BIG = ("...w...", "..w12..", ".w1123.", "w111233", "w112334", "1222344", ".22344.", "..234..")
SULFUR_MID = ("..w..", ".w12.", "w1123", "w1233", "12234", ".234.", "..3..")
SULFUR_SMALL = (".w..", "w12.", "1123", "2234", ".34.")

VITRIOL = {"k": K, **pal(w=(236, 255, 248), _1=(190, 240, 222), _2=(142, 212, 194), _3=(96, 168, 156), _4=(58, 114, 112)),
           **pal(r=(206, 156, 66), R=(148, 96, 42))}
VITRIOL_TALL = (".ww..", "w112.", "w1123", "w1123", "w1223", "11223", "11223", "12234", "12234", "22334")
VITRIOL_LEFT = ("ww....", "w112..", "w11223", ".11223", ".12233", "..2233", "..2234")
VITRIOL_RIGHT = ("...ww", "..w12", ".w123", ".1123", "11234", "12234", "2234.")
VITRIOL_CRUST = ("..r...r.r.r..", ".rrr2rrrRrrr.", "rrRr1rrRr2rrR", ".RRrRRRrRRRR.")



def paint_vitriol() -> Image.Image:
    img = pieces((VITRIOL, VITRIOL_LEFT, 2, 5), (VITRIOL, VITRIOL_RIGHT, 9, 4), (VITRIOL, VITRIOL_TALL, 5, 1),
                 (VITRIOL, VITRIOL_CRUST, 1, 11))
    # No outline between the crystals and the crust they grow from.
    px = img.load()
    for x in range(3, 14):
        for y in (10, 11):
            if px[x, y] == K:
                px[x, y] = VITRIOL["3" if y == 10 else "R"]
    return img


SEALED_CRUCIBLE_PALETTE = {
    **STONEWARE,
    **{new: FIRED_CLAY[old] for new, old in zip("ABCD", "abcd")},
    **{new: RAW_CLAY[old] for new, old in zip("sSTU", "abcd")},
}
SEALED_CRUCIBLE = art(
    "......kkkk......",
    ".....kABCDk.....",
    "..kkkkBCCDkkkk..",
    ".kAAAAADDBBBBCk.",
    ".kBBBBBBBBCCCDk.",
    "kssssSsssSssSSTk",
    "ksSSsSSTSSSTSTUk",
    ".kTrrTrrrrTrRUk.",
    ".kaRRRTRRRRRRdk.",
    ".kaabbbbbbcccdk.",
    "..kabbbbbbccdk..",
    "..kaabbbbcccdk..",
    "...kabbbbccdk...",
    "...kabbbbccdk...",
    "....kbbccddk....",
    ".....kkkkkk.....",
)

# ---------------------------------------------------------------------------
# Cement items
# ---------------------------------------------------------------------------

RAW_MIX = {"k": K, **pal(_1=(236, 230, 212), _2=(206, 198, 178), _3=(166, 157, 138), b=(164, 112, 72), B=(126, 82, 52),
                         D=(86, 54, 36))}
CEMENT_RAW_MIX = art(
    "................",
    "................",
    "................",
    "................",
    "......112.......",
    ".....b1223b.....",
    "....bbB33bBB....",
    "...112bBb112B...",
    "...1223Bb1223...",
    "..bb33BbbB33DB..",
    "..b112bB112bBB..",
    ".112223b1223B12.",
    ".1223BDBb33BD23.",
    ".b33Bb112Bb11BD.",
    ".BBDBB2233D223D.",
    "................",
)

# One smooth heap for both powders.
MEAL = {"k": K, **pal(_1=(246, 236, 212), _2=(230, 217, 188), _3=(206, 191, 160), _4=(172, 156, 126))}
GROUND_CLINKER = {"k": K, **pal(_1=(132, 137, 134), _2=(102, 107, 105), _3=(78, 82, 81), _4=(56, 59, 60))}
POWDER_HEAP = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......11.......",
    ".....111122.....",
    "....11112222....",
    "...1111212222...",
    "..111112222232..",
    "..111222223223..",
    ".11112222222333.",
    ".11222232223334.",
    ".22333333344444.",
    "................",
)

CLINKER = {"k": K, **pal(_1=(148, 158, 142), _2=(108, 118, 104), _3=(78, 87, 77), _4=(52, 59, 54), x=(40, 46, 42))}
CLINKER_BIG = ("..112..", ".112223", "1122x33", "1222334", "22x2344", ".33344.", "..444..")
CLINKER_MID = (".112.", "11223", "12x34", "22334", ".344.")

SACK = {"k": K, **pal(a=(222, 190, 142), b=(194, 158, 108), c=(158, 122, 78), d=(116, 86, 54), y=(240, 224, 176),
                      Y=(176, 152, 96), g=(182, 182, 178), G=(142, 142, 140), W=(208, 208, 204))}
CEMENT_SACK = art(
    "................",
    "...aa.WWg.bc....",
    "...abWggGGbcc...",
    "....abggGGcd....",
    ".....abGccd.....",
    ".....dYyyYd.Y...",
    ".....yyYyyYY....",
    "....aadbdcd.Y...",
    "...aabbcbccd....",
    "..aabbcbbbccd...",
    ".aabbbbbbgbccd..",
    ".aabggbbbbbbcd..",
    ".abbbgbbbbbccdd.",
    ".abbbbbbbbcccdd.",
    "..bcccccccdddd..",
    "................",
)

BAR = {**IRON, **RUST}


def reinforcing_bar(u: int, v: int) -> str | None:
    """Round bar: a bright raised rib every four pixels, rust in some of the hollows."""
    if abs(u) > 11 or not 12 <= v <= 18:
        return None
    if u % 4 == 0:
        return "whlm"[(v - 12) // 2]
    if v in (12, 18):
        return None
    if u in (-7, -6, 1, 2, 9, 10):
        return "rrRRd"[v - 13]
    return "lmmdd"[v - 13]


# ---------------------------------------------------------------------------
# Blocks: bloomery (same bond and white joints as mortared_bricks)
# ---------------------------------------------------------------------------

def tint(tones: dict[str, tuple[RGBA, RGBA, RGBA]], color: RGBA, **amounts: float) -> dict[str, tuple[RGBA, RGBA, RGBA]]:
    return {name: tuple(mix(c, color, amounts[name]) for c in shades) for name, shades in tones.items()}


SCORCHED = tint(BRICK_TONES, (52, 24, 26, 255), red=0.16, warm=0.22, dark=0.28)
SMOKED_JOINT, SMOKED_JOINT_LO = mix(WHITE_JOINT, SOOT, 0.10), mix(WHITE_JOINT_LO, SOOT, 0.14)


def smudge(img: Image.Image, amount: float, *points: tuple[int, int]) -> None:
    px = img.load()
    for x, y in points:
        px[x % 16, y % 16] = mix(px[x % 16, y % 16], SOOT, amount)


def paint_bloomery_side() -> Image.Image:
    img = brickwork(SCORCHED, SMOKED_JOINT, SMOKED_JOINT_LO)
    smudge(img, 0.22, (2, 3), (3, 3), (4, 3), (10, 7), (11, 7), (13, 11), (14, 11), (6, 15), (7, 15), (7, 1), (3, 9))
    return img


def paint_bloomery_top() -> Image.Image:
    """Top of a one-brick wall: headers between two rows of stretchers."""
    img = Image.new("RGBA", (16, 16), SMOKED_JOINT_LO)
    bricks = [(0, 0, 7, 3, "red"), (8, 0, 7, 3, "warm"), (4, 12, 7, 3, "warm"), (12, 12, 7, 3, "dark"),
              (0, 4, 3, 7, "warm"), (4, 4, 3, 7, "dark"), (8, 4, 3, 7, "red"), (12, 4, 3, 7, "warm")]
    for x, y, w, h, tone in bricks:
        hi, face, lo = SCORCHED[tone]
        rect(img, x, y, x + w - 1, y + h - 1, face)
        rect(img, x, y, x + w - 2, y, hi)
        rect(img, x, y, x, y + h - 2, hi)
        rect(img, x + 1, y + h - 1, x + w - 1, y + h - 1, lo)
    smudge(img, 0.30, (6, 5), (6, 6), (7, 6), (5, 6), (8, 6), (7, 7), (9, 7), (12, 8), (13, 9), (13, 8), (1, 9), (2, 8), (1, 8),
           (10, 1), (11, 1), (11, 2), (5, 13), (6, 13), (14, 13), (3, 6), (3, 7))
    return img


HEARTH_BRICK = {**FURNACE, **pal(a=(214, 124, 84), b=(186, 94, 62), c=(146, 68, 46), z=(48, 34, 30)), "j": SMOKED_JOINT_LO,
                "n": MORTAR_DARK,
                **pal(p=(112, 94, 76), q=(88, 73, 58), P=(66, 54, 43), s=(162, 160, 158), t=(124, 122, 122), u=(86, 84, 88))}
TAP_HOLE = art(
    "................",
    "................",
    "................",
    "....jjjjjjjj....",
    "..jjabjabjabjj..",
    ".jajbcjbcjbcjaj.",
    ".jbjccjccjccjbj.",
    ".jbczzzzzzzzbcj.",
    ".jjzPppqpqqPzjj.",
    ".jazppppppqPzbj.",
    ".jbzpqppqqPPzcj.",
    ".jjzqppppqqPzjj.",
    ".jazqpsstqPPzbj.",
    ".jbzsststtuPzcj.",
    "....ssttstuu....",
    "...sstsuttutu...",
)
TAP_GLOW = {**pal(o=(240, 112, 26), O=(255, 156, 44), y=(255, 204, 84), Y=(255, 240, 160), r=(196, 62, 18),
                  s=(188, 62, 36), t=(142, 40, 28), u=(96, 28, 24), g=(196, 104, 56), G=(224, 136, 76))}
TAP_HOLE_LIT = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....gGGGGg.....",
    "....roooOoor....",
    "...goOOyyOOog...",
    "...GOyyYYyyOG...",
    "...GOyYYYYyOG...",
    "...goyyOYyOog...",
    "...gosOssOoog...",
    "....sstsstuu....",
    "...ustsuttsuu...",
)


def paint_tuyere(side: Image.Image) -> Image.Image:
    img = side.copy()

    def nozzle(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 4.9:
            return HEARTH_BRICK["z"]
        if d > 2.4:
            if d > 4.0 and s < -3:
                return FIRECLAY["4"]
            return FIRECLAY["1" if s > 2.5 else "2" if s > -1.5 else "3"]
        return FURNACE["K" if s > -1.2 else "J" if s > -2.4 else "I"]

    disc(img, 8, 9, 5.8, nozzle)
    smudge(img, 0.35, (6, 6), (9, 6), (10, 8), (10, 10), (7, 11), (5, 9))
    return img


DOOR = {**{key: SCORCHED["warm"][i] for i, key in enumerate("abc")}, "z": (34, 24, 22, 255), "k": (24, 16, 15, 255),
        "d": mix(SCORCHED["warm"][2], SOOT, 0.35)}
DOOR_BLOCK = art(
    "................",
    "................",
    "................",
    "...zzzzzzzzzz...",
    "...zaaaaaaabz...",
    "...zabbbbbbcz...",
    "...zabbbcbbcz...",
    "...zabbbbbbcz...",
    "...zabbkkbbcz...",
    "...zcbbkkbbcz...",
    "...zabbaabbcz...",
    "...zbccccccdz...",
    "...zzzzzzzzzz...",
    "................",
    "................",
    "................",
)


def paint_door_open(side: Image.Image) -> Image.Image:
    img = side.copy()
    px = img.load()
    for y in range(16):
        for x in range(16):
            gap = max(3 - x, x - 12, 3 - y, y - 12)
            if gap > 0:
                reach = 4 if y < 3 else 3
                if gap < reach:
                    px[x, y] = mix(px[x, y], SOOT, (0.50, 0.30, 0.14)[gap - 1])
    rect(img, 3, 3, 12, 12, FURNACE["K"])
    # Thickness of the wall on the far sides of the hole.
    rect(img, 4, 11, 11, 11, FURNACE["J"])
    rect(img, 4, 12, 12, 12, mix(SCORCHED["dark"][2], SOOT, 0.25))
    rect(img, 12, 4, 12, 11, FURNACE["I"])
    dots(img, FURNACE["I"], (6, 12), (10, 12), (7, 11))
    return img


# ---------------------------------------------------------------------------
# Blocks: lead pan (sides show rows 10-15, wall tops the ring at 1 and 14)
# ---------------------------------------------------------------------------

FORGED_PAN = pal(_1=(112, 114, 122), _2=(80, 82, 90), _3=(60, 61, 68), _4=(44, 44, 50), _5=(30, 29, 33))


def paint_lead_pan() -> Image.Image:
    img = ranked(blend((1, noise(71, 5, 5)), (0.6, noise(72, 16, 16))),
                 (FORGED_PAN["4"][:3], 26), (FORGED_PAN["3"][:3], 74))
    # Hammer marks: shallow dents, dark above and lit below.
    for x, y in ((3, 4), (9, 3), (6, 7), (11, 7), (2, 12), (6, 12), (10, 12), (13, 11)):
        stamp(img, FORGED_PAN, ("44", "22"), x, y)
    for a, b, tone in ((0, 0, "4"), (1, 1, "1"), (10, 10, "1"), (14, 14, "3"), (15, 15, "5")):
        rect(img, 0, a, 15, b, FORGED_PAN[tone])
    for x, tone in ((0, "4"), (1, "2"), (14, "2"), (15, "4")):
        rect(img, x, 1, x, 14, FORGED_PAN[tone])
    dots(img, FORGED_PAN["2"], (4, 10), (5, 10), (11, 10), (3, 1), (9, 1), (10, 1))
    dots(img, FORGED_PAN["4"], (3, 15), (8, 15), (12, 15))
    dots(img, RUST["R"], (4, 14), (12, 13))
    return img


PAN_MELT = {**FORGED_PAN, **pal(a=(132, 140, 154), b=(112, 119, 133), c=(94, 100, 114), e=(76, 80, 92),
                                s=(168, 178, 196), S=(204, 214, 230), w=(240, 246, 255))}
# The model shows columns and rows 2-13.
PAN_MELT_MAP = art(
    "4444444444444444",
    "4333333333333334",
    "43eeeeeceeeeee34",
    "43ecbbbecbbbce34",
    "43ebabbcbabbbe34",
    "43ebbecasssabe34",
    "43cbcasSSSsabc34",
    "43ebbsSwwSssbe34",
    "43ebasSwSSsabe34",
    "43ecbssSSssece34",
    "43ebbasssabbce34",
    "43ebabccabbabe34",
    "43ecbbbbecbbce34",
    "43eeeeeeceeeee34",
    "4333333333333334",
    "4444444444444444",
)

# ---------------------------------------------------------------------------
# Blocks: cupellation hearth
# ---------------------------------------------------------------------------

LOW_ARCH = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "....nnnnnnnn....",
    "..nnabnabnabnn..",
    ".nanbcnbcnbcnan.",
    ".nbnccnccnccnbn.",
    ".nbczzzzzzzzbcn.",
    ".nnzzKKKKKKzznn.",
    ".nazKKKKKKKKzbn.",
    ".nbzKKKKKKKJzcn.",
    ".nnzKKKKKKJJznn.",
    ".nazJJIJJIJJzbn.",
    ".nbzccccccccdcn.",
)
LOW_ARCH_FIRE = {**FIRE, "W": (255, 252, 226, 255)}
LOW_ARCH_LIT = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....gGGGGg.....",
    "....goOyOOog....",
    "...goOyYYyOog...",
    "...GOyYWWYyOG...",
    "...GyYWWWWYyG...",
    "...GOcyYrYcOG...",
    "...gGGGGGGGGg...",
)

BED = pal(_1=(120, 112, 102), _2=(96, 88, 80), _3=(74, 66, 60), _4=(54, 47, 43))


def paint_cupellation_top(flash: bool) -> Image.Image:
    img = ranked(blend((1, noise(81, 8, 8)), (0.5, noise(82, 16, 16))),
                 (BED["4"][:3], 20), (BED["3"][:3], 40), (BED["2"][:3], 30), (BED["1"][:3], 10))
    stamp(img, RIM, HEARTH_RIM, 0, 0)
    c = CUPEL_PALETTE

    def dish(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 2.9:
            return c["a" if s > 1 else "b" if s > -3 else "c"]
        return c["1" if s > 1.4 else "2" if s > -1.4 else "3"]

    disc(img, 8, 8, 4.3, dish)
    if flash:
        stamp(img, {**SILVER, "g": (232, 226, 206, 255)}, (
            "...g..",
            ".hwwl.",
            "gwwwhm",
            ".whhlm",
            ".lhlmd",
            "..mmd.",
        ), 5, 5)
        # Glint rays over the rim.
        dots(img, SILVER["w"], (7, 3), (7, 4), (3, 7), (4, 7), (11, 7), (12, 7), (7, 11), (7, 12))
        dots(img, SILVER["h"], (5, 5), (10, 5), (5, 10))
    return img


# ---------------------------------------------------------------------------
# Blocks: zinc retort
# ---------------------------------------------------------------------------

LUTING = {**pal(a=(186, 172, 150), b=(160, 146, 125), c=(130, 116, 97), e=(74, 58, 48))}


def paint_retort_side() -> Image.Image:
    img = paint_bricks()
    stamp(img, LUTING, (
        "a.aaa..aa.aaaa.a",
        "aabaaaabbaabaaaa",
        "bbbabbbbbbbabbbb",
        "cbcccbbcccbccbbc",
        "ec.eeccee.eccece",
    ), 0, 10)
    return img


RETORT = {**FURNACE, **{new: FIRED_CLAY[old] for new, old in zip("ABCDX", "abcdX")}}
RETORT_FRONT = art(
    "................",
    "................",
    "...zzzzzzzzzz...",
    "...zaaaabbbbz...",
    "...zzzzzzzzzz...",
    "....zKKKKKKz....",
    "....zKKKKKKz....",
    "....zJIJJIJz....",
    "...zaabbbbccz...",
    "...zzzzzzzzzz...",
    "...zKKKKKKKKz...",
    "...zKAAAABBKz...",
    "...zAXXXXXXCz...",
    "...zBBXXXXCCz...",
    "...zKBBBCCDKz...",
    "...zKABBBCDKz...",
)
RETORT_FIRE = art(
    "................",
    "................",
    "................",
    "................",
    "....gGGGGGGg....",
    "....GOyYYyOG....",
    "....GyYYYYyG....",
    "....GcOyrYcG....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
)


def paint_retort_top() -> Image.Image:
    img = paint_bricks()
    clay = {**FIRED_CLAY, "z": FURNACE["z"]}

    def pot(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 6.3:
            return clay["z"]
        if d > 5.2:
            return clay["a" if s > 2 else "b" if s > -4 else "d"]
        if d > 4.4:
            return clay["c" if s > -3 else "a"]
        return clay["b"]

    disc(img, 8, 8, 7.2, pot)
    # Charging hole with its collar of grey luting clay.
    stamp(img, {**LUTING, "K": FURNACE["K"], "J": FURNACE["J"]}, (
        ".aab.",
        "aKKKb",
        "aKKJb",
        "bKJJc",
        ".bcc.",
    ), 6, 6)
    dots(img, clay["c"], (5, 5), (10, 4), (4, 9), (11, 11), (6, 12))
    return img


# ---------------------------------------------------------------------------
# Blocks: weathering bed (sides show rows 8-15, wall tops the outer ring)
# ---------------------------------------------------------------------------

WEATHERED = pal(a=(170, 158, 140), b=(144, 131, 113), c=(122, 109, 92), d=(98, 86, 71), e=(62, 53, 44))
STAIN = (188, 124, 36, 255)


def paint_bed_frame() -> Image.Image:
    img = boards(WEATHERED, "weathering", seams=(3, 7, 11))
    rect(img, 0, 15, 15, 15, WEATHERED["c"])
    rect(img, 0, 0, 0, 15, WEATHERED["a"])
    rect(img, 15, 0, 15, 15, WEATHERED["b"])
    dots(img, WEATHERED["c"], (0, 4), (0, 5), (0, 10), (15, 2), (15, 8), (15, 9))
    px = img.load()
    reach = (3, 4, 4, 3, 5, 6, 5, 3, 3, 4, 6, 5, 4, 3, 4, 3)
    for x, n in enumerate(reach):
        for i in range(n):
            y = 15 - i
            px[x, y] = mix(px[x, y], STAIN, 0.62 - 0.44 * i / n)
    dots(img, (70, 62, 58, 255), (2, 9), (13, 9), (2, 13), (13, 13))
    return img


PYRITE = pal(_1=(230, 212, 138), _2=(190, 164, 84), _3=(146, 120, 58), _4=(100, 78, 42), _0=(46, 32, 24))
RUSTY = {**PYRITE, **pal(_1=(188, 124, 70), _2=(152, 88, 44), _3=(118, 64, 34), _4=(82, 44, 27))}


def paint_bed_heap() -> Image.Image:
    img = rubble(PYRITE, (RUSTY, PYRITE, RUSTY))
    green = pal(g=(178, 212, 176), G=(126, 172, 138))
    white = pal(g=(220, 232, 236), G=(168, 194, 206))
    for bloom, x, y, lines in (
        (green, 1, 1, (".gg.", "gGgG", ".G..")), (white, 10, 2, (".g.", "ggG", ".G.")), (green, 12, 8, ("gg.", "GgG")),
        (white, 2, 8, ("gg", "Gg")), (green, 7, 11, (".gg", "gGg")), (white, 13, 12, ("g", "G")), (green, 3, 13, ("g",)),
    ):
        stamp(img, bloom, lines, x, y)
    return img


# ---------------------------------------------------------------------------
# Blocks: rotary cement kiln, a lying drum whose axis runs front to back
# ---------------------------------------------------------------------------

DUST = pal(_1=(206, 204, 198), _2=(176, 174, 169))


def lying_drum(profile: str) -> Image.Image:
    """Side view with the axis horizontal: plates, end hoops and the girth gear at columns 5-10."""
    tone = [int(ch) for ch in profile]
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y, t in enumerate(tone):
        for x in range(16):
            px[x, y] = PLATE[str(t)]
        for x in (0, 1, 14, 15):
            px[x, y] = PLATE[str(max(0, t - 1) if x in (0, 14) else min(6, t + 1))]
        # Teeth: two light rows and a dark gap, between two rims.
        for x in range(5, 11):
            px[x, y] = PLATE[str(max(0, t - 1) if y % 3 else 6)]
        px[5, y] = PLATE[str(max(0, t - 1))]
        px[10, y] = PLATE[str(min(6, t + 1))]
        px[4, y] = px[11, y] = PLATE[str(min(7, t + 2))]
    for y in range(1, 16, 4):
        for x in (2, 12):
            dots(img, PLATE["0"], (x, y))
            dots(img, PLATE["5"], (x, y + 1))
    return img


def paint_kiln_side() -> Image.Image:
    img = lying_drum("3211222233344455")
    dots(img, mix(PLATE["4"], RUST["R"], 0.55), (3, 11), (13, 8), (3, 12), (13, 9))
    return img


def paint_kiln_top() -> Image.Image:
    img = lying_drum("5433222112223345").transpose(Image.Transpose.TRANSPOSE)
    for x, y, lines in (
        (6, 1, (".11.", "1121", ".2..")), (3, 3, ("12",)), (10, 2, ("1.", "21")), (4, 12, (".112", "1121", ".21.")),
        (9, 13, ("112", ".21")), (12, 12, ("1",)), (7, 6, ("12",)), (9, 9, ("21",)), (4, 7, ("2",)), (11, 6, ("1",)),
    ):
        stamp(img, DUST, lines, x, y)
    return img


def paint_kiln_front() -> Image.Image:
    img = iron_plate("kiln_front", corners=False)

    def mouth(dx: float, dy: float, d: float) -> RGBA:
        s = -dx - dy
        if d > 6.8:
            return PLATE["6"]
        if d > 5.6:
            return PLATE["0" if s > 3 else "1" if s > 0 else "2" if s > -4 else "4"]
        if d > 3.2:
            # Lining bricks end-on, every other one a shade darker.
            odd = int((math.degrees(math.atan2(dy, dx)) + 360) // 30) % 2
            return FIREBRICK[str((1 if s > 2 else 2 if s > -3 else 3) + odd)]
        return FURNACE["K" if s > -2 else "J" if s > -3.4 else "I"]

    disc(img, 8, 8, 7.8, mouth)
    rivet(img, (0, 0), (14, 0), (0, 14), (14, 14))
    dots(img, DUST["2"], (6, 10), (8, 10))
    dots(img, DUST["1"], (7, 10))
    return img


# ---------------------------------------------------------------------------
# Blocks: formwork and concrete. Shutter boards end at rows 5, 10 and 15, and
# leave their marks at the same height on the cast block.
# ---------------------------------------------------------------------------

BOARD_SEAMS = (5, 10, 15)
BAR_ENDS = ((3, 3), (11, 3), (3, 11), (11, 11))


def paint_formwork() -> Image.Image:
    wood = PALE_OAK
    img = boards(wood, "formwork", seams=BOARD_SEAMS)
    # Splashed cement: under the seams and in runs.
    cement = pal(_1=(190, 190, 186), _2=(162, 162, 159), _3=(130, 129, 126))
    for x, y, lines in (
        (0, 4, (".11.", "1122", ".12.", ".2..", ".3..")), (12, 9, ("112.", "1221", ".12.", "..2.")),
        (11, 1, ("12.", ".22")), (2, 12, (".1.", "122", ".3.")), (13, 14, ("11", "23")), (4, 0, ("1", "2")),
    ):
        stamp(img, cement, lines, x, y)
    # Upright batten nailed across the boards.
    rect(img, 6, 0, 6, 15, wood["a"])
    rect(img, 7, 0, 8, 15, wood["b"])
    rect(img, 9, 0, 9, 15, wood["d"])
    rect(img, 10, 0, 10, 15, wood["f"])
    dots(img, wood["c"], (7, 1), (7, 4), (7, 5), (8, 7), (8, 8), (8, 12), (7, 13), (7, 9))
    for y in (2, 7, 12):
        dots(img, PLATE["1"], (7, y))
        dots(img, PLATE["6"], (8, y))
    dots(img, cement["2"], (6, 10), (7, 10), (7, 11), (6, 15), (8, 15))
    dots(img, cement["1"], (6, 9))
    return img


CONCRETE = pal(_1=(200, 199, 194), _2=(188, 187, 182), _3=(176, 175, 171), _4=(160, 159, 155), _5=(132, 131, 128))


def paint_concrete(dark: float = 0.0) -> Image.Image:
    img = ranked(blend((1, noise(91, 6, 6)), (1.1, noise(92, 16, 16))),
                 (CONCRETE["3"][:3], 22), (CONCRETE["2"][:3], 56), (CONCRETE["1"][:3], 22))
    # Board marks: a faint fin of grout, broken here and there.
    for y in BOARD_SEAMS:
        for x in range(16):
            if (x * 5 + y * 3) % 13 > 2:
                dots(img, CONCRETE["4"], (x, y))
            if (x * 7 + y) % 11 < 4:
                dots(img, CONCRETE["1"], (x, y + 1))
    for x, y in ((6, 2), (13, 7), (1, 8), (8, 13), (14, 13)):  # air holes
        dots(img, CONCRETE["5"], (x, y))
        dots(img, CONCRETE["1"], (x + 1, y + 1))
    if dark:
        img = Image.blend(img, Image.new("RGBA", (16, 16), (96, 96, 98, 255)), dark)
    return img


SLURRY = pal(_1=(136, 137, 138), _2=(108, 109, 110), _3=(94, 95, 97), _4=(80, 81, 83), _5=(60, 60, 63), w=(182, 188, 192))
PEBBLES = pal(a=(178, 168, 150), b=(144, 133, 116), c=(158, 158, 160), d=(124, 124, 128), e=(166, 128, 100), f=(130, 96, 74))


def paint_slurry() -> Image.Image:
    img = ranked(blend((1, noise(95, 3, 5)), (0.35, noise(96, 16, 16))),
                 (SLURRY["4"][:3], 28), (SLURRY["3"][:3], 44), (SLURRY["2"][:3], 28))
    look = {**SLURRY, **PEBBLES}
    for x, y, lines in (
        (6, 0, (".aa.", "aabb", ".555")), (13, 1, ("cc.", "cdd", ".55")), (0, 6, ("eef", ".ff", "..5")),
        (7, 6, ("cc", "dd", "55")), (12, 7, (".aa", "abb", ".55")), (5, 12, ("ccd", "cdd", ".55")),
        (14, 13, ("ab", "b5")), (9, 13, ("e", "f")), (4, 3, ("a", "5")), (10, 10, ("cd", ".5")), (1, 11, ("ab", ".5")),
    ):
        stamp(img, look, lines, x, y)
    # Wet sheen.
    dots(img, SLURRY["w"], (1, 1), (2, 1), (10, 4), (11, 4), (4, 9), (13, 11))
    dots(img, SLURRY["1"], (3, 1), (9, 4), (12, 4), (5, 9), (6, 9), (14, 11), (7, 15), (8, 15))
    return img


def paint_fresh_reinforced() -> Image.Image:
    img = paint_slurry()
    bar = {**SLURRY, **pal(a=(226, 140, 82), b=(186, 100, 50), c=(142, 70, 36), d=(98, 46, 26))}
    for x, y in BAR_ENDS:
        stamp(img, bar, (".55.", "5ab5", "5bc5", "1552"), x - 1, y - 1)
        dots(img, bar["d"], (x + 2, y + 1), (x + 1, y + 2))
    return img


def paint_reinforced() -> Image.Image:
    img = paint_concrete(dark=0.2)
    for x, y in BAR_ENDS:
        stamp(img, {**RUST, "s": (112, 111, 110, 255), "x": (72, 48, 38, 255), "h": (184, 183, 179, 255)},
              ("ss.", "srRh", ".Rxh", "..hh"), x - 1, y - 1)
    return img


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_items() -> dict[str, Image.Image]:
    return {
        "roasted_iron_ore": pieces((ROASTED, ROASTED_BACK, 5, 1), (ROASTED, ROASTED_RIGHT, 8, 8), (ROASTED, ROASTED_LEFT, 1, 7)),
        "pig_iron": item(PIG_IRON, PIG_IRON_MAP),
        "lime_flux": item(LIME, LIME_FLUX),
        "lead_ingot": item(LEAD, LEAD_INGOT),
        "crude_lead": item(CRUDE_LEAD, CRUDE_LEAD_INGOT),
        "lead_sheet": item(LEAD, LEAD_SHEET),
        "solder": diagonal(SOLDER, solder_stick),
        "liquation_cake": item(CAKE, LIQUATION_CAKE),
        "silver_button": item(SILVER, SILVER_BUTTON),
        "silver_ingot": item(SILVER, SILVER_INGOT),
        "zinc_ingot": item(ZINC, ZINC_INGOT),
        "brass_ingot": item(BRASS, INGOT),
        "bone_ash": item(BONE_ASH_PALETTE, BONE_ASH),
        "cupel": item(CUPEL_PALETTE, CUPEL),
        "spent_cupel": item(SPENT_CUPEL_PALETTE, CUPEL),
        "mercury_flask": item(FLASK, MERCURY_FLASK),
        "sulfur": pieces((SULFUR, SULFUR_MID, 10, 3), (SULFUR, SULFUR_BIG, 4, 1), (SULFUR, SULFUR_MID, 1, 7),
                         (SULFUR, SULFUR_BIG, 7, 7), (SULFUR, SULFUR_SMALL, 5, 10)),
        "green_vitriol": paint_vitriol(),
        "cementation_crucible": paint(SEALED_CRUCIBLE_PALETTE, SEALED_CRUCIBLE),
        "cement_raw_mix": item(RAW_MIX, CEMENT_RAW_MIX),
        "cement_raw_meal": item(MEAL, POWDER_HEAP),
        "cement_clinker": pieces((CLINKER, CLINKER_MID, 9, 2), (CLINKER, CLINKER_BIG, 2, 1), (CLINKER, CLINKER_BIG, 8, 7),
                                 (CLINKER, CLINKER_MID, 2, 9)),
        "ground_clinker": item(GROUND_CLINKER, POWDER_HEAP),
        "cement": item(SACK, CEMENT_SACK),
        "reinforcing_bar": diagonal(BAR, reinforcing_bar),
    }


def build_blocks() -> dict[str, Image.Image]:
    bloomery = paint_bloomery_side()
    tap_hole = over(bloomery, HEARTH_BRICK, TAP_HOLE)
    hearth = sooty(brickwork(BRICK_TONES, MORTAR, MORTAR_DARK, LONG_BOND))
    hearth_front = over(hearth, HEARTH_BRICK, LOW_ARCH)
    retort = paint_retort_side()
    retort_front = over(retort, RETORT, RETORT_FRONT)
    return {
        "bloomery_top": paint_bloomery_top(),
        "bloomery_side": bloomery,
        "bloomery_tap_hole_front": tap_hole,
        "bloomery_tap_hole_front_lit": over(tap_hole, TAP_GLOW, TAP_HOLE_LIT),
        "bloomery_tuyere_front": paint_tuyere(bloomery),
        "bloomery_door_front": over(bloomery, DOOR, DOOR_BLOCK),
        "bloomery_door_front_open": paint_door_open(bloomery),
        "lead_pan": paint_lead_pan(),
        "lead_pan_melt": paint(PAN_MELT, PAN_MELT_MAP),
        "cupellation_hearth_front": hearth_front,
        "cupellation_hearth_front_lit": over(hearth_front, LOW_ARCH_FIRE, LOW_ARCH_LIT),
        "cupellation_hearth_side": hearth,
        "cupellation_hearth_top": paint_cupellation_top(flash=False),
        "cupellation_hearth_top_flash": paint_cupellation_top(flash=True),
        "zinc_retort_front": retort_front,
        "zinc_retort_front_lit": over(retort_front, FIRE, RETORT_FIRE),
        "zinc_retort_side": retort,
        "zinc_retort_top": paint_retort_top(),
        "weathering_bed_frame": paint_bed_frame(),
        "weathering_bed_heap": paint_bed_heap(),
        "cement_kiln_front": paint_kiln_front(),
        "cement_kiln_side": paint_kiln_side(),
        "cement_kiln_top": paint_kiln_top(),
        "formwork": paint_formwork(),
        "fresh_concrete": paint_slurry(),
        "fresh_reinforced_concrete": paint_fresh_reinforced(),
        "cast_concrete": paint_concrete(),
        "reinforced_concrete": paint_reinforced(),
    }


def main() -> None:
    items, blocks = build_items(), build_blocks()
    for name, img in {**items, **blocks}.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{name}: {img.size} {img.mode}")
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, blocks)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    for suffix, group in (("", items), ("_blocks", blocks)):
        sheet = PREVIEW / f"atlas_metals_group{suffix}.png"
        save(atlas(list(group.items())), sheet)
        print(f"wrote {len(group)} textures; atlas {sheet.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

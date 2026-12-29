#!/usr/bin/env python3
"""Paint the TRTR M2 (fire and copper) 16x16 textures, plus the M0 leftovers.

Run:  python scripts/paint_m2_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and a labelled
preview sheet at scripts/_texture_inspect/atlas_m2.png.

Same conventions as paint_textures.py: hand-placed character maps, small
palettes, 1px black outline on items, light from the top left, handles running
bottom-left to top-right. Blocks are opaque and wrap at the 16px edge.
"""

from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from paint_textures import (
    BLOCK, CLEAR, FIBER, FLINT, ITEM, K, PREVIEW, ROOT, STONE, WOOD,
    paint, save, shaded_ellipse,
)

RGBA = tuple[int, int, int, int]
Palette = dict[str, RGBA]


def pal(**colors: tuple[int, int, int]) -> Palette:
    """Palette from key=(r, g, b); a leading underscore allows digit keys."""
    return {key.lstrip("_"): (*rgb, 255) for key, rgb in colors.items()}


# ---------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------

COPPER = {
    "k": K,
    "h": (240, 160, 110, 255),
    "l": (200, 125, 74, 255),
    "m": (150, 84, 48, 255),
    "d": (96, 50, 30, 255),
}
COPPER_TOOL = {**COPPER, **WOOD, **FIBER}
HAMMER = {**STONE, **WOOD, **FIBER}

# Clay slabs and cups. a..d light to dark, x/X = recess floor / recess shadow.
RAW_CLAY = {
    "k": K,
    **pal(a=(178, 164, 144), b=(150, 136, 117), c=(122, 108, 91), d=(92, 80, 66),
          x=(74, 62, 50), X=(46, 38, 30), y=(212, 194, 150), r=(178, 164, 144), R=(122, 108, 91)),
}
FIRED_CLAY = {
    "k": K,
    **pal(a=(232, 148, 104), b=(202, 110, 70), c=(166, 82, 50), d=(122, 56, 34),
          x=(96, 42, 28), X=(58, 24, 18), y=(222, 134, 90)),
}
STONEWARE = {
    "k": K,
    **pal(a=(246, 232, 200), b=(224, 205, 166), c=(192, 170, 130), d=(150, 127, 92),
          x=(92, 70, 50), X=(58, 42, 32), r=(158, 108, 68), R=(116, 74, 46)),
}

# Malachite 1..5 light to dark, gangue g/f/e light to dark.
MALACHITE = {
    "k": K,
    **pal(_1=(158, 236, 176), _2=(76, 196, 124), _3=(32, 146, 88), _4=(16, 98, 62), _5=(10, 62, 42),
          g=(158, 132, 100), f=(118, 95, 70), e=(80, 62, 44)),
}

SPLIT_WOOD = {
    "k": K,
    **pal(a=(232, 198, 140), p=(210, 170, 110), q=(180, 137, 82), r=(142, 101, 58),
          b=(116, 86, 58), B=(86, 60, 38), D=(58, 39, 25)),
}


# ---------------------------------------------------------------------------
# Map helpers
# ---------------------------------------------------------------------------

def art(*lines: str) -> tuple[str, ...]:
    """16 rows; short rows are padded with transparent pixels on the right."""
    if len(lines) != 16:
        raise ValueError(f"need 16 rows, got {len(lines)}")
    for i, line in enumerate(lines):
        if len(line) > 16 or " " in line:
            raise ValueError(f"row {i} len={len(line)}: {line!r}")
    return tuple(line.ljust(16, ".") for line in lines)


def stamp(img: Image.Image, palette: Palette, lines: tuple[str, ...] | list[str], x0: int, y0: int) -> None:
    """Draw a small map at (x0, y0), wrapping at the tile edge."""
    px = img.load()
    for dy, line in enumerate(lines):
        for dx, ch in enumerate(line):
            if ch != ".":
                px[(x0 + dx) % 16, (y0 + dy) % 16] = palette[ch]


def over(base: Image.Image, palette: Palette, lines: tuple[str, ...]) -> Image.Image:
    img = base.copy()
    stamp(img, palette, lines, 0, 0)
    return img


# ---------------------------------------------------------------------------
# Items: raw materials
# ---------------------------------------------------------------------------

FIREWOOD = art(
    "................",
    "..........kkkk..",
    ".........kappbk.",
    "........kapqpbBk",
    ".......kappqpbBk",
    "......kappqpbBDk",
    ".....kapaqppbBDk",
    "....kappqppbBDk.",
    "...kappqpqbBDk..",
    "..kDDpqppbBDk...",
    ".kaapDDpbBDk....",
    "kapqpaDbBDk.....",
    "kpqrqpDbBk......",
    "kappqpDBk.......",
    ".kbppbDk........",
    "..kkkkk.........",
)

TEMPERED_CLAY = art(
    "................",
    "................",
    ".....kkkkkk.....",
    "...kkaaaabbkk...",
    "..kaaaybbbbbbk..",
    "..kaabbbbbbybck.",
    ".kaaybbbbbbbbck.",
    ".kabbbbbybbbbcdk",
    "kaabbbbbbbbbbcdk",
    "kabbybbbbbbyccdk",
    "kabbbbbbbbbbccdk",
    "kbbbbbbybbbcccdk",
    "kbbybbbbbbcccydk",
    ".kcbbbbcccyccdk.",
    "..kkcccccdddkk..",
    "....kkkkkkkk....",
)

CRUCIBLE = art(
    "................",
    "....kkkkkkkk....",
    "..kkrrrrrrrrkk..",
    ".krrXXXXXXXXrrk.",
    ".krXXXXXXXXXXrk.",
    ".krrxxxxxxxxrRk.",
    ".kRrrrrrrrrrRRk.",
    ".kaRRRRRRRRRRdk.",
    ".kaabbbbbbcccdk.",
    "..kabbbbbbccdk..",
    "..kabbbbbbccdk..",
    "..kaabbbbcccdk..",
    "...kabbbbccdk...",
    "...kabbbbccdk...",
    "....kbbccddk....",
    ".....kkkkkk.....",
)

SLAB = art(
    "................",
    "..kkkkkkkkkkkk..",
    ".kaaaaaaaaaaabk.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kabbbbbbbbbbck.",
    ".kbccccccccccck.",
    ".kddddddddddddk.",
    "..kkkkkkkkkkkk..",
)

# Cavity masks, 10x10, dropped into the slab at (3, 3).
CAVITIES: dict[str, tuple[str, ...]] = {
    "ingot": (
        "..........",
        "..........",
        "..........",
        ".########.",
        ".########.",
        ".########.",
        ".########.",
        "..........",
        "..........",
        "..........",
    ),
    "pickaxe": (
        "..........",
        "...####...",
        ".########.",
        "##########",
        "####..####",
        "##......##",
        "##......##",
        "#........#",
        "#........#",
        "..........",
    ),
    "axe": (
        "..........",
        ".##.......",
        "###.......",
        "####......",
        "#########.",
        "#########.",
        "#########.",
        "#####.....",
        "####......",
        ".###......",
    ),
    "shovel": (
        "....##....",
        "....##....",
        "..######..",
        "..######..",
        "..######..",
        "..######..",
        "..######..",
        "...####...",
        "....##....",
        "..........",
    ),
    "hoe": (
        "..........",
        "..#######.",
        "##########",
        "##########",
        "#########.",
        "####......",
        "###.......",
        "###.......",
        "##........",
        "#.........",
    ),
    "knife": (
        ".......##.",
        "......###.",
        ".....####.",
        "....####..",
        "...####...",
        "..####....",
        "..###.....",
        ".##.......",
        "##........",
        "#.........",
    ),
}


def paint_mold(palette: Palette, cavity: tuple[str, ...]) -> Image.Image:
    """Slab with a recess: shadow under its top/left lip, light on the far lip."""
    img = paint(palette, SLAB)
    px = img.load()
    inside = {(x + 3, y + 3) for y, row in enumerate(cavity) for x, ch in enumerate(row) if ch == "#"}
    for x, y in inside:
        lip = (x - 1, y) not in inside or (x, y - 1) not in inside
        px[x, y] = palette["X" if lip else "x"]
    for x, y in inside:
        for q in ((x + 1, y), (x, y + 1)):
            if q not in inside and px[q] == palette["b"]:
                px[q] = palette["a"]
    return img


MALACHITE_CHUNK = art(
    "................",
    ".....kkkk.......",
    "....k1122kkkk...",
    "...k112233443k..",
    "..k1122332434gk.",
    "..k1223321344gk.",
    ".k122332124343gk",
    ".k223321123434fk",
    "k22332112234344k",
    "k2332112233g434k",
    "kg321122334gf4fk",
    "kfg112233ggffgek",
    ".kfgg23gffkfeek.",
    "..kkfggfkk.kkk..",
    "....kkkk........",
    "................",
)

# Loose fragments, stamped back to front for crushed_ore.
FRAG = {**MALACHITE, **{key: STONE[key] for key in "ston"}}
FRAG_GREEN_L = (".kkkk.", "k1223k", "k1233k", "k2344k", ".kkkk.")
FRAG_GREEN_S = (".kkk.", "k123k", "k234k", ".kkk.")
FRAG_GREEN_T = ("..kk..", ".k12k.", "k1233k", "k2344k", ".kkkk.")
FRAG_GREY_L = (".kkkk.", "ksttok", "kstonk", "ktonnk", ".kkkk.")
FRAG_GREY_S = (".kkk.", "kstok", "ktonk", ".kkk.")


def paint_crushed_ore() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    for frag, x, y in (
        (FRAG_GREEN_T, 5, 1),
        (FRAG_GREY_L, 0, 4),
        (FRAG_GREEN_L, 10, 5),
        (FRAG_GREY_S, 6, 6),
        (FRAG_GREEN_L, 3, 10),
        (FRAG_GREY_L, 9, 10),
        (FRAG_GREEN_S, 0, 9),
    ):
        stamp(img, FRAG, frag, x, y)
    return img


ORE_CONCENTRATE = art(
    "................",
    "................",
    "................",
    "................",
    ".......kk.......",
    ".....kk23kk.....",
    "....k231343k....",
    "...k23234334k...",
    "..k2313343443k..",
    "..k3233434354k..",
    ".k231343433454k.",
    "k23334313443545k",
    "k33431434354455k",
    "k44345445453555k",
    ".kkkkkkkkkkkkkk.",
    "................",
)

SLAG = {
    "k": K,
    **pal(w=(206, 210, 216), _1=(122, 108, 104), _2=(86, 70, 64), _3=(58, 45, 41), _4=(38, 29, 27),
          _5=(24, 18, 18), c=(214, 104, 52), C=(150, 66, 36)),
}
SLAG_MAP = art(
    "................",
    "................",
    ".....kkkkkk.....",
    "...kk122233kkk..",
    "..k1ww2233c333k.",
    "..k1w22334C3344k",
    ".k12222344333w4k",
    ".k223c33443314k.",
    "k122CC334433344k",
    "k22333344553c45k",
    "k3233455544CC45k",
    "k333w3455444455k",
    ".k3313445c44555k",
    ".kk433344C5555k.",
    "...kkkkkkkkkkk..",
    "................",
)

CRUDE_COPPER = {
    "k": K,
    **pal(a=(214, 142, 98), b=(174, 105, 66), c=(134, 76, 47), d=(94, 51, 33), x=(62, 44, 38)),
}
CRUDE_COPPER_MAP = art(
    "................",
    "................",
    ".....kkkkk......",
    "...kkaabbbkkkk..",
    "..kaaabbcbaabbk.",
    "..kaabbccaabbbck",
    ".kaabbxdcabbxcck",
    ".kabbccbbbbbccdk",
    "kaabbbbaabbccddk",
    "kabxbbaabbbbcdk.",
    "kabbbcabbxcbbcdk",
    "kbbbccbbbccbccdk",
    ".kbccdbbccxccdk.",
    ".kkcddkcccdddk..",
    "...kkk.kkkkkk...",
    "................",
)

# ---------------------------------------------------------------------------
# Items: tools
# ---------------------------------------------------------------------------

STONE_HAMMER = art(
    ".....kkkk.......",
    "...kkssstkk.....",
    "..ksssttgfok....",
    "..kssttgfeook...",
    "..ksttgfeoonok..",
    "..kttgfettoonok.",
    "...kgfeksttoonck",
    "....kekHktoonnck",
    "....kkHLMkoonnck",
    "....kHLMk.konnck",
    "...kHLMk...kkkk.",
    "..kHLMk.........",
    ".kHLMk..........",
    "kHLMk...........",
    "kLMk............",
    ".kk.............",
)

SIEVE = {**WOOD, **FIBER, "o": (52, 44, 24, 255), "y": (232, 216, 138, 255), "Y": (186, 166, 88, 255)}
SIEVE_MAP = art(
    "................",
    "....kkkkkkkk....",
    "..kkHHHHHHHLkk..",
    ".kHHDDDDDDDDLLk.",
    ".kHDyYyYyYyYDLk.",
    "kHDyoYoYoYoYyDMk",
    "kHDYyYyYyYyYyDMk",
    "kHDyoYoYoYoYyDMk",
    "kHDYyYyYyYyYyDMk",
    "kLHDyoYoYoYyDLMk",
    "kLLHDDDDDDDDLMMk",
    "kMLLHHHHHHHLLMDk",
    ".kMLLLLLLLLMMDk.",
    "..kkMMMMMMMDkk..",
    "....kkkkkkkk....",
    "................",
)

COPPER_PICKAXE_HEAD = art(
    "................",
    "................",
    "................",
    ".....kkkkkk.....",
    "...kkhhhlllkk...",
    "..khhhlkklllmk..",
    ".khhlllkklllmmk.",
    "khhlmmmllmmddmmk",
    "khlmkkkmmdkkkmdk",
    "khlk..kkkk..kmdk",
    "khk..........kdk",
    "khk..........kdk",
    ".k............k.",
    "................",
    "................",
    "................",
)

COPPER_AXE_HEAD = art(
    "................",
    "...kkk..........",
    "..khhlk.........",
    "..khhllk........",
    ".khhllllkkkkkk..",
    ".khhlllllllllmk.",
    ".khlllllllkklmk.",
    ".khllllmmmkkmmk.",
    ".khlllmmmmmmmdk.",
    ".khllmmmdddddk..",
    ".khllmmdkkkkk...",
    "..kllmdk........",
    "..klmmdk........",
    "...kkkk.........",
    "................",
    "................",
)

COPPER_SHOVEL_HEAD = art(
    "......kkkk......",
    "......khmk......",
    "......khmk......",
    "...kkkkhmkkkk...",
    "..khhhhhmllllk..",
    "..khlllhmllmmk..",
    "..khlllhmllmmk..",
    "..khlllhmllmmk..",
    "..khlllhmllmmk..",
    "..khlllhmlmmdk..",
    "...khllhmlmdk...",
    "...kllllllmdk...",
    "....klllmmdk....",
    ".....klmmdk.....",
    "......kkkk......",
    "................",
)

COPPER_HOE_HEAD = art(
    "................",
    "................",
    "....kkkkkkkkkk..",
    "..kkhhhhhhhlllk.",
    ".khhhllllllkklmk",
    "khhlllllllmkkmmk",
    "khlllmmmmmmmmmdk",
    "khllmmddddddddk.",
    "khllmdkkkkkkkk..",
    "khllmk..........",
    "khlmdk..........",
    "khlmk...........",
    "klmdk...........",
    "kmdk............",
    ".kk.............",
    "................",
)

COPPER_KNIFE_HEAD = art(
    ".............kk.",
    "...........kkhk.",
    "..........khhlk.",
    ".........khhlmk.",
    "........khhllmk.",
    ".......khhllmk..",
    "......khhllmdk..",
    ".....khhllmdk...",
    "....khhllmdk....",
    "....khllmdk.....",
    "....kklmdk......",
    "...khlkkk.......",
    "..khlmk.........",
    ".khlmk..........",
    ".klmk...........",
    "..kk............",
)

COPPER_PICKAXE = art(
    "....kkkkkk......",
    "...khhhhhhkkk...",
    "....kkllllhhgk..",
    "......kkmllgfek.",
    "........kkgfelhk",
    ".........kfemlhk",
    "........kHLkmllk",
    ".......kHLMkkmlk",
    "......kHLMk.kmlk",
    ".....kHLMk..kmlk",
    "....kHLMk...kmdk",
    "...kHLMk.....kdk",
    "..kHLMk.......k.",
    ".kHLMk..........",
    "kHLMk...........",
    "kkkk............",
)

COPPER_AXE = art(
    ".....kkkk....kk.",
    "....khhllk..kHLk",
    "...khhllmk.kHLMk",
    "..khhlllmkkgfMk.",
    ".khhlllllmgfMk..",
    ".khllllmmgfMk...",
    "khhlllmmkLMk....",
    "khlllmkHLMk.....",
    "khllmkHLMk......",
    "kllmkHLMk.......",
    ".kkkHLMk........",
    "..kHLMk.........",
    ".kHLMk..........",
    "kHLMk...........",
    "kLMk............",
    ".kk.............",
)

COPPER_SHOVEL = art(
    ".........kkkkkk.",
    "........khhhhllk",
    ".......khhlllhmk",
    "......khhlllhmmk",
    ".....khhlllhmmmk",
    ".....kkhllhmmmdk",
    "......kkghmmmmdk",
    "......kgfemmmdk.",
    ".....kHfekmmdk..",
    "....kHLMkkmdk...",
    "...kHLMk..kk....",
    "..kHLMk.........",
    ".kHLMk..........",
    "kHLMk...........",
    "kLMk............",
    ".kk.............",
)

COPPER_HOE = art(
    "................",
    "....kkkkkkkkkk..",
    "..kkhhhhhhhlgk..",
    ".khhhlllllmgfek.",
    ".khlmmmmmmgfeMk.",
    ".khlmkkkkkfeMk..",
    ".khmk...kHLMk...",
    ".klmk..kHLMk....",
    ".kmdk.kHLMk.....",
    "..kk.kHLMk......",
    "....kHLMk.......",
    "...kHLMk........",
    "..kHLMk.........",
    ".kHLMk..........",
    "kHLMk...........",
    "kkkk............",
)

COPPER_KNIFE = art(
    ".............kk.",
    "............khhk",
    "...........khhlk",
    "..........khhlmk",
    ".........khhllmk",
    "........khhllmk.",
    ".......khhllmdk.",
    "......khhllmdk..",
    ".....khhllmdk...",
    ".....kklmddk....",
    "....kgfkdkk.....",
    "...kHfek........",
    "..kHLMk.........",
    ".kHLMk..........",
    ".kLMk...........",
    "..kk............",
)

# ---------------------------------------------------------------------------
# Items: M0 leftovers that used to borrow vanilla sprites
# ---------------------------------------------------------------------------

FLINT_BLADE = art(
    ".............kk.",
    "...........kkhk.",
    "..........khhlk.",
    "........kkhhlmk.",
    ".......khhlhmk..",
    "......khllhmmk..",
    ".....khhllhmdk..",
    ".....kdllhmmk...",
    "....khhllhmdk...",
    "...khhllhmmk....",
    "...kdlllhmdk....",
    "..khhllhmmk.....",
    "..khlllhmdk.....",
    "..kdllhmdk......",
    "...kllmdk.......",
    "....kkkk........",
)

ROPE = {
    "k": K,
    **pal(a=(236, 220, 168), b=(206, 182, 124), c=(162, 136, 82), d=(96, 76, 42)),
}
ROPE_MAP = art(
    "................",
    ".....kkkkkk.....",
    "...kkaabaabkk...",
    "..kabaabaababk..",
    ".kaabddddddbabk.",
    ".kbadabaabadabk.",
    "kabdabkkkkbadbck",
    "kaadbk....kbdack",
    "kbadak....kadbck",
    "kabdabkkkkbadack",
    "kbacdbaabaabdbck",
    ".kabcddddddcack.",
    ".kcbaabcabcaabk.",
    "..kkcbaabcakabck",
    "....kkkkkkkkkabk",
    ".............kk.",
)

HIDE = {
    "k": K,
    **pal(h=(156, 104, 62), f=(126, 80, 46), F=(98, 60, 34), D=(74, 44, 26),
          p=(226, 184, 152), P=(196, 146, 116)),
}
SCRAPED = {
    "k": K,
    **pal(h=(252, 244, 222), f=(238, 224, 192), F=(220, 200, 162), D=(204, 180, 140),
          p=(206, 184, 146), P=(176, 150, 112)),
}
HIDE_MAP = art(
    "................",
    "..kkk......kkk..",
    ".kpppkkkkkkpppk.",
    ".kpfhppppppfFPk.",
    ".kkphhffffffPkk.",
    "...kphfffDfFPk..",
    "...kpfFffDffPk..",
    "...kpfFfffffPk..",
    "...kpffffFffPk..",
    "...kphffDFffPk..",
    "...kpfffDffFPk..",
    "..kpfhffffFfFPk.",
    ".kpffPPPPPPfFFPk",
    ".kpFPkkkkkkPFPk.",
    "..kkk......kkk..",
    "................",
)
SCRAPED_MAP = art(
    "................",
    "..kkk......kkk..",
    ".kpppkkkkkkpppk.",
    ".kpfhppppppffPk.",
    ".kkphhfffhffPkk.",
    "...kphffhfFfPk..",
    "...kpffhfFffPk..",
    "...kpfhfFffhPk..",
    "...kphfFffhfPk..",
    "...kpfFffhfFPk..",
    "...kpFffhfFfPk..",
    "..kpffffffffFPk.",
    ".kpffPPPPPPffFPk",
    ".kpFPkkkkkkPFPk.",
    "..kkk......kkk..",
    "................",
)

GRASS = {
    "k": K,
    **pal(a=(248, 226, 130), g=(222, 188, 84), e=(182, 142, 54), d=(132, 98, 36),
          r=(172, 128, 82), R=(112, 76, 44)),
}
GRASS_BUNDLE = art(
    "....k..k..k..k..",
    "..kkakkakkakkakk",
    ".kakgakgakgekgek",
    ".kgakgagagegkek.",
    "..kgagagegegek..",
    "...kgagagegek...",
    "...kgagagegek...",
    "....kgagegek....",
    "....krrrrrRk....",
    "....kRRRRRRk....",
    "....kagagedk....",
    "...kagagegedk...",
    "...kagagegedk...",
    "..kagakgegkedk..",
    "..kgk.kgek.kdk..",
    "...k...kk...k...",
)

FIRE_DRILL = {**WOOD, "y": (240, 224, 170, 255), "Y": (196, 172, 110, 255),
              "c": (44, 32, 26, 255), "C": (24, 18, 16, 255), "o": (255, 140, 40, 255)}
FIRE_DRILL_MAP = art(
    "......kkkk......",
    "......kHLk......",
    "...kkkkHMkkkk...",
    ".kkHHHkHMkLLLkk.",
    "kHHLkkkHMkkkLLMk",
    "kHLk..kHMk..kLMk",
    "kLk...kHMk...kMk",
    "kLk...kyYk...kMk",
    "kykkkkkYykkkkkyk",
    "kyyyyyyyYyyyyyyk",
    ".kkkkkkYykkkkkk.",
    "......kHMk......",
    "......kHMk......",
    "......kLMk......",
    "......kcCk......",
    ".......kk.......",
)

# ---------------------------------------------------------------------------
# Blocks: firewood and charcoal
# ---------------------------------------------------------------------------

# k is a cold gap; j and J are the gaps that glow once the stack is lit.
STACK = {**SPLIT_WOOD, "k": (30, 20, 13, 255), "j": (30, 20, 13, 255), "J": (40, 27, 17, 255)}
STACK_LIT = pal(a=(92, 78, 68), p=(66, 55, 49), q=(50, 41, 37), r=(37, 30, 27),
                b=(48, 39, 35), B=(34, 27, 25), D=(24, 19, 18),
                k=(120, 30, 10), j=(236, 104, 24), J=(255, 196, 72))

FIREWOOD_STACK_SIDE = art(
    "aaaaaapaaaaarkbb",
    "ppqpppppqqpprkbB",
    "qpppqqqpppqqrkBB",
    "BBqqqBBBqqrBBkBD",
    "kkBBBkjkBBBkkJkk",
    "bbkkkjJkkkkkbbbb",
    "bBbbbbbBbbbbbBbb",
    "BbBBbbBBBDBbbBBB",
    "DBBDBBBDDBBBBDBD",
    "kDDkkDDkkkDDkkkj",
    "jkkaaakkJjkkaaak",
    "aaaapppaaaaapppa",
    "ppqpppqqpppqppqp",
    "qqpqqqpppqqqrqqq",
    "rBBrrqqrrBBBBrrB",
    "BkjBBBkkkkjkkBBk",
)

# Billet ends: bark on the round side, growth rings as arcs around the pith (r).
BILLET_ENDS = (
    (0, 0, ("..bbbbb..", ".bpppppB.", "bppqqqppB", "bpqpppqpB", "bpqprpqpB")),  # half-round, bark up
    (10, 0, ("bpqppr", "bpqppp", "Bppqpp", ".Bppqq", "..Bppp", "...BBB")),  # quarter
    (0, 6, ("bbb...", "aapB..", "qqppB.", "apqppB", "appqpB", "rppqpB")),  # quarter
    (6, 5, (".bbb.", "bpqpB", "bqrqB", "BpqpB", ".BBB.")),  # small round
    (12, 6, (".bb.", "bppB", "bqrB", "BppB", ".BB.")),  # branch
    (7, 11, ("baaaaaaaB", "bpqprpqpB", "bpqpppqpB", ".BpqqqpB.", "..BBBBB..")),  # half-round, bark down
    (0, 12, (".bbbbb.", "bppqppB", "BqqpqqB", ".BBBBB.")),  # slab
)
BILLET_GAPS = art(
    "jjkkkkkkkJkkkkkk",
    "kkkkkkkkkjkkkkkk",
    "kkkkkkkkkkkkkkkk",
    "kkkkkkkkkjkkkkkk",
    "kkkkkkkkkJjkkkkk",
    "kjJjkkkkkkkjjkkk",
    "kkkkJjkkkkkjkkkJ",
    "kkkkjkkkkkkJkkkk",
    "kkkkkkkkkkkjkkkk",
    "kkkkkkjkkkkkkkkk",
    "kkkkkkjJjjkkjkkj",
    "kkkkkkjkkkkkkkkk",
    "Jkkkkkkkkkkkkkkk",
    "kkkkkkkkkkkkkkkk",
    "kkkkkkkjkkkkkkkJ",
    "jkkkkkJjjkkkkkjj",
)


def paint_billet_ends(palette: Palette) -> Image.Image:
    img = paint(palette, BILLET_GAPS)
    for x, y, lines in BILLET_ENDS:
        stamp(img, palette, lines, x, y)
    return img


CHARCOAL = pal(_1=(98, 103, 118), _2=(64, 66, 77), _3=(48, 48, 57), _4=(31, 30, 35), _0=(13, 12, 14))
COAL_LUMPS = {
    "A": (".1223.", "122334", "123344", "233344", ".3444."),
    "B": (".122.", "12233", "23344", ".344."),
    "C": ("..1223.", "1222334", "2233344", ".33444."),
    "D": ("122.", "1233", "2334", ".34."),
}


def paint_charcoal() -> Image.Image:
    img = Image.new("RGBA", (16, 16), CHARCOAL["0"])
    for lump, x, y in (
        ("C", 0, 0), ("D", 8, 0), ("B", 12, 1),
        ("B", 2, 5), ("A", 7, 4), ("D", 13, 6),
        ("A", 0, 10), ("C", 6, 10), ("D", 13, 11),
        ("D", 5, 14), ("B", 10, 14),
    ):
        stamp(img, CHARCOAL, COAL_LUMPS[lump], x, y)
    return img


# ---------------------------------------------------------------------------
# Blocks: kiln (stones bedded in dried clay)
# ---------------------------------------------------------------------------

KILN = pal(_1=(204, 174, 132), _2=(184, 152, 110), _3=(160, 128, 90), _4=(118, 90, 60),
           s=(188, 186, 180), t=(156, 154, 148), o=(126, 124, 119), n=(94, 92, 88),
           K=(22, 16, 14), J=(38, 28, 23), I=(60, 45, 35))
KILN_CLAY = art(
    "2212222322221222",
    "2222322212222232",
    "3221222222322122",
    "2222223221222222",
    "2122222222223221",
    "2232212222122222",
    "2222222322222232",
    "1222322222212222",
    "2222221222322221",
    "2322222232222222",
    "2221222222221223",
    "2222223212222222",
    "3212222222322212",
    "2222122322222222",
    "2322222221222322",
    "2221222222232222",
)
KILN_STONES = {
    "A": (".sstt.", "ssttoo", "sttoon", ".oonn."),
    "B": (".stt.", "sttoo", "stoon", ".onn."),
    "C": ("..sstt.", "sstttoo", "stttoon", "sttooon", ".ooonn."),
    "D": ("sst.", "stoo", ".onn"),
}


def kiln_wall(stones: tuple[tuple[str, int, int], ...]) -> Image.Image:
    img = paint(KILN, KILN_CLAY)
    for name, x, y in stones:
        shadow = tuple("".join("4" if ch != "." else "." for ch in row) for row in KILN_STONES[name])
        stamp(img, KILN, shadow, x + 1, y + 1)
    for name, x, y in stones:
        stamp(img, KILN, KILN_STONES[name], x, y)
    return img


KILN_SIDE_STONES = (
    ("C", 1, 0), ("B", 10, 0), ("A", 13, 5), ("C", 5, 6),
    ("B", 0, 11), ("A", 7, 12), ("D", 14, 11),
)
KILN_TOP_STONES = (
    ("A", 0, 0), ("B", 8, 0), ("D", 14, 3), ("D", 0, 6), ("B", 11, 7),
    ("A", 1, 11), ("D", 8, 12), ("B", 12, 12),
)
KILN_FLUE = art(
    "................",
    "................",
    "................",
    "................",
    "......1111......",
    ".....1IIII2.....",
    "....1IKKKKI4....",
    "....1IKKKKJ4....",
    "....2IKKKKJ4....",
    "....2IKKKJJ4....",
    ".....2JJJJ4.....",
    "......4444......",
    "................",
    "................",
    "................",
    "................",
)
KILN_ARCH = art(
    "................",
    "................",
    "................",
    "....44444444....",
    "...4sst4sto44...",
    "..4sttonttoo44..",
    "..stt444444on4..",
    ".4sto4KKKK4ton4.",
    ".4444KKKKKK444..",
    ".sst4KKKKKK4sto.",
    ".sto4KKKKKK4ton.",
    ".4444KKKKKK4444.",
    ".sst4KKKKKK4sto.",
    ".tto4JKKKKJ4too.",
    ".oon4JJKJJJ4onn.",
    ".4444IIJIIJ4444.",
)
FIRE = pal(r=(140, 36, 14), R=(196, 62, 18), o=(240, 112, 26), O=(255, 156, 44), y=(255, 204, 84),
           Y=(255, 240, 160), c=(52, 26, 18), g=(196, 120, 66), G=(226, 150, 88))
KILN_FIRE = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....RRRRRR.....",
    "....goRooRog....",
    "....ooOOoOoo....",
    "....oOOyOOOo....",
    "....oOyyyOOo....",
    "....GOyYyyOG....",
    "....GyYYYyOG....",
    "....GyYYYYyG....",
    "....GOyYYyOG....",
    "....gcrcOcrg....",
)

# ---------------------------------------------------------------------------
# Blocks: crucible furnace (own brick bond: mixed stretchers and headers)
# ---------------------------------------------------------------------------

BRICK_TONES = {
    # name: (top edge, face, bottom edge)
    "red": ((206, 104, 72, 255), (176, 78, 54, 255), (138, 56, 40, 255)),
    "dark": ((172, 80, 60, 255), (142, 60, 46, 255), (108, 44, 34, 255)),
    "warm": ((222, 128, 84, 255), (194, 98, 62, 255), (152, 70, 46, 255)),
}
MORTAR = (92, 72, 60, 255)
MORTAR_DARK = (72, 55, 46, 255)
# Each course: first x, then (length, tone) with one mortar pixel after each brick.
FURNACE_COURSES = (
    (0, ((6, "red"), (3, "dark"), (4, "warm"))),
    (13, ((5, "warm"), (5, "red"), (3, "dark"))),
    (2, ((3, "red"), (6, "dark"), (4, "red"))),
    (12, ((4, "dark"), (3, "warm"), (6, "red"))),
)
BRICK_CHIPS = ((3, 1, "lo"), (8, 5, "lo"), (6, 9, "hi"), (10, 13, "lo"), (14, 2, "lo"), (1, 6, "hi"), (12, 10, "hi"), (4, 14, "lo"))


def paint_bricks() -> Image.Image:
    img = Image.new("RGBA", (16, 16), MORTAR)
    px = img.load()
    for row, (x0, bricks) in enumerate(FURNACE_COURSES):
        y = row * 4
        x = x0
        for length, tone in bricks:
            hi, face, lo = BRICK_TONES[tone]
            for i in range(length):
                px[(x + i) % 16, y] = hi if i < length - 1 else face
                px[(x + i) % 16, y + 1] = face if i else hi
                px[(x + i) % 16, y + 2] = lo if i else face
            x += length + 1
        for i in range(16):
            px[i, y + 3] = MORTAR_DARK
    tones = {t[1]: t for t in BRICK_TONES.values()}
    for x, y, kind in BRICK_CHIPS:
        tone = tones.get(px[x, y])
        if tone:
            px[x, y] = tone[2] if kind == "lo" else tone[0]
    return img


FURNACE = pal(a=(236, 176, 122), b=(210, 146, 96), c=(178, 114, 72), d=(130, 78, 50), e=(86, 50, 34),
              K=(20, 14, 13), J=(36, 25, 22), I=(58, 38, 31), z=(54, 36, 30),
              w=(238, 220, 184), v=(208, 186, 146), u=(166, 142, 104))
FIREBOX = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "..zzzzzzzzzzzz..",
    "..aaaaaabbbbbc..",
    "..bbbbcbbbbccd..",
    "..zdddddddddez..",
    "...zKKKKKKKKz...",
    "...zKKKKKKKKz...",
    "...zKKKKKKKKz...",
    "...zJKKKKKKJz...",
    "...zJJIJJIJJz...",
    "..zzddccccddzz..",
)
FIREBOX_LIT = art(
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "...ggGGGGGGgg...",
    "...goRoOoRoog...",
    "...goOOyOOOog...",
    "...GOyyYyyOOG...",
    "...GOyYYYyyOG...",
    "...GcOrcYcrcG...",
    "....gGGGGGGg....",
)

LID = art(
    "................",
    ".....zzzzzz.....",
    "...zzaaaaaazz...",
    "..zaaaabbbbbcz..",
    "..zaabbbbbbbcz..",
    ".zaabbddddbbccz.",
    ".zaabdaabcebccz.",
    ".zabbdabbcebccz.",
    ".zabbdbbccebccz.",
    ".zabbdcccdebcdz.",
    ".zbbbbeeeecccdz.",
    "..zbbbbccccddz..",
    "..zcbccccccddz..",
    "...zzccddddzz...",
    ".....zzzzzz.....",
    "................",
)
MOUTH = art(
    "................",
    ".....zzzzzz.....",
    "...zzwwwwwwzz...",
    "..zwwvKKKKvvvz..",
    "..zwKKKKKKKKvz..",
    ".zwvKKKKKKKKvuz.",
    ".zwKKKKKKKKKKuz.",
    ".zwKKKKKKKKKKuz.",
    ".zwKKKKKKKKKJuz.",
    ".zvKKKKKKKKJJuz.",
    ".zvvKKKKKKJJuuz.",
    "..zvKKKKJJJIuz..",
    "..zvvuJJIIuuuz..",
    "...zzuuuuuuzz...",
    ".....zzzzzz.....",
    "................",
)
MELT = art(
    "................",
    "................",
    ".....GGGGGG.....",
    "...GGRooooRGG...",
    "...GRooOOOooG...",
    "..GRoOOyyOOoRG..",
    "..GoOOyYYyOOoG..",
    "..GoOyYYYyyOoG..",
    "..GoOyYYyyOOoG..",
    "..GoOOyyyOOooG..",
    "..GRoOOOOOooRG..",
    "...GRoooOooRG...",
    "...GGRooooRGG...",
    ".....GGGGGG.....",
    "................",
    "................",
)

# ---------------------------------------------------------------------------
# Blocks: bellows
# ---------------------------------------------------------------------------

BOARD = pal(a=(186, 152, 108), b=(160, 126, 86), c=(136, 104, 68), d=(108, 80, 50), e=(70, 50, 32),
            n=(66, 64, 66), N=(148, 146, 146))
BELLOWS_BOARD = art(
    "aaabaaaaabaaaaab",
    "bbbbbcbbbbbbcbbb",
    "bNbbbbbcccbbbbbb",
    "bncbbbcdddcbbcbb",
    "bbbccbbcccbbbbbc",
    "cbbbbbbbbbbccbbb",
    "bccbbbccbbbbbbcc",
    "eeedeeeeeedeeeee",
    "aabaaaaabaaaabaa",
    "bbbbcccbbbbbbbbb",
    "ccbbbbbbbcbbbbNb",
    "bbbbbbbbbbcccbnc",
    "bbcccbbbbbbbbbbb",
    "bbbbbbccccbbccbb",
    "cbbcbbbbbbbcbbbc",
    "eeeeeedeeeeeeede",
)

LEATHER = pal(a=(190, 126, 78), b=(158, 98, 58), c=(126, 74, 42), d=(90, 50, 29), e=(52, 28, 18))
# Folds start at rows 2, 5, 8, 11, 14 so the 6px bag side shows two whole folds.
BELLOWS_BAG = art(
    "cbbbccbbbbcbbbbc",
    "eeedeeeeedeeeeee",
    "aaabaaaaaabaaaab",
    "cbbcbbbcbbbbcbbb",
    "eeeeedeeeeeedeee",
    "abaaaaabaaaaaaba",
    "bbbcbbbbbcbbbcbb",
    "edeeeeeedeeeeeed",
    "aaaabaaaaaabaaaa",
    "bcbbbbcbbbbbbcbb",
    "eeeedeeeeedeeeee",
    "aabaaaaabaaaaaab",
    "bbbbcbbbbbcbbbbc",
    "deeeeeedeeeeedee",
    "aaaaabaaaabaaaaa",
    "bbcbbbbbbbbbcbbb",
)

NOZZLE = pal(a=(150, 100, 78), b=(118, 74, 57), c=(92, 56, 44), d=(66, 40, 32), e=(42, 26, 22), K=(12, 9, 9))
# The model shows columns 6-9, rows 11-14 as the open end of the tube.
BELLOWS_NOZZLE = art(
    "dcbbabbbbbbccccd",
    "dcbabbbbcbbbccdd",
    "edccccccccccddde",
    "dcbbabbbbbbbcccd",
    "dcbabbbbbbcbccdd",
    "dcbabbcbbbbbccdd",
    "edccccccccccddde",
    "dcbbabbbbbbbcccd",
    "dcbabbbbbbcbccdd",
    "edccccccccccddde",
    "dcbbeeeeeeeecccd",
    "dcbeeaaaabeeccdd",
    "dcbeeaKKbceeccdd",
    "dcbeebKKcceeccdd",
    "edceebcccdeeddde",
    "dcbbeeeeeeeecccd",
)


# ---------------------------------------------------------------------------
# Blocks: malachite
# ---------------------------------------------------------------------------

HOST = {**MALACHITE, **pal(a=(154, 140, 121), b=(133, 119, 102), c=(112, 98, 83), d=(88, 75, 62))}
HOST_ROCK = art(
    "bbaabbbccbbbabbc",
    "baaabbccdcbbaabb",
    "bbabbbbcddcbbabb",
    "cbbbbabbccbbbbbc",
    "ccbbaaabbbbcbbcc",
    "bccbbaabbbccdbbc",
    "bbccbbbbbbbccbbb",
    "abbcbbbcbbabbbaa",
    "aabbbbccdcbaabba",
    "babbabbcccbbabbb",
    "bbbaaabbbbbbbbcb",
    "cbbbaabbabbbccdc",
    "dcbbbbbaaabbbccb",
    "ccbbbcbbabbbbbbb",
    "bbbbccdcbbbbabbb",
    "babbbccbbbcbbabb",
)
# Irregular, wavy-banded blobs; darker rim on the shaded side only.
PATCHES = {
    "speck": ("32.", ".34"),
    "small": (".33.", "3214", "4123", ".44."),
    "medium": (
        "..333..",
        ".322334",
        "3211234",
        "4332114",
        ".443324",
        "...444.",
    ),
    "large": (
        "...3333..",
        ".33222334",
        "322112234",
        "211331124",
        "322332114",
        "433221234",
        ".4433234.",
        "...4444..",
    ),
    "vein": (
        "33.......",
        "322333...",
        "431122333",
        ".44332124",
        "...444344",
    ),
}


def paint_ore(*patches: tuple[str, int, int]) -> Image.Image:
    img = paint(HOST, HOST_ROCK)
    for name, x, y in patches:
        stamp(img, HOST, PATCHES[name], x, y)
    return img


def paint_malachite_float() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (34, 42, 34, 255))
    grey = {"hi": (186, 184, 170, 255), "lt": (152, 152, 138, 255), "md": (118, 120, 106, 255),
            "dk": (86, 90, 78, 255), "edge": (52, 58, 48, 255)}
    stained = {"hi": (164, 206, 164, 255), "lt": (112, 172, 126, 255), "md": (78, 134, 94, 255),
               "dk": (52, 98, 68, 255), "edge": (30, 62, 44, 255)}
    green = {"hi": (158, 236, 176, 255), "lt": (76, 196, 124, 255), "md": (32, 146, 88, 255),
             "dk": (16, 98, 62, 255), "edge": (10, 62, 42, 255)}
    shaded_ellipse(img, 4.0, 3.6, 5.4, 4.5, stained)
    shaded_ellipse(img, 11.8, 3.6, 5.1, 4.7, grey)
    shaded_ellipse(img, 3.4, 11.8, 5.0, 5.2, grey)
    shaded_ellipse(img, 12.2, 12.0, 5.3, 4.9, stained)
    shaded_ellipse(img, 8.0, 8.0, 4.4, 4.0, green)
    return img


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def build_items() -> dict[str, Image.Image]:
    items = {
        "firewood": paint(SPLIT_WOOD, FIREWOOD),
        "tempered_clay": paint(RAW_CLAY, TEMPERED_CLAY),
        "raw_crucible": paint(RAW_CLAY, CRUCIBLE),
        "crucible": paint(STONEWARE, CRUCIBLE),
        "mold_blank": paint(RAW_CLAY, SLAB),
    }
    for shape, cavity in CAVITIES.items():
        items[f"raw_{shape}_mold"] = paint_mold(RAW_CLAY, cavity)
    for shape, cavity in CAVITIES.items():
        items[f"{shape}_mold"] = paint_mold(FIRED_CLAY, cavity)
    items |= {
        "malachite_chunk": paint(MALACHITE, MALACHITE_CHUNK),
        "crushed_ore": paint_crushed_ore(),
        "ore_concentrate": paint(MALACHITE, ORE_CONCENTRATE),
        "slag": paint(SLAG, SLAG_MAP),
        "crude_copper": paint(CRUDE_COPPER, CRUDE_COPPER_MAP),
        "stone_hammer": paint(HAMMER, STONE_HAMMER),
        "sieve": paint(SIEVE, SIEVE_MAP),
        "copper_pickaxe_head": paint(COPPER, COPPER_PICKAXE_HEAD),
        "copper_axe_head": paint(COPPER, COPPER_AXE_HEAD),
        "copper_shovel_head": paint(COPPER, COPPER_SHOVEL_HEAD),
        "copper_hoe_head": paint(COPPER, COPPER_HOE_HEAD),
        "copper_knife_head": paint(COPPER, COPPER_KNIFE_HEAD),
        "copper_pickaxe": paint(COPPER_TOOL, COPPER_PICKAXE),
        "copper_axe": paint(COPPER_TOOL, COPPER_AXE),
        "copper_shovel": paint(COPPER_TOOL, COPPER_SHOVEL),
        "copper_hoe": paint(COPPER_TOOL, COPPER_HOE),
        "copper_knife": paint(COPPER_TOOL, COPPER_KNIFE),
        "flint_blade": paint(FLINT, FLINT_BLADE),
        "rope": paint(ROPE, ROPE_MAP),
        "hide": paint(HIDE, HIDE_MAP),
        "scraped_hide": paint(SCRAPED, SCRAPED_MAP),
        "grass_bundle": paint(GRASS, GRASS_BUNDLE),
        "fire_drill": paint(FIRE_DRILL, FIRE_DRILL_MAP),
    }
    return items


def build_blocks() -> dict[str, Image.Image]:
    kiln_side = kiln_wall(KILN_SIDE_STONES)
    kiln_front = over(kiln_side, KILN, KILN_ARCH)
    bricks = paint_bricks()
    furnace_front = over(bricks, FURNACE, FIREBOX)
    furnace_open = over(bricks, FURNACE, MOUTH)
    return {
        "firewood_stack_side": paint(STACK, FIREWOOD_STACK_SIDE),
        "firewood_stack_end": paint_billet_ends(STACK),
        "firewood_stack_side_lit": paint(STACK_LIT, FIREWOOD_STACK_SIDE),
        "firewood_stack_end_lit": paint_billet_ends(STACK_LIT),
        "charcoal_heap": paint_charcoal(),
        "kiln_side": kiln_side,
        "kiln_top": over(kiln_wall(KILN_TOP_STONES), KILN, KILN_FLUE),
        "kiln_front": kiln_front,
        "kiln_front_lit": over(kiln_front, FIRE, KILN_FIRE),
        "crucible_furnace_side": bricks,
        "crucible_furnace_front": furnace_front,
        "crucible_furnace_front_lit": over(furnace_front, FIRE, FIREBOX_LIT),
        "crucible_furnace_top": over(bricks, FURNACE, LID),
        "crucible_furnace_top_open": furnace_open,
        "crucible_furnace_top_open_hot": over(furnace_open, FIRE, MELT),
        "bellows_board": paint(BOARD, BELLOWS_BOARD),
        "bellows_bag": paint(LEATHER, BELLOWS_BAG),
        "bellows_nozzle": paint(NOZZLE, BELLOWS_NOZZLE),
        "malachite_ore_poor": paint_ore(("small", 3, 3), ("small", 10, 9), ("speck", 12, 2), ("speck", 5, 13)),
        "malachite_ore_medium": paint_ore(
            ("medium", 1, 1), ("medium", 8, 8), ("small", 11, 1), ("small", 2, 10), ("speck", 13, 6), ("speck", 6, 14),
        ),
        "malachite_ore_rich": paint_ore(
            ("large", 0, 0), ("large", 6, 8), ("vein", 9, 2), ("medium", 15, 9), ("small", 11, 14), ("speck", 13, 7),
        ),
        "malachite_float": paint_malachite_float(),
    }


def atlas(named: list[tuple[str, Image.Image]], cols: int = 8, scale: int = 12) -> Image.Image:
    tile, pad, label_h = 16 * scale, 12, 18
    rows_n = (len(named) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * (tile + pad) + pad, rows_n * (tile + label_h + pad) + pad), (36, 34, 32, 255))
    draw = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype(r"C:\Windows\Fonts\consola.ttf", 11)
    except OSError:
        font = ImageFont.load_default()
    checker = Image.new("RGBA", (16, 16), (92, 92, 92, 255))
    for y in range(16):
        for x in range(16):
            if (x + y) % 2:
                checker.putpixel((x, y), (76, 76, 76, 255))
    checker = checker.resize((tile, tile), Image.Resampling.NEAREST)
    for i, (name, img) in enumerate(named):
        x = pad + i % cols * (tile + pad)
        y = pad + i // cols * (tile + label_h + pad)
        sheet.alpha_composite(checker, (x, y))
        sheet.alpha_composite(img.resize((tile, tile), Image.Resampling.NEAREST), (x, y))
        draw.text((x, y + tile + 2), name, fill=(220, 214, 200, 255), font=font)
    return sheet


def main() -> None:
    items, blocks = build_items(), build_blocks()
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((ITEM, items), (BLOCK, blocks)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
            print(f"wrote {(folder / f'{name}.png').relative_to(ROOT).as_posix()}")
    sheet: Path = PREVIEW / "atlas_m2.png"
    save(atlas(list(items.items()) + list(blocks.items())), sheet)
    print(f"{len(items)} items, {len(blocks)} blocks; atlas {sheet.relative_to(ROOT).as_posix()}")


if __name__ == "__main__":
    main()

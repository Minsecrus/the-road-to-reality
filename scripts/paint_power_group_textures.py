#!/usr/bin/env python3
"""Paint the 16x16 textures of the fluids module and the items of the power module.

Run:  python scripts/paint_power_group_textures.py
Writes every texture listed in scripts/texture_requests/fluids.md and the items of
power.md under src/main/resources/assets/trtr/textures/ and a labelled preview sheet
at scripts/_texture_inspect/atlas_power_group_2.png. The power machines are painted
by paint_upgrade_mech_textures.py, which shares the palettes and helpers below.

The block models carry no explicit UVs, so a box shows the pixels under its own
coordinates. Two layouts follow from that:
  * pipe arms show columns 6-9 when vertical and rows 6-9 when horizontal, so
    pipes are painted as a cross of two cylinders;
  * a jar or tank shows its rim at the same pixels as the top of its wall.
"""

from __future__ import annotations

import math
import random
from collections.abc import Callable

from PIL import Image

from paint_m2_textures import (
    FIRED_CLAY, LEATHER, ORE_CONCENTRATE, RAW_CLAY, ROPE, SPLIT_WOOD,
    Palette, art, atlas, over, paint_bricks, pal, stamp,
)
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, STONE, WOOD, paint, save

RGBA = tuple[int, int, int, int]


# ---------------------------------------------------------------------------
# Palettes
# ---------------------------------------------------------------------------

def mix(p: RGBA, q: RGBA, t: float) -> RGBA:
    return (*(round(a + (b - a) * t) for a, b in zip(p[:3], q[:3])), 255)


# Wood ramps all use a..f: top edge, face, streak, shade, deep shade, gap.
OAK = {
    "a": mix(SPLIT_WOOD["p"], SPLIT_WOOD["q"], 0.25),
    "b": mix(SPLIT_WOOD["q"], SPLIT_WOOD["r"], 0.15),
    "c": mix(SPLIT_WOOD["q"], SPLIT_WOOD["r"], 0.6),
    "d": SPLIT_WOOD["b"],
    "e": SPLIT_WOOD["B"],
    "f": SPLIT_WOOD["D"],
}
PALE_OAK = {"a": SPLIT_WOOD["a"], "b": SPLIT_WOOD["p"], "c": mix(SPLIT_WOOD["p"], SPLIT_WOOD["q"], 0.55),
            "d": SPLIT_WOOD["q"], "e": SPLIT_WOOD["r"], "f": SPLIT_WOOD["B"]}
DARK_OAK = pal(a=(134, 95, 58), b=(110, 76, 46), c=(92, 62, 37), d=(72, 47, 29), e=(50, 33, 21), f=(34, 23, 16))
WET_OAK = pal(a=(136, 108, 72), b=(110, 85, 56), c=(92, 70, 46), d=(72, 54, 37), e=(50, 38, 28), f=(32, 26, 21))
LYE_WOOD = pal(a=(202, 190, 166), b=(178, 166, 142), c=(156, 145, 124), d=(128, 119, 103), e=(98, 90, 78), f=(66, 60, 53))

IRON = pal(H=(158, 160, 166), L=(118, 120, 127), M=(88, 90, 97), D=(62, 63, 69), J=(38, 38, 43))
CAST_IRON = pal(H=(116, 118, 124), L=(82, 84, 90), M=(60, 61, 67), D=(42, 42, 47), J=(25, 25, 29))
LEAD = pal(H=(174, 184, 198), L=(146, 156, 172), M=(122, 132, 149), D=(97, 106, 123), J=(70, 77, 92))
BRASS = pal(B=(250, 224, 134), G=(216, 178, 80), g=(174, 134, 52), q=(118, 86, 32))
REDSTONE = pal(R=(232, 44, 26), r=(158, 20, 14), P=(255, 126, 104))
CLOTH = pal(_1=(246, 240, 222), _2=(228, 219, 196), _3=(204, 192, 165), _4=(168, 155, 128), _5=(122, 110, 88))

# Machine maps: oak a-f, iron H L M D J, stone s t o n z, rope y Y w W, water u v, hole K, wet stain x X.
MACHINE = {
    **OAK, **IRON,
    "s": STONE["s"], "t": STONE["t"], "o": STONE["o"], "n": STONE["n"], "z": STONE["c"],
    "y": ROPE["a"], "Y": ROPE["b"], "w": ROPE["c"], "W": ROPE["d"],
    "K": (28, 20, 15, 255), "x": WET_OAK["c"], "X": WET_OAK["d"],
    "u": (112, 164, 200, 255), "v": (58, 104, 148, 255),
}

# Clay bodies: a..e light to dark, s dark speck, w glint.
SALT_GLAZE = pal(a=(202, 180, 142), b=(178, 154, 117), c=(155, 131, 97), d=(124, 102, 74), e=(86, 69, 50),
                 s=(110, 80, 52), w=(228, 214, 184))
BROWN_GLAZE = pal(a=(196, 140, 94), b=(164, 110, 70), c=(134, 86, 54), d=(100, 62, 40), e=(64, 40, 28),
                  s=(88, 52, 34), w=(230, 186, 140))
GREY_WARE = pal(a=(192, 184, 172), b=(170, 161, 149), c=(150, 141, 130), d=(122, 114, 104), e=(86, 79, 72),
                s=(116, 100, 84), w=(214, 208, 198))
RED_WARE = {**{key: FIRED_CLAY[key] for key in "abcd"}, "e": FIRED_CLAY["x"], "s": (108, 58, 42, 255),
            "w": FIRED_CLAY["a"]}
ASH_GLAZE = pal(a=(168, 160, 92), b=(130, 122, 62), c=(102, 94, 46), d=(74, 66, 34), w=(226, 226, 176))


# ---------------------------------------------------------------------------
# Surface helpers
# ---------------------------------------------------------------------------

def per_pixel(fn: Callable[[int, int], RGBA]) -> Image.Image:
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = fn(x, y)
    return img


def planks(palette: Palette, width: int, seed: str, vertical: bool = False, shift: int = 0) -> Image.Image:
    """Boards of `width` px: lit top edge, streaked face, dark gap. Wraps at the tile edge."""
    rng = random.Random(seed)
    grid = [["b"] * 16 for _ in range(16)]
    for top in range(0, 16, width):
        rows = [r for r in range(top, top + width) if r < 16]
        for x in range(16):
            grid[rows[0]][x] = "b" if rng.random() < 0.16 else "a"
            grid[rows[-1]][x] = "e" if rng.random() < 0.15 else "f"
        for r in rows[1:-1]:
            for _ in range(2):
                x0, length = rng.randrange(16), rng.randint(2, 5)
                for x in range(x0, x0 + length):
                    grid[r][x % 16] = "c"
            if width > 4 and rng.random() < 0.6:
                x0 = rng.randrange(16)
                for x in range(x0, x0 + 3):
                    grid[r][x % 16] = "a"
    if vertical:
        return per_pixel(lambda x, y: palette[grid[(x + shift) % 16][y]])
    return per_pixel(lambda x, y: palette[grid[(y + shift) % 16][x]])


def ware(palette: Palette, seed: str, speck: float = 0.05, glint: float = 0.03, mottle: float = 0.3) -> Image.Image:
    """Fired clay: small two-pixel mottles, a few iron specks and glaze glints."""
    rng = random.Random(seed)
    grid = [["b"] * 16 for _ in range(16)]
    for _ in range(int(256 * mottle / 2)):
        x, y, tone = rng.randrange(16), rng.randrange(16), rng.choice("aacc")
        grid[y][x] = grid[y][(x + 1) % 16] = tone
    for key, share in (("s", speck), ("w", glint)):
        for _ in range(int(256 * share)):
            grid[rng.randrange(16)][rng.randrange(16)] = key
    return per_pixel(lambda x, y: palette[grid[y][x]])


def ramp(palette: Palette, keys: str) -> dict[RGBA, tuple[RGBA, RGBA]]:
    """Colour -> (one step lighter, one step darker) along keys, which run light to dark."""
    tones = [palette[key] for key in keys]
    return {tone: (tones[max(i - 1, 0)], tones[min(i + 1, len(tones) - 1)]) for i, tone in enumerate(tones)}


def step(img: Image.Image, palette: Palette, keys: str, where: Callable[[int, int], int]) -> Image.Image:
    """Shift pixels along the ramp: positive where() darkens by that many steps, negative lightens."""
    out, tones = img.copy(), ramp(palette, keys)
    px = out.load()
    for y in range(16):
        for x in range(16):
            n = where(x, y)
            for _ in range(abs(n)):
                if px[x, y] in tones:
                    px[x, y] = tones[px[x, y]][n > 0]
    return out


def dots(img: Image.Image, palette: Palette, spots: dict[str, tuple[tuple[int, int], ...]]) -> Image.Image:
    out = img.copy()
    px = out.load()
    for key, places in spots.items():
        for x, y in places:
            px[x, y] = palette[key]
    return out


RIVET = ("H.", "MJ")


def riveted(img: Image.Image, palette: Palette, spots: tuple[tuple[int, int], ...]) -> Image.Image:
    out = img.copy()
    for x, y in spots:
        stamp(out, palette, ("H", "J"), x, y)
    return out


# ---------------------------------------------------------------------------
# Power: shafts, cams, wheels
# ---------------------------------------------------------------------------


def polar(x: int, y: int) -> tuple[float, float, float, float]:
    dx, dy = x - 7.5, y - 7.5
    return dx, dy, math.hypot(dx, dy), math.atan2(dy, dx)


def lit(dx: float, dy: float, keys: str) -> str:
    """Pick from three keys by how far the pixel faces the top-left light."""
    lean = (dx + dy) / (math.hypot(dx, dy) or 1)
    return keys[0] if lean < -0.6 else keys[2] if lean > 0.6 else keys[1]


# ---------------------------------------------------------------------------
# Power: hand crank, whim, gearbox
# ---------------------------------------------------------------------------


# ---------------------------------------------------------------------------
# Power: trip hammer, stamp mill, millstone, saw
# ---------------------------------------------------------------------------


# ---------------------------------------------------------------------------
# Power: chain pump, winch
# ---------------------------------------------------------------------------


# ---------------------------------------------------------------------------
# Power: woodworking bench, barrel
# ---------------------------------------------------------------------------


# ---------------------------------------------------------------------------
# Power: items
# ---------------------------------------------------------------------------

WOODEN_GEAR = art(
    "......kkkk......",
    "..kk.kHHLk.kk...",
    ".kHLkkHLMkkHLk..",
    ".kLHHHHLLLLLMMk.",
    "..kHHLLLLLLLMk..",
    ".kkHLLMMMMLLMkk.",
    "kHHHLMkkkkHLLLMk",
    "kHLLLMk..kHLLMMk",
    "kLLLLMk..kHLMMMk",
    "kMMMLMkkkkHLMDDk",
    ".kkLLLHHHHLMDkk.",
    "..kLLLLLLMMMDk..",
    ".kHLMLLLLMMDMMk.",
    "..kMkkLLMkkMDk..",
    "...k.kMMDk.kk...",
    "......kkkk......",
)
WHEEL_PADDLE = art(
    "................",
    ".kkkkkkkkkkkkkk.",
    "kHHHHHLHHHHHHHLk",
    "kHLLLLLLMMLLLLMk",
    "kHLMMLLLLLLLLLMk",
    "kLLLLLLLLLMMMLMk",
    "kMDDMMDDDMMDDMDk",
    "kHHHLHHHHHLHHHLk",
    "kHLLLLLMMLLLLLMk",
    "kLMMLLLLLLLMMLMk",
    "kMMMMMMMMMMMMMDk",
    ".kkkkkHLLMkkkkk.",
    ".....kHkkMk.....",
    ".....kHLLMk.....",
    ".....kMMMDk.....",
    "......kkkk......",
)
BARREL_STAVE = art(
    "....kkk....kkk..",
    "...kHMk...kHMk..",
    "...kDDk...kDDk..",
    "..kHLMk..kHLMk..",
    "..kHLMk..kHLMk..",
    ".kHLLMk.kHLLMk..",
    ".kHLMk..kHLMk...",
    ".kHLMk..kHMLk...",
    ".kHMLk..kHLMk...",
    ".kHLMk..kHLMk...",
    ".kHLLMk.kHLLMk..",
    "..kLLMk..kLLMk..",
    "..kLLMk..kLLMk..",
    "...kDDk...kDDk..",
    "...kLMk...kLMk..",
    "....kkk....kkk..",
)
BARREL_HOOP = art(
    "................",
    "................",
    "....kkkkkkkk....",
    "..kkDDDMMDDDkk..",
    ".kDDJkkkkkkJDDk.",
    "kLJkk......kkJDk",
    "kHLk........kDDk",
    "kHLMk......kMDJk",
    "kHLLMkkkkkkMMDJk",
    "kLHLLLHkMMMMDDJk",
    ".kLHLLLHkMMMDJk.",
    "..kkHLLLMMMDkk..",
    "....kkkkkkkk....",
    "................",
    "................",
    "................",
)
BELT = {**LEATHER, "k": K, "y": ROPE["a"]}
DRIVE_BELT = art(
    "................",
    "....kkkkkkkk....",
    "..kkaaaabbbbkk..",
    ".kaadeeeeeedbbk.",
    "kaadeaaabbbedbbk",
    "kadeabeeeebcedbk",
    "kadeabeddebcedbk",
    "kaadeabbbccedbbk",
    "kbaaddeeeeddbbck",
    "kbbaaabkabbbbcck",
    "kbbbbykybbbbccdk",
    "kbbbbbykbbbbccdk",
    "kcbbbykybbbcccdk",
    ".kcbbbykbbcccdk.",
    "..kkcbbkbcccdk..",
    "....kkkkkkkkk...",
)


def paint_wheel_spoke() -> Image.Image:
    """Two squared bars, each with a pale narrow tenon at its upper end."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    palette = {**WOOD, "y": SPLIT_WOOD["a"], "Y": SPLIT_WOOD["p"]}
    for x, y in ((8, 0), (12, 5)):
        stamp(img, palette, (".kk",), x, y)
        for i in range(1, 3):
            stamp(img, palette, ("kyYk",), x - i + 1, y + i)
        stamp(img, palette, ("kkLMk",), x - 3, y + 3)
        for i in range(4, 9):
            stamp(img, palette, ("kHLMk",), x - i, y + i)
        stamp(img, palette, ("kLMk", ".kk."), x - 8, y + 9)
    return img


# ---------------------------------------------------------------------------
# Fluids: brickwork
# ---------------------------------------------------------------------------


def soot_over(img: Image.Image, amount: Callable[[int, int], float]) -> Image.Image:
    out = img.copy()
    px = out.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = mix(px[x, y], (30, 24, 23, 255), amount(x, y))
    return out


def paint_chimney() -> Image.Image:
    """Flue mouth is the ring 2-3 px in; soot fades down from the top and in from the bore."""
    rng = random.Random("chimney")
    down = (0.66, 0.66, 0.62, 0.58, 0.46, 0.4, 0.34, 0.3, 0.26, 0.24, 0.22, 0.2, 0.2, 0.22, 0.3, 0.4)

    def soot(x: int, y: int) -> float:
        middle = max(0.0, 0.16 - 0.04 * abs(x - 7.5))
        return min(0.75, down[y] + middle + rng.choice((0.0, 0.0, 0.08)))

    return soot_over(paint_bricks(), soot)


FLUE_PAL = {**IRON, **pal(_1=(240, 238, 232), _2=(208, 202, 194), _3=(168, 154, 146))}
FLUE_DOOR = art(
    "................",
    "................",
    "....2.12..1.....",
    "...3JJJJJJJJ2...",
    "..2JHLLLLLLLJ1..",
    "...JLMMMMMMDJ2..",
    "..HLMMDDDDMDJ...",
    "..DJLMDMMLMDJ1..",
    "...JLMDMMLMHLL..",
    "..1JLMDMMLMDDJ..",
    "..HLMMLLLLMDJ2..",
    "..DJLMMMMMMDJ1..",
    "..21MDDDDDDDJ12.",
    ".2112JJJJJJJ2112",
    "..12211212121123"[:16],
    "....2..3.2...2..",
)

# ---------------------------------------------------------------------------
# Fluids: items
# ---------------------------------------------------------------------------

CLOTH_K = {**CLOTH, "k": K}
FILTER_CLOTH = art(
    "................",
    "..kkkkkkkkkkkk..",
    ".k112112112113k.",
    ".k121221221223k.",
    ".k212112112123k.",
    ".k121221221213k.",
    ".k112112112443k.",
    ".k1212212241134k",
    ".k2121122411214k",
    ".k1212224112124k",
    ".k1121241121214k",
    ".k2224412112134k",
    ".k3444444444444k",
    ".k1212121212134k",
    ".k3333333333344k",
    "..kkkkkkkkkkkkk.",
)

# Shape of the crystals item; painted grey, with the other product forms, by paint_electric_group_textures.py.
CRYSTALS = art(
    "................",
    "................",
    ".......kk.......",
    "......kwck......",
    ".....kwwbck.....",
    ".....kwabck.kk..",
    "..kk.kwabckkwck.",
    ".kwckkwabckwabck",
    "kwwbckwabckwabck",
    "kwabckkbckwwabdk",
    "kwabkwwkckwabcdk",
    "kwakwwabckwabkkk",
    "kabkwaabbckbkwck",
    "kbckwabbccdkwbck",
    ".kdkabbccddkbcdk",
    "..kkkkkkkkkkkkk.",
)

ASH = {"k": K, **pal(_1=(226, 222, 214), _2=(200, 195, 186), _3=(174, 169, 160), _4=(146, 141, 133), _5=(114, 109, 103),
                    x=(38, 34, 34), X=(66, 60, 58))}
ASH_FLECKS = ((6, 7, "x"), (9, 9, "x"), (10, 9, "X"), (4, 10, "x"), (7, 12, "x"), (8, 12, "X"), (12, 11, "x"), (3, 12, "X"), (12, 13, "x"))

# Round belly and narrow neck of raw_jar; g/G/w is the ash slurry over damp clay.
JAR = {**RAW_CLAY, **pal(g=(196, 194, 188), G=(164, 161, 154), w=(224, 222, 216), q=(134, 130, 123))}
UNFIRED_GLAZED_JAR = art(
    "................",
    ".....kkkkkk.....",
    "....kwXXXXgk....",
    "....kwggggGk....",
    ".....kwgGqk.....",
    ".....kwgGqk.....",
    "...kkwwgggGkk...",
    "..kwwgggGggGqk..",
    ".kwwggwgggggGqk.",
    ".kwgggggggGgGqk.",
    ".kggGgggwggGGqk.",
    ".kgbggGgggGbGqk.",
    ".kabbgbbGgbbcdk.",
    "..kabbbbbbbccdk"[:15],
    "...kkbccccddkk..",
    ".....kkkkkk.....",
)


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def paint_listening_rod() -> Image.Image:
    """An iron rod laid corner to corner, with a turned wooden cup for the ear at its upper end."""
    img = Image.new("RGBA", (16, 16), CLEAR)
    px = img.load()
    for i in range(1, 11):
        x, y = i, 15 - i
        px[x, y] = IRON["L"]
        px[x, y - 1] = IRON["H"] if i < 10 else IRON["L"]
        px[x + 1, y] = IRON["J"]
    for y, row in enumerate(("..ab.", ".abbc", "abbcd", "bbcde", ".cde.")):
        for x, key in enumerate(row):
            if key != ".":
                px[10 + x, 1 + y] = OAK[key]
    return img


def build_fluids() -> dict[str, Image.Image]:
    """The other fluids blocks are painted by paint_upgrade_world_textures.py."""
    return {
        "chimney": paint_chimney(),
        "flue": over(paint_bricks(), FLUE_PAL, FLUE_DOOR),
    }


def build_items() -> dict[str, Image.Image]:
    ash = paint(ASH, ORE_CONCENTRATE)
    ash_px = ash.load()
    for x, y, key in ASH_FLECKS:
        ash_px[x, y] = ASH[key]
    return {
        "wooden_gear": paint(WOOD, WOODEN_GEAR),
        "wheel_spoke": paint_wheel_spoke(),
        "wheel_paddle": paint(WOOD, WHEEL_PADDLE),
        "barrel_stave": paint(WOOD, BARREL_STAVE),
        "barrel_hoop": paint({**IRON, "k": K}, BARREL_HOOP),
        "drive_belt": paint(BELT, DRIVE_BELT),
        "listening_rod": paint_listening_rod(),
        "filter_cloth": paint(CLOTH_K, FILTER_CLOTH),
        "hearth_ash": ash,
        "unfired_glazed_jar": paint(JAR, UNFIRED_GLAZED_JAR),
    }


def main() -> None:
    fluids, items = build_fluids(), build_items()
    for name, img in fluids.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    for folder, group in ((BLOCK, fluids), (ITEM, items)):
        for name, img in group.items():
            save(img, folder / f"{name}.png")
    sheet = PREVIEW / "atlas_power_group_2.png"
    save(atlas(list((fluids | items).items())), sheet)
    print(f"atlas {sheet.relative_to(ROOT).as_posix()}")
    print(f"{len(fluids)} blocks, {len(items)} items")


if __name__ == "__main__":
    main()

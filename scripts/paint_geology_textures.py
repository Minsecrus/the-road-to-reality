#!/usr/bin/env python3
"""Paint the TRTR geology 16x16 textures (scripts/texture_requests/geology.md).

Run:  PYTHONIOENCODING=utf-8 python scripts/paint_geology_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and preview
sheets at scripts/_texture_inspect/atlas_geology_*.png.

Rocks come from seeded periodic noise plus hand-placed detail, so every block
wraps at the 16px edge. Ore blocks are a host rock plus mineral stamps; the
three grades of an ore share host and stamps and differ only in how much of the
face the mineral covers (checked against GRADE_COVER). Light from the top left.
"""

from __future__ import annotations

import math
import random
import re

from PIL import Image, ImageDraw

from paint_m2_textures import art, atlas, pal, stamp
from paint_textures import BLOCK, CLEAR, ITEM, K, PREVIEW, ROOT, paint, save

RGB = tuple[int, int, int]
Grid = list[list[float]]
Shape = tuple[str, ...]


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def noise(seed: int, cx: int, cy: int) -> Grid:
    """Smooth value noise with cx by cy cells, periodic over the tile."""
    rng = random.Random(seed)
    knots = [[rng.random() for _ in range(cx)] for _ in range(cy)]

    def ease(t: float) -> float:
        return t * t * (3 - 2 * t)

    grid = []
    for y in range(16):
        v = y * cy / 16
        y0, ty = int(v), ease(v % 1)
        row = []
        for x in range(16):
            u = x * cx / 16
            x0, tx = int(u), ease(u % 1)
            top = knots[y0][x0] * (1 - tx) + knots[y0][(x0 + 1) % cx] * tx
            low = knots[(y0 + 1) % cy][x0] * (1 - tx) + knots[(y0 + 1) % cy][(x0 + 1) % cx] * tx
            row.append(top * (1 - ty) + low * ty)
        grid.append(row)
    return grid


def blend(*parts: tuple[float, Grid]) -> Grid:
    return [[sum(w * g[y][x] for w, g in parts) for x in range(16)] for y in range(16)]


def ranked(grid: Grid, *shades: tuple[RGB, float]) -> Image.Image:
    """Colour pixels by rank, low to high: each shade gets its share of the tile."""
    order = sorted((grid[y][x], y, x) for y in range(16) for x in range(16))
    total = sum(share for _, share in shades)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    edge, i = 0.0, 0
    for color, share in shades:
        edge += share * 256 / total
        while i < min(256, round(edge)):
            _, y, x = order[i]
            px[x, y] = (*color, 255)
            i += 1
    return img


def dots(img: Image.Image, color: RGB, *points: tuple[int, int]) -> None:
    px = img.load()
    for x, y in points:
        px[x % 16, y % 16] = (*color, 255)


def seams(starts: tuple[int, ...], skip: int, wave: float = 0.0, seed: int = 0) -> Grid:
    """Depth of each pixel below the nearest seam above it.

    Seam i leaves the tile on the right where seam i+skip enters on the left, so
    dipping layers wrap. wave adds a one-period ripple."""
    rng = random.Random(seed)
    n = len(starts)
    phase = [1.2 + rng.random() * 1.1 for _ in range(n)]  # nearly in step, so ripples stay parallel
    grid = [[99.0] * 16 for _ in range(16)]
    for i in range(-2 * n, 2 * n):
        a = starts[i % n] + 16 * (i // n)
        j = i + skip
        b = starts[j % n] + 16 * (j // n)
        for x in range(16):
            bend = wave * (math.sin(math.tau * x / 16 + phase[i % n]) - math.sin(phase[i % n]))
            at = round(a + (b - a) * x / 16 + bend)
            for y in range(max(at, 0), 16):
                grid[y][x] = min(grid[y][x], y - at)
    return grid


def cells(points: tuple[tuple[float, float], ...]) -> list[list[tuple[int, float, float, float, float]]]:
    """Periodic Voronoi: per pixel (cell id, distance, border distance, dx, dy)."""
    out = []
    for y in range(16):
        row = []
        for x in range(16):
            near = []
            for i, (cx, cy) in enumerate(points):
                dx = (x - cx + 8) % 16 - 8
                dy = (y - cy + 8) % 16 - 8
                near.append((math.hypot(dx, dy), i, dx, dy))
            near.sort()
            d, i, dx, dy = near[0]
            row.append((i, d, near[1][0] - d, dx, dy))
        out.append(row)
    return out


def spots(shape: Shape, x0: int, y0: int) -> set[tuple[int, int]]:
    return {((x0 + dx) % 16, (y0 + dy) % 16)
            for dy, line in enumerate(shape) for dx, ch in enumerate(line) if ch != "."}


def scatter(img: Image.Image, palette, shapes: list[Shape], seed: int, overlap: float = 0.0) -> set[tuple[int, int]]:
    """Stamp shapes in order, each at the best of many random spots (far from the rest)."""
    rng = random.Random(seed)
    taken: set[tuple[int, int]] = set()
    for shape in shapes:
        best, best_at = None, (0, 0)
        for _ in range(60):
            at = (rng.randrange(16), rng.randrange(16))
            here = spots(shape, *at)
            hit = len(here & taken) / len(here)
            gap = 9.0
            if taken:
                gap = min(math.hypot((ax - bx + 8) % 16 - 8, (ay - by + 8) % 16 - 8)
                          for ax, ay in here for bx, by in taken)
            score = gap - (40 * hit if hit > overlap else 6 * hit)
            if best is None or score > best:
                best, best_at = score, at
        stamp(img, palette, shape, *best_at)
        taken |= spots(shape, *best_at)
    return taken


# ---------------------------------------------------------------------------
# Rocks
# ---------------------------------------------------------------------------

def laminated(dark: RGB, low: RGB, mid: RGB, high: RGB, seed: int) -> Image.Image:
    """Fine flat bedding: thin parting lines that break off and pick up again."""
    grid = blend((1.0, noise(seed, 3, 16)), (0.35, noise(seed + 1, 8, 16)))
    img = ranked(grid, (low, 34), (mid, 46), (high, 20))
    px = img.load()
    for y, gaps in ((2, (5, 6, 13)), (5, (0, 1, 9, 10, 11)), (9, (3, 14, 15)), (12, (7, 8)), (15, (1, 2, 11, 12, 13))):
        for x in range(16):
            if x not in gaps:
                px[x, y] = (*dark, 255)
            if x not in gaps and (x + 1) % 16 not in gaps and px[x, (y + 1) % 16] == (*low, 255):
                px[x, (y + 1) % 16] = (*mid, 255)
    return img


def shale() -> Image.Image:
    return laminated((50, 51, 55), (72, 73, 77), (87, 88, 91), (106, 107, 109), 11)


def slate() -> Image.Image:
    """Blue-black sheets dipping to the right, each with a lit top edge."""
    depth = seams((0, 3, 7, 10, 13), 1)
    rough = noise(21, 4, 5)
    img = ranked(rough, ((44, 48, 59), 45), ((52, 57, 70), 55))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = depth[y][x]
            if d == 0:
                px[x, y] = (29, 32, 41, 255)
            elif d == 1:
                px[x, y] = (97, 106, 126, 255) if rough[y][x] > 0.62 else (70, 77, 93, 255)
    return img


def schist() -> Image.Image:
    """Silver-grey crinkled foliation sprinkled with mica glints."""
    depth = seams((1, 4, 8, 11, 14), 0, wave=1.7, seed=8)
    rough = noise(31, 8, 8)
    img = ranked(rough, ((128, 131, 134), 45), ((150, 153, 155), 55))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = depth[y][x]
            if d == 0:
                px[x, y] = (92, 95, 99, 255) if rough[y][x] < 0.7 else (112, 115, 118, 255)
            elif d == 1:
                px[x, y] = (178, 182, 185, 255)
    dots(img, (246, 249, 252), (2, 3), (9, 1), (13, 6), (5, 7), (0, 10), (10, 10), (7, 14), (14, 13))
    dots(img, (206, 210, 213), (3, 3), (10, 1), (14, 6), (6, 7), (11, 10), (8, 14))
    dots(img, (70, 66, 62), (6, 2), (1, 7), (10, 7), (4, 11), (13, 10), (12, 15))
    return img


def marble() -> Image.Image:
    img = ranked(noise(41, 3, 3), ((226, 227, 230), 22), ((238, 238, 239), 38), ((248, 248, 247), 40))
    veins = {"a": (146, 150, 160, 255), "b": (178, 182, 190, 255), "c": (208, 211, 217, 255)}
    stamp(img, veins, art(
        "..............cb",
        "c...............",
        "bbc.............",
        ".cbac...........",
        "...cbbc.....c...",
        ".....cab...cbc..",
        "......cbbc..cb..",
        "........cabc.cbc",
        "c.........cbacca",
        "bbc.........cbbc",
        ".cbac.........cb",
        "...cbbc.......c.",
        ".....cbac.....cc",
        "......c.bbbc....",
        "......cb..cabc..",
        ".......cc...cbac",
    ), 0, 0)
    return img


def quartzite() -> Image.Image:
    """Tight sugary grain, off-white to pale pink."""
    grid = blend((1.0, noise(51, 16, 16)), (0.7, noise(52, 8, 8)), (0.5, noise(53, 3, 3)))
    img = ranked(grid, ((186, 173, 171), 9), ((203, 191, 188), 25), ((217, 207, 203), 34), ((230, 223, 218), 24), ((246, 242, 238), 8))
    return img


LATHS: list[Shape] = [
    ("ab..", ".aab", "..bb"), ("aa", "ab", "bb"), ("aaab", ".bb."), ("..a", ".ab", "ab."), ("a.", "ab", ".b", ".b"),
    ("aab",), ("ab", "b."), (".a", "ab"), ("a", "b"), ("ab",), ("a", "a"), ("aa",),
]


def gabbro() -> Image.Image:
    img = ranked(blend((1, noise(61, 8, 8)), (0.6, noise(62, 16, 16))),
                 ((30, 34, 33), 25), ((44, 51, 48), 40), ((62, 72, 66), 35))
    feldspar = pal(a=(186, 190, 184), b=(138, 144, 140))
    scatter(img, feldspar, LATHS + LATHS[3:9], 63)
    dots(img, (222, 225, 218), (3, 2), (12, 7), (6, 11))
    return img


PEBBLES: list[Shape] = [
    ("..aab.", ".aabbc", "aabbbc", "abbbcc", ".bccc."),
    (".aabb.", "aabbbc", "abbbcc", ".cccc."),
    (".ab.", "aabc", "abbc", ".cc."),
    (".aab", "abbc", ".cc."),
    ("ab.", "abc", ".cc"),
    ("ab", "bc"),
]


def conglomerate() -> Image.Image:
    img = ranked(blend((1, noise(71, 16, 16)), (0.6, noise(72, 5, 5))),
                 ((128, 108, 80), 24), ((148, 128, 97), 46), ((168, 148, 114), 30))
    tones = {
        "grey": pal(a=(178, 178, 174), b=(148, 148, 146), c=(108, 108, 108)),
        "quartz": pal(a=(240, 236, 228), b=(214, 208, 198), c=(164, 156, 146)),
        "jasper": pal(a=(172, 106, 84), b=(140, 78, 62), c=(98, 54, 46)),
        "slate": pal(a=(120, 124, 132), b=(90, 94, 102), c=(60, 63, 70)),
        "olive": pal(a=(156, 156, 126), b=(126, 128, 100), c=(88, 90, 70)),
    }
    for tone, shape, x, y in (
        ("grey", 0, 1, 0), ("jasper", 2, 9, 0), ("quartz", 1, 11, 4), ("slate", 3, 4, 6), ("olive", 1, 14, 9),
        ("jasper", 1, 5, 10), ("grey", 2, 11, 11), ("quartz", 4, 1, 13), ("slate", 5, 9, 6), ("quartz", 5, 8, 15),
        ("slate", 4, 14, 0), ("grey", 5, 0, 7), ("olive", 5, 5, 15),
    ):
        lines = PEBBLES[shape]
        stamp(img, pal(s=(98, 80, 58)), ["".join("s" if ch != "." else "." for ch in row) for row in lines], x + 1, y + 1)
        stamp(img, tones[tone], lines, x, y)
    return img


def dolomite() -> Image.Image:
    """Buff-grey, fine and even, with tiny pores and a sugary sparkle."""
    grid = blend((1, noise(86, 5, 5)), (0.7, noise(82, 16, 16)))
    img = ranked(grid, ((162, 150, 128), 14), ((178, 166, 143), 36), ((192, 181, 158), 34), ((206, 196, 174), 16))
    dots(img, (232, 226, 208), (3, 1), (9, 3), (14, 5), (1, 8), (7, 9), (12, 12), (4, 14))
    for x, y in ((5, 4), (12, 1), (10, 7), (2, 11), (14, 14)):
        dots(img, (122, 110, 90), (x, y), (x + 1, y))
        dots(img, (214, 205, 184), (x, y + 1), (x + 1, y + 1))
    return img


Box = tuple[int, int, int, int, str]
SALT_BOXES: tuple[Box, ...] = (
    (9, 5, 6, 8, "a"), (15, 3, 6, 6, "c"), (3, 9, 6, 6, "b"), (11, 13, 7, 6, "b"), (5, 15, 6, 6, "a"), (5, 5, 4, 4, "b"),
    (15, 9, 4, 4, "a"), (2, 15, 3, 4, "c"), (11, 3, 4, 2, "c"), (9, 13, 2, 2, "c"), (2, 13, 1, 2, "a"),
)


def cubes(boxes: tuple[Box, ...], tones: dict[str, tuple[RGB, RGB, RGB, RGB]]) -> Image.Image:
    """Tight cubic crystals: (glint, light, body, shade) per tone."""
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for x0, y0, w, h, tone in boxes:
        glint, light, body, shade = tones[tone]
        for dy in range(h):
            for dx in range(w):
                color = body
                if dx == w - 1 or dy == h - 1:
                    color = shade
                elif dx == 0 or dy == 0 or dx + dy == 3:
                    color = light
                if dx == dy == 1 or (dx, dy) == (0, 0):
                    color = glint
                px[(x0 + dx) % 16, (y0 + dy) % 16] = (*color, 255)
    if img.getextrema()[3] != (255, 255):
        raise ValueError("crystal boxes leave a hole")
    return img


def rock_salt() -> Image.Image:
    img = cubes(SALT_BOXES, {
        "a": ((255, 255, 255), (250, 241, 239), (243, 226, 223), (228, 200, 198)),
        "b": ((255, 255, 255), (246, 231, 228), (236, 212, 209), (219, 187, 186)),
        "c": ((255, 255, 255), (253, 247, 245), (248, 236, 233), (232, 208, 205)),
    })
    dirt = pal(o=(226, 134, 96), p=(238, 176, 148))
    stamp(img, dirt, ("p.........", "opp.......", "..oop...pp", "....pooop."), 13, 11)
    stamp(img, dirt, ("op..", ".pop"), 9, 4)
    return img


def gypsum_rock() -> Image.Image:
    """Satin spar: bands of upright fibres between thin, broken clay partings."""
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    rng = random.Random(91)
    shades = ((226, 220, 208), (237, 232, 222), (246, 243, 235), (253, 252, 248))
    top = (0, 0, 1, 1, 2, 2, 2, 1, 1, 0, 0, 0, 1, 1, 0, 0)
    for first, second, gaps in ((0, 6, (2, 3, 9)), (6, 11, (5, 6, 12, 13)), (11, 16, (0, 7, 8, 15))):
        fibres = [rng.choice((0, 1, 1, 2, 2, 3)) for _ in range(16)]
        for x in range(16):
            start = first + top[(x + first) % 16]
            end = second + top[(x + second) % 16]
            for y in range(start, end):
                lit = 1 if 2 * (y - start) <= end - start else 0
                px[x, y % 16] = (*shades[min(3, fibres[x] + lit)], 255)
            if x not in gaps:
                px[x, start % 16] = (205, 194, 174, 255) if fibres[x] < 2 else (217, 208, 191, 255)
    return img


def laterite() -> Image.Image:
    grid = blend((1, noise(101, 6, 6)), (0.6, noise(102, 16, 16)))
    img = ranked(grid, ((134, 56, 34), 16), ((156, 69, 42), 38), ((176, 82, 50), 32), ((196, 100, 62), 14))
    iron = pal(a=(130, 74, 60), b=(84, 36, 28), c=(62, 26, 22))
    scatter(img, iron, [("ab", "bc"), (".ab", "abc", ".c."), ("ab", ".c"), ("ab", "bc"), ("b",), ("ab",), ("b",), ("a", "c")], 103)
    dots(img, (220, 142, 82), (5, 5), (12, 3), (1, 12), (9, 14))
    return img


def kaolin() -> Image.Image:
    grid = blend((1, noise(111, 4, 4)), (0.25, noise(112, 16, 16)))
    img = ranked(grid, ((221, 216, 205), 14), ((233, 229, 220), 30), ((242, 240, 233), 36), ((251, 250, 246), 20))
    stamp(img, pal(c=(203, 196, 183), d=(188, 180, 166)), art(
        "................",
        "...........c....",
        "..c.........dc..",
        "...dc...........",
        "................",
        "................",
        "........cd......",
        "..........c.....",
        "................",
        "c..............d",
        "................",
        ".....c..........",
        "....d.......cc..",
        "................",
        "................",
        ".......cd.......",
    ), 0, 0)
    return img


# ---------------------------------------------------------------------------
# Fuels and clay
# ---------------------------------------------------------------------------

def peat() -> Image.Image:
    grid = blend((1, noise(121, 4, 8)), (0.6, noise(122, 8, 16)))
    img = ranked(grid, ((38, 26, 18), 24), ((52, 36, 24), 42), ((67, 47, 31), 34))
    fibre = pal(a=(148, 116, 68), b=(112, 84, 49), c=(84, 61, 37), k=(26, 18, 13))
    stamp(img, fibre, art(
        "....b...........",
        "ab...bc......ab.",
        "..bb..k.....b...",
        ".......k...c....",
        "..........k.....",
        ".c...ab.....c...",
        "..b....bbc...b..",
        "...b......a...b.",
        "k...c..........b",
        ".k........k....a",
        "......c....k....",
        ".abbc..b....kc..",
        ".....b..b.....bc",
        "..........c.....",
        "...k....ab......",
        "..k...bb........",
    ), 0, 0)
    return img


def lignite_seam() -> Image.Image:
    """Dull brown, still showing the grain of the wood it came from."""
    grid = blend((1, noise(131, 2, 16)), (0.3, noise(132, 8, 16)))
    img = ranked(grid, ((44, 30, 22), 22), ((60, 42, 30), 34), ((77, 55, 39), 30), ((96, 70, 49), 14))
    stamp(img, pal(a=(108, 80, 56), b=(77, 55, 39), d=(32, 22, 17), r=(50, 34, 25)), art(
        "................",
        "................",
        "...aaaaa........",
        "..arrrrrab......",
        ".arabbbdrab.....",
        "..arrddrra......",
        "...aaaaaa.......",
        "................",
        "................",
        "ddd.........dddd",
        "................",
        "................",
        ".............d..",
        "....dddddd...d..",
        ".............d..",
        "................",
    ), 0, 0)
    return img


def bituminous_coal_seam() -> Image.Image:
    """Glossy and dull bands in turn, cut by upright cleats."""
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    fine = noise(141, 4, 16)
    for y in range(16):
        for x in range(16):
            row = (y - (1 if 3 <= x <= 8 else 0)) % 16
            if row in (0, 1, 2, 7, 8, 12, 13):  # bright coal
                color = (24, 24, 29) if row in (2, 8, 13) else (34, 35, 42)
                if row in (0, 7, 12):
                    color = (92, 96, 110) if fine[y][x] > 0.55 else (54, 56, 66)
            else:
                color = (46, 43, 43) if fine[y][x] > 0.45 else (38, 35, 35)
            px[x, y] = (*color, 255)
    dots(img, (14, 14, 17), (4, 1), (4, 2), (4, 3), (12, 0), (12, 1), (12, 2), (8, 8), (8, 9), (1, 7), (1, 8), (14, 12), (14, 13), (6, 13), (6, 14))
    dots(img, (142, 148, 164), (2, 0), (10, 0), (13, 7), (5, 8), (10, 12), (1, 12))
    return img


def anthracite_seam() -> Image.Image:
    """Hard grey-black plates with curved, shell-like fracture ribs."""
    grid = cells(((4, 3), (12.5, 5), (5.5, 11.5), (14, 13.5)))
    ribs = ((132, 137, 150), (92, 96, 108), (60, 62, 72), (74, 77, 87), (48, 50, 58), (58, 60, 69), (36, 37, 44))
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            i, _, border, dx, dy = grid[y][x]
            if border < 0.9 and dx + dy > 0:
                color = (23, 24, 29)
            else:
                rib = (math.hypot(dx + 4.2, dy + 3.4) - 0.9 - (i % 2) * 0.4) / 1.45
                color = ribs[min(6, max(0, int(rib)))]
            px[x, y] = (*color, 255)
    dots(img, (196, 202, 214), (1, 0), (0, 2), (9, 2), (2, 9), (11, 11))
    return img


def fireclay() -> Image.Image:
    """Dense pale-grey underclay with coaly root traces."""
    grid = blend((1, noise(161, 4, 5)), (0.3, noise(162, 16, 16)))
    img = ranked(grid, ((162, 160, 154), 18), ((175, 173, 167), 42), ((187, 185, 179), 30), ((199, 197, 191), 10))
    stamp(img, pal(a=(88, 77, 67), b=(116, 106, 95), c=(143, 135, 125)), art(
        "...........c....",
        "..c.........c...",
        "..bc........b...",
        "...a.......ab...",
        "...ab......a....",
        "...a.c....ba....",
        "..ba......a.c...",
        "..b......cb.....",
        ".c........b.....",
        "..........c.....",
        ".....c..........",
        "......b........c",
        "c.....ab......b.",
        ".b....a.c....ba.",
        ".c...ba......a..",
        ".....c......cb..",
    ), 0, 0)
    return img


# ---------------------------------------------------------------------------
# Host rocks of the ore blocks
# ---------------------------------------------------------------------------

def host_grey() -> Image.Image:
    """Andesite and diorite around copper veins."""
    return ranked(blend((1, noise(201, 5, 6)), (0.45, noise(202, 16, 16))),
                  ((104, 104, 107), 12), ((121, 121, 123), 34), ((137, 137, 138), 38), ((156, 156, 155), 16))


def host_tuff() -> Image.Image:
    """Bleached volcanic rock, cooler and paler than the copper host."""
    return ranked(blend((1, noise(211, 4, 5)), (0.45, noise(212, 16, 16))),
                  ((122, 124, 122), 14), ((140, 142, 139), 36), ((156, 158, 154), 34), ((174, 175, 170), 16))


def host_lime() -> Image.Image:
    """Pale limestone and dolomite of the lead-zinc bodies, faintly bedded."""
    return ranked(blend((1, noise(221, 3, 8)), (0.35, noise(222, 16, 16))),
                  ((178, 170, 152), 14), ((194, 187, 169), 34), ((207, 201, 185), 36), ((221, 216, 202), 16))


def host_quartz() -> Image.Image:
    """Milky vein quartz with healed cracks."""
    img = ranked(blend((1, noise(231, 4, 4)), (0.3, noise(232, 16, 16))),
                 ((204, 202, 200), 16), ((219, 217, 214), 34), ((232, 231, 228), 32), ((245, 244, 242), 18))
    dots(img, (184, 182, 182), (3, 0), (4, 1), (4, 2), (5, 3), (12, 6), (11, 7), (10, 7), (9, 8), (1, 11), (2, 12), (2, 13), (3, 14), (3, 15), (13, 12), (14, 13))
    return img


def host_silver_vein() -> Image.Image:
    """Cold grey quartz between slate walls: scraps of the wall rock show in the corners."""
    img = ranked(blend((1, noise(241, 4, 4)), (0.3, noise(242, 16, 16))),
                 ((172, 178, 188), 18), ((190, 196, 205), 34), ((206, 211, 219), 32), ((224, 228, 234), 16))
    stamp(img, pal(a=(84, 94, 116), b=(62, 70, 90), c=(46, 52, 68)), art(
        "ab.............a",
        "bc.............b",
        "c...............",
        "................",
        "................",
        "................",
        "......ab........",
        ".......bc.......",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "b..............a",
        "bb............ab",
    ), 0, 0)
    return img


def host_skarn() -> Image.Image:
    """Grey-green pyroxene and epidote with a few brown garnets."""
    img = ranked(blend((1, noise(251, 5, 5)), (0.6, noise(252, 16, 16))),
                 ((92, 106, 84), 18), ((111, 126, 100), 36), ((130, 146, 116), 32), ((152, 167, 130), 14))
    dots(img, (142, 82, 58), (4, 3), (13, 1), (9, 9), (2, 10), (14, 12), (6, 15))
    dots(img, (104, 58, 44), (5, 3), (4, 4), (14, 1), (10, 9), (2, 11), (14, 13))
    return img


def host_mudstone() -> Image.Image:
    """Shale paled to a clayey grey, bedding kept."""
    return laminated((92, 92, 90), (112, 111, 108), (128, 127, 122), (144, 143, 137), 11)


def host_buff() -> Image.Image:
    """Buff sandy limestone under the manganese bed."""
    return ranked(blend((1, noise(261, 3, 7)), (0.4, noise(262, 16, 16))),
                  ((172, 152, 118), 14), ((190, 171, 136), 36), ((205, 188, 154), 34), ((219, 204, 172), 16))


def host_serpentine() -> Image.Image:
    """Dark green altered gabbro, slick and faintly streaked."""
    img = ranked(blend((1, noise(271, 4, 7)), (0.4, noise(272, 16, 16))),
                 ((54, 78, 58), 18), ((67, 95, 70), 36), ((82, 113, 83), 32), ((103, 137, 100), 14))
    dots(img, (138, 170, 126), (1, 4), (2, 4), (9, 2), (13, 9), (14, 9), (6, 13), (7, 12))
    return img


def host_oxidized() -> Image.Image:
    """Weathered slate and andesite near the surface, stained by limonite."""
    img = ranked(blend((1, noise(281, 5, 6)), (0.4, noise(282, 16, 16))),
                 ((78, 76, 78), 18), ((94, 91, 92), 40), ((110, 106, 105), 30), ((128, 122, 118), 12))
    stamp(img, pal(a=(168, 114, 62), b=(130, 86, 52)), art(
        "................",
        "...........ab...",
        "............ba..",
        ".b..............",
        ".ab.............",
        "...b............",
        "........b.......",
        "........ab......",
        "................",
        "...............b",
        "b.............ba",
        "................",
        ".....ab.........",
        "......b.........",
        "................",
        "............b...",
    ), 0, 0)
    return img


# ---------------------------------------------------------------------------
# Graded ores: palette (1 light .. 5 dark, letters for accents) and stamps
# ---------------------------------------------------------------------------

BRASS = pal(_1=(255, 241, 158), _2=(236, 200, 78), _3=(202, 156, 46), _4=(146, 104, 36), _5=(86, 62, 38),
            p=(132, 84, 160), b=(74, 110, 180), r=(178, 84, 122))
TIN = pal(_1=(206, 162, 112), _2=(120, 82, 54), _3=(80, 52, 37), _4=(50, 33, 27), _5=(30, 20, 18))
LODESTONE = pal(_1=(156, 166, 182), _2=(86, 92, 106), _3=(56, 60, 70), _4=(36, 38, 46), _5=(20, 21, 27))
SPAR = pal(_1=(230, 196, 138), _2=(194, 146, 88), _3=(158, 109, 61), _4=(118, 76, 42), _5=(80, 51, 33))
LEAD = pal(_1=(240, 244, 252), _2=(178, 186, 200), _3=(132, 140, 157), _4=(92, 98, 115), _5=(54, 58, 73))
BLENDE = pal(_1=(232, 170, 92), _2=(142, 84, 44), _3=(98, 57, 34), _4=(65, 38, 28), _5=(38, 24, 20))
CALAMINE = pal(_1=(242, 251, 238), _2=(206, 232, 208), _3=(164, 204, 178), _4=(116, 158, 140), _5=(66, 92, 86))
SILVER = pal(_1=(252, 254, 255), _2=(92, 95, 108), _3=(58, 59, 69), _4=(38, 38, 47), _5=(24, 24, 31), w=(198, 206, 218))
MANGANESE = pal(_1=(150, 156, 170), _2=(90, 93, 104), _3=(58, 58, 67), _4=(37, 36, 43), _5=(22, 21, 27))
CHROME = pal(_1=(142, 142, 152), _2=(72, 69, 76), _3=(45, 42, 48), _4=(29, 27, 32), _5=(18, 17, 20))
VERMILION = pal(_1=(255, 158, 126), _2=(244, 88, 56), _3=(212, 46, 34), _4=(156, 27, 27), _5=(98, 20, 24))

ORES: dict[str, tuple] = {
    # name: host, palette, {size: shape}, {grade: sizes}, seed
    "chalcopyrite_ore": (host_grey, BRASS, {
        "s": ("23.", ".34"),
        "m": (".23.", "1224", "p34b", ".45."),
        "l": ("..223..", ".122334", "2113bp4", "3223344", ".43p345", "..445.."),
        "x": ("...2233..", ".22112334", "2113223p4", "3222b3345", "43p332234", ".44323b45", "..44554.."),
    }, {"poor": "mmss", "medium": "llmmss", "rich": "xxlms"}, 301),
    "cassiterite_quartz_ore": (host_quartz, TIN, {
        "s": ("24", ".5"),
        "m": (".23.", "1244", "2345", ".45."),
        "l": ("..22..", ".1234.", "122345", "233445", ".34455", "..455."),
        "x": ("..222....", ".1123344.", "112334455", "123345455", "233454445", ".34444555", "..4555.."),
        "v": ("34......", ".2344...", "...3455.", "......45"),
    }, {"poor": "mvs", "medium": "lvlms", "rich": "xxvlms"}, 312),
    "magnetite_ore": (host_skarn, LODESTONE, {
        "s": ("24", "45"),
        "m": (".23.", "1234", "3345", ".45."),
        "l": ("..23..", ".1233.", "122345", "323445", "334455", ".4455."),
        "x": ("..2233...", ".21123443", "2112333445", "3223423345", "3334212345", ".343323445", "..4434455", "....5555."),
    }, {"poor": "mmss", "medium": "llmms", "rich": "xxlmms"}, 321),
    "siderite_ore": (host_mudstone, SPAR, {
        "s": (".12", "24."),
        "m": ("..122", ".1234", "2345.", "445.."),
        "l": ("...1122", "..12234", ".122345", "223345.", "34455.."),
        "x": ("....11222", "...122334", "..1223345", ".1223345.", "2233445..", "344555..."),
    }, {"poor": "mmss", "medium": "llmms", "rich": "xxllmmsss"}, 332),
    "galena_ore": (host_lime, LEAD, {
        "s": ("13", "35"),
        "m": ("1123", "1335", "2345", "3555"),
        "l": ("111223", "122345", "123145", "231345", "234445", "355555"),
        "x": ("11112223", "12222335", "12113345", "12134445", "23134125", "23344245", "24444445", "35555555"),
    }, {"poor": "mms", "medium": "llmss", "rich": "lllmmms"}, 341),
    "sphalerite_ore": (host_lime, BLENDE, {
        "s": ("23", "45"),
        "m": (".23.", "1234", "2345", ".45."),
        "l": ("...23..", "..1234.", ".122345", "1233445", "2344155", ".45555."),
        "x": ("...2233..", "..1233445", ".12234455", "122334245", "233441345", "344512345", ".4555455."),
    }, {"poor": "mmss", "medium": "llmms", "rich": "xxlmms"}, 352),
    "smithsonite_ore": (host_oxidized, CALAMINE, {
        "s": ("12", "34"),
        "m": (".12.", "1123", "2234", ".45."),
        "l": (".12..12.", "11231123", "22341234", ".4412345", "..223445", "...455.."),
        "x": ("...12....", ".12123.12", "112234112", "2234122345", "3441123445", ".12223445.", "1123345...", "2234.5....", ".45......."),
    }, {"poor": "mmss", "medium": "llms", "rich": "xxlmm"}, 361),
    "silver_ore": (host_silver_vein, SILVER, {
        "s": ("34", "45"),
        "m": ("..34.", ".3145", "34w45", ".455."),
        "l": ("..3344..", ".3344145", "33441w45", "34411445", "4w145455", ".4w455.."),
        "x": ("...3344...", "..334414..", ".3344w145.", "3341144455", "341w4414w5", "4w14441w45", ".445541455", "..45.55..."),
    }, {"poor": "mms", "medium": "lmmmss", "rich": "xxlmm"}, 372),
    "chromite_ore": (host_serpentine, CHROME, {
        "s": ("24", "45"),
        "m": (".23.", "1234", "3345", ".45."),
        "l": (".223.", "12334", "23345", "33445", ".455."),
        "x": ("..223..", ".12334.", "1123445", "2334445", "3344455", ".44555."),
    }, {"poor": "mms", "medium": "lllmss", "rich": "xxxllmmss"}, 391),
    "cinnabar_ore": (host_tuff, VERMILION, {
        "s": ("2.", ".4"),
        "m": ("23...", ".1334", "...44"),
        "l": ("32.......", ".1233....", "..42234..", "....31234", ".....4445"),
        "x": ("33........", "21234..23.", ".32112334.", "..4321124.", "...4332233", "....444324", "......4545"),
    }, {"poor": "mmsss", "medium": "llmmmss", "rich": "xxllmmss"}, 404),
}
DENDRITES = {
    "poor": art(
        "................",
        "..4.............",
        "...4.4..........",
        ".4.434..........",
        "..434...........",
        "...43.4.........",
        ".44.24..........",
        "....4.4.........",
        "................",
        "...........4....",
        "..........43.4..",
        "........4..44...",
        ".........4234...",
        "4.......4.4..4..",
        ".4.........4....",
        "................",
    ),
    "medium": art(
        "......4.........",
        "..4...4..4......",
        "..44.4...4...4..",
        "...4.4..44..4...",
        ".4..434.4..44..4",
        "..4.43..344.4.4.",
        "4.4434.434..344.",
        ".434334433443434",
        "3322113322344323",
        "4434432343443344",
        "5.4554.554.545.5",
        "...4.4..4.4..4..",
        "..4...4.4....44.",
        "......4..4.....4",
        ".......4........",
        "................",
    ),
    "rich": art(
        "3322334433211332",
        "4433444344543443",
        "5454.4544.545.45",
        ".4.4..4.4..4...4",
        "..44.4...4.4..4.",
        "4..4.44.4..34.4.",
        "34.43.4344.434.4",
        "4343344323443343",
        "3321123431233212",
        "3443344323344323",
        "4434434434443434",
        "4554.4554554.454",
        ".4.4..4..4.4..4.",
        "4..44.4.4..4.4.4",
        ".4.4.44.43.4.44.",
        "4344344.3443443.",
    ),
}
GRADE_COVER = {"poor": (0.07, 0.16), "medium": (0.25, 0.38), "rich": (0.50, 0.70)}


def graded_ores() -> dict[str, Image.Image]:
    out = {}
    for name, (host, palette, shapes, grades, seed) in ORES.items():
        for grade, sizes in grades.items():
            img = host()
            taken = scatter(img, palette, [shapes[s] for s in sizes], seed, overlap=0.12 if grade == "rich" else 0.0)
            out[f"{name}_{grade}"] = img
            low, high = GRADE_COVER[grade]
            cover = len(taken) / 256
            print(f"  {name}_{grade}: {cover:.0%}{'' if low <= cover <= high else '  <-- outside ' + str((low, high))}")
    for grade, lines in DENDRITES.items():  # manganese grows as ferns from bedding joints
        out[f"pyrolusite_ore_{grade}"] = host_buff()
        stamp(out[f"pyrolusite_ore_{grade}"], MANGANESE, lines, 0, 0)
        print(f"  pyrolusite_ore_{grade}: {len(spots(lines, 0, 0)) / 256:.0%}")
    for grade in GRADE_COVER:
        out[f"banded_iron_{grade}"] = banded_iron(grade)
    return out


def banded_iron(grade: str) -> Image.Image:
    """Flat chert and iron-oxide bands; the grade is the share of iron bands."""
    palette = pal(_1=(204, 201, 197), _2=(184, 180, 176), _3=(161, 156, 153),  # chert
                  a=(158, 72, 58), b=(124, 46, 40), c=(90, 33, 32),  # hematite and jasper
                  x=(92, 94, 106), y=(56, 55, 64), z=(36, 34, 42))  # magnetite
    plan = {
        "poor": "1232112by3211a23",
        "medium": "12bczy3112acb321",
        "rich": "abcxyz2bxyzab3cy",
    }[grade]
    wobble = (0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0)
    fine = noise(411, 5, 16)
    ladder = {"1": "12", "2": "123", "3": "23", "a": "ab", "b": "abc", "c": "bc", "x": "xy", "y": "xyz", "z": "yz"}
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            band = plan[(y - wobble[(x + (5 if y > 8 else 0)) % 16]) % 16]
            steps = ladder[band]
            value = fine[y][x]
            key = band
            if value > 0.72:
                key = steps[0]
            elif value < 0.26:
                key = steps[-1]
            px[x, y] = palette[key]
    return img


# ---------------------------------------------------------------------------
# Ungraded ores
# ---------------------------------------------------------------------------

def bog_iron() -> Image.Image:
    """Knobbly rust crust with mud between the lumps."""
    grid = cells(((3, 3), (10.5, 2), (15.5, 8), (7, 9.5), (1.5, 13), (12, 13)))
    rough = noise(501, 16, 16)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            _, _, border, dx, dy = grid[y][x]
            if border < 1.1:
                color = (56, 45, 36) if rough[y][x] < 0.6 else (77, 62, 48)
            else:
                light = -(dx + dy) / 4 + (rough[y][x] - 0.5) * 0.5
                color = (198, 140, 66) if light > 0.8 else (166, 108, 48) if light > 0.15 else (131, 80, 38) if light > -0.65 else (94, 58, 32)
            px[x, y] = (*color, 255)
    dots(img, (46, 32, 25), (4, 4), (2, 5), (11, 3), (9, 1), (0, 9), (15, 7), (8, 11), (6, 9), (2, 14), (12, 14), (13, 12))
    return img


def gossan() -> Image.Image:
    """Boxwork: rusty walls around leached-out holes."""
    grid = cells(((2, 2.5), (7.5, 1), (12.5, 3), (5, 6.5), (10, 7.5), (15, 8), (1.5, 11), (7, 12), (12, 12.5)))
    rough = blend((1, noise(511, 8, 8)), (0.5, noise(512, 16, 16)))
    img = ranked(rough, ((106, 54, 34), 26), ((138, 74, 42), 30), ((167, 102, 50), 28), ((196, 142, 76), 16))
    px = img.load()
    filled = {2, 6}
    for y in range(16):
        for x in range(16):
            i, d, border, dx, dy = grid[y][x]
            if border < 1.5:
                continue
            if i in filled:
                px[x, y] = (188, 140, 78, 255) if dx + dy < 0 else (154, 104, 56, 255)
            else:
                px[x, y] = (32, 20, 17, 255) if dx + dy < 1 else (62, 36, 27, 255)
    return img


PYRITE = pal(_1=(254, 247, 206), _2=(228, 212, 140), _3=(192, 172, 98), _4=(140, 122, 68), _5=(74, 64, 42))


def pyrite_ore() -> Image.Image:
    img = shale()
    big = ("111223", "122334", "123234", "232334", "233345", "344455")
    mid = ("1123", "1234", "2334", "3445")
    scatter(img, PYRITE, [big, mid, mid, ("123", "234", "345"), ("12", "34"), ("12", "34"), ("2",), ("2",), ("3",)], 522)
    return img


def sulfur_ore() -> Image.Image:
    img = ranked(blend((1, noise(531, 4, 5)), (0.4, noise(532, 16, 16))),
                 ((156, 152, 146), 16), ((176, 172, 165), 34), ((194, 190, 182), 34), ((212, 209, 201), 16))
    yellow = pal(_1=(255, 252, 176), _2=(253, 234, 74), _3=(236, 204, 38), _4=(196, 158, 28), _5=(140, 108, 32))
    crust = ("..22.3...", ".2123323.", "211232123", "3221321234", ".332433234", "..44.3344.", "......45..")
    druse = ("..1....", ".12..1.", ".123.12", "1123123", "2233234", ".344455")
    scatter(img, yellow, [crust, druse, ("12.", "2334", ".45."), ("23", ".4"), ("3.", ".3"), ("2",), ("23",)], 533)
    return img


def fluorite_ore() -> Image.Image:
    img = host_lime()
    violet = pal(_1=(222, 188, 246), _2=(168, 118, 212), _3=(128, 78, 178), _4=(92, 52, 138), _5=(60, 34, 94))
    green = pal(_1=(206, 248, 222), _2=(132, 214, 168), _3=(88, 176, 132), _4=(56, 130, 98), _5=(36, 88, 70))
    big = ("111222", "122334", "123334", "233344", "233445", "344555")
    mid = ("1122", "1233", "2334", "3455")
    tiny = ("12", "34")
    for palette, shape, x, y in (
        (violet, big, 1, 1), (violet, mid, 6, 4), (green, big, 9, 8), (green, mid, 7, 12), (violet, mid, 13, 13),
        (green, mid, 12, 2), (violet, tiny, 3, 10), (green, tiny, 1, 13), (violet, tiny, 14, 7),
    ):
        stamp(img, palette, shape, x, y)
    return img


def barite_ore() -> Image.Image:
    """Fans of white blades with a cold blue shade, on limestone."""
    img = ranked(blend((1, noise(551, 3, 8)), (0.35, noise(552, 16, 16))),
                 ((140, 132, 116), 18), ((156, 148, 131), 38), ((172, 164, 147), 32), ((186, 179, 162), 12))
    tones = ((255, 255, 255), (228, 237, 246), (178, 197, 217), (108, 126, 152))
    px = img.load()
    # apex, first and last blade edge in degrees (0 = right, 90 = up), blade lengths
    for ax, ay, first, last, lengths in ((4.5, 9.5, 20, 190, (6, 7.5, 9, 8, 6)), (12, 17, 25, 175, (6.5, 8, 7, 5.5)),
                                         (2, 16.5, 40, 170, (4.5, 5.5, 4))):
        step = (last - first) / len(lengths)
        for y in range(-8, 24):
            for x in range(-8, 24):
                dx, dy = x + 0.5 - ax, ay - y - 0.5
                blade, across = divmod((math.degrees(math.atan2(dy, dx)) - first) % 360, step)
                r = math.hypot(dx, dy)
                if blade >= len(lengths) or r > lengths[int(blade)]:
                    continue
                side = (1 - across / step) * step * r / 57.3  # pixels from the lit left edge of the blade
                width = step * r / 57.3
                tone = 3 if width - side < 0.8 or r < 1.2 else 0 if side < 1.3 else 1
                if tone == 1 and lengths[int(blade)] - r < 1:
                    tone = 2
                px[x % 16, y % 16] = (*tones[tone], 255)
    return img


def sylvite_ore() -> Image.Image:
    milk = ((255, 253, 249), (250, 238, 230), (240, 220, 210), (212, 180, 168))
    red = ((255, 214, 182), (238, 136, 94), (216, 100, 64), (166, 66, 44))
    rust = ((248, 184, 148), (222, 112, 74), (194, 80, 52), (146, 54, 38))
    return cubes((
        (12, 10, 5, 4, "r"), (8, 1, 6, 6, "r"), (14, 4, 4, 6, "m"), (14, 15, 6, 5, "s"), (2, 4, 6, 6, "m"), (4, 12, 6, 5, "r"),
        (4, 1, 4, 3, "m"), (8, 7, 4, 4, "s"), (1, 10, 3, 5, "m"), (10, 11, 2, 6, "m"), (4, 10, 4, 2, "s"), (12, 7, 2, 3, "m"),
        (12, 14, 2, 3, "s"), (14, 14, 3, 1, "m"), (8, 11, 2, 1, "m"),
    ), {"m": milk, "r": red, "s": rust})


def bauxite() -> Image.Image:
    img = ranked(blend((1, noise(571, 5, 5)), (0.6, noise(572, 16, 16))),
                 ((120, 56, 38), 22), ((142, 70, 47), 44), ((162, 86, 58), 34))
    pea = pal(a=(240, 208, 172), b=(216, 172, 132), c=(178, 126, 92), d=(92, 42, 30), r=(170, 84, 56))
    scatter(img, pea, [
        (".aab.", "abbbc", "abrbcd", "bbbccd", ".cccd", "..dd."),
        (".ab.", "abbcd", "bbccd", ".ccd", "..d."), (".ab.", "abrcd", "bbccd", ".ccd", "..d."),
        ("ab.", "bcd", ".dd"), ("ab.", "bcd", ".dd"), ("ab.", "bcd", ".dd"), ("ab.", "bcd", ".dd"),
        ("a", "c"), ("b",), ("b",), ("ac",), ("b",),
    ], 573)
    return img


def phosphorite() -> Image.Image:
    img = ranked(blend((1, noise(581, 5, 6)), (0.4, noise(582, 16, 16))),
                 ((44, 42, 42), 22), ((57, 55, 54), 44), ((72, 69, 66), 34))
    nodule = pal(a=(196, 184, 158), b=(158, 146, 122), c=(116, 106, 90), d=(30, 28, 28), s=(232, 224, 204))
    scatter(img, nodule, [
        (".aabb.", "aabbbcd", "abbbccd", ".ccccd", "..ddd."), (".ab.", "abbcd", "bbccd", ".ccd"), ("aab.", "bbcd", ".cd."),
        (".sss", "s..c", "c..."), ("ss.", "..s", "..c"), ("ab", "cd"), ("ss",), ("a", "c"), ("s",),
    ], 583)
    return img


def graphite_ore() -> Image.Image:
    """Smeary lead-grey flakes lying roughly along the foliation."""
    img = ranked(blend((1, noise(591, 4, 8)), (0.5, noise(592, 8, 16))),
                 ((50, 51, 56), 24), ((65, 67, 73), 42), ((80, 82, 89), 34))
    flake = pal(a=(214, 219, 230), b=(156, 161, 173), c=(112, 116, 127), d=(32, 32, 37))
    wide = ("..abbc.", ".bbccd.", "ccddd..")
    slim = (".abb", "bccd", "dd..")
    scatter(img, flake, [wide, wide, slim, slim, slim, ("abc", "cd."), ("abc", "cd."), ("abc", "cd."), ("ab", "d."), ("bb",), ("b",), ("bc",)], 594)
    return img


# ---------------------------------------------------------------------------
# Float stones (small piles; the model shows the middle of the tile most)
# ---------------------------------------------------------------------------

STONE_A = ("..1122..", ".1122233", "11222334", "12222334", "22233344", "23333445", ".444455.")
STONE_B = (".1122..", "1122233", "1222334", "2233344", "3334445", ".44555.")


def float_pile(ground: RGB, wall, core, extras) -> Image.Image:
    img = Image.new("RGBA", (16, 16), (*ground, 255))
    for shape, x, y in ((STONE_A, 12, 3), (STONE_B, 5, 14), (STONE_A, 10, 10), (STONE_A, 1, 12)):
        stamp(img, wall, shape, x, y)
    stamp(img, core, STONE_A, 4, 5)
    for palette, shape, x, y in extras:
        stamp(img, palette, shape, x, y)
    return img


QUARTZ = pal(_1=(250, 249, 247), _2=(228, 226, 222), _3=(204, 201, 198), _4=(172, 169, 168), _5=(128, 124, 124))


def cassiterite_float() -> Image.Image:
    big, mid, small = (ORES["cassiterite_quartz_ore"][2][size] for size in "lms")
    return float_pile((62, 56, 52), QUARTZ, QUARTZ, (
        (TIN, big, 5, 5), (TIN, mid, 12, 12), (TIN, small, 14, 5), (TIN, mid, 3, 13), (TIN, small, 8, 0), (TIN, small, 1, 7)))


def galena_float() -> Image.Image:
    cube, step, small = (ORES["galena_ore"][2][size] for size in "xls")
    img = float_pile((38, 40, 50), LEAD, LEAD, ())
    for shape, x, y in ((step, 13, 3), (step, 11, 11), (step, 3, 13), (cube, 5, 4), (small, 9, 0), (small, 1, 7), (small, 1, 2)):
        stamp(img, LEAD, shape, x, y)
    return img


HEMATITE = pal(_1=(188, 104, 96), _2=(138, 58, 54), _3=(106, 38, 38), _4=(76, 27, 30), _5=(50, 19, 24),
               r=(214, 52, 44), q=(170, 34, 34))


def hematite_float() -> Image.Image:
    return float_pile((36, 22, 22), HEMATITE, HEMATITE, (
        (HEMATITE, ("...qr", "..qr.", ".rr..", "rq..."), 5, 7), (HEMATITE, (".r", "q."), 14, 5),
        (HEMATITE, (".qr", "r.."), 12, 13), (HEMATITE, ("rq",), 4, 14)))


def magnetite_float() -> Image.Image:
    glint = ("1..", ".1.")
    dark = {**LODESTONE, "1": (124, 132, 148, 255)}
    return float_pile((14, 14, 18), dark, dark, (
        (LODESTONE, (".12", "124", "245"), 6, 6), (LODESTONE, (".1", "14"), 9, 9), (LODESTONE, glint, 14, 5),
        (LODESTONE, ("12", "24"), 12, 12), (LODESTONE, ("12", "24"), 3, 14)))


# ---------------------------------------------------------------------------
# Indicator plants (cross sprites, no outline)
# ---------------------------------------------------------------------------

def plants() -> dict[str, Image.Image]:
    leaf = pal(g=(98, 146, 62), G=(70, 112, 46), e=(48, 80, 36), s=(120, 92, 62), S=(88, 66, 46))
    copper_flower = art(
        "...........vV...",
        "....vV....vVV...",
        "...vVV....vuV...",
        "...vuV...uvVs...",
        "..uvVs....vVs...",
        "...vVs...vuVS...",
        "..vuVS....vVsg..",
        "...vVsg..g.sSGg.",
        "....sSGg.Gg.s...",
        ".g..s....eGgs...",
        ".Ggges....eGs.g.",
        "..eGGs.....sgGg.",
        "....es.....sGe..",
        ".....sg...gs....",
        "....gsGg.gGs....",
        ".....sS...Ss....",
    )
    calamine_violet = art(
        "................",
        "................",
        "................",
        "................",
        ".....yy..yy.....",
        "....yYyy.yYy....",
        "....yokyyokyy...",
        ".yy..yYs.yYy....",
        "yYky..ys..s.....",
        "yoyy.gg.s.sgg...",
        ".Yys.gGgsgsGgg..",
        "..sggGGGsgGGGe..",
        ".gGgGGe.sgGGe.g.",
        "gGGGgGe.s.eGgGgG",
        ".eGGeG.gsg.sGGGe",
        "..eeSs..Ss..Gee.",
    )
    leadwort = art(
        "................",
        "...b.b....b.b...",
        "..bBwBb..bBwB...",
        "...bBb....bBbb..",
        "..b.b.b.b..bBwb.",
        ".bBwBb.bBwB.bB..",
        "..bBb..bbBb.b...",
        "...b.bb.b.g.sg..",
        "..g.bBwBb.sgGe..",
        "..Gg.bBbg.sGe...",
        "...Ggs.gGgs..g..",
        "....esgGe.sgGg..",
        ".gg..sGe..sGe...",
        ".eGg.s....s.....",
        "...eGs.g.gs.....",
        ".....sGe.Gs.....",
    )
    thrift = art(
        "......pPp.......",
        ".....pPhPp......",
        ".....PpPpq......",
        ".pPp.qPqPq.pPp..",
        "pPhPp.qeq.pPhPp.",
        "PpPpq..e..PpPpq.",
        "qPqPq..e..qPqPq.",
        ".qeq...e...qeq..",
        "..e....e...e....",
        "..Ge...e...e....",
        "...e...e..e.....",
        ".g.e.g.e.ge.g...",
        "..g.eGgeGe.gG.g.",
        "g.GgeGgegGgG.g..",
        ".gGeGgGGgGeGgG..",
        "..eGGeGGeGGGe...",
    )
    ironwort = art(
        ".......cy.......",
        "......wywy......",
        ".......wW.......",
        "...cy.ywWwy.....",
        "..wywy.ywy......",
        "...wW.WwwWw.....",
        "..ywWy..W..cy...",
        "...yy..ywwywywy.",
        "..WwwW.yywy.wW..",
        "...W...wwW.ywwy.",
        "..ywwy..W...yy..",
        "...yW.WwwW.WwwW.",
        "...W....W...W...",
        ".Ww.W.w.W.w.WwW.",
        "WwwWW.WwWwW.WwwW",
        ".eWWe..WWe.eWWe.",
    )
    saltwort = art(
        "................",
        ".......r........",
        ".......R...r....",
        "...r...f...R....",
        "...R.r.F.r.f....",
        "...f.R.f.R.F.r..",
        ".r.F.f.F.f.f.R..",
        ".R.f.fFf.F.F.f..",
        ".f.F..ff.fFf.F.r",
        ".F.fF.Ff..fF.f.R",
        ".fFff.ffr..f.F.f",
        "..fF..FfR.Ff.fFf",
        "...ff.fFf.fF..fF",
        "...fF.FfF.ff.ff.",
        "....fFffFfF.fF..",
        ".....FfFfFfFf...",
    )
    return {
        "copper_flower": paint({**leaf, **pal(v=(146, 112, 222), V=(104, 72, 184), u=(196, 172, 246))}, copper_flower),
        "calamine_violet": paint({**leaf, **pal(y=(255, 224, 58), Y=(240, 190, 34), o=(232, 146, 30), k=(96, 56, 30))}, calamine_violet),
        "leadwort": paint({**leaf, **pal(b=(150, 192, 240), B=(182, 214, 250), w=(248, 252, 255))}, leadwort),
        "thrift": paint({**pal(g=(116, 158, 78), G=(82, 126, 58), e=(58, 96, 46)),
                         **pal(h=(255, 214, 232), p=(248, 168, 204), P=(232, 126, 176), q=(188, 84, 138))}, thrift),
        "ironwort": paint(pal(w=(178, 192, 164), W=(138, 154, 126), e=(102, 118, 94), y=(250, 238, 158), c=(255, 250, 208)), ironwort),
        "saltwort": paint(pal(f=(122, 174, 78), F=(80, 130, 58), r=(232, 104, 84), R=(188, 70, 66)), saltwort),
    }


# ---------------------------------------------------------------------------
# Items
# ---------------------------------------------------------------------------

LIGNITE = art(
    "................",
    "....kkkkkkkk....",
    "..kkaaaabaabkk..",
    ".kaabbbbbabbbck.",
    ".kabbcccbbbbbcdk",
    "kaabbbbbbccbccdk",
    "kabccbbbbbbbbddk",
    "kkddkccccbbcccdk",
    ".kaaakkddccccddk",
    ".kabbaaakkddddk.",
    "kaabbbbbaakkdk..",
    "kabcccbbbbbcdk..",
    "kcbbbbccbbccdk..",
    ".kkccdddcddkk...",
    "...kkkkkkkkk....",
    "................",
)
ANTHRACITE = art(
    "................",
    "......kkkk......",
    "....kkwabbkkk...",
    "...kwwabbccbbk..",
    "..kwaabbcdabbck.",
    "..kaabbcdwabbcdk",
    ".kaabbcdwabbccdk",
    ".kabbcdwaabbcddk",
    "kaabccdaabbcckdk",
    "kabcddaabbccdcdk",
    "kbcdwaabbccdbcdk",
    "kcdwaabbccdbcddk",
    ".kdaabbccdbccdk.",
    "..kkbbccdkddkk..",
    "....kkkkk.kk....",
    "................",
)
ORE_CHUNK = art(
    "................",
    "......kkkkk.....",
    "....kkaaabckk...",
    "..kkaaaabbccck..",
    ".kaaaabbbbbccdk.",
    ".kaabbbbbbbccdk.",
    "kaabbbbbbbbbcddk",
    "kabbbbbbbbbbcddk",
    "kabbbbbbbbbbccdk",
    "kbbbbbbbbbbccdk.",
    "kbcbbbbbbbbccdk.",
    ".kccbbbbbbccddk.",
    ".kcccbbbccccdk..",
    "..kkccccdddkk...",
    "....kkkkkkkk....",
    "................",
)
ORE_CHUNK_MINERAL = art(
    "................",
    "................",
    "................",
    ".........23.....",
    ".........234....",
    "....223...34....",
    "...21123........",
    "...211234..23...",
    "...32233422344..",
    "....443321124...",
    ".......3211234..",
    "...23..4322344..",
    "...34...43344...",
    ".........44.....",
    "................",
    "................",
)


def items() -> dict[str, Image.Image]:
    return {
        "lignite": paint({"k": K, **pal(a=(126, 94, 64), b=(92, 66, 46), c=(66, 46, 33), d=(44, 30, 23))}, LIGNITE),
        "anthracite": paint({"k": K, **pal(w=(186, 192, 206), a=(118, 123, 137), b=(80, 84, 96), c=(56, 58, 68), d=(38, 39, 47))}, ANTHRACITE),
        "ore_chunk": paint({"k": K, **pal(a=(196, 192, 184), b=(164, 160, 152), c=(130, 126, 119), d=(96, 92, 87))}, ORE_CHUNK),
        "ore_chunk_mineral": paint(pal(_1=(255, 255, 255), _2=(226, 226, 226), _3=(182, 182, 182), _4=(128, 128, 128)), ORE_CHUNK_MINERAL),
    }


# ---------------------------------------------------------------------------
# Output
# ---------------------------------------------------------------------------

def tinted(layer: Image.Image, color: RGB) -> Image.Image:
    out = layer.copy()
    px = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            px[x, y] = (r * color[0] // 255, g * color[1] // 255, b * color[2] // 255, a)
    return out


def tiling_sheet(named: list[tuple[str, Image.Image]], cols: int = 6, scale: int = 4) -> Image.Image:
    """Each texture as a 3x3 wall, to look for seams and repeats."""
    big, pad = 48 * scale, 12
    rows = (len(named) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * (big + pad) + pad, rows * (big + pad + 14) + pad), (36, 34, 32, 255))
    draw = ImageDraw.Draw(sheet)
    for i, (name, img) in enumerate(named):
        wall = Image.new("RGBA", (48, 48))
        for ty in range(3):
            for tx in range(3):
                wall.paste(img, (tx * 16, ty * 16))
        x, y = pad + i % cols * (big + pad), pad + i // cols * (big + pad + 14)
        sheet.paste(wall.resize((big, big), Image.Resampling.NEAREST), (x, y))
        draw.text((x, y + big + 1), name, fill=(220, 214, 200, 255))
    return sheet


def main() -> None:
    rocks = {f.__name__: f() for f in (shale, slate, schist, marble, quartzite, gabbro, conglomerate, dolomite,
                                       rock_salt, gypsum_rock, laterite, kaolin)}
    fuels = {f.__name__: f() for f in (peat, lignite_seam, bituminous_coal_seam, anthracite_seam, fireclay)}
    graded = graded_ores()
    plain = {f.__name__: f() for f in (bog_iron, gossan, pyrite_ore, sulfur_ore, fluorite_ore, barite_ore, sylvite_ore,
                                       bauxite, phosphorite, graphite_ore)}
    floats = {f.__name__: f() for f in (cassiterite_float, galena_float, hematite_float, magnetite_float)}
    flowers, item_set = plants(), items()

    solid = {**rocks, **fuels, **graded, **plain, **floats}
    for name, img in solid.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f"block texture {name} is not fully opaque")
    files = {f"block/{name}": img for name, img in {**solid, **flowers}.items()}
    files |= {f"item/{name}": img for name, img in item_set.items()}
    request = (ROOT / "scripts/texture_requests/geology.md").read_text(encoding="utf-8")
    wanted = set(re.findall(r"`((?:block|item)/\w+)\.png`", request))
    if wanted != set(files):
        raise ValueError(f"missing {sorted(wanted - set(files))}, unrequested {sorted(set(files) - wanted)}")
    for path, img in files.items():
        if img.size != (16, 16) or img.mode != "RGBA":
            raise ValueError(f"{path}: {img.size} {img.mode}")
        folder, name = path.split("/")
        save(img, (BLOCK if folder == "block" else ITEM) / f"{name}.png")

    chunk, mineral = item_set["ore_chunk"], item_set["ore_chunk_mineral"]
    chunks = [(f"(chunk + {name})", Image.alpha_composite(chunk, tinted(mineral, color))) for name, color in (
        ("chalcopyrite", (0xC9, 0xA9, 0x4A)), ("cinnabar", (0xC0, 0x39, 0x2B)), ("galena", (0x8A, 0x8F, 0x98)),
        ("cassiterite", (0x3B, 0x2F, 0x2A)))]
    walls = list({**rocks, **fuels, **plain}.items()) + [(n, i) for n, i in graded.items() if not n.endswith("_poor")]
    for sheet, img in {
        "rocks": atlas(list({**rocks, **fuels}.items()), cols=6),
        "graded": atlas(list(graded.items()), cols=6),
        "other": atlas(list({**plain, **floats, **flowers, **item_set}.items()) + chunks, cols=7),
        "tiling_rocks": tiling_sheet(walls[:27]),
        "tiling_ores": tiling_sheet(walls[27:]),
    }.items():
        save(img, PREVIEW / f"atlas_geology_{sheet}.png")
    print(f"{len(files)} textures: {len(solid)} solid blocks, {len(flowers)} plants, {len(item_set)} items")


if __name__ == "__main__":
    main()

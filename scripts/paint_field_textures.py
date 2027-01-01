#!/usr/bin/env python3
"""Paint what the fields, the meadow and the haystack show (docs/020): the crusts on the soil, the field stake, the
buried drain and the bales in their three conditions.

Run:  python scripts/paint_field_textures.py
Same conventions as paint_life_textures.py: 16x16 RGBA, a few shades per material, light from the top left, deterministic.
The crusts are drawn over the farmland by com.trtr.life.client.FieldPaint; the models are in generate_x_life_data.py.
"""

from __future__ import annotations

import random

from PIL import Image

from paint_textures import BLOCK, CLEAR, PREVIEW, save
from paint_m2_textures import atlas

RGB = tuple[int, int, int]


def dots(seed: str, draw) -> Image.Image:
    """draw(x, y, rng) -> colour or None."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            colour = draw(x, y, rng)
            if colour:
                img.putpixel((x, y), (*colour, 255))
    return img


def patches(seed: str, count: int, size: int) -> dict[tuple[int, int], int]:
    """Ragged islands that run over the edge of the tile and come in on the other side; value = how far inside."""
    rng = random.Random(seed)
    found: dict[tuple[int, int], int] = {}
    for _ in range(count):
        x, y = rng.randrange(16), rng.randrange(16)
        for _ in range(size):
            found[x % 16, y % 16] = found.get((x % 16, y % 16), 0) + 1
            dx, dy = rng.choice(((1, 0), (-1, 0), (0, 1), (0, -1), (1, 0), (-1, 0)))
            x, y = x + dx, y + dy
    return found


def crust(seed: str, count: int, size: int, shades: tuple[RGB, ...], crumbs: float) -> Image.Image:
    """A dried film: thick in the middle of a patch, thin at its edge, loose crystals between."""
    film = patches(seed, count, size)

    def at(x: int, y: int, rng: random.Random):
        depth = film.get((x, y), 0)
        if depth:
            return shades[max(0, len(shades) - 1 - min(depth, len(shades)))] if depth > 1 else shades[-1]
        return shades[1] if rng.random() < crumbs else None

    return dots(seed, at)


STRAW = ((226, 200, 110), (206, 176, 84), (184, 152, 66), (156, 124, 50), (122, 94, 38))
DAMP = ((176, 158, 96), (152, 134, 76), (128, 112, 62), (104, 90, 50), (78, 68, 40))
MOULD = ((128, 120, 92), (108, 100, 74), (88, 82, 60), (70, 66, 50), (52, 50, 40))
CORD = ((196, 168, 118), (150, 122, 78))


def bale_side(seed: str, shades: tuple[RGB, ...], spots: tuple[RGB, ...] = ()) -> Image.Image:
    """Stalks running up and down, two cords round them: the side of a column standing on its cut end."""
    rng = random.Random(seed)
    rows = []
    for y in range(16):
        row, x = [], 0
        while x < 16:
            shade = min(4, max(0, rng.choice((0, 1, 1, 2, 2, 3)) + (y > 12)))
            length = rng.randint(2, 6)
            row += [shade] * length
            x += length
        rows.append(row[:16])
    img = dots(seed + "x", lambda x, y, r: shades[rows[y][x] if r.random() > 0.08 else 4])
    for cord in (4, 11):
        for y in range(16):
            img.putpixel((cord, y), (*CORD[0], 255))
            img.putpixel((cord + 1, y), (*CORD[1], 255))
            img.putpixel((cord - 1, y), (*shades[4], 255))
    return spotted(img.transpose(Image.Transpose.TRANSPOSE), seed, spots)


def bale_end(seed: str, shades: tuple[RGB, ...], spots: tuple[RGB, ...] = ()) -> Image.Image:
    """The cut ends of the stalks: short, pointing every way."""
    rng = random.Random(seed)
    img = dots(seed + "x", lambda x, y, r: shades[3 if r.random() < 0.75 else 4])
    for _ in range(64):
        x, y, shade = rng.randrange(16), rng.randrange(16), shades[rng.choice((0, 0, 1, 1, 2))]
        dx, dy = rng.choice(((1, 0), (0, 1), (1, 1), (1, -1)))
        for i in range(2):
            img.putpixel(((x + dx * i) % 16, (y + dy * i) % 16), (*shade, 255))
    return spotted(img, seed, spots)


def spotted(img: Image.Image, seed: str, spots: tuple[RGB, ...]) -> Image.Image:
    """Mould: grey-white fluff with a green edge."""
    if spots:
        for (x, y), depth in patches(seed + "mould", 7, 9).items():
            img.putpixel((x, y), (*spots[0 if depth > 1 else 1 + (x + y) % (len(spots) - 1)], 255))
    return img


FLUFF = ((206, 210, 198), (150, 164, 132), (112, 128, 100))
GRAVEL = ((150, 144, 138), (130, 124, 120), (112, 108, 104), (92, 88, 86), (72, 68, 66))
CLAY = ((196, 120, 84), (172, 98, 66), (146, 80, 54), (112, 60, 42))
EARTH = ((121, 85, 58), (104, 72, 49), (88, 60, 41))


def drain_top() -> Image.Image:
    """Earth trodden back over the trench, pebbles of the fill showing along the middle."""
    pebbles = {(x % 16, y) for x, y in ((1, 6), (2, 6), (5, 8), (6, 8), (6, 9), (9, 7), (10, 7), (12, 9), (13, 9), (14, 6), (3, 10), (8, 5), (11, 10), (0, 9))}
    return dots("drain", lambda x, y, r: GRAVEL[r.randrange(3)] if (x, y) in pebbles else GRAVEL[3] if (x - 1, y - 1) in pebbles else EARTH[r.choice((0, 1, 1, 2))])


def drain_side() -> Image.Image:
    """The trench cut across: earth above, gravel, and in it the red mouth of the tile, dark inside."""
    def at(x: int, y: int, r: random.Random):
        ring = ((x - 7.5) ** 2 + (y - 9.5) ** 2) ** 0.5
        if ring < 2.6:
            return (26, 22, 22) if y < 11 else (52, 74, 96)  # a little water runs along the bottom
        if ring < 4.1:
            return CLAY[min(3, max(0, int((x + y - 12) / 3)))]
        if y < 4:
            return EARTH[r.choice((0, 1, 1, 2))]
        return GRAVEL[r.choice((0, 1, 1, 2, 2, 3, 4))]

    return dots("tile", at)


PALE = ((222, 198, 156), (204, 178, 134), (184, 156, 112), (150, 122, 84), (112, 88, 60))


def stake() -> Image.Image:
    """Columns 0-9, rows 0-7: the board with its tally; columns 12-15: the post; the rest: edges of the board."""
    grain = [0, 1, 1, 0, 2, 1, 0, 1, 1, 2, 1, 0, 1, 2, 1, 1]
    img = dots("stake", lambda x, y, r: PALE[min(4, grain[y if x < 12 else x] + (r.random() < 0.12) + (x >= 12))])
    ink = ((1, 1), (2, 1), (3, 1), (5, 1), (6, 1), (7, 1), (8, 1),  # a heading
           (1, 3), (1, 4), (3, 3), (3, 4), (5, 3), (5, 4), (7, 3), (7, 4),  # four strokes
           (0, 4), (2, 4), (4, 3), (6, 3), (8, 3),  # and one through them
           (1, 6), (2, 6), (4, 6), (5, 6), (6, 6))
    for x, y in ink:
        img.putpixel((x, y), (58, 46, 40, 255))
    for x in range(10):
        img.putpixel((x, 7), (*PALE[3], 255))
    return img


def build() -> dict[str, Image.Image]:
    return {
        "look/crust_salt": crust("salt", 9, 16, ((255, 255, 255), (240, 240, 236), (222, 220, 212), (196, 190, 178)), 0.10),
        "look/crust_fertiliser": crust("dung", 6, 9, ((238, 232, 206), (222, 212, 180), (198, 188, 152), (170, 160, 124)), 0.06),
        "field_stake": stake(),
        "drain_tile_top": drain_top(), "drain_tile_side": drain_side(),
        "hay_bale_side": bale_side("bale", STRAW), "hay_bale_end": bale_end("end", STRAW),
        "hay_bale_damp_side": bale_side("bale", DAMP), "hay_bale_damp_end": bale_end("end", DAMP),
        "mouldy_hay_side": bale_side("bale", MOULD, FLUFF), "mouldy_hay_end": bale_end("end", MOULD, FLUFF),
    }


def main() -> None:
    painted = build()
    for name, img in painted.items():
        save(img, BLOCK / f"{name}.png")
    save(atlas([(name.split("/")[-1], img) for name, img in painted.items()], cols=6), PREVIEW / "atlas_field.png")
    print(f"{len(painted)} field textures")


if __name__ == "__main__":
    main()

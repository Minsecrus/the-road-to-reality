#!/usr/bin/env python3
"""Paint the textures of the look states (docs/033): what a block shows of its block entity's state.

Run:  python scripts/paint_looks_textures.py        (after the other paint scripts: some sheets are derived from theirs)
Writes PNGs under src/main/resources/assets/trtr/textures/block/look/ and a labelled atlas at
scripts/_texture_inspect/atlas_looks.png.

Conventions as in the other paint scripts: 16x16, hand-placed pixels, three to five tones a material, light from
the top left. `liquid` is grey on purpose: the block colour handler tints it by the `liquid` class of the state.
A `*_running` sheet is the idle sheet of the same part smeared round its axle, so a turning wheel reads as a blur;
`look/ghost/` and `look/trace/` are see-through copies for the after-images of parts that move to and fro.
"""
from __future__ import annotations

import random
from pathlib import Path

from PIL import Image  # noqa: F401 (the part painters reach it through globals())

ROOT = Path(__file__).resolve().parents[1]
BLOCK = ROOT / 'src/main/resources/assets/trtr/textures/block'
PREVIEW = ROOT / 'scripts/_texture_inspect'
SHEETS: dict[str, Image.Image] = {}


def art(palette: dict[str, tuple], *rows: str) -> Image.Image:
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != '.':
                img.putpixel((x, y), palette[key])
    return img


def grey(v: int) -> tuple:
    return (v, v, v, 255)


def speckle(tones: list[tuple], weights: list[int], seed: str) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), rng.choices(tones, weights)[0])
    return img


def existing(name: str) -> Image.Image:
    return Image.open(BLOCK / f'{name}.png').convert('RGBA')


def smear(src: Image.Image, box: tuple[int, int, int, int], vertical: bool = False) -> Image.Image:
    """Average the pixels of box along one direction, keeping a little of the original so the part stays readable."""
    out = src.copy()
    x0, y0, x1, y1 = box
    for a in range(y0, y1) if not vertical else range(x0, x1):
        line = [(x, a) for x in range(x0, x1)] if not vertical else [(a, y) for y in range(y0, y1)]
        pixels = [src.getpixel(p) for p in line]
        solid = [p for p in pixels if p[3] > 0]
        if not solid:
            continue
        mean = tuple(sum(p[i] for p in solid) // len(solid) for i in range(3))
        for p, old in zip(line, pixels):
            if old[3] > 0:
                out.putpixel(p, tuple((2 * mean[i] + old[i]) // 3 for i in range(3)) + (old[3],))
    return out


def ring_smear(src: Image.Image, box: tuple[int, int, int, int]) -> Image.Image:
    """Average the pixels of box in rings round its centre: a spoked wheel becomes concentric bands."""
    out = src.copy()
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1 - 1) / 2, (y0 + y1 - 1) / 2
    rings: dict[int, list[tuple[int, int]]] = {}
    for y in range(y0, y1):
        for x in range(x0, x1):
            rings.setdefault(round(max(abs(x - cx), abs(y - cy)) * 0.5 + ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5 * 0.5), []).append((x, y))
    for cells in rings.values():
        solid = [src.getpixel(p) for p in cells if src.getpixel(p)[3] > 0]
        if not solid:
            continue
        mean = tuple(sum(p[i] for p in solid) // len(solid) for i in range(3))
        share = len(solid) / len(cells)
        for p in cells:
            old = src.getpixel(p)
            if old[3] > 0:
                out.putpixel(p, tuple((3 * mean[i] + old[i]) // 4 for i in range(3)) + (255,))
            elif share >= 0.5:
                out.putpixel(p, mean + (255,))
    return out


def sheet(name: str, img: Image.Image) -> None:
    SHEETS[name] = img


# ---- liquids
LIQUID = {'a': grey(255), 'b': grey(232), 'c': grey(210), 'd': grey(190)}
sheet('look/liquid', art(LIQUID,
    'ccccbbcccccccdcc', 'cbbbccccccbbcccc', 'ccccccddccccccbb', 'bbcccccccccbbccc',
    'ccccabbcccccccdd', 'cddcccccccddcccc', 'ccccccccbbcccccc', 'cccbbccccccccabc',
    'ddccccccccddcccc', 'ccccccbbbccccccc', 'cbbccccccccccbbc', 'ccccddcccccccccc',
    'cccccccccabbcccd', 'bbcccddccccccccc', 'cccccccccccddccb', 'ccbbbccccccccccc'))


def build() -> None:
    from paint_looks_parts import paint_all  # the per-module sheets
    paint_all(globals())
    for name, img in SHEETS.items():
        target = BLOCK / f'{name}.png'
        target.parent.mkdir(parents=True, exist_ok=True)
        img.save(target)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    cols = 8
    rows = (len(SHEETS) + cols - 1) // cols
    atlas = Image.new('RGBA', (cols * 68 + 4, rows * 68 + 4), (64, 68, 76, 255))
    for i, img in enumerate(SHEETS.values()):
        atlas.paste(img.resize((64, 64), Image.NEAREST), (4 + (i % cols) * 68, 4 + (i // cols) * 68))
    atlas.save(PREVIEW / 'atlas_looks.png')
    print(f'{len(SHEETS)} look textures painted: ' + ' '.join(SHEETS))


if __name__ == '__main__':
    build()

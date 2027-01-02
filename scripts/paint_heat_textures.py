"""Textures of the heat module (com.trtr.heat): lagging, steam mains, radiators.

Recoloured and re-cut from textures that are already in the pack, so a lagged pipe and a bare one line up pixel for pixel.
Run it after changing one of the sources; the result is committed.
"""
from __future__ import annotations

import random
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / 'src/main/resources/assets/trtr/textures'


def load(name: str) -> Image.Image:
    return Image.open(ASSETS / f'{name}.png').convert('RGBA')


def save(name: str, image: Image.Image) -> None:
    image.save(ASSETS / f'{name}.png')
    print('wrote', name)


def ramp(image: Image.Image, dark: tuple[int, int, int], light: tuple[int, int, int], gain: float = 1.0) -> Image.Image:
    """The same drawing in another material: brightness runs from `dark` to `light`."""
    out = image.copy()
    seen = [sum(p[:3]) for p in image.getdata() if p[3] > 0]
    low, high = min(seen), max(seen)
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = image.getpixel((x, y))
            if a == 0:
                continue
            t = min(1.0, max(0.0, ((r + g + b - low) / max(1, high - low)) * gain))
            out.putpixel((x, y), tuple(round(d + (l - d) * t) for d, l in zip(dark, light)) + (a,))
    return out


def pores(image: Image.Image, count: int, seed: int) -> Image.Image:
    """Little holes where the grass burnt out."""
    dice, out = random.Random(seed), image.copy()
    for _ in range(count):
        x, y = dice.randrange(out.width), dice.randrange(out.height)
        r, g, b, a = out.getpixel((x, y))
        if a:
            out.putpixel((x, y), (round(r * 0.78), round(g * 0.74), round(b * 0.68), a))
    return out


def insulating() -> None:
    save('block/insulating_bricks', pores(ramp(load('block/refractory_bricks'), (150, 128, 96), (238, 224, 192)), 34, 3))
    save('item/insulating_brick', pores(ramp(load('item/refractory_brick'), (128, 104, 74), (240, 226, 196)), 12, 5))
    save('item/raw_insulating_brick', pores(ramp(load('item/raw_refractory_brick'), (96, 88, 72), (190, 182, 158)), 12, 7))


def sheet(dark: tuple[int, int, int], light: tuple[int, int, int], seed: int, size: int = 16) -> Image.Image:
    """A plain surface: soft mottling, lit from the top left."""
    dice, image = random.Random(seed), Image.new('RGBA', (size, size))
    grain = [[dice.random() for _ in range(size)] for _ in range(size)]
    for y in range(size):
        for x in range(size):
            near = (grain[y][x] + grain[y][(x + 1) % size] + grain[(y + 1) % size][x]) / 3
            t = min(1.0, max(0.0, 0.35 + 0.35 * near + 0.25 * (1 - y / size)))
            image.putpixel((x, y), tuple(round(d + (l - d) * t) for d, l in zip(dark, light)) + (255,))
    return image


def shade(image: Image.Image, x: int, y: int, factor: float) -> None:
    r, g, b, a = image.getpixel((x, y))
    image.putpixel((x, y), tuple(min(255, round(v * factor)) for v in (r, g, b)) + (a,))


def rivets(image: Image.Image, rows: tuple[int, ...] = (), columns: tuple[int, ...] = (), step: int = 3) -> Image.Image:
    for y in rows:
        for x in range(1, image.width, step):
            shade(image, x, y, 1.35)
            shade(image, x, (y + 1) % image.height, 0.7)
    for x in columns:
        for y in range(1, image.height, step):
            shade(image, x, y, 1.35)
            shade(image, x, (y + 1) % image.height, 0.7)
    return image


def pipes() -> None:
    save('block/steam_pipe', ramp(load('block/gas_pipe'), (38, 34, 36), (150, 140, 136)))
    save('block/exhaust_pipe', ramp(load('block/cast_iron_pipe'), (58, 62, 66), (176, 184, 186)))
    save('block/steam_valve', ramp(load('block/valve'), (92, 60, 24), (232, 196, 108)))
    # Hair felt wound on and sewn into canvas: off-white, a spiral seam every four pixels.
    cloth = sheet((176, 166, 142), (234, 226, 204), 11)
    for y in range(16):
        for x in range(16):
            lap = (x + y * 2) % 8
            if lap == 0:
                shade(cloth, x, y, 0.72)
            elif lap == 1:
                shade(cloth, x, y, 1.05)
    save('block/pipe_lagging', cloth)


def machines() -> None:
    trap = rivets(sheet((62, 62, 66), (146, 146, 150), 21), rows=(1, 13), step=4)
    save('block/steam_trap', trap)
    brass = sheet((120, 84, 36), (226, 184, 96), 22)
    save('block/reducing_valve', brass)
    shell = sheet((74, 78, 82), (168, 174, 178), 23)
    for x in (2, 13):
        for y in range(16):
            shade(shell, x, y, 0.72)
    save('block/calorifier', rivets(shell, columns=(0, 15)))
    tubes = sheet((92, 48, 28), (214, 130, 84), 24)
    for cx in range(1, 16, 4):
        for cy in range(1, 16, 4):
            for dx in (0, 1):
                for dy in (0, 1):
                    shade(tubes, cx + dx, cy + dy, 0.35)
    save('block/calorifier_end', tubes)
    iron = sheet((72, 68, 64), (158, 150, 142), 25)
    for x in range(16):
        for y in range(16):
            if x % 4 == 3:
                shade(iron, x, y, 0.55)
            elif x % 4 == 0:
                shade(iron, x, y, 1.15)
    for x in range(16):  # the cast scroll along the top of the sections
        shade(iron, x, 2, 1.2 if x % 4 in (1, 2) else 0.9)
    save('block/cast_iron_radiator', iron)
    lagged = load('block/pipe_lagging')
    for x in (0, 1, 7, 8, 14, 15):  # iron straps over the lagging
        for y in range(16):
            level = 96 if x in (0, 7, 14) else 74
            lagged.putpixel((x, y), (level, level, level + 4, 255))
    save('block/steam_accumulator_side', lagged)
    save('block/steam_accumulator_end', rivets(sheet((58, 62, 70), (150, 156, 166), 26), rows=(1, 13), columns=(1, 13), step=3))


def cooling_tower() -> None:
    """Louvres of sawn larch, each overlapping the next, with the dark of the packing between them."""
    boards = sheet((96, 70, 44), (190, 150, 104), 31)
    for y in range(16):
        for x in range(16):
            row = y % 4
            if row == 3:
                boards.putpixel((x, y), (34, 30, 26, 255))
            elif row == 0:
                shade(boards, x, y, 1.15)
            elif row == 2:
                shade(boards, x, y, 0.82)
    for x in (0, 15):  # corner posts
        for y in range(16):
            r, g, b, a = sheet((96, 70, 44), (190, 150, 104), 33).getpixel((x, y))
            boards.putpixel((x, y), (round(r * 0.9), round(g * 0.9), round(b * 0.9), 255))
    save('block/cooling_tower_side', boards)
    wet = boards.copy()
    dice = random.Random(41)
    for y in range(16):
        for x in range(1, 15):
            if y % 4 == 3 and dice.random() < 0.6:
                wet.putpixel((x, y), (120, 160, 190, 255))
            else:
                shade(wet, x, y, 0.86)
    save('block/cooling_tower_side_wet', wet)
    top = Image.new('RGBA', (16, 16), (26, 24, 22, 255))
    wood = sheet((110, 82, 54), (196, 158, 112), 35)
    for i in range(16):
        for j in range(16):
            if i % 3 == 0 or j in (0, 15) or i in (0, 15):
                top.putpixel((i, j), wood.getpixel((i, j)))
    save('block/cooling_tower_top', top)


if __name__ == '__main__':
    cooling_tower()
    insulating()
    pipes()
    machines()

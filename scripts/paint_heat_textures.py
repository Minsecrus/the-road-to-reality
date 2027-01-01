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


if __name__ == '__main__':
    insulating()

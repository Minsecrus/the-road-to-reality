#!/usr/bin/env python3
"""The ores that reach into the deepslate, painted by their own painters over deepslate instead of their host rock.

Run:  python scripts/paint_deepslate_ores.py
Writes 16x16 PNGs under src/main/resources/assets/trtr/textures/block/. Same input, same output.
"""
from __future__ import annotations

from PIL import Image

import paint_gaps_mining_textures as mining
import paint_geology_textures as geology
import paint_nuclear_textures as nuclear
import paint_raremetals_textures as rare
from paint_geology_textures import blend, noise, ranked
from paint_textures import BLOCK, save


def host_deepslate() -> Image.Image:
    """Cold dark slate, streaked along the bedding."""
    return ranked(blend((1, noise(951, 3, 9)), (0.5, noise(952, 6, 16)), (0.35, noise(953, 16, 16))),
                  ((50, 50, 57), 9), ((66, 66, 71), 29), ((84, 84, 86), 34), ((101, 101, 102), 21), ((119, 119, 120), 7))


def over(module, host: str, painter):
    """Run a painter with its host rock swapped for deepslate."""
    return over_with(module, host, host_deepslate, painter)


def over_with(module, host: str, rock, painter):
    old = getattr(module, host)
    setattr(module, host, rock)
    try:
        return painter()
    finally:
        setattr(module, host, old)


def rimmed(ore: Image.Image, host: Image.Image) -> Image.Image:
    """A dark mineral on dark rock needs its gangue: the grains keep a rim of the rock they grew in."""
    ore, host, img = ore.convert('RGB'), host.convert('RGB'), host_deepslate().convert('RGB')
    grains = {(x, y) for x in range(16) for y in range(16) if ore.getpixel((x, y)) != host.getpixel((x, y))}
    for x, y in {((x + dx) % 16, (y + dy) % 16) for x, y in grains for dx, dy in ((0, 1), (1, 0), (0, -1), (-1, 0))} - grains:
        img.putpixel((x, y), tuple(round(0.8 * a + 0.2 * b) for a, b in zip(host.getpixel((x, y)), img.getpixel((x, y)))))
    for spot in grains:
        img.putpixel(spot, ore.getpixel(spot))
    return img


def ores() -> dict[str, Image.Image]:
    out = {}
    for name in ('silver_ore', 'magnetite_ore', 'chromite_ore'):
        host, palette, shapes, grades, seed = geology.ORES[name]
        for grade, sizes in grades.items():
            img = host()
            geology.scatter(img, palette, [shapes[size] for size in sizes], seed, overlap=0.12 if grade == 'rich' else 0.0)
            out[f'{name}_{grade}'] = rimmed(img, host())
    for name in ('chalcopyrite_ore', 'galena_ore', 'sphalerite_ore'):
        _, palette, shapes, grades, seed = geology.ORES[name]
        for grade, sizes in grades.items():
            img = host_deepslate()
            geology.scatter(img, palette, [shapes[size] for size in sizes], seed, overlap=0.12 if grade == 'rich' else 0.0)
            out[f'{name}_{grade}'] = img
    out.update({name: rimmed(img, geology.host_tuff()) for name, img in over_with(nuclear, 'host_grey', geology.host_tuff, nuclear.ores).items()
                if name.startswith('pitchblende')})
    out['pyrite_ore'] = over(geology, 'shale', geology.pyrite_ore)
    out['molybdenite_ore'] = over(rare, 'host_grey', rare.molybdenite_ore)
    out['pentlandite_ore'] = over(mining, 'gabbro', mining.pentlandite_ore)
    out['scheelite_ore'] = over(mining, 'host_skarn', mining.scheelite_ore)
    return out


if __name__ == '__main__':
    pictures = ores()
    for name, img in pictures.items():
        save(img.convert('RGB').convert('RGBA'), BLOCK / f'deepslate_{name}.png')
    print(f'{len(pictures)} deepslate ore textures painted')

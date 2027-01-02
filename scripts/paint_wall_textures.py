#!/usr/bin/env python3
"""Paint the textures of the control wall (com.trtr.control, WallBlock) and of the protection gear beside it: panel fronts, lamp lenses,
button caps, the auxiliary relay, the earth electrode, the leakage relay and the insulation tester.

Run:  python scripts/paint_wall_textures.py
Writes 16x16 RGBA PNGs (flashing lamps: strips of two frames with an .mcmeta) under src/main/resources/assets/trtr/textures/ and the
preview scripts/_texture_inspect/atlas_wall.png. Same input, same output.
"""
from __future__ import annotations

import json
import math

from PIL import Image

from paint_circuit_textures import GREY, P
from paint_electric_group_textures import plate
from paint_lime_group_textures import disc, dots, rect
from paint_m2_textures import art, atlas
from paint_signal_textures import CARD, ENAMEL, INK, MARK, NEEDLE, RULE
from paint_textures import BLOCK, ITEM, K, PREVIEW, paint, save

BRASS = (198, 162, 82, 255)
LENSES = {'red': (214, 48, 36), 'yellow': (240, 178, 40), 'green': (52, 190, 92), 'blue': (64, 128, 226), 'white': (232, 232, 220)}
LAMP_OFF = (96, 60, 56, 255)
LAMP_ON = (255, 92, 70, 255)


def front(seed: str, label: bool = True) -> Image.Image:
    """An enamelled panel with a bevelled edge, a screw in each corner and a brass-framed name plate along the bottom."""
    img = plate(ENAMEL, seed)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        dots(img, ENAMEL['1'], (x, y))
    if label:
        rect(img, 2, 12, 13, 14, BRASS)
        rect(img, 3, 13, 12, 13, CARD)
        rect(img, 2, 14, 13, 14, (140, 110, 48, 255))
    return img


def meter(state: str) -> Image.Image:
    """A sector dial: the needle and the two red pointers are drawn by the game, the scale is printed here."""
    img = front('wall_meter')
    rect(img, 1, 1, 14, 11, GREY['6'])
    rect(img, 2, 2, 13, 10, CARD)
    rect(img, 2, 2, 13, 2, (214, 206, 184, 255))
    for k in range(9):  # the pivot is at (8, 10.5), the scale a hundred degrees of arc round it
        angle = math.radians(50 - 12.5 * k)
        dots(img, MARK, (int(8 - 7.2 * math.sin(angle)), int(10.9 - 7.2 * math.cos(angle))))
    rect(img, 6, 10, 9, 11, GREY['5'])
    dots(img, GREY['1'], (7, 10))
    dots(img, LAMP_OFF if state == 'dark' else LAMP_ON, (13, 10))
    if state != 'dark':
        dots(img, (255, 196, 170, 255), (12, 10), (13, 9))
    return img


def lamp_plate() -> Image.Image:
    img = front('wall_lamp')
    disc(img, 8, 6.5, 5.2, lambda dx, dy, d: P['D'] if dx + dy > 0 else P['H'])
    disc(img, 8, 6.5, 4.2, lambda dx, dy, d: P['M'])
    return img


def lens(colour, lit: bool) -> Image.Image:
    """Pressed glass with a lattice in it: dull with the lamp out, white in the middle with it in."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            away = math.hypot(x - 7.5, y - 7.5) / 10.6
            grid = 1.1 if (x + y) % 4 == 0 or (x - y) % 4 == 0 else 1
            if lit:
                shade = [min(255, round(c * grid * (1.15 - 0.25 * away) + 190 * max(0, 0.75 - 1.6 * away))) for c in colour]
            else:
                shade = [round(c * grid * (0.42 - 0.12 * away) + 10) for c in colour]
            px[x, y] = (*shade, 255)
    dots(img, tuple(min(255, c + (60 if lit else 90)) for c in img.getpixel((4, 4))[:3]) + (255,), (4, 4), (5, 4), (4, 5))
    return img


def setter() -> Image.Image:
    """A slot for the lever with a scale of ten beside it; the lever itself is drawn by the game."""
    img = front('wall_setter', label=False)
    rect(img, 1, 1, 14, 12, GREY['6'])
    rect(img, 2, 2, 13, 11, CARD)
    rect(img, 7, 2, 8, 11, GREY['7'])
    for k in range(6):  # from y = 12 (shut) to y = 2 (open)
        y = 11 - round(k * 9 / 5)
        rect(img, 10, y, 12 if k in (0, 5) else 11, y, MARK)
        rect(img, 4 if k not in (0, 5) else 3, y, 5, y, MARK)
    rect(img, 2, 13, 13, 14, BRASS)
    rect(img, 3, 13, 12, 13, CARD)
    return img


def events() -> Image.Image:
    """Several traces under one another on one sheet, and the red line across them all where it began."""
    img = front('event_recorder')
    rect(img, 1, 1, 14, 11, GREY['6'])
    rect(img, 2, 2, 13, 10, CARD)
    for y in (4, 7):
        rect(img, 2, y, 13, y, RULE)
    for x, y in ((2, 3), (3, 3), (4, 3), (5, 3), (6, 3), (7, 3), (8, 3), (9, 2), (10, 2), (11, 2), (12, 2), (13, 2)):
        dots(img, INK, (x, y))
    for x, y in ((2, 5), (3, 5), (4, 5), (5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (11, 6), (12, 6), (13, 6)):
        dots(img, INK, (x, y))
    rect(img, 2, 9, 11, 9, INK)
    rect(img, 12, 8, 13, 8, INK)
    for y in range(2, 11):
        dots(img, NEEDLE, (9, y))
    return img


def mimic() -> Image.Image:
    img = front('mimic_panel', label=False)
    for x in range(3, 14, 5):
        for y in range(3, 14, 5):
            dots(img, ENAMEL['4'], (x, y))
    return img


def relay_case() -> Image.Image:
    """The glass cover: the coil and its armature behind it."""
    img = Image.new('RGBA', (16, 16), (40, 44, 46, 255))
    rect(img, 0, 0, 15, 0, P['H'])
    rect(img, 0, 15, 15, 15, P['D'])
    for x in range(4, 12):
        rect(img, x, 6, x, 12, (196, 112, 62, 255) if x % 2 else (150, 78, 44, 255))
    rect(img, 3, 5, 12, 5, GREY['2'])
    rect(img, 3, 13, 12, 13, GREY['2'])
    rect(img, 2, 3, 13, 3, P['M'])
    dots(img, P['H'], (12, 2), (3, 2))
    for step in range(5):  # a reflection across the glass
        dots(img, (92, 102, 104, 255), (1 + step, 9 - step), (2 + step, 9 - step))
    return img


def leak_core() -> Image.Image:
    """Japanned board with a ring core on it, both wires through the ring."""
    img = plate(GREY, 'leakage_relay')
    disc(img, 8, 8, 6.4, lambda dx, dy, d: (72, 52, 44, 255) if d > 3.2 else None)
    disc(img, 8, 8, 5.8, lambda dx, dy, d: (150, 96, 58, 255) if d > 3.8 and int((math.atan2(dy, dx) + math.pi) * 9 / math.pi) % 2 else None)
    rect(img, 6, 0, 6, 15, (178, 60, 48, 255))
    rect(img, 9, 0, 9, 15, (52, 66, 80, 255))
    return img


def load_switch() -> Image.Image:
    """A frequency scale, red at the left where it lets go and green at the right where it comes back; the setting plate under it."""
    img = front('load_switch')
    rect(img, 2, 2, 13, 10, GREY['6'])
    rect(img, 3, 3, 12, 9, CARD)
    for k in range(9):
        angle = math.radians(56 - 14 * k)
        dots(img, NEEDLE if k < 4 else (79, 164, 92, 255) if k > 5 else MARK, (int(8 - 5.2 * math.sin(angle)), int(9.4 - 5.2 * math.cos(angle))))
    for step in range(5):
        dots(img, MARK, (int(7.6 + step * 0.5), 8 - step))
    return img


def energy_meter() -> Image.Image:
    """Under glass: the register above, the edge of the aluminium disc turning below, a black mark on it."""
    img = plate(GREY, 'energy_meter')
    rect(img, 2, 1, 13, 14, (44, 40, 42, 255))
    rect(img, 3, 2, 12, 13, (228, 222, 206, 255))
    rect(img, 4, 4, 11, 6, (34, 32, 36, 255))
    for x in (5, 7, 9):
        rect(img, x, 4, x, 6, (232, 228, 214, 255))
    dots(img, NEEDLE, (11, 5))
    rect(img, 3, 9, 12, 10, (174, 182, 188, 255))
    rect(img, 3, 9, 12, 9, (222, 228, 232, 255))
    rect(img, 5, 9, 6, 10, (30, 30, 34, 255))
    rect(img, 7, 7, 8, 8, P['M'])
    rect(img, 7, 11, 8, 12, P['M'])
    dots(img, P['H'], (3, 13), (12, 13))
    return img


def insulation_tester() -> Image.Image:
    """A dark wooden box with a scale under glass and a crank at the side, two leads."""
    key = {'.': (0, 0, 0, 0), 'k': K, 'w': (118, 74, 46, 255), 'W': (150, 98, 60, 255), 'd': (84, 52, 34, 255), 'c': CARD, 's': MARK, 'n': NEEDLE,
           'm': P['L'], 'M': P['M'], 'g': (58, 58, 66, 255), 'r': P['R'], 'b': (52, 46, 50, 255)}
    return paint(key, art(
        '................',
        '...kkkkkkkkk....',
        '..kWWWWWWWWWk...',
        '..kWcccccccwk...',
        '..kWcscscscwk...',
        '..kWccccnccwk...',
        '..kWcccnccdwkmm.',
        '..kWccnccccwkgm.',
        '..kWwwwwwwwwkgm.',
        '..kwMwwwwwMdMMm.',
        '..kwwwwwwwwdkgm.',
        '..kdddddddddk.g.',
        '...kkrkkkbkk....',
        '.....r...b......',
        '...rrr...bbb....',
        '..r.........b...'))


def blocks() -> dict[str, Image.Image]:
    found = {f'wall_meter_{state}': meter(state) for state in ('dark', 'lit')}
    for name, colour in LENSES.items():
        found[f'lens_{name}'] = lens(colour, False)
        found[f'lens_{name}_lit'] = lens(colour, True)
    return {**found, 'wall_side': plate(ENAMEL, 'wall_side'), 'wall_lamp': lamp_plate(), 'wall_button': lamp_plate(), 'wall_setter': setter(), 'event_recorder': events(),
            'mimic_panel': mimic(), 'relay_case': relay_case(), 'leak_core': leak_core(), 'load_switch': load_switch(), 'energy_meter': energy_meter()}


def strips(still: dict[str, Image.Image]) -> dict[str, Image.Image]:
    """Lit and dark by turns, two frames: the lamp that went first."""
    found = {}
    for name, lit, dark in [('wall_meter_flashing', 'wall_meter_lit', 'wall_meter_dark')] + [(f'lens_{c}_flashing', f'lens_{c}_lit', f'lens_{c}') for c in LENSES]:
        strip = Image.new('RGBA', (16, 32))
        strip.paste(still[lit], (0, 0))
        strip.paste(still[dark], (0, 16))
        found[name] = strip
    return found


def main() -> None:
    surfaces, small = blocks(), {'insulation_tester': insulation_tester()}
    for name, img in {**small, **surfaces}.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
    for name, img in small.items():
        save(img, ITEM / f'{name}.png')
    for name, img in surfaces.items():
        save(img, BLOCK / 'control' / f'{name}.png')
    flashing = strips(surfaces)
    for name, img in flashing.items():
        save(img, BLOCK / 'control' / f'{name}.png')
        (BLOCK / 'control' / f'{name}.png.mcmeta').write_text(json.dumps({'animation': {'frametime': 6}}, indent=2) + '\n', encoding='utf-8')
    save(atlas([*small.items(), *surfaces.items()]), PREVIEW / 'atlas_wall.png')
    print(f'{len(small) + len(surfaces) + len(flashing)} control wall textures painted')


if __name__ == '__main__':
    main()

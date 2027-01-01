#!/usr/bin/env python3
"""Paint the textures of the signal instruments (com.trtr.signal, com.trtr.control): wire, heads, recorder, actuator, test leads, strip.

Run:  python scripts/paint_signal_textures.py
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and the preview scripts/_texture_inspect/atlas_signal.png.
The wire is painted in greys: the game tints it with the colour of its sheath. Same input, same output.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from paint_circuit_textures import GREY, P
from paint_electric_group_textures import plate
from paint_lime_group_textures import disc, dots, rect
from paint_m2_textures import art, atlas, pal
from paint_textures import BLOCK, ITEM, K, PREVIEW, paint, save

ENAMEL = pal(_0=(214, 226, 218), _1=(146, 168, 156), _2=(112, 136, 124), _3=(94, 117, 106), _4=(80, 101, 91), _5=(62, 80, 72), _6=(40, 53, 47),
             _7=(20, 28, 24))
CARD, MARK = (246, 241, 224, 255), (64, 58, 56, 255)
NEEDLE = (176, 52, 40, 255)
INK = (43, 63, 140, 255)
RULE = (196, 214, 188, 255)


def wire() -> Image.Image:
    """The sheath: two cores twisted under it show as a slanting swell."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            wave = math.sin((x + 2 * y) * math.pi / 4)
            tone = round(206 + 34 * wave)
            px[x, y] = (tone, tone, tone, 255)
    return img


def case() -> Image.Image:
    """Grey-green enamelled casting, the finish of the instrument makers."""
    return plate(ENAMEL, 'signal_case', edge=False)


def dial() -> Image.Image:
    img = plate(ENAMEL, 'signal_dial', edge=False)
    disc(img, 8, 8, 7.6, lambda dx, dy, d: P['M'] if dx + dy > 0 else P['H'])
    disc(img, 8, 8, 6.6, lambda dx, dy, d: CARD)
    for k in range(9):  # the scale, three quarters of the way round
        angle = math.radians(225 - 270 * k / 8)
        dots(img, MARK, (int(8 + 5.6 * math.cos(angle)), int(8 - 5.6 * math.sin(angle))))
    for step in range(5):
        dots(img, NEEDLE, (int(8 + step * 0.72), int(8 - step * 0.9)))
    rect(img, 7, 8, 8, 8, MARK)
    return img


def clockwork() -> Image.Image:
    """A glass window on the movement: two wheels and the going barrel."""
    img = Image.new('RGBA', (16, 16), (30, 28, 30, 255))
    rect(img, 0, 0, 15, 0, P['M'])
    rect(img, 0, 15, 15, 15, P['D'])
    rect(img, 0, 0, 0, 15, P['M'])
    rect(img, 15, 0, 15, 15, P['D'])

    def wheel(cx, cy, r, teeth):
        def shade(dx, dy, d):
            if d > r - 1:
                return P['L'] if int((math.atan2(dy, dx) + math.pi) * teeth / math.pi) % 2 else None
            if d < 1.2:
                return P['D']
            return P['M'] if d > r - 2 or abs(dx) < 0.8 or abs(dy) < 0.8 else None
        disc(img, cx, cy, r, shade)
    wheel(5.5, 6, 4.5, 9)
    wheel(11.5, 10.5, 3.6, 7)
    dots(img, P['R'], (4, 12), (5, 13))
    return img


def recorder_front(on: bool) -> Image.Image:
    """A wide sheet coming down behind glass, the pen across the top, the last stretch of the curve on it."""
    img = plate(GREY, 'recorder_front')
    rect(img, 1, 1, 14, 14, GREY['6'])
    rect(img, 2, 2, 13, 13, CARD)
    for x in (4, 7, 10):
        rect(img, x + 1, 3, x + 1, 13, RULE)
    for y in (5, 8, 11):
        rect(img, 2, y, 13, y, RULE)
    for y in range(3, 14, 2):  # the sprocket holes
        dots(img, GREY['6'], (2, y), (13, y))
    curve = {4: 9, 5: 9, 6: 8, 7: 6, 8: 6, 9: 7, 10: 7, 11: 5, 12: 5, 13: 6} if on else {9: 7, 10: 7, 11: 5, 12: 5, 13: 6}
    for y, x in curve.items():
        dots(img, INK, (x, y), *(((x + 1, y),) if curve.get(y - 1, x) > x else ()))
    rect(img, 2, 2, 13, 2, GREY['2'])
    rect(img, 9 if on else 3, 2, 9 if on else 3, 3, NEEDLE)
    rect(img, 1, 14, 14, 14, GREY['1'])
    dots(img, (255, 226, 130, 255) if on else (96, 60, 56, 255), (14, 1))
    return img


def positioner_front() -> Image.Image:
    """An opening scale from shut to open with its pointer, and the terminal box under it."""
    img = plate(ENAMEL, 'positioner_front')
    rect(img, 2, 2, 13, 7, GREY['6'])
    rect(img, 3, 3, 12, 6, CARD)
    for x in range(3, 13, 3):
        rect(img, x, 5, x, 6, MARK)
    dots(img, MARK, *((x, 6) for x in range(3, 13)))
    rect(img, 7, 3, 7, 5, NEEDLE)
    rect(img, 3, 10, 12, 13, GREY['5'])
    rect(img, 3, 10, 12, 10, GREY['1'])
    for x in (4, 7, 10):
        rect(img, x, 11, x + 1, 12, P['M'])
        dots(img, P['H'], (x, 11))
    return img


def test_leads() -> Image.Image:
    """A bakelite meter with a wide scale, a red lead and a black one."""
    key = {'.': (0, 0, 0, 0), 'k': K, 'b': (52, 46, 50, 255), 'B': (84, 76, 80, 255), 'c': CARD, 's': MARK, 'n': NEEDLE, 'm': P['L'],
           'r': P['R'], 'R': P['S'], 'g': (60, 62, 72, 255), 't': P['b']}
    return paint(key, art(
        '................',
        '.kkkkkkkkkk.....',
        '.kBBBBBBBBk.....',
        '.kBcccccccbk..t.',
        '.kBcscsccnbk..t.',
        '.kBccccncsbk..r.',
        '.kBcccnccCbk..r.'.replace('C', 'c'),
        '.kBBBBBBBBbk..r.',
        '.kBbmbbbmbbk.rR.',
        '.kBbbbkbbbbk.r..',
        '.kBbbkmkbbbk.r..',
        '.kkbbbkbbbkkrR..',
        '..kkkkkkkkk.r...',
        '...g.......rR...',
        'ttggg....rrR....',
        '....ggrrrR......'))


def chart_strip() -> Image.Image:
    """A torn sheet of ruled paper with a blue trace running up it."""
    img = Image.new('RGBA', (16, 16))
    for y in range(1, 15):
        ragged = {1: (4, 12), 14: (3, 11)}.get(y, (3, 12))
        rect(img, ragged[0], y, ragged[1], y, CARD)
    for x in (5, 8, 11):
        rect(img, x, 2, x, 13, RULE)
    for y in (4, 8, 12):
        rect(img, 3, y, 12, y, RULE)
    for y, x in {2: 9, 3: 9, 4: 10, 5: 10, 6: 8, 7: 7, 9: 5, 10: 5, 11: 6, 12: 6, 13: 5}.items():  # a gap where the line was broken
        dots(img, INK, (x, y))
    shade = (168, 158, 130, 255)
    rect(img, 13, 2, 13, 13, shade)
    rng = Random('strip')
    for x in range(3, 13):  # torn along the bottom
        if rng.random() < 0.5:
            dots(img, shade, (x, 14))
    dots(img, shade, (4, 1), (7, 1), (10, 1))
    return img


def blocks() -> dict[str, Image.Image]:
    return {'wire': wire(), 'case': case(), 'dial': dial(), 'clockwork': clockwork(), 'recorder_front': recorder_front(False),
            'recorder_front_on': recorder_front(True), 'positioner_front': positioner_front()}


def items() -> dict[str, Image.Image]:
    return {'test_leads': test_leads(), 'chart_strip': chart_strip()}


def main() -> None:
    small, surfaces = items(), blocks()
    for name, img in small.items():
        save(img, ITEM / f'{name}.png')
    for name, img in surfaces.items():
        save(img, BLOCK / 'signal' / f'{name}.png')
    for name, img in {**small, **surfaces}.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
    save(atlas([*small.items(), *surfaces.items()]), PREVIEW / 'atlas_signal.png')
    print(f'{len(small) + len(surfaces)} signal textures painted')


if __name__ == '__main__':
    main()

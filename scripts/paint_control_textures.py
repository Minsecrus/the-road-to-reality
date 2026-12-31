#!/usr/bin/env python3
"""Paint the textures of automatic control (com.trtr.control): the two instrument fronts and the program card.

Run:  python scripts/paint_control_textures.py
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and the preview scripts/_texture_inspect/atlas_control.png.
The cases themselves borrow the circuit module's cabinet plate: it is the same sheet-steel box.
Same input, same output.
"""
from __future__ import annotations

from PIL import Image

from paint_circuit_textures import GREY, P
from paint_electric_group_textures import plate
from paint_lime_group_textures import disc, dots, rect
from paint_m2_textures import art, atlas
from paint_textures import BLOCK, ITEM, PREVIEW, paint, save

PEN = (242, 240, 230, 255)
INDEX = (206, 74, 56, 255)
LAMP_OFF = (96, 60, 56, 255)
LAMP_ON = (255, 226, 130, 255)
TRACE = (124, 247, 160, 255)


def controller_front(on: bool) -> Image.Image:
    """A recorder chart with the pen on it and the red setpoint line across, the opening in a bar below."""
    img = plate(GREY, 'controller_front')
    rect(img, 1, 1, 14, 14, GREY['5'])
    rect(img, 2, 2, 14, 14, GREY['2'])
    # the chart window: the pen draws the measurement, the red dashes are the setpoint
    rect(img, 2, 2, 13, 8, GREY['7'])
    rect(img, 3, 3, 12, 7, (18, 32, 24, 255))
    for x in range(3, 13, 2):
        dots(img, INDEX, (x, 5))
    trace = ((3, 7), (4, 7), (5, 6), (6, 5), (7, 4), (8, 4), (9, 5), (10, 5), (11, 5), (12, 5)) if on \
        else ((3, 4), (4, 4), (5, 5), (6, 6), (7, 7), (8, 7), (9, 7), (10, 6), (11, 6), (12, 6))
    dots(img, TRACE, *trace)
    dots(img, PEN, trace[-1])  # the pen itself
    # the opening, shown as a bar in a recessed window, and the output lamp beside it
    rect(img, 2, 10, 13, 12, GREY['7'])
    rect(img, 3, 11, 12, 11, (18, 32, 24, 255))
    rect(img, 3, 11, 9 if on else 5, 11, TRACE)
    rect(img, 2, 13, 3, 14, LAMP_ON if on else LAMP_OFF)
    dots(img, GREY['1'], (5, 14), (8, 14), (11, 14))  # the terminal screws along the bottom
    return img


def sequencer_front(on: bool) -> Image.Image:
    """A slot with the card in it, a column of step lamps and a little window showing the step number."""
    img = plate(GREY, 'sequencer_front')
    rect(img, 1, 1, 14, 14, GREY['5'])
    rect(img, 2, 2, 14, 14, GREY['2'])
    # the card slot across the top, the card's gold edge showing
    rect(img, 3, 3, 12, 4, GREY['7'])
    rect(img, 4, 3, 11, 3, P['M'])
    dots(img, P['H'], (5, 3), (7, 3), (9, 3), (11, 3))
    # the step lamps: a row of eight, one lit while it runs
    for k in range(5):
        x = 3 + k * 2
        rect(img, x, 6, x, 6, LAMP_ON if on and k == 2 else LAMP_OFF)
    # the window with the step number, a green readout when it is running
    rect(img, 3, 8, 12, 11, GREY['7'])
    rect(img, 4, 9, 11, 10, (18, 32, 24, 255))
    if on:
        dots(img, TRACE, (5, 9), (5, 10), (6, 9), (8, 9), (8, 10), (9, 10), (9, 9))
    # the three output terminals along the bottom
    for x in (4, 8, 12):
        dots(img, P['M'], (x, 13), (x, 12))
        dots(img, P['H'], (x, 12))
    return img


def program_card() -> Image.Image:
    """A green board with a gold contact edge and a grid of memory cells, a notch in one corner."""
    key = {'.': (0, 0, 0, 0), 'g': (46, 104, 62, 255), 'G': (32, 76, 48, 255), 'h': (70, 140, 86, 255),
           'a': (250, 226, 146, 255), 'b': (198, 162, 82, 255), 'c': (140, 110, 48, 255),
           'k': (26, 26, 30, 255), 'w': (226, 226, 216, 255), 's': (150, 158, 164, 255)}
    return paint(key, art(
        '................',
        '..hhhhhhhhhhhg..',
        '..hgggggggggGGg.',
        '..hgkkgkkgkkgGg.',
        '..hgkwgkwgkwgGg.',
        '..hggggggggggGg.',
        '..hgkkgkkgkkgGg.',
        '..hgkwgkwgkwgGg.',
        '..hggggggggggGg.',
        '..hgsssssssssGg.',
        '..hggggggggggGg.',
        '..hGGGGGGGGGGGg.',
        '..abababababab..',
        '..cbcbcbcbcbcb..',
        '...cccccccccc...',
        '................'))


def blocks() -> dict[str, Image.Image]:
    return {'controller_front': controller_front(False), 'controller_front_on': controller_front(True),
            'sequencer_front': sequencer_front(False), 'sequencer_front_on': sequencer_front(True)}


def items() -> dict[str, Image.Image]:
    return {'program_card': program_card()}


def main() -> None:
    small, surfaces = items(), blocks()
    for name, img in small.items():
        save(img, ITEM / f'{name}.png')
    for name, img in surfaces.items():
        save(img, BLOCK / 'control' / f'{name}.png')
    for name, img in {**small, **surfaces}.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
    save(atlas([*small.items(), *surfaces.items()]), PREVIEW / 'atlas_control.png')
    print(f'{len(small) + len(surfaces)} control textures painted')


if __name__ == '__main__':
    main()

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


def numeric_front(on: bool) -> Image.Image:
    """A tape reader above with the strip running from reel to reel, the axis readout and a row of push buttons below."""
    img = plate(GREY, 'numeric_front')
    rect(img, 1, 1, 14, 14, GREY['5'])
    rect(img, 2, 2, 14, 14, GREY['2'])
    rect(img, 2, 2, 13, 8, GREY['7'])
    rect(img, 3, 3, 12, 7, (26, 28, 32, 255))
    for x in (4, 11):
        dots(img, (216, 207, 174, 255), (x - 1, 4), (x + 1, 4), (x, 3), (x, 5))
        dots(img, P['M'], (x, 4))
    rect(img, 3, 6, 12, 7, (232, 223, 192, 255))
    for x in range(3, 13):
        if (x * 7 + 3) % 3 != 1:
            dots(img, (58, 52, 42, 255), (x, 6 + x % 2))
    dots(img, (143, 211, 232, 255), (7, 5), (8, 5))
    rect(img, 2, 10, 8, 12, GREY['7'])
    rect(img, 3, 11, 7, 11, TRACE if on else (18, 32, 24, 255))
    if on:
        dots(img, (18, 32, 24, 255), (4, 11), (6, 11))
    dots(img, (88, 161, 113, 255) if not on else (159, 255, 184, 255), (10, 11), (10, 12))
    dots(img, (196, 81, 63, 255), (12, 11), (12, 12))
    dots(img, GREY['1'], (3, 14), (6, 14), (9, 14), (12, 14))
    return img


def robot_paint() -> Image.Image:
    """Shop-floor orange on a casting, chipped along the edges: everything that moves is painted so."""
    import random
    rng = random.Random(61)
    img = Image.new('RGBA', (16, 16), (206, 122, 40, 255))
    for _ in range(70):
        x, y, d = rng.randrange(16), rng.randrange(16), rng.choice((-14, -8, 8, 12))
        dots(img, (206 + d, 122 + d, 40 + d // 2, 255), (x, y), ((x + 1) % 16, y))
    rect(img, 0, 0, 15, 0, (232, 156, 74, 255))
    rect(img, 0, 15, 15, 15, (146, 80, 24, 255))
    for x, y in ((0, 3), (15, 9), (5, 0), (11, 15), (0, 12)):
        dots(img, (122, 118, 112, 255), (x, y))
    return img


def hazard_stripe() -> Image.Image:
    """Black and yellow, slanting."""
    img = Image.new('RGBA', (16, 16), (226, 184, 52, 255))
    for y in range(16):
        for x in range(16):
            if (x + y) % 8 < 4:
                dots(img, (34, 32, 34, 255), (x, y))
    return img


def teach_pendant() -> Image.Image:
    """A grey box for one hand: a red stop button, six keys, a cable coming out below."""
    key = {'.': (0, 0, 0, 0), 'a': (196, 198, 196, 255), 'b': (150, 154, 156, 255), 'c': (98, 102, 108, 255), 'k': (38, 40, 46, 255), 'r': (214, 58, 44, 255), 'R': (146, 32, 26, 255),
           'g': (88, 161, 113, 255), 'y': (232, 196, 88, 255), 'w': (238, 236, 226, 255), 'd': (22, 40, 30, 255), 'l': (124, 247, 160, 255)}
    return paint(key, art(
        '................',
        '...aaaaaaaaab...',
        '...aaarraaaab...',
        '...aarrrRaabb...',
        '...aaaRRaaabc...',
        '...akkkkkkabc...',
        '...akdldlkabc...',
        '...akkkkkkabc...',
        '...agawayaabc...',
        '...aaaaaaaabc...',
        '...awawawaabc...',
        '...aaaaaaaabc...',
        '...bbbbbbbbcc...',
        '....cccccccc....',
        '.......kk.......',
        '......kk........'))


def gripper(kind: str) -> Image.Image:
    """The wrist flange above and what holds on below it."""
    key = {'.': (0, 0, 0, 0), 'a': (206, 212, 214, 255), 'b': (158, 166, 170, 255), 'c': (104, 112, 118, 255), 'd': (62, 68, 74, 255), 'o': (222, 140, 56, 255), 'O': (160, 92, 30, 255),
           'k': (34, 32, 36, 255), 'K': (62, 58, 64, 255), 'm': (196, 110, 58, 255), 'M': (232, 158, 96, 255), 'n': (136, 70, 36, 255)}
    top = ('......aabb......', '......abbc......', '....ooooooOO....', '....ooooooOO....')
    rows = {
        'jaws': ('...abbbbbbbcc...', '...abbbbbbbcd...', '..abb......bcd..', '..abb......bcd..', '..abb......bcd..', '..abb......bcd..', '..abbb....bbcd..', '...bbbb..bbcd...', '....bcb..bcd....', '....ccd..ccd....'),
        'suction': ('......abbc......', '......abbc......', '.....abbbcc.....', '.....kkkkkk.....', '......KKKk......', '.....kKKKKk.....', '......KKKk......', '....kKKKKKKk....', '...kKKKKKKKKk...', '..kkkkkkkkkkkk..'),
        'magnet': ('......abbc......', '....abbbbbcd....', '...abbbbbbbcd...', '...mMmMmMmMmn...', '...nmMmMmMmMn...', '...mMmMmMmMmn...', '...nmMmMmMmMn...', '...abbbbbbbcd...', '..aabbbbbbbccd..', '..bbbbbbbbbccd..'),
    }[kind]
    return paint(key, art('................', *top, *rows, '................'))


def memory_board() -> Image.Image:
    """Four memory chips on a board, a battery in its clip beside them."""
    key = {'.': (0, 0, 0, 0), 'g': (46, 104, 62, 255), 'G': (32, 76, 48, 255), 'h': (70, 140, 86, 255),
           'a': (250, 226, 146, 255), 'b': (198, 162, 82, 255), 'c': (140, 110, 48, 255),
           'k': (26, 26, 30, 255), 'K': (52, 52, 60, 255), 's': (196, 200, 204, 255), 'z': (140, 146, 152, 255), 'r': (178, 64, 48, 255)}
    return paint(key, art(
        '................',
        '.hhhhhhhhhhhhhg.',
        '.hgggggggggggGg.',
        '.hskKkgskKkgrGg.',
        '.hgkkkggkkkgrGg.',
        '.hskkkgskkkgsGg.',
        '.hggggggggggsGg.',
        '.hskKkgskKkgsGg.',
        '.hgkkkggkkkgzGg.',
        '.hskkkgskkkgzGg.',
        '.hggggggggggbGg.',
        '.hGGGGGGGGGGGGg.',
        '..ababababababa.',
        '..cbcbcbcbcbcbc.',
        '................',
        '................'))


def punched_tape() -> Image.Image:
    """A small roll of paper tape with its end hanging out, rows of holes across it."""
    key = {'.': (0, 0, 0, 0), 'a': (250, 244, 222, 255), 'b': (226, 216, 184, 255), 'c': (190, 178, 142, 255), 'd': (142, 128, 94, 255), 'o': (64, 54, 40, 255)}
    return paint(key, art(
        '................',
        '....cbbbbc......',
        '...baaaaaabc....',
        '..baabbbbaabc...',
        '..babcddcbabc...',
        '..babdoodbabc...',
        '..babdoodbabcd..',
        '..babcddcbabcd..',
        '..baabbbbaabcd..',
        '...baaaaaabcdd..',
        '...cbaoaoaobbbc.',
        '....cbbaoaaoaaab',
        '.....dcbboabaoab',
        '.......dccbbaaab',
        '..........ddccc.',
        '................'))


def blocks() -> dict[str, Image.Image]:
    return {'controller_front': controller_front(False), 'controller_front_on': controller_front(True),
            'sequencer_front': sequencer_front(False), 'sequencer_front_on': sequencer_front(True),
            'numeric_front': numeric_front(False), 'numeric_front_on': numeric_front(True),
            'robot_paint': robot_paint(), 'hazard_stripe': hazard_stripe()}


def items() -> dict[str, Image.Image]:
    return {'program_card': program_card(), 'memory_board': memory_board(), 'punched_tape': punched_tape(), 'teach_pendant': teach_pendant(),
            'jaw_gripper': gripper('jaws'), 'suction_gripper': gripper('suction'), 'magnet_gripper': gripper('magnet')}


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

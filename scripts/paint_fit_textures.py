#!/usr/bin/env python3
"""Paint the items of scripts/generate_x_fit_data.py: the micrometer and the double-ended plug gauge.

Run:  python scripts/paint_fit_textures.py
"""
from __future__ import annotations

from paint_textures import ITEM, K, paint, rows, save

STEEL = {'k': K, 'h': (226, 230, 232, 255), 'l': (188, 194, 198, 255), 'm': (146, 152, 158, 255), 'd': (104, 110, 118, 255),
         'b': (214, 176, 88, 255), 'c': (172, 132, 58, 255), 'e': (126, 94, 40, 255), 'r': (168, 62, 50, 255)}
MICROMETER = rows(
    "................",
    "................",
    "..kkkkkk........",
    ".khlllllk.......",
    ".klmkkkmdk......",
    ".klk...kmk......",
    ".khkkk.klkkkkkk.",
    ".klmlk.kbcbcbhk.",
    ".klmdk.kcecebmk.",
    ".klkkk.kkkkkkkk.",
    ".klk...kmk......",
    ".klmkkkmdk......",
    ".kmmmmmddk......",
    "..kkkkkkk.......",
    "................",
    "................",
)
GAUGE = rows(
    "................",
    "...........kkk..",
    "..........khllk.",
    ".........khllmk.",
    ".........kllmdk.",
    "........kkrmdk..",
    ".......kcbkrk...",
    "......kcbebkk...",
    ".....kcbebek....",
    "....kcbebek.....",
    "..kkkbebek......",
    ".khllkbek.......",
    "khlllmkk........",
    "kllllmdk........",
    "klllmdk.........",
    ".kkkkk..........",
)

FIXTURE = rows(
    "................",
    "................",
    "..kkk......kkk..",
    "..kek......kek..",
    "..kckkkkkkkkck..",
    "..kchhhhhhhhck..",
    "..kkkkkkkkkkkk..",
    "..kbk......kbk..",
    "..kek..kk..kek..",
    ".kkekkkllkkkekk.",
    ".khlllllllllllk.",
    ".klmmmmmmmmmmdk.",
    ".klmdkmmmmkdmdk.",
    ".kmddddddddddk..",
    "..kkkkkkkkkkk...",
    "................",
)

if __name__ == '__main__':
    save(paint(STEEL, FIXTURE), ITEM / 'fixture.png')
    save(paint(STEEL, MICROMETER), ITEM / 'micrometer.png')
    save(paint(STEEL, GAUGE), ITEM / 'limit_gauge.png')

#!/usr/bin/env python3
"""Paint the items of scripts/generate_x_matter_data.py: what is left of a spoilt flint, and the tag a batch is known by.

Run:  python scripts/paint_matter_textures.py
"""
from __future__ import annotations

from paint_textures import FLINT, ITEM, K, paint, rows, save

CHIPS = rows(
    "................",
    "................",
    "..........kk....",
    "...kk....khlk...",
    "..khlk...klmdk..",
    "..klmdk...kmdk..",
    "...kmdk....kk...",
    "....kk..........",
    "........kkk.....",
    "..kk...khhlk....",
    ".khlk..klmmdk...",
    ".klmdk..kmddk...",
    "..kddk...kkk....",
    "...kk...........",
    "................",
    "................",
)
TAG = {'k': K, 'p': (236, 222, 184, 255), 'q': (216, 198, 154, 255), 'r': (186, 164, 118, 255), 'i': (92, 78, 62, 255), 's': (160, 126, 74, 255),
       't': (122, 92, 50, 255)}
LABEL = rows(
    "................",
    "..........ss....",
    ".........s..s...",
    "........st..t...",
    ".......kks.t....",
    "......kpkkt.....",
    ".....kppqqk.....",
    "....kppipqqk....",
    "...kppippiqrk...",
    "..kppippiqrk....",
    "..kqippiqrk.....",
    "...kqpiqrk......",
    "....kqqrk.......",
    ".....krk........",
    "......k.........",
    "................",
)

if __name__ == '__main__':
    save(paint(FLINT, CHIPS), ITEM / 'flint_chips.png')
    save(paint(TAG, LABEL), ITEM / 'sample_tag.png')

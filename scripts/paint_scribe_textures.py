#!/usr/bin/env python3
"""Paint the textures of the scribe (docs/048).

Run:  python scripts/paint_scribe_textures.py
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/item/. Same input, same output.
"""
from __future__ import annotations

from PIL import Image

from paint_forge_group_textures import outline
from paint_m2_textures import art, pal
from paint_textures import ITEM, paint, save

# Soot black with a blue sheen, gilt characters, the grey of a ground-down end.
INK = pal(h=(118, 122, 140), l=(78, 80, 96), m=(52, 53, 66), d=(34, 34, 44), v=(24, 23, 31),
          G=(244, 206, 98), g=(196, 146, 52), a=(150, 148, 156), b=(104, 103, 114))


def ink_stick() -> Image.Image:
    """A pressed cake lying slantwise, two gilt characters on its face, the lower end worn on the stone."""
    return outline(paint(INK, art(
        '................',
        '..........hl....',
        '.........hllm...',
        '........hlGllm..',
        '.......hlGmGlmd.',
        '......hllgGgmdv.',
        '.....hllllgmdv..',
        '....hllGllmdv...',
        '...hllGgGmdv....',
        '..hllGmGmdv.....',
        '..alllgmdv......',
        '..aabllmv.......',
        '...babbv........',
        '....bbv.........',
        '................',
        '................')))


def main() -> None:
    save(ink_stick(), ITEM / 'ink_stick.png')


if __name__ == '__main__':
    main()

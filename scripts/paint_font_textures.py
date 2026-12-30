"""Reaction arrows of the font trtr:chem (assets/trtr/font/chem.json, written by generate_x_knowledge_data.py).

One row of cells, in the order of the font's `chars`: heated, catalysed, catalysed and heated. White on
transparent: the game multiplies the glyph by the text colour. The plain arrow is the vanilla one.
"""
from pathlib import Path

from PIL import Image

CELL_W, CELL_H, SHAFT = 17, 10, 5      # the shaft lies on row 5; the font's ascent of 8 puts the baseline under row 7
TRIANGLE = ['..#..', '.#.#.', '#####']
CAT = ['###..#..###', '#...#.#..#.', '#...###..#.', '###.#.#..#.']
OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr/textures/font/chem.png'


def stamp(image, rows, x, y):
    for dy, row in enumerate(rows):
        for dx, dot in enumerate(row):
            if dot == '#':
                image.putpixel((x + dx, y + dy), (255, 255, 255, 255))


sheet = Image.new('RGBA', (CELL_W * 3, CELL_H), (0, 0, 0, 0))
for index, marks in enumerate(([(TRIANGLE, 4, 1)], [(CAT, 1, 0)], [(CAT, 1, 0), (TRIANGLE, 4, 7)])):
    left = index * CELL_W
    stamp(sheet, ['#' * 16], left, SHAFT)
    stamp(sheet, ['#..', '.#.', '..#', '.#.', '#..'], left + 13, SHAFT - 2)
    for rows, x, y in marks:
        stamp(sheet, rows, left + x, y)
OUT.parent.mkdir(parents=True, exist_ok=True)
sheet.save(OUT)
print('Reaction arrows painted.')

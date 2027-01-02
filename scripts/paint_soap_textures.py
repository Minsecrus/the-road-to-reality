#!/usr/bin/env python3
"""Paint what generate_x_life_soap_data.py asks for (docs/020): a cake of boiled soap, and the brine of a pickling crock.

Run:  python scripts/paint_soap_textures.py
16x16 RGBA, deterministic.
"""

from __future__ import annotations

import random

from PIL import Image

from paint_textures import BLOCK, ITEM, save

# ---- a cake of soap: a cut block of cream curd soap, the faces a little marbled, the top edge catching the light
CREAM = (232, 224, 198)
SHADE = (196, 186, 158)
EDGE = (166, 156, 130)
LIGHT = (246, 242, 226)

rng = random.Random('soap cake')
cake = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(16):
        # a bar lying face on: 12 wide, 9 tall, corners knocked off
        if not (2 <= x <= 13 and 4 <= y <= 12):
            continue
        corner = (x in (2, 13)) and (y in (4, 12))
        if corner:
            continue
        outline = x in (2, 13) or y in (4, 12)
        top = y in (5, 6) and 3 <= x <= 12
        base = EDGE if outline else LIGHT if top else CREAM if rng.random() > 0.22 else SHADE
        lift = rng.randint(-6, 6)
        cake.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in base), 255))
save(cake, ITEM / 'soap.png')

# ---- the brine of a pickling crock seen from above: cloudy green-grey with the cabbage showing through
rng = random.Random('crock brine')
brine = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        base = (142, 158, 106) if rng.random() < 0.3 else (124, 136, 104)
        lift = rng.randint(-8, 8)
        brine.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in base), 255))
save(brine, BLOCK / 'brewing_crock_brine.png')

# ---- the same crock when the pickles are ready: the brine gone cloudy-yellow, the vegetables pale
rng = random.Random('crock pickle')
done = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        base = (200, 194, 126) if rng.random() < 0.35 else (176, 172, 108)
        lift = rng.randint(-8, 8)
        done.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in base), 255))
save(done, BLOCK / 'brewing_crock_pickle.png')

# ---- a heap of pickled roots: pale yellow-green pieces, wet-looking
rng = random.Random('pickles')
heap = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(16):
        if not (3 <= x <= 12 and 5 <= y <= 13):
            continue
        if (x in (3, 12) and y in (5, 13)):
            continue
        piece = (x // 3 + y // 3) % 2
        base = (196, 190, 116) if piece else (168, 176, 104)
        if x in (3, 12) or y in (5, 13):
            base = (120, 120, 74)
        lift = rng.randint(-10, 10)
        heap.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in base), 255))
save(heap, ITEM / 'pickles.png')

# ---- the same crock gone slimy: the wrong germs won, a grey film on top
rng = random.Random('crock slime')
slime = Image.new('RGBA', (16, 16))
for y in range(16):
    for x in range(16):
        base = (150, 146, 128) if rng.random() < 0.4 else (118, 118, 102)
        lift = rng.randint(-6, 6)
        slime.putpixel((x, y), (*(max(0, min(255, c + lift)) for c in base), 255))
save(slime, BLOCK / 'brewing_crock_slime.png')

print('Soap and pickle textures painted.')

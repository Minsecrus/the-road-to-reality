#!/usr/bin/env python3
"""Paint the petroleum textures: the reservoir rocks and surface signs (block) and the drilling and oiling
gear (item). Run:  python scripts/paint_petroleum_textures.py
Writes 16x16 RGBA PNGs under assets/trtr/textures and a preview sheet at scripts/_texture_inspect/atlas_petroleum.png."""
from __future__ import annotations

from random import Random

from PIL import Image

from paint_textures import BLOCK, CLEAR, ITEM, PREVIEW, save

K = (24, 20, 16, 255)


def pal(**colors):
    return {key.lstrip('_'): (*rgb, 255) for key, rgb in colors.items()}


SAND = pal(_1=(216, 200, 160), _2=(196, 178, 136), _3=(170, 150, 110), _4=(140, 120, 86))
OIL = pal(_1=(66, 56, 40), _2=(48, 40, 28), _3=(34, 28, 20), _4=(22, 18, 12))
TAR = pal(_1=(70, 66, 62), _2=(48, 46, 44), _3=(34, 32, 31), _4=(24, 23, 22), _5=(96, 92, 86))
STEEL = pal(h=(200, 206, 214), l=(150, 158, 170), m=(104, 112, 126), d=(66, 72, 84), k=(38, 42, 50))
COPPER = pal(h=(238, 180, 130), l=(204, 136, 84), m=(164, 100, 56), d=(118, 68, 36), k=(70, 40, 22))
WOOD = pal(h=(196, 148, 86), l=(158, 110, 54), m=(118, 78, 34), d=(80, 50, 20), k=(48, 30, 12))
WAX = pal(h=(248, 244, 228), l=(234, 226, 198), m=(212, 200, 164), d=(180, 166, 128), k=(130, 118, 88))


def grid(rows, palette):
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y, row in enumerate(rows):
        for x, letter in enumerate(row):
            if letter != '.':
                img.putpixel((x, y), palette[letter])
    return img


def oil_sandstone():
    """Sandstone with bitumen soaked into the pore space: tan grains, dark patches that join up."""
    rng = Random('oil sandstone')
    img = Image.new('RGBA', (16, 16), SAND['2'])
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), SAND[rng.choice('11223')])
    for _ in range(9):  # soaked patches, drawn as blobby runs
        x, y = rng.randrange(16), rng.randrange(16)
        for _ in range(rng.randint(5, 10)):
            img.putpixel((x % 16, y % 16), OIL[rng.choice('2233')])
            if rng.random() < 0.6:
                img.putpixel(((x + 1) % 16, y % 16), OIL[rng.choice('1223')])
            x, y = x + rng.choice((-1, 0, 1)), y + rng.choice((0, 1))
    return img


def gas_sandstone():
    """Pale porous sandstone: the gas cap. Light grains with open pin-prick pores."""
    rng = Random('gas sandstone')
    img = Image.new('RGBA', (16, 16), SAND['1'])
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), SAND[rng.choice('111223')])
    for _ in range(14):
        img.putpixel((rng.randrange(16), rng.randrange(16)), SAND['4'])
    return img


def natural_asphalt():
    """Weathered pitch: near-black, a dull sheen where it flowed, dusty cracks."""
    rng = Random('asphalt')
    img = Image.new('RGBA', (16, 16), TAR['3'])
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), TAR[rng.choice('23334')])
    for _ in range(4):  # the sheen: short horizontal glints
        x, y = rng.randrange(13), rng.randrange(16)
        for dx in range(rng.randint(2, 3)):
            img.putpixel((x + dx, y), TAR['5' if dx == 0 else '1'])
    for _ in range(3):  # dusty cracks
        x, y = rng.randrange(16), rng.randrange(16)
        for _ in range(5):
            img.putpixel((x % 16, y % 16), TAR['4'])
            x, y = x + rng.choice((-1, 0, 1)), y + 1
    return img


def asphalt_road():
    """Rolled road metal: grey chippings in a black binder, lighter and more even than the raw pitch."""
    rng = Random('road')
    img = Image.new('RGBA', (16, 16), TAR['2'])
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), TAR[rng.choice('1223')])
    for _ in range(18):
        img.putpixel((rng.randrange(16), rng.randrange(16)), TAR['5'])
    return img


def gas_seep():
    """Cracked scorched ground, the fissures dark: gas comes up through them."""
    rng = Random('seep')
    img = Image.new('RGBA', (16, 16), (142, 134, 120, 255))
    shades = [(158, 150, 134, 255), (142, 134, 120, 255), (124, 116, 102, 255)]
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), shades[rng.randrange(3)])
    for start in ((3, 1), (9, 0), (13, 4)):
        x, y = start
        while y < 16:
            img.putpixel((x % 16, y), (52, 46, 40, 255))
            if rng.random() < 0.5:
                img.putpixel(((x + 1) % 16, y), (84, 76, 66, 255))
            x, y = x + rng.choice((-1, 0, 1)), y + 1
    for dx, dy in ((6, 7), (7, 8), (8, 7), (7, 6)):  # the scorched mouth
        img.putpixel((dx, dy), (36, 30, 26, 255))
    return img


def oil_stream():
    """The gusher and the flow at the wellhead: streaks of dark oil with a few glints."""
    rng = Random('gusher')
    img = Image.new('RGBA', (16, 16), OIL['3'])
    for x in range(16):
        for y in range(16):
            img.putpixel((x, y), OIL[rng.choice('2333442' if x % 3 else '3344')])
    for _ in range(6):
        x, y = rng.randrange(16), rng.randrange(14)
        img.putpixel((x, y), OIL['1'])
        img.putpixel((x, y + 1), OIL['2'])
    return img


DRILL_PIPE = [
    '............kk..',
    '...........khhk.',
    '..........khllk.',
    '.........khllmk.',
    '........khllmk..',
    '.......khllmk...',
    '......kkllmkk...',
    '.....kdhlmmdk...',
    '....kdhllmdk....',
    '...kkhllmkk.....',
    '...khllmk.......',
    '..khllmk........',
    '.khllmk.........',
    '.khlmk..........',
    '.kmmk...........',
    '..kk............']

DRILL_BIT = [
    '................',
    '....khhhhlk.....',
    '....klllllk.....',
    '...kdmmmmmdk....',
    '...klllllllk....',
    '...khlmhlmhk....',
    '...kmlmmlmlk....',
    '....klmklmk.....',
    '....kmlkmlk.....',
    '....kdmkdmk.....',
    '.....kmkkmk.....',
    '.....kdk.kdk....',
    '......k...k.....',
    '................',
    '................',
    '................']

PUMP_JACK = [
    '................',
    '..hk............',
    '.khhhhhhhhhk....',
    '.kmmmmlmmmmmk...',
    '..kk..klk..kk...',
    '..kdk.klk..sk...',
    '.....kllk..sk...',
    '....klmlk..sk...',
    '....klmlk..sk...',
    '...klmmlk..sk...',
    '...klmlk...sk...',
    '..klmmlk....k...',
    '..kllllk........',
    '.kmmmmmmk.......',
    '.kddddddk.......',
    '................']

OIL_CAN = [
    '................',
    '......kk........',
    '.....klhk.......',
    '.....klk........',
    '....klk.........',
    '....kmk.........',
    '...klk..........',
    '...kmk....kkk...',
    '..khhlk..khhk...',
    '.khllllkklldk...',
    '.khlllllllmdk...',
    '.klllmmmmmmdk...',
    '.klmmmmdddddk...',
    '..kddddddddk....',
    '...kkkkkkkk.....',
    '................']

MINERAL_OIL = [
    '................',
    '................',
    '.....kkkkkk.....',
    '....ksshhssk....',
    '....kkkkkkkk....',
    '...kshhhhhlsk...',
    '...kshhhhllsk...',
    '...kshhhlllsk...',
    '...kshhllllsk...',
    '...kshlllllsk...',
    '...ksllllllsk...',
    '...kslllllmsk...',
    '....ksmmmmsk....',
    '.....kkkkkk.....',
    '................',
    '................']

PARAFFIN_WAX = [
    '................',
    '................',
    '...kkkkkkkkk....',
    '..khhhhhhhhlk...',
    '..khhhhhhhllk...',
    '..khhhhhhlllk...',
    '..klhhhhllllk...',
    '..kllllllllmk...',
    '..klllllllmmk...',
    '..klllllmmmdk...',
    '..kmllmmmmmdk...',
    '..kmmmmmmdddk...',
    '...kkkkkkkkk....',
    '................',
    '................',
    '................']


def asphalt_item():
    rows = [
        '................',
        '................',
        '.....kkkkk......',
        '....k3223kk.....',
        '...k322235kk....',
        '..k33223333k....',
        '..k52333334k....',
        '.k3333433344k...',
        '.k3344344444k...',
        '.k4434444444k...',
        '..k444444444k...',
        '..kk4444444k....',
        '....kkkkkkk.....',
        '................',
        '................',
        '................']
    return grid(rows, {**TAR, 'k': K})


def oil_sand_item():
    rng = Random('oil sand item')
    rows = [
        '................',
        '................',
        '................',
        '......kkk.......',
        '....kk221kk.....',
        '...k2232122k....',
        '..k223322312k...',
        '..k332233223k...',
        '.k33244323332k..',
        '.k42334432343k..',
        '.k44343344434k..',
        '..kkkkkkkkkkk...',
        '................',
        '................',
        '................']
    img = grid(rows, {**OIL, '1': SAND['1'], '2': OIL['2'], '3': OIL['3'], '4': OIL['4'], 'k': K})
    # tan grains showing through the tar
    for _ in range(10):
        x, y = rng.randrange(3, 13), rng.randrange(5, 11)
        if img.getpixel((x, y))[3]:
            img.putpixel((x, y), SAND[rng.choice('12')])
    return img


def preview(painted):
    scale, cell = 4, 16 * 4
    sheet = Image.new('RGBA', (cell * 6, cell * ((len(painted) + 5) // 6)), (90, 90, 100, 255))
    for index, img in enumerate(painted.values()):
        shown = img.resize((cell, cell), Image.NEAREST)
        sheet.paste(shown, (index % 6 * cell, index // 6 * cell), shown)
    return sheet


def main():
    blocks = {
        'oil_sandstone': oil_sandstone(),
        'gas_sandstone': gas_sandstone(),
        'natural_asphalt': natural_asphalt(),
        'asphalt_road': asphalt_road(),
        'gas_seep': gas_seep(),
        'oil_stream': oil_stream(),
    }
    items = {
        'drill_pipe': grid(DRILL_PIPE, {**STEEL, 'k': K}),
        'drill_bit': grid(DRILL_BIT, {**STEEL, 'k': K}),
        'pump_jack': grid(PUMP_JACK, {**WOOD, 's': STEEL['l'], 'k': K}),
        'oil_can': grid(OIL_CAN, {**COPPER, 'k': K}),
        'paraffin_wax': grid(PARAFFIN_WAX, {**WAX, 'k': K}),
        'mineral_oil': grid(MINERAL_OIL, {'h': (240, 220, 160, 255), 'l': (216, 188, 116, 255), 'm': (178, 146, 80, 255),
                                          's': STEEL['l'], 'k': K}),
        'asphalt': asphalt_item(),
        'oil_sand': oil_sand_item(),
    }
    for name, img in blocks.items():
        save(img, BLOCK / f'{name}.png')
    for name, img in items.items():
        save(img, ITEM / f'{name}.png')
    save(preview({**blocks, **items}), PREVIEW / 'atlas_petroleum.png')
    print(f'{len(blocks) + len(items)} petroleum textures painted')


if __name__ == '__main__':
    main()

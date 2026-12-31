#!/usr/bin/env python3
"""Paint the textures of the internal combustion engines and the motor vehicles.

Run:  python scripts/paint_engine_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_engine.png. Same input, same output.
"""
from __future__ import annotations

from random import Random

from PIL import Image

from paint_gaps_early_textures import draw
from paint_life_textures import ramp
from paint_m2_textures import atlas, paint
from paint_textures import BLOCK, ITEM, PREVIEW, save

STEEL = ((226, 232, 240), (176, 184, 198), (126, 134, 150), (84, 90, 106), (50, 54, 68))
CAST = ((132, 136, 146), (100, 104, 114), (74, 77, 87), (54, 56, 66), (36, 37, 46))
# Brass a-d, copper p-s, red paint R-T, white porcelain w v u, black K k, leather L M N, wood O P Q.
KIT = dict(a=(252, 226, 134), b=(222, 178, 82), c=(172, 126, 52), d=(112, 78, 34), p=(255, 186, 140), q=(216, 126, 78), r=(162, 84, 50), s=(100, 48, 32),
           R=(214, 72, 52), S=(166, 42, 36), T=(108, 24, 28), w=(252, 250, 244), v=(222, 220, 214), u=(178, 176, 174), K=(24, 24, 30), k=(48, 48, 58),
           L=(178, 122, 74), M=(136, 88, 52), N=(94, 58, 36), O=(206, 162, 100), P=(162, 118, 68), Q=(112, 78, 46), e=(120, 190, 220))
S = ramp(*STEEL, **KIT)
C = ramp(*CAST, **KIT)


def piston() -> Image.Image:
    """Crown up, three rings, the rod hanging from the pin."""
    return draw(S, '', '...11111222', '..1112222233', '.122222222334', '.111222223334', '.555555555554', '.122222233344', '.555555555554', '.1222bb233344',
                '.1222bc233344', '..2234433344', '.....1234', '.....1234', '....122344', '....13..34', '....122344')


def magneto() -> Image.Image:
    """A red horseshoe magnet astride a brass-ended armature, the drive spindle on the right."""
    return draw(S, '', '...RRRRRRS', '..RRSSSSSST', '.RRST...RSST', '.RSST...RSST', '.RSSTaabRSST', '.RSSabbbcSST', '.RSSbqpqcSST122', '.RSSbqpqcSST233',
                '.RSSbbbccSST344', '.RSTbccdcSTT', '.1223333333344', '.2333444444455', '..55......55')


def spark_plug() -> Image.Image:
    """Terminal nut, white porcelain, hexagon, thread and the bent earth electrode."""
    return draw(S, '..........ab', '.........abc', '........wvcd', '.......wvu', '......wwvu', '.....wwvu', '....wwvu', '...1bvvu', '..11223u', '.1122334', '..223445',
                '..3.3455', '.1.3.45', '1.1.35', '1..13', '.113')


def carburettor() -> Image.Image:
    """Float chamber on the left, throat with its flange on the right, a brass tap below."""
    return draw(S, '', '...aab', '..aabbc...122', '.aabbbcc.12334', '.abbbbcd.13.35', '.abbbbcdab3.35', '.abbbbcdbb3.35', '.abbbbcdbc3.35', '.abbbbcdcc3.35', '.abbbccd..3.35',
                '.bbbbccd..3.35', '..bcccd..13335', '...bcd....234', '...ab......5', '..aabc', '...cd')


def injection_pump() -> Image.Image:
    """A cast body with three plunger barrels, their pipes bent away at the top."""
    return draw(C, '...pq..pq..pq', '..pq..pq..pq', '..q...q...q', '.ab..ab..ab', '.bc..bc..bc', '.bc..bc..bc', '.12222222223', '.122222222334', '.12b22b22b334', '.12c22c22c334',
                '.122222222344', '.233333333344', '.a3333333333445', 'ab4444444444455', '.c5..5..5..5')


def radiator() -> Image.Image:
    """Honeycomb core in a brass shell, filler cap on top."""
    rows = ['......abc', '.....abbcd', '..aaaaabbbbbc', '.aabbbbbbbbbbc', '.abkKkKkKkKkcd']
    for y in range(6):
        rows.append('.ab' + ('KrKqKrKqK' if y % 2 else 'qKrKqKrKq') + 'cd')
    return draw(S, *rows, '.abkKkKkKkKkcd', '.bbbbbbbbbbccd', '..cc......cd', '..qr......cd')


def starter_motor() -> Image.Image:
    """A round case lying on its side, the solenoid on its back, a pinion at the nose."""
    return draw(C, '', '...1222223', '..122222233', '..233333334', '.11222222223', '1122222222233', '122222222233.ab', '1b2222222333abbc', '1c222222233311cd', '122222222333abbc', '222222223334.cd',
                '.33333333344', '..444444445', '...55...55')


def starter_battery() -> Image.Image:
    """Three cells in a tarred wooden box, lead straps and two terminals."""
    return draw(S, '', '..R........e', '.434......434', '.4334344343334', '.OOOOOOOOOOOOP', '.OPPPPPPPPPPPQ', '.OPQPPPQPPPQPQ', '.OPPPPPPPPPPPQ', '.aaPPPPPPPPPbb',
                '.OPPPPPPPPPPPQ', '.OPPQPPPQPPPPQ', '.OPPPPPPPPPPPQ', '.PQQQQQQQQQQQQ', '.QQ........QQ')


def starting_handle() -> Image.Image:
    """A cranked bar with a turned wooden grip; dogs at the far end."""
    return draw(S, '', '..........OP', '.........OOPQ', '.........OPPQ', '.........OPPQ', '.........PPQQ', '..........23', '..........23', '.....1222223', '.....1333334', '.....23',
                '.....23', '....1223', '....2334', '....3.4')


def leather_tyre() -> Image.Image:
    """Laced leather bands round a rope core, studded with steel rivets."""
    return draw(S, '.....LLLLMM', '...LLMLMLMMMN', '..LM2MMMMM3MNN', '.LMMMMNNNNMMMNN', '.LM2NN....NM3MN', 'LMMMN......NMMMN', 'LMMN........MMNN', 'L2MN........M3NN',
                'LMMN........MMNN', 'MMMN........MMNN', 'MMMMN......MMMNN', '.M3MMN....MM3NN', '.MMMMMMMMMMMMNN', '..MM3MMNMMN3NN', '...NMNNMNNNNN', '.....NNNNNN')


def tractor_plough() -> Image.Image:
    """Three shares in echelon under a riveted beam."""
    return draw(S, '', '.............R', '...........RSS', '.........RSST', '.......RSST3', '.....RSST.34', '...RSST3..344', '.RSST.34.12344', '.ST3..34412334', '...34.123.234', '...3441233..4',
                '..1234.234', '.12334..4', '.2334', '..34')


def tractor_reaper() -> Image.Image:
    """Reel slats above a toothed cutter bar."""
    return draw(S, '', '.OO..OO..OO..O', '..PP..PP..PP.P', '4444444444444444', '.PP..PP..PP..PP', 'OO..OO..OO..OO', '.3....3....3', '.3....3....3', 'SSSSSSSSSSSSSSS', 'TTTTTTTTTTTTTTT',
                '1.1.1.1.1.1.1.1', '2.2.2.2.2.2.2.2', '3333333333333333', '4.4.4.4.4.4.4.4')


def panel(tones, seed: str) -> Image.Image:
    """Enamelled sheet: one tone with faint clouds and a few chips; tiles both ways."""
    light, base, dark, chip = tones
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16), (*base, 255))
    for tone, count in ((light, 5), (dark, 6)):
        for _ in range(count):
            x, y, w = rng.randrange(16), rng.randrange(16), rng.randrange(2, 6)
            for i in range(w):
                img.putpixel(((x + i) % 16, y), (*tone, 255))
    for _ in range(3):
        img.putpixel((rng.randrange(16), rng.randrange(16)), (*chip, 255))
    return img


def honeycomb() -> Image.Image:
    """The face of a radiator: hexagonal tubes, brass webs between dark holes."""
    key = ramp((226, 186, 104), (176, 134, 66), (118, 86, 44), (34, 28, 30), (16, 14, 20))
    rows = ('1244124412441244', '2455245524552455', '2455245524552455', '4132413241324132')
    return paint(key, tuple((rows[y % 4] if y // 4 % 2 == 0 else rows[y % 4][2:] + rows[y % 4][:2]) for y in range(16)))


def tread() -> Image.Image:
    """Leather bands laced across the tyre, two rows of steel studs."""
    key = ramp((168, 116, 72), (136, 90, 54), (106, 68, 42), (74, 46, 32), n=(198, 204, 214), o=(96, 100, 114))
    rows = ('1111111211111112', '222222232222222', '22n222232n222223', '22o222332o222233', '222222332222n233', '2222n23322222o33', '2222o2332222n233', '3333333333333343')
    return paint(key, tuple(row.ljust(16, '3') for row in rows * 2))


def items() -> dict[str, Image.Image]:
    return {'engine_piston': piston(), 'magneto': magneto(), 'spark_plug': spark_plug(), 'carburettor': carburettor(), 'injection_pump': injection_pump(),
            'radiator': radiator(), 'starter_motor': starter_motor(), 'starter_battery': starter_battery(), 'starting_handle': starting_handle(),
            'leather_tyre': leather_tyre(), 'tractor_plough': tractor_plough(), 'tractor_reaper': tractor_reaper()}


def blocks() -> dict[str, Image.Image]:
    return {'engine_green': panel(((78, 112, 84), (62, 94, 70), (50, 78, 58), (120, 124, 126)), 'engine green'),
            'engine_grey': panel(((130, 138, 142), (110, 118, 124), (92, 100, 106), (62, 62, 66)), 'engine grey'),
            'engine_drab': panel(((128, 122, 88), (108, 103, 74), (90, 85, 62), (66, 60, 48)), 'engine drab'),
            'engine_honeycomb': honeycomb(), 'engine_tread': tread()}


def main() -> None:
    painted = {**items(), **blocks()}
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        save(img, (BLOCK if name in blocks() else ITEM) / f'{name}.png')
    save(atlas(list(painted.items()), scale=16), PREVIEW / 'atlas_engine.png')
    print(f'{len(painted)} engine textures painted')


if __name__ == '__main__':
    main()

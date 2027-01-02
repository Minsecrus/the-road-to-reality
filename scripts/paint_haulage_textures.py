#!/usr/bin/env python3
"""Paint the textures of the cableway, the barge and the packs.

Run:  python scripts/paint_haulage_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_haulage.png. Same input, same output.
"""
from __future__ import annotations

from PIL import Image

from paint_gaps_early_textures import draw
from paint_life_textures import ramp
from paint_m2_textures import atlas, paint, pal
from paint_textures import BLOCK, ITEM, PREVIEW, save

STEEL = ramp((214, 220, 228), (160, 168, 180), (112, 120, 134), (74, 80, 94), (44, 48, 60), r=(190, 150, 96), R=(140, 102, 62))


def wire_rope() -> Image.Image:
    """A flat coil standing on edge, strands slantwise, tied with two bands of cord; the free end sticks out."""
    return draw(STEEL, '', '.....122312', '...1231223123', '..123344443r23', '..23455555Rr31', '.124555..554R12', '.2345......5423', '.1345......5412',
                '.2345......5423', '.3345......5431', '.23rR5....55423', '..2Rr345554433', '..332rR4443312', '...3323342231223', '.....443343.2331')


TARRED = ramp((92, 74, 60), (70, 56, 47), (52, 42, 37), (36, 29, 28), n=(112, 108, 108))
# One strake of four rows: lit upper edge, two rows of grain, the caulked seam; butts and nails apart in neighbouring strakes.
STRAKES = (
    ('1112111112111121', '2223222222322242', '2322223322222342', '4444444444444444'),
    ('1211114112111112', '222232n4n2222322', '3222224222233222', '4444444444444444'),
    ('1111211111141121', '22222322222n4n22', '2233222222242223', '4444444444444444'),
    ('1141111211111211', '2n4n222223222222', '2242223322222332', '4444444444444444'),
)


def barge_hull() -> Image.Image:
    """Tarred strakes running lengthways; tiles both ways."""
    return paint(TARRED, tuple(row for strake in STRAKES for row in strake))


BARGE = {**ramp((92, 74, 60), (66, 53, 45), (44, 36, 33)), **pal(L=(214, 176, 118), M=(178, 138, 86), D=(128, 94, 58), c=(226, 214, 184), C=(190, 174, 140),
                                                                  s=(150, 136, 110), h=(50, 38, 34))}


def barge() -> Image.Image:
    """From the side: long and flat, both ends raked, a towing bitt at either end, a crate and two sacks standing out of the hold."""
    return draw(BARGE, '', '', '', '', '...LLLD', '...MDMD.cC', '...DLDD.CCs.cC', '.L.LMLD.CCs.CCsD', '.LMhhhhhhhhhhhDM', 'LLLLLLLLLLLLLLLM', '1112111121111123', '.22223222222333',
                '..333333333333')


# Half-dried grass: still green in the shade, straw where the light falls.
PLAIT = ramp((222, 206, 122), (190, 176, 86), (150, 146, 64), (108, 112, 46), (70, 76, 34))


def grass_weave() -> Image.Image:
    """Flat plaits over one, under one; each strand two texels wide with a dark gap where it dives. Tiles both ways."""
    rows = ('11234422', '22345331', '34421123', '53312234')
    return paint(PLAIT, tuple((row[shift:] + row[:shift]) * 2 for shift in (0, 4, 2, 6) for row in rows))


TWIG = ramp((196, 168, 112), (152, 116, 68), (104, 76, 44), L=(146, 186, 78), M=(98, 142, 50), D=(62, 98, 36))


def pliant_twig() -> Image.Image:
    """Two slender shoots spreading from one cut end, in young leaf."""
    return draw(TWIG, '', '.......LM', '...LM..1MD', '...MD..2', '....D.12.LM', '......1..MD.LM', '..LM..2..D.1MD', '..MDM12...12D', '....D1..112',
                '.....2.12.MM', '....12.2...LD', '....112', '....12', '...12', '...2')


def empty_back_slot() -> Image.Image:
    """The ghost of a pack in the empty slot, in the grey of the vanilla armour slots."""
    return paint({'#': (85, 85, 85, 255)}, tuple(line.ljust(16, '.') for line in (
        '', '.....######', '....#......#', '..############', '..#..........#', '..#..........#', '..############', '...#........#',
        '...#.#....#.#', '...#.#....#.#', '...#........#', '...#........#', '...#........#', '...##########', '', '')))


CANVAS = ramp((228, 218, 194), (206, 194, 168), (180, 166, 138), (146, 134, 108))


def pack_canvas() -> Image.Image:
    """Heavy woven sailcloth for canvas and framed packs; tiles cleanly."""
    rows = ('12122321' * 2, '23211212' * 2, '12232122' * 2, '32121232' * 2)
    return paint(CANVAS, tuple(rows[y % 4] for y in range(16)))


POUCH = {
    **ramp((174, 118, 72), (140, 88, 52), (104, 62, 36), (68, 38, 22)),
    **pal(
        b=(212, 180, 92), B=(156, 124, 56),           # brass buckle / rivets
        w=(186, 146, 94), W=(132, 96, 56),            # wooden tool handle
        s=(204, 210, 216), S=(144, 152, 162), k=(82, 88, 96),  # metal blade / head
        f=(168, 162, 150), F=(112, 106, 98),          # flint / stone head
    ),
}


def tool_pouch(top_rows: tuple[str, ...]) -> Image.Image:
    """Leather waist tool pouch with brass buckle; top_rows show the active tool handle sticking out."""
    body = (
        '..432222222234',
        '..421111111124',
        '..421b2222b124',
        '..422222222224',
        '..432111111234',
        '..432122221234',
        '..43222bB22234',
        '..433222222334',
        '...4333223334',
        '....44444444',
    )
    return draw(POUCH, *top_rows, *body)


POUCH_EMPTY = ('', '', '', '', '...4332222334', '..433444444334')
POUCH_KNIFE = ('', '..........s', '.........sS', '........sSk', '...4332wW2334', '..4334wW444334')
POUCH_AXE = ('', '.......ssS', '......sSSk', '.......kW', '...4332wW2334', '..4334wW444334')
POUCH_PICK = ('', '.....sSSSSs', '....kS.wW.Sk', '.......wW', '...4332wW2334', '..4334wW444334')
POUCH_HAMMER = ('', '......fFFk', '......fFFk', '.......wW', '...4332wW2334', '..4334wW444334')


def items() -> dict[str, Image.Image]:
    return {
        'wire_rope': wire_rope(),
        'barge': barge(),
        'pliant_twig': pliant_twig(),
        'empty_back_slot': empty_back_slot(),
        'tool_pouch': tool_pouch(POUCH_EMPTY),
        'tool_pouch_knife': tool_pouch(POUCH_KNIFE),
        'tool_pouch_axe': tool_pouch(POUCH_AXE),
        'tool_pouch_pick': tool_pouch(POUCH_PICK),
        'tool_pouch_hammer': tool_pouch(POUCH_HAMMER),
    }


def blocks() -> dict[str, Image.Image]:
    return {'barge_hull': barge_hull(), 'grass_weave': grass_weave(), 'pack_canvas': pack_canvas()}


def main() -> None:
    painted = {**items(), **blocks()}
    for name, img in painted.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        save(img, (BLOCK if name in blocks() else ITEM) / f'{name}.png')
    save(atlas(list(painted.items()), scale=16), PREVIEW / 'atlas_haulage.png')
    print(f'{len(painted)} haulage textures painted')


if __name__ == '__main__':
    main()

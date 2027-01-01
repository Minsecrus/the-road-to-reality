#!/usr/bin/env python3
"""Paint the looks an item takes with its state: ore by grade, slag by what is in it, tools by wear, forgings by heat.

Run:  python scripts/paint_state_textures.py        (after the other paint scripts: wear and heat are derived from theirs)
Writes PNGs under src/main/resources/assets/trtr/textures/item/state/ and a contact sheet at build/looks-items.png, eight times
enlarged on the grey of an inventory slot.

Conventions as in the other paint scripts: 16x16, hand-placed pixels, three to five tones a material, black outline,
light from the top left. States differ in how much is covered, in grain and in outline, never in hue alone.
Which model shows when: scripts/generate_x_zz_looks_data.py; who decides: com.trtr.integration.ItemLooks.
"""
from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw

from paint_m2_textures import MALACHITE, MALACHITE_CHUNK, paint, pal
from state_shapes import BITES, CHIPS, FACE_CRACKS, FORGINGS, MOLDS, TOOLS

ROOT = Path(__file__).resolve().parents[1]
ITEM = ROOT / 'src/main/resources/assets/trtr/textures/item'
SHEET = ROOT / 'build/looks-items.png'
BLACK = (0, 0, 0, 255)
CLEAR = (0, 0, 0, 0)
SPRITES: dict[str, Image.Image] = {}

# ---- ore, in three coverages. Lower case: gangue, upper case: mineral, k outline, x a pore that stays dark.
TONES = {'w': 255, 'h': 236, 'l': 206, 'm': 170, 'd': 134, 'e': 104}
UNTINTED = {'k': BLACK, 'x': (34, 30, 32, 255), 's': (232, 238, 248, 255)}

# The chunk shows its own colours: it is always malachite. h is the lit edge of the brown rock.
CHUNK = {**MALACHITE, 'h': (190, 164, 130, 255)}
MALACHITE_CHUNKS = {
    # A vein a pixel or two wide and a few flecks in brown rock.
    'state/malachite_chunk_poor': (
        '................', '.....kkkk.......', '....kghgkkkk....', '...kghhggggffk..', '..kghhgg12ggffk.', '..khhggg233gffk.',
        '.kghgggggg3ggffk', '.khgg12gfggggffk', 'kghg12334gfgg1fk', 'kgggg344ggfg123k', 'kggfggg4gggg234k', 'kfggg1gggffgg4ek',
        '.kfg234gffkfeek.', '..kkgffgkk.kkk..', '....kkkk........', '................'),
    # Half and half: bands of green with rock between them.
    'state/malachite_chunk_medium': (
        '................', '.....kkkk.......', '....kggfkkkk....', '...kghg112ggfk..', '..kghg11223ggfk.', '..khg1122334gfk.',
        '.kgg11g23344ggfk', '.kg12233g44g12fk', 'kg1223344ggg123k', 'kg233444gfg1223k', 'kgg344ggfgg2334k', 'kfgggg11gffg34ek',
        '.kfgg1223fkfeek.', '..kkf33fkk.kkk..', '....kkkk........', '................'),
    # Green all over, rock only at the foot.
    'state/malachite_chunk_rich': MALACHITE_CHUNK,
}

ORES = {
    # Four broken pieces: a streak in two of them / two of them half green and one all green / green with a barren edge.
    'crushed_ore_poor': (
        '................', '...kk...........', '..kwhk....kk....', '..khhlkk.kwhk...', '.kwhlLMdkkhlmk..', '.khhLMmdkkklmdk.',
        'kwhLMmddk..kddk.', 'khlmmddk.kk.kk..', '.kkkkkk.kwhkk...', '..kk...kwhHLmk..', '.kwhk.kwhHLMmdk.', 'kwhLMkkhhllmmddk',
        'khllMdkkllmmDDek', 'kllmddk.kkmddek.', '.kkkkk...kkkkk..', '................'),
    'crushed_ore_medium': (
        '................', '...kk...........', '..kWHk....kk....', '..kHHLkk.kWHk...', '.kwHLLMdkkHLMk..', '.khhLMMdkkkLMDk.',
        'kwhlLMMDk..kDDk.', 'khlmmMDk.kk.kk..', '.kkkkkk.kwhkk...', '..kk...kwhhlmk..', '.kwhk.kwhHLmmdk.', 'kwhlmkkhHLLMmddk',
        'khllmdkkLLMMDdek', 'kllmddk.kkMDDek.', '.kkkkk...kkkkk..', '................'),
    'crushed_ore_rich': (
        '................', '...kk...........', '..kWHk....kk....', '..kHHLkk.kwhk...', '.kWHLLMDkkhlmk..', '.kHHLMMDkkklmdk.',
        'kWHLLMDDk..kddk.', 'kHLMMDDk.kk.kk..', '.kkkkkk.kWHkk...', '..kk...kWHHLMk..', '.kWHk.kWHHLMMDk.', 'kWHLMkkHHLLMMDDk',
        'kHLLMDkkLLMMddek', 'kLLMDDk.kkmddek.', '.kkkkk...kkkkk..', '................'),
    # What the sieve left: a low heap full of pale grit / a middling one with some / a steep one almost free of it.
    'ore_concentrate_poor': (
        '................', '................', '................', '................', '................', '................', '................',
        '................', '.....kkkkkk.....', '....khWLwHlk....', '...kWHwLHmLMk...', '..kWwHLlHMwLMk..', '.kwHLhLMlLmDMDk.',
        'kHlLwMLMwDMmDEdk', 'kkkkkkkkkkkkkkkk', '................'),
    'ore_concentrate_medium': (
        '................', '................', '................', '................', '................', '......kkkk......', '.....kWHLLk.....',
        '....kWHwLHMk....', '...kWHLHLMLDk...', '...kHlLHLwMDk...', '..kWHLHLMLLMDk..', '.kWHwHLLMLDmMDk.', '.kHLHLMLmMDMDEk.',
        'kHLmMLMLDMDMDEDk', 'kkkkkkkkkkkkkkkk', '................'),
    'ore_concentrate_rich': (
        '................', '................', '................', '.......kk.......', '......kWHk......', '.....kWHLLk.....', '....kWHLHLMk....',
        '....kHWLLMLk....', '...kWHLHLMLDk...', '..kWHwLHMLMDMk..', '..kHWLHLMLMMDk..', '.kWHLHLLMLMDMDk.', '.kHLHLMLmLDMDEk.',
        'kHLLMLMLDMDMDEDk', 'kkkkkkkkkkkkkkkk', '................'),
}

# ---- what comes out of a crucible. Lower case: the slag or the loose grains, upper case: metal, or the gangue among black grains.
SLAGS = {
    # One irregular glassy lump: a mirror-bright glint, conchoidal ridges, gas bubbles.
    'slag': (
        '................', '........kkk.....', '...kkk.khwwk....', '..khwhkhsslmk...', '.khwwllhslllmk..', '.kwllxmlhlmmdkk.',
        'khhlmmhwhlmdddmk', 'khlmmhwllmmdmhdk', '.klmhllxmmdmhddk', '.kmmllmmmdhhdxek', 'kmhhmmmddhmdddek', 'kdmmhhdhhmdddek.',
        '.kdxdmmmdddxek..', '..kkdddkdeeek...', '....kkk.kkkk....', '................'),
    # The same glass, with beads of metal caught in it.
    'slag_prills': (
        '................', '........kkk.....', '...kkk.khwwk....', '..khwhkhsslmk...', '.khWHlxhslllmk..', '.kwHMxmlhlWHdkk.',
        'khhxmmhwhlHMxdmk', 'khlmmhwllmxxmhdk', '.klmhWHMxmdmhddk', '.kmmlHMMxdhhWHek', 'kmWhxxxxdhmdMxek', 'kdMxhhdhhmWddek.',
        '.kdxdmmmdMMxek..', '..kkdddkdexek...', '....kkk.kkkk....', '................'),
    # Never melted: a heap of separate grains, and most of them shine.
    'charge_unmelted': (
        '................', '................', '......kkk.......', '.....kWHLkk.....', '...kkkHMkldk....', '..kldkkklmdekk..', '..kmWHkkkdkkWHk.',
        '.kkkHMklmkkHLMk.', 'kldekkWHkkklMkkk', 'kmdkWHHMkWHkkldk', '.kkkHLMkkHMMkdek', 'kWHklMkklkkkkkkk', 'kHMdkkkldekWHLk.',
        'kLMekWHkdekHMMdk', '.kkkkkkkkkkkkkk.', '................'),
    # Never melted and no metal yet: dull black grains, a few bits of pale gangue, not a glint anywhere.
    'charge_unreduced': (
        '................', '................', '......kkk.......', '.....kdmekk.....', '...kkkdekmek....', '..kmekkkdmeekk..', '..kdeMkkkekkmek.',
        '.kkkkkkmdkkmdek.', 'kmdekdekkkkdekkk', 'kdekkmmekLMkkmdk', '.kkkmdeekkkkkdek', 'kdekdekkmekkdkkk', 'kmeekkkmdeekmdek',
        'kdekLMkdekkdeekk', '.kkkkkkkkkkkkkk.', '................'),
}

# ---- the patches of mineral on the grey chunk of any other ore; 1..4 light to dark, as in paint_geology_textures.py.
PATCH = pal(_1=(255, 255, 255), _2=(226, 226, 226), _3=(182, 182, 182), _4=(128, 128, 128))
ORE_CHUNK_MINERALS = {
    'state/ore_chunk_mineral_poor': (
        '', '', '', '.........23', '..........34', '', '....12', '.....34.......', '...........12', '...........34', '....23', '.....4', '........23', '', '', ''),
    'state/ore_chunk_mineral_rich': (
        '', '', '......122', '....1122.123', '..112223.1223', '..1222334.2234', '.11223344..2334', '.1223344.1.2344', '.223344.122.334',
        '.23344.122234', '..344..1222334', '..4..122233344', '....12223344', '.....3344', '', ''),
}


def put(name: str, img: Image.Image) -> None:
    SPRITES[name] = img


def load(name: str) -> Image.Image:
    return Image.open(ITEM / f'{name}.png').convert('RGBA')


def layer(rows: tuple[str, ...], palette: dict[str, tuple]) -> Image.Image:
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), [(i, len(r)) for i, r in enumerate(rows) if len(r) != 16]
    img = Image.new('RGBA', (16, 16), CLEAR)
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key in palette:
                img.putpixel((x, y), palette[key])
    return img


def grey(upper: bool) -> dict[str, tuple]:
    return {key.upper() if upper else key: (value, value, value, 255) for key, value in TONES.items()}


def sparkling() -> dict[str, tuple]:
    """Grains of metal: a narrow, bright range, so that they stand out of the dull grains by light and not by hue alone."""
    return {key: (value, value, value, 255) for key, value in zip('WHLMDE', (255, 250, 230, 196, 160, 130))}


def three_layers(name: str, rows: tuple[str, ...], specks: dict[str, tuple] | None = None) -> None:
    put(f'state/{name}', layer(rows, grey(False)))
    if any(c.isupper() for row in rows for c in row):
        put(f'state/{name}_specks', layer(rows, specks or grey(True)))
    put(f'state/{name}_outline', layer(rows, UNTINTED))


def at(pairs: str) -> set[tuple[int, int]]:
    return {(int(p[0], 16), int(p[1], 16)) for p in pairs.split()}


def near(p: tuple[int, int], around: int = 4):
    steps = [(1, 0), (-1, 0), (0, 1), (0, -1)] + ([(1, 1), (1, -1), (-1, 1), (-1, -1)] if around == 8 else [])
    return [(p[0] + dx, p[1] + dy) for dx, dy in steps if 0 <= p[0] + dx < 16 and 0 <= p[1] + dy < 16]


def chipped(sprite: Image.Image, cut: set[tuple[int, int]]) -> Image.Image:
    """Take the pixels away, draw the outline along the break and dull the metal beside it."""
    out = sprite.copy()
    solid = lambda p: out.getpixel(p)[3] > 0
    for p in cut:
        out.putpixel(p, CLEAR)
    fresh = {q for p in cut for q in near(p) if solid(q) and out.getpixel(q) != BLACK}
    for p in fresh:
        out.putpixel(p, BLACK)
    for p in {q for p in fresh for q in near(p, 8)} - fresh:
        if solid(p) and out.getpixel(p) != BLACK:
            out.putpixel(p, tuple(v * 4 // 5 for v in out.getpixel(p)[:3]) + (255,))
    for p in sorted({q for p in cut for q in near(p, 8)}):  # a spur of outline left standing with nothing behind it
        beside = [out.getpixel(q) for q in near(p) if solid(q)]
        if solid(p) and out.getpixel(p) == BLACK and len(beside) <= 1 and all(q == BLACK for q in beside):
            out.putpixel(p, CLEAR)
    return out


def bald(sprite: Image.Image, all_gone: bool) -> Image.Image:
    """A file loses its teeth: first the bright crests, then the dark gullets fill."""
    out = sprite.copy()
    steel = [(x, y) for y in range(10) for x in range(5, 16) if (p := sprite.getpixel((x, y)))[3] and p != BLACK and p[0] <= p[2] + 20]
    tones = sorted({sprite.getpixel(p) for p in steel}, key=sum)
    crest, gullet = tones[-1], tones[0]
    flat, rubbed = (tuple((a * (4 - i) + b * i) // 4 for a, b in zip(crest, gullet)) for i in (1, 2))
    for x, y in steel:
        if sprite.getpixel((x, y)) == crest or all_gone:
            out.putpixel((x, y), rubbed if sprite.getpixel((x, y)) == gullet and (x + 2 * y) % 3 else flat)
    return out


def worn(shape: str, sprite: Image.Image, chipped_too: bool) -> Image.Image:
    if shape.startswith('file'):
        return bald(sprite, chipped_too)
    return chipped(sprite, at(BITES[shape]) | (at(CHIPS[shape]) if chipped_too else set()))


def crazed(mold: Image.Image, broken: bool) -> Image.Image:
    """Heat checks: cracks run from the rim to the cavity, in the end a corner of the lip is gone."""
    out = chipped(mold, at('e1 d1 e2')) if broken else mold.copy()
    for p in at(FACE_CRACKS[0] + (' ' + FACE_CRACKS[1] if broken else '')):
        if sum(out.getpixel(p)[:3]) > 255:  # the face, not the cavity or the outline
            out.putpixel(p, (74, 32, 22, 255))
    return out


def glowing(sprite: Image.Image) -> Image.Image:
    """The same piece in greys near white: the colour handler gives it the colour of its heat. Holes and outline stay black."""
    lum = lambda p: (p[0] * 3 + p[1] * 6 + p[2]) / 10
    body = [sprite.getpixel((x, y)) for y in range(16) for x in range(16)]
    lit = [lum(p) for p in body if p[3] and p != BLACK]
    low, high = min(lit), max(lit)
    out = Image.new('RGBA', (16, 16), CLEAR)
    for i, p in enumerate(body):
        if p[3]:
            v = round(150 + 105 * (lum(p) - low) / max(1, high - low))
            out.putpixel((i % 16, i // 16), BLACK if p == BLACK else (v, v, v, 255))
    return out


def leaking(box: Image.Image) -> Image.Image:
    """The clay seal has burst: two black gaps in the pale band, soot blown out above them, a crack down the box."""
    out = box.copy()
    for pairs, shade in (('36 46 47 57 b6 a7 b7', (34, 26, 24, 255)), ('48 59 5a b8', (74, 34, 26, 255)), ('35 45 44 a5 b5 b4', (92, 54, 44, 255))):
        for p in at(pairs):
            out.putpixel(p, shade)
    return out


def build() -> None:
    for name, rows in MALACHITE_CHUNKS.items():
        put(name, paint(CHUNK, rows))
    for name, rows in ORES.items():
        three_layers(name, rows)
    for name, rows in SLAGS.items():
        three_layers(name, rows, sparkling() if name in ('slag_prills', 'charge_unmelted') else None)
    for name, rows in ORE_CHUNK_MINERALS.items():
        put(name, layer(tuple(row.ljust(16, '.') for row in rows), PATCH))
    for shape, sprites in TOOLS.items():
        for name in sprites:
            put(f'state/{name}_worn', worn(shape, load(name), False))
            put(f'state/{name}_chipped', worn(shape, load(name), True))
    for name in MOLDS:
        put(f'state/{name}_crazed', crazed(load(name), False))
        put(f'state/{name}_cracked', crazed(load(name), True))
    for name in FORGINGS:
        put(f'state/{name}_glow', glowing(load(name)))
    for name in ('wooden_tongs', 'iron_tongs'):
        piece = Image.new('RGBA', (16, 16), CLEAR)  # the bar paint_upgrade_fire_textures.holding() puts in the jaws
        piece.paste(load(f'{name}_cold').crop((11, 1, 15, 3)), (11, 1))
        put(f'state/{name}_glow', glowing(piece))
    put('state/carburising_box_leaked', leaking(load('carburising_box')))
    for name, img in SPRITES.items():
        target = ITEM / f'{name}.png'
        target.parent.mkdir(parents=True, exist_ok=True)
        img.save(target)
    print(f'{len(SPRITES)} state textures painted')


# ---------------------------------------------------------------------------
# Contact sheet. The tints are what the rules give for the sample named in the caption, only to judge the pictures by.
# ---------------------------------------------------------------------------

def tint(img: Image.Image, rgb: int) -> Image.Image:
    out = img.copy()
    by = (rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255)
    out.putdata([tuple(v * b // 255 for v, b in zip(p, by)) + (p[3],) for p in img.get_flattened_data()])
    return out


def stacked(name: str, body: int, specks: int) -> Image.Image:
    out = tint(load(f'state/{name}'), body)
    if (ITEM / f'state/{name}_specks.png').exists():
        out.alpha_composite(tint(load(f'state/{name}_specks'), specks))
    out.alpha_composite(load(f'state/{name}_outline'))
    return out


def contact_sheet() -> None:
    both = lambda base, over: (lambda out: (out.alpha_composite(over), out)[1])(base.copy())
    grades = ('poor', 'medium', 'rich')
    heat = {800: 0x74403a, 900: 0xa23b2c, 1000: 0xd0361e, 1150: 0xf4601c, 1300: 0xff9a2e, 1450: 0xffd468, 1600: 0xfff4cc}
    rows: list[tuple[str, list[Image.Image]]] = [
        ('malachite chunk / crushed / concentrate: poor, medium, rich', [load(f'state/malachite_chunk_{g}') for g in grades]
         + [stacked(f'crushed_ore_{g}', 0xe3dace, 0x3bc68a) for g in grades] + [stacked(f'ore_concentrate_{g}', 0xceaea1, 0x3bc68a) for g in grades]),
        ('the same after roasting; any ore, crushed: hematite, galena', [stacked(f'crushed_ore_{g}', 0xe3dace, 0x6e6e6e) for g in grades]
         + [stacked(f'crushed_ore_{g}', 0xe8e4d8, 0xc35d49) for g in grades] + [stacked(f'crushed_ore_{g}', 0xbcae9b, 0xadb3be) for g in grades]),
        ('ore chunk: hematite, galena', [both(load('ore_chunk'), tint(load(m), c)) for c in (0x9c4a3a, 0x8a8f98)
                                         for m in ('state/ore_chunk_mineral_poor', 'ore_chunk_mineral', 'state/ore_chunk_mineral_rich')]),
        ('slag: clean, copper prills, iron prills | dug out cold: unmelted, unreduced, still green; frozen copper',
         [stacked('slag', 0x7c7a7a, 0xffffff), stacked('slag_prills', 0x7b7777, 0xfa9c5d), stacked('slag_prills', 0x5e4a44, 0xc0c2ca),
          stacked('charge_unmelted', 0x7b7777, 0xfa9c5d), stacked('charge_unreduced', 0x585858, 0xa7a19c), stacked('charge_unreduced', 0x2f9e6e, 0xa7a19c),
          stacked('charge_unmelted', 0x4e4c52, 0xfa9c5d)]),
        ('moulds: raw, fired, crazed, cracked; carburising box: sound, leaking',
         [load(n) for s in ('ingot', 'axe', 'sword') for n in (f'raw_{s}_mold', f'{s}_mold', f'state/{s}_mold_crazed', f'state/{s}_mold_cracked')]
         + [load('carburising_box'), load('state/carburising_box_leaked')]),
        ('heat: cold, 800, 900, 1000, 1150, 1300, 1450, 1600 K', [load('wrought_iron_bar')] + [tint(load('state/wrought_iron_bar_glow'), c) for c in heat.values()]
         + [load('iron_axe_head')] + [tint(load('state/iron_axe_head_glow'), heat[t]) for t in (900, 1150, 1450)] + [load('iron_plate'), tint(load('state/iron_plate_glow'), heat[1000])]),
        ('steel tempered: none, straw, brown, purple, blue, grey', [tint(load('steel_axe_head'), c) for c in (0xffffff, 0xffe69c, 0xe09a50, 0xc07cb0, 0x5c86e8, 0x9a9890)]),
        ('tongs: cold piece, 900, 1150, 1450 K', [img for n in ('iron_tongs', 'wooden_tongs')
                                                  for img in [load(f'{n}_cold')] + [both(load(f'{n}_cold'), tint(load(f'state/{n}_glow'), heat[t])) for t in (900, 1150, 1450)]]),
    ]
    sharp = [name for sprites in TOOLS.values() for name in sprites if not name.startswith(('arsenical', 'bronze', 'white', 'steel')) and name != 'copper_plate_head']
    trio = [img for name in sharp for img in (load(name), load(f'state/{name}_worn'), load(f'state/{name}_chipped'))]
    for i in range(0, len(trio), 15):
        rows.append(('wear: sharp, worn, chipped' if i == 0 else '', trio[i:i + 15]))
    cell = 16 * 8 + 10
    page = Image.new('RGBA', (15 * cell + 10, sum(cell + (18 if title else 0) for title, _ in rows) + 10), (139, 139, 139, 255))
    pen, y = ImageDraw.Draw(page), 4
    for title, sprites in rows:
        if title:
            pen.text((8, y + 2), title, fill=(16, 16, 20, 255))
            y += 18
        for i, img in enumerate(sprites):
            page.alpha_composite(img.resize((128, 128), Image.NEAREST), (10 + i * cell, y))
        y += cell
    SHEET.parent.mkdir(parents=True, exist_ok=True)
    page.save(SHEET)
    print(SHEET, page.size)


if __name__ == '__main__':
    build()
    contact_sheet()

#!/usr/bin/env python3
"""Paint the 16x16 textures added by the model upgrade of the furnace, forge and ironworks modules.

Run:  python scripts/paint_upgrade_fire_textures.py
Writes RGBA PNGs under src/main/resources/assets/trtr/textures/ and labelled preview sheets at
scripts/_texture_inspect/atlas_upgrade_fire*.png. Same input, same output.

`block/fire/*` are surfaces for the box-built machine models (scripts/model_kit.py), not whole faces: they tile,
carry no frame, and read the same in any crop. `block/fire/trim` is a sheet of 4x4 swatches for small fittings,
in the order of model_kit.SWATCHES. Everything else belongs to one block. Palettes are those of the older scripts.
"""
from __future__ import annotations

import math
from random import Random

from PIL import Image

from model_kit.fire import FITTINGS, SWATCHES
from paint_forge_group_textures import BRONZE, GLASS, IRON, build_items as forge_sprites, outline
from paint_ironworks_textures import CAST, FLASK_ITEM as FLASK, HOT, STEEL, build_items as ironworks_sprites
from paint_lime_group_textures import (
    FIREBRICK, GLASS as GREENISH, IRON as PLATE, brickwork, disc, dots, lime_items as lime_sprites, mix, rect, runs, transpose,
)
from paint_m2_textures import (
    CHARCOAL, COPPER, build_items as copper_sprites, FIRE, FIREWOOD_STACK_SIDE, KILN, LEATHER, ROPE, SCRAPED, SPLIT_WOOD, STACK, STACK_LIT, art, atlas,
    paint_bricks, pal, stamp,
)
from paint_power_group_textures import BRASS as GILT, DARK_OAK, LEAD, OAK, per_pixel, planks
from paint_textures import BLOCK, CLEAR, FIBER, ITEM, K, PREVIEW, ROOT, WOOD, paint, save

SOOT = (24, 19, 18, 255)
# Castings of the machine models: the cast iron of the older sheets a step lighter, since faces are shaded again in game.
CASTING = {str(i): mix(CAST[key], (150, 156, 170, 255), 0.22) for i, key in enumerate('HLMDJ')}
RED_PAINT = pal(a=(214, 70, 46), b=(184, 48, 32), c=(146, 34, 26), d=(104, 24, 22))


# ---------------------------------------------------------------------------
# Surfaces
# ---------------------------------------------------------------------------

def ground(palette: dict, base: str, accents: str, seed: str, chance: float = 0.35, longest: int = 5) -> Image.Image:
    """Rows of short runs: the plain metal and clay ground of the older scripts, tiling both ways."""
    rng = Random(seed)
    return paint(palette, tuple(runs(rng, base, accents, chance, longest) for _ in range(16)))


def studs(img: Image.Image, light, dark, *points: tuple[int, int]) -> Image.Image:
    """Rivet heads: one lit pixel with its shadow to the lower right."""
    dots(img, dark, *[(x + 1, y + 1) for x, y in points])
    dots(img, light, *points)
    return img


def swatches() -> Image.Image:
    """Sixteen 4x4 patches, lit from the top left."""
    tones = {
        'steel': [STEEL[k] for k in 'STUV'], 'cast': [CASTING[k] for k in '0123'], 'wrought': [PLATE[k] for k in '1346'],
        'brass': [GILT[k] for k in 'BGgq'], 'copper': [COPPER[k] for k in 'hlmd'], 'paint': [RED_PAINT[k] for k in 'abcd'],
        'oak': [OAK[k] for k in 'abcd'], 'dark_oak': [DARK_OAK[k] for k in 'abcd'],
        'black': [(34, 31, 33, 255), (27, 24, 26, 255), (20, 18, 20, 255), (14, 12, 14, 255)],
        'ember': [FIRE['O'], FIRE['o'], FIRE['R'], FIRE['r']], 'flame': [HOT['W'], FIRE['y'], FIRE['y'], FIRE['O']],
        'glass': [GLASS[k] for k in 'Gggj'], 'leather': [LEATHER[k] for k in 'abcd'], 'lead': [LEAD[k] for k in 'HLMD'],
        'enamel': [(252, 248, 236, 255), (238, 232, 214, 255), (214, 206, 186, 255), (178, 168, 148, 255)],
        'rope': [ROPE[k] for k in 'abcd'],
    }
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i, name in enumerate(SWATCHES):
        for y, row in enumerate(('0011', '0112', '1122', '1223')):
            for x, tone in enumerate(row):
                img.putpixel((i % 4 * 4 + x, i // 4 * 4 + y), tones[name][int(tone)])
    return img


def boiler_plate(palette: dict, base: str, accents: str, light: str, dark: str, seam: str, seed: str) -> Image.Image:
    """Lapped plates: a horizontal seam with a rivet row under it, and one staggered vertical seam."""
    img = ground(palette, base, accents, seed, 0.3, 4)
    for y in (0, 8):
        rect(img, 0, y, 15, y, palette[light])
        rect(img, 0, (y + 7) % 16, 15, (y + 7) % 16, palette[seam])
        studs(img, palette[light], palette[dark], *[(x, y + 2) for x in range(1, 16, 4)])
    return img


def bed(tones: str, palette: dict, seed: str) -> Image.Image:
    """A bed of small lumps: 3x3 blobs with a lit corner, for coals, embers and charges."""
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16), palette[tones[-1]])
    for row in range(4):
        for col in range(4):
            x, y = col * 4 + (row % 2) * 2 + rng.randint(0, 1), row * 4 + rng.randint(0, 1)
            lift = rng.randint(0, 1)
            for dy, line in enumerate(('012', '123', '234')):
                for dx, ch in enumerate(line):
                    img.putpixel(((x + dx) % 16, (y + dy) % 16), palette[tones[min(int(ch) + lift, len(tones) - 2)]])
    return img


def smoked(img: Image.Image, amount: float) -> Image.Image:
    return per_pixel(lambda x, y: mix(img.getpixel((x, y)), SOOT, amount))


def scorched(img: Image.Image, amount: float) -> Image.Image:
    """The inside of a working fire: brick turned dull orange."""
    return per_pixel(lambda x, y: mix(img.getpixel((x, y)), FIRE['o'], amount))


def flames() -> Image.Image:
    """Seen through a fire hole: white at the grate, tongues of yellow, orange and red above."""
    tips = (5, 3, 6, 4, 1, 3, 5, 2, 4, 6, 3, 0, 4, 5, 2, 4)
    order = [HOT['q'], FIRE['r'], FIRE['R'], FIRE['o'], FIRE['O'], FIRE['y'], HOT['W']]

    def tone(x: int, y: int):
        height = y - tips[x]
        if height < 0:
            return order[0] if height < -2 else order[1]
        return order[min(6, 2 + height * 5 // 11)]
    return per_pixel(tone)


def materials() -> dict[str, Image.Image]:
    return {
        'trim': swatches(),
        'cast_iron': ground(CASTING, '2', '213', 'cast', 0.4, 4),
        'cast_iron_ribbed': per_pixel(lambda x, y: CASTING['01234322'[x % 8]]),
        'wrought_iron': ground(PLATE, '3', '3324', 'wrought', 0.35, 4),
        'boiler_plate': boiler_plate(PLATE, '3', '324', '1', '6', '5', 'boiler'),
        'copper_plate': boiler_plate(COPPER, 'l', 'lhm', 'h', 'd', 'd', 'copper'),
        'steel': ground(STEEL, 'U', 'UTV', 'steel', 0.4, 6),
        'steel_plate': boiler_plate(STEEL, 'U', 'UTV', 'S', 'W', 'W', 'casing'),
        'steel_bright': ground(STEEL, 'T', 'TSU', 'bright', 0.45, 7),
        'copper': ground(COPPER, 'l', 'lhm', 'plain copper', 0.35, 5),
        'oak': planks(OAK, 4, 'fire oak'),
        'oak_upright': planks(OAK, 4, 'fire oak', vertical=True),
        'coals': bed('12340', CHARCOAL, 'coals'),
        'embers': bed('yOoRr', FIRE, 'embers'),
        'flames': flames(),
        'soot_brick': smoked(paint_bricks(), 0.62),
        'hot_brick': scorched(smoked(paint_bricks(), 0.35), 0.45),
    }


# ---------------------------------------------------------------------------
# Base: kiln, crucible furnace, firewood, bellows, drying rack, weathered rock
# ---------------------------------------------------------------------------

BARK = pal(a=(150, 116, 78), b=(118, 88, 57), c=(92, 66, 42), d=(68, 48, 31), e=(46, 32, 22))
POLE = art(
    'abbcdabbcdabbcde', 'abbcdabbcdabccde', 'aabcdabbcdabbcde', 'abbcdaccddabbcde',
    'abccdabbcdabbcde', 'abbcdabbcdaabcde', 'abbcdabbcdabbcde', 'acbcdaabcdabbdde',
    'abbcdabbcdabbcde', 'abbcdabbcdabccde', 'abbddabbcdabbcde', 'aabcdabbcdabbcde',
    'abbcdabccdabbcde', 'abbcdabbcdacbcde', 'abccdabbcdabbcde', 'abbcdabbcdabbcde',
)

# A hide laced into its frame: legs at the corners, one lacing hole beside each. a-d light to dark, r cord.
HIDE_SHEET = (
    'r..............r', '.aa....rr....ba.', '.aabbbbaabbbbab.', '..abaabbbbaabb..',
    '..abbbbbabbbbc..', '..bbabbbbbabbc..', 'r.bbbbcbbbbbbc.r', '.rbabbbbbbcbbcr.',
    '.rbbbbbabbbbbcr.', 'r.bbcbbbbbabbc.r', '..bbbbbbcbbbbc..', '..bbabbbbbbbcc..',
    '..bbbbabbbbbbc..', '.bbbbcccccbbbcc.', '.bbc...rr...ccc.', 'r..............r',
)
HIDE_TONES = {
    'wet': pal(a=(250, 240, 216), b=(232, 214, 180), c=(204, 180, 142), r=(214, 196, 138)),
    'half': pal(a=(232, 196, 148), b=(206, 162, 112), c=(170, 124, 80), r=(214, 196, 138)),
    'dry': pal(a=(204, 128, 74), b=(172, 98, 52), c=(130, 70, 36), r=(214, 196, 138)),
}

ROCK = pal(a=(168, 160, 142), b=(146, 138, 121), c=(124, 116, 101), d=(98, 91, 79), e=(70, 65, 57), r=(152, 118, 84))
SOFT_ROCK = art(
    'bbbabbbbbccbbbab', 'baabbcccbbbbbaab', 'bbbbccdeebbbabbb', 'bccbbbbddebbbbbc',
    'cbbbabbbbdebbccb', 'bbbaabbbbbdebbbb', 'bbrbbbccbbbddccb', 'brrbbccbbbabbdee',
    'ebbbbbbbbbaabbbd', 'debbccbbbbbbbbbb', 'bdeebbbabbccbbbb', 'bbbddbaabbbcbrbb',
    'babbbdebbbbbbrrb', 'aabbbbdecbbbbbbb', 'bbbccbbdeebbabbb', 'bbbbbbbbbdebaabb',
)


def bag(light: bool) -> Image.Image:
    return paint(LEATHER, tuple(('aabbaabbbaabbbab', 'bbcbbbbcbbbbcbbb', 'cdccdcccdcccdccd', 'eeeeeeeeeeeeeeee')[y % 4] for y in range(16)))


def base() -> dict[str, Image.Image]:
    side, side_lit = paint(STACK, FIREWOOD_STACK_SIDE), paint(STACK_LIT, FIREWOOD_STACK_SIDE)
    clay = ground(KILN, '2', '2134', 'kiln inside', 0.4, 3)
    return {
        'kiln_inside': smoked(clay, 0.6),
        'kiln_inside_hot': scorched(smoked(clay, 0.35), 0.5),
        'crucible_inside': ground(FIREBRICK, '2', '123', 'crucible', 0.4, 4),
        'pole': paint(BARK, POLE),
        **{f'hide_{stage}': paint(tones, HIDE_SHEET) for stage, tones in HIDE_TONES.items()},
        'firewood_top': transpose(side),
        'firewood_top_lit': transpose(side_lit),
        'bellows_folds': bag(True),
    }


# ---------------------------------------------------------------------------
# Forge
# ---------------------------------------------------------------------------

OIL = pal(a=(126, 92, 40), b=(84, 58, 26), c=(62, 42, 20), d=(44, 30, 16), w=(240, 208, 132))
OIL_MAP = art(
    'cccccccccccccccc', 'ccdddccccccccdcc', 'cccccbbbcccccccc', 'cccbbbaabbcccccc',
    'cccbawwabbbccccc', 'ccbbawabbbbccddc', 'ccbbaabbbbcccccc', 'cccbbbbbbccccccc',
    'cdccbbbbccccbccc', 'ccccccccccbbbbcc', 'ccccccccccbaabcc', 'cddcccccccbbbccc',
    'cccccccccccccccc', 'cccccddccccccddc', 'cccccccccccccccc', 'cccccccccccccccc',
)

# Steel keeps the iron maps but not their look: a blue, contrasty ramp and a ground white edge.
STEEL_WARE = {**IRON, **pal(h=(222, 236, 250), l=(140, 164, 198), m=(78, 100, 138), d=(36, 46, 72), w=(255, 255, 255))}
STEEL_TOOL = {**STEEL_WARE, **WOOD, **FIBER}


def ground_edge(img: Image.Image) -> Image.Image:
    """Whet the metal: the lit tone goes white where it borders the outline on the upper left."""
    src, out = img.load(), img.copy()
    for y in range(1, 16):
        for x in range(1, 16):
            if src[x, y] == STEEL_WARE['h'] and (src[x - 1, y] == K or src[x, y - 1] == K) and (x + y) % 3:
                out.putpixel((x, y), STEEL_WARE['w'])
    return out


def restyled(sprite, ware: dict, tool: dict) -> Image.Image:
    """An iron sprite drawn again in another metal, whatever way the old script makes it."""
    img = sprite.copy()
    px = img.load()
    swap = {IRON[key]: ware[key] for key in 'hlmdw'}
    for y in range(16):
        for x in range(16):
            px[x, y] = swap.get(px[x, y], px[x, y])
    return img


def blistered(img: Image.Image) -> Image.Image:
    """Blister steel: raised pimples over the bar, each with its own shadow."""
    out = img.copy()
    for x, y in ((11, 3), (8, 5), (10, 6), (6, 8), (8, 9), (4, 10), (5, 12)):
        if out.getpixel((x, y)) != K and out.getpixel((x + 1, y + 1)) != K:
            out.putpixel((x, y), STEEL_WARE['w'])
            out.putpixel((x + 1, y + 1), STEEL_WARE['d'])
    return out


def holding(tongs: Image.Image, spot: tuple[int, int], hot: bool) -> Image.Image:
    """Tongs with a short bar in the jaws."""
    img = tongs.copy()
    tones = [HOT['W'], FIRE['y'], FIRE['o'], FIRE['R']] if hot else [IRON[k] for k in 'hlmd']
    for y, line in enumerate(('.kkkkk', 'k0011k', 'k1122k', '.kkkkk')):
        for x, ch in enumerate(line):
            at = (spot[0] + x, spot[1] + y)
            if ch != '.' and at[0] < 16:
                img.putpixel(at, K if ch == 'k' else tones[int(ch)])
    return img


def forge_blocks() -> dict[str, Image.Image]:
    return {'oil': paint(OIL, OIL_MAP)}


def steel_items() -> dict[str, Image.Image]:
    iron = forge_sprites()
    steel = {}
    for name in ('iron_plate', 'iron_pipe', 'iron_nails', 'iron_chain', *(f'iron_{kind}_head' for kind in KINDS),
                 *(f'iron_{kind}' for kind in KINDS if kind != 'hammer')):
        steel[name.replace('iron_', 'steel_')] = ground_edge(restyled(iron[name], STEEL_WARE, STEEL_TOOL))
    steel['steel_forging_hammer'] = ground_edge(restyled(iron['forging_hammer'], STEEL_WARE, STEEL_TOOL))
    steel['steel_bar'] = ground_edge(restyled(iron['wrought_iron_bar'], STEEL_WARE, STEEL_TOOL))
    steel['blister_steel_bar'] = blistered(restyled(iron['wrought_iron_bar'], STEEL_WARE, STEEL_TOOL))
    for name, spot in (('wooden_tongs', (10, 0)), ('iron_tongs', (10, 0))):
        steel[f'{name}_cold'] = holding(iron[name], spot, hot=False)
        steel[f'{name}_hot'] = holding(iron[name], spot, hot=True)
    return steel


# Copper alloys on the copper tool maps: h l m d light to dark.
ALLOY_WARES = {
    'arsenical': pal(h=(232, 214, 204), l=(188, 164, 154), m=(136, 114, 108), d=(84, 68, 68)),
    'bronze': {key: BRONZE[key] for key in 'hlmd'},
    'white_bronze': pal(h=(250, 246, 226), l=(214, 206, 176), m=(158, 148, 118), d=(98, 88, 66)),
}


def alloy_items() -> dict[str, Image.Image]:
    copper = copper_sprites()
    made = {}
    for alloy, tones in ALLOY_WARES.items():
        swap = {COPPER[key]: tones[key] for key in 'hlmd'}
        for tool in ('pickaxe', 'axe', 'shovel', 'hoe', 'knife'):
            for part in (tool, f'{tool}_head'):
                img = copper[f'copper_{part}'].copy()
                for y in range(16):
                    for x in range(16):
                        img.putpixel((x, y), swap.get(img.getpixel((x, y)), img.getpixel((x, y))))
                made[f'{alloy}_{part}'] = img
    return made


# ---------------------------------------------------------------------------
# Lime, glass and the bloomery
# ---------------------------------------------------------------------------

CLEAR_GLASS = {'k': (44, 62, 78, 255), 'w': (252, 255, 255, 255), 'e': (222, 238, 246, 235), 'g': (206, 228, 240, 95),
               'G': (174, 204, 220, 140), 'd': (122, 154, 176, 200)}
GREEN_GLASS = {'k': (18, 48, 26, 255), 'w': (214, 250, 196, 255), 'e': (138, 206, 120, 240), 'g': (92, 168, 80, 150),
               'G': (66, 138, 60, 180), 'd': (38, 96, 42, 220)}
# Glazes on a crock, light to dark; the last tone is the run at the lower edge.
GLAZES = {
    'ash': pal(_0=(200, 210, 172), _1=(160, 172, 128), _2=(124, 138, 96), _3=(88, 100, 68)),
    'lead': pal(_0=(250, 206, 110), _1=(222, 156, 54), _2=(180, 112, 36), _3=(126, 74, 28)),
    'salt': pal(_0=(222, 224, 226), _1=(176, 178, 184), _2=(136, 138, 148), _3=(94, 96, 108)),
}


def tinted(img: Image.Image, swap: dict) -> Image.Image:
    out = img.copy()
    for y in range(16):
        for x in range(16):
            out.putpixel((x, y), swap.get(img.getpixel((x, y)), img.getpixel((x, y))))
    return out


def glazed(img: Image.Image, tones: dict, raw: bool) -> Image.Image:
    """Glaze over shoulder and belly, running down in a few drips. Unfired slip is chalky, fired glaze shines."""
    out = img.copy()
    reach = (0, 0, 0, 0, 11, 9, 12, 10, 9, 12, 10, 9, 11, 0, 0, 0)
    for x in range(16):
        for y in range(3, reach[x] + 1):
            r, g, b, a = img.getpixel((x, y))
            light = (r * 3 + g * 6 + b) / 10
            if a and light > 45:
                tone = tones['0' if light > 160 else '1' if light > 125 else '2' if light > 95 else '3']
                out.putpixel((x, y), mix(tone, (214, 208, 196, 255), 0.45) if raw else tone)
    if not raw:
        for x, y in ((5, 5), (5, 6), (6, 5)):
            out.putpixel((x, y), (255, 255, 250, 255))
    return out


def lime_items() -> dict[str, Image.Image]:
    old = lime_sprites()
    made = {}
    for name in ('glass_flask', 'glass_retort', 'glass_tube', 'glass_lens', 'lamp_chimney', 'glass_cylinder'):
        for color, tones in (('clear', CLEAR_GLASS), ('green', GREEN_GLASS)):
            made[f'{name}_{color}'] = tinted(old[name], {GREENISH[key]: tones[key] for key in tones})
    for name in ('raw_crock', 'crock'):
        for glaze, tones in GLAZES.items():
            made[f'{name}_{glaze}_glaze'] = glazed(old[name], tones, raw=name == 'raw_crock')
    pipe = old['blowpipe'].copy()
    for y, line in enumerate(('.OyyO.', 'OyWWyo', 'yWWWyo', 'yWWyoR', 'OyyooR', '.OooR.')):
        for x, ch in enumerate(line):
            if ch != '.':
                pipe.putpixel((10 + x, y), HOT[ch])
    return {**made, 'blowpipe_gather': pipe}


def lime_blocks() -> dict[str, Image.Image]:
    limed = smoked(paint_bricks(), 0.25)
    for x, reach in enumerate((13, 14, 12, 15, 11, 10, 13, 12, 9, 12, 14, 13, 10, 12, 15, 11)):
        for y in range(16 - reach, 16):
            if (x * 5 + y * 3) % 7:
                limed.putpixel((x, y), mix(limed.getpixel((x, y)), (244, 244, 238, 255), 0.75 if (x + y) % 3 else 0.55))
    return {'limed_brick': limed, 'clay_pipe': ground(CLAY_PIPE, '2', '1233', 'clay pipe', 0.4, 4)}


CLAY_PIPE = pal(_1=(226, 214, 192), _2=(204, 190, 164), _3=(174, 158, 132))

# ---------------------------------------------------------------------------
# Ironworks
# ---------------------------------------------------------------------------

FIT = {
    **pal(w=(250, 246, 234), e=(214, 208, 192), r=(206, 48, 32), R=(132, 26, 22), k=(24, 22, 26), K=(12, 11, 14),
          b=(96, 160, 206), B=(52, 104, 156), n=(122, 74, 48), N=(84, 50, 34), o=(190, 106, 52), O=(142, 72, 38)),
    'S': STEEL['S'], 'T': STEEL['T'], 'U': STEEL['U'], 'V': STEEL['V'], 'W': STEEL['W'],
    'H': CAST['H'], 'L': CAST['L'], 'M': CAST['M'], 'D': CAST['D'], 'G': GILT['B'], 'g': GILT['G'], 'q': GILT['q'],
}
FITTING_ART = {
    'gauge': ('GwwG', 'wwwr', 'wkrw', 'gewq'), 'tube_end': ('TSTV', 'SkKV', 'TKKW', 'VVWW'),
    'bolt': ('LHLM', 'HSUD', 'LUVD', 'MDDD'), 'sight_glass': ('gGGq', 'gwbq', 'gbBq', 'gqqq'),
    'handwheel': ('rrrR', 'rkkR', 'rkkR', 'rRRR'), 'pulley': ('HLLM', 'kkkk', 'LLMM', 'DDDD'),
    'slots': ('STST', 'WWWW', 'TSTU', 'kkkk'), 'belt': ('nnnn', 'NnNn', 'nnnn', 'nNnN'),
    'red_band': ('rrrr', 'rrRr', 'RrRR', 'RRRR'), 'gland': ('gGgq', 'GkKq', 'gKKq', 'qqqq'),
    'grate': ('LkLk', 'LkLk', 'MkMk', 'MkMk'), 'hinge': ('kHLk', 'HLMD', 'LMDD', 'kDDk'),
    'oil_cup': ('kGgk', 'GGgq', 'Gggq', 'kqqk'), 'gate': ('HHHM', 'HkkM', 'HkkM', 'MMMD'),
    'rust': ('oOoo', 'OooO', 'ooOO', 'OOoO'), 'water': ('bbwb', 'bBbb', 'bbbB', 'Bbbb'),
}


def fittings() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CLEAR)
    for i, name in enumerate(FITTINGS):
        stamp(img, FIT, FITTING_ART[name], i % 4 * 4, i // 4 * 4)
    return img


FLAME_SHEET = (
    '................', '.......r........', '...r...r...r....', '...r..RR...r....', '..rR..Ro..rR....', '..Ro.RooR.RoR.r.',
    '.rRoRRooRRooR.r.', '.RooRoOooRoooRR.', '.RoOooOOooOOoRR.', '.RoOOoyOOoyOooR.', '..oOyOyyOOyyOoR.', '..RoyyyWyyWyOo..',
    '..RoOyWWWWWyyo..', '...oOyWWWWWyO...', '...RoyyWWWyyo...', '....RoOyyyOoR...',
)
MOLTEN = art(
    'yyWWWyyyOOyyyWWy', 'yWWWWWyyyOOyyWWW', 'yyWWWyyyyyOyyyWW', 'OyyyyyyWWyyyyyyy', 'OOyyyOOyWWWyyOOy', 'yOOyOoOOyWWyyyOO',
    'yyyyyOOyyyyyyyyO', 'WWyyyyyyyOOyyWWy', 'WWWyyWWyyyOOyWWW', 'yWWyWWWWyyyyyyWy', 'yyyyyWWyyyOyyyyy', 'yOOyyyyyyOOOyyyO',
    'OOoOyyyWyyOyyyOO', 'yOOyyyWWWyyyWyyO', 'yyyyyyyWyyyWWWyy', 'WyyOyyyyyyyyWWyy',
)
ABRASIVE = pal(a=(196, 190, 176), b=(170, 164, 150), c=(146, 140, 127), d=(118, 112, 102))


def flat_disc(rings: tuple, seed: str, bolts: tuple[float, int, tuple, tuple] | None = None) -> Image.Image:
    """The end of a cylinder, to be fitted over an octagon: concentric rings, colour carried out into the corners.
    rings: (outer radius, tones light plain dark); bolts: (radius, count, light, dark)."""
    rng = Random(seed)

    def tone(x: int, y: int):
        dx, dy = x - 7.5, y - 7.5
        d = math.hypot(dx, dy)
        look = next((tones for r, tones in rings if d <= r), rings[-1][1])
        lean = (dx + dy) / (d or 1)
        return look[0] if lean < -0.9 else look[2] if lean > 0.9 else look[0 if rng.random() < 0.06 else 1]
    img = per_pixel(tone)
    if bolts:
        r, count, light, dark = bolts
        for i in range(count):
            turn = math.tau * (i + 0.5) / count
            studs(img, light, dark, (round(7.2 + r * math.cos(turn)), round(7.2 + r * math.sin(turn))))
    return img


def ironworks_blocks() -> dict[str, Image.Image]:
    plate, cast, steel = [PLATE[k] for k in '235'], [CASTING[k] for k in '123'], [STEEL[k] for k in 'TUV']
    copper = [COPPER[k] for k in 'hlm']
    return {
        'fittings': fittings(),
        'flame_sheet': paint(HOT, FLAME_SHEET),
        'molten_iron': paint(HOT, MOLTEN),
        'boiler_end': flat_disc(((1.5, cast), (6.2, plate), (7.2, [PLATE[k] for k in '456']), (99, [PLATE[k] for k in '124'])), 'end',
                                (5.2, 10, PLATE['0'], PLATE['6'])),
        'cylinder_head': flat_disc(((2, [CASTING[k] for k in '334']), (2.9, [CASTING[k] for k in '012']), (6.6, cast), (99, [CASTING[k] for k in '013'])), 'head',
                                   (5.2, 8, CASTING['0'], CASTING['4'])),
        'copper_dome': flat_disc(((3, [COPPER['h'], COPPER['h'], COPPER['l']]), (6.4, copper), (99, [COPPER[k] for k in 'lmd'])), 'dome',
                                 (7.2, 12, COPPER['h'], COPPER['d'])),
        'steel_disc': flat_disc(((1.6, [STEEL[k] for k in 'WWX']), (2.8, [STEEL[k] for k in 'STU']), (6.4, steel), (99, [STEEL[k] for k in 'STV'])), 'disc'),
        'screw_thread': per_pixel(lambda x, y: STEEL['STUW'[(x + y // 2) % 4]]),
        'abrasive': ground(ABRASIVE, 'b', 'acdac', 'abrasive', 0.7, 2),
        'planed_table': per_pixel(lambda x, y: STEEL['STTUW'[0 if y % 5 == 0 else 4 if y % 5 == 4 else 1 + (x * 7 + y) % 11 // 6]]),
        'silica_hot': scorched(silica_wall(), 0.4),
        'firebrick_soot': smoked(buff_wall(), 0.6),
        'firebrick_hot': scorched(buff_wall(), 0.45),
        'red_soot': smoked(white_joint_wall(), 0.6),
        'red_hot': scorched(smoked(white_joint_wall(), 0.2), 0.45),
        'silica_soot': smoked(silica_wall(), 0.55),
    }


# What a pattern leaves in the sand, 8 x 6.
CAVITIES = {
    'grate': ('xxxxxxxx', 'x.x.x.xx', 'x.x.x.xx', 'x.x.x.xx', 'x.x.x.xx', 'xxxxxxxx'),
    'pot': ('xxxxxxxx', '.xxxxxx.', 'xxxxxxxx', 'xxxxxxxx', '.xxxxxx.', '.x....x.'),
    'pipe': ('........', 'xxxxxxxx', 'x..xxxxx', 'x..xxxxx', 'xxxxxxxx', '........'),
    'gear_blank': ('..xxxx..', '.xxxxxx.', '.xx..xx.', '.xx..xx.', '.xxxxxx.', '..xxxx..'),
    'roll': ('........', '.xxxxxx.', 'xxxxxxxx', 'xxxxxxxx', '.xxxxxx.', '........'),
    'cylinder': ('xxxxxxxx', '.xx..xx.', '.xx..xx.', '.xx..xx.', '.xx..xx.', 'xxxxxxxx'),
    'frame': ('xxxxxxxx', 'xxxxxxxx', 'xx....xx', 'xx.xx.xx', 'xx....xx', 'xx....xx'),
    'anvil': ('xxxxxxxx', '.xxxxxx.', '...xxx..', '...xxx..', '..xxxxx.', '.xxxxxxx'),
    'jaw_plate': ('xxxxxxxx', 'x.x.x.xx', 'x.x.x.xx', 'x.x.x.xx', 'x.x.x.xx', 'xxxxxxxx'),
    'cannon': ('........', 'xx......', 'xxxxxxxx', 'xxxxxxxx', 'xx......', '........'),
    'cannon_ball': ('.xx..xx.', 'xxxxxxxx', '.xx..xx.', '.xx..xx.', 'xxxxxxxx', '.xx..xx.'),
    'rail_chair': ('........', '.x....x.', '.xx..xx.', '.xx..xx.', 'xxxxxxxx', 'xxxxxxxx'),
}


def casting_items() -> dict[str, Image.Image]:
    made = {}
    flask = ironworks_sprites()['sand_mold']
    for name, mask in CAVITIES.items():
        mold = flask.copy()
        for y in range(3, 10):
            for x in range(4, 12):
                mold.putpixel((x, y), FLASK[('1', 'q', '2')[(x * 5 + y * 3) % 7 % 3]])
        for y, line in enumerate(mask):
            for x, ch in enumerate(line):
                if ch == 'x':
                    below = y == 5 or mask[y + 1][x] != 'x'
                    mold.putpixel((4 + x, 3 + y), FLASK['3' if below else 'x'])
        made[f'sand_mold_{name}'] = mold
        solid = [[mask[y // 2][x * 2 // 3] == 'x' for x in range(12)] for y in range(12)]
        wood = Image.new('RGBA', (16, 16), CLEAR)
        for y in range(12):
            for x in range(12):
                if solid[y][x]:
                    lit = y == 0 or not solid[y - 1][x] or x == 0 or not solid[y][x - 1]
                    dim = y == 11 or not solid[y + 1][x] or x == 11 or not solid[y][x + 1]
                    wood.putpixel((x + 2, y + 2), SPLIT_WOOD['a' if lit else 'r' if dim else 'q' if (x + y * 3) % 7 == 0 else 'p'])
        made[f'wooden_pattern_{name}'] = outline(wood)
    return made


def old_block(name: str) -> Image.Image:
    return Image.open(BLOCK / f'{name}.png').convert('RGBA')


def buff_wall() -> Image.Image:
    return old_block('mortared_refractory_bricks')


def white_joint_wall() -> Image.Image:
    return old_block('mortared_bricks')


def silica_wall() -> Image.Image:
    return old_block('silica_bricks')


KINDS = ('pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'saw', 'file', 'chisel', 'hammer')

SHEETS = {
    'materials': (materials, 'block/fire'),
    'base': (base, 'block/fire'),
    'forge': (forge_blocks, 'block/fire'),
    'steel': (steel_items, 'item'),
    'alloys': (alloy_items, 'item'),
    'lime': (lime_blocks, 'block/fire'),
    'ware': (lime_items, 'item'),
    'ironworks': (ironworks_blocks, 'block/fire'),
    'castings': (casting_items, 'item'),
    'base_blocks': (lambda: {'soft_rock': paint(ROCK, SOFT_ROCK)}, 'block'),
}


def main() -> None:
    count, blocks = 0, []
    for paint_group, folder in SHEETS.values():
        for name, img in paint_group().items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, BLOCK.parent / folder / f'{name}.png')
            blocks.append((name, img))
            count += 1
    for page in range(0, len(blocks), 64):
        save(atlas(blocks[page:page + 64], scale=8), PREVIEW / f'atlas_upgrade_fire{page // 64 or ""}.png')
    print(f'{count} textures; atlas {(PREVIEW / "atlas_upgrade_fire.png").relative_to(ROOT).as_posix()}')


if __name__ == '__main__':
    main()

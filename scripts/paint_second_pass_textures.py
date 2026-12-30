#!/usr/bin/env python3
"""Paint the textures of content added after the model upgrade: scripts/texture_requests/second_pass.md and later gap lists (gaps_industry.md, latechem.md).

Run:  python scripts/paint_second_pass_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and a preview sheet at
scripts/_texture_inspect/atlas_second_pass.png. Same input, same output; palettes are those of the older scripts.
"""
from __future__ import annotations

from PIL import Image

from paint_forge_group_textures import item, pieces
from paint_ironworks_textures import FITTING, PLATE, bolts, buff_wall, hoop, shadow
from paint_lime_group_textures import dots, mix, rect
from paint_m2_textures import art, atlas, pal
from paint_power_group_textures import per_pixel
from paint_textures import BLOCK, ITEM, K, PREVIEW, save
from paint_upgrade_fire_textures import CASTING, ground

# ---- items: ironworks

# Washed coal: even lumps, blue-black and wet, one hard glint each, water still dripping off.
WET_COAL = {'k': K, **pal(w=(236, 244, 255), h=(136, 146, 170), l=(80, 86, 106), m=(50, 53, 68), d=(30, 31, 42), u=(120, 178, 230))}
COAL_LUMP = ('..hhl.', '.whhlm', 'hhhlmm', 'hllmmd', 'mmmddd')
COAL_LUMP_LOW = ('.hhhl..', 'whhhlmm', 'hhllmmd', 'mmmmddd')

# Colliery refuse: flat shale chips slid into a heap, brassy pyrite in them, coal dust between.
REFUSE = {'k': K, **pal(a=(178, 172, 164), b=(140, 134, 130), c=(106, 101, 100), d=(74, 70, 73), x=(36, 34, 40), y=(255, 232, 124), Y=(196, 152, 48))}
COAL_REFUSE = art(
    '................', '................', '................', '......aaab......', '.....abbbcd.....', '....xaabbcdx....',
    '...aaabxccaab...', '..abbYybdabbcd..', '..xbccdxaabccd..', '.aaabxabbbcydxa.', '.abbcdabbcYdxab.', '.bbyccdbccdaabc.',
    '.xcYdxaabxabbcd.', '.xddxxbccdxcddx.', '................', '................')

GOVERNOR = art(
    '................', '.......yG.......', '......yYGg......', '.....m.yG.m.....', '....m..yG..m....', '...m...yG...m...',
    '..hhl..yG..hhl..', '.hwhlm.yG.hwhlm.', '.hhlmm.yG.hhlmm.', '.llmmd.yG.llmmd.', '..mdd..yG..mdd..', '......yYGg......',
    '.....gGGGgx.....', '....hhhllmmd....', '....dmmmmddd....', '................')

FEED_PUMP = art(
    '................', '..........whl...', '.........hhlm...', '...wh..hhlm.....', '...whhhllm......', '...hhllmm.......',
    '..hhhhllmmd.....', '..llmmmmddd.yG..', '...whllmmd..yG..', '...whllmmd.yYGg.', '...whllmmdyYGGgh', '...whllmmdgGGgxm',
    '...whllmmd.ggx..', '..hhhhllmmmd....', '..dmmmmmdddd....', '................')


def items() -> dict[str, Image.Image]:
    washed = pieces((WET_COAL, COAL_LUMP, 5, 1), (WET_COAL, COAL_LUMP, 9, 5), (WET_COAL, COAL_LUMP, 1, 7), (WET_COAL, COAL_LUMP_LOW, 7, 10))
    dots(washed, WET_COAL['u'], (2, 13), (4, 14))
    pump = item(FITTING, tuple(row[:15] + '.' for row in FEED_PUMP))
    return {'washed_coal': washed, 'coal_refuse': item(REFUSE, COAL_REFUSE), 'centrifugal_governor': item(FITTING, GOVERNOR), 'boiler_feed_pump': pump}


# ---- blocks: the Deacon reactor (scripts/generate_m4e_latechem_data.py)

VERDIGRIS = pal(a=(142, 214, 176), b=(84, 172, 134), c=(50, 124, 100), d=(34, 84, 74))
TEMPER = [(204, 164, 96, 255), (168, 112, 84, 255), (124, 82, 122, 255), (84, 96, 156, 255), (98, 122, 150, 255)]  # straw to blue


def retort(hot: bool) -> Image.Image:
    """Cast tube with a riveted joint ring in the middle; hot, the scale runs through the temper colours."""
    img = ground(CASTING, '2', '213', 'retort', 0.35, 5)
    if hot:
        for y in range(16):
            for x in range(16):
                near = min(abs(x - 7.5), 7.5)  # hottest in the middle, over the fire
                img.putpixel((x, y), mix(img.getpixel((x, y)), TEMPER[min(4, int(near * 5 / 8))], 0.55))
    rect(img, 7, 0, 8, 15, CASTING['1'])
    rect(img, 9, 0, 9, 15, CASTING['4'])
    for y in range(1, 16, 4):
        dots(img, CASTING['0'], (7, y))
        dots(img, CASTING['4'], (8, y + 1))
    return img


def disc_picture(rings: tuple[tuple[float, tuple], ...]) -> Image.Image:
    """Concentric rings filling the sheet, each (outer radius, (lit, plain, shaded)), lit from the top left."""
    img = Image.new('RGBA', (16, 16), rings[-1][1][1])
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            radius = (dx * dx + dy * dy) ** 0.5
            tones = next((t for r, t in rings if radius <= r), rings[-1][1])
            img.putpixel((x, y), tones[0 if dx + dy < -4 else 2 if dx + dy > 4 else 1])
    return img


def flange() -> Image.Image:
    iron = (PLATE['1'], PLATE['3'], PLATE['4'])
    hole = ((14, 12, 16, 255), (22, 20, 24, 255), (40, 38, 46, 255))
    img = disc_picture(((3.4, hole), (4.6, (PLATE['6'], PLATE['5'], PLATE['2'])), (99, iron)))
    bolts(img, PLATE['0'], PLATE['6'], (3, 3), (12, 3), (3, 11), (12, 11), (7, 1), (7, 13), (1, 7), (14, 7))
    return img


def door(charged: bool) -> Image.Image:
    """The charge door: a dished iron cover with a clamp bar; a mica window with the green salt behind it."""
    rim, dish = (CASTING['0'], CASTING['1'], CASTING['3']), (CASTING['1'], CASTING['2'], CASTING['3'])
    img = disc_picture(((5.6, dish), (99, rim)))
    rect(img, 1, 7, 14, 7, PLATE['1'])
    rect(img, 1, 8, 14, 9, PLATE['4'])
    window = [VERDIGRIS[k] for k in 'abcd'] if charged else [CASTING['3']] * 4
    rect(img, 5, 5, 10, 10, PLATE['6'])
    rect(img, 6, 6, 9, 9, window[1])
    dots(img, window[0], (6, 6), (7, 6), (6, 7))
    dots(img, window[2], (9, 7), (8, 9), (7, 8))
    dots(img, window[3], (9, 9), (9, 8))
    bolts(img, PLATE['0'], PLATE['6'], (2, 7), (13, 7))
    return img


def setting(stained: bool) -> Image.Image:
    """Mortared firebrick, a hoop round the top course; in front the copper salt has run down from the door."""
    img = buff_wall()
    hoop(img, 9, (2, 7, 12) if not stained else (1, 14))
    if stained:
        for x, y0, y1 in ((5, 10, 13), (6, 9, 12), (9, 10, 14), (10, 9, 11), (11, 11, 12)):
            for y in range(y0, y1 + 1):
                img.putpixel((x, y), mix(img.getpixel((x, y)), VERDIGRIS['b' if y < y1 else 'c'], 0.62))
        dots(img, VERDIGRIS['a'], (6, 10), (9, 11))
    return img


def setting_top() -> Image.Image:
    img = buff_wall()
    shadow(img, 0.4, (0, 2, 15, 13))
    return img


# ---- blocks: conveyor and automation (scripts/generate_m4x_gaps_data.py)

BELT = pal(a=(128, 118, 106), b=(84, 77, 72), c=(68, 62, 59), d=(55, 50, 49), e=(42, 38, 39))
VARNISH = pal(a=(178, 104, 58), b=(146, 78, 42), c=(116, 58, 33), d=(82, 40, 26), e=(52, 26, 20))
JAPAN = pal(a=(98, 100, 112), b=(62, 63, 74), c=(46, 46, 55), d=(34, 33, 41), e=(22, 21, 27))
RIME = pal(a=(255, 255, 255), b=(234, 245, 252), c=(206, 228, 242), d=(168, 200, 224), e=(126, 162, 194))
INK, RED, ENAMEL = (40, 34, 38, 255), (206, 40, 30, 255), ((255, 251, 238, 255), (240, 234, 216, 255), (212, 204, 184, 255))


def belt_top(running: bool) -> Image.Image:
    """Canvas laid in arrow heads four rows apart, so that belts tile; running, every column is one long streak."""
    def tone(x: int, y: int):
        if x in (4, 11):
            return BELT['a'] if running or (y * 5 + x) % 7 else BELT['b']
        if x in (3, 5, 10, 12) and (running or (y * 3 + x) % 4 == 0):
            return BELT['b']
        if running:
            return BELT['ccdcddcdcddcdccc'[x]]
        return BELT['bcdd'[(y - int(abs(x - 7.5))) % 4]]
    return per_pixel(tone)


def belt_side() -> Image.Image:
    img = ground(PLATE, '3', '3324', 'conveyor rail', 0.3, 4)
    rect(img, 0, 0, 15, 0, BELT['b'])
    rect(img, 0, 1, 15, 1, BELT['e'])
    rect(img, 0, 4, 15, 4, PLATE['1'])
    rect(img, 0, 5, 15, 5, PLATE['4'])
    dots(img, PLATE['6'], (4, 5), (12, 5))
    for x0, art_rows in ((0, ('1223', '2064', '2604', '3445')), (4, ('1223', '2334', '2334', '3445'))):
        for y, row in enumerate(art_rows):
            for x, key in enumerate(row):
                img.putpixel((x0 + x, 8 + y), PLATE[key])
    return img


def dial(hot: bool) -> Image.Image:
    """Brass rim, enamel face, a red mark high on the right; the pointer lies left of it, or beyond it."""
    img = disc_picture(((5.4, ENAMEL), (6.4, (BRASS_RIM[2], BRASS_RIM[3], BRASS_RIM[2])), (99, BRASS_RIM[:3])))
    dots(img, INK, (3, 8), (4, 5), (7, 3), (12, 8), (4, 10), (11, 10))
    dots(img, RED, (10, 4), (11, 5), (11, 4))
    for x, y in ((8, 7), (9, 7), (10, 7), (11, 8)) if hot else ((7, 7), (6, 6), (5, 6), (7, 6)):
        img.putpixel((x, y), INK)
    dots(img, INK, (7, 8), (8, 8), (8, 7), (7, 7))
    return img


BRASS_RIM = ((255, 244, 170, 255), (232, 204, 92, 255), (178, 142, 48, 255), (110, 82, 28, 255))


def scale_board() -> Image.Image:
    wood = pal(a=(226, 202, 156), b=(208, 182, 134), c=(184, 156, 110), d=(140, 112, 74))
    img = ground(wood, 'b', 'abc', 'scale', 0.4, 5)
    for y in range(3, 13):  # notches: long every third, short between
        rect(img, 5, y, 7 if y % 3 == 0 else 5, y, INK if y % 3 == 0 else wood['d'])
    rect(img, 10, 3, 10, 12, wood['d'])
    dots(img, RED, (9, 4), (9, 5))
    return img


def varnished() -> Image.Image:
    img = ground(VARNISH, 'c', 'bccd', 'varnish', 0.5, 7)
    rect(img, 0, 0, 15, 0, VARNISH['a'])
    rect(img, 0, 1, 15, 1, VARNISH['b'])
    rect(img, 0, 15, 15, 15, VARNISH['e'])
    rect(img, 0, 14, 15, 14, VARNISH['d'])
    dots(img, BRASS_RIM[1], (3, 4), (12, 4), (3, 11), (12, 11))
    dots(img, VARNISH['e'], (4, 5), (13, 5), (4, 12), (13, 12))
    return img


def winding(tones: tuple, across: bool) -> Image.Image:
    """Close turns of wire: light, plain, shade; across: a turn is a column."""
    return per_pixel(lambda x, y: tones[(x if across else y) % 3] if ((y if across else x) * 5 + (x if across else y) // 3 * 3) % 11 else tones[1])


def japanned() -> Image.Image:
    img = ground(JAPAN, 'c', 'bccd', 'contactor', 0.3, 5)
    rect(img, 0, 0, 15, 0, JAPAN['b'])
    rect(img, 0, 0, 0, 15, JAPAN['b'])
    rect(img, 0, 15, 15, 15, JAPAN['e'])
    rect(img, 15, 1, 15, 15, JAPAN['d'])
    bolts(img, JAPAN['a'], JAPAN['e'], (2, 2), (13, 2), (2, 12), (13, 12))
    dots(img, JAPAN['a'], (5, 0), (6, 0), (0, 7), (11, 0))
    return img


def hopper_side() -> Image.Image:
    img = ground(PLATE, '3', '3324', 'feeder', 0.35, 4)
    for y in (2, 10):
        rect(img, 0, y, 15, y, PLATE['1'])
        rect(img, 0, y + 1, 15, y + 1, PLATE['5'])
        bolts(img, PLATE['0'], PLATE['5'], *((x, y + 3) for x in (3, 8, 13)))
    return img


def hopper_top() -> Image.Image:
    img = ground(PLATE, '2', '2213', 'feeder lid', 0.35, 4)
    rect(img, 2, 1, 13, 1, PLATE['0'])
    rect(img, 2, 1, 2, 12, PLATE['1'])
    rect(img, 13, 2, 13, 12, PLATE['4'])
    rect(img, 2, 12, 13, 12, PLATE['5'])
    rect(img, 4, 3, 11, 10, PLATE['5'])
    rect(img, 5, 4, 10, 9, (18, 16, 20, 255))
    bolts(img, PLATE['0'], PLATE['5'], (3, 2), (12, 2), (3, 10), (12, 10))
    return img


# ---- blocks: the air liquefier (scripts/generate_m4e_latechem_data.py)

def rime() -> Image.Image:
    return ground(RIME, 'b', 'aacd', 'rime', 0.55, 3)


def outlet(running: bool) -> Image.Image:
    """The flange of the Deacon reactor with frost on it: a ring round the bore, or nearly all of it."""
    img, white = flange(), rime()
    for y in range(16):
        for x in range(16):
            radius = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            ragged = (x * 7 + y * 11) % 5 * 0.3
            if radius > 3.4 and (running or radius < 4.3 + ragged):
                img.putpixel((x, y), mix(img.getpixel((x, y)), white.getpixel((x, y)), 0.82 if running else 0.7))
    if running:
        bolts(img, PLATE['2'], PLATE['5'], (3, 3), (12, 3), (3, 11), (12, 11))
    return img


def cold_box(running: bool) -> Image.Image:
    img = ground(PLATE, '2', '2213', 'cold box', 0.35, 5)
    for y in (4, 11):
        rect(img, 0, y, 15, y, PLATE['0'])
        rect(img, 0, y + 1, 15, y + 1, PLATE['4'])
        bolts(img, PLATE['0'], PLATE['5'], *((x, y - 2) for x in (4, 7, 11)))
    white = rime()
    for x in range(16):
        reach = (3, 5, 2, 4, 6, 3, 2, 5, 7, 3, 4, 2, 6, 4, 3, 5)[x]
        for y in range(16):
            below = (y - 5) % 7  # rows under a joint
            if running and (below < reach or (x * 3 + y) % 5 < 2):
                img.putpixel((x, y), mix(img.getpixel((x, y)), white.getpixel((x, y)), 0.85 if below < reach - 1 else 0.6))
            elif not running and below < reach // 3:
                img.putpixel((x, y), mix(img.getpixel((x, y)), RIME['b'], 0.55))
    return img


def cold_box_top() -> Image.Image:
    img = ground(PLATE, '2', '2213', 'cold box top', 0.35, 5)
    rect(img, 3, 3, 12, 3, PLATE['0'])
    rect(img, 3, 3, 3, 12, PLATE['1'])
    rect(img, 12, 4, 12, 12, PLATE['4'])
    rect(img, 3, 12, 12, 12, PLATE['5'])
    for y in range(16):
        for x in range(16):
            if 2.4 < ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5 < 3.6:
                img.putpixel((x, y), PLATE['5'])
    bolts(img, PLATE['0'], PLATE['6'], (4, 4), (11, 4), (4, 10), (11, 10))
    return img


def blocks() -> dict[str, Image.Image]:
    return {'deacon_reactor_front': setting(True), 'deacon_reactor_side': setting(False), 'deacon_reactor_top': setting_top(),
            'deacon_retort': retort(False), 'deacon_retort_hot': retort(True), 'deacon_flange': flange(),
            'deacon_door': door(False), 'deacon_door_charged': door(True),
            'conveyor_belt_side': belt_side(), 'conveyor_belt_top': belt_top(False), 'conveyor_belt_top_running': belt_top(True),
            'thermo_plug': dial(False), 'thermo_plug_hot': dial(True), 'stock_rod': scale_board(),
            'current_relay': varnished(), 'relay_coil': winding(BRASS_RIM[:3], False),
            'contactor': japanned(), 'contactor_coil': winding(((214, 122, 74, 255), (168, 78, 46, 255), (96, 40, 30, 255)), True),
            'feeder_side': hopper_side(), 'feeder_top': hopper_top(),
            'air_liquefier_front': outlet(False), 'air_liquefier_front_running': outlet(True), 'air_liquefier_side': cold_box(False),
            'air_liquefier_side_running': cold_box(True), 'air_liquefier_top': cold_box_top(), 'air_liquefier_rime': rime()}


def main() -> None:
    named = []
    for folder, group in ((BLOCK, blocks()), (ITEM, items())):
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
            named.append((name, img))
    save(atlas(named), PREVIEW / 'atlas_second_pass.png')
    print(f'{len(named)} second-pass textures painted: ' + ' '.join(name for name, _ in named))


if __name__ == '__main__':
    main()

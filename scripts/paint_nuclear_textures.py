#!/usr/bin/env python3
"""Paint the textures of radioactivity and nuclear power (com.trtr.radiation, com.trtr.reactor).

Run:  python scripts/paint_nuclear_textures.py        (before paint_looks_textures.py)
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and preview sheets at
scripts/_texture_inspect/atlas_nuclear*.png. Same input, same output.
"""
from __future__ import annotations

from PIL import Image

from paint_geology_textures import LEAD, dots, float_pile, host_buff, host_grey, scatter, tiling_sheet
from paint_life_textures import LOW, heap, outline, pile, ramp, stroke
from paint_m2_textures import art, atlas, pal, stamp
from paint_textures import BLOCK, ITEM, PREVIEW, save

PITCH = pal(_1=(158, 166, 176), _2=(74, 78, 88), _3=(46, 48, 56), _4=(29, 30, 37), _5=(16, 16, 21), y=(226, 186, 60), g=(150, 170, 62))
CANARY = pal(_1=(255, 246, 150), _2=(244, 214, 74), _3=(222, 180, 46), _4=(178, 134, 34), _5=(120, 88, 30))
BRASS = {'h': (250, 226, 144, 255), 'l': (222, 182, 90, 255), 'm': (172, 130, 58, 255), 'd': (114, 80, 38, 255)}
STEEL = {'H': (226, 232, 240, 255), 'L': (178, 186, 198, 255), 'M': (128, 136, 150, 255), 'D': (78, 84, 98, 255)}
GLASS = {'a': (240, 250, 248, 255), 'b': (196, 222, 218, 255), 'c': (140, 176, 174, 255), 'e': (74, 104, 106, 255)}
WOOD = {'W': (190, 126, 74, 255), 'X': (156, 98, 56, 255), 'Y': (114, 68, 40, 255), 'Z': (74, 42, 28, 255)}
GLOW = {'1': (236, 255, 220, 255), '2': (176, 250, 150, 255), '3': (110, 224, 110, 255), '4': (58, 162, 86, 255), '5': (28, 96, 62, 255)}


def sprite(palette, *lines: str) -> Image.Image:
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    stamp(img, {'k': (0, 0, 0, 255), **palette}, art(*lines), 0, 0)
    return img


# ---- ore
KIDNEY = {  # pitchblende grows in kidney-shaped crusts with a pitchy gloss
    's': ('12', '34'), 'm': ('.12.', '1223', '2344', '.45.'),
    'l': ('.122..', '122312', '233423', '344534', '.4554.'), 'x': ('..122...', '.12231..', '1223412.', '22344223', '33453234', '.4553345', '...4455.')}
DUST = {'s': ('.2', '34'), 'm': ('.2.3', '2334', '.34.'), 'l': ('..23.2', '.23334', '23344.', '.344..'), 'x': ('...22.3.', '.223334.', '22333443', '.3344434', '..445.4.')}
SIZES = {'poor': 'mmss', 'medium': 'llmmss', 'rich': 'xxlmss'}


def ores() -> dict[str, Image.Image]:
    out = {}
    for grade, sizes in SIZES.items():
        img = host_grey()
        scatter(img, PITCH, [KIDNEY[size] for size in sizes], 911, overlap=0.12 if grade == 'rich' else 0.0)
        spots = {'poor': ((3, 4), (12, 9)), 'medium': ((3, 4), (4, 5), (12, 9), (8, 14), (14, 2)),
                 'rich': ((3, 4), (4, 5), (12, 9), (13, 9), (8, 14), (14, 2), (1, 10), (9, 6))}[grade]
        dots(img, PITCH['y'][:3], *spots)  # the yellow and green bloom of weathered uranium
        dots(img, PITCH['g'][:3], *((x + 1, y) for x, y in spots[1:]))
        out[f'pitchblende_ore_{grade}'] = img
        img = host_buff()
        scatter(img, CANARY, [DUST[size] for size in sizes], 733, overlap=0.12 if grade == 'rich' else 0.0)
        out[f'carnotite_ore_{grade}'] = img
    return out


def pitchblende_float() -> Image.Image:
    dark = {**PITCH, '1': (128, 134, 146, 255)}
    return float_pile((14, 14, 17), dark, dark, ((PITCH, ('.y.', 'yg.', '.g'), 6, 7), (PITCH, ('12', '24'), 9, 8), (PITCH, ('y', 'g'), 13, 12), (PITCH, ('1.', '.1'), 3, 14)))


def lead_bricks() -> Image.Image:
    """Cast lead bricks laid in bond: soft edges, a dull blue-grey face, a bright scratch here and there."""
    img = Image.new('RGBA', (16, 16), LEAD['3'])
    for row in range(4):
        y = row * 4
        shift = 0 if row % 2 == 0 else 4
        for x in range(16):
            across = (x + shift) % 8
            for dy in range(4):
                tone = '5' if dy == 3 or across == 7 else '2' if dy == 0 or across == 0 else '3' if (x * 5 + (y + dy) * 3) % 7 else '4'
                img.putpixel((x, y + dy), LEAD[tone])
    dots(img, LEAD['1'][:3], (1, 0), (9, 0), (5, 4), (13, 4), (2, 8), (10, 8), (6, 12), (14, 12), (3, 1), (11, 9))
    return img


def luminous_plate() -> Image.Image:
    """The painted face: green light brightest in the middle, brush strokes across it."""
    img = Image.new('RGBA', (16, 16), GLOW['4'])
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            tone = '2' if d < 3 else '3' if d < 5 else '4'
            if (y + x // 5) % 4 == 0 and tone != '4':
                tone = str(int(tone) - 1)
            img.putpixel((x, y), GLOW[tone])
    return img


# ---- items
def yellowcake() -> Image.Image:
    shades = ramp((255, 240, 128), (246, 206, 52), (218, 166, 34), (166, 116, 28), (106, 72, 26))
    img = heap(shades, LOW, 0.5, 'yellowcake')
    dots(img, shades['1'][:3], (6, 8), (9, 9), (4, 11), (11, 11))
    return outline(img)


def radium_barium_chloride() -> Image.Image:
    salt = ramp((255, 255, 255), (238, 238, 226), (208, 208, 196), (162, 164, 158), (108, 112, 112))
    return pile(salt, (('.112.', '11223', '12234', '12344', '.344.'), 1, 5), (('112.', '1223', '2234', '344.'), 8, 4), (('.12..', '11223', '12234', '.234.'), 4, 9),
                (('112', '223', '34.'), 10, 9), (('12', '34'), 2, 12))


def radium_concentrate() -> Image.Image:
    salt = ramp((255, 255, 248), (232, 244, 214), (200, 222, 172), (148, 178, 128), (96, 124, 92))
    img = pile(salt, (('..1..', '.112.', '11223', '12234', '12344', '.344.'), 2, 4), (('.12.', '1123', '1234', '.34.'), 8, 5), (('112.', '1223', '2234', '.34.'), 6, 10))
    dots(img, GLOW['2'][:3], (5, 6), (10, 7), (8, 11))
    return img


def zinc_sulfide() -> Image.Image:
    shades = ramp((255, 255, 250), (238, 244, 226), (212, 224, 200), (164, 182, 164), (112, 132, 122))
    img = heap(shades, LOW, 0.5, 'zinc sulfide')
    dots(img, GLOW['2'][:3], (6, 9), (9, 8), (4, 12), (11, 11), (8, 13))
    return outline(img)


def silver_nitrate() -> Image.Image:
    """Flat clear plates; the edges are already turning dark in the light."""
    salt = ramp((255, 255, 255), (230, 236, 242), (196, 206, 216), (146, 156, 170), (92, 96, 112), d=(70, 62, 72))
    return pile(salt, (('.1111.', '112223', '122334', '.3344d'), 1, 4), (('.111.', '11223', '12234', '.34dd'), 9, 6), (('.11112.', '1122233', '1222334', '.33344d'), 3, 10))


def counter_wire() -> Image.Image:
    """A coil of fine grey wire tied with a thread."""
    return sprite({'a': (226, 230, 238, 255), 'b': (172, 178, 190, 255), 'c': (118, 124, 138, 255), 'd': (72, 76, 90, 255), 'r': (196, 74, 58, 255)},
                  '................', '....kkkkkkk.....', '...kaaabbbbk....', '..kabkkkkkcck...', '.kabkaabbckcck..', '.kakabkkkccdck..', 'kabkak...kbkck..', 'kabkak...kbkck..',
                  'kabkbk...kckdk..', '.kakbbkkkccdck..', '.krrkbbcccdkdk..', '..krrkkkkkddkbk.', '...kbbbccddkkabk', '....kkkkkkk..kak', '..............k.', '................')


VIAL = ('.....kkkkk......', '....kWXXYk......', '....kkXYkk......', '.....kabk.......', '.....kbck.......', '....kkbckk......', '...kabbbcek.....', '..kab....cek....',
        '..kb......ck....', '..kb......ck....', '..kb......ck....', '..kab....cck....', '..kccccccccek...', '...kkkkkkkkk....', '................', '................')


def radium_salt() -> Image.Image:
    """A pinch of salt in a stoppered flask, glowing by its own light."""
    img = sprite({**WOOD, **GLASS}, *(line.replace('.', '.') for line in VIAL))
    for y, x0, x1 in ((7, 5, 8), (8, 4, 9), (9, 4, 9), (10, 4, 9), (11, 5, 8)):
        for x in range(x0, x1 + 1):
            tone = GLASS['e'] if y < 9 else GLOW['1'] if (x + y) % 5 == 0 else GLOW['2'] if x < 7 else GLOW['3']
            img.putpixel((x, y), tone)
    dots(img, GLOW['4'][:3], (5, 8), (7, 8))
    dots(img, GLASS['a'][:3], (4, 8))
    return img


def luminous_paint() -> Image.Image:
    """A small tin of glowing paint with the brush laid across it."""
    return sprite({**STEEL, **{f'{k}': v for k, v in GLOW.items()}, **WOOD, **BRASS},
                  '.............kk.', '............kWXk', '...........kWXk.', '..........kWXk..', '...kkkkkkkhlk...', '..kHL11122mk....', '.kH11222223Mk...', '.kL122222334k...',
                  '.kHLLL333MMDk...', '.kHLLMMMMMDDk...', '.kHLL3LMMMDDk...', '.kHL32LMMMDDk...', '.kHLL3MMMMDDk...', '..kLLMMMMDDk....', '...kkkkkkkk.....', '................')


def geiger_tube() -> Image.Image:
    """A glass tube with a copper cylinder in it, a tungsten wire down the middle and a brass cap on each end."""
    return sprite({**GLASS, **BRASS, 'C': (226, 144, 92, 255), 'O': (178, 98, 58, 255), 'Q': (120, 62, 40, 255), 'w': (250, 250, 255, 255)},
                  '................', '............kk..', '...........khlk.', '..........klmmdk', '.........kblmdk.', '........kaCkdk..', '.......kaCOwbk..', '......kaCOwQck..',
                  '.....kaCOwQck...', '....kaCOwQck....', '...khCOwQck.....', '..khlOwQck......', '..klmmQck.......', '.kwkmdkk........', '.kk.kk..........', '................')


def photographic_plate() -> Image.Image:
    """A pane wrapped in black paper, one corner turned back to show the milky emulsion."""
    return sprite({'p': (74, 70, 78, 255), 'q': (52, 48, 56, 255), 'r': (34, 31, 38, 255), 's': (98, 94, 104, 255), 'a': (250, 246, 226, 255), 'b': (226, 220, 196, 255), 'R': (176, 44, 40, 255)},
                  '................', '..kkkkkkkkkkkk..', '..ksssssssskaak.', '..kspppppppkaabk', '..kspppppppqkbbk', '..kspppppppqqkkk', '..ksppppppppqqk.', '..kRRRRRRRRRRRk.',
                  '..kspppppppqqqk.', '..ksppppppqqqrk.', '..ksppppppqqqrk.', '..kspppppqqqrrk.', '..kpppppqqqrrrk.', '..kqqqqqqrrrrrk.', '...kkkkkkkkkkk..', '................')


def developed_plate() -> Image.Image:
    """The print: a glass negative with the black smudge of a stone in the middle and a lighter cross of shadow."""
    return sprite({'a': (244, 240, 224, 255), 'b': (220, 214, 194, 255), 'c': (186, 180, 164, 255), '1': (120, 114, 110, 255), '2': (72, 68, 70, 255), '3': (34, 32, 36, 255)},
                  '................', '..kkkkkkkkkkkk..', '..kaaaaaaaaabk..', '..kaaaaaaaabbk..', '..kaaa1221abbk..', '..kaa123321bbk..', '..kaa2333321bk..', '..ka12333332bk..',
                  '..ka12333332ck..', '..kaa1233321ck..', '..kaab12221bck..', '..kaabb111bbck..', '..kabbbbbbbcck..', '..kbbbbbbcccck..', '...kkkkkkkkkk...', '................')


def scintillation_screen() -> Image.Image:
    """Crookes' spinthariscope: a short brass tube with a lens in one end; behind the lens the screen, dark, full of sparks."""
    return sprite({**BRASS, 's': (22, 40, 34, 255), 't': (36, 66, 52, 255), '1': GLOW['1'], '3': GLOW['3']},
                  '................', '.....kkkkkk.....', '...kkhhllllkk...', '..khhlkkkklmmk..', '..khkkttttkkmdk.', '.khlktst1sttkmdk', '.khktt3ssst3kmdk', '.kllkts1sts1skdk',
                  '.kllktsss3sstkdk', '.klmkt3ststsskdk', '.klmmktss1stkmdk', '..kmmkktt3tkkddk', '..kkmmmkkkkmdddk', '...kkmmmmmdddkk.', '.....kkkkkkkk...', '................')


def film_badge() -> Image.Image:
    """A brass frame with a pin; behind it the wrapped film, one half under a lead window."""
    return sprite({**BRASS, **STEEL, 'p': (70, 66, 76, 255), 'q': (46, 42, 52, 255), 'e': (240, 236, 220, 255), 'R': (190, 52, 44, 255)},
                  '......kkkk......', '.....kHLMDk.....', '......kkkk......', '...kkkkkkkkkk...', '..khhhllllllmk..', '..khkkkkkkkkmk..', '..khkppkLLMkmk..', '..klkppkLLMkmk..',
                  '..klkpqkLMDkmk..', '..klkpqkLMDkdk..', '..klkqqkMMDkdk..', '..klkkkkkkkkdk..', '..kmkeReeeekdk..', '..kmkkkkkkkkdk..', '..kmmmmmmdddk...', '...kkkkkkkkk....')


def radium_tube() -> Image.Image:
    """A sealed glass needle in a split lead pot, green light between the halves."""
    return sprite({'1': LEAD['1'], '2': LEAD['2'], '3': LEAD['3'], '4': LEAD['4'], '5': LEAD['5'], 'g': GLOW['1'], 'h': GLOW['2'], 'i': GLOW['3'], 'j': GLOW['4']},
                  '................', '....kkkk.kkkk...', '...k1122k2334k..', '..k11222kh3344k.', '..k1222kghk344k.', '..k1223khik344k.', '..k1223kghk445k.', '..k2223khik445k.',
                  '..k2233kghk445k.', '..k2233khik455k.', '..k2333kghk455k.', '..k2333khjk455k.', '..k3334kijk555k.', '...k3344k5555k..', '....kkkkkkkkk...', '................')


COUNTER = ('....kkkkkkkk....', '...kWkkkkkkWk...', '...kWk....kWk...', '.kkkkkkkkkkkkkk.', '.kWWWWXXXXXXXYk.', '.kWkkkkkkXXCCYk.', '.kWkeeeekXCOOYk.', '.kWkeEeekXCOQYk.',
           '.kWkeeEekXCOQYk.', '.kWkkkkkkXCOQYk.', '.kXXXXXXXXCOQZk.', '.kXhXNXXXYCOQZk.', '.kXXXXXXYYCOQZk.', '.kXYYYYYYYYYZZk.', '.kkkkkkkkkkkkkk.', '................')


def geiger_counter(on: bool) -> Image.Image:
    """A wooden box with a handle, a dial, a switch and a lamp, and the copper counter tube clipped to its side."""
    img = sprite({**WOOD, **BRASS, 'C': (236, 156, 100, 255), 'O': (190, 106, 62, 255), 'Q': (126, 66, 42, 255), 'e': (248, 242, 216, 255) if on else (196, 190, 168, 255),
                  'E': (212, 48, 38, 255) if on else (82, 72, 70, 255), 'N': (255, 118, 60, 255) if on else (92, 40, 34, 255)}, *COUNTER)
    if on:  # the needle swings over
        dots(img, (248, 242, 216), (5, 7), (6, 8))
        dots(img, (212, 48, 38), (6, 7), (7, 6), (5, 8))
    return img


# ---- the pile
SOOT = pal(_1=(120, 122, 132), _2=(88, 90, 100), _3=(66, 67, 76), _4=(50, 50, 58), _5=(34, 34, 41))
SLICK = pal(_1=(150, 156, 170), _2=(108, 113, 126), _3=(82, 86, 98), _4=(62, 65, 76), _5=(42, 44, 53))
CHERENKOV = {'1': (232, 250, 255, 255), '2': (150, 222, 255, 255), '3': (76, 168, 250, 255), '4': (40, 104, 214, 255)}


def machined(p, seams: tuple[int, ...]) -> Image.Image:
    """Planed bars of graphite, stacked and keyed: a lit top edge and a dark joint on every bar, a sheen drawn slantwise."""
    img = Image.new('RGBA', (16, 16), p['3'])
    for y in range(16):
        for x in range(16):
            row = y % 8
            shift = 0 if y < 8 else seams[0]
            across = (x + shift) % 16
            tone = '5' if row == 7 or across == 15 else '2' if row == 0 or across == 0 else '4' if (x * 7 + y * 5) % 13 == 0 else '3'
            if tone == '3' and (x + 2 * y) % 16 in (3, 4):
                tone = '2'
            img.putpixel((x, y), p[tone])
    dots(img, p['1'][:3], (2, 0), (3, 0), (10, 0), (6, 8), (12, 8))
    return img


def holes(img: Image.Image, spots, fill) -> Image.Image:
    """Bored holes, 4 across; fill: how many hold a slug, whose aluminium end shows."""
    for index, (x, y) in enumerate(spots):
        stamp(img, {'a': SLICK['1'], 'b': SLICK['5'], 'c': (14, 14, 18, 255), 'd': (24, 24, 30, 255)}, ('.bb.', 'bccd', 'bcdd', '.da.'), x, y)
        if index < fill:
            stamp(img, {'1': (240, 244, 248, 255), '2': (196, 204, 214, 255), '3': (146, 154, 168, 255), '4': (98, 106, 120, 255)}, ('.12.', '1223', '2234', '.34.'), x, y)
    return img


FOUR = ((2, 2), (10, 2), (2, 10), (10, 10))


def rod_channel_end() -> Image.Image:
    img = machined(SLICK, (8,))
    stamp(img, {'a': SLICK['1'], 'b': SLICK['5'], 'c': (12, 12, 16, 255), 'd': (26, 26, 32, 255), 's': (150, 158, 172, 255)},
          ('..bbbb..', '.bssssb.', 'bsccccsd', 'bsccccsd', 'bsccccsd', 'bsccccsd', '.dssssa.', '..daaa..'), 4, 4)
    return img


def fuel_glow() -> Image.Image:
    img = Image.new('RGBA', (16, 16), CHERENKOV['3'])
    for y in range(16):
        for x in range(16):
            tone = '1' if x % 4 in (1,) else '2' if x % 4 in (0, 2) else '4'
            if (x // 4 + y) % 7 == 0 and tone == '2':
                tone = '3'
            img.putpixel((x, y), CHERENKOV[tone])
    return img


def fuel_cask() -> Image.Image:
    """Grey paint over ribbed steel, chipped at the ribs."""
    img = Image.new('RGBA', (16, 16), (150, 158, 164, 255))
    for y in range(16):
        for x in range(16):
            tone = (178, 186, 190) if x % 4 == 0 else (120, 128, 136) if x % 4 == 3 else (150, 158, 164)
            img.putpixel((x, y), (*tone, 255))
    dots(img, (96, 88, 84), (4, 3), (5, 3), (12, 9), (0, 13), (9, 6))
    dots(img, (206, 212, 214), (8, 2), (0, 7), (12, 12))
    return img


def fuel_cask_label() -> Image.Image:
    """The sign: a trefoil on yellow."""
    img = Image.new('RGBA', (16, 16), (248, 208, 58, 255))
    ink = {'m': (140, 28, 110, 255), 'n': (100, 18, 80, 255), 'e': (190, 146, 32, 255), 'h': (255, 232, 130, 255)}
    stamp(img, ink, art('hhhhhhhhhhhhhhhe', 'h..............e', 'h..............e', 'h.mmm......mmm.e', 'h.mmmm....mmmm.e', 'h.mmmmm..mmmmm.e', 'h.nmmmm..mmmmn.e', 'h..nmm.mm.mmn..e',
                        'h.....mmmm.....e', 'h......mm......e', 'h..............e', 'h.....mmmm.....e', 'h....mmmmmm....e', 'h....nmmmmn....e', 'h.....nnnn.....e', 'heeeeeeeeeeeeeee'), 0, 0)
    return img


def rod(body, cap, spots=()) -> Image.Image:
    """A stout bar lying from bottom left to top right."""
    img = sprite({'1': body[0], '2': body[1], '3': body[2], '4': body[3], 'a': cap[0], 'b': cap[1], 'c': cap[2]},
                 '................', '...........kk...', '..........kaak..', '.........k1abbk.', '........k112bck.', '.......k11223k..', '......k11223k...', '.....k11223k....',
                 '....k11223k.....', '...k11223k......', '..k11223k.......', '.kaa223k........', '.kabb3k.........', '..kbck..........', '...kk...........', '................')
    dots(img, body[0][:3], *spots)
    return img


URANIUM = ((196, 194, 186, 255), (150, 146, 138, 255), (108, 102, 98, 255), (72, 66, 66, 255))
ALUMINIUM = ((248, 252, 255, 255), (212, 220, 230, 255), (166, 176, 190, 255), (118, 128, 144, 255))
OXIDE = ((104, 88, 78, 255), (74, 60, 54, 255), (52, 42, 40, 255), (34, 27, 28, 255))


def pellets() -> Image.Image:
    lump = {'k': (0, 0, 0, 255), '1': OXIDE[0], '2': OXIDE[1], '3': OXIDE[2], '4': OXIDE[3], 'w': (140, 122, 108, 255)}
    pellet = ('.w11.', 'w1112', '21123', '32234', '32334', '.344.')
    return pile(lump, (pellet, 1, 3), (pellet, 8, 1), (pellet, 9, 8), (pellet, 3, 9))


def fuel_can() -> Image.Image:
    return sprite({'1': ALUMINIUM[0], '2': ALUMINIUM[1], '3': ALUMINIUM[2], '4': ALUMINIUM[3], 'd': (52, 58, 72, 255), 'e': (84, 92, 108, 255)},
                  '................', '.....kkkkkk.....', '....k122233k....', '...k1kkkkkk4k...', '...k2kddeek4k...', '...k12kkkk34k...', '...k1122334dk...', '...k1122334dk...',
                  '...k1122334dk...', '...k1122334dk...', '...k1122334dk...', '...k1122334dk...', '...k2222334dk...', '....k223344k....', '.....kkkkkk.....', '................')


def slug(mark) -> Image.Image:
    img = rod(ALUMINIUM, (ALUMINIUM[1], ALUMINIUM[2], ALUMINIUM[3]))
    for x, y in ((6, 8), (7, 9), (7, 7), (8, 8), (8, 6)):  # a painted band tells what is inside
        dots(img, mark, (x, y))
    dots(img, tuple(int(c * 0.7) for c in mark), (8, 9), (9, 8), (9, 7))
    return img


def neutron_source() -> Image.Image:
    """A brass capsule with a ring bolt; the seam glows."""
    return sprite({**BRASS, '1': GLOW['1'], '2': GLOW['2'], 's': STEEL['L'], 't': STEEL['D']},
                  '......kkkk......', '.....kskktk.....', '.....kskktk.....', '......kkkk......', '....kkhlmdkk....', '...khhllllmdk...', '...khllllmmdk...', '...khllllmmdk...',
                  '...k12211221k...', '...k21122112k...', '...khllllmmdk...', '...khllllmmdk...', '...klllmmmddk...', '....kkmmddkk....', '......kkkk......', '................')


def corked(liquid, extra=()) -> Image.Image:
    """The mod's round flask with a cork; liquid: four tones, light to dark."""
    img = sprite({**WOOD, **GLASS}, *VIAL)
    for y, x0, x1 in ((7, 5, 8), (8, 4, 9), (9, 4, 9), (10, 4, 9), (11, 5, 8)):
        for x in range(x0, x1 + 1):
            img.putpixel((x, y), liquid[min(3, max(0, (x - x0) // 2 + (y - 7) // 2))])
    dots(img, GLASS['a'][:3], (4, 8), (5, 7))
    for color, x, y in extra:
        dots(img, color, (x, y))
    return img


def capsule() -> Image.Image:
    return sprite({'1': ALUMINIUM[0], '2': ALUMINIUM[1], '3': ALUMINIUM[2], '4': ALUMINIUM[3], 'y': (248, 226, 96, 255), 'z': (214, 178, 48, 255)},
                  '................', '................', '..........kkk...', '.........k122k..', '........k1223k..', '.......kyy234k..', '......kyyz34k...', '.....kyyzz4k....',
                  '....k1yzz4k.....', '...k1223k.......', '...k2234k.......', '...k334k........', '....kkk.........', '................', '................', '................')


def main() -> None:
    blocks = {**ores(), 'pitchblende_float': pitchblende_float(), 'lead_bricks': lead_bricks(), 'luminous_plate': luminous_plate(),
              'graphite_block': machined(SOOT, (5,)), 'nuclear_graphite': machined(SLICK, (8,)), 'rod_channel_end': rod_channel_end(),
              **{f'fuel_channel_{fill}': holes(machined(SLICK, (8,)), FOUR, (0, 2, 4)[fill]) for fill in range(3)}, 'fuel_glow': fuel_glow(), 'fuel_cask': fuel_cask(), 'fuel_cask_label': fuel_cask_label()}
    items = {'yellowcake': yellowcake(), 'zinc_sulfide': zinc_sulfide(), 'silver_nitrate': silver_nitrate(), 'counter_wire': counter_wire(), 'radium_barium_chloride': radium_barium_chloride(), 'radium_concentrate': radium_concentrate(), 'radium_salt': radium_salt(),
             'luminous_paint': luminous_paint(), 'geiger_tube': geiger_tube(), 'photographic_plate': photographic_plate(), 'developed_plate': developed_plate(),
             'scintillation_screen': scintillation_screen(), 'film_badge': film_badge(), 'radium_tube': radium_tube(), 'geiger_counter': geiger_counter(False),
             'geiger_counter_on': geiger_counter(True), 'pitchblende_float': pitchblende_float_item(), 'luminous_plate': luminous_plate_item(),
             'uranium_rod': rod(URANIUM, URANIUM[1:], ((5, 8), (9, 5))), 'uranium_pellets': pellets(), 'fuel_can': fuel_can(), 'metal_fuel_slug': slug((214, 60, 48)),
             'oxide_fuel_slug': slug((226, 176, 48)), 'neutron_source': neutron_source(), 'sulfur_capsule': capsule(),
             'heavy_water_flask': corked(((196, 226, 255, 255), (136, 186, 240, 255), (88, 140, 214, 255), (56, 96, 170, 255)), ((( 236, 246, 255), 7, 9),)),
             'phosphorus_tracer': corked(((250, 236, 170, 255), (236, 206, 110, 255), (206, 164, 70, 255), (156, 114, 50, 255)), (((196, 52, 44), 6, 10), ((196, 52, 44), 8, 9)))}
    for name, img in blocks.items():
        if img.getextrema()[3] != (255, 255):
            raise ValueError(f'{name} is not fully opaque')
    for folder, group in ((BLOCK, blocks), (ITEM, items)):
        for name, img in group.items():
            if img.size != (16, 16) or img.mode != 'RGBA':
                raise ValueError(f'{name}: not a 16x16 RGBA texture')
            save(img, folder / f'{name}.png')
    save(atlas([*blocks.items(), *items.items()], scale=6), PREVIEW / 'atlas_nuclear.png')
    save(tiling_sheet(list(blocks.items())), PREVIEW / 'atlas_nuclear_tiling.png')
    print(f'{len(blocks) + len(items)} nuclear textures painted')


def pitchblende_float_item() -> Image.Image:
    """One kidney of pitchblende broken off, with its yellow rind."""
    stone = {**PITCH, 'k': (0, 0, 0, 255)}
    return pile(stone, (('...1122..', '.11222231', '112233342', '122334543', '1y2344554', 'yg3445543', '.yg45544.', '..g4555..'), 3, 4))


def luminous_plate_item() -> Image.Image:
    return sprite({**STEEL, **GLOW}, '................', '..kkkkkkkkkkkk..', '.kHHHLLLLLLMMDk.', '.kHk44444444kDk.', '.kH43333333344k.', '.kH43222222334k.', '.kL43211122334k.', '.kL43211222334k.',
                  '.kL43212222334k.', '.kM43222223334k.', '.kM43222233334k.', '.kM43333333344k.', '.kMk44444444kDk.', '.kDDDDDDDDDDDDk.', '..kkkkkkkkkkkk..', '................')


if __name__ == '__main__':
    main()

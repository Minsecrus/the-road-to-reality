#!/usr/bin/env python3
"""Paint the textures of the arms module (com.trtr.arms): weapons, armour as an item and as it is worn, carbide, the chainsaw.

Run:  python scripts/paint_arms_textures.py        (before paint_looks_textures.py)
Writes 16x16 sprites under textures/item, the board of the shield under textures/block, the worn layers under
textures/models/armor (64x32; 64x64 where com.trtr.arms.client.SuitModels adds shapes of its own in the lower half), and preview
sheets under scripts/_texture_inspect. Same input, same output.
"""
from __future__ import annotations

from random import Random

from PIL import Image

from paint_forge_group_textures import BRONZE, IRON
from paint_gaps_early_textures import draw
from paint_life_textures import outline, ramp
from paint_m2_textures import COPPER, FIRED_CLAY, RAW_CLAY, atlas, paint_mold
from paint_textures import BLOCK, FIBER, ITEM, PREVIEW, WOOD, save
from paint_upgrade_fire_textures import ALLOY_WARES, STEEL_WARE, tinted

CLEAR = (0, 0, 0, 0)
Look = dict[str, Image.Image]

# ---- metals, light to dark: the letters of the tool maps and digits for the armour maps
STEEL = {**STEEL_WARE, **WOOD, **FIBER}
METALS = {'copper': COPPER, 'arsenical': ALLOY_WARES['arsenical'], 'bronze': BRONZE, 'white_bronze': ALLOY_WARES['white_bronze'], 'iron': IRON, 'steel': STEEL_WARE}


def tool(metal: str) -> dict:
    return {**WOOD, **FIBER, 'k': (0, 0, 0, 255), **{key: METALS[metal][key] for key in 'hlmd'}}


# ---------------------------------------------------------------------------------------------------- weapons

SWORD_BLADE = ('............hhl', '...........hhlm', '..........hhlmd', '.........hhlmd', '........hhlmd', '.......hhlmd', '......hhlmd', '.....hhlmd')
SWORD = ('', *SWORD_BLADE[:7], '.hm..hhlmd', '.mhmhhlmd', '..mhhlmd', '...mhhd', '..HLdhhm', '.HLM.mmhm', '.LM....md')
SWORD_HEAD = ('', *SWORD_BLADE, '....hhlmd', '....hlmd', '...llmd', '..lm', '.lm', '.m')
SPEAR = ('', '............hhl', '..........hhllm', '..........hlldm', '.........hllmd', '.........gmmd', '........gfd', '.......HMd', '......HLM', '.....HLM',
         '....HLM', '...HLM', '..HLM', '.HLM', '.LM')
SPEAR_HEAD = ('', '...........hhl', '.........hhllm', '........hhlldm', '.......hhlldm', '.......hlldm', '.......lldmm', '......hmmm', '.....hlmd', '....hlmd', '...hlmd',
              '...lmd', '...dd')
PROD_HEAD = ('', '', '', '......hhhh', '...hhhllllhhh', '..hllmm..mmllh', '..lmd......dml', '.hlm........mlh', '.lm..........ml', '.lm..........ml', '.md..........dm', '.h............h')
CARBIDE = ramp((240, 246, 240), (190, 200, 196), (142, 152, 154), (100, 108, 116), (66, 72, 82))


def carbide_edged(img: Image.Image, spots: tuple[tuple[int, int], ...]) -> Image.Image:
    """Dull grey-green tips let into the steel, each with a thin line of braze behind it."""
    out = img.copy()
    for x, y in spots:
        out.putpixel((x, y), CARBIDE['2'] if (x + y) % 3 else CARBIDE['1'])
        for dx, dy in ((1, 0), (0, 1)):
            at = (x + dx, y + dy)
            if at not in spots and out.getpixel(at)[3] and out.getpixel(at) != (0, 0, 0, 255):
                out.putpixel(at, (214, 168, 74, 255))
                break
    return out


def line(img: Image.Image, a: tuple[int, int], b: tuple[int, int], tone) -> None:
    steps = max(abs(b[0] - a[0]), abs(b[1] - a[1]), 1)
    for i in range(steps + 1):
        at = (round(a[0] + (b[0] - a[0]) * i / steps), round(a[1] + (b[1] - a[1]) * i / steps))
        if 0 <= at[0] < 16 and 0 <= at[1] < 16:
            img.putpixel(at, tone)


STRING = (206, 200, 186, 255)


def crossbow(prod: dict, stock: dict, nock: int, load: str = '', cams: bool = False) -> Image.Image:
    """Seen from above, muzzle top left as the game holds it. nock: how far down the stock the string is drawn."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for t in range(4, 15):  # the stock, broader at the butt
        for dx, dy, key in ((0, 0, 'L'), (1, 0, 'H'), (0, 1, 'M')) + (((-1, 1, 'D'), (1, -1, 'M')) if t > 11 else ()):
            if t + dx < 15 and t + dy < 15:
                img.putpixel((t + dx, t + dy), stock[key])
    tip = 11 if nock > 7 else 12  # the limbs come in as they bend
    curve = []
    for i in range(41):
        s = i / 40
        ctrl = 1.4 if nock <= 7 else 0.4
        x, y = [(1 - s) ** 2 * p0 + 2 * s * (1 - s) * ctrl + s * s * p1 for p0, p1 in ((tip + 1, 1), (1, tip + 1))]
        curve.append((x, y))
    for (ox, oy), key in (((1, 1), 'm'), ((0, 0), 'l')):
        for x, y in curve:
            img.putpixel((min(15, round(x) + ox), min(15, round(y) + oy)), prod[key])
    for x, y in curve[14:27:3]:
        img.putpixel((round(x), round(y)), prod['h'])
    img = outline(img)
    ends = ((tip + 2, 2), (2, tip + 2))
    for x, y in ends:
        if cams:
            for dx, dy, key in ((-1, 0, 'h'), (0, -1, 'h'), (0, 0, 'd'), (1, 0, 'm'), (0, 1, 'm')):
                if x + dx < 16 and y + dy < 16:
                    img.putpixel((x + dx, y + dy), prod[key])
        line(img, (x, y), (nock, nock), STRING)
        if cams:
            line(img, (x, y), (5, 5), (96, 100, 110, 255))
    if load == 'arrow':
        for t in range(3, nock):
            img.putpixel((t, t), WOOD['H'])
        for at in ((2, 2), (3, 2), (2, 3)):
            img.putpixel(at, IRON['w'])
    if load == 'firework':
        for t in range(3, nock):
            for at in ((t, t), (t + 1, t)):
                img.putpixel(at, (216, 60, 48, 255) if t % 3 else (244, 238, 226, 255))
        img.putpixel((2, 2), (244, 238, 226, 255))
    return img


BLACK_STOCK = {'H': (104, 108, 112, 255), 'L': (72, 75, 80, 255), 'M': (50, 52, 58, 255), 'D': (34, 35, 40, 255)}
SPRING_WARE = {**STEEL_WARE, **{key: value for key, value in ramp((206, 214, 224), (112, 122, 140), (70, 78, 96), (40, 46, 60)).items() if key == 'k'},
               'h': (190, 204, 224, 255), 'l': (92, 108, 138, 255), 'm': (58, 70, 98, 255), 'd': (34, 40, 58, 255)}


def crossbows() -> Look:
    made = {}
    for name, prod, stock, cams in (('iron_crossbow', STEEL_WARE, WOOD, False), ('compound_crossbow', SPRING_WARE, BLACK_STOCK, True)):
        made[name] = crossbow(prod, stock, 7, cams=cams)
        for step, nock in enumerate((9, 11, 12)):
            made[f'{name}_pulling_{step}'] = crossbow(prod, stock, nock, cams=cams)
        made[f'{name}_arrow'] = crossbow(prod, stock, 12, 'arrow', cams)
        made[f'{name}_firework'] = crossbow(prod, stock, 12, 'firework', cams)
    return made


def weapons() -> Look:
    made = {}
    for metal in ('copper', 'arsenical', 'bronze', 'white_bronze', 'iron', 'steel'):
        made[f'{metal}_sword'] = draw(tool(metal), *SWORD)
        made[f'{metal}_sword_head'] = draw(tool(metal), *SWORD_HEAD)
    for metal in ('iron', 'steel'):
        made[f'{metal}_spear'] = draw(tool(metal), *SPEAR)
        made[f'{metal}_spear_head'] = draw(tool(metal), *SPEAR_HEAD)
        made[f'{metal}_crossbow_head'] = draw(tool(metal), *PROD_HEAD)
    made['carbide_sword'] = carbide_edged(made['steel_sword'], tuple((13 - i, 1 + i) for i in range(8)) + tuple((12 - i, 1 + i) for i in range(7)))
    return {**made, **crossbows()}


# ---------------------------------------------------------------------------------------------------- moulds and plates

SWORD_CAVITY = ('........##', '.......###', '......###.', '.....###..', '....###...', '.#.###....', '.####.....', '..##......', '.####.....', '##..#.....')
PLATE_CAVITY = ('..........', '..######..', '.########.', '.########.', '.########.', '.########.', '.########.', '..######..', '...####...', '..........')
CAST_PLATE = ('', '', '....hhhhhh', '...hllllllm', '..hllllllllm', '..hlhllllllm', '..hllllllllm', '..hllllllllm', '..hllllllmmd', '..hlllllllmd', '...hlllllmd', '....hllmmd',
              '.....mmmd')
BOWL = ('', '', '......hhhh', '....hhllllm', '...hhlllllmm', '..hhllllllmmd', '..hlllllllmmd', '..hlllllllmmd', '..hlllllllmmd', '..hllllllmmdd', '..hlld..dmmd', '..mld....dmd',
        '...md....dd')
BREASTPLATE = ('', '..hh......hh', '..hlm....hlm', '..hllhhhhllm', '..hllllllllm', '..hlllhlllmm', '..hlllhlllmm', '..hlllhlllmd', '...hllhllmd', '...hllhllmd', '...hllhllmd',
               '..hllllllllmd', '..mmmmmmmmmd')
CUISSES = ('', '..hhhh..hhhh', '..hllm..hllm', '..hllm..hllm', '..hllm..hllm', '..hllm..hllm', '..mmmd..mmmd', '..hhlm..hhlm', '..hlmd..hlmd', '..mmmd..mmmd', '..hllm..hllm', '..hllm..hllm',
           '..hllm..hllm', '..mmmd..mmmd')
SABATONS = ('', '', '', '..hhh....hhh', '..hlm....hlm', '..hlm....hlm', '..hlm....hlm', '..hllh...hllh', '..hmlmh..hmlmh', '.hlmlmd.hlmlmd', '.mmmmdd.mmmmdd')
WIRE = ('', '', '.....hhhhh', '...hhlllllmm', '..hlmmmmmmlmd', '..lmhhhhhhmlm', '..lmmmmmmmmld', '..mlhhhhhhlmm', '..dmmmmmmmmdd', '..hlhhhhhhlmd', '..mlmmmmmmmmd', '...mmhhhhmmd', '.....mmmmd..h',
        '............m')


def parts() -> Look:
    made = {'raw_sword_mold': paint_mold(RAW_CLAY, SWORD_CAVITY), 'sword_mold': paint_mold(FIRED_CLAY, SWORD_CAVITY),
            'raw_plate_mold': paint_mold(RAW_CLAY, PLATE_CAVITY), 'plate_mold': paint_mold(FIRED_CLAY, PLATE_CAVITY)}
    for metal in ('copper', 'arsenical', 'bronze', 'white_bronze'):
        made[f'{metal}_plate_head'] = draw(tool(metal), *CAST_PLATE)
    for metal in ('iron', 'steel'):
        for name, lines in (('helmet_bowl', BOWL), ('breastplate', BREASTPLATE), ('cuisses', CUISSES), ('sabatons', SABATONS), ('wire', WIRE)):
            made[f'{metal}_{name}'] = draw(tool(metal), *lines)
    return made


# ---------------------------------------------------------------------------------------------------- carbide, ceramic, saw

TIPS = ('', '', '', '.......11', '.....11223', '...1122233', '...2222334', '...3233345', '....34455', '........11', '......11223', '....1122233', '....2222334', '....3233345', '.....34455')
GREEN = ramp((150, 152, 150), (118, 120, 120), (92, 94, 96), (70, 72, 76), (50, 52, 56))
CERAMIC = ramp((112, 120, 128), (84, 92, 100), (62, 69, 77), (45, 51, 58), (32, 36, 42))
GREEN_CERAMIC = ramp((168, 160, 146), (142, 134, 122), (118, 110, 100), (92, 86, 78), (68, 62, 58))
TILE = ('', '..11111111', '..12222222233', '..12222222234', '..12122222234', '..12122222234', '..12222222234', '..12222222234', '..12222222234', '..12222222134', '..12222221234', '..12222222234', '...122222234',
        '....1222234', '.....33344')
BUSHING = ('', '', '.....111111', '...112222223', '..12233443223', '..12345554324', '..12355555324', '..12234443224', '..12222222234', '..11222222334', '..11222222344', '..12222222344', '...122222344',
           '....2333445')
PICK = ('', '....hhhhhh', '..hhlllllllhh', '.hllmmmmmmlllh', '.hmd......HLmmh', '.hd......HLM.dh', '.h......HLM...h', '.......HLM', '......HLM', '.....HLM', '....HLM', '...HLM', '..HLM', '.HLM', '.LM')
SAW = {**ramp((232, 238, 244), (178, 186, 196), (122, 130, 142), (82, 88, 100), (52, 56, 66)), 'r': (222, 72, 44, 255), 'R': (176, 46, 32, 255), 'q': (122, 30, 26, 255), 'o': (250, 150, 96, 255),
       'x': (44, 46, 52, 255), 'X': (74, 78, 86, 255), 't': (236, 200, 96, 255)}
CHAINSAW = ('', '............4141', '..........412234', '.........4122231', '........4122234', '.......4122231', '..XXx.4122234', '.X..xo1122231', '.X.orrR2234', '.xorrrRR31', '.orrtrRRq', '.rrrrRRqx', '.xrRRRqx',
            '..xqqqxX', '...xx.xX', '.....XX')


def works() -> Look:
    pick = draw(tool('steel'), *PICK)
    ends = ((1, 3), (1, 4), (1, 5), (1, 6), (2, 3), (14, 4), (14, 5), (14, 6), (13, 3))
    return {'carbide_blank': draw(GREEN, *TIPS), 'carbide_tip': draw(CARBIDE, *TIPS), 'carbide_pickaxe': carbide_edged(pick, tuple(at for at in ends if pick.getpixel(at) != (0, 0, 0, 255) and pick.getpixel(at)[3])),
            'green_ceramic_plate': draw(GREEN_CERAMIC, *TILE), 'ceramic_plate': draw(CERAMIC, *TILE),
            'raw_ceramic_bushing': draw(GREEN_CERAMIC, *BUSHING), 'ceramic_bushing': draw(CERAMIC, *BUSHING), 'chainsaw': draw(SAW, *CHAINSAW)}


# ---------------------------------------------------------------------------------------------------- armour as items

LINEN = ramp((236, 226, 200), (214, 200, 168), (184, 168, 134), (146, 130, 100), (108, 94, 72), s=(132, 116, 88), r=(150, 72, 52), R=(110, 48, 38))
BRONZE_RAMP = ramp((255, 232, 160), (226, 178, 94), (190, 138, 62), (146, 98, 42), (100, 64, 30), r=(196, 52, 44), R=(138, 30, 34), b=(116, 78, 46), B=(80, 52, 32))
COPPER_RAMP = ramp((250, 186, 140), (214, 140, 92), (172, 100, 62), (128, 70, 42), (86, 46, 30), r=(196, 52, 44), R=(138, 30, 34), b=(116, 78, 46), B=(80, 52, 32))
MAIL_RAMP = ramp((222, 226, 232), (168, 174, 184), (120, 126, 138), (82, 88, 100), (52, 56, 66), v=(98, 104, 116), b=(116, 78, 46), B=(80, 52, 32))
PLATE_RAMP = ramp((240, 246, 252), (190, 202, 218), (142, 156, 178), (98, 110, 134), (62, 70, 92), x=(28, 30, 38), b=(116, 78, 46), B=(80, 52, 32), g=(226, 186, 96))
OLIVE = ramp((150, 152, 104), (122, 126, 82), (98, 102, 66), (74, 78, 52), (52, 55, 40), s=(176, 168, 122), x=(36, 37, 32), X=(62, 64, 56), c=(84, 92, 100), y=(214, 184, 92), Y=(178, 146, 66))
NAVY = ramp((132, 144, 154), (100, 112, 124), (78, 88, 100), (58, 66, 78), (40, 46, 56), s=(160, 168, 172), x=(30, 33, 40))

HELMETS = {
    'quilted_cap': (LINEN, '', '', '......1111', '....11s22s2', '...12s22s223', '...1s22s22s3', '..12s22s22s33', '..1s22s22s234', '..12s22s2s334', '..1s2s33s2s34', '..2s3....s34', '..233.....34', '..r........R'),
    'bronze_helmet': (BRONZE_RAMP, '', '...rrrrrrrrr', '..rRrRrRrRrR', '..RR.1112.RRR', '....122222.R', '...12222233', '..1222222334', '..1222222334', '..12333333334', '..12.b.2.b334', '..12...3...34', '..12...3..34', '...23.....34', '....3.....4'),
    'mail_coif': (MAIL_RAMP, '', '......2222', '....22131313', '...2131313133', '...131313131334', '..2131....31314', '..131......1314', '..231......3134', '..131......1314', '..2131....31314', '..13131313131314', '..31313131313134', '...1313131313134', '....313131313'),
    'plate_helmet': (PLATE_RAMP, '', '.......12', '.....1112233', '....112122233', '...1122122334', '...1222122334', '..11111111133334', '..1xxxxxxxxxx34', '...22222223334', '...12323232334', '...122222223345', '....1223223345', '....123333445', '.....33g3445'),
    'combat_helmet': (OLIVE, '', '', '.....111112', '....1112222233', '...111222222334', '...112222222334', '..1112222222334', '..1122222222334', '.11122222223334', '1122222233333444', '.33444444444445', '...x........x', '...x........x', '....x......x', '.....xxXXxx'),
}
CHESTS = {
    'quilted_jacket': (LINEN, '', '..11.....11', '.12s2...12s3', '.1s2212122s3', '.12s2s22s2234', '.1s22s22s2s34', '.r.12s22s23.R', '...1s22s22s3', '...12s22s234', '...1s22s2234', '...12s22s2s4', '...1s22s2234', '...rRrRrRrRR'),
    'bronze_cuirass': (BRONZE_RAMP, '', '..bb.....bb', '..12b...b23', '..122111233', '..1222122334', '..1222122334', '..1233133344', '...122122334', '...1223223344', '...122122334', '...122122334', '..12b3b3b344', '..b.B.B.B.B'),
    'mail_hauberk': (MAIL_RAMP, '', '..212....213', '.13131..13134', '.31313131313134', '.13131313131314', '.3131313131313', '.13.31313131.14', '....1313131313', '....3131313134', '...bbbbbbbbbB', '....1313131313', '....3131313134', '....131..1314', '....31....34'),
    'plate_cuirass': (PLATE_RAMP, '', '.111......122', '.1223.gg.12334', '.12331111223344', '.2331222122334', '..3.122212234', '....122212234', '....123313344', '....122212234', '.....2221223', '....bbbgbbBB', '...12211122334', '...1233.123344', '...233...3344'),
    'plate_vest': (OLIVE, '', '...11.....12', '..122x...x233', '..123xx.xx334', '..1xxxxxxxx34', '..1x22222xc34', '..1x22222xc34', '..1x22222xc34', '..1xxxxxxxx34', '..11111111134', '..12x22x22x34', '..13x33x33x44', '..1444444444', '...5555555'),
    'nylon_vest': (NAVY, '', '...11.....12', '..12xx...x23', '..122xx.xx234', '..1222xxx2334', '..122222x2334', '..1s2222x2s34', '..122222x2334', '..122222x2334', '..14444x44434', '..12223x22234', '..12223x22234', '...4444x4444'),
}
LEGS = {
    'quilted_leggings': (LINEN, '', '..rRrRrRrRR', '..1s22s22s34', '..12s22s2234', '..1s22s22s34', '..12s22s2234', '..1s23.12s34', '..12s3.1s234', '..1s23.12s34', '..12s3.1s234', '..1s23.12s34', '..12s3.1s234', '..3444.34445'),
    'bronze_greaves': (BRONZE_RAMP, '', '..bbbbbbbbbB', '..b.B.bB.b.B', '..B.b.Bb.B.b', '..b.B.bB.b.B', '', '..1122..1223', '..1223..1234', '..1233..1334', '..1123..1234', '..1223..1234', '..1223..1234', '..1233..1334', '..b..B..b..B'),
    'mail_leggings': (MAIL_RAMP, '', '..bbbbbbbbbB', '..1313131314', '..3131313134', '..1313131314', '..3131313134', '..1313.13134', '..3131.31314', '..1313.13134', '..3131.31314', '..1313.13134', '..3131.31314', '..2222.22234'),
    'plate_leggings': (PLATE_RAMP, '', '..bbbbgbbbbB', '..1222212234', '..1233313344', '..1222.12234', '..1223.12334', '..1223.12334', '..3334.33344', '..1112.11123', '..1244.12444', '..1223.12334', '..1223.12334', '..1223.12334', '..3344.33444'),
    'aramid_leggings': (OLIVE, '', '..xxxxxxxxxx', '..1222222334', '..12222x2334', '..1sss.2ssss', '..12s3.12s34', '..1223.12334', '..1xx3.1xx34', '..1xX3.1xX34', '..1xx3.1xx34', '..1223.12334', '..1223.12334', '..1223.12334', '..3444.34445'),
}
BOOTS = {
    'quilted_boots': (LINEN, '', '', '', '..rRr...rRR', '..1s3...1s4', '..123...124', '..1s3...1s4', '..1223..1234', '..12s23.12s34', '..33344.33445'),
    'bronze_boots': (BRONZE_RAMP, '', '', '', '..112...123', '..123...134', '..b.B...b.B', '..123...134', '..1223..1234', '..12233.12334', '..bBbBB.bBbBB'),
    'mail_boots': (MAIL_RAMP, '', '', '', '..222...223', '..131...134', '..313...314', '..131...134', '..3131..3134', '..13131.13134', '..bBbBB.bBbBB'),
    'plate_boots': (PLATE_RAMP, '', '', '..112...123', '..123...134', '..123...134', '..123...134', '..334...344', '..1112..1123', '..12323.12334', '..123233.123334', '..344444.344445'),
    'aramid_boots': (OLIVE, '', '', '..sYs...sYs', '..x1x...x2x', '..xXx...xXx', '..xsx...xsx', '..xXx...xXx', '..xXXx..xXXx', '..xXXXx.xXXXx', '..xxxxx.xxxxx', '..x.x.x.x.x.x'),
}


def armour() -> Look:
    made = {name: draw(value[0], *value[1:]) for group in (HELMETS, CHESTS, LEGS, BOOTS) for name, value in group.items()}
    swap = {BRONZE_RAMP[key]: COPPER_RAMP[key] for key in '12345'}
    for name in ('bronze_helmet', 'bronze_cuirass', 'bronze_greaves', 'bronze_boots'):
        made[name.replace('bronze', 'copper')] = tinted(made[name], swap)
    return made


# ---------------------------------------------------------------------------------------------------- armour as worn
# The vanilla layout: head 0,0; body 16,16; arm 40,16; leg 0,16, each box unwrapped as top, bottom, then right, front, left, back.

class Sheet:
    def __init__(self, height: int, seed: str):
        self.img, self.random = Image.new('RGBA', (64, height), CLEAR), Random(seed)

    def face(self, x: int, y: int, w: int, h: int, paint) -> None:
        for dy in range(h):
            for dx in range(w):
                tone = paint(dx, dy, w, h)
                if tone:
                    self.img.putpixel((x + dx, y + dy), tone)

    def box(self, u: int, v: int, w: int, h: int, d: int, paint, rows: range | None = None, top=True, bottom=False, faces='rflb') -> None:
        """One unwrapped box; paint(face, x, y, w, h) gives the tone or None. rows: which rows of the sides are covered."""
        rows = rows or range(h)
        for name, x, y, fw, fh in (('t', u + d, v, w, d), ('u', u + d + w, v, w, d), ('r', u, v + d, d, h), ('f', u + d, v + d, w, h), ('l', u + d + w, v + d, d, h), ('b', u + 2 * d + w, v + d, w, h)):
            if name == 't' and not top or name == 'u' and not bottom or name in 'rflb' and name not in faces:
                continue
            self.face(x, y, fw, fh, lambda dx, dy, fw, fh, name=name: paint(name, dx, dy, fw, fh) if name in 'tu' or dy in rows else None)


def shaded(tones: str, p: dict, rng: Random):
    """Plain sheet: light above and left, dark below and right, a little grain."""
    def paint(face, x, y, w, h):
        level = (y / max(1, h - 1)) * 0.6 + (x / max(1, w - 1)) * 0.4 + (0.18 if face in 'lb' else 0) + rng.uniform(-0.09, 0.09)
        return p[tones[max(0, min(len(tones) - 1, int(level * len(tones))))]]
    return paint


def edged(inner, p: dict, light='1', dark='5', bottom=True):
    def paint(face, x, y, w, h):
        if face in 'rflb' and y == 0:
            return p[light]
        if face in 'rflb' and bottom and y == h - 1:
            return p[dark]
        return inner(face, x, y, w, h)
    return paint


def quilt(p: dict):
    """Stuffed channels running down, a stitched seam between them and a cross seam now and then."""
    def paint(face, x, y, w, h):
        if face in 'tu':
            return p['2' if x % 3 else '3']
        if y in (0, h - 1):
            return p['3']
        return p['s'] if x % 3 == 2 else p['3' if y % 5 == 4 else '1' if x % 3 == 0 else '2']
    return paint


def rings(p: dict):
    """Rows of rings leaning left and right in turn; quiet, or it reads as a chessboard."""
    def paint(face, x, y, w, h):
        dark = '5' if y == h - 1 and face in 'rflb' else '4'
        return p[('2' if (x + 2 * y) % 8 == 1 else '3') if (x + y) % 2 else dark if y % 2 else 'v']
    return paint


HEAD, BODY, ARM, LEG = (0, 0, 8, 8, 8), (16, 16, 8, 12, 4), (40, 16, 4, 12, 4), (0, 16, 4, 12, 4)


def put(sheet: Sheet, x: int, y: int, tone, w: int = 1, h: int = 1) -> None:
    for dy in range(h):
        for dx in range(w):
            sheet.img.putpixel((x + dx, y + dy), tone)


def front(part: tuple, x: int, y: int) -> tuple[int, int]:
    u, v, w, h, d = part
    return u + d + x, v + d + y


def open_face(sheet: Sheet, x0: int, x1: int, y0: int, y1: int) -> None:
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            sheet.img.putpixel(front(HEAD, x, y), CLEAR)


def quilted() -> tuple[Image.Image, Image.Image]:
    outer, inner = Sheet(32, 'quilted'), Sheet(32, 'quilted in')
    q = quilt(LINEN)
    outer.box(*HEAD, q, rows=range(0, 7))
    open_face(outer, 1, 6, 3, 7)
    outer.box(*BODY, q)
    outer.box(*ARM, q, rows=range(0, 9))
    outer.box(*LEG, q, rows=range(8, 12), top=False, bottom=True)
    for x in range(8):
        put(outer, *front(BODY, x, 9), LINEN['r' if x % 2 else 'R'])
    for y in range(9):
        put(outer, *front(BODY, 4, y), LINEN['5'])
    inner.box(*BODY, q, rows=range(7, 12))
    inner.box(*LEG, q, rows=range(0, 9))
    return outer.img, inner.img


def bronze() -> tuple[Image.Image, Image.Image]:
    p = BRONZE_RAMP
    outer, inner = Sheet(64, 'bronze'), Sheet(32, 'bronze in')
    metal = edged(shaded('12334', p, outer.random), p)
    outer.box(*HEAD, metal)
    open_face(outer, 1, 2, 3, 4), open_face(outer, 5, 6, 3, 4), open_face(outer, 2, 5, 5, 7)  # two eyes, a long nose guard, the mouth
    for y in range(3, 7):
        put(outer, *front(HEAD, 3, y), p['2']), put(outer, *front(HEAD, 4, y), p['4'])
    outer.box(*BODY, metal, rows=range(0, 10))
    for x, y, key in ((3, 1, '1'), (3, 2, '1'), (4, 2, '4'), (1, 4, '4'), (2, 4, '5'), (3, 4, '4'), (4, 4, '4'), (5, 4, '5'), (6, 4, '4'), (3, 5, '1'), (4, 5, '4'), (3, 6, '1'), (4, 6, '4'), (3, 7, '1'), (4, 7, '4')):
        put(outer, *front(BODY, x, y), p[key])
    for x in range(24):  # the leather skirt
        for y in (10, 11):
            put(outer, 16 + x, 20 + y, p['b' if x % 2 else 'B'])
    outer.box(*ARM, metal, rows=range(0, 4))
    outer.box(*LEG, metal, rows=range(7, 12), top=False, bottom=True)
    inner.box(*BODY, lambda face, x, y, w, h: p['b' if x % 2 else 'B'], rows=range(8, 12))
    inner.box(*LEG, lambda face, x, y, w, h: p['b' if x % 2 else 'B'], rows=range(0, 4))
    inner.box(*LEG, metal, rows=range(6, 12), top=False)
    # the crest of horsehair: SuitModels puts a 2x3x10 box at 0,32 over the bowl
    outer.box(0, 32, 2, 3, 10, lambda face, x, y, w, h: p['R' if (x + y) % 3 == 0 else 'r'], bottom=True)
    return outer.img, inner.img


def mail() -> tuple[Image.Image, Image.Image]:
    p = MAIL_RAMP
    outer, inner = Sheet(32, 'mail'), Sheet(32, 'mail in')
    r = rings(p)
    outer.box(*HEAD, r)
    open_face(outer, 1, 6, 2, 6)
    outer.box(*BODY, r)
    for x in range(24):
        put(outer, 16 + x, 28, p['b' if x % 4 else 'B'])
    outer.box(*ARM, r, rows=range(0, 10))
    outer.box(*LEG, r, rows=range(6, 12), top=False, bottom=True)
    inner.box(*BODY, r, rows=range(6, 12))
    inner.box(*LEG, r)
    return outer.img, inner.img


def plate() -> tuple[Image.Image, Image.Image]:
    p = PLATE_RAMP
    outer, inner = Sheet(64, 'plate'), Sheet(32, 'plate in')
    metal = edged(shaded('12334', p, outer.random), p)
    outer.box(*HEAD, metal)
    for x in range(8):  # the sight, and breaths below it
        put(outer, *front(HEAD, x, 3), p['x'])
        put(outer, *front(HEAD, x, 4), p['1'])
        if x % 2:
            put(outer, *front(HEAD, x, 6), p['x'])
    for x in (0, 7, 8, 15):
        put(outer, x, 11, p['x'])
    outer.box(*BODY, metal)
    for y in range(1, 9):
        put(outer, *front(BODY, 3, y), p['1']), put(outer, *front(BODY, 4, y), p['4'])
    for x in range(24):
        put(outer, 16 + x, 29, p['b']), put(outer, 16 + x, 30, p['2' if x % 4 else '4']), put(outer, 16 + x, 31, p['4'])
    put(outer, *front(BODY, 3, 9), p['g'], 2)
    outer.box(*ARM, metal)
    for x in range(16):
        for y, key in ((4, '5'), (5, '2'), (9, '5'), (10, '2')):
            put(outer, 40 + x, 20 + y, p[key])
    outer.box(*LEG, metal, rows=range(7, 12), top=False, bottom=True)
    for x in range(16):
        put(outer, x, 20 + 9, p['5'])
    inner.box(*BODY, metal, rows=range(7, 12))
    inner.box(*LEG, metal)
    for x in range(16):
        for y, key in ((4, '5'), (5, '2'), (7, '5')):
            put(inner, x, 20 + y, p[key])
    # SuitModels: comb 1x2x8 at 0,32; shoulder plates 6x4x6 at 18,32; tassets 9x4x6 at 0,44
    steel = edged(shaded('1234', p, outer.random), p)
    outer.box(0, 32, 1, 2, 8, steel)
    outer.box(18, 32, 6, 4, 6, steel, bottom=True)
    outer.box(0, 44, 10, 4, 6, lambda face, x, y, w, h: p['5'] if y == h - 1 or face in 'fb' and x in (4, 5) and y > 1 else steel(face, x, y, w, h))
    return outer.img, inner.img


def webbing(p: dict, rng: Random):
    """Woven cloth: a pepper of the two middle tones."""
    def paint(face, x, y, w, h):
        return p['4' if y == h - 1 and face in 'rflb' else '2' if (x + y) % 2 and rng.random() < 0.6 else '3']
    return paint


def composite() -> tuple[Image.Image, Image.Image]:
    p = OLIVE
    outer, inner = Sheet(64, 'composite'), Sheet(32, 'composite in')
    cloth, shell = webbing(p, outer.random), shaded('12233', p, outer.random)
    outer.box(*HEAD, edged(shell, p, '1', '4'), rows=range(0, 4))
    for y in range(4, 8):  # the chin strap
        for x in (0, 8 + 7, 7):
            put(outer, x if x != 7 else 23, 8 + y, p['x'])
    put(outer, *front(HEAD, 0, 6), p['x'], 8), put(outer, *front(HEAD, 0, 4), p['x']), put(outer, *front(HEAD, 0, 5), p['x']), put(outer, *front(HEAD, 7, 4), p['x']), put(outer, *front(HEAD, 7, 5), p['x'])
    outer.box(*BODY, cloth, rows=range(0, 11))
    outer.box(*LEG, lambda face, x, y, w, h: p['5' if y == 11 or face == 'u' else 'x' if y % 2 else 'X'], rows=range(6, 12), top=False, bottom=True)
    for x in range(16):
        put(outer, x, 26, p['Y' if x % 2 else 'y'])  # the aramid lining turned over the edge
    inner.box(*BODY, cloth, rows=range(8, 12))
    inner.box(*LEG, cloth, rows=range(0, 11))
    for x in range(16):
        put(inner, x, 20 + 1, p['x'])
    for y in range(5, 8):
        for x in range(4):
            put(inner, 4 + x, 20 + y, p['X' if (x, y) in ((1, 6), (2, 6)) else 'x'])
    # SuitModels: brim 11x1x11 at 0,32; plate pockets 7x8x1 at 0,45; collar 9x2x5 at 18,45; ammunition pouches 9x3x2 at 18,54
    outer.box(0, 32, 11, 1, 11, lambda face, x, y, w, h: p['2' if face == 't' and x + y < w else '4' if face != 't' else '3'], bottom=True)

    def pocket(face, x, y, w, h):
        if x in (0, w - 1) or y in (0, h - 1):
            return p['x']
        return p['s'] if y == 3 and face in 'fb' else p['1' if y < 3 else '2']
    outer.box(0, 45, 7, 8, 1, pocket, bottom=True)
    outer.box(18, 45, 9, 2, 5, lambda face, x, y, w, h: p['2' if y == 0 else '4'])
    outer.box(18, 54, 9, 3, 2, lambda face, x, y, w, h: p['x' if x % 3 == 2 and face == 'f' else '1' if y == 0 else '3'], bottom=True)
    return outer.img, inner.img


def nylon() -> tuple[Image.Image, Image.Image]:
    p = NAVY
    outer = Sheet(64, 'nylon')
    cloth = webbing(p, outer.random)
    outer.box(*BODY, cloth, rows=range(0, 11))
    for y in range(11):
        put(outer, *front(BODY, 4, y), p['x'])
    for x in (0, 1, 2, 5, 6, 7):
        put(outer, *front(BODY, x, 6), p['5']), put(outer, *front(BODY, x, 9), p['5'])
    put(outer, *front(BODY, 1, 2), p['s'], 2)
    outer.box(18, 45, 9, 2, 5, lambda face, x, y, w, h: p['2' if y == 0 else '4'])
    outer.box(18, 32, 4, 2, 5, lambda face, x, y, w, h: p['2' if face == 't' else '4' if y else '3'], bottom=True)
    return outer.img, Image.new('RGBA', (64, 32), CLEAR)


WORN = {'quilted': quilted, 'bronze': bronze, 'mail': mail, 'plate': plate, 'composite': composite, 'nylon': nylon}


# ---------------------------------------------------------------------------------------------------- the shield

def shield_boards() -> Image.Image:
    """Limewood boards painted in quarters, worn along the joints."""
    rng, img = Random('shield'), Image.new('RGBA', (16, 16), CLEAR)
    red, pale = ramp((188, 66, 50), (160, 50, 42), (126, 36, 34), (92, 26, 28)), ramp((236, 224, 196), (214, 200, 168), (184, 168, 136), (142, 126, 98))
    for y in range(16):
        for x in range(16):
            p = red if (x < 8) == (y < 8) else pale
            key = '4' if x % 4 == 3 else '1' if x % 4 == 0 else '2'
            img.putpixel((x, y), p['3'] if key != '4' and rng.random() < 0.16 else p[key])
    return img


def shield_back() -> Image.Image:
    rng, img = Random('shield back'), Image.new('RGBA', (16, 16), CLEAR)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), WOOD['D'] if x % 4 == 3 else WOOD['M'] if rng.random() < 0.35 else WOOD['L'])
    return img


def main() -> None:
    sprites = {**weapons(), **parts(), **works(), **armour()}
    for name, img in sprites.items():
        if img.size != (16, 16) or img.mode != 'RGBA':
            raise ValueError(f'{name}: not a 16x16 RGBA texture')
        save(img, ITEM / f'{name}.png')
    blocks = {'boarded_shield': shield_boards(), 'boarded_shield_back': shield_back()}
    for name, img in blocks.items():
        save(img, BLOCK / 'arms' / f'{name}.png')
    worn = BLOCK.parent / 'models/armor'
    sheets = []
    for name, paint in WORN.items():
        for layer, img in enumerate(paint(), 1):
            save(img, worn / f'{name}_layer_{layer}.png')
            sheets.append(img)
    save(atlas([*sprites.items(), *blocks.items()], scale=6), PREVIEW / 'atlas_arms.png')
    preview = Image.new('RGBA', (2 * 64 * 6, len(WORN) * 64 * 6), (120, 124, 130, 255))
    for i, img in enumerate(sheets):
        big = img.resize((img.width * 6, img.height * 6), Image.NEAREST)
        preview.paste(big, (i % 2 * 384, i // 2 * 384), big)
    save(preview, PREVIEW / 'atlas_arms_worn.png')
    print(f'{len(sprites)} arms sprites, {len(sheets)} worn layers')


if __name__ == '__main__':
    main()

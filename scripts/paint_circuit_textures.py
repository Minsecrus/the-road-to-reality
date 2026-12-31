#!/usr/bin/env python3
"""Paint the textures of the circuit module (com.trtr.circuit): parts, boards, the bench and the sets.

Run:  python scripts/paint_circuit_textures.py
Writes 16x16 RGBA PNGs under src/main/resources/assets/trtr/textures/ and the preview scripts/_texture_inspect/atlas_circuit.png.
Same input, same output.
"""
from __future__ import annotations

from random import Random

from PIL import Image

from paint_electric_group_textures import GREEN_IRON, plate, rivets
from paint_forge_group_textures import outline
from paint_lime_group_textures import dots, rect
from paint_m2_textures import art, atlas, pal
from paint_textures import BLOCK, ITEM, K, PREVIEW, paint, save

# One palette for all the small parts: a letter means the same thing everywhere.
P = {
    'k': K,
    **pal(h=(255, 214, 150), l=(226, 150, 86), m=(176, 100, 54), d=(118, 62, 34),               # copper wire
          H=(250, 226, 146), L=(214, 176, 88), M=(166, 126, 56), D=(108, 78, 36),               # brass
          a=(236, 240, 246), b=(190, 197, 208), c=(140, 148, 162), e=(92, 98, 112), f=(56, 60, 72),  # tin, steel
          p=(250, 243, 220), q=(228, 212, 170), r=(192, 168, 120), s=(142, 116, 78),            # waxed paper, card
          t=(92, 86, 88), u=(62, 57, 60), v=(42, 38, 42), w=(26, 23, 27),                       # ebonite, carbon
          W=(206, 154, 96), X=(172, 118, 66), Y=(132, 84, 44), Z=(90, 55, 28),                  # board wood
          g=(120, 178, 120), G=(70, 126, 82), n=(44, 84, 58), R=(206, 74, 56), S=(150, 42, 38), # green, red
          B=(92, 140, 196), C=(56, 92, 148), i=(255, 255, 255)),
}


def item(*lines: str, edged: bool = True) -> Image.Image:
    img = paint(P, art(*lines))
    return outline(img) if edged else img


def items() -> dict[str, Image.Image]:
    return {
        # A stick of baked carbon and clay with wire twisted round its ends, three bands of paint.
        'resistor': item(
            '................', '.............ll.', '............lm..', '..........ttl...', '.........tuuv...', '........RSuuv...', '.......tuuuv....', '......tuuuv.....',
            '.....HLuuv......', '....tuuuv.......', '...gGuuv........', '...tuuv.........', '...luv..........', '..lm............', '.ll.............', '................'),
        # A curved track of carbon on a round base, a brass arm, a black knob.
        'rheostat': item(
            '................', '.....tuuuuu.....', '...tuWWWWWXuv...', '..tWWXXXXXXYuv..', '..uWX.....XYYv..', '.tWX..ttt..XYuv.', '.uWX.tuuuv.XYuv.', '.uWX.uuivvHLLMv.',
            '.uWX.uuuvvLMMDv.', '.uXX.vuvvw.XYvv.', '.vXYY.vvw..YZvw.', '..vXY.....YYvw..', '..vuY.....YZvw..', '...vb.....bew...', '....b.....b.....', '....c.....c.....'),
        # Bare turns on a card tube, seen from the side; both ends led out.
        'coil': item(
            '................', '.l............l.', '.m............m.', '.mqqppppppppqqm.', '.qhlhlhlhlhlhlr.', '.qhlhlhlhlhlhlr.', '.qhmhmhmhmhmhmr.', '.qlmlmlmlmlmlmr.',
            '.rlmlmlmlmlmlms.', '.rldldldldldlds.', '.rmdmdmdmdmdmds.', '.rmdmdmdmdmdmds.', '..ssssssssssss..', '................', '................', '................'),
        # The same with a brass rod along it and a slider on the rod.
        'slider_coil': item(
            '................', '.......HL.......', '.......LMk......', '.HHHHHHLMDHHHHH.', '.D.....LMD....D.', '.qqpppp.L.ppqqr.', '.qhlhlhlHlhlhlr.', '.qhlhlhlhlhlhlr.',
            '.qhmhmhmhmhmhmr.', '.rlmlmlmlmlmlms.', '.rldldldldldlds.', '.rmdmdmdmdmdmds.', '..ssssssssssss..', '..YZ........YZ..', '................', '................'),
        # A roll of foil and waxed paper dipped in wax; the foil shows at the end.
        'paper_capacitor': item(
            '................', '................', '..........l.....', '.........lm.....', '...ppppppqqr....', '..pqqqqqqrabcs..', '..pqqqqqqaqcbs..', '..pqqSSqqbrarcs.',
            '..pqqqqqqacbqcs.', '..qqqqqqqcrarcs.', '..qrrrrrrscbcs..', '...sssssss.ss...', '....m...........', '....ml..........', '................', '................'),
        # Two sets of half-round plates on a spindle, a knob at the end.
        'variable_capacitor': item(
            '................', '......HHHHHH....', '....HHMMMMMMD...', '...HMMabababMD..', '..HMabababababD.', '..LababababababD', '..Lbcbcbcbcbcb..', '.tLccccccccccc..',
            'tuuvbHHbHHbHHb..', 'uuuwbLLbLLbLLb..', '.vw..MD.MD.MD...', '....eMDeMDeMDe..', '....fffffffffff.', '.....X.....X....', '................', '................'),
        # Coil on an iron core, the armature over it and the contacts on a spring.
        'relay': item(
            '................', '..bbbbbbbbbb....', '..ceeeeeeeec.H..', '..e........ebL..', '..cc.......c.L..', '..qhlhlhlr.c.M..', '..qhmhmhmr.e.H..', '..rlmlmlms.e.L..',
            '..rlmlmlms.e.M..', '..rmdmdmds.f.D..', '...cc..cc..f.D..', '.tuuuuuuuuuuuuv.', '.uvvvvvvvvvvvvw.', '..L...L...L.L...', '..D...D...D.D...', '................'),
        # Galena in a cup, a fine wire on a jointed arm feeling for it.
        'crystal_detector': item(
            '................', '................', '.......HLM..tt..', '......HL.LMtuuv.', '......L...MuuvW.', '......l....uvw..', '......m.....M...', '......l.....M...',
            '....abbc....M...', '...abeecf...L...', '...cefefef..L...', '...HLLLLMD.HLM..', '...LMMMMDD.LMD..', '.WWWWWWWWWWWWWX.', '.XYYYYYYYYYYYYZ.', '................'),
        'headphones': item(
            '................', '......bbbb......', '....bbcccebb....', '...bce....ecb...', '..bce......ecb..', '..bc........cb..', '..ce........ec..', '..ce........ec..',
            '.tuv........tuv.', 'tuuuv......tuuuv', 'uubuw......vubuv', 'uuuvw......vuuvw', 'vuvww......vvuww', '.vw.l......l.vw.', '.....lm..ml.....', '.......lm.......'),
        # The gooseneck horn of the 1920s.
        'loudspeaker': item(
            '................', '..tttttttt......', '.tuuuuuuuuv.....', '.uvwwwwwwvuv....', '.uwwwwwwwwvuv...', '.uvwwwwwwvuuv...', '.vuuvvvvuuuv....', '..vvuuuuuuv.....',
            '....vvuuuuv.....', '......vuuuv.....', '.......uuuv.....', '.......HLMD.....', '......tuuuvv....', '.....tuuuuuvv...', '.....vvvvvvvw...', '................'),
        # Glass tube with silver plugs and filings between, in a brass clip, a little hammer beside it.
        'coherer': item(
            '................', '............tt..', '...........bb...', '..........bc....', '................', '.HL..........HL.', '.LMiiiiiiiiiiLM.', 'lLMabbbeebbbaLMl',
            '.LMabbcfecbbaLM.', '.MDccccecccccMD.', '.MD..........MD.', '.LM..........LM.', '.WWWWWWWWWWWWWX.', '.XYYYYYYYYYYYYZ.', '................', '................'),
        'morse_key': item(
            '................', '................', '................', '.tuuv...........', 'tuuuuv..........', '.vuuv...........', '..bbHHHHL.......', '..HLLLLLLHHHH...',
            '..L.MMMMLLLLLH..', '..M.....HL.MMD..', '..bc....LM.bc...', '..ce....MD.ce...', '.WWWWWWWWWWWWWX.', '.XYYYYYYYYYYYYZ.', '..ZZZZZZZZZZZZ..', '................'),
        # A capsule of carbon grains behind a mouthpiece, on a stand.
        'carbon_microphone': item(
            '................', '....tttttt......', '...tuHHHHuv.....', '..tuHLMMLMuv....', '..uHLwtwtMDv....', '..uHMtwtwMDv....', '..uHMwtwtMDv....', '..uvLMMMMDvw....',
            '...vuDDDDvw.....', '....vvvvvw......', '......LM........', '......LM...l....', '......LMllm.....', '....tuuuvv......', '...tuuuuuvv.....', '...vvvvvvvw.....'),
        'magnet_wire': item(
            '................', '...WWWWWWWWWW...', '..WXXXXXXXXXXY..', '..XYYYYYYYYYYZ..', '...hlhlhlhlhl...', '...hlhlhlhlhl...', '...hmhmhmhmhm...', '...lmlmlmlmlm...',
            '...lmlmlmlmlm...', '...ldldldldldl..', '...mdmdmdmdmd.l.', '..WXXXXXXXXXXYm.', '..XYYYYYYYYYYZm.', '...ZZZZZZZZZZ.m.', '............mm..', '................'),
        'tin_foil': item(
            '................', '................', '......abbbbbbb..', '.....abcbbbbbc..', '....abibbbcbbc..', '....abbbbcbbce..', '...abbcbbbbbc...', '...abbbbbibbc...',
            '..abbbbcbbbce...', '..abcbbbbbbc....', '.abbbbbbcbbc....', '.abbibbbbbce....', '.bcccccccce.....', '..eeeeeeee......', '................', '................'),
        'copper_foil': item(
            '................', '................', '......hlllllll..', '.....hlmlllllm..', '....hlpllllmlm..', '....hlllmllmmd..', '...hllmlllllm...', '...hllllllpmm...',
            '..hllllmlllmd...', '..hlmlllllmm....', '.hlllllmlllm....', '.hllplllllmd....', '.lmmmmmmmmd.....', '..dddddddd......', '................', '................'),
        'wooden_circuit_board': item(
            '................', '.WWWWWWWWWWWWWW.', '.WLWWWLWWWLWWLX.', '.WWXXWWWWXXXWWX.', '.WWWWWWWWWWWWWX.', '.XLXXXLXXXLXXLY.', '.WWWWXXWWWWWWWX.', '.WWWWWWWWXXWWWX.',
            '.WLWWWLWWWLWWLX.', '.WWXXXWWWWWWWWX.', '.WWWWWWWWWWWXXX.', '.XLXXXLXXXLXXLY.', '.XXXXXXXXXXXXXY.', '.YYYYYYYYYYYYYZ.', '................', '................'),
        'chassis_circuit_board': item(
            '................', '................', '..abbbbbbbbbbb..', '..bcccccccccccc.', '.abcffcccffccce.', '.bcfwwfcfwwfcce.', '.bcfwwfcfwwfcce.', '.bccffcccffccce.',
            '.bcccccccccccee.', '.bcwcwcwcffccee.', '.bcccccccccccee.', '.ceeeeeeeeeeeef.', '.ceeewweeeewwef.', '.efffffffffffff.', '................', '................'),
        'copper_clad_board': item(
            '................', '................', '.hllllllllllll..', '.lllhlllllllllm.', '.llllllllhllllm.', '.lllllllllllllm.', '.llhllllllllllm.', '.lllllllllhlllm.',
            '.lllllhlllllllm.', '.lllllllllllllm.', '.llllllllllhllm.', '.lmmmmmmmmmmmmm.', '.YZZZZZZZZZZZZZ.', '..ZZZZZZZZZZZZZ.', '................', '................'),
        'printed_circuit_board': item(
            '................', '................', '.YYYYYYYYYYYYY..', '.YhlllllYYhlYYZ.', '.YlYYYYlYYlmYYZ.', '.YlYhlYllllmhlZ.', '.YlYlmYYYYYYlmZ.', '.YlYYYhllllYYYZ.',
            '.YlllYlYYYlYhlZ.', '.YYYlYlYhlllllZ.', '.YhlllYYlmYYYYZ.', '.YYYYYYYYYYYYYZ.', '.ZZZZZZZZZZZZZZ.', '..ZZZZZZZZZZZZZ.', '................', '................'),
        # White lines on blue paper, one corner curling.
        'circuit_blueprint': item(
            '................', '.BBBBBBBBBBBBB..', '.BCCCCCCCCCCCBB.', '.BCiiiiiiiiCCCB.', '.BCiCCCiCCiCCCB.', '.BCCiCCiCCiCCCB.', '.BCiCCiiiCiCCCB.', '.BCCiCCCCCCiCCB.',
            '.BCiCCiiiCiCCCB.', '.BCiCCCiCCiCCCB.', '.BCiiiiiiiiCCCB.', '.BCCCCCiCCCCBab.', '.BCCCCiiiCCBabc.', '.BBBBBBBBBBabc..', '...........bc...', '................'),
    }


# ---------------------------------------------------------------------------
# Block textures: cabinet work, panels and dials. Shapes come from the models; these are the surfaces.
# ---------------------------------------------------------------------------

def grain(palette, seed: str, lines: str) -> Image.Image:
    """Polished boards: long runs of near tones along the grain, a lit top edge and a dark foot."""
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        x = 0
        while x < 16:
            tone, run = rng.choice(lines), rng.randint(3, 8)
            for k in range(x, min(16, x + run)):
                img.putpixel((k, y), palette[tone])
            x += run
    rect(img, 0, 0, 15, 0, palette['a'])
    rect(img, 0, 15, 15, 15, palette['e'])
    return img


WALNUT = pal(a=(158, 104, 66), b=(124, 78, 48), c=(108, 66, 40), d=(90, 54, 33), e=(60, 35, 22))
GREY = pal(_0=(226, 230, 228), _1=(172, 180, 178), _2=(142, 151, 150), _3=(126, 135, 135), _4=(110, 118, 119), _5=(88, 95, 97), _6=(56, 61, 64), _7=(28, 31, 33))


def ebonite() -> Image.Image:
    img = Image.new('RGBA', (16, 16), P['v'])
    rng = Random('ebonite')
    for _ in range(26):
        dots(img, P['u'], (rng.randrange(16), rng.randrange(16)))
    rect(img, 0, 0, 15, 0, P['t'])
    rect(img, 0, 1, 0, 15, P['u'])
    rect(img, 0, 15, 15, 15, P['w'])
    rect(img, 15, 0, 15, 15, P['w'])
    return img


def dial(img: Image.Image, x: int, y: int, needle: int = 0) -> None:
    """A black knob 4 px wide with a white line, and the scale engraved round it."""
    for dx, dy in ((0, -1), (1, -1), (2, -1), (3, -1), (-1, 0), (-1, 1), (4, 0), (4, 1)):
        dots(img, P['q'] if (dx + dy) % 2 else P['s'], (x + dx, y + dy))
    rect(img, x, y, x + 3, y + 3, P['w'])
    rect(img, x, y, x + 2, y, P['t'])
    rect(img, x, y, x, y + 2, P['t'])
    dots(img, P['i'], [(x + 1, y + 1), (x + 2, y + 1), (x + 1, y + 2)][needle])


def meter(img: Image.Image, x: int, y: int, on: bool) -> None:
    rect(img, x, y, x + 4, y + 4, P['M'])
    rect(img, x, y, x + 3, y, P['H'])
    rect(img, x + 1, y + 1, x + 3, y + 3, P['p'])
    dots(img, P['w'], *([(x + 2, y + 3), (x + 3, y + 2)] if on else [(x + 2, y + 3), (x + 1, y + 2)]))


def receiver_front(on: bool) -> Image.Image:
    img = ebonite()
    meter(img, 2, 2, on)
    dial(img, 10, 3)
    dial(img, 3, 10, 1)
    dial(img, 10, 10, 2)
    dots(img, P['L'], (8, 13), (8, 8))
    dots(img, (255, 214, 120, 255) if on else P['s'], (8, 3))
    return img


def crystal_top() -> Image.Image:
    img = grain(WALNUT, 'crystal_top', 'bbccd')
    for x, y in ((1, 2), (1, 13), (14, 2), (14, 13)):
        dots(img, P['H'], (x, y))
        dots(img, P['D'], (x, y + 1))
    return img


def sender_front(on: bool) -> Image.Image:
    img = plate(GREEN_IRON, 'sender_front')
    rivets(img, GREEN_IRON, (1, 1), (13, 1), (1, 13), (13, 13))
    meter(img, 2, 3, on)
    meter(img, 9, 3, on)
    dial(img, 3, 10)
    rect(img, 9, 9, 13, 12, GREEN_IRON['6'])
    for x in (9, 11, 13):
        rect(img, x, 9, x, 12, GREEN_IRON['4'])
    if on:
        dots(img, (255, 190, 92, 255), (10, 10), (12, 10), (10, 11), (12, 11))
    return img


def sender_side() -> Image.Image:
    img = plate(GREEN_IRON, 'sender_side')
    for y in range(4, 13, 2):
        rect(img, 4, y, 11, y, GREEN_IRON['6'])
        rect(img, 4, y + 1, 11, y + 1, GREEN_IRON['1'])
    return img


def cabinet_front(on: bool) -> Image.Image:
    img = plate(GREY, 'cabinet_front')
    rect(img, 1, 1, 14, 14, GREY['5'])
    rect(img, 2, 2, 14, 14, GREY['2'])
    rect(img, 13, 6, 13, 9, P['M'])
    dots(img, P['H'], (13, 6))
    for x, colour in ((4, 'R'), (7, 'g')):
        lamp = {'R': P['S'], 'g': P['n']}[colour] if not on or colour == 'R' else (150, 240, 150, 255)
        rect(img, x, 4, x + 1, 5, lamp)
        dots(img, P['i'] if on and colour == 'g' else P['e'], (x, 4))
    rect(img, 4, 9, 9, 11, P['p'])
    rect(img, 4, 11, 9, 11, P['r'])
    dots(img, P['e'], (5, 9), (6, 10), (8, 9), (8, 10))
    return img


def cabinet_side() -> Image.Image:
    img = plate(GREY, 'cabinet_side')
    for x, tone in ((6, 'R'), (7, 'S'), (8, 'R'), (9, 'S')):  # the brass-ringed gland the signal wire goes in at
        rect(img, x, 7, x, 8, P[tone])
    for x in range(5, 11):
        dots(img, P['M'], (x, 5), (x, 10))
    for y in range(5, 11):
        dots(img, P['M'], (5, y), (10, y))
    rect(img, 6, 6, 9, 9, P['w'])
    rect(img, 7, 7, 8, 8, P['S'])
    return img


def cabinet_top() -> Image.Image:
    img = plate(GREY, 'cabinet_top')
    for y in (4, 7, 10):
        rect(img, 3, y, 12, y, GREY['6'])
        rect(img, 3, y + 1, 12, y + 1, GREY['1'])
    return img


def scope_front(on: bool) -> Image.Image:
    img = plate(GREY, 'scope_front')
    # the round tube face, then a row of knobs
    for y in range(1, 11):
        for x in range(3, 13):
            dx, dy = x - 7.5, y - 5.5
            square = dx * dx + dy * dy
            if square <= 26:
                img.putpixel((x, y), P['w'] if square > 18 else (10, 30, 18, 255) if on else (30, 40, 38, 255))
    if on:
        for x, y in ((4, 5), (5, 3), (6, 3), (7, 5), (8, 7), (9, 7), (10, 5), (11, 4)):
            dots(img, (150, 255, 176, 255), (x, y))
        for x, y in ((5, 4), (6, 4), (7, 6), (8, 6), (10, 6)):
            dots(img, (58, 142, 84, 255), (x, y))
    else:
        dots(img, (92, 112, 108, 255), (5, 3), (6, 3), (5, 4))
    for x in (2, 6, 10):
        rect(img, x, 12, x + 1, 13, P['w'])
        dots(img, P['i'], (x, 12))
    dots(img, P['R'] if on else P['S'], (13, 13))
    return img


def scope_side() -> Image.Image:
    img = plate(GREY, 'scope_side')
    for y in range(3, 13, 2):
        rect(img, 3, y, 12, y, GREY['6'])
    return img


def bench_top() -> Image.Image:
    """Pale maple with a strip of screws and a burn from the iron."""
    maple = pal(a=(226, 190, 140), b=(206, 166, 114), c=(196, 154, 102), d=(182, 140, 90), e=(140, 102, 62))
    img = grain(maple, 'bench_top', 'bbccd')
    rect(img, 0, 0, 0, 15, maple['a'])
    rect(img, 15, 0, 15, 15, maple['e'])
    for x, y in ((12, 11), (13, 11), (12, 12)):
        dots(img, P['Z'], (x, y))
    dots(img, P['b'], (3, 4), (3, 6), (4, 5))
    dots(img, P['l'], (9, 3), (10, 4), (11, 3))
    return img


def bench_drawer() -> Image.Image:
    maple = pal(a=(206, 166, 114), b=(186, 146, 96), c=(176, 134, 86), d=(162, 122, 76), e=(116, 84, 50))
    img = grain(maple, 'bench_drawer', 'bccd')
    for y in (0, 5, 10):
        rect(img, 0, y, 15, y, maple['e'])
        for x in (4, 11):
            dots(img, P['H'], (x, y + 2))
            dots(img, P['D'], (x, y + 3))
    rect(img, 7, 0, 7, 15, maple['e'])
    return img


def valve(on: bool) -> Image.Image:
    """The bulb of a valve, wrapped round an eight-sided drum: glass, the grey plate behind it, a silvered top."""
    img = Image.new('RGBA', (16, 16), (206, 220, 226, 120))
    rect(img, 0, 0, 15, 4, (214, 222, 232, 255))
    rect(img, 0, 4, 15, 5, (150, 164, 180, 230))
    for x in range(0, 16, 4):
        rect(img, x + 1, 6, x + 2, 12, P['e'])
        rect(img, x + 1, 6, x + 1, 12, P['c'])
        if on:
            rect(img, x + 3, 7, x + 3, 12, (255, 168, 72, 255))
            dots(img, (255, 236, 170, 255), (x + 3, 9), (x + 3, 10))
        else:
            rect(img, x + 3, 7, x + 3, 12, (120, 96, 88, 200))
    rect(img, 0, 13, 15, 15, P['v'])
    rect(img, 0, 13, 15, 13, P['M'])
    return img


def winding() -> Image.Image:
    """Copper turns lying side by side, for coils built of boxes."""
    img = Image.new('RGBA', (16, 16))
    for x in range(16):
        rect(img, x, 0, x, 15, P['m' if x % 2 else 'h' if x % 8 == 2 else 'l'])
    return img


def aerial_wire() -> Image.Image:
    img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), P['h' if (x + y) % 4 == 0 else 'l' if (x + y) % 4 == 1 else 'm' if (x + y) % 4 == 2 else 'd'])
    return img


def blocks() -> dict[str, Image.Image]:
    return {
        'walnut': grain(WALNUT, 'walnut', 'bbccd'), 'crystal_top': crystal_top(), 'ebonite': ebonite(),
        'receiver_front': receiver_front(False), 'receiver_front_on': receiver_front(True),
        'sender_front': sender_front(False), 'sender_front_on': sender_front(True), 'sender_side': sender_side(),
        'cabinet_front': cabinet_front(False), 'cabinet_front_on': cabinet_front(True), 'cabinet_side': cabinet_side(), 'cabinet_top': cabinet_top(),
        'scope_front': scope_front(False), 'scope_front_on': scope_front(True), 'scope_side': scope_side(),
        'bench_top': bench_top(), 'bench_drawer': bench_drawer(), 'valve': valve(False), 'valve_on': valve(True),
        'winding': winding(), 'aerial_wire': aerial_wire(),
    }


def main() -> None:
    small, surfaces = items(), blocks()
    for name, img in small.items():
        save(img, ITEM / f'{name}.png')
    for name, img in surfaces.items():
        save(img, BLOCK / 'circuit' / f'{name}.png')
    save(atlas([*small.items(), *surfaces.items()]), PREVIEW / 'atlas_circuit.png')
    print(f'{len(small) + len(surfaces)} circuit textures painted')


if __name__ == '__main__':
    main()

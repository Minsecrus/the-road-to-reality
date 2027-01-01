"""Alternating current (docs/018 "电"): alternator, induction motor, transformer coil, mercury rectifier, capacitor bank, synchroscope.
Models, recipes, loot, tags, progress and translations; the textures come from paint_grid_textures.py.

Model coordinates as in electric_models.py: x east, y up, z south. The coils, the capacitors and the synchroscope face the player
(north); the core of a coil runs out to the south side, where the core of its partner meets it. The two shaft machines point
away from the player, so their operator side is south.
"""
from model_kit.boxes import Model, block_states, held_model
from trtr_gen import block_loot, drops_self, lang, running_states, shaped, tag, unlock

LAMINATED = {'*': 'grid/laminations', 'e': 'grid/sheet', 'w': 'grid/sheet'}


# ---- the iron both coils share: half of a closed frame, laid up from sheets, its two yokes ending at the south side
def core(m, z0, z1):
    """The limb stands from z0 to z1; the yokes run from it to the edge of the block."""
    m.box((4, 0.5, z0), (12, 3, 16), LAMINATED)
    m.box((4, 10.5, z0), (12, 13, 16), LAMINATED)
    m.box((4, 3, z0), (12, 10.5, z1), LAMINATED, skip='ud')
    for y in (0, 11):  # steel angles with bolts through them hold the sheets together
        for x in (3.2, 12):
            m.bar((x, y + 0.2, z0 + 1), (x + 0.8, y + 1.4, 15), 'dark_iron')
    for x in (2, 12):
        m.box((x, 0, z0 + 1.5), (x + 2, 0.5, z0 + 3.5), '~dark_iron')
        m.box((x, 0, 12), (x + 2, 0.5, 14), '~dark_iron')


def winding(m, z0, z1, look):
    """What is wound on the limb: nothing but the former (0), a few heavy turns (1), or many fine ones (2)."""
    for y in (3, 9.7):
        m.box((2, y, z0 - 1.5), (14, y + 0.8, z1 + 1.5), 'grid/cheek')
    if look == 0:
        m.box((3.4, 3.8, z0 - 0.4), (12.6, 9.7, z1 + 0.4), 'grid/cheek', skip='ud')
        return
    out = 0.7 if look == 1 else 1.3
    x = 1.4 + out
    m.box((4 - x + 0.4, 3.8, z0 - out - 0.2), (12 + x - 0.4, 9.7, z1 + out + 0.2), 'grid/winding_few' if look == 1 else 'grid/winding_many', skip='ud')


def coil():
    for look in range(3):
        m = Model('transformer_coil' + ('', '_few', '_many')[look], base='transformer_coil', particle='grid/laminations')
        core(m, 3.5, 7.5)
        winding(m, 3.5, 7.5, look)
        for x in (4.5, 9.5):  # the two ends of the winding come out through porcelain
            m.box((x - 0.5, 12.8, 4.3), (x + 2.5, 13.8, 7.3), '~porcelain')
            m.box((x, 13.8, 4.8), (x + 2, 15.2, 6.8), '~porcelain')
            m.bar((x + 0.5, 15.2, 5.3), (x + 1.5, 16, 6.3), 'copper')
            if look:
                m.bar((x + 0.5, 9.7, 1.6), (x + 1.5, 14.4, 2.4), 'copper')
                m.bar((x + 0.5, 14, 2.4), (x + 1.5, 14.8, 5), 'copper')
        m.write()
    block_states('transformer_coil', {f'fill={look}': 'transformer_coil' + suffix for look, suffix in enumerate(('', '_few', '_many'))})
    held_model('transformer_coil')  # taken down, a coil gives its wire back: in the hand it is always bare


def rectifier():
    """The bulb stands in front of the coil: a pool of mercury at the bottom, a graphite anode in either arm, a high dome in
    which the vapour condenses and runs back."""
    for look in range(3):
        for running in (False, True):
            state = '_running' if running else ''
            m = Model('mercury_rectifier' + ('', '_few', '_many')[look] + state, base='mercury_rectifier', particle='grid/laminations')
            core(m, 9, 12)
            winding(m, 9, 12, look)
            m.box((2, 0, 0.5), (14, 1, 7), '~dark_iron')
            m.box((5, 1, 1.5), (11, 3, 6.5), '~porcelain')
            m.box((5, 3, 1.5), (11, 4, 6.5), {'*': 'mercury', 'u': 'mercury'}, skip='d')
            for x, inner in ((1.6, 2.1), (12.4, 12.9)):  # the arms: graphite on a copper lead through a porcelain seal
                m.box((inner, 7.5, 3.5), (inner + 1, 10.5, 4.5), '~graphite')
                m.bar((inner, 10.5, 3.5), (inner + 1, 12, 4.5), 'copper')
                m.box((x, 11.5, 3), (x + 2, 12.5, 5), '~porcelain')
                m.bar((inner, 12.5, 3.5), (inner + 1, 14.5, 4.5), 'copper')
            m.bar((2.1, 13.7, 4.5), (3.1, 14.5, 9), 'copper')
            m.bar((12.9, 13.7, 4.5), (13.9, 14.5, 9), 'copper')
            m.bar((7.5, 1.2, 0), (8.5, 2, 1.5), 'copper')  # the cathode lead, the plus pole of the direct current
            glow = 10 if running else 0
            glass, top = 'glass' + state, 'glass_top' + state
            for a, b, skip in (((4.5, 4, 1), (11.5, 10, 7), 'd'), ((5.5, 10, 1.8), (10.5, 14, 6.2), 'd'), ((6.5, 14, 2.6), (9.5, 15.5, 5.4), 'd'),
                               ((1.4, 6.5, 2.8), (4.5, 11.5, 5.2), 'e'), ((11.5, 6.5, 2.8), (14.6, 11.5, 5.2), 'w')):
                m.box(a, b, {'*': glass, 'u': top, 'd': top}, skip=skip, glow=glow, shade=not running, layer='translucent')
            if running:
                m.box((7.2, 4, 3.2), (8.8, 4.6, 4.8), '~arc', glow=15, shade=False)
                for angle in (45, -45):
                    m.box((3, 4, 4), (13, 14, 4), ('arc', (3, 2, 13, 12)), only='ns', rot=('y', angle, (8, 8, 4)), glow=15, shade=False, layer='translucent')
                m.box((3, 7.2, 4), (13, 9.2, 4), ('arc', (6, 6, 10, 7)), only='ns', glow=15, shade=False, layer='translucent')
            m.write()
    block_states('mercury_rectifier', {f'fill={look},running={str(running).lower()}': 'mercury_rectifier' + suffix + ('_running' if running else '')
                                       for look, suffix in enumerate(('', '_few', '_many')) for running in (False, True)})
    held_model('mercury_rectifier')


def machines():
    # Alternator: the field turns, the winding stands still round it. Six wound poles inside a ring of sheets; the current for
    # the poles goes in through two brass rings and their brushes at the south end.
    m = Model('alternator', particle='bed')
    m.box((0.5, 0, 2.5), (15.5, 1, 13.5), 'bed')
    for x in (1.5, 11.5):
        m.box((x, 1, 4.5), (x + 3, 4, 11.5), 'bed')
    frame = {'n': 'frame_end', 's': 'frame_end', '*': 'frame', 'u': 'frame_top', 'd': 'frame_top'}
    m.round('z', (1, 1.2, 4), (15, 15.2, 12), 4, frame)
    m.round('z', (2.2, 2.4, 4.02), (13.8, 14, 11.98), 2.4, frame)
    m.round('z', (2.6, 2.6, 3), (13.4, 13.4, 13), 3, {'n': 'coils_end', 's': 'coils_end', '*': 'coils', 'u': 'coils_top', 'd': 'coils_top'})
    m.round('z', (4, 4, 2.7), (12, 12, 13.3), 2, {'n': 'rotor_end', 's': 'rotor_end', '*': 'rotor'})
    m.round('z', (5.9, 5.9, 12.9), (10.1, 10.1, 15.4), 1, {'n': 'rings_end', 's': 'rings_end', '*': 'rings', 'u': 'rings_top', 'd': 'rings_top'}, skip='n')
    m.bar((7, 7, 0), (9, 9, 16), 'steel')
    m.bar((5, 1, 0.5), (11, 5, 2), 'dark_iron')
    m.box((6, 5, 0.5), (10, 10, 2), '~dark_iron')
    for x, inner in ((3.2, 5.4), (10.6, 12.8)):  # brushes, one to a ring
        z = 13.4 if x < 8 else 14.6
        m.bar((x, 7.2, z), (inner, 8.8, z + 0.8), 'graphite')
    m.bar((2.4, 1, 13.4), (3.2, 9.2, 14.2), 'brass')
    m.bar((12.8, 1, 14.6), (13.6, 9.2, 15.4), 'brass')
    m.box((2, 0, 13.5), (14, 1, 15.8), 'bed')
    for x in (5.5, 9):
        m.box((x, 15, 7.2), (x + 1.5, 16, 8.8), '~porcelain')
    m.write()

    # Induction motor: nothing touches the rotor. A copper cage in a ribbed barrel, a fan on the shaft, no brushes, no commutator.
    m = Model('induction_motor', particle='body')
    for x in (1.5, 12):
        m.box((x, 0, 1.5), (x + 2.5, 1.2, 14.5), 'rail')
        m.box((x + 0.2, 1.2, 4.5), (x + 2.3, 4, 11.5), 'body')
    barrel = {'n': 'end', 's': 'end', '*': 'body', 'u': 'body_top', 'd': 'body_top'}
    m.round('z', (2, 2, 4), (14, 14, 12), 3.4, barrel)
    m.round('z', (3, 3, 4.02), (13, 13, 11.98), 2, barrel)
    m.round('z', (3.4, 3.4, 3), (12.6, 12.6, 13), 2.6, {'n': 'coils_end', 's': 'coils_end', '*': 'coils', 'u': 'coils', 'd': 'coils'})
    m.round('z', (4.4, 4.4, 2.4), (11.6, 11.6, 13.2), 1.8, {'n': 'cage_end', 's': 'cage_end', '*': 'cage'})
    m.round('z', (4, 4, 13.8), (12, 12, 14.6), 2, {'n': 'fan_end', 's': 'fan_end', '*': 'fan_end'})
    m.bar((7, 7, 0), (9, 9, 16), 'steel')
    m.box((5, 14, 5.5), (11, 16, 10.5), {'*': 'box', 'u': 'box_top'}, skip='d')
    m.bar((11, 14.4, 6.2), (12.6, 15.4, 7.2), 'copper')
    m.bar((11, 14.4, 8.8), (12.6, 15.4, 9.8), 'copper')
    m.write()
    for name in ('alternator', 'induction_motor'):
        block_states(name, {'': name})
        held_model(name, front='south')
    running_states('alternator', ['alternator_rotor', 'alternator_rotor_end', 'alternator_rings', 'alternator_rings_top', 'alternator_rings_end'])
    running_states('induction_motor', ['induction_motor_cage', 'induction_motor_cage_end', 'induction_motor_fan_end'])


def capacitors():
    m = Model('capacitor_bank', particle='side')
    m.box((0, 0, 1), (16, 1.5, 15), 'rack')
    m.bar((0, 9, 1.5), (16, 10, 2.5), 'dark_iron')
    m.bar((0, 9, 13.5), (16, 10, 14.5), 'dark_iron')
    for x in (0, 15):
        for z in (1.5, 13.5):
            m.bar((x, 1.5, z), (x + 1, 12, z + 1), 'dark_iron')
    for x in (1.1, 6, 10.9):
        m.box((x, 1.5, 3), (x + 4, 11, 13), {'*': 'side', 'n': 'front', 's': 'front', 'u': 'lid'}, skip='d')
        for z in (4.5, 9.5):
            m.box((x + 1, 11, z), (x + 3, 13.2, z + 2), '~porcelain')
            m.bar((x + 1.5, 13.2, z + 0.5), (x + 2.5, 14, z + 1.5), 'copper')
    for z in (5, 10):  # all the tins of one side on one bar: they stand beside each other on the line
        m.bar((0, 14, z), (16, 15, z + 1), 'copper')
    m.write()
    block_states('capacitor_bank', {'': 'capacitor_bank'})
    held_model('capacitor_bank')


LAMP_LOOKS = {'': (0, 0), '_ember': (1, 5), '_dim': (4, 8), '_bright': (9, 12), '_full': (13, 15)}


def synchroscope():
    def look_of(level):
        return next((suffix for suffix, top in (('', 0), ('_ember', 3), ('_dim', 8), ('_bright', 12)) if level <= top), '_full')

    for suffix, (_, glow) in LAMP_LOOKS.items():
        m = Model('synchroscope' + suffix, base='synchroscope', particle='panel')
        m.box((1, 0, 4), (15, 2, 12), {'*': 'base', 'u': 'base_top', 'd': 'base_top'})
        m.box((1.5, 2, 9.5), (14.5, 14, 11.5), {'*': '~ebony', 'n': 'panel', 's': 'panel'}, skip='d')
        for x in (2, 9):
            m.box((x + 1, 2, 5), (x + 4, 3, 8), '~porcelain')
            m.bar((x + 1.5, 3, 5.5), (x + 3.5, 4, 7.5), 'brass')
            for angle in (45, -45):
                m.box((x, 4, 6.5), (x + 5, 9.5, 6.5), ('filament' + suffix, (4, 3, 12, 11)), only='ns', rot=('y', angle, (x + 2.5, 8, 6.5)), glow=glow,
                      shade=False, layer='cutout')
            glass, top = 'bulb' + suffix, 'bulb_top' + suffix
            sides = {face: (glass, (4, 2, 12, 9)) for face in 'nsew'}
            m.box((x, 4.4, 4), (x + 5, 9.4, 9), {**sides, 'u': (top, (4, 4, 12, 12)), 'd': (top, (4, 4, 12, 12))}, glow=glow, shade=not glow, layer='translucent')
            m.box((x + 1, 9.4, 5), (x + 4, 10.4, 8), {**{face: (glass, (5, 2, 11, 4)) for face in 'nsew'}, 'u': (top, (4, 4, 12, 12))}, skip='d', glow=glow,
                  shade=not glow, layer='translucent')
        # From each lamp a lead to the line on that side; the wire between the lamps closes the loop.
        for a, b in (((0, 7, 7), (1.5, 9, 9)), ((14.5, 7, 7), (16, 9, 9))):
            m.bar(a, b, 'copper')
        for x in (1, 14):
            m.box((x - 0.2, 2, 7), (x + 1.2, 7, 9), '~porcelain')
        m.bar((6, 2, 6), (10, 2.8, 6.8), 'copper')
        m.write()
    block_states('synchroscope', {f'level={level}': 'synchroscope' + look_of(level) for level in range(16)})
    held_model('synchroscope', 'synchroscope_dim')


for build in (coil, rectifier, machines, capacitors, synchroscope):
    build()

# ---- loot: the wound machines keep the metal of their winding and the quality of their core; a coil drops its wire by itself
BLOCKS = ['alternator', 'induction_motor', 'transformer_coil', 'mercury_rectifier', 'capacitor_bank', 'synchroscope']
WOUND = ['alternator', 'induction_motor']
for name in BLOCKS:
    if name in WOUND:
        block_loot(name, [{'rolls': 1, 'conditions': [{'condition': 'minecraft:survives_explosion'}], 'entries': [{
            'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:winding', 'trtr:core_loss', 'trtr:insulation_state']}]}]}])
    elif name == 'transformer_coil':
        block_loot(name, [{'rolls': 1, 'conditions': [{'condition': 'minecraft:survives_explosion'}], 'entries': [{
            'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:core_loss']}]}]}])
    else:
        drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in BLOCKS], 'minecraft')

# ---- recipes. The iron is plate throughout: in a solid block the alternating field would drive currents that only heat it.
P, W, N, C, B, G = 'iron_plate', 'overhead_wire', 'porcelain_insulator', 'minecraft:copper_ingot', '#c:ingots/brass', 'minecraft:glass'
shaped('alternator', ['PWP', 'WXW', 'PBP'], {'P': P, 'W': W, 'X': '#trtr:journal_bearings', 'B': B}, kind='trtr:wound_machine')
shaped('induction_motor', ['PWP', 'WSW', 'PCP'], {'P': P, 'W': W, 'S': 'iron_shaft', 'C': C}, kind='trtr:wound_machine')
for name in WOUND:
    shaped(f'{name}_rewinding', ['WWW', ' M '], {'W': W, 'M': name}, output=name, kind='trtr:wound_machine')
shaped('transformer_coil', ['PPP', 'L N', 'PPP'], {'P': P, 'L': '#minecraft:planks', 'N': N}, kind='trtr:wound_machine')  # plates of silicon steel lose half as much
shaped('mercury_rectifier', ['GGG', 'EME', ' T '], {'G': G, 'E': 'graphite_electrode', 'M': 'mercury_flask', 'T': 'transformer_coil'})
shaped('capacitor_bank', ['N N', 'TLT', 'POP'], {'N': N, 'T': 'tin_ingot', 'L': 'minecraft:paper', 'P': P, 'O': 'plant_oil'})
shaped('synchroscope', ['L L', 'WNW', 'KKK'], {'L': 'incandescent_lamp', 'W': W, 'N': N, 'K': '#minecraft:planks'})
for name, ingredient in {'alternator': 'dynamo', 'induction_motor': 'electric_motor', 'transformer_coil': 'alternator', 'mercury_rectifier': 'transformer_coil',
                         'capacitor_bank': 'induction_motor', 'synchroscope': 'alternator'}.items():
    unlock(name, ingredient)

lang({
    'block.trtr.alternator': ('交流发电机', 'Alternator'),
    'tooltip.trtr.alternator': ('接在轴上，发 110 V 交流电，频率就是转速，满速 50 Hz；蹲下空手右键微调转速',
                                'On a shaft: 110 V alternating current, its frequency is its speed, 50 Hz at full speed; sneak-use with an empty hand to trim the speed'),
    'block.trtr.induction_motor': ('感应电动机', 'Induction Motor'),
    'tooltip.trtr.induction_motor': ('只吃 110 V 交流，最多 10 kW；没有电刷。磁场要占电流，旁边配电容器组',
                                     '110 V alternating current only, 10 kW at most; no brushes. Its field takes current of its own: put capacitors beside it'),
    'block.trtr.transformer_coil': ('变压器线圈', 'Transformer Coil'),
    'tooltip.trtr.transformer_coil': ('两只铁芯对铁芯放，就是一台变压器；拿导线右键绕线，一段 10 圈，蹲下只绕一段；电压比等于圈数比。高压的那只淋透了雨会击穿，要搭棚',
                                      'Two of them, core to core, make a transformer; use wire on it to wind it, ten turns a length, one length at a time while sneaking; the volts go as the turns. A high-voltage one breaks down when the rain has soaked it: keep it under a roof'),
    'block.trtr.mercury_rectifier': ('汞弧整流器', 'Mercury Arc Rectifier'),
    'tooltip.trtr.mercury_rectifier': ('铁芯对着一只变压器线圈放，绕上导线，送出直流；汞弧掉 20 V，圈数要多绕些',
                                       'Core to core with a transformer coil, and wound like one, it gives direct current; the arc takes 20 V, so give it more turns'),
    'block.trtr.capacitor_bank': ('电容器组', 'Capacitor Bank'),
    'tooltip.trtr.capacitor_bank': ('接在感应电动机旁边，电动机的磁场电流由它供，不用从发电机送来；蹲下空手右键换档，补过头线又热起来',
                                    'Beside an induction motor it supplies the current of the motor\'s field, which then need not come from the station; sneak-use with an empty hand changes the step, and too much heats the line again'),
    'block.trtr.synchroscope': ('同步灯', 'Synchronising Lamps'),
    'tooltip.trtr.synchroscope': ('放在断开的开关旁边，左右各挨一条线；两盏灯全暗的那一刻，两边正好同拍，合闸',
                                  'Beside an open switch, a line on its left and one on its right; when both lamps are dark the two sides are in step: close the switch'),
    'message.trtr.alternator': ('频率表 %s Hz', 'Frequency meter %s Hz'),
    'message.trtr.alternator.thrown': ('没对上拍子就合了闸，被甩了出来，几秒后重新发电；看同步灯，全暗时合闸',
                                       'Thrown out: the switch was closed out of step. It will generate again in a few seconds; watch the lamps and close it when they are dark'),
    'message.trtr.transformer.turns': ('%s 圈', '%s turns'),
    'message.trtr.transformer.no_partner': ('铁芯对面没有另一只线圈', 'no other coil facing its core'),
    'message.trtr.transformer.no_turns': ('有一边还没绕线：拿导线右键', 'one side has no winding yet: use wire on it'),
    'message.trtr.transformer.direct_current': ('线上是直流，变不了压', 'the line carries direct current, which cannot be transformed'),
    'message.trtr.transformer.saturated': ('圈数太少，铁芯饱和：再绕几段', 'too few turns, the core is saturated: wind on more'),
    'message.trtr.transformer.idle': ('两边都没有电', 'no current on either side'),
    'message.trtr.transformer.primary': ('一次侧，进电', 'primary, taking current'),
    'message.trtr.transformer.secondary': ('二次侧，出电', 'secondary, giving current'),
    'message.trtr.capacitor': ('投入 %s kvar · 功率因数表 %s', '%s kvar switched in · power-factor meter %s'),
    'message.trtr.voltmeter_ac': ('%s V · %s Hz · 功率因数 %s', '%s V · %s Hz · power factor %s'),
    'message.trtr.supply_clash': ('两种合不到一起的电接在同一条线上：直流碰交流，或者电压不同', 'Two supplies that cannot share a line: direct with alternating current, or different voltages'),
    'message.trtr.synchroscope': ('%s Hz 与 %s Hz · %s', '%s Hz and %s Hz · %s'),
    'message.trtr.synchroscope.now': ('同拍，合闸', 'in step: close the switch'),
    'message.trtr.synchroscope.wait': ('不同拍，等灯暗', 'out of step: wait for the lamps to go dark'),
    'message.trtr.synchroscope.joined': ('两边已经连在一起', 'both sides are already joined'),
    'message.trtr.electrician_off_speed': ('%s：两台发电机转速差得太多，并不到一起，先看看是哪一根轴带不动了',
                                           '%s: the two alternators run at speeds too far apart to be joined; see which shaft is overloaded'),
    'message.trtr.synchroscope.one_side': ('左右两边要各有一台在转的交流发电机', 'needs a running alternator on the line to its left and on the line to its right'),
})
# ---- the exhibition (com.trtr.showcase.GridRigs): name and board of each rig, a sentence to a line
lang({
    'showcase.trtr.rig.two_lines': ('同样的功率，两条线', 'The Same Power down Two Lines'),
    'showcase.trtr.rig.two_lines.hint': (
        '一台水轮机带两台交流发电机，各送 4 kW 给八盏弧光灯\n两条线一样长，都是铁线，2 欧姆，合两百格铜线\n前面一条升到 1100 V 再送，后面一条就按 110 V 送\n'
        '空手右键架空线脚下的电流表和电压表\n再右键线那一头垂下来的导线，末尾是整条线的线损：前面三十几瓦，后面将近三千瓦',
        'One turbine turns two alternators, each sending 4 kW to eight arc lamps\nBoth lines are the same iron wire, as long as each other: 2 ohm, as much as 200 blocks of copper\n'
        'The front one is stepped up to 1100 V first, the back one runs at 110 V\nRight-click the ammeter and voltmeter at the foot of each line\n'
        'Then the wire that comes down at the far end, for the loss of the whole line: some 35 W in front, close to 3 kW behind'),
    'showcase.trtr.rig.substation': ('小电网', 'A Small Grid'),
    'showcase.trtr.rig.substation.hint': (
        '110 V 发电，升到 1100 V 送过去，再降回 110 V\n感应电动机上面的齿轮箱减速五倍，带一根天轴：两台磨在磨水泥熟料，还有一台风扇\n旁边的电容器组供它的磁场电流：蹲下空手右键换档，看电压表上的功率因数和电流表怎么变\n'
        '汞弧整流器把交流变成直流，供十八只铜精炼槽，电解只能用直流',
        'Generated at 110 V, sent at 1100 V, brought down to 110 V again\nAn induction motor, geared down five to one, turns a line shaft: two mills grinding cement clinker, and a fan\n'
        'The capacitors beside it supply the current of its field: sneak-use them with an empty hand and watch the power factor on the voltmeter and the current on the ammeter\n'
        'The mercury arc rectifier gives direct current to eighteen copper cells, which can use no other'),
    'showcase.trtr.rig.in_step': ('并网', 'Bringing Two Machines into Step'),
    'showcase.trtr.rig.in_step.hint': (
        '两台发电机各转各的，中间的闸刀拉开着\n看两盏同步灯：二十秒一明一暗，全暗的那一刻合上闸刀，两台就并成一组\n亮的时候合闸等于短路：两边熔丝全断，后来的那台被甩出来\n'
        '补给箱里有熔丝：先拉开闸刀，换上熔丝，再来一次\n蹲下空手右键发电机可以微调转速，灯明暗得就快些、慢些',
        'Two machines, each at its own pace, with an open switch between them\nWatch the lamps swell and fade once in twenty seconds: close the switch when both are dark, and the two run as one\n'
        'Closed while they burn it is a short circuit: every fuse blows and the second machine is thrown out\nThere are fuse links in the chest: open the switch, fit them, and try again\n'
        'Sneak-use an alternator with an empty hand to trim its speed, and the lamps beat faster or slower'),
})
print('Alternating current data generated.')

"""Block models of the refrigeration module (com.trtr.cold; docs/051), emitted by generate_x_cold_data.py.

Every part of the cycle points its outlet north, like the rest of the mod's machines: north is where the
refrigerant leaves, south is the operator side with the gauges and the doors. The lines are built the way the
other pipes are (model_kit.world), the machines the way the other iron machines are (model_kit.boxes).

Textures come from paint_cold_textures.py; the frost sheets (part/frost, ice_box_frost) are already in the mod.
"""
from model_kit.boxes import Model, block_states, held_model
from model_kit.world import FACING_ANY, block_item, block_model, cuboid, display, multipart, one_state
from trtr_gen import block_item_model, split_states

SIDES = ['north', 'east', 'south', 'west', 'up', 'down']
OPPOSITE = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}


# ---- the line: a thin tube, the same construction as the gas pipe

def tube(z0, z1, r, tex='line', v=0):
    a, b, uv = [8 - r, 8 - r, z0], [8 + r, 8 + r, z1], [0, v + z0, 2 * r, v + z1]
    return cuboid(a, b, tex, uv={'all': uv, 'north': [8, 8, 16, 16], 'south': [8, 8, 16, 16]}, turn={'east': 90, 'west': 90})


def collar(z0, z1, r, tex='line'):
    size = 2 * r
    return cuboid([8 - r, 8 - r, z0], [8 + r, 8 + r, z1], tex, turn={'up': 90, 'down': 90},
                  uv={'side': [6, 0, 8, 8], 'end': [6, 0, 8, 8], 'north': [8, 8, 8 + size, 8 + size], 'south': [8, 8, 8 + size, 8 + size]})


def when_straight(a, b, lone=False):
    only = {side: 'true' if side in (a, b) else 'false' for side in SIDES}
    return {'OR': [only, {side: 'false' for side in SIDES}]} if lone else only


def when_fitting():
    pairs = [{a: 'true', b: 'true'} for i, a in enumerate(SIDES) for b in SIDES[i + 1:]
             if {a, b} not in ({'north', 'south'}, {'east', 'west'}, {'up', 'down'})]
    ends = [{side: 'true' if side == end else 'false' for side in SIDES} for end in SIDES]
    return {'OR': pairs + ends}


def when_arm(side):
    other = OPPOSITE[side]
    return {'OR': [{side: 'true', other: 'false'}]
            + [{side: 'true', third: 'true'} for third in SIDES if third not in (side, other)]}


def refrigerant_line():
    textures = {'line': 'refrigerant_line'}
    block_model('refrigerant_line_straight', [tube(0, 16, 1.5), collar(0, 2, 2), collar(14, 16, 2)], textures)
    block_model('refrigerant_line_arm', [tube(0, 5, 1.5), collar(0, 2, 2)], textures)
    block_model('refrigerant_line_fitting', [cuboid([6, 6, 6], [10, 10, 10], 'line', uv={'all': [8, 0, 16, 8]})], textures)
    multipart('refrigerant_line', [('refrigerant_line_straight', {}, when_straight('north', 'south', lone=True)),
                                   ('refrigerant_line_straight', {'y': 90}, when_straight('east', 'west')),
                                   ('refrigerant_line_straight', {'x': 90}, when_straight('up', 'down')),
                                   ('refrigerant_line_fitting', {}, when_fitting())]
              + [('refrigerant_line_arm', FACING_ANY[side], when_arm(side)) for side in SIDES])
    block_item('refrigerant_line', 'refrigerant_line_straight', display(1.15))


# ---- the machines

def dial(m, x, y, z, face):
    """Pressure gauge towards the operator, the same fitting the synthesis machines wear."""
    uv = {0: (0, 0, 6, 6), 1: (6, 0, 12, 6), 2: (0, 6, 6, 12)}[face]
    m.box((x, y, z), (x + 6, y + 6, z + 1), {'s': ('part/gauge', uv), 'n': '~dark_iron', '*': '~brass'})
    m.box((x + 1, y + 1, z + 1.2), (x + 5, y + 5, z + 1.25), ('part/dial_glass', (0, 0, 4, 4)), only='s', layer='translucent')


def flange(m, z, depth=1):
    """The refrigerant connection: a nozzle in the middle of a face."""
    m.box((6, 6, z), (10, 10, z + depth), {'n': 'part/nozzle', 's': 'part/nozzle', '*': '~steel'})


def compressor():
    """Horizontal single-cylinder machine on a bedplate: crankcase and cylinder to the west, flywheel standing on the
    east, discharge flange north, gauge and crosshead facing the operator."""
    for running in (False, True):
        m = Model('ammonia_compressor' + ('_running' if running else ''), base='ammonia_compressor', particle='side')
        m.bar((0, 0, 0), (16, 2, 16), 'dark_iron')
        m.box((1, 2, 3), (11, 7, 14), {'*': 'side', 'u': 'top', 'd': '~dark_iron'})
        m.round('z', (2, 6, 1), (10, 13, 12), 2, {'n': 'front', 's': 'top', '*': 'side'})
        m.box((3, 2, 2), (9, 6, 3), {'n': 'top', '*': '~dark_iron'})
        # The crosshead rod shows the stroke: at rest it stands out, running it is at the other end with its after-image.
        rod = 12.6 if running else 14.4
        m.bar((5, 8, rod), (8, 10.5, 16), 'steel')
        if running:
            with m.ghost():
                m.bar((5, 8, 14.4), (8, 10.5, 16), 'steel')
        wheel = 'look/spin/ammonia_compressor_wheel' if running else 'wheel'
        m.round('x', (11.5, 1.5, 3.5), (14.5, 13.5, 15.5), 3, {'e': wheel, 'w': wheel, '*': '~dark_iron'})
        m.bar((10, 6.5, 8.5), (12, 8.5, 10.5), 'dark_iron')
        m.box((5, 6, 0), (9, 10, 1), {'n': 'part/nozzle', '*': '~steel'}, skip='s')
        dial(m, 1, 2.5, 14, 2 if running else 0)
        m.write()
    block_states('ammonia_compressor', {'running=false': 'ammonia_compressor', 'running=true': 'ammonia_compressor_running'})
    held_model('ammonia_compressor', front='south')


def condenser():
    """Shell and tube standing on end: vapour in at the top, liquid out of the bottom, water branches at the sides."""
    m = Model('refrigerant_condenser', base='refrigerant_condenser', particle='shell')
    m.round('y', (2, 1, 2), (14, 14, 14), 3, {'*': 'shell', 'u': 'top', 'd': 'top'})
    for y in (0, 13):
        m.round('y', (1.5, y, 1.5), (14.5, y + 2, 14.5), 3, {'*': 'head', 'u': 'head', 'd': 'head'})
    flange(m, 0)
    m.box((6, 10, 14), (10, 14, 16), {'s': 'part/nozzle', '*': '~steel'}, skip='n')
    for x, side in ((0, 'w'), (14, 'e')):
        m.bar((x, 3, 6.5), (x + 2, 6, 9.5), 'brass')
        m.bar((x, 9, 6.5), (x + 2, 12, 9.5), 'brass')
    m.write()
    block_states('refrigerant_condenser', {'': 'refrigerant_condenser'})
    held_model('refrigerant_condenser', front='south')


def valve():
    """Throttle body with a handwheel; the dial's needle shows which of the three settings it stands at."""
    for index, setting in enumerate(('chill', 'brine', 'freeze')):
        m = Model(f'expansion_valve_{setting}', base='expansion_valve', particle='body')
        m.round('y', (4, 2, 4), (12, 9, 12), 2, {'*': 'body', 'u': 'body', 'd': 'body'})
        m.bar((7, 9, 7), (9, 12, 9), 'steel')
        m.round('y', (4, 12, 4), (12, 13, 12), 3, {'*': '~red_paint', 'u': '~red_paint', 'd': '~red_paint'})
        m.bar((6.5, 0, 6.5), (9.5, 2, 9.5), 'steel')
        flange(m, 0, 4)
        m.box((6, 6, 12), (10, 10, 16), {'s': 'part/nozzle', '*': '~steel'}, skip='n')
        dial(m, 5, 2.5, 11.5, index)
        m.write()
    block_states('expansion_valve', {f'setting={setting}': f'expansion_valve_{setting}'
                                     for setting in ('chill', 'brine', 'freeze')})
    held_model('expansion_valve', 'expansion_valve_chill', front='south')


def coil():
    """A bank of finned tubes between two headers. Working, it furs over with rime."""
    for running in (False, True):
        m = Model('evaporator_coil' + ('_running' if running else ''), base='evaporator_coil', particle='fin')
        for y in (1, 12):
            m.round('x', (1, y, 6), (15, y + 3, 10), 1, {'*': 'top', 'e': 'top', 'w': 'top'})
        for x in (2, 6, 10):
            fin = '~frost' if running else 'fin'
            m.box((x, 3, 4), (x + 4, 12, 12), {'e': fin, 'w': fin, '*': 'top'})
        if running:
            for z in (3.75, 12.2):
                m.box((1, 2, z), (15, 13, z + 0.05), 'rime', only='ns', layer='cutout', shade=False)
        m.write()
    block_states('evaporator_coil', {'running=false': 'evaporator_coil', 'running=true': 'evaporator_coil_running'})
    held_model('evaporator_coil', front='south')


def refrigerator():
    """An enamelled cabinet. Cold, its door rims over with frost."""
    for running in (False, True):
        m = Model('refrigerator' + ('_running' if running else ''), base='refrigerator', particle='side')
        m.box((1, 0, 1), (15, 16, 15), {'s': 'front', '*': 'side', 'u': 'top', 'd': 'top'})
        m.bar((12.5, 7, 15), (14, 9, 15.6), 'brass')
        for y in (2, 12):
            m.bar((1.6, y, 15), (3, y + 2, 15.6), 'dark_iron')
        if running:
            m.box((1, 1, 15.6), (15, 15, 15.65), 'rime', only='s', layer='cutout', shade=False)
            m.box((1, 15.6, 1), (15, 15.65, 15), 'rime', only='u', layer='cutout', shade=False)
        m.write()
    block_states('refrigerator', {'running=false': 'refrigerator', 'running=true': 'refrigerator_running'})
    held_model('refrigerator', front='south')


def ice_plant():
    """A brine tank with four can lids. With water in it the cans show their ice."""
    for running in (False, True):
        m = Model('ice_plant' + ('_running' if running else ''), base='ice_plant', particle='side')
        m.tank((0, 0, 0), (16, 13, 16), 2, {'*': 'side'}, 'side', 'top')
        if running:
            m.box((2, 10.45, 2), (14, 10.5, 14), 'look/liquid', only='u', tint=0, shade=False, layer='translucent')
        for x in (2.5, 8.5):
            for z in (2.5, 8.5):
                lid = 'ice' if running else 'top'
                m.box((x, 11, z), (x + 5, 13, z + 5), {'u': lid, '*': '~dark_iron'})
        m.bar((6, 13, 6), (10, 14, 10), 'dark_iron')
        flange(m, 0)
        m.write()
    block_states('ice_plant', {'running=false': 'ice_plant', 'running=true': 'ice_plant_running'})
    held_model('ice_plant', front='south')


def panel():
    block_model('insulating_panel', [cuboid([0, 0, 0], [16, 16, 16], {'up': 'top', 'down': 'top', 'side': 'side'})],
                {'side': 'insulating_panel', 'top': 'insulating_panel_top'})
    one_state('insulating_panel')
    block_item_model('insulating_panel')


def emit():
    refrigerant_line()
    compressor()
    condenser()
    valve()
    coil()
    refrigerator()
    ice_plant()
    panel()


# `split_states` is imported for the generators that want to add a look on top of these states.
__all__ = ['emit', 'split_states']

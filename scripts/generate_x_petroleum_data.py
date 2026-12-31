"""Petroleum (docs/039): the oil field and its surface signs, rotary drilling, the wellhead separator, the
fractionating column, cracking and hydrotreating, and the first uses — recipes, models, loot, tags, worldgen,
economy, translations."""
from model_kit.fire import Model as Machine, facing_states as machine_states
from model_kit.mech import At, Beam, Boards, Coil, Shape, item_from_block, states, variant
from trtr_gen import (block_loot, drops_self, item_model, lang, pool, shaped, shapeless, surface_model, tag, unlock,
                      write)

# ---------------------------------------------------------------- recipes
shaped('drill_pipe', ['P', 'P'], {'P': 'iron_pipe'}, count=2)
shapeless('drill_bit', ['drill_steel', 'drill_steel', 'drill_steel', 'iron_plate'])
shaped('oil_derrick', ['LRL', 'LPL', 'GUL'], {'L': '#minecraft:logs', 'R': 'rope', 'P': 'drill_pipe', 'G': 'gearbox', 'U': 'pump'})
shaped('pump_jack', ['LIL', ' U '], {'L': '#minecraft:logs', 'I': 'wrought_iron_bar', 'U': 'pump'})
shaped('oil_separator', ['IPI', 'PIP'], {'I': 'iron_plate', 'P': 'cast_iron_pipe'})
shaped('cracking_still', ['IPI', 'IRI', 'III'], {'I': 'iron_plate', 'P': 'cast_iron_pipe', 'R': 'wrought_iron_bar'})
shaped('hydrotreater', ['IPI', 'PIP', 'III'], {'I': 'iron_plate', 'P': 'iron_pipe'})
shaped('column_reboiler', ['IPI', 'IBI', 'FFF'], {'I': 'iron_plate', 'P': 'cast_iron_pipe', 'B': 'wrought_iron_bar', 'F': 'refractory_brick'})
shaped('column_tray', ['IPI', 'III'], {'I': 'iron_plate', 'P': 'cast_iron_pipe'}, count=2)
shaped('oil_burner', ['C', 'P'], {'C': 'minecraft:copper_ingot', 'P': 'iron_pipe'})
shaped('kerosene_lamp', ['G', 'C'], {'G': 'minecraft:glass', 'C': 'minecraft:copper_ingot'})
shaped('kerosene_heater', ['I', 'K', 'I'], {'I': 'iron_plate', 'K': 'kerosene_lamp'})
shaped('oil_can', ['C ', 'IC'], {'C': 'minecraft:copper_ingot', 'I': 'iron_plate'})
shapeless('asphalt_road', ['asphalt', 'asphalt', 'minecraft:gravel', 'minecraft:gravel'], count=4)
shapeless('wax_candle', ['paraffin_wax', 'minecraft:string'], output='minecraft:candle', count=2)
for recipe, ingredient in {
        'drill_pipe': 'iron_pipe', 'drill_bit': 'drill_steel', 'oil_derrick': 'drill_pipe', 'pump_jack': 'pump',
        'oil_separator': 'cast_iron_pipe', 'cracking_still': 'iron_plate', 'hydrotreater': 'iron_pipe',
        'column_reboiler': 'refractory_brick', 'column_tray': 'cast_iron_pipe', 'oil_burner': 'iron_pipe',
        'kerosene_lamp': 'minecraft:copper_ingot', 'kerosene_heater': 'kerosene_lamp', 'oil_can': 'iron_plate',
        'asphalt_road': 'asphalt', 'wax_candle': 'paraffin_wax'}.items():
    unlock(recipe, ingredient)

# ---------------------------------------------------------------- item models
for name in ['drill_pipe', 'drill_bit', 'pump_jack', 'oil_can', 'paraffin_wax', 'asphalt', 'oil_sand', 'mineral_oil']:
    item_model(name)

# ---------------------------------------------------------------- plain blocks
for name in ['oil_sandstone', 'gas_sandstone', 'natural_asphalt', 'asphalt_road']:
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    states(name, {'': variant(name)})
    item_from_block(name)

# The gas seep: a cracked patch of ground; lit, a sheet of flame stands over it.
surface_model('gas_seep', [1, 0.6, 1], [15, 0.6, 15], 'gas_seep', particle='gas_seep')
m = Shape('gas_seep_lit', 'gas_seep', cutout=True)
m.box((1, 0.5, 1), (15, 0.6, 15), 'gas_seep', skip=('down', 'north', 'south', 'east', 'west'))
for angle in (45, -45):
    m.box((2.5, 0.6, 8), (13.5, 9, 8), At('mech_lamp_flame', 0, 1, 4, 6), rot=('y', angle, (8, 0, 8)), glow=15, shade=False)
m.save()
states('gas_seep', {'lit=false': variant('gas_seep'), 'lit=true': variant('gas_seep_lit')})
item_from_block('gas_seep', gui=((30, 225, 0), (0, 5, 0), 0.9))

# ---------------------------------------------------------------- the derrick
OAK, DARK, IRON, PALE = 'mech_oak', 'mech_dark', 'mech_iron', 'mech_pale'


def derrick(name, running=False, flowing=False, jack=False, jack_running=False, blowing=False, burning=False):
    """A timber derrick tapering in three tiers to a crown block; the kelly turns in the middle.
    A dead well keeps the tower; the pump jack's walking beam rocks at its foot."""
    m = Shape(name, 'mech_oak_boards', cutout=blowing or burning)
    spin = 'look/spin/' if running else ''
    # sills and the cellar
    for z in (0.5, 13.5):
        m.box((0, 0, z), (16, 1.6, z + 2), Beam(DARK, 'x'))
    for x in (0.5, 13.5):
        m.box((x, 0, 2.5), (x + 2, 1.6, 13.5), Beam(DARK, 'z'))
    # three tiers of legs, stepping inward
    tiers = [((1, 13.6), 1.6, 11), ((3, 11.8), 11, 20), ((5, 10), 20, 27)]
    for (lo, hi), y0, y1 in tiers:
        for x in (lo, hi):
            for z in (lo, hi):
                m.box((x, y0, z), (x + 1.4, y1 + 0.4, z + 1.4), Beam(OAK, 'y'))
        # girts closing each tier
        for z in (lo, hi):
            m.box((lo + 0.2, y1 - 1, z + 0.2), (hi + 1.2, y1, z + 1.2), Beam(DARK, 'x'))
        for x in (lo, hi):
            m.box((x + 0.2, y1 - 1, lo + 0.2), (x + 1.2, y1, hi + 1.2), Beam(DARK, 'z'))
    # crown platform and sheave
    m.box((4.5, 27, 4.5), (11.5, 28.2, 11.5), Boards('mech_dark_boards', 'x'))
    m.disc('x', (8, 29), 4, 7.2, 8.8, f'{spin}{IRON}_round', Coil(spin + 'mech_rope_coil', 'x'))
    # kelly and the turning stem (split: a beam face must fit one 16-texel sheet)
    m.box((7.3, 1.6, 7.3), (8.7, 14.5, 8.7), Beam(spin + IRON, 'y'))
    m.box((7.3, 14.5, 7.3), (8.7, 27, 8.7), Beam(spin + IRON, 'y'))
    # mud tub and hose at the east leg
    m.box((12.5, 1.6, 10.5), (16, 4.6, 14), Boards('mech_wet_boards', 'y'))
    m.box((13.8, 4.6, 11.8), (14.6, 14, 12.6), Coil('mech_rope_coil', 'y'))
    if flowing:
        m.box((6.9, 0.4, 6.9), (9.1, 2.4, 9.1), Beam(IRON, 'y'))
        m.box((8 - 0.6, 1.2, 9.1), (8 + 0.6, 2.2, 13.2), 'oil_stream')
        m.box((6, 0.1, 9.5), (11, 0.5, 14.5), 'oil_stream', skip=('down',))
    if jack:
        drop = 1.6 if jack_running else 0
        m.box((2.2, 0, 2.8), (3.8, 7.4, 4.6), Beam(OAK, 'y'))
        beam = lambda rot: m.box((0.5, 6.8, 2.9), (7.5, 8.2, 4.5), Beam(DARK, 'x'), rot=rot)
        beam(('z', 22.5, (3, 7.5, 3.7)) if jack_running else None)
        if jack_running:
            with m.ghost():
                beam(None)
        m.box((6.4, 2.4 - drop / 2, 3.3), (7.2, 7 - drop, 4.1), Beam(IRON, 'y'))
    if blowing or burning:
        for angle in (45, -45):
            for y0, y1 in ((2, 16), (16, 30)):
                m.box((5.5, y0, 8), (10.5, y1, 8), 'oil_stream' if blowing else At('mech_lamp_flame', 0, 1, 4, 6),
                      rot=('y', angle, (8, 0, 8)), glow=15 if burning else 0, shade=not burning)
        if blowing:
            m.box((3, 0.1, 3), (13, 0.5, 13), 'oil_stream', skip=('down',))
    m.save()


derrick('oil_derrick')
derrick('oil_derrick_running', running=True)
derrick('oil_derrick_flowing', flowing=True)
derrick('oil_derrick_jacked', jack=True)
derrick('oil_derrick_jacked_running', jack=True, jack_running=True)
derrick('oil_derrick_blowing', blowing=True)
derrick('oil_derrick_burning', burning=True)
from model_kit.mech import facing_states as mech_facing_states  # noqa: E402

mech_facing_states('oil_derrick', {
    (('running', False), ('well', 'drilling')): 'oil_derrick',
    (('running', True), ('well', 'drilling')): 'oil_derrick_running',
    (('running', False), ('well', 'flowing')): 'oil_derrick_flowing',
    (('running', True), ('well', 'flowing')): 'oil_derrick_flowing',
    (('running', False), ('well', 'dead')): 'oil_derrick',
    (('running', True), ('well', 'dead')): 'oil_derrick',
    (('running', False), ('well', 'jacked')): 'oil_derrick_jacked',
    (('running', True), ('well', 'jacked')): 'oil_derrick_jacked_running',
    (('running', False), ('well', 'blowing')): 'oil_derrick_blowing',
    (('running', True), ('well', 'blowing')): 'oil_derrick_blowing',
    (('running', False), ('well', 'burning')): 'oil_derrick_burning',
    (('running', True), ('well', 'burning')): 'oil_derrick_burning'})
item_from_block('oil_derrick', gui=((30, 225, 0), (0, -2, 0), 0.45))

# ---------------------------------------------------------------- the steel vessels
CAST_IRON, WROUGHT, PLATE, STEEL, BRIGHT = ('fire/cast_iron', 'fire/wrought_iron', 'fire/boiler_plate', 'fire/steel',
                                            'fire/steel_bright')
FLANGE = 'deacon_flange'

# Separator: a horizontal drum on cradles; gas off the top, oil out the front, water from the belly.
m = Machine(PLATE)
for x in (2, 11.5):
    m.box(x, 0, 3, x + 2.5, 3.5, 13, CAST_IRON)
m.cyl('x', 8, 8, 5.4, 1, 15, PLATE, cap=WROUGHT, ends='b')
for x in (3.2, 7.4, 11.6):
    m.cyl('x', 8, 8, 5.6, x, x + 0.9, WROUGHT)
m.cyl('y', 8, 8, 1.2, 13.2, 15.4, WROUGHT).cyl('y', 8, 8, 1.8, 15.4, 16, WROUGHT, cap=FLANGE, fit=True)
m.cyl('z', 8, 8, 1.2, 0.5, 2.6, CAST_IRON).cyl('z', 8, 8, 1.8, 0, 0.5, WROUGHT, cap=FLANGE, fit=True)
m.cyl('y', 8, 8, 1, 0, 2.6, CAST_IRON)
m.box(6.5, 6.5, 1.6, 9.5, 9.5, 2.2, 'trim:brass', n='fit:sight_glass')
m.write('oil_separator')
machine_states('oil_separator', {'': 'oil_separator'})
item_from_block('oil_separator')

# Cracking still: a riveted drum over its own fire arch is the module's look for "batch and hot".
m = Machine(PLATE)
m.cyl('y', 8, 8, 5.9, 0, 11, PLATE)
for y in (1.5, 5, 8.5):
    m.cyl('y', 8, 8, 6.1, y, y + 0.9, WROUGHT)
m.cyl('y', 8, 8, 4.6, 11, 12.6, WROUGHT)
m.cyl('y', 8, 8, 1.4, 12.6, 15.2, CAST_IRON).cyl('y', 8, 8, 2, 15.2, 16, WROUGHT, cap=FLANGE, fit=True)
m.box(6.6, 3.5, 0.4, 9.4, 6.5, 1.2, 'trim:cast', n='fit:bolt')  # the manhole for the coke
m.cyl('z', 11.8, 3.2, 1, 1, 5, CAST_IRON).cyl('z', 11.8, 3.2, 1.6, 0.2, 1, WROUGHT, cap=FLANGE, fit=True)
m.write('cracking_still')
machine_states('cracking_still', {'': 'cracking_still'})
item_from_block('cracking_still')

# Hydrotreater: an upright bottle with the hydrogen flange at the side and the sour-gas pipe on top.
m = Machine(STEEL)
m.cyl('y', 8, 8, 5.2, 0, 10.5, STEEL, cap='fire/steel_plate', ends='b')
for y in (2, 7):
    m.cyl('y', 8, 8, 5.4, y, y + 0.8, WROUGHT)
m.cyl('y', 8, 8, 3.2, 10.5, 13, STEEL)
m.cyl('y', 8, 8, 1.2, 13, 15.3, WROUGHT).cyl('y', 8, 8, 1.8, 15.3, 16, WROUGHT, cap=FLANGE, fit=True)
m.cyl('x', 3.5, 5.5, 1, 11, 15.3, 'fire/copper').cyl('x', 3.5, 5.5, 1.7, 15.3, 16, WROUGHT, cap=FLANGE, fit=True)
m.box(6.8, 4, 1.8, 9.2, 6.8, 2.6, 'trim:brass', n='fit:gauge')
m.write('hydrotreater')
machine_states('hydrotreater', {'': 'hydrotreater'})
item_from_block('hydrotreater')

# Column: the reboiler is a full-height shell on a brick hearth; each tray a flanged ring with its draw spout.
m = Machine(PLATE)
m.box(0.5, 0, 0.5, 15.5, 4, 15.5, 'fire/soot_brick')
m.cyl('y', 8, 8, 6.4, 4, 15, PLATE)
for y in (6, 10.5):
    m.cyl('y', 8, 8, 6.6, y, y + 0.9, WROUGHT)
m.cyl('y', 8, 8, 6.9, 15, 16, WROUGHT)
m.cyl('z', 8, 6, 1.4, 0.4, 2.5, CAST_IRON).cyl('z', 8, 6, 2, 0, 0.4, WROUGHT, cap=FLANGE, fit=True)
m.write('column_reboiler')
machine_states('column_reboiler', {'': 'column_reboiler'})
item_from_block('column_reboiler')

m = Machine(PLATE)
m.cyl('y', 8, 8, 6.4, 1, 15, PLATE)
m.cyl('y', 8, 8, 6.9, 0, 1, WROUGHT)
m.cyl('y', 8, 8, 6.9, 15, 16, WROUGHT)
m.cyl('y', 8, 8, 6.6, 7.5, 8.5, WROUGHT)
m.cyl('z', 8, 4, 1, 0.4, 2.2, CAST_IRON).cyl('z', 8, 4, 1.6, 0, 0.4, WROUGHT, cap=FLANGE, fit=True)
m.box(6.8, 10, 1.2, 9.2, 12.8, 2, 'trim:brass', n='fit:sight_glass')
m.write('column_tray')
machine_states('column_tray', {'': 'column_tray'})
item_from_block('column_tray')

# Oil burner: a squat pot with the spray nozzle out the front.
m = Machine(CAST_IRON)
m.cyl('y', 8, 8, 4.4, 0, 7.5, CAST_IRON, cap='fire/cast_iron_ribbed', ends='b')
m.cyl('z', 8, 4.5, 2, 1.5, 4, CAST_IRON).cyl('z', 8, 4.5, 1, 0, 1.5, 'fire/copper')
m.cyl('y', 8, 8, 1, 7.5, 9, 'trim:brass').handwheel('y', 8, 8, 2, 9, 'trim:paint')
m.write('oil_burner')
machine_states('oil_burner', {'': 'oil_burner'})
item_from_block('oil_burner')

# Kerosene lamp: brass font, a waist, the glass chimney; lit, a flame behind the glass.
for lit in (False, True):
    m = Machine('mech_brass_boards', render='cutout')
    m.cyl('y', 8, 8, 2.8, 0, 1, 'trim:brass')
    m.cyl('y', 8, 8, 2.2, 1, 4.5, 'mech_brass_boards')
    m.cyl('y', 8, 8, 1.4, 4.5, 5.5, 'trim:brass')
    if lit:
        m.flame(8, 2.2, 3.2, 5.5, 8.5)
    m.cyl('y', 8, 8, 1.8, 5.5, 10.5, 'trim:glass')
    m.cyl('y', 8, 8, 1.1, 10.5, 12, 'trim:glass')
    m.box(10.2, 1.5, 7.6, 12.4, 2.6, 8.4, 'trim:brass')  # the winder key
    m.write('kerosene_lamp' + '_lit' * lit)
states('kerosene_lamp', {f'facing={facing},lit={str(lit).lower()}': variant('kerosene_lamp' + '_lit' * lit, y=turn)
                         for lit in (False, True)
                         for facing, turn in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()})
item_from_block('kerosene_lamp', gui=((30, 225, 0), (0, 1.5, 0), 1.0))

# Kerosene heater: a drum with a mica window that glows.
for lit in (False, True):
    m = Machine(CAST_IRON, render='cutout')
    m.box(2, 0, 2, 14, 1, 14, CAST_IRON)
    m.cyl('y', 8, 8, 5, 1, 9.5, 'fire/cast_iron_ribbed')
    m.cyl('y', 8, 8, 4.2, 9.5, 10.5, 'trim:brass')
    m.cyl('y', 8, 8, 3.4, 10.5, 11, CAST_IRON)
    m.box(5.5, 2.5, 2.4, 10.5, 7, 3.2, 'fire/embers' if lit else 'trim:black', glow=13 if lit else 0)
    m.write('kerosene_heater' + '_lit' * lit)
states('kerosene_heater', {f'facing={facing},lit={str(lit).lower()}': variant('kerosene_heater' + '_lit' * lit, y=turn)
                           for lit in (False, True)
                           for facing, turn in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()})
item_from_block('kerosene_heater', gui=((30, 225, 0), (0, 1, 0), 0.8))

# ---------------------------------------------------------------- loot
for name in ['oil_derrick', 'oil_separator', 'cracking_still', 'hydrotreater', 'column_reboiler', 'column_tray',
             'oil_burner', 'kerosene_lamp', 'kerosene_heater', 'asphalt_road', 'gas_sandstone']:
    drops_self(name)
block_loot('oil_sandstone', [pool('oil_sand', [{'condition': 'minecraft:survives_explosion'}], count=2)])
block_loot('natural_asphalt', [pool('asphalt', [{'condition': 'minecraft:survives_explosion'}], count=3)])
block_loot('gas_seep', [])

# ---------------------------------------------------------------- tags
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in [
    'oil_sandstone', 'gas_sandstone', 'asphalt_road', 'oil_separator', 'cracking_still', 'hydrotreater',
    'column_reboiler', 'column_tray', 'oil_burner', 'kerosene_heater', 'kerosene_lamp']], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:natural_asphalt', 'trtr:gas_seep'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:oil_derrick'], 'minecraft')
tag('block', 'liquid_ports', [f'trtr:{name}' for name in [
    'oil_derrick', 'oil_separator', 'cracking_still', 'hydrotreater', 'oil_burner', 'column_reboiler', 'column_tray']])
tag('block', 'gas_outlets', [f'trtr:{name}' for name in [
    'oil_derrick', 'oil_separator', 'cracking_still', 'hydrotreater', 'column_tray']])
tag('block', 'firedamp_source', ['trtr:gas_sandstone'])
tag('block', 'open_flames', ['trtr:kerosene_lamp', 'trtr:kerosene_heater', 'trtr:gas_seep'])
tag('block', 'settler/road/paved', ['trtr:asphalt_road'])
# 油断路器的绝缘油：轻润滑油段凝成的矿物油（com.trtr.grid 的开关认这个标签）
tag('item', 'insulating_oil', ['trtr:mineral_oil'])

# ---------------------------------------------------------------- worldgen: the oil field
# An anticline trap in sedimentary rock: a gas cap over the oil leg, deep, with asphalt and burning
# seeps at the surface. Fields are deliberately far out and rich (docs/015: few and large).
write('data/trtr/trtr/deposit/oil_field.json', {
    'frequency': 0.12, 'host': ['sandstone', 'shale', 'limestone'], 'min_origin_distance': 900,
    'shape': {'type': 'lens', 'radius': [18, 30], 'thickness': [10, 16]}, 'top': [25, 45],
    'zones': [
        {'name': 'gas_cap', 'from': 0, 'to': 4, 'ores': [{'block': 'trtr:gas_sandstone'}]},
        {'name': 'oil', 'from': 4, 'ores': [{'block': 'trtr:oil_sandstone'}]}],
    'indicators': {
        'float': {'block': 'trtr:natural_asphalt', 'radius': 4, 'density': 0.012},
        'plant': {'block': 'trtr:gas_seep', 'radius': 4, 'density': 0.01}}})

# ---------------------------------------------------------------- economy
# Seed values: what has no recipe comes from the ground or the still. Substances per mol.
write('data/trtr/trtr/economy/petroleum.json', {'values': {
    'trtr:oil_sand': {'0': 0.6, '9': 0.25},
    'trtr:oil_sandstone': {'0': 0.8, '9': 0.35},
    'trtr:gas_sandstone': {'0': 0.5, '9': 0.2},
    'trtr:natural_asphalt': {'0': 3.0, '9': 1.4},
    'trtr:gas_seep': {'0': 1.0, '9': 0.5},
    'trtr:asphalt': {'0': 1.2, '9': 0.5},
    'trtr:paraffin_wax': {'0': 2.0, '9': 0.9},
    'trtr:mineral_oil': {'0': 2.0, '9': 0.9},
    '~octane': {'0': 0.30, '9': 0.12},
    '~dodecane': {'0': 0.40, '9': 0.16},
    '~hexadecane': {'0': 0.40, '9': 0.16},
    '~icosane': {'0': 0.60, '9': 0.25},
    '~pentacosane': {'0': 0.50, '9': 0.22},
    '~bitumen': {'0': 1.0, '9': 0.45},
    '~methane': {'0': 0.05, '9': 0.02},
    '~ethane': {'0': 0.08, '9': 0.03},
    '~propane': {'0': 0.10, '9': 0.04},
    '~butane': {'0': 0.12, '9': 0.05},
    '~ethylene': {'0': 0.20, '9': 0.09},
    '~propylene': {'0': 0.20, '9': 0.09},
    '~butadiene': {'0': 0.30, '9': 0.14}}})

# ---------------------------------------------------------------- translations
lang({
    'block.trtr.oil_sandstone': ('含油砂岩', 'Oil Sandstone'),
    'block.trtr.gas_sandstone': ('含气砂岩', 'Gas Sandstone'),
    'block.trtr.natural_asphalt': ('天然沥青', 'Natural Asphalt'),
    'block.trtr.gas_seep': ('气苗', 'Gas Seep'),
    'block.trtr.asphalt_road': ('沥青路面', 'Asphalt Road'),
    'block.trtr.oil_derrick': ('钻井井架', 'Oil Derrick'),
    'block.trtr.oil_separator': ('油气分离器', 'Oil-Gas Separator'),
    'block.trtr.cracking_still': ('裂化釜', 'Cracking Still'),
    'block.trtr.hydrotreater': ('加氢精制器', 'Hydrotreater'),
    'block.trtr.column_reboiler': ('分馏塔釜', 'Column Reboiler'),
    'block.trtr.column_tray': ('分馏塔板', 'Column Tray'),
    'block.trtr.oil_burner': ('燃油喷嘴', 'Oil Burner'),
    'block.trtr.kerosene_lamp': ('煤油灯', 'Kerosene Lamp'),
    'block.trtr.kerosene_heater': ('煤油炉', 'Kerosene Heater'),
    'item.trtr.drill_pipe': ('钻杆', 'Drill Pipe'),
    'item.trtr.drill_bit': ('钻头', 'Drill Bit'),
    'item.trtr.pump_jack': ('磕头机', 'Pump Jack'),
    'item.trtr.oil_can': ('油壶', 'Oil Can'),
    'item.trtr.paraffin_wax': ('石蜡', 'Paraffin Wax'),
    'item.trtr.mineral_oil': ('矿物油', 'Mineral Oil'),
    'item.trtr.asphalt': ('沥青', 'Asphalt'),
    'item.trtr.oil_sand': ('油砂', 'Oil Sand'),
    # substances
    'substance.trtr.ethane': ('乙烷', 'Ethane'),
    'substance.trtr.propane': ('丙烷', 'Propane'),
    'substance.trtr.butane': ('丁烷', 'Butane'),
    'substance.trtr.ethylene': ('乙烯', 'Ethylene'),
    'substance.trtr.propylene': ('丙烯', 'Propylene'),
    'substance.trtr.butadiene': ('丁二烯', 'Butadiene'),
    'substance.trtr.octane': ('辛烷（汽油段）', 'Octane (petrol cut)'),
    'substance.trtr.dodecane': ('十二烷（煤油段）', 'Dodecane (kerosene cut)'),
    'substance.trtr.hexadecane': ('十六烷（柴油段）', 'Hexadecane (gas-oil cut)'),
    'substance.trtr.icosane': ('二十烷（润滑油段）', 'Icosane (lube cut)'),
    'substance.trtr.pentacosane': ('二十五烷（蜡）', 'Pentacosane (wax)'),
    'substance.trtr.bitumen': ('沥青质', 'Bitumen'),
    'substance.trtr.benzothiophene': ('苯并噻吩（硫）', 'Benzothiophene (sulfur)'),
    'substance.trtr.ethylbenzene': ('乙苯', 'Ethylbenzene'),
    # reactions
    'reaction.trtr.cracking_hexadecane': ('十六烷热裂化', 'Thermal cracking of hexadecane'),
    'reaction.trtr.cracking_icosane': ('二十烷热裂化', 'Thermal cracking of icosane'),
    'reaction.trtr.cracking_pentacosane': ('蜡的热裂化', 'Thermal cracking of wax'),
    'reaction.trtr.cat_cracking_hexadecane': ('十六烷催化裂化', 'Catalytic cracking of hexadecane'),
    'reaction.trtr.cat_cracking_icosane': ('二十烷催化裂化', 'Catalytic cracking of icosane'),
    'reaction.trtr.coking_bitumen': ('沥青焦化', 'Coking of bitumen'),
    'reaction.trtr.hydrodesulfurization': ('加氢脱硫', 'Hydrodesulfurization'),
    # messages
    'message.trtr.derrick_no_bit': ('钻深 %s 格：钻头磨秃了，装一只新钻头', 'Bored %s blocks: the bit is worn out, fit a new one'),
    'message.trtr.derrick_no_pipe': ('钻深 %s 格：钻杆不够（已装 %s 支，一支接 8 格）', 'Bored %s blocks: out of pipe (%s joints aboard, one joint per 8 blocks)'),
    'message.trtr.derrick_no_mud': ('钻深 %s 格：泥浆没了，岩屑把钻卡死了——灌泥浆', 'Bored %s blocks: no mud, the cuttings have seized the bit — pump in mud'),
    'message.trtr.derrick_drilling': ('钻深 %s 格 · 泥浆 %s mB，比重 %s', 'Bored %s blocks · mud %s mB, s.g. %s'),
    'message.trtr.derrick_flowing': ('井深 %s 格，自喷 %s mB/s · 罐里 %s mB', 'Well %s blocks, flowing %s mB/s · %s mB in the tank'),
    'message.trtr.derrick_dead': ('井深 %s 格：不再自喷。装上磕头机接着抽（罐里 %s mB）', 'Well %s blocks: the flow has died. Fit the pump jack to go on (%s mB in the tank)'),
    'message.trtr.derrick_jacked': ('井深 %s 格，磕头机抽油中 · 罐里 %s mB', 'Well %s blocks, the jack is pumping · %s mB in the tank'),
    'message.trtr.derrick_exhausted': ('井深 %s 格：采空了（罐里还有 %s mB）', 'Well %s blocks: worked out (%s mB left in the tank)'),
    'message.trtr.derrick_blowing': ('井喷！压井要比重 ≥ %s 的泥浆 %s mB（已灌 %s）——离明火远点',
                                     'Blowout! Killing it takes %s mB of mud at s.g. %s or better (%s in) — keep every flame away'),
    'message.trtr.derrick_burning': ('井喷着火了：泥浆灌不进去。在井边放一炮把火炸灭，再压井',
                                     'The well is afire: mud will not go in. Set off a charge beside it to snuff the flame, then kill it'),
    'message.trtr.separator': ('油层 %s mB · 水层 %s mB', 'Oil %s mB · water %s mB'),
    'message.trtr.cracking_still': ('釜内 %s mB，%s K · 催化剂 %s mol，焦 %s mol', 'Charge %s mB at %s K · catalyst %s mol, coke %s mol'),
    'message.trtr.cracking_fouled': ('釜内 %s mB，%s K · 催化剂糊满了焦（%s mol 上积了 %s mol）：蹲下空手掏出来',
                                     'Charge %s mB at %s K · the clay is coked up (%s mol under %s mol of coke): sneak-use to rake it out'),
    'message.trtr.hydrotreater': ('油 %s mB · 氢 %s mol · %s K', 'Oil %s mB · hydrogen %s mol · %s K'),
    'message.trtr.hydrotreater_sweet': ('油 %s mB，脱净了硫 · 氢 %s mol · %s K', 'Oil %s mB, sweetened · hydrogen %s mol · %s K'),
    'message.trtr.oil_burner': ('罐里 %s mB 燃油', '%s mB of fuel oil in the pot'),
    'message.trtr.burner_no_boiler': ('旁边没有点着的锅炉', 'No lit boiler beside it'),
    'message.trtr.kerosene_burner': ('煤油 %s mB', 'Kerosene %s mB'),
    'message.trtr.kerosene_sour': ('煤油 %s mB——含硫，烧起来冒黑烟', 'Kerosene %s mB — sour, it burns with black smoke'),
    'message.trtr.kerosene_empty': ('没有油：添四分之一罐煤油', 'No oil: pour in a quarter jar of kerosene'),
    'message.trtr.column_reboiler': ('釜液 %s mB，%s K · 上面 %s 节塔板', 'Bottoms %s mB at %s K · %s trays above'),
    'message.trtr.column_tray': ('板上 %s mB · %s', 'On the tray %s mB · %s'),
    'message.trtr.column_tray_empty': ('还没有馏分', 'nothing condensed yet'),
    'message.trtr.oil_can_empty': ('油壶空了：到装润滑油的罐上灌', 'The can is empty: fill it at a tank of lubricating oil'),
    'message.trtr.oil_can_not_lube': ('这里没有润滑油', 'No lubricating oil here'),
    'message.trtr.oil_can_filled': ('灌满了：%s mB', 'Filled: %s mB'),
    'message.trtr.oiled': ('注过油了：这件传动一天内损耗减半（壶里还有 %s mB）', 'Oiled: this gear loses half as much for a day (%s mB left in the can)'),
    # tooltips
    'tooltip.trtr.oil_derrick': ('接钻杆、装钻头、灌泥浆，2 kW 往下钻。钻开油层时泥浆压不住就是井喷',
                                 'Load pipe, fit a bit, pour mud, and 2 kW sinks the hole. Strike the pay with light mud and the well blows out'),
    'tooltip.trtr.oil_separator': ('采出液在这里分家：气走顶上的管，盐水沉进正下方的容器，油走侧面的管道',
                                   'The produced fluid parts here: gas off the top, brine into the vessel below, oil out by pipe'),
    'tooltip.trtr.cracking_still': ('620 K 把重油断成汽油和烯烃气；装进烧过的黏土 570 K 就走，出得更多',
                                    'At 620 K heavy oil breaks into petrol and olefin gas; charged with burnt clay it goes at 570 K and yields more'),
    'tooltip.trtr.hydrotreater': ('600 K 下通氢，硫变成硫化氢从顶上出去，煤油才点得干净',
                                  'Hydrogen at 600 K takes the sulfur out as hydrogen sulfide; only then does kerosene burn clean'),
    'tooltip.trtr.column_reboiler': ('下面烧火，上面摞塔板：进料按沸点一次切成几段，煤焦油也使得',
                                     'Fire below, trays above: one pass cuts the feed by boiling point — coal tar works too'),
    'tooltip.trtr.column_tray': ('摞在塔釜上，至多八节；每节的侧口接自己那段馏分',
                                 'Stack on the reboiler, eight at most; each tray draws its own cut at the side'),
    'tooltip.trtr.oil_burner': ('挨着点着的锅炉：每秒喷 2 mB 油进炉膛', 'Beside a lit boiler: sprays 2 mB of oil a second into the fire'),
    'tooltip.trtr.kerosene_lamp': ('亮度 14，一罐煤油烧四个游戏小时；含硫的煤油冒黑烟。是明火',
                                   'Light 14; a quarter jar burns four game hours. Sour kerosene smokes. A naked flame'),
    'tooltip.trtr.kerosene_heater': ('顶上架容器就是火：不用砌灶就能蒸煮。是明火',
                                     'A fire for whatever vessel stands on it: no hearth to build. A naked flame'),
    'tooltip.trtr.drill_pipe': ('一支接 8 格：右键装进井架', 'One joint reaches 8 blocks: use on the derrick to load it'),
    'tooltip.trtr.drill_bit': ('牙轮钻头，磨 40 格', 'A roller bit, good for 40 blocks'),
    'tooltip.trtr.pump_jack': ('装在不再自喷的井上，接轴抽油', 'Fit it on a dead well and drive it by shaft'),
    'tooltip.trtr.oil_can': ('装润滑油，往轴承和齿轮箱上注：损耗减半，管一天', 'Lubricating oil for bearings and gearboxes: half the loss, for a day'),
    'tooltip.trtr.oil_can_level': ('壶里还有 %s mB', '%s mB left in the can'),
    'tooltip.trtr.paraffin_wax': ('和线捻在一起就是蜡烛', 'Twist it round a string for candles'),
    'tooltip.trtr.mineral_oil': ('润滑油段在罐底凝成的膏：灌进油断路器当绝缘油', 'The lube cut set in the tank bottom: fills the oil breaker as insulating oil'),
    'tooltip.trtr.asphalt': ('和砾石拌成沥青路面；防水', 'Mix with gravel for road metal; waterproof'),
    'tooltip.trtr.oil_sand': ('裹着沥青的砂：丢进裂化釜干馏', 'Sand bound with bitumen: retort it in the cracking still'),
    'tooltip.trtr.gas_seep': ('打火石点着就一直烧；油气藏的地表标志', 'Light it and it burns for good; the surface sign of an oil trap'),
    'tooltip.trtr.natural_asphalt': ('油苗风化剩下的沥青；跟着它找油田', 'Asphalt left where oil seeped and weathered; follow it to the field'),
})
lang({
    'compat.trtr.category.petroleum': ('石油', 'Petroleum'),
    'compat.trtr.cond.derrick': ('钻机 %s kW，满功率每格 %s 秒；钻杆一支接 8 格，钻头磨 40 格',
                                 '%s kW at the rotary table, %s seconds a block at full power; a pipe joint per 8 blocks, a bit lasts 40'),
    'compat.trtr.cond.mud_holds': ('泥浆比重：普通油藏要 ≥ %s，超压气顶要 ≥ %s（加重晶石粉）——压不住就井喷',
                                   'Mud weight: s.g. %s for a normal trap, %s over a gas cap (add barite) — lighter mud means a blowout'),
    'compat.trtr.cond.separator': ('静置分层，每秒 %s mB：气走顶上的管，盐水沉进正下方的容器，油走侧面',
                                   'Settling at %s mB a second: gas off the top, brine into the vessel below, oil out at the side'),
    'compat.trtr.cond.batch_still': ('甑按沸点一种种出来；沸点差 %s K 以内的分不开，砌三节柱缩到 %s K',
                                     'The still boils one cut after another; boilers within %s K come over together, three column sections cut that to %s K'),
    'compat.trtr.cond.column': ('塔釜加至多 %s 节塔板，顶温 %s K：每节收自己温度带里的那段，一次全出',
                                'Up to %s trays on the reboiler, %s K at the top: each tray draws its own range, all cuts at once'),
    'compat.trtr.cond.column_sulfur': ('硫（苯并噻吩，沸点 %s K）紧挨着煤油（%s K）：塔分不走它，要加氢',
                                       'The sulfur (benzothiophene, boiling at %s K) rides beside kerosene (%s K): no tower parts them, only hydrogen'),
    'compat.trtr.cond.cracking': ('%s K 以上长链断成汽油和烯烃气；烯烃接储气柜留给聚合物',
                                  'Above %s K the long chains break into petrol and olefin gas; hold the olefins for the polymers to come'),
    'compat.trtr.cond.cat_coke': ('焦炭糊在黏土上，到催化剂的 %s 倍就失效：蹲下空手掏出来',
                                  'Coke fouls the clay; at %s times the catalyst it is done — sneak-use to rake it out'),
    'compat.trtr.cond.hydrotreat': ('%s K 下通氢，每份硫用 %s 份氢；硫化氢从顶上送酸厂',
                                    'Hydrogen at %s K, %s parts to one of sulfur; the hydrogen sulfide goes off the top to the acid works'),
    'compat.trtr.cond.tank_bottoms': ('矿物油（熔点 %s K）和蜡（%s K）常温下凝在罐底，连同沥青空手刮出',
                                      'Mineral oil (melting at %s K) and wax (%s K) set in the tank bottom; scrape them out with the asphalt'),
    'compat.trtr.cond.burner': ('每秒 %s mB 油雾喷进旁边点着的锅炉；含硫的油烧出二氧化硫',
                                '%s mB of oil mist a second into the lit boiler beside it; sour oil burns to sulfur dioxide'),
    'compat.trtr.cond.kerosene': ('灯每分钟 %s mB、炉 %s mB；硫超过 %s%% 就冒黑烟放二氧化硫',
                                  'The lamp takes %s mB a minute, the heater %s; over %s%% sulfur it smokes and gives off sulfur dioxide'),
    'compat.trtr.cond.oiled': ('注过油的轴承和齿轮损耗少 %s%%，管一个游戏日；一壶注 %s 次',
                               'An oiled bearing or gear loses %s%% less for a game day; one can gives %s oilings'),
})
print('Petroleum data generated.')

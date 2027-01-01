"""Rubber and plastics (docs/046): tapping and the rubber dandelion, acid coagulation, calendering,
vulcanising (1839) and carbon black; Buna, high-pressure polythene (1933), carbide-route PVC and PTFE (1938);
the extruder and the calender, insulated cable, tyres, polymer vessels and pipe — recipes, models, loot,
tags, economy, trader goods, translations."""
from model_kit.fire import Model as Machine, facing_states as machine_states
from model_kit.mech import facing_states as mech_facing_states, item_from_block
from model_kit.world import block_item, block_model, cuboid, multipart, one_state, ring, round_ring, round_solid, FACING_ANY
from trtr_gen import (block_loot, drops_self, item_model, lang, liquid_levels, overlay_states, pool, shaped, shapeless,
                      state_is, tag, unlock, write)

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]

# ---------------------------------------------------------------- recipes
# Selection, not magic: pick the milky one in four dandelions — how kok-saghyz was really bred out of a weed.
shapeless('kok_saghyz_seeds', ['minecraft:dandelion'] * 4)
# Goods cut and stitched from cured stock; shaping before the cure is the hand version of moulding.
shapeless('solid_tyre', ['vulcanised_rubber', 'vulcanised_rubber', 'vulcanised_rubber', 'iron_plate'])
shapeless('green_tyre', ['reinforced_rubber', 'reinforced_rubber', 'rubberised_fabric', 'rubberised_fabric'])
# The synthetic tyres: SBR carcass goes through the press like the natural one; the stopgap sodium-rubber
# tyre is built by hand like the solid tyre — nobody tooled a press line for a rubber this poor.
shapeless('sbr_green_tyre', ['sbr_tread', 'sbr_tread', 'rubberised_fabric', 'rubberised_fabric'])
shapeless('buna_tyre', ['buna_tread', 'buna_tread', 'rubberised_fabric', 'iron_plate'])
shapeless('gasket', ['vulcanised_rubber'], count=4)
shapeless('rubber_belt', ['rubberised_fabric', 'rubberised_fabric', 'rubberised_fabric'])
shapeless('rubber_gloves', ['vulcanised_rubber', 'cloth'])
shapeless('rubber_boots', ['vulcanised_rubber', 'vulcanised_rubber', 'cloth'])
shapeless('rubber_apron', ['rubberised_fabric', 'rubberised_fabric'])
shapeless('coil_former', ['ebonite'], count=2)
shaped('film_sheet', ['FF', 'FF'], {'F': 'film'}, count=4)
shaped('plastic_pail', ['P P', ' P '], {'P': 'polyethylene'})
shaped('plastic_tank', ['PPP', 'P P', 'PPP'], {'P': 'polyethylene'})
# Hard polythene: the blow-moulded drum's ancestor and the tank that takes hot liquor (soft PE softens at 350 K).
shaped('plastic_drum', ['P P', 'P P', 'PPP'], {'P': 'hdpe'})
shaped('hdpe_tank', ['PPP', 'P P', 'PPP'], {'P': 'hdpe'})
shapeless('ptfe_lined_tank', ['iron_tank', 'ptfe_sheet', 'ptfe_sheet'])
# The works themselves: iron, pipes and rolls of the steam age; the autoclave's thick shell is iron blocks,
# like the ammonia converter it borrows its compressor from.
# The fibres (docs/046): rope, line and belting are cut and laid up from drawn yarn and woven cloth.
shapeless('nylon_rope', ['nylon_yarn', 'nylon_yarn', 'nylon_yarn'])
# One nylon line replaces three hemp lines: the strength ratio is real; cutting it down is how you spend it.
shapeless('rope_from_nylon', ['nylon_rope'], output='rope', count=3)
shaped('nylon_fishing_rod', ['  S', ' SY', 'S Y'], {'S': 'minecraft:stick', 'Y': 'nylon_yarn'})
# Belting: plies of nylon cloth in raw rubber, cured in use like the real cord belt.
shapeless('nylon_belt', ['nylon_cloth', 'nylon_cloth', 'rubber_sheet'])
shaped('conveyor_belt_from_nylon', ['LLL', 'IRI'], {'L': 'nylon_cloth', 'I': 'iron_plate', 'R': 'wooden_gear'},
       output='conveyor_belt')
# The nylon-cord carcass under the SBR tread: the heavy-duty tyre of 1947 on.
shapeless('nylon_green_tyre', ['sbr_tread', 'sbr_tread', 'nylon_cloth', 'nylon_cloth'])
shaped('vulcanising_pan', ['IPI', 'III'], {'I': 'iron_plate', 'P': 'iron_pipe'})
shaped('autoclave', ['IPI', 'IGI', 'III'], {'I': 'minecraft:iron_block', 'P': 'iron_pipe', 'G': 'gas_pipe'})
shaped('soot_channel', ['III', 'P P'], {'I': 'iron_plate', 'P': 'iron_pipe'})
shaped('extruder', ['IGI', 'PSI'], {'I': 'iron_plate', 'G': 'gearbox', 'P': 'iron_pipe', 'S': 'lead_screw'})
shaped('calender', ['RRI', 'RRI', 'GII'], {'R': 'mill_roll', 'I': 'iron_plate', 'G': 'gearbox'})
for recipe, ingredient in {
        'kok_saghyz_seeds': 'minecraft:dandelion', 'solid_tyre': 'vulcanised_rubber', 'green_tyre': 'reinforced_rubber',
        'gasket': 'vulcanised_rubber', 'rubber_belt': 'rubberised_fabric', 'rubber_gloves': 'vulcanised_rubber',
        'rubber_boots': 'vulcanised_rubber', 'rubber_apron': 'rubberised_fabric', 'coil_former': 'ebonite',
        'film_sheet': 'film', 'plastic_pail': 'polyethylene', 'plastic_tank': 'polyethylene',
        'ptfe_lined_tank': 'ptfe_sheet', 'vulcanising_pan': 'iron_plate', 'autoclave': 'gas_pipe',
        'soot_channel': 'iron_pipe', 'extruder': 'gearbox', 'calender': 'mill_roll',
        'sbr_green_tyre': 'sbr_tread', 'buna_tyre': 'buna_tread',
        'plastic_drum': 'hdpe', 'hdpe_tank': 'hdpe',
        'nylon_rope': 'nylon_yarn', 'rope_from_nylon': 'nylon_rope', 'nylon_fishing_rod': 'nylon_yarn',
        'nylon_belt': 'nylon_cloth', 'conveyor_belt_from_nylon': 'nylon_cloth',
        'nylon_green_tyre': 'nylon_cloth'}.items():
    unlock(recipe, ingredient)

# ---------------------------------------------------------------- item models
for name in ['kok_saghyz_seeds', 'rubber_root', 'crushed_rubber_root', 'rubber_coagulum', 'rubber_sheet',
             'vulcanised_rubber', 'reinforced_rubber', 'ebonite', 'carbon_black', 'rubberised_fabric', 'rubber_hose',
             'gasket', 'rubber_belt', 'solid_tyre', 'green_tyre', 'pneumatic_tyre', 'rubber_gloves', 'rubber_boots',
             'rubber_apron', 'polyethylene', 'pvc_resin', 'ptfe_resin', 'buna_rubber', 'film', 'coil_former',
             'ptfe_sheet', 'sbr_rubber', 'sbr_tread', 'buna_tread', 'sbr_green_tyre', 'sbr_tyre', 'buna_tyre', 'hdpe',
             'adipic_acid', 'nylon_chips', 'nylon_filament', 'nylon_yarn', 'nylon_cloth', 'nylon_rope', 'nylon_belt',
             'nylon_green_tyre', 'nylon_tyre', 'terephthalic_acid', 'phenylenediamine', 'ppta_resin',
             'aramid_yarn', 'aramid_cloth']:
    item_model(name)
item_model('nylon_fishing_rod', parent='minecraft:item/handheld_rod')

# ---------------------------------------------------------------- the tapped trunk and the crop
# A dry panel (over-tapped, life.Woodland) shows its grey crust whether or not the cup still holds some.
for suffix, description in (('', 'cut, empty cup'), ('_ready', 'cut, cup full of white latex'), ('_dry', 'a dry grey panel, nothing runs')):
    block_model('tapped_jungle_log' + suffix, [cuboid([0, 0, 0], [16, 16, 16], {'north': 'cut', 'side': 'side', 'end': 'end'})],
                {'cut': 'tapped_jungle_log' + suffix, 'side': 'minecraft:block/jungle_log', 'end': 'minecraft:block/jungle_log_top'})
write('assets/trtr/blockstates/tapped_jungle_log.json', {'variants': {
    f'facing={facing},ready={str(ready).lower()},dry={str(dry).lower()}':
        {'model': f'trtr:block/tapped_jungle_log' + ('_dry' if dry else '_ready' if ready else ''), 'y': turn}
    for dry in (False, True) for ready in (False, True) for facing, turn in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items()}})
block_loot('tapped_jungle_log', [pool('minecraft:jungle_log', SURVIVES)])

STAGE_OF_AGE = [0, 0, 1, 1, 2, 2, 2, 3]
for stage in range(4):
    write(f'assets/trtr/models/block/kok_saghyz_stage{stage}.json', {
        'parent': 'minecraft:block/crop', 'render_type': 'minecraft:cutout',
        'textures': {'crop': f'trtr:block/kok_saghyz_stage{stage}'}})
write('assets/trtr/blockstates/kok_saghyz.json', {'variants': {
    f'age={age}': {'model': f'trtr:block/kok_saghyz_stage{STAGE_OF_AGE[age]}'} for age in range(8)}})


def counted(name, low, high, conditions=None):
    entry = {'type': 'minecraft:item', 'name': 'trtr:' + name, 'functions': [
        {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': low, 'max': high}}]}
    result = {'rolls': 1, 'entries': [entry]}
    if conditions:
        result['conditions'] = conditions
    return result


RIPE = [state_is('kok_saghyz', age=7)]
block_loot('kok_saghyz', [pool('kok_saghyz_seeds'), counted('rubber_root', 2, 3, RIPE), counted('kok_saghyz_seeds', 0, 2, RIPE)])

# ---------------------------------------------------------------- the works (shared textures: fire/*, trim:*)
CAST_IRON, WROUGHT, PLATE, STEEL = 'fire/cast_iron', 'fire/wrought_iron', 'fire/boiler_plate', 'fire/steel'
FLANGE = 'deacon_flange'

# Vulcanising pan: a squat jacketed kettle, bolted dome lid, the steam union at the back.
m = Machine(PLATE)
m.cyl('y', 8, 8, 7, 0, 3, CAST_IRON)
m.cyl('y', 8, 8, 6.4, 3, 9, PLATE)
m.cyl('y', 8, 8, 6.6, 4, 5, WROUGHT)
m.cyl('y', 8, 8, 5.2, 9, 11.4, WROUGHT)
m.box(6.8, 11.4, 6.8, 9.2, 12.4, 9.2, 'trim:cast', n='fit:bolt')
m.cyl('z', 8, 6, 1, 13.4, 16, CAST_IRON)
m.handwheel('y', 8, 8, 2.4, 12.4, 'trim:paint')
m.write('vulcanising_pan')
machine_states('vulcanising_pan', {'': 'vulcanising_pan'})
item_from_block('vulcanising_pan')

# Autoclave: a small, very thick bottle; the charging flange at the top, the burst disc and gauge in front.
m = Machine(STEEL)
m.cyl('y', 8, 8, 4.4, 0, 2, CAST_IRON)
m.cyl('y', 8, 8, 5, 2, 11, STEEL, cap='fire/steel_plate', ends='b')
for y in (3, 8.4):
    m.cyl('y', 8, 8, 5.4, y, y + 1.2, WROUGHT)
m.cyl('y', 8, 8, 2.4, 11, 13.6, STEEL)
m.cyl('y', 8, 8, 3.2, 13.6, 16, WROUGHT, cap=FLANGE, fit=True)
m.box(6.6, 4.5, 2.4, 9.4, 7.3, 3.2, 'trim:brass', n='fit:gauge')
m.cyl('x', 3.6, 6, 0.9, 11.8, 16, CAST_IRON)
m.write('autoclave')
machine_states('autoclave', {'': 'autoclave'})
item_from_block('autoclave')

# Soot channel: a long iron channel roof on legs over a burner bar; soot caked on the underside.
m = Machine(CAST_IRON)
m.box(0, 8, 2.5, 16, 10, 13.5, CAST_IRON, d='fire/soot_brick')
m.box(0, 10, 7, 16, 11.4, 9, CAST_IRON)
for x in (1, 13):
    m.box(x, 0, 3.5, x + 2, 8, 5.5, CAST_IRON)
    m.box(x, 0, 10.5, x + 2, 8, 12.5, CAST_IRON)
m.cyl('x', 4, 8, 1.1, 0, 16, WROUGHT)
for x in (2.5, 5.5, 8.5, 11.5, 14.5):
    m.box(x - 0.4, 4.8, 7.6, x + 0.4, 6.8, 8.4, 'fire/embers', glow=True, flat=True)
m.write('soot_channel')
machine_states('soot_channel', {'': 'soot_channel'})
item_from_block('soot_channel')


def extruder_model(name, running):
    spin = 'look/spin/' if running else ''
    m = Machine(CAST_IRON)
    m.box(1, 0, 3, 5, 9, 13, CAST_IRON)                       # the gear end
    m.cyl('z', 8, 5, 3.4, 2, 14, PLATE, cap=WROUGHT, ends='b')  # the barrel
    for z in (3.5, 8):
        m.cyl('z', 8, 5, 3.6, z, z + 0.9, WROUGHT)
    m.cyl('z', 8, 5, 1.6, 0, 2, spin + CAST_IRON)             # the die head
    m.box(6, 9, 7, 10, 14, 11, WROUGHT, u='fire/soot_brick')  # the hopper
    m.cyl('x', 3, 8, 1.2, 0, 1, spin + 'mech_iron_round')     # the drive stub
    m.write(name)


extruder_model('extruder', False)
extruder_model('extruder_running', True)
mech_facing_states('extruder', {(('running', False),): 'extruder', (('running', True),): 'extruder_running'})
item_from_block('extruder')


def calender_model(name, running):
    spin = 'look/spin/' if running else ''
    m = Machine(CAST_IRON)
    for x in (1, 13):
        m.box(x, 0, 4, x + 2, 14, 12, CAST_IRON)              # the stands
    for y in (2, 6, 10):
        m.cyl('x', y + 1.6, 8, 1.8, 2.5, 13.5, spin + 'fire/steel_bright')  # the rolls
    m.box(2.5, 0, 6.5, 13.5, 1, 9.5, WROUGHT)
    m.handwheel('x', 12.6, 8, 2, 15, 'trim:paint')
    m.write(name)


calender_model('calender', False)
calender_model('calender_running', True)
mech_facing_states('calender', {(('running', False),): 'calender', (('running', True),): 'calender_running'})
item_from_block('calender')

# ---------------------------------------------------------------- the insulated cable (a sheathed cross, like the wire)
CABLE_TEXTURES = {'sheath': 'trtr:block/insulated_cable'}
write('assets/trtr/models/block/insulated_cable_core.json', {'parent': 'minecraft:block/block', 'textures': {
    **CABLE_TEXTURES, 'particle': 'trtr:block/insulated_cable'}, 'elements': [
    {'from': [6, 6, 6], 'to': [10, 10, 10], 'faces': {face: {'texture': '#sheath'} for face in
                                                      ['north', 'south', 'east', 'west', 'up', 'down']}}]})
write('assets/trtr/models/block/insulated_cable_arm.json', {'parent': 'minecraft:block/block', 'textures': {
    **CABLE_TEXTURES, 'particle': 'trtr:block/insulated_cable'}, 'elements': [
    {'from': [6.5, 6.5, 0], 'to': [9.5, 9.5, 6], 'faces': {face: {'texture': '#sheath'} for face in
                                                           ['north', 'east', 'west', 'up', 'down']}}]})
ARM_TURNS = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
write('assets/trtr/blockstates/insulated_cable.json', {'multipart': [{'apply': {'model': 'trtr:block/insulated_cable_core'}}] + [
    {'when': {side: 'true'}, 'apply': {'model': 'trtr:block/insulated_cable_arm', **turn}} for side, turn in ARM_TURNS.items()]})
write('assets/trtr/models/item/insulated_cable.json', {'parent': 'minecraft:item/generated',
                                                       'textures': {'layer0': 'trtr:item/insulated_cable'}})
block_loot('insulated_cable', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
    'type': 'minecraft:item', 'name': 'trtr:insulated_cable', 'functions': [{
        'function': 'minecraft:copy_components', 'source': 'block_entity',
        'include': ['trtr:composition', 'trtr:insulation']}]}]}])

# ---------------------------------------------------------------- the film sheet
write('assets/trtr/models/block/film_sheet.json', {'parent': 'minecraft:block/cube_all',
                                                   'render_type': 'minecraft:translucent',
                                                   'textures': {'all': 'trtr:block/film_sheet'}})
one_state('film_sheet')
block_item('film_sheet')
drops_self('film_sheet')

# ---------------------------------------------------------------- the PVC pipe (same sheet layout as the other pipes)
SIDES = ['north', 'east', 'south', 'west', 'up', 'down']


def tube(z0, z1, r, texture='pipe', v=0):
    a, b, uv = [8 - r, 8 - r, z0], [8 + r, 8 + r, z1], [0, v + z0, 2 * r, v + z1]
    return cuboid(a, b, texture, uv={'all': uv, 'north': [8, 8, 16, 16], 'south': [8, 8, 16, 16]}, turn={'east': 90, 'west': 90})


def collar(z0, z1, r, texture='pipe'):
    size = 2 * r
    return cuboid([8 - r, 8 - r, z0], [8 + r, 8 + r, z1], texture, turn={'up': 90, 'down': 90},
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
    opposite = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}[side]
    return {'OR': [{side: 'true', opposite: 'false'}] + [{side: 'true', other: 'true'} for other in SIDES if other not in (side, opposite)]}


for pipe_name in ('pvc_pipe', 'hdpe_pipe'):
    block_model(f'{pipe_name}_straight', [tube(0, 16, 2.5), collar(0, 2, 3), collar(14, 16, 3)], {'pipe': pipe_name})
    block_model(f'{pipe_name}_arm', [tube(0, 5, 2.5), collar(0, 2, 3)], {'pipe': pipe_name})
    block_model(f'{pipe_name}_fitting', [cuboid([8 - 3] * 3, [8 + 3] * 3, 'pipe', uv={'all': [8, 0, 16, 8]})], {'pipe': pipe_name})
    multipart(pipe_name, [(f'{pipe_name}_straight', {}, when_straight('north', 'south', lone=True)),
                          (f'{pipe_name}_straight', {'y': 90}, when_straight('east', 'west')),
                          (f'{pipe_name}_straight', {'x': 90}, when_straight('up', 'down')),
                          (f'{pipe_name}_fitting', {}, when_fitting())]
              + [(f'{pipe_name}_arm', FACING_ANY[side], when_arm(side)) for side in SIDES])
    block_item(pipe_name, f'{pipe_name}_straight')
    drops_self(pipe_name)

# ---------------------------------------------------------------- the polymer vessels
WHOLE = {'side': 'side', 'up': 'top', 'down': 'side'}


def vessel(name, elements, **textures):
    named = {**{key: f'{name}_{key}' for key in ('side', 'inner', 'top')}, **textures}
    block_model(name, elements, {**named, 'bottom': named['side']})
    one_state(name)


vessel('plastic_pail', [*round_ring(3, 13, 0, 2, 1, bottom='side'), *[cuboid([4, 1, 4], [12, 2, 12], {'up': 'inner', 'down': 'side'})],
                        *round_ring(3, 13, 2, 11, 1, bottom='side'),
                        cuboid([7.5, 10, 2.5], [8.5, 11, 13.5], 'side', turn={'east': 90, 'west': 90},
                               uv={'up': [0, 0, 2, 11], 'down': [0, 0, 2, 11], 'side': [0, 0, 2, 11]})])
for tank in ('plastic_tank', 'ptfe_lined_tank', 'hdpe_tank'):
    vessel(tank, [*round_solid(1, 15, 0, 1, 'side'), *round_solid(0, 16, 1, 14, {'side': 'side', 'end': 'top'}),
                  *ring(5, 5, 11, 11, 14, 16, 1, inner='inner', bottom=None)])
# The drum: a ribbed cylinder with a narrow bung mouth, carried off with its contents like the pail.
vessel('plastic_drum', [*round_solid(3, 13, 0, 13, {'side': 'side', 'end': 'top'}),
                        *ring(6, 6, 10, 10, 13, 14, 1, inner='inner', bottom=None)])

LEVELS = {'plastic_pail': ((4, 4, 12, 12, 5), (4, 4, 12, 12, 10.5)), 'plastic_tank': (None, (6, 6, 10, 10, 15)),
          'ptfe_lined_tank': (None, (6, 6, 10, 10, 15)), 'hdpe_tank': (None, (6, 6, 10, 10, 15)),
          'plastic_drum': ((5, 5, 11, 11, 6), (7, 7, 9, 9, 13.5))}
for name, (half, full) in LEVELS.items():
    overlays = liquid_levels(name, half, full)
    if overlays:
        overlay_states(name, overlays)
for carried in ('plastic_pail', 'plastic_drum'):
    block_loot(carried, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
        'type': 'minecraft:item', 'name': f'trtr:{carried}', 'functions': [{
            'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid']}]}]}])
drops_self('plastic_tank')
drops_self('ptfe_lined_tank')
drops_self('hdpe_tank')
for name in ('plastic_pail', 'plastic_tank', 'ptfe_lined_tank', 'plastic_drum', 'hdpe_tank'):
    block_item(name)

# ---------------------------------------------------------------- loot of the works
for name in ('vulcanising_pan', 'autoclave', 'soot_channel', 'extruder', 'calender'):
    drops_self(name)

# ---------------------------------------------------------------- tags
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in [
    'vulcanising_pan', 'autoclave', 'soot_channel', 'extruder', 'calender', 'pvc_pipe', 'hdpe_pipe',
    'plastic_pail', 'plastic_tank', 'ptfe_lined_tank', 'plastic_drum', 'hdpe_tank']], 'minecraft')
tag('block', 'mineable/axe', ['trtr:tapped_jungle_log', 'trtr:film_sheet', 'trtr:insulated_cable'], 'minecraft')
# The pulley hangs any of the three belts; the rubber one is the plantation's answer to a tannery's
# prices, the nylon-cord one shrugs off damp and shock loads alike.
tag('item', 'drive_belts', ['trtr:drive_belt', 'trtr:rubber_belt', 'trtr:nylon_belt'])
# The two fibre cloths, tagged for the armour maker (flak vest and plate carrier live in another module).
tag('item', 'materials/nylon_cloth', ['trtr:nylon_cloth'])
tag('item', 'materials/aramid_cloth', ['trtr:aramid_cloth'])
# PTFE sheet took copper cladding for the first high-frequency boards (1940s radar sets).
tag('item', 'materials/board_base', ['trtr:ptfe_sheet'])
# A moulded former neither drifts with damp nor burns like paper and bark.
tag('item', 'circuit/former', ['trtr:coil_former'])
# Serene Seasons counts the film roof as greenhouse glazing: crops under it live through winter.
tag('block', 'greenhouse_glass', ['trtr:film_sheet'], 'sereneseasons')

# ---------------------------------------------------------------- crop needs (nutrients are set in code? No: data-free)

# ---------------------------------------------------------------- economy
# Substances per mol; the dandelion needs a seed so selection has a price. Items with compositions price themselves.
write('data/trtr/trtr/economy/polymer.json', {'values': {
    'minecraft:dandelion': {'0': 0.05, '9': 0.02},
    'trtr:kok_saghyz_seeds': {'0': 0.4, '9': 0.2},
    'trtr:coil_former': {'0': 1.2, '9': 0.6},
    # 机器出的件没有合成路线，布和胶的贴合又拆不回成分：直接给种子价
    'trtr:rubberised_fabric': {'0': 3.0, '9': 1.4},
    'trtr:rubber_belt': {'0': 10.0, '9': 4.5},
    'trtr:rubber_apron': {'0': 7.0, '9': 3.2},
    'trtr:insulated_cable': {'0': 4.0, '9': 1.8},
    '~latex_rubber': {'0': 0.8, '9': 0.35},
    '~natural_rubber': {'0': 1.0, '9': 0.45},
    '~polybutadiene': {'0': 0.8, '9': 0.35},
    # 丁苯的链段大（428.7 g/mol），每 mol 的价按质量和天然胶相当
    '~sbr': {'0': 5.5, '9': 2.5},
    '~styrene': {'0': 0.5, '9': 0.22},
    '~polyethylene': {'0': 0.5, '9': 0.22},
    '~hdpe': {'0': 0.5, '9': 0.22},
    '~aluminum_chloride': {'0': 1.0, '9': 0.45},
    '~pvc': {'0': 0.45, '9': 0.2},
    '~ptfe': {'0': 4.0, '9': 1.8},
    '~vinyl_chloride': {'0': 0.25, '9': 0.1},
    '~chloroform': {'0': 0.5, '9': 0.22},
    '~chlorodifluoromethane': {'0': 1.2, '9': 0.55},
    '~tetrafluoroethylene': {'0': 2.0, '9': 0.9},
    '~mercuric_chloride': {'0': 3.0, '9': 1.4},
    # the fibres: per-mol seeds; items with compositions price themselves from these
    '~cyclohexanol': {'0': 0.6, '9': 0.28},
    '~adipic_acid': {'0': 1.2, '9': 0.55},
    '~hexamethylenediamine': {'0': 2.0, '9': 0.9},
    '~nylon66': {'0': 4.0, '9': 1.8},
    '~xylene': {'0': 0.4, '9': 0.18},
    '~terephthalic_acid': {'0': 1.4, '9': 0.65},
    '~terephthaloyl_chloride': {'0': 2.5, '9': 1.1},
    '~dinitrobenzene': {'0': 0.8, '9': 0.35},
    '~phenylenediamine': {'0': 1.6, '9': 0.75},
    '~ppta': {'0': 8.0, '9': 3.6},
    '~nitrous_oxide': {'0': 0.0, '9': 0.0},
    # the rod is a finished tool; the belt and rope price themselves from their compositions
    'trtr:nylon_fishing_rod': {'0': 6.0, '9': 2.8}}})

# The wild-rubber trade: before the plantations, every ounce came from tappers selling cured lumps.
write('data/trtr/trtr/trader_goods/polymer.json', {'goods': [
    {'item': 'trtr:rubber_coagulum', 'since': 6, 'count': 8,
     'contents': {'natural_rubber': 2.0}},
    {'item': 'trtr:kok_saghyz_seeds', 'since': 6, 'count': 4}]})

# ---------------------------------------------------------------- translations
lang({
    'block.trtr.tapped_jungle_log': ('割口的丛林原木', 'Tapped Jungle Log'),
    'block.trtr.kok_saghyz': ('橡胶蒲公英', 'Rubber Dandelion'),
    'block.trtr.vulcanising_pan': ('硫化锅', 'Vulcanising Pan'),
    'block.trtr.autoclave': ('聚合釜', 'Polymerisation Autoclave'),
    'block.trtr.soot_channel': ('炭黑槽', 'Soot Channel'),
    'block.trtr.extruder': ('挤出机', 'Extruder'),
    'block.trtr.calender': ('压延机', 'Calender'),
    'block.trtr.insulated_cable': ('绝缘电缆', 'Insulated Cable'),
    'block.trtr.film_sheet': ('大棚膜', 'Greenhouse Film'),
    'block.trtr.pvc_pipe': ('PVC 管', 'PVC Pipe'),
    'block.trtr.hdpe_pipe': ('聚乙烯压力管', 'Polythene Pressure Pipe'),
    'block.trtr.plastic_pail': ('塑料桶', 'Plastic Pail'),
    'block.trtr.plastic_tank': ('聚乙烯储罐', 'Polythene Tank'),
    'block.trtr.ptfe_lined_tank': ('衬氟钢罐', 'PTFE-lined Tank'),
    'block.trtr.plastic_drum': ('硬聚乙烯大桶', 'Polythene Drum'),
    'block.trtr.hdpe_tank': ('硬聚乙烯储罐', 'Hard Polythene Tank'),
    'item.trtr.kok_saghyz_seeds': ('橡胶蒲公英种子', 'Rubber Dandelion Seeds'),
    'item.trtr.rubber_root': ('橡胶草根', 'Rubber Dandelion Root'),
    'item.trtr.crushed_rubber_root': ('碾开的草根', 'Crushed Rubber Root'),
    'item.trtr.rubber_coagulum': ('生胶块', 'Rubber Coagulum'),
    'item.trtr.rubber_sheet': ('生胶片', 'Rubber Sheet'),
    'item.trtr.vulcanised_rubber': ('硫化橡胶', 'Vulcanised Rubber'),
    'item.trtr.reinforced_rubber': ('胎面胶', 'Tread Stock'),
    'item.trtr.ebonite': ('硬橡胶', 'Ebonite'),
    'item.trtr.carbon_black': ('炭黑', 'Carbon Black'),
    'item.trtr.rubberised_fabric': ('胶布', 'Rubberised Fabric'),
    'item.trtr.rubber_hose': ('胶管', 'Rubber Hose'),
    'item.trtr.gasket': ('垫片', 'Gasket'),
    'item.trtr.rubber_belt': ('橡胶传动带', 'Rubber Drive Belt'),
    'item.trtr.solid_tyre': ('实心胶胎', 'Solid Rubber Tyre'),
    'item.trtr.green_tyre': ('生胎', 'Green Tyre'),
    'item.trtr.pneumatic_tyre': ('充气帘布胎', 'Pneumatic Cord Tyre'),
    'item.trtr.rubber_gloves': ('橡胶手套', 'Rubber Gloves'),
    'item.trtr.rubber_boots': ('胶靴', 'Rubber Boots'),
    'item.trtr.rubber_apron': ('胶布围裙', 'Rubberised Apron'),
    'item.trtr.polyethylene': ('聚乙烯', 'Polythene'),
    'item.trtr.hdpe': ('低压聚乙烯', 'Hard Polythene'),
    'item.trtr.pvc_resin': ('聚氯乙烯树脂', 'PVC Resin'),
    'item.trtr.ptfe_resin': ('聚四氟乙烯树脂', 'PTFE Resin'),
    'item.trtr.buna_rubber': ('丁钠橡胶', 'Buna Rubber'),
    'item.trtr.sbr_rubber': ('丁苯橡胶', 'SBR Rubber'),
    'item.trtr.sbr_tread': ('丁苯胎面料', 'SBR Tread Stock'),
    'item.trtr.buna_tread': ('丁钠胎面料', 'Buna Tread Stock'),
    'item.trtr.sbr_green_tyre': ('丁苯生胎', 'SBR Green Tyre'),
    'item.trtr.sbr_tyre': ('丁苯充气胎', 'SBR Pneumatic Tyre'),
    'item.trtr.buna_tyre': ('丁钠胎', 'Buna Tyre'),
    'item.trtr.film': ('聚乙烯薄膜', 'Polythene Film'),
    'item.trtr.coil_former': ('线圈骨架', 'Coil Former'),
    'item.trtr.ptfe_sheet': ('聚四氟乙烯板', 'PTFE Sheet'),
    'item.trtr.adipic_acid': ('己二酸', 'Adipic Acid'),
    'item.trtr.nylon_chips': ('尼龙切片', 'Nylon Chips'),
    'item.trtr.nylon_filament': ('未拉伸尼龙丝', 'Undrawn Nylon Filament'),
    'item.trtr.nylon_yarn': ('尼龙纱', 'Nylon Yarn'),
    'item.trtr.nylon_cloth': ('尼龙布', 'Nylon Cloth'),
    'item.trtr.nylon_rope': ('尼龙绳', 'Nylon Rope'),
    'item.trtr.nylon_belt': ('尼龙芯传动带', 'Nylon-cord Belt'),
    'item.trtr.nylon_fishing_rod': ('尼龙线钓竿', 'Nylon-line Fishing Rod'),
    'item.trtr.nylon_green_tyre': ('尼龙帘布生胎', 'Nylon-cord Green Tyre'),
    'item.trtr.nylon_tyre': ('尼龙帘布胎', 'Nylon-cord Tyre'),
    'item.trtr.terephthalic_acid': ('对苯二甲酸', 'Terephthalic Acid'),
    'item.trtr.phenylenediamine': ('苯二胺', 'Phenylenediamine'),
    'item.trtr.ppta_resin': ('芳纶树脂', 'PPTA Resin'),
    'item.trtr.aramid_yarn': ('芳纶纱', 'Aramid Yarn'),
    'item.trtr.aramid_cloth': ('芳纶布', 'Aramid Cloth'),
    # substances
    'substance.trtr.latex_rubber': ('胶乳（悬浮橡胶）', 'Latex Rubber'),
    'substance.trtr.natural_rubber': ('天然橡胶', 'Natural Rubber'),
    'substance.trtr.polybutadiene': ('聚丁二烯', 'Polybutadiene'),
    'substance.trtr.sbr': ('丁苯橡胶', 'Styrene-butadiene Rubber'),
    'substance.trtr.styrene': ('苯乙烯', 'Styrene'),
    'substance.trtr.polyethylene': ('聚乙烯', 'Polyethylene'),
    'substance.trtr.hdpe': ('低压聚乙烯', 'High-density Polyethylene'),
    'substance.trtr.aluminum_chloride': ('氯化铝', 'Aluminium Chloride'),
    'substance.trtr.vinyl_chloride': ('氯乙烯', 'Vinyl Chloride'),
    'substance.trtr.pvc': ('聚氯乙烯', 'PVC'),
    'substance.trtr.chloroform': ('氯仿', 'Chloroform'),
    'substance.trtr.chlorodifluoromethane': ('一氯二氟甲烷', 'Chlorodifluoromethane'),
    'substance.trtr.tetrafluoroethylene': ('四氟乙烯', 'Tetrafluoroethylene'),
    'substance.trtr.ptfe': ('聚四氟乙烯', 'PTFE'),
    'substance.trtr.mercuric_chloride': ('氯化汞（升汞）', 'Mercuric Chloride'),
    'substance.trtr.cyclohexanol': ('环己醇', 'Cyclohexanol'),
    'substance.trtr.adipic_acid': ('己二酸', 'Adipic Acid'),
    'substance.trtr.hexamethylenediamine': ('己二胺', 'Hexamethylenediamine'),
    'substance.trtr.nylon66': ('尼龙 66', 'Nylon 6,6'),
    'substance.trtr.nitrous_oxide': ('一氧化二氮（笑气）', 'Nitrous Oxide'),
    'substance.trtr.xylene': ('二甲苯', 'Xylene'),
    'substance.trtr.terephthalic_acid': ('对苯二甲酸', 'Terephthalic Acid'),
    'substance.trtr.terephthaloyl_chloride': ('对苯二甲酰氯', 'Terephthaloyl Chloride'),
    'substance.trtr.dinitrobenzene': ('二硝基苯', 'Dinitrobenzene'),
    'substance.trtr.phenylenediamine': ('苯二胺', 'Phenylenediamine'),
    'substance.trtr.ppta': ('聚对苯二甲酰对苯二胺（芳纶）', 'PPTA (Aramid)'),
    # reactions
    'reaction.trtr.latex_coagulation': ('胶乳酸凝', 'Acid coagulation of latex'),
    'reaction.trtr.buna_polymerisation': ('丁二烯钠催化聚合', 'Sodium polymerisation of butadiene'),
    'reaction.trtr.aluminum_chloride_synthesis': ('铝的氯化', 'Chlorination of aluminium'),
    'reaction.trtr.ethylbenzene_synthesis': ('苯加乙烯成乙苯', 'Alkylation of benzene to ethylbenzene'),
    'reaction.trtr.styrene_dehydrogenation': ('乙苯脱氢', 'Dehydrogenation of ethylbenzene'),
    'reaction.trtr.sbr_copolymerisation': ('丁二烯苯乙烯乳液共聚', 'Emulsion copolymerisation of butadiene and styrene'),
    'reaction.trtr.phillips_polymerisation': ('乙烯低压聚合（菲利普斯）', 'Low-pressure polymerisation of ethylene (Phillips)'),
    'reaction.trtr.ethylene_polymerisation': ('乙烯高压聚合', 'High-pressure polymerisation of ethylene'),
    'reaction.trtr.ethylene_runaway': ('乙烯飞温分解', 'Ethylene decomposition (runaway)'),
    'reaction.trtr.mercuric_chloride_synthesis': ('汞的氯化', 'Chlorination of mercury'),
    'reaction.trtr.vinyl_chloride_synthesis': ('电石法氯乙烯', 'Vinyl chloride from acetylene'),
    'reaction.trtr.vinyl_polymerisation': ('氯乙烯悬浮聚合', 'Suspension polymerisation of vinyl chloride'),
    'reaction.trtr.pvc_decomposition': ('聚氯乙烯受热分解', 'PVC decomposes when overheated'),
    'reaction.trtr.methane_chlorination': ('甲烷氯化成氯仿', 'Chlorination of methane to chloroform'),
    'reaction.trtr.chloroform_fluorination': ('氯仿气相氟化', 'Vapour-phase fluorination of chloroform'),
    'reaction.trtr.r22_pyrolysis': ('一氯二氟甲烷裂解', 'Pyrolysis of chlorodifluoromethane'),
    'reaction.trtr.tfe_polymerisation': ('四氟乙烯聚合', 'Polymerisation of tetrafluoroethylene'),
    'reaction.trtr.channel_black': ('槽法炭黑', 'Channel black'),
    'reaction.trtr.phenol_hydrogenation': ('苯酚加氢成环己醇', 'Hydrogenation of phenol to cyclohexanol'),
    'reaction.trtr.adipic_oxidation': ('环己醇硝酸氧化成己二酸', 'Nitric oxidation of cyclohexanol to adipic acid'),
    'reaction.trtr.hmda_synthesis': ('己二酸氨化加氢成己二胺', 'Amination and hydrogenation of adipic acid to the diamine'),
    'reaction.trtr.nylon_polycondensation': ('尼龙 66 熔融缩聚', 'Melt polycondensation of nylon 6,6'),
    'reaction.trtr.tpa_oxidation': ('二甲苯硝酸氧化成对苯二甲酸', 'Nitric oxidation of xylene to terephthalic acid'),
    'reaction.trtr.tpc_chlorination': ('侧链氯化归中成对苯二甲酰氯', 'Side-chain chlorination to terephthaloyl chloride'),
    'reaction.trtr.benzene_dinitration': ('热混酸再硝化一步', 'Second nitration in hot mixed acid'),
    'reaction.trtr.ppd_reduction': ('二硝基苯铁屑还原', 'Iron reduction of dinitrobenzene'),
    'reaction.trtr.aramid_polycondensation': ('芳纶低温缩聚', 'Low-temperature polycondensation of PPTA'),
    # messages
    'message.trtr.vulcanising_pan': ('胶 %s mol · 硫 %s%% · 炭黑 %s mol · %s · 保温 %s 秒', 'Rubber %s mol · sulfur %s%% · black %s mol · %s · held %s s'),
    'message.trtr.autoclave': ('釜内 %s mol，%s，%s · 水 %s mB · 粉 %s mol', 'Charge %s mol, %s, %s · water %s mB · powder %s mol'),
    'message.trtr.soot_channel': ('气 %s mol · 槽上的炭 %s mol', 'Gas %s mol · soot on the channels %s mol'),
    'message.trtr.extruder': ('口模：%s · 机筒 %s mol · 线 %s 段', 'Die: %s · barrel %s mol · wire %s lengths'),
    'message.trtr.extruder_die': ('换上口模：%s', 'Die changed: %s'),
    'message.trtr.die.cable': ('包线', 'cable'),
    'message.trtr.die.pipe': ('管', 'pipe'),
    'message.trtr.die.film': ('吹膜', 'film'),
    'message.trtr.die.hose': ('胶管', 'hose'),
    'message.trtr.die.spinneret': ('纺丝', 'spinneret'),
    'message.trtr.gas_hexamethylenediamine': ('一股呛鼻的碱雾灼着眼睛和喉咙', 'A caustic amine mist scalds your eyes and throat'),
    'message.trtr.calender': ('生胶 %s 块 · 胶片 %s 张 · 布 %s 幅 · 已轧 %s 秒',
                              'Coagulum %s · sheets %s · cloth %s · rolled %s s'),
    'message.trtr.gas_hydrogen_chloride': ('一股呛人的酸气烧着喉咙', 'A choking acid gas burns your throat'),
    'message.trtr.gas_vinyl_chloride': ('一股发甜的气味，头开始发沉', 'A sweetish smell; your head grows heavy'),
    'message.trtr.gas_styrene': ('甜腻的气味，人开始发晕', 'A cloying sweet smell; you begin to feel dizzy'),
    # conds (recipe viewers)
    'compat.trtr.category.polymer': ('橡胶与塑料', 'Rubber and Plastics'),
    'compat.trtr.cond.coagulate': ('胶乳里滴酸，橡胶凝成块沉下来', 'Acid in the latex curdles the rubber out'),
    'compat.trtr.cond.vulcanise': ('夹层锅 %s～%s K 保温；硫占胶 %s%%～%s%%', 'Jacketed pan at %s–%s K; sulfur %s%%–%s%% of the rubber'),
    'compat.trtr.cond.vulcanise_hard': ('硫配到 %s%% 以上：硬橡胶', 'Sulfur above %s%%: ebonite'),
    'compat.trtr.cond.channel': ('小火舔铁槽，收率约 %s%%，其余白烧', 'Small flames on iron channels; about %s%% caught, the rest burnt'),
    'compat.trtr.cond.ldpe': ('压缩机打到 %s atm 以上，痕量氧引发；氧多了飞温', 'Compressed past %s atm with a trace of oxygen; too much runs away'),
    'compat.trtr.cond.suspension': ('带水的釜，痕量氧引发', 'A water-filled pot with a trace of oxygen'),
    'compat.trtr.cond.buna': ('丁二烯丢进金属钠，温热聚合', 'Butadiene over sodium metal, gently warmed'),
    'compat.trtr.cond.sbr': ('带水的釜，六份丁二烯配一份苯乙烯，痕量氧引发',
                             'A water-filled pot, six butadiene to one styrene, a trace of oxygen'),
    'compat.trtr.cond.phillips': ('铬绿丢进带水的釜，压缩机打到 %s atm；见氧就停',
                                  'Chrome green in the water-filled pot, compressed past %s atm; oxygen kills it'),
    'compat.trtr.cond.extrude': ('机筒烧到 %s K 以上，轴带动螺杆', 'Barrel above %s K, the screw on shaft power'),
    'compat.trtr.cond.calender': ('轴带动的辊子', 'Rolls on shaft power'),
    'compat.trtr.cond.nitric_oxidation': ('缸里加硝酸煮热（别过沸）；笑气放空', 'Boiled up with nitric acid in the vat; the laughing gas vents'),
    'compat.trtr.cond.hmda': ('己二酸装舟配镍，通氨和氢烧到 570～610 K；胺的蒸气从出口进釜',
                              'Adipic acid and nickel aboard, ammonia and hydrogen through at 570–610 K; the diamine vapour pipes on to the pot'),
    'compat.trtr.cond.polycondense': ('干釜架在火上（夹套压在 %s K），酸等摩尔配胺', 'The dry pot over its fire (jacket at %s K), acid and diamine mole for mole'),
    'compat.trtr.cond.spin': ('换上纺丝口模，机筒烧过 %s K 熔纺；出的丝要冷拉', 'The spinneret fitted, the barrel past %s K; the filament still wants drawing'),
    'compat.trtr.cond.draw': ('拿锭子把丝冷拉到四五倍长——这一步才叫它结实', 'Cold-drawn on the spindle to several times its length — this is what makes it strong'),
    'compat.trtr.cond.cold_condense': ('冷缸（310 K 以下）：热了酰氯先被水解', 'A cold vat (under 310 K): heat hydrolyses the chloride first'),
    'compat.trtr.cond.spin_acid': ('纺丝口模，机筒里配至少 %s mol 浓硫酸的原液；不用火', 'The spinneret, with at least %s mol of strong sulfuric in the barrel; no fire wanted'),
    'compat.trtr.cond.weave': ('织机上四绞一匹', 'Four hanks to the cloth on the loom'),
    # tooltips
    'tooltip.trtr.kok_saghyz_seeds': ('四棵蒲公英里挑出一棵乳汁多的；种在凉快的地方', 'One milky plant picked from four dandelions; sow it somewhere cool'),
    'tooltip.trtr.rubber_root': ('干根含一成橡胶：碾开、泡水、滴酸', 'A tenth of the dry root is rubber: crush, soak, acid'),
    'tooltip.trtr.rubber_coagulum': ('酸凝出来的生胶：热了黏、冷了脆，先过辊子', 'Curdled raw rubber: sticky warm, brittle cold — roll it first'),
    'tooltip.trtr.rubber_sheet': ('压延出的胶片，等着配硫进锅', 'Calendered sheet, ready for sulfur and the pan'),
    'tooltip.trtr.vulcanised_rubber': ('定了性的软胶：夏不化，冬不脆（1839）', 'Cured soft rubber: no longer melts in summer nor cracks in winter (1839)'),
    'tooltip.trtr.reinforced_rubber': ('配了两成炭黑的胎面料，耐磨好几倍', 'Tread stock with a fifth of carbon black: wears times longer'),
    'tooltip.trtr.ebonite': ('硫配到三成的硬橡胶：早年的绝缘板和线圈骨架', 'Rubber cured hard with a third of sulfur: early insulation and formers'),
    'tooltip.trtr.carbon_black': ('缺氧的火心析出的细炭：补强橡胶的那一味', 'Fine soot from a starved flame: what makes rubber wear'),
    'tooltip.trtr.rubberised_fabric': ('压延机把胶片贴上布：雨衣、传动带、帘布层', 'Sheet pressed onto cloth: raincoats, belting, tyre plies'),
    'tooltip.trtr.rubber_hose': ('接泵和发动机的软管', 'A flexible line for pumps and engines'),
    'tooltip.trtr.gasket': ('法兰之间垫一片，蒸汽接头不再嘶嘶漏', 'One between the flanges and the steam joint stops hissing'),
    'tooltip.trtr.rubber_belt': ('挂上皮带轮，和皮带一样传动；不怕潮，便宜', 'Hangs on the pulleys like leather; cheap and careless of damp'),
    'tooltip.trtr.solid_tyre': ('实心胶胎：颠，但压不坏——货车的选择', 'Solid rubber: jarring but unkillable — the lorry’s choice'),
    'tooltip.trtr.green_tyre': ('帘布缠好还没硫化的胎坯：进热压模', 'The built, uncured carcass: into the hot press'),
    'tooltip.trtr.pneumatic_tyre': ('充气帘布胎跑得快、滚得省；磨穿了要换', 'Pneumatic cord tyre: fast and easy-rolling; wears through in time'),
    'tooltip.trtr.rubber_gloves': ('一千伏以下的带电裸线，戴着它碰不伤人', 'Live wire under a thousand volts cannot bite through these'),
    'tooltip.trtr.rubber_boots': ('踩热渣、蹚碱水都行的靴子', 'Boots for hot ground and caustic puddles'),
    'tooltip.trtr.rubber_apron': ('胶布雨衣围裙：泼酸泼雨都挡', 'Rubberised apron: sheds acid and rain alike'),
    'tooltip.trtr.polyethylene': ('一千大气压压出来的蜡样粉：绝缘、耐酸碱', 'A waxy powder from a thousand atmospheres: insulation, acid and lye'),
    'tooltip.trtr.pvc_resin': ('电石的气和盐酸的气接出来的树脂；别烧它', 'Resin from carbide gas and muriatic gas; do not burn it'),
    'tooltip.trtr.ptfe_resin': ('萤石一路换来的白粉：什么都蚀不动它。不熔流，去电阻炉烧结', 'The white powder fluorspar buys: nothing eats it. It will not flow — sinter it'),
    'tooltip.trtr.buna_rubber': ('储气柜里的丁二烯在钠上聚成的胶', 'Rubber grown on sodium from the gas-holder butadiene'),
    'tooltip.trtr.sbr_rubber': ('丁二烯和苯乙烯共聚的碎胶：不配炭黑不成器', 'Butadiene-styrene crumb: nothing without its carbon black'),
    'tooltip.trtr.sbr_tread': ('配足炭黑的丁苯料：铺装路上最耐磨的胎面', 'SBR with its fifth of black: the longest-wearing tread on paved roads'),
    'tooltip.trtr.buna_tread': ('丁钠胶配炭黑：也就凑合', 'Buna with black: it will have to do'),
    'tooltip.trtr.sbr_green_tyre': ('丁苯胎坯：进热压模', 'The built SBR carcass: into the hot press'),
    'tooltip.trtr.sbr_tyre': ('空车快路的胎；拉重货发热掉块，不如天然胶', 'The tyre for fast, light running; laden it heats and chunks where natural rubber would not'),
    'tooltip.trtr.buna_tyre': ('树和草都没有时的权宜胎：慢，几千米就磨穿', 'The stopgap where neither tree nor dandelion grows: slow, worn through in a few thousand metres'),
    'tooltip.trtr.hdpe': ('铬催化、几十个大气压聚出的硬料：管、桶、热罐', 'The stiff powder a chromium pot makes at tens of atmospheres: pipe, drums, hot tanks'),
    'tooltip.trtr.hdpe_pipe': ('承 10 atm 的压力管；PVC 管装不下的水头走它', 'Pressure pipe to 10 atm, for head that PVC will not hold'),
    'tooltip.trtr.plastic_drum': ('2000 mB 的硬聚乙烯大桶，拎着就走；耐热到 390 K', '2000 mB of hard polythene that carries off full; stands 390 K'),
    'tooltip.trtr.hdpe_tank': ('8000 mB；软聚乙烯罐 350 K 就软，这只装得住滚烫的卤水洗液', '8000 mB; where soft polythene sags at 350 K, this keeps boiling liquor'),
    'tooltip.trtr.film': ('吹出来的薄膜：盖棚、包物', 'Blown film: roofs and wrappings'),
    'tooltip.trtr.coil_former': ('不吸潮的线圈骨架：绕出来的线圈雨天不跑调', 'A former that takes no damp: coils wound on it hold their tune in rain'),
    'tooltip.trtr.ptfe_sheet': ('耐 530 K、耐氢氟酸的板；覆铜可作高频电路板', 'Stands 530 K and hydrofluoric acid; copper-clad it carries high-frequency circuits'),
    'tooltip.trtr.tapped_jungle_log': ('潜行拿刀割口，以后拿刀再割一刀，胶乳滴进杯里，拿罐接走。两三天割一刀最合算，割得太勤割面发干，再割树就死',
                                      'Sneak with a knife to cut; cut again with a knife and the latex drips into the cup, to be caught in a jar. '
                                      'A cut every two or three days gives most; cut too often and the panel goes dry, and then the tree dies'),
    'tooltip.trtr.vulcanising_pan': ('蒸汽夹层把锅压在 410～445 K：胶片配硫保温二十秒', 'A steam jacket holds 410–445 K: sheet and sulfur, twenty seconds'),
    'tooltip.trtr.autoclave': ('压缩机对着进气口打；乙烯要一千二百大气压和痕量氧——氧多了飞温',
                               'The compressor drives into the inlet; ethylene wants 1200 atm and a trace of oxygen — more runs away'),
    'tooltip.trtr.soot_channel': ('接气管、下点火：甲烷的火心把炭析在槽底，空手刮', 'Gas main in, fire below: the starved flame cakes soot on the channels; scrape by hand'),
    'tooltip.trtr.extruder': ('轴带动、机筒下生火；潜行空手换口模：包线、管、吹膜、胶管',
                              'Shaft-driven, fire under the barrel; sneak to change the die: cable, pipe, film, hose'),
    'tooltip.trtr.calender': ('轴带动的辊子：生胶轧片，胶片贴布', 'Shaft-driven rolls: coagulum to sheet, sheet onto cloth'),
    'tooltip.trtr.insulated_cable': ('裹了皮的线：躺在地上、埋在墙里都不电人；过载烧穿时 PVC 皮冒毒烟',
                                     'Covered wire: harmless on the floor or in a wall; burnt through, a PVC skin gives off poison smoke'),
    'tooltip.trtr.film_sheet': ('透光不透雨，比玻璃便宜；盖在田上冬天也长', 'Lets light through and keeps rain out, cheaper than glass; crops under it grow through winter'),
    'tooltip.trtr.pvc_pipe': ('酸、碱、盐水的管线，承 4 atm；别走热的', 'The line for acid, lye and brine, to 4 atm; nothing hot'),
    'tooltip.trtr.plastic_pail': ('轻得多的提桶，酸碱不蚀；别架在火上', 'A far lighter pail that no acid touches; keep it off the fire'),
    'tooltip.trtr.plastic_tank': ('8000 mB，稀酸、碱、盐水都装得住的便宜罐', '8000 mB of cheap room for dilute acid, lye and brine'),
    'tooltip.trtr.ptfe_lined_tank': ('衬了聚四氟乙烯的钢罐：氢氟酸也存得住', 'Steel lined with PTFE: even hydrofluoric acid keeps'),
    'tooltip.trtr.adipic_acid': ('硝酸煮环己醇氧化出的白晶：尼龙的酸那一半', 'White crystals from the nitric boil: the acid half of nylon'),
    'tooltip.trtr.nylon_chips': ('干釜里缩聚出的料，真能熔——熔了从纺丝口模出丝', 'Condensed in the dry pot and truly melts — spin it through the spinneret'),
    'tooltip.trtr.nylon_filament': ('刚出孔板的丝，软而无力：还没拉', 'Fresh off the spinneret, limp: not yet drawn'),
    'tooltip.trtr.nylon_yarn': ('冷拉过的纱，分子排齐了才结实（1935）', 'Cold-drawn yarn: the chains lie straight, and that is its strength (1935)'),
    'tooltip.trtr.nylon_cloth': ('不霉不沤、湿了也不松的布', 'Cloth that neither rots nor mildews, nor slackens wet'),
    'tooltip.trtr.nylon_rope': ('顶三根麻绳，淋雨泡水不烂', 'Worth three hemp lines, and water never rots it'),
    'tooltip.trtr.nylon_belt': ('尼龙帘布夹胶的传动带：潮、震都不怕', 'Nylon plies in rubber: careless of damp and shock alike'),
    'tooltip.trtr.nylon_fishing_rod': ('尼龙线不朽不断，竿子用得久得多', 'Nylon line neither rots nor snaps; the rod lasts times longer'),
    'tooltip.trtr.nylon_green_tyre': ('尼龙帘布缠的胎坯：进热压模', 'The nylon-cord carcass: into the hot press'),
    'tooltip.trtr.nylon_tyre': ('帘线跑不热：满载也照常磨——拉重货的胎（1947）', 'Cord that runs cool: laden wear stays honest — the heavy hauler’s tyre (1947)'),
    'tooltip.trtr.terephthalic_acid': ('硝酸煮二甲苯氧化出的白粉：既不熔也不溶', 'White powder from the nitric boil of xylene: neither melts nor dissolves'),
    'tooltip.trtr.phenylenediamine': ('二硝基苯用铁屑还原出的晶体：见空气慢慢发褐', 'Crystals from the iron reduction; air browns them slowly'),
    'tooltip.trtr.ppta_resin': ('冷缸里缩出的黄粉：不熔，只认浓硫酸（1965）', 'The yellow powder of the cold vat: it will not melt, and owns no solvent but strong sulfuric (1965)'),
    'tooltip.trtr.aramid_yarn': ('从酸里纺出的金黄纱：论斤比钢丝还结实', 'Golden yarn spun out of acid: weight for weight it beats steel wire'),
    'tooltip.trtr.aramid_cloth': ('接得住弹片的布——做甲是别的行当', 'Cloth that catches splinters — armoury is another trade'),
})
print('Polymer data generated.')

"""Mine workings (docs/019 section 2: ventilation, drainage, haulage, lighting): recipes, models, loot, tags, translations."""
from model_kit.mech import At, Band, Beam, Boards, Coil, Shape, Shift, facing_states, item_from_block, states, variant
from trtr_gen import (block_loot, drops_self, item_model, lang, pool, shaped, shapeless, state_is, tag, unlock, write)

# ---- recipes (2x2)
shaped('ventilation_furnace', ['BB', 'BC'], {'B': 'minecraft:brick', 'C': 'minecraft:charcoal'})
shaped('mine_fan', ['GP', 'PP'], {'G': 'wooden_gear', 'P': '#minecraft:planks'})
shaped('brattice', ['PS', 'SP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shapeless('caged_bird', ['wicker_basket', 'minecraft:egg'])
shaped('copper_gauze', ['C ', ' C'], {'C': 'minecraft:copper_ingot'})
shapeless('safety_lamp', ['oil_lamp', '#trtr:materials/copper_gauze'])
shapeless('candle_cap', ['straw_hat', 'tallow_candle'])
shaped('sump_gauge', ['S', 'P'], {'S': 'minecraft:stick', 'P': '#minecraft:planks'})
shaped('wooden_rail', ['SP', 'SP'], {'S': 'minecraft:stick', 'P': '#minecraft:planks'}, count=8)
shaped('windlass', ['LL', 'SR'], {'L': '#minecraft:logs', 'S': 'minecraft:stick', 'R': 'rope'})
shaped('ore_chute', ['PP', 'S '], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shaped('wheelbarrow', ['PP', 'KS'], {'P': '#minecraft:planks', 'K': 'wheel_spoke', 'S': 'minecraft:stick'})
shaped('waste_rock', ['LL', 'LD'], {'L': 'loose_stone', 'D': 'minecraft:dirt'})
for recipe, ingredient in {
        'ventilation_furnace': 'minecraft:brick', 'mine_fan': 'wooden_gear', 'brattice': 'minecraft:stick',
        'caged_bird': 'wicker_basket', 'copper_gauze': 'minecraft:copper_ingot', 'safety_lamp': 'copper_gauze',
        'candle_cap': 'straw_hat', 'sump_gauge': 'minecraft:stick', 'wooden_rail': 'minecraft:stick', 'windlass': 'rope',
        'ore_chute': 'minecraft:stick', 'wheelbarrow': 'wheel_spoke', 'waste_rock': 'loose_stone'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['copper_gauze', 'candle_cap']:
    item_model(name)
item_model('wooden_rail', 'trtr:block/wooden_rail')
item_model('spent_torch', 'trtr:block/spent_torch')


# ---- block models and states
OAK, DARK, WET, IRON, CAST, PALE, BRASS, WITHY = ('mech_oak', 'mech_dark', 'mech_wet', 'mech_iron', 'mech_cast', 'mech_pale',
                                                 'mech_brass', 'mech_withy')
CENTRE = (8, 8)
ONLY_UP = ('down', 'north', 'south', 'east', 'west')

# Brick grate with an arched mouth and a stack: ash when out, flames and a glowing bed when lit.
for lit in (False, True):
    suffix = '_lit' if lit else ''
    m = Shape('ventilation_furnace' + suffix, 'mech_bricks', cutout=True)
    m.box((0, 0, 0), (16, 2, 16), 'mech_bricks')
    m.box((0, 2, 12), (16, 13, 16), 'mech_bricks', faces={'north': 'mech_bricks_soot'})
    m.box((0, 2, 0), (3, 13, 12), 'mech_bricks', faces={'east': 'mech_bricks_soot'})
    m.box((13, 2, 0), (16, 13, 12), 'mech_bricks', faces={'west': 'mech_bricks_soot'})
    m.box((3, 10, 0), (13, 13, 12), 'mech_bricks', faces={'down': 'mech_bricks_soot', 'north': Shift('mech_bricks', 2)})
    for x0, x1 in ((3, 4.5), (11.5, 13)):
        m.box((x0, 8, 0.1), (x1, 10, 11.9), 'mech_bricks', faces={'down': 'mech_bricks_soot'})
    m.box((2.5, 12.5, -0.4), (13.5, 13.5, 0.8), 'mech_bricks')
    for z in (3, 11):
        m.box((3, 13, z), (13, 16, z + 2), 'mech_bricks', faces={'up': 'mech_bricks_soot', 'north': 'mech_bricks' if z == 3 else 'mech_bricks_soot',
                                                                 'south': 'mech_bricks_soot' if z == 3 else 'mech_bricks'})
    for x in (3, 11):
        m.box((x, 13, 5), (x + 2, 16, 11), 'mech_bricks', faces={'up': 'mech_bricks_soot', 'east': 'mech_bricks_soot' if x == 3 else 'mech_bricks',
                                                                 'west': 'mech_bricks' if x == 3 else 'mech_bricks_soot'})
    m.box((5, 13, 5), (11, 13.4, 11), 'mech_hot_flue' if lit else 'mech_flue', skip=ONLY_UP, glow=8 if lit else 0)
    for x in range(4, 13, 2):
        m.box((x - 0.4, 3, 0.6), (x + 0.4, 3.8, 11), Beam(IRON, 'z'))
    if lit:
        for a, b in (((3.4, 3.8, 2), (7.6, 5.2, 11)), ((8.2, 3.8, 1.5), (12.4, 5.6, 10)), ((6, 5.2, 4), (10, 6.4, 9))):
            m.box(a, b, Beam('mech_ember', 'z'), glow=13)
        for z, u in ((2.4, 0), (5, 6), (8, 2)):
            m.box((3.2, 4, z), (12.8, 10, z), At('mech_fire', u, 0), glow=15, shade=False)
        m.box((8, 4, 2), (8, 10, 11), At('mech_fire', 4, 0), glow=15, shade=False)
    else:
        m.box((3.4, 2, 1), (12.6, 2.8, 11.5), 'mech_ash', skip=('down',))
        for a, b in (((4, 3.8, 3), (7, 5, 9)), ((8.4, 3.8, 2.5), (11.6, 5.2, 8))):
            m.box(a, b, 'mech_ash')
    m.save()
facing_states('ventilation_furnace', {(('lit', False),): 'ventilation_furnace', (('lit', True),): 'ventilation_furnace_lit'})
item_from_block('ventilation_furnace')

# Drum casing open at both ends; the rotor turns just inside the outlet, a spider carries the shaft behind it.
m = Shape('mine_fan', 'mech_oak_boards')
m.tube('z', CENTRE, 16, 14, 2, 14, 'mech_oak_round', Boards('mech_oak_boards', 'z'), Boards('mech_dark_boards', 'z'))
for lo in (3, 11.5):
    m.hoop('z', 16, lo, lo + 1.5, grow=0.05, hollow=True)
for x in (0.5, 12.5):
    m.box((x, 0, 1), (x + 3, 2.2, 15), Beam(DARK, 'z'))
m.log('z', 1, 16, size=4, wood=IRON)
m.disc('z', CENTRE, 6, 2.2, 6, 'mech_iron_round', Beam(DARK, 'z'))
m.rays('z', CENTRE, -0.4, 3, 2.4, 6.8, 4, 4.6, OAK, count=8, texture='mech_fan_blade')
m.rays('z', CENTRE, 2.5, 3.1, 2.5, 6.7, 2.8, 4.5, PALE, count=8)
m.box((1.5, 7.2, 12), (14.5, 8.8, 13.2), Beam(IRON, 'x'))
m.box((7.2, 1.5, 12.1), (8.8, 14.5, 13.1), Beam(IRON, 'y'))
m.save()
facing_states('mine_fan')
item_from_block('mine_fan')

# Boards with tarred canvas over the joints; the ends of the boards show on top.
write('assets/trtr/models/block/brattice.json', {'parent': 'minecraft:block/cube_column', 'textures': {
    'end': 'trtr:block/mech_brattice_top', 'side': 'trtr:block/brattice'}})
states('brattice', {'': variant('brattice')})
item_from_block('brattice')

write('assets/trtr/models/block/waste_rock.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/waste_rock'}})
states('waste_rock', {'': variant('waste_rock')})
item_from_block('waste_rock')

# Withy cage one can see through, with a bird on the perch or on the floor.
for alive in (True, False):
    m = Shape('caged_bird' if alive else 'caged_bird_dead', 'mech_withy_beam', cutout=True)
    m.box((3.5, 0, 3.5), (12.5, 1, 12.5), Boards('mech_dark_boards', 'x'))
    for x in (4, 11):
        for z in (4, 11):
            m.box((x, 1, z), (x + 1, 9, z + 1), Beam(WITHY, 'y'))
    for x in (4, 11):
        m.box((x + 0.1, 8.5, 5), (x + 0.9, 9.3, 11), Beam(WITHY, 'z'))
    for z in (4, 11):
        m.box((5, 8.5, z + 0.1), (11, 9.3, z + 0.9), Beam(WITHY, 'x'))
    for z in (4.5, 11.5):
        m.box((5, 1, z), (11, 9, z), 'mech_cage_bars')
    for x in (4.5, 11.5):
        m.box((x, 1, 5), (x, 9, 11), 'mech_cage_bars')
    m.box((4.5, 9.4, 4.5), (11.5, 9.4, 11.5), 'mech_cage_bars')
    m.box((5.5, 9.4, 5.5), (10.5, 10.6, 10.5), Beam(WITHY, 'x'), faces={'up': 'mech_cage_bars', 'down': None})
    m.box((7.2, 10.6, 7.2), (8.8, 11.6, 8.8), Beam(WITHY, 'y'))
    m.box((7.6, 11.6, 6.8), (8.4, 13.2, 9.2), Beam(IRON, 'z'))
    m.box((5, 3.8, 7.6), (11, 4.5, 8.4), Beam(DARK, 'x'))
    feathers, wing = 'mech_bird', Shift('mech_bird', 0, 8)
    if alive:
        m.box((6.6, 4.5, 6.6), (9.4, 6.9, 10), feathers)
        m.box((7, 6.5, 5.6), (9, 8.5, 7.8), At('mech_bird', 0, 0), faces={
            'west': At('mech_bird', 13, 0), 'east': At('mech_bird', 13, 0)})
        m.box((7.6, 7, 4.8), (8.4, 7.6, 5.6), At('mech_bird', 13, 4))
        for x in (6.2, 9.2):
            m.box((x, 4.9, 7), (x + 0.6, 6.5, 10.6), wing)
        m.box((7.3, 4.6, 10), (8.7, 5.2, 12), wing)
    else:
        m.box((5.6, 1, 7), (9.4, 2.8, 10), feathers)
        m.box((9.4, 1, 7.5), (11, 2.7, 9.4), At('mech_bird', 0, 0), faces={'up': At('mech_bird', 13, 0), 'north': At('mech_bird', 13, 0)})
        m.box((11, 1.4, 8.1), (11.7, 2, 8.8), At('mech_bird', 13, 4))
        m.box((5.4, 1, 5.4), (8.4, 1.5, 7), wing)
        for x in (6.4, 7.6):
            m.box((x, 2.8, 8.2), (x + 0.4, 4, 8.6), At('mech_bird', 13, 4))
    m.save()
states('caged_bird', {'alive=true': variant('caged_bird'), 'alive=false': variant('caged_bird_dead')})
item_from_block('caged_bird', gui=((30, 225, 0), (0, 1, 0), 0.9))

# Davy lamp: brass oil font and hood, gauze one can see the flame through. The flame tells the firedamp.
FLAMES = ['safety_lamp_lit', 'safety_lamp_gas', 'safety_lamp_cap', 'safety_lamp_blue']
for index, name in enumerate(['safety_lamp', *FLAMES]):
    m = Shape(name, 'mech_brass_boards', cutout=True)
    m.log('y', 0, 2, size=6, wood=BRASS, grow=0.5)
    m.log('y', 2, 2.8, size=6, wood=BRASS)
    if index:
        for angle in (45, -45):
            m.box((5.6, 2.8, 8), (10.4, 8.8, 8), At('mech_lamp_flame', 4 * (index - 1), 1, 4, 6), rot=('y', angle), glow=15, shade=False)
    m.box((7.6, 2.8, 7.6), (8.4, 3.5, 8.4), Beam(BRASS, 'y'))
    m.disc('y', CENTRE, 6, 2.8, 8.8, 'mech_gauze', 'mech_gauze', caps=(False, False))
    for x, z in ((4.9, 4.9), (10.4, 4.9), (4.9, 10.4), (10.4, 10.4)):
        m.box((x, 1.5, z), (x + 0.7, 9.4, z + 0.7), Beam(BRASS, 'y'))
    m.log('y', 8.8, 10, size=6, wood=BRASS, grow=0.5)
    m.log('y', 10, 11, size=4, wood=BRASS)
    for x in (6.4, 8.9):
        m.box((x, 11, 7.7), (x + 0.7, 13, 8.3), Beam(BRASS, 'y'))
    m.box((6.4, 13, 7.7), (9.6, 13.7, 8.3), Beam(BRASS, 'x'))
    m.save()
states('safety_lamp', {
    **{f'flame={flame},lit=false': variant('safety_lamp') for flame in range(4)},
    **{f'flame={flame},lit=true': variant(FLAMES[flame]) for flame in range(4)}})
item_from_block('safety_lamp', gui=((30, 225, 0), (0, 1, 0), 1.0))

write('assets/trtr/models/block/spent_torch.json', {
    'parent': 'minecraft:block/template_torch', 'render_type': 'minecraft:cutout',
    'textures': {'torch': 'trtr:block/spent_torch'}})
write('assets/trtr/models/block/spent_wall_torch.json', {
    'parent': 'minecraft:block/template_torch_wall', 'render_type': 'minecraft:cutout',
    'textures': {'torch': 'trtr:block/spent_torch'}})
states('spent_torch', {'': variant('spent_torch')})
states('spent_wall_torch', {f'facing={facing}': variant('spent_wall_torch', y=turn)
                            for facing, turn in {'east': 0, 'south': 90, 'west': 180, 'north': 270}.items()})

# Graduated staff in a stone foot, with the float that rides up it.
m = Shape('sump_gauge', 'sump_gauge')
m.disc('y', CENTRE, 8, 0, 1.6, 'mech_stone', 'mech_stone')
m.box((6, 1.6, 6), (10, 15, 10), 'sump_gauge')
m.box((5.6, 15, 5.6), (10.4, 16, 10.4), Beam(DARK, 'y'))
m.disc('y', CENTRE, 8, 3.6, 5.4, 'mech_dark_round', Band(DARK, 'y'))
m.hoop('y', 8, 4.2, 4.8, grow=0.15)
m.box((9.8, 5.4, 9.8), (10.8, 13, 10.8), Beam(IRON, 'y'))
m.box((9.6, 12.4, 5.8), (10.6, 13.4, 9.8), Beam(IRON, 'z'))
m.save()
states('sump_gauge', {'': variant('sump_gauge')})
item_from_block('sump_gauge')

for model, parent in {'wooden_rail': 'rail_flat', 'wooden_rail_corner': 'rail_curved',
                      'wooden_rail_raised_ne': 'template_rail_raised_ne',
                      'wooden_rail_raised_sw': 'template_rail_raised_sw'}.items():
    texture = 'wooden_rail_corner' if model == 'wooden_rail_corner' else 'wooden_rail'
    write(f'assets/trtr/models/block/{model}.json', {
        'parent': f'minecraft:block/{parent}', 'render_type': 'minecraft:cutout',
        'textures': {'rail': f'trtr:block/{texture}'}})
states('wooden_rail', {f'shape={shape}': variant(model, y=y) for shape, (model, y) in {
    'north_south': ('wooden_rail', 0), 'east_west': ('wooden_rail', 90),
    'ascending_east': ('wooden_rail_raised_ne', 90), 'ascending_west': ('wooden_rail_raised_sw', 90),
    'ascending_north': ('wooden_rail_raised_ne', 0), 'ascending_south': ('wooden_rail_raised_sw', 0),
    'south_east': ('wooden_rail_corner', 0), 'south_west': ('wooden_rail_corner', 90),
    'north_west': ('wooden_rail_corner', 180), 'north_east': ('wooden_rail_corner', 270)}.items()})

# Jack roll over the shaft: forked posts, a log drum with a few turns of rope, a crank, the bucket below.
m = Shape('windlass', 'mech_oak_boards')
for x in (1, 13):
    m.box((x - 0.5, 0, 0.5), (x + 2.5, 1.8, 15.5), Beam(DARK, 'z'))
    m.box((x, 1.8, 7), (x + 2, 9.4, 9), Beam(OAK, 'y'))
    for z, angle in ((3.2, 22.5), (11.2, -22.5)):
        m.box((x + 0.2, 1, z), (x + 1.8, 9.6, z + 1.6), Beam(OAK, 'y'), rot=('x', angle, (8, 1.8, z + 0.8)))
    for z in (4.1, 10.7):
        m.box((x + 0.1, 8.8, z), (x + 1.9, 14, z + 1.2), Beam(OAK, 'y'))
    m.box((x - 0.1, 7.8, 4), (x + 2.1, 9.2, 12), Beam(OAK, 'z'))
m.log('x', 0.4, 15.6, size=6, wood=PALE, centre=(8, 11.5))
m.disc('x', (8, 11.5), 8, 5, 11, 'mech_oak_round', Coil('mech_rope_coil', 'x'))
m.box((-0.6, 10.8, 7.3), (0.4, 12.2, 8.7), Beam(IRON, 'x'))
m.box((-1.6, 7, 7.2), (-0.6, 12.4, 8.8), Beam(IRON, 'y'))
m.box((-4, 7, 7.4), (-1.6, 8.2, 8.6), Beam(OAK, 'x'))
m.box((7.5, 5.4, 3.9), (8.5, 11, 4.9), Coil('mech_rope_coil', 'z'))
m.box((6.2, 4.6, 4), (9.8, 5.4, 5), Beam(IRON, 'x'))
for x in (6.2, 9.2):
    m.box((x, 3.6, 4.1), (x + 0.6, 4.6, 4.9), Beam(IRON, 'y'))
m.box((5.8, 0.1, 2.3), (10.2, 0.6, 6.7), Boards('mech_dark_boards', 'x'))
for x in (5.6, 9.8):
    m.box((x, 0, 2.1), (x + 0.6, 3.8, 6.9), Boards('mech_oak_boards', 'y'))
for z in (2.1, 6.3):
    m.box((6.2, 0, z), (9.8, 3.8, z + 0.6), Boards('mech_oak_boards', 'y'))
m.save()
facing_states('windlass')
item_from_block('windlass', gui=((30, 225, 0), (0, 0, 0), 0.6))

# The chute falls one block per block towards the north, so that lengths laid as a stair make one slide.
m = Shape('ore_chute', 'ore_chute')
tilt = ('x', -45, (8, 6, 8))
reach = 8 * 2 ** 0.5
for z0, z1 in ((8 - reach, 8), (8, 8 + reach)):
    m.box((1.5, 5, z0), (14.5, 6.4, z1), 'ore_chute', faces={'north': None if z0 == 8 else Beam(OAK, 'x'),
                                                             'south': None if z1 == 8 else Beam(OAK, 'x')}, rot=tilt)
    for x in (0.2, 14.3):
        m.box((x, 5.05, z0), (x + 1.5, 11, z1), Boards('mech_oak_boards', 'z'),
              skip=('south',) if z1 == 8 else ('north',), rot=tilt)
for z in (1, 13):
    m.box((0.4, 4.4, z), (15.6, 5.05, z + 2), Beam(DARK, 'x'), rot=tilt)
for x in (1, 13):
    m.box((x + 0.2, 0, 12.4), (x + 1.8, 9, 14), Beam(DARK, 'y'))
m.save()
facing_states('ore_chute')
item_from_block('ore_chute', gui=((30, 45, 0), (0, 0, 0), 0.55))

# Wheel ahead, handles towards the player, an open tray with a raked front board.
m = Shape('wheelbarrow', 'mech_oak_boards')
for x in (4, 10.5):
    m.box((x, 4.6, 0), (x + 1.5, 6, 16), Beam(OAK, 'z'))
    m.box((x + 0.1, 4.7, 16), (x + 1.4, 5.9, 19.5), Beam(DARK, 'z'))
    m.box((x + 0.1, 0, 11), (x + 1.4, 4.6, 12.5), Beam(OAK, 'y'))
m.box((5.4, 1.4, 11.2), (10.6, 2.6, 12.2), Beam(OAK, 'x'))
m.ring('x', (2, 4), 2.6, 4, 7.2, 8.8, DARK, count=8)
m.rays('x', (2, 4), -0.5, 0.5, 0, 2.8, 7.4, 8.6, OAK, count=4)
m.ring('x', (2, 4), 3.95, 4.3, 7.3, 8.7, IRON, count=8)
m.box((4.2, 3.4, 1.4), (11.8, 4.6, 2.6), Beam(IRON, 'x'))
m.box((2.5, 6.05, 5), (13.5, 7, 14.5), Boards('mech_oak_boards', 'x'))
for x in (1.6, 13.2):
    m.box((x, 6, 4.6), (x + 1.2, 11.4, 15), Boards('mech_oak_boards', 'z'))
    m.box((x - 0.2, 6.4, 9), (x + 1.4, 11.8, 10.2), Beam(IRON, 'y'))
m.box((2.8, 7, 13.6), (13.2, 11, 14.8), Boards('mech_oak_boards', 'x'))
m.box((2.8, 6, 4.8), (13.2, 12.4, 5.9), Boards('mech_oak_boards', 'x', 2), rot=('x', -22.5, (8, 6.4, 5.4)))
m.save()
facing_states('wheelbarrow')
item_from_block('wheelbarrow', gui=((30, 135, 0), (0, 1, 0), 0.62))

# ---- loot
for name in ['ventilation_furnace', 'mine_fan', 'brattice', 'safety_lamp', 'sump_gauge', 'wooden_rail', 'windlass',
             'ore_chute', 'waste_rock']:
    drops_self(name)
block_loot('spent_torch', [pool('minecraft:stick', [{'condition': 'minecraft:survives_explosion'}])])
block_loot('caged_bird', [pool('caged_bird', [state_is('caged_bird', alive=True)]),
                          pool('wicker_basket', [state_is('caged_bird', alive=False)])])
block_loot('wheelbarrow', [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:wheelbarrow', 'functions': [{
    'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:container']}]}]}])

# ---- tags
tag('block', 'firedamp_source', ['trtr:lignite_seam', 'trtr:bituminous_coal_seam', 'trtr:anthracite_seam',
                                 'minecraft:coal_ore', 'minecraft:deepslate_coal_ore', 'minecraft:coal_block'])
tag('block', 'torches', ['minecraft:torch', 'minecraft:wall_torch'])
tag('block', 'open_flames', ['minecraft:torch', 'minecraft:wall_torch', 'minecraft:soul_torch', 'minecraft:soul_wall_torch',
                             '#minecraft:candles', '#minecraft:candle_cakes', '#minecraft:fire', 'minecraft:lantern',
                             'minecraft:soul_lantern', 'minecraft:furnace', 'minecraft:blast_furnace', 'minecraft:smoker',
                             'trtr:oil_lamp', 'trtr:tallow_candle', '#trtr:open_flames/large'])
tag('block', 'open_flames/large', ['#minecraft:campfires', 'trtr:ventilation_furnace'])
tag('block', 'rails', ['trtr:wooden_rail'], 'minecraft')
tag('item', 'rails', ['trtr:wooden_rail'], 'minecraft')
tag('item', 'materials/copper_gauze', ['trtr:copper_gauze'])
tag('block', 'mineable/axe', [f'trtr:{name}' for name in [
    'mine_fan', 'brattice', 'caged_bird', 'sump_gauge', 'wooden_rail', 'windlass', 'ore_chute', 'wheelbarrow']], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:ventilation_furnace', 'trtr:safety_lamp'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:waste_rock'], 'minecraft')

# ---- translations
lang({
    'block.trtr.ventilation_furnace': ('通风炉', 'Ventilation Furnace'),
    'block.trtr.mine_fan': ('矿井风机', 'Mine Fan'),
    'block.trtr.brattice': ('风墙', 'Brattice'),
    'block.trtr.caged_bird': ('笼中鸟', 'Caged Bird'),
    'block.trtr.safety_lamp': ('安全灯', 'Safety Lamp'),
    'block.trtr.spent_torch': ('燃尽的火把', 'Spent Torch'),
    'block.trtr.spent_wall_torch': ('燃尽的火把', 'Spent Torch'),
    'block.trtr.sump_gauge': ('水位标尺', 'Sump Gauge'),
    'block.trtr.wooden_rail': ('木轨', 'Wooden Rail'),
    'block.trtr.windlass': ('辘轳', 'Windlass'),
    'block.trtr.ore_chute': ('溜矿槽', 'Ore Chute'),
    'block.trtr.wheelbarrow': ('手推车', 'Wheelbarrow'),
    'block.trtr.waste_rock': ('废石充填', 'Waste Rock Fill'),
    'item.trtr.copper_gauze': ('铜丝网', 'Copper Gauze'),
    'item.trtr.candle_cap': ('烛帽', 'Candle Cap'),
    'gamerule.trtrMineAtmosphere': ('井下空气：耗氧、瓦斯与通风', 'Mine air: oxygen, firedamp and ventilation'),
    'gamerule.trtrMineSeepage': ('地下水位以下的采空区渗水', 'Workings below the water table take in water'),
    'message.trtr.no_air_to_burn': ('空气太差，点不着', 'The air is too bad for anything to burn'),
    'message.trtr.safety_lamp_unlit': ('灯灭着：添一份油脂', 'The lamp is out: add tallow or oil'),
    'message.trtr.safety_lamp_flame_0': ('火焰正常：没有瓦斯', 'A steady flame: no firedamp'),
    'message.trtr.safety_lamp_flame_1': ('焰尖有一圈淡蓝：有瓦斯', 'A faint blue cap on the flame: firedamp about'),
    'message.trtr.safety_lamp_flame_2': ('蓝焰罩满了灯网：瓦斯到了爆炸限，立刻撤出明火',
                                          'The blue cap fills the gauze: firedamp at the explosive level, get every flame out'),
    'message.trtr.safety_lamp_flame_3': ('火焰拉长发蓝：瓦斯多得烧不起来，人会窒息',
                                          'A long blue flame: too much firedamp to explode, enough to smother'),
    'message.trtr.caged_bird_alive': ('鸟在叫：空气还行', 'The bird is singing: the air will do'),
    'message.trtr.caged_bird_dead': ('鸟倒下了：这里的空气有毒或缺氧', 'The bird has dropped: the air here is foul'),
    'message.trtr.sump_gauge_dry': ('附近没有渗水的采空区', 'No wet workings nearby'),
    'message.trtr.sump_gauge_drained': ('渗水 %s mB/分，全部从平硐自流排出', 'Inflow %s mB/min, all of it runs out by the adit'),
    'message.trtr.sump_gauge': ('渗水 %s mB/分，扬程 %s 格，排水需 %s W', 'Inflow %s mB/min, lift %s blocks, pumping needs %s W'),
    'message.trtr.mine_air': ('氧气 %s%%', 'Oxygen %s%%'),
    'message.trtr.mine_fan_status': ('风机 %s W，每分钟换气 %s%% · %s', 'Fan %s W, changing %s%% of the air a minute · %s'),
    'message.trtr.windlass_nothing': ('下面 10 格内没有容器', 'No container within 10 blocks below'),
    'message.trtr.windlass_no_water': ('下面 10 格内没有水', 'No water within 10 blocks below'),
    'tooltip.trtr.ventilation_furnace': ('井底烧火拔风：矿井有两个开口时每分钟换气 60%。明火，瓦斯矿禁用',
                                         'A fire at the shaft bottom: 60% of the air a minute with two openings. A naked flame'),
    'tooltip.trtr.mine_fan': ('500 W：给相邻的井下空间每分钟换气 90%', '500 W: changes 90% of the air a minute in the workings beside it'),
    'tooltip.trtr.brattice': ('不透风的隔断，把风引到工作面；门也不透风', 'An airtight partition to lead the draught to the face; doors are airtight too'),
    'tooltip.trtr.caged_bird': ('一氧化碳和缺氧时比人先倒下', 'Drops before a miner would notice carbon monoxide or bad air'),
    'tooltip.trtr.safety_lamp': ('铜网罩住火焰，不引爆瓦斯；空手右键看焰高', 'Gauze round the flame: will not fire the gas. Use to read the flame'),
    'tooltip.trtr.spent_torch': ('用火把或打火石重新点着', 'Relight it with a torch or flint and steel'),
    'tooltip.trtr.candle_cap': ('戴着照路 20 分钟；是明火', 'Lights the way for 20 minutes when worn; a naked flame'),
    'tooltip.trtr.sump_gauge': ('读出渗水量和所需的排水功率', 'Reads the inflow and the power needed to pump it out'),
    'tooltip.trtr.wooden_rail': ('便宜的轨道，矿车只有一半速度', 'Cheap track; carts run at half speed'),
    'tooltip.trtr.windlass': ('架在井口：空手提上井底容器里的东西，拿桶提水，最深 10 格',
                              'Over a shaft: winds up what is in the container below, or a bucket of water; 10 blocks at most'),
    'tooltip.trtr.ore_chute': ('靠重力往前下方送料，一节接一节', 'Feeds downhill by gravity, one length into the next'),
    'tooltip.trtr.wheelbarrow': ('18 格，连货搬走；挨着碎石堆时一铲直接装进去', '18 slots, carried loaded; shovel rubble straight into it'),
    'tooltip.trtr.waste_rock': ('回填采空区：撑住顶板，也不再渗水', 'Backfill: holds the roof and stops the seepage'),
})

# ---- running (docs/033): the fan's blades blur while its shaft turns.
from trtr_gen import running_states  # noqa: E402

running_states('mine_fan', ['mech_fan_blade', 'mech_oak_round'])

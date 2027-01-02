"""M3c power (docs/018 机械动力, docs/013 水力 / 木工与机械件): recipes, models, loot, tags, translations.

Woodworking-bench recipes are data (data/trtr/trtr/woodworking/*.json, the BENCH table below), read by
com.trtr.power.WoodworkingLoader; the handful of hand-crafting recipes are ordinary recipes. Block models are built with
scripts/model_kit/mech.py; their textures come from scripts/paint_upgrade_mech_textures.py.
"""
from model_kit.mech import (At, Band, Beam, Boards, Coil, Shape, Shift, facing_states, item_from_block, key, states, variant)
from model_kit.boxes import Model, block_states, held_model
from trtr_gen import drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

OAK, DARK, WET, IRON, CAST = 'mech_oak', 'mech_dark', 'mech_wet', 'mech_iron', 'mech_cast'
CENTRE = (8, 8)


def axis_states(name, models=None, item=None):
    """Blockstate for a block with a three-way axis; the base model runs along Y.
    models: extra properties (tuple of pairs) -> model name."""
    models = models or {(): name}
    states(name, {key({'axis': axis, **dict(extra)}): variant(model, **rotation)
                  for extra, model in models.items()
                  for axis, rotation in {'y': {}, 'x': {'x': 90, 'y': 90}, 'z': {'x': 90}}.items()})
    item_from_block(name, next(iter(models.values())))


# Machines that work in strokes have nothing to blur, so their running model is built, not derived: the
# moving part at the other end of its stroke, see-through after-images (Shape.ghost) of where it has just been.
STROKE = {(('running', False),): '', (('running', True),): '_running'}


def stroke_states(name, **options):
    facing_states(name, {extra: name + suffix for extra, suffix in STROKE.items()}, **options)


# ---- hand-crafting recipes (the bench itself and the parts a bench cannot make)
shaped('woodworking_bench', ['PP', 'LL'], {'P': '#minecraft:planks', 'L': '#minecraft:logs'})
shaped('iron_shaft', ['I', 'I'], {'I': 'minecraft:iron_ingot'}, count=2)
shaped('barrel_hoop', ['NN', 'NN'], {'N': 'minecraft:iron_nugget'})
shapeless('drive_belt', ['minecraft:leather', 'minecraft:leather', 'rope'])
# The plane: a wooden stock with a chisel head wedged in as the iron (docs/013: saw, plane and chisel come before the bench).
shaped('hand_plane', ['PH', 'PP'], {'P': '#minecraft:planks', 'H': 'iron_chisel_head'})
unlock('hand_plane', 'iron_chisel_head')
item_model('hand_plane', parent='minecraft:item/handheld')
tag('item', 'woodworking_tools/saw', [{'id': 'trtr:iron_saw', 'required': False}])
tag('item', 'woodworking_tools/plane', ['trtr:hand_plane'])
tag('item', 'woodworking_tools/chisel', ['#trtr:chisels'])

# ---- woodworking-bench recipes: data, read by com.trtr.power.WoodworkingLoader (data packs may add, change or remove them).
# name: (output count, [(ingredient, count)], tools). '#' starts a tag. Order is the order of the patterns on the bench.
PLANKS, LOGS, WOOL = '#minecraft:planks', '#minecraft:logs', '#minecraft:wool'
JOINERY = ['saw', 'plane', 'chisel']   # shaped parts
FITTING = ['saw', 'chisel']            # machines put together from finished parts
BENCH = {
    'wooden_gear': (1, [(PLANKS, 4), ('minecraft:stick', 1)], JOINERY),
    'wooden_shaft': (2, [(LOGS, 1)], JOINERY),
    'wheel_spoke': (2, [(PLANKS, 1)], JOINERY),
    'wheel_paddle': (2, [(PLANKS, 1)], JOINERY),
    'barrel_stave': (2, [(PLANKS, 1)], JOINERY),
    'barrel': (1, [('barrel_stave', 8), ('barrel_hoop', 2)], JOINERY),
    'gearbox': (1, [('wooden_gear', 4), (PLANKS, 4)], FITTING),
    'camshaft': (1, [('wooden_shaft', 1), (PLANKS, 2)], FITTING),
    'pulley': (1, [('wooden_shaft', 1), ('wheel_spoke', 2)], FITTING),
    'clutch': (1, [('wooden_shaft', 1), ('wooden_gear', 2), ('minecraft:redstone', 1)], FITTING),
    'flywheel': (1, [('wooden_shaft', 1), ('wheel_spoke', 4), ('minecraft:iron_ingot', 2)], FITTING),
    'hand_crank': (1, [('wooden_shaft', 1), ('minecraft:stick', 2)], FITTING),
    'animal_whim': (1, [('wooden_gear', 1), (LOGS, 2), ('rope', 2)], FITTING),
    'undershot_wheel': (1, [('wooden_shaft', 1), ('wheel_spoke', 8), ('wheel_paddle', 8)], FITTING),
    'overshot_wheel': (1, [('wooden_shaft', 1), ('wheel_spoke', 8), ('wheel_paddle', 8), (PLANKS, 4)], FITTING),
    'windmill': (1, [('wooden_shaft', 1), ('wheel_spoke', 4), ('canvas', 4)], FITTING),
    'powered_bellows': (1, [('bellows', 1), (PLANKS, 2), ('minecraft:stick', 1)], FITTING),
    'trip_hammer': (1, [(LOGS, 2), ('minecraft:iron_ingot', 2), ('wooden_shaft', 1)], FITTING),
    'stamp_mill': (1, [(LOGS, 3), ('minecraft:iron_ingot', 3), (PLANKS, 4)], FITTING),
    'millstone': (1, [('millstone_wheel', 2), ('wooden_gear', 1)], FITTING),
    'saw': (1, [('minecraft:iron_ingot', 2), (PLANKS, 4), ('wooden_gear', 1)], FITTING),
    'chain_pump': (1, [('minecraft:chain', 3), (PLANKS, 4), ('wooden_gear', 1)], FITTING),
    'winch': (1, [('wooden_shaft', 1), (PLANKS, 4), ('rope', 2)], FITTING),
    'bellows_beam': (1, [(PLANKS, 2), ('minecraft:stick', 1)], FITTING),
}
for order, (name, (count, inputs, tools)) in enumerate(BENCH.items()):
    write(f'data/trtr/trtr/woodworking/{name}.json', {
        'output': f'trtr:{name}', 'count': count, 'order': 10 * (order + 1), 'tools': tools,
        'inputs': [{'tag': what[1:], 'count': n} if what.startswith('#') else
                   {'item': what if ':' in what else f'trtr:{what}', 'count': n} for what, n in inputs]})
for recipe, ingredient in {'woodworking_bench': 'minecraft:oak_planks', 'iron_shaft': 'minecraft:iron_ingot',
                           'barrel_hoop': 'minecraft:iron_nugget', 'drive_belt': 'minecraft:leather'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['wooden_gear', 'wheel_spoke', 'wheel_paddle', 'barrel_stave', 'barrel_hoop', 'drive_belt']:
    item_model(name)

# ---- care of bearings: a bottle that oils them by itself, and a rod to listen with
shaped('drip_oiler', ['B', 'F'], {'B': 'minecraft:glass_bottle', 'F': 'brass_fitting'})
unlock('drip_oiler', 'brass_fitting')
shaped('listening_rod', [' P', 'B '], {'P': PLANKS, 'B': 'wrought_iron_bar'})
unlock('listening_rod', 'wrought_iron_bar')
item_model('listening_rod', parent='minecraft:item/handheld')
tag('block', 'liquid_ports', ['trtr:drip_oiler'])
tag('block', 'mineable/pickaxe', ['trtr:drip_oiler'], 'minecraft')
drops_self('drip_oiler')
# The bottle stands neck down in a brass cup; four copper pipes lead the drops to the bearings round it and below.
for level in range(4):
    bottle = Model(f'drip_oiler_{level}', base='voltmeter', particle='part/brass')
    bottle.bar((7, 0, 7), (9, 3, 9), 'copper')
    bottle.bar((6, 3, 6), (10, 5, 10), 'brass')
    for a, b, c, d in (((0.5, 2, 7.5), (7, 3, 8.5), (0.5, 0, 7.5), (1.5, 2, 8.5)), ((9, 2, 7.5), (15.5, 3, 8.5), (14.5, 0, 7.5), (15.5, 2, 8.5)),
                       ((7.5, 2, 0.5), (8.5, 3, 7), (7.5, 0, 0.5), (8.5, 2, 1.5)), ((7.5, 2, 9), (8.5, 3, 15.5), (7.5, 0, 14.5), (8.5, 2, 15.5))):
        bottle.bar(a, b, 'copper')
        bottle.bar(c, d, 'copper')
    bottle.bar((6, 13, 6), (10, 14, 10), 'brass')
    bottle.bar((7, 14, 7), (9, 16, 9), 'brass')
    if level:
        bottle.bar((6, 5, 6), (10, 5 + (2, 5, 7.5)[level - 1], 10), 'oil')
    bottle.box((5.5, 5, 5.5), (10.5, 13, 10.5), 'glass', layer='translucent')
    bottle.write()
block_states('drip_oiler', {f'oil={level}': f'drip_oiler_{level}' for level in range(4)}, facing=False)
held_model('drip_oiler', 'drip_oiler_3')

# ---- transmission: round axles along Y, carried past every block edge on the block's centre line
m = Shape('wooden_shaft', 'mech_oak_boards')
m.log('y')
for lo in (1, 13.5):
    m.hoop('y', 6, lo, lo + 1.5)
m.save()
axis_states('wooden_shaft')

# The joint at the far end (the one towards greater coordinates) shows what holds it: bolts sunk in flush, nails with their heads
# standing out, a collar of leather or rubber, or nothing but stubs and daylight when the nails have gone (power.FlangedShaftBlock).
FLANGES = {'bolted': 'iron_shaft', 'pinned': 'iron_shaft_pinned', 'sheared': 'iron_shaft_sheared', 'leather': 'iron_shaft_leather', 'rubber': 'iron_shaft_rubber'}
for flange, name in FLANGES.items():
    m = Shape(name, 'mech_iron_boards')
    far = {'sheared': 12.4, 'leather': 13.3, 'rubber': 13.3}.get(flange, 14.5)
    m.log('y', 1, far + 0.5, size=4, wood=IRON)
    for lo in (0, far):
        m.disc('y', CENTRE, 7, lo, lo + 1.5, 'mech_flange', Band(CAST, 'y'))
    bolts = [(8 + a * 2.6, 8 + b * 2.6) for a, b in ((1, 0), (0, 1), (-1, 0), (0, -1))]
    if flange == 'pinned':
        for x, z in bolts:
            m.box((x - 0.35, 13.1, z - 0.35), (x + 0.35, 14.5, z + 0.35), Beam(IRON, 'y'))
            m.box((x - 0.65, 12.7, z - 0.65), (x + 0.65, 13.1, z + 0.65), Beam(CAST, 'y'))
    elif flange == 'sheared':
        for turn, (x, z) in enumerate(bolts):
            m.box((x - 0.35, 13.9, z - 0.35), (x + 0.35, (14.6, 15.1, 14.3, 14.9)[turn], z + 0.35), Beam(IRON, 'y'), rot=('x' if turn % 2 else 'z', 22.5 if turn < 2 else -22.5, (x, 13.9, z)))
    elif flange in ('leather', 'rubber'):
        soft = 'mech_bellows_leather' if flange == 'leather' else 'mech_rubber'
        m.disc('y', CENTRE, 8, 14.8, 16, soft, Coil(soft, 'y'))
        for x, z in bolts:
            m.box((x - 0.6, 12.7, z - 0.6), (x + 0.6, 13.3, z + 0.6), Beam(CAST, 'y'))
    m.save()
axis_states('iron_shaft', {(('flange', flange),): name for flange, name in FLANGES.items()})

# The lobes are wedged into mortises round the hub; how many, how high and where is carved by hand, so power.client.ShaftClient
# draws them (camshaft_lobe, pointing along +Z). The item shows the shaft as it leaves the bench: two, facing away from each other.
def cam_hub(shape):
    shape.log('y')
    shape.disc('y', CENTRE, 8, 4, 12, 'mech_dark_round', Band(DARK, 'y'))
    for lo in (0.5, 14):
        shape.hoop('y', 6, lo, lo + 1.5)


def cam_lobe(shape, side):
    shape.lobe('y', CENTRE, -1.9, 1.9, 3, 6.5, 5, 11, side, 0, DARK)
    shape.lobe('y', CENTRE, -1.7, 1.7, 6.5, 7.5, 5.25, 10.75, side, 0, IRON, along='t')


for name, sides in {'camshaft': (), 'camshaft_lobe': (0,), 'camshaft_plain': (0, 2)}.items():
    m = Shape(name, 'mech_dark_boards')
    if name != 'camshaft_lobe':
        cam_hub(m)
    for side in sides:
        cam_lobe(m, side)
    m.save()
axis_states('camshaft')
item_from_block('camshaft', 'camshaft_plain')

# The two jaws carry four teeth each; engaged they interlock, released the shaft is parted.
for name, low, high in (('clutch', 3, 13), ('clutch_open', 0.5, 15.5)):
    m = Shape(name, 'mech_oak_boards')
    m.log('y', 0, low + 0.5)
    m.log('y', high - 0.5, 16)
    for y, turn, teeth in ((low, 0, (low + 3, low + 6.8)), (high - 3, 45, (high - 6.8, high - 3))):
        m.disc('y', CENTRE, 10, y, y + 3, 'mech_dark_round', Band(DARK, 'y'))
        m.hoop('y', 10, y + 1, y + 2, grow=0.2)
        m.rays('y', CENTRE, -1.6, 1.6, 2, 5, *teeth, IRON, count=4, along='w', start=turn)
    m.save()
axis_states('clutch', {(('powered', False),): 'clutch', (('powered', True),): 'clutch_open'})

# Stepped cone: three belt steps, 14, 10 and 7 across (process.Shafting.coneRadius). The cone at the other end of the belt
# is set the other way round (flipped), so the belt runs straight on every step. The lever carries an idler roller that
# presses on the belt or swings clear. The cone turns (pulley_rotor, drawn by power.client.ShaftClient), the lever stays.
def cone(m):
    m.log('y', 0, 3.5)
    m.log('y', 12.5, 16)
    for (lo, hi), size in zip(((3.5, 6.5), (6.5, 9.5), (9.5, 12.5)), (14, 10, 7)):
        m.disc('y', CENTRE, size, lo, hi, 'mech_pulley_face' if size == 14 else 'mech_oak_round', Coil('mech_belt_drum', 'y'))


def idler(m, swing):
    pivot = (8, 13, 8)
    m.box((3.5, 12.6, 6.5), (12.5, 14, 9.5), Beam(IRON, 'x'))
    m.box((12, 12.7, 7), (16, 13.8, 9), Beam(OAK, 'x'), rot=('z', swing, pivot))
    m.box((14.5, 5.8, 7.5), (15.5, 12.7, 8.5), Beam(IRON, 'y'), rot=('z', swing, pivot))
    m.disc('y', (15, 8), 4, 6.8, 9.4, Shift('mech_dark_round', -7), Beam(DARK, 'y'), rot=('z', swing, pivot))


for name, swing in (('pulley', 0), ('pulley_released', 22.5)):
    m = Shape(name, 'mech_oak_boards')
    cone(m)
    idler(m, swing)
    m.save()
    m = Shape(name + '_frame', 'mech_oak_boards')
    idler(m, swing)
    m.save()
m = Shape('pulley_rotor', 'mech_oak_boards')
cone(m)
m.save()
states('pulley', {key({'axis': axis, 'engaged': engaged, 'flipped': flipped}): variant('pulley' if engaged else 'pulley_released', **rotation)
                  for engaged in (True, False) for flipped in (False, True)
                  for axis, rotation in ({'y': {'x': 180}, 'x': {'x': 270, 'y': 90}, 'z': {'x': 270}} if flipped
                                         else {'y': {}, 'x': {'x': 90, 'y': 90}, 'z': {'x': 90}}).items()})
item_from_block('pulley')

m = Shape('flywheel', 'mech_dark_boards')
m.log('y')
m.disc('y', CENTRE, 8, 3.5, 12.5, 'mech_dark_round', Beam(DARK, 'y'))
m.hoop('y', 8, 4, 5)
m.hoop('y', 8, 11, 12)
m.rays('y', CENTRE, -1, 1, 3, 5.6, 6.5, 9.5, OAK, count=8)
m.ring('y', CENTRE, 5.2, 7.2, 5, 11, DARK)
m.ring('y', CENTRE, 7.0, 7.95, 5.8, 10.2, IRON)
m.save()
axis_states('flywheel')

# Open timber frame. The wheel sits on the box's own axis (Y here), the pinions on the other four faces; the bigger the
# wheel against the pinions, the more they gain on it. The wheels turn: one model per size, drawn by power.client.ShaftClient.
GEARS = {1: (8, 8), 2: (10, 7), 3: (10, 5), 4: (12, 7), 5: (12, 6), 6: (12, 5)}


def timber(m):
    for x in (0, 14):
        for z in (0, 14):
            m.box((x, 2, z), (x + 2, 14, z + 2), Beam(DARK, 'y'))
    for y in (0, 14):
        for x in (0, 14):
            m.box((x, y, 2), (x + 2, y + 2, 14), Beam(DARK, 'z'))
        for z in (0, 14):
            m.box((0, y, z), (16, y + 2, z + 2), Beam(DARK, 'x'))
    m.box((2.5, 2.5, 2.5), (13.5, 13.5, 13.5), 'mech_gearbox_inside')


def wheels(m, axis, size):
    """The two wheels of one axis and the stub axles they sit on."""
    for lo, hi, tip in ((1, 2.5, 0), (13.5, 15, 16)):
        m.gear(axis, CENTRE, size, lo, hi, 'mech_gear_face' if size == 8 else 'mech_oak_round', Band(OAK, axis), OAK, teeth=1.6 if size < 12 else 1)
        m.disc(axis, CENTRE, 4, min(tip, lo), max(tip, hi), 'mech_iron_round', Beam(IRON, axis), caps=(tip == 0, tip == 16))


m = Shape('gearbox_frame', 'mech_dark_boards')
timber(m)
m.save()
for size in sorted({size for pair in GEARS.values() for size in pair}):
    m = Shape(f'gearbox_wheels_{size}', 'mech_dark_boards')
    wheels(m, 'y', size)
    m.save()
for ratio, (wheel, pinion) in GEARS.items():
    m = Shape('gearbox' if ratio == 1 else f'gearbox_{ratio}', 'mech_dark_boards')
    timber(m)
    for axis in 'xyz':
        wheels(m, axis, wheel if axis == 'y' else pinion)
    m.save()
axis_states('gearbox', {(('ratio', ratio),): 'gearbox' if ratio == 1 else f'gearbox_{ratio}' for ratio in GEARS})

# ---- sources
# Trestle with a cranked axle: the handle is on the player's side, the axle runs out at the far side.
def trestle(m):
    for x in (2, 12):
        m.box((x, 0, 2), (x + 2, 2, 13), Beam(DARK, 'z'))
    for z in (3, 10):
        for x in (2, 12):
            m.box((x + 0.3, 2, z), (x + 1.7, 11, z + 2), Beam(OAK, 'y'))
        m.box((2, 9.5, z + 0.3), (14, 12.5, z + 1.7), Beam(OAK, 'x'))
        m.box((3.7, 3.5, z + 0.5), (12.3, 5, z + 1.5), Beam(OAK, 'x'))


def crank(m):
    m.log('z', 0, 13, size=4)
    m.hoop('z', 4, 0.5, 2)
    m.lobe('z', CENTRE, -1, 1, -1, 7, 13, 14.2, 0, 0, IRON)
    m.lobe('z', CENTRE, -0.7, 0.7, 5, 6.4, 14.2, 16, 0, 0, OAK, along='w')


for name, parts in {'hand_crank': (trestle, crank), 'hand_crank_frame': (trestle,), 'hand_crank_rotor': (crank,)}.items():
    m = Shape(name, 'mech_oak_boards')
    for part in parts:
        part(m)
    m.save()
facing_states('hand_crank')
item_from_block('hand_crank', gui=((30, 45, 0), (0, 0, 0), 0.7))

# Upright capstan with a long sweep for the animal and a lantern pinion on top; only the sill stands still.
def sill(m):
    m.box((0, 0, 6), (16, 2, 10), Beam(DARK, 'x'))
    m.box((6, 0.05, 0), (10, 1.95, 16), Beam(DARK, 'z'))


def capstan(m):
    m.log('y', 2, 15.5, size=6)
    m.disc('y', CENTRE, 8, 2, 7, 'mech_oak_round', Coil('mech_rope_coil', 'y'))
    m.hoop('y', 8, 7, 8, grow=0)
    # the long arm with the breast bar and its traces
    m.beam((7, 9, -12), (9, 11, 24), 'z', OAK)
    m.box((5, 8.2, -11.5), (11, 9, -10.5), Beam(DARK, 'x'))
    for x in (5, 10.2):
        m.box((x, 5, -11.4), (x + 0.8, 8.2, -10.6), Coil('mech_rope_coil', 'x'))
    m.box((6.5, 8.5, 6), (9.5, 11.5, 10), Beam(IRON, 'z'))
    m.box((7.4, 2.6, 13), (8.6, 10.5, 14.2), Beam(OAK, 'y'), rot=('x', 45, (8, 10, 14)))
    for lo in (12.5, 15):
        m.disc('y', CENTRE, 10, lo, lo + 1, DARK + '_round', Band(DARK, 'y'))
    m.rays('y', CENTRE, -0.5, 0.5, 3.4, 4.4, 13.5, 15, IRON, count=8, along='w')


for name, parts in {'animal_whim': (sill, capstan), 'animal_whim_frame': (sill,), 'animal_whim_rotor': (capstan,)}.items():
    m = Shape(name, 'mech_oak_boards')
    for part in parts:
        part(m)
    m.save()
facing_states('animal_whim')
item_from_block('animal_whim', gui=((30, 225, 0), (0, 0, 0), 0.45), scale=0.7)

# Paddles dip into the race below: the wheel is larger than its block.
m = Shape('undershot_wheel', 'mech_wet_boards')
m.log('z')
m.disc('z', CENTRE, 8, 3, 13, 'mech_wet_round', Beam(WET, 'z'))
for lo, hi in ((3.4, 4.6), (11.4, 12.6)):
    m.hoop('z', 8, lo, hi)
for lo in (4.8, 9.4):
    m.rays('z', CENTRE, -0.9, 0.9, 3, 8.2, lo, lo + 1.8, OAK, count=8, trim=0.05)
    m.ring('z', CENTRE, 7.4, 9.4, lo - 0.3, lo + 2.1, OAK)
m.rays('z', CENTRE, -0.5, 0.5, 7, 13, 2.5, 13.5, WET, count=16, along='w')
m.save()
states('undershot_wheel', {'axis=z': variant('undershot_wheel'), 'axis=x': variant('undershot_wheel', y=90)})
item_from_block('undershot_wheel', gui=((30, 215, 0), (0, 0, 0), 0.42), scale=0.6)


def bucket_wheel(name, up, down):
    """Overshot wheel. Stacked blocks draw one long loop of buckets: `up` / `down` say where it goes on."""
    m = Shape(name, 'mech_wet_boards')
    m.log('z')
    m.disc('z', CENTRE, 6, 2, 14, 'mech_wet_round', Beam(WET, 'z'), grow=0.4)

    def keep(angle):
        return not (up and 0 < angle < 180) and not (down and 180 < angle < 360)

    def spoke(angle):
        return keep(angle) or angle in (0, 180)

    for lo, hi in ((2.5, 3.5), (12.5, 13.5)):
        m.ring('z', CENTRE, 5, 8, lo, hi, WET, inset=0.04, keep=keep)
        m.rays('z', CENTRE, -0.8, 0.8, 3, 5.4, lo + 0.1, hi - 0.1, WET, count=8, trim=0.02, keep=spoke)
    m.ring('z', CENTRE, 5, 5.8, 3.5, 12.5, DARK, inset=0, keep=keep)
    m.rays('z', CENTRE, -0.4, 0.4, 5.6, 7.8, 3.5, 12.5, WET, count=16, along='w', keep=keep)
    for on, y0, y1 in ((down, 0, 6.4), (up, 9.6, 16)):
        if not on:
            continue
        for x, sole in ((0, 2.2), (13, 13)):
            for lo, hi in ((2.5, 3.5), (12.5, 13.5)):
                m.box((x, y0, lo), (x + 3, y1, hi), Beam(WET, 'y'))
            m.box((sole, y0, 3.5), (sole + 0.8, y1, 12.5), Boards('mech_dark_boards', 'z'))
            for step in (1.4, 4.6):
                y = y0 + step
                m.box((0.2 if x == 0 else 13.8, y - 0.4, 3.5), (2.2 if x == 0 else 15.8, y + 0.4, 12.5), Beam(WET, 'z'))
    m.save()


for name, up, down in (('overshot_wheel', False, False), ('overshot_wheel_top', False, True),
                       ('overshot_wheel_middle', True, True), ('overshot_wheel_bottom', True, False)):
    bucket_wheel(name, up, down)
states('overshot_wheel', {key({'axis': axis, 'down': down, 'up': up}): variant(name, y=y)
                          for (up, down), name in {(False, False): 'overshot_wheel', (False, True): 'overshot_wheel_top',
                                                   (True, True): 'overshot_wheel_middle', (True, False): 'overshot_wheel_bottom'}.items()
                          for axis, y in (('z', 0), ('x', 90))})
item_from_block('overshot_wheel', gui=((30, 215, 0), (0, 0, 0), 0.62))

# Four canvas sails on a cross, three blocks from tip to tip.
m = Shape('windmill', 'mech_oak_boards')
m.log('z')
m.disc('z', CENTRE, 8, 5, 11, 'mech_dark_round', Beam(DARK, 'z'))
for lo in (5.2, 9.8):
    m.hoop('z', 8, lo, lo + 1)
for r0, r1 in ((2, 13), (13, 24)):
    m.rays('z', CENTRE, -1, 1, r0, r1, 7, 9, OAK, count=4, start=45)
m.rays('z', CENTRE, 0.9, 8, 7, 23, 7.7, 8.3, OAK, count=4, start=45, texture='mech_canvas')
m.rays('z', CENTRE, 7.6, 8.4, 6.6, 15, 7.4, 8.6, OAK, count=4, start=45)
m.rays('z', CENTRE, 7.6, 8.4, 15, 23.4, 7.4, 8.6, OAK, count=4, start=45)
for r in (6.6, 10.7, 14.8, 18.9, 23):
    m.rays('z', CENTRE, 0.9, 7.7, r, r + 0.8, 7.2, 8.8, OAK, count=4, start=45, along='t')
m.save()
states('windmill', {'axis=z': variant('windmill'), 'axis=x': variant('windmill', y=90)})
item_from_block('windmill', gui=((20, 205, 0), (0, 0, 0), 0.33), scale=0.45)

# ---- loads
# Wedge bellows: hinge and nozzle to the north. The cam tips the rocking beam, its tail presses the open end down.
# The bag and the seam are drawn as on the leather bellows (scripts/generate_m2_data.py): block.Bellows.
def rocking_beam(m, pressed=False, rod=(8.5, 12)):
    for x in (0, 14):
        m.box((x, 0, 8), (x + 2, 14, 10), Beam(OAK, 'y'))
    m.box((0, 14, 7.5), (16, 16, 10.5), Beam(OAK, 'x'))
    m.box((7, 12, 3), (9, 14, 16), Beam(OAK, 'z'), rot=('x', 22.5, (8, 13, 9)) if pressed else None)
    m.box((7.3, rod[0], 14), (8.7, rod[1], 15.4), Beam(IRON, 'y'))


looks = {}
for bag, slope in {'full': 0.414, 'half': 0.2, 'flat': 0.07}.items():
    for joined in (False, True):
        name = 'powered_bellows' + ('' if bag == 'full' else '_' + bag) + ('_joined' if joined else '')
        m = Shape(name, 'mech_oak_boards')
        for x in (3, 11):
            m.box((x, 0, 2), (x + 2, 1.5, 16), Beam(DARK, 'z'))
        m.box((2.5, 1.5, 3), (13.5, 3, 15), Boards('mech_oak_boards', 'z'))
        for i in range(6):
            z = 4 + 1.8 * i
            inset = 0.9 if i % 2 else 0.2
            m.box((3 + inset, 3, z), (13 - inset, 3.3 + slope * (z - 2.2), z + 1.8), Boards('mech_bellows_leather', 'y'))
        if bag == 'full':
            m.box((2.5, 3, 3), (13.5, 4.4, 16), Boards('mech_oak_boards', 'z'), rot=('x', -22.5, (8, 3, 3)))
        elif bag == 'half':
            for z0, z1, y in ((3, 7, 4.1), (7, 11, 5), (11, 16, 5.9)):
                m.box((2.5, y, z0), (13.5, y + 1.4, z1), Boards('mech_oak_boards', 'z'))
        else:
            m.box((2.5, 4.3, 3), (13.5, 5.7, 16), Boards('mech_oak_boards', 'z'))
        rocking_beam(m, bag == 'flat', {'full': (8.5, 12), 'half': (7.3, 12), 'flat': (5.7, 10.2)}[bag])
        m.box((6, 1.4, 2), (10, 4.6, 4), Beam(CAST, 'z'))
        if joined:
            m.disc('z', (8, 3), 4, 0.5, 2, Shift('mech_cast_round', 0, -5), Beam(CAST, 'z'))
            m.box((5.2, 0.6, 0), (10.8, 5.6, 0.7), 'fire/clay_pipe')
        else:
            m.disc('z', (8, 3), 4, 1.3, 2, Shift('mech_cast_round', 0, -5), Beam(CAST, 'z'))
        m.save()
        for state in {'full': ['full'], 'half': ['sinking', 'filling'], 'flat': ['flat']}[bag]:
            looks[('bag', state), ('joined', joined)] = name
facing_states('powered_bellows', looks)
item_from_block('powered_bellows')

m = Shape('bellows_beam_item', 'mech_oak_boards')
rocking_beam(m)
m.save()
item_from_block('bellows_beam', 'bellows_beam_item')

# Helve hammer: the head hangs over the middle of the block below, the tail runs out over the cams.
for suffix in STROKE.values():
    m = Shape('trip_hammer' + suffix, 'mech_oak_boards')
    for x in (0.5, 12.5):
        m.box((x, 0, 11), (x + 3, 15, 14), Beam(OAK, 'y'))
        m.box((x, 0, 14), (x + 3, 2, 16), Beam(DARK, 'z'))
    m.box((3.5, 14, 12), (12.5, 16, 14), Beam(OAK, 'x'))
    m.box((0, 10.5, 11.5), (16, 12.5, 13.5), Beam(IRON, 'x'))

    def hammer(lift=0):
        """Helve, its bands and the head, swung up about the trunnions."""
        rot = ('x', lift, (8, 11.5, 12.5))
        m.box((6.5, 10, 1.5), (9.5, 13, 16), Beam(DARK, 'z'), rot=rot)
        m.box((6.2, 9.7, 14.4), (9.8, 13.3, 15.8), Beam(IRON, 'z'), rot=rot)
        m.box((6.2, 9.7, 11.3), (9.8, 13.3, 13.7), Beam(IRON, 'x'), rot=rot)
        m.box((5, 8.5, 5), (11, 15, 11), Beam(IRON, 'y'), rot=rot)
        m.box((4.8, 13.2, 4.8), (11.2, 14.2, 11.2), Band(CAST, 'y'), faces={'ends': 'mech_cast_boards'}, rot=rot)
        m.box((5.5, 7, 5.5), (10.5, 8.5, 10.5), Beam(IRON, 'y'), faces={'down': 'mech_hammer_face'}, rot=rot)

    if suffix:  # thrown up by the cam, the blow still hanging in the air under it
        hammer(22.5)
        with m.ghost():
            hammer()
        with m.ghost(faint=True):
            hammer(-22.5)
    else:
        hammer()
    m.save()
stroke_states('trip_hammer', toward_player=True)
item_from_block('trip_hammer', gui=((20, 215, 0), (0, 0, 0), 0.7))

# Three iron-shod stamps between guide rails, over a stone mortar box full of ore.
for suffix in STROKE.values():
    m = Shape('stamp_mill' + suffix, 'mech_oak_boards')
    m.box((0, 0, 2), (16, 3, 14), 'mech_stone')
    for z in (2, 12):
        m.box((2, 3, z), (14, 5.5, z + 2), 'mech_stone')
    m.box((2, 3, 4), (14, 3.8, 12), 'mech_ore', skip=('down', 'north', 'south', 'east', 'west'))
    for x in (0, 14):
        m.box((x, 3, 3), (x + 2, 16, 6), Beam(OAK, 'y'))
        m.box((x, 3, 10), (x + 2, 16, 13), Beam(OAK, 'y'))
        m.box((x + 0.3, 7, 6), (x + 1.7, 9, 10), Beam(OAK, 'z'))
    for y, z in ((13.5, 4), (13.5, 10), (8, 10)):
        m.box((2, y, z), (14, y + 2, z + 2), Beam(OAK, 'x'))

    def stamp(x, lift):
        m.box((x - 1, 7 + lift, 7), (x + 1, 13.4 + lift, 9), Beam(OAK, 'y'))
        m.box((x - 1.7, 3.8 + lift, 6.3), (x + 1.7, 7 + lift, 9.7), Beam(IRON, 'y'))
        m.box((x - 0.6, 10 + lift, 5.9), (x + 0.6, 11.3 + lift, 7), Beam(DARK, 'z'))

    if suffix:  # one stamp just down, one at the top of its lift, one falling
        for x, lift, ghosts in ((4, 5.2, (3, 1)), (8, 0, (2, 4)), (12, 3, (4.6, 6))):
            stamp(x, lift)
            for faint, at in enumerate(ghosts):
                with m.ghost(faint=bool(faint)):
                    stamp(x, at)
    else:
        for x, lift in ((4, 0.2), (8, 2.4), (12, 0.9)):
            stamp(x, lift)
    m.save()
stroke_states('stamp_mill', toward_player=True)
item_from_block('stamp_mill')

# Runner on bed stone inside a meal tray, driven by the spindle through the eye: runner and spindle turn.
def bed(m):
    m.disc('y', CENTRE, 16, 0, 2, 'mech_oak_round', Band(DARK, 'y'))
    m.disc('y', CENTRE, 14, 2, 6, 'mech_millstone_bed', 'mech_stone')
    m.disc('y', CENTRE, 12, 6, 6.6, 'mech_millstone_bed', 'mech_millstone_gap', caps=(False, False))
    m.box((6, 2, -0.5), (10, 2.8, 2), Boards('mech_oak_boards', 'z'))
    for x in (5.2, 10):
        m.box((x, 2, -0.5), (x + 0.8, 4, 2), Beam(OAK, 'z'))


def runner(m):
    m.disc('y', CENTRE, 14, 6.6, 11.6, 'mech_millstone_top', 'mech_millstone_rim')
    m.disc('y', CENTRE, 4, 11.6, 16, 'mech_iron_round', Beam(IRON, 'y'))
    m.box((4.5, 11.6, 7.2), (11.5, 12.8, 8.8), Beam(IRON, 'x'))


for name, parts in {'millstone': (bed, runner), 'millstone_frame': (bed,), 'millstone_rotor': (runner,)}.items():
    m = Shape(name, 'mech_stone')
    for part in parts:
        part(m)
    m.save()
facing_states('millstone', toward_player=True)
item_from_block('millstone')

# Muley saw: the blade stands across the view, guided by an arm from behind; the log is fed along the rails.
m = Shape('saw', 'mech_oak_boards', cutout=True)
for x in (0.5, 13.5):
    for z in (1, 13):
        m.box((x, 0, z), (x + 2, 6, z + 2), Beam(OAK, 'y'))
for z0, z1 in ((0, 7), (9, 16)):
    m.box((0, 6, z0), (16, 8, z1), Boards('mech_oak_boards', 'x', z0 // 8), faces={
        'north': Beam(OAK, 'x'), 'south': Beam(OAK, 'x'), 'east': Beam(OAK, 'z'), 'west': Beam(OAK, 'z')})
for x in (0, 12):
    m.box((x, 6.1, 7), (x + 4, 7.9, 9), Boards('mech_oak_boards', 'x', 3))
for z in (4, 11):
    m.box((0.5, 8, z), (15.5, 9, z + 1), Beam(IRON, 'x'))
m.box((6.5, 8, 13), (9.5, 14, 16), Beam(OAK, 'y'))
m.box((6.2, 14, 6), (9.8, 16, 16), Beam(OAK, 'z'))
m.box((5.5, 13, 6.8), (10.5, 14, 9.2), Beam(IRON, 'x'))
m.box((4.5, 1, 7.7), (11.5, 13, 8.3), 'mech_saw_blade', faces={
    'north': At('mech_saw_blade', 0, 0), 'south': At('mech_saw_blade', 7, 0, -7), 'up': None, 'down': None,
    'west': At('mech_saw_blade', 5, 0), 'east': None})
m.box((6.5, 0.5, 6), (9.5, 3, 10), Beam(DARK, 'z'))
m.save()
facing_states('saw', toward_player=True)
item_from_block('saw')

# Sprocket over a cistern; discs on the chain come up one side and spill towards the spout.
m = Shape('chain_pump', 'mech_wet_boards')
m.box((2, 0, 2), (14, 1, 14), Boards('mech_wet_boards', 'x'))
for z in (2, 12.5):
    m.box((2, 1, z), (14, 6, z + 1.5), Boards('mech_wet_boards', 'x'))
for x in (2, 12.5):
    m.box((x, 1, 3.5), (x + 1.5, 6, 12.5), Boards('mech_wet_boards', 'z'))
m.box((3.5, 1, 3.5), (12.5, 4.8, 12.5), 'mech_water', skip=('down', 'north', 'south', 'east', 'west'))
m.box((5.5, 3, -0.5), (10.5, 4, 2), Boards('mech_wet_boards', 'z'))
for x in (4.5, 10.5):
    m.box((x, 3, -0.5), (x + 1, 6.4, 2), Beam(WET, 'z'))
m.box((5.5, 4, -0.5), (10.5, 5, 2.02), 'mech_water', skip=('down', 'east', 'west', 'south'))
for x in (0, 14):
    for z in (3.5, 10.5):
        m.box((x, 0, z), (x + 2, 11, z + 2), Beam(OAK, 'y'))
    m.box((x, 11, 3), (x + 2, 13, 13), Beam(OAK, 'z'))
    m.box((x + 0.2, 4.5, 5.5), (x + 1.8, 6, 10.5), Beam(OAK, 'z'))
m.log('x', 2, 14, size=4, wood=IRON)
for lo in (-0.1, 14):
    m.log('x', lo, lo + 2.1, size=4, wood=IRON)
m.gear('x', CENTRE, 8, 7, 9, 'mech_iron_round', Band(CAST, 'x'), IRON, teeth=1)
m.ring('x', CENTRE, 5, 5.8, 7.6, 8.4, CAST, keep=lambda angle: angle <= 180)
m.rays('x', CENTRE, -0.5, 0.5, 4.2, 7, 6.6, 9.4, DARK, count=8, along='w', keep=lambda angle: 0 < angle < 180)
for z in (2.2, 13):
    m.box((7.6, 4.8, z), (8.4, 6.8, z + 0.8), Beam(CAST, 'y'))
    m.box((6.6, 6.8, z - 1), (9.4, 7.8, z + 1.8), Beam(DARK, 'x'))
m.save()
facing_states('chain_pump')
item_from_block('chain_pump')

# Rope drum in a braced frame; the hook hangs down the shaft, the tray tips out at the front.
m = Shape('winch', 'mech_oak_boards')
for x in (0, 14):
    m.box((x, 0, 1), (x + 2, 2, 15), Beam(DARK, 'z'))
    for z in (2.5, 10.5):
        m.box((x + 0.2, 2, z), (x + 1.8, 14, z + 3), Beam(OAK, 'y'))
    m.box((x, 14, 2), (x + 2, 16, 14), Beam(OAK, 'z'))
    m.box((x + 0.3, 5.5, 5.5), (x + 1.7, 10.5, 10.5), Beam(DARK, 'z'))
m.box((2, 14.2, 11.7), (14, 15.8, 13.3), Beam(OAK, 'x'))
m.log('x', 0, 16, size=4, wood=IRON)
m.disc('x', CENTRE, 8, 4, 12, 'mech_oak_round', Coil('mech_rope_coil', 'x'))
for x in (3, 12):
    m.disc('x', CENTRE, 10, x, x + 1, 'mech_dark_round', Band(DARK, 'x'))
m.box((7.5, 1.6, 11.5), (8.5, 8, 12.5), Coil('mech_rope_coil', 'z'))
m.box((7, 0.4, 11), (9, 1.6, 13), Beam(IRON, 'y'))
m.box((7.5, -1.8, 11.5), (8.5, 0.4, 12.5), Beam(IRON, 'y'))
m.box((7.5, -2.8, 9.5), (8.5, -1.8, 12.5), Beam(IRON, 'z'))
m.box((7.5, -1.8, 9.5), (8.5, -0.6, 10.3), Beam(IRON, 'y'))
m.box((3, 1, -0.5), (13, 2, 6), Boards('mech_oak_boards', 'z'), rot=('x', 22.5, (8, 2, 6)))
m.save()
facing_states('winch')
item_from_block('winch')

# ---- woodworking
# Joiner's bench: thick top with a saw, a plane and shavings on it, a vise on the working side, planks on the shelf.
m = Shape('woodworking_bench', 'mech_oak_boards')
for x in (1, 12):
    for z in (1, 12):
        m.box((x, 0, z), (x + 3, 13, z + 3), Beam(OAK, 'y'))
m.box((0, 13, 0), (16, 16, 16), 'mech_bench_top', faces={
    'north': Beam(OAK, 'x'), 'south': Beam(OAK, 'x'), 'east': Beam(OAK, 'z'), 'west': Beam(OAK, 'z'),
    'down': Boards('mech_oak_boards', 'x')})
m.box((4, 10.5, 1.7), (12, 13, 3.2), Beam(OAK, 'x'))
m.box((1.5, 2.5, 4), (14.5, 3.5, 12), Boards('mech_dark_boards', 'x'))
m.box((3, 3.5, 5), (13, 5, 8), Beam(OAK, 'x'))
m.box((2.5, 3.5, 8.6), (12, 5, 11.6), Beam(OAK, 'x', 5))
m.box((3.5, 5, 6), (12.5, 6.5, 9), Beam(OAK, 'x', 9))
m.box((10, 10, -1.2), (15, 15, 0), Beam(DARK, 'x'), faces={'north': 'mech_bench_vise'})
m.box((12, 11.8, -2.4), (13, 12.8, -1.2), Beam(IRON, 'z'))
m.box((10.5, 12, -3), (14.5, 12.6, -2.4), Beam(IRON, 'x'))
m.box((2, 16, 9.5), (7, 17.2, 11.5), Beam(DARK, 'x'))
m.box((2.4, 17.2, 10), (3.6, 18.2, 11), Beam(OAK, 'x'))
m.box((5, 16.4, 10.2), (5.6, 18, 10.8), Beam(IRON, 'y'))
m.save()
facing_states('woodworking_bench')
item_from_block('woodworking_bench')

# Bulging staves under four hoops, a sunk head with its bung.
m = Shape('barrel', 'mech_barrel_staves')
m.disc('y', CENTRE, 14, 0, 3, 'mech_barrel_head', 'mech_barrel_staves', caps=(True, False))
m.disc('y', CENTRE, 16, 3, 13, 'mech_barrel_shoulder', 'mech_barrel_staves')
m.disc('y', CENTRE, 14, 13, 16, 'mech_barrel_head', 'mech_barrel_staves', caps=(False, True))
for lo in (1, 13.8):
    m.hoop('y', 14, lo, lo + 1.2, grow=0.25)
for lo in (4, 10.8):
    m.hoop('y', 16, lo, lo + 1.2, grow=0.1)
m.save()
states('barrel', {'': variant('barrel')})
item_from_block('barrel')

# ---- loot and tags
WOODEN = ['wooden_shaft', 'gearbox', 'camshaft', 'clutch', 'pulley', 'flywheel', 'hand_crank', 'animal_whim',
          'undershot_wheel', 'overshot_wheel', 'windmill', 'powered_bellows', 'trip_hammer', 'stamp_mill', 'saw',
          'chain_pump', 'winch', 'woodworking_bench', 'barrel']
STONY = ['iron_shaft', 'millstone']
# What goes into an iron machine in place of its worn-out brass: a turned bush, or a ground bearing that rolls.
tag('item', 'bearing_shells', ['trtr:turned_bushing', 'trtr:bearing', 'trtr:ceramic_bushing'])
tag('item', 'rolling_bearings', ['trtr:bearing'])
for name in WOODEN + STONY:
    drops_self(name)
tag('block', 'mineable/axe', [f'trtr:{name}' for name in WOODEN], 'minecraft')
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in STONY], 'minecraft')

# ---- translations
t = {
 'item.trtr.wooden_gear': ('木齿轮', 'Wooden Gear'), 'item.trtr.wheel_spoke': ('轮辐', 'Wheel Spoke'),
 'item.trtr.wheel_paddle': ('轮叶', 'Wheel Paddle'), 'item.trtr.barrel_stave': ('桶板', 'Barrel Stave'),
 'item.trtr.barrel_hoop': ('铁箍', 'Barrel Hoop'), 'item.trtr.drive_belt': ('传动皮带', 'Drive Belt'),
 'block.trtr.wooden_shaft': ('木轴', 'Wooden Shaft'), 'block.trtr.iron_shaft': ('铁轴', 'Iron Shaft'),
 'block.trtr.gearbox': ('齿轮箱', 'Gearbox'), 'block.trtr.camshaft': ('凸轮轴', 'Camshaft'),
 'block.trtr.clutch': ('离合器', 'Clutch'), 'block.trtr.pulley': ('皮带轮', 'Pulley'),
 'block.trtr.flywheel': ('飞轮', 'Flywheel'), 'block.trtr.hand_crank': ('人力曲柄', 'Hand Crank'),
 'block.trtr.animal_whim': ('畜力绞盘', 'Animal Whim'), 'block.trtr.undershot_wheel': ('下击水轮', 'Undershot Water Wheel'),
 'block.trtr.overshot_wheel': ('上击水轮', 'Overshot Water Wheel'), 'block.trtr.windmill': ('风车', 'Windmill'),
 'block.trtr.powered_bellows': ('水力风箱', 'Powered Bellows'), 'block.trtr.trip_hammer': ('水力锻锤', 'Trip Hammer'),
 'block.trtr.stamp_mill': ('捣矿机', 'Stamp Mill'), 'block.trtr.millstone': ('磨盘', 'Millstone'),
 'block.trtr.saw': ('水力锯', 'Sawmill'), 'block.trtr.chain_pump': ('链泵', 'Chain Pump'),
 'block.trtr.winch': ('提升机', 'Winch'), 'block.trtr.woodworking_bench': ('木工台', 'Woodworking Bench'),
 'block.trtr.barrel': ('储物木桶', 'Storage Barrel'),
 'message.trtr.shaft.turning': ('%s · %s 个部件', '%s · %s parts'),
 'message.trtr.shaft.machine': ('%s，%s（铭牌 %s r/min）· %s 个部件', '%s, %s (built for %s r/min) · %s parts'),
 'message.trtr.shaft.stalled': ('%s · %s 个部件', '%s · %s parts'),
 # what the eye makes of a shaft: knowledge.Senses.turning, straining
 'sense.trtr.shaft.creeping': ('慢得像钟针，十几秒才一圈', 'creeping round like a clock hand, ten seconds and more a turn'),
 'sense.trtr.shaft.lazy': ('慢悠悠，三五秒一圈', 'turning lazily, several seconds a turn'),
 'sense.trtr.shaft.steady': ('一两秒一圈', 'a turn every second or two'),
 'sense.trtr.shaft.brisk': ('一秒一两圈', 'a turn or two a second'),
 'sense.trtr.shaft.quick': ('一秒两三圈，数不清了', 'two or three turns a second, too quick to count'),
 'sense.trtr.shaft.racing': ('飞转，只见一片影子', 'racing, nothing but a blur'),
 'sense.trtr.shaft.nearly': ('拧着劲不动，差一点就转起来', 'twisted tight and not turning: it wants a little more'),
 'sense.trtr.shaft.short': ('拧着劲不动，差一两倍的力气', 'twisted tight and not turning: it wants two or three times the pull'),
 'sense.trtr.shaft.hopeless': ('纹丝不动，差得远', 'not a hair: far too heavy'),
 'sense.trtr.pace.crawling': ('对它来说慢得没法干活', 'far too slow for it'), 'sense.trtr.pace.slow': ('比它该有的慢', 'slower than it should be'),
 'sense.trtr.pace.right': ('正合适', 'about right for it'), 'sense.trtr.pace.fast': ('快过头了', 'faster than it can use'),
 'sense.trtr.wheel.none': ('没有力', 'no pull at all'), 'sense.trtr.wheel.weak': ('劲很小', 'very little pull'),
 'sense.trtr.wheel.half': ('使着一半的劲', 'about half its pull'), 'sense.trtr.wheel.full': ('劲使足了', 'pulling its full'),
 'sense.trtr.sails.none': ('帆上没有风', 'no wind in the sails'), 'sense.trtr.sails.weak': ('风弱，帆松松的', 'light wind, slack sails'),
 'sense.trtr.sails.half': ('帆鼓着', 'the sails are drawing'), 'sense.trtr.sails.full': ('风大，帆绷得紧紧的', 'strong wind, the sails taut'),
 'message.trtr.shaft.idle': ('停着，没有力 · %s 个部件', 'At rest, nothing drives it · %s parts'),
 'message.trtr.shaft.jammed': ('齿轮别死了：绕一圈回来，两头的转速对不上', 'The gears are locked: round the loop the speeds do not agree'),
 'message.trtr.gearbox': ('大齿轮 %s 齿，四周小齿轮 %s 齿，%s:1', 'Wheel %s teeth, pinions all round %s teeth, %s:1'),
 'message.trtr.gearbox.turning': ('转着呢，换齿轮要先停下来', 'It is turning: stop it before you change the wheel'),
 'message.trtr.pulley.step.0': ('皮带在大级上，那一头在小级上：那头快一倍', 'Belt on the big step here, the small one there: the far end turns twice as fast'),
 'message.trtr.pulley.step.1': ('皮带在中间一级：两头一样快', 'Belt on the middle step: both ends turn alike'),
 'message.trtr.pulley.step.2': ('皮带在小级上，那一头在大级上：那头慢一半，劲大一倍', 'Belt on the small step here, the big one there: the far end turns half as fast with twice the torque'),
 'message.trtr.pulley.tight': ('%s。要换级先松开皮带', '%s. Slacken the belt to shift it'),
 'message.trtr.pulley.shifted': ('%s', '%s'),
 'message.trtr.network_too_large': ('这个传动网络已经有 %s 个部件，接不上了', 'This drive train already has %s parts; it cannot take more'),
 'message.trtr.source_status': ('%s · %s', '%s · %s'),
 'message.trtr.flywheel.hums': ('飞轮转得太快，轮缘绷得嗡嗡响，再快要崩', 'The flywheel turns far too fast: its rim hums with the strain and will soon fly apart'),
 'message.trtr.flywheel_status': ('存着 %s kJ · %s', 'Holds %s kJ · %s'),
 'message.trtr.whim_fodder': ('草料还够 %s 分钟', 'Fodder for %s more minutes'),
 'message.trtr.whim_no_animal': ('附近没有拴着的牛或马（草料 %s 分钟）', 'No leashed ox or horse nearby (fodder: %s minutes)'),
 'message.trtr.belt_hung': ('皮带挂上了', 'Belt hung'),
 'message.trtr.belt_already': ('这只皮带轮已经挂着皮带', 'This pulley already carries a belt'),
 'message.trtr.belt_no_pulley': ('%s 格内没有同向的空皮带轮', 'No free pulley with the same axis within %s blocks'),
 'message.trtr.belt_engaged': ('皮带张紧', 'Belt tightened'),
 'message.trtr.belt_released': ('皮带松开', 'Belt slackened'),
 'message.trtr.processor_full': ('放不下了', 'It is full'),
 'message.trtr.pump_no_water': ('正下方没有水面', 'No water straight below'),
 'message.trtr.pump_status': ('扬程 %s 格，需 %s W · %s', 'Head %s blocks, needs %s W · %s'),
 'message.trtr.winch_no_container': ('正下方的井底没有容器', 'No container at the bottom of the shaft below'),
 'message.trtr.winch_status': ('井深 %s 格，需 %s W · %s', 'Depth %s blocks, needs %s W · %s'),
 'message.trtr.woodworking_pattern': ('样板：%s ← %s', 'Pattern: %s ← %s'),
 'message.trtr.woodworking_item': ('%s ×%s', '%s ×%s'),
 'message.trtr.woodworking_separator': ('、', ', '),
 'message.trtr.woodworking_missing': ('材料不够。%s', 'Not enough material. %s'),
 'tooltip.trtr.wooden_shaft': ('直线传动；每格的轴承都磨掉一点力。一周抹一次牛油', 'Carries rotation in a straight line; the bearings of every block rub a little of it away. Grease them once a week'),
 'tooltip.trtr.iron_shaft': ('直线传动；比木轴轻，磨掉的力少一半，一次油管一个月。拿铁钉右键穿进法兰当剪切销，劲太大时销先断',
                             'Carries rotation in a straight line; lighter than a wooden one, takes half as much, and one oiling lasts a month. Use iron nails on it as shear pins in the flange: overloaded, the pins go first'),
 'tooltip.trtr.gearbox': ('六面相接，拐弯、分流、变速。停着时蹲下空手右键换大齿轮：大齿轮在放下时点着的那根轴上，四周四面快几倍，扭矩小几倍；反过来传就是减速',
                          'Connects on all six sides to turn corners, split and change speed. Sneak-use it at rest to fit a bigger wheel: the wheel sits on the axis you placed it against, the other four sides turn that much faster with that much less torque; driven from those sides it gears down'),
 'tooltip.trtr.camshaft': ('把转动变成往复：风箱、锻锤、捣矿机接在它的侧面。停着时拿凿右键改凸块数，拿刨右键改高矮，蹲下空手右键换方位',
                           'Turns rotation into strokes: bellows, hammers and stamps attach to its sides. At rest, use a chisel to change the number of lobes, a plane to change their height, and sneak-use to shift them round'),
 'tooltip.trtr.clutch': ('串在轴上；接到红石信号时断开', 'Sits in a shaft line; disengages on a redstone signal'),
 'tooltip.trtr.pulley': ('用传动皮带连到 8 格内的另一只皮带轮；空手右键扳拉杆，松着时蹲下右键把皮带拨到另一级，变快或变慢一倍',
                         'Link to another pulley within 8 blocks with a drive belt; empty hand works the lever, and sneak-use with the belt slack shifts it to another step, twice or half the speed'),
 'tooltip.trtr.drive_belt': ('对着皮带轮右键挂上。拉不动时打滑，磨得发烫冒烟，久了烧断', 'Use on a pulley to hang it. Pulled too hard it slips, rubs itself hot, smokes, and in the end burns through'),
 'tooltip.trtr.flywheel': ('一大块转动惯量：转速翻倍，存的功是四倍，所以装在快轴上', 'A great turning mass: twice the speed holds four times the work, so put it on a quick shaft'),
 'tooltip.trtr.hand_crank': ('75 W，每分钟三十转：按住右键摇，消耗饥饿。重的活先用齿轮减速', '75 W at thirty turns a minute: hold use to crank; costs hunger. Gear down for heavy work'),
 'tooltip.trtr.animal_whim': ('附近拴上牲口，喂小麦或干草块：牛 400 W，马 750 W，骡 500 W，驴 250 W；几头一起拴就一起推',
                              'Leash animals nearby and feed wheat or hay bales: an ox gives 400 W, a horse 750, a mule 500, a donkey 250; several push together'),
 'tooltip.trtr.undershot_wheel': ('400 W：轮底浸在流水里', '400 W: set its foot in flowing water'),
 'tooltip.trtr.overshot_wheel': ('每格落差 400 W：可上下叠 4 格，顶上引水；功率随上游水源数（至多 8）',
                                 '400 W per block of head: stack up to 4, feed water on top; scales with upstream sources (max 8)'),
 'tooltip.trtr.windmill': ('0～1200 W：要开阔、要高，风雨天更有力。蹲下空手右键收帆，打雷时收起来', '0-1200 W: wants open ground and height; stronger in rain. Sneak-use with an empty hand to furl the sails; furl them in a thunderstorm'),
 'message.trtr.windmill_creaks': ('风车吱嘎作响，帆快撑不住了：蹲下空手右键收帆', 'The windmill creaks, its sails are straining: sneak-use with an empty hand to furl them'),
 'message.trtr.windmill_torn': ('风车的帆扯破了，拿一块帆布右键补上', 'The sails are torn: mend them with a piece of canvas'),
 'message.trtr.windmill_mended': ('帆补好了', 'The sails are mended'),
 'message.trtr.windmill_furled': ('帆收起来了，风车停着', 'Sails furled: the mill stands still'),
 'message.trtr.windmill_set': ('帆张开了', 'Sails set'),
 'message.trtr.in_hot_shaft': ('炉膛正热，快出来', 'The furnace is hot inside: get out'),
 'message.trtr.hot_shaft_below': ('下面炉膛正热，别掉进去', 'The furnace below is hot: mind the edge'),
 'message.trtr.on_hot_iron': ('脚下是刚出的铁，还没凝', 'The iron underfoot has not set yet'),
 'message.trtr.on_running_machine': ('机器转着，别站在上面', 'The machine is running: get off it'),
 'gamerule.trtrMachineHazards': ('热炉膛、铁水和重型机械伤人', 'Hot furnaces, molten iron and heavy machines hurt'),
 'gamerule.trtrMachineHazards.description': ('站进热炉膛、踩上刚出的铁或转着的破碎机、捣矿机、锻锤、锯、轧机会受轻伤；雷雨里不收帆，风车的帆会破。', 'Standing in a hot furnace shaft, on fresh iron or on a running crusher, stamp mill, trip hammer, saw or rolling mill hurts a little; sails left set in a thunderstorm tear.'),
 'tooltip.trtr.powered_bellows': ('接在凸轮轴侧面，风嘴对着炉子：凸块顶一次压一程，压足一程管五秒，和手压费一样的功。轴停着时也能用手压',
                                  'Beside a camshaft, nozzle against a furnace: each lobe presses it once; a full stroke blows for five seconds and takes as much work as by hand. With the shaft at rest it can be pressed by hand'),
 'item.trtr.bellows_beam': ('风箱摇梁', 'Bellows Beam'),
 'tooltip.trtr.bellows_beam': ('装在放好的皮风箱上，旁边接凸轮轴就由轴带着压', 'Fit it to a leather bellows in place, and a camshaft beside it does the pressing'),
 'tooltip.trtr.trip_hammer': ('接在凸轮轴侧面，凸块顶一次砸一锤：两块凸块、每分钟三十转是每秒一锤、300 W。转得太快，锤头落不到底。把矿块放在锤下敲碎',
                              'Beside a camshaft, one blow for every lobe that passes: two lobes at thirty turns a minute strike once a second and take 300 W. Turned too fast the head never lands. Lay ore under it to crush it'),
 'tooltip.trtr.stamp_mill': ('接在凸轮轴侧面，四下碎一块矿：两块凸块、每分钟三十转是 400 W、4 秒一块', 'Beside a camshaft; four drops crush an ore chunk: two lobes at thirty turns a minute take 400 W, 4 seconds a chunk'),
 'tooltip.trtr.millstone': ('300 W：4 秒磨一份', '300 W: grinds one portion every 4 seconds'),
 'tooltip.trtr.saw': ('300 W：6 秒锯一根原木，出 6 块板', '300 W: saws a log into 6 planks every 6 seconds'),
 'tooltip.trtr.chain_pump': ('每 8 格扬程 200 W：把正下方的水提到出水口', '200 W per 8 blocks of head: lifts the water below to its spout'),
 'tooltip.trtr.winch': ('把井底容器里的东西提上来，2 秒一件；越深、越重越费力，一公斤多的货提十格约 300 W',
                        'Hoists items out of a container at the shaft bottom, one every 2 seconds; deeper and heavier takes more, about 300 W for a kilogram over ten blocks'),
 'tooltip.trtr.woodworking_bench': ('空手右键翻样板，拿着材料右键制作；锯、刨、凿右键挂到台子上（或带在身上）',
                                    'Empty hand flips the pattern; use with materials in hand to make it. Hang a saw, a plane and a chisel on it (or carry them)'),
 'message.trtr.cam': ('一圈 %s 块凸块，顶起 %s 厘米，楔在第 %s / %s 个方位', '%s lobes a turn, lifting %s cm, wedged in place %s of %s'),
 'message.trtr.flange_bush': ('法兰的螺栓上套着%s，传到 %s N·m 就压烂', 'The bolts of the flange wear collars of %s, which %s N·m would crush'),
 'message.trtr.flange_bush.chewed': ('法兰里的软圈压烂了，掉成了渣', 'The collars in the flange have been crushed to crumbs'),
 'message.trtr.packing.too_hot': ('%s挨不住这台机器的热，一会儿就焦', '%s would scorch in this machine within the hour'),
 'message.trtr.packing.sound': ('填料还厚着', 'The packing is still thick'),
 'message.trtr.packing.fitted': ('换了一副新填料%s', 'Packed afresh%s'),
 'message.trtr.packing.bore': ('，可还是漏：它跟不上这只缸，缸要拆下来镗圆', ', and it still leaks: it cannot follow this cylinder, which wants boring true'),
 'sense.trtr.packing.steam.some': ('活塞边上漏汽', 'steam leaks past the piston'), 'sense.trtr.packing.steam.much': ('活塞边上喷汽，漏掉一大半', 'steam blows past the piston, most of it lost'),
 'sense.trtr.packing.steam.all': ('汽全从活塞边上跑了', 'the steam all goes past the piston'),
 'sense.trtr.packing.air.some': ('活塞边上漏气', 'air leaks past the piston'), 'sense.trtr.packing.air.much': ('活塞边上窜气，打不进多少', 'air blows past the piston, and little is delivered'),
 'sense.trtr.packing.air.all': ('气全从活塞边上回去了', 'the air all goes back past the piston'),
 'sense.trtr.packing.water.some': ('活塞边上漏水', 'water leaks back past the piston'), 'sense.trtr.packing.water.much': ('水从活塞边上往回漏一大半', 'most of the water runs back past the piston'),
 'sense.trtr.packing.water.all': ('水全漏回去了', 'the water all runs back'),
 'tooltip.trtr.shaft_numbers': ('一格扭过一弧度要 %s kN·m · 惯量 %s kg·m²', '%s kN·m a radian for each block · inertia %s kg·m²'),
 'tooltip.trtr.pulses': ('活塞一转推 %s 下', 'its pistons push %s times a turn'),
 'sense.trtr.shaft.shudders': ('整根轴一阵阵地哆嗦，正踩在临界转速上', 'the whole shaft shudders: it runs at its critical speed'),
 'sense.trtr.gears.thin': ('齿磨薄了，哗啦哗啦响', 'the cogs are worn thin and rattle'),
 'tooltip.trtr.worn.teeth': ('齿磨薄了', 'The cogs are worn thin'), 'tooltip.trtr.worn.packing': ('活塞填料磨薄了', 'The piston packing is worn'),
 'tooltip.trtr.worn.leather': ('活塞上的皮碗磨薄了', 'The leather of the piston is worn'), 'tooltip.trtr.worn.hemp': ('活塞上的麻丝磨薄了', 'The hemp of the piston is worn'), 'tooltip.trtr.worn.rings': ('活塞上的铁环磨薄了', 'The rings of the piston are worn'),
 'message.trtr.engine.squeezed': ('盘着车量，缸压 %s 个大气压，好的有 %s：%s', 'Turned over by hand it squeezes to %s atm, where a sound one makes %s: %s'),
 'message.trtr.engine.squeezed.sound': ('环和缸都好', 'rings and cylinder are sound'), 'message.trtr.engine.squeezed.rings': ('环磨薄了，该换活塞', 'the rings are worn, it wants a piston'),
 'message.trtr.engine.squeezed.bore': ('环还好，是缸不圆，要镗', 'the rings are good, the cylinder is out of round and wants boring'), 'message.trtr.engine.squeezed.dead': ('压不着火了', 'too little to fire'),
 'message.trtr.shear_pin.none': ('法兰拿整圈螺栓上死了', 'The flange is bolted up solid'),
 'message.trtr.shear_pin.fitted': ('法兰里穿着 %s 根剪切销，拧到 %s N·m 就断', '%s shear pins in the flange, good for %s N·m'),
 'message.trtr.shear_pin.sheared': ('剪切销断了：清掉卡住的东西，停车，再拿铁钉换上（原来 %s 根，%s N·m）', 'The shear pins have gone: clear what jammed it, stop the shaft and put in fresh nails (there were %s, good for %s N·m)'),
 'sense.trtr.bearing.low': ('轴承缺油，隔一会儿叫一声', 'the bearing wants oil and squeaks now and then'),
 'sense.trtr.bearing.dry': ('轴承干了，吱吱尖叫', 'the bearing is dry and squeals'),
 'sense.trtr.bearing.off': ('粉笔蹭在%s侧：轴偏向那边', 'the chalk marks the %s side: the shaft sits off that way'),
 'sense.trtr.bearing.open': ('轴承拆开着：换上%s，或者拿锤子敲一下合上', 'the bearing is open: fit %s, or close it with a hammer'),
 'sense.trtr.bearing.broken': ('轴瓦磨穿，轴掉了下来：换%s', 'the bearing has worn through and dropped the shaft: fit %s'),
 'sense.trtr.bearing.needs.wood': ('一块木板做的瓦，转得快的换铜轴套或轴承', 'a block cut from a plank, or for a quick shaft a turned bush or a bearing'),
 'sense.trtr.bearing.needs.metal': ('一只铜轴套或轴承', 'a turned bush or a bearing'),
 'sense.trtr.bearing.needs.gear': ('一只木齿轮，转得快的换铜轴套或轴承', 'a wooden gear, or for a quick shaft a turned bush or a bearing'),
 'sense.trtr.side.up': ('上', 'upper'), 'sense.trtr.side.down': ('下', 'lower'), 'sense.trtr.side.east': ('东', 'east'),
 'sense.trtr.side.west': ('西', 'west'), 'sense.trtr.side.north': ('北', 'north'), 'sense.trtr.side.south': ('南', 'south'),
 # power.ListeningRodItem
 'message.trtr.listen.still': ('没在转，听不出什么', 'It is not turning: nothing to hear'),
 'message.trtr.listen.smooth': ('只有油膜的沙沙声，好好的', 'Only the whisper of the oil: all is well'),
 'message.trtr.listen.hum': ('一圈一晃的嗡嗡声%s', 'a hum, one swing a turn, %s'), 'message.trtr.listen.wobble': ('一圈抖两下%s', 'a shake twice a turn, %s'),
 'message.trtr.listen.knock': ('一圈一声咯噔%s', 'a knock once a turn, %s'), 'message.trtr.listen.screech': ('金属干蹭的尖叫%s', 'the scream of dry metal, %s'),
 'message.trtr.listen.due': ('这一副%s，该%s', 'this one: %s; %s'),
 'message.trtr.listen.shudder': ('整根轴哆嗦%s', 'the whole shaft shuddering, %s'), 'message.trtr.listen.rattle': ('齿在哗啦%s', 'the cogs rattling, %s'),
 'message.trtr.listen.ring': ('敲一锤，轴自己每分钟哆嗦 %s 下：四冲程单缸机转到 %s 转会抖，双作用蒸汽机、四缸机转到 %s 转会抖', 'Struck, the line shivers %s times a minute by itself: a single-cylinder four-stroke will shake it at %s r/min, a double-acting steam engine or four cylinders at %s'),
 'message.trtr.listen.ring.stiff': ('敲一锤，一声脆响就没了：这串轴硬，用得到的转速里抖不起来', 'Struck, it rings once and is still: this line is stiff, and nothing you would run it at can shake it'),
 'message.trtr.listen.beat': ('机器自己的突突声%s', 'the beat of the machine itself, %s'),
 'message.trtr.listen.loud.faint': ('（很轻）', 'faint'), 'message.trtr.listen.loud.clear': ('（清楚）', 'clear'),
 'message.trtr.listen.loud.loud': ('（很响）', 'loud'), 'message.trtr.listen.loud.violent': ('（震手）', 'so hard it shakes the hand'),
 'item.trtr.listening_rod': ('听棒', 'Listening Rod'),
 'tooltip.trtr.listening_rod': ('抵着转着的轴承听。铁传声，隔一格轻一半：挨个听，最响的那副有毛病', 'Hold it to a bearing that turns. Iron carries sound, half as loud a block away: try them one by one, and the loudest is the bad one'),
 'block.trtr.drip_oiler': ('滴油杯', 'Drip Oiler'),
 'tooltip.trtr.drip_oiler': ('给四周和下面一层的轴承自动补油。拿油右键加，或者接管道从高处的油桶来', 'Keeps the bearings round it and just below it oiled. Fill it by hand, or by pipe from a tank of oil standing higher'),
 'message.trtr.drip_oiler.nothing': ('四周和下面没有要上油的轴承 · 油还有 %2$s 成', 'No bearing round it or below it wants oil · %2$s tenths left'),
 'message.trtr.drip_oiler.empty': ('空的：%1$s 副轴承等着它', 'Empty, and %1$s bearings depend on it'),
 'message.trtr.drip_oiler.dripping': ('一滴一滴喂着 %1$s 副轴承 · 油还有 %2$s 成', 'Feeding %1$s bearings drop by drop · %2$s tenths left'),
 'message.trtr.drip_oiler.waiting': ('管着 %1$s 副轴承，轴转起来才滴 · 油还有 %2$s 成', 'It serves %1$s bearings, and drips once they turn · %2$s tenths left'),
 'message.trtr.drip_oiler.full': ('瓶里还装不下这么多', 'The bottle has no room for that yet'),
 'sense.trtr.fit.thin_shaft': ('轴颈细了，标准的瓦装上去也旷', 'the shaft has worn thin: a standard brass is slack on it'),
 'message.trtr.bearing.stop_first': ('先让轴停下来', 'Stop the shaft first'),
 'message.trtr.bearing.opened': ('轴承拆开了：换上%s，或者再敲一下照原样合上', 'The bearing is open: fit %s, or strike again to close it as it was'),
 'message.trtr.bearing.closed': ('照原样合上了', 'Closed up as it was'),
 'message.trtr.bearing.open_first': ('先拿锤子把轴承拆开', 'Open the bearing with a hammer first'),
 'message.trtr.bearing.fitted': ('装上了，油还没上，轴也没正。粉笔蹭在%s侧：拿锤子敲那一面', 'Fitted: no oil in it yet, and the shaft is not true. The chalk marks the %s side: tap that face with a hammer'),
 'message.trtr.bearing.tap_side': ('敲轴承座的侧面，别敲轴头。粉笔蹭在%s侧', 'Tap the side of the housing, not the end of the shaft. The chalk marks the %s side'),
 'message.trtr.bearing.aligned': ('正了：粉笔绕着轴蹭出匀匀的一圈', 'True: the chalk leaves an even ring all round'),
 'message.trtr.bearing.greased': ('给够得着的 %s 副轴承抹了油', 'Greased the %s bearings within reach'),
 'message.trtr.bearing.oiled_enough': ('够得着的轴承都还油着', 'Every bearing within reach has oil enough'),
 'tooltip.trtr.bearing.loose': ('轴瓦松了', 'Its bearing is slack'), 'tooltip.trtr.bearing.bad': ('轴瓦快磨穿了', 'Its bearing is nearly worn through'),
 'tooltip.trtr.bearing.worn_through': ('轴瓦磨穿了，放下去先修', 'Its bearing is worn through: mend it where you set it down'),
 'tooltip.trtr.bearing.without': ('轴承里没有瓦', 'There is no brass in its bearing'), 'tooltip.trtr.bearing.dry': ('轴承干了', 'Its bearing is dry'),
 'item.trtr.hand_plane': ('刨', 'Plane'),
 'message.trtr.woodworking_needs_tool': ('这个样板要用%s：挂到台子上，或带在身上', 'This pattern needs %s: hang one on the bench or carry it'),
 'message.trtr.woodworking_tool.saw': ('锯', 'a saw'), 'message.trtr.woodworking_tool.plane': ('刨', 'a plane'),
 'message.trtr.woodworking_tool.chisel': ('凿', 'a chisel'),
 'tooltip.trtr.barrel': ('桶板加铁箍，容量 8000 mB', 'Staves and hoops; holds 8000 mB'),
}
lang(t)
# ---- running: every part of the mechanical network has a `running` state. What turns is drawn at the speed of its shaft
# (power.client.ShaftClient), so that slow, fast and stuck look different, and its block model keeps only the frame. Other
# machines blur the sheets of their moving parts; machines whose work is a stroke rather than a turn (hammer, stamps) build
# their second model above; the bellows show their bag.
from trtr_gen import ROOT, read_states, running_states, turning_states  # noqa: E402

for name in ['wooden_shaft', 'iron_shaft', 'camshaft', 'clutch', 'flywheel', 'undershot_wheel', 'windmill']:
    turning_states(name)
turning_states('pulley', {'pulley': 'pulley_frame', 'pulley_released': 'pulley_released_frame'})
turning_states('gearbox', {model: 'gearbox_frame' for model in ['gearbox'] + [f'gearbox_{ratio}' for ratio in range(2, 7)]})
for name in ['hand_crank', 'animal_whim', 'millstone']:
    turning_states(name, {name: name + '_frame'})
# One overshot wheel turns; several stacked draw a long loop of buckets that no turn fits, and stay a blur.
running_states('overshot_wheel')
loops = read_states('overshot_wheel')['variants']
write('assets/trtr/models/block/overshot_wheel_frame.json', {'textures': {'particle': 'trtr:block/mech_wet_boards'}})
for when, shown in loops.items():
    if 'running=true' in when and shown['model'] == 'trtr:block/overshot_wheel_running':
        shown['model'] = 'trtr:block/overshot_wheel_frame'
(ROOT / 'assets/trtr/models/block/overshot_wheel_running.json').unlink()
write('assets/trtr/blockstates/overshot_wheel.json', {'variants': loops})
for name, moving in {'saw': ['mech_saw_blade'], 'winch': ['mech_rope_coil'], 'chain_pump': ['mech_water']}.items():
    running_states(name, moving)

# One usage line each (shown by integration.UsageTooltips): power.WoodworkingRecipes (saw, plane and chisel), the
# woodworking_tools tags.
lang({
 'tooltip.trtr.hand_plane': ('木工台要的刨：挂在台上或带在身上', 'The plane the woodworking bench needs: hang it on the bench or carry it'),
})
print('M3c power data generated.')

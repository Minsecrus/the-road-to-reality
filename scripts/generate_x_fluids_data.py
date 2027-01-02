"""Fluids module (docs/018 fluids, gases, automation; docs/027): vessels, unit operations, pipes, gas
handling, sensors.

Recipes, models, loot, tags and translations of the `fluids` module (com.trtr.fluid). Geometry comes from
model_kit/world.py, textures from paint_upgrade_world_textures.py (which lists the regions used in the UVs below).
"""
from trtr_gen import STAINLESS_STEEL, block_loot, drops_self, item_model, lang, liquid_levels, overlay_states, product_item_model, shaped, \
    shapeless, split_states, surface_model, tag, unlock, write
from model_kit.world import CUTOUT, FACING_ANY, FACING_FLAT, block_item, block_model, cuboid, display, facing_state, \
    multipart, one_state, plane, ring, round_ring, round_solid, variants

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]
AXE, PICKAXE = 'axe', 'pickaxe'
WHOLE = {'side': 'side', 'up': 'top', 'down': 'side'}


def vessel(name, elements, **textures):
    """An open vessel: <name>_side, <name>_inner, <name>_top unless told otherwise."""
    named = {**{key: f'{name}_{key}' for key in ('side', 'inner', 'top')}, **textures}
    block_model(name, elements, {**named, 'bottom': named['side']})
    one_state(name)


def floor(x0, x1, y, chamfer=0, tex=None):
    """The bottom of a vessel, y thick."""
    tex = tex or {'up': 'top', 'down': 'side'}
    return round_solid(x0, x1, y - 1, y, tex, cut=chamfer) if chamfer else [cuboid([x0, y - 1, x0], [x1, y, x1], tex)]


# ---- jars: a turned body, a lip round a dark mouth
JAR = [*round_solid(4, 12, 0, 2, 'side', cut=2), *round_solid(3, 13, 2, 6, 'side'), *round_solid(4, 12, 6, 8, WHOLE, cut=2),
       cuboid([5, 8, 5], [11, 9, 11], WHOLE), *ring(5, 5, 11, 11, 9, 10, 1, inner='top')]
vessel('earthen_jar', JAR)
vessel('glazed_jar', JAR + [cuboid([x, 5, 7], [x + 1, 8, 9], 'side') for x in (3, 12)])

# ---- staved vessels: round, wider where the staves belly out
vessel('wooden_bucket', [
    *round_ring(4, 12, 0, 6, 1, 2, bottom='side'), *floor(5, 11, 2), *round_ring(3, 13, 5, 12, 1, 2, bottom='side'),
    *[cuboid([7, 11, z], [9, 14, z + 1], 'side') for z in (2, 13)],
    cuboid([7.5, 13, 2.5], [8.5, 14, 13.5], 'rope', turn={'east': 90, 'west': 90},
           uv={'up': [0, 0, 2, 11], 'down': [0, 0, 2, 11], 'side': [0, 0, 2, 11]})], rope='wooden_bucket_rope')
vessel('large_barrel', [*round_ring(1, 15, 0, 3, bottom='side'), *floor(3, 13, 2), *round_ring(0, 16, 3, 13, 2, bottom='side'),
                        *round_ring(1, 15, 13, 16)])
vessel('stoneware_vat', [*round_ring(2, 14, 0, 2, bottom='side'), *floor(4, 12, 2), *round_ring(1, 15, 2, 12, bottom='side'),
                         *round_ring(0, 16, 12, 14, 3, bottom='side')])
# The cast-iron pot block is the ironworks casting put down (docs/014 salt cake is boiled in a cast-iron pot;
# docs/035 section 4.1: the pot had no use). Round belly on three stub legs, open mouth.
vessel('cast_iron_pot', [*round_ring(3, 13, 2, 8, 1, 2, bottom='side'), *floor(4, 12, 3),
                         *[cuboid([x, 0, z], [x + 1.5, 2, z + 1.5], 'side') for x, z in ((3.5, 3.5), (11, 3.5), (7.5, 11))],
                         *round_ring(2.5, 13.5, 8, 10, 1)])

# ---- square tanks on corner posts
POSTS = [cuboid([x, 0, z], [x + 2, 15, z + 2], 'side') for x in (0, 14) for z in (0, 14)]
vessel('lead_tank', [*POSTS, *ring(1, 1, 15, 15, 1, 15, 1, bottom='side'), *floor(2, 14, 3),
                     *ring(0, 0, 16, 16, 15, 16, 2, bottom='side')])
SLATS = [cuboid([2, 4, z], [14, 5, z + 2], {'side': 'side', 'up': 'side', 'down': 'side'}) for z in (3, 6, 9, 12)]
SPIGOT = [cuboid([7, 2, 0], [9, 4, 1], 'top', uv={'all': [0, 0, 2, 2]}), cuboid([7.5, 4, 0], [8.5, 6, 1], 'top', uv={'all': [14, 0, 15, 2]})]
vessel('leaching_tank', [*[cuboid([x, 0, z], [x + 2, 14, z + 2], {'side': 'side', 'end': 'top'}) for x in (0, 14) for z in (0, 14)],
                         *ring(1, 1, 15, 15, 1, 13, 1, bottom='side'), *floor(2, 14, 2), *SLATS, *SPIGOT])
vessel('settling_tank', [*ring(0, 0, 16, 16, 0, 12, 2, bottom='side'), *floor(2, 14, 3), cuboid([2, 3, 9], [14, 4, 14], WHOLE),
                         cuboid([2, 4, 12], [14, 5, 14], WHOLE), cuboid([7.5, 5, 2], [8.5, 12, 14], {'side': 'inner', 'up': 'side'})])
# The iron tank is closed: two riveted courses, a top plate with an open hatch.
# The stainless one is the same drum, welded and polished instead of riveted.
for tank in ('iron_tank', 'stainless_tank'):
    vessel(tank, [*round_solid(1, 15, 0, 1, 'side'), *round_solid(0, 16, 1, 14, {'side': 'side', 'end': 'top'}),
                  *ring(5, 5, 11, 11, 14, 16, 1, inner='side', bottom=None)], inner=f'{tank}_side')

# ---- shallow pans and ponds
FEET = [cuboid([x, 0, z], [x + 3, 1, z + 3], 'side') for x in (1, 12) for z in (1, 12)]
vessel('evaporating_pan', [*FEET, cuboid([1, 1, 1], [15, 2, 15], {'side': 'side', 'up': 'top', 'down': 'side'}),
                           *ring(0, 0, 16, 16, 2, 5, 1, inner='top', bottom='side')], inner='evaporating_pan_side')
STICKS = [cuboid([x, 7, 0], [x + 1, 8, 16], {'all': 'stick'}, uv={'up': [1, 0, 2, 16], 'down': [1, 0, 2, 16], 'north': [1, 0, 2, 1],
                                                                  'south': [1, 0, 2, 1], 'side': [1, 0, 2, 16]},
                 turn={'east': 90, 'west': 90}) for x in (4, 11)]
block_model('crystallising_pond', [
    *ring(0, 0, 16, 16, 0, 8, 2, bottom='side'), *floor(2, 14, 2), *STICKS,
    *[plane([x + 0.5, 1, 1], [x + 0.5, 8, 15], 'string', uv={'all': [1, 8, 15, 15]}) for x in (4, 11)]],
    {'side': 'crystallising_pond_side', 'inner': 'crystallising_pond_inner', 'top': 'crystallising_pond_top',
     'string': 'crystallising_pond_string', 'stick': 'filter_rack'}, render_type=CUTOUT)
one_state('crystallising_pond')

# ---- filter rack: four poles, rails, and a cloth sagging in steps
RAIL = {'up': [1, 0, 3, 12], 'down': [1, 0, 3, 12], 'side': [1, 0, 3, 12]}
RAILS = [cuboid([0.5, y, 2], [1.5, y + 2, 14], 'wood', uv=RAIL, turn={'east': 90, 'west': 90}) for y in (3, 13)] + \
        [cuboid([14.5, y, 2], [15.5, y + 2, 14], 'wood', uv=RAIL, turn={'east': 90, 'west': 90}) for y in (3, 13)] + \
        [cuboid([2, y, z], [14, y + 2, z + 1], 'wood', uv=RAIL, turn={'all': 90}) for y in (3, 13) for z in (0.5, 14.5)]
CLOTH = {'inner': 'cloth', 'side': 'cloth', 'top': 'cloth', 'bottom': 'cloth'}
RACK = {'wood': 'filter_rack', 'cloth': 'filter_rack_cloth'}
block_model('filter_rack', [
    *[cuboid([x, 0, z], [x + 2, 16, z + 2], 'wood', uv={'side': [1, 0, 3, 16], 'end': [1, 1, 3, 3]}) for x in (0, 14) for z in (0, 14)],
    *RAILS], RACK)
# The cloth is its own model: the rack shows it only while one is fitted.
block_model('filter_rack_cloth', [
    *ring(1.5, 1.5, 14.5, 14.5, 13, 14, 1.5, **CLOTH), *ring(2.5, 2.5, 13.5, 13.5, 11, 13, 1, **CLOTH),
    *ring(3.5, 3.5, 12.5, 12.5, 9, 11, 1, **CLOTH), cuboid([4.5, 8, 4.5], [11.5, 9, 11.5], 'cloth')], RACK, particle='filter_rack')
one_state('filter_rack')

# ---- still, condenser, packed tower. The retort's beak points north (facing), down into the condenser beside it.
BEAK = {'up': [2, 0, 4, 8], 'down': [2, 0, 4, 8], 'side': [0, 0, 8, 2], 'north': [6, 6, 8, 8], 'south': [6, 6, 8, 8]}
block_model('retort', [
    *round_solid(2, 14, 0, 8, 'body'), *round_solid(3, 13, 8, 10, {'side': 'body', 'up': 'top'}, cut=2),
    cuboid([6, 10, 6], [10, 11, 10], 'head'), *round_solid(4, 12, 11, 14, {'side': 'head', 'end': 'top'}, cut=2),
    cuboid([6, 14, 6], [10, 15, 10], {'side': 'head', 'end': 'top'}),
    cuboid([7, 11.5, -2], [9, 13.5, 6], 'head', uv=BEAK, rotation=('x', -22.5, [8, 13, 5]))],
    {'body': 'retort_body', 'head': 'retort_head', 'top': 'retort_top'}, particle='retort_body')
facing_state('retort')


def coil(x0, x1, y):
    """One turn of the copper worm: a square of tube 1.5 px thick."""
    uv = {'side': [0, 0, x1 - x0, 1.5], 'end': [0, 0, x1 - x0, 1.5]}
    t = 1.5
    return [cuboid([x0, y, z], [x1, y + t, z + t], 'coil', uv=uv) for z in (x0, x1 - t)] + \
           [cuboid([x, y, x0 + t], [x + t, y + t, x1 - t], 'coil', uv=uv, turn={'end': 90}) for x in (x0, x1 - t)]


vessel('condenser', [
    *round_solid(2, 14, 0, 1, 'side'), *round_solid(1, 15, 1, 9, {'side': 'side', 'end': 'top'}),
    *round_ring(1, 15, 9, 10, bottom=None), *coil(4, 12, 9.5), *coil(4, 12, 12),
    cuboid([10.5, 11, 10.5], [12, 12, 12], 'coil', uv={'all': [0, 0, 1.5, 1]}),
    cuboid([7, 12, 5.5], [9, 13.5, 10.5], 'coil', uv={'all': [0, 0, 5, 1.5]}, turn={'end': 90}),
    cuboid([7, 13.5, 7], [9, 15, 9], 'coil', uv={'all': [0, 0, 1.5, 2]}, turn={'all': 90}),
    cuboid([6, 15, 6], [10, 16, 10], 'coil', uv={'side': [0, 0, 4, 1], 'end': [0, 4, 4, 8]})],
    side='condenser_tub', inner='condenser_tub', coil='condenser_coil')
WINDOWS = {'north': 'window', 'south': 'window', 'side': 'side', 'end': 'top'}
vessel('absorption_tower', [*round_solid(0, 16, 0, 2, {'side': 'side', 'end': 'top'}), *round_solid(1, 15, 2, 14, WINDOWS),
                            *round_ring(0, 16, 14, 16, bottom='top')],
       inner='absorption_tower_side', window='absorption_tower_window')

# ---- pipes: modelled running north, turned by the block state. A straight run is one smooth tube; anything else is a
# fitting in the middle and an arm to every connected side.
SIDES = ['north', 'east', 'south', 'west', 'up', 'down']


def tube(z0, z1, r, tex='pipe', v=0):
    """A length of pipe of half width r along z."""
    a, b, uv = [8 - r, 8 - r, z0], [8 + r, 8 + r, z1], [0, v + z0, 2 * r, v + z1]
    return cuboid(a, b, tex, uv={'all': uv, 'north': [8, 8, 16, 16], 'south': [8, 8, 16, 16]}, turn={'east': 90, 'west': 90})


def collar(z0, z1, r, tex='pipe'):
    """A flange or socket round the pipe, its faces showing the end-on region."""
    size = 2 * r
    return cuboid([8 - r, 8 - r, z0], [8 + r, 8 + r, z1], tex, turn={'up': 90, 'down': 90},
                  uv={'side': [6, 0, 8, 8], 'end': [6, 0, 8, 8], 'north': [8, 8, 8 + size, 8 + size], 'south': [8, 8, 8 + size, 8 + size]})


def fitting(r, tex='pipe'):
    return cuboid([8 - r] * 3, [8 + r] * 3, tex, uv={'all': [8, 0, 16, 8]})


def when_straight(a, b, lone=False):
    """Exactly a and b are connected (or, for the lone run, nothing at all is)."""
    only = {side: 'true' if side in (a, b) else 'false' for side in SIDES}
    return {'OR': [only, {side: 'false' for side in SIDES}]} if lone else only


def when_fitting():
    """A bend, a tee or a dead end."""
    pairs = [{a: 'true', b: 'true'} for i, a in enumerate(SIDES) for b in SIDES[i + 1:]
             if {a, b} not in ({'north', 'south'}, {'east', 'west'}, {'up', 'down'})]
    ends = [{side: 'true' if side == end else 'false' for side in SIDES} for end in SIDES]
    return {'OR': pairs + ends}


def when_arm(side):
    """Connected on this side, unless the pipe runs straight through."""
    opposite = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}[side]
    return {'OR': [{side: 'true', opposite: 'false'}] + [{side: 'true', other: 'true'} for other in SIDES if other not in (side, opposite)]}


PIPES = {  # name: (tool, half width, fitting half width, elements of a straight run, elements of an arm)
    'ceramic_pipe': (3, 4, lambda: [tube(0, 16, 3), collar(0, 3, 4)], lambda: [tube(0, 4, 3), collar(0, 2, 4)]),
    'lead_pipe': (2, 3, lambda: [tube(0, 16, 2), collar(6, 10, 2.5)], lambda: [tube(0, 5, 2)]),
    'cast_iron_pipe': (3, 4, lambda: [tube(0, 16, 3), collar(0, 1, 4), collar(15, 16, 4)], lambda: [tube(0, 4, 3), collar(0, 1, 4)]),
    'gas_pipe': (2, 3, lambda: [tube(0, 16, 2), collar(0, 2, 2.5), collar(14, 16, 2.5)], lambda: [tube(0, 5, 2), collar(0, 2, 2.5)]),
}
THIN = display(1.15)
for name, (_, joint, straight, arm) in PIPES.items():
    block_model(f'{name}_straight', straight(), {'pipe': name})
    block_model(f'{name}_arm', arm(), {'pipe': name})
    block_model(f'{name}_fitting', [fitting(joint)], {'pipe': name})
    multipart(name, [(f'{name}_straight', {}, when_straight('north', 'south', lone=True)),
                     (f'{name}_straight', {'y': 90}, when_straight('east', 'west')),
                     (f'{name}_straight', {'x': 90}, when_straight('up', 'down')),
                     (f'{name}_fitting', {}, when_fitting())]
              + [(f'{name}_arm', FACING_ANY[side], when_arm(side)) for side in SIDES])
    block_item(name, f'{name}_straight', THIN)

# ---- valves: a body in the line, arms like the cast iron pipe, and the control on the first free side from the top
HANDLE = {'up': {'x': 270}, 'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'down': {'x': 90}}
BODY = [cuboid([4, 4, 4], [12, 12, 12], 'valve', uv={'all': [0, 0, 8, 8]})]


def handwheel(out):
    """Modelled on the north side: bonnet, stem, and a red wheel `out` px from the body."""
    z = 4 - out
    rod = {'all': [0, 8, 8, 9]}
    rim = [cuboid([4, y, z - 1], [12, y + 1, z], 'valve', uv=rod) for y in (3, 12)] + \
          [cuboid([x, 4, z - 1], [x + 1, 12, z], 'valve', uv=rod, turn={'all': 90}) for x in (3, 12)] + \
          [cuboid([4, 7.5, z - 0.75], [12, 8.5, z - 0.25], 'valve', uv=rod),
           cuboid([7.5, 4, z - 0.75], [8.5, 12, z - 0.25], 'valve', uv=rod, turn={'all': 90})]
    return rim + [cuboid([6, 6, 3], [10, 10, 4], 'valve', uv={'all': [8, 0, 12, 4]}),
                  cuboid([7, 7, z - 1.5], [9, 9, 3], 'valve', uv={'side': [11, 0, 13, 4], 'end': [11, 0, 13, 4], 'north': [0, 10, 4, 14]},
                         turn={'east': 90, 'west': 90})]


def actuator():
    return [cuboid([6, 6, 3], [10, 10, 4], 'valve', uv={'all': [8, 0, 12, 4]}),
            cuboid([4.5, 4.5, 0.5], [11.5, 11.5, 3], 'box', uv={'side': [0, 0, 8, 2], 'end': [0, 0, 8, 2], 'north': [0, 0, 8, 8]}),
            cuboid([6.5, 6.5, -0.5], [9.5, 9.5, 0.5], 'box', uv={'all': [8, 0, 12, 4]})]


block_model('valve_body', BODY, {'valve': 'valve'})
block_model('valve_closed', handwheel(1.5), {'valve': 'valve'})
block_model('valve_open', handwheel(3), {'valve': 'valve'})
for suffix in ['', '_on']:
    block_model(f'redstone_valve_control{suffix}', actuator(), {'valve': 'valve', 'box': f'redstone_valve{suffix}'})


def control(state):
    """The control stands on the first side that has no pipe, looking from the top round."""
    order = ['up', 'north', 'east', 'south', 'west', 'down']
    return [(side, {**{busy: 'true' for busy in order[:i]}, side: 'false', 'open': state}) for i, side in enumerate(order)]


LONE = {side: 'false' for side in SIDES}
for name, models in {'valve': ('valve_closed', 'valve_open'),
                     'redstone_valve': ('redstone_valve_control', 'redstone_valve_control_on')}.items():
    parts = [('valve_body', {}, None)]
    for side in SIDES:
        parts.append(('cast_iron_pipe_arm', FACING_ANY[side],
                      {'OR': [{side: 'true'}, LONE]} if side in ('north', 'south') else {side: 'true'}))
    for state, model in zip(('false', 'true'), models):
        parts += [(model, HANDLE[side], when) for side, when in control(state)]
    multipart(name, parts)
UPRIGHT_ARMS = [tube(0, 4, 3, 'pipe'), collar(0, 1, 4), tube(12, 16, 3, 'pipe'), collar(15, 16, 4)]


def upright(elements):
    """The same boxes with the north side turned up, for the one-piece item models of the valves."""
    turned = []
    for e in elements:
        (x0, y0, z0), (x1, y1, z1) = e['from'], e['to']
        faces = {{'north': 'up', 'up': 'south', 'south': 'down', 'down': 'north'}.get(f, f): dict(v) for f, v in e['faces'].items()}
        for face in ('east', 'west'):
            if face in faces:
                faces[face]['rotation'] = (faces[face].get('rotation', 0) + (270 if face == 'east' else 90)) % 360
        turned.append({**e, 'from': [x0, 16 - z1, y0], 'to': [x1, 16 - z0, y1], 'faces': {f: v for f, v in faces.items()}})
        for v in turned[-1]['faces'].values():
            if v.get('rotation') == 0:
                del v['rotation']
    return turned


block_model('valve_item', BODY + UPRIGHT_ARMS + upright(handwheel(3)), {'valve': 'valve', 'pipe': 'cast_iron_pipe'})
block_model('redstone_valve_item', BODY + UPRIGHT_ARMS + upright(actuator()),
            {'valve': 'valve', 'pipe': 'cast_iron_pipe', 'box': 'redstone_valve'})
block_item('valve', 'valve_item', THIN)
block_item('redstone_valve', 'redstone_valve_item', THIN)

# ---- wooden trough: an open channel; a side without a neighbour is boarded up, a drop gets a spout
TROUGH = {'plank': 'wooden_trough', 'wet': 'wooden_trough_inner'}
BED = {'side': 'plank', 'down': 'plank', 'up': 'wet'}
block_model('wooden_trough_bed', [cuboid([4, 4, 4], [12, 5, 12], BED),
                                  *[cuboid([x, 4, z], [x + 1, 10, z + 1], 'plank') for x in (3, 12) for z in (3, 12)]], TROUGH)
block_model('wooden_trough_arm', [cuboid([4, 4, 0], [12, 5, 4], BED), cuboid([3, 4, 0], [4, 10, 3], {'all': 'plank', 'east': 'wet'}),
                                  cuboid([12, 4, 0], [13, 10, 3], {'all': 'plank', 'west': 'wet'})], TROUGH)
block_model('wooden_trough_end', [cuboid([4, 4, 3], [12, 10, 4], {'all': 'plank', 'south': 'wet'})], TROUGH)
block_model('wooden_trough_spout', [cuboid([5, 0, 5], [11, 4, 11], 'plank'),
                                    cuboid([6, 5, 6], [10, 5.05, 10], {'up': 'hole'}, uv={'up': [6, 6, 10, 10]})],
            {**TROUGH, 'hole': 'iron_tank_top'})
block_model('wooden_trough_item', [cuboid([4, 4, 0], [12, 5, 16], BED), cuboid([3, 4, 0], [4, 10, 16], {'all': 'plank', 'east': 'wet'}),
                                   cuboid([12, 4, 0], [13, 10, 16], {'all': 'plank', 'west': 'wet'}),
                                   cuboid([2, 3, 7], [14, 4, 9], 'plank')], TROUGH)
multipart('wooden_trough', [('wooden_trough_bed', {}, None), ('wooden_trough_spout', {}, {'down': 'true'})]
          + [('wooden_trough_arm', FACING_FLAT[side], {'OR': [{side: 'true'}, LONE]} if side in ('north', 'south') else {side: 'true'})
             for side in FACING_FLAT]
          + [('wooden_trough_end', FACING_FLAT[side], {'OR': [{side: 'false', other: 'true'} for other in SIDES if other != side]}
              if side in ('north', 'south') else {side: 'false'}) for side in FACING_FLAT])
block_item('wooden_trough', 'wooden_trough_item', THIN)

# ---- pump: suction flange south, delivery flange north (facing), crank and drive wheel on top
WHEEL = {'east': [0, 0, 8, 8], 'west': [0, 0, 8, 8], 'all': [0, 8, 8, 10]}
PUMP = [
    cuboid([4, 4, 0], [12, 12, 2], 'outlet'), cuboid([4, 4, 14], [12, 12, 16], 'flange'),
    cuboid([4, 3, 2], [12, 13, 14], 'body', turn={'east': 0}), cuboid([3, 4, 2], [13, 12, 14], 'body'),
    *[cuboid([3, 0, z], [13, 3, z + 3], 'drive', uv={'all': [0, 12, 8, 15]}) for z in (2, 11)],
    cuboid([5, 13, 5], [11, 16, 11], 'drive', uv={'side': [8, 4, 16, 8], 'end': [8, 0, 16, 4]}),
    cuboid([1, 14, 7.5], [15, 15, 8.5], 'drive', uv={'side': [0, 8, 14, 9], 'end': [0, 8, 14, 9], 'east': [0, 8, 1, 9], 'west': [0, 8, 1, 9]}),
    cuboid([14, 10.5, 5], [15, 18.5 - 2.5, 11], 'drive', uv=WHEEL), cuboid([14, 11.5, 4], [15, 15, 12], 'drive', uv=WHEEL),
    cuboid([1, 13, 6.5], [2, 16, 9.5], 'drive', uv={'all': [8, 0, 11, 3]})]
SPIN = {'east': [0, 0, 8, 8], 'west': [0, 0, 8, 8], 'all': [0, 8, 8, 10]}
block_model('pump', PUMP,
    {'body': 'pump_body', 'flange': 'pump_flange', 'outlet': 'pump_outlet', 'drive': 'pump_drive'}, particle='pump_body')
variants('pump', {f'facing={facing}': ('pump', turn) for facing, turn in FACING_ANY.items()})

# ---- pipe mouth: the open end of a line (north), a wicker strainer round it, the pipe joined at the back (south)
WICKER = {'all': [0, 0, 8, 8]}
block_model('pipe_mouth', [tube(9, 16, 3, 'pipe'), collar(8, 10, 4, 'pipe'),
               cuboid([3, 3, 1], [4, 13, 9], 'wicker', uv=WICKER), cuboid([12, 3, 1], [13, 13, 9], 'wicker', uv=WICKER),
               cuboid([4, 3, 1], [12, 4, 9], 'wicker', uv=WICKER), cuboid([4, 12, 1], [12, 13, 9], 'wicker', uv=WICKER),
               cuboid([4, 4, 8], [12, 12, 9], 'wicker', uv=WICKER),
               *[cuboid([x, 4, 1.5], [x + 1, 12, 2.5], 'wicker', uv={'all': [0, 0, 1, 8]}) for x in (5.5, 9.5)],
               *[cuboid([4, y, 1.5], [12, y + 1, 2.5], 'wicker', uv={'all': [0, 0, 8, 1]}) for y in (5.5, 9.5)]],
            {'pipe': 'ceramic_pipe', 'wicker': 'wicker_basket'}, particle='ceramic_pipe')
variants('pipe_mouth', {f'facing={facing}': ('pipe_mouth', turn) for facing, turn in FACING_ANY.items()})

# ---- chimney, flue, gas holder
vessel('chimney', ring(2, 2, 14, 14, 0, 16, 3, bottom='top'), side='chimney')
block_model('flue', [cuboid([0, 0, 0], [16, 14, 16], {'north': 'front', 'side': 'side', 'end': 'side'}),
                     cuboid([0, 14, 0], [16, 16, 16], {'side': 'top', 'end': 'top'})],
            {'side': 'flue_side', 'front': 'flue', 'top': 'flue_top'})
facing_state('flue')
def gas_holder(rise):
    """The bell stands `rise` px above its middle position."""
    return [
        *round_ring(0, 16, 0, 7, 1, bottom='tank', side='tank', inner='tank'), *round_solid(1, 15, 5, 6, {'up': 'top'}),
        *round_solid(2, 14, 6, 13 + rise, {'side': 'bell', 'up': 'top'}),
        *round_solid(4, 12, 13 + rise, 14 + rise, {'side': 'bell', 'up': 'top'}, cut=2),
        *([cuboid([7, 14 + rise, 7], [9, 15 + rise, 9], {'side': 'bell', 'up': 'top'})] if rise < 1 else []),
        *[cuboid([x, 0, z], [x + 1, 16, z + 1], 'tank', uv={'side': [0, 0, 1, 16], 'end': [0, 9, 1, 10]}) for x in (0, 15) for z in (0, 15)],
        *[cuboid([1, 15, z], [15, 16, z + 1], 'tank', uv={'all': [1, 9, 15, 10]}) for z in (0, 15)],
        *[cuboid([x, 15, 1], [x + 1, 16, 15], 'tank', uv={'side': [1, 9, 15, 10], 'end': [1, 9, 15, 10]}, turn={'end': 90}) for x in (0, 15)]]

# ---- what the vessels hold: a liquid surface at two heights, tinted by the block colour handler from the
# `liquid` property. (x0, z0, x1, z1, y) of the surface when part full and when full; closed vessels show nothing.
LEVELS = {
    'earthen_jar': ((6, 6, 10, 10, 9.2), (6, 6, 10, 10, 9.8)), 'glazed_jar': ((6, 6, 10, 10, 9.2), (6, 6, 10, 10, 9.8)),
    'wooden_bucket': ((5, 5, 11, 11, 5), (4, 4, 12, 12, 11)), 'large_barrel': ((2, 2, 14, 14, 8), (3, 3, 13, 13, 14.5)),
    'stoneware_vat': ((3, 3, 13, 13, 7), (3, 3, 13, 13, 12.5)), 'lead_tank': ((2, 2, 14, 14, 8), (2, 2, 14, 14, 14)),
    'leaching_tank': ((2, 2, 14, 14, 7), (2, 2, 14, 14, 12)), 'settling_tank': ((2, 2, 14, 14, 7), (2, 2, 14, 14, 11)),
    'iron_tank': (None, (6, 6, 10, 10, 15)), 'stainless_tank': (None, (6, 6, 10, 10, 15)), 'evaporating_pan': ((1, 1, 15, 15, 3), (1, 1, 15, 15, 4.5)),
    'crystallising_pond': ((2, 2, 14, 14, 4.5), (2, 2, 14, 14, 7)), 'filter_rack': ((4.5, 4.5, 11.5, 11.5, 10.5), (3.5, 3.5, 12.5, 12.5, 12.5)),
    'retort': (None, None), 'absorption_tower': (None, None),
    'cast_iron_pot': ((4, 4, 12, 12, 6), (4, 4, 12, 12, 9)),
}
for name, (half, full) in LEVELS.items():
    overlays = liquid_levels(name, half, full)
    if name == 'filter_rack':
        overlays.append(({'fitted': 'true'}, 'filter_rack_cloth'))
    if overlays:  # closed vessels keep their plain variants: every level and liquid class shows the one model
        overlay_states(name, overlays)

# The pump at work: the crank and the drive wheel stand a quarter turn on, the wheel is blurred.
block_model('pump_running', PUMP[:-3] + [
    cuboid([14, 10.5, 5], [15, 16, 11], 'drive', uv=SPIN), cuboid([14, 11.5, 4], [15, 15, 12], 'drive', uv=SPIN),
    cuboid([1, 10, 6.5], [2, 13, 9.5], 'drive', uv={'all': [8, 0, 11, 3]})],
    {'body': 'pump_body', 'flange': 'pump_flange', 'outlet': 'pump_outlet', 'drive': 'pump_drive_running'}, particle='pump_body')
split_states('pump', 'running', {'false': '', 'true': '_running'})

# The gas holder's bell rides on what it holds: down in the tank, half way, right up under the guide frame.
for fill, rise in ((1, 0), (0, -5), (2, 2)):
    block_model('gas_holder' + ('' if fill == 1 else f'_{fill}'), gas_holder(rise),
                {'tank': 'gas_holder_tank', 'bell': 'gas_holder_bell', 'top': 'gas_holder_top'}, particle='gas_holder_tank')
variants('gas_holder', {'fill=0': ('gas_holder_0', {}), 'fill=1': ('gas_holder', {}), 'fill=2': ('gas_holder_2', {})})

# ---- sensors: modelled on a wall to the north (facing = the measured block). The reading shows in three steps.
STEPS = [('', range(0, 1)), ('_mid', range(1, 8)), ('_high', range(8, 16))]
PLATE = cuboid([4, 4, 0], [12, 12, 1], 'part', uv={'side': [0, 7, 8, 8], 'end': [0, 0, 8, 1], 'south': [0, 0, 8, 8], 'north': [0, 0, 8, 8]})


def float_switch(angle, y):
    arm = {'side': [0, 8, 8, 9], 'end': [0, 8, 8, 9]}
    return [PLATE, cuboid([5, 5, 1], [11, 11, 5], 'part', uv={'south': [8, 0, 14, 6], 'all': [8, 6, 14, 8]}, turn={'east': 90, 'west': 90}),
            cuboid([7, 11, 2], [9, 12, 4], 'part', uv={'all': [4, 10, 6, 12]}),
            cuboid([-1, 7.5, 2.5], [5, 8.5, 3.5], 'part', uv=arm, rotation=('z', angle, [5, 8, 3])),
            cuboid([-3, 6.5, 1.5], [0, 9.5, 4.5], 'part', uv={'all': [0, 10, 4, 14]}, rotation=('z', angle, [5, 8, 3]))]


def hydrometer(rise):
    return [PLATE, cuboid([5.5, 2, 1], [10.5, 3, 6], 'part', uv={'side': [8, 0, 14, 2], 'end': [8, 2, 14, 8]}),
            cuboid([5.5, 13, 1], [10.5, 14, 6], 'part', uv={'side': [8, 0, 14, 2], 'end': [8, 2, 14, 8]}),
            cuboid([6, 3, 1.5], [10, 13, 5.5], {'side': 'part'}, uv={'side': [8, 8, 12, 16]}, clear=True),
            cuboid([7, 3 + rise, 2.5], [9, 5 + rise, 4.5], 'part', uv={'all': [0, 8, 4, 12]}),
            cuboid([7.5, 5 + rise, 3], [8.5, 9 + rise, 4], 'part', uv={'all': [4, 8, 6, 15]})]


def gauge():
    edge = {'side': [0, 10, 8, 12], 'end': [0, 10, 8, 12]}
    face = lambda x, y, w, h: {**edge, 'south': [x, y, x + w, y + h], 'north': [10, 0, 16, 6]}
    return [cuboid([6, 6, 0], [10, 10, 2], 'dial', uv={'all': [10, 0, 16, 6]}),
            cuboid([5, 3, 2], [11, 13, 4], 'dial', uv=face(2, 0, 6, 10)), cuboid([3, 5, 2], [5, 11, 4], 'dial', uv=face(0, 2, 2, 6)),
            cuboid([11, 5, 2], [13, 11, 4], 'dial', uv=face(8, 2, 2, 6)),
            *[cuboid([x, y, 2], [x + 1, y + 1, 4], 'dial', uv=face(x - 3, 12 - y, 1, 1)) for x in (4, 11) for y in (4, 11)]]


for i, (suffix, _) in enumerate(STEPS):
    block_model('float_switch' + suffix, float_switch([22.5, 0, -22.5][i], 0), {'part': 'float_switch_on' if i else 'float_switch'})
    block_model('hydrometer_switch' + suffix, hydrometer([0, 2, 4][i]), {'part': 'hydrometer_switch'}, render_type=CUTOUT)
    block_model('pressure_switch' + suffix, gauge(), {'dial': f'pressure_switch_{i}'})
for name in ['float_switch', 'hydrometer_switch', 'pressure_switch']:
    variants(name, {f'facing={facing},power={power}': (name + suffix, turn) for facing, turn in FACING_ANY.items()
                    for suffix, powers in STEPS for power in powers})

# ---- tools, items, loot
TOOLS = {AXE: ['wooden_bucket', 'large_barrel', 'leaching_tank', 'filter_rack', 'settling_tank', 'wooden_trough', 'float_switch'],
         PICKAXE: ['earthen_jar', 'glazed_jar', 'stoneware_vat', 'lead_tank', 'iron_tank', 'stainless_tank', 'evaporating_pan', 'crystallising_pond',
                   'retort', 'condenser', 'absorption_tower', 'ceramic_pipe', 'lead_pipe', 'cast_iron_pipe', 'pump', 'pipe_mouth', 'valve',
                   'redstone_valve', 'chimney', 'flue', 'gas_pipe', 'gas_holder', 'hydrometer_switch', 'pressure_switch']}
PORTABLE = ['glazed_jar', 'wooden_bucket']
SHOWN = {'glazed_jar': display(1.5, 2.5), 'wooden_bucket': display(1.25, 1), 'evaporating_pan': display(1.05, 3),
         'crystallising_pond': display(1.05, 2), 'float_switch': display(1.2, 0.5, 45, 4), 'hydrometer_switch': display(1.3, 0, 45, 2.5),
         'pressure_switch': display(1.4, 0, 45, 3)}
for tool, names in TOOLS.items():
    for name in names:
        tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
        if name == 'earthen_jar':
            continue
        if name not in PIPES and name not in ('valve', 'redstone_valve', 'wooden_trough'):
            block_item(name, shown=SHOWN.get(name))
        if name in PORTABLE:
            block_loot(name, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
                'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                    'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid']}]}]}])
        elif name in ('iron_tank', 'lead_tank'):
            # Metal tanks can be electroplated (electric module): the coat stays with the tank when it is taken up.
            block_loot(name, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
                'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                    'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:plating']}]}]}])
        elif name == 'retort':
            # A glass retort keeps the composition of the glass it was blown from (soda-lime vs borosilicate).
            block_loot(name, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
                'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                    'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:composition']}]}]}])
        else:
            drops_self(name)

# The earthen jar block is the bronze module's jar put down: it breaks back into that item, with its contents.
block_loot('earthen_jar', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
    'type': 'minecraft:item', 'name': 'trtr:jar', 'functions': [{
        'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid', 'trtr:clay_body']}]}]}])

tag('block', 'mineable/pickaxe', ['trtr:cast_iron_pot'], 'minecraft')
block_loot('cast_iron_pot', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
    'type': 'minecraft:item', 'name': 'trtr:cast_iron_pot', 'functions': [{
        'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid']}]}]}])

for name in ['unfired_glazed_jar']:
    item_model(name)
# The unfired bodies are the fired ones in wet clay.
CLAY = 'minecraft:block/clay'
write('assets/trtr/models/item/raw_stoneware_vat.json', {'parent': 'trtr:item/stoneware_vat', 'textures': {
    key: CLAY for key in ('side', 'inner', 'top', 'particle')}})
write('assets/trtr/models/item/raw_ceramic_pipe.json', {'parent': 'trtr:item/ceramic_pipe', 'textures': {'pipe': CLAY, 'particle': CLAY}})
product_item_model('crystals', 'crystals')  # shape and colour follow the composition

tag('block', 'chimney', ['trtr:chimney'])
# Devices that give off gas but do not take it in: a gas pipe beside them reaches out to them.
tag('block', 'gas_outlets', [{'id': f'trtr:{name}', 'required': False} for name in [
    'condenser', 'charging_bell', 'beehive_oven', 'byproduct_oven', 'gas_producer', 'rotary_kiln', 'ammonia_condenser',
    'ammonia_converter', 'water_electrolyser', 'diaphragm_cell', 'mercury_cell', 'downs_cell', 'magnesium_cell',
    'hall_heroult_cell', 'zinc_electrowinning_cell', 'resistance_furnace', 'arc_furnace', 'cupellation_hearth', 'lead_pan',
    'zinc_retort', 'lead_retort', 'sulfur_burner', 'bell_jar']])
# Devices of other modules that take or give liquid through pipes (fluid.LiquidPort): pipes, troughs and valves reach out to them.
tag('block', 'liquid_ports', [{'id': f'trtr:{name}', 'required': False} for name in [
    'lead_chamber', 'carbonating_tower', 'gas_scrubber', 'stoneware_scrubber', 'lead_scrubber', 'bayer_digester', 'lead_retort',
    'shift_converter', 'gas_producer', 'copper_boiler', 'iron_boiler', 'steel_boiler', 'pipe_mouth']])
tag('item', 'liquid_pipes', ['trtr:ceramic_pipe', 'trtr:lead_pipe', 'trtr:cast_iron_pipe', 'trtr:pvc_pipe', 'trtr:hdpe_pipe'])

# ---- recipes (crafting table)
LEAD = '#c:ingots/lead'
shaped('wooden_bucket', ['P P', 'P P', ' P '], {'P': '#minecraft:planks'})
shaped('large_barrel', ['PIP', 'P P', 'PIP'], {'P': '#minecraft:planks', 'I': 'minecraft:iron_ingot'})
shaped('raw_stoneware_vat', ['T T', 'T T', 'TTT'], {'T': 'tempered_clay'})
shaped('lead_tank', ['LPL', 'L L', 'LPL'], {'L': LEAD, 'P': '#minecraft:planks'})
shaped('iron_tank', ['III', 'I I', 'III'], {'I': 'minecraft:iron_ingot'})
shaped('stainless_tank', ['SSS', 'S S', 'SSS'], {'S': STAINLESS_STEEL})
shaped('leaching_tank', ['P P', 'PSP', 'PPP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
shaped('evaporating_pan', ['B B', 'BBB'], {'B': 'minecraft:brick'})
shaped('crystallising_pond', ['BSB', 'BBB'], {'B': 'minecraft:brick', 'S': 'minecraft:stick'})
shaped('filter_rack', ['S S', 'SPS', 'S S'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
shaped('settling_tank', ['P P', 'P P', 'PBP'], {'P': '#minecraft:planks', 'B': 'minecraft:brick'})
shaped('retort', ['BBB', 'B B', ' BB'], {'B': 'minecraft:brick'})
shaped('condenser', ['CCC', 'B B', 'CCC'], {'C': 'minecraft:copper_ingot', 'B': 'minecraft:brick'})
shaped('absorption_tower', ['BKB', 'BKB', 'BKB'], {'B': 'minecraft:brick', 'K': 'minecraft:charcoal'})
shaped('wooden_trough', ['P P', ' P '], {'P': '#minecraft:planks'}, count=4)
shaped('raw_ceramic_pipe', ['TTT'], {'T': 'tempered_clay'}, count=2)
shaped('lead_pipe', ['LLL', '   ', 'LLL'], {'L': LEAD}, count=6)
shaped('cast_iron_pipe', ['III', '   ', 'III'], {'I': 'minecraft:iron_ingot'}, count=4)
shaped('pump', ['ICI', 'PWP', 'ICI'],  # turned by a shaft: a wheel inside, not redstone
       {'I': 'minecraft:iron_ingot', 'C': 'minecraft:copper_ingot', 'P': 'cast_iron_pipe', 'W': 'wheel_paddle'})
shaped('valve', ['S', 'I', 'B'], {'S': 'minecraft:stick', 'I': 'minecraft:iron_ingot', 'B': 'minecraft:brick'})
shapeless('redstone_valve', ['valve', 'minecraft:redstone'])
shaped('chimney', ['B B', 'B B'], {'B': 'minecraft:brick'}, count=2)
shaped('flue', ['BBB', '   ', 'BBB'], {'B': 'minecraft:brick'}, count=2)
shaped('pipe_mouth', [' P ', 'SSS'], {'P': '#trtr:liquid_pipes', 'S': 'minecraft:stick'})
shaped('gas_pipe', ['I I'], {'I': 'minecraft:iron_ingot'}, count=4)
shaped('gas_holder', ['III', 'I I', 'P P'], {'I': 'minecraft:iron_ingot', 'P': '#minecraft:planks'})
shaped('float_switch', ['S', 'P', 'R'], {'S': 'minecraft:stick', 'P': '#minecraft:planks', 'R': 'minecraft:redstone'})
shaped('hydrometer_switch', ['G', 'S', 'R'], {'G': 'minecraft:glass', 'S': 'minecraft:stick', 'R': 'minecraft:redstone'})
shaped('pressure_switch', ['C', 'I', 'R'],
       {'C': 'minecraft:copper_ingot', 'I': 'minecraft:iron_ingot', 'R': 'minecraft:redstone'})
shapeless('unfired_glazed_jar', ['jar', 'wood_ash'])
# Wood ash from a log left on the campfire: the same item the lime module's kilns collect.
write('data/trtr/recipe/wood_ash_from_campfire.json', {
    'type': 'minecraft:campfire_cooking', 'category': 'misc', 'ingredient': {'tag': 'minecraft:logs_that_burn'},
    'result': {'id': 'trtr:wood_ash'}, 'cookingtime': 600, 'experience': 0.0})
for recipe, ingredient in [('wooden_bucket', 'minecraft:oak_planks'), ('leaching_tank', 'minecraft:oak_planks'),
                           ('raw_stoneware_vat', 'tempered_clay'), ('raw_ceramic_pipe', 'tempered_clay'),
                           ('evaporating_pan', 'minecraft:brick'), ('crystallising_pond', 'minecraft:brick'),
                           ('unfired_glazed_jar', 'wood_ash'), ('stainless_tank', 'alloy_steel_ingot')]:
    unlock(recipe, ingredient)

# ---- translations
t = {
 'block.trtr.earthen_jar': ('陶罐', 'Pottery Jar'), 'block.trtr.glazed_jar': ('釉陶罐', 'Glazed Jar'),
 'block.trtr.cast_iron_pot': ('铸铁锅', 'Cast Iron Pot'),
 'tooltip.trtr.cast_iron_pot': ('潜行右键放下成一口锅（1000 mB）：架在火上熬盐和浓酸（盐饼第一步）',
                                'Sneak-use to set it down as a pan (1000 mB): boil salt and strong acid over a fire (the first salt-cake step)'),
 'block.trtr.wooden_bucket': ('木桶', 'Wooden Bucket'), 'block.trtr.large_barrel': ('大木桶', 'Large Barrel'),
 'item.trtr.raw_stoneware_vat': ('陶缸坯', 'Unfired Stoneware Vat'), 'item.trtr.raw_ceramic_pipe': ('陶管坯', 'Unfired Ceramic Pipe'),
 'block.trtr.stoneware_vat': ('陶缸', 'Stoneware Vat'), 'block.trtr.lead_tank': ('铅槽', 'Lead-lined Tank'),
 'block.trtr.iron_tank': ('铁罐', 'Iron Tank'), 'block.trtr.stainless_tank': ('不锈钢罐', 'Stainless Steel Tank'), 'block.trtr.leaching_tank': ('浸出槽', 'Leaching Tank'),
 'block.trtr.evaporating_pan': ('蒸发锅', 'Evaporating Pan'),
 'block.trtr.crystallising_pond': ('结晶池', 'Crystallising Pond'),
 'block.trtr.filter_rack': ('滤布架', 'Filter Rack'), 'block.trtr.settling_tank': ('沉降池', 'Settling Tank'),
 'block.trtr.retort': ('甑', 'Retort'), 'block.trtr.condenser': ('冷凝器', 'Condenser'),
 'block.trtr.absorption_tower': ('填料塔', 'Packed Tower'), 'block.trtr.wooden_trough': ('木槽', 'Wooden Trough'),
 'block.trtr.ceramic_pipe': ('陶管', 'Ceramic Pipe'), 'block.trtr.lead_pipe': ('铅管', 'Lead Pipe'),
 'block.trtr.cast_iron_pipe': ('铸铁管', 'Cast Iron Pipe'), 'block.trtr.pump': ('泵', 'Pump'), 'block.trtr.pipe_mouth': ('管口', 'Pipe Mouth'),
 'block.trtr.valve': ('阀门', 'Valve'), 'block.trtr.redstone_valve': ('红石阀门', 'Redstone Valve'),
 'block.trtr.chimney': ('烟囱', 'Chimney'), 'block.trtr.flue': ('烟道', 'Flue'),
 'block.trtr.gas_pipe': ('气管', 'Gas Pipe'), 'block.trtr.gas_holder': ('储气柜', 'Gas Holder'),
 'block.trtr.float_switch': ('液位浮子', 'Float Switch'),
 'block.trtr.hydrometer_switch': ('比重计开关', 'Hydrometer Switch'),
 'block.trtr.pressure_switch': ('压力开关', 'Pressure Switch'),
 'item.trtr.crystals': ('晶体', 'Crystals'),
 'item.trtr.crystals.of': ('%s晶体', '%s Crystals'),
 'item.trtr.unfired_glazed_jar': ('上釉的陶罐坯', 'Unfired Glazed Jar'),
 'gamerule.trtrGasHazards': ('TRTR：有毒气体伤害玩家', 'TRTR: toxic gases harm players'),
 'message.trtr.vessel': ('%s/%s mB，%s', '%s/%s mB, %s'),
 'message.trtr.vessel_full': ('装不下一整桶', 'No room for a whole bucket'),
 'message.trtr.vessel_turbid': ('浑浊', 'turbid'),
 'message.trtr.vessel_sediment': ('沉淀 %s mol', 'sediment %s mol'),
 'message.trtr.vessel_pierced': ('已蚀穿', 'eaten through'),
 'message.trtr.vessel_corroding': ('内容物在腐蚀壁材（完好度 %s/100）', 'the contents are eating the wall (soundness %s/100)'),
 'message.trtr.vessel_nearly_eaten': ('快被蚀穿了！（完好度 %s/100）', 'nearly eaten through! (soundness %s/100)'),
 'message.trtr.patch.done': ('铆上一块，壁又厚了', 'Riveted a patch on: the wall is sound again'),
 'message.trtr.patch.sound': ('壁还厚，不用补', 'The wall is thick enough'),
 'message.trtr.patch.drain_first': ('先把里面放空', 'Drain it first'),
 'message.trtr.patch.not_metal': ('这种壁补不了，只能换', 'A wall like this cannot be patched, only replaced'),
 'message.trtr.patch.wrong_metal': ('另一只手里拿同样的金属来补', 'Hold some of the same metal in the other hand'),
 'message.trtr.acid_spatter': ('酸液喷溅！应把酸倒进水里', 'The acid spatters! Pour acid into water, never water into acid'),
 'message.trtr.retort_thermal_shock': ('曲颈甑受不住冷热骤变，炸裂了', 'The glass retort cracked from thermal shock'),
 'tooltip.trtr.retort_glass': ('玻璃壁，耐急冷急热约 %s K', 'Glass wall, stands about %s K of thermal shock'),
 'message.trtr.flue_clean': ('烟道里是干净的', 'The flue is clean'),
 'message.trtr.gas_holder': ('钟罩升到 %s 成', 'The bell stands at %s tenths'),
 'message.trtr.gas_sulfur_dioxide': ('呛人的硫磺味，咳个不停', 'A choking smell of burning sulfur'),
 'message.trtr.gas_chlorine': ('黄绿色的气体刺得睁不开眼', 'A yellow-green gas stings your eyes and throat'),
 'tooltip.trtr.fluid': ('%s/%s mB', '%s/%s mB'),
 'tooltip.trtr.fluid_hot': ('还烫着，正在凉', 'Still hot, and cooling'),
 'tooltip.trtr.fluid_warm': ('温的', 'Lukewarm'),
}
# One usage line each (shown by integration.UsageTooltips). Materials and limits: process.MaterialCompatibility,
# fluid.VesselKind, VesselBlockEntity, FluidTransport, PumpBlockEntity, GasHolderBlockEntity, FlueBlockEntity, SensorBlock.
t.update({
 'tooltip.trtr.earthen_jar': ('250 mB；没上釉，装着液体每分钟渗掉 1%，存液体用釉陶罐', '250 mB; unglazed, it seeps 1% of its liquid a minute, so keep liquids in a glazed jar'),
 'tooltip.trtr.glazed_jar': ('250 mB，能装酸和碱水；对着水右键舀满，潜行右键放下。氢氟酸会蚀穿它',
                             '250 mB; holds acids and lye. Use on water to fill, sneak-use to set down. Hydrofluoric acid eats it'),
 'tooltip.trtr.wooden_bucket': ('1000 mB，对着水右键舀满，潜行右键放下；装满清水可代替水桶入配方。木头怕酸、氯和熔盐',
                                '1000 mB; use on water to fill, sneak-use to set down; a full one stands in for a water bucket in recipes. '
                                'Acid, chlorine and molten salt ruin wood'),
 'tooltip.trtr.large_barrel': ('8000 mB 木桶，只宜装水、卤水、氨水；酸会把它蚀穿漏光',
                               '8000 mB of wood: water, brine and ammonia water only; acid eats through and it drains'),
 'tooltip.trtr.stoneware_vat': ('4000 mB 溶解槽：右键投入固体料溶进去；釉面耐酸，怕氢氟酸',
                                '4000 mB dissolving vat: use solids on it to dissolve them; the glaze resists acids, not hydrofluoric'),
 'tooltip.trtr.lead_tank': ('1000 mB，耐稀硫酸；浓硫酸（≥78%）和硝酸会把铅蚀穿',
                            '1000 mB; stands dilute sulfuric acid, but strong (78% and over) sulfuric and nitric acid eat the lead'),
 'tooltip.trtr.iron_tank': ('16000 mB，装浓硫酸、碱水、氨水；稀硫酸、盐酸、湿氯会把铁蚀穿，清水也慢慢锈它',
                            '16000 mB for strong sulfuric acid, lye and ammonia; dilute sulfuric, hydrochloric acid and wet chlorine '
                            'eat the iron, even water rusts it slowly'),
 'tooltip.trtr.stainless_tank': ('16000 mB，硝酸、碱水、氨水、清水都装得住；盐酸、氢氟酸、湿氯照样蚀穿，硫酸慢慢蚀它',
                                 '16000 mB for nitric acid, lye, ammonia and water; hydrochloric and hydrofluoric acid and wet chlorine '
                                 'still eat through, sulfuric acid wears it slowly'),
 'tooltip.trtr.leaching_tank': ('4000 mB 木槽：投入固体料，用水浸出可溶的部分；不能装酸',
                                '4000 mB wooden tank: drop solids in and leach out what dissolves; keep acid out'),
 'tooltip.trtr.evaporating_pan': ('下面生火就煮（篝火 900 K），露天的晴天白天慢慢晒；析出的晶体空手右键刮下',
                                  'Boils over a fire (a campfire is 900 K), dries slowly in open daylight; use an empty hand to scrape the crystals'),
 'tooltip.trtr.crystallising_pond': ('热液倒进来放凉到 300 K 以下析出一茬干净的晶体；空手右键刮下，母液留着',
                                     'Pour hot liquor in; below 300 K it lets fall one clean crop. Empty hand scrapes it, the mother liquor stays'),
 'tooltip.trtr.filter_rack': ('先右键装滤布：悬浮物留在布上，清液漏进正下方的容器；一块滤布用 64 次',
                              'Fit a filter cloth first: the solids stay on it, clear liquor drips into the vessel below; a cloth lasts 64 passes'),
 'tooltip.trtr.settling_tank': ('浑液里的悬浮物每秒沉下一成；空手右键刮取沉渣',
                                'A tenth of the suspended solids settle each second; empty hand scrapes the sludge'),
 'tooltip.trtr.retort': ('下面生火蒸馏，旁边或上方贴一个冷凝器、冷凝器下面放接收的容器；没有冷凝器，蒸气直接散进空气',
                         'Distils over a fire; set a condenser beside or above it with a vessel under the condenser. '
                         'Without one the vapour goes into the air'),
 'tooltip.trtr.condenser': ('贴在甑或炼焦炉旁：蒸气冷成液体，流进正下方的容器',
                            'Beside a retort or coke oven: cools the vapour to liquid for the vessel directly below'),
 'tooltip.trtr.absorption_tower': ('竖着叠高，越高吸得越全：气管接上任一节，气从底节往上走；吸收液倒进顶节往下淋，没吸收的气从顶上放出',
                                   'Stack it tall, the taller the better it absorbs: pipe gas into any section and it rises from the bottom; '
                                   'pour the liquor in at the top to trickle down, what is not taken up leaves at the top'),
 'tooltip.trtr.wooden_trough': ('敞着口，只能往低处自流；装酸会烂掉',
                                'Open on top: downhill only. Acid rots it'),
 'tooltip.trtr.ceramic_pipe': ('耐酸碱；氢氟酸和熔盐会让它破掉',
                               'Stands acid and lye; hydrofluoric acid or molten salt breaks it'),
 'tooltip.trtr.lead_pipe': ('送稀硫酸；浓硫酸和硝酸会让它破掉',
                            'For dilute sulfuric acid; strong sulfuric or nitric acid breaks it'),
 'tooltip.trtr.cast_iron_pipe': ('最粗，送水、浓硫酸、碱；稀酸会让它破掉',
                                 'The widest: water, strong sulfuric acid and lye; dilute acids break it'),
 'tooltip.trtr.pipe.flow': ('每 10 格落 1 格，过 %s mB/秒；每 100 格落 1 格，过 %s mB/秒', 'Falling 1 in 10 it carries %s mB/s; 1 in 100, %s mB/s'),
 'tooltip.trtr.pipe.loss': ('泵送 %s mB/秒，每 100 格损失 %s 格扬程', 'Pumping %s mB/s costs %s blocks of head per 100 blocks'),
 'tooltip.trtr.pipe.bend': ('一个弯头顶 %s 格直管', 'A bend is worth %s blocks of straight pipe'),
 'tooltip.trtr.pipe.holds': ('承 %s 格水头，再高就爆', 'Holds %s blocks of head and bursts above that'),
 'tooltip.trtr.pipe_mouth': ('管路敞着的一头。浸在水里就从那里取水：另一头低，水自己流；高，中间接泵来吸。别处来的水也从这里放出去',
                             'The open end of a line. In water it takes water in: to a lower place it runs by itself, to a higher one put a pump between. '
                             'What comes the other way runs out here'),
 'sense.trtr.pump.still': ('泵停着', 'The pump stands still'),
 'sense.trtr.pump.nothing': ('空转，吸进来的是空气', 'It turns over on air'),
 'sense.trtr.pump.pumping': ('一下一下，出水匀', 'A steady stroke, the water comes even'),
 'sense.trtr.pump.cavitating': ('咔咔响，像在嚼石子，出水比转得该有的少：离水面太高了，把泵挪低', 'It rattles as if chewing gravel and gives less than its stroke: too high above the water, set it lower'),
 'sense.trtr.pump.no_suction': ('拉得动却吸不上水：离水面太高了，把泵挪低', 'It pulls and no water comes: too high above the water, set it lower'),
 'message.trtr.wet_chlorine': ('湿的氯气把%s蚀穿了', 'Damp chlorine has eaten through the %s'),
 'message.trtr.pipe_burst': ('%s爆了：它承 %s 格水头，这里有 %s 格', '%s burst: it holds %s blocks of head, and there were %s'),
 'tooltip.trtr.valve': ('右键开关；关着时管路在这里断开', 'Use to open or shut; shut, it breaks the line'),
 'tooltip.trtr.redstone_valve': ('有红石信号才开', 'Opens only on a redstone signal'),
 'tooltip.trtr.pump': ('背面进、正面出，转多快出多少水；要接轴，送得越高、管子越细越长就越沉。离水面六格以内放得稳，高了吸不上来',
                       'In at the back, out at the front, as much as it is turned; driven by a shaft, the heavier the higher it lifts and the '
                       'narrower and longer the pipe. Keep it within six blocks of the water, higher it will not draw'),
 'tooltip.trtr.chimney': ('竖着叠在炉窑上：陶窑每节 +40 K（最多三节）；烟从顶上放出，每节淡一成半',
                          'Stack it on a furnace: a kiln gains 40 K a block (three at most); the smoke leaves at the top, 15% thinner a block'),
 'tooltip.trtr.flue': ('串进烟路：烟气每过一格截下 25% 的烟尘和升华物；空手右键清扫，收回成晶体',
                       'Put it in the smoke path: each block catches 25% of the fume; use an empty hand to sweep it out as crystals'),
 'tooltip.trtr.gas_pipe': ('把设备的气送到储气柜、填料塔或收气的设备；末端开着的气散进空气里。湿的氯气会蚀穿它，那一段换成烟道',
                           'Carries a device\'s gas to a gas holder, packed tower or a device that takes gas; an open end lets it into the air. Damp chlorine eats it through: use flue there'),
 'tooltip.trtr.gas_holder': ('常压储气 40 mol；有红石信号时每秒放出 2 mol 沿气管送走。湿的氯气会蚀穿它，先过浓硫酸塔',
                             'Holds 40 mol at one atmosphere; on a redstone signal it sends 2 mol a second down the pipe. Damp chlorine eats it through: dry it over strong sulfuric acid first'),
 'tooltip.trtr.float_switch': ('贴在容器、锅炉上：按液位输出红石 1～15。空手右键看刻度', 'Set against a vessel or a boiler: redstone 1-15 by how full it is. Use it to read the scale'),
 'tooltip.trtr.hydrometer_switch': ('贴在容器、蓄电池上：比重 1.0～2.0 输出红石 0～15。空手右键看刻度', 'Set against a vessel or a battery: redstone 0-15 for a density of 1.0-2.0. Use it to read the scale'),
 'tooltip.trtr.pressure_switch': ('贴在储气柜、锅炉上：按压力占满刻度的多少输出红石 0～15。空手右键看表，潜行右键换量程', 'Set against a gas holder or a boiler: redstone 0-15 by how much of the scale is used. Use it to read the dial, sneak-use to change the range'),
 'tooltip.trtr.crystals': ('单独放进合成格，主要成分够纯就整理成成品（硝石、纯碱、明矾……），零头损失',
                           'Alone in the crafting grid it sorts into the finished product (saltpetre, soda, alum...) when pure enough; '
                           'the odd remainder is lost'),
 'tooltip.trtr.unfired_glazed_jar': ('灰釉要 1500 K 才熔，砖砌的大窑才烧得到', 'An ash glaze melts at 1500 K: it takes a brick-built kiln'),
})
SUBSTANCES = {
 'sodium_chloride': ('食盐', 'Salt'), 'potassium_nitrate': ('硝石', 'Saltpetre'),
 'calcium_nitrate': ('硝酸钙', 'Calcium nitrate'), 'sodium_sulfate': ('芒硝', 'Sodium sulfate'),
 'copper_sulfate': ('胆矾', 'Blue vitriol'), 'ferrous_sulfate': ('绿矾', 'Green vitriol'),
 'lead_sulfate': ('硫酸铅', 'Lead sulfate'), 'gypsum': ('石膏', 'Gypsum'), 'anhydrite': ('硫酸钙', 'Calcium sulfate'),
 'calcium_chloride': ('氯化钙', 'Calcium chloride'), 'magnesium_chloride': ('氯化镁', 'Magnesium chloride'),
 'cupric_chloride': ('氯化铜', 'Cupric chloride'), 'sodium_carbonate': ('纯碱', 'Soda ash'),
 'sodium_bicarbonate': ('小苏打', 'Baking soda'), 'potassium_carbonate': ('钾碱', 'Potash'),
 'sodium_hydroxide': ('烧碱', 'Caustic soda'), 'potassium_hydroxide': ('苛性钾', 'Caustic potash'),
 'alum': ('明矾', 'Alum'), 'sulfuric_acid': ('硫酸', 'Sulfuric acid'),
 'hydrochloric_acid': ('盐酸', 'Hydrochloric acid'), 'nitric_acid': ('硝酸', 'Nitric acid'),
 'sulfur_trioxide': ('三氧化硫', 'Sulfur trioxide'), 'ammonia': ('氨', 'Ammonia'), 'chlorine': ('氯气', 'Chlorine'),
 'nitrogen': ('氮气', 'Nitrogen'), 'lead': ('铅', 'Lead'),
}
for name, values in SUBSTANCES.items():
    t['substance.trtr.' + name] = values
write('data/trtr/trtr/economy/gaps_fluids.json', {'values': {'trtr:stainless_tank': {'0': 160.0, '8': 60.0}}})
lang(t)
print('Fluids data generated.')

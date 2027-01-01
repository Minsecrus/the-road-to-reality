"""Round pipes that join up: modelled running north, turned by the block state.

A straight run is one smooth tube; anything else is a fitting in the middle and an arm to every connected side.
"""
from model_kit.world import FACING_ANY, block_item, block_model, cuboid, display, multipart

SIDES = ['north', 'east', 'south', 'west', 'up', 'down']
OPPOSITE = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}


def tube(z0, z1, r, tex='pipe'):
    """A length of pipe of half width r along z."""
    uv = [0, z0, 2 * r, z1]
    return cuboid([8 - r, 8 - r, z0], [8 + r, 8 + r, z1], tex, uv={'all': uv, 'north': [8, 8, 16, 16], 'south': [8, 8, 16, 16]}, turn={'east': 90, 'west': 90})


def collar(z0, z1, r, tex='pipe'):
    """A flange or socket round the pipe, its faces showing the end-on region."""
    size = min(8, 2 * r)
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
    pairs = [{a: 'true', b: 'true'} for i, a in enumerate(SIDES) for b in SIDES[i + 1:] if OPPOSITE[a] != b]
    return {'OR': pairs + [{side: 'true' if side == end else 'false' for side in SIDES} for end in SIDES]}


def when_arm(side):
    """Connected on this side, unless the pipe runs straight through."""
    return {'OR': [{side: 'true', OPPOSITE[side]: 'false'}] + [{side: 'true', other: 'true'} for other in SIDES if other not in (side, OPPOSITE[side])]}


def runs(name, only=None):
    """The multipart rows of `name`_straight, `name`_fitting and `name`_arm; `only`: a further condition on all of them."""
    both = (lambda when: {'AND': [when, only]}) if only else (lambda when: when)
    return [(f'{name}_straight', {}, both(when_straight('north', 'south', lone=True))),
            (f'{name}_straight', {'y': 90}, both(when_straight('east', 'west'))),
            (f'{name}_straight', {'x': 90}, both(when_straight('up', 'down'))),
            (f'{name}_fitting', {}, both(when_fitting()))] + [(f'{name}_arm', FACING_ANY[side], both(when_arm(side))) for side in SIDES]


def pipe(name, r, flange, joint):
    """Models, block state and item of a flanged pipe of half width r."""
    block_model(f'{name}_straight', [tube(0, 16, r), collar(0, 1, flange), collar(15, 16, flange)], {'pipe': name})
    block_model(f'{name}_arm', [tube(0, 8 - joint, r), collar(0, 1, flange)], {'pipe': name})
    block_model(f'{name}_fitting', [fitting(joint)], {'pipe': name})
    multipart(name, runs(name))
    block_item(name, f'{name}_straight', display(1.15))


def sleeve(name, r, texture):
    """Lagging wound round a pipe: the same three pieces, a little fatter, and short of the flanges at the ends."""
    wool = {'all': [0, 0, 2 * r, 14]}
    block_model(f'{name}_straight', [cuboid([8 - r, 8 - r, 1], [8 + r, 8 + r, 15], 'cloth', uv=wool, turn={'east': 90, 'west': 90})], {'cloth': texture})
    block_model(f'{name}_arm', [cuboid([8 - r, 8 - r, 1], [8 + r, 8 + r, 8 - r], 'cloth', uv={'all': [0, 0, 2 * r, 7 - r]}, turn={'east': 90, 'west': 90})], {'cloth': texture})
    block_model(f'{name}_fitting', [cuboid([8 - r] * 3, [8 + r] * 3, 'cloth', uv={'all': [0, 0, 2 * r, 2 * r]})], {'cloth': texture})

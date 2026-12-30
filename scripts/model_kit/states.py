"""Block states and the common tables of the model kit: the one place where a block state file is written.

Every builder of the kit (fire, world, boxes, mech) and the generators that write their models by hand describe a
block's variants in their own terms and hand them to `write_variants`; multipart states go through `write_multipart`.
"""
from trtr_gen import FACING_ROTATION, write

# Turns that bring a model built facing north round to each side.
FACING_FLAT = {name: ({'y': turn} if turn else {}) for name, turn in FACING_ROTATION.items()}
FACING_ANY = {'north': {}, 'south': {'y': 180}, 'west': {'y': 270}, 'east': {'y': 90}, 'up': {'x': 270}, 'down': {'x': 90}}


def apply(model, x=0, y=0):
    """What a variant or a part shows: a block model of the mod and how it is turned."""
    result = {'model': f'trtr:block/{model}'}
    if x:
        result['x'] = x
    if y:
        result['y'] = y
    return result


def write_variants(name, table):
    """table: 'prop=value,...' -> apply()."""
    write(f'assets/trtr/blockstates/{name}.json', {'variants': table})


def write_multipart(name, parts):
    """parts: (apply(), when or None)."""
    write(f'assets/trtr/blockstates/{name}.json', {'multipart': [
        {**({'when': when} if when else {}), 'apply': shown} for shown, when in parts]})


def facing_variants(name, models, turn=0, prop='facing'):
    """Four turns of each model. models: the rest of the state key ('' or 'lit=true') -> model name; turn: extra
    degrees for blocks whose property holds the way the player looked."""
    table = {}
    for rest, model in models.items():
        for facing, rotation in FACING_ROTATION.items():
            table[','.join(part for part in (f'{prop}={facing}', rest) if part)] = apply(model, y=(rotation + turn) % 360)
    write_variants(name, table)

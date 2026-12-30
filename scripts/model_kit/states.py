"""Block states and the common tables of the model kit: the one place where a block state file is written.

Every builder of the kit (fire, world, boxes, mech) and the generators that write their models by hand describe a
block's variants in their own terms and hand them to `write_variants`; multipart states go through `write_multipart`.
"""
from contextlib import contextmanager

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


# After-images are a hair smaller than the part, the older ones more so: no plane is shared with a solid part or another image.
GHOST_INSET = {'look/ghost/': 0.08, 'look/trace/': 0.15}


def texture_key(path):
    """Short name of a texture inside a model. The derived sheets of paint_looks_textures.py keep their folder in it,
    so that a part and its blurred or ghosted twin can stand in one model."""
    name = path.split(':')[-1].removeprefix('block/')
    return name[5:].replace('/', '_') if name.startswith('look/') else name.split('/')[-1]


@contextmanager
def ghosting(model, faint=False):
    """What the running look of a machine that works in strokes is made of (docs/033): everything built inside the
    `with` is a see-through after-image, block/look/ghost/<sheet> (faint: block/look/trace/<sheet>, further back in time),
    kept apart from the solid elements because it needs the translucent render layer."""
    kept = model.elements, model.textures, model.ghost_sheet
    model.elements, model.textures, model.ghost_sheet = model.ghosts, model.ghost_textures, 'look/trace/' if faint else 'look/ghost/'
    try:
        yield model
    finally:
        model.elements, model.textures, model.ghost_sheet = kept


def shrunk(a, b, sheet):
    """The box of an after-image."""
    inset = [min(GHOST_INSET[sheet], (hi - lo) / 4) for lo, hi in zip(a, b)]
    return [lo + d for lo, d in zip(a, inset)], [hi - d for hi, d in zip(b, inset)]


def composite(value, ghosts, textures):
    """A finished model plus its after-images as a NeoForge composite: one child per render layer."""
    value = dict(value)
    solid = {'render_type': value.pop('render_type', 'minecraft:solid'), 'textures': value['textures'], 'elements': value.pop('elements')}
    particle = value['textures']['particle']
    return {**value, 'textures': {'particle': particle}, 'loader': 'neoforge:composite', 'children': {
        'solid': solid,
        'translucent': {'render_type': 'minecraft:translucent', 'textures': {**textures, 'particle': particle}, 'elements': ghosts}}}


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

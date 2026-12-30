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


AXIS = {'down': 1, 'up': 1, 'north': 2, 'south': 2, 'west': 0, 'east': 0}
OUTWARD = ('up', 'south', 'east')


def _texel(element, face, point):
    """The texture and texel (in quarters) an unrotated element shows on a face at a point."""
    (x0, y0, z0), (x1, y1, z1) = element['from'], element['to']
    x, y, z = point
    s, t = {'down': (x - x0, z1 - z), 'up': (x - x0, z - z0), 'north': (x1 - x, y1 - y), 'south': (x - x0, y1 - y),
            'west': (z - z0, y1 - y), 'east': (z1 - z, y1 - y)}[face]
    w, h = {'down': (x1 - x0, z1 - z0), 'up': (x1 - x0, z1 - z0)}.get(face) or ((x1 - x0 if AXIS[face] == 2 else z1 - z0), y1 - y0)
    info = element['faces'][face]
    s, t = s / w, t / h
    for _ in range(info.get('rotation', 0) // 90):
        s, t = t, 1 - s
    u0, v0, u1, v1 = info['uv']
    return info['texture'], round((u0 + s * (u1 - u0)) * 4), round((v0 + t * (v1 - v0)) * 4)


def settle(elements):
    """Two faces in one plane that look the same way and show different texels flicker. The larger of the two is drawn in by
    a hair, so the fitting on it stays on top and nothing sticks out of the block. Needs explicit UVs; rotated elements and
    faces buried in another box are left alone. The check is render_models.py --overlaps."""
    boxes = [e for e in elements if not e.get('rotation')]
    for _ in range(12):
        planes, moved = {}, False
        for element in boxes:
            for face in element['faces']:
                level = element['to' if face in OUTWARD else 'from'][AXIS[face]]
                planes.setdefault((face, round(level, 3)), []).append(element)
        for (face, level), members in planes.items():
            axis, out = AXIS[face], 0.02 if face in OUTWARD else -0.02
            across = [i for i in range(3) if i != axis]
            for i, one in enumerate(members):
                for two in members[i + 1:]:
                    low = [max(one['from'][k], two['from'][k]) for k in range(3)]
                    high = [min(one['to'][k], two['to'][k]) for k in range(3)]
                    if any(high[k] - low[k] < 0.01 for k in across):
                        continue
                    centre = [(low[k] + high[k]) / 2 for k in range(3)]
                    centre[axis] = level + out
                    if any(all(b['from'][k] < centre[k] < b['to'][k] for k in range(3)) for b in boxes) \
                            or _texel(one, face, centre) == _texel(two, face, centre):
                        continue
                    size = [(e['to'][across[0]] - e['from'][across[0]]) * (e['to'][across[1]] - e['from'][across[1]]) for e in (one, two)]
                    loser = one if size[0] >= size[1] else two
                    if loser['to'][axis] - loser['from'][axis] < 0.1:
                        loser = two if loser is one else one
                    end = 'to' if face in OUTWARD else 'from'
                    if abs(loser[end][axis] - level) < 0.001 and loser['to'][axis] - loser['from'][axis] >= 0.1:
                        loser[end][axis] = round(level - out, 3)
                        moved = True
        if not moved:
            return elements
    return elements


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

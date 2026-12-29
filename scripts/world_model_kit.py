"""Block-model geometry shared by the generators of the world group (fluids, life, settlers, environment, knowledge,
geology): boxes with a texture per face and explicit UVs, round and square open vessels, connected pipes.

Coordinates are block pixels: x east, y up, z south; a machine faces north. A box takes its texture as one key or as
a dict looked up by face name, then 'end' (up and down), then 'side', then 'all'. Unless `uv` says otherwise a face
shows the pixels under its own position (what vanilla would derive), so a texture lines up across neighbouring boxes.
"""
from trtr_gen import FACES, write

NORMALS = {'up': (0, 1, 0), 'down': (0, -1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0)}
FACING_ANY = {'north': {}, 'south': {'y': 180}, 'west': {'y': 270}, 'east': {'y': 90}, 'up': {'x': 270}, 'down': {'x': 90}}
FACING_FLAT = {name: FACING_ANY[name] for name in ['north', 'east', 'south', 'west']}
CUTOUT, TRANSLUCENT = 'minecraft:cutout', 'minecraft:translucent'


def position_uv(face, a, b):
    uv = {'down': [a[0], 16 - b[2], b[0], 16 - a[2]], 'up': [a[0], a[2], b[0], b[2]],
          'north': [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], 'south': [a[0], 16 - b[1], b[0], 16 - a[1]],
          'west': [a[2], 16 - b[1], b[2], 16 - a[1]], 'east': [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]]}[face]
    for low, high in [(0, 2), (1, 3)]:  # boxes that stick out of the block borrow the nearest pixels
        shift = -min(uv[low], 0) - max(uv[high] - 16, 0)
        uv[low], uv[high] = uv[low] + shift, uv[high] + shift
    return uv


def pick(value, face):
    if not isinstance(value, dict):
        return value
    for key in (face, 'end' if face in ('up', 'down') else 'side', 'all'):
        if key in value:
            return value[key]
    return None


def cuboid(a, b, tex, uv=None, turn=None, skip=(), rotation=None, shade=True, clear=False):
    """uv and turn: per face (same lookup as tex). skip: faces left out. clear: see-through, hides nothing behind it."""
    faces = {}
    for face in FACES:
        key = pick(tex, face)
        if key is None or face in skip:
            continue
        faces[face] = {'uv': [round(v, 3) for v in pick(uv, face) or position_uv(face, a, b)], 'texture': '#' + key}
        if pick(turn, face):
            faces[face]['rotation'] = pick(turn, face)
    value = {'from': list(a), 'to': list(b), 'faces': faces}
    if rotation:
        axis, angle, origin = rotation[:3]
        value['rotation'] = {'origin': list(origin), 'axis': axis, 'angle': angle}
        if len(rotation) > 3:
            value['rotation']['rescale'] = True
    if not shade:
        value['shade'] = False
    if clear:
        value['clear'] = True
    return value


def plane(a, b, tex, uv=None, rotation=None, shade=True, faces=None):
    """A flat cut-out sheet seen from both sides: the axis in which a and b agree is its normal."""
    axis = next(i for i in range(3) if a[i] == b[i])
    both = faces or [('west', 'east'), ('down', 'up'), ('north', 'south')][axis]
    return cuboid(a, b, tex, uv=uv, rotation=rotation, shade=shade, clear=True, skip=[f for f in FACES if f not in both])


def flame(x, z, y0, y1, tex, width=8, u=(4, 12), v=(0, 16)):
    """Two crossed sheets of fire standing on (x, y0, z); not darkened by face direction."""
    half, uv = width / 2, {'all': [u[0], v[0], u[1], v[1]]}
    return [plane([x - half, y0, z], [x + half, y1, z], tex, uv=uv, rotation=('y', 45, [x, y0, z]), shade=False),
            plane([x, y0, z - half], [x, y1, z + half], tex, uv=uv, rotation=('y', 45, [x, y0, z]), shade=False)]


# ---- vessels

def wall(outer, inner, top='top', bottom='bottom'):
    """Texture lookup of one wall of a vessel: `inward` faces get the inner texture."""
    return lambda *inward: {**{f: outer for f in ['north', 'south', 'east', 'west']}, **{f: inner for f in inward},
                            'up': top, 'down': bottom}


def ring(x0, z0, x1, z1, y0, y1, thick, side='side', inner='inner', top='top', bottom='bottom'):
    """Four walls round a rectangular hole."""
    tex = wall(side, inner, top, bottom)
    return [cuboid([x0, y0, z0], [x1, y1, z0 + thick], tex('south')), cuboid([x0, y0, z1 - thick], [x1, y1, z1], tex('north')),
            cuboid([x0, y0, z0 + thick], [x0 + thick, y1, z1 - thick], tex('east')),
            cuboid([x1 - thick, y0, z0 + thick], [x1, y1, z1 - thick], tex('west'))]


def round_ring(x0, x1, y0, y1, thick=2, cut=3, side='side', inner='inner', top='top', bottom='bottom', z0=None):
    """A round tube: four walls and four corner posts one pixel in, so the plan is an octagon."""
    size, z0 = x1 - x0, x0 if z0 is None else z0
    z1, tex = z0 + size, wall(side, inner, top, bottom)
    walls = [cuboid([x0 + cut, y0, z0], [x1 - cut, y1, z0 + thick], tex('south')),
             cuboid([x0 + cut, y0, z1 - thick], [x1 - cut, y1, z1], tex('north')),
             cuboid([x0, y0, z0 + cut], [x0 + thick, y1, z1 - cut], tex('east')),
             cuboid([x1 - thick, y0, z0 + cut], [x1, y1, z1 - cut], tex('west'))]
    return walls + [cuboid([x, y0, z], [x + cut - 1, y1, z + cut - 1], tex(*inward)) for x, z, inward in [
        (x0 + 1, z0 + 1, ('south', 'east')), (x1 - cut, z0 + 1, ('south', 'west')),
        (x0 + 1, z1 - cut, ('north', 'east')), (x1 - cut, z1 - cut, ('north', 'west'))]]


def round_solid(x0, x1, y0, y1, tex, cut=3, z0=None, uv=None):
    """A solid drum with the same outline as round_ring."""
    size, z0 = x1 - x0, x0 if z0 is None else z0
    z1 = z0 + size
    if cut <= 1:
        bands = [(0, 1, 1)] if cut else []
    else:
        bands = [(0, 1, cut), (1, cut, 1)]
    boxes = [cuboid([x0, y0, z0 + cut], [x1, y1, z1 - cut], tex, uv=uv)]
    for low, high, inset in bands:
        boxes.append(cuboid([x0 + inset, y0, z0 + low], [x1 - inset, y1, z0 + high], tex, uv=uv))
        boxes.append(cuboid([x0 + inset, y0, z1 - high], [x1 - inset, y1, z1 - low], tex, uv=uv))
    return boxes


# ---- output

def tidy(elements):
    """Drop faces that lie against another solid box, and let the game drop faces that touch a neighbouring cube."""
    solid = [(e['from'], e['to']) for e in elements if 'rotation' not in e and not e.get('clear')]
    for e in elements:
        a, b = e['from'], e['to']
        for face in list(e['faces']) if 'rotation' not in e else []:
            axis = next(i for i in range(3) if NORMALS[face][i])
            out = sum(NORMALS[face])
            level = b[axis] if out > 0 else a[axis]
            u, v = [i for i in range(3) if i != axis]
            if e.get('clear') or a[u] == b[u] or a[v] == b[v]:
                pass
            else:
                cells = [(p, q) for p in steps(a[u], b[u]) for q in steps(a[v], b[v])]
                if all(any(lo[u] <= p <= hi[u] and lo[v] <= q <= hi[v] and lo[axis] <= level + out * 0.05 <= hi[axis]
                           for lo, hi in solid) for p, q in cells):
                    del e['faces'][face]
                    continue
            if level == (16 if out > 0 else 0):
                e['faces'][face]['cullface'] = face
    kept = [e for e in elements if e['faces']]
    for e in kept:
        e.pop('clear', None)
    return kept


def steps(low, high):
    count = max(1, round((high - low) * 2))
    return [low + (i + 0.5) * (high - low) / count for i in range(count)]


def block_model(name, elements, textures, particle=None, render_type=None, extra=None):
    """textures: variable -> texture name (trtr:block/ is implied)."""
    named = {key: value if ':' in value else f'trtr:block/{value}' for key, value in textures.items()}
    named['particle'] = particle and (particle if ':' in particle else f'trtr:block/{particle}') or named.get('side') \
        or next(iter(named.values()))
    value = {'parent': 'minecraft:block/block', 'textures': named, 'elements': tidy(elements)}
    unknown = {info['texture'][1:] for e in value['elements'] for info in e['faces'].values()} - set(named)
    if unknown:
        raise KeyError(f'{name}: no texture for {sorted(unknown)}')
    shown = {info['texture'][1:] for e in value['elements'] for info in e['faces'].values()} | {'particle'}
    value['textures'] = {key: texture for key, texture in named.items() if key in shown}
    if render_type:
        value['render_type'] = render_type
    write(f'assets/trtr/models/block/{name}.json', {**value, **(extra or {})})


def variants(name, table):
    """table: 'prop=value,...' -> (model name, rotation dict)."""
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        key: {'model': f'trtr:block/{model}', **turn} for key, (model, turn) in table.items()}})


def one_state(name, model=None):
    variants(name, {'': (model or name, {})})


def facing_state(name, model=None, facings=None):
    variants(name, {f'facing={facing}': (model or name, turn) for facing, turn in (facings or FACING_FLAT).items()})


def multipart(name, parts):
    """parts: (model name, rotation dict, when or None)."""
    write(f'assets/trtr/blockstates/{name}.json', {'multipart': [
        {**({'when': when} if when else {}), 'apply': {'model': f'trtr:block/{model}', **turn}} for model, turn, when in parts]})


# Item display for things much smaller or lower than a block: larger in the slot and in the hand.
def display(scale, lift=0.0, spin=225):
    s = [round(scale * 0.625, 3)] * 3
    return {'display': {
        'gui': {'rotation': [30, spin, 0], 'translation': [0, lift, 0], 'scale': s},
        'ground': {'translation': [0, 3, 0], 'scale': [round(0.25 * scale, 3)] * 3},
        'fixed': {'translation': [0, lift, 0], 'scale': [round(0.5 * scale, 3)] * 3},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [round(0.375 * scale, 3)] * 3},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, lift / 2, 0], 'scale': [round(0.4 * scale, 3)] * 3},
        'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, lift / 2, 0], 'scale': [round(0.4 * scale, 3)] * 3}}}


def block_item(name, model=None, shown=None):
    write(f'assets/trtr/models/item/{name}.json', {'parent': f'trtr:block/{model or name}', **(shown or {})})

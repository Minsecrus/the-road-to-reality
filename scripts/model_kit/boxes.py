"""Small builder for box models with explicit UVs (used by the electric and synthesis generators).

A model is a list of boxes. Three ways to texture a box:

* ``box(a, b, 'side')``              the texture is projected straight on, so a face shows the pixels that lie
                                     under its own coordinates (side rows count 16 - y);
* ``box(a, b, {'n': 'front', ...})`` one entry per face: n s e w u d, or '*' for the rest; an entry is a texture
                                     or ``(texture, (u0, v0, u1, v1)[, rotation])``;
* ``bar(a, b, 'copper')``            a small part of one material, cut from a swatch texture block/part/<material>
                                     (layout: see SWATCH below), so every rod and bar is lit along its own edges.

Texture names: 'front' is block/<model base>_front, a name with a slash is block/<name>.
Boxes live in a layer: solid, cutout or translucent. A model with more than one layer is written as a
neoforge:composite whose children carry their own render_type, so glass is translucent and the rest stays solid.
"""
import json
from contextlib import contextmanager

from trtr_gen import ROOT, write

from .states import apply, facing_variants, settle, shrunk, texture_key, write_variants

NAMES = {'n': 'north', 's': 'south', 'e': 'east', 'w': 'west', 'u': 'up', 'd': 'down'}
LAYERS = ['solid', 'cutout', 'translucent']

# Swatch textures: bands 1-4 px thick, one tone per row (or column), constant along their length;
# (10, 10)-(16, 16) is a 6x6 bevelled cap.
SWATCH_ROW = {1: 0, 2: 1, 3: 3, 4: 6}
SWATCH_COLUMN = {1: 0, 2: 1, 3: 3, 4: 6}


def compact(value, indent=0, width=170):
    """JSON with everything that fits on a line kept on one line: a face per line instead of a number per line."""
    line = json.dumps(value, ensure_ascii=False)
    if len(line) + indent <= width or not isinstance(value, (dict, list)):
        return line
    pad = ' ' * (indent + 2)
    if isinstance(value, dict):
        rows = [f'{pad}{json.dumps(key)}: {compact(item, indent + 2, width)}' for key, item in value.items()]
        return '{\n' + ',\n'.join(rows) + '\n' + ' ' * indent + '}'
    return '[\n' + ',\n'.join(pad + compact(item, indent + 2, width) for item in value) + '\n' + ' ' * indent + ']'


def number(value):
    return int(value) if float(value).is_integer() else round(float(value), 3)


def face_size(face, a, b):
    dx, dy, dz = (b[i] - a[i] for i in range(3))
    return {'n': (dx, dy), 's': (dx, dy), 'e': (dz, dy), 'w': (dz, dy), 'u': (dx, dz), 'd': (dx, dz)}[face]


def projected(face, a, b):
    """The UV the game itself would derive from the box position."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    uv = {'n': (16 - x1, 16 - y1, 16 - x0, 16 - y0), 's': (x0, 16 - y1, x1, 16 - y0),
          'w': (z0, 16 - y1, z1, 16 - y0), 'e': (16 - z1, 16 - y1, 16 - z0, 16 - y0),
          'u': (x0, z0, x1, z1), 'd': (x0, 16 - z1, x1, 16 - z0)}[face]
    return tuple(min(16, max(0, value)) for value in uv)


def swatch(face, a, b):
    w, h = face_size(face, a, b)
    thin = min(w, h)
    if thin > 4.5:
        return 10, 10, 16, 16
    band = max(1, min(4, round(thin)))
    if w >= h:
        return 0, SWATCH_ROW[band], min(16, w), SWATCH_ROW[band] + band
    return SWATCH_COLUMN[band], 10, SWATCH_COLUMN[band] + band, 16


def boundary(face, a, b):
    """True when the face lies on the side of the block: it can be culled by the neighbour."""
    return {'n': a[2] <= 0, 's': b[2] >= 16, 'w': a[0] <= 0, 'e': b[0] >= 16, 'u': b[1] >= 16, 'd': a[1] <= 0}[face]


class Model:
    def __init__(self, name, base=None, particle='side'):
        self.name = name
        self.base = base or name
        self.particle = particle
        self.elements = {layer: [] for layer in LAYERS}
        self.textures = {layer: {} for layer in LAYERS}
        self.ghost_sheet = None  # see ghost()

    @contextmanager
    def ghost(self, faint=False):
        """Everything built inside the `with` is a see-through after-image of a moving part (states.ghosting)."""
        self.ghost_sheet = 'look/trace/' if faint else 'look/ghost/'
        try:
            yield self
        finally:
            self.ghost_sheet = None

    def path(self, texture):
        return f'trtr:block/{texture}' if '/' in texture else f'trtr:block/{self.base}_{texture}'

    def box(self, a, b, texture, skip='', only=None, rot=None, glow=0, shade=True, tint=None, layer='solid'):
        """rot = (axis, angle, origin); glow = 1-15 gives the faces their own light."""
        faces = {}
        if self.ghost_sheet:
            layer = 'translucent'
        for face in only or 'nsewud':
            if face in skip:
                continue
            spec = texture if isinstance(texture, (str, tuple)) else texture.get(face, texture.get('*'))
            if spec is None:
                continue
            uv, turn = None, 0
            if isinstance(spec, tuple):
                spec, uv, turn = spec if len(spec) == 3 else (*spec, 0)
            if spec.startswith('~'):
                spec, uv = 'part/' + spec[1:], swatch(face, a, b)
            uv = uv or projected(face, a, b)
            if self.ghost_sheet:
                spec = self.ghost_sheet + self.path(spec).removeprefix('trtr:block/')
            key = texture_key(spec)
            self.textures[layer][key] = self.path(spec)
            entry = {'uv': [number(value) for value in uv], 'texture': '#' + key}
            if turn:
                entry['rotation'] = turn
            if rot is None and boundary(face, a, b):
                entry['cullface'] = NAMES[face]
            if tint is not None:
                entry['tintindex'] = tint
            if glow:
                entry['neoforge_data'] = {'block_light': glow, 'sky_light': glow, 'ambient_occlusion': False}
            faces[NAMES[face]] = entry
        if self.ghost_sheet:
            a, b = shrunk(a, b, self.ghost_sheet)
        element = {'from': [number(value) for value in a], 'to': [number(value) for value in b]}
        if rot:
            axis, angle, origin = rot
            element['rotation'] = {'origin': [number(value) for value in origin], 'axis': axis, 'angle': angle}
        if not shade:
            element['shade'] = False
        element['faces'] = faces
        self.elements[layer].append(element)
        return self

    def bar(self, a, b, material, **options):
        return self.box(a, b, '~' + material, **options)

    def round(self, axis, a, b, cut, texture, **options):
        """A drum along `axis` in the box a-b: two crossed boxes with `cut` px taken off each corner."""
        across = [i for i in range(3) if i != 'xyz'.index(axis)]
        for shrunk in across:
            lo, hi = list(a), list(b)
            lo[shrunk] += cut
            hi[shrunk] -= cut
            self.box(lo, hi, texture, **options)
        if cut >= 2:
            lo, hi = list(a), list(b)
            for i in across:
                lo[i] += cut / 2
                hi[i] -= cut / 2
            self.box(lo, hi, texture, **options)
        return self

    def tank(self, a, b, wall, outside, inside, rim, floor=1):
        """Open box: four walls and a floor. `outside` is one texture or a face map, `inside` one texture."""
        (x0, y0, z0), (x1, y1, z1) = a, b
        outer = (lambda face: outside.get(face, outside.get('*'))) if isinstance(outside, dict) else (lambda face: outside)
        self.box((x0, y0, z0), (x1, y1, z0 + wall), {'n': outer('n'), 's': inside, 'e': outer('e'), 'w': outer('w'), 'u': rim, 'd': outer('d')})
        self.box((x0, y0, z1 - wall), (x1, y1, z1), {'s': outer('s'), 'n': inside, 'e': outer('e'), 'w': outer('w'), 'u': rim, 'd': outer('d')})
        self.box((x0, y0, z0 + wall), (x0 + wall, y1, z1 - wall), {'w': outer('w'), 'e': inside, 'u': rim, 'd': outer('d')})
        self.box((x1 - wall, y0, z0 + wall), (x1, y1, z1 - wall), {'e': outer('e'), 'w': inside, 'u': rim, 'd': outer('d')})
        self.box((x0 + wall, y0, z0 + wall), (x1 - wall, y0 + floor, z1 - wall), {'u': inside, 'd': outer('d')})
        return self

    def json(self):
        particle = self.path(self.particle)
        used = [layer for layer in LAYERS if self.elements[layer]]
        settle([element for layer in used for element in self.elements[layer]])
        head = {'parent': 'minecraft:block/block'}
        if len(used) == 1:
            layer = used[0]
            if layer != 'solid':
                head['render_type'] = 'minecraft:' + layer
            return {**head, 'textures': {**self.textures[layer], 'particle': particle}, 'elements': self.elements[layer]}
        return {**head, 'textures': {'particle': particle}, 'loader': 'neoforge:composite', 'children': {
            layer: {'render_type': 'minecraft:' + layer, 'textures': {**self.textures[layer], 'particle': particle},
                    'elements': self.elements[layer]} for layer in used}}

    def write(self):
        target = ROOT / f'assets/trtr/models/block/{self.name}.json'
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(compact(self.json()) + '\n', encoding='utf-8')
        return self


def block_states(name, models, facing=True):
    """models: 'property=value' -> model name ('' when facing is the only property)."""
    if facing:
        facing_variants(name, models)
    else:
        write_variants(name, {state: apply(model) for state, model in models.items()})


def held_model(name, model=None, front='north'):
    """Item model of a block. The slot shows the north and east faces; machines whose operator side is south turn round."""
    value = {'parent': f'trtr:block/{model or name}'}
    if front == 'south':
        value['display'] = {
            'gui': {'rotation': [30, 45, 0], 'translation': [0, 0, 0], 'scale': [0.625, 0.625, 0.625]},
            'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]}}
    write(f'assets/trtr/models/item/{name}.json', value)

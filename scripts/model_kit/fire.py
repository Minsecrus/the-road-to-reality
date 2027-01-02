"""Small geometry kit for the block models of the furnace, forge and ironworks generators.

Two ways to build a model, which can be mixed in one:

- `Model.box / rod / cyl / tube / wheel`: ordinary elements, for machines. Round parts are octagons made of
  boxes turned by 45 degrees.
- `Solid`: a 16x16x16 block of voxels that is filled and carved, then emitted as flat merged quads. For
  masonry with recessed mouths, open vessels and heaps: no hidden faces and nothing to flicker.

Texture names are paths under `trtr:block/`; 'trim:NAME' picks a 4x4 swatch of `fire/trim` for small parts, 'fit:NAME' a
4x4 picture of `fire/fittings` (a dial, a bolt head) that is always stretched over the whole face.
Base models face north: the front is the face at z = 0. UVs default to the vanilla projection, wrapped into range.
"""
from __future__ import annotations

import json

from trtr_gen import ROOT, write

from .states import apply, composite, facing_variants, ghosting, shrunk, texture_key, write_variants

SIDES = {'n': 'north', 's': 'south', 'e': 'east', 'w': 'west', 'u': 'up', 'd': 'down'}
AXES = {'x': 0, 'y': 1, 'z': 2}
FACE_OF = {(0, -1): 'w', (0, 1): 'e', (1, -1): 'd', (1, 1): 'u', (2, -1): 'n', (2, 1): 's'}
TAN = 0.41421356
SWATCHES = ('steel', 'cast', 'wrought', 'brass', 'copper', 'paint', 'oak', 'dark_oak',
            'black', 'ember', 'flame', 'glass', 'leather', 'lead', 'enamel', 'rope')
FITTINGS = ('gauge', 'tube_end', 'bolt', 'sight_glass', 'handwheel', 'pulley', 'slots', 'belt',
            'red_band', 'gland', 'grate', 'hinge', 'oil_cup', 'gate', 'rust', 'water')
GLOW = {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}


def compact(value, indent: int = 0, width: int = 220) -> str:
    """JSON with whatever fits on a line, and every element of a model, kept on one line."""
    line = json.dumps(value)
    if len(line) + indent <= width or not isinstance(value, (dict, list)) or 'from' in value:
        return line
    pad = ' ' * (indent + 2)
    rows = [pad + (json.dumps(key) + ': ' if isinstance(value, dict) else '') + compact(value[key] if isinstance(value, dict) else key, indent + 2, width)
            for key in value]
    return '{['[isinstance(value, list)] + '\n' + ',\n'.join(rows) + '\n' + ' ' * indent + '}]'[isinstance(value, list)]


def tidy(value: float) -> float | int:
    value = round(value, 3)
    return int(value) if value == int(value) else value


def projected(a, b, face: str) -> list[float]:
    return {
        'd': [a[0], 16 - b[2], b[0], 16 - a[2]], 'u': [a[0], a[2], b[0], b[2]],
        'n': [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], 's': [a[0], 16 - b[1], b[0], 16 - a[1]],
        'w': [a[2], 16 - b[1], b[2], 16 - a[1]], 'e': [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]],
    }[face]


def wrapped(uv: list[float]) -> list[float]:
    """The same texels, moved by whole textures (or to the edge) so that everything lies within 0..16."""
    out = list(uv)
    for i in (0, 1):
        lo, hi = out[i], out[i + 2]
        size = min(16, hi - lo)
        lo = lo % 16 if hi - lo < 16 else 0
        if lo + size > 16:
            lo = 16 - size
        out[i], out[i + 2] = lo, lo + size
    return out


class Model:
    spinning = False  # set while the running variant of a machine is built: see wheel()

    def __init__(self, particle: str, render: str | None = None, parent: str = 'minecraft:block/block'):
        self.textures: dict[str, str] = {}
        self.render = render
        self.parent = parent
        self.elements: list[dict] = []
        self.ghosts: list[dict] = []  # after-images of moving parts, see ghost()
        self.ghost_textures: dict[str, str] = {}
        self.ghost_sheet: str | None = None
        self.textures['particle'] = particle if ':' in particle else f'trtr:block/{particle}'

    # ---- textures
    def var(self, name: str) -> str:
        path = 'fire/trim' if name.startswith('trim:') else 'fire/fittings' if name.startswith('fit:') else name
        if self.ghost_sheet:
            path = self.ghost_sheet + path
        full = path if ':' in path else f'trtr:block/{path}'
        key = texture_key(path)
        if self.textures.setdefault(key, full) != full:
            raise ValueError(f'two textures called {key}')
        return '#' + key

    def face(self, name: str, a, b, side: str, uv=None, turn: int = 0) -> dict:
        """Face JSON for a texture name; swatches take a corner of their own no larger than the face."""
        spec: dict = {'texture': self.var(name)}
        plain = projected(a, b, side)
        if uv is None and name.startswith('fit:'):  # a small picture: always all of it
            x, y = FITTINGS.index(name[4:]) % 4 * 4, FITTINGS.index(name[4:]) // 4 * 4
            uv = [x, y, x + 4, y + 4]
        elif uv is None and name.startswith('trim:'):
            index = SWATCHES.index(name[5:])
            x, y = index % 4 * 4, index // 4 * 4
            uv = [x, y, x + min(4, max(0.5, plain[2] - plain[0])), y + min(4, max(0.5, plain[3] - plain[1]))]
        elif uv is None:
            uv = wrapped(plain)
        if [round(v, 3) for v in uv] != [round(v, 3) for v in plain]:
            spec['uv'] = [tidy(v) for v in uv]
        if turn:
            spec['rotation'] = turn
        return spec

    # ---- elements
    def box(self, x0, y0, z0, x1, y1, z1, tex: str, hide: str = '', only: str = '', rot=None, glow: bool = False,
            flat: bool = False, **faces) -> 'Model':
        """A box. `faces`: n s e w u d -> texture, (texture, uv[, turn]) or None to leave the face out.
        rot: (axis, angle, (ox, oy, oz)). glow: full bright. flat: no directional shading."""
        a, b = (x0, y0, z0), (x1, y1, z1)
        built = {}
        for side in SIDES:
            if side in hide or (only and side not in only):
                continue
            spec = faces.get(side, tex)
            if spec is None:
                continue
            if isinstance(spec, str):
                spec = (spec,)
            face = self.face(spec[0], a, b, side, *spec[1:])
            axis, sign = next(key for key, value in FACE_OF.items() if value == side)
            if rot is None and (b if sign > 0 else a)[axis] == (16 if sign > 0 else 0):
                face['cullface'] = SIDES[side]
            built[SIDES[side]] = face
        if self.ghost_sheet:
            a, b = shrunk(a, b, self.ghost_sheet)
        element = {'from': [tidy(v) for v in a], 'to': [tidy(v) for v in b]}
        if rot:
            element['rotation'] = {'origin': [tidy(v) for v in rot[2]], 'axis': rot[0], 'angle': rot[1]}
        if flat or glow:
            element['shade'] = False
        if glow:
            element['neoforge_data'] = GLOW
        element['faces'] = built
        self.elements.append(element)
        return self

    def ghost(self, faint: bool = False):
        """with model.ghost(): ... builds after-images instead of solid parts."""
        return ghosting(self, faint)

    def _placed(self, axis: str, p, q, along) -> tuple:
        """Bounds of a box from its spans across (p, q: the two other axes in xyz order) and along the axis."""
        k = AXES[axis]
        spans = [p, q]
        spans.insert(k, along)
        return tuple(s[0] for s in spans) + tuple(s[1] for s in spans)

    def cyl(self, axis: str, c1: float, c2: float, r: float, a: float, b: float, tex: str, cap: str | None = None,
            ends: str = 'ab', fit: bool = False, glow: bool = False) -> 'Model':
        """Octagonal cylinder along `axis` from a to b, centred at (c1, c2) on the other two axes (xyz order).
        cap: texture of the ends; fit: stretch the whole cap texture over the end; ends: which ends to close."""
        s = r * TAN
        k = AXES[axis]
        others = [i for i in range(3) if i != k]
        lo, hi = FACE_OF[k, -1], FACE_OF[k, 1]
        origin = [0.0, 0.0, 0.0]
        origin[others[0]], origin[others[1]], origin[k] = c1, c2, (a + b) / 2
        cap = cap or tex
        for turned in (False, True):
            for wide in (False, True):
                inset = 0.02 * (2 * turned + wide)
                p = (c1 - r, c1 + r) if wide else (c1 - s, c1 + s)
                q = (c2 - s, c2 + s) if wide else (c2 - r, c2 + r)
                bounds = self._placed(axis, p, q, (a + inset, b - inset))
                seen = others[0] if wide else others[1]
                faces: dict = {side: None for side in SIDES}
                faces[FACE_OF[seen, -1]] = faces[FACE_OF[seen, 1]] = tex
                for end, name in ((lo, 'a'), (hi, 'b')):
                    if name not in ends:
                        continue
                    faces[end] = cap
                    if fit:
                        faces[end] = (cap, self._fitted(end, bounds, others, (c1, c2), r))
                self.box(*bounds, tex, rot=(axis, 45, tuple(origin)) if turned else None, glow=glow, **faces)
        return self

    @staticmethod
    def _fitted(side: str, bounds, others, centre, r) -> list[float]:
        a, b = list(bounds[:3]), list(bounds[3:])
        for i, c in zip(others, centre):
            a[i], b[i] = (a[i] - c + r) * 8 / r, (b[i] - c + r) * 8 / r
        return [min(16, max(0, v)) for v in projected(a, b, side)]

    def tube(self, axis: str, c1: float, c2: float, r: float, t: float, a: float, b: float, tex: str,
             inner: str | None = None, rim: str | None = None, ends: str = 'ab', glow: bool = False) -> 'Model':
        """Open octagonal ring of wall thickness t."""
        s = r * TAN
        k = AXES[axis]
        others = [i for i in range(3) if i != k]
        origin = [0.0, 0.0, 0.0]
        origin[others[0]], origin[others[1]], origin[k] = c1, c2, (a + b) / 2
        inner, rim = inner or tex, rim or tex
        for turned in (False, True):
            inset = 0.02 * turned
            for across, sign in ((1, -1), (1, 1), (0, -1), (0, 1)):
                centre = (c1, c2)[across]
                wall = (centre - r, centre - r + t) if sign < 0 else (centre + r - t, centre + r)
                half = s if across else s - (0 if t < s else 0)
                span = ((c1, c2)[1 - across] - half, (c1, c2)[1 - across] + half)
                p, q = (span, wall) if across else (wall, span)
                bounds = self._placed(axis, p, q, (a + inset, b - inset))
                faces: dict = {side: None for side in SIDES}
                faces[FACE_OF[others[across], sign]] = tex
                faces[FACE_OF[others[across], -sign]] = inner
                if 'a' in ends:
                    faces[FACE_OF[k, -1]] = rim
                if 'b' in ends:
                    faces[FACE_OF[k, 1]] = rim
                self.box(*bounds, tex, rot=(axis, 45, tuple(origin)) if turned else None, glow=glow, **faces)
        return self

    def spokes(self, axis: str, c1: float, c2: float, r: float, w: float, a: float, b: float, tex: str, n: int = 4) -> 'Model':
        """n = 4 or 8 arms of width w crossing at the centre."""
        k = AXES[axis]
        others = [i for i in range(3) if i != k]
        origin = [0.0, 0.0, 0.0]
        origin[others[0]], origin[others[1]], origin[k] = c1, c2, (a + b) / 2
        for i, (turned, first) in enumerate([(False, True), (False, False), (True, True), (True, False)][:n // 2]):
            inset = 0.02 * i
            p = (c1 - r, c1 + r) if first else (c1 - w / 2, c1 + w / 2)
            q = (c2 - w / 2, c2 + w / 2) if first else (c2 - r, c2 + r)
            self.box(*self._placed(axis, p, q, (a + inset, b - inset)), tex,
                     rot=(axis, 45, tuple(origin)) if turned else None)
        return self

    def wheel(self, axis: str, c1: float, c2: float, r: float, a: float, b: float, tex: str, rim: float = 1.5,
              hub: float = 1.5, arm: float = 1, n: int = 8, hub_tex: str | None = None) -> 'Model':
        """Rim, arms and hub; the arms sit in the middle of the width."""
        mid, half = (a + b) / 2, min(0.5, (b - a) / 3)
        self.tube(axis, c1, c2, r, rim, a, b, tex)
        if Model.spinning and n > 4:  # a turning wheel: the arms run together into a disc (`running`)
            self.cyl(axis, c1, c2, r - rim + 0.2, mid - half / 2, mid + half / 2, 'look/spin_arms', fit=True)
        else:
            self.spokes(axis, c1, c2, r - rim + 0.2, arm, mid - half, mid + half, tex, n)
        if hub:
            self.cyl(axis, c1, c2, hub, a - 0.25, b + 0.25, hub_tex or tex)
        return self

    def gear(self, axis: str, c1: float, c2: float, r: float, a: float, b: float, tex: str, tooth: float = 1.2) -> 'Model':
        """A toothed disc: a plain disc and eight teeth standing out by one pixel."""
        self.cyl(axis, c1, c2, r - 0.8, a, b, tex)
        if Model.spinning:  # the teeth run together into a pale ring
            with self.ghost():
                self.tube(axis, c1, c2, r + 0.4, 1.4, a, b, tex)
            return self
        return self.spokes(axis, c1, c2, r + 0.4, tooth, a + 0.1, b - 0.1, tex, 8)

    def flame(self, x: float, z: float, w: float, y0: float, y1: float, tex: str = 'fire/flame_sheet') -> 'Model':
        """Two crossed upright sheets of cut-out flame, full bright. The model needs render='cutout'."""
        for angle in (45, -45):
            self.box(x - w / 2, y0, z, x + w / 2, y1, z, tex, only='ns', rot=('y', angle, (x, y0, z)), glow=True,
                     n=(tex, [0, 0, 16, 16]), s=(tex, [0, 0, 16, 16]))
        return self

    def handwheel(self, axis: str, c1: float, c2: float, r: float, at: float, tex: str = 'trim:brass') -> 'Model':
        """A small wheel of one pixel's thickness: rim and four arms."""
        return self.wheel(axis, c1, c2, r, at, at + 0.75, tex, rim=0.75, hub=0.6, arm=0.6, n=4)

    def add(self, solid: 'Solid') -> 'Model':
        solid.emit(self)
        return self

    # ---- output
    def settle(self) -> None:
        """Where faces of two elements lie in one plane and would flicker, move the later one out by a hair
        (in, when it lies on the block's boundary)."""
        for _ in range(8):
            moved = False
            planes: dict[tuple, list] = {}
            for element in self.elements + self.ghosts:
                rotation = element.get('rotation')
                for name in element['faces']:
                    side = name[0]
                    axis, sign = next(key for key, value in FACE_OF.items() if value == side)
                    if rotation and rotation['axis'] != 'xyz'[axis]:
                        continue
                    a, b = element['from'], element['to']
                    level = (b if sign > 0 else a)[axis]
                    rect = [(a[i], b[i]) for i in range(3) if i != axis]
                    entries = planes.setdefault((side, round(level, 3)), [])
                    clash = any(all(min(h1, h2) - max(l1, l2) > 0.05 for (l1, h1), (l2, h2) in zip(rect, other)) for other in entries)
                    if clash and a[axis] != b[axis]:
                        step = -0.02 * sign if level in (0, 16) else 0.02 * sign
                        (b if sign > 0 else a)[axis] = tidy(level + step)
                        if level in (0, 16):
                            element['faces'][name].pop('cullface', None)
                        moved = True
                    else:
                        entries.append(rect)
            if not moved:
                return

    def json(self) -> dict:
        data: dict = {'parent': self.parent}
        if self.render:
            data['render_type'] = f'minecraft:{self.render}'
        data['textures'] = self.textures
        data['elements'] = self.elements
        return composite(data, self.ghosts, self.ghost_textures) if self.ghosts else data

    def write(self, name: str) -> None:
        """One element a line: these files are long, and nobody edits them by hand."""
        self.settle()
        if self.ghosts:
            (ROOT / f'assets/trtr/models/block/{name}.json').write_text(compact(self.json()) + '\n', encoding='utf-8')
            return
        head = {key: value for key, value in self.json().items() if key != 'elements'}
        lines = ',\n'.join('    ' + json.dumps(element) for element in self.elements)
        text = json.dumps(head, indent=2)[:-2] + ',\n  "elements": [\n' + lines + '\n  ]\n}\n'
        (ROOT / f'assets/trtr/models/block/{name}.json').write_text(text, encoding='utf-8')


class Solid:
    """Voxels of named materials. A material maps a side to a texture:

    n s e w u d  faces lying on the outside of the block; '*' any of them not named
    in           faces inside the block (recesses, rims below the top); in_n, in_u ... a particular direction
    glow         True: full-bright faces
    flat         True: no directional shading, for walls that shine themselves
    """

    def __init__(self, **materials: dict):
        self.materials = materials
        self.cells: dict[tuple[int, int, int], str] = {}

    def fill(self, x0, y0, z0, x1, y1, z1, material: str) -> 'Solid':
        for x in range(x0, x1):
            for y in range(y0, y1):
                for z in range(z0, z1):
                    self.cells[x, y, z] = material
        return self

    def carve(self, x0, y0, z0, x1, y1, z1) -> 'Solid':
        for x in range(x0, x1):
            for y in range(y0, y1):
                for z in range(z0, z1):
                    self.cells.pop((x, y, z), None)
        return self

    def line(self, x0, y0, z0, x1, y1, z1, material: str) -> 'Solid':
        """Turn the walls around a carved box (one voxel thick, only where still solid) into another material."""
        for x in range(x0 - 1, x1 + 1):
            for y in range(y0 - 1, y1 + 1):
                for z in range(z0 - 1, z1 + 1):
                    if (x, y, z) in self.cells:
                        self.cells[x, y, z] = material
        return self

    def front(self, c0, r0, c1, r1, depth: int, back: str | None = None, lining: str | None = None, start: int = 0) -> 'Solid':
        """Carve into the front, in the coordinates of the painted face: column c0..c1 from its left, row r0..r1
        from its top (end exclusive). back: material left at the bottom of the recess; lining: its walls."""
        bounds = (16 - c1, 16 - r1, start, 16 - c0, 16 - r0, depth)
        self.carve(*bounds)
        if lining:
            self.line(*bounds, lining)
        if back:
            self.fill(16 - c1, 16 - r1, depth, 16 - c0, 16 - r0, depth + 1, back)
        return self

    def mouth(self, spans: dict[tuple[int, int], tuple[int, int]], depth: int, back: str, lining: str) -> 'Solid':
        """A recess of any outline in the front. spans: rows (first, last) -> columns (first, last), inclusive."""
        boxes = [(16 - c1 - 1, 16 - r1 - 1, 0, 16 - c0, 16 - r0, depth) for (r0, r1), (c0, c1) in spans.items()]
        for bounds in boxes:
            self.carve(*bounds)
        for bounds in boxes:
            self.line(*bounds, lining)
        for x0, y0, _, x1, y1, _ in boxes:
            self.fill(x0, y0, depth, x1, y1, depth + 1, back)
        return self

    def well(self, spans: dict[tuple[int, int], tuple[int, int]], depth: int, floor: str, lining: str, height: int = 16) -> 'Solid':
        """A hole of any outline in the top. spans: rows of the painted top (row 0 at the north edge) -> columns, inclusive."""
        boxes = [(c0, height - depth, r0, c1 + 1, height, r1 + 1) for (r0, r1), (c0, c1) in spans.items()]
        for bounds in boxes:
            self.carve(*bounds)
        for bounds in boxes:
            self.line(*bounds, lining)
        for x0, _, z0, x1, _, z1 in boxes:
            self.fill(x0, height - depth - 1, z0, x1, height - depth, z1, floor)
        return self

    def disc(self, cx: float, cz: float, r: float) -> list[tuple[int, int, int, int]]:
        """Runs (x0, z0, x1, z1) covering a pixel disc, for round holes and heaps."""
        runs = []
        for z in range(16):
            xs = [x for x in range(16) if (x + 0.5 - cx) ** 2 + (z + 0.5 - cz) ** 2 <= r * r]
            if xs:
                runs.append((xs[0], z, xs[-1] + 1, z + 1))
        return runs

    def _texture(self, cell, axis: int, sign: int) -> tuple[str, bool, bool] | None:
        material = self.materials[self.cells[cell]]
        side = FACE_OF[axis, sign]
        outside = cell[axis] == (15 if sign > 0 else 0)
        if outside:
            name = material.get(side, material.get('*', material.get('in')))
        else:
            name = material.get('in_' + side, material.get('in', material.get('*', material.get(side))))
        return None if name is None else (name, bool(material.get('glow')), bool(material.get('flat')))

    def emit(self, model: Model) -> None:
        for (axis, sign), side in FACE_OF.items():
            p, q = [i for i in range(3) if i != axis]
            layers: dict[tuple, set] = {}
            for cell in self.cells:
                beside = list(cell)
                beside[axis] += sign
                if tuple(beside) in self.cells:
                    continue
                look = self._texture(cell, axis, sign)
                if look:
                    layers.setdefault((cell[axis], *look), set()).add((cell[p], cell[q]))
            for (level, name, glow, flat), cells in sorted(layers.items()):
                plane = level + (sign > 0)
                while cells:
                    p0, q0 = min(cells, key=lambda c: (c[1], c[0]))
                    p1 = p0
                    while (p1, q0) in cells:
                        p1 += 1
                    q1 = q0
                    while all((i, q1) in cells for i in range(p0, p1)):
                        q1 += 1
                    cells -= {(i, j) for i in range(p0, p1) for j in range(q0, q1)}
                    a, b = [0, 0, 0], [0, 0, 0]
                    a[axis] = b[axis] = plane
                    a[p], b[p], a[q], b[q] = p0, p1, q0, q1
                    model.box(*a, *b, name, only=side, glow=glow, flat=flat)


def masonry(front: str, side: str, top: str, inner: str, back: str | None = None, floor: str | None = None) -> dict[str, dict]:
    """The materials of a furnace block: wall, the lining of its recesses, and what is seen at their far end:
    the painted front itself, one step deeper ('back'), full bright when lit ('fire'), and the top's hole ('hole').
    floor: what lies on the floor of a recess, embers for instance."""
    wall = {'n': front, 'in_n': front, '*': side, 's': back or side, 'u': top, 'in_u': top, 'd': side, 'in': side}
    return {'wall': wall, 'lining': {**wall, 'in': inner, 'in_u': floor or inner, 'in_n': front}, 'back': {'in': inner, 'in_n': front},
            'fire': {'in': inner, 'in_n': front, 'glow': True}, 'hole': {'in': inner, 'in_u': top}}


# ---- blockstates

def facing_states(name: str, models: dict[str, str]) -> None:
    """models: the rest of the state key ('' or 'lit=true') -> model name. The models face north."""
    facing_variants(name, models)


def plain_states(name: str, models: dict[str, str]) -> None:
    write_variants(name, {key: apply(model) for key, model in models.items()})


# ---- item models that change with the stack

def item_looks(name: str, prop: str, looks: dict[float, str], parent: str = 'minecraft:item/generated', texture: str | None = None) -> None:
    """The model of `name`, plus overrides on the client item property `trtr:<prop>` (value -> sprite, ascending)."""
    base = {'parent': parent, 'textures': {'layer0': f'trtr:item/{texture or name}'}}
    for sprite in looks.values():
        write(f'assets/trtr/models/item/{sprite}.json', {'parent': parent, 'textures': {'layer0': f'trtr:item/{sprite}'}})
    base['overrides'] = [{'predicate': {f'trtr:{prop}': value}, 'model': f'trtr:item/{sprite}'} for value, sprite in sorted(looks.items())]
    write(f'assets/trtr/models/item/{name}.json', base)

"""Box-model builder for the machines of the power, dressing, mineworks and rockbreak generators.

A Shape collects elements and writes one block model. Every face gets explicit UVs at one texel per
1/16 block. Three kinds of texture reference are understood:

  'name'                a flat sheet, sampled at the face's own position (like vanilla's default UVs)
  Beam('oak', 'y')      sawn timber or bar stock with the grain along an axis. Long faces come from the
                        strip of <name>_beam that matches the beam's width (lit edge, face, shaded edge);
                        the two ends come from <name>_end. See paint_upgrade_mech_textures.py.
  Boards('name', 'y')   a flat sheet of boards whose grain should run along an axis
  Band('name', 'y')     a hoop, tyre or coil running around an axis: Beam strips laid along the rim
  Coil('name', 'y')     like Band, but a tiling sheet (rope) instead of strips
  At('name', u, v)      a fixed spot of a sheet: the face's top left corner is texel (u, v)

Round things are drawn as pixel circles (disc) so that a cap painted on a 16x16 sheet fits its outline
exactly, or as a ring of rotated segments (ring) when one must see through between the spokes.
"""
from trtr_gen import FACES, FACING_ROTATION, block_item_model, write

from .states import apply, composite, ghosting, settle, shrunk, texture_key, write_variants

AXES = 'xyz'
FACE_AXIS = {'down': 1, 'up': 1, 'north': 2, 'south': 2, 'west': 0, 'east': 0}
# First texel row and height of the strip used for a beam of a given width.
STRIPS = {1: 15, 2: 13, 3: 10, 4: 6, 6: 0}
# Top left texel of the end-grain square used for a beam of a given width.
ENDS = {1: (15, 0), 2: (13, 0), 3: (10, 0), 4: (6, 0), 6: (0, 0), 8: (0, 8), 7: (0, 8)}
# Pixel circles: diameter -> (half width, half height) of nested rectangles, widest first.
CIRCLES = {
    4: ((2, 1), (1, 2)),
    5: ((2.5, 1.5), (1.5, 2.5)),
    6: ((3, 2), (2, 3)),
    7: ((3.5, 1.5), (2.5, 2.5), (1.5, 3.5)),
    8: ((4, 2), (3, 3), (2, 4)),
    10: ((5, 2), (4, 4), (2, 5)),
    12: ((6, 2), (5, 4), (4, 5), (2, 6)),
    14: ((7, 3), (6, 5), (5, 6), (3, 7)),
    16: ((8, 3), (7, 5), (6, 6), (5, 7), (3, 8)),
}


class Beam:
    def __init__(self, name, axis, shift=0):
        self.name, self.axis, self.shift = name, AXES.index(axis), shift


class Boards:
    def __init__(self, name, axis, across=0):
        self.name, self.axis, self.across = name, AXES.index(axis), across


class Band:
    def __init__(self, name, around, shift=0):
        self.name, self.around, self.shift = name, AXES.index(around), shift


class Coil(Band):
    pass


class At:
    def __init__(self, name, u, v, w=None, h=None, turn=0):
        self.name, self.u, self.v, self.w, self.h, self.turn = name, u, v, w, h, turn


class Shift:
    """A flat sheet sampled at the face's own position plus an offset."""

    def __init__(self, name, du=0, dv=0):
        self.name, self.du, self.dv = name, du, dv


def number(value):
    value = round(value, 4)
    return int(value) if value == int(value) else value


def spans(face, a, b):
    """Horizontal and vertical extent of a face in texels, as vanilla lays it out."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {
        'down': (x0, x1, 16 - z1, 16 - z0), 'up': (x0, x1, z0, z1),
        'north': (16 - x1, 16 - x0, 16 - y1, 16 - y0), 'south': (x0, x1, 16 - y1, 16 - y0),
        'west': (z0, z1, 16 - y1, 16 - y0), 'east': (16 - z1, 16 - z0, 16 - y1, 16 - y0)}[face]


def vertical_axis(face):
    return 2 if face in ('up', 'down') else 1


def fit(lo, hi):
    """Move a range by whole tiles until it lies inside one. A hoop a hair wider than a block is squeezed."""
    if hi - lo > 16.5:
        raise ValueError(f'face of {hi - lo} texels does not fit a sheet')
    if hi - lo > 16:
        return 0, 16
    while lo < -0.0001:
        lo, hi = lo + 16, hi + 16
    while hi > 16.0001:
        if lo >= 16:
            lo, hi = lo - 16, hi - 16
        else:
            lo, hi = 16 - (hi - lo), 16
    return max(lo, 0), min(hi, 16)


def nearest(options, width):
    return min(options, key=lambda option: (abs(option - width), option))


class Shape:
    """One block model. The base orientation faces north unless the blockstate says otherwise."""

    def __init__(self, name, particle, cutout=False, translucent=False):
        self.name, self.particle = name, particle
        self.render_type = 'minecraft:translucent' if translucent else 'minecraft:cutout' if cutout else None
        self.elements, self.textures = [], {}
        self.ghosts, self.ghost_textures, self.ghost_sheet = [], {}, None  # after-images of moving parts, see ghost()

    # ---- faces
    def _reference(self, name):
        if self.ghost_sheet:
            name = self.ghost_sheet + name
        path = name if ':' in name else f'trtr:block/{name}'
        key = texture_key(path)
        self.textures[key] = path
        return '#' + key

    def _face(self, face, a, b, texture):
        u0, u1, v0, v1 = spans(face, a, b)
        width, height = u1 - u0, v1 - v0
        turn = 0
        if isinstance(texture, Band):
            grain = AXES[({0, 1, 2} - {FACE_AXIS[face], texture.around}).pop()] if FACE_AXIS[face] != texture.around else 'x'
            texture = Boards(texture.name, grain, texture.shift) if isinstance(texture, Coil) else Beam(texture.name, grain, texture.shift)
        if isinstance(texture, Beam):
            if FACE_AXIS[face] == texture.axis:
                name = texture.name + '_end'
                size = nearest(ENDS, max(width, height))
                u, v = ENDS[size]
                side = 8 if size >= 7 else size
                u += max(side - width, 0) / 2
                v += max(side - height, 0) / 2
                uv = [u, v, u + min(width, side), v + min(height, side)]
            else:
                name = texture.name + '_beam'
                upright = vertical_axis(face) == texture.axis
                thick = width if upright else height
                strip = nearest(STRIPS, thick)
                along = (v0, v1) if upright else (u0, u1)
                lo, hi = fit(along[0] + texture.shift, along[1] + texture.shift)
                top = STRIPS[strip]
                uv = [lo, top, hi, top + (min(strip, thick) if thick >= 1 else 1)]
                turn = 270 if upright else 0
        elif isinstance(texture, Boards):
            name = texture.name
            upright = vertical_axis(face) == texture.axis
            along, over = ((v0, v1), (u0, u1)) if upright else ((u0, u1), (v0, v1))
            (lo_u, hi_u), (lo_v, hi_v) = fit(*along), fit(over[0] + texture.across, over[1] + texture.across)
            uv, turn = [lo_u, lo_v, hi_u, hi_v], 270 if upright else 0
        elif isinstance(texture, At):
            name, turn = texture.name, texture.turn
            w, h = (width, height) if turn % 180 == 0 else (height, width)
            uv = [texture.u, texture.v, texture.u + (w if texture.w is None else texture.w),
                  texture.v + (h if texture.h is None else texture.h)]
        else:
            du, dv = (texture.du, texture.dv) if isinstance(texture, Shift) else (0, 0)
            name = texture.name if isinstance(texture, Shift) else texture
            (lo_u, hi_u), (lo_v, hi_v) = fit(u0 + du, u1 + du), fit(v0 + dv, v1 + dv)
            uv = [lo_u, lo_v, hi_u, hi_v]
        if min(uv) < -0.0001 or max(uv) > 16.0001:
            raise ValueError(f'{self.name}: uv {uv} of {face} leaves the sheet {name}')
        result = {'uv': [number(value) for value in uv], 'texture': self._reference(name)}
        if turn:
            result['rotation'] = turn
        return result

    def ghost(self, faint=False):
        """with m.ghost(): ... builds after-images instead of solid parts."""
        return ghosting(self, faint)

    # ---- solids
    def box(self, a, b, texture, faces=None, skip=(), rot=None, cull=(), glow=0, shade=True):
        """texture covers every face; faces overrides single ones (or groups: 'side', 'ends'); None or skip omits.
        rot is (axis, angle) about the block centre or (axis, angle, origin)."""
        for i in range(3):
            if not (-16 <= a[i] < b[i] + 0.0001 <= 32.0002):
                raise ValueError(f'{self.name}: bad box {a} {b}')
        chosen = {face: texture for face in FACES}
        for key, value in (faces or {}).items():
            for face in {'side': ('north', 'south', 'east', 'west'), 'ends': ('up', 'down')}.get(key, (key,)):
                chosen[face] = value
        result = {}
        for face in FACES:
            if face in skip or chosen[face] is None:
                continue
            axis = FACE_AXIS[face]
            if any(b[i] - a[i] < 0.001 for i in range(3) if i != axis):
                continue
            result[face] = self._face(face, a, b, chosen[face])
            if face in cull:
                result[face]['cullface'] = face
        if self.ghost_sheet:
            a, b = shrunk(a, b, self.ghost_sheet)
        element = {'from': [number(value) for value in a], 'to': [number(value) for value in b]}
        if rot and rot[1]:
            origin = rot[2] if len(rot) > 2 else (8, 8, 8)
            element['rotation'] = {'origin': [number(value) for value in origin], 'axis': rot[0], 'angle': rot[1]}
        if not shade:
            element['shade'] = False
        if glow:
            element['neoforge_data'] = {'block_light': glow, 'sky_light': glow, 'ambient_occlusion': False}
        element['faces'] = result
        self.elements.append(element)
        return self

    def beam(self, a, b, axis, wood='mech_oak', **options):
        """A beam along an axis; beams longer than a sheet are split."""
        index = AXES.index(axis)
        length = b[index] - a[index]
        if length <= 16:
            return self.box(a, b, Beam(wood, axis), **options)
        pieces = -(-length // 16)
        inner = options.pop('skip', ())
        low, high = {0: ('west', 'east'), 1: ('down', 'up'), 2: ('north', 'south')}[index]
        for i in range(int(pieces)):
            lo, hi = list(a), list(b)
            lo[index] = a[index] + length * i / pieces
            hi[index] = a[index] + length * (i + 1) / pieces
            skip = tuple(inner) + (() if i == 0 else (low,)) + (() if i == pieces - 1 else (high,))
            self.box(lo, hi, Beam(wood, axis), skip=skip, **options)
        return self

    # ---- round things
    @staticmethod
    def _place(axis, p, q, w):
        """Plane coordinates (p, q) and height w along the axis -> x, y, z."""
        return {'y': (p, w, q), 'z': (p, q, w), 'x': (w, q, p)}[axis]

    def disc(self, axis, centre, diameter, lo, hi, cap, rim, grow=0.0, caps=(True, True), rot=None, glow=0):
        """A pixel circle. cap paints the two flat faces (pass a pair for (low, high)), rim the edge."""
        low_cap, high_cap = cap if isinstance(cap, tuple) else (cap, cap)
        low, high = {'x': ('west', 'east'), 'y': ('down', 'up'), 'z': ('north', 'south')}[axis]
        rects = CIRCLES[diameter]
        previous = 0
        for index, (half, reach) in enumerate(rects):
            half, reach = half + grow, reach + grow
            strips = [(-reach, reach)] if index == 0 else [(-reach, -previous), (previous, reach)]
            for q0, q1 in strips:
                a = self._place(axis, centre[0] - half, centre[1] + q0, lo)
                b = self._place(axis, centre[0] + half, centre[1] + q1, hi)
                hidden = []
                if index:
                    # The face against the wider strip is never seen.
                    towards = {'y': ('south', 'north'), 'z': ('up', 'down'), 'x': ('up', 'down')}[axis]
                    hidden.append(towards[0] if q0 < 0 else towards[1])
                self.box(a, b, rim, faces={low: low_cap if caps[0] else None, high: high_cap if caps[1] else None},
                         skip=hidden, rot=rot, glow=glow)
            previous = reach
        return self

    @staticmethod
    def polar(side, angle):
        """Direction of a radial box in degrees: 0 along +p, 90 along +q."""
        return ((90, 0, 270, 180)[side] + angle) % 360

    def tube(self, axis, centre, outer, inner, lo, hi, cap, outside, inside, caps=(True, True)):
        """The wall of a round vessel: a pixel circle with a smaller one cut out."""
        low, high = {'x': ('west', 'east'), 'y': ('down', 'up'), 'z': ('north', 'south')}[axis]
        back, front, left, right = {'y': ('north', 'south', 'west', 'east'), 'z': ('down', 'up', 'west', 'east'),
                                    'x': ('down', 'up', 'north', 'south')}[axis]
        ends = {low: cap if caps[0] else None, high: cap if caps[1] else None}

        def half(circle, q):
            return max((width for width, reach in CIRCLES[circle] if q < reach), default=0)

        cuts = sorted({0, *(reach for circle in (outer, inner) for _, reach in CIRCLES[circle])})
        for near, far in zip(cuts, cuts[1:]):
            middle = (near + far) / 2
            wide, hole = half(outer, middle), half(inner, middle)
            if not wide:
                continue
            for q0, q1, towards in ([(-far, far, None)] if near == 0 else [(-far, -near, front), (near, far, back)]):
                away = back if towards == front else front
                if hole:
                    for p0, p1, facing_in in ((-wide, -hole, right), (hole, wide, left)):
                        faces = {**ends, facing_in: inside}
                        if towards:
                            faces[towards] = inside
                        self.box(self._place(axis, centre[0] + p0, centre[1] + q0, lo),
                                 self._place(axis, centre[0] + p1, centre[1] + q1, hi), outside, faces=faces)
                else:
                    self.box(self._place(axis, centre[0] - wide, centre[1] + q0, lo),
                             self._place(axis, centre[0] + wide, centre[1] + q1, hi), outside, faces={**ends, towards: inside, away: outside})
        return self

    def ring(self, axis, centre, inner, outer, lo, hi, wood, count=16, inset=0.06, skip=(), keep=None):
        """A felloe wheel rim built from rotated segments; every other one is a hair thinner so that the
        overlapping mitres do not fight."""
        width = 2 * outer * {8: 0.41421, 16: 0.19891}[count]
        turns = (0, 45) if count == 8 else (0, 45, 22.5, -22.5)
        for n, angle in enumerate(turns):
            trim = inset * (n if count == 8 else (0, 0, 1, 2)[n])
            for side in range(4):
                if keep and not keep(self.polar(side, angle)):
                    continue
                self._radial(axis, centre, -width / 2, width / 2, inner, outer, lo + trim, hi - trim, side, angle, wood,
                             along='t', skip=skip)
        return self

    def _radial(self, axis, centre, t0, t1, r0, r1, lo, hi, side, angle, wood, along='r', skip=(), texture=None):
        """A box in polar terms: tangential t0..t1, radial r0..r1, on one of four sides, then turned."""
        # Positive t runs clockwise on every side, so that one-sided shapes (sails) come out as a pinwheel.
        p, q = {0: ((t0, t1), (r0, r1)), 1: ((r0, r1), (-t1, -t0)), 2: ((-t1, -t0), (-r1, -r0)), 3: ((-r1, -r0), (t0, t1))}[side]
        a = self._place(axis, centre[0] + p[0], centre[1] + q[0], lo)
        b = self._place(axis, centre[0] + p[1], centre[1] + q[1], hi)
        radial_axis = {'y': 'xz', 'z': 'xy', 'x': 'zy'}[axis][1 if side % 2 == 0 else 0]
        tangent_axis = {'y': 'xz', 'z': 'xy', 'x': 'zy'}[axis][0 if side % 2 == 0 else 1]
        grain = {'r': radial_axis, 't': tangent_axis, 'w': axis}[along]
        origin = self._place(axis, centre[0], centre[1], (lo + hi) / 2)
        self.box(a, b, texture or Beam(wood, grain), rot=(axis, angle, origin) if angle else None, skip=skip)

    def rays(self, axis, centre, t0, t1, r0, r1, lo, hi, wood, count=8, along='r', texture=None, start=0, trim=0.0,
             skip=(), keep=None):
        """count boxes standing out from a centre at equal angles (4, 8 or 16)."""
        turns = {4: (0,), 8: (0, 45), 16: (0, 45, 22.5, -22.5)}[count]
        for n, angle in enumerate(turns):
            for side in range(4):
                if keep and not keep(self.polar(side, angle + start)):
                    continue
                self._radial(axis, centre, t0, t1, r0, r1, lo + trim * n, hi - trim * n, side, angle + start, wood, along=along,
                             texture=texture, skip=skip)
        return self

    def lobe(self, axis, centre, t0, t1, r0, r1, lo, hi, side, angle, wood, along='r'):
        """A single box standing out from the centre: the nose of a cam."""
        self._radial(axis, centre, t0, t1, r0, r1, lo, hi, side, angle, wood, along=along)
        return self

    def gear(self, axis, centre, diameter, lo, hi, cap, rim, wood, teeth=1.5):
        """A disc with eight cogs."""
        self.disc(axis, centre, diameter, lo, hi, cap, rim)
        radius = diameter / 2
        return self.rays(axis, centre, -1, 1, radius - 1, radius + teeth, lo + 0.25, hi - 0.25, wood)

    def log(self, axis, lo=0, hi=16, size=6, wood='mech_oak', centre=(8, 8), **options):
        """A round axle or post."""
        return self.disc(axis, centre, size, lo, hi, f'{wood}_round', Beam(wood, axis), **options)

    def hoop(self, axis, size, lo, hi, metal='mech_iron', grow=0.3, centre=(8, 8), hollow=False):
        """An iron band driven over a round part. hollow: round an open vessel, made of thin plates so that
        the inside stays empty."""
        if not hollow:
            return self.disc(axis, centre, size, lo, hi, f'{metal}_round', Band(metal, axis), grow=grow)
        rects = CIRCLES[size]
        previous = 0
        for index, (half, reach) in enumerate(rects):
            inner = rects[index + 1][0] if index + 1 < len(rects) else 0
            for q_sign in (1, -1):
                for p_sign in (1, -1):
                    for (p0, p1), (q0, q1) in (((half, half + grow), (previous + (grow if index else 0), reach)), ((inner, half + grow), (reach, reach + grow))):
                        p0, p1 = sorted((p_sign * p0, p_sign * p1))
                        q0, q1 = sorted((q_sign * q0, q_sign * q1))
                        self.box(self._place(axis, centre[0] + p0, centre[1] + q0, lo),
                                 self._place(axis, centre[0] + p1, centre[1] + q1, hi), Band(metal, axis))
            previous = reach
        return self

    # ---- output
    def model(self):
        particle = self.particle if ':' in self.particle else f'trtr:block/{self.particle}'
        result = {'parent': 'minecraft:block/block'}
        if self.render_type:
            result['render_type'] = self.render_type
        result['textures'] = {'particle': particle, **dict(sorted(self.textures.items()))}
        result['elements'] = settle(self.elements)
        return composite(result, self.ghosts, self.ghost_textures) if self.ghosts else result

    def save(self):
        write(f'assets/trtr/models/block/{self.name}.json', self.model())
        return self


# ---- blockstates

variant = apply  # (model, x=0, y=0)
states = write_variants  # (name, {key: variant})


def key(properties):
    return ','.join(f'{name}={str(value).lower()}' for name, value in sorted(properties.items()))


def facing_states(name, models=None, toward_player=False, prop='facing'):
    """Four turns of each model. models: extra properties (tuple of pairs) -> model name.
    toward_player: the property holds the way the player looked, and the model's north side faces back at them."""
    models = models or {(): name}
    turn = 180 if toward_player else 0
    states(name, {key({prop: facing, **dict(extra)}): variant(model, y=(rotation + turn) % 360)
                  for extra, model in models.items() for facing, rotation in FACING_ROTATION.items()})


def item_from_block(name, model=None, gui=None, scale=None, hand=None):
    """Block item. gui: (rotation, translation, scale) when the plain cube view does not suit the shape."""
    if gui is None and scale is None and hand is None:
        block_item_model(name, model)
        return
    display = {}
    if gui:
        rotation, translation, size = gui
        display['gui'] = {'rotation': list(rotation), 'translation': list(translation), 'scale': [size] * 3}
    if scale:
        display['ground'] = {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.25 * scale] * 3}
        display['fixed'] = {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5 * scale] * 3}
        display['thirdperson_righthand'] = {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375 * scale] * 3}
        display['firstperson_righthand'] = {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.4 * scale] * 3}
        display['firstperson_lefthand'] = {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.4 * scale] * 3}
    write(f'assets/trtr/models/item/{name}.json', {'parent': f'trtr:block/{model or name}', 'display': display})

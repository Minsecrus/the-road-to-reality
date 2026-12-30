#!/usr/bin/env python3
"""The one offline renderer and reference check for block and item models (no game client).

  python scripts/render_models.py                     a sheet per module (blocks from the registry dump of the last game test run)
  python scripts/render_models.py fluid power pipes   only these modules / named sheets
  python scripts/render_models.py -o out.png pump[facing=up,running=true] gui/pump item/crystals valve[open=true,north=true]
  python scripts/render_models.py --check             every model texture and block state model resolves
  python scripts/render_models.py --overlaps [module] faces of one model that would flicker (same plane, different texels)

Reads the block states, models and textures under src/main/resources and draws each block twice: from the front
left (north and east faces) and from the back right (south and west). Vanilla parents and textures come from the
moddev resources jar. Follows vanilla FaceBakery: face UVs with rotation, element rotation, then the block state's x
and y rotation; variants and multipart block states; NeoForge composite models (one child per render layer); cutout
and translucent layers; tinted faces (drawn in --tint, by default the colour of water, or copper for conductors).
A module sheet shows every block in its resting state and once more for each value of the properties that only
change its look (lit, running, fill, fitted ...). Sheets land in scripts/_texture_inspect/ (not committed).

This replaces the five renderers the art groups wrote for themselves (render_models.py, the old
render_models.py, render_models.py, render_models.py, render_models.py); docs/033.
"""
from __future__ import annotations

import argparse
import io
import json
import math
import re
import sys
import zipfile
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / 'src/main/resources'
OUT = ROOT / 'scripts/_texture_inspect'
JARS = sorted((ROOT / 'build/moddev/artifacts').glob('*client-extra*.jar'))
SIZE, SCALE = 208, 8.6
SHADE = {'up': 1.0, 'down': 0.5, 'north': 0.8, 'south': 0.8, 'east': 0.6, 'west': 0.6}
NORMAL = {'up': (0, 1, 0), 'down': (0, -1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0)}


def split(name: str) -> tuple[str, str]:
    return tuple(name.split(':', 1)) if ':' in name else ('minecraft', name)


@lru_cache(None)
def raw(path: str) -> bytes | None:
    local = RESOURCES / path
    if local.exists():
        return local.read_bytes()
    for jar in JARS:
        with zipfile.ZipFile(jar) as handle:
            try:
                return handle.read(path)
            except KeyError:
                pass
    return None


@lru_cache(None)
def model(name: str) -> dict:
    """The model with its parents folded in."""
    space, path = split(name)
    data = raw(f'assets/{space}/models/{path}.json')
    if data is None:
        raise FileNotFoundError(f'model {name}')
    value = json.loads(data)
    if value.get('loader') == 'neoforge:composite':  # one child per render layer: fold them into one list of elements
        elements = []
        for child in value['children'].values():
            if 'parent' in child:  # a child may be a model of its own (the pail of milk)
                child = {**model(child['parent']), **child}
            blend = child.get('render_type', '').endswith('translucent')
            for element in child.get('elements', []):
                faces = {face: {**info, 'texture': resolve(child.get('textures', {}), info['texture'])} for face, info in element['faces'].items()}
                elements.append({**element, 'faces': faces, 'blend': blend})
        value = {key: entry for key, entry in value.items() if key not in ('loader', 'children')} | {'elements': elements}
    parent = value.get('parent')
    if not parent or 'builtin/' in parent:
        return {**value, 'textures': value.get('textures', {})}
    base = model(parent)
    return {**base, **value, 'textures': {**base.get('textures', {}), **value.get('textures', {})}}


@lru_cache(None)
def texture(name: str) -> np.ndarray:
    space, path = split(name)
    data = raw(f'assets/{space}/textures/{path}.png')
    if data is None:
        raise FileNotFoundError(f'texture {name}')
    img = Image.open(io.BytesIO(data)).convert('RGBA')
    return np.asarray(img.crop((0, 0, img.width, img.width)), dtype=np.float32) / 255


def resolve(textures: dict, key: str) -> str:
    seen = set()
    while key.startswith('#'):
        if key in seen or key[1:] not in textures:
            raise KeyError(f'texture variable {key}')
        seen.add(key)
        key = textures[key[1:]]
    return key


# ---------------------------------------------------------------------------------------------- geometry

def corners(a, b):
    (w, d, n), (e, u, s) = a, b
    return {'down': [(w, d, s), (w, d, n), (e, d, n), (e, d, s)], 'up': [(w, u, n), (w, u, s), (e, u, s), (e, u, n)],
            'north': [(e, u, n), (e, d, n), (w, d, n), (w, u, n)], 'south': [(w, u, s), (w, d, s), (e, d, s), (e, u, s)],
            'west': [(w, u, n), (w, d, n), (w, d, s), (w, u, s)], 'east': [(e, u, s), (e, d, s), (e, d, n), (e, u, n)]}


def default_uv(face, a, b):
    return {'down': (a[0], 16 - b[2], b[0], 16 - a[2]), 'up': (a[0], a[2], b[0], b[2]),
            'north': (16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]), 'south': (a[0], 16 - b[1], b[0], 16 - a[1]),
            'west': (a[2], 16 - b[1], b[2], 16 - a[1]), 'east': (16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1])}[face]


def rotation(axis: str, degrees: float) -> np.ndarray:
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


def quads(value: dict, x: float = 0, y: float = 0):
    """Every face as (four corners, uv per corner, texture, normal, shaded, tint index or None, translucent)."""
    turn = rotation('y', -y) @ rotation('x', -x)
    for element in value.get('elements', []):
        a, b = element['from'], element['to']
        spin, origin, stretch = np.eye(3), np.zeros(3), np.ones(3)
        if 'rotation' in element:
            r = element['rotation']
            spin, origin = rotation(r['axis'], r['angle']), np.array(r['origin'], float)
            if r.get('rescale'):
                grow = 1 / math.cos(math.radians(abs(r['angle'])))
                stretch = np.array([1 if axis == r['axis'] else grow for axis in 'xyz'])
        for face, info in element['faces'].items():
            u0, v0, u1, v1 = info.get('uv') or default_uv(face, a, b)
            loop = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
            shift = info.get('rotation', 0) // 90
            points = np.array(corners(a, b)[face], float)
            points = ((spin @ (points - origin).T).T * stretch) + origin
            points = (turn @ (points - 8).T).T
            yield (points, [loop[(i + shift) % 4] for i in range(4)], resolve(value['textures'], info['texture']),
                   turn @ spin @ np.array(NORMAL[face], float), element.get('shade', True), info.get('tintindex'),
                   element.get('blend', value.get('render_type', '').endswith('translucent')))


TINT: list[float] | None = None  # --tint: one colour for every tinted face


def tint_of(name: str) -> np.ndarray:
    """What the colour handlers would give a tinted face: liquids the colour of water, conductors that of copper."""
    if TINT is not None:
        return np.array([*TINT, 1.0], np.float32)
    rgb = (0x3F, 0x76, 0xE4) if 'liquid' in name else (0xC8, 0x7D, 0x4A)
    return np.array([*(c / 255 for c in rgb), 1.0], np.float32)


def view(back: bool) -> np.ndarray:
    """World to screen: x right, y up, z towards the viewer. Front: the viewer stands to the north-east, above."""
    yaw = 180 + 35 if not back else 35
    return rotation('x', 28) @ rotation('y', yaw)


def draw(parts, back: bool, camera=None, scale=SCALE, lift=(0, 0), size=SIZE) -> Image.Image:
    camera = view(back) if camera is None else camera
    colour, depth = np.zeros((size, size, 4), np.float32), np.full((size, size), -1e9)
    late = []
    for value, x, y in parts:
        for points, uv, name, normal, shaded, tinted, blend in quads(value, x, y):
            if (camera @ normal)[2] <= 1e-6:
                continue
            best = max(NORMAL, key=lambda face: np.dot(NORMAL[face], normal))
            light = SHADE[best] if shaded else 1.0
            pixels = texture(name)
            if tinted is not None:
                pixels = pixels * tint_of(name)
            late.append((blend, (camera @ points.T).T, uv, pixels, light))
    late.sort(key=lambda entry: (entry[0], entry[1][:, 2].mean() if entry[0] else 0))
    for blend, points, uv, pixels, light in late:
        screen = (points[:, :2] + lift) * [scale, -scale] + size / 2
        p0, across, down = screen[0], screen[3] - screen[0], screen[1] - screen[0]
        det = across[0] * down[1] - across[1] * down[0]
        if abs(det) < 1e-6:
            continue
        low = np.clip(np.floor(screen.min(0)).astype(int), 0, size)
        high = np.clip(np.ceil(screen.max(0)).astype(int) + 1, 0, size)
        gx, gy = np.meshgrid(np.arange(low[0], high[0]) + 0.5, np.arange(low[1], high[1]) + 0.5)
        dx, dy = gx - p0[0], gy - p0[1]
        s, t = (dx * down[1] - dy * down[0]) / det, (dy * across[0] - dx * across[1]) / det
        inside = (s >= -1e-6) & (s < 1 + 1e-6) & (t >= -1e-6) & (t < 1 + 1e-6)
        z = points[0, 2] + s * (points[3, 2] - points[0, 2]) + t * (points[1, 2] - points[0, 2])
        corner = np.array(uv, float)
        at = corner[0] + s[..., None] * (corner[3] - corner[0]) + t[..., None] * (corner[1] - corner[0])
        n = pixels.shape[0]
        column = np.clip((at[..., 0] * n / 16).astype(int), 0, n - 1)
        row = np.clip((at[..., 1] * n / 16).astype(int), 0, n - 1)
        sample = pixels[row, column] * [light, light, light, 1]
        area = (slice(low[1], high[1]), slice(low[0], high[0]))
        shown = inside & (z > depth[area] + 1e-4)
        if blend:
            shown &= sample[..., 3] > 0.01
            alpha = sample[..., 3:4]
            base = colour[area]
            mixed = np.concatenate([sample[..., :3] * alpha + base[..., :3] * base[..., 3:4] * (1 - alpha),
                                    alpha + base[..., 3:4] * (1 - alpha)], -1)
            mixed[..., :3] /= np.maximum(mixed[..., 3:4], 1e-6)
            colour[area] = np.where(shown[..., None], mixed, base)
        else:
            shown &= sample[..., 3] > 0.1
            colour[area] = np.where(shown[..., None], np.concatenate([sample[..., :3], np.ones_like(sample[..., :1])], -1), colour[area])
            depth[area] = np.where(shown, z, depth[area])
    return Image.fromarray((np.clip(colour, 0, 1) * 255).astype(np.uint8), 'RGBA')


# ---------------------------------------------------------------------------------------------- block states

def holds(when: dict | None, state: dict) -> bool:
    if not when:
        return True
    if 'OR' in when:
        return any(holds(term, state) for term in when['OR'])
    if 'AND' in when:
        return all(holds(term, state) for term in when['AND'])
    return all(state.get(key, 'false') in str(value).lower().split('|') for key, value in when.items())


def first(apply):
    return apply[0] if isinstance(apply, list) else apply


def parts_of(name: str, state: dict):
    if name.startswith('item/'):
        return [(model('trtr:' + name), 0, 0)]
    value = json.loads(raw(f'assets/trtr/blockstates/{name}.json') or b'null')
    if value is None:
        raise FileNotFoundError(f'block state {name}')
    chosen = []
    if 'variants' in value:
        for key, apply in value['variants'].items():
            wanted = dict(pair.split('=') for pair in key.split(',') if pair)
            if all(state.get(prop, setting) == setting for prop, setting in wanted.items()):
                chosen = [first(apply)]
                break
    else:
        chosen = [first(part['apply']) for part in value['multipart'] if holds(part.get('when'), state)]
    return [(model(entry['model']), entry.get('x', 0), entry.get('y', 0)) for entry in chosen]


def parse(spec: str) -> tuple[str, dict]:
    match = re.fullmatch(r'([^\[]+)(?:\[(.*)\])?', spec)
    return match[1], dict(pair.split('=') for pair in (match[2] or '').split(',') if pair)


def slot(name: str) -> Image.Image:
    """A block item the way the inventory draws it: the slot is 16 units wide."""
    value = model('trtr:item/' + name)
    shown = value.get('display', {}).get('gui', {'rotation': [30, 225, 0], 'scale': [0.625] * 3})
    rx, ry, _ = shown.get('rotation', [0, 0, 0])
    camera = rotation('x', rx) @ rotation('y', ry) * shown.get('scale', [1, 1, 1])[0]
    img = Image.new('RGBA', (SIZE * 2, SIZE))
    img.paste(draw([(value, 0, 0)], False, camera, SIZE / 16, tuple(shown.get('translation', [0, 0, 0])[:2])), (SIZE // 2, 0))
    ImageDraw.Draw(img).rectangle((SIZE // 2, 0, SIZE // 2 + SIZE - 1, SIZE - 1), outline=(60, 66, 74, 255))
    return img


def tile(spec: str) -> Image.Image:
    name, state = parse(spec)
    if name.startswith('gui/'):
        return slot(name[4:])
    parts = parts_of(name, state)
    if name.startswith('item/') and 'elements' not in parts[0][0]:
        img = Image.new('RGBA', (SIZE * 2, SIZE))
        for layer in ('layer0', 'layer1'):
            if layer in parts[0][0]['textures']:
                art = Image.fromarray((texture(parts[0][0]['textures'][layer]) * 255).astype(np.uint8), 'RGBA')
                art = art.resize((SIZE - 48, SIZE - 48), Image.Resampling.NEAREST)
                img.alpha_composite(art, (SIZE // 2 + 24, 24))
        return img
    img = Image.new('RGBA', (SIZE * 2, SIZE))
    img.paste(draw(parts, False), (0, 0))
    img.paste(draw(parts, True), (SIZE, 0))
    return img


def sheet(specs: list[str], target: Path, cols: int = 4) -> None:
    pad, label = 8, 16
    rows = (len(specs) + cols - 1) // cols
    page = Image.new('RGBA', (cols * (SIZE * 2 + pad) + pad, rows * (SIZE + label + pad) + pad), (112, 122, 134, 255))
    pen = ImageDraw.Draw(page)
    try:
        font = ImageFont.truetype(r'C:\Windows\Fonts\consola.ttf', 12)
    except OSError:
        font = ImageFont.load_default()
    for i, spec in enumerate(specs):
        x, y = pad + i % cols * (SIZE * 2 + pad), pad + i // cols * (SIZE + label + pad)
        pen.rectangle((x, y, x + SIZE * 2 - 1, y + SIZE - 1), fill=(134, 146, 158, 255))
        page.alpha_composite(tile(spec), (x, y))
        pen.text((x + 2, y + SIZE + 1), spec, fill=(20, 22, 26, 255), font=font)
    target.parent.mkdir(parents=True, exist_ok=True)
    page.save(target)
    print(target)


# ---------------------------------------------------------------------------------------------- check

def check() -> int:
    """Every model texture resolves to a PNG or a defined variable; every referenced model exists."""
    problems, used, wanted, mine = [], set(), set(), set()
    base = RESOURCES / 'assets/trtr'
    for path in sorted((base / 'models').rglob('*.json')):
        name = 'trtr:' + path.relative_to(base / 'models').with_suffix('').as_posix()
        try:
            value = model(name)
        except FileNotFoundError as error:
            problems.append(f'{name}: missing {error}')
            continue
        wanted.add(json.loads(path.read_text(encoding='utf-8')).get('parent'))
        mine.add(name)
        keys = list(value['textures'].values())
        keys += [info['texture'] for element in value.get('elements', []) for info in element['faces'].values()]
        for key in keys:
            try:
                found = resolve(value['textures'], key)
                texture(found)
                used.add(found)
            except (KeyError, FileNotFoundError) as error:
                problems.append(f'{name}: {error}')
        for element in value.get('elements', []):
            for face, info in element['faces'].items():
                if any(not 0 <= v <= 16 for v in info.get('uv') or default_uv(face, element['from'], element['to'])):
                    problems.append(f'{name}: {face} uv outside the texture')
    for path in sorted((base / 'blockstates').glob('*.json')):
        value = json.loads(path.read_text(encoding='utf-8'))
        applied = [part['apply'] for part in value['multipart']] if 'multipart' in value else value['variants'].values()
        for apply in applied:
            for entry in apply if isinstance(apply, list) else [apply]:
                wanted.add(entry['model'])
                try:
                    model(entry['model'])
                except FileNotFoundError as error:
                    problems.append(f'block state {path.stem}: missing {error}')
    for name in sorted(mine - wanted):
        if name.startswith('trtr:block/'):
            print(f'note: no block state or model uses {name}')
    for path in sorted((base / 'textures/block').glob('*.png')):
        if f'trtr:block/{path.stem}' not in used:
            print(f'note: no model uses block/{path.stem}')
    problems = list(dict.fromkeys(problems))
    print('\n'.join(problems) if problems else 'all references resolve')
    return 1 if problems else 0


# ---------------------------------------------------------------------------------------------- flicker

def overlaps(name: str) -> list[str]:
    """Faces of unrotated elements of one model that lie in one plane, look the same way and show different texels:
    they would flicker. Planes buried inside another box are ignored."""
    data = model(name)
    boxes = [e for e in data.get('elements', []) if not e.get('rotation')]
    solids = [(np.array(e['from'], float), np.array(e['to'], float)) for e in boxes]
    axis_of = {'down': 1, 'up': 1, 'north': 2, 'south': 2, 'west': 0, 'east': 0}
    planes: dict[tuple, list] = {}
    for index, element in enumerate(boxes):
        a, b = solids[index]
        for face, detail in element['faces'].items():
            at = (b if face in ('up', 'south', 'east') else a)[axis_of[face]]
            planes.setdefault((face, round(float(at), 3)), []).append((index, detail))
    found = []
    for (face, at), members in planes.items():
        axis = axis_of[face]
        others = [i for i in range(3) if i != axis]
        outward = 0.02 if face in ('up', 'south', 'east') else -0.02
        for i in range(len(members)):
            for j in range(i + 1, len(members)):
                (m, first_face), (n, second_face) = members[i], members[j]
                low, high = np.maximum(solids[m][0], solids[n][0]), np.minimum(solids[m][1], solids[n][1])
                if any(high[k] - low[k] < 0.01 for k in others):
                    continue
                centre = (low + high) / 2
                centre[axis] = at + outward
                if any((centre > lo).all() and (centre < hi).all() for lo, hi in solids):
                    continue
                if texel_at(data, boxes[m], face, first_face, centre) != texel_at(data, boxes[n], face, second_face, centre):
                    found.append(f"{name}: {face} plane {at}, boxes {boxes[m]['from']}-{boxes[m]['to']} and "
                                 f"{boxes[n]['from']}-{boxes[n]['to']}")
    return found


def texel_at(data: dict, element: dict, face: str, detail: dict, point: np.ndarray) -> tuple:
    points = np.array(corners(element['from'], element['to'])[face], float)
    s_edge, t_edge = points[3] - points[0], points[1] - points[0]
    s, t = np.dot(point - points[0], s_edge) / np.dot(s_edge, s_edge), np.dot(point - points[0], t_edge) / np.dot(t_edge, t_edge)
    u0, v0, u1, v1 = detail.get('uv') or default_uv(face, element['from'], element['to'])
    loop = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
    shift = detail.get('rotation', 0) // 90
    values = [loop[(i + shift) % 4] for i in range(4)]
    u = values[0][0] + s * (values[3][0] - values[0][0]) + t * (values[1][0] - values[0][0])
    v = values[0][1] + s * (values[3][1] - values[0][1]) + t * (values[1][1] - values[0][1])
    return resolve(data['textures'], detail['texture']), round(u * 4), round(v * 4)


# ---------------------------------------------------------------------------------------------- sheets

DUMP = ROOT / 'run/m0-gametest/trtr-registry-dump.json'
# Properties that turn or place a block rather than change what it shows: one resting value is enough.
PLACED = {'facing': 'north', 'axis': 'y', 'waterlogged': 'false', 'north': 'false', 'south': 'false', 'east': 'false', 'west': 'false',
          'up': 'false', 'down': 'false', 'shape': 'north_south', 'liquid': 'water'}
SHEETS: dict[str, list[str]] = {  # sheets that show how connected blocks join
    'pipes': ['ceramic_pipe[north=true,south=true]', 'ceramic_pipe[north=true,east=true]', 'lead_pipe[north=true,up=true,west=true]',
              'cast_iron_pipe[east=true,west=true,up=true]', 'gas_pipe[east=true,down=true]', 'valve[north=true,south=true,open=false]',
              'valve[up=true,down=true,open=true]', 'redstone_valve[east=true,west=true,open=true]',
              'wooden_trough[north=true,south=true]', 'wooden_trough[north=true,east=true,down=true]', 'overhead_wire',
              'overhead_wire[north=true,south=true]', 'overhead_wire[east=true,up=true]', 'busbar[east=true,west=true]',
              'busbar[north=true,east=true,up=true]', 'item/overhead_wire'],
}


def resting(value: str, values: list[str]) -> str:
    return value if value in values else 'false' if 'false' in values else min(values, key=lambda v: (len(v), v))


def module_specs(module: str) -> list[str]:
    """Every block of a module at rest, then once for each other value of each property that changes its look."""
    if not DUMP.exists():
        raise SystemExit(f'{DUMP} is missing: run ./gradlew.bat runGameTestServer once (docs/032), or name blocks with -o')
    specs = []
    for block, info in sorted(json.loads(DUMP.read_text(encoding='utf-8'))['blocks'].items()):
        if info.get('module') != module:
            continue
        name, properties = block.split(':')[1], info.get('properties') or {}
        rest = {prop: resting(PLACED.get(prop, ''), values) for prop, values in properties.items()}
        show = lambda state: name + ('[' + ','.join(f'{k}={v}' for k, v in state.items()) + ']' if state else '')
        specs.append(show(rest))
        for prop, values in properties.items():
            if prop not in PLACED:
                specs += [show({**rest, prop: value}) for value in values if value != rest[prop]][:8]
    return specs


def modules() -> list[str]:
    return sorted({info.get('module') for info in json.loads(DUMP.read_text(encoding='utf-8'))['blocks'].values()}) if DUMP.exists() else []


def main() -> None:
    global TINT
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('names', nargs='*')
    parser.add_argument('-o', '--out')
    parser.add_argument('-c', '--cols', type=int, default=4)
    parser.add_argument('--check', action='store_true')
    parser.add_argument('--overlaps', action='store_true')
    parser.add_argument('--tint', help='RRGGBB for every tinted face')
    args = parser.parse_args()
    if args.tint:
        TINT = [int(args.tint[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    if args.check:
        sys.exit(check())
    if args.overlaps:
        found = []
        for module in args.names or modules():
            used = set()
            for spec in module_specs(module):
                name, state = parse(spec)
                used.update(json.dumps(part[0], sort_keys=True) for part in parts_of(name, state))
            names = sorted(path.stem for path in (RESOURCES / 'assets/trtr/models/block').glob('*.json')
                           if json.dumps(model('trtr:block/' + path.stem), sort_keys=True) in used)
            for name in names:
                found += overlaps('trtr:block/' + name)
        print('\n'.join(found) if found else 'no flickering faces')
        sys.exit(1 if found else 0)
    if args.out:
        sheet(args.names, Path(args.out), args.cols)
        return
    for name in args.names or [*modules(), *SHEETS]:
        sheet(SHEETS.get(name) or module_specs(name), OUT / f'models_{name}.png', args.cols)


if __name__ == '__main__':
    main()

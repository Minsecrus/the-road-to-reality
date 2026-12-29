#!/usr/bin/env python3
"""Offline preview and reference check of the block and item models (no game client needed).

    python scripts/render_models.py --check              every model and blockstate reference of the mod
    python scripts/render_models.py electric             preview sheets of one module group
    python scripts/render_models.py --zoom dynamo        one model, large, four views (-name: operator side south)
    python scripts/render_models.py --products           the product forms (ingot, powder, jar ...) in their colours

Sheets go to scripts/_texture_inspect/models_*.png. Each block is drawn twice in orthographic projection with
the light of the game (up 1, north/south 0.8, east/west 0.6, down 0.5): from the front left and the back right.
Texture alpha is honoured per layer: cutout below 0.1 is dropped, translucent faces are blended back to front.
"""
from __future__ import annotations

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
ASSETS = ROOT / 'src/main/resources/assets'
PREVIEW = ROOT / 'scripts/_texture_inspect'
VANILLA = ROOT / 'build/moddev/artifacts/neoforge-21.1.248-client-extra-aka-minecraft-resources.jar'

SHADE = {'up': 1.0, 'down': 0.5, 'north': 0.8, 'south': 0.8, 'west': 0.6, 'east': 0.6}


# ---- reading

@lru_cache(maxsize=None)
def vanilla() -> zipfile.ZipFile | None:
    return zipfile.ZipFile(VANILLA) if VANILLA.exists() else None


def split(name: str) -> tuple[str, str]:
    return tuple(name.split(':', 1)) if ':' in name else ('minecraft', name)


@lru_cache(maxsize=None)
def read(kind: str, name: str) -> dict | None:
    """kind: models or blockstates."""
    space, path = split(name)
    file = ASSETS / space / kind / f'{path}.json'
    if file.exists():
        return json.loads(file.read_text(encoding='utf-8'))
    jar = vanilla()
    if space == 'minecraft' and jar:
        try:
            return json.loads(jar.read(f'assets/minecraft/{kind}/{path}.json'))
        except KeyError:
            return None
    return None


@lru_cache(maxsize=None)
def texture(name: str) -> np.ndarray | None:
    space, path = split(name)
    file = ASSETS / space / 'textures' / f'{path}.png'
    if file.exists():
        return np.asarray(Image.open(file).convert('RGBA'), dtype=float) / 255
    jar = vanilla()
    if space == 'minecraft' and jar:
        try:
            with jar.open(f'assets/minecraft/textures/{path}.png') as stream:
                return np.asarray(Image.open(stream).convert('RGBA'), dtype=float) / 255
        except KeyError:
            return None
    return None


def resolve(model: dict) -> dict:
    """Merge the parents of a model: nearest elements, textures from the root down."""
    chain = [model]
    while 'parent' in chain[-1]:
        parent = read('models', chain[-1]['parent'])
        if parent is None:
            break
        chain.append(parent)
    merged = {'textures': {}, 'elements': None, 'children': None, 'display': {}, 'render_type': None}
    for entry in reversed(chain):
        merged['textures'].update(entry.get('textures', {}))
        merged['display'].update(entry.get('display', {}))
        for key in ('elements', 'children', 'render_type'):
            if entry.get(key) is not None:
                merged[key] = entry[key]
    return merged


def texture_of(textures: dict, reference: str) -> str | None:
    for _ in range(16):
        if not reference.startswith('#'):
            return reference
        if reference[1:] not in textures:
            return None
        reference = textures[reference[1:]]
    return None


# ---- geometry

def corners(face: str, a, b):
    """Top left, bottom left, bottom right, top right of a face as its texture sees it."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {
        'north': ((x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)),
        'south': ((x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)),
        'west': ((x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)),
        'east': ((x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)),
        'up': ((x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)),
        'down': ((x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)),
    }[face]


def default_uv(face: str, a, b):
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {'north': (16 - x1, 16 - y1, 16 - x0, 16 - y0), 'south': (x0, 16 - y1, x1, 16 - y0),
            'west': (z0, 16 - y1, z1, 16 - y0), 'east': (16 - z1, 16 - y1, 16 - z0, 16 - y0),
            'up': (x0, z0, x1, z1), 'down': (x0, 16 - z1, x1, 16 - z0)}[face]


def turn(points: np.ndarray, axis: str, degrees: float) -> np.ndarray:
    t = math.radians(degrees)
    c, s = math.cos(t), math.sin(t)
    m = {'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]
    return points @ np.array(m).T


def quads(model: dict, tints: dict[int, int] | None = None) -> list[dict]:
    """Every face of a resolved model as four points, texture coordinates and light."""
    out = []
    parts = [(model['render_type'], model['textures'], model['elements'] or [])]
    if model['children']:
        parts = []
        for child in model['children'].values():
            child = resolve(child)
            parts.append((child['render_type'], child['textures'], child['elements'] or []))
    for render_type, textures, elements in parts:
        for element in elements:
            a, b = element['from'], element['to']
            for face, data in element['faces'].items():
                points = np.array(corners(face, a, b), dtype=float)
                spin = element.get('rotation')
                if spin and spin['angle']:
                    origin = np.array(spin['origin'], dtype=float)
                    points = turn(points - origin, spin['axis'], spin['angle']) + origin
                u0, v0, u1, v1 = data.get('uv') or default_uv(face, a, b)
                uv = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
                shift = data.get('rotation', 0) // 90
                uv = uv[shift:] + uv[:shift]
                name = texture_of(textures, data['texture'])
                image = texture(name) if name else None
                if image is None:
                    image = np.array([[[1, 0, 1, 1], [0, 0, 0, 1]], [[0, 0, 0, 1], [1, 0, 1, 1]]], dtype=float)
                glow = data.get('neoforge_data', {}).get('block_light', 0) / 15
                light = 1.0 if element.get('shade') is False else SHADE[face]
                color = (tints or {}).get(data.get('tintindex', -1))
                out.append({'points': points, 'uv': np.array(uv, dtype=float), 'image': image, 'light': light + (1 - light) * glow,
                            'layer': (render_type or 'minecraft:solid').split(':')[-1], 'tint': color})
    return out


def draw(faces: list[dict], yaw: float, pitch: float = 30, size: int = 220, span: float = 27.5) -> Image.Image:
    """Orthographic view; the block turns by yaw, then tilts by pitch (the game's inventory view is 225, 30)."""
    color = np.zeros((size, size, 3)) + np.array([0.36, 0.37, 0.40])
    depth = np.full((size, size), -1e9)
    scale = size / span
    prepared = []
    for face in faces:
        p = turn(turn(face['points'] - 8, 'y', yaw), 'x', pitch)
        screen = np.stack([size / 2 + p[:, 0] * scale, size / 2 - p[:, 1] * scale], axis=1)
        normal = np.cross(p[1] - p[0], p[3] - p[0])
        if normal[2] <= 1e-6:
            continue
        prepared.append((face, screen, p[:, 2]))
    solid = [entry for entry in prepared if entry[0]['layer'] != 'translucent']
    glass = sorted((entry for entry in prepared if entry[0]['layer'] == 'translucent'), key=lambda entry: entry[2].mean())
    for face, screen, z in solid + glass:
        origin, down, right = screen[0], screen[1] - screen[0], screen[3] - screen[0]
        det = right[0] * down[1] - right[1] * down[0]
        if abs(det) < 1e-6:
            continue
        x0, y0 = np.maximum(np.floor(screen.min(axis=0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(screen.max(axis=0)).astype(int) + 1, size)
        if x0 >= x1 or y0 >= y1:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5 - origin[0], np.arange(y0, y1) + 0.5 - origin[1])
        s = (gx * down[1] - gy * down[0]) / det
        t = (gy * right[0] - gx * right[1]) / det
        inside = (s >= 0) & (s < 1) & (t >= 0) & (t < 1)
        d = z[0] + s * (z[3] - z[0]) + t * (z[1] - z[0])
        uv = face['uv']
        u = uv[0][0] + s * (uv[3][0] - uv[0][0]) + t * (uv[1][0] - uv[0][0])
        v = uv[0][1] + s * (uv[3][1] - uv[0][1]) + t * (uv[1][1] - uv[0][1])
        image = face['image']
        h, w = image.shape[0], image.shape[1]
        tx = np.clip((u * w / 16).astype(int), 0, w - 1)
        ty = np.clip((v * w / 16).astype(int), 0, min(h, w) - 1)
        texel = image[ty, tx]
        rgb, alpha = texel[..., :3] * face['light'], texel[..., 3]
        if face['tint'] is not None:
            rgb = rgb * np.array([(face['tint'] >> shift & 255) / 255 for shift in (16, 8, 0)])
        near = depth[y0:y1, x0:x1]
        if face['layer'] == 'translucent':
            hit = inside & (d > near) & (alpha > 0.004)
            mixed = color[y0:y1, x0:x1] * (1 - alpha[..., None]) + rgb * alpha[..., None]
            color[y0:y1, x0:x1][hit] = mixed[hit]
        else:
            hit = inside & (d > near + 1e-4) & ((alpha > 0.1) if face['layer'] != 'solid' else True)
            color[y0:y1, x0:x1][hit] = rgb[hit]
            near[hit] = d[hit]
    return Image.fromarray((np.clip(color, 0, 1) * 255).astype('uint8'), 'RGB')


def block(name: str, yaw: float, size: int = 220, pitch: float = 30, tints: dict[int, int] | None = None) -> Image.Image:
    model = read('models', f'trtr:block/{name}')
    if model is None:
        raise SystemExit(f'no model {name}')
    return draw(quads(resolve(model), tints), yaw, pitch, size)


def font(size: int = 12):
    try:
        return ImageFont.truetype(r'C:\Windows\Fonts\consola.ttf', size)
    except OSError:
        return ImageFont.load_default()


def sheet(cells: list[tuple[str, list[Image.Image]]], path: Path, columns: int) -> None:
    size = cells[0][1][0].size[0]
    per = len(cells[0][1])
    w, h, pad = size * per + 4, size + 18, 8
    rows = (len(cells) + columns - 1) // columns
    out = Image.new('RGB', (columns * (w + pad) + pad, rows * (h + pad) + pad), (30, 30, 32))
    pen = ImageDraw.Draw(out)
    for i, (label, images) in enumerate(cells):
        x, y = pad + i % columns * (w + pad), pad + i // columns * (h + pad)
        for j, image in enumerate(images):
            out.paste(image, (x + j * (size + 4), y))
        pen.text((x, y + size + 2), label, fill=(226, 220, 206), font=font())
    path.parent.mkdir(parents=True, exist_ok=True)
    out.save(path)
    print(path.relative_to(ROOT).as_posix())


# ---- groups: (model, operator side)

ELECTRIC = ['overhead_wire', 'busbar', 'knife_switch', 'knife_switch_open', 'fuse_box', 'fuse_box_blown', 'ammeter', 'voltmeter',
            'voltaic_pile', 'daniell_cell', 'lead_acid_battery', 'telegraph', 'incandescent_lamp', 'incandescent_lamp_dim',
            'incandescent_lamp_on', 'arc_lamp', 'arc_lamp_on', '-dynamo', '-electric_motor', '-water_turbine']
CELLS = ['copper_refining_cell', 'zinc_electrowinning_cell', 'water_electrolyser', 'diaphragm_cell', 'mercury_cell', 'plating_bath',
         'downs_cell', 'downs_cell_running', 'magnesium_cell', 'magnesium_cell_running', 'hall_heroult_cell',
         'hall_heroult_cell_running', 'resistance_furnace', 'resistance_furnace_running', 'arc_furnace', 'arc_furnace_running']
SYNTHESIS = ['-gas_producer', '-gas_producer_running', '-shift_converter', '-gas_scrubber', '-stoneware_scrubber', '-lead_scrubber',
             '-gas_compressor', '-ammonia_converter', '-ammonia_condenser', '-ammonia_burner', '-ammonia_burner_running',
             '-bayer_digester', '-rotary_kiln', '-rotary_kiln_running', '-lead_retort', '-thermite_pot', '-steel_ladle',
             '-steel_ladle_running', '-tube_furnace']
GROUPS = {'electric': ELECTRIC, 'cells': CELLS, 'synthesis': SYNTHESIS}
METAL_TINT = {0: 0xC87D4A}


def group(name: str) -> None:
    cells = []
    for entry in GROUPS[name]:
        model, front = entry.lstrip('-'), 45 if entry.startswith('-') else 225
        if read('models', f'trtr:block/{model}') is None:
            print('missing', model)
            continue
        cells.append((model, [block(model, front, tints=METAL_TINT), block(model, front + 180, tints=METAL_TINT)]))
    sheet(cells, PREVIEW / f'models_{name}.png', 4)


def zoom(names: list[str]) -> None:
    cells = []
    for name in names:
        name, front = name.lstrip('-'), 45 if name.startswith('-') else 225
        cells.append((name, [block(name, front, 400, tints=METAL_TINT), block(name, front - 45, 400, 12, tints=METAL_TINT),
                             block(name, front + 180, 400, tints=METAL_TINT), block(name, front + 20, 400, 65, tints=METAL_TINT)]))
    sheet(cells, PREVIEW / 'models_zoom.png', 1)


# ---- product forms: grey sprite x colour + untinted layer, as the item renderer stacks them

def tints() -> dict[str, int]:
    """colorTint of every substance, read from the Java sources."""
    found = {}
    for path in (ROOT / 'src/main/java/com/trtr/chem').glob('*Substances.java'):
        for name, color in re.findall(r'\("([a-z_]+)", "[^"]+", [^,]+, [^,]+, 0x([0-9a-f]{6})', path.read_text(encoding='utf-8')):
            found.setdefault(name, int(color, 16))
    return found


def visible(color: int) -> int:
    """ProductForm.visible: very dark substances are lifted so that their shape can still be seen."""
    top = max(color >> 16 & 255, color >> 8 & 255, color & 255)
    if top >= 0x58:
        return color
    return sum(min(255, round((color >> shift & 255) * 0x58 / max(1, top))) << shift for shift in (16, 8, 0))


def mixed(a: int, b: int, weight: float) -> int:
    return sum(round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * weight) << s for s in (16, 8, 0))


def flat(layers: list[str], color: int, scale: int = 5) -> Image.Image:
    out = Image.new('RGBA', (16, 16), (139, 139, 139, 255))  # the grey of an inventory slot
    for i, name in enumerate(layers):
        image = texture(f'trtr:item/{name}').copy()
        if i == 0:
            image[..., :3] *= np.array([(color >> shift & 255) / 255 for shift in (16, 8, 0)])
        out.alpha_composite(Image.fromarray((image * 255).astype('uint8'), 'RGBA'))
    return out.resize((16 * scale, 16 * scale), Image.Resampling.NEAREST).convert('RGB')


def products() -> None:
    t = tints()
    steel = 0xB8C6D8
    shown = [
        ('button', ['silver', 'gold', 'platinum', 'copper', 'zinc', 'nickel', 'lead', 'aluminum', 'magnesium', 'chromium']),
        ('ingot', ['aluminum', 'magnesium', 'zinc', 'copper', 'nickel', 'silver', 'gold', 'lead', 'iron', 'chromium', 'manganese',
                   'tungsten', 'vanadium', 'tin']),
        ('lump', [('ferrochrome', mixed(t['chromium'], t['iron'], 0.4)), ('ferromanganese', mixed(t['manganese'], t['iron'], 0.4)),
                  ('ferrotungsten', mixed(t['tungsten'], t['iron'], 0.4)), 'silicon', 'carbon', 'graphite']),
        ('powder', ['alumina', 'gibbsite', 'tungsten', 'tungsten_trioxide', 'chromia', 'hematite', 'pyrolusite', 'zinc_oxide', 'litharge',
                    'cuprous_oxide', 'sulfur', 'chromite', 'wolframite', 'calcium_hydroxide']),
        ('crystals', ['cryolite', 'fluorite', 'sodium_chloride', 'copper_sulfate', 'ferrous_sulfate', 'nickel_sulfate', 'zinc_sulfate',
                      'alum', 'sodium_hydroxide', 'cupric_chloride', 'silver_nitrate', 'chloroauric_acid']),
        ('jar', ['sodium', 'phosphorus']), ('flask', ['mercury']),
    ]
    cells = []
    for form, names in shown:
        for name in names:
            name, color = name if isinstance(name, tuple) else (name, t[name])
            cells.append((f'{form}: {name}'[:22], [flat([f'form/{form}', f'form/{form}_outline'], visible(color), 9)]))
    for label, color in (('18Cr-8Ni', mixed(steel, 0xE6F6FF, 0.8)), ('18W tool', mixed(steel, 0x4C5268, 0.8)), ('13Mn', mixed(steel, 0xB88F88, 0.8)),
                         ('5Ni', mixed(steel, 0xE0CF9C, 0.33)), ('plain', steel)):
        cells.append((f'steel: {label}', [flat(['alloy_steel_ingot', 'alloy_steel_ingot_outline'], color, 9)]))
    for name in ('chromium', 'iron', 'manganese'):
        cells.append((f'regulus: {name}', [flat(['thermite_regulus', 'thermite_regulus_crust'], t[name], 9)]))
    sheet(cells, PREVIEW / 'product_forms.png', 10)


# ---- reference check

def check() -> int:
    """Strict: every texture a model names exists or is a #variable that resolves; every referenced model exists."""
    problems = []
    models = {}
    for path in (ASSETS / 'trtr/models').rglob('*.json'):
        name = 'trtr:' + path.relative_to(ASSETS / 'trtr/models').with_suffix('').as_posix()
        models[name] = json.loads(path.read_text(encoding='utf-8'))

    def look(name: str, model: dict, where: str) -> None:
        parent = model.get('parent')
        if parent and not split(parent)[1].startswith('builtin') and read('models', parent) is None:
            problems.append(f'{where}: parent {parent} does not exist')
        full = resolve(model)
        for key, value in model.get('textures', {}).items():
            if not value.startswith('#') and texture(value) is None:
                problems.append(f'{where}: texture {key} = {value} does not exist')
        for element in full['elements'] or []:
            for face, data in element['faces'].items():
                if texture_of(full['textures'], data['texture']) is None and not name.endswith('_template'):
                    unresolved.setdefault(name, set()).add(data['texture'])
                if any(not 0 <= value <= 16 for value in data.get('uv', ())):
                    problems.append(f'{where}: uv outside 0-16 on {face}: {data["uv"]}')
        for entry in model.get('overrides', []):
            if read('models', entry['model']) is None:
                problems.append(f'{where}: override model {entry["model"]} does not exist')
        for key, child in (model.get('children') or {}).items():
            look(f'{name}/{key}', child, f'{where}/{key}')

    unresolved: dict[str, set] = {}
    for name, model in models.items():
        look(name, model, name)
    parents = {model.get('parent') for model in models.values()}
    for name, keys in unresolved.items():
        if name not in parents:  # a template's variables are filled in by its children
            problems.append(f'{name}: unresolved {sorted(keys)}')
    states = 0
    for path in (ASSETS / 'trtr/blockstates').glob('*.json'):
        value = json.loads(path.read_text(encoding='utf-8'))
        entries = list(value.get('variants', {}).values()) + [part['apply'] for part in value.get('multipart', [])]
        for entry in entries:
            for option in entry if isinstance(entry, list) else [entry]:
                states += 1
                if read('models', option['model']) is None:
                    problems.append(f'blockstate {path.stem}: model {option["model"]} does not exist')
    for line in sorted(set(problems)):
        print(line)
    print(f'{len(models)} models, {states} blockstate references, {len(set(problems))} problems')
    return len(problems)


if __name__ == '__main__':
    arguments = sys.argv[1:]
    if arguments[:1] == ['--check']:
        sys.exit(1 if check() else 0)
    if arguments[:1] == ['--zoom']:
        zoom(arguments[1:])
    elif arguments[:1] == ['--products']:
        products()
    else:
        for argument in arguments or list(GROUPS):
            group(argument)

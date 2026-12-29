#!/usr/bin/env python3
"""Offline preview and strict check of block models; never starts a game client.

    python scripts/render_block_models.py --sheet NAME block_id [block_id ...]
    python scripts/render_block_models.py --sheet NAME --models model_name [...]
    python scripts/render_block_models.py --check block_id [...]

Reads blockstates, model JSON and textures from src/main/resources (vanilla parents and textures from the
client resource jar the build unpacks), projects them isometrically from the front left and from the back
right, and writes scripts/_texture_inspect/models_NAME.png. Geometry, default UVs, face winding, element
rotation, back-face culling and directional shading follow the vanilla FaceBakery.

--check resolves every model and texture reference and reports UVs outside 0..16, elements outside -16..32,
and coplanar faces of two elements that would flicker against each other.
"""
from __future__ import annotations

import argparse
import json
import math
import sys
import zipfile
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets'
PREVIEW = ROOT / 'scripts/_texture_inspect'
VANILLA = sorted((ROOT / 'build/moddev/artifacts').glob('*client-extra*.jar'))

FACES = ('down', 'up', 'north', 'south', 'west', 'east')
NORMAL = {'down': (0, -1, 0), 'up': (0, 1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0)}
SHADE = {'down': 0.5, 'up': 1.0, 'north': 0.8, 'south': 0.8, 'west': 0.6, 'east': 0.6}
BACKDROP = (128, 150, 166, 255)


@lru_cache(None)
def vanilla() -> zipfile.ZipFile | None:
    return zipfile.ZipFile(VANILLA[0]) if VANILLA else None


def read(namespace: str, path: str) -> bytes | None:
    if namespace == 'minecraft':
        jar = vanilla()
        try:
            return jar.read(f'assets/minecraft/{path}') if jar else None
        except KeyError:
            return None
    target = ASSETS / namespace / path
    return target.read_bytes() if target.exists() else None


def split(name: str) -> tuple[str, str]:
    return tuple(name.split(':', 1)) if ':' in name else ('minecraft', name)


@lru_cache(None)
def raw_model(name: str) -> dict:
    namespace, path = split(name)
    data = read(namespace, f'models/{path}.json')
    if data is None:
        raise FileNotFoundError(f'model {name}')
    return json.loads(data)


def model(name: str) -> dict:
    """The model with its parents folded in: textures merged, elements of the nearest that has any."""
    chain, current = [], name
    while current and not current.startswith(('builtin/', 'minecraft:builtin/')):
        chain.append(raw_model(current))
        current = chain[-1].get('parent')
        if current:
            current = ':'.join(split(current))
    textures: dict[str, str] = {}
    for part in reversed(chain):
        textures.update(part.get('textures', {}))
    elements = next((part['elements'] for part in chain if 'elements' in part), [])
    render_type = next((part['render_type'] for part in chain if 'render_type' in part), 'minecraft:solid')
    return {'textures': textures, 'elements': elements, 'render_type': render_type}


def resolve(textures: dict[str, str], ref: str) -> str:
    for _ in range(12):
        if not ref.startswith('#'):
            return ref
        if ref[1:] not in textures:
            raise KeyError(f'texture variable {ref}')
        ref = textures[ref[1:]]
    raise KeyError(f'texture loop at {ref}')


@lru_cache(None)
def texture(name: str) -> np.ndarray:
    namespace, path = split(name)
    data = read(namespace, f'textures/{path}.png')
    if data is None:
        raise FileNotFoundError(f'texture {name}')
    from io import BytesIO
    img = Image.open(BytesIO(data)).convert('RGBA')
    return np.asarray(img.crop((0, 0, img.width, img.width)), dtype=np.float32)


def corners(a: list[float], b: list[float], face: str) -> np.ndarray:
    x0, y0, z0 = a
    x1, y1, z1 = b
    return np.array({
        'down': [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)],
        'up': [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
        'north': [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
        'south': [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
        'west': [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
        'east': [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
    }[face], dtype=float)


def default_uv(a: list[float], b: list[float], face: str) -> list[float]:
    return {
        'down': [a[0], 16 - b[2], b[0], 16 - a[2]], 'up': [a[0], a[2], b[0], b[2]],
        'north': [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], 'south': [a[0], 16 - b[1], b[0], 16 - a[1]],
        'west': [a[2], 16 - b[1], b[2], 16 - a[1]], 'east': [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]],
    }[face]


def turn(points: np.ndarray, axis: str, degrees: float, origin: tuple[float, float, float], rescale: bool = False) -> np.ndarray:
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    matrix = {'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]],
              'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]
    moved = (points - np.array(origin)) @ np.array(matrix).T
    if rescale:
        k = 1 / math.cos(math.radians(degrees))
        moved = moved * np.array([1 if axis == name else k for name in 'xyz'])
    return moved + np.array(origin)


def quads(data: dict, y: int = 0, x: int = 0):
    """Yield (vertices, uv corners, texture, shade, glowing) for every face of a resolved model."""
    for element in data['elements']:
        a, b = element['from'], element['to']
        rotation = element.get('rotation')
        for face, spec in element['faces'].items():
            pts = corners(a, b, face)
            normal = np.array([NORMAL[face]], dtype=float)
            if rotation:
                pts = turn(pts, rotation['axis'], rotation['angle'], rotation['origin'], rotation.get('rescale', False))
                normal = turn(normal, rotation['axis'], rotation['angle'], (0, 0, 0))
            for axis, degrees in (('x', -x), ('y', -y)):
                if degrees:
                    pts, normal = turn(pts, axis, degrees, (8, 8, 8)), turn(normal, axis, degrees, (0, 0, 0))
            nearest = max(FACES, key=lambda name: float(normal[0] @ np.array(NORMAL[name])))
            u0, v0, u1, v1 = spec.get('uv') or default_uv(a, b, face)
            uv = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
            step = spec.get('rotation', 0) // 90
            uv = [uv[(i + step) % 4] for i in range(4)]
            light = {**element.get('neoforge_data', {}), **spec.get('neoforge_data', {})}.get('block_light', 0)
            shade = 1.0 if not element.get('shade', True) else SHADE[nearest]
            yield pts, uv, resolve(data['textures'], spec['texture']), shade, light >= 12


def camera(yaw: float, pitch: float) -> np.ndarray:
    """Rows: screen right, screen up, towards the viewer."""
    yaw, pitch = math.radians(yaw), math.radians(pitch)
    back = np.array([math.sin(yaw) * math.cos(pitch), math.sin(pitch), math.cos(yaw) * math.cos(pitch)])
    right = np.array([math.cos(yaw), 0, -math.sin(yaw)])
    return np.stack([right, np.cross(back, right), back])


# seen from the north-west (front of the base model, and one side) and from the south-east (back and the other side)
VIEWS = {'front': camera(180 + 35, 28), 'back': camera(35, 28)}


def draw(parts: list[tuple[dict, int, int, tuple[float, float, float]]], view: np.ndarray, size: int) -> Image.Image:
    """parts: (resolved model, y rotation, x rotation, block offset)."""
    scale = size / 27.5
    canvas = np.zeros((size, size, 4), dtype=np.float32)
    canvas[:] = BACKDROP
    depth = np.full((size, size), -1e9)
    solid, clear = [], []
    for data, y, x, offset in parts:
        target = clear if data['render_type'] == 'minecraft:translucent' else solid
        target.extend((pts + np.array(offset) * 16, *rest) for pts, *rest in quads(data, y, x))
    clear.sort(key=lambda quad: float((quad[0].mean(axis=0) @ view.T)[2]))
    for group, blend in ((solid, False), (clear, True)):
        for pts, uv, name, shade, glowing in group:
            p = (pts - 8) @ view.T
            screen = np.stack([size / 2 + p[:, 0] * scale, size / 2 - p[:, 1] * scale], axis=1)
            e1, e2 = screen[1] - screen[0], screen[3] - screen[0]
            det = e1[0] * e2[1] - e1[1] * e2[0]
            if det >= -1e-6:  # back face, or edge on
                continue
            x0, y0 = np.floor(screen.min(axis=0)).astype(int).clip(0, size)
            x1, y1 = (np.ceil(screen.max(axis=0)).astype(int) + 1).clip(0, size)
            if x1 <= x0 or y1 <= y0:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
            dx, dy = gx - screen[0][0], gy - screen[0][1]
            s = (dx * e2[1] - dy * e2[0]) / det
            t = (dy * e1[0] - dx * e1[1]) / det
            inside = (s >= 0) & (s < 1) & (t >= 0) & (t < 1)
            z = p[0, 2] + s * (p[1, 2] - p[0, 2]) + t * (p[3, 2] - p[0, 2])
            u = uv[0][0] + s * (uv[1][0] - uv[0][0]) + t * (uv[3][0] - uv[0][0])
            v = uv[0][1] + s * (uv[1][1] - uv[0][1]) + t * (uv[3][1] - uv[0][1])
            tex = texture(name)
            n = tex.shape[0]
            color = tex[(v * n / 16).astype(int).clip(0, n - 1), (u * n / 16).astype(int).clip(0, n - 1)].copy()
            color[..., :3] *= 1.0 if glowing else shade
            window = (slice(y0, y1), slice(x0, x1))
            hit = inside & (z > depth[window] + 1e-6) & (color[..., 3] > (2 if blend else 25))
            if blend:
                alpha = color[..., 3:4] / 255
                mixed = canvas[window] * (1 - alpha) + color * alpha
                canvas[window] = np.where(hit[..., None], mixed, canvas[window])
            else:
                canvas[window] = np.where(hit[..., None], color, canvas[window])
            depth[window] = np.where(hit, z, depth[window])
    canvas[..., 3] = 255
    return Image.fromarray(canvas.clip(0, 255).astype(np.uint8), 'RGBA')


def picture(parts, size: int = 200, oversample: int = 2) -> Image.Image:
    both = Image.new('RGBA', (size * 2 + 2, size), (30, 31, 35, 255))
    for i, view in enumerate(VIEWS.values()):
        both.paste(draw(parts, view, size * oversample).resize((size, size), Image.BOX), (i * (size + 2), 0))
    return both


def states(block: str) -> dict[str, dict]:
    """State key -> variant, one entry per distinct model (the first facing that shows it unrotated)."""
    path = ASSETS / 'trtr/blockstates' / f'{block}.json'
    data = json.loads(path.read_text(encoding='utf-8'))
    found: dict[str, tuple[str, dict]] = {}
    if 'multipart' in data:
        return {}
    for key, variant in data['variants'].items():
        variant = variant[0] if isinstance(variant, list) else variant
        name = variant['model']
        if name not in found or (found[name][1].get('y', 0) and not variant.get('y', 0)):
            found[name] = (key, variant)
    return {key: variant for key, variant in found.values()}


def sheet(name: str, entries: list[tuple[str, str]], cols: int, size: int) -> Path:
    w, h = size * 2 + 2, size + 14
    rows = math.ceil(len(entries) / cols)
    out = Image.new('RGBA', (cols * (w + 6) + 6, rows * (h + 6) + 6), (30, 31, 35, 255))
    pen = ImageDraw.Draw(out)
    for i, (label, ref) in enumerate(entries):
        x, y = 6 + (i % cols) * (w + 6), 6 + (i // cols) * (h + 6)
        out.paste(picture([(model(ref), 0, 0, (0, 0, 0))], size), (x, y))
        pen.text((x + 2, y + size + 1), label, fill=(226, 224, 212, 255))
    target = PREVIEW / f'models_{name}.png'
    target.parent.mkdir(parents=True, exist_ok=True)
    out.save(target)
    return target


# ---- checks

def lint(ref: str) -> list[str]:
    problems = []
    try:
        data = model(ref)
    except (FileNotFoundError, KeyError) as missing:
        return [f'{ref}: missing {missing}']
    for key, value in data['textures'].items():
        try:
            texture(resolve(data['textures'], value))
        except (FileNotFoundError, KeyError) as missing:
            problems.append(f'{ref}: #{key} -> {missing}')
    if 'particle' not in data['textures'] and data['elements']:
        problems.append(f'{ref}: no particle texture')
    flat: dict[tuple, list] = {}
    for index, element in enumerate(data['elements']):
        a, b = element['from'], element['to']
        if min(a + b) < -16 or max(a + b) > 32 or any(lo > hi for lo, hi in zip(a, b)):
            problems.append(f'{ref}: element {index} bounds {a} {b}')
        rotation = element.get('rotation')
        if rotation and rotation['angle'] not in (-45, -22.5, 0, 22.5, 45):
            problems.append(f'{ref}: element {index} angle {rotation["angle"]}')
        for face, spec in element['faces'].items():
            try:
                name = resolve(data['textures'], spec['texture'])
            except KeyError as missing:
                problems.append(f'{ref}: element {index} {face}: {missing}')
                continue
            uv = spec.get('uv') or default_uv(a, b, face)
            if min(uv) < -1e-6 or max(uv) > 16 + 1e-6:
                problems.append(f'{ref}: element {index} {face} uv {uv}')
            axis = 'xyz'[[i for i, n in enumerate(NORMAL[face]) if n][0]]
            if rotation and rotation['angle'] and rotation['axis'] != axis:
                continue
            k = 'xyz'.index(axis)
            plane = (b if sum(NORMAL[face]) > 0 else a)[k]
            rect = [(a[i], b[i]) for i in range(3) if i != k]
            turned = (rotation['angle'], tuple(rotation['origin'])) if rotation and rotation['angle'] else None
            shift = tuple(round(uv[j] - default_uv(a, b, face)[j], 3) for j in range(4)) if not spec.get('rotation') else ('r', index)
            flat.setdefault((face, round(plane, 4)), []).append((index, rect, turned, name, shift))
    for (face, plane), entries in flat.items():
        for i, (one, r1, t1, n1, s1) in enumerate(entries):
            for two, r2, t2, n2, s2 in entries[i + 1:]:
                if n1 == n2 and s1 == s2 and t1 == t2:
                    continue  # the same texels in the same place: nothing to flicker
                overlap = all(min(h1, h2) - max(l1, l2) > 0.05 for (l1, h1), (l2, h2) in zip(r1, r2))
                if overlap:
                    problems.append(f'{ref}: elements {one} and {two} share the {face} plane at {plane}')
    return problems


def check(blocks: list[str]) -> list[str]:
    problems = []
    for block in blocks:
        path = ASSETS / 'trtr/blockstates' / f'{block}.json'
        if not path.exists():
            problems.append(f'{block}: no blockstate')
            continue
        data = json.loads(path.read_text(encoding='utf-8'))
        refs = set()
        variants = list(data.get('variants', {}).values()) + [part['apply'] for part in data.get('multipart', [])]
        for variant in variants:
            refs.update(one['model'] for one in (variant if isinstance(variant, list) else [variant]))
        for ref in sorted(refs):
            problems += lint(ref)
        try:
            model(f'trtr:item/{block}')
        except FileNotFoundError as missing:
            problems.append(f'{block}: item {missing}')
    return problems


def main() -> None:
    args = argparse.ArgumentParser()
    args.add_argument('names', nargs='+')
    args.add_argument('--sheet')
    args.add_argument('--models', action='store_true', help='names are model names under trtr:block/')
    args.add_argument('--check', action='store_true')
    args.add_argument('--cols', type=int, default=3)
    args.add_argument('--size', type=int, default=200)
    options = args.parse_args()
    if options.sheet:
        entries = [(name, f'trtr:block/{name}') for name in options.names] if options.models else [
            (variant['model'].split('/', 1)[1], variant['model']) for block in options.names for variant in states(block).values()]
        print('wrote', sheet(options.sheet, entries, options.cols, options.size))
    if options.check:
        problems = [p for name in options.names for p in lint(f'trtr:block/{name}')] if options.models else check(options.names)
        print('\n'.join(problems) or f'{len(options.names)} checked, nothing wrong')
        sys.exit(1 if problems else 0)


if __name__ == '__main__':
    main()

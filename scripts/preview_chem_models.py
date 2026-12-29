#!/usr/bin/env python3
"""Draw the chemworks block models without a client, and check every texture reference they make.

Run:  python scripts/preview_chem_models.py [model ...]
Reads models and textures from src/main/resources, projects every block isometrically from the front left
and from the back right, and writes scripts/_texture_inspect/models_chem*.png. With arguments only those
block models are drawn, larger, to models_chem_detail.png.

The strict check covers every blockstate, block model and item model of the module: each `textures` value
must resolve to a PNG or a defined #variable, each face must name a defined variable, and each model a
blockstate names must exist. It exits with status 1 when anything is missing.
"""

from __future__ import annotations

import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from paint_textures import PREVIEW, ROOT

ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "trtr"
BLOCKS = [
    "nitre_bed", "bell_jar", "sulfur_burner", "sulfur_burner_lit", "lead_chamber", "glover_tower",
    "gay_lussac_tower", "contact_converter", "carbonating_tower", "bleach_chamber", "lead_evaporating_pan",
    "cement_kiln", "formwork", "fresh_concrete", "fresh_reinforced_concrete", "cast_concrete", "reinforced_concrete",
]
STATES = [name for name in BLOCKS if name != "sulfur_burner_lit"]
ITEMS = [
    "cement_raw_mix", "cement_raw_meal", "cement_clinker", "ground_clinker", "cement", "reinforcing_bar",
    "nitre_dirt", "saltpeter", "salt_cake", "black_ash_charge", "black_ash", "soda_ash", "caustic_soda",
    "bleaching_powder", "platinum_net", "vanadium_catalyst", "crude_ammonia_liquor",
]
# Scenes: blocks as they stand together in a works, (model, (x, y, z), quarter turns about y).
SCENES = {
    "chamber works": [
        ("sulfur_burner_lit", (0, 0, 0), 0), ("gas_pipe", (1, 0, 0), 0), ("lead_chamber", (2, 0, 0), 0),
        ("glover_tower", (2, 0, 1), 0), ("gay_lussac_tower", (3, 0, 0), 0),
    ],
    "bell jar over a lead tank and over a vat": [
        ("lead_tank", (0, 0, 0), 0), ("bell_jar", (0, 1, 0), 0), ("stoneware_vat", (2, 0, 0), 0), ("bell_jar", (2, 1, 0), 0),
    ],
    "turned east, south, west": [
        ("cement_kiln", (0, 0, 0), 1), ("contact_converter", (1, 0, 0), 2), ("bleach_chamber", (2, 0, 0), 3),
    ],
}

DIRS = ("down", "up", "north", "south", "west", "east")
SHADE = {"down": 0.5, "up": 1.0, "north": 0.8, "south": 0.8, "west": 0.6, "east": 0.6}
NORMAL = {"down": (0, -1, 0), "up": (0, 1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}


def read(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def model_path(name: str) -> Path | None:
    space, path = name.split(":", 1) if ":" in name else ("minecraft", name)
    return ASSETS / "models" / f"{path}.json" if space == "trtr" else None


def cube(up: str, down: str, north: str, side: str) -> list[dict]:
    names = {"up": up, "down": down, "north": north, "south": side, "west": side, "east": side}
    return [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {face: {"texture": tex} for face, tex in names.items()}}]


# The vanilla parents the module uses, reduced to their elements.
VANILLA = {
    "minecraft:block/cube_all": cube("#all", "#all", "#all", "#all"),
    "minecraft:block/orientable": cube("#top", "#top", "#front", "#side"),
    "minecraft:block/cube_column": cube("#end", "#end", "#side", "#side"),
}


def resolve(name: str) -> tuple[dict[str, str], list[dict]]:
    """Textures (variables followed) and elements of a model."""
    textures: dict[str, str] = {}
    elements: list[dict] | None = None
    current: str | None = name
    while current:
        if current in VANILLA:
            elements = elements if elements is not None else VANILLA[current]
            break
        path = model_path(current)
        if path is None:
            break
        value = read(path)
        for key, texture in value.get("textures", {}).items():
            textures.setdefault(key, texture)
        if elements is None and "elements" in value:
            elements = value["elements"]
        current = value.get("parent")
    for key in list(textures):
        for _ in range(8):
            if textures[key].startswith("#"):
                textures[key] = textures.get(textures[key][1:], textures[key])
    return textures, elements or []


def corners(face: str, a: np.ndarray, b: np.ndarray) -> np.ndarray:
    """The four corners in the game's order: texture (u0,v0), (u0,v1), (u1,v1), (u1,v0)."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return np.array({
        "down": ((x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)),
        "up": ((x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)),
        "north": ((x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)),
        "south": ((x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)),
        "west": ((x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)),
        "east": ((x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)),
    }[face], dtype=float)


def default_uv(face: str, a: list[float], b: list[float]) -> list[float]:
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {
        "down": [x0, 16 - z1, x1, 16 - z0], "up": [x0, z0, x1, z1],
        "north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
        "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0],
    }[face]


def spin(points: np.ndarray, axis: str, degrees: float, origin: tuple[float, float, float]) -> np.ndarray:
    a = math.radians(degrees)
    c, s = math.cos(a), math.sin(a)
    matrix = np.array({"x": ((1, 0, 0), (0, c, -s), (0, s, c)), "y": ((c, 0, s), (0, 1, 0), (-s, 0, c)),
                       "z": ((c, -s, 0), (s, c, 0), (0, 0, 1))}[axis])
    return (points - origin) @ matrix.T + origin


_cache: dict[str, np.ndarray] = {}


def texture(name: str) -> np.ndarray:
    if name not in _cache:
        path = ASSETS / "textures" / f"{name.split(':', 1)[1]}.png"
        if path.exists():
            _cache[name] = np.array(Image.open(path).convert("RGBA").crop((0, 0, 16, 16)), dtype=float)
        else:
            missing = np.zeros((16, 16, 4))
            missing[:, :] = (248, 0, 248, 255)
            missing[:8, :8] = missing[8:, 8:] = (0, 0, 0, 255)
            _cache[name] = missing
    return _cache[name]


def quads(scene: list[tuple[str, tuple[int, int, int], int]]):
    for name, offset, turns in scene:
        textures, elements = resolve(f"trtr:block/{name}")
        for element in elements:
            a, b = element["from"], element["to"]
            for face, spec in element["faces"].items():
                points = corners(face, np.array(a, float), np.array(b, float))
                normal = np.array([NORMAL[face]], float)
                turn = element.get("rotation")
                if turn:
                    points = spin(points, turn["axis"], turn["angle"], tuple(turn["origin"]))
                    normal = spin(normal, turn["axis"], turn["angle"], (0, 0, 0))
                points = spin(points, "y", -90 * turns, (8, 8, 8)) + np.array(offset) * 16
                normal = spin(normal, "y", -90 * turns, (0, 0, 0))[0]
                facing = max(DIRS, key=lambda d: float(np.dot(NORMAL[d], normal)))
                u0, v0, u1, v1 = spec.get("uv") or default_uv(face, a, b)
                uv = [(u0, v0), (u0, v1), (u1, v1), (u1, v0)]
                k = spec.get("rotation", 0) // 90
                uv = uv[k:] + uv[:k]
                yield points, normal, uv, textures.get(spec["texture"].lstrip("#"), "missing:missing"), SHADE[facing]


def render(scene, scale: float, yaw: float, pitch: float = 30, background=(58, 60, 66)) -> Image.Image:
    """Orthographic view. yaw is the compass angle the camera looks from: 0 north, 90 west."""
    y, p = math.radians(yaw), math.radians(pitch)
    toward = np.array((-math.sin(y) * math.cos(p), math.sin(p), -math.cos(y) * math.cos(p)))
    right = np.cross((0, 1, 0), toward)
    right /= np.linalg.norm(right)
    up = np.cross(toward, right)
    todo = [(pts, uv, tex, shade) for pts, normal, uv, tex, shade in quads(scene) if float(np.dot(normal, toward)) > 1e-6]
    flat = np.concatenate([[(q @ right, -(q @ up)) for q in pts] for pts, *_ in todo])
    low, high = flat.min(axis=0) - 1, flat.max(axis=0) + 1
    width, height = (math.ceil(v * scale) for v in high - low)
    color = np.zeros((height, width, 3))
    color[:] = background
    depth = np.full((height, width), -1e9)
    order = sorted(todo, key=lambda q: (bool((texture(q[2])[..., 3] % 255 > 0).any()), float((q[0] @ toward).mean())))
    for pts, uv, tex, shade in order:
        origin, eu, ev = pts[0], pts[3] - pts[0], pts[1] - pts[0]
        o2 = (np.array((origin @ right, -(origin @ up))) - low) * scale
        m = np.array(((eu @ right, ev @ right), (-(eu @ up), -(ev @ up)))) * scale
        det = np.linalg.det(m)
        if abs(det) < 1e-9:
            continue
        spots = np.array([(np.array((q @ right, -(q @ up))) - low) * scale for q in pts])
        x0, y0 = np.maximum(np.floor(spots.min(axis=0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(spots.max(axis=0)).astype(int) + 1, (width, height))
        gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
        inv = np.linalg.inv(m)
        s = inv[0, 0] * (gx - o2[0]) + inv[0, 1] * (gy - o2[1])
        t = inv[1, 0] * (gx - o2[0]) + inv[1, 1] * (gy - o2[1])
        inside = (s >= -1e-6) & (s <= 1 + 1e-6) & (t >= -1e-6) & (t <= 1 + 1e-6)
        corner = [np.array(c, float) for c in uv]
        u = corner[0][0] + s * (corner[3][0] - corner[0][0]) + t * (corner[1][0] - corner[0][0])
        v = corner[0][1] + s * (corner[3][1] - corner[0][1]) + t * (corner[1][1] - corner[0][1])
        texel = texture(tex)[np.clip(np.floor(v), 0, 15).astype(int), np.clip(np.floor(u), 0, 15).astype(int)]
        z = origin @ toward + s * (eu @ toward) + t * (ev @ toward)
        seen = inside & (z > depth[y0:y1, x0:x1] - 1e-4) & (texel[..., 3] > 25)
        alpha = (texel[..., 3:] / 255)
        view = color[y0:y1, x0:x1]
        blended = texel[..., :3] * shade * alpha + view * (1 - alpha)
        view[seen] = blended[seen]
        depth[y0:y1, x0:x1][seen] = z[seen]
    return Image.fromarray(np.clip(color, 0, 255).astype(np.uint8))


def sheet(cells: list[tuple[str, list[Image.Image]]], columns: int) -> Image.Image:
    pad, label = 10, 16
    w = max(sum(i.width for i in images) + pad * (len(images) - 1) for _, images in cells) + pad
    h = max(i.height for _, images in cells for i in images) + label + pad
    rows = math.ceil(len(cells) / columns)
    out = Image.new("RGB", (w * columns + pad, h * rows + pad), (58, 60, 66))
    draw = ImageDraw.Draw(out)
    for n, (name, images) in enumerate(cells):
        x, y = pad + n % columns * w, pad + n // columns * h
        draw.text((x, y), name, fill=(235, 235, 235))
        for image in images:
            out.paste(image, (x, y + label))
            x += image.width + pad
    return out


def strict_check() -> list[str]:
    faults: list[str] = []
    models = {f"trtr:item/{name}" for name in ITEMS} | {f"trtr:item/{name}" for name in STATES}
    for name in STATES:
        state = read(ASSETS / "blockstates" / f"{name}.json")
        for value in state["variants"].values():
            models.add(value["model"])
    for name in sorted(models):
        path = model_path(name)
        if path is None or not path.exists():
            faults.append(f"{name}: no such model")
            continue
        textures, elements = resolve(name)
        for key, value in textures.items():
            if value.startswith("#"):
                faults.append(f"{name}: #{key} never resolves")
            elif not (ASSETS / "textures" / f"{value.split(':', 1)[1]}.png").exists():
                faults.append(f"{name}: {value} has no PNG")
        for element in elements:
            for face, spec in element["faces"].items():
                if spec["texture"].lstrip("#") not in textures:
                    faults.append(f"{name}: face {face} uses undefined {spec['texture']}")
                u = spec.get("uv") or default_uv(face, element["from"], element["to"])
                if min(u) < 0 or max(u) > 16:
                    faults.append(f"{name}: face {face} of {element['from']} has UV outside the sprite {u}")
    return faults


def main() -> None:
    PREVIEW.mkdir(parents=True, exist_ok=True)
    wanted = sys.argv[1:]
    if wanted:
        cells = [(name, [render([(name, (0, 0, 0), 0)], 16, yaw) for yaw in (35, 215)]) for name in wanted]
        path = PREVIEW / "models_chem_detail.png"
        sheet(cells, 1 if len(cells) == 1 else 2).save(path)
    else:
        cells = [(name, [render([(name, (0, 0, 0), 0)], 9, yaw) for yaw in (35, 215)]) for name in BLOCKS]
        path = PREVIEW / "models_chem.png"
        sheet(cells, 3).save(path)
        scenes = PREVIEW / "models_chem_scenes.png"
        sheet([(name, [render(scene, 7, yaw) for yaw in (35, 215)]) for name, scene in SCENES.items()], 1).save(scenes)
        print(f"wrote {scenes.relative_to(ROOT).as_posix()}")
    print(f"wrote {path.relative_to(ROOT).as_posix()}")
    faults = strict_check()
    for fault in faults:
        print("FAULT", fault)
    print(f"strict reference check: {len(faults)} fault(s)")
    if faults:
        sys.exit(1)


if __name__ == "__main__":
    main()

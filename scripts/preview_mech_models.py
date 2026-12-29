#!/usr/bin/env python3
"""Offline block model preview and reference check. No game client involved.

Run:  python scripts/preview_mech_models.py [block ...]
Bakes blockstate variants the way the game does (parents, element rotation, face UV rotation, variant
rotation, cutout, back-face culling, directional shade) and draws each from the front left and the back
right into scripts/_texture_inspect/. Vanilla parents and textures are read from the NeoForge build
artifact, never copied. Without arguments it draws every block of the mech group and checks that every
model, texture and blockstate reference in assets/trtr resolves.
"""
from __future__ import annotations

import io
import json
import math
import sys
import zipfile
from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets"
OUT = ROOT / "scripts/_texture_inspect"
VANILLA = next((ROOT / "build/moddev/artifacts").glob("*client-extra*.jar"), None)

LO, HI = 0, 1
# Face -> four corners (x, y, z picks from/to) in the game's vertex order: top left, bottom left, bottom right, top right.
CORNERS = {
    "down": ((LO, LO, HI), (LO, LO, LO), (HI, LO, LO), (HI, LO, HI)),
    "up": ((LO, HI, LO), (LO, HI, HI), (HI, HI, HI), (HI, HI, LO)),
    "north": ((HI, HI, LO), (HI, LO, LO), (LO, LO, LO), (LO, HI, LO)),
    "south": ((LO, HI, HI), (LO, LO, HI), (HI, LO, HI), (HI, HI, HI)),
    "west": ((LO, HI, LO), (LO, LO, LO), (LO, LO, HI), (LO, HI, HI)),
    "east": ((HI, HI, HI), (HI, LO, HI), (HI, LO, LO), (HI, HI, LO)),
}
SHADE = {(0, 1, 0): 1.0, (0, -1, 0): 0.5, (0, 0, 1): 0.8, (0, 0, -1): 0.8, (1, 0, 0): 0.6, (-1, 0, 0): 0.6}


@lru_cache(None)
def vanilla() -> zipfile.ZipFile | None:
    return zipfile.ZipFile(VANILLA) if VANILLA else None


def split(name: str) -> tuple[str, str]:
    namespace, _, path = name.rpartition(":")
    return namespace or "minecraft", path


def read_bytes(kind: str, name: str, suffix: str) -> bytes | None:
    namespace, path = split(name)
    local = ASSETS / namespace / kind / f"{path}{suffix}"
    if local.exists():
        return local.read_bytes()
    if namespace == "minecraft" and vanilla():
        try:
            return vanilla().read(f"assets/minecraft/{kind}/{path}{suffix}")
        except KeyError:
            return None
    return None


@lru_cache(None)
def model(name: str) -> dict:
    raw = read_bytes("models", name, ".json")
    if raw is None:
        raise FileNotFoundError(f"model {name}")
    data = json.loads(raw)
    merged = {"textures": {}, "elements": None, "display": {}, "render_type": None}
    parent = data.get("parent")
    if parent and not parent.split(":")[-1].startswith("builtin/"):
        base = model(parent)
        merged = {"textures": dict(base["textures"]), "elements": base["elements"], "display": dict(base["display"]),
                  "render_type": base["render_type"]}
    merged["textures"].update(data.get("textures", {}))
    merged["elements"] = data.get("elements", merged["elements"])
    merged["display"].update(data.get("display", {}))
    merged["render_type"] = data.get("render_type", merged["render_type"])
    return merged


@lru_cache(None)
def texture(name: str) -> np.ndarray:
    raw = read_bytes("textures", name, ".png")
    if raw is None:
        raise FileNotFoundError(f"texture {name}")
    image = Image.open(io.BytesIO(raw)).convert("RGBA")
    if image.height > image.width:
        image = image.crop((0, 0, image.width, image.width))
    return np.asarray(image, dtype=np.float64)


def resolve(textures: dict, reference: str) -> str:
    seen = set()
    while reference.startswith("#"):
        if reference in seen or reference[1:] not in textures:
            raise KeyError(f"texture variable {reference}")
        seen.add(reference)
        reference = textures[reference[1:]]
    return reference


def turn(axis: str, degrees: float) -> np.ndarray:
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


def default_uv(face: str, a, b) -> list[float]:
    return {"down": [a[0], 16 - b[2], b[0], 16 - a[2]], "up": [a[0], a[2], b[0], b[2]],
            "north": [16 - b[0], 16 - b[1], 16 - a[0], 16 - a[1]], "south": [a[0], 16 - b[1], b[0], 16 - a[1]],
            "west": [a[2], 16 - b[1], b[2], 16 - a[1]], "east": [16 - b[2], 16 - b[1], 16 - a[2], 16 - a[1]]}[face]


def quads(name: str, x: float = 0, y: float = 0, offset=(0, 0, 0)) -> list[tuple]:
    """(corners 4x3, texture, uv corners 4x2, normal, glowing, translucent) of a model under a variant rotation."""
    data = model(name)
    spin = turn("y", -y) @ turn("x", -x)
    result = []
    for element in data["elements"] or []:
        a, b = np.array(element["from"], float), np.array(element["to"], float)
        ends = np.stack([a, b])
        rotation = element.get("rotation")
        local = np.eye(3)
        origin = np.array([8.0, 8.0, 8.0])
        if rotation:
            local = turn(rotation["axis"], rotation["angle"])
            origin = np.array(rotation["origin"], float)
        for face, detail in element["faces"].items():
            points = np.array([[ends[c[i]][i] for i in range(3)] for c in CORNERS[face]])
            points = (points - origin) @ local.T + origin
            points = (points - 8) @ spin.T + 8 + np.array(offset, float) * 16
            uv = detail.get("uv") or default_uv(face, a, b)
            shift = detail.get("rotation", 0) // 90
            index = [(i + shift) % 4 for i in range(4)]
            corners = np.array([[uv[0] if i in (0, 1) else uv[2], uv[1] if i in (0, 3) else uv[3]] for i in index], float)
            normal = np.cross(points[1] - points[0], points[3] - points[0])
            length = np.linalg.norm(normal)
            if length < 1e-9:
                continue
            glow = bool(element.get("neoforge_data") or detail.get("neoforge_data")) or element.get("shade") is False
            result.append((points, texture(resolve(data["textures"], detail["texture"])), corners, normal / length, glow,
                           data["render_type"] == "minecraft:translucent"))
    return result


def shade_of(normal: np.ndarray) -> float:
    best = max(SHADE, key=lambda axis: float(np.dot(normal, axis)))
    return SHADE[best]


def camera(yaw: float, pitch: float) -> np.ndarray:
    """yaw 0 looks at the north side; positive yaw brings the east side in on the left."""
    return turn("x", pitch) @ turn("y", yaw + 180)


def draw(faces: list[tuple], view: np.ndarray, size: int, frame: tuple[float, np.ndarray] | None = None,
         background=(58, 62, 70)) -> Image.Image:
    """Orthographic view of the quads, fitted to the picture, or with a fixed (pixels per unit, centre) frame."""
    projected = [(points @ view.T) for points, *_ in faces]
    everything = np.concatenate(projected) if projected else np.zeros((1, 3))
    low, high = everything.min(0), everything.max(0)
    scale, middle = frame or ((size - 10) / max(high[0] - low[0], high[1] - low[1], 16), (low + high) / 2)
    colour = np.empty((size, size, 3))
    colour[:] = background
    depth = np.full((size, size), -1e9)
    order = sorted(range(len(faces)), key=lambda i: (faces[i][5], projected[i][:, 2].mean() if faces[i][5] else 0))
    for i in order:
        _, tex, uv, normal, glow, translucent = faces[i]
        points = projected[i]
        if (view @ normal)[2] <= 1e-6:
            continue
        screen = np.stack([(points[:, 0] - middle[0]) * scale + size / 2, size / 2 - (points[:, 1] - middle[1]) * scale], 1)
        base, s_edge, t_edge = screen[0], screen[3] - screen[0], screen[1] - screen[0]
        determinant = s_edge[0] * t_edge[1] - s_edge[1] * t_edge[0]
        if abs(determinant) < 1e-9:
            continue
        x0, y0 = np.maximum(np.floor(screen.min(0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(screen.max(0)).astype(int) + 1, size)
        if x0 >= x1 or y0 >= y1:
            continue
        ys, xs = np.mgrid[y0:y1, x0:x1]
        dx, dy = xs + 0.5 - base[0], ys + 0.5 - base[1]
        s = (dx * t_edge[1] - dy * t_edge[0]) / determinant
        t = (dy * s_edge[0] - dx * s_edge[1]) / determinant
        inside = (s >= 0) & (s < 1) & (t >= 0) & (t < 1)
        if not inside.any():
            continue
        z = points[0, 2] + s * (points[3, 2] - points[0, 2]) + t * (points[1, 2] - points[0, 2])
        u = uv[0, 0] + s * (uv[3, 0] - uv[0, 0]) + t * (uv[1, 0] - uv[0, 0])
        v = uv[0, 1] + s * (uv[3, 1] - uv[0, 1]) + t * (uv[1, 1] - uv[0, 1])
        side = tex.shape[0]
        texel = tex[np.clip((v * side / 16).astype(int), 0, side - 1), np.clip((u * side / 16).astype(int), 0, side - 1)]
        area = depth[y0:y1, x0:x1]
        visible = inside & (z > area + 1e-6) & (texel[..., 3] > (2 if translucent else 127))
        light = 1.0 if glow else shade_of(normal)
        target = colour[y0:y1, x0:x1]
        alpha = (texel[..., 3:4] / 255) if translucent else 1.0
        blended = texel[..., :3] * light * alpha + target * (1 - alpha)
        target[visible] = blended[visible]
        if not translucent:
            area[visible] = z[visible]
    return Image.fromarray(colour.clip(0, 255).astype(np.uint8))


def variants(block: str) -> dict[str, dict]:
    data = json.loads((ASSETS / "trtr/blockstates" / f"{block}.json").read_text(encoding="utf-8"))
    if "variants" in data:
        return {name: value[0] if isinstance(value, list) else value for name, value in data["variants"].items()}
    return {f"part{i}": part["apply"] for i, part in enumerate(data["multipart"])}


def state_quads(block: str, state: str = "", offset=(0, 0, 0)) -> list[tuple]:
    wanted = set(filter(None, state.split(",")))
    for name, value in variants(block).items():
        if wanted <= set(name.split(",")):
            return quads(value["model"], value.get("x", 0), value.get("y", 0), offset)
    raise KeyError(f"{block}[{state}]")


def distinct_models(block: str) -> list[tuple[str, str, dict]]:
    """One variant per model of the block."""
    seen, result = set(), []
    for name, value in variants(block).items():
        if value["model"] not in seen:
            seen.add(value["model"])
            result.append((value["model"].split("/")[-1], name, value))
    return result


def font(size: int):
    try:
        return ImageFont.truetype(r"C:\Windows\Fonts\consola.ttf", size)
    except OSError:
        return ImageFont.load_default()


def sheet(entries: list[tuple[str, list[tuple]]], path: Path, size: int = 260, columns: int = 3) -> None:
    """Each entry shows two views side by side: front left and back right."""
    pad, label = 8, 18
    width, height = 2 * size + 4, size + label
    rows = -(-len(entries) // columns)
    out = Image.new("RGB", (columns * (width + pad) + pad, rows * (height + pad) + pad), (34, 34, 36))
    pen = ImageDraw.Draw(out)
    for i, (name, faces) in enumerate(entries):
        x, y = pad + i % columns * (width + pad), pad + i // columns * (height + pad)
        out.paste(draw(faces, camera(35, 28), size), (x, y))
        out.paste(draw(faces, camera(35 + 180, 28), size), (x + size + 4, y))
        pen.text((x + 2, y + size + 2), name, fill=(224, 220, 208), font=font(12))
    path.parent.mkdir(parents=True, exist_ok=True)
    out.save(path)
    print(path)


def gui_view(item: str, size: int = 128) -> Image.Image:
    """The inventory icon: the gui display transform in a slot of 16 units."""
    data = model(f"trtr:item/{item}")
    if data["elements"] is None:
        flat = Image.new("RGBA", (16, 16), (58, 62, 70, 255))
        flat.alpha_composite(Image.fromarray(texture(resolve(data["textures"], "#layer0")).astype(np.uint8)))
        return flat.resize((size, size), Image.Resampling.NEAREST).convert("RGB")
    gui = data["display"]["gui"]
    rx, ry, rz = gui.get("rotation", [0, 0, 0])
    scale = gui.get("scale", [1, 1, 1])[0]
    faces = [((points - 8) * scale, *rest) for points, *rest in quads(f"trtr:item/{item}")]
    view = turn("x", rx) @ turn("y", ry) @ turn("z", rz)
    return draw(faces, view, size, (size / 16, -np.array(gui.get("translation", [0, 0, 0]), float)))


def icons(items: list[str], path: Path, size: int = 128, columns: int = 10) -> None:
    pad, label = 8, 16
    rows = -(-len(items) // columns)
    out = Image.new("RGB", (columns * (size + pad) + pad, rows * (size + label + pad) + pad), (34, 34, 36))
    pen = ImageDraw.Draw(out)
    for i, item in enumerate(items):
        x, y = pad + i % columns * (size + pad), pad + i // columns * (size + label + pad)
        out.paste(gui_view(item, size), (x, y))
        pen.text((x, y + size + 1), item[:19], fill=(224, 220, 208), font=font(11))
    out.save(path)
    print(path)


def scenes(path: Path) -> None:
    """How neighbouring blocks fit together."""
    stack = {0: "axis=z,down=false,up=true", 1: "axis=z,down=true,up=true", 2: "axis=z,down=true,up=false"}
    drive = [("wooden_shaft", "axis=z", (0, 0, -1)), ("overshot_wheel", stack[0], (0, 0, 0)), ("overshot_wheel", stack[1], (0, 1, 0)),
             ("overshot_wheel", stack[2], (0, 2, 0)), ("iron_shaft", "axis=z", (0, 1, -1)), ("gearbox", "", (0, 1, -2)),
             ("iron_shaft", "axis=x", (-1, 1, -2))]
    hammer = [("camshaft", "axis=x", (0, 0, 1)), ("trip_hammer", "facing=north", (0, 0, 0)), ("wooden_shaft", "axis=x", (1, 0, 1)),
              ("clutch", "axis=x,powered=false", (-1, 0, 1)), ("flywheel", "axis=x", (-2, 0, 1))]
    slide = [("ore_chute", "facing=north", (0, y, y)) for y in range(3)] + [("wheelbarrow", "facing=east", (0, -1, -1))]
    sluice = [("ore_sluice", "facing=north", (0, 0, z)) for z in range(3)]
    mine = [("timber_prop", "", (x, y, 0)) for x in (-1, 1) for y in (0, 1)] + [
        ("timber_set", f"axis=x,propped={str(x != 0).lower()}", (x, 2, 0)) for x in (-1, 0, 1)] + [
        ("safety_lamp", "flame=1,lit=true", (0, 0, 0)), ("rubble", "layers=2", (1, 0, -1)), ("rubble", "layers=4", (1, 0, 1)),
        ("wooden_rail", "shape=north_south", (0, 0, -1))]
    mill = [("windmill", "axis=z", (0, 0, 0)), ("wooden_shaft", "axis=z", (0, 0, 1)), ("wooden_shaft", "axis=z", (0, 0, -1))]
    sheet([(name, [face for block, state, offset in parts for face in state_quads(block, state, offset)]) for name, parts in {
        "stacked overshot wheel": drive, "hammer on a camshaft": hammer, "chute stair": slide, "sluice line": sluice,
        "timbered gallery": mine, "windmill": mill}.items()], path, size=300, columns=3)


GROUP = {
    "power": ["wooden_shaft", "iron_shaft", "gearbox", "camshaft", "clutch", "pulley", "flywheel", "hand_crank", "animal_whim",
              "undershot_wheel", "overshot_wheel", "windmill", "powered_bellows", "trip_hammer", "stamp_mill", "millstone",
              "saw", "chain_pump", "winch", "woodworking_bench", "barrel"],
    "dressing": ["ore_sorting_table", "ore_mortar", "ore_sluice", "roast_heap", "edge_runner_mill", "jaw_crusher", "ball_mill",
                 "buddle", "ore_jig", "shaking_table", "flotation_cell", "magnetic_separator"],
    "mineworks": ["ventilation_furnace", "mine_fan", "brattice", "caged_bird", "safety_lamp", "spent_torch", "spent_wall_torch",
                  "sump_gauge", "wooden_rail", "windlass", "ore_chute", "wheelbarrow", "waste_rock"],
    "rockbreak": ["rubble", "drill_hole", "timber_prop", "timber_set", "masonry_arch"],
}


def check() -> int:
    """Every blockstate -> model -> parent and texture reference of the whole mod must resolve."""
    problems = []
    used = set()
    for path in sorted((ASSETS / "trtr/blockstates").glob("*.json")):
        for name, value in variants(path.stem).items():
            if read_bytes("models", value["model"], ".json") is None:
                problems.append(f"blockstate {path.stem}[{name}]: no model {value['model']}")
    for path in sorted((ASSETS / "trtr/models").rglob("*.json")):
        name = "trtr:" + path.relative_to(ASSETS / "trtr/models").with_suffix("").as_posix()
        try:
            data = model(name)
        except FileNotFoundError as error:
            problems.append(f"{name}: {error}")
            continue
        references = list(data["textures"].values())
        for element in data["elements"] or []:
            references += [face["texture"] for face in element["faces"].values()]
        for reference in references:
            try:
                target = resolve(data["textures"], reference)
            except KeyError as error:
                if data["elements"] and json.loads(path.read_text(encoding="utf-8")).get("textures") is None:
                    continue
                problems.append(f"{name}: {error}")
                continue
            used.add(target)
            if read_bytes("textures", target, ".png") is None:
                problems.append(f"{name}: no texture {target}")
    print(f"{len(problems)} unresolved references")
    for line in problems:
        print("  " + line)
    # Sheets of this group that nothing refers to any more.
    orphans = [path.stem for path in (ASSETS / "trtr/textures/block").glob("mech_*.png") if f"trtr:block/{path.stem}" not in used]
    print("orphans: " + (", ".join(orphans) or "none"))
    return len(problems) + len(orphans)


def overlaps(name: str) -> list[str]:
    """Faces of unrotated elements that lie in one plane, look the same way and show different texels: they would
    flicker. Planes buried inside another box are ignored."""
    data = model(name)
    boxes = [e for e in data["elements"] or [] if not e.get("rotation")]
    solids = [(np.array(e["from"], float), np.array(e["to"], float)) for e in boxes]
    planes: dict[tuple, list] = {}
    for index, element in enumerate(boxes):
        a, b = solids[index]
        for face, detail in element["faces"].items():
            axis = {"down": 1, "up": 1, "north": 2, "south": 2, "west": 0, "east": 0}[face]
            at = (b if face in ("up", "south", "east") else a)[axis]
            planes.setdefault((face, round(float(at), 3)), []).append((index, detail))
    found = []
    for (face, at), members in planes.items():
        axis = {"down": 1, "up": 1, "north": 2, "south": 2, "west": 0, "east": 0}[face]
        others = [i for i in range(3) if i != axis]
        outward = 0.02 if face in ("up", "south", "east") else -0.02
        for i in range(len(members)):
            for j in range(i + 1, len(members)):
                (m, first), (n, second) = members[i], members[j]
                low = np.maximum(solids[m][0], solids[n][0])
                high = np.minimum(solids[m][1], solids[n][1])
                if any(high[k] - low[k] < 0.01 for k in others):
                    continue
                centre = (low + high) / 2
                centre[axis] = at + outward
                if any((centre > lo).all() and (centre < hi).all() for lo, hi in solids):
                    continue
                if texel_at(data, boxes[m], face, first, centre) != texel_at(data, boxes[n], face, second, centre):
                    found.append(f"{name}: {face} plane {at}, boxes {boxes[m]['from']}-{boxes[m]['to']} and "
                                 f"{boxes[n]['from']}-{boxes[n]['to']}")
    return found


def texel_at(data: dict, element: dict, face: str, detail: dict, point: np.ndarray) -> tuple:
    ends = np.stack([np.array(element["from"], float), np.array(element["to"], float)])
    corners = np.array([[ends[c[i]][i] for i in range(3)] for c in CORNERS[face]])
    s_edge, t_edge = corners[3] - corners[0], corners[1] - corners[0]
    s, t = np.dot(point - corners[0], s_edge) / np.dot(s_edge, s_edge), np.dot(point - corners[0], t_edge) / np.dot(t_edge, t_edge)
    uv = detail.get("uv") or default_uv(face, element["from"], element["to"])
    shift = detail.get("rotation", 0) // 90
    values = [((uv[0] if (i + shift) % 4 in (0, 1) else uv[2]), (uv[1] if (i + shift) % 4 in (0, 3) else uv[3])) for i in range(4)]
    u = values[0][0] + s * (values[3][0] - values[0][0]) + t * (values[1][0] - values[0][0])
    v = values[0][1] + s * (values[3][1] - values[0][1]) + t * (values[1][1] - values[0][1])
    return resolve(data["textures"], detail["texture"]), round(u * 4), round(v * 4)


def main() -> None:
    names = sys.argv[1:]
    if names:
        entries = [(label, quads(value["model"])) for block in names for label, _, value in distinct_models(block)]
        for block in names:
            for label, _, value in distinct_models(block):
                for line in overlaps(value["model"]):
                    print("overlap " + line)
        sheet(entries, OUT / "preview_mech_selection.png", size=360, columns=2)
        return
    for module, blocks in GROUP.items():
        entries = []
        for block in blocks:
            for label, _, value in distinct_models(block):
                entries.append((label, quads(value["model"])))
                for line in overlaps(value["model"]):
                    print("overlap " + line)
        sheet(entries, OUT / f"preview_mech_{module}.png", size=220, columns=4)
    scenes(OUT / "preview_mech_scenes.png")
    items = [block for blocks in GROUP.values() for block in blocks if (ASSETS / f"trtr/models/item/{block}.json").exists()]
    icons(items, OUT / "preview_mech_icons.png")
    sys.exit(1 if check() else 0)


if __name__ == "__main__":
    main()

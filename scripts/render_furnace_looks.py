#!/usr/bin/env python3
"""One sheet of the states a player has to tell apart on the kiln, the crucible furnace and the charcoal clamp
(docs/022, docs/056), drawn without a game client.

  ./gradlew.bat test --tests '*ChargeLookTest'      writes build/looks/charges.json: what the real furnace model makes of
                                                    real charges, as the boxes client.FurnaceContents draws
  python scripts/render_furnace_looks.py            writes build/looks-blocks.png

The bodies come from the block states like in render_models.py. The ware in the kiln is laid out as in process.KilnShelf.
"""
from __future__ import annotations

import json
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import render_models as rm

ROOT = rm.ROOT
CHARGES = ROOT / 'build/looks/charges.json'
OUT = ROOT / 'build/looks-blocks.png'
GLOW = [None, None, 0x8a1a0a, 0xc43216, 0xf05a1a, 0xff8a24, 0xffae42]  # process.ChargeLook.GLOW
plain = rm.texture
DAY = dict(rm.SHADE)
SKY, NIGHT = (134, 146, 158, 255), (20, 23, 32, 255)


def tinted(name: str) -> np.ndarray:
    """'tint:RRGGBB:<texture>': the texture times a colour, as the renderer's vertex colour does it."""
    if not name.startswith('tint:'):
        return plain(name)
    _, rgb, inner = name.split(':', 2)
    return plain(inner) * np.array([*(int(rgb[i:i + 2], 16) / 255 for i in (0, 2, 4)), 1], np.float32)


rm.texture = tinted


def charge(boxes: list[dict]) -> dict:
    """What process.ChargeLook.boxes gave, as model elements."""
    elements = []
    for box in boxes:
        a, b = box['from'], box['to']
        faces = {}
        for face in ('up',) if box['top'] else ('up', 'north', 'south', 'east', 'west'):
            wide = b[2] - a[2] if face in ('east', 'west') else b[0] - a[0]
            tall = b[2] - a[2] if face == 'up' else b[1] - a[1]
            u, v, k = box['u'], box['v'], box['texels']
            uv = [u, v, min(16, u + wide * k), min(16, v + tall * k)] if k else [0, 0, 16, 16]
            faces[face] = {'uv': uv, 'texture': f"tint:{box['tint'] & 0xffffff:06x}:trtr:block/fire/{box['texture']}"}
        elements.append({'from': a, 'to': b, 'shade': not box['glow'], 'faces': faces} | ({'neoforge_data': {}} if box['glow'] else {}))
    return {'textures': {}, 'elements': elements}


def ware(items: list[str | None], heat: int) -> dict:
    """Four sprites in the mouth of the kiln."""
    keep = (255, 255, 255)
    if heat >= 2:  # client.FurnaceContents.Hot
        rgb = [GLOW[heat] >> shift & 255 for shift in (16, 8, 0)]
        share = 0.75 * (0.55 + 0.45 * (heat - 1) / 5)
        keep = [round(255 * (1 + (c / max(rgb) - 1) * share)) for c in rgb]
    elements = []
    for slot, item in enumerate(items):
        if item:
            x, z, half = 11.75 - 2.5 * slot, 1.6 if slot % 2 == 0 else 2.2, 1.6
            elements.append({'from': [x - half, 6, z], 'to': [x + half, 9.2, z], 'shade': heat < 2, **({'neoforge_data': {}} if heat >= 2 else {}), 'faces': {
                'north': {'uv': [0, 0, 16, 16], 'texture': 'tint:%02x%02x%02x:%s' % (*keep, item)}}})
    return {'textures': {}, 'elements': elements}


LIGHT = (0, 0, 4, 7, 10, 12, 14)  # process.SensoryCues.heatLight


def shot(block: str, extra: dict | None, yaw: float, pitch: float, night: bool = False, scale: float = 11, lift: float = 0) -> Image.Image:
    name, state = rm.parse(block)
    parts = rm.parts_of(name, state) + ([(extra, 0, 0)] if extra else [])
    level = max(LIGHT[int(state.get('heat', 0))], 5 if state.get('lit') == 'true' else 3 if state.get('hot') == 'true' else 0) / 15
    dim = max(0.14, level / (4 - 3 * level)) if night else 1  # its own light, by the game's brightness curve, or the night sky
    rm.SHADE.update({face: value * dim for face, value in DAY.items()})
    camera = rm.rotation('x', pitch) @ rm.rotation('y', 180 + yaw)
    img = Image.new('RGBA', (236, 236), NIGHT if night else SKY)
    # Unshaded is not the same as glowing: at night only what carries its own light stays bright.
    alight = lambda e: {**e, 'shade': True} if night and 'neoforge_data' not in e else e
    img.alpha_composite(rm.draw([({**v, 'elements': [alight(e) for e in v.get('elements', [])]}, x, y) for v, x, y in parts],
                                False, camera, scale, (0, lift), 236))
    rm.SHADE.update(DAY)
    return img


RAW = ['minecraft:item/clay_ball', 'trtr:item/raw_crucible', 'trtr:item/raw_axe_mold', 'minecraft:item/clay_ball']
FIRED = ['minecraft:item/brick', 'trtr:item/crucible', 'trtr:item/axe_mold', 'minecraft:item/brick']


def kiln(text: str, items, heat=0, lit=False, fuel='none', ash=False, night=False):
    state = f"kiln[facing=north,heat={heat},lit={str(lit).lower()},fuel={fuel},ash={str(ash).lower()}]"
    return text, [shot(state, ware(items, heat), 20, 12, night, 11)]


def furnace(text: str, heat=0, lit=False, fuel='none', night=False):
    state = f"crucible_furnace[facing=north,heat={heat},lit={str(lit).lower()},open=false,fuel={fuel}]"
    return text, [shot(state, None, 20, 20, night, 11)]


def pot(text: str, seen: dict, night=False):
    state = f"crucible_furnace[facing=north,heat={seen['heat']},lit={str(seen['lit']).lower()},open=true,fuel={'charcoal' if seen['lit'] else 'none'}]"
    return f"{text} {seen['kelvin']}K", [shot(state, charge(seen['boxes']), 24, 48, night, 11), shot(state, charge(seen['boxes']), 24, 66, night, 22, -2.5)]


def drained(tile):
    """The same picture without its colours: shape and texture alone have to tell it."""
    text, images = tile
    return text, [img.convert('L').convert('RGBA') for img in images]


def clamp(text: str, state: str, night=False):
    return text, [shot(state, None, 30, 26, night, 9.5)]


def main() -> None:
    if not CHARGES.exists():
        sys.exit(f"{CHARGES} is missing: run ./gradlew.bat test --tests '*ChargeLookTest' first")
    seen = json.loads(CHARGES.read_text(encoding='utf-8'))
    nothing = [None] * 4
    sections = [
        ('陶窑：装料、柴、火色、余热、冷透、积灰', [
            kiln('空窑，冷', nothing), kiln('装了两格，没柴', [*RAW[:2], None, None]), kiln('装满四格，有柴，没点', RAW, fuel='wood'),
            kiln('刚点着，不发光', RAW, 1, True, 'wood'), kiln('暗红 800K', RAW, 2, True, 'wood'), kiln('樱红 1000K', RAW, 3, True, 'wood'),
            kiln('橙红 1150K，坯已烧成', FIRED, 4, True, 'charcoal'), kiln('橙黄 1300K，最后一块炭', FIRED, 5, True),
            kiln('熄火，还红着', FIRED, 3), kiln('熄火，不发光但还烫', FIRED, 1, ash=True), kiln('冷透，可取，有灰', FIRED, 0, ash=True), kiln('冷，有灰，又添了柴', nothing, 0, fuel='wood', ash=True),
            kiln('夜里：在烧', RAW, 4, True, 'wood', night=True), kiln('夜里：熄火还烫', FIRED, 1, night=True), kiln('夜里：冷透', FIRED, 0, night=True),
        ]),
        ('坩埚炉合盖：火膛有没有炭，外壁热色', [
            furnace('冷，没炭'), furnace('冷，有炭', fuel='charcoal'), furnace('冷，有柴', fuel='wood'), furnace('刚点着', 1, True, 'charcoal'),
            furnace('樱红，在烧', 3, True, 'charcoal'), furnace('橙黄，在烧', 5, True, 'charcoal'), furnace('黄白，最后一块', 6, True),
            furnace('熄火，橙红', 4), furnace('熄火，还烫', 1), furnace('夜里：橙黄', 5, True, 'charcoal', night=True),
        ]),
        ('坩埚炉开盖：炉料由真实炉子模型烧出来（右图是贴近往下看）', [
            pot('空锅', seen['empty']), pot('绿矿拌一块炭', seen['ore']), pot('烧黑没还原，热', seen['black_hot']), pot('烧黑没还原，凉', seen['black_cold']),
            pot('铜粒已出，热', seen['beads_hot']), pot('铜粒已出，凉', seen['beads_cold']), pot('化成液面，一份矿', seen['melt_1']), pot('化成液面，四份矿', seen['melt_4']),
            pot('化成液面，十份精矿', seen['melt_10']), pot('化过又凝住，热', seen['frozen_hot']), pot('化过又凝住，凉', seen['frozen_cold']), pot('凝住后又添矿和铜', seen['frozen_topped_up']),
            pot('夜里：液面', seen['melt_4'], True), pot('夜里：凝住，热', seen['frozen_hot'], True),
        ]),
        ('去掉颜色，只看形状和纹理', [
            drained(pot('烧黑没还原', seen['black_hot'])), drained(pot('铜粒已出', seen['beads_hot'])), drained(pot('化成液面', seen['melt_4'])),
            drained(pot('化过又凝住', seen['frozen_hot'])),
            drained(clamp('正在闷烧', 'firewood_stack[axis=z,lit=true,char=1]')), drained(clamp('快炭化完', 'firewood_stack[axis=z,lit=true,char=2]')),
            drained(clamp('已炭化，还烫', 'charcoal_heap[count=3,hot=true]')), drained(clamp('冷透，可收', 'charcoal_heap[count=3,hot=false]')),
        ]),
        ('柴堆', [
            clamp('没点', 'firewood_stack[axis=z,lit=false,char=0]'), clamp('点着', 'firewood_stack[axis=z,lit=true,char=0]'),
            clamp('正在闷烧', 'firewood_stack[axis=z,lit=true,char=1]'), clamp('快炭化完', 'firewood_stack[axis=z,lit=true,char=2]'),
            clamp('已炭化，还烫', 'charcoal_heap[count=3,hot=true]'), clamp('冷透，可收', 'charcoal_heap[count=3,hot=false]'),
            clamp('漏了气，还烫', 'charcoal_heap[count=1,hot=true]'), clamp('漏了气，冷透', 'charcoal_heap[count=1,hot=false]'),
        ]),
    ]
    font = ImageFont.truetype(r'C:\Windows\Fonts\msyh.ttc', 15)
    large = ImageFont.truetype(r'C:\Windows\Fonts\msyh.ttc', 21)
    pad, label, head, wide = 8, 24, 40, 1960
    rows, y = [], pad
    for title, tiles in sections:
        rows.append((title, None, 0, y))
        y += head
        x = pad
        for text, images in tiles:
            width = sum(img.width for img in images)
            if x + width + pad > wide:
                x, y = pad, y + 236 + label + pad
            rows.append((text, images, x, y))
            x += width + pad
        y += 236 + label + pad
    page = Image.new('RGBA', (wide, y), (92, 100, 110, 255))
    pen = ImageDraw.Draw(page)
    for text, images, x, top in rows:
        if images is None:
            pen.text((pad, top + 6), text, fill=(255, 255, 255, 255), font=large)
            continue
        for img in images:
            page.paste(img, (x, top))
            x += img.width
        pen.text((x - sum(img.width for img in images) + 2, top + 237), text, fill=(240, 240, 240, 255), font=font)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    page.convert('RGB').save(OUT)
    print(OUT)


if __name__ == '__main__':
    main()

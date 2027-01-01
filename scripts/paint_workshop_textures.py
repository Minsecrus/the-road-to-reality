#!/usr/bin/env python3
"""Paint what the kiln, the crucible furnace and the charcoal clamp show of their own state (docs/022, docs/056).

Run:  python scripts/paint_workshop_textures.py      (after paint_m2_textures.py and paint_upgrade_fire_textures.py)

* block/hearth/<texture>_<step>: the walls, linings, lids and pots of the two furnaces at heat steps 1-6
  (process.SensoryCues.heatStep: 1 hot but not glowing, 2-6 dark red to yellow-white), made from the cold textures.
* block/hearth/flames (animated), fuel_*, embers, ember_specks, ash: what lies in the firebox.
* block/hearth/firewood_*_<stage>, charcoal_hot: the clamp from kindled to burnt out.
* block/fire/charge_*: the grey sheets com.trtr.process.ChargeLook tints to draw what is in the crucible.
Same input, same output. Previews go to scripts/_texture_inspect/atlas_workshop.png.
"""
from __future__ import annotations

import json
import math
from random import Random

from PIL import Image

from paint_lime_group_textures import mix, transpose
from paint_m2_textures import (CHARCOAL, FIREWOOD_STACK_SIDE, STACK, atlas, build_blocks, paint_billet_ends, paint_charcoal)
from paint_power_group_textures import per_pixel
from paint_textures import BLOCK, CLEAR, PREVIEW, ROOT, paint, save
from paint_upgrade_fire_textures import base, materials, smoked

# What a body gives off at each heat step, and how far its outside and its inside take that colour.
GLOW = {1: (104, 46, 26, 255), 2: (134, 24, 10, 255), 3: (194, 48, 20, 255), 4: (240, 90, 26, 255), 5: (255, 154, 44, 255), 6: (255, 218, 124, 255)}
INSIDE = {1: 0.3, 2: 0.62, 3: 0.72, 4: 0.78, 5: 0.84, 6: 0.88}
# The outer wall runs cooler than the chamber and never pales to yellow.
OUTER_GLOW = {**GLOW, 5: (255, 132, 34, 255), 6: (255, 166, 52, 255)}
OUTSIDE = {1: 0.17, 2: 0.36, 3: 0.46, 4: 0.52, 5: 0.56, 6: 0.62}
EMBER = {'r': (140, 30, 12, 255), 'R': (206, 62, 18, 255), 'o': (246, 122, 30, 255), 'O': (255, 176, 62, 255), 'y': (255, 218, 110, 255)}
ASH = [(236, 232, 224, 255), (214, 209, 200, 255), (190, 184, 174, 255), (160, 154, 145, 255)]


def noise(seed: str) -> list[list[float]]:
    rng = Random(seed)
    return [[rng.random() for _ in range(16)] for _ in range(16)]


def smooth(seed: str) -> list[list[float]]:
    """Blotches a few pixels across that tile both ways."""
    raw = noise(seed)
    return [[sum(raw[(y + dy) % 16][(x + dx) % 16] for dy in (-1, 0, 1) for dx in (-1, 0, 1)) / 9 for x in range(16)] for y in range(16)]


def heated(img: Image.Image, step: int) -> Image.Image:
    """Joints and clay light up first; the grey stones and the faces of the bricks lag behind."""
    def tone(x, y):
        pixel = img.getpixel((x, y))
        if not pixel[3]:
            return pixel
        r, g, b = pixel[:3]
        light = (r * 3 + g * 6 + b) / 10
        stone = max(pixel[:3]) - min(pixel[:3]) < 16 and light > 60
        joint = light < 90
        share = OUTSIDE[step] * (0.5 if stone else 1.45 if joint else 0.8)
        return mix(pixel, OUTER_GLOW[step], min(0.95, share))
    return per_pixel(tone)


def glowing(img: Image.Image, step: int) -> Image.Image:
    """The inside of a fired chamber: one colour all over, its joints and lumps still told apart by a shade."""
    tones = [sum(img.getpixel((x, y))[:3]) for y in range(16) for x in range(16)]
    mean = sum(tones) / 256

    def tone(x, y):
        pixel = img.getpixel((x, y))
        lift = max(-0.3, min(0.22, (sum(pixel[:3]) - mean) / mean * 0.9))
        hot = mix(pixel, GLOW[step], INSIDE[step])
        return mix(hot, (255, 246, 210, 255) if lift > 0 else (70, 12, 6, 255), abs(lift))
    return per_pixel(tone)


def flames(frames: int = 8) -> Image.Image:
    """A strip of frames: tongues over a bright foot, moving up and sideways. Cut out above the tongues."""
    sheet = Image.new('RGBA', (16, 16 * frames), CLEAR)
    bands = [EMBER['r'], EMBER['R'], EMBER['o'], EMBER['O'], EMBER['y'], (255, 246, 198, 255)]
    for frame in range(frames):
        turn = 2 * math.pi * frame / frames
        for x in range(16):
            at = 2 * math.pi * x / 16
            tall = 9.2 + 3.4 * math.sin(3 * at + turn) + 2.2 * math.sin(2 * at - turn + 1) + 1.6 * math.sin(5 * at + 2 * turn)
            for y in range(16):
                above = tall - (15 - y)
                if above > 0:
                    sheet.putpixel((x, frame * 16 + y), bands[min(5, int(above * 0.62))])
    return sheet


def bed_of(tones: list, seed: str, size: int = 4) -> Image.Image:
    """Rounded lumps with a lit upper left corner."""
    rng = Random(seed)
    img = Image.new('RGBA', (16, 16), tones[-1])
    for row in range(16 // size):
        for col in range(16 // size):
            x, y = col * size + (row % 2) * 2 + rng.randint(0, 1), row * size + rng.randint(0, 1)
            lift = rng.randint(0, 1)
            for dy, line in enumerate(('012', '123', '233')):
                for dx, ch in enumerate(line):
                    img.putpixel(((x + dx) % 16, (y + dy) % 16), tones[min(int(ch) + lift, len(tones) - 2)])
    return img


def ash() -> Image.Image:
    cloud = smooth('ash')
    fine = noise('ash fine')
    return per_pixel(lambda x, y: (96, 88, 82, 255) if fine[y][x] > 0.96 else ASH[min(3, max(0, int((cloud[y][x] - 0.3) * 8 + fine[y][x] * 1.2)))])


def specks() -> Image.Image:
    """What still glows under the ash of a dead fire. Only these pixels give light."""
    img = Image.new('RGBA', (16, 16), CLEAR)
    for x, y, shape in ((1, 2, 'oRr'), (7, 1, 'Ro'), (12, 3, 'rOR'), (4, 6, 'Rr'), (9, 7, 'oOR'), (14, 9, 'rR'), (2, 11, 'OoR'), (7, 12, 'rR'), (11, 13, 'Ro'), (5, 15, 'r')):
        for i, ch in enumerate(shape):
            img.putpixel(((x + i) % 16, y), EMBER[ch])
            if ch in 'oO':
                img.putpixel(((x + i) % 16, (y + 1) % 16), EMBER['r'])
    return img


def dusted(img: Image.Image, seed: str, cover: float) -> Image.Image:
    """Ash settled on top."""
    cloud, fine = smooth(seed), noise(seed + ' fine')
    return per_pixel(lambda x, y: mix(img.getpixel((x, y)), ASH[1 + int(fine[y][x] * 2.99)], 0.82) if cloud[y][x] + (fine[y][x] - 0.5) * 0.25 < cover else img.getpixel((x, y)))


# ---- the clamp

def wood(stage: int, end: bool) -> Image.Image:
    """Side or end of the stacked billets. 0 kindled: wood with scorched edges, fire in the gaps. 1 half charred: cracks across
    the grain, glowing. 2 charred: crazed into small cubes, blue-black, hardly any glow left, ash on the upper edges."""
    plain = paint_billet_ends(STACK) if end else paint(STACK, FIREWOOD_STACK_SIDE)
    gaps = {STACK[k] for k in 'kjJ'}
    bright = {STACK['j'], STACK['J']} - {STACK['k']}
    cloud, fine = smooth('char end' if end else 'char side'), noise('crack end' if end else 'crack side')
    coal = [CHARCOAL[k] for k in '1234']

    def gap(x, y):
        return plain.getpixel((x % 16, y % 16)) in gaps

    def tone(x, y):
        pixel = plain.getpixel((x, y))
        if gap(x, y):
            if stage == 0:
                return EMBER['O'] if pixel in bright or fine[y][x] > 0.7 else EMBER['o'] if fine[y][x] > 0.35 else EMBER['R']
            if stage == 1:
                return EMBER['o'] if fine[y][x] > 0.82 else EMBER['R'] if fine[y][x] > 0.45 else (70, 20, 12, 255)
            return EMBER['o'] if fine[y][x] > 0.9 else EMBER['R'] if fine[y][x] > 0.62 else EMBER['r'] if fine[y][x] > 0.45 else (16, 13, 14, 255)
        light = (pixel[0] * 3 + pixel[1] * 6 + pixel[2]) / 10
        black = coal[min(3, max(0, int((200 - light) / 42)))]
        edge = gap(x, y + 1) or gap(x, y - 1) or gap(x + 1, y) or gap(x - 1, y)
        if stage == 0:
            return mix(pixel, (34, 24, 20, 255), 0.72 if edge else 0.3 if cloud[y][x] > 0.52 else 0.0)
        crack = (x + y // 4 * 2) % 4 == 0 if not end else (x + 2 * y) % 5 == 0
        if stage == 1:
            if crack and fine[y][x] > 0.3:
                return EMBER['R'] if fine[y][x] > 0.72 else (24, 15, 14, 255)
            return mix(pixel, (58, 36, 26, 255), 0.45) if cloud[y][x] < 0.47 and not edge else black
        if crack or (not end and y % 4 == 2 and fine[y][x] > 0.45):
            return (13, 12, 14, 255)
        if gap(x, y - 1) and fine[y][x] > 0.35:  # the upper edge of a billet holds ash
            return ASH[2]
        return mix(black, (150, 158, 176, 255), 0.16)
    return per_pixel(tone)


def charcoal_hot() -> Image.Image:
    """Just burnt out: the lumps under a crust of white ash, embers in the joints between them."""
    plain, fine, cloud = paint_charcoal(), noise('hot heap'), smooth('hot heap crust')
    dark = CHARCOAL['0']

    def tone(x, y):
        pixel = plain.getpixel((x, y))
        if pixel == dark:
            return EMBER['O'] if fine[y][x] > 0.86 else EMBER['o'] if fine[y][x] > 0.62 else EMBER['R'] if fine[y][x] > 0.3 else EMBER['r']
        return mix(pixel, ASH[1 + int(fine[y][x] * 2.99)], 0.78) if cloud[y][x] < 0.5 else pixel
    return per_pixel(tone)


# ---- what is in the crucible: grey, tinted by ChargeLook

def grey(value: float, alpha: int = 255) -> tuple[int, int, int, int]:
    level = max(0, min(255, round(value)))
    return level, level, level, alpha


def charge_stone() -> Image.Image:
    """Broken rock: flat facets with hard edges, no shine."""
    rng = Random('broken rock')
    points = [(rng.uniform(0, 16), rng.uniform(0, 16), rng.choice((150, 178, 204, 228))) for _ in range(22)]
    fine = noise('broken rock grain')

    def tone(x, y):
        near = sorted((min(abs(x - px), 16 - abs(x - px)) ** 2 + min(abs(y - py), 16 - abs(y - py)) ** 2, shade) for px, py, shade in points)
        edge = math.sqrt(near[1][0]) - math.sqrt(near[0][0]) < 0.7
        return grey((92 if edge else near[0][1]) + (fine[y][x] - 0.5) * 26)
    return per_pixel(tone)


def charge_coal() -> Image.Image:
    """Charcoal sticks: the left half with the grain across, the right half with it up and down; glossy splits."""
    fine = noise('coal stick')
    across = (74, 30, 52, 96, 38, 24, 62, 44, 84, 28, 56, 34, 70, 26, 48, 40)

    def tone(x, y):
        value = across[y if x < 8 else (x * 2) % 16] + (fine[y][x] - 0.5) * 16
        return (round(value * 0.92), round(value * 0.94), round(value * 1.08) % 256, 255)
    return per_pixel(tone)


def charge_bead() -> Image.Image:
    """A round drop of metal filling the sheet: dark rim, lit shoulder, a white glint."""
    def tone(x, y):
        dx, dy = (x - 7.5) / 8, (y - 7.5) / 8
        d = math.hypot(dx, dy)
        glint = math.hypot(x - 5, y - 4.4)
        if glint < 2.3:
            return grey(255)
        return grey(238 - 62 * (dx + dy) - 70 * max(0, d - 0.55) * 2)
    return per_pixel(tone)


def ripple(frame: int, frames: int, x: int, y: int) -> float:
    turn = 2 * math.pi * frame / frames
    a, b = 2 * math.pi * x / 16, 2 * math.pi * y / 16
    return math.sin(a + b + 0.9 * math.sin(a - turn) + turn) + 0.6 * math.sin(2 * b - a + 1.3 * math.sin(b + turn))


def charge_melt(frames: int = 8) -> Image.Image:
    """A liquid sheet: broad soft swells that drift. No lines, no edges."""
    sheet = Image.new('RGBA', (16, 16 * frames))
    for frame in range(frames):
        for y in range(16):
            for x in range(16):
                wave = ripple(frame, frames, x, y)
                sheet.putpixel((x, frame * 16 + y), grey(255 if wave > 0.3 else 243 if wave > -0.6 else 228))
    return sheet


def charge_glint(frames: int = 8) -> Image.Image:
    """The bright reflections on that sheet, in step with it; drawn on top in a colour close to white."""
    sheet = Image.new('RGBA', (16, 16 * frames), CLEAR)
    for frame in range(frames):
        for y in range(16):
            for x in range(16):
                if ripple(frame, frames, x, y) > 1.12:
                    sheet.putpixel((x, frame * 16 + y), grey(255))
    return sheet


def charge_frozen() -> Image.Image:
    """Metal that set in the pot: ridges of crystal running in from the edge to a dark shrinkage pit, a tide ring half way."""
    fine = noise('frozen skin')

    def tone(x, y):
        dx, dy = x - 7.5, y - 7.5
        d, turn = math.hypot(dx, dy), math.atan2(dy, dx)
        if d < 2.5:
            return grey(22 if d < 1.7 else 44)
        if d < 3.5:
            return grey(104 if dx + dy < 0 else 244)
        ridge = math.sin(9 * turn + 0.35 * d)
        level = 236 if ridge > 0.5 else 184 if ridge < -0.5 else 214
        if 5.3 < d < 6.2:
            level *= 0.62
        return grey(level + (fine[y][x] - 0.5) * 8)
    return per_pixel(tone)


def charge_frozen_rim() -> Image.Image:
    """The edge that set first, standing above the rest: bright, with tide lines."""
    fine = noise('frozen rim')
    return per_pixel(lambda x, y: grey((250, 222, 236, 176)[(y + x // 7) % 4] + (fine[y][x] - 0.5) * 12))


def build() -> dict[str, Image.Image]:
    cold, lining, brick = build_blocks(), base(), materials()
    made: dict[str, Image.Image] = {}
    for name in ('kiln_side', 'kiln_top', 'kiln_front', 'crucible_furnace_side', 'crucible_furnace_front', 'crucible_furnace_top', 'crucible_furnace_top_open'):
        made |= {f'hearth/{name}_{step}': heated(cold[name], step) for step in GLOW}
    for name, img in (('kiln_inside', lining['kiln_inside']), ('soot_brick', brick['soot_brick'])):
        made |= {f'hearth/{name}_{step}': glowing(img, step) for step in GLOW}
    # The pot is a shade darker than what is in it, or a melt could not be told from the clay around it.
    made |= {f'hearth/crucible_inside_{step}': glowing(smoked(lining['crucible_inside'], 0.25), step if step < 3 else step - 1) for step in GLOW}
    dead = [(112, 104, 98, 255), (88, 80, 76, 255), (66, 59, 57, 255), (46, 41, 41, 255), (30, 26, 27, 255)]
    made |= {
        'hearth/flames': flames(), 'hearth/ash': ash(), 'hearth/ember_specks': specks(), 'hearth/dead_embers': bed_of(dead, 'dead embers'),
        'hearth/charcoal_hot': charcoal_hot(),
        'fire/charge_stone': charge_stone(), 'fire/charge_coal': charge_coal(), 'fire/charge_bead': charge_bead(),
        'fire/charge_melt': charge_melt(), 'fire/charge_glint': charge_glint(), 'fire/charge_frozen': charge_frozen(), 'fire/charge_frozen_rim': charge_frozen_rim(),
    }
    for stage in range(3):
        side = wood(stage, False)
        made[f'hearth/firewood_side_{stage}'] = side
        made[f'hearth/firewood_end_{stage}'] = wood(stage, True)
        made[f'hearth/firewood_top_{stage}'] = transpose(side) if stage < 2 else dusted(transpose(side), 'clamp top', 0.56)
    return made


def main() -> None:
    made = build()
    for name, img in made.items():
        save(img, BLOCK / f'{name}.png')
        if img.height > 16:
            (BLOCK / f'{name}.png.mcmeta').write_text(json.dumps({'animation': {'frametime': 3 if 'flames' in name else 6}}, indent=2) + '\n', encoding='utf-8')
    save(atlas([(name.split('/')[1], img.crop((0, 0, 16, 16))) for name, img in made.items()], scale=8), PREVIEW / 'atlas_workshop.png')
    print(f'{len(made)} textures; atlas {(PREVIEW / "atlas_workshop.png").relative_to(ROOT).as_posix()}')


if __name__ == '__main__':
    main()

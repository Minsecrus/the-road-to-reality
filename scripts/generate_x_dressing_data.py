"""Ore dressing (docs/019 三、选矿): recipes, models, loot, tags, translations.

Separation rules live in code (com.trtr.process.Dressing / Roasting). Block models are built with
scripts/model_kit/mech.py; their textures come from scripts/paint_upgrade_mech_textures.py.
"""
import json

from model_kit.fire import Model
from model_kit.mech import (Band, Beam, Boards, Coil, Shape, Shift, facing_states, item_from_block, key, states, variant)
from trtr_gen import ROOT, drops_self, item_model, layered_item_model, shaped, shapeless, tag, unlock, write


def lang(translations, keep_existing=()):
    """translations: key -> (zh_cn, en_us). Keys listed in keep_existing are only added when missing
    (substance names that another module may already have translated)."""
    for index, locale in enumerate(['zh_cn', 'en_us']):
        path = f'assets/trtr/lang/{locale}.json'
        target = ROOT / path
        content = json.loads(target.read_text(encoding='utf-8')) if target.exists() else {}
        for key, values in translations.items():
            if key in keep_existing and key in content:
                continue
            content[key] = values[index]
        write(path, content)


# ---- items
# Tailings are told apart by composition: DressingClient tints the grey heap with ProductForm.tintOfLoose.
layered_item_model('tailings', 'tailings', 'tailings_outline')
for name in ['flotation_reagent', 'gold_pan', 'hand_lodestone']:
    item_model(name)

OAK, DARK, WET, IRON, CAST = 'mech_oak', 'mech_dark', 'mech_wet', 'mech_iron', 'mech_cast'
CENTRE = (8, 8)
ONLY_UP = ('down', 'north', 'south', 'east', 'west')

# ---- hand devices
# Stone-topped table with a low rim; the picked-out waste piles up in a corner (state `waste`).
for waste in range(3):
    m = Shape('ore_sorting_table' + (f'_waste_{waste}' if waste else ''), 'ore_sorting_table_top')
    for x in (1, 13):
        for z in (1, 13):
            m.box((x, 0, z), (x + 2, 10, z + 2), Beam(OAK, 'y'))
    m.box((3, 3, 1.5), (13, 4.5, 2.5), Beam(OAK, 'x'))
    m.box((3, 3, 13.5), (13, 4.5, 14.5), Beam(OAK, 'x'))
    m.box((1.5, 5, 3), (2.5, 6.5, 13), Beam(OAK, 'z'))
    m.box((13.5, 5, 3), (14.5, 6.5, 13), Beam(OAK, 'z'))
    m.box((1, 10, 1), (15, 11.5, 15), 'ore_sorting_table_top', faces={'down': Boards('mech_oak_boards', 'x')})
    for z in (0, 15):
        m.box((0, 9.5, z), (16, 12.5, z + 1), Beam(OAK, 'x'))
    for x in (0, 15):
        m.box((x, 9.5, 1), (x + 1, 12.5, 15), Beam(OAK, 'z'))
    lumps = [((10.5, 11.5, 2), (13, 13.5, 4.5)), ((8.5, 11.5, 1.5), (10.5, 12.7, 3.5)), ((12, 11.5, 4.8), (14, 13, 6.8)),
             ((9, 11.5, 4), (11.5, 12.9, 6)), ((11, 13.2, 3), (12.8, 14.6, 5)), ((6.5, 11.5, 3), (8.2, 12.5, 4.8)),
             ((12.4, 11.5, 7.2), (14.2, 12.6, 9))]
    for a, b in lumps[:(0, 3, 7)[waste]]:
        m.box(a, b, 'mech_stone')
    m.save()
states('ore_sorting_table', {f'waste={waste}': variant('ore_sorting_table' + (f'_waste_{waste}' if waste else '')) for waste in range(3)})
item_from_block('ore_sorting_table')

# Hollowed boulder with a pestle standing in the meal.
m = Shape('ore_mortar', 'ore_mortar_side')
m.disc('y', CENTRE, 10, 0, 2, 'ore_mortar_side', 'ore_mortar_side')
m.tube('y', CENTRE, 12, 8, 2, 10, 'mech_mortar_rim', 'ore_mortar_side', 'mech_mortar_bowl')
m.box((4, 2, 4), (12, 3.6, 12), 'mech_mortar_meal', skip=ONLY_UP)
m.box((7, 3, 6.5), (9.4, 13.5, 8.9), Beam(CAST, 'y'), rot=('z', -22.5, (8, 3, 8)))
m.box((6.6, 3, 6.1), (9.8, 5.5, 9.3), Beam(CAST, 'y'), rot=('z', -22.5, (8, 3, 8)))
m.save()
states('ore_mortar', {'': variant('ore_mortar')})
item_from_block('ore_mortar')

# The trough runs north (FACING is the way the water goes): boards, braces, five riffles with black sand behind them.
m = Shape('ore_sluice', 'mech_wet_boards')
m.box((1.5, 1, 0), (14.5, 2, 16), 'ore_sluice')
for x, outside in ((0, 'west'), (14.5, 'east')):
    m.box((x, 1, 0), (x + 1.5, 8, 16), Boards('mech_wet_boards', 'z'))
for z in (2, 12):
    m.box((0.5, 0, z), (15.5, 1, z + 2), Beam(DARK, 'x'))
    for x in (-0.4, 15.2):
        m.box((x, 0.1, z + 0.3), (x + 1.2, 7, z + 1.7), Beam(DARK, 'y'))
for i in range(5):
    z = 0.6 + 3.2 * i
    m.box((1.5, 2, z), (14.5, 3.2, z + 1), Beam(OAK, 'x'))
    m.box((1.5, 2, z + 1), (14.5, 2.5, z + 1.8), 'mech_black_sand')
m.save()
facing_states('ore_sluice')
item_from_block('ore_sluice')

# Two crossed courses of billets under a stepped heap of ore.
for lit in (False, True):
    suffix = '_lit' if lit else ''
    fuel, glow = ('mech_ember', 11) if lit else (OAK, 0)
    m = Shape('roast_heap' + suffix, 'roast_heap_top' + suffix)
    for i, z in enumerate((0.5, 3.6, 6.7, 9.8, 12.9)):
        m.box((0.2 if i % 2 else 0, 0, z), (16 - (0 if i % 2 else 0.3), 2.6, z + 2.6), Beam(fuel, 'x', 3 * i), glow=glow)
    for i, x in enumerate((1, 4.3, 7.6, 10.9)):
        m.box((x, 2.6, 0.3), (x + 3, 5.2, 15.7), Beam(fuel, 'z', 4 * i), glow=glow)
    side, top = 'roast_heap_side' + suffix, 'roast_heap_top' + suffix
    m.box((1, 5.2, 1), (15, 8.4, 15), Shift(side, 0, -3), faces={'up': top, 'down': top})
    m.box((2.5, 8.4, 3), (13.5, 10.8, 13.5), Shift(side, 3, -4), faces={'up': top})
    m.box((5, 10.8, 4.5), (12, 12.6, 11), Shift(side, 5, -3), faces={'up': top})
    for a, b in (((0.3, 5.2, 4), (1, 7, 7)), ((8, 5.2, 0.2), (11, 6.8, 1)), ((3, 5.2, 15), (6, 7.4, 15.8)), ((15, 5.2, 8), (15.7, 7.2, 12))):
        m.box(a, b, Shift(side, 1, -3), faces={'up': top})
    m.save()
states('roast_heap', {'lit=false': variant('roast_heap'), 'lit=true': variant('roast_heap_lit')})
item_from_block('roast_heap')

# ---- powered machines: the north side of each model looks at the player
# Two stone runners on one axle roll round a stone pan.
m = Shape('edge_runner_mill', 'mech_stone')
m.disc('y', CENTRE, 16, 0, 2.6, 'mech_pan_floor', 'mech_stone')
m.tube('y', CENTRE, 16, 14, 2.6, 5, 'mech_stone', 'mech_stone', 'mech_stone')
m.log('y', 2.6, 16, size=4, wood=DARK)
m.hoop('y', 4, 12.5, 14)
for x in (2, 11):
    m.disc('x', CENTRE, 10, x, x + 3, 'mech_runner_face', 'mech_stone')
m.box((0, 7, 7), (16, 9, 9), Beam(IRON, 'x'))
m.box((5.8, 6.3, 5.8), (10.2, 9.7, 10.2), Beam(DARK, 'y'))
m.box((5, 2.6, 2.5), (6, 6, 4.5), Beam(OAK, 'y'))
m.box((10, 2.6, 11.5), (11, 6, 13.5), Beam(OAK, 'y'))
m.box((5, 6, 3), (6, 7, 8), Beam(OAK, 'z'))
m.box((10, 6, 8), (11, 7, 13), Beam(OAK, 'z'))
m.save()
facing_states('edge_runner_mill', toward_player=True)
item_from_block('edge_runner_mill')

# Two flywheels either side of a V of toothed plates; broken rock lies in the mouth.
# Running, the jaw is shut on the rock, its open position still showing, and the flywheels' arms run together.
for suffix in ('', '_running'):
    m = Shape('jaw_crusher' + suffix, 'mech_cast_boards')
    for z in (2, 11):
        m.box((1.6, 0, z), (14.4, 2, z + 3), Beam(CAST, 'x'))
    for x in (2.5, 12):
        m.box((x, 2, 2), (x + 1.5, 14, 14), 'mech_iron_boards')
    m.box((4, 6, 2), (12, 14, 3.5), 'mech_iron_boards', faces={'south': 'mech_jaw_plate'})
    m.box((3.9, 14, 1.6), (12.1, 15, 3.2), Beam(CAST, 'x'))
    m.box((4, 2, 12.5), (12, 11, 14), 'mech_iron_boards')

    def jaw(open_by):
        m.box((4.1, 3, 6.2), (11.9, 14.5, 7.6), 'mech_iron_boards', faces={'north': 'mech_jaw_plate', 'up': Beam(IRON, 'x')},
              rot=('x', open_by, (8, 3, 7)))

    if suffix:
        jaw(0)
        with m.ghost():
            jaw(22.5)
    else:
        jaw(22.5)
    m.box((4, 2, 3.6), (12, 3, 12.5), 'mech_ore', skip=('down',))
    m.box((5, 3, 2.4), (8, 4.6, 5), 'mech_ore')
    m.box((8.5, 3, 3), (11, 4.2, 5.5), Shift('mech_ore', 5, 3))
    m.box((6.5, 2, 0.8), (10, 3.2, 2), Shift('mech_ore', 2, 6))
    for lo, hi in ((0, 2), (14, 16)):
        m.ring('x', CENTRE, 5.4, 7.6, lo + 0.2, hi - 0.2, 'look/spin/mech_cast' if suffix else CAST)
        if suffix:
            m.disc('x', CENTRE, 12, lo + 0.6, hi - 0.6, 'look/spin_arms', 'look/spin_arms')
        else:
            m.rays('x', CENTRE, -0.8, 0.8, 1.5, 5.6, lo + 0.5, hi - 0.5, CAST, count=4)
        m.disc('x', CENTRE, 4, lo, hi, 'mech_iron_round', Beam(IRON, 'x'))
    m.save()
facing_states('jaw_crusher', {(('running', False),): 'jaw_crusher', (('running', True),): 'jaw_crusher_running'}, toward_player=True)
item_from_block('jaw_crusher')

# Riveted drum on trunnions with a girth gear and a bolted hatch.
m = Shape('ball_mill', 'mech_iron_boards')
for x in (0, 13.5):
    m.box((x, 0, 3), (x + 2.5, 3, 13), 'mech_stone')
    m.box((x + 0.3, 3, 5), (x + 2.2, 8.5, 11), Beam(CAST, 'y'), faces={'east': 'mech_cast_boards', 'west': 'mech_cast_boards'})
m.box((2.5, 0, 4), (13.5, 1, 12), Boards('mech_dark_boards', 'x'))
m.log('x', 0, 16, size=4, wood=IRON)
m.disc('x', CENTRE, 12, 3, 13, 'mech_drum_end', 'mech_iron_boards')
m.disc('x', CENTRE, 14, 3.6, 5.4, 'mech_drum_end', Band(CAST, 'x'))
m.rays('x', CENTRE, -0.8, 0.8, 6.5, 7.8, 3.8, 5.2, CAST, count=16, along='w')
m.hoop('x', 12, 11.6, 12.8, metal=CAST, grow=0.4)
m.box((6.4, 5.6, 1.6), (10.2, 9.8, 2.2), 'mech_cast_boards')
m.box((8, 7.5, 1.1), (9, 8.5, 1.6), Beam(IRON, 'z'))
m.save()
facing_states('ball_mill', toward_player=True)
item_from_block('ball_mill')

# Shallow round tub: the sand settles in rings round the cone, brushes sweep it, the tail runs out at the notch.
m = Shape('buddle', 'mech_wet_boards')
m.disc('y', CENTRE, 14, 0, 2.6, 'mech_buddle_bed', 'mech_buddle_staves')
m.tube('y', CENTRE, 16, 14, 0, 5, 'mech_oak_round', 'mech_buddle_staves', 'mech_buddle_staves')
m.hoop('y', 16, 1.4, 2.6, grow=0.1, hollow=True)
m.disc('y', CENTRE, 8, 2.6, 3.6, 'mech_buddle_bed', 'mech_black_sand')
m.disc('y', CENTRE, 4, 3.6, 4.6, 'mech_black_sand', 'mech_black_sand')
m.log('y', 4.6, 16, size=4, wood=OAK)
m.hoop('y', 4, 10.6, 12)
m.box((1.5, 7.5, 7.2), (14.5, 9, 8.8), Beam(DARK, 'x'))
m.box((7.2, 9, 1.5), (8.8, 10.5, 14.5), Beam(DARK, 'z'))
for x in (2, 12.5):
    m.box((x, 3.2, 7.5), (x + 1.5, 7.5, 8.5), 'mech_canvas')
for z in (2, 12.5):
    m.box((7.5, 3.2, z), (8.5, 9, z + 1.5), 'mech_canvas')
m.box((6, 2, -0.6), (10, 3, 0.4), Boards('mech_wet_boards', 'z'))
m.box((6.5, 3, -0.8), (9.5, 3.4, 1.05), 'mech_pale_sand')
m.save()
facing_states('buddle', toward_player=True)
item_from_block('buddle')

# Hutch in two halves: ore on a copper sieve in front, the plunger that heaves the water behind.
m = Shape('ore_jig', 'mech_oak_boards')
for z in (1, 13.5):
    m.box((1, 0.5, z), (15, 11, z + 1.5), Boards('mech_wet_boards', 'x'))
for x in (1, 13.5):
    m.box((x, 0, 2.5), (x + 1.5, 11, 13.5), Boards('mech_wet_boards', 'z'))
m.box((2.5, 1, 9), (13.5, 11, 10), Boards('mech_wet_boards', 'x'))
for x in (0.5, 13.5):
    for z in (0.5, 13.5):
        m.box((x, 0, z), (x + 2, 12, z + 2), Beam(OAK, 'y'))
m.box((2.5, 7, 2.5), (13.5, 10, 9), 'mech_jig_bed', skip=ONLY_UP)
m.box((2.5, 7, 10), (13.5, 9, 13.5), 'mech_water', skip=ONLY_UP)
m.box((3.5, 7.5, 10.4), (12.5, 9.5, 13.1), Boards('mech_dark_boards', 'x'))
m.box((7, 9.5, 11), (9, 16, 12.5), Beam(IRON, 'y'))
for x in (0.7, 13.8):
    m.box((x, 12, 6), (x + 1.5, 16, 8), Beam(OAK, 'y'))
    m.box((x, 10.95, 2.5), (x + 1.5, 12, 13.5), Beam(OAK, 'z'))
m.box((2.2, 14, 6.2), (13.8, 15.5, 7.8), Beam(IRON, 'x'))
m.box((7.2, 13.7, 3), (8.8, 15.2, 13), Beam(OAK, 'z'))
m.box((5.5, 4, 0.2), (10.5, 5, 1), Beam(DARK, 'x'))
m.box((6, 5, 0.4), (10, 8.5, 1), Boards('mech_dark_boards', 'y'))
m.save()
facing_states('ore_jig', toward_player=True)
item_from_block('ore_jig')

# Riffled deck on rocking legs: ore fans out from the feed box into bands, the head motion sits at the left end.
m = Shape('shaking_table', 'mech_oak_boards')
for x in (4, 13):
    for z in (2, 12):
        m.box((x, 0, z), (x + 2, 7, z + 2), Beam(OAK, 'y'))
    m.box((x + 0.3, 4, 4), (x + 1.7, 5.5, 12), Beam(OAK, 'z'))
m.box((3, 7, 1.5), (16, 8.4, 14.5), Boards('mech_oak_boards', 'x'))
m.box((3, 8.4, 1.5), (16, 9.4, 14.5), 'mech_table_deck', faces={
    'north': Beam(OAK, 'x'), 'south': Beam(OAK, 'x'), 'east': Beam(OAK, 'z'), 'west': Beam(OAK, 'z')})
m.box((3, 9.4, 13.5), (16, 11, 14.5), Beam(OAK, 'x'))
for i, z in enumerate((3, 5, 7, 9, 11)):
    m.box((3.5, 9.4, z), (7.5 + 1.7 * i, 9.9, z + 0.6), Beam(DARK, 'x'))
m.box((3.5, 9.4, 11.8), (6.5, 12.4, 13.4), Beam(OAK, 'x'))
m.box((3.8, 12.4, 12.1), (6.2, 12.6, 13.1), 'mech_ore')
m.box((3, 4.6, 0), (16, 5.4, 1.6), Boards('mech_wet_boards', 'x'))
m.box((3, 5.4, 0), (16, 6.8, 0.5), Beam(WET, 'x'))
m.box((0, 0, 4), (3, 5, 12), 'mech_cast_boards')
m.disc('x', CENTRE, 8, 0.4, 2, 'mech_flange', Band(CAST, 'x'))
m.log('x', 0, 0.4, size=4, wood=IRON)
m.box((2, 7.2, 9), (4, 8.2, 10), Beam(IRON, 'x'))
m.save()
facing_states('shaking_table', toward_player=True)
item_from_block('shaking_table')

# Cell brimming with mineral froth, impeller hung from a bridge, froth lip and launder in front.
m = Shape('flotation_cell', 'mech_oak_boards')
m.box((1, 0.4, 3), (15, 1.5, 15), Boards('mech_dark_boards', 'x'))
m.box((1, 1.5, 3), (15, 11, 4.5), Boards('mech_oak_boards', 'x'))
m.box((1, 1.5, 13.5), (15, 12.5, 15), Boards('mech_oak_boards', 'x'))
for x in (1, 13.5):
    m.box((x, 1.5, 4.5), (x + 1.5, 12.5, 13.5), Boards('mech_oak_boards', 'z'))
for x in (0.5, 13.7):
    for z in (2.7, 13.5):
        m.box((x, 0, z), (x + 1.8, 13, z + 1.8), Beam(DARK, 'y'))
m.box((2.5, 9, 4.5), (13.5, 11.6, 13.5), 'mech_froth')
for a, b in (((3, 11.6, 5), (6, 12.6, 8)), ((9, 11.6, 9.5), (12.5, 13, 13)), ((8.5, 11.6, 4.5), (11.5, 12.3, 6.5)), ((3.5, 11.6, 10), (6, 12.3, 12.5))):
    m.box(a, b, Shift('mech_froth', 3, 2))
m.box((3, 9.5, 2.4), (13, 11.8, 4.5), Shift('mech_froth', 1, 5))
m.box((4, 6.4, 2.3), (6, 9.5, 3), Shift('mech_froth', 7, 3))
m.box((9.5, 7.4, 2.3), (11.5, 9.5, 3), Shift('mech_froth', 2, 9))
m.box((1, 3, 0.4), (15, 4, 3), Boards('mech_wet_boards', 'x'))
m.box((1, 4, 0.4), (15, 6.4, 1.2), Beam(WET, 'x'))
for x in (1, 14.2):
    m.box((x, 4, 1.2), (x + 0.8, 6.4, 3), Beam(WET, 'z'))
m.box((1.8, 4, 1.2), (14.2, 5.4, 3), Shift('mech_froth', 0, 8), skip=ONLY_UP)
for x in (1, 13.5):
    m.box((x, 12.5, 7), (x + 1.5, 14, 11), Beam(OAK, 'z'))
m.box((0.5, 14, 7.5), (15.5, 15.6, 10.5), Beam(OAK, 'x'))
m.log('y', 10, 16, size=4, wood=IRON, centre=(8, 8))
m.save()
facing_states('flotation_cell', toward_player=True)
item_from_block('flotation_cell')

# Copper-wound drum under a feed hopper; magnetic grains leave on one chute, the rest on the other.
m = Shape('magnetic_separator', 'mech_iron_boards')
for x in (0, 14):
    m.box((x, 0, 2), (x + 2, 11, 14), 'mech_iron_boards')
m.box((2, 0, 2), (14, 1.5, 14), 'mech_iron_boards')
m.disc('x', CENTRE, 10, 2, 14, 'mech_iron_round', Coil('mech_copper_coil', 'x'))
for x in (2, 7.4, 12.8):
    m.hoop('x', 10, x, x + 1.2, metal=CAST, grow=0.35)
m.log('x', -0.2, 16.2, size=4, wood=IRON)
for z, angle in ((3.5, 22.5), (11.5, -22.5)):
    m.box((2, 11, z), (14, 16.4, z + 1), 'mech_iron_boards', rot=('x', angle * -1, (8, 11.5, z + 0.5)))
for x in (1.4, 13.6):
    m.box((x, 11, 2.6), (x + 1, 15.6, 13.4), 'mech_iron_boards')
m.box((2.4, 12.6, 4), (13.6, 13.6, 12), 'mech_ore', skip=ONLY_UP)
for x, load in ((2, 'mech_black_sand'), (8.6, 'mech_pale_sand')):
    m.box((x, 1.5, -0.4), (x + 5.4, 2.5, 5), 'mech_iron_boards')
    for side in (0, 4.7):
        m.box((x + side, 2.5, -0.4), (x + side + 0.7, 4, 4), Beam(CAST, 'z'))
    m.box((x + 0.7, 2.5, 0.2), (x + 4.7, 3.4, 5), load)
m.save()
facing_states('magnetic_separator')
item_from_block('magnetic_separator')

# ---- recipes
shaped('ore_sorting_table', ['PPP', 'S S'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
shaped('ore_mortar', ['C C', ' C '], {'C': 'minecraft:cobblestone'})
shaped('ore_sluice', ['P P', 'PSP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=2)
shaped('gold_pan', ['P P', ' P '], {'P': '#minecraft:planks'})
shapeless('roast_heap', ['firewood', 'firewood', 'firewood', 'minecraft:gravel'])
shaped('edge_runner_mill', ['M', 'G', 'C'], {'M': 'millstone_wheel', 'G': 'wooden_gear', 'C': 'cut_stone_slab'})
shaped('buddle', ['PGP', 'PPP'], {'P': '#minecraft:planks', 'G': 'wooden_gear'})
shaped('ore_jig', ['PSP', 'PGP'], {'P': '#minecraft:planks', 'S': 'sieve', 'G': 'wooden_gear'})
shaped('shaking_table', ['PPP', 'SGS'], {'P': '#minecraft:planks', 'S': 'minecraft:stick', 'G': 'wooden_gear'})
shapeless('flotation_cell', ['barrel', 'wooden_gear', 'wheel_paddle'])
shaped('jaw_crusher', ['I I', 'IGI', 'III'], {'I': 'minecraft:iron_ingot', 'G': 'wooden_gear'})
shaped('ball_mill', ['III', 'G I', 'III'], {'I': 'minecraft:iron_ingot', 'G': 'wooden_gear'})
shaped('magnetic_separator', ['CLC', 'I I', 'III'], {'C': 'minecraft:copper_ingot', 'L': 'hand_lodestone',
                                                      'I': 'minecraft:iron_ingot'})
write('data/trtr/recipe/dressing_reducing_pack.json', {'type': 'trtr:dressing_reducing_pack', 'category': 'misc'})
for recipe, ingredient in {
        'ore_sorting_table': 'malachite_chunk', 'ore_mortar': 'crushed_ore', 'ore_sluice': 'crushed_ore',
        'gold_pan': 'crushed_ore', 'roast_heap': 'firewood', 'edge_runner_mill': 'millstone_wheel',
        'buddle': 'wooden_gear', 'ore_jig': 'wooden_gear', 'shaking_table': 'wooden_gear', 'flotation_cell': 'flotation_reagent',
        'jaw_crusher': 'minecraft:iron_ingot', 'ball_mill': 'minecraft:iron_ingot', 'magnetic_separator': 'hand_lodestone',
        'dressing_reducing_pack': 'crushed_ore'}.items():
    unlock(recipe, ingredient)

# ---- loot and tags
WOODEN = ['ore_sorting_table', 'ore_sluice', 'buddle', 'ore_jig', 'shaking_table', 'flotation_cell']
STONY = ['ore_mortar', 'edge_runner_mill', 'jaw_crusher', 'ball_mill', 'magnetic_separator']
for name in WOODEN + STONY + ['roast_heap']:
    drops_self(name)
tag('block', 'mineable/axe', [f'trtr:{name}' for name in WOODEN], 'minecraft')
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in STONY], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:roast_heap'], 'minecraft')
# Whole ore chunks: what the sorting table, the crushers and the roast heap take. Other modules append theirs.
tag('item', 'ore_chunks', ['trtr:malachite_chunk', 'minecraft:raw_copper', 'trtr:tennantite_chunk'])

# ---- translations
SUBSTANCES = {
 'substance.trtr.chalcopyrite': ('黄铜矿', 'Chalcopyrite'), 'substance.trtr.pyrite': ('黄铁矿', 'Pyrite'),
 'substance.trtr.galena': ('方铅矿', 'Galena'), 'substance.trtr.sphalerite': ('闪锌矿', 'Sphalerite'),
 'substance.trtr.litharge': ('密陀僧', 'Litharge'), 'substance.trtr.zinc_oxide': ('氧化锌', 'Zinc Oxide'),
 'substance.trtr.magnetite': ('磁铁矿', 'Magnetite'),
}
t = {
 'item.trtr.tailings': ('尾矿', 'Tailings'), 'item.trtr.flotation_reagent': ('浮选药剂', 'Flotation Reagent'),
 'item.trtr.gold_pan': ('淘金盘', 'Gold Pan'), 'item.trtr.hand_lodestone': ('天然磁石', 'Lodestone'),
 'block.trtr.ore_sorting_table': ('分拣台', 'Ore Sorting Table'), 'block.trtr.ore_mortar': ('石臼', 'Stone Mortar'),
 'block.trtr.ore_sluice': ('溜槽', 'Sluice'), 'block.trtr.roast_heap': ('焙烧垛', 'Roast Heap'),
 'block.trtr.edge_runner_mill': ('石碾', 'Edge-Runner Mill'), 'block.trtr.jaw_crusher': ('颚式破碎机', 'Jaw Crusher'),
 'block.trtr.ball_mill': ('球磨机', 'Ball Mill'), 'block.trtr.buddle': ('圆池淘洗台', 'Buddle'),
 'block.trtr.ore_jig': ('跳汰机', 'Jig'), 'block.trtr.shaking_table': ('摇床', 'Shaking Table'),
 'block.trtr.flotation_cell': ('浮选槽', 'Flotation Cell'), 'block.trtr.magnetic_separator': ('电磁选机', 'Magnetic Separator'),
 'tooltip.trtr.grain.coarse': ('粒度：粗（碎矿）', 'Grain: coarse (crushed ore)'),
 'tooltip.trtr.grain.medium': ('粒度：中（矿砂）', 'Grain: medium (ore sand)'),
 'tooltip.trtr.grain.fine': ('粒度：细（矿粉）——每次湿法作业流失 8%', 'Grain: fine (ore flour) - loses 8% in every wet step'),
 'tooltip.trtr.hand_picked': ('已手选', 'Hand-picked'),
 'tooltip.trtr.tailings': ('选矿的轻产物，里面还有没收回的矿物，可以再选', 'The light product of dressing; still holds unrecovered mineral and can be treated again'),
 'tooltip.trtr.flotation_reagent': ('右键浮选槽加药，一份够浮选 8 份矿', 'Use on a flotation cell; one portion floats 8 portions of ore'),
 'tooltip.trtr.gold_pan': ('另一只手拿矿料，对着水右键：留 97% 的极重矿物（金、锡石、方铅矿），慢',
                           'Hold ore in the other hand and use on water: keeps 97% of the very heavy minerals (gold, cassiterite, galena); slow'),
 'tooltip.trtr.hand_lodestone': ('另一只手拿矿料右键：吸出磁铁矿，一次一份', 'Hold ore in the other hand and use: pulls out the magnetite, one portion at a time'),
 'tooltip.trtr.ore_sorting_table': ('拿整块矿右键：去掉 30% 的脉石，矿物损失 2%；每块只能选一次',
                                    'Use a whole ore chunk on it: sheds 30% of the gangue for 2% of the mineral; once per chunk'),
 'tooltip.trtr.ore_mortar': ('拿碎矿、精矿或尾矿右键：舂成细粒，一次一份', 'Use crushed ore, concentrate or tailings on it: pounds one portion to fine grain'),
 'tooltip.trtr.edge_runner_mill': ('400 W（一头牲口）：4 秒碾一份，出中粒', '400 W (one animal): mills a portion to medium grain every 4 seconds'),
 'tooltip.trtr.jaw_crusher': ('1.5 kW：1 秒碎一块整矿，出粗粒', '1.5 kW: crushes one ore chunk a second to coarse grain'),
 'tooltip.trtr.ball_mill': ('2 kW：2 秒磨一份，出细粒', '2 kW: grinds a portion to fine grain every 2 seconds'),
 'tooltip.trtr.ore_sluice': ('首尾相接铺成一条，槽头要有流水：重矿物留 92%、轻矿物留 20%（三节以上）；空手清理横档',
                             'Lay several in a line with flowing water at the head: keeps 92% heavy, 20% light (three or more); empty hand cleans the riffles'),
 'tooltip.trtr.buddle': ('200 W：重矿物留 95%，轻矿物留 8%', '200 W: keeps 95% heavy, 8% light'),
 'tooltip.trtr.ore_jig': ('300 W，接在凸轮轴侧面：重矿物留 96%，轻矿物留 6%', '300 W, beside a camshaft: keeps 96% heavy, 6% light'),
 'tooltip.trtr.shaking_table': ('500 W，接在凸轮轴侧面：97% / 3%；潜行空手右键调密度分界，可分开方铅矿与闪锌矿',
                                '500 W, beside a camshaft: 97% / 3%; sneak-use with an empty hand to move the density cut and part galena from sphalerite'),
 'tooltip.trtr.flotation_cell': ('800 W，要药剂，只收细粒：硫化矿物留 92%，其余留 6%',
                                 '800 W, needs reagent, fine grain only: keeps 92% of the sulfides and 6% of the rest'),
 'tooltip.trtr.magnetic_separator': ('挨着导线，500 W：磁性矿物留 95%，其余留 5%',
                                     'Next to a wire, 500 W: keeps 95% of the magnetic minerals and 5% of the rest'),
 'tooltip.trtr.roast_heap': ('放木柴和矿，露天点火：硫化矿自己烧，脱硫约 85%，放出大量二氧化硫。六格以内寸草不生，别挨着田',
                             'Stack firewood and ore, light it in the open: sulfide ore burns on its own sulfur, about 85% roasted, with clouds of sulfur dioxide. Nothing stays green within six blocks: keep it away from fields'),
 'message.trtr.sorting_already': ('这块矿已经选过了', 'This chunk has been picked over already'),
 'message.trtr.sorting_needs_chunk': ('碎了就看不清了：只有整块矿能手选', 'Too small to tell apart: only whole chunks can be picked by hand'),
 'message.trtr.mortar_needs_crushed': ('整块矿要先敲碎', 'Crush the chunk first'),
 'message.trtr.mortar_fine_already': ('已经是细粒了', 'It is fine already'),
 'message.trtr.pan_barren': ('盘底什么也没留下', 'Nothing stayed in the pan'),
 'message.trtr.shaking_table_cut': ('密度分界 %s', 'Density cut %s'),
 'message.trtr.dressing_needs_water': ('没有水：挨着水，或在旁边放一只装水的桶、槽', 'No water: stand it beside water, or put a vessel of water next to it'),
 'message.trtr.flotation_reagent': ('药剂够 %s 份矿', 'Reagent for %s portions'),
 'message.trtr.flotation_no_reagent': ('没有药剂', 'No reagent'),
 'message.trtr.sluice_cleaned': ('从横档里清出 %s 份精矿', 'Cleaned %s portions of concentrate out of the riffles'),
 'message.trtr.sluice_running': ('流水冲着 %s 节槽，槽头还有 %s 份料', 'Water runs down %s lengths of trough; %s portions wait at the head'),
 'message.trtr.sluice_dry': ('槽头引不到够用的水，或槽尾堵住了（%s 节，待洗 %s 份）',
                             'Not enough water at the head, or the foot is blocked (%s lengths, %s portions waiting)'),
 'message.trtr.magnet_on': ('电磁铁通着电', 'The magnet is energised'),
 'message.trtr.magnet_off': ('电磁铁没有电：要挨着通电的导线', 'The magnet has no current: it needs a live wire beside it'),
 'message.trtr.roast_heap_burning': ('垛正烧着', 'The heap is burning'),
 'message.trtr.roast_heap_empty': ('垛里还没有矿', 'There is no ore in the heap'),
 'message.trtr.roast_heap_needs_firewood': ('木柴不够：每 4 份矿要 1 份', 'Not enough firewood: one for every 4 portions of ore'),
 'message.trtr.roast_heap_needs_sky': ('堆烧要露天', 'A roast heap must stand under the open sky'),
 'message.trtr.roast_heap_time': ('还要烧 %s 秒', '%s seconds left to burn'),
 'message.trtr.roast_heap_status': ('垛里有 %s 份木柴，还没有矿', 'The heap holds %s firewood and no ore yet'),
}
lang({**t, **SUBSTANCES}, keep_existing=SUBSTANCES)
# ---- running: the moving parts of each machine are drawn blurred while its network turns (the magnet: on).
from trtr_gen import running_states  # noqa: E402

for name, moving in {'ball_mill': ['mech_drum_end', 'mech_cast_round'], 'edge_runner_mill': ['mech_runner_face', 'mech_dark_round'],
                     'shaking_table': ['mech_table_deck'], 'buddle': ['mech_buddle_bed'], 'ore_jig': ['mech_jig_bed', 'mech_water'],
                     'flotation_cell': ['mech_froth'], 'magnetic_separator': ['mech_cast_round', 'mech_black_sand', 'mech_pale_sand']}.items():
    running_states(name, moving)

print('Dressing data generated.')


# ================================================================ gaps: waste dump, hearth roaster, balls, reagent
from trtr_gen import block_loot, pool, state_is  # noqa: E402

# The waste-rock dump beside a sorting table is a layered heap like rubble (same models), counted as solid waste.
states('waste_rock_dump', {f'layers={layers}': variant(f'rubble_{layers}') for layers in range(1, 9)})
item_from_block('waste_rock_dump', 'rubble_3')
block_loot('waste_rock_dump', [pool('loose_stone', [state_is('waste_rock_dump', layers=layers)], count=layers) for layers in range(1, 9)])
tag('block', 'mineable/shovel', ['trtr:waste_rock_dump'], 'minecraft')
tag('block', 'waste/solid', ['trtr:waste_rock_dump', {'id': 'trtr:waste_rock', 'required': False}])

# Multiple-hearth roaster: a hooped brick drum of three hearths, each with its rabble doors; the shaft with the rabble arms is
# turned from below, ore goes in by the hopper, the gas leaves through the neck on top.
def hearth_roaster(running):
    m = Model('mech_bricks')
    m.box(0, 0, 0, 16, 1.25, 16, 'fire/cast_iron').cyl('y', 8, 8, 7.25, 1.25, 13.5, 'mech_bricks', ends='')
    for y in (1.25, 5, 9, 12.75):
        m.cyl('y', 8, 8, 7.5, y, y + 0.75, 'fire/wrought_iron', ends='' if y < 12 else 'b')
    m.cyl('y', 8, 8, 6.6, 13.5, 14, 'fire/cast_iron').tube('y', 8, 8, 2.75, 0.75, 14, 16, 'fire/cast_iron', inner='trim:black', rim='fire/steel', ends='b')
    m.cyl('y', 8, 8, 2, 14, 14.4, 'fire/embers' if running else 'trim:black', ends='b', glow=running)
    fire = 'fire/flames' if running else 'trim:black'
    for level, y in enumerate((2.5, 6.25, 10.25)):
        for side in 'news' if level != 1 else 'ns':
            lo, hi = (0.35, 0.9) if side in 'nw' else (15.1, 15.65)
            if side in 'ns':
                m.box(5.5, y, lo, 10.5, y + 2.25, hi, 'fire/cast_iron').box(6.25, y + 0.75, lo - 0.05, 9.75, y + 1.5, hi + 0.05, fire, only=side, glow=running)
                m.box(5, y + 0.25, lo - 0.1, 5.75, y + 2, hi + 0.1, 'trim:wrought')
            else:
                m.box(lo, y, 5.5, hi, y + 2.25, 10.5, 'fire/cast_iron').box(lo - 0.05, y + 0.75, 6.25, hi + 0.05, y + 1.5, 9.75, fire, only=side, glow=running)
    m.box(1.75, 14, 5.75, 4.75, 14.75, 10.25, 'fire/wrought_iron').box(1.25, 14.75, 5.25, 5, 16, 10.75, 'fire/wrought_iron', u='trim:black')
    m.box(5.5, 0.5, 14.5, 10.5, 4, 16, 'fire/cast_iron')  # the bevel gear case of the drive
    return m.cyl('z', 8, 2.5, 1.1, 15.5, 16, 'fire/steel_bright', cap='look/spin/fire/steel_disc' if running else 'fire/steel_disc', fit=True)


for running in (False, True):
    hearth_roaster(running).write('multiple_hearth_roaster' + ('_running' if running else ''))
states('multiple_hearth_roaster', {key({'facing': facing, 'running': running}): variant(
    'multiple_hearth_roaster' + ('_running' if running else ''), y=turn)
    for facing, turn in {'north': 0, 'east': 90, 'south': 180, 'west': 270}.items() for running in (False, True)})
item_from_block('multiple_hearth_roaster')
drops_self('multiple_hearth_roaster')
tag('block', 'mineable/pickaxe', ['trtr:multiple_hearth_roaster'], 'minecraft')

item_model('grinding_balls')
shaped('multiple_hearth_roaster', ['RPR', 'RSR', 'RGR'], {'R': 'refractory_bricks', 'P': 'cast_iron_pipe', 'S': 'iron_shaft', 'G': 'fire_grate'})
shaped('grinding_balls', ['BB', 'BB'], {'B': 'wrought_iron_bar'}, count=2)
# Flotation reagent (docs/019 flotation): rosin soap, boiled from pine resin and caustic soda; its chemistry is not unfolded.
shapeless('flotation_reagent', ['resin', 'resin', 'caustic_soda'], count=4)
for recipe, ingredient in {'multiple_hearth_roaster': 'refractory_bricks', 'grinding_balls': 'wrought_iron_bar',
                           'flotation_reagent': 'resin'}.items():
    unlock(recipe, ingredient)
lang({
    'block.trtr.waste_rock_dump': ('废石堆', 'Waste Rock Dump'),
    'block.trtr.multiple_hearth_roaster': ('多膛炉', 'Multiple-Hearth Roaster'),
    'item.trtr.grinding_balls': ('钢球', 'Grinding Balls'),
    'tooltip.trtr.multiple_hearth_roaster': ('500 W；硫化矿自己烧透，烟气从炉顶进烟道、气管去制酸',
                                             '500 W; sulfide ore burns through on its own, the gas leaves by the top into a flue or pipe for acid making'),
    'tooltip.trtr.grinding_balls': ('装进球磨机；一份磨 64 份料，磨下来的铁跟着成品拣出来', 'Charge into the ball mill; one lot grinds 64 portions, and the iron it loses is picked out with the product'),
    'message.trtr.grinding_balls': ('钢球还够磨 %s 份', 'Balls left for %s portions'),
    'message.trtr.hearth_roaster': ('炉里 %s 份 · 累计 SO₂ %s mol', '%s portions in the hearths · %s mol of SO₂ so far'),
    'substance.trtr.arsenopyrite': ('毒砂', 'Arsenopyrite'),
})
print('Dressing gaps generated.')

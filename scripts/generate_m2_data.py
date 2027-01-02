"""M2 fire and copper (docs/012): recipes, models, loot, tags, worldgen, translations."""
from model_kit.fire import Model, Solid, facing_states, item_looks, masonry, plain_states
from model_kit.states import apply, write_multipart
from trtr_gen import (FACING_ROTATION, block_item_model, block_loot, box, drops_self, item_model, lang, pool, shaped, shapeless, state_is,
                      tag, unlock, write)

SHAPES = ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']
TOOLS = SHAPES[1:]

# ---- recipes (all fit the 2x2 inventory grid)
# Sand or crushed sherds: either keeps the clay from cracking as it dries and fires (grog temper is as old as pottery).
tag('item', 'clay_temper', ['minecraft:sand', 'trtr:potsherd'])
shapeless('tempered_clay', ['minecraft:clay_ball'] * 3 + ['#trtr:clay_temper'], count=4)
shaped('raw_crucible', ['TT', 'TT'], {'T': 'tempered_clay'})
shaped('mold_blank', ['TT'], {'T': 'tempered_clay'})
shaped('kiln', ['SS', 'TT'], {'S': 'loose_stone', 'T': 'tempered_clay'})
shaped('firewood_stack', ['WW', 'WW'], {'W': 'firewood'})
shaped('stone_hammer', ['S ', 'RK'], {'S': 'loose_stone', 'R': 'rope', 'K': 'minecraft:stick'})
shaped('sieve', ['FF', 'KK'], {'F': 'plant_fiber', 'K': 'minecraft:stick'})
shaped('crucible_furnace', ['BB', 'CB'], {'B': 'minecraft:brick', 'C': 'crucible'})
shaped('bellows', ['LP', 'LK'], {'L': 'minecraft:leather', 'P': '#minecraft:planks', 'K': 'minecraft:stick'})
shaped('bellows_treadle', ['KR', 'PP'], {'K': 'minecraft:stick', 'R': 'rope', 'P': '#minecraft:planks'})
for tool in TOOLS:
    shaped(f'copper_{tool}', ['H ', 'RK'], {'H': f'copper_{tool}_head', 'R': 'rope', 'K': 'minecraft:stick'},
           kind='trtr:tool_assembly')
    unlock(f'copper_{tool}', f'copper_{tool}_head')
for recipe, ingredient in {'tempered_clay': 'minecraft:clay_ball', 'raw_crucible': 'tempered_clay',
                           'mold_blank': 'tempered_clay', 'kiln': 'tempered_clay', 'firewood_stack': 'firewood',
                           'stone_hammer': 'loose_stone', 'sieve': 'plant_fiber',
                           'crucible_furnace': 'crucible', 'bellows': 'minecraft:leather',
                           'bellows_treadle': 'bellows'}.items():
    unlock(recipe, ingredient)

# ---- item models
# malachite_chunk, crushed_ore, ore_concentrate and slag show what is in them: generate_x_zz_looks_data.py
for name in ['firewood', 'tempered_clay', 'raw_crucible', 'crucible', 'mold_blank', 'crude_copper', 'sieve']:
    item_model(name)
item_model('stone_hammer', parent='minecraft:item/handheld')
for shape in SHAPES:
    item_model(f'raw_{shape}_mold')
    item_model(f'{shape}_mold')
# Copper tools cast from another alloy show it; com.trtr.bronze.BronzeClient reports trtr:alloy.
ALLOYS = {0.25: 'arsenical', 0.5: 'bronze', 0.75: 'white_bronze'}
for tool in TOOLS:
    item_looks(f'copper_{tool}_head', 'alloy', {value: f'{alloy}_{tool}_head' for value, alloy in ALLOYS.items()})
    item_looks(f'copper_{tool}', 'alloy', {value: f'{alloy}_{tool}' for value, alloy in ALLOYS.items()},
               parent='minecraft:item/handheld')

# ---- block models and states

# What a block shows of its own state (docs/022, docs/056). Hearth surfaces: scripts/paint_workshop_textures.py.
# heat (block.Looks.HEAT): 0 cold, 1 hot without glowing, 2-6 dark red to yellow-white.
HEAT = range(7)


def warm(texture, heat):
    """A surface at a heat step: the cold texture, or its heated twin."""
    return texture if heat == 0 else f"hearth/{texture.split('/')[-1]}_{heat}"


def firewood_stack(stage):
    """Split billets lying north to south; the gaps of the painted ends and sides go into the block.
    stage: None unlit; 0 kindled, flames in the gaps; 1 half charred; 2 charred, shrunk apart and covered with ash."""
    side, end, top = ('firewood_stack_side', 'firewood_stack_end', 'fire/firewood_top') if stage is None else \
        [f'hearth/firewood_{part}_{stage}' for part in ('side', 'end', 'top')]
    look = {'n': end, 's': end, '*': side, 'u': top, 'd': top, 'in': 'trim:black' if stage is None else 'fire/embers' if stage < 2 else 'hearth/dead_embers',
            'in_n': end, 'in_s': end, 'in_e': side, 'in_w': side, 'in_u': top}
    pile = Solid(wood=look).fill(0, 0, 0, 16, 16, 16, 'wood')
    for c0, r0, c1, r1 in [(9, 0, 10, 11), (0, 5, 10, 6), (6, 5, 7, 11), (0, 11, 7, 12), (11, 6, 12, 11), (9, 10, 16, 11)]:
        pile.carve(16 - c1, 16 - r1, 0, 16 - c0, 16 - r0, 1)  # ends, front
        pile.carve(c0, 16 - r1, 15, c1, 16 - r0, 16)  # ends, back
    for r0, r1 in [(4, 5), (9, 11), (15, 16)]:
        pile.carve(0, 16 - r1, 1, 1, 16 - r0, 15).carve(15, 16 - r1, 1, 16, 16 - r0, 15)  # between the layers
    for x0, x1 in [(4, 5), (9, 11), (15, 16)]:
        pile.carve(x0, 15, 1, x1, 16, 15)  # between the billets on top
    if stage == 2:  # charcoal is half the size of the wood it came from: the top layer has sunk, pieces have broken off
        pile.carve(0, 15, 0, 16, 16, 16).carve(0, 13, 0, 4, 16, 6).carve(11, 14, 9, 16, 16, 16).carve(0, 12, 12, 2, 16, 16)
        pile.carve(5, 14, 0, 9, 16, 3).carve(13, 13, 0, 16, 16, 4)
        for z in (5, 10):
            pile.carve(0, 14, z, 16, 15, z + 1)
    model = Model(side, render='cutout' if stage == 0 else None).add(pile)
    if stage == 0:
        for x, z, w, y in [(4.5, 4, 6, 15), (10, 10.5, 7, 15), (13, 4, 4, 14.5)]:
            model.flame(x, z, w, y, y + w, 'hearth/flames')
    return model


firewood_stack(None).write('firewood_stack')
for stage in range(3):
    firewood_stack(stage).write(f'firewood_stack_char_{stage}')
write('assets/trtr/blockstates/firewood_stack.json', {'variants': {
    f'axis={axis},lit={lit}' + ('' if stage is None else f',char={stage}'): {
        'model': 'trtr:block/firewood_stack' + ('' if stage is None else f'_char_{stage}'), **({'y': 90} if axis == 'x' else {})}
    for axis in ['x', 'z'] for lit, stage in [('false', None), ('true', 0), ('true', 1), ('true', 2)]}})
block_item_model('firewood_stack')

# Green firewood (heat.GreenStackBlock): the same stack, dark with sap at the ends, paler once it is half dry.
def green_stack(half):
    end = 'green_firewood_stack_end' + ('_half' if half else '')
    side = 'firewood_stack_side' if half else 'green_firewood_stack_side'
    look = {'n': end, 's': end, '*': side, 'u': 'fire/firewood_top', 'd': 'fire/firewood_top', 'in': 'trim:black', 'in_n': end, 'in_s': end, 'in_e': side, 'in_w': side,
            'in_u': 'fire/firewood_top'}
    pile = Solid(wood=look).fill(0, 0, 0, 16, 16, 16, 'wood')
    for c0, r0, c1, r1 in [(9, 0, 10, 11), (0, 5, 10, 6), (6, 5, 7, 11), (0, 11, 7, 12), (11, 6, 12, 11), (9, 10, 16, 11)]:
        pile.carve(16 - c1, 16 - r1, 0, 16 - c0, 16 - r0, 1)
        pile.carve(c0, 16 - r1, 15, c1, 16 - r0, 16)
    for r0, r1 in [(4, 5), (9, 11), (15, 16)]:
        pile.carve(0, 16 - r1, 1, 1, 16 - r0, 15).carve(15, 16 - r1, 1, 16, 16 - r0, 15)
    return Model(side).add(pile)


for half in (False, True):
    green_stack(half).write('green_firewood_stack' + ('_half' if half else ''))
write('assets/trtr/blockstates/green_firewood_stack.json', {'variants': {
    f'axis={axis},half_dry={str(half).lower()}': {'model': 'trtr:block/green_firewood_stack' + ('_half' if half else ''), **({'y': 90} if axis == 'x' else {})}
    for axis in ['x', 'z'] for half in (False, True)}})
block_item_model('green_firewood_stack')
item_model('green_firewood')
shaped('green_firewood_stack', ['WW', 'WW'], {'W': 'green_firewood'})
unlock('green_firewood_stack', 'green_firewood')
block_loot('green_firewood_stack', [pool('green_firewood', count=4)])

# The recuperator (heat.HeatModule): fireclay pipes in a brick box, set on top of a kiln.
write('assets/trtr/models/block/recuperator.json', {'parent': 'minecraft:block/cube_column', 'textures': {
    'side': 'trtr:block/recuperator_side', 'end': 'trtr:block/recuperator_top'}})
write('assets/trtr/blockstates/recuperator.json', {'variants': {'': {'model': 'trtr:block/recuperator'}}})
block_item_model('recuperator')
shaped('recuperator', ['PR', 'RP'], {'P': 'ceramic_pipe', 'R': 'refractory_brick'})
unlock('recuperator', 'refractory_brick')
drops_self('recuperator')


def charcoal_kiln_model(is_open, lit, loaded):
    """Beehive brick charcoal kiln (docs/055 #47): stepped brick dome with closable front doorway and top vent."""
    side = warm('crucible_furnace_side', 2 if lit else 0)
    top = warm('kiln_top', 2 if lit else 0)
    inside = warm('fire/soot_brick', 3 if lit else 0)
    looks = masonry(side, side, top, 'fire/soot_brick')
    looks['hole'] = {'in': inside, 'glow': lit}
    looks['lining'] = {**looks['wall'], 'in': inside, 'in_n': inside, 'in_u': inside, 'glow': False}
    body = Solid(**looks).fill(0, 0, 0, 16, 11, 16, 'wall')
    body.fill(1, 11, 1, 15, 14, 15, 'wall').fill(3, 14, 3, 13, 16, 13, 'wall')
    body.well({(6, 9): (6, 9)}, 3, 'hole', 'lining')
    if is_open:
        body.front(4, 11, 1, 9, 6, 'hole', 'lining')
    model = Model('crucible_furnace_side', render='cutout' if lit and is_open else None).add(body)
    if not is_open:
        # Brick-and-iron kiln door latched over the mouth.
        model.box(3.5, 1, 0, 12.5, 10, 1.2, 'trim:wrought' if lit else 'crucible_furnace_front', hide='s')
        model.box(4.5, 3, -0.3, 11.5, 4, 0.2, 'trim:wrought').box(4.5, 7, -0.3, 11.5, 8, 0.2, 'trim:wrought')
    else:
        # Open door leaf swung against the right jamb.
        model.box(12.2, 1, -4.5, 13.4, 10, 0.5, 'crucible_furnace_front')
        if loaded:
            tex = 'hearth/charcoal_hot' if lit else 'firewood_stack_end'
            model.box(5, 1, 1.5, 11, 7, 6, tex)
        if lit:
            model.box(4.5, 1, 0.8, 11.5, 1.8, 5.5, 'fire/embers', only='un', glow=True)
            model.box(5, 1.5, 1.5, 11, 8, 1.5, 'hearth/flames', only='n', glow=True, n=('hearth/flames', [0, 0, 16, 16]))
    return model


ck_states = {}
for is_open in (False, True):
    for lit in (False, True):
        for loaded in (False, True):
            mname = 'charcoal_kiln' + ('_open' if is_open else '') + ('_lit' if lit else '') + ('_loaded' if loaded and is_open else '')
            ck_states[f'lit={str(lit).lower()},open={str(is_open).lower()},loaded={str(loaded).lower()}'] = mname
for mname, (is_open, lit, loaded) in {
    'charcoal_kiln': (False, False, False),
    'charcoal_kiln_lit': (False, True, False),
    'charcoal_kiln_open': (True, False, False),
    'charcoal_kiln_open_loaded': (True, False, True),
    'charcoal_kiln_open_lit': (True, True, False),
    'charcoal_kiln_open_lit_loaded': (True, True, True),
}.items():
    charcoal_kiln_model(is_open, lit, loaded).write(mname)
facing_states('charcoal_kiln', ck_states)
block_item_model('charcoal_kiln', 'charcoal_kiln_open')
shaped('charcoal_kiln', ['BTB', 'B B', 'BBB'], {'B': 'minecraft:brick', 'T': 'tempered_clay'})
unlock('charcoal_kiln', 'minecraft:brick')
drops_self('charcoal_kiln')
tag('block', 'mineable/pickaxe', ['trtr:charcoal_kiln'], 'minecraft')


def charcoal_heap(height, hot):
    """A slumped heap: the top steps in towards the middle, with a few loose lumps on the slopes.
    hot: a crust of white ash with embers in the joints. Cold: bare charcoal, the ash fallen to the foot."""
    coal = 'hearth/charcoal_hot' if hot else 'charcoal_heap'
    heap = Solid(coal={'*': coal}, ash={'*': 'hearth/ash'})
    for level, inset in enumerate([0] * (height - 3) + [1, 2, 4]):
        heap.fill(inset, level, inset, 16 - inset, level + 1, 16 - inset, 'coal')
    for x, z, w, d in [(1, 2, 3, 3), (11, 1, 4, 3), (12, 10, 3, 4), (2, 11, 4, 4), (6, 0, 3, 2)]:
        heap.fill(x, height - 3, z, x + w, height - 1, z + d, 'coal')
    if not hot:
        for x, z, w, d in [(0, 0, 4, 1), (7, 0, 6, 1), (0, 5, 1, 7), (15, 2, 1, 5), (15, 11, 1, 5), (3, 15, 8, 1)]:
            heap.fill(x, 0, z, x + w, 1, z + d, 'ash')
    return Model(coal).add(heap)


for count, height in {1: 6, 2: 11, 3: 16}.items():
    charcoal_heap(height, False).write(f'charcoal_heap_{count}')
    charcoal_heap(height, True).write(f'charcoal_heap_{count}_hot')
plain_states('charcoal_heap', {f'count={count},hot={hot}': f'charcoal_heap_{count}' + ('_hot' if hot == 'true' else '')
                               for count in [1, 2, 3] for hot in ['false', 'true']})
block_item_model('charcoal_heap', 'charcoal_heap_3')


def hearth(block, x0, x1, y0, y1, depth, ash):
    """What lies in a firebox: the overlays of a small furnace, as (when, model)."""
    wide, tall = x1 - x0, y1 - y0
    particle = 'hearth/dead_embers'
    for burning in (False, True):
        # Billets, their ends to the mouth.
        logs = Model(particle)
        end, side = ('hearth/firewood_end_1', 'hearth/firewood_side_1') if burning else ('firewood_stack_end', 'firewood_stack_side')
        d = tall * 0.44
        for i, (at, up, near) in enumerate([(0.02, 0, 0.6), (0.36, 0, 1.0), (0.69, 0, 0.5), (0.2, 1, 1.2), (0.53, 1, 0.8)][:3 if burning else 5]):
            x, y = x0 + wide * at, y0 + 0.4 + d * 0.95 * up
            u, v = [(0, 0), (6, 5), (0, 12), (7, 11), (12, 6)][i]
            logs.box(x, y, near, x + wide * 0.29, y + d, depth, side, hide='s', n=(end, [u, v, u + 4, v + 4]))
        logs.write(f"{block}_wood{'_lit' if burning else ''}")
        # Charcoal: loose lumps, highest in the middle.
        coal = Model(particle)
        look = 'hearth/charcoal_hot' if burning else 'charcoal_heap'
        for i, (at, z, w, h) in enumerate([(0.0, 0.8, 0.34, 0.42), (0.3, 0.4, 0.38, 0.5), (0.66, 0.7, 0.34, 0.4), (0.12, 2, 0.36, 0.72), (0.46, 1.7, 0.36, 0.8)]):
            x = x0 + wide * at
            u, v = [(0, 0), (7, 4), (0, 10), (6, 10), (11, 0)][i]
            h *= 0.62 if burning else 1  # the burning ones have sunk: the flames stand over them
            coal.box(x, y0 + 0.2, z, x + wide * w, y0 + 0.2 + tall * h, min(depth, z + 2.5), look, hide='ds', n=(look, [u, v, u + 5, v + 4]))
        coal.write(f"{block}_charcoal{'_lit' if burning else ''}")
    fire = Model(particle, render='cutout')
    fire.box(x0, y0, 0.3, x1, y0 + 0.5, depth, 'fire/embers', only='un', glow=True)
    for z, left, right, high in [(depth * 0.9, 0, 1, 1), (depth * 0.55, 0.05, 0.8, 0.9), (depth * 0.3, 0.35, 1, 0.75)]:
        fire.box(x0 + wide * left, y0 + 0.3, z, x0 + wide * right, y0 + 0.3 + (tall - 0.3) * high, z, 'hearth/flames', only='n', glow=True,
                 n=('hearth/flames', [0, 0, 16, 16]))
    fire.write(f'{block}_fire')
    # A dead fire: grey cinders; what still glows in them does so by itself.
    for bright in (False, True):
        embers = Model(particle, render='cutout')
        embers.box(x0, y0, 0.3, x1, y0 + 0.6, depth, 'hearth/dead_embers', only='un')
        embers.box(x0 + wide * 0.15, y0, 1, x0 + wide * 0.8, y0 + 1.1, depth, 'hearth/dead_embers', hide='ds')
        if bright:
            embers.box(x0, y0, 0.28, x1, y0 + 0.63, depth, 'fire/embers', only='u', glow=True)
        embers.box(x0 - 0.01, y0, 0.26, x1 + 0.01, y0 + 0.66, depth, 'hearth/ember_specks', only='un', glow=True,
                   n=('hearth/ember_specks', [1, 1, 15, 4]))
        embers.box(x0 + wide * 0.15, y0, 0.96, x0 + wide * 0.8, y0 + 1.14, depth, 'hearth/ember_specks', only='un', glow=True,
                   u=('hearth/ember_specks', [1, 5, 15, 15]), n=('hearth/ember_specks', [2, 6, 12, 8]))
        embers.write(f"{block}_{'embers' if bright else 'cinders'}")
    parts = [({'fuel': fuel, 'lit': lit}, f'{block}_{fuel}' + ('_lit' if lit == 'true' else ''))
             for fuel in ('wood', 'charcoal') for lit in ('false', 'true')]
    parts += [({'lit': 'true'}, f'{block}_fire'), ({'lit': 'false', 'heat': '1'}, f'{block}_cinders'), ({'lit': 'false', 'heat': '2|3|4|5|6'}, f'{block}_embers')]
    if ash:  # raked to the mouth, a drift on one side: seen in front of the fuel
        Model('hearth/ash').box(x0, y0, 0, x1, y0 + 0.5, 1.2, 'hearth/ash', hide='ds').box(x0, y0, 0.1, x0 + wide * 0.42, y0 + tall * 0.42, 2, 'hearth/ash', hide='ds') \
            .box(x0, y0, 0.3, x0 + wide * 0.24, y0 + tall * 0.66, 1.8, 'hearth/ash', hide='ds').write(f'{block}_ash')
        parts.append(({'ash': 'true'}, f'{block}_ash'))
    return parts


def furnace_states(name, bodies, parts):
    """bodies, parts: (when, model facing north)."""
    write_multipart(name, [(apply(model, y=turn), {'facing': facing, **when}) for facing, turn in FACING_ROTATION.items() for when, model in bodies + parts])


def kiln(heat):
    """Dry stone and clay, drawn in towards the top: a stoke hole below, a mouth above it through which the ware is seen,
    an open flue. The ware itself is drawn by client.FurnaceContents at the places in process.KilnShelf."""
    looks = masonry(warm('kiln_front', heat), warm('kiln_side', heat), warm('kiln_top', heat), 'fire/kiln_inside')
    looks['wall']['flat'] = heat >= 5
    inside = {'in': warm('fire/kiln_inside', heat), 'glow': heat >= 2}
    looks['hole'] = inside
    looks['lining'] = {**looks['wall'], **inside, 'in_n': inside['in'], 'in_u': inside['in'], 'glow': False}
    body = Solid(**looks).fill(0, 0, 0, 16, 16, 16, 'wall')
    for level, inset in [(12, 1), (13, 1), (14, 2), (15, 2)]:
        body.carve(0, level, 0, 16, level + 1, inset).carve(0, level, 16 - inset, 16, level + 1, 16)
        body.carve(0, level, 0, inset, level + 1, 16).carve(16 - inset, level, 0, 16, level + 1, 16)
    for x in (0, 15):
        for z in (0, 15):
            body.carve(x, 3, z, x + 1, 16, z + 1)
    body.mouth({(5, 5): (4, 11), (6, 9): (3, 12)}, 6, 'hole', 'lining')
    body.mouth({(12, 14): (5, 10)}, 6, 'hole', 'lining')
    body.well({(5, 5): (6, 9), (6, 9): (5, 10), (10, 10): (6, 9)}, 4, 'hole', 'lining')
    return Model('kiln_side').add(body)


for heat in HEAT:
    kiln(heat).write('kiln' + (f'_heat_{heat}' if heat else ''))
furnace_states('kiln', [({'heat': str(heat)}, 'kiln' + (f'_heat_{heat}' if heat else '')) for heat in HEAT], hearth('kiln', 5, 11, 1, 4, 6, ash=True))
block_item_model('kiln')


def crucible_furnace(heat, is_open):
    """Brick body two pixels short of the full height. On it either the clay lid with its knob, or the open rim of
    the crucible let into the brickwork. What is in the crucible is drawn by client.FurnaceContents from process.ChargeLook,
    whose FLOOR is the bottom of the well here."""
    lid = warm('crucible_furnace_top', heat)
    top = warm('crucible_furnace_top_open', heat) if is_open else lid
    pot = warm('fire/crucible_inside', heat)
    looks = masonry(warm('crucible_furnace_front', heat), warm('crucible_furnace_side', heat), top, 'fire/soot_brick')
    hot = heat >= 2
    looks['wall']['flat'] = heat >= 5
    inside = {'in': warm('fire/soot_brick', heat), 'glow': hot}
    looks['hole'] = inside
    looks['lining'] = {**looks['wall'], **inside, 'in_n': inside['in'], 'in_u': inside['in'], 'glow': False}
    looks['pot'] = {**looks['wall'], 'in': pot, 'in_n': pot, 'in_u': top}
    looks['bottom'] = {'in': pot, 'glow': hot}
    body = Solid(**looks).fill(0, 0, 0, 16, 14, 16, 'wall')
    body.front(4, 10, 12, 15, 5, 'hole', 'lining')
    if is_open:
        body.well({(4, 4): (5, 10), (5, 10): (4, 11), (11, 11): (5, 10)}, 5, 'bottom', 'pot', height=14)
    model = Model('crucible_furnace_side').add(body)
    if is_open:
        model.tube('y', 8, 8, 5.4, 1.5, 13, 15, pot)
    else:
        model.cyl('y', 8, 7.9, 6, 13, 15, lid, ends='b')
        model.box(6.5, 15, 6.4, 9.5, 16, 9.4, lid, hide='d')
    return model


bodies = []
for heat in HEAT:
    for is_open in [False, True]:
        name = 'crucible_furnace' + ('_open' if is_open else '') + (f'_heat_{heat}' if heat else '')
        crucible_furnace(heat, is_open).write(name)
        bodies.append(({'heat': str(heat), 'open': str(is_open).lower()}, name))
furnace_states('crucible_furnace', bodies, hearth('crucible_furnace', 4, 12, 1, 6, 5, ash=False))
block_item_model('crucible_furnace')

# Bellows: hinged at the nozzle end. The leather rises in steps under the upper board, which goes down with it at a
# stroke (com.trtr.block.Bellows.Bag). Against a furnace the nozzle is luted into the wall with clay; otherwise its
# mouth stands open short of the block's edge, and the gap is there to be seen.
BOARD = 'bellows_board'
BAGS = {'full': [4, 4.8, 5.6, 6.5, 7.3, 8.1], 'half': [4, 4, 5, 5, 6, 6], 'flat': [4] * 6}
BAG_LOOK = {'full': 'full', 'sinking': 'half', 'flat': 'flat', 'filling': 'half'}  # Bag -> the shape it is drawn in


def bellows(bag, joined, treadle):
    model = Model(BOARD)
    model.box(2, 1, 3, 14, 2, 16, BOARD).box(4, 1, 2.5, 12, 2, 3, BOARD)
    for x in (3, 11):
        for z in (4, 13):
            model.box(x, 0, z, x + 2, 1, z + 2, 'trim:oak')
    for i, top in enumerate(BAGS[bag]):
        inset = {'full': 4 - i * 0.25, 'half': 3.4 - i * 0.15, 'flat': 2.6}[bag]  # squeezed leather bulges
        model.box(inset, 2, 3 + i * 2, 16 - inset, top, 5 + i * 2, 'fire/bellows_folds', hide='dn' if i else 'd')
    hinge = ('x', -22.5, (8, 4, 3)) if bag == 'full' else None
    if bag == 'half':
        for z0, z1, y in ((3, 7, 4), (7, 11, 5), (11, 16.5, 6)):
            model.box(2, y, z0, 14, y + 1, z1, BOARD)
        model.box(4, 4, 2.5, 12, 5, 3, BOARD)
    else:
        model.box(2, 4, 3, 14, 5, 16.5, BOARD, rot=hinge).box(4, 4, 2.5, 12, 5, 3, BOARD, rot=hinge)
    if treadle:  # a foot board across the lid, held up by two springy laths lashed to its ends
        foot, lath = {'full': (5, 3), 'half': (6, 4), 'flat': (5, 3)}[bag]
        spring = ('x', -22.5, (8, 3.5, 2.5)) if hinge else None
        model.box(0.5, foot, 7, 15.5, foot + 1, 11, 'trim:oak', rot=hinge, u=(BOARD, [0.5, 7, 15.5, 11]))
        for x in (0.7, 14.3):
            model.box(x, lath, 2.5, x + 1, lath + 0.8, 12, 'trim:dark_oak', rot=spring)
            model.box(x - 0.15, foot - 0.8, 8.4, x + 1.15, foot + 1.2, 9.6, 'trim:rope', rot=hinge)
    else:
        back = 7 if bag == 'half' else 5
        model.box(7, back, 14, 9, back + 1, 17, 'trim:oak', rot=hinge)
    model.box(5, 1.5, 2, 11, 4.5, 4, 'trim:oak')
    if joined:
        model.box(6.5, 2, 1, 9.5, 4, 2, 'bellows_nozzle')
        model.box(5.5, 1, 0, 10.5, 5, 0.6, 'fire/clay_pipe').box(6, 1.5, 0.6, 10, 4.5, 1.2, 'fire/clay_pipe')
    else:
        model.box(6.5, 2, 1.5, 9.5, 4, 2, 'bellows_nozzle', n=('bellows_nozzle', [3, 9, 9, 15]))
        model.box(7, 2.25, 1.4, 9, 3.75, 1.5, 'trim:black')
    return model


states = {}
for bag in BAGS:
    for joined in [False, True]:
        for treadle in [False, True]:
            name = 'bellows' + ('_treadle' if treadle else '') + ('' if bag == 'full' else '_' + bag) + ('_joined' if joined else '')
            bellows(bag, joined, treadle).write(name)
            for state, look in BAG_LOOK.items():
                if look == bag:
                    states[f'bag={state},joined={str(joined).lower()},treadle={str(treadle).lower()}'] = name
facing_states('bellows', states)
block_item_model('bellows')

# The treadle on its own: foot board, laths and cord, as they go on over the lid.
treadle = Model(BOARD)
treadle.box(0.5, 7, 6, 15.5, 8, 10, 'trim:oak', u=(BOARD, [0.5, 6, 15.5, 10]), d=(BOARD, [0.5, 6, 15.5, 10]))
for x in (2, 13):
    treadle.box(x, 6, 2, x + 1, 7, 14, 'trim:dark_oak').box(x - 0.3, 5.8, 7.2, x + 1.3, 8.3, 8.8, 'trim:rope')
treadle.write('bellows_treadle_item')
block_item_model('bellows_treadle', 'bellows_treadle_item')

for grade in ['poor', 'medium', 'rich']:
    write(f'assets/trtr/models/block/malachite_ore_{grade}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/malachite_ore_{grade}'}})
write('assets/trtr/blockstates/malachite_ore.json', {'variants': {
    f'grade={grade}': {'model': f'trtr:block/malachite_ore_{grade}'} for grade in ['poor', 'medium', 'rich']}})
block_item_model('malachite_ore', 'malachite_ore_medium')

stones = [([5, 0, 5], [11, 2, 11]), ([10, 0, 3], [13, 1, 7]), ([2, 0, 9], [6, 1, 13])]
write('assets/trtr/models/block/malachite_float.json', {
    'parent': 'minecraft:block/block', 'ambientocclusion': False,
    'textures': {'particle': 'trtr:block/malachite_float', 'stone': 'trtr:block/malachite_float'},
    'elements': [box(start, end, '#stone', cull=['down']) for start, end in stones]})
write('assets/trtr/blockstates/malachite_float.json', {'variants': {'': {'model': 'trtr:block/malachite_float'}}})
item_model('malachite_float', 'trtr:item/state/malachite_chunk_medium')  # picked up, it is a chunk of middling ore

# ---- loot (malachite blocks drop from code: their chunk carries the grade's composition)
block_loot('firewood_stack', [pool('firewood', [state_is('firewood_stack', lit=False)], count=4)])
block_loot('charcoal_heap', [pool('minecraft:charcoal', [state_is('charcoal_heap', count=count)], count=count)
                             for count in [1, 2, 3]])
for name in ['kiln', 'crucible_furnace']:
    drops_self(name)
block_loot('bellows', [pool('bellows'), pool('bellows_treadle', [state_is('bellows', treadle=True)])])

# ---- tags
tag('block', 'mineable/pickaxe', ['trtr:malachite_ore', 'trtr:kiln', 'trtr:crucible_furnace'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:firewood_stack', 'trtr:green_firewood_stack', 'trtr:bellows'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:charcoal_heap'], 'minecraft')
tag('block', 'chimney', ['minecraft:bricks', 'minecraft:brick_wall', 'trtr:recuperator'])
tag('block', 'mineable/pickaxe', ['trtr:recuperator'], 'minecraft')
tag('item', 'pickaxes', ['trtr:copper_pickaxe'], 'minecraft')
tag('item', 'axes', ['trtr:copper_axe'], 'minecraft')
tag('item', 'shovels', ['trtr:copper_shovel'], 'minecraft')
tag('item', 'hoes', ['trtr:copper_hoe'], 'minecraft')
tag('item', 'swords', ['trtr:copper_knife'], 'minecraft')

# ---- translations
SHAPE_NAMES = {'ingot': ('锭', 'Ingot'), 'pickaxe': ('镐', 'Pickaxe'), 'axe': ('斧', 'Axe'), 'shovel': ('铲', 'Shovel'),
               'hoe': ('锄', 'Hoe'), 'knife': ('刮刀', 'Knife')}
t = {
 'item.trtr.firewood': ('木柴', 'Firewood'), 'item.trtr.green_firewood': ('湿木柴', 'Green Firewood'),
 'block.trtr.green_firewood_stack': ('湿柴垛', 'Stack of Green Firewood'), 'block.trtr.recuperator': ('换热器', 'Recuperator'),
 'tooltip.trtr.green_firewood': ('断面发深，掂着沉。烧起来冒白汽，窑不热。四份码成一垛晾一天，或者摊在晾架上，靠着热窑、烟囱几分钟就干',
                                  'Dark at the ends and heavy. It burns with white steam and a cool kiln. Stack four to dry for a day, or spread them on a rack; beside a hot kiln or its chimney it takes minutes'),
 'tooltip.trtr.green_firewood_stack': ('露天摆着自己干，雨天不干；断面变浅就是干了。挨着热窑、烟囱快得多', 'Dries where it stands, but not in the rain; the ends turn pale when it is dry. Much faster against a hot kiln or a chimney'),
 'tooltip.trtr.recuperator': ('压在窑顶、窑口当第一节烟囱：烟气的热有一半还给进炉的风，火更旺、更省燃料', 'The first length of chimney on a kiln: half the heat of the smoke goes back into the air of the fire, which burns hotter on less fuel'), 'item.trtr.tempered_clay': ('夹砂陶泥', 'Tempered Clay'),
 'item.trtr.raw_crucible': ('坩埚坯', 'Unfired Crucible'), 'item.trtr.crucible': ('坩埚', 'Crucible'),
 'item.trtr.mold_blank': ('范坯', 'Mold Blank'), 'item.trtr.malachite_chunk': ('孔雀石矿块', 'Malachite Ore Chunk'),
 'item.trtr.crushed_ore': ('碎矿', 'Crushed Ore'), 'item.trtr.ore_concentrate': ('精矿', 'Ore Concentrate'),
 'item.trtr.slag': ('炉渣', 'Slag'), 'item.trtr.crude_copper': ('粗铜', 'Crude Copper'),
 'item.trtr.stone_hammer': ('石锤', 'Stone Hammer'), 'item.trtr.sieve': ('筛子', 'Sieve'),
 'block.trtr.firewood_stack': ('柴堆', 'Firewood Stack'), 'block.trtr.charcoal_heap': ('木炭堆', 'Charcoal Heap'),
 'block.trtr.kiln': ('陶窑', 'Pottery Kiln'), 'block.trtr.crucible_furnace': ('坩埚炉', 'Crucible Furnace'),
 'block.trtr.bellows': ('皮风箱', 'Bellows'), 'block.trtr.malachite_ore': ('孔雀石矿', 'Malachite Ore'),
 'block.trtr.malachite_float': ('孔雀石转石', 'Malachite Float'),
 'fire.trtr.none': ('不发光', 'no glow'), 'fire.trtr.dark_red': ('暗红', 'dull red'),
 'fire.trtr.cherry': ('樱红', 'cherry red'), 'fire.trtr.orange_red': ('橙红', 'orange-red'),
 'fire.trtr.orange_yellow': ('橙黄', 'orange-yellow'), 'fire.trtr.yellow_white': ('黄白', 'yellow-white'),
 'message.trtr.kiln_sags': (' · 窑身软了，还剩 %s%%', ' · the walls are slumping, %s%% left'),
 'message.trtr.kiln_too_hot_to_patch': ('窑还烫，凉了再糊泥', 'Too hot to patch: let it cool first'),
 'message.trtr.kiln_status': ('火色：%s · 燃料 %s · 窑内 %s 件', 'Fire: %s · Fuel %s · %s pieces inside'),
 'message.trtr.furnace_status': ('火色：%s · 燃料 %s · %s', 'Fire: %s · Fuel %s · %s'),
 'message.trtr.crucible_empty': ('坩埚是空的', 'crucible empty'),
 'message.trtr.crucible_solid': ('炉料尚未熔化', 'charge not yet molten'),
 'message.trtr.crucible_cracked': ('坩埚裂了，拿一只新坩埚对着炉口换上', 'The crucible has cracked: use a new crucible on the furnace'),
 'message.trtr.crucible_worn': ('（坩埚起了细纹，还能冷热 %s 次）', ' (hairline cracks: the crucible will stand %s more heats)'),
 'message.trtr.kiln_bricks_lit': ('%s · 砖要等窑凉了再掏，热着掏会裂', '%s · let the kiln cool before taking bricks out: hot ones crack'),
 'message.trtr.bricks_still_hot': ('窑还烫，砖见冷风会裂。等凉了再掏；非要现在掏就再点一次', 'The kiln is still hot and cold air cracks bricks. Let it cool, or click again to take them anyway'),
 'message.trtr.bricks_cracked': ('细泥砖急冷，裂了 %s 块，碎成陶片。等窑凉了再掏。', '%s bricks of fine clay cracked to sherds in the cold air. Let the kiln cool before unloading.'),
 'message.trtr.crucible_molten': ('铜液约 %s 锭，%s', 'about %s ingots of melt, %s'),
 'message.trtr.fuel_full': ('燃料已经装满', 'The firebox is full'),
 'message.trtr.needs_fuel': ('先加木柴或木炭', 'Add firewood or charcoal first'),
 'message.trtr.kiln_full': ('窑里放不下了', 'The kiln is full'),
 'message.trtr.lid_closed': ('先打开炉盖（空手右键顶面）', 'Open the lid first (empty hand on the top)'),
 'message.trtr.not_molten': ('还没有熔化', 'Nothing is molten yet'),
 'message.trtr.not_enough_metal': ('铜液不够浇这一件', 'Not enough melt for this mold'),
 'message.trtr.nothing_to_skim': ('没有渣可扒', 'Nothing to skim'),
 'message.trtr.crucible_full': ('坩埚装满了', 'The crucible is full'),
 'message.trtr.crucible_needs_charcoal': ('剩下的地方要留给木炭：这锅矿还缺 %s 块，从顶面加', 'The room left is for charcoal: this charge still wants %s pieces, added from the top'),
 'message.trtr.fuel_goes_in_side': ('木柴从侧面的炉膛加', 'Firewood goes in the firebox on the side'),
 'message.trtr.charge_goes_on_top': ('炉料从顶面的炉口装', 'Charge goes in through the mouth on top'),
 'message.trtr.bellows_no_furnace': ('风嘴没接着炉子，风从缝里跑了。空手潜行右键转风箱', 'The nozzle is not in a furnace and the air escapes. Sneak and use with an empty hand to turn the bellows'),
 'message.trtr.bellows_unlit': ('炉子没点着', 'The fire is not lit'),
 'message.trtr.sieve_needs_water': ('要对着水淘洗', 'Aim at water to wash ore'),
 'message.trtr.forge_progress': ('冷锻 %s/%s', 'Cold-worked %s/%s'),
 'message.trtr.forge_cracked': ('锻过头，开裂了。回炉重铸吧。', 'Overworked: it cracked. Back to the crucible.'),
 'tooltip.trtr.firewood': ('去皮原木劈开晾干就是它，能烧窑、炼铜或码成柴堆烧炭', 'Split from a stripped log and dried. Fuel a kiln or furnace, or stack four to burn charcoal.'),
 'tooltip.trtr.firewood_stack': ('用火把点燃，再用土石盖住六面，两分钟后成炭', 'Light with a torch, cover all six sides with earth or stone; charcoal in two minutes'),
 'message.trtr.skim_from_top': ('渣浮在上面，从炉口扒', 'The slag floats: rake it off through the mouth'),
 'tooltip.trtr.tempered_clay': ('掺了砂或碎陶片的陶泥，烧制时不易开裂', 'Clay tempered with sand or crushed sherds so it survives firing'),
 'tooltip.trtr.mold_blank': ('对着空中右键，照着轮廓刻出型腔；另一只手拿着样板（砖、石器、铜器）就直接压出来', 'Use to carve a cavity along an outline; with a pattern (a brick, a stone or copper tool) in the other hand it is pressed at once'),
 'tooltip.trtr.raw_mold': ('放进陶窑烧成陶范', 'Fire in a kiln'),
 'tooltip.trtr.mold': ('对着开盖的坩埚炉右键浇铸', 'Use on an open crucible furnace to cast'),
 'tooltip.trtr.raw_crucible': ('要烧到橙红色以上：木柴加三节砖烟囱，或用木炭', 'Needs an orange-red kiln: firewood with a three-block brick chimney, or charcoal'),
 'tooltip.trtr.kiln': ('右键装坯、加燃料，火把点火，空手取出。上方的砖块是烟囱。', 'Use to load ware and fuel, light with a torch, empty hand to unload. Bricks stacked above act as a chimney.'),
 'tooltip.trtr.crucible_furnace': ('空手点侧面凑近操作。侧面加燃料和点火；顶面开盖、装料、扒渣（锹）、浇铸（陶范）', 'Use the side with an empty hand to work it up close. Side: fuel and ignition. Top: lid, charge, skim (shovel), cast (mold)'),
 'tooltip.trtr.bellows': ('拿着对准炉子侧面，轮廓显出来就能接上。右键压一下', 'Aim at the side of a furnace: an outline shows where the nozzle will fit. Use to press'),
 'item.trtr.bellows_treadle': ('风箱踏板', 'Bellows Treadle'),
 'tooltip.trtr.bellows_treadle': ('装在放好的皮风箱上，站上去就一直踩', 'Fit it to a bellows in place, then stand on it to keep treading'),
 'tooltip.trtr.stone_hammer': ('敲开放在石头上的矿块，也可以另一只手拿着矿块敲。另一只手拿铜工具头：冷锻。', 'Breaks ore laid on a rock, or held in the other hand. Other hand holding a copper tool head: cold-work.'),
 'tooltip.trtr.sieve': ('搁进水里，倒进碎矿，空手摇洗；也可以另一只手拿碎矿，对着水右键', 'Set it down in water, tip in crushed ore and shake it empty-handed; or hold the ore in the other hand and use on water'),
 'tooltip.trtr.ore_chunk': ('可以直接装进坩埚试炼，或放在石头上用石锤敲碎、淘洗以减少炉渣', 'Can be charged into a crucible as is, or crushed on a rock and washed for less slag'),
 'tooltip.trtr.crushed_ore': ('可直接入炉，淘洗后渣更少', 'Smelt as is, or wash it for less slag'),
 'tooltip.trtr.ore_concentrate': ('从坩埚炉顶面装入，配上木炭', 'Charge through the furnace mouth together with charcoal'),
 'tooltip.trtr.slag': ('里面还裹着金属，可以回炉', 'Still holds metal; it can be smelted again'),
 'tooltip.trtr.crude_copper': ('杂质偏多，回炉吹炼可以提纯', 'Impure; remelt and blow air over it to refine'),
 'tooltip.trtr.tool_head': ('配上绳和木棍组装；可先用石锤冷锻', 'Assemble with cord and a stick; cold-work with a hammer first if you like'),
 'tooltip.trtr.copper.ruddy': ('暗红，不够亮', 'Dull red, not bright'),
 'tooltip.trtr.copper.bright': ('色泽红亮', 'Bright red'), 'tooltip.trtr.copper.dull': ('略显灰暗', 'Slightly dull'),
 'tooltip.trtr.copper.brittle': ('含铁偏高，质脆', 'Iron-rich and brittle'),
 'tooltip.trtr.copper.sulfur': ('断口发黑，有气孔', 'Dark, porous fracture'),
 'tooltip.trtr.work_hardening': ('冷锻 %s/%s', 'Cold-worked %s/%s'),
 'tooltip.trtr.hold_shift': ('按住 Shift 查看成分', 'Hold Shift for composition'),
 'tooltip.trtr.component': ('%s %s%%', '%s %s%%'),
}
for shape, (zh, en) in SHAPE_NAMES.items():
    t[f'item.trtr.raw_{shape}_mold'] = (f'{zh}范坯', f'Unfired {en} Mold')
    t[f'item.trtr.{shape}_mold'] = (f'{zh}陶范', f'{en} Mold')
for tool in TOOLS:
    zh, en = SHAPE_NAMES[tool]
    t[f'item.trtr.copper_{tool}_head'] = (f'铜{zh}头' if tool != 'knife' else '铜刀头', f'Copper {en} Head')
    t[f'item.trtr.copper_{tool}'] = (f'铜{zh}', f'Copper {en}')
SUBSTANCES = {
 'carbon': ('炭', 'Carbon'), 'iron': ('铁', 'Iron'), 'copper': ('铜', 'Copper'), 'tin': ('锡', 'Tin'),
 'oxygen': ('氧气', 'Oxygen'), 'hydrogen': ('氢气', 'Hydrogen'), 'carbon_monoxide': ('一氧化碳', 'Carbon monoxide'),
 'carbon_dioxide': ('二氧化碳', 'Carbon dioxide'), 'sulfur_dioxide': ('二氧化硫', 'Sulfur dioxide'), 'water': ('水', 'Water'),
 'calcium_carbonate': ('方解石', 'Calcite'), 'calcium_oxide': ('生石灰', 'Quicklime'),
 'calcium_hydroxide': ('熟石灰', 'Slaked lime'), 'silica': ('石英', 'Quartz'), 'calcium_silicate': ('硅酸钙', 'Calcium silicate'),
 'hematite': ('赤铁矿', 'Hematite'), 'magnetite': ('磁铁矿', 'Magnetite'), 'copper_oxide': ('黑铜矿', 'Tenorite'),
 'cuprous_oxide': ('赤铜矿', 'Cuprite'), 'malachite': ('孔雀石', 'Malachite'), 'chalcocite': ('辉铜矿', 'Chalcocite'),
 'troilite': ('硫化亚铁', 'Iron sulfide'), 'kaolinite': ('高岭石', 'Kaolinite'), 'metakaolin': ('偏高岭石', 'Metakaolin'),
 'mullite': ('莫来石', 'Mullite'), 'cellulose': ('木质', 'Wood'),
}
for name, values in SUBSTANCES.items():
    t['substance.trtr.' + name] = values
lang(t)
# ---- coloured by composition: one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

tinted_item_model('crude_copper')

# One usage line each (shown by integration.UsageTooltips): block.CharcoalHeapBlock and its loot table, KilnRecipes,
# leadsilver.BrassPackRecipe, RockHardness.H_MALACHITE.
lang({
 'tooltip.trtr.crucible': ('可独立装料（副手持料右键）、进陶窑或在坩埚炉里加热，热坩埚用火钳夹出并浇入陶范；也是化验台和淬火油罐的部件',
                           'Can be charged in hand (hold charge in offhand), fired in a kiln or crucible furnace, lifted hot with tongs and poured into molds; also used in the assay bench and quench oil'),
 'tooltip.trtr.crucible.frozen': ('锅内金属曾熔化后凝住，重新加热可化开', 'Metal once molten, now frozen solid: reheat to melt again'),
 'tooltip.trtr.crucible.temp': ('余温：%s（约 %s K）', 'Heat: %s (about %s K)'),
 'tooltip.trtr.crucible.life': ('耐冷热余量：%s/%s 次', 'Thermal cycles left: %s/%s'),
 'message.trtr.no_crucible': ('炉里没有坐着坩埚，拿一只坩埚对着开盖的炉口放进去', 'No crucible seated: place a crucible into the open mouth'),
 'message.trtr.cannot_turn_lit': ('炉窑点着火，不能原地转动', 'Cannot rotate while lit'),
 'message.trtr.kiln_setters': (' · 垫窑陶片 %s/%s', ' · kiln setters %s/%s'),
 'block.trtr.charcoal_kiln': ('固定砖炭窑', 'Brick Charcoal Kiln'),
 'tooltip.trtr.charcoal_kiln': ('装入至多 16 份木柴（或原木、柴堆）与 4 只空陶罐，火把点火后空手右键关门闷烧，省去封土且可反复使用',
                                'Load up to 16 firewood (or logs/stacks) and 4 empty jars, light with a torch, and shut the brick door to smoulder without earth cover; reusable'),
 'message.trtr.charcoal_kiln.idle': ('炭窑待装：柴 %s/%s · 陶罐 %s/%s', 'Charcoal kiln: wood %s/%s · jars %s/%s'),
 'message.trtr.charcoal_kiln.burning': ('炭窑封门闷烧中（%s/%s 步 · 柴 %s）', 'Charcoal kiln smouldering sealed (step %s/%s · wood %s)'),
 'message.trtr.charcoal_kiln.burning_open': ('窑门敞开漏风！（%s/%s 步 · 柴 %s）空手右键关门', 'Door open and leaking air! (step %s/%s · wood %s) Use empty-handed to shut'),
 'message.trtr.charcoal_kiln.done': ('烧成：木炭 %s · 木焦油 %s（空手右键取货）', 'Finished: %s charcoal · %s wood tar (use empty-handed to collect)'),
 'message.trtr.charcoal_kiln.needs_wood': ('至少装入 %s 份木柴才能点火', 'Load at least %s firewood before lighting'),
 'tooltip.trtr.charcoal_heap': ('挖开得木炭：封得越严块越多，一堆至多三块', 'Dig it for charcoal: the better it was sealed the more, up to three'),
 'tooltip.trtr.malachite_ore': ('软（3），粗石镐就挖得动：铜的第一种矿', 'Soft (3): a crude stone pickaxe cuts it. The first copper ore'),
 'tooltip.trtr.malachite_float': ('孔雀石矿的转石：下面就有铜矿', 'Float from malachite: copper ore lies beneath'),
})
print('M2 data generated.')

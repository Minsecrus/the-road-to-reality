"""Geology and deposits (docs/015): rocks, ore blocks, deposit types, worldgen wiring, tags, translations."""
import gzip
import struct

from trtr_gen import ROOT, block_item_model, block_loot, drops_self, item_model, lang, pool, tag, write
from model_kit.world import block_model, cuboid

GRADES = ['poor', 'medium', 'rich']

# ---- content tables (ids must match com.trtr.process.geo.RockType / OreType and GeologyModule)
ROCKS = {  # id: (zh, en, tool)
    'shale': ('页岩', 'Shale', 'pickaxe'), 'conglomerate': ('砾岩', 'Conglomerate', 'pickaxe'),
    'dolomite': ('白云岩', 'Dolomite', 'pickaxe'), 'rock_salt': ('岩盐', 'Rock Salt', 'pickaxe'),
    'gypsum_rock': ('石膏岩', 'Gypsum Rock', 'pickaxe'), 'gabbro': ('辉长岩', 'Gabbro', 'pickaxe'),
    'slate': ('板岩', 'Slate', 'pickaxe'), 'schist': ('片岩', 'Schist', 'pickaxe'),
    'marble': ('大理岩', 'Marble', 'pickaxe'), 'quartzite': ('石英岩', 'Quartzite', 'pickaxe'),
    'laterite': ('红土', 'Laterite', 'shovel'), 'kaolin': ('高岭土', 'Kaolin', 'shovel'),
    # final round (docs/034): the host of chromite and placer platinum, and of the asbestos veins
    'serpentinite': ('蛇纹岩', 'Serpentinite', 'pickaxe'),
}
# Rock types of the lithology model -> block (vanilla blocks are reused; limestone belongs to the lime module).
ROCK_BLOCKS = {
    'sandstone': 'minecraft:sandstone', 'red_sandstone': 'minecraft:red_sandstone', 'granite': 'minecraft:granite',
    'diorite': 'minecraft:diorite', 'andesite': 'minecraft:andesite', 'basalt': 'minecraft:basalt', 'tuff': 'minecraft:tuff',
    'limestone': {'id': 'trtr:limestone', 'required': False},
    **{name: f'trtr:{name}' for name in ROCKS},
}
HARD_ROCKS = ['shale', 'conglomerate', 'dolomite', 'gabbro', 'slate', 'schist', 'marble', 'quartzite', 'serpentinite']
GRADED_ORES = {
    'chalcopyrite_ore': ('黄铜矿', 'Chalcopyrite Ore'), 'cassiterite_quartz_ore': ('锡石脉石英', 'Cassiterite Quartz Vein'),
    'magnetite_ore': ('磁铁矿', 'Magnetite Ore'), 'banded_iron': ('条带状铁矿', 'Banded Iron Formation'),
    'siderite_ore': ('菱铁矿', 'Siderite Ore'), 'galena_ore': ('方铅矿', 'Galena Ore'),
    'sphalerite_ore': ('闪锌矿', 'Sphalerite Ore'), 'smithsonite_ore': ('炉甘石', 'Smithsonite Ore'),
    'silver_ore': ('银矿', 'Silver Ore'), 'pyrolusite_ore': ('软锰矿', 'Pyrolusite Ore'),
    'chromite_ore': ('铬铁矿', 'Chromite Ore'), 'cinnabar_ore': ('朱砂矿', 'Cinnabar Ore'),
    'azurite_ore': ('蓝铜矿', 'Azurite Ore'),  # final round: the blue half of the copper oxide zone
}
PLAIN_ORES = {
    'bog_iron': ('沼铁矿', 'Bog Iron'), 'gossan': ('铁帽', 'Gossan'), 'pyrite_ore': ('黄铁矿', 'Pyrite Ore'),
    'sulfur_ore': ('自然硫', 'Native Sulfur'), 'fluorite_ore': ('萤石', 'Fluorite Ore'), 'barite_ore': ('重晶石', 'Barite Ore'),
    'sylvite_ore': ('钾盐', 'Sylvite'), 'bauxite': ('铝土矿', 'Bauxite'), 'phosphorite': ('磷块岩', 'Phosphorite'),
    'graphite_ore': ('石墨矿', 'Graphite Ore'),
    # docs/034: the chemical minerals of docs/015 that had no block yet
    'nitre_earth': ('硝土', 'Nitre Earth'), 'alunite_ore': ('明矾石', 'Alunite'), 'cryolite_ore': ('冰晶石', 'Cryolite'),
    'scheelite_ore': ('白钨矿', 'Scheelite Ore'), 'molybdenite_ore': ('辉钼矿', 'Molybdenite Ore'), 'garnierite_ore': ('硅镁镍矿', 'Garnierite Ore'),
    'pentlandite_ore': ('镍黄铁矿', 'Pentlandite Ore'), 'natron_crust': ('天然碱结壳', 'Natron Crust'),
    'borax_crust': ('硼砂结壳', 'Borax Crust'), 'mirabilite_crust': ('芒硝结壳', 'Mirabilite Crust'),
}
SOFT_ORES = ['bog_iron', 'bauxite', 'nitre_earth', 'garnierite_ore', 'natron_crust', 'borax_crust', 'mirabilite_crust']
FUEL_BLOCKS = {  # id: (zh, en, tool, drop item, count)
    'peat': ('泥炭', 'Peat', 'shovel', 'trtr:peat', 1),
    'lignite_seam': ('褐煤层', 'Lignite Seam', 'pickaxe', 'trtr:lignite', 2),
    'bituminous_coal_seam': ('烟煤层', 'Bituminous Coal Seam', 'pickaxe', 'minecraft:coal', 2),
    'anthracite_seam': ('无烟煤层', 'Anthracite Seam', 'pickaxe', 'trtr:anthracite', 2),
    'fireclay': ('耐火黏土', 'Fireclay', 'shovel', 'trtr:fireclay_ball', 4),
}
FLOATS = {'cassiterite_float': ('锡石转石', 'Cassiterite Float'), 'galena_float': ('方铅矿转石', 'Galena Float'),
          'hematite_float': ('赤铁矿转石', 'Hematite Float'), 'magnetite_float': ('磁铁矿转石', 'Magnetite Float')}
PLANTS = {'copper_flower': ('铜草花', 'Copper Flower'), 'calamine_violet': ('黄堇菜', 'Calamine Violet'),
          'leadwort': ('蓝雪花', 'Leadwort'), 'thrift': ('海石竹', 'Thrift'), 'ironwort': ('铁线草', 'Ironwort'),
          'saltwort': ('盐角草', 'Saltwort')}
ITEMS = {'lignite': ('褐煤', 'Lignite'), 'anthracite': ('无烟煤', 'Anthracite')}

# ---- models, block states, loot
for name in list(ROCKS) + list(PLAIN_ORES) + list(FUEL_BLOCKS):
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
for name in GRADED_ORES:
    for grade in GRADES:
        write(f'assets/trtr/models/block/{name}_{grade}.json', {
            'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}_{grade}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'grade={grade}': {'model': f'trtr:block/{name}_{grade}'} for grade in GRADES}})
    block_item_model(name, f'{name}_medium')
# The two soft crusts at the surface look different from above: moss on the peat, mud under the bog iron.
for name, textures in {'peat': {'top': 'peat_top', 'side': 'peat', 'bottom': 'peat'},
                       'bog_iron': {'top': 'bog_iron', 'side': 'bog_iron_side', 'bottom': 'bog_iron_side'}}.items():
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        key: f'trtr:block/{value}' for key, value in textures.items()}})
# Float stones: one lump in two tiers with a few chips round it, turned four ways at random.
BOULDER = ('y', 22.5, [8, 0, 8])
stones = [([4.5, 0, 5.5], [10.5, 3, 11], BOULDER), ([5.5, 3, 6.5], [9.5, 4.5, 10], BOULDER), ([10.5, 0, 6.5], [13, 2, 10], BOULDER),
          ([10, 0, 2.5], [13, 1.5, 5.5], None), ([2, 0, 11], [5, 1, 13.5], ('y', -22.5, [3.5, 0, 12])), ([2.5, 0, 4], [4.5, 1.5, 6], None)]


def lump(a, b, turn):
    """Every face shows part of the whole stone painted at 4,5 - 11,11 of the tile, never the ground round it."""
    w, h, d = (b[i] - a[i] for i in range(3))
    return cuboid(a, b, 'stone', rotation=turn, uv={'up': [5, 5, 5 + w, 5 + d], 'down': [5, 5, 5 + w, 5 + d], 'north': [5, 6, 5 + w, 6 + h],
                                                    'south': [5, 7, 5 + w, 7 + h], 'east': [5, 6, 5 + d, 6 + h], 'west': [5, 7, 5 + d, 7 + h]})


for name in FLOATS:
    block_model(name, [lump(*stone) for stone in stones], {'stone': name})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': [
        {'model': f'trtr:block/{name}', **({'y': angle} if angle else {})} for angle in (0, 90, 180, 270)]}})
    item_model(name)
for name in PLANTS:
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cross', 'render_type': 'minecraft:cutout',
                                                    'textures': {'cross': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    item_model(name, f'trtr:block/{name}')
    drops_self(name)
for name in ITEMS:
    item_model(name)
# Quartz sand (a plain cube that drops itself) and the salt spring (a shallow pool with a white rim).
write('assets/trtr/models/block/quartz_sand.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/quartz_sand'}})
write('assets/trtr/blockstates/quartz_sand.json', {'variants': {'': {'model': 'trtr:block/quartz_sand'}}})
block_item_model('quartz_sand')
# Nitre earth: the efflorescence creeps out along the top of the sides and lies in patches on top.
write('assets/trtr/models/block/nitre_earth.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
    'side': 'trtr:block/nitre_earth', 'top': 'trtr:block/nitre_earth_top', 'bottom': 'trtr:block/nitre_earth_top'}})
drops_self('quartz_sand')
write('assets/trtr/models/block/diatomite.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/diatomite'}})
write('assets/trtr/blockstates/diatomite.json', {'variants': {'': {'model': 'trtr:block/diatomite'}}})
block_item_model('diatomite')
drops_self('diatomite')
# Asbestos veins (final round, docs/034): serpentinite cut by silky pale green fibre veins; drops the fibre itself.
write('assets/trtr/models/block/asbestos_vein.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/asbestos_vein'}})
write('assets/trtr/blockstates/asbestos_vein.json', {'variants': {'': {'model': 'trtr:block/asbestos_vein'}}})
block_item_model('asbestos_vein')
block_loot('asbestos_vein', [pool('asbestos_fibre', [{'condition': 'minecraft:survives_explosion'}], count=2)])
block_model('salt_spring', [cuboid([1, 0, 1], [15, 1, 15], 'rim'), cuboid([3, 1, 3], [13, 1.5, 13], 'pool'),
                            cuboid([1, 1, 1], [3, 2, 15], 'rim'), cuboid([13, 1, 1], [15, 2, 15], 'rim'),
                            cuboid([3, 1, 1], [13, 2, 3], 'rim'), cuboid([3, 1, 13], [13, 2, 15], 'rim')],
            {'rim': 'salt_spring_rim', 'pool': 'salt_spring'})
write('assets/trtr/blockstates/salt_spring.json', {'variants': {'': {'model': 'trtr:block/salt_spring'}}})
block_item_model('salt_spring')
# The generic ore chunk: a rock base plus a mineral layer tinted by the dominant mineral (GeologyClient).
write('assets/trtr/models/item/ore_chunk.json', {'parent': 'minecraft:item/generated', 'textures': {
    'layer0': 'trtr:item/ore_chunk', 'layer1': 'trtr:item/ore_chunk_mineral'}})

# Rocks drop themselves; ore blocks and floats drop from code (the chunk carries the grade's composition).
for name in ROCKS:
    drops_self(name)
for name, (_, _, _, drop, count) in FUEL_BLOCKS.items():
    block_loot(name, [pool(drop, [{'condition': 'minecraft:survives_explosion'}], count=count)])

# ---- tags
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name, value in ROCKS.items() if value[2] == 'pickaxe']
    + [f'trtr:{name}' for name in list(GRADED_ORES) + list(PLAIN_ORES) if name not in SOFT_ORES]
    + [f'trtr:{name}' for name, value in FUEL_BLOCKS.items() if value[2] == 'pickaxe'], 'minecraft')
tag('block', 'mineable/shovel', [f'trtr:{name}' for name, value in ROCKS.items() if value[2] == 'shovel']
    + [f'trtr:{name}' for name in SOFT_ORES]
    + [f'trtr:{name}' for name, value in FUEL_BLOCKS.items() if value[2] == 'shovel'], 'minecraft')
# How a rock takes fire-setting (process.FireSetting): quartz-rich ones spall, dark and micaceous ones hold.
tag('block', 'rocks/quartz_rich', ['minecraft:granite', 'minecraft:sandstone', 'minecraft:red_sandstone', 'trtr:quartzite', 'trtr:conglomerate'])
tag('block', 'rocks/mafic', ['minecraft:basalt', 'trtr:gabbro', 'trtr:schist', 'trtr:slate', 'trtr:serpentinite'])
tag('block', 'ochre_earth', ['trtr:gossan', 'trtr:laterite'])
tag('block', 'base_stone_overworld', [f'trtr:{name}' for name in HARD_ROCKS], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:quartz_sand', 'trtr:diatomite', 'trtr:salt_spring'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:asbestos_vein'], 'minecraft')
tag('block', 'sand', ['trtr:quartz_sand'], 'minecraft')
tag('item', 'sand', ['trtr:quartz_sand'], 'minecraft')
# Ore that stains the water round it blue-green (docs/015 copper: water in the pit turns blue-green).
tag('block', 'stains_water/copper', ['trtr:malachite_ore', 'trtr:azurite_ore', 'minecraft:copper_ore', 'minecraft:deepslate_copper_ore',
                                     {'id': 'trtr:tennantite_ore', 'required': False}, 'trtr:chalcopyrite_ore', 'trtr:gossan'])
tag('block', 'small_flowers', [f'trtr:{name}' for name in PLANTS], 'minecraft')
for rock, block in ROCK_BLOCKS.items():
    tag('block', f'rocks/{rock}', [block])
# What an ore body may replace: every rock of the lithology model, plus vanilla stone (a province whose rock
# block is not registered stays stone) and the deepslate basement.
tag('block', 'deposit_replaceable', [f'#trtr:rocks/{rock}' for rock in ROCK_BLOCKS]
    + ['minecraft:stone', 'minecraft:deepslate', 'trtr:soft_rock'])
# Vanilla scatters blobs of dirt, gravel and clay through the rock. Six blocks or more below the ground they are not
# soil, just holes in an ore body: every deposit replaces them there (GeologyWorld.BURIED_DEPTH). Soil at the surface
# is only replaced by the deposit types that list it under "replace".
tag('block', 'deposit_replaceable_buried', ['minecraft:dirt', 'minecraft:coarse_dirt', 'minecraft:gravel', 'minecraft:clay'])

# ---- worldgen wiring
write('data/trtr/worldgen/configured_feature/geology.json', {'type': 'trtr:geology', 'config': {}})
write('data/trtr/worldgen/placed_feature/geology.json', {'feature': 'trtr:geology', 'placement': []})
write('data/trtr/neoforge/biome_modifier/add_geology.json', {
    'type': 'neoforge:add_features', 'biomes': '#minecraft:is_overworld', 'features': 'trtr:geology',
    'step': 'top_layer_modification'})
VANILLA_ORES = ['coal_upper', 'coal_lower', 'iron_upper', 'iron_middle', 'iron_small', 'gold', 'gold_lower', 'gold_extra',
                'copper', 'copper_large',
                # redstone, lapis, diamond and emerald keep vanilla generation: redstone is the signal layer and
                # the others carry vanilla mechanics (enchanting, trading currency, jukebox) that this mod leaves alone
                # stone-variant blobs: lithology provinces decide the rock now
                'granite_upper', 'granite_lower', 'diorite_upper', 'diorite_lower', 'andesite_upper', 'andesite_lower']
write('data/trtr/neoforge/biome_modifier/remove_vanilla_ores.json', {
    'type': 'neoforge:remove_features', 'biomes': '#minecraft:is_overworld',
    'features': [f'minecraft:ore_{name}' for name in VANILLA_ORES], 'steps': 'underground_ores'})

# ---- deposit types (docs/015 tables). Lengths in blocks, frequency per 1000x1000 blocks.
SOIL = ['minecraft:dirt', 'minecraft:grass_block', 'minecraft:coarse_dirt', 'minecraft:podzol', 'minecraft:mud',
        'minecraft:clay', 'minecraft:sand', 'minecraft:red_sand', 'minecraft:gravel']


def ore(block, weight=1, grade_bias=0.0):
    entry = {'block': block if ':' in block else f'trtr:{block}'}
    if weight != 1:
        entry['weight'] = weight
    if grade_bias:
        entry['grade_bias'] = grade_bias
    return entry


def zone(name, start, end, *ores, patch=None):
    value = {'name': name, 'from': start, 'ores': list(ores)}
    if end is not None:
        value['to'] = end
    if patch is not None:
        value['patch'] = patch  # size in blocks of the clumps the ores of this zone come in (default 3)
    return value


def float_stones(block, radius, density):
    return {'block': f'trtr:{block}', 'radius': radius, 'density': density}


COPPER_SIGNS = {'float': float_stones('malachite_float', 30, 0.05), 'plant': float_stones('copper_flower', 3, 0.04)}
DEPOSITS = {
    # -- copper
    'copper_vein': {
        'frequency': 1.5, 'host': ['andesite', 'diorite'],
        'shape': {'type': 'vein', 'length': [40, 80], 'thickness': [2, 4], 'depth': 60, 'dip': [70, 90]},
        # the gossan cap is the outcrop: it shows through the soil instead of stopping under it
        'replace': SOIL, 'zones_from': 'surface', 'zones': [
            zone('gossan', 0, 6, ore('gossan')),
            # arsenical stretches of the oxide zone carry tennantite (docs/015, the ore of arsenical bronze, docs/012)
            # azurite with the malachite: the blue carbonate, richer in copper, in pockets of its own
            zone('oxide', 6, 20, ore('malachite_ore', 5), ore('azurite_ore', 1.5), ore('tennantite_ore'), patch=7),
            zone('supergene', 20, 35, ore('minecraft:copper_ore', grade_bias=0.25)),
            zone('primary', 35, None, ore('chalcopyrite_ore', 3), ore('pyrite_ore'))],
        'indicators': COPPER_SIGNS},
    'sandstone_copper': {
        'frequency': 0.8, 'host': ['red_sandstone'],
        'shape': {'type': 'layer', 'radius': [15, 25], 'thickness': [1, 2]}, 'top': [4, 14], 'grade_bias': -0.25,
        'zones': [zone('ore', 0, None, ore('malachite_ore', 2), ore('minecraft:copper_ore'))],
        'indicators': {'float': float_stones('malachite_float', 12, 0.02), 'plant': float_stones('copper_flower', 2, 0.02)}},
    'porphyry_copper': {
        'frequency': 0.15, 'host': ['diorite'],
        'shape': {'type': 'pipe', 'radius': [30, 50], 'depth': 90}, 'top': [4, 10], 'fill': 0.3, 'grade_bias': -0.9,
        'zones_from': 'surface', 'zones': [
            zone('oxide', 0, 14, ore('malachite_ore', 3), ore('azurite_ore')),
            zone('primary', 14, None, ore('chalcopyrite_ore', 5), ore('molybdenite_ore'))],
        'indicators': {'plant': float_stones('copper_flower', 0, 0.01)}},
    'spawn_copper_outcrop': {  # placed only by the spawn correction step
        'frequency': 0,
        'shape': {'type': 'vein', 'length': [22, 30], 'thickness': [3, 4], 'depth': 26, 'dip': [75, 90]},
        'replace': SOIL, 'zones_from': 'surface', 'zones': [zone('oxide', 0, None, ore('malachite_ore'))],
        'indicators': {'float': float_stones('malachite_float', 24, 0.08), 'plant': float_stones('copper_flower', 3, 0.06)}},
    'spawn_limestone_outcrop': {  # placed only by the spawn correction step: bare limestone when no province is near
        'frequency': 0,
        'shape': {'type': 'layer', 'radius': [20, 28], 'thickness': [8, 12], 'follow_surface': True}, 'top': [0, 0],
        'replace': SOIL, 'zones': [zone('pavement', 0, None, ore('limestone'))]},
    # -- tin
    'greisen_tin': {
        'frequency': 0.5, 'host': ['granite'], 'min_origin_distance': 800,
        'shape': {'type': 'vein', 'length': [20, 40], 'thickness': [1, 2], 'depth': 30, 'dip': [65, 90]},
        'bodies': {'count': [3, 5], 'spread': 10}, 'top': [0, 4],
        'zones': [zone('greisen', 0, None, ore('cassiterite_quartz_ore'))],
        'indicators': {'float': float_stones('cassiterite_float', 20, 0.03), 'plant': float_stones('thrift', 2, 0.03)},
        'placer': {'mineral': 'cassiterite', 'range': 200}},
    # -- iron
    'bog_iron': {
        'frequency': 4, 'biomes': '#c:is_swamp',
        'shape': {'type': 'layer', 'radius': [8, 14], 'thickness': 1, 'follow_surface': True}, 'top': [0, 1],
        'replace': SOIL, 'zones': [zone('crust', 0, None, ore('bog_iron'))]},
    'sedimentary_hematite': {
        'frequency': 0.8, 'host': ['sandstone', 'shale'], 'min_origin_distance': 500,
        'shape': {'type': 'layer', 'radius': [35, 45], 'thickness': [2, 3]}, 'top': [10, 36],
        'zones': [zone('bed', 0, None, ore('minecraft:iron_ore'))],
        'indicators': {'float': float_stones('hematite_float', 16, 0.01), 'plant': float_stones('ironwort', 0, 0.01)}},
    'banded_iron_formation': {
        'frequency': 0.2, 'host': ['slate', 'schist', 'quartzite', 'marble'], 'min_origin_distance': 500,
        'shape': {'type': 'layer', 'radius': [100, 130], 'thickness': [8, 15]}, 'top': [15, 50], 'grade_bias': -0.2,
        'zones': [zone('formation', 0, None, ore('banded_iron'))],
        'indicators': {'plant': float_stones('ironwort', 0, 0.004)}},
    'skarn_magnetite': {
        'frequency': 0.4, 'host': ['granite'], 'near': {'rocks': ['limestone', 'dolomite', 'marble'], 'radius': 70},
        'shape': {'type': 'lens', 'radius': [10, 18], 'thickness': [10, 16]}, 'bodies': {'count': [1, 2], 'spread': 14},
        'top': [6, 30], 'zones': [zone('skarn', 0, None, ore('magnetite_ore', 4), ore('chalcopyrite_ore'))],
        'indicators': {'float': float_stones('magnetite_float', 14, 0.02)},
        'placer': {'mineral': 'magnetite', 'range': 150}},
    'siderite_bed': {
        'frequency': 1.0, 'host': ['shale'],
        'shape': {'type': 'layer', 'radius': [20, 35], 'thickness': [1, 2]}, 'top': [10, 40],
        'zones': [zone('bed', 0, None, ore('siderite_ore'))]},
    # -- lead, zinc, silver
    'mvt_lead_zinc': {
        'frequency': 0.8, 'host': ['limestone', 'dolomite'], 'min_origin_distance': 500,
        'shape': {'type': 'lens', 'radius': [4, 8], 'thickness': [5, 9]}, 'bodies': {'count': [4, 7], 'spread': 22},
        'top': [8, 40], 'zones': [zone('fill', 0, None, ore('galena_ore', 4), ore('sphalerite_ore', 3),
                                       ore('fluorite_ore', 1.5), ore('barite_ore', 1.5))],
        'indicators': {'float': float_stones('galena_float', 16, 0.01), 'plant': float_stones('calamine_violet', 2, 0.02)}},
    'hydrothermal_lead_vein': {
        'frequency': 0.5, 'host': ['slate', 'andesite'], 'min_origin_distance': 500,
        'shape': {'type': 'vein', 'length': [30, 60], 'thickness': [1, 3], 'depth': 50, 'dip': [65, 90]},
        'replace': SOIL, 'zones_from': 'surface', 'zones': [
            zone('gossan', 0, 5, ore('gossan')),
            zone('oxide', 5, 16, ore('smithsonite_ore'), ore('galena_ore')),
            # the lode carries silver (docs/015: 0.2-0.5% Ag): pockets of silver ore among the galena
            zone('primary', 16, None, ore('galena_ore', 4, 0.1), ore('sphalerite_ore', 2), ore('pyrite_ore'), ore('silver_ore', 0.4))],
        'indicators': {'float': float_stones('galena_float', 24, 0.03), 'plant': float_stones('leadwort', 2, 0.04)}},
    'silver_vein': {
        'frequency': 0.1, 'host': ['slate', 'andesite'],
        'shape': {'type': 'vein', 'length': [15, 30], 'thickness': [1, 2], 'depth': 40, 'dip': [65, 90]},
        'top': [30, 50], 'grade_bias': 0.3, 'zones': [zone('bonanza', 0, None, ore('silver_ore'))]},
    # -- gold
    'quartz_gold_vein': {
        'frequency': 0.3, 'host': ['schist', 'slate', 'quartzite', 'granite'], 'min_origin_distance': 600,
        'shape': {'type': 'vein', 'length': [20, 40], 'thickness': [1, 2], 'depth': 40, 'dip': [60, 90]},
        'top': [0, 8], 'zones': [zone('reef', 0, None, ore('minecraft:gold_ore'))],
        'placer': {'mineral': 'gold', 'range': 200}},
    # -- fuel
    'peat_bog': {
        'frequency': 3, 'biomes': '#c:is_swamp',
        'shape': {'type': 'layer', 'radius': [10, 18], 'thickness': [1, 2], 'follow_surface': True},
        'replace': SOIL, 'zones': [zone('peat', 0, None, ore('peat'))]},
    'lignite_seam': {
        'frequency': 0.8, 'host': ['sandstone', 'shale'],
        'shape': {'type': 'layer', 'radius': [30, 50], 'thickness': [3, 6]}, 'top': [6, 20],
        'zones': [zone('seam', 0, None, ore('lignite_seam'))],
        'accessories': [{'block': 'trtr:fireclay', 'side': 'below', 'thickness': 1}]},
    'bituminous_coalfield': {
        'frequency': 0.35, 'host': ['shale', 'sandstone'], 'min_origin_distance': 800,
        'shape': {'type': 'layer', 'radius': [90, 140], 'thickness': [1, 3]}, 'bodies': {'count': [2, 4], 'spread': 9},
        'top': [12, 40], 'zones': [zone('seam', 0, None, ore('bituminous_coal_seam'))],
        'accessories': [{'block': 'trtr:fireclay', 'side': 'below', 'thickness': 2},
                        {'block': 'trtr:siderite_ore', 'side': 'above', 'thickness': 1, 'chance': 0.12}]},
    'anthracite_seam': {
        'frequency': 0.2, 'host': ['slate', 'schist', 'quartzite'], 'min_origin_distance': 900,
        'shape': {'type': 'layer', 'radius': [60, 90], 'thickness': [1, 3]}, 'bodies': {'count': [1, 3], 'spread': 9},
        'top': [15, 45], 'zones': [zone('seam', 0, None, ore('anthracite_seam'))]},
    # -- chemical minerals
    'rock_salt_bed': {
        'frequency': 0.25, 'host': ['red_sandstone', 'sandstone', 'shale'], 'min_origin_distance': 1000,
        'shape': {'type': 'layer', 'radius': [50, 80], 'thickness': [6, 12]}, 'top': [25, 50],
        'zones': [zone('potash', 0, 2, ore('sylvite_ore'), ore('rock_salt', 2)), zone('salt', 2, None, ore('rock_salt'))],
        'accessories': [{'block': 'trtr:gypsum_rock', 'side': 'above', 'thickness': 2, 'chance': 0.8}],
        # salt springs at the surface over the bed (docs/015: a brine spring is the surface sign of rock salt)
        'indicators': {'float': float_stones('salt_spring', 0, 0.002), 'plant': float_stones('saltwort', 0, 0.006)}},
    'salt_dome': {
        'frequency': 0.08, 'host': ['sandstone', 'shale', 'limestone', 'dolomite'], 'min_origin_distance': 1000,
        'shape': {'type': 'pipe', 'radius': [14, 22], 'depth': 80}, 'top': [10, 24],
        'zones': [zone('cap', 0, 4, ore('sulfur_ore'), ore('gypsum_rock', 2)), zone('salt', 4, None, ore('rock_salt'))],
        'indicators': {'float': float_stones('salt_spring', 2, 0.01), 'plant': float_stones('saltwort', 2, 0.02)}},
    'salt_lake': {
        'frequency': 1.0, 'biomes': ['#c:is_desert', '#c:is_badlands'], 'min_origin_distance': 600,
        'shape': {'type': 'layer', 'radius': [8, 16], 'thickness': 1, 'follow_surface': True},
        'replace': SOIL + ['minecraft:terracotta'], 'zones': [zone('crust', 0, None, ore('rock_salt', 5), ore('gypsum_rock'))],
        'indicators': {'plant': float_stones('saltwort', 4, 0.03)}},
    'gypsum_bed': {
        'frequency': 0.6, 'host': ['limestone', 'dolomite', 'shale'],
        'shape': {'type': 'layer', 'radius': [25, 40], 'thickness': [2, 5]}, 'top': [8, 35],
        'zones': [zone('bed', 0, None, ore('gypsum_rock'))]},
    'volcanic_sulfur': {
        'frequency': 0.4, 'host': ['andesite', 'basalt', 'tuff'], 'min_origin_distance': 700,
        'shape': {'type': 'lens', 'radius': [5, 9], 'thickness': [4, 8]}, 'bodies': {'count': [1, 3], 'spread': 12},
        'top': [0, 6], 'zones': [zone('fumarole', 0, None, ore('sulfur_ore'))]},
    'pyrite_nodules': {
        'frequency': 1.0, 'host': ['shale'],
        'shape': {'type': 'lens', 'radius': [2, 3], 'thickness': [3, 4]}, 'bodies': {'count': [3, 6], 'spread': 16},
        'top': [6, 40], 'zones': [zone('nodule', 0, None, ore('pyrite_ore'))]},
    'phosphorite_bed': {
        'frequency': 0.4, 'host': ['shale', 'limestone'],
        'shape': {'type': 'layer', 'radius': [25, 45], 'thickness': [1, 3]}, 'top': [10, 40],
        'zones': [zone('bed', 0, None, ore('phosphorite'))]},
    'bauxite_cap': {
        'frequency': 2.0, 'biomes': ['#minecraft:is_jungle', '#minecraft:is_savanna'],
        'shape': {'type': 'layer', 'radius': [14, 24], 'thickness': [2, 3], 'follow_surface': True}, 'top': [1, 2],
        'replace': SOIL, 'zones': [zone('cap', 0, None, ore('bauxite'))],
        'accessories': [{'block': 'trtr:laterite', 'side': 'below', 'thickness': 3}]},
    'kaolin_pit': {
        'frequency': 0.6, 'host': ['granite'],
        'shape': {'type': 'layer', 'radius': [10, 18], 'thickness': [3, 5], 'follow_surface': True}, 'top': [2, 3],
        'replace': SOIL, 'zones': [zone('crust', 0, None, ore('kaolin'))]},
    'graphite_schist': {
        'frequency': 0.3, 'host': ['schist', 'marble'],
        'shape': {'type': 'lens', 'radius': [6, 10], 'thickness': [5, 8]}, 'top': [8, 40],
        'zones': [zone('lens', 0, None, ore('graphite_ore'))]},
    'manganese_bed': {
        'frequency': 0.4, 'host': ['shale', 'sandstone', 'limestone'],
        'shape': {'type': 'layer', 'radius': [20, 30], 'thickness': [1, 2]}, 'top': [6, 30],
        'zones': [zone('bed', 0, None, ore('pyrolusite_ore'))]},
    'chromite_pods': {
        'frequency': 0.08, 'host': ['gabbro', 'serpentinite'], 'min_origin_distance': 2000,
        'shape': {'type': 'lens', 'radius': [3, 5], 'thickness': [4, 6]}, 'bodies': {'count': [2, 4], 'spread': 14},
        'top': [6, 40], 'zones': [zone('pod', 0, None, ore('chromite_ore'))],
        'placer': {'mineral': 'chromite', 'range': 150}},
    # -- docs/034: the rest of the chemical-minerals table
    'nitre_cave_earth': {  # cave floors in limestone country: small patches, a few blocks each
        'frequency': 0.6, 'host': ['limestone', 'dolomite'],
        'shape': {'type': 'lens', 'radius': [2, 4], 'thickness': [1, 2]}, 'bodies': {'count': [2, 4], 'spread': 10},
        'top': [6, 30], 'replace': ['minecraft:dirt', 'minecraft:gravel', 'minecraft:clay'],
        'zones': [zone('earth', 0, None, ore('nitre_earth'))]},
    'nitre_cliff_earth': {  # under dry cliffs: a thin crust in deserts and badlands
        'frequency': 0.8, 'biomes': ['#c:is_desert', '#c:is_badlands'], 'min_origin_distance': 400,
        'shape': {'type': 'layer', 'radius': [3, 6], 'thickness': 1, 'follow_surface': True}, 'top': [1, 2],
        'replace': SOIL + ['minecraft:terracotta'], 'zones': [zone('crust', 0, None, ore('nitre_earth'))]},
    'alunite_zone': {
        'frequency': 0.3, 'host': ['andesite', 'tuff', 'basalt'], 'min_origin_distance': 600,
        'shape': {'type': 'lens', 'radius': [6, 10], 'thickness': [5, 9]}, 'top': [2, 14],
        'zones': [zone('alteration', 0, None, ore('alunite_ore', 3), ore('kaolin'))]},
    'cryolite_pegmatite': {
        'frequency': 0.03, 'host': ['granite'], 'min_origin_distance': 2000,
        'shape': {'type': 'lens', 'radius': [3, 5], 'thickness': [4, 6]}, 'top': [10, 40],
        'zones': [zone('pegmatite', 0, None, ore('cryolite_ore', 2), ore('fluorite_ore'), ore('siderite_ore', grade_bias=-0.5))]},
    'skarn_scheelite': {
        'frequency': 0.15, 'host': ['granite'], 'near': {'rocks': ['limestone', 'dolomite', 'marble'], 'radius': 70},
        'min_origin_distance': 2000, 'shape': {'type': 'lens', 'radius': [5, 9], 'thickness': [5, 8]},
        'bodies': {'count': [1, 2], 'spread': 12}, 'top': [8, 36],
        'zones': [zone('skarn', 0, None, ore('scheelite_ore', 3), ore('magnetite_ore', grade_bias=-0.5))]},
    'nickel_laterite': {
        'frequency': 0.6, 'biomes': ['#minecraft:is_jungle', '#minecraft:is_savanna'], 'min_origin_distance': 2000,
        'shape': {'type': 'layer', 'radius': [14, 22], 'thickness': [2, 3], 'follow_surface': True}, 'top': [2, 3],
        'replace': SOIL, 'zones': [zone('saprolite', 0, None, ore('garnierite_ore', 2), ore('laterite'))],
        'accessories': [{'block': 'trtr:laterite', 'side': 'above', 'thickness': 2}]},
    'nickel_sulfide': {
        'frequency': 0.08, 'host': ['gabbro', 'serpentinite'], 'min_origin_distance': 2000,
        'shape': {'type': 'lens', 'radius': [5, 9], 'thickness': [4, 7]}, 'bodies': {'count': [1, 3], 'spread': 12},
        'top': [10, 44], 'zones': [zone('massive', 0, None, ore('pentlandite_ore', 3), ore('pyrite_ore'), ore('chalcopyrite_ore', grade_bias=-0.3))]},
    # salt lakes differ from lake to lake: natron, borax and Glauber's salt each have their own
    'natron_lake': {
        'frequency': 0.3, 'biomes': ['#c:is_desert', '#c:is_badlands'], 'min_origin_distance': 1000,
        'shape': {'type': 'layer', 'radius': [8, 14], 'thickness': 1, 'follow_surface': True},
        'replace': SOIL + ['minecraft:terracotta'], 'zones': [zone('crust', 0, None, ore('natron_crust', 4), ore('rock_salt'))],
        'indicators': {'plant': float_stones('saltwort', 4, 0.03)}},
    'borax_lake': {
        'frequency': 0.15, 'biomes': ['#c:is_desert', '#c:is_badlands'], 'min_origin_distance': 1500,
        'shape': {'type': 'layer', 'radius': [6, 12], 'thickness': 1, 'follow_surface': True},
        'replace': SOIL + ['minecraft:terracotta'], 'zones': [zone('crust', 0, None, ore('borax_crust', 3), ore('rock_salt'))],
        'indicators': {'plant': float_stones('saltwort', 4, 0.03)}},
    'mirabilite_lake': {
        'frequency': 0.3, 'biomes': ['#c:is_desert', '#c:is_badlands'], 'min_origin_distance': 1000,
        'shape': {'type': 'layer', 'radius': [8, 14], 'thickness': 1, 'follow_surface': True},
        'replace': SOIL + ['minecraft:terracotta'], 'zones': [zone('crust', 0, None, ore('mirabilite_crust', 4), ore('gypsum_rock'))],
        'indicators': {'plant': float_stones('saltwort', 4, 0.03)}},
    'quartz_sand_beach': {
        'frequency': 0.8, 'biomes': ['#minecraft:is_beach', '#minecraft:is_river'],
        'shape': {'type': 'layer', 'radius': [6, 12], 'thickness': [1, 2], 'follow_surface': True},
        'replace': ['minecraft:sand', 'minecraft:gravel', 'minecraft:dirt', 'minecraft:grass_block'],
        'zones': [zone('sand', 0, None, ore('quartz_sand'))]},
    'diatomite_bed': {
        'frequency': 0.8, 'biomes': ['#c:is_swamp', '#minecraft:is_river'],
        'shape': {'type': 'layer', 'radius': [5, 9], 'thickness': [1, 2], 'follow_surface': True},
        'replace': SOIL + ['minecraft:sand', 'minecraft:gravel', 'minecraft:clay'],
        'zones': [zone('bed', 0, None, ore('diatomite'))]},
    'cinnabar_veins': {
        'frequency': 0.25, 'host': ['andesite', 'tuff', 'basalt'], 'min_origin_distance': 800,
        'shape': {'type': 'vein', 'length': [12, 24], 'thickness': [1, 2], 'depth': 25, 'dip': [60, 90]},
        'bodies': {'count': [2, 3], 'spread': 6}, 'top': [0, 10],
        'zones': [zone('vein', 0, None, ore('cinnabar_ore'))],
        'placer': {'mineral': 'cinnabar', 'range': 120}},
    # final round (docs/034): chrysotile asbestos in serpentinite, a stockwork of thin veins near the surface
    'serpentinite_asbestos': {
        'frequency': 0.6, 'host': ['serpentinite'],
        'shape': {'type': 'lens', 'radius': [6, 10], 'thickness': [4, 7]}, 'top': [1, 10], 'fill': 0.45,
        'zones': [zone('stockwork', 0, None, ore('asbestos_vein'))]},
}
for name, value in DEPOSITS.items():
    write(f'data/trtr/trtr/deposit/{name}.json', value)
# White quartz sand makes clear glass (docs/015): the same batch as crushed quartz, 0.003 mol of iron instead of the 0.04 of yellow sand.
write('data/trtr/recipe/glass_batch_quartz_sand.json', {
    'type': 'minecraft:crafting_shapeless', 'category': 'misc',
    'ingredients': [{'item': 'trtr:quartz_sand'}, {'item': 'trtr:potash'}, {'tag': 'trtr:glass_lime'}],
    'result': {'id': 'trtr:glass_batch', 'count': 1, 'components': {'trtr:composition': {
        'silica': 5.4, 'hematite': 0.003, 'potassium_carbonate': 0.9, 'calcium_carbonate': 0.9}}}})
# Seed values of what is neither crafted nor priced by its contents.
write('data/trtr/trtr/economy/geology.json', {'values': {'trtr:salt_spring': {'0': 0.5}, 'trtr:waste_rock_dump': {'0': 0.02},
                                                         '~borax': {'0': 2.0}, 'trtr:serpentinite': {'0': 0.1},
                                                         'trtr:asbestos_vein': {'0': 0.5}}})

# ---- game test template: a 32x48x32 empty box for generating a whole ore body into
def structure_nbt(size):
    def name(text):
        raw = text.encode()
        return struct.pack('>H', len(raw)) + raw

    def int_list(values):
        return struct.pack('>bi', 3, len(values)) + b''.join(struct.pack('>i', v) for v in values)

    body = b'\x03' + name('DataVersion') + struct.pack('>i', 3955)
    body += b'\x09' + name('size') + int_list(size)
    body += b'\x09' + name('palette') + struct.pack('>bi', 10, 1) + b'\x08' + name('Name') + name('minecraft:air') + b'\x00'
    body += b'\x09' + name('blocks') + struct.pack('>bi', 10, 0)
    body += b'\x09' + name('entities') + struct.pack('>bi', 10, 0)
    return b'\x0a' + name('') + body + b'\x00'


template = ROOT.parents[1] / 'gameTest/resources/data/trtr/structure/geology_box.nbt'
template.parent.mkdir(parents=True, exist_ok=True)
with gzip.GzipFile(template, 'wb', mtime=0) as handle:
    handle.write(structure_nbt([32, 48, 32]))

# ---- translations
t = {
    'block.trtr.quartz_sand': ('石英砂', 'Quartz Sand'), 'block.trtr.salt_spring': ('盐泉', 'Salt Spring'),
    'block.trtr.diatomite': ('硅藻土', 'Diatomite'),
    'block.trtr.asbestos_vein': ('石棉脉', 'Asbestos Vein'),
    'tooltip.trtr.asbestos_vein': ('蛇纹岩里的纤维细脉，挖开出石棉；挖的时候戴口罩', 'Fibre veins in serpentinite; mining them gives asbestos. Wear a mask while you dig'),
    'message.trtr.salt_spring': ('一洼发苦的卤水，边上结着白霜：下面有盐', 'A pool of bitter brine with a white crust round it: salt lies below'),
    'item.trtr.ore_chunk': ('矿块', 'Ore Chunk'), 'item.trtr.ore_chunk.named': ('%s矿块', '%s Ore Chunk'),
    'grade.trtr.poor': ('贫', 'poor'), 'grade.trtr.medium': ('中', 'medium'), 'grade.trtr.rich': ('富', 'rich'),
    'message.trtr.assay': ('断口：%s，品位%s', 'Fracture: %s, %s grade'),
    'message.trtr.assay_plain': ('断口：%s', 'Fracture: %s'),
    'message.trtr.assay_unknown': ('看不出是什么矿', 'No recognisable ore mineral'),
    'message.trtr.pan_nothing': ('淘不出重砂', 'No heavy sand in the pan'),
    'message.trtr.pan_trace': ('盘底有一点%s重砂', 'A trace of %s heavy sand'),
    'message.trtr.pan_some': ('盘底有一些%s重砂', 'Some %s heavy sand'),
    'message.trtr.pan_much': ('盘底满是%s重砂', 'The pan is full of %s heavy sand'),
    'sand.trtr.black': ('黑色', 'black'), 'sand.trtr.yellow': ('黄色', 'yellow'), 'sand.trtr.red': ('红色', 'red'),
}
# One usage line each (shown by integration.UsageTooltips). Hardness: GeologyModule.HARDNESS and RockType against
# mining.RockHardness (flint 6.5, crude stone 5, copper 3-4, bronze up to ~5, wrought iron 4.5, hardened steel up to 7.5).
# Next steps: where the mineral reacts (compat.recipes.ReactionDevices), what the devices accept.
t.update({
    'tooltip.trtr.gabbro': ('硬（6.5）：燧石和淬硬的钢才切得动；镍黄铁矿和铬铁矿长在里面',
                            'Hard (6.5): flint or hardened steel; pentlandite and chromite lie in it'),
    'tooltip.trtr.quartzite': ('很硬（7）：只有淬硬的好钢切得动，别的镐挖着又慢又崩刃',
                               'Very hard (7): only well-hardened steel cuts it, anything else is slow and chips'),
    'tooltip.trtr.shale': ('软而成层；当顶板极易冒落，巷道要密密支护', 'Soft and bedded; as a roof it falls easily, so set props close'),
    'tooltip.trtr.dolomite': ('配黏土做白云石砖，碱性炉衬用', 'With clay it makes dolomite bricks for a basic lining'),
    'tooltip.trtr.rock_salt': ('当顶板容易冒落；打碎溶进水就是卤水', 'Falls easily as a roof; dissolved, it makes brine'),
    'tooltip.trtr.gypsum_rock': ('用磨盘或石磨磨成石膏粉，一块出十份', 'Grind it in a millstone or quern: ten measures of gypsum a block'),
    'tooltip.trtr.kaolin': ('近乎纯的高岭石，用锹挖', 'Nearly pure kaolinite; dig it with a shovel'),
    'tooltip.trtr.laterite': ('热带的红色风化土；底下可能有铝土矿和镍矿。挖开偶尔掉赭石',
                              'Red tropical weathering crust; bauxite and nickel ore may lie beneath. Sometimes yields ochre'),
    'tooltip.trtr.lignite_seam': ('褐煤层；放瓦斯，当顶板容易冒落。挖出褐煤', 'Brown coal; gives off firedamp and falls easily as a roof'),
    'tooltip.trtr.bituminous_coal_seam': ('烟煤层；放瓦斯，当顶板容易冒落；采空区渗酸水。挖出煤',
                                          'Bituminous coal; gives off firedamp, falls easily as a roof, and worked-out ground seeps acid water'),
    'tooltip.trtr.anthracite_seam': ('无烟煤层；放瓦斯，当顶板容易冒落。挖出无烟煤', 'Anthracite; gives off firedamp and falls easily as a roof'),
    'tooltip.trtr.quartz_sand': ('几乎不含铁的白沙：配出的玻璃无色', 'White sand with almost no iron: it makes colourless glass'),
    'tooltip.trtr.diatomite': ('轻而多孔，做五氧化二钒触媒的载体', 'Light and porous: the carrier for the vanadium catalyst'),
    'tooltip.trtr.salt_spring': ('下面是岩盐；拿空陶罐或木桶右键舀卤水，舀不完', 'Rock salt lies below; use an empty jar or bucket on it for brine, endlessly'),
    'tooltip.trtr.chalcopyrite_ore': ('原生硫化铜矿，带一点金银铂：敲碎后先焙烧（放二氧化硫），再入坩埚炼铜。露天堆着会渗酸水',
                                      'Primary copper sulfide with a little gold, silver and platinum: crush, roast (it gives off sulfur dioxide), '
                                      'then smelt. Heaped in the open it seeps acid'),
    'tooltip.trtr.cassiterite_quartz_ore': ('很硬（7）。锡石重，敲碎后淘洗或重选得锡砂，配木炭入坩埚',
                                            'Very hard (7). The tinstone is heavy: crush, wash or jig out the black sand, smelt it with charcoal'),
    'tooltip.trtr.bog_iron': ('沼泽里的褐铁矿，软，含磷高：炼出的铁冷脆', 'Soft swamp limonite, high in phosphorus: its iron is cold-short'),
    'tooltip.trtr.gossan': ('铁帽：矿脉风化后的锈色盖层，往下挖是铜或铅锌矿。挖开偶尔掉赭石',
                            'The rusty cap of a weathered vein: copper or lead-zinc ore lies below. Sometimes yields ochre'),
    'tooltip.trtr.magnetite_ore': ('硬（6）；带一点钒，高炉铁水里的钒能吹成钒渣。磁石能把它从碎矿里吸出来',
                                   'Hard (6); carries a little vanadium, which the converter blows into vanadium slag. '
                                   'A lodestone picks it out of crushed ore'),
    'tooltip.trtr.banded_iron': ('硬（6.5），赤铁矿和磁铁矿成层，脉石多：先选矿再炼', 'Hard (6.5), hematite and magnetite in bands with much gangue: dress it first'),
    'tooltip.trtr.siderite_ore': ('碳酸铁带锰：入窑焙烧后好还原，炼出的生铁含锰', 'Iron carbonate with manganese: roast it first; its pig iron carries manganese'),
    'tooltip.trtr.galena_ore': ('软（2.75），含银。敲碎投进铅锅或焙烧后入坩埚炼铅；炼的时候冒铅烟',
                                'Soft (2.75), silver-bearing. Crush it for the lead pan, or roast and smelt; it gives off lead fume'),
    'tooltip.trtr.sphalerite_ore': ('闪锌矿：先焙烧成氧化锌（放二氧化硫），再进下行蒸馏罐配木炭蒸锌',
                                    'Zinc blende: roast it to zinc oxide (sulfur dioxide comes off), then distil the zinc with charcoal in the retort'),
    'tooltip.trtr.smithsonite_ore': ('炉甘石：敲碎配木炭进下行蒸馏罐蒸锌；或配铜进渗锌坩埚做黄铜',
                                     'Calamine: crush and distil with charcoal in the downward retort for zinc, or pack it with copper for brass'),
    'tooltip.trtr.silver_ore': ('软（2.5），辉银矿带自然银：敲碎投进铅锅，银进铅，再灰吹', 'Soft (2.5): crush it into the lead pan; the silver goes into the lead for cupelling'),
    'tooltip.trtr.pyrolusite_ore': ('软锰矿：矿块单独放进合成格拣出玻璃皂，去掉玻璃的绿色；进高炉铁水含锰', 'Pyrolusite: alone in the crafting grid a lump gives glassmaker\'s soap, which clears the green from glass; in the blast furnace its manganese goes into the iron'),
    'tooltip.trtr.chromite_ore': ('铬铁矿：电弧炉 1900 K 以上炭还原，或铝热罐，出铬', 'Chromite: reduce it with carbon in the arc furnace above 1900 K, or by thermite'),
    'tooltip.trtr.cinnabar_ore': ('朱砂：进下行蒸馏罐蒸出汞，拿玻璃瓶接。汞蒸气有毒，焙烧也放汞',
                                  'Cinnabar: distil the mercury in the downward retort and catch it in a glass bottle. The vapour is poison'),
    'tooltip.trtr.pyrite_ore': ('黄铁矿：焙烧放二氧化硫可制酸；风化床上长绿矾；蒸馏罐蒸出硫。露天堆着会渗酸水',
                                'Pyrite: roast it for sulfur dioxide and acid, weather it for green vitriol, distil it for sulfur. '
                                'Heaped in the open it seeps acid'),
    'tooltip.trtr.sulfur_ore': ('自然硫：进蒸馏罐提纯成硫磺。烧起来是呛人的二氧化硫', 'Native sulfur: distil it in the retort; it burns to choking sulfur dioxide'),
    'tooltip.trtr.fluorite_ore': ('萤石：加硫酸在铅甑里出氢氟酸；也是炉渣的熔剂', 'Fluorspar: with sulfuric acid in the lead retort it gives hydrofluoric acid'),
    'tooltip.trtr.barite_ore': ('重晶石：电弧炉里炭还原成硫化钡，是钡化合物的起点', 'Barite: carbon reduces it to barium sulfide in the arc furnace, the start of the barium chain'),
    'tooltip.trtr.bauxite': ('铝土矿：溶出器里用浓碱液在 420 K 溶出，得氧化铝', 'Bauxite: digest it in strong lye at 420 K in the digester for alumina'),
    'tooltip.trtr.phosphorite': ('磷灰石：加硫酸成过磷酸钙；电弧炉里配砂和炭出磷', 'Apatite: with sulfuric acid it makes superphosphate; in the arc furnace with sand and carbon, phosphorus'),
    'tooltip.trtr.nitre_earth': ('硝土：在浸出槽里淋洗，硝水配草木灰液出硝石', 'Leach it; the liquor with potash lye gives saltpetre'),
    'tooltip.trtr.alunite_ore': ('明矾石：入窑焙烧后水浸出明矾', 'Alunite: roast it in a kiln, then leach out the alum'),
    'tooltip.trtr.cryolite_ore': ('冰晶石，几乎是纯的，可直接投进铝电解槽', 'Nearly pure cryolite: it goes straight into the aluminium cell'),
    'tooltip.trtr.molybdenite_ore': ('辉钼矿：入窑焙烧成三氧化钼（别过 1400 K，会升华），再在管式炉里通氢还原',
                                     'Molybdenite: roast to the oxide (it sublimes past 1400 K), then reduce it with hydrogen in the tube furnace'),
    'tooltip.trtr.scheelite_ore': ('白钨矿：盐酸分解出三氧化钨，再在管式炉里通氢还原', 'Scheelite: hydrochloric acid gives tungstic oxide, hydrogen reduces it in the tube furnace'),
    'tooltip.trtr.garnierite_ore': ('红土镍矿：入窑焙烧成氧化镍，再配木炭进坩埚炉 1300 K 以上',
                                    'Laterite nickel: roast to nickel oxide, then smelt with charcoal above 1300 K'),
    'tooltip.trtr.pentlandite_ore': ('硫化镍矿，含镍少：焙烧（放二氧化硫）后配木炭进坩埚炉', 'Nickel sulfide, lean: roast (it gives off sulfur dioxide) and smelt with charcoal'),
    'tooltip.trtr.natron_crust': ('盐湖的天然碱：溶在水里结晶出纯碱', 'Lake soda: dissolve it and crystallise the soda ash'),
    'tooltip.trtr.borax_crust': ('盐湖的硼砂：溶在水里重结晶出硼砂', 'Lake borax: dissolve and recrystallise it'),
    'tooltip.trtr.mirabilite_crust': ('盐湖的芒硝：溶在水里结晶出硫酸钠', 'Lake mirabilite: dissolve it and crystallise the sodium sulfate'),
    'tooltip.trtr.cassiterite_float': ('锡矿脉的转石：附近二十格内的花岗岩里有锡石脉石英', 'Float from a tin vein: cassiterite quartz lies in granite within twenty blocks'),
    'tooltip.trtr.galena_float': ('铅矿的转石：附近有方铅矿', 'Float from a lead deposit: galena lies nearby'),
    'tooltip.trtr.hematite_float': ('赤铁矿的转石：附近的砂岩、页岩下面有赤铁矿层', 'Float from a hematite bed beneath the nearby sandstone or shale'),
    'tooltip.trtr.magnetite_float': ('磁铁矿的转石：附近的花岗岩里有矽卡岩磁铁矿；捡起来四块里约有一块是天然磁石',
                                     'Float from a skarn: magnetite lies in the granite nearby; about one in four is a natural lodestone'),
    'tooltip.trtr.copper_flower': ('长在铜矿上方', 'Grows over copper ore'),
    'tooltip.trtr.calamine_violet': ('长在石灰岩里的铅锌矿上方', 'Grows over lead-zinc ore in limestone'),
    'tooltip.trtr.leadwort': ('长在铅矿脉上方', 'Grows over a lead vein'),
    'tooltip.trtr.thrift': ('长在锡矿脉上方', 'Grows over a tin vein'),
    'tooltip.trtr.ironwort': ('长在铁矿层上方', 'Grows over an iron bed'),
    'tooltip.trtr.saltwort': ('长在盐层、盐湖和盐丘上', 'Grows over salt beds, salt lakes and salt domes'),
})
for table, prefix in [(ROCKS, 'block'), (GRADED_ORES, 'block'), (PLAIN_ORES, 'block'), (FUEL_BLOCKS, 'block'),
                      (FLOATS, 'block'), (PLANTS, 'block'), (ITEMS, 'item')]:
    for name, value in table.items():
        t[f'{prefix}.trtr.{name}'] = (value[0], value[1])
SUBSTANCES = {
    'sulfur': ('自然硫', 'Sulfur'), 'phosphorus': ('磷', 'Phosphorus'), 'silver': ('银', 'Silver'), 'gold': ('金', 'Gold'),
    'arsenic': ('砷', 'Arsenic'), 'graphite': ('石墨', 'Graphite'), 'cassiterite': ('锡石', 'Cassiterite'),
    'pyrolusite': ('软锰矿', 'Pyrolusite'), 'chalcopyrite': ('黄铜矿', 'Chalcopyrite'), 'pyrite': ('黄铁矿', 'Pyrite'),
    'galena': ('方铅矿', 'Galena'), 'sphalerite': ('闪锌矿', 'Sphalerite'), 'cinnabar': ('朱砂', 'Cinnabar'),
    'acanthite': ('辉银矿', 'Acanthite'), 'dolomite': ('白云石', 'Dolomite'), 'siderite': ('菱铁矿', 'Siderite'),
    'smithsonite': ('炉甘石', 'Smithsonite'), 'goethite': ('褐铁矿', 'Limonite'), 'gibbsite': ('三水铝石', 'Gibbsite'),
    'sodium_chloride': ('石盐', 'Halite'), 'sylvite': ('钾盐', 'Sylvite'), 'gypsum': ('石膏', 'Gypsum'),
    'anhydrite': ('硬石膏', 'Anhydrite'), 'barite': ('重晶石', 'Barite'), 'fluorite': ('萤石', 'Fluorite'),
    'tricalcium_phosphate': ('磷灰石', 'Apatite'), 'chromite': ('铬铁矿', 'Chromite'), 'wolframite': ('黑钨矿', 'Wolframite'),
    'molybdenite': ('辉钼矿', 'Molybdenite'), 'alunite': ('明矾石', 'Alunite'), 'scheelite': ('白钨矿', 'Scheelite'), 'garnierite': ('硅镁镍矿', 'Garnierite'),
    'pentlandite': ('镍黄铁矿', 'Pentlandite'), 'borax': ('硼砂', 'Borax'), 'burnt_alum': ('烧明矾', 'Burnt alum'),
    'nickel_oxide': ('氧化镍', 'Nickel oxide'), 'platinum': ('铂', 'Platinum'),
    'serpentine': ('蛇纹石', 'Serpentine'), 'azurite': ('蓝铜矿', 'Azurite'),
}
for name, value in SUBSTANCES.items():
    t['substance.trtr.' + name] = value
lang(t)
print('Geology data generated.')

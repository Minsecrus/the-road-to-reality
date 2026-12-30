"""M3a lime and glass (docs/013): recipes, models, loot, tags, interim worldgen, translations."""
from model_kit.fire import Model, Solid, facing_states, item_looks, masonry, plain_states
from trtr_gen import (block_item_model, block_loot, drops_self, ident, item, item_model, lang, pool,
                      shaped, shapeless, tag, unlock, write)

# Glass batch compositions, mol per batch: SiO2 6 : alkali 1 : CaCO3 1 scaled to one piece of potash (0.9 mol).
# Keep in step with process.GlassRules (GlassRulesTest compares the two).
SAND = {'silica': 5.4, 'hematite': 0.04}
QUARTZ = {'silica': 5.4, 'hematite': 0.003}
POTASH_LIME = {'potassium_carbonate': 0.9, 'calcium_carbonate': 0.9}
POTASH_ONLY = {'potassium_carbonate': 0.9}


def shapeless_with(name, ingredients, output, components, count=1):
    write(f'data/trtr/recipe/{name}.json', {
        'type': 'minecraft:crafting_shapeless', 'category': 'misc',
        'ingredients': [item(value) for value in ingredients],
        'result': {'id': ident(output), 'count': count, 'components': components}})


# ---- recipes (all fit the 2x2 inventory grid)
shaped('kiln_hearth', ['BT', 'BB'], {'B': 'minecraft:brick', 'T': 'tempered_clay'})
shaped('slaking_pit', ['BB', 'SS'], {'B': 'minecraft:brick', 'S': 'loose_stone'})
shaped('annealing_oven', ['BB', 'BS'], {'B': 'minecraft:brick', 'S': 'loose_stone'})
shaped('glass_furnace', ['RR', 'RC'], {'R': 'refractory_brick', 'C': 'crucible'})
shaped('refractory_bricks', ['RR', 'RR'], {'R': 'refractory_brick'})
shaped('raw_refractory_brick', ['FG', 'GF'], {'F': 'fireclay_ball', 'G': 'grog'}, count=4)
shaped('raw_crock', ['TT', 'T '], {'T': 'tempered_clay'})
shaped('blowpipe', ['C', 'C'], {'C': 'minecraft:copper_ingot'})
shapeless('lime_mortar', ['lime_putty'] + ['#minecraft:sand'] * 3, count=4)
shapeless('hydraulic_mortar', ['hydraulic_lime'] + ['#minecraft:sand'] * 3, count=4)
shapeless('tabby', ['lime_putty', 'minecraft:clay_ball'] + ['#minecraft:sand'] * 2, count=4)
shapeless('limewash', ['lime_putty', 'minecraft:water_bucket'], count=4)
shapeless('potash', ['wood_ash'] * 3 + ['minecraft:water_bucket'])
shapeless('ash_glaze', ['wood_ash', 'minecraft:clay_ball'], count=2)
shapeless('lead_glaze', ['#trtr:glaze/lead_flux', '#minecraft:sand'], count=2)
shapeless_with('glass_batch_potash', ['minecraft:sand', 'potash', '#trtr:glass_lime'], 'glass_batch',
               {'trtr:composition': {**SAND, **POTASH_LIME}})
shapeless_with('glass_batch_potash_quartz', ['minecraft:quartz', 'potash', '#trtr:glass_lime'], 'glass_batch',
               {'trtr:composition': {**QUARTZ, **POTASH_LIME}})
shapeless_with('glass_batch_limeless', ['minecraft:sand', 'potash'], 'glass_batch',
               {'trtr:composition': {**SAND, **POTASH_ONLY}})
shapeless_with('raw_crock_ash_glazed', ['raw_crock', 'ash_glaze'], 'raw_crock', {'trtr:glaze': 'ash'})
shapeless_with('raw_crock_lead_glazed', ['raw_crock', 'lead_glaze'], 'raw_crock', {'trtr:glaze': 'lead'})
shapeless_with('raw_crock_salt_glazed', ['raw_crock', '#trtr:glaze/salt'], 'raw_crock', {'trtr:glaze': 'salt'})
for recipe, ingredient in {
        'kiln_hearth': 'minecraft:brick', 'slaking_pit': 'quicklime', 'annealing_oven': 'blowpipe',
        'glass_furnace': 'refractory_brick', 'refractory_bricks': 'refractory_brick', 'raw_refractory_brick': 'grog',
        'raw_crock': 'tempered_clay', 'blowpipe': 'potash', 'lime_mortar': 'lime_putty',
        'hydraulic_mortar': 'hydraulic_lime', 'tabby': 'lime_putty', 'limewash': 'lime_putty', 'potash': 'wood_ash',
        'ash_glaze': 'wood_ash', 'lead_glaze': 'raw_crock', 'glass_batch_potash': 'potash',
        'glass_batch_potash_quartz': 'potash', 'glass_batch_limeless': 'potash', 'raw_crock_ash_glazed': 'ash_glaze',
        'raw_crock_lead_glazed': 'lead_glaze', 'raw_crock_salt_glazed': 'raw_crock'}.items():
    unlock(recipe, ingredient)

# ---- item models
ITEMS = ['quicklime', 'hydraulic_lime', 'slaked_lime', 'fresh_lime_putty', 'lime_putty', 'lime_mortar',
         'hydraulic_mortar', 'limewash', 'fireclay_ball', 'chamotte', 'grog', 'raw_refractory_brick', 'refractory_brick',
         'wood_ash', 'potash', 'glass_batch', 'ash_glaze', 'lead_glaze']
for name in ITEMS:
    item_model(name)
# Sprites that follow the stack; the values come from com.trtr.lime.WareLooks.
for name in ['glass_flask', 'glass_retort', 'glass_tube', 'glass_lens', 'lamp_chimney', 'glass_cylinder']:
    item_looks(name, 'glass_color', {0.5: f'{name}_clear', 1: f'{name}_green'})
for name in ['raw_crock', 'crock']:
    item_looks(name, 'glaze', {0.25: f'{name}_ash_glaze', 0.5: f'{name}_lead_glaze', 0.75: f'{name}_salt_glaze'})
item_looks('blowpipe', 'gather', {1: 'blowpipe_gather'}, parent='minecraft:item/handheld')

# ---- block models and states
CUBES = ['limestone', 'marly_limestone', 'tabby', 'refractory_bricks']
for name in CUBES:
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
MORTARED = {'mortared_bricks': 'minecraft:bricks', 'mortared_refractory_bricks': 'trtr:refractory_bricks'}
for name in MORTARED:
    for suffix in ['', '_wet']:
        write(f'assets/trtr/models/block/{name}{suffix}.json', {
            'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}{suffix}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        'cured=true': {'model': f'trtr:block/{name}'}, 'cured=false': {'model': f'trtr:block/{name}_wet'}}})
    block_item_model(name)
FURNACES = ['kiln_hearth', 'glass_furnace', 'annealing_oven']


def furnace(name, lit, mouth, depth, inner, hot):
    """A wall block with its painted mouth cut into the brick."""
    brick = masonry(f'{name}_front' + ('_lit' if lit else ''), f'{name}_side', f'{name}_top', hot if lit else inner,
                    floor='fire/embers' if lit else None)
    brick['ember'] = {'in': 'fire/embers', 'glow': True}
    return Solid(**brick).fill(0, 0, 0, 16, 16, 16, 'wall').mouth(mouth, depth, 'fire' if lit else 'back', 'lining')


for lit in [False, True]:
    on = '_lit' if lit else ''
    # stoke hole in front, flue up into the shaft
    hearth = furnace('kiln_hearth', lit, {(6, 6): (6, 9), (7, 13): (5, 10)}, 4, 'fire/soot_brick', 'fire/hot_brick')
    hearth.well({(6, 9): (6, 9)}, 6, 'ember' if lit else 'hole', 'lining').well({(5, 10): (5, 10)}, 1, 'lining', 'lining')
    hearth.carve(6, 10, 6, 10, 15, 10)
    Model('kiln_hearth_side').add(hearth).write(f'kiln_hearth{on}')
    # the round gathering hole with a clay ring standing proud of the wall
    glory = furnace('glass_furnace', lit, {(4, 4): (6, 9), (5, 5): (5, 10), (6, 8): (4, 11), (9, 9): (5, 10), (10, 10): (6, 9)}, 4,
                    'fire/crucible_inside', 'fire/crucible_inside')
    Model('glass_furnace_side').add(glory).tube('z', 8, 8.5, 5.75, 1.5, -0.75, 0.5, 'fire/crucible_inside', ends='a').write(f'glass_furnace{on}')
    # a long low mouth over a sill, and the cover slab let into the top
    oven = furnace('annealing_oven', lit, {(8, 11): (3, 12)}, 6, 'fire/soot_brick', 'fire/soot_brick')
    for x0, z0, x1, z1 in [(2, 2, 14, 3), (2, 12, 14, 13), (2, 3, 3, 12), (13, 3, 14, 12)]:
        oven.carve(x0, 15, z0, x1, 16, z1)
    Model('annealing_oven_side').add(oven).box(1, 3, -0.5, 15, 4, 0, 'annealing_oven_front', hide='s').write(f'annealing_oven{on}')
for name in FURNACES:
    facing_states(name, {'lit=false': name, 'lit=true': f'{name}_lit'})
    block_item_model(name)

# An open pit: a brick rim round a hole, lime at the bottom.
# The pit shows what is in it (docs/033, `fill`): bare limed brick, lime at the bottom, lime nearly to the rim.
for fill, (depth, floor) in {0: (5, 'dry'), 1: (5, 'lime'), 2: (2, 'lime')}.items():
    pit = Solid(wall={'u': 'slaking_pit_top', 'd': 'slaking_pit_bottom', '*': 'slaking_pit_side', 'in': 'slaking_pit_side'},
                limed={'u': 'slaking_pit_top', 'd': 'slaking_pit_bottom', '*': 'slaking_pit_side', 'in': 'fire/limed_brick'},
                lime={'in': 'slaking_pit_top'}, dry={'in': 'fire/limed_brick'})
    pit.fill(0, 0, 0, 16, 16, 16, 'wall').well({(3, 12): (3, 12)}, depth, floor, 'limed')
    Model('slaking_pit_side').add(pit).write('slaking_pit' + {0: '_0', 1: '', 2: '_2'}[fill])
plain_states('slaking_pit', {'fill=0': 'slaking_pit_0', 'fill=1': 'slaking_pit', 'fill=2': 'slaking_pit_2'})
block_item_model('slaking_pit')

# ---- loot
for name in ['limestone', 'marly_limestone', 'tabby', 'refractory_bricks', 'slaking_pit'] + FURNACES:
    drops_self(name)
for name, base in MORTARED.items():  # the mortar is lost; the bricks come back
    block_loot(name, [pool(base, [{'condition': 'minecraft:survives_explosion'}])])

# ---- tags
# Wall materials for free-form masonry (docs/013, 017, 025). Rated temperatures: 1350/1500/1850/2000/2100 K.
tag('block', 'refractory/tier_1', ['minecraft:packed_mud', 'minecraft:mud_bricks', 'minecraft:cobblestone',
                                   'minecraft:mossy_cobblestone', 'minecraft:stone', 'minecraft:stone_bricks',
                                   'trtr:tabby'])
tag('block', 'refractory/tier_2', ['minecraft:bricks', 'trtr:mortared_bricks'])
tag('block', 'refractory/tier_3', ['trtr:refractory_bricks', 'trtr:mortared_refractory_bricks'])
tag('block', 'refractory/tier_4', [])
tag('block', 'refractory/tier_5', [])
tag('block', 'lining/acidic', ['minecraft:packed_mud', 'minecraft:mud_bricks', 'minecraft:cobblestone',
                               'minecraft:mossy_cobblestone', 'minecraft:stone', 'minecraft:stone_bricks', 'trtr:tabby',
                               'minecraft:bricks', 'trtr:mortared_bricks', 'trtr:refractory_bricks',
                               'trtr:mortared_refractory_bricks'])
tag('block', 'lining/basic', [])
tag('block', 'mortar_bonded', ['trtr:mortared_bricks', 'trtr:mortared_refractory_bricks'])
tag('block', 'furnace_opening', ['minecraft:iron_bars', 'minecraft:iron_trapdoor', 'minecraft:iron_door'])
tag('block', 'furnace_interior', ['minecraft:fire'])
tag('block', 'chimney', ['trtr:mortared_bricks', 'trtr:refractory_bricks', 'trtr:mortared_refractory_bricks'])
tag('block', 'mineable/pickaxe', ['trtr:limestone', 'trtr:marly_limestone', 'trtr:tabby', 'trtr:refractory_bricks',
                                  'trtr:mortared_bricks', 'trtr:mortared_refractory_bricks', 'trtr:kiln_hearth',
                                  'trtr:glass_furnace', 'trtr:annealing_oven', 'trtr:slaking_pit'], 'minecraft')
tag('item', 'glass_lime', ['trtr:quicklime', 'trtr:slaked_lime', 'trtr:lime_putty', 'trtr:limestone'])
tag('item', 'glaze/lead_flux', [])  # litharge, once the lead module exists
tag('item', 'glaze/salt', [])       # salt, once it exists

# ---- worldgen: limestone and fireclay come from the lithology and deposit generator (docs/015).
# Marly limestone has no deposit type there yet, so it keeps a small interim feature inside limestone.
write('data/trtr/worldgen/configured_feature/marly_limestone.json', {'type': 'minecraft:ore', 'config': {
    'size': 24, 'discard_chance_on_air_exposure': 0.0, 'targets': [{
        'target': {'predicate_type': 'minecraft:block_match', 'block': 'trtr:limestone'},
        'state': {'Name': 'trtr:marly_limestone'}}]}})
write('data/trtr/worldgen/placed_feature/marly_limestone.json', {'feature': 'trtr:marly_limestone', 'placement': [
    {'type': 'minecraft:count', 'count': 3}, {'type': 'minecraft:in_square'},
    {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform',
     'min_inclusive': {'absolute': 20}, 'max_inclusive': {'absolute': 128}}}, {'type': 'minecraft:biome'}]})
write('data/trtr/neoforge/biome_modifier/add_lime_rocks.json', {'type': 'neoforge:add_features',
      'biomes': '#minecraft:is_overworld', 'step': 'top_layer_modification', 'features': ['trtr:marly_limestone']})
tag('block', 'rocks/limestone', ['trtr:limestone'])

# ---- translations
t = {
 'block.trtr.limestone': ('石灰岩', 'Limestone'), 'block.trtr.marly_limestone': ('泥灰岩', 'Marly Limestone'),
 'block.trtr.tabby': ('三合土', 'Tabby'),
 'block.trtr.refractory_bricks': ('耐火砖块', 'Refractory Bricks'),
 'block.trtr.mortared_bricks': ('砂浆砌砖', 'Mortared Bricks'),
 'block.trtr.mortared_refractory_bricks': ('砂浆砌耐火砖', 'Mortared Refractory Bricks'),
 'block.trtr.kiln_hearth': ('窑膛', 'Kiln Hearth'), 'block.trtr.glass_furnace': ('玻璃窑口', 'Glass Furnace Mouth'),
 'block.trtr.annealing_oven': ('退火窑', 'Annealing Oven'), 'block.trtr.slaking_pit': ('消化坑', 'Slaking Pit'),
 'item.trtr.quicklime': ('生石灰', 'Quicklime'), 'item.trtr.hydraulic_lime': ('水硬石灰', 'Hydraulic Lime'),
 'item.trtr.slaked_lime': ('熟石灰', 'Slaked Lime'), 'item.trtr.fresh_lime_putty': ('新石灰膏', 'Fresh Lime Putty'),
 'item.trtr.lime_putty': ('石灰膏', 'Lime Putty'), 'item.trtr.lime_mortar': ('石灰砂浆', 'Lime Mortar'),
 'item.trtr.hydraulic_mortar': ('水硬砂浆', 'Hydraulic Mortar'), 'item.trtr.limewash': ('石灰浆', 'Limewash'),
 'item.trtr.fireclay_ball': ('耐火黏土团', 'Fireclay Ball'), 'item.trtr.chamotte': ('熟料块', 'Chamotte'),
 'item.trtr.grog': ('熟料', 'Grog'), 'item.trtr.raw_refractory_brick': ('耐火砖坯', 'Unfired Refractory Brick'),
 'item.trtr.refractory_brick': ('耐火砖', 'Refractory Brick'), 'item.trtr.wood_ash': ('草木灰', 'Wood Ash'),
 'item.trtr.potash': ('钾碱', 'Potash'), 'item.trtr.glass_batch': ('玻璃配合料', 'Glass Batch'),
 'item.trtr.blowpipe': ('吹管', 'Blowpipe'), 'item.trtr.glass_flask': ('烧瓶', 'Glass Flask'),
 'item.trtr.glass_retort': ('曲颈甑', 'Glass Retort'), 'item.trtr.glass_tube': ('玻璃导管', 'Glass Tube'),
 'item.trtr.glass_lens': ('透镜', 'Glass Lens'), 'item.trtr.lamp_chimney': ('灯罩', 'Lamp Chimney'),
 'item.trtr.glass_cylinder': ('玻璃圆筒', 'Glass Cylinder'), 'item.trtr.ash_glaze': ('灰釉浆', 'Ash Glaze'),
 'item.trtr.lead_glaze': ('铅釉浆', 'Lead Glaze'), 'item.trtr.raw_crock': ('缸坯', 'Unfired Crock'),
 'item.trtr.crock': ('陶缸', 'Stoneware Crock'),
 'message.trtr.masonry.no_interior': ('核心旁边没有内膛', 'No cavity next to the core'),
 'message.trtr.masonry.not_enclosed': ('内膛没有封闭，漏风', 'The cavity is not enclosed'),
 'message.trtr.masonry.wall_not_rated': ('壁材不耐火', 'A wall block is not rated for fire'),
 'message.trtr.masonry.too_large': ('内膛太大（上限 11×11×16）', 'The cavity is too large (limit 11x11x16)'),
 'message.trtr.masonry.not_mortared': ('必须砂浆砌筑', 'The walls must be laid in mortar'),
 'message.trtr.masonry.ok': ('内膛 %s 格 高 %s · 耐温 %s K · %s · 炉衬 %s%%', 'Cavity %s, height %s · rated %s K · %s · lining %s%%'),
 'message.trtr.masonry.mortared': ('砂浆砌筑', 'mortared'), 'message.trtr.masonry.dry': ('干砌', 'dry-laid'),
 'message.trtr.hearth_status': ('火色：%s · 燃料 %s · 窑内 %s 件 · %s', 'Fire: %s · Fuel %s · %s pieces · %s'),
 'message.trtr.glass_furnace_status': ('火色：%s · 燃料 %s · %s · %s', 'Fire: %s · Fuel %s · %s · %s'),
 'message.trtr.glass_pot_empty': ('坩埚是空的', 'pot empty'),
 'message.trtr.glass_pot_melting': ('%s，尚未澄清', '%s, not yet fined'),
 'message.trtr.glass_pot_ready': ('玻璃液 %s 份：%s，%s', '%s gathers of melt: %s, %s'),
 'message.trtr.pit_water': ('坑里有 %s 桶水', '%s buckets of water in the pit'),
 'message.trtr.pit_ageing': ('石灰膏 %s 份，还要陈伏 %s 秒（潜行空手可提前取出）', '%s putty, %s s of ageing left (sneak to take it early)'),
 'message.trtr.pit_aged': ('石灰膏 %s 份，已陈伏', '%s putty, aged'),
 'message.trtr.pit_full': ('坑满了', 'The pit is full'), 'message.trtr.pit_dry': ('先加水', 'Add water first'),
 'message.trtr.quicklime_wet': ('生石灰遇水发热，烫手！', 'The quicklime slakes in the wet and scalds you!'),
 'message.trtr.blowpipe_shape': ('器形：%s', 'Shape: %s'),
 'message.trtr.blowpipe_empty': ('先到玻璃窑口挑料', 'Gather glass at a furnace mouth first'),
 'message.trtr.blown': ('吹成了，器壁%s', 'Blown: walls %s'),
 'message.trtr.glass_shattered': ('没退火的玻璃炸裂了', 'Unannealed glass shattered'),
 'message.trtr.glass_dissolved': ('水玻璃遇水溶掉了', 'The water glass dissolved in the wet'),
 'glass.trtr.type.unmelted': ('生料', 'unmelted batch'), 'glass.trtr.type.water_glass': ('水玻璃', 'water glass'),
 'glass.trtr.type.potash_lime': ('钾钙玻璃', 'potash-lime glass'), 'glass.trtr.type.soda_lime': ('钠钙玻璃', 'soda-lime glass'),
 'glass.trtr.type.lead': ('铅玻璃', 'lead glass'), 'glass.trtr.type.devitrified': ('失透', 'devitrified'),
 'glass.trtr.color.clear': ('无色', 'clear'), 'glass.trtr.color.pale_green': ('淡绿', 'pale green'),
 'glass.trtr.color.green': ('绿色', 'green'),
 'glass.trtr.wall.thick': ('偏厚', 'thick'), 'glass.trtr.wall.even': ('均匀', 'even'), 'glass.trtr.wall.thin': ('偏薄', 'thin'),
 'glass.trtr.shape.bottle': ('瓶', 'bottle'), 'glass.trtr.shape.flask': ('烧瓶', 'flask'),
 'glass.trtr.shape.retort': ('曲颈甑', 'retort'), 'glass.trtr.shape.tube': ('导管', 'tube'),
 'glass.trtr.shape.lens': ('透镜', 'lens'), 'glass.trtr.shape.lamp_chimney': ('灯罩', 'lamp chimney'),
 'glass.trtr.shape.cylinder': ('圆筒（窗玻璃）', 'cylinder (window glass)'),
 'tooltip.trtr.limestone': ('入砖窑煅烧成生石灰（樱红以上，一分钟）', 'Burn in a brick kiln for quicklime (cherry red or hotter, one minute)'),
 'tooltip.trtr.marly_limestone': ('含黏土的石灰岩，烧成水硬石灰', 'Clay-bearing limestone; burns to hydraulic lime'),
 'tooltip.trtr.fireclay': ('高岭土多、杂质少的黏土', 'Clay rich in kaolin and poor in fluxes'),
 'tooltip.trtr.tabby': ('石灰、黏土和沙夯成；可砌低温炉', 'Rammed lime, clay and sand; fit for low-temperature furnaces'),
 'tooltip.trtr.refractory_bricks': ('耐温 1850 K 的炉衬', 'Furnace lining rated 1850 K'),
 'tooltip.trtr.mortared_bricks': ('砂浆硬化后不漏风，抽风不再减半', 'Once the mortar sets the wall is airtight and draught is no longer halved'),
 'tooltip.trtr.mortared_refractory_bricks': ('砂浆砌筑的耐火砖，耐温 1850 K', 'Refractory bricks laid in mortar, rated 1850 K'),
 'tooltip.trtr.kiln_hearth': ('放在砖砌竖井的底部：井越高火越旺。右键装料加燃料，火把点火，空手取出', 'Set at the foot of a brick shaft: the taller the shaft, the hotter. Use to load ware and fuel, torch to light, empty hand to unload'),
 'tooltip.trtr.glass_furnace': ('砌进耐火砖窑室的壁上。右键装配合料，吹管挑料', 'Build into the wall of a refractory chamber. Use to charge batch; gather with a blowpipe'),
 'tooltip.trtr.annealing_oven': ('刚吹成的玻璃放进来缓冷一分钟', 'Let freshly blown glass cool slowly here for a minute'),
 'tooltip.trtr.slaking_pit': ('先加水，再投生石灰；静置五分钟后空手取石灰膏', 'Water first, then quicklime; take the putty with an empty hand after five minutes'),
 'tooltip.trtr.quicklime': ('遇水发热：别淋雨，别掉进水里', 'Heats on contact with water: keep it out of the rain'),
 'tooltip.trtr.hydraulic_lime': ('掺沙成水硬砂浆，水下也能凝结', 'Mix with sand for a mortar that sets under water'),
 'tooltip.trtr.slaked_lime': ('生石灰受潮后的粉末；可投入消化坑', 'Quicklime that has met water; can still go into a slaking pit'),
 'tooltip.trtr.fresh_lime_putty': ('还没陈伏，不能用来砌墙', 'Not aged yet; no good for mortar'),
 'tooltip.trtr.lime_putty': ('掺三份沙成砂浆', 'Mix with three parts sand for mortar'),
 'tooltip.trtr.lime_mortar': ('对着砖块右键勾缝；约十分钟硬化', 'Use on bricks to point them; sets in about ten minutes'),
 'tooltip.trtr.hydraulic_mortar': ('对着砖块右键勾缝；当场凝结', 'Use on bricks to point them; sets at once'),
 'tooltip.trtr.limewash': ('刷墙、鞣皮脱毛、改良酸土', 'For whitewashing, liming hides and sweetening soil'),
 'tooltip.trtr.fireclay_ball': ('入窑烧成熟料块', 'Fire in a kiln for chamotte'),
 'tooltip.trtr.chamotte': ('一手石锤一手熟料块，碾成熟料', 'Crush with a stone hammer for grog'),
 'tooltip.trtr.grog': ('与耐火黏土各半做耐火砖坯', 'Mix half and half with fireclay for refractory bricks'),
 'tooltip.trtr.raw_refractory_brick': ('要烧到橙黄偏白：陶窑不够热，得用砖砌的高窑', 'Needs a yellow-white fire: a pottery kiln is not hot enough, build a tall brick kiln'),
 'tooltip.trtr.refractory_brick': ('四块砌成耐火砖块', 'Four make a block of refractory bricks'),
 'tooltip.trtr.wood_ash': ('烧木柴的窑里攒下的；淋洗得钾碱', 'Collects in kilns that burn firewood; leach it for potash'),
 'tooltip.trtr.potash': ('玻璃的助熔剂', 'The flux that makes sand melt'),
 'tooltip.trtr.glass_batch': ('装进玻璃窑熔制', 'Charge into a glass furnace'),
 'tooltip.trtr.blowpipe': ('窑口挑料；潜行右键换器形；按住右键吹，松开定形', 'Gather at the furnace mouth; sneak-use to change shape; hold use to blow, release to finish'),
 'tooltip.trtr.blowpipe_loaded': ('挑着一团玻璃料', 'Carrying a gather of glass'),
 'tooltip.trtr.glass_cylinder': ('在退火窑里摊平成窗玻璃', 'Flattens into window glass in the annealing oven'),
 'tooltip.trtr.ash_glaze': ('与缸坯合成上釉；要炻器的窑温', 'Craft with an unfired crock; needs a stoneware fire'),
 'tooltip.trtr.lead_glaze': ('与缸坯合成上釉；低温即熔', 'Craft with an unfired crock; matures in a low fire'),
 'tooltip.trtr.raw_crock': ('可先上釉再入窑', 'Glaze it before firing if you like'),
 'tooltip.trtr.crock': ('大容量的陶缸', 'A large storage crock'),
 'tooltip.trtr.glaze.ash': ('灰釉：不渗水，耐弱酸', 'Ash glaze: watertight, resists weak acids'),
 'tooltip.trtr.glaze.lead': ('铅釉：不渗水；别盛酸的食物', 'Lead glaze: watertight; keep sour food out of it'),
 'tooltip.trtr.glaze.salt': ('盐釉：不渗水，耐酸', 'Salt glaze: watertight and acid-proof'),
 'tooltip.trtr.glass_wall': ('器壁%s，可用 %s 次', 'Walls %s, good for %s uses'),
 'tooltip.trtr.glass_kind': ('%s，%s', '%s, %s'),
 'tooltip.trtr.unannealed': ('未退火：放着会炸裂', 'Unannealed: it may shatter'),
 'substance.trtr.potassium_carbonate': ('钾碱', 'Potash'), 'substance.trtr.sodium_carbonate': ('纯碱', 'Soda ash'),
 'substance.trtr.potassium_silicate': ('硅酸钾', 'Potassium silicate'),
 'substance.trtr.sodium_silicate': ('硅酸钠', 'Sodium silicate'),
}
lang(t)
# ---- coloured by composition (docs/033): one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['glass_batch']:
    tinted_item_model(name)

print('M3a lime data generated.')

"""M3a lime and glass (docs/013): recipes, models, loot, tags, interim worldgen, translations."""
from model_kit.fire import Model, Solid, facing_states, item_looks, masonry, plain_states
from trtr_gen import (WATER_PAIL, block_item_model, block_loot, drops_self, ident, item, item_model, lang, pool,
                      shaped, shapeless, tag, unlock, write)

# Glass batch compositions, mol per batch: SiO2 6 : alkali 1 : CaCO3 1 scaled to one piece of potash (0.9 mol).
# Keep in step with process.GlassRules (GlassRulesTest compares the two).
SAND = {'silica': 5.4, 'hematite': 0.04}
QUARTZ = {'silica': 5.4, 'hematite': 0.003}
POTASH_LIME = {'potassium_carbonate': 0.9, 'calcium_carbonate': 0.9}
POTASH_ONLY = {'potassium_carbonate': 0.9}
SODA_LIME = {'sodium_carbonate': 0.9, 'calcium_carbonate': 0.9}
LEAD_POTASH = {'potassium_carbonate': 0.9, 'litharge': 1.35}   # SiO2 6 : K2CO3 1 : PbO 1.5
BORAX = {'borax': 0.43875}                                     # SiO2 8 : B2O3 1.3; the borax brings its own soda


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
shapeless('blowpipe', ['ceramic_pipe', 'tempered_clay'])
shapeless('lime_mortar', ['lime_putty'] + ['#minecraft:sand'] * 3, count=4)
shapeless('hydraulic_mortar', ['hydraulic_lime'] + ['#minecraft:sand'] * 3, count=4)
shapeless('tabby', ['lime_putty', 'minecraft:clay_ball'] + ['#minecraft:sand'] * 2, count=4)
shapeless('limewash', ['lime_putty', WATER_PAIL], count=4)
shapeless('potash', ['wood_ash'] * 3 + [WATER_PAIL])
shapeless('ash_glaze', ['wood_ash', 'minecraft:clay_ball'], count=2)
shapeless('lead_glaze', ['#trtr:glaze/lead_flux', '#minecraft:sand'], count=2)
shapeless_with('glass_batch_potash', ['minecraft:sand', 'potash', '#trtr:glass_lime'], 'glass_batch',
               {'trtr:composition': {**SAND, **POTASH_LIME}})
shapeless_with('glass_batch_potash_quartz', ['minecraft:quartz', 'potash', '#trtr:glass_lime'], 'glass_batch',
               {'trtr:composition': {**QUARTZ, **POTASH_LIME}})
shapeless_with('glass_batch_limeless', ['minecraft:sand', 'potash'], 'glass_batch',
               {'trtr:composition': {**SAND, **POTASH_ONLY}})
# Soda-lime, lead and borosilicate batches (docs/013 glass table). Soda ash: chemworks, or three barilla leached.
shapeless_with('glass_batch_soda', ['minecraft:sand', 'soda_ash', '#trtr:glass_lime'], 'glass_batch',
               {'trtr:composition': {**SAND, **SODA_LIME}})
shapeless_with('glass_batch_soda_quartz', ['minecraft:quartz', 'soda_ash', '#trtr:glass_lime'], 'glass_batch',
               {'trtr:composition': {**QUARTZ, **SODA_LIME}})
shapeless_with('glass_batch_lead', ['minecraft:quartz', 'potash', '#trtr:glaze/lead_flux'], 'glass_batch',
               {'trtr:composition': {**QUARTZ, **LEAD_POTASH}})
shapeless_with('glass_batch_borosilicate', ['minecraft:quartz', '#trtr:materials/borax'], 'glass_batch',
               {'trtr:composition': {**QUARTZ, **BORAX}})
shapeless('soda_ash_from_barilla', ['barilla'] * 3 + [WATER_PAIL], output='soda_ash')
# Mortar from putty that was not aged: it can be laid, and pops a few minutes later.
shapeless('raw_lime_mortar', ['fresh_lime_putty'] + ['#minecraft:sand'] * 3, count=4)
# The blowpipe is an iron pipe; the first glass was blown on tubes of fired clay. Copper would carry the heat to the hands.
shapeless('blowpipe_from_iron_pipe', ['iron_pipe', 'tempered_clay'], output='blowpipe')
# Glassware that had no use: lenses make the spyglass (the vanilla recipe is removed by LimeRecipes) and the magnifier,
# the glass retort heads the fluid module's retort, the lamp chimney is the bulb of the incandescent lamp.
shaped('spyglass', ['L ', 'CL'], {'L': 'glass_lens', 'C': 'minecraft:copper_ingot'}, output='minecraft:spyglass')
write('data/trtr/recipe/magnifier.json', {'type': 'trtr:magnifier', 'category': 'misc'})
write('data/trtr/recipe/glassmakers_soap.json', {'type': 'trtr:glassmakers_soap', 'category': 'misc'})
shaped('retort_from_glass', ['G ', 'BB'], {'G': 'glass_retort', 'B': 'minecraft:brick'}, output='retort')
shapeless('incandescent_lamp_from_chimney', ['lamp_chimney', 'carbon_filament', 'porcelain_insulator'],
          output='air_filled_lamp')
# Window glass into blocks: four panes fused. Only clear glass gives the plain block the instrument recipes want.
for pane, block in {'glass_pane': 'glass', 'green_stained_glass_pane': 'green_stained_glass',
                    'lime_stained_glass_pane': 'lime_stained_glass', 'purple_stained_glass_pane': 'purple_stained_glass',
                    'red_stained_glass_pane': 'red_stained_glass'}.items():
    shaped(f'{block}_from_panes', ['PP', 'PP'], {'P': f'minecraft:{pane}'}, output=f'minecraft:{block}')
    unlock(f'{block}_from_panes', f'minecraft:{pane}')
for recipe, ingredient in {'glass_batch_soda': 'soda_ash', 'glass_batch_soda_quartz': 'soda_ash', 'glass_batch_lead': 'potash',
                           'glass_batch_borosilicate': 'borax', 'soda_ash_from_barilla': 'barilla',
                           'raw_lime_mortar': 'fresh_lime_putty', 'blowpipe_from_iron_pipe': 'iron_pipe',
                           'spyglass': 'glass_lens', 'magnifier': 'glass_lens', 'glassmakers_soap': 'ore_chunk',
                           'retort_from_glass': 'glass_retort', 'incandescent_lamp_from_chimney': 'lamp_chimney'}.items():
    unlock(recipe, ingredient)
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
         'wood_ash', 'potash', 'glass_batch', 'ash_glaze', 'lead_glaze', 'raw_lime_mortar', 'barilla', 'borax',
         'glassmakers_soap']
for name in ITEMS:
    item_model(name)
# Sprites that follow the stack; the values come from com.trtr.lime.WareLooks.
for name in ['glass_flask', 'glass_retort', 'glass_tube', 'glass_lens', 'lamp_chimney', 'glass_cylinder']:
    item_looks(name, 'glass_color', {0.5: f'{name}_clear', 1: f'{name}_green'})
for name in ['raw_crock', 'crock']:
    item_looks(name, 'glaze', {0.25: f'{name}_ash_glaze', 0.5: f'{name}_lead_glaze', 0.75: f'{name}_salt_glaze'})
item_looks('blowpipe', 'gather', {1: 'blowpipe_gather'}, parent='minecraft:item/handheld')

item_model('magnifier', parent='minecraft:item/handheld')

# ---- block models and states
CUBES = ['limestone', 'marly_limestone', 'tabby', 'refractory_bricks', 'whitewashed_bricks', 'whitewashed_stone',
         'whitewashed_planks']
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
for name in ['limestone', 'marly_limestone', 'tabby', 'refractory_bricks', 'slaking_pit', 'whitewashed_bricks',
             'whitewashed_stone', 'whitewashed_planks'] + FURNACES:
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
tag('block', 'mineable/pickaxe', ['trtr:whitewashed_bricks', 'trtr:whitewashed_stone'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:whitewashed_planks'], 'minecraft')
tag('item', 'glaze/lead_flux', [])  # filled by the lead module's generator (trtr:litharge)
tag('item', 'glaze/salt', ['trtr:salt'])
tag('item', 'materials/borax', ['trtr:borax'])
# Lime for the tanning pit (docs/013: limewash for liming hides); the life generator adds its agricultural lime.
tag('item', 'tanning_lime', ['trtr:limewash', 'trtr:lime_putty', 'trtr:slaked_lime'])

# ---- prices and the trader (docs/021): what has no crafting route
write('data/trtr/trtr/economy/gaps_lime.json', {'values': {
    'trtr:borax': {'0': 6.0, '8': 2.0}, 'trtr:barilla': {'0': 0.2}, 'trtr:glassmakers_soap': {'0': 0.5},
    'trtr:magnifier': {'0': 8.0, '8': 3.0}, 'trtr:whitewashed_bricks': {'0': 1.2}, 'trtr:whitewashed_stone': {'0': 0.3},
    'trtr:whitewashed_planks': {'0': 0.3}}})
write('data/trtr/trtr/trader_goods/gaps_lime.json', {'goods': [
    {'item': 'trtr:borax', 'min_level': 5, 'count': 8, 'freight': 2.0}]})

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
 'block.trtr.whitewashed_bricks': ('刷白的砖墙', 'Whitewashed Bricks'),
 'block.trtr.whitewashed_stone': ('刷白的石墙', 'Whitewashed Stone'),
 'block.trtr.whitewashed_planks': ('刷白的木板', 'Whitewashed Planks'),
 'item.trtr.raw_lime_mortar': ('生灰砂浆', 'Hot Lime Mortar'), 'item.trtr.barilla': ('碱灰', 'Barilla'),
 'item.trtr.borax': ('硼砂', 'Borax'), 'item.trtr.glassmakers_soap': ('玻璃匠的肥皂', "Glassmaker's Soap"),
 'item.trtr.magnifier': ('放大镜', 'Magnifier'),
 'glass.trtr.type.borosilicate': ('硼硅玻璃', 'borosilicate glass'), 'glass.trtr.color.purple': ('紫色', 'purple'), 'glass.trtr.color.red': ('红色', 'ruby red'),
 'message.trtr.magnifier': ('凑近了看 %s：', 'Looking closely at %s:'),
 'tooltip.trtr.crock_lime': ('封着生石灰 %s/%s 份，不怕雨', 'Sealed in: %s/%s quicklime, safe from the wet'),
 'tooltip.trtr.flint_lens': ('铅玻璃镜片：看得出多少', 'Lead-glass lens: shows how much of each'),
 'tooltip.trtr.raw_lime_mortar': ('没陈伏的石灰膏拌的：勾上去过几分钟就爆裂', 'Mixed from putty that was not aged: it pops a few minutes after it is laid'),
 'tooltip.trtr.barilla': ('盐角草烧的灰。三份加一桶水淋洗出纯碱', 'Ash of burnt saltwort. Leach three with a bucket of water for soda ash'),
 'tooltip.trtr.borax': ('行商带来的；盐湖的硼砂结壳溶解、重结晶出来的也一样能进窑。和石英配成硼硅玻璃料，要极热的窑', 'Brought by traders; borax recrystallised from the crust of a borax lake goes into the furnace as well. With quartz it makes borosilicate batch, for the hottest furnace'),
 'tooltip.trtr.glassmakers_soap': ('软锰矿块单独放进合成格拣出来。一份投进玻璃窑抵掉一份沙的绿色，多了发紫',
                                   'Picked from a lump of pyrolusite ore in the crafting grid. One in the pot clears the green of one batch of sand; too much turns it purple'),
 'tooltip.trtr.magnifier': ('另一只手拿矿物，右键细看它的组成', 'Hold a mineral in the other hand and use to see what it is made of'),
 'tooltip.trtr.whitewashed_bricks': ('刷过石灰浆的墙', 'A wall brushed with limewash'),
 'tooltip.trtr.whitewashed_stone': ('刷过石灰浆的墙', 'A wall brushed with limewash'),
 'tooltip.trtr.whitewashed_planks': ('刷过石灰浆的木板', 'Planks brushed with limewash'),
 'substance.trtr.borax': ('硼砂', 'Borax'), 'substance.trtr.boron_trioxide': ('氧化硼', 'Boron trioxide'),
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
 'item.trtr.blowpipe': ('玻璃吹管', 'Blowpipe'), 'item.trtr.glass_flask': ('烧瓶', 'Glass Flask'),
 'item.trtr.glass_retort': ('曲颈甑', 'Glass Retort'), 'item.trtr.glass_tube': ('玻璃导管', 'Glass Tube'),
 'item.trtr.glass_lens': ('透镜', 'Glass Lens'), 'item.trtr.lamp_chimney': ('灯罩', 'Lamp Chimney'),
 'item.trtr.glass_cylinder': ('玻璃圆筒', 'Glass Cylinder'), 'item.trtr.ash_glaze': ('灰釉浆', 'Ash Glaze'),
 'item.trtr.lead_glaze': ('铅釉浆', 'Lead Glaze'), 'item.trtr.raw_crock': ('缸坯', 'Unfired Crock'),
 'item.trtr.crock': ('小陶缸', 'Stoneware Crock'),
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
 'tooltip.trtr.kiln_hearth': ('放在砖砌竖井的底部：井越高火越旺。右键装料加燃料，火把点火，空手取出。从井口一层石灰岩一层木炭扔进去，窑底不停火出灰；烧到黄白时投盐上盐釉',
                              'Set at the foot of a brick shaft: the taller the shaft, the hotter. Use to load ware and fuel, torch to light, empty hand to unload. Throw limestone and charcoal in at the top in layers and lime is drawn at the foot without letting the fire out; throw salt into a yellow-white kiln to salt-glaze'),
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
 'tooltip.trtr.limewash': ('对着砖、石、木板的墙右键刷白；撒在耕地上改良酸土；鞣池里浸灰脱毛', 'Use on brick, stone or plank walls to whitewash them; on farmland to sweeten sour soil; in a tanning pit to lime hides'),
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
 'tooltip.trtr.crock': ('密封的陶缸。蹲下右键把背包里的生石灰封进去，再右键倒出', 'A crock with a sealed lid. Sneak-use to seal the quicklime you carry into it; use again to tip it out'),
 'tooltip.trtr.glaze.ash': ('灰釉：不渗水，耐弱酸', 'Ash glaze: watertight, resists weak acids'),
 'tooltip.trtr.glaze.lead': ('铅釉：不渗水；别盛酸的食物', 'Lead glaze: watertight; keep sour food out of it'),
 'tooltip.trtr.glaze.salt': ('盐釉：不渗水，耐酸', 'Salt glaze: watertight and acid-proof'),
 'tooltip.trtr.glass_wall': ('器壁%s，可用 %s 次', 'Walls %s, good for %s uses'),
 'tooltip.trtr.glass_kind': ('%s，%s', '%s, %s'),
 'tooltip.trtr.unannealed': ('未退火：放着会炸裂', 'Unannealed: it may shatter'),
 'substance.trtr.potassium_carbonate': ('钾碱', 'Potash'), 'substance.trtr.sodium_carbonate': ('纯碱', 'Soda ash'),
 'substance.trtr.potassium_silicate': ('硅酸钾', 'Potassium silicate'),
 'substance.trtr.sodium_silicate': ('硅酸钠', 'Sodium silicate'),
 'substance.trtr.manganic_oxide': ('三氧化二锰', 'Manganic oxide'),
 'substance.trtr.manganous_oxide': ('氧化亚锰', 'Manganous oxide'),
}
# ---- magnesia brick (com.trtr.lime.Magnesia; docs/034 final round): bittern + slaked lime -> Mg(OH)2 -> magnesia -> brick.
for name in ['magnesium_hydroxide', 'magnesia', 'raw_magnesia_brick', 'magnesia_brick']:
    item_model(name)
write('assets/trtr/models/block/magnesia_bricks.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/magnesia_bricks'}})
write('assets/trtr/blockstates/magnesia_bricks.json', {'variants': {'': {'model': 'trtr:block/magnesia_bricks'}}})
block_item_model('magnesia_bricks')
drops_self('magnesia_bricks')
shaped('raw_magnesia_brick', ['MM', 'MC'], {'M': 'magnesia', 'C': 'minecraft:clay_ball'}, count=4)
shaped('magnesia_bricks', ['BB', 'BB'], {'B': 'magnesia_brick'})
unlock('raw_magnesia_brick', 'magnesia')
unlock('magnesia_bricks', 'magnesia_brick')
tag('block', 'refractory/tier_5', ['trtr:magnesia_bricks'])
tag('block', 'lining/basic', ['trtr:magnesia_bricks'])
tag('block', 'mortar_bonded', ['trtr:magnesia_bricks'])
tag('block', 'mineable/pickaxe', ['trtr:magnesia_bricks'], 'minecraft')
lang({
    'item.trtr.magnesium_hydroxide': ('氢氧化镁', 'Magnesium Hydroxide'), 'item.trtr.magnesia': ('镁砂', 'Magnesia'),
    'item.trtr.raw_magnesia_brick': ('镁砖坯', 'Raw Magnesia Brick'), 'item.trtr.magnesia_brick': ('镁砖', 'Magnesia Brick'),
    'block.trtr.magnesia_bricks': ('镁砖块', 'Magnesia Bricks'),
    'substance.trtr.magnesium_hydroxide': ('氢氧化镁', 'Magnesium hydroxide'),
    'tooltip.trtr.magnesium_hydroxide': ('海水晒剩的苦卤加熟石灰，沉在槽底，空手刮出。入窑烧成镁砂',
                                         'Slaked lime added to the bittern left from sea water settles it out; scrape it from the vessel. Fire it into magnesia'),
    'tooltip.trtr.magnesia': ('三份配一团黏土做镁砖坯', 'Three with a clay ball make raw magnesia bricks'),
    'tooltip.trtr.raw_magnesia_brick': ('入窑 1700 K 烧成镁砖', 'Fire at 1700 K into magnesia brick'),
    'tooltip.trtr.magnesia_bricks': ('2100 K 的碱性炉衬，和白云石砖同级；怕酸性渣', 'A basic lining good to 2100 K, like dolomite brick; acid slag eats it'),
})
lang(t)
# ---- coloured by composition (docs/033): one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['glass_batch']:
    tinted_item_model(name)

# One usage line (shown by integration.UsageTooltips); blown ware already says when it is unannealed (Glassware).
lang({
 'tooltip.trtr.glass_lens': ('做放大镜的镜片必须退过火', 'A magnifier takes only an annealed lens'),
})
print('M3a lime data generated.')

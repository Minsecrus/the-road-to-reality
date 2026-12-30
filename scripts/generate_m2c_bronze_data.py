"""M2c bronze (docs/012 section 6): tin, bronze names, arsenical copper ore, pottery jar.

Recipes, models, loot, tags, worldgen and translations of the `bronze` module (com.trtr.bronze).
"""
from trtr_gen import block_item_model, block_loot, item_model, lang, pool, shaped, shapeless, tag, unlock, write

TOOLS = ['pickaxe', 'axe', 'shovel', 'hoe', 'knife']

# ---- recipes (2x2 inventory grid). Three tempered clay in an L: four make a crucible, two a mold blank.
shaped('raw_jar', ['T ', 'TT'], {'T': 'tempered_clay'})
unlock('raw_jar', 'tempered_clay')

# Lost-wax casting (docs/020 six, docs/012 bell bronze): a wax model carved from honeycomb, invested in clay;
# the kiln burns the wax out and leaves a one-shot bell mold (TRTRItems.CastShape.BELL).
shaped('bell_wax_model', ['HH', 'H '], {'H': 'minecraft:honeycomb'})
shapeless('raw_bell_mold', ['bell_wax_model', 'tempered_clay', 'tempered_clay'])
# Wood tar from the charcoal heap: pitch for hafting glue (instead of resin), and the jar comes back.
shapeless('pitch_glue_from_tar', ['wood_tar', 'charcoal_powder'], output='pitch_glue', count=4)
shapeless('torch_from_tar', ['wood_tar'] + ['minecraft:stick'] * 3, output='minecraft:torch', count=8)
for recipe, ingredient in {'bell_wax_model': 'minecraft:honeycomb', 'raw_bell_mold': 'bell_wax_model',
                           'pitch_glue_from_tar': 'wood_tar', 'torch_from_tar': 'wood_tar'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['tin_concentrate', 'tin_ingot', 'bronze_ingot', 'tennantite_chunk', 'raw_jar', 'jar', 'wood_tar',
             'bell_wax_model', 'raw_bell_mold', 'bell_mold', 'dull_bell']:
    item_model(name)

# ---- block: tennantite ore
write('assets/trtr/models/block/tennantite_ore.json', {
    'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/tennantite_ore'}})
write('assets/trtr/blockstates/tennantite_ore.json', {'variants': {'': {'model': 'trtr:block/tennantite_ore'}}})
block_item_model('tennantite_ore')
block_loot('tennantite_ore', [pool('tennantite_chunk', [{'condition': 'minecraft:survives_explosion'}])])

# ---- tags
tag('block', 'mineable/pickaxe', ['trtr:tennantite_ore'], 'minecraft')
tag('block', 'placer_bed', ['minecraft:gravel'])
# Fire-setting and the hammer (rockbreak module) work on tagged rock only: tennantite ore is rock, and it breaks to chunks.
tag('block', 'natural_rock', ['trtr:tennantite_ore'])
tag('block', 'ore_rock', ['trtr:tennantite_ore'])
tag('item', 'civ/bronze_castings', ['trtr:dull_bell'])
tag('item', 'settler/priced_by_contents', ['trtr:dull_bell'])

# ---- prices (docs/021) of what no crafting recipe makes
write('data/trtr/trtr/economy/gaps_bronze.json', {
    'values': {'trtr:wood_tar': {'0': 0.8}},
    'routes': [{'id': 'bell_mold', 'output': 'trtr:bell_mold', 'count': 1, 'inputs': {'trtr:raw_bell_mold': 1},
                'hours': 0.02, 'fuel': {'minecraft:charcoal': 0.0625}, 'min_level': 3}]})

# ---- worldgen: tennantite is a zone of the copper vein deposit (the arsenical stretches of the oxide zone,
# scripts/generate_x_geology_data.py); the interim ore feature that stood in for it is gone.

# ---- translations
TOOL_NAMES = {'pickaxe': ('镐', 'Pickaxe'), 'axe': ('斧', 'Axe'), 'shovel': ('铲', 'Shovel'), 'hoe': ('锄', 'Hoe'),
              'knife': ('刮刀', 'Knife')}
t = {
 'item.trtr.tin_concentrate': ('砂锡', 'Placer Tin'), 'item.trtr.tin_ingot': ('锡锭', 'Tin Ingot'),
 'item.trtr.bronze_ingot': ('青铜锭', 'Bronze Ingot'),
 'item.trtr.tennantite_chunk': ('砷黝铜矿块', 'Tennantite Ore Chunk'),
 'item.trtr.raw_jar': ('陶罐坯', 'Unfired Jar'), 'item.trtr.jar': ('陶罐', 'Pottery Jar'),
 'block.trtr.tennantite_ore': ('砷黝铜矿', 'Tennantite Ore'),
 'item.trtr.wood_tar': ('一罐木焦油', 'Jar of Wood Tar'), 'item.trtr.bell_wax_model': ('钟的蜡模', 'Wax Model of a Bell'),
 'item.trtr.raw_bell_mold': ('钟范坯', 'Unfired Bell Mold'), 'item.trtr.bell_mold': ('钟范', 'Bell Mold'),
 'item.trtr.dull_bell': ('哑钟', 'Dull Bell'),
 'tooltip.trtr.wood_tar': ('点火前把空陶罐塞进柴堆脚下；封严烧成的一窑流出一罐。熬胶、扎火把', 'Push an empty jar under a firewood stack before lighting it; a heap burnt fully sealed fills it. For glue and torches'),
 'tooltip.trtr.bell_wax_model': ('裹上两块夹砂陶泥成钟范坯', 'Invest it in two lumps of tempered clay'),
 'tooltip.trtr.dull_bell': ('不是钟青铜（锡两成到两成半），敲不响。回炉重配', 'Not bell metal (a fifth to a quarter tin): it will not ring. Melt it down and try again'),
 'tooltip.trtr.tin_concentrate': ('乌黑的重砂。入坩埚炉，一份砂锡配一块木炭',
                                  'Heavy black sand. Smelt in the crucible, one piece of charcoal to each'),
 'tooltip.trtr.tin_ingot': ('与铜同炉熔化成青铜', 'Melt it together with copper to make bronze'),
 'tooltip.trtr.bronze_ingot': ('铜锡合金，回炉可浇铸工具', 'Copper and tin; remelt it to cast tools'),
 'tooltip.trtr.tennantite_chunk': ('含砷的铜矿。敲碎后先入窑焙烧；窑烟有毒，离远些，或砌三节烟囱',
                                   'Arsenic-bearing copper ore. Crush, then roast in a kiln. The smoke is '
                                   'poisonous: keep away, or build a three-block chimney'),
 'tooltip.trtr.raw_jar': ('放进陶窑烧成陶罐', 'Fire in a kiln'),
 'tooltip.trtr.jar': ('对着水右键灌满，对着方块右键泼出去', 'Use on water to fill it; use on a block to pour it out'),
 'tooltip.trtr.jar_water': ('水 %s/%s mB', 'Water %s/%s mB'),
 'message.trtr.placer_trap': ('这里水流慢，重砂沉得多', 'The water runs slow here: heavy sand settles'),
 'tooltip.trtr.sieve_placer': ('另一只手不拿碎矿，对着沙砾河床上的水右键，偶尔淘出重砂。河湾内侧的岸边、河底的深坑里多三倍',
                               'Without crushed ore in the other hand, use on water over a gravel bed: now and '
                               'then it leaves heavy sand. Three times as much on the inside of a bend or in a deep hole of the bed'),
 'tooltip.trtr.copper.bronze_low': ('色泽淡金', 'Pale gold'),
 'tooltip.trtr.copper.bronze_golden': ('金黄，声清', 'Golden, rings clear'),
 'tooltip.trtr.copper.bronze_pale': ('黄中泛白，质硬', 'Whitish yellow and hard'),
 'tooltip.trtr.copper.bronze_white': ('银白，断口如瓷', 'Silver-white, fracture like porcelain'),
 'tooltip.trtr.copper.arsenical': ('色泽银灰', 'Silvery grey'),
 'message.trtr.placer_found': ('筛底留下一撮乌黑的重砂', 'A pinch of heavy black sand stays in the sieve'),
 'message.trtr.arsenic_fumes': ('窑烟带着蒜臭味，呛得人发晕', 'The kiln smoke reeks of garlic and makes your head swim'),
}
for tool, (zh, en) in TOOL_NAMES.items():
    t[f'item.trtr.bronze_{tool}_head'] = (f'青铜{zh}头' if tool != 'knife' else '青铜刀头', f'Bronze {en} Head')
    t[f'item.trtr.bronze_{tool}'] = (f'青铜{zh}', f'Bronze {en}')
SUBSTANCES = {
 'cassiterite': ('锡石', 'Cassiterite'), 'arsenic_trioxide': ('砒霜', 'White arsenic'),
 'tennantite': ('砷黝铜矿', 'Tennantite'), 'copper_arsenate': ('砷酸铜', 'Copper arsenate'),
 'copper_arsenide': ('砷化铜', 'Copper arsenide'),
}
for name, values in SUBSTANCES.items():
    t['substance.trtr.' + name] = values
lang(t)
# One usage line each (shown by integration.UsageTooltips): BronzeModule.H_TENNANTITE, the bell CastShape.
lang({
 'tooltip.trtr.tennantite_ore': ('含砷的铜矿，硬 4：焙烧时放带蒜味的砷烟', 'Arsenical copper ore, hardness 4: roasting gives off garlic-smelling arsenic fume'),
 'tooltip.trtr.raw_bell_mold': ('入陶窑烧成钟范', 'Fire it in a kiln'),
 'tooltip.trtr.bell_mold': ('对着开盖的坩埚炉右键浇铸：一口钟要 4 锭的金属液，钟范只能用一次', 'Use on an open crucible furnace to cast: a bell takes four ingots of melt, and the mould serves once'),
})
print('M2c bronze data generated.')

"""M2c bronze (docs/012 section 6): tin, bronze names, arsenical copper ore, pottery jar.

Recipes, models, loot, tags, worldgen and translations of the `bronze` module (com.trtr.bronze).
"""
from trtr_gen import block_item_model, block_loot, item_model, lang, pool, shaped, tag, unlock, write

TOOLS = ['pickaxe', 'axe', 'shovel', 'hoe', 'knife']

# ---- recipes (2x2 inventory grid). Three tempered clay in an L: four make a crucible, two a mold blank.
shaped('raw_jar', ['T ', 'TT'], {'T': 'tempered_clay'})
unlock('raw_jar', 'tempered_clay')

# ---- item models
for name in ['tin_concentrate', 'tin_ingot', 'bronze_ingot', 'tennantite_chunk', 'raw_jar', 'jar']:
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

# ---- worldgen: interim tennantite pockets below the malachite range (the upper sulfide zone, docs/015),
# until the deposit generator lands
write('data/trtr/worldgen/configured_feature/tennantite.json', {'type': 'minecraft:ore', 'config': {
    'size': 8, 'discard_chance_on_air_exposure': 0.0, 'targets': [{
        'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:base_stone_overworld'},
        'state': {'Name': 'trtr:tennantite_ore'}}]}})
write('data/trtr/worldgen/placed_feature/tennantite.json', {'feature': 'trtr:tennantite', 'placement': [
    {'type': 'minecraft:rarity_filter', 'chance': 6}, {'type': 'minecraft:in_square'},
    {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform',
     'min_inclusive': {'absolute': 8}, 'max_inclusive': {'absolute': 44}}}, {'type': 'minecraft:biome'}]})
write('data/trtr/neoforge/biome_modifier/add_tennantite.json', {'type': 'neoforge:add_features',
      'biomes': '#minecraft:is_overworld', 'step': 'underground_ores', 'features': ['trtr:tennantite']})

# ---- translations
TOOL_NAMES = {'pickaxe': ('镐', 'Pickaxe'), 'axe': ('斧', 'Axe'), 'shovel': ('铲', 'Shovel'), 'hoe': ('锄', 'Hoe'),
              'knife': ('刮刀', 'Knife')}
t = {
 'item.trtr.tin_concentrate': ('砂锡', 'Placer Tin'), 'item.trtr.tin_ingot': ('锡锭', 'Tin Ingot'),
 'item.trtr.bronze_ingot': ('青铜锭', 'Bronze Ingot'),
 'item.trtr.tennantite_chunk': ('砷黝铜矿块', 'Tennantite Ore Chunk'),
 'item.trtr.raw_jar': ('陶罐坯', 'Unfired Jar'), 'item.trtr.jar': ('陶罐', 'Pottery Jar'),
 'block.trtr.tennantite_ore': ('砷黝铜矿', 'Tennantite Ore'),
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
 'tooltip.trtr.sieve_placer': ('另一只手不拿碎矿，对着沙砾河床上的水右键，偶尔淘出砂锡',
                               'Without crushed ore in the other hand, use on water over a gravel bed: now and '
                               'then it leaves placer tin'),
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
print('M2c bronze data generated.')

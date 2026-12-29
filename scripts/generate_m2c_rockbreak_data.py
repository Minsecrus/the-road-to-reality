"""M2c rock breaking (docs/019 sections 1 and 2-roof): recipes, models, loot, tags, translations."""
from trtr_gen import FACES, block_item_model, block_loot, box, drops_self, item_model, lang, pool, shaped, shapeless, \
    state_is, tag, unlock, write

# ---- recipes
shapeless('wooden_wedge', ['firewood'], count=2)
shaped('timber_prop', ['L', 'L'], {'L': '#minecraft:logs'}, count=2)
shaped('timber_set', ['LL'], {'L': '#minecraft:logs'}, count=2)
shaped('masonry_arch', ['SS', 'SC'], {'S': 'squared_stone', 'C': 'minecraft:clay_ball'}, count=2)
for recipe, ingredient in {'wooden_wedge': 'firewood', 'timber_prop': 'firewood', 'timber_set': 'firewood',
                           'masonry_arch': 'squared_stone'}.items():
    unlock(recipe, ingredient)


def chiselling(name, stone, count=1, yields=1):
    """One chisel (tag trtr:chisels, kept and worn) plus `count` pieces of stone."""
    write(f'data/trtr/recipe/{name}.json', {
        'type': 'trtr:chiselling', 'stone': {'item': f'trtr:{stone}'}, 'count': count,
        'result': {'id': f'trtr:{name}', 'count': yields}})


chiselling('squared_stone', 'stone_blank')
chiselling('cut_stone_slab', 'squared_stone', yields=2)
chiselling('millstone_wheel', 'stone_blank', count=2)

# ---- item models
for name in ['wooden_wedge', 'black_powder', 'fuse', 'stone_blank', 'squared_stone', 'cut_stone_slab', 'millstone_wheel']:
    item_model(name)
item_model('creative_rock_drill', parent='minecraft:item/handheld')

# ---- block models and states
for layers in range(1, 9):
    write(f'assets/trtr/models/block/rubble_{layers}.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': 'trtr:block/rubble', 'all': 'trtr:block/rubble'},
        'elements': [box([0, 0, 0], [16, layers * 2, 16], '#all', cull=['down'])]})
write('assets/trtr/blockstates/rubble.json', {'variants': {
    f'layers={layers}': {'model': f'trtr:block/rubble_{layers}'} for layers in range(1, 9)}})
block_item_model('rubble', 'rubble_2')

for model in ['drill_hole', 'drill_hole_tamped', 'drill_hole_lit']:
    write(f'assets/trtr/models/block/{model}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{model}'}})
write('assets/trtr/blockstates/drill_hole.json', {'variants': {
    'lit=false,tamped=false': {'model': 'trtr:block/drill_hole'},
    'lit=false,tamped=true': {'model': 'trtr:block/drill_hole_tamped'},
    'lit=true,tamped=false': {'model': 'trtr:block/drill_hole_lit'},
    'lit=true,tamped=true': {'model': 'trtr:block/drill_hole_lit'}}})


def timber(start, end, side, cap):
    """A squared log: `cap` faces show the end grain, the rest the side."""
    return {'from': start, 'to': end, 'faces': {
        face: {'texture': '#end' if face in cap else '#side'} for face in FACES}}


write('assets/trtr/models/block/timber_prop.json', {
    'parent': 'minecraft:block/block',
    'textures': {'particle': 'trtr:block/timber_prop_side', 'side': 'trtr:block/timber_prop_side',
                 'end': 'trtr:block/timber_prop_end'},
    'elements': [timber([5, 0, 5], [11, 16, 11], '#side', ['up', 'down'])]})
write('assets/trtr/blockstates/timber_prop.json', {'variants': {'': {'model': 'trtr:block/timber_prop'}}})
block_item_model('timber_prop')

# The beam runs east-west in the base model.
write('assets/trtr/models/block/timber_set.json', {
    'parent': 'minecraft:block/block',
    'textures': {'particle': 'trtr:block/timber_prop_side', 'side': 'trtr:block/timber_prop_side',
                 'end': 'trtr:block/timber_prop_end'},
    'elements': [timber([0, 10, 4], [16, 16, 12], '#side', ['east', 'west'])]})
write('assets/trtr/blockstates/timber_set.json', {'variants': {
    'axis=x': {'model': 'trtr:block/timber_set'}, 'axis=z': {'model': 'trtr:block/timber_set', 'y': 90}}})
block_item_model('timber_set')

write('assets/trtr/models/block/masonry_arch.json', {
    'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/masonry_arch'}})
write('assets/trtr/blockstates/masonry_arch.json', {'variants': {'': {'model': 'trtr:block/masonry_arch'}}})
block_item_model('masonry_arch')

# ---- loot (a drilled rock drops what the original rock would, from code)
block_loot('rubble', [pool('loose_stone', [state_is('rubble', layers=layers)], count=layers) for layers in range(1, 9)])
for name in ['timber_prop', 'timber_set', 'masonry_arch']:
    drops_self(name)

# ---- tags
tag('block', 'natural_rock', [
    '#minecraft:base_stone_overworld', '#minecraft:base_stone_nether', 'minecraft:sandstone', 'minecraft:red_sandstone',
    'minecraft:calcite', 'minecraft:smooth_basalt', 'minecraft:dripstone_block', 'minecraft:end_stone',
    '#c:ores', 'trtr:malachite_ore', 'trtr:soft_rock'])
tag('block', 'layered_rock', ['minecraft:sandstone', 'minecraft:red_sandstone', 'minecraft:deepslate', 'minecraft:calcite'])
tag('block', 'ore_rock', ['trtr:malachite_ore'])
tag('block', 'rock_heaters', ['#minecraft:campfires'])
tag('block', 'roof/hard', ['minecraft:granite', 'minecraft:basalt', 'minecraft:smooth_basalt', 'minecraft:blackstone'])
tag('block', 'roof/layered', ['minecraft:sandstone', 'minecraft:red_sandstone', 'minecraft:deepslate'])
tag('block', 'roof/weak', ['trtr:soft_rock', '#minecraft:coal_ores'])
tag('block', 'mineable/shovel', ['trtr:rubble'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:timber_prop', 'trtr:timber_set'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:drill_hole', 'trtr:masonry_arch'], 'minecraft')
tag('item', 'rock_drills', [])  # steel drill rods come with M3c
tag('item', 'chisels', [])      # filled by the metal tool modules

# ---- translations
lang({
    'block.trtr.rubble': ('碎石堆', 'Rubble'),
    'block.trtr.drill_hole': ('带炮眼的岩石', 'Drilled Rock'),
    'block.trtr.timber_prop': ('木支柱', 'Timber Prop'),
    'block.trtr.timber_set': ('木棚梁', 'Timber Set Beam'),
    'block.trtr.masonry_arch': ('石砌拱', 'Masonry Arch'),
    'item.trtr.wooden_wedge': ('木楔', 'Wooden Wedge'),
    'item.trtr.black_powder': ('黑火药', 'Black Powder'),
    'item.trtr.fuse': ('引线', 'Fuse'),
    'item.trtr.creative_rock_drill': ('测试钎子', 'Test Rock Drill'),
    'item.trtr.stone_blank': ('石坯', 'Stone Blank'),
    'item.trtr.squared_stone': ('方石', 'Squared Stone'),
    'item.trtr.cut_stone_slab': ('石板', 'Cut Stone Slab'),
    'item.trtr.millstone_wheel': ('磨石', 'Millstone Wheel'),
    'message.trtr.wedge_needs_crack': ('岩石还没有裂纹，木楔打不进去', 'No crack yet for the wedge to bite into'),
    'message.trtr.wedge_already': ('裂纹里已经有一根木楔，浇水让它膨胀', 'A wedge is already in the crack. Wet it'),
    'message.trtr.drill_hole_empty': ('炮眼里还没有药', 'The hole holds no powder yet'),
    'message.trtr.drill_hole_full': ('装不下了', 'The hole is full'),
    'message.trtr.drill_hole_tamped': ('已经塞了炮泥', 'The hole is already tamped'),
    'message.trtr.drill_hole_no_fuse': ('没有药或没有引线', 'It needs powder and a fuse'),
    'message.trtr.drill_hole_state': ('药 %s 份，引线 %s 根', 'Powder %s, fuse %s'),
    'gamerule.trtrRoofCollapse': ('无支护的顶板会塌落', 'Unsupported roofs collapse'),
    'gamerule.trtrRoofCollapse.description': ('挖空后超过岩石自稳跨度的顶板有概率塌成碎石堆。',
                                              'Mined-out roofs wider than the rock can span may fall as rubble.'),
})

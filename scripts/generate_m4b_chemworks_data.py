"""M4b chemworks (docs/014 M4b): cement and concrete. Recipes, models, loot, tags, translations.

Kiln, millstone and curing behaviour live in code (com.trtr.chemworks, com.trtr.process.CementRules).
Textures are not painted here: see scripts/texture_requests/chemworks.md.
"""
from trtr_gen import (FACING_ROTATION, block_item_model, block_loot, drops_self, item_model, lang, pool, shaped,
                      shapeless, tag, unlock, write)

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]
ITEMS = ['cement_raw_mix', 'cement_raw_meal', 'cement_clinker', 'ground_clinker', 'cement', 'reinforcing_bar']
CUBES = {'formwork': 'axe', 'fresh_concrete': 'shovel', 'fresh_reinforced_concrete': 'shovel',
         'cast_concrete': 'pickaxe', 'reinforced_concrete': 'pickaxe'}

for name in ITEMS:
    item_model(name)

for name, tool in CUBES.items():
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')

write('assets/trtr/models/block/cement_kiln.json', {
    'parent': 'minecraft:block/orientable', 'textures': {
        'top': 'trtr:block/cement_kiln_top', 'side': 'trtr:block/cement_kiln_side',
        'front': 'trtr:block/cement_kiln_front'}})
write('assets/trtr/blockstates/cement_kiln.json', {'variants': {
    f'facing={facing}': {'model': 'trtr:block/cement_kiln', **({'y': rotation} if rotation else {})}
    for facing, rotation in FACING_ROTATION.items()}})
block_item_model('cement_kiln')
tag('block', 'mineable/pickaxe', ['trtr:cement_kiln'], 'minecraft')

for name in ['cement_kiln', 'formwork', 'cast_concrete', 'reinforced_concrete']:
    drops_self(name)
# Concrete dug out before it has set is only wet stones.
for name in ['fresh_concrete', 'fresh_reinforced_concrete']:
    block_loot(name, [pool('minecraft:gravel', SURVIVES)])

# ---- recipes
shapeless('cement_raw_mix', ['limestone', 'limestone', 'minecraft:clay_ball', 'minecraft:sand'], count=4)
shapeless('cement', ['ground_clinker'] * 8 + ['gypsum_powder'], count=8)
shaped('formwork', ['PSP', 'S S', 'PSP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shapeless('fresh_concrete', ['cement'] + ['minecraft:sand'] * 2 + ['minecraft:gravel'] * 4 + ['minecraft:water_bucket'],
          count=4)
shaped('reinforcing_bar', ['I', 'I', 'I'], {'I': 'minecraft:iron_ingot'}, count=4)
shapeless('fresh_reinforced_concrete', ['fresh_concrete'] * 4 + ['reinforcing_bar'], count=4)
shaped('cement_kiln', ['RIR', 'IGI', 'RIR'],
       {'R': 'refractory_bricks', 'I': 'minecraft:iron_ingot', 'G': 'gearbox'})
for recipe, ingredient in [('cement_raw_mix', 'limestone'), ('cement_kiln', 'cement_raw_mix'),
                           ('cement', 'ground_clinker'), ('fresh_concrete', 'cement'), ('formwork', 'cement'),
                           ('reinforcing_bar', 'cement'), ('fresh_reinforced_concrete', 'reinforcing_bar')]:
    unlock(recipe, ingredient)

lang({
 'item.trtr.cement_raw_mix': ('水泥生料', 'Cement Raw Mix'),
 'item.trtr.cement_raw_meal': ('水泥生料粉', 'Cement Raw Meal'),
 'item.trtr.cement_clinker': ('水泥熟料', 'Cement Clinker'),
 'item.trtr.ground_clinker': ('熟料粉', 'Ground Clinker'),
 'item.trtr.cement': ('水泥', 'Cement'), 'item.trtr.reinforcing_bar': ('钢筋', 'Reinforcing Bar'),
 'block.trtr.cement_kiln': ('水泥回转窑', 'Rotary Cement Kiln'), 'block.trtr.formwork': ('模板', 'Formwork'),
 'block.trtr.fresh_concrete': ('新拌混凝土', 'Fresh Concrete'),
 'block.trtr.fresh_reinforced_concrete': ('新拌钢筋混凝土', 'Fresh Reinforced Concrete'),
 'block.trtr.cast_concrete': ('素混凝土', 'Plain Concrete'),
 'block.trtr.reinforced_concrete': ('钢筋混凝土', 'Reinforced Concrete'),
 'substance.trtr.alite': ('硅酸三钙', 'Tricalcium silicate'),
 'message.trtr.cement_kiln': ('%s · 转速 %s%% · 燃料 %s · 生料 %s · 熟料 %s',
                              '%s · speed %s%% · fuel %s · meal %s · clinker %s'),
 'message.trtr.concrete_setting': ('还要 %s 秒才硬', 'Sets in %s more seconds'),
 'message.trtr.concrete_hard': ('已经硬了', 'It has set'),
 'tooltip.trtr.cement_raw_mix': ('用磨盘磨细再进窑', 'Grind it in a millstone before firing'),
 'tooltip.trtr.cement_raw_meal': ('进水泥回转窑烧成熟料', 'Fire it in the rotary cement kiln'),
 'tooltip.trtr.cement_clinker': ('用磨盘磨成熟料粉', 'Grind it in a millstone'),
 'tooltip.trtr.ground_clinker': ('掺一点石膏粉才不会一加水就结块', 'Needs a little gypsum, or it sets the moment it is wetted'),
 'tooltip.trtr.cement_kiln': ('接机械动力；木炭烧得够热，木柴不够；转得慢窑温上不去',
                              'Needs mechanical power. Charcoal is hot enough, firewood is not; a slow drum stays too cool'),
 'tooltip.trtr.formwork': ('围住四面、托住底，再浇混凝土', 'Close in the sides and the bottom, then pour'),
 'tooltip.trtr.fresh_concrete': ('只能浇在四面围住、有底的地方；10 分钟硬化，拆模早了会塌',
                                 'Pour only where the sides are closed and the bottom is solid. Sets in 10 minutes; strip it early and it slumps'),
 'tooltip.trtr.fresh_reinforced_concrete': ('浇法与新拌混凝土相同，硬化后能架梁和悬挑',
                                            'Poured like fresh concrete; once set it can span and overhang'),
 'tooltip.trtr.cast_concrete': ('只受压：下面必须有支点', 'Strong only in compression: it must rest on something'),
 'tooltip.trtr.reinforced_concrete': ('梁跨 12 格，悬挑 3 格', 'Spans 12 blocks, overhangs 3'),
})
print('Chemworks data generated.')

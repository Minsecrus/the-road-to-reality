"""Mine workings (docs/019 section 2: ventilation, drainage, haulage, lighting): recipes, models, loot, tags, translations."""
from trtr_gen import (FACING_ROTATION, block_item_model, block_loot, box, drops_self, item_model, lang, pool, shaped,
                      shapeless, state_is, tag, unlock, write)

# ---- recipes (2x2)
shaped('ventilation_furnace', ['BB', 'BC'], {'B': 'minecraft:brick', 'C': 'minecraft:charcoal'})
shaped('mine_fan', ['GP', 'PP'], {'G': 'wooden_gear', 'P': '#minecraft:planks'})
shaped('brattice', ['PS', 'SP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shapeless('caged_bird', ['wicker_basket', 'minecraft:egg'])
shaped('copper_gauze', ['C ', ' C'], {'C': 'minecraft:copper_ingot'})
shapeless('safety_lamp', ['oil_lamp', '#trtr:materials/copper_gauze'])
shapeless('candle_cap', ['straw_hat', 'tallow_candle'])
shaped('sump_gauge', ['S', 'P'], {'S': 'minecraft:stick', 'P': '#minecraft:planks'})
shaped('wooden_rail', ['SP', 'SP'], {'S': 'minecraft:stick', 'P': '#minecraft:planks'}, count=8)
shaped('windlass', ['LL', 'SR'], {'L': '#minecraft:logs', 'S': 'minecraft:stick', 'R': 'rope'})
shaped('ore_chute', ['PP', 'S '], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shaped('wheelbarrow', ['PP', 'KS'], {'P': '#minecraft:planks', 'K': 'wheel_spoke', 'S': 'minecraft:stick'})
shaped('waste_rock', ['LL', 'LD'], {'L': 'loose_stone', 'D': 'minecraft:dirt'})
for recipe, ingredient in {
        'ventilation_furnace': 'minecraft:brick', 'mine_fan': 'wooden_gear', 'brattice': 'minecraft:stick',
        'caged_bird': 'wicker_basket', 'copper_gauze': 'minecraft:copper_ingot', 'safety_lamp': 'copper_gauze',
        'candle_cap': 'straw_hat', 'sump_gauge': 'minecraft:stick', 'wooden_rail': 'minecraft:stick', 'windlass': 'rope',
        'ore_chute': 'minecraft:stick', 'wheelbarrow': 'wheel_spoke', 'waste_rock': 'loose_stone'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['copper_gauze', 'candle_cap']:
    item_model(name)
item_model('wooden_rail', 'trtr:block/wooden_rail')
item_model('spent_torch', 'trtr:block/spent_torch')


# ---- block models and states
def cube(name, texture=None):
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{texture or name}'}})


def boxes(name, texture, elements):
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
        'textures': {'particle': f'trtr:block/{texture}', 'all': f'trtr:block/{texture}'},
        'elements': [box(start, end, '#all') for start, end in elements]})


def single(name, model=None):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{model or name}'}}})


for name in ['brattice', 'waste_rock']:
    cube(name)
    single(name)
    block_item_model(name)

for lit in ['', '_lit']:
    write(f'assets/trtr/models/block/ventilation_furnace{lit}.json', {
        'parent': 'minecraft:block/cube_column',
        'textures': {'end': 'trtr:block/ventilation_furnace_top', 'side': f'trtr:block/ventilation_furnace{lit}'}})
write('assets/trtr/blockstates/ventilation_furnace.json', {'variants': {
    'lit=false': {'model': 'trtr:block/ventilation_furnace'}, 'lit=true': {'model': 'trtr:block/ventilation_furnace_lit'}}})
block_item_model('ventilation_furnace')

write('assets/trtr/models/block/mine_fan.json', {
    'parent': 'minecraft:block/orientable',
    'textures': {'front': 'trtr:block/mine_fan_front', 'side': 'trtr:block/mine_fan_side', 'top': 'trtr:block/mine_fan_side'}})
write('assets/trtr/blockstates/mine_fan.json', {'variants': {
    f'facing={facing}': {'model': 'trtr:block/mine_fan', 'y': rotation} for facing, rotation in FACING_ROTATION.items()}})
block_item_model('mine_fan')

CAGE = [([4, 0, 4], [12, 11, 12])]
boxes('caged_bird', 'caged_bird', CAGE)
boxes('caged_bird_dead', 'caged_bird_dead', CAGE)
write('assets/trtr/blockstates/caged_bird.json', {'variants': {
    'alive=true': {'model': 'trtr:block/caged_bird'}, 'alive=false': {'model': 'trtr:block/caged_bird_dead'}}})
block_item_model('caged_bird')

LAMP = [([5, 0, 5], [11, 9, 11]), ([7, 9, 7], [9, 11, 9])]
FLAMES = ['safety_lamp_lit', 'safety_lamp_gas', 'safety_lamp_cap', 'safety_lamp_blue']
boxes('safety_lamp', 'safety_lamp', LAMP)
for texture in FLAMES:
    boxes(texture, texture, LAMP)
write('assets/trtr/blockstates/safety_lamp.json', {'variants': {
    **{f'flame={flame},lit=false': {'model': 'trtr:block/safety_lamp'} for flame in range(4)},
    **{f'flame={flame},lit=true': {'model': f'trtr:block/{FLAMES[flame]}'} for flame in range(4)}}})
block_item_model('safety_lamp')

write('assets/trtr/models/block/spent_torch.json', {
    'parent': 'minecraft:block/template_torch', 'render_type': 'minecraft:cutout',
    'textures': {'torch': 'trtr:block/spent_torch'}})
write('assets/trtr/models/block/spent_wall_torch.json', {
    'parent': 'minecraft:block/template_torch_wall', 'render_type': 'minecraft:cutout',
    'textures': {'torch': 'trtr:block/spent_torch'}})
single('spent_torch')
write('assets/trtr/blockstates/spent_wall_torch.json', {'variants': {
    'facing=east': {'model': 'trtr:block/spent_wall_torch'},
    'facing=south': {'model': 'trtr:block/spent_wall_torch', 'y': 90},
    'facing=west': {'model': 'trtr:block/spent_wall_torch', 'y': 180},
    'facing=north': {'model': 'trtr:block/spent_wall_torch', 'y': 270}}})

boxes('sump_gauge', 'sump_gauge', [([6, 0, 6], [10, 16, 10])])
single('sump_gauge')
block_item_model('sump_gauge')

for model, parent in {'wooden_rail': 'rail_flat', 'wooden_rail_corner': 'rail_curved',
                      'wooden_rail_raised_ne': 'template_rail_raised_ne',
                      'wooden_rail_raised_sw': 'template_rail_raised_sw'}.items():
    texture = 'wooden_rail_corner' if model == 'wooden_rail_corner' else 'wooden_rail'
    write(f'assets/trtr/models/block/{model}.json', {
        'parent': f'minecraft:block/{parent}', 'render_type': 'minecraft:cutout',
        'textures': {'rail': f'trtr:block/{texture}'}})
write('assets/trtr/blockstates/wooden_rail.json', {'variants': {
    'shape=north_south': {'model': 'trtr:block/wooden_rail'},
    'shape=east_west': {'model': 'trtr:block/wooden_rail', 'y': 90},
    'shape=ascending_east': {'model': 'trtr:block/wooden_rail_raised_ne', 'y': 90},
    'shape=ascending_west': {'model': 'trtr:block/wooden_rail_raised_sw', 'y': 90},
    'shape=ascending_north': {'model': 'trtr:block/wooden_rail_raised_ne'},
    'shape=ascending_south': {'model': 'trtr:block/wooden_rail_raised_sw'},
    'shape=south_east': {'model': 'trtr:block/wooden_rail_corner'},
    'shape=south_west': {'model': 'trtr:block/wooden_rail_corner', 'y': 90},
    'shape=north_west': {'model': 'trtr:block/wooden_rail_corner', 'y': 180},
    'shape=north_east': {'model': 'trtr:block/wooden_rail_corner', 'y': 270}}})

boxes('windlass', 'windlass', [([0, 4, 6], [2, 16, 10]), ([14, 4, 6], [16, 16, 10]), ([2, 10, 5], [14, 16, 11])])
single('windlass')
block_item_model('windlass')

# The chute runs north (items leave by the north end) in the base model.
boxes('ore_chute', 'ore_chute', [([0, 0, 0], [16, 2, 16]), ([0, 2, 0], [2, 8, 16]), ([14, 2, 0], [16, 8, 16])])
write('assets/trtr/blockstates/ore_chute.json', {'variants': {
    f'facing={facing}': {'model': 'trtr:block/ore_chute', 'y': rotation} for facing, rotation in FACING_ROTATION.items()}})
block_item_model('ore_chute')

boxes('wheelbarrow', 'wheelbarrow', [([1, 3, 3], [15, 10, 15]), ([6, 0, 0], [10, 5, 4])])
single('wheelbarrow')
block_item_model('wheelbarrow')

# ---- loot
for name in ['ventilation_furnace', 'mine_fan', 'brattice', 'safety_lamp', 'sump_gauge', 'wooden_rail', 'windlass',
             'ore_chute', 'waste_rock']:
    drops_self(name)
block_loot('spent_torch', [pool('minecraft:stick', [{'condition': 'minecraft:survives_explosion'}])])
block_loot('caged_bird', [pool('caged_bird', [state_is('caged_bird', alive=True)]),
                          pool('wicker_basket', [state_is('caged_bird', alive=False)])])
block_loot('wheelbarrow', [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:wheelbarrow', 'functions': [{
    'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:container']}]}]}])

# ---- tags
tag('block', 'firedamp_source', ['trtr:lignite_seam', 'trtr:bituminous_coal_seam', 'trtr:anthracite_seam',
                                 'minecraft:coal_ore', 'minecraft:deepslate_coal_ore', 'minecraft:coal_block'])
tag('block', 'torches', ['minecraft:torch', 'minecraft:wall_torch'])
tag('block', 'open_flames', ['minecraft:torch', 'minecraft:wall_torch', 'minecraft:soul_torch', 'minecraft:soul_wall_torch',
                             '#minecraft:candles', '#minecraft:candle_cakes', '#minecraft:fire', 'minecraft:lantern',
                             'minecraft:soul_lantern', 'minecraft:furnace', 'minecraft:blast_furnace', 'minecraft:smoker',
                             'trtr:oil_lamp', 'trtr:tallow_candle', '#trtr:open_flames/large'])
tag('block', 'open_flames/large', ['#minecraft:campfires', 'trtr:ventilation_furnace'])
tag('block', 'rails', ['trtr:wooden_rail'], 'minecraft')
tag('item', 'rails', ['trtr:wooden_rail'], 'minecraft')
tag('item', 'materials/copper_gauze', ['trtr:copper_gauze'])
tag('block', 'mineable/axe', [f'trtr:{name}' for name in [
    'mine_fan', 'brattice', 'caged_bird', 'sump_gauge', 'wooden_rail', 'windlass', 'ore_chute', 'wheelbarrow']], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:ventilation_furnace', 'trtr:safety_lamp'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:waste_rock'], 'minecraft')

# ---- translations
lang({
    'block.trtr.ventilation_furnace': ('通风炉', 'Ventilation Furnace'),
    'block.trtr.mine_fan': ('矿井风机', 'Mine Fan'),
    'block.trtr.brattice': ('风墙', 'Brattice'),
    'block.trtr.caged_bird': ('笼中鸟', 'Caged Bird'),
    'block.trtr.safety_lamp': ('安全灯', 'Safety Lamp'),
    'block.trtr.spent_torch': ('燃尽的火把', 'Spent Torch'),
    'block.trtr.sump_gauge': ('水位标尺', 'Sump Gauge'),
    'block.trtr.wooden_rail': ('木轨', 'Wooden Rail'),
    'block.trtr.windlass': ('辘轳', 'Windlass'),
    'block.trtr.ore_chute': ('溜矿槽', 'Ore Chute'),
    'block.trtr.wheelbarrow': ('手推车', 'Wheelbarrow'),
    'block.trtr.waste_rock': ('废石充填', 'Waste Rock Fill'),
    'item.trtr.copper_gauze': ('铜丝网', 'Copper Gauze'),
    'item.trtr.candle_cap': ('烛帽', 'Candle Cap'),
    'gamerule.trtrMineAtmosphere': ('井下空气：耗氧、瓦斯与通风', 'Mine air: oxygen, firedamp and ventilation'),
    'gamerule.trtrMineSeepage': ('地下水位以下的采空区渗水', 'Workings below the water table take in water'),
    'message.trtr.no_air_to_burn': ('空气太差，点不着', 'The air is too bad for anything to burn'),
    'message.trtr.safety_lamp_unlit': ('灯灭着：添一份油脂', 'The lamp is out: add tallow or oil'),
    'message.trtr.safety_lamp_flame_0': ('火焰正常：没有瓦斯', 'A steady flame: no firedamp'),
    'message.trtr.safety_lamp_flame_1': ('焰尖有一圈淡蓝：有瓦斯', 'A faint blue cap on the flame: firedamp about'),
    'message.trtr.safety_lamp_flame_2': ('蓝焰罩满了灯网：瓦斯到了爆炸限，立刻撤出明火',
                                          'The blue cap fills the gauze: firedamp at the explosive level, get every flame out'),
    'message.trtr.safety_lamp_flame_3': ('火焰拉长发蓝：瓦斯多得烧不起来，人会窒息',
                                          'A long blue flame: too much firedamp to explode, enough to smother'),
    'message.trtr.caged_bird_alive': ('鸟在叫：空气还行', 'The bird is singing: the air will do'),
    'message.trtr.caged_bird_dead': ('鸟倒下了：这里的空气有毒或缺氧', 'The bird has dropped: the air here is foul'),
    'message.trtr.sump_gauge_dry': ('附近没有渗水的采空区', 'No wet workings nearby'),
    'message.trtr.sump_gauge_drained': ('渗水 %s mB/分，全部从平硐自流排出', 'Inflow %s mB/min, all of it runs out by the adit'),
    'message.trtr.sump_gauge': ('渗水 %s mB/分，扬程 %s 格，排水需 %s W', 'Inflow %s mB/min, lift %s blocks, pumping needs %s W'),
    'message.trtr.mine_air': ('氧气 %s%%', 'Oxygen %s%%'),
    'message.trtr.mine_fan_status': ('风机 %s W，每分钟换气 %s%% · %s', 'Fan %s W, changing %s%% of the air a minute · %s'),
    'message.trtr.windlass_nothing': ('下面 10 格内没有容器', 'No container within 10 blocks below'),
    'message.trtr.windlass_no_water': ('下面 10 格内没有水', 'No water within 10 blocks below'),
    'tooltip.trtr.ventilation_furnace': ('井底烧火拔风：矿井有两个开口时每分钟换气 60%。明火，瓦斯矿禁用',
                                         'A fire at the shaft bottom: 60% of the air a minute with two openings. A naked flame'),
    'tooltip.trtr.mine_fan': ('500 W：给相邻的井下空间每分钟换气 90%', '500 W: changes 90% of the air a minute in the workings beside it'),
    'tooltip.trtr.brattice': ('不透风的隔断，把风引到工作面；门也不透风', 'An airtight partition to lead the draught to the face; doors are airtight too'),
    'tooltip.trtr.caged_bird': ('一氧化碳和缺氧时比人先倒下', 'Drops before a miner would notice carbon monoxide or bad air'),
    'tooltip.trtr.safety_lamp': ('铜网罩住火焰，不引爆瓦斯；空手右键看焰高', 'Gauze round the flame: will not fire the gas. Use to read the flame'),
    'tooltip.trtr.spent_torch': ('用火把或打火石重新点着', 'Relight it with a torch or flint and steel'),
    'tooltip.trtr.candle_cap': ('戴着照路 20 分钟；是明火', 'Lights the way for 20 minutes when worn; a naked flame'),
    'tooltip.trtr.sump_gauge': ('读出渗水量和所需的排水功率', 'Reads the inflow and the power needed to pump it out'),
    'tooltip.trtr.wooden_rail': ('便宜的轨道，矿车只有一半速度', 'Cheap track; carts run at half speed'),
    'tooltip.trtr.windlass': ('架在井口：空手提上井底容器里的东西，拿桶提水，最深 10 格',
                              'Over a shaft: winds up what is in the container below, or a bucket of water; 10 blocks at most'),
    'tooltip.trtr.ore_chute': ('靠重力往前下方送料，一节接一节', 'Feeds downhill by gravity, one length into the next'),
    'tooltip.trtr.wheelbarrow': ('18 格，连货搬走；挨着碎石堆时一铲直接装进去', '18 slots, carried loaded; shovel rubble straight into it'),
    'tooltip.trtr.waste_rock': ('回填采空区：撑住顶板，也不再渗水', 'Backfill: holds the roof and stops the seepage'),
})

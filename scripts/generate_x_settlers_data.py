"""Settlers module (docs/021 sections 3-5; ADR-015): flags, work tag, charge sheet, coins, market stall,
value seeds, trader goods, tags, recipes, translations."""
from trtr_gen import drops_self, item_model, lang, shapeless, tag, unlock, write
from world_model_kit import CUTOUT, block_item, block_model, cuboid, facing_state, one_state, plane, ring, round_solid

MC = 'minecraft:'

# ---- items
for name in ['work_tag', 'charge_sheet', 'coin', 'raw_coin_mold', 'coin_mold', 'work_order', 'blueprint', 'copper_ring']:
    item_model(name)

# ---- flags: a banner on a crossbar; the cloth's texture tells the kinds apart. FACING is the way the player looked
# when putting it down, so the cloth hangs on the south side of the pole.
FLAGS = ['storage_flag', 'gather_flag', 'field_flag', 'forest_flag', 'heap_flag', 'mine_flag', 'quarry_flag', 'route_flag']
BANNER = [cuboid([7, 0, 7], [9, 15.5, 9], 'pole'), cuboid([6.5, 0, 6.5], [9.5, 1, 9.5], 'pole'), cuboid([6.5, 15, 6.5], [9.5, 16, 9.5], 'pole'),
          cuboid([1.5, 13, 9], [14.5, 14, 10], 'pole', uv={'side': [0, 0, 1, 13], 'end': [0, 0, 1, 13], 'east': [0, 0, 1, 1], 'west': [0, 0, 1, 1]},
                 turn={'north': 90, 'south': 90, 'end': 90})]
for name in FLAGS:
    block_model(name, BANNER + [
        *[cuboid([x, 12.5, 8.9], [x + 1, 14.2, 10.1], 'rope', uv={'all': [0, 0, 1, 2]}) for x in (3, 12)],
        cuboid([2, 1, 9.3], [14, 14, 9.7], {'north': 'cloth', 'south': 'cloth', 'east': 'cloth', 'west': 'cloth'}, clear=True, uv={
            'north': [2, 1, 14, 14], 'south': [2, 1, 14, 14], 'east': [13, 2, 14, 13], 'west': [2, 2, 3, 13]})],
        {'pole': 'flag_pole', 'cloth': name, 'rope': 'wooden_bucket_rope'}, particle='flag_pole', render_type=CUTOUT)
    facing_state(name)
    item_model(name, texture=f'trtr:item/{name}')
    drops_self(name)

# ---- market stall: a counter with goods and a price board in front (north), under a stepped, scalloped awning
# The stripes run front to back, so the north faces are mirrored to carry on those of the top.
STRIPE_UV = {'north': [16, 0, 0, 1], 'south': [0, 0, 16, 1]}
VALANCE = {'north': [16, 0, 0, 4], 'south': [0, 0, 16, 4]}
block_model('market_stall', [
    cuboid([0, 0, 1], [16, 9, 15], {'north': 'front', 'side': 'counter', 'down': 'counter'}), cuboid([0, 9, 0], [16, 10, 16], 'counter'),
    *[cuboid([x, 10, 0], [x + 1, 13, 1], 'post') for x in (0, 15)], *[cuboid([x, 10, 15], [x + 1, 15, 16], 'post') for x in (0, 15)],
    *[cuboid([0, 13 + i, 5 * i], [16, 14 + i, 5 * i + 6], 'awning', uv=STRIPE_UV) for i in range(3)],
    plane([0, 10.2, 0.01], [16, 14, 0.01], 'valance', uv=VALANCE), plane([0, 12.2, 15.99], [16, 16, 15.99], 'valance', uv=VALANCE),
    cuboid([1.5, 10, 3], [6.5, 11.5, 8], {'side': 'goods', 'up': 'goods'}, uv={'side': [0, 8, 8, 11], 'up': [0, 0, 8, 8]}),
    cuboid([2.5, 11.5, 4], [4, 12.2, 5.5], 'goods', uv={'all': [0, 0, 2, 2]}), cuboid([4.2, 11.5, 5.5], [5.7, 12.2, 7], 'goods', uv={'all': [4, 4, 6, 6]}),
    *round_solid(7.5, 10.5, 10, 12, 'goods', cut=1, z0=4, uv={'all': [8, 0, 15, 6]}), cuboid([8.2, 12, 4.7], [9.8, 12.7, 6.3], 'goods', uv={'all': [9, 1, 11, 3]}),
    cuboid([11.5, 10, 2.5], [13.2, 11.7, 9], 'goods', uv={'side': [8, 8, 16, 11], 'end': [8, 13, 16, 16], 'north': [8, 8, 13, 13], 'south': [8, 8, 13, 13]}),
    cuboid([13.4, 10, 3], [15.1, 11.7, 9.5], 'goods', uv={'side': [8, 12, 16, 15], 'end': [8, 13, 16, 16], 'north': [8, 8, 13, 13], 'south': [8, 8, 13, 13]})],
    {'counter': 'market_stall_counter', 'front': 'market_stall_front', 'awning': 'market_stall_awning', 'valance': 'market_stall_valance',
     'post': 'flag_pole', 'goods': 'market_stall_goods'}, particle='market_stall_counter', render_type=CUTOUT)
facing_state('market_stall')
block_item('market_stall')
drops_self('market_stall')

# ---- plain cubes: the mason's ashlar and the three grades of road
CUBES = ['ashlar', 'packed_earth_road', 'gravel_road', 'stone_slab_road']
for name in CUBES:
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    one_state(name)
    block_item(name)
    drops_self(name)

# ---- posts: the mooring post is a bare bollard with a rope turn; the infirmary and school signs carry a board
block_model('mooring_post', [cuboid([5, 0, 5], [11, 14, 11], 'post'), cuboid([4, 14, 4], [12, 16, 12], 'post'),
                             cuboid([4.5, 8, 4.5], [11.5, 10, 11.5], 'rope', uv={'all': [0, 0, 7, 2]})],
            {'post': 'mooring_post', 'rope': 'wooden_bucket_rope'}, particle='mooring_post')
for name in ['infirmary_sign', 'school_sign']:
    block_model(name, [cuboid([7, 0, 7], [9, 16, 9], 'post'), cuboid([1, 7, 6.5], [15, 15, 7], 'board', uv={
        'north': [1, 1, 15, 9], 'south': [1, 1, 15, 9], 'east': [0, 1, 1, 9], 'west': [15, 1, 16, 9], 'end': [1, 0, 15, 1]})],
                {'post': 'flag_pole', 'board': name}, particle='flag_pole')
for name in ['mooring_post', 'infirmary_sign', 'school_sign']:
    one_state(name)
    block_item(name)
    drops_self(name)

# ---- well head: a low stone curb around an open shaft, two posts and a windlass bar over it
block_model('well', [*ring(0, 0, 16, 16, 0, 12, 3, side='curb', inner='curb', top='curb', bottom='curb'),
                     cuboid([0, 12, 7], [2, 16, 9], 'post'), cuboid([14, 12, 7], [16, 16, 9], 'post')],
            {'curb': 'well_curb', 'post': 'flag_pole'}, particle='well_curb')
one_state('well')
block_item('well')
drops_self('well')

# ---- recipes: every one contains a work tag (or a mold blank), so none can collide with another module's
shapeless('work_tag', ['#minecraft:planks', 'flint_blade'], count=4)
unlock('work_tag', 'flint_blade')
shapeless('charge_sheet', ['work_tag', MC + 'charcoal'])
shapeless('storage_flag', ['work_tag', MC + 'stick', 'rope'])
shapeless('gather_flag', ['work_tag', MC + 'stick', 'loose_stone'])
shapeless('field_flag', ['work_tag', MC + 'stick', MC + 'wheat_seeds'])
shapeless('forest_flag', ['work_tag', MC + 'stick', '#minecraft:saplings'])
shapeless('heap_flag', ['work_tag', MC + 'stick', 'firewood'])
shapeless('market_stall', ['work_tag', '#minecraft:planks', '#minecraft:planks', MC + 'stick'])
shapeless('raw_coin_mold', ['mold_blank', 'flint_shard'])
shapeless('work_order', ['work_tag', 'flint_shard'])
shapeless('mine_flag', ['work_tag', MC + 'stick', 'timber_prop'])
shapeless('quarry_flag', ['work_tag', MC + 'stick', 'wooden_wedge'])
shapeless('route_flag', ['work_tag', MC + 'stick', MC + 'leather'])
shapeless('mooring_post', ['work_tag', '#minecraft:logs', 'rope'])
shapeless('blueprint', ['work_tag', MC + 'charcoal', 'squared_stone'])
shapeless('well', ['work_tag', 'squared_stone', 'squared_stone', 'rope'])
shapeless('infirmary_sign', ['work_tag', '#minecraft:planks', 'cloth'])
shapeless('school_sign', ['work_tag', '#minecraft:planks', MC + 'charcoal'])
shapeless('ashlar', ['squared_stone', 'squared_stone', 'lime_mortar'], count=2)
shapeless('packed_earth_road', [MC + 'dirt', MC + 'dirt', MC + 'dirt', MC + 'clay_ball'], count=4)
shapeless('gravel_road', [MC + 'gravel', MC + 'gravel', 'loose_stone', MC + 'clay_ball'], count=4)
shapeless('stone_slab_road', ['cut_stone_slab', 'cut_stone_slab', MC + 'sand'], count=2)
shapeless('copper_ring', [MC + 'copper_ingot', MC + 'stick'], count=8)
for name in ['mine_flag', 'quarry_flag', 'route_flag', 'mooring_post', 'blueprint', 'well', 'infirmary_sign', 'school_sign']:
    unlock(name, 'work_tag')
unlock('ashlar', 'squared_stone')
unlock('packed_earth_road', MC + 'clay_ball')
unlock('gravel_road', MC + 'gravel')
unlock('stone_slab_road', 'cut_stone_slab')
unlock('copper_ring', MC + 'copper_ingot')
for name in ['work_order', 'charge_sheet', 'storage_flag', 'gather_flag', 'field_flag', 'forest_flag', 'heap_flag', 'market_stall']:
    unlock(name, 'work_tag')
unlock('raw_coin_mold', 'mold_blank')

# ---- tags the rules read; other modules append their own items
tag('item', 'settler/salt', ['trtr:salt'])
tag('item', 'settler/clothing', [MC + 'leather_helmet', MC + 'leather_chestplate', MC + 'leather_leggings',
                                 MC + 'leather_boots', 'trtr:cloth', 'trtr:leather_apron', 'trtr:leather_gloves',
                                 'trtr:thick_boots', 'trtr:straw_hat'])
tag('item', 'settler/pottery', ['trtr:jar', 'trtr:crock', 'trtr:clay_pot'])
tag('item', 'settler/potter_ware', [MC + 'clay_ball', 'trtr:raw_crucible', 'trtr:raw_jar', 'trtr:raw_crock',
                                    'trtr:raw_coin_mold']
    + [f'trtr:raw_{kind}_mold' for kind in ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']])
tag('block', 'settler/gatherable', ['trtr:loose_stone', MC + 'clay'])
tag('block', 'settler/fibre_plants', [MC + 'short_grass', MC + 'tall_grass', MC + 'fern', MC + 'large_fern'])
tag('block', 'mineable/axe', [f'trtr:{name}' for name in FLAGS + ['market_stall', 'mooring_post', 'infirmary_sign', 'school_sign']],
    namespace='minecraft')
tag('block', 'mineable/pickaxe', ['trtr:ashlar', 'trtr:stone_slab_road', 'trtr:well'], namespace='minecraft')
tag('block', 'mineable/shovel', ['trtr:packed_earth_road', 'trtr:gravel_road'], namespace='minecraft')
# Roads by grade (settlers walk faster on them, traders charge less freight); slag paving counts as gravel.
tag('block', 'settler/road/earth', ['trtr:packed_earth_road', MC + 'dirt_path'])
tag('block', 'settler/road/gravel', ['trtr:gravel_road', 'trtr:slag_paving'])
tag('block', 'settler/road/paved', ['trtr:stone_slab_road'])
# What passes for a wall around the houses, besides vanilla fences and walls.
tag('block', 'settler/walls', ['trtr:ashlar', 'trtr:mortared_bricks', MC + 'bricks', MC + 'stone_bricks', MC + 'cobblestone',
                               '#minecraft:fence_gates'])
# Small change before coinage (docs/021 money): salt, cloth, copper rings.
tag('item', 'settler/small_change', ['trtr:salt', 'trtr:cloth', 'trtr:copper_ring'])
# The iron chisel is the chisel of the stone-cutting recipes (the tag was left empty at integration).
tag('item', 'chisels', ['trtr:iron_chisel'])

# ---- value seeds (docs/021 value table). 1 = one person-day of rations. Keys are the civilisation level a value
# starts at. Mined and traded raw materials get cheaper as mining and transport improve; everything made from them
# is priced by the routes in process.EconomyRoutes. The numbers are solved from the reference table:
#   copper ingot 40 / 15 / 4, tin ingot 200 / 80 / 15, wrought iron bar 12 (level 5) / 1.5 (level 8),
#   charcoal x8 2 / 1.5 / 1 at levels 2 / 5 / 8.
SEEDS = {
    'trtr:ration': {0: 1.0},
    '#minecraft:logs': {0: 0.4, 5: 0.3, 8: 0.2},
    MC + 'stick': {0: 0.03},
    MC + 'dirt': {0: 0.02},
    MC + 'sand': {0: 0.05},
    MC + 'clay_ball': {0: 0.1},
    MC + 'wheat': {0: 0.3},
    MC + 'wheat_seeds': {0: 0.1},
    MC + 'beetroot_seeds': {0: 0.15},
    MC + 'melon_seeds': {0: 0.5},
    MC + 'pumpkin_seeds': {0: 0.5},
    'trtr:plant_fiber': {0: 0.05},
    'trtr:loose_stone': {0: 0.05},
    'trtr:flint_shard': {0: 0.1},
    'trtr:hide': {0: 1.0},
    'trtr:malachite_chunk': {0: 37.375, 5: 13.71875, 8: 3.3625},
    'trtr:tin_concentrate': {0: 99.6875, 5: 39.75, 8: 7.3125},
    'trtr:iron_bloom': {0: 14.0, 5: 11.125, 8: 1.25},
    'trtr:salt': {0: 3.0, 5: 1.0, 8: 0.2},  # the reference table's salt row
    # Ores only a trader brings. Not in the reference table: cassiterite follows the tin row (2 mol of tin a block,
    # before dressing and smelting); the rest are estimates of the same order as other mined rock.
    'trtr:cassiterite_quartz_ore': {0: 30.0, 5: 12.0, 8: 2.0},
    'trtr:sulfur_ore': {0: 4.0, 8: 1.0},
    'trtr:graphite_ore': {0: 6.0, 8: 2.0},
    'trtr:pyrolusite_ore': {0: 5.0, 8: 1.5},
    'trtr:cinnabar_ore': {0: 20.0, 8: 6.0},
    'trtr:chromite_ore': {0: 8.0},
}
write('data/trtr/trtr/economy/settlers.json', {
    'values': {name: {str(level): value for level, value in levels.items()} for name, levels in SEEDS.items()}})

# ---- trader goods (docs/021 trader table): raw materials only. Missing from the table because the items do not
# exist yet: saltpetre, livestock, tungsten and nickel ores (wolframite only occurs inside cassiterite ore).
write('data/trtr/trtr/trader_goods/settlers.json', {'goods': [
    {'item': 'trtr:salt', 'min_level': 1, 'count': 16, 'freight': 1.5},
    {'item': MC + 'wheat_seeds', 'min_level': 1, 'count': 16, 'freight': 1.5},
    {'item': MC + 'beetroot_seeds', 'min_level': 1, 'count': 8, 'freight': 1.5},
    {'item': MC + 'melon_seeds', 'min_level': 1, 'count': 4, 'freight': 1.5},
    {'item': MC + 'pumpkin_seeds', 'min_level': 1, 'count': 4, 'freight': 1.5},
    {'item': 'trtr:tin_concentrate', 'min_level': 2, 'count': 8, 'freight': 1.5},
    {'item': 'trtr:cassiterite_quartz_ore', 'min_level': 2, 'count': 8, 'freight': 1.5},
    {'item': 'trtr:sulfur_ore', 'min_level': 4, 'count': 8, 'freight': 1.5},
    {'item': 'trtr:graphite_ore', 'min_level': 4, 'count': 4, 'freight': 1.5},
    {'item': 'trtr:pyrolusite_ore', 'min_level': 4, 'count': 4, 'freight': 1.5},
    {'item': 'trtr:cinnabar_ore', 'min_level': 4, 'count': 4, 'freight': 1.5},
    {'item': 'trtr:chromite_ore', 'min_level': 7, 'count': 4, 'freight': 1.5},
]})

# ---- translations
PROFESSIONS = {'gatherer': ('采集者', 'Gatherer'), 'farmer': ('农夫', 'Farmer'), 'woodcutter': ('樵夫', 'Woodcutter'),
               'charcoal_burner': ('烧炭工', 'Charcoal Burner'), 'potter': ('陶工', 'Potter'),
               'smelter': ('冶工', 'Smelter'), 'tanner': ('皮匠', 'Tanner'), 'weaver': ('织工', 'Weaver'),
               'ore_dresser': ('选矿工', 'Ore Dresser'), 'lime_burner': ('石灰工', 'Lime Burner'),
               'glassmaker': ('玻璃匠', 'Glassmaker'), 'assayer': ('化验员', 'Assayer'), 'stoker': ('司炉', 'Stoker'),
               'machinist': ('机工', 'Machinist'), 'miner': ('矿工', 'Miner'), 'mason': ('石匠', 'Mason'),
               'smith': ('锻工', 'Smith'), 'carter': ('车夫', 'Carter'), 'boatman': ('船工', 'Boatman'),
               'chemist': ('化工', 'Chemist'), 'electrician': ('电工', 'Electrician')}
translations = {f'profession.trtr.{key}': names for key, names in PROFESSIONS.items()}
translations.update({
    'entity.trtr.settler': ('居民', 'Settler'),
    'entity.trtr.settler.trader': ('行商', 'Itinerant Trader'),
    'item.trtr.work_tag': ('工牌', 'Work Tag'),
    'item.trtr.charge_sheet': ('配料单', 'Charge Sheet'),
    'item.trtr.coin': ('铜币', 'Coin'),
    'item.trtr.work_order': ('订单', 'Work Order'),
    'item.trtr.blueprint': ('图纸', 'Wall Plan'),
    'item.trtr.copper_ring': ('铜环', 'Copper Ring'),
    'block.trtr.mine_flag': ('矿旗', 'Mine Flag'),
    'block.trtr.quarry_flag': ('采石旗', 'Quarry Flag'),
    'block.trtr.route_flag': ('路线旗', 'Route Flag'),
    'block.trtr.mooring_post': ('系船柱', 'Mooring Post'),
    'block.trtr.ashlar': ('料石', 'Ashlar'),
    'block.trtr.packed_earth_road': ('夯土路', 'Packed Earth Road'),
    'block.trtr.gravel_road': ('碎石路', 'Gravel Road'),
    'block.trtr.stone_slab_road': ('石板路', 'Stone Slab Road'),
    'block.trtr.well': ('水井', 'Well'),
    'block.trtr.infirmary_sign': ('医馆牌', 'Infirmary Sign'),
    'block.trtr.school_sign': ('学堂牌', 'School Sign'),
    'tooltip.trtr.blueprint.blank': ('空白。右键方块的一面标出墙的一端，再标另一端', 'Blank. Use on a block face to mark one end of a wall, then the other'),
    'tooltip.trtr.blueprint.half': ('只标了一端', 'One end marked'),
    'tooltip.trtr.blueprint': ('一道墙：长 %s，高 %s。右键石匠交给他', 'A wall %s long and %s high. Use on a mason to hand it over'),
    'message.trtr.blueprint_start': ('墙的一端标好了，再标另一端', 'One end marked: now the other'),
    'message.trtr.blueprint_crooked': ('两端要在同一高度、同一条直线上，最长 %s 格', 'Both ends must be level and in one straight line, at most %s blocks'),
    'message.trtr.blueprint_done': ('墙标好了：长 %s，高 %s', 'Wall marked: %s long, %s high'),
    'message.trtr.blueprint_height': ('墙高 %s', 'Wall height %s'),
    'message.trtr.blueprint_blank': ('这张图纸还没标墙', 'This plan marks no wall yet'),
    'message.trtr.blueprint_given': ('%s 收下了图纸', '%s took the plan'),
    'message.trtr.gear_given': ('%s 穿上了', '%s put it on'),
    'message.trtr.settler_off_work': ('%s；伤病停工，还要 %s 日', '%s; off work for %s more day(s)'),
    'message.trtr.route_marked': ('这面旗记下了，把手里这面插到路线的另一头', 'Marked: plant the flag in your hand at the other end of the route'),
    'message.trtr.route_linked': ('路线连好了，全长 %s 格', 'Route linked, %s blocks long'),
    'message.trtr.route_end_gone': ('路线的另一头不见了', 'The other end of the route is gone'),
    'message.trtr.route_too_long': ('路线最长 %s 格', 'A route may be at most %s blocks long'),
    'message.trtr.route_not_yours': ('两头都不在你管得了的聚落里', 'Neither end lies in a settlement you manage'),
    'message.trtr.well_dry': ('井口下面 %s 格内没有见到水', 'No water within %s blocks below the well head'),
    'message.trtr.well_water': ('井深 %s 格，有水', 'Water at %s blocks'),
    'tooltip.trtr.work_order': ('产品：%s。对空右键换一种；右键居民交给他', 'Product: %s. Use in the air to change it; use on a settler to hand it over'),
    'tooltip.trtr.work_order.blank': ('空白。对空右键选一种产品', 'Blank. Use in the air to choose a product'),
    'message.trtr.order_set': ('订单：%s', 'Order: %s'),
    'message.trtr.order_blank': ('这张订单还没写产品', 'This order names no product yet'),
    'message.trtr.order_given': ('%s 收下了订单', '%s took the order'),
    'item.trtr.raw_coin_mold': ('币范生坯', 'Unfired Coin Mold'),
    'item.trtr.coin_mold': ('币范', 'Coin Mold'),
    'block.trtr.storage_flag': ('仓库旗', 'Storage Flag'),
    'block.trtr.gather_flag': ('采集旗', 'Gathering Flag'),
    'block.trtr.field_flag': ('田旗', 'Field Flag'),
    'block.trtr.forest_flag': ('林旗', 'Forest Flag'),
    'block.trtr.heap_flag': ('柴堆场旗', 'Charcoal Pit Flag'),
    'block.trtr.market_stall': ('集市摊位', 'Market Stall'),
    'tooltip.trtr.work_tag': ('右键居民，再右键工位（旗、陶窑、坩埚炉）', 'Use on a settler, then on a workstation'),
    'tooltip.trtr.work_tag.bound': ('已写上一位居民，右键工位指派', 'Holds a settler: use on a workstation'),
    'tooltip.trtr.storage_flag': ('周围 4 格内的容器成为公共仓库', 'Containers within 4 blocks become the communal store'),
    'tooltip.trtr.heap_flag': ('柴堆码在旗面朝的方向第二格', 'The heap is built two blocks in front of the flag'),
    'tooltip.trtr.charge_sheet.blank': ('空白。手持它右键一台设备（坩埚炉要熄火、空着）开始记录，做完一批再右键一次',
                                        'Blank. Use on a device (a crucible furnace must be cold and empty) to start recording'),
    'tooltip.trtr.charge_sheet.device': ('设备：%s', 'Device: %s'),
    'tooltip.trtr.charge_sheet.steps': ('%s 步操作', '%s operations'),
    'tooltip.trtr.charge_sheet.charge': ('装料：%s × %s', 'Charge: %s x %s'),
    'tooltip.trtr.charge_sheet.fuel': ('燃料：%s × %s', 'Fuel: %s x %s'),
    'tooltip.trtr.charge_sheet.blast': ('鼓风 %s 秒，吹炼 %s 秒', 'Blast %s s, blow %s s'),
    'tooltip.trtr.charge_sheet.mold': ('浇铸：%s', 'Cast: %s'),
    'tooltip.trtr.charge_sheet.time': ('全程 %s 秒', '%s s in all'),
    'tooltip.trtr.coin': ('成色 %s%%', 'Fineness %s%%'),
    'message.trtr.settlement_founded': ('营火广场建成，聚落成立', 'The campfire plaza is complete: a settlement is founded'),
    'message.trtr.settler_arrived': ('%s 位游民来到了聚落', '%s wanderer(s) have joined the settlement'),
    'message.trtr.settler_left_hungry': ('%s 断粮三日，离开了', '%s left after three days without food'),
    'message.trtr.settler_left_unhappy': ('%s 过得不好，离开了', '%s left: life here was too hard'),
    'message.trtr.settler_died': ('%s 死了，大家的心情很差', '%s has died; everyone is shaken'),
    'message.trtr.settler_status': ('%s：%s，满意度 %s，断粮 %s 日，熟练 %s 日',
                                    '%s: %s, satisfaction %s, %s day(s) hungry, %s day(s) of practice'),
    'message.trtr.settler_idle': ('没有活干', 'no work'),
    'message.trtr.not_your_settler': ('这位居民不归你指派', 'This settler is not yours to assign'),
    'message.trtr.tag_bound': ('工牌写上了 %s，右键一个工位', 'The tag now names %s: use it on a workstation'),
    'message.trtr.tag_no_settler': ('先用工牌右键一位居民', 'Use the tag on a settler first'),
    'message.trtr.tag_settler_gone': ('找不到工牌上的居民', 'The settler on this tag cannot be found'),
    'message.trtr.not_a_workstation': ('这不是工位', 'This is not a workstation'),
    'message.trtr.profession_level': ('%s 要到文明等级 %s 才能指派', '%s needs civilisation level %s'),
    'message.trtr.profession_not_mastered': ('你还没亲手做成过这道工序，带不了徒弟：%s',
                                             'You have not done this yourself yet: %s'),
    'message.trtr.assigned': ('%s 现在是%s', '%s is now a %s'),
    'message.trtr.sheet_given': ('%s 收下了配料单', '%s took the charge sheet'),
    'message.trtr.sheet_blank': ('这张配料单是空的', 'This charge sheet is blank'),
    'message.trtr.sheet_needs_cold': ('先让炉子熄火、清空坩埚再开始记录', 'Let the furnace go out and empty the crucible first'),
    'message.trtr.sheet_recording': ('开始记录这一炉，做完后再用配料单右键炉子', 'Recording this batch: use the sheet again when done'),
    'message.trtr.sheet_written': ('配料单写好了：%s 步，%s 秒', 'Charge sheet written: %s steps, %s s'),
    'message.trtr.sheet_nothing_cast': ('这一炉什么也没浇出来，没有记下', 'Nothing was cast: the batch was not written down'),
    'message.trtr.coin_level': ('文明等级 4 才会铸币', 'Coinage needs civilisation level 4'),
    'message.trtr.trader_arrived': ('行商到了，在营火旁', 'An itinerant trader has arrived at the campfire'),
    'message.trtr.trader_offer': ('%s × %s，每件 %s；账上 %s', '%s x %s at %s each; credit %s'),
    'message.trtr.trader_sold_out': ('行商没有货了', 'The trader has nothing left'),
    'message.trtr.trader_bought': ('行商收下 %s × %s，记 %s；账上 %s', 'Trader took %s x %s for %s; credit %s'),
    'message.trtr.trader_refuses': ('行商不收这个', 'The trader does not want this'),
    'message.trtr.trader_sold': ('买下 %s，花 %s；账上 %s', 'Bought %s for %s; credit %s'),
    'message.trtr.trader_too_dear': ('账上只有 %s，这件要 %s', 'Credit is %s, this costs %s'),
    'message.trtr.no_settlement': ('附近没有聚落', 'No settlement nearby'),
    'message.trtr.price': ('%s：基准 %s，本地价 %s（库存 %s）', '%s: base %s, local price %s (stock %s)'),
    'message.trtr.price_unknown': ('%s：没人知道值多少', '%s: nobody knows what it is worth'),
    'message.trtr.market_summary': ('聚落 %s 人，床位 %s，余粮 %s 人·日，账上 %s',
                                    'Settlement: %s people, %s beds, %s ration-days, credit %s'),
    'commands.trtr.settlement.trust': ('%s 现在可以指派这里的居民', '%s may now assign settlers here'),
    'commands.trtr.settlement.untrust': ('%s 不再能指派这里的居民', '%s may no longer assign settlers here'),
    'commands.trtr.settlement.none': ('附近没有你的聚落', 'You own no settlement nearby'),
})
lang(translations)

# Containers that are not vanilla-style inventories but should count as settlement storage.
tag('block', 'settler/storage', ['trtr:bark_box', 'trtr:wicker_basket'])

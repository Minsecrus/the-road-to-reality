"""Settlers module (docs/021 sections 3-5; ADR-015): flags, work tag, charge sheet, coins, market stall,
value seeds, trader goods, tags, recipes, translations."""
from trtr_gen import drops_self, item_model, lang, shapeless, split_states, tag, unlock, write
from model_kit.world import CUTOUT, block_item, block_model, cuboid, facing_state, one_state, plane, ring, round_solid

MC = 'minecraft:'

# ---- items
for name in ['work_tag', 'charge_sheet', 'raw_coin_mold', 'coin_mold', 'work_order', 'blueprint', 'copper_ring']:
    item_model(name)
# A coin looks like the metal it is cast from (com.trtr.settler.CoinItem.metal, a tenth of its number).
write('assets/trtr/models/item/coin.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'trtr:item/coin'}, 'overrides': [
    {'predicate': {'trtr:coin_metal': 0.1}, 'model': 'trtr:item/coin_silver'}, {'predicate': {'trtr:coin_metal': 0.2}, 'model': 'trtr:item/coin_gold'}]})
for name in ['coin_silver', 'coin_gold']:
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
block_model('mooring_post', [cuboid([5, 0, 5], [11, 14, 11], 'post', uv={'side': [0, 2, 6, 16], 'end': [9, 9, 15, 15]}),
                             cuboid([4, 14, 4], [12, 16, 12], 'post', uv={'side': [0, 0, 8, 2], 'end': [8, 8, 16, 16]}),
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

# ---- watchman's clock: a case with a dial to the front, a striking lever on its side, a lamp on top that burns while somebody is on watch
def clock(lamp):
    brass = {'all': [6, 12, 10, 16]}
    return [cuboid([2, 0, 8], [14, 1, 16], 'clock', uv={'side': [0, 10, 10, 11], 'end': [10, 0, 16, 10]}),
            cuboid([3, 1, 9], [13, 11, 15], 'clock', uv={'north': [0, 0, 10, 10], 'south': [10, 0, 16, 10], 'side': [10, 0, 16, 10]}),
            cuboid([2, 11, 8], [14, 12, 16], 'clock', uv={'side': [0, 11, 10, 12], 'end': [10, 0, 16, 10]}),
            cuboid([13, 5, 11], [14, 9, 13], 'clock', uv={'all': [6, 12, 8, 16]}),
            cuboid([6.5, 12, 10.5], [9.5, 15, 13.5], 'clock', uv={'all': [lamp, 12, lamp + 3, 15]}, shade=lamp == 0),
            cuboid([6, 15, 10], [10, 16, 14], 'clock', uv={**brass, 'side': [6, 12, 10, 13]})]


block_model('watchman_clock', clock(0), {'clock': 'watchman_clock'})
block_model('watchman_clock_running', clock(3), {'clock': 'watchman_clock'})
facing_state('watchman_clock')
split_states('watchman_clock', 'running', {'false': '', 'true': '_running'})
block_item('watchman_clock')
drops_self('watchman_clock')

# ---- night-watch drum: a barrel drum lying on a low cradle, its head to the front; before it a beater and a dish with a stick of incense
def round_lying(x0, y0, size, z0, z1):
    """One length of the barrel: an octagon in front view, its staves along z. At the end of the drum it shows the hide."""
    boxes = []
    for low, high, inset in [(0, 1, 3), (1, 3, 1), (3, size - 3, 0), (size - 3, size - 1, 1), (size - 1, size, 3)]:
        a, b = [x0 + inset, y0 + low, z0], [x0 + size - inset, y0 + high, z1]
        side, top = (16 - b[1], 16 - a[1]), (16 - b[0], 16 - a[0])
        uv = {'west': [z0, side[0], z1, side[1]], 'east': [z1, side[0], z0, side[1]], 'up': [z0, top[0], z1, top[1]], 'down': [z1, top[0], z0, top[1]],
              'north': None if z0 == 5 else [7, side[0], 8, side[1]], 'south': None if z1 == 16 else [7, side[0], 8, side[1]]}
        boxes.append(cuboid(a, b, {'all': 'hull', **({'north': 'head'} if z0 == 5 else {}), **({'south': 'head'} if z1 == 16 else {})}, uv=uv, turn={'end': 90}))
    return boxes


def drum(lit):
    wood, clay = {'all': [0, 12, 12, 14], 'end': [0, 13, 12, 15]}, {'side': [12, 12, 16, 13], 'end': [12, 12, 16, 16]}
    tip = cuboid([11.6, 8, 2.1], [12.4, 8.8, 2.9], 'head', uv={'all': [0, 10 + lit, 1, 11 + lit]}, shade=not lit)
    if lit:
        for face in tip['faces'].values():
            face['neoforge_data'] = {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}
    return [*round_lying(3, 4, 10, 5, 7), *round_lying(2, 3, 12, 7, 14), *round_lying(3, 4, 10, 14, 16),
            *[cuboid([1, 0, z], [15, 3, z + 2], 'head', uv=wood) for z in (7.5, 11.5)],
            *[cuboid([x, 3, z], [x + 2, 7, z + 2], 'head', uv={'all': [0, 12, 4, 14], 'end': [0, 14, 2, 16]}, turn={'side': 90}) for x in (1, 13) for z in (7.5, 11.5)],
            cuboid([10, 0, 0.5], [14, 1.5, 4.5], 'head', uv=clay), cuboid([11.7, 1.5, 2.2], [12.3, 8, 2.8], 'head', uv={'all': [0, 0, 1, 8]}), tip,
            cuboid([3, 0, 2], [9, 1, 3], 'head', uv={'all': [1, 0, 2, 6]}, turn={'north': 90, 'south': 90, 'end': 90}),
            cuboid([1.5, 0, 1.5], [3.5, 1.5, 3.5], 'head', uv={'all': [1, 8, 3, 10]})]


for name, lit in [('watch_drum', 0), ('watch_drum_running', 1)]:
    block_model(name, drum(lit), {'hull': 'watch_drum', 'head': 'watch_drum_head'})
facing_state('watch_drum')
split_states('watch_drum', 'running', {'false': '', 'true': '_running'})
block_item('watch_drum')
drops_self('watch_drum')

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
shapeless('watchman_clock', ['work_tag', '#minecraft:planks', '#minecraft:planks', 'brass_fitting', 'brass_fitting', 'oil_lamp'])
unlock('watchman_clock', 'brass_fitting')
shapeless('watch_drum', ['work_tag', '#minecraft:logs', MC + 'leather', MC + 'leather', 'rope', MC + 'stick'])
unlock('watch_drum', MC + 'leather')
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
# What a household uses up besides clothing, pottery and salt (process.HouseholdRules, settler.Uses). 'food' is what people
# with money to spare treat themselves to; 'repair' goes into the house, 'metal' is what a smith makes tools of.
tag('item', 'settler/market/food', [MC + name for name in ['honey_bottle', 'cake', 'pumpkin_pie', 'cookie', 'apple', 'melon_slice', 'sweet_berries',
                                                           'cooked_cod', 'cooked_salmon', 'cooked_chicken', 'cooked_mutton', 'cooked_porkchop', 'cooked_beef']]
    + [f'trtr:{name}' for name in ['cheese', 'butter', 'berry_preserve', 'canned_meat', 'potted_meat', 'smoked_meat', 'salted_meat', 'fried_meat', 'steamed_bun']])
tag('item', 'settler/market/light', ['#minecraft:candles', MC + 'torch', MC + 'lantern', 'trtr:tallow_candle', 'trtr:oil_lamp', 'trtr:plant_oil', 'trtr:tallow'])
tag('item', 'settler/market/tools', [f'trtr:{metal}_{tool}' for metal in ['flint', 'copper', 'iron'] for tool in ['knife', 'axe', 'hoe']]
    + ['trtr:flint_sickle', 'trtr:iron_sickle', 'trtr:bone_needle', 'trtr:cast_iron_pot', 'trtr:copper_pot', 'trtr:tinned_copper_pot']
    + ['#minecraft:pickaxes', '#minecraft:axes', '#minecraft:shovels', '#minecraft:hoes'])
tag('item', 'settler/market/metal', [MC + 'copper_ingot', MC + 'iron_ingot', 'trtr:bronze_ingot', 'trtr:wrought_iron_bar', 'trtr:alloy_steel_ingot'])
tag('item', 'settler/market/repair', ['#minecraft:logs', '#minecraft:planks', MC + 'brick', MC + 'bricks', MC + 'cobblestone', MC + 'stone_bricks', MC + 'glass',
                                      MC + 'glass_pane', 'trtr:squared_stone', 'trtr:ashlar', 'trtr:slaked_lime'])
# Food that brings its own salt: people who live on the herd, the hunt and the nets need none besides (process.SettlerRules.MEAT_SHARE).
tag('item', 'settler/meat', ['#minecraft:meat', '#minecraft:fishes', 'trtr:dried_meat', 'trtr:smoked_meat', 'trtr:salted_meat', 'trtr:fried_meat', 'trtr:potted_meat',
                             'trtr:canned_meat', 'trtr:cheese', 'trtr:butter', '#trtr:raw_meat', '#trtr:cooked_meat'])
# Remedies people really kept at home: sulfur for the itch, alum to stop bleeding, borax for sore mouths, bleaching powder to disinfect.
tag('item', 'settler/market/medicine', ['trtr:sulfur', 'trtr:alum', 'trtr:borax', 'trtr:bleaching_powder'])
tag('item', 'settler/potter_ware', [MC + 'clay_ball', 'trtr:raw_crucible', 'trtr:raw_jar', 'trtr:raw_crock',
                                    'trtr:raw_coin_mold']
    + [f'trtr:raw_{kind}_mold' for kind in ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']])
tag('block', 'settler/gatherable', ['trtr:loose_stone', MC + 'clay'])
tag('block', 'settler/fibre_plants', [MC + 'short_grass', MC + 'tall_grass', MC + 'fern', MC + 'large_fern'])
tag('block', 'mineable/axe', [f'trtr:{name}' for name in FLAGS + ['market_stall', 'mooring_post', 'infirmary_sign', 'school_sign', 'watchman_clock', 'watch_drum']],
    namespace='minecraft')
tag('block', 'mineable/pickaxe', ['trtr:ashlar', 'trtr:stone_slab_road', 'trtr:well'], namespace='minecraft')
tag('block', 'mineable/shovel', ['trtr:packed_earth_road', 'trtr:gravel_road'], namespace='minecraft')
# Roads by grade (settlers walk and carts roll faster on them, so freight is cheaper); slag paving counts as gravel.
tag('block', 'settler/road/earth', ['trtr:packed_earth_road', MC + 'dirt_path'])
tag('block', 'settler/road/gravel', ['trtr:gravel_road', 'trtr:slag_paving'])
tag('block', 'settler/road/paved', ['trtr:stone_slab_road'])
# What passes for a wall around the houses, besides vanilla fences and walls.
tag('block', 'settler/walls', ['trtr:ashlar', 'trtr:mortared_bricks', MC + 'bricks', MC + 'stone_bricks', MC + 'cobblestone',
                               '#minecraft:fence_gates'])
# Small change before coinage (docs/021 money): salt, cloth, copper rings.
tag('item', 'settler/small_change', ['trtr:salt', 'trtr:cloth', 'trtr:copper_ring'])
# Carriers told apart only by what they hold: a bare one has no worth of its own, a filled one is worth its contents.
tag('item', 'settler/priced_by_contents', [f'trtr:{name}' for name in [
    'slag', 'crude_copper', 'tailings', 'metal_button', 'anode_slime', 'ore_chunk', 'crystals', 'blast_furnace_slag', 'ground_slag',
    'liquation_cake', 'silver_button', 'alloy_steel_ingot', 'thermite_regulus', 'spent_cupel', 'sand_mold', 'coin',
    'vanadium_slag', 'ground_vanadium_slag', 'vanadium_charge', 'roasted_vanadium_slag']])
# Not goods: process blocks that only exist while something burns, and the creative-mode drill.
tag('item', 'settler/not_tradeable', ['trtr:charcoal_heap', 'trtr:coked_heap', 'trtr:creative_rock_drill', 'trtr:rubble'])
# The iron chisel is the chisel of the stone-cutting recipes (the tag was left empty at integration).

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
# ---- what things are made of. Anything with a composition is worth its contents: a substance is priced from its
# formula, a free element at the value below (per mol), a combined one at six tenths of it (process.Economy). The metal
# rows follow the reference table: an ingot or a bar is 10 mol, so copper 40 / 15 / 4 an ingot is 4 / 1.5 / 0.4 a mol,
# wrought iron 12 / 1.5 a bar is 1.2 / 0.15, silver 800 / 300 an ingot is 80 / 30, aluminium 20 an ingot at level 8 is 2.
ELEMENTS = {
    'cu': {0: 4.0, 5: 1.5, 8: 0.4}, 'sn': {0: 20.0, 5: 8.0, 8: 1.5}, 'fe': {0: 1.4, 5: 1.2, 8: 0.15},
    'pb': {0: 3.0, 5: 1.0, 8: 0.3}, 'zn': {0: 4.0, 5: 1.5, 8: 0.4}, 'ag': {0: 80.0, 8: 30.0}, 'au': {0: 400.0, 5: 300.0, 8: 200.0},
    'hg': {0: 20.0, 5: 6.0, 8: 2.0}, 'al': {0: 40.0, 8: 2.0}, 'pt': {0: 600.0, 8: 400.0}, 'ni': {0: 4.0, 8: 1.5},
    'cr': {0: 3.0, 8: 1.0}, 'w': {0: 8.0, 8: 3.0}, 'mo': {0: 8.0, 8: 3.0}, 'se': {0: 20.0, 8: 8.0}, 'mn': {0: 1.0, 5: 0.5, 8: 0.2}, 'co': {0: 4.0}, 'v': {0: 4.0}, 'ti': {0: 2.0},
    'mg': {0: 1.0, 8: 0.3}, 'sb': {0: 2.0}, 'bi': {0: 2.0}, 'as': {0: 1.0}, 'u': {0: 5.0}, 'li': {0: 2.0}, 'ba': {0: 0.2},
    's': {0: 0.4, 5: 0.2, 8: 0.1}, 'p': {0: 0.3}, 'n': {0: 0.1}, 'k': {0: 0.15}, 'na': {0: 0.15}, 'f': {0: 0.2}, 'b': {0: 0.5},
    'i': {0: 1.0}, 'br': {0: 0.3}, 'cl': {0: 0.03}, 'c': {0: 0.02}, 'ca': {0: 0.01}, 'si': {0: 0.002},
}
SEEDS.update({f'~~{symbol}': levels for symbol, levels in ELEMENTS.items()})
# Substances whose worth is not in their elements: sulfuric acid follows the reference table (a bucket, 18 mol, is 3).
SEEDS.update({'~sulfuric_acid': {0: 0.6, 7: 0.17}, '~nitric_acid': {0: 1.0, 8: 0.3}, '~hydrochloric_acid': {0: 0.3, 8: 0.1},
              '~sodium_hydroxide': {0: 0.5, 8: 0.15}, '~sodium_carbonate': {0: 0.4, 7: 0.1}, '~ammonia': {0: 0.5, 8: 0.1},
              '~potassium_nitrate': {0: 1.5, 7: 0.5}, '~alumina': {0: 1.0, 8: 0.4}, '~cryolite': {0: 3.0, 8: 1.0},
              '~calcium_oxide': {0: 0.02}, '~water': {0: 0.0005}})

# ---- raw things found, gathered, hunted or dug (level 0 unless they get cheaper). Estimates of the same order as the
# reference table's rations and charcoal: an hour of unskilled work is a quarter of a ration.
RAW = {
    # vanilla
    'cobblestone': 0.05, 'stone': 0.1, 'gravel': 0.05, 'flint': 0.1, 'string': 0.2, 'bone': 0.2, 'feather': 0.1, 'egg': 0.2,
    'coal': 0.3, 'glass': 0.5, 'water_bucket': 0.1, 'milk_bucket': 0.5, 'honeycomb': 0.5, 'redstone': 2.0, 'quartz': 1.0,
    'lapis_lazuli': 3.0, 'diamond': 200.0, 'emerald': 100.0, 'amethyst_shard': 5.0, 'slime_ball': 1.0, 'gunpowder': 1.0,
    'sugar_cane': 0.1, 'bamboo': 0.05, 'cactus': 0.1, 'kelp': 0.05, 'vine': 0.05, 'moss_block': 0.05, 'snowball': 0.01,
    'ice': 0.1, 'obsidian': 1.0, 'netherrack': 0.1, 'sandstone': 0.15, 'red_sand': 0.05, 'clay': 0.4, 'terracotta': 0.5,
    'andesite': 0.1, 'diorite': 0.1, 'granite': 0.1, 'deepslate': 0.12, 'cobbled_deepslate': 0.06, 'tuff': 0.1, 'calcite': 0.2,
    'basalt': 0.1, 'blackstone': 0.1, 'dripstone_block': 0.1, 'mud': 0.03, 'grass_block': 0.02, 'short_grass': 0.01,
    'apple': 0.2, 'carrot': 0.2, 'potato': 0.2, 'beetroot': 0.2, 'melon_slice': 0.1, 'pumpkin': 0.4, 'cocoa_beans': 0.3,
    'sweet_berries': 0.1, 'brown_mushroom': 0.1, 'red_mushroom': 0.1, 'ink_sac': 0.3, 'rabbit_hide': 0.3, 'leather': 1.5,
    'beef': 0.6, 'porkchop': 0.6, 'mutton': 0.5, 'chicken': 0.4, 'rabbit': 0.3, 'cod': 0.3, 'salmon': 0.3,
    'raw_copper': {0: 15.0, 5: 5.0, 8: 1.5}, 'raw_iron': {0: 3.0, 8: 0.5}, 'raw_gold': {0: 60.0, 8: 30.0},
    'iron_ingot': {0: 14.0, 5: 12.0, 8: 1.5}, 'gold_ingot': {0: 4000.0, 5: 3000.0, 8: 2000.0}, 'paper': 0.2, 'book': 1.0,
}
TRTR_RAW = {
    'sinew': 0.3, 'horn': 0.5, 'bark': 0.1, 'resin': 0.3, 'withe': 0.05, 'pliant_twig': 0.05, 'raw_fat': 0.3, 'river_mud': 0.02, 'manure': 0.05,
    'wood_ash': 0.02, 'peat': 0.2, 'lignite': 0.25, 'anthracite': 0.4, 'fireclay': 0.15, 'kaolin': 0.2, 'laterite': 0.1,
    'soft_rock': 0.08, 'shale': 0.1, 'conglomerate': 0.1, 'dolomite': 0.1, 'gypsum_rock': 0.15, 'gabbro': 0.1, 'slate': 0.12,
    'schist': 0.1, 'marble': 0.3, 'quartzite': 0.12, 'limestone': 0.1, 'marly_limestone': 0.1, 'rock_salt': 6.0,
    'barley': 0.3, 'flax_seeds': 0.15, 'hemp_seeds': 0.15, 'gourd_seeds': 0.15, 'flax_fiber': 0.1, 'hemp_fiber': 0.1,
    'gourd': 0.3, 'copper_flower': 0.1, 'calamine_violet': 0.1, 'leadwort': 0.1, 'thrift': 0.1, 'ironwort': 0.1, 'saltwort': 0.1,
    'stone_bead': 0.5, 'potsherd': 0.05, 'ochre': 0.3, 'alum': 1.0, 'firewood': 0.1, 'green_firewood': 0.07,
}
# Parts and wares made on benches and by hand that no grid recipe describes (knapping, the woodworking bench, moulding
# clay), and blocks that are simply found: priced by the work in them.
TRTR_RAW.update({
    'wooden_gear': 0.6, 'wheel_spoke': 0.3, 'wheel_paddle': 0.3, 'barrel_stave': 0.2, 'wooden_shaft': 0.5, 'hand_crank': 0.5,
    'digging_stick': 0.05, 'bone_needle': 0.25, 'hot_stone': 0.06, 'ground_stone_axe': 0.6, 'touchstone': 1.0, 'grog': 0.2,
    'fireclay_ball': 0.15, 'clay_pot': 0.25, 'raw_refractory_brick': 0.2,
    **{f'raw_{kind}_mold': 0.15 for kind in ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']},
    'malachite_float': 0.5, 'cassiterite_float': 0.5, 'galena_float': 0.5, 'hematite_float': 0.5, 'magnetite_float': 0.5,
    'malachite_ore': 30.0, 'tennantite_ore': 20.0, 'lignite_seam': 0.5, 'bituminous_coal_seam': 0.6, 'anthracite_seam': 0.8,
    'sulfide_waste': 0.01, 'iron_red_pigment': 0.5, 'gypsum_powder': 0.2, 'flotation_reagent': 0.5, 'hand_lodestone': 2.0,
    'spent_torch': 0.01, 'litmus_paper': 0.3, 'assay_slip': 0.1, 'flame_test_wire': 0.5,
    # mill work built at the woodworking bench, instruments, and a few wares with no grid recipe
    'gearbox': 3.0, 'camshaft': 2.0, 'clutch': 2.0, 'pulley': 1.0, 'flywheel': 4.0, 'animal_whim': 5.0, 'undershot_wheel': 5.0,
    'overshot_wheel': 6.0, 'windmill': 8.0, 'powered_bellows': 4.0, 'bellows_beam': 1.0, 'trip_hammer': 6.0, 'stamp_mill': 6.0, 'millstone': 5.0,
    'saw': 5.0, 'chain_pump': 5.0, 'winch': 5.0, 'barrel': 1.5, 'brine_pot': 0.5, 'steamer': 0.6, 'oil_lamp': 0.5,
    'balance': 3.0, 'hydrometer': 2.0, 'mercury_thermometer': 8.0, 'pyrometer': 6.0, 'dynamometer': 10.0, 'micrometer': 10.0, 'burette': 2.0, 'spectroscope': 10.0, 'microscope': 8.0, 'cementation_crucible': 1.0,
    'superphosphate': 0.5, 'thomas_phosphate': 0.3, 'cast_concrete': 0.6, 'reinforced_concrete': 1.5, 'platinum_gauze': 300.0,
    'lead_glaze': 0.5,
})
SEEDS.update({MC + name: value if isinstance(value, dict) else {0: value} for name, value in RAW.items()})
SEEDS.update({'trtr:' + name: {0: value} for name, value in TRTR_RAW.items()})
SEEDS.update({'#minecraft:planks': {0: 0.11}, '#minecraft:wool': {0: 0.5}, '#minecraft:saplings': {0: 0.1}, '#minecraft:leaves': {0: 0.02},
              '#minecraft:sand': {0: 0.05}, '#minecraft:coals': {0: 0.3}})

# Livestock (settler.Livestock): an ox is worth four sheep or a copper ingot and a bit, a donkey nearly as much, a mule the most.
SEEDS.update({'entity:minecraft:' + name: {0: value} for name, value in
              {'chicken': 2.0, 'sheep': 12.0, 'pig': 15.0, 'cow': 50.0, 'donkey': 45.0, 'mule': 80.0}.items()})

# ---- how the things that are not crafted at a grid are made (the grid recipes are read from the server's recipe book
# at run time, settler.Prices.ensureRecipeRoutes). One line a process: output, count, inputs, hours, fuel, first level.
C = MC + 'charcoal'
ROUTES = [
    # knapping: one flint, one tool
    *[(name, 1, {'trtr:flint_shard': 1}, 0.2, {}, 0) for name in ['flint_blade', 'spear_point', 'arrowhead', 'hand_axe', 'flint_scraper']],
    # hides
    ('scraped_hide', 1, {'trtr:hide': 1}, 0.1, {}, 0), (MC + 'leather', 1, {'trtr:scraped_hide': 1}, 0.2, {}, 0),
    ('limed_hide', 1, {'trtr:scraped_hide': 1, 'trtr:agricultural_lime': 0.125}, 0.2, {}, 0),
    ('delimed_hide', 1, {'trtr:limed_hide': 1}, 0.05, {}, 0),
    ('tanned_leather', 1, {'trtr:delimed_hide': 1, 'trtr:bark': 0.5}, 0.5, {}, 0),
    ('tawed_leather', 1, {'trtr:delimed_hide': 1, 'trtr:alum': 0.125, 'trtr:salt': 0.125}, 0.2, {}, 0),
    # fibre, grain, fat
    ('thread', 1, {'trtr:flax_fiber': 1}, 0.1, {}, 0), ('cloth', 1, {'trtr:thread': 4}, 0.3, {}, 0),
    ('flour', 1, {MC + 'wheat': 1}, 0.1, {}, 0), ('plant_oil', 1, {'trtr:flax_seeds': 4}, 0.2, {}, 0),
    ('tallow', 1, {'trtr:raw_fat': 1}, 0.1, {}, 0),
    # the kiln: a full kiln of 64 on four pieces of charcoal
    *[(fired, 1, {'trtr:' + raw: 1}, 0.02, {C: 0.0625}, 1) for fired, raw in [
        ('crucible', 'raw_crucible'), ('jar', 'raw_jar'), ('crock', 'raw_crock'), ('glazed_jar', 'unfired_glazed_jar'),
        ('coin_mold', 'raw_coin_mold'), ('test_tile', 'raw_test_tile'), ('refractory_brick', 'raw_refractory_brick'), ('insulating_brick', 'raw_insulating_brick'), ('silica_brick', 'raw_silica_brick'),
        ('dolomite_brick', 'raw_dolomite_brick'), ('iron_catalyst', 'raw_iron_catalyst'), ('carbon_anode', 'green_anode'),
        ('graphite_electrode', 'green_electrode'), ('porcelain_insulator', 'raw_porcelain_insulator'), ('stoneware_vat', 'raw_stoneware_vat'), ('ceramic_pipe', 'raw_ceramic_pipe'), ('chamotte', 'fireclay_ball'),
        *[(f'{kind}_mold', f'raw_{kind}_mold') for kind in ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']]]],
    # lime and glass
    ('quicklime', 1, {'trtr:limestone': 1}, 0.05, {C: 0.25}, 1), ('hydraulic_lime', 1, {'trtr:marly_limestone': 1}, 0.05, {C: 0.25}, 1),
    ('slaked_lime', 1, {'trtr:quicklime': 1}, 0.05, {}, 1), ('fresh_lime_putty', 1, {'trtr:quicklime': 1}, 0.05, {}, 1),
    ('lime_putty', 1, {'trtr:fresh_lime_putty': 1}, 0.02, {}, 1), ('agricultural_lime', 1, {'trtr:quicklime': 1}, 0.02, {}, 1),
    *[(ware, 1, {'trtr:glass_batch': 1}, 0.3, {C: 2}, 4) for ware in [MC + 'glass_bottle', 'glass_flask', 'glass_retort',
                                                                      'glass_tube', 'glass_lens', 'lamp_chimney', 'glass_cylinder']],
    (MC + 'glass_pane', 4, {'trtr:glass_cylinder': 1}, 0.1, {C: 0.25}, 4),
    # coal, coke, pitch
    ('coke', 1, {MC + 'coal': 1.3}, 0.05, {}, 5), ('charcoal_powder', 1, {C: 1}, 0.05, {}, 0),
    # stone: a blank split off layered rock with a wedge, squared with the chisel
    ('stone_blank', 1, {MC + 'sandstone': 1, 'trtr:wooden_wedge': 1}, 0.3, {}, 2),
    ('squared_stone', 1, {'trtr:stone_blank': 1}, 0.5, {}, 2), ('cut_stone_slab', 2, {'trtr:squared_stone': 1}, 0.5, {}, 2),
    ('millstone_wheel', 1, {'trtr:stone_blank': 2}, 2.0, {}, 2), ('rubble', 1, {'trtr:loose_stone': 8}, 0, {}, 0),
    # machine tools (docs/014): a blank and an hour at the lathe
    ('turned_bushing', 1, {MC + 'copper_ingot': 1}, 0.5, {}, 4), ('crude_lead_screw', 1, {'trtr:wrought_iron_bar': 1}, 1.0, {}, 4),
    ('lead_screw', 1, {'trtr:wrought_iron_bar': 1}, 1.0, {}, 6), ('precision_lead_screw', 1, {'trtr:wrought_iron_bar': 1}, 1.5, {}, 6),
    ('steel_shaft', 1, {'trtr:wrought_iron_bar': 1}, 1.0, {}, 6), ('bored_cylinder', 1, {'trtr:rough_cylinder': 1}, 1.0, {}, 6),
    ('cannon_barrel', 1, {'trtr:cannon_casting': 1}, 2.0, {}, 6),
    ('cut_gear', 1, {'trtr:gear_blank': 1}, 1.0, {}, 6), ('machined_frame', 1, {'trtr:machine_frame': 1}, 1.0, {}, 6),
    ('bearing', 1, {'trtr:steel_shaft': 1}, 1.0, {}, 6), ('valve_gear', 1, {'trtr:iron_plate': 1}, 1.0, {}, 6), ('limit_gauge', 1, {'trtr:iron_plate': 1}, 4.0, {}, 6),
    # the rolling mill and the draw plate
    ('angle_iron', 1, {'trtr:wrought_iron_bar': 1}, 0.2, {}, 5), ('i_beam', 1, {'trtr:wrought_iron_bar': 2}, 0.3, {}, 5),
    ('iron_girder', 1, {'trtr:wrought_iron_bar': 3}, 0.3, {}, 5), ('steel_girder', 1, {'trtr:wrought_iron_bar': 3}, 0.5, {}, 6),
    ('steel_rail', 1, {'trtr:wrought_iron_bar': 2}, 0.3, {}, 5), ('overhead_wire', 4, {MC + 'copper_ingot': 1}, 0.5, {}, 8),
    ('busbar', 1, {MC + 'copper_ingot': 2}, 0.3, {}, 8),
    # masonry and cement
    ('refractory_bricks', 1, {'trtr:refractory_brick': 4}, 0.1, {}, 1), ('mortared_bricks', 1, {MC + 'bricks': 1, 'trtr:lime_mortar': 0.25}, 0.05, {}, 4),
    ('mortared_refractory_bricks', 1, {'trtr:refractory_bricks': 1, 'trtr:lime_mortar': 0.25}, 0.05, {}, 4),
    ('cement_clinker', 1, {'trtr:cement_raw_meal': 1}, 0.05, {MC + 'coal': 0.25}, 5), ('ground_clinker', 1, {'trtr:cement_clinker': 1}, 0.05, {}, 5),
    ('slag_bricks', 1, {'trtr:loose_stone': 2}, 0.1, {}, 5), ('slag_paving', 1, {'trtr:loose_stone': 2}, 0.1, {}, 5),
    ('assay_reagent', 4, {'trtr:glass_flask': 1}, 0.2, {}, 5),
]
write('data/trtr/trtr/economy/settlers.json', {
    'values': {name: {str(level): value for level, value in levels.items()} for name, levels in SEEDS.items()},
    'routes': [{'id': f'{output.split(":")[-1]}_{index}', 'output': output if ':' in output else 'trtr:' + output, 'count': count,
                'inputs': inputs, 'hours': hours, 'fuel': fuel, 'min_level': level}
               for index, (output, count, inputs, hours, fuel, level) in enumerate(ROUTES)]})

# ---- trader goods (docs/021 trader table): mostly raw materials. What he brings on one journey is settled by settler.Trading.pack:
# what the place can pay for, what it uses, what his animals can carry. 'since' stands only on things some industry has to
# make first (the civilisation level from which the world has them); 'distance' is how far off they come from, 3000 blocks if not said.
write('data/trtr/trtr/trader_goods/settlers.json', {'goods': [
    {'item': 'trtr:salt', 'count': 16},
    {'item': MC + 'wheat_seeds', 'count': 16},
    {'item': MC + 'beetroot_seeds', 'count': 8},
    {'item': MC + 'melon_seeds', 'count': 4},
    {'item': MC + 'pumpkin_seeds', 'count': 4},
    {'item': 'trtr:tin_concentrate', 'count': 8},
    {'item': 'trtr:cassiterite_quartz_ore', 'count': 8},
    {'item': 'trtr:sulfur_ore', 'count': 8},
    {'item': 'trtr:graphite_ore', 'count': 4},
    {'item': 'trtr:pyrolusite_ore', 'count': 4},
    {'item': 'trtr:cinnabar_ore', 'count': 4},
    {'item': 'trtr:chromite_ore', 'count': 4},
    # Since the first table: saltpetre comes from the chemical works' own registration. Native platinum is
    # a few grains washed from far-off placers, sold as metal buttons that hold it; bauxite and fluorspar for the
    # aluminium pot; sylvite for potash. Tungsten and nickel ores still do not exist.
    {'item': 'trtr:metal_button', 'contents': {'platinum': 0.5}, 'count': 4},
    {'item': 'trtr:bauxite', 'count': 8},
    {'item': 'trtr:fluorite_ore', 'count': 4},
    {'item': 'trtr:sylvite_ore', 'count': 4},
], 'animals': [
    # He leads two of these kinds each time, on foot: what they cost on the way is the drover's time.
    {'entity': MC + 'sheep', 'count': 2},
    {'entity': MC + 'pig', 'count': 2},
    {'entity': MC + 'cow', 'count': 2},
    {'entity': MC + 'chicken', 'count': 3},
    {'entity': MC + 'donkey', 'count': 1},
    {'entity': MC + 'mule', 'count': 1},
]})

# ---- translations
PROFESSIONS = {'gatherer': ('采集者', 'Gatherer'), 'farmer': ('农夫', 'Farmer'), 'woodcutter': ('樵夫', 'Woodcutter'),
               'charcoal_burner': ('烧炭工', 'Charcoal Burner'), 'potter': ('陶工', 'Potter'),
               'smelter': ('冶工', 'Smelter'), 'tanner': ('皮匠', 'Tanner'), 'weaver': ('织工', 'Weaver'),
               'ore_dresser': ('选矿工', 'Ore Dresser'), 'lime_burner': ('石灰工', 'Lime Burner'),
               'glassmaker': ('玻璃匠', 'Glassmaker'), 'assayer': ('化验员', 'Assayer'), 'stoker': ('司炉', 'Stoker'),
               'machinist': ('机工', 'Machinist'), 'miner': ('矿工', 'Miner'), 'mason': ('石匠', 'Mason'),
               'smith': ('锻工', 'Smith'), 'carter': ('车夫', 'Carter'), 'boatman': ('船工', 'Boatman'),
               'chemist': ('化工', 'Chemist'), 'electrician': ('电工', 'Electrician'), 'carpenter': ('木匠', 'Carpenter'),
               'herder': ('牧人', 'Herder'), 'watchman': ('值班工', 'Watchman')}
translations = {f'profession.trtr.{key}': names for key, names in PROFESSIONS.items()}
translations.update({
    'entity.trtr.settler': ('居民', 'Settler'),
    'entity.trtr.settler.trader': ('行商', 'Itinerant Trader'),
    'item.trtr.work_tag': ('工牌', 'Work Tag'),
    'item.trtr.charge_sheet': ('配料单', 'Charge Sheet'),
    'item.trtr.coin': ('铜币', 'Copper Coin'),
    'item.trtr.coin.silver': ('银币', 'Silver Coin'),
    'item.trtr.coin.gold': ('金币', 'Gold Coin'),
    'menu.trtr.trade.trader': ('行商', 'Itinerant Trader'),
    'menu.trtr.trade.stall': ('集市', 'Market'),
    'menu.trtr.trade.abroad': ('邻镇的集市', 'Market of the Next Town'),
    'menu.trtr.trade.sell': ('卖出', 'Sell'),
    'menu.trtr.trade.change': ('找零', 'Change'),
    'menu.trtr.trade.balance': ('账上：%s', 'Account: %s'),
    'menu.trtr.trade.own': ('自家的，不算钱', 'Your own store'),
    'menu.trtr.trade.offer': ('这些值 %s', 'Worth %s'),
    'menu.trtr.trade.offer_hint': ('要卖的放进左边', 'Goods to sell go in this slot'),
    'menu.trtr.trade.sell_hint': ('把格子里的东西按报价卖掉，钱记在账上；对方用不了、付不起的留在格子里', 'Sell what is in the slot at the price offered; the money goes on the account. What they cannot use or pay for stays in the slot'),
    'menu.trtr.trade.change_hint': ('把账上的余额换成小钱拿走：铸币、盐、布、铜环，看对方手里有什么', 'Take the balance away in small change: coins, salt, cloth, copper rings, whatever they have'),
    'menu.trtr.trade.buy_hint': ('点一下买一件', 'Click to buy one'),
    'menu.trtr.trade.too_dear': ('账上的钱不够', 'Not enough on the account'),
    'menu.trtr.trade.refused': ('对方不收这个', 'They do not want this'),
    'menu.trtr.trade.closed': ('集市还没开张（要 30 人）', 'The market opens at 30 people'),
    'menu.trtr.trade.price': ('每件 %s', '%s each'),
    'menu.trtr.trade.page_hint': ('翻页，滚轮也行', 'Turn the page; the wheel does it too'),
    'gamerule.trtrWatchRadius': ('值班最远管多大一片', 'How far a watch may reach'),
    'gamerule.trtrWatchRadius.description': ('有人值班时，值班钟四周各这么多个区块照常运转，哪怕没有玩家在旁边。9 是 19×19 个区块。调大，值班钟管得更远，更鼓不变；调小，值班钟管得近些，小到比更鼓还近时更鼓也跟着缩小；0 关掉值班',
                                             'While a watchman is on duty this many chunks on every side of his clock keep running with nobody near. 9 makes 19x19 chunks. Turned up, a clock reaches further and a night-watch drum stays as it is; turned down, a clock reaches less far, and so does a drum once the number is smaller than its own reach. 0 switches watches off'),
    'tooltip.trtr.watchman_clock': ('放在厂里，派两个居民来，日夜各一班：你走远了，周围一大片照常运转。空手右键看谁在值、管到哪里',
                                    'Set it down in the works and post two settlers to it, one for the day and one for the night: a wide square round it keeps running while you are away. Use it empty-handed to see who is on duty and how far it reaches'),
    'tooltip.trtr.watch_drum': ('放在作坊里，派两个居民来，日夜各一班：你走远了，周围一片照常运转。管得没有值班钟远。空手右键看谁在值、管到哪里',
                                'Set it down by the workshops and post two settlers to it, one for the day and one for the night: a square round it keeps running while you are away. It reaches less far than a watchman\'s clock. Use it empty-handed to see who is on duty and how far it reaches'),
    'message.trtr.watch_on': ('%s 在 %s, %s 值班，到 %s。周围 %s×%s 格照常运转', '%s is on watch at %s, %s until %s. The %s×%s blocks round it keep running'),
    'message.trtr.watch_line': ('%s, %s 的%s：%s 在值，到 %s', 'Watch at %s, %s (%s): %s is on duty until %s'),
    'message.trtr.watch_line.changing': ('%s, %s 的%s：正在换班', 'Watch at %s, %s (%s): changing over'),
    'message.trtr.watch_line.stopped': ('%s, %s 的%s：没有人在值。%s', 'Watch at %s, %s (%s): nobody on duty. %s'),
    'message.trtr.watch_empty': ('这里还没有人值班。拿工牌右键一位居民，再右键这里；日夜各一班，要两个人',
                                 'Nobody is posted here. Use a work tag on a settler, then on this block; day and night need one person each'),
    'message.trtr.watch_square': ('它管周围 %s×%s 格：x 从 %s 到 %s，z 从 %s 到 %s', 'It covers the %s×%s blocks round it: x from %s to %s, z from %s to %s'),
    'message.trtr.watch_rule': ('游戏规则 trtrWatchRadius 是 0，这里不设值班', 'The game rule trtrWatchRadius is 0: no watches here'),
    'message.trtr.settler_on_watch': ('%s；正在值班，到 %s', '%s; on watch until %s'),
    'message.trtr.settler_off_watch': ('%s；歇班', '%s; off duty'),
    'watch_stop.trtr.relief': ('%s 值满十二小时，要去睡觉，没有人接班', '%s has done twelve hours and must sleep, and there is no relief'),
    'watch_stop.trtr.food': ('仓库里没有吃的，%s 饿着肚子', 'the store has no food and %s goes hungry'),
    'watch_stop.trtr.pay': ('仓库里没有钱币，%s 没领到工钱', 'the store has no coins and %s was not paid'),
    'watch_stop.trtr.bed': ('%s 没有带顶的床', '%s has no bed under a roof'),
    'watch_stop.trtr.bunk': ('聚落不全在%3$s管的那一片里，%1$s 回不去，离它 %2$s 格以内又没有给他的带顶的床',
                             'the settlement is not wholly inside the square, so %1$s cannot go home, and there is no roofed bed for him within %2$s blocks of the %3$s'),
    'watch_stop.trtr.sick': ('%s 的伤病还没养好', '%s is ill or hurt'),
    'watch_stop.trtr.gone': ('值班的人不在了', 'the watchman is gone'),
    'watch_stop.trtr.clock': ('%1$s 三个小时没去敲%3$s：走不到跟前，或者那里的空气坏了', '%1$s has not struck the %3$s for three hours: he cannot reach it, or the air there is foul'),
    'message.trtr.list_comma': ('、', ', '),
    'message.trtr.market_wants': ('居民用得着，仓库里没有：%s', 'People have use for these, but the store has none: %s'),
    'want.trtr.food': ('吃的', 'food'),
    'want.trtr.salt': ('盐', 'salt'),
    'want.trtr.warmth': ('柴火', 'firewood'),
    'want.trtr.light': ('灯油蜡烛', 'candles and lamp oil'),
    'want.trtr.clothing': ('衣物布匹', 'clothing and cloth'),
    'want.trtr.pottery': ('陶器', 'pottery'),
    'want.trtr.repair': ('修房子的木料砖石', 'timber, brick and stone for the houses'),
    'want.trtr.medicine': ('药', 'medicine'),
    'want.trtr.tools': ('工具和打工具的金属', 'tools, and metal to make them of'),
    'message.trtr.town_news': ('%s 天前听说：%s, %s 那座镇子有 %s 口人，仓里有 %s', 'Heard %s days ago: the town at %s, %s has %s people, and in its store %s'),
    'message.trtr.town_good': ('%s × %s（每件 %s）', '%s x %s (%s each)'),
    'message.trtr.town_wants': ('他们缺：%s。大约拿得出值 %s 的东西来换', 'They are short of: %s. They could give about %s worth in exchange'),
    'message.trtr.town_content': ('他们眼下什么也不缺', 'They are short of nothing just now'),
    'message.trtr.town_bids': ('%s：他们要 %s 件，一共出 %s', '%s: they would take %s of them for %s'),
    'message.trtr.town_refuses': ('%s：他们眼下用不着，或者拿不出钱', '%s: they have no use for it now, or nothing to pay with'),
    'message.trtr.way_by_land': ('去邻镇的路走通了：%s 格，其中 %s%% 修过。车夫和行商以后照这条路走', 'The way to the next town is known: %s blocks, %s%% of it made road. Carters and traders will go by it'),
    'message.trtr.way_by_water': ('去邻镇的水路走通了：%s 格。船工可以走这条线', 'The way to the next town by water is known: %s blocks. Boatmen can take it'),
    'message.trtr.caravan_no_water_way': ('%s：没人走通过去邻镇的水路。自己划船去一趟，船工才认得', '%s: nobody has been to the next town by water. Go there once by boat, and the boatman will know the way'),
    'message.trtr.sheet_still_recording': ('配料单还在录：%s, %s, %s 的设备，已经第 %s 秒。接着做，做完拿配料单右键它',
                                           'A charge sheet is still being recorded at %s, %s, %s, now %s s in. Carry on, and use the sheet on it when done'),
    'message.trtr.well_foul': ('井深 %s 格，水又浑又臭，喝了会病', 'Water at %s blocks, cloudy and stinking: it will make people ill'),
    'message.trtr.well_mercury': ('井深 %s 格，水是清的，桶底却闪着银亮的细珠：水里有汞', 'Water at %s blocks. It looks clear, but silver beads glint in the bucket: mercury'),
    'message.trtr.water_foul': ('%s, %s 的井水又浑又臭，%s 人喝病了。拆掉这个井口，到没被弄脏的地方另打一口',
                                'The well at %s, %s draws foul water: %s fell ill. Take the well head away and dig another where the ground is clean'),
    'message.trtr.water_mercury': ('%s, %s 的井水里有汞，%s 人手抖乏力，病倒了。水煮也没用，拆掉这个井口，到远处另打一口',
                                   'There is mercury in the well at %s, %s: %s are shaking and too weak to work. Boiling does not help. Take the well head away and dig another far off'),
    'message.trtr.away': ('你不在的 %s 天里，聚落吃掉 %s 份口粮', 'While you were away for %s days the settlement ate %s rations'),
    'message.trtr.away.capped': ('（只算最近 %s 天）', ' (only the last %s are counted)'),
    'message.trtr.away.paid': ('，领走 %s 份工钱', ', drew %s wages'),
    'message.trtr.away.arrived': ('，新来 %s 人', ', gained %s newcomer(s)'),
    'message.trtr.away.ill': ('，井水喝倒 %s 人次', ', fell ill %s time(s) from the well water'),
    'message.trtr.away.unsalted': ('，缺盐 %s 天', ', went %s day(s) without salt'),
    'message.trtr.away.hungry': ('，有 %s 天没吃饱', ', went hungry on %s day(s)'),
    'message.trtr.away.leaving': ('。有人等不下去了，明早还这样就走', '. Some have had enough and will leave tomorrow unless things change'),
    'message.trtr.away.trader': ('。行商正在营火旁', '. A trader is at the campfire now'),
    'profession.trtr.steward': ('管事', 'Steward'),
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
    'block.trtr.watchman_clock': ('值班钟', "Watchman's Clock"),
    'block.trtr.watch_drum': ('更鼓', 'Night-Watch Drum'),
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
    'message.trtr.settler_avoiding': ('%s；躲着工位的坏空气，散了再上工', '%s; keeping away from the foul air at the workplace'),
    'message.trtr.settler_fumes': ('%s 丢下活躲开了：工位有棕烟，那东西吸进去几小时后才发作。把烟接进气管', '%s has left the work: there are brown fumes there, and they strike hours later. Pipe them away'),
    'message.trtr.settler_mist': ('%s 丢下活躲开了：吸收塔在冒酸雾，灼人。塔里换浓酸，或把尾气接上烟囱', '%s has left the work: the absorption tower is blowing acid mist. Charge it with strong acid, or put a chimney on it'),
    'message.trtr.settler_lungs': ('%s 喘不上气，是几个小时前吸进去的棕烟；要停工养病', '%s is short of breath from brown fumes breathed hours ago, and will be off sick'),
    'message.trtr.settler_off_work': ('%s；伤病停工，还要 %s 日', '%s; off work for %s more day(s)'),
    'message.trtr.station_not_yours': ('这个工位在别人的聚落里', 'This workstation lies in a settlement you do not manage'),
    'message.trtr.route_marked': ('这面旗记下了，把手里这面插到路线的另一头', 'Marked: plant the flag in your hand at the other end of the route'),
    'message.trtr.route_linked': ('路线连好了，全长 %s 格', 'Route linked, %s blocks long'),
    'message.trtr.route_end_gone': ('路线的另一头不见了', 'The other end of the route is gone'),
    'message.trtr.route_not_yours': ('有一头在别人的聚落里，或者你名下没有聚落', 'One end lies in a settlement you do not manage, or you manage none'),
    'message.trtr.storage_home': ('%s, %s 的聚落的公共仓库', 'The store of the settlement at %s, %s'),
    'message.trtr.storage_site': ('工地仓库，归 %s, %s 的聚落', 'A site store of the settlement at %s, %s'),
    'message.trtr.storage_nobody': ('这面旗不归哪个聚落：你名下没有聚落', 'This flag belongs to no settlement: you manage none'),
    'message.trtr.carter_no_parking': ('%s 的车到了那头没地方停：路线旗旁边留一块平地', '%s has nowhere to put the cart at the other end: leave level ground beside the route flag'),
    'message.trtr.carter_no_fuel': ('%s 的车油不够走完这一趟', '%s has not enough fuel in the lorry for the trip'),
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
    'tooltip.trtr.storage_flag': ('周围 4 格内的容器成为公共仓库；插在聚落外面，就是一处工地仓库，在那里干活的人从这里取料、交货。空手右键看它归谁', 'Containers within 4 blocks become the communal store. Outside the settlement it makes a site store: whoever works there fetches from it and hands in to it. Use it empty-handed to see whose it is'),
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
    'message.trtr.potter_kiln_too_cool': ('%s：窑里有的坯，木炭和木柴都烧不到它要的火候。加高烟囱，或者把它拿去大窑',
                                          '%s: neither charcoal nor firewood gets this kiln hot enough for what is in it. Build up the chimney, or take it to a bigger kiln'),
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
    'message.trtr.profession_not_mastered': ('你还没亲手做成过这道工序，带不了徒弟：%s',
                                             'You have not done this yourself yet: %s'),
    'message.trtr.assigned': ('%s 现在是%s', '%s is now a %s'),
    'message.trtr.sheet_given': ('%s 收下了配料单', '%s took the charge sheet'),
    'message.trtr.sheet_blank': ('这张配料单是空的', 'This charge sheet is blank'),
    'message.trtr.sheet_needs_cold': ('先让炉子熄火、清空坩埚再开始记录', 'Let the furnace go out and empty the crucible first'),
    'message.trtr.sheet_recording': ('开始记录这一炉，做完后再用配料单右键炉子', 'Recording this batch: use the sheet again when done'),
    'message.trtr.sheet_written': ('配料单写好了：%s 步，%s 秒', 'Charge sheet written: %s steps, %s s'),
    'message.trtr.sheet_nothing_cast': ('这一炉什么也没浇出来，没有记下', 'Nothing was cast: the batch was not written down'),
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
    'message.trtr.sign.infirmary.works': ('医馆算数：病人好得快一倍，仓库里的药夜里用得上', 'The infirmary counts: the sick mend twice as fast and the medicine in the store is used at night'),
    'message.trtr.sign.infirmary.idle': ('还不算医馆：%s', 'Not an infirmary yet: %s'),
    'message.trtr.sign.school.works': ('学堂算数：新来的带着手艺，仓库里有讲哪一行的书，那一行就学得快', 'The school counts: newcomers bring some practice, and a trade with its book in the store is learnt faster'),
    'message.trtr.sign.school.idle': ('还不算学堂：%s', 'Not a school yet: %s'),
    'message.trtr.sign.no_roof': ('头上没有屋顶', 'there is no roof over it'),
    'message.trtr.sign.dark': ('太暗，旁边点一支火把（亮度 %s，要 %s）', 'it is too dark, put a torch beside it (light %s, wants %s)'),
    'message.trtr.sign.no_settlement': ('不在聚落的范围里', 'it stands outside any settlement'),
    'message.trtr.infirmary.cannot': ('在这里治不了%s。%s', 'Cannot treat %s here. %s'),
    'message.trtr.infirmary.none': ('附近没有医馆牌：带他到有顶、亮着灯、挂着医馆牌的屋里', 'There is no infirmary sign near: take the patient to a roofed, lighted room with one'),
    'message.trtr.infirmary.outdoors': ('他在露天，扶到屋里去', 'The patient is out of doors: bring them in'),
    'message.trtr.market_closed': ('集市还没开张：要 %s 人，现在 %s 人', 'The market is not open yet: it takes %s people and there are %s'),
    'message.trtr.market_summary': ('聚落 %s 人，床位 %s，余粮 %s 人·日，账上 %s',
                                    'Settlement: %s people, %s beds, %s ration-days, credit %s'),
    'commands.trtr.settlement.trust': ('%s 现在可以指派这里的居民', '%s may now assign settlers here'),
    'commands.trtr.settlement.untrust': ('%s 不再能指派这里的居民', '%s may no longer assign settlers here'),
    'commands.trtr.settlement.none': ('附近没有你的聚落', 'You own no settlement nearby'),
})
# One usage line each (shown by integration.UsageTooltips): the jobs' stations and radii, settler.Facilities (well within
# 12 blocks down, signs under a roof, mooring post within 2 of water), Growth.market (30 people), RouteFlagBlock, Coins.
translations.update({
    'tooltip.trtr.gather_flag': ('采集工位：周围 24 格内捡散石、割草、挖黏土，送回仓库', 'Gatherer\'s station: picks stones, grass and clay within 24 blocks for the store'),
    'tooltip.trtr.field_flag': ('农夫工位：旗周围 9×9、与旗同高的一块田', 'Farmer\'s station: a 9 by 9 field level with the flag'),
    'tooltip.trtr.forest_flag': ('樵夫工位：周围 12 格内砍树、补种、劈柴', 'Woodcutter\'s station: fells, replants and splits within 12 blocks'),
    'tooltip.trtr.mine_flag': ('矿工工位：插在巷道口，沿旗面朝的方向掘 3 宽 2 高 16 格。空手右键换平巷、下山、上山（井深 6 格，要梯子）；空气不好他不进去',
                               'Miner\'s station: set it at the drift mouth; he drives 3 wide, 2 high and 16 long the way it faces. Empty hand: level, sink or raise (a 6-block shaft; needs ladders). He will not go into bad air'),
    'tooltip.trtr.quarry_flag': ('石匠工位：周围 3 格内劈石头、修方石，照图纸砌墙；锤、楔、凿子从仓库拿',
                                 'Mason\'s station: splits rock within 3 blocks, dresses it, and builds walls from a blueprint; hammer, wedges and chisels come from the store'),
    'tooltip.trtr.route_flag': ('拿着它右键已插好的一面路线旗记下那头，再插到别处连成路线，多远都行。旗边 9 格内停一辆套好牛的牛车，码头泊一条驳船，他们就用它运',
                                'Use it on a placed route flag to remember that end, then plant it elsewhere, as far off as you like. '
                                'Leave a hitched ox cart, or at a dock a barge, within 9 blocks and they haul with it'),
    'tooltip.trtr.mooring_post': ('放在水边 2 格内算码头：路线旗走水路，也能拴船', 'Within two blocks of water it is a dock: route flags go by water. Boats can be made fast to it'),
    'tooltip.trtr.market_stall': ('拿着东西右键看本地价，空手右键交易，潜行空手看聚落；人口 30 起居民来这里买日用品',
                                  'Use with an item for its local price, empty hand to trade, sneak empty-handed for the settlement; '
                                  'from 30 people the residents buy what they need at home here'),
    'tooltip.trtr.well': ('正下方 12 格内见水才算井；居民要有井', 'It counts only with water within 12 blocks straight down; residents want one'),
    'tooltip.trtr.infirmary_sign': ('挂在有顶、亮着灯的屋里成医馆：病人好得快一倍。空手右键看它算不算数、缺什么', 'In a roofed and lighted room it makes an infirmary: the sick get well twice as fast. Use it with an empty hand to see whether it counts and what it lacks'),
    'tooltip.trtr.school_sign': ('挂在带顶的屋里成学堂：新来的居民带着五天的手艺。空手右键看它算不算数', 'In a roofed room it makes a school: newcomers arrive with five days\' practice. Use it with an empty hand to see whether it counts'),
    'tooltip.trtr.copper_ring': ('找零用的小钱', 'Small change'),
    'tooltip.trtr.raw_coin_mold': ('入陶窑烧成币范', 'Fire it in a kiln'),
    'tooltip.trtr.packed_earth_road': ('居民走在上面快 15%，车也快、也装得重。一路修到邻镇，自己走一遍，运费就降', 'Settlers walk 15% faster on it, and carts go faster and carry more. Made all the way to the next town and walked once, it cuts the freight'),
    'tooltip.trtr.gravel_road': ('居民走在上面快 30%，车也快、也装得重。一路修到邻镇，自己走一遍，运费就降', 'Settlers walk 30% faster on it, and carts go faster and carry more. Made all the way to the next town and walked once, it cuts the freight'),
    'tooltip.trtr.stone_slab_road': ('居民走在上面快一半，车也快、也装得重。一路修到邻镇，自己走一遍，运费就降', 'Settlers walk half as fast again on it, and carts go faster and carry more. Made all the way to the next town and walked once, it cuts the freight'),
    'tooltip.trtr.coin_mold': ('对着开盖、金属已熔的坩埚炉顶面右键，一次浇 10 枚：铜、银、金都行', 'Use on the open top of a crucible furnace with molten copper: ten coins a pour'),
})
# Why a craftsman has stopped, told to the owner once (settler.Profession.report); %s is the settler's name.
translations.update({
    'message.trtr.mine_flag.level': ('平巷：从旗前一直往前掘', 'Level: drive straight ahead from the flag'),
    'message.trtr.mine_flag.sink': ('下山：先往下凿 6 格竖井，再往前掘', 'Sink: a shaft 6 blocks down, then ahead'),
    'message.trtr.mine_flag.raise': ('上山：先往上凿 6 格天井，再往前掘', 'Raise: a shaft 6 blocks up, then ahead'),
    'message.trtr.settler_cannot_reach': ('%s 走不到 %s, %s, %s，看看路是不是堵了', '%s cannot get to %s, %s, %s: is the way blocked?'),
    'message.trtr.miner_flooded': ('%s 停工：巷道淹了，要水泵，或者在仓库放空桶', '%s has stopped: the drift is flooded. Set up a pump, or put empty buckets in the store'),
    'message.trtr.miner_no_lamp': ('%s 停工：这里有煤，要安全灯和油脂才敢下去', '%s has stopped: there is coal here, and he wants a safety lamp and oil or tallow'),
    'message.trtr.miner_no_timber': ('%s 停工：顶板不稳，仓库里没有木支柱', '%s has stopped: the roof is unsafe and there are no props in the store'),
    'message.trtr.miner_no_ladder': ('%s 停工：凿井要梯子', '%s has stopped: the shaft needs ladders'),
    'message.trtr.miner_fire_in_the_hole': ('%s 喊：放炮了！退到 %s 格以外他才点火', '%s calls: fire in the hole! He lights nothing until you are more than %s blocks away'),
    'message.trtr.miner_waits_for': ('%s 点不了炮：%s 一直在炮眼边上（%s, %s, %s），走不开', '%s cannot fire his shot: %s is still beside the hole at %s, %s, %s and does not get away'),
    'message.trtr.miner_no_tools': ('%s 停工：仓库里没有啃得动这岩石的镐，也没有石锤', '%s has stopped: no pick in the store will cut this rock, and there is no stone hammer'),
    'message.trtr.mason_no_chisel': ('%s 停工：没有修得动这石坯的凿子', '%s has no chisel that will cut this stone blank'),
    'message.trtr.mason_no_water': ('%s 停工：木楔要泼水才胀，仓库里放一桶水', '%s needs water to swell the wedge: put a bucket of it in the store'),
    'message.trtr.mason_no_tools': ('%s 停工：取石要石锤和木楔', '%s has stopped: quarrying needs a stone hammer and wooden wedges'),
    'message.trtr.smith_no_tools': ('%s 停工：打铁要锤子，冲孔还要冲子', '%s has stopped: forging needs a hammer, and a punch for holes'),
    'message.trtr.smith_no_tongs': ('%s 停工：没有火钳，拿不了红热的铁', '%s has stopped: no tongs to hold hot iron with'),
    'message.trtr.machinist_no_stock': ('%s 停工：仓库里没有这张订单要的毛坯，或者没有车得出它的丝杠', '%s has stopped: the store has no blank for this order, or no lead screw that will cut it'),
    'message.trtr.stoker_no_water': ('%s 撤了火：锅炉快干了，又没有水可添', '%s has drawn the fire: the boiler is nearly dry and there is no water to feed it'),
    'message.trtr.stoker_pressure': ('%s 撤了火：没有安全阀，压力太高', '%s has drawn the fire: no safety valve, and the pressure is too high'),
    'message.trtr.stoker_no_valve': ('%s 不点火：锅炉没有安全阀，也没有压力表', '%s will not light it: the boiler has neither a safety valve nor a pressure gauge'),
    'message.trtr.stoker_scale': ('%s 撤了火：水垢太厚，要稀盐酸来洗', '%s has drawn the fire: the scale is too thick and needs dilute hydrochloric acid'),
    'message.trtr.electrician_burnt_out': ('%s：这里有台机器绕组烧坏了，换上熔丝也是再断，要先重绕', '%s: a machine here has a burnt winding; a new fuse would only blow again until it is rewound'),
    'message.trtr.electrician_no_fuse': ('%s：熔断器烧断了，仓库里没有熔丝', '%s: a fuse has blown and there is no fuse link in the store'),
})
lang(translations)

# Containers that are not vanilla-style inventories but should count as settlement storage.
tag('block', 'settler/storage', ['trtr:bark_box', 'trtr:wicker_basket'])

"""Settlers module (docs/021 sections 3-5; ADR-015): flags, work tag, charge sheet, coins, market stall,
value seeds, trader goods, tags, recipes, translations."""
from trtr_gen import block_item_model, box, drops_self, item_model, lang, shapeless, tag, unlock, write

MC = 'minecraft:'

# ---- items
for name in ['work_tag', 'charge_sheet', 'coin', 'raw_coin_mold', 'coin_mold']:
    item_model(name)

# ---- flags: a pole with a cloth whose texture tells the kinds apart
FLAGS = ['storage_flag', 'gather_flag', 'field_flag', 'forest_flag', 'heap_flag']
ROTATION = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
for name in FLAGS:
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'trtr:block/flag_pole', 'pole': 'trtr:block/flag_pole', 'cloth': f'trtr:block/{name}'},
        'elements': [box([7, 0, 7], [9, 16, 9], '#pole'), box([9, 9, 7.5], [16, 15, 8.5], '#cloth')]})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'facing={facing}': {'model': f'trtr:block/{name}', 'y': angle} for facing, angle in ROTATION.items()}})
    item_model(name, texture=f'trtr:item/{name}')
    drops_self(name)

# ---- market stall: a counter under an awning
write('assets/trtr/models/block/market_stall.json', {
    'parent': 'minecraft:block/block',
    'textures': {'particle': 'trtr:block/market_stall_counter', 'counter': 'trtr:block/market_stall_counter',
                 'awning': 'trtr:block/market_stall_awning', 'post': 'trtr:block/flag_pole'},
    'elements': [box([0, 0, 0], [16, 9, 16], '#counter'), box([0, 9, 0], [2, 14, 2], '#post'),
                 box([14, 9, 0], [16, 14, 2], '#post'), box([0, 9, 14], [2, 14, 16], '#post'),
                 box([14, 9, 14], [16, 14, 16], '#post'), box([0, 14, 0], [16, 16, 16], '#awning')]})
write('assets/trtr/blockstates/market_stall.json', {'variants': {'': {'model': 'trtr:block/market_stall'}}})
block_item_model('market_stall')
drops_self('market_stall')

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
for name in ['charge_sheet', 'storage_flag', 'gather_flag', 'field_flag', 'forest_flag', 'heap_flag', 'market_stall']:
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
tag('block', 'mineable/axe', [f'trtr:{name}' for name in FLAGS + ['market_stall']], namespace='minecraft')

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
               'smelter': ('冶工', 'Smelter')}
translations = {f'profession.trtr.{key}': names for key, names in PROFESSIONS.items()}
translations.update({
    'entity.trtr.settler': ('居民', 'Settler'),
    'entity.trtr.settler.trader': ('行商', 'Itinerant Trader'),
    'item.trtr.work_tag': ('工牌', 'Work Tag'),
    'item.trtr.charge_sheet': ('配料单', 'Charge Sheet'),
    'item.trtr.coin': ('铜币', 'Coin'),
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
    'tooltip.trtr.charge_sheet.blank': ('空白。手持它右键熄火的空坩埚炉开始记录，做完一炉再右键一次',
                                        'Blank. Use on a cold, empty crucible furnace to start recording'),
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

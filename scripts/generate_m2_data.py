"""M2 fire and copper (docs/012): recipes, models, loot, tags, worldgen, translations."""
from trtr_gen import (FACING_ROTATION, block_item_model, block_loot, box, drops_self, item_model, lang, pool,
                      shaped, shapeless, state_is, tag, unlock, write)

SHAPES = ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']
TOOLS = SHAPES[1:]

# ---- recipes (all fit the 2x2 inventory grid)
shapeless('tempered_clay', ['minecraft:clay_ball'] * 3 + ['minecraft:sand'], count=4)
shaped('raw_crucible', ['TT', 'TT'], {'T': 'tempered_clay'})
shaped('mold_blank', ['TT'], {'T': 'tempered_clay'})
shaped('kiln', ['SS', 'TT'], {'S': 'loose_stone', 'T': 'tempered_clay'})
shaped('firewood_stack', ['WW', 'WW'], {'W': 'firewood'})
shaped('stone_hammer', ['S ', 'RK'], {'S': 'loose_stone', 'R': 'rope', 'K': 'minecraft:stick'})
shaped('sieve', ['FF', 'KK'], {'F': 'plant_fiber', 'K': 'minecraft:stick'})
shaped('crucible_furnace', ['BB', 'CB'], {'B': 'minecraft:brick', 'C': 'crucible'})
shaped('bellows', ['LP', 'LK'], {'L': 'minecraft:leather', 'P': '#minecraft:planks', 'K': 'minecraft:stick'})
for tool in TOOLS:
    shaped(f'copper_{tool}', ['H ', 'RK'], {'H': f'copper_{tool}_head', 'R': 'rope', 'K': 'minecraft:stick'},
           kind='trtr:tool_assembly')
    unlock(f'copper_{tool}', f'copper_{tool}_head')
for recipe, ingredient in {'tempered_clay': 'minecraft:clay_ball', 'raw_crucible': 'tempered_clay',
                           'mold_blank': 'tempered_clay', 'kiln': 'tempered_clay', 'firewood_stack': 'firewood',
                           'stone_hammer': 'loose_stone', 'sieve': 'plant_fiber',
                           'crucible_furnace': 'crucible', 'bellows': 'minecraft:leather'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['firewood', 'tempered_clay', 'raw_crucible', 'crucible', 'mold_blank', 'malachite_chunk', 'crushed_ore',
             'ore_concentrate', 'slag', 'crude_copper', 'sieve']:
    item_model(name)
item_model('stone_hammer', parent='minecraft:item/handheld')
for shape in SHAPES:
    item_model(f'raw_{shape}_mold')
    item_model(f'{shape}_mold')
for tool in TOOLS:
    item_model(f'copper_{tool}_head')
    item_model(f'copper_{tool}', parent='minecraft:item/handheld')

# ---- block models and states
write('assets/trtr/models/block/firewood_stack.json', {'parent': 'minecraft:block/cube_column', 'textures': {
    'end': 'trtr:block/firewood_stack_end', 'side': 'trtr:block/firewood_stack_side'}})
write('assets/trtr/models/block/firewood_stack_lit.json', {'parent': 'minecraft:block/cube_column', 'textures': {
    'end': 'trtr:block/firewood_stack_end_lit', 'side': 'trtr:block/firewood_stack_side_lit'}})
write('assets/trtr/blockstates/firewood_stack.json', {'variants': {
    'lit=false': {'model': 'trtr:block/firewood_stack'}, 'lit=true': {'model': 'trtr:block/firewood_stack_lit'}}})
block_item_model('firewood_stack')

for count, height in {1: 6, 2: 11, 3: 16}.items():
    write(f'assets/trtr/models/block/charcoal_heap_{count}.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': 'trtr:block/charcoal_heap', 'all': 'trtr:block/charcoal_heap'},
        'elements': [box([0, 0, 0], [16, height, 16], '#all', cull=['down'])]})
write('assets/trtr/blockstates/charcoal_heap.json', {'variants': {
    f'count={count}': {'model': f'trtr:block/charcoal_heap_{count}'} for count in [1, 2, 3]}})
block_item_model('charcoal_heap', 'charcoal_heap_3')


def oriented(name, variants):
    """variants: state suffix -> (model name, textures). All share minecraft:block/orientable."""
    states = {}
    for suffix, (model, textures) in variants.items():
        write(f'assets/trtr/models/block/{model}.json', {'parent': 'minecraft:block/orientable', 'textures': textures})
        for facing, rotation in FACING_ROTATION.items():
            variant = {'model': f'trtr:block/{model}'}
            if rotation:
                variant['y'] = rotation
            states[f'facing={facing},{suffix}'] = variant
    write(f'assets/trtr/blockstates/{name}.json', {'variants': states})
    block_item_model(name)


oriented('kiln', {
    'lit=false': ('kiln', {'top': 'trtr:block/kiln_top', 'side': 'trtr:block/kiln_side', 'front': 'trtr:block/kiln_front'}),
    'lit=true': ('kiln_lit', {'top': 'trtr:block/kiln_top', 'side': 'trtr:block/kiln_side', 'front': 'trtr:block/kiln_front_lit'})})
furnace = {}
for lit in [False, True]:
    for is_open in [False, True]:
        model = 'crucible_furnace' + ('_lit' if lit else '') + ('_open' if is_open else '')
        top = 'trtr:block/crucible_furnace_top' + ('_open' if is_open else '') + ('_hot' if lit and is_open else '')
        furnace[f'lit={str(lit).lower()},open={str(is_open).lower()}'] = (model, {
            'top': top, 'side': 'trtr:block/crucible_furnace_side',
            'front': 'trtr:block/crucible_furnace_front' + ('_lit' if lit else '')})
oriented('crucible_furnace', furnace)

# Bellows: a leather bag between two boards, nozzle pointing north in the base model.
write('assets/trtr/models/block/bellows.json', {
    'parent': 'minecraft:block/block',
    'textures': {'particle': 'trtr:block/bellows_board', 'board': 'trtr:block/bellows_board',
                 'bag': 'trtr:block/bellows_bag', 'nozzle': 'trtr:block/bellows_nozzle'},
    'elements': [box([1, 0, 3], [15, 2, 15], '#board', cull=['down']), box([2, 2, 4], [14, 8, 14], '#bag'),
                 box([1, 8, 3], [15, 10, 15], '#board'), box([6, 1, 0], [10, 5, 3], '#nozzle'),
                 box([7, 10, 12], [9, 12, 16], '#board')]})
write('assets/trtr/blockstates/bellows.json', {'variants': {
    f'facing={facing}': ({'model': 'trtr:block/bellows', 'y': rotation} if rotation else {'model': 'trtr:block/bellows'})
    for facing, rotation in FACING_ROTATION.items()}})
block_item_model('bellows')

for grade in ['poor', 'medium', 'rich']:
    write(f'assets/trtr/models/block/malachite_ore_{grade}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/malachite_ore_{grade}'}})
write('assets/trtr/blockstates/malachite_ore.json', {'variants': {
    f'grade={grade}': {'model': f'trtr:block/malachite_ore_{grade}'} for grade in ['poor', 'medium', 'rich']}})
block_item_model('malachite_ore', 'malachite_ore_medium')

stones = [([5, 0, 5], [11, 2, 11]), ([10, 0, 3], [13, 1, 7]), ([2, 0, 9], [6, 1, 13])]
write('assets/trtr/models/block/malachite_float.json', {
    'parent': 'minecraft:block/block', 'ambientocclusion': False,
    'textures': {'particle': 'trtr:block/malachite_float', 'stone': 'trtr:block/malachite_float'},
    'elements': [box(start, end, '#stone', cull=['down']) for start, end in stones]})
write('assets/trtr/blockstates/malachite_float.json', {'variants': {'': {'model': 'trtr:block/malachite_float'}}})
item_model('malachite_float', 'trtr:item/malachite_chunk')

# ---- loot (malachite blocks drop from code: their chunk carries the grade's composition)
block_loot('firewood_stack', [pool('firewood', [state_is('firewood_stack', lit=False)], count=4)])
block_loot('charcoal_heap', [pool('minecraft:charcoal', [state_is('charcoal_heap', count=count)], count=count)
                             for count in [1, 2, 3]])
for name in ['kiln', 'crucible_furnace', 'bellows']:
    drops_self(name)

# ---- tags
tag('block', 'mineable/pickaxe', ['trtr:malachite_ore', 'trtr:kiln', 'trtr:crucible_furnace'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:firewood_stack', 'trtr:bellows'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:charcoal_heap'], 'minecraft')
tag('block', 'chimney', ['minecraft:bricks', 'minecraft:brick_wall'])
tag('item', 'pickaxes', ['trtr:copper_pickaxe'], 'minecraft')
tag('item', 'axes', ['trtr:copper_axe'], 'minecraft')
tag('item', 'shovels', ['trtr:copper_shovel'], 'minecraft')
tag('item', 'hoes', ['trtr:copper_hoe'], 'minecraft')
tag('item', 'swords', ['trtr:copper_knife'], 'minecraft')

# ---- worldgen: interim malachite veins and surface float until the deposit generator (docs/015) lands
for grade, size, chance in [('poor', 14, 3), ('medium', 10, 5), ('rich', 6, 12)]:
    write(f'data/trtr/worldgen/configured_feature/malachite_{grade}.json', {'type': 'minecraft:ore', 'config': {
        'size': size, 'discard_chance_on_air_exposure': 0.0, 'targets': [{
            'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:base_stone_overworld'},
            'state': {'Name': 'trtr:malachite_ore', 'Properties': {'grade': grade}}}]}})
    write(f'data/trtr/worldgen/placed_feature/malachite_{grade}.json', {'feature': f'trtr:malachite_{grade}', 'placement': [
        {'type': 'minecraft:rarity_filter', 'chance': chance}, {'type': 'minecraft:in_square'},
        {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform',
         'min_inclusive': {'absolute': 44}, 'max_inclusive': {'absolute': 112}}}, {'type': 'minecraft:biome'}]})
write('data/trtr/neoforge/biome_modifier/add_malachite.json', {'type': 'neoforge:add_features',
      'biomes': '#minecraft:is_overworld', 'step': 'underground_ores',
      'features': [f'trtr:malachite_{grade}' for grade in ['poor', 'medium', 'rich']]})
write('data/trtr/worldgen/configured_feature/malachite_float_patch.json', {
    'type': 'minecraft:random_patch', 'config': {'tries': 6, 'xz_spread': 6, 'y_spread': 0, 'feature': {
        'feature': {'type': 'minecraft:simple_block', 'config': {'to_place': {
            'type': 'minecraft:simple_state_provider', 'state': {'Name': 'trtr:malachite_float'}}}},
        'placement': [{'type': 'minecraft:heightmap', 'heightmap': 'MOTION_BLOCKING_NO_LEAVES'}, {
            'type': 'minecraft:block_predicate_filter', 'predicate': {'type': 'minecraft:all_of', 'predicates': [
                {'type': 'minecraft:matching_blocks', 'blocks': ['minecraft:air']},
                {'type': 'minecraft:would_survive', 'state': {'Name': 'trtr:malachite_float'}}]}}]}}})
write('data/trtr/worldgen/placed_feature/malachite_float.json', {'feature': 'trtr:malachite_float_patch', 'placement': [
    {'type': 'minecraft:rarity_filter', 'chance': 10}, {'type': 'minecraft:in_square'},
    {'type': 'minecraft:heightmap', 'heightmap': 'MOTION_BLOCKING_NO_LEAVES'}, {'type': 'minecraft:biome'}]})
write('data/trtr/neoforge/biome_modifier/add_malachite_float.json', {'type': 'neoforge:add_features',
      'biomes': '#minecraft:is_overworld', 'features': 'trtr:malachite_float', 'step': 'vegetal_decoration'})

# ---- translations
SHAPE_NAMES = {'ingot': ('锭', 'Ingot'), 'pickaxe': ('镐', 'Pickaxe'), 'axe': ('斧', 'Axe'), 'shovel': ('铲', 'Shovel'),
               'hoe': ('锄', 'Hoe'), 'knife': ('刮刀', 'Knife')}
t = {
 'item.trtr.firewood': ('木柴', 'Firewood'), 'item.trtr.tempered_clay': ('夹砂陶泥', 'Tempered Clay'),
 'item.trtr.raw_crucible': ('坩埚坯', 'Unfired Crucible'), 'item.trtr.crucible': ('坩埚', 'Crucible'),
 'item.trtr.mold_blank': ('范坯', 'Mold Blank'), 'item.trtr.malachite_chunk': ('孔雀石矿块', 'Malachite Ore Chunk'),
 'item.trtr.crushed_ore': ('碎矿', 'Crushed Ore'), 'item.trtr.ore_concentrate': ('精矿', 'Ore Concentrate'),
 'item.trtr.slag': ('炉渣', 'Slag'), 'item.trtr.crude_copper': ('粗铜', 'Crude Copper'),
 'item.trtr.stone_hammer': ('石锤', 'Stone Hammer'), 'item.trtr.sieve': ('筛子', 'Sieve'),
 'block.trtr.firewood_stack': ('柴堆', 'Firewood Stack'), 'block.trtr.charcoal_heap': ('木炭堆', 'Charcoal Heap'),
 'block.trtr.kiln': ('陶窑', 'Pottery Kiln'), 'block.trtr.crucible_furnace': ('坩埚炉', 'Crucible Furnace'),
 'block.trtr.bellows': ('皮风箱', 'Bellows'), 'block.trtr.malachite_ore': ('孔雀石矿', 'Malachite Ore'),
 'block.trtr.malachite_float': ('孔雀石转石', 'Malachite Float'),
 'fire.trtr.none': ('不发光', 'no glow'), 'fire.trtr.dark_red': ('暗红', 'dull red'),
 'fire.trtr.cherry': ('樱红', 'cherry red'), 'fire.trtr.orange_red': ('橙红', 'orange-red'),
 'fire.trtr.orange_yellow': ('橙黄', 'orange-yellow'), 'fire.trtr.yellow_white': ('黄白', 'yellow-white'),
 'message.trtr.kiln_status': ('火色：%s · 燃料 %s · 窑内 %s 件', 'Fire: %s · Fuel %s · %s pieces inside'),
 'message.trtr.furnace_status': ('火色：%s · 燃料 %s · %s', 'Fire: %s · Fuel %s · %s'),
 'message.trtr.crucible_empty': ('坩埚是空的', 'crucible empty'),
 'message.trtr.crucible_solid': ('炉料尚未熔化', 'charge not yet molten'),
 'message.trtr.crucible_molten': ('铜液约 %s 锭，%s', 'about %s ingots of melt, %s'),
 'message.trtr.fuel_full': ('燃料已经装满', 'The firebox is full'),
 'message.trtr.needs_fuel': ('先加木柴或木炭', 'Add firewood or charcoal first'),
 'message.trtr.kiln_full': ('窑里放不下了', 'The kiln is full'),
 'message.trtr.lid_closed': ('先打开炉盖（空手右键顶面）', 'Open the lid first (empty hand on the top)'),
 'message.trtr.not_molten': ('还没有熔化', 'Nothing is molten yet'),
 'message.trtr.not_enough_metal': ('铜液不够浇这一件', 'Not enough melt for this mold'),
 'message.trtr.nothing_to_skim': ('没有渣可扒', 'Nothing to skim'),
 'message.trtr.crucible_full': ('坩埚装满了', 'The crucible is full'),
 'message.trtr.fuel_goes_in_side': ('木柴从侧面的炉膛加', 'Firewood goes in the firebox on the side'),
 'message.trtr.charge_goes_on_top': ('炉料从顶面的炉口装', 'Charge goes in through the mouth on top'),
 'message.trtr.bellows_no_furnace': ('出风口前面没有坩埚炉', 'There is no crucible furnace in front of the nozzle'),
 'message.trtr.sieve_needs_water': ('要对着水淘洗', 'Aim at water to wash ore'),
 'message.trtr.forge_progress': ('冷锻 %s/%s', 'Cold-worked %s/%s'),
 'message.trtr.forge_cracked': ('锻过头，开裂了。回炉重铸吧。', 'Overworked: it cracked. Back to the crucible.'),
 'tooltip.trtr.firewood': ('陶窑和坩埚炉的燃料；四份码成柴堆可烧炭', 'Fuel for kiln and furnace; stack four to burn charcoal'),
 'tooltip.trtr.firewood_stack': ('用火把点燃，再用土石盖住六面，两分钟后成炭', 'Light with a torch, cover all six sides with earth or stone; charcoal in two minutes'),
 'tooltip.trtr.tempered_clay': ('掺了砂的陶泥，烧制时不易开裂', 'Clay tempered with sand so it survives firing'),
 'tooltip.trtr.mold_blank': ('另一只手拿样板（石器、铜器或砖），右键压出型腔', 'Hold a pattern (a tool or a brick) in the other hand and use to press a cavity'),
 'tooltip.trtr.raw_mold': ('放进陶窑烧成陶范', 'Fire in a kiln'),
 'tooltip.trtr.mold': ('对着开盖的坩埚炉右键浇铸', 'Use on an open crucible furnace to cast'),
 'tooltip.trtr.raw_crucible': ('要烧到橙红色以上：木柴加三节砖烟囱，或用木炭', 'Needs an orange-red kiln: firewood with a three-block brick chimney, or charcoal'),
 'tooltip.trtr.kiln': ('右键装坯、加燃料，火把点火，空手取出。上方的砖块是烟囱。', 'Use to load ware and fuel, light with a torch, empty hand to unload. Bricks stacked above act as a chimney.'),
 'tooltip.trtr.crucible_furnace': ('侧面加燃料和点火；顶面开盖、装料、扒渣（锹）、浇铸（陶范）', 'Side: fuel and ignition. Top: lid, charge, skim (shovel), cast (mold)'),
 'tooltip.trtr.bellows': ('出风口对着坩埚炉放置，右键鼓风', 'Place with the nozzle against a crucible furnace; use to pump'),
 'tooltip.trtr.stone_hammer': ('另一只手拿矿块：碎矿。拿铜工具头：冷锻。', 'Other hand holding ore: crush. Holding a copper tool head: cold-work.'),
 'tooltip.trtr.sieve': ('另一只手拿碎矿，对着水右键淘洗', 'Hold crushed ore in the other hand and use on water'),
 'tooltip.trtr.ore_chunk': ('用石锤敲碎后才能入炉', 'Crush with a stone hammer before smelting'),
 'tooltip.trtr.crushed_ore': ('可直接入炉，淘洗后渣更少', 'Smelt as is, or wash it for less slag'),
 'tooltip.trtr.ore_concentrate': ('从坩埚炉顶面装入，配上木炭', 'Charge through the furnace mouth together with charcoal'),
 'tooltip.trtr.slag': ('里面还裹着金属，可以回炉', 'Still holds metal; it can be smelted again'),
 'tooltip.trtr.crude_copper': ('杂质偏多，回炉吹炼可以提纯', 'Impure; remelt and blow air over it to refine'),
 'tooltip.trtr.tool_head': ('配上绳和木棍组装；可先用石锤冷锻', 'Assemble with cord and a stick; cold-work with a hammer first if you like'),
 'tooltip.trtr.copper.bright': ('色泽红亮', 'Bright red'), 'tooltip.trtr.copper.dull': ('略显灰暗', 'Slightly dull'),
 'tooltip.trtr.copper.brittle': ('含铁偏高，质脆', 'Iron-rich and brittle'),
 'tooltip.trtr.copper.sulfur': ('断口发黑，有气孔', 'Dark, porous fracture'),
 'tooltip.trtr.work_hardening': ('冷锻 %s/%s', 'Cold-worked %s/%s'),
 'tooltip.trtr.hold_shift': ('按住 Shift 查看成分', 'Hold Shift for composition'),
 'tooltip.trtr.component': ('%s %s%%', '%s %s%%'),
}
for shape, (zh, en) in SHAPE_NAMES.items():
    t[f'item.trtr.raw_{shape}_mold'] = (f'{zh}范坯', f'Unfired {en} Mold')
    t[f'item.trtr.{shape}_mold'] = (f'{zh}陶范', f'{en} Mold')
for tool in TOOLS:
    zh, en = SHAPE_NAMES[tool]
    t[f'item.trtr.copper_{tool}_head'] = (f'铜{zh}头' if tool != 'knife' else '铜刀头', f'Copper {en} Head')
    t[f'item.trtr.copper_{tool}'] = (f'铜{zh}', f'Copper {en}')
SUBSTANCES = {
 'carbon': ('炭', 'Carbon'), 'iron': ('铁', 'Iron'), 'copper': ('铜', 'Copper'), 'tin': ('锡', 'Tin'),
 'oxygen': ('氧气', 'Oxygen'), 'hydrogen': ('氢气', 'Hydrogen'), 'carbon_monoxide': ('一氧化碳', 'Carbon monoxide'),
 'carbon_dioxide': ('二氧化碳', 'Carbon dioxide'), 'sulfur_dioxide': ('二氧化硫', 'Sulfur dioxide'), 'water': ('水', 'Water'),
 'calcium_carbonate': ('方解石', 'Calcite'), 'calcium_oxide': ('生石灰', 'Quicklime'),
 'calcium_hydroxide': ('熟石灰', 'Slaked lime'), 'silica': ('石英', 'Quartz'), 'calcium_silicate': ('硅酸钙', 'Calcium silicate'),
 'hematite': ('赤铁矿', 'Hematite'), 'magnetite': ('磁铁矿', 'Magnetite'), 'copper_oxide': ('黑铜矿', 'Tenorite'),
 'cuprous_oxide': ('赤铜矿', 'Cuprite'), 'malachite': ('孔雀石', 'Malachite'), 'chalcocite': ('辉铜矿', 'Chalcocite'),
 'troilite': ('硫化亚铁', 'Iron sulfide'), 'kaolinite': ('高岭石', 'Kaolinite'), 'metakaolin': ('偏高岭石', 'Metakaolin'),
 'mullite': ('莫来石', 'Mullite'), 'cellulose': ('木质', 'Wood'),
}
for name, values in SUBSTANCES.items():
    t['substance.trtr.' + name] = values
lang(t)
print('M2 data generated.')

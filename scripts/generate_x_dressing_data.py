"""Ore dressing (docs/019 三、选矿): recipes, models, loot, tags, translations.

Separation rules live in code (com.trtr.process.Dressing / Roasting). Textures are not painted here:
see scripts/texture_requests/dressing.md.
"""
import json

from trtr_gen import (FACES, FACING_ROTATION, ROOT, block_item_model, box, drops_self, item_model, shaped,
                      shapeless, tag, unlock, write)


def lang(translations, keep_existing=()):
    """translations: key -> (zh_cn, en_us). Keys listed in keep_existing are only added when missing
    (substance names that another module may already have translated)."""
    for index, locale in enumerate(['zh_cn', 'en_us']):
        path = f'assets/trtr/lang/{locale}.json'
        target = ROOT / path
        content = json.loads(target.read_text(encoding='utf-8')) if target.exists() else {}
        for key, values in translations.items():
            if key in keep_existing and key in content:
                continue
            content[key] = values[index]
        write(path, content)


def model(name, textures, elements):
    particle = next(iter(textures.values()))
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': particle, **textures}, 'elements': elements})


def simple(name, parent, textures):
    write(f'assets/trtr/models/block/{name}.json', {'parent': parent, 'textures': textures})


def variant(model_name, **rotation):
    return {'model': f'trtr:block/{model_name}', **rotation}


def facing_block(name):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'facing={facing}': variant(name, **({'y': rotation} if rotation else {}))
        for facing, rotation in FACING_ROTATION.items()}})
    block_item_model(name)


def plain_block(name):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': variant(name)}})
    block_item_model(name)


# ---- items
for name in ['tailings', 'flotation_reagent', 'gold_pan', 'hand_lodestone']:
    item_model(name)

# ---- hand devices
model('ore_sorting_table', {'top': 'trtr:block/ore_sorting_table_top', 'leg': 'trtr:block/ore_sorting_table_leg'}, [
    box([0, 10, 0], [16, 12, 16], '#top'),
    box([1, 0, 1], [3, 10, 3], '#leg', cull=['down']), box([13, 0, 1], [15, 10, 3], '#leg', cull=['down']),
    box([1, 0, 13], [3, 10, 15], '#leg', cull=['down']), box([13, 0, 13], [15, 10, 15], '#leg', cull=['down'])])
plain_block('ore_sorting_table')

model('ore_mortar', {'stone': 'trtr:block/ore_mortar_side', 'top': 'trtr:block/ore_mortar_top'}, [
    {'from': [2, 0, 2], 'to': [14, 10, 14], 'faces': {
        side: {'texture': '#top' if side == 'up' else '#stone'} for side in FACES}}])
plain_block('ore_mortar')

# The trough runs north (FACING is the way the water goes): floor, two side boards, three riffles.
model('ore_sluice', {'wood': 'trtr:block/ore_sluice', 'riffle': 'trtr:block/ore_sluice_riffle'}, [
    box([0, 0, 0], [16, 2, 16], '#wood', cull=['down']),
    box([0, 2, 0], [2, 8, 16], '#wood'), box([14, 2, 0], [16, 8, 16], '#wood'),
    box([2, 2, 2], [14, 4, 3], '#riffle'), box([2, 2, 7], [14, 4, 8], '#riffle'), box([2, 2, 12], [14, 4, 13], '#riffle')])
facing_block('ore_sluice')

for lit in [False, True]:
    suffix = '_lit' if lit else ''
    model('roast_heap' + suffix, {'side': 'trtr:block/roast_heap_side' + suffix, 'top': 'trtr:block/roast_heap_top' + suffix,
                                 'bottom': 'trtr:block/roast_heap_bottom'}, [
        {'from': [0, 0, 0], 'to': [16, 12, 16], 'faces': {
            side: {'texture': '#top' if side == 'up' else '#bottom' if side == 'down' else '#side'} for side in FACES}}])
write('assets/trtr/blockstates/roast_heap.json', {'variants': {
    'lit=false': variant('roast_heap'), 'lit=true': variant('roast_heap_lit')}})
block_item_model('roast_heap')

# ---- powered machines: an oriented box each
MACHINES = ['edge_runner_mill', 'jaw_crusher', 'ball_mill', 'buddle', 'ore_jig', 'shaking_table', 'flotation_cell']
for machine in MACHINES:
    simple(machine, 'minecraft:block/orientable', {'top': f'trtr:block/{machine}_top', 'side': f'trtr:block/{machine}_side',
                                                   'front': f'trtr:block/{machine}_front'})
    facing_block(machine)
simple('magnetic_separator', 'minecraft:block/cube_bottom_top', {
    'top': 'trtr:block/magnetic_separator_top', 'side': 'trtr:block/magnetic_separator_side',
    'bottom': 'trtr:block/magnetic_separator_bottom'})
plain_block('magnetic_separator')

# ---- recipes
shaped('ore_sorting_table', ['PPP', 'S S'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
shaped('ore_mortar', ['C C', ' C '], {'C': 'minecraft:cobblestone'})
shaped('ore_sluice', ['P P', 'PSP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=2)
shaped('gold_pan', ['P P', ' P '], {'P': '#minecraft:planks'})
shapeless('roast_heap', ['firewood', 'firewood', 'firewood', 'minecraft:gravel'])
shaped('edge_runner_mill', ['M', 'G', 'C'], {'M': 'millstone_wheel', 'G': 'wooden_gear', 'C': 'cut_stone_slab'})
shaped('buddle', ['PGP', 'PPP'], {'P': '#minecraft:planks', 'G': 'wooden_gear'})
shaped('ore_jig', ['PSP', 'PGP'], {'P': '#minecraft:planks', 'S': 'sieve', 'G': 'wooden_gear'})
shaped('shaking_table', ['PPP', 'SGS'], {'P': '#minecraft:planks', 'S': 'minecraft:stick', 'G': 'wooden_gear'})
shapeless('flotation_cell', ['barrel', 'wooden_gear', 'wheel_paddle'])
shaped('jaw_crusher', ['I I', 'IGI', 'III'], {'I': 'minecraft:iron_ingot', 'G': 'wooden_gear'})
shaped('ball_mill', ['III', 'G I', 'III'], {'I': 'minecraft:iron_ingot', 'G': 'wooden_gear'})
shaped('magnetic_separator', ['CLC', 'I I', 'III'], {'C': 'minecraft:copper_ingot', 'L': 'hand_lodestone',
                                                      'I': 'minecraft:iron_ingot'})
write('data/trtr/recipe/dressing_reducing_pack.json', {'type': 'trtr:dressing_reducing_pack', 'category': 'misc'})
for recipe, ingredient in {
        'ore_sorting_table': 'malachite_chunk', 'ore_mortar': 'crushed_ore', 'ore_sluice': 'crushed_ore',
        'gold_pan': 'crushed_ore', 'roast_heap': 'firewood', 'edge_runner_mill': 'millstone_wheel',
        'buddle': 'wooden_gear', 'ore_jig': 'wooden_gear', 'shaking_table': 'wooden_gear', 'flotation_cell': 'flotation_reagent',
        'jaw_crusher': 'minecraft:iron_ingot', 'ball_mill': 'minecraft:iron_ingot', 'magnetic_separator': 'hand_lodestone',
        'dressing_reducing_pack': 'crushed_ore'}.items():
    unlock(recipe, ingredient)

# ---- loot and tags
WOODEN = ['ore_sorting_table', 'ore_sluice', 'buddle', 'ore_jig', 'shaking_table', 'flotation_cell']
STONY = ['ore_mortar', 'edge_runner_mill', 'jaw_crusher', 'ball_mill', 'magnetic_separator']
for name in WOODEN + STONY + ['roast_heap']:
    drops_self(name)
tag('block', 'mineable/axe', [f'trtr:{name}' for name in WOODEN], 'minecraft')
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in STONY], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:roast_heap'], 'minecraft')
# Whole ore chunks: what the sorting table, the crushers and the roast heap take. Other modules append theirs.
tag('item', 'ore_chunks', ['trtr:malachite_chunk', 'minecraft:raw_copper', 'trtr:tennantite_chunk'])

# ---- translations
SUBSTANCES = {
 'substance.trtr.chalcopyrite': ('黄铜矿', 'Chalcopyrite'), 'substance.trtr.pyrite': ('黄铁矿', 'Pyrite'),
 'substance.trtr.galena': ('方铅矿', 'Galena'), 'substance.trtr.sphalerite': ('闪锌矿', 'Sphalerite'),
 'substance.trtr.litharge': ('密陀僧', 'Litharge'), 'substance.trtr.zinc_oxide': ('氧化锌', 'Zinc Oxide'),
 'substance.trtr.magnetite': ('磁铁矿', 'Magnetite'),
}
t = {
 'item.trtr.tailings': ('尾矿', 'Tailings'), 'item.trtr.flotation_reagent': ('浮选药剂', 'Flotation Reagent'),
 'item.trtr.gold_pan': ('淘金盘', 'Gold Pan'), 'item.trtr.hand_lodestone': ('天然磁石', 'Lodestone'),
 'block.trtr.ore_sorting_table': ('分拣台', 'Ore Sorting Table'), 'block.trtr.ore_mortar': ('石臼', 'Stone Mortar'),
 'block.trtr.ore_sluice': ('溜槽', 'Sluice'), 'block.trtr.roast_heap': ('焙烧垛', 'Roast Heap'),
 'block.trtr.edge_runner_mill': ('石碾', 'Edge-Runner Mill'), 'block.trtr.jaw_crusher': ('颚式破碎机', 'Jaw Crusher'),
 'block.trtr.ball_mill': ('球磨机', 'Ball Mill'), 'block.trtr.buddle': ('圆池淘洗台', 'Buddle'),
 'block.trtr.ore_jig': ('跳汰机', 'Jig'), 'block.trtr.shaking_table': ('摇床', 'Shaking Table'),
 'block.trtr.flotation_cell': ('浮选槽', 'Flotation Cell'), 'block.trtr.magnetic_separator': ('电磁选机', 'Magnetic Separator'),
 'tooltip.trtr.grain.coarse': ('粒度：粗（碎矿）', 'Grain: coarse (crushed ore)'),
 'tooltip.trtr.grain.medium': ('粒度：中（矿砂）', 'Grain: medium (ore sand)'),
 'tooltip.trtr.grain.fine': ('粒度：细（矿粉）——每次湿法作业流失 8%', 'Grain: fine (ore flour) - loses 8% in every wet step'),
 'tooltip.trtr.hand_picked': ('已手选', 'Hand-picked'),
 'tooltip.trtr.tailings': ('选矿的轻产物，里面还有没收回的矿物，可以再选', 'The light product of dressing; still holds unrecovered mineral and can be treated again'),
 'tooltip.trtr.flotation_reagent': ('右键浮选槽加药，一份够浮选 8 份矿', 'Use on a flotation cell; one portion floats 8 portions of ore'),
 'tooltip.trtr.gold_pan': ('另一只手拿矿料，对着水右键：留 97% 的极重矿物（金、锡石、方铅矿），慢',
                           'Hold ore in the other hand and use on water: keeps 97% of the very heavy minerals (gold, cassiterite, galena); slow'),
 'tooltip.trtr.hand_lodestone': ('另一只手拿矿料右键：吸出磁铁矿，一次一份', 'Hold ore in the other hand and use: pulls out the magnetite, one portion at a time'),
 'tooltip.trtr.ore_sorting_table': ('拿整块矿右键：去掉 30% 的脉石，矿物损失 2%；每块只能选一次',
                                    'Use a whole ore chunk on it: sheds 30% of the gangue for 2% of the mineral; once per chunk'),
 'tooltip.trtr.ore_mortar': ('拿碎矿、精矿或尾矿右键：舂成细粒，一次一份', 'Use crushed ore, concentrate or tailings on it: pounds one portion to fine grain'),
 'tooltip.trtr.edge_runner_mill': ('400 W（一头牲口）：4 秒碾一份，出中粒', '400 W (one animal): mills a portion to medium grain every 4 seconds'),
 'tooltip.trtr.jaw_crusher': ('1.5 kW：1 秒碎一块整矿，出粗粒', '1.5 kW: crushes one ore chunk a second to coarse grain'),
 'tooltip.trtr.ball_mill': ('2 kW：2 秒磨一份，出细粒', '2 kW: grinds a portion to fine grain every 2 seconds'),
 'tooltip.trtr.ore_sluice': ('首尾相接铺成一条，槽头要有流水：重矿物留 92%、轻矿物留 20%（三节以上）；空手清理横档',
                             'Lay several in a line with flowing water at the head: keeps 92% heavy, 20% light (three or more); empty hand cleans the riffles'),
 'tooltip.trtr.buddle': ('200 W：重矿物留 95%，轻矿物留 8%', '200 W: keeps 95% heavy, 8% light'),
 'tooltip.trtr.ore_jig': ('300 W，接在凸轮轴侧面：重矿物留 96%，轻矿物留 6%', '300 W, beside a camshaft: keeps 96% heavy, 6% light'),
 'tooltip.trtr.shaking_table': ('500 W，接在凸轮轴侧面：97% / 3%；潜行空手右键调密度分界，可分开方铅矿与闪锌矿',
                                '500 W, beside a camshaft: 97% / 3%; sneak-use with an empty hand to move the density cut and part galena from sphalerite'),
 'tooltip.trtr.flotation_cell': ('800 W，要药剂，只收细粒：硫化矿物留 92%，其余留 6%',
                                 '800 W, needs reagent, fine grain only: keeps 92% of the sulfides and 6% of the rest'),
 'tooltip.trtr.magnetic_separator': ('通电（暂以红石信号代替）：磁性矿物留 95%，其余留 5%',
                                     'When energised (a redstone signal for now): keeps 95% of the magnetic minerals and 5% of the rest'),
 'tooltip.trtr.roast_heap': ('放木柴和矿，露天点火：硫化矿自己烧，脱硫约 85%，放出大量二氧化硫',
                             'Stack firewood and ore, light it in the open: sulfide ore burns on its own sulfur, about 85% roasted, with clouds of sulfur dioxide'),
 'message.trtr.sorting_already': ('这块矿已经选过了', 'This chunk has been picked over already'),
 'message.trtr.sorting_needs_chunk': ('碎了就看不清了：只有整块矿能手选', 'Too small to tell apart: only whole chunks can be picked by hand'),
 'message.trtr.mortar_needs_crushed': ('整块矿要先敲碎', 'Crush the chunk first'),
 'message.trtr.mortar_fine_already': ('已经是细粒了', 'It is fine already'),
 'message.trtr.pan_nothing': ('盘底什么也没留下', 'Nothing stayed in the pan'),
 'message.trtr.shaking_table_cut': ('密度分界 %s', 'Density cut %s'),
 'message.trtr.dressing_needs_water': ('没有水：挨着水，或在旁边放一只装水的桶、槽', 'No water: stand it beside water, or put a vessel of water next to it'),
 'message.trtr.flotation_reagent': ('药剂够 %s 份矿', 'Reagent for %s portions'),
 'message.trtr.flotation_no_reagent': ('没有药剂', 'No reagent'),
 'message.trtr.sluice_cleaned': ('从横档里清出 %s 份精矿', 'Cleaned %s portions of concentrate out of the riffles'),
 'message.trtr.sluice_running': ('流水冲着 %s 节槽，槽头还有 %s 份料', 'Water runs down %s lengths of trough; %s portions wait at the head'),
 'message.trtr.sluice_dry': ('槽头没有流水，或槽尾堵住了（%s 节，待洗 %s 份）',
                             'No flowing water at the head, or the foot is blocked (%s lengths, %s portions waiting)'),
 'message.trtr.magnet_on': ('电磁铁通着电', 'The magnet is energised'),
 'message.trtr.magnet_off': ('电磁铁没有电（可用红石信号代替）', 'The magnet has no current (a redstone signal will do)'),
 'message.trtr.roast_heap_burning': ('垛正烧着', 'The heap is burning'),
 'message.trtr.roast_heap_empty': ('垛里还没有矿', 'There is no ore in the heap'),
 'message.trtr.roast_heap_needs_firewood': ('木柴不够：每 4 份矿要 1 份', 'Not enough firewood: one for every 4 portions of ore'),
 'message.trtr.roast_heap_needs_sky': ('堆烧要露天', 'A roast heap must stand under the open sky'),
 'message.trtr.roast_heap_time': ('还要烧 %s 秒', '%s seconds left to burn'),
 'message.trtr.roast_heap_status': ('垛里有 %s 份木柴，还没有矿', 'The heap holds %s firewood and no ore yet'),
}
lang({**t, **SUBSTANCES}, keep_existing=SUBSTANCES)
print('Dressing data generated.')

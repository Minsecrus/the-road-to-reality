"""Rebuild the M0 recipes, vanilla-texture models, worldgen and recipe-book entries."""
import json
from pathlib import Path

from model_kit.fire import Model, facing_states

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'


def write(path, value):
    target = ROOT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def item(name):
    return {'item': name if ':' in name else 'trtr:' + name}


def recipe(name, pattern, key, output=None, components=None):
    result = {'id': output or 'trtr:' + name, 'count': 1}
    if components:
        result['components'] = components
    write(f'data/trtr/recipe/{name}.json', {
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
        'key': key, 'result': result})


blade, rope, stick = item('flint_blade'), item('rope'), item('minecraft:stick')
recipe('flint_axe', ['BB', 'RS'], {'B': blade, 'R': rope, 'S': stick})
recipe('flint_hoe', ['BS', 'RS'], {'B': blade, 'R': rope, 'S': stick})
recipe('flint_knife', ['B ', 'RS'], {'B': blade, 'R': rope, 'S': stick})
recipe('flint_shovel', ['BR', ' S'], {'B': blade, 'R': rope, 'S': stick})
recipe('crude_stone_pickaxe', ['CC', 'RS'], {'C': item('loose_stone'), 'R': rope, 'S': stick})
recipe('grass_bundle', ['FF'], {'F': item('plant_fiber')})  # three twist into cord, four fill the grid for a satchel
recipe('fire_drill', ['SR', 'S '], {'R': rope, 'S': stick})
recipe('drying_rack', ['SS', 'RR'], {'R': rope, 'S': stick})
recipe('campfire', ['LG', 'LL'], {'L': {'tag': 'minecraft:logs_that_burn'}, 'G': item('grass_bundle')},
       'minecraft:campfire', {'minecraft:block_state': {'lit': 'false'}})
write('data/trtr/recipe/rope.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc',
      'ingredients': [item('plant_fiber')] * 3, 'result': {'id': 'trtr:rope', 'count': 1}})

# Change natural animal loot, never death inventories or leather carried by pack animals.
write('data/neoforge/loot_modifiers/global_loot_modifiers.json', {
    'replace': False, 'entries': ['trtr:raw_hides']})
write('data/trtr/loot_modifiers/raw_hides.json', {'type': 'trtr:raw_hides', 'conditions': [{
    'condition': 'minecraft:any_of', 'terms': [
        {'condition': 'neoforge:loot_table_id', 'loot_table_id': 'minecraft:entities/' + animal}
        for animal in ['cow', 'donkey', 'hoglin', 'horse', 'llama', 'mooshroom', 'mule', 'trader_llama']]}]})

for name in ['flint_blade', 'rope', 'hide', 'scraped_hide', 'grass_bundle', 'fire_drill']:
    parent = 'minecraft:item/handheld' if name == 'fire_drill' else 'minecraft:item/generated'
    write(f'assets/trtr/models/item/{name}.json', {'parent': parent, 'textures': {'layer0': f'trtr:item/{name}'}})
write('assets/trtr/models/block/soft_rock.json',
      {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/soft_rock'}})
write('assets/trtr/blockstates/soft_rock.json', {'variants': {'': {'model': 'trtr:block/soft_rock'}}})
for block in ['soft_rock', 'drying_rack']:
    write(f'assets/trtr/models/item/{block}.json', {'parent': f'trtr:block/{block}'})


def drying_rack(hide=None):
    """Two poles stuck in the ground, two cross poles lashed to them, and the hide laced into the frame."""
    rack = Model('fire/pole', render='cutout')
    for x in (1, 13):
        rack.box(x, 0, 7, x + 2, 16, 9, 'fire/pole', u='trim:oak', d='trim:oak')
    for y in (1, 13):
        rack.box(0, y, 6.5, 16, y + 1.5, 8, 'trim:dark_oak', n=('fire/pole', [0, 0, 1.5, 16], 90), s=('fire/pole', [5, 0, 6.5, 16], 90),
                 u=('fire/pole', [0, 0, 1.5, 16], 90), d=('fire/pole', [3, 0, 4.5, 16], 90))
        for x in (1, 13):
            rack.box(x - 0.25, y - 0.5, 6.25, x + 2.25, y + 2, 9.25, 'trim:rope')
    if hide in ('green', 'pale', 'firewood'):  # four split billets leaning in front of the frame, the split face out
        end = {'green': 'green_firewood_stack_end', 'pale': 'green_firewood_stack_end_half', 'firewood': 'firewood_stack_end'}[hide]
        face = {'green': 'trim:dark_oak', 'pale': ('green_firewood_stack_side', [0, 11, 12, 15], 90), 'firewood': ('firewood_stack_side', [0, 11, 12, 15], 90)}[hide]
        for n, x in enumerate((3, 5.5, 8, 10.5)):
            rack.box(x, 1, 4.5 + n % 2 * 0.25, x + 2.25, 13 - n % 3, 6.5, 'trim:dark_oak', n=face, s=face, u=(end, [1, 1, 4, 4]), d=(end, [1, 1, 4, 4]))
    elif hide in ('bricks4_wet', 'bricks4_half', 'bricks4_dry', 'bricks6_wet', 'bricks6_half', 'bricks6_dry'):
        # Unfired bricks laid neatly across two drying ledges on the rack (4 or 6 per board).
        six = hide.startswith('bricks6')
        tex = 'minecraft:block/mud' if hide.endswith('_wet') else 'minecraft:block/clay' if hide.endswith('_half') else 'minecraft:block/packed_mud'
        for y in (3.5, 8.5):
            rack.box(2.5, y - 0.8, 5.5, 13.5, y, 10.5, 'trim:oak')
            xs = (3.0, 6.5, 10.0) if six else (3.5, 8.5)
            w = 2.8 if six else 4.0
            for x in xs:
                rack.box(x, y, 6.0, x + w, y + 2.2, 10.0, tex)
    elif hide:
        rack.box(2.5, 2, 7.5, 13.5, 13.5, 7.5, f'fire/hide_{hide}', only='ns', n=(f'fire/hide_{hide}', [0, 0, 16, 16]),
                 s=(f'fire/hide_{hide}', [16, 0, 0, 16]))
    return rack


for suffix, hide in {'': None, '_wet': 'wet', '_half': 'half', '_dry': 'dry'}.items():
    drying_rack(hide).write('drying_rack' + suffix)
for suffix, wood in {'_wood_wet': 'green', '_wood_half': 'pale', '_wood_dry': 'firewood'}.items():
    drying_rack(wood).write('drying_rack' + suffix)
for bricks, tag_name in ((1, 'bricks4'), (2, 'bricks6')):
    for stage_suffix in ('wet', 'half', 'dry'):
        drying_rack(f'{tag_name}_{stage_suffix}').write(f'drying_rack_{tag_name}_{stage_suffix}')
rack_states = {}
for stage in range(4):
    for wood in ('false', 'true'):
        for bricks in (0, 1, 2):
            if stage == 0:
                model = 'drying_rack'
            elif bricks > 0:
                model = f"drying_rack_bricks{4 if bricks == 1 else 6}_{['', 'wet', 'half', 'dry'][stage]}"
            elif wood == 'true':
                model = 'drying_rack' + ['', '_wood_wet', '_wood_half', '_wood_dry'][stage]
            else:
                model = 'drying_rack' + ['', '_wet', '_half', '_dry'][stage]
            rack_states[f'stage={stage},wood={wood},bricks={bricks}'] = model
facing_states('drying_rack', rack_states)


def pool(name, conditions=None, count=1):
    entry = {'type': 'minecraft:item', 'name': name}
    if count != 1:
        entry['functions'] = [{'function': 'minecraft:set_count', 'count': count}]
    result = {'rolls': 1, 'entries': [entry]}
    if conditions:
        result['conditions'] = conditions
    return result


write('data/trtr/loot_table/blocks/soft_rock.json', {'type': 'minecraft:block', 'pools': [
    pool('trtr:loose_stone', count=2),
    pool('trtr:flint_shard', [{'condition': 'minecraft:random_chance', 'chance': 0.25}])]})
rack_pools = [pool('trtr:drying_rack')]
for stage in [1, 2, 3]:
    rack_pools.append(pool('minecraft:leather' if stage == 3 else 'trtr:scraped_hide', [{
        'condition': 'minecraft:block_state_property', 'block': 'trtr:drying_rack',
        'properties': {'stage': str(stage), 'wood': 'false', 'bricks': '0'}}]))
    rack_pools.append(pool('trtr:firewood' if stage == 3 else 'trtr:green_firewood', [{
        'condition': 'minecraft:block_state_property', 'block': 'trtr:drying_rack',
        'properties': {'stage': str(stage), 'wood': 'true', 'bricks': '0'}}], count=4))
write('data/trtr/loot_table/blocks/drying_rack.json', {'type': 'minecraft:block', 'pools': rack_pools})
write('data/minecraft/tags/block/mineable/pickaxe.json', {'replace': False, 'values': ['trtr:soft_rock']})
write('data/minecraft/tags/block/mineable/axe.json', {'replace': False, 'values': ['trtr:drying_rack']})
write('data/trtr/worldgen/configured_feature/soft_rock.json', {'type': 'minecraft:ore', 'config': {
    'size': 24, 'discard_chance_on_air_exposure': 0.0, 'targets': [{
        'target': {'predicate_type': 'minecraft:tag_match', 'tag': 'minecraft:base_stone_overworld'},
        'state': {'Name': 'trtr:soft_rock'}}]}})
write('data/trtr/worldgen/placed_feature/soft_rock.json', {'feature': 'trtr:soft_rock', 'placement': [
    {'type': 'minecraft:count', 'count': 8}, {'type': 'minecraft:in_square'},
    {'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform',
     'min_inclusive': {'absolute': 48}, 'max_inclusive': {'absolute': 128}}}, {'type': 'minecraft:biome'}]})
write('data/trtr/neoforge/biome_modifier/add_soft_rock.json', {'type': 'neoforge:add_features',
    'biomes': '#minecraft:is_overworld', 'features': 'trtr:soft_rock', 'step': 'underground_ores'})
write('data/trtr/worldgen/configured_feature/loose_stone_patch.json', {
    'type': 'minecraft:random_patch', 'config': {'tries': 16, 'xz_spread': 5, 'y_spread': 0, 'feature': {
        'feature': {'type': 'minecraft:simple_block', 'config': {'to_place': {
            'type': 'minecraft:simple_state_provider', 'state': {'Name': 'trtr:loose_stone'}}}},
        'placement': [{'type': 'minecraft:heightmap', 'heightmap': 'MOTION_BLOCKING_NO_LEAVES'}, {
            'type': 'minecraft:block_predicate_filter', 'predicate': {'type': 'minecraft:all_of', 'predicates': [
                {'type': 'minecraft:matching_blocks', 'blocks': ['minecraft:air']},
                {'type': 'minecraft:would_survive', 'state': {'Name': 'trtr:loose_stone'}}]}}]}}})

unlock_items = {'rope': 'plant_fiber', 'grass_bundle': 'plant_fiber', 'fire_drill': 'rope',
                'drying_rack': 'scraped_hide', 'campfire': 'grass_bundle', 'crude_stone_pickaxe': 'loose_stone'}
for name in ['flint_axe', 'flint_hoe', 'flint_knife', 'flint_shovel']:
    unlock_items[name] = 'flint_blade'
for name, ingredient in unlock_items.items():
    write(f'data/trtr/advancement/recipes/{name}.json', {'parent': 'minecraft:recipes/root',
        'criteria': {'has_material': {'trigger': 'minecraft:inventory_changed', 'conditions': {
            'items': [{'items': 'trtr:' + ingredient}]}}}, 'requirements': [['has_material']],
        'rewards': {'recipes': ['trtr:' + name]}})

translations = {
 'item.trtr.flint_blade': ('燧石刃', 'Knapped Flint Blade'), 'item.trtr.rope': ('植物绳', 'Fiber Cord'),
 'item.trtr.hide': ('兽皮', 'Raw Hide'), 'item.trtr.scraped_hide': ('刮制皮', 'Scraped Hide'),
 'item.trtr.grass_bundle': ('干草束', 'Tinder Bundle'), 'item.trtr.fire_drill': ('钻木取火器', 'Fire Drill'),
 'block.trtr.soft_rock': ('风化软岩', 'Weathered Rock'), 'block.trtr.drying_rack': ('晾架', 'Drying Rack'),
 'menu.trtr.knapping': ('燧石打制', 'Flint Knapping'),
 'message.trtr.fire_needs_dry_campfire': ('需要未点燃且不淋雨、不浸水的篝火', 'Find an unlit campfire sheltered from rain and water'),
 'message.trtr.fire_needs_tinder': ('另一只手需要拿着干草束', 'Hold a tinder bundle in your other hand'),
 'message.trtr.fire_progress': ('钻木取火：%s%%', 'Starting fire: %s%%'),
 'message.trtr.fire_lit': ('篝火点燃了！木棍可在火上引燃为火把。', 'Fire lit! Use a stick on the fire to make a torch.'),
 'tooltip.trtr.flint': ('右键放到皮垫上，照着轮廓一片片敲成刃、箭镞这些石器', 'Use to lay it on the pad and knap it to a blade, an arrowhead or another stone tool'),
 'tooltip.trtr.fiber': ('两份扎干草束，三份拧植物绳，四份编挎包。成熟小麦也产纤维。', 'Craft 2 into tinder, 3 into cord, 4 into a satchel. Mature wheat also yields fiber.'),
 'tooltip.trtr.knife': ('右键原木刮木棍；刮净刮皮桩上的兽皮，也可以另一只手持兽皮，右键刮', 'Use on an unstripped log for sticks; scrapes the hide on a scraping beam, or one held in the other hand'),
 'tooltip.trtr.fire_drill': ('另一只手拿干草束，对准未点燃的篝火，按住右键四秒', 'Hold tinder in the other hand; aim at an unlit campfire and hold Use for 4 seconds'),
 'tooltip.trtr.hide': ('搭在刮皮桩上用刮刀刮净；也可以另一只手持燧石刮刀，右键刮制', 'Lay it over a scraping beam and scrape it clean, or use a flint knife in the other hand'),
 'tooltip.trtr.drying': ('将刮制皮挂上晾皮架，避雨晾干三十秒后取下', 'Hang scraped hide on a rack; keep it out of rain for 30 seconds, then collect')}
for index, locale in enumerate(['zh_cn', 'en_us']):
    path = f'assets/trtr/lang/{locale}.json'
    content = json.loads((ROOT / path).read_text(encoding='utf-8'))
    content.update({key: values[index] for key, values in translations.items()})
    write(path, content)

# One usage line each (shown by integration.UsageTooltips): mining.RockHardness (flint 6.5, crude stone 5) and
# HardnessModel (a tool softer than the rock is slow and wears fast), the M0 loot tables.
_more = {
 'tooltip.trtr.flint_blade': ('配植物绳和木棍组装燧石工具', 'With cord and a stick it makes flint tools'),
 'tooltip.trtr.rope': ('组装工具、做绳索的材料', 'Binds tools together'),
 'tooltip.trtr.grass_bundle': ('钻木取火的火绒：拿在另一只手', 'Tinder for the fire drill: hold it in the other hand'),
 'tooltip.trtr.crude_stone_pickaxe': ('硬度 5：软岩和孔雀石挖得动；比它硬的石头挖得极慢、崩刃快', 'Hardness 5: cuts soft rock and malachite; harder stone is very slow and chips it'),
 'tooltip.trtr.flint_axe': ('燧石硬度 6.5，潜行右键去皮原木可劈出四份木柴', 'Flint, hardness 6.5. Sneak and right-click a stripped log to split it into four pieces of firewood.'),
 'tooltip.trtr.soft_rock': ('徒手也挖得动：掉散石，四次里约有一次掉燧石片', 'Soft enough by hand: drops loose stones, and a flint shard about one time in four'),
 'tooltip.trtr.loose_stone': ('粗石器和石灶的石料；要放在实心方块上', 'Stone for crude tools and hearths; it must rest on a solid block'),
}
for index, locale in enumerate(['zh_cn', 'en_us']):
    path = f'assets/trtr/lang/{locale}.json'
    content = json.loads((ROOT / path).read_text(encoding='utf-8'))
    content.update({key: values[index] for key, values in _more.items()})
    write(path, content)
print('M0 data generated.')

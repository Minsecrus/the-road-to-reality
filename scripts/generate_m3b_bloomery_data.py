"""M3b bloomery (docs/013 块炼铁): recipes, models, loot, tags, bog iron worldgen, translations."""
from trtr_gen import (FACING_ROTATION, block_item_model, block_loot, drops_self, item_model, lang, pool, shaped,
                      shapeless, state_is, tag, unlock, write)

# ---- recipes (all fit the 2x2 inventory grid)
shaped('bloomery_tap_hole', ['BB', 'BS'], {'B': 'minecraft:brick', 'S': 'minecraft:stick'})
shaped('bloomery_tuyere', ['BB', 'BF'], {'B': 'minecraft:brick', 'F': 'fireclay_ball'})
shaped('bloomery_door', ['BB', 'BM'], {'B': 'minecraft:brick', 'M': 'lime_mortar'})
shapeless('lime_flux', ['quicklime'], count=16)
for recipe, ingredient in {'bloomery_tap_hole': 'lime_mortar', 'bloomery_tuyere': 'lime_mortar',
                           'bloomery_door': 'lime_mortar', 'lime_flux': 'quicklime'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['bog_iron_nodule', 'roasted_iron_ore', 'pig_iron', 'lime_flux']:
    item_model(name)

# ---- block models and states
SIDE = {'top': 'trtr:block/bloomery_top', 'side': 'trtr:block/bloomery_side'}


def oriented(name, variants):
    """variants: state suffix -> (model name, front texture)."""
    states = {}
    for suffix, (model, front) in variants.items():
        write(f'assets/trtr/models/block/{model}.json', {'parent': 'minecraft:block/orientable',
                                                           'textures': {**SIDE, 'front': f'trtr:block/{front}'}})
        for facing, rotation in FACING_ROTATION.items():
            variant = {'model': f'trtr:block/{model}'}
            if rotation:
                variant['y'] = rotation
            states[f'facing={facing}{suffix}'] = variant
    write(f'assets/trtr/blockstates/{name}.json', {'variants': states})
    block_item_model(name)


oriented('bloomery_tap_hole', {',lit=false': ('bloomery_tap_hole', 'bloomery_tap_hole_front'),
                               ',lit=true': ('bloomery_tap_hole_lit', 'bloomery_tap_hole_front_lit')})
oriented('bloomery_tuyere', {'': ('bloomery_tuyere', 'bloomery_tuyere_front')})
oriented('bloomery_door', {',open=false': ('bloomery_door', 'bloomery_door_front'),
                           ',open=true': ('bloomery_door_open', 'bloomery_door_front_open')})
for model in ['bog_iron_crust', 'bog_iron_crust_depleted']:
    write(f'assets/trtr/models/block/{model}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{model}'}})
write('assets/trtr/blockstates/bog_iron_crust.json', {'variants': {
    'rich=true': {'model': 'trtr:block/bog_iron_crust'}, 'rich=false': {'model': 'trtr:block/bog_iron_crust_depleted'}}})
block_item_model('bog_iron_crust')

# ---- loot
for name in ['bloomery_tap_hole', 'bloomery_tuyere', 'bloomery_door']:
    drops_self(name)
# Digging the crust yields the ore and leaves the bed; digging the bare bed gives mud.
block_loot('bog_iron_crust', [pool('bog_iron_nodule', [state_is('bog_iron_crust', rich=True)], count=2),
                              pool('minecraft:mud', [state_is('bog_iron_crust', rich=False)])])

# ---- tags
# Tuyeres and the door sit in the wall of the hearth: they stop the flood fill and count as openings (docs/025).
tag('block', 'furnace_opening', ['trtr:bloomery_tuyere', 'trtr:bloomery_door'])
tag('block', 'mineable/pickaxe', ['trtr:bloomery_tap_hole', 'trtr:bloomery_tuyere', 'trtr:bloomery_door'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:bog_iron_crust'], 'minecraft')

# ---- worldgen: bog iron crusts on the bed of shallow swamp water, like vanilla clay disks
write('data/trtr/worldgen/configured_feature/bog_iron_crust.json', {'type': 'minecraft:disk', 'config': {
    'half_height': 1, 'radius': {'type': 'minecraft:uniform', 'min_inclusive': 1, 'max_inclusive': 3},
    'state_provider': {'fallback': {'type': 'minecraft:simple_state_provider', 'state': {
        'Name': 'trtr:bog_iron_crust', 'Properties': {'rich': 'true'}}}, 'rules': []},
    'target': {'type': 'minecraft:matching_blocks',
               'blocks': ['minecraft:dirt', 'minecraft:mud', 'minecraft:clay', 'minecraft:gravel', 'minecraft:sand']}}})
write('data/trtr/worldgen/placed_feature/bog_iron_crust.json', {'feature': 'trtr:bog_iron_crust', 'placement': [
    {'type': 'minecraft:in_square'}, {'type': 'minecraft:heightmap', 'heightmap': 'OCEAN_FLOOR_WG'},
    {'type': 'minecraft:block_predicate_filter',
     'predicate': {'type': 'minecraft:matching_fluids', 'fluids': 'minecraft:water'}},
    {'type': 'minecraft:biome'}]})
write('data/trtr/neoforge/biome_modifier/add_bog_iron.json', {'type': 'neoforge:add_features',
      'biomes': '#c:is_swamp', 'step': 'underground_ores', 'features': 'trtr:bog_iron_crust'})

# ---- translations
t = {
 'block.trtr.bloomery_tap_hole': ('出渣口', 'Bloomery Tap Hole'),
 'block.trtr.bloomery_tuyere': ('风口砖', 'Bloomery Tuyere'),
 'block.trtr.bloomery_door': ('炉门砖', 'Bloomery Door Brick'),
 'block.trtr.bog_iron_crust': ('沼铁矿壳', 'Bog Iron Crust'),
 'item.trtr.bog_iron_nodule': ('沼铁矿', 'Bog Iron Ore'),
 'item.trtr.roasted_iron_ore': ('焙烧铁矿', 'Roasted Iron Ore'),
 'item.trtr.pig_iron': ('生铁块', 'Pig Iron'),
 'item.trtr.lime_flux': ('熔剂石灰', 'Lime Flux'),
 'message.trtr.bloomery.status': ('火色：%s · 料层 %s/%s · 渣面 %s%% · %s', 'Fire: %s · Burden %s/%s · Slag %s%% · %s'),
 'message.trtr.bloomery.state.choked': ('渣淹了风口，快放渣', 'slag has reached the tuyere: tap it'),
 'message.trtr.bloomery.state.door_open': ('炉门开着，鼓风无效', 'the door is open: no blast'),
 'message.trtr.bloomery.state.blast': ('%s 只风箱在鼓风', '%s bellows blowing'),
 'message.trtr.bloomery.state.done': ('料走完了，拆炉门取铁坯', 'burden spent: open the door for the bloom'),
 'message.trtr.bloomery.no_furnace': ('旁边没有带出渣口的炉缸', 'No hearth with a tap hole next to this'),
 'message.trtr.bloomery.not_at_bottom': ('出渣口要砌在竖井最底一格', 'The tap hole must sit at the very foot of the shaft'),
 'message.trtr.bloomery.too_large': ('竖炉内膛须 1×1，高不超过 %s 格', 'The shaft must be 1x1 inside and at most %s high'),
 'message.trtr.bloomery.tap_empty': ('炉缸里没有渣', 'No slag in the hearth'),
 'message.trtr.bloomery.tap_frozen': ('渣凝住了，捅不开', 'The slag has frozen: it will not run'),
 'message.trtr.bloomery.tapped': ('放出渣 %s 块、生铁 %s 块', 'Tapped %s slag, %s pig iron'),
 'message.trtr.bloomery.no_bloom': ('炉缸里没有铁坯', 'No bloom in the hearth'),
 'message.trtr.bloomery.door_closed': ('先拆开炉门', 'Open the door brick first'),
 'message.trtr.bloomery.bloom_hot': ('铁坯还烫，用空火钳夹', 'The bloom is hot: use empty tongs'),
 'message.trtr.bloomery.raked': ('炉里的东西都扒出来了', 'Raked the furnace out'),
 'message.trtr.bloomery.outcome.none': ('空的', 'Nothing'),
 'message.trtr.bloomery.outcome.cold': ('冷炉结瘤：一坨夹渣 %s%% 的生料', 'Cold run: a scaffold, %s%% slag'),
 'message.trtr.bloomery.outcome.wrought': ('熟铁坯，夹渣 %s%%', 'Wrought iron bloom, %s%% slag'),
 'message.trtr.bloomery.outcome.steely': ('钢质坯，夹渣 %s%%', 'Steely bloom, %s%% slag'),
 'message.trtr.bloomery.outcome.cast_iron': ('铁多半化成生铁流走了，剩下的坯夹渣 %s%%', 'Most of the iron ran out as cast iron; the rest is a bloom, %s%% slag'),
 'tooltip.trtr.bloomery_tap_hole': ('砌在竖炉最底一格的壁上，孔朝外。右键投料，火把点火，木棍捅开放渣', 'Build into the wall at the foot of the shaft, hole outward. Use to charge, torch to light, poke with a stick to tap slag'),
 'tooltip.trtr.bloomery_tuyere': ('砌在炉缸另一侧，风箱对着它；多砌一个多一只风箱', 'Build into another side of the hearth and point bellows at it; each extra tuyere takes another bellows'),
 'tooltip.trtr.bloomery_door': ('砌在炉缸壁上。空手拆开，火钳夹出铁坯；拆开后拿木棍是扒炉', 'Build into the hearth wall. Open with an empty hand, lift the bloom out with tongs; a stick on the open door rakes the furnace out'),
 'tooltip.trtr.bog_iron_crust': ('沼泽浅水下的铁矿壳；挖走后在水下慢慢长回来', 'An iron crust under shallow swamp water; it grows back under water'),
 'tooltip.trtr.bog_iron_nodule': ('含磷：炼出的铁在寒冷处发脆。入窑焙烧后再进炉', 'Phosphoric: the iron is brittle in the cold. Roast it in a kiln first'),
 'tooltip.trtr.roasted_iron_ore': ('与木炭一层隔一层投进竖炉', 'Charge into a bloomery, layer by layer with charcoal'),
 'tooltip.trtr.pig_iron': ('含碳太高，锻不动；可以回炉', 'Too much carbon to forge; can be charged again'),
 'tooltip.trtr.lime_flux': ('随矿石投进竖炉，把渣里的铁换出来', 'Charge with the ore: it frees iron from the slag'),
 'tooltip.trtr.iron_ore.raw': ('铁矿，含铁 %s mol，未焙烧', 'Iron ore, %s mol Fe, unroasted'),
 'tooltip.trtr.iron_ore.roasted': ('铁矿，含铁 %s mol，已焙烧', 'Iron ore, %s mol Fe, roasted'),
 'substance.trtr.wustite': ('方铁矿', 'Wustite'), 'substance.trtr.goethite': ('针铁矿', 'Goethite'),
 'substance.trtr.siderite': ('菱铁矿', 'Siderite'), 'substance.trtr.cementite': ('渗碳体', 'Cementite'),
 'substance.trtr.phosphorus': ('磷', 'Phosphorus'),
 'substance.trtr.phosphorus_pentoxide': ('五氧化二磷', 'Phosphorus pentoxide'),
 'substance.trtr.tricalcium_phosphate': ('磷酸钙', 'Calcium phosphate'),
}
lang(t)
print('M3b bloomery data generated.')

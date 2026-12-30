"""M3b bloomery (docs/013 块炼铁): recipes, models, loot, tags, translations. Iron ores come from the geology module."""
from model_kit.fire import Model, Solid, facing_states, masonry
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

# ---- recipes (all fit the 2x2 inventory grid)
shaped('bloomery_tap_hole', ['BB', 'BS'], {'B': 'minecraft:brick', 'S': 'minecraft:stick'})
shaped('bloomery_tuyere', ['BB', 'BF'], {'B': 'minecraft:brick', 'F': 'fireclay_ball'})
shaped('bloomery_door', ['BB', 'BM'], {'B': 'minecraft:brick', 'M': 'lime_mortar'})
shapeless('lime_flux', ['quicklime'], count=16)
# One whole lump of iron ore alone in the grid breaks into furnace-sized pieces (IronOreBreakingRecipe).
write('data/trtr/recipe/iron_ore_breaking.json', {'type': 'trtr:iron_ore_breaking', 'category': 'misc'})
for recipe, ingredient in {'bloomery_tap_hole': 'lime_mortar', 'bloomery_tuyere': 'lime_mortar',
                           'bloomery_door': 'lime_mortar', 'lime_flux': 'quicklime'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['roasted_iron_ore', 'pig_iron', 'lime_flux']:
    item_model(name)

# ---- block models and states. All three are wall blocks: flush with the brickwork around them, with real holes.
SIDE, TOP = 'bloomery_side', 'bloomery_top'
ARCH = {(7, 7): (5, 10), (8, 13): (4, 11)}


def tap_hole(lit):
    """An arch at the foot of the wall; cold it is stopped with slag and clay, lit it glows from inside."""
    brick = masonry('bloomery_tap_hole_front' + ('_lit' if lit else ''), SIDE, TOP, 'fire/hot_brick' if lit else 'fire/soot_brick',
                    floor='fire/embers' if lit else None)
    wall = Solid(**brick).fill(0, 0, 0, 16, 16, 16, 'wall').mouth(ARCH, 4 if lit else 2, 'fire' if lit else 'back', 'lining')
    return Model(SIDE).add(wall)


def tuyere():
    """A fired clay pipe let through the wall, its collar standing a little proud of the brick."""
    wall = Solid(**masonry('bloomery_tuyere_front', SIDE, TOP, 'fire/soot_brick')).fill(0, 0, 0, 16, 16, 16, 'wall')
    wall.mouth({(7, 10): (6, 9)}, 7, 'back', 'lining')
    return Model(SIDE).add(wall).tube('z', 8, 7.5, 4.5, 1.75, -1, 1, 'fire/clay_pipe', ends='a')


def door(is_open):
    """A loose slab in its frame; open, the slab is gone and the hearth gapes."""
    brick = masonry('bloomery_door_front' + ('_open' if is_open else ''), SIDE, TOP, 'fire/soot_brick')
    wall = Solid(**brick).fill(0, 0, 0, 16, 16, 16, 'wall')
    if is_open:
        return Model(SIDE).add(wall.mouth({(3, 11): (3, 12)}, 7, 'back', 'lining'))
    wall.mouth({(3, 12): (4, 13)}, 2, 'back', 'lining').fill(3, 5, 1, 11, 12, 2, 'wall')  # a groove all round the slab
    return Model(SIDE).add(wall).box(6, 7, 0, 8, 9, 1, 'trim:wrought', hide='s')


for lit in [False, True]:
    tap_hole(lit).write('bloomery_tap_hole' + ('_lit' if lit else ''))
    door(lit).write('bloomery_door' + ('_open' if lit else ''))
tuyere().write('bloomery_tuyere')
facing_states('bloomery_tap_hole', {'lit=false': 'bloomery_tap_hole', 'lit=true': 'bloomery_tap_hole_lit'})
facing_states('bloomery_tuyere', {'': 'bloomery_tuyere'})
facing_states('bloomery_door', {'open=false': 'bloomery_door', 'open=true': 'bloomery_door_open'})
for name in ['bloomery_tap_hole', 'bloomery_tuyere', 'bloomery_door']:
    block_item_model(name)

# ---- loot
for name in ['bloomery_tap_hole', 'bloomery_tuyere', 'bloomery_door']:
    drops_self(name)

# ---- tags
# Tuyeres and the door sit in the wall of the hearth: they stop the flood fill and count as openings (docs/025).
tag('block', 'furnace_opening', ['trtr:bloomery_tuyere', 'trtr:bloomery_door'])
tag('block', 'mineable/pickaxe', ['trtr:bloomery_tap_hole', 'trtr:bloomery_tuyere', 'trtr:bloomery_door'], 'minecraft')

# ---- translations
t = {
 'block.trtr.bloomery_tap_hole': ('块炼炉出渣口', 'Bloomery Tap Hole'),
 'block.trtr.bloomery_tuyere': ('风口砖', 'Bloomery Tuyere'),
 'block.trtr.bloomery_door': ('炉门砖', 'Bloomery Door Brick'),
 'item.trtr.roasted_iron_ore': ('焙烧铁矿', 'Roasted Iron Ore'),
 'item.trtr.pig_iron': ('生铁块', 'Pig Iron'),
 'item.trtr.lime_flux': ('熔剂石灰', 'Lime Flux'),
 'message.trtr.bloomery.status': ('火色：%s · 料层 %s/%s · 渣面 %s%% · %s', 'Fire: %s · Burden %s/%s · Slag %s%% · %s'),
 'message.trtr.bloomery.state.preheating': ('炉子还没热透（%s/%s 秒）：这时鼓风，头几层料会结瘤', 'not hot through yet (%s/%s s): blast now and the first layers freeze'),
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
 'message.trtr.bloomery.lump_too_big': ('整块矿石太大：先放进合成格敲成小块', 'A whole lump is too big: break it up in the crafting grid first'),
 'message.trtr.bloomery.raked': ('炉里的东西都扒出来了', 'Raked the furnace out'),
 'message.trtr.bloomery.outcome.none': ('空的', 'Nothing'),
 'message.trtr.bloomery.outcome.cold': ('冷炉结瘤：一坨夹渣 %s%% 的生料', 'Cold run: a scaffold, %s%% slag'),
 'message.trtr.bloomery.outcome.wrought': ('熟铁坯，夹渣 %s%%', 'Wrought iron bloom, %s%% slag'),
 'message.trtr.bloomery.outcome.steely': ('钢质坯，夹渣 %s%%', 'Steely bloom, %s%% slag'),
 'message.trtr.bloomery.outcome.cast_iron': ('铁多半化成生铁流走了，剩下的坯夹渣 %s%%', 'Most of the iron ran out as cast iron; the rest is a bloom, %s%% slag'),
 'tooltip.trtr.bloomery_tap_hole': ('砌在竖炉最底一格的壁上，孔朝外。右键投料，火把点火，木棍捅开放渣', 'Build into the wall at the foot of the shaft, hole outward. Use to charge, torch to light, poke with a stick to tap slag'),
 'tooltip.trtr.bloomery_tuyere': ('砌在炉缸另一侧，风箱对着它；多砌一个多一只风箱', 'Build into another side of the hearth and point bellows at it; each extra tuyere takes another bellows'),
 'tooltip.trtr.bloomery_door': ('砌在炉缸壁上。空手拆开，火钳夹出铁坯；拆开后拿木棍是扒炉', 'Build into the hearth wall. Open with an empty hand, lift the bloom out with tongs; a stick on the open door rakes the furnace out'),
 'tooltip.trtr.roasted_iron_ore': ('与木炭一层隔一层投进竖炉', 'Charge into a bloomery, layer by layer with charcoal'),
 'tooltip.trtr.pig_iron': ('含碳太高，锻不动；可以回炉', 'Too much carbon to forge; can be charged again'),
 'tooltip.trtr.lime_flux': ('随矿石投进竖炉，把渣里的铁换出来', 'Charge with the ore: it frees iron from the slag'),
 'tooltip.trtr.iron_ore.raw': ('铁矿，含铁 %s mol，未焙烧', 'Iron ore, %s mol Fe, unroasted'),
 'tooltip.trtr.iron_ore.roasted': ('铁矿，含铁 %s mol，已焙烧', 'Iron ore, %s mol Fe, roasted'),
 'tooltip.trtr.iron_ore.lump': ('整块：单独放进合成格敲成 %s 小块再进竖炉', 'A whole lump: alone in the crafting grid it breaks into %s pieces for the bloomery'),
 'substance.trtr.wustite': ('方铁矿', 'Wustite'), 'substance.trtr.cementite': ('渗碳体', 'Cementite'),
 'substance.trtr.phosphorus_pentoxide': ('五氧化二磷', 'Phosphorus pentoxide'),
}
lang(t)
# ---- coloured by composition (docs/033): one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['roasted_iron_ore', 'pig_iron']:
    tinted_item_model(name)

print('M3b bloomery data generated.')

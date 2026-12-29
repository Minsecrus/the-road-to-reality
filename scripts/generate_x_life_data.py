"""Life, agriculture and the completed stone age (docs/020).

Recipes, models, loot, tags, translations and the texture request list of the `life` module (com.trtr.life).
"""
from pathlib import Path

from trtr_gen import FACES, block_item_model, block_loot, box, drops_self, item_model, lang, pool, shaped, shapeless, \
    state_is, tag, unlock, write

# ---------------------------------------------------------------------------------------------------------
# Items: id -> (zh, en, texture description). Flat `item/generated` unless listed in HANDHELD.
# ---------------------------------------------------------------------------------------------------------
ITEMS = {
    # stone age
    'sinew': ('筋腱', 'Sinew', 'A coiled bundle of pale pinkish-white tendon strands.'),
    'horn': ('角', 'Horn', 'A single curved cattle horn, cream at the base darkening to a brown-black tip.'),
    'bark': ('树皮', 'Bark', 'A curled slab of rough brown bark, paler on the inner side.'),
    'resin': ('树脂', 'Resin', 'A translucent amber blob of conifer resin with a bright highlight.'),
    'ochre': ('赭石', 'Ochre', 'A crumbly lump of rust-red earth with a few orange flecks.'),
    'withe': ('柳条', 'Withes', 'A small sheaf of thin flexible green-brown twigs tied in the middle.'),
    'charcoal_powder': ('木炭粉', 'Charcoal Powder', 'A small heap of matte black powder.'),
    'pitch_glue': ('树脂胶', 'Pitch Glue', 'A glossy black-brown lump of pitch on the end of a short stick.'),
    'spear_point': ('燧石矛头', 'Flint Spear Point', 'A leaf-shaped knapped flint point, grey with flake scars, in the style of flint_blade.'),
    'arrowhead': ('燧石箭镞', 'Flint Arrowhead', 'A small barbed triangular flint point, same palette as flint_blade.'),
    'flint_scraper': ('燧石刮削器', 'Flint Scraper', 'A squat rounded flint flake with one steep worked edge.'),
    'hand_axe': ('手斧', 'Hand Axe', 'A teardrop-shaped bifacial flint hand axe, no haft, broad at the base.'),
    'flint_spear': ('石矛', 'Flint Spear', 'A long wooden shaft drawn diagonally with a flint point lashed on with cord.'),
    'spear_thrower': ('投矛器', 'Spear Thrower', 'A short wooden rod with a bone hook at one end.'),
    'rough_stone_axe': ('粗石斧', 'Rough Stone Axe', 'A hafted axe with a chipped, uneven grey stone head bound with cord.'),
    'ground_stone_axe': ('磨制石斧', 'Ground Stone Axe', 'The same hafted axe with a smooth polished grey-green stone head and a clean edge.'),
    'bone_needle': ('骨针', 'Bone Needle', 'A thin ivory-coloured needle with an eye, drawn diagonally.'),
    'digging_stick': ('挖掘棒', 'Digging Stick', 'A stout stick with a blackened, fire-hardened point.'),
    'water_skin': ('皮囊', 'Water Skin', 'A bulging brown leather bag stitched along one side, with a tied neck.'),
    'gourd': ('葫芦', 'Gourd', 'A dried tan bottle gourd with a narrow waist and a short stem.'),
    'hot_stone': ('热石', 'Hot Stone', 'A rounded cobble glowing dull orange-red at the centre.'),
    'ember_jar': ('火种罐', 'Ember Jar', 'A short tube of rolled bark tied with cord; a faint orange glow at the mouth.'),
    # food
    'salt': ('盐', 'Salt', 'A small heap of coarse white crystals with grey shading.'),
    'dried_meat': ('肉干', 'Dried Meat', 'A dark red-brown shrivelled strip of meat.'),
    'smoked_meat': ('熏肉', 'Smoked Meat', 'A strip of meat like dried_meat but nearly black-brown with a golden rind.'),
    'salted_meat': ('咸肉', 'Salted Meat', 'A pink-grey slab of meat crusted with white salt grains.'),
    'flour': ('面粉', 'Flour', 'A small heap of off-white flour.'),
    'stew': ('炖菜', 'Stew', 'A wooden bowl of brown stew with chunks, like vanilla rabbit stew.'),
    'porridge': ('粥', 'Porridge', 'A wooden bowl of pale beige porridge.'),
    'steamed_bun': ('蒸饼', 'Steamed Bun', 'A round white steamed bun with a soft highlight.'),
    'raw_clay_pot': ('陶釜坯', 'Unfired Clay Pot', 'A wide-mouthed round-bottomed pot in the damp grey-brown of tempered_clay.'),
    'brine_pot': ('一釜卤水', 'Pot of Brine', 'The fired clay pot seen from above-front, filled with greyish water.'),
    'raw_steamer': ('陶甑坯', 'Unfired Steamer', 'A straight-sided clay basin with holes in the base, damp grey-brown.'),
    'steamer': ('陶甑', 'Pottery Steamer', 'The same basin fired orange-red, holes visible in the base.'),
    'wood_ash': ('草木灰', 'Wood Ash', 'A small heap of pale grey ash with a few black specks.'),
    # agriculture
    'barley': ('大麦', 'Barley', 'An ear of barley with long awns, straw-yellow.'),
    'bean': ('豆', 'Beans', 'Three small mottled brown-and-cream beans.'),
    'flax_seeds': ('亚麻籽', 'Flax Seeds', 'A pinch of small glossy brown teardrop seeds.'),
    'hemp_seeds': ('麻籽', 'Hemp Seeds', 'A pinch of round grey-green seeds.'),
    'gourd_seeds': ('葫芦籽', 'Gourd Seeds', 'A few flat pale tan seeds.'),
    'flax_fiber': ('亚麻纤维', 'Flax Fibre', 'A hank of long, fine, pale golden fibres.'),
    'hemp_fiber': ('麻纤维', 'Hemp Fibre', 'A hank of coarse grey-tan fibres, thicker than flax_fiber.'),
    'manure': ('粪肥', 'Manure', 'A dark brown lump with bits of straw.'),
    'river_mud': ('河泥', 'River Mud', 'A wet, glossy grey-brown lump of mud.'),
    'agricultural_lime': ('农用石灰', 'Agricultural Lime', 'A heap of chalk-white powder.'),
    'gypsum_powder': ('石膏粉', 'Gypsum Powder', 'A heap of white powder with a faint pink-grey tint.'),
    'superphosphate': ('过磷酸钙', 'Superphosphate', 'A heap of light grey granules.'),
    'ammonium_sulfate': ('硫酸铵', 'Ammonium Sulfate', 'A heap of fine white crystals with a bluish shade.'),
    'potash_fertilizer': ('钾肥', 'Potash Fertilizer', 'A heap of pinkish-red granular salt.'),
    'nitre_fertilizer': ('硝石肥', 'Nitre Fertilizer', 'A heap of small white needle crystals.'),
    'thomas_phosphate': ('托马斯磷肥', 'Thomas Phosphate', 'A heap of dark grey-brown slag powder.'),
    'wooden_plough': ('木犁', 'Wooden Plough', 'A wooden ard: a curved beam with a pointed share and a handle.'),
    'flint_sickle': ('燧石镰', 'Flint Sickle', 'A curved wooden handle with a row of small flint blades set along the inner edge.'),
    # clothing, leather, textiles, fats
    'leather_apron': ('皮围裙', 'Leather Apron', 'A brown leather bib apron with neck and waist straps.'),
    'leather_gloves': ('皮手套', 'Leather Gloves', 'A pair of thick brown leather gauntlets.'),
    'thick_boots': ('厚底靴', 'Thick-soled Boots', 'A pair of leather boots on thick wooden soles.'),
    'straw_hat': ('草帽', 'Straw Hat', 'A wide-brimmed woven straw hat, pale yellow.'),
    'cloth_mask': ('湿布口罩', 'Wet Cloth Mask', 'A folded square of off-white cloth with two tie cords.'),
    'limed_hide': ('浸灰皮', 'Limed Hide', 'A hide like scraped_hide but swollen and chalky white.'),
    'delimed_hide': ('脱灰皮', 'Delimed Hide', 'A limp, pale cream hide.'),
    'tanned_leather': ('鞣制革', 'Tanned Leather', 'A sheet of leather like vanilla leather but deeper chestnut brown with a smooth grain.'),
    'tawed_leather': ('白鞣革', 'Tawed Leather', 'A sheet of soft white-cream leather.'),
    'alum': ('明矾', 'Alum', 'A cluster of colourless, slightly frosty octahedral crystals.'),
    'spindle': ('纺锤', 'Spindle', 'A thin wooden rod through a round stone whorl, with a little thread wound on.'),
    'thread': ('线', 'Thread', 'A small ball of off-white thread.'),
    'cloth': ('布', 'Cloth', 'A folded piece of plain-woven off-white cloth with visible weave.'),
    'filter_cloth': ('滤布', 'Filter Cloth', 'A square of coarse open-weave cloth, greyer than cloth.'),
    'raw_fat': ('生脂', 'Raw Fat', 'A lump of white-pink suet.'),
    'tallow': ('动物脂', 'Tallow', 'A smooth cream-yellow cake of rendered fat.'),
    'plant_oil': ('植物油', 'Plant Oil', 'A small clay cup of golden-yellow oil.'),
    'raw_oil_lamp': ('油灯坯', 'Unfired Oil Lamp', 'A shallow clay saucer with a pinched spout, damp grey-brown.'),
}
HANDHELD = {'hand_axe', 'flint_spear', 'spear_thrower', 'rough_stone_axe', 'ground_stone_axe', 'digging_stick',
            'wooden_plough', 'flint_sickle', 'spindle', 'bone_needle', 'flint_scraper'}

for name in ITEMS:
    item_model(name, parent='minecraft:item/handheld' if name in HANDHELD else 'minecraft:item/generated')

# ---------------------------------------------------------------------------------------------------------
# Blocks. Texture descriptions are collected as the models are written.
# ---------------------------------------------------------------------------------------------------------
BLOCK_TEXTURES = {}


def tex(name, description):
    BLOCK_TEXTURES[name] = description
    return f'trtr:block/{name}'


def model(name, elements, textures, extra=None):
    body = {'parent': 'minecraft:block/block', 'textures': textures, 'elements': elements}
    body.update(extra or {})
    write(f'assets/trtr/models/block/{name}.json', body)


def simple_state(name, model_name=None):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{model_name or name}'}}})


BLOCKS = {
    'tapped_spruce_log': ('割口的云杉原木', 'Tapped Spruce Log'),
    'quern': ('石磨盘', 'Quern'), 'bark_box': ('树皮盒', 'Bark Box'), 'wicker_basket': ('藤筐', 'Wicker Basket'),
    'boiling_pit': ('煮食坑', 'Boiling Pit'), 'lean_to': ('窝棚', 'Lean-to'), 'grass_bed': ('草铺', 'Grass Bed'),
    'meat_rack': ('晾架', 'Meat Rack'), 'clay_pot': ('陶釜', 'Clay Pot'), 'brick_oven': ('砖烤炉', 'Brick Oven'),
    'barley': ('大麦', 'Barley'), 'bean': ('豆', 'Beans'), 'flax': ('亚麻', 'Flax'), 'hemp': ('麻', 'Hemp'),
    'gourd_vine': ('葫芦藤', 'Gourd Vine'), 'manure_pen': ('粪槽', 'Manure Trough'),
    'tanning_pit': ('鞣池', 'Tanning Pit'), 'hand_loom': ('织机', 'Hand Loom'), 'oil_press': ('楔式榨机', 'Wedge Oil Press'),
    'oil_lamp': ('油灯', 'Oil Lamp'), 'tallow_candle': ('脂烛', 'Tallow Candle'),
}

# tapped spruce log
for suffix, description in [('', 'Spruce log side (match vanilla spruce_log) with a pale V-shaped cut in the bark.'),
                            ('_ready', 'The same cut with a bead and a run of amber resin below it.')]:
    write(f'assets/trtr/models/block/tapped_spruce_log{suffix}.json', {
        'parent': 'minecraft:block/cube_column',
        'textures': {'end': 'minecraft:block/spruce_log_top',
                     'side': tex('tapped_spruce_log' + suffix, description)}})
write('assets/trtr/blockstates/tapped_spruce_log.json', {'variants': {
    'ready=false': {'model': 'trtr:block/tapped_spruce_log'}, 'ready=true': {'model': 'trtr:block/tapped_spruce_log_ready'}}})
block_loot('tapped_spruce_log', [pool('minecraft:spruce_log', [{'condition': 'minecraft:survives_explosion'}])])

t = tex('quern', 'Rough grey sandstone-like grinding stone surface with a worn, smoother centre.')
model('quern', [box([1, 0, 1], [15, 5, 15], '#all'), box([5, 5, 5], [11, 8, 11], '#all')], {'all': t, 'particle': t})

t = tex('bark_box', 'Folded brown bark panel with a row of cord stitches along the top edge.')
model('bark_box', [box([2, 0, 2], [14, 10, 14], '#all')], {'all': t, 'particle': t})
t = tex('wicker_basket', 'Tight over-under basket weave of green-brown withes.')
model('wicker_basket', [box([2, 0, 2], [14, 10, 14], '#all')], {'all': t, 'particle': t})

side = tex('boiling_pit', 'Packed earth rim lined with dark stretched hide.')
water = tex('boiling_pit_water', 'Top view: hide-lined pit filled with still blue-grey water and a few pebbles.')
pit = box([0, 0, 0], [16, 6, 16], '#side')
model('boiling_pit', [pit], {'side': side, 'particle': side})
pit_full = box([0, 0, 0], [16, 6, 16], '#side')
pit_full['faces']['up']['texture'] = '#water'
model('boiling_pit_full', [pit_full], {'side': side, 'water': water, 'particle': side})
write('assets/trtr/blockstates/boiling_pit.json', {'variants': {
    f'water={level}': {'model': 'trtr:block/boiling_pit' + ('_full' if level else '')} for level in range(5)}})

t = tex('lean_to', 'Thatch of dry grass bundles laid over poles: straw-yellow with darker pole lines.')
model('lean_to', [box([0, 12, 0], [16, 16, 16], '#all'), box([0, 0, 0], [2, 12, 2], '#all'),
                  box([14, 0, 0], [16, 12, 2], '#all'), box([0, 0, 14], [2, 12, 16], '#all'),
                  box([14, 0, 14], [16, 12, 16], '#all')], {'all': t, 'particle': t})

t = tex('grass_bed', 'A flattened mat of dry grass bundles, straw-yellow with green-brown strands.')
model('grass_bed', [box([0, 0, 0], [16, 4, 16], '#all')], {'all': t, 'particle': t})
write('assets/trtr/blockstates/grass_bed.json', {'variants': {
    f'facing={facing},occupied={occupied}': {'model': 'trtr:block/grass_bed', 'y': rotation}
    for facing, rotation in [('north', 0), ('east', 90), ('south', 180), ('west', 270)]
    for occupied in ['true', 'false']}})

wood = tex('meat_rack', 'Peeled pole wood, pale brown with knots; used for the uprights and the crossbar.')
rack_frame = [box([1, 0, 6], [3, 16, 10], '#wood'), box([13, 0, 6], [15, 16, 10], '#wood'),
              box([1, 13, 6], [15, 16, 10], '#wood')]
model('meat_rack', rack_frame, {'wood': wood, 'particle': wood})
for suffix, description in [('_raw', 'Strips of raw red meat hanging side by side.'),
                            ('_dried', 'The same strips dried: dark red-brown and shrunken.'),
                            ('_smoked', 'The same strips smoked: black-brown with a golden sheen.')]:
    model('meat_rack' + suffix, rack_frame + [box([3, 4, 7], [13, 13, 9], '#meat')],
          {'wood': wood, 'meat': tex('meat_rack' + suffix, description), 'particle': wood})
write('assets/trtr/blockstates/meat_rack.json', {'variants': {
    f'stage={stage},smoked={smoked}': {'model': 'trtr:block/meat_rack' + (
        '' if stage == 0 else '_raw' if stage < 3 else '_smoked' if smoked == 'true' else '_dried')}
    for stage in range(4) for smoked in ['true', 'false']}})

t = tex('clay_pot', 'Fired orange-red earthenware wall with a sooty lower third.')
model('clay_pot', [box([3, 0, 3], [13, 10, 13], '#all'), box([4, 10, 4], [12, 12, 12], '#all')], {'all': t, 'particle': t})

for suffix, description in [('', 'Red brick masonry with a dark arched oven mouth in the middle.'),
                            ('_lit', 'The same masonry with the oven mouth glowing orange.')]:
    write(f'assets/trtr/models/block/brick_oven{suffix}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': tex('brick_oven' + suffix, description)}})
write('assets/trtr/blockstates/brick_oven.json', {'variants': {
    'lit=false': {'model': 'trtr:block/brick_oven'}, 'lit=true': {'model': 'trtr:block/brick_oven_lit'}}})

t = tex('manure_pen', 'Rough wooden trough planks stained dark, with straw and dung showing at the top.')
model('manure_pen', [box([1, 0, 1], [15, 6, 15], '#all')], {'all': t, 'particle': t})
t = tex('tanning_pit', 'Wooden vat staves with two withy hoops; the top shows murky brown liquor.')
model('tanning_pit', [box([0, 0, 0], [16, 10, 16], '#all')], {'all': t, 'particle': t})
t = tex('hand_loom', 'Pole wood frame; between the poles a field of vertical off-white warp threads.')
model('hand_loom', [box([0, 0, 6], [2, 16, 10], '#all'), box([14, 0, 6], [16, 16, 10], '#all'),
                    box([0, 14, 6], [16, 16, 10], '#all'), box([2, 1, 7], [14, 14, 9], '#all')], {'all': t, 'particle': t})
t = tex('oil_press', 'Heavy dark timber with wooden wedges driven in and an oily stain running down.')
model('oil_press', [box([1, 0, 3], [15, 12, 13], '#all'), box([5, 12, 5], [11, 16, 11], '#all')], {'all': t, 'particle': t})
for suffix, description in [('', 'Fired clay saucer lamp, orange-red, with a dark unlit wick.'),
                            ('_lit', 'The same lamp with a small yellow flame at the spout.')]:
    lamp = tex('oil_lamp' + suffix, description)
    model('oil_lamp' + suffix, [box([5, 0, 5], [11, 4, 11], '#all')], {'all': lamp, 'particle': lamp})
write('assets/trtr/blockstates/oil_lamp.json', {'variants': {
    'lit=false': {'model': 'trtr:block/oil_lamp'}, 'lit=true': {'model': 'trtr:block/oil_lamp_lit'}}})
t = tex('tallow_candle', 'A stubby cream-yellow candle with drips and a small flame on top.')
model('tallow_candle', [box([6, 0, 6], [10, 9, 10], '#all')], {'all': t, 'particle': t})

for name in ['quern', 'bark_box', 'wicker_basket', 'lean_to', 'clay_pot', 'manure_pen', 'tanning_pit',
             'tallow_candle']:
    simple_state(name)
for name in ['hand_loom', 'oil_press']:
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'fill={fill}': {'model': f'trtr:block/{name}'} for fill in range(5)}})

BLOCK_ITEMS = ['quern', 'bark_box', 'wicker_basket', 'boiling_pit', 'lean_to', 'grass_bed', 'meat_rack', 'clay_pot',
               'brick_oven', 'manure_pen', 'tanning_pit', 'hand_loom', 'oil_press', 'oil_lamp', 'tallow_candle']
for name in BLOCK_ITEMS:
    block_item_model(name)
    drops_self(name)

# ---- crops: four growth textures each, vanilla cross-hatched crop model
CROPS = {
    'barley': 'barley: like wheat but shorter, with long bristly awns; ripe stage straw-yellow',
    'bean': 'bean: a low bushy plant with trifoliate leaves; ripe stage hung with green-brown pods',
    'flax': 'flax: thin upright stems with narrow leaves; ripe stage topped with small blue flowers and round seed bolls',
    'hemp': 'hemp: tall stems with fingered serrated leaves; ripe stage full height with seed heads',
    'gourd_vine': 'gourd vine: a sprawling vine with broad leaves; ripe stage carries one tan bottle gourd',
}
STAGE_OF_AGE = [0, 0, 1, 1, 2, 2, 2, 3]
for crop, description in CROPS.items():
    for stage in range(4):
        write(f'assets/trtr/models/block/{crop}_stage{stage}.json', {
            'parent': 'minecraft:block/crop', 'render_type': 'minecraft:cutout',
            'textures': {'crop': tex(f'{crop}_stage{stage}', f'Crop texture (transparent background), stage {stage + 1} of 4 of '
                                     + description + '.')}})
    write(f'assets/trtr/blockstates/{crop}.json', {'variants': {
        f'age={age}': {'model': f'trtr:block/{crop}_stage{STAGE_OF_AGE[age]}'} for age in range(8)}})


def ripe(crop):
    return [state_is(crop, age=7)]


def counted(name, low, high, conditions=None):
    entry = {'type': 'minecraft:item', 'name': 'trtr:' + name, 'functions': [
        {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': low, 'max': high}}]}
    result = {'rolls': 1, 'entries': [entry]}
    if conditions:
        result['conditions'] = conditions
    return result


# The seed always comes back; the harvest (scaled by soil fertility in SoilEvents) only when ripe.
block_loot('barley', [pool('barley'), counted('barley', 1, 2, ripe('barley'))])
block_loot('bean', [pool('bean'), counted('bean', 1, 3, ripe('bean'))])
block_loot('flax', [pool('flax_seeds'), counted('flax_fiber', 2, 3, ripe('flax')), counted('flax_seeds', 0, 2, ripe('flax'))])
block_loot('hemp', [pool('hemp_seeds'), counted('hemp_fiber', 2, 3, ripe('hemp')), counted('hemp_seeds', 0, 1, ripe('hemp'))])
block_loot('gourd_vine', [pool('gourd_seeds'), pool('gourd', ripe('gourd_vine')),
                          counted('gourd_seeds', 0, 1, ripe('gourd_vine'))])

# ---------------------------------------------------------------------------------------------------------
# Recipes
# ---------------------------------------------------------------------------------------------------------
STICK, LOGS, PLANKS = 'minecraft:stick', '#minecraft:logs', '#minecraft:planks'


def with_components(name, components):
    """Add result components to a recipe written a moment ago."""
    import json
    from trtr_gen import ROOT
    path = ROOT / f'data/trtr/recipe/{name}.json'
    recipe = json.loads(path.read_text(encoding='utf-8'))
    recipe['result']['components'] = components
    write(f'data/trtr/recipe/{name}.json', recipe)


# stone age
shapeless('pitch_glue', ['resin', 'charcoal_powder'])
shaped('flint_spear', ['P ', 'RS'], {'P': 'spear_point', 'R': 'rope', 'S': STICK})
shaped('spear_thrower', ['S ', 'SB'], {'S': STICK, 'B': 'minecraft:bone'})
shaped('rough_stone_axe', ['CR', ' S'], {'C': 'loose_stone', 'R': 'rope', 'S': STICK})
shaped('quern', ['CC', 'CC'], {'C': 'loose_stone'})
shaped('bark_box', ['BB', 'BR'], {'B': 'bark', 'R': 'rope'})
shaped('wicker_basket', ['WW', 'WW'], {'W': 'withe'})
shapeless('water_skin', ['minecraft:leather', 'sinew', 'bone_needle'])
shapeless('boiling_pit', ['scraped_hide', 'loose_stone', 'loose_stone'])
shaped('lean_to', ['GG', 'SS'], {'G': 'grass_bundle', 'S': STICK}, count=2)
shaped('grass_bed', ['GG', 'GG'], {'G': 'grass_bundle'})
shapeless('ember_jar', ['bark', 'bark', 'rope'])
# Sinew lashing instead of plant rope: durability +20% (process.StoneAge.sinewDurability).
# The base figures are what the tools really have in game: the M0 flint tools take the vanilla wood tier's 59 uses
# and the crude pickaxe the stone tier's 131 (TieredItem ignores Properties.durability).
SINEW_TOOLS = {
    'flint_axe': (['BB', 'NS'], {'B': 'flint_blade'}, 59), 'flint_hoe': (['BS', 'NS'], {'B': 'flint_blade'}, 59),
    'flint_knife': (['B ', 'NS'], {'B': 'flint_blade'}, 59), 'flint_shovel': (['BN', ' S'], {'B': 'flint_blade'}, 59),
    'crude_stone_pickaxe': (['CC', 'NS'], {'C': 'loose_stone'}, 131),
    'rough_stone_axe': (['CN', ' S'], {'C': 'loose_stone'}, 80), 'flint_spear': (['P ', 'NS'], {'P': 'spear_point'}, 48),
}
for tool, (pattern, key, durability) in SINEW_TOOLS.items():
    shaped(tool + '_sinew', pattern, {**key, 'N': 'sinew', 'S': STICK}, output=tool)
    with_components(tool + '_sinew', {'minecraft:max_damage': round(durability * 1.2)})
    unlock(tool + '_sinew', 'sinew')
# The vanilla bow and arrow are replaced: wood + sinew; shaft + flint arrowhead + feather.
# The vanilla recipes themselves (and bread) are removed by com.trtr.life.LifeRecipes on reload.
shaped('bow', [' SN', 'S N', ' SN'], {'S': STICK, 'N': 'sinew'}, output='minecraft:bow')
shaped('arrow', ['A', 'S', 'F'], {'A': 'arrowhead', 'S': STICK, 'F': 'minecraft:feather'}, output='minecraft:arrow', count=2)
unlock('bow', 'sinew')
unlock('arrow', 'arrowhead')

# food
shapeless('salted_meat', ['#trtr:raw_meat', 'salt'])
shaped('raw_clay_pot', ['T T', 'TTT'], {'T': 'tempered_clay'})
shaped('raw_steamer', ['TTT', 'T T'], {'T': 'tempered_clay'})
shaped('meat_rack', ['SSS', 'R R'], {'S': STICK, 'R': 'rope'})
shaped('brick_oven', ['BBB', 'B B', 'BBB'], {'B': 'minecraft:brick'})
# Vanilla bread (three wheat) is removed by LifeRecipes: bread comes out of the brick oven, from flour.

# agriculture
shaped('wooden_plough', ['SS', 'RL'], {'S': STICK, 'R': 'rope', 'L': LOGS})
shaped('flint_sickle', ['BR', 'BS'], {'B': 'flint_blade', 'R': 'rope', 'S': STICK})
shaped('manure_pen', ['S S', 'LLL'], {'S': STICK, 'L': LOGS})

# clothing, leather, textiles, fats
LEATHER_GEAR = {'leather_gloves': (['L', 'L'], 80), 'leather_apron': (['L', 'L', 'L'], 80),
                'thick_boots': (['L', 'L', PLANKS, PLANKS], 80)}
for gear, (materials, durability) in LEATHER_GEAR.items():
    shapeless(gear, ['minecraft:leather' if m == 'L' else m for m in materials] + ['sinew', 'bone_needle'])
    # Tanned leather lasts three times as long (process.TanningRules.TANNED_DURABILITY_FACTOR).
    shapeless(gear + '_tanned', ['tanned_leather' if m == 'L' else m for m in materials] + ['sinew', 'bone_needle'],
              output=gear)
    with_components(gear + '_tanned', {'minecraft:max_damage': durability * 3})
    unlock(gear, 'bone_needle')
    unlock(gear + '_tanned', 'tanned_leather')
shaped('straw_hat', ['GG', 'GR'], {'G': 'grass_bundle', 'R': 'rope'})
shapeless('cloth_mask', ['cloth', 'rope'])
shaped('tanning_pit', ['P P', 'PPP'], {'P': PLANKS})
shapeless('spindle', [STICK, 'loose_stone'])
shaped('hand_loom', ['SRS', 'S S', 'SRS'], {'S': STICK, 'R': 'rope'})
shapeless('filter_cloth', ['cloth'], count=2)
shapeless('tallow_candle', ['tallow', 'thread'])
shaped('oil_press', ['L L', 'LSL', 'LLL'], {'L': LOGS, 'S': STICK})
shapeless('raw_oil_lamp', ['tempered_clay', 'plant_fiber'])

UNLOCKS = {
    'pitch_glue': 'resin', 'flint_spear': 'spear_point', 'spear_thrower': 'minecraft:bone',
    'rough_stone_axe': 'loose_stone', 'quern': 'loose_stone', 'bark_box': 'bark', 'wicker_basket': 'withe',
    'water_skin': 'bone_needle', 'boiling_pit': 'scraped_hide', 'lean_to': 'grass_bundle', 'grass_bed': 'grass_bundle',
    'ember_jar': 'bark', 'salted_meat': 'salt', 'raw_clay_pot': 'tempered_clay', 'raw_steamer': 'tempered_clay',
    'meat_rack': 'rope', 'brick_oven': 'minecraft:brick', 'wooden_plough': 'rope', 'flint_sickle': 'flint_blade',
    'manure_pen': 'rope', 'straw_hat': 'grass_bundle', 'cloth_mask': 'cloth', 'tanning_pit': 'scraped_hide',
    'spindle': 'flax_fiber', 'hand_loom': 'thread', 'filter_cloth': 'cloth', 'tallow_candle': 'tallow',
    'oil_press': 'flax_seeds', 'raw_oil_lamp': 'tallow',
}
for recipe, ingredient in UNLOCKS.items():
    unlock(recipe, ingredient)

# ---------------------------------------------------------------------------------------------------------
# Tags
# ---------------------------------------------------------------------------------------------------------
tag('item', 'raw_meat', ['minecraft:beef', 'minecraft:porkchop', 'minecraft:mutton', 'minecraft:chicken',
                         'minecraft:rabbit', 'minecraft:cod', 'minecraft:salmon'])
tag('block', 'mineable/axe', ['trtr:' + name for name in [
    'tapped_spruce_log', 'bark_box', 'wicker_basket', 'lean_to', 'meat_rack', 'manure_pen', 'tanning_pit',
    'hand_loom', 'oil_press']], 'minecraft')
CROP_BLOCKS = ['trtr:' + crop for crop in CROPS]
tag('block', 'crops', CROP_BLOCKS, 'minecraft')
tag('block', 'maintains_farmland', CROP_BLOCKS, 'minecraft')
tag('item', 'axes', ['trtr:hand_axe', 'trtr:rough_stone_axe', 'trtr:ground_stone_axe'], 'minecraft')
tag('item', 'shovels', ['trtr:digging_stick'], 'minecraft')
tag('item', 'hoes', ['trtr:flint_sickle'], 'minecraft')
tag('item', 'swords', ['trtr:flint_spear'], 'minecraft')

# ---------------------------------------------------------------------------------------------------------
# Translations
# ---------------------------------------------------------------------------------------------------------
t = {}
for name, (zh, en, _) in ITEMS.items():
    t['item.trtr.' + name] = (zh, en)
for name, (zh, en) in BLOCKS.items():
    t['block.trtr.' + name] = (zh, en)
t.update({
    'entity.trtr.thrown_spear': ('石矛', 'Flint Spear'),
    'gamerule.trtrCampfireFuel': ('篝火要添柴', 'Campfires need fuel'),
    'gamerule.trtrCampfireFuel.description': ('每份木柴烧 5 分钟；灰烬保留火种 1 个游戏日',
                                              'Each piece of wood burns 5 minutes; embers keep for one day'),
    'gamerule.trtrFoodSpoilage': ('食物会腐坏', 'Food spoils'),
    'gamerule.trtrSoilFertility': ('耕地会耗肥', 'Farmland loses fertility'),
    # knapping screen: the hint no longer names one shape
    'menu.trtr.knapping_hint': ('先选形状，保留描边的部分，敲掉周围。', 'Pick a shape. Keep the outlined part, chip away the rest.'),
    'menu.trtr.knapping_ruined': ('形状已破损，需要重新取材', 'Shape damaged. Start with new flint.'),
    'menu.trtr.knapping_done': ('成品已收入背包', 'Added to inventory'),
    'menu.trtr.knapping_undo': ('撤销一片（需角）', 'Undo one flake (horn)'),
    # messages
    'message.trtr.grind_needs_water': ('磨石要加水：附近两格内得有水', 'Grinding needs water within two blocks'),
    'message.trtr.grind_progress': ('打磨中 %s%%', 'Grinding %s%%'),
    'message.trtr.grind_done': ('石斧磨好了', 'The axe is ground smooth'),
    'message.trtr.pit_needs_water': ('坑里没水', 'The pit is dry'),
    'message.trtr.stone_cold': ('石头已经凉了', 'The stone has gone cold'),
    'message.trtr.pit_needs_food': ('另一只手里拿上要煮的生食', 'Hold the raw food to boil in the other hand'),
    'message.trtr.pot_needs_bowl': ('煮好了，拿碗来盛', 'It is done. Bring a bowl'),
    'message.trtr.pot_water_only': ('锅里只有水', 'Only water in the pot'),
    'message.trtr.pot_empty': ('空锅', 'The pot is empty'),
    'message.trtr.pot_needs_fire': ('锅下面没有火', 'No fire under the pot'),
    'message.trtr.pot_cooking': ('还没煮好', 'Still cooking'),
    'message.trtr.pot_needs_water': ('干烧不行：先加水（只有生脂可以不加水熬）',
                                     'It needs water first (only raw fat is rendered dry)'),
    'message.trtr.pen_no_animals': ('附近没有牲畜', 'No livestock nearby'),
    'message.trtr.pen_nothing_yet': ('还没攒下粪肥', 'No manure has built up yet'),
    'message.trtr.pit_needs_bark': ('一池树皮液要 %s 块树皮', 'A bath of bark liquor takes %s pieces of bark'),
    'message.trtr.pit_needs_salt': ('明矾要配盐：另一只手拿盐', 'Alum needs salt: hold salt in the other hand'),
    'message.trtr.pit_none': ('空池。先灌水', 'Empty. Fill it with water first'),
    'message.trtr.pit_water': ('清水。可脱灰；加石灰、树皮或明矾配成鞣液',
                               'Clean water. Delimes hides; add lime, bark or alum to make a liquor'),
    'message.trtr.pit_lime': ('石灰浆：泡刮净的生皮 3 天', 'Lime slurry: soak scraped hides for 3 days'),
    'message.trtr.pit_bark': ('树皮液：泡脱灰皮 10 天', 'Bark liquor: soak delimed hides for 10 days'),
    'message.trtr.pit_alum': ('矾液：泡脱灰皮 1 天', 'Alum liquor: soak delimed hides for 1 day'),
    'message.trtr.pit_soaking': ('还要泡 %s 天（蹲下取回）', '%s more day(s) to go (sneak to take them back)'),
    'message.trtr.ate_spoiled': ('这东西已经坏了', 'That had gone off'),
    'message.trtr.soil': ('氮 %s  磷 %s  钾 %s  pH %s', 'N %s  P %s  K %s  pH %s'),
    'message.trtr.already_burned': ('这块地已经烧过一次，再烧没有用', 'This ground was burned before; again does nothing'),
    # tooltips with values
    'tooltip.trtr.spoiled': ('已腐坏', 'Spoiled'),
    'tooltip.trtr.fresh_days': ('还能放 %s 天', 'Keeps %s more day(s)'),
    'tooltip.trtr.vessel_water': ('水 %s/%s mB', 'Water %s/%s mB'),
    'tooltip.trtr.ember_glowing': ('炭火还红着', 'The embers are still glowing'),
    'tooltip.trtr.grind_progress': ('已磨 %s%%', 'Ground %s%%'),
    'tooltip.trtr.fertilizer': ('施在耕地上：氮 %s 磷 %s 钾 %s pH %s', 'On farmland: N %s P %s K %s pH %s'),
})
TOOLTIPS = {
    'sinew': ('代替绳绑工具，耐久多两成；做弓、缝皮', 'Lash tools with it instead of rope for a fifth more durability; bows and sewing'),
    'horn': ('压制剥片器：带在身上，打制燧石时可撤销一次', 'A pressure flaker: carry it to undo one flake while knapping'),
    'bark': ('刮刀给原木去皮时得到。做盒、火种罐，泡鞣液', 'Comes off when a knife strips a log. Boxes, ember jars, tanning liquor'),
    'resin': ('蹲下用刮刀在云杉原木上割口，过一阵来收', 'Sneak and cut a spruce log with a knife, then come back for it'),
    'ochre': ('红沙和陶瓦里偶尔挖到。石磨盘碾成红颜料', 'Turns up in red sand and terracotta. Grind it on a quern for red pigment'),
    'withe': ('藤蔓和枯灌木上折的，编筐用', 'Broken off vines and dead bushes; for basketry'),
    'pitch_glue': ('树脂和木炭粉熬的胶', 'Resin cooked with charcoal powder'),
    'hand_axe': ('不用柄。砍、挖、割都行，都慢；也能刮皮', 'No haft. Chops, digs and cuts, all slowly; scrapes hides too'),
    'flint_scraper': ('一手拿它右键，另一只手里的生皮刮净、骨头削成针',
                      'Use it with a raw hide or a bone in the other hand'),
    'flint_spear': ('右键投掷；另一只手拿投矛器掷得更远', 'Use to throw it; a spear thrower in the other hand doubles the range'),
    'spear_thrower': ('拿在另一只手里，投矛距离加倍', 'Held in the other hand it doubles the range of a thrown spear'),
    'rough_stone_axe': ('对着砂岩按住右键打磨，附近要有水；两分钟磨成磨制石斧，可以分几次',
                        'Hold use on sandstone with water nearby: two minutes of grinding, in as many sittings as you like'),
    'ground_stone_axe': ('耐久是粗石斧的三倍，砍树快一半', 'Three times the durability of the rough axe, half again as fast'),
    'bone_needle': ('缝制时不消耗，只磨损', 'Not used up by sewing, only worn'),
    'digging_stick': ('蹲下拿木棍对着燃着的篝火烤出来的。对着水下的泥底右键挖河泥',
                      'A stick hardened at a campfire (sneak). Use on a bed under water to dig river mud'),
    'water_skin': ('对着水右键灌满，可倒进锅、坑、鞣池', 'Fill it at water; pour it into pots, pits and vats'),
    'gourd': ('装半个皮囊的水', 'Holds half as much as a water skin'),
    'hot_stone': ('趁热丢进灌了水的煮食坑，另一只手拿生食', 'Drop it hot into a filled boiling pit, raw food in the other hand'),
    'ember_jar': ('对着燃着的篝火取火种，一天之内可以点燃别的篝火', 'Take embers from a lit campfire; they light another within a day'),
    'quern': ('拿着谷物、赭石、木炭、骨头右键来碾', 'Use grain, ochre, charcoal or bone on it'),
    'bark_box': ('五格', 'Five slots'), 'wicker_basket': ('九格', 'Nine slots'),
    'boiling_pit': ('灌水，再丢进热石：没有锅也能煮', 'Fill with water, then drop in hot stones: boiling without a pot'),
    'lean_to': ('架在上方挡雨：下面的晾架不淋雨', 'Put it overhead: racks beneath it stay dry'),
    'grass_bed': ('能睡，不设重生点', 'You can sleep on it; it does not set your spawn'),
    'salt': ('腌肉：一块肉一份盐', 'One measure salts one piece of meat'),
    'meat_rack': ('挂生肉晾成肉干；下面有燃着的篝火则成熏肉；淋雨不干', 'Hang raw meat to dry; over a burning campfire it smokes; rain stops it'),
    'clay_pot': ('放在火上。加水、放料、等一阵、用碗盛。对着海水右键可舀卤水',
                 'Set it over a fire. Water, ingredients, wait, serve with bowls. Use on sea water to take brine'),
    'raw_clay_pot': ('放进陶窑烧成陶釜', 'Fire in a kiln'),
    'brine_pot': ('对着燃着的篝火右键，熬出盐', 'Use on a lit campfire to boil it down to salt'),
    'steamer': ('放到加了水的陶釜上，蒸面粉', 'Set on a pot of water to steam flour'),
    'brick_oven': ('放面粉，添一份柴或炭，烤好后空手取', 'Load flour, add one piece of wood or charcoal, take the bread when done'),
    'flour': ('进砖烤炉烤面包，或上甑蒸', 'Bake it in a brick oven or steam it'),
    'bean': ('豆不耗氮，反而养地：和粮食轮着种', 'Beans put nitrogen back: rotate them with grain'),
    'manure': ('粪槽里攒的', 'Collected from a manure trough'),
    'river_mud': ('挖掘棒从水下挖的', 'Dug from under water with a digging stick'),
    'wooden_plough': ('一次耕一行五格', 'Tills a row of five at once'),
    'flint_sickle': ('收一株成熟作物，周围一圈成熟的一起收', 'Reaping one ripe plant reaps the ripe ones around it'),
    'manure_pen': ('放在牲畜旁边，隔天来收粪肥', 'Set it among livestock and collect manure every day'),
    'leather_apron': ('穿在腿甲位。火星和溅射伤害减八成', 'Worn in the leggings slot. Sparks and spatter hurt 80% less'),
    'leather_gloves': ('穿在胸甲位。可以拿 600 K 以下的热工件', 'Worn in the chestplate slot. Lets you hold work below 600 K'),
    'thick_boots': ('踩热渣、岩浆块不受伤', 'Hot slag and magma underfoot do no harm'),
    'straw_hat': ('落石伤害减半', 'Falling rock hurts half as much'),
    'cloth_mask': ('戴在头上。粉尘减半；对一氧化碳无效', 'Worn on the head. Halves dust; useless against carbon monoxide'),
    'tanning_pit': ('灌水后加石灰、树皮或明矾配液，泡皮', 'Fill with water, add lime, bark or alum, and soak hides'),
    'alum': ('和盐一起加进清水鞣池，白鞣一天', 'With salt in a vat of water: tawing takes one day'),
    'spindle': ('另一只手拿亚麻纤维、羊毛或麻纤维', 'Hold flax fibre, wool or hemp fibre in the other hand'),
    'hand_loom': ('放四份线，空手取布', 'Four threads in, one cloth out'),
    'filter_cloth': ('过滤、压滤、布袋除尘的消耗品', 'Consumed by filters, filter presses and bag houses'),
    'raw_fat': ('放进不加水的陶釜里熬成动物脂', 'Render it in a dry clay pot over a fire'),
    'oil_press': ('放四份亚麻籽，空手取油', 'Four measures of flax seed in, one of oil out'),
    'oil_lamp': ('添一份动物脂或植物油，亮一天', 'One measure of tallow or oil burns for a day'),
    'tanned_leather': ('用它缝的皮具寿命是三倍', 'Gear sewn from it lasts three times as long'),
}
for name, values in TOOLTIPS.items():
    t['tooltip.trtr.' + name] = values
lang(t)

# ---------------------------------------------------------------------------------------------------------
# Texture request list (docs/024: models reference textures that are painted separately)
# ---------------------------------------------------------------------------------------------------------
rows = ['# Texture requests: life module (docs/020)', '',
        'Every texture path the models of `scripts/generate_x_life_data.py` reference. None of them exist yet.',
        'All are 16x16. This file is written by the generator; edit the descriptions there.', '',
        '| Path | Used by | Description |', '|---|---|---|']
for name, (_, en, description) in ITEMS.items():
    rows.append(f'| `assets/trtr/textures/item/{name}.png` | item `{name}` ({en}) | {description} |')
for name, description in BLOCK_TEXTURES.items():
    rows.append(f'| `assets/trtr/textures/block/{name}.png` | block model(s) using `trtr:block/{name}` | {description} |')
rows += ['', 'Not requested: `tapped_spruce_log` ends use vanilla `spruce_log_top`; block items render their block model;',
         'the thrown spear is drawn with the `flint_spear` item texture.', '']
(Path(__file__).resolve().parent / 'texture_requests/life.md').write_text('\n'.join(rows), encoding='utf-8', newline='\n')

assert set(TOOLTIPS) == {
    'sinew', 'horn', 'bark', 'resin', 'ochre', 'withe', 'pitch_glue', 'hand_axe', 'flint_scraper', 'flint_spear',
    'spear_thrower', 'rough_stone_axe', 'ground_stone_axe', 'bone_needle', 'digging_stick', 'water_skin', 'gourd',
    'hot_stone', 'ember_jar', 'quern', 'bark_box', 'wicker_basket', 'boiling_pit', 'lean_to', 'grass_bed',
    'salt', 'meat_rack', 'clay_pot', 'raw_clay_pot', 'brine_pot', 'steamer', 'brick_oven', 'flour',
    'bean', 'manure', 'river_mud', 'wooden_plough', 'flint_sickle', 'manure_pen',
    'leather_apron', 'leather_gloves', 'thick_boots', 'straw_hat', 'cloth_mask', 'tanning_pit', 'alum',
    'spindle', 'hand_loom', 'filter_cloth', 'raw_fat', 'oil_press', 'oil_lamp', 'tanned_leather'}, \
    'keep TOOLTIPS in step with com.trtr.life.LifeTooltips.DESCRIBED'
print('Life data generated.')

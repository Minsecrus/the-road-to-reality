"""Life, agriculture and the completed stone age (docs/020).

Recipes, models, loot, tags, translations and the texture request list of the `life` module (com.trtr.life).
"""
import json
from pathlib import Path

from trtr_gen import ident, item, MILK_PAIL, ROOT, block_loot, drops_self, item_model, lang, overlay_states, pool, shaped, shapeless, state_is, surface_model, \
    tag, unlock, write
from model_kit.fire import Model as Machine, Solid
from model_kit.world import CUTOUT, FACING_FLAT, block_item, block_model, cuboid, display, facing_state, flame, one_state, plane, ring, \
    round_ring, round_solid, variants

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
    'flour': ('全麦粉', 'Wholemeal Flour', 'A small heap of off-white flour.'),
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
    'soil_sample': ('土样', 'Soil Sample', 'A small undyed cloth bag tied at the neck, crumbs of dark soil at its foot and a paper label on its side.'),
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
# ---- docs/020 gaps (com.trtr.life.LifeGaps)
ITEMS.update({
    'rice': ('稻谷', 'Rice', 'A small heap of pale golden unhusked rice grains.'),
    'cotton_seeds': ('棉籽', 'Cotton Seeds', 'A few dark seeds with wisps of white lint clinging to them.'),
    'cotton_fiber': ('棉花', 'Cotton', 'A fluffy white boll of cotton lint.'),
    'millet': ('黍', 'Millet', 'A drooping ear of small round yellow millet grains.'),
    'rapeseed': ('油菜籽', 'Rapeseed', 'A pinch of tiny round black seeds.'),
    'sesame': ('芝麻', 'Sesame', 'A pinch of flat cream-coloured seeds.'),
    'sugar_beet': ('甜菜', 'Sugar Beet', 'A fat white conical root with a tuft of green leaves.'),
    'threshed_grain': ('脱粒的谷子', 'Threshed Grain', 'A heap of clean golden kernels, no husks or straw.'),
    'flail': ('连枷', 'Flail', 'Two wooden staves, one long and one short, joined by a leather thong.'),
    'bone_fish_hook': ('骨鱼钩', 'Bone Fish Hook', 'A curved ivory hook tied to a length of cord.'),
    'felt': ('毡', 'Felt', 'A thick matted grey-white sheet with a fuzzy edge.'),
    'canvas': ('帆布', 'Canvas', 'A folded piece of heavy tan cloth with a coarse visible weave.'),
    'asbestos_fibre': ('石棉', 'Asbestos Fibre', 'A bundle of silky grey-green mineral fibres.'),
    'asbestos_cloth': ('石棉布', 'Asbestos Cloth', 'A folded piece of pale grey-green cloth, slightly glossy.'),
    'butter': ('黄油', 'Butter', 'A pale yellow block of butter.'),
    'cheese': ('奶酪', 'Cheese', 'A wedge of yellow cheese with a darker rind.'),
    'flatbread': ('烙饼', 'Flatbread', 'A round flat bread with brown scorch spots.'),
    'fried_meat': ('煎肉', 'Fried Meat', 'A browned, glistening cut of meat.'),
    'potted_meat': ('封存的肉', 'Potted Meat', 'A stoneware crock sealed with a cap of white fat.'),
    'obsidian_flake': ('黑曜石片', 'Obsidian Flake', 'A thin glassy black flake with a bright sharp edge.'),
    'copper_plough': ('铜铧犁', 'Copper-shared Plough', 'The wooden ard with a bright copper share on its point.'),
    'iron_plough': ('铁铧犁', 'Iron-shared Plough', 'The wooden ard with a dark iron share on its point.'),
    'iron_sickle': ('铁镰', 'Iron Sickle', 'A crescent iron blade on a short wooden handle.'),
    'filter_mask': ('木炭滤罐面具', 'Charcoal Filter Mask', 'A cloth face mask with a small round canister at the mouth.'),
    'waxed_apron': ('涂蜡帆布围裙', 'Waxed Canvas Apron', 'A stiff, shiny yellow-tan bib apron.'),
    'goggles': ('护目镜', 'Goggles', 'Two round glass lenses in leather cups on a strap.'),
})
HANDHELD = {'flail', 'bone_fish_hook', 'obsidian_flake', 'copper_plough', 'iron_plough', 'iron_sickle', 'hand_axe', 'flint_spear', 'spear_thrower', 'rough_stone_axe', 'ground_stone_axe', 'digging_stick',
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

BLOCKS.update({
    'rice': ('水稻', 'Rice'), 'cotton': ('棉', 'Cotton'), 'millet': ('黍', 'Millet'), 'rapeseed': ('油菜', 'Rapeseed'),
    'sesame': ('芝麻', 'Sesame'), 'sugar_beet': ('甜菜', 'Sugar Beet'), 'threshing_floor': ('打谷场', 'Threshing Floor'),
    'fish_weir': ('鱼梁', 'Fish Weir'), 'irrigation_channel': ('土渠', 'Earth Channel'),
    'lined_irrigation_channel': ('衬砌的水渠', 'Lined Channel'), 'spinning_wheel': ('纺车', 'Spinning Wheel'),
    'field_stake': ('田头牌', 'Field Stake'), 'drain_tile': ('排水暗管', 'Drain Tile'), 'sluice_gate': ('分水闸', 'Sluice Gate'),
    'latrine': ('茅厕', 'Latrine'), 'hay_bale': ('草捆', 'Hay Bale'), 'mouldy_hay': ('发霉的草捆', 'Mouldy Hay'),
    'ice_box': ('冰窖', 'Ice Cellar'), 'bedroll': ('皮褥', 'Hide Bedroll'), 'salt_lick': ('盐块', 'Salt Lick'),
})

# Geometry from model_kit/world.py; every block texture below except the ones requested with tex() is painted by
# paint_upgrade_world_textures.py, which lists the regions the UVs name. Machines face north.
POLE = tex('meat_rack', 'Peeled pole wood, pale brown with knots; every pole, beam and handle of this module.').removeprefix('trtr:block/')

# tapped spruce log: the cut is on the side that was tapped
for suffix, description in [('', 'Spruce log side (match vanilla spruce_log) with a pale V-shaped cut in the bark.'),
                            ('_ready', 'The same cut with a bead and a run of amber resin below it.'),
                            ('_dry', 'The same cut crusted grey-white and cracked: an over-tapped face that no longer runs.')]:
    tex('tapped_spruce_log' + suffix, description)
    block_model('tapped_spruce_log' + suffix, [cuboid([0, 0, 0], [16, 16, 16], {'north': 'cut', 'side': 'side', 'end': 'end'})],
                {'cut': 'tapped_spruce_log' + suffix, 'side': 'minecraft:block/spruce_log', 'end': 'minecraft:block/spruce_log_top'})
# A dry face (over-tapped, life.Woodland) shows its crust whether or not the cup still holds some.
variants('tapped_spruce_log', {f'facing={facing},ready={ready},dry={dry}': ('tapped_spruce_log' + ('_dry' if dry == 'true' else suffix), turn)
                               for facing, turn in FACING_FLAT.items() for ready, suffix in [('false', ''), ('true', '_ready')]
                               for dry in ('false', 'true')})
block_loot('tapped_spruce_log', [pool('minecraft:spruce_log', [{'condition': 'minecraft:survives_explosion'}])])


def pole(a, b, along, rotation=None):
    """A pole; the grain runs `along` its axis."""
    axis = 'xyz'.index(along)
    length, uv = min(16, b[axis] - a[axis]), {}
    turn = {}
    for face, across in {'north': 'xy', 'south': 'xy', 'east': 'zy', 'west': 'zy', 'up': 'xz', 'down': 'xz'}.items():
        if along not in across:
            uv[face] = [3, 0, 5, 2]
            continue
        uv[face] = [3, 0, 3 + min(3, max(1, b['xyz'.index(across.replace(along, ''))] - a['xyz'.index(across.replace(along, ''))])), length]
        if across[0] == along:
            turn[face] = 90
    return cuboid(a, b, 'pole', uv=uv, turn=turn, rotation=rotation)


# quern: bed stone, runner with its eye, a peg to turn it by
block_model('quern', [*round_solid(1, 15, 0, 5, {'side': 'side', 'up': 'top', 'down': 'side'}),
                      *round_solid(2, 14, 5, 9, {'side': 'side', 'up': 'top'}), pole([3, 9, 7], [5, 13, 9], 'y')],
            {'side': 'quern_side', 'top': 'quern_top', 'pole': POLE})

# bark box, basket
block_model('bark_box', [*round_solid(2, 14, 0, 8, 'side'), *round_solid(1, 15, 8, 11, {'side': 'side', 'end': 'top'}),
                         cuboid([6, 11, 7], [10, 12, 9], 'top', uv={'all': [6, 6, 10, 8]})],
            {'side': 'bark_box_side', 'top': 'bark_box_top'})
HANDLES = [box for x in (1, 14) for box in (cuboid([x, 9, 5], [x + 1, 13, 6], 'side'), cuboid([x, 9, 10], [x + 1, 13, 11], 'side'),
                                            cuboid([x, 13, 5], [x + 1, 14, 11], 'side'))]
block_model('wicker_basket', [*round_solid(3, 13, 0, 1, {'side': 'side', 'up': 'top', 'down': 'side'}),
                              *round_ring(2, 14, 1, 9, bottom='side'), *round_ring(1, 15, 9, 11, bottom='side'), *HANDLES],
            {'side': 'wicker_basket', 'inner': 'wicker_basket_inner', 'top': 'wicker_basket_top'})

# boiling pit: a hide-lined hollow, one model per water level, hot stones on the bottom
RIM_STONES = [cuboid(a, b, 'rock', uv={'all': [2, 10, 5, 13]}) for a, b in [
    ([1, 5, 0], [4, 7, 3]), ([10, 5, 0.5], [13, 6, 2.5]), ([13, 5, 9], [16, 7, 12]), ([3, 5, 13], [6, 6.5, 16]), ([0, 5, 8], [2, 6, 10]),
    ([11, 5, 13.5], [13, 6, 15.5])]]
PEBBLES = [cuboid(a, b, 'rock', uv={'all': [2, 10, 4, 12]}) for a, b in [([5, 1, 5], [7, 2.5, 7]), ([9, 1, 8], [11, 2, 10]), ([6, 1, 10], [8, 2, 11.5])]]
for level in range(5):
    surface = [cuboid([3, 1, 3], [13, 1 + level * 0.9, 13], {'up': 'water'})] if level else []
    block_model('boiling_pit' + (f'_{level}' if level else ''), [
        cuboid([0, 0, 0], [16, 1, 16], {'side': 'side', 'down': 'side', 'up': 'top'}),
        *ring(0, 0, 16, 16, 1, 5, 3, bottom=None), *RIM_STONES, *PEBBLES, *surface],
        {'side': 'boiling_pit_side', 'inner': 'boiling_pit_inner', 'top': 'boiling_pit_top', 'rock': 'boiling_pit_side', 'water': 'boiling_pit_water'})
variants('boiling_pit', {f'water={level}': ('boiling_pit' + (f'_{level}' if level else ''), {}) for level in range(5)})

# lean-to: a thatched slope, high at the open front, on two long and two short poles
SLOPE = ('x', 22.5, [8, 12, 8])
block_model('lean_to', [
    cuboid([0, 12, -0.6], [16, 13.5, 16.6], {'up': 'thatch', 'down': 'under', 'side': 'thatch'}, rotation=SLOPE,
           uv={'up': [0, 0, 16, 16], 'down': [0, 0, 16, 16], 'side': [0, 0, 16, 1.5]}),
    cuboid([1, 13.5, 10], [15, 14.2, 11.2], 'pole', rotation=SLOPE, uv={'all': [3, 0, 4, 14]}, turn={'all': 90}),
    cuboid([1, 13.5, 3], [15, 14.2, 4.2], 'pole', rotation=SLOPE, uv={'all': [3, 0, 4, 14]}, turn={'all': 90}),
    plane([0, 9.5, 16.5], [16, 13, 16.5], 'fringe', uv={'all': [0, 0, 16, 3.5]}, rotation=SLOPE),
    pole([0.5, 0, 0.5], [2.5, 14.5, 2.5], 'y'), pole([13.5, 0, 0.5], [15.5, 14.5, 2.5], 'y'),
    pole([0.5, 0, 13.5], [2.5, 9.5, 15.5], 'y'), pole([13.5, 0, 13.5], [15.5, 9.5, 15.5], 'y')],
    {'thatch': 'lean_to_thatch', 'under': 'lean_to_under', 'fringe': 'lean_to_fringe', 'pole': POLE}, render_type=CUTOUT)
facing_state('lean_to')

# grass bed: four rolls side by side and a fifth for the head, which lies north
ROLL = {'north': 'bed', 'south': 'bed', 'up': 'bed', 'down': 'bed', 'east': 'ends', 'west': 'ends'}
BED = [cuboid([0, 0, z], [16, h, z + 4], ROLL, uv={'up': [0, z, 16, z + 4], 'down': [0, z, 16, z + 4], 'north': [0, 0, 16, h], 'south': [0, 4, 16, 4 + h],
                                                   'east': [0, 0, 4, 4], 'west': [4, 4, 8, 8]}) for z, h in [(0, 3), (4, 2.5), (8, 3), (12, 2.5)]]
block_model('grass_bed', BED + [cuboid([1, 3, 0.5], [15, 5.5, 4.5], ROLL, uv={'up': [1, 8, 15, 12], 'side': [1, 12, 15, 14.5], 'east': [8, 0, 12, 4],
                                                                            'west': [8, 0, 12, 4]})],
            {'bed': 'grass_bed', 'ends': 'grass_bed_ends'})
variants('grass_bed', {f'facing={facing},occupied={occupied}': ('grass_bed', turn) for facing, turn in FACING_FLAT.items()
                       for occupied in ['true', 'false']})

# meat rack: two trestles, a pole across, three strips
RACK = [pole([x, 0, 7.25], [x + 1.5, 17, 8.75], 'y', rotation=('x', angle, [x + 0.75, 15, 8])) for x in (1, 13.5) for angle in (-22.5, 22.5)]
RACK += [pole([0, 13.5, 7.25], [16, 15, 8.75], 'x')]
STRIPS = [([3.5, 5, 7.4], [6.5, 13.5, 8.6]), ([6.75, 4, 7.2], [9.75, 13.5, 8.4]), ([10, 5.5, 7.5], [13, 13.5, 8.7])]
block_model('meat_rack', RACK, {'pole': POLE})
for stage in ['raw', 'half', 'dried', 'smoked']:
    thin = {'raw': 0, 'half': 0.25}.get(stage, 0.5)
    block_model('meat_rack_' + stage, RACK + [
        cuboid([a[0] + thin, a[1] + thin * 3, a[2]], [b[0] - thin, b[1], b[2]], 'meat', uv={
            'north': [4 * i, 0, 4 * i + 3, 10], 'south': [4 * i, 0, 4 * i + 3, 10], 'side': [4 * i + 3, 0, 4 * i + 4, 10], 'end': [4 * i, 8, 4 * i + 3, 9]})
        for i, (a, b) in enumerate(STRIPS)], {'pole': POLE, 'meat': 'meat_rack_' + stage})
variants('meat_rack', {f'facing={facing},stage={stage},smoked={smoked}': ('meat_rack' + (
    '' if stage == 0 else '_raw' if stage == 1 else '_half' if stage == 2 else '_smoked' if smoked == 'true' else '_dried'), turn)
    for facing, turn in FACING_FLAT.items() for stage in range(4) for smoked in ['true', 'false']})

# clay pot: round bottom, flared open mouth
block_model('clay_pot', [*round_solid(4, 12, 0, 1, 'side', cut=2), *round_solid(3, 13, 1, 7, 'side'),
                         *round_solid(4, 12, 7, 8, {'side': 'side', 'end': 'top'}, cut=2),
                         *round_solid(5, 11, 8, 9, {'side': 'side', 'end': 'top'}, cut=1), *round_ring(4, 12, 9, 11, 1, 2, bottom='side')],
            {'side': 'clay_pot_side', 'inner': 'clay_pot_inner', 'top': 'clay_pot_top'})

# brick oven: a hollow behind the arch; dough, bread and fire show in the mouth
MOUTH = [cuboid([0, 0, 0], [16, 4, 16], {'north': 'front', 'side': 'side', 'down': 'side', 'up': 'bread'}, uv={'up': [0, 8, 8, 16]}),
         cuboid([0, 4, 0], [4, 11, 16], {'north': 'front', 'side': 'side', 'east': 'inner'}),
         cuboid([12, 4, 0], [16, 11, 16], {'north': 'front', 'side': 'side', 'west': 'inner'}),
         cuboid([4, 4, 11], [12, 11, 16], {'side': 'side', 'north': 'inner'}),
         cuboid([0, 11, 0], [16, 14, 16], {'north': 'front', 'side': 'side', 'up': 'top', 'down': 'inner'}),
         cuboid([4, 10, 0], [5, 11, 11], {'north': 'front', 'all': 'inner'}), cuboid([11, 10, 0], [12, 11, 11], {'north': 'front', 'all': 'inner'}),
         *ring(5, 5, 11, 11, 14, 16, 1, side='side', inner='inner', bottom=None)]


def loaves(count, baked):
    u = 8 if baked else 0
    spots = [(4.5, 1.5), (8.5, 2), (4.5, 5.5), (8.5, 6)][:count]
    return [cuboid([x, 4, z], [x + 3, 6 if baked else 5.5, z + 3], 'bread', uv={'up': [u + 1, 1, u + 7, 7], 'side': [u, 4, u + 8, 7]}) for x, z in spots]


OVEN = {'side': 'brick_oven_side', 'front': 'brick_oven_front', 'top': 'brick_oven_top', 'inner': 'brick_oven_inner', 'bread': 'brick_oven_bread'}
block_model('brick_oven', MOUTH, OVEN)
for amount, count in [('half', 2), ('full', 4)]:
    block_model(f'brick_oven_dough_{amount}', MOUTH + loaves(count, False), OVEN)
    block_model(f'brick_oven_baked_{amount}', MOUTH + loaves(count, True), OVEN)
    embers = cuboid([4, 4, 0.5], [12, 4.25, 11], {'up': 'bread', 'north': 'bread'}, uv={'up': [8, 8, 16, 16], 'north': [8, 8, 16, 8.5]}, shade=False)
    fire = [plane([4, 4.2, z], [12, 10.5, z], 'fire', uv={'all': [0, 5, 16, 16]}, shade=False, faces=('north',)) for z in (8, 10.8)]
    block_model(f'brick_oven_lit_{amount}', MOUTH + loaves(count, False) + [embers, *fire],
                {**OVEN, 'inner': 'brick_oven_inner_lit', 'fire': 'brick_oven_fire'}, render_type=CUTOUT)


def oven(load, lit, baked):
    if load == 0:
        return 'brick_oven'
    return 'brick_oven_' + ('lit' if lit else 'baked' if baked else 'dough') + ('_half' if load <= 4 else '_full')


variants('brick_oven', {f'facing={facing},loaves={load},lit={str(lit).lower()},baked={str(baked).lower()},white={white}': (oven(load, lit, baked), turn)
                        for facing, turn in FACING_FLAT.items() for load in range(9) for lit in (False, True) for baked in (False, True)
                        for white in ('false', 'true')})

# manure trough, tanning vat
# The trough shows how much has gathered (`fill`): bare boards, a layer, a heap.
PEN = [*ring(1, 1, 15, 15, 0, 6, 1, inner='side', top='side', bottom='side'),
       *[cuboid([x, 0, z], [x + 2, 7, z + 2], 'side') for x in (0, 14) for z in (0, 14)]]
PEN_FILL = {0: [cuboid([2, 0, 2], [14, 1, 14], {'up': 'side', 'down': 'side'})],
            1: [cuboid([2, 0, 2], [14, 3, 14], {'up': 'fill', 'down': 'side'})],
            2: [cuboid([2, 0, 2], [14, 3, 14], {'up': 'fill', 'down': 'side'}), cuboid([3, 3, 4], [10, 4, 12], {'side': 'fill', 'up': 'fill'}),
                cuboid([4, 4, 6], [8, 5, 10], {'side': 'fill', 'up': 'fill'})]}
for fill, heap in PEN_FILL.items():
    block_model('manure_pen' + ('' if fill == 2 else f'_{fill}'), PEN + heap, {'side': 'manure_pen_side', 'fill': 'manure_pen_fill'})
block_model('tanning_pit', [*round_ring(0, 16, 0, 10, bottom='side'), *round_solid(2, 14, 1, 2, {'up': 'top', 'down': 'side'}),
                            pole([3, 1.5, 7.5], [4.5, 16, 9], 'y', rotation=('z', -22.5, [4, 2, 8]))],
            {'side': 'tanning_pit_side', 'inner': 'tanning_pit_inner', 'top': 'tanning_pit_top', 'pole': POLE})

# hand loom: uprights on feet, cloth beam, heddle; the warp and the finished cloth follow `fill`
LOOM = [pole([x, 0, 7], [x + 2, 16, 9], 'y') for x in (0.5, 13.5)] + [pole([x, 0, 3], [x + 2, 1.5, 7], 'z') for x in (0.5, 13.5)] + \
       [pole([x, 0, 9], [x + 2, 1.5, 13], 'z') for x in (0.5, 13.5)] + [pole([0, 13.5, 6.5], [16, 15.5, 9.5], 'x'), pole([0, 2, 6.5], [16, 4, 9.5], 'x'),
                                                                         pole([1.5, 9.5, 5.5], [14.5, 10.5, 6.5], 'x')]
for fill in range(5):
    cloth = [cuboid([3, 4, 7.6], [13, 4 + 2.25 * fill, 8.4], 'cloth')] if fill else []
    warp = [plane([3, 4, 8], [13, 13.5, 8], 'warp')] if 0 < fill < 4 else []
    block_model('hand_loom' + (f'_{fill}' if fill else ''), LOOM + cloth + warp,
                {'pole': POLE, 'cloth': 'hand_loom_cloth', 'warp': 'hand_loom_warp'}, render_type=CUTOUT)

# wedge press: a slotted log on a cradle; seed bags fill the slot, the wedges go down with them, oil runs into the bowl
LOG = {'side': 'log', 'end': 'log', 'east': 'cut', 'west': 'cut'}
CUTS = {'east': [2, 2, 14, 13], 'west': [2, 2, 14, 13]}
PRESS = [cuboid([0, 3, 3], [4, 14, 13], LOG, uv=CUTS), cuboid([12, 3, 3], [16, 14, 13], LOG, uv=CUTS), cuboid([4, 3, 3], [12, 5, 13], LOG),
         cuboid([4, 5, 11], [12, 12, 13], LOG), cuboid([4, 5, 3], [12, 8, 5], LOG),
         *[cuboid([x, 0, 4], [x + 2, 3, 12], 'log') for x in (1, 13)], cuboid([7, 3.5, 2], [9, 4.5, 3], 'part', uv={'all': [8, 0, 10, 1]}),
         *ring(5.5, 0, 10.5, 3, 0, 2, 0.5, side='bowl', inner='bowl', top='bowl', bottom='bowl')]
for box in PRESS[-4:]:
    for face in box['faces'].values():
        face['uv'] = [0, 8, 5, 10]
BOWL_FLOOR = [cuboid([6, 0, 0.5], [10, 0.5, 2.5], {'up': 'part'}, uv={'all': [0, 12, 4, 14]})]
for fill in range(5):
    bags = [cuboid([4 + 1.25 * i, 5, 5], [5 + 1.25 * i, 11, 11], 'part', uv={'side': [0, 0, 8, 8], 'end': [0, 0, 2, 8]}) for i in range(fill)]
    left = 4 + 1.25 * fill
    down = [0, 0.5, 1, 1.5, 4][fill]
    wedges = [cuboid([left + 0.25 + 1.75 * i, 5 + (4 - down) * (1 - 0.4 * i), 7 - 2 * (i % 2)], [left + 1.5 + 1.75 * i, 15.5 - down * (1 - 0.3 * i), 9 + 2 * (i % 2)], 'part',
                     uv={'side': [8, 0, 12, 8], 'end': [12, 0, 16, 4]}) for i in range(2 if fill else 1)]
    oil = [cuboid([6, 0.5, 0.5], [10, 1.6, 2.5], {'up': 'part'}, uv={'all': [8, 8, 12, 10]}),
           cuboid([7.5, 1.5, 2], [8.5, 3.5, 2.4], 'part', uv={'all': [8, 8, 9, 10]})] if fill == 4 else BOWL_FLOOR
    block_model('oil_press' + (f'_{fill}' if fill else ''), PRESS + bags + wedges + oil,
                {'log': 'oil_press_log', 'cut': 'oil_press_end', 'part': 'oil_press_parts', 'bowl': 'oil_press_parts'}, particle='oil_press_log')
for name in ['hand_loom', 'oil_press']:
    variants(name, {f'facing={facing},fill={fill}': (name + (f'_{fill}' if fill else ''), turn)
                    for facing, turn in FACING_FLAT.items() for fill in range(5)})

# lights: a saucer lamp with a pinched spout, a candle on a dish
SAUCER = {'side': [0, 0, 6, 3], 'end': [8, 0, 16, 8]}
LAMP = [cuboid([5.5, 0, 5.5], [10.5, 1, 10.5], 'lamp', uv=SAUCER), *round_solid(4.5, 11.5, 1, 2, 'lamp', cut=2, uv=SAUCER),
        *ring(4.5, 4.5, 11.5, 11.5, 2, 3.5, 1, side='lamp', inner='lamp', top='lamp', bottom='lamp'),
        cuboid([7, 2, 3], [9, 3, 4.5], 'lamp', uv={'all': [0, 0, 2, 2]})]
for box in LAMP[-5:-1]:
    for face in box['faces'].values():
        face['uv'] = [0, 0, 7, 1.5]
OIL = cuboid([5.5, 2, 5.5], [10.5, 2.75, 10.5], {'up': 'lamp'}, uv={'all': [0, 8, 6, 14]})
block_model('oil_lamp', LAMP + [cuboid([7.5, 2.75, 3.5], [8.5, 3.6, 6.5], 'lamp', uv={'all': [6, 8, 8, 10]})], {'lamp': 'oil_lamp'})
block_model('oil_lamp_lit', LAMP + [OIL, cuboid([7.5, 2.75, 3.5], [8.5, 3.6, 6.5], 'lamp', uv={'all': [6, 10, 8, 12]}),
                                    *flame(8, 3.8, 3.2, 7.7, 'flame', width=4, u=(5, 11), v=(5, 15))], {'lamp': 'oil_lamp', 'flame': 'lamp_flame'}, render_type=CUTOUT)
variants('oil_lamp', {'lit=false': ('oil_lamp', {}), 'lit=true': ('oil_lamp_lit', {})})
block_model('tallow_candle', [
    cuboid([5, 0, 5], [11, 1, 11], 'wax', uv={'side': [8, 0, 14, 1], 'end': [8, 2, 16, 10]}), cuboid([6.5, 1, 6.5], [9.5, 7, 9.5], 'wax', uv={
        'side': [0, 0, 4, 7], 'end': [4, 0, 8, 4]}), cuboid([9.5, 1, 7.5], [10, 4, 8.5], 'wax', uv={'all': [0, 4, 1, 7]}),
    cuboid([6, 1, 7], [6.5, 5, 8], 'wax', uv={'all': [2, 3, 3, 7]}), cuboid([7.75, 7, 7.75], [8.25, 8, 8.25], 'wax', uv={'all': [4, 4, 5, 6]}),
    *flame(8, 8, 7.4, 12.4, 'flame', width=4, u=(5, 11), v=(5, 15))], {'wax': 'tallow_candle', 'flame': 'lamp_flame'}, render_type=CUTOUT)

for name in ['quern', 'bark_box', 'wicker_basket', 'clay_pot', 'tanning_pit', 'tallow_candle']:
    one_state(name)
# The far end of the trough is the manger: the hay in it is as high as the days it will last (PenBlock.FODDER).
MANGER = {1: [([2, 1, 2], [14, 3, 5])], 2: [([2, 1, 2], [14, 6, 5]), ([3, 6, 2.5], [9, 7.5, 4.5])],
          3: [([2, 1, 2], [14, 7, 6]), ([2.5, 7, 2], [13, 10, 5.5]), ([4, 10, 2.5], [11, 12, 5])]}
for days, heap in MANGER.items():
    write(f'assets/trtr/models/block/manure_pen_fodder_{days}.json', {
        'parent': 'minecraft:block/block', 'textures': {'hay': 'minecraft:block/hay_block_side', 'particle': 'minecraft:block/hay_block_side'},
        'elements': [{'from': lo, 'to': hi, 'faces': {face: {'texture': '#hay'} for face in ('up', 'north', 'south', 'east', 'west')}} for lo, hi in heap]})
(ROOT / 'assets/trtr/models/block/manure_pen_fodder.json').unlink(missing_ok=True)
write('assets/trtr/blockstates/manure_pen.json', {'multipart': [
    *[{'when': {'fill': str(fill)}, 'apply': {'model': 'trtr:block/manure_pen' + ('' if fill == 2 else f'_{fill}')}} for fill in range(3)],
    *[{'when': {'fodder': str(days)}, 'apply': {'model': f'trtr:block/manure_pen_fodder_{days}'}} for days in MANGER]]})

# What the pot and the pit hold. The pit's liquor is tinted by the block colour handler from `liquor`.
surface_model('clay_pot_water', [5, 10.2, 5], [11, 10.2, 11], 'look/water')
surface_model('clay_pot_food', [5, 10.5, 5], [11, 10.5, 11], 'look/stew')
block_model('clay_pot_steamer', [*round_ring(4, 12, 11, 15, 1, 2, bottom='side'), cuboid([5, 14, 5], [11, 14.5, 11], {'up': 'lid', 'down': 'lid'})],
            {'side': 'clay_pot_side', 'inner': 'clay_pot_inner', 'top': 'clay_pot_top', 'lid': 'look/steamer_top'}, particle='clay_pot_side')
overlay_states('clay_pot', [({'contents': '1'}, 'clay_pot_water'), ({'contents': '2'}, 'clay_pot_food'),
                            ({'steamer': 'true'}, 'clay_pot_steamer')])
surface_model('tanning_pit_liquor', [2, 8, 2], [14, 8, 14], 'look/liquid', tint=0)
surface_model('tanning_pit_hides', [3, 8.2, 3], [13, 8.2, 13], 'look/hides', cutout=True)
overlay_states('tanning_pit', [({'liquor': 'water|lime|bark|alum|chrome'}, 'tanning_pit_liquor'), ({'hides': 'true'}, 'tanning_pit_hides')])

# ---- docs/020 gaps. Outlines, properties and collision are those of com.trtr.life.LifeGaps; textures by paint_gaps_early_textures.py.
def turned(elements):
    """The same boxes on the other three sides: quarter turns about the middle of the block."""
    result, following = list(elements), {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north', 'up': 'up', 'down': 'down'}
    for _ in range(3):
        elements = [{**e, 'from': [16 - e['to'][2], e['from'][1], e['from'][0]], 'to': [16 - e['from'][2], e['to'][1], e['to'][0]],
                     'faces': {following[face]: dict(info) for face, info in e['faces'].items()},
                     **({'rotation': {**e['rotation'], 'origin': [16 - e['rotation']['origin'][2], e['rotation']['origin'][1], e['rotation']['origin'][0]]}}
                        if 'rotation' in e else {})} for e in elements]
        result += elements
    return result


# threshing floor: beaten earth with loose straw on it
tex('threshing_floor', 'Beaten earth floor, pale and smooth, with fine cracks and a few trodden husks.')
tex('threshing_floor_side', 'The edge of the floor: pale beaten crust in the top two rows, darker packed earth under it.')
tex('threshing_floor_straw', 'Loose straws and a few kernels on a transparent background.')
block_model('threshing_floor', [
    cuboid([0, 0, 0], [16, 2, 16], {'up': 'floor', 'down': 'side', 'side': 'side'}, uv={'side': [0, 0, 16, 2]}),
    plane([0, 2.05, 0], [16, 2.05, 16], 'straw', faces=('up',)),
    *[cuboid([x, 2, z], [x + length, 2.5, z + 0.6], 'stalk', uv={'all': [6, 1, 6 + length, 2]}, rotation=('y', angle, [x, 2, z]))
      for x, z, length, angle in [(2, 4, 6, 22.5), (9, 6, 5, -22.5), (4, 12, 7, 0), (10, 13, 4, 45)]]],
    {'floor': 'threshing_floor', 'side': 'threshing_floor_side', 'straw': 'threshing_floor_straw', 'stalk': 'grass_bed'},
    particle='threshing_floor', render_type=CUTOUT)
one_state('threshing_floor')

# fish weir: hurdles between stakes; the gap in each side narrows inward, and the catch lies on a raised basket floor
tex('fish_weir', 'Four peeled stakes side by side, four pixels each, wet and dark at the foot.')
tex('fish_weir_wattle', 'Withes woven in and out between thin uprights, with gaps (transparent background).')
tex('fish_weir_fish', 'A small river fish: its side at (0,0)-(6,2), its back at (0,2)-(6,4), the tail at (6,0)-(8,3).')


def stake(x, z, height, size, column):
    return cuboid([x, 0, z], [x + size, height, z + size], 'stake',
                  uv={'side': [4 * column + 1, 16 - height, 4 * column + 1 + min(2, size), 16], 'end': [4 * column + 1, 0, 4 * column + 3, 2]})


HURDLE = [stake(1, 1, 14, 2, 0), stake(5.2, 1.4, 12, 1.4, 1), stake(9.4, 1.4, 12.5, 1.4, 2),
          plane([3, 1, 2.1], [6, 10, 2.1], 'wattle'), plane([10, 1, 2.1], [13, 10, 2.1], 'wattle'),
          plane([6, 1, 2.1], [8.2, 9, 2.1], 'wattle', rotation=('y', -45, [6, 0, 2.1])),
          plane([7.8, 1, 2.1], [10, 9, 2.1], 'wattle', rotation=('y', 45, [10, 0, 2.1])),
          cuboid([3, 10.6, 1.6], [13, 11.4, 2.6], 'stake', uv={'all': [5, 3, 6, 13]}, turn={'side': 90, 'end': 90})]
CATCH = [(4, 5, 22.5, 6), (5.5, 9.5, -22.5, 6), (3.5, 7.5, 0, 6.8), (5, 6.5, 45, 8.2)]
for fish in range(5):
    catch = []
    for x, z, angle, y in CATCH[:fish]:
        spin = ('y', angle, [x + 3, y, z + 1])
        catch += [cuboid([x, y, z], [x + 6, y + 2, z + 2], 'fish', rotation=spin,
                         uv={'up': [0, 2, 6, 4], 'down': [0, 1, 6, 2], 'north': [6, 0, 0, 2], 'south': [0, 0, 6, 2], 'side': [0, 0, 1, 2]}),
                  plane([x + 6, y - 0.2, z + 1], [x + 8, y + 2.6, z + 1], 'fish', uv={'north': [8, 0, 6, 3], 'south': [6, 0, 8, 3]}, rotation=spin)]
    block_model('fish_weir' + (f'_{fish}' if fish else ''), turned(HURDLE) + [plane([2, 5.9, 2], [14, 5.9, 14], 'wattle')] + catch,
                {'stake': 'fish_weir', 'wattle': 'fish_weir_wattle', 'fish': 'fish_weir_fish'}, particle='fish_weir', render_type=CUTOUT)
variants('fish_weir', {f'fish={fish}': ('fish_weir' + (f'_{fish}' if fish else ''), {}) for fish in range(5)})

# channels: a trough with a low sill in the middle of each side, so that the water runs on from one to the next
for name, outer, inner in [('irrigation_channel', 'Dug earth, damp and dark brown, with roots and pebbles; crumbled at the top.',
                            'The bed of the channel: smooth wet mud with a few pebbles.'),
                           ('lined_irrigation_channel', 'Smooth off-white tabby with shell specks and a pressed edge along the top.',
                            'The lining inside: the same tabby, with a darker waterline and a green tinge below it.')]:
    tex(name, outer)
    tex(name + '_inner', inner)
    bank = [cuboid([0, 3, 0], [5, 10, 2], {'south': 'inner', 'side': 'side', 'end': 'side'}),
            cuboid([11, 3, 0], [14, 10, 2], {'south': 'inner', 'side': 'side', 'end': 'side'}),
            cuboid([5, 3, 0], [11, 7, 2], {'south': 'inner', 'side': 'side', 'up': 'inner'})]
    trough = [cuboid([0, 0, 0], [16, 3, 16], {'up': 'inner' if name == 'irrigation_channel' else 'side', 'down': 'side', 'side': 'side'}), *turned(bank)]
    if name == 'irrigation_channel':  # clods thrown up on the bank
        trough += [cuboid(a, b, 'side') for a, b in [([1, 10, 0.3], [3.5, 10.7, 1.8]), ([14.2, 10, 11.5], [15.8, 10.8, 14]), ([12, 10, 14.3], [13.5, 10.5, 15.7])]]
    skins = {'side': name, 'inner': name + '_inner', 'water': 'look/water'}
    block_model(name, trough, skins)
    stream = [cuboid([2, 6, 2], [14, 8, 14], {'up': 'water'}), *turned([cuboid([5, 7, 0], [11, 8, 2], {'up': 'water', 'north': 'water'})])]
    block_model(name + '_wet', trough + stream, skins)
    variants(name, {f'reach={reach}': (name + ('_wet' if reach else ''), {}) for reach in range(16)})

# spinning wheel: the great wheel between two uprights on a bench, a driving cord to the spindle in front
WOOD = 'spinning_wheel'
tex(WOOD, 'Turned pale wood, fine straight grain with darker lines: bench, legs, rim and spokes of the spinning wheel.')
wheel = Machine(WOOD)
wheel.box(5, 3, 1, 11, 4.5, 15.5, WOOD)
for x in (4.5, 10):
    for z, angle in ((2, 22.5), (13, -22.5)):
        wheel.box(x, 0, z, x + 1.5, 4, z + 1.5, WOOD, rot=('x', angle, (x, 4, z + 0.75)))
for x in (5.25, 9.5):  # uprights of the wheel, head posts of the spindle
    wheel.box(x, 4.5, 9.75, x + 1.25, 10.5, 11.25, WOOD).box(x, 4.5, 2, x + 1.25, 9, 3.25, WOOD)
wheel.wheel('x', 9.5, 10.5, 5.2, 7.25, 8.75, WOOD, rim=1, hub=1.1, arm=0.7, n=8)
wheel.box(4.5, 9.1, 10.1, 11.5, 9.9, 10.9, 'trim:wrought')
wheel.box(3, 7.8, 2.3, 12, 8.4, 2.9, 'trim:wrought').cyl('x', 8.1, 2.6, 1.3, 3.25, 5, 'hand_loom_cloth').cyl('x', 8.1, 2.6, 0.9, 7.4, 8.6, WOOD)
wheel.box(7.85, 7.3, 2.6, 8.15, 7.5, 10.2, 'trim:rope', rot=('x', 22.5, (8, 7.4, 2.6)))
wheel.box(7.85, 9, 2.4, 8.15, 9.2, 8.8, 'trim:rope', rot=('x', -45, (8, 9.1, 2.4)))
wheel.box(10.75, 4.5, 5, 11.25, 13, 5.5, WOOD).cyl('y', 11, 5.25, 1.6, 9.5, 13.5, 'hand_loom_cloth').cyl('y', 11, 5.25, 1, 13.5, 14.5, 'hand_loom_cloth')
wheel.write('spinning_wheel')
facing_state('spinning_wheel')

# ice box: a double-walled chest with a felt seal under the lid, a rope handle, and frost creeping out of the joint
tex('ice_box_side', 'Thick upright planks with a grey felt seal in rows 7-8 and two battens; frost in the seams.')
tex('ice_box_top', 'A plank lid with two battens, rimmed with frost.')
tex('ice_box_frost', 'Rime and short icicles hanging from the top edge, three rows deep (transparent background).')
block_model('ice_box', [
    cuboid([1.5, 0.5, 1.5], [14.5, 8, 14.5], 'side'), cuboid([2, 8, 2], [14, 9, 14], {'side': 'side'}),
    *[cuboid([x, 0, z], [x + 2, 8, z + 2], 'side', uv={'side': [4, 8, 6, 16], 'end': [4, 8, 6, 10]}) for x in (1, 13) for z in (1, 13)],
    cuboid([1, 9, 1], [15, 11, 15], {'up': 'top', 'down': 'top', 'side': 'top'}, uv={'side': [1, 14, 15, 16]}),
    *turned([plane([1, 6, 0.95], [15, 9, 0.95], 'frost', uv={'all': [1, 0, 15, 3]})]),
    *[cuboid([x, 11, 7.5], [x + 1, 12, 8.5], 'rope', uv={'all': [12, 12, 13, 13]}) for x in (5, 10)],
    cuboid([5, 12, 7.5], [11, 12.8, 8.5], 'rope', uv={'all': [12, 12, 16, 13]})],
    {'side': 'ice_box_side', 'top': 'ice_box_top', 'frost': 'ice_box_frost', 'rope': 'fire/trim'}, render_type=CUTOUT)
one_state('ice_box')

# bedroll: a hide laid fur up, a second one folded back over it, the head end (north) rolled into a pillow
tex('bedroll', 'Brown fur, short tufts lying towards the foot end.')
tex('bedroll_skin', 'The flesh side of the hide: pale tan leather with a stitched seam down the middle.')
tex('bedroll_ends', 'The end of the rolled hide, eight by eight pixels: a spiral of fur and pale skin.')
FUR = {'side': [0, 4, 16, 5.5]}
block_model('bedroll', [
    cuboid([0.5, 0, 0.5], [15.5, 1.4, 15.7], {'up': 'fur', 'down': 'skin', 'side': 'fur'}, uv=FUR),
    cuboid([1, 1.4, 7.5], [15, 2.4, 15.5], {'up': 'skin', 'side': 'fur'}, uv=FUR),
    cuboid([0.8, 1.4, 5.5], [15.2, 2.9, 8], {'up': 'fur', 'side': 'fur'}, uv=FUR),
    *[cuboid(a, b, {'east': 'ends', 'west': 'ends', 'all': 'fur'}, uv={'east': ends, 'west': ends})
      for a, b, ends in [([1.5, 1.4, 1], [14.5, 4.4, 4], [1, 1, 7, 7]), ([1.55, 1.9, 0.5], [14.45, 3.9, 4.5], [0, 2, 8, 6])]],
    *[cuboid([x, 1.3, 0.35], [x + 1, 4.55, 4.65], 'strap', uv={'all': [0, 12, 1, 16]}) for x in (4, 11)]],
    {'fur': 'bedroll', 'skin': 'bedroll_skin', 'ends': 'bedroll_ends', 'strap': 'fire/trim'}, particle='bedroll')
variants('bedroll', {f'facing={facing},occupied={occupied}': ('bedroll', turn) for facing, turn in FACING_FLAT.items()
                     for occupied in ['true', 'false']})

# salt lick: a pressed block, its edges gone and tongue-worn hollows in the top and the sides
tex('salt_lick', 'Coarse grey-white rock salt, pressed: big pale grains, a few rusty mineral specks.')
tex('salt_lick_worn', 'The same salt licked smooth: soft pale streaks, slightly glassy.')
lick = Solid(salt={'*': 'salt_lick', 'in': 'salt_lick_worn'}).fill(0, 0, 0, 16, 16, 16, 'salt')
for n, (low, high) in enumerate([(0, 1), (15, 16)]):
    for m, (near, far) in enumerate([(0, 1), (15, 16)]):
        lick.carve(low, 0, near, high, 16, far)  # the upright edges
    lick.carve(low, 15, 0, high, 16, 16).carve(0, 15, low, 16, 16, high)  # and those of the top
for cx, cz, radius, depth in [(6, 7, 5.2, 1), (5.5, 6.5, 4, 2), (5, 6, 2.6, 3), (11.5, 12, 3, 1), (12, 12, 1.8, 2)]:
    for x0, z0, x1, z1 in lick.disc(cx, cz, radius):
        lick.carve(x0, 16 - depth, z0, x1, 16, z1)
for c0, r0, c1, r1, depth in [(3, 5, 11, 12, 1), (4, 4, 10, 13, 1), (5, 6, 10, 11, 2)]:  # north, and the same turned to the east and west
    lick.carve(c0, 16 - r1, 0, c1, 16 - r0, depth).carve(16 - depth, 15 - r1, c0 + 2, 16, 15 - r0, c1 + 2).carve(0, 17 - r1, c0 - 1, depth, 17 - r0, c1 - 1)
Machine('salt_lick').add(lick).write('salt_lick')
one_state('salt_lick')

# ---- the field, the meadow and the stack (com.trtr.life.FieldStake, DrainTileBlock, LifeGaps.SluiceGateBlock, HayBaleBlock, LatrineBlock);
# textures by paint_field_textures.py
TALLY = {'north': [0, 0, 10, 8], 'south': [0, 0, 10, 8], 'up': [0, 14, 10, 15], 'down': [0, 14, 10, 15], 'east': [10, 0, 11, 8], 'west': [10, 0, 11, 8]}
block_model('field_stake', [cuboid([7, 0, 7.5], [9, 14, 9], 'wood', uv={'side': [12, 0, 14, 14], 'end': [12, 0, 14, 2]}),
                            cuboid([3, 7, 6.5], [13, 15, 7.5], 'wood', uv=TALLY)], {'wood': 'field_stake'})
one_state('field_stake')

block_model('drain_tile', [cuboid([0, 0, 0], [16, 16, 16], {'side': 'side', 'up': 'top', 'down': 'bed'})],
            {'side': 'drain_tile_side', 'top': 'drain_tile_top', 'bed': 'minecraft:block/gravel'})
one_state('drain_tile')

# sluice: a lined box in the run of a channel, a board on each side sliding between corner posts; up it lets the water through
SLUICE = [cuboid([0, 0, 0], [16, 3, 16], 'lining'), *[cuboid([x, 3, z], [x + 2, 16, z + 2], 'post') for x in (0, 14) for z in (0, 14)]]


def sluice(name, lift, water):
    boards = turned([cuboid([2, 3 + lift, 0.5], [14, 10 + lift, 1.5], 'board', uv={'side': [2, 2, 14, 9]}),
                     cuboid([7, 10 + lift, 0.5], [9, 10.5 + lift, 1.5], 'board')])
    stream = [cuboid([1, 6, 1], [15, 8, 15], {'up': 'water'})] if water else []
    block_model(name, SLUICE + boards + stream, {'lining': 'lined_irrigation_channel', 'post': 'mech_oak_boards', 'board': 'mech_wet_boards', 'water': 'look/water'})


sluice('sluice_gate', 0, False)
sluice('sluice_gate_open', 5.5, False)
sluice('sluice_gate_open_wet', 5.5, True)
variants('sluice_gate', {f'open={up},powered={powered},reach={reach}': ('sluice_gate' + ('' if up == 'false' else '_open_wet' if reach else '_open'), {})
                         for up in ('true', 'false') for powered in ('true', 'false') for reach in range(16)})

# latrine: a plank seat over a tub; what is in it rises towards the hole
SEAT = [*ring(0, 0, 16, 16, 0, 7, 1, inner='plank', side='plank', top='plank', bottom='plank'), cuboid([1, 0, 1], [15, 0.5, 15], 'plank'),
        cuboid([0, 7, 0], [16, 8, 5], 'plank'), cuboid([0, 7, 11], [16, 8, 16], 'plank'), cuboid([0, 7, 5], [5, 8, 11], 'plank'), cuboid([11, 7, 5], [16, 8, 11], 'plank')]
for fill, depth in enumerate((None, 3, 5.5)):
    block_model('latrine' + (f'_{fill}' if fill else ''), SEAT + ([cuboid([1, 0.5, 1], [15, depth, 15], {'up': 'dung'})] if depth else []),
                {'plank': 'minecraft:block/spruce_planks', 'dung': 'manure_pen_fill'})
variants('latrine', {f'fill={fill}': ('latrine' + (f'_{fill}' if fill else ''), {}) for fill in range(3)})

LYING = {'y': {}, 'z': {'x': 90}, 'x': {'x': 90, 'y': 90}}
for skin in ('hay_bale', 'hay_bale_damp', 'mouldy_hay'):
    write(f'assets/trtr/models/block/{skin}.json', {'parent': 'minecraft:block/cube_column', 'textures': {'side': f'trtr:block/{skin}_side', 'end': f'trtr:block/{skin}_end'}})
variants('hay_bale', {f'axis={axis},damp={damp}': ('hay_bale' + ('_damp' if damp == 'true' else ''), turn) for axis, turn in LYING.items() for damp in ('true', 'false')})
variants('mouldy_hay', {f'axis={axis}': ('mouldy_hay', turn) for axis, turn in LYING.items()})

BLOCK_ITEMS = ['field_stake', 'drain_tile', 'sluice_gate', 'latrine', 'hay_bale', 'mouldy_hay', 'threshing_floor', 'fish_weir', 'irrigation_channel', 'lined_irrigation_channel', 'spinning_wheel', 'ice_box',
               'bedroll', 'salt_lick', 'quern', 'bark_box', 'wicker_basket', 'boiling_pit', 'lean_to', 'grass_bed', 'meat_rack', 'clay_pot',
               'brick_oven', 'manure_pen', 'tanning_pit', 'hand_loom', 'oil_press', 'oil_lamp', 'tallow_candle']
SHOWN = {'field_stake': display(1.1, 0), 'latrine': display(1.05, 3), 'threshing_floor': display(1, 3.5), 'bedroll': display(1.05, 3), 'quern': display(1.1, 2), 'clay_pot': display(1.3, 2), 'manure_pen': display(1.05, 3), 'oil_lamp': display(1.9, 6),
         'tallow_candle': display(1.6, 3), 'grass_bed': display(1.05, 3), 'bark_box': display(1.1, 1.5), 'boiling_pit': display(1.05, 2.5)}
for name in BLOCK_ITEMS:
    block_item(name, shown=SHOWN.get(name))
    drops_self(name)

# ---- crops: four growth textures each, vanilla cross-hatched crop model
CROPS = {
    'barley': 'barley: like wheat but shorter, with long bristly awns; ripe stage straw-yellow',
    'bean': 'bean: a low bushy plant with trifoliate leaves; ripe stage hung with green-brown pods',
    'flax': 'flax: thin upright stems with narrow leaves; ripe stage topped with small blue flowers and round seed bolls',
    'hemp': 'hemp: tall stems with fingered serrated leaves; ripe stage full height with seed heads',
    'gourd_vine': 'gourd vine: a sprawling vine with broad leaves; ripe stage carries one tan bottle gourd',
}
CROPS.update({
    'rice': 'rice: bright green tufts standing in water; ripe stage golden, heads bowed',
    'cotton': 'cotton: a branching shrub with lobed leaves; ripe stage dotted with open white bolls',
    'millet': 'millet: thin grassy stalks; ripe stage with heavy drooping yellow seed heads',
    'rapeseed': 'rapeseed: leafy stalks; ripe stage a mass of small bright yellow flowers',
    'sesame': 'sesame: a slender upright plant with pale tubular flowers; ripe stage with rows of seed pods up the stem',
    'sugar_beet': 'sugar beet: a rosette of large crinkled leaves; ripe stage with the white root shouldering out of the soil',
})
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

# Rice yields most (docs/020 crop table); millet little but it asks little of the soil.
block_loot('rice', [pool('rice'), counted('rice', 3, 5, ripe('rice'))])
block_loot('cotton', [pool('cotton_seeds'), counted('cotton_fiber', 2, 3, ripe('cotton')), counted('cotton_seeds', 0, 1, ripe('cotton'))])
block_loot('millet', [pool('millet'), counted('millet', 1, 2, ripe('millet'))])
block_loot('rapeseed', [pool('rapeseed'), counted('rapeseed', 2, 3, ripe('rapeseed'))])
block_loot('sesame', [pool('sesame'), counted('sesame', 1, 3, ripe('sesame'))])
block_loot('sugar_beet', [pool('sugar_beet'), counted('sugar_beet', 1, 2, ripe('sugar_beet'))])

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
shaped('wicker_basket', ['WW', 'WW'], {'W': '#trtr:withes'})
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
# The vanilla recipes themselves (and bread) are listed in disabled_recipes/progression.json.
shaped('bow', [' SN', 'S N', ' SN'], {'S': STICK, 'N': 'sinew'}, output='minecraft:bow')
shaped('arrow', ['A', 'S', 'F'], {'A': 'arrowhead', 'S': STICK, 'F': 'minecraft:feather'}, output='minecraft:arrow', count=2)
unlock('bow', 'sinew')
unlock('arrow', 'arrowhead')

# food
def mixed(name, ingredients, output=None, count=1, namespace='trtr', group=None):
    """Shapeless food: what ails the ingredients (rot, mercury) stays in the dish. See com.trtr.environment.MercuryTaint."""
    write(f'data/{namespace}/recipe/{name}.json', {
        'type': 'trtr:tainted_mixing', 'category': 'misc', **({'group': group} if group else {}), 'ingredients': [item(value) for value in ingredients],
        'result': {'id': ident(output or name), 'count': count}})


mixed('salted_meat', ['#trtr:raw_meat', 'salt'])
for mushroom in ('brown', 'red'):
    mixed(f'rabbit_stew_from_{mushroom}_mushroom', ['minecraft:baked_potato', 'minecraft:cooked_rabbit', 'minecraft:bowl', 'minecraft:carrot',
                                                   f'minecraft:{mushroom}_mushroom'], output='minecraft:rabbit_stew', namespace='minecraft', group='rabbit_stew')
shaped('raw_clay_pot', ['T T', 'TTT'], {'T': 'tempered_clay'})
shaped('raw_steamer', ['TTT', 'T T'], {'T': 'tempered_clay'})
shaped('meat_rack', ['SSS', 'R R'], {'S': STICK, 'R': 'rope'})
shaped('brick_oven', ['BBB', 'B B', 'BBB'], {'B': 'minecraft:brick'})
# Bread comes out of the brick oven, from flour.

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

# ---- docs/020 gaps
def cooked(name, source, output, seconds=30):
    write(f'data/trtr/recipe/{name}.json', {'type': 'trtr:tainted_cooking', 'category': 'food',
                                           'ingredient': {'item': source if ':' in source else 'trtr:' + source},
                                           'result': {'id': output if ':' in output else 'trtr:' + output},
                                           'experience': 0.1, 'cookingtime': seconds * 20})


shaped('flail', ['S', 'R', 'S'], {'S': STICK, 'R': 'rope'})
shaped('threshing_floor', ['GG', 'DD'], {'G': 'grass_bundle', 'D': 'minecraft:dirt'})
shapeless('bone_fish_hook', ['bone_needle', 'rope'])
shaped('fish_weir', ['SWS', 'SWS'], {'S': STICK, 'W': '#trtr:withes'})
shaped('irrigation_channel', ['D D', 'DDD'], {'D': 'minecraft:dirt'}, count=4)
shapeless('lined_irrigation_channel', ['irrigation_channel', 'tabby'])
shapeless('lined_irrigation_channel_piped', ['irrigation_channel', 'ceramic_pipe'], output='lined_irrigation_channel')
shapeless('sluice_gate', ['lined_irrigation_channel', PLANKS, PLANKS, STICK])
shapeless('drain_tile', ['ceramic_pipe', 'minecraft:gravel', 'minecraft:gravel'], count=2)   # short tiles laid end to end in a bed of gravel
shapeless('field_stake', [PLANKS, STICK, 'minecraft:charcoal'])
shaped('latrine', ['P P', 'PPP'], {'P': PLANKS})
shaped('hay_bale', ['FFF', 'FFF', 'FFF'], {'F': 'plant_fiber'})
shapeless('plant_fiber_from_hay_bale', ['hay_bale'], output='plant_fiber', count=9)
shaped('felt', ['WW', 'WW'], {'W': '#minecraft:wool'}, count=2)
shaped('canvas', ['CC', 'HH'], {'C': 'cloth', 'H': 'hemp_fiber'}, count=2)
shaped('asbestos_cloth', ['AA', 'AA'], {'A': '#trtr:materials/asbestos'})
shaped('spinning_wheel', ['SK', 'PP'], {'S': 'spindle', 'K': STICK, 'P': PLANKS})
mixed('butter', [MILK_PAIL], count=2)
mixed('cheese', [MILK_PAIL, 'salt'], count=2)
# Vanilla cake asks for three milk buckets, which need iron pails; the wooden ones do as well. Sour milk does not.
write('data/minecraft/recipe/cake.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['MMM', 'SES', 'WWW'],
    'key': {'M': MILK_PAIL, 'S': {'item': 'minecraft:sugar'}, 'E': {'item': 'minecraft:egg'}, 'W': {'item': 'minecraft:wheat'}},
    'result': {'id': 'minecraft:cake', 'count': 1}})

# The pail of milk is the wooden bucket with a white surface in it.
bucket = json.loads((ROOT / 'assets/trtr/models/item/wooden_bucket.json').read_text(encoding='utf-8'))
write('assets/trtr/models/item/wooden_milk_bucket.json', {'parent': 'minecraft:block/block', 'loader': 'neoforge:composite', 'gui_light': 'side',
    'textures': {'particle': 'trtr:block/wooden_bucket_side'}, 'children': {
        'pail': {'parent': 'trtr:block/wooden_bucket'}, 'milk': {'parent': 'trtr:block/wooden_bucket_liquid_2'}},
    'display': bucket['display']})
cooked('flatbread', 'flour', 'flatbread')
cooked('sugar_from_beet', 'sugar_beet', 'minecraft:sugar')
write('data/trtr/recipe/potting.json', {'type': 'trtr:potting', 'category': 'misc'})
write('data/trtr/recipe/frying.json', {'type': 'trtr:frying', 'category': 'misc'})
shaped('ice_box', ['PPP', 'PFP', 'PPP'], {'P': PLANKS, 'F': 'felt'})
shaped('bedroll', ['LL', 'GG'], {'L': 'minecraft:leather', 'G': 'grass_bundle'})
shaped('salt_lick', ['SS', 'SS'], {'S': 'salt'})
shapeless('obsidian_flake', ['minecraft:obsidian'])  # durable items do not stack: one flake a block
shapeless('copper_plough', ['wooden_plough', 'minecraft:copper_ingot'])
shapeless('iron_plough', ['wooden_plough', 'iron_plate'])
shaped('iron_sickle', ['BR', 'BS'], {'B': 'wrought_iron_bar', 'R': 'rope', 'S': STICK})
shapeless('filter_mask', ['cloth_mask', 'charcoal_powder', 'agricultural_lime'])
shapeless('waxed_apron', ['canvas', 'canvas', 'minecraft:honeycomb', 'rope'])
shapeless('goggles', ['glass_lens', 'glass_lens', 'minecraft:leather'])
# Uses the status table listed as missing: flax rope (three times what grass fibre gives), ochre-cured hide,
# fat-liquored tawed leather, tanned-leather belts, canvas bellows, an asbestos diaphragm.
shapeless('rope_from_flax', ['flax_fiber'], output='rope')
shapeless('leather_ochre_cured', ['scraped_hide', 'ochre'], output='minecraft:leather')
shapeless('tanned_leather_fat_liquored', ['tawed_leather', 'tallow'], output='tanned_leather')
shapeless('drive_belt_tanned', ['tanned_leather', 'tanned_leather', 'rope'], output='drive_belt', count=3)
shaped('bellows_canvas', ['CP', 'CK'], {'C': 'canvas', 'P': PLANKS, 'K': STICK}, output='bellows')
shaped('diaphragm_cell_asbestos', ['EAI', 'EAI', 'NN '], {'E': 'graphite_electrode', 'A': 'asbestos_cloth', 'I': 'minecraft:iron_ingot',
                                                         'N': 'porcelain_insulator'}, output='diaphragm_cell')
# Pitch glue sets the haft firmer than a lashing alone: re-hafted, +30% durability (sinew gives +20%).
for tool, (_, _, durability) in SINEW_TOOLS.items():
    shapeless(tool + '_glued', [tool, 'pitch_glue'], output=tool)
    with_components(tool + '_glued', {'minecraft:max_damage': round(durability * 1.3)})

GAP_UNLOCKS = {
    'flail': 'rope', 'threshing_floor': 'grass_bundle', 'bone_fish_hook': 'bone_needle', 'fish_weir': '#trtr:withes',
    'sluice_gate': 'irrigation_channel', 'drain_tile': 'ceramic_pipe', 'field_stake': 'wooden_plough', 'latrine': 'manure_pen',
    'hay_bale': 'flint_sickle', 'plant_fiber_from_hay_bale': 'hay_bale',
    'irrigation_channel': 'wooden_plough', 'lined_irrigation_channel': 'irrigation_channel',
    'lined_irrigation_channel_piped': 'irrigation_channel', 'felt': 'spindle', 'canvas': 'hemp_fiber',
    'asbestos_cloth': 'asbestos_fibre', 'spinning_wheel': 'spindle', 'butter': 'wooden_milk_bucket',
    'cheese': 'wooden_milk_bucket', 'potting': 'crock', 'frying': 'cast_iron_pot', 'ice_box': 'felt',
    'bedroll': 'minecraft:leather', 'salt_lick': 'salt', 'obsidian_flake': 'minecraft:obsidian',
    'copper_plough': 'wooden_plough', 'iron_plough': 'iron_plate', 'iron_sickle': 'wrought_iron_bar',
    'filter_mask': 'cloth_mask', 'waxed_apron': 'canvas', 'goggles': 'glass_lens', 'rope_from_flax': 'flax_fiber',
    'leather_ochre_cured': 'ochre', 'tanned_leather_fat_liquored': 'tawed_leather', 'drive_belt_tanned': 'tanned_leather',
    'bellows_canvas': 'canvas', 'diaphragm_cell_asbestos': 'asbestos_cloth',
}
for recipe, ingredient in GAP_UNLOCKS.items():
    unlock(recipe, ingredient)

UNLOCKS = {
    'pitch_glue': 'resin', 'flint_spear': 'spear_point', 'spear_thrower': 'minecraft:bone',
    'rough_stone_axe': 'loose_stone', 'quern': 'loose_stone', 'bark_box': 'bark', 'wicker_basket': '#trtr:withes',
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
# ---- docs/020 gaps
tag('item', 'hoes', ['trtr:iron_sickle'], 'minecraft')
tag('item', 'tanning_lime', ['trtr:agricultural_lime'])     # the lime generator adds limewash, putty and slaked lime
tag('item', 'oil_seeds', ['trtr:flax_seeds', 'trtr:rapeseed', 'trtr:sesame'])
tag('item', 'grain', ['minecraft:wheat', 'trtr:barley', 'trtr:millet', 'trtr:rice'])
tag('item', 'fodder', ['minecraft:hay_block', 'trtr:hay_bale', 'trtr:plant_fiber', 'minecraft:wheat', 'trtr:barley', 'trtr:millet', 'trtr:rice', 'trtr:threshed_grain',
                      'minecraft:wheat_seeds', 'minecraft:beetroot_seeds', 'minecraft:pumpkin_seeds', 'minecraft:melon_seeds', 'trtr:flax_seeds', 'trtr:hemp_seeds',
                      'trtr:bean', 'trtr:rapeseed', 'trtr:sesame', 'minecraft:carrot', 'minecraft:potato', 'minecraft:poisonous_potato', 'minecraft:beetroot', 'trtr:sugar_beet', 'trtr:wild_root',
                      'minecraft:pumpkin', 'minecraft:melon_slice', 'minecraft:melon', 'trtr:gourd'])   # every one of them is weighed in process.PlantMatter
tag('item', 'settler/not_tradeable', ['trtr:soil_sample', 'trtr:mouldy_hay'])   # a bag of somebody's field is worth nothing to anyone else, nor is hay gone bad
tag('block', 'machines/cold_store', ['trtr:ice_box'])   # a cold source while it holds ice, see cold.ColdRooms.coldSource
tag('item', 'cooked_meat', ['minecraft:cooked_beef', 'minecraft:cooked_porkchop', 'minecraft:cooked_mutton', 'minecraft:cooked_chicken',
                            'minecraft:cooked_rabbit', 'minecraft:cooked_cod', 'minecraft:cooked_salmon', 'trtr:fried_meat'])
tag('item', 'materials/asbestos', ['trtr:asbestos_fibre'])   # dug from geology's asbestos_vein; traders bring it as well
tag('item', 'protective/goggles', ['trtr:goggles'])
tag('block', 'mineable/axe', ['trtr:fish_weir', 'trtr:spinning_wheel', 'trtr:ice_box'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:field_stake', 'trtr:sluice_gate', 'trtr:latrine'], 'minecraft')
tag('block', 'mineable/hoe', ['trtr:hay_bale', 'trtr:mouldy_hay'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:threshing_floor', 'trtr:irrigation_channel', 'trtr:drain_tile'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:lined_irrigation_channel', 'trtr:salt_lick'], 'minecraft')
GAP_VALUES = {'wooden_milk_bucket': 0.5, 'rice': 0.3, 'cotton_seeds': 0.15, 'cotton_fiber': 0.3, 'millet': 0.2, 'rapeseed': 0.2, 'sesame': 0.25,
              'sugar_beet': 0.3, 'threshed_grain': 0.35, 'asbestos_fibre': 3.0, 'flatbread': 0.5, 'fried_meat': 1.5,
              'potted_meat': 2.5, 'obsidian_flake': 0.3, 'butter': 0.8, 'cheese': 1.0, 'felt': 1.0, 'goggles': 6.0,
              'copper_plough': 45.0, 'iron_plough': 15.0, 'iron_sickle': 26.0, 'filter_mask': 1.5, 'waxed_apron': 3.0}
write('data/trtr/trtr/economy/gaps_life.json', {'values': {f'trtr:{name}': {'0': value} for name, value in GAP_VALUES.items()}})
write('data/trtr/trtr/trader_goods/gaps_life.json', {'goods': [
    {'item': 'trtr:asbestos_fibre', 'count': 8}]})

# ---------------------------------------------------------------------------------------------------------
# Translations
# ---------------------------------------------------------------------------------------------------------
t = {}
for name, (zh, en, _) in ITEMS.items():
    t['item.trtr.' + name] = (zh, en)
t['item.trtr.wooden_milk_bucket'] = ('一木桶奶', 'Wooden Bucket of Milk')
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
    'message.trtr.udder_thin': ('瘦得没有奶了，先让它吃几天饱的', 'Too thin to give milk: let it eat its fill for some days'),
    'message.trtr.beast_thin': ('瘦得只剩骨架，先喂它几顿饱的', 'Skin and bones: feed it up first'),
    'message.trtr.udder_empty': ('刚挤过，奶是吃出来的，过些时候再来', 'Milked already. Milk is made of feed: come back later'),
    'message.trtr.field_stake_cleared': ('轮作的次序抹掉了', 'The rotation is wiped off'),
    'book.trtr.field_stake.title': ('田头牌  %s, %s', 'Field stake  %s, %s'),
    'book.trtr.field_stake.no_plan': ('没有排轮作。照次序拿种子点牌子，就排下了。', 'No rotation set. Touch the stake with one seed after another to set it.'),
    'book.trtr.field_stake.plan': ('轮作的次序', 'Rotation'),
    'book.trtr.field_stake.crop': ('第 %s～%s 天\n%s，%s 块地', 'Days %s to %s\n%s, %s plots'),
    'book.trtr.field_stake.strain': ('%s（%s）', '%s (%s)'),
    'book.trtr.field_stake.each': ('平均每块地收', 'From each plot'),
    'book.trtr.field_stake.leaf': ('%s：%s 块', '%s: %s'),
    'book.trtr.field_stake.fed': ('这一茬一共施了 氮 %s  磷 %s  钾 %s mol', 'Dressing for this crop: N %s  P %s  K %s mol'),
    'tooltip.trtr.strain': ('自己留的种：%s', 'Seed of your own saving: %s'),
    'strain.trtr.salt': ('叶上挂蜡粉', 'waxy, bluish leaves'), 'strain.trtr.cold': ('苗贴着地长', 'seedlings hugging the ground'),
    'strain.trtr.early': ('抽穗早', 'in ear early'), 'strain.trtr.yield': ('秆矮穗大', 'short straw, heavy ears'),
    'message.trtr.pen_no_animals': ('附近没有牲畜', 'No livestock nearby'),
    'message.trtr.pen_nothing_yet': ('还没攒下粪肥', 'No manure has built up yet'),
    'message.trtr.pen_no_fodder': ('槽里没有草料，牲口没东西吃', 'The manger is empty: the animals have nothing to eat'),
    'message.trtr.pit_needs_bark': ('一池树皮液要 %s 块树皮', 'A bath of bark liquor takes %s pieces of bark'),
    'message.trtr.pit_needs_salt': ('明矾要配盐：另一只手拿盐', 'Alum needs salt: hold salt in the other hand'),
    # The tanning pit's own keys: `message.trtr.pit_water` belongs to the lime module's slaking pit.
    'message.trtr.tanning_pit_none': ('空池。先灌水', 'Empty. Fill it with water first'),
    'message.trtr.tanning_pit_water': ('清水。可脱灰；加石灰、树皮、明矾或铬盐配成鞣液',
                               'Clean water. Delimes hides; add lime, bark, alum or chrome salt to make a liquor'),
    'message.trtr.tanning_pit_lime': ('石灰浆：泡刮净的生皮 3 天', 'Lime slurry: soak scraped hides for 3 days'),
    'message.trtr.tanning_pit_bark': ('树皮液：泡脱灰皮 10 天', 'Bark liquor: soak delimed hides for 10 days'),
    'message.trtr.tanning_pit_chrome': ('铬盐液：泡脱灰皮 6 小时', 'Chrome liquor: soak delimed hides for 6 hours'),
    'message.trtr.tanning_pit_alum': ('矾液：泡脱灰皮 1 天', 'Alum liquor: soak delimed hides for 1 day'),
    'message.trtr.pit_soaking': ('还要泡 %s 天（蹲下取回）', '%s more day(s) to go (sneak to take them back)'),
    'message.trtr.ate_spoiled': ('这东西已经坏了', 'That had gone off'),
    'message.trtr.soil_assay': ('氮 %s  磷 %s  钾 %s mol/m²  pH %s  盐分 %s dS/m', 'N %s  P %s  K %s mol/m²  pH %s  salinity %s dS/m'),
    'message.trtr.soil_test': ('氮 %s  磷 %s  钾 %s mol/m²  pH %s', 'N %s  P %s  K %s mol/m²  pH %s'),
    'tooltip.trtr.soil_sample': ('蹲下拿锹对着耕地铲的。拿到化验台上，用一份化验试剂，数就写在袋子上', 'Dug by sneaking with a shovel on farmland. At the assay bench one dose of reagent puts the figures on the bag'),
    'gamerule.trtrSoilNumbers': ('空手摸土直接报地力的数', 'Feeling the soil gives its fertility in figures'),
    'gamerule.trtrSoilNumbers.description': ('关闭时空手只看得出土色、干湿和叶色，准数要铲土样到化验台化验。', 'When off, a bare hand tells only the colour of the soil, its moisture and the look of the leaves; figures come from a soil sample at the assay bench.'),
    'message.trtr.soil': ('氮 %s%%  磷 %s%%  钾 %s%%  pH %s', 'N %s%%  P %s%%  K %s%%  pH %s'),
    'message.trtr.already_burned': ('这块地已经烧过一次，再烧没有用', 'This ground was burned before; again does nothing'),
    # tooltips with values
    'tooltip.trtr.spoiled': ('已腐坏', 'Spoiled'),
    'tooltip.trtr.fresh_days': ('照这里的天气还能放 %s 天', 'Keeps %s more day(s) in this weather'),
    'tooltip.trtr.vessel_water': ('水 %s/%s mB', 'Water %s/%s mB'),
    'tooltip.trtr.ember_glowing': ('炭火还红着', 'The embers are still glowing'),
    'tooltip.trtr.grind_progress': ('已磨 %s%%', 'Ground %s%%'),
    'tooltip.trtr.fertilizer': ('氮 %s  磷 %s  钾 %s mol。一把撒开 %s 块耕地，各 pH %s', 'N %s  P %s  K %s mol. One cast covers %s plots, pH %s each'),
})
TOOLTIPS = {
    'sinew': ('代替绳绑工具，耐久多两成；做弓、缝皮', 'Lash tools with it instead of rope for a fifth more durability; bows and sewing'),
    'horn': ('压制剥片器：带在身上，打制燧石时可撤销一次', 'A pressure flaker: carry it to undo one flake while knapping'),
    'bark': ('刮刀给原木去皮时得到，七年的栎树萌条也剥得下。做盒、火种罐，泡鞣液', 'Comes off when a knife strips a log, or off seven-year oak coppice. Boxes, ember jars, tanning liquor'),
    'resin': ('蹲下用刮刀在云杉上割口，以后拿刀再割一刀，脂慢慢渗进杯里，空手取。一周上下割一刀最合算，割得太勤割面发灰，再割树就枯死',
               'Sneak and cut a spruce with a knife; cut it again with a knife and the resin seeps into the cup, to be taken by hand. '
               'A cut about once a week gives most; cut too often and the face goes grey, and then the tree dies'),
    'ochre': ('红沙和陶瓦里偶尔挖到。石磨盘碾成红颜料', 'Turns up in red sand and terracotta. Grind it on a quern for red pigment'),
    'withe': ('藤蔓和枯灌木上折的，也是一两年的树桩萌条。编筐用', 'Broken off vines and dead bushes, or cut from a stool a year or two after felling; for basketry'),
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
    'quern': ('拿着麦子、赭石、木炭、骨头右键来碾', 'Use wheat, ochre, charcoal or bone on it'),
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
    'brick_oven': ('三件面粉一个面包，添一份柴或炭，烤好后空手取。全麦粉、白面各烤一炉', 'Three measures of flour to a loaf; add one piece of wood or charcoal, take the bread when done. Wholemeal and white each in a batch of their own'),
    'flour': ('连皮磨的，一件麦子一件。三件烤一个面包，一件蒸一个饼；进筛粉箱分出白面、次粉、麸皮', 'Ground whole, one measure to a measure of wheat. Three bake a loaf, one steams a bun; a bolting chest parts it into white flour, middlings and bran'),
    'bean': ('豆不耗氮，反而养地：和粮食轮着种', 'Beans put nitrogen back: rotate them with grain'),
    'manure': ('粪槽里攒的。牲口吃了什么，里面就有什么', 'Collected from a manure trough. What the animals ate is what is in it'),
    'river_mud': ('挖掘棒从水下挖的', 'Dug from under water with a digging stick'),
    'wooden_plough': ('一次耕一行五格', 'Tills a row of five at once'),
    'flint_sickle': ('收一株成熟作物，周围一圈成熟的一起收。对着草地右键割干草', 'Reaping one ripe plant reaps the ripe ones around it. Use it on grass to mow hay'),
    'field_stake': ('插在地头，十六格以内的收成它都记着：种了什么、每块出多少、叶子什么样、施了什么。空手翻看；照次序拿种子点它，排下轮作',
                    'Set it at the edge of a field. It keeps the book of every harvest within sixteen blocks: what grew, how much a plot gave, how the leaves looked, what was spread. Empty hand to read; touch it with seeds in order to set a rotation'),
    'drain_tile': ('埋在田底下一格，一节接一节通到沟里、河里。四格之内的地，漏下去的水带着盐从这里走', 'Bury it one block under the field, tile to tile, out to a ditch or a river. From land within four blocks the seepage leaves by it and takes the salt along'),
    'sluice_gate': ('接在渠中间。右键起落闸板，红石也管得动：放下来，下游断水', 'Set it in the run of a channel. Use it, or wire it, to lift or drop the boards; down, the channel beyond runs dry'),
    'latrine': ('三十二格以内的人都用它。攒够了空手起，是一份好粪肥', 'Everyone within thirty-two blocks uses it. Empty it with a bare hand when it has filled: good manure'),
    'hay_bale': ('喂牲口的。淋雨的、挨着泥地的先发暗再发霉：苫个顶，底下垫木板', 'Feed for the cattle. What the rain wets and what sits on bare earth darkens, then moulds: give the stack a roof and a floor of boards'),
    'mouldy_hay': ('牲口不吃了。沤肥、撒在地里都行', 'No animal will eat it. Compost it or spread it on the land'),
    'manure_pen': ('放在牲畜旁边。拿干草、秸秆、谷物右键添料，吃进去多少出多少粪，空手收', 'Set it among livestock. Use hay, straw or grain on it to fill the manger; what they eat comes out as manure, empty hand to collect'),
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
GAP_TOOLTIPS = {
    'rice': ('只在水田里长：耕地要湿透，旁边一格要有水。产量最高', 'Grows only in a paddy: soaked farmland with water in the next block. The heaviest cropper'),
    'cotton_seeds': ('只在暖区长。棉花用纺锤、纺车纺成线', 'Grows only in warm country. Spin the lint on a spindle or wheel'),
    'millet': ('耐贫瘠，产量低但稳', 'Asks little of the soil: a light crop, but a sure one'),
    'rapeseed': ('四份进榨机出一份油', 'Four measures in the press give one of oil'),
    'sesame': ('四份进榨机出一份油', 'Four measures in the press give one of oil'),
    'sugar_beet': ('在篝火上熬成糖', 'Boil it down over a campfire for sugar'),
    'threshed_grain': ('打下来的麦粒，秸秆另给一束。上磨一件出一件粉', 'Wheat beaten from the ear, the straw apart. One measure of flour to a measure'),
    'flail': ('拿着它右键打谷场，另一只手拿谷物', 'Use on a threshing floor with grain in the other hand'),
    'threshing_floor': ('连枷在这里打谷：一次四份，另得秸秆。水力的捣矿机也能脱粒', 'Thresh here with a flail: four measures a swing, and straw. A water-driven stamp mill threshes too'),
    'bone_fish_hook': ('对着水右键垂钓', 'Use on water to fish'),
    'fish_weir': ('插在流水边上，鱼自己进来，至多攒四条，空手收', 'Set it beside flowing water; fish swim in, up to four. Empty hand to collect'),
    'irrigation_channel': ('从水边一格一格接出去，周围四格的耕地保持湿润。土渠渗漏，只引得出五格', 'Lay it out from water block by block; farmland within four blocks stays wet. Earth leaks: it carries five blocks'),
    'lined_irrigation_channel': ('三合土或陶管衬过，不渗：引得出十五格', 'Lined with tabby or ceramic pipe it does not leak: it carries fifteen blocks'),
    'felt': ('四团羊毛擀成。保温、密封垫', 'Rolled from four pieces of wool. Insulation and gaskets'),
    'canvas': ('麻布加厚。代皮做风箱，涂蜡做围裙', 'Heavy hemp cloth. Bellows without leather; waxed, an apron'),
    'asbestos_fibre': ('挖蛇纹岩里的石棉脉得到，行商也带。四份织成石棉布，织的时候戴口罩', 'Dug from asbestos veins in serpentinite; traders bring it too. Four weave into asbestos cloth; wear a mask when you do'),
    'asbestos_cloth': ('耐火；隔膜电解槽的隔膜', 'Fireproof; the diaphragm of a diaphragm cell'),
    'spinning_wheel': ('拿纤维右键：比纺锤多纺出一份', 'Use fibre on it: one more length than the spindle gives'),
    'wooden_milk_bucket': ('木桶对着成年的牛或山羊右键。能喝，做黄油和奶酪；天热几天就酸，酸了做不成东西', 'Use a wooden bucket on a grown cow or goat. Drink it or make butter and cheese. Warm weather sours it in days, and sour milk makes nothing'),
    'butter': ('一桶奶搅出两块，能放三十天', 'Two from a bucket of milk; keeps thirty days'),
    'cheese': ('一桶奶加一份盐出两块，能放一百二十天', 'Two from a bucket of milk and a measure of salt; keeps a hundred and twenty days'),
    'potted_meat': ('陶缸里一块熟肉封一层油脂，能放两百天；吃完还缸。别用铅釉的缸', 'Cooked meat under a cap of fat in a crock: keeps two hundred days, and the crock comes back. Not in a lead-glazed one'),
    'fried_meat': ('铁锅、生肉、油脂合成；锅不消耗', 'An iron pot, raw meat and fat; the pot is not used up'),
    'ice_box': ('九格。里面放着冰雪时，食物能放十倍久；冰在平原一天化一块，越热化得越快', 'Nine slots. With ice or snow inside, food keeps ten times as long; on the plains a block melts each day, faster where it is hot'),
    'bedroll': ('能睡，而且设重生点', 'Sleep on it, and it sets your spawn'),
    'salt_lick': ('放在圈里：五格内的牲畜繁殖冷却减半', 'Set it in the pen: livestock within five blocks breed again in half the time'),
    'obsidian_flake': ('比燧石锋利，刮皮削骨快一倍；很脆', 'Sharper than flint: scrapes and whittles twice as fast, and breaks sooner'),
    'copper_plough': ('一次耕七格；牵着牛马耕四倍', 'Tills seven blocks at once; four times that with an ox or horse on the lead'),
    'iron_plough': ('一次耕九格；牵着牛马耕四倍', 'Tills nine blocks at once; four times that with an ox or horse on the lead'),
    'iron_sickle': ('收一株，周围两圈成熟的一起收', 'Reaping one plant reaps the ripe ones two blocks around'),
    'filter_mask': ('戴在头上。挡酸性气体和氯，滤罐会用完；对一氧化碳无效', 'Worn on the head. Stops acid gases and chlorine until the canister is spent; useless against carbon monoxide'),
    'waxed_apron': ('穿在腿甲位。挡酸液溅出', 'Worn in the leggings slot. Stops acid splashes'),
    'goggles': ('戴在头上。看白热的炉火、电弧不晃瞎眼；打石头、加碱液时挡住溅起来的东西',
                'Worn on the head. Look into white-hot fires and arcs without being dazzled; keeps chips and lye out of your eyes'),
}
for name, values in GAP_TOOLTIPS.items():
    t['tooltip.trtr.' + name] = values
t['message.trtr.eye_glare'] = ('炉火刺得睁不开眼：戴护目镜再看', 'The glare blinds you: wear goggles to look into it')
t['message.trtr.eye_chip'] = ('石屑迸进了眼里', 'A chip of stone flies into your eye')
t['message.trtr.eye_lye'] = ('碱液溅进了眼里', 'Lye splashes into your eyes')
t['message.trtr.asbestos_dust'] = ('石棉的粉尘呛进了肺里：下回戴上口罩', 'Asbestos dust in your lungs: wear a mask next time')
assert set(GAP_TOOLTIPS) == {
    'rice', 'cotton_seeds', 'millet', 'rapeseed', 'sesame', 'sugar_beet', 'threshed_grain', 'flail', 'threshing_floor',
    'bone_fish_hook', 'fish_weir', 'irrigation_channel', 'lined_irrigation_channel', 'felt', 'canvas', 'asbestos_fibre',
    'asbestos_cloth', 'spinning_wheel', 'wooden_milk_bucket', 'butter', 'cheese', 'potted_meat', 'fried_meat', 'ice_box', 'bedroll', 'salt_lick',
    'obsidian_flake', 'copper_plough', 'iron_plough', 'iron_sickle', 'filter_mask', 'waxed_apron', 'goggles'}, \
    'keep GAP_TOOLTIPS in step with com.trtr.life.LifeGaps.DESCRIBED'
for name, values in TOOLTIPS.items():
    t['tooltip.trtr.' + name] = values
# ---- docs/020 final round (com.trtr.life.LifeFinal). Textures: texture_requests/final_early.md.
FINAL_ITEMS = {
    'bone_awl': ('骨锥', 'Bone Awl', 'A tapering splinter of ivory bone with a sharp point and a knuckle end, drawn diagonally.'),
    'bone_shovel': ('骨铲', 'Bone Shovel', 'A flat shoulder-blade bone lashed with cord to a short wooden handle, drawn diagonally.'),
    'bark_rope': ('树皮绳', 'Bark Rope', 'A coil of flat, twisted reddish-brown bark strips, rougher and paler than rope.'),
    'cable': ('缆', 'Cable', 'A thick coil of three-strand laid rope, the twist of the strands clearly visible, tan-grey.'),
    'wild_root': ('野根茎', 'Wild Root', 'A knobbly pale brown tuber with root hairs and a little earth clinging to it.'),
    'roasted_root': ('烤根茎', 'Roasted Root', 'The same tuber split open, charred dark outside and steaming golden inside.'),
    'ember_pot': ('陶罐火种罐', 'Ember Pot', 'The fired pottery jar with a lid of clay, a red glow showing through a crack under the lid.'),
    'compost': ('堆肥', 'Compost', 'A small heap of crumbly dark brown humus with flecks of straw.'),
    'wooden_clogs': ('木屐', 'Wooden Clogs', 'A pair of carved wooden shoes, pale wood, a cord strap over each.'),
}
for name in FINAL_ITEMS:
    item_model(name, parent='minecraft:item/handheld' if name in ('bone_awl', 'bone_shovel') else 'minecraft:item/generated')
    t['item.trtr.' + name] = FINAL_ITEMS[name][:2]
shapeless('bone_awl', ['minecraft:bone', 'flint_blade'])
shaped('bone_shovel', ['B', 'R', 'S'], {'B': 'minecraft:bone', 'R': 'rope', 'S': STICK})
shapeless('bark_rope', ['bark', 'bark'])
shapeless('rope_from_bark', ['bark_rope', 'bark_rope', 'bark_rope'], output='rope')   # three weak cords lay up into one rope
shapeless('cable', ['rope', 'rope', 'rope'])
shapeless('ember_pot', ['jar', 'rope'])
shapeless('wooden_clogs', [PLANKS, PLANKS, 'rope'])
cooked('roasted_root', 'wild_root', 'roasted_root')
# The awl sews like the needle: the leather gear and the water skin take either.
shapeless('water_skin_awl', ['minecraft:leather', 'sinew', 'bone_awl'], output='water_skin')
for gear, (materials, durability) in LEATHER_GEAR.items():
    shapeless(gear + '_awl', ['minecraft:leather' if m == 'L' else m for m in materials] + ['sinew', 'bone_awl'], output=gear)
    unlock(gear + '_awl', 'bone_awl')
# A cable stands in for two ropes on the winch and the animal whim: woodworking recipes in com.trtr.life.LifeFinal.init.
FINAL_UNLOCKS = {'bone_awl': 'minecraft:bone', 'bone_shovel': 'minecraft:bone', 'bark_rope': 'bark', 'rope_from_bark': 'bark_rope',
                 'cable': 'rope', 'ember_pot': 'jar', 'wooden_clogs': 'rope', 'roasted_root': 'wild_root', 'water_skin_awl': 'bone_awl'}
for recipe, ingredient in FINAL_UNLOCKS.items():
    unlock(recipe, ingredient)
tag('item', 'shovels', ['trtr:bone_shovel'], 'minecraft')
write('data/neoforge/data_maps/item/compostables.json', {'replace': False, 'values': {
    'trtr:wild_root': {'chance': 0.65}, 'trtr:withe': {'chance': 0.3}, 'trtr:pliant_twig': {'chance': 0.3}, 'trtr:bark': {'chance': 0.3},
    'trtr:grass_bundle': {'chance': 0.5}, 'trtr:threshed_grain': {'chance': 0.65}, 'trtr:manure': {'chance': 0.85},
    'trtr:plant_fiber': {'chance': 0.3}, 'trtr:hay_bale': {'chance': 0.85}, 'trtr:mouldy_hay': {'chance': 0.85}}})
# A loose armful of firewood (LifeFinal.FirewoodPileBlock): one to four billets lying crosswise on the ground. Lit, the
# ends glow and embers show between them. Painted textures of the firewood stack; nothing new to paint.
def firewood_pile(pieces, lit):
    end = '_lit' if lit else ''
    m = Machine(f'firewood_stack_end{end}')
    logs = [(2, 0, 3, 14, 3, 6), (2, 0, 9, 14, 3, 12), (3, 3, 2, 6, 6, 14), (9, 3, 2, 12, 6, 14)][:pieces]
    for x0, y0, z0, x1, y1, z1 in logs:
        along_x = x1 - x0 > z1 - z0
        ends = f'firewood_stack_end{end}'
        bark = f'fire/firewood_top{end}'
        m.box(x0, y0, z0, x1, y1, z1, bark, **({'e': ends, 'w': ends} if along_x else {'n': ends, 's': ends}))
    if lit:
        m.box(4, 0, 4, 12, 1.5, 12, 'fire/embers', glow=True)
    return m


for pieces in range(1, 5):
    for lit in (False, True):
        firewood_pile(pieces, lit).write(f'firewood_pile_{pieces}' + ('_lit' if lit else ''))
write('assets/trtr/blockstates/firewood_pile.json', {'variants': {
    f'lit={str(lit).lower()},pieces={pieces}': {'model': f'trtr:block/firewood_pile_{pieces}' + ('_lit' if lit else '')}
    for pieces in range(1, 5) for lit in (False, True)}})
# Taking it apart gives the wood back (unlit only: a burning pile is gone when broken).
block_loot('firewood_pile', [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:firewood', 'functions': [
    {'function': 'minecraft:set_count', 'count': pieces, 'conditions': [state_is('firewood_pile', pieces=pieces)]}
    for pieces in range(1, 5)]}], 'conditions': [state_is('firewood_pile', lit=False)]}])
tag('block', 'mineable/axe', ['trtr:firewood_pile'], 'minecraft')
# Lit, it heats the rock face beside it like a campfire (rockbreak.RockBreak.isHeatSource reads the LIT property).
tag('block', 'rock_heaters', ['trtr:firewood_pile'])
tag('block', 'open_flames/large', ['trtr:firewood_pile'])
t['block.trtr.firewood_pile'] = ('一抱木柴', 'Armful of Firewood')
FINAL_TOOLTIPS = {
    'bone_awl': ('骨头和燧石刃削的。缝皮具时代替骨针，不消耗，只磨损', 'Whittled from bone with a flint blade. Sews leather like the needle, worn rather than used up'),
    'bone_shovel': ('比挖掘棒耐用。蹲下右键草地、泥土挖根茎；对着水下的泥底挖河泥', 'Outlasts the digging stick. Sneak and use on grass or dirt to dig roots; under water it digs river mud'),
    'bark_rope': ('两块树皮搓的，很弱：三条合成一条绳', 'Twisted from two strips of bark, and weak: three lay up into one rope'),
    'cable': ('三股绳合成的缆，起重、牵引用', 'Three ropes laid into one cable, for hoisting and hauling'),
    'wild_root': ('挖掘棒或骨铲蹲下挖草地、泥土，四次里约有一次挖到。烤着吃更顶饱', 'Sneak with a digging stick or bone shovel on grass or dirt; about one dig in four turns one up. Better roasted'),
    'ember_pot': ('对着燃着的篝火取火种，两天之内能点着别的篝火；能用八次', 'Take embers from a lit campfire; they light another within two days. Eight uses'),
    'compost': ('堆肥桶满了空手掏出来的。施在耕地上补氮磷钾，和粪肥一样', 'Taken from a full composter with an empty hand. On farmland it feeds like manure'),
    'wooden_clogs': ('木底的鞋：踩热渣、生石灰不受伤，没有厚底靴耐穿', 'Wooden soles: hot slag and quicklime underfoot do no harm, though they wear out before thick boots'),
}
for name, values in FINAL_TOOLTIPS.items():
    t['tooltip.trtr.' + name] = values
assert set(FINAL_TOOLTIPS) == {'bone_awl', 'bone_shovel', 'bark_rope', 'cable', 'wild_root', 'ember_pot', 'compost', 'wooden_clogs'}, \
    'keep FINAL_TOOLTIPS in step with com.trtr.life.LifeFinal.DESCRIBED'

# ---- docs/020 final round, food and water (com.trtr.life.Provisions): hot-dip tinning, cans, verdigris, foul water.
PROVISIONS = {
    'tinplate': ('马口铁', 'Tinplate', '铁板蘸过锡，不生锈，剪开焊成罐子', 'Iron plate dipped in tin: it does not rust, and solders up into cans'),
    'tin_can': ('空铁罐', 'Tin Can', '装熟肉，封口后放在篝火上煮透', 'Pack with cooked meat, then boil it through over a campfire'),
    'packed_can': ('没煮的罐头', 'Unboiled Can', '封了口还没煮，和熟肉一样会坏；放在篝火上煮透才能久放',
                   'Sealed but not boiled: it spoils like any cooked meat until it is boiled through over a campfire'),
    'canned_meat': ('肉罐头', 'Canned Meat', None, None),
    'copper_pot': ('铜锅', 'Copper Pot', '煎肉、熬果酱用。对着开盖、化着锡液的坩埚炉右键挂锡；没挂锡的铜锅煮酸的东西会发绿有毒',
                   'Fries meat and boils preserves. Use on an open crucible furnace of molten tin to line it: bare copper turns sour food green and poisonous'),
    'tinned_copper_pot': ('挂锡铜锅', 'Tinned Copper Pot', '煎肉、熬果酱用，煮酸的也安全', 'Fries meat and boils preserves, sour ones too'),
    'berry_preserve': ('浆果酱', 'Berry Preserve', None, None),
    'guano': ('蝙蝠粪', 'Bat Guano', '倒挂着蝙蝠的洞底捡得到。施在耕地上补氮、磷', 'Lies on cave floors below roosting bats. On farmland it feeds nitrogen and phosphorus'),
    'foul_water_bottle': ('脏水瓶', 'Bottle of Foul Water', '喝了会病。放在篝火上煮开，或者加明矾澄清', 'Drinking it makes you ill. Boil it over a campfire or clear it with alum'),
}
for name, (zh, en, tip_zh, tip_en) in PROVISIONS.items():
    item_model(name)
    t['item.trtr.' + name] = (zh, en)
    if tip_zh:
        t['tooltip.trtr.' + name] = (tip_zh, tip_en)
WATER_BOTTLE = {'id': 'minecraft:potion', 'components': {'minecraft:potion_contents': {'potion': 'minecraft:water'}}}
shapeless('tin_can', ['tinplate', 'tinplate', 'solder'], count=6)
mixed('packed_can', ['tin_can', '#trtr:cooked_meat'])
cooked('canned_meat', 'packed_can', 'canned_meat', seconds=30)
shaped('copper_pot', ['C C', 'CCC'], {'C': 'minecraft:copper_ingot'})
write('data/trtr/recipe/preserving.json', {'type': 'trtr:preserving', 'category': 'misc'})
write('data/trtr/recipe/boiled_water.json', {'type': 'trtr:tainted_cooking', 'category': 'food',
      'ingredient': {'item': 'trtr:foul_water_bottle'}, 'result': WATER_BOTTLE, 'experience': 0, 'cookingtime': 400})
write('data/trtr/recipe/clarified_water.json', {'type': 'trtr:tainted_mixing', 'category': 'misc',
      'ingredients': [{'item': 'trtr:foul_water_bottle'}, {'item': 'trtr:alum'}], 'result': {**WATER_BOTTLE, 'count': 1}})
for recipe, ingredient in {'tin_can': 'tinplate', 'packed_can': 'tin_can', 'canned_meat': 'packed_can', 'copper_pot': 'minecraft:copper_ingot',
                           'preserving': 'copper_pot', 'boiled_water': 'foul_water_bottle', 'clarified_water': 'foul_water_bottle'}.items():
    unlock(recipe, ingredient)
write('data/trtr/trtr/economy/provisions.json', {'values': {f'trtr:{name}': {'0': value} for name, value in {
    'tinplate': 2.0, 'tinned_copper_pot': 6.0, 'berry_preserve': 0.6, 'foul_water_bottle': 0.1, 'compost': 0.2, 'guano': 0.5,
    'magnesia_brick': 0.6, 'magnesia_bricks': 2.4, 'chrome_charge': 3.0, 'chrome_clinker': 3.5, 'chrome_salt': 3.0}.items()}})
t.update({
    'tooltip.trtr.verdigris': ('泛着一层绿', 'Tinged green'),
    'message.trtr.ate_verdigris': ('一股铜腥味，胃里翻腾：铜锅煮酸的会溶出铜绿', 'It tastes of copper and your stomach turns: sour food dissolves verdigris from a bare copper pot'),
    'message.trtr.drank_foul_water': ('水有股怪味，肚子疼起来', 'The water tastes wrong, and your belly begins to ache'),
    'message.trtr.sparks_burn': ('溅出来的金属烫着了，该系条皮围裙', 'Spitting metal burned you: a leather apron would have stopped it'),
    'message.trtr.needs_pure_tin': ('镀锡要干净的锡液，坩埚里掺了别的金属', 'Tinning needs clean molten tin; there is other metal in the crucible'),
})
# One usage line each for items not in the two lists above (shown by integration.UsageTooltips, so they need no entry in
# LifeTooltips / LifeGaps). Tanning: process.TanningRules (lime 3 days, water at once, bark 10, alum 1; a liquor serves one
# batch). Fibres: LifeItems.SpindleItem. Fertilisers and food already show their numbers and freshness.
t.update({
    'tooltip.trtr.charcoal_powder': ('黑火药、渗碳盒和松脂胶的炭', 'The carbon for black powder, carburising boxes and pitch glue'),
    'tooltip.trtr.spear_point': ('配木棍和绳子做燧石矛', 'With a stick and cord it makes a flint spear'),
    'tooltip.trtr.flax_seeds': ('种下长亚麻；也是榨油机的油料', 'Plant it for flax; it is also oil seed for the press'),
    'tooltip.trtr.flax_fiber': ('拿纺锤纺成线；单独放进合成格搓成一根绳', 'Spin it into thread with a spindle; alone in the crafting grid it twists into cord'),
    'tooltip.trtr.hemp_fiber': ('拿纺锤纺成绳；也织帆布', 'A spindle spins it into rope; it also weaves canvas'),
    'tooltip.trtr.cotton_fiber': ('拿纺锤纺成线', 'Spin it into thread with a spindle'),
    'tooltip.trtr.agricultural_lime': ('施在酸性地上提 pH；也是浸灰池和硝床的石灰', 'Raises the pH of sour ground; also the lime for a lime pit or nitre bed'),
    'tooltip.trtr.gypsum_powder': ('只把偏碱的地拉回中性；掺进熟料粉防止水泥急凝', 'Brings alkaline ground back to neutral only; mixed into clinker it stops cement flash-setting'),
    'tooltip.trtr.limed_hide': ('放进清水鞣池过一下就脱灰', 'Rinse it in a pit of clean water to delime it'),
    'tooltip.trtr.delimed_hide': ('树皮鞣液泡十天成鞣革，明矾加盐泡一天成白鞣革；一池液只泡一批',
                                  'Ten days in bark liquor for tanned leather, one day in alum and salt for tawed; a pit of liquor serves one batch'),
    'tooltip.trtr.tawed_leather': ('配动物脂合成，加脂成鞣革', 'Dress it with tallow in the crafting grid for tanned leather'),
    'tooltip.trtr.tallow': ('点油灯、做脂烛、配淬火油，给白鞣革加脂', 'Fuel for lamps, candles, quench oil, and fat-liquoring tawed leather'),
    'tooltip.trtr.plant_oil': ('点油灯、封存熟肉', 'Burns in a lamp; seals potted meat'),
    'tooltip.trtr.raw_oil_lamp': ('入陶窑烧成油灯', 'Fire it in a kiln'),
    'tooltip.trtr.raw_steamer': ('入陶窑烧成陶甑', 'Fire it in a kiln'),
})
lang(t)

# ---------------------------------------------------------------------------------------------------------
# Texture request list (docs/024: models reference textures that are painted separately)
# ---------------------------------------------------------------------------------------------------------
rows = ['# Texture requests: life module (docs/020)', '',
        'The textures painted for `scripts/generate_x_life_data.py`: by `scripts/paint_life_textures.py`, the docs/020 gaps (from',
        '`rice` and `threshing_floor` on) by `scripts/paint_gaps_early_textures.py`, `ochre` by the forge group and `filter_cloth`',
        'by the power group. The block models use more, painted by `scripts/paint_upgrade_world_textures.py` with their UV regions.',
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
    'field_stake', 'drain_tile', 'sluice_gate', 'latrine', 'hay_bale', 'mouldy_hay',
    'leather_apron', 'leather_gloves', 'thick_boots', 'straw_hat', 'cloth_mask', 'tanning_pit', 'alum',
    'spindle', 'hand_loom', 'filter_cloth', 'raw_fat', 'oil_press', 'oil_lamp', 'tanned_leather'}, \
    'keep TOOLTIPS in step with com.trtr.life.LifeTooltips.DESCRIBED'
print('Life data generated.')

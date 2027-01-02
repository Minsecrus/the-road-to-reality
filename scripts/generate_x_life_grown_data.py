"""What grows on the land on its way to people (docs/020): glasshouses and their heating pipes, the bolting chest that
parts flour into white flour, middlings and bran, and the coppice stool a felled broadleaf leaves behind.

Recipes, models, block states, loot, tags and translations of com.trtr.life.LifeWorks and com.trtr.life.HeatingPipe.
Runs after generate_x_life_data.py. Textures: scripts/paint_grown_textures.py.
"""
from trtr_gen import block_loot, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write
from model_kit.world import CUTOUT, FACING_FLAT, block_item, block_model, cuboid, display, multipart, round_ring

ITEMS = {
    'white_flour': ('白面', 'White Flour'),
    'middlings': ('次粉', 'Middlings'),
    'bran': ('麸皮', 'Bran'),
    'ale': ('麦酒', 'Ale'), 'vinegar': ('醋', 'Vinegar'), 'yeast': ('酵母', 'Yeast'), 'spent_grain': ('酒糟', 'Spent Grain'),
    'whey': ('乳清', 'Whey'), 'pickles': ('腌菜', 'Pickles'),
}
for name in ITEMS:
    item_model(name)

# ---------------------------------------------------------------- heating pipe: a cast-iron pipe with square fins
FINS = [cuboid([3, y, 3], [13, y + 1, 13], 'fin', uv={'all': [3, 3, 13, 13], 'side': [3, 0, 13, 1]}) for y in (1.5, 4.5, 7.5, 10.5, 13.5)]
block_model('heating_pipe', [cuboid([5.5, 0, 5.5], [10.5, 16, 10.5], 'pipe', uv={'side': [5, 0, 10, 16], 'end': [5, 5, 10, 10]}), *FINS],
            {'pipe': 'heating_pipe', 'fin': 'heating_pipe_fin'})
AXES = {'x': {'x': 90, 'y': 90}, 'y': {}, 'z': {'x': 90}}
write('assets/trtr/blockstates/heating_pipe.json', {'variants': {
    f'axis={axis},hot={hot}': {'model': 'trtr:block/heating_pipe', **turn} for axis, turn in AXES.items() for hot in ('false', 'true')}})
block_item('heating_pipe', shown=display(1.0))
drops_self('heating_pipe')
shapeless('heating_pipe', ['cast_iron_pipe', 'minecraft:iron_nugget', 'minecraft:iron_nugget'])
unlock('heating_pipe', 'cast_iron_pipe')

# ---------------------------------------------------------------- bolting chest: a box, a cloth-covered reel inside, meal on top
BOX = [cuboid([0, 0, 0], [16, 2, 16], 'wood'), cuboid([0, 2, 0], [16, 12, 2], 'wood'), cuboid([0, 2, 14], [16, 12, 16], 'wood'),
       cuboid([0, 2, 2], [2, 12, 14], 'wood'), cuboid([14, 2, 2], [16, 12, 14], 'wood'),
       # the spout at the front where the white flour comes out
       cuboid([6, 2, -1], [10, 4, 0], 'wood')]
block_model('bolter', BOX, {'wood': 'minecraft:block/spruce_planks'})
# the reel slopes down towards the front; on it the bolting cloth
block_model('bolter_cloth', [cuboid([3, 6, 3], [13, 10, 13], 'cloth', rotation=('x', 22.5, [8, 8, 8]))], {'cloth': 'hand_loom_cloth'})
for fill, top in ((1, 6), (2, 11)):
    block_model(f'bolter_meal_{fill}', [cuboid([2, 2, 2], [14, top, 14], {'up': 'meal', 'side': 'meal', 'down': 'meal'})], {'meal': 'bolter_meal'})
parts = []
for facing, turn in FACING_FLAT.items():
    parts.append(('bolter', turn, {'facing': facing}))
    parts.append(('bolter_cloth', turn, {'facing': facing, 'fitted': 'true'}))
    for fill in (1, 2):
        parts.append((f'bolter_meal_{fill}', turn, {'facing': facing, 'fill': str(fill)}))
multipart('bolter', parts)
block_item('bolter')
drops_self('bolter')
shaped('bolter', ['PSP', 'P P', 'PPP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
unlock('bolter', 'flour')

# ---------------------------------------------------------------- coppice stool: the stump of the wood it was, shoots of its sapling
WOODS = {'oak': 'oak_sapling', 'birch': 'birch_sapling', 'acacia': 'acacia_sapling', 'dark_oak': 'dark_oak_sapling',
         'cherry': 'cherry_sapling', 'jungle': 'jungle_sapling', 'mangrove': 'mangrove_propagule'}
SHOOT_HEIGHT = {1: 7, 2: 12, 3: 16}


def cross(height, spread, shift=(0, 0)):
    """Two crossed planes like a sapling, `height` pixels tall above the stump."""
    x, z = 8 + shift[0], 8 + shift[1]
    planes = []
    for angle in (45, -45):
        planes.append({'from': [x - spread, 5, z], 'to': [x + spread, 5 + height, z],
                       'rotation': {'origin': [x, 8, z], 'axis': 'y', 'angle': angle, 'rescale': True}, 'shade': False,
                       'faces': {'north': {'uv': [0, 0, 16, 16], 'texture': '#shoot'}, 'south': {'uv': [0, 0, 16, 16], 'texture': '#shoot'}}})
    return planes


for wood, sapling in WOODS.items():
    stump = {'from': [2, 0, 2], 'to': [14, 6, 14], 'faces': {
        **{face: {'uv': [2, 10, 14, 16], 'texture': '#bark'} for face in ('north', 'south', 'east', 'west')},
        'up': {'uv': [2, 2, 14, 14], 'texture': '#rings'}, 'down': {'uv': [2, 2, 14, 14], 'texture': '#rings', 'cullface': 'down'}}}
    for stage in range(4):
        shoots = []
        if stage:
            height = SHOOT_HEIGHT[stage]
            shoots = cross(height, 4 + stage * 1.5)
            if stage == 3:
                shoots += cross(height - 3, 5, (-2.5, 2)) + cross(height - 2, 5, (2.5, -2))
        write(f'assets/trtr/models/block/coppice_stool_{wood}_{stage}.json', {
            'parent': 'minecraft:block/block', 'render_type': CUTOUT, 'ambientocclusion': False,
            'textures': {'bark': f'minecraft:block/{wood}_log', 'rings': f'minecraft:block/{wood}_log_top',
                         'shoot': f'minecraft:block/{sapling}', 'particle': f'minecraft:block/{wood}_log'},
            'elements': [stump, *shoots]})
write('assets/trtr/blockstates/coppice_stool.json', {'variants': {
    f'shoots={stage},wood={wood}': {'model': f'trtr:block/coppice_stool_{wood}_{stage}'} for wood in WOODS for stage in range(4)}})
# What a stool gives is dropped by the block itself (life.CoppiceStoolBlock): the shoots by their age, the stump as firewood.
block_loot('coppice_stool', [])

# ---------------------------------------------------------------- young trees: a stem as tall as its years, the sapling's own leaves
YOUNG = {'oak': 'oak', 'birch': 'birch', 'spruce': 'spruce', 'jungle': 'jungle', 'acacia': 'acacia', 'cherry': 'cherry', 'mangrove': 'mangrove'}
for wood in YOUNG:
    sapling = 'mangrove_propagule' if wood == 'mangrove' else f'{wood}_sapling'
    for size in (1, 2, 3):
        stem_top, crown = {1: (0, (2, 20)), 2: (10, (6, 28)), 3: (16, (10, 32))}[size]
        spread = 5 + size * 1.5
        elements = []
        if stem_top:
            elements.append({'from': [7, 0, 7], 'to': [9, stem_top, 9], 'faces': {
                **{face: {'uv': [7, 0, 9, stem_top], 'texture': '#bark'} for face in ('north', 'south', 'east', 'west')},
                'down': {'uv': [7, 7, 9, 9], 'texture': '#bark', 'cullface': 'down'}}})
        for angle in (45, -45):
            elements.append({'from': [8 - spread, crown[0], 8], 'to': [8 + spread, crown[1], 8], 'shade': False,
                             'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': angle, 'rescale': True},
                             'faces': {'north': {'uv': [0, 0, 16, 16], 'texture': '#leaves'}, 'south': {'uv': [0, 0, 16, 16], 'texture': '#leaves'}}})
        write(f'assets/trtr/models/block/young_tree_{wood}_{size}.json', {
            'parent': 'minecraft:block/block', 'render_type': CUTOUT, 'ambientocclusion': False,
            'textures': {'bark': f'minecraft:block/{wood}_log', 'leaves': f'minecraft:block/{sapling}', 'particle': f'minecraft:block/{sapling}'},
            'elements': elements})
write('assets/trtr/blockstates/young_tree.json', {'variants': {
    f'size={size},wood={wood}': {'model': f'trtr:block/young_tree_{wood}_{size}'} for wood in YOUNG for size in (1, 2, 3)}})
block_loot('young_tree', [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'minecraft:' + ('mangrove_propagule' if wood == 'mangrove' else f'{wood}_sapling')}],
                           'conditions': [{'condition': 'minecraft:block_state_property', 'block': 'trtr:young_tree', 'properties': {'wood': wood}}]}
                          for wood in YOUNG])

# ---------------------------------------------------------------- brewing crock: a stoneware body, what is in it on top, bubbles while it works
# Open at the top: what is in it lies below the rim, or every crock looks the same.
CROCK_BODY = [*round_ring(2, 14, 0, 14, top='side', bottom='side'), cuboid([4, 0, 4], [12, 1, 12], {'up': 'inner', 'down': 'side'})]
block_model('brewing_crock', CROCK_BODY, {'side': 'brewing_crock_side', 'inner': 'brewing_crock_inner'})
CONTENTS = ['water', 'mash', 'ale', 'vinegar', 'milk', 'cheese', 'rot', 'brine', 'pickle', 'slime']
for content in CONTENTS:
    block_model(f'brewing_crock_{content}', [cuboid([4, 10, 4], [12, 11, 12], {'up': 'top'})], {'top': f'brewing_crock_{content}'})
block_model('brewing_crock_bubbles', [cuboid([4, 11, 4], [12, 11.1, 12], {'up': 'top'})], {'top': 'brewing_crock_bubbles'}, render_type=CUTOUT)
multipart('brewing_crock', [('brewing_crock', {}, None), *[(f'brewing_crock_{content}', {}, {'content': content}) for content in CONTENTS],
                            ('brewing_crock_bubbles', {}, {'running': 'true'})])
block_item('brewing_crock')
drops_self('brewing_crock')
shapeless('brewing_crock', ['crock', '#minecraft:planks'])
unlock('brewing_crock', 'crock')
tag('block', 'mineable/pickaxe', ['trtr:brewing_crock'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:young_tree'], 'minecraft')

# ---------------------------------------------------------------- food and fodder
write('data/trtr/recipe/flatbread_from_white_flour.json', {'type': 'trtr:tainted_cooking', 'category': 'food',
                                                           'ingredient': {'item': 'trtr:white_flour'}, 'result': {'id': 'trtr:flatbread'},
                                                           'experience': 0.1, 'cookingtime': 600})
tag('item', 'fodder', ['trtr:bran', 'trtr:middlings', 'trtr:spent_grain', 'trtr:whey'])
# What goes in a pickling crock (life.Crock, process.Culture.PICKLE): watery leaves and roots, not grain or beans.
tag('item', 'pickling_greens', ['minecraft:carrot', 'minecraft:beetroot', 'trtr:wild_root', 'trtr:gourd',
                                'minecraft:brown_mushroom', 'minecraft:kelp'])
# Thrown into a pond they rot away and feed the water (life.Fisheries): the Chinese fishpond and the monastery carp pond.
tag('item', 'pond_feed', ['trtr:manure', 'trtr:bran', 'trtr:middlings', 'trtr:spent_grain', 'trtr:plant_fiber'])
tag('item', 'fermenter_feed', ['trtr:middlings', 'trtr:white_flour'])

# ---------------------------------------------------------------- glazing: what lets the sun into a glasshouse
COLOURS = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan', 'purple', 'blue',
           'brown', 'green', 'red', 'black']
tag('block', 'greenhouse/glazing', ['minecraft:glass', 'minecraft:glass_pane', 'trtr:film_sheet',
                                    *[f'minecraft:{colour}_stained_glass' for colour in COLOURS],
                                    *[f'minecraft:{colour}_stained_glass_pane' for colour in COLOURS]])
tag('block', 'mineable/axe', ['trtr:bolter', 'trtr:coppice_stool'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:heating_pipe'], 'minecraft')

# ---------------------------------------------------------------- what things are worth (settler economy): by the grain in them
# The bran and middlings carry part of the grain, so the white flour is not charged for all of it.
write('data/trtr/trtr/economy/life_grown.json', {'values': {}, 'routes': [
    {'id': 'bolting', 'output': 'trtr:white_flour', 'count': 72, 'inputs': {'trtr:flour': 81}, 'hours': 2, 'fuel': {}, 'min_level': 0},
    {'id': 'bolting_middlings', 'output': 'trtr:middlings', 'count': 10, 'inputs': {'trtr:flour': 10}, 'hours': 0.2, 'fuel': {}, 'min_level': 0},
    {'id': 'bolting_bran', 'output': 'trtr:bran', 'count': 18, 'inputs': {'trtr:flour': 9}, 'hours': 0.2, 'fuel': {}, 'min_level': 0},
    # A crock of ale: two barley and the firewood to boil them; the grain and the yeast come out of the same crock.
    {'id': 'brewing', 'output': 'trtr:ale', 'count': 2, 'inputs': {'trtr:barley': 2, 'minecraft:glass_bottle': 2}, 'hours': 0.5,
     'fuel': {'trtr:firewood': 1}, 'min_level': 0},
    {'id': 'souring', 'output': 'trtr:vinegar', 'count': 2, 'inputs': {'trtr:barley': 2, 'minecraft:glass_bottle': 2}, 'hours': 0.5, 'fuel': {}, 'min_level': 0},
    {'id': 'brewing_grain', 'output': 'trtr:spent_grain', 'count': 1, 'inputs': {'trtr:barley': 1}, 'hours': 0.1, 'fuel': {}, 'min_level': 0},
    {'id': 'brewing_yeast', 'output': 'trtr:yeast', 'count': 1, 'inputs': {'trtr:barley': 0.2}, 'hours': 0.1, 'fuel': {}, 'min_level': 0},
    {'id': 'cheesemaking', 'output': 'trtr:cheese', 'count': 1, 'inputs': {'minecraft:milk_bucket': 3, 'trtr:salt': 1}, 'hours': 1, 'fuel': {}, 'min_level': 0},
    {'id': 'cheesemaking_whey', 'output': 'trtr:whey', 'count': 1, 'inputs': {'minecraft:milk_bucket': 1}, 'hours': 0.1, 'fuel': {}, 'min_level': 0},
]})

lang({
    **{f'item.trtr.{name}': names for name, names in ITEMS.items()},
    'block.trtr.heating_pipe': ('散热管', 'Heating Pipe'),
    'block.trtr.bolter': ('筛粉箱', 'Bolting Chest'),
    'block.trtr.coppice_stool': ('树桩', 'Coppice Stool'),
    'tooltip.trtr.heating_pipe': ('带翅片的铸铁管。一头挨着蒸汽机、冷凝器这些出热的，一节节接进屋里，把别处不要的热散在屋里',
                                  'Finned cast iron. Set one end against a steam engine, a condenser or anything else that sheds heat, '
                                  'and run it length by length into a room: what they do not want warms it'),
    'tooltip.trtr.bolter': ('蒙上一块布当筛绢，倒进全麦粉，空手摇。挨着转着的水磨就自己摇，磨出来的粉直接进箱',
                            'Fit a cloth as the bolting cloth, pour in wholemeal flour and shake it by hand. Beside a turning millstone '
                            'it shakes itself, and the meal goes straight in'),
    'tooltip.trtr.white_flour': ('一百件全麦粉筛出七十二件。白、耐放、卖得贵，养分少。三件烤一个面包', 'A hundred measures of wholemeal give seventy-two. White, keeps, sells high, and carries little goodness. Three bake a loaf'),
    'tooltip.trtr.middlings': ('粗渣和麦胚，一百件全麦粉出十件。喂猪喂鸡，也能下发酵罐', 'Coarse grits and germ, ten to a hundred of wholemeal. For pigs and hens, or the fermenter'),
    'tooltip.trtr.bran': ('麦皮，一百件全麦粉出十八件。麦子里的磷钾一半在这里，喂牲口，粪还田', 'The husk of the grain, eighteen to a hundred of wholemeal. Half the phosphorus and potash of the wheat is here: feed it, and the dung goes back to the field'),
    'message.trtr.bolter_full': ('箱子满了', 'The chest is full'),
    'message.trtr.bolter_needs_cloth': ('筛筒上没蒙布，什么也分不开', 'There is no cloth on the reel: nothing parts'),
    'block.trtr.brewing_crock': ('酿缸', 'Brewing Crock'), 'block.trtr.young_tree': ('小树', 'Young Tree'),
    'tooltip.trtr.brewing_crock': ('酒：一升水、两件大麦，底下生火煮开，撤火，投酵母，凉处放几天，拿玻璃瓶舀。奶酪：缸先装水烧开倒掉，四桶奶、一份盐，兑上一点乳清，放一天一夜。腌菜：一升水、四件菜、一份盐，缸口压一块实心方块。用过的缸要再烫，或者拿肥皂刷',
                                   'Ale: a litre of water and two barley, boiled over a fire; take the fire away, pitch yeast, leave it somewhere cool for some days, draw it with glass bottles. '
                                   'Cheese: boil water in the crock and pour it out first; four buckets of milk, a measure of salt, a little whey, a day and a night. '
                                   'Pickles: a litre of water, four of greens, a measure of salt, and a solid block set on top. Scald the crock again after use, or scrub it with soap'),
    'tooltip.trtr.ale': ('煮过的麦汁发的，比生水干净。能放三十天', 'Made of boiled wort: cleaner than raw water. Keeps thirty days'),
    'tooltip.trtr.vinegar': ('杂菌占了上风的一缸酒', 'A crock of ale the wrong germs won'),
    'tooltip.trtr.yeast': ('上一缸留下的，投进下一缸就发得又快又干净。三天里要用掉', 'Kept from the last crock: pitched into the next it starts fast and clean. Use it within three days'),
    'tooltip.trtr.spent_grain': ('酿过酒的麦子：喂牲口，丢进鱼塘养鱼', 'Barley after brewing: feed it to stock, or throw it in a fishpond'),
    'tooltip.trtr.whey': ('做奶酪剩下的：兑进下一缸当老汤，或者喂猪。三天里要用掉', 'Left from cheese: a little in the next crock starts it, or feed it to pigs. Use it within three days'),
    'message.trtr.crock_water': ('水还没烧开', 'The water has not boiled'),
    'message.trtr.crock_mash': ('生火煮开，撤了火才开始发', 'Boil it over a fire; it starts once the fire is taken away'),
    'message.trtr.crock_ale': ('还在发，或者拿玻璃瓶来舀', 'Still working, or bring glass bottles'),
    'message.trtr.crock_vinegar': ('酸了：拿玻璃瓶舀出醋来', 'Gone sour: draw the vinegar with glass bottles'),
    'message.trtr.crock_milk': ('奶还在凝，放一天一夜', 'The milk is still setting: a day and a night'),
    'message.trtr.crock_brine': ('还在腌。缸口压一块实心的方块，菜才不透气', 'Still pickling. Put a solid block on the crock so no air gets at it'),
    'message.trtr.crock_pickle': ('腌好了：空手取菜', 'Pickled: take it by hand'),
    'message.trtr.crock_slime': ('一缸烂菜，发黏发臭：霉和产膜酵母占了上风。缸口没压住，或者盐太少',
                                 'A crock of slime: the mould and the film yeast won. The crock was left open to the air, or there was not enough salt'),
    'tooltip.trtr.pickles': ('盐和乳酸一起把杂菌压住，所以放得住。菜叶上本来就带乳酸菌，腌菜从不接种',
                             'Salt and lactic acid together hold the spoilers down, so it keeps. The lactic germs come in on the leaves: pickles are never pitched'),
    'message.trtr.oven_needs_flour': ('一个面包要%s件面粉', 'A loaf takes %s measures of flour'),
})

"""Environment module (docs/018 pollution and environment, docs/015 consequences): treatment ponds, waste blocks,
waste-utilisation recipes, pollution tags, translations."""
from trtr_gen import block_item_model, block_loot, drops_self, item_model, lang, pool, shaped, shapeless, state_is, tag, unlock, write
from model_kit.world import block_item, block_model, cuboid, one_state, ring, variants


def cube(name, textures=None):
    if textures:
        write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
            key: f'trtr:block/{value}' for key, value in textures.items()}})
    else:
        write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all',
                                                        'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    drops_self(name)


# ---- blocks
# Ponds are brick basins: the liquor stands 3 px below the rim (the *_top textures carry both).
BASIN = ring(0, 0, 16, 16, 0, 16, 2)
SURFACE = cuboid([2, 0, 2], [14, 13, 14], {'up': 'top', 'down': 'bottom'})
# How much lime, how much mud, follows `fill`: none, some, full. The unsuffixed model is the full one.
LIME = [([8, 12, 8], [14, 14, 14]), ([10, 14, 9.5], [14, 15, 14]), ([11.5, 15, 11], [14, 15.7, 14])]  # lime tipped into a corner
BEACH = [([2, 12, 2], [9, 14, 14]), ([9, 12, 2], [12, 13.2, 9]), ([2, 14, 2], [6, 14.8, 8])]  # a beach of settled mud
SHOWN = {0: 0, 1: 1, 2: 3}
for fill, count in SHOWN.items():
    suffix = '' if fill == 2 else f'_{fill}'
    block_model('neutralization_pond' + suffix, BASIN + [SURFACE, *[cuboid(a, b, 'lime') for a, b in LIME[:count]]],
                {'side': 'pond_side', 'bottom': 'pond_bottom', 'inner': 'pond_inner', 'top': 'neutralization_pond_top',
                 'lime': 'neutralization_pond_lime'})
    block_model('tailings_pond' + suffix, BASIN + [cuboid([2, 0, 2], [14, 12.5, 14], {'up': 'water', 'down': 'bottom'}),
                                                   *[cuboid(a, b, 'top') for a, b in BEACH[:count]]],
                {'side': 'pond_side', 'bottom': 'pond_bottom', 'inner': 'pond_inner', 'top': 'tailings_pond_top', 'water': 'tailings_pond_water'})
for name in ['neutralization_pond', 'tailings_pond']:
    variants(name, {'fill=0': (name + '_0', {}), 'fill=1': (name + '_1', {}), 'fill=2': (name, {})})
    block_item(name)
    drops_self(name)
cube('sulfide_waste', {'side': 'sulfide_waste', 'bottom': 'sulfide_waste', 'top': 'sulfide_waste_top'})
cube('slag_bricks')
cube('slag_paving', {'side': 'slag_paving_side', 'bottom': 'slag_paving_side', 'top': 'slag_paving'})
# Red mud: one to four layers of the item, 4 px each (com.trtr.environment.RedMudBlock); `seep` only drips.
for layers in range(1, 5):
    block_model(f'red_mud_{layers}', [cuboid([0, 0, 0], [16, 4 * layers, 16], 'side')], {'side': 'red_mud'})
variants('red_mud', {f'layers={layers}': (f'red_mud_{layers}', {}) for layers in range(1, 5)})
block_item('red_mud', 'red_mud_2')
block_loot('red_mud', [pool('red_mud', [state_is('red_mud', layers=layers)], count=layers) for layers in range(1, 5)])
item_model('raw_red_mud_brick')
shapeless('raw_red_mud_brick', ['red_mud', 'red_mud', 'minecraft:clay_ball', 'minecraft:clay_ball'], count=4)
unlock('raw_red_mud_brick', 'red_mud')
write('data/trtr/trtr/economy/hazards.json', {'values': {'trtr:red_mud': {'0': 0.01}}})
tag('block', 'mineable/shovel', ['trtr:red_mud'], 'minecraft')
tag('block', 'waste/solid', ['trtr:red_mud'])
tag('block', 'mineable/pickaxe', ['trtr:neutralization_pond', 'trtr:tailings_pond', 'trtr:slag_bricks'], 'minecraft')
tag('block', 'mineable/shovel', ['trtr:sulfide_waste', 'trtr:slag_paving'], 'minecraft')

for name in ['ground_slag', 'iron_red_pigment']:
    item_model(name)

# ---- pollution tags
optional = lambda *ids: [{'id': name, 'required': False} for name in ids]
# solid waste: counted per chunk (waste rock, slag heaps); sulfide waste also gives off H2S
tag('block', 'waste/solid', optional('trtr:rubble') + ['#trtr:waste/sulfide'])
tag('block', 'waste/sulfide', ['trtr:sulfide_waste'])
# rock that drains acid when it lies wet at the surface: pyrite and sulfurous coal
tag('block', 'waste/acid_generating', optional('trtr:pyrite_ore', 'trtr:chalcopyrite_ore', 'trtr:lignite_seam',
                                               'trtr:bituminous_coal_seam') + ['minecraft:coal_ore',
                                                                               'minecraft:deepslate_coal_ore'])
tag('item', 'waste/fouls_water', optional('trtr:tailings'))
tag('item', 'neutralizing_lime', optional('trtr:quicklime', 'trtr:slaked_lime', 'trtr:lime_putty', 'trtr:fresh_lime_putty',
                                          'trtr:hydraulic_lime', 'trtr:agricultural_lime'))

# ---- recipes: waste utilisation (docs/018 table) and the ponds
shaped('slag_bricks', ['SS', 'SS'], {'S': 'slag'})
shaped('slag_paving', ['SG', 'GS'], {'S': 'slag', 'G': 'minecraft:gravel'}, count=4)
shaped('neutralization_pond', ['B B', 'BLB'], {'B': 'minecraft:brick', 'L': '#trtr:neutralizing_lime'})
shaped('tailings_pond', ['B B', 'BCB'], {'B': 'minecraft:brick', 'C': 'minecraft:clay_ball'})
write('data/trtr/recipe/environment_iron_red.json', {'type': 'trtr:environment_iron_red', 'category': 'misc'})
for recipe, ingredient in [('slag_bricks', 'slag'), ('slag_paving', 'slag'), ('neutralization_pond', 'quicklime'),
                           ('tailings_pond', 'tailings')]:
    unlock(recipe, ingredient)

# ---- translations
lang({
    'block.trtr.neutralization_pond': ('石灰中和池', 'Lime Neutralisation Pond'),
    'block.trtr.tailings_pond': ('尾矿池', 'Tailings Pond'),
    'block.trtr.sulfide_waste': ('硫化钙废渣', 'Sulfide Waste'),
    'block.trtr.slag_bricks': ('渣砖', 'Slag Bricks'),
    'block.trtr.slag_paving': ('炉渣铺路料', 'Slag Paving'),
    'item.trtr.ground_slag': ('矿渣粉', 'Ground Slag'),
    'item.trtr.iron_red_pigment': ('铁红', 'Iron Red'),
    'substance.trtr.hydrogen_sulfide': ('硫化氢', 'Hydrogen sulfide'),
    'substance.trtr.calcium_sulfide': ('硫化钙', 'Calcium sulfide'),
    'message.trtr.neutralization_pond': ('石灰 %s 份；这里的水%s', 'Lime: %s charges; the water here: %s'),
    'block.trtr.red_mud': ('赤泥', 'Red Mud'),
    'item.trtr.raw_red_mud_brick': ('赤泥砖坯', 'Raw Red Mud Brick'),
    'tooltip.trtr.red_mud': ('稀的，会往低处淌：堆在坑里或坝后面。土坝每两块深要一格厚，石坝四块深一格',
                             'Wet, and it runs downhill: keep it in a pit or behind a dam, one block of earth thick for every two blocks of depth, or of stone for every four'),
    'message.trtr.red_mud_seeping': ('赤泥坝在渗泥（%s, %s, %s）：几分钟内加厚坝或挖低泥面，不然要垮', 'The red mud dam is seeping at %s, %s, %s: thicken it or dig the mud down within minutes, or it goes'),
    'message.trtr.red_mud_breach': ('赤泥坝垮了（%s, %s, %s）', 'The red mud dam has burst at %s, %s, %s'),
    'message.trtr.red_mud_behind': ('后面是赤泥，挖穿就淌出来', 'There is red mud behind this: break through and it pours out'),
    'message.trtr.red_mud_burns': ('碱泥蚀脚，厚底靴挡得住', 'The caustic mud burns your feet; thick boots keep it out'),
    'message.trtr.pond_mercury': ('；水里有汞 %s mol，池里还剩硫磺 %s 份', '; %s mol of mercury in the water, %s charges of sulfur left'),
    'message.trtr.ate_mercury': ('嘴里一股金属味：里面有汞，吃多了手要抖', 'A taste of metal: there is mercury in it, and too much makes the hands shake'),
    'message.trtr.mercury_water': ('瓶底闪着银亮的细珠：这水里有汞，煮不掉', 'Silver beads glint at the bottom: mercury in the water, and boiling will not take it out'),
    'tooltip.trtr.mercury_taint.1': ('带一点汞，别常吃', 'Traces of mercury: not for every day'),
    'tooltip.trtr.mercury_taint.2': ('带汞，吃几回手就抖', 'Mercury in it: a few of these and the hands shake'),
    'tooltip.trtr.mercury_taint.3': ('汞很重，不能吃', 'Heavy with mercury: not fit to eat'),
    'reaction.trtr.mercury_fixation': ('硫磺把汞收成硫化汞', 'Sulfur binds mercury as the sulfide'),
    'message.trtr.tailings_pond': ('尾矿 %s 件，还要沉 %s 秒', '%s tailings, %s s more to settle'),
    'message.trtr.pond_running': ('；流出去的水%s', '; what runs out: %s'),
    'message.trtr.pond_lined': ('；三合土垫底，不渗', '; tabby underneath, no seepage'),
    'message.trtr.tailings_pond_empty': ('池子是空的：拿尾矿右键放进来', 'The pond is empty: right-click with tailings'),
    'message.trtr.pond_full': ('池子满了', 'The pond is full'),
    'message.trtr.waste_dumped': ('废液流进了地里，这一带的水要脏一阵子', 'The waste soaks away; the water round here will be foul for a while'),
    'message.trtr.no_fish': ('水太脏，没有鱼', 'The water is too foul for fish'),
    'tooltip.trtr.neutralization_pond': ('投石灰，中和所在区块水里的酸；投硫磺，收水里的汞；废液可以直接倒进来，也可以前后接水管让它流过去。沉下的石膏、金属渣空手取。坐在三合土上快一半',
                                         'Charge with lime to neutralise the water of its chunk, with sulfur to take out its mercury; pour waste liquor straight in, or pipe it through from front to back. '
                                         'Take the gypsum and metal sludge out by hand. Half as fast again on tabby'),
    'tooltip.trtr.tailings_pond': ('尾矿放进来，不要丢进河里；沉实后空手取回，还能再选。前后接水管，浑水流过去能沉下六成泥。坐在三合土上清水快一半',
                                   'Put tailings here, not in the river; take them back settled and dress them again. Piped through from front to back, muddy water drops three fifths of its mud. Clears water half as fast again on tabby'),
    'tooltip.trtr.sulfide_waste': ('露天堆放会放出臭鸡蛋味的气体', 'Left in the open it gives off a gas that smells of rotten eggs'),
    'tooltip.trtr.ground_slag': ('矿渣水泥的原料', 'Raw material for slag cement'),
    'tooltip.trtr.iron_red_pigment': ('两份黄铁矿烧渣研细', 'Two lots of pyrite cinder ground together'),
    'commands.trtr.pollution.report': (
        '区块 [%s, %s]：酸性气体 %s，粉尘 %s，废水 %s，固体废物 %s（铅 %s，砷 %s，肥分 %s，汞 %s）；风向 %s；规则%s',
        'Chunk [%s, %s]: acid gas %s, dust %s, waste water %s, solid waste %s (lead %s, arsenic %s, nutrients %s, mercury %s); '
        'wind to %s; rule %s'),
    'commands.trtr.pollution.survey': ('清点：废渣 %s 块（其中硫化物 %s 块），淋湿的产酸岩石 %s 块',
                                       'Survey: %s waste blocks (%s sulfide), %s wet acid-generating rocks'),
    'commands.trtr.pollution.on': ('开启', 'on'),
    'commands.trtr.pollution.off': ('关闭', 'off'),
})

# Keep vanilla recipe IDs, cooking times and experience while carrying mercury and rot from raw to cooked.
for fish in ('cod', 'salmon', 'beef', 'porkchop', 'mutton', 'chicken', 'rabbit'):
    for suffix, method, ticks in [('_from_campfire_cooking', 'cooking', 600), ('', 'smelting', 200),
                                  ('_from_smoking', 'smoking', 100)]:
        write(f'data/minecraft/recipe/cooked_{fish}{suffix}.json', {
            'type': f'trtr:tainted_{method}', 'category': 'food', 'cookingtime': ticks, 'experience': 0.35,
            'ingredient': {'item': f'minecraft:{fish}'}, 'result': {'id': f'minecraft:cooked_{fish}'}})

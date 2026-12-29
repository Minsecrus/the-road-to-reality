"""Environment module (docs/018 pollution and environment, docs/015 consequences): treatment ponds, waste blocks,
waste-utilisation recipes, pollution tags, translations."""
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, tag, unlock, write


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
POND_SIDES = {'side': 'pond_side', 'bottom': 'pond_bottom'}
cube('neutralization_pond', {**POND_SIDES, 'top': 'neutralization_pond_top'})
cube('tailings_pond', {**POND_SIDES, 'top': 'tailings_pond_top'})
cube('sulfide_waste')
cube('slag_bricks')
cube('slag_paving')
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
    'message.trtr.neutralization_pond': ('石灰 %s 份；这里的水 pH %s', 'Lime: %s charges; the water here is pH %s'),
    'message.trtr.tailings_pond': ('尾矿 %s 件，还要沉 %s 秒', '%s tailings, %s s more to settle'),
    'message.trtr.tailings_pond_empty': ('池子是空的：拿尾矿右键放进来', 'The pond is empty: right-click with tailings'),
    'message.trtr.pond_full': ('池子满了', 'The pond is full'),
    'message.trtr.waste_dumped': ('废液流进了地里，这一带的水要脏一阵子', 'The waste soaks away; the water round here will be foul for a while'),
    'message.trtr.no_fish': ('水太脏，没有鱼', 'The water is too foul for fish'),
    'tooltip.trtr.neutralization_pond': ('投石灰，中和所在区块水里的酸；废液可以直接倒进来',
                                         'Charge with lime to neutralise the water of its chunk; waste liquor can be poured straight in'),
    'tooltip.trtr.tailings_pond': ('尾矿放进来，不要丢进河里；沉实后空手取回，还能再选',
                                   'Put tailings here, not in the river; take them back settled and dress them again'),
    'tooltip.trtr.sulfide_waste': ('露天堆放会放出臭鸡蛋味的气体', 'Left in the open it gives off a gas that smells of rotten eggs'),
    'tooltip.trtr.ground_slag': ('矿渣水泥的原料', 'Raw material for slag cement'),
    'tooltip.trtr.iron_red_pigment': ('两份黄铁矿烧渣研细', 'Two lots of pyrite cinder ground together'),
    'commands.trtr.pollution.report': (
        '区块 [%s, %s]：酸性气体 %s，粉尘 %s，废水 %s，固体废物 %s（铅 %s，砷 %s，肥分 %s）；风向 %s；规则%s',
        'Chunk [%s, %s]: acid gas %s, dust %s, waste water %s, solid waste %s (lead %s, arsenic %s, nutrients %s); '
        'wind to %s; rule %s'),
    'commands.trtr.pollution.survey': ('清点：废渣 %s 块（其中硫化物 %s 块），淋湿的产酸岩石 %s 块',
                                       'Survey: %s waste blocks (%s sulfide), %s wet acid-generating rocks'),
    'commands.trtr.pollution.on': ('开启', 'on'),
    'commands.trtr.pollution.off': ('关闭', 'off'),
})

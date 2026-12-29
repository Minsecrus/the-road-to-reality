"""M4b chemworks (docs/014 M4b): cement and concrete. Recipes, models, loot, tags, translations.

Kiln, millstone and curing behaviour live in code (com.trtr.chemworks, com.trtr.process.CementRules).
Textures are not painted here: see scripts/texture_requests/chemworks.md.
"""
from trtr_gen import (FACING_ROTATION, block_item_model, block_loot, drops_self, item_model, lang, pool, shaped,
                      shapeless, tag, unlock, write)

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]
ITEMS = ['cement_raw_mix', 'cement_raw_meal', 'cement_clinker', 'ground_clinker', 'cement', 'reinforcing_bar']
CUBES = {'formwork': 'axe', 'fresh_concrete': 'shovel', 'fresh_reinforced_concrete': 'shovel',
         'cast_concrete': 'pickaxe', 'reinforced_concrete': 'pickaxe'}

for name in ITEMS:
    item_model(name)

for name, tool in CUBES.items():
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')

write('assets/trtr/models/block/cement_kiln.json', {
    'parent': 'minecraft:block/orientable', 'textures': {
        'top': 'trtr:block/cement_kiln_top', 'side': 'trtr:block/cement_kiln_side',
        'front': 'trtr:block/cement_kiln_front'}})
write('assets/trtr/blockstates/cement_kiln.json', {'variants': {
    f'facing={facing}': {'model': 'trtr:block/cement_kiln', **({'y': rotation} if rotation else {})}
    for facing, rotation in FACING_ROTATION.items()}})
block_item_model('cement_kiln')
tag('block', 'mineable/pickaxe', ['trtr:cement_kiln'], 'minecraft')

for name in ['cement_kiln', 'formwork', 'cast_concrete', 'reinforced_concrete']:
    drops_self(name)
# Concrete dug out before it has set is only wet stones.
for name in ['fresh_concrete', 'fresh_reinforced_concrete']:
    block_loot(name, [pool('minecraft:gravel', SURVIVES)])

# ---- recipes
shapeless('cement_raw_mix', ['limestone', 'limestone', 'minecraft:clay_ball', 'minecraft:sand'], count=4)
shapeless('cement', ['ground_clinker'] * 8 + ['gypsum_powder'], count=8)
shaped('formwork', ['PSP', 'S S', 'PSP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shapeless('fresh_concrete', ['cement'] + ['minecraft:sand'] * 2 + ['minecraft:gravel'] * 4 + ['minecraft:water_bucket'],
          count=4)
shaped('reinforcing_bar', ['I', 'I', 'I'], {'I': 'minecraft:iron_ingot'}, count=4)
shapeless('fresh_reinforced_concrete', ['fresh_concrete'] * 4 + ['reinforcing_bar'], count=4)
shaped('cement_kiln', ['RIR', 'IGI', 'RIR'],
       {'R': 'refractory_bricks', 'I': 'minecraft:iron_ingot', 'G': 'gearbox'})
for recipe, ingredient in [('cement_raw_mix', 'limestone'), ('cement_kiln', 'cement_raw_mix'),
                           ('cement', 'ground_clinker'), ('fresh_concrete', 'cement'), ('formwork', 'cement'),
                           ('reinforcing_bar', 'cement'), ('fresh_reinforced_concrete', 'reinforcing_bar')]:
    unlock(recipe, ingredient)

lang({
 'item.trtr.cement_raw_mix': ('水泥生料', 'Cement Raw Mix'),
 'item.trtr.cement_raw_meal': ('水泥生料粉', 'Cement Raw Meal'),
 'item.trtr.cement_clinker': ('水泥熟料', 'Cement Clinker'),
 'item.trtr.ground_clinker': ('熟料粉', 'Ground Clinker'),
 'item.trtr.cement': ('水泥', 'Cement'), 'item.trtr.reinforcing_bar': ('钢筋', 'Reinforcing Bar'),
 'block.trtr.cement_kiln': ('水泥回转窑', 'Rotary Cement Kiln'), 'block.trtr.formwork': ('模板', 'Formwork'),
 'block.trtr.fresh_concrete': ('新拌混凝土', 'Fresh Concrete'),
 'block.trtr.fresh_reinforced_concrete': ('新拌钢筋混凝土', 'Fresh Reinforced Concrete'),
 'block.trtr.cast_concrete': ('素混凝土', 'Plain Concrete'),
 'block.trtr.reinforced_concrete': ('钢筋混凝土', 'Reinforced Concrete'),
 'substance.trtr.alite': ('硅酸三钙', 'Tricalcium silicate'),
 'message.trtr.cement_kiln': ('%s · 转速 %s%% · 燃料 %s · 生料 %s · 熟料 %s',
                              '%s · speed %s%% · fuel %s · meal %s · clinker %s'),
 'message.trtr.concrete_setting': ('还要 %s 秒才硬', 'Sets in %s more seconds'),
 'message.trtr.concrete_hard': ('已经硬了', 'It has set'),
 'tooltip.trtr.cement_raw_mix': ('用磨盘磨细再进窑', 'Grind it in a millstone before firing'),
 'tooltip.trtr.cement_raw_meal': ('进水泥回转窑烧成熟料', 'Fire it in the rotary cement kiln'),
 'tooltip.trtr.cement_clinker': ('用磨盘磨成熟料粉', 'Grind it in a millstone'),
 'tooltip.trtr.ground_clinker': ('掺一点石膏粉才不会一加水就结块', 'Needs a little gypsum, or it sets the moment it is wetted'),
 'tooltip.trtr.cement_kiln': ('接机械动力；木炭烧得够热，木柴不够；转得慢窑温上不去',
                              'Needs mechanical power. Charcoal is hot enough, firewood is not; a slow drum stays too cool'),
 'tooltip.trtr.formwork': ('围住四面、托住底，再浇混凝土', 'Close in the sides and the bottom, then pour'),
 'tooltip.trtr.fresh_concrete': ('只能浇在四面围住、有底的地方；10 分钟硬化，拆模早了会塌',
                                 'Pour only where the sides are closed and the bottom is solid. Sets in 10 minutes; strip it early and it slumps'),
 'tooltip.trtr.fresh_reinforced_concrete': ('浇法与新拌混凝土相同，硬化后能架梁和悬挑',
                                            'Poured like fresh concrete; once set it can span and overhang'),
 'tooltip.trtr.cast_concrete': ('只受压：下面必须有支点', 'Strong only in compression: it must rest on something'),
 'tooltip.trtr.reinforced_concrete': ('梁跨 12 格，悬挑 3 格', 'Spans 12 blocks, overhangs 3'),
})

# ======================================================================
# M4b 酸与碱（docs/014）：硝田、硫酸、盐酸与芒硝、硝酸、纯碱、苛化、漂白、化肥。
# ======================================================================

ACID_ITEMS = ['nitre_dirt', 'saltpeter', 'salt_cake', 'black_ash_charge', 'black_ash', 'soda_ash',
              'caustic_soda', 'bleaching_powder', 'platinum_net', 'vanadium_catalyst', 'crude_ammonia_liquor']
for name in ACID_ITEMS:
    item_model(name)


def faces(texture):
    return {face: {'texture': texture} for face in ['north', 'south', 'east', 'west', 'up', 'down']}


def element(start, end):
    return {'from': start, 'to': end, 'faces': faces('#all')}


def tub(x0, x1, height, wall=1, floor=1):
    return [element([x0, 0, x0], [x1, floor, x1]),
            element([x0, floor, x0], [x1, height, x0 + wall]), element([x0, floor, x1 - wall], [x1, height, x1]),
            element([x0, floor, x0 + wall], [x0 + wall, height, x1 - wall]),
            element([x1 - wall, floor, x0 + wall], [x1, height, x1 - wall])]


def device(name, tool, elements=None):
    if elements is None:
        write(f'assets/trtr/models/block/{name}.json', {
            'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    else:
        write(f'assets/trtr/models/block/{name}.json', {
            'parent': 'minecraft:block/block',
            'textures': {'all': f'trtr:block/{name}', 'particle': f'trtr:block/{name}'}, 'elements': elements})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
    drops_self(name)


device('nitre_bed', 'axe', tub(0, 16, 10, 2, 2))
device('bell_jar', 'pickaxe', [element([3, 2, 3], [13, 14, 13]), element([6, 14, 6], [10, 16, 10]),
                               element([2, 0, 2], [14, 2, 14])])
device('lead_chamber', 'pickaxe')
device('glover_tower', 'pickaxe')
device('gay_lussac_tower', 'pickaxe')
device('contact_converter', 'pickaxe')
device('carbonating_tower', 'pickaxe')
device('bleach_chamber', 'pickaxe')
# 铅锅：流体模块的容器（VesselKind.LEAD_EVAPORATING_PAN），本模块出数据
device('lead_evaporating_pan', 'pickaxe', tub(0, 16, 5, 1, 1))

# 硫磺炉带 facing 与 lit
for lit in [False, True]:
    model = 'sulfur_burner' + ('_lit' if lit else '')
    write(f'assets/trtr/models/block/{model}.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'top': 'trtr:block/sulfur_burner_top', 'side': 'trtr:block/sulfur_burner_side',
        'front': 'trtr:block/sulfur_burner_front' + ('_lit' if lit else '')}})
write('assets/trtr/blockstates/sulfur_burner.json', {'variants': {
    f'facing={facing},lit={str(lit).lower()}': {'model': 'trtr:block/sulfur_burner' + ('_lit' if lit else ''),
                                                **({'y': rotation} if rotation else {})}
    for facing, rotation in FACING_ROTATION.items() for lit in [False, True]}})
block_item_model('sulfur_burner')
tag('block', 'mineable/pickaxe', ['trtr:sulfur_burner'], 'minecraft')
drops_self('sulfur_burner')

# ---- recipes
LEAD_SHEET = 'lead_sheet'
shaped('nitre_bed', ['P P', 'PDP', 'PPP'], {'P': '#minecraft:planks', 'D': 'minecraft:dirt'})
shapeless('bell_jar', ['glass_cylinder', 'glass_flask'])
shaped('sulfur_burner', ['R R', 'R R', 'RRR'], {'R': 'refractory_brick'})
shaped('lead_chamber', ['LLL', 'L L', 'LLL'], {'L': LEAD_SHEET})
shaped('glover_tower', ['LBL', 'L L', 'LBL'], {'L': LEAD_SHEET, 'B': 'minecraft:brick'})
shaped('gay_lussac_tower', ['LGL', 'L L', 'LGL'], {'L': LEAD_SHEET, 'G': 'glass_tube'})
shaped('contact_converter', ['IRI', 'RGR', 'IRI'], {'I': 'minecraft:iron_ingot', 'R': 'refractory_brick', 'G': 'gas_pipe'})
shaped('carbonating_tower', ['BCB', 'B B', 'BCB'], {'B': 'minecraft:brick', 'C': 'ceramic_pipe'})
shaped('bleach_chamber', ['LLL', 'L L', 'PPP'], {'L': LEAD_SHEET, 'P': '#minecraft:planks'})
shaped('lead_evaporating_pan', ['L L', 'LLL'], {'L': LEAD_SHEET})
shapeless('black_ash_charge', ['salt_cake', 'limestone', 'minecraft:charcoal'])
shapeless('black_powder', ['saltpeter'] * 6 + ['sulfur', 'charcoal_powder'], count=8)
shapeless('fuse', ['minecraft:string', 'black_powder'], count=2)
shapeless('nitre_fertilizer', ['saltpeter'])
shapeless('potash_fertilizer', ['potash'])
# 晶体整理与化验试剂：分支逻辑在代码里（CrystalsRecipe、AssayReagentRecipe）
write('data/trtr/recipe/chem_crystals.json', {'type': 'trtr:chem_crystals', 'category': 'misc'})
write('data/trtr/recipe/assay_mixing.json', {'type': 'trtr:assay_mixing', 'category': 'misc'})
for recipe, ingredient in [('nitre_bed', 'manure'), ('bell_jar', 'glass_flask'), ('sulfur_burner', 'sulfur'),
                           ('lead_chamber', 'lead_sheet'), ('glover_tower', 'lead_sheet'),
                           ('gay_lussac_tower', 'lead_sheet'), ('contact_converter', 'gas_pipe'),
                           ('carbonating_tower', 'ceramic_pipe'), ('bleach_chamber', 'bleaching_powder'),
                           ('lead_evaporating_pan', 'lead_sheet'), ('black_ash_charge', 'salt_cake'),
                           ('black_powder', 'saltpeter'), ('fuse', 'black_powder'),
                           ('nitre_fertilizer', 'saltpeter'), ('potash_fertilizer', 'potash')]:
    unlock(recipe, ingredient)

lang({
 'item.trtr.nitre_dirt': ('硝土', 'Nitre Dirt'),
 'item.trtr.saltpeter': ('硝石', 'Saltpetre'),
 'item.trtr.salt_cake': ('芒硝', 'Salt Cake'),
 'item.trtr.black_ash_charge': ('黑灰料', 'Black Ash Charge'),
 'item.trtr.black_ash': ('黑灰', 'Black Ash'),
 'item.trtr.soda_ash': ('纯碱', 'Soda Ash'),
 'item.trtr.caustic_soda': ('烧碱', 'Caustic Soda'),
 'item.trtr.bleaching_powder': ('漂白粉', 'Bleaching Powder'),
 'item.trtr.platinum_net': ('铂网', 'Platinum Gauze'),
 'item.trtr.vanadium_catalyst': ('钒触媒', 'Vanadium Catalyst'),
 'item.trtr.crude_ammonia_liquor': ('粗氨水', 'Crude Ammonia Liquor'),
 'block.trtr.nitre_bed': ('硝田', 'Nitre Bed'),
 'block.trtr.bell_jar': ('玻璃钟罩', 'Glass Bell Jar'),
 'block.trtr.sulfur_burner': ('硫磺炉', 'Sulfur Burner'),
 'block.trtr.lead_chamber': ('铅室', 'Lead Chamber'),
 'block.trtr.glover_tower': ('格洛弗塔', 'Glover Tower'),
 'block.trtr.gay_lussac_tower': ('盖吕萨克塔', 'Gay-Lussac Tower'),
 'block.trtr.contact_converter': ('转化器', 'Contact Converter'),
 'block.trtr.carbonating_tower': ('碳化塔', 'Carbonating Tower'),
 'block.trtr.bleach_chamber': ('漂白粉室', 'Bleach Chamber'),
 'block.trtr.lead_evaporating_pan': ('铅锅', 'Lead Pan'),
 'substance.trtr.nitric_oxide': ('一氧化氮', 'Nitric oxide'),
 'substance.trtr.nitrogen_dioxide': ('二氧化氮', 'Nitrogen dioxide'),
 'substance.trtr.sodium_bisulfate': ('硫酸氢钠', 'Sodium bisulfate'),
 'substance.trtr.potassium_bisulfate': ('硫酸氢钾', 'Potassium bisulfate'),
 'substance.trtr.ammonium_chloride': ('氯化铵', 'Ammonium chloride'),
 'substance.trtr.ammonium_sulfate': ('硫酸铵', 'Ammonium sulfate'),
 'substance.trtr.monocalcium_phosphate': ('过磷酸钙', 'Monocalcium phosphate'),
 'substance.trtr.sodium_sulfide': ('硫化钠', 'Sodium sulfide'),
 'substance.trtr.potassium_sulfide': ('硫化钾', 'Potassium sulfide'),
 'substance.trtr.manganese_chloride': ('氯化锰', 'Manganese chloride'),
 'substance.trtr.calcium_hypochlorite': ('次氯酸钙', 'Calcium hypochlorite'),
 'substance.trtr.platinum': ('铂', 'Platinum'),
 'substance.trtr.vanadium_pentoxide': ('五氧化二钒', 'Vanadium pentoxide'),
 'message.trtr.nitre_bed.charging': ('装料：粪 %s/%s · 石灰 %s/%s · 草木灰 %s/%s',
                                     'Charging: manure %s/%s, lime %s/%s, ash %s/%s'),
 'message.trtr.nitre_bed.ripening': ('还要沤 %s 秒', 'Ripening: %s seconds to go'),
 'message.trtr.nitre_bed.ripe': ('熟了，空手挖出硝土', 'Ripe: dig out the nitre dirt with an empty hand'),
 'message.trtr.bell_jar.status': ('硫 %s mol · 硝石 %s mol · %s', 'Sulfur %s mol, nitre %s mol, %s'),
 'message.trtr.bell_jar.sealed': ('水封好了', 'the seal holds'),
 'message.trtr.bell_jar.dry': ('下面没有水封', 'no water seal below'),
 'message.trtr.sulfur_burner.status': ('%s · 燃料 %s · 硫 %s mol · 黄铁矿 %s mol · 铁红 %s mol',
                                       '%s · fuel %s · sulfur %s mol · pyrite %s mol · iron red %s mol'),
 'message.trtr.lead_chamber.status': ('%s/%s mB，%s%% · SO₂ %s mol · 硝石 %s mol · %s',
                                      '%s/%s mB at %s%% · SO2 %s mol · nitre %s mol · %s'),
 'message.trtr.lead_chamber.towers': ('两座回收塔都在', 'both recovery towers stand'),
 'message.trtr.lead_chamber.bare': ('没有回收塔：棕烟跑掉', 'no recovery towers: brown smoke escapes'),
 'message.trtr.contact_converter.status': ('%s K · 活性 %s%% · SO₂ %s mol · %s',
                                           '%s K · activity %s%% · SO2 %s mol · %s'),
 'message.trtr.contact_converter.in_window': ('在温度窗口里', 'in the window'),
 'message.trtr.contact_converter.out_window': ('不在 700～900 K 的窗口里', 'outside the 700-900 K window'),
 'message.trtr.carbonating_tower.status': ('%s/%s mB，%s K · CO₂ %s mol · 沉淀 %s mol',
                                           '%s/%s mB at %s K · CO2 %s mol · sediment %s mol'),
 'message.trtr.bleach_chamber.status': ('%s K · 石灰 %s mol · 氯 %s mol · 漂白粉 %s mol',
                                        '%s K · lime %s mol · chlorine %s mol · bleach %s mol'),
 'reaction.trtr.sulfur_combustion': ('硫磺烧出呛人的气', 'Burning sulfur gave a choking gas'),
 'reaction.trtr.chamber_oxidation': ('铅室的水雾里凝出了酸', 'Acid condensed in the chamber mist'),
 'reaction.trtr.nitric_oxide_oxidation': ('无色的气遇空气变棕', 'The colourless gas browned in air'),
 'reaction.trtr.contact_oxidation': ('炉气穿过热催化剂变成了白雾', 'The gas turned to white fumes over the hot catalyst'),
 'reaction.trtr.salt_cake_first': ('盐遇酸冒出刺鼻的气', 'Salt and vitriol gave a sharp gas'),
 'reaction.trtr.salt_cake_second': ('高温把盐饼烧成芒硝', 'Strong heat finished the salt cake'),
 'reaction.trtr.nitric_from_nitre': ('硝石和浓酸蒸出了硝酸', 'Nitre and vitriol distilled aqua fortis'),
 'reaction.trtr.leblanc_reduction': ('芒硝和炭烧成了黑灰', 'Salt cake and coal burned to black ash'),
 'reaction.trtr.leblanc_exchange': ('黑灰里长出了纯碱', 'Soda formed in the black ash'),
 'reaction.trtr.solvay_carbonation': ('冷的氨盐水里析出了白粉', 'A white powder settled out of the cold liquor'),
 'reaction.trtr.bicarbonate_calcination': ('小苏打一烤就轻了', 'The baking soda lost weight in the fire'),
 'reaction.trtr.ammonia_recovery': ('石灰把氨又赶了出来', 'Lime drove the ammonia out again'),
 'reaction.trtr.weldon_chlorine': ('锰泥和盐酸冒出黄绿的气', 'Manganese mud and spirit of salt gave a yellow-green gas'),
 'reaction.trtr.bleaching_powder': ('石灰吃下了氯气', 'The lime drank up the chlorine'),
 'reaction.trtr.ammonium_chloride_formation': ('两股气相遇冒白烟', 'Two gases met in white smoke'),
 'reaction.trtr.ammonium_sulfate_formation': ('氨水和酸成了氮肥', 'Ammonia and acid made a fertiliser'),
 'reaction.trtr.superphosphate': ('骨灰遇酸成了磷肥', 'Bone ash and acid made a fertiliser'),
 'reaction.trtr.black_powder': ('硝、硫、炭一点就炸', 'Nitre, sulfur and charcoal went off with a bang'),
 'tooltip.trtr.nitre_dirt': ('在浸出槽里淋洗，硝水配草木灰液', 'Leach it; the liquor wants potash lye'),
 'tooltip.trtr.saltpeter': ('火药、肥料、铅室的硝、硝酸的料', 'Powder, fertiliser, chamber nitre, aqua fortis'),
 'tooltip.trtr.salt_cake': ('配石灰石和煤做黑灰料', 'With limestone and coal it makes black ash charge'),
 'tooltip.trtr.black_ash_charge': ('进陶窑烧到 1150 K 以上', 'Fire it past 1150 K in a kiln'),
 'tooltip.trtr.black_ash': ('在浸出槽里泡：碱进水，臭渣沉底', 'Steep it: the soda dissolves, the stinking waste stays'),
 'tooltip.trtr.soda_ash': ('玻璃、苛化、锅炉软水', 'Glass, causticising, boiler water'),
 'tooltip.trtr.caustic_soda': ('纯碱加石灰苛化、蒸干而成', 'Boiled down from causticised soda'),
 'tooltip.trtr.bleaching_powder': ('漂白、消毒净水', 'Bleaching and disinfecting'),
 'tooltip.trtr.platinum_net': ('接触法催化剂；砷让它不可逆地失活', 'Contact catalyst; arsenic kills it for good'),
 'tooltip.trtr.vanadium_catalyst': ('耐砷，活性七成', 'Shrugs off arsenic at 70% activity'),
 'tooltip.trtr.crude_ammonia_liquor': ('副产焦炉的氨水（暂为替身物品）', 'Coke-oven liquor (stand-in item for now)'),
 'tooltip.trtr.nitre_bed': ('2 粪、1 石灰、1 草木灰，沤 3 个游戏日', 'Two manure, one lime, one ash; three game days'),
 'tooltip.trtr.bell_jar': ('架在盛水的容器上，装硫和硝石，火把点燃', 'Set it over a vessel of water, charge sulfur and nitre, light it'),
 'tooltip.trtr.sulfur_burner': ('烧硫磺或焙烧黄铁矿，炉气沿气管走；黄铁矿的烟带砷',
                                'Burns sulfur or roasts pyrite into the gas line; pyrite smoke carries arsenic'),
 'tooltip.trtr.lead_chamber': ('接气管，装水和硝石；室酸至多 65%', 'Pipe in the gas, charge water and nitre; chamber acid tops at 65%'),
 'tooltip.trtr.glover_tower': ('贴着铅室砌：和盖吕萨克塔一起把硝耗降到十分之一',
                               'Build it against the chamber: with the Gay-Lussac tower it cuts the nitre tenfold'),
 'tooltip.trtr.gay_lussac_tower': ('贴着铅室砌：收回尾气里的氮氧化物', 'Build it against the chamber: it catches the brown smoke'),
 'tooltip.trtr.contact_converter': ('下面架火到 700～900 K，装铂网或钒触媒', 'Fire it to 700-900 K and fit a catalyst'),
 'tooltip.trtr.carbonating_tower': ('倒入氨盐水、接 CO₂；液温过 310 K 不析出', 'Fill with ammoniacal brine and pipe in CO2; above 310 K nothing settles'),
 'tooltip.trtr.bleach_chamber': ('摊上熟石灰，接氯气；别加热', 'Spread slaked lime and pipe in the chlorine; keep it cool'),
 'tooltip.trtr.lead_evaporating_pan': ('室酸蒸到 78% 为止，再浓蚀穿铅锅', 'Boil chamber acid to 78%; past that it eats the lead'),
})
print('Chemworks data generated.')

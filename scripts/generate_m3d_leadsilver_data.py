"""M3d lead, silver, zinc and mercury (docs/013 M3d and the vitriol, cement-copper and sulfur side lines).

Recipes, models, loot, tags and translations of the `leadsilver` module (com.trtr.leadsilver).
"""
from model_kit.fire import Model, Solid, facing_states, masonry, plain_states
from trtr_gen import block_item_model, drops_self, item_model, lang, overlay_states, shaped, surface_model, tag, unlock, write

ITEMS = ['litharge', 'amalgam', 'brass_fitting', 'lead_ingot', 'crude_lead', 'lead_sheet', 'solder', 'liquation_cake', 'silver_button', 'silver_ingot',
         'zinc_ingot', 'brass_ingot', 'bone_ash', 'cupel', 'spent_cupel', 'mercury_flask', 'sulfur', 'green_vitriol',
         'cementation_crucible']
FURNACES = ['cupellation_hearth', 'zinc_retort']
BLOCKS = ['lead_pan', 'weathering_bed'] + FURNACES

# ---- recipes. Every shape here is checked against all other recipes by LeadSilverGameTests.recipesAreUnique.
shaped('lead_sheet', ['LL'], {'L': '#c:ingots/lead'})
unlock('lead_sheet', 'lead_ingot')
shaped('cupel', ['AA', 'AA'], {'A': 'bone_ash'})
unlock('cupel', 'bone_ash')
shaped('lead_pan', ['P ', 'PP'], {'P': 'iron_plate'})
unlock('lead_pan', 'iron_plate')
shaped('cupellation_hearth', ['BB', 'BA'], {'B': 'minecraft:brick', 'A': 'bone_ash'})
unlock('cupellation_hearth', 'bone_ash')
shaped('zinc_retort', ['JB', 'BB'], {'J': 'jar', 'B': 'minecraft:brick'})
unlock('zinc_retort', 'jar')
shaped('weathering_bed', ['SS', 'PP'], {'S': 'minecraft:stick', 'P': '#minecraft:planks'})
unlock('weathering_bed', 'ore_chunk')
write('data/trtr/recipe/brass_pack.json', {'type': 'trtr:brass_pack', 'category': 'misc'})
write('data/trtr/recipe/amalgamation.json', {'type': 'trtr:amalgamation', 'category': 'misc'})
unlock('amalgamation', 'mercury_flask')
# Brass and solder get consumers (docs/013: brass for instruments, valves, bearings and fittings; solder for joints).
from trtr_gen import shapeless  # noqa: E402
shapeless('brass_fitting', ['#c:ingots/brass'], count=2)
shaped('valve_from_brass', ['S', 'F', 'B'], {'S': 'minecraft:stick', 'F': 'brass_fitting', 'B': 'minecraft:brick'}, output='valve')
shapeless('pressure_gauge_from_brass', ['brass_fitting', 'brass_fitting', 'glass_lens'], output='pressure_gauge')
shapeless('water_gauge_from_brass', ['brass_fitting', 'glass_tube'], output='water_gauge')
shapeless('spyglass_from_brass', ['brass_fitting', 'glass_lens', 'glass_lens'], output='minecraft:spyglass')
# Soldered joints: two sheets of lead and a stick of solder make four lengths of pipe (six ingots make four without).
shaped('lead_pipe_soldered', ['LS', 'L '], {'L': 'lead_sheet', 'S': 'solder'}, output='lead_pipe', count=6)
# Lead burnt to litharge on purpose: a lead ingot calcined in the kiln (the cupellation hearth rakes it off as well).
for recipe, ingredient in {'brass_fitting': 'brass_ingot', 'valve_from_brass': 'brass_fitting',
                           'pressure_gauge_from_brass': 'brass_fitting', 'water_gauge_from_brass': 'brass_fitting',
                           'spyglass_from_brass': 'brass_fitting', 'lead_pipe_soldered': 'solder'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ITEMS:
    item_model(name)

# ---- block models
def cupellation_hearth(lit, flash, cupel=True):
    """Brick furnace with a stoke arch; in the bed on top sits the cupel, and in it the lead or, at the flash, the silver.
    cupel=False: the bed is empty (docs/033, `fitted`)."""
    name = 'cupellation_hearth'
    picture = f'{name}_top' + ('_flash' if flash else '')
    brick = masonry(f'{name}_front' + ('_lit' if lit else ''), f'{name}_side', f'{name}_top', 'fire/hot_brick' if lit else 'fire/soot_brick',
                    floor='fire/embers' if lit else None)
    brick['bed'] = {'in': 'fire/hot_brick' if lit else 'fire/soot_brick', 'in_u': 'fire/embers' if lit else 'fire/coals', 'glow': lit}
    body = Solid(**brick).fill(0, 0, 0, 16, 16, 16, 'wall')
    body.mouth({(10, 10): (5, 10), (11, 14): (4, 11)}, 4, 'fire' if lit else 'back', 'lining')
    body.well({(4, 11): (4, 11)}, 3, 'bed', 'lining')
    model = Model(f'{name}_side').add(body)
    if not cupel:
        return model
    model.cyl('y', 8, 8, 2.9, 12.9, 13.5, 'trim:enamel', ends='')
    model.tube('y', 8, 8, 3.7, 1, 13.25, 15, 'trim:enamel')
    return model.box(5.2, 13.5, 5.2, 10.8, 14.25, 10.8, picture, only='u', glow=flash)


names = {}
for lit in [False, True]:
    for flash in [False, True]:
        name = 'cupellation_hearth' + ('_lit' if lit else '') + ('_flash' if flash else '')
        cupellation_hearth(lit, flash).write(name)
        names[f'lit={str(lit).lower()},flash={str(flash).lower()},fitted=true'] = name
    bare = 'cupellation_hearth' + ('_lit' if lit else '') + '_bare'
    cupellation_hearth(lit, False, cupel=False).write(bare)
    names[f'lit={str(lit).lower()},fitted=false'] = bare
facing_states('cupellation_hearth', names)


def zinc_retort(lit):
    """The clay retort hangs mouth down in a brick shaft: its lid on top, the fire slot in front, and below, in a
    niche of their own, the receiver."""
    brick = masonry('zinc_retort_front' + ('_lit' if lit else ''), 'zinc_retort_side', 'zinc_retort_top',
                    'fire/hot_brick' if lit else 'fire/soot_brick', floor='fire/embers' if lit else None)
    brick['niche'] = {**brick['wall'], 'in': 'fire/soot_brick', 'in_u': 'fire/soot_brick', 'in_n': 'fire/soot_brick'}
    body = Solid(**brick).fill(0, 0, 0, 16, 14, 16, 'wall')
    body.front(4, 5, 12, 7, 4, 'fire' if lit else 'back', 'lining').front(4, 10, 12, 15, 5, 'niche', 'niche')
    model = Model('zinc_retort_side').add(body)
    model.cyl('y', 8, 2.7, 2.1, 1, 4, 'trim:copper').tube('y', 8, 2.7, 2.5, 0.75, 3.5, 4.75, 'trim:copper')
    model.box(7.25, 4.75, 2, 8.75, 6, 3.5, 'trim:copper', hide='u')
    model.cyl('y', 8, 8.5, 6, 13, 15, 'zinc_retort_top', ends='b')
    return model.tube('y', 8, 9, 2.9, 0.9, 14.5, 16, 'trim:enamel')


for lit in [False, True]:
    zinc_retort(lit).write('zinc_retort' + ('_lit' if lit else ''))
facing_states('zinc_retort', {'lit=false': 'zinc_retort', 'lit=true': 'zinc_retort_lit'})

pan = Model('lead_pan')
pan.box(4, 0, 4, 12, 1, 12, 'lead_pan').cyl('y', 8, 8, 5.25, 1, 2.5, 'lead_pan', ends='a')
pan.tube('y', 8, 8, 6.25, 1, 2, 5.5, 'lead_pan', ends='a').tube('y', 8, 8, 7, 1.75, 5, 6, 'lead_pan')
for x in (0, 14.5):  # drop handles on two sides
    pan.box(x, 3, 6, x + 1.5, 4, 10, 'trim:wrought').box(x, 4, 6, x + 1.5, 5, 7, 'trim:wrought').box(x, 4, 9, x + 1.5, 5, 10, 'trim:wrought')
pan.write('lead_pan')
plain_states('lead_pan', {'': 'lead_pan'})
# What lies in the pan (docs/033): `fill` sets the height, `molten` whether it is a cold charge or bright liquid lead.
# A cross of two sheets keeps inside the octagon of the wall.
for fill, y in ((1, 2.75), (2, 4)):
    for molten, texture in ((False, 'look/lead_charge'), (True, 'lead_pan_melt')):
        surface_model(f'lead_pan_{"melt" if molten else "charge"}_{fill}',
                      [[2.75, y, 5], [5, y, 2.75]], [[13.25, y, 11], [11, y, 13.25]], texture, glow=molten, particle='lead_pan')
overlay_states('lead_pan', [({'fill': str(fill), 'molten': str(molten).lower()}, f'lead_pan_{"melt" if molten else "charge"}_{fill}')
                            for fill in (1, 2) for molten in (False, True)])

# A boarded frame on the ground, corner posts outside, the weathering ore heaped above the boards.
# How much ore lies on it follows `fill` (docs/033): bare boards, a low layer, the full heap.
for fill in (0, 1, 2):
    bed = Model('weathering_bed_frame')
    heap = Solid(ore={'*': 'weathering_bed_heap', 'in': 'weathering_bed_heap'})
    if fill == 2:
        heap.fill(1, 1, 1, 15, 5, 15, 'ore')
        for level, (x0, z0, x1, z1) in enumerate([(1, 1, 15, 15), (2, 1, 14, 14), (3, 3, 13, 12), (5, 4, 11, 10)]):
            heap.fill(x0, 5 + level, z0, x1, 6 + level, z1, 'ore')
        heap.fill(2, 6, 11, 5, 7, 14, 'ore').fill(11, 7, 9, 14, 8, 13, 'ore').fill(3, 7, 2, 6, 8, 4, 'ore')
    elif fill == 1:
        heap.fill(2, 1, 2, 14, 2, 14, 'ore').fill(3, 2, 3, 12, 3, 13, 'ore').fill(5, 3, 5, 10, 4, 11, 'ore')
    bed.add(heap).box(2, 0, 2, 14, 1, 14, 'weathering_bed_frame', only='d' if fill == 2 else 'ud')
    bed.box(2, 0, 0.25, 14, 6.25, 1.25, 'weathering_bed_frame', hide='ew').box(2, 0, 14.75, 14, 6.25, 15.75, 'weathering_bed_frame', hide='ew')
    bed.box(0.25, 0, 2, 1.25, 6.25, 14, 'weathering_bed_frame', hide='ns').box(14.75, 0, 2, 15.75, 6.25, 14, 'weathering_bed_frame', hide='ns')
    for x in (0, 14):
        for z in (0, 14):
            bed.box(x, 0, z, x + 2, 7, z + 2, 'fire/pole', u='trim:oak')
    bed.write('weathering_bed' + ('' if fill == 2 else f'_{fill}'))
plain_states('weathering_bed', {'fill=0': 'weathering_bed_0', 'fill=1': 'weathering_bed_1', 'fill=2': 'weathering_bed'})
for name in BLOCKS:
    block_item_model(name)

# ---- loot
for name in BLOCKS:
    drops_self(name)

# ---- tags
tag('block', 'mineable/pickaxe', ['trtr:lead_pan', 'trtr:cupellation_hearth', 'trtr:zinc_retort'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:weathering_bed'], 'minecraft')
tag('item', 'ingots/lead', ['trtr:lead_ingot'], 'c')
tag('item', 'ingots/zinc', ['trtr:zinc_ingot'], 'c')
tag('item', 'ingots/silver', ['trtr:silver_ingot'], 'c')
tag('item', 'ingots/brass', ['trtr:brass_ingot'], 'c')
tag('item', 'ingots', ['#c:ingots/lead', '#c:ingots/zinc', '#c:ingots/silver', '#c:ingots/brass'], 'c')
tag('item', 'dusts/sulfur', ['trtr:sulfur'], 'c')
tag('item', 'glaze/lead_flux', ['trtr:litharge'])       # lead glaze and lead glass (lime module recipes)
tag('item', 'settler/priced_by_contents', ['trtr:amalgam'])
write('data/trtr/trtr/economy/gaps_leadsilver.json', {'values': {'trtr:litharge': {'0': 5.0, '5': 1.8, '8': 0.5}}})

# ---- translations
t = {
 'item.trtr.lead_ingot': ('铅锭', 'Lead Ingot'), 'item.trtr.crude_lead': ('粗铅', 'Crude Lead'),
 'item.trtr.lead_sheet': ('铅板', 'Lead Sheet'), 'item.trtr.solder': ('焊料', 'Solder'),
 'item.trtr.liquation_cake': ('熔析饼', 'Liquation Cake'),
 'item.trtr.silver_button': ('银扣', 'Silver Button'), 'item.trtr.silver_ingot': ('银锭', 'Silver Ingot'),
 'item.trtr.zinc_ingot': ('锌锭', 'Zinc Ingot'), 'item.trtr.brass_ingot': ('黄铜锭', 'Brass Ingot'),
 'item.trtr.bone_ash': ('骨灰', 'Bone Ash'), 'item.trtr.cupel': ('灰皿', 'Cupel'),
 'item.trtr.spent_cupel': ('吃饱的灰皿', 'Spent Cupel'), 'item.trtr.mercury_flask': ('汞瓶', 'Flask of Mercury'),
 'item.trtr.litharge': ('密陀僧', 'Litharge'), 'item.trtr.amalgam': ('汞齐', 'Amalgam'),
 'item.trtr.brass_fitting': ('黄铜件', 'Brass Fitting'),
 'tooltip.trtr.litharge': ('用锹从灰吹炉的灰皿边上耙出来，或把铅锭放进窑里烧。铅釉、铅玻璃的铅；加炭回炉还原成铅',
                           'Raked off the cupel with a shovel, or a lead ingot burnt in a kiln. The lead of lead glaze and lead glass; charcoal reduces it back'),
 'tooltip.trtr.amalgam': ('一瓶汞和含金银的碎矿合成。进蒸馏罐蒸掉汞，蹲下空手取出金银',
                          'A flask of mercury worked through crushed gold or silver ore. Distil the mercury off in a retort, then sneak-take the metal'),
 'tooltip.trtr.brass_fitting': ('阀芯、轴瓦、管接头：阀门和仪表用', 'Valve plugs, bearings and unions: for valves and gauges'),
 'item.trtr.sulfur': ('硫磺', 'Sulfur'), 'item.trtr.green_vitriol': ('绿矾', 'Green Vitriol'),
 'item.trtr.cementation_crucible': ('渗锌坩埚', 'Cementation Crucible'),
 'block.trtr.lead_pan': ('铅锅', 'Lead Pan'), 'block.trtr.cupellation_hearth': ('灰吹炉', 'Cupellation Hearth'),
 'block.trtr.zinc_retort': ('下行蒸馏罐', 'Descending Retort'), 'block.trtr.weathering_bed': ('风化床', 'Weathering Bed'),

 'tooltip.trtr.lead_ingot': ('软而重。打铅板、铅管，配焊料', 'Soft and heavy. For sheet, pipe and solder'),
 'tooltip.trtr.crude_lead': ('带着银的铅。放在灰皿上灰吹取银', 'Lead that still holds its silver. Cupel it to part them'),
 'tooltip.trtr.lead_sheet': ('酸槽和铅室的衬里', 'Lining for acid tanks and lead chambers'),
 'tooltip.trtr.solder': ('铅锡合金，比铅和锡都易熔', 'Lead and tin; melts lower than either'),
 'tooltip.trtr.liquation_cake': ('含银的铜和铅铸成的饼。放进铅锅，带银的铅先熔出来，铜留在锅底',
                                'Silver-bearing copper cast with lead. In a lead pan the lead sweats out with the '
                                'silver and the copper stays behind'),
 'tooltip.trtr.silver_button': ('灰吹剩下的一粒银。攒够了入坩埚炉浇锭',
                               'The bead left by cupellation. Gather enough and cast an ingot in the crucible'),
 'tooltip.trtr.silver_ingot': ('货币、镜子、焊料', 'Coin, mirrors, solder'),
 'tooltip.trtr.zinc_ingot': ('与铜同炉熔成黄铜', 'Melt it with copper for brass'),
 'tooltip.trtr.brass_ingot': ('铜锌合金，易铸、易切削、耐蚀', 'Copper and zinc: casts well, cuts well, resists corrosion'),
 'tooltip.trtr.bone_ash': ('骨头在窑里烧成的灰。四份压成一只灰皿', 'Bones burnt in a kiln. Four make a cupel'),
 'tooltip.trtr.cupel': ('放进灰吹炉，再放粗铅', 'Set it in a cupellation hearth, then add crude lead'),
 'tooltip.trtr.spent_cupel': ('吸饱了密陀僧。砸碎回炉加炭，铅收得回来',
                             'Soaked with litharge. Smelt it again with charcoal to win the lead back'),
 'tooltip.trtr.mercury_flask': ('沉甸甸的液态金属。蒸气剧毒', 'Heavy liquid metal. Its vapour is poison'),
 'tooltip.trtr.sulfur': ('火药和硫酸的原料', 'For gunpowder and sulfuric acid'),
 'tooltip.trtr.green_vitriol': ('黄铁矿风化长出的绿色晶体。入蒸馏罐干馏，用水接出硫酸',
                               'Green crystals grown on weathered pyrite. Distil it in a retort and catch the '
                               'fumes in water for sulfuric acid'),
 'tooltip.trtr.cementation_crucible': ('铜锭、炉甘石、木炭与坩埚在合成格里封好，入窑烧到亮橙色，右键敲开',
                                      'Seal copper, calamine and charcoal in a crucible, fire it bright orange in '
                                      'a kiln, then use it to break it open'),
 'tooltip.trtr.cementation_crucible.packed': ('已封好，还没烧', 'Sealed, not yet fired'),
 'tooltip.trtr.cementation_crucible.fired': ('烧好了，里面是黄铜', 'Fired: there is brass inside'),
 'tooltip.trtr.lead_pan': ('架在篝火上。投方铅矿和木炭炼铅，空手舀出一锭，蹲下空手刮锅。上面砌烟囱，否则铅烟伤身',
                          'Set it over a campfire. Add galena and charcoal, ladle out an ingot with an empty hand, '
                          'sneak to scrape it clean. Build a chimney above or the fumes will tell on you'),
 'tooltip.trtr.cupellation_hearth': ('放灰皿和粗铅，烧木炭并鼓风，直到出现闪光',
                                    'Set a cupel and crude lead, burn charcoal and work the bellows until the flash'),
 'tooltip.trtr.zinc_retort': ('顶面装料（炉甘石加木炭、朱砂、黄铁矿、绿矾），侧面添柴。空手取锌和硫，玻璃瓶接汞，水罐接酸',
                             'Charge from the top (calamine with charcoal, cinnabar, pyrite, green vitriol), fuel '
                             'from the side. Take zinc and sulfur by hand, mercury with a bottle, acid with a jar of water'),
 'tooltip.trtr.weathering_bed': ('露天堆上黄铁矿或黄铜矿，日晒雨淋长出矾来。空手收，蹲下空手清渣',
                                'Pile pyrite or chalcopyrite on it under the open sky; vitriol grows with sun and '
                                'rain. Gather by hand, sneak to clear the spent ore'),
 'tooltip.trtr.silver_content': ('每百份铅含银 %s 份', 'Silver: %s per hundred of lead'),
 'tooltip.trtr.solder_liquidus': ('含锡 %s%%，%s K 熔化', 'Tin %s%%, melts at %s K'),
 'tooltip.trtr.brass_zinc': ('含锌 %s%%', 'Zinc %s%%'),
 'tooltip.trtr.silver_button_amount': ('银 %s mol', 'Silver %s mol'),

 'message.trtr.lead_pan.empty': ('锅温：%s　空锅', 'Pan: %s, empty'),
 'message.trtr.lead_pan.solid': ('锅温：%s　料还没化开（金属 %s 锭）', 'Pan: %s, not molten yet (metal for %s ingots)'),
 'message.trtr.lead_pan.molten': ('锅温：%s　铅液 %s 锭', 'Pan: %s, molten lead for %s ingots'),
 'message.trtr.cupellation.no_cupel': ('火色：%s　燃料 %s　没有灰皿', 'Fire: %s, fuel %s, no cupel'),
 'message.trtr.cupellation.empty': ('火色：%s　燃料 %s　灰皿空着', 'Fire: %s, fuel %s, the cupel is empty'),
 'message.trtr.cupellation.blowing': ('火色：%s　燃料 %s　皿上还有铅 %s mol', 'Fire: %s, fuel %s, %s mol of lead on the cupel'),
 'message.trtr.cupellation.flash': ('火色：%s　燃料 %s　闪光！皿上只剩银扣', 'Fire: %s, fuel %s. The flash: only silver is left'),
 'message.trtr.retort.status': ('火色：%s　燃料 %s　罐内 %s mol　冷凝室：锌 %s、汞 %s、硫 %s、三氧化硫 %s',
                                'Fire: %s, fuel %s, charge %s mol. Receiver: zinc %s, mercury %s, sulfur %s, trioxide %s'),
 'message.trtr.weathering_bed.status': ('堆了 %s 件，硫化物还剩 %s mol，矾 %s mol',
                                        '%s pieces piled, %s mol of sulfide left, %s mol of vitriol'),
 'message.trtr.cementation.brass': ('坩埚里是金黄的黄铜', 'Golden brass in the crucible'),
 'message.trtr.cementation.no_brass': ('铜还是铜：窑温不够，或者忘了木炭', 'Still copper: the kiln was too cool, or there was no charcoal'),
}
SUBSTANCES = {
 'lead': ('铅', 'Lead'), 'zinc': ('锌', 'Zinc'), 'silver': ('银', 'Silver'), 'mercury': ('汞', 'Mercury'),
 'sulfur': ('硫', 'Sulfur'), 'litharge': ('密陀僧', 'Litharge'), 'zinc_oxide': ('氧化锌', 'Zinc oxide'),
 'galena': ('方铅矿', 'Galena'), 'sphalerite': ('闪锌矿', 'Sphalerite'), 'cinnabar': ('朱砂', 'Cinnabar'),
 'smithsonite': ('炉甘石', 'Calamine'), 'pyrite': ('黄铁矿', 'Pyrite'), 'chalcopyrite': ('黄铜矿', 'Chalcopyrite'),
 'ferrous_sulfate': ('绿矾', 'Green vitriol'), 'copper_sulfate': ('胆矾', 'Blue vitriol'),
 'sulfuric_acid': ('硫酸', 'Sulfuric acid'), 'sulfur_trioxide': ('三氧化硫', 'Sulfur trioxide'),
 'tricalcium_phosphate': ('磷酸钙', 'Calcium phosphate'), 'beta_brass': ('黄铜（铜锌）', 'Brass (copper-zinc)'),
}
import json
from trtr_gen import ROOT
known = json.loads((ROOT / 'assets/trtr/lang/zh_cn.json').read_text(encoding='utf-8'))
for name, values in SUBSTANCES.items():
    # Other modules already name most of these; only fill the gaps, never overwrite their wording.
    if 'substance.trtr.' + name not in known:
        t['substance.trtr.' + name] = values
lang(t)
# ---- coloured by composition (docs/033): one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['liquation_cake']:
    tinted_item_model(name)

print('M3d leadsilver data generated.')

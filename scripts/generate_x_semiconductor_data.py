"""Semiconductors (com.trtr.semiconductor; docs/044): recipes, models, loot, tags, prices, advancement page and translations.
Models are in semiconductor_models.py, textures in paint_semiconductor_textures.py."""
import semiconductor_models
from trtr_gen import block_loot, drops_self, ident, item_model, lang, pool, shaped, shapeless, tag, tinted_item_model, unlock, write

T = {}
semiconductor_models.emit()

BLOCKS = {
    'chlorination_bed': ('氯化床', 'Chlorination Bed', '放硅，或者放锌厂的渣和烟尘，通干氯化氢：硅成三氯氢硅，锗成四氯化锗。蹲着空手点换床温：低了出三氯氢硅多，800 K 能把四氯化硅变回来',
                         'Dry hydrogen chloride turns silicon into trichlorosilane, and the germanium in zinc-works residue and flue dust into its tetrachloride. Sneak-use to change the heat: cooler makes more trichlorosilane, 800 K turns silicon tetrachloride back into it'),
    'rectifying_column': ('精馏釜', 'Rectifying Still', '上面叠柱节，放空试剂瓶，倒进粗氯硅烷或四氯化锗。蹲着空手点换回流比：越大越干净，也越慢',
                          'Stack column sections on it, give it empty bottles, pour in crude chlorides. Sneak-use to change the reflux: more is purer, and slower'),
    'column_section': ('精馏柱节', 'Column Section', '玻璃管里填着碎玻璃圈，一节抵六块塔板。叠在精馏釜上，至多六节', 'A glass tube packed with glass rings, worth six plates. Stack up to six on the still'),
    'siemens_reactor': ('西门子炉', 'Siemens Reactor', '放三氯氢硅瓶，通氢气：硅一层层长在通电的热棒上。尾液往低处流，废气回氯化床',
                        'Bottles of trichlorosilane and a feed of hydrogen: silicon grows on the hot rods. Its liquor runs off downhill, its gas goes back to the bed'),
    'zone_refiner': ('区熔炉', 'Zone Refiner', '放锗条；装了高频线圈能做硅棒。蹲着点侧面换速度，点顶面改遍数。慢的才分得干净',
                     'Takes a germanium bar, or with a radio-frequency coil a silicon rod. Sneak-use the side for the speed, the top for the number of passes. Only a slow zone cleans well'),
    'crystal_puller': ('单晶炉', 'Crystal Puller', '放料、石英坩埚（硅才要）、掺杂丸、籽晶，化透了自己下籽晶。侧面左半是加热，右半是拉速，蹲着点是减；点顶面看状态、取货',
                       'Charge, quartz crucible (for silicon), pellets, seed; it dips the seed when all is molten. On the side the left half is the heat, the right half the speed, sneaking lowers; use the top to look and to take'),
    'wafer_saw': ('切片机', 'Wafer Saw', '接轴转。放晶体和碳化硅粉，切成薄片磨平', 'Driven by a shaft. Give it a crystal and silicon carbide grit; it saws and laps the slices'),
    'diffusion_furnace': ('石英管炉', 'Quartz Tube Furnace', '蹲着点侧面：左半降温，右半升温；点顶面换气门。锗还原、合金、氧化、扩散都在里面',
                          'Sneak-use the side: left half cooler, right half hotter; the top turns the gas valve. Reduces, alloys, oxidises and diffuses'),
    'etching_sink': ('通风柜', 'Fume Cupboard', '槽里倒药液，再放片子。氢氟酸加硝酸抛光，单用氢氟酸只吃氧化层，清水冲洗。要通电抽风，顶上接烟囱；戴手套',
                     'Pour the bath in, then the wafers. Hydrofluoric with nitric acid polishes, hydrofluoric alone eats only oxide, water rinses. Needs power for its fan and a flue on top; wear gloves'),
    'clean_bench': ('洁净台', 'Clean Bench', '把片子和配件放上去，凑齐了自己做。空手取成品，蹲着空手收回料', 'Lay out wafers and parts; it does what they allow. Empty hand takes the product, sneaking takes everything back'),
    'mask_aligner': ('掩模对准机', 'Mask Aligner', '装一块掩模，放涂了胶的硅片，曝光显影。自己不滤风，放在洁净室里。拿电路板对着它右键，按它刻掩模',
                     'Fit a mask, load coated wafers: it exposes and develops. It has no air of its own, so give it a clean room. Use a finished circuit board on it to cut the mask from that'),
    'air_filter': ('滤风机', 'Fan Filter Unit', '砌在密闭房间的墙上，出风的一面朝里，放滤纸，通电。滤纸会堵', 'Built into the wall of a closed room with the blowing side inwards; needs a filter pack and power. The pack clogs'),
    'silicon_rectifier': ('硅整流器', 'Silicon Rectifier', '接法和汞弧整流器一样，绕上导线，装四只功率二极管。只掉不到两伏；二极管耐压不够会当场击穿',
                          'Connected like the mercury arc rectifier: wind it, and fit four power diodes. It loses under two volts; diodes that cannot stand the peak blow at once'),
    'solar_panel': ('太阳电池板', 'Solar Panel', '装八份太阳电池，露天摆着就往 110 V 直流网送电', 'Fit eight solar cells and set it under the open sky: it feeds a 110 V direct-current grid'),
}
for name, (zh, en, hint_zh, hint_en) in BLOCKS.items():
    T[f'block.trtr.{name}'] = (zh, en)
    T[f'tooltip.trtr.{name}'] = (hint_zh, hint_en)
    drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in BLOCKS], 'minecraft')
tag('block', 'liquid_ports', [f'trtr:{name}' for name in ('chlorination_bed', 'rectifying_column', 'siemens_reactor', 'diffusion_furnace', 'etching_sink')])
tag('block', 'gas_outlets', [f'trtr:{name}' for name in ('chlorination_bed', 'siemens_reactor', 'diffusion_furnace', 'etching_sink')])

ITEMS = {
    'fused_quartz': ('石英玻璃', 'Fused Quartz', '一千多度也不软，骤冷骤热不裂。电阻炉里只装石英砂，烧到 2100 K 化成', 'Stays hard far above red heat and does not crack when quenched. Quartz sand alone in the resistance furnace, at 2100 K'),
    'quartz_tube': ('石英管', 'Quartz Tube', None, None),
    'quartz_crucible': ('石英坩埚', 'Quartz Crucible', '化硅用。冷下来就裂，一炉一只', 'Holds molten silicon. It cracks as it cools: one for each charge'),
    'reagent_bottle': ('试剂瓶', 'Reagent Bottle', '放在精馏釜上接主馏分', 'Give it to the still, to take the heart cut'),
    'trichlorosilane_bottle': ('精馏三氯氢硅', 'Distilled Trichlorosilane', None, None),
    'germanium_tetrachloride_bottle': ('精馏四氯化锗', 'Distilled Germanium Tetrachloride', None, None),
    'pure_germanium_dioxide': ('高纯二氧化锗', 'Pure Germanium Dioxide', '放进石英管炉通氢气：900 K 出头还原，太热就升华跑掉；还原完了升到 1225 K 化成锗条',
                               'In the quartz tube furnace under hydrogen: reduce it a little above 900 K, hotter it sublimes away; then raise it to 1225 K to melt into a bar'),
    'germanium_bar': ('锗条', 'Germanium Bar', None, None),
    'silicon_rod': ('多晶硅棒', 'Polycrystalline Silicon Rod', None, None),
    'germanium_crystal': ('锗单晶', 'Germanium Single Crystal', None, None),
    'silicon_crystal': ('硅单晶', 'Silicon Single Crystal', None, None),
    'germanium_seed': ('锗籽晶', 'Germanium Seed', None, None),
    'silicon_seed': ('硅籽晶', 'Silicon Seed', None, None),
    'germanium_wafer': ('锗片', 'Germanium Wafer', None, None),
    'silicon_wafer': ('硅片', 'Silicon Wafer', None, None),
    'doping_pellet': ('掺杂丸', 'Doping Pellet', '每粒一微摩尔。丢进单晶炉的熔体里，或者放进石英管炉当扩散源', 'One micromole each. Drop them in the melt of the crystal puller, or use them as the source in the quartz tube furnace'),
    'photoresist': ('感光胶', 'Photoresist', '见光变硬，不再化进水里。洁净台上涂在长了氧化层的硅片上', 'Light hardens it, and water no longer takes it off. Coat oxidised silicon with it on the clean bench'),
    'photomask': ('掩模', 'Photomask', '一套三块：基区窗、发射区窗、引线。没重刻过的是单个晶体管', 'A set of three: base window, emitter window, contacts. Uncut, it prints single transistors'),
    'cat_whisker': ('触须', 'Cat Whisker', '磷青铜和金的细丝，做针尖，也做引线', 'Fine wire of phosphor bronze and gold, for points and for leads'),
    'transistor_header': ('晶体管管座', 'Transistor Header', '玻璃把三根引线封在铁座上，管芯焊在中间', 'Three leads sealed through glass into an iron base; the die is soldered in the middle'),
    'crystal_diode': ('晶体二极管', 'Crystal Diode', '针尖压在锗片上。检波用，经不起大电流', 'A point pressed on germanium. For detecting signals; it stands no heavy current'),
    'point_contact_transistor': ('点接触晶体管', 'Point-Contact Transistor', None, None),
    'alloy_transistor': ('合金结晶体管', 'Alloy-Junction Transistor', None, None),
    'planar_transistor': ('平面晶体管', 'Planar Transistor', None, None),
    'power_diode': ('功率二极管', 'Power Diode', None, None),
    'solar_cell': ('太阳电池', 'Solar Cell', None, None),
    'integrated_circuit': ('集成电路', 'Integrated Circuit', None, None),
    'rf_coil': ('高频线圈', 'Radio-Frequency Coil', '装进区熔炉，隔空把硅棒的一段化开，什么容器都不碰', 'Fits the zone refiner and melts a slice of a silicon rod through empty space, touching nothing'),
    'filter_pack': ('高效滤纸', 'Filter Pack', '折起来的滤纸，一叠十几平方米。装进滤风机', 'Pleated paper, a dozen square metres to the pack. For the fan filter unit'),
    'clean_suit': ('洁净服', 'Clean-Room Suit', '一个穿便服的人每分钟掉五百万粒灰；穿上它，少一百倍', 'A man in street clothes sheds five million specks a minute; in this, a hundred times fewer'),
    'hot_probe': ('热探针', 'Hot Probe', '另一只手拿晶体或晶圆，右键：分得出 n 型和 p 型', 'With a crystal or wafer in the other hand: tells n-type from p-type'),
    'four_point_probe': ('四探针', 'Four-Point Probe', '另一只手拿晶体或晶圆，右键：沿长度量电阻率和载流子寿命', 'With a crystal or wafer in the other hand: reads resistivity and carrier lifetime along its length'),
    'wire_saw': ('线锯', 'Wire Saw', '另一只手拿晶体，右键锯掉更脏的那四分之一；蹲着右键从干净的一头切籽晶', 'With a crystal in the other hand: cuts off the dirtier quarter; sneaking, cuts seeds from the clean end'),
}
TINTED = {'silicon_wafer', 'doping_pellet'}
for name, (zh, en, hint_zh, hint_en) in ITEMS.items():
    T[f'item.trtr.{name}'] = (zh, en)
    if hint_zh:
        T[f'tooltip.trtr.{name}'] = (hint_zh, hint_en)
    if name in TINTED:
        tinted_item_model(name)
    else:
        item_model(name)

# ---- recipes
Q, G, W, P, S, M = 'fused_quartz', 'minecraft:glass', 'overhead_wire', 'iron_plate', 'iron_plate', 'electric_motor'
RECIPES = {
    'quartz_tube': (['Q', 'Q', 'Q'], {'Q': Q}, 2, 'fused_quartz'),
    'quartz_crucible': (['Q Q', 'QQQ'], {'Q': Q}, 2, 'fused_quartz'),
    'reagent_bottle': ([' G ', 'G G', 'GGG'], {'G': G}, 4, 'column_section'),
    'column_section': (['GBG', 'GTG', 'GBG'], {'G': G, 'B': 'brass_fitting', 'T': 'glass_tube'}, 2, 'glass_tube'),
    'chlorination_bed': (['PLP', 'PEP', 'SWS'], {'P': P, 'L': 'gas_pipe', 'E': 'graphite_electrode', 'S': S, 'W': W}, 1, 'graphite_electrode'),
    'rectifying_column': ([' G ', 'GBG', 'CWC'], {'G': G, 'B': 'reagent_bottle', 'C': 'cloth', 'W': W}, 1, 'column_section'),
    'siemens_reactor': (['QQQ', 'QEQ', 'BSB'], {'Q': Q, 'E': 'graphite_electrode', 'B': 'busbar', 'S': S}, 1, 'fused_quartz'),
    'zone_refiner': (['WTW', 'BLB', 'SMS'], {'W': W, 'T': 'quartz_tube', 'B': 'brass_ingot', 'L': 'lead_screw', 'S': S, 'M': M}, 1, 'quartz_tube'),
    'crystal_puller': (['MLS', 'STS', 'EBE'], {'M': M, 'L': 'precision_lead_screw', 'S': S, 'T': 'quartz_tube', 'E': 'graphite_electrode', 'B': 'busbar'}, 1, 'quartz_tube'),
    'wafer_saw': (['PPP', 'PCP', 'SSS'], {'P': S, 'C': 'camshaft', 'S': 'minecraft:stone_bricks'}, 1, 'germanium_bar'),
    'diffusion_furnace': (['WWW', 'RTR', 'RVR'], {'W': W, 'R': 'refractory_brick', 'T': 'quartz_tube', 'V': 'voltmeter'}, 1, 'quartz_tube'),
    'etching_sink': (['G G', 'LLL', 'PMP'], {'G': G, 'L': 'lead_sheet', 'P': '#minecraft:planks', 'M': M}, 1, 'lead_sheet'),
    'clean_bench': (['PFP', 'PMP', 'SSS'], {'P': P, 'F': 'filter_pack', 'M': M, 'S': S}, 1, 'filter_pack'),
    'mask_aligner': ([' A ', 'LML', 'SSS'], {'A': 'arc_lamp', 'L': 'precision_lead_screw', 'M': 'microscope', 'S': 'minecraft:polished_granite'}, 1, 'photomask'),
    'air_filter': (['PPP', 'PMP', 'PBP'], {'P': P, 'M': M, 'B': 'minecraft:iron_bars'}, 1, 'filter_pack'),
    'silicon_rectifier': ([' C ', 'PTP', ' C '], {'C': 'minecraft:copper_ingot', 'P': P, 'T': 'transformer_coil'}, 1, 'power_diode'),
    'solar_panel': (['GGG', 'PWP'], {'G': G, 'P': P, 'W': W}, 1, 'solar_cell'),
    'rf_coil': ([' BB', 'B  ', ' BB'], {'B': 'busbar'}, 1, 'silicon_rod'),
    'filter_pack': (['PCP', 'PCP', 'PCP'], {'P': 'minecraft:paper', 'C': 'cloth'}, 1, 'electric_motor'),
    'clean_suit': (['C C', 'CCC', 'CCC'], {'C': 'cloth'}, 1, 'filter_pack'),
    'four_point_probe': (['V', 'D', 'N'], {'V': 'voltmeter', 'D': 'dry_cell', 'N': 'iron_nails'}, 1, 'germanium_bar'),
    'wire_saw': (['SSS', 'S S', 'WW '], {'S': 'minecraft:stick', 'W': 'iron_nails'}, 1, 'germanium_bar'),
    'transistor_header': (['P', 'G', 'W'], {'P': P, 'G': 'glass_tube', 'W': W}, 32, 'germanium_bar'),
}
for name, (pattern, key, count, ingredient) in RECIPES.items():
    shaped(name, pattern, key, count=count)
    unlock(name, ingredient)
shapeless('hot_probe', ['ammeter', 'iron_nails', W])
unlock('hot_probe', 'germanium_bar')
shapeless('cat_whisker', ['bronze_ingot', 'minecraft:gold_nugget'], count=32)
unlock('cat_whisker', 'germanium_bar')
shapeless('photomask', ['minecraft:glass_pane', 'photoresist', 'minecraft:ink_sac'])
unlock('photomask', 'photoresist')
for name in ('doping_pellets', 'photoresist_mixing'):
    write(f'data/trtr/recipe/{name}.json', {'type': f'trtr:{name}', 'category': 'misc'})

# ---- prices: per mole of the free element, and what the works turn out. Dear while there is only one works, cheap once there are many.
write('data/trtr/trtr/economy/semiconductor.json', {'values': {
    '~~ge': {'0': 200.0, '10': 60.0}, '~~in': {'0': 60.0, '10': 20.0}, '~~ga': {'0': 80.0, '10': 30.0}, '~~si': {'0': 1.0, '8': 0.3},
    '~germanium_dioxide': {'0': 160.0, '10': 40.0}, '~germanium_sulfide': {'0': 1.0}, '~indium_sulfide': {'0': 1.0}, '~gallium_sulfide': {'0': 1.0},
    **{f'trtr:{name}': {'0': dear, '10': cheap} for name, dear, cheap in [
        ('fused_quartz', 6, 2), ('trichlorosilane_bottle', 30, 10), ('germanium_tetrachloride_bottle', 120, 40), ('pure_germanium_dioxide', 130, 45),
        ('germanium_bar', 280, 90), ('silicon_rod', 200, 60), ('germanium_crystal', 400, 120), ('silicon_crystal', 400, 110),
        ('germanium_seed', 20, 6), ('silicon_seed', 20, 6), ('germanium_wafer', 10, 3), ('silicon_wafer', 12, 3), ('doping_pellet', 0.3, 0.1),
        ('photoresist', 1, 0.3), ('crystal_diode', 4, 0.8), ('point_contact_transistor', 12, 2), ('alloy_transistor', 10, 1.2), ('planar_transistor', 8, 0.5),
        ('power_diode', 20, 5), ('solar_cell', 40, 12), ('integrated_circuit', 60, 10)]}}})

# ---- translations: chemistry
SUBSTANCES = {
    'germanium_sulfide': ('硫化锗', 'Germanium sulfide'), 'indium_sulfide': ('硫化铟', 'Indium sulfide'), 'gallium_sulfide': ('硫化镓', 'Gallium sulfide'),
    'germanium_dioxide': ('二氧化锗', 'Germanium dioxide'), 'indium_oxide': ('氧化铟', 'Indium oxide'), 'gallium_oxide': ('氧化镓', 'Gallium oxide'),
    'germanium': ('锗', 'Germanium'), 'silicon': ('硅', 'Silicon'), 'indium': ('铟', 'Indium'), 'gallium': ('镓', 'Gallium'),
    'germanium_tetrachloride': ('四氯化锗', 'Germanium tetrachloride'), 'trichlorosilane': ('三氯氢硅', 'Trichlorosilane'),
    'silicon_tetrachloride': ('四氯化硅', 'Silicon tetrachloride'),
    'indium_chloride': ('氯化铟', 'Indium chloride'), 'gallium_chloride': ('氯化镓', 'Gallium chloride'), 'zinc_chloride': ('氯化锌', 'Zinc chloride'),
    'aluminum_chloride': ('氯化铝', 'Aluminium chloride'), 'fluorosilicic_acid': ('氟硅酸', 'Fluorosilicic acid'),
    'fluorogermanic_acid': ('氟锗酸', 'Fluorogermanic acid'), 'boric_acid': ('硼酸', 'Boric acid'),
}
T.update({f'substance.trtr.{name}': words for name, words in SUBSTANCES.items()})
T.update({'element.trtr.ge': ('锗', 'germanium'), 'element.trtr.in': ('铟', 'indium'), 'element.trtr.ga': ('镓', 'gallium')})
REACTIONS = {
    'germanium_roasting': ('闪锌矿里藏着的锗也烧成了氧化物', 'The germanium hidden in the blende burned to its oxide'),
    'indium_roasting': ('闪锌矿里的铟烧成了氧化物', 'The indium in the blende burned to its oxide'),
    'gallium_roasting': ('闪锌矿里的镓烧成了氧化物', 'The gallium in the blende burned to its oxide'),
    'germanium_chlorination': ('热的浓盐酸把锗变成了能蒸出来的液体', 'Hot strong hydrochloric acid turned the germanium into a liquid that distils'),
    'germanium_hydrolysis': ('四氯化锗一见水就化成白粉和盐酸', 'Germanium tetrachloride met water and fell to a white powder and acid'),
    'indium_leaching': ('盐酸把铟溶了出来', 'Hydrochloric acid took the indium into solution'),
    'gallium_leaching': ('盐酸把镓溶了出来', 'Hydrochloric acid took the gallium into solution'),
    'zinc_oxide_chlorination': ('盐酸先把氧化锌吃了', 'The hydrochloric acid ate the zinc oxide first'),
    'indium_cementation': ('锌皮上长出一层软软的铟', 'A soft sponge of indium grew on the zinc'),
    'gallium_cementation': ('铝把镓从溶液里换了出来', 'Aluminium drove the gallium out of solution'),
    'boric_acid_formation': ('硼砂加硫酸，冷下来结出珠光的鳞片', 'Borax and sulfuric acid gave pearly scales on cooling'),
    'trichlorosilane_hydrolysis': ('三氯氢硅见水冒起呛人的白烟，成了一团硅胶', 'Trichlorosilane met water in choking white fumes and set to a jelly of silica'),
    'tetrachloride_hydrolysis': ('四氯化硅见水冒白烟，成了硅胶', 'Silicon tetrachloride met water in white fumes and left silica'),
    'germanium_reduction': ('氢气把白粉变成了灰色的锗', 'Hydrogen turned the white powder to grey germanium'),
    'trichlorosilane_synthesis': ('干的氯化氢把硅带走，成了一碰就冒烟的液体', 'Dry hydrogen chloride carried the silicon off as a fuming liquid'),
    'tetrachloride_synthesis': ('床太热，硅带走了四个氯', 'The bed was too hot, and the silicon took four chlorines'),
    'tetrachloride_hydrogenation': ('四氯化硅从热硅和氢里走过，又成了三氯氢硅', 'Silicon tetrachloride went over hot silicon in hydrogen and came out as trichlorosilane'),
    'siemens_deposition': ('纯硅一层层长在烧热的棒上', 'Pure silicon grew layer on layer on the hot rod'),
    'siemens_side': ('一部分三氯氢硅互相换了氯', 'Some of the trichlorosilane traded chlorine with itself'),
    'silicon_etching': ('硝酸和氢氟酸一起，把硅片腐蚀得镜子一样亮，冒出棕烟', 'Nitric and hydrofluoric acid together etched the silicon bright as a mirror, with brown fumes'),
    'germanium_etching': ('硝酸和氢氟酸把锗片腐蚀亮了', 'Nitric and hydrofluoric acid etched the germanium bright'),
    'silica_etching': ('氢氟酸只吃掉了氧化层', 'Hydrofluoric acid ate the oxide and nothing else'),
}
T.update({f'reaction.trtr.{name}': words for name, words in REACTIONS.items()})

# ---- translations: what the machines, the probes and the pieces say
T.update({
    'message.trtr.chlorination_bed': ('床温 %s K（设定 %s K）· 硅 %s mol · 冷凝液 %s mB', 'Bed at %s K (set to %s K) · silicon %s mol · condensate %s mB'),
    'message.trtr.rectifying_column': ('柱 %s 节 · 回流 %s : 1 · 釜里 %s mB · %s K · 空瓶 %s', '%s sections · reflux %s : 1 · pot %s mB · %s K · %s empty bottles'),
    'message.trtr.column_too_short': ('上面要叠柱节', 'It needs column sections on top'),
    'message.trtr.column_tails': ('主馏分收完了，釜底剩的放回去重蒸', 'The heart is taken; what is left in the pot goes round again'),
    'message.trtr.column_no_bottle': ('没有空瓶接', 'There is no empty bottle to take it'),
    'message.trtr.column_refuses': ('只收不带水的氯化物：沾了水就成一团胶', 'Only dry chlorides go in: with water they set to a jelly'),
    'message.trtr.siemens_reactor': ('棒温 %s K · 长到 %s%% · 三氯氢硅 %s 瓶 · 尾液 %s mB', 'Rods at %s K · %s%% grown · %s bottles of trichlorosilane · liquor %s mB'),
    'message.trtr.siemens_no_feed': ('没有三氯氢硅', 'No trichlorosilane'),
    'message.trtr.siemens_no_hydrogen': ('没有氢气', 'No hydrogen'),
    'message.trtr.siemens_tails_full': ('尾液满了，接根管子放走', 'The liquor tank is full: pipe it away'),
    'message.trtr.zone_refiner': ('走了 %s 遍，共 %s 遍 · 每小时 %s cm', 'Pass %s of %s · %s cm an hour'),
    'message.trtr.zone_empty': ('舟是空的', 'The boat is empty'),
    'message.trtr.zone_no_coil': ('熔硅咬一切舟，要高频线圈隔空化', 'Molten silicon eats any boat: it needs the radio-frequency coil'),
    'message.trtr.zone_seeded': ('头上放了籽晶', 'A seed at the head'),
    'message.trtr.crystal_puller.knobs': ('加热 %s · 拉速 %s mm/min', 'heat %s · pull %s mm/min'),
    'message.trtr.crystal_puller.growing': ('拉出 %s%% · %s（直径 %s）', '%s%% pulled · %s (girth %s)'),
    'message.trtr.crystal_puller.neck': ('细颈', 'a thin neck'), 'message.trtr.crystal_puller.thin': ('偏细：慢一点，或凉一点', 'too thin: slower, or cooler'),
    'message.trtr.crystal_puller.right': ('粗细正好', 'the right girth'), 'message.trtr.crystal_puller.thick': ('偏粗：快一点，或热一点', 'too thick: faster, or hotter'),
    'message.trtr.crystal_puller.spread': ('沿着坩埚壁结了一片', 'freezing out to the wall of the crucible'),
    'message.trtr.crystal_puller.poly': ('已经不是单晶', 'no longer a single crystal'),
    'message.trtr.crystal_puller.done': ('拉完了，%s 段，%s。点顶面取下来', 'Done: %s cells, %s. Use the top to take it off'),
    'message.trtr.crystal_puller.single': ('单晶', 'a single crystal'),
    'message.trtr.crystal_puller.loading': ('料 %s / %s 段 · 掺杂丸 %s 粒 · %s K', 'charge %s of %s cells · %s pellets · %s K'),
    'message.trtr.crystal_puller.needs_charge': ('料不够', 'not enough charge'), 'message.trtr.crystal_puller.needs_crucible': ('缺石英坩埚', 'needs a quartz crucible'),
    'message.trtr.crystal_puller.needs_seed': ('缺籽晶', 'needs a seed'), 'message.trtr.crystal_puller.needs_melting': ('正在化料', 'melting'),
    'message.trtr.wafer_saw': ('还有 %s 段 · 碳化硅 %s mol', '%s cells to go · silicon carbide %s mol'),
    'message.trtr.wafer_saw_dry': ('没有碳化硅粉，锯不动', 'No silicon carbide grit: it cannot cut'),
    'message.trtr.diffusion_furnace': ('%s K（设定 %s K）· %s', '%s K (set to %s K) · %s'),
    'message.trtr.diffusion_furnace.inert': ('气门关着', 'valve shut'), 'message.trtr.diffusion_furnace.oxygen': ('通氧', 'oxygen'), 'message.trtr.diffusion_furnace.steam': ('通水汽', 'steam'),
    'message.trtr.diffusion_furnace.no_gas': ('可是没来气', 'but none is coming'),
    'message.trtr.diffusion_furnace.oxide': ('二氧化锗 %s mol', 'germanium dioxide %s mol'), 'message.trtr.diffusion_furnace.metal': ('锗 %s mol', 'germanium %s mol'),
    'message.trtr.diffusion_furnace.source': ('掺杂源还够 %s 秒', 'source good for %s s'),
    'message.trtr.etching_sink': ('槽里 %s mB · %s', 'Bath %s mB · %s'),
    'message.trtr.etching_sink.empty': ('空的', 'empty'), 'message.trtr.etching_sink.polish': ('能抛光腐蚀', 'polishes'), 'message.trtr.etching_sink.oxide': ('只吃氧化层', 'eats only oxide'),
    'message.trtr.etching_sink.water': ('清水', 'clean water'), 'message.trtr.etching_sink.idle': ('对片子不起作用', 'does nothing to a wafer'),
    'message.trtr.clean_bench': ('台面洁净度 %s 级', 'Class %s on the bench'),
    'message.trtr.mask_aligner': ('待曝光 %s 片 · 屋里 %s 级', '%s wafers waiting · room class %s'),
    'message.trtr.mask_transistor': ('图：单个晶体管', 'Pattern: single transistors'),
    'message.trtr.mask_cut': ('掩模按“%s”刻好了', 'The masks are cut to "%s"'),
    'message.trtr.air_filter': ('滤纸还剩 %s%% · 屋里 %s 级', 'Filter %s%% left · room class %s'),
    'message.trtr.silicon_rectifier': ('二极管顶得住 %s V 交流', 'its diodes stand %s V alternating'),
    'message.trtr.silicon_rectifier.missing': ('还缺 %s 只功率二极管', '%s power diodes missing'),
    'message.trtr.solar_panel': ('电池 %s / %s · 平均效率 %s%% · 现在 %s W', 'Cells %s of %s · mean efficiency %s%% · now %s W'),
    'message.trtr.chlorosilane_fumes': ('呛人的盐酸雾', 'Choking fumes of hydrochloric acid'),
    'message.trtr.hf_fumes': ('氢氟酸的蒸气刺鼻：通风柜没抽风', 'Stinging hydrofluoric fumes: the cupboard is not drawing'),
    'message.trtr.hf_splash': ('手上沾了氢氟酸。现在不疼', 'Hydrofluoric acid on your hand. It does not hurt yet'),
    'message.trtr.hot_probe.n': ('n 型', 'n-type'), 'message.trtr.hot_probe.p': ('p 型', 'p-type'), 'message.trtr.hot_probe.intrinsic': ('分不出 n 和 p：纯到只剩本征导电', 'neither n nor p: pure enough to conduct by itself alone'),
    'message.trtr.four_point': ('%s · %s Ω·cm · 寿命 %s µs', '%s · %s ohm·cm · lifetime %s µs'),
    'message.trtr.four_point.at': ('离头 %s%%：', 'At %s%% from the head: '),
    'message.trtr.wire_saw.fine_grain': ('晶粒太细，切不出一整粒。区熔慢走几遍，晶粒就大了', 'The grains are too fine for a seed. A few slow passes of the zone make them large'),
    'message.trtr.wire_saw.too_short': ('太短了，锯不得', 'Too short to cut'),
    'message.trtr.chip_refusal.no_mask': ('没装掩模', 'No mask fitted'),
    'message.trtr.chip_refusal.no_transistor': ('这块板上没有晶体管，不值得刻', 'There is no transistor on this board, nothing worth printing'),
    'message.trtr.chip_refusal.inductor': ('板上有线圈：平面上绕不出线圈', 'The board has a coil, and a coil cannot be wound flat on a chip'),
    'message.trtr.chip_refusal.tube': ('板上有晶体管以外的管子或触点，缩不进硅片', 'The board has tubes or contacts on it; they do not shrink into silicon'),
    'message.trtr.chip_refusal.resistance': ('电阻加起来太大，占满整片也放不下', 'The resistors add up to more than a whole chip can hold'),
    'message.trtr.chip_refusal.capacitance': ('电容太大，氧化层做不出这么大的电容', 'The capacitors are larger than an oxide layer can make'),
    'message.trtr.crystal_grower_no_charge': ('%s 没有多晶硅棒或锗条可以拉', '%s has no silicon rods or germanium bars to pull from'),
    'message.trtr.crystal_grower_no_crucible': ('%s 缺石英坩埚', '%s is out of quartz crucibles'),
    'message.trtr.crystal_grower_no_seed': ('%s 缺籽晶，也没有线锯自己切', '%s has no seed, nor a wire saw to cut one'),
    'profession.trtr.crystal_grower': ('拉晶工', 'Crystal Grower'),
})
FAILURES = {
    'rough': ('表面还有锯磨的伤，先去酸里抛光', 'the surface is still torn from the saw: polish it in acid first'),
    'polycrystal': ('不是单晶，晶界把载流子都吃了', 'not a single crystal: the grain boundaries swallow the carriers'),
    'p_type': ('这片是 p 型，要 n 型', 'this is p-type, and n-type is wanted'), 'intrinsic': ('太纯了，几乎不掺杂，整流不了', 'too pure: undoped, it does not rectify'),
    'too_much_dope': ('掺得太多，结顶不住电压', 'doped too heavily: the junction holds no voltage'), 'not_alloyed': ('铟珠还没烧结', 'the beads are not alloyed yet'),
    'alloyed_through': ('烧得太热，两边的铟化穿了', 'too hot: the indium met in the middle'), 'short_life': ('载流子死得太早：重金属或位错太多', 'the carriers die too soon: too much metal, or too many dislocations'),
    'thick_base': ('基区太厚，放大不了', 'the base is too thick to amplify'), 'no_emitter': ('还没做发射区', 'there is no emitter yet'),
    'wrong_order': ('扩散的次序不对：先基区，再发射区，两次要相反的型', 'diffused in the wrong order: base first, then emitter, of opposite types'),
    'no_contacts': ('还没开引线窗、蒸铝', 'no contact windows and no aluminium yet'), 'punched_through': ('发射区扩散穿了基区', 'the emitter went right through the base'),
    'no_junction': ('没有结：要一面扩散进相反的型', 'there is no junction: diffuse the opposite type into one side'), 'shallow_junction': ('结太浅，压不住大电流，再烧深些', 'the junction is too shallow for a heavy current: drive it deeper'),
    'dusty': ('灰太多，一个好的都没有', 'so much dust that not one is good'), 'headers': ('管座不够', 'not enough headers'), 'melted': ('烧化了', 'it melted'),
    'thin_oxide': ('氧化层太薄，杂质穿了过去', 'the oxide was too thin and the dope went through'), 'oxide_transparent': ('镓和铟穿得过氧化层，挡不住', 'gallium and indium go straight through oxide: it is no mask to them'),
    'burnt_resist': ('带着胶进了炉子，胶烧成了炭', 'it went into the furnace with the resist on, and that burned to carbon'), 'melted_metal': ('铝引线在炉里化了', 'the aluminium melted in the furnace'),
    'etched_away': ('做好的结被酸吃掉了', 'the acid ate what had been made'), 'other_mask': ('中途换了掩模，图对不上', 'the masks were changed half way and do not match'),
    'germanium_oxide': ('锗的氧化物遇水就化，做不成掩模', 'the oxide of germanium dissolves in water and cannot serve as a mask'), 'spoilt': ('这片已经做坏了', 'this one is spoilt already'),
    'already_coated': ('已经涂过胶', 'it has its resist already'), 'window_open': ('窗还开着，先扩散，再烧出新的氧化层', 'its windows are open: diffuse first, then grow new oxide'),
    'no_oxide': ('氧化层不够厚，先去炉里氧化', 'the oxide is not thick enough: grow it in the furnace first'),
}
T.update({f'message.trtr.device_failure.{name}': words for name, words in FAILURES.items()})
T.update({f'trtr.dopant.{name}': words for name, words in {
    'boron': ('硼', 'boron'), 'gallium': ('镓', 'gallium'), 'indium': ('铟', 'indium'), 'phosphorus': ('磷', 'phosphorus'), 'arsenic': ('砷', 'arsenic'), 'metal': ('重金属', 'metal')}.items()})
T.update({
    'tooltip.trtr.dopant.n': ('%s：掺成 n 型', '%s: makes n-type'), 'tooltip.trtr.dopant.p': ('%s：掺成 p 型', '%s: makes p-type'),
    'tooltip.trtr.nines': ('%s 个九 · 每立方厘米施主 %s、受主 %s', '%s nines · donors %s, acceptors %s per cm³'),
    'tooltip.trtr.crystal_single': ('单晶 · %s / %s 段', 'Single crystal · %s of %s cells'), 'tooltip.trtr.crystal_coarse': ('多晶，晶粒大，切得出籽晶 · %s / %s 段', 'Polycrystal with grains large enough for seeds · %s of %s cells'),
    'tooltip.trtr.crystal_poly': ('多晶 · %s / %s 段', 'Polycrystal · %s of %s cells'), 'tooltip.trtr.crystal_untested': ('没量过', 'Not measured'),
    'tooltip.trtr.crystal_reading': ('头 %s %s Ω·cm · 尾 %s %s Ω·cm', 'Head %s, %s ohm·cm · tail %s, %s ohm·cm'),
    'tooltip.trtr.dislocations': ('位错每平方厘米 %s 条', 'Dislocations: %s per cm²'),
    'tooltip.trtr.transistor_npn': ('NPN · 放大 %s 倍 · 饱和电流 %s A · 最大 %s W', 'NPN · gain %s · saturation current %s A · at most %s W'),
    'tooltip.trtr.transistor_pnp': ('PNP · 放大 %s 倍 · 饱和电流 %s A · 最大 %s W', 'PNP · gain %s · saturation current %s A · at most %s W'),
    'tooltip.trtr.diode': ('饱和电流 %s A · 串联电阻 %s Ω', 'Saturation current %s A · series resistance %s ohm'),
    'tooltip.trtr.reverse_volts': ('反向顶得住 %s V', 'Stands %s V in reverse'), 'tooltip.trtr.solar_efficiency': ('效率 %s%%', 'Efficiency %s%%'),
    'tooltip.trtr.chip_design': ('%s · 晶体管 %s 只 · 管芯 %s mm²', '%s · %s transistors · die %s mm²'),
    'tooltip.trtr.wafer.sawn': ('刚锯磨完，表面碎了一层', 'Fresh from the saw, its surface torn'), 'tooltip.trtr.wafer.polished': ('抛光过', 'Polished'),
    'tooltip.trtr.wafer.beaded': ('铟珠摆好了，等烧结', 'Indium beads set, to be alloyed'), 'tooltip.trtr.wafer.alloyed': ('%s K 烧结过', 'Alloyed at %s K'),
    'tooltip.trtr.wafer.coated': ('涂了感光胶，等曝光（已曝 %s 次）', 'Coated with resist, to be exposed (%s masks so far)'), 'tooltip.trtr.wafer.exposed': ('曝光显影过 %s 次，等氢氟酸开窗', 'Exposed and developed, mask %s; hydrofluoric acid opens the windows'),
    'tooltip.trtr.wafer.window': ('第 %s 块版的窗开着', 'Windows of mask %s are open'), 'tooltip.trtr.wafer.diffused': ('扩散过（已曝 %s 次）', 'Diffused (%s masks so far)'),
    'tooltip.trtr.wafer.metal': ('引线做好了，等装管座', 'Contacts made, ready for headers'), 'tooltip.trtr.wafer.oxide': ('氧化层 %s nm', 'oxide %s nm'),
    'tooltip.trtr.wafer.base': ('发射结深 %s µm，集电结深 %s µm', 'emitter junction at %s µm, collector junction at %s µm'), 'tooltip.trtr.wafer.junction': ('结深 %s µm', 'junction at %s µm'),
})

# ---- recipe viewer
T['compat.trtr.category.semiconductor'] = T['emi.category.trtr.semiconductor'] = ('半导体', 'Semiconductors')
T.update({f'compat.trtr.cond.{name}': words for name, words in {
    'ge_still': ('锌厂的渣或烟尘加浓盐酸，在甑里蒸，接在凉水里：滤出来的白粉是粗二氧化锗', 'Zinc-works residue or flue dust distilled with strong hydrochloric acid into cold water: the white powder that falls is crude germanium dioxide'),
    'ge_bed': ('锌厂的渣或烟尘放进氯化床，通干氯化氢；剩下的灰里还有铟和镓', 'Zinc-works residue or flue dust in the chlorination bed under dry hydrogen chloride; indium and gallium stay in the ash'),
    'fractionation': ('柱越高、回流越大越干净；只收中间八成', 'The taller the column and the higher the reflux, the purer; only the middle four fifths are kept'),
    'ge_hydrolysis': ('通风柜里倒进清水', 'Poured into clean water in the fume cupboard'),
    'ge_reduction': ('通氢，%s K 以上还原，别过 %s K；还原完升到 %s K 以上化成条', 'Under hydrogen above %s K, not over %s K; when all is reduced, melt it into a bar above %s K'),
    'zone_refining': ('慢走十来遍，再锯掉尾巴', 'Ten slow passes or so, then saw off the tail'),
    'chlorination': ('300 ℃ 上下通干氯化氢', 'Dry hydrogen chloride at about 300 °C'),
    'siemens': ('棒烧到 %s K，通氢', 'Rods at %s K, under hydrogen'),
    'czochralski': ('先细颈，再放大，稳住直径', 'Neck it first, let it widen, then hold the girth'),
    'float_zone': ('熔区悬着走，不碰坩埚，最干净', 'The molten zone hangs free and touches no crucible: the purest way'),
    'wafer_saw': ('锯磨完表面有伤', 'Leaves a torn surface'), 'polishing': ('氢氟酸、硝酸都要每升一摩尔以上', 'At least a mole a litre of each acid'),
    'bench_n_type': ('锗片要 n 型，抛过光', 'The germanium must be n-type and polished'),
    'alloying': ('摆好铟珠，石英管炉 800～825 K 烧结，再装管座', 'Set the beads, alloy at 800 to 825 K in the tube furnace, then mount'),
    'oxidation': ('%s K 以上通氧或水汽，长到 %s nm 才能光刻', 'Oxygen or steam above %s K; it takes %s nm of oxide to print on'),
    'lithography': ('涂胶、曝光、氢氟酸开窗，一共三遍', 'Coat, expose, open with hydrofluoric acid; three times in all'),
    'diffusion': ('先硼做基区，再磷做发射区，每次扩散后重新长氧化层', 'Boron first for the base, then phosphorus for the emitter; grow new oxide after each'),
    'planar': ('三块版做完、蒸了铝；好的有几个装几个', 'After three masks and the aluminium; as many as came out good'),
    'power_diode': ('n 型片扩散硼，结要深过 2 µm', 'Boron into an n-type wafer, deeper than 2 µm'),
    'solar_cell': ('p 型片浅浅扩散一层磷；再长 70～110 nm 氧化层减反射', 'A shallow layer of phosphorus on p-type; 70 to 110 nm of oxide keeps it from shining'),
}.items()})

# ---- the page of the advancement tree
NODES = [
    ('zone_refined', 'zone_refiner', '赶到一头去', 'Driven to One End', '熔化的一小段走过去，脏东西跟着它走。', 'A molten slice goes along, and the dirt goes with it.'),
    ('four_probes', 'four_point_probe', '看不见的脏', 'Dirt You Cannot See', '一亿个原子里的一个，只有电流知道。', 'One atom in a hundred million: only the current can tell.'),
    ('point_contact', 'point_contact_transistor', '两根针尖', 'Two Points', '一根针上的电流，管住了另一根上更大的。', 'The current in one point governs a larger one in the other.'),
    ('single_crystal', 'germanium_crystal', '一整粒', 'All One Grain', '籽晶怎么排，后来的原子就怎么排。', 'As the seed is ranked, so are all the atoms that follow.'),
    ('alloy_transistor', 'alloy_transistor', '夹在中间', 'In Between', '中间那层越薄，放大得越多；化穿了就什么都没有。', 'The thinner the middle, the greater the gain; melt through it and there is none.'),
    ('chlorosilane', 'chlorination_bed', '会冒烟的硅', 'Silicon that Fumes', '石头变成了能蒸馏的液体，就能洗得比什么都干净。', 'Once a stone is a liquid that distils, it can be made purer than anything.'),
    ('fractionated', 'rectifying_column', '八个九', 'Eight Nines', '塔里上上下下的几十回，每回干净一点。', 'Dozens of times up and down the column, a little cleaner each time.'),
    ('pure_silicon', 'silicon_rod', '从气里长出来', 'Out of the Gas', '最纯的石头是从烟里长出来的。', 'The purest of stones grows out of a vapour.'),
    ('junction', 'diffusion_furnace', '往里渗', 'Soaking In', '热到将化未化的时候，外来的原子才肯往里走。', 'Only when it is all but melting do foreign atoms walk in.'),
    ('photolithography', 'mask_aligner', '光刻', 'Written in Light', '照相的本事，用来造机器。', 'The photographer\'s art, put to building machines.'),
    ('window', 'etching_sink', '开窗', 'Windows', '石英挡得住的，就留在外面。', 'What quartz keeps out stays out.'),
    ('planar_transistor', 'planar_transistor', '一片几十个', 'Dozens at a Time', '做一个和做一百个，费的工夫一样。', 'A hundred cost no more labour than one.'),
    ('solar_cell', 'solar_cell', '见光就有电', 'Current from Light', '没有轮子，没有火，什么也没动。', 'No wheel, no fire, nothing that moves.'),
    ('solar_power', 'solar_panel', '太阳上班', 'The Sun at Work', '晴天它供你，阴天你等它。', 'On fine days it serves you; on dull ones you wait for it.'),
    ('integrated_circuit', 'integrated_circuit', '一整块板子', 'The Whole Board', '元件和它们之间的线，一道做出来。', 'The parts, and the wires between them, all made at once.'),
]


def node(name, icon, parent, background=None):
    display = {'icon': {'id': ident(icon)}, 'title': {'translate': f'advancement.trtr.semiconductor.{name}'},
               'description': {'translate': f'advancement.trtr.semiconductor.{name}.desc'}, 'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False}
    if background:
        display['background'] = background
    value = {'display': display, 'criteria': {'milestone': {'trigger': 'trtr:milestone', 'conditions': {'id': f'semiconductor/{name}'}}}, 'requirements': [['milestone']]}
    if parent is None:
        value['criteria'] = {'has': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': [ident('pure_germanium_dioxide'), ident('germanium_bar'), ident('fused_quartz')]}]}}}
        value['requirements'] = [['has']]
    else:
        value = {'parent': f'trtr:trtr/semiconductor/{parent}', **value}
    write(f'data/trtr/advancement/trtr/semiconductor/{name}.json', value)


T['advancement.trtr.semiconductor.root'] = ('半导体', 'Semiconductors')
T['advancement.trtr.semiconductor.root.desc'] = ('纯到一亿分之一，石头就会听话。', 'Pure to one part in a hundred million, a stone does as it is told.')
node('root', 'fused_quartz', None, 'minecraft:textures/block/tuff_bricks.png')
before = 'root'
for name, icon, zh, en, zh_text, en_text in NODES:
    node(name, icon, before)
    T[f'advancement.trtr.semiconductor.{name}'] = (zh, en)
    T[f'advancement.trtr.semiconductor.{name}.desc'] = (zh_text, en_text)
    before = name

lang(T)
print('Semiconductor data generated.')

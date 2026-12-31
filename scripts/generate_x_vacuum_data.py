"""Vacuum module (com.trtr.vacuum; docs/043): tungsten wire, pumps, lamps, valves, X-rays."""
import vacuum_models
from trtr_gen import block_loot, drops_self, ident, item_model, lang, shaped, tag, unlock, write

vacuum_models.emit()

DEVICES = ['sintering_bottle', 'swaging_machine', 'valve_bench', 'exhaust_bench', 'rotary_vacuum_pump', 'diffusion_pump', 'mcleod_gauge',
           'xray_apparatus', 'fluoroscope']
LAMPS = ['tungsten_lamp', 'gas_filled_lamp', 'fluorescent_lamp']
ITEMS = ['pressing_mold', 'pressed_metal_bar', 'sintered_metal_bar', 'diamond_die', 'fine_wire', 'seal_wire', 'coated_cathode', 'nickel_anode',
         'molybdenum_anode', 'tungsten_target', 'magnesium_getter', 'barium_getter', 'screen_flask', 'open_dewar', 'dewar_flask', 'liquid_air_flask',
         'valve_stem', 'valve_blank', 'tungsten_lamp_blank', 'gas_lamp_blank', 'fluorescent_blank', 'vacuum_diode', 'triode', 'rectifier_valve',
         'power_triode', 'xray_tube', 'cathode_ray_tube', 'dud_valve']
for name in ITEMS:
    item_model(name)
for name in DEVICES:
    drops_self(name)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')
for name in LAMPS:  # a lamp keeps the hours it has burnt
    block_loot(name, [{'rolls': 1, 'conditions': [{'condition': 'minecraft:survives_explosion'}], 'entries': [{
        'type': 'minecraft:item', 'name': f'trtr:{name}',
        'functions': [{'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:lamp_wear']}]}]}])
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')

# ---- recipes
WIRE, IRON, COPPER, BRASS, PLANK = 'overhead_wire', 'minecraft:iron_ingot', 'minecraft:copper_ingot', 'brass_ingot', '#minecraft:planks'
TUBE, FLASK, NICKEL = 'glass_tube', 'glass_flask', 'nickel'


def holds(substance, mol, share=0.9, form='loose'):
    """So much of a substance out of a lump or a heap; portioned() gives back the rest."""
    return {'type': 'trtr:holds', 'substance': substance, 'mol': mol, 'share': share, 'form': form}


def ingredient(value):
    return value if isinstance(value, dict) else {'tag': value[1:]} if value.startswith('#') else {'item': ident(value)}


def portioned(name, parts, output=None, count=1, carry=False):
    write(f'data/trtr/recipe/{name}.json', {'type': 'trtr:portioned', 'category': 'misc', 'ingredients': [ingredient(part) for part in parts],
                                            'result': {'id': ident(output or name), 'count': count}, **({'carry': True} if carry else {})})


SOFT = {'type': 'trtr:soft_glass_seal_wire'}
TUNGSTEN_WIRE = holds('tungsten', 0.25, form='wire')

shaped('pressing_mold', [' S ', 'P P', 'PPP'], {'S': 'iron_shaft', 'P': 'iron_plate'})
portioned('pressed_tungsten_bar', [holds('tungsten', 5), 'pressing_mold'], 'pressed_metal_bar', carry=True)
portioned('pressed_molybdenum_bar', [holds('molybdenum', 5), 'pressing_mold'], 'pressed_metal_bar', carry=True)
shaped('diamond_die', [' B ', 'BDB', ' B '], {'B': BRASS, 'D': 'minecraft:diamond'})
write('data/trtr/recipe/seal_wire_drawing.json', {'type': 'trtr:seal_wire_drawing', 'category': 'misc'})
portioned('coated_cathode', [holds(NICKEL, 0.1), holds('barium_carbonate', 0.1, 0.8), 'draw_plate'], count=4)
portioned('nickel_anode', [holds(NICKEL, 1), 'pressing_mold'], count=4)
portioned('molybdenum_anode', [holds('molybdenum', 4, form='bar'), 'pressing_mold'], count=4)
portioned('tungsten_target', [holds('tungsten', 4, form='bar'), COPPER, COPPER, 'pressing_mold'], count=2)
portioned('magnesium_getter', [holds(NICKEL, 0.1), holds('magnesium', 0.1)], count=8)
portioned('barium_getter', [holds(NICKEL, 0.1), holds('barium_oxide', 0.1, 0.8), holds('aluminum', 0.1)], count=8)
portioned('screen_flask', [FLASK, holds('scheelite', 0.05, 0.8)])
portioned('open_dewar', [FLASK, FLASK, holds('silver_nitrate', 0.05), 'minecraft:sugar'])
portioned('tungsten_lamp_blank', [FLASK, TUNGSTEN_WIRE, SOFT, SOFT, 'porcelain_insulator'])
portioned('gas_lamp_blank', [FLASK, TUNGSTEN_WIRE, TUNGSTEN_WIRE, SOFT, SOFT, 'porcelain_insulator'])
portioned('fluorescent_blank', [TUBE, TUBE, 'coated_cathode', 'coated_cathode', SOFT, SOFT, holds('scheelite', 0.1, 0.8), 'mercury_flask'], count=2)
shaped('sintering_bottle', [' G ', 'CGC', 'ITI'], {'G': 'minecraft:glass', 'C': COPPER, 'I': 'iron_plate', 'T': 'transformer_coil'})
shaped('swaging_machine', ['XSX', 'IBI', 'PPP'], {'X': '#trtr:precision/4', 'S': 'iron_shaft', 'I': IRON, 'B': BRASS, 'P': 'iron_plate'})
shaped('valve_bench', ['TBT', 'PPP', 'I I'], {'T': TUBE, 'B': BRASS, 'P': PLANK, 'I': IRON})
shaped('exhaust_bench', ['TTT', 'BRB', 'PPP'], {'T': TUBE, 'B': BRASS, 'R': 'resistance_furnace', 'P': 'iron_plate'})
shaped('rotary_vacuum_pump', ['BOI', 'SXI', 'III'], {'B': BRASS, 'O': 'quench_oil', 'I': IRON, 'S': 'iron_shaft', 'X': '#trtr:precision/4'})
shaped('diffusion_pump', ['TGT', 'CMC', 'IWI'], {'T': TUBE, 'G': FLASK, 'C': COPPER, 'M': 'mercury_flask', 'I': IRON, 'W': WIRE})
shaped('mcleod_gauge', ['TGT', 'TMT', 'PPP'], {'T': TUBE, 'G': FLASK, 'M': 'mercury_flask', 'P': PLANK})
shaped('xray_apparatus', ['N N', 'CTC', 'LLL'], {'N': 'porcelain_insulator', 'C': 'iron_plate', 'T': 'transformer_coil', 'L': 'lead_sheet'})
portioned('fluoroscope', [holds('scheelite', 0.5, 0.8), 'minecraft:paper', 'minecraft:paper', PLANK, PLANK, 'minecraft:glass_pane'])
for recipe, first in {'pressing_mold': 'iron_plate', 'diamond_die': 'sintered_metal_bar', 'sintering_bottle': 'pressed_metal_bar', 'swaging_machine': 'sintered_metal_bar',
                      'valve_bench': 'seal_wire', 'exhaust_bench': 'valve_blank', 'rotary_vacuum_pump': 'mercury_vacuum_pump', 'diffusion_pump': 'rotary_vacuum_pump',
                      'mcleod_gauge': 'mercury_flask', 'xray_apparatus': 'xray_tube', 'coated_cathode': 'valve_stem', 'nickel_anode': 'pressing_mold',
                      'tungsten_lamp_blank': 'fine_wire', 'gas_lamp_blank': 'fine_wire', 'fluorescent_blank': 'coated_cathode', 'open_dewar': 'air_liquefier'}.items():
    unlock(recipe, first)

# ---- prices: what the hands and machines above add; '~~w' is a mol of tungsten. Thorium came to every town as the stuff of gas mantles.
def route(output, count, inputs, hours, level=8):
    return {'id': 'vacuum_' + output, 'output': f'trtr:{output}', 'count': count, 'inputs': {key if key[0] == '~' else ident(key): value for key, value in inputs.items()}, 'hours': hours, 'min_level': level}


STEM = {'glass_tube': 1, 'seal_wire': 1}
write('data/trtr/trtr/economy/vacuum.json', {
    'values': {'~~th': {'0': 6.0}, '~~ar': {'0': 0.5}, '~thorium_nitrate': {'0': 5.0}},
    'routes': [
        route('pressed_metal_bar', 1, {'~~w': 5}, 0.1), route('sintered_metal_bar', 1, {'pressed_metal_bar': 1}, 0.3),
        route('fine_wire', 16, {'sintered_metal_bar': 1}, 0.5), route('seal_wire', 16, {'minecraft:copper_ingot': 1, '~~pt': 0.1}, 0.3),
        route('coated_cathode', 4, {'~~ni': 0.1, '~~ba': 0.1}, 0.2), route('nickel_anode', 4, {'~~ni': 1}, 0.2),
        route('molybdenum_anode', 4, {'~~mo': 5}, 0.5), route('tungsten_target', 2, {'sintered_metal_bar': 1, 'minecraft:copper_ingot': 2}, 0.5),
        route('magnesium_getter', 8, {'~~ni': 0.1, '~~mg': 0.1}, 0.2), route('barium_getter', 8, {'~~ni': 0.1, '~~ba': 0.1, '~~al': 0.1}, 0.2),
        route('screen_flask', 1, {'glass_flask': 1, '~~w': 0.05}, 0.1), route('open_dewar', 1, {'glass_flask': 2, '~~ag': 0.05}, 0.3),
        route('dewar_flask', 1, {'open_dewar': 1}, 0.05), route('liquid_air_flask', 1, {'dewar_flask': 1}, 0.2),
        route('valve_stem', 1, STEM, 0.1), route('valve_blank', 1, {'valve_stem': 1, 'fine_wire': 2, 'nickel_anode': 1, 'magnesium_getter': 1, 'glass_flask': 1}, 0.4),
        route('tungsten_lamp_blank', 1, {'glass_flask': 1, 'fine_wire': 1, 'seal_wire': 2, 'porcelain_insulator': 1}, 0.1),
        route('gas_lamp_blank', 1, {'glass_flask': 1, 'fine_wire': 2, 'seal_wire': 2, 'porcelain_insulator': 1}, 0.1),
        route('fluorescent_blank', 2, {'glass_tube': 2, 'coated_cathode': 2, 'seal_wire': 2, '~~w': 0.1, 'mercury_flask': 1}, 0.2),
        route('fluoroscope', 1, {'~~w': 0.5, 'minecraft:paper': 2, 'minecraft:oak_planks': 2, 'minecraft:glass_pane': 1}, 0.3),
        route('tungsten_lamp', 1, {'tungsten_lamp_blank': 1}, 0.05), route('gas_filled_lamp', 1, {'gas_lamp_blank': 1}, 0.1),
        route('fluorescent_lamp', 1, {'fluorescent_blank': 1}, 0.1), route('vacuum_diode', 1, {'valve_blank': 1}, 0.2), route('triode', 1, {'valve_blank': 1}, 0.25),
        *[route(name, 1, {'valve_blank': 1, extra: 1}, 0.8) for name, extra in
          {'rectifier_valve': 'molybdenum_anode', 'power_triode': 'molybdenum_anode', 'xray_tube': 'tungsten_target', 'cathode_ray_tube': 'screen_flask'}.items()],
        route('dud_valve', 4, {'nickel_anode': 1}, 0)]})
write('data/trtr/trtr/trader_goods/vacuum.json', {'goods': [
    {'item': 'trtr:crystals', 'contents': {'thorium_nitrate': 0.5}, 'min_level': 8, 'count': 4, 'freight': 1.5}]})

# ---- notebook nodes (the page is the knowledge module's)
NODES = {
    'tungsten_light': ('minecraft:glowstone', '白炽', 'White Heat', '丝能多热，灯就能多亮；熔点最高的金属，是打成丝的，不是铸成丝的。',
                       'A lamp is as bright as its wire can be hot; and the metal hardest to melt is hammered into wire, not cast.'),
    'valve': ('minecraft:comparator', '空无之物', 'The Use of Nothing', '灯丝和金属片之间什么也没有，电却只肯朝一个方向过去。',
              'There is nothing between the wire and the plate, and still the current crosses, one way only.'),
    'xray': ('minecraft:bone', '看见骨头', 'Bones on a Screen', '照得久了，手会在好些天以后才疼起来。', 'Stay in it too long, and the hand begins to hurt only days later.'),
}
for name, (icon, zh, en, zh_text, en_text) in NODES.items():
    write(f'data/trtr/advancement/trtr/electric/{name}.json', {
        'parent': 'trtr:trtr/electric/root', 'display': {
            'icon': {'id': icon}, 'title': {'translate': f'advancement.trtr.electric.{name}'}, 'description': {'translate': f'advancement.trtr.electric.{name}.desc'},
            'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False},
        'criteria': {'milestone': {'trigger': 'trtr:milestone', 'conditions': {'id': f'electric/{name}'}}}, 'requirements': [['milestone']]})
    lang({f'advancement.trtr.electric.{name}': (zh, en), f'advancement.trtr.electric.{name}.desc': (zh_text, en_text)})

# ---- texts
NAMES = {
    'sintering_bottle': ('自热烧结瓶', 'Sintering Bottle', '接交流电，11 kW，用母线接；通氢气，压制条自己当电阻丝烧到快化', 'Alternating current, 11 kW, so give it a busbar, and hydrogen: the pressed bar heats itself almost to melting'),
    'swaging_machine': ('旋锻拉丝机', 'Swaging and Drawing Machine', '接轴，3 kW，通煤气；装一只钻石拉模，放烧结条', 'On a shaft, 3 kW, with fuel gas; fit a diamond die and feed it sintered bars'),
    'valve_bench': ('制管台', 'Valve Bench', '通煤气；从芯柱到封壳一件一件装。潜行空手右键调刚装上那件的尺寸', 'Needs fuel gas. Build a valve piece by piece; sneak-click with an empty hand to set the size of the last piece'),
    'exhaust_bench': ('排气台', 'Exhaust Bench', '挨着真空泵、接电；空手右键走一步：抽气、烘烤、烧电极、封口', 'Beside a vacuum pump, on the grid; each empty-handed click is the next step: pump, bake, heat the electrodes, seal'),
    'rotary_vacuum_pump': ('旋片真空泵', 'Rotary Vacuum Pump', '接轴，400 W；抽到 1 Pa，也给扩散泵做前级', 'On a shaft, 400 W; down to 1 Pa, and it backs the diffusion pump'),
    'diffusion_pump': ('汞扩散泵', 'Diffusion Pump', '挨着旋片泵或汞柱泵才抽得动；冷阱里放冰，或倒液态空气', 'Works only behind another pump; give its trap ice or liquid air'),
    'mcleod_gauge': ('麦氏真空计', 'McLeod Gauge', '挨着排气台或泵，读出压力；比较器读得到', 'Beside the exhaust bench or a pump it reads the pressure, and so does a comparator'),
    'xray_apparatus': ('X 光机', 'X-ray Apparatus', '接交流电，装 X 射线管；空手右键照五秒，正面出束。照久了会烂', 'Alternating current and an X-ray tube; an empty hand exposes for five seconds. The beam leaves the front, and too much of it burns'),
    'fluoroscope': ('荧光屏', 'Fluoroscope', '背面朝着 X 光机，六格以内；拿东西右键挂在屏前，人也可以站过去', 'Its back to the X-ray apparatus, within six blocks; hang a thing before it, or let someone stand there'),
    'tungsten_lamp': ('钨丝灯', 'Tungsten Lamp', '25 W，和 60 W 的碳丝灯一样亮，多亮一半的时间', '25 W for the light of a 60 W carbon lamp, and it lasts half as long again'),
    'gas_filled_lamp': ('充气灯', 'Gas-Filled Lamp', '200 W，照得亮四面十格外', '200 W; lights up what stands ten blocks off on every side'),
    'fluorescent_lamp': ('日光灯', 'Fluorescent Lamp', '40 W，要交流电；镇流器占无功，多了要补电容', '40 W, alternating current only; its ballast draws reactive power, so many of them want a capacitor'),
    'pressing_mold': ('压模', 'Pressing Mould', '压粉末、冲阳极用，不消耗', 'Presses powder and stamps anodes; it is not used up'),
    'pressed_metal_bar': ('压制条', 'Pressed Bar', '一碰就掉渣，要进自热烧结瓶', 'Crumbles at a touch; goes into the sintering bottle'),
    'sintered_metal_bar': ('烧结条', 'Sintered Bar', '收紧了，还脆；烧红了才锻得动', 'Dense but brittle: it can only be worked red hot'),
    'diamond_die': ('钻石拉模', 'Diamond Die', '装在旋锻拉丝机上', 'Fits the swaging and drawing machine'),
    'fine_wire': ('细丝', 'Fine Wire', '钨丝做灯丝和阴极，钼丝绕栅极', 'Tungsten for filaments and cathodes, molybdenum for grids'),
    'seal_wire': ('封接丝', 'Seal Wire', None, None),
    'coated_cathode': ('涂层阴极', 'Coated Cathode', '镍套管上刷了碳酸钡；要在排气台上烧透才发射', 'Barium carbonate on a nickel sleeve; it must be burnt through on the pump before it emits'),
    'nickel_anode': ('镍阳极', 'Nickel Anode', '收信管用', 'For receiving valves'),
    'molybdenum_anode': ('钼阳极', 'Molybdenum Anode', '做大功率管和整流管；要硼硅玻璃配钨丝封', 'For power and rectifier valves; wants borosilicate glass sealed on tungsten'),
    'tungsten_target': ('钨靶', 'Tungsten Target', '做 X 射线管；要硼硅玻璃配钨丝封，纯钨阴极', 'For X-ray tubes; wants borosilicate glass sealed on tungsten and a pure tungsten cathode'),
    'magnesium_getter': ('镁消气剂', 'Magnesium Getter', '封口后蒸散，吃掉剩下的一点气', 'Flashed after sealing, it takes up the last trace of gas'),
    'barium_getter': ('钡消气剂', 'Barium Getter', '吃得下的气是镁的好几倍；大管子壁烫，用不了', 'Takes several times what magnesium does; useless in big valves, whose glass runs too hot'),
    'screen_flask': ('涂荧光粉的烧瓶', 'Screened Flask', '封显像管用', 'The envelope of a cathode-ray tube'),
    'open_dewar': ('没抽气的杜瓦瓶', 'Unexhausted Dewar', '夹层要先过汞柱真空泵', 'The space between its walls must be exhausted on the mercury pump'),
    'dewar_flask': ('杜瓦瓶', 'Dewar Flask', '在开着的液态空气分馏机上右键灌满', 'Use it on a running air liquefier to fill it'),
    'liquid_air_flask': ('液态空气', 'Flask of Liquid Air', '倒进扩散泵的冷阱', 'For the cold trap of a diffusion pump'),
    'valve_stem': ('芯柱', 'Valve Stem', None, None),
    'valve_blank': ('没抽气的管子', 'Unexhausted Valve', None, None),
    'tungsten_lamp_blank': ('没抽气的钨丝灯', 'Unexhausted Tungsten Lamp', '过汞柱真空泵，或上排气台', 'Exhaust it on the mercury pump or the exhaust bench'),
    'gas_lamp_blank': ('没充气的螺旋丝灯', 'Unfilled Coil Lamp', '上排气台抽净、烤干，充氩气或氮气', 'Exhaust and bake it on the exhaust bench, then fill it with argon or nitrogen'),
    'fluorescent_blank': ('没抽气的日光灯管', 'Unexhausted Fluorescent Tube', '上排气台，烧透阴极，充氩气', 'On the exhaust bench: heat the cathodes through, fill with argon'),
    'vacuum_diode': ('真空二极管', 'Vacuum Diode', '电只朝一个方向过：检波、整流', 'Lets current through one way only: detects and rectifies'),
    'triode': ('三极管', 'Triode', '栅极上一点点电压管着阳极的大电流：放大、振荡', 'A little voltage on the grid governs the current of the plate: amplifies and oscillates'),
    'rectifier_valve': ('高压整流管', 'Rectifier Valve', '电源用；装进 X 光机，亮一倍', 'For power supplies; in the X-ray apparatus it doubles the output'),
    'power_triode': ('大功率三极管', 'Power Triode', '发射机的末级', 'The last stage of a transmitter'),
    'xray_tube': ('X 射线管', 'X-ray Tube', '装进 X 光机', 'Goes into the X-ray apparatus'),
    'cathode_ray_tube': ('阴极射线管', 'Cathode-Ray Tube', '电子束在屏上画线：示波器用', 'An electron beam draws on its screen: for an oscilloscope'),
    'dud_valve': ('废管', 'Dud Valve', '拿在手里潜行右键敲开，收回电极', 'Sneak-use it in the hand to break it open and get the electrodes back'),
}
T = {}
for name, (zh, en, zh_hint, en_hint) in NAMES.items():
    T[f'{"block" if name in DEVICES + LAMPS else "item"}.trtr.{name}'] = (zh, en)
    if zh_hint:
        T[f'tooltip.trtr.{name}'] = (zh_hint, en_hint)
for item, (zh, en) in {'pressed_metal_bar': ('压制%s条', 'Pressed %s Bar'), 'sintered_metal_bar': ('烧结%s条', 'Sintered %s Bar'), 'fine_wire': ('%s丝', '%s Wire')}.items():
    for metal, (m_zh, m_en) in {'tungsten': ('钨', 'Tungsten'), 'thoriated': ('敷钍钨', 'Thoriated Tungsten'), 'molybdenum': ('钼', 'Molybdenum')}.items():
        T[f'item.trtr.{item}.{metal}'] = (zh % m_zh, en % m_en)
SMALL = {'leak': ('封接裂了，一直漏气：玻璃和引线的膨胀差太多，或者芯柱没退火', 'The seal cracked and leaks: glass and lead expand too differently, or the stem was not annealed'),
         'burnt': ('灯丝在空气里点着，烧断了：先抽到 100 Pa 以下再通电', 'The filament was lit in air and burnt through: pump below 100 Pa first'),
         'glow': ('一通电就满管蓝光：残气太多。烤得更久，抽得更低，或者加消气剂', 'It lights up blue all over: too much gas left. Bake longer, pump lower, or fit a getter'),
         'softened': ('玻壳被烤软了：钼阳极、钨靶要配硼硅玻璃', 'The bulb softened: molybdenum anodes and tungsten targets need borosilicate glass'),
         'stripped': ('高压下的离子把阴极的涂层打光了：X 射线管只能用纯钨', 'Ions at high voltage stripped the cathode: an X-ray tube takes pure tungsten only'),
         'blackened': ('没抽干净，灯丝很快烧断', 'Badly exhausted: the filament soon burnt through'),
         'melted': ('照得太久，靶熔了', 'Exposed too long: the target melted')}
T.update({f'fault.trtr.{key}': value for key, value in SMALL.items()})
T.update({f'cathode.trtr.{key}': value for key, value in {'tungsten': ('纯钨阴极', 'tungsten cathode'), 'thoriated': ('敷钍钨阴极', 'thoriated tungsten cathode'), 'oxide': ('氧化物阴极', 'oxide cathode')}.items()})
T.update({f'getter.trtr.{key}': value for key, value in {'none': ('没有消气剂', 'no getter'), 'magnesium': ('镁消气剂', 'magnesium getter'), 'barium': ('钡消气剂', 'barium getter')}.items()})
T.update({f'seal.trtr.{key}': value for key, value in {'platinum': ('铂', 'platinum'), 'nickel_iron': ('包铜镍钢', 'copper-clad nickel iron'), 'tungsten': ('钨', 'tungsten'), 'copper': ('铜', 'copper')}.items()})
T.update({f'valve.trtr.{key}': (NAMES[item][0], NAMES[item][1]) for key, item in {'diode': 'vacuum_diode', 'triode': 'triode', 'rectifier': 'rectifier_valve',
          'power_triode': 'power_triode', 'xray': 'xray_tube', 'cathode_ray': 'cathode_ray_tube'}.items()})
T.update({
    'item.trtr.valve_blank.of': ('没抽气的%s', 'Unexhausted %s'),
    'tooltip.trtr.valve_stem': ('%s，%s引线', '%s, %s leads'),
    'tooltip.trtr.valve.cathode': ('%s，灯丝 %s W，发射 %s mA', '%s, %s W filament, %s mA emission'),
    'tooltip.trtr.valve.mu': ('放大系数 μ %s', 'amplification μ %s'),
    'tooltip.trtr.valve.soft': ('真空差了一点，阴极发射不足', 'The vacuum is a little poor and the cathode emits less than it should'),
    'tooltip.trtr.seal_wire': ('%s，膨胀系数 %s ×10⁻⁶/K', '%s, expansion %s ×10⁻⁶/K'),
    'tooltip.trtr.seal_wire.soft': ('封得住钠钙玻璃、铅玻璃', 'Seals into soda-lime and lead glass'),
    'tooltip.trtr.seal_wire.hard': ('封得住硼硅玻璃', 'Seals into borosilicate glass'),
    'tooltip.trtr.seal_wire.none': ('哪种玻璃都会裂。镍占镍铁的四成二到四成七才合适', 'Cracks every glass. Nickel should be 42 to 47% of the nickel and iron'),
    'message.trtr.exhaust.empty': ('空着：架上没抽气的管子或灯，一次四只', 'Empty: mount up to four unexhausted valves or lamps'),
    'message.trtr.exhaust.full': ('先把做好的取下来', 'Take the finished ones off first'),
    'message.trtr.exhaust.loaded': ('架着 %s 只 %s，空手右键开始抽气', '%s × %s mounted; click with an empty hand to start pumping'),
    'message.trtr.exhaust.done': ('做好 %s 只：%s', '%s done: %s'),
    'message.trtr.exhaust.pump': ('抽气', 'Pumping'), 'message.trtr.exhaust.bake': ('烘烤玻壳', 'Baking the glass'),
    'message.trtr.exhaust.glow': ('电极通电烧红', 'Electrodes red hot'), 'message.trtr.exhaust.age': ('封了口，正在老练', 'Sealed off, ageing'),
    'message.trtr.exhaust.no_gauge': ('没有真空计，不知道抽到多少', 'no gauge: nobody can tell how far down it is'),
    'message.trtr.exhaust.no_pump': ('泵没在转', 'no pump is running'),
    'message.trtr.exhaust.no_fill': ('要充氩气或氮气：接一只储气柜', 'Needs argon or nitrogen to fill: connect a gas holder'),
    'message.trtr.exhaust.argon_only': ('日光灯只能充氩气', 'A fluorescent tube takes argon only'),
    'message.trtr.valve_bench.empty': ('台上空着，煤气 %s mol。先放玻璃管压芯柱，或架上退过火的芯柱', 'Bench clear, %s mol of gas. Start with a glass tube for a stem, or mount an annealed stem'),
    'message.trtr.valve_bench.no_gas': ('火焰要煤气、水煤气或氢气', 'The flame needs coal gas, water gas or hydrogen'),
    'message.trtr.valve_bench.tube': ('%s管，再放封接丝', 'A tube of %s; now the seal wire'),
    'message.trtr.valve_bench.press': ('玻璃膨胀 %s，引线 %s，合得来。空手右键压成芯柱', 'Glass expands %s, the leads %s: they agree. Click with an empty hand to press the stem'),
    'message.trtr.valve_bench.mismatch': ('玻璃膨胀 %s，引线 %s，差得太多，冷下来会裂', 'Glass expands %s, the leads %s: too different, it will crack as it cools'),
    'message.trtr.valve_bench.stem': ('芯柱压好了，先拿去退火', 'The stem is pressed; anneal it first'),
    'message.trtr.valve_bench.wants_cathode': ('芯柱架好了，装阴极：钨丝或涂层阴极', 'Stem mounted; fit the cathode: tungsten wire or a coated cathode'),
    'message.trtr.valve_bench.cathode': ('%s，直径 %s mm，灯丝 %s W，发射 %s mA。接着绕栅极，或直接装阳极', '%s, %s mm thick, %s W, %s mA emission. Next a grid, or straight to the anode'),
    'message.trtr.valve_bench.grid': ('栅极螺距 %s mm，放大系数约 %s。接着装阳极', 'Grid pitch %s mm, amplification about %s. Next the anode'),
    'message.trtr.valve_bench.anode': ('阳极半径 %s mm', 'Anode radius %s mm'),
    'message.trtr.valve_bench.glass_differs': ('芯柱和玻壳不是一类玻璃，封到一起会裂', 'Stem and bulb are different kinds of glass and would crack apart'),
    'message.trtr.valve_bench.sealed_in': ('封好了：%s，还没抽气', 'Sealed in: %s, not yet exhausted'),
    'message.trtr.sintering.empty': ('空着，氢气 %s mol。放一根压制条', 'Empty, %s mol of hydrogen. Put in a pressed bar'),
    'message.trtr.sintering.no_hydrogen': ('没有氢气，不敢通电：红热的条会烧成氧化物', 'No hydrogen, no current: the hot bar would burn to oxide'),
    'message.trtr.sintering.running': ('%s K，要 %s K 以上才收得紧 · %s%% · 氢气 %s mol', '%s K, closes up above %s K · %s%% · %s mol of hydrogen'),
    'message.trtr.sintering.done': ('取出：%s', 'Ready: %s'),
    'message.trtr.swaging.no_die': ('装一只钻石拉模', 'Fit a diamond die'), 'message.trtr.swaging.no_gas': ('要煤气或氢气把条烧红，凉着一打就碎', 'Needs fuel gas to heat the bar: struck cold it shatters'),
    'message.trtr.swaging.empty': ('等着烧结条，已拉 %s 卷', 'Waiting for a sintered bar; %s coils drawn'), 'message.trtr.swaging.running': ('正在锻拉 %s%%，已拉 %s 卷', 'Working, %s%%; %s coils drawn'),
    'message.trtr.rotary_pump.on': ('正在抽，抽得到 1 Pa', 'Pumping; good for 1 Pa'), 'message.trtr.rotary_pump.off': ('排气台没在抽，歇着', 'Idle: nothing is being exhausted'),
    'message.trtr.diffusion_pump.on': ('汞烧开了', 'The mercury boils'), 'message.trtr.diffusion_pump.heating': ('汞还没烧开', 'Heating the mercury'), 'message.trtr.diffusion_pump.off': ('没在烧', 'Cold'),
    'message.trtr.diffusion_pump.no_trap': ('冷阱是空的', 'the trap is empty'), 'message.trtr.diffusion_pump.ice': ('冷阱里是冰，还顶 %s 秒', 'ice in the trap, %s s left'),
    'message.trtr.diffusion_pump.air': ('冷阱里是液态空气，还顶 %s 秒', 'liquid air in the trap, %s s left'), 'message.trtr.diffusion_pump.floor': ('抽得到 %s Pa', 'good for %s Pa'),
    'message.trtr.mcleod_gauge': ('%s Pa', '%s Pa'), 'message.trtr.mcleod_gauge.idle': ('一个大气压：没有在抽的排气台', 'One atmosphere: no exhaust bench is pumping'),
    'message.trtr.dewar.idle': ('分馏机没在转，没有液态空气', 'The liquefier stands still: no liquid air'),
    'message.trtr.lamp.life': ('还有 %s%% 的寿命', '%s%% of its life left'), 'message.trtr.lamp.worn': ('烧断了，拿一只同样的右键换上', 'Burnt out: use a new one of the same kind on it'),
    'message.trtr.xray_apparatus': ('%s kV · %s · 靶 %s%%', '%s kV · %s · target %s%%'), 'message.trtr.xray_apparatus.half': ('半波', 'half wave'), 'message.trtr.xray_apparatus.full': ('全波', 'full wave'),
    'message.trtr.xray_apparatus.no_tube': ('装一只 X 射线管', 'Fit an X-ray tube'), 'message.trtr.xray_apparatus.melted': ('靶熔了，空手取下换新的', 'The target has melted; take the tube out and fit a new one'),
    'message.trtr.xray_apparatus.needs_ac': ('线上是直流，升不了压：要交流电', 'Direct current cannot be stepped up: it needs alternating current'),
    'message.trtr.fluoroscope.empty': ('屏前空着：挂一件东西，或让人站过去', 'Nothing before the screen: hang something there, or have someone stand in'), 'message.trtr.fluoroscope.holds': ('屏前挂着 %s', '%s hangs before the screen'),
    'message.trtr.xray.blank': ('一片均匀的亮光', 'An even glow'), 'message.trtr.xray.faint': ('%s 只有淡淡的一层影子', '%s leaves only a faint shadow'),
    'message.trtr.xray.black': ('%s 一片漆黑，电压再高些', '%s is black all over: try a higher voltage'),
    'message.trtr.xray.plain': ('%s 透过 %s%%，影子均匀，没有重的东西', '%s lets %s%% through; the shadow is even, nothing heavy in it'),
    'message.trtr.xray.specks': ('%s 透过 %s%%，影子里夹着浓黑的颗粒，占 %s%%：钨、金、铅、钡一类的重矿物', '%s lets %s%% through; black grains in the shadow, %s%% of it: a mineral of tungsten, gold, lead, barium or the like'),
    'message.trtr.xray.heavy': ('%s 几乎整块浓黑，电压再高也透不过：%3$s%% 是钨、金、铅、钡一类的重东西', '%s is black nearly all over at any voltage: %3$s%% of it is tungsten, gold, lead, barium or the like'),
    'message.trtr.xray.bones': ('%s 的骨头好好的', 'The bones of %s are whole'), 'message.trtr.xray.bone_broken': ('%s 的断骨接得正，还要歇 %s 天', 'The broken bone of %s is set; %s days of rest left'),
    'message.trtr.xray.bone_set': ('看清了 %s 断在哪，骨头对正了，再歇 %s 天就好', 'The break in %s is plain to see and set straight: %s more days'),
    'message.trtr.xray.burn': ('照过 X 射线的皮肤红肿溃烂了。离光束远些', 'The skin the X-rays fell on is red and breaking open. Keep out of the beam'),
    'message.trtr.valve_maker.no_pattern': ('%s：制管台上没有样子，先亲手封好一只', '%s: there is no pattern on the valve bench; seal one with your own hands first'),
    'message.trtr.valve_maker.no_parts': ('%s：做管子的料不齐（芯柱要退过火）', '%s: parts are missing for the valve (the stem must be annealed)'),
    'message.trtr.valve_maker.no_gas': ('%s：制管台没有煤气', '%s: the valve bench has no gas'),
    'message.trtr.valve_maker.no_gauge': ('%s：没有真空计，不知道抽没抽好', '%s: without a gauge there is no telling when it is exhausted'),
    'message.trtr.valve_maker.no_pump': ('%s：真空泵没在转', '%s: the vacuum pump is not running'),
    'profession.trtr.valve_maker': ('灯管匠', 'Valve Maker'),
    'element.trtr.ar': ('氩', 'argon'), 'element.trtr.th': ('钍', 'thorium'),
    'compat.trtr.category.vacuum': ('电真空：灯丝、电灯、电子管', 'Vacuum Works: Filaments, Lamps, Valves'), 'emi.category.trtr.vacuum': ('电真空：灯丝、电灯、电子管', 'Vacuum Works: Filaments, Lamps, Valves'),
})
T['tooltip.trtr.valve.perveance'] = ('导流系数 %1$s A/V^1.5；栅极 0 V、阳极 %3$s V 时 %2$s mA；阳极散热 %4$s W', 'Perveance %1$s A/V^1.5; %2$s mA at %3$s V on the anode, grid at 0 V; anode good for %4$s W')
COND = {
    'vacuum_sinter': ('交流电 %s kW，通氢；自己发热到 %s K', '%s kW of alternating current in hydrogen; heats itself to %s K'),
    'vacuum_swage': ('接轴 %s kW，煤气火焰烧红；用一只钻石拉模', '%s kW on the shaft, red hot in a gas flame, through a diamond die'),
    'vacuum_stem': ('煤气火焰里压成，再进退火窑；玻璃和引线的膨胀要合得来', 'Pressed in a gas flame, then annealed; glass and leads must expand alike'),
    'vacuum_build': ('从里往外装：阴极、栅极、阳极、消气剂，套上玻壳封口', 'From the inside out: cathode, grid, anode, getter, then the bulb is sealed on'),
    'vacuum_exhaust': ('抽气，烘到 %s K，电极烧红，封口', 'Pump, bake at %s K, heat the electrodes red, seal off'),
    'vacuum_high': ('要抽到 %s Pa：扩散泵加液态空气的冷阱', 'Must come down to %s Pa: a diffusion pump with liquid air in its trap'),
    'vacuum_fill': ('烤干以后充氩气或氮气', 'Baked dry, then filled with argon or nitrogen'),
    'vacuum_argon': ('阴极烧透以后充氩气', 'Filled with argon once the cathodes are burnt through'),
    'vacuum_dewar': ('在开着的液态空气分馏机上右键', 'Use it on a running air liquefier'),
}
T.update({f'compat.trtr.cond.{key}': value for key, value in COND.items()})
T.update({f'substance.trtr.{key}': value for key, value in {'argon': ('氩', 'Argon'), 'thorium_nitrate': ('硝酸钍', 'Thorium nitrate'), 'thorium_dioxide': ('二氧化钍', 'Thorium dioxide')}.items()})
T.update({f'reaction.trtr.{key}': value for key, value in {
    'thorium_nitrate_calcination': ('硝酸钍烧成了白色的氧化钍，冒出红棕色的烟', 'Thorium nitrate burned to a white oxide and gave off brown fumes'),
    'tungsten_burning': ('红热的钨条见了空气，烧成一堆黄粉', 'The hot tungsten bar met the air and burned to yellow powder'),
    'molybdenum_burning': ('红热的钼条见了空气，冒起白烟', 'The hot molybdenum bar met the air and went up in white smoke'),
    'tungstate_liquor': ('黄色的三氧化钨溶进了碱水', 'The yellow oxide dissolved in lye'),
    'calcium_tungstate_precipitation': ('钨酸钠遇上氯化钙，沉出雪白的粉', 'Calcium chloride brought a snow-white powder out of the tungstate')}.items()})
lang(T)

print('Vacuum data generated.')

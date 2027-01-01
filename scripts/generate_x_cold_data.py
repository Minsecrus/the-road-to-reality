"""Refrigeration module (com.trtr.cold; docs/051): the compression cycle, the cold store, the icebox,
the ice plant, and what the cold is worth to the chemical works.

Models come from cold_models.py, textures from paint_cold_textures.py.
"""
from cold_models import emit
from trtr_gen import block_item_model, drops_self, lang, shaped, tag, unlock, write

emit()

BLOCKS = ['ammonia_compressor', 'refrigerant_condenser', 'expansion_valve', 'evaporator_coil', 'refrigerant_line',
          'refrigerator', 'ice_plant', 'insulating_panel']
for name in BLOCKS:
    drops_self(name)
    tag('block', 'mineable/' + ('axe' if name == 'insulating_panel' else 'pickaxe'), [f'trtr:{name}'], 'minecraft')
block_item_model('refrigerator', 'refrigerator')

# ---- recipes
PLATE, LINE, COPPER, IRON, PANEL = 'iron_plate', 'refrigerant_line', 'minecraft:copper_ingot', 'minecraft:iron_ingot', 'insulating_panel'
RECIPES = {
    # The lines are iron, not copper: ammonia eats copper, and every ammonia plant was piped in steel.
    'refrigerant_line': (['PPP'], {'P': PLATE}, 4, PLATE),
    'ammonia_compressor': (['PSP', 'XBX', 'PPP'],
                           {'P': PLATE, 'S': 'iron_shaft', 'X': '#trtr:precision/4', 'B': 'bearing'}, 1, 'bearing'),
    'refrigerant_condenser': (['CLC', 'CPC', 'CLC'], {'C': COPPER, 'L': LINE, 'P': PLATE}, 1, LINE),
    'expansion_valve': ([' V ', 'LXL'], {'V': 'valve', 'L': LINE, 'X': '#trtr:precision/3'}, 1, LINE),
    'evaporator_coil': (['LLL', 'CCC', 'LLL'], {'L': LINE, 'C': COPPER}, 2, LINE),
    'insulating_panel': (['WWW', 'KKK', 'WWW'], {'W': '#minecraft:planks', 'K': 'minecraft:charcoal'}, 3, 'minecraft:charcoal'),
    'refrigerator': (['IPI', 'I I', 'IPI'], {'I': PLATE, 'P': PANEL}, 1, PANEL),
    'ice_plant': (['PBP', 'PSP', 'PPP'], {'P': PLATE, 'B': PANEL, 'S': 'salt'}, 1, PANEL),
}
for name, (pattern, key, count, trigger) in RECIPES.items():
    shaped(name, pattern, key, count=count)
    unlock(name, trigger)

# ---- tags
tag('block', 'cold/insulation', ['trtr:insulating_panel'])
# What a coil laid against it chills: every vessel, and the two chambers whose window is a low temperature.
VESSELS = ['crystallising_pond', 'evaporating_pan', 'lead_evaporating_pan', 'stoneware_vat', 'leaching_tank', 'settling_tank',
           'retort', 'absorption_tower', 'large_barrel', 'iron_tank', 'stainless_tank', 'lead_tank', 'plastic_tank',
           'hdpe_tank', 'ptfe_lined_tank', 'cast_iron_pot', 'filter_rack']
tag('block', 'cold/jacketed', [f'trtr:{name}' for name in VESSELS] + ['trtr:carbonating_tower', 'trtr:bleach_chamber'])
# The machine other modules look for when they want a cold, clean place (the medicine works' fermenter).
# What another module looks for when it wants somewhere cold: the coil itself, beside the ice of a cellar (药品模块写的同一个标签)
tag('block', 'machines/cold_store', ['trtr:evaporator_coil', 'trtr:refrigerator'])
tag('block', 'liquid_ports', ['trtr:ice_plant'])
tag('block', 'settler/storage', ['trtr:refrigerator'])

# ---- prices (trtr/economy): what the hands and the works add on top of the materials.
def route(output, count, inputs, hours, level=7):
    return {'id': 'cold_' + output, 'output': f'trtr:{output}', 'count': count,
            'inputs': {key: value for key, value in inputs.items()}, 'hours': hours, 'min_level': level}


write('data/trtr/trtr/economy/cold.json', {'values': {}, 'routes': [
    route('refrigerant_line', 4, {'trtr:iron_plate': 3}, 0.2, 5),
    route('insulating_panel', 3, {'minecraft:oak_planks': 6, 'minecraft:charcoal': 3}, 0.3, 3),
    route('ammonia_compressor', 1, {'trtr:iron_plate': 6, 'trtr:iron_shaft': 1, 'trtr:bearing': 1}, 6.0),
    route('refrigerant_condenser', 1, {'minecraft:copper_ingot': 4, 'trtr:refrigerant_line': 2, 'trtr:iron_plate': 1}, 2.0),
    route('expansion_valve', 1, {'trtr:valve': 1, 'trtr:refrigerant_line': 2}, 1.5),
    route('evaporator_coil', 2, {'trtr:refrigerant_line': 6, 'minecraft:copper_ingot': 3}, 1.5),
    route('refrigerator', 1, {'trtr:iron_plate': 6, 'trtr:insulating_panel': 2}, 3.0),
    route('ice_plant', 1, {'trtr:iron_plate': 7, 'trtr:insulating_panel': 1, 'trtr:salt': 1}, 3.0),
]})

# ---- texture requests: none outstanding, paint_cold_textures.py paints every sheet these models ask for.

# ---- translations
lang({
    'block.trtr.ammonia_compressor': ('氨压缩机组', 'Ammonia Compressor Set'),
    'block.trtr.refrigerant_condenser': ('制冷冷凝器', 'Refrigerant Condenser'),
    'block.trtr.expansion_valve': ('膨胀阀', 'Expansion Valve'),
    'block.trtr.evaporator_coil': ('蒸发器盘管', 'Evaporator Coil'),
    'block.trtr.refrigerant_line': ('制冷管', 'Refrigerant Line'),
    'block.trtr.refrigerator': ('冷藏柜', 'Refrigerator'),
    'block.trtr.ice_plant': ('制冰机', 'Ice Plant'),
    'block.trtr.insulating_panel': ('保温板', 'Insulating Panel'),

    'tooltip.trtr.ammonia_compressor': (
        '接轴的 10 kW 负载（电动机带轴也一样）。用制冷管接成压缩机 → 冷凝器 → 膨胀阀 → 蒸发器 → 压缩机的闭合回路，'
        '再从气管灌进氨、二氧化硫或二氧化碳。出多少冷由投进去的功和要抬的温差算。'
        '潜行空手右键抽空，冷媒沿气路送回储气柜；回路装着冷媒却被拆开，整装冷媒喷出来',
        'A 10 kW load on the shaft (a motor on the shaft serves as well). Join compressor, condenser, expansion valve and '
        'evaporator into a closed loop of refrigerant line, then charge it with ammonia, sulfur dioxide or carbon dioxide '
        'through a gas pipe. The cold it makes follows from the work put in and the lift asked of it. Sneak-right-click it '
        'empty-handed to pump down, sending the charge back along the gas path into a holder; break a charged loop and the '
        'whole charge blows out'),
    'tooltip.trtr.refrigerant_condenser': (
        '回路的热端。20 ℃ 的天气里贴着水 30 ℃，露天靠空气 45 ℃，封在不通风的屋里 60 ℃，天热跟着升。热端越凉，同样的功出的冷越多；'
        '二氧化碳的临界温度只有 31 ℃，热端一过就压不成液体',
        'The hot end. In 20 °C weather it runs at 30 °C against water, 45 °C in open air, 60 °C sealed in a room with no draught, '
        'and it follows the weather up and down. The cooler it runs, '
        'the more cold the same work buys; carbon dioxide has a critical point at 31 °C and will not liquefy above it'),
    'tooltip.trtr.expansion_valve': ('空手右键换挡：冷藏 268 K、制冰盐水 263 K、冷冻 245 K。调得越冷，同样的功出的冷越少',
                                     'Right-click empty-handed to change the setting: chill 268 K, ice brine 263 K, freeze 245 K. '
                                     'The colder the setting, the less cold the same work buys'),
    'tooltip.trtr.evaporator_coil': (
        '回路的冷端。贴着制冰机就冻冰；贴着冷藏柜就冷柜子；贴着容器、碳化塔、漂白粉室当盐水夹套用；'
        '什么都不贴、自己站在一间围起来的屋子里，这间屋子就是冷库',
        'The cold end. Against an ice plant it freezes ice; against a refrigerator it chills the cabinet; against a vessel, a '
        'carbonating tower or a bleach chamber it works as a brine jacket; standing alone in a sealed room, it makes that '
        'room a cold store'),
    'tooltip.trtr.refrigerant_line': ('回路里走冷媒的铁管。氨蚀铜，所以氨机的管子一律是铁的',
                                      'The iron tubing of the cycle. Ammonia eats copper, so an ammonia plant is piped in iron'),
    'tooltip.trtr.refrigerator': ('九格的冷藏柜，侧面或背面贴一台蒸发器盘管就凉。保质期倍数由柜温定',
                                  'A nine-slot cabinet; lay an evaporator coil against its side or back and it goes cold. '
                                  'How much longer food keeps follows from the temperature inside'),
    'tooltip.trtr.ice_plant': ('灌清水，贴一台蒸发器盘管，一桶水冻成一块冰。漏斗接得走——接到冰窖里去',
                               'Fill it with clean water, lay an evaporator coil against it, and each can freezes into a block '
                               'of ice. A hopper takes them away — to the ice cellar'),
    'tooltip.trtr.insulating_panel': ('双层木板夹木炭。砌成冷库的墙，漏热只有砖墙的八分之一',
                                      'Double boarding packed with charcoal. Built into the walls of a cold store it leaks an '
                                      'eighth of what a brick wall leaks'),

    'message.trtr.ammonia_compressor': ('%s %s mol · 蒸发 %s K / 冷凝 %s K · 制冷系数 %s · 这一秒 %s kJ',
                                        '%s %s mol · evaporating %s K / condensing %s K · COP %s · %s kJ this second'),
    'message.trtr.evaporator_coil': ('盘管：%s · %s K · 这一秒 %s kJ', 'Coil: %s · %s K · %s kJ this second'),
    'message.trtr.cold_store_status': ('%s · 库温 %s K · 保质期 ×%s · %s 格 · 保温面 %s、砖墙面 %s · 这一秒 %s kJ',
                                       '%s · store at %s K · keeps ×%s · %s cells · %s insulated faces, %s plain · %s kJ this second'),
    'message.trtr.refrigerator': ('柜温 %s K · 保质期 ×%s', 'Cabinet at %s K · keeps ×%s'),
    'message.trtr.ice_plant': ('水 %s / %s mB · 这一桶冻了 %s%% · 出口 %s 块 · 共做出 %s 块',
                               'Water %s / %s mB · this can %s%% frozen · %s blocks at the outlet · %s made in all'),
    'message.trtr.expansion_valve': ('膨胀阀：%s（蒸发 %s K）', 'Expansion valve: %s (evaporating at %s K)'),
    'message.trtr.cold_blow_out': ('回路破了！%s 喷了出来', 'The circuit is broken! The %s has blown out'),
    'message.trtr.cold_pumped_down': ('抽空：%s 收回 %s mol，跑掉 %s mol', 'Pumped down: %s — %s mol recovered, %s mol lost'),
    'message.trtr.cold_uncharged': ('没装冷媒', 'not charged'),
    'message.trtr.cold_circuit.no_condenser': ('回路不通：排气口接不到冷凝器', 'Loop open: the discharge reaches no condenser'),
    'message.trtr.cold_circuit.no_valve': ('回路不通：冷凝器之后没有膨胀阀', 'Loop open: no expansion valve after the condenser'),
    'message.trtr.cold_circuit.no_evaporator': ('回路不通：膨胀阀之后没有蒸发器', 'Loop open: no evaporator after the valve'),
    'message.trtr.cold_circuit.not_closed': ('回路不闭合：蒸发器回不到压缩机的吸气口',
                                             'Loop not closed: the evaporator does not return to the compressor suction'),
    'message.trtr.cold_setting.chill': ('冷藏', 'chill'),
    'message.trtr.cold_setting.brine': ('制冰盐水', 'ice brine'),
    'message.trtr.cold_setting.freeze': ('冷冻', 'freeze'),
    'message.trtr.refrigerant.ammonia': ('氨', 'ammonia'),
    'message.trtr.refrigerant.sulfur_dioxide': ('二氧化硫', 'sulfur dioxide'),
    'message.trtr.refrigerant.carbon_dioxide': ('二氧化碳', 'carbon dioxide'),
    'message.trtr.cold_serves.nothing': ('空着', 'idle'),
    'message.trtr.cold_serves.ice_plant': ('冻制冰机', 'freezing the ice plant'),
    'message.trtr.cold_serves.cabinet': ('冷冷藏柜', 'chilling the cabinet'),
    'message.trtr.cold_serves.jacket': ('当夹套用', 'working as a jacket'),
    'message.trtr.cold_serves.room': ('冷库', 'cold store'),
    'message.trtr.gas_ammonia': ('氨冲得睁不开眼', 'Ammonia stings your eyes shut'),

    # recipe viewer
    'compat.trtr.category.refrigeration': ('制冷', 'Refrigeration'),
    'emi.category.trtr.refrigeration': ('制冷', 'Refrigeration'),
    'compat.trtr.cond.cold_cycle': ('压缩机 → 冷凝器 → 膨胀阀 → 蒸发器 → 压缩机，用制冷管接成闭合回路；'
                                    '压缩机是 %s kW 的机械负载，回路装 %s mol 冷媒',
                                    'Compressor to condenser to expansion valve to evaporator and back, joined by refrigerant '
                                    'line into a closed loop; the compressor is a %s kW load on the shaft and the loop holds %s mol'),
    'compat.trtr.cond.cold_condenser': ('293 K 的天气里的冷凝温度：贴着水 %s K，露天 %s K，封在屋里 %s K；随当地气温升降',
                                        'Condensing temperature in 293 K weather: %s K against water, %s K in open air, %s K sealed in; it follows the local air'),
    'compat.trtr.cond.cold_charge': ('用气管灌 %s，装满 %s mol；气里这一种要占到 %s%% 才收',
                                     'Charge it with %s through a gas pipe, %s mol in all; the gas must be %s%% of that one kind'),
    'compat.trtr.cond.cold_efficiency': ('实际制冷系数是卡诺的 %s%%；临界温度 %s K，冷凝端比它热就压不成液体',
                                         'Reaches %s%% of the Carnot coefficient; above its critical point of %s K the vapour '
                                         'will not liquefy at all'),
    'compat.trtr.cond.cold_setting': ('%s 挡：蒸发 %s K，水冷时制冷系数 %s，满功率每秒搬走 %s kJ',
                                      'Setting %s: evaporating at %s K, COP %s water-cooled, %s kJ a second at full power'),
    'compat.trtr.cond.cold_leak': ('漏热按墙算：保温墙 %s W/(m²·K)，砖墙木墙 %s；库温由制冷量和漏热的差额决定',
                                   'The leak follows the walls: %s W/(m²·K) insulated, %s plain; the store settles where the '
                                   'cold made meets the heat leaking in'),
    'compat.trtr.cond.cold_keeps': ('保质期按温度算：+4 ℃ 约 ×%s，−18 ℃ 约 ×%s；冰窖是这条标尺最温的一端',
                                    'Keeping follows the temperature: about ×%s at +4 °C, ×%s at −18 °C; the ice cellar sits at '
                                    'the warm end of the same scale'),
    'compat.trtr.cond.cold_ice': ('一块冰 = 一只 %s kg 的冰桶，灌 %s mB 清水，从常温冻透要搬走 %s MJ',
                                  'One block of ice is a %s kg can: %s mB of clean water, %s MJ to take out of it'),
    'compat.trtr.cond.cold_jacket': ('盘管贴着容器、碳化塔、漂白粉室当夹套，那台设备向盘管的温度趋近，%s kW',
                                     'A coil laid against a vessel, a carbonating tower or a bleach chamber works as its jacket '
                                     'and pulls it down towards the coil, %s kW'),
})

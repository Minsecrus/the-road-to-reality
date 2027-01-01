"""Internal combustion engines and motor vehicles (docs/040, the com.trtr.engine module): recipes, models, loot, tags, translations,
the progress page `engines` and the texts of its recipe-viewer entries. Models: engine_models.py; sprites: paint_engine_textures.py."""
import engine_models
from generate_x_haulage_data import item_view
from trtr_gen import block_item_model, drops_self, ident, item_model, lang, shaped, shapeless, tag, unlock, write

engine_models.build()
for name in engine_models.ENGINES:
    block_item_model(name)
    drops_self(name)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')
    tag('block', 'liquid_ports', [f'trtr:{name}'])
ITEMS = ['engine_piston', 'magneto', 'spark_plug', 'carburettor', 'injection_pump', 'radiator', 'starter_motor', 'starter_battery', 'starting_handle',
         'leather_tyre', 'tractor_plough', 'tractor_reaper']
for name in ITEMS:
    item_model(name)
item_view('lorry', 'engine_lorry_item', gui_scale=0.4, gui_shift=(0, -2.2, 0), hand=0.3, ground=0.3)
item_view('tractor', 'engine_tractor_item', gui_scale=0.42, gui_shift=(0, -2.6, 0), hand=0.3, ground=0.3)
item_view('motor_locomotive', 'engine_locomotive', gui_scale=0.36, gui_shift=(0.4, -1.4, 0), hand=0.28, ground=0.28)
tag('item', 'engine_lubricants', ['trtr:plant_oil', 'trtr:tallow'])

# ---- recipes. What a part must be made on decides which engine can be built: the gas engine takes planed and screw-cut
# work (precision 3), the oil engines ground bearings (4): crankshafts that run at a thousand turns came with Norton's grinder.
BAR, PLATE, COPPER, WIRE, PLANKS, SHAFT, GEAR = ('wrought_iron_bar', 'iron_plate', 'minecraft:copper_ingot', 'overhead_wire', '#minecraft:planks',
                                                'steel_shaft', 'cut_gear')
RECIPES = {
    'engine_piston': ([' G ', 'TST'], {'G': 'gear_blank', 'T': 'turned_bushing', 'S': SHAFT}, 'gear_blank', 1),
    'magneto': (['BNB', 'WGW', 'BTB'], {'B': BAR, 'N': 'minecraft:string', 'W': WIRE, 'G': GEAR, 'T': 'turned_bushing'}, WIRE, 1),
    'carburettor': (['CTC', ' C '], {'C': COPPER, 'T': 'turned_bushing'}, 'turned_bushing', 1),
    'injection_pump': (['VVV', 'BGB'], {'V': 'valve_gear', 'B': 'bearing', 'G': GEAR}, 'valve_gear', 1),
    'radiator': (['CCC', 'PPP', 'CCC'], {'C': COPPER, 'P': 'iron_pipe'}, 'iron_pipe', 1),
    'starter_motor': (['IWI', 'WSW', 'IGI'], {'I': '#trtr:machine_core', 'W': WIRE, 'S': SHAFT, 'G': GEAR}, WIRE, 1),
    'starter_battery': (['LNL', 'PLP'], {'L': '#c:ingots/lead', 'N': 'porcelain_insulator', 'P': PLANKS}, 'porcelain_insulator', 1),
    'starting_handle': (['SB ', ' B ', ' BB'], {'S': 'minecraft:stick', 'B': BAR}, BAR, 1),
    'leather_tyre': (['LRL', 'R R', 'LRL'], {'L': 'minecraft:leather', 'R': 'rope'}, 'rope', 2),
    'gas_engine': (['PGT', 'CKF'], {'P': 'iron_pipe', 'G': GEAR, 'T': 'turned_bushing', 'C': 'bored_cylinder', 'K': 'engine_piston', 'F': 'machined_frame'},
                   'engine_piston', 1),
    'petrol_engine': (['MAS', 'KBK', 'CFC'], {'M': 'magneto', 'A': 'carburettor', 'S': 'spark_plug', 'K': 'engine_piston', 'C': 'bored_cylinder',
                                              'B': 'bearing', 'F': 'machined_frame'}, 'carburettor', 1),
    'diesel_engine': (['KJK', 'CFC', 'B B'], {'J': 'injection_pump', 'K': 'engine_piston', 'C': 'bored_cylinder', 'B': 'bearing', 'F': 'machined_frame'},
                      'injection_pump', 1),
    # The three vehicles are laid out alike: radiator, engine and gear in front, a body between two beams, the running gear below.
    'lorry': (['REG', 'IPI', 'WSW'], {'R': 'radiator', 'E': 'petrol_engine', 'G': GEAR, 'I': 'i_beam', 'P': PLANKS, 'W': 'wheel_spoke', 'S': SHAFT},
              'petrol_engine', 1),
    'tractor': (['REG', 'IFI', 'WSW'], {'R': 'radiator', 'E': 'diesel_engine', 'G': GEAR, 'I': 'i_beam', 'F': 'machined_frame', 'W': 'wheel_spoke', 'S': SHAFT},
                'diesel_engine', 1),
    'motor_locomotive': (['REG', 'IPI', ' M '], {'R': 'radiator', 'E': 'diesel_engine', 'G': GEAR, 'I': 'i_beam', 'P': PLANKS, 'M': 'minecraft:minecart'},
                         'diesel_engine', 1),
    'tractor_plough': (['III', 'PPP', 'BBB'], {'I': 'angle_iron', 'P': PLATE, 'B': BAR}, 'angle_iron', 1),
    'tractor_reaper': (['KKK', 'PGP', 'III'], {'K': 'iron_sickle', 'P': PLANKS, 'G': GEAR, 'I': 'angle_iron'}, 'iron_sickle', 1),
}
for name, (pattern, key, ingredient, count) in RECIPES.items():
    shaped(name, pattern, key, count=count)
    unlock(name, ingredient)
shapeless('spark_plug', ['porcelain_insulator', 'turned_bushing'], count=2)
unlock('spark_plug', 'porcelain_insulator')

T = {}

# ---- progress page
NODES = [
    ('gas_engine', 'gas_engine', '炉子不要了', 'No Furnace', '煤气在气缸里烧，锅炉、水汽都省了。', 'The gas burns inside the cylinder: no boiler, no steam.'),
    ('petrol_engine', 'petrol_engine', '一点火花', 'A Spark', '汽油自己变成气，火花一点就着。', 'Petrol turns to vapour by itself, and a spark sets it off.'),
    ('diesel_engine', 'diesel_engine', '压出来的火', 'Fire by Squeezing', '空气压得够紧，喷进去的油自己就着了。', 'Squeeze air hard enough and the oil sprayed into it lights itself.'),
    ('lorry', 'lorry', '不吃草的牲口', 'It Eats No Hay', '一车货自己走，车夫坐着。', 'A load that goes by itself while the carter sits.'),
    ('tractor', 'tractor', '三张犁', 'Three Furrows', '一个人一天耕的地，从前要一个村子。', 'One driver ploughs in a day what once took a village.'),
]


def node(name, icon, parent, criteria, **display):
    write(f'data/trtr/advancement/trtr/engines/{name}.json', {
        **({'parent': f'trtr:trtr/engines/{parent}'} if parent else {}),
        'display': {'icon': {'id': ident(icon)}, 'title': {'translate': f'advancement.trtr.engines.{name}'},
                    'description': {'translate': f'advancement.trtr.engines.{name}.desc'}, 'frame': 'task', 'show_toast': True, 'announce_to_chat': False,
                    'hidden': False, **display},
        'criteria': criteria, 'requirements': [[key] for key in criteria]})


node('root', 'engine_piston', None, {'done': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:engine_piston'}]}}},
     background='minecraft:textures/block/iron_block.png')
T['advancement.trtr.engines.root'] = ('内燃机', 'Internal Combustion')
T['advancement.trtr.engines.root.desc'] = ('火怎样进了气缸。', 'How the fire got into the cylinder.')
parent = 'root'
for name, icon, zh, en, zh_text, en_text in NODES:
    node(name, icon, parent, {'milestone': {'trigger': 'trtr:milestone', 'conditions': {'id': f'engines/{name}'}}})
    T[f'advancement.trtr.engines.{name}'] = (zh, en)
    T[f'advancement.trtr.engines.{name}.desc'] = (zh_text, en_text)
    parent = name

# ---- names
for name, zh, en in [
    ('gas_engine', '煤气机', 'Gas Engine'), ('petrol_engine', '汽油机', 'Petrol Engine'), ('diesel_engine', '柴油机', 'Diesel Engine')]:
    T[f'block.trtr.{name}'] = (zh, en)
for name, zh, en in [
    ('engine_piston', '活塞', 'Piston'), ('magneto', '磁电机', 'Magneto'), ('spark_plug', '火花塞', 'Spark Plug'), ('carburettor', '化油器', 'Carburettor'),
    ('injection_pump', '喷油泵', 'Injection Pump'), ('radiator', '散热器', 'Radiator'), ('starter_motor', '起动电动机', 'Starter Motor'),
    ('starter_battery', '起动电池', 'Starter Battery'), ('starting_handle', '摇把', 'Starting Handle'), ('leather_tyre', '皮轮胎', 'Leather Tyre'),
    ('tractor_plough', '拖拉机犁', 'Tractor Plough'), ('tractor_reaper', '收割机', 'Reaper'), ('lorry', '载货汽车', 'Lorry'), ('tractor', '拖拉机', 'Tractor'),
    ('motor_locomotive', '内燃机车', 'Diesel Locomotive')]:
    T[f'item.trtr.{name}'] = (zh, en)
for name in ('lorry', 'tractor', 'motor_locomotive'):
    T[f'entity.trtr.{name}'] = T[f'item.trtr.{name}']

T.update({
    'key.trtr.implement': ('放下、提起拖拉机的农具', "Lower or Raise the Tractor's Implement"),
    # ---- tooltips
    'tooltip.trtr.gas_engine': ('15 kW，效率 17%；烧气管送来的煤气，要飞轮。废气从头顶走，接烟囱', '15 kW at 17%; burns gas from a gas pipe, needs a flywheel. The exhaust leaves at the top: give it a chimney'),
    'tooltip.trtr.petrol_engine': ('20 kW，效率 20%；只烧汽油。尾气里一氧化碳多，屋里要接烟囱', '20 kW at 20%; petrol only. Its exhaust is rich in carbon monoxide: indoors it needs a chimney'),
    'tooltip.trtr.diesel_engine': ('60 kW，效率 33%；烧柴油、煤油，要飞轮', '60 kW at 33%; burns diesel oil or kerosene, needs a flywheel'),
    'tooltip.trtr.engine_piston': ('发动机咬死、敲坏了，拿它换上', 'Fit it to an engine that has seized or knocked itself to pieces'),
    'tooltip.trtr.magneto': ('转起来自己发出点火的高压电，不要电池', 'Makes its own high-tension spark as it turns; no battery needed'),
    'tooltip.trtr.carburettor': ('把汽油吸成雾，配好空气', 'Draws petrol into a mist and mixes it with air'),
    'tooltip.trtr.injection_pump': ('把柴油以几百个大气压喷进气缸，柱塞要磨到微米', 'Sprays diesel oil in at hundreds of atmospheres; the plungers are ground to a few microns'),
    'tooltip.trtr.radiator': ('装在固定的发动机上，水循环着用，不再一直蒸掉', 'Fitted to a stationary engine, the water goes round instead of boiling away'),
    'tooltip.trtr.starter_motor': ('和起动电池一起装上，就不用人盘车', 'With a starter battery it saves cranking by hand'),
    'tooltip.trtr.starting_handle': ('拿着它对汽车、拖拉机连着右键，把发动机摇着', 'Use it on a lorry or tractor again and again to crank the engine'),
    'tooltip.trtr.leather_tyre': ('四条一副，拿着对车右键装上', 'A set is four; use them on the vehicle'),
    'tooltip.trtr.tyre': ('最快每小时 %s 公里，走 %s 公里磨穿', 'Good for %s km/h; worn through after %s km'),
    'tooltip.trtr.tractor_plough': ('挂在拖拉机后面，一趟耕三格宽；斗里有种子就跟着播上', "Behind the tractor: ploughs three blocks wide, and sows if there is seed in the tractor's bin"),
    'tooltip.trtr.tractor_reaper': ('挂在拖拉机前面，一趟割三格宽，割下来的进斗', "Ahead of the tractor: cuts three blocks wide into the tractor's bin"),
    'tooltip.trtr.lorry': ('54 格，烧汽油；坐上去按前后左右开，潜行右键开货厢。车夫也会开', '54 slots, burns petrol; ride it and steer with the movement keys, sneak-use for the load. Carters drive it too'),
    'tooltip.trtr.tractor': ('27 格的斗，烧柴油；挂上犁或收割机，坐上去按键放下农具', 'A bin of 27 slots, burns diesel oil; hitch a plough or reaper and lower it with a key from the seat'),
    'tooltip.trtr.motor_locomotive': ('放在轨道上，拖得和蒸汽机车一样多，烧柴油，不用等汽。坐上按前后推拉油门；潜行空手右键挂车、摘车', 'Set it on rails: it hauls what the steam locomotive does on diesel oil, with no steam to raise. Ride it, forward and back work the throttle; sneak-use empty-handed to couple the carts or let them go'),
    'message.trtr.motor_locomotive.status': ('%s · 油门：%s', '%s · throttle: %s'),
    'tooltip.trtr.starter_battery.dry': ('还没灌酸：拿着对盛稀硫酸（三成以上）的容器右键', 'Dry: use it on a vessel of dilute sulfuric acid (30% or more)'),
    'tooltip.trtr.starter_battery.charge': ('电量 %s%%；装在发动机上由它充电', 'Charge %s%%; an engine it is fitted to charges it'),
    'message.trtr.starter_battery.dry': ('电池还没灌酸', 'The battery has no acid in it yet'),
    # ---- engine status
    'message.trtr.engine.running': ('在转', 'Running'), 'message.trtr.engine.knocking': ('在转，油不对，敲缸', 'Running on the wrong oil, knocking'),
    'message.trtr.engine.cold': ('停着', 'Stopped'), 'message.trtr.engine.switched_off': ('停着', 'Stopped'),
    'message.trtr.engine.tripped': ('超速脱扣：没有调速器，负荷太轻', 'Tripped by overspeed: no governor and too light a load'),
    'message.trtr.engine.stalled': ('憋熄了：带着太重的活起步。先用离合脱开，空转起来再合上，或者减速', 'Stalled: too heavy a start. Let it run up with the clutch out, or gear it down'),
    'message.trtr.engine.seized': ('咬死了，拿一只活塞换上', 'Seized: fit a new piston'), 'message.trtr.engine.drowned': ('进水熄火', 'Drowned'),
    'message.trtr.engine.no_flywheel': ('传动里要有飞轮', 'Needs a flywheel on the shafting'),
    'message.trtr.engine.no_gas': ('没有煤气', 'No gas'), 'message.trtr.engine.lean_gas': ('煤气太瘦，点不着', 'The gas is too lean to fire'),
    'message.trtr.engine.no_fuel': ('没油了', 'Out of fuel'),
    'message.trtr.engine.heavy_fuel': ('点不着：油太重，化油器蒸不出来，要汽油', 'Will not fire: the oil is too heavy for the carburettor, it wants petrol'),
    'message.trtr.engine.light_fuel': ('点不着：油太轻，压不出火，要柴油', 'Will not fire: the oil is too light to light by compression, it wants diesel oil'),
    'message.trtr.engine.bag': ('气囊 %s%%', 'gas %s%%'), 'message.trtr.engine.tank': ('油箱 %s%%', 'fuel %s%%'),
    'message.trtr.engine.water': ('水 %s%%，%s ℃', 'water %s%% at %s °C'), 'message.trtr.engine.oil': ('机油 %s%%', 'oil %s%%'),
    'message.trtr.engine.no_oil': ('没有机油！', 'no oil!'), 'message.trtr.engine.battery': ('电池 %s%%', 'battery %s%%'),
    'message.trtr.engine.governed': ('%s W，调速器，%s r/min', '%s W, governed, %s r/min'), 'message.trtr.engine.hand_throttle': ('%s W，手定油门 %s%%，%s r/min', '%s W, hand throttle %s%%, %s r/min'),
    'message.trtr.engine.fitted': ('装上了%s', 'Fitted: %s'), 'message.trtr.engine.already_fitted': ('已经有%s了', 'It already has: %s'),
    'message.trtr.engine.stop_first': ('先停车（潜行空手右键）', 'Stop it first (sneak-use with an empty hand)'),
    'message.trtr.engine.sound': ('机器好好的，不用换', 'It is sound, nothing to replace'),
    'message.trtr.engine.oil_full': ('机油满了', 'The sump is full'), 'message.trtr.engine.water_full': ('水满了', 'The jacket is full'),
    'message.trtr.engine.tank_full': ('油箱满了', 'The tank is full'), 'message.trtr.engine.burns_gas': ('煤气机不烧油，要从气管供气', 'A gas engine burns no oil: feed it from a gas pipe'),
    'message.trtr.engine.water_in_fuel': ('油里有水：静置分层，把水放掉再加', 'There is water in the oil: let it settle and run the water off first'),
    'message.trtr.engine.not_for_engine': ('这不是发动机用的', 'That is of no use to an engine'),
    # ---- vehicles
    'message.trtr.vehicle.dashboard': ('%s 公里/时 · %s', '%s km/h · %s'), 'message.trtr.vehicle.tyres_needed': ('要 %s 条一副', 'A set is %s'),
    'message.trtr.vehicle.tyres_fitted': ('换上了%s', 'Fitted: %s'), 'message.trtr.vehicle.tyres_worn': ('轮胎磨穿了，车在拿轮辋跑', 'The tyres are worn through: it is running on its rims'),
    'message.trtr.vehicle.no_room': ('这里放不下，四周要空出两格宽', 'No room here: it needs a space two blocks wide'),
    'message.trtr.tractor.hitched': ('挂上了%s', 'Hitched: %s'), 'message.trtr.tractor.lowered': ('放下%s', 'Lowered: %s'), 'message.trtr.tractor.raised': ('提起%s', 'Raised: %s'),
    # ---- recipe viewers
    'compat.trtr.category.engines': ('内燃机', 'Internal Combustion Engines'),
    'compat.trtr.cond.engine_power': ('%s kW，效率 %s%%', '%s kW at %s%%'),
    'compat.trtr.cond.engine_gas': ('气管送来的煤气：焦炉气、水煤气、发生炉和高炉的炉顶气', 'Gas from a gas pipe: coke-oven gas, water gas, producer or blast-furnace gas'),
    'compat.trtr.cond.engine_minute': ('满负荷每分钟 %s mB', '%s mB a minute at full load'),
    'compat.trtr.cond.engine_needs': ('还要水和机油，废气接烟囱', 'Also water and lubricating oil; chimney for the exhaust'),
})
lang(T)

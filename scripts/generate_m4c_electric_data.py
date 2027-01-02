"""Electric module (docs/014 M4c; docs/018 electricity): grid blocks, sources, electrolytic cells, plating,
electric furnaces, telegraph and lamps.

Recipes, models, loot, tags and translations of the `electric` module (com.trtr.electric).
The block models (geometry, faces, states) are in electric_models.py, their textures in paint_electric_machine_textures.py.
"""
import json

import electric_models
from trtr_gen import (
    PRODUCT_FORMS, ROOT, block_loot, drops_self, item_model, layered_item_model, product_item_model, shaped, shapeless, tag, write,
)

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]

BLOCKS = ['overhead_wire', 'busbar', 'knife_switch', 'fuse_box', 'ammeter', 'voltmeter', 'voltaic_pile', 'daniell_cell',
          'lead_acid_battery', 'dynamo', 'electric_motor', 'water_turbine', 'copper_refining_cell', 'zinc_electrowinning_cell',
          'water_electrolyser', 'diaphragm_cell', 'mercury_cell', 'downs_cell', 'magnesium_cell', 'hall_heroult_cell', 'plating_bath',
          'resistance_furnace', 'arc_furnace', 'telegraph', 'incandescent_lamp', 'arc_lamp',
          'air_filled_lamp', 'mercury_vacuum_pump']
CARRIES = {'overhead_wire': ['trtr:composition'], 'busbar': ['trtr:composition'],
           'lead_acid_battery': ['trtr:cell_contents'], 'daniell_cell': ['trtr:cell_contents'],
           'dynamo': ['trtr:winding', 'trtr:core_loss', 'trtr:insulation_state', 'trtr:brushes'],
           'electric_motor': ['trtr:winding', 'trtr:core_loss', 'trtr:insulation_state', 'trtr:brushes']}
ITEMS = ['anode_slime', 'raw_porcelain_insulator', 'porcelain_insulator', 'draw_plate', 'fuse_link', 'green_electrode',
         'graphite_electrode', 'filament_pack', 'carbon_filament']

electric_models.emit(BLOCKS)
for name in BLOCKS:
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')
    if name in CARRIES:
        block_loot(name, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
            'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                'function': 'minecraft:copy_components', 'source': 'block_entity',
                'include': CARRIES[name]}]}]}])
    else:
        drops_self(name)
for name in ITEMS:
    item_model(name)
# Goods told apart by composition: one grey shape per form, tinted with the main substance (ProductForm, ProductClient).
for form in PRODUCT_FORMS:
    layered_item_model(f'form/{form}', f'form/{form}', f'form/{form}_outline')
product_item_model('metal_button', 'button')

# ---- tags
# The green electrode's binder is #trtr:materials/pitch (ironworks `coal_tar_pitch`); the dynamo's rotor turns in any
# of #trtr:journal_bearings (com.trtr.fit).
# Cores: wrought iron, or plate; plate of steel with 3% silicon halves the core loss (WoundMachineRecipe).
tag('item', 'porcelain_clays', ['trtr:fireclay_ball', 'trtr:kaolin'])
tag('item', 'machine_core', ['minecraft:iron_ingot', 'trtr:iron_plate'])
tag('item', 'materials/carbon_filler', ['minecraft:charcoal', 'minecraft:coal'])
tag('item', 'insulators', ['trtr:porcelain_insulator'])

# ---- recipes: all three wide or three tall, so none can be made in (or collide with) the 2x2 grid
# The insulator slot takes the tag: porcelain, or bakelite once the organic module makes it (docs/038).
C, I, P, N, G, B = 'minecraft:copper_ingot', 'minecraft:iron_ingot', '#minecraft:planks', '#trtr:insulators', 'minecraft:glass', 'minecraft:brick'
L, E, W, CLOTH = '#c:ingots/lead', 'graphite_electrode', 'overhead_wire', '#minecraft:wool'
SHAPED = {
    'raw_porcelain_insulator': (['K', 'F', 'K'], {'K': '#trtr:porcelain_clays', 'F': 'minecraft:flint'}, 4),
    'draw_plate': ([' I ', 'IFI', ' I '], {'I': I, 'F': 'minecraft:flint'}, 1),
    'fuse_link': (['S', 'T', 'S'], {'S': 'minecraft:stick', 'T': 'tin_ingot'}, 4),
    'knife_switch': ([' C ', 'NCN', 'PPP'], {'C': C, 'N': N, 'P': P}, 1),
    'fuse_box': (['NFN', 'PPP'], {'N': N, 'F': 'fuse_link', 'P': P}, 1),
    'ammeter': (['GGG', 'CIC', 'PNP'], {'G': G, 'C': C, 'I': I, 'P': P, 'N': N}, 1),
    'voltmeter': (['GGG', 'CNC', 'PIP'], {'G': G, 'C': C, 'I': I, 'P': P, 'N': N}, 1),
    'voltaic_pile': (['CWC', 'CWC', 'PPP'], {'C': C, 'W': CLOTH, 'P': P}, 1),
    'daniell_cell': (['CJC', 'CJC', 'BBB'], {'C': C, 'J': 'jar', 'B': B}, 1),
    'lead_acid_battery': (['LNL', 'LGL', 'PPP'], {'L': L, 'N': N, 'G': G, 'P': P}, 1),
    'water_turbine': (['III', 'I I', 'ISI'], {'I': I, 'S': 'iron_shaft'}, 1),
    'copper_refining_cell': (['CPC', 'CPC', 'N N'], {'C': C, 'P': P, 'N': N}, 1),
    'zinc_electrowinning_cell': (['LPI', 'LPI', 'N N'], {'L': L, 'P': P, 'I': I, 'N': N}, 1),
    'water_electrolyser': (['IPI', 'IPI', 'N N'], {'I': I, 'P': P, 'N': N}, 1),
    'diaphragm_cell': (['EWI', 'EWI', 'N N'], {'E': E, 'W': CLOTH, 'I': I, 'N': N}, 1),
    'mercury_cell': (['EPI', 'EPI', 'NIN'], {'E': E, 'P': P, 'I': I, 'N': N}, 1),
    'downs_cell': (['IEI', 'IEI', 'BBB'], {'I': I, 'E': E, 'B': B}, 1),
    'magnesium_cell': (['IEI', 'BEB', 'BBB'], {'I': I, 'E': E, 'B': B}, 1),
    'hall_heroult_cell': (['I I', 'IEI', 'III'], {'I': I, 'E': E}, 1),
    'plating_bath': (['C C', 'NPN'], {'C': C, 'N': N, 'P': P}, 1),
    'resistance_furnace': (['BBB', 'BWB', 'BIB'], {'B': 'refractory_brick', 'W': W, 'I': I}, 1),
    'arc_furnace': (['BEB', 'B B', 'III'], {'B': 'refractory_brick', 'E': E, 'I': I}, 1),
    'telegraph': ([' I ', 'WCW', 'PPP'], {'I': I, 'W': W, 'C': C, 'P': P}, 1),
    'air_filled_lamp': ([' G ', 'GKG', ' N '], {'G': G, 'K': 'carbon_filament', 'N': N}, 1),
    'mercury_vacuum_pump': (['TGT', 'PMP', 'PSP'], {'T': 'glass_tube', 'G': G, 'M': 'mercury_flask', 'P': P, 'S': 'iron_shaft'}, 1),
    'filament_pack': (['LTL', ' K '], {'T': 'minecraft:string', 'K': 'minecraft:charcoal', 'L': 'minecraft:clay_ball'}, 2),
    'arc_lamp': ([' G ', 'E E', ' N '], {'G': G, 'E': E, 'N': N}, 1),
}
for name, (pattern, key, count) in SHAPED.items():
    shaped(name, pattern, key, count=count)
# The wires in the grid are the winding: their metal goes into the machine (WoundMachineRecipe). A finished machine under
# three wires is rewound.
shaped('dynamo', ['IWI', 'WXW', 'ICI'], {'I': '#trtr:machine_core', 'W': W, 'X': '#trtr:journal_bearings', 'C': C}, kind='trtr:wound_machine')
shaped('electric_motor', ['IWI', 'WIW', 'ICI'], {'I': '#trtr:machine_core', 'W': W, 'C': C}, kind='trtr:wound_machine')
for name in ('dynamo', 'electric_motor'):
    shaped(f'{name}_rewinding', ['WWW', ' M '], {'W': W, 'M': name}, output=name, kind='trtr:wound_machine')
write('data/trtr/trtr/economy/electric.json', {'routes': [
    {'id': 'carbon_filament', 'output': 'trtr:carbon_filament', 'count': 1, 'inputs': {'trtr:filament_pack': 1}, 'hours': 0.02,
     'fuel': {'minecraft:charcoal': 0.0625}, 'min_level': 5},
    {'id': 'exhausted_lamp', 'output': 'trtr:incandescent_lamp', 'count': 1, 'inputs': {'trtr:air_filled_lamp': 1}, 'hours': 0.05, 'min_level': 5},
    {'id': 'dry_cell', 'output': 'trtr:dry_cell', 'count': 4, 'inputs': {'trtr:zinc_ingot': 1, 'minecraft:charcoal': 1}, 'hours': 0.3, 'min_level': 7},
    # worth the zinc a retort gets back from it
    {'id': 'spent_dry_cell', 'output': 'trtr:spent_dry_cell', 'count': 5, 'inputs': {'trtr:zinc_ingot': 1}, 'hours': 0, 'min_level': 7}]})
shapeless('green_electrode', ['#trtr:materials/carbon_filler', '#trtr:materials/carbon_filler', '#trtr:materials/pitch'])
# Wire and busbar: the metal's composition goes into the conductor (ConductorRecipe).
write('data/trtr/recipe/conductor_drawing.json', {'type': 'trtr:conductor_drawing', 'category': 'misc'})
# Dry cells: zinc, pyrolusite, sal ammoniac and carbon, counted by what is in them (DryCells.Making).
write('data/trtr/recipe/dry_cell_making.json', {'type': 'trtr:dry_cell_making', 'category': 'misc'})
item_model('dry_cell')
item_model('spent_dry_cell')
write('assets/trtr/models/item/hand_lamp_on.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'trtr:item/hand_lamp_on'}})
write('assets/trtr/models/item/hand_lamp.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'trtr:item/hand_lamp'},
      'overrides': [{'predicate': {'custom_model_data': 1}, 'model': 'trtr:item/hand_lamp_on'}]})
shaped('hand_lamp', [' R ', 'PLP', 'PWP'], {'R': 'rope', 'P': '#minecraft:planks', 'L': 'incandescent_lamp', 'W': 'overhead_wire'})

# ---- translations
t = {
 'block.trtr.overhead_wire': ('瓷瓶导线', 'Wire on Insulators'), 'block.trtr.busbar': ('母线', 'Busbar'),
 'block.trtr.knife_switch': ('闸刀开关', 'Knife Switch'), 'block.trtr.fuse_box': ('熔断器', 'Fuse Box'),
 'block.trtr.ammeter': ('电流表', 'Ammeter'), 'block.trtr.voltmeter': ('电压表', 'Voltmeter'),
 'block.trtr.voltaic_pile': ('伏打电堆', 'Voltaic Pile'), 'block.trtr.daniell_cell': ('丹尼尔电池', 'Daniell Cell'),
 'block.trtr.lead_acid_battery': ('铅酸蓄电池', 'Lead-Acid Battery'), 'block.trtr.dynamo': ('直流发电机', 'Dynamo'),
 'block.trtr.electric_motor': ('电动机', 'Electric Motor'), 'block.trtr.water_turbine': ('水轮机', 'Water Turbine'),
 'block.trtr.copper_refining_cell': ('铜精炼槽', 'Copper Refining Cell'),
 'block.trtr.zinc_electrowinning_cell': ('电积锌槽', 'Zinc Electrowinning Cell'),
 'block.trtr.water_electrolyser': ('电解水槽', 'Water Electrolyser'),
 'block.trtr.diaphragm_cell': ('隔膜槽', 'Diaphragm Cell'), 'block.trtr.mercury_cell': ('汞阴极槽', 'Mercury Cell'),
 'block.trtr.downs_cell': ('钠电解槽', 'Sodium Cell'), 'block.trtr.magnesium_cell': ('镁电解槽', 'Magnesium Cell'),
 'block.trtr.hall_heroult_cell': ('铝电解槽', 'Aluminium Pot'), 'block.trtr.plating_bath': ('电镀槽', 'Plating Bath'),
 'block.trtr.resistance_furnace': ('电阻炉', 'Resistance Furnace'), 'block.trtr.arc_furnace': ('电弧炉', 'Arc Furnace'),
 'item.trtr.dry_cell': ('干电池', 'Dry Cell'),
 'tooltip.trtr.dry_cell': ('装在机器里用：电磁开关、手提电灯。用完不能再充', 'Goes inside a device: solenoid, hand lamp. It cannot be charged again'),
 'item.trtr.spent_dry_cell': ('废干电池', 'Spent Dry Cell'),
 'tooltip.trtr.spent_dry_cell': ('锌筒蚀穿了。放进下行蒸馏罐能蒸出剩下的锌', 'The zinc can is eaten through. A zinc retort gets back the zinc that is left'),
 'item.trtr.hand_lamp': ('手提电灯', 'Electric Hand Lamp'),
 'tooltip.trtr.hand_lamp': ('右键开关，蹲下右键换干电池；拿在手上照亮，瓦斯里也能用', 'Use to switch it, sneak-use to change the dry cell; lights the way in the hand, safe in firedamp'),
 'message.trtr.hand_lamp.empty': ('没有电：身上带着干电池，蹲下右键换', 'No current: carry a dry cell and sneak-use to fit it'),
 'message.trtr.hand_lamp.no_cell': ('身上没有干电池', 'You carry no dry cell'),
 'message.trtr.dry_cell.fitted': ('装上了，电量 %s%%', 'Fitted, %s%% left'),
 'message.trtr.dry_cell.left': (' · 干电池 %s%%', ' · dry cell %s%%'),
 'block.trtr.telegraph': ('电报机', 'Telegraph'), 'block.trtr.incandescent_lamp': ('碳丝灯', 'Carbon Filament Lamp'),
 'block.trtr.arc_lamp': ('弧光灯', 'Arc Lamp'),
 'block.trtr.air_filled_lamp': ('没抽气的碳丝灯', 'Unexhausted Carbon Lamp'),
 'block.trtr.mercury_vacuum_pump': ('汞柱真空泵', 'Mercury Vacuum Pump'),
 'item.trtr.filament_pack': ('封好的灯丝坯', 'Packed Filament'), 'item.trtr.carbon_filament': ('碳丝', 'Carbon Filament'),
 'item.trtr.metal_button': ('金属块', 'Metal Button'), 'item.trtr.metal_button.of': ('%s块', '%s Button'),
 'item.trtr.form.button': ('%s珠', '%s Button'), 'item.trtr.form.ingot': ('%s锭', '%s Ingot'),
 'item.trtr.form.lump': ('%s块', '%s Lump'), 'item.trtr.form.powder': ('%s粉', '%s Powder'),
 'item.trtr.form.crystals': ('%s晶体', '%s Crystals'), 'item.trtr.form.jar': ('罐装%s', 'Jar of %s'),
 'item.trtr.form.flask': ('瓶装%s', 'Flask of %s'),
 'item.trtr.anode_slime': ('阳极泥', 'Anode Slime'), 'item.trtr.porcelain_insulator': ('瓷瓶', 'Porcelain Insulator'), 'item.trtr.raw_porcelain_insulator': ('瓷瓶坯', 'Unfired Porcelain Insulator'),
 'tooltip.trtr.raw_porcelain_insulator': ('进窑膛烧到 1650 K 才成瓷，烧木炭要鼓风；陶窑烧不到', 'Turns to porcelain at 1650 K in a kiln hearth, charcoal with a blast; the small kiln cannot reach it'),
 'item.trtr.draw_plate': ('拉丝板', 'Draw Plate'), 'item.trtr.fuse_link': ('熔丝', 'Fuse Link'),
 'item.trtr.green_electrode': ('生电极', 'Green Electrode'), 'item.trtr.graphite_electrode': ('石墨电极', 'Graphite Electrode'),
 'message.trtr.switch_open': ('开关拉开', 'Switch open'), 'message.trtr.switch_closed': ('开关合上', 'Switch closed'),
 'message.trtr.fuse_blown': ('熔丝烧断了，换一根（%s A）', 'The fuse has blown; fit a new link (%s A)'),
 'message.trtr.fuse_ok': ('熔丝好着，额定 %s A', 'The link is whole, rated %s A'), 'message.trtr.fuse_replaced': ('换上了新熔丝', 'New fuse link fitted'),
 'message.trtr.ammeter': ('%s A', '%s A'), 'message.trtr.voltmeter': ('%s V', '%s V'),
 'message.trtr.cell_full': ('装不下了', 'No room for more'),
 'message.trtr.pile': ('锌 %s mol · %s', 'Zinc %s mol · %s'),
 'message.trtr.daniell': ('锌 %s mol · 硫酸铜 %s mol · 沉积铜 %s mol', 'zinc %s mol · copper sulfate %s mol · copper plated %s mol'),
 'message.trtr.battery_needs_acid': ('要灌 250 mB 30% 以上的硫酸', 'Needs 250 mB of sulfuric acid, 30% or stronger'),
 'message.trtr.vacuum_pump': ('待抽 %s 只 · 这一只 %s%% · 抽好 %s 只', '%s waiting · this one %s%% · %s exhausted'),
 'message.trtr.lamp_burnt_out': ('灯泡里有空气，碳丝一通电就烧断了', 'There was air in the bulb: the carbon burnt through at once'),
 'message.trtr.turbine': ('%s · 压力表 %s · 流量表 %s', '%s · pressure %s · flow %s'),
 'message.trtr.cell_rating': ('额定电流 %s A', 'Rated current %s A'),
 'message.trtr.cell_status': ('槽组 %s 槽（吃满母线要 %s）· %s', '%s cells in series (%s fill the busbar) · %s'),
 'message.trtr.cell_too_many': ('槽太多，电压不够，不通电', 'too many cells in series: no current'),
 'message.trtr.cell_not_ready': ('这一槽没有料', 'this cell has nothing to electrolyse'),
 'message.trtr.cell_no_vessel': ('下面要放一只装电解液的容器', 'Needs a vessel of electrolyte underneath'),
 'message.trtr.cell_pot': ('熔体%s，%s mol', 'Bath %s, %s mol'),
 'message.trtr.cell_deposit': ('产物 %s mol', 'product %s mol'),
 'message.trtr.anode_effect': ('阳极效应！槽压突升，快加氧化铝', 'Anode effect! The voltage has shot up: feed alumina'),
 'message.trtr.electric_furnace_on': ('通电 · 表上 %s → %s K · %s · %s', 'on · gauge %s → %s K · %s · %s'),
 'message.trtr.electric_furnace_off': ('断电 · 表上 %s（设定 %s K）· %s · %s', 'off · gauge %s (set %s K) · %s · %s'),
 'message.trtr.electric_furnace_electrodes': ('电极 %s 根，还烧 %s 秒', '%s electrode(s), %s s left'),
 'message.trtr.electric_furnace_rods': ('石墨棒 %s 根，吃得下 %s kW', '%s graphite rod(s), takes up to %s kW'),
 'message.trtr.telegraph_dead': ('线路上没有电', 'The line is dead'),
 'message.trtr.telegraph_down': ('电键按下', 'Key down'), 'message.trtr.telegraph_up': ('电键松开', 'Key up'),
 'tooltip.trtr.conductor_resistance': ('相对电阻 %s（纯铜 = 1）', 'Relative resistance %s (pure copper = 1)'),
 'tooltip.trtr.winding': ('绕组相对电阻 %s，带十千瓦时效率 %s%%', 'Winding resistance %s, efficiency at ten kilowatts %s%%'),
 'message.trtr.machine.efficiency': ('效率 %s%%', 'efficiency %s%%'), 'message.trtr.machine.frame': ('%2$s 台连成一台，效率 %1$s%%', '%2$s in one frame, efficiency %1$s%%'),
 'tooltip.trtr.metal_amount': ('%s mol', '%s mol'), 'tooltip.trtr.plating': ('镀%s', 'Plated with %s'),
 'tooltip.trtr.overhead_wire': ('裸线，带电时别碰；每段最多 100 A', 'Bare wire: do not touch when live; 100 A at most'),
 'tooltip.trtr.busbar': ('电阻是同材料导线的 1/20，最多 2000 A', 'A twentieth of the wire\'s resistance; 2000 A at most'),
 'tooltip.trtr.knife_switch': ('空手右键开合', 'Right-click to open or close'),
 'tooltip.trtr.fuse_box': ('超过熔丝的额定电流就断。装 60 A 的护得住导线；蹲下空手换一种熔丝，总路上的要比支路的大一倍半以上。顶上有一对触点，断了就合上', 'Blows above the rating of its link. One of 60 A saves the wire; sneak-use with an empty hand fits another, and the one on the main must be more than half as large again as those on the branches. A contact on top closes when it has blown'),
 'tooltip.trtr.ammeter': ('串在线路上，右键读电流；带在身上，电机和导线的状态里也读得到', 'Put it in the line and use it to read the current; carried, it reads wires and machines as you look at them'),
 'tooltip.trtr.voltmeter': ('接在线上，右键读电压；带在身上，电机和导线的状态里也读得到', 'Join it to the line and use it to read the voltage; carried, it reads wires and machines as you look at them'),
 'tooltip.trtr.voltaic_pile': ('加锌片；10 W，很快极化', 'Feed it zinc; 10 W, polarises quickly'),
 'tooltip.trtr.daniell_cell': ('加锌和硫酸铜溶液；30 W，稳定', 'Feed it zinc and copper sulfate solution; a steady 30 W'),
 'tooltip.trtr.lead_acid_battery': ('灌硫酸后可充放，200 kJ，往返 75%。拆下来电和酸都还在；酸的比重说得出还剩多少：1.28 是满的，1.10 是空的', 'Fill with sulfuric acid; 200 kJ, 75% round trip. Lifted, it keeps its charge and its acid; the acid tells how much is left: 1.28 when full, 1.10 when flat'),
 'tooltip.trtr.dynamo': ('接在轴上；电解铜绕的 85% 变成电，坩埚铜绕的只有三分之一', 'On a shaft: wound with refined copper it turns 85% into electricity, with crucible copper only a third'),
 'tooltip.trtr.electric_motor': ('电解铜绕的 85% 变成轴功率，最多 10 kW；坩埚铜绕的只有三分之一', 'Wound with refined copper it turns 85% into shaft power, 10 kW at most; with crucible copper only a third'),
 'tooltip.trtr.silicon_steel': ('硅钢片：做电机铁芯，铁损是熟铁的 %s%%', 'Silicon steel: a machine core of it loses %s%% of what iron loses'),
 'tooltip.trtr.water_turbine': ('正上方接水柱，底下或旁边放尾水；出力 = 流量 × 落差。给红石信号或蹲下右键，它就倒过来当水泵', 'A column of water above, a way out below or beside: power is flow times head. On a redstone signal, or sneak-used, it runs backwards as a pump'),
 'tooltip.trtr.copper_refining_cell': ('架在硫酸铜加硫酸的容器上；挂粗铜阳极；18 块吃满母线',
                                       'Over a vessel of copper sulfate and sulfuric acid; hang crude copper; 18 fill the bus'),
 'tooltip.trtr.zinc_electrowinning_cell': ('架在硫酸锌溶液上；溶液要除净铜铁；31 槽吃满母线',
                                           'Over zinc sulfate solution, free of copper and iron; 31 fill the bus'),
 'tooltip.trtr.water_electrolyser': ('架在碱液上；左出氢、右出氧，别混；55 槽吃满母线',
                                     'Over lye: hydrogen to the left, oxygen to the right, never together; 55 fill the bus'),
 'tooltip.trtr.diaphragm_cell': ('架在盐水上；烧碱、氯气、氢气；碱液含盐；31 槽吃满母线',
                                 'Over brine: caustic, chlorine and hydrogen; the liquor keeps its salt; 31 fill the bus'),
 'tooltip.trtr.mercury_cell': ('架在盐水上，加汞；出纯烧碱，汞慢慢流进附近的水；26 槽吃满母线',
                               'Over brine, charged with mercury: pure caustic, and the mercury slowly goes into the water around; 26 fill the bus'),
 'tooltip.trtr.downs_cell': ('投食盐和氯化钙；870 K；15 槽吃满母线', 'Charge salt and calcium chloride; 870 K; 15 fill the bus'),
 'tooltip.trtr.magnesium_cell': ('投氯化镁；1000 K；18 槽吃满母线', 'Charge magnesium chloride; 1000 K; 18 fill the bus'),
 'tooltip.trtr.hall_heroult_cell': ('投冰晶石、氧化铝，挂碳阳极；1230 K；26 槽吃满母线',
                                    'Charge cryolite and alumina, hang a carbon anode; 1230 K; 26 fill the bus'),
 'tooltip.trtr.plating_bath': ('架在镀液上，挂工件；铜、镍、银、金、锌', 'Over a plating solution, with a workpiece: copper, nickel, silver, gold, zinc'),
 'tooltip.trtr.resistance_furnace': ('设多少度就是多少度，最高 1500 K；潜行右键调温。装石墨电极当发热棒，一根多吃 24 kW，热得快', 'Holds the temperature it is set to, up to 1500 K; sneak-click to set. Graphite electrodes go in as heating rods: 24 kW more each, and it heats that much faster'),
 'tooltip.trtr.arc_furnace': ('要石墨电极，一根一个弧，吃 60 kW，至多三根；1500～3300 K，烧过头金属会沸腾；下面放钢包接金属', 'Needs graphite electrodes: one arc of 60 kW each, up to three; 1500-3300 K, too hot and the metal boils off; a ladle underneath takes the metal'),
 'tooltip.trtr.telegraph': ('同一线路上的电报机互相收到电键信号，不论多远', 'Telegraphs on one line hear each other\'s key, however far'),
 'tooltip.trtr.incandescent_lamp': ('60 W；电不够就变暗', '60 W; dims when the grid is short'),
 'tooltip.trtr.air_filled_lamp': ('先过真空泵再通电，不然碳丝马上烧断', 'Exhaust it on the vacuum pump first, or the carbon burns through at once'),
 'tooltip.trtr.mercury_vacuum_pump': ('接轴，60 W；放进没抽气的碳丝灯，空手取', 'On a shaft, 60 W; put in unexhausted lamps, take them out bare-handed'),
 'tooltip.trtr.filament_pack': ('入窑烧到 1000 K', 'Fire in a kiln at 1000 K'),
 'tooltip.trtr.arc_lamp': ('500 W；电压不到一半起不了弧', '500 W; will not strike below half voltage'),
 'tooltip.trtr.draw_plate': ('金属 + 拉丝板 + 瓷瓶 → 8 段导线；三块金属 + 瓷瓶 → 2 段母线',
                             'Metal, draw plate and insulator make 8 wires; three metal and an insulator make 2 busbars'),
 'tooltip.trtr.fuse_link': ('换熔断器里烧断的熔丝', 'Replaces a blown fuse'),
 'tooltip.trtr.green_electrode': ('在电阻炉里 2800 K 保持一分钟成石墨电极', 'A minute at 2800 K in the resistance furnace makes graphite'),
 'tooltip.trtr.graphite_electrode': ('电弧炉和电解槽用；也能立在电阻炉里当发热棒', 'For the arc furnace and the cells; also a heating rod in the resistance furnace'),
 'item.trtr.ferroalloy.cr': ('铬铁', 'Ferrochrome'), 'item.trtr.ferroalloy.mn': ('锰铁', 'Ferromanganese'),
 'item.trtr.ferroalloy.si': ('硅铁', 'Ferrosilicon'), 'item.trtr.ferroalloy.ni': ('镍铁', 'Ferronickel'),
 'item.trtr.ferroalloy.w': ('钨铁', 'Ferrotungsten'), 'item.trtr.ferroalloy.v': ('钒铁', 'Ferrovanadium'),
 'item.trtr.ferroalloy.ti': ('钛铁', 'Ferrotitanium'),
 'tooltip.trtr.metal_button': ('铁合金、钨投进钢包炼合金钢；铂的编铂网', 'Ferroalloys and tungsten go into the ladle for alloy steel; platinum is woven into gauze'),
 'tooltip.trtr.anode_slime': ('电阻炉 1300 K 以上处理：银、金，偶尔有铂', 'Treat above 1300 K in the resistance furnace: silver, gold, now and then platinum'),
}
SUBSTANCES = {
 'zinc': ('锌', 'Zinc'), 'silver': ('银', 'Silver'), 'gold': ('金', 'Gold'), 'platinum': ('铂', 'Platinum'),
 'nickel': ('镍', 'Nickel'), 'mercury': ('汞', 'Mercury'), 'aluminum': ('铝', 'Aluminium'),
 'magnesium': ('镁', 'Magnesium'), 'sodium': ('钠', 'Sodium'), 'chromium': ('铬', 'Chromium'),
 'manganese': ('锰', 'Manganese'), 'phosphorus': ('磷', 'Phosphorus'), 'graphite': ('石墨', 'Graphite'),
 'alumina': ('氧化铝', 'Alumina'), 'cryolite': ('冰晶石', 'Cryolite'), 'lead_dioxide': ('二氧化铅', 'Lead dioxide'),
 'pyrolusite': ('软锰矿', 'Pyrolusite'), 'chromite': ('铬铁矿', 'Chromite'),
 'tricalcium_phosphate': ('磷灰石', 'Apatite'), 'zinc_sulfate': ('硫酸锌', 'Zinc sulfate'),
 'nickel_sulfate': ('硫酸镍', 'Nickel sulfate'), 'silver_nitrate': ('硝酸银', 'Silver nitrate'),
 'chloroauric_acid': ('氯金酸', 'Chloroauric acid'),
 'glucose': ('葡萄糖', 'Glucose'), 'gluconic_acid': ('葡萄糖酸', 'Gluconic acid'),
}
# Shared files: keep their line endings and every key another module already wrote.
for index, locale in enumerate(['zh_cn', 'en_us']):
    target = ROOT / f'assets/trtr/lang/{locale}.json'
    raw = target.read_bytes() if target.exists() else b'{}'
    content = json.loads(raw.decode('utf-8'))
    content.update({key: values[index] for key, values in t.items()})
    for name, values in SUBSTANCES.items():
        content.setdefault('substance.trtr.' + name, values[index])
    text = json.dumps(content, ensure_ascii=False, indent=2) + '\n'
    newline = b'\r\n' if b'\r\n' in raw else b'\n'
    target.write_bytes(text.encode('utf-8').replace(b'\n', newline))
# ---- running: armature, commutator and runner blur while the machine turns.
from trtr_gen import running_states  # noqa: E402

for name, moving in {'dynamo': ['dynamo_armature', 'dynamo_armature_end', 'dynamo_armature_top', 'dynamo_commutator', 'dynamo_commutator_end',
                                'dynamo_commutator_top'],
                     'electric_motor': ['electric_motor_hub', 'electric_motor_rim', 'electric_motor_end'],
                     'water_turbine': ['water_turbine_hub'], 'mercury_vacuum_pump': ['mercury_vacuum_pump_fall']}.items():
    running_states(name, moving)

# ---- coloured by composition: one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['anode_slime']:
    tinted_item_model(name)

print('Electric data generated.')

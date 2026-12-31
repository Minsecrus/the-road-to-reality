"""Late-chemistry gap fillers (com.trtr.latechem): docs/014 M4e, docs/016."""
from model_kit.fire import Model, Solid, facing_states, masonry
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write


# ---- Deacon reactor: an iron retort tube bedded in firebrick; hydrogen chloride and air over cupric chloride.
# The tube lies across the block, a pipe flange at either end and the chlorine outlet on top; in front the charge
# door on its neck (folded back while the bed is empty), under it the fire hole. The outline in
# com.trtr.latechem.DeaconReactorBlock follows this shape.

def deacon_reactor(charged, hot):
    looks = masonry('deacon_reactor_front', 'deacon_reactor_side', 'deacon_reactor_top', 'fire/firebrick_hot' if hot else 'fire/firebrick_soot',
                    floor='fire/embers' if hot else None)
    looks['dark'], looks['flames'] = {'in': 'trim:black'}, {'in': 'fire/flames', 'glow': True}
    setting = Solid(**looks).fill(1, 0, 3, 15, 8, 15, 'wall').fill(0, 0, 2, 16, 2, 16, 'wall')
    setting.carve(5, 0, 2, 11, 3, 7).line(5, 0, 2, 11, 3, 7, 'lining').fill(5, 0, 7, 11, 3, 8, 'flames' if hot else 'dark')
    tube = 'deacon_retort_hot' if hot else 'deacon_retort'
    model = Model('deacon_reactor_side').add(setting)
    model.cyl('x', 8, 8, 5, 0.75, 15.25, tube)
    for x in (3, 12):  # straps that hold it down
        model.cyl('x', 8, 8, 5.35, x, x + 1, 'fire/wrought_iron')
    model.cyl('x', 8, 8, 4, 0, 1, 'fire/wrought_iron', cap='deacon_flange', ends='a', fit=True)
    model.cyl('x', 8, 8, 4, 15, 16, 'fire/wrought_iron', cap='deacon_flange', ends='b', fit=True)
    model.cyl('y', 8, 8, 2.25, 12, 15, 'fire/cast_iron', ends='')
    model.cyl('y', 8, 8, 4, 15, 16, 'fire/wrought_iron', cap='deacon_flange', fit=True)
    if charged:
        model.cyl('z', 8, 8, 3, 1.25, 5, 'fire/cast_iron', ends='')
        return model.cyl('z', 8, 8, 3.5, 0.5, 1.25, 'fire/wrought_iron', cap='deacon_door_charged', fit=True)
    model.tube('z', 8, 8, 3, 0.75, 1.25, 5, 'fire/cast_iron', inner='trim:black', rim='fire/steel', ends='a')
    model.cyl('z', 8, 8, 2.4, 2.75, 3.25, 'trim:black', ends='a')
    model.box(10.5, 7, 1.5, 11.5, 9, 2.25, 'trim:wrought')
    return model.cyl('z', 13.2, 8, 2.75, 1.5, 2.25, 'fire/wrought_iron', cap='deacon_door', fit=True)


states = {}
for charged in (False, True):
    for hot in (False, True):
        name = 'deacon_reactor' + '_charged' * charged + '_hot' * hot
        deacon_reactor(charged, hot).write(name)
        states[f'fitted={str(charged).lower()},hot={str(hot).lower()}'] = name
facing_states('deacon_reactor', states)
block_item_model('deacon_reactor', 'deacon_reactor_charged')
tag('block', 'mineable/pickaxe', ['trtr:deacon_reactor'], 'minecraft')
drops_self('deacon_reactor')
shaped('deacon_reactor', ['RRR', 'RGR', 'RIR'], {'R': 'refractory_brick', 'G': 'gas_pipe', 'I': 'minecraft:iron_ingot'})
unlock('deacon_reactor', 'gas_pipe')

# ---- Air liquefier: compression and throttling; oxygen out the front, nitrogen out the back (docs/014 M4e)
# The cold box on its skid: a gas flange in front and behind, shaft couplings on both sides, finned coils at the corners
# feeding the expansion valve on top; the gauge marks the front, where the oxygen leaves. The outline is LateChemModule.LIQUEFIER_SHAPE.

def air_liquefier(running):
    shell, fin, pipe = ('air_liquefier_side_running', 'air_liquefier_rime', 'air_liquefier_rime') if running else ('air_liquefier_side', 'fire/steel', 'fire/copper')
    outlet = 'air_liquefier_front' + '_running' * running
    model = Model('air_liquefier_side', render='cutout' if running else None)
    model.box(1, 0, 1, 15, 1.5, 15, 'fire/cast_iron').box(3.5, 1.5, 3.5, 12.5, 13, 12.5, shell, u='air_liquefier_top')
    for lo, neck in ((0, (1, 3.5)), (15, (12.5, 15))):
        model.cyl('z', 8, 8, 2.25, *neck, 'fire/steel', ends='').cyl('z', 8, 8, 4, lo, lo + 1, 'fire/steel', cap=outlet, fit=True)
        model.cyl('x', 8, 8, 1.75, *neck, 'fire/steel_bright', ends='')
        model.cyl('x', 8, 8, 3.5, lo, lo + 1, 'fire/cast_iron', cap='look/spin/fire/steel_disc' if running else 'fire/steel_disc', fit=True)
    for x in (2, 14):
        for z in (2, 14):
            model.box(x - 0.6, 1.5, z - 0.6, x + 0.6, 13.5, z + 0.6, pipe)
            for y in (2.5, 4.5, 6.5, 8.5, 10.5, 12):
                model.box(x - 1.4, y, z - 1.4, x + 1.4, y + 0.5, z + 1.4, fin)
        model.box(x - 0.6, 13.5, 1.4, x + 0.6, 14.7, 14.6, pipe)
    model.box(2.6, 13.6, 7.5, 13.4, 14.6, 8.5, pipe)
    model.cyl('y', 8, 8, 2.25, 13, 15, 'fire/steel', ends='b').box(7.5, 15, 7.5, 8.5, 15.5, 8.5, 'trim:brass').cyl('y', 8, 8, 1.75, 15.5, 16, 'trim:brass')
    model.box(6.75, 12.4, 2.6, 9.25, 14.9, 3.4, 'trim:brass', n='fit:gauge').box(7.5, 12.4, 3.4, 8.5, 13.4, 5.9, 'trim:brass')
    if running:  # icicles under the outlets and the coils
        frost = 'ice_box_frost'
        for z in (0.5, 15.5):
            model.box(5, 1.5, z, 11, 4.3, z, frost, only='ns', n=(frost, [5, 0, 11, 3]), s=(frost, [4, 0, 10, 3]))
        for x in (0.55, 15.45):
            model.box(x, 9, 0.6, x, 12, 15.4, frost, only='ew', e=(frost, [0, 0, 15, 3]), w=(frost, [1, 0, 16, 3]))
    return model


for running in (False, True):
    air_liquefier(running).write('air_liquefier' + '_running' * running)
facing_states('air_liquefier', {'running=false': 'air_liquefier', 'running=true': 'air_liquefier_running'})
block_item_model('air_liquefier')
tag('block', 'mineable/pickaxe', ['trtr:air_liquefier'], 'minecraft')
drops_self('air_liquefier')
shaped('air_liquefier', ['PXP', 'CGC', 'PBP'], {'P': 'iron_plate', 'X': 'gas_compressor', 'C': 'minecraft:copper_ingot', 'G': 'gas_pipe', 'B': 'bearing'})
unlock('air_liquefier', 'bearing')

# Platinum buttons, a tenth of a mole in all, drawn through the draw plate into the contact process's platinum net.
write('data/trtr/recipe/platinum_net_from_buttons.json', {'type': 'trtr:platinum_net_drawing', 'category': 'misc'})

lang({
    'substance.trtr.barium_sulfide': ('硫化钡', 'Barium Sulfide'),
    'substance.trtr.barium_carbonate': ('碳酸钡', 'Barium Carbonate'),
    'substance.trtr.barium_oxide': ('氧化钡', 'Barium Oxide'),
    'substance.trtr.barium_peroxide': ('过氧化钡', 'Barium Peroxide'),
    'substance.trtr.hydrogen_peroxide': ('过氧化氢', 'Hydrogen Peroxide'),
    'substance.trtr.silicon_carbide': ('碳化硅', 'Silicon Carbide'),
    'reaction.trtr.barite_reduction': ('重晶石被炭还原成硫化钡', 'Barite reduced by carbon to barium sulfide'),
    'reaction.trtr.barium_carbonate_metathesis': ('硫化钡液加纯碱沉出碳酸钡', 'Soda drops barium carbonate from the sulfide liquor'),
    'reaction.trtr.witherite_calcination': ('碳酸钡烧成氧化钡', 'Barium carbonate burned to the oxide'),
    'reaction.trtr.brin_process': ('氧化钡吸氧成过氧化钡', 'Barium oxide takes up oxygen to the peroxide'),
    'reaction.trtr.barium_peroxide_acid': ('过氧化钡遇稀硫酸放出过氧化氢', 'Barium peroxide and dilute vitriol give hydrogen peroxide'),
    'reaction.trtr.carborundum': ('砂和焦炭烧成了碳化硅', 'Sand and coke fused to carborundum'),
    'block.trtr.air_liquefier': ('液态空气分馏机', 'Air Liquefier'),
    'tooltip.trtr.air_liquefier': ('接轴（15 kW）：氧从正面、氮从背面沿气管走', 'Drive it by shaft (15 kW): oxygen leaves the front, nitrogen the back, down gas pipes'),
    'message.trtr.air_liquefier': ('已分出氧 %s mol · 氮 %s mol', 'Oxygen made %s mol · nitrogen %s mol'),
})



lang({
    'substance.trtr.chloroplatinic_acid': ('氯铂酸', 'Chloroplatinic Acid'),
    'substance.trtr.ammonium_chloroplatinate': ('氯铂酸铵', 'Ammonium Chloroplatinate'),
    'block.trtr.deacon_reactor': ('迪肯炉', 'Deacon Reactor'),
    'tooltip.trtr.deacon_reactor': ('下面架篝火（650～750 K），装氯化铜；氯化氢从气管进来，出氯气——总有三成氯化氢没反应，过水洗塔收回',
                                    'Set it over a campfire (650-750 K) and charge cupric chloride; hydrogen chloride comes in by gas pipe and '
                                    'chlorine leaves - about a third of the acid gas passes unreacted, wash it out in a water tower'),
    'message.trtr.deacon_reactor.status': ('%s K · 氯化铜 %s mol · HCl %s mol · %s', '%s K · cupric chloride %s mol · HCl %s mol · %s'),
    'message.trtr.deacon_reactor.in_window': ('在温度窗口里', 'in the window'),
    'message.trtr.deacon_reactor.too_cold': ('不到 650 K，催化剂不起作用', 'below 650 K the catalyst does nothing'),
    'message.trtr.deacon_reactor.too_hot': ('超过 750 K，氯化铜在挥发', 'above 750 K the cupric chloride is boiling off'),
    'message.trtr.hydrogen_explosion': ('屋里的氢气炸了', 'The hydrogen in the room has exploded'),
    'message.trtr.gas_nitrogen_dioxide': ('棕色的烟，呛了一下', 'Brown fumes; a moment of choking'),
    'message.trtr.lung_oedema': ('胸口发紧，喘不上气——是几个小时前吸进去的棕烟', 'Tight chest, short of breath - the brown fumes of hours ago'),
})

# ---- Hazards (com.trtr.latechem.HazardEvents)

# A jar of plant oil, the only place where sodium is safe from the rain.
shapeless('oil_jar', ['jar', 'plant_oil'])
unlock('oil_jar', 'plant_oil')
item_model('oil_jar')

lang({
    'item.trtr.oil_jar': ('油罐', 'Oil Jar'),
    'tooltip.trtr.oil_jar': ('装钠用。拿在手里右键收进身上的钠，潜行右键取出；油里的钠不怕水',
                             'For sodium. Use to pack the sodium you carry, sneak-use to take it out; under oil it is safe from water'),
    'message.trtr.oil_jar_packed': ('收进了 %s 件钠', 'Packed %s pieces of sodium'),
    'message.trtr.oil_jar_nothing': ('身上没有散放的钠，或者罐子满了', 'No loose sodium on you, or the jar is full'),
    'message.trtr.sodium_fizzing': ('身上的钠嘶嘶冒泡：离开水，或者收进油罐', 'The sodium you carry is fizzing: get dry, or pack it in an oil jar'),
    'message.trtr.hydrogen_halo': ('火苗外罩着一层淡蓝：屋里有氢气', 'A pale blue halo on the flame: there is hydrogen in here'),
    'message.trtr.hydrogen_halo_lamp': ('安全灯里满是淡蓝的火：氢气已到爆炸浓度，别点明火', 'The safety lamp fills with pale blue fire: explosive hydrogen, no open flame here'),
    'message.trtr.hydrogen_held_flame': ('火苗窜起蓝焰，屋里是爆鸣气：收起火，快出去', 'The flame shoots up blue, the air is explosive: put it away and get out'),
    'message.trtr.gas_acid_mist': ('白色的酸雾，刺眼灼喉：离开塔边', 'White acid mist, it burns eyes and throat: get away from the tower'),
    'message.trtr.sodium_flares': ('身上的钠着了', 'The sodium you carry has caught fire'),
})

lang({'message.trtr.bleached': ('漂白了 %s 件', 'Bleached %s')})

print('Late chemistry generated.')

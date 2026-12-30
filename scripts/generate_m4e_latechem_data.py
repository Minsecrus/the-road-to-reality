"""Late-chemistry gap fillers (com.trtr.latechem): docs/014 M4e, docs/016."""
from model_kit.fire import Model, Solid, facing_states, masonry
from trtr_gen import block_item_model, drops_self, lang, shaped, tag, unlock, write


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

# Platinum buttons, a tenth of a mole in all, drawn through the draw plate into the contact process's platinum net.
write('data/trtr/recipe/platinum_net_from_buttons.json', {'type': 'trtr:platinum_net_drawing', 'category': 'misc'})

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

print('Late chemistry generated.')

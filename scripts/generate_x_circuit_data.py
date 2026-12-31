"""Circuits and radio (com.trtr.circuit): parts, boards, the bench, the sets. Recipes, models, loot, tags, prices, progress nodes, translations."""
from model_kit.fire import Model, facing_states
from model_kit.states import apply, write_multipart
from trtr_gen import block_item_model, drops_self, ident, item_model, lang, shaped, shapeless, tag, unlock, write

ITEMS = ['resistor', 'rheostat', 'coil', 'slider_coil', 'paper_capacitor', 'variable_capacitor', 'relay', 'crystal_detector', 'headphones', 'loudspeaker',
         'coherer', 'morse_key', 'carbon_microphone', 'magnet_wire', 'tin_foil', 'copper_foil', 'wooden_circuit_board', 'chassis_circuit_board',
         'copper_clad_board', 'printed_circuit_board', 'circuit_blueprint']
for name in ITEMS:
    item_model(name)

# ---- tags: what a part may be made of
tag('item', 'circuit/magnet_wire', ['trtr:magnet_wire'])
tag('item', 'circuit/covering', ['trtr:thread', 'minecraft:string'])
tag('item', 'circuit/former', ['minecraft:paper', 'trtr:bark'])
tag('item', 'circuit/iron_core', ['trtr:iron_plate', 'trtr:wrought_iron_bar'])
tag('item', 'circuit/foil', ['trtr:tin_foil', 'trtr:copper_foil'])
tag('item', 'circuit/paper', ['minecraft:paper'])
tag('item', 'circuit/plates', ['trtr:brass_ingot', 'minecraft:copper_ingot'])
tag('item', 'circuit/binder', ['minecraft:clay_ball', 'trtr:resin'])
tag('item', 'circuit/contact', ['trtr:brass_fitting'])
# Bakelite when there is any; until then slate, what the switchboards of the day were made of.
tag('item', 'materials/board_base', [{'id': 'trtr:bakelite', 'required': False}, 'trtr:slate'])

# ---- recipes
write('data/trtr/recipe/magnet_wire_winding.json', {'type': 'trtr:magnet_wire_winding', 'category': 'misc'})
shapeless('tin_foil', ['tin_ingot', 'minecraft:paper'], count=8)
shapeless('copper_foil', ['minecraft:copper_ingot', 'minecraft:paper'], count=8)
shaped('crystal_detector', ['WB', 'GB', 'PP'], {'W': 'magnet_wire', 'B': 'brass_fitting', 'G': '#trtr:circuit/crystal', 'P': '#minecraft:planks'})
tag('item', 'circuit/crystal', ['trtr:galena_ore', 'trtr:galena_float'])
shaped('headphones', [' B ', 'WLW', 'I I'], {'B': 'wrought_iron_bar', 'W': 'magnet_wire', 'L': 'hand_lodestone', 'I': 'iron_plate'})
shaped('loudspeaker', ['TTT', 'THT', ' P '], {'T': 'tinplate', 'H': 'headphones', 'P': '#minecraft:planks'})
shapeless('coherer', ['glass_tube', 'silver_button', 'iron_scrap', 'relay', 'dry_cell'])
shaped('morse_key', ['  K', 'BBB', 'PPP'], {'K': 'minecraft:stick', 'B': 'brass_fitting', 'P': '#minecraft:planks'})
shapeless('carbon_microphone', ['iron_plate', '#trtr:materials/carbon_filler', 'brass_fitting', 'cloth'])
shaped('wooden_circuit_board', ['NNN', 'PPP'], {'N': 'iron_nails', 'P': '#minecraft:planks'}, count=2)
shaped('chassis_circuit_board', ['III', 'CBC'], {'I': 'iron_plate', 'C': 'porcelain_insulator', 'B': 'brass_fitting'})
shaped('copper_clad_board', ['C', 'R', 'B'], {'C': 'copper_foil', 'R': 'resin', 'B': '#trtr:materials/board_base'}, count=2)
shaped('electrician_bench', ['SWB', 'PPP', 'P P'], {'S': 'solder', 'W': 'overhead_wire', 'B': 'brass_fitting', 'P': '#minecraft:planks'})
shaped('crystal_receiver', ['BCB', 'PPP'], {'B': 'brass_fitting', 'C': 'porcelain_insulator', 'P': '#minecraft:planks'})
shaped('radio_receiver', ['PCP', 'PBP', 'PPP'], {'C': 'porcelain_insulator', 'B': 'brass_fitting', 'P': '#minecraft:planks'})
shaped('spark_transmitter', ['BCB', 'WIW', 'PPP'], {'B': 'brass_fitting', 'C': 'porcelain_insulator', 'W': 'magnet_wire', 'I': 'wrought_iron_bar', 'P': '#minecraft:planks'})
shaped('radio_transmitter', ['ICI', 'BAB', 'IFI'], {'I': 'iron_plate', 'C': 'porcelain_insulator', 'B': 'brass_fitting', 'A': 'ammeter', 'F': 'machine_frame'})
shaped('control_cabinet', ['IRI', 'WBW', 'IFI'], {'I': 'iron_plate', 'R': 'relay', 'W': 'overhead_wire', 'B': 'brass_fitting', 'F': 'machine_frame'})
shaped('oscilloscope', ['ITI', 'WRW', 'IFI'], {'I': 'iron_plate', 'T': 'cathode_ray_tube', 'W': 'magnet_wire', 'R': 'rectifier_valve', 'F': 'machine_frame'})
shapeless('aerial_wire', ['overhead_wire', 'porcelain_insulator'], count=8)
for recipe, ingredient in {
        'magnet_wire_winding': 'overhead_wire', 'tin_foil': 'tin_ingot', 'copper_foil': 'magnet_wire', 'crystal_detector': 'magnet_wire', 'headphones': 'magnet_wire',
        'loudspeaker': 'headphones', 'coherer': 'relay', 'morse_key': 'magnet_wire', 'carbon_microphone': 'headphones', 'wooden_circuit_board': 'magnet_wire',
        'chassis_circuit_board': 'wooden_circuit_board', 'copper_clad_board': 'copper_foil', 'electrician_bench': 'overhead_wire', 'crystal_receiver': 'crystal_detector',
        'radio_receiver': 'crystal_receiver', 'spark_transmitter': 'magnet_wire', 'radio_transmitter': 'radio_receiver', 'control_cabinet': 'relay',
        'oscilloscope': 'radio_receiver', 'aerial_wire': 'magnet_wire'}.items():
    unlock(recipe, ingredient)

# ---- prices of what no crafting recipe makes
write('data/trtr/trtr/economy/circuit.json', {'routes': [
    {'id': name, 'output': f'trtr:{name}', 'count': count, 'inputs': {ident(key): value for key, value in inputs.items()}, 'hours': hours, 'min_level': level}
    for name, count, inputs, hours, level in [
        ('magnet_wire', 4, {'overhead_wire': 1, 'thread': 1}, 0.1, 7),
        ('resistor', 4, {'minecraft:charcoal': 1, 'minecraft:clay_ball': 1}, 0.1, 7),
        ('rheostat', 1, {'minecraft:charcoal': 1, 'minecraft:clay_ball': 1, 'brass_fitting': 1}, 0.2, 7),
        ('coil', 1, {'magnet_wire': 1, 'minecraft:paper': 1}, 0.1, 7),
        ('slider_coil', 1, {'magnet_wire': 1, 'minecraft:paper': 1, 'brass_fitting': 1}, 0.2, 7),
        ('paper_capacitor', 1, {'tin_foil': 1, 'minecraft:paper': 1}, 0.1, 7),
        ('variable_capacitor', 1, {'brass_ingot': 1, 'brass_fitting': 1}, 0.4, 7),
        ('relay', 1, {'magnet_wire': 3, 'iron_plate': 1, 'brass_fitting': 1}, 0.3, 7),
        ('coherer', 1, {'relay': 1, 'glass_tube': 1, 'dry_cell': 1}, 0.5, 7),
        ('printed_circuit_board', 1, {'copper_clad_board': 1}, 0.1, 8),
        ('circuit_blueprint', 1, {'minecraft:paper': 1}, 0.5, 7),
    ]]})

# ---- progress nodes: a page of their own
PAGE = 'radio'


def node(name, icon, parent, background=None):
    display = {'icon': {'id': ident(icon)}, 'title': {'translate': f'advancement.trtr.{PAGE}.{name}'}, 'description': {'translate': f'advancement.trtr.{PAGE}.{name}.desc'},
               'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False}
    if background:
        display['background'] = f'minecraft:textures/block/{background}.png'
    value = {'display': display, 'criteria': {'milestone': {'trigger': 'trtr:milestone', 'conditions': {'id': f'{PAGE}/{name}'}}}, 'requirements': [['milestone']]}
    write(f'data/trtr/advancement/trtr/{PAGE}/{name}.json', {'parent': f'trtr:trtr/{PAGE}/{parent}', **value} if parent else value)


NODES = [('root', 'headphones', None, '电波与电路', 'Waves and Circuits', '几只元件接成一圈，就有了自己的脾气。', 'A few parts joined in a ring have a temper of their own.'),
         ('first_words', 'spark_transmitter', 'root', '没有线的电报', 'Telegraph without Wires', '打一个火花，远处的人听见一声嗒。', 'Strike a spark, and someone far off hears a tick.'),
         ('no_battery', 'crystal_detector', 'first_words', '不要电的耳朵', 'An Ear without a Battery', '推动耳机的那点力气，是从发射台一路飞过来的。', 'What moves the headphones has flown all the way from the sender.'),
         ('two_at_once', 'loudspeaker', 'first_words', '都在说话', 'Everyone Talking', '两个台挤在一个频率上，谁也听不清。', 'Two stations on one frequency, and neither can be read.'),
         ('amplifier', 'radio_receiver', 'no_battery', '小的管住大的', 'The Small Governs the Great', '栅极上一点点电压，拨动屏极里的一大股电流。', 'A whisper of a voltage on the grid moves a stream of current in the plate.'),
         ('howl', 'rheostat', 'amplifier', '喂得太饱', 'Fed Too Well', '把放大了的再送回去一点，更响；送多了，它自己唱起来。', 'Feed back a little of what was amplified and it is louder; too much, and it sings by itself.'),
         ('memory', 'relay', 'root', '它记得', 'It Remembers', '信号早没了，触点还吸着。', 'The signal is long gone, the contact still holds.'),
         ('printed_circuit', 'printed_circuit_board', 'memory', '印出来的线', 'Wires in Print', '一张图描一百遍，蚀出来的一百块一模一样。', 'Trace one drawing a hundred times, and a hundred boards come out of the bath alike.')]
for name, icon, parent, *_ in NODES:
    node(name, icon, parent, 'waxed_cut_copper' if parent is None else None)

# ---- models. All face north (z = 0).
BRASS, STEEL, EBONITE, WOOD, WIRE = 'trim:brass', 'trim:steel', 'circuit/ebonite', 'circuit/walnut', 'circuit/winding'
WHOLE = [0, 0, 16, 16]


def valve(model, x, z, y, on, height=4.0, r=1.2):
    """A glass bulb on a brass-ringed base, standing at (x, z) with its foot at y."""
    tex = 'circuit/valve_on' if on else 'circuit/valve'
    faces = {side: (tex, [k * 4, 0, k * 4 + 4, 16]) for k, side in enumerate('nesw')}
    model.box(x - r, y, z - r, x + r, y + height, z + r, tex, hide='d', glow=on, u=('trim:glass',), **faces)


def write_pair(name, build):
    for on in (False, True):
        build(on).write(name + ('_running' if on else ''))
    facing_states(name, {'running=false': name, 'running=true': f'{name}_running'})
    block_item_model(name)


def bench():
    model = Model('circuit/bench_top')
    model.box(0, 11, 0, 16, 12.5, 16, 'circuit/bench_top')
    model.box(1, 1, 1, 7, 11, 15, 'circuit/bench_drawer', hide='u', n=('circuit/bench_drawer', [0, 0, 16, 16]))
    for z in (1, 13):
        model.box(13, 0, z, 15, 11, z + 2, 'circuit/bench_drawer', hide='u')
    model.box(1, 0, 1.5, 7, 1, 14.5, 'circuit/bench_drawer')
    model.box(7, 4, 2, 13, 5, 14, 'circuit/bench_top', hide='ew')
    # on it: a board being laid out, a spool, the soldering iron on its rest, a shelf at the back
    model.box(3, 12.5, 3, 10, 13, 8, WOOD, hide='d')
    for x, z in ((4, 4), (6, 4), (8, 4), (4, 6.5), (6, 6.5), (8, 6.5)):
        model.box(x, 13, z, x + 0.6, 13.3, z + 0.6, BRASS, hide='d')
    model.cyl('x', 13.6, 5.2, 0.7, 5, 8, WIRE, cap='trim:oak')
    model.cyl('y', 12.5, 4.5, 1.3, 12.5, 14, WIRE, cap='trim:oak', ends='b')
    model.box(11.5, 12.5, 8, 12.5, 13.3, 9, STEEL, hide='d').box(11.7, 13.3, 6.5, 12.3, 13.9, 12, 'trim:copper').box(11.4, 13, 11, 12.6, 14, 14, 'trim:dark_oak')
    model.box(1, 12.5, 14, 11, 14, 15.5, 'circuit/bench_drawer', hide='d')
    return model


bench().write('electrician_bench')
facing_states('electrician_bench', {'': 'electrician_bench'})
block_item_model('electrician_bench')


def crystal_receiver(on):
    model = Model('circuit/walnut')
    model.box(1, 0, 2, 15, 1.75, 14, WOOD, u='circuit/crystal_top')
    # the tuning coil lies along the back, the condenser and the detector stand in front
    model.cyl('x', 5, 10.5, 2.75, 3, 11, WIRE, cap='trim:oak')
    for x in (2.25, 11):
        model.box(x, 1.75, 8, x + 0.75, 7.75, 13, 'trim:dark_oak', hide='d')
    model.cyl('y', 4, 4.75, 1.4, 1.75, 2.75, 'trim:black', ends='b').box(3.75, 2.75, 3.5, 4.25, 3.25, 5.25, 'trim:enamel', hide='d')
    model.cyl('y', 8.5, 4.75, 1.1, 1.75, 3.5, BRASS, ends='b').box(7.9, 3.5, 4.2, 9.1, 4.6, 5.4, 'trim:lead', hide='d')
    model.box(11.25, 1.75, 4.25, 12.25, 6.5, 5.25, BRASS, hide='d').box(9, 6, 4.5, 11.25, 6.4, 4.9, BRASS, hide='e').box(8.6, 4.6, 4.5, 9, 6.4, 4.9, 'trim:copper', hide='d')
    model.box(12.25, 5.5, 4.1, 13.5, 6.7, 5.4, 'trim:black', hide='w')
    for x in (12.5, 13.75):
        model.cyl('y', x, 11.5, 0.6, 1.75, 3.25, BRASS, ends='b')
    model.cyl('y', 13, 8.5, 0.8, 1.75, 9, 'trim:enamel', cap=BRASS, ends='b')
    return model


write_pair('crystal_receiver', crystal_receiver)


def radio_receiver(on):
    model = Model('circuit/walnut')
    front = 'circuit/receiver_front' + '_on' * on
    model.box(1, 0, 3.5, 15, 9.5, 13, WOOD)
    model.box(1.75, 0.75, 3, 14.25, 8.75, 3.5, 'circuit/ebonite', hide='s', n=(front, WHOLE))
    for x, y in ((11.6, 6.4), (4.4, 2.6), (11.6, 2.6)):  # the knobs stand out of the panel
        model.cyl('z', x, y, 0.9, 2.2, 3, 'trim:black', ends='a')
    for x in (4, 8, 12):
        valve(model, x, 9, 9.5, on)
    model.box(2, 9.5, 11.5, 14, 10.25, 12.5, 'trim:dark_oak', hide='d')
    model.cyl('y', 14, 5, 0.6, 9.5, 11, 'trim:enamel', cap=BRASS, ends='b')
    return model


write_pair('radio_receiver', radio_receiver)


def spark_transmitter(on):
    model = Model('circuit/walnut')
    model.box(1, 0, 2, 15, 2, 14, WOOD, u='circuit/crystal_top')
    # the induction coil: ebonite over the secondary, square cheeks, the iron core showing at one end with the hammer before it
    model.cyl('x', 6, 9.5, 3.25, 3.5, 12.5, EBONITE, cap=EBONITE, ends='')
    for x in (2.75, 12.5):
        model.box(x, 2, 5.75, x + 0.75, 10, 13.25, 'trim:dark_oak', hide='d')
    model.cyl('x', 6, 9.5, 0.9, 13.25, 14, STEEL, ends='b')
    model.box(14.3, 2, 9, 14.7, 7, 10, STEEL, hide='d')
    # the gap between two balls on brass posts
    for x in (4.75, 10.5):
        model.box(x, 9.25, 9.1, x + 0.75, 12.6, 9.9, BRASS, hide='d')
    model.box(5.5, 11.6, 9.2, 7.1, 12.2, 9.8, BRASS, hide='w').box(8.9, 11.6, 9.2, 10.5, 12.2, 9.8, BRASS, hide='e')
    model.box(6.4, 11.3, 8.9, 7.5, 12.5, 10.1, BRASS).box(8.5, 11.3, 8.9, 9.6, 12.5, 10.1, BRASS)
    if on:
        model.box(7.5, 11.7, 9.3, 8.5, 12.1, 9.7, 'trim:flame', hide='ew', glow=True).box(7.7, 12.1, 9.4, 8.2, 12.5, 9.6, 'trim:flame', glow=True)
    # the key in front
    model.box(4.5, 2, 2.75, 11.5, 2.5, 5, EBONITE, hide='d').box(6, 2.5 if on else 3, 3.5, 11, 3 if on else 3.5, 4.25, BRASS).cyl('y', 6, 3.9, 0.9, 3 if on else 3.5, 3.75 if on else 4.25, 'trim:black')
    model.box(9.5, 2.5, 3.25, 10.25, 4, 4.5, BRASS, hide='d')
    return model


write_pair('spark_transmitter', spark_transmitter)


def radio_transmitter(on):
    model = Model('circuit/sender_side')
    front = 'circuit/sender_front' + '_on' * on
    model.box(0, 0, 2, 16, 11.5, 15, 'circuit/sender_side', d='fire/boiler_plate', u='fire/boiler_plate')
    model.box(0.75, 0.75, 1.5, 15.25, 10.75, 2, 'circuit/sender_side', hide='s', n=(front, WHOLE))
    model.cyl('z', 12.2, 3.2, 1, 1, 1.5, 'trim:black', ends='a')
    for x in (4, 9):
        valve(model, x, 6, 11.5, on, 4.25, 1.5)
    # the tank coil of bare tube, and the lead-in insulator for the aerial
    model.cyl('x', 13.5, 11.5, 1.7, 2, 10, WIRE, cap='trim:enamel')
    for x in (3, 8):
        model.box(x, 11.5, 11, x + 1, 12, 12, 'trim:enamel', hide='d')
    model.cyl('y', 13, 9, 1.3, 11.5, 13, 'trim:enamel', ends='b').cyl('y', 13, 9, 0.8, 13, 15, 'trim:enamel', ends='').cyl('y', 13, 9, 0.5, 15, 16, BRASS, ends='b')
    return model


write_pair('radio_transmitter', radio_transmitter)


def control_cabinet(on):
    model = Model('circuit/cabinet_side')
    model.box(0, 0, 1, 16, 16, 16, 'circuit/cabinet_side', n='fire/boiler_plate', u='circuit/cabinet_top', d='circuit/cabinet_top')
    model.box(0.75, 0.75, 0.25, 15.25, 15.25, 1, 'circuit/cabinet_side', hide='s', n=('circuit/cabinet_front' + '_on' * on, WHOLE))
    for y in (3, 11.5):
        model.box(0.5, y, 0, 1.25, y + 1.75, 0.75, STEEL)
    return model


write_pair('control_cabinet', control_cabinet)


def oscilloscope(on):
    model = Model('circuit/scope_side')
    model.box(2, 0.75, 1.5, 14, 13, 16, 'circuit/scope_side', u='circuit/cabinet_top', d='circuit/cabinet_top')
    model.box(2, 0.75, 1, 14, 13, 1.5, 'circuit/scope_side', hide='s', n=('circuit/scope_front' + '_on' * on, WHOLE))
    for x in (4.2, 7.4, 10.4):
        model.cyl('z', x, 3, 0.7, 0.3, 1, 'trim:black', ends='a')
    for x in (2.5, 12.5):
        for z in (2, 14):
            model.box(x, 0, z, x + 1, 0.75, z + 1, 'trim:black', hide='u')
    model.box(4, 13, 7, 4.75, 14, 8, STEEL, hide='d').box(11.25, 13, 7, 12, 14, 8, STEEL, hide='d').box(4.75, 13.4, 7, 11.25, 14, 8, 'trim:leather', hide='ew')
    return model


write_pair('oscilloscope', oscilloscope)

# the aerial: a bead of porcelain where wires meet and one arm for each side they go to
core = Model('circuit/aerial_wire')
core.box(7, 7, 7, 9, 9, 9, 'trim:enamel')
core.write('aerial_wire_core')
arm = Model('circuit/aerial_wire')
arm.box(7.6, 7.6, 0, 8.4, 8.4, 7, 'circuit/aerial_wire', hide='s')
arm.write('aerial_wire_arm')
whole = Model('circuit/aerial_wire')
for x0, x1 in ((0, 5.5), (10.5, 16)):
    whole.box(x0, 7.6, 7.6, x1, 8.4, 8.4, 'circuit/aerial_wire')
whole.cyl('x', 8, 8, 1.2, 5.5, 10.5, 'trim:enamel').cyl('x', 8, 8, 1.9, 6.25, 7.25, 'trim:enamel').cyl('x', 8, 8, 1.9, 8.75, 9.75, 'trim:enamel')
whole.write('aerial_wire')
TURNS = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
write_multipart('aerial_wire', [(apply('aerial_wire_core'), None)] + [(apply('aerial_wire_arm', **turn), {side: 'true'}) for side, turn in TURNS.items()])
block_item_model('aerial_wire')

BLOCKS = ['electrician_bench', 'crystal_receiver', 'radio_receiver', 'spark_transmitter', 'radio_transmitter', 'control_cabinet', 'oscilloscope', 'aerial_wire']
for name in BLOCKS:
    drops_self(name)
tag('block', 'mineable/axe', [f'trtr:{name}' for name in ('electrician_bench', 'crystal_receiver', 'radio_receiver', 'spark_transmitter')], 'minecraft')
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in ('radio_transmitter', 'control_cabinet', 'oscilloscope')], 'minecraft')

# ---- translations
T = {f'advancement.trtr.{PAGE}.{name}': (zh, en) for name, _, _, zh, en, _, _ in NODES}
T.update({f'advancement.trtr.{PAGE}.{name}.desc': (zh, en) for name, _, _, _, _, zh, en in NODES})
T.update({
    'item.trtr.resistor': ('炭质电阻', 'Carbon Resistor'), 'item.trtr.rheostat': ('可变电阻', 'Variable Resistor'), 'item.trtr.coil': ('线圈', 'Coil'),
    'item.trtr.slider_coil': ('滑动线圈', 'Slide Coil'), 'item.trtr.paper_capacitor': ('纸质电容', 'Paper Capacitor'), 'item.trtr.variable_capacitor': ('可变电容', 'Variable Capacitor'),
    'item.trtr.relay': ('继电器', 'Relay'), 'item.trtr.crystal_detector': ('矿石检波器', 'Crystal Detector'), 'item.trtr.headphones': ('耳机', 'Headphones'),
    'item.trtr.loudspeaker': ('号筒喇叭', 'Horn Loudspeaker'), 'item.trtr.coherer': ('金属屑检波器', 'Coherer'), 'item.trtr.morse_key': ('电键', 'Morse Key'),
    'item.trtr.carbon_microphone': ('炭粒话筒', 'Carbon Microphone'), 'item.trtr.magnet_wire': ('纱包线', 'Magnet Wire'), 'item.trtr.tin_foil': ('锡箔', 'Tin Foil'),
    'item.trtr.copper_foil': ('铜箔', 'Copper Foil'), 'item.trtr.wooden_circuit_board': ('木底电路板', 'Wooden Circuit Board'),
    'item.trtr.chassis_circuit_board': ('铁底盘', 'Metal Chassis'), 'item.trtr.copper_clad_board': ('覆铜板', 'Copper-Clad Board'),
    'item.trtr.printed_circuit_board': ('印刷电路板', 'Printed Circuit Board'), 'item.trtr.circuit_blueprint': ('电路图', 'Circuit Drawing'),
    'block.trtr.electrician_bench': ("电工台", "Electrician's Bench"), 'block.trtr.crystal_receiver': ('矿石收音机', 'Crystal Receiver'),
    'block.trtr.radio_receiver': ('电子管收音机', 'Valve Receiver'), 'block.trtr.spark_transmitter': ('火花发射机', 'Spark Transmitter'),
    'block.trtr.radio_transmitter': ('电子管发射机', 'Valve Transmitter'), 'block.trtr.control_cabinet': ('控制柜', 'Control Cabinet'),
    'block.trtr.oscilloscope': ('示波器', 'Oscilloscope'), 'block.trtr.aerial_wire': ('天线线', 'Aerial Wire'),
    'tooltip.trtr.resistor': ('在电工台上做，阻值自己定', "Made at the electrician's bench, to the value you set"),
    'tooltip.trtr.rheostat': ('装上板子以后拧旋钮', 'Its knob turns on the board'),
    'tooltip.trtr.coil': ('匝数越多、绕得越粗，电感越大；用电解铜的线电阻小，调谐更尖', 'More turns and a wider former give more inductance; wire of electrolytic copper has less resistance and tunes sharper'),
    'tooltip.trtr.slider_coil': ('滑动触点决定用到多少匝', 'The slider sets how many turns are in use'),
    'tooltip.trtr.paper_capacitor': ('箔片越大容量越大，纸越厚越耐压', 'Bigger foils hold more, thicker paper stands more volts'),
    'tooltip.trtr.variable_capacitor': ('片数越多容量越大，拧旋钮来调', 'More plates hold more; turn the knob to set it'),
    'tooltip.trtr.relay': ('电流够大就吸合；也能装在收音机的输出上', 'Pulls in when the current is enough; also fits the output of a receiver'),
    'tooltip.trtr.crystal_detector': ('电流只肯朝一边走。触丝要点在灵敏的地方：装好以后慢慢拧，听哪里最响', 'Lets current through one way. The wire must touch a sensitive spot: turn it slowly once fitted, and listen for the loudest'),
    'tooltip.trtr.crystal_detector.stone': ('第 %s 号矿石', 'Crystal no. %s'),
    'tooltip.trtr.headphones': ('右键装在收音机上；凑到三格以内才听得见', 'Use on a receiver; heard within three blocks'),
    'tooltip.trtr.loudspeaker': ('右键装在收音机上；要电子管放大过才推得动，十六格内都听得见', 'Use on a receiver; needs a signal amplified by valves, and is heard for sixteen blocks'),
    'tooltip.trtr.coherer': ('右键装在收音机上：来波够强就吸合，发红石信号，还把电报印在纸带上。里面自带电池', 'Use on a receiver: a strong enough wave closes it, giving a redstone signal and printing Morse on a tape. It has its own cell'),
    'tooltip.trtr.morse_key': ('右键装在发射机上，拍电报用', 'Use on a transmitter, to send Morse'),
    'tooltip.trtr.carbon_microphone': ('右键装在电子管发射机上，说话用', 'Use on a valve transmitter, to speak'),
    'tooltip.trtr.magnet_wire': ('一卷 30 米，绕线圈用', 'A spool of 30 m, for winding coils'),
    'tooltip.trtr.tin_foil': ('做电容用', 'For capacitors'), 'tooltip.trtr.copper_foil': ('做覆铜板或电容用', 'For copper-clad board or capacitors'),
    'tooltip.trtr.wooden_circuit_board': ('放在电工台上装元件；九乘六个接线柱，装十二个元件', "Lay parts out on it at the electrician's bench; nine by six screws, twelve parts"),
    'tooltip.trtr.chassis_circuit_board': ('放在电工台上装元件；十三乘八，装二十四个', "For the electrician's bench; thirteen by eight, twenty-four parts"),
    'tooltip.trtr.copper_clad_board': ('在电工台上画线或照图描线，再拿着右键一缸三氯化铁', "Draw or trace the wires at the electrician's bench, then use it on a vessel of ferric chloride"),
    'tooltip.trtr.printed_circuit_board': ('线已经蚀好，只等装元件；十七乘十一，装四十八个', 'The wires are etched, the parts go on; seventeen by eleven, forty-eight parts'),
    'tooltip.trtr.circuit_blueprint': ('放在电工台上，照着它装；装配工也看它干活', "Lay it on the electrician's bench and build from it; an assembler works from it too"),
    'tooltip.trtr.circuit_board.part': ('%s × %s', '%s × %s'), 'tooltip.trtr.circuit_board.wires': ('%s 根线，电源抽头 %s', '%s wires, supply tap %s'),
    'tooltip.trtr.electrician_bench': ('装电路板、做元件、照图纸翻做', 'Lay out boards, make parts, build from drawings'),
    'tooltip.trtr.crystal_receiver': ('装一块板子、一副耳机，旁边接天线线；不用电', 'Takes a board and headphones, with aerial wire beside it; needs no power'),
    'tooltip.trtr.radio_receiver': ('装板子、耳机或喇叭，接天线线；装一节干电池，或接 110 V 电网', 'Takes a board, headphones or a loudspeaker, and aerial wire; runs on a dry cell or 110 V mains'),
    'tooltip.trtr.spark_transmitter': ('接上天线线、装干电池和电键就能发报；装一块板子可以调频率。红石信号也能按它', 'Aerial wire, a dry cell and a Morse key are enough to send; a board tunes it. A redstone signal works it too'),
    'tooltip.trtr.radio_transmitter': ('装一块会振荡的板子，接天线线；装电键拍报，装话筒说话。接交流电可用 250、500 V', 'Takes a board that oscillates, and aerial wire; a Morse key to telegraph, a microphone to speak. On alternating current it gives 250 and 500 V'),
    'tooltip.trtr.control_cabinet': ('左、后、右三面收信号，正面和上下送信号，中间怎么变由板子定', 'Takes signals on the left, back and right, gives one at the front, top and bottom; the board decides what happens between'),
    'tooltip.trtr.oscilloscope': ('60 W；贴着装了板子的机器放，看它的波形，或看电线上的交流电', '60 W; beside a machine with a board it shows its waves, or else the alternating current on its own wire'),
    'tooltip.trtr.aerial_wire': ('一格一格接高、拉长，露天才算数；引到收音机、发射机旁边', 'Run it up and along, block by block, in the open; lead it down to a receiver or transmitter'),
    'part.trtr.capacitor': ('%s，耐压 %s', '%s, stands %s'), 'part.trtr.inductor': ('%s，绕组 %s', '%s, winding %s'), 'part.trtr.diode': ('单向导电，%s 起步，每 %s 涨 e 倍', 'One way only: from %s, e times for every %s'),
    'part.trtr.vacuum_diode': ('100 V 时 %s，灯丝 %s', '%s at 100 V, filament %s'), 'part.trtr.triode': ('放大 %s 倍，屏压 100 V 时 %s，灯丝 %s', 'Amplifies %s times, %s at 100 V, filament %s'),
    'part.trtr.transistor_npn': ('NPN，放大 %s 倍，最多散热 %s', 'NPN, gain %s, up to %s'), 'part.trtr.transistor_pnp': ('PNP，放大 %s 倍，最多散热 %s', 'PNP, gain %s, up to %s'),
    'part.trtr.relay': ('%s 吸合，线圈 %s', 'Pulls in at %s, coil %s'),
    'part.trtr.chip': ('整块板子在里面，八只脚是它的端子', 'A whole board inside; its eight pins are the board\'s terminals'),
    'part.trtr.axis.ohms': ('阻值 %s', 'Resistance %s'), 'part.trtr.axis.turns': ('%s', '%s'), 'part.trtr.axis.former': ('筒子 %s', 'Former %s'), 'part.trtr.axis.core': ('%s', '%s'),
    'part.trtr.axis.area': ('箔片 %s', 'Foil %s'), 'part.trtr.axis.gap': ('纸厚 %s', 'Paper %s'), 'part.trtr.axis.plates': ('%s', '%s'),
    'part.trtr.axis.core.iron': ('铁芯', 'Iron core'), 'part.trtr.axis.core.air': ('空心', 'Air core'),
    'part.trtr.axis.value.turns': ('%s 匝', '%s turns'), 'part.trtr.axis.value.former': ('直径 %s cm', '%s cm across'), 'part.trtr.axis.value.area': ('%s', '%s'),
    'part.trtr.axis.value.gap': ('%s mm', '%s mm'), 'part.trtr.axis.value.plates': ('%s 片', '%s plates'),
})
for key, zh, en, zh_hint, en_hint in [
        ('aerial', '天线', 'Aer.', '接天线。电波从这里进来，或者从这里出去', 'The aerial: waves come in here, or go out'),
        ('input_1', '入1', 'In 1', '发射机：电键或话筒接在入1和入2之间，火花机是火花间隙。控制柜：左面的信号', 'Transmitter: the key or microphone lies between In 1 and In 2, on a spark set the gap. Cabinet: the signal on the left'),
        ('input_2', '入2', 'In 2', '见入1。控制柜：背面的信号', 'See In 1. Cabinet: the signal at the back'),
        ('input_3', '入3', 'In 3', '控制柜：右面的信号', 'Cabinet: the signal on the right'),
        ('earth', '地', 'Earth', '接地，也是电源的负极', 'Earth, and the minus side of the supply'),
        ('plus', '电源', '+', '电源的正极，电压在右上角调', 'The plus side of the supply; set its voltage at the top right'),
        ('output_1', '出1', 'Out 1', '耳机、喇叭、继电器或控制柜的输出线圈接在出1和出2之间', 'Headphones, loudspeaker, relay or the output coil of the cabinet lie between Out 1 and Out 2'),
        ('output_2', '出2', 'Out 2', '见出1', 'See Out 1'), ('ground', '地', 'Earth', '接地，和左下角是同一点', 'Earth, the same point as at the lower left')]:
    T[f'terminal.trtr.{key}'] = (zh, en)
    T[f'terminal.trtr.{key}.hint'] = (zh_hint, en_hint)
T.update({f'menu.trtr.{key}': value for key, value in {
    'bench.board': ('装板', 'Board'), 'bench.parts': ('做元件', 'Parts'), 'bench.draw': ('描图', 'Draw'), 'bench.build': ('照图装', 'Build'), 'bench.clear': ('拆光', 'Clear'),
    'bench.volts_hint': ('电源抽头：干电池最多 90 V，直流电网 110 V，交流电网 500 V', 'Supply tap: a dry cell gives up to 90 V, direct current 110 V, alternating current 500 V'),
    'bench.try_hint': ('当哪种机器试；试的时候天线高 12 米', 'Which machine to try it as; the trial aerial is 12 m high'),
    'bench.draw_hint': ('把台上的板子描到右边的纸上', 'Copy the board onto the paper beside it'),
    'bench.build_hint': ('照图纸装，元件从背包里拿；覆铜板是描线', 'Build from the drawing with parts from your inventory; copper-clad board is traced'),
    'bench.clear_hint': ('元件全拆回背包', 'Take every part back off'),
    'bench.try.none': ('不试', 'No trial'), 'bench.try.receiver': ('当收音机试', 'As receiver'), 'bench.try.transmitter': ('当发射机试', 'As sender'),
    'bench.try.spark': ('当火花机试', 'As spark set'), 'bench.try.control': ('当控制柜试', 'As cabinet'),
    'bench.trying': ('正在试…', 'Trying…'), 'bench.empty': ('把一块电路板放进下面右边的格子', 'Put a circuit board in the slot at the lower right'),
    'bench.help': ('拿元件点板子放下，右键转向；从一点拖到另一点连线；右键拆；滚轮拧旋钮', 'Click with a part to place it, right-click to turn; drag from point to point for a wire; right-click removes; the wheel turns knobs'),
    'bench.copper': ('只画线。蚀好才能装元件', 'Wires only: parts go on after etching'),
    'bench.inputs': ('按住 Shift 点入1、入2、入3 开关信号：%s、%s、%s', 'Shift-click In 1, 2, 3 for their signals: %s, %s, %s'),
    'bench.paper_hint': ('放一张纸，可以把板子描成图纸', 'Lay paper here to draw the board on'), 'bench.drawable': ('按“描图”画下来', 'Press Draw to copy it'),
    'bench.too_small': ('这块板子装不下这张图', 'This board is too small for the drawing'), 'bench.traceable': ('按“照图装”描线，一叠一起描', 'Press Build to trace the wires, the whole stack at once'),
    'bench.buildable': ('元件齐了，按“照图装”', 'All parts at hand: press Build'), 'bench.missing': ('还缺%s：%s', 'Still missing: %s, %s'),
    'bench.knob': ('拧到 %s%%', 'Turned to %s%%'), 'bench.current': ('电流 %s', 'Current %s'), 'bench.pulled': ('，吸着', ', pulled in'),
    'bench.make': ('做一件', 'Make'), 'bench.cost': ('要用（有）', 'Needs (have)'),
    'bench.making.resistor': ('一次做四只。电压除以阻值就是电流', 'Four at a time. Volts divided by ohms are amperes'),
    'bench.making.rheostat': ('旋钮从零拧到顶', 'The knob goes from nothing to all of it'),
    'bench.making.coil': ('并排挨着装的两只线圈会互相感应，掉个头就反过来；两只铁芯线圈挨着就是变压器', 'Two coils side by side act on each other, turned round the other way about; two with iron cores are a transformer'),
    'bench.making.slider_coil': ('匝数随手调，不用可变电容也能选台', 'Tunes without a variable capacitor'),
    'bench.making.capacitor': ('隔断直流，放过交流；越大放得越多', 'Stops direct current, passes alternating; the bigger, the more'),
    'bench.making.variable_capacitor': ('配一只线圈就能选台', 'With a coil it picks the station'),
    'bench.making.relay': ('匝数多的，一两毫安就吸得动', 'With many turns a milliampere or two pulls it in'),
    'panel.on': ('开着', 'On'), 'panel.off': ('关着', 'Off'), 'panel.text': ('要发的话', 'Message'), 'panel.send': ('发', 'Send'), 'panel.key': ('按键', 'Key'),
    'panel.key_hint': ('按住发，松开停：短是点，长是划', 'Hold to send, let go to stop: short for a dot, long for a dash'),
    'panel.empty': ('没有装板子。拿一块装好的电路板右键', 'No board. Use a finished circuit board on it'),
    'panel.bare_spark': ('没有装板子：火花直接打在天线和地之间，频率由天线长短定', 'No board: the spark jumps straight between aerial and earth, and the length of the aerial sets the frequency'),
    'panel.no_log': ('还没抄到什么', 'Nothing copied yet'), 'panel.aerial': ('天线等效高 %s 米，长 %s 米', 'Aerial %s m high, %s m long'),
    'scope.base.0': ('看一个个周期', 'Single cycles'), 'scope.base.1': ('看长一点', 'Longer sweep'), 'scope.board': ('看板子', 'The board'), 'scope.line': ('看电线', 'The mains'),
    'scope.no_board': ('旁边没有装着板子的机器，只看接着的电线', 'No machine with a board beside it: only the wire it runs on'),
    'scope.hint': ('左键点一处看第一条线，右键点另一处看第二条', 'Left-click a point for the first beam, right-click another for the second'),
    'scope.volts': ('一格 %s', '%s / div'), 'scope.time': ('横向一格 %s', '%s across a div'),
    'scope.ac': ('交流，有效值 %s，每秒 %s 个来回', 'Alternating, %s effective, %s cycles a second'), 'scope.dc': ('直流，%s：一条平线', 'Direct, %s: a flat line'),
}.items()})
T.update({f'message.trtr.circuit.{key}': value for key, value in {
    'no_board': ('没有装板子', 'No board in it'), 'no_power': ('没有电：装一节干电池，或接 110 V 电网', 'No power: fit a dry cell or connect 110 V mains'),
    'no_aerial': ('没有天线：在旁边接天线线，一直拉到露天', 'No aerial: run aerial wire from beside it into the open'),
    'indoors': ('天线全在屋檐底下，没有露天的一段', 'The whole aerial is under a roof: none of it in the open'),
    'no_phones': ('输出上什么也没装：耳机、喇叭、继电器或金属屑检波器', 'Nothing on its output: headphones, loudspeaker, relay or coherer'),
    'no_key': ('没有装电键或话筒', 'No Morse key or microphone fitted'), 'switched_off': ('关着', 'Switched off'), 'busy': ('上一份还没发完', 'Still sending the last one'),
    'warming': ('正在起振…', 'Starting up…'), 'too_big': ('电路太大', 'The circuit is too big'), 'no_answer': ('这样接，电流没有稳定的去处', 'Wired like this, the currents settle nowhere'),
    'burning': ('%s要烧了：发热 %s，只受得住 %s。保险丝跳开', '%s would burn: %s of heat, and it stands %s. The fuse has gone'),
    'punctured': ('%s会被打穿：加上了 %s，只受得住 %s。换厚一点的纸', '%s would be pierced: %s across it, and it stands %s. Use thicker paper'),
    'plates_red': ('管子的屏极烧红了：要散 %s，只散得掉 %s。降低电压，或换大管子', 'The plates glow red: %s to get rid of, and they manage %s. Lower the voltage or use a bigger valve'),
    'howl': ('啸叫：板子自己振起来了，在 %s。把再生关小', 'It howls: the board oscillates by itself at %s. Turn the reaction down'),
    'deaf': ('什么频率也不响应：天线到输出之间要有检波的元件', 'It answers to no frequency: something between aerial and output must detect'),
    'tuned': ('调在 %s，宽 %s', 'Tuned to %s, %s wide'), 'station': ('%s：输出 %s，抄得下 %s%%', '%s: %s at the output, %s%% readable'),
    'low_volts': ('电源只有 %s，不够板子要的', 'The supply gives only %s, less than the board wants'),
    'copying': ('抄报：%s', 'Copying: %s'), 'received': ('收到 %s', 'Received %s'),
    'no_spark': ('打不出火花：间隙两端没有充得上电的电容，或者被线圈短路了', 'No spark: nothing across the gap that can be charged, or a coil shorts it'),
    'silent': ('振不起来：屏极的一部分电压要反过来送回栅极', 'It does not oscillate: part of the plate voltage must come back to the grid turned over'),
    'radiates': ('%s，辐射 %s，天线电流 %s', '%s, radiating %s, %s in the aerial'), 'draws': ('耗电 %s', 'Draws %s'),
    'broad': ('铺开 %s 宽，附近的频率都受它干扰', 'Spread over %s, and disturbs everything near'),
    'shallow': ('话音加不上去，深度只有 %s%%：话筒要接在能左右振幅的地方', 'The voice does not take: %s%% deep. Put the microphone where it sways the swing'),
    'depth': ('话音深度 %s%%', 'Voice %s%% deep'), 'stuck': ('松开电键它还在发：电键没有接在要紧的地方', 'It goes on sending with the key up: the key is not where it matters'),
    'levels': ('输入 %s、%s、%s，输出 %s', 'Inputs %s, %s, %s, output %s'), 'output': ('输出 %s，合红石 %s', 'Output %s, redstone %s'),
    'trial_loud': ('500 格外 5 W 的台：%s，推得动喇叭', 'A 5 W station 500 blocks off: %s, enough for a loudspeaker'),
    'trial_heard': ('500 格外 5 W 的台：%s，耳机里听得清', 'A 5 W station 500 blocks off: %s, clear in headphones'),
    'trial_faint': ('500 格外 5 W 的台：%s，听不见', 'A 5 W station 500 blocks off: %s, not to be heard'),
    'scope_dark': ('屏是黑的：接 110 V 电网，60 W', 'The screen is dark: it needs 60 W at 110 V'),
    'not_etched': ('覆铜板还没蚀，满板都是铜，全短路了', 'Not etched yet: a sheet of copper shorts everything'),
    'etch_blank': ('板上还没画线，泡进去铜会全化掉。先在电工台上画', "No wires drawn: all the copper would go. Draw them at the electrician's bench first"),
    'etch_weak': ('要三氯化铁溶液，浓些：每升半摩尔以上', 'It takes ferric chloride, half a mole to the litre or stronger'),
    'etched': ('蚀好 %s 块，洗净了', 'Etched and rinsed: %s'),
}.items()})
T.update({
    'profession.trtr.assembler': ('装配工', 'Assembler'),
    'message.trtr.assembler_no_board': ('%s没有空电路板可用', '%s has no blank circuit board'),
    'message.trtr.assembler_no_part': ('%s缺图纸上的元件', '%s is short of a part on the drawing'),
    'substance.trtr.ferric_chloride': ('三氯化铁', 'Ferric Chloride'), 'substance.trtr.ferrous_chloride': ('氯化亚铁', 'Ferrous Chloride'),
    'reaction.trtr.copper_etching': ('铜在棕黄的药水里化没了', 'Copper melts away in a brown liquor'), 'reaction.trtr.rust_in_hydrochloric': ('铁锈化进盐酸，水变得棕黄', 'Rust goes into the acid and turns it yellow-brown'),
    'reaction.trtr.etchant_revived': ('发绿的蚀液遇上氯气，又变回棕黄', 'The greenish etchant meets chlorine and is brown again'), 'reaction.trtr.etchant_stripped': ('铁泡在用乏的蚀液里，裹上一层红铜', 'Iron in the spent etchant grows a coat of copper'),
    'compat.trtr.category.circuits': ('电路：元件与印刷板', 'Circuits: Parts and Printed Boards'),
    'compat.trtr.cond.bench_made': ('在电工台上做，尺寸自己定；图上是其中一种', "Made at the electrician's bench to any size; this is one of them"),
    'compat.trtr.cond.magnet_wire': ('铜线拉细，裹上棉纱', 'The copper drawn finer and covered with cotton'),
    'compat.trtr.cond.etching': ('先在电工台上画线，再拿着右键装着蚀液的容器；每升至少 %s mol', "Draw the wires at the electrician's bench, then use it on the vessel; at least %s mol to the litre"),
})
lang(T)
print('Circuit data generated.')

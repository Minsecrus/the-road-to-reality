"""Industry gap fillers: conveyor belt, automation elements, settler additions.
Data for blocks and items added across com.trtr.ironworks / electric / fluid / settler by the
gaps-industry work line. Texture requests: scripts/texture_requests/gaps_industry.md.
"""
from pathlib import Path

from model_kit.fire import Model, facing_states
from model_kit.states import FACING_ANY
from model_kit.world import block_item, display, variants
from trtr_gen import block_item_model, drops_self, lang, shaped, tag, unlock

TEXTURES = {}


def finish(name, model=None, shown=None):
    """Item model, tool and drop of a block whose models and states are written."""
    if shown:
        block_item(name, model, shown)
    else:
        block_item_model(name, model)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')
    drops_self(name)


# Models face north, the way FACING points; textures by paint_second_pass_textures.py. The outlines in Java follow them.

# ---- conveyor belt (docs/018 solid logistics; block in ironworks): the load travels north. Rollers and legs repeat
# every four and eight pixels and nothing marks the edge of the block, so belts in a line join up.
TEXTURES['block/conveyor_belt_top'] = 'A dark canvas belt surface, its weave in arrow heads pointing the way it runs, two pale wear stripes along it.'
TEXTURES['block/conveyor_belt_top_running'] = 'The same belt surface motion-blurred along the travel direction.'
TEXTURES['block/conveyor_belt_side'] = 'Parts: rows 0-1 the edge of the belt; rows 4-7 the iron rail; 4x4 at (0,8) a roller end in its bearing, at (4,8) the same turning.'


def conveyor(running):
    side, top = 'conveyor_belt_side', 'conveyor_belt_top' + '_running' * running
    hub, edge = (side, [4, 8, 8, 12] if running else [0, 8, 4, 12]), (side, [0, 0, 16, 1])
    model = Model(side)
    model.box(1.5, 7.5, 0, 14.5, 8, 16, top, hide='ns', e=edge, w=edge)
    model.box(1.5, 4.5, 0, 14.5, 5, 16, top, hide='ns', e=edge, w=edge)
    # Where a line ends the belt goes round the last roller; seen only from beyond the end.
    model.box(1.5, 4.5, 0, 14.5, 8, 0.25, top, only='n').box(1.5, 4.5, 15.75, 14.5, 8, 16, top, only='s')
    for z in (2, 6, 10, 14):
        model.cyl('x', 6.25, z, 1.2, 1, 15, 'fire/steel_bright', ends='')
        for x in (0.25, 15):
            model.box(x, 5.25, z - 1, x + 0.75, 7.25, z + 1, 'trim:wrought', e=hub, w=hub)
    rail = (side, [0, 4, 16, 6])
    for x in (0, 14.75):
        model.box(x, 4, 0, x + 1.25, 5.25, 16, 'fire/wrought_iron', hide='ns', e=rail, w=rail)
        for z in (4, 12):
            model.box(x + 0.25, 0.5, z - 0.5, x + 1, 4, z + 0.5, 'trim:wrought').box(x, 0, z - 1, x + 1.25, 0.5, z + 1, 'trim:cast')
    for z in (4, 12):
        model.box(1, 2, z - 0.25, 15, 2.75, z + 0.25, 'trim:wrought')
    return model


for running in (False, True):
    conveyor(running).write('conveyor_belt' + '_running' * running)
facing_states('conveyor_belt', {'running=false': 'conveyor_belt', 'running=true': 'conveyor_belt_running'})
finish('conveyor_belt')
shaped('conveyor_belt', ['LLL', 'IRI'], {'L': 'minecraft:leather', 'I': 'iron_plate', 'R': 'wooden_gear'})
unlock('conveyor_belt', 'iron_plate')

# ---- automation elements (docs/018 自动化)
# The two sensors sit on the block they read, drawn on a wall to the north like those of the fluid module.
TEXTURES['block/thermo_plug'] = 'A round dial in a brass rim: enamel face, a red mark, a dark pointer short of it.'
TEXTURES['block/thermo_plug_hot'] = 'The same dial, the pointer past the red mark.'
TEXTURES['block/stock_rod'] = 'A pale board with a notched, numbered scale down the middle (columns 5-10, rows 3-12 show).'


def thermo_plug(hot):
    """A fired clay plug stopping a hole in the furnace wall, the dial on its outer end."""
    model = Model('fire/clay_pipe')
    model.cyl('z', 8, 8, 5, 0, 1.5, 'fire/clay_pipe').cyl('z', 8, 8, 3.75, 1.5, 3.5, 'fire/clay_pipe', ends='b')
    model.cyl('z', 8, 8, 3.4, 3.5, 5, 'trim:brass', cap='thermo_plug' + '_hot' * hot, ends='b', fit=True)
    return model.box(7.25, 11, 3.75, 8.75, 12.25, 4.75, 'trim:brass').box(7.5, 3.5, 1.5, 8.5, 4.75, 4.5, 'trim:copper')


def stock_rod(level):
    """On the side of a bin: the rod stands in two brackets, its plate slides past the scale."""
    model = Model('stock_rod')
    model.box(5, 3, 0, 11, 13, 1, 'stock_rod')
    for y in (3.25, 11.75):
        model.box(6.75, y, 1, 9.25, y + 1, 4, 'trim:wrought')
    y = (5, 7.75, 10.25)[level]
    return model.box(7.5, 3, 2, 8.5, 13, 3, 'fire/steel_bright').box(5.5, y, 1.25, 10.5, y + 0.75, 3.75, 'trim:brass')


def stock_rod_lid(level):
    """On top of a bin or under it: the rod goes through a gland in a plate and carries a pointer along a short scale."""
    out = (3, 4.4, 5.8)[level]
    model = Model('stock_rod')
    model.box(3.5, 3.5, 0, 12.5, 12.5, 0.75, 'fire/wrought_iron')
    for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):
        model.box(x, y, 0.75, x + 1, y + 1, 1.25, 'fit:bolt')
    model.cyl('z', 8, 8, 1.6, 0.75, 2, 'trim:brass', ends='b').box(7.5, 7.5, 2, 8.5, 8.5, out, 'fire/steel_bright')
    model.box(10, 6.5, 0.75, 10.75, 9.5, 6, 'stock_rod', w=('stock_rod', [5, 3, 11, 13], 90))
    return model.box(6.75, 7, out - 0.6, 9.9, 9, out, 'trim:brass')


for hot in (False, True):
    thermo_plug(hot).write('thermo_plug' + '_hot' * hot)
variants('thermo_plug', {f'facing={facing},power={power}': ('thermo_plug' + '_hot' * (power > 0), turn)
                         for facing, turn in FACING_ANY.items() for power in range(16)})
finish('thermo_plug', shown=display(1.4, 0, 45, 3))
STEPS = [('', range(0, 1)), ('_mid', range(1, 8)), ('_high', range(8, 16))]  # as the sensors of the fluid module
for level, (suffix, _) in enumerate(STEPS):
    stock_rod(level).write('stock_rod' + suffix)
    stock_rod_lid(level).write('stock_rod_lid' + suffix)
variants('stock_rod', {f'facing={facing},power={power}': (('stock_rod_lid' if facing in ('up', 'down') else 'stock_rod') + suffix, turn)
                       for facing, turn in FACING_ANY.items() for suffix, powers in STEPS for power in powers})
finish('stock_rod', 'stock_rod_mid', display(1.4, 0, 45, 3))

shaped('thermo_plug', ['C', 'B'], {'C': 'minecraft:brick', 'B': 'minecraft:copper_ingot'})
unlock('thermo_plug', 'minecraft:brick')
shaped('stock_rod', ['I', 'P'], {'I': 'wrought_iron_bar', 'P': '#minecraft:planks'})
unlock('stock_rod', 'wrought_iron_bar')

# electric: current relay and contactor, in the outlines of the meters and of the knife switch
TEXTURES['block/current_relay'] = 'Varnished red-brown board with a moulded edge and brass screws.'
TEXTURES['block/relay_coil'] = 'Turns of brass-coloured wire, one row a turn, tiling.'
TEXTURES['block/contactor'] = 'Black japanned iron, a rivet in each corner, worn edges.'
TEXTURES['block/contactor_coil'] = 'Turns of enamelled copper wire, one column a turn, tiling.'


def current_relay():
    """An open-fronted case: the line runs through the coil, which pulls down an armature against the setting screw."""
    model = Model('current_relay')
    model.box(1, 0, 3, 15, 2, 14, 'current_relay').box(2, 2, 12, 14, 14, 13.5, 'current_relay')
    for x in (2, 13):
        model.box(x, 2, 5, x + 1, 13, 12, 'current_relay')
    model.box(1.5, 13, 4.5, 14.5, 14, 13.75, 'current_relay')
    model.cyl('y', 6, 8.5, 2.75, 2, 2.75, 'trim:black').cyl('y', 6, 8.5, 2.25, 2.75, 7.5, 'relay_coil', ends='').cyl('y', 6, 8.5, 2.75, 7.5, 8.25, 'trim:black')
    model.box(5.25, 8.25, 7.75, 6.75, 8.75, 9.25, 'trim:steel')
    model.box(10.5, 2, 7.75, 11.75, 9.25, 9.25, 'trim:brass').box(4, 9.25, 7.5, 12.25, 10, 9.5, 'fire/steel')
    model.box(5.5, 10, 8, 6.5, 13, 9, 'fire/screw_thread').cyl('y', 6, 8.5, 1.4, 14, 15, 'trim:brass')
    for x in (0, 14):  # lugs of the line, as on the ammeter
        model.box(x, 7, 8, x + 2, 9, 10, 'trim:copper').box(x + x / 14, 6, 7.5, x + 1 + x / 14, 10, 10.5, 'trim:brass')
    return model


def contactor(opened):
    """The coil lies across between two iron cheeks; its armature carries the copper bridge from contact to contact."""
    lift = 9.3 if opened else 6.75
    model = Model('contactor')
    model.box(1, 0, 1, 15, 1.5, 15, 'contactor')
    for x in (1.5, 13):
        model.box(x, 1.5, 4, x + 1.5, 7.5, 12, 'contactor')
    for a, b in ((3, 3.75), (12.25, 13)):
        model.cyl('x', 4.25, 8, 2.6, a, b, 'trim:black')
    model.cyl('x', 4.25, 8, 2.2, 3.75, 12.25, 'contactor_coil', ends='')
    for z0, post in ((0, 1.5), (11.5, 12.5)):  # fixed contacts on their posts, led out like the lugs of the knife switch
        model.box(5.5, 1.5, post, 10.5, 6, post + 2, 'contactor').box(5.5, 6, z0, 10.5, 6.75, z0 + 4.5, 'fire/copper')
    model.box(7, 6, 7, 9, lift, 9, 'trim:black').box(5.75, lift, 2.25, 10.25, lift + 0.9, 13.75, 'fire/copper')
    return model.box(6.5, lift + 0.9, 6.5, 9.5, lift + 1.6, 9.5, 'trim:black')


current_relay().write('current_relay')
facing_states('current_relay', {'': 'current_relay'})
finish('current_relay')
for opened in (False, True):
    contactor(opened).write('contactor' + '_open' * opened)
facing_states('contactor', {'open=false': 'contactor', 'open=true': 'contactor_open'})
finish('contactor')
shaped('current_relay', ['W', 'I'], {'W': 'overhead_wire', 'I': 'minecraft:iron_ingot'})
unlock('current_relay', 'overhead_wire')
shaped('contactor', ['W', 'S'], {'W': 'overhead_wire', 'S': 'knife_switch'})
unlock('contactor', 'knife_switch')

# feeder: pushes one item into the device in front on a redstone pulse
TEXTURES['block/feeder_side'] = 'Riveted iron sheet, a lapped seam every eight rows, grime below it.'
TEXTURES['block/feeder_top'] = 'An iron lid with a raised rim and corner bolts; the square filling hole in the middle is dark.'


def feeder(pushed):
    """A hopper over a trough open to the front; on the pulse a lever at the back drives the ram through it."""
    side = 'feeder_side'
    model = Model(side)
    model.box(1, 0, 1, 15, 1.5, 15, 'fire/cast_iron')
    model.box(4, 1.5, 0, 5, 6, 12, side).box(11, 1.5, 0, 12, 6, 12, side)
    model.box(5, 1.5, 0, 11, 2.25, 12, 'fire/steel_bright').box(5, 5.25, 0, 11, 6, 12, side).box(5, 2.25, 11, 11, 5.25, 12, 'trim:black', s=side)
    front = 1 if pushed else 6.5
    model.box(5, 2.25, front, 11, 5.25, front + 1.5, 'fire/steel').box(7.25, 3, front + 1.5, 8.75, 4.5, 14 if pushed else 15.75, 'fire/steel_bright')
    model.box(4, 6, 3, 12, 8, 11, side).box(3, 8, 2, 13, 10, 12, side)
    model.box(2, 10, 1, 14, 13, 4, side, u='feeder_top').box(2, 10, 10, 14, 13, 13, side, u='feeder_top')
    model.box(2, 10, 4, 5, 13, 10, side, hide='ns', u='feeder_top').box(11, 10, 4, 14, 13, 10, side, hide='ns', u='feeder_top')
    model.box(5, 10, 4, 11, 10.25, 10, 'trim:black', only='u')
    model.box(6.5, 9, 13, 9.5, 11, 14.5, 'trim:cast')  # the pin the lever hangs from
    return model.box(9, 2.75, 13.4, 9.75, 10.25, 14.4, 'trim:wrought', rot=None if pushed else ('x', -22.5, (9, 10, 13.9)))


for pushed in (False, True):
    feeder(pushed).write('feeder' + '_triggered' * pushed)
facing_states('feeder', {'triggered=false': 'feeder', 'triggered=true': 'feeder_triggered'})
finish('feeder')
shaped('feeder', ['P', 'H'], {'P': 'iron_plate', 'H': 'minecraft:hopper'})
unlock('feeder', 'iron_plate')

# ---- ports for the hand-charged devices (docs/014: continuous operation)
# the batteries take electrolyte by pipe; pipes reach out to blocks in trtr:liquid_ports
tag('block', 'liquid_ports', [{'id': f'trtr:{name}', 'required': False} for name in
                              ['daniell_cell', 'lead_acid_battery']])

# ---- angle iron has a use (docs/019 支护表：铁、钢支架用"型钢"——角钢也是型钢): a steel set from four angles
shaped('steel_support_from_angle_iron', ['AA', 'AA'], {'A': 'angle_iron'}, output='steel_support', count=2)
unlock('steel_support_from_angle_iron', 'angle_iron')

lang({
    'block.trtr.conveyor_belt': ('带式输送机', 'Conveyor Belt'),
    'tooltip.trtr.conveyor_belt': ('接轴：每 16 格 100 W，每秒 1 件；同向相连成一条线，从背后的容器取料送到线头前的容器',
                                   'Drive it by shaft: 100 W per 16 blocks, one item a second; belts facing the same way join into '
                                   'one line that carries from the container behind to the one past the far end'),
    'message.trtr.conveyor_status': ('线长 %s 格，需 %s W · 已送 %s 件', 'Line %s blocks, needs %s W · carried %s items'),
    'block.trtr.thermo_plug': ('测温塞', 'Thermo Plug'),
    'tooltip.trtr.thermo_plug': ('贴在炉窑、釜、罐上：温度过了设定档输出红石 15；潜行空手右键换档', 'Set it against a furnace, a still or a vessel: full redstone when the temperature passes the set step; sneak-use to change the step'),
    'message.trtr.thermo_plug': ('设定 %s K · 读到 %s', 'Set %s K · reading %s'),
    'block.trtr.stock_rod': ('料位探杆', 'Stock Rod'),
    'tooltip.trtr.stock_rod': ('贴在料仓或箱子上：按装满的程度输出红石 0～15',
                               'Set it against a bin or chest: redstone 0-15 by how full it is'),
    'block.trtr.current_relay': ('电流继电器', 'Current Relay'),
    'tooltip.trtr.current_relay': ('接进电路：本段电流超过设定档输出红石 15；潜行空手右键换档（10/30/60/100/300/600 A）',
                                   'Wire it into the circuit: full redstone when the current through it passes the set step; '
                                   'sneak-use to change the step (10/30/60/100/300/600 A)'),
    'message.trtr.current_relay': ('整定 %s A', 'Set to %s A'),
    'block.trtr.contactor': ('接触器', 'Contactor'),
    'tooltip.trtr.contactor': ('接进电路：有红石信号，或者旁边仪表线那头的触点合着，就合闸，没有就断开。顶上有一对触点，它合着就合着', 'Wire it into the circuit: it closes on a redstone signal, or while a contact is closed at the far end of an instrument wire beside it, and opens without. The contact on top is closed while it is'),
    'block.trtr.feeder': ('给料机', 'Feeder'),
    'tooltip.trtr.feeder': ('红石上升沿往面前的设备投一件装在里面的料', 'On a redstone pulse it charges the device in front with one item from inside'),
    'message.trtr.feeder': ('装着 %s', 'Holding %s'),
    # settlers: orders, the real neighbour village
    'message.trtr.order_posted': ('挂出 %s 件 %s，每件 %s。潜行空手右键撤回', 'Posted %s x %s at %s each. Sneak with an empty hand to take it back'),
    'message.trtr.order_withdrawn': ('撤回了挂单：%s 件 %s', 'Order withdrawn: %s x %s'),
    'message.trtr.order_filled': ('买下 %s 件 %s，付 %s', 'Bought %s x %s for %s'),
    'message.trtr.order_too_dear': ('买不起这张单：%s 件 %s 要 %s', 'Cannot afford the order: %s x %s wants %s'),
    'message.trtr.neighbour_built': ('有人在邻近聚落安了家：那里现在有房子和居民了', 'The neighbouring settlement has houses and residents now'),
})

# ---- texture requests
request = Path(__file__).resolve().parent / 'texture_requests' / 'gaps_industry.md'
lines = ['# Texture requests: industry gap fillers', '',
         'From `scripts/generate_m4x_gaps_data.py`, painted by `scripts/paint_second_pass_textures.py`.',
         'All 16x16 under `assets/trtr/textures/`.', '',
         '| Path | Description |', '|---|---|']
for path, look in sorted(TEXTURES.items()):
    lines.append(f'| `assets/trtr/textures/{path}.png` | {look} |')
lines.append('')
request.write_text('\n'.join(lines), encoding='utf-8')
print('Industry gap data generated.')

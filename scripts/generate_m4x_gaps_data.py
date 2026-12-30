"""Industry gap fillers (docs/034): conveyor belt, automation elements, settler additions.
Data for blocks and items added across com.trtr.ironworks / electric / fluid / settler by the
gaps-industry work line. Texture requests: scripts/texture_requests/gaps_industry.md.
"""
from pathlib import Path

from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, tag, unlock, write

TEXTURES = {}


def facing_block(name, look_side, look_top, tool='pickaxe', height=16, front=None, running_top=None):
    """An oriented machine: side texture around, top texture up/down; optional distinct front.
    running_top: texture description for a running=true variant whose top texture differs (MechBlock machines)."""
    parent = 'minecraft:block/orientable' if front else 'minecraft:block/cube_bottom_top'
    textures = ({'front': f'trtr:block/{name}_front', 'side': f'trtr:block/{name}_side', 'top': f'trtr:block/{name}_top'}
                if front else {'side': f'trtr:block/{name}_side', 'top': f'trtr:block/{name}_top', 'bottom': f'trtr:block/{name}_top'})

    def model(suffix, top):
        used = {**textures, **({'top': top} if not front else {'top': top})}
        if height == 16:
            write(f'assets/trtr/models/block/{name}{suffix}.json', {'parent': parent, 'textures': used})
        else:
            write(f'assets/trtr/models/block/{name}{suffix}.json', {
                'textures': {**used, 'particle': f'trtr:block/{name}_side'},
                'elements': [{'from': [0, 0, 0], 'to': [16, height, 16], 'faces': {
                    'north': {'uv': [0, 16 - height, 16, 16], 'texture': '#front' if front else '#side'},
                    'south': {'uv': [0, 16 - height, 16, 16], 'texture': '#side'},
                    'east': {'uv': [0, 16 - height, 16, 16], 'texture': '#side'},
                    'west': {'uv': [0, 16 - height, 16, 16], 'texture': '#side'},
                    'up': {'uv': [0, 0, 16, 16], 'texture': '#top'},
                    'down': {'uv': [0, 0, 16, 16], 'texture': '#top'}}}]})

    model('', textures['top'])
    variants = {}
    for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
        turn = {'y': y} if y else {}
        if running_top:
            variants[f'facing={d},running=false'] = {'model': f'trtr:block/{name}', **turn}
            variants[f'facing={d},running=true'] = {'model': f'trtr:block/{name}_running', **turn}
        else:
            variants[f'facing={d}'] = {'model': f'trtr:block/{name}', **turn}
    if running_top:
        model('_running', f'trtr:block/{name}_top_running')
        TEXTURES[f'block/{name}_top_running'] = running_top
    write(f'assets/trtr/blockstates/{name}.json', {'variants': variants})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
    drops_self(name)
    TEXTURES[f'block/{name}_side'] = look_side
    TEXTURES[f'block/{name}_top'] = look_top
    if front:
        TEXTURES[f'block/{name}_front'] = front


# ---- conveyor belt (docs/018 solid logistics; block in ironworks)
facing_block('conveyor_belt',
             'An iron frame holding small rollers, a dark canvas belt running over them.',
             'A dark canvas belt surface with two pale wear stripes running in the belt direction.',
             height=8,
             running_top='The same belt surface motion-blurred along the travel direction.')
shaped('conveyor_belt', ['LLL', 'IRI'], {'L': 'minecraft:leather', 'I': 'iron_plate', 'R': 'wooden_gear'})
unlock('conveyor_belt', 'iron_plate')

# ---- automation elements (docs/018 自动化)
# thermo plug: reads the furnace it is placed against (fluid module sensor family)
SENSORS = {
    'thermo_plug': ('A fired clay plug with a brass dial and a red pointer.',
                    'Thermo Plug', '测温塞'),
    'stock_rod': ('A vertical iron rod on a bracket with a float plate and a notched scale.',
                  'Stock Rod', '料位探杆'),
}
for name, (look, en, zh) in SENSORS.items():
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all',
                                                    'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'facing={d}': ({'model': f'trtr:block/{name}', **({'y': y} if y else {})})
        for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270), ('up', 0), ('down', 0))}})
    block_item_model(name)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')
    drops_self(name)
    TEXTURES[f'block/{name}'] = look

shaped('thermo_plug', ['C', 'B'], {'C': 'minecraft:brick', 'B': 'minecraft:copper_ingot'})
unlock('thermo_plug', 'minecraft:brick')
shaped('stock_rod', ['I', 'P'], {'I': 'wrought_iron_bar', 'P': '#minecraft:planks'})
unlock('stock_rod', 'wrought_iron_bar')

# electric: current relay and contactor (full cubes, electric family)
for name, look in (
        ('current_relay', 'A varnished wooden case with a brass coil, a pivoted armature and a setting screw.'),
        ('contactor', 'A black iron case with a heavy copper contact bridge and a coil beneath.')):
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all',
                                                    'textures': {'all': f'trtr:block/{name}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')
    drops_self(name)
    TEXTURES[f'block/{name}'] = look
shaped('current_relay', ['W', 'I'], {'W': 'overhead_wire', 'I': 'minecraft:iron_ingot'})
unlock('current_relay', 'overhead_wire')
shaped('contactor', ['W', 'S'], {'W': 'overhead_wire', 'S': 'knife_switch'})
unlock('contactor', 'knife_switch')

# feeder: pushes one item into the device in front on a redstone pulse
facing_block('feeder', 'An iron hopper box with a small pusher ram and a lever linkage.',
             'An iron lid with a square filling hole.', height=12)
shaped('feeder', ['P', 'H'], {'P': 'iron_plate', 'H': 'minecraft:hopper'})
unlock('feeder', 'iron_plate')

# ---- ports for the hand-charged devices (docs/014: continuous operation)
# the batteries take electrolyte by pipe; pipes reach out to blocks in trtr:liquid_ports
tag('block', 'liquid_ports', [{'id': f'trtr:{name}', 'required': False} for name in
                              ['daniell_cell', 'lead_acid_battery']])

lang({
    'block.trtr.conveyor_belt': ('带式输送机', 'Conveyor Belt'),
    'tooltip.trtr.conveyor_belt': ('接轴：每 16 格 100 W，每秒 1 件；同向相连成一条线，从背后的容器取料送到线头前的容器',
                                   'Drive it by shaft: 100 W per 16 blocks, one item a second; belts facing the same way join into '
                                   'one line that carries from the container behind to the one past the far end'),
    'message.trtr.conveyor_status': ('线长 %s 格，需 %s W · 已送 %s 件', 'Line %s blocks, needs %s W · carried %s items'),
    'block.trtr.thermo_plug': ('测温塞', 'Thermo Plug'),
    'tooltip.trtr.thermo_plug': ('贴在炉窑上：炉温过了设定档输出红石 15；潜行空手右键换档',
                                 'Set it against a furnace: full redstone when the fire passes the set step; sneak-use to change the step'),
    'message.trtr.thermo_plug': ('设定 %s K · 读到 %s K', 'Set %s K · reading %s K'),
    'block.trtr.stock_rod': ('料位探杆', 'Stock Rod'),
    'tooltip.trtr.stock_rod': ('贴在料仓或箱子上：按装满的程度输出红石 0～15',
                               'Set it against a bin or chest: redstone 0-15 by how full it is'),
    'block.trtr.current_relay': ('电流继电器', 'Current Relay'),
    'tooltip.trtr.current_relay': ('接进电路：本段电流超过设定档输出红石 15；潜行空手右键换档（10/30/60/100/300/600 A）',
                                   'Wire it into the circuit: full redstone when the current through it passes the set step; '
                                   'sneak-use to change the step (10/30/60/100/300/600 A)'),
    'message.trtr.current_relay': ('设定 %s A · 流过 %s A', 'Set %s A · carrying %s A'),
    'block.trtr.contactor': ('接触器', 'Contactor'),
    'tooltip.trtr.contactor': ('接进电路：有红石信号合闸，没有就断开', 'Wire it into the circuit: it closes on a redstone signal and opens without'),
    'block.trtr.feeder': ('给料机', 'Feeder'),
    'tooltip.trtr.feeder': ('红石上升沿往面前的设备投一件装在里面的料', 'On a redstone pulse it charges the device in front with one item from inside'),
    'message.trtr.feeder': ('装着 %s', 'Holding %s'),
    # settlers: orders, the real neighbour village
    'message.trtr.order_posted': ('挂出 %s 件 %s，每件 %s', 'Posted %s x %s at %s each'),
    'message.trtr.order_filled': ('买下 %s 件 %s，付 %s', 'Bought %s x %s for %s'),
    'message.trtr.order_too_dear': ('买不起这张单：%s 件 %s 要 %s', 'Cannot afford the order: %s x %s wants %s'),
    'message.trtr.neighbour_built': ('有人在邻近聚落安了家：那里现在有房子和居民了', 'The neighbouring settlement has houses and residents now'),
})

# ---- texture requests
request = Path(__file__).resolve().parent / 'texture_requests' / 'gaps_industry.md'
lines = ['# Texture requests: industry gap fillers (docs/034)', '',
         'From `scripts/generate_m4x_gaps_data.py`. All 16x16 under `assets/trtr/textures/`.', '',
         '| Path | Description |', '|---|---|']
for path, look in sorted(TEXTURES.items()):
    lines.append(f'| `assets/trtr/textures/{path}.png` | {look} |')
lines.append('')
request.write_text('\n'.join(lines), encoding='utf-8')
print('Industry gap data generated.')

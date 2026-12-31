"""Block models of the vacuum module (com.trtr.vacuum). Emitted by generate_x_vacuum_data.py, painted by
paint_vacuum_textures.py. Pixels: x east, y up, z south. The benches face the player (north is the operator's side);
the swaging machine and the rotary pump are MachineBlocks, their operator stands south."""
from model_kit.boxes import Model, block_states, held_model
from trtr_gen import split_states, write

GLASS, HOT, BLUE = 'vacuum/glass', 'vacuum/glass_hot', 'vacuum/glass_blue'
CABINET = {'*': 'vacuum/enamel', 'u': 'vacuum/slate', 'd': 'vacuum/enamel'}


def bulb(m, x, y, z, glass=GLASS, glow=0, r=1.5, tall=4):
    """A little valve or lamp bulb standing on (x, y, z), with its pinch and electrodes."""
    m.bar((x - 0.5, y, z - 0.5), (x + 0.5, y + 1, z + 0.5), 'sight_glass')
    m.bar((x - 0.6, y + 1.2, z - 0.6), (x + 0.6, y + tall - 0.8, z + 0.6), 'glow' if glow else 'nickel', glow=glow)
    m.box((x - r, y + 1, z - r), (x + r, y + tall, z + r), glass, glow=glow // 3, shade=not glow, layer='translucent')


def states(name, *models):
    """SHOW 0-3 -> model name."""
    block_states(name, {f'show={i}': model for i, model in enumerate(models)})


def sintering_bottle():
    for name, bar in (('sintering_bottle', None), ('sintering_bottle_bar', 'steel'), ('sintering_bottle_on', 'glow')):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.box((1, 0, 1), (15, 2, 15), CABINET)
        m.bar((5.5, 2, 6), (10.5, 4, 10), 'copper')          # the lower clamp, water-cooled
        m.bar((7, 2, 12.4), (9, 14.6, 14.4), 'copper')       # the riser
        m.bar((7, 13, 9.5), (9, 14.5, 12.4), 'copper')
        m.bar((6, 11.5, 6.5), (10, 14.5, 9.5), 'copper')
        m.bar((1.4, 2, 7), (2.6, 9, 8.2), 'lead')            # hydrogen in, water out
        m.bar((13.4, 2, 7), (14.6, 9, 8.2), 'lead')
        if bar:
            m.bar((7.4, 4, 7.4), (8.6, 11.5, 8.6), bar, glow=15 if bar == 'glow' else 0, shade=bar != 'glow')
        glass, light = (HOT, 5) if bar == 'glow' else (GLASS, 0)
        m.box((3, 2, 3.6), (13, 15, 12.2), glass, skip='d', glow=light, shade=not light, layer='translucent')
        m.bar((7, 15, 7), (9, 16, 9), 'brass')
        m.write()
    states('sintering_bottle', 'sintering_bottle', 'sintering_bottle_bar', 'sintering_bottle_on', 'sintering_bottle_on')
    held_model('sintering_bottle', 'sintering_bottle_bar')


def swaging_machine():
    for name, on in (('swaging_machine', False), ('swaging_machine_running', True)):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.bar((0, 0, 4), (16, 4, 12), 'dark_iron')
        for x in (1, 12):
            m.bar((x, 0, 2), (x + 3, 4, 14), 'dark_iron')
        # The swaging head: a heavy ring turning round four little hammers.
        m.round('x', (1, 4, 3), (5, 14, 13), 2, 'vacuum/head_running' if on else 'vacuum/head')
        m.bar((5, 7.5, 6.5), (6, 10.5, 9.5), 'brass')
        # A gas flame under the rod, then the die in its holder, then the drawing drum.
        m.bar((7, 4, 7), (9, 6.6, 9), 'brass')
        if on:
            for angle in (45, -45):
                m.box((6, 6.6, 8), (10, 11, 8), ('vacuum/flame', (4, 1, 12, 15)), only='ns', rot=('y', angle, (8, 8, 8)), glow=12, shade=False, layer='cutout')
        m.bar((6, 8.6, 7.6), (12, 9.4, 8.4), 'glow' if on else 'steel', glow=15 if on else 0, shade=not on)
        m.bar((10, 4, 5), (11.4, 12, 11), 'steel')
        m.bar((9.8, 8, 7), (11.6, 10, 9), 'brass')
        m.round('z', (12, 4.4, 5.4), (16, 11.4, 10.6), 1, 'vacuum/drum_running' if on else 'vacuum/drum')
        m.write()
    block_states('swaging_machine', {'': 'swaging_machine'})
    split_states('swaging_machine', 'running', {'false': '', 'true': '_running'})
    held_model('swaging_machine', front='south')


def valve_bench():
    for step, name in enumerate(('valve_bench', 'valve_bench_stem', 'valve_bench_grid', 'valve_bench_anode')):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.box((0, 9, 0), (16, 11, 16), {'*': 'vacuum/enamel', 'u': 'vacuum/slate'})
        m.box((1, 2, 2), (15, 9, 15), {'*': 'vacuum/enamel', 'n': 'vacuum/drawers'}, skip='u')
        for x in (0.5, 13.5):
            for z in (1, 13):
                m.bar((x, 0, z), (x + 2, 9, z + 2), 'iron')
        # The burner: a brass foot and two crossed jets with their flame.
        m.bar((9.5, 11, 8), (12.5, 11.8, 11), 'brass')
        m.bar((10.5, 11.8, 9), (11.5, 13, 10), 'brass')
        for angle in (45, -45):
            m.box((9.5, 13, 9.5), (12.5, 16, 9.5), ('vacuum/flame', (4, 1, 12, 15)), only='ns', rot=('y', angle, (11, 13, 9.5)), glow=10, shade=False, layer='cutout')
        # Glass tube and rod in a rack at the back, a tray of parts in front.
        for x in (1.5, 3.3, 5.1):
            m.bar((x, 11, 13), (x + 1, 16, 14), 'sight_glass')
        m.bar((1, 12, 12.6), (6.8, 12.8, 14.4), 'dark_oak')
        m.bar((10, 11, 1.5), (15, 11.8, 5.5), 'dark_oak')
        m.bar((11, 11.8, 2.4), (12, 12.6, 4.4), 'nickel')
        m.bar((13, 11.8, 2.4), (14, 12.4, 4.4), 'copper')
        # The jig, and on it what has been put together so far.
        m.bar((3, 11, 4), (6, 11.8, 7), 'steel')
        if step:
            m.bar((4, 11.8, 5), (5, 13, 6), 'sight_glass')
            m.bar((4.3, 13, 5.3), (4.7, 15.6, 5.7), 'copper')
        if step == 2:
            m.box((3.7, 13, 4.7), (5.3, 15.6, 6.3), 'vacuum/grid', skip='ud', layer='cutout')
        if step == 3:
            m.bar((3.4, 13, 4.4), (5.6, 15.4, 6.6), 'nickel')
        m.write()
    states('valve_bench', 'valve_bench', 'valve_bench_stem', 'valve_bench_grid', 'valve_bench_anode')
    held_model('valve_bench', 'valve_bench_stem')


def exhaust_bench():
    looks = {'exhaust_bench': None, 'exhaust_bench_loaded': (GLASS, 0), 'exhaust_bench_hot': (HOT, 15), 'exhaust_bench_blue': (BLUE, 9)}
    for name, look in looks.items():
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.box((0, 0, 0), (16, 7, 16), {'*': 'vacuum/enamel', 'n': 'vacuum/panel', 'u': 'vacuum/slate'})
        # The manifold: glass, with four stubs; stopcocks in brass.
        m.bar((1, 8, 7.4), (15, 9.2, 8.6), 'sight_glass')
        m.bar((7.4, 7, 10), (8.6, 8.6, 11.2), 'sight_glass')
        for x in (1, 14):
            m.bar((x, 7, 7), (x + 1, 9.6, 9), 'brass')
        for x in (3, 6.33, 9.66, 13):
            if look:
                bulb(m, x, 9.2, 8, *look)
            else:
                m.bar((x - 0.4, 9.2, 7.6), (x + 0.4, 10.6, 8.4), 'sight_glass')
        # The oven hood hangs on its two posts, let down while it bakes.
        low = 9.6 if look and look[0] == HOT else 13.6
        for x in (0.2, 15):
            m.bar((x, 7, 12), (x + 0.8, 16, 12.8), 'steel')
        m.box((0, low + 1.4, 3.4), (16, low + 2.4, 12.6), {'*': 'vacuum/hood'})
        if low < 10:
            m.box((0, low, 12.6), (16, low + 2.4, 13.4), {'*': 'vacuum/hood'})
        m.write()
    states('exhaust_bench', *looks)
    held_model('exhaust_bench', 'exhaust_bench_loaded')


def rotary_pump():
    for name, wheel in (('rotary_vacuum_pump', 'vacuum/pulley'), ('rotary_vacuum_pump_running', 'vacuum/pulley_running')):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.bar((1, 0, 1), (15, 2, 15), 'dark_iron')
        m.round('z', (3, 2, 4), (13, 12, 14), 2, {'*': 'vacuum/enamel', 's': 'vacuum/pump_face', 'n': 'vacuum/enamel'})
        m.round('z', (2.5, 1.5, 1.2), (13.5, 12.5, 3.2), 2, {'*': 'vacuum/drum_steel', 'n': wheel, 's': wheel})
        m.bar((7, 6, 3.2), (9, 8, 4), 'steel')
        m.bar((10, 11.6, 9), (12, 14, 11), 'brass')         # the inlet, and the oil box on top
        m.bar((4, 11.6, 8), (8, 13.6, 12), 'dark_iron')
        m.write()
    block_states('rotary_vacuum_pump', {'': 'rotary_vacuum_pump'})
    split_states('rotary_vacuum_pump', 'running', {'false': '', 'true': '_running'})
    held_model('rotary_vacuum_pump', front='south')


def diffusion_pump():
    names = []
    for index in range(4):
        boiling, cold = index % 2, index >= 2
        name = 'diffusion_pump' + ('_on' if boiling else '') + ('_cold' if cold else '')
        names.append(name)
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.box((3, 0, 3), (13, 3, 13), {'*': 'vacuum/enamel', 'n': 'vacuum/heater_on' if boiling else 'vacuum/heater', 'u': 'vacuum/slate'})
        m.round('y', (5, 3, 5), (11, 11, 11), 1, 'vacuum/drum_steel')
        for y in (5, 7, 9):                                  # the cooling water in its coil
            m.bar((4.4, y, 4.4), (11.6, y + 0.8, 11.6), 'copper')
        m.bar((11.6, 3.6, 7.4), (13, 4.8, 8.6), 'steel')     # to the fore pump
        m.round('y', (4.4, 11, 4.4), (11.6, 15, 11.6), 1, 'vacuum/drum_frost' if cold else 'vacuum/drum_glass')
        m.bar((6.6, 15, 6.6), (9.4, 16, 9.4), 'frost' if cold else 'brass')
        m.write()
    states('diffusion_pump', *names)
    held_model('diffusion_pump')


def mcleod_gauge():
    names = []
    for index, high in enumerate((3.4, 6, 9, 12)):
        name = 'mcleod_gauge' + (f'_{index}' if index else '')
        names.append(name)
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.bar((2, 0, 6), (14, 1.6, 12), 'dark_oak')
        m.box((2, 1.6, 10), (14, 16, 11), {'*': 'vacuum/board', 'n': 'vacuum/scale'})
        m.box((3, 4, 6.6), (7, 8.4, 10), GLASS, layer='translucent')   # the bulb that traps the sample
        m.bar((4.2, 1.6, 7.6), (5.8, 4, 9.2), 'steel')
        for x, level in ((4.7, 8.4 + high * 0.3), (9.2, 1.6 + high)):   # closed capillary, open arm
            m.bar((x, 8.4 if x < 5 else 1.6, 8), (x + 0.7, min(15, level), 8.7), 'mercury')
            m.box((x - 0.2, 8.4 if x < 5 else 1.6, 7.8), (x + 0.9, 15.4, 8.9), GLASS, layer='translucent')
        m.bar((11.4, 1.6, 7), (13.4, 4.6, 9.6), 'mercury')              # the reservoir one lifts
        m.write()
    states('mcleod_gauge', *names)
    held_model('mcleod_gauge')


def xray_apparatus():
    for name, tube in (('xray_apparatus', None), ('xray_apparatus_tube', 'cold'), ('xray_apparatus_on', 'on')):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.box((0, 0, 0), (16, 7, 16), {'*': 'vacuum/enamel', 'n': 'vacuum/xray_panel', 'u': 'vacuum/slate'})
        for x in (1, 13):
            m.bar((x, 7, 7), (x + 2, 11, 9), 'porcelain')
            m.bar((x + 0.3, 11, 7.3), (x + 1.7, 13.4, 8.7), 'brass')
        if tube:
            glass, light = (HOT, 6) if tube == 'on' else (GLASS, 0)
            m.bar((2.6, 11.7, 7.6), (6, 12.5, 8.4), 'copper')            # the target on its stem, face cut slanting
            m.bar((6, 11, 7), (7.4, 13.2, 9), 'dark_iron')
            m.bar((9.4, 11.6, 7.5), (13, 12.6, 8.5), 'nickel')
            m.bar((9, 11.4, 7.3), (9.6, 12.8, 8.7), 'glow' if light else 'steel', glow=2 * light)
            m.box((5, 9, 5), (11, 15.4, 11), glass, glow=light, shade=not light, layer='translucent')
            for a, b in (((3, 11, 7), (5, 13.4, 9)), ((11, 11, 7), (13, 13.4, 9))):
                m.box(a, b, glass, glow=light, shade=not light, layer='translucent')
        m.write()
    states('xray_apparatus', 'xray_apparatus', 'xray_apparatus_tube', 'xray_apparatus_on', 'xray_apparatus_on')
    held_model('xray_apparatus', 'xray_apparatus_tube')


def fluoroscope():
    for name, lit in (('fluoroscope', False), ('fluoroscope_on', True)):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        for x in (1, 13):
            m.bar((x, 0, 5), (x + 2, 1, 11), 'dark_oak')
            m.bar((x + 0.5, 1, 7.4), (x + 1.5, 16, 8.6), 'dark_oak')
        m.bar((2.5, 15, 7), (13.5, 16, 9), 'dark_oak')
        m.bar((2.5, 3, 7), (13.5, 4, 9), 'dark_oak')
        m.box((2.5, 4, 7.6), (13.5, 15, 8.4), {'*': 'vacuum/board', 'n': 'vacuum/screen_on' if lit else 'vacuum/screen', 's': 'vacuum/board'},
              glow=10 if lit else 0)
        m.bar((7, 2, 9), (9, 3, 11), 'brass')                            # the hook for what is to be looked into
        m.write()
    states('fluoroscope', 'fluoroscope', 'fluoroscope_on', 'fluoroscope_on', 'fluoroscope_on')
    held_model('fluoroscope')


def lamps():
    for lamp, wide in (('tungsten_lamp', 0), ('gas_filled_lamp', 1)):
        for suffix, light in (('', 0), ('_dim', 7), ('_on', 15)):
            m = Model(lamp + suffix, base='vacuum/x', particle='vacuum/enamel')
            for a, b in (((4, 0, 4), (12, 1, 12)), ((5, 1, 5), (11, 3, 11)), ((6, 3, 6), (10, 5, 10))):
                m.bar(a, b, 'brass' if a[1] == 3 else 'porcelain')
            m.bar((7.5, 5, 7.5), (8.5, 8, 8.5), 'sight_glass')
            wire = 'vacuum/' + ('coil' if wide else 'cage') + ('_on' if light else '')
            for angle in (45, -45):
                m.box((4, 5, 8), (12, 13, 8), wire, only='ns', rot=('y', angle, (8, 8, 8)), glow=light, shade=False, layer='cutout')
            glass, w = HOT if light == 15 else GLASS, wide
            for a, b in (((6, 5, 6), (10, 6.5, 10)), ((4.5 - w, 6.5, 4.5 - w), (11.5 + w, 13 + w, 11.5 + w)), ((6, 13 + w, 6), (10, 14 + w, 10))):
                m.box(a, b, glass, glow=light // 3, shade=not light, layer='translucent')
            if wide:
                m.bar((7.5, 15, 7.5), (8.5, 16, 8.5), 'sight_glass')
            m.write()
        block_states(lamp, {f'level={level}': lamp + ('' if level == 0 else '_dim' if level < 8 else '_on') for level in range(16)})
        held_model(lamp)
    for name, light in (('fluorescent_lamp', 0), ('fluorescent_lamp_on', 15)):
        m = Model(name, base='vacuum/x', particle='vacuum/enamel')
        m.box((0, 0, 6), (16, 1.6, 10), 'vacuum/enamel')
        for x in (0.4, 14.2):
            m.bar((x, 1.6, 6.6), (x + 1.4, 4.8, 9.4), 'porcelain')
        m.box((1.8, 2.2, 7), (14.2, 4.2, 9), 'vacuum/tube_on' if light else 'vacuum/tube', glow=light, shade=not light)
        m.write()
    block_states('fluorescent_lamp', {f'level={level}': 'fluorescent_lamp_on' if level else 'fluorescent_lamp' for level in range(16)})
    held_model('fluorescent_lamp')


def emit():
    for build in (sintering_bottle, swaging_machine, valve_bench, exhaust_bench, rotary_pump, diffusion_pump, mcleod_gauge, xray_apparatus,
                  fluoroscope, lamps):
        build()

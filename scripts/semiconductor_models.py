"""Block models of the semiconductor works (com.trtr.semiconductor). Emitted by generate_x_semiconductor_data.py, painted by
paint_semiconductor_textures.py.

Coordinates are pixels, x east, y up, z south. LabBlock and MachineBlock point away from the player, so the operator side is
south; the silicon rectifier and the solar panel face the player (north). Shared sheets lie in block/semi/.
"""
from model_kit.boxes import Model, block_states, held_model

ENAMEL = {'*': 'semi/enamel', 'u': 'semi/enamel_top', 'd': 'semi/enamel_dark'}
DARK = {'*': 'semi/enamel_dark', 'u': 'semi/enamel_dark', 'd': 'semi/enamel_dark'}
CASTING = {'*': 'semi/casting', 'u': 'semi/casting', 'd': 'semi/casting'}
LAMINATED = {'*': 'grid/laminations', 'e': 'grid/sheet', 'w': 'grid/sheet'}
BOTH = [(fitted, running) for fitted in (False, True) for running in (False, True)]


def name_of(base, fitted, running):
    return base + ('_loaded' if fitted else '') + ('_running' if running else '')


def lab(base, build):
    """One model for each of the four looks: with or without something in it, at work or idle."""
    for fitted, running in BOTH:
        m = Model(name_of(base, fitted, running), base=base, particle='semi/enamel')
        build(m, fitted, running)
        m.write()
    block_states(base, {f'fitted={str(fitted).lower()},running={str(running).lower()}': name_of(base, fitted, running) for fitted, running in BOTH})
    held_model(base, front='south')


def glass(m, a, b, skip='', sheet='semi/quartz'):
    m.box(a, b, {'*': sheet, 'u': 'semi/quartz_top', 'd': 'semi/quartz_top'}, skip=skip, layer='translucent')


def knobs(m, a, b):
    """A slanted-looking control box: dials and two knobs on its south face."""
    m.box(a, b, {**ENAMEL, 's': ('semi/dials', (0, 0, 16, 8))})


def bed(m, fitted, running):
    # A jacketed steel drum: silicon in the bottom over a grate, a sight hole, a condenser of copper pipe at the side.
    m.box((1, 0, 1), (15, 2, 15), DARK)
    m.round('y', (2, 2, 2), (12, 13, 12), 2, {**CASTING, 's': 'semi/casting'})
    for y in (4, 11):
        m.box((1.5, y, 1.5), (12.5, y + 1, 12.5), '~steel')
    m.box((3.5, 13, 3.5), (10.5, 14, 10.5), '~steel')
    m.bar((6, 14, 6), (8, 16, 8), 'steel')
    m.bar((6, 14, 0), (8, 16, 6), 'steel')
    m.box((4.5, 5.5, 12), (9.5, 10.5, 13.2), {'s': 'semi/sight' + ('_running' if running else ''), '*': '~dark_iron'}, glow=10 if running else 0)
    for y in (3, 5.5, 8, 10.5):
        m.bar((12.6, y, 4), (15, y + 1, 5), 'copper')
        m.bar((14, y, 5), (15, y + 1, 12), 'copper')
        m.bar((12.6, y, 11), (15, y + 1, 12), 'copper')
    m.bar((14, 2, 4), (15, 11.5, 5), 'copper')
    glass(m, (12.4, 0.5, 12.4), (15.4, 3.5, 15.4))
    if fitted:
        m.box((5, 14, 9), (9, 14.6, 10), '~graphite')
    knobs(m, (1, 2, 12.5), (4, 6, 14.5))


def column(m, fitted, running):
    # The pot of the still: a glass flask in a quilted heating mantle, its neck going up, a side arm to the receiver in front.
    m.box((2, 0, 2), (14, 1, 14), DARK)
    for x, z in ((3, 3), (12, 3), (3, 12), (12, 12)):
        m.bar((x, 1, z), (x + 1, 3, z + 1), 'dark_iron')
    m.round('y', (2.5, 3, 2.5), (13.5, 7, 13.5), 2, {'*': 'semi/mantle' + ('_running' if running else ''), 'u': 'semi/mantle', 'd': 'semi/mantle'})
    if fitted:
        m.round('y', (4, 5, 4), (12, 9.5, 12), 1.5, {'*': 'semi/chloride', 'u': 'semi/chloride'}, layer='translucent')
    glass(m, (3.5, 6, 3.5), (12.5, 11, 12.5), skip='d')
    glass(m, (5, 11, 5), (11, 13, 11), skip='d')
    glass(m, (6, 13, 6), (10, 16, 10), skip='d')
    m.box((5.5, 15, 5.5), (10.5, 16, 10.5), '~brass')
    glass(m, (7.4, 12.5, 11), (8.6, 13.7, 15))
    glass(m, (7.4, 7, 13.8), (8.6, 12.5, 15))
    glass(m, (6, 1, 12.2), (10, 7, 15.8))
    if running:
        m.box((6.4, 1.2, 12.6), (9.6, 3.5, 15.4), 'semi/chloride', layer='translucent')


def section():
    m = Model('column_section', particle='semi/rings')
    m.box((6, 0, 6), (10, 16, 10), {'*': 'semi/rings', 'u': 'semi/rings', 'd': 'semi/rings'}, layer='cutout')
    glass(m, (5, 1, 5), (11, 15, 11))
    for y in (0, 15):
        m.box((4.5, y, 4.5), (11.5, y + 1, 11.5), '~brass')
    m.write()
    block_states('column_section', {'': 'column_section'}, facing=False)
    held_model('column_section')


def siemens(m, fitted, running):
    # Two rods bridged at the top, standing on water-cooled electrodes under a quartz bell; the thicker the rods, the nearer done.
    m.box((0, 0, 0), (16, 3, 16), DARK)
    m.round('y', (1.5, 3, 1.5), (14.5, 4, 14.5), 2, '~steel')
    rod = 'semi/rod_hot' if running else 'semi/silicon'
    light = {'glow': 15, 'shade': False} if running else {}
    r = 1.6 if fitted else 0.7
    for x in (5, 11):
        m.box((x - 1.5, 4, 6.5), (x + 1.5, 5, 9.5), '~copper')
        m.box((x - r, 5, 8 - r), (x + r, 13, 8 + r), rod, **light)
        m.bar((x - 0.5, 0.5, 0), (x + 0.5, 1.5, 1), 'copper')
    m.box((5 - r, 12, 8 - r), (11 + r, 12 + 2 * r, 8 + r), rod, **light)
    glass(m, (2, 4, 2), (14, 15, 14), skip='d')
    glass(m, (4, 15, 4), (12, 16, 12), skip='d')
    m.bar((7, 1, 0), (9, 3, 2), 'steel')
    knobs(m, (10, 0.5, 15), (15, 2.8, 16))


def zone(m, fitted, running):
    # A long quartz tube on two brass stands; the ring heater rides along it on a lead screw.
    m.box((0, 0, 2), (16, 3, 14), ENAMEL)
    for x in (0.5, 14):
        m.bar((x, 3, 6), (x + 1.5, 6, 11), 'brass')
        m.box((x, 5.5, 4.5), (x + 1.5, 12.5, 11.5), '~brass')
    m.bar((0, 4, 12), (16, 5, 13), 'steel')
    m.bar((5, 3.6, 11.4), (9, 5.6, 13.6), 'brass')
    if fitted:
        m.box((2, 7.5, 6.8), (14, 8.2, 9.2), '~graphite')
        m.box((2.5, 8.2, 7), (13.5, 10, 9), 'semi/germanium')
        if running:
            m.box((5.6, 8, 6.9), (8.4, 10.1, 9.1), 'semi/rod_hot', glow=15, shade=False)
    glass(m, (0, 6, 5), (16, 12, 11))
    ring = 'semi/coil_hot' if running else '~copper'
    for x in (5, 6.8, 8.6):
        for a, b in (((x, 4.8, 4), (x + 0.9, 5.7, 12)), ((x, 12.3, 4), (x + 0.9, 13.2, 12)), ((x, 5.7, 3.8), (x + 0.9, 12.3, 4.7)), ((x, 5.7, 11.3), (x + 0.9, 12.3, 12.2))):
            m.box(a, b, ring, glow=9 if running else 0)
    knobs(m, (11, 1, 13.5), (15.5, 3.4, 15))


def puller(m, fitted, running):
    # Below, a steel chamber with a window: crucible and heater. Above, a glass column, and the head that turns the seed and lifts it.
    m.box((1, 0, 1), (15, 1, 15), DARK)
    m.round('y', (2, 1, 2), (14, 8, 14), 2, CASTING)
    m.box((1.8, 7, 1.8), (14.2, 8, 14.2), '~steel')
    window = 'semi/melt' if running else 'semi/sight'
    m.box((5, 2.5, 13.6), (11, 6.5, 14.4), {'s': window, '*': '~dark_iron'}, glow=13 if running else 0)
    m.box((7.6, 8, 7.6), (8.4, 14, 8.4), '~steel')
    if fitted:
        m.box((6.6, 9.5, 6.6), (9.4, 11.5, 9.4), 'semi/silicon')
        m.box((6.1, 8, 6.1), (9.9, 9.5, 9.9), 'semi/silicon')
    glass(m, (5, 8, 5), (11, 13, 11), skip='ud')
    m.box((4, 13, 4), (12, 14, 12), '~steel')
    m.box((5, 14, 5), (11, 16, 11), ENAMEL)
    m.bar((12, 8, 7), (13, 16, 8), 'steel')
    m.bar((11, 14.5, 6.5), (13.5, 15.5, 8.5), 'brass')
    knobs(m, (11.5, 1, 11.5), (16, 5, 16))


def saw():
    # A gang of thin steel blades under tension in a frame that runs back and forth over the crystal.
    for running in (False, True):
        m = Model('wafer_saw' + ('_running' if running else ''), base='wafer_saw', particle='semi/casting')
        m.box((1, 0, 1), (15, 5, 15), CASTING)
        m.box((0, 5, 0), (16, 6, 16), {'*': '~iron', 'u': 'semi/table'})
        m.box((5.5, 6, 6), (10.5, 7, 10), '~graphite')
        m.box((6, 7, 6.5), (10, 9.5, 9.5), 'semi/silicon')
        for x in (1, 13.5):
            m.bar((x, 6, 6.5), (x + 1.5, 13, 9.5), 'dark_iron')
        m.bar((1, 13, 6.5), (15, 14.5, 9.5), 'dark_iron')

        def frame(z):
            for x in (4.2, 11):
                m.bar((x, 9, 2 + z), (x + 0.8, 10.5, 14 + z), 'steel')
            for end in (2, 13):
                m.bar((4.2, 9, end + z), (11.8, 10.5, end + 1 + z), 'steel')
            for x in (5.6, 6.6, 7.6, 8.6, 9.6):
                m.box((x, 8.6, 3 + z), (x + 0.3, 10.2, 13 + z), '~aluminium')
        frame(-1.5 if running else 0)
        if running:
            with m.ghost():
                frame(1.5)
        m.bar((7, 10.5, 7), (9, 13, 9), 'steel')
        m.write()
    block_states('wafer_saw', {'running=false': 'wafer_saw', 'running=true': 'wafer_saw_running'})
    held_model('wafer_saw', front='south')


def furnace(m, fitted, running):
    # An enamelled box with the quartz tube through it, open to the operator; a row of heater terminals along the top.
    m.box((0, 0, 1), (16, 3, 14), DARK)
    m.box((0, 3, 1), (16, 14, 14), {**ENAMEL, 's': 'front', 'n': 'front'})
    m.box((1, 14, 3), (15, 15, 12), {'*': 'semi/vent', 'u': 'semi/vent'})
    m.box((4, 5, 14), (12, 13, 15), {'s': 'collar', '*': '~porcelain'})
    m.box((5.5, 6.5, 14.8), (10.5, 11.5, 15.1), {'s': 'mouth' + ('_running' if running else '')}, glow=12 if running else 0)
    if fitted:
        for x in (6.4, 7.4, 8.4, 9.4):
            m.box((x - 0.15, 7.2, 14.9), (x + 0.15, 9.8, 15.5), 'semi/silicon')
        m.box((6, 6.8, 14.9), (10, 7.2, 15.5), 'semi/quartz_top')
    glass(m, (5, 6, 15), (11, 12, 16), skip='n')
    m.bar((7, 8, 0), (9, 10, 1), 'steel')
    knobs(m, (12.4, 4, 14), (15.6, 8, 14.6))


def sink(m, fitted, running):
    # A fume cupboard: lead-lined basin, back and sides of enamel, a sash half drawn, and a duct up out of the roof.
    m.box((0, 0, 0), (16, 6, 15), {**ENAMEL, 's': 'front'})
    m.tank((0, 6, 0), (16, 8.5, 15), 1.5, {'*': '~lead'}, 'semi/liner', '~lead', floor=0.5)
    if fitted:
        m.box((1.5, 7.4, 1.5), (14.5, 7.6, 13.5), {'u': 'semi/bath'}, only='u', layer='translucent')
    m.box((0, 8.5, 0), (16, 15, 1), ENAMEL)
    m.box((0, 8.5, 1), (1, 15, 14), ENAMEL)
    m.box((15, 8.5, 1), (16, 15, 14), ENAMEL)
    m.box((0, 14, 0), (16, 15, 15), ENAMEL)
    m.bar((5, 15, 4), (11, 16, 10), 'lead')
    glass(m, (1, 11, 13.6), (15, 14, 14.2))
    m.bar((1, 10.4, 13.4), (15, 11, 14.4), 'steel')
    m.box((11.5, 8.5, 2), (12.5, 11.5, 3), '~brass')
    m.box((11.5, 11, 3), (12.5, 11.8, 5.5), '~brass')
    m.box((2, 13.4, 5), (14, 14, 8), 'semi/lamp' + ('_running' if running else ''), glow=14 if running else 0)


def bench(m, fitted, running):
    # Filtered air blows level out of the whole back wall, over the table, at the worker.
    m.box((0, 0, 1), (16, 7, 15), {**ENAMEL, 's': 'front'})
    m.box((0, 7, 1), (16, 8, 15), {'*': '~aluminium', 'u': 'semi/table'})
    m.box((0, 8, 1), (16, 16, 4), {**ENAMEL, 's': 'semi/filter' + ('_running' if running else '')})
    m.box((0, 14.5, 4), (16, 16, 12), ENAMEL)
    m.box((2, 14, 6), (14, 14.5, 9), 'semi/lamp' + ('_running' if running else ''), glow=14 if running else 0)
    for x in (0, 15.4):
        glass(m, (x, 8, 4), (x + 0.6, 14.5, 13))
    m.box((10, 8, 8), (13, 8.6, 11), '~brass')  # a little microscope
    m.box((11, 8.6, 10), (12, 12, 11), '~ebony')
    m.box((10.8, 11, 7.6), (12.2, 12.4, 10.6), '~ebony')
    m.box((11.1, 9.6, 8), (11.9, 11, 8.8), '~brass')
    if fitted:
        m.box((3, 8, 7), (8, 8.4, 12), '~aluminium')
        m.box((3.6, 8.4, 7.6), (7.4, 8.6, 11.4), 'semi/silicon')
        m.box((8.4, 8, 6), (9.4, 9.6, 7), 'semi/quartz_top')


def aligner(m, fitted, running):
    # A slab of granite, a stage that moves by hair's breadths, a pair of eyepieces, and the lamp house overhead.
    m.box((1, 0, 1), (15, 6, 15), {'*': 'semi/granite', 'u': 'semi/granite', 'd': 'semi/granite'})
    m.round('y', (4, 6, 5), (12, 7, 13), 1.5, '~steel')
    m.bar((2, 6, 8), (4, 7.2, 10), 'brass')
    m.bar((12, 6, 8), (14, 7.2, 10), 'brass')
    if fitted:
        m.round('y', (5, 7, 6), (11, 7.3, 12), 1.5, 'semi/silicon')
    m.box((4.5, 7.8, 5.5), (11.5, 8.1, 12.5), {'u': 'plate', 'd': 'plate', '*': 'semi/quartz_top'})
    m.box((5, 6, 1), (11, 15, 4), ENAMEL)
    m.box((4.5, 11, 4), (11.5, 16, 12), {**ENAMEL, 'd': '~dark_iron'})
    m.box((6, 10, 7), (10, 11, 11), '~ebony')
    if running:
        m.box((5.5, 8.1, 6.5), (10.5, 10, 11.5), 'beam', skip='ud', glow=15, shade=False, layer='translucent')
    for x in (5.2, 8.8):
        m.box((x, 11.6, 12), (x + 2, 13.4, 14.5), {'*': '~ebony', 's': 'semi/sight'})


def filter_unit(m, fitted, running):
    side = {'*': 'semi/enamel', 'u': 'semi/enamel_top', 'd': 'semi/enamel_dark', 'n': 'semi/vent'}
    face = 'semi/filter' + ('_running' if running else '') if fitted else 'semi/filter_empty'
    m.box((0, 0, 0), (16, 16, 16), {**side, 's': face})


def rectifier():
    """Four studs on finned copper coolers in place of the bulb; the coil behind is that of the mercury rectifier."""
    for look in range(3):
        m = Model('silicon_rectifier' + ('', '_few', '_many')[look], particle='grid/laminations')
        m.box((4, 0.5, 9), (12, 3, 16), LAMINATED)
        m.box((4, 10.5, 9), (12, 13, 16), LAMINATED)
        m.box((4, 3, 9), (12, 10.5, 12), LAMINATED, skip='ud')
        for x in (2, 12):
            m.box((x, 0, 12), (x + 2, 0.5, 14), '~dark_iron')
        for y in (3, 9.7):
            m.box((2, y, 7.5), (14, y + 0.8, 13.5), 'grid/cheek')
        if look == 0:
            m.box((3.4, 3.8, 8.6), (12.6, 9.7, 12.4), 'grid/cheek', skip='ud')
        else:
            out = 0.7 if look == 1 else 1.3
            x = 1.4 + out
            m.box((4 - x + 0.4, 3.8, 8.8 - out), (12 + x - 0.4, 9.7, 12.2 + out), 'grid/winding_few' if look == 1 else 'grid/winding_many', skip='ud')
        m.box((1, 0, 0.5), (15, 1, 6.5), '~dark_iron')
        m.box((2, 1, 1), (14, 2, 6), '~porcelain')
        for x in (3, 9):
            for y in (2.5, 8):
                for fin in range(4):
                    m.box((x - 0.5, y + fin * 1.1, 1.2), (x + 4.5, y + fin * 1.1 + 0.4, 6), '~aluminium')
                m.box((x + 1, y, 2.6), (x + 3, y + 3.8, 4.6), '~copper')
                m.box((x + 1.2, y + 1, 0.6), (x + 2.8, y + 2.8, 2.6), '~brass')
                m.box((x + 1.7, y + 1.5, 0), (x + 2.3, y + 2.3, 0.6), '~porcelain')
        for x in (1.6, 13.6):
            m.bar((x, 2, 3), (x + 0.8, 13, 3.8), 'copper')
            m.bar((x, 12.2, 3.8), (x + 0.8, 13, 9), 'copper')
        m.write()
    block_states('silicon_rectifier', {f'fill={look},running={running}': 'silicon_rectifier' + suffix
                                       for look, suffix in enumerate(('', '_few', '_many')) for running in ('false', 'true')})
    held_model('silicon_rectifier')


def solar():
    for fitted in (False, True):
        m = Model('solar_panel' + ('_loaded' if fitted else ''), base='solar_panel', particle='semi/silicon')
        for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
            m.bar((x, 0, z), (x + 2, 2, z + 2), 'aluminium')
        m.box((0, 2, 0), (16, 4, 16), {'u': 'cells' if fitted else 'empty', 'd': 'back', '*': '~aluminium'})
        m.box((6, 1, 6), (10, 2, 10), '~ebony')
        m.write()
    block_states('solar_panel', {'fitted=false': 'solar_panel', 'fitted=true': 'solar_panel_loaded'})
    held_model('solar_panel', 'solar_panel_loaded')


def emit():
    for base, build in {'chlorination_bed': bed, 'rectifying_column': column, 'siemens_reactor': siemens, 'zone_refiner': zone,
                        'crystal_puller': puller, 'diffusion_furnace': furnace, 'etching_sink': sink, 'clean_bench': bench,
                        'mask_aligner': aligner, 'air_filter': filter_unit}.items():
        lab(base, build)
    section()
    saw()
    rectifier()
    solar()
    held_model('siemens_reactor', 'siemens_reactor_loaded', front='south')
    held_model('air_filter', 'air_filter_loaded', front='south')

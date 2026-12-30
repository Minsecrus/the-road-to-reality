"""Block models of the synthesis module: geometry, faces and states. Emitted by generate_m4d_synthesis_data.py,
painted by paint_synthesis_machine_textures.py.

Every device of this module points its outlet away from the player: north is the outlet (a flange where the gas pipe
meets it), south the operator side with doors, gauges and windows.
"""
from trtr_gen import overlay_states
from model_kit.boxes import Model, block_states, held_model


def outlet(m, depth=1, material='iron', texture='part/nozzle'):
    """Flange in the middle of the north side."""
    m.box((5, 5, 0), (11, 11, depth), {'n': texture, '*': '~' + material}, skip='s')


def dial(m, x, y, z, face, pane=0.2):
    """Pressure gauge, 6x6, towards the operator: face picks one of the needle positions; the dial sits behind glass."""
    uv = {0: (0, 0, 6, 6), 1: (6, 0, 12, 6), 2: (0, 6, 6, 12)}[face]
    m.box((x, y, z), (x + 6, y + 6, z + 1), {'s': ('part/gauge', uv), 'n': '~dark_iron', '*': '~brass'})
    m.box((x + 1, y + 1, z + 1 + pane), (x + 5, y + 5, z + 1.05 + pane), ('part/dial_glass', (0, 0, 4, 4)), only='s', layer='translucent')


def furnace_fronts():
    for running in (False, True):
        state, glow = ('_running', 12) if running else ('', 0)
        m = Model('gas_producer' + state, base='gas_producer', particle='side')
        m.box((1, 0, 1), (15, 13, 15), {'s': 'front', 'n': 'back', '*': 'side', 'u': 'top', 'd': 'top'})
        for y in (1.5, 10):
            m.box((0.5, y, 0.5), (15.5, y + 1.5, 15.5), {'*': 'band', 'u': 'band_top', 'd': 'band_top'})
        m.box((0.5, 13, 0.5), (15.5, 14, 15.5), {'*': 'band', 'u': 'top', 'd': 'band_top'})
        m.round('y', (4, 14, 4), (12, 15, 12), 2, {'*': 'hopper', 'u': 'hopper_top'}, skip='d')
        m.bar((6, 15, 6), (10, 16, 10), 'dark_iron')
        m.box((4, 3, 15), (12, 10, 16), {'s': 'door', '*': '~dark_iron'}, skip='n')
        if running:
            m.box((6, 5, 16), (10, 7, 16.02), 'embers', only='s', glow=15, shade=False)
            m.box((5, 0.5, 15), (11, 1.5, 15.02), 'embers', only='s', glow=15, shade=False)
        m.bar((3, 6, 15.5), (4, 8, 16), 'brass')
        m.bar((15, 6, 7), (16, 8, 9), 'copper')
        outlet(m, 1)
        m.write()

        m = Model('ammonia_burner' + state, base='ammonia_burner', particle='side')
        for x in (2, 11):
            m.box((x, 0, 3), (x + 3, 3, 13), 'side')
        m.round('z', (1, 1, 1), (15, 15, 13), 3, {'s': 'front', 'n': 'back', '*': 'side', 'u': 'body_top', 'd': 'body_top'})
        for a, b in (((4, 11, 13), (12, 13, 15)), ((4, 3, 13), (12, 5, 15)), ((3, 4, 13), (5, 12, 15)), ((11, 4, 13), (13, 12, 15))):
            m.box(a, b, {'s': 'window_ring', '*': '~iron'}, skip='n')
        m.box((5, 5, 13), (11, 11, 13.1), 'gauze' + state, only='s', glow=15 if running else 0, shade=not running)
        m.box((5, 5, 14.5), (11, 11, 14.55), 'window_glass' + state, only='s', glow=6 if running else 0, layer='translucent')
        m.bar((6, 14.5, 5), (10, 16, 9), 'iron')
        outlet(m, 1)
        m.write()

        m = Model('rotary_kiln' + state, base='rotary_kiln', particle='shell')
        m.box((2, 0, 1), (14, 1, 15), {'*': 'bed', 'u': 'bed_top', 'd': 'bed_top'})
        m.round('z', (2, 3, 0), (14, 15, 16), 3, {'s': 'mouth' + state, 'n': 'discharge', '*': 'shell', 'u': 'shell_top', 'd': 'shell_top'})
        for z in (2, 12.5):
            m.round('z', (1.5, 2.5, z), (14.5, 15.5, z + 1.5), 3, {'s': 'tyre', 'n': 'tyre', '*': 'tyre_edge'})
            for x in (2, 11):
                m.bar((x, 1, z - 0.25), (x + 3, 4, z + 1.75), 'steel')
        m.round('z', (1, 2, 7), (15, 16, 9), 3, {'s': 'gear', 'n': 'gear', '*': 'gear_edge', 'u': 'gear_top', 'd': 'gear_top'})
        m.box((0, 1, 6.5), (2, 4, 9.5), {'*': 'gear_edge', 'w': '~dark_iron'})
        m.bar((0, 2, 9.5), (1.5, 3, 14), 'steel')
        if running:
            m.box((5, 6, 16), (11, 12, 16.02), 'flame', only='s', glow=15, shade=False, layer='cutout')
        m.write()

        m = Model('steel_ladle' + state, base='steel_ladle', particle='shell')
        m.tank((2, 1, 2), (14, 13, 14), 2, {'*': 'shell', 'd': 'shell'}, 'brick', 'rim')
        for y in (2.5, 9.5):
            for a, b in (((1.5, y, 1.5), (14.5, y + 1.5, 2)), ((1.5, y, 14), (14.5, y + 1.5, 14.5)), ((1.5, y, 2), (2, y + 1.5, 14)),
                         ((14, y, 2), (14.5, y + 1.5, 14))):
                m.box(a, b, {'*': 'belt', 'u': '~dark_iron', 'd': '~dark_iron'})
        for x in (3, 11):
            m.bar((x, 0, 3), (x + 2, 1, 13), 'dark_iron')
        # Pouring lip on the operator side; trunnions and bail on the other two.
        m.box((6, 11, 14), (10, 12, 16), {'*': '~dark_iron', 'u': 'lip'})
        m.bar((5, 11, 14), (6, 13, 15.5), 'dark_iron')
        m.bar((10, 11, 14), (11, 13, 15.5), 'dark_iron')
        for x in (0, 14):
            m.box((x, 5.5, 6), (x + 2, 9.5, 10), {'*': '~steel', 'e': 'trunnion', 'w': 'trunnion'})
        m.bar((0.25, 9, 7), (1.25, 15, 9), 'dark_iron')
        m.bar((14.75, 9, 7), (15.75, 15, 9), 'dark_iron')
        m.bar((0.25, 14.5, 7), (15.75, 16, 9), 'dark_iron')
        if running:
            m.box((4, 10, 4), (12, 11, 12), 'melt', only='u', glow=15, shade=False)
        m.write()
    for name in ('gas_producer', 'ammonia_burner', 'rotary_kiln', 'steel_ladle'):
        block_states(name, {'running=false': name, 'running=true': name + '_running'})


def towers():
    m = Model('gas_scrubber', particle='side')
    m.round('y', (1, 0, 1), (15, 16, 15), 3, {'*': 'side', 'u': 'top', 'd': 'top'})
    for y in (0, 7, 14):
        m.round('y', (0.5, y, 0.5), (15.5, y + 2 if y != 14 else 16, 15.5), 3.5, {'*': 'ring', 'u': 'ring_top' if y != 14 else 'top', 'd': 'ring_top'})
    outlet(m, 1)
    # Gauge glass with the liquor standing in it, and the drain cock.
    m.bar((7, 2, 15), (9, 3, 16), 'brass')
    m.bar((7, 12.5, 15), (9, 13.5, 16), 'brass')
    m.box((7.5, 3, 15.2), (8.5, 7.5, 15.9), 'part/sight_liquor', skip='u', layer='translucent')
    m.box((7.5, 7.5, 15.2), (8.5, 12.5, 15.9), 'part/sight_glass', skip='d', layer='translucent')
    m.bar((3, 2, 14), (5, 4, 16), 'brass')
    m.bar((2.5, 4, 14.5), (5.5, 5, 15.5), 'red_paint')
    m.write()

    m = Model('stoneware_scrubber', particle='side')
    m.round('y', (2, 0, 2), (14, 16, 14), 3, {'*': 'side', 'u': 'top', 'd': 'top'})
    for y0, y1 in ((0, 1.5), (6.5, 9), (14, 16)):
        m.round('y', (1, y0, 1), (15, y1, 15), 3.5, {'*': 'collar', 'u': 'collar_top' if y1 != 16 else 'top', 'd': 'collar_top'})
    outlet(m, 2, material='stoneware', texture='outlet')
    m.bar((6.5, 2, 14), (9.5, 5, 15), 'stoneware')
    m.bar((7, 2.5, 15), (9, 4.5, 16), 'dark_oak')
    m.bar((7.5, 4.5, 15), (8.5, 6, 16), 'dark_oak')
    m.write()

    m = Model('lead_scrubber', particle='side')
    m.box((2, 0, 2), (14, 16, 14), {'s': 'front', '*': 'side', 'u': 'top', 'd': 'top'})
    for x in (0.5, 13):
        for z in (0.5, 13):
            m.bar((x, 0, z), (x + 2.5, 16, z + 2.5), 'dark_oak')
    for y in (2, 11.5):
        for a, b in (((3, y, 1), (13, y + 2, 2)), ((3, y, 14), (13, y + 2, 15)), ((1, y, 3), (2, y + 2, 13)), ((14, y, 3), (15, y + 2, 13))):
            m.bar(a, b, 'dark_oak')
    outlet(m, 2, material='lead', texture='outlet')
    m.bar((6.5, 5, 14), (9.5, 8, 15), 'lead')
    m.bar((7, 5.5, 15), (9, 7.5, 16), 'lead')
    m.bar((7.5, 7.5, 15), (8.5, 9, 16), 'brass')
    m.write()


def vessels():
    m = Model('shift_converter', particle='side')
    for x in (2, 12):
        for z in (2, 12):
            m.bar((x, 0, z), (x + 2, 3, z + 2), 'dark_iron')
    m.round('y', (2, 2, 2), (14, 13, 14), 3, {'*': 'side', 'u': 'head', 'd': 'bottom'})
    m.round('y', (1, 5, 1), (15, 6.5, 15), 3.5, {'*': 'flange', 'u': 'flange_top', 'd': 'flange_top'})
    m.round('y', (1, 6.7, 1), (15, 8.2, 15), 3.5, {'*': 'flange', 'u': 'flange_top', 'd': 'flange_top'})
    m.round('y', (4, 13, 4), (12, 14.5, 12), 2, {'*': 'side', 'u': 'head'}, skip='d')
    m.bar((6.5, 14.5, 6.5), (9.5, 16, 9.5), 'dark_iron')
    m.round('z', (5, 8, 13.5), (11, 13, 15), 1, {'s': 'port', '*': '~brass'}, skip='n')
    m.box((6, 9, 15.05), (10, 12, 15.1), ('part/dial_glass', (0, 0, 4, 3)), only='s', layer='translucent')
    m.bar((14, 9, 7), (16, 11, 9), 'copper')  # feed water
    outlet(m, 2)
    m.write()
    # The catalyst seen through the sight port (docs/033, `fitted`): laid over the port, behind its glass.
    m = Model('shift_converter_catalyst', base='shift_converter', particle='side')
    m.box((6, 9, 15.02), (10, 12, 15.03), ('look/catalyst', (0, 0, 4, 3)), only='s')
    m.write()

    for fitted in (True, False):  # without a catalyst the plug in the head is out and the charging hole stands open
        m = Model('ammonia_converter' + ('' if fitted else '_open'), base='ammonia_converter', particle='side')
        m.round('y', (1, 0, 1), (15, 2, 15), 4, {'*': 'flange', 'u': 'flange_top', 'd': 'flange_top'})
        m.round('y', (2, 1, 2), (14, 13, 14), 3, 'side')
        m.round('y', (1, 11, 1), (15, 14, 15), 4, {'*': 'flange', 'u': 'flange_top', 'd': 'flange_top'})
        m.round('y', (4, 14, 4), (12, 15, 12), 2, {'*': 'flange', 'u': 'head'}, skip='d')
        if fitted:
            m.bar((6.5, 15, 6.5), (9.5, 16, 9.5), 'steel')
        else:
            m.box((6.5, 15, 6.5), (9.5, 15.02, 9.5), ('look/hatch_dark', (0, 0, 3, 3)), only='u')
            m.bar((10, 15, 3.5), (13, 16, 6.5), 'steel')  # the plug, set down on the head
        for x, z in ((6, 1.5), (9, 1.5), (6, 13.5), (9, 13.5), (1.5, 6), (1.5, 9), (13.5, 6), (13.5, 9), (3.5, 3.5), (11.5, 3.5), (3.5, 11.5), (11.5, 11.5)):
            if fitted or (x, z) != (11.5, 3.5):
                m.bar((x, 14, z), (x + 1, 15, z + 1), 'steel')
        dial(m, 5, 4, 14, 1)
        outlet(m, 2)
        m.write()

    m = Model('bayer_digester', particle='side')
    for x in (3, 11):
        for z in (3, 11):
            m.bar((x, 0, z), (x + 2, 2, z + 2), 'iron')
    m.round('y', (1, 1, 1), (15, 12, 15), 4, {'s': 'front', '*': 'side', 'u': 'dome', 'd': 'dome'})
    m.round('y', (2, 12, 2), (14, 13.5, 14), 4, {'*': 'lap', 'u': 'dome'}, skip='d')
    m.round('y', (4, 13.5, 4), (12, 14.5, 12), 2, {'*': 'lap', 'u': 'manhole'}, skip='d')
    m.bar((5, 14.5, 7.5), (11, 15.2, 8.5), 'dark_iron')
    m.bar((7.5, 14.5, 7), (8.5, 16, 9), 'steel')
    m.bar((11.5, 13.5, 11), (12.5, 15.5, 12), 'brass')  # safety valve
    m.bar((11, 15.5, 10.5), (13, 16, 12.5), 'red_paint')
    dial(m, 5, 5, 14.75, 0)
    outlet(m, 1.5)
    m.bar((7.5, 11, 0.5), (8.5, 13, 1.5), 'brass')
    m.bar((6, 13, 0.5), (10, 14, 1.5), 'red_paint')
    m.write()

    for running in (False, True):
        condenser(running)
    block_states('ammonia_condenser', {'running=false': 'ammonia_condenser', 'running=true': 'ammonia_condenser_running'}, facing=False)


def condenser(running):
    """Refrigerated, the whole coil frosts over; otherwise only the first turns sweat cold."""
    m = Model('ammonia_condenser' + ('_running' if running else ''), base='ammonia_condenser', particle='frame')
    m.box((0, 0, 0), (16, 1.5, 16), {'*': 'frame', 'u': 'tray', 'd': 'frame_top'})
    m.box((0, 14.5, 0), (16, 16, 16), {'*': 'frame', 'u': 'frame_top', 'd': 'frame_top'})
    for x in (0, 14):
        for z in (0, 14):
            m.bar((x, 1.5, z), (x + 2, 14.5, z + 2), 'dark_iron')
    m.box((5, 1.5, 5), (11, 14.5, 11), 'core')
    for i, y in enumerate((2, 4.1, 6.2, 8.3, 10.4, 12.5)):
        pipe = 'frost' if running or i < 2 else 'copper'
        for a, b in (((2, y, 1), (14, y + 1.5, 2.5)), ((2, y, 13.5), (14, y + 1.5, 15)), ((1, y, 2), (2.5, y + 1.5, 14)), ((13.5, y, 2), (15, y + 1.5, 14))):
            m.bar(a, b, pipe)
        if running and i == 2:  # ice bridging the first cold turn
            for a, b in (((4, 5.6, 0.9), (6, 6.2, 1.5)), ((9, 5.6, 14.5), (12, 6.2, 15.1)), ((0.9, 5.6, 8), (1.5, 6.2, 11)), ((14.5, 5.6, 4), (15.1, 6.2, 6))):
                m.bar(a, b, 'frost')
    m.write()


def compressor(running=False):
    """running: the crosshead at the cylinder end of its stroke, after-images back to the crank; the flywheel a disc."""
    m = Model('gas_compressor' + ('_running' if running else ''), base='gas_compressor', particle='base')
    m.box((0, 0, 0), (16, 2, 16), {'*': 'base', 'u': 'base_top', 'd': 'base_top'})
    # Finned cylinder to the outlet, piston rod, crank disc, crankshaft in two bearings, open flywheel on the east side.
    m.round('z', (4, 4, 1), (10, 10, 7), 1, {'n': 'cylinder_end', 's': 'cylinder_end', '*': 'cylinder', 'u': 'cylinder', 'd': 'cylinder'})
    for z in (1.5, 3, 4.5, 6):
        m.round('z', (3, 3, z), (11, 11, z + 0.75), 1.5, {'n': 'fin', 's': 'fin', '*': '~dark_iron'})
    m.bar((5, 2, 2), (9, 4, 6), 'dark_iron')
    m.box((5, 5, 0), (11, 11, 1), {'n': 'part/nozzle', '*': '~iron'}, skip='s')
    m.bar((6.5, 6.5, 7), (7.5, 7.5, 11), 'steel')

    def crosshead(z):
        m.bar((5.5, 5.75, z), (8.5, 8.25, z + 1.4), 'brass')

    if running:
        crosshead(6.9)
        m.bar((6.3, 6.6, 9), (7.7, 11, 12), 'steel')
        with m.ghost():
            crosshead(8)
            m.round('x', (5.9, 5, 8), (8.1, 11, 14), 1.75, '~steel')  # the circle the crank sweeps
        with m.ghost(faint=True):
            crosshead(9.1)
    else:
        crosshead(8.4)
        m.bar((6, 6, 9.8), (8, 8.9, 12.5), 'steel')
    for x in (3, 10):
        m.bar((x, 2, 9.5), (x + 2, 9, 12.5), 'dark_iron')
        m.bar((x - 0.25, 7.5, 9.75), (x + 2.25, 9.5, 12.25), 'brass')
    m.bar((0, 7, 10), (16, 9, 12), 'steel')
    centre = (13.5, 8, 11)
    for turn in (None, ('x', 45, centre)):
        for a, b in (((12.5, 12, 8.9), (14.5, 13, 13.1)), ((12.5, 3, 8.9), (14.5, 4, 13.1)), ((12.5, 5.9, 6), (14.5, 10.1, 7)), ((12.5, 5.9, 15), (14.5, 10.1, 16))):
            m.bar(a, b, 'dark_iron', rot=turn)
    if running:  # the arms run together into a disc
        m.box((13.3, 3.5, 6.5), (13.7, 12.5, 15.5), {'*': ('look/spin_arms', (1, 1, 15, 15))}, only='ew', layer='cutout')
        with m.ghost():
            m.round('x', (12.3, 2.6, 5.6), (14.7, 13.4, 16), 3, '~dark_iron')
    else:
        m.bar((13, 4, 10.5), (14, 12, 11.5), 'iron')
        m.bar((13, 7.5, 7), (14, 8.5, 15), 'iron')
    m.bar((12, 6.5, 9.5), (15, 9.5, 12.5), 'iron')
    m.bar((2.5, 2, 13.5), (3.5, 9, 14.5), 'brass')
    dial(m, 0, 8, 13.5, 2)
    m.write()
    if not running:
        compressor(running=True)
        block_states('gas_compressor', {'running=false': 'gas_compressor', 'running=true': 'gas_compressor_running'})


def pots():
    m = Model('lead_retort', particle='pot')
    for x, z in ((3, 5), (11, 5), (7, 12)):
        m.bar((x, 0, z), (x + 2, 2, z + 2), 'dark_iron')
    m.round('y', (3, 1, 4), (13, 7, 14), 3, {'*': 'pot', 'd': 'pot', 'u': 'rim'})
    m.round('y', (2, 7, 3), (14, 8.2, 15), 3, {'*': 'rim_edge', 'u': 'rim', 'd': 'rim'})
    m.round('y', (3, 8.2, 4), (13, 10, 14), 3, {'*': 'lid', 'u': 'lid_top'}, skip='d')
    m.round('y', (5, 10, 6), (11, 12, 12), 1.5, {'*': 'lid', 'u': 'lid_top'}, skip='d')
    # Swan neck: up from the dome, over, and down into the outlet.
    m.bar((6.5, 12, 7), (9.5, 15.5, 10), 'lead')
    m.bar((6.5, 12.5, 1), (9.5, 15.5, 7), 'lead')
    m.bar((6.5, 10, 1), (9.5, 12.5, 4), 'lead')
    m.bar((6.5, 5, 1), (9.5, 10, 3.5), 'lead')
    m.box((5, 5, 0), (11, 11, 1), {'n': 'outlet', '*': '~lead'})
    m.bar((10, 10, 9), (12, 11.5, 11), 'lead')
    m.bar((10.5, 11.5, 9.5), (11.5, 12.5, 10.5), 'dark_oak')
    m.write()

    m = Model('thermite_pot', particle='pot')
    for x in (1, 13):
        for z in (1, 13):
            m.bar((x, 0, z), (x + 2, 9, z + 2), 'dark_iron')
    for a, b in (((1, 9, 1), (15, 10, 3)), ((1, 9, 13), (15, 10, 15)), ((1, 9, 3), (3, 10, 13)), ((13, 9, 3), (15, 10, 13))):
        m.bar(a, b, 'dark_iron')
    m.round('y', (5, 3, 5), (11, 5, 11), 1, {'*': 'pot', 'd': 'tap_hole'}, skip='u')
    m.round('y', (4, 5, 4), (12, 8, 12), 1, {'*': 'pot', 'd': 'pot'}, skip='u')
    m.tank((3, 8, 3), (13, 15, 13), 1.5, {'*': 'pot', 'd': 'pot'}, 'inside', 'rim', floor=2)
    for a, b in (((2.5, 13.5, 2.5), (13.5, 15, 3)), ((2.5, 13.5, 13), (13.5, 15, 13.5)), ((2.5, 13.5, 3), (3, 15, 13)), ((13, 13.5, 3), (13.5, 15, 13))):
        m.box(a, b, {'*': 'pot', 'u': 'rim', 'd': 'pot'})
    m.bar((7, 2, 7), (9, 3, 9), 'rusty_steel')
    m.write()

    m = Model('tube_furnace', particle='side')
    m.box((0, 0, 3), (16, 12, 13), {'s': 'front', 'n': 'front', '*': 'side', 'u': 'top', 'd': 'side'})
    m.box((0, 12, 4), (16, 14, 12), {'*': 'side', 'u': 'top'}, skip='d')
    m.box((0, 14, 6), (16, 15, 10), {'*': 'side', 'u': 'top'}, skip='d')
    for x in (1, 13):
        m.bar((x, 0, 2), (x + 2, 12, 3), 'dark_iron')
        m.bar((x, 0, 13), (x + 2, 12, 14), 'dark_iron')
    m.round('z', (5, 5, 0), (11, 11, 16), 1, {'s': 'tube_end', 'n': 'tube_end', '*': 'tube', 'u': 'tube_top', 'd': 'tube_top'})
    for z in (1, 13.5):
        m.round('z', (4, 4, z), (12, 12, z + 1.5), 1.5, {'s': 'clamp', 'n': 'clamp', '*': '~dark_iron'})
        m.bar((7, 0, z), (9, 4, z + 1.5), 'dark_iron')
        m.bar((5, 0, z), (11, 1, z + 1.5), 'dark_iron')
    m.write()


STATEFUL = {'gas_producer', 'ammonia_burner', 'rotary_kiln', 'steel_ladle', 'gas_compressor', 'ammonia_condenser', 'ammonia_converter'}


def emit(blocks):
    for build in (furnace_fronts, towers, vessels, compressor, pots):
        build()
    for name in blocks:
        if name not in STATEFUL:
            block_states(name, {'': name})
        held_model(name, front='south')
    block_states('ammonia_converter', {'fitted=true': 'ammonia_converter', 'fitted=false': 'ammonia_converter_open'})
    overlay_states('shift_converter', [({'fitted': 'true'}, 'shift_converter_catalyst')])

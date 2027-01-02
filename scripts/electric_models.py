"""Block models of the electric module: geometry, faces and states. Emitted by generate_m4c_electric_data.py,
painted by paint_electric_machine_textures.py (each texture there is drawn for the boxes given here).

Coordinates are pixels, x east, y up, z south. ElectricBlock faces the player, so north is the operator side, east
the cathode (the operator's left hand) and west the anode. MachineBlock (dynamo, motor, turbine) points away from the
player: there the operator side is south.
"""
from trtr_gen import write
from model_kit.boxes import Model, block_states, held_model


def switchgear():
    wire = Model('overhead_wire', particle='insulator')
    for a, b in (((7, 7, 0), (9, 9, 16)), ((0, 7, 7), (16, 9, 9)), ((7, 7, 7), (9, 16, 9))):
        wire.box(a, b, 'strand', tint=0)
    wire.box((6, 0, 6), (10, 2, 10), {'*': 'insulator', 'u': 'insulator_top', 'd': 'insulator_top'})
    wire.box((5, 2, 5), (11, 4, 11), {'*': 'insulator', 'u': 'insulator_top', 'd': 'insulator_top'})
    wire.box((6, 4, 6), (10, 7, 10), {'*': 'insulator', 'u': 'insulator_top'}, skip='d')
    wire.write()

    bar = Model('busbar', particle='insulator')
    for a, b in (((5, 7, 0), (11, 9, 16)), ((0, 7, 5), (16, 9, 11)), ((6, 9, 7), (10, 16, 9))):
        bar.box(a, b, {'*': 'bar', 'u': 'bar_top', 'd': 'bar_top'}, tint=0)
    bar.box((7, 9, 5), (9, 10, 11), '~steel')  # bolt through the joint
    for a, b in (((5, 0, 5), (11, 2, 11)), ((6, 2, 6), (10, 4, 10)), ((5, 4, 5), (11, 7, 11))):
        bar.box(a, b, {'*': 'insulator', 'u': 'insulator_top', 'd': 'insulator_top'})
    bar.write()

    # In the world both are put together from a core and one arm per connected side: a wire reaches only
    # for what it is linked to. The whole models above stay as the item models.
    core = Model('overhead_wire_core', base='overhead_wire', particle='insulator')
    core.box((7, 7, 7), (9, 9, 9), 'strand', tint=0)
    core.box((6, 0, 6), (10, 2, 10), {'*': 'insulator', 'u': 'insulator_top', 'd': 'insulator_top'})
    core.box((5, 2, 5), (11, 4, 11), {'*': 'insulator', 'u': 'insulator_top', 'd': 'insulator_top'})
    core.box((6, 4, 6), (10, 7, 10), {'*': 'insulator', 'u': 'insulator_top'}, skip='d')
    core.write()
    arm = Model('overhead_wire_arm', base='overhead_wire', particle='insulator')
    arm.box((7, 7, 0), (9, 9, 7), 'strand', tint=0, skip='s')
    arm.write()
    core = Model('busbar_core', base='busbar', particle='insulator')
    core.box((5, 7, 5), (11, 9, 11), {'*': 'bar', 'u': 'bar_top', 'd': 'bar_top'}, tint=0)
    core.box((7, 9, 5), (9, 10, 11), '~steel')
    for a, b in (((5, 0, 5), (11, 2, 11)), ((6, 2, 6), (10, 4, 10)), ((5, 4, 5), (11, 7, 11))):
        core.box(a, b, {'*': 'insulator', 'u': 'insulator_top', 'd': 'insulator_top'})
    core.write()
    arm = Model('busbar_arm', base='busbar', particle='insulator')
    arm.box((5, 7, 0), (11, 9, 5), {'*': 'bar', 'u': 'bar_top', 'd': 'bar_top'}, tint=0, skip='s')
    arm.write()

    for name, opened in (('knife_switch', False), ('knife_switch_open', True)):
        m = Model(name, base='knife_switch', particle='top')
        m.box((1, 0, 1), (15, 4, 15), {'*': 'side', 'u': 'top', 'd': 'side'})
        for z in (2, 12):
            m.bar((5, 4, z), (11, 5, z + 3), 'brass')
            m.bar((6, 5, z), (7, 10, z + 2.9), 'brass')
            m.bar((9, 5, z), (10, 10, z + 2.9), 'brass')
        m.bar((7, 7, 0), (9, 9, 2), 'copper')
        m.bar((7, 7, 15), (9, 9, 16), 'copper')
        hinge = ('x', 45, (8, 8, 13.5)) if opened else None
        m.bar((7.25, 7, 2), (8.75, 9, 14.5), 'copper', rot=hinge)
        m.bar((7.5, 9, 5), (8.5, 10, 9), 'brass', rot=hinge)
        m.bar((6.5, 10, 5.5), (9.5, 13, 8.5), 'ebony', rot=hinge)
        m.write()
    block_states('knife_switch', {'open=false': 'knife_switch', 'open=true': 'knife_switch_open'})

    for name, blown in (('fuse_box', False), ('fuse_box_blown', True)):
        m = Model(name, base='fuse_box', particle='side')
        m.box((1, 0, 2), (15, 5, 14), {'*': 'side', 'u': 'top', 'd': 'side'})
        for x0, x1, end in ((2, 4, 0), (12, 14, 14)):
            m.bar((x0, 5, 5), (x1, 6, 11), 'brass')
            m.bar((x0, 6, 5), (x1, 10, 6), 'brass')
            m.bar((x0, 6, 10), (x1, 10, 11), 'brass')
            m.bar((end, 7, 7), (end + 2, 9, 9), 'copper')
        m.bar((1.5, 6, 6), (4.5, 10, 10), 'brass')
        m.bar((11.5, 6, 6), (14.5, 10, 10), 'brass')
        if blown:
            m.bar((4.5, 7.5, 7.5), (6, 8.5, 8.5), 'steel')
            m.bar((10.5, 7.5, 7.5), (11.5, 8.5, 8.5), 'steel')
            m.bar((8.5, 6, 7.5), (9.5, 6.5, 8.5), 'steel')
        else:
            m.bar((4.5, 7.5, 7.5), (11.5, 8.5, 8.5), 'steel')
        m.box((4.5, 6, 6), (11.5, 10, 10), 'glass_blown' if blown else 'glass', skip='ew', layer='translucent')
        m.write()
    block_states('fuse_box', {'open=false': 'fuse_box', 'open=true': 'fuse_box_blown'})

    for name in ('ammeter', 'voltmeter'):
        m = Model(name, particle='side')
        m.box((1, 0, 4), (15, 2, 14), {'*': 'side', 'u': 'top', 'd': 'top'})
        m.box((2, 2, 5), (14, 14, 13), {'n': 'dial', 's': 'back', '*': 'side', 'u': 'top'}, skip='d')
        for a, b in (((3, 3, 4), (13, 4, 5)), ((3, 12, 4), (13, 13, 5)), ((3, 4, 4), (4, 12, 5)), ((12, 4, 4), (13, 12, 5))):
            m.bar(a, b, 'brass')
        m.box((4, 4, 4.4), (12, 12, 4.5), 'glass', only='n', layer='translucent')
        if name == 'ammeter':  # in the line: heavy copper lugs through the case
            m.bar((0, 7, 8), (2, 9, 10), 'copper')
            m.bar((14, 7, 8), (16, 9, 10), 'copper')
            m.bar((0, 6, 7.5), (1, 10, 10.5), 'brass')
            m.bar((15, 6, 7.5), (16, 10, 10.5), 'brass')
        else:  # across the line: two thin leads from posts on the lid
            for x in (4, 10):
                m.bar((x, 14, 8), (x + 2, 15, 10), 'brass')
                m.bar((x + 0.5, 15, 8.5), (x + 1.5, 16, 9.5), 'ebony')
        m.write()
    m = Model('telegraph', particle='side')
    m.box((1, 0, 1), (15, 3, 15), {'*': 'side', 'u': 'top', 'd': 'side'})
    # Sounder: two silk-wound coils on an iron yoke, the armature bar on its brass post above them.
    for x in (3, 9):
        m.box((x, 4, 9), (x + 4, 8, 13), {'*': 'coil', 'u': '~steel', 'd': '~steel'})
        m.bar((x + 1, 8, 10), (x + 3, 9, 12), 'steel')
    m.bar((3, 3, 9), (13, 4, 13), 'dark_iron')
    m.bar((7, 3, 13), (9, 11, 14), 'brass')
    m.bar((2.5, 10, 10), (13.5, 11, 12), 'steel')
    m.bar((7, 10, 12), (9, 11, 13), 'brass')
    # Key: lever on a trestle, knob towards the operator.
    m.bar((6, 3, 5), (7, 6, 7), 'brass')
    m.bar((9, 3, 5), (10, 6, 7), 'brass')
    m.bar((7, 5, 2), (9, 6, 9), 'brass')
    m.bar((7, 3, 2.5), (9, 4, 4.5), 'brass')
    m.bar((6.5, 6, 1.5), (9.5, 7, 4.5), 'ebony')
    for x in (2, 12):
        m.bar((x, 3, 3), (x + 2, 5, 5), 'brass')
        m.bar((x + 0.5, 5, 3.5), (x + 1.5, 6, 4.5), 'copper')
    m.write()


def lamps():
    for name, light in (('incandescent_lamp', 0), ('incandescent_lamp_dim', 7), ('incandescent_lamp_on', 15), ('air_filled_lamp', 0), ('air_filled_lamp_on', 15)):
        m = Model(name, base='incandescent_lamp', particle='holder')
        m.box((4, 0, 4), (12, 1, 12), {'*': 'holder', 'u': 'holder_top', 'd': 'holder_top'})
        m.box((5, 1, 5), (11, 3, 11), {'*': 'holder', 'u': 'holder_top'}, skip='d')
        m.box((6, 3, 6), (10, 5, 10), {'*': 'socket', 'u': 'socket'}, skip='d')
        # Glass stem and lead-in wires, then the carbon hairpin on two crossed planes.
        m.bar((7.5, 5, 7.5), (8.5, 7, 8.5), 'porcelain')
        filament = 'filament' + ('_dim' if light == 7 else '_on' if light else '')
        for angle in (45, -45):
            m.box((4, 5, 8), (12, 13, 8), filament, only='ns', rot=('y', angle, (8, 8, 8)), glow=light, shade=False, layer='cutout')
        glass = 'glass' + ('_on' if light == 15 else '')
        for a, b, skip in (((6, 5, 6), (10, 6, 10), 'ud'), ((5, 6, 5), (11, 7, 11), 'u'), ((4, 7, 4), (12, 12, 12), ''),
                           ((5, 12, 5), (11, 13, 11), 'd'), ((7, 13, 7), (9, 14, 9), 'd')):
            m.box(a, b, {'*': glass, 'u': glass + '_top', 'd': glass + '_top'}, skip=skip, glow=light // 3, shade=not light,
                  layer='translucent')
        if name.startswith('air'):  # not yet drawn off: the exhaust tube stands open
            m.bar((7.5, 13.5, 7.5), (8.5, 16, 8.5), 'sight_glass')
        m.write()
    for name, light in (('arc_lamp', 0), ('arc_lamp_on', 15)):
        m = Model(name, base='arc_lamp', particle='iron')
        m.box((4, 0, 4), (12, 2, 12), {'*': 'iron', 'u': 'iron_top', 'd': 'iron_top'})
        m.box((3, 2, 3), (13, 3, 13), {'*': 'iron', 'u': 'iron_top', 'd': 'iron_top'})
        m.box((3, 13, 3), (13, 14, 13), {'*': 'iron', 'u': 'iron_top', 'd': 'iron_top'})
        m.box((5, 14, 5), (11, 15, 11), {'*': 'iron', 'u': 'iron_top'}, skip='d')
        m.bar((7, 15, 7), (9, 16, 9), 'dark_iron')
        for x in (3, 12.4):  # thin posts: from the corner they stand right in front of the carbons
            for z in (3, 12.4):
                m.bar((x, 3, z), (x + 0.6, 13, z + 0.6), 'dark_iron')
        for a, b in (((4, 10.5, 3), (12, 11.3, 3.6)), ((4, 10.5, 12.4), (12, 11.3, 13)), ((3, 10.5, 4), (3.6, 11.3, 12)), ((12.4, 10.5, 4), (13, 11.3, 12))):
            m.bar(a, b, 'dark_iron')
        # Carbons in brass clamps, tips a pixel apart.
        m.bar((6.5, 3, 6.5), (9.5, 4, 9.5), 'brass')
        m.bar((6.5, 12, 6.5), (9.5, 13, 9.5), 'brass')
        m.bar((7, 4, 7), (9, 7, 9), 'graphite')
        m.bar((7, 9, 7), (9, 12, 9), 'graphite')
        m.bar((7.5, 7, 7.5), (8.5, 7.5, 8.5), 'graphite')
        m.bar((7.5, 8.5, 7.5), (8.5, 9, 8.5), 'graphite')
        if light:
            m.bar((7, 7.4, 7), (9, 8.6, 9), 'arc', glow=15, shade=False)
            for angle in (45, -45):
                m.box((4, 4, 8), (12, 12, 8), 'flare', only='ns', rot=('y', angle, (8, 8, 8)), glow=15, shade=False, layer='translucent')
        glass = 'glass_on' if light else 'glass'
        m.box((4.5, 3, 4.5), (11.5, 13, 11.5), glass, skip='ud', glow=light // 3, shade=not light, layer='translucent')
        m.write()
    block_states('incandescent_lamp', {f'level={level}': 'incandescent_lamp' + ('' if level == 0 else '_dim' if level < 8 else '_on')
                                       for level in range(16)})
    block_states('air_filled_lamp', {f'level={level}': 'air_filled_lamp_on' if level else 'air_filled_lamp' for level in range(16)})
    block_states('arc_lamp', {f'level={level}': 'arc_lamp_on' if level else 'arc_lamp' for level in range(16)})


def batteries():
    m = Model('voltaic_pile', particle='wood')
    m.box((3, 0, 3), (13, 2, 13), {'*': 'wood', 'u': 'wood', 'd': 'wood'})
    m.round('y', (4, 2, 4), (12, 13, 12), 2, {'*': 'discs', 'u': 'disc_top'}, skip='d')
    for x in (3, 12):
        for z in (3, 12):
            m.bar((x, 2, z), (x + 1, 14, z + 1), 'dark_oak')
    m.box((3, 13, 3), (13, 14, 13), 'wood')
    m.bar((7, 14, 7), (9, 15, 9), 'brass')
    m.bar((7.5, 15, 7.5), (8.5, 16, 8.5), 'copper')
    m.bar((7, 2, 2), (9, 3, 4), 'copper')
    m.write()

    m = Model('daniell_cell', particle='jar')
    m.tank((3, 0, 3), (13, 11, 13), 1, 'jar', 'jar_inside', 'jar_rim')
    for a, b in (((2.5, 9.5, 2.5), (13.5, 11, 3)), ((2.5, 9.5, 13), (13.5, 11, 13.5)), ((2.5, 9.5, 3), (3, 11, 13)), ((13, 9.5, 3), (13.5, 11, 13))):
        m.box(a, b, {'*': 'jar', 'u': 'jar_rim', 'd': 'jar_rim'})
    m.box((4, 8, 4), (12, 9, 12), 'liquor', only='u')
    # Copper plate bent round the wall, porous cup, zinc rod with its brass clamp.
    m.bar((4, 3, 4.5), (4.5, 10.5, 11.5), 'copper')
    m.bar((11.5, 3, 4.5), (12, 10.5, 11.5), 'copper')
    m.bar((4.5, 9, 11.5), (11.5, 10.5, 12), 'copper')
    m.bar((7, 10, 11.5), (9, 14, 12), 'copper')
    m.box((6, 1, 6), (10, 12, 10), {'*': 'cup', 'u': 'cup_top'}, skip='d')
    m.bar((7, 11, 7), (9, 15, 9), 'zinc')
    m.bar((6.5, 14, 6.5), (9.5, 15.5, 9.5), 'brass')
    m.write()

    m = Model('lead_acid_battery', particle='tray')
    m.box((0, 0, 0), (16, 1, 16), 'tray')
    for a, b in (((0, 1, 0), (16, 5, 1)), ((0, 1, 15), (16, 5, 16)), ((0, 1, 1), (1, 5, 15)), ((15, 1, 1), (16, 5, 15))):
        m.box(a, b, 'tray')
    for i, x in enumerate(range(2, 14, 2)):
        m.box((x, 1, 3), (x + 1, 11, 13), {'*': 'plate_positive' if i % 2 else 'plate_negative'})
    m.bar((2, 11, 4), (13, 12, 5), 'lead')
    m.bar((2, 11, 11), (13, 12, 12), 'lead')
    m.box((1, 13, 1), (15, 14, 15), {'*': 'lid', 'u': 'lid_top', 'd': 'lid_top'})
    m.bar((3, 12, 3), (6, 16, 6), 'lead')
    m.bar((10, 12, 3), (13, 16, 6), 'lead')
    m.bar((10.5, 14, 2.5), (13.5, 15, 6.5), 'red_paint')
    m.bar((2.5, 14, 2.5), (6.5, 15, 6.5), 'ebony')
    for x in (3, 7, 11):
        m.bar((x, 14, 10), (x + 2, 15, 12), 'porcelain')
    m.box((1, 1, 1), (15, 13, 15), 'glass', skip='ud', layer='translucent')
    m.write()


def machines():
    # Bipolar dynamo: a horseshoe yoke with its two field coils, the armature between the poles, commutator to the south.
    m = Model('dynamo', particle='frame')
    m.box((1, 0, 0), (15, 2, 16), {'*': 'frame', 'u': 'bed', 'd': 'bed'})
    for x in (1, 12):
        m.box((x, 2, 4), (x + 3, 13, 11), 'frame')
        m.box((x - 0.5, 4, 3.5), (x + 3.5, 11, 11.5), 'field_coil')
    m.box((1, 13, 4), (15, 16, 11), {'*': 'frame', 'u': 'yoke_top', 'd': 'frame'})
    m.bar((7, 15.5, 6), (9, 16, 9), 'steel')
    m.round('z', (4.5, 4.5, 3), (11.5, 11.5, 11.5), 1.5, {'n': 'armature_end', 's': 'armature_end', '*': 'armature', 'u': 'armature_top', 'd': 'armature_top'})
    m.round('z', (6, 6, 11.5), (10, 10, 14), 1, {'n': 'commutator_end', 's': 'commutator_end', '*': 'commutator', 'u': 'commutator_top', 'd': 'commutator_top'})
    m.bar((7, 7, 0), (9, 9, 16), 'steel')
    for z in (0.5, 14):
        m.box((5, 2, z), (11, 6, z + 1.5), 'frame')
        m.box((6, 6, z), (10, 10, z + 1.5), 'bearing')
    for x, inner in ((4, 6), (10, 12)):
        m.bar((x, 7, 12), (inner, 9, 13.5), 'graphite')
    m.bar((3, 2, 12), (4, 9, 13.5), 'brass')
    m.bar((12, 2, 12), (13, 9, 13.5), 'brass')
    m.write()

    m = Model('electric_motor', particle='body')
    for x in (2, 11):
        m.box((x, 0, 3), (x + 3, 3, 13), 'body')
    m.round('z', (2, 2, 3), (14, 14, 13), 3, {'n': 'end', 's': 'end', '*': 'body', 'u': 'body_top', 'd': 'body_top'})
    m.round('z', (3, 3, 1.5), (13, 13, 14.5), 3, {'n': 'end', 's': 'end', '*': 'rim'})
    m.round('z', (6, 6, 0.5), (10, 10, 15.5), 1, {'n': 'hub', 's': 'hub', '*': 'rim'})
    m.bar((7, 7, 0), (9, 9, 16), 'steel')
    m.box((5, 14, 5), (11, 16, 11), {'*': 'box', 'u': 'box_top'}, skip='d')
    m.bar((3.5, 14.5, 6), (5, 15.5, 7), 'copper')
    m.bar((3.5, 14.5, 9), (5, 15.5, 10), 'copper')
    m.write()

    m = Model('water_turbine', particle='side')
    for x in (2, 11):
        m.box((x, 0, 3), (x + 3, 3, 13), 'side')
    m.round('z', (1, 1, 3), (15, 14, 13), 3, {'n': 'volute', 's': 'volute', '*': 'side', 'u': 'top', 'd': 'side'})
    m.box((4, 13, 4), (12, 15, 12), 'side')
    m.box((3, 15, 3), (13, 16, 13), {'*': 'flange', 'u': 'inlet', 'd': 'flange'})
    m.round('z', (5, 5, 1.5), (11, 11, 14.5), 1.5, {'n': 'hub', 's': 'hub', '*': 'flange'})
    m.bar((7, 7, 0), (9, 9, 16), 'steel')
    # Gate ring: the link that turns the guide vanes, with its hand wheel.
    m.bar((12, 9, 13), (13, 13, 14), 'brass')
    m.bar((11, 12, 14), (14, 13, 15), 'red_paint')
    m.box((5, 0, 5), (11, 1, 11), {'*': 'flange', 'd': 'inlet'}, skip='u')
    m.write()


def vacuum_pump():
    # Sprengel's pump: mercury drops from the upper bulb down the fall tube into the cistern and drags the air of the lamp
    # with it; a small bucket lift on the shaft carries it up again.
    m = Model('mercury_vacuum_pump', particle='board')
    m.box((1, 0, 3), (15, 2, 13), 'board')
    m.box((2, 2, 4), (14, 16, 5), 'board')
    m.box((3, 2, 6), (9, 5, 11), {'*': 'cistern', 'u': 'mercury'}, skip='d')
    m.box((3.5, 11, 5), (7.5, 15, 9), {'*': 'reservoir', 'u': 'mercury'})
    m.box((5, 5, 6.5), (6, 11, 7.5), 'fall', skip='ud')
    m.bar((6, 9, 6.6), (12, 9.8, 7.4), 'sight_glass')
    m.bar((11.2, 9.8, 6.6), (12, 12, 7.4), 'sight_glass')
    m.box((9.8, 12, 5.2), (13.4, 15.5, 8.8), 'bulb', layer='translucent')
    m.bar((11, 4, 5), (13, 6, 11), 'steel')
    m.bar((10.5, 3.5, 11), (13.5, 6.5, 12), 'brass')
    m.bar((7, 7, 0), (9, 9, 5), 'steel')
    for y in (3, 6, 9, 12):
        m.bar((9.2, y, 5), (10, y + 1, 6.5), 'brass')
    m.write()


def nozzle(m, side, y=8, reach=1, material='iron'):
    """Gas flange in the middle of the cathode (east) or anode (west) side, where a gas pipe meets the block."""
    a, b = (16 - reach, y - 3, 5), (16, y + 3, 11)
    if side == 'w':
        a, b = (0, y - 3, 5), (reach, y + 3, 11)
    m.box(a, b, {side: 'part/nozzle', '*': '~' + material})


def aqueous_cells():
    m = Model('copper_refining_cell', particle='side')
    m.tank((0, 0, 0), (16, 11, 16), 2, {'n': 'front', 's': 'side', '*': 'side', 'd': 'side'}, 'lining', 'rim')
    m.box((2, 8, 2), (14, 9, 14), 'liquor', only='u')
    for x in (0, 14):
        for z in (1.5, 12.5):
            m.bar((x, 11, z), (x + 2, 12, z + 2), 'porcelain')
        m.bar((x, 12, 0), (x + 2, 13, 16), 'copper')
    for i, z in enumerate((2.5, 4.5, 6.5, 8.5, 10.5, 12.5)):
        plate = 'cathode' if i % 2 else 'anode'
        m.box((3, 3, z), (13, 14, z + 1), {'n': plate, 's': plate, '*': plate + '_edge'})
        m.bar((0.5, 13, z), (15.5, 14, z + 1), 'copper')
    m.write()

    m = Model('zinc_electrowinning_cell', particle='side')
    m.tank((0, 0, 0), (16, 11, 16), 1.5, {'n': 'front', 's': 'side', '*': 'side', 'd': 'side'}, 'lining', 'rim')
    m.box((1.5, 8, 1.5), (14.5, 9, 14.5), 'liquor', only='u')
    for z in (0, 14):
        m.bar((3, 11, z), (13, 13, z + 2), 'copper')
        m.bar((1, 11, z), (3, 12, z + 2), 'porcelain')
        m.bar((13, 11, z), (15, 12, z + 2), 'porcelain')
    for i, x in enumerate((3, 5.25, 7.5, 9.75, 12)):
        plate = 'cathode' if i % 2 else 'anode'
        m.box((x, 3, 2.5), (x + 1, 13, 13.5), {'e': plate, 'w': plate, '*': plate + '_edge'})
        m.bar((x, 13, 1), (x + 1, 14, 15), 'aluminium' if i % 2 else 'lead')
        if i % 2:  # lifting loops of the cathode sheets
            m.bar((x, 14, 5), (x + 1, 15, 6), 'aluminium')
            m.bar((x, 14, 10), (x + 1, 15, 11), 'aluminium')
            m.bar((x, 15, 5), (x + 1, 16, 11), 'aluminium')
    m.write()

    m = Model('water_electrolyser', particle='side')
    m.tank((0, 0, 0), (16, 6, 16), 1, {'n': 'front', 's': 'side', '*': 'side', 'd': 'side'}, 'lining', 'rim')
    m.box((1, 4, 1), (15, 5, 15), 'liquor', only='u')
    m.box((7.5, 1, 1), (8.5, 9, 15), '~iron', only='nsew')
    m.bar((7.5, 8, 1), (8.5, 9, 15), 'iron')
    for x, gas in ((9, 'hydrogen'), (1, 'oxygen')):
        m.box((x, 2, 4), (x + 6, 11, 12), {'*': 'bell_' + gas, 'u': 'bell_top'}, skip='d')
        m.box((x + 1, 11, 5), (x + 5, 12.5, 11), {'*': 'bell_top', 'u': 'bell_top'}, skip='d')
        m.bar((x + 2, 12.5, 7), (x + 4, 15, 9), 'brass')
        m.bar((x + 2.5, 15, 6), (x + 3.5, 16, 10), 'copper')
    nozzle(m, 'e')
    nozzle(m, 'w')
    m.write()

    m = Model('diaphragm_cell', particle='side')
    m.box((1, 0, 1), (15, 8, 15), {'n': 'front', '*': 'side', 'u': 'lid', 'd': 'side'})
    m.box((0.5, 8, 0.5), (15.5, 10, 15.5), {'*': 'diaphragm', 'u': 'lid', 'd': 'lid'})
    m.box((1, 10, 1), (15, 12, 15), {'*': 'side', 'u': 'lid'}, skip='d')
    for x in (3, 7, 11):
        for z in (4, 10):
            m.bar((x, 12, z), (x + 2, 15, z + 2), 'graphite')
    for z in (4.5, 10.5):
        m.bar((1.5, 13, z), (14.5, 14, z + 1), 'copper')
    m.bar((1.5, 13, 5.5), (2.5, 14, 10.5), 'copper')
    m.bar((0, 1, 6), (1, 3, 8), 'iron')  # caustic liquor drips from the cathode box
    nozzle(m, 'e')
    nozzle(m, 'w')
    m.write()

    m = Model('mercury_cell', particle='side')
    m.tank((1, 0, 2), (15, 6, 14), 1, {'n': 'front', 's': 'front', '*': 'side', 'd': 'side'}, 'lining', 'rim')
    m.box((2, 3, 3), (14, 4, 13), 'pool', only='u')
    for x in (0, 13):  # end boxes: mercury and brine in, amalgam and spent brine out
        m.box((x, 0, 1), (x + 3, 9, 15), {'*': 'side', 'n': 'endbox', 's': 'endbox', 'u': 'endbox_top'})
        m.bar((x + 0.5, 9, 7), (x + 2.5, 11, 9), 'porcelain')
    for x in (3.5, 6.75, 10):
        m.box((x, 4.5, 3.5), (x + 2.5, 8, 12.5), {'*': 'block', 'u': 'block_top', 'd': 'block_top'})
        for z in (5, 10):
            m.bar((x + 0.75, 8, z), (x + 1.75, 11, z + 1), 'copper')
        m.bar((x + 0.25, 11, 4), (x + 2.25, 12, 12), 'copper')
    m.bar((0, 11, 7), (16, 13, 9), 'copper')
    nozzle(m, 'e')
    nozzle(m, 'w')
    m.write()

    m = Model('plating_bath', particle='side')
    m.tank((0, 0, 1), (16, 11, 15), 1.5, {'n': 'front', 's': 'side', '*': 'side', 'd': 'side'}, 'lining', 'rim')
    m.box((1.5, 8, 2.5), (14.5, 9, 13.5), 'liquor', only='u')
    for z in (3, 7.5, 12):
        for x in (0, 14.5):
            m.bar((x, 11, z - 0.5), (x + 1.5, 12, z + 1.5), 'porcelain')
        m.bar((0, 12, z), (16, 13, z + 1), 'copper')
    for z in (3, 12):  # anode plates of the plating metal
        for x in (3, 9):
            m.box((x, 4, z), (x + 4, 12, z + 1), {'n': 'anode', 's': 'anode', '*': 'anode'})
    for x in (5, 10):  # empty hooks for the work
        m.bar((x, 7, 7.5), (x + 1, 12, 8.5), 'brass')
        m.bar((x, 13, 7.25), (x + 1, 14, 8.75), 'brass')
        m.bar((x - 1, 6, 7.5), (x + 1, 7, 8.5), 'brass')
        m.bar((x - 2, 6, 7.5), (x - 1, 8, 8.5), 'brass')
    m.write()


def molten_cells():
    for running in (False, True):
        state, glow = ('_running', 12) if running else ('', 0)

        m = Model('downs_cell' + state, base='downs_cell', particle='side')
        m.round('y', (1, 0, 1), (15, 10, 15), 3, {'*': 'side', 'n': 'front', 'u': 'collar_top', 'd': 'side'})
        m.round('y', (2, 10, 2), (14, 12, 14), 3, {'*': 'collar', 'u': 'collar_top'}, skip='d')
        m.box((3.5, 12, 3.5), (12.5, 12.05, 12.5), 'bath' + state, only='u', glow=glow)
        m.round('y', (5, 12, 5), (11, 14, 11), 1.5, {'*': 'bell', 'u': 'bell'}, skip='d')
        m.bar((6.5, 14, 6.5), (9.5, 16, 9.5), 'graphite')
        m.bar((6, 14.5, 6), (10, 15.5, 10), 'copper')
        # Sodium rises in the pipe on the cathode side into its little receiver.
        m.bar((12, 9, 7), (14, 14, 9), 'iron')
        m.box((12, 13, 5.5), (16, 16, 10.5), {'*': 'receiver', 'u': 'receiver', 'd': 'receiver'})
        m.bar((2, 12.5, 7), (5, 14, 9), 'iron')
        m.bar((1, 9, 7), (3, 14, 9), 'iron')
        nozzle(m, 'w', reach=1.5)
        m.write()

        m = Model('magnesium_cell' + state, base='magnesium_cell', particle='side')
        m.tank((0, 0, 0), (16, 12, 16), 1, {'n': 'front', 's': 'side', '*': 'side', 'd': 'side'}, 'brick', 'rim')
        for a, b in (((1, 1, 1), (15, 11, 3)), ((1, 1, 13), (15, 11, 15)), ((1, 1, 3), (3, 11, 13)), ((13, 1, 3), (15, 11, 13))):
            m.box(a, b, {'*': 'brick', 'u': 'rim'}, skip='d')
        m.box((3, 9, 3), (13, 10, 13), 'bath' + state, only='u', glow=glow)
        for x in (4.5, 9.5):  # half walls keep the metal from the chlorine
            m.box((x, 6, 3), (x + 1, 11, 13), 'brick')
        for x in (6, 11):
            m.box((x, 5, 5.5), (x + 2, 15, 10.5), {'*': 'slab', 'u': 'slab_top'}, skip='d')
            m.bar((x - 0.5, 13, 6), (x + 2.5, 14, 10), 'copper')
        for z in (4, 7.5, 11):
            m.bar((3, 6, z), (4, 14, z + 1), 'iron')
        nozzle(m, 'w')
        m.write()

        m = Model('hall_heroult_cell' + state, base='hall_heroult_cell', particle='side')
        m.tank((0, 0, 0), (16, 8, 16), 1, {'n': 'front', 's': 'front', '*': 'side', 'd': 'side'}, 'carbon', 'rim')
        for a, b in (((1, 1, 1), (15, 7, 2.5)), ((1, 1, 13.5), (15, 7, 15)), ((1, 1, 2.5), (2.5, 7, 13.5)), ((13.5, 1, 2.5), (15, 7, 13.5))):
            m.box(a, b, {'*': 'carbon'}, skip='d')
        m.box((2.5, 6, 2.5), (13.5, 7, 13.5), 'crust' + state, only='u', glow=glow)
        for x in (3.5, 9):
            m.box((x, 5, 4), (x + 3.5, 9.5, 12), {'*': 'anode', 'u': 'anode_top'}, skip='d')
            m.bar((x + 1.25, 9.5, 5), (x + 2.25, 13, 6), 'aluminium')
            m.bar((x + 1.25, 9.5, 10), (x + 2.25, 13, 11), 'aluminium')
        m.bar((1, 13, 4.5), (15, 15, 6.5), 'aluminium')
        m.bar((1, 13, 9.5), (15, 15, 11.5), 'aluminium')
        for x in (0, 14.5):  # the frame that carries the anode beam
            m.bar((x, 8, 4.5), (x + 1.5, 16, 6.5), 'iron')
            m.bar((x, 8, 9.5), (x + 1.5, 16, 11.5), 'iron')
        m.write()
    for name in ('downs_cell', 'magnesium_cell', 'hall_heroult_cell'):
        block_states(name, {'running=false': name, 'running=true': name + '_running'})


def furnaces():
    for running in (False, True):
        state, glow = ('_running', 13) if running else ('', 0)
        for step, ends in enumerate((0, 2, 4, 7)):
            # Graphite heating rods: their copper-capped ends stand in a row under the door, none, a few, more, a full row.
            m = Model('resistance_furnace' + state + (f'_rods{step}' if step else ''), base='resistance_furnace', particle='side')
            m.box((0, 0, 1), (16, 16, 16), {'n': 'front', 's': 'back', '*': 'side', 'u': 'top', 'd': 'bottom'})
            for a, b in (((3, 4, 0), (13, 6, 1)), ((3, 12, 0), (13, 14, 1)), ((3, 6, 0), (5, 12, 1)), ((11, 6, 0), (13, 12, 1))):
                m.box(a, b, 'door')
            m.box((5, 6, 0.9), (11, 12, 1), 'window' + state, only='n', glow=glow)
            m.bar((13, 8, 0), (14, 10, 1), 'brass')
            m.box((5, 6, 0.4), (11, 12, 0.5), 'mica', only='n', layer='translucent')
            for i in range(ends):
                x = 8 + (i - (ends - 1) / 2) * 1.9 - 0.6
                m.bar((x, 0.8, 0), (x + 1.2, 2.2, 1), 'graphite')
                m.bar((x - 0.2, 2.2, 0.2), (x + 1.4, 3.2, 1), 'copper')
            m.write()

        m = Model('arc_furnace' + state, base='arc_furnace', particle='side')
        for x in (3, 11):  # rockers
            m.bar((x, 0, 2), (x + 2, 2, 14), 'dark_iron')
        m.round('y', (1, 2, 1), (15, 10, 15), 4, {'*': 'side', 'u': 'roof', 'd': 'bottom'})
        m.round('y', (2, 10, 2), (14, 11, 14), 3, {'*': 'ring', 'u': 'roof'}, skip='d')
        m.round('y', (3, 11, 3), (13, 12, 13), 3, {'*': 'roof_side', 'u': 'roof' + state}, skip='d', glow=0)
        m.box((4, 3, 0), (12, 9, 1.2), {'n': 'door' + state, '*': '~iron'}, glow=0)
        if running:
            m.box((6, 4, -0.02), (10, 7, 0), 'glow', only='n', glow=15, shade=False)
        # Tapping spout at the back, lined with brick.
        m.box((6, 3, 14), (10, 4, 16), 'spout')
        m.box((6, 4, 14), (7, 6, 16), 'spout')
        m.box((9, 4, 14), (10, 6, 16), 'spout')
        for x, z in ((7, 4), (4.5, 9), (9.5, 9)):
            if running:
                m.box((x - 0.5, 12, z - 0.5), (x + 2.5, 12.3, z + 2.5), 'glow', skip='d', glow=15, shade=False)
            m.bar((x, 12, z), (x + 2, 16, z + 2), 'graphite')
            m.bar((x - 0.5, 14, z - 0.5), (x + 2.5, 15, z + 2.5), 'copper')
        m.write()
    block_states('resistance_furnace', {f'rods={step},running={running}': 'resistance_furnace' + ('_running' if running == 'true' else '') + (f'_rods{step}' if step else '')
                                        for step in range(4) for running in ('false', 'true')})
    block_states('arc_furnace', {'running=false': 'arc_furnace', 'running=true': 'arc_furnace_running'})


CONNECTED = {'overhead_wire', 'busbar'}
ARM_TURNS = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
STATEFUL = {'overhead_wire', 'busbar', 'knife_switch', 'fuse_box', 'incandescent_lamp', 'air_filled_lamp', 'arc_lamp', 'downs_cell', 'magnesium_cell', 'hall_heroult_cell',
            'resistance_furnace', 'arc_furnace'}
SOUTH_FRONT = {'dynamo', 'electric_motor', 'water_turbine', 'mercury_vacuum_pump'}


def emit(blocks):
    for build in (switchgear, lamps, batteries, machines, vacuum_pump, aqueous_cells, molten_cells, furnaces):
        build()
    for name in blocks:
        if name not in STATEFUL:
            block_states(name, {'': name})
        held_model(name, front='south' if name in SOUTH_FRONT else 'north')
    for name in CONNECTED:
        write(f'assets/trtr/blockstates/{name}.json', {'multipart': [{'apply': {'model': f'trtr:block/{name}_core'}}] + [
            {'when': {side: 'true'}, 'apply': {'model': f'trtr:block/{name}_arm', **turn}} for side, turn in ARM_TURNS.items()]})

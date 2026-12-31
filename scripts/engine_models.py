"""Block models of the internal combustion engines and of the parts the motor vehicles are drawn from, called by
generate_x_engine_data.py. The engines face north (the operator's side); the outlines in com.trtr.engine.EngineModule follow them.

The vehicles are entities. Their parts are models of up to three blocks, placed by com.trtr.engine.client.VehicleRenderer;
the comments give each part's origin there. Fronts look north, y is measured from the road.
"""
from model_kit.fire import Model, compact, facing_states, projected
from trtr_gen import ROOT

GREEN, GREY, DRAB = 'engine_green', 'engine_grey', 'engine_drab'
CAST, WROUGHT, STEEL, BRIGHT, OAK = 'fire/cast_iron', 'fire/wrought_iron', 'fire/steel', 'fire/steel_bright', 'fire/oak'
HEAD = 'fire/cylinder_head'
BRASS, COPPER, ROD, DARK, RED, WHITE, LEATHER = ('trim:brass', 'trim:copper', 'trim:steel', 'trim:cast', 'trim:paint', 'trim:enamel', 'trim:leather')


# ---------------------------------------------------------------------------
# Stationary engines
# ---------------------------------------------------------------------------

def gas_engine(run=False):
    """Otto's horizontal engine: one cylinder with an open water hopper, the slide shaft along it, a heavy flywheel behind,
    the rubber gas bag at the closed end. run: piston in, crank over."""
    m = Model(CAST, render='cutout')
    m.box(0, 0, 1.5, 16, 1.5, 14.5, CAST).box(0.5, 1.5, 4, 8, 4, 9.5, GREEN, hide='d')
    for z in (3, 9.25):  # the crank bearings on their cheeks
        m.box(8.5, 1.5, z, 13.5, 6, z + 1.25, GREEN, hide='d').box(9.75, 6, z, 12.25, 8.75, z + 1.25, BRASS, hide='d')
    m.cyl('x', 7.25, 6.75, 2.9, 0.75, 8, GREEN, cap=HEAD, ends='a', fit=True)
    m.tube('x', 7.25, 6.75, 3.2, 1, 0.25, 1.25, CAST).tube('x', 7.25, 6.75, 3.2, 1, 7.5, 8.5, CAST, inner='trim:black')
    # the hopper round the cylinder, water standing in it
    m.box(2.5, 9, 4, 7.25, 12.5, 4.75, GREEN).box(2.5, 9, 8.75, 7.25, 12.5, 9.5, GREEN)
    m.box(2.5, 9, 4.75, 3.25, 12.5, 8.75, GREEN, hide='ns').box(6.5, 9, 4.75, 7.25, 12.5, 8.75, GREEN, hide='ns')
    m.box(3.25, 10, 4.75, 6.5, 11.75, 8.75, 'fit:water', only='u')
    # valve chest, exhaust to the ceiling, the side shaft with its bevel gears
    m.box(0.75, 4.75, 2.5, 3, 8.25, 4, CAST).cyl('y', 1.5, 8.25, 0.9, 9.75, 16, DARK).box(0.75, 8.5, 7.5, 2.25, 10, 9, CAST)
    m.box(2.5, 5, 2.6, 11.5, 5.7, 3.3, ROD).box(4.5, 4.5, 2.4, 5.5, 6.2, 3.5, BRASS)
    m.cyl('y', 6, 3, 0.45, 5.7, 9.2, ROD)
    for x in (4.4, 6.8):  # governor balls, thrown out when it turns
        m.box(x - (0.3 if x < 5 else -0.3) * run, 7.6 + run * 0.6, 2.4, x + 0.9 - (0.3 if x < 5 else -0.3) * run, 8.5 + run * 0.6, 3.3, BRASS)
    m.box(5, 9.2, 2.6, 7, 9.7, 3.4, BRASS)
    # crank, rod, flywheel
    m.cyl('z', 11, 7.25, 0.8, 2.5, 14.5, ROD).cyl('z', 11, 7.25, 2, 5.4, 6, BRIGHT).cyl('z', 11, 7.25, 2, 7.5, 8.1, BRIGHT)
    pin = -1.1 if run else 1.1
    m.box(6.5, 6.75, 6.4, 11 + pin + 0.5, 7.75, 7.1, WROUGHT)
    if run:
        with m.ghost():
            m.box(7.5, 6.75, 6.4, 12.6, 7.75, 7.1, WROUGHT)
    m.wheel('z', 11, 7.25, 4.9, 11.5, 13.5, RED, rim=1.1, hub=1.2, arm=0.9, hub_tex=BRASS)
    # the gas bag hung from a bracket, breathing
    swell = 0.4 if run else 0
    m.box(1, 3 - swell, 10.75, 4.5, 8 + swell, 13.5 + swell, 'fire/hide_wet').box(2, 8, 11.5, 3.5, 9.25, 12.75, BRASS).box(2.35, 9, 9, 3.15, 9.75, 12.5, COPPER)
    return m.box(3.6, 12.5, 6.2, 4.6, 14, 7.2, BRASS).box(3.8, 14, 6.4, 4.4, 14.6, 7, 'trim:glass')


def petrol_engine(run=False):
    """Four cylinders cast in pairs over an aluminium crankcase; magneto and carburettor in front, exhaust behind."""
    m = Model(GREY, render='cutout')
    m.box(0, 0, 4, 16, 1.25, 5.5, WROUGHT).box(0, 0, 10.5, 16, 1.25, 12, WROUGHT)
    m.box(1.5, 1.25, 4.75, 12.75, 5.5, 11.25, STEEL).box(1, 4.75, 4.25, 13, 5.75, 11.75, STEEL)
    for x in (2, 7.5):
        m.box(x, 5.75, 5.5, x + 4.75, 11, 10.5, GREY, hide='d').box(x - 0.2, 11, 5.25, x + 4.95, 11.75, 10.75, CAST)
        for dx in (0.75, 3.1):  # plugs and their leads
            m.box(x + dx, 11.75, 7.4, x + dx + 0.9, 12.4, 8.3, ROD, hide='d').box(x + dx + 0.15, 12.4, 7.55, x + dx + 0.75, 13.6, 8.15, WHITE)
            m.box(x + dx + 0.3, 13.6, 7.7, x + dx + 0.6, 14.1, 8, BRASS)
        # rockers of the overhead valves
        for dx in (0.6, 3.0):
            m.box(x + dx, 11.75 + (0.35 if run and dx > 1 else 0), 9, x + dx + 0.8, 12.4 + (0.35 if run and dx > 1 else 0), 10.4, ROD)
    m.box(2.9, 13.9, 7.7, 11.6, 14.15, 8, 'trim:black')
    # magneto: horseshoe on a brass armature, driven from the front of the crankcase
    m.box(2, 3, 2.75, 5, 4.5, 4.75, BRASS).box(2, 4.5, 3, 2.9, 6.6, 4.4, RED).box(4.1, 4.5, 3, 5, 6.6, 4.4, RED).box(2, 6.6, 3, 5, 7.5, 4.4, RED)
    m.box(1.2, 3.4, 3.3, 2, 4.1, 4.1, ROD)
    # carburettor and the copper inlet pipe
    m.cyl('y', 9.5, 3.4, 1.1, 5.2, 7.8, BRASS).box(8.4, 7.8, 3, 9.2, 9.2, 3.8, COPPER).box(4.4, 9.2, 3.4, 10.2, 10, 4.2, COPPER)
    for x in (4.4, 9.4):
        m.box(x, 9.2, 4.2, x + 0.8, 10, 5.5, COPPER)
    # exhaust manifold behind, its pipe to the ceiling
    m.box(2.5, 8.75, 10.5, 12, 10, 12, DARK, hide='n').cyl('y', 11, 11.6, 0.9, 10, 16, DARK)
    # crankshaft, starting dog, flywheel
    m.cyl('x', 3.75, 8, 0.8, 0, 16, ROD).cyl('x', 3.75, 8, 1.4, 0.4, 1.5, BRASS)
    m.wheel('x', 7.2, 8, 5.2, 13.4, 15, CAST, rim=1.2, hub=1.3, arm=1)
    return m.box(6.2, 4.5, 3.4, 7.4, 6.5, 4.6, 'fit:oil_cup')


def diesel_engine(run=False):
    """Three tall cylinders on an enclosed frame, an injection pump with its steel pipes, valve gear on top, a great flywheel."""
    m = Model(GREEN, render='cutout')
    m.box(0, 0, 1, 16, 1.25, 15, CAST).box(0.75, 1.25, 3.5, 12.25, 8, 12.5, GREEN, hide='d').box(0.25, 7.5, 3, 12.75, 8.5, 13, CAST)
    for x in (1.5, 5, 8.5):  # crankcase doors
        m.box(x, 2.5, 3.1, x + 2.75, 6.5, 3.5, WROUGHT, hide='s', n='fit:gate')
    for i, x in enumerate((2.6, 6.5, 10.4)):
        m.cyl('y', x, 8, 1.75, 8.5, 12.75, GREEN, ends='').tube('y', x, 8, 1.95, 0.6, 12.25, 13, CAST)
        m.box(x - 1.5, 13, 6.4, x + 1.5, 14, 9.6, CAST)
        lift = 0.4 if run and i != 1 else 0
        m.box(x - 0.9, 14 + lift, 7, x - 0.2, 14.6 + lift, 10.2, ROD).box(x + 0.2, 14 + (0.4 if run and i == 1 else 0), 7, x + 0.9, 14.6 + (0.4 if run and i == 1 else 0), 10.2, ROD)
        m.box(x - 0.3, 14, 5.6, x + 0.3, 15.2, 6.2, BRASS)
        # injection pipes from the pump in front up to each head
        m.box(4.4 + i * 1.6, 9.8, 2.9, 4.7 + i * 1.6, 11, 3.2, COPPER)
        m.box(min(x, 4.4 + i * 1.6), 11, 2.9, max(x + 0.3, 4.7 + i * 1.6), 11.3, 3.2, COPPER).box(x, 11, 3.2, x + 0.3, 11.3, 5.8, COPPER).box(x, 11.3, 5.5, x + 0.3, 14.2, 5.8, COPPER)
    m.box(3.75, 8.5, 2.4, 8.75, 9.8, 3.9, BRASS)
    m.box(0.75, 10.75, 10.25, 12.25, 12.25, 11.75, DARK).cyl('y', 2, 11.2, 0.95, 12.25, 16, DARK)
    m.box(3.5, 8.5, 11.8, 9.5, 10.5, 13.2, CAST).box(4, 10.5, 12, 9, 11, 13, BRASS)  # lubricator with its sight glasses
    m.cyl('x', 7.25, 8, 0.9, 0, 16, ROD)
    m.wheel('x', 7.5, 8, 6.4, 13, 15.25, RED, rim=1.4, hub=1.5, arm=1.1, hub_tex=BRASS)
    return m


ENGINES = {'gas_engine': gas_engine, 'petrol_engine': petrol_engine, 'diesel_engine': diesel_engine}


# ---------------------------------------------------------------------------
# Vehicles
# ---------------------------------------------------------------------------

def road_wheel(r, width, tyre, lugs=False):
    """Centred on (8, 8), axle along x; the hub cap looks east."""
    m = Model(OAK, render='cutout')
    a, b = 8 - width / 2, 8 + width / 2
    m.tube('x', 8, 8, r - 1.4, 1.2, a + 0.3, b - 0.3, OAK if not lugs else RED)
    m.tube('x', 8, 8, r, 1.5, a, b, 'engine_tread' if tyre else WROUGHT)
    m.spokes('x', 8, 8, r - 2, 1.1, 7.4, 8.6, OAK if not lugs else RED, 8)
    m.cyl('x', 8, 8, 1.7, 7, b + 0.2, DARK).cyl('x', 8, 8, 1.1, b + 0.2, b + 0.8, BRASS)
    if lugs and not tyre:  # cleats across the rim
        for angle in (0, 45):
            for lo, hi in ((r - 0.2, r + 1), (-r - 1, -r + 0.2)):
                m.box(a, 8 + lo, 7.4, b, 8 + hi, 8.6, WROUGHT, rot=('x', angle, (8, 8, 8)) if angle else None)
                m.box(a, 7.4, 8 + lo, b, 8.6, 8 + hi, WROUGHT, rot=('x', angle, (8, 8, 8)) if angle else None)
    return m


def lorry_cab():
    """Bonnet, open cab with a canvas tilt. Drawn at (-8, 0, -14): centre of the lorry is x = 8, z = 14."""
    m = Model(DRAB, render='cutout')
    for x in (3, 11):  # chassis rails
        m.box(x, 8, -15, x + 2, 10.5, 1.5, WROUGHT, hide='s').box(x, 8, 1.5, x + 2, 10.5, 18, WROUGHT, hide='n')
    m.box(-5, 6, -7, 21, 8, -5, DARK)  # front axle, springs above it
    for x in (0, 14.5):
        m.box(x, 8, -12, x + 1.5, 9.25, 0, ROD)
    m.box(2.5, 9, -14, 13.5, 18, -12.5, BRASS, n='engine_honeycomb').box(1.75, 8.5, -14.25, 2.75, 19, -12.25, BRASS).box(13.25, 8.5, -14.25, 14.25, 19, -12.25, BRASS)
    m.box(1.75, 18, -14.25, 14.25, 19.25, -12.25, BRASS).cyl('y', 8, -13.25, 0.9, 19.25, 20.5, BRASS)
    m.box(3, 10.5, -12.5, 13, 17, -1, DRAB).box(4, 17, -12.5, 12, 18.5, -1, DRAB, hide='d')
    for z0 in (-10, -7.5, -5):  # louvres
        m.box(2.75, 12, z0, 13.25, 15, z0 + 1.25, 'trim:black', only='ew')
    m.box(7.5, 7.4, -15.8, 8.5, 8.4, -10, ROD).box(3, 7.2, -12, 13, 9, -11, WROUGHT)  # where the handle goes
    for x in (-2, 15.5):  # lamps
        m.cyl('z', x + 1.25, 14, 1.75, -14, -11.75, BRASS, cap='trim:glass', ends='a', fit=False).box(x + 0.9, 9.5, -12.8, x + 1.6, 12.4, -12.1, ROD)
    for x in (-6.5, 17):  # mudguards
        m.box(x, 15, -12.5, x + 5.5, 15.75, -1, DRAB).box(x, 10.75, -1, x + 5.5, 15.75, -0.25, DRAB).box(x, 12, -13.5, x + 5.5, 15.75, -12.5, DRAB)
    m.box(-5.5, 10.5, -1, 21.5, 21, 0, DRAB).box(-5.5, 10.5, 0, 21.5, 11.5, 11, OAK)
    m.box(-5, 11.5, 7, 21, 15, 11, DRAB, hide='d').box(-5, 15, 6.75, 21, 16, 11, 'fire/hide_dry', hide='d').box(-5, 15, 10.5, 21, 23, 11.5, 'fire/hide_dry')
    # column and wheel, on the right
    m.box(13.6, 11.5, 1, 14.4, 19, 1.8, ROD, rot=('x', -22.5, (14, 12, 1.4))).wheel('y', 14, 4.6, 2.6, 18.4, 19.2, DARK, rim=0.7, hub=0.6, arm=0.5, n=4)
    m.box(18.5, 11.5, 3, 19.2, 17, 3.7, ROD).cyl('y', 18.85, 3.35, 0.6, 17, 18, BRASS)  # brake lever
    for x in (-5.5, 20.75):
        for z0 in (-0.25, 10.75):
            m.box(x, 21 if z0 < 0 else 23, z0, x + 0.75, 31, z0 + 0.75, OAK)
    return m.box(-6.5, 31, -3, 22.5, 31.9, 13, 'mech_canvas')


def lorry_bed():
    """Stake body on the rear of the chassis. Drawn at (-8, 0, -2): centre of the lorry is x = 8, z = 2."""
    m = Model(DRAB, render='cutout')
    for x in (3, 11):
        for a, b in ((4, 18), (18, 31)):
            m.box(x, 8, a, x + 2, 10.5, b, WROUGHT)
    m.box(-5, 6, 18, 21, 8, 20, DARK).cyl('z', 8, 7, 2.2, 16.5, 21.5, CAST)
    for x in (0.5, 14):
        m.box(x, 8, 12, x + 1.5, 9.5, 26, ROD)
    for z in (1, 11, 21, 29):  # bearers
        m.box(-6.5, 10.5, z, 22.5, 12, z + 1.5, OAK)
    for z0, z1 in ((0, 16), (16, 31)):
        m.box(-7, 12, z0, 23, 13, z1, OAK)
        for x in (-7, 22):
            for y in (13.5, 17, 20.5):
                m.box(x, y, z0, x + 1, y + 2.6, z1, OAK, hide='' if z1 == 31 or z0 == 0 else 'ns')
    for x in (-7.5, 22.75):
        for z in (1, 10, 19.5, 29):
            m.box(x, 11, z, x + 0.75, 23.5, z + 1.25, WROUGHT)
    for y in (13.5, 17, 20.5):
        m.box(-6, y, 0, 22, y + 2.6, 1, OAK).box(-6, y, 30, 22, y + 2.6, 31, OAK)
    m.box(-3, 5, 2, 2, 9.5, 11, DRAB).cyl('y', -0.5, 4, 0.8, 9.5, 10.4, BRASS)  # the petrol tank
    m.box(15, 5.5, 0, 16, 6.5, 28, DARK).cyl('z', 15.5, 6, 1.6, 6, 13, DARK)  # exhaust and its box
    return m.box(9, 14, 31, 10.5, 15, 31.75, RED)


def tractor():
    """Drawn at (-8, 0, -8): centre of the tractor is x = 8, z = 8."""
    m = Model(GREY, render='cutout')
    m.box(3.5, 8, -9.5, 12.5, 18.5, -8, DARK, n='engine_honeycomb').box(3, 7, -9.75, 13, 8.25, -7.75, DARK).box(3, 18.5, -9.75, 13, 20, -7.75, DARK)
    m.cyl('y', 8, -8.75, 0.9, 20, 21, BRASS)
    m.box(4.5, 7.5, -8, 11.5, 13.5, 3, GREY).box(4.75, 13.5, -7.5, 11.25, 15, 2.5, CAST)
    for z in (-6, -2):  # the two cylinders, their injectors and pipes
        m.box(5, 15, z - 1, 11, 17, z + 2, CAST).box(7.6, 17, z, 8.4, 18, z + 0.8, BRASS).box(4.4, 13, z + 0.2, 4.8, 17.4, z + 0.6, COPPER).box(4.4, 17.2, z + 0.2, 7.6, 17.6, z + 0.6, COPPER)
    m.box(3.4, 10.5, -4, 4.6, 13, 1, BRASS)
    m.cyl('z', 8, 21, 3.4, -5.5, 5.5, GREEN, cap=GREEN).cyl('y', 8, 0, 0.9, 24.2, 25.2, BRASS)  # the fuel tank lies over the engine
    for z in (-4.5, 3.8):
        m.box(5.5, 15, z, 10.5, 18.5, z + 0.8, WROUGHT)
    m.box(11, 15.5, -3, 13, 17, -1.5, DARK).cyl('y', 12.5, -2.25, 0.9, 17, 31, DARK).cyl('y', 12.5, -2.25, 1.2, 30, 32, DARK)
    m.box(4, 7, 3, 12, 15, 13, GREY).box(3, 8, 13, 13, 16, 20.5, GREY).box(-3.5, 10.5, 15.5, 19.5, 13.5, 18.5, DARK)
    m.box(1, 5.8, -7, 15, 7.6, -5, DARK).box(6.5, 6.5, -7.4, 9.5, 8.5, -4.6, CAST)
    for x in (-4.5, 15.5):  # guards over the driving wheels
        m.box(x, 24.75, 11, x + 5, 25.5, 23, GREEN).box(x, 24.75, 3, x + 5, 25.5, 11, GREEN, rot=('x', -45, (x, 25.1, 11)))
    m.box(7.5, 15, 7, 8.5, 21, 8, ROD, rot=('x', -22.5, (8, 15, 7.5))).wheel('y', 8, 10.4, 3, 20.6, 21.4, DARK, rim=0.7, hub=0.7, arm=0.6, n=4)
    m.box(7.2, 14, 17.5, 8.8, 14.75, 23, ROD).box(4.5, 14.75, 18, 11.5, 15.75, 23, RED).box(4.5, 15.75, 22, 11.5, 18.5, 23, RED)  # sprung seat
    m.box(12.2, 15, 11, 12.9, 20, 11.7, ROD).box(3.1, 15, 11, 3.8, 20, 11.7, ROD)
    return m.box(7, 7, 20.5, 9, 9, 24, WROUGHT)


def locomotive():
    """A four-wheeled narrow-gauge locomotive: bonnet with side doors ahead, the driver's cab behind. Drawn like the steam locomotive:
    centre of the wheelbase is (8, 8), rail tops one texel up."""
    m = Model(GREEN, render='cutout')
    for z in (0, 13):
        for x in (2, 12):
            m.cyl('x', 5, z, 4, x, x + 2, STEEL, cap='fire/steel_disc', fit=True)
        m.box(4, 4, z - 1, 12, 6, z + 1, ROD)
    m.box(1, 5.5, -9, 15, 9, 27, DARK).box(0, 5, -10.5, 16, 9.5, -9, RED).box(0, 5, 27, 16, 9.5, 28.5, RED)  # frame and buffer beams
    for z in (-12.2, 28.5):
        m.box(6.75, 6.25, z, 9.25, 8.25, z + 1.7, WROUGHT)
    m.box(3, 9, -8, 13, 19, 9, GREEN).box(4, 19, -8, 12, 20.25, 9, GREEN, hide='d')
    m.box(3.75, 10, -8.5, 12.25, 18.5, -8, DARK, n='engine_honeycomb', hide='s').cyl('y', 8, -6.5, 0.9, 20.25, 21.4, BRASS)
    for x in (2.75, 12.75):  # engine doors with louvres
        for z in (-7, 1):
            m.box(x, 10, z, x + 0.5, 17.5, z + 7, GREEN)
            for i in range(3):
                m.box(x - 0.1, 11.25 + 2 * i, z + 1.25, x + 0.6, 12 + 2 * i, z + 5.75, 'trim:black', only='ew')
    m.cyl('y', 10.5, -3, 1, 20, 26, DARK).cyl('y', 10.5, -3, 1.4, 25, 26.5, DARK)
    m.cyl('z', 8, 22, 1.5, -8.75, -7, BRASS, cap='trim:glass', ends='a')
    m.box(1.5, 9, 9, 14.5, 10, 26.5, OAK).box(1.5, 10, 9, 14.5, 21, 9.75, GREEN)
    for x in (1.5, 13.75):
        m.box(x, 10, 9.75, x + 0.75, 17, 26.5, GREEN).box(x, 17, 25.5, x + 0.75, 29.5, 26.5, GREEN).box(x, 17, 9, x + 0.75, 29.5, 10, GREEN)
    m.box(1.5, 10, 25.75, 14.5, 19, 26.5, GREEN).box(0.5, 29.5, 7.5, 15.5, 30.5, 28, DARK)
    m.box(4, 10, 21, 12, 15, 25.75, OAK).box(9.5, 10, 11, 10.25, 17.5, 11.75, ROD).cyl('y', 9.9, 11.4, 0.7, 17.5, 18.5, BRASS)
    return m.wheel('z', 5.5, 17, 2.2, 10.2, 11, BRASS, rim=0.7, hub=0.6, arm=0.5, n=4)


def plough():
    """Three shares in echelon under a beam. Drawn at (-8, 0, 20) behind the tractor: x = 8 is its middle, z = 0 the hitch side."""
    m = Model(GREY, render='cutout')
    m.box(6.5, 7, -4, 9.5, 8.5, 4, RED).box(-14, 8, 2, 30, 9.5, 3.5, RED)
    for x, z in ((-10, 3.5), (6, 6.5), (22, 9.5)):
        m.box(x + 1, 8, 3, x + 2.5, 9.5, z + 5, RED).box(x + 1, 2, z + 2, x + 2.5, 9, z + 4, WROUGHT)
        # the share points forward, the mouldboard curls the sod over
        m.box(x - 1.5, -1.5, z - 1, x + 3.5, -0.5, z + 5, BRIGHT).box(x + 2, -0.5, z, x + 4, 5.5, z + 6, BRIGHT, rot=('y', 22.5, (x + 3, 2, z + 3)))
        m.cyl('x', 1, z - 2, 2.2, x + 0.4, x + 0.9, STEEL, cap='fire/steel_disc', fit=True).box(x + 0.4, 1, z - 2.4, x + 0.9, 8.5, z - 1.6, ROD)
    return m.wheel('x', 2, 13, 3.4, 27, 28, WROUGHT, rim=0.8, hub=0.8, arm=0.7, n=4)


def reaper():
    """A reel over a cutter bar and a canvas platform. Drawn at (-8, 0, -40) ahead of the tractor; z = 32 is the tractor side."""
    m = Model(GREY, render='cutout')
    m.box(-14, 1.5, 6, 30, 2.5, 7.5, WROUGHT)
    for x in range(-14, 30, 2):
        m.box(x + 0.5, 1.6, 3.5, x + 1.5, 2.3, 6, BRIGHT)
    m.box(-14, 2, 7.5, 30, 3, 17, 'mech_canvas')
    for x in (-14.75, 30):  # dividers and the arms of the reel
        m.box(x, 1, 2, x + 0.75, 9, 17, RED).box(x, 9, 8, x + 0.75, 14.5, 9.5, RED)
    m.cyl('x', 13.5, 8.75, 0.7, -14, 30, ROD)
    for x in (-10, 8, 26):
        m.spokes('x', 13.5, 8.75, 6.5, 0.8, x - 0.4, x + 0.4, OAK, 8)
    for y, z in ((19.6, 8.2), (6.4, 8.2), (13, 14.9), (13, 1.6)):
        m.box(-14, y, z, 30, y + 1, z + 1, OAK)
    for x in (4, 11):
        m.box(x, 3, 17, x + 1.5, 4.5, 31, WROUGHT)
    return m.box(-13, 4, 17, 29, 8, 18, OAK)


def whole(name, parts, scale):
    """The parts of a vehicle put together and shrunk to fit one model: what the item shows.
    parts: (model, x, y, z[, half turn]) with the corners VehicleRenderer draws them at."""
    out = Model(DRAB, render='cutout')
    for made, dx, dy, dz, *turned in parts:
        made.settle()
        out.textures.update({key: path for key, path in made.textures.items() if key != 'particle'})

        def place(point):
            x, y, z = point
            if turned:
                x, z = 16 - x, 16 - z
            return [round(8 + (x + dx) * scale, 4), round((y + dy) * scale, 4), round(8 + (z + dz) * scale, 4)]

        swap = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}
        for element in made.elements:
            a, b = place(element['from']), place(element['to'])
            faces = {}
            for side, spec in element['faces'].items():
                uv = spec.get('uv') or [v % 16 if v % 16 or i < 2 else 16 for i, v in enumerate(projected(element['from'], element['to'], side[0]))]
                faces[swap.get(side, side) if turned else side] = {**{k: v for k, v in spec.items() if k != 'cullface'}, 'uv': uv}
            copy = {**element, 'from': [min(p, q) for p, q in zip(a, b)], 'to': [max(p, q) for p, q in zip(a, b)], 'faces': faces}
            if 'rotation' in element:
                turn = element['rotation']
                copy['rotation'] = {**turn, 'origin': place(turn['origin']), 'angle': -turn['angle'] if turned and turn['axis'] != 'y' else turn['angle']}
            out.elements.append(copy)
    (ROOT / f'assets/trtr/models/block/{name}.json').write_text(compact(out.json()) + '\n', encoding='utf-8')


def build():
    for name, make in ENGINES.items():
        make().write(name)
        Model.spinning = True
        make(run=True).write(name + '_running')
        Model.spinning = False
        facing_states(name, {'running=false': name, 'running=true': name + '_running'})
    parts = {
        'wheel': lambda: road_wheel(7, 3.6, True), 'wheel_bare': lambda: road_wheel(7, 3, False),
        'drive_wheel': lambda: road_wheel(12, 4.5, True, lugs=True), 'drive_wheel_bare': lambda: road_wheel(11, 4.5, False, lugs=True),
        'lorry_cab': lorry_cab, 'lorry_bed': lorry_bed, 'tractor': tractor, 'plough': plough, 'reaper': reaper, 'locomotive': locomotive}
    for name, make in parts.items():
        make().write('engine_' + name)

    def wheels(kind, x, r, z):
        return [(parts[kind](), x - 8, r - 8, z - 8), (parts[kind](), -x - 8, r - 8, z - 8, True)]

    whole('engine_lorry_item', [(lorry_cab(), -8, 0, -14), (lorry_bed(), -8, 0, -2), *wheels('wheel_bare', 12, 7, -20), *wheels('wheel_bare', 12, 7, 17)], 0.75)
    whole('engine_tractor_item', [(tractor(), -8, 0, -8), *wheels('wheel_bare', 9, 7, -14), *wheels('drive_wheel_bare', 11, 12, 9)], 1)

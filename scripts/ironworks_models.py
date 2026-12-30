"""Block models of the ironworks module, called by generate_m4a_ironworks_data.py.

Furnace parts are wall blocks, flush with the masonry around them, with their mouths cut in. Everything else is
built from its working parts. The front (north) is the side the operator stands on, or for the blower its outlet.
`build()` writes every model and blockstate; the outlines in com.trtr.ironworks follow these shapes.
"""
from model_kit.fire import Model, Solid, facing_states, masonry, plain_states
from trtr_gen import write

CAST, WROUGHT, PLATE, STEEL, BRIGHT = ('fire/cast_iron', 'fire/wrought_iron', 'fire/boiler_plate', 'fire/steel', 'fire/steel_bright')
OAK, POST, COPPER, RIB = 'fire/oak', 'fire/oak_upright', 'fire/copper', 'fire/cast_iron_ribbed'
BUFF = ('fire/firebrick_soot', 'fire/firebrick_hot')
RED = ('fire/red_soot', 'fire/red_hot')
SILICA = ('fire/silica_soot', 'fire/silica_hot')


# ---------------------------------------------------------------------------
# Furnace parts
# ---------------------------------------------------------------------------

def wall(name, lit, brick):
    """A full block of the furnace's own brick, ready to be cut."""
    looks = masonry(f'{name}_front' + ('_lit' if lit else ''), f'{name}_side', f'{name}_top', brick[lit],
                    floor='fire/embers' if lit else None)
    looks['ember'] = {'in': 'fire/embers', 'glow': True}
    looks['dark'] = {'in': 'trim:black'}
    return Solid(**looks).fill(0, 0, 0, 16, 16, 16, 'wall')


def beehive_oven(lit):
    """Arched doorway with the iron doors set back in it, round charging hole in the crown."""
    body = wall('beehive_oven', lit, RED).mouth({(4, 4): (5, 10), (5, 14): (4, 11)}, 2, 'fire' if lit else 'back', 'lining')
    body.well({(4, 4): (6, 9), (5, 10): (5, 10), (11, 11): (6, 9)}, 5, 'ember' if lit else 'dark', 'lining')
    return Model('beehive_oven_side').add(body)


def byproduct_oven(lit):
    """A narrow ram door held by two bars that stand clear of it, and the gas offtake on top."""
    body = wall('byproduct_oven', lit, BUFF).mouth({(3, 13): (4, 11)}, 2, 'fire' if lit else 'back', 'lining')
    body.well({(5, 5): (7, 8), (6, 9): (6, 9), (10, 10): (7, 8)}, 5, 'ember' if lit else 'dark', 'lining')
    oven = Model('byproduct_oven_side').add(body)
    for y in (9, 4):
        oven.box(3, y, -0.5, 13, y + 1.5, 0.5, WROUGHT)
    return oven.box(7, 6.5, 0.75, 9, 8.5, 2, 'trim:brass', hide='s')


def blast_furnace_hearth(lit):
    """Hooped firebrick with a glazed sight hole in a brass-lipped collar."""
    body = wall('blast_furnace_hearth', lit, BUFF).mouth({(6, 8): (6, 9)}, 4, 'fire' if lit else 'back', 'lining')
    body.well({(4, 4): (6, 9), (5, 10): (5, 10), (11, 11): (6, 9)}, 2, 'ember' if lit else 'hole', 'lining')
    hearth = Model('blast_furnace_hearth_side').add(body).tube('z', 8, 8.5, 3, 1.1, -0.75, 1, WROUGHT, ends='a')
    for y in (13, 2):  # the hoops stand proud of the brick
        hearth.box(0, y, -0.5, 16, y + 1.5, 0, 'blast_furnace_hearth_front', hide='s')
        for x in (3, 12):
            hearth.box(x, y + 0.25, -1, x + 1, y + 1.25, -0.5, 'fit:bolt', hide='s')
    return hearth


def blast_tuyere(lit):
    """A water-worn copper nozzle let through the hearth wall: a bell collar outside, the bore dark or white hot."""
    body = wall('blast_tuyere', lit, BUFF).mouth({(6, 9): (6, 9)}, 6, 'fire' if lit else 'dark', 'lining')
    model = Model('blast_tuyere_side').add(body)
    model.tube('z', 8, 8, 5, 1.6, -0.75, 1, COPPER, ends='a').tube('z', 8, 8, 3.6, 1.2, -0.25, 1.5, 'fire/copper_plate', ends='a')
    return model


def iron_tap_hole(lit):
    """A low arch stopped with clay; running, a glowing gutter leads out of it."""
    body = wall('iron_tap_hole', lit, BUFF).mouth({(10, 10): (5, 10), (11, 14): (4, 11)}, 4 if lit else 2, 'fire' if lit else 'back', 'lining')
    model = Model('iron_tap_hole_side').add(body)
    if lit:
        model.box(6, 1, 0, 10, 1.75, 4, 'fire/molten_iron', only='un', glow=True)
    model.box(4.5, 1, 0, 6, 2, 3, 'trim:cast', hide='d').box(10, 1, 0, 11.5, 2, 3, 'trim:cast', hide='d')
    return model


def slag_notch(lit):
    """A small iron-framed opening half way up with frozen slag, or a running stream of it, below."""
    front = 'slag_notch_front' + ('_lit' if lit else '')
    body = wall('slag_notch', lit, BUFF).mouth({(6, 9): (6, 9)}, 4, 'fire' if lit else 'back', 'lining')
    model = Model('slag_notch_side').add(body)
    model.box(4, 10.5, -0.5, 12, 12, 0, WROUGHT, hide='s').box(4, 6, -0.5, 5.5, 10.5, 0, WROUGHT, hide='su').box(10.5, 6, -0.5, 12, 10.5, 0, WROUGHT, hide='su')
    model.box(6, 5, -0.5, 10, 6, 1, WROUGHT, hide='s')
    return model.box(6.5, 0.5, -0.4, 9.5, 5, 0.5, front, hide='su', glow=lit, n=(front, [6, 11, 9, 15.5]))


def hot_blast_stove(lit):
    """Chequer bricks behind an iron grille, in front and on top."""
    body = wall('hot_blast_stove', lit, BUFF)
    for c0 in (4, 7, 10):
        body.mouth({(4, 11): (c0, c0 + 1)}, 2, 'fire' if lit else 'back', 'lining')
        body.well({(4, 11): (c0, c0 + 1)}, 2, 'ember' if lit else 'hole', 'lining')
    model = Model('hot_blast_stove_side').add(body)
    for x in (3, 13):  # tie rods down the front
        model.box(x - 0.5, 0, -0.5, x + 0.5, 16, 0, 'trim:wrought', hide='s')
    return model


def puddling_furnace(lit):
    """The working door hangs in an iron frame over a sill plate where the rabble rests."""
    body = wall('puddling_furnace', lit, RED).mouth({(5, 10): (4, 11)}, 3 if lit else 2, 'fire' if lit else 'back', 'lining')
    model = Model('puddling_furnace_side').add(body)
    model.box(1, 1, -1, 15, 2.5, 0, WROUGHT, hide='s').box(2, 11.5, -0.5, 14, 13, 0, WROUGHT, hide='s')
    for x in (2, 12.5):
        model.box(x, 2.5, -0.5, x + 1.5, 11.5, 0, WROUGHT, hide='sud')
    for z in (3, 11):  # tie rods over the arch, with their nuts
        model.box(0, 16, z, 16, 16.75, z + 1.25, 'trim:wrought', hide='d')
    return model


def crucible_steel_furnace(lit):
    """A melting hole: the round firebrick lid sits in a groove, an ash door with slots in front."""
    body = wall('crucible_steel_furnace', lit, BUFF)
    body.mouth({(9, 9): (5, 10), (11, 11): (5, 10), (12, 12): (5, 10)}, 3, 'fire' if lit else 'back', 'lining')
    for x in range(16):
        for z in range(16):
            if 5.4 < ((x - 7.5) ** 2 + (z - 7.5) ** 2) ** 0.5 <= 6.4:
                body.carve(x, 15, z, x + 1, 16, z + 1)
    model = Model('crucible_steel_furnace_side').add(body)
    model.tube('y', 8, 8, 2.25, 0.8, 16, 16.75, 'fire/crucible_inside', ends='b')
    return model.box(3, 1.5, -0.5, 13, 2.5, 0, WROUGHT, hide='s').box(11, 4, -0.75, 12.25, 5.25, 0, 'trim:brass', hide='s')


def open_hearth(lit):
    """Pale silica brick between buckstays; three charging doors in a row, each with its peep hole."""
    body = wall('open_hearth', lit, SILICA)
    for c0 in (1, 6, 11):
        body.mouth({(6, 10): (c0, c0 + 3)}, 2, 'fire' if lit else 'back', 'lining')
    model = Model('open_hearth_side').add(body)
    model.box(0, 3.5, -1, 16, 4.5, 0, WROUGHT, hide='s').box(0, 11, -0.5, 16, 12, 0, WROUGHT, hide='s')
    for x in (5, 10):
        model.box(x, 4.5, -0.5, x + 1, 11, 0, 'trim:wrought', hide='sud')
    return model


def charging_bell(lit):
    """An open hopper on a plate over the furnace throat; in it hangs the cone that closes the throat."""
    model = Model(CAST, render='cutout')
    model.box(0, 0, 0, 16, 1.5, 16, CAST)
    model.tube('y', 8, 8, 6, 1, 1.5, 6, PLATE, ends='').tube('y', 8, 8, 7.25, 1.25, 6, 11, PLATE, inner=CAST).tube('y', 8, 8, 8, 2, 11, 12.5, WROUGHT)
    for r, y0, y1 in [(5, 5, 7), (3.9, 7, 8.5), (2.7, 8.5, 10), (1.5, 10, 11.5)]:
        model.cyl('y', 8, 8, r, y0, y1, STEEL, ends='b' if y0 > 5 else 'ab')
    model.box(7.5, 11.5, 7.5, 8.5, 14.5, 8.5, 'trim:steel')
    model.box(0, 14, 7, 16, 15.5, 9, WROUGHT)  # the beam that lowers it, on two brackets
    for x in (0.5, 14.5):
        model.box(x, 12.5, 7.25, x + 1, 14, 8.75, WROUGHT, hide='ud')
    model.box(6.5, 2.5, 0.75, 9.5, 4.75, 1.5, WROUGHT, n='fit:gate')
    if lit:  # uncollected top gas burns round the bell
        for x, z in [(5, 5), (11, 5), (5, 11), (11, 11)]:
            model.flame(x, z, 5.5, 9, 19)
    return model


def sand_bed(lit):
    """Moulding sand with a gutter through it, widened into a pig mould in the middle."""
    look = {'u': 'sand_bed_side', '*': 'sand_bed_side', 'in': 'sand_bed_top', 'in_u': 'sand_bed_top'}
    bed = Solid(sand=look).fill(0, 0, 0, 16, 16, 16, 'sand')
    bed.carve(5, 12, 0, 11, 16, 16).carve(3, 12, 4, 13, 16, 12)
    for x, z in [(4, 3), (11, 3), (4, 12), (11, 12)]:
        bed.carve(x, 13, z, x + 1, 16, z + 1)
    for x, z, w, d in [(0, 2, 2, 3), (14, 6, 2, 4), (1, 13, 3, 2)]:
        bed.carve(x, 15, z, x + w, 16, z + d)
    model = Model('sand_bed_side').add(bed)
    if lit:
        model.box(5, 12, 0, 11, 14, 4, 'fire/molten_iron', only='un', glow=True)
        model.box(3, 12, 4, 13, 14, 12, 'fire/molten_iron', only='u', glow=True)
        model.box(5, 12, 12, 11, 14, 16, 'fire/molten_iron', only='us', glow=True)
    return model


def heap(texture, glow=None):
    """A full heap: lumps along the edges, the top slumping to all sides, dark (or glowing) gaps between."""
    pile = Solid(coal={'*': texture}, gap={'in': glow or 'trim:black', 'glow': bool(glow)})
    for level, inset in enumerate([0] * 13 + [1, 2, 4]):
        pile.fill(inset, level, inset, 16 - inset, level + 1, 16 - inset, 'coal')
    for x, z, w, d in [(1, 2, 4, 3), (11, 1, 3, 4), (11, 11, 4, 3), (2, 10, 3, 4), (7, 0, 3, 2), (6, 13, 4, 3)]:
        pile.fill(x, 13, z, x + w, 15, z + d, 'coal')
    for y, a, b in [(3, 2, 7), (7, 9, 14), (10, 1, 5), (5, 11, 15)]:  # clefts in the sides
        pile.carve(a, y, 0, b, y + 1, 1).fill(a, y, 1, b, y + 1, 2, 'gap').carve(16 - b, y, 15, 16 - a, y + 1, 16).fill(16 - b, y, 14, 16 - a, y + 1, 15, 'gap')
        pile.carve(0, y, a, 1, y + 1, b).fill(1, y, a, 2, y + 1, b, 'gap').carve(15, y, 16 - b, 16, y + 1, 16 - a).fill(14, y, 16 - b, 15, y + 1, 16 - a, 'gap')
    return Model(texture).add(pile)


# ---------------------------------------------------------------------------
# Vessels and boilers
# ---------------------------------------------------------------------------

def converter(lining, lit):
    """The Bessemer pear: a riveted shell hung on trunnions between two standards, wind box below, mouth above."""
    model = Model(PLATE, render='cutout')
    model.box(0, 0, 2, 16, 1, 14, CAST)
    for x, inner in ((0, 1.5), (14, 14)):  # standards, wide at the foot
        model.box(x, 1, 3, x + 2, 4, 13, CAST, hide='d').box(x, 4, 5, x + 2, 9.75, 11, CAST, hide='d')
        model.cyl('x', 8, 8, 2.5, x + (0 if x else 0.2), x + (1.8 if x else 2), CAST)
    model.cyl('x', 8, 8, 1.25, 2, 14, STEEL, ends='')
    model.gear('x', 8, 8, 3.2, 14.2, 15.4, 'trim:steel')
    model.cyl('y', 8, 8, 2.6, 1, 2.25, WROUGHT, ends='b').cyl('y', 8, 8, 3.8, 2.25, 4, PLATE, ends='a')
    model.cyl('y', 8, 8, 5.4, 4, 10.5, PLATE).tube('y', 8, 8, 5.75, 0.75, 7, 9, WROUGHT)
    model.cyl('y', 8, 8, 4.4, 10.5, 12.25, PLATE)
    model.tube('y', 8, 8, 3.5, 1.2, 12.25, 15.5, PLATE, inner=lining, rim=lining, ends='b')
    model.box(5.6, 12.4, 5.6, 10.4, 12.75, 10.4, 'fire/molten_iron' if lit else 'fire/soot_brick', only='u', glow=lit)
    model.box(7, 1.25, 0, 9, 2.75, 5.5, COPPER).box(6.25, 0.75, 0, 9.75, 3.25, 0.75, 'trim:copper', n='fit:tube_end')  # blast main
    if lit:
        model.flame(8, 8, 8, 12.5, 26)
        for x, y, z in [(4, 18, 6), (12, 20, 9), (6, 22, 11), (10.5, 17, 4.5)]:
            model.box(x, y, z, x + 0.75, y + 0.75, z + 0.75, 'trim:flame', glow=True)
    return model


def gauge(model, x, y, z, r=1.5):
    """A pressure gauge on a short stem, its dial to the front."""
    model.box(x - r, y - r, z, x + r, y + r, z + 0.75, 'trim:brass', n='fit:gauge')
    return model.box(x - 0.4, y - r - 1.5, z + 0.2, x + 0.4, y - r, z + 0.8, 'trim:brass', hide='u')


def copper_boiler(lit):
    """Haystack boiler: a domed copper pan on a brick firebox."""
    front = Solid(brick={'*': 'beehive_oven_side', 'in': RED[lit], 'in_u': 'beehive_oven_top' if not lit else 'fire/embers'},
                  cap={'*': 'beehive_oven_side', 'in_u': 'beehive_oven_side'},
                  back={'in': 'fire/flames' if lit else 'trim:black', 'glow': lit})
    front.fill(0, 0, 0, 16, 6, 16, 'brick').fill(0, 6, 0, 16, 7, 16, 'cap').front(5, 11, 11, 15, 3, 'back')
    model = Model('fire/copper_plate').add(front)
    model.box(4, 5, -0.5, 12, 6, 0, WROUGHT, hide='s').box(4, 0, -0.5, 5, 5, 0, WROUGHT, hide='s').box(11, 0, -0.5, 12, 5, 0, WROUGHT, hide='s')
    model.cyl('y', 8, 8, 7.25, 7, 11, 'fire/copper_plate', cap='fire/copper_dome', ends='b', fit=True)
    model.cyl('y', 8, 8, 5.75, 11, 12.75, 'fire/copper_plate', cap='fire/copper_dome', ends='b', fit=True)
    model.cyl('y', 8, 8, 3.5, 12.75, 14, 'fire/copper_plate', cap='fire/copper_dome', ends='b', fit=True)
    model.cyl('y', 8, 8, 1.25, 14, 15.25, 'trim:brass').cyl('y', 8, 8, 1.75, 15.25, 16, 'trim:brass')
    return gauge(model, 4, 13.75, 2.5).box(12, 8, 0.25, 13, 11, 1.25, 'trim:brass', n='fit:sight_glass')


def iron_boiler(lit):
    """Cornish boiler: a riveted shell lying on a brick cradle, fire tube through the front plate, steam dome on top."""
    model = Model(PLATE)
    model.box(1, 0, 1, 15, 2, 15, 'beehive_oven_side').box(1, 2, 2, 3.5, 5, 14, 'beehive_oven_side', hide='d').box(12.5, 2, 2, 15, 5, 14, 'beehive_oven_side', hide='d')
    model.cyl('z', 8, 8, 6.5, 1.5, 15.5, PLATE, cap='fire/boiler_end', ends='b', fit=True)
    model.tube('z', 8, 8, 6.9, 0.75, 1, 2.25, WROUGHT).tube('z', 8, 8, 6.9, 0.75, 14.25, 15.75, WROUGHT)
    # front plate: the end picture round an open fire tube
    model.cyl('z', 8, 8, 6.4, 1.25, 1.75, PLATE, cap='fire/boiler_end', ends='a', fit=True)
    model.tube('z', 8, 6.25, 3.1, 0.75, 0, 1.4, WROUGHT, inner='trim:black', ends='a')
    model.box(5.7, 4, 0.7, 10.3, 8.6, 1.1, 'fire/flames' if lit else 'fit:grate', only='n', glow=lit)
    model.box(5, 5.25, -0.25, 6, 7.25, 0, 'fit:hinge', hide='s')
    model.cyl('y', 8, 9, 2, 13.5, 15.25, PLATE, ends='').cyl('y', 8, 9, 2.4, 15.25, 16, WROUGHT)
    model.box(3.5, 14, 4, 5, 15, 5.5, 'trim:brass').box(2, 15, 4.25, 6.5, 15.75, 5.25, 'trim:brass').box(1.5, 13.75, 4, 3, 15, 5.5, 'trim:cast')  # valve, lever, weight
    model.box(11.25, 8.5, 0.25, 12.25, 12, 1.25, 'trim:brass', n='fit:sight_glass')
    return gauge(model, 4.5, 11, 0.25)


def steel_boiler(lit):
    """Water-tube boiler: inclined banks of tubes between headers in a steel casing, drum across the top, grate below."""
    model = Model('fire/steel_plate')
    side = 'fire/steel_plate'
    model.box(0, 0, 0, 1.5, 11, 16, side).box(14.5, 0, 0, 16, 11, 16, side).box(1.5, 0, 14.5, 14.5, 11, 16, side, hide='ew')
    model.box(1.5, 0, 0, 14.5, 1, 14.5, side, hide='ews').box(1.5, 5, 0, 14.5, 6, 14.5, side, hide='ews').box(1.5, 1, 0, 3, 5, 1.5, side, hide='wud').box(13, 1, 0, 14.5, 5, 1.5, side, hide='eud')
    model.box(3, 1, 0, 13, 5, 2, 'fire/flames' if lit else 'fit:grate', only='n', glow=lit, n=('fire/flames', [3, 8, 13, 16]) if lit else 'fit:grate') if lit else \
        model.box(3, 1, 0.75, 7.75, 5, 1.5, WROUGHT, n='fit:gate').box(8.25, 1, 0.75, 13, 5, 1.5, WROUGHT, n='fit:gate')
    if lit:
        model.box(7.5, 1, -0.25, 8.5, 5, 0, WROUGHT, hide='s')
    for z, y in ((1, 0), (13, 0)):  # headers
        model.box(1.5, 6, z, 14.5, 11, z + 1, STEEL, hide='ewd')
    for row, y in enumerate((6.75, 8.75)):
        for x in (2.5, 5.25, 8, 10.75):
            model.box(x, y, 0.5, x + 1.75, y + 1.5, 13.5, STEEL, n='fit:tube_end', hide='s')
    model.box(1.5, 10, 0.25, 14.5, 10.75, 14.5, side, only='u').box(6, 10.75, 10.5, 11, 14, 14.5, WROUGHT, hide='d').box(6.75, 14, 11.25, 10.25, 16, 13.75, WROUGHT, hide='d', u='trim:black')
    model.cyl('x', 13.25, 7, 2.6, 0, 16, side, cap='fire/steel_disc', fit=True)
    model.box(3, 11, 6, 4.5, 11.5, 8, STEEL).box(11.5, 11, 6, 13, 11.5, 8, STEEL)
    model.cyl('y', 8, 7, 1, 15.5, 16, 'trim:brass')
    return gauge(model, 8, 13.5, 3.25)


# ---------------------------------------------------------------------------
# Engines
# ---------------------------------------------------------------------------

def bed_plate(model, top=2, tex=CAST):
    """A flanged base casting with bolts at the corners."""
    model.box(0, 0, 1, 16, top - 0.75, 15, tex).box(0.5, top - 0.75, 1.5, 15.5, top, 14.5, tex, hide='d')
    for x in (1, 14):
        for z in (2, 13):
            model.box(x, top, z, x + 1, top + 0.5, z + 1, 'trim:steel', hide='d')
    return model


def atmospheric_engine(run=False):
    """Newcomen: an open cylinder under one end of a timber beam, the pump rod under the other.
    run: the power stroke, piston down and pump rod up."""
    drop = 2.2 if run else 0
    model = Model(OAK)
    for z in (2, 12):  # sleepers
        model.box(0, 0, z, 16, 1.5, z + 2, OAK)
    model.box(0.5, 1.5, 3, 9, 2.25, 13, OAK)
    model.tube('y', 4.25, 8, 3.5, 0.9, 2.25, 8.5, CAST).tube('y', 4.25, 8, 3.9, 1, 7.5, 8.75, CAST)
    model.cyl('y', 4.25, 8, 2.6, 6 - drop, 6.75 - drop, 'trim:leather', ends='b').box(3.9, 6.75 - drop, 7.65, 4.6, 12 - drop * 0.6, 8.35, 'trim:steel', hide='ud')
    for z in (4, 10.5):  # the lever wall: two posts with braces and a cap carrying the bearing
        model.box(8, 1.5, z, 9.5, 12, z + 1.5, POST).box(8.25, 1.5, z + 0.25, 9.25, 8, z + 1.25, POST, rot=('z', 22.5, (8.75, 8, z)))
    model.box(7.75, 11.75, 3.5, 9.75, 13, 12.5, OAK)
    model.cyl('z', 8.75, 14, 0.8, 5.5, 10.5, 'trim:steel')

    def beam(rot=None):
        model.box(1.5, 13, 7, 15, 15, 9, OAK, rot=rot).box(3.75, 12, 7.5, 4.75, 13, 8.5, 'trim:wrought', rot=rot)
        for x0, x1 in ((0.5, 2.5), (14, 16)):  # arch heads
            model.box(x0, 11, 7, x1, 16, 9, OAK, rot=rot, n=('fire/oak', [0, 4, 5, 6], 90), s=('fire/oak', [0, 4, 5, 6], 90))

    pivot = (8.75, 14, 8)
    beam(('z', 22.5, pivot) if run else None)
    if run:
        with model.ghost():
            beam()
        with model.ghost(faint=True):
            beam(('z', -22.5, pivot))
    model.box(14.5, 4 + drop, 7.6, 15.3, 11 + drop, 8.4, 'trim:wrought', hide='u')
    model.cyl('y', 14.25, 8, 1.6, 1.5, 5, CAST).cyl('y', 14.25, 8, 0.9, 5, 5.5, 'trim:brass')
    return model.box(7.75, 2.25, 7.25, 12.75, 3.5, 8.5, COPPER, hide='ew')


def watt_engine(run=False):
    """Closed cylinder with its valve chest, iron beam on a fluted column, separate condenser, sun-and-planet wheel."""
    model = bed_plate(Model(CAST))
    model.cyl('y', 3.5, 8, 2.9, 2, 9, RIB, cap='fire/cylinder_head', ends='b', fit=True)
    model.tube('y', 3.5, 8, 3.3, 0.9, 2, 3, CAST).tube('y', 3.5, 8, 3.3, 0.9, 8.25, 9.25, CAST).box(2.5, 3.5, 4, 4.5, 8, 5.25, WROUGHT)
    model.box(3.15, 9, 7.65, 3.85, 13, 8.35, 'trim:steel', hide='ud')
    model.cyl('y', 8, 8, 1.1, 2, 12, RIB).box(6.5, 2, 6.5, 9.5, 3, 9.5, CAST, hide='d').box(6.75, 11.75, 6.25, 9.25, 13, 9.75, CAST)
    model.box(1.5, 13, 7.25, 14.5, 15, 8.75, CAST).box(5.5, 12.5, 7.5, 10.5, 15.5, 8.5, CAST).cyl('z', 8, 14, 0.9, 6.5, 9.5, 'trim:brass')
    for x in (3.5, 13):  # parallel motion links and the connecting rod
        model.box(x - 0.4, 11, 6.6, x + 0.4, 14.25, 7.1, 'trim:steel').box(x - 0.4, 11, 8.9, x + 0.4, 14.25, 9.4, 'trim:steel')
    model.box(12.6, 6.5, 6.7, 13.4, 13, 7.3, 'trim:wrought', hide='u')
    model.wheel('z', 12.5, 5.5, 3.6, 9.5, 11, CAST, rim=0.9, hub=1).gear('z', 12.5, 5.5, 2, 8.5, 9.4, 'trim:brass').gear('z', 13, 7.75, 1.4, 7.4, 8.4, 'trim:brass')
    model.box(12, 2, 11.25, 13, 5.5, 12.25, CAST, hide='d')
    model.box(6, 2, 2, 11, 5, 5.5, WROUGHT, u='trim:wrought').box(6.5, 4.5, 2.5, 10.5, 5.1, 5, 'fit:water', only='u')  # condenser in its cold tank
    model.cyl('y', 9.25, 3.75, 1, 4.5, 7, 'trim:copper')
    return model.box(4.4, 3, 3.2, 6, 4, 4.2, 'trim:copper').box(3.4, 3, 3.2, 4.4, 4, 5, 'trim:copper')


def high_pressure_engine(run=False):
    """A small horizontal engine: cylinder, crosshead between its guides, crank and spoked wheel."""
    model = bed_plate(Model(CAST), 2.5)
    model.box(1, 2.5, 5.5, 6.5, 4, 10.5, CAST, hide='d')
    model.cyl('x', 6.5, 8, 2.75, 0.75, 6.75, RIB, cap='fire/cylinder_head', fit=True)
    model.tube('x', 6.5, 8, 3.1, 0.8, 0.5, 1.5, CAST).tube('x', 6.5, 8, 3.1, 0.8, 6, 7, CAST)
    model.box(2, 8.75, 6.5, 5.75, 10.5, 9.5, WROUGHT).cyl('y', 3.75, 8, 0.8, 10.5, 15, 'trim:copper').cyl('y', 3.75, 8, 1.4, 15, 16, 'trim:copper')
    model.box(7, 6.1, 7.6, 11, 6.9, 8.4, 'trim:steel').box(8.25, 5.25, 7, 9.5, 7.75, 9, 'trim:brass')
    for y in (4.5, 7.9):  # guide bars
        model.box(7, y, 7, 10.75, y + 0.6, 9, BRIGHT)
    model.box(7, 2.5, 7.25, 8, 4.5, 8.75, CAST, hide='ud').box(10, 2.5, 7.25, 11, 4.5, 8.75, CAST, hide='ud')
    model.cyl('z', 12, 6.5, 1, 4, 13, 'trim:steel').cyl('z', 12, 6.5, 2.1, 6.75, 7.4, BRIGHT).cyl('z', 12, 6.5, 2.1, 8.6, 9.25, BRIGHT)
    model.box(9, 6.4, 7.7, 12.6, 7.6, 8.3, 'trim:wrought')
    model.wheel('z', 12, 6.5, 3.9, 11, 12.5, 'trim:paint', rim=0.9, hub=1.1, hub_tex='trim:brass')
    model.box(11, 2.5, 4, 13, 5.6, 5.5, CAST, hide='d').box(11, 2.5, 12.75, 13, 5.6, 14, CAST, hide='d')
    model.box(3.2, 6, 4, 4.4, 7.2, 5.25, 'trim:brass')
    return model.box(14.4, 2.5, 7, 15.4, 7.5, 8, CAST, hide='d').box(14.1, 7.5, 6.6, 15.7, 9, 8.4, 'trim:brass')  # governor stand


def compound_engine(run=False):
    """Two inverted cylinders, small high pressure and large low pressure, on columns over one crankshaft.
    run: the pistons have changed places, the cranks between them are a whirl."""
    model = bed_plate(Model(CAST), 2)
    for x in (0.75, 7, 13.75):
        for z in (3, 11.5):
            model.box(x, 2, z, x + 1.5, 9.5, z + 1.5, CAST, hide='ud')
    model.box(0.5, 9, 2.5, 15.5, 10, 13.5, CAST)
    model.cyl('y', 3.9, 8, 2.6, 10, 14, RIB, cap='fire/cylinder_head', ends='b', fit=True)
    model.cyl('y', 10.8, 8, 4, 10, 13.75, RIB, cap='fire/cylinder_head', ends='b', fit=True)
    model.tube('y', 3.9, 8, 2.9, 0.8, 13.5, 14.4, CAST).tube('y', 10.8, 8, 4.3, 0.8, 13.25, 14.15, CAST)
    model.box(5.5, 12, 9.5, 8, 13.25, 10.75, 'trim:copper').box(2.5, 11.5, 4.25, 5.25, 14, 5.5, WROUGHT).box(9.5, 11.25, 2.9, 12, 14, 4.2, WROUGHT)
    model.cyl('x', 4.75, 8, 0.9, 0, 16, 'trim:steel')

    def works(x, up, slide=0.0):  # throws, rod and crosshead
        for side in (-1.4, 0.8):
            model.box(x + side, 3.25 + (0.5 * up), 7.1, x + side + 0.6, 6 + up * 0.5, 8.9, BRIGHT)
        model.box(x - 0.6, 5.25 + up * 0.75, 7.6, x + 0.6, 9, 8.4, 'trim:wrought', hide='u')
        model.box(x - 0.9, 7.6 + slide, 6.9, x + 0.9, 8.6 + slide, 9.1, 'trim:brass')

    def tail_rod(x, cover, up):  # the piston rod carried on through the top cover: shows which way the piston stands
        model.cyl('y', x, 8, 1.1, cover, cover + 0.5, 'trim:brass').cyl('y', x, 8, 0.65, cover + 0.5, 16 if up > 0 else cover + 0.8, 'trim:steel')

    for x, up, cover in ((3.9, 1, 14), (10.8, -1, 13.75)):
        tail_rod(x, cover, -up if run else up)
        if not run:
            works(x, up)
            continue
        with model.ghost():
            model.cyl('y', x, 8, 0.95, cover + 0.5, 16, 'trim:steel')
        works(x, -up, slide=0.35 if up < 0 else -1.6)
        with model.ghost():
            works(x, up, slide=-1.6 if up < 0 else 0.35)
            for side in (-1.4, 0.8):  # the circle the throw sweeps, out past the columns
                model.cyl('x', 4.75, 8, 2.7, x + side + 0.05, x + side + 0.55, BRIGHT)
            model.box(x - 0.6, 4.4, 5, x + 0.6, 9, 5.8, 'trim:wrought', hide='u', rot=('x', -22.5, (x, 9, 8)))
            model.box(x - 0.6, 4.4, 10.2, x + 0.6, 9, 11, 'trim:wrought', hide='u', rot=('x', 22.5, (x, 9, 8)))
    model.gear('x', 4.75, 8, 2.4, 14.6, 15.6, 'trim:steel')
    for x in (1.5, 7.75, 14):
        model.box(x - 0.75, 2, 7, x + 0.75, 3.95, 9, CAST, hide='d')
    return gauge(model, 7.4, 13, 3).box(6.9, 10, 3, 7.9, 11.5, 3.8, 'trim:brass', hide='d')


def steam_turbine(run=False):
    """A split steel casing growing from the steam end to the exhaust, on two pedestals, shaft right through.
    Everything that turns is inside but the couplings, bolted at rest and a whirl when it runs with its valve open."""
    lift = 1 if run else 0
    model = bed_plate(Model('fire/steel_plate'), 2)
    model.box(1, 2, 5.5, 3, 5, 10.5, CAST, hide='d').box(13, 2, 5.5, 15, 5, 10.5, CAST, hide='d')
    model.cyl('x', 7.5, 8, 1, 0, 16, 'trim:steel')
    model.cyl('x', 7.5, 8, 2.4, 0.75, 3.25, STEEL, cap='fire/steel_disc', fit=True).cyl('x', 7.5, 8, 2.4, 12.75, 15.25, STEEL, cap='fire/steel_disc', fit=True)
    model.cyl('x', 7.5, 8, 3.6, 3.25, 5.75, STEEL, ends='a').cyl('x', 7.5, 8, 4.7, 5.75, 8.75, 'fire/steel_plate', ends='a')
    model.cyl('x', 7.5, 8, 5.6, 8.75, 12.75, 'fire/steel_plate')
    model.box(3, 7, 2.1, 13, 8, 13.9, BRIGHT)  # the joint flange, bolted
    for x in (4, 6.5, 9, 11.5):
        for z in (1.9, 13.6):
            model.box(x, 6.6, z + 0.1, x + 0.9, 8.4, z + 0.8, 'trim:steel')
    model.box(6, 2, 4, 12, 3.5, 12, CAST, hide='d')
    for a, b in ((0.35, 0.75), (15.25, 15.65)):
        if run:
            with model.ghost():
                model.cyl('x', 7.5, 8, 3.1, a - 0.3, b + 0.3, BRIGHT)
        else:
            for y, z in ((6, 6.5), (6, 9.5), (9, 6.5), (9, 9.5)):  # coupling bolts
                model.box(a, y - 0.4, z - 0.4, b, y + 0.4, z + 0.4, 'trim:cast')
    if run:
        with model.ghost(faint=True):
            for a, b in ((0.75, 3.25), (12.75, 15.25)):
                model.cyl('x', 7.5, 8, 2.9, a, b, STEEL)
    model.box(4, 10.5, 6, 7, 13.5, 10, WROUGHT).cyl('y', 5.5, 8, 0.5, 13.5, 15 + lift, 'trim:steel', ends='')
    model.wheel('y', 5.5, 8, 1.8, 15 + lift, 15.75 + lift, 'trim:paint', rim=0.7, hub=0.6, arm=0.6, n=4)
    model.box(4.5, 11, 2.5, 6.5, 13, 6, 'trim:copper', n='fit:tube_end')
    return gauge(model, 9.5, 15, 4.5, 1).box(9, 12, 4.75, 10, 12.6, 5.3, 'trim:brass')


def piston_blower(run=False):
    """An upright blowing cylinder between guide columns, the blast main leaving in front.
    run: the crosshead down on the cylinder, its inlet flaps open."""
    model = bed_plate(Model(PLATE), 2)
    model.cyl('y', 8, 9, 5, 2, 10, PLATE, cap='fire/cylinder_head', ends='b', fit=True)
    model.tube('y', 8, 9, 5.4, 0.8, 2, 3, CAST).tube('y', 8, 9, 5.4, 0.8, 9.5, 10.5, CAST)
    for x in (1, 13.5):
        model.box(x, 2, 8.25, x + 1.5, 14.5, 9.75, CAST, hide='d')
    model.box(1, 14.5, 8, 15, 15.75, 10, CAST).cyl('y', 8, 9, 0.7, 10.25, 14.5, 'trim:steel', ends='')

    def crosshead(y):
        model.box(2.5, y, 8.25, 13.5, y + 1, 9.75, 'trim:brass').cyl('y', 8, 9, 1.2, y - 0.4, y + 1.4, 'trim:steel')

    crosshead(10.7 if run else 12)
    if run:
        with model.ghost():
            crosshead(12)
        with model.ghost(faint=True):
            crosshead(13.2)
    for x in (4.5, 9.5):  # inlet flap valves on the cylinder head
        model.box(x, 10, 6, x + 2, 10.75, 7.5, 'trim:leather', hide='d', rot=('x', 22.5, (x + 1, 10.4, 7.5)) if run else None)
    model.tube('z', 8, 5, 2.25, 0.75, 0.5, 4.5, WROUGHT, inner='trim:black', ends='a').tube('z', 8, 5, 3, 1.25, 0, 1, CAST, inner='trim:black')
    return model.box(6.4, 3.4, 2, 9.6, 6.6, 2.5, 'trim:black', only='n')


def rolling_mill(run=False):
    """Two housings with a window each, a pair of grooved rolls between them, screws on top, tables front and back.
    The rolls carry the scale of the last bar in patches and end in four-winged wobblers: both run together in motion."""
    model = bed_plate(Model(CAST), 1.5)
    for x in (1.75, 11.75):
        for z in (4, 10):
            model.box(x, 1.5, z, x + 2.5, 13, z + 2, CAST, hide='ud')
        model.box(x, 1.5, 6, x + 2.5, 3, 10, CAST, hide='dns').box(x - 0.25, 12.5, 3.5, x + 2.75, 14.5, 12.5, CAST)
        for y in (5.25, 9.75):  # chocks
            model.box(x + 0.25, y - 1.4, 6, x + 2.25, y + 1.4, 10, 'trim:brass', hide='ns')
        model.cyl('y', x + 1.25, 8, 0.7, 11, 15.25, 'fire/screw_thread').wheel('y', x + 1.25, 8, 1.7, 15.25, 16, 'trim:paint', rim=0.6, hub=0.7, arm=0.5, n=4)
    for y in (5.25, 9.75):
        model.cyl('x', y, 8, 2.1, 4.25, 11.75, BRIGHT).cyl('x', y, 8, 1, 0.5, 15.5, 'trim:steel')
        if run:
            model.cyl('x', y, 8, 1.3, 14.6, 16, CAST)
            with model.ghost():
                model.cyl('x', y, 8, 2.1, 14.7, 15.9, CAST)
                model.cyl('x', y, 8, 2.75, 4.35, 11.65, BRIGHT)
                model.cyl('x', y, 8, 1.7, 0.1, 1.6, 'trim:steel')
        else:
            model.spokes('x', y, 8, 2.1, 1.3, 14.6, 16, CAST)  # wobbler couplings
            for x, turn in ((4.5, 0), (7.1, 45), (9.6, 0)):
                model.box(x, y - 0.85, 5.8, x + 1.3, y + 0.85, 10.2, 'trim:cast', only='ns', rot=('x', turn, (x, y, 8)) if turn else None)
        for x in (6, 8.5):  # collars that shape the pass
            model.cyl('x', y, 8, 2.35, x, x + 1, STEEL)
    for z in (1.25, 13.25):
        model.box(4.5, 4.5, z, 11.5, 5.25, z + 1.5, WROUGHT).cyl('x', 6, z + 0.75, 0.75, 4.25, 11.75, 'trim:steel')
        for x in (4.5, 10.5):
            model.box(x, 1.5, z + 0.25, x + 1, 4.5, z + 1.25, CAST, hide='ud')
    return model


# ---------------------------------------------------------------------------
# Machine tools
# ---------------------------------------------------------------------------

def treadle_lathe(run=False):
    """A wooden bed with a flywheel and treadle under it, the work held between headstock and tailstock."""
    model = Model(OAK)
    for x in (1, 13):
        for z in (4, 11):
            model.box(x, 0, z, x + 1.75, 8, z + 1.5, POST, hide='u')
        model.box(x + 0.25, 1.5, 5.5, x + 1.5, 2.5, 11, OAK, hide='ns')
    for z in (4, 9.5):
        model.box(0, 8, z, 16, 9.5, z + 3, OAK)
    model.box(1, 9.5, 5, 4, 13.5, 11.5, OAK, hide='d').box(12.25, 9.5, 5.5, 14.5, 13, 11, OAK, hide='d')
    model.cyl('x', 11.75, 8, 0.6, 4, 12.5, 'trim:steel').cyl('x', 11.75, 8, 1.4, 6, 11, COPPER).cyl('x', 11.75, 8, 1.6, 4.1, 5, 'trim:wrought')
    model.cyl('x', 11.75, 8, 2.25, 0, 1, OAK).handwheel('x', 11.75, 8, 1.8, 14.75, 'trim:wrought')
    model.box(6, 9.5, 4, 11, 10.25, 5.5, WROUGHT, hide='d').box(8, 10.25, 4.25, 9, 11.75, 5.25, 'trim:wrought').box(8.25, 11.75, 3, 8.75, 12.25, 6.75, 'trim:steel')
    model.wheel('x', 5, 8, 4.25, 3.25, 4.5, CAST, rim=1, hub=1).cyl('x', 5, 8, 0.6, 1.5, 14, 'trim:steel')
    for z in (4.9, 10.4):  # the cord from wheel to mandrel
        model.box(0.4, 6, z, 0.8, 11.5, z + 0.4, 'trim:rope')
    model.box(3, 0.5, 2.5, 13, 1.25, 5, OAK).box(8, 1.25, 4.5, 8.6, 5, 5.1, 'trim:wrought')
    return model.cyl('x', 5, 8, 2.9, 0.2, 1, OAK)


def boring_mill(run=False):
    """A cylinder casting strapped to the table, a boring bar right through it, carried in a bearing at each end.
    run: the cutter head has come out at the near end, whirling."""
    model = bed_plate(Model(CAST), 4)
    model.box(4, 4, 3, 12, 5, 13, 'fire/planed_table', hide='d')
    model.tube('x', 9, 8, 4, 1.1, 4.5, 11.5, WROUGHT, inner=BRIGHT).tube('x', 9, 8, 4.4, 1.4, 4, 5, CAST).tube('x', 9, 8, 4.4, 1.4, 11, 12, CAST)
    for x in (6, 9):
        model.box(x, 5, 3.4, x + 1, 9, 4, 'trim:steel').box(x, 5, 12, x + 1, 9, 12.6, 'trim:steel').box(x, 12.9, 6, x + 1, 13.5, 10, 'trim:steel')
    model.cyl('x', 9, 8, 1, 0, 16, BRIGHT)
    if run:
        model.box(2.9, 5.6, 7.4, 3.8, 12.4, 8.6, 'trim:brass', rot=('x', 22.5, (3.3, 9, 8)))
        with model.ghost():
            model.cyl('x', 9, 8, 3.6, 2.95, 3.75, 'trim:brass')
            model.cyl('x', 9, 8, 1.5, 12.2, 13.2, BRIGHT)
        with model.ghost(faint=True):
            model.cyl('x', 9, 8, 1.6, 0.1, 0.7, BRIGHT)
    else:
        model.box(7.5, 9.5, 7.5, 8.5, 12, 8.5, 'trim:brass')
    for x in (0.75, 13.25):
        model.box(x, 4, 5.5, x + 2, 8, 10.5, CAST, hide='d').cyl('x', 9, 8, 2, x, x + 2, CAST)
    model.gear('x', 9, 8, 2.8, 15, 15.75, 'trim:steel')
    return model.box(2, 1.5, 0.5, 6, 3, 1, 'trim:brass', n='fire/screw_thread').handwheel('z', 11, 2.5, 1.8, 0)


def screw_lathe(run=False):
    """Iron bed on two pedestals: geared headstock, slide rest on the ways, lead screw along the front, tailstock.
    run: the slide rest has travelled along the screw to the headstock, chuck and gears are a whirl."""
    model = Model(CAST)
    for x in (0.5, 12):
        model.box(x, 0, 4, x + 3.5, 1, 13, CAST).box(x + 0.5, 1, 5, x + 3, 6, 12, CAST, hide='ud')
    model.box(0, 6, 4, 16, 8, 13, CAST).box(0, 8, 4.5, 16, 8.5, 6, BRIGHT, hide='d').box(0, 8, 11, 16, 8.5, 12.5, BRIGHT, hide='d')
    model.box(0.5, 8, 5, 4, 13, 12, CAST, hide='d').cyl('x', 11, 8.5, 1.9, 4, 5, STEEL).cyl('x', 11, 8.5, 0.7, 5, 12.5, BRIGHT)
    model.gear('x', 11, 8.5, 2.4, 0.1, 0.7, 'trim:brass').gear('x', 7, 6.5, 2, 0.1, 0.7, 'trim:brass')
    model.box(12.5, 8.5, 5.5, 15, 12, 11.5, CAST, hide='d').handwheel('x', 11, 8.5, 1.7, 15.2)

    def slide_rest(x):
        model.box(x, 8.5, 4, x + 3.5, 9.5, 13, WROUGHT, hide='d').box(x + 0.5, 9.5, 4, x + 3, 10.5, 7, STEEL, hide='d')
        model.box(x + 1.25, 10.5, 5, x + 2.25, 11.25, 7.6, 'trim:steel')
        model.box(x, 5, 2.75, x + 3.5, 9, 4, WROUGHT, n=(WROUGHT, [4, 4, 8, 8])).handwheel('z', x + 1.75, 7.5, 1.5, 2)

    slide_rest(5.2 if run else 6.5)
    if run:
        with model.ghost():
            slide_rest(7.1)
            model.cyl('x', 11, 8.5, 2.5, 4.1, 4.9, STEEL)
        with model.ghost(faint=True):
            slide_rest(9)
    return model.cyl('x', 5.25, 3.25, 0.6, 1, 15, 'fire/screw_thread').box(0.5, 4.5, 2.75, 1.5, 6.5, 4, CAST).box(14.5, 4.5, 2.75, 15.5, 6.5, 4, CAST)


def planer(run=False):
    """A slotted table running on a long bed between two uprights; the cross rail carries the tool head.
    run: the table at the far end of its travel."""
    model = Model(CAST)
    model.box(3, 0, 0, 13, 4, 16, CAST).box(4, 4, 0, 6, 5, 16, BRIGHT, hide='d').box(10, 4, 0, 12, 5, 16, BRIGHT, hide='d')

    def table(z):
        model.box(3, 5, z, 13, 6.5, z + 12, STEEL, u='fire/planed_table').box(6, 6.5, z + 2, 10, 8, z + 6, WROUGHT, hide='d')

    table(5.5 if run else 1)
    if run:
        with model.ghost():
            table(2.8)
        with model.ghost(faint=True):
            table(0.2)
    for x in (1, 13):
        model.box(x, 0, 7, x + 2, 14.5, 12, CAST).box(x - 0.5 if x == 1 else x, 0, 6.5, x + 2 if x == 1 else x + 2.5, 2, 12.5, CAST)
    model.box(1, 14, 7.5, 15, 15.5, 11.5, CAST).box(2.5, 9.75, 5.5, 13.5, 12, 7, BRIGHT)
    model.box(6.5, 9, 4, 9.5, 12.75, 5.5, CAST).box(7.5, 8, 4.25, 8.5, 9, 5.25, 'trim:steel').handwheel('y', 8, 4.75, 1.3, 13)
    model.box(7.75, 12.75, 4.5, 8.25, 13, 5, 'trim:steel').cyl('x', 10.9, 5.2, 0.4, 2, 14, 'fire/screw_thread')
    return model.gear('x', 4.5, 9.5, 2.6, 15.2, 16, 'trim:brass').handwheel('x', 10.9, 5.2, 1.4, 14.2)


def grinder(run=False):
    """A guarded abrasive wheel over a sliding table, on a cast pedestal.
    run: the table at the other end of its travel, a haze round the wheel and the pulley."""
    model = Model(CAST)
    model.box(2, 0, 3, 14, 1.5, 14, CAST).box(3.5, 1.5, 4.5, 12.5, 6, 13, CAST, hide='d')
    model.box(2, 5, 3, 14, 6, 8, CAST, hide='u')

    def table(x):
        model.box(x, 6, 2, x + 12.5, 7, 9, BRIGHT, u='fire/planed_table').box(x + 2.5, 7, 3, x + 6.5, 7.75, 5.2, WROUGHT, hide='d')

    table(3.3 if run else 0.2)
    if run:
        with model.ghost():
            table(1.8)
            model.cyl('x', 10, 9.5, 4, 6.6, 9.4, 'fire/abrasive')
            model.cyl('x', 10, 9.5, 2.4, 13.1, 14.4, OAK)
        with model.ghost(faint=True):
            table(0.2)
    model.box(3.5, 6, 9.5, 5.5, 11, 13.5, CAST, hide='d').box(10.5, 6, 9.5, 12.5, 11, 13.5, CAST, hide='d')
    model.cyl('x', 10, 9.5, 3.6, 6.75, 9.25, 'fire/abrasive').cyl('x', 10, 9.5, 0.8, 2.5, 14, 'trim:steel').cyl('x', 10, 9.5, 1.4, 6.25, 9.75, 'trim:brass')
    model.box(6.25, 13, 7.5, 9.75, 14, 13.75, WROUGHT).box(6.25, 6.5, 13, 9.75, 13, 13.75, WROUGHT, hide='u')
    model.cyl('x', 10, 9.5, 2, 13, 14.5, OAK).box(13.5, 1.5, 7.6, 14, 10, 7.9, 'fit:belt')
    return model.handwheel('z', 3.5, 4, 1.7, 2).handwheel('z', 12, 4, 1.4, 2).box(3.2, 3.6, 2.5, 3.8, 4.4, 4.5, 'trim:steel').box(11.7, 3.6, 2.5, 12.3, 4.4, 4.5, 'trim:steel')


# ---------------------------------------------------------------------------

LIT = {
    'beehive_oven': beehive_oven, 'byproduct_oven': byproduct_oven, 'blast_furnace_hearth': blast_furnace_hearth,
    'blast_tuyere': blast_tuyere, 'iron_tap_hole': iron_tap_hole, 'slag_notch': slag_notch, 'charging_bell': charging_bell,
    'hot_blast_stove': hot_blast_stove, 'sand_bed': sand_bed, 'puddling_furnace': puddling_furnace,
    'crucible_steel_furnace': crucible_steel_furnace, 'acid_converter': lambda lit: converter('silica_bricks', lit),
    'basic_converter': lambda lit: converter('dolomite_bricks', lit), 'open_hearth': open_hearth,
    'copper_boiler': copper_boiler, 'iron_boiler': iron_boiler, 'steel_boiler': steel_boiler,
}
MACHINES = {
    'piston_blower': piston_blower, 'rolling_mill': rolling_mill, 'atmospheric_engine': atmospheric_engine, 'watt_engine': watt_engine,
    'high_pressure_engine': high_pressure_engine, 'compound_engine': compound_engine, 'steam_turbine': steam_turbine,
    'treadle_lathe': treadle_lathe, 'boring_mill': boring_mill, 'screw_lathe': screw_lathe, 'planer': planer, 'grinder': grinder,
}
CUBES = ['silica_bricks', 'dolomite_bricks']


def build():
    for name in CUBES:
        write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
        plain_states(name, {'': name})
    heap('coal_heap').write('coal_heap')
    heap('coal_heap_lit', 'fire/embers').write('coal_heap_lit')
    heap('coked_heap').write('coked_heap')
    plain_states('coal_heap', {'lit=false': 'coal_heap', 'lit=true': 'coal_heap_lit'})
    plain_states('coked_heap', {'': 'coked_heap'})
    for name, make in LIT.items():
        for lit in [False, True]:
            make(lit).write(name + ('_lit' if lit else ''))
        facing_states(name, {'lit=false': name, 'lit=true': f'{name}_lit'})
    for name, make in MACHINES.items():
        # Every machine has a second model (docs/033): wheels and gears blurred, and what moves to and fro drawn at the
        # other end of its stroke with after-images behind it.
        make().write(name)
        Model.spinning = True
        make(run=True).write(name + '_running')
        Model.spinning = False
        facing_states(name, {'running=false': name, 'running=true': name + '_running'})

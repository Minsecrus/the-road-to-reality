"""Haulage (docs/018, the com.trtr.haulage module): back basket, ox cart, steam locomotive.

The vehicles are entities, but they are drawn from ordinary block models (block/haulage_*), one per moving part, so they
are built with the same kit as the machines and render_models.py can draw them.
"""
from model_kit.mech import At, Band, Beam, Boards, Shape, facing_states, item_from_block
from trtr_gen import drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

IRON, CAST, OAK, DARK, WET, PALE = 'mech_iron', 'mech_cast', 'mech_oak', 'mech_dark', 'mech_wet', 'mech_pale'


def display(gui_scale, gui_shift=(0, 0, 0), gui=(30, 225, 0), hand=0.45, ground=0.4):
    """How an item drawn from a block model sits in the inventory, the hand and on the ground."""
    return {
        'gui': {'rotation': list(gui), 'translation': list(gui_shift), 'scale': [gui_scale] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [ground] * 3},
        'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [hand] * 3},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [hand * 0.8] * 3},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [hand] * 3},
        'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [hand] * 3}}


def item_view(name, model, **options):
    write(f'assets/trtr/models/item/{name}.json', {'parent': f'trtr:block/{model}', 'display': display(**options)})


# ---------------------------------------------------------------------------------------------------------
# Back basket: a tall withy basket, wider at the mouth, with two straps on the side that lies against the back.
# ---------------------------------------------------------------------------------------------------------
WEAVE, INNER, RIM = 'wicker_basket', 'wicker_basket_inner', 'wicker_basket_top'
m = Shape('haulage_back_basket', WEAVE, cutout=True)
m.box((4, 2, 5.5), (12, 3, 10.5), WEAVE)
for x0, x1, z0, z1, y0, y1 in ((3.5, 12.5, 5, 11, 3, 8), (3, 13, 4.5, 11.5, 8, 13), (2.6, 13.4, 4.1, 11.9, 13, 14)):
    m.box((x0, y0, z0), (x1, y1, z0 + 1), WEAVE, faces={'south': INNER, 'up': RIM})
    m.box((x0, y0, z1 - 1), (x1, y1, z1), WEAVE, faces={'north': INNER, 'up': RIM})
    m.box((x0, y0, z0 + 1), (x0 + 1, y1, z1 - 1), WEAVE, faces={'east': INNER, 'up': RIM}, skip=('north', 'south'))
    m.box((x1 - 1, y0, z0 + 1), (x1, y1, z1 - 1), WEAVE, faces={'west': INNER, 'up': RIM}, skip=('north', 'south'))
for x in (4.6, 10.2):
    m.box((x, 3.5, 11.6), (x + 1.2, 12.6, 12.2), 'mech_bellows_leather')
    m.box((x, 12.6, 11.6), (x + 1.2, 13.4, 13), 'mech_bellows_leather')
m.save()
item_view('back_basket', 'haulage_back_basket', gui_scale=0.95, gui=(25, 205, 0))
shapeless('back_basket', ['wicker_basket', 'rope', 'rope'])
unlock('back_basket', 'wicker_basket')
write('data/trtr/curios/entities/haulage.json', {'entities': ['minecraft:player'], 'slots': ['back']})
tag('item', 'back', ['trtr:back_basket'], namespace='curios')

# ---------------------------------------------------------------------------------------------------------
# Ox cart: the axle is at z = 18, 12 texels up; the shafts run forward (north) along both sides of the animal.
# Bed and wheel are two models (the wheels turn); the item shows both.
# ---------------------------------------------------------------------------------------------------------
def spoked_wheel(m, x, centre, radius):
    """An iron-tyred wooden wheel in the plane x .. x + 2, centre = (z, y)."""
    m.ring('x', centre, radius - 2.6, radius - 0.5, x, x + 2, OAK, count=16)
    m.ring('x', centre, radius - 0.5, radius, x + 0.1, x + 1.9, IRON, count=16)
    m.rays('x', centre, -0.6, 0.6, 1.6, radius - 2.4, x + 0.5, x + 1.5, PALE, count=8)
    m.disc('x', centre, 4, x - 0.5, x + 2.5, f'{DARK}_round', Beam(DARK, 'x'))


def cart_bed(m):
    side = Boards('mech_oak_boards', 'z')
    for z0, z1 in ((5, 18), (18, 31)):
        m.box((-1, 13, z0), (7, 14, z1), side)
        m.box((7, 13, z0), (17, 14, z1), side)
        for x in (-1, 16):
            m.box((x, 14, z0), (x + 1, 17.4, z1), Beam(OAK, 'z'))
            m.box((x, 19, z0), (x + 1, 22, z1), Beam(OAK, 'z'))
    for z in (5, 17.2, 29.6):
        for x in (-1.6, 16.6):
            m.box((x, 12, z), (x + 1, 23, z + 1.4), Beam(DARK, 'y'))
    for z in (5, 30):
        m.box((0, 14, z), (16, 19, z + 1), Boards('mech_oak_boards', 'x'))
    m.box((0, 19, 5), (16, 20, 10), Boards('mech_oak_boards', 'x'))  # the driver's bench
    for x in (0.5, 14):
        m.beam((x, 11.4, -16), (x + 1.5, 12.9, 30), 'z', DARK)
    m.beam((-4, 11, 17), (20, 13, 19), 'x', DARK)
    m.box((2, 11.2, -4), (14, 12.6, -2.6), Beam(DARK, 'x'))
    for x in (0.4, 13.9):
        m.box((x, 11.2, -15), (x + 1.7, 13.1, -13.4), Band(IRON, 'z'))


m = Shape('haulage_ox_cart', 'mech_oak_boards', cutout=True)
cart_bed(m)
m.save()
m = Shape('haulage_cart_wheel', 'mech_oak_boards', cutout=True)
spoked_wheel(m, 7, (8, 8), 12)
m.save()
m = Shape('haulage_ox_cart_item', 'mech_oak_boards', cutout=True)
cart_bed(m)
for x in (-4, 18):
    spoked_wheel(m, x, (18, 12), 12)
m.save()
item_view('ox_cart', 'haulage_ox_cart_item', gui_scale=0.29, gui_shift=(-0.7, -1, 0), hand=0.25, ground=0.25)
shaped('ox_cart', ['RPP', 'PPP', 'WSW'], {'R': 'rope', 'P': '#minecraft:planks', 'W': 'wheel_spoke', 'S': 'wooden_shaft'})
unlock('ox_cart', 'wheel_spoke')

lang({
    'item.trtr.back_basket': ('背篓', 'Back Basket'),
    'key.trtr.back_basket': ('打开背着的背篓', 'Open Worn Back Basket'),
    'tooltip.trtr.back_basket': ('右键打开，潜行右键背上。背包满了，捡的东西落进背篓；背着走慢一成',
                                 'Use to open, sneak-use to put it on. When your pockets are full, pickups go into it; you walk a tenth slower'),
    'item.trtr.ox_cart': ('牛车', 'Ox Cart'),
    'entity.trtr.ox_cart': ('牛车', 'Ox Cart'),
    'tooltip.trtr.ox_cart': ('牵着牛或马右键车套上；坐上去朝哪看就往哪走，在路上快得多。潜行右键装卸，手拿拴绳右键解套',
                             'Lead a cow or a horse up and use the cart to hitch it; ride it and it goes where you look, much faster on a road. Sneak-use for the load, use a lead to unhitch'),
    'message.trtr.cart_no_animal': ('没有套牲口：牵一头牛或马来，右键车', 'Nothing hitched: lead a cow or a horse here and use the cart'),
})

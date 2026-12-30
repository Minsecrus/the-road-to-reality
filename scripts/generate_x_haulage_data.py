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

lang({
    'item.trtr.back_basket': ('背篓', 'Back Basket'),
    'key.trtr.back_basket': ('打开背着的背篓', 'Open Worn Back Basket'),
    'tooltip.trtr.back_basket': ('右键打开，潜行右键背上。背包满了，捡的东西落进背篓；背着走慢一成',
                                 'Use to open, sneak-use to put it on. When your pockets are full, pickups go into it; you walk a tenth slower'),
})

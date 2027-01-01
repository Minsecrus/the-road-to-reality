"""Handwork module (docs/056): the places where ore is broken, ore is washed and hides are scraped."""
from itertools import product

from model_kit.fire import Model
from model_kit.states import apply, write_multipart
from trtr_gen import FACING_ROTATION, block_item_model, drops_self, lang, shaped, surface_model, tag, unlock, write

# ---- ore on a rock: the ore itself is drawn from its item (HandworkClient); the block only shows the splinters around it
surface_model('ore_on_rock', [0, 0.15, 0], [16, 0.15, 16], 'handwork/rock_chips', cutout=True)
write('assets/trtr/blockstates/ore_on_rock.json', {'variants': {'': {'model': 'trtr:block/ore_on_rock'}}})

# ---- the sieve at rest in the water: a bent hoop with a bast mesh, carried on two sticks. Silt thins out as it is shaken.
for silt in range(4):
    sieve = Model('fire/pole', render='cutout')
    for z in (4, 11):
        sieve.box(0, 11, z, 16, 12, z + 1, 'trim:dark_oak', n=('fire/pole', [0, 0, 1, 16], 90), s=('fire/pole', [5, 0, 6, 16], 90),
                  u=('fire/pole', [0, 0, 1, 16], 90), d=('fire/pole', [3, 0, 4, 16], 90))
    rim = 'minecraft:block/stripped_oak_log'
    for box in ((1, 1, 15, 2), (1, 14, 15, 15), (1, 2, 2, 14), (14, 2, 15, 14)):
        x0, z0, x1, z1 = box
        sieve.box(x0, 12, z0, x1, 15.5, z1, rim, u='trim:oak', d='trim:oak',
                  hide='' if z1 - z0 == 1 else 'ns')
    sieve.box(2, 13, 2, 14, 13, 14, 'handwork/sieve_mesh', only='ud')
    if silt:
        sieve.box(2, 13 + 0.15 * silt, 2, 14, 13 + 0.15 * silt, 14, f'handwork/silt_{silt}', only='ud')
    sieve.write(f'resting_sieve_{silt}')
write('assets/trtr/blockstates/resting_sieve.json', {'variants': {
    f'silt={silt},waterlogged={wet}': {'model': f'trtr:block/resting_sieve_{silt}'} for silt in range(4) for wet in ('false', 'true')}})

# ---- the scraping beam: half a peeled log on a slant, its low end to the north, where the scraper stands
TILT = ('x', -22.5, (8, 8, 8))
LOG, END = 'minecraft:block/stripped_oak_log', 'minecraft:block/stripped_oak_log_top'


def beam():
    model = Model('fire/pole', render='cutout')
    model.box(4.5, 6, 0.2, 11.5, 9, 15.8, LOG, rot=TILT, u=(LOG, [4, 0, 11, 16]), d=(LOG, [4, 0, 11, 16]), e=(LOG, [0, 0, 3, 16], 90),
              w=(LOG, [0, 0, 3, 16], 90), n=(END, [4, 6, 11, 9]), s=(END, [4, 6, 11, 9]))
    model.box(5.5, 9, 0.2, 10.5, 10, 15.8, LOG, rot=TILT, hide='d', u=(LOG, [5, 0, 10, 16]), e=(LOG, [3, 0, 4, 16], 90), w=(LOG, [3, 0, 4, 16], 90),
              n=(END, [5, 5, 10, 6]), s=(END, [5, 5, 10, 6]))
    for x in (4, 10):
        model.box(x, 0, 13, x + 2, 10.5, 15, 'fire/pole')
    model.box(5, 0, 1, 11, 3.5, 3, 'fire/pole', u='trim:oak')
    return model


def sheet(strip, texture):
    """One third of a hide lying over the beam, its flanks hanging."""
    z0, z1 = 1.5 + 13 * strip / 3, 1.5 + 13 * (strip + 1) / 3
    hide = Model(texture, render='cutout')
    along = [z0, z1]
    hide.box(3.9, 10.1, z0, 12.1, 10.5, z1, texture, rot=TILT, hide=''.join(s for s, inner in (('n', strip), ('s', 2 - strip)) if inner),
             u=(texture, [4, along[0], 12, along[1]]))
    ragged = (0.6, 0, 1)[strip]
    for x0, x1, side in ((3.5, 3.9, 'w'), (12.1, 12.5, 'e')):
        hide.box(x0, 4.6 + ragged, z0, x1, 10.5, z1, texture, rot=TILT, hide=''.join(s for s, inner in (('n', strip), ('s', 2 - strip)) if inner),
                 **{s: (texture, [0, along[0], 6, along[1]], 90) for s in 'ew'})
    return hide


beam().write('scraping_beam')
for strip, (look, texture) in product(range(3), (('raw', 'handwork/hide_flesh'), ('clean', 'handwork/hide_clean'))):
    sheet(strip, texture).write(f'scraping_beam_{look}_{strip}')
waiting = Model('handwork/hide_flesh')
waiting.box(5, 0, 9, 11, 1.2, 12.9, 'handwork/hide_flesh').box(5.4, 1.2, 9.3, 10.7, 2.2, 12.7, 'handwork/hide_flesh', hide='d')
waiting.write('scraping_beam_waiting')
scraped = Model('handwork/hide_clean')
scraped.box(4.6, 0, 3.6, 11.3, 1, 7.6, 'handwork/hide_clean').box(5, 1, 3.9, 11, 1.8, 7.3, 'handwork/hide_clean', hide='d')
scraped.write('scraping_beam_scraped')
parts = []
for facing, turn in FACING_ROTATION.items():
    parts.append((apply('scraping_beam', y=turn), {'facing': facing}))
    for strip in range(3):
        for look, clean in (('raw', 0), ('clean', 1)):  # hide: one more than the bits of the strips that are clean
            parts.append((apply(f'scraping_beam_{look}_{strip}', y=turn), {
                'facing': facing, 'hide': '|'.join(str(bits + 1) for bits in range(7) if bits >> strip & 1 == clean)}))
    parts.append((apply('scraping_beam_waiting', y=turn), {'facing': facing, 'waiting': 'true'}))
    parts.append((apply('scraping_beam_scraped', y=turn), {'facing': facing, 'scraped': 'true'}))
write_multipart('scraping_beam', parts)
block_item_model('scraping_beam')
drops_self('scraping_beam')
shaped('scraping_beam', ['L ', 'SS'], {'L': '#minecraft:logs', 'S': 'minecraft:stick'})
unlock('scraping_beam', 'hide')
tag('block', 'mineable/axe', ['trtr:scraping_beam', 'trtr:resting_sieve'], 'minecraft')

lang({
    'block.trtr.ore_on_rock': ('石面上的矿', 'Ore on a Rock'),
    'block.trtr.resting_sieve': ('水里的筛子', 'Sieve in the Water'),
    'block.trtr.scraping_beam': ('刮皮桩', 'Scraping Beam'),
    'message.trtr.rock_too_soft': ('这石头比矿还软，垫不住，换块硬的', 'This rock is softer than the ore and would break first; find a harder one'),
})

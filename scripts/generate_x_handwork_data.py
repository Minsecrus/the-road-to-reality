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

# ---- the chopping block (docs/055 #41): a stout stump for splitting logs into firewood bundles
BARK, BARK_END = 'minecraft:block/oak_log', 'minecraft:block/oak_log_top'
stump = Model(BARK)
stump.box(3.5, 0, 3.5, 12.5, 10, 12.5, BARK, u=(BARK_END, [3, 3, 12, 12]), d=(BARK_END, [3, 3, 12, 12]))
stump.write('chopping_block')

log_whole = Model(BARK)
log_whole.box(5, 10, 5, 11, 16, 11, BARK, u=(BARK_END, [5, 5, 11, 11]), hide='d')
log_whole.write('chopping_block_log_1')

log_split1 = Model(BARK)
log_split1.box(4.5, 10, 5, 7.7, 16, 11, BARK, e=(LOG, [5, 0, 11, 6]), u=(BARK_END, [4, 5, 8, 11]), hide='d')
log_split1.box(8.3, 10, 5, 11.5, 16, 11, BARK, w=(LOG, [5, 0, 11, 6]), u=(BARK_END, [8, 5, 12, 11]), hide='d')
log_split1.write('chopping_block_log_2')

log_split2 = Model(BARK)
for x0, x1 in ((4.2, 7.3), (8.7, 11.8)):
    for z0, z1 in ((4.2, 7.3), (8.7, 11.8)):
        log_split2.box(x0, 10, z0, x1, 15.5, z1, LOG, u=('green_firewood_stack_end', [2, 2, 6, 6]), hide='d')
log_split2.write('chopping_block_log_3')

chop_wait = Model(BARK)
chop_wait.box(12.8, 0, 2, 15.8, 3.2, 14, BARK,
              e=(BARK, [0, 0, 3, 12], 90), w=(BARK, [0, 0, 3, 12], 90),
              n=(BARK_END, [4, 4, 12, 12]), s=(BARK_END, [4, 4, 12, 12]))
chop_wait.write('chopping_block_waiting')

chop_split = Model('firewood_stack_side')
chop_split.box(0.2, 0, 2.5, 3.2, 2, 13.5, 'firewood_stack_side',
               n=('green_firewood_stack_end', [1, 1, 5, 4]), s=('green_firewood_stack_end', [1, 1, 5, 4]))
chop_split.box(0.6, 2, 3, 3.1, 3.8, 13, 'firewood_stack_side', hide='d',
               n=('green_firewood_stack_end', [2, 1, 5, 4]), s=('green_firewood_stack_end', [2, 1, 5, 4]))
chop_split.write('chopping_block_split')

chop_parts = []
for facing, turn in FACING_ROTATION.items():
    chop_parts.append((apply('chopping_block', y=turn), {'facing': facing}))
    for stage in (1, 2, 3):
        chop_parts.append((apply(f'chopping_block_log_{stage}', y=turn), {'facing': facing, 'log': str(stage)}))
    chop_parts.append((apply('chopping_block_waiting', y=turn), {'facing': facing, 'waiting': 'true'}))
    chop_parts.append((apply('chopping_block_split', y=turn), {'facing': facing, 'split': 'true'}))
write_multipart('chopping_block', chop_parts)
block_item_model('chopping_block')
drops_self('chopping_block')
shaped('chopping_block', ['L', 'S'], {'L': '#minecraft:logs', 'S': 'loose_stone'})
unlock('chopping_block', 'flint_axe')
tag('block', 'mineable/axe', ['trtr:scraping_beam', 'trtr:resting_sieve', 'trtr:chopping_block'], 'minecraft')

lang({
    'block.trtr.ore_on_rock': ('石面上的矿', 'Ore on a Rock'),
    'block.trtr.resting_sieve': ('水里的筛子', 'Sieve in the Water'),
    'block.trtr.scraping_beam': ('刮皮桩', 'Scraping Beam'),
    'block.trtr.chopping_block': ('劈柴墩', 'Chopping Block'),
    'tooltip.trtr.chopping_block': ('把原木码上墩，拿斧头连续劈成湿木柴，收工空手抱走一捆柴；斧头照常磨损',
                                    'Stack logs on the block and chop them continuously with an axe; collect the split firewood bundle empty-handed'),
    'message.trtr.rock_too_soft': ('这石头比矿还软，垫不住，换块硬的', 'This rock is softer than the ore and would break first; find a harder one'),
})

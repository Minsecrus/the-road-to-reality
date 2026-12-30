"""Stockpile module (docs/018 bulk goods): the bulk pile's models and states, what counts as bulk goods, translations."""
from trtr_gen import lang, tag, write

FORMS = ('lumps', 'grains', 'powder')
# Lumps stand out of the bed; grains and powder lie level.
STONES = [((1, 2), (5, 6)), ((6, 0), (10, 4)), ((11, 2), (15, 5)), ((0, 7), (4, 11)), ((5, 5), (9, 9)), ((10, 6), (15, 10)),
          ((2, 12), (6, 16)), ((7, 10), (11, 14)), ((12, 11), (16, 15))]


def cube(top, texture, tint=True, bottom=0, x0=0, z0=0, x1=16, z1=16, faces=('up', 'north', 'south', 'east', 'west', 'down'), extra=None):
    """A block-aligned box: its texels continue from cell to cell; faces on the cell's own border are culled."""
    border = {'down': bottom == 0, 'up': top == 16, 'north': z0 == 0, 'south': z1 == 16, 'west': x0 == 0, 'east': x1 == 16}
    out = {}
    for face in faces:
        uv = {'up': [x0, z0, x1, z1], 'down': [x0, 16 - z1, x1, 16 - z0], 'north': [16 - x1, 16 - top, 16 - x0, 16 - bottom],
              'south': [x0, 16 - top, x1, 16 - bottom], 'west': [z0, 16 - top, z1, 16 - bottom],
              'east': [16 - z1, 16 - top, 16 - z0, 16 - bottom]}[face]
        out[face] = {'uv': uv, 'texture': texture, **({'tintindex': 0} if tint else {}), **({'cullface': face} if border[face] else {}),
                     **(extra or {})}
    return {'from': [x0, bottom, z0], 'to': [x1, top, z1], 'faces': out}


for layers in range(1, 9):
    height = 2 * layers
    for form in FORMS:
        if form == 'lumps' and layers < 8:
            bed = height - 1
            elements = [cube(bed, '#pile')]
            for i, ((x0, z0), (x1, z1)) in enumerate(STONES):
                top = height if (i + layers) % 3 else height - 0.4
                elements.append(cube(top, '#pile', bottom=bed, x0=x0, z0=z0, x1=x1, z1=z1, faces=('up', 'north', 'south', 'east', 'west')))
        else:
            elements = [cube(height, '#pile')]
        if form == 'lumps':  # alight: level, so that the embers lie on it
            write(f'assets/trtr/models/block/bulk_pile_lumps_flat_{layers}.json', {
                'parent': 'minecraft:block/block', 'textures': {'pile': 'trtr:block/bulk_pile_lumps', 'particle': 'trtr:block/bulk_pile_lumps'},
                'elements': [cube(height, '#pile')]})
        write(f'assets/trtr/models/block/bulk_pile_{form}_{layers}.json', {
            'parent': 'minecraft:block/block', 'textures': {'pile': f'trtr:block/bulk_pile_{form}', 'particle': f'trtr:block/bulk_pile_{form}'},
            'elements': elements})
    # Embers: a glowing cutout skin just outside the pile.
    glow = {'neoforge_data': {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}}
    skin = cube(height, '#fire', tint=False, faces=('up', 'north', 'south', 'east', 'west'), extra=glow)
    skin['from'], skin['to'], skin['shade'] = [-0.02, 0, -0.02], [16.02, height + 0.02, 16.02], False
    write(f'assets/trtr/models/block/bulk_pile_fire_{layers}.json', {
        'render_type': 'minecraft:cutout', 'ambientocclusion': False,
        'textures': {'fire': 'trtr:block/bulk_pile_fire', 'particle': 'trtr:block/bulk_pile_fire'}, 'elements': [skin]})
write('assets/trtr/blockstates/bulk_pile.json', {'multipart': [
    *[{'when': {'layers': str(layers), 'form': form, **({'lit': 'false'} if form == 'lumps' else {})},
       'apply': {'model': f'trtr:block/bulk_pile_{form}_{layers}'}} for layers in range(1, 9) for form in FORMS],
    *[{'when': {'layers': str(layers), 'form': 'lumps', 'lit': 'true'}, 'apply': {'model': f'trtr:block/bulk_pile_lumps_flat_{layers}'}}
      for layers in range(1, 9)],
    *[{'when': {'layers': str(layers), 'lit': 'true'}, 'apply': {'model': f'trtr:block/bulk_pile_fire_{layers}'}} for layers in range(1, 9)]]})

# ---- what may lie in a pile
trtr = lambda names: [f'trtr:{name}' for name in names.split()]
LUMPS = trtr('lignite anthracite coke coal_refuse quicklime slag blast_furnace_slag cement_clinker black_ash') + ['minecraft:coal', 'minecraft:charcoal']
GRAINS = trtr('crushed_ore washed_coal lime_flux barilla nitre_dirt sulfur saltpeter roasted_iron_ore') + ['minecraft:gravel']
POWDER = trtr('ore_concentrate tin_concentrate tailings slaked_lime hydraulic_lime agricultural_lime gypsum_powder salt soda_ash salt_cake '
              'potash borax wood_ash bone_ash ground_slag molding_sand cement_raw_mix ammonium_sulfate superphosphate quartz_sand '
              ) + ['minecraft:sand', 'minecraft:red_sand']
tag('item', 'bulk/grains', GRAINS)
tag('item', 'bulk/powder', POWDER)
tag('item', 'bulk', ['#trtr:ore_lumps', *LUMPS, '#trtr:bulk/grains', '#trtr:bulk/powder'])
tag('item', 'bulk/washes_away', trtr('salt soda_ash salt_cake potash borax barilla saltpeter black_ash wood_ash nitre_dirt ammonium_sulfate'))
tag('item', 'bulk/self_heating', ['minecraft:coal', *trtr('washed_coal lignite coal_refuse')])
tag('block', 'mineable/shovel', ['trtr:bulk_pile'], 'minecraft')
tag('block', 'open_flames', ['trtr:bulk_pile'])  # only while it is alight
tag('block', 'settler/storage', ['trtr:bulk_pile'])

lang({
    'block.trtr.bulk_pile': ('散料堆', 'Bulk Pile'),
    'tooltip.trtr.bulk': ('潜行右键地面：倒成一堆', 'Sneak-right-click the ground to tip it out in a pile'),
    'tooltip.trtr.bulk_block': ('另一只手拿锹，潜行右键地面：倒成一堆', 'With a shovel in the other hand, sneak-right-click the ground to tip it out in a pile'),
    'message.trtr.bulk_pile': ('%s；这一柱还有 %s 件', '%s; %s left in this column'),
    'message.trtr.bulk_pile_warm': ('料里发烫：拿锹潜行右键翻堆，或者摊薄到一格半以下', 'The goods are hot inside: turn the pile (sneak-right-click with a shovel) or spread it below a block and a half'),
    'message.trtr.bulk_pile_burning': ('堆心着了，翻不灭：泼水，或者赶紧把没着的挖走', 'The core is alight and turning will not stop it: pour on water, or dig away what has not caught'),
    'message.trtr.bulk_pile_turned': ('翻了一遍，热散掉了', 'Turned over; the heat is gone'),
})

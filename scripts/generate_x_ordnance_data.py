"""Cannon, rail chairs and thermite-welded rails (docs/014 cast iron, thermite): recipes, models, loot, tags and
translations of the `ordnance` module. The castings themselves are poured on the ironworks' sand bed. Textures are
painted by paint_metal_tail_textures.py."""
from model_kit.boxes import Model, block_states, held_model
from trtr_gen import block_loot, drops_self, item_model, lang, pool, shaped, tag, unlock, write

for name in ('cannon_casting', 'cannon_barrel', 'cannon_ball', 'rail_chair'):
    item_model(name)


# ---- the gun: a ship's truck carriage; the barrel lies on its trunnions at (8, 9.5, 9) and points north
def gun(name, elevation):
    m = Model(name, base='gun_carriage', particle='wood')
    for x in (3.5, 10.5):
        m.box((x, 3, 4), (x + 2, 9, 11), 'wood')
        m.box((x, 3, 11), (x + 2, 6.5, 15), 'wood')
    m.box((5.5, 3, 5), (10.5, 5, 15), 'wood')
    for z in (4, 11):
        m.bar((2, 1.5, z), (14, 3, z + 2), 'dark_iron')
        for x in (1.5, 12.5):
            m.box((x, 0, z - 1.25), (x + 2, 4.5, z + 3.25), {'e': 'wheel', 'w': 'wheel', '*': 'wood'})
    if elevation is not None:
        turn = ('x', elevation, (8, 9.5, 9)) if elevation else None
        for a, b in (((6, 7.5, -4), (10, 11.5, 8)), ((5.5, 7, 6), (10.5, 12, 14)), ((5.5, 7, -6), (10.5, 12, -4)), ((5.7, 7.2, 1), (10.3, 11.8, 2))):
            m.box(a, b, {'n': 'muzzle' if b[2] == -4 else 'iron', '*': 'iron'}, rot=turn)
        m.box((7, 8.5, 14), (9, 10.5, 15.5), 'iron', rot=turn)
        m.box((3, 8.5, 8), (13, 10.5, 10), 'iron', rot=turn)
    m.write()


BARRELS = {0: ('gun_carriage', None), 1: ('gun_carriage_level', 0), 2: ('gun_carriage_raised', 22.5), 3: ('gun_carriage_high', 45)}
for model, elevation in BARRELS.values():
    gun(model, elevation)
block_states('gun_carriage', {f'barrel={value}': model for value, (model, _) in BARRELS.items()})
held_model('gun_carriage')
drops_self('gun_carriage')
tag('block', 'mineable/axe', ['trtr:gun_carriage'], 'minecraft')

# ---- welded rail: laid as plain rail, taken up as plain rail
for model, parent in {'welded_rail': 'rail_flat', 'welded_rail_corner': 'rail_curved', 'welded_rail_raised_ne': 'template_rail_raised_ne',
                      'welded_rail_raised_sw': 'template_rail_raised_sw'}.items():
    write(f'assets/trtr/models/block/{model}.json', {'parent': f'minecraft:block/{parent}', 'render_type': 'minecraft:cutout', 'textures': {
        'rail': 'minecraft:block/rail_corner' if model == 'welded_rail_corner' else 'trtr:block/welded_rail'}})
write('assets/trtr/blockstates/welded_rail.json', {'variants': {f'shape={shape}': {'model': f'trtr:block/{model}', **({'y': y} if y else {})} for shape, (model, y) in {
    'north_south': ('welded_rail', 0), 'east_west': ('welded_rail', 90),
    'ascending_east': ('welded_rail_raised_ne', 90), 'ascending_west': ('welded_rail_raised_sw', 90),
    'ascending_north': ('welded_rail_raised_ne', 0), 'ascending_south': ('welded_rail_raised_sw', 0),
    'south_east': ('welded_rail_corner', 0), 'south_west': ('welded_rail_corner', 90),
    'north_west': ('welded_rail_corner', 180), 'north_east': ('welded_rail_corner', 270)}.items()}})
block_loot('welded_rail', [pool('minecraft:rail')])
tag('block', 'rails', ['trtr:welded_rail'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:welded_rail'], 'minecraft')

# ---- recipes: a rail seated in chairs needs a third less steel than one spiked straight to the sleeper
shaped('gun_carriage', ['PIP', 'LLL'], {'P': '#minecraft:planks', 'I': 'wrought_iron_bar', 'L': '#minecraft:logs'})
shaped('rail_from_chairs', ['R R', 'CPC', 'R R'], {'R': 'steel_rail', 'C': 'rail_chair', 'P': '#minecraft:planks'}, output='minecraft:rail', count=16)
unlock('gun_carriage', 'cannon_barrel')
unlock('rail_from_chairs', 'rail_chair')

lang({
    'block.trtr.gun_carriage': ('炮架', 'Gun Carriage'), 'block.trtr.welded_rail': ('焊接长轨', 'Welded Rail'),
    'entity.trtr.cannon_ball': ('铁弹', 'Cannon Ball'),
    'item.trtr.cannon_casting': ('炮管毛坯', 'Cannon Casting'), 'item.trtr.cannon_barrel': ('炮管', 'Cannon Barrel'),
    'item.trtr.cannon_ball': ('铁弹', 'Cannon Ball'), 'item.trtr.rail_chair': ('轨枕座', 'Rail Chair'),
    'tooltip.trtr.cannon_casting': ('上镗床镗出炮膛；白口铁的镗不动', 'Bore it on the boring mill; white iron cannot be bored'),
    'tooltip.trtr.cannon_barrel': ('架到炮架上', 'Goes on a gun carriage'),
    'tooltip.trtr.cannon_barrel.sound': ('全灰口，两份火药以内不会炸膛', 'Grey right through: safe with two measures of powder'),
    'tooltip.trtr.cannon_barrel.mottled': ('断口里夹着白口或磷多发脆，两份火药就可能炸膛', 'Mottled with white iron, or brittle with phosphorus: two measures may burst it'),
    'tooltip.trtr.cannon_ball': ('打得穿木墙和软岩', 'Goes through timber walls and soft rock'),
    'tooltip.trtr.rail_chair': ('用它托着的铁轨省三分之一的钢', 'Rails seated in chairs take a third less steel'),
    'tooltip.trtr.gun_carriage': ('依次架炮管、装火药（两份足够）、装铁弹、插引线，再点火；空手抬炮口，潜行空手退弹',
                                  'Mount a barrel, then load powder (two measures are enough), a ball and a fuse, and light it; bare hand raises the muzzle, sneaking unloads'),
    'message.trtr.gun.status': ('火药 %s 份 · %s · 引线 %s 根 · 仰角 %s°', 'powder %s · %s · fuse %s · elevation %s°'),
    'message.trtr.gun.loaded': ('已装弹', 'ball rammed home'), 'message.trtr.gun.empty': ('没装弹', 'no ball'),
    'message.trtr.gun.no_barrel': ('炮架上没有炮管', 'There is no barrel on the carriage'),
    'message.trtr.gun.powder_first': ('先装火药', 'Powder goes in first'), 'message.trtr.gun.ball_in': ('铁弹已经在膛里了', 'The ball is already in'),
    'message.trtr.gun.full': ('装不下更多火药了', 'It holds no more powder'), 'message.trtr.gun.burst': ('炸膛了', 'The gun burst'),
})
print('Ordnance data generated.')

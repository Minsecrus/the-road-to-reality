"""Water (docs/058): what the wheels, pumps and vessels say about the water they stand in; the weir on a dam."""
from model_kit.world import FACING_FLAT, block_item, block_model, cuboid, variants
from trtr_gen import drops_self, lang, shaped, tag

# ---- the weir: a sill of squared timber between two posts, and a board in the slot, down or drawn up. Downstream is north.
WEIR = {'wood': 'mech_oak_boards', 'wet': 'mech_wet_boards'}
SILL = [cuboid([0, 0, 2], [16, 6, 14], 'wet'), cuboid([0, 6, 4], [16, 8, 12], 'wet'),
        *[cuboid([x, 8, 6], [x + 2, 16, 10], 'wood') for x in (0, 14)], cuboid([0, 15, 5], [16, 16, 11], 'wood')]
block_model('weir', SILL + [cuboid([2, 3, 7.5], [14, 9, 8.5], 'wet')], WEIR)
block_model('weir_open', SILL + [cuboid([2, 9, 7.5], [14, 15, 8.5], 'wet')], WEIR)
variants('weir', {f'facing={facing},open={state}': (name, turn) for facing, turn in FACING_FLAT.items()
                  for state, name in (('false', 'weir'), ('true', 'weir_open'))})
block_item('weir')
drops_self('weir')
tag('block', 'mineable/axe', ['trtr:weir'], 'minecraft')
shaped('weir', ['LPL', 'LPL'], {'L': '#minecraft:logs', 'P': '#minecraft:planks'})

lang({
    'gamerule.trtrFiniteWater': ('死水有限', 'Still water is finite'),
    'gamerule.trtrFiniteWater.description': (
        '开启后，只有河、海和通着它们的渠会自己续水；池塘、水槽和矿坑里的水取一格少一格。关闭后两格水源照原版生出第三格。',
        'When on, only rivers, the sea and ditches open to them refill; ponds, troughs and flooded pits hold what they hold. '
        'When off, two sources make a third as in vanilla.'),
    'block.trtr.weir': ('堰口', 'Weir'),
    'tooltip.trtr.weir': ('放在拦河坝的墙头。坝用什么砌都行，要从河底到坝头、从这岸到那岸都拦住；水涨到堰口就漫过去。右键看水情，蹲下右键提闸放水',
                          'Goes in the top of a wall across a river. Build the wall of anything, from the bed up and from bank to bank; the water rises to '
                          'the weir and runs over. Use it to see how the water stands, sneak to draw the board and let it go'),
    'sense.trtr.weir.looking': ('水面还没看清，过一会儿再看', 'The water has not settled yet, look again in a moment'),
    'sense.trtr.weir.no_river': ('堰口后面没有河水', 'There is no river behind the weir'),
    'sense.trtr.weir.goes_round': ('没拦住：河水从%s绕过去了', 'It does not hold: the river gets round it %s'),
    'sense.trtr.weir.leaks': ('抬高了 %s 格，再涨就从%s流走', 'Raised %s blocks; any higher and it runs off %s'),
    'sense.trtr.weir.too_wide': ('抬高了 %s 格，再涨就铺得没有边了：两岸太低', 'Raised %s blocks; any higher and it would spread without end: the banks are too low'),
    'sense.trtr.weir.open': ('闸板提着，水从底下冲出去，坝后还高 %s 格', 'The board is up and the water shoots out below; it still stands %s blocks higher behind'),
    'sense.trtr.weir.spilling': ('抬高了 %s 格，满了，水漫过堰口往下流', 'Raised %s blocks, brim-full and running over'),
    'sense.trtr.weir.brim': ('抬高了 %s 格，平着堰口', 'Raised %s blocks, level with the weir'),
    'sense.trtr.weir.still': ('抬高了 %s 格，没有在涨', 'Raised %s blocks and not rising'),
    'sense.trtr.weir.rising': ('抬高了 %s 格，离堰口还差 %s 格，照现在的来水还要 %s 分钟', 'Raised %s blocks, %s to go; at this flow another %s minutes'),
    'sense.trtr.weir.where': ('%s %s 格、高低差 %s 格的地方', '%s, %s blocks off and %s blocks up'),
    'direction.trtr.north': ('北边', 'to the north'), 'direction.trtr.south': ('南边', 'to the south'),
    'direction.trtr.east': ('东边', 'to the east'), 'direction.trtr.west': ('西边', 'to the west'),
    'direction.trtr.up': ('上头', 'above'), 'direction.trtr.down': ('脚下', 'below'),
    'message.trtr.pump_outlet_full': ('出水口满了，提上来的水没处去：挖条沟让它流走', 'The outlet is full and the water has nowhere to go: dig a ditch to lead it off'),
    'message.trtr.pump_frozen': ('井里的水冻住了', 'The water below is frozen'),
    'message.trtr.wheel_dry': ('没有水推它', 'No water drives it'),
    'message.trtr.wheel_frozen': ('冻住了', 'Frozen fast'),
    'message.trtr.wheel_drowned': ('轮底的水没处去：往低处挖一条尾水渠', 'The water under it has nowhere to go: dig a tail race'),
    'message.trtr.turbine_no_penstock': ('正上方没有水柱', 'No column of water above it'),
    'message.trtr.turbine_no_tail': ('用过的水没处去：底下或旁边要放得出水', 'Nowhere for the spent water: open a way out below or beside it'),
    'message.trtr.turbine_no_head': ('两头的水一样高，没有落差', 'The water stands as high on both sides: no head'),
    # The casing hides the water: what is left is the sound of it and what the tail race looks like.
    'sense.trtr.turbine.shut': ('闸门关着，尾水静静的', 'The gates are shut, the tail race is still'),
    'sense.trtr.turbine.part': ('闸门半开，水声平稳', 'Gates half open, a steady rush'),
    'sense.trtr.turbine.open': ('闸门大开，尾水翻着白沫', 'Gates wide open, the tail race runs white'),
    'sense.trtr.turbine.starved': ('闸门大开还是呼呼吸气，来水不够', 'Gates wide open and sucking air: the water does not keep up'),
    'message.trtr.water_not_fresh': ('这水是咸的或者脏的，不往里灌', 'Salt or foul: not in a drinking skin'),
})

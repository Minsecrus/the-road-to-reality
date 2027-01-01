"""Water (docs/058): what the wheels, pumps and vessels say about the water they stand in; the weir on a dam."""
from model_kit.world import FACING_FLAT, block_item, block_model, cuboid, multipart, variants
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

# ---- lock gate: planks on heavy rails; open, each end of the gate is a leaf folded back against the wall. Modelled along X.
GATE = {'wood': 'mech_wet_boards', 'beam': 'mech_wet_beam'}
BOARDS = [cuboid([0, 0, 6], [16, 16, 10], 'wood'), *[cuboid([0, y, 5], [16, y + 3, 11], 'beam') for y in (2, 11)]]
block_model('lock_gate', BOARDS, GATE, particle='mech_wet_boards')
block_model('lock_gate_paddle', [cuboid([6, 1, 4.5], [10, 9, 11.5], 'beam')], GATE, particle='mech_wet_boards')
block_model('lock_gate_sill', [cuboid([0, 0, 5], [16, 1, 11], 'beam')], GATE, particle='mech_wet_boards')
LEAF = [cuboid([0, 0, 0], [3, 16, 16], 'wood')]
block_model('lock_gate_leaf', LEAF, GATE, particle='mech_wet_boards')
block_model('lock_gate_leaf_far', [cuboid([13, 0, 0], [16, 16, 16], 'wood')], GATE, particle='mech_wet_boards')
QUARTER = {'x': {}, 'z': {'y': 90}}
multipart('lock_gate', [part for axis, turn in QUARTER.items() for part in (
    ('lock_gate', turn, {'axis': axis, 'open': 'false'}),
    ('lock_gate_paddle', turn, {'axis': axis, 'open': 'false', 'paddle': 'true'}),
    ('lock_gate_sill', turn, {'axis': axis, 'open': 'true'}),
    # Turned a quarter about y the low x end comes to lie at the low z end.
    ('lock_gate_leaf', turn, {'axis': axis, 'open': 'true', 'low': 'true'}),
    ('lock_gate_leaf_far', turn, {'axis': axis, 'open': 'true', 'high': 'true'}))])
block_item('lock_gate')
drops_self('lock_gate')
tag('block', 'mineable/axe', ['trtr:lock_gate'], 'minecraft')
shaped('lock_gate', ['PIP', 'PPP', 'PIP'], {'I': 'minecraft:iron_ingot', 'P': '#minecraft:planks'}, count=4)

lang({
    'gamerule.trtrFiniteWater': ('死水有限', 'Still water is finite'),
    'gamerule.trtrFiniteWater.description': (
        '开启后，只有河、海和通着它们的渠会自己续水；池塘、水槽和矿坑里的水取一格少一格。关闭后两格水源照原版生出第三格。',
        'When on, only rivers, the sea and ditches open to them refill; ponds, troughs and flooded pits hold what they hold. '
        'When off, two sources make a third as in vanilla.'),
    'block.trtr.lock_gate': ('船闸门', 'Lock Gate'),
    'tooltip.trtr.lock_gate': ('一格一格拼成一扇门，把水道拦断。两边水面不平推不开：蹲下右键提起小闸漏水，漏平了右键开门。给红石信号它自己放平、自己开',
                               'Several make one gate across a channel. It will not open against a head of water: sneak to draw the paddles, and when the water is level push it open. '
                               'On a redstone signal it does both by itself'),
    'message.trtr.lock_gate.pressed': ('两边水面差 %s 格，水压着推不开。蹲下右键提起小闸，放平了再开', 'The water stands %s blocks higher on one side and holds it shut. Sneak to draw the paddles and wait till it is level'),
    'message.trtr.lock_gate.paddle_up': ('小闸提起来了，水在漏', 'The paddles are up and the water is running through'),
    'message.trtr.lock_gate.paddle_down': ('小闸放下了', 'The paddles are down'),
    'message.trtr.lock_gate.already': ('门开着', 'The gate stands open'),
    'block.trtr.weir': ('堰口', 'Weir'),
    'tooltip.trtr.weir': ('放在拦河坝的墙头。坝用什么砌都行，要从河底到坝头、从这岸到那岸都拦住；水涨到堰口就漫过去。右键看水情，蹲下右键提闸放水',
                          'Goes in the top of a wall across a river. Build the wall of anything, from the bed up and from bank to bank; the water rises to '
                          'the weir and runs over. Use it to see how the water stands, sneak to draw the board and let it go'),
    'sense.trtr.weir.looking': ('水面还没看清，过一会儿再看', 'The water has not settled yet, look again in a moment'),
    'sense.trtr.weir.no_river': ('堰口后面没有河水', 'There is no river behind the weir'),
    'sense.trtr.weir.gaps': ('抬高了 %s 格，坝还差 %s 格没堵上，最低的在%s。冒蓝点的都要堵', 'Raised %s blocks. The wall still wants %s blocks, the lowest %s: fill every spot marked in blue'),
    'sense.trtr.weir.lower': ('抬高了 %1$s 格。两岸低，这里最多抬得起 %4$s 格：把堰口放低，再堵 %2$s 格，最低的在%3$s。冒蓝点的都要堵',
                              'Raised %1$s blocks. The banks are low: %4$s is the most this place will bear. Set the weir lower and fill %2$s blocks, the lowest %3$s, marked in blue'),
    'sense.trtr.weir.too_high': ('抬高了 %s 格。两岸低，这里最多抬得起 %s 格，堰口放高了也涨不上去', 'Raised %s blocks. The banks are low: %s is the most this place will bear, however high the weir'),
    'sense.trtr.weir.hopeless': ('这里两岸太低，拦不住，换一处河窄岸高的', 'The banks are too low to hold anything here: find a narrower place between higher banks'),
    'sense.trtr.weir.cave': ('抬高了 %s 格，再涨，水就从%s灌进地洞：先把那个洞口堵上', 'Raised %s blocks; any higher and it pours down a cave %s: stop that hole first'),
    'sense.trtr.weir.beyond': ('沿着坝的这条线，水一直伸到看不见的地方，照这个方向围不住：换一处，或者拆下来换个朝向再放',
                               'Along the line of this wall the water runs on out of sight: try another place, or set the weir facing another way'),
    'sense.trtr.weir.cost': ('；只抬 %s 格差 %s 格', '; for %s only, %s'),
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
    'message.trtr.turbine_no_source': ('要当水泵使：底下或旁边要挨着水', 'To work as a pump it needs water below or beside it'),
    'message.trtr.turbine_lasts': ('；上池的水照这样还能放 %s 分钟', '; at this rate the upper pool lasts %s minutes'),
    'message.trtr.turbine_balance': ('；抽水吃掉 %s MJ，放水还回 %s MJ', '; %s MJ spent pumping, %s MJ given back'),
    'sense.trtr.turbine.lifting': ('倒着转，把水往上压', 'Running backwards and driving the water up'),
    'sense.trtr.turbine.too_slow': ('倒着转，可是太慢，压不上去：给它动力，转快些', 'Running backwards, too slowly to lift: it needs more power on the shaft'),
    'sense.trtr.turbine.brimful': ('倒着转，上池满了或者下池空了', 'Running backwards, with the upper pool full or the lower one empty'),
    'sense.trtr.turbine.shut': ('闸门关着，尾水静静的', 'The gates are shut, the tail race is still'),
    'sense.trtr.turbine.part': ('闸门半开，水声平稳', 'Gates half open, a steady rush'),
    'sense.trtr.turbine.open': ('闸门大开，尾水翻着白沫', 'Gates wide open, the tail race runs white'),
    'sense.trtr.turbine.starved': ('闸门大开还是呼呼吸气，来水不够', 'Gates wide open and sucking air: the water does not keep up'),
    'message.trtr.water_not_fresh': ('这水是咸的或者脏的，不往里灌', 'Salt or foul: not in a drinking skin'),
})

"""Water (docs/058): what the wheels, pumps and vessels say about the water they stand in; the weir on a dam."""
from model_kit.world import FACING_FLAT, block_item, block_model, cuboid, multipart, one_state, ring, variants
from trtr_gen import block_loot, drops_self, item_model, lang, pool, shaped, shapeless, tag, unlock, write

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

# ---- treatment in the line: water in at the front, out at the back. An open tank of sand with the mud lying on it, a riveted
# column of zeolite with its brine box, a tank of stones with the slime on them. `fill` shows the mud and the slime.
STUBS = [cuboid([5, 5, 0], [11, 11, 2], 'pipe'), cuboid([5, 5, 14], [11, 11, 16], 'pipe')]
TANK = [*ring(0, 2, 16, 14, 0, 16, 2, inner='side', top='side', bottom='side'), cuboid([2, 0, 4], [14, 1, 12], 'side'), *STUBS]
for name, sand, skin, side in (('sand_filter', 'mech_pale_sand', 'pond_bottom', 'iron_tank_side'), ('trickling_filter', 'loose_stone', 'minecraft:block/moss_block', 'pond_side')):
    for fill, height in {0: 0, 1: 0.4, 2: 1.2}.items():
        bed = cuboid([2, 1, 4], [14, 12, 12], {'up': 'bed', 'down': 'side'})
        mud = [cuboid([2, 12, 4], [14, 12 + height, 12], {'up': 'skin'})] if height else []
        block_model(f'{name}_{fill}', TANK + [bed] + mud, {'side': side, 'bed': sand, 'skin': skin, 'pipe': 'cast_iron_pipe'}, particle=side)
    variants(name, {f'facing={facing},fill={fill}': (f'{name}_{fill}', turn) for facing, turn in FACING_FLAT.items() for fill in (0, 1, 2)})
    block_item(name, f'{name}_0')
    drops_self(name)
block_model('water_softener', [cuboid([3, 0, 3], [13, 15, 13], {'side': 'side', 'up': 'top', 'down': 'top'}), cuboid([2, 2, 2], [14, 4, 14], 'band'),
                               cuboid([2, 11, 2], [14, 13, 14], 'band'), cuboid([13, 0, 5], [16, 9, 11], 'box'), *STUBS,
                               cuboid([5, 5, 2], [11, 11, 3], 'pipe'), cuboid([5, 5, 13], [11, 11, 14], 'pipe')],
            {'side': 'iron_tank_side', 'top': 'iron_tank_top', 'band': 'mech_iron_beam', 'box': 'mech_oak_boards', 'pipe': 'cast_iron_pipe'}, particle='iron_tank_side')
variants('water_softener', {f'facing={facing}': ('water_softener', turn) for facing, turn in FACING_FLAT.items()})
block_item('water_softener')
# Spent zeolite stays spent when the softener is carried off.
write('data/trtr/loot_table/blocks/water_softener.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{
    'type': 'minecraft:item', 'name': 'trtr:water_softener', 'functions': [{
        'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:custom_data']}]}]}]})
tag('block', 'mineable/pickaxe', ['trtr:sand_filter', 'trtr:water_softener', 'trtr:trickling_filter'], 'minecraft')
item_model('raw_zeolite')
item_model('zeolite')
shapeless('raw_zeolite', ['minecraft:clay_ball', 'minecraft:sand', 'soda_ash'], count=2)
shaped('sand_filter', ['ISI', 'PSP', 'IGI'], {'I': 'minecraft:iron_ingot', 'S': '#minecraft:sand', 'G': 'minecraft:gravel', 'P': 'cast_iron_pipe'})
shaped('water_softener', ['IZI', 'PZP', 'IZI'], {'I': 'minecraft:iron_ingot', 'Z': 'zeolite', 'P': 'cast_iron_pipe'})
shaped('trickling_filter', ['BSB', 'PSP', 'BSB'], {'B': 'minecraft:brick', 'S': 'minecraft:cobblestone', 'P': 'ceramic_pipe'})
write('data/trtr/trtr/economy/water.json', {'routes': [
    {'id': 'zeolite', 'output': 'trtr:zeolite', 'count': 1, 'inputs': {'trtr:raw_zeolite': 1}, 'hours': 0.1, 'fuel': {'minecraft:charcoal': 0.25}, 'min_level': 0}]})
unlock('sand_filter', 'cast_iron_pipe')
unlock('raw_zeolite', 'soda_ash')
unlock('water_softener', 'zeolite')
unlock('trickling_filter', 'ceramic_pipe')
unlock('lock_gate', 'barge')

# ---- what the river leaves behind, and the gate that lets water through one way only: a board hung by its upper edge in a frame,
# against the back when it is shut, swung inwards when water runs. The water comes from the front, modelled north.
block_model('river_silt', [cuboid([0, 0, 0], [16, 16, 16], 'mud')], {'mud': 'river_silt'})
one_state('river_silt', 'river_silt')
block_item('river_silt')
block_loot('river_silt', [pool('river_mud', count=4)])
tag('block', 'mineable/shovel', ['trtr:river_silt'], 'minecraft')
shaped('river_silt', ['MM', 'MM'], {'M': 'river_mud'})
shapeless('packed_mud_from_silt', ['river_silt', 'grass_bundle'], output='minecraft:packed_mud')
shapeless('clay_from_river_mud', ['river_mud'] * 4, output='minecraft:clay_ball')
for recipe in ('river_silt', 'packed_mud_from_silt', 'clay_from_river_mud'):
    unlock(recipe, 'river_mud')
FRAME = [*[cuboid([x, 0, 5], [x + 2, 16, 11], 'beam') for x in (0, 14)], cuboid([2, 13, 5], [14, 16, 11], 'beam'), cuboid([2, 0, 5], [14, 1, 11], 'beam')]
block_model('tide_gate', FRAME + [cuboid([2, 1, 8], [14, 13, 10], 'wood'), cuboid([3, 11, 7], [5, 14, 10.5], 'iron'), cuboid([11, 11, 7], [13, 14, 10.5], 'iron')],
            {**GATE, 'iron': 'mech_iron_beam'}, particle='mech_wet_boards')
block_model('tide_gate_open', FRAME + [cuboid([2, 1, 8], [14, 13, 10], 'wood', rotation=('x', -22.5, [8, 13, 9])), cuboid([3, 12, 7], [5, 14, 10.5], 'iron'), cuboid([11, 12, 7], [13, 14, 10.5], 'iron')],
            {**GATE, 'iron': 'mech_iron_beam'}, particle='mech_wet_boards')
variants('tide_gate', {f'facing={facing},open={state}': (name, turn) for facing, turn in FACING_FLAT.items()
                       for state, name in (('false', 'tide_gate'), ('true', 'tide_gate_open'))})
block_item('tide_gate')
drops_self('tide_gate')
tag('block', 'mineable/axe', ['trtr:tide_gate'], 'minecraft')
shaped('tide_gate', ['LIL', 'LPL', 'LPL'], {'L': '#minecraft:logs', 'I': 'minecraft:iron_ingot', 'P': '#minecraft:planks'})
unlock('tide_gate', 'minecraft:iron_ingot')

lang({
    'gamerule.trtrFloods': ('洪水漫岸', 'Floods'),
    'gamerule.trtrFloods.description': ('开启后，大雨下久了河水漫上岸，大潮撞上风暴海水漫上滩，低处真的铺上水，过后退掉。关闭后只在河里涨落。',
                                        'When on, long rain brings rivers over their banks and a storm on a spring tide brings the sea ashore: low ground is really under water, and then it drains. When off, they rise and fall within their banks.'),
    'block.trtr.river_silt': ('淤泥', 'River Silt'),
    'tooltip.trtr.river_silt': ('坝后、洪水过处沉下来的。铲起来是河泥：肥田，和草做土坯，淘出黏土烧砖', 'What settles behind a weir. Dug up it is river mud: for the fields, for mud brick with straw, and for the clay that can be washed out of it'),
    'block.trtr.tide_gate': ('活门闸', 'Tide Gate'),
    'tooltip.trtr.tide_gate': ('放的时候站在来水的那一边。前面水高就自己顶开流进去，后面水高就压死。涨潮蓄水、落潮排田里的水都用它；给红石信号就插死', 'Stand on the side the water comes from. Higher water in front pushes it open, higher water behind holds it shut: to fill a pool on the flood tide, or to drain a field on the ebb. A redstone signal bars it'),
    'sense.trtr.tide_gate.barred': ('插着，哪边的水都不过', 'Barred: no water passes either way'),
    'sense.trtr.tide_gate.running': ('前面的水高 %s 格，顶开门板往里流', 'The water in front stands %s blocks higher and pours through'),
    'sense.trtr.tide_gate.held': ('后面的水高 %s 格，把门板压得死死的', 'The water behind stands %s blocks higher and holds it shut'),
    'sense.trtr.tide_gate.slack': ('两边的水差不多高（%s 格）', 'The water stands about level (%s blocks)'),
    'sense.trtr.river.below': ('河面离漫岸还有 %s 格', 'The river stands %s blocks below its banks'),
    'sense.trtr.river.above': ('河水比岸高 %s 格', 'The river stands %s blocks over its banks'),
    'sense.trtr.sea.below': ('海面离漫上岸还有 %s 格', 'The sea stands %s blocks below the shore'),
    'sense.trtr.sea.above': ('海水漫过岸 %s 格', 'The sea is %s blocks over the shore'),
    'sense.trtr.river.rising': ('，在涨，一分钟 %s 格', ', rising %s blocks a minute'),
    'sense.trtr.river.falling': ('，在退，一分钟 %s 格', ', falling %s blocks a minute'),
    'sense.trtr.river.steady': ('，不涨不落', ', neither rising nor falling'),
    'sense.trtr.river.coming': ('。照这场雨，%s 分钟后漫岸，最高漫过 %s 格', '. With this rain it comes over in %s minutes, by %s blocks at the most'),
    'sense.trtr.river.crest': ('。照这场雨，最高漫过 %s 格', '. With this rain it crests %s blocks over'),
    'block.trtr.sand_filter': ('砂滤器', 'Sand Filter'),
    'tooltip.trtr.sand_filter': ('接在水管中间，截下水里的泥渣。越滤越堵，蹲下右键或者给一下红石信号冲洗；冲下来的泥空手或用漏斗取', 'In a water pipe it keeps back mud and grit. It clogs as it works: sneak-use it, or give it a redstone pulse, to wash it, and take the mud by hand or hopper'),
    'block.trtr.water_softener': ('软水器', 'Water Softener'),
    'tooltip.trtr.water_softener': ('接在水管中间，把硬水变软，锅炉不结垢。沸石换不动了就加盐冲：拿盐右键装进去，再蹲下右键或给红石信号。废盐水从底下流走', 'In a water pipe it takes the hardness out, so boilers do not scale. When the zeolite is spent, load salt and sneak-use it or give it a redstone pulse; the spent brine runs out below'),
    'block.trtr.trickling_filter': ('生物滤池', 'Trickling Filter'),
    'tooltip.trtr.trickling_filter': ('接在水管中间，石头上长一层菌，吃掉水里的酚、醋、淀粉这些东西。要先养大半天；酸、重金属和烫水会毒死它。攒下的泥是堆肥', 'In a water pipe a living film on the stones eats phenol, vinegar, starch and the like. It takes most of a day to grow; acid, heavy metals and hot water kill it. Its sludge is compost'),
    'item.trtr.raw_zeolite': ('沸石生料', 'Raw Zeolite Mix'),
    'tooltip.trtr.raw_zeolite': ('入窑烧到亮红以上，成沸石', 'Fire it bright red or hotter in a kiln'),
    'item.trtr.zeolite': ('沸石', 'Zeolite'),
    'tooltip.trtr.zeolite': ('装软水器', 'Fills a water softener'),
    'sense.trtr.treatment.clean': ('砂面干净，水过得快', 'The bed is clean and the water runs freely'),
    'sense.trtr.treatment.muddy': ('面上糊了一层泥，水过得慢了', 'A skin of mud lies on the bed and slows the water'),
    'sense.trtr.treatment.choked': ('泥快把它堵死了：冲洗', 'Nearly choked with mud: wash it'),
    'sense.trtr.treatment.washing': ('正在冲洗，这会儿不过水', 'Washing; nothing passes till it is done'),
    'sense.trtr.treatment.lathers': ('；出来的水打得起肥皂沫', '; soap lathers in what comes out'),
    'sense.trtr.treatment.curdles': ('；出来的水打不起肥皂沫，沸石换不动了：加盐冲', '; soap only curdles in what comes out: the zeolite is spent, load salt and wash it'),
    'sense.trtr.treatment.salt': ('；盐 %s 份', '; %s of salt'),
    'sense.trtr.treatment.bare': ('石头还是光的，菌没长起来', 'The stones are bare: nothing has grown yet'),
    'sense.trtr.treatment.thin': ('石头上滑溜溜的，长了薄薄一层', 'The stones are slippery with a thin film'),
    'sense.trtr.treatment.slimy': ('石头上裹着厚厚一层黏膜', 'The stones are coated in thick slime'),
    'sense.trtr.treatment.poisoned': ('黏膜发黑，一片片往下掉：水太酸、太烫或者有毒', 'The film is going black and sloughing off: the water is sour, scalding or poisonous'),
    'sense.trtr.treatment.sweet': ('；出来的水没有怪味', '; what comes out smells of nothing'),
    'sense.trtr.treatment.smells': ('；出来的水还有味，吃不完：再接一台', '; what comes out still smells, more than it can eat: put another behind it'),
    'sense.trtr.treatment.idle': ('；没有水过', '; no water is passing'),
    'substance.trtr.calcium_bicarbonate': ('重碳酸钙', 'Calcium bicarbonate'),
    'reaction.trtr.lime_softening': ('石灰把硬水里的钙沉成白垩', 'Lime drops the hardness of water as chalk'),
    'reaction.trtr.soda_softening': ('纯碱把硬水里的钙沉成白垩', 'Soda drops the hardness of water as chalk'),
    'reaction.trtr.gypsum_softening': ('纯碱把烧不掉的那半硬度也沉成白垩', 'Soda drops even the hardness that boiling leaves, as chalk'),
    'reaction.trtr.boiled_scale': ('硬水烧开，结出一层白垢', 'Hard water boiled leaves a white crust'),
    'reaction.trtr.alkalinity_sulfuric': ('水里的重碳酸钙中和了硫酸，冒泡', 'The bicarbonate in the water takes up sulfuric acid, fizzing'),
    'reaction.trtr.alkalinity_hydrochloric': ('水里的重碳酸钙中和了盐酸，冒泡', 'The bicarbonate in the water takes up muriatic acid, fizzing'),
    'reaction.trtr.copper_limed': ('石灰把铜从水里沉下来', 'Lime drops copper out of water'),
    'reaction.trtr.zinc_limed': ('石灰把锌从水里沉下来', 'Lime drops zinc out of water'),
    'reaction.trtr.iron_limed': ('石灰把铁从水里沉下来', 'Lime drops iron out of water'),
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

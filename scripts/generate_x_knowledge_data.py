"""Knowledge module (docs/022 信息、仪器与引导): instruments, assay bench, notebook, advancement tree.

Recipes, models, loot, tags, translations and the eight advancement pages under
data/trtr/advancement/trtr/<page>/<node>.json. Textures: paint_forge_group_textures.py (items),
paint_upgrade_world_textures.py (assay bench).

Advancement nodes: a node whose criteria is None uses the custom trigger trtr:milestone with the id
"<page>/<node>"; code awards it with Milestones.award(player, "<page>/<node>").
"""
from trtr_gen import drops_self, ident, item_model, lang, shaped, shapeless, tag, unlock, write
from model_kit.world import block_item, block_model, cuboid, facing_state

# ---- recipes. Instruments whose materials do not exist yet (glass, brass, mercury, nitric acid) have none:
# touchstone, balance, hydrometer, litmus_paper, mercury_thermometer, pyrometer, assay_reagent.
shapeless('sample_bars', ['minecraft:copper_ingot', 'bronze_ingot', 'tin_ingot', 'rope'])
shapeless('blowpipe_kit', ['iron_pipe', 'minecraft:charcoal', 'quench_oil'])
shapeless('flame_test_wire', ['iron_nails', 'minecraft:stick'])
shapeless('fire_colour_card', ['minecraft:brick', 'minecraft:brick', 'minecraft:clay_ball', 'flint_shard'])
shapeless('pyrometric_cone', ['tempered_clay', 'minecraft:bone_meal'], count=4)
shapeless('notebook', ['minecraft:leather', 'rope', 'minecraft:charcoal'])
shaped('assay_bench', ['BC', 'PP'], {'B': 'balance', 'C': 'crucible', 'P': '#minecraft:planks'})
for recipe, ingredient in {'sample_bars': 'bronze_ingot', 'blowpipe_kit': 'iron_pipe', 'flame_test_wire': 'iron_nails',
                           'fire_colour_card': 'minecraft:brick', 'pyrometric_cone': 'tempered_clay',
                           'notebook': 'minecraft:leather', 'assay_bench': 'balance'}.items():
    unlock(recipe, ingredient)

# ---- models
INSTRUMENTS = ['sample_bars', 'touchstone', 'blowpipe_kit', 'flame_test_wire', 'fire_colour_card', 'balance',
               'hydrometer', 'litmus_paper', 'mercury_thermometer', 'pyrometer', 'dynamometer']
for name in INSTRUMENTS + ['assay_reagent', 'assay_slip', 'notebook']:
    item_model(name)
for suffix in ('lean', 'bent', 'flat'):
    item_model(f'pyrometric_cone_{suffix}')
write('assets/trtr/models/item/pyrometric_cone.json', {
    'parent': 'minecraft:item/generated',
    'textures': {'layer0': 'trtr:item/pyrometric_cone'},
    'overrides': [
        {'predicate': {'trtr:cone_bend': 0.33}, 'model': 'trtr:item/pyrometric_cone_lean'},
        {'predicate': {'trtr:cone_bend': 0.66}, 'model': 'trtr:item/pyrometric_cone_bent'},
        {'predicate': {'trtr:cone_bend': 1.00}, 'model': 'trtr:item/pyrometric_cone_flat'},
    ],
})
# Assay bench: a table with a drawer cabinet (front north), a pan balance, a cupel on its tile and three reagent bottles.
BRASS = {'all': [0, 0, 8, 1]}


def pan(x):
    return [cuboid([x, 12, 8.5], [x + 3, 12.5, 11.5], 'part', uv={'side': [0, 2, 3, 3], 'end': [0, 4, 4, 8]}),
            *[cuboid([x + dx, 12.5, 9.9], [x + dx + 0.3, 15, 10.2], 'part', uv={'all': [0, 1, 1, 2]}) for dx in (0.4, 2.3)]]


def bottle(x, z, u, v):
    glass = {'side': [u, v, u + 4, v + 8], 'end': [u + 1, v + 2, u + 3, v + 4]}
    return [cuboid([x, 11, z], [x + 2, 13.5, z + 2], 'part', uv=glass), cuboid([x + 0.5, 13.5, z + 0.5], [x + 1.5, 14.5, z + 1.5], 'part', uv=glass),
            cuboid([x + 0.4, 14.5, z + 0.4], [x + 1.6, 15.2, z + 1.6], 'part', uv={'all': [12, 8, 14, 10]})]


BENCH = [cuboid([0, 10, 0], [16, 11, 16], {'end': 'top', 'side': 'top'}), cuboid([1, 1, 1], [6, 10, 15], {'north': 'front', 'side': 'side', 'down': 'side'}),
         *[cuboid([x, 0, z], [x + 1, 1, z + 1], 'side') for x in (1, 5) for z in (1, 14)], *[cuboid([13, 0, z], [15, 10, z + 2], 'side') for z in (1, 13)],
         cuboid([6, 3, 2], [14, 4, 14], 'top'), *[cuboid([13.5, 8, 3], [14.5, 10, 13], 'side')],
         cuboid([2.5, 11, 8], [8.5, 11.5, 12], 'part', uv=BRASS), cuboid([5, 11.5, 9.5], [6, 15.5, 10.5], 'part', uv={'side': [0, 0, 1, 4]}),
         cuboid([1, 15, 9.75], [10, 15.6, 10.35], 'part', uv=BRASS), *pan(0.5), *pan(7.5),
         *[box for (x, z), (u, v) in zip([(11, 12), (13.5, 11.5), (13.2, 8.5)], [(8, 0), (12, 0), (8, 8)]) for box in bottle(x, z, u, v)],
         cuboid([10.5, 11, 2], [14.5, 11.4, 6], 'part', uv={'all': [12, 12, 16, 16]}), cuboid([11.5, 11.4, 3], [13.5, 12.4, 5], 'part', uv={'side': [4, 6, 8, 8], 'end': [4, 4, 8, 8]}),
         cuboid([2, 11, 1.5], [7, 11.1, 6.5], 'part', uv={'up': [0, 8, 8, 16], 'side': [0, 15, 8, 16]}),
         cuboid([8, 4, 5], [11, 7, 8], 'part', uv={'side': [4, 6, 8, 8], 'end': [4, 4, 8, 8]}), cuboid([8, 4, 9.5], [10, 6, 11.5], 'part', uv={'side': [4, 6, 8, 8], 'end': [4, 4, 8, 8]})]
block_model('assay_bench', BENCH, {'side': 'assay_bench_side', 'front': 'assay_bench_front', 'top': 'assay_bench_top', 'part': 'assay_bench_parts'})
facing_state('assay_bench')
block_item('assay_bench')
drops_self('assay_bench')
tag('block', 'mineable/axe', ['trtr:assay_bench'], 'minecraft')

# ---- advancement tree (docs/022 五)
ADVANCEMENTS = 0


def inv(*items, count=None):
    predicate = {'items': [ident(name) for name in items] if len(items) > 1 else ident(items[0])}
    if count:
        predicate['count'] = {'min': count}
    return {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [predicate]}}


def location(block):
    return {'condition': 'minecraft:location_check', 'predicate': {'block': {'blocks': block if block.startswith('#') else ident(block)}}}


def used_on(block, *tools):
    return {'trigger': 'minecraft:item_used_on_block', 'conditions': {'location': [
        location(block), {'condition': 'minecraft:match_tool', 'predicate': {'items': [ident(tool) for tool in tools]}}]}}


def block_use(block):
    return {'trigger': 'minecraft:default_block_use', 'conditions': {'location': [location(block)]}}


def milestone(identifier):
    return {'trigger': 'trtr:milestone', 'conditions': {'id': identifier}}


def node(page, name, icon, parent, criteria=None, requirements=None, frame='task', hidden=False, background=None):
    """criteria: None (custom milestone), one criterion, or a dict name -> criterion (all required unless
    requirements is given)."""
    global ADVANCEMENTS
    identifier = f'{page}/{name}'
    if criteria is None:
        criteria = {'milestone': milestone(identifier)}
    elif 'trigger' in criteria:
        criteria = {'done': criteria}
    display = {'icon': {'id': ident(icon)},
               'title': {'translate': f'advancement.trtr.{page}.{name}'},
               'description': {'translate': f'advancement.trtr.{page}.{name}.desc'},
               'frame': frame, 'show_toast': True, 'announce_to_chat': frame == 'challenge', 'hidden': hidden}
    if background:
        display['background'] = background
    value = {'display': display, 'criteria': criteria,
             'requirements': requirements or [[key] for key in criteria]}
    if parent:
        value = {'parent': f'trtr:trtr/{page}/{parent}', **value}
    write(f'data/trtr/advancement/trtr/{identifier}.json', value)
    ADVANCEMENTS += 1


T = {}


def page(key, zh, en, zh_desc, en_desc, icon, background, nodes, root_criteria=None):
    """nodes: (name, icon, zh title, en title, zh description, en description, criteria[, options])."""
    T[f'advancement.trtr.{key}.root'] = (zh, en)
    T[f'advancement.trtr.{key}.root.desc'] = (zh_desc, en_desc)
    node(key, 'root', icon, None, root_criteria, background=f'minecraft:textures/block/{background}.png')
    previous = 'root'
    for entry in nodes:
        name, node_icon, zh_title, en_title, zh_text, en_text, criteria = entry[:7]
        options = dict(entry[7]) if len(entry) > 7 else {}
        T[f'advancement.trtr.{key}.{name}'] = (zh_title, en_title)
        T[f'advancement.trtr.{key}.{name}.desc'] = (zh_text, en_text)
        hidden = options.pop('hidden', False)
        parent = options.pop('parent', 'root' if hidden else previous)
        node(key, name, node_icon, parent, criteria, hidden=hidden, frame='challenge' if hidden else 'task', **options)
        if not hidden:
            previous = name


HIDDEN = {'hidden': True}
CAST = ['minecraft:copper_ingot', 'crude_copper', 'tin_ingot', 'bronze_ingot'] + [
    f'copper_{kind}_head' for kind in ['pickaxe', 'axe', 'shovel', 'hoe', 'knife']]

page('stone', '石器', 'Stone', '空手怎么活。', 'How to live with empty hands.', 'loose_stone', 'stone', [
    ('first_stone', 'flint_shard', '第一块石头', 'The First Stone', '手太软了。', 'Hands are too soft.',
     {'stone': inv('loose_stone'), 'flint': inv('flint_shard')}, {'requirements': [['stone', 'flint']]}),
    ('blade', 'flint_blade', '刃', 'An Edge', '贝壳状断口：燧石总是沿着同样的弧面裂开。',
     'Conchoidal fracture: flint always parts along the same curved face.', inv('flint_blade')),
    ('hafted_tool', 'flint_axe', '有柄的工具', 'A Tool with a Handle', '杠杆让同样的力气做更多的事。',
     'A lever makes the same strength do more.', inv('flint_axe', 'flint_knife', 'flint_shovel', 'flint_hoe')),
    ('fire', 'fire_drill', '火', 'Fire', '摩擦生热，热到木屑自己烧起来。',
     'Friction makes heat, until the wood dust burns by itself.', None),
    ('leather', 'minecraft:leather', '皮革', 'Leather', '干燥的皮不腐烂。', 'A dry hide does not rot.',
     inv('minecraft:leather')),
    ('pickaxe', 'crude_stone_pickaxe', '镐', 'A Pick', '燧石太脆，做不了镐。粗糙的石头反而合适。',
     'Flint is too brittle for a pick. A coarse stone serves better.', inv('crude_stone_pickaxe')),
    ('settle', 'minecraft:wheat_seeds', '定居', 'Settling Down', '明年还在这里，种子才值得埋下去。',
     'Seed is only worth burying if you will still be here next year.',
     {'slept': {'trigger': 'minecraft:slept_in_bed'},
      'planted': {'trigger': 'minecraft:placed_block', 'conditions': {'location': [location('#minecraft:crops')]}}}),
], root_criteria={'trigger': 'minecraft:tick'})

page('charcoal', '炭与陶', 'Charcoal and Clay', '怎样得到比篝火更热的火。', 'How to make a fire hotter than a campfire.',
     'minecraft:charcoal', 'bricks', [
    ('firewood', 'firewood', '劈柴', 'Split Wood', '劈开的木头干得快，烧得透。',
     'Split wood dries faster and burns through.', inv('firewood')),
    ('smoulder', 'firewood_stack', '闷烧', 'Smouldering', '木头在没有空气的地方不会烧成灰。',
     'Where there is no air, wood does not burn to ash.', used_on('firewood_stack', 'minecraft:torch', 'minecraft:soul_torch')),
    ('charcoal', 'minecraft:charcoal', '木炭', 'Charcoal', '封得好不好，数一数就知道。',
     'Count the pieces and you know how well you sealed it.', inv('minecraft:charcoal', count=3)),
    ('clay_and_sand', 'tempered_clay', '泥与砂', 'Clay and Sand', '纯泥干了会裂。', 'Pure clay cracks as it dries.',
     inv('tempered_clay')),
    ('kiln', 'kiln', '窑', 'The Kiln', '把火关在屋子里，它会更热。', 'Shut a fire in a room and it burns hotter.', None),
    ('brick', 'minecraft:brick', '砖', 'Brick', '烧过的泥不再怕水。', 'Fired clay no longer fears water.',
     inv('minecraft:brick')),
    ('chimney', 'minecraft:bricks', '烟囱', 'The Chimney', '热气上升，把新鲜空气拉进来。',
     'Hot air rises and pulls fresh air in behind it.', None),
    ('crucible', 'crucible', '坩埚', 'The Crucible', '这一窑要比烧砖热得多。',
     'This firing must be far hotter than a brick firing.', inv('crucible')),
    ('full_heap', 'charcoal_heap', '满堆', 'Full Stacks', '五个相邻的柴堆，一块炭也没有白烧。',
     'Five stacks side by side, and not one piece of charcoal burnt away.', None, HIDDEN),
])

page('copper', '铜', 'Copper', '怎样把石头变成金属。', 'How to turn a stone into metal.',
     'minecraft:copper_ingot', 'copper_block', [
    ('green_stone', 'malachite_chunk', '绿石头', 'Green Stones', '山坡上的绿色石块是从别处滚下来的。',
     'The green stones on the slope rolled down from somewhere else.', inv('malachite_chunk')),
    ('crush_and_wash', 'ore_concentrate', '碎与洗', 'Crush and Wash', '重的留下，轻的漂走。',
     'The heavy stays; the light floats away.', inv('ore_concentrate')),
    ('wind', 'bellows', '风', 'Wind', '火要吃空气，喂得越多烧得越旺。',
     'Fire eats air: feed it more and it burns harder.', block_use('bellows')),
    ('red_metal', 'crucible_furnace', '红色的金属', 'The Red Metal', '石头里的铜被炭夺走了氧。',
     'Charcoal took the oxygen from the copper in the stone.', None),
    ('casting', 'ingot_mold', '浇铸', 'Casting', '液体会变成容器的形状。', 'A liquid takes the shape of its vessel.',
     inv(*CAST)),
    ('pure_copper', 'minecraft:copper_ingot', '纯铜', 'Clean Copper', '炭给得刚好，铁就留在渣里。',
     'With just enough charcoal, the iron stays in the slag.', inv('minecraft:copper_ingot')),
    ('blowing', 'slag', '吹炼', 'Blowing', '铁比铜更愿意和氧结合。', 'Iron is keener on oxygen than copper is.', None),
    ('work_hardened', 'stone_hammer', '越打越硬', 'Harder with Every Blow', '金属记得你对它做过什么。',
     'Metal remembers what you did to it.', None),
    ('recycle', 'copper_axe', '回炉', 'Back to the Fire', '石器坏了就是坏了。金属不会。',
     'A broken stone tool is broken. Metal is not.', None),
    ('zero_slag_copper', 'minecraft:copper_block', '零渣铜', 'Not a Speck of Slag', '一炉出来就是净铜，没有吹过一口气。',
     'Clean copper straight from the melt, without a breath of air.', None, HIDDEN),
])

page('bronze', '青铜与硬岩', 'Bronze and Hard Rock', '怎样开硬岩。', 'How to open hard rock.',
     'bronze_ingot', 'deepslate', [
    ('black_sand', 'tin_concentrate', '黑色的砂', 'Black Sand', '河把山磨碎，把最重的留在弯道里。',
     'The river grinds the hills down and leaves the heaviest grains in its bends.', inv('tin_concentrate')),
    ('white_metal', 'tin_ingot', '白色的金属', 'The White Metal', '它比铜容易化得多，却软得做不了刀。',
     'It melts far sooner than copper, yet is too soft for a blade.', inv('tin_ingot')),
    ('proportion', 'bronze_ingot', '配比', 'Proportion', '两种软金属掺在一起，比哪一种都硬。',
     'Two soft metals mixed are harder than either.', None),
    ('too_much', 'crude_copper', '太多了', 'Too Much', '硬到头就是脆。', 'Past hard lies brittle.', None),
    ('fire_and_water', 'jar', '火与水', 'Fire and Water', '石头热胀冷缩，胀缩得太急就裂开。',
     'Stone swells with heat and shrinks with cold; too sudden, and it splits.', None),
    ('invisible_gas', 'minecraft:charcoal', '看不见的气体', 'The Unseen Gas', '炭没烧透的地方，空气会让人睡过去。',
     'Where charcoal half-burns, the air puts people to sleep.', None),
    ('garlic_smell', 'tennantite_chunk', '蒜味', 'A Smell of Garlic', '有些矿石烧起来放出的白烟会杀人。',
     'Some ores give off a white smoke that kills.', None),
])

page('iron', '石灰、铁、钢', 'Lime, Iron and Steel', '石头还能变成什么；铁化不开怎么办。',
     'What else stone can become; what to do with a metal that will not melt.', 'wrought_iron_bar', 'iron_block', [
    ('quicklime', 'minecraft:bone_meal', '石头烧成粉', 'Stone Burnt to Powder', '烧过的石灰岩轻了将近一半，少掉的是一种气。',
     'Burnt limestone is nearly half lighter: what left was a gas.', None),
    ('slaking', 'minecraft:water_bucket', '沸腾的石头', 'The Boiling Stone', '它想把失去的东西要回来，先要的是水。',
     'It wants back what it lost, and takes water first.', None),
    ('mortar', 'minecraft:bricks', '变回石头', 'Stone Again', '灰浆从空气里慢慢取回那种气，又成了石头。',
     'Mortar slowly takes that gas back from the air and is stone once more.', None),
    ('refractory', 'minecraft:brick', '耐火', 'Fireproof', '炉子不能比它装的东西先化。',
     'A furnace must not melt before its charge does.', None),
    ('glass', 'minecraft:glass', '透明', 'Clear', '砂加上灰，化成的东西没有晶粒，光能穿过去。',
     'Sand with ash melts into something without grains, and light passes through.', None),
    ('bloom', 'iron_bloom', '化不开的金属', 'The Metal that Will Not Melt', '火不够热，铁只肯变成一团海绵。',
     'The fire is not hot enough: iron will only become a sponge.', inv('iron_bloom')),
    ('wrought', 'wrought_iron_bar', '挤出渣', 'Squeezing out the Slag', '渣比铁先化，趁热一锤就挤出来。',
     'Slag melts before iron, so a blow at heat squeezes it out.', inv('wrought_iron_bar')),
    ('taller_furnace', 'crucible_furnace', '炉子高一点', 'A Taller Furnace', '矿石往下走得越久，被炭气夺走的氧越多。',
     'The longer ore sinks through the gas, the more oxygen it loses.', None),
    ('accident', 'minecraft:raw_iron', '意外', 'An Accident', '铁吃够了碳就化了，流出来却脆得像石头。',
     'Iron that has eaten enough carbon melts, and runs out as brittle as stone.', None),
    ('carbon_depth', 'carburising_box', '碳的深度', 'The Depth of Carbon', '碳从表面往里走，走得很慢。',
     'Carbon walks in from the surface, slowly.', None),
    ('quench', 'iron_knife_head', '淬火', 'Quenching', '烧红的钢来不及变回去，就被冻在了硬的样子。',
     'Red-hot steel has no time to change back and is frozen hard.', None),
    ('temper_colour', 'iron_tongs', '颜色即温度', 'Colour is Temperature', '退掉一点硬，换回不会断的韧。',
     'Give back a little hardness for a toughness that does not snap.', None),
    ('river_power', 'undershot_wheel', '河流的力气', 'The Strength of a River', '水不会累。', 'Water does not tire.', None),
    ('cupellation', 'minecraft:bone_meal', '分离', 'Parting', '铅肯被烧成灰，银不肯。',
     'Lead will burn to ash; silver will not.', None),
    ('zinc', 'minecraft:quartz', '会飞的金属', 'The Metal that Flies', '它还没等流出来就变成了气，得在冷的地方接住。',
     'It turns to vapour before it can run, and must be caught where it is cold.', None),
    ('black_powder', 'black_powder', '黑火药', 'Black Powder', '把燃料和它要的气磨在一起，火就不用等空气。',
     'Grind a fuel together with the air it needs, and fire no longer waits.', inv('black_powder')),
    ('hundred_folds', 'forging_hammer', '百炼', 'A Hundred Refinings', '同一块钢折叠锻打了八次。',
     'The same steel, folded and welded eight times.', None, HIDDEN),
    ('one_river_factory', 'overshot_wheel', '一条河的工厂', 'A Factory on One River', '一根轴上同时转着六种机器。',
     'Six kinds of machine turning on one shaft.', None, HIDDEN),
])

page('steam', '铁水与蒸汽', 'Molten Iron and Steam', '怎样连续生产。', 'How to produce without stopping.',
     'minecraft:blast_furnace', 'coal_block', [
    ('coke', 'minecraft:coal', '煤变焦炭', 'Coal into Coke', '把煤里会发黏、会发臭的东西先烧掉。',
     'Burn off what makes coal sticky and foul first.', None),
    ('continuous_iron', 'minecraft:iron_ingot', '连续出铁', 'Iron without Pause', '炉子不熄，上面加料，下面放铁。',
     'The furnace never goes out: charge at the top, tap at the bottom.', None),
    ('hot_blast', 'minecraft:magma_block', '热风', 'Hot Blast', '吹进去的风先热好，焦炭就不必花力气去热它。',
     'Heat the blast first and the coke need not spend itself doing so.', None),
    ('flowing_iron', 'minecraft:sand', '会流动的铁', 'Iron that Flows', '能流动，就能长成任何形状。',
     'What flows can take any shape.', None),
    ('puddling', 'minecraft:iron_bars', '搅炼', 'Puddling', '把碳烧掉，铁水反而凝成了团。',
     'Burn the carbon out and the molten iron stiffens into a ball.', None),
    ('ninety_seconds', 'minecraft:clock', '九十秒', 'Ninety Seconds', '吹进空气，铁水里的杂质自己就是燃料。',
     'Blow air in: the impurities in the iron are the fuel.', None),
    ('phosphorus', 'minecraft:bone_meal', '磷的去处', 'Where the Phosphorus Goes', '酸性的炉衬留不住磷，换成碱性的。',
     'An acid lining cannot hold phosphorus; a basic one can.', None),
    ('rolling', 'minecraft:heavy_weighted_pressure_plate', '轧制', 'Rolling', '锤一下打一处，辊子一转压一整条。',
     'A hammer works one spot; a roll works the whole length.', None),
    ('boiling_water', 'minecraft:cauldron', '烧开水', 'Boiling Water', '水变成汽要占一千多倍的地方，凝回去就留下空。',
     'Water as steam fills over a thousand times the room, and leaves a void when it condenses.', None),
    ('separate_condenser', 'minecraft:copper_block', '分离冷凝', 'The Separate Condenser', '别把气缸一会儿烧热一会儿浇冷。',
     'Do not heat the cylinder and chill it by turns.', None),
    ('precision', 'minecraft:iron_block', '精度', 'Precision', '漏掉的汽就是白烧的煤。', 'Steam that leaks is coal burnt for nothing.', None),
    ('deep_water', 'minecraft:water_bucket', '深处的水', 'Water in the Deep', '矿越深水越多，人力抽不过来。',
     'The deeper the mine, the more water, more than hands can lift.', None),
    ('railway', 'minecraft:rail', '铁路', 'The Railway', '铁轮滚在铁轨上，同样的力气拉十倍的货。',
     'An iron wheel on an iron rail hauls ten times the load.', None),
])

page('acid', '酸与碱', 'Acids and Alkalis', '怎样做出能溶解一切的液体。', 'How to make liquids that dissolve anything.',
     'minecraft:glass_bottle', 'yellow_terracotta', [
    ('vitriol_oil', 'minecraft:glass_bottle', '矾油', 'Oil of Vitriol', '绿色的矾烧出来的烟，接住了是一种油一样的酸。',
     'The fume from burnt green vitriol, once caught, is an oily acid.', None),
    ('lead_chamber', 'minecraft:gray_stained_glass', '铅的房间', 'The Room of Lead', '这种酸吃掉几乎所有容器，除了铅。',
     'This acid eats nearly every vessel, except lead.', None),
    ('nitrogen_cycle', 'minecraft:glass', '循环的氮', 'Nitre Goes Round', '硝石只是搬运氧的，搬完可以收回来再用。',
     'Nitre only carries the oxygen; it can be caught and sent round again.', None),
    ('contact', 'minecraft:iron_nugget', '催化', 'Catalysis', '有的东西自己不变，却让别的东西变得快。',
     'Some things do not change, yet make others change faster.', None),
    ('poisoned', 'minecraft:spider_eye', '中毒', 'Poisoned', '催化剂的表面被别的东西占住了。',
     'Something else has taken the places on the catalyst.', None),
    ('hydrochloric', 'minecraft:white_dye', '盐酸', 'Spirit of Salt', '强的酸把弱的酸从它的盐里赶出来。',
     'A stronger acid drives a weaker one out of its salt.', None),
    ('nitric', 'minecraft:gunpowder', '硝酸', 'Aqua Fortis', '它能分开金和银。', 'It parts gold from silver.', None),
    ('aqua_regia', 'minecraft:gold_nugget', '王水溶金', 'Gold Dissolved', '两种酸各自都拿金没办法，合在一起却可以。',
     'Neither acid can touch gold alone; together they can.', None),
    ('two_roads', 'minecraft:sugar', '两条路', 'Two Roads', '同一种碱，一条路留下一堆废渣，另一条几乎什么都不剩。',
     'The same alkali: one road leaves heaps of waste, the other almost none.', None),
    ('ammonia_cycle', 'minecraft:snowball', '氨的循环', 'Ammonia Goes Round', '贵的东西不该出现在产品里，也不该出现在废料里。',
     'What is dear should be in neither the product nor the waste.', None),
    ('caustic_soda', 'minecraft:white_concrete_powder', '烧碱', 'Caustic Soda', '石灰把纯碱里的那种气夺走，剩下的碱更烈。',
     'Lime takes the gas from soda, and what is left is fiercer.', None),
    ('chlorine', 'minecraft:lime_dye', '氯', 'Chlorine', '黄绿色，比空气重，往低处走。',
     'Yellow-green, heavier than air, and it runs downhill.', None),
    ('bleaching', 'minecraft:white_wool', '漂白', 'Bleaching', '太阳晒几个月的事，它一天做完。',
     'What the sun does in months, it does in a day.', None),
    ('fertiliser', 'minecraft:wheat', '化肥', 'Fertiliser', '骨头里的磷，酸泡过庄稼才吃得动。',
     'Crops can only take the phosphorus in bone once acid has opened it.', None),
    ('closed_loop', 'minecraft:recovery_compass', '闭环', 'The Closed Loop', '一整天，硝石几乎一点没少。',
     'A whole day, and scarcely any nitre lost.', None, HIDDEN),
])

page('electric', '电与合成', 'Electricity and Synthesis', '怎样用电做化学；空气和黏土里有什么。',
     'How to do chemistry with electricity; what air and clay contain.', 'minecraft:lightning_rod', 'cut_copper', [
    ('frog_leg', 'minecraft:copper_ingot', '蛙腿', 'The Frog\'s Leg', '两种金属隔着一层酸，自己就有了电。',
     'Two metals with acid between them make electricity by themselves.', None),
    ('steady_current', 'minecraft:redstone', '稳定的电流', 'A Steady Current', '把气泡挡在极板外面，电就不会越来越弱。',
     'Keep the bubbles off the plate and the current does not fade.', None),
    ('reversible', 'minecraft:repeater', '可逆', 'Reversible', '用掉的电可以原路灌回去。',
     'Spent electricity can be poured back the way it came.', None),
    ('induction', 'minecraft:compass', '感应', 'Induction', '磁在导线旁边动起来，导线里就有电。',
     'Move a magnet beside a wire and the wire carries a current.', None),
    ('electro_copper', 'minecraft:cut_copper', '纯铜', 'Pure Copper', '电只肯搬铜，别的都留在原地。',
     'The current carries only copper and leaves the rest behind.', None),
    ('anode_mud', 'minecraft:gold_ingot', '泥里的宝', 'Treasure in the Mud', '留在原地的那些，比铜值钱。',
     'What was left behind is worth more than the copper.', None),
    ('water_two_gases', 'minecraft:water_bucket', '水是两种气体', 'Water is Two Gases', '水不是元素。',
     'Water is not an element.', None),
    ('brine_three', 'minecraft:prismarine_crystals', '盐水三产物', 'Three Things from Brine', '一槽盐水，同时给出碱和两种气。',
     'One cell of brine gives an alkali and two gases at once.', None),
    ('arc_furnace', 'minecraft:end_rod', '没有火的高温', 'Heat without Fire', '电弧比任何炭火都热，也不往料里带东西。',
     'An arc is hotter than any coal fire and adds nothing to the charge.', None),
    ('ammonia', 'minecraft:wheat', '空气变肥料', 'Air into Fertiliser', '空气里五分之四是庄稼要的东西，只是太懒。',
     'Four fifths of the air is what crops need, only too idle to react.', None),
    ('hydrogen_temper', 'minecraft:tnt', '氢的脾气', 'The Temper of Hydrogen', '最小的气体会钻进钢里。',
     'The smallest gas creeps into steel.', None),
    ('aluminium', 'minecraft:clay', '黏土里的金属', 'The Metal in Clay', '它抓氧抓得太紧，炭夺不下来，只有电可以。',
     'It grips oxygen too tightly for carbon; only the current can take it.', None),
    ('waterfall_factory', 'minecraft:prismarine', '瀑布边的工厂', 'The Works by the Falls', '这种金属是用电堆出来的，电便宜的地方才做得起。',
     'This metal is made of electricity, and can only be afforded where power is cheap.', None),
    ('stainless', 'minecraft:iron_ingot', '不生锈', 'Stainless', '掺进去的金属先生了一层看不见的锈，把铁护住。',
     'The added metal rusts first, invisibly, and shields the iron.', None),
    ('smokeless_city', 'minecraft:bell', '无烟城', 'The Smokeless City', '什么都造得出来，天还是蓝的。',
     'Everything can be made here, and the sky is still blue.', None, HIDDEN),
    ('full_table', 'minecraft:writable_book', '全表', 'The Whole Table', '笔记本里记满了每一个反应。',
     'Every reaction there is, written in the notebook.', None, HIDDEN),
    ('high_voltage', 'transformer_coil', '高压', 'High Voltage', '电压升十倍，同样的功率只要十分之一的电流，路上少热九十九分。',
     'Ten times the voltage carries the same power with a tenth of the current, and the wire loses a hundredth of the heat.', None, {'parent': 'induction'}),
    ('in_step', 'synchroscope', '同拍', 'In Step', '两台机器要在同一刻朝同一边使劲，差半拍就是对着干。',
     'Two machines must push the same way at the same instant; half a beat apart they fight.', None),
    ('long_line', 'utility_pole', '山里的水，城里的灯', 'Lamps from a Mountain Stream', '力气从此可以留在它生出来的地方，只把电送走。',
     'From now on power can be made where it is found, and only the current need travel.', None, {'parent': 'high_voltage'}),
    ('cold_cycle', 'ammonia_compressor', '搬运热', 'Heat Carried', '冷不是做出来的。同一团气压缩、放热、节流、蒸发，回到起点，热就从冷处搬到了热处。',
     'Cold is not made. The same vapour is squeezed, cooled, throttled and boiled, and comes back to where it began; the heat has moved from the cold place to the warm one.', None),
    ('summer_ice', 'minecraft:ice', '夏天的冰', 'Ice in Summer', '不必等冬天，也不必去山上。',
     'No need to wait for winter, nor to climb a mountain for it.', None, {'parent': 'cold_cycle'}),
])

page('oil', '石油', 'Oil', '地底的油怎样变成光、路和动力。', 'How the oil underground becomes light, roads and power.',
     'oil_derrick', 'polished_basalt_side', [
    ('oil_strike', 'oil_derrick', '黑色的喷泉', 'The Black Fountain', '钻穿的那一刻，是泥浆的比重在说话。',
     'At the moment of the strike, it is the weight of the mud that speaks.', None),
    ('well_killed', 'minecraft:clay_ball', '压井', 'Killing the Well', '喷上天的东西，被更重的泥浆按了回去。',
     'What roared into the sky was pushed back down by heavier mud.', None),
    ('cuts_apart', 'column_tray', '一塔几刀', 'One Tower, Several Cuts', '甑守着换一天罐，塔每一节同时出自己那段。',
     'A still wants its receiver changed all day; every tray of the tower draws its own cut at once.', None),
    ('cracked', 'cracking_still', '断链', 'Broken Chains', '汽油不够就把长链打断——油不是定数。',
     'Short of petrol, break the long chains: the barrel is not a fixed sum.', None),
    ('sweet_oil', 'kerosene_lamp', '脱了硫的灯', 'The Sweetened Lamp', '熏黑灯罩的那点硫，被氢领走了。',
     'The pinch of sulfur that blacked the chimney has been led away by hydrogen.', None),
    # 聚合物（docs/046）
    ('vulcanised', 'vulcanised_rubber', '定了性的橡胶', 'Rubber That Keeps Its Shape', '一点硫、一把火，夏天不化、冬天不脆了。',
     'A pinch of sulfur and a fire: no longer soft in summer nor brittle in winter.', None),
    ('polythene', 'polyethylene', '千斤的釜', 'The Thousand-Atmosphere Pot', '一千多个大气压把气体压成了蜡一样的粉。',
     'Over a thousand atmospheres pressed a gas into a waxy powder.', None, {'parent': 'cracked'}),
])

# ---- translations
ELEMENTS = {
    'h': ('氢', 'hydrogen'), 'li': ('锂', 'lithium'), 'b': ('硼', 'boron'), 'c': ('碳', 'carbon'), 'n': ('氮', 'nitrogen'),
    'o': ('氧', 'oxygen'), 'f': ('氟', 'fluorine'), 'na': ('钠', 'sodium'), 'mg': ('镁', 'magnesium'),
    'al': ('铝', 'aluminium'), 'si': ('硅', 'silicon'), 'p': ('磷', 'phosphorus'), 's': ('硫', 'sulphur'),
    'cl': ('氯', 'chlorine'), 'k': ('钾', 'potassium'), 'ca': ('钙', 'calcium'), 'ti': ('钛', 'titanium'),
    'v': ('钒', 'vanadium'), 'cr': ('铬', 'chromium'), 'mn': ('锰', 'manganese'), 'fe': ('铁', 'iron'),
    'co': ('钴', 'cobalt'), 'ni': ('镍', 'nickel'), 'cu': ('铜', 'copper'), 'zn': ('锌', 'zinc'), 'as': ('砷', 'arsenic'),
    'br': ('溴', 'bromine'), 'mo': ('钼', 'molybdenum'), 'se': ('硒', 'selenium'), 'ag': ('银', 'silver'), 'sn': ('锡', 'tin'), 'sb': ('锑', 'antimony'), 'i': ('碘', 'iodine'),
    'ba': ('钡', 'barium'), 'w': ('钨', 'tungsten'), 'pt': ('铂', 'platinum'), 'au': ('金', 'gold'),
    'hg': ('汞', 'mercury'), 'pb': ('铅', 'lead'), 'bi': ('铋', 'bismuth'), 'u': ('铀', 'uranium')}
for symbol, names in ELEMENTS.items():
    T[f'element.trtr.{symbol}'] = names

# What the player sees happen, not the equation (the equation appears after the relevant assays).
REACTIONS = {
    'lime_calcination': ('石灰岩烧成了一碰就碎的白块', 'Limestone burnt to a crumbling white lump'),
    'slag_formation': ('石灰和砂化在一起，成了玻璃似的渣', 'Lime and sand melted together into a glassy slag'),
    'iron_reduction': ('红色的矿石在炭气里变成了灰色的金属', 'Red ore turned to grey metal in the charcoal gas'),
    'carbon_combustion': ('炭烧掉了，什么也没剩', 'The charcoal burnt away to nothing'),
    'co_formation': ('炭在闷着的火里只烧了一半', 'In a starved fire the charcoal only half-burnt'),
    'wood_pyrolysis': ('木头闷着烧，冒完烟剩下黑色的炭', 'Wood smouldered without air and left black charcoal'),
    'wood_combustion': ('木头见了空气，烧成了灰', 'Wood met the air and burnt to ash'),
    'kaolinite_firing': ('泥坯烧过之后不再怕水', 'Fired clay no longer softens in water'),
    'mullite_formation': ('窑温再高，陶变得致密，敲起来清脆', 'Hotter still, the pot turned dense and rang when struck'),
    'malachite_decomposition': ('绿石头一烧就变黑', 'The green stone turned black in the fire'),
    'chalcocite_roasting': ('灰黑的矿石烧出刺鼻的烟，变成黑粉', 'The grey ore gave a choking smoke and turned to black powder'),
    'troilite_roasting': ('黄褐的矿石烧出刺鼻的烟，变成红粉', 'The brassy ore gave a choking smoke and turned to red powder'),
    'cupric_reduction': ('黑粉和炭一起烧，出了红色的金属', 'Black powder heated with charcoal gave a red metal'),
    'cuprous_reduction': ('红粉和炭一起烧，出了红色的金属', 'Red powder heated with charcoal gave a red metal'),
    'hematite_carbothermal': ('炭给多了，渣里的铁也进了铜', 'With too much charcoal, iron from the slag went into the copper'),
    'refining_carbon': ('开着盖，金属液里的炭先烧掉', 'With the lid off, the charcoal in the melt burnt first'),
    'refining_iron': ('开着盖，铜液里的铁浮成了渣', 'With the lid off, the iron in the copper rose as slag'),
    'refining_copper': ('开着盖太久，铜也开始烧成渣', 'Lid off too long: the copper itself began to burn to slag'),
    'tin_reduction': ('黑砂和炭一起烧，出了白色的金属', 'Black sand heated with charcoal gave a white metal'),
    'tin_oxidation': ('开着盖，锡比铜先烧成渣', 'With the lid off, tin burnt to slag before copper did'),
    'tennantite_roasting': ('灰色的矿石烧出带蒜味的白烟', 'The grey ore gave off a white smoke smelling of garlic'),
    'arsenate_reduction': ('焙烧过的矿和炭一起烧，出了发白的铜', 'Roasted ore heated with charcoal gave a pale copper'),
    'arsenide_oxidation': ('开着盖，发白的铜冒白烟，颜色转红', 'With the lid off the pale copper fumed white and reddened'),
}
for name, texts in REACTIONS.items():
    T[f'reaction.trtr.{name}'] = texts

T.update({
 'item.trtr.sample_bars': ('样品条', 'Sample Bars'), 'item.trtr.touchstone': ('试金石', 'Touchstone'),
 'item.trtr.blowpipe_kit': ('验矿吹管', 'Blowpipe Kit'), 'item.trtr.flame_test_wire': ('焰色丝', 'Flame-Test Wire'),
 'item.trtr.fire_colour_card': ('火色卡', 'Fire-Colour Card'), 'item.trtr.pyrometric_cone': ('测温锥', 'Pyrometric Cone'),
 'item.trtr.balance': ('天平', 'Balance'), 'item.trtr.hydrometer': ('比重计', 'Hydrometer'),
 'item.trtr.litmus_paper': ('石蕊试纸', 'Litmus Paper'), 'item.trtr.mercury_thermometer': ('水银温度计', 'Mercury Thermometer'),
 'item.trtr.pyrometer': ('高温计', 'Pyrometer'), 'item.trtr.dynamometer': ('测功仪', 'Dynamometer'), 'item.trtr.assay_reagent': ('化验试剂', 'Assay Reagent'),
 'item.trtr.assay_slip': ('化验单', 'Assay Slip'), 'item.trtr.notebook': ('笔记本', 'Notebook'),
 'block.trtr.assay_bench': ('化验台', 'Assay Bench'),
 'instrument.trtr.sample_bars': ('样品条', 'Sample bars'), 'instrument.trtr.touchstone': ('试金石', 'Touchstone'),
 'instrument.trtr.blowpipe_kit': ('吹管', 'Blowpipe'), 'instrument.trtr.flame_test_wire': ('焰色丝', 'Flame test'),
 'instrument.trtr.hydrometer': ('比重计', 'Hydrometer'), 'instrument.trtr.litmus_paper': ('石蕊', 'Litmus'),
 'instrument.trtr.mercury_thermometer': ('温度计', 'Thermometer'), 'instrument.trtr.pyrometer': ('高温计', 'Pyrometer'), 'instrument.trtr.dynamometer': ('测功仪', 'Dynamometer'),
 'instrument.trtr.pyrometric_cone': ('测温锥', 'Pyrometric cone'), 'instrument.trtr.assay_bench': ('化验', 'Assay'),

 'tooltip.trtr.knowledge.sample_bars': ('一组留样的金属条。带在身上能分辨少量与微量的成分；拿着它右键，和另一只手里的金属比颜色',
                                        'A set of kept metal bars. Carried, it lets you name minor and trace components; use it to compare the metal in your other hand'),
 'tooltip.trtr.knowledge.touchstone': ('黑色的硅质岩。右键在上面划另一只手里的金属，看金银成色（±5%）',
                                       'Black siliceous stone. Use to streak the metal in your other hand and read its gold or silver fineness (±5%)'),
 'tooltip.trtr.knowledge.blowpipe_kit': ('吹管、炭块和油灯。右键烧另一只手里的小样，看里面有哪些金属',
                                         'Blowpipe, charcoal block and lamp. Use to test the sample in your other hand for the metals it holds'),
 'tooltip.trtr.knowledge.flame_test_wire': ('蘸上另一只手里的样品，对着火右键，看焰色',
                                            'Dip it in the sample in your other hand and use it on a fire to see the flame colour'),
 'tooltip.trtr.knowledge.fire_colour_card': ('一组在已知温度烧成的上釉陶片。带在身上，炉火的颜色读成温度范围（±50 K）',
                                             'Glazed tiles each fired at a known heat. Carried, it turns a fire colour into a temperature range (±50 K)'),
 'tooltip.trtr.knowledge.balance': ('带在身上或放在四格之内，成分显示为百分数',
                                    'Carried or within four blocks, compositions read as percentages'),
 'tooltip.trtr.knowledge.hydrometer': ('对着液体右键，读出比重。对着清水量一次就把零点对准了', 'Use on a liquid to read its density. One reading in clean water sets its zero'),
 'tooltip.trtr.knowledge.litmus_paper': ('对着液体右键，看它是酸是碱。用一张少一张',
                                         'Use on a liquid to see whether it is acid or alkali. Each strip is used once'),
 'tooltip.trtr.knowledge.mercury_thermometer': ('对着设备右键读它的温度，对着空处右键读这里的气温。只在 240～630 K 之间有读数。对着正在化的冰量一次就把零点对准了', 'Use on a device to read its temperature, or in the open to read the air. It only reads between 240 and 630 K. One reading on melting ice sets its zero'),
 'tooltip.trtr.knowledge.pyrometer': ('对着炉子右键读炉温；带在身上，炉况里也读得到。冷端不在冰点上就有偏差：对着正在化的冰量一次', 'Use on a furnace to read its temperature; carried, furnace status shows it too. It is off while its cold end is not at the ice point: take one reading on melting ice'),
 'tooltip.trtr.knowledge.dynamometer': ('夹在轴、齿轮箱或机器的轴头上右键，读转速和扭矩，两样相乘就是功率；带在身上，看轴时后面也有数',
                                          'Use on a shaft, a gearbox or a machine to read its speed and torque, and the power the two make; carried, it adds them to whatever you look at'),
 'tooltip.trtr.knowledge.pyrometric_cone': ('未进窑时潜行右键换号数（06/1/6/10 号）；放进窑内不同格位同烧，出窑看弯曲差异与最高窑温',
                                            'Sneak-use unfired to switch cone number (06/1/6/10); fire across kiln slots to read bend differences and peak heat'),
 'tooltip.trtr.knowledge.cone_grade': ('%s 号锥（%s K 弯倒）· %s', 'Cone %s (bends at %s K) · %s'),
 'tooltip.trtr.knowledge.cone_state.upright': ('直立', 'upright'),
 'tooltip.trtr.knowledge.cone_state.leaning': ('微弯', 'leaning'),
 'tooltip.trtr.knowledge.cone_state.bent': ('弯倒', 'bent'),
 'tooltip.trtr.knowledge.cone_state.flat': ('塌平过烧', 'slumped/overfired'),
 'message.trtr.knowledge.cone_grade_set': ('已调为 %s 号测温锥（%s K 弯倒）', 'Set to Pyrometric Cone %s (bends at %s K)'),
 'tooltip.trtr.knowledge.assay_slip': ('%s 的化验结果', 'Assay of %s'),
 'tooltip.trtr.knowledge.assay_slip_blank': ('空白的化验单', 'A blank assay slip'),
 'tooltip.trtr.knowledge.notebook': ('右键翻开。它只记你亲眼见过的', 'Use to open. It records only what you have seen for yourself'),
 'tooltip.trtr.knowledge.assay_reagent': ('化验台每次用掉一份', 'One is spent for each assay'),
 'tooltip.trtr.knowledge.assayed': ('已化验', 'Assayed'),

 'describe.trtr.mostly': ('主要是%s', 'mostly %s'), 'describe.trtr.some': ('有些%s', 'some %s'),
 'describe.trtr.little': ('少量%s', 'a little %s'), 'describe.trtr.trace': ('微量%s', 'a trace of %s'),
 'describe.trtr.impurities': ('还有杂质', 'and impurities'), 'describe.trtr.separator': ('，', ', '),
 'describe.trtr.rest_unknown': ('其余未知', 'the rest unknown'),
 'fire.trtr.dazzling_white': ('耀白', 'dazzling white'),
 'fire.trtr.range': ('%s（%s～%s K）', '%s (%s–%s K)'), 'fire.trtr.exact': ('%s（%s K）', '%s (%s K)'),
 'flame.trtr.yellow': ('黄', 'yellow'), 'flame.trtr.lilac': ('淡紫', 'lilac'), 'flame.trtr.crimson': ('深红', 'crimson'),
 'flame.trtr.brick_red': ('砖红', 'brick red'), 'flame.trtr.apple_green': ('黄绿', 'apple green'),
 'flame.trtr.blue_green': ('蓝绿', 'blue-green'), 'flame.trtr.bright_green': ('亮绿', 'bright green'),

 'message.trtr.knowledge.no_sample': ('另一只手里要拿着样品', 'Hold a sample in your other hand'),
 'message.trtr.knowledge.nothing_to_measure': ('这里没什么可量的', 'Nothing to measure here'),
 'message.trtr.knowledge.sample.standard_copper': ('纯铜条', 'the copper bar'),
 'message.trtr.knowledge.sample.standard_bronze': ('青铜条', 'the bronze bar'),
 'message.trtr.knowledge.sample.same': ('和%s分不出来', 'Indistinguishable from %s'),
 'message.trtr.knowledge.sample.redder': ('比%s更红', 'Redder than %s'),
 'message.trtr.knowledge.sample.paler': ('比%s更白', 'Paler than %s'),
 'message.trtr.knowledge.sample.greyer': ('比%s更灰', 'Greyer than %s'),
 'message.trtr.knowledge.sample.not_metal': ('这不是金属，没法比', 'Not a metal: nothing to compare'),
 'message.trtr.knowledge.touchstone': ('划痕是%s，成色约 %s%%（±%s%%）', 'The streak is %s, about %s%% fine (±%s%%)'),
 'message.trtr.knowledge.touchstone.none': ('划痕里没有金也没有银', 'The streak shows neither gold nor silver'),
 'message.trtr.knowledge.blowpipe': ('炭块上留下的金属：%s', 'Metals left on the charcoal: %s'),
 'message.trtr.knowledge.blowpipe.none': ('炭块上什么金属也没留下', 'No metal left on the charcoal'),
 'message.trtr.knowledge.flame': ('焰色：%s', 'Flame colour: %s'),
 'message.trtr.knowledge.flame.none': ('火焰没有变色', 'The flame does not change colour'),
 'message.trtr.knowledge.hydrometer': ('比重 %s', 'Density %s'),
 'message.trtr.knowledge.litmus.red': ('试纸变红：酸', 'The paper turns red: acid'),
 'message.trtr.knowledge.litmus.blue': ('试纸变蓝：碱', 'The paper turns blue: alkali'),
 'message.trtr.knowledge.litmus.unchanged': ('试纸不变色', 'The paper does not change'),
 'message.trtr.knowledge.thermometer': ('%s K', '%s K'),
 'message.trtr.knowledge.thermometer_air': ('这里的气温 %s K', 'The air here: %s K'),
 'message.trtr.knowledge.pyrometer': ('%s K（±%s K）', '%s K (±%s K)'),
 'message.trtr.knowledge.dynamometer': ('%s r/min · %s N·m · %s W', '%s r/min · %s N·m · %s W'),
 'message.trtr.knowledge.cone_straight': ('还直立着：没到过 800 K', 'Still upright: never reached 800 K'),
 'message.trtr.knowledge.cone_bent': ('弯倒了：到过约 %s K（±%s K）', 'Bent over: reached about %s K (±%s K)'),
 'message.trtr.knowledge.assayed': ('化验了%s', 'Assayed %s'),
 'message.trtr.knowledge.assay.no_sample': ('手里要拿着带成分的东西', 'Hold something that has a composition'),
 'message.trtr.knowledge.assay.already_assayed': ('这一叠已经化验过了', 'This stack has been assayed already'),
 'message.trtr.knowledge.assay.no_reagent': ('没有化验试剂', 'No assay reagent'),

 'key.trtr.inspect': ('按住查看说明（机器界面）', 'Hold to Inspect (machine screens)'),
 'key.trtr.notebook': ('打开笔记本', 'Open Notebook'), 'key.categories.trtr': ('走向现实', 'The Road to Reality'),
 'screen.trtr.notebook': ('笔记本', 'Notebook'),
 'screen.trtr.notebook.empty': ('还什么都没记下。', 'Nothing written yet.'),
 'screen.trtr.notebook.chapter.substances': ('物质', 'Substances'),
 'screen.trtr.notebook.chapter.reactions': ('反应', 'Reactions'),
 'screen.trtr.notebook.chapter.charges': ('炉次', 'Heats'),
 'screen.trtr.notebook.chapter.sites': ('矿点', 'Ore sites'),
 'screen.trtr.notebook.chapter.readings': ('读数', 'Readings'),
 'screen.trtr.notebook.charge': ('%s · %s 秒 · 最高火色 %s', '%s · %s s · hottest %s'),
 'screen.trtr.notebook.product': ('产物：%s', 'Product: %s'),
 'screen.trtr.notebook.site': ('%s（%s, %s, %s）%s', '%s (%s, %s, %s) %s'),
 'screen.trtr.notebook.reading': ('%s：%s', '%s: %s'),
})
lang(T)
print(f'Knowledge data generated: {ADVANCEMENTS} advancements.')


# ================================================================ gaps: recipes of the remaining instruments,
# blue glass, barometer, instrument quality, action-bar warnings, floating status over a furnace core
shapeless('touchstone', ['minecraft:flint', 'minecraft:flint', 'squared_stone'])
shapeless('litmus_paper', ['minecraft:paper', 'minecraft:glow_lichen'], count=4)
shapeless('blue_glass', ['minecraft:blue_stained_glass_pane', 'flint_shard'])
shapeless('barometer', ['glass_tube', 'mercury_flask', '#minecraft:planks'])
# balance, hydrometer, mercury thermometer, pyrometer, dynamometer: assembled from three parts each, the quality follows the parts
write('data/trtr/recipe/instrument_assembly.json', {'type': 'trtr:instrument_assembly', 'category': 'misc'})
for recipe, ingredient in {'touchstone': 'squared_stone', 'litmus_paper': 'minecraft:paper', 'blue_glass': 'flint_shard',
                           'barometer': 'glass_tube', 'instrument_assembly': 'glass_tube'}.items():
    unlock(recipe, ingredient)
for name in ['blue_glass', 'barometer']:
    item_model(name)
lang({
    'item.trtr.blue_glass': ('蓝玻璃片', 'Blue Glass'), 'item.trtr.barometer': ('气压计', 'Barometer'),
    'tooltip.trtr.blue_glass': ('带在身上：焰色丝滤去钠黄，看得见钾紫', 'Carried: the flame test filters out sodium yellow and shows potassium lilac'),
    'tooltip.trtr.knowledge.barometer': ('右键看汞柱：降了要下雨，升了要放晴', 'Use to read the column: falling means rain, rising means it will clear'),
    'tooltip.trtr.knowledge.quality.crude': ('做工粗：读数只有标准的四分之一那么细（没退火的玻璃、铅砝码）',
                                             'Crude work: reads four times coarser (unannealed glass, lead weights)'),
    'tooltip.trtr.knowledge.quality.fine': ('做工精：读数比标准的细一倍', 'Fine work: reads twice as fine'),
    'instrument.trtr.barometer': ('气压计', 'Barometer'),
    'message.trtr.knowledge.barometer.falling': ('汞柱在降：不出五分钟要下雨', 'The mercury is falling: rain within five minutes'),
    'message.trtr.knowledge.barometer.rising': ('汞柱在升：雨快停了', 'The mercury is rising: the rain will soon stop'),
    'message.trtr.knowledge.barometer.low': ('汞柱很低：雨还要下一阵', 'The mercury stands low: more rain to come'),
    'message.trtr.knowledge.barometer.steady': ('汞柱稳着：天不会变', 'The mercury is steady: settled weather'),
    'message.trtr.knowledge.blowpipe_signs': ('炭块上留下的金属：%s；%s', 'Metals left on the charcoal: %s; %s'),
    'blowpipe.trtr.lead': ('黄色升华圈（铅）', 'a yellow coating (lead)'),
    'blowpipe.trtr.zinc': ('升华圈热时黄、冷了变白（锌）', 'a coating yellow while hot, white when cold (zinc)'),
    'blowpipe.trtr.arsenic': ('蒜臭（砷）', 'a smell of garlic (arsenic)'),
    'blowpipe.trtr.antimony': ('浓白烟（锑）', 'dense white fumes (antimony)'),
    'message.trtr.knowledge.flame_masked': ('焰色：%s。钠的黄光太亮，要隔蓝玻璃才看得出有没有钾',
                                            'Flame colour: %s. The sodium yellow is too bright: look through blue glass to tell whether potassium is there'),
    'warning.trtr.boiler_water': ('锅炉水位低：%s%%', 'Boiler water low: %s%%'),
    'warning.trtr.boiler_pressure': ('锅炉超压：%s atm（额定 %s）', 'Boiler over pressure: %s atm (rated %s)'),
    'warning.trtr.firedamp': ('安全灯的火焰拉长了：瓦斯 %s%%', 'The safety lamp flame is lengthening: firedamp %s%%'),
    'warning.trtr.firedamp_explosive': ('瓦斯 %s%%，在爆炸限内！灭掉一切明火', 'Firedamp %s%%, inside the explosive range! Put out every naked flame'),
    'warning.trtr.low_oxygen': ('安全灯发暗：氧气只有 %s%%', 'The safety lamp burns dim: oxygen down to %s%%'),
    'warning.trtr.carbon_monoxide': ('笼里的鸟蔫了：有一氧化碳', 'The bird in the cage is drooping: carbon monoxide'),
})

# The font of chemical equations (chem.Notation, component.ChemText): reaction arrows that carry their condition,
# painted by paint_font_textures.py; every other character comes from the default font.
write('assets/trtr/font/chem.json', {'providers': [
    {'type': 'bitmap', 'file': 'trtr:font/chem.png', 'height': 10, 'ascent': 8, 'chars': ['\u27f6\u27ff\u27f9']},
    {'type': 'reference', 'id': 'minecraft:default'}]})
print('Knowledge gaps generated.')


# ================================================================ final round: burette, spectroscope, microscope,
# itemised assays (knowledge.LabReadings). Assembled like the other instruments (InstrumentRecipe).
for name in ['burette', 'spectroscope', 'microscope']:
    item_model(name)
for test, reagent in {'precious': 'cupel', 'carbon': 'slaked_lime', 'sulfur': 'litmus_paper', 'copper': 'iron_nails', 'phosphorus': 'ammonium_molybdate'}.items():
    tag('item', f'assay/{test}', [f'trtr:{reagent}'])
lang({
    'item.trtr.burette': ('滴定管', 'Burette'), 'item.trtr.spectroscope': ('分光镜', 'Spectroscope'),
    'item.trtr.microscope': ('显微镜', 'Microscope'),
    'instrument.trtr.burette': ('滴定管', 'Burette'), 'instrument.trtr.spectroscope': ('分光镜', 'Spectroscope'),
    'instrument.trtr.microscope': ('显微镜', 'Microscope'),
    'tooltip.trtr.knowledge.burette': ('对着盛溶液的容器右键，用掉一张石蕊试纸，读出酸碱浓度和中和它要多少碱或酸。带在身上，容器里的浓度读到两位小数',
                                       'Use on a vessel of solution: spends one litmus strip, reads the acid or alkali strength and what it takes to neutralise it. Carried, vessels read to two decimals'),
    'tooltip.trtr.knowledge.spectroscope': ('右键看另一只手里样品的谱线，认得出吹管看不见的微量元素；对着吹炼的转炉右键，看火焰里碳、硅、锰还剩多少',
                                            'Use to see the spectrum of the sample in your other hand, down to traces the blowpipe misses; use on a converter to read the carbon, silicon and manganese left from its flame'),
    'tooltip.trtr.knowledge.microscope': ('右键看另一只手里的铁件：组织、含碳、会不会热脆冷脆；看矿石：要碾到多细才解离。带在身上，铁件的提示给出精确数值',
                                          'Use on ironwork in your other hand for its structure, carbon and brittleness; on ore for how fine it must be ground. Carried, ironwork tooltips give exact figures'),
    'message.trtr.knowledge.burette.acid': ('酸 %s mol/L，pH %s；中和整槽要 %s mol 烧碱', 'Acid %s mol/L, pH %s; neutralising the lot takes %s mol of caustic soda'),
    'message.trtr.knowledge.burette.alkali': ('碱 %s mol/L，pH %s；中和整槽要 %s mol 盐酸', 'Alkali %s mol/L, pH %s; neutralising the lot takes %s mol of hydrochloric acid'),
    'message.trtr.knowledge.burette.neutral': ('一滴就变色：没有强酸也没有强碱', 'One drop turns it: neither strong acid nor strong alkali'),
    'message.trtr.knowledge.burette.no_indicator': ('要一张石蕊试纸作指示剂', 'Needs a strip of litmus paper as indicator'),
    'message.trtr.knowledge.spectrum': ('谱线：%s', 'Lines: %s'),
    'message.trtr.knowledge.spectrum.traces': ('谱线：%s；很弱的还有：%s', 'Lines: %s; very faint: %s'),
    'message.trtr.knowledge.spectrum.only_traces': ('只有很弱的谱线：%s', 'Only very faint lines: %s'),
    'message.trtr.knowledge.spectrum.none': ('一条亮线也没有', 'Not one bright line'),
    'message.trtr.knowledge.spectrum.converter': ('火焰的谱线：铁水里还有碳 %s%%、硅 %s%%、锰 %s%%', 'Lines in the flame: the iron still holds %s%% carbon, %s%% silicon, %s%% manganese'),
    'message.trtr.knowledge.spectrum.sun': ('太阳光里有钠、铁、氢的线，还有一条黄线，和地上哪种元素都对不上',
                                            'Sunlight shows the lines of sodium, iron and hydrogen, and one yellow line that matches no element on earth'),
    'message.trtr.knowledge.microscope.nothing': ('看不出什么：要一块矿石，或者一件铁', 'Nothing to make out: it needs ore or a piece of iron'),
    'message.trtr.knowledge.microscope.metal': ('%s；含碳 %s%%；%s', '%s; carbon %s%%; %s'),
    'message.trtr.knowledge.microscope.locked': ('%s还嵌在脉石里：要碾到%s才分得开', '%s still locked in the gangue: grind to %s to free it'),
    'message.trtr.knowledge.microscope.free': ('%s的颗粒已经和脉石分开（%s就够）', 'The %s grains are already free of the gangue (%s is fine enough)'),
    'metallography.trtr.cast_iron': ('铸铁：石墨片和渗碳体', 'cast iron: graphite flakes and cementite'),
    'metallography.trtr.martensite': ('马氏体针：淬过，没有回火，脆', 'martensite needles: quenched, not tempered, brittle'),
    'metallography.trtr.tempered': ('回火马氏体', 'tempered martensite'),
    'metallography.trtr.blister': ('渗碳层还没有匀开：外面珠光体，里面铁素体', 'carbon not yet evened out: pearlite skin, ferrite core'),
    'metallography.trtr.ferrite': ('铁素体', 'ferrite'),
    'metallography.trtr.ferrite_pearlite': ('铁素体和珠光体', 'ferrite and pearlite'),
    'metallography.trtr.pearlite': ('珠光体', 'pearlite'),
    'metallography.trtr.cementite': ('珠光体，晶界上有渗碳体网', 'pearlite with a network of cementite'),
    'metallography.trtr.hot_short': ('晶界上有硫化铁膜：烧红了一锤就裂', 'iron sulphide along the grain boundaries: it will crack under the hammer when hot'),
    'metallography.trtr.cold_short': ('晶粒粗大、含磷：天冷会断', 'coarse grain with phosphorus: it will snap in the cold'),
    'metallography.trtr.slag': ('有拉长的渣丝', 'drawn-out threads of slag'),
    'metallography.trtr.clean': ('干净，没有夹杂', 'clean, no inclusions'),
    'message.trtr.knowledge.itemised.precious': ('%s：灰吹得银 %s%%、金 %s%%', '%s: cupelled to %s%% silver, %s%% gold'),
    'message.trtr.knowledge.itemised.carbon': ('%s：含碳 %s%%', '%s: %s%% carbon'),
    'message.trtr.knowledge.itemised.sulfur': ('%s：含硫 %s%%', '%s: %s%% sulphur'),
    'message.trtr.knowledge.itemised.phosphorus': ('%s：含磷 %s%%', '%s: %s%% phosphorus'),
    'message.trtr.knowledge.itemised.copper': ('%s：含铜 %s%%', '%s: %s%% copper'),
    'tooltip.trtr.knowledge.assay_bench': ('手持带成分的物品右键，消耗一份化验试剂，得到化验单；这一叠物品此后直接显示完整成分。只想知道一样：另一只手拿灰皿测金银、熟石灰测碳、石蕊测硫、铁钉测铜、钼酸铵测磷，不用试剂',
                                           'Use with a material in hand: one assay reagent is spent, you get a slip, and that stack shows its full composition from then on. For one element only, hold in the other hand a cupel (silver, gold), slaked lime (carbon), litmus (sulphur) or iron nails (copper); no reagent needed'),
    'tooltip.trtr.forge.estimate': ('看火花含碳约 %s%% · 锉着硬度约 %s', 'By the sparks about %s%% carbon · by the file hardness about %s'),
})
lang({
    'screen.trtr.notebook.chapter.sheets': ('配料单', 'Sheets'),
    'screen.trtr.notebook.sheet': ('%s · 全程 %s 秒', '%s · %s s in all'),
    'screen.trtr.notebook.step.fuel': ('%s 秒：加燃料 %s × %s', '%s s: fuel %s x %s'),
    'screen.trtr.notebook.step.charge': ('%s 秒：装 %s × %s', '%s s: charge %s x %s'),
    'screen.trtr.notebook.step.light': ('%s 秒：点火', '%s s: light it'),
    'screen.trtr.notebook.step.lid': ('%s 秒：开或合炉盖', '%s s: open or close the lid'),
    'screen.trtr.notebook.step.pump': ('%1$s 秒：压风箱 %3$s 下', '%1$s s: %3$s strokes of the bellows'),
    'screen.trtr.notebook.step.cast': ('%s 秒：浇 %s × %s', '%s s: pour %s x %s'),
    'screen.trtr.notebook.step.skim': ('%s 秒：撇渣', '%s s: skim the slag'),
    'screen.trtr.notebook.step.click': ('%s 秒：手持%s右键，用掉 %s', '%s s: use %s on it, %s spent'),
    'screen.trtr.notebook.step.hand': ('%1$s 秒：空手右键 %3$s 次', '%1$s s: %3$s uses with an empty hand'),
    'property.trtr.decomposes': ('烧到约 %s K 分解', 'Breaks down at about %s K'),
    'property.trtr.burns': ('在空气里烧到约 %s K 就氧化', 'Oxidises in air at about %s K'),
    'property.trtr.tarnishes': ('放在空气里会慢慢氧化', 'Oxidises slowly in air'),
    'property.trtr.with_water': ('遇水起变化，成了%s', 'Reacts with water, giving %s'),
    'property.trtr.reduced': ('和%s一起烧到约 %s K，还原成%s', 'Heated with %s to about %s K it is reduced to %s'),
    'property.trtr.dissolves': ('溶于%s', 'Dissolves in %s'),
    'property.trtr.flame': ('焰色：%s', 'Flame colour: %s'),
})
# What the notebook and the recipe viewers call a reaction: what a player sees happen. Reactions named by their own modules are not here.
REACTION_NAMES = {
    'acetylene_combustion': ('乙炔烧出亮白的火焰', 'Acetylene burns with a bright white flame'),
    'acetylene_generation': ('电石遇水冒出乙炔', 'Carbide and water give off acetylene'),
    'alum_hydration': ('烧过的明矾吸水结晶', 'Burnt alum takes up water and crystallises'),
    'alumina_calcination': ('氢氧化铝烧掉水，成了氧化铝', 'The hydrate loses its water and turns to alumina'),
    'alunite_roasting': ('明矾石烧透，浸得出明矾', 'Alunite roasted so that alum can be leached from it'),
    'ammonia_oxidation': ('氨在铂网上烧成一氧化氮', 'Ammonia burns to nitric oxide on platinum gauze'),
    'ammonium_nitrate_formation': ('氨水中和硝酸，得硝铵', 'Ammonia and nitric acid make ammonium nitrate'),
    'arsenopyrite_roasting': ('毒砂焙烧，跑出砒霜的白烟', 'Arsenopyrite roasts and gives off white arsenic'),
    'azurite_decomposition': ('蓝铜矿烧成了黑色的氧化铜', 'Azurite burns to black copper oxide'),
    'bayer_digestion': ('热碱液溶出铝土矿里的铝', 'Hot lye dissolves the alumina out of bauxite'),
    'bayer_precipitation': ('碱液凉下来，析出氢氧化铝', 'The liquor cools and drops its hydrate'),
    'borax_glass': ('硼砂和沙熔成耐热的玻璃', 'Borax and sand melt to a heatproof glass'),
    'brass_alloying': ('炉甘石里的锌渗进铜，成了黄铜', 'Zinc from calamine soaks into copper: brass'),
    'carbide_formation': ('生石灰和焦炭在电弧下成了电石', 'Quicklime and coke make carbide under the arc'),
    'carburization': ('木炭把碳渗进铁里', 'Charcoal carries carbon into the iron'),
    'caustic_carbonation': ('烧碱吸了二氧化碳，变回纯碱', 'Lye takes up carbon dioxide and turns back to soda'),
    'chalcopyrite_roasting': ('黄铜矿焙烧，冒出呛人的硫烟', 'Chalcopyrite roasts with choking sulfur fumes'),
    'chalcopyrite_weathering': ('黄铜矿风化，淋出胆矾', 'Chalcopyrite weathers and bleeds blue vitriol'),
    'chlor_alkali': ('盐水通电，出氯气、氢气和烧碱', 'Brine under current gives chlorine, hydrogen and lye'),
    'chloroplatinate_ignition': ('铂盐灼烧，剩下海绵状的铂', 'The platinum salt burns down to platinum sponge'),
    'chloroplatinate_precipitation': ('王水里加铵盐，铂成黄色沉淀', 'Ammonium salt drops platinum from aqua regia as a yellow powder'),
    'chromite_reduction': ('铬铁矿在电弧下还原成铬铁', 'Chromite is reduced to ferrochrome under the arc'),
    'cinnabar_roasting': ('朱砂烧出水银', 'Cinnabar gives up its quicksilver'),
    'clinker': ('石灰和黏土烧结成水泥熟料', 'Lime and clay sinter to cement clinker'),
    'copper_plating': ('铜一层层镀了上去', 'Copper goes on layer by layer'),
    'cryolite_synthesis': ('氢氟酸、氧化铝和碱合成冰晶石', 'Hydrofluoric acid, alumina and lye make cryolite'),
    'cupellation': ('铅氧化流走，灰皿里剩下银', 'The lead oxidises away and leaves silver in the cupel'),
    'cupric_chloride_from_oxide': ('氧化铜溶进盐酸，成了氯化铜', 'Copper oxide dissolves in muriatic acid to cupric chloride'),
    'deacon_chlorine': ('盐酸气过热铜盐，变成氯气', 'Hydrogen chloride turns to chlorine over hot copper salt'),
    'direct_reduction': ('炭直接把氧化亚铁还原成铁', 'Carbon takes the oxygen straight from the iron oxide'),
    'downs_sodium': ('熔盐通电，浮出金属钠', 'Molten salt under current floats up sodium'),
    'fayalite_fluxing': ('石灰把渣里的铁换了出来', 'Lime frees the iron held in the slag'),
    'fayalite_formation': ('铁和石英成了黑色的渣', 'Iron and quartz run together to black slag'),
    'firedamp_afterdamp': ('瓦斯缺氧没烧透，留下一氧化碳', 'Firedamp short of air leaves carbon monoxide'),
    'firedamp_combustion': ('瓦斯炸了', 'The firedamp explodes'),
    'galena_roasting': ('方铅矿焙烧成密陀僧', 'Galena roasts to litharge'),
    'garnierite_roasting': ('硅镁镍矿烧掉水，成了氧化物', 'Garnierite loses its water and turns to oxide'),
    'goethite_dehydration': ('褐铁矿烧红，成了赤铁矿', 'Brown ore loses its water and turns red'),
    'gold_in_aqua_regia': ('金子溶进了王水', 'Gold dissolves in aqua regia'),
    'gold_plating': ('金一层层镀了上去', 'Gold goes on layer by layer'),
    'haber': ('氢和氮在铁触媒上合成氨', 'Hydrogen and nitrogen make ammonia over iron'),
    'hall_heroult': ('冰晶石里的氧化铝通电，沉下铝水', 'Alumina in cryolite gives up molten aluminium'),
    'hematite_to_magnetite': ('赤铁矿被煤气还原成磁铁矿', 'Furnace gas turns hematite to magnetite'),
    'hydrofluoric_from_fluorite': ('萤石加浓硫酸，放出氢氟酸', 'Fluorspar and strong vitriol give hydrofluoric acid'),
    'iron_blow': ('风把铁也烧进了渣', 'The blast burns iron into the slag'),
    'lime_carbonation': ('石灰砂浆吸了二氧化碳，硬成石头', 'Lime mortar takes up carbon dioxide and sets to stone'),
    'lime_dehydration': ('熟石灰烧掉水，变回生石灰', 'Slaked lime loses its water and is quick again'),
    'lime_slaking': ('生石灰遇水发热，化成熟石灰', 'Quicklime meets water, heats up and slakes'),
    'litharge_reduction': ('炭把密陀僧还原成铅', 'Charcoal turns litharge back to lead'),
    'magnesia_calcination': ('氢氧化镁烧成苦土', 'Magnesium hydroxide burns to magnesia'),
    'magnesia_precipitation': ('熟石灰从卤水里沉出氢氧化镁', 'Slaked lime settles magnesium hydroxide out of bittern'),
    'magnesium_electrolysis': ('熔融的氯化镁通电，浮出镁', 'Molten magnesium chloride under current floats up magnesium'),
    'magnetite_roasting': ('磁铁矿焙烧成赤铁矿', 'Magnetite roasts to hematite'),
    'magnetite_to_wustite': ('磁铁矿再被还原，成了氧化亚铁', 'Magnetite is reduced further, to wustite'),
    'manganese_blow': ('风烧掉铁水里的锰', 'The blast burns out the manganese'),
    'manganese_deoxidation': ('锰夺走了钢水里的氧', 'Manganese takes the oxygen out of the steel'),
    'manganese_reduction': ('木炭把软锰矿里的锰还原进铁', 'Charcoal brings manganese from its ore into the iron'),
    'manganous_reduction': ('炭把氧化锰还原成锰', 'Carbon reduces manganese oxide to the metal'),
    'nickel_plating': ('镍一层层镀了上去', 'Nickel goes on layer by layer'),
    'nickel_reduction': ('炭把氧化镍还原成镍', 'Carbon reduces nickel oxide to the metal'),
    'nitric_absorption': ('水吸了棕烟，成了硝酸', 'Water takes up the brown fumes and turns to nitric acid'),
    'pentlandite_roasting': ('镍黄铁矿焙烧，冒出硫烟', 'Pentlandite roasts with sulfur fumes'),
    'phosphate_slag': ('石灰把磷锁进了渣里', 'Lime locks the phosphorus into the slag'),
    'phosphorus_blow': ('后吹烧掉铁水里的磷', 'The afterblow burns out the phosphorus'),
    'phosphorus_furnace': ('磷灰石在电弧下放出白磷', 'Phosphate rock gives off white phosphorus under the arc'),
    'phosphorus_reduction': ('磷被炭还原，进了铁水', 'Phosphorus is reduced and goes into the iron'),
    'phosphorus_roasting': ('矿里的磷烧成了氧化物', 'The phosphorus in the ore burns to its oxide'),
    'platinum_in_aqua_regia': ('铂溶进了王水', 'Platinum dissolves in aqua regia'),
    'potash_glass': ('草木灰和沙熔成了玻璃', 'Potash and sand melt to glass'),
    'pyrite_decomposition': ('黄铁矿闷着烧，蒸出硫磺', 'Pyrite heated shut in gives up sulfur'),
    'pyrite_roasting': ('黄铁矿自己烧起来，冒出硫烟', 'Pyrite burns by itself with sulfur fumes'),
    'pyrite_weathering': ('黄铁矿风化，淋出绿矾和酸', 'Pyrite weathers and bleeds green vitriol and acid'),
    'pyrolusite_decomposition': ('软锰矿烧热，放出氧气', 'Pyrolusite gives off oxygen when hot'),
    'roast_reaction_lead': ('没烧透的方铅矿和密陀僧反应，出了铅', 'Raw galena meets litharge and lead runs out'),
    'salt_glazing': ('盐在窑里化气，给陶器挂了釉', 'Salt turns to vapour in the kiln and glazes the ware'),
    'scheelite_digestion': ('盐酸分解白钨矿，剩下黄色的钨酸', 'Muriatic acid breaks up scheelite and leaves yellow tungstic acid'),
    'siderite_decomposition': ('菱铁矿烧掉二氧化碳，成了氧化铁', 'Siderite loses carbon dioxide and turns to oxide'),
    'silica_reduction': ('炭把石英里的硅还原进铁水', 'Carbon brings silicon from quartz into the iron'),
    'silicon_blow': ('风烧掉铁水里的硅，炉温窜高', 'The blast burns out the silicon and the heat shoots up'),
    'silver_in_nitric': ('银溶进硝酸，成了硝酸银', 'Silver dissolves in nitric acid to silver nitrate'),
    'silver_mirror': ('糖把银还原在玻璃上，成了镜子', 'Sugar brings the silver down on the glass: a mirror'),
    'silver_plating': ('银一层层镀了上去', 'Silver goes on layer by layer'),
    'slag_decarburization': ('富铁的渣烧掉了铁里的碳', 'Slag rich in iron burns the carbon out of the metal'),
    'slag_desulfurization': ('石灰渣带走了铁水里的硫', 'Limy slag carries the sulfur out of the iron'),
    'smithsonite_decomposition': ('炉甘石烧掉二氧化碳，成了氧化锌', 'Calamine loses carbon dioxide and turns to zinc oxide'),
    'soda_glass': ('纯碱、石灰和沙熔成了玻璃', 'Soda, lime and sand melt to glass'),
    'sphalerite_roasting': ('闪锌矿焙烧成氧化锌', 'Zinc blende roasts to the oxide'),
    'manganic_decomposition': ('烧得更热，三氧化二锰再放氧，成了氧化亚锰', 'Hotter still, manganic oxide gives off more oxygen and leaves manganous oxide'),
    'sulfide_waste_weathering': ('碱渣受潮，冒出臭鸡蛋味的硫化氢', 'Damp alkali waste gives off hydrogen sulfide'),
    'thermite_chromite': ('铝粉引燃，铬铁矿还原成铬铁', 'Aluminium fires and chromite gives ferrochrome'),
    'thermite_chromium': ('铝粉引燃，流出不含碳的铬', 'Aluminium fires and chromium runs out free of carbon'),
    'thermite_iron': ('铝粉引燃，流出白热的铁水', 'Aluminium fires and white-hot iron runs out'),
    'thermite_manganese': ('铝粉引燃，流出不含碳的锰', 'Aluminium fires and manganese runs out free of carbon'),
    'thermite_vanadium': ('铝粉引燃，流出金属钒', 'Aluminium fires and vanadium runs out'),
    'tungsten_reduction': ('热氢气把氧化钨还原成钨粉', 'Hot hydrogen reduces the oxide to tungsten powder'),
    'vitriol_distillation': ('绿矾闷烧，蒸出矾油', 'Green vitriol distils to oil of vitriol'),
    'water_electrolysis': ('水通了电，分成氢气和氧气', 'Water under current parts into hydrogen and oxygen'),
    'water_gas': ('水汽穿过红炭，成了水煤气', 'Steam through glowing carbon makes water gas'),
    'water_gas_shift': ('一氧化碳和水汽换成了氢气', 'Carbon monoxide and steam trade places for hydrogen'),
    'wolframite_reduction': ('热氢气把黑钨矿还原成钨和铁', 'Hot hydrogen reduces wolframite to tungsten and iron'),
    'wustite_reduction': ('煤气夺走最后的氧，剩下铁', 'The gas takes the last oxygen and leaves iron'),
    'wustite_roasting': ('铁皮在火里又烧红，成了赤铁矿', 'Wustite burns red again to hematite'),
    'zinc_electrowinning': ('硫酸锌液通电，锌沉在阴极上', 'Zinc comes down on the cathode from its liquor'),
    'zinc_reduction': ('炭把氧化锌还原，锌成了蒸气', 'Carbon reduces the oxide and zinc comes off as vapour'),
    # what happens in the vessels (FluidReactions)
    'causticizing_potash': ('熟石灰把钾碱换成了苛性钾', 'Slaked lime turned potash caustic'),
    'causticizing_soda': ('熟石灰把纯碱换成了烧碱，沉下白垩', 'Slaked lime turned soda caustic and dropped chalk'),
    'copper_cementation': ('铁在胆水里裹上了一层红铜', 'Iron in blue vitriol coated itself with copper'),
    'copper_sulfate_from_oxide': ('氧化铜溶进硫酸，水变蓝了', 'Copper oxide dissolved in vitriol and turned it blue'),
    'iron_in_acid': ('铁在酸里冒泡，慢慢溶掉', 'Iron fizzed and dissolved in the acid'),
    'limestone_hydrochloric': ('石灰石在盐酸里冒泡，溶没了', 'Limestone fizzed away in hydrochloric acid'),
    'limestone_sulfuric': ('石灰石在硫酸里冒泡，结出石膏', 'Limestone fizzed in vitriol and left gypsum'),
    'neutralisation_lime_hydrochloric': ('熟石灰中和了盐酸', 'Slaked lime neutralised hydrochloric acid'),
    'neutralisation_lime_nitric': ('熟石灰中和了硝酸', 'Slaked lime neutralised nitric acid'),
    'neutralisation_lime_sulfuric': ('熟石灰中和了硫酸，沉下石膏', 'Slaked lime neutralised vitriol and dropped gypsum'),
    'neutralisation_potash_nitric': ('苛性钾中和硝酸，成了硝石', 'Caustic potash and nitric acid made saltpetre'),
    'neutralisation_soda_hydrochloric': ('烧碱中和盐酸，成了盐水', 'Caustic soda and hydrochloric acid made brine'),
    'neutralisation_soda_sulfuric': ('烧碱中和硫酸，成了芒硝水', 'Caustic soda and vitriol made a sodium sulfate liquor'),
    'nitre_conversion': ('硝土的水遇钾碱，沉下白垩，留下硝石', 'Potash dropped chalk from the nitre liquor and left saltpetre'),
    'soda_ash_hydrochloric': ('纯碱在盐酸里冒泡，成了盐水', 'Soda fizzed in hydrochloric acid and left brine'),
    'soda_ash_sulfuric': ('纯碱在硫酸里冒泡，成了芒硝水', 'Soda fizzed in vitriol and left a sodium sulfate liquor'),
    'sulfur_trioxide_hydration': ('白雾溶进水里，成了硫酸', 'The white fumes dissolved to sulfuric acid'),
}
lang({f'reaction.trtr.{key}': values for key, values in REACTION_NAMES.items()})
print('Lab instruments generated.')

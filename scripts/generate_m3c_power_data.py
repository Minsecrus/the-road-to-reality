"""M3c power (docs/018 机械动力, docs/013 水力 / 木工与机械件): recipes, models, loot, tags, translations.

Woodworking-bench recipes live in code (com.trtr.power.WoodworkingRecipes); only the handful of
hand-crafting recipes are data. Textures are not painted here: see scripts/texture_requests/power.md.
"""
from trtr_gen import (FACES, FACING_ROTATION, block_item_model, box, drops_self, item_model, lang, shaped,
                      shapeless, tag, unlock, write)

AXIS_ROTATION = {'y': {}, 'x': {'x': 90, 'y': 90}, 'z': {'x': 90}}
SHAFT = '#shaft'


def model(name, textures, elements):
    particle = next(iter(textures.values()))
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': particle, **textures}, 'elements': elements})


def variant(model_name, **rotation):
    return {'model': f'trtr:block/{model_name}', **rotation}


def axis_block(name, models=None):
    """Blockstate for a block with a three-way axis; the base model runs along Y.
    models: extra-property suffix -> model name (default: the block's own model for every state)."""
    states = {}
    for suffix, model_name in (models or {'': name}).items():
        for axis, rotation in AXIS_ROTATION.items():
            key = f'axis={axis}' + (',' + suffix if suffix else '')
            states[key] = variant(model_name, **rotation)
    write(f'assets/trtr/blockstates/{name}.json', {'variants': states})
    block_item_model(name, next(iter((models or {'': name}).values())))


def facing_block(name):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'facing={facing}': variant(name, **({'y': rotation} if rotation else {}))
        for facing, rotation in FACING_ROTATION.items()}})
    block_item_model(name)


def wheel_block(name, elements_textures):
    """Horizontal-axis wheel; the base model has its axle along Z."""
    textures, elements = elements_textures
    model(name, textures, elements)
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        'axis=z': variant(name), 'axis=x': variant(name, y=90)}})
    block_item_model(name)


def disc(start, end, face, rim):
    """A box whose north and south faces show the wheel face and whose other faces show the rim."""
    faces = {side: {'texture': face if side in ('north', 'south') else rim} for side in FACES}
    return {'from': start, 'to': end, 'faces': faces}


def simple(name, parent, textures):
    write(f'assets/trtr/models/block/{name}.json', {'parent': parent, 'textures': textures})


# ---- hand-crafting recipes (the bench itself and the parts a bench cannot make)
shaped('woodworking_bench', ['PP', 'LL'], {'P': '#minecraft:planks', 'L': '#minecraft:logs'})
shaped('iron_shaft', ['I', 'I'], {'I': 'minecraft:iron_ingot'}, count=2)
shaped('barrel_hoop', ['NN', 'NN'], {'N': 'minecraft:iron_nugget'})
shapeless('drive_belt', ['minecraft:leather', 'minecraft:leather', 'rope'])
for recipe, ingredient in {'woodworking_bench': 'minecraft:oak_planks', 'iron_shaft': 'minecraft:iron_ingot',
                           'barrel_hoop': 'minecraft:iron_nugget', 'drive_belt': 'minecraft:leather'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['wooden_gear', 'wheel_spoke', 'wheel_paddle', 'barrel_stave', 'barrel_hoop', 'drive_belt']:
    item_model(name)

# ---- transmission
WOOD = {'shaft': 'trtr:block/wooden_shaft'}
model('wooden_shaft', WOOD, [box([6, 0, 6], [10, 16, 10], SHAFT)])
axis_block('wooden_shaft')
model('iron_shaft', {'shaft': 'trtr:block/iron_shaft'}, [box([6, 0, 6], [10, 16, 10], SHAFT)])
axis_block('iron_shaft')
model('camshaft', {**WOOD, 'cam': 'trtr:block/camshaft_cam'}, [
    box([6, 0, 6], [10, 16, 10], SHAFT), box([4, 2, 6], [12, 5, 10], '#cam'), box([6, 6, 4], [10, 9, 12], '#cam'),
    box([4, 11, 6], [12, 14, 10], '#cam')])
axis_block('camshaft')
model('flywheel', {**WOOD, 'wheel': 'trtr:block/flywheel'}, [
    box([6, 0, 6], [10, 16, 10], SHAFT), box([1, 5, 1], [15, 11, 15], '#wheel')])
axis_block('flywheel')
CLUTCH = {**WOOD, 'collar': 'trtr:block/clutch'}
model('clutch', CLUTCH, [box([6, 0, 6], [10, 16, 10], SHAFT), box([4, 4, 4], [12, 8, 12], '#collar'),
                         box([4, 8, 4], [12, 12, 12], '#collar')])
model('clutch_open', CLUTCH, [box([6, 0, 6], [10, 6, 10], SHAFT), box([6, 10, 6], [10, 16, 10], SHAFT),
                              box([4, 2, 4], [12, 6, 12], '#collar'), box([4, 10, 4], [12, 14, 12], '#collar')])
axis_block('clutch', {'powered=false': 'clutch', 'powered=true': 'clutch_open'})
PULLEY = {**WOOD, 'wheel': 'trtr:block/pulley'}
model('pulley', PULLEY, [box([6, 0, 6], [10, 16, 10], SHAFT), box([2, 5, 2], [14, 11, 14], '#wheel')])
model('pulley_released', PULLEY, [box([6, 0, 6], [10, 16, 10], SHAFT), box([2, 5, 2], [14, 11, 14], '#wheel'),
                                  box([14, 7, 7], [16, 9, 9], SHAFT), box([14, 9, 7], [16, 16, 9], SHAFT)])
axis_block('pulley', {'engaged=true': 'pulley', 'engaged=false': 'pulley_released'})
simple('gearbox', 'minecraft:block/cube_column', {'end': 'trtr:block/gearbox_end', 'side': 'trtr:block/gearbox_side'})
write('assets/trtr/blockstates/gearbox.json', {'variants': {'': variant('gearbox')}})
block_item_model('gearbox')

# ---- sources
model('hand_crank', {'base': 'trtr:block/hand_crank', **WOOD}, [
    box([2, 0, 2], [14, 10, 14], '#base', cull=['down']), box([7, 10, 7], [9, 14, 9], SHAFT),
    box([7, 12, 1], [9, 14, 7], SHAFT), box([7, 12, 0], [9, 16, 2], SHAFT)])
facing_block('hand_crank')
model('animal_whim', {'post': 'trtr:block/animal_whim', **WOOD}, [
    box([4, 0, 4], [12, 14, 12], '#post', cull=['down']), box([0, 9, 7], [16, 11, 9], SHAFT),
    box([7, 9, 0], [9, 11, 16], SHAFT)])
facing_block('animal_whim')
for wheel in ['undershot_wheel', 'overshot_wheel']:
    face, rim = f'trtr:block/{wheel}_face', f'trtr:block/{wheel}_rim'
    wheel_block(wheel, ({'face': face, 'rim': rim, **WOOD}, [
        disc([0, 0, 4], [16, 16, 12], '#face', '#rim'), box([6, 6, 0], [10, 10, 16], SHAFT)]))
wheel_block('windmill', ({'face': 'trtr:block/windmill_sail', 'rim': 'trtr:block/windmill_frame', **WOOD}, [
    disc([0, 0, 7], [16, 16, 9], '#face', '#rim'), box([6, 6, 0], [10, 10, 16], SHAFT)]))

# ---- loads
model('powered_bellows', {'board': 'trtr:block/bellows_board', 'bag': 'trtr:block/bellows_bag',
                          'nozzle': 'trtr:block/bellows_nozzle', **WOOD}, [
    box([1, 0, 3], [15, 2, 15], '#board', cull=['down']), box([2, 2, 4], [14, 8, 14], '#bag'),
    box([1, 8, 3], [15, 10, 15], '#board'), box([6, 1, 0], [10, 5, 3], '#nozzle'),
    box([7, 10, 4], [9, 12, 16], SHAFT)])
facing_block('powered_bellows')
model('trip_hammer', {'head': 'trtr:block/trip_hammer_head', **WOOD}, [
    box([5, 10, 5], [11, 16, 11], '#head'), box([7, 12, 0], [9, 14, 16], SHAFT), box([0, 12, 7], [16, 14, 9], SHAFT)])
facing_block('trip_hammer')
simple('stamp_mill', 'minecraft:block/orientable', {'top': 'trtr:block/stamp_mill_top', 'side': 'trtr:block/stamp_mill_side',
                                                    'front': 'trtr:block/stamp_mill_front'})
facing_block('stamp_mill')
model('millstone', {'stone': 'trtr:block/millstone_side', 'top': 'trtr:block/millstone_top'}, [
    box([1, 0, 1], [15, 7, 15], '#stone', cull=['down']),
    {'from': [2, 8, 2], 'to': [14, 15, 14], 'faces': {
        side: {'texture': '#top' if side in ('up', 'down') else '#stone'} for side in FACES}}])
facing_block('millstone')
model('saw', {'table': 'trtr:block/saw_table', 'blade': 'trtr:block/saw_blade'}, [
    box([0, 0, 0], [16, 12, 16], '#table', cull=['down']), box([7.5, 12, 2], [8.5, 16, 14], '#blade')])
facing_block('saw')
for machine in ['chain_pump', 'winch']:
    simple(machine, 'minecraft:block/orientable', {'top': f'trtr:block/{machine}_top', 'side': f'trtr:block/{machine}_side',
                                                   'front': f'trtr:block/{machine}_front'})
    facing_block(machine)

# ---- woodworking
simple('woodworking_bench', 'minecraft:block/cube_bottom_top', {
    'top': 'trtr:block/woodworking_bench_top', 'side': 'trtr:block/woodworking_bench_side',
    'bottom': 'minecraft:block/oak_planks'})
simple('barrel', 'minecraft:block/cube_column', {'end': 'trtr:block/barrel_end', 'side': 'trtr:block/barrel_side'})
for name in ['woodworking_bench', 'barrel']:
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': variant(name)}})
    block_item_model(name)

# ---- loot and tags
WOODEN = ['wooden_shaft', 'gearbox', 'camshaft', 'clutch', 'pulley', 'flywheel', 'hand_crank', 'animal_whim',
          'undershot_wheel', 'overshot_wheel', 'windmill', 'powered_bellows', 'trip_hammer', 'stamp_mill', 'saw',
          'chain_pump', 'winch', 'woodworking_bench', 'barrel']
STONY = ['iron_shaft', 'millstone']
for name in WOODEN + STONY:
    drops_self(name)
tag('block', 'mineable/axe', [f'trtr:{name}' for name in WOODEN], 'minecraft')
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in STONY], 'minecraft')

# ---- translations
t = {
 'item.trtr.wooden_gear': ('木齿轮', 'Wooden Gear'), 'item.trtr.wheel_spoke': ('轮辐', 'Wheel Spoke'),
 'item.trtr.wheel_paddle': ('轮叶', 'Wheel Paddle'), 'item.trtr.barrel_stave': ('桶板', 'Barrel Stave'),
 'item.trtr.barrel_hoop': ('铁箍', 'Barrel Hoop'), 'item.trtr.drive_belt': ('传动皮带', 'Drive Belt'),
 'block.trtr.wooden_shaft': ('木轴', 'Wooden Shaft'), 'block.trtr.iron_shaft': ('铁轴', 'Iron Shaft'),
 'block.trtr.gearbox': ('齿轮箱', 'Gearbox'), 'block.trtr.camshaft': ('凸轮轴', 'Camshaft'),
 'block.trtr.clutch': ('离合器', 'Clutch'), 'block.trtr.pulley': ('皮带轮', 'Pulley'),
 'block.trtr.flywheel': ('飞轮', 'Flywheel'), 'block.trtr.hand_crank': ('人力曲柄', 'Hand Crank'),
 'block.trtr.animal_whim': ('畜力绞盘', 'Animal Whim'), 'block.trtr.undershot_wheel': ('下击水轮', 'Undershot Water Wheel'),
 'block.trtr.overshot_wheel': ('上击水轮', 'Overshot Water Wheel'), 'block.trtr.windmill': ('风车', 'Windmill'),
 'block.trtr.powered_bellows': ('水力风箱', 'Powered Bellows'), 'block.trtr.trip_hammer': ('水力锻锤', 'Trip Hammer'),
 'block.trtr.stamp_mill': ('捣矿机', 'Stamp Mill'), 'block.trtr.millstone': ('磨盘', 'Millstone'),
 'block.trtr.saw': ('水力锯', 'Sawmill'), 'block.trtr.chain_pump': ('链泵', 'Chain Pump'),
 'block.trtr.winch': ('提升机', 'Winch'), 'block.trtr.woodworking_bench': ('木工台', 'Woodworking Bench'),
 'block.trtr.barrel': ('大木桶', 'Large Barrel'),
 'message.trtr.network_status': ('供给 %s W · 需求 %s W · 转速 %s%% · %s 个部件',
                                 'Supply %s W · demand %s W · speed %s%% · %s parts'),
 'message.trtr.network_too_large': ('这个传动网络已经有 %s 个部件，接不上了', 'This drive train already has %s parts; it cannot take more'),
 'message.trtr.source_status': ('出力 %s W · %s', 'Output %s W · %s'),
 'message.trtr.flywheel_status': ('储能 %s / %s kJ · %s', 'Stored %s / %s kJ · %s'),
 'message.trtr.whim_fodder': ('草料还够 %s 分钟', 'Fodder for %s more minutes'),
 'message.trtr.whim_no_animal': ('附近没有拴着的牛或马（草料 %s 分钟）', 'No leashed ox or horse nearby (fodder: %s minutes)'),
 'message.trtr.belt_hung': ('皮带挂上了', 'Belt hung'),
 'message.trtr.belt_already': ('这只皮带轮已经挂着皮带', 'This pulley already carries a belt'),
 'message.trtr.belt_no_pulley': ('%s 格内没有同向的空皮带轮', 'No free pulley with the same axis within %s blocks'),
 'message.trtr.belt_engaged': ('皮带张紧', 'Belt tightened'),
 'message.trtr.belt_released': ('皮带松开', 'Belt slackened'),
 'message.trtr.powered_bellows_no_furnace': ('风嘴前面没有炉子', 'There is no furnace in front of the nozzle'),
 'message.trtr.processor_full': ('放不下了', 'It is full'),
 'message.trtr.pump_no_water': ('正下方没有水面', 'No water straight below'),
 'message.trtr.pump_status': ('扬程 %s 格，需 %s W · %s', 'Head %s blocks, needs %s W · %s'),
 'message.trtr.winch_no_container': ('正下方的井底没有容器', 'No container at the bottom of the shaft below'),
 'message.trtr.winch_status': ('井深 %s 格，需 %s W · %s', 'Depth %s blocks, needs %s W · %s'),
 'message.trtr.woodworking_pattern': ('样板：%s ← %s', 'Pattern: %s ← %s'),
 'message.trtr.woodworking_item': ('%s ×%s', '%s ×%s'),
 'message.trtr.woodworking_separator': ('、', ', '),
 'message.trtr.woodworking_missing': ('材料不够。%s', 'Not enough material. %s'),
 'tooltip.trtr.wooden_shaft': ('直线传动，每格损耗 1%', 'Carries power in a straight line; loses 1% per block'),
 'tooltip.trtr.iron_shaft': ('直线传动，每格损耗 0.3%', 'Carries power in a straight line; loses 0.3% per block'),
 'tooltip.trtr.gearbox': ('六面相接，转向和分流；每个损耗 3%', 'Connects on all six sides to turn and split power; loses 3%'),
 'tooltip.trtr.camshaft': ('把转动变成往复：风箱、锻锤、捣矿机接在它的侧面',
                           'Turns rotation into strokes: bellows, hammers and stamps attach to its sides'),
 'tooltip.trtr.clutch': ('串在轴上；接到红石信号时断开', 'Sits in a shaft line; disengages on a redstone signal'),
 'tooltip.trtr.pulley': ('用传动皮带连到 8 格内的另一只皮带轮；空手右键扳拉杆',
                         'Link to another pulley within 8 blocks with a drive belt; empty hand works the lever'),
 'tooltip.trtr.drive_belt': ('对着皮带轮右键挂上；每条损耗 5%', 'Use on a pulley to hang it; loses 5%'),
 'tooltip.trtr.flywheel': ('储能 20 kJ，吸收负载波动', 'Stores 20 kJ and evens out load swings'),
 'tooltip.trtr.hand_crank': ('75 W：按住右键摇，消耗饥饿', '75 W: hold use to crank; costs hunger'),
 'tooltip.trtr.animal_whim': ('400 W：附近拴一头牛或马，并喂小麦或干草块',
                              '400 W: leash an ox or horse nearby and feed it wheat or hay bales'),
 'tooltip.trtr.undershot_wheel': ('400 W：轮底浸在流水里', '400 W: set its foot in flowing water'),
 'tooltip.trtr.overshot_wheel': ('每格落差 400 W：可上下叠 4 格，顶上引水；功率随上游水源数（至多 8）',
                                 '400 W per block of head: stack up to 4, feed water on top; scales with upstream sources (max 8)'),
 'tooltip.trtr.windmill': ('0～1200 W：要开阔、要高，风雨天更有力', '0-1200 W: wants open ground and height; stronger in rain and storms'),
 'tooltip.trtr.powered_bellows': ('150 W：接在凸轮轴侧面，风嘴对着炉子，等于连续手拉',
                                  '150 W: beside a camshaft, nozzle against a furnace; as good as pumping without pause'),
 'tooltip.trtr.trip_hammer': ('300 W：接在凸轮轴侧面，每秒一锤；把矿块放在锤下敲碎',
                              '300 W: beside a camshaft, one blow a second; lay ore under the head to crush it'),
 'tooltip.trtr.stamp_mill': ('400 W：接在凸轮轴侧面，4 秒碎一块矿', '400 W: beside a camshaft; crushes one ore chunk every 4 seconds'),
 'tooltip.trtr.millstone': ('300 W：4 秒磨一份', '300 W: grinds one portion every 4 seconds'),
 'tooltip.trtr.saw': ('300 W：6 秒锯一根原木，出 6 块板', '300 W: saws a log into 6 planks every 6 seconds'),
 'tooltip.trtr.chain_pump': ('每 8 格扬程 200 W：把正下方的水提到出水口', '200 W per 8 blocks of head: lifts the water below to its spout'),
 'tooltip.trtr.winch': ('每 10 格 300 W：把井底容器里的东西提上来，2 秒一件',
                        '300 W per 10 blocks: hoists items out of a container at the shaft bottom, one every 2 seconds'),
 'tooltip.trtr.woodworking_bench': ('空手右键翻样板，拿着材料右键制作', 'Empty hand flips the pattern; use with materials in hand to make it'),
 'tooltip.trtr.barrel': ('桶板加铁箍，容量 8000 mB', 'Staves and hoops; holds 8000 mB'),
}
lang(t)
print('M3c power data generated.')

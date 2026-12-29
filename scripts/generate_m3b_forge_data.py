"""M3b/M3c forge module (docs/013 锻打、熟铁工具、渗碳、淬火与回火): recipes, models, loot, tags, translations.

Textures are not painted here; every texture path these models reference is listed in
scripts/texture_requests/forge.md.
"""
from trtr_gen import (FACING_ROTATION, FACES, block_item_model, drops_self, item_model, lang, shaped, shapeless, tag,
                      unlock, write)

KINDS = ['pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'saw', 'file', 'chisel', 'hammer']


def tool_id(kind):
    return 'forging_hammer' if kind == 'hammer' else f'iron_{kind}'


# ---- recipes (all fit the 2x2 inventory grid)
shaped('forge_hearth', ['BC', 'BB'], {'B': 'minecraft:brick', 'C': 'minecraft:charcoal'})
shaped('stone_anvil', ['GG'], {'G': 'minecraft:granite'})
shaped('stone_anvil_from_basalt', ['GG'], {'G': 'minecraft:basalt'}, output='stone_anvil')
shaped('wooden_tongs', ['K ', 'RK'], {'K': 'minecraft:stick', 'R': 'rope'})
shaped('iron_tongs', ['B ', 'NB'], {'B': 'wrought_iron_bar', 'N': 'iron_nails'})
shaped('punch', ['B', 'K'], {'B': 'wrought_iron_bar', 'K': 'minecraft:stick'})
shaped('carburising_box', ['BB', 'BT'], {'B': 'minecraft:brick', 'T': 'tempered_clay'})
shapeless('quench_oil', ['crucible'] + ['minecraft:porkchop'] * 3)
write('data/trtr/recipe/carburising_pack.json', {'type': 'trtr:carburising_pack', 'category': 'misc'})
for kind in KINDS:
    shaped(tool_id(kind), ['H ', 'RK'], {'H': f'iron_{kind}_head', 'R': 'rope', 'K': 'minecraft:stick'},
           kind='trtr:iron_tool_assembly')
    unlock(tool_id(kind), f'iron_{kind}_head')
for recipe, ingredient in {'forge_hearth': 'minecraft:brick', 'stone_anvil': 'minecraft:granite',
                           'stone_anvil_from_basalt': 'minecraft:basalt', 'wooden_tongs': 'rope',
                           'iron_tongs': 'iron_nails', 'punch': 'wrought_iron_bar',
                           'carburising_box': 'wrought_iron_bar', 'carburising_pack': 'carburising_box',
                           'quench_oil': 'crucible'}.items():
    unlock(recipe, ingredient)

# ---- item models
for name in ['iron_bloom', 'wrought_iron_bar', 'iron_plate', 'iron_pipe', 'iron_nails', 'iron_chain', 'iron_scrap',
             'carburising_box']:
    item_model(name)
for name in ['wooden_tongs', 'iron_tongs', 'punch']:
    item_model(name, parent='minecraft:item/handheld')
for kind in KINDS:
    item_model(f'iron_{kind}_head')
    item_model(tool_id(kind), parent='minecraft:item/handheld')


# ---- block models and states
def element(start, end, textures, cull=None):
    """textures: face -> texture variable; missing faces use textures['*']."""
    faces = {face: {'texture': textures.get(face, textures.get('*'))} for face in FACES}
    for face in cull or []:
        faces[face]['cullface'] = face
    return {'from': start, 'to': end, 'faces': faces}


def facing_states(name, variants):
    """variants: state suffix (may be empty) -> model name. The base model faces north."""
    states = {}
    for suffix, model in variants.items():
        for facing, rotation in FACING_ROTATION.items():
            variant = {'model': f'trtr:block/{model}'}
            if rotation:
                variant['y'] = rotation
            states[f'facing={facing}' + (f',{suffix}' if suffix else '')] = variant
    write(f'assets/trtr/blockstates/{name}.json', {'variants': states})


for lit in [False, True]:
    suffix = '_lit' if lit else ''
    write(f'assets/trtr/models/block/forge_hearth{suffix}.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'trtr:block/forge_hearth_side', 'side': 'trtr:block/forge_hearth_side',
                     'front': 'trtr:block/forge_hearth_front', 'top': f'trtr:block/forge_hearth_top{suffix}'},
        'elements': [element([0, 0, 0], [16, 12, 16], {'*': '#side', 'north': '#front', 'up': '#top'}, cull=['down'])]})
facing_states('forge_hearth', {'lit=false': 'forge_hearth', 'lit=true': 'forge_hearth_lit'})
block_item_model('forge_hearth')

# The workpiece lying on an anvil: one small glowing bar, shown while the anvil is occupied.
WORKPIECE = {'*': '#piece'}
for occupied in [False, True]:
    suffix = '_occupied' if occupied else ''
    stone = [element([1, 0, 1], [15, 12, 15], {'*': '#side', 'up': '#top', 'down': '#top'}, cull=['down'])]
    iron = [element([2, 0, 2], [14, 4, 14], {'*': '#iron'}, cull=['down']), element([4, 4, 5], [12, 10, 11], {'*': '#iron'}),
            element([0, 10, 3], [16, 16, 13], {'*': '#iron', 'up': '#face'})]
    if occupied:
        stone.append(element([4, 12, 7], [12, 13, 9], WORKPIECE))
        iron.append(element([4, 16, 7], [12, 17, 9], WORKPIECE))
    write(f'assets/trtr/models/block/stone_anvil{suffix}.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'trtr:block/stone_anvil_side', 'side': 'trtr:block/stone_anvil_side',
                     'top': 'trtr:block/stone_anvil_top', 'piece': 'trtr:block/workpiece'},
        'elements': stone})
    write(f'assets/trtr/models/block/iron_anvil{suffix}.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'trtr:block/iron_anvil', 'iron': 'trtr:block/iron_anvil',
                     'face': 'trtr:block/iron_anvil_top', 'piece': 'trtr:block/workpiece'},
        'elements': iron})
for name in ['stone_anvil', 'iron_anvil']:
    facing_states(name, {'occupied=false': name, 'occupied=true': f'{name}_occupied'})
    block_item_model(name)

write('assets/trtr/models/block/quench_oil.json', {
    'parent': 'minecraft:block/block',
    'textures': {'particle': 'trtr:block/quench_oil_side', 'side': 'trtr:block/quench_oil_side',
                 'top': 'trtr:block/quench_oil_top', 'bottom': 'trtr:block/quench_oil_bottom'},
    'elements': [element([2, 0, 2], [14, 12, 14], {'*': '#side', 'up': '#top', 'down': '#bottom'}, cull=['down'])]})
write('assets/trtr/blockstates/quench_oil.json', {'variants': {'': {'model': 'trtr:block/quench_oil'}}})
block_item_model('quench_oil')

# ---- loot
for name in ['forge_hearth', 'stone_anvil', 'iron_anvil', 'quench_oil']:
    drops_self(name)

# ---- tags
tag('block', 'mineable/pickaxe', ['trtr:forge_hearth', 'trtr:stone_anvil', 'trtr:iron_anvil', 'trtr:quench_oil'], 'minecraft')
tag('item', 'pickaxes', ['trtr:iron_pickaxe'], 'minecraft')
tag('item', 'axes', ['trtr:iron_axe'], 'minecraft')
tag('item', 'shovels', ['trtr:iron_shovel'], 'minecraft')
tag('item', 'hoes', ['trtr:iron_hoe'], 'minecraft')
tag('item', 'swords', ['trtr:iron_knife'], 'minecraft')

# ---- translations
KIND_NAMES = {'pickaxe': ('镐', 'Pickaxe'), 'axe': ('斧', 'Axe'), 'shovel': ('锹', 'Shovel'), 'hoe': ('锄', 'Hoe'),
              'knife': ('刀', 'Knife'), 'saw': ('锯', 'Saw'), 'file': ('锉', 'File'), 'chisel': ('凿', 'Chisel'),
              'hammer': ('锤', 'Hammer')}
t = {
 'item.trtr.iron_bloom': ('铁坯', 'Iron Bloom'),
 'item.trtr.wrought_iron_bar': ('熟铁条', 'Wrought Iron Bar'),
 'item.trtr.wrought_iron_bar.steel': ('钢条', 'Steel Bar'),
 'item.trtr.wrought_iron_bar.blister': ('泡钢条', 'Blister Steel Bar'),
 'item.trtr.iron_plate': ('铁板', 'Iron Plate'), 'item.trtr.iron_plate.steel': ('钢板', 'Steel Plate'),
 'item.trtr.iron_pipe': ('铁管', 'Iron Pipe'), 'item.trtr.iron_pipe.steel': ('钢管', 'Steel Pipe'),
 'item.trtr.iron_nails': ('铁钉', 'Iron Nails'), 'item.trtr.iron_nails.steel': ('钢钉', 'Steel Nails'),
 'item.trtr.iron_chain': ('铁链环', 'Iron Chain Links'), 'item.trtr.iron_chain.steel': ('钢链环', 'Steel Chain Links'),
 'item.trtr.iron_scrap': ('碎铁', 'Iron Scrap'),
 'item.trtr.wooden_tongs': ('湿木钳', 'Green-Wood Tongs'), 'item.trtr.iron_tongs': ('铁火钳', 'Iron Tongs'),
 'item.trtr.punch': ('冲子', 'Punch'), 'item.trtr.carburising_box': ('渗碳盒', 'Carburising Box'),
 'item.trtr.forging_hammer': ('锻锤', 'Forging Hammer'), 'item.trtr.forging_hammer.steel': ('钢锻锤', 'Steel Forging Hammer'),
 'block.trtr.forge_hearth': ('锻炉', 'Forge Hearth'), 'block.trtr.stone_anvil': ('石砧', 'Stone Anvil'),
 'block.trtr.iron_anvil': ('铁砧', 'Iron Anvil'), 'block.trtr.quench_oil': ('淬火油罐', 'Quenching Oil Pot'),
 'substance.trtr.fayalite': ('铁橄榄石渣', 'Fayalite slag'),

 'temper.trtr.none': ('未回火', 'untempered'), 'temper.trtr.pale_yellow': ('淡黄', 'pale straw'),
 'temper.trtr.brown': ('棕黄', 'brown'), 'temper.trtr.purple': ('紫', 'purple'), 'temper.trtr.blue': ('蓝', 'blue'),
 'temper.trtr.grey': ('灰', 'grey'),
 'quench.trtr.air': ('空冷', 'air'), 'quench.trtr.oil': ('油淬', 'oil'), 'quench.trtr.water': ('水淬', 'water'),
 'quench.trtr.brine': ('盐水淬', 'brine'),

 'message.trtr.forge.burnt_hands': ('烫手！热件要用火钳夹', 'It burns! Hold hot iron with tongs'),
 'message.trtr.forge.too_hot': ('还烫着，用火钳', 'Still hot: use tongs'),
 'message.trtr.forge.quench_water': ('嗤——水淬硬了', 'Hiss. Hardened in water'),
 'message.trtr.forge.quench_brine': ('嗤——盐水淬硬了', 'Hiss. Hardened in brine'),
 'message.trtr.forge.quench_oil': ('油面腾起烟，淬硬了', 'The oil smokes. Hardened'),
 'message.trtr.forge.quench_cracked': ('啪的一声，淬裂了', 'A sharp crack: it split in the quench'),
 'message.trtr.forge.quench_too_cold': ('没烧到樱红，只是凉了', 'Not cherry red yet: it only cooled'),
 'message.trtr.forge.carburised': ('敲开泥封，取出工件', 'You break the seal and take the piece out'),
 'message.trtr.forge.carburised_cracked': ('渗过头，表面成了生铁，裂了', 'Left too long: the skin turned to cast iron and cracked'),
 'message.trtr.forge.needs_charcoal': ('锻炉烧木炭，先加木炭', 'The hearth burns charcoal: add some first'),
 'message.trtr.forge.fuel_full': ('木炭已经装满', 'The hearth is full of charcoal'),
 'message.trtr.forge.hearth_full': ('炉里放不下了', 'No room left in the fire'),
 'message.trtr.forge.hearth_empty': ('炉里没有工件', 'nothing in the fire'),
 'message.trtr.forge.tongs_burnt': ('木钳烧断了', 'The wooden tongs burnt through'),
 'message.trtr.forge.piece_glow': ('%s（%s）', '%s (%s)'),
 'message.trtr.forge.hearth_status': ('火色：%s · 木炭 %s · %s', 'Fire: %s · Charcoal %s · %s'),
 'message.trtr.forge.anvil_empty': ('砧上没有工件', 'Nothing on the anvil'),
 'message.trtr.forge.anvil_occupied': ('砧上已经有工件了', 'The anvil is occupied'),
 'message.trtr.forge.one_at_a_time': ('一次只能打一件，先把多的夹走', 'One piece at a time: take the others off first'),
 'message.trtr.forge.anvil_cracked': ('石砧裂开了', 'The stone anvil split'),
 'message.trtr.forge.struck': ('%s · %s', '%s · %s'),
 'message.trtr.forge.piece_state': ('%s：长 %s 截面 %s 弯 %s 孔 %s · 渣 %s%% · %s',
                                    '%s: length %s section %s bend %s holes %s · slag %s%% · %s'),
 'message.trtr.forge.draw': ('拔长', 'Drawn out'), 'message.trtr.forge.upset': ('镦粗', 'Upset'),
 'message.trtr.forge.bend': ('弯折', 'Bent'), 'message.trtr.forge.punch': ('冲孔', 'Punched'),
 'message.trtr.forge.folded': ('折叠锻合', 'Folded and welded'),
 'message.trtr.forge.welded': ('锻合成一块', 'Welded into one'),
 'message.trtr.forge.slag_expelled': ('火星四溅，渣挤出来了', 'Sparks fly: slag squeezed out'),
 'message.trtr.forge.no_change': ('没有变化，要挤渣得烧到黄白', 'No change: bring it to a yellow-white heat to work the slag out'),
 'message.trtr.forge.bloom_to_bars': ('渣打净了，切成熟铁条', 'The slag is worked out: cut into bars'),
 'message.trtr.forge.hardened': ('太冷，只是打硬了', 'Too cold: it only work-hardened'),
 'message.trtr.forge.cracked': ('冷锤过了头，裂了', 'Hammered cold once too often: it cracked'),
 'message.trtr.forge.crumbled': ('烧过了头，一锤就散', 'Burnt: it crumbled under the hammer'),
 'message.trtr.forge.hot_short': ('热脆！含硫的铁一锤就裂', 'Hot-short! Sulphurous iron cracks under the hammer'),
 'message.trtr.forge.pile_needs_weld_heat': ('这一摞还没锻合，要烧到黄白再锤', 'The pile is not welded: bring it to a yellow-white heat first'),
 'message.trtr.forge.nothing_to_finish': ('没什么可定形的', 'Nothing to finish'),
 'message.trtr.forge.no_shape': ('这个形状做不成什么', 'This shape matches nothing'),
 'message.trtr.forge.too_cold_to_finish': ('太冷，定不了形', 'Too cold to finish'),
 'message.trtr.forge.finish_needs_weld_heat': ('这一件要在黄白热下锻合收尾', 'This one must be closed at welding heat'),
 'message.trtr.forge.finished': ('成形', 'Finished'),
 'message.trtr.forge.cold_short': ('冷脆！含磷的铁在严寒里断了', 'Cold-short! Phosphoric iron snapped in the frost'),

 'tooltip.trtr.forge.iron_bloom': ('铁和渣的混合物。烧到黄白，在砧上锤打挤渣，渣少于 2% 即成熟铁条',
                                   'Iron and slag. Bring to a yellow-white heat and hammer on an anvil until under 2% slag'),
 'tooltip.trtr.forge.wrought_iron_bar': ('锻打的坯料。砧上再放一条是码摞，黄白热下一锤锻合',
                                         'Forging stock. Lay another bar on it to pile them; one blow at welding heat joins them'),
 'tooltip.trtr.forge.iron_plate': ('可在砧上弯两次、黄白热下定形成管', 'Bend twice on the anvil and finish at welding heat for a pipe'),
 'tooltip.trtr.forge.iron_scrap': ('裂了或烧坏的铁，留着回炉', 'Cracked or burnt iron; keep it for the furnace'),
 'tooltip.trtr.forge.tool_head': ('配上绳和木棍组装；可渗碳、淬火、回火，冷锤可硬化',
                                  'Assemble with cord and a stick; may be carburised, quenched, tempered, or hammered cold to harden'),
 'tooltip.trtr.forge.tongs': ('对锻炉、砧右键取放热件；对水、水锅、油罐右键淬火；蹲下右键收起凉了的工件',
                              'Use on hearth or anvil to move hot iron; on water, a cauldron or an oil pot to quench; sneak-use to pocket a cooled piece'),
 'tooltip.trtr.forge.forge_hearth': ('木炭作燃料，火把点火，风箱对着它鼓风。不鼓风够锻造，鼓风够焊合，连压猛吹会把铁烧坏',
                                     'Charcoal fuel, light with a torch, aim a bellows at it. Plain fire forges, blast welds, hard pumping burns the iron'),
 'tooltip.trtr.forge.stone_anvil': ('拿锤右键：砧面中部拔长，砧面边角弯折，侧面镦粗，另一手拿冲子冲孔，蹲下定形。每 50 锤可能开裂',
                                    'Hammer it: centre of the face draws, edge of the face bends, a side upsets, a punch in the other hand punches, sneaking finishes. May split every 50 blows'),
 'tooltip.trtr.forge.iron_anvil': ('拿锤右键：砧面中部拔长，砧面边角弯折，侧面镦粗，另一手拿冲子冲孔，蹲下定形',
                                   'Hammer it: centre of the face draws, edge of the face bends, a side upsets, a punch in the other hand punches, sneaking finishes'),
 'tooltip.trtr.forge.quench_oil': ('一罐动物脂。油淬硬度稍低，但不会淬裂', 'A pot of tallow. Oil hardens a little less but never cracks the piece'),
 'tooltip.trtr.forge.forging_hammer': ('对砧上的热件右键锤击；落点决定锤法', 'Use on a hot piece on the anvil; where you hit picks the blow'),
 'tooltip.trtr.forge.punch': ('拿在另一只手，锤击即冲孔', 'Hold in the other hand: the hammer blow punches a hole'),
 'tooltip.trtr.forge.carburising_box': ('合成格里装入一件熟铁和木炭（加骨粉更快），进陶窑烧到橙黄保温；手持右键敲开',
                                        'Pack one iron piece with charcoal (bone meal speeds it) in the crafting grid, soak in an orange-yellow kiln; use to break it open'),
 'tooltip.trtr.forge.holding': ('夹着：%s', 'Holding: %s'),
 'tooltip.trtr.forge.soak.none': ('还没渗进去', 'Not carburised yet'),
 'tooltip.trtr.forge.soak.shallow': ('渗层浅：表面硬、芯部韧', 'Shallow case: hard skin, tough core'),
 'tooltip.trtr.forge.soak.medium': ('渗层中：工具钢', 'Medium case: tool steel'),
 'tooltip.trtr.forge.soak.through': ('渗透了：泡钢', 'Carburised through: blister steel'),
 'tooltip.trtr.forge.glow': ('火色：%s（%s）', 'Glowing %s (%s)'),
 'tooltip.trtr.forge.zone.cold': ('过冷，锤了只会硬化', 'too cold to forge'),
 'tooltip.trtr.forge.zone.forge': ('锻造温度', 'forging heat'),
 'tooltip.trtr.forge.zone.weld': ('焊合温度', 'welding heat'),
 'tooltip.trtr.forge.zone.burning': ('过烧！', 'burning!'),
 'tooltip.trtr.forge.hot': ('烫手', 'Too hot to touch'),
 'tooltip.trtr.forge.quenched': ('%s，回火色：%s', 'Quenched in %s, temper colour: %s'),
 'tooltip.trtr.forge.blister': ('含碳不匀，折叠锻打几次才均匀', 'Uneven carbon: fold and weld it a few times'),
 'tooltip.trtr.forge.pile': ('%s 条码成一摞，尚未锻合', '%s bars piled, not yet welded'),
 'tooltip.trtr.forge.billet': ('%s 条锻合的坯', 'Billet of %s bars'),
 'tooltip.trtr.forge.state': ('长 %s 截面 %s 弯 %s 孔 %s', 'Length %s, section %s, bend %s, holes %s'),
 'tooltip.trtr.forge.numbers': ('碳 表 %s%% / 芯 %s%% · 渣 %s%% · 硬度 %s', 'Carbon skin %s%% / core %s%% · slag %s%% · hardness %s'),
 'tooltip.trtr.iron.fibrous': ('纤维状断口', 'Fibrous fracture'),
 'tooltip.trtr.iron.slaggy': ('纤维状断口，夹渣', 'Fibrous fracture with slag stringers'),
 'tooltip.trtr.iron.coarse': ('断口晶粒粗亮', 'Coarse, bright-grained fracture'),
 'tooltip.trtr.iron.glassy': ('断口细瓷状', 'Fracture fine as porcelain'),
 'tooltip.trtr.iron.steel': ('断口细密灰白', 'Fine grey fracture'),
}
for kind, (zh, en) in KIND_NAMES.items():
    t[f'item.trtr.iron_{kind}_head'] = (f'铁{zh}头', f'Iron {en} Head')
    t[f'item.trtr.iron_{kind}_head.steel'] = (f'钢{zh}头', f'Steel {en} Head')
    if kind != 'hammer':
        t[f'item.trtr.iron_{kind}'] = (f'铁{zh}', f'Iron {en}')
        t[f'item.trtr.iron_{kind}.steel'] = (f'钢{zh}', f'Steel {en}')
lang(t)
print('M3b forge data generated.')

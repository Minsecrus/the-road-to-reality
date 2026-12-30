"""M3b/M3c forge module (docs/013 锻打、熟铁工具、渗碳、淬火与回火): recipes, models, loot, tags, translations.

Textures are not painted here; every texture path these models reference is listed in
scripts/texture_requests/forge.md.
"""
from model_kit.fire import Model, Solid, facing_states, item_looks, masonry, plain_states
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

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
shapeless('quench_oil_from_tallow', ['crucible'] + ['tallow'] * 2, output='quench_oil')  # docs/020: tallow is the quenching oil
unlock('quench_oil_from_tallow', 'tallow')
write('data/trtr/recipe/sawing.json', {'type': 'trtr:sawing', 'category': 'misc'})
write('data/trtr/recipe/filing.json', {'type': 'trtr:filing', 'category': 'misc'})
# Forged chain links are chain: three sets of links make three lengths (the chain pump and the winch take it).
shapeless('chain_from_links', ['iron_chain'] * 3, output='minecraft:chain', count=3)
unlock('chain_from_links', 'iron_chain')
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

# ---- item models. Steel has sprites of its own; com.trtr.forge.ForgeClient reports trtr:steel as 0 iron, 0.5 blister, 1 steel.
for name in ['iron_bloom', 'iron_scrap', 'carburising_box']:
    item_model(name)
item_looks('wrought_iron_bar', 'steel', {0.5: 'blister_steel_bar', 1: 'steel_bar'})
for name in ['plate', 'pipe', 'nails', 'chain']:
    item_looks(f'iron_{name}', 'steel', {0.5: f'steel_{name}'})
for name in ['wooden_tongs', 'iron_tongs']:  # trtr:holding: 0 empty, 0.5 a cold piece, 1 a glowing one
    item_looks(name, 'holding', {0.5: f'{name}_cold', 1: f'{name}_hot'}, parent='minecraft:item/handheld')
item_model('punch', parent='minecraft:item/handheld')
for kind in KINDS:
    item_looks(f'iron_{kind}_head', 'steel', {0.5: f'steel_{kind}_head'})
    item_looks(tool_id(kind), 'steel', {0.5: 'steel_' + tool_id(kind).removeprefix('iron_')}, parent='minecraft:item/handheld')


# ---- block models and states
def forge_hearth(lit):
    """A brick table with a sunken fire pot, an ash pit in front and a low fire back behind."""
    on = '_lit' if lit else ''
    looks = masonry('forge_hearth_front', 'forge_hearth_side', f'forge_hearth_top{on}', 'fire/hot_brick' if lit else 'fire/soot_brick')
    looks['coals'] = {'in_u': f'forge_hearth_top{on}', 'in': 'fire/embers' if lit else 'fire/coals', 'glow': lit}
    table = Solid(**looks).fill(0, 0, 0, 16, 12, 16, 'wall')
    table.mouth({(9, 12): (6, 9)}, 3, 'back', 'lining')
    table.well({(4, 11): (4, 11)}, 2, 'coals', 'lining', height=12)
    for x, z, w, d in [(5, 5, 3, 2), (9, 7, 2, 3), (6, 9, 2, 2)]:  # coals heaped over the rim
        table.fill(x, 9, z, x + w, 10 if z != 5 else 11, z + d, 'coals')
    model = Model('forge_hearth_side').add(table)
    model.box(0, 12, 13, 16, 16, 16, 'forge_hearth_side', hide='d', u='fire/soot_brick', n='fire/soot_brick')
    return model


for lit in [False, True]:
    forge_hearth(lit).write('forge_hearth' + ('_lit' if lit else ''))
facing_states('forge_hearth', {'lit=false': 'forge_hearth', 'lit=true': 'forge_hearth_lit'})
block_item_model('forge_hearth')


def stone_anvil():
    """A boulder dressed flat on top: wider at the foot, corners knocked off, a worn dish in the face."""
    look = {'*': 'stone_anvil_side', 'in': 'stone_anvil_side', 'in_u': 'stone_anvil_top', 'd': 'stone_anvil_side'}
    rock = Solid(rock=look).fill(1, 0, 1, 15, 12, 15, 'rock')
    for x, z, depth in [(1, 1, 7), (14, 1, 12), (1, 14, 12), (14, 14, 8)]:
        rock.carve(x, 12 - depth, z, x + 1, 12, z + 1)
    rock.carve(1, 9, 4, 2, 12, 9).carve(9, 10, 14, 14, 12, 15).carve(3, 8, 1, 6, 12, 2).carve(14, 7, 6, 15, 12, 10)
    rock.carve(5, 11, 5, 11, 12, 11).carve(6, 11, 4, 10, 12, 12)
    return Model('stone_anvil_side').add(rock)


def iron_anvil():
    """London pattern: spread foot, narrow waist, square heel with the hardy hole, and a tapering horn."""
    anvil, iron, face = Model('iron_anvil'), 'iron_anvil', 'iron_anvil_top'
    anvil.box(2, 0, 2, 14, 2, 14, iron).box(3, 2, 3, 13, 4, 13, iron, hide='d')
    anvil.box(5, 4, 5, 12, 9, 11, iron, hide='ud').box(4, 4, 4.5, 13, 5, 11.5, iron, hide='d').box(4, 9, 4.5, 14, 11, 11.5, iron, hide='u')
    anvil.box(5, 11, 3, 16, 16, 13, iron, u=(face, [2, 1, 16, 13]))
    anvil.box(4, 11, 4, 5, 15, 12, iron)  # the step before the horn
    for x0, x1, y0, y1, z0, z1 in [(2.5, 4, 11.5, 15, 4.75, 11.25), (1, 2.5, 12.25, 15, 5.75, 10.25), (0, 1, 13, 15, 6.75, 9.25)]:
        anvil.box(x0, y0, z0, x1, y1, z1, iron, u=(face, [x0, z0, x1, z1]))
    return anvil


for occupied in [False, True]:
    suffix = '_occupied' if occupied else ''
    for name, build, top in [('stone_anvil', stone_anvil, 11), ('iron_anvil', iron_anvil, 16)]:
        model = build()
        if occupied:  # a glowing bar lies across the face
            model.box(4.5, top, 7, 12.5, top + 1.25, 9, 'workpiece', hide='d', glow=True, u=('workpiece', [0, 0, 16, 2]),
                      n=('workpiece', [0, 4, 16, 5]), s=('workpiece', [0, 4, 16, 5]), e=('workpiece', [0, 0, 2, 1]), w=('workpiece', [0, 0, 2, 1]))
        model.write(f'{name}{suffix}')
        facing_states(name, {'occupied=false': name, 'occupied=true': f'{name}_occupied'})
        block_item_model(name)

pot = Model('quench_oil_side')
pot.box(3.5, 0, 3.5, 12.5, 1, 12.5, 'quench_oil_side')
pot.tube('y', 8, 8, 6, 1.5, 0.5, 11, 'quench_oil_side', inner='quench_oil_side', ends='b')
pot.tube('y', 8, 8, 6.5, 1.75, 10, 12, 'trim:copper')
pot.box(3.4, 8, 3.4, 12.6, 9, 12.6, 'fire/oil', only='u')
pot.write('quench_oil')
plain_states('quench_oil', {'': 'quench_oil'})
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
tag('item', 'chisels', ['trtr:iron_chisel'])  # the stone-cutting recipes of the rockbreak module take any chisel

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
 'tooltip.trtr.forge.iron_saw': ('合成格里和一根原木放在一起：锯出 5 块板，锯只磨损', 'In the crafting grid with a log: five planks, and the saw only wears'),
 'tooltip.trtr.forge.iron_file': ('合成格里和一件磨钝的铁工具放在一起：锉利，补回四分之一耐久', 'In the crafting grid with a worn iron tool: files it sharp, a quarter of its life back'),
 'tooltip.trtr.forge.soak.leaked': ('泥封裂了：炭烧光，工件在起氧化皮', 'The luting has cracked: the charcoal is gone and the piece is scaling'),
 'message.trtr.forge.magnet_pulls': ('磁石还吸得住：没到淬火的火候', 'The lodestone still pulls: not hot enough to quench'),
 'message.trtr.forge.magnet_dead': ('磁石不吸了：到火候了', 'The lodestone no longer pulls: it is at quenching heat'),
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
# One usage line each (shown by integration.UsageTooltips): forge.Workpieces.hardness (wrought iron 4.5, more with cold
# work; carburised and quenched steel up to 7.5), the chisels tag (woodworking bench, stone dressing, machine-tool cutter).
lang({
 'tooltip.trtr.iron_pickaxe': ('熟铁只有硬度 4.5，挖花岗岩、石英岩又慢又崩刃；渗碳淬火成钢最高到 7.5',
                               'Wrought iron is only hardness 4.5, slow and chipping on granite or quartzite; carburised and quenched steel reaches 7.5'),
 'tooltip.trtr.iron_chisel': ('木工台的凿子，合成格里修石料；凿头装进机床当刀具', 'The chisel for the woodworking bench and for dressing stone in the crafting grid; its head is the cutter for machine tools'),
})
print('M3b forge data generated.')

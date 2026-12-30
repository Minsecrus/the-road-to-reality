"""M2c rock breaking (docs/019 sections 1 and 2-roof): recipes, models, loot, tags, translations."""
from model_kit.fire import Model
from model_kit.mech import At, Beam, Boards, Coil, Shape, Shift, item_from_block, key, states, variant
from trtr_gen import block_loot, drops_self, item_model, lang, pool, shaped, shapeless, state_is, tag, unlock, write

# ---- recipes
shapeless('wooden_wedge', ['firewood'], count=2)
shaped('timber_prop', ['L', 'L'], {'L': '#minecraft:logs'}, count=2)
shaped('timber_set', ['LL'], {'L': '#minecraft:logs'}, count=2)
shaped('masonry_arch', ['SS', 'SC'], {'S': 'squared_stone', 'C': 'minecraft:clay_ball'}, count=2)
# Iron wedges (plug and feathers), the drill steel and steel sets: wrought bar and rolled sections of the iron lines.
shapeless('plug_and_feathers', ['wrought_iron_bar', 'iron_nails', 'iron_nails'])
shaped('drill_steel', ['B ', ' B'], {'B': 'wrought_iron_bar'})
shaped('steel_support', ['II'], {'I': 'i_beam'}, count=2)
for recipe in ('plug_and_feathers', 'drill_steel'):
    unlock(recipe, 'wrought_iron_bar')
unlock('steel_support', 'i_beam')
for recipe, ingredient in {'wooden_wedge': 'firewood', 'timber_prop': 'firewood', 'timber_set': 'firewood',
                           'masonry_arch': 'squared_stone'}.items():
    unlock(recipe, ingredient)


def chiselling(name, stone, count=1, yields=1):
    """One chisel (tag trtr:chisels, kept and worn) plus `count` pieces of stone."""
    write(f'data/trtr/recipe/{name}.json', {
        'type': 'trtr:chiselling', 'stone': {'item': f'trtr:{stone}'}, 'count': count,
        'result': {'id': f'trtr:{name}', 'count': yields}})


chiselling('squared_stone', 'stone_blank')
chiselling('cut_stone_slab', 'squared_stone', yields=2)
chiselling('millstone_wheel', 'stone_blank', count=2)

# A copper chisel, made from a cast knife head, squares soft stone before there is iron (rockbreak.StoneGrade).
shapeless('copper_chisel', ['copper_knife_head', 'minecraft:bone'])
unlock('copper_chisel', 'copper_knife_head')

# ---- item models
for name in ['plug_and_feathers', 'drill_steel', 'copper_chisel']:
    item_model(name, parent='minecraft:item/handheld')
for name in ['wooden_wedge', 'black_powder', 'fuse', 'stone_blank', 'squared_stone', 'cut_stone_slab', 'millstone_wheel']:
    item_model(name)
item_model('creative_rock_drill', parent='minecraft:item/handheld')

# ---- block models and states
OAK, DARK, IRON, PALE = 'mech_oak', 'mech_dark', 'mech_iron', 'mech_pale'
CENTRE = (8, 8)

# Rubble: a level bed with loose blocks standing out of it. The first layer is only scattered stones.
STONES = [((1, 2), (5, 6)), ((6, 0), (10, 4)), ((11, 2), (15, 5)), ((0, 7), (4, 11)), ((5, 5), (9, 9)), ((10, 6), (15, 10)),
          ((2, 12), (6, 16)), ((7, 10), (11, 14)), ((12, 11), (16, 15))]
HEIGHTS = (1.6, 0.9, 1.9, 1.2, 2.0, 1.4, 1.8, 1.1, 1.6)
for layers in range(1, 9):
    m = Shape(f'rubble_{layers}', 'rubble')
    bed = 2 * layers - 1.3 if layers > 1 else 0.3
    m.box((0, 0, 0), (16, bed, 16), 'rubble', cull=('down',))
    for i, ((x0, z0), (x1, z1)) in enumerate(STONES):
        height = HEIGHTS[(i + 2 * layers) % 9]
        top = min(bed + height, 2 * layers)
        m.box((x0, bed, z0), (x1, top, z1), Shift('rubble', 3 * i, 5 * i), skip=('down',))
    m.save()
states('rubble', {f'layers={layers}': variant(f'rubble_{layers}') for layers in range(1, 9)})
item_from_block('rubble', 'rubble_3')

# A real bore in one face (FACING): empty, plugged with clay and a fuse, or burning. The six sides stay whole
# (the bore is a hole in the front sheet), because the block still hides its neighbours' faces.
SPIN = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
for name in ('drill_hole', 'drill_hole_tamped', 'drill_hole_lit'):
    m = Shape(name, 'mech_drill_rock', cutout=True)
    m.box((0, 0, 0), (16, 16, 16), 'mech_drill_rock', faces={'north': 'mech_drill_face'},
          cull=('north', 'south', 'east', 'west', 'up', 'down'))
    for a, b, inner in (((6, 5, 0), (10, 6, 7), 'up'), ((6, 10, 0), (10, 11, 7), 'down'),
                        ((5, 6, 0), (6, 10, 7), 'east'), ((10, 6, 0), (11, 10, 7), 'west'), ((6, 6, 7), (10, 10, 8), 'north')):
        m.box(a, b, None, faces={inner: 'mech_drill_bore'})
    if name != 'drill_hole':
        m.box((6, 6, 0.8), (10, 10, 3), 'mech_drill_plug', skip=('south', 'up', 'down', 'east', 'west'))
        m.box((7.5, 7.5, -1.5), (8.5, 8.5, 0.8), Coil('mech_rope_coil', 'x'))
        m.box((7.5, 5.8, -2.3), (8.5, 8.5, -1.5), Coil('mech_rope_coil', 'x'))
        if name == 'drill_hole_lit':
            m.box((7.1, 4.8, -2.7), (8.9, 6.4, -1.1), At('mech_ember_end', 1, 9), glow=15)
    m.save()
states('drill_hole', {key({'facing': facing, 'lit': lit, 'tamped': tamped}): variant(
    'drill_hole_lit' if lit else 'drill_hole_tamped' if tamped else 'drill_hole', **spin)
    for facing, spin in SPIN.items() for lit in (False, True) for tamped in (False, True)})

# Peeled round prop between a foot board and a lid wedged against the roof.
m = Shape('timber_prop', 'mech_pale_beam')
m.log('y', 1, 14, size=6, wood=PALE)
m.box((3, 0, 5), (13, 1, 11), Beam(DARK, 'x'))
m.box((3, 14, 5), (13, 15, 11), Beam(DARK, 'x'))
m.box((2, 15, 4.5), (14, 16, 11.5), Beam(OAK, 'x'))
m.box((9.5, 13.2, 7), (13, 14, 9), Beam(OAK, 'x'))
m.save()
states('timber_prop', {'': variant('timber_prop')})
item_from_block('timber_prop')

# The cap piece runs east-west in the base model; short lagging boards above it carry the roof. Over a prop
# (state `propped`) a crib of blocks fills the gap down to the prop's lid.
for propped in (False, True):
    m = Shape('timber_set_propped' if propped else 'timber_set', 'mech_pale_beam')
    m.log('x', 0, 16, size=6, wood=PALE, centre=(8, 12))
    for x in (0.5, 5.8, 11.2):
        m.box((x, 15, 0), (x + 4.2, 16, 16), Boards('mech_oak_boards', 'z', int(x)))
    for x in (3, 12):
        m.box((x, 9.4, 5.5), (x + 1, 15, 6.2), Beam(IRON, 'y'))
        m.box((x, 9.4, 9.8), (x + 1, 15, 10.5), Beam(IRON, 'y'))
    if propped:
        for z in (4.5, 9):
            m.box((4, 0, z), (12, 3, z + 2.5), Beam(OAK, 'x'))
        for x in (4.5, 9):
            m.box((x, 3, 4), (x + 2.5, 6, 12), Beam(DARK, 'z'))
        m.box((4, 6, 5), (12, 9.1, 11), Beam(OAK, 'x'))
    m.save()
states('timber_set', {key({'axis': axis, 'propped': propped}): variant('timber_set_propped' if propped else 'timber_set', y=y)
                      for axis, y in (('x', 0), ('z', 90)) for propped in (False, True)})
item_from_block('timber_set')

# Rolled I-beam under the roof. Beams in a line are joined by bolted fishplates on both sides of the web.
m = Model('fire/steel')
m.box(0, 14.5, 4, 16, 16, 12, 'fire/steel').box(0, 7, 4, 16, 8.5, 12, 'fire/steel').box(0, 8.5, 7.25, 16, 14.5, 8.75, 'fire/steel')
for x in (0, 13):
    m.box(x, 9.5, 6.5, x + 3, 13.5, 9.5, 'fire/wrought_iron')
    for y in (10, 12):
        m.box(x + 1, y, 6, x + 2, y + 1, 10, 'trim:cast', n='fit:bolt', s='fit:bolt')
for x in (4, 9.5):  # hardwood wedges driven in against the roof
    m.box(x, 15.2, 2.5, x + 2.5, 16, 13.5, 'fire/oak')
m.write('steel_support')
states('steel_support', {'axis=x': variant('steel_support'), 'axis=z': variant('steel_support', y=90)})
item_from_block('steel_support')

# Rolled girders: twice as deep, wide flanges, upright stiffeners against the web. Wrought iron is riveted up, steel is plain.
for name, metal, bolt in (('iron_girder', 'fire/wrought_iron', True), ('steel_girder', 'fire/steel', False)):
    m = Model(metal)
    m.box(0, 14, 2, 16, 16, 14, metal).box(0, 2, 2, 16, 4, 14, metal).box(0, 4, 7, 16, 14, 9, metal)
    for x in (1, 13):
        m.box(x, 4, 4, x + 2, 14, 12, metal)
    if bolt:
        for x in (5, 10):
            for y in (5, 12):
                m.box(x, y, 6.4, x + 1, y + 1, 9.6, 'trim:cast', n='fit:bolt', s='fit:bolt')
    m.write(name)
    states(name, {'axis=x': variant(name), 'axis=z': variant(name, y=90)})
    item_from_block(name)

# Load-bearing masonry fills its block: paving on top, voussoirs on the faces, the soffit underneath.
write('assets/trtr/models/block/masonry_arch.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
    'top': 'trtr:block/mech_arch_top', 'side': 'trtr:block/masonry_arch', 'bottom': 'trtr:block/mech_arch_soffit'}})
states('masonry_arch', {'': variant('masonry_arch')})
item_from_block('masonry_arch')

# ---- loot (a drilled rock drops what the original rock would, from code)
block_loot('rubble', [pool('loose_stone', [state_is('rubble', layers=layers)], count=layers) for layers in range(1, 9)])
for name in ['timber_prop', 'timber_set', 'masonry_arch', 'steel_support', 'iron_girder', 'steel_girder']:
    drops_self(name)

# ---- tags
tag('block', 'natural_rock', [
    '#minecraft:base_stone_overworld', '#minecraft:base_stone_nether', 'minecraft:sandstone', 'minecraft:red_sandstone',
    'minecraft:calcite', 'minecraft:smooth_basalt', 'minecraft:dripstone_block', 'minecraft:end_stone',
    '#c:ores', 'trtr:malachite_ore', 'trtr:soft_rock'])
tag('block', 'layered_rock', ['minecraft:sandstone', 'minecraft:red_sandstone', 'minecraft:deepslate', 'minecraft:calcite'])
tag('block', 'ore_rock', ['trtr:malachite_ore'])
tag('block', 'rock_heaters', ['#minecraft:campfires'])
tag('block', 'roof/hard', ['minecraft:granite', 'minecraft:basalt', 'minecraft:smooth_basalt', 'minecraft:blackstone'])
tag('block', 'roof/layered', ['minecraft:sandstone', 'minecraft:red_sandstone', 'minecraft:deepslate'])
tag('block', 'roof/weak', ['trtr:soft_rock', '#minecraft:coal_ores'])
tag('block', 'mineable/shovel', ['trtr:rubble'], 'minecraft')
tag('block', 'mineable/axe', ['trtr:timber_prop', 'trtr:timber_set'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:drill_hole', 'trtr:masonry_arch', 'trtr:steel_support', 'trtr:iron_girder', 'trtr:steel_girder'], 'minecraft')
tag('block', 'roof_supports/steel', ['trtr:steel_support', 'trtr:iron_girder', 'trtr:steel_girder'])
# The rocks of the geology module by roof class (docs/019 roof table): quartzite, gabbro hard; slate layered; shale and the
# coal seams weak. Optional entries: the tag still loads when a block is absent.
opt = lambda *names: [{'id': f'trtr:{name}', 'required': False} for name in names]
tag('block', 'roof/hard', opt('quartzite', 'gabbro'))
tag('block', 'roof/layered', opt('slate', 'schist'))
tag('block', 'roof/weak', opt('shale', 'lignite_seam', 'bituminous_coal_seam', 'anthracite_seam', 'rock_salt', 'gypsum_rock'))
tag('block', 'roof/weak', opt('serpentinite'))   # sheared and slick on every joint
tag('block', 'layered_rock', opt('slate', 'shale', 'limestone', 'schist'))
tag('item', 'iron_wedges', ['trtr:plug_and_feathers'])
tag('item', 'timber_preservatives', opt('coal_tar_pitch'))
tag('item', 'rock_drills', ['trtr:drill_steel'])
tag('item', 'chisels', [])      # filled by the metal tool modules

# ---- translations
lang({
    'block.trtr.rubble': ('碎石堆', 'Rubble'),
    'block.trtr.drill_hole': ('带炮眼的岩石', 'Drilled Rock'),
    'block.trtr.timber_prop': ('木支柱', 'Timber Prop'),
    'block.trtr.timber_set': ('木棚梁', 'Timber Set Beam'),
    'block.trtr.masonry_arch': ('石砌拱', 'Masonry Arch'),
    'block.trtr.steel_support': ('钢支架', 'Steel Support'),
    'block.trtr.iron_girder': ('熟铁大梁', 'Wrought Iron Girder'), 'block.trtr.steel_girder': ('钢大梁', 'Steel Girder'),
    'item.trtr.plug_and_feathers': ('铁楔与羽楔', 'Plug and Feathers'),
    'item.trtr.drill_steel': ('钢钎', 'Drill Steel'),
    'tooltip.trtr.timber_tarred': ('涂过焦油，不腐', 'Tarred: will not rot'),
    'item.trtr.wooden_wedge': ('木楔', 'Wooden Wedge'),
    'item.trtr.black_powder': ('黑火药', 'Black Powder'),
    'item.trtr.fuse': ('引线', 'Fuse'),
    'item.trtr.creative_rock_drill': ('测试钎子', 'Test Rock Drill'),
    'item.trtr.stone_blank': ('石坯', 'Stone Blank'),
    'item.trtr.copper_chisel': ('铜凿', 'Copper Chisel'),
    'tooltip.trtr.copper_chisel': ('只修得动软石坯：砂岩、石灰岩、大理岩', 'Only works soft stone blanks: sandstone, limestone, marble'),
    'tooltip.trtr.stone_blank.soft': ('软石：铜凿就能修', 'Soft stone: a copper chisel will do'),
    'tooltip.trtr.stone_blank.medium': ('要铁凿来修', 'Needs an iron chisel'),
    'tooltip.trtr.stone_blank.hard': ('硬石：熟铁凿啃不动，要钢凿', 'Hard stone: wrought iron will not cut it, use a steel chisel'),
    'item.trtr.squared_stone': ('方石', 'Squared Stone'),
    'item.trtr.cut_stone_slab': ('石板', 'Cut Stone Slab'),
    'item.trtr.millstone_wheel': ('磨石', 'Millstone Wheel'),
    'message.trtr.wedge_needs_crack': ('岩石还没有裂纹，木楔打不进去', 'No crack yet for the wedge to bite into'),
    'message.trtr.wedge_already': ('裂纹里已经有一根木楔，浇水让它膨胀', 'A wedge is already in the crack. Wet it'),
    'message.trtr.drill_hole_empty': ('炮眼里还没有药', 'The hole holds no powder yet'),
    'message.trtr.drill_hole_full': ('装不下了', 'The hole is full'),
    'message.trtr.drill_hole_tamped': ('已经塞了炮泥', 'The hole is already tamped'),
    'message.trtr.drill_hole_no_fuse': ('没有药或没有引线', 'It needs powder and a fuse'),
    'message.trtr.drill_hole_state': ('药 %s 份，引线 %s 根', 'Powder %s, fuse %s'),
    'gamerule.trtrRoofCollapse': ('无支护的顶板会塌落', 'Unsupported roofs collapse'),
    'gamerule.trtrRoofCollapse.description': ('挖空后超过岩石自稳跨度的顶板有概率塌成碎石堆。',
                                              'Mined-out roofs wider than the rock can span may fall as rubble.'),
})
# One usage line each (shown by integration.UsageTooltips): process.RoofStability (spans, rot), rockbreak.TimberRot,
# DrillHoleBlock and process.Blasting (4 charges, 8 fuse, 1 s a fuse, 10% misfire, 30 s), RockBreak (wedges, blanks).
lang({
    'tooltip.trtr.rubble': ('挖开得散石', 'Dig it for loose stones'),
    'tooltip.trtr.timber_prop': ('立在顶板下，要一路立到实地；潮湿巷道里会烂，拿煤沥青右键涂过就不腐',
                                 'Stand it under the roof, all the way down to solid ground; it rots in damp workings unless tarred with coal-tar pitch'),
    'tooltip.trtr.timber_set': ('横架在两根支柱或两边岩壁之间，撑住 3 格；潮湿处会烂，涂煤沥青不腐',
                                'Lay it across between props or rock walls: it holds 3 blocks; it rots in the damp unless tarred'),
    'tooltip.trtr.masonry_arch': ('连成一道拱，两头落在实地或岩壁上，撑住 5 格；不腐', 'Laid end to end with both ends on solid rock: holds 5 blocks; it never rots'),
    'tooltip.trtr.steel_support': ('横梁最长 5 格，两头要有腿或顶着岩壁；不腐', 'A beam of up to 5 blocks with legs or rock at both ends; it never rots'),
    'tooltip.trtr.iron_girder': ('横梁最长 8 格，两头要有腿或顶着岩壁', 'A beam of up to 8 blocks with legs or rock at both ends'),
    'tooltip.trtr.steel_girder': ('横梁最长 10 格，两头要有腿或顶着岩壁', 'A beam of up to 10 blocks with legs or rock at both ends'),
    'tooltip.trtr.plug_and_feathers': ('对着空炮眼右键：沿一排劈开 3 个炮眼的石头', 'Use on an empty drill hole: splits the rock along a row of three holes'),
    'tooltip.trtr.drill_steel': ('对着岩面右键打炮眼，约 20 下一个；潜行右键直接凿岩', 'Use on a rock face to drill a hole, about 20 strikes; sneak-use to chip the rock instead'),
    'tooltip.trtr.wooden_wedge': ('打进有裂纹的层状岩石，浇水胀开，沿层裂下石坯', 'Drive it into a crack in bedded rock and wet it: it swells and splits off a stone blank'),
    'tooltip.trtr.black_powder': ('装进炮眼（至多 4 份），塞黏土、插引线、点火。没塞住只有五分之一的劲；会哑炮，哑炮 30 秒内一碰就炸',
                                  'Charge a drill hole (four at most), tamp it with clay, fit a fuse, light it. Untamped it has a fifth of the force; '
                                  'it can misfire, and a misfire touched within 30 seconds goes off'),
    'tooltip.trtr.fuse': ('插进装好药的炮眼，至多 8 根，每根烧 1 秒；拿火把或打火石点', 'Fit it in a charged hole, up to 8, a second each; light it with a torch or flint and steel'),
    'tooltip.trtr.stone_blank': ('合成格里配一把凿子修成方石；两块凿成磨石。凿子不消耗', 'With a chisel in the crafting grid it dresses into squared stone; two make a millstone. The chisel is kept'),
})

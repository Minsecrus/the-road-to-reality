"""Radioactivity and nuclear power (docs/045; com.trtr.radiation, com.trtr.reactor): uranium ore, radium, instruments,
fuel, the graphite pile, spent fuel. Recipes, models, loot, tags, deposits, prices, advancements, translations."""
from model_kit.fire import Model, facing_states
from model_kit.states import FACING_ANY, apply, write_variants
from model_kit.world import block_model, cuboid
from trtr_gen import WATER_PAIL, block_item_model, drops_self, ident, item_model, lang, shaped, shapeless, tag, unlock, write


T = {}

# ---- ore, float stones, deposits
GRADES = ['poor', 'medium', 'rich']
for name, zh, en in (('pitchblende_ore', '沥青铀矿', 'Pitchblende Ore'), ('carnotite_ore', '钾钒铀矿', 'Carnotite Ore')):
    for grade in GRADES:
        write(f'assets/trtr/models/block/{name}_{grade}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}_{grade}'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {f'grade={grade}': {'model': f'trtr:block/{name}_{grade}'} for grade in GRADES}})
    block_item_model(name, f'{name}_medium')
    T[f'block.trtr.{name}'] = (zh, en)
ORES = ['trtr:pitchblende_ore', 'trtr:carnotite_ore']
tag('block', 'mineable/pickaxe', ORES, 'minecraft')
tag('block', 'uranium_ores', ORES)
BOULDER = ('y', 22.5, [8, 0, 8])


def lump(a, b, turn):
    w, h, d = (b[i] - a[i] for i in range(3))
    return cuboid(a, b, 'stone', rotation=turn, uv={'up': [5, 5, 5 + w, 5 + d], 'down': [5, 5, 5 + w, 5 + d], 'north': [5, 6, 5 + w, 6 + h],
                                                    'south': [5, 7, 5 + w, 7 + h], 'east': [5, 6, 5 + d, 6 + h], 'west': [5, 7, 5 + d, 7 + h]})


block_model('pitchblende_float', [lump([4.5, 0, 5.5], [10.5, 3, 11], BOULDER), lump([5.5, 3, 6.5], [9.5, 4.5, 10], BOULDER),
                                  lump([10.5, 0, 6.5], [13, 2, 10], BOULDER), lump([2, 0, 11], [5, 1, 13.5], ('y', -22.5, [3.5, 0, 12])),
                                  lump([2.5, 0, 4], [4.5, 1.5, 6], None)], {'stone': 'pitchblende_float'})
write('assets/trtr/blockstates/pitchblende_float.json', {'variants': {'': [
    {'model': 'trtr:block/pitchblende_float', **({'y': angle} if angle else {})} for angle in (0, 90, 180, 270)]}})
item_model('pitchblende_float')
T['block.trtr.pitchblende_float'] = ('沥青铀矿转石', 'Pitchblende Float')
DEPOSITS = {
    # Erzgebirge, Cornwall: narrow veins in granite with pyrite, galena and silver; the silver mines threw pitchblende on the dump
    'uranium_vein': {
        'frequency': 0.35, 'host': ['granite'], 'min_origin_distance': 1200,
        'shape': {'type': 'vein', 'length': [22, 36], 'thickness': [1, 2], 'depth': 36, 'dip': [65, 90]},
        'bodies': {'count': [1, 3], 'spread': 9}, 'top': [2, 12],
        'zones': [{'name': 'lode', 'from': 0, 'ores': [{'block': 'trtr:pitchblende_ore', 'weight': 4}, {'block': 'trtr:pyrite_ore'},
                                                       {'block': 'trtr:galena_ore', 'weight': 0.5}, {'block': 'trtr:silver_ore', 'weight': 0.3}]}],
        'indicators': {'float': {'block': 'trtr:pitchblende_float', 'radius': 18, 'density': 0.02}}},
    # Colorado Plateau: yellow carnotite soaked into sandstone where old plants had lain
    'sandstone_uranium': {
        'frequency': 0.4, 'host': ['sandstone', 'red_sandstone'], 'min_origin_distance': 1200,
        'shape': {'type': 'layer', 'radius': [12, 22], 'thickness': [1, 3]}, 'top': [3, 18], 'grade_bias': -0.2,
        'zones': [{'name': 'roll', 'from': 0, 'ores': [{'block': 'trtr:carnotite_ore'}]}]},
}
for name, value in DEPOSITS.items():
    write(f'data/trtr/trtr/deposit/{name}.json', value)

# ---- items
FLAT = {
    'yellowcake': ('黄饼', 'Yellowcake'), 'radium_barium_chloride': ('含镭的氯化钡', 'Radium-bearing Barium Chloride'),
    'radium_concentrate': ('镭的富集晶体', 'Radium Concentrate'), 'radium_salt': ('镭盐', 'Radium Salt'),
    'zinc_sulfide': ('荧光硫化锌', 'Phosphorescent Zinc Sulfide'), 'silver_nitrate': ('硝酸银', 'Silver Nitrate'), 'counter_wire': ('计数管钨丝', 'Tungsten Counter Wire'),
    'luminous_paint': ('夜光漆', 'Luminous Paint'), 'geiger_tube': ('计数管', 'Counter Tube'),
    'photographic_plate': ('照相干版', 'Photographic Plate'), 'developed_plate': ('冲洗过的干版', 'Developed Plate'),
    'scintillation_screen': ('闪烁屏', 'Scintillation Screen'), 'film_badge': ('胶片徽章', 'Film Badge'), 'radium_tube': ('镭管', 'Radium Tube'),
}
for name, words in FLAT.items():
    item_model(name)
    T[f'item.trtr.{name}'] = words
item_model('geiger_counter_on')
write('assets/trtr/models/item/geiger_counter.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'trtr:item/geiger_counter'},
                                                      'overrides': [{'predicate': {'custom_model_data': 1}, 'model': 'trtr:item/geiger_counter_on'}]})
T['item.trtr.geiger_counter'] = ('盖革计数器', 'Geiger Counter')
tag('item', 'sealed_sources', ['trtr:radium_tube'])

# ---- recipes
shapeless('photographic_plate', ['minecraft:glass_pane', 'minecraft:glass_pane', 'silver_nitrate', 'salt', 'scraped_hide', 'minecraft:paper'], count=4)
shapeless('film_badge', ['photographic_plate', 'lead_sheet', 'iron_nails'])
shaped('electroscope', ['B', 'N', 'G'], {'B': 'brass_fitting', 'N': 'minecraft:gold_nugget', 'G': 'glass_flask'})
shaped('scintillation_screen', ['L', 'Z', 'B'], {'L': 'glass_lens', 'Z': 'zinc_sulfide', 'B': 'brass_fitting'})
shaped('geiger_tube', [' W ', 'BGB'], {'W': 'counter_wire', 'B': 'brass_fitting', 'G': 'glass_tube'}, count=2)
shaped('geiger_counter', ['TI', 'SP'], {'T': 'geiger_tube', 'I': 'iron_plate', 'S': 'solenoid', 'P': '#minecraft:planks'})
shaped('radiation_monitor', ['IGI', 'ITI', 'ISI'], {'I': 'iron_plate', 'G': 'minecraft:glass_pane', 'T': 'geiger_tube', 'S': 'solenoid'})
shapeless('radium_concentrate', ['radium_barium_chloride'] * 4 + [WATER_PAIL])
shapeless('radium_salt', ['radium_concentrate', WATER_PAIL, 'glass_flask'], count=4)
shaped('radium_tube', [' L ', 'RGR', 'RLR'], {'L': 'lead_sheet', 'R': 'radium_salt', 'G': 'glass_tube'})
shapeless('luminous_paint', ['radium_salt', 'zinc_sulfide', 'pitch_glue'], count=8)
shapeless('luminous_plate', ['luminous_paint', 'iron_plate'], count=4)
shaped('gamma_gauge', ['LLL', 'LRT', ' I '], {'L': 'lead_sheet', 'R': '#trtr:sealed_sources', 'T': 'geiger_tube', 'I': 'iron_plate'})
shaped('lead_bricks', ['LL', 'LL'], {'L': 'lead_ingot'})
for recipe, ingredient in {'photographic_plate': 'silver_nitrate', 'film_badge': 'photographic_plate', 'electroscope': 'brass_fitting', 'scintillation_screen': 'glass_lens',
                           'geiger_tube': 'glass_tube', 'geiger_counter': 'geiger_tube', 'radiation_monitor': 'geiger_tube',
                           'radium_concentrate': 'radium_barium_chloride', 'radium_salt': 'radium_concentrate', 'radium_tube': 'radium_salt',
                           'luminous_paint': 'radium_salt', 'luminous_plate': 'luminous_paint', 'gamma_gauge': 'radium_tube', 'lead_bricks': 'lead_ingot'}.items():
    unlock(recipe, ingredient)

write('data/trtr/recipe/portioning.json', {'type': 'trtr:portioning', 'category': 'misc'})

# ---- blocks
write('assets/trtr/models/block/lead_bricks.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/lead_bricks'}})
write_variants('lead_bricks', {'': apply('lead_bricks')})
block_item_model('lead_bricks')


def electroscope(leaves):
    """A glass case on a turned foot; a brass rod through the cork carries a ball above and two gold leaves inside."""
    model = Model('fire/trim', render='cutout')
    model.cyl('y', 8, 8, 3.5, 0, 1, 'trim:oak').cyl('y', 8, 8, 2.4, 1, 2, 'trim:dark_oak')
    whole = ('minecraft:block/glass', [0, 0, 16, 16])
    model.box(4, 2, 4, 12, 10.5, 12, 'minecraft:block/glass', hide='d', n=whole, s=whole, e=whole, w=whole, u=whole)
    model.cyl('y', 8, 8, 2, 10.5, 12, 'trim:dark_oak')
    model.cyl('y', 8, 8, 0.4, 7.5, 13.5, 'trim:brass').cyl('y', 8, 8, 1.3, 13, 15, 'trim:brass')
    for side in (-1, 1):
        angle = (0, 0, 22.5, 45)[leaves] * side
        gap = 0.2 if leaves == 0 else 0
        x = 8 + side * gap
        model.box(x - 0.1, 3.75, 7.1, x + 0.1, 7.6, 8.9, 'minecraft:block/gold_block', rot=('z', angle, (8, 7.5, 8)) if angle else None)
        if leaves == 1:
            model.elements[-1]['rotation'] = {'origin': [8, 7.5, 8], 'axis': 'z', 'angle': 22.5 * side}
            model.elements[-1]['from'][1] = 5
    return model


for leaves in range(4):
    electroscope(leaves).write(f'electroscope_{leaves}')
facing_states('electroscope', {f'leaves={leaves}': f'electroscope_{leaves}' for leaves in range(4)})
block_item_model('electroscope', 'electroscope_3')


def monitor(status):
    """An iron case with a round dial, a horn grille, the counter tube along the top, and a lamp that tells how it is."""
    model = Model('fire/boiler_plate')
    model.box(2, 0, 5, 14, 1, 12, 'fire/cast_iron').box(2.5, 1, 5.5, 13.5, 11, 12, 'fire/boiler_plate', hide='d')
    model.box(4, 4.5, 5, 9, 9.5, 5.5, 'trim:brass', hide='s').box(4.5, 5, 4.75, 8.5, 9, 5, 'trim:enamel', hide='s', n='fit:gauge')
    model.box(10, 2, 5.1, 12.75, 5, 5.5, 'trim:black', hide='s', n='fit:grate').box(4.5, 2, 5.1, 8.5, 3.5, 5.5, 'trim:enamel', hide='s')
    lamp = ('trim:black', 'trim:glass', 'trim:ember')[status]
    model.box(10.25, 6.75, 4.5, 12.5, 9, 5.5, lamp, hide='s', glow=status == 2)
    for x in (3.5, 11.5):
        model.box(x, 11, 7.5, x + 1, 12.5, 9.5, 'trim:brass', hide='d')
    model.cyl('x', 13, 8.5, 1, 2.5, 13.5, 'trim:copper', cap='trim:brass')
    return model


for status in range(3):
    monitor(status).write(f'radiation_monitor_{status}')
facing_states('radiation_monitor', {f'status={status}': f'radiation_monitor_{status}' for status in range(3)})
block_item_model('radiation_monitor', 'radiation_monitor_1')

# The gauge, modelled against the wall to the north: a lead pot with a shutter lever, the counter beside it, a small dial.
gauge = Model('fire/trim')
gauge.box(3, 2, 0, 13, 14, 1, 'fire/boiler_plate')
gauge.cyl('z', 6.25, 9.5, 2.75, 1, 6.5, 'trim:lead').cyl('z', 6.25, 9.5, 1.6, 6.5, 7.25, 'trim:lead', cap='fit:bolt')
gauge.box(9.25, 9, 3, 12.25, 9.8, 4, 'trim:paint')
gauge.cyl('y', 11, 3, 1.2, 3, 8.5, 'trim:copper', cap='trim:brass')
gauge.box(4, 3, 1, 8.5, 6, 3, 'trim:enamel', hide='n', s='fit:gauge')
gauge.write('gamma_gauge')
write_variants('gamma_gauge', {f'facing={facing},power={power}': {**apply('gamma_gauge'), **turn} for facing, turn in FACING_ANY.items() for power in range(16)})
block_item_model('gamma_gauge')

# The plate, modelled lying on the floor.
plate = Model('luminous_plate')
plate.box(3, 0, 3, 13, 0.75, 13, 'trim:cast', u='luminous_plate', glow=False)
plate.box(4, 0.76, 4, 12, 0.77, 12, 'luminous_plate', only='u', glow=True)
plate.write('luminous_plate')
WALL = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
write_variants('luminous_plate', {f'face={face},facing={facing}': apply('luminous_plate', x={'floor': 0, 'wall': 90, 'ceiling': 180}[face], y=turn)
                                  for facing, turn in WALL.items() for face in ('floor', 'wall', 'ceiling')})
item_model('luminous_plate')

for name in ('electroscope', 'radiation_monitor', 'gamma_gauge', 'luminous_plate', 'lead_bricks'):
    drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in ('radiation_monitor', 'gamma_gauge', 'luminous_plate', 'lead_bricks')], 'minecraft')
# What stops gamma rays (radiation.RadiationField.density): lead, iron, graphite and what is light; any other full block counts as rock.
tag('block', 'shielding/lead', ['trtr:lead_bricks', 'trtr:lead_tank'])
tag('block', 'shielding/iron', ['minecraft:iron_block', 'trtr:iron_tank', 'trtr:steel_support', 'trtr:iron_girder', 'trtr:steel_girder', 'minecraft:gold_block', 'minecraft:copper_block',
                               'minecraft:iron_door', 'minecraft:iron_trapdoor'])
tag('block', 'shielding/light', ['minecraft:glass', 'minecraft:snow_block', 'minecraft:hay_block', 'minecraft:sponge'])

T.update({
    'block.trtr.electroscope': ('金箔验电器', 'Gold-leaf Electroscope'), 'block.trtr.radiation_monitor': ('辐射监测仪', 'Radiation Monitor'),
    'block.trtr.gamma_gauge': ('伽马料位计', 'Gamma Level Gauge'), 'block.trtr.luminous_plate': ('夜光牌', 'Luminous Plate'), 'block.trtr.lead_bricks': ('铅砖', 'Lead Bricks'),
    'unit.trtr.off_scale': ('超出量程', 'off the scale'), 'unit.trtr.microsievert_per_hour': ('%s μSv/h', '%s μSv/h'),
    'unit.trtr.millisievert_per_hour': ('%s mSv/h', '%s mSv/h'), 'unit.trtr.microsievert': ('%s μSv', '%s μSv'), 'unit.trtr.millisievert': ('%s mSv', '%s mSv'),
    'gamerule.trtrRadiation': ('放射性伤人', 'Radiation harms people'),
    'gamerule.trtrRadiation.description': ('关闭后没有人受剂量，仪器和反应堆照常。', 'When off, nobody takes a dose; instruments and reactors work as before.'),
    'tooltip.trtr.pitchblende_ore': ('花岗岩里又黑又重的矿，隔着黑纸能让照相干版感光；坑道不通风会攒氡', 'Black and heavy, in granite; it fogs a photographic plate through black paper, and radon gathers in an unventilated heading'),
    'tooltip.trtr.carnotite_ore': ('砂岩里的黄粉：铀少，带着钒', 'Yellow powder in sandstone: little uranium, some vanadium'),
    'tooltip.trtr.pitchblende_float': ('从矿脉上滚下来的，脉就在附近', 'It rolled off a vein that is not far away'),
    'tooltip.trtr.yellowcake': ('入窑 650 K 以上烧成三氧化铀；混着锰的吃中子，做反应堆燃料要先提纯', 'Fired above 650 K it becomes uranium trioxide; with manganese in it it eats neutrons and must be purified for reactor fuel'),
    'tooltip.trtr.radium_barium_chloride': ('钡里混着极少的镭。四份溶开重结晶，镭就浓一些', 'Barium with a trace of radium. Recrystallise four together and the radium grows stronger'),
    'tooltip.trtr.radium_concentrate': ('再溶、再结晶一次，就是镭盐', 'Dissolve and crystallise once more for radium salt'),
    'tooltip.trtr.radium_salt': ('0.3 毫克镭。不要整叠揣在身上', '0.3 milligram of radium. Do not carry a stack of it'),
    'tooltip.trtr.radium_tube': ('一毫克镭，封死的源。另一只手拿炮管，照出里面的气孔；在医馆里给病倒的居民治病，一天一次', 'One milligram of radium, sealed. With a gun barrel in the other hand it shows the flaws inside; in an infirmary it treats a sick settler once a day'),
    'tooltip.trtr.luminous_paint': ('镭让硫化锌一直发光。调漆、描字时戴上口罩和手套，别用嘴捻笔尖', 'Radium keeps the zinc sulfide glowing. Wear a mask when you mix and paint, and never point the brush with your lips'),
    'tooltip.trtr.luminous_plate': ('自己发亮，不烧空气，瓦斯里也能挂', 'Glows by itself, burns no air, safe in firedamp'),
    'tooltip.trtr.photographic_plate': ('另一只手拿样品右键，压在版上；过几分钟再右键冲洗', 'Use with a sample in the other hand to lay it on the plate; use again some minutes later to develop'),
    'tooltip.trtr.electroscope': ('右键充电，看金箔多快合拢。放在地上，还能觉出底下冒上来的氡', 'Use to charge it and see how fast the leaves fall. On the ground it also feels the radon coming up from below'),
    'tooltip.trtr.scintillation_screen': ('在黑处右键，数一分钟闪几下；另一只手拿着样品就数样品', 'Use it in the dark and count the flashes a minute; with a sample in the other hand it counts the sample'),
    'tooltip.trtr.zinc_sulfide': ('射线打上去会闪光', 'It flashes where a ray strikes it'),
    'tooltip.trtr.silver_nitrate': ('见光、见射线都会变黑：做照相干版', 'Light and rays blacken it: for photographic plates'),
    'tooltip.trtr.counter_wire': ('绷在计数管正中间', 'It is stretched down the middle of a counter tube'),
    'tooltip.trtr.geiger_tube': ('管壁和中间的钨丝之间加上几百伏，一颗射线就放一次电', 'With a few hundred volts between the wall and the tungsten wire, one ray sets off one discharge'),
    'tooltip.trtr.geiger_counter': ('右键开关，蹲下右键换干电池；拿在手上报读数，低头对着地能找埋着的矿', 'Use to switch it, sneak-use to change the dry cell; it reads while you hold it, and pointed at the ground it finds buried ore'),
    'tooltip.trtr.film_badge': ('带在身上就开始记；右键冲洗，看这一片一共受了多少', 'It records from the moment you carry it; use it to develop the film and read the total'),
    'tooltip.trtr.film_badge.worn': ('戴着的人：%s', 'Worn by %s'),
    'tooltip.trtr.radiation_monitor': ('没到定值给红石信号，超了响铃、断信号；没电也断。潜行空手换定值，可装一节干电池备用', 'Gives a redstone signal while all is well; over its set point it rings and drops the signal, and so it does without current. Sneak-use to change the set point; a dry cell keeps it going'),
    'tooltip.trtr.gamma_gauge': ('贴在哪个面上就隔着壁量那个方块装了几成：锅炉、沉淀池、箱子、炉子都行', 'Set on any face, it reads through the wall how full that block is: boiler, settling tank, chest or furnace'),
    'tooltip.trtr.lead_bricks': ('11.3 g/cm³，一格就挡住几乎全部射线', '11.3 g/cm³: one block stops nearly every ray'),
    'tooltip.trtr.plate.laid': ('上面压着：%s', 'Under it lies: %s'),
    'message.trtr.radiation.metal_taste': ('嘴里发金属味，皮肤发热：离开这里', 'A metal taste in the mouth and a glow on the skin: get away from here'),
    'message.trtr.radiation.blood': ('你觉得没什么，可是化验血已经看得出来了：你受的剂量不小，离它远点', 'You feel nothing, but a blood test would show it: you have had a fair dose. Keep away from the source'),
    'message.trtr.radiation.tired': ('浑身没劲，不想吃东西：射线照的。离开源头，去医馆躺着好得快', 'You are weary and off your food: that is the radiation. Leave the source; rest in an infirmary to mend faster'),
    'message.trtr.radiation.sick': ('恶心，站不稳。躺进医馆，几天能好', 'You are sick and unsteady. Lie in an infirmary; it takes days to mend'),
    'message.trtr.radiation.severe': ('病得很重。什么也别干了，躺进医馆', 'You are gravely ill. Stop everything and lie down in an infirmary'),
    'message.trtr.electroscope.still': ('金箔张着，看不出在动（合拢要 %s 秒）', 'The leaves stand apart and hardly move (%s s to fall)'),
    'message.trtr.electroscope.slow': ('金箔慢慢合拢，要 %s 秒：附近有一点放射性', 'The leaves close slowly, in %s s: there is some radioactivity about'),
    'message.trtr.electroscope.falling': ('金箔眼看着合拢，%s 秒：源就在近处', 'You can watch the leaves fall, in %s s: the source is close'),
    'message.trtr.electroscope.drops': ('金箔一下子就合上了，%s 秒：别久留', 'The leaves drop at once, in %s s: do not stay'),
    'message.trtr.scintillation.too_bright': ('太亮了，什么也看不见。到黑处去', 'Too bright to see anything. Go into the dark'),
    'message.trtr.scintillation.swarm': ('整片屏都在闪，数不过来', 'The whole screen seethes with sparks, too many to count'),
    'message.trtr.scintillation': ('一分钟闪了 %s 下', '%s flashes in a minute'),
    'message.trtr.plate.needs_sample': ('另一只手拿一块要试的东西', 'Hold what you want to test in the other hand'),
    'message.trtr.plate.laid': ('%s压在黑纸包着的版上了。放几分钟再冲洗', '%s laid on the wrapped plate. Leave it some minutes, then develop'),
    'message.trtr.plate.fog.0': ('版是清的：%s没留下影子', 'The plate is clear: no trace of %s'),
    'message.trtr.plate.fog.1': ('版上隐约有一块灰影：%s', 'A faint grey shadow on the plate: %s'),
    'message.trtr.plate.fog.2': ('版上看得清轮廓：%s', 'The outline is clear on the plate: %s'),
    'message.trtr.plate.fog.3': ('版上一块深黑的影子：%s', 'A deep black shadow on the plate: %s'),
    'message.trtr.plate.fog.4': ('版几乎全黑：%s', 'The plate is nearly all black: %s'),
    'message.trtr.plate.fog.5': ('版黑透了：%s', 'The plate is black through and through: %s'),
    'message.trtr.geiger': ('%s · 今天共受 %s', '%s · %s today'),
    'message.trtr.geiger.empty': ('没有电：身上带着干电池，蹲下右键换', 'No current: carry a dry cell and sneak-use to fit it'),
    'message.trtr.film_badge.clear': ('底片是清的：没受到什么（%s）', 'The film is clear: next to nothing (%s)'),
    'message.trtr.film_badge.fine': ('底片微微发灰：%s，在一天的限值以内', 'The film is slightly grey: %s, within one day\'s limit'),
    'message.trtr.film_badge.high': ('底片明显发黑：%s，超过一天的限值了，歇一歇', 'The film is clearly dark: %s, over a day\'s limit. Take a rest from it'),
    'message.trtr.film_badge.over': ('底片很黑：%s，一年的限值都用完了', 'The film is very dark: %s, more than a year\'s limit'),
    'message.trtr.monitor.0': ('没有电：接电网，或装一节干电池', 'No current: wire it up or fit a dry cell'),
    'message.trtr.monitor.1': ('%s，正常；到 %s 报警', '%s, normal; alarm at %s'),
    'message.trtr.monitor.2': ('%s，超过定值 %s', '%s, over the set point of %s'),
    'message.trtr.gamma_gauge': ('里面装了 %s%%', '%s%% full'),
    'message.trtr.gamma_gauge.nothing': ('对着的不是装东西的方块', 'What it faces holds nothing to measure'),
    'message.trtr.radiograph.no_plate': ('要一张没用过的照相干版放在身上', 'You need an unused photographic plate on you'),
    'message.trtr.radiograph.sound': ('底片均匀，没有黑斑：这件铸得结实', 'An even plate with no dark spots: a sound casting'),
    'message.trtr.radiograph.gun': ('底片上有成串的黑斑：里面有气孔和夹渣，满药打一炮，炸膛的机会约 %s%%', 'Strings of dark spots on the plate: blowholes and slag inside. A full charge would burst it about %s%% of the time'),
    'message.trtr.radium_treatment.healthy': ('%s没有病', '%s is not ill'),
    'message.trtr.radium_treatment.not_infirmary': ('把%s带到有顶、挂着医馆牌的屋里', 'Take %s to a roofed room with an infirmary sign'),
    'message.trtr.radium_treatment.again': ('%s今天治过了，明天再来', '%s has had today\'s treatment; come back tomorrow'),
    'message.trtr.radium_treatment.done': ('给%s贴了一次镭，少躺一天', 'One treatment for %s: a day less in bed'),
    'message.trtr.luminous.lips': ('你把笔尖在唇间捻了一下，镭跟着咽了下去：戴上口罩再干', 'You pointed the brush with your lips, and the radium went down with it: wear a mask for this work'),
})
SUBSTANCES = {
    'pitchblende': ('沥青铀矿', 'Pitchblende'), 'carnotite': ('钾钒铀矿', 'Carnotite'), 'radium_barite': ('含镭重晶石', 'Radium-bearing barite'),
    'radium_barium_carbonate': ('含镭碳酸钡', 'Radium-bearing barium carbonate'), 'radium_barium_chloride': ('含镭氯化钡', 'Radium-bearing barium chloride'),
    'uranyl_sulfate': ('硫酸铀酰', 'Uranyl sulfate'), 'manganese_sulfate': ('硫酸锰', 'Manganese sulfate'), 'manganese_hydroxide': ('氢氧化锰', 'Manganese hydroxide'),
    'ammonium_diuranate': ('重铀酸铵', 'Ammonium diuranate'), 'uranium_peroxide': ('过氧化铀', 'Uranium peroxide'), 'uranium_trioxide': ('三氧化铀', 'Uranium trioxide'),
    'uranium_dioxide': ('二氧化铀', 'Uranium dioxide'), 'uranium': ('铀', 'Uranium'), 'boron_carbide': ('碳化硼', 'Boron carbide'),
    'boron_trichloride': ('三氯化硼', 'Boron trichloride'), 'potassium_sulfate': ('硫酸钾', 'Potassium sulfate'),
}
T.update({f'substance.trtr.{name}': words for name, words in SUBSTANCES.items()})
REACTIONS = {
    'pitchblende_leaching': ('硫酸和软锰矿把沥青铀矿溶成了黄绿的液', 'Sulfuric acid and pyrolusite drew the pitchblende into a yellow-green liquor'),
    'carnotite_leaching': ('硫酸溶开了钾钒铀矿，五氧化二钒沉了下来', 'Sulfuric acid opened the carnotite and left vanadium pentoxide'),
    'yellowcake_precipitation': ('氨水让铀沉成了黄饼', 'Ammonia brought the uranium down as yellowcake'),
    'manganese_coprecipitation': ('锰也跟着沉了下来', 'The manganese came down as well'),
    'yellowcake_dissolution': ('黄饼重新溶在硫酸里', 'The yellowcake went back into sulfuric acid'),
    'manganese_dissolution': ('氢氧化锰溶在硫酸里', 'The manganese hydroxide dissolved in sulfuric acid'),
    'uranium_peroxide_precipitation': ('过氧化氢只让铀沉下来，别的都留在水里', 'Peroxide brought down the uranium alone and left the rest in the water'),
    'diuranate_calcination': ('黄饼烧成了橙红的三氧化铀', 'The yellowcake burned to orange uranium trioxide'),
    'uranium_peroxide_calcination': ('过氧化铀烧成了三氧化铀', 'The peroxide burned to uranium trioxide'),
    'uranium_trioxide_reduction': ('氢气把三氧化铀还原成黑褐的二氧化铀', 'Hydrogen turned the trioxide to dark brown dioxide'),
    'uranium_metal_reduction': ('镁把二氧化铀还原成了金属', 'Magnesium reduced the dioxide to the metal'),
    'radium_metathesis': ('煮沸的纯碱液把硫酸钡换成了碳酸钡，镭跟着它', 'Boiling soda turned the barium sulfate to carbonate, and the radium with it'),
    'radium_dissolution': ('盐酸溶开了含镭的碳酸钡', 'Hydrochloric acid dissolved the radium-bearing carbonate'),
    'zinc_sulfide_precipitation': ('硫化钠让锌沉成了雪白的硫化锌', 'Sodium sulfide brought the zinc down as snow-white sulfide'),
    'graphite_purification': ('热氯气把石墨里的硼带走了', 'Hot chlorine carried the boron out of the graphite'),
}
T.update({f'reaction.trtr.{name}': words for name, words in REACTIONS.items()})

# ---- prices: uranium was a glass colour worth little; radium was the dearest thing there was
write('data/trtr/trtr/economy/nuclear.json', {'values': {
    '~~U': {'0': 0.15}, '~radium_barium_chloride': {'0': 40}, 'trtr:pitchblende_float': {'0': 0.6}, 'trtr:developed_plate': {'0': 0.5},
    # what comes out of the cells and the pile: an hour of 60 kW, a minute of a reactor
    'trtr:heavy_water_flask': {'0': 30}, 'trtr:phosphorus_tracer': {'0': 12}, 'trtr:uranium_rod': {'0': 2}}})

# ---- advancements: a page of their own
def node(name, icon, parent, words, text, criteria=None):
    identifier = f'nuclear/{name}'
    value = {'display': {'icon': {'id': ident(icon)}, 'title': {'translate': f'advancement.trtr.nuclear.{name}'},
                         'description': {'translate': f'advancement.trtr.nuclear.{name}.desc'}, 'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False},
             'criteria': {'done': criteria or {'trigger': 'trtr:milestone', 'conditions': {'id': identifier}}}, 'requirements': [['done']]}
    if parent:
        value = {'parent': f'trtr:trtr/nuclear/{parent}', **value}
    else:
        value['display']['background'] = 'minecraft:textures/block/cyan_terracotta.png'
    write(f'data/trtr/advancement/trtr/{identifier}.json', value)
    T[f'advancement.trtr.nuclear.{name}'] = words
    T[f'advancement.trtr.nuclear.{name}.desc'] = text


def holds(*items):
    return {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': [ident(item) for item in items]}]}}


node('root', 'electroscope', None, ('放射性', 'Radioactivity'), ('做出金箔验电器，它看得见你看不见的东西', 'Make a gold-leaf electroscope: it sees what you cannot'), holds('electroscope'))
node('becquerel', 'developed_plate', 'root', ('黑纸挡不住', 'Through Black Paper'), ('把铀矿压在包着黑纸的干版上，冲洗出它的影子', 'Lay uranium ore on a wrapped plate and develop its shadow'))
node('radium', 'radium_salt', 'becquerel', ('一吨矿里的一撮', 'A Pinch from a Ton'), ('从浸过酸的矿渣里一次次重结晶，提出镭盐', 'Recrystallise the leached residue again and again until you hold radium salt'), holds('radium_salt'))
node('geiger', 'geiger_counter', 'radium', ('听得见', 'Audible'), ('做出盖革计数器', 'Make a Geiger counter'), holds('geiger_counter'))

# ==== the reactor (com.trtr.reactor)
for name, words in {
    'uranium_rod': ('铀棒', 'Uranium Rod'), 'uranium_pellets': ('二氧化铀芯块', 'Uranium Dioxide Pellets'), 'fuel_can': ('燃料铝罐', 'Fuel Can'),
    'metal_fuel_slug': ('金属铀燃料棒', 'Metal Fuel Slug'), 'oxide_fuel_slug': ('氧化铀燃料棒', 'Oxide Fuel Slug'), 'neutron_source': ('中子源', 'Neutron Source'),
    'heavy_water_flask': ('一瓶重水', 'Heavy Water Flask'), 'sulfur_capsule': ('硫样品管', 'Sulfur Capsule'), 'phosphorus_tracer': ('示踪磷', 'Phosphorus Tracer'),
}.items():
    item_model(name)
    T[f'item.trtr.{name}'] = words
shapeless('graphite_block', ['graphite_electrode'])
shaped('rod_channel', ['G', 'P', 'G'], {'G': 'nuclear_graphite', 'P': 'iron_pipe'}, count=2)
shaped('fuel_channel', ['PGP', 'GPG'], {'G': 'nuclear_graphite', 'P': 'iron_pipe'}, count=3)
write('data/trtr/recipe/fuel_canning.json', {'type': 'trtr:fuel_canning', 'category': 'misc'})
shaped('neutron_source', [' L ', 'RBR', 'RGR'], {'L': 'lead_sheet', 'R': 'radium_salt', 'B': 'borax', 'G': 'glass_tube'})
shapeless('sulfur_capsule', ['sulfur', 'fuel_can'])
shaped('heavy_water_tank', ['PFP', 'P P', 'PPP'], {'P': 'iron_plate', 'F': 'heavy_water_flask'})
shaped('heavy_water_cell', ['IPI', 'EEE', 'BFB'], {'I': 'iron_plate', 'P': 'iron_pipe', 'E': 'water_electrolyser', 'B': 'busbar', 'F': 'machine_frame'})
shaped('rod_drive', ['PSP', 'NMN', ' F '], {'P': 'iron_plate', 'S': 'solenoid', 'N': 'cut_gear', 'M': 'steel_shaft', 'F': 'machine_frame'})
shaped('pile_circulator', ['PVP', 'VMV', 'PFP'], {'P': 'iron_plate', 'V': 'iron_pipe', 'M': 'electric_motor', 'F': 'machine_frame'})
shaped('pile_console', ['GTG', 'SRS', 'PFP'], {'G': 'pressure_gauge', 'T': 'geiger_tube', 'S': 'solenoid', 'R': 'current_relay', 'P': 'iron_plate', 'F': 'machine_frame'})
shaped('fuel_rack', ['A A', 'AAA', 'A A'], {'A': 'angle_iron'})
shaped('fuel_cask', ['PLP', 'LCL', 'PLP'], {'P': 'iron_plate', 'L': 'lead_sheet', 'C': 'reinforced_concrete'})
for recipe, ingredient in {'graphite_block': 'graphite_electrode', 'rod_channel': 'nuclear_graphite', 'fuel_channel': 'nuclear_graphite', 'neutron_source': 'radium_salt',
                           'sulfur_capsule': 'fuel_can', 'heavy_water_tank': 'heavy_water_flask', 'heavy_water_cell': 'water_electrolyser', 'rod_drive': 'rod_channel',
                           'pile_circulator': 'fuel_channel', 'pile_console': 'fuel_channel', 'fuel_rack': 'fuel_channel', 'fuel_cask': 'fuel_rack'}.items():
    unlock(recipe, ingredient)

# ---- the pile: machined graphite; the channels show their holes, and the slugs in them
for name in ('graphite_block', 'nuclear_graphite'):
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    write_variants(name, {'': apply(name)})
    block_item_model(name)
write('assets/trtr/models/block/rod_channel.json', {'parent': 'minecraft:block/cube_column', 'textures': {'end': 'trtr:block/rod_channel_end', 'side': 'trtr:block/nuclear_graphite'}})
write_variants('rod_channel', {'': apply('rod_channel')})
block_item_model('rod_channel')
for fill in range(3):
    write(f'assets/trtr/models/block/fuel_channel_{fill}.json', {'parent': 'minecraft:block/cube', 'textures': {
        **{side: 'trtr:block/nuclear_graphite' for side in ('up', 'down', 'east', 'west')}, 'particle': 'trtr:block/nuclear_graphite',
        'north': f'trtr:block/fuel_channel_{fill}', 'south': f'trtr:block/fuel_channel_{fill}'}})
write_variants('fuel_channel', {f'axis={axis},fill={fill}': apply(f'fuel_channel_{fill}', y=turn) for axis, turn in (('z', 0), ('x', 90)) for fill in range(3)})
block_item_model('fuel_channel', 'fuel_channel_0')

tank = Model('fire/boiler_plate')
tank.box(0, 0, 0, 16, 1, 16, 'fire/cast_iron').box(0, 15, 0, 16, 16, 16, 'fire/cast_iron')
tank.box(1, 1, 1, 15, 15, 15, 'fire/boiler_plate', hide='ud')
for x in (0, 14.5):
    for z in (0, 14.5):
        tank.box(x, 1, z, x + 1.5, 15, z + 1.5, 'trim:steel', hide='ud')
for at in (4.5, 10.5):
    tank.box(0.5, at, 0.5, 15.5, at + 1, 15.5, 'trim:brass', hide='ud')
tank.box(6, 6, 0.6, 10, 9.5, 1, 'trim:enamel', hide='s', n='fit:sight_glass')
tank.write('heavy_water_tank')
write_variants('heavy_water_tank', {'': apply('heavy_water_tank')})
block_item_model('heavy_water_tank')


def rod_drive(raised):
    """A winding frame over the hole; the rod stands out of it as far as it has been drawn."""
    m = Model('fire/boiler_plate')
    m.box(2, 0, 2, 14, 1.5, 14, 'fire/cast_iron')
    for x in (3, 11.5):
        m.box(x, 1.5, 5, x + 1.5, 9, 11, 'fire/cast_iron_ribbed', hide='d')
    m.cyl('x', 5.5, 8, 2.6, 4.5, 11.5, 'trim:copper').cyl('x', 5.5, 8, 0.7, 2.25, 13.75, 'trim:steel')
    m.gear('x', 5.5, 8, 2.8, 12.6, 13.6, 'trim:brass')
    m.box(4, 1.5, 11.5, 9, 6, 13.75, 'trim:paint', hide='d').box(5, 3, 13.75, 8, 5, 14, 'trim:enamel', hide='n', s='fit:gauge')
    height = (0, 2, 4.5, 7)[raised]
    if height:
        m.cyl('y', 8, 8, 0.9, 9, 9 + height, 'trim:steel').cyl('y', 8, 8, 1.4, 8, 9, 'trim:black')
    return m


for raised in range(4):
    rod_drive(raised).write(f'rod_drive_{raised}')
facing_states('rod_drive', {f'raised={raised}': f'rod_drive_{raised}' for raised in range(4)})
block_item_model('rod_drive', 'rod_drive_2')


def circulator(run=False):
    """A steel volute with a wide duct in front (towards the pile or the boiler, it is the same all round) and the motor behind."""
    m = Model('fire/boiler_plate')
    m.box(0, 0, 0, 16, 1.5, 16, 'fire/cast_iron')
    m.cyl('z', 8, 8.5, 6.8, 3, 10, 'fire/boiler_plate')
    m.tube('z', 8, 8.5, 5, 1, 0, 3, 'trim:steel')
    m.wheel('z', 8, 8.5, 3.9, 1.2, 2.2, 'trim:brass', rim=0.6, hub=1.1, arm=1, n=8)
    m.cyl('z', 8, 8.5, 3.6, 10, 15.5, 'trim:copper', cap='fire/cylinder_head', fit=True)
    m.box(4, 1.5, 4, 12, 3, 9, 'fire/cast_iron', hide='d').box(11, 12.5, 4, 15, 16, 9, 'trim:steel')
    return m


circulator().write('pile_circulator')
Model.spinning = True
circulator(True).write('pile_circulator_running')
Model.spinning = False
facing_states('pile_circulator', {'running=false': 'pile_circulator', 'running=true': 'pile_circulator_running'})
block_item_model('pile_circulator')


def console(run=False):
    """A desk with a sloping face: a knob on each side, three dials between them, a red mushroom button and a row of lamps."""
    m = Model('fire/boiler_plate')
    m.box(0, 0, 4, 16, 8, 16, 'fire/boiler_plate').box(0, 8, 9, 16, 15, 16, 'fire/boiler_plate', hide='d')
    m.box(0, 8, 2, 16, 9, 9, 'trim:oak')
    for i, x in enumerate((5.25, 7.25, 9.25)):
        m.box(x, 11, 8.6, x + 1.75, 12.75, 9, 'trim:enamel', hide='s', n='fit:gauge')
    m.box(6, 9.5, 8.7, 10, 10.5, 9, 'trim:black', hide='s')
    for i in range(4):
        m.box(6.3 + i, 9.7, 8.5, 6.9 + i, 10.3, 8.7, 'trim:flame' if run else 'trim:glass', hide='s', glow=run)
    for x in (13, 3):
        m.cyl('z', x, 11.5, 1.3, 8, 9, 'trim:black', cap='fit:handwheel').box(x - 0.2, 11.5, 7.8, x + 0.2, 12.7, 8, 'trim:enamel')
    m.cyl('y', 8, 5.5, 1.2, 9, 9.6, 'trim:black').cyl('y', 8, 5.5, 1.5, 9.6, 10.4, 'trim:paint')
    return m


console().write('pile_console')
console(True).write('pile_console_running')
facing_states('pile_console', {'running=false': 'pile_console', 'running=true': 'pile_console_running'})
block_item_model('pile_console')


def heavy_cell(run=False):
    """Three closed iron cells in a row under two gas mains, a glass on the last of them."""
    m = Model('fire/boiler_plate')
    m.box(0, 0, 1, 16, 1.5, 15, 'fire/cast_iron')
    for x in (3, 8, 13):
        m.cyl('y', x, 8, 2.4, 1.5, 11, 'fire/boiler_plate', cap='trim:steel').cyl('y', x, 8, 0.5, 11, 13.5, 'trim:copper')
    m.box(0, 13, 7.2, 16, 14.4, 8.6, 'trim:copper')
    m.box(1, 11, 3, 15, 11.8, 4, 'trim:brass').box(1, 11, 12, 15, 11.8, 13, 'trim:lead')
    m.box(12, 3.5, 5.2, 14, 9, 5.7, 'trim:glass', hide='s', n='fit:water' if run else 'trim:glass')
    return m


heavy_cell().write('heavy_water_cell')
heavy_cell(True).write('heavy_water_cell_running')
facing_states('heavy_water_cell', {'running=false': 'heavy_water_cell', 'running=true': 'heavy_water_cell_running'})
block_item_model('heavy_water_cell')


def rack(fill, glow):
    """An open frame of angle iron with the slugs hanging in rows; fresh ones shine blue under water."""
    m = Model('fire/wrought_iron')
    for x in (0, 14.5):
        for z in (0, 14.5):
            m.box(x, 0, z, x + 1.5, 15, z + 1.5, 'trim:steel')
    for y in (1, 13):
        m.box(1.5, y, 0.25, 14.5, y + 1, 1.25, 'trim:steel', hide='ew').box(1.5, y, 14.75, 14.5, y + 1, 15.75, 'trim:steel', hide='ew')
        m.box(0.25, y, 1.5, 1.25, y + 1, 14.5, 'trim:steel', hide='ns').box(14.75, y, 1.5, 15.75, y + 1, 14.5, 'trim:steel', hide='ns')
        m.box(1.25, y + 0.25, 5, 14.75, y + 0.75, 5.75, 'trim:cast').box(1.25, y + 0.25, 10.25, 14.75, y + 0.75, 11, 'trim:cast')
    for i, (x, z) in enumerate([(x, z) for z in (3.5, 8, 12.5) for x in (3.5, 8, 12.5)]):
        if i < (0, 4, 9)[fill]:
            m.box(x - 1, 2, z - 1, x + 1, 13, z + 1, 'fuel_glow' if glow else 'trim:enamel', glow=glow)
    return m


for fill in range(3):
    for glow in (False, True):
        rack(fill, glow).write(f'fuel_rack_{fill}{"_glow" if glow else ""}')
facing_states('fuel_rack', {f'fill={fill},glow={str(glow).lower()},lit={lit},waterlogged={wet}': f'fuel_rack_{fill}{"_glow" if glow else ""}'
                            for fill in range(3) for glow in (False, True) for lit in ('false', 'true') for wet in ('false', 'true')})
block_item_model('fuel_rack', 'fuel_rack_1')
cask = Model('fuel_cask')
cask.cyl('y', 8, 8, 7, 0, 15, 'fuel_cask', cap='fire/cylinder_head', fit=True)
for y in (2, 12):
    cask.cyl('y', 8, 8, 7.4, y, y + 1.25, 'trim:steel')
cask.cyl('y', 8, 8, 4.5, 15, 16, 'trim:cast', cap='fire/cylinder_head', fit=True)
for z, hidden in ((0.6, 's'), (14.4, 'n')):
    cask.box(5.5, 4.75, z, 10.5, 9.75, z + 1, 'fuel_cask', hide=hidden, **{'n' if hidden == 's' else 's': ('fuel_cask_label', [0, 0, 16, 16])})
for x in (0.25, 13.75):
    cask.box(x, 8, 7, x + 2, 10, 9, 'trim:steel')
cask.write('fuel_cask')
facing_states('fuel_cask', {f'fill={fill},glow={glow},lit={lit},waterlogged={wet}': 'fuel_cask' for fill in range(3) for glow in ('false', 'true')
                            for lit in ('false', 'true') for wet in ('false', 'true')})
block_item_model('fuel_cask')

PILE = ['graphite_block', 'nuclear_graphite', 'rod_channel', 'fuel_channel', 'heavy_water_tank']
MACHINES = ['rod_drive', 'pile_circulator', 'pile_console', 'heavy_water_cell', 'fuel_rack', 'fuel_cask']
for name in PILE + MACHINES[:5]:
    drops_self(name)
write('data/trtr/loot_table/blocks/fuel_cask.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:fuel_cask', 'functions': [
    {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:cask_load']}]}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in PILE + MACHINES], 'minecraft')
tag('block', 'pile', [f'trtr:{name}' for name in PILE])
tag('block', 'shielding/graphite', [f'trtr:{name}' for name in PILE])
tag('block', 'liquid_ports', ['trtr:heavy_water_cell'])
T.update({f'block.trtr.{name}': words for name, words in {
    'graphite_block': ('石墨块', 'Graphite Block'), 'nuclear_graphite': ('反应堆级石墨', 'Reactor-grade Graphite'), 'rod_channel': ('控制棒孔道', 'Control Rod Channel'),
    'fuel_channel': ('燃料孔道', 'Fuel Channel'), 'heavy_water_tank': ('重水箱', 'Heavy Water Tank'), 'rod_drive': ('控制棒传动', 'Control Rod Drive'),
    'pile_circulator': ('冷却风机', 'Gas Circulator'), 'pile_console': ('反应堆控制台', 'Reactor Console'), 'heavy_water_cell': ('重水电解槽', 'Heavy Water Cell'),
    'fuel_rack': ('燃料水池架', 'Fuel Pond Rack'), 'fuel_cask': ('燃料干贮罐', 'Dry Fuel Cask')}.items()})
T.update({
    'tooltip.trtr.uranium_rod': ('和一只铝罐合成燃料棒', 'With one can it makes a fuel slug'),
    'tooltip.trtr.uranium_pellets': ('和一只铝罐合成燃料棒。料里混着锰的，堆点不着', 'With one can it makes a fuel slug. If the powder carried manganese, no pile will run on it'),
    'tooltip.trtr.fuel_can': ('铝几乎不吃中子', 'Aluminium hardly takes any neutrons'),
    'tooltip.trtr.metal_fuel_slug': ('从燃料孔道的孔口推进去。金属铀密，七格见方的堆就够', 'Push it into the mouth of a fuel channel. Metal is dense: a pile seven blocks across is enough'),
    'tooltip.trtr.oxide_fuel_slug': ('从燃料孔道的孔口推进去。氧化物没有金属密，堆要九格见方上下', 'Push it into the mouth of a fuel channel. Oxide is less dense: the pile must be some nine blocks across'),
    'tooltip.trtr.slug.burned': ('烧了 %s%%', '%s%% burned'), 'tooltip.trtr.slug.hot': ('强放射性：别拿在手上，放回水里', 'Fiercely radioactive: do not hold it, put it back under water'),
    'tooltip.trtr.slug.inspected': ('照过相，焊口是严的', 'Radiographed: the weld is tight'), 'tooltip.trtr.slug.burst': ('包壳破了，会漏', 'The can has burst and leaks'),
    'tooltip.trtr.neutron_source': ('镭打在硼上放出中子。装进控制台：没有它，起堆时计数管是瞎的', 'Radium on boron gives off neutrons. Fit it to the console: without it the counters are blind when you start'),
    'tooltip.trtr.heavy_water_flask': ('慢化中子最省的东西，一瓶装一格重水箱', 'The thriftiest moderator there is: one flask fills one tank'),
    'tooltip.trtr.sulfur_capsule': ('放进运转着的反应堆控制台，照够了变成示踪磷', 'Put it in the console of a running pile; when it has had enough it is a phosphorus tracer'),
    'tooltip.trtr.phosphorus_tracer': ('浇在庄稼上，看它吸走了什么、地里缺什么。两星期（十四分钟）弱一半', 'Water a crop with it to see what it takes up and what the soil lacks. Half gone in a fortnight (fourteen minutes)'),
    'tooltip.trtr.phosphorus_tracer.left': ('还剩 %s%%', '%s%% left'),
    'tooltip.trtr.graphite_block': ('电极石墨：里面的硼吃中子，用它砌的堆多大都点不着。装进管式炉通氯提纯', 'Electrode graphite: the boron in it eats neutrons, and a pile of it never starts, however large. Purify it with chlorine in the tube furnace'),
    'tooltip.trtr.nuclear_graphite': ('不含硼：砌反应堆，也能砌屏蔽的里层', 'Free of boron: for building the pile'),
    'tooltip.trtr.rod_channel': ('竖着的孔，一列从上到下连着，顶上架控制棒传动', 'The hole runs upright: stack a full column and set a rod drive on top'),
    'tooltip.trtr.fuel_channel': ('横着的孔，朝放下时面对的方向；每格四根燃料棒。孔道之间隔一格石墨最好', 'The hole runs level, the way you face when placing it; four slugs a block. One block of graphite between channels is best'),
    'tooltip.trtr.heavy_water_tank': ('可以代替石墨砌堆，四格见方就够', 'Stands in for graphite: a pile four blocks across is enough'),
    'tooltip.trtr.rod_drive': ('架在控制棒孔道顶上。要电，也要红石信号准它提；断了哪一样，棒都自己落下', 'Goes on top of a rod channel. It needs current and a redstone signal to lift; lose either and the rod falls'),
    'tooltip.trtr.pile_circulator': ('一面贴堆、一面贴水管锅炉，把热送过去；不贴锅炉就把热气吹到外面。红石信号让它停', 'One side to the pile, one to a boiler, it carries the heat across; without a boiler it blows the hot gas away. A redstone signal stops it'),
    'tooltip.trtr.pile_console': ('放在堆的十格以内。点右边的钮调高功率，左边调低，中间看详情；潜行右键紧急停堆，再按一次复位', 'Within ten blocks of the pile. Click the right knob to raise the power, the left to lower it, the middle for details; sneak-use to shut down, again to reset'),
    'tooltip.trtr.heavy_water_cell': ('接直流电和清水。氢从左手边跑掉，氧从右手边；攒满一瓶空手取', 'Takes direct current and clean water. Hydrogen leaves on the left, oxygen on the right; take each full flask with an empty hand'),
    'tooltip.trtr.fuel_rack': ('沉在水里，上面留三格水。空手右键把泡够一百天的燃料挪进旁边的干贮罐', 'Sink it with three blocks of water above. Empty-handed use moves fuel that has cooled a hundred days into a cask beside it'),
    'tooltip.trtr.fuel_cask': ('只收泡够一百天（一百分钟）的燃料。连着里面的东西一起搬，埋进深处的岩石里', 'Takes only fuel that has cooled a hundred days (a hundred minutes). It is carried with its load; bury it deep in rock'),
    'message.trtr.fuel_channel': ('这一排 %s / %s 根，平均烧了 %s%%', 'This row: %s of %s slugs, %s%% burned on average'),
    'message.trtr.fuel_channel.mouth': ('从孔口那一面推进去', 'Push it in at the mouth of the hole'),
    'message.trtr.rod_drive': ('控制棒提起 %s%%，孔道深 %s 格', 'Rod drawn %s%%, channel %s blocks deep'),
    'message.trtr.rod_drive.dropped': ('没有电或没有红石信号：控制棒落着（提起 %s%%，孔道深 %s 格）', 'No current or no redstone signal: the rod is down (drawn %s%%, channel %s blocks deep)'),
    'message.trtr.rod_drive.no_channel': ('下面没有控制棒孔道（%s%%，%s 格）', 'There is no rod channel under it (%s%%, %s blocks)'),
    'message.trtr.circulator': ('转速 %s%%，往锅炉送 %s kW', 'Running at %s%%, %s kW to the boiler'), 'message.trtr.circulator.open': ('转速 %s%%，往外面吹走 %s kW：没贴着锅炉', 'Running at %s%%, blowing %s kW away: no boiler beside it'),
    'message.trtr.fuel_rack.empty': ('%s / %s 根，都没烧过', '%s of %s slugs, all fresh'), 'message.trtr.fuel_rack': ('%s / %s 根，最新的还要泡 %s 天（分钟）', '%s of %s slugs; the newest needs %s more days (minutes)'),
    'message.trtr.fuel_rack.cool': ('%s / %s 根，都凉透了，可以进干贮罐', '%s of %s slugs, all cool enough for a cask'),
    'message.trtr.fuel_rack.dry': ('%s / %s 根，没泡在水里！热的燃料会烧破包壳（还要泡 %s 天）', '%s of %s slugs, out of the water! Hot fuel will burst its cans (%s more days to go)'),
    'message.trtr.fuel_rack.moved': ('挪了 %s 根进干贮罐', 'Moved %s slugs into the cask'),
    'message.trtr.fuel_cask': ('%s / %s 根，一米外 %s', '%s of %s slugs; %s at one metre'), 'message.trtr.fuel_cask.hot': ('还太热，要在水里再泡 %s 天（分钟）', 'Still too hot: %s more days (minutes) under water'),
    'message.trtr.heavy_water_cell': ('重水攒到 %s%%，槽里有水 %s mB', 'Heavy water %s%% of a flask; %s mB of water in the cells'),
    'message.trtr.pile.none': ('%s 格以内没有燃料孔道', 'No fuel channel within %s blocks'), 'message.trtr.pile.no_current': ('控制台没有电：控制棒都放下了', 'The console has no current: all rods are down'),
    'message.trtr.pile.running': ('定值 %s · 功率 %s · 燃料 %s K · 控制棒提起 %s%%', 'Set %s · power %s · fuel %s K · rods drawn %s%%'),
    'message.trtr.pile.tripped': ('已停堆（定值 %s）· 功率 %s · 燃料 %s K · 控制棒提起 %s%%', 'Shut down (set %s) · power %s · fuel %s K · rods drawn %s%%'),
    'message.trtr.pile.blind': ('数不到中子', 'no neutrons counted'), 'message.trtr.pile.period': (' · 每 %s 秒涨到 2.7 倍', ' · up 2.7 times every %s s'),
    'message.trtr.pile.trip.hand': (' · 手按的停堆', ' · by hand'), 'message.trtr.pile.trip.hot': (' · 燃料过热，自动停堆', ' · tripped: fuel too hot'),
    'message.trtr.pile.trip.fast': (' · 功率涨得太快，自动停堆', ' · tripped: power rising too fast'), 'message.trtr.pile.trip.high': (' · 功率冲过定值，自动停堆', ' · tripped: power over the set point'),
    'message.trtr.pile.lattice': ('堆 %s×%s×%s 格，燃料 %s / %s 根；控制棒全提起时每个中子生 %s 个', 'Pile %s×%s×%s, %s of %s slugs; with all rods out each neutron makes %s'),
    'message.trtr.pile.verdict.fine': ('过了一：能自己烧下去', 'Above one: it sustains itself'), 'message.trtr.pile.verdict.no_fuel': ('还没有燃料', 'There is no fuel in it yet'),
    'message.trtr.pile.verdict.dirty_fuel': ('不到一：燃料里有杂质在吃中子，回去用过氧化氢提纯', 'Below one: something in the fuel eats neutrons. Purify the uranium with peroxide'),
    'message.trtr.pile.verdict.dirty_graphite': ('不到一：石墨里有硼在吃中子，用通氯提纯过的石墨', 'Below one: boron in the graphite eats neutrons. Use graphite purified with chlorine'),
    'message.trtr.pile.verdict.too_small': ('不到一：堆太小，中子从表面漏光了，砌大一圈', 'Below one: too small, the neutrons leak away through the surface. Build it larger'),
    'message.trtr.pile.verdict.too_dense': ('不到一：孔道太密，中子没慢下来就被吃了，孔道之间多隔石墨', 'Below one: the channels are too close and neutrons are caught before they slow down. Put more graphite between them'),
    'message.trtr.pile.verdict.too_sparse': ('不到一：孔道太稀，中子在石墨里走丢了，多打几排孔道、装满燃料', 'Below one: the channels are too few and neutrons are lost in the graphite. Add rows and fill them'),
    'message.trtr.pile.rods': ('%s 台控制棒全插下去压得住（扣掉 %s）', '%s rod drives can hold it down (worth %s)'),
    'message.trtr.pile.few_rods': ('控制棒不够：%s 台一共只能扣掉 %s，停不住，先别起堆', 'Too few rods: %s drives are worth only %s and cannot hold it. Do not start'),
    'message.trtr.pile.xenon': ('氙吃掉了 %s，过几分钟自己衰变掉', 'Xenon takes %s of it, and decays by itself in some minutes'),
    'message.trtr.pile.no_source': ('没有中子源：起堆时看不见它涨', 'No neutron source: you will not see it rise when you start'),
    'message.trtr.pile.source_in': ('中子源装上了，计数管有数了', 'The source is in and the counters come alive'), 'message.trtr.pile.sample_in': ('样品管吹进堆里了，照够了会自己弹出来', 'The capsule is blown into the pile; it will pop out when it has had enough'),
    'message.trtr.tracer': ('%s吸走的：氮 %s / %s，磷 %s / %s，钾 %s / %s（地里有的 / 它要的）。%s', '%s takes up: N %s / %s, P %s / %s, K %s / %s (in the soil / wanted). %s'),
    'message.trtr.tracer.lacks.nothing': ('什么也不缺', 'Nothing is lacking'), 'message.trtr.tracer.lacks.n': ('最缺氮', 'Nitrogen is shortest'),
    'message.trtr.tracer.lacks.p': ('最缺磷', 'Phosphorus is shortest'), 'message.trtr.tracer.lacks.k': ('最缺钾', 'Potassium is shortest'),
    'message.trtr.tracer.decayed': ('放得太久，已经量不出来了', 'Kept too long: there is nothing left to measure'),
    'message.trtr.radiograph.slugs': ('底片上有 %s 根的焊口不严，挑了出来，里面的铀还能用', 'The plate shows %s bad welds; those are taken out and their uranium saved'),
    'message.trtr.radiograph.slugs_sound': ('每一根的焊口都严', 'Every weld is tight'),
    'message.trtr.operator_trip': ('%s：反应堆自己停了，等它凉下来我再开', '%s: the pile has tripped. I will start it again when it has cooled'),
    'message.trtr.operator_no_fuel': ('%s：有燃料烧到头了，仓库里没有新的燃料棒', '%s: some of the fuel is spent and there are no fresh slugs in the store'),
    'profession.trtr.reactor_operator': ('反应堆值班员', 'Reactor Operator'), 'profession.trtr.health_physicist': ('剂量员', 'Health Physicist'),
})
T.update({
    'compat.trtr.category.nuclear': ('放射性与核燃料', 'Radioactivity and Nuclear Fuel'),
    'compat.trtr.cond.portioning': ('整堆单独放进合成格，有多少料分多少份', 'Put the whole heap in the grid by itself; it is shared out into as many as it holds'),
    'compat.trtr.cond.graphite_purification': ('管式炉里通氯气，带走硼', 'Chlorine over it in the tube furnace carries off the boron'),
    'compat.trtr.cond.canning': ('合成格里装罐，料里的杂质一起封进去', 'Canned in the grid; whatever impurity the uranium holds goes in with it'),
    'compat.trtr.cond.irradiation': ('放进运转着的反应堆控制台：一兆瓦的堆照一分钟', 'In the console of a running pile: a minute at one megawatt'),
    'compat.trtr.cond.heavy_water': ('重水电解槽，直流 60 kW 一刻钟', 'In the heavy water cell, a quarter of an hour at 60 kW of direct current'),
})
node('critical', 'fuel_channel', 'geiger', ('自己烧下去', 'It Goes On by Itself'), ('让一座石墨堆临界', 'Bring a pile to criticality'))
node('electricity', 'pile_console', 'critical', ('核电', 'Nuclear Electricity'), ('让反应堆的热带动发电机', 'Drive a generator with the heat of the pile'))
node('storage', 'fuel_cask', 'electricity', ('交给岩石', 'Given to the Rock'), ('把凉透的燃料装进干贮罐', 'Load cooled fuel into a dry cask'))

lang(T)
print('Nuclear data generated.')

"""Radioactivity and nuclear power (docs/045; com.trtr.radiation, com.trtr.reactor): uranium ore, radium, instruments,
fuel, the graphite pile, spent fuel. Recipes, models, loot, tags, deposits, prices, advancements, translations."""
from model_kit.fire import Model, facing_states
from model_kit.states import FACING_ANY, apply, write_variants
from model_kit.world import block_model, cuboid
from trtr_gen import WATER_PAIL, block_item_model, drops_self, ident, item_model, lang, shaped, shapeless, tag, unlock, write


def substance(name, mol, share=0.9):
    """An ingredient known by what it is made of (radiation.SubstanceIngredient)."""
    return {'type': 'trtr:substance', 'substance': name, 'mol': mol, 'share': share}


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
shapeless('photographic_plate', ['minecraft:glass_pane', 'minecraft:glass_pane', substance('silver_nitrate', 0.1), 'salt', 'scraped_hide', 'minecraft:paper'], count=4)
shapeless('film_badge', ['photographic_plate', 'lead_sheet', 'iron_nails'])
shaped('electroscope', ['B', 'N', 'G'], {'B': 'brass_fitting', 'N': 'minecraft:gold_nugget', 'G': 'glass_flask'})
shaped('scintillation_screen', ['L', 'Z', 'B'], {'L': 'glass_lens', 'Z': substance('sphalerite', 0.2), 'B': 'brass_fitting'})
shaped('geiger_tube', [' W ', 'BGB'], {'W': substance('tungsten', 0.5), 'B': 'brass_fitting', 'G': 'glass_tube'}, count=2)
shaped('geiger_counter', ['TI', 'SP'], {'T': 'geiger_tube', 'I': 'iron_plate', 'S': 'solenoid', 'P': '#minecraft:planks'})
shaped('radiation_monitor', ['IGI', 'ITI', 'ISI'], {'I': 'iron_plate', 'G': 'minecraft:glass_pane', 'T': 'geiger_tube', 'S': 'solenoid'})
shapeless('radium_concentrate', ['radium_barium_chloride'] * 4 + [WATER_PAIL])
shapeless('radium_salt', ['radium_concentrate', WATER_PAIL, 'glass_flask'], count=4)
shaped('radium_tube', [' L ', 'RGR', 'RLR'], {'L': 'lead_sheet', 'R': 'radium_salt', 'G': 'glass_tube'})
shapeless('luminous_paint', ['radium_salt', substance('sphalerite', 0.2), 'pitch_glue'], count=8)
shapeless('luminous_plate', ['luminous_paint', 'iron_plate'], count=4)
shaped('gamma_gauge', ['LLL', 'LRT', ' I '], {'L': 'lead_sheet', 'R': '#trtr:sealed_sources', 'T': 'geiger_tube', 'I': 'iron_plate'})
shaped('lead_bricks', ['LL', 'LL'], {'L': 'lead_ingot'})
for recipe, ingredient in {'photographic_plate': 'silver_ingot', 'film_badge': 'photographic_plate', 'electroscope': 'brass_fitting', 'scintillation_screen': 'glass_lens',
                           'geiger_tube': 'glass_tube', 'geiger_counter': 'geiger_tube', 'radiation_monitor': 'geiger_tube',
                           'radium_concentrate': 'radium_barium_chloride', 'radium_salt': 'radium_concentrate', 'radium_tube': 'radium_salt',
                           'luminous_paint': 'radium_salt', 'luminous_plate': 'luminous_paint', 'gamma_gauge': 'radium_tube', 'lead_bricks': 'lead_ingot'}.items():
    unlock(recipe, ingredient)

# ---- blocks
write('assets/trtr/models/block/lead_bricks.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/lead_bricks'}})
write_variants('lead_bricks', {'': apply('lead_bricks')})
block_item_model('lead_bricks')


def electroscope(leaves):
    """A glass flask on a turned foot; a brass rod through the cork carries a ball above and two gold leaves inside."""
    model = Model('fire/trim', render='cutout')
    model.cyl('y', 8, 8, 3.5, 0, 1, 'trim:oak').cyl('y', 8, 8, 2.4, 1, 2, 'trim:dark_oak')
    model.tube('y', 8, 8, 4, 0.5, 2, 10.5, 'minecraft:block/glass', inner='minecraft:block/glass')
    model.cyl('y', 8, 8, 3.6, 2, 2.5, 'trim:glass').cyl('y', 8, 8, 2, 10.5, 12, 'trim:dark_oak')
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
    '~~U': {'0': 0.15}, '~radium_barium_chloride': {'8': 40}, 'trtr:pitchblende_float': {'0': 0.6}}})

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

lang(T)
print('Nuclear data generated.')

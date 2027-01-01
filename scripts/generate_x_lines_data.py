"""Overhead power lines (docs/041, com.trtr.grid): poles, lattice towers, bushings, coils of conductor, the oil circuit
breaker. Recipes, models, loot, tags, translations.

Where the wires are tied to the models is worked out in LineEnd.java: the insulators here have to end at those points.
"""
from model_kit.fire import Model, facing_states
from model_kit.states import apply, write_multipart
from trtr_gen import block_item_model, drops_self, lang, layered_item_model, shaped, tag, unlock, write

STEEL, WOOD, ARM = 'galvanised_steel', 'utility_pole', 'crossarm_timber'
PORCELAIN, PORCELAIN_TOP = 'overhead_wire_insulator', 'overhead_wire_insulator_top'
C = (8, 8, 8)

# ---- recipes
shaped('utility_pole', ['L', 'P', 'L'], {'L': '#minecraft:logs', 'P': '#trtr:materials/pitch'}, count=4)
unlock('utility_pole', 'porcelain_insulator')
shaped('pole_crossarm', ['PBP', ' L '], {'P': '#minecraft:planks', 'B': 'wrought_iron_bar', 'L': '#minecraft:logs'}, count=2)
unlock('pole_crossarm', 'porcelain_insulator')
shaped('lattice_mast', ['A A', ' A ', 'A A'], {'A': 'angle_iron'}, count=4)
unlock('lattice_mast', 'angle_iron')
shaped('tower_crossarm', ['AAA', 'A A', ' M '], {'A': 'angle_iron', 'M': 'lattice_mast'})
unlock('tower_crossarm', 'angle_iron')
shaped('line_bushing', ['C', 'N', 'P'], {'C': 'minecraft:copper_ingot', 'N': 'porcelain_insulator', 'P': 'iron_plate'}, count=2)
unlock('line_bushing', 'porcelain_insulator')
shaped('oil_circuit_breaker', ['NNN', 'CSC', 'PFP'], {'N': 'porcelain_insulator', 'C': 'minecraft:copper_ingot', 'S': 'knife_switch',
                                                      'P': 'iron_plate', 'F': 'machine_frame'})
unlock('oil_circuit_breaker', 'knife_switch')
write('data/trtr/recipe/coil_drawing.json', {'type': 'trtr:coil_drawing', 'category': 'misc'})  # CoilRecipe: carries the composition
write('data/trtr/trtr/economy/power_lines.json', {'routes': [
    {'id': 'conductor_coil', 'output': 'trtr:conductor_coil', 'count': 1, 'inputs': {'minecraft:copper_ingot': 1}, 'hours': 0.3, 'min_level': 8},
    {'id': 'steel_cored_coil', 'output': 'trtr:steel_cored_coil', 'count': 8, 'inputs': {'trtr:conductor_coil': 8, 'trtr:wire_rope': 1},
     'hours': 0.5, 'min_level': 8}]})


# ---- models. Arms run along x; the turned twin is the same thing 45 degrees round, for lines that run diagonally.
class Turned(Model):
    turn = None

    def box(self, *args, **kwargs):
        kwargs.setdefault('rot', self.turn)
        return super().box(*args, **kwargs)


def new(turned, particle, render='cutout'):
    model = Turned(particle, render)
    model.turn = ('y', -45, C) if turned else None
    return model


def pole_column(m, top):
    """A round pole as two crossed boxes; never turned, so that it goes on from the block below."""
    m.box(5, 0, 6, 11, top, 10, WOOD, rot=None, u='utility_pole_top', d='utility_pole_top')
    m.box(6, 0, 5, 10, top, 11, WOOD, rot=None, u='utility_pole_top', d='utility_pole_top')
    return m


def shed(m, x, y, z, wide, high, neck):
    """One porcelain insulator standing on y: a wide skirt under a narrow neck."""
    m.box(x - wide / 2, y, z - wide / 2, x + wide / 2, y + high * 0.55, z + wide / 2, PORCELAIN, u=PORCELAIN_TOP, d=PORCELAIN_TOP)
    m.box(x - neck / 2, y + high * 0.55, z - neck / 2, x + neck / 2, y + high, z + neck / 2, PORCELAIN, hide='d', u=PORCELAIN_TOP)


def pole_foot(m):
    for x0, z0, x1, z1 in ((3, 4, 5, 9), (11, 7, 13, 12), (4, 11, 9, 13), (7, 3, 12, 5)):  # stones tamped round the butt
        m.box(x0, 0, z0, x1, 1.5, z1, 'minecraft:block/cobblestone', rot=None)


pole = pole_column(Model(WOOD), 16)
pole.write('utility_pole')
foot = pole_column(Model(WOOD), 16)
pole_foot(foot)
foot.write('utility_pole_foot')


def pole_head(turned):
    m = pole_column(new(turned, WOOD), 15)
    m.box(6.5, 15, 6.5, 9.5, 16, 9.5, 'utility_pole_top', rot=None)
    m.box(7.5, 16, 7.5, 8.5, 25.5, 8.5, STEEL, hide='d').box(7, 25.5, 7, 9, 27, 9, 'trim:cast')  # the spike for the earth wire
    m.box(-10, 5, 6.5, 26, 8, 9.5, ARM, u=(ARM, [0, 0, 16, 3]))
    m.box(4.5, 4.6, 4.5, 11.5, 8.4, 11.5, STEEL)  # the strap round the pole
    for x0, x1, uv in ((-3, 5, [16, 0, 0, 16]), (11, 19, [0, 0, 16, 16])):  # flat iron braces
        m.box(x0, -2, 8, x1, 5, 8, 'crossarm_brace', only='ns', n=('crossarm_brace', [16 - uv[0], 0, 16 - uv[2], 16]), s=('crossarm_brace', uv))
    return m


def pole_layer(turned, layer):
    m = new(turned, PORCELAIN)
    for x in (-7, 23):
        shed(m, x, 8 + 3 * (layer - 1), 8, 5, 3, 2.6)
    return m


def braced(m, a, b, low, high, tex='lattice_bracing'):
    """Four faces of cross-braced angle iron between the legs."""
    whole = [0, 0, 16, 16]
    for z in (a, b):
        m.box(a, low, z, b, high, z, tex, only='ns', n=(tex, whole), s=(tex, whole))
    for x in (a, b):
        m.box(x, low, a, x, high, b, tex, only='ew', e=(tex, whole), w=(tex, whole))


def legs(m, a, b, low, high, w=1.4):
    for x in (a, b - w):
        for z in (a, b - w):
            m.box(x, low, z, x + w, high, z + w, STEEL)


def mast(foot=False):
    m = Model(STEEL, 'cutout')
    legs(m, 2, 14, 0, 16)
    braced(m, 2.3, 13.7, 0, 16)
    if foot:
        for x in (0.5, 10.5):
            for z in (0.5, 10.5):  # a concrete block under each leg
                m.box(x, 0, z, x + 5, 4, z + 5, 'cast_concrete')
    return m


mast().write('lattice_mast')
mast(True).write('lattice_mast_foot')


def tower_head(turned):
    m = mast()
    m.__class__, m.turn = Turned, ('y', -45, C) if turned else None
    m.box(3, 15, 3, 13, 16.2, 13, STEEL, rot=None)
    legs(m, 5.5, 10.5, 16.2, 28, 1.1)
    braced(m, 5.7, 10.3, 16.2, 28)
    m.box(5.2, 27.6, 5.2, 10.8, 28.6, 10.8, STEEL)
    m.box(7.3, 28.6, 7.3, 8.7, 31, 8.7, STEEL).box(6.8, 31, 6.8, 9.2, 32, 9.2, 'trim:cast')
    for z in (5.4, 9.6):  # the long arm: two trusses side by side
        m.box(-16, 3, z, 32, 3.9, z + 1, STEEL).box(-16, 6.1, z, 32, 7, z + 1, STEEL)
    for z in (6, 10):
        m.box(-16, 3.9, z, 32, 6.1, z, 'lattice_truss', only='ns', n=('lattice_truss', [0, 0, 16, 4]), s=('lattice_truss', [0, 0, 16, 4]))
    for x in (-16, 31):
        m.box(x, 3, 6.4, x + 1, 7, 9.6, STEEL)
    for x in (-14, 28):
        m.box(x, 2.9, 7, x + 2, 3.9, 9, 'trim:cast')
    m.box(8, 26, 6.6, 23, 27.2, 9.4, STEEL).box(20, 25.9, 7, 22, 26.4, 9, 'trim:cast')  # the short arm on top
    return m


def tower_layer(turned, layer):
    m = new(turned, PORCELAIN)
    for x, y in ((-13, 3), (29, 3), (21, 26)):
        shed(m, x, y - 2 * layer, 8, 5, 2, 1.8)
    return m


def bushing(length=None):
    """Pointing up. length: the brass cap on top of so many sheds, alone; otherwise the foot."""
    m = Model(STEEL)
    if length is None:
        m.box(4, 0, 4, 12, 1, 12, STEEL).box(5.5, 1, 5.5, 10.5, 1.6, 10.5, 'trim:cast', hide='d')
        for x in (4.5, 10.5):
            for z in (4.5, 10.5):
                m.box(x, 1, z, x + 1, 1.5, z + 1, 'fit:bolt', hide='d')
    else:
        y = 1.5 + 1.4 * length
        m.box(6.8, y, 6.8, 9.2, y + 1, 9.2, 'trim:brass').box(5.8, y + 1, 5.8, 10.2, y + 1.5, 10.2, 'trim:brass').box(7.3, y + 1.5, 7.3, 8.7, y + 2.2, 8.7, 'trim:copper')
    return m


def bushing_shed(layer):
    m = new(False, PORCELAIN)
    shed(m, 8, 1.5 + 1.4 * (layer - 1), 8, 5.4, 1.4, 3.2)
    return m


# ---- block states: base, then one part for every layer of insulators
for name in ('utility_pole', 'lattice_mast'):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'foot=false': apply(name), 'foot=true': apply(f'{name}_foot')}})
    block_item_model(name, f'{name}_foot')
for name, head, layer, layers in (('pole_crossarm', pole_head, pole_layer, 3), ('tower_crossarm', tower_head, tower_layer, 8)):
    for turned in (False, True):
        head(turned).write(name + '_turned' * turned)
        for k in range(1, layers + 1):
            layer(turned, k).write(f'{name}_insulator_{k}' + '_turned' * turned)
    parts = []
    for turn in range(4):
        suffix, y = '_turned' * (turn % 2), 90 * (turn // 2)
        parts.append((apply(name + suffix, y=y), {'turn': str(turn)}))
        for k in range(1, layers + 1):
            parts.append((apply(f'{name}_insulator_{k}{suffix}', y=y), {'turn': str(turn), 'insulators': '|'.join(str(n) for n in range(k, layers + 1))}))
    write_multipart(name, parts)
bushing().write('line_bushing')
for k in range(9):
    bushing(k).write(f'line_bushing_cap_{k}')
    if k:
        bushing_shed(k).write(f'line_bushing_shed_{k}')
parts = []
for facing, turn in {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'east': {'x': 90, 'y': 90}, 'west': {'x': 90, 'y': 270}}.items():
    parts.append((apply('line_bushing', **turn), {'facing': facing}))
    for k in range(9):
        parts.append((apply(f'line_bushing_cap_{k}', **turn), {'facing': facing, 'insulators': str(k)}))
        if k:
            parts.append((apply(f'line_bushing_shed_{k}', **turn), {'facing': facing, 'insulators': '|'.join(str(n) for n in range(k, 9))}))
write_multipart('line_bushing', parts)

# In the hand the wide heads are shown whole, with their insulators.
for name, head, layer, layers, scale, drop in (('pole_crossarm', pole_head, pole_layer, 2, 0.36, -1), ('tower_crossarm', tower_head, tower_layer, 4, 0.3, -2)):
    m = head(False)
    for k in range(1, layers + 1):
        m.elements += layer(False, k).elements
        m.textures.update({key: value for key, value in layer(False, k).textures.items() if key != 'particle'})
    m.write(f'{name}_held')
    write(f'assets/trtr/models/item/{name}.json', {'parent': f'trtr:block/{name}_held', 'display': {
        'gui': {'rotation': [30, 225, 0], 'translation': [0, drop, 0], 'scale': [scale] * 3},
        'fixed': {'rotation': [0, 0, 0], 'translation': [0, drop, 0], 'scale': [scale] * 3},
        'ground': {'translation': [0, 2, 0], 'scale': [0.2] * 3},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.25] * 3},
        'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.25] * 3}, 'firstperson_lefthand': {'rotation': [0, 225, 0], 'scale': [0.25] * 3}}})
m = bushing()
for piece in (bushing_shed(1), bushing_shed(2), bushing_shed(3), bushing(3)):
    m.elements += piece.elements
    m.textures.update({key: value for key, value in piece.textures.items() if key != 'particle'})
m.write('line_bushing_held')
block_item_model('line_bushing', 'line_bushing_held')


# ---- oil circuit breaker: a tank on legs, six bushings through the lid, the hand lever and its flag at the front
def breaker(opened):
    m = Model('oil_circuit_breaker_side')
    side, front = 'oil_circuit_breaker_side', 'oil_circuit_breaker_front'
    for x in (2, 12):
        for z in (3, 11):
            m.box(x, 0, z, x + 2, 2, z + 2, 'trim:cast', hide='u')
    m.box(1.5, 2, 3, 14.5, 10.5, 13, side, n=(front, [0, 0, 16, 16]), s=(side, [0, 0, 16, 16]), e=(side, [2, 0, 14, 16]), w=(side, [2, 0, 14, 16]))
    m.box(1, 10.5, 2.5, 15, 11.5, 13.5, 'trim:cast')
    for x in (4, 8, 12):
        for z in (5.4, 10.6):
            m.box(x - 1.3, 11.5, z - 1.3, x + 1.3, 12.6, z + 1.3, PORCELAIN, hide='d', u=PORCELAIN_TOP)
            m.box(x - 0.8, 12.6, z - 0.8, x + 0.8, 13.4, z + 0.8, PORCELAIN, hide='du')
            m.box(x - 1.1, 13.4, z - 1.1, x + 1.1, 14.4, z + 1.1, PORCELAIN, u=PORCELAIN_TOP, d=PORCELAIN_TOP)
            m.box(x - 0.5, 14.4, z - 0.5, x + 0.5, 15.6, z + 0.5, 'trim:copper', hide='d')
    m.box(7, 4, 1.8, 9.4, 9, 3, 'trim:black', hide='s')  # the mechanism box; the lever points down when tripped
    rot = ('x', -45 if opened else 45, (8.2, 6.5, 1.8))
    m.box(7.8, 6.1, -2.6, 8.6, 6.9, 1.9, 'trim:steel', rot=rot).box(7.5, 5.8, -3.6, 8.9, 7.2, -2, 'trim:black', rot=rot)
    m.box(7.4, 7.6, 1.7, 9, 8.6, 1.8, 'trim:paint' if not opened else 'trim:enamel', only='n')
    return m


breaker(False).write('oil_circuit_breaker')
breaker(True).write('oil_circuit_breaker_open')
facing_states('oil_circuit_breaker', {'open=false': 'oil_circuit_breaker', 'open=true': 'oil_circuit_breaker_open'})
block_item_model('oil_circuit_breaker')

for name in ('conductor_coil', 'steel_cored_coil'):
    layered_item_model(name, name, f'{name}_ties')
for name in ('utility_pole', 'pole_crossarm', 'lattice_mast', 'tower_crossarm', 'line_bushing', 'oil_circuit_breaker'):
    drops_self(name)
tag('block', 'mineable/axe', ['trtr:utility_pole', 'trtr:pole_crossarm'], 'minecraft')
tag('block', 'mineable/pickaxe', ['trtr:lattice_mast', 'trtr:tower_crossarm', 'trtr:line_bushing', 'trtr:oil_circuit_breaker'], 'minecraft')
tag('block', 'climbable', ['trtr:utility_pole', 'trtr:lattice_mast', 'trtr:tower_crossarm'], 'minecraft')
tag('item', 'insulating_oil', ['trtr:plant_oil'])  # the petroleum works add mineral oil

# ---- translations
lang({
    'block.trtr.utility_pole': ('木电杆', 'Utility Pole'),
    'block.trtr.pole_crossarm': ('电杆横担', 'Pole Crossarm'),
    'block.trtr.lattice_mast': ('铁塔塔身', 'Lattice Mast'),
    'block.trtr.tower_crossarm': ('铁塔横担', 'Tower Crossarm'),
    'block.trtr.line_bushing': ('进线瓷套管', 'Line Bushing'),
    'block.trtr.oil_circuit_breaker': ('油断路器', 'Oil Circuit Breaker'),
    'item.trtr.conductor_coil': ('架空线卷', 'Coil of Conductor'),
    'item.trtr.steel_cored_coil': ('钢芯铝线卷', 'Coil of Steel-Cored Aluminium'),
    'tag.item.trtr.insulating_oil': ('绝缘油', 'Insulating Oil'),
    'tooltip.trtr.utility_pole': ('一节一节往上接；拿着它或横担右键任意一节，接到杆顶', 'Stack it; use another length or a crossarm on any part to add it on top'),
    'tooltip.trtr.pole_crossarm': ('装在木电杆顶上：两根线，最多三层瓷瓶，一档最长 50 米', 'Goes on top of a utility pole: two wires, up to three layers of insulators, spans of 50 m'),
    'tooltip.trtr.lattice_mast': ('一节一节往上接，从里面爬得上去', 'Stack it; you can climb up inside'),
    'tooltip.trtr.tower_crossarm': ('装在铁塔顶上：三根线，最多八层瓷瓶，一档最长 160 米', 'Goes on top of a lattice mast: three wires, up to eight layers of insulators, spans of 160 m'),
    'tooltip.trtr.line_bushing': ('装在墙上、屋顶或机器上，线从这里进房子；紧挨着接导线或变压器', 'On a wall, a roof or a machine: the line comes in here. Wires and transformers connect right beside it'),
    'tooltip.trtr.oil_circuit_breaker': ('过载、短路自己跳开，手一扳又合上。先灌四份油；红石信号，或者旁边仪表线上的按钮让它跳开，电磁开关把它合上。蹲下空手换整定，装在总路上的要比支路大一档。顶上的触点断开了就合上',
                                         'Opens by itself on overload or a fault and is closed again by hand. Fill it with four measures of oil first; redstone or a button on an instrument wire beside it '
                                         'trips it, a solenoid closes it. Sneak-use with an empty hand sets it: the one on the main must be a step above those on the branches. The contact on top closes when it is open'),
    'tooltip.trtr.conductor_coil': ('先后右键两座支架，架一档线；一卷 %s 米', 'Use on one support, then on the next, to string a span; %s m a coil'),
    'tooltip.trtr.conductor_line': ('%s · 每百米 %s Ω · 冰结满时最长 %s 米一档', '%s · %s ohm per 100 m · longest span under full ice %s m'),
    'conductor.trtr.copper': ('铜线', 'copper'), 'conductor.trtr.aluminium': ('铝线', 'aluminium'),
    'conductor.trtr.steel_cored': ('钢芯铝线', 'steel-cored aluminium'), 'conductor.trtr.iron': ('铁线', 'iron'),
    'gamerule.trtrPowerLinesKeepLoaded': ('架空线让两头的终端保持加载', 'Power lines keep their terminals loaded'),
    'gamerule.trtrPowerLinesKeepLoaded.description': ('线路某处有玩家，或者有人值班时，它各个终端周围 3×3 区块照常运转，远处的电厂才供得上电',
                                                      'While a player is near any part of a line, or any part of it stands where a watch is kept, the 3x3 chunks round each of its terminals keep running, so that a distant power station can supply it'),
    'compat.trtr.cond.coil_drawing': ('和拉丝板放进合成格，拉丝板留下；线带着金属的成分', 'In the crafting grid with a draw plate, which stays; the line keeps the make-up of the metal'),
    'compat.trtr.cond.coil_stranding': ('八卷铝线和一卷钢丝绳放进合成格', 'Eight coils of aluminium and one of wire rope in the crafting grid'),
    # handling
    'message.trtr.line.live': ('线上有 %s V，先拉闸断电', '%s V on the line: switch it off first'),
    'message.trtr.line.no_insulators': ('还没装瓷瓶', 'No insulators yet'),
    'message.trtr.line.insulators_full': ('已经装满 %s 层，雨里扛 %s V', 'Full at %s layers, good for %s V in rain'),
    'message.trtr.line.insulators_few': ('加一层要 %s 只瓷瓶', 'One more layer takes %s insulators'),
    'message.trtr.line.insulators': ('%s 层瓷瓶，雨里扛 %s V', '%s layers of insulators, good for %s V in rain'),
    'message.trtr.line.tied': ('线头系好了，去右键下一座支架', 'The end is made fast; now use it on the next support'),
    'message.trtr.line.untied': ('线头解开了', 'The end is cast off'),
    'message.trtr.line.end_gone': ('系着线头的那座支架不在了', 'The support the wire is tied to is gone'),
    'message.trtr.line.coils': ('要 %s 卷', 'This takes %s coils'),
    'message.trtr.line.span': ('相隔 %s 米；这两座支架之间要 %s～%s 米', '%s m apart; between these two it must be %s to %s'),
    'message.trtr.line.taken': ('这座支架已经接了 %s 档线', 'This support already carries %s spans'),
    'message.trtr.line.already': ('这两座之间已经有线了', 'There is a line between these two already'),
    'message.trtr.line.blocked': ('线会碰到东西：%s, %s, %s', 'The wire would touch something at %s, %s, %s'),
    'message.trtr.line.strung': ('架好了：%s 米，%s Ω', 'Strung: %s m, %s ohm'),
    'message.trtr.line.no_peak': ('避雷线只架在杆顶和塔尖之间', 'An earth wire runs between pole tops and tower peaks only'),
    'message.trtr.line.no_line': ('先架线，再架避雷线', 'String the conductors first, then the earth wire'),
    'message.trtr.line.already_shielded': ('这一档已经有避雷线了', 'This span has its earth wire already'),
    'message.trtr.line.shielded': ('避雷线架好了', 'The earth wire is up'),
    'message.trtr.line.spliced': ('断线接上了，烧坏的一截换下来还给你', 'The line is spliced and up again; the ruined length is yours to melt'),
    'message.trtr.line.ice_off': ('敲掉了 %s 毫米厚的冰', 'Knocked off %s mm of ice'),
    # status line
    'message.trtr.line.holds': ('%s 层瓷瓶，雨里扛 %s V', '%s layers, %s V in rain'),
    'message.trtr.line.carries': ('线上带电，按 %s V 架的绝缘', 'live, insulated for %s V'),
    'message.trtr.line.dead': ('线上没电', 'line dead'),
    'message.trtr.line.one_span': ('%s 米%s %s Ω', '%s m of %s, %s ohm'),
    'message.trtr.line.down.overload': ('（过载烧断了，拿一卷同样的线右键接上）', ' (burnt through; splice it with a coil of the same line)'),
    'message.trtr.line.down.ice': ('（被冰压断了，拿一卷同样的线右键接上）', ' (brought down by ice; splice it with a coil of the same line)'),
    'message.trtr.line.down.flashover': ('（瓷瓶碎光掉下来了：补上瓷瓶，拿一卷同样的线右键接上）', ' (fell when the insulators were gone; fit new ones and splice it with a coil of the same line)'),
    'message.trtr.line.hot': ('（烫得发软，垂下来了：电流太大）', ' (hot and sagging: too much current)'),
    'message.trtr.line.ice': ('（冰 %s 毫米，%s）', ' (%s mm of ice, %s)'),
    'message.trtr.line.ice_limit': ('到 %s 就断', 'parts at %s'),
    'message.trtr.line.ice_safe': ('压不断', 'it will hold'),
    'message.trtr.line.corona': ('瓷瓶快扛不住了', 'insulators close to flashing over'),
    'message.trtr.line.unshielded': ('没有避雷线', 'no earth wire'),
    # what goes wrong
    'message.trtr.line.flash_voltage': ('瓷瓶闪络：线上 %s V，这里只扛 %s V', 'Flashover: %s V on insulators good for %s V'),
    'message.trtr.line.flash_contact': ('高压线对 %s, %s, %s 处的东西放电', 'The line is arcing to something at %s, %s, %s'),
    'message.trtr.line.strike': ('雷打中了没有避雷线的电杆', 'Lightning struck a pole with no earth wire'),
    'message.trtr.line.strike_earthed': ('雷打中电杆，避雷线把它引进了地', 'Lightning struck the line; the earth wire took it to ground'),
    'message.trtr.line.cleared': ('，保护跳开了', '; the protection opened'),
    'message.trtr.line.cracked': ('，没有断路器来断弧，烧裂了一层瓷瓶', '; nothing cleared the arc, and a layer of insulators cracked'),
    'message.trtr.line.fell.overload': ('一档架空线过载烧断，掉下来了', 'An overloaded span has burnt through and come down'),
    'message.trtr.line.fell.ice': ('一档架空线被冰压断了', 'Ice has brought a span down'),
    'message.trtr.line.fell.flashover': ('瓷瓶碎光，线掉下来了', 'The last insulators are gone and the wires have fallen'),
    'message.trtr.line.ice_warning': ('附近的架空线冰太厚，快断了：拿木棍敲电杆，或者加大负荷让线热起来', 'The line nearby is close to parting under its ice: beat the pole with a stick, or load the line to warm it'),
    'message.trtr.line.heat_warning': ('附近的架空线过载发红，快断了', 'The line nearby is glowing under its load and close to parting'),
    # breaker
    'message.trtr.breaker.is_open': ('断路器断开', 'Breaker open'),
    'message.trtr.breaker.is_closed': ('断路器合着', 'Breaker closed'),
    'message.trtr.breaker.closed': ('已经合着', 'Already closed'),
    'message.trtr.breaker.setting': ('%s A，过 %s A 跳闸', '%s A, trips above %s A'),
    'message.trtr.breaker.needs_oil': ('油 %s / %s 份，灌满才能合闸', 'oil %s of %s; it cannot be closed until full'),
    'message.trtr.breaker.oil_left': ('油还能断 %s 次弧', 'oil good for %s more breaks'),
    'message.trtr.breaker.charred': ('油里全是炭，断不了弧了，换油', 'The oil is full of carbon and will not quench an arc: change it'),
    'message.trtr.breaker.held_open': ('有红石或者线那头的触点按着跳闸，合不上', 'Redstone or a contact down the wire holds the trip; it cannot close'),
    'message.trtr.breaker.open_first': ('先断开再加油', 'Open it before touching the oil'),
})
print('Power line data generated.')

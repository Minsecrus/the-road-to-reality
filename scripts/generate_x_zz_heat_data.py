"""Heat (docs/057 heat; com.trtr.heat): lagging, steam mains, radiators and what stands on them.

Recipes, models, loot, tags and translations. Textures come from paint_heat_textures.py. It runs after the modules
whose pipes can be lagged: their block states and loot tables get a sleeve and the felt added.
"""
import json
from pathlib import Path

from model_kit.pipes import OPPOSITE, collar, pipe, runs, sleeve, tube
from model_kit.world import FACING_ANY, FACING_FLAT, apply, block_item, block_model, cuboid, display, facing_state, multipart, round_solid, variants
from trtr_gen import block_item_model, block_loot, drops_self, item_model, lang, pool, shaped, shapeless, state_is, tag, unlock, write

# ---- insulating bricks: chopped grass in the fireclay burns out and leaves the brick full of holes
shapeless('raw_insulating_brick', ['fireclay_ball', 'fireclay_ball', 'grass_bundle', 'grass_bundle'], count=4)
unlock('raw_insulating_brick', 'fireclay_ball')
shaped('insulating_bricks', ['BB', 'BB'], {'B': 'insulating_brick'})
unlock('insulating_bricks', 'insulating_brick')
for name in ('raw_insulating_brick', 'insulating_brick'):
    item_model(name)
write('assets/trtr/models/block/insulating_bricks.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/insulating_bricks'}})
write('assets/trtr/blockstates/insulating_bricks.json', {'variants': {'': {'model': 'trtr:block/insulating_bricks'}}})
block_item_model('insulating_bricks')
drops_self('insulating_bricks')
tag('block', 'mineable/pickaxe', ['trtr:insulating_bricks'], 'minecraft')
tag('block', 'heat/lagging', ['trtr:insulating_bricks'])

# ---- steam pipe (live steam, thin and heavy) and exhaust pipe (wide and light), and the lagging that goes round any pipe
pipe('steam_pipe', 2, 3, 2.5)
pipe('exhaust_pipe', 3.5, 4.5, 4)
ASSETS = Path(__file__).resolve().parent.parent / 'src/main/resources'
SURVIVES = {'condition': 'minecraft:survives_explosion'}
# sleeve: half width, pipes it fits
SLEEVES = {'pipe_lagging_thin': (3.5, ['steam_pipe']), 'pipe_lagging': (4.5, ['ceramic_pipe', 'lead_pipe', 'cast_iron_pipe', 'pvc_pipe', 'hdpe_pipe']),
           'pipe_lagging_wide': (5, ['exhaust_pipe'])}
for name, (r, pipes) in SLEEVES.items():
    sleeve(name, r, 'pipe_lagging')
    for each in pipes:
        path = ASSETS / f'assets/trtr/blockstates/{each}.json'
        state = json.loads(path.read_text(encoding='utf-8'))
        state['multipart'] += [{'when': when, 'apply': apply(model, **turn)} for model, turn, when in runs(name, {'lagged': 'true'})]
        write(f'assets/trtr/blockstates/{each}.json', state)
        block_loot(each, [pool(each, [SURVIVES]), pool('felt', [SURVIVES, state_is(each, lagged=True)])])

# ---- stop valve: the body and handwheel of the water valve in brass, arms of the exhaust pipe
LONE = {side: 'false' for side in OPPOSITE}
block_model('steam_valve_body', [cuboid([4, 4, 4], [12, 12, 12], 'valve', uv={'all': [0, 0, 8, 8]})], {'valve': 'steam_valve'})
HANDLE = {'up': {'x': 270}, 'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'down': {'x': 90}}
parts = [('steam_valve_body', {}, None)]
for side in OPPOSITE:
    parts.append(('exhaust_pipe_arm', FACING_ANY[side], {'OR': [{side: 'true'}, LONE]} if side in ('north', 'south') else {side: 'true'}))
ORDER = ['up', 'north', 'east', 'south', 'west', 'down']
for state, model in (('false', 'valve_closed'), ('true', 'valve_open')):
    for i, side in enumerate(ORDER):
        parts.append((model, HANDLE[side], {**{busy: 'true' for busy in ORDER[:i]}, side: 'false', 'open': state}))
multipart('steam_valve', parts)
block_model('steam_valve_item', [cuboid([4, 4, 4], [12, 12, 12], 'valve', uv={'all': [0, 0, 8, 8]}), tube(0, 4, 3.5), collar(0, 1, 4.5), tube(12, 16, 3.5), collar(15, 16, 4.5),
                                 cuboid([7, 12, 7], [9, 15, 9], 'valve', uv={'all': [11, 0, 13, 4]}), cuboid([4, 15, 4], [12, 16, 12], 'valve', uv={'side': [0, 8, 8, 9], 'end': [0, 8, 8, 16]})],
            {'valve': 'steam_valve', 'pipe': 'exhaust_pipe'})
block_item('steam_valve', 'steam_valve_item', display(1.15))

# ---- steam trap: a round float chamber, in at the top, out at the bottom
block_model('steam_trap', [*round_solid(3, 13, 4, 12, 'side', cut=2), *round_solid(4, 12, 12, 13, 'side', cut=2), *round_solid(4, 12, 3, 4, 'side', cut=2),
                           cuboid([6, 13, 6], [10, 16, 10], 'pipe', uv={'all': [0, 0, 4, 3]}), cuboid([6, 0, 6], [10, 3, 10], 'pipe', uv={'all': [0, 0, 4, 3]}),
                           cuboid([7, 7, 2], [9, 9, 3], 'brass', uv={'all': [0, 0, 2, 2]})], {'side': 'steam_trap', 'pipe': 'steam_pipe', 'brass': 'reducing_valve'})
facing_state('steam_trap')

# ---- reducing valve: thin pipe in at the back (south), wide out at the front (north), a spring case on top
block_model('reducing_valve', [tube(0, 4, 3.5, 'wide'), collar(0, 1, 4.5, 'wide'), tube(12, 16, 2, 'thin'), collar(15, 16, 3, 'thin'),
                               cuboid([4, 4, 4], [12, 11, 12], 'brass'), cuboid([3, 5, 5], [13, 10, 11], 'brass'), cuboid([5, 11, 5], [11, 12, 11], 'brass'),
                               cuboid([6, 12, 6], [10, 15, 10], 'brass'), cuboid([7.5, 15, 7.5], [8.5, 16, 8.5], 'thin', uv={'all': [0, 0, 1, 1]})],
            {'brass': 'reducing_valve', 'wide': 'exhaust_pipe', 'thin': 'steam_pipe'}, particle='reducing_valve')
facing_state('reducing_valve')

# ---- calorifier: a drum lying east and west with the water through it, steam in at the top, condensate out below
END = {'all': 'side', 'east': 'end', 'west': 'end'}
block_model('calorifier', [cuboid([2, 3, 4], [14, 13, 12], 'side'), cuboid([2, 4, 3], [14, 12, 13], 'side'), cuboid([1, 2, 3], [2, 14, 13], 'side'), cuboid([14, 2, 3], [15, 14, 13], 'side'),
                           cuboid([0, 5, 5], [1, 11, 11], END), cuboid([15, 5, 5], [16, 11, 11], END),
                           cuboid([6, 13, 6], [10, 16, 10], 'pipe', uv={'all': [0, 0, 4, 3]}), cuboid([6, 0, 6], [10, 3, 10], 'pipe', uv={'all': [0, 0, 4, 3]})],
            {'side': 'calorifier', 'end': 'calorifier_end', 'pipe': 'exhaust_pipe'})
facing_state('calorifier')

# ---- radiator: five cast sections on feet against the wall behind (south), a pipe along the foot of it
block_model('cast_iron_radiator', [*[cuboid([x, 2, 10], [x + 2.4, 13, 14], 'side', uv={'all': [0, 2, 4, 13]}) for x in (1, 3.9, 6.8, 9.7, 12.6)],
                         cuboid([1, 3, 11], [15, 5, 13], 'side', uv={'all': [1, 12, 15, 14]}), cuboid([1, 10, 11], [15, 12, 13], 'side', uv={'all': [1, 12, 15, 14]}),
                         *[cuboid([x, 0, 11], [x + 1.5, 2, 13], 'side', uv={'all': [0, 14, 2, 16]}) for x in (1.5, 13)],
                         cuboid([0, 3, 11], [1, 5, 13], 'side', uv={'all': [0, 14, 2, 16]}), cuboid([15, 3, 11], [16, 5, 13], 'side', uv={'all': [0, 14, 2, 16]})], {'side': 'cast_iron_radiator'})
facing_state('cast_iron_radiator')

# ---- accumulator: a lagged drum on its side, dished iron ends, hooped
block_model('steam_accumulator', [*[cuboid(a, b, {'all': 'side', 'north': 'end', 'south': 'end'}) for a, b in (([1, 4, 0], [15, 13, 16]), ([2, 3, 0], [14, 14, 16]), ([4, 2, 0], [12, 15, 16]))],
                                  cuboid([3, 0, 2], [13, 2, 4], 'end'), cuboid([3, 0, 12], [13, 2, 14], 'end'), cuboid([6, 15, 6], [10, 16, 10], 'end')],
            {'side': 'steam_accumulator_side', 'end': 'steam_accumulator_end'})
facing_state('steam_accumulator')

# ---- cooling tower: a square of louvres, open at the top; the slats run with water while it works. The coil comes out east and west.
for wet in ('', '_wet'):
    block_model('cooling_tower' + wet, [cuboid([0, 0, 0], [16, 16, 16], {'side': 'side', 'end': 'top'}),
                                        *[cuboid([x, 5, 5], [x + 0.5, 11, 11], 'pipe', uv={'all': [8, 8, 14, 14]}) for x in (-0.25, 15.75)]],
                {'side': 'cooling_tower_side' + wet, 'top': 'cooling_tower_top', 'pipe': 'cast_iron_pipe'})
variants('cooling_tower', {f'facing={facing},lit={lit}': ('cooling_tower' + ('_wet' if lit == 'true' else ''), turn) for facing, turn in FACING_FLAT.items() for lit in ('false', 'true')})
block_item('cooling_tower')
drops_self('cooling_tower')
tag('block', 'mineable/axe', ['trtr:cooling_tower'], 'minecraft')
shaped('cooling_tower', ['SSS', 'SPS', 'SSS'], {'S': '#minecraft:wooden_slabs', 'P': 'cast_iron_pipe'}, count=2)
unlock('cooling_tower', 'cast_iron_pipe')

DEVICES = ['steam_trap', 'reducing_valve', 'calorifier', 'cast_iron_radiator', 'steam_accumulator']
for name in DEVICES:
    block_item(name)
for name in [*DEVICES, 'steam_valve']:
    drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in ['steam_pipe', 'exhaust_pipe', 'steam_valve', *DEVICES]], 'minecraft')
# An engine away from its boiler sends the water of its condenser home by pipe.
tag('block', 'liquid_ports', ['trtr:steam_trap', 'trtr:steam_accumulator', 'trtr:watt_engine', 'trtr:compound_engine', 'trtr:steam_turbine'])

PLATE, PIPE, COPPER = 'iron_plate', 'iron_pipe', 'minecraft:copper_ingot'
shaped('steam_pipe', ['PP', 'PP'], {'P': PIPE}, count=6)
shaped('exhaust_pipe', ['III', '   ', 'III'], {'I': PLATE}, count=8)
shaped('steam_valve', [' C ', 'PVP'], {'C': COPPER, 'P': 'steam_pipe', 'V': 'valve'}, count=2)
shaped('steam_trap', ['IPI', 'ICI', 'IPI'], {'I': PLATE, 'P': 'steam_pipe', 'C': COPPER})
shaped('reducing_valve', [' L ', 'PVE'], {'L': 'minecraft:leather', 'P': 'steam_pipe', 'V': 'steam_valve', 'E': 'exhaust_pipe'})
shaped('calorifier', ['IEI', 'CCC', 'IEI'], {'I': PLATE, 'E': 'exhaust_pipe', 'C': COPPER})
shaped('cast_iron_radiator', ['III', 'IEI'], {'I': PLATE, 'E': 'exhaust_pipe'}, count=2)
shaped('steam_accumulator', ['IFI', 'IPI', 'IFI'], {'I': 'minecraft:iron_block', 'F': 'felt', 'P': 'steam_pipe'})
for name, key in {'steam_pipe': PIPE, 'exhaust_pipe': PLATE, 'steam_valve': 'steam_pipe', 'steam_trap': 'steam_pipe', 'reducing_valve': 'steam_valve', 'calorifier': 'exhaust_pipe',
                  'cast_iron_radiator': 'exhaust_pipe', 'steam_accumulator': 'steam_pipe'}.items():
    unlock(name, key)

lang({
    'item.trtr.raw_insulating_brick': ('保温砖坯', 'Unfired Insulating Brick'), 'item.trtr.insulating_brick': ('保温砖', 'Insulating Brick'),
    'block.trtr.insulating_bricks': ('保温砖块', 'Insulating Bricks'),
    'tooltip.trtr.raw_insulating_brick': ('窑里烧到 1300 K，掺的草烧没了，留下一肚子气孔', 'Fire at 1300 K: the grass burns out and leaves it full of holes'),
    'tooltip.trtr.insulating_bricks': ('贴在窑、电炉、缸、罐外面，那一面几乎不散热。窑热得更快，当心烧过头', 'Set against a kiln, an electric furnace or a tank: that side loses next to no heat. The kiln runs hotter, so mind it'),
    'block.trtr.steam_pipe': ('蒸汽管', 'Steam Pipe'), 'block.trtr.exhaust_pipe': ('乏汽管', 'Exhaust Steam Pipe'),
    'block.trtr.steam_valve': ('汽阀', 'Steam Stop Valve'), 'block.trtr.steam_trap': ('疏水器', 'Steam Trap'), 'block.trtr.reducing_valve': ('减压阀', 'Reducing Valve'),
    'block.trtr.calorifier': ('汽水换热器', 'Calorifier'), 'block.trtr.cast_iron_radiator': ('暖气片', 'Radiator'), 'block.trtr.steam_accumulator': ('蓄汽器', 'Steam Accumulator'),
    'tooltip.trtr.steam_pipe': ('走生汽：一头挨着锅炉，一头挨着蒸汽机、减压阀。管壁散热，汽会凝成水：拿毡右键包上，最低处装疏水器', 'Live steam from a boiler to engines and reducing valves. The bare pipe loses heat and steam turns to water in it: wrap it with felt, and set a trap at its lowest point'),
    'tooltip.trtr.exhaust_pipe': ('走乏汽：挨着蒸汽机就接它做过功的汽，送去暖气片、换热器，旁边的缸、湿柴垛也烘得热', 'Takes the steam an engine is done with to radiators and calorifiers; a vat or a green woodpile against it is warmed too'),
    'tooltip.trtr.steam_valve': ('汽管上的阀，右键开关。夏天把供热的那一路关死，汽全用来发电', 'A stop valve for either kind of steam pipe. Shut the heating off in summer and all the steam goes to the shaft'),
    'tooltip.trtr.steam_trap': ('贴在汽管最低的那一格上，把凝水放进下面的桶或旁边的水管。没有它，汽管里咣咣响，最后堵死', 'Set against the lowest length of a steam main: lets the water out into a tank below or a pipe beside it. Without one the main bangs, and in the end it is blocked'),
    'tooltip.trtr.reducing_valve': ('背面接蒸汽管，正面接乏汽管：乏汽不够，它才放生汽过去补。潜行右键调压力', 'Steam pipe behind, exhaust pipe in front: lets live steam through only when the exhaust falls short. Sneak-click to set the pressure'),
    'tooltip.trtr.calorifier': ('水管穿过左右两头，乏汽管接上下、前后：凉水进，热水出。供暖、给锅炉预热给水', 'Water pipe through its two ends, exhaust pipe above, below or behind: cold water in, hot water out. For heating, or to warm the boiler feed'),
    'tooltip.trtr.cast_iron_radiator': ('接乏汽管，或者串在热水管上。居民少烧柴，旁边的晾架干得快。潜行右键关上', 'On an exhaust pipe, or in a line of hot water. Settlers burn less wood, and a drying rack beside it dries fast. Sneak-click to shut it'),
    'tooltip.trtr.steam_accumulator': ('先灌水，再接汽管：汽多时存进去，不够时放出来', 'Fill it with water, then join it to a steam main: it takes steam in when there is plenty and gives it back when there is not'),
    'message.trtr.steam_pipe.cold': ('管子是凉的，里面没有汽', 'The pipe is cold: no steam in it'), 'message.trtr.steam_pipe.hot': ('烫手 · %s', 'Too hot to hold · %s'),
    'message.trtr.steam_pipe.wet': (' · 里面积了水，咣咣响', ' · water in it, banging'), 'message.trtr.steam_pipe.blocked': (' · 让水堵死了', ' · blocked with water'),
    'message.trtr.steam_valve.open': ('汽阀开了', 'The steam valve is open'), 'message.trtr.steam_valve.shut': ('汽阀关死了', 'The steam valve is shut'),
    'message.trtr.steam_trap.dry': ('没有水来', 'No water has come'), 'message.trtr.steam_trap.draining': ('在放水，滚烫的', 'Letting water out, scalding hot'),
    'block.trtr.cooling_tower': ('冷却塔', 'Cooling Tower'),
    'tooltip.trtr.cooling_tower': ('木板条的塔，往上摞、往旁边拼都算一座。底下踩着水，挨着它的机器、穿过它的水管就凉得下来，最凉到湿球温度', 'A tower of wooden slats: stack it and set it side by side, it is all one. With water under it, the machine beside it and the pipe through it are cooled, down to the wet bulb'),
    'message.trtr.cooling_tower.working': ('水淋着，盘管里 %s，一秒蒸掉 %s 毫桶', 'Water runs down it; in the coil %s; %s mB a second goes off as vapour'),
    'message.trtr.cooling_tower.idle': ('水在脚下，没有热来 · %s', 'Water at its foot, no heat comes · %s'),
    'message.trtr.cooling_tower.dry': ('脚下没有水，只剩风在吹 · %s', 'No water at its foot, only the wind · %s'),
    'message.trtr.cooling_tower.stifled': ('不透风：塔顶和塔脚四周要敞着', 'It gets no air: its top and the sides of its foot must be open'),
    'message.trtr.steam_engine.vacuum': (' · 冷凝器够凉，多出 %s%% 的力', ' · a cold condenser gives it %s%% more'),
    'message.trtr.calorifier.scaled': (' · 管里结了垢', ' · scale in its tubes'), 'message.trtr.calorifier.caked': (' · 管里结满了垢，灌稀盐酸', ' · its tubes are caked with scale: pour in dilute acid'),
    'sign.trtr.calorifier.scaled': ('换热器管里结了垢，水烧不热', 'there is scale in the calorifier, and the water comes out cool'), 'job.trtr.descale_tubes': ('灌一罐稀盐酸', 'pour in a jar of dilute acid'),
    'message.trtr.steam_trap.leaks': ('关不严了，汽跟着水往外跑；拿一锭铜右键换阀芯', 'It no longer shuts, and steam goes out with the water; fit a new seat with a copper ingot'),
    'sign.trtr.steam.wet': ('汽管里积了水，咣咣响', 'there is water in the steam main, and it bangs'), 'sign.trtr.steam.blocked': ('汽管让水堵死了', 'the steam main is blocked with water'),
    'sign.trtr.steam.trap_worn': ('疏水器的阀座冲薄了', 'the seat of the steam trap is getting worn'), 'sign.trtr.steam.trap_leaks': ('疏水器关不严，直冒汽', 'the steam trap does not shut and blows steam'),
    'sign.trtr.kiln': ('窑身软了，裂了纹', 'the walls of the kiln have softened and cracked'),
    'job.trtr.trap': ('在最低的那一格上装一只疏水器', 'set a steam trap at its lowest point'), 'job.trtr.trap_seat': ('换一只铜阀芯', 'fit a new copper seat'),
    'job.trtr.daub': ('凉透了拿夹砂陶泥糊上', 'let it cool and daub it with tempered clay'),
    'message.trtr.steam_trap.spills': ('没接水管，热水漏在地上', 'No pipe to take it: the hot water runs out on the ground'),
    'message.trtr.reducing_valve': ('守着表压 %s 个大气压 · %s', 'Holds %s atm gauge · %s'), 'message.trtr.reducing_valve.open': ('正在补汽', 'letting steam through'),
    'message.trtr.reducing_valve.shut': ('乏汽够用，关着', 'shut: the exhaust is enough'), 'message.trtr.reducing_valve.starved': ('蒸汽管里没有汽', 'no steam behind it'),
    'message.trtr.calorifier.working': ('出来的水：%s', 'Water comes out %s'), 'message.trtr.calorifier.no_water': ('没有水流过', 'No water is going through'),
    'message.trtr.calorifier.no_steam': ('没有汽来', 'No steam has come'),
    'message.trtr.cast_iron_radiator.open': ('暖气片：%s', 'Radiator: %s'), 'message.trtr.cast_iron_radiator.shut': ('暖气片关着', 'The radiator is shut'),
    'message.trtr.steam_accumulator.empty': ('空的，先灌大半筒水', 'Empty: fill it most of the way with water first'), 'message.trtr.steam_accumulator.status': ('水 %s%% · %s', 'Water %s%% · %s'),
    'message.trtr.steam_engine.heating': (' · 抽出 %s kW 的汽去供热', ' · %s kW of steam drawn off for heating'),
})

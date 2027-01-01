"""M4a ironworks (docs/014 铁水与蒸汽): recipes, models, loot, tags, translations and the texture request list.

Rules live in com.trtr.process (Coking, BlastFurnaceRules, CastIron, Steelmaking, Rolling, SteamRules, MachineTools),
content in com.trtr.ironworks. Textures are not painted here: this script writes scripts/texture_requests/ironworks.md.
"""
from pathlib import Path

import ironworks_models
from model_kit.fire import item_looks
from trtr_gen import (block_item_model, block_loot, drops_self, item_model, lang, pool, shaped, shapeless,
                      state_is, tag, unlock, write)

REQUESTS = []  # (path, used by, description)


def want(path, used_by, description):
    REQUESTS.append((path, used_by, description))


# ---- blocks: name -> (zh, en, kind, tool, look)
#   kind: lit = facing + lit (FurnaceCoreBlock, DeviceBlock, FurnacePartBlock); machine = facing only; cube; heap = lit only
BLOCKS = {
    'coal_heap': ('煤堆', 'Coal Heap', 'heap', 'shovel', 'a rough heap of dull black bituminous coal lumps'),
    'coked_heap': ('焦堆', 'Coked Heap', 'cube', 'shovel', 'a heap of silvery-grey porous coke lumps with a little ash'),
    'beehive_oven': ('蜂窝焦炉', 'Beehive Coke Oven', 'lit', 'pickaxe', 'red brick with an arched charging door'),
    'byproduct_oven': ('副产焦炉', 'By-product Coke Oven', 'lit', 'pickaxe',
                       'yellow firebrick with a narrow iron door and a gas offtake collar'),
    'silica_bricks': ('硅砖块', 'Silica Bricks', 'cube', 'pickaxe', 'pale straw-yellow, fine-grained bricks with thin joints'),
    'dolomite_bricks': ('白云石砖块', 'Dolomite Bricks', 'cube', 'pickaxe', 'chalky grey-white bricks, tarred dark in the joints'),
    'blast_furnace_hearth': ('鼓风炉炉缸', 'Blast Furnace Hearth', 'lit', 'pickaxe',
                             'heavy yellow firebrick bound with two iron hoops, a sight hole in front'),
    'blast_tuyere': ('风口', 'Tuyere', 'lit', 'pickaxe', 'firebrick with a round copper nozzle in the middle'),
    'iron_tap_hole': ('出铁口', 'Iron Tap Hole', 'lit', 'pickaxe', 'firebrick with a low clay-plugged arch at the bottom'),
    'slag_notch': ('高炉出渣口', 'Slag Notch', 'lit', 'pickaxe', 'firebrick with a small square opening half way up'),
    'charging_bell': ('料钟', 'Charging Bell', 'lit', 'pickaxe', 'a riveted iron hopper with a conical bell hanging in it'),
    'hot_blast_stove': ('蓄热室', 'Regenerator Stove', 'lit', 'pickaxe',
                        'a brick box showing a honeycomb of chequer bricks through an iron grille'),
    'piston_blower': ('活塞鼓风机', 'Piston Blower', 'machine', 'pickaxe',
                      'a riveted iron cylinder on a frame with a round blast outlet in front'),
    'sand_bed': ('铸床', 'Casting Bed', 'lit', 'shovel', 'dark moulding sand with a trough pressed into the top'),
    'puddling_furnace': ('搅炼炉', 'Puddling Furnace', 'lit', 'pickaxe', 'red brick with an iron-framed working door'),
    'crucible_steel_furnace': ('坩埚钢炉', 'Crucible Steel Furnace', 'lit', 'pickaxe',
                               'yellow firebrick with a round lid in the top and an ash door in front'),
    'acid_converter': ('酸性转炉', 'Acid Converter', 'lit', 'pickaxe',
                       'a pear-shaped riveted iron vessel with an open mouth on top; pale silica lining visible'),
    'basic_converter': ('碱性转炉', 'Basic Converter', 'lit', 'pickaxe',
                        'a pear-shaped riveted iron vessel with an open mouth on top; grey-white dolomite lining visible'),
    'open_hearth': ('平炉', 'Open Hearth', 'lit', 'pickaxe', 'pale silica brick with a row of three charging doors'),
    'rolling_mill': ('轧机', 'Rolling Mill', 'machine', 'pickaxe', 'two iron housings holding a pair of horizontal rolls'),
    'copper_boiler': ('铜锅炉', 'Copper Boiler', 'lit', 'pickaxe', 'a domed copper boiler on a brick firebox'),
    'iron_boiler': ('铆接锅炉', 'Riveted Boiler', 'lit', 'pickaxe', 'a riveted wrought-iron shell with a fire door'),
    'steel_boiler': ('水管锅炉', 'Water-tube Boiler', 'lit', 'pickaxe', 'a steel casing with rows of tube ends and a fire door'),
    'atmospheric_engine': ('大气式蒸汽机', 'Atmospheric Engine', 'machine', 'pickaxe',
                           'an open-topped cast-iron cylinder under a wooden rocking beam'),
    'watt_engine': ('瓦特蒸汽机', 'Watt Engine', 'machine', 'pickaxe',
                    'a closed cylinder with a separate condenser box and a parallel-motion linkage'),
    'high_pressure_engine': ('高压蒸汽机', 'High-pressure Engine', 'machine', 'pickaxe',
                             'a compact horizontal cylinder with crosshead and crank'),
    'compound_engine': ('复胀蒸汽机', 'Compound Engine', 'machine', 'pickaxe', 'two cylinders, a small and a large, side by side'),
    'steam_turbine': ('汽轮机', 'Steam Turbine', 'machine', 'pickaxe', 'a smooth steel casing with a shaft end and a steam chest'),
    'treadle_lathe': ('脚踏车床', 'Treadle Lathe', 'machine', 'axe', 'a wooden lathe bed with a flywheel and treadle below'),
    'boring_mill': ('镗床', 'Boring Mill', 'machine', 'pickaxe', 'an iron bed with a long boring bar through a clamped cylinder'),
    'screw_lathe': ('丝杠车床', 'Screw-cutting Lathe', 'machine', 'pickaxe',
                    'an iron lathe with a slide rest and a lead screw along the front'),
    'planer': ('刨铣床', 'Planer and Mill', 'machine', 'pickaxe', 'an iron table under a bridge carrying a tool head'),
    'grinder': ('磨床', 'Grinding Machine', 'machine', 'pickaxe', 'an iron frame with a grey abrasive wheel and a work table'),
}

ironworks_models.build()

# ---- looks: parts laid over the models above by extra block-state properties.
from model_kit.fire import Model  # noqa: E402
from trtr_gen import overlay_states, surface_model  # noqa: E402

# Boilers: the water standing in the gauge glass on the front (`fill`).
GLASS = {'copper_boiler': (12.1, 8.3, 12.9, 10.7, 0.2), 'iron_boiler': (11.35, 8.8, 12.15, 11.7, 0.2),
         'steel_boiler': (12.6, 6.6, 13.4, 10.4, 0.95)}
for name, (x0, y0, x1, y1, z) in GLASS.items():
    if name == 'steel_boiler':  # this one had no glass: a brass-bound one on the front header
        Model('fire/steel_plate').box(x0 - 0.35, y0 - 0.4, z - 0.25, x1 + 0.35, y1 + 0.4, z + 0.05, 'trim:brass', n='fit:sight_glass',
                                      hide='s').write('steel_boiler_glass')
        z -= 0.3
    for fill, share in ((1, 0.45), (2, 0.9)):
        surface_model(f'{name}_water_{fill}', [x0, y0, z - 0.05], [x1, y0 + (y1 - y0) * share, z - 0.05], 'look/water',
                      faces=('north',), uv=[0, 0, 2, 6], particle='fire/boiler_plate')
    overlay_states(name, ([({}, 'steel_boiler_glass')] if name == 'steel_boiler' else [])
                   + [({'fill': str(fill)}, f'{name}_water_{fill}') for fill in (1, 2)])

# Sand bed: a moulding flask rammed up over the pig mould while a mould is in (`fitted`).
flask = Model('sand_bed_side')
for a, b in (((2, 16, 3), (14, 18, 4)), ((2, 16, 12), (14, 18, 13)), ((2, 16, 4), (3, 18, 12)), ((13, 16, 4), (14, 18, 12))):
    flask.box(*a, *b, 'fire/oak')
flask.box(3, 16, 4, 13, 17.5, 12, 'sand_bed_side', hide='d', u='look/mould')
flask.write('sand_bed_flask')
overlay_states('sand_bed', [({'fitted': 'true'}, 'sand_bed_flask')])

# Coke ovens: what lies in the chamber, seen down the charging hole (`charge`: coal, then coke). A burning charge
# shows the oven's own embers instead.
HOLES = {'beehive_oven': ([[6, 12, 4], [5, 12, 5]], [[10, 12, 12], [11, 12, 11]]),
         'byproduct_oven': ([[7, 12, 5], [6, 12, 6]], [[9, 12, 11], [10, 12, 10]])}
for name, (lo, hi) in HOLES.items():
    for charge, texture in ((1, 'coal_heap'), (2, 'coked_heap')):
        surface_model(f'{name}_charge_{charge}', lo, hi, texture, particle=f'{name}_side')
    overlay_states(name, [({'charge': '1', 'lit': 'false'}, f'{name}_charge_1'), ({'charge': '2', 'lit': 'false'}, f'{name}_charge_2')])
for name, (zh, en, kind, tool, look) in BLOCKS.items():
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
    if name not in ('coal_heap', 'coked_heap'):
        drops_self(name)

block_loot('coal_heap', [pool('minecraft:coal', [state_is('coal_heap', lit=False)], count=5)])
block_loot('coked_heap', [pool('coke', count=3)])

# ---- items: name -> (zh, en, look)
ITEMS = {
    'coke': ('焦炭', 'Coke', 'A silvery-grey, porous, angular lump; lighter and more metallic than coal.'),
    'coal_tar_pitch': ('煤沥青', 'Coal-Tar Pitch', 'A glossy black lump with a conchoidal break, like dull obsidian.'),
    'raw_silica_brick': ('硅砖坯', 'Raw Silica Brick', 'An unfired pale grey-white brick of crushed quartz bonded with lime.'),
    'silica_brick': ('硅砖', 'Silica Brick', 'A fired straw-yellow brick with a fine sugary grain.'),
    'raw_dolomite_brick': ('白云石砖坯', 'Raw Dolomite Brick', 'An unfired grey brick, slightly crumbly.'),
    'dolomite_brick': ('白云石砖', 'Dolomite Brick', 'A fired chalky grey-white brick.'),
    'spiegeleisen': ('镜铁', 'Spiegeleisen', 'A pig like pig iron but with bright, mirror-like crystal facets on the break.'),
    'blast_furnace_slag': ('高炉渣', 'Blast Furnace Slag', 'A glassy grey-green lump with bubbles, like dull obsidian.'),
    'molding_sand': ('型砂', 'Moulding Sand', 'A small heap of dark, damp, coal-blackened sand.'),
    'molding_flask': ('砂箱', 'Moulding Flask', 'An open wooden frame with two handles, seen from above at an angle.'),
    'wooden_pattern': ('木模', 'Wooden Pattern', 'A smooth pale wooden shape (a small wheel) with a lifting peg.'),
    'sand_mold': ('砂型', 'Sand Mould', 'A wooden flask filled with dark sand, a cavity and pouring hole in the top.'),
    'cast_iron_pot': ('铸铁锅', 'Cast Iron Pot', 'A round-bellied black iron pot with three stubby legs.'),
    'fire_grate': ('炉篦', 'Fire Grate', 'A square dark iron grid of parallel bars.'),
    'gear_blank': ('齿轮坯', 'Gear Blank', 'A thick dark iron disc with a hub and no teeth yet.'),
    'mill_roll': ('轧辊', 'Mill Roll', 'A thick grey iron cylinder with a narrower neck at each end.'),
    'rough_cylinder': ('气缸毛坯', 'Rough Cylinder', 'A hollow dark iron cylinder with flanges and a rough sandy bore.'),
    'machine_frame': ('机架', 'Machine Frame', 'A dark cast-iron bed casting with two legs and ribbed sides.'),
    'jaw_plate': ('颚板', 'Jaw Plate', 'A slab of steel with a row of sharp vertical teeth on its face.'),
    'rabble': ('搅棒', 'Rabble', 'A long iron bar with a hooked, flattened end.'),
    'sampling_spoon': ('取样勺', 'Sampling Spoon', 'A small iron ladle on a long thin handle.'),
    'angle_iron': ('角钢', 'Angle Iron', 'A length of L-section steel seen end-on at an angle.'),
    'i_beam': ('工字梁', 'I-beam', 'A length of I-section steel seen end-on at an angle.'),
    'steel_rail': ('钢轨', 'Steel Rail', 'A length of flat-bottomed rail section with a bright running surface.'),
    'safety_valve': ('安全阀', 'Safety Valve', 'A small brass valve with a lever and a weight on its end.'),
    'pressure_gauge': ('压力表', 'Pressure Gauge', 'A round brass-cased dial with a needle.'),
    'water_gauge': ('水位计', 'Water Gauge', 'A vertical glass tube between two brass fittings, half full of water.'),
    'turned_bushing': ('铜轴套', 'Turned Bushing', 'A short bright copper tube with clean turned ends.'),
    'crude_lead_screw': ('粗丝杠', 'Crude Lead Screw', 'An iron rod with a coarse, slightly uneven hand-cut thread.'),
    'lead_screw': ('丝杠', 'Lead Screw', 'An iron rod with an even machine-cut thread.'),
    'precision_lead_screw': ('精密丝杠', 'Precision Lead Screw', 'A bright steel rod with a fine, perfectly even thread.'),
    'steel_shaft': ('钢轴', 'Steel Shaft', 'A bright turned steel shaft with a keyway.'),
    'bored_cylinder': ('镗制气缸', 'Bored Cylinder', 'The cylinder casting with a mirror-bright bore.'),
    'cut_gear': ('齿轮', 'Cut Gear', 'A dark iron gear with crisp machined teeth.'),
    'machined_frame': ('精加工机架', 'Machined Frame', 'The frame casting with bright planed ways along the top.'),
    'bearing': ('轴承', 'Bearing', 'A bright steel ring inside a split housing.'),
    'valve_gear': ('阀件', 'Valve Gear', 'A small steel slide valve with ground faces and a rod.'),
}
HANDHELD = ['rabble', 'sampling_spoon']
# com.trtr.ironworks.CastLooks reports trtr:casting as the place of the casting in CastIron.Casting, divided by a hundred.
CASTINGS = ['grate', 'pot', 'pipe', 'gear_blank', 'roll', 'cylinder', 'frame', 'anvil', 'jaw_plate', 'cannon', 'cannon_ball', 'rail_chair']
for name in ['wooden_pattern', 'sand_mold']:
    item_looks(name, 'casting', {place / 100: f'{name}_{casting}' for place, casting in enumerate(CASTINGS, 1)})
for name, (zh, en, look) in ITEMS.items():
    if name not in ('wooden_pattern', 'sand_mold'):
        item_model(name, parent='minecraft:item/handheld' if name in HANDHELD else 'minecraft:item/generated')
    want(f'item/{name}', f'item `{name}`', look)

# ---- tags
tag('block', 'refractory/tier_4', ['trtr:silica_bricks'])
tag('block', 'refractory/tier_5', ['trtr:dolomite_bricks'])
tag('block', 'lining/acidic', ['trtr:silica_bricks'])
tag('block', 'lining/basic', ['trtr:dolomite_bricks'])
tag('block', 'mortar_bonded', ['trtr:silica_bricks', 'trtr:dolomite_bricks'])
tag('block', 'chimney', ['trtr:silica_bricks', 'trtr:dolomite_bricks'])
# the bell sits on the throat and touches the top of the cavity, so it has to count as an opening part too
tag('block', 'furnace_opening', ['trtr:blast_tuyere', 'trtr:iron_tap_hole', 'trtr:slag_notch', 'trtr:charging_bell'])
# a gas offtake beside the bell lies over the throat; gas pipes and flues let into a furnace count as openings
tag('block', 'furnace_opening', ['trtr:gas_pipe', 'trtr:flue'])
PRECISION = {1: ['turned_bushing', 'crude_lead_screw'], 2: ['bored_cylinder', 'lead_screw'],
             3: ['precision_lead_screw', 'steel_shaft', 'cut_gear', 'machined_frame'], 4: ['bearing', 'valve_gear']}
for level in PRECISION:
    # precision/n holds every part of precision n or better
    tag('item', f'precision/{level}', [f'trtr:{name}' for grade in PRECISION if grade >= level for name in PRECISION[grade]])
tag('item', 'materials/pig_iron', ['trtr:pig_iron', 'trtr:spiegeleisen'])
tag('item', 'materials/coke', ['trtr:coke'])
tag('item', 'materials/pitch', ['trtr:coal_tar_pitch'])

# ---- second pass: fittings and coal products. Their sprites are requested in scripts/texture_requests/second_pass.md
# (written by hand, shared with other modules), not in ironworks.md.
MORE_ITEMS = {
    'centrifugal_governor': ('离心调速器', 'Centrifugal Governor'),
    'boiler_feed_pump': ('给水泵', 'Boiler Feed Pump'),
    'washed_coal': ('洗煤', 'Washed Coal'),
    'coal_refuse': ('矸石', 'Colliery Refuse'),
}
for name in MORE_ITEMS:
    item_model(name)
# what the jig throws out is pyrite and shale: thrown in water it fouls it, like tailings (environment module's tag)
tag('item', 'waste/fouls_water', ['trtr:coal_refuse'])

# ---- recipes
BRICK, FIREBRICK, PLATE, PIPE, BAR = 'minecraft:brick', 'refractory_brick', 'iron_plate', 'iron_pipe', 'wrought_iron_bar'
COPPER, PLANKS = 'minecraft:copper_ingot', '#minecraft:planks'
RECIPES = {}


def recipe(name, pattern, key, unlock_by, output=None, count=1):
    shaped(name, pattern, key, output=output, count=count)
    RECIPES[name] = unlock_by


recipe('coal_heap', ['CCC', 'CC '], {'C': 'minecraft:coal'}, 'minecraft:coal')
recipe('beehive_oven', ['BB', 'BC'], {'B': BRICK, 'C': 'minecraft:coal'}, 'minecraft:coal')
recipe('byproduct_oven', ['RR', 'RP'], {'R': FIREBRICK, 'P': PIPE}, 'coke')
# Lime is only the bond, a couple of parts in a hundred: as little as a crafting grid can say.
recipe('raw_silica_brick', ['QQQ', 'QLQ', 'QQQ'], {'Q': 'minecraft:quartz', 'L': 'lime_putty'}, 'minecraft:quartz', count=10)
recipe('silica_bricks', ['SS', 'SS'], {'S': 'silica_brick'}, 'silica_brick')
recipe('raw_dolomite_brick', ['DD', 'DC'], {'D': 'dolomite', 'C': 'minecraft:clay_ball'}, 'dolomite', count=4)
recipe('dolomite_bricks', ['DD', 'DD'], {'D': 'dolomite_brick'}, 'dolomite_brick')
recipe('blast_furnace_hearth', ['RRR', 'RPR', 'RRR'], {'R': FIREBRICK, 'P': PLATE}, 'coke')
recipe('blast_tuyere', ['RCR'], {'R': FIREBRICK, 'C': COPPER}, 'coke')
recipe('iron_tap_hole', ['R R', 'RCR'], {'R': FIREBRICK, 'C': 'minecraft:clay_ball'}, 'coke')
recipe('slag_notch', ['RCR', 'R R'], {'R': FIREBRICK, 'C': 'minecraft:clay_ball'}, 'coke')
recipe('charging_bell', [' P ', 'PPP'], {'P': PLATE}, 'coke')
recipe('hot_blast_stove', ['RRR', 'R R', 'RPR'], {'R': FIREBRICK, 'P': PIPE}, 'pig_iron')
recipe('piston_blower', ['PLP', 'PIP', 'PLP'], {'P': PLATE, 'L': 'minecraft:leather', 'I': PIPE}, 'coke')
shapeless('molding_sand', ['minecraft:sand', 'minecraft:sand', 'minecraft:clay_ball', 'minecraft:coal'], count=4)
RECIPES['molding_sand'] = 'minecraft:coal'
recipe('sand_bed', ['MM', 'MM'], {'M': 'molding_sand'}, 'molding_sand', count=4)
recipe('molding_flask', ['PSP', 'P P', 'PSP'], {'P': PLANKS, 'S': 'minecraft:stick'}, 'molding_sand')
recipe('wooden_pattern', ['PP', 'PS'], {'P': PLANKS, 'S': 'minecraft:stick'}, 'molding_sand')
write('data/trtr/recipe/sand_mold.json', {'type': 'trtr:sand_mold', 'category': 'misc'})
recipe('rabble', ['I', 'I', 'S'], {'I': BAR, 'S': 'minecraft:stick'}, 'pig_iron')
recipe('sampling_spoon', ['I ', ' S'], {'I': BAR, 'S': 'minecraft:stick'}, 'pig_iron')
recipe('puddling_furnace', ['RPR', 'R R', 'RRR'], {'R': FIREBRICK, 'P': PLATE}, 'pig_iron')
recipe('crucible_steel_furnace', ['RRR', 'RCR', 'RRR'], {'R': FIREBRICK, 'C': 'crucible'}, 'coke')
recipe('acid_converter', ['P P', 'PSP', 'PPP'], {'P': PLATE, 'S': 'silica_bricks'}, 'silica_brick')
recipe('basic_converter', ['P P', 'PSP', 'PPP'], {'P': PLATE, 'S': 'dolomite_bricks'}, 'dolomite_brick')
recipe('open_hearth', ['SSS', 'SPS', 'SSS'], {'S': 'silica_brick', 'P': PLATE}, 'silica_brick')
recipe('rolling_mill', ['G G', ' F '], {'G': 'gear_blank', 'F': 'machine_frame'}, 'machine_frame')
shapeless('safety_valve', ['turned_bushing', COPPER, 'minecraft:string'])
shapeless('pressure_gauge', ['turned_bushing', COPPER, 'glass_lens'])
shapeless('water_gauge', ['turned_bushing', 'glass_tube'])
for name in ['safety_valve', 'pressure_gauge', 'water_gauge']:
    RECIPES[name] = 'turned_bushing'
recipe('copper_boiler', ['CCC', 'C C', 'CGC'], {'C': COPPER, 'G': 'fire_grate'}, 'fire_grate')
recipe('iron_boiler', ['PPP', 'P P', 'PGP'], {'P': PLATE, 'G': 'fire_grate'}, 'fire_grate')
recipe('steel_boiler', ['PIP', 'PIP', 'PGP'], {'P': PLATE, 'I': PIPE, 'G': 'fire_grate'}, 'fire_grate')
recipe('atmospheric_engine', ['P', 'C', 'F'], {'P': PLANKS, 'C': 'rough_cylinder', 'F': 'machine_frame'}, 'rough_cylinder')
recipe('watt_engine', ['PK', 'BF'], {'P': PLANKS, 'K': 'condenser', 'B': 'bored_cylinder', 'F': 'machine_frame'},
       'bored_cylinder')
recipe('high_pressure_engine', ['SG', 'BF'], {'S': 'steel_shaft', 'G': 'cut_gear', 'B': 'bored_cylinder',
                                              'F': 'machined_frame'}, 'steel_shaft')
recipe('compound_engine', ['BSB', 'GFG'], {'S': 'steel_shaft', 'G': 'cut_gear', 'B': 'bored_cylinder',
                                           'F': 'machined_frame'}, 'steel_shaft')
recipe('steam_turbine', ['BSB', 'VFV'], {'S': 'steel_shaft', 'V': 'valve_gear', 'B': 'bearing', 'F': 'machined_frame'},
       'bearing')
recipe('treadle_lathe', ['SIS', 'PRP'], {'S': 'minecraft:stick', 'I': BAR, 'P': PLANKS, 'R': 'rope'}, BAR)
recipe('boring_mill', ['IGI', ' F '], {'I': BAR, 'G': 'gear_blank', 'F': 'machine_frame'}, 'machine_frame')
recipe('screw_lathe', ['BGB', ' F '], {'B': 'turned_bushing', 'G': 'gear_blank', 'F': 'machine_frame'}, 'machine_frame')
recipe('planer', ['LGL', ' F '], {'L': 'lead_screw', 'G': 'gear_blank', 'F': 'machine_frame'}, 'lead_screw')
recipe('grinder', ['SWS', ' F '], {'S': 'steel_shaft', 'W': 'minecraft:sandstone', 'F': 'machined_frame'}, 'steel_shaft')
recipe('rail_from_steel_rail', ['R R', 'RSR', 'R R'], {'R': 'steel_rail', 'S': 'minecraft:stick'}, 'steel_rail',
       output='minecraft:rail', count=16)
recipe('centrifugal_governor', ['I I', ' T ', ' R '], {'I': BAR, 'T': 'turned_bushing', 'R': 'rope'}, 'turned_bushing')
recipe('boiler_feed_pump', ['TP', 'LP'], {'T': 'turned_bushing', 'P': PIPE, 'L': 'minecraft:leather'}, 'turned_bushing')
for name, ingredient in RECIPES.items():
    unlock(name, ingredient)

# ---- translations
T = {}
for name, (zh, en, *_rest) in BLOCKS.items():
    T[f'block.trtr.{name}'] = (zh, en)
for name, (zh, en, _look) in ITEMS.items():
    T[f'item.trtr.{name}'] = (zh, en)
for name, (zh, en) in MORE_ITEMS.items():
    T[f'item.trtr.{name}'] = (zh, en)
T.update({
    'casting.trtr.pig': ('生铁锭', 'Pig'), 'casting.trtr.grate': ('炉篦', 'Fire grate'), 'casting.trtr.pot': ('锅', 'Pot'),
    'casting.trtr.pipe': ('铸铁管', 'Pipe'), 'casting.trtr.gear_blank': ('齿轮坯', 'Gear blank'),
    'casting.trtr.roll': ('轧辊', 'Mill roll'), 'casting.trtr.cylinder': ('气缸', 'Cylinder'),
    'casting.trtr.frame': ('机架', 'Machine frame'), 'casting.trtr.anvil': ('铁砧', 'Anvil'),
    'casting.trtr.jaw_plate': ('颚板', 'Jaw plate'),
    'casting.trtr.cannon': ('炮管', 'Cannon barrel'), 'casting.trtr.cannon_ball': ('铁弹', 'Cannon balls'), 'casting.trtr.rail_chair': ('轨枕座', 'Rail chairs'),
    'rolling.trtr.plate': ('板', 'plate'), 'rolling.trtr.angle': ('角钢', 'angle'), 'rolling.trtr.pipe': ('管', 'pipe'),
    'rolling.trtr.beam': ('工字梁', 'I-beam'), 'rolling.trtr.rail': ('钢轨', 'rail'),
    'rolling.trtr.girder': ('大梁', 'girder'),
    'tooltip.trtr.cast_iron.grey': ('灰口铁：C %s%%，Si %s%%，可切削', 'Grey iron: C %s%%, Si %s%%, machinable'),
    'tooltip.trtr.cast_iron.white': ('白口铁：C %s%%，Si %s%%，硬脆，上不了机床', 'White iron: C %s%%, Si %s%%, hard and brittle, cannot be machined'),
    'tooltip.trtr.coal_tar_pitch': ('副产焦炉的焦油在桶底沉下来，空手刮出；压阳极、电极的黏结剂', 'Tar from the by-product oven settles in the barrel; scrape it out. Binder for anodes and electrodes'),
    'tooltip.trtr.coke': ('烟煤隔绝空气烧成；撑得住高料柱', 'Coal baked without air; strong enough to carry a tall burden'),
    'tooltip.trtr.coal_heap': ('火把点着后在上面和四周盖土，闷三分钟', 'Light it, then cover the top and sides with earth for three minutes'),
    'tooltip.trtr.beehive_oven': ('核心上方要砌一间封闭的砖炉膛（四壁加顶）；每格内膛 10 块煤，出 7 块焦', 'Build a closed brick chamber over the core (four walls and a roof); 10 coal per cavity block give 7 coke'),
    'tooltip.trtr.byproduct_oven': ('核心上方要砌一间砂浆封闭的炉膛（四壁加顶）；旁边接冷凝器收焦油、氨水和煤气', 'Build a closed, mortared chamber over the core (four walls and a roof); a condenser beside it recovers tar, ammonia liquor and gas'),
    'tooltip.trtr.blast_furnace_hearth': ('放在炉底正中；内膛 3×3，高 7～11，耐火砖砂浆砌筑', 'Goes in the middle of the floor; cavity 3×3, 7 to 11 high, mortared firebrick'),
    'tooltip.trtr.blast_tuyere': ('砌在炉缸那一层的炉壁里，外面对着活塞鼓风机', 'Built into the wall at hearth level, facing a piston blower'),
    'tooltip.trtr.iron_tap_hole': ('砌在炉缸那一层；外面铺铸床，空手出铁', 'Built in at hearth level; lay casting beds outside and tap with an empty hand'),
    'tooltip.trtr.slag_notch': ('砌在炉缸那一层；空手放渣', 'Built in at hearth level; run the slag off with an empty hand'),
    'tooltip.trtr.charging_bell': ('盖在炉口正中，从这里加矿、焦、石灰石；旁边接气管就收炉顶煤气', 'Sits over the middle of the throat; charge ore, coke and limestone here; a gas pipe beside it collects the top gas'),
    'tooltip.trtr.hot_blast_stove': ('两座挨着鼓风机：风温 700 K，焦比几乎减半', 'Two beside the blower: blast at 700 K, coke nearly halved'),
    'tooltip.trtr.piston_blower': ('2 kW；出风口对着风口或转炉', '2 kW; point the outlet at a tuyere or a converter'),
    'tooltip.trtr.sand_bed': ('从出铁口外一格接一格铺成砂沟；放上砂型就浇铸件', 'Laid block by block from the tap hole; put a sand mould on it to cast'),
    'tooltip.trtr.wooden_pattern': ('对着空气右键换样子；与砂箱、型砂合成砂型，木模不消耗', 'Right-click the air to change shape; craft with a flask and sand, the pattern is kept'),
    'tooltip.trtr.puddling_furnace': ('核心上方要砌一间封闭的耐火砖炉膛，炉顶接高烟囱（烟煤要 10 节）；装生铁，1600 K 以上用搅棒搅', 'Build a closed firebrick chamber over the core with a tall chimney on top (10 flue blocks for coal); charge pig iron and stir above 1600 K'),
    'tooltip.trtr.crucible_steel_furnace': ('焦炭、鼓风、五节烟囱到 1850 K；熟铁配生铁，每埚 3 锭', 'Coke, blast and five chimney blocks reach 1850 K; wrought iron with pig, 3 ingots a pot'),
    'tooltip.trtr.acid_converter': ('硅砖衬：磷去不掉。铁水从砂沟流入，鼓风机吹约 80 秒；冷生铁要配焦炭先化开，或少量泡进铁水。衬吃薄了，空炉时拿硅砖补', 'Silica lining: phosphorus stays. Patch a thin lining with silica bricks while the vessel is empty. Iron runs in from the casting beds; blow for about 80 s. Cold pig needs coke to melt it, or a little goes into the hot metal'),
    'tooltip.trtr.basic_converter': ('白云石衬：先加石灰，后吹把磷赶进渣里；出钢时渣里的磷酸钙就是托马斯磷肥。衬吃薄了，空炉时拿白云石砖补', 'Dolomite lining, patched with dolomite bricks while the vessel is empty: add lime first, the afterblow drives phosphorus into the slag; the phosphate in the slag pours out as Thomas phosphate'),
    'tooltip.trtr.open_hearth': ('核心上方要用硅砖或白云石砖砌一间封闭炉室（≥2000 K 的砖），旁边挨两座蓄热室；用取样勺看含碳', 'Build a closed chamber of silica or dolomite brick (rated 2000 K or more) over the core, two regenerators beside it; sample with the spoon'),
    'tooltip.trtr.rolling_mill': ('3 kW；装两根轧辊，喂烧热的钢条。辊会磨薄，蹲下空手右键卸下来回炉重铸', '3 kW; fit two rolls and feed hot bars. The rolls wear thin: sneak-use with an empty hand to take them out and recast them'),
    'tooltip.trtr.copper_boiler': ('0.5 atm：大气式和瓦特机', '0.5 atm: atmospheric and Watt engines'),
    'tooltip.trtr.iron_boiler': ('5 atm：高压机', '5 atm: high-pressure engines'),
    'tooltip.trtr.steel_boiler': ('15 atm：复胀机和汽轮机', '15 atm: compound engines and turbines'),
    'tooltip.trtr.atmospheric_engine': ('4 kW，效率 1%：一块木炭十秒', '4 kW at 1%: a piece of charcoal lasts ten seconds'),
    'tooltip.trtr.watt_engine': ('10 kW，效率 4%；要飞轮', '10 kW at 4%; needs a flywheel'),
    'tooltip.trtr.high_pressure_engine': ('30 kW，效率 8%；要铆接锅炉和飞轮', '30 kW at 8%; needs a riveted boiler and a flywheel'),
    'tooltip.trtr.compound_engine': ('60 kW，效率 12%；要水管锅炉和飞轮', '60 kW at 12%; needs a water-tube boiler and a flywheel'),
    'tooltip.trtr.steam_turbine': ('150 kW，效率 18%；只带发电机', '150 kW at 18%; drives generators only'),
    'tooltip.trtr.treadle_lathe': ('空手踩踏板；精度 1', 'Work the treadle with an empty hand; precision 1'),
    'tooltip.trtr.boring_mill': ('600 W；镗灰口铁气缸，精度 2', '600 W; bores grey-iron cylinders, precision 2'),
    'tooltip.trtr.screw_lathe': ('500 W；装一根丝杠，出品精度是它加一，至多 3。丝杠的牙会磨松，主轴缺油磨得更快', '500 W; fit a lead screw: the work is one grade better, up to 3. The thread wears slack, and sooner without oil'),
    'tooltip.trtr.planer': ('800 W；刨机架、铣齿轮，精度 3', '800 W; planes frames and cuts gears, precision 3'),
    'tooltip.trtr.grinder': ('500 W；磨轴承和阀面，精度 4；钝了的车刀也拿来磨快。装一份碳化硅当砂轮，磨得快三倍', '500 W; grinds bearings and valve faces, precision 4, and puts the edge back on blunt cutters. Fit a lot of silicon carbide as the wheel and it grinds three times as fast'),
    'tooltip.trtr.silica_bricks': ('耐温 2000 K，酸性炉衬', 'Rated 2000 K, acid lining'),
    'tooltip.trtr.dolomite_bricks': ('耐温 2100 K，碱性炉衬', 'Rated 2100 K, basic lining'),
    'tooltip.trtr.spiegeleisen': ('吹完的钢水里加它：回碳、脱氧', 'Added to blown steel: restores carbon, takes up oxygen'),
    'tooltip.trtr.rabble': ('对着烧热的搅炼炉右键搅拌', 'Right-click a hot puddling furnace to stir'),
    'tooltip.trtr.sampling_spoon': ('对着平炉、搅炼炉、坩埚钢炉、停了风的转炉右键，舀一块试样', 'Right-click an open hearth, a puddling furnace, a crucible furnace or a converter at rest to take a sample'),
    'message.trtr.coke_oven.status': ('煤 %s/%s，焦炭 %s，还要 %s 秒', 'Coal %s/%s, coke %s, %s s to go'),
    'message.trtr.blast_furnace.no_furnace': ('这块部件没有砌在鼓风炉上', 'This part is not built into a blast furnace'),
    'message.trtr.blast_furnace.bad_shape': ('内膛要 3×3、高 7～11', 'The cavity must be 3×3 and 7 to 11 high'),
    'message.trtr.blast_furnace.status': ('%s · 炉缸%s · 铁水 %s 锭 · 渣 %s mol · 料柱 %s%% · %s', '%s · hearth %s · iron %s ingots · slag %s mol · burden %s%% · %s'),
    'message.trtr.blast_furnace.state.unbuilt': ('未砌成', 'Not built'),
    'message.trtr.blast_furnace.state.frozen': ('炉缸冻结（空手掏炉）', 'Hearth frozen (dig it out with an empty hand)'),
    'message.trtr.blast_furnace.state.out': ('未点火', 'Out'),
    'message.trtr.blast_furnace.state.blowing_in': ('烘炉', 'Blowing in'),
    'message.trtr.blast_furnace.state.no_blast': ('没有风', 'No blast'),
    'message.trtr.blast_furnace.state.slag_bound': ('渣满了，先出渣', 'Full of slag: run it off'),
    'message.trtr.blast_furnace.state.cold': ('炉缸偏冷，焦炭不够', 'Hearth running cold: not enough coke'),
    'message.trtr.blast_furnace.state.running': ('出铁中', 'Running'),
    'message.trtr.blast_furnace.state.no_burden': ('没有炉料', 'No burden'),
    'message.trtr.blast_furnace.frozen': ('炉缸冻住了，放不出铁', 'The hearth is frozen: nothing will run'),
    'message.trtr.blast_furnace.nothing_to_tap': ('炉缸里的铁水还不够一锭', 'Less than one ingot of iron in the hearth'),
    'message.trtr.blast_furnace.no_channel': ('出铁口外面没有铸床', 'No casting bed outside the tap hole'),
    'message.trtr.blast_furnace.tapped': ('出铁 %s 锭，炉缸里还剩 %s 锭', 'Tapped %s ingots, %s left in the hearth'),
    'message.trtr.boiler.not_feed_water': ('锅炉只喝清水，或者加了纯碱、盐酸洗垢的水', 'A boiler takes clean water, or water with soda, or with muriatic acid to clear the scale'),
    'message.trtr.blast_furnace.charcoal_crushed': ('木炭太脆，九格以上的炉子会把它压成粉；换焦炭', 'Charcoal is too weak for a shaft over nine blocks: it would be crushed. Use coke'),
    'message.trtr.blast_furnace.anthracite_cold': ('无烟煤要热风才烧得起来，先把热风烧到 550 K', 'Anthracite needs a hot blast: bring the blast to 550 K first'),
    'message.trtr.blast_furnace.no_slag': ('没有渣可放', 'No slag to run off'),
    'message.trtr.blast_furnace.slag_tapped': ('放出 %s 块渣', 'Ran off %s pieces of slag'),
    'message.trtr.hot_blast_stove': ('格子砖%s', 'The chequerwork: %s'),
    'message.trtr.piston_blower.no_target': ('出风口前没有风口或转炉', 'No tuyere or converter in front of the outlet'),
    'message.trtr.piston_blower.status': ('风管%s · %s', 'Blast main: %s · %s'),
    'message.trtr.sand_bed.empty': ('空的（%s）', 'Empty (%s)'),
    'message.trtr.sand_bed.hot': ('%s 还没凝固', 'The %s has not set yet'),
    'message.trtr.sand_bed.solid': ('%s 可以取了', 'The %s is ready'),
    'message.trtr.converter.patch_empty': ('先倒空炉子再补衬', 'Empty the vessel before patching its lining'),
    'message.trtr.converter.empty': ('空炉 · 炉衬 %s%%', 'Empty · lining %s%%'),
    'message.trtr.converter.status': ('%s 锭 · %s · 已吹 %s 秒 · 炉衬 %s%%', '%s ingots · %s · blown %s s · lining %s%%'),
    'message.trtr.converter.poured': ('出钢 %s 根', 'Poured %s bars of steel'),
    'message.trtr.converter.skull': ('出钢 %s 根；含硅低，吹不热，%s 锭凝在炉里，下一炉再化', 'Poured %s bars; low in silicon, it blew cold, and %s ingots froze to the lining for the next heat to melt'),
    'message.trtr.converter.cold': ('铁水 %s 锭 · 冷料 %s 锭 · 焦炭 %s 块 · %s，%s · 炉衬 %s%%', 'Hot metal %s ingots · cold %s ingots · coke %s · %s, %s · lining %s%%'),
    'message.trtr.converter.frozen': ('冷料太多，整炉凝死了（%s 锭）；空手凿出来', 'Too much cold metal: the heat has frozen (%s ingots); dig it out by hand'),
    'message.trtr.converter.dug_out': ('凿出凝铁 %s 锭，炉衬伤了一截', 'Dug out %s pigs of frozen metal; the lining took the damage'),
    'message.trtr.converter.lime': ('石灰 %s / 要 %s mol · 能出磷肥 %s 份', 'lime %s of %s mol needed · good for %s pieces of phosphate'),
    'message.trtr.converter.flame.waiting': ('等待鼓风', 'waiting for blast'),
    'message.trtr.converter.flame.silicon': ('火焰短、暗红、多火星', 'short dull-red flame, many sparks'),
    'message.trtr.converter.flame.carbon': ('火焰长、亮白、轰鸣', 'long white roaring flame'),
    'message.trtr.converter.flame.afterblow': ('火焰已落，浓烟', 'flame dropped, dense fume'),
    'message.trtr.converter.flame.end': ('火焰骤落', 'the flame has dropped'),
    'message.trtr.converter.flame.overblown': ('棕烟', 'brown smoke'),
    'message.trtr.puddling.status': ('%s · 燃料 %s · 生铁 %s 锭 · %s', '%s · fuel %s · pig %s ingots · %s'),
    'message.trtr.crucible_steel.status': ('%s · 燃料 %s · 装料 %s 锭 · %s · 还要 %s 秒', '%s · fuel %s · charge %s ingots · %s · %s s to go'),
    'message.trtr.open_hearth.status': ('%s · 燃料 %s · 蓄热室 %s · 熔池 %s 锭 · %s · %s 秒', '%s · fuel %s · regenerators %s · bath %s ingots · %s · %s s'),
    'message.trtr.rolling_mill.status': ('孔型：%s · 轧辊 %s · 坯 %s · 成品 %s · %s', 'Pass: %s · rolls %s · stock %s · product %s · %s'),
    'message.trtr.rolling_mill.none': ('就绪', 'ready'), 'message.trtr.rolling_mill.too_cold': ('坯料不够热', 'stock too cold'),
    'message.trtr.rolling_mill.too_few': ('坯料不够', 'not enough stock'),
    'message.trtr.rolling_mill.slaggy': ('夹渣的熟铁轧不成型钢', 'slaggy wrought iron will not roll into sections'),
    'message.trtr.rolling_mill.no_rolls': ('要装两根轧辊', 'needs two rolls'),
    'message.trtr.rolling_mill.worn_rolls': ('轧辊磨薄了，孔型轧不准：蹲下空手右键卸下来，换新的', 'the rolls are worn thin and no longer roll true: sneak-use to take them out and fit new ones'),
    'message.trtr.boiler.status': ('%s · 燃料 %s MJ · 压力 %s · 水位 %s · %s · %s', '%s · fuel %s MJ · pressure %s · water %s · %s · %s'),
    'message.trtr.boiler.fired': ('烧着', 'Fired'), 'message.trtr.boiler.cold': ('熄火', 'Cold'),
    'message.trtr.boiler.valve': ('有安全阀', 'safety valve fitted'), 'message.trtr.boiler.no_valve': ('没有安全阀', 'no safety valve'),
    'message.trtr.steam_engine.status': ('%s · %s', '%s · %s'),
    'message.trtr.steam_engine.running': ('运转', 'Running'), 'message.trtr.steam_engine.no_boiler': ('旁边没有锅炉', 'No boiler beside it'),
    'message.trtr.steam_engine.weak_boiler': ('锅炉压力档次不够', 'The boiler cannot hold the pressure'),
    'message.trtr.steam_engine.no_water': ('锅炉没水', 'Boiler out of water'),
    'message.trtr.steam_engine.no_steam': ('汽不够', 'Not enough steam'),
    'message.trtr.steam_engine.no_flywheel': ('传动里要有飞轮', 'Needs a flywheel on the shafting'),
    'message.trtr.steam_engine.no_generator': ('汽轮机只带发电机', 'A turbine drives generators only'),
    'message.trtr.steam_engine.tripped': ('超速脱扣；空手复位', 'Tripped on overspeed; reset it by hand'),
    'message.trtr.steam_engine.self_acting': ('自己走冲程', 'self-acting'),
    'message.trtr.steam_engine.governed': ('装着调速器', 'governed'),
    'message.trtr.steam_engine.hand_throttle': ('手定汽门 %s%%（潜行右键换档）', 'hand throttle %s%% (sneak-click to change)'),
    'message.trtr.boiler.needs_fire': ('无烟煤火把点不着：先用木柴或煤把火烧起来再加', 'Anthracite will not take from a torch: get a fire going on wood or coal first'),
    'tooltip.trtr.washed_coal': ('跳汰机洗过的烟煤：硫少六成、灰少一半；炼出的焦炭硫低', 'Coal washed in the jig: six tenths of the sulfur and half the ash gone; it makes low-sulfur coke'),
    'tooltip.trtr.coal_refuse': ('洗煤沉下来的黄铁矿和矸石；扔进水里会把水弄脏', 'The pyrite and shale the jig sank; fouls water it is thrown into'),
    'tooltip.trtr.lignite': ('褐煤：水分大，热值不到烟煤的三分之二，火软；炼不成焦', 'Lignite: wet, under two thirds of the heat of coal, a soft fire; it will not coke'),
    'tooltip.trtr.anthracite': ('无烟煤：热值高、火硬、烧得久；火把点不着，要加在烧热的火上；炼不成焦', 'Anthracite: high heat, a hard long fire; a torch will not light it, add it to a hot fire; it will not coke'),
    'message.trtr.boiler.feed_on': ('给水泵开着', 'feed pump running'),
    'message.trtr.boiler.feed_off': ('给水泵停着', 'feed pump idle'),
    'tooltip.trtr.centrifugal_governor': ('装在蒸汽机上：汽门跟着负荷走，不超速、不白耗汽', 'Fit it to a steam engine: the throttle follows the load, no racing and no wasted steam'),
    'tooltip.trtr.boiler_feed_pump': ('装在锅炉上，挨着水或装水的容器：水位低于一半自己补水（要有汽压）', 'Fit it to a boiler beside water or a vessel of water: it feeds when the level falls below half (needs steam pressure)'),
    'message.trtr.machine_tool.wobbles': ('主轴晃，车不圆，先修轴承', 'the spindle wobbles and cuts nothing true: mend its bearing'),
    'message.trtr.machine_tool.blunt': ('刀钝了，拿磨床磨快', 'the cutter is blunt: put it on the grinder'),
    'message.trtr.machine_tool.wheel_worn': ('砂轮快磨光了', 'the wheel is nearly worn away'),
    'message.trtr.machine_tool.slack_screw': ('丝杠磨松了，当低一档的用', 'the lead screw is slack and works a grade lower'),
    'tooltip.trtr.wear.edge': ('刃钝了 %s 成', 'Blunted: %s tenths'), 'tooltip.trtr.wear.thread': ('牙磨松了 %s 成', 'Thread worn: %s tenths'),
    'message.trtr.machine_tool.status': ('精度 %s · 料 %s · 成品 %s · 进度 %s%%', 'Precision %s · stock %s · done %s · progress %s%%'),
})
# substances this module defines that show in gas-holder and vessel status lines (docs/035 section 4.2)
T['substance.trtr.methane'] = ('甲烷', 'Methane')
T['substance.trtr.coal_tar'] = ('煤焦油', 'Coal Tar')
T['substance.trtr.magnesium_oxide'] = ('氧化镁', 'Magnesium Oxide')
# One usage line each (shown by integration.UsageTooltips): IronworksModule.machined / screwPrecision, BoilerBlockEntity,
# SteamRules (valve at 1.1x the drum, burst at 1.5x, dry for 30 s), SandBedBlockEntity, RollingMillBlockEntity.
T.update({
    'tooltip.trtr.coked_heap': ('烧透的焦堆，挖开得焦炭', 'A burnt-through heap: dig it for coke'),
    'tooltip.trtr.raw_silica_brick': ('入窑烧到 1700 K 才成硅砖', 'Fire it to 1700 K'),
    'tooltip.trtr.raw_dolomite_brick': ('入窑烧到 1700 K 才成白云石砖', 'Fire it to 1700 K'),
    'tooltip.trtr.molding_flask': ('和型砂、木模合成砂型；浇完从砂沟上收回', 'Craft with moulding sand and a pattern for a sand mould; you get it back from the sand bed after the pour'),
    'tooltip.trtr.sand_mold': ('放在出铁口前的砂沟上，出铁时浇成铸件', 'Set it on the sand bed before the tap hole; tapping casts it'),
    'tooltip.trtr.gear_blank': ('灰口铁的才能上刨铣床铣成齿轮', 'Only grey iron goes on the planer to be cut into a gear'),
    'tooltip.trtr.jaw_plate': ('装在颚式破碎机上，碎得快一倍。用钢包浇，钢里掺锰到 13% 就越砸越硬，最耐磨；铸床上浇的生铁板容易崩',
                               'Fit it to a jaw crusher to crush twice as fast. Cast it from a steel ladle: with 13% manganese it hardens under the blows and lasts longest; pig iron from the casting bed chips'),
    'tooltip.trtr.jaw_plate_life': ('还能碎 %s / %s 块', 'Good for %s of %s chunks'),
    'message.trtr.jaw_plate.none': ('自带的光板', 'Plain jaws'),
    'message.trtr.jaw_plate.left': ('颚板还能碎 %s 块', 'Jaw plate good for %s chunks'),
    'tooltip.trtr.mill_roll': ('对着轧机右键装上，装两根才轧', 'Use on the rolling mill to fit it; it takes two'),
    'tooltip.trtr.rough_cylinder': ('灰口铁的才能上镗床镗成气缸', 'Only grey iron goes on the boring mill'),
    'tooltip.trtr.machine_frame': ('灰口铁的才能上刨铣床刨成精加工机架', 'Only grey iron goes on the planer'),
    'tooltip.trtr.steel_rail': ('合成格里六根配一根木棍出 16 段铁轨', 'Six with a stick make sixteen rails'),
    'tooltip.trtr.safety_valve': ('对着锅炉右键装上：汽压超过汽包的 1.1 倍就放汽；没有它，到 1.5 倍锅炉炸裂',
                                  'Use on a boiler to fit it: vents above 1.1 times the drum; without it the boiler bursts at 1.5'),
    'tooltip.trtr.pressure_gauge': ('对着锅炉右键装上，读得到汽压', 'Use on a boiler to fit it and read the pressure'),
    'tooltip.trtr.water_gauge': ('对着锅炉右键装上，读得到水位；烧干 30 秒锅炉就炸', 'Use on a boiler to fit it and read the water; thirty seconds dry and the boiler blows'),
    'tooltip.trtr.crude_lead_screw': ('装进丝杠车床（精度 1），车铁条出丝杠', 'Fit it in the screw lathe (precision 1) to turn a bar into a lead screw'),
    'tooltip.trtr.lead_screw': ('装进丝杠车床（精度 2），车铁条出精密丝杠；刨铣床也要它', 'Fit it in the screw lathe (precision 2) to turn a bar into a precision screw; the planer needs one too'),
    'tooltip.trtr.precision_lead_screw': ('装进丝杠车床（精度 3），车铁条出钢轴', 'Fit it in the screw lathe (precision 3) to turn bars into steel shafts'),
})
write('data/trtr/trtr/economy/gaps_ironworks.json', {'values': {'trtr:jaw_plate': {'0': 10.0, '8': 4.0}}})
lang(T)

# ---- texture request list
lines = ['# Texture requests: ironworks module (M4a)', '',
         'The item sprites of `scripts/generate_m4a_ironworks_data.py`. Block models and the textures they use come from',
         '`scripts/ironworks_models.py`, `scripts/paint_ironworks_textures.py` and `scripts/paint_upgrade_fire_textures.py`.',
         'All are 16x16, under `assets/trtr/textures/`.', '', '| Path | Used by | Description |', '|---|---|---|']
for path, used_by, description in REQUESTS:
    lines.append(f'| `{path}.png` | {used_by} | {description} |')
lines += ['', 'Not requested: pig iron is the `pig_iron` of the bloomery module; steel bars, plates and pipes are the forge module\'s `wrought_iron_bar`, `iron_plate` and',
          '`iron_pipe` carrying a steel composition; cast iron pipe and the cast anvil are the fluids and forge modules\' items.',
          'Patterns and sand moulds have one sprite per casting, painted by `scripts/paint_upgrade_fire_textures.py`.', '']
(Path(__file__).resolve().parent / 'texture_requests' / 'ironworks.md').write_text('\n'.join(lines), encoding='utf-8')

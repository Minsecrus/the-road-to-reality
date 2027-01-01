"""M4b chemworks (docs/014 M4b): cement and concrete. Recipes, models, loot, tags, translations.

Kiln, millstone and curing behaviour live in code (com.trtr.chemworks, com.trtr.process.CementRules).
Textures are painted by scripts/paint_upgrade_chem_textures.py (devices, salts and products) and
scripts/paint_metals_group_textures.py (cement items and concrete); the list with descriptions is
scripts/texture_requests/chemworks.md. scripts/render_models.py draws the models without a client.
The collision shapes in com.trtr.chemworks.DeviceShapes follow the geometry below.
"""
from trtr_gen import (WATER_PAIL, FACING_ROTATION, block_item_model, block_loot, drops_self, item_model, lang, liquid_levels, overlay_states, pool, running_states,
                      shaped, shapeless, surface_model, tag, unlock, write)

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]

# ---- geometry: every device is drawn facing north from elevations, one sprite per side of the machine.
# A face shows the part of its elevation that lies in front of it, so a protruding pipe or flange is painted
# where it is seen.
ELEVATION = {'north': '#front', 'south': '#side', 'west': '#side', 'east': '#side', 'up': '#top', 'down': '#top'}


def flat_uv(face, a, b, mirror):
    """The sprite rectangle straight in front of the face. mirror: the east side reads the side elevation from
    the front like the west side does, for machines whose front and back halves differ."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {'down': [x0, 16 - z1, x1, 16 - z0], 'up': [x0, z0, x1, z1],
            'north': [16 - x1, 16 - y1, 16 - x0, 16 - y0], 'south': [x0, 16 - y1, x1, 16 - y0],
            'west': [z0, 16 - y1, z1, 16 - y0],
            'east': [z1, 16 - y1, z0, 16 - y0] if mirror else [16 - z1, 16 - y1, 16 - z0, 16 - y0]}[face]


def part(a, b, mirror=False, skins=None, **own):
    """One box. own: face='#texture', face=('#texture', uv) or face=None to leave a hidden face out."""
    edges = {'down': a[1] == 0, 'up': b[1] == 16, 'north': a[2] == 0, 'south': b[2] == 16,
             'west': a[0] == 0, 'east': b[0] == 16}
    faces = {}
    for face, skin in {**ELEVATION, **(skins or {}), **own}.items():
        if skin is None:
            continue
        texture, uv = skin if isinstance(skin, tuple) else (skin, flat_uv(face, a, b, mirror))
        faces[face] = {'uv': uv, 'texture': texture, **({'cullface': face} if edges[face] else {})}
    return {'from': a, 'to': b, 'faces': faces}


def only(a, b, **own):
    """A box of which only the named faces are drawn."""
    return part(a, b, skins=dict.fromkeys(ELEVATION), **own)


def ring(a, b, wall=1, **own):
    """Four walls around an open middle; the ends of the west and east walls are hidden and left out."""
    (x0, y0, z0), (x1, y1, z1) = a, b
    return [part([x0, y0, z0], [x1, y1, z0 + wall], **own), part([x0, y0, z1 - wall], [x1, y1, z1], **own),
            part([x0, y0, z0 + wall], [x0 + wall, y1, z1 - wall], **{**own, 'north': None, 'south': None}),
            part([x1 - wall, y0, z0 + wall], [x1, y1, z1 - wall], **{**own, 'north': None, 'south': None})]


def corners(size, y0, y1, x0=0, x1=16, **own):
    return [part([x, y0, z], [x + size, y1, z + size], **own) for x in (x0, x1 - size) for z in (x0, x1 - size)]


# Round bodies as three or four crossed boxes: half extents along the two cross axes.
STEPS = {5: ((5, 3), (4, 4), (3, 5)), 6: ((6, 3), (5, 5), (3, 6)), 7: ((7, 3), (6, 5), (5, 6), (3, 7)),
         8: ((8, 3), (7, 5), (5, 7), (3, 8))}


def upright(radius, y0, y1, **own):
    return [part([8 - w, y0, 8 - d], [8 + w, y1, 8 + d], **own) for w, d in STEPS[radius]]


def lying(radius, z0, z1, **own):
    return [part([8 - w, 8 - h, z0], [8 + w, 8 + h, z1], **own) for w, h in STEPS[radius]]


def pipe_ends(depth):
    """Round stubs on both sides and the back, where a gas pipe meets the machine."""
    return [part([0, 6, 6], [depth, 10, 10], east=None), part([16 - depth, 6, 6], [16, 10, 10], west=None),
            part([6, 6, 16 - depth], [10, 10, 16], north=None)]


def flange_ends():
    """Flat flanges for the pipes on machines whose walls reach almost to the edge of the block."""
    tall, flat, low = ('#side', [5, 5, 6, 11]), ('#side', [5, 5, 11, 6]), ('#side', [5, 10, 11, 11])
    return [*[part([x, 5, 5], [x + 1, 11, 11], **{hidden: None}, north=tall, south=tall, up=tall, down=tall)
              for x, hidden in ((0, 'east'), (15, 'west'))],
            part([5, 5, 15], [11, 11, 16], north=None, west=tall, east=tall, up=flat, down=low)]


def plate(a, b, **own):
    """A fitting on the front: its edges repeat the border of its own picture."""
    u0, u1, v0, v1 = 16 - b[0], 16 - a[0], 16 - b[1], 16 - a[1]
    return part(a, b, **{'south': None, 'up': ('#front', [u0, v0, u1, v0 + 1]), 'down': ('#front', [u0, v1 - 1, u1, v1]),
                         'east': ('#front', [u0, v0, u0 + 1, v1]), 'west': ('#front', [u1 - 1, v0, u1, v1]), **own})


def block_model(name, textures, elements, render_type=None):
    particle = textures.get('side') or next(iter(textures.values()))
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/block', **({'render_type': f'minecraft:{render_type}'} if render_type else {}),
        'textures': {**{key: f'trtr:block/{value}' for key, value in textures.items()},
                     'particle': f'trtr:block/{particle}'},
        'elements': elements})


def facing_state(name, models=None):
    """One variant per facing; models: extra state key -> model name."""
    variants = {}
    for facing, rotation in FACING_ROTATION.items():
        for state, model in (models or {'': name}).items():
            variants[f'facing={facing}' + (f',{state}' if state else '')] = {
                'model': f'trtr:block/{model}', **({'y': rotation} if rotation else {})}
    write(f'assets/trtr/blockstates/{name}.json', {'variants': variants})


def elevations(name, *views):
    return {view: f'{name}_{view}' for view in views}
ITEMS = ['cement_raw_mix', 'cement_raw_meal', 'cement_clinker', 'ground_clinker', 'cement', 'reinforcing_bar']
CUBES = {'formwork': 'axe', 'fresh_concrete': 'shovel', 'fresh_reinforced_concrete': 'shovel',
         'cast_concrete': 'pickaxe', 'reinforced_concrete': 'pickaxe'}

for name in ITEMS:
    item_model(name)

for name, tool in CUBES.items():
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}}
        if name != 'formwork' else {
        'parent': 'minecraft:block/cube_column',
        'textures': {'side': 'trtr:block/formwork', 'end': 'trtr:block/formwork_top'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')

# Rotary kiln: a brick-lined drum lying on rollers, driven by its girth gear; hood and mouth in front, the raw
# meal hopper over the back end. The front rollers are hidden behind the hood.
KILN = {'south': '#back', 'mirror': True}
block_model('cement_kiln', elevations('cement_kiln', 'front', 'side', 'top', 'back'), [
    # bed beams, and the rollers under both tyres
    *[part([x, 0, 1], [x + 3, 2, 15], **KILN) for x in (2, 11)],
    *[part([x, 2, 11], [x + 3, 4, 13], **KILN) for x in (2, 11)],
    *lying(5, 2, 15, **KILN), *lying(6, 11, 13, **KILN),
    *lying(8, 7, 9, **KILN),
    part([6, 6, 15], [10, 10, 16], north=None, **KILN),
    # firing hood around the mouth
    part([2, 2, 0], [5, 14, 2], **KILN), part([11, 2, 0], [14, 14, 2], **KILN),
    part([5, 2, 0], [11, 5, 2], west=None, east=None, **KILN), part([5, 11, 0], [11, 14, 2], west=None, east=None, **KILN),
    part([5, 12, 12], [11, 16, 16], down=None, **KILN)])
facing_state('cement_kiln')
running_states('cement_kiln', ['cement_kiln_side', 'cement_kiln_top'])  # the shell blurs while the kiln turns
block_item_model('cement_kiln')
tag('block', 'mineable/pickaxe', ['trtr:cement_kiln'], 'minecraft')

for name in ['cement_kiln', 'formwork', 'cast_concrete', 'reinforced_concrete']:
    drops_self(name)
# Concrete dug out before it has set is only wet stones.
for name in ['fresh_concrete', 'fresh_reinforced_concrete']:
    block_loot(name, [pool('minecraft:gravel', SURVIVES)])

# ---- recipes
shapeless('cement_raw_mix', ['limestone', 'limestone', 'minecraft:clay_ball', 'minecraft:sand'], count=4)
shapeless('cement', ['ground_clinker'] * 8 + ['gypsum_powder'], count=8)
shaped('formwork', ['PSP', 'S S', 'PSP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, count=4)
shapeless('fresh_concrete', ['cement'] + ['minecraft:sand'] * 2 + ['minecraft:gravel'] * 4 + [WATER_PAIL],
          count=4)
shaped('reinforcing_bar', ['I', 'I', 'I'], {'I': 'minecraft:iron_ingot'}, count=4)
shapeless('fresh_reinforced_concrete', ['fresh_concrete'] * 4 + ['reinforcing_bar'], count=4)
shaped('cement_kiln', ['RIR', 'IGI', 'RIR'],
       {'R': 'refractory_bricks', 'I': 'minecraft:iron_ingot', 'G': 'gearbox'})
for recipe, ingredient in [('cement_raw_mix', 'limestone'), ('cement_kiln', 'cement_raw_mix'),
                           ('cement', 'ground_clinker'), ('fresh_concrete', 'cement'), ('formwork', 'cement'),
                           ('reinforcing_bar', 'cement'), ('fresh_reinforced_concrete', 'reinforcing_bar')]:
    unlock(recipe, ingredient)

lang({
 'item.trtr.cement_raw_mix': ('水泥生料', 'Cement Raw Mix'),
 'item.trtr.cement_raw_meal': ('水泥生料粉', 'Cement Raw Meal'),
 'item.trtr.cement_clinker': ('水泥熟料', 'Cement Clinker'),
 'item.trtr.ground_clinker': ('熟料粉', 'Ground Clinker'),
 'item.trtr.cement': ('水泥', 'Cement'), 'item.trtr.reinforcing_bar': ('钢筋', 'Reinforcing Bar'),
 'block.trtr.cement_kiln': ('水泥回转窑', 'Rotary Cement Kiln'), 'block.trtr.formwork': ('模板', 'Formwork'),
 'block.trtr.fresh_concrete': ('新拌混凝土', 'Fresh Concrete'),
 'block.trtr.fresh_reinforced_concrete': ('新拌钢筋混凝土', 'Fresh Reinforced Concrete'),
 'block.trtr.cast_concrete': ('素混凝土', 'Plain Concrete'),
 'block.trtr.reinforced_concrete': ('钢筋混凝土', 'Reinforced Concrete'),
 'substance.trtr.alite': ('硅酸三钙', 'Tricalcium silicate'),
 'message.trtr.cement_kiln': ('%s · 转速 %s%% · 燃料 %s · 生料 %s · 熟料 %s',
                              '%s · speed %s%% · fuel %s · meal %s · clinker %s'),
 'message.trtr.concrete_setting': ('还要 %s 秒才硬', 'Sets in %s more seconds'),
 'message.trtr.concrete_hard': ('已经硬了', 'It has set'),
 'tooltip.trtr.cement_raw_mix': ('用磨盘磨细再进窑', 'Grind it in a millstone before firing'),
 'tooltip.trtr.cement_raw_meal': ('进水泥回转窑烧成熟料', 'Fire it in the rotary cement kiln'),
 'tooltip.trtr.cement_clinker': ('用磨盘磨成熟料粉', 'Grind it in a millstone'),
 'tooltip.trtr.ground_clinker': ('掺一点石膏粉才不会一加水就结块', 'Needs a little gypsum, or it sets the moment it is wetted'),
 'tooltip.trtr.cement_kiln': ('接机械动力；木炭烧得够热，木柴不够；转得慢窑温上不去',
                              'Needs mechanical power. Charcoal is hot enough, firewood is not; a slow drum stays too cool'),
 'tooltip.trtr.formwork': ('围住四面、托住底，再浇混凝土', 'Close in the sides and the bottom, then pour'),
 'tooltip.trtr.fresh_concrete': ('只能浇在四面围住、有底的地方；10 分钟硬化，拆模早了会塌',
                                 'Pour only where the sides are closed and the bottom is solid. Sets in 10 minutes; strip it early and it slumps'),
 'tooltip.trtr.fresh_reinforced_concrete': ('浇法与新拌混凝土相同，硬化后能架梁和悬挑',
                                            'Poured like fresh concrete; once set it can span and overhang'),
 'tooltip.trtr.cast_concrete': ('只受压：下面必须有支点', 'Strong only in compression: it must rest on something'),
 'tooltip.trtr.reinforced_concrete': ('梁跨 12 格，悬挑 3 格', 'Spans 12 blocks, overhangs 3'),
})

# ======================================================================
# M4b 酸与碱（docs/014）：硝田、硫酸、盐酸与芒硝、硝酸、纯碱、苛化、漂白、化肥。
# ======================================================================

ACID_ITEMS = ['nitre_dirt', 'saltpeter', 'salt_cake', 'black_ash_charge', 'black_ash', 'soda_ash',
              'caustic_soda', 'bleaching_powder', 'platinum_net', 'vanadium_catalyst', 'vanadium_slag',
              'ground_vanadium_slag', 'vanadium_charge', 'roasted_vanadium_slag']
for name in ACID_ITEMS:
    item_model(name)


def device(name, tool, textures, elements, render_type=None, facing=True):
    block_model(name, textures, elements, render_type)
    if facing:
        facing_state(name)
    else:
        write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
    drops_self(name)


# 硝田：四根角桩、一圈矮板墙，中间堆着沤肥的土
BED = {'north': '#side'}
SOIL = {face: ('#top', [4, 7, 12, 8]) for face in ['north', 'south', 'west', 'east']}
device('nitre_bed', 'axe', elevations('nitre_bed', 'side', 'top'), [
    *corners(2, 0, 11, **BED),
    part([2, 0, 1], [14, 10, 2], west=None, east=None, **BED), part([2, 0, 14], [14, 10, 15], west=None, east=None, **BED),
    part([1, 0, 2], [2, 10, 14], north=None, south=None), part([14, 0, 2], [15, 10, 14], north=None, south=None),
    part([2, 0, 2], [14, 8, 14], north=None, south=None, west=None, east=None),
    part([4, 8, 4], [12, 9, 12], down=None, **SOIL)], facing=False)
# How much is heaped on the bed follows `fill`: bare boards, a low layer, the full heap (the model above).
for fill, top in ((0, 1), (1, 5)):
    block_model(f'nitre_bed_{fill}', elevations('nitre_bed', 'side', 'top'), [
        *corners(2, 0, 11, **BED),
        part([2, 0, 1], [14, 10, 2], west=None, east=None, **BED), part([2, 0, 14], [14, 10, 15], west=None, east=None, **BED),
        part([1, 0, 2], [2, 10, 14], north=None, south=None), part([14, 0, 2], [15, 10, 14], north=None, south=None),
        part([2, 0, 2], [14, top, 14], north=None, south=None, west=None, east=None,
             **({'up': ('#side', [2, 2, 14, 14])} if fill == 0 else {}))])
write('assets/trtr/blockstates/nitre_bed.json', {'variants': {
    'fill=0': {'model': 'trtr:block/nitre_bed_0'}, 'fill=1': {'model': 'trtr:block/nitre_bed_1'}, 'fill=2': {'model': 'trtr:block/nitre_bed'}}})

# 钟罩：薄壁玻璃罩住一只陶座浅碟，罩裙和座脚伸到下面的容器里（水封）。不透明的部分排在前面，玻璃最后画
GLASS = {face: '#glass' for face in ELEVATION}
DISH = {face: '#dish' for face in ELEVATION}
KNOB = ('#glass', [6, 1, 10, 3])
SKIRT = {face: ('#glass', [4, 10, 12, 14]) for face in ['north', 'south', 'west', 'east']}
device('bell_jar', 'pickaxe', {'glass': 'bell_jar_glass', 'dish': 'bell_jar_dish'}, [
    only([7, -5, 7], [9, 0, 9], **{face: ('#dish', [7, 12, 9, 15]) for face in SKIRT}),
    *ring([4, -4, 4], [12, 0, 12], **SKIRT, up=None, down=None),
    part([6, 0, 6], [10, 1, 10], skins=DISH, up=('#dish', [1, 2, 5, 6])), part([7, 1, 7], [9, 4, 9], skins=DISH, up=None, down=None),
    part([5, 4, 5], [11, 5, 11], skins=DISH, up=('#dish', [5, 5, 11, 11])),
    *ring([5, 5, 5], [11, 6, 11], skins=DISH, up=('#dish', [1, 1, 7, 2])),
    *ring([2, 0, 2], [14, 1, 14], skins=GLASS), *ring([3, 1, 3], [13, 10, 13], skins=GLASS, down=None),
    part([4, 10, 4], [12, 12, 12], skins=GLASS, down=None, up=('#glass', [4, 7, 12, 15])),
    part([7, 12, 7], [9, 13, 9], skins=GLASS, up=None, down=None),
    part([6, 13, 6], [10, 15, 10], skins=GLASS, up=KNOB, down=KNOB)],
    render_type='translucent', facing=False)

# 铅室：木架里吊着铅皮箱；正面开看窗和放酸嘴，两侧、背面、顶上是气管接口
device('lead_chamber', 'pickaxe', elevations('lead_chamber', 'front', 'side', 'top'), [
    part([1, 1, 1], [15, 15, 15]), *corners(2, 0, 16),
    *[part([2, y, z], [14, y + 2, z + 2], west=None, east=None) for y in (0, 14) for z in (0, 14)],
    *[part([x, y, 2], [x + 2, y + 2, 14], north=None, south=None) for y in (0, 14) for x in (0, 14)],
    *flange_ends(),
    part([5, 15, 5], [11, 16, 11], down=None, **dict.fromkeys(['north', 'south', 'west', 'east'], ('#top', [5, 5, 11, 6]))),
    plate([5, 7, 0], [11, 12, 1]), plate([7, 3, 0], [9, 5, 1])])

# 格洛弗塔：耐酸砖座、铅壳方塔，正面看得见燧石填料，顶上是淋酸槽
device('glover_tower', 'pickaxe', elevations('glover_tower', 'front', 'side', 'top'), [
    part([1, 0, 1], [15, 3, 15], up=('#side', [1, 13, 15, 14])), part([2, 3, 3], [14, 13, 14], down=None),
    part([2, 3, 2], [5, 13, 3], south=None), part([11, 3, 2], [14, 13, 3], south=None),
    part([5, 3, 2], [11, 5, 3], south=None, west=None, east=None), part([5, 11, 2], [11, 13, 3], south=None, west=None, east=None),
    part([1, 12, 1], [15, 14, 15]), *ring([2, 14, 2], [14, 16, 14], down=None),
    part([7, 14, 7], [9, 16, 9], down=None), *pipe_ends(2)])

# 盖吕萨克塔：细高的铅圆塔箍着两道铁箍，正面一根玻璃液位管
device('gay_lussac_tower', 'pickaxe', {**elevations('gay_lussac_tower', 'front', 'side', 'top'), 'glass': 'gay_lussac_tower_glass'}, [
    part([2, 0, 2], [14, 2, 14]), *upright(5, 2, 14, down=None),
    *[box for y in (5, 10) for box in upright(6, y, y + 1)],
    part([5, 14, 5], [11, 15, 11], down=None), part([6, 15, 6], [10, 16, 10], down=None), *pipe_ends(3),
    *[plate([6, y, 0], [10, y + 1, 3]) for y in (3, 12)],
    part([7, 4, 0], [9, 12, 2], up=None, down=None, north=('#glass', [0, 4, 2, 12]), south=('#glass', [2, 4, 4, 12]),
         west=('#glass', [2, 4, 4, 12]), east=('#glass', [2, 4, 4, 12]))], render_type='cutout')

# 转化器：四条腿架在火上，铆接铁壳、三道法兰，正面是装催化剂的炉门
device('contact_converter', 'pickaxe', elevations('contact_converter', 'front', 'side', 'top'), [
    *corners(2, 0, 3, 3, 13), *upright(6, 3, 13), *[box for y in (3, 8, 12) for box in upright(7, y, y + 1)],
    part([4, 13, 4], [12, 14, 12], down=None), part([5, 14, 5], [11, 15, 11], down=None),
    part([6, 15, 6], [10, 16, 10], down=None), *pipe_ends(2),
    plate([5, 4, 1], [11, 8, 2]), plate([5, 9, 1], [11, 12, 2])])
# Without a catalyst the upper door stands open on an empty shell (`fitted`).
block_model('contact_converter_open', {'front': 'contact_converter_front', 'dark': 'look/hatch_dark'}, [
    only([5.5, 9.4, 0.9], [10.5, 11.6, 0.95], north=('#dark', [0, 0, 5, 2.2])),
    part([4.4, 9, -4.9], [5, 12, 1], east=('#front', [5, 4, 11, 7]), west=('#front', [5, 4, 11, 7]), north=('#front', [5, 4, 6, 7]),
         south=None, up=('#front', [5, 4, 6, 7]), down=('#front', [5, 4, 6, 7]))])
overlay_states('contact_converter', [({'fitted': 'false'}, 'contact_converter_open')])

# 碳化塔：一节节陶筒叠起来，敞口；正面下部是刮碱的小门和接碱槽
device('carbonating_tower', 'pickaxe', elevations('carbonating_tower', 'front', 'side', 'top'), [
    part([1, 0, 1], [15, 2, 15]), *upright(5, 2, 14, down=None),
    *[box for y in (4, 8, 12) for box in upright(6, y, y + 1)],
    *ring([3, 14, 3], [13, 16, 13]), *pipe_ends(3),
    plate([5, 5, 2], [11, 8, 3]), plate([5, 2, 0], [11, 4, 3], up='#top')])

# 漂白粉室：木框铅衬的矮屋，正面有门，阶梯状的铅皮屋顶
device('bleach_chamber', 'pickaxe', elevations('bleach_chamber', 'front', 'side', 'top'), [
    part([0, 0, 0], [16, 2, 16], up=('#side', [0, 14, 16, 15])), part([1, 2, 1], [15, 12, 15], up=None, down=None),
    *corners(2, 2, 12, up=None, down=None),
    part([0, 12, 0], [16, 13, 16]), part([0, 13, 3], [16, 14, 13], down=None), part([0, 14, 6], [16, 15, 10], down=None),
    *flange_ends(), plate([4, 2, 0], [12, 11, 1])])

# 铅锅：流体模块的容器（VesselKind.LEAD_EVAPORATING_PAN），本模块出数据。敞口浅锅，卷边，架在两根铁条上
PAN = {'north': '#side'}
device('lead_evaporating_pan', 'pickaxe', elevations('lead_evaporating_pan', 'side', 'top'), [
    *[part([0, 0, z], [16, 1, z + 2], **PAN, up=('#side', [0, 3, 16, 5]), down=('#side', [0, 3, 16, 5])) for z in (3, 11)],
    part([1, 1, 1], [15, 2, 15], **PAN), *ring([1, 2, 1], [15, 4, 15], up=None, down=None, **PAN),
    *ring([0, 4, 0], [16, 5, 16], 2, **PAN)], facing=False)
# The acid standing in the pan: two levels, tinted by the block colour handler from the `liquid` class.
overlay_states('lead_evaporating_pan', liquid_levels('lead_evaporating_pan', (2, 2, 14, 14, 3), (2, 2, 14, 14, 4.5)))

# 硫磺炉带 facing 与 lit：砖砌炉膛，炉口里一只铁盘盛硫磺，顶上是铁烟嘴；点燃时盘上跳着蓝火
BRICK = {'mirror': True}
HEARTH_BACK, HEARTH_CHEEK, TRAY_EDGE = ('#hearth', [3, 0, 13, 7]), ('#hearth', [3, 0, 10, 7]), ('#hearth', [4, 15, 12, 16])
for lit in [False, True]:
    suffix = '_lit' if lit else ''
    flames = [only([4, 4, z], [12, 10, z], north=('#flame', uv), south=('#flame', uv))
              for z, uv in ((5, [8, 0, 16, 6]), (3, [0, 0, 8, 6]))] if lit else []
    block_model('sulfur_burner' + suffix, {
        'front': 'sulfur_burner_front' + suffix, 'side': 'sulfur_burner_side', 'top': 'sulfur_burner_top',
        'hearth': 'sulfur_burner_hearth' + suffix, **({'flame': 'sulfur_burner_flame'} if lit else {})}, [
        part([0, 0, 0], [16, 3, 16], up=None, **BRICK), part([0, 3, 7], [16, 13, 16], north=None, down=None, **BRICK),
        part([0, 3, 0], [3, 13, 7], south=None, down=None, east=HEARTH_CHEEK, **BRICK),
        part([13, 3, 0], [16, 13, 7], south=None, down=None, west=HEARTH_CHEEK, **BRICK),
        part([3, 10, 0], [13, 13, 7], south=None, west=None, east=None, down=HEARTH_BACK),
        # 炉口两个上角的发券砖，炉底和炉膛后墙
        *[part([x, 9, 0], [x + 1, 10, 7], south=None, up=None, down=HEARTH_CHEEK, west=HEARTH_CHEEK, east=HEARTH_CHEEK)
          for x in (3, 12)],
        only([3, 2, 0], [13, 3, 7], up=('#hearth', [3, 8, 13, 15])), only([3, 3, 7], [13, 10, 8], north=HEARTH_BACK),
        part([4, 3, 1], [12, 4, 6], south=None, down=None, north=TRAY_EDGE, west=TRAY_EDGE, east=TRAY_EDGE,
             up=('#hearth', [4, 9, 12, 14])),
        part([2, 13, 2], [14, 14, 14], down=None, **BRICK), part([5, 14, 5], [11, 16, 11], down=None, **BRICK), *flames],
        render_type='cutout' if lit else None)
facing_state('sulfur_burner', {f'lit={str(lit).lower()}': 'sulfur_burner' + ('_lit' if lit else '') for lit in [False, True]})
block_item_model('sulfur_burner')
tag('block', 'mineable/pickaxe', ['trtr:sulfur_burner'], 'minecraft')
drops_self('sulfur_burner')

# ---- recipes
LEAD_SHEET = 'lead_sheet'
shaped('nitre_bed', ['P P', 'PDP', 'PPP'], {'P': '#minecraft:planks', 'D': 'minecraft:dirt'})
shapeless('bell_jar', ['glass_cylinder', 'glass_flask'])
shaped('sulfur_burner', ['R R', 'R R', 'RRR'], {'R': 'refractory_brick'})
shaped('lead_chamber', ['LLL', 'L L', 'LLL'], {'L': LEAD_SHEET})
shaped('glover_tower', ['LBL', 'L L', 'LBL'], {'L': LEAD_SHEET, 'B': 'minecraft:brick'})
shaped('gay_lussac_tower', ['LGL', 'L L', 'LGL'], {'L': LEAD_SHEET, 'G': 'glass_tube'})
shaped('contact_converter', ['IRI', 'RGR', 'IRI'], {'I': 'minecraft:iron_ingot', 'R': 'refractory_brick', 'G': 'gas_pipe'})
shaped('carbonating_tower', ['BCB', 'B B', 'BCB'], {'B': 'minecraft:brick', 'C': 'ceramic_pipe'})
shaped('bleach_chamber', ['LLL', 'L L', 'PPP'], {'L': LEAD_SHEET, 'P': '#minecraft:planks'})
shaped('lead_evaporating_pan', ['L L', 'LLL'], {'L': LEAD_SHEET})
shapeless('black_ash_charge', ['salt_cake', 'limestone', 'minecraft:charcoal'])
shapeless('black_powder', ['saltpeter'] * 6 + ['sulfur', 'charcoal_powder'], count=8)
shapeless('fuse', ['minecraft:string', 'black_powder'], count=2)
shapeless('nitre_fertilizer', ['saltpeter'])
shapeless('potash_fertilizer', ['potash'])
# A block of sylvite holds 12 mol KCl (process.geo.OreType): six measures of two, the salt beside it is left behind.
write('data/trtr/recipe/potash_fertilizer_from_sylvite.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': [{'item': 'trtr:sylvite_ore'}],
    'result': {'id': 'trtr:potash_fertilizer', 'count': 6, 'components': {'trtr:composition': {'sylvite': 2.0}}}})
# 晶体整理与化验试剂：分支逻辑在代码里（CrystalsRecipe、AssayReagentRecipe）
write('data/trtr/recipe/chem_crystals.json', {'type': 'trtr:chem_crystals', 'category': 'misc'})
for name in ['vanadium_charge_mixing', 'vanadium_catalyst_mixing']:
    write(f'data/trtr/recipe/{name}.json', {'type': f'trtr:{name}', 'category': 'misc'})
write('data/trtr/recipe/assay_mixing.json', {'type': 'trtr:assay_mixing', 'category': 'misc'})
for recipe, ingredient in [('nitre_bed', 'manure'), ('bell_jar', 'glass_flask'), ('sulfur_burner', 'sulfur'),
                           ('lead_chamber', 'lead_sheet'), ('glover_tower', 'lead_sheet'),
                           ('gay_lussac_tower', 'lead_sheet'), ('contact_converter', 'gas_pipe'),
                           ('carbonating_tower', 'ceramic_pipe'), ('bleach_chamber', 'bleaching_powder'),
                           ('lead_evaporating_pan', 'lead_sheet'), ('black_ash_charge', 'salt_cake'),
                           ('black_powder', 'saltpeter'), ('fuse', 'black_powder'),
                           ('nitre_fertilizer', 'saltpeter'), ('potash_fertilizer', 'potash'), ('potash_fertilizer_from_sylvite', 'sylvite_ore')]:
    unlock(recipe, ingredient)

# ---- chrome tanning (com.trtr.chemworks.ChromeSalts; docs/020)
for name in ['chrome_charge', 'chrome_clinker', 'chrome_salt']:
    item_model(name)
write('data/trtr/recipe/chrome_charge_mixing.json', {'type': 'trtr:chrome_charge_mixing', 'category': 'misc'})
lang({
 'item.trtr.chrome_charge': ('铬料', 'Chrome Roasting Charge'), 'item.trtr.chrome_clinker': ('铬料熟料', 'Chrome Clinker'),
 'item.trtr.chrome_salt': ('铬盐', 'Chrome Salt'),
 'substance.trtr.sodium_chromate': ('铬酸钠', 'Sodium chromate'),
 'substance.trtr.basic_chromium_sulfate': ('碱式硫酸铬', 'Basic chromium sulfate'),
 'reaction.trtr.chromite_roasting': ('铬铁矿和纯碱烧成了黄色的熟料', 'Chromite and soda fired to a yellow clinker'),
 'reaction.trtr.chromate_reduction': ('黄色的液转成了绿色', 'The yellow liquor turned green'),
 'tooltip.trtr.chrome_charge': ('进陶窑烧到 1300 K 以上。纯碱越多，焙开的矿越多', 'Fire it past 1300 K in a kiln. More soda opens more of the ore'),
 'tooltip.trtr.chrome_clinker': ('在浸出槽里泡出黄液，加硫酸和二氧化硫水，黄转绿后蒸干刮出铬盐',
                                 'Steep it for a yellow liquor, add sulfuric acid and sulfur dioxide water until it turns green, then dry it down for chrome salt'),
 'tooltip.trtr.chrome_salt': ('一份配一池清水：脱灰皮泡六小时就鞣成', 'One makes a vat of tanning liquor: delimed hides are leather in six hours'),
})

lang({
 'item.trtr.nitre_dirt': ('硝田土', 'Nitre Dirt'),
 'item.trtr.saltpeter': ('硝石', 'Saltpetre'),
 'item.trtr.salt_cake': ('芒硝', 'Salt Cake'),
 'item.trtr.black_ash_charge': ('黑灰料', 'Black Ash Charge'),
 'item.trtr.black_ash': ('黑灰', 'Black Ash'),
 'item.trtr.soda_ash': ('纯碱', 'Soda Ash'),
 'item.trtr.caustic_soda': ('烧碱', 'Caustic Soda'),
 'item.trtr.bleaching_powder': ('漂白粉', 'Bleaching Powder'),
 'item.trtr.platinum_net': ('接触法铂网', 'Contact-Process Platinum Net'),
 'item.trtr.vanadium_catalyst': ('钒触媒', 'Vanadium Catalyst'),
 'item.trtr.vanadium_slag': ('钒渣', 'Vanadium Slag'),
 'item.trtr.ground_vanadium_slag': ('钒渣粉', 'Ground Vanadium Slag'),
 'item.trtr.vanadium_charge': ('提钒料', 'Vanadium Roasting Charge'),
 'item.trtr.roasted_vanadium_slag': ('钒渣熟料', 'Roasted Vanadium Slag'),
 'block.trtr.nitre_bed': ('硝田', 'Nitre Bed'),
 'block.trtr.bell_jar': ('玻璃钟罩', 'Glass Bell Jar'),
 'block.trtr.sulfur_burner': ('硫磺炉', 'Sulfur Burner'),
 'block.trtr.lead_chamber': ('铅室', 'Lead Chamber'),
 'block.trtr.glover_tower': ('格洛弗塔', 'Glover Tower'),
 'block.trtr.gay_lussac_tower': ('盖吕萨克塔', 'Gay-Lussac Tower'),
 'block.trtr.contact_converter': ('转化器', 'Contact Converter'),
 'block.trtr.carbonating_tower': ('碳化塔', 'Carbonating Tower'),
 'block.trtr.bleach_chamber': ('漂白粉室', 'Bleach Chamber'),
 'block.trtr.lead_evaporating_pan': ('铅蒸发锅', 'Lead Evaporating Pan'),
 'substance.trtr.nitric_oxide': ('一氧化氮', 'Nitric oxide'),
 'substance.trtr.nitrogen_dioxide': ('二氧化氮', 'Nitrogen dioxide'),
 'substance.trtr.sodium_bisulfate': ('硫酸氢钠', 'Sodium bisulfate'),
 'substance.trtr.potassium_bisulfate': ('硫酸氢钾', 'Potassium bisulfate'),
 'substance.trtr.ammonium_chloride': ('氯化铵', 'Ammonium chloride'),
 'substance.trtr.ammonium_sulfate': ('硫酸铵', 'Ammonium sulfate'),
 'substance.trtr.monocalcium_phosphate': ('过磷酸钙', 'Monocalcium phosphate'),
 'substance.trtr.sodium_sulfide': ('硫化钠', 'Sodium sulfide'),
 'substance.trtr.potassium_sulfide': ('硫化钾', 'Potassium sulfide'),
 'substance.trtr.manganese_chloride': ('氯化锰', 'Manganese chloride'),
 'substance.trtr.calcium_hypochlorite': ('次氯酸钙', 'Calcium hypochlorite'),
 'substance.trtr.platinum': ('铂', 'Platinum'),
 'substance.trtr.vanadium_pentoxide': ('五氧化二钒', 'Vanadium pentoxide'),
 'substance.trtr.coulsonite': ('钒尖晶石', 'Coulsonite'),
 'substance.trtr.sodium_metavanadate': ('偏钒酸钠', 'Sodium metavanadate'),
 'substance.trtr.ammonium_metavanadate': ('偏钒酸铵', 'Ammonium metavanadate'),
 'message.trtr.nitre_bed.charging': ('装料：粪 %s/%s · 石灰 %s/%s · 草木灰 %s/%s',
                                     'Charging: manure %s/%s, lime %s/%s, ash %s/%s'),
 'message.trtr.nitre_bed.ripening': ('还要沤 %s 秒', 'Ripening: %s seconds to go'),
 'message.trtr.nitre_bed.ripe': ('熟了，空手挖出硝土', 'Ripe: dig out the nitre dirt with an empty hand'),
 'message.trtr.bell_jar.status': ('硫 %s mol · 硝石 %s mol · %s', 'Sulfur %s mol, nitre %s mol, %s'),
 'message.trtr.bell_jar.sealed': ('水封好了', 'the seal holds'),
 'message.trtr.bell_jar.dry': ('下面没有水封', 'no water seal below'),
 'message.trtr.sulfur_burner.status': ('%s · 燃料 %s · 硫 %s mol · 黄铁矿 %s mol · 铁红 %s mol',
                                       '%s · fuel %s · sulfur %s mol · pyrite %s mol · iron red %s mol'),
 'message.trtr.lead_chamber.status': ('%s/%s mB，%s%% · SO₂ %s mol · 硝石 %s mol · %s',
                                      '%s/%s mB at %s%% · SO2 %s mol · nitre %s mol · %s'),
 'message.trtr.lead_chamber.towers': ('两座回收塔都在', 'both recovery towers stand'),
 'message.trtr.lead_chamber.bare': ('没有回收塔：棕烟跑掉', 'no recovery towers: brown smoke escapes'),
 'message.trtr.contact_converter.status': ('%s K · 活性 %s%% · SO₂ %s mol · %s',
                                           '%s K · activity %s%% · SO2 %s mol · %s'),
 'message.trtr.contact_converter.in_window': ('在温度窗口里', 'in the window'),
 'message.trtr.contact_converter.out_window': ('不在 700～900 K 的窗口里', 'outside the 700-900 K window'),
 'message.trtr.carbonating_tower.status': ('%s/%s mB，%s K · CO₂ %s mol · 沉淀 %s mol',
                                           '%s/%s mB at %s K · CO2 %s mol · sediment %s mol'),
 'message.trtr.bleach_chamber.status': ('%s K · 石灰 %s mol · 氯 %s mol · 漂白粉 %s mol',
                                        '%s K · lime %s mol · chlorine %s mol · bleach %s mol'),
 'reaction.trtr.sulfur_combustion': ('硫磺烧出呛人的气', 'Burning sulfur gave a choking gas'),
 'reaction.trtr.chamber_oxidation': ('铅室的水雾里凝出了酸', 'Acid condensed in the chamber mist'),
 'reaction.trtr.nitric_oxide_oxidation': ('无色的气遇空气变棕', 'The colourless gas browned in air'),
 'reaction.trtr.contact_oxidation': ('炉气穿过热催化剂变成了白雾', 'The gas turned to white fumes over the hot catalyst'),
 'reaction.trtr.salt_cake_first': ('盐遇酸冒出刺鼻的气', 'Salt and vitriol gave a sharp gas'),
 'reaction.trtr.salt_cake_second': ('高温把盐饼烧成芒硝', 'Strong heat finished the salt cake'),
 'reaction.trtr.nitric_from_nitre': ('硝石和浓酸蒸出了硝酸', 'Nitre and vitriol distilled aqua fortis'),
 'reaction.trtr.leblanc_reduction': ('芒硝和炭烧成了黑灰', 'Salt cake and coal burned to black ash'),
 'reaction.trtr.leblanc_exchange': ('黑灰里长出了纯碱', 'Soda formed in the black ash'),
 'reaction.trtr.solvay_carbonation': ('冷的氨盐水里析出了白粉', 'A white powder settled out of the cold liquor'),
 'reaction.trtr.bicarbonate_calcination': ('小苏打一烤就轻了', 'The baking soda lost weight in the fire'),
 'reaction.trtr.ammonia_recovery': ('石灰把氨又赶了出来', 'Lime drove the ammonia out again'),
 'reaction.trtr.weldon_chlorine': ('锰泥和盐酸冒出黄绿的气', 'Manganese mud and spirit of salt gave a yellow-green gas'),
 'reaction.trtr.bleaching_powder': ('石灰吃下了氯气', 'The lime drank up the chlorine'),
 'reaction.trtr.ammonium_chloride_formation': ('两股气相遇冒白烟', 'Two gases met in white smoke'),
 'reaction.trtr.ammonium_sulfate_formation': ('氨水和酸成了氮肥', 'Ammonia and acid made a fertiliser'),
 'reaction.trtr.superphosphate': ('骨灰遇酸成了磷肥', 'Bone ash and acid made a fertiliser'),
 'reaction.trtr.vanadium_reduction': ('磁铁矿里的钒跟着铁进了铁水', 'The vanadium of the magnetite went into the iron'),
 'reaction.trtr.vanadium_blow': ('钒抢在碳前面烧进了渣', 'The vanadium burned into the slag ahead of the carbon'),
 'reaction.trtr.vanadium_roasting': ('钒渣和纯碱烧成了能泡开的熟料', 'Vanadium slag and soda fired to a clinker that water opens'),
 'reaction.trtr.vanadate_precipitation': ('氯化铵让清液落下淡黄的粉', 'Sal ammoniac dropped a pale yellow powder from the liquor'),
 'reaction.trtr.vanadate_precipitation_sulfate': ('硫酸铵让清液落下淡黄的粉', 'Ammonium sulfate dropped a pale yellow powder from the liquor'),
 'reaction.trtr.metavanadate_calcination': ('淡黄的粉烧出氨味，变成橙红', 'The pale powder gave off ammonia and turned orange'),
 'reaction.trtr.black_powder': ('硝、硫、炭一点就炸', 'Nitre, sulfur and charcoal went off with a bang'),
 'tooltip.trtr.nitre_dirt': ('在浸出槽里淋洗，硝水配草木灰液', 'Leach it; the liquor wants potash lye'),
 'tooltip.trtr.saltpeter': ('火药、肥料、铅室的硝、硝酸的料', 'Powder, fertiliser, chamber nitre, aqua fortis'),
 'tooltip.trtr.salt_cake': ('配石灰石和煤做黑灰料', 'With limestone and coal it makes black ash charge'),
 'tooltip.trtr.black_ash_charge': ('进陶窑烧到 1150 K 以上', 'Fire it past 1150 K in a kiln'),
 'tooltip.trtr.black_ash': ('在浸出槽里泡：碱进水，臭渣沉底', 'Steep it: the soda dissolves, the stinking waste stays'),
 'tooltip.trtr.soda_ash': ('玻璃、苛化、锅炉软水', 'Glass, causticising, boiler water'),
 'tooltip.trtr.caustic_soda': ('纯碱加石灰苛化、蒸干而成', 'Boiled down from causticised soda'),
 'tooltip.trtr.bleaching_powder': ('和染色羊毛合成，漂成白的；加进脏水瓶，水就能喝', 'Bleaches dyed wool white in the crafting grid; clears a bottle of foul water'),
 'tooltip.trtr.platinum_net': ('接触法催化剂；砷让它不可逆地失活', 'Contact catalyst; arsenic kills it for good'),
 'tooltip.trtr.vanadium_catalyst': ('装进转化器。不怕砷，活性七成', 'Goes in the contact converter. Shrugs off arsenic at 70% activity'),
 'tooltip.trtr.vanadium_slag': ('磨盘磨细再用', 'Grind it under the millstone'),
 'tooltip.trtr.ground_vanadium_slag': ('配纯碱做提钒料，渣里钒越多要的碱越多', 'Mix with soda ash; the richer the slag, the more soda it wants'),
 'tooltip.trtr.vanadium_charge': ('进陶窑烧到 1000 K 以上', 'Fire it past 1000 K in a kiln'),
 'tooltip.trtr.roasted_vanadium_slag': ('在浸出槽里泡：钒进水，铁红沉底。清液舀进陶缸加铵盐，浑了就过滤', 'Steep it: the vanadium dissolves, the iron red stays. Ammonium salt in a vat turns the clear liquor cloudy: filter it'),
 'tooltip.trtr.nitre_bed': ('2 粪、1 石灰、1 草木灰，沤 3 个游戏日', 'Two manure, one lime, one ash; three game days'),
 'tooltip.trtr.bell_jar': ('架在盛水的容器上，装硫和硝石，火把点燃', 'Set it over a vessel of water, charge sulfur and nitre, light it'),
 'tooltip.trtr.sulfur_burner': ('烧硫磺或焙烧黄铁矿，炉气沿气管走；黄铁矿的烟带砷',
                                'Burns sulfur or roasts pyrite into the gas line; pyrite smoke carries arsenic'),
 'tooltip.trtr.lead_chamber': ('接气管，装水和硝石；室酸至多 65%', 'Pipe in the gas, charge water and nitre; chamber acid tops at 65%'),
 'tooltip.trtr.glover_tower': ('贴着铅室砌：和盖吕萨克塔一起把硝耗降到十分之一',
                               'Build it against the chamber: with the Gay-Lussac tower it cuts the nitre tenfold'),
 'tooltip.trtr.gay_lussac_tower': ('贴着铅室砌：收回尾气里的氮氧化物', 'Build it against the chamber: it catches the brown smoke'),
 'tooltip.trtr.contact_converter': ('下面架火到 700～900 K，装铂网或钒触媒', 'Fire it to 700-900 K and fit a catalyst'),
 'tooltip.trtr.carbonating_tower': ('倒入氨盐水、接 CO₂；液温过 310 K 不析出', 'Fill with ammoniacal brine and pipe in CO2; above 310 K nothing settles'),
 'tooltip.trtr.bleach_chamber': ('摊上熟石灰，接氯气；别加热', 'Spread slaked lime and pipe in the chlorine; keep it cool'),
 'tooltip.trtr.lead_evaporating_pan': ('室酸蒸到 78% 为止，再浓蚀穿铅锅', 'Boil chamber acid to 78%; past that it eats the lead'),
})
# ---- coloured by composition: one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['cement_clinker', 'platinum_net']:
    tinted_item_model(name)

write('data/trtr/trtr/economy/gaps_chemworks.json', {'values': {'trtr:vanadium_catalyst': {'0': 20.0}}})

# Bleaching powder: eight dyed wool to a lot; the chlorine also makes foul water safe. Peroxide bleaches in the vessel (latechem.Bleaching).
tag('item', 'dyed_wool', ['minecraft:%s_wool' % c for c in ('light_gray', 'gray', 'black', 'brown', 'red', 'orange', 'yellow', 'lime', 'green',
                                                          'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink')])
shaped('bleached_wool', ['WWW', 'WBW', 'WWW'], {'W': '#trtr:dyed_wool', 'B': 'bleaching_powder'}, output='minecraft:white_wool', count=8)
write('data/trtr/recipe/chlorinated_water.json', {'type': 'trtr:tainted_mixing', 'category': 'misc',
      'ingredients': [{'item': 'trtr:foul_water_bottle'}, {'item': 'trtr:bleaching_powder'}],
      'result': {'id': 'minecraft:potion', 'count': 1, 'components': {'minecraft:potion_contents': {'potion': 'minecraft:water'}}}})
for recipe in ('bleached_wool', 'chlorinated_water'):
    unlock(recipe, 'bleaching_powder')
print('Chemworks data generated.')

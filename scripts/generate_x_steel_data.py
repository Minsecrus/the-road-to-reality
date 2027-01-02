"""Steel and glaze: glazes that fit or craze, enamelled tanks, the strand caster, the drop hammer and its dies (docs/012, docs/014)."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from model_kit.fire import Model, facing_states, plain_states
from model_kit.world import block_model, cuboid, multipart, ring, round_solid
from trtr_gen import block_item_model, block_loot, drops_self, ident, item, item_model, lang, liquid_levels, shaped, shapeless, tag, unlock, write

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr/models/item'


def grown(name, extra, key=lambda entry: tuple(sorted(entry['predicate'].values()))):
    """Add looks to an item model another script wrote; the game takes the last override that applies, so they stand in order."""
    model = json.loads((ROOT / f'{name}.json').read_text(encoding='utf-8'))
    model['overrides'] = sorted(model.get('overrides', []) + extra, key=key)
    write(f'assets/trtr/models/item/{name}.json', model)


# ---- glazes on test tiles: trtr:tile counts on from 50, three to a grade of cracks (clay.TestTileItem.look)
for glaze, source in (('ash', 'ash_glaze'), ('lead', 'lead_glaze'), ('salt', '#trtr:glaze/salt')):
    write(f'data/trtr/recipe/raw_test_tile_{glaze}_glazed.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc',
                                                                  'ingredients': [item('raw_test_tile'), item(source)],
                                                                  'result': {'id': ident('raw_test_tile'), 'count': 1, 'components': {'trtr:glaze': glaze}}})
    unlock(f'raw_test_tile_{glaze}_glazed', 'raw_test_tile')
tiles = []
for crack in range(4):
    for fit in range(3):
        look = f'test_tile_glazed_{crack}{fit}'
        write(f'assets/trtr/models/item/{look}.json', {'parent': 'minecraft:item/generated', 'textures': {
            'layer0': f'trtr:item/tile/body_{crack}', 'layer1': f'trtr:item/tile/edge_{crack}', 'layer2': f'trtr:item/tile/glaze_{fit}'}})
        tiles.append({'predicate': {'trtr:tile': (50 + 3 * crack + fit) / 100}, 'model': f'trtr:item/{look}'})
grown('test_tile', tiles)
crocks = []
for place, glaze in enumerate(('ash', 'lead', 'salt'), 1):
    for fit, name in ((1, 'crazed'), (2, 'flaked')):
        item_model(f'crock_{glaze}_glaze_{name}')
        crocks.append({'predicate': {'trtr:glaze': round(0.25 * place + 0.05 * fit - 0.01, 2)}, 'model': f'trtr:item/crock_{glaze}_glaze_{name}'})
grown('crock', crocks)

# ---- a glazed jar shows its glaze, put down or in the hand
BLOCKSTATES = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr/blockstates'
jar = json.loads((BLOCKSTATES / 'glazed_jar.json').read_text(encoding='utf-8'))
body = [part for part in jar['multipart'] if 'when' not in part]
jar['multipart'] = [part for part in jar['multipart'] if 'when' in part]
for look, model in (('sound', 'glazed_jar'), ('crazed', 'glazed_jar_crazed'), ('flaked', 'glazed_jar_flaked')):
    jar['multipart'].append({'when': {'glaze': look}, 'apply': {**body[0]['apply'], 'model': f'trtr:block/{model}'}})
    if look != 'sound':
        shape = json.loads((ROOT.parent / 'block/glazed_jar.json').read_text(encoding='utf-8'))
        shape['textures'] = {key: f'{value}_{look}' if value.startswith('trtr:block/glazed_jar_side') else value for key, value in shape['textures'].items()}
        write(f'assets/trtr/models/block/{model}.json', shape)
        held = json.loads((ROOT / 'glazed_jar.json').read_text(encoding='utf-8'))
        held.pop('overrides', None)
        write(f'assets/trtr/models/item/{model}.json', {**held, 'parent': f'trtr:block/{model}'})
write('assets/trtr/blockstates/glazed_jar.json', jar)
grown('glazed_jar', [{'predicate': {'trtr:glaze': 0.5}, 'model': 'trtr:item/glazed_jar_crazed'}, {'predicate': {'trtr:glaze': 1}, 'model': 'trtr:item/glazed_jar_flaked'}])
block_loot('glazed_jar', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:glazed_jar', 'functions': [
    {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid', 'trtr:clay_body']}]}]}])

# ---- enamel: any glass ground to a slip, on an iron tank, fired once
item_model('enamel_slip')
tag('item', 'enamel_glass', ['trtr:glass_flask', 'trtr:glass_tube', 'trtr:glass_retort', 'trtr:glass_lens', 'trtr:lamp_chimney', 'trtr:glass_cylinder'])
shapeless('enamel_slip', ['#trtr:enamel_glass', 'minecraft:clay_ball'], count=2)
unlock('enamel_slip', 'trtr:glass_flask')
shapeless('unfired_enamelled_tank', ['iron_tank', 'enamel_slip', 'enamel_slip'])
shapeless('enamelled_tank_mended', ['enamelled_tank', 'enamel_slip'], output='unfired_enamelled_tank')
for recipe in ('unfired_enamelled_tank', 'enamelled_tank_mended'):
    unlock(recipe, 'enamel_slip')
for look in ('', '_chipped'):
    textures = {'side': f'enamelled_tank_side{look}', 'top': f'enamelled_tank_top{look}', 'inner': f'enamelled_tank_side{look}', 'bottom': f'enamelled_tank_side{look}'}
    block_model(f'enamelled_tank{look}', [*round_solid(1, 15, 0, 1, 'side'), *round_solid(0, 16, 1, 14, {'side': 'side', 'end': 'top'}),
                                          *ring(5, 5, 11, 11, 14, 16, 1, inner='side', bottom=None)], textures)
surfaces = liquid_levels('enamelled_tank', None, (6, 6, 10, 10, 15))
multipart('enamelled_tank', [('enamelled_tank', {}, {'chipped': 'false'}), ('enamelled_tank_chipped', {}, {'chipped': 'true'})]
          + [(model, {}, when) for when, model in surfaces])
block_item_model('enamelled_tank')
write('assets/trtr/models/item/unfired_enamelled_tank.json', {'parent': 'trtr:block/iron_tank'})
block_loot('enamelled_tank', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:enamelled_tank', 'functions': [
    {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:enamel']}]}]}])
tag('block', 'mineable/pickaxe', ['trtr:enamelled_tank', 'trtr:strand_mould', 'trtr:strand_guide', 'trtr:strand_rolls', 'trtr:drop_hammer'], 'minecraft')
tag('block', 'needs_stone_tool', ['trtr:strand_mould', 'trtr:strand_guide', 'trtr:strand_rolls', 'trtr:drop_hammer'], 'minecraft')
tag('block', 'cold/jacketed', ['trtr:enamelled_tank'])

# ---- the strand caster
CAST, STEEL, BRIGHT, WROUGHT, HOT = 'fire/cast_iron', 'fire/steel', 'fire/steel_bright', 'fire/wrought_iron', 'fire/red_hot'


def strand(model, y0, y1, run):
    """The billet on its way down: white-hot where it is young."""
    if run:
        model.box(7, y0, 7, 9, y1, 9, HOT, glow=True, hide=('d' if y0 == 0 else '') + ('u' if y1 == 16 else ''))
    return model


def mould(run=False):
    """A copper tube in a water jacket: inlet and outlet pipes, a flared copper mouth under the ladle."""
    model = Model('fire/copper')
    model.box(0, 0, 0, 16, 2, 16, CAST).box(0, 13, 0, 16, 15, 16, CAST)
    for x, z in ((1, 1), (12, 1), (1, 12), (12, 12)):
        model.box(x, 2, z, x + 3, 13, z + 3, CAST, hide='ud')
    model.tube('y', 8, 8, 4, 1.5, 2, 13, 'fire/copper')
    for x in (0, 13):
        model.cyl('x', 7.5, 8, 1.2, x, x + 3, WROUGHT)
    for (x0, z0, x1, z1) in ((4, 4, 12, 6), (4, 10, 12, 12), (4, 6, 6, 10), (10, 6, 12, 10)):
        model.box(x0, 15, z0, x1, 16, z1, 'fire/copper')
    if run:
        model.box(6, 15.2, 6, 10, 15.6, 10, 'fire/molten_iron', only='u', glow=True)
    return strand(model, 0, 2, run)


def guide(run=False):
    """Pairs of rollers that hold the thin shell, with spray pipes between them."""
    model = Model(STEEL)
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
        model.box(x, 0, z, x + 2, 16, z + 2, CAST)
    for y in (2.5, 10.5):
        for z in (5.2, 10.8):
            model.cyl('x', y, z, 1.7, 3, 13, BRIGHT).cyl('x', y, z, 0.7, 1.2, 14.8, 'trim:steel')
    for y in (6.5, 14):
        for x in (5.2, 10.8):
            model.cyl('z', x, y, 1.5, 3, 13, BRIGHT).cyl('z', x, y, 0.7, 1.2, 14.8, 'trim:steel')
    for x in (3.2, 12):
        model.box(x, 0, 3.2, x + 0.8, 16, 4, 'trim:copper')
    return strand(model, 0, 16, run)


def rolls(run=False):
    """Two driven rolls grip the billet; it is bent out to the front (north) and sheared."""
    model = Model(CAST)
    model.box(0, 0, 0, 16, 2, 16, CAST)
    for x in (0.5, 13):
        model.box(x, 2, 2, x + 2.5, 14, 14, 'fire/cast_iron_ribbed', hide='d')
    for z in (4.6, 11.4):
        model.cyl('x', 10.5, z, 2.3, 3, 13, BRIGHT).cyl('x', 10.5, z, 1, 0, 16, 'trim:steel')
        if run:
            with model.ghost():
                model.cyl('x', 10.5, z, 2.45, 3.1, 12.9, BRIGHT)
    model.box(3, 2, 0, 13, 4.5, 9, 'fire/planed_table', hide='d')
    model.box(3, 8, 0.5, 13, 9.5, 2.5, STEEL).box(4, 5 if run else 6.5, 1, 12, 8, 2, BRIGHT)
    model.box(3, 14, 2, 13, 16, 5, CAST).box(3, 14, 11, 13, 16, 14, CAST)
    if run:
        model.box(7, 6.5, 7, 9, 16, 9, HOT, glow=True).box(7, 4.5, 0, 9, 6.5, 9, HOT, glow=True)
    return model


def hammer(run=False):
    """A board drop hammer: the anvil and the lower die, the ram in its guides, the board gripped by two rolls on top."""
    model = Model(CAST)
    model.box(1, 0, 2, 15, 3, 14, CAST).box(4, 3, 4, 12, 5, 12, 'fire/planed_table').box(5, 5, 5, 11, 6.5, 11, STEEL)
    for x in (1, 13):
        model.box(x, 3, 6, x + 2, 15, 10, 'fire/cast_iron_ribbed', hide='d')
    low = 6.5 if run else 9
    model.box(3.2, low, 5.5, 12.8, low + 3.5, 10.5, STEEL).box(5.5, low - 1, 5.6, 10.5, low, 10.4, BRIGHT)
    model.box(5, low + 3.5, 7.5, 11, 16, 8.5, 'fire/oak_upright', hide='d')
    model.box(1, 14.5, 5, 5, 16, 11, CAST).box(11, 14.5, 5, 15, 16, 11, CAST)
    for z in (6.2, 9.8):
        model.cyl('x', 14.6, z, 1.2, 4, 12, BRIGHT).cyl('x', 14.6, z, 0.5, 0.05, 15.95, 'trim:steel')
    model.wheel('x', 14.2, 8, 1.8, 0, 1, CAST, rim=0.5, hub=0.6, arm=0.4, n=4)
    if run:
        model.box(6.5, 6.4, 6.5, 9.5, 6.9, 9.5, HOT, glow=True)
    return model


def clogged(model):
    """Steel that has broken out and set where it ran: a lump round the billet, still red in the cracks."""
    model.box(5, 0, 5, 11, 16, 11, WROUGHT).box(3, 3, 6, 5, 9, 12, WROUGHT).box(10, 7, 3, 13, 14, 8, WROUGHT).box(6, 1, 11, 10, 6, 14, WROUGHT)
    for box in ((4.9, 4, 7, 4.9, 12, 8), (11.1, 2, 8, 11.1, 9, 9)):
        model.box(*box, 'fire/embers', only='ew', glow=True)
    for box in ((7, 5, 4.9, 8, 14, 4.9), (8, 7, 11.1, 9, 15, 11.1)):
        model.box(*box, 'fire/embers', only='ns', glow=True)
    return model


for name, make in (('strand_mould', mould), ('strand_guide', guide), ('strand_rolls', rolls), ('drop_hammer', hammer)):
    make().write(name)
    Model.spinning = True
    make(run=True).write(f'{name}_running')
    Model.spinning = False
    states = {'running=false': name, 'running=true': f'{name}_running'}
    if name in ('strand_mould', 'strand_guide'):
        clogged(make()).write(f'{name}_clogged')
        states = {**{f'clogged=false,{key}': model for key, model in states.items()}, 'clogged=true,running=false': f'{name}_clogged', 'clogged=true,running=true': f'{name}_clogged'}
    (facing_states if name in ('strand_rolls', 'drop_hammer') else plain_states)(name, states)
    block_item_model(name)
    drops_self(name)

COPPER, PLATE, SHAFT = 'minecraft:copper_ingot', 'iron_plate', 'steel_shaft'
shaped('strand_mould', ['CPC', 'C C', 'CPC'], {'C': COPPER, 'P': PLATE})
shaped('strand_guide', ['ASA', 'APA', 'ASA'], {'A': 'angle_iron', 'S': SHAFT, 'P': 'iron_pipe'}, count=2)
shaped('strand_rolls', ['RR', 'GG', 'F '], {'R': 'mill_roll', 'G': 'cut_gear', 'F': 'machined_frame'})
shaped('drop_hammer', ['SGS', 'BRB', 'BFB'], {'S': SHAFT, 'G': 'cut_gear', 'B': 'i_beam', 'R': 'minecraft:iron_block', 'F': 'machine_frame'})
for recipe in ('strand_mould', 'strand_guide', 'strand_rolls', 'drop_hammer'):
    unlock(recipe, SHAFT)

# ---- dies, and the head of an ingot
write('data/trtr/recipe/die_blank.json', {'type': 'trtr:die_blank', 'category': 'misc'})
item_model('die_blank')
item_model('forging_die')
item_model('steel_bar_head')
grown('wrought_iron_bar', [{'predicate': {'trtr:steel': 1, 'trtr:piped': 1}, 'model': 'trtr:item/steel_bar_head'}])

# ---- taps and dies, and the steel pipe they cut threads on: the cast iron pipe's shapes in another metal, with sockets
write('data/trtr/recipe/threading.json', {'type': 'trtr:threading', 'category': 'misc'})
item_model('taps_and_dies', parent='minecraft:item/handheld')
item_model('steel_spring')
BLOCKS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr'
for part in ('straight', 'arm', 'fitting'):
    shape = json.loads((BLOCKS / f'models/block/gas_pipe_{part}.json').read_text(encoding='utf-8'))
    shape['textures'] = {key: value.replace('gas_pipe', 'screwed_pipe') for key, value in shape['textures'].items()}
    write(f'assets/trtr/models/block/screwed_pipe_{part}.json', shape)
state = (BLOCKS / 'blockstates/gas_pipe.json').read_text(encoding='utf-8').replace('gas_pipe', 'screwed_pipe')
write('assets/trtr/blockstates/screwed_pipe.json', json.loads(state))
shown = json.loads((BLOCKS / 'models/item/gas_pipe.json').read_text(encoding='utf-8').replace('gas_pipe', 'screwed_pipe')) if (BLOCKS / 'models/item/gas_pipe.json').exists() else {'parent': 'trtr:block/screwed_pipe_straight'}
write('assets/trtr/models/item/screwed_pipe.json', shown)
block_loot('screwed_pipe', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:screwed_pipe', 'functions': [
    {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:thread', 'trtr:composition']}]}]}])
tag('block', 'mineable/pickaxe', ['trtr:screwed_pipe'], 'minecraft')
for fitting in ('gas_pipe', 'valve', 'redstone_valve'):
    block_loot(fitting, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{'type': 'minecraft:item', 'name': f'trtr:{fitting}', 'functions': [
        {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:thread']}]}]}])

# ---- hot tops for ingot moulds; scrap
item_model('hot_tops')
shaped('hot_tops', ['B B', 'B B', ' P '], {'B': 'refractory_brick', 'P': PLATE})
unlock('hot_tops', 'refractory_brick')
write('data/trtr/recipe/scrap_mixing.json', {'type': 'trtr:scrap_mixing', 'category': 'misc'})
tag('item', 'scrap', ['trtr:iron_scrap', 'trtr:crude_copper'])
tag('block', 'spark_wheels', ['minecraft:grindstone', 'trtr:grinder'])

write('data/trtr/trtr/economy/steel.json', {'routes': [
    {'id': 'taps_and_dies', 'output': 'trtr:taps_and_dies', 'count': 1, 'inputs': {'trtr:wrought_iron_bar': 1}, 'hours': 1, 'min_level': 8},
    {'id': 'screwed_pipe', 'output': 'trtr:screwed_pipe', 'count': 1, 'inputs': {'trtr:iron_pipe': 1}, 'hours': 0.1, 'min_level': 8},
    {'id': 'die_blank', 'output': 'trtr:die_blank', 'count': 1, 'inputs': {'trtr:wrought_iron_bar': 4}, 'hours': 0.5, 'min_level': 8},
    {'id': 'steel_spring', 'output': 'trtr:steel_spring', 'count': 1, 'inputs': {'trtr:wrought_iron_bar': 1}, 'hours': 1.5, 'min_level': 8},
    {'id': 'fixture', 'output': 'trtr:fixture', 'count': 1, 'inputs': {'trtr:iron_plate': 2, 'trtr:iron_nails': 1}, 'hours': 2, 'min_level': 8},
    {'id': 'forging_die', 'output': 'trtr:forging_die', 'count': 1, 'inputs': {'trtr:die_blank': 1}, 'hours': 3, 'min_level': 8},
    {'id': 'enamelled_tank', 'output': 'trtr:enamelled_tank', 'count': 1, 'inputs': {'trtr:unfired_enamelled_tank': 1, 'minecraft:charcoal': 1}, 'hours': 0.3, 'min_level': 6}]})

lang({
    'item.trtr.enamel_slip': ('搪瓷釉浆', 'Enamel Slip'), 'item.trtr.unfired_enamelled_tank': ('没烧的搪瓷罐', 'Unfired Enamelled Tank'), 'block.trtr.enamelled_tank': ('搪瓷罐', 'Enamelled Tank'),
    'tooltip.trtr.enamel_slip': ('玻璃磨的粉。什么玻璃磨的，就跟着它胀缩：和铁缩得差不多的才挂得住', 'Ground glass. It swells and shrinks as its glass did: only one that shrinks nearly as much as iron will stay on'),
    'tooltip.trtr.unfired_enamelled_tank': ('放进陶窑，烧到樱红，釉粉化开', 'Fire it in a kiln to cherry red, until the powder runs'),
    'tooltip.trtr.enamelled_tank': ('16000 mB，里外一层玻璃：什么酸都装得住，氢氟酸不行，烧碱慢慢啃。瓷剥了就和铁罐一样', '16000 mB with a skin of glass: it holds any acid but hydrofluoric, and lye gnaws it slowly. Where the enamel is off it is an iron tank'),
    'tooltip.trtr.glaze.crazed': ('釉面开片了，会渗', 'The glaze has crazed, and seeps'), 'tooltip.trtr.glaze.flaked': ('釉从边上剥了，和没上釉一样', 'The glaze has flaked off at the edges: as good as none'),
    'tooltip.trtr.enamel.crazed': ('搪瓷裂成了网，铁从缝里锈', 'The enamel is a net of cracks and the iron rusts through them'), 'tooltip.trtr.enamel.flaked': ('搪瓷缩得太少，大片大片弹掉了', 'The enamel shrank too little and has sprung off in sheets'),
    'tooltip.trtr.enamel.seamed': ('铁板里有夹层，烧的时候鼓泡爆瓷', 'The plate had a seam in it, and blew blisters in the fire'), 'tooltip.trtr.enamel.eaten': ('搪瓷被啃穿了，补一层再烧', 'The enamel is eaten through: coat it again and fire it'),
    'message.trtr.test_tile.glaze_sound': ('水珠停在釉上，滑下去', 'The drop stands on the glaze and runs off'), 'message.trtr.test_tile.glaze_crazed': ('水顺着裂纹洇成一张网', 'The water creeps along the cracks in a net'),
    'message.trtr.test_tile.glaze_flaked': ('水从剥了釉的地方吸进去', 'The water goes in where the glaze is off'),
    # steel
    'block.trtr.strand_mould': ('连铸结晶器', 'Strand Mould'), 'block.trtr.strand_guide': ('连铸夹辊段', 'Strand Guide Rolls'), 'block.trtr.strand_rolls': ('拉矫机', 'Withdrawal Rolls'),
    'block.trtr.drop_hammer': ('夹板落锤', 'Board Drop Hammer'), 'item.trtr.die_blank': ('锻模坯', 'Die Blank'), 'item.trtr.forging_die': ('锻模', 'Forging Die'),
    'item.trtr.forging_die.steel': ('锻模', 'Forging Die'), 'item.trtr.forging_die.alloy': ('%s锻模', '%s Forging Die'),
    'tooltip.trtr.strand_mould': ('水冷的铜模，正上方放钢包，旁边要有水', 'A water-cooled copper mould: the ladle stands on it, water beside it'),
    'tooltip.trtr.strand_guide': ('接在铜模下面。段数越多，坯走得越远才出来，拉得越快', 'Goes under the mould. The more of them, the further the billet travels before it is out, and the faster it may be drawn'),
    'tooltip.trtr.strand_rolls': ('连铸机的最底下，要转轴。空手潜行换拉速，也听红石；前面放轧机就趁热直接轧', 'The foot of a strand caster, on a shaft. Sneak with an empty hand to change its speed, or give it redstone; a rolling mill in front takes the billets hot'),
    'tooltip.trtr.drop_hammer': ('装上锻模，喂烧热的钢条，几锤一件', 'Fit a die and feed it hot bars: a few blows to a piece'),
    'tooltip.trtr.die_blank': ('上刨床刻出型腔', 'Cut it out on the planer'),
    'tooltip.trtr.forging_die': ('淬过火的硬得多，耐用得多', 'Quenched it is far harder, and lasts far longer'),
    'tooltip.trtr.die': ('刻的是%s，一次用 %s 根条', 'Cut for %s, %s bars each'),
    'message.trtr.strand.status': ('拉速 %s 米/分 · 夹辊 %s 段', 'Drawing %s m/min · %s guides'), 'message.trtr.strand.no_mould': ('上面没接着结晶器', 'No mould above it'),
    'message.trtr.strand.no_ladle': (' · 结晶器上没有钢包', ' · no ladle on the mould'), 'message.trtr.strand.waiting': (' · 等钢水', ' · waiting for steel'),
    'message.trtr.strand.cold': (' · 钢水快凝了，水口冻住', ' · the steel is near freezing and the nozzle has set'), 'message.trtr.strand.boiling': (' · 钢没脱氧，还在冒泡', ' · the steel is not killed, it still boils'),
    'message.trtr.strand.hot': (' · 钢水太烫，坯心要疏松', ' · the steel is too hot, the middle will be spongy'),
    'message.trtr.strand.dry': (' · 冷却水只有 %s%%', ' · cooling water %s%%'), 'message.trtr.strand.bulging': (' · 坯壳鼓起来了，快漏了', ' · the shell is bulging, about to burst'),
    'message.trtr.strand.fastest': (' · 这包钢最快拉 %s', ' · this steel may go at %s'),
    'message.trtr.strand.leaked_hot': ('漏钢了，机器里凝着一坨红的，等它凉', 'It has broken out: a red lump sits in the machine, let it cool'), 'message.trtr.strand.leaked': ('机器里凝着一坨钢，空手凿出来', 'A lump of steel is frozen in the machine: chip it out with an empty hand'),
    'message.trtr.strand.burnt': ('铜模烧穿了，拿 %s 块铜锭补', 'The copper mould is burnt through: mend it with %s copper ingots'),
    'message.trtr.drop_hammer.no_die': ('没装锻模', 'No die fitted'), 'message.trtr.drop_hammer.status': ('锻%s · 模还剩 %s%% · 坯 %s 根，一次 %s 根 · 锻件 %s', 'Forging %s · die %s%% left · bars %s, %s each · pieces %s'),
    'message.trtr.drop_hammer.too_few': (' · 坯不够一件', ' · too few bars'), 'message.trtr.drop_hammer.too_cold': (' · 坯凉了，烧热再来', ' · the bars are cold, heat them'), 'message.trtr.drop_hammer.blocked': (' · 先取走锻好的', ' · take away what is made'),
    'item.trtr.steel_spring': ('钢弹簧', 'Steel Spring'),
    'tooltip.trtr.steel_spring': ('绕好时是软的，要烧红、淬火，再回到蓝。没淬的一压就塌，没回火的压几下就断。拼机车用；拿着右键机车换上', 'Soft as it is wound: heat it red, quench it, then temper it to blue. Left soft it sags under load, left hard it snaps. For building a locomotive, or to change the one in it'),
    'message.trtr.locomotive.sagged': ('弹簧塌了，安全阀早早放汽，压力上不去：换一只淬过火、回到蓝的', 'its spring has sagged and the safety valve blows early, so it makes no pressure: fit one hardened and tempered blue'),
    'item.trtr.taps_and_dies': ('丝锥板牙', 'Taps and Dies'), 'block.trtr.screwed_pipe': ('丝扣钢管', 'Screwed Steel Pipe'),
    'tooltip.trtr.taps_and_dies': ('和铁管合成丝扣管，再添一根气管当样子就出气管；和气管、阀门合成，给它车上螺纹；和好钢条合成，照着自己再攻一副；和别家螺纹的合成转接头', 'Craft with iron pipe to thread it, or with a gas pipe beside it as a pattern for gas pipes; with a gas pipe or a valve to cut a thread on it; with a bar of good steel for another set like itself; with a fitting of another thread for an adapter'),
    'tooltip.trtr.screwed_pipe': ('送水、碱、油。螺纹对得上才拧得到一起', 'For water, lye and oil. It joins only a pipe of the same thread'),
    'tooltip.trtr.thread': ('螺纹：', 'Thread: '), 'tooltip.trtr.thread.adapter': ('转接头：', 'Adapter: '), 'tooltip.trtr.thread.standard': ('标准', 'standard'),
    'tooltip.trtr.thread.own': ('自家的，拧十圈差 %s 微米', "this shop's own, off by %s µm in ten turns"),
    'item.trtr.hot_tops': ('保温帽', 'Hot Tops'), 'tooltip.trtr.hot_tops': ('右键搁到钢包上。浇锭时扣在锭模口，锭头切得少一半多；不管连铸', 'Use it on a steel ladle. Set on the ingot moulds it more than halves what is cropped; it does nothing for a strand'),
    'message.trtr.ladle_hot_tops': (' · 保温帽还够浇 %s 根', ' · hot tops for %s more bars'),
    'message.trtr.red_short': (' · 红脆，刚裂了一件', ' · red-short: one has just cracked'), 'tooltip.trtr.iron.coppery': ('皮底下泛铜红，边上一排细裂口：里面有铜锡', 'Coppery under the scale, with a row of fine cracks at the edge: there is copper or tin in it'),
    'metallography.trtr.copper_short': ('晶界上有铜膜：烧红了一锤、一轧就裂', 'copper along the grain boundaries: it will crack in hot working'),
    'message.trtr.scrap.take_apart': ('整台的不收：拿锤子潜行右键先拆开，铜归铜，铁归铁', 'Not whole machines: take it apart with a hammer first, copper to copper and iron to iron'),
    'message.trtr.scrap.still_good': ('这件还好用，用废了再回炉', 'It still has work in it: bring it when it is worn out'),
    'message.trtr.magnet.strong': ('一下吸住了：铁、钢', 'It snaps on: iron or steel'), 'message.trtr.magnet.weak': ('轻轻地吸：铁不多，别的占了一半', 'It clings faintly: some iron, and a good deal of something else'),
    'message.trtr.magnet.none': ('一点不吸：铜、锡、铝，或者不锈钢、高锰钢', 'Nothing: copper, tin, aluminium, or stainless or high-manganese steel'),
    'message.trtr.spark.none': ('没有火花，磨下来是亮的', 'No sparks, only a bright scratch'), 'message.trtr.spark.smooth': ('长长的草黄线，几乎不分叉', 'Long straw-yellow lines that hardly fork'),
    'message.trtr.spark.forked': ('长而白的线，疏疏几个分叉', 'Long white lines with a few forks'), 'message.trtr.spark.bursting': ('满把白星，分叉又多又密', 'A sheaf of white stars, forks upon forks'),
    'message.trtr.spark.cast': ('短短的暗红线，末了一团细星', 'Short dull red lines ending in a cloud of fine stars'),
    'message.trtr.spark.sign.tungsten': (' · 暗红，断断续续', ' · dull red and broken'), 'message.trtr.spark.sign.chromium': (' · 短，橙黄', ' · short and orange'),
    'message.trtr.spark.sign.nickel': (' · 线上有白亮的小方块', ' · small bright blocks on the lines'), 'message.trtr.spark.sign.manganese': (' · 分叉像扇子张开，特别亮', ' · forks open like a fan, very bright'),
    'message.trtr.spark.sign.molybdenum': (' · 线尾断开一个橙色箭头', ' · a detached orange spearhead at the end'), 'message.trtr.spark.sign.silicon': (' · 线尾一闪就没', ' · the lines end in a flash'),
    'tooltip.trtr.iron.overheated': ('断口一粒粒亮晶晶，晶粒粗大：烧过头了', 'A fracture of large glittering grains: it has been overheated'),
    'tooltip.trtr.steel.good_for': ('做得了：%s', 'Fit for: %s'), 'steel_use.trtr.and': ('、', ', '),
    'steel_use.trtr.edge': ('刀刃', 'edges'), 'steel_use.trtr.spring': ('弹簧', 'springs'), 'steel_use.trtr.shaft': ('轴', 'shafts'), 'steel_use.trtr.gear': ('齿轮', 'gears'),
    'steel_use.trtr.rail': ('钢轨', 'rails'), 'steel_use.trtr.armour': ('装甲', 'armour'),
    'message.trtr.machine_tool.too_hard': ('淬过火的，车刀啃不动：先回火到灰色，或者拿磨床磨', 'It has been hardened and the cutter will not touch it: temper it to grey first, or grind it'),
    'reaction.trtr.chromium_blow': ('铬烧进了渣，渣发绿', 'The chromium burnt into the slag and turned it green'),
    'profession.trtr.scrap_sorter': ('分拣工', 'Scrap Sorter'),
    'message.trtr.scrap_sorter.needs_box': ('%s手里的废料没处放：砂轮三格以内要有空箱子，一类一只', '%s has nowhere to put the scrap: there must be an empty chest within three blocks of the grindstone, one for each kind'),
    'message.trtr.scrap_sorter.needs_magnet': ('%s要一块磁石才分得了废料', '%s needs a lodestone to sort the scrap'),
    'message.trtr.arc.no_slag': ('钢面上没有渣', 'There is no slag on the steel'),
    'sense.trtr.bath_slag.none': ('没有渣', 'no slag'), 'sense.trtr.bath_slag.black': ('黑渣', 'black slag'), 'sense.trtr.bath_slag.brown': ('褐渣', 'brown slag'), 'sense.trtr.bath_slag.green': ('绿渣', 'green slag'),
    'sense.trtr.bath_slag.grey': ('灰渣', 'grey slag'), 'sense.trtr.bath_slag.white': ('白渣', 'white slag'),
    'message.trtr.detin.weak': ('碱不够浓，咬不动锡：烧碱要一升一摩尔以上', 'The lye is too weak to touch the tin: it wants a mole of caustic soda a litre'), 'message.trtr.detin.cold': ('碱水要煮热了才咬锡', 'The lye has to be near boiling before it takes the tin'),
    'message.trtr.detin.done': ('锡化进了碱水，%s 件铁干净了', 'The tin is in the lye and %s pieces of iron are clean'),
    'substance.trtr.sodium_stannate': ('锡酸钠', 'Sodium Stannate'), 'reaction.trtr.detinning': ('热碱水把铁皮上的锡咬下来了', 'Hot lye took the tin off the iron'),
    'reaction.trtr.stannate_hydrochloric': ('锡酸钠遇盐酸沉出白泥似的氧化锡', 'Tin oxide came down white as hydrochloric acid met the stannate'),
    'reaction.trtr.stannate_sulfuric': ('锡酸钠遇硫酸沉出白泥似的氧化锡', 'Tin oxide came down white as sulfuric acid met the stannate'),
    'compat.trtr.cond.threading': ('丝锥板牙留下，用一次钝一点；车出来的螺纹和它一样', 'The taps and dies stay and wear a little; the thread is theirs'),
    'compat.trtr.cond.die_blank': ('没有渣的钢条，样品留下；再上刨床刻成锻模', 'Bars of clean steel, the sample is kept; then cut it out on the planer'),
    'compat.trtr.cond.die_forged': ('夹板落锤，坯烧到 %s 以上；一成的料成飞边', 'In a board drop hammer, the bars above %s; a tenth of the metal goes in flash'),
    'message.trtr.converter.in_ladle': ('钢水进了钢包', 'The steel is in the ladle'),
    'sense.trtr.fit.broken_gear': ('齿轮崩了牙，卡住了，拆开换一只', 'a gear has stripped and jammed: take it apart and fit another'),
    'sense.trtr.fit.broken_frame': ('机架断了，拆开换一副', 'the frame has broken: take it apart and fit another'),
    'sense.trtr.fit.broken_journal': ('轴断了，拆开换一根', 'the shaft has broken: take it apart and fit another'),
    'message.trtr.rolling_mill.piped': ('坯料是锭头，里面有缩管，轧型钢会劈开', 'These are ingot heads with a pipe in them: a section would split'),
})

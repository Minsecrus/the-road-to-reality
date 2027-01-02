"""Arms, armour and the better tools (com.trtr.arms; docs/047): recipes, models, tags, prices, notebook nodes, texts."""
from model_kit.fire import item_looks
from trtr_gen import ident, item_model, lang, shaped, shapeless, tag, unlock, write

HANDHELD = 'minecraft:item/handheld'
SUITS = {'quilted': ['quilted_cap', 'quilted_jacket', 'quilted_leggings', 'quilted_boots'],
         'bronze': ['bronze_helmet', 'bronze_cuirass', 'bronze_greaves', 'bronze_boots'],
         'mail': ['mail_coif', 'mail_hauberk', 'mail_leggings', 'mail_boots'],
         'plate': ['plate_helmet', 'plate_cuirass', 'plate_leggings', 'plate_boots'],
         'composite': ['combat_helmet', 'plate_vest', 'aramid_leggings', 'aramid_boots']}

# ---- recipes


def holds(substance, mol, share=0.9):
    return {'type': 'trtr:holds', 'substance': substance, 'mol': mol, 'share': share}


def steel(item, grade, tempered=False):
    """A forged piece of steel, or of one grade of alloy steel (com.trtr.arms.SteelStock); tempered: quenched and tempered as well."""
    return {'type': 'trtr:steel_stock', 'item': ident(item), 'grade': grade, **({'tempered': True} if tempered else {})}


def portioned(name, parts, output=None, count=1, carry=False):
    write(f'data/trtr/recipe/{name}.json', {'type': 'trtr:portioned', 'category': 'misc', 'ingredients': [
        part if isinstance(part, dict) else {'tag': part[1:]} if part.startswith('#') else {'item': ident(part)} for part in parts],
        'result': {'id': ident(output or name), 'count': count}, **({'carry': True} if carry else {})})


def assembled(name, pattern, key, count=1):
    shaped(name, pattern, key, count=count, kind='trtr:arms_assembly')


ROPE, STICK, PLANK, LEATHER, TANNED, NAILS = 'rope', 'minecraft:stick', '#minecraft:planks', 'minecraft:leather', 'tanned_leather', 'iron_nails'
NYLON, ARAMID, BRASS = '#trtr:materials/nylon_cloth', '#trtr:materials/aramid_cloth', 'brass_ingot'

shaped('copper_sword', ['H ', 'RK'], {'H': 'copper_sword_head', 'R': ROPE, 'K': STICK}, kind='trtr:tool_assembly')
for kind in ('sword', 'spear'):
    shaped(f'iron_{kind}', ['H ', 'RK'], {'H': f'iron_{kind}_head', 'R': ROPE, 'K': STICK}, kind='trtr:iron_tool_assembly')
shaped('iron_crossbow', ['SHS', ' NP', ' P '], {'S': 'minecraft:string', 'H': 'iron_crossbow_head', 'N': NAILS, 'P': PLANK}, kind='trtr:iron_tool_assembly')
shaped('boarded_shield', ['PNP', 'PHP', ' P '], {'P': PLANK, 'N': NAILS, 'H': 'barrel_hoop'})
shaped('compound_crossbow', ['BHB', 'WSW', ' K '], {'B': 'bearing', 'H': steel('iron_crossbow_head', 'spring', True), 'W': 'wire_rope', 'S': 'iron_shaft', 'K': 'bakelite'})

CLOTH, WOOL = 'cloth', '#minecraft:wool'
shaped('quilted_cap', ['CWC', 'C C'], {'C': CLOTH, 'W': WOOL})
shaped('quilted_jacket', ['C C', 'CWC', 'CWC'], {'C': CLOTH, 'W': WOOL})
shaped('quilted_leggings', ['CWC', 'C C', 'C C'], {'C': CLOTH, 'W': WOOL})
shaped('quilted_boots', ['C C', 'W W'], {'C': CLOTH, 'W': WOOL})
# Bronze: one hammered plate is a helmet, a pair of greaves or a pair of boots; breast and back take one each.
P = {'P': 'copper_plate_head', 'L': LEATHER}
assembled('bronze_helmet', ['P', 'L'], P)
assembled('bronze_cuirass', ['PP', 'LL'], P)
assembled('bronze_greaves', ['LPL'], P)
assembled('bronze_boots', ['L ', 'PL'], P)
# Drawn with tallow, as wire is; without it the two would make a conductor instead.
assembled('iron_wire', ['BB', 'TD'], {'B': 'wrought_iron_bar', 'T': 'tallow', 'D': 'draw_plate'}, count=6)
W = {'W': 'iron_wire', 'N': NAILS}
assembled('mail_coif', ['WNW', 'W W'], W)
assembled('mail_hauberk', ['W W', 'WNW', 'WWW'], W)
assembled('mail_leggings', ['WNW', 'W W', 'W W'], W)
assembled('mail_boots', ['W W', 'WNW'], W)
for output, part, pattern in (('plate_helmet', 'iron_helmet_bowl', ['P ', 'LN']), ('plate_cuirass', 'iron_breastplate', ['PP', 'LN']),
                              ('plate_leggings', 'iron_cuisses', ['P ', 'LN']), ('plate_boots', 'iron_sabatons', ['P ', 'LN'])):
    assembled(output, pattern, {'P': part, 'L': TANNED, 'N': NAILS})
portioned('combat_helmet', [steel('iron_plate', 'manganese'), 'pressing_mold', TANNED, ARAMID])
shaped('plate_vest', ['A A', 'APA', 'APA'], {'A': ARAMID, 'P': 'ceramic_plate'})
shaped('aramid_leggings', ['AAA', 'A A', 'A A'], {'A': ARAMID})
shaped('aramid_boots', ['ALA', 'R R'], {'A': ARAMID, 'L': TANNED, 'R': 'vulcanised_rubber'})
shaped('nylon_vest', ['N N', 'NNN', 'NNN'], {'N': NYLON})

# Widia (Krupp 1926, Schroeter's patent of 1923): carbide powder with six per cent of nickel by weight, pressed, sintered, brazed on.
portioned('carbide_blank', [holds('tungsten_carbide', 1), holds('nickel', 0.2), 'pressing_mold'], count=2)
shaped('carbide_pickaxe', ['THT', 'BFB', ' K '], {'T': 'carbide_tip', 'H': steel('iron_pickaxe_head', 'steel'), 'B': BRASS, 'F': 'borax', 'K': STICK})
shaped('carbide_sword', ['TTT', 'BHF', ' K '], {'T': 'carbide_tip', 'H': steel('iron_sword_head', 'steel'), 'B': BRASS, 'F': 'borax', 'K': STICK})
# Reaction-bonded silicon carbide: the resin and the soot give the carbon, the silicon melts into it.
portioned('green_ceramic_plate', [holds('silicon_carbide', 5), holds('silicon', 1), 'carbon_black', 'bakelite_resin', 'pressing_mold'])
# Industrial ceramic wear bushings: pressed with the same mould from alumina or silicon carbide, then sintered in the resistance furnace.
portioned('raw_ceramic_bushing_alumina', [holds('alumina', 4), 'minecraft:clay_ball', 'pressing_mold'], output='raw_ceramic_bushing', carry=True)
portioned('raw_ceramic_bushing_sic', [holds('silicon', 1), holds('silicon_carbide', 4), 'carbon_black', 'bakelite_resin', 'minecraft:clay_ball', 'pressing_mold'], output='raw_ceramic_bushing', carry=True)
shaped('chainsaw', ['SMC', 'PIH', ' NN'], {'S': 'spark_plug', 'M': 'magneto', 'C': 'carburettor', 'P': 'engine_piston', 'I': 'iron_plate',
                                          'H': steel('iron_saw_head', 'high_speed', True), 'N': 'iron_chain'})
write('data/trtr/recipe/dismantling.json', {'type': 'trtr:dismantling', 'category': 'misc'})
for recipe, first in {'copper_sword': 'copper_sword_head', 'iron_sword': 'iron_sword_head', 'iron_spear': 'iron_spear_head', 'iron_crossbow': 'iron_crossbow_head',
                      'boarded_shield': 'barrel_hoop', 'compound_crossbow': 'iron_crossbow', 'iron_wire': 'draw_plate', 'dismantling': 'iron_sword',
                      'combat_helmet': 'ceramic_plate', 'nylon_vest': 'polyethylene', 'plate_vest': 'ceramic_plate', 'aramid_leggings': 'ceramic_plate', 'aramid_boots': 'ceramic_plate',
                      'carbide_blank': 'pressed_metal_bar', 'carbide_pickaxe': 'carbide_tip', 'carbide_sword': 'carbide_tip', 'green_ceramic_plate': 'bakelite_resin',
                      'raw_ceramic_bushing_alumina': 'pressing_mold', 'raw_ceramic_bushing_sic': 'pressing_mold',
                      'chainsaw': 'engine_piston', **{name: 'cloth' for name in SUITS['quilted']}, **{name: 'copper_plate_head' for name in SUITS['bronze']},
                      **{name: 'iron_wire' for name in SUITS['mail']}, 'plate_helmet': 'iron_helmet_bowl', 'plate_cuirass': 'iron_breastplate',
                      'plate_leggings': 'iron_cuisses', 'plate_boots': 'iron_sabatons'}.items():
    unlock(recipe, first)

# ---- item models
ALLOYS = {0.25: 'arsenical', 0.5: 'bronze', 0.75: 'white_bronze'}
item_looks('copper_sword', 'alloy', {value: f'{alloy}_sword' for value, alloy in ALLOYS.items()}, parent=HANDHELD)
for part in ('sword', 'plate'):
    item_looks(f'copper_{part}_head', 'alloy', {value: f'{alloy}_{part}_head' for value, alloy in ALLOYS.items()})
    item_model(f'raw_{part}_mold')
    item_model(f'{part}_mold')
for kind in ('sword', 'spear'):
    item_looks(f'iron_{kind}', 'steel', {0.5: f'steel_{kind}'}, parent=HANDHELD)
for part in ('sword_head', 'spear_head', 'crossbow_head', 'helmet_bowl', 'breastplate', 'cuisses', 'sabatons', 'wire'):
    item_looks(f'iron_{part}', 'steel', {0.5: f'steel_{part}'})
for name in SUITS['bronze']:
    item_looks(name, 'copper', {1: name.replace('bronze', 'copper')})
for name in [*SUITS['quilted'], *SUITS['mail'], *SUITS['plate'], *SUITS['composite'], 'nylon_vest', 'carbide_blank', 'carbide_tip', 'green_ceramic_plate', 'ceramic_plate', 'raw_ceramic_bushing', 'ceramic_bushing']:
    item_model(name)
for name in ('carbide_pickaxe', 'carbide_sword', 'chainsaw'):
    item_model(name, parent=HANDHELD)
for name in ('iron_crossbow', 'compound_crossbow'):  # the vanilla crossbow's grip, our own pictures
    looks = [({'pulling': 1}, 'pulling_0'), ({'pulling': 1, 'pull': 0.58}, 'pulling_1'), ({'pulling': 1, 'pull': 1.0}, 'pulling_2'), ({'charged': 1}, 'arrow'), ({'charged': 1, 'firework': 1}, 'firework')]
    for _, look in looks:
        item_model(f'{name}_{look}', parent='minecraft:item/crossbow')
    write(f'assets/trtr/models/item/{name}.json', {'parent': 'minecraft:item/crossbow', 'textures': {'layer0': f'trtr:item/{name}'},
                                                 'overrides': [{'predicate': when, 'model': f'trtr:item/{name}_{look}'} for when, look in looks]})


def shield():
    """Eighteen by sixteen, corners cut, an iron rim and a boss; it stands where the vanilla shield's model does, so its grip fits."""
    def part(a, b, front, back='#back', edge='#iron', uv=None):
        face = uv or [0, 0, 16, 16]
        small = [0, 0, 2, 2]
        return {'from': a, 'to': b, 'faces': {'south': {'uv': face, 'texture': front}, 'north': {'uv': face, 'texture': back},
                                              **{side: {'uv': small, 'texture': edge} for side in ('east', 'west', 'up', 'down')}}}
    boards = [part([-5, -9, 1], [5, 9, 2], '#front', uv=[3, 0, 13, 16]), part([-8, -6, 1], [-5, 6, 2], '#front', uv=[0, 2, 3, 14]), part([5, -6, 1], [8, 6, 2], '#front', uv=[13, 2, 16, 14])]
    rim = [part(a, b, '#iron', '#iron', uv=[0, 3, 6, 5]) for a, b in (([-5, 9, 0.75], [5, 10, 2.25]), ([-5, -10, 0.75], [5, -9, 2.25]), ([-9, -6, 0.75], [-8, 6, 2.25]), ([8, -6, 0.75], [9, 6, 2.25]),
                                                                   ([-8, 6, 0.75], [-5, 7, 2.25]), ([5, 6, 0.75], [8, 7, 2.25]), ([-8, -7, 0.75], [-5, -6, 2.25]), ([5, -7, 0.75], [8, -6, 2.25]),
                                                                   ([-6, 7, 0.75], [-5, 9, 2.25]), ([5, 7, 0.75], [6, 9, 2.25]), ([-6, -9, 0.75], [-5, -7, 2.25]), ([5, -9, 0.75], [6, -7, 2.25]))]
    boss = [part([-2.5, -2.5, 2], [2.5, 2.5, 2.75], '#iron', '#iron', uv=[10, 10, 16, 16]), part([-1.5, -1.5, 2.75], [1.5, 1.5, 3.5], '#iron', '#iron', uv=[10, 10, 16, 16])]
    grip = [part([-1, -3, -3], [1, 3, -2], '#back', edge='#back', uv=[4, 0, 6, 6]), part([-1, 2, -2], [1, 3, 1], '#back', edge='#back'), part([-1, -3, -2], [1, -2, 1], '#back', edge='#back')]
    return boards + rim + boss + grip


HOLD = {'thirdperson_righthand': ([0, 90, 0], [10, 6, -4], 1), 'thirdperson_lefthand': ([0, 90, 0], [10, 6, 12], 1), 'firstperson_righthand': ([0, 180, 5], [-10, 2, -10], 1.25),
        'firstperson_lefthand': ([0, 180, 5], [10, 0, -10], 1.25), 'gui': ([15, -25, -5], [3.6, 3.2, 0], 0.7), 'fixed': ([0, 180, 0], [-6, 6, -5], 0.75), 'ground': ([0, 0, 0], [3.2, 4.2, 2.6], 0.4)}
BLOCKING = {**HOLD, 'thirdperson_righthand': ([45, 155, 0], [-3.49, 11, -2], 1), 'thirdperson_lefthand': ([45, 155, 0], [11.51, 7, 2.5], 1),
            'firstperson_righthand': ([0, 180, -5], [-15, 5, -11], 1.25), 'firstperson_lefthand': ([0, 180, -5], [5, 5, -11], 1.25)}
for name, hold in (('boarded_shield', HOLD), ('boarded_shield_blocking', BLOCKING)):
    model = {'gui_light': 'front', 'textures': {'front': 'trtr:block/arms/boarded_shield', 'back': 'trtr:block/arms/boarded_shield_back', 'iron': 'trtr:block/part/iron', 'particle': 'trtr:block/arms/boarded_shield_back'},
             'elements': shield(), 'display': {place: {'rotation': turn, 'translation': move, 'scale': [size] * 3} for place, (turn, move, size) in hold.items()}}
    if name == 'boarded_shield':
        model['overrides'] = [{'predicate': {'blocking': 1}, 'model': 'trtr:item/boarded_shield_blocking'}]
    write(f'assets/trtr/models/item/{name}.json', model)

# ---- tags: which enchantments fit is vanilla's business, and it asks these (ADR-008)
MC = 'minecraft'
tag('item', 'swords', ['trtr:copper_sword', 'trtr:iron_sword', 'trtr:iron_spear', 'trtr:carbide_sword'], MC)
tag('item', 'pickaxes', ['trtr:carbide_pickaxe'], MC)
tag('item', 'axes', ['trtr:chainsaw'], MC)
for place, index in (('head', 0), ('chest', 1), ('leg', 2), ('foot', 3)):
    tag('item', f'{place}_armor', [f'trtr:{names[index]}' for names in SUITS.values()] + (['trtr:nylon_vest'] if index == 1 else []), MC)
CROSSBOWS = ['trtr:iron_crossbow', 'trtr:compound_crossbow']
tag('item', 'enchantable/crossbow', CROSSBOWS, MC)
FLINT_DIGGERS = ['trtr:flint_axe', 'trtr:flint_shovel', 'trtr:flint_hoe', 'trtr:crude_stone_pickaxe']
for name in ('mining', 'mining_loot'):
    tag('item', f'enchantable/{name}', FLINT_DIGGERS, MC)
tag('item', 'enchantable/sharp_weapon', ['trtr:flint_axe', 'trtr:flint_knife'], MC)
tag('item', 'enchantable/weapon', ['trtr:flint_axe', 'trtr:flint_knife'], MC)
# Whatever else wears out: longer life and mending are all it can use.
tag('item', 'enchantable/durability', ['trtr:boarded_shield', *CROSSBOWS, *FLINT_DIGGERS, 'trtr:flint_knife', *(f'trtr:{name}' for name in (
    'iron_saw', 'iron_file', 'iron_chisel', 'forging_hammer', 'iron_tongs', 'wooden_tongs', 'stone_hammer', 'sieve', 'gold_pan', 'fire_drill', 'flint_scraper',
    'bone_needle', 'bone_awl', 'wooden_plough', 'copper_plough', 'iron_plough'))], MC)
tag('item', 'civ/fired_pottery', ['trtr:sword_mold', 'trtr:plate_mold'])
COPPER = ['trtr:copper_sword', 'trtr:copper_sword_head', 'trtr:copper_plate_head']
tag('item', 'civ/copper_tools', COPPER)
tag('item', 'civ/bronze_castings', COPPER)

# ---- prices of what no grid makes: the kiln, the crucible, the anvil, the furnaces
C = 'minecraft:charcoal'


def route(output, count, inputs, hours, fuel=0.0, level=4):
    return {'id': 'arms_' + output, 'output': f'trtr:{output}', 'count': count, 'inputs': {key if key[0] == '~' else ident(key): value for key, value in inputs.items()},
            'hours': hours, **({'fuel': {C: fuel}} if fuel else {}), 'min_level': level}


BARS = {'iron_sword_head': 2, 'iron_spear_head': 1, 'iron_crossbow_head': 2}
write('data/trtr/trtr/economy/arms.json', {
    # The suits of nylon and aramid are priced here, because their cloth may not be there to price them by.
    'values': {**{f'trtr:raw_{name}_mold': {'0': 0.15} for name in ('sword', 'plate')},
               **{f'trtr:{name}': {'0': value} for name, value in {'nylon_vest': 12, 'combat_helmet': 10, 'plate_vest': 45, 'aramid_leggings': 28, 'aramid_boots': 16}.items()}},
    'routes': [*[route(f'{name}_mold', 1, {f'raw_{name}_mold': 1}, 0.02, 0.0625, 2) for name in ('sword', 'plate')],
               *[route(f'copper_{name}_head', 1, {'minecraft:copper_ingot': 2, f'{name}_mold': 0.125}, 0.3, 1, 2) for name in ('sword', 'plate')],
               *[route(name, 1, {'wrought_iron_bar': bars}, 0.5, 2) for name, bars in BARS.items()],
               *[route(name, 1, {'iron_plate': 1}, 0.7, 2) for name in ('iron_helmet_bowl', 'iron_breastplate', 'iron_cuisses', 'iron_sabatons')],
               route('carbide_tip', 1, {'carbide_blank': 1}, 0.2, level=8), route('ceramic_plate', 1, {'green_ceramic_plate': 1}, 0.5, level=8),
               route('ceramic_bushing', 1, {'raw_ceramic_bushing': 1}, 0.5, level=8)]})

# ---- notebook nodes
NODES = {
    ('iron', 'sword'): ('trtr:iron_sword', 'quench', '硬与韧', 'Hard and Tough', '太软卷刃，太脆折断，剑是在两者之间回火回出来的。',
                        'Too soft and it turns, too brittle and it snaps: a sword is tempered in between.', ['iron_sword']),
    ('iron', 'plate_armour'): ('trtr:plate_cuirass', 'sword', '一身钢', 'A Suit of Steel', '一块平板能折，一块拱板折不动。',
                               'A flat sheet bends; the same sheet arched will not.', ['plate_cuirass']),
    ('electric', 'cemented_carbide'): ('trtr:carbide_pickaxe', 'root', '硬质合金', 'Cemented Carbide', '粉末化不开，就让一点金属先化，把它们粘在一起。',
                                       'The powder will not melt, so let a little metal melt between the grains and hold them.', ['carbide_tip']),
    ('electric', 'ceramic_armour'): ('trtr:plate_vest', 'cemented_carbide', '碎掉子弹', 'To Break the Bullet', '硬的把尖头撞钝，软的把它兜住。',
                                     'The hard plate blunts the point, the soft cloth catches what is left.', ['plate_vest']),
}
for (page, name), (icon, parent, zh, en, zh_text, en_text, items) in NODES.items():
    write(f'data/trtr/advancement/trtr/{page}/{name}.json', {
        'parent': f'trtr:trtr/{page}/{parent}', 'display': {
            'icon': {'id': icon}, 'title': {'translate': f'advancement.trtr.{page}.{name}'}, 'description': {'translate': f'advancement.trtr.{page}.{name}.desc'},
            'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False},
        'criteria': {'has_item': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': [ident(item) for item in items]}]}}}, 'requirements': [['has_item']]})
    lang({f'advancement.trtr.{page}.{name}': (zh, en), f'advancement.trtr.{page}.{name}.desc': (zh_text, en_text)})

# ---- texts
T = {}


def forged(name, zh, en, plain='铁', steel_word='钢', iron_en='Iron', steel_en='Steel'):
    """The names of a forged thing by its steel: Workpieces.name picks one."""
    T[f'item.trtr.{name}'] = (plain + zh, f'{iron_en} {en}')
    T[f'item.trtr.{name}.steel'] = (steel_word + zh, f'{steel_en} {en}')
    T[f'item.trtr.{name}.alloy'] = ('%s' + zh, f'%s {en}')


for kind, zh, en, head_zh, head_en in (('sword', '剑', 'Sword', '剑条', 'Sword Blade'), ('spear', '矛', 'Spear', '矛头', 'Spear Head'), ('crossbow', '弩', 'Crossbow', '弩臂', 'Crossbow Prod')):
    forged(f'iron_{kind}', zh, en)
    forged(f'iron_{kind}_head', head_zh, head_en)
for name, zh, en in (('iron_helmet_bowl', '盔片', 'Helmet Bowl'), ('iron_breastplate', '胸甲片', 'Breastplate'), ('iron_cuisses', '腿甲片', 'Cuisses'), ('iron_sabatons', '足甲片', 'Sabatons'), ('iron_wire', '丝', 'Wire')):
    forged(name, zh, en)
for name, zh, en in (('mail_coif', '锁子头套', 'Mail Coif'), ('mail_hauberk', '锁子甲', 'Mail Hauberk'), ('mail_leggings', '锁子护腿', 'Mail Leggings'), ('mail_boots', '锁子靴', 'Mail Boots'),
                     ('plate_helmet', '板盔', 'Plate Helmet'), ('plate_cuirass', '板胸甲', 'Plate Cuirass'), ('plate_leggings', '板腿甲', 'Plate Leggings'), ('plate_boots', '板靴', 'Plate Boots')):
    forged(name, zh, en)
# The older forged things take the name of their steel as well.
for kind, (zh, en) in {'pickaxe': ('镐', 'Pickaxe'), 'axe': ('斧', 'Axe'), 'shovel': ('锹', 'Shovel'), 'hoe': ('锄', 'Hoe'), 'knife': ('刀', 'Knife'), 'saw': ('锯', 'Saw'), 'file': ('锉', 'File'),
                       'chisel': ('凿', 'Chisel'), 'hammer': ('锤', 'Hammer')}.items():
    T[f'item.trtr.iron_{kind}_head.alloy'] = (f'%s{zh}头', f'%s {en} Head')
    T['item.trtr.' + ('forging_hammer' if kind == 'hammer' else f'iron_{kind}') + '.alloy'] = ('%s锻锤', '%s Forging Hammer') if kind == 'hammer' else (f'%s{zh}', f'%s {en}')
for name, zh, en in (('wrought_iron_bar', '条', 'Bar'), ('iron_plate', '板', 'Plate'), ('iron_pipe', '管', 'Pipe'), ('iron_nails', '钉', 'Nails'), ('iron_chain', '链环', 'Chain Links')):
    T[f'item.trtr.{name}.alloy'] = ('%s' + zh, f'%s {en}')
for metal, (zh, en) in {'copper': ('铜', 'Copper'), 'bronze': ('青铜', 'Bronze')}.items():
    T[f'item.trtr.{metal}_sword'] = (zh + '剑', f'{en} Sword')
    T[f'item.trtr.{metal}_sword_head'] = (zh + '剑条', f'{en} Sword Blade')
    T[f'item.trtr.{metal}_plate_head'] = (zh + '甲片', f'{en} Armour Plate')
for name, zh, en in (('bronze_helmet', '盔', 'Helmet'), ('bronze_cuirass', '胸甲', 'Cuirass'), ('bronze_greaves', '胫甲', 'Greaves'), ('bronze_boots', '战靴', 'War Boots')):
    T[f'item.trtr.{name}'] = ('青铜' + zh, 'Bronze ' + en)
    T[f'item.trtr.{name}.copper'] = ('铜' + zh, 'Copper ' + en)
T.update({
    'steel.trtr.alloy': ('合金钢', 'Alloy Steel'), 'steel.trtr.spring': ('弹簧钢', 'Spring Steel'), 'steel.trtr.high_speed': ('高速钢', 'High-Speed Steel'),
    'steel.trtr.manganese': ('高锰钢', 'Manganese Steel'),
    'item.trtr.raw_sword_mold': ('剑范坯', 'Unfired Sword Mold'), 'item.trtr.sword_mold': ('剑陶范', 'Sword Mold'),
    'item.trtr.raw_plate_mold': ('甲片范坯', 'Unfired Armour Plate Mold'), 'item.trtr.plate_mold': ('甲片陶范', 'Armour Plate Mold'),
    'item.trtr.quilted_cap': ('棉甲帽', 'Quilted Cap'), 'item.trtr.quilted_jacket': ('棉甲', 'Quilted Jacket'),
    'item.trtr.quilted_leggings': ('棉甲护腿', 'Quilted Leggings'), 'item.trtr.quilted_boots': ('棉甲靴', 'Quilted Boots'),
    'item.trtr.combat_helmet': ('锰钢盔', 'Manganese-Steel Helmet'), 'item.trtr.plate_vest': ('插板背心', 'Ceramic Plate Vest'),
    'item.trtr.aramid_leggings': ('芳纶护腿', 'Aramid Leggings'), 'item.trtr.aramid_boots': ('芳纶靴', 'Aramid-Lined Boots'), 'item.trtr.nylon_vest': ('尼龙背心', 'Nylon Vest'),
    'item.trtr.boarded_shield': ('铁边木盾', 'Iron-Rimmed Shield'), 'item.trtr.compound_crossbow': ('滑轮弩', 'Compound Crossbow'),
    'item.trtr.carbide_blank': ('硬质合金坯', 'Pressed Carbide Tips'), 'item.trtr.carbide_tip': ('硬质合金刀头', 'Cemented Carbide Tips'),
    'item.trtr.carbide_pickaxe': ('硬质合金镐', 'Carbide Pickaxe'), 'item.trtr.carbide_sword': ('硬质合金刃剑', 'Carbide-Edged Sword'),
    'item.trtr.green_ceramic_plate': ('碳化硅板坯', 'Green Silicon Carbide Plate'), 'item.trtr.ceramic_plate': ('碳化硅插板', 'Silicon Carbide Plate'),
    'item.trtr.raw_ceramic_bushing': ('陶瓷轴套坯', 'Green Ceramic Bushing'), 'item.trtr.ceramic_bushing': ('工业陶瓷轴套', 'Ceramic Wear Bushing'),
    'item.trtr.chainsaw': ('油锯', 'Petrol Chainsaw'),
    'substance.trtr.tungsten_carbide': ('碳化钨', 'Tungsten carbide'), 'reaction.trtr.tungsten_carburisation': ('钨粉渗碳', 'Carburising tungsten'),
    'temper.trtr.secondary': ('560 ℃，二次硬化', 'at 560 °C, secondary-hardened'), 'temper.trtr.toughened': ('水韧，不用回火', 'water-toughened, needs no tempering'),
    'temper.trtr.embrittled': ('又烧热过，变脆了', 'heated again and brittle'),
    'message.trtr.forge.reforged': ('重新锻平，和新的一样；还要淬火', 'Forged true again, as good as new; it wants quenching'),
    'tooltip.trtr.forge.worn': ('用掉了 %s%%；烧红锤一下就补平', '%s%% worn; heat it and strike once to forge it true'),
    'tooltip.trtr.suit.absorbs': ('另外挡掉物理伤害 %s%%、箭和爆炸 %s%%', 'Also takes %s%% off physical damage, %s%% off arrows and explosions'),
    'tooltip.trtr.suit.absorbs_blast': ('另外挡掉箭和爆炸 %s%%', 'Also takes %s%% off arrows and explosions'),
    'tooltip.trtr.crossbow.power': ('平均伤害 %s，张弦 %s 秒', 'About %s damage, %s s to span'),
    'message.trtr.chainsaw.fuel': ('汽油 %s/%s mB', 'Petrol %s/%s mB'), 'message.trtr.chainsaw.not_petrol': ('这不是汽油，点不着', 'That is not petrol: it will not fire'),
    'message.trtr.chainsaw.empty': ('油尽了，剩下的还挂着', 'Out of petrol: the rest still stands'),
    # one usage line each (integration.UsageTooltips)
    'tooltip.trtr.iron_wire': ('两根条、动物脂和拉丝板拉六卷；编锁子甲，铁钉当铆钉', 'Two bars, tallow and a draw plate make six coils; woven into mail, with nails for rivets'),
    'tooltip.trtr.copper_plate_head': ('另一只手拿石锤冷锻，锻到头再配皮革拼甲', 'Hammer it cold with a stone hammer in the other hand, then join it with leather'),
    'tooltip.trtr.iron_helmet_bowl': ('淬火、回火后配鞣制革和铁钉拼成盔', 'Quench and temper it, then join with tanned leather and nails'),
    'tooltip.trtr.iron_breastplate': ('前后各一片，淬火、回火后拼成胸甲', 'One for the breast, one for the back; quench and temper both'),
    'tooltip.trtr.iron_cuisses': ('淬火、回火后配鞣制革和铁钉拼成腿甲', 'Quench and temper it, then join with tanned leather and nails'),
    'tooltip.trtr.iron_sabatons': ('淬火、回火后配鞣制革和铁钉拼成靴', 'Quench and temper it, then join with tanned leather and nails'),
    'tooltip.trtr.carbide_blank': ('一碰就碎，进通氢的自热烧结瓶', 'Crumbles at a touch; into the sintering bottle under hydrogen'),
    'tooltip.trtr.carbide_tip': ('用黄铜和硼砂钎焊在钢的镐头、剑条上', 'Brazed with brass and borax onto a steel pick head or blade'),
    'tooltip.trtr.green_ceramic_plate': ('电阻炉里自己烧到 1750 K，保温一分钟', 'A resistance furnace takes it to 1750 K by itself and holds a minute'),
    'tooltip.trtr.ceramic_plate': ('两块插进芳纶背心；不会碎，不用换', 'Two go into an aramid vest; they do not crack or need replacing'),
    'tooltip.trtr.raw_ceramic_bushing': ('压模压制的氧化铝或碳化硅轴套坯，进电阻炉烧到 1750 K 烧结', 'Pressed alumina or silicon carbide bushing blank; sinters in a resistance furnace at 1750 K'),
    'tooltip.trtr.ceramic_bushing': ('装在泵和机械轴承里的陶瓷耐磨件，比铜硬十几倍；硬轴套配软轴会磨轴，宜配淬硬钢轴', 'Ceramic wear bushing for pumps and machine journals, far harder than copper; pair with a hardened steel shaft or it wears the shaft down'),
    'tooltip.trtr.chainsaw': ('对着装汽油的容器右键灌油，或把油罐拿在另一只手；锯断树脚整棵树倒下，潜行只锯一段',
                              'Use on a vessel of petrol to fill, or hold the can in the other hand; cut the foot and the whole tree falls, sneak for one log'),
    'tooltip.trtr.sword_mold': ('在范坯上刻出来，或拿剑条、铜剑往上压', 'Carve it in a mold blank, or press a cast blade or a copper sword into one'), 'tooltip.trtr.plate_mold': ('在范坯上刻出来，或拿木碗、甲片往上压', 'Carve it in a mold blank, or press a wooden bowl or a cast plate into one'),
    # the exhibition
    **{f'showcase.trtr.suit.{key}': names for key, names in {'quilted': ('棉甲', 'Quilt'), 'bronze': ('青铜甲', 'Bronze'), 'mail': ('锁子甲', 'Mail'), 'plate': ('板甲', 'Plate'),
                                                          'nylon': ('尼龙背心', 'Nylon vest'), 'composite': ('锰钢盔、插板背心、芳纶', 'Manganese steel, ceramic, aramid')}.items()},
    # viewer
    'compat.trtr.cond.carbide_powder': ('通氢，下面是鼓风的炉火，%s K 以上；钨和炭一比一', 'Under hydrogen over a blown fire, above %s K; one of carbon to one of tungsten'),
    'compat.trtr.cond.carbide_sinter': ('通氢，自己通电烧到 %s K，镍化开把粉粒粘住', 'Under hydrogen it heats itself to %s K: the nickel melts and binds the grains'),
    'compat.trtr.cond.ceramic_fire': ('电阻炉自己烧到 %s K 保温：硅化开，和炭生成碳化硅，把颗粒粘牢', 'The furnace goes to %s K by itself: the silicon melts and turns the carbon into more carbide, which binds the grains'),
    'compat.trtr.cond.reforge': ('锤子和旧的放进合成格，拆出锻件；烧红，砧上锤一下，再淬火、回火、装柄', 'Hammer and worn piece in the grid give the forging back; heat it, strike it once, quench, temper, haft'),
    'compat.trtr.cond.saw_fuel': ('每锯一段原木烧 %s mB，满箱 %s mB', '%s mB to a log, %s mB in the tank'),
})
lang(T)
print('arms data generated.')

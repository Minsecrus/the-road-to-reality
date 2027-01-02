"""Data and pictures of the player wiki (wiki/, docs/briefs/wiki.md), taken from the game.

  ./gradlew.bat runGameTestServer      writes run/m0-gametest/trtr-registry-dump.json and trtr-wiki-dump.json
  python scripts/export_wiki.py        writes wiki/.vitepress/data/*.json and wiki/public/i/*.png

Nothing written here is committed: the pictures contain vanilla textures. Missing input stops the export with a
message; an entry that cannot be filled is never written half empty.
"""
from __future__ import annotations

import glob
import json
import re
import shutil
import sys
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import render_models as rm  # noqa: E402
from PIL import Image  # noqa: E402

REPO = Path(__file__).resolve().parents[1]
GAME = REPO / 'run/m0-gametest'
DATA = REPO / 'src/main/resources/data/trtr'
OUT, PICTURES = REPO / 'wiki/.vitepress/data', REPO / 'wiki/public/i'


def need(path: Path, how: str) -> dict:
    if not path.exists():
        raise SystemExit(f'{path} is missing: {how}')
    return json.loads(path.read_text(encoding='utf-8'))


DUMP = need(GAME / 'trtr-registry-dump.json', 'run ./gradlew.bat runGameTestServer')
WIKI = need(GAME / 'trtr-wiki-dump.json', 'run ./gradlew.bat runGameTestServer')
LANG = need(REPO / 'src/main/resources/assets/trtr/lang/zh_cn.json', 'run scripts/generate_all.py')


def vanilla_lang() -> dict:
    for index in glob.glob(str(Path.home() / '.gradle/caches/neoformruntime/assets/indexes/*.json')):
        entry = json.loads(Path(index).read_text(encoding='utf-8'))['objects'].get('minecraft/lang/zh_cn.json')
        if entry:
            found = Path(index).parents[1] / 'objects' / entry['hash'][:2] / entry['hash']
            if found.exists():
                return json.loads(found.read_text(encoding='utf-8'))
    raise SystemExit('the vanilla zh_cn.json is not in the Gradle asset cache: run ./gradlew.bat createClientCheckLaunchScript once')


VANILLA = vanilla_lang()
WORDS = {**VANILLA, **LANG}
unknown: set[str] = set()


def text(part: dict) -> str:
    """The Chinese text of a component written by WikiDump."""
    if 'k' in part:
        pattern = WORDS.get(part['k'], part.get('f'))
        if pattern is None:
            unknown.add(part['k'])
            pattern = part['k']
        args = [text(arg) for arg in part.get('a', [])]
        order = iter(args)
        out = re.sub(r'%(?:(\d+)\$)?([sd%])', lambda m: '%' if m[2] == '%' else args[int(m[1]) - 1] if m[1] else next(order, ''), pattern)
    else:
        out = part.get('s', '')
    return re.sub('§.', '', out + ''.join(text(more) for more in part.get('x', [])))


def tidy(line: str) -> str:
    """Game text joins colour words and numbers with spaces; on a page that reads badly."""
    line = re.sub(r'不发光（(\d+) K）', r'\1 K', line)
    line = re.sub(r'(?<=[\u4e00-\u9fff）：，]) +(?=[\u4e00-\u9fff（])|(?<=）) +', '', line)
    line = re.sub(r'(\d+) K到 ?(\d+) K(?:之间发生)?', r'\1～\2 K', line)
    return re.sub(r'^(?:发生地|设备)：', '', line.replace('以上发生', '以上').replace('以下发生', '以下').replace('之间发生', ''))


def ident(name: str) -> str:
    return name if ':' in name else 'minecraft:' + name


def slug(item: str) -> str:
    """Address and picture name of an item: vanilla items get a prefix."""
    space, path = item.split(':')
    return path if space == 'trtr' else f'{space}-{path}'


def item_name(item: str) -> str:
    if item in WIKI['items']:
        return text(WIKI['items'][item]['name'])
    space, path = item.split(':')
    for kind in ('item', 'block'):
        if f'{kind}.{space}.{path}' in WORDS:
            return WORDS[f'{kind}.{space}.{path}']
    if item == 'minecraft:potion':
        return WORDS['item.minecraft.potion.effect.water']
    unknown.add(item)
    return path


# ---------------------------------------------------------------------------------------------------- recipes

ALL_ITEMS = set(DUMP['all_items'])
TAGS = WIKI['item_tags']
EMPTY_PAILS = {'trtr:water_pail': ['trtr:wooden_bucket', 'minecraft:water_bucket'], 'trtr:milk_pail': ['trtr:wooden_milk_bucket', 'minecraft:milk_bucket'],
               'trtr:stainless_steel': ['trtr:alloy_steel_ingot'], 'trtr:soft_glass_seal_wire': ['trtr:seal_wire']}
# trtr:holds, so much of a substance: what it comes as.
HOLDS_AS = {'bar': 'trtr:sintered_metal_bar', 'wire': 'trtr:fine_wire'}
LOOSE_METALS = {'nickel', 'magnesium', 'aluminum'}


def options(ingredient) -> list[str]:
    """The items an ingredient accepts, those of the mod first."""
    if isinstance(ingredient, list):
        found = [item for part in ingredient for item in options(part)]
    elif 'tag' in ingredient:
        found = list(TAGS.get(ident(ingredient['tag']), []))
    elif 'item' in ingredient:
        found = [ident(ingredient['item'])]
    elif ingredient.get('type') in EMPTY_PAILS:
        found = list(EMPTY_PAILS[ingredient['type']])
    elif ingredient.get('type') == 'trtr:steel_stock':
        found = [ident(ingredient['item'])]
    elif ingredient.get('type') == 'trtr:holds':
        loose = 'trtr:metal_button' if ingredient['substance'] in LOOSE_METALS else 'trtr:crystals'
        found = [HOLDS_AS.get(ingredient.get('form'), loose)]
    elif 'items' in ingredient:
        found = [ident(item) for item in ([ingredient['items']] if isinstance(ingredient['items'], str) else ingredient['items'])]
    elif 'base' in ingredient:
        found = options(ingredient['base'])
    elif 'children' in ingredient:
        found = [item for part in ingredient['children'] for item in options(part)]
    else:
        raise SystemExit(f'unknown ingredient {ingredient}')
    return list(dict.fromkeys(sorted(found, key=lambda item: not item.startswith('trtr:'))))


def crafting() -> dict:
    """Recipe file name -> {out, count, grid: rows of option lists} (shapeless: one list) or a cooking recipe."""
    recipes = {}
    for file in sorted((DATA / 'recipe').glob('*.json')):
        value = json.loads(file.read_text(encoding='utf-8'))
        result = value.get('result') or {}
        out = ident(result['id']) if 'id' in result else None
        if not out:
            continue  # rules in code (assembly by composition and the like): the process entries describe them
        entry = {'id': file.stem, 'out': out, 'count': result.get('count', 1)}
        if 'pattern' in value:
            width = max(len(row) for row in value['pattern'])
            entry['grid'] = [[options(value['key'][cell]) if cell != ' ' else [] for cell in row.ljust(width)] for row in value['pattern']]
        elif 'ingredients' in value:
            cells = [options(part) for part in value['ingredients']]
            side = 2 if len(cells) <= 4 else 3
            entry['grid'] = [(cells[i:i + side] + [[]] * side)[:side] for i in range(0, len(cells), side)]
            entry['loose'] = True
        elif value['type'] == 'trtr:chiselling':
            entry['grid'] = [[options(value['stone']), TAGS.get('trtr:chisels', [])]]
            entry['loose'] = True
        elif 'ingredient' in value:
            entry['cook'] = options(value['ingredient'])
            entry['seconds'] = value.get('cookingtime', 200) // 20
        else:
            raise SystemExit(f'{file.name}: recipe type {value["type"]} is not handled')
        if any(cell == [] and False for row in entry.get('grid', []) for cell in row):
            raise SystemExit(f'{file.name}: empty ingredient')
        recipes[file.stem] = entry
    return recipes


# ---------------------------------------------------------------------------------------------------- processes

def processes() -> tuple[list, dict]:
    listed, stations = [], {}
    for entry in WIKI['processes']:
        if 'station_of' in entry:
            stations[entry['station_of']] = [item for item in entry['stations'] if item in ALL_ITEMS]
            continue
        side = lambda slots: [{'items': list(dict.fromkeys(option['id'] for option in slot)), 'count': slot[0]['count'],
                               'name': text(slot[0]['name'])} for slot in slots if slot]
        listed.append({'category': entry['category'], 'id': entry['id'], 'reaction': entry.get('reaction'),
                       'in': side(entry['in']), 'out': side(entry['out']),
                       'lines': [line for line in (tidy(text(cond)) for cond in entry['conditions']) if line],
                       'conds': [cond['cond'] for cond in entry['conditions']]})
    return listed, stations


# ---------------------------------------------------------------------------------------------------- where things come from

def drops() -> dict:
    """item -> blocks and other loot that give it (a block that drops itself is no source)."""
    found = defaultdict(set)

    def walk(node, source):
        if isinstance(node, dict):
            if node.get('type') in ('minecraft:item', 'item') and 'name' in node:
                found[ident(node['name'])].add(source)
            for value in node.values():
                walk(value, source)
        elif isinstance(node, list):
            for value in node:
                walk(value, source)
    for file in sorted((DATA / 'loot_table').rglob('*.json')):
        kind, name = file.relative_to(DATA / 'loot_table').parts[0], file.stem
        walk(json.loads(file.read_text(encoding='utf-8')), ('block' if kind == 'blocks' else kind, f'trtr:{name}'))
    return {item: {source for source in sources if source != ('block', item)} for item, sources in found.items()}


def created_in_code() -> dict:
    """Items whose field is used to make a stack somewhere in the mod: item -> files. The last word on 'cannot be had'."""
    fields = {}
    sources = {file: file.read_text(encoding='utf-8') for file in (REPO / 'src/main/java').rglob('*.java') if 'showcase' not in file.parts}
    for file, code in sources.items():
        for name, item in re.findall(r'(?:DeferredItem|DeferredBlock|DeferredHolder)<[^;=]*>\s+(\w+)\s*=\s*[^;]*?"([a-z0-9_]+)"', code):
            fields.setdefault(name, f'trtr:{item}')
    made = defaultdict(set)
    for file, code in sources.items():
        for name in re.findall(r'(?:new ItemStack|Compositions\.with|\.asStack|toStack|Supplier\w*)\((?:\w+\.)*([A-Z][A-Z0-9_]+)(?:\.get\(\))?', code):
            if name in fields:
                made[fields[name]].add(file.stem)
        for name in re.findall(r'"trtr:([a-z0-9_]+)"', code):
            made[f'trtr:{name}'].add(file.stem)
    return made


# Where the items come from that no data file names, checked in the code. Words a player can act on; {id} is an item.
BY_HAND = {
    **{part: '在{electrician_bench}的“做元件”一页上做，尺寸自己定' for part in ('resistor', 'rheostat', 'coil', 'slider_coil', 'paper_capacitor', 'variable_capacitor', 'relay')},
    'magnet_wire': '一段铜的{overhead_wire}和一根{thread}合成，出四卷', 'circuit_blueprint': '纸放在{electrician_bench}上，照台上的板子描',
    'chart_strip': '拿一张纸右键画着线的{chart_recorder}或{process_controller}，换下来的那张就是',
    'printed_circuit_board': '画好线的{copper_clad_board}右键一只装着三氯化铁溶液的容器',
    'seal_wire': '芯料（铂、镍铁合金或一卷钨{fine_wire}）、一块铜锭和{draw_plate}合成，出 16 根，拉丝板留下',
    'valve_blank': '在{valve_bench}上从{valve_stem}装起，套上{glass_flask}封口', 'dud_valve': '没抽干净、封裂了、照得太久的管子',
    'dewar_flask': '{open_dewar}放进{mercury_vacuum_pump}抽空夹层',
    'fused_quartz': '{resistance_furnace}里只装沙子，四份以上，自己烧到 2100 K，保温一分钟', 'trichlorosilane_bottle': '{rectifying_column}装上{reagent_bottle}蒸粗三氯氢硅',
    'germanium_tetrachloride_bottle': '{rectifying_column}装上{reagent_bottle}蒸粗四氯化锗', 'pure_germanium_dioxide': '{etching_sink}里倒清水，放进{germanium_tetrachloride_bottle}',
    'germanium_bar': '{diffusion_furnace}里通氢还原二氧化锗，再升温化成条', 'silicon_rod': '{siemens_reactor}里从{trichlorosilane_bottle}长出来',
    'germanium_crystal': '{crystal_puller}里从{germanium_bar}拉出来', 'silicon_crystal': '{crystal_puller}里从{silicon_rod}拉出来，或在装了{rf_coil}的{zone_refiner}里走一遍',
    'germanium_seed': '蹲下拿{wire_saw}锯单晶，或锯慢速区熔过的{germanium_bar}', 'silicon_seed': '蹲下拿{wire_saw}锯单晶，或锯慢速区熔过的{silicon_rod}',
    'germanium_wafer': '{wafer_saw}切{germanium_crystal}或{germanium_bar}', 'silicon_wafer': '{wafer_saw}切{silicon_crystal}',
    'doping_pellet': '磷、硼酸、砒霜、铟或镓的{crystals}和一份沙子合成，一次十六粒', 'photoresist': '一根骨头和铬酸钠{crystals}合成，一次十六份',
    'crystal_diode': '{clean_bench}上用{germanium_wafer}装', 'point_contact_transistor': '{clean_bench}上用单晶{germanium_wafer}装', 'alloy_transistor': '{clean_bench}上摆铟珠，{diffusion_furnace}里烧结，再装',
    'planar_transistor': '三次光刻、两次扩散做完的{silicon_wafer}，在{clean_bench}上装', 'power_diode': '{clean_bench}上用深扩散硼的{silicon_wafer}装', 'solar_cell': '{clean_bench}上用浅扩散磷的{silicon_wafer}装',
    'integrated_circuit': '按电路板刻的{photomask}做完的{silicon_wafer}，在{clean_bench}上装',
    'yellowcake': '铀浸出液里加氨水或过氧化氢，沉底后空手刮出', 'radium_barium_chloride': '铀矿浸出剩的渣用热纯碱液换过、盐酸溶开、蒸干后刮出',
    'zinc_sulfide': '硫酸锌溶液里加硫化钠沉出白粉，整堆放进合成格分份', 'silver_nitrate': '银溶在硝酸里蒸干，整堆放进合成格分份',
    'uranium_pellets': '二氧化铀整堆放进合成格分份', 'uranium_rod': '{thermite_pot}里用镁还原出的铀放进合成格分份',
    'fuel_can': '铝块放进合成格分份', 'nuclear_graphite': '{graphite_block}在{tube_furnace}里通氯气提纯，取出后放进合成格分份',
    'metal_fuel_slug': '{uranium_rod}和{fuel_can}合成', 'oxide_fuel_slug': '{uranium_pellets}和{fuel_can}合成',
    'heavy_water_flask': '从{heavy_water_cell}里空手取', 'phosphorus_tracer': '{sulfur_capsule}在运转着的{pile_console}里照够以后弹出', 'developed_plate': '{photographic_plate}压过样品后右键冲洗',
    'naphthalene': '蒸焦油时，中油的接收容器凉下来，萘沉底后空手刮出', 'carbolic_acid': '酚钠液通二氧化碳，放进{settling_tank}沉底后刮出',
    'mauveine': '染缸里的紫色浑液放进{settling_tank}沉底后刮出', 'alizarin': '{tube_furnace}里用蒽醌和{caustic_soda}熔成',
    'salicylic_acid': '{tube_furnace}里烧出的水杨酸钠加硫酸，沉底后刮出', 'bakelite_resin': '福尔马林和{carbolic_acid}在缸里煮，沉底后刮出',
    'bakelite': '{bakelite_resin}在{moulding_press}里热压',
    'acetanilide': '苯胺和醋酸在缸里烧开，浑液放进{settling_tank}沉底后刮出',
    'aspirin': '{salicylic_acid}、乙酸酐加一滴硫酸，水浴上的缸里 333～373 K；浑液放进{settling_tank}沉底后刮出',
    'sulfanilamide': '{acetanilide}氯磺化、冷氨水氨解、稀盐酸里回流水解，浑液放进{settling_tank}沉底后刮出',
    'penicillin': '{fermenter}长出的培养液用{filter_rack}滤掉菌丝，在露天的{evaporating_pan}里不生火晾着浓缩，结晶后刮出',
    'mould_culture': '长好一炉的{fermenter}空手右键刮一碟；头一碟拿一块长了霉的坏食物接种得来',
    'red_mud': '{bauxite}在{bayer_digester}里溶出后，沉在{settling_tank}或滤架底下，漏斗或空手取出，一块铝土矿剩一件',
    'guano': '洞里倒挂的蝙蝠不时掉在地上', 'chrome_charge': '含铬铁矿的{crushed_ore}或精矿和{soda_ash}合成', 'chrome_clinker': '{chrome_charge}入窑烧到 1300 K 以上',
    'chrome_salt': '{chrome_clinker}水浸，黄液里加硫酸和二氧化硫水转绿，蒸干后刮出',
    'tinplate': '{iron_plate}对着开盖、化着纯锡液的{crucible_furnace}右键，蘸一下成一张', 'tinned_copper_pot': '{copper_pot}对着开盖、化着纯锡液的{crucible_furnace}右键挂锡',
    'berry_preserve': '锅、两份甜浆果和一份糖（或蜂蜜）放进合成格，出两份，锅留下', 'foul_water_bottle': '玻璃瓶从受污染的水里灌',
    'soft_rock': '地表的灰白软岩', 'charcoal_heap': '封严的柴堆烧透后留下', 'wood_tar': '点火前把空{jar}放在柴堆脚下，封严烧完流满一罐',
    'cast_concrete': '{fresh_concrete}浇下十分钟后硬化', 'reinforced_concrete': '{fresh_reinforced_concrete}浇下十分钟后硬化',
    'saltpeter': '硝土或{nitre_bed}的硝液结晶，单独放进合成格整理', 'salt_cake': '{crystals}里芒硝占六成以上，单独放进合成格整理',
    'caustic_soda': '苛化后的碱液蒸干，{crystals}单独放进合成格整理', 'ammonium_sulfate': '氨水加硫酸后蒸干，{crystals}单独放进合成格整理',
    'superphosphate': '磷灰石加硫酸，得到的{crystals}单独放进合成格整理', 'sulfide_waste': '浸过黑灰的渣，{crystals}单独放进合成格整理',
    'alum': '{alunite}焙烧、水浸、结晶，{crystals}单独放进合成格整理', 'ammonium_nitrate': '氨水加硝酸后蒸干，{crystals}单独放进合成格整理',
    'vanadium_slag': '磁铁矿炼的铁水在转炉里不加石灰吹，出钢时倒出的渣', 'ground_vanadium_slag': '{vanadium_slag}放进{millstone}磨',
    'vanadium_charge': '{ground_vanadium_slag}和够量的{soda_ash}合成', 'roasted_vanadium_slag': '{vanadium_charge}入窑烧到 1000 K 以上',
    'vanadium_catalyst': '五氧化二钒{crystals}、{potash}和{diatomite}合成',
    'platinum_net': '铂丝拉成；用过的可以溶在王水里回收再做', 'platinum_gauze': '铂在合成格里织成',
    'oil_sand': '挖开{oil_sandstone}得到', 'asphalt': '挖{natural_asphalt}，或让原油、塔底渣在容器里静置后刮罐底',
    'paraffin_wax': '蜡段（二十五烷）在容器里凉下来凝在罐底，空手刮出', 'mineral_oil': '润滑油段（二十烷）在容器里凉下来凝在罐底，空手刮出',
    'hand_lodestone': '敲{magnetite_float}，四块里约出一块', 'waste_rock_dump': '{ore_sorting_table}旁边自己堆起来',
    'anode_slime': '{copper_refining_cell}精炼粗铜，沉在槽底', 'overhead_wire': '金属、{draw_plate}和{porcelain_insulator}放进合成格，一块出八段',
    'conductor_coil': '一块金属和{draw_plate}放进合成格', 'steel_cored_coil': '八卷铝的{conductor_coil}和一卷{wire_rope}放进合成格',
    'busbar': '三块金属和{porcelain_insulator}放进合成格，出两段', 'iron_red_pigment': '两份黄铁矿烧渣放进合成格研细',
    'plant_fiber': '拿{flint_sickle}对着草地割，一片割得一二十把；打草丛和蕨，四次约有三次；收成熟的小麦得两份，剪刀剪的没有',
    'mouldy_hay': '{hay_bale}淋着雨、挨着泥地放久了',
    'sinew': '牛、马、疣猪兽、北极熊掉落', 'horn': '牛掉落，两头里约有一头', 'raw_fat': '牛、猪、羊、疣猪兽、北极熊掉落',
    'bark': '刮刀给原木去皮；七年的栎树萌条也剥得下', 'resin': '蹲下用刮刀在云杉原木上割口，以后拿刀再割，脂渗进杯里空手取',
    'withe': '打藤蔓和枯灌木，一半机会；树桩上刚发的萌条',
    'supply_contract': '邻镇摊位货架后面白拿；行商、车夫带回消息以后自家摊位上也有',
    'cheese': '{brewing_crock}里四桶奶、一份盐、一点乳清，放一天一夜',
    'ale': '{brewing_crock}里煮开大麦、投酵母发几天', 'vinegar': '{brewing_crock}里的酒叫杂菌占了上风',
    'yeast': '{brewing_crock}里发完酒剩下的', 'spent_grain': '{brewing_crock}里酿完酒剩下的', 'whey': '{brewing_crock}里做完奶酪剩下的',
    'white_flour': '{flour}进{bolter}过筛', 'middlings': '{flour}进{bolter}过筛', 'bran': '{flour}进{bolter}过筛',
    'pliant_twig': '空手或拿普通工具打树叶，四次约有一次，剪刀剪的没有',
    'charcoal_powder': '木炭放进{quern}磨，一块出两份', 'agricultural_lime': '方解石放进{quern}磨，一块出两份',
    'hot_stone': '拿{loose_stone}对着燃着的篝火右键', 'digging_stick': '蹲下拿木棍对着燃着的篝火烤',
    'ground_stone_axe': '拿{rough_stone_axe}在湿砂岩上磨两分钟', 'bone_needle': '手持骨头，另一只手拿燧石工具刮',
    'dried_meat': '生肉挂在{meat_rack}上晾干', 'smoked_meat': '生肉挂在{meat_rack}上，下面烧着篝火', 'stew': '{clay_pot}里加水煮肉和菜，用碗盛',
    'porridge': '{clay_pot}里加水煮谷物，用碗盛', 'steamed_bun': '{clay_pot}上架{steamer}，蒸{flour}', 'brine_pot': '拿{clay_pot}舀海水',
    'ore_chunk': '挖矿石方块掉落，或敲地上的转石', 'fireclay': '煤层底下和高岭土坑', 'salt_spring': '岩盐丘上方的地面',
    'slaked_lime': '{quicklime}受潮，或丢进水里', 'glassmakers_soap': '软锰矿{ore_chunk}单独放进合成格', 'magnifier': '一片{glass_lens}和木棍合成',
    'test_tile': '{raw_test_tile}晾干，放进{kiln}烧', 'enamelled_tank': '{unfired_enamelled_tank}放进{kiln}烧到 1100 K',
    'supply_contract': '别的镇子的摊位上，货架后面白拿',
    'taps_and_dies': '{screw_lathe}上拿好钢条车，或者照着旧的再攻一副', 'screwed_pipe': '{iron_pipe}和{taps_and_dies}放进合成格',
    'die_blank': '四根没有渣的钢条和一件样品放进合成格', 'forging_die': '{die_blank}上{planer}刻',
    'grog': '一手{stone_hammer}，一手{chamotte}，右键砸碎', 'flint_chips': '打制燧石时敲坏了，剩下一把碎片', 'marly_limestone': '石灰岩地带，和石灰岩混在一起',
    'whitewashed_bricks': '拿{limewash}刷砖墙', 'whitewashed_stone': '拿{limewash}刷石墙', 'whitewashed_planks': '拿{limewash}刷木板',
    'barley': '打草，三十次约一次；种下收更多', 'bean': '打草，五十次约一次；种下收更多',
    'rice': '在河边、沼泽和丛林打草，偶尔得到；种在水田里收更多', 'millet': '打草偶尔得到；种下收更多', 'rapeseed': '打草偶尔得到；种下收更多',
    'sesame': '打草偶尔得到；种下收更多', 'sugar_beet': '打草偶尔得到；种下收更多',
    'soil_sample': '蹲下拿锹对着耕地右键', 'manure': '给{manure_pen}添上草料，圈里的牲口吃进去多少就攒下多少；{latrine}里也起得出来', 'river_mud': '拿{digging_stick}对着水下的泥底右键', 'thomas_phosphate': '{basic_converter}吹高磷生铁倒出的渣',
    'scraped_hide': '{hide}搭在{scraping_beam}上用{flint_knife}刮净，也可以一手拿皮一手拿刀',
    'limed_hide': '刮净的皮在石灰水的{tanning_pit}里泡三天', 'delimed_hide': '{limed_hide}在清水的{tanning_pit}里过一下',
    'tawed_leather': '脱灰皮在加了{alum}和{salt}的{tanning_pit}里泡一天', 'thread': '拿纤维和{spindle}纺，或用{spinning_wheel}', 'cloth': '{hand_loom}上织',
    'tallow': '{raw_fat}放进不加水的{clay_pot}里熬', 'plant_oil': '油料放进{oil_press}榨',
    'iron_bloom': '{bloomery_door}封着的块炼炉烧完一炉，从炉门掏出来', 'coked_heap': '盖严的{coal_heap}烧透后留下',
    'zeolite': '{raw_zeolite}入窑烧到 1150 K',
    'silica_brick': '{raw_silica_brick}入窑烧', 'dolomite_brick': '{raw_dolomite_brick}入窑烧', 'spiegeleisen': '高炉用含锰的矿，生铁含锰到 8% 就是它',
    'blast_furnace_slag': '高炉、转炉和平炉出的渣', 'sand_mold': '拿样件和{molding_sand}合成', 'cast_iron_pot': '生铁浇进锅的砂型',
    'fire_grate': '生铁浇进炉篦的砂型', 'gear_blank': '生铁浇进齿轮的砂型', 'mill_roll': '生铁浇进轧辊的砂型', 'rough_cylinder': '生铁浇进气缸的砂型',
    'silvered_mirror': '玻璃板、糖、木棍和一罐硝酸银的氨水合成，罐子留下；银丢进硝酸化成硝酸银',
    'iron_girder': '{rolling_mill}换到大梁的孔型，喂三根烧热的熟铁条', 'steel_girder': '{rolling_mill}换到大梁的孔型，喂三根烧热的无渣钢条',
    'jaw_plate': '合金钢水化在{steel_ladle}里，拿颚板的砂型去浇；生铁也能在铸床上浇', 'machine_frame': '生铁浇进机架的砂型', 'washed_coal': '烟煤过一遍{ore_jig}', 'coal_refuse': '{ore_jig}洗煤时沉下来',
    'cannon_casting': '生铁浇进炮管的砂型', 'cannon_ball': '生铁浇进铁弹的砂型', 'rail_chair': '生铁浇进轨枕座的砂型',
    'crude_lead_screw': '{treadle_lathe}车铁条', 'lead_screw': '{screw_lathe}装上任一根丝杠车铁条', 'precision_lead_screw': '{screw_lathe}拿自己车的丝杠换上去再车，一根比一根匀，匀到百分之三毫米就是它',
    'punched_tape': '拿一张纸右键{numeric_controller}，装上一条空白的；写好的一条和一张纸在合成格里照着再打一条', 'steel_spring': '{screw_lathe}或{treadle_lathe}拿钢条绕，潜行空手右键换到这样活，再淬火、回到蓝', 'steel_shaft': '{screw_lathe}或{treadle_lathe}车钢条，潜行空手右键换到这样活', 'limit_gauge': '{iron_file}和一块熔炼过的钢轧的{iron_plate}在合成格里锉成，锉留下', 'micrometer': '{precision_lead_screw}、一锭铁和{bronze_ingot}在合成格里拼装，换成黄铜更准', 'cut_gear': '{planer}刨{gear_blank}', 'fixture': '两块{iron_plate}、一把{iron_nails}和一件做好的{cut_gear}、{machined_frame}、{bored_cylinder}或{forging_die}在合成格里做成，样件还你', 'machined_frame': '{planer}刨{machine_frame}',
    'valve_gear': '{grinder}磨熔炼过的钢轧的{iron_plate}', 'balance': '合成格里用零件拼装，零件越精，读数越准', 'hydrometer': '合成格里用零件拼装，零件越精，读数越准',
    'burette': '{glass_tube}、{glass_flask}和{soda_ash}在合成格里拼装', 'spectroscope': '望远镜、{glass_lens}和{brass_ingot}在合成格里拼装',
    'microscope': '{magnifier}、{glass_lens}和{brass_ingot}在合成格里拼装',
    'mercury_thermometer': '合成格里用零件拼装，零件越精，读数越准', 'pyrometer': '合成格里用零件拼装，零件越精，读数越准',
    'dynamometer': '{wooden_gear}、钟和一锭铁在合成格里拼装，换成黄铜更准',
    'assay_reagent': '硝酸和{glazed_jar}合成', 'assay_slip': '{assay_bench}上化验一份矿',
    'lead_ingot': '{lead_pan}或{crucible_furnace}炼方铅矿，浇锭', 'crude_lead': '{lead_pan}炼含银的方铅矿', 'solder': '铅和锡同炉熔化，浇锭',
    'liquation_cake': '含银粗铜和铅同炉熔化，浇锭', 'silver_button': '{crude_lead}放在{cupellation_hearth}的灰皿上吹，铅吹尽后留下', 'silver_ingot': '银扣进{crucible_furnace}浇锭',
    'zinc_ingot': '{zinc_retort}里用木炭还原炉甘石', 'brass_ingot': '铜和锌同炉熔化，或敲开烧好的{cementation_crucible}', 'bone_ash': '骨头入窑烧',
    'carbon_filament': '{filament_pack}入窑烧',
    'dry_cell': '{zinc_ingot}、软锰矿、木炭和氯化铵晶体在合成格里配，一次最多四节', 'spent_dry_cell': '{dry_cell}用完了剩下的',
    'litharge': '灰吹时拿锹从灰皿边上耙', 'amalgam': '{mercury_flask}和含金银的{crushed_ore}合成', 'spent_cupel': '灰吹完一炉，换下来的灰皿',
    'mercury_flask': '{zinc_retort}里蒸朱砂', 'sulfur': '{zinc_retort}里蒸自然硫或黄铁矿', 'green_vitriol': '黄铁矿铺在{weathering_bed}上风化',
    'cementation_crucible': '铜锭、炉甘石、木炭和{crucible}合成，再入窑烧', 'wooden_milk_bucket': '拿空{wooden_bucket}对着成年的牛或山羊右键',
    'fried_meat': '{cast_iron_pot}、生肉和油脂合成', 'potted_meat': '{crock}、熟肉和油脂合成', 'spent_torch': '火把烧完留下',
    'selenium': '收了二氧化硒的水里通二氧化硫，沉出来后空手刮',
    'ammonium_molybdate': '三氧化钼投进氨水里溶开，蒸干刮出',
    'coin': '熔化的铜、银或金浇进{coin_mold}', 'alloy_steel_ingot': '{steel_ladle}里往钢水加合金，浇锭',
    # final round, line A
    'magnesium_hydroxide': '海水晒剩的苦卤里加{slaked_lime}，从槽底刮出', 'magnesia': '{magnesium_hydroxide}入窑烧',
    'magnesia_brick': '{raw_magnesia_brick}入窑烧到 1700 K', 'wild_root': '蹲下拿{digging_stick}或{bone_shovel}挖草地、泥土',
    'compost': '原版堆肥桶满了，空手掏',
    # 橡胶与塑料（docs/046）
    'rubber_coagulum': '胶乳加一点稀硫酸，凝块沉在{settling_tank}底，空手刮出',
    'crushed_rubber_root': '{rubber_root}放进{millstone}或捣矿机碾开',
    'rubber_sheet': '{rubber_coagulum}喂进轴带动的{calender}',
    'rubberised_fabric': '{rubber_sheet}和{cloth}一起过{calender}',
    'vulcanised_rubber': '{rubber_sheet}配橡胶质量 2%～8% 的硫，在火上的{vulcanising_pan}里保温二十秒',
    'reinforced_rubber': '硫化时再配两成的{carbon_black}',
    'ebonite': '硫配到四分之一以上再硫化',
    'carbon_black': '{soot_channel}接气管、下点火，炭攒够了空手刮',
    'polyethylene': '压缩机把乙烯和痕量氧打进火上的{autoclave}，过 1200 atm 落粉，潜行空手取',
    'pvc_resin': '氯乙烯进带水的{autoclave}温热聚合',
    'ptfe_resin': '四氟乙烯进带水的{autoclave}',
    'buna_rubber': '丁二烯丢进装着金属钠的{autoclave}，温热聚合',
    'sbr_rubber': '六份丁二烯配一份苯乙烯，带水的{autoclave}里痕量氧引发共聚',
    'sbr_tread': '{sbr_rubber}配硫和两成{carbon_black}在{vulcanising_pan}里硫化',
    'buna_tread': '{buna_rubber}配硫和两成{carbon_black}在{vulcanising_pan}里硫化',
    'sbr_tyre': '{sbr_green_tyre}进火上的{moulding_press}定型硫化',
    'hdpe': '乙烯和一把铬绿进带水的{autoclave}，压缩机打过 30 atm；别放氧',
    'hdpe_pipe': '{extruder}换上管口模，喂{hdpe}',
    'film': '{extruder}换上吹膜口模，喂{polyethylene}',
    'rubber_hose': '{extruder}换上胶管口模，喂生胶',
    'insulated_cable': '{extruder}换上包线口模，{overhead_wire}和树脂一起进',
    'pvc_pipe': '{extruder}换上管口模，喂{pvc_resin}',
    'ptfe_sheet': '{ptfe_resin}在{resistance_furnace}里烧到 650 K 保温烧结',
    'pneumatic_tyre': '{green_tyre}进火上的{moulding_press}定型硫化',
    # 两种纤维（docs/046）
    'adipic_acid': '环己醇加硝酸在缸里煮热（别过沸），凉了白晶沉底刮出',
    'terephthalic_acid': '二甲苯加硝酸在缸里煮热，白粉沉底刮出',
    'phenylenediamine': '苯在热混酸里再硝化一步，投铁屑加盐酸煮还原，晶体沉底刮出',
    'ppta_resin': '对苯二甲酰氯{crystals}和{phenylenediamine}投进**冷**缸，黄粉沉底刮出',
    'nylon_chips': '{adipic_acid}丢进干的{autoclave}、己二胺蒸气接进气口，架火保温，潜行空手取',
    'nylon_filament': '{extruder}换上纺丝口模、机筒烧过 543 K，喂{nylon_chips}',
    'nylon_yarn': '手持{spindle}，另一只手拿{nylon_filament}冷拉',
    'nylon_cloth': '{hand_loom}上用四绞{nylon_yarn}织',
    'aramid_yarn': '{ppta_resin}进装上纺丝口模的{extruder}，倒进一罐浓硫酸，不用火',
    'aramid_cloth': '{hand_loom}上用四绞{aramid_yarn}织',
    'nylon_tyre': '{nylon_green_tyre}进火上的{moulding_press}定型硫化',
    # 武器与盔甲（docs/047）
    'raw_sword_mold': '拿{mold_blank}对着空中右键刻出来，或拿剑条、铜剑往上压', 'raw_plate_mold': '拿{mold_blank}对着空中右键刻出来，或拿木碗、甲片往上压',
    'copper_sword_head': '铜液或青铜液浇进{sword_mold}', 'copper_plate_head': '铜液或青铜液浇进{plate_mold}',
    'carbide_tip': '{carbide_blank}在通氢的{sintering_bottle}里自己通电烧到 1720 K',
    'ceramic_plate': '{green_ceramic_plate}在{resistance_furnace}里烧到 1750 K 保温',
    'ceramic_bushing': '{raw_ceramic_bushing}在{resistance_furnace}里烧到 1750 K 保温',
    'raw_brick': '拿{tempered_clay}填满{brick_mold}或{large_brick_mold}，对着地上或{drying_rack}右键脱模',
    'pickles': '{brewing_crock}里加水、放蔬菜、撒{salt}，缸口压块实心方块封严发几天',
    'soap': '油脂和{caustic_soda}或{potash}在加热的容器里皂化（加{salt}盐析成硬皂），沉底后空手刮出',
}
NOT_FOR_PLAYERS = {'creative_rock_drill'}  # given only by the creative menu
FLOATS = {'malachite_float', 'cassiterite_float', 'galena_float', 'hematite_float', 'magnetite_float'}
ROCKS = {'shale': '沉积岩地带', 'conglomerate': '沉积岩地带', 'dolomite': '石灰岩地带', 'gabbro': '深成岩地带', 'slate': '变质岩地带', 'schist': '变质岩地带',
         'marble': '变质岩地带', 'quartzite': '变质岩地带', 'limestone': '石灰岩地带', 'serpentinite': '深成岩地带'}

# ---------------------------------------------------------------------------------------------------- deposits

DEPOSITS = {  # names and what to look for: docs/015; numbers come from the data
    'uranium_vein': '沥青铀矿脉', 'sandstone_uranium': '砂岩铀矿', 'copper_vein': '脉状铜矿', 'sandstone_copper': '砂岩铜矿', 'porphyry_copper': '斑岩铜矿', 'greisen_tin': '锡石脉', 'bog_iron': '沼铁矿',
    'sedimentary_hematite': '沉积赤铁矿', 'banded_iron_formation': '条带状铁矿', 'skarn_magnetite': '磁铁矿体', 'siderite_bed': '菱铁矿层',
    'mvt_lead_zinc': '石灰岩铅锌矿', 'hydrothermal_lead_vein': '热液铅脉', 'silver_vein': '银脉', 'quartz_gold_vein': '含金石英脉',
    'cinnabar_veins': '朱砂脉', 'volcanic_sulfur': '火山硫', 'pyrite_nodules': '黄铁矿结核', 'manganese_bed': '软锰矿层', 'chromite_pods': '铬铁矿体',
    'bauxite_cap': '铝土矿', 'kaolin_pit': '高岭土坑', 'graphite_schist': '石墨片岩', 'gypsum_bed': '石膏层', 'phosphorite_bed': '磷灰石层',
    'rock_salt_bed': '岩盐层', 'salt_dome': '盐丘', 'salt_lake': '盐湖', 'natron_lake': '天然碱湖', 'borax_lake': '硼砂湖', 'mirabilite_lake': '芒硝湖',
    'bituminous_coalfield': '烟煤田', 'anthracite_seam': '无烟煤层', 'lignite_seam': '褐煤层', 'peat_bog': '泥炭沼', 'alunite_zone': '明矾石',
    'cryolite_pegmatite': '冰晶石', 'nitre_cave_earth': '溶洞硝土', 'nitre_cliff_earth': '崖下硝土', 'nickel_laterite': '红土镍矿',
    'nickel_sulfide': '硫化镍矿', 'skarn_scheelite': '白钨矿', 'quartz_sand_beach': '石英砂', 'diatomite_bed': '硅藻土',
    'serpentinite_asbestos': '石棉脉', 'oil_field': '油气藏'}
BIOMES = {'#c:is_desert': '沙漠', '#c:is_badlands': '恶地', '#minecraft:is_jungle': '丛林', '#minecraft:is_savanna': '热带草原', '#c:is_swamp': '沼泽',
          '#minecraft:is_beach': '海滩', '#minecraft:is_river': '河流'}
SHAPES = {'vein': '陡脉', 'layer': '平铺的一层', 'lens': '一团', 'pipe': '竖直的筒'}
MINERALS = {'chromite': '铬铁矿', 'cinnabar': '朱砂', 'cassiterite': '锡石', 'gold': '金', 'magnetite': '磁铁矿'}
HOSTS = {'red_sandstone': '红砂岩'}


def span(value) -> str:
    return f'{value[0]}～{value[1]}' if isinstance(value, list) and value[0] != value[1] else str(value[0] if isinstance(value, list) else value)


def rock_name(rock: str) -> str:
    return HOSTS.get(rock) or WORDS.get(f'block.trtr.{rock}') or WORDS.get(f'block.minecraft.{rock}') or rock


def main_ore(value: dict, seen: list) -> str:
    """The ore that tells this deposit from the others: the heaviest one of the richest zone, not iron cap or pyrite."""
    plain = {'trtr:gossan', 'trtr:pyrite_ore', 'trtr:rock_salt', 'trtr:kaolin'}
    ores = [ore for zone in value['zones'] for ore in zone['ores'] if ident(ore['block']) not in plain]
    return ident(max(ores, key=lambda ore: ore.get('weight', 1))['block']) if ores else seen[0]


def deposits() -> list:
    listed = []
    for file in sorted((DATA / 'trtr/deposit').glob('*.json')):
        if file.stem.startswith('spawn_'):
            continue  # the outcrops placed near the spawn are the same ores
        value = json.loads(file.read_text(encoding='utf-8'))
        if file.stem not in DEPOSITS:
            raise SystemExit(f'deposit {file.stem} has no Chinese name in scripts/export_wiki.py')
        shape = value['shape']
        size = shape.get('length') or [2 * n for n in shape['radius']]
        facts = []
        biomes = value.get('biomes')
        if biomes:
            facts.append(['地方', '、'.join(BIOMES[b] for b in ([biomes] if isinstance(biomes, str) else biomes))])
        if value.get('host'):
            facts.append(['围岩', '、'.join(rock_name(rock) for rock in value['host'])])
        if value.get('near'):
            facts.append(['附近', '、'.join(rock_name(rock) for rock in value['near']['rocks'])])
        if shape.get('follow_surface') or value.get('zones_from') == 'surface':
            facts.append(['深度', '露在地面' if shape.get('follow_surface') else f'从地面往下 {shape["depth"]} 格'])
        elif 'top' in value:
            depth = f'地面下 {span(value["top"])} 格'
            if 'depth' in shape:
                depth += f'，往下 {shape["depth"]} 格'
            elif value.get('bodies') and shape['type'] == 'layer':
                depth += f'，{span(value["bodies"]["count"])} 层，每层再深 {value["bodies"]["spread"]} 格'
            if 'deep' in value:
                depth += f'；正下方 {span(value["deep"]["top"])} 格另有更大的'
            facts.append(['深度', depth])
        if value.get('richer_below'):
            facts.append(['品位', '越深越富'])
        facts.append(['形状', f'{SHAPES[shape["type"]]}，{"长" if "length" in shape else "宽"} {span(size)} 格' + (f'，厚 {span(shape["thickness"])} 格' if 'thickness' in shape else '')])
        # one every so many blocks: the frequency is the expected number in 1000 x 1000 blocks
        facts.append(['疏密', f'平均每 {round((1e6 / value["frequency"]) ** 0.5 / 50) * 50} 格见方一处'])
        zones, seen = [], []
        for zone in value['zones']:
            ores = [ident(ore['block']) for ore in zone['ores']]
            seen += ores
            zones.append({'items': ores, 'depth': '' if len(value['zones']) == 1 else f'{zone["from"]}～{zone["to"]} 格' if 'to' in zone else f'{zone["from"]} 格以下'})
        signs = []
        for kind, sign in value.get('indicators', {}).items():
            signs.append({'item': ident(sign['block']), 'near': f'{sign["radius"]} 格以内' if sign['radius'] else '正上方'})
        beside = [ident(extra['block']) for extra in value.get('accessories', [])]
        placer = value.get('placer')
        listed.append({'id': file.stem, 'name': DEPOSITS[file.stem], 'facts': facts, 'zones': zones, 'signs': signs, 'beside': beside,
                       'river': f'下游 {placer["range"]} 格内的河沙能淘出{MINERALS[placer["mineral"]]}' if placer else '',
                       'icon': next((sign['item'] for sign in signs if sign['item'].endswith('_float')), None) or main_ore(value, seen), 'ores': list(dict.fromkeys(seen + beside))})
    return listed


# ---------------------------------------------------------------------------------------------------- sorting for players

GROUPS = ['工具', '武器与盔甲', '机器', '零件', '容器与管道', '矿石与岩石', '材料', '建材', '种植与食物', '聚落', '植物与地貌']
EXACT = {  # what the patterns below would sort wrongly
    '机器': 'ammonia_condenser ventilation_door deacon_reactor regenerator firewood_stack pulley percussion_drill saw trip_hammer water_electrolyser barrel_bellows '
            'event_recorder hand_station signal_lamp wall_button mimic_panel earth_electrode '
            'caged_bird fuse_box gearbox bell_jar quench_oil thermite_pot carburising_box dross_hole slag_notch water_level_gauge',
    '植物与地貌': 'calamine_violet copper_flower ironwort leadwort thrift saltwort salt_spring loose_stone waste_rock_dump rubble soft_rock sulfide_waste',
    '建材': 'gravel_road packed_road rammed_road slag_road slag_paving wooden_track lean_to gob_fill',
    '工具': 'insulation_tester chainsaw saw_blade notebook wheelbarrow grass_satchel back_basket ox_cart steam_locomotive barge',
    '零件': 'gauge pressure_gauge water_gauge safety_valve valve_gear barrel_hoop barrel_stave gear_blank cut_gear',
    '材料': 'mercury_flask brine_pot flask_glass red_mud ink_stick'}
EXACT = {name: group for group, names in EXACT.items() for name in names.split()}
PART = re.compile(r'(_head$|_mold$|mold_blank|gear|shaft$|bearing|bushing|cylinder|frame$|lead_screw|roll$|spoke|paddle|stave|hoop|nail|electrode|anode|governor|feed_pump|insulator|'
                  r'fittings|gauge|liner|catalyst|gauze|_net$|cupel$|millstone_blank|grinding_balls|drive_belt|arrowhead|spearhead|stirring_rod|sample|grate|chain|draw_plate|crucible$)')
SETTLE = re.compile(r'(_flag$|_flag_|_sign$|deed|badge|market_stall|tile_board|route|dock|bollard|coin$|coin_|work_order|charge_sheet|school|infirmary|watchman|watch_drum)')
FOOD = re.compile(r'(meat|stew|porridge|bun|bread|cheese|butter|flour|seeds|rice|millet|barley|bean|flax$|hemp$|beet|sesame|rapeseed|gourd|grain|fertili|manure|'
                  r'superphosphate|ammonium|agricultural|thomas|river_mud|milk|cotton|saltwort|clay_pot|steamer|meat_rack|salt_lick|farm)')
TOOL = re.compile(r'(_axe$|_pickaxe$|_shovel$|_hoe$|_knife$|_saw$|_file$|_sickle$|_hammer$|_spear|_tongs$|_chisel|_plough$|hammer$|chisel|needle|spindle$|sieve|pan$|drill$|'
                  r'punch|flail|thrower|scraper|digging_stick|hook|tongs|wedge|plug_and|plane$|bow|blowpipe|fire_drill|spyglass|magnifier|lodestone|cone|bar_kit|balance|'
                  r'hydrometer$|burette|spectroscope|microscope|thermometer|pyrometer|barometer|dynamometer$|micrometer$|limit_gauge|litmus|touchstone|flame|color_card|colour|notebook|slip|blue_glass|mask|apron|goggles|gloves|flag|blueprint|charge_sheet|deed|lamp$|candle|torch)')
ARMS = re.compile(r'(_sword$|_spear$|_crossbow$|_shield$|_helmet$|^quilted_|^bronze_(cuirass|greaves|boots)$|^mail_|^plate_(cuirass|leggings|boots|vest)$|^aramid_(leggings|boots)$|nylon_vest$)')
MACHINE = re.compile(r'(furnace|kiln|hearth|oven|mill|engine|boiler|turbine|dynamo|motor|wheel|windmill|whim|crank|shaft|gearbox|belt|clutch|flywheel|camshaft|bellows|blower|'
                     r'crusher|jig$|table$|buddle|sluice|separator|flotation|cell$|bath$|pile$|battery|relay|contactor|switch|fuse|meter$|telegraph|wire$|busbar|converter|tower|'
                     r'chamber$|compressor|scrubber|digester|producer|ladle|burner|press$|loom|lathe|planer|grinder|winch|windlass|winder|fan$|conveyor|feeder|liquefier|roaster|'
                     r'well$|pump|anvil|bench$|rack$|retort|pit$|bed$|pen$|heap$|tuyere|tap_hole|bell_jar|charging|slag_stopper|skip_|pig_caster|solenoid|clay_gun|mortar$|quern|sensor|plug$|stock_rod|insulator|electromagnet|lead_pan|cupel)')
VESSEL = re.compile(r'(bucket|jar|vat$|barrel|tank|crock|pipe|valve|trough|flue|chimney|gas_holder|receiver|waterskin|gourd_|flask|bottle|still|pond|evaporating|box$|basket|pot$|channel|wheelbarrow|chute|weir)')
BUILD = re.compile(r'(bricks|concrete|ashlar|tabby|stone_slab|_slab$|stairs|wall$|whitewashed|mortared|formwork|prop|timber|support|girder|arch|rubble|squared_stone|tile|planks|beam$|threshing|bedroll|grass_bed|column)')


def group_of(item: str, info: dict, ores: set) -> str:
    path = item.split(':')[1]
    if path in EXACT:
        return EXACT[path]
    if ARMS.search(path):
        return '武器与盔甲'
    if SETTLE.search(path):
        return '聚落'
    if item in ores or path in ROCKS or path in FLOATS or re.search(r'(_ore$|_seam$|_crust$|_float$|ore_chunk|gossan|bauxite|nitre_earth|crushed_ore|concentrate|kaolin|peat|lignite|anthracite|_rock$|limestone)', path):
        return '矿石与岩石'
    if PART.search(path) and not (info['block_item'] and MACHINE.search(path)):
        return '零件'
    if re.search(r'(ingot|_bar$|plate$|powder|_brick$|^raw_|leather|hide$)', path):
        return '材料'
    if FOOD.search(path):
        return '种植与食物'
    if BUILD.search(path):
        return '建材'
    if TOOL.search(path) and not info['block_item'] or re.search(r'(lamp|torch|candle)', path):
        return '工具'
    if VESSEL.search(path):
        return '容器与管道'
    if MACHINE.search(path) and info['block_item']:
        return '机器'
    return '聚落' if info.get('module') == 'settler' else '机器' if info['block_item'] else '材料'


# ---------------------------------------------------------------------------------------------------- pictures

BLOCK_SCALE = 3


STATS = {'damage': '伤害', 'rate': '每秒几下', 'bolt': '平均伤害', 'span': '上弦几秒', 'reach': '多够几格', 'hardness': '硬度', 'dig': '挖掘速度', 'armour': '护甲',
         'toughness': '韧性', 'slowing': '走路慢', 'absorbs': '另挡近战伤害', 'absorbs_blast': '另挡箭和爆炸', 'life': '耐久'}


def stats(item: str) -> dict | None:
    """The numbers of a tool, a weapon or a piece of armour: one row for each metal it is commonly made of (WikiDump.stats)."""
    rows = WIKI['stats'].get(item)
    if not rows:
        return None
    keys = [key for key in STATS if any(row.get(key) for row in rows)]
    show = lambda key, value: '' if value is None else f'{round(value, 2):g}' + ('%' if key in ('slowing', 'absorbs', 'absorbs_blast') else '') if key != 'life' else str(value)
    note = ''
    if len(rows) > 1:
        note = '冷锻锻满时的数，青铜含锡一成。' if 'copper_' in item else '热处理都做对时的数。'
    return {'note': note, 'columns': [STATS[key] for key in keys], 'rows': [[text(row['name'])] + [show(key, row.get(key)) for key in keys] for row in rows]}


# Pictures for the guides beside those of the items: what an item looks like when it is made of another metal.
LOOKS = ('bronze_sword', 'steel_sword', 'steel_shovel', 'steel_pickaxe')


def item_picture(item: str) -> Image.Image | None:
    """The item as the inventory shows it: flat layers at 16 px, blocks drawn from the front."""
    space, path = item.split(':')
    try:
        model = rm.model(f'{space}:item/{path}')
    except FileNotFoundError:
        return None
    if model.get('elements'):
        gui = model.get('display', {}).get('gui', {})
        turn = gui.get('rotation', [30, 225, 0])
        camera = rm.rotation('x', turn[0]) @ rm.rotation('y', turn[1])
        rm.TINT = [1.0, 1.0, 1.0] if 'milk' in path else None
        picture = rm.draw([(model, 0, 0)], False, camera=camera, scale=rm.SIZE / 16 * gui.get('scale', [0.625])[0],
                          size=rm.SIZE * 4)  # room for models that reach out of the slot: the lamps, the bird cage, the big machines
        box = picture.getbbox()
        if not box:
            return None
        if min(box[:2]) == 0 or max(box[2:]) == picture.width:
            raise SystemExit(f'{item}: the model reaches out of the canvas, its picture would be cut')
        side = max(box[2] - box[0], box[3] - box[1])
        square = Image.new('RGBA', (side, side))
        square.paste(picture.crop(box), ((side - box[2] + box[0]) // 2, (side - box[3] + box[1]) // 2))
        return square if side <= 192 else square.resize((192, 192), Image.LANCZOS)
    layers = [model['textures'][key] for key in sorted(model.get('textures', {})) if key.startswith('layer')]
    if not layers:
        return None
    base = None
    for index, name in enumerate(layers):
        raw = rm.raw('assets/{}/textures/{}.png'.format(*rm.split(rm.resolve(model['textures'], name))))
        if raw is None:
            return None
        import io
        layer = Image.open(io.BytesIO(raw)).convert('RGBA')
        layer = layer.crop((0, 0, layer.width, layer.width))
        tint = TINTS.get(item)
        if tint and isinstance(tint[0], tuple):  # one for each layer: gangue, mineral
            tint = tint[index] if index < len(tint) else None
        elif index:
            tint = None
        if tint:
            r, g, b, a = layer.split()
            layer = Image.merge('RGBA', [band.point(lambda v, k=k: v * k // 255) for band, k in zip((r, g, b), tint)] + [a])
        base = layer if base is None else Image.alpha_composite(base, layer.resize(base.size, Image.NEAREST))
    return soft_outline(base)


OUTLINE, DARK = 40, 72


def soft_outline(picture: Image.Image) -> Image.Image:
    """Sprites are outlined in pure black, darker than the tiles of the dark theme, where it looks like a hole. The darkest
    tones are lifted, black to a dark grey and the rest in step, so that nothing changes places; on white it still reads as black."""
    def lift(pixel):
        r, g, b, a = pixel
        add = max(0, round(OUTLINE * (1 - max(r, g, b) / DARK)))
        return r + add, g + add, b + add + (add > 20) * 4, a
    picture = picture.convert('RGBA')
    picture.putdata([lift(pixel) if pixel[3] else pixel for pixel in picture.get_flattened_data()])
    return picture


TINTS = {  # grey sprites that the game colours by their contents: the usual contents
    'trtr:crystals': (240, 240, 235), 'trtr:metal_button': (205, 200, 195), 'trtr:crushed_ore': ((227, 218, 206), (59, 198, 138)), 'trtr:ore_concentrate': ((206, 174, 161), (59, 198, 138)),
    'trtr:slag': (124, 122, 122), 'trtr:crude_copper': (200, 125, 80), 'trtr:roasted_iron_ore': (150, 70, 55), 'trtr:pig_iron': (120, 120, 125),
    'trtr:glass_batch': (216, 210, 184), 'trtr:liquation_cake': (175, 130, 110), 'trtr:anode_slime': (90, 85, 90), 'trtr:cement_clinker': (125, 120, 112),
    'trtr:platinum_gauze': (210, 208, 200), 'trtr:platinum_net': (210, 208, 200), 'minecraft:potion': (56, 93, 198)}


# ---------------------------------------------------------------------------------------------------- everything together

def rich(words: str) -> list:
    """'拿{quern}磨' -> ['拿', {'item': 'trtr:quern'}, '磨']."""
    out = []
    for piece in re.split(r'(\{\w+\})', words):
        if piece.startswith('{'):
            item = f'trtr:{piece[1:-1]}'
            if item not in WIKI['items']:
                if piece == '{alunite}':
                    item = 'trtr:alunite_ore'
                if item not in ALL_ITEMS:
                    raise SystemExit(f'{piece} in "{words}" is no item')
            out.append({'item': item})
        elif piece:
            out.append(piece)
    return out


def main() -> None:
    recipes, (steps, stations), loot, places = crafting(), processes(), drops(), deposits()
    # the viewers use a product as the icon of some kinds of work: a thing that is made there is no station
    products = defaultdict(set)
    for step in steps:
        products[step['category']] |= {item for slot in step['out'] for item in slot['items']}
    stations = {key: [item for item in value if item not in products[key]] for key, value in stations.items()}
    categories = {key: {'title': WORDS[f'compat.trtr.category.{key}'], 'stations': value} for key, value in stations.items()}
    trades = defaultdict(int)
    for file in (DATA / 'trtr/trader_goods').glob('*.json'):
        for good in json.loads(file.read_text(encoding='utf-8'))['goods']:
            trades[ident(good['item'])] = good.get('since', 0)
    ore_blocks = {ore for place in places for ore in place['ores']}

    steps = [step for step in steps if step['category'] != 'reaction' and (step['in'] or step['out'])]
    for number, step in enumerate(steps):
        step['n'] = number
    pages, homeless = {}, []
    for item, info in DUMP['items'].items():
        path = item.split(':')[1]
        if path in NOT_FOR_PLAYERS:
            continue
        shown_lines = [line for line in WIKI['items'][item]['tooltip'] if not re.match(r'(attribute|item)\.modifier|neoforge\.', line.get('k', ''))
                       and 'attribute.modifier' not in json.dumps(line)]
        tooltip = [line for line in (text(line) for line in shown_lines) if line and not re.search(r'^(在主手时|.*(攻击伤害|攻击速度)$|相对电阻|铂剩余|成色|每百份铅含银|银 0|0\.000|含锌|含锡|空白的)', line.strip())]
        page = {'id': item, 'slug': slug(item), 'name': item_name(item), 'group': group_of(item, info, ore_blocks), 'about': tooltip,
                'recipes': [key for key, recipe in recipes.items() if recipe['out'] == item],
                'made': [step['n'] for step in steps if any(item in slot['items'] for slot in step['out'])],
                'found': [place['id'] for place in places if item in place['ores']],
                'used_recipes': [key for key, recipe in recipes.items() if any(item in cell for row in recipe.get('grid', [recipe.get('cook', [])] and [[recipe.get('cook', [])]]) for cell in row)],
                'used': [step['n'] for step in steps if any(item in slot['items'] for slot in step['in'])],
                'does': [key for key, value in stations.items() if item in value and key != 'reaction'],
                'signs': [place['id'] for place in places if any(sign['item'] == item for sign in place['signs'])]}
        numbers = stats(item)
        if numbers:
            page['stats'] = numbers
        if path in BY_HAND:
            page['hand'] = rich(BY_HAND[path])
        elif path in ROCKS:
            page['hand'] = [ROCKS[path]]
        page['drops'] = sorted({block for kind, block in loot.get(item, set()) if kind == 'block' and block in WIKI['items'] and block != item})
        if trades.get(item) is not None and item in trades:
            page['trade'] = trades[item]
        sources = page['recipes'] or page['made'] or page['found'] or page['signs'] or page.get('hand') or page['drops'] or 'trade' in page or loot.get(item)
        if not sources:
            homeless.append(f'{path} {page["name"]}')
        pages[item] = page
    if homeless:
        raise SystemExit('no source for ' + ', '.join(homeless) + ': add it to BY_HAND, or to NOT_FOR_PLAYERS if it cannot be had')

    reactions = []
    by_reaction = defaultdict(list)
    for step in WIKI['processes']:
        if step.get('category') == 'reaction':
            by_reaction[step['reaction']] = [(cond['cond'], tidy(text(cond))) for cond in step['conditions']]
    names = {}
    for key, equation in WIKI['reactions'].items():
        name = WORDS.get(f'reaction.trtr.{key}')
        lines = [line for cond, line in by_reaction.get(key, []) if cond not in ('reaction_id', 'reaction_equation') and line]
        reactions.append({'id': key, 'name': name or '', 'equation': equation, 'lines': lines})
        names[key] = equation

    # what happens in one place stands together, the places most used first
    place = lambda reaction: reaction['lines'][-1].split('、')[0] if reaction['lines'] else ''
    often = defaultdict(int)
    for reaction in reactions:
        often[place(reaction)] += 1
    reactions.sort(key=lambda reaction: (-often[place(reaction)], place(reaction), reaction['id']))

    shown = set(pages) | {item for recipe in recipes.values() for row in recipe.get('grid', []) for cell in row for item in cell[:24]} \
        | {item for recipe in recipes.values() for item in recipe.get('cook', [])} | {recipe['out'] for recipe in recipes.values()} \
        | {item for step in steps for slot in step['in'] + step['out'] for item in slot['items']} | {ore for place in places for ore in place['ores']} \
        | {sign['item'] for place in places for sign in place['signs']}
    if PICTURES.exists():
        shutil.rmtree(PICTURES)
    PICTURES.mkdir(parents=True)
    items, missing = {}, []
    for look in LOOKS:
        Image.open(REPO / f'src/main/resources/assets/trtr/textures/item/{look}.png').convert('RGBA').save(PICTURES / f'look-{look}.png', optimize=True)
    for item in sorted(shown):
        picture = item_picture(item)
        if picture is None:
            missing.append(item)
            continue
        picture.save(PICTURES / f'{slug(item)}.png', optimize=True)
        items[item] = {'name': item_name(item), 'slug': slug(item), 'page': item in pages, 'px': picture.width}
    if [item for item in missing if item in pages]:
        raise SystemExit(f'no picture for {[item for item in missing if item in pages]}')
    for item in missing:
        items[item] = {'name': item_name(item), 'slug': '', 'page': False, 'px': 0}
    if unknown:
        raise SystemExit(f'no Chinese text for {sorted(unknown)}')
    for recipe in recipes.values():  # what a tag accepts beyond the first two dozen is never shown
        for row in recipe.get('grid', []):
            for cell in row:
                del cell[24:]
    OUT.mkdir(parents=True, exist_ok=True)
    save = lambda name, value: (OUT / f'{name}.json').write_text(json.dumps(value, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    save('items', items)
    save('pages', list(pages.values()))
    save('recipes', recipes)
    save('steps', steps)
    save('categories', categories)
    save('deposits', places)
    save('reactions', reactions)
    save('books', [{'name': text(book['name']), 'deeds': [text(deed) for deed in book['deeds']], 'shelves': book['shelves'],
                    'days': round(book['days'], 1), 'readBy': [text(trade) for trade in book['read_by']]} for book in WIKI['books']])
    count = defaultdict(int)
    for page in pages.values():
        count[page['group']] += 1
    print(f'{len(pages)} item pages, {len(items)} pictures, {len(recipes)} recipes, {len(steps)} process steps, {len(places)} deposits, {len(reactions)} reactions')
    print('  '.join(f'{group} {count[group]}' for group in GROUPS), '| pictures missing (vanilla, name only):', missing)


if __name__ == '__main__' and '--survey' in sys.argv:
    recipes, (steps, stations), loot, code = crafting(), processes(), drops(), created_in_code()
    crafted = {entry['out'] for entry in recipes.values()}
    processed = {item for step in steps for slot in step['out'] for item in slot['items']}
    dug = {ident(ore['block']) for file in (DATA / 'trtr/deposit').glob('*.json') for zone in json.loads(file.read_text(encoding='utf-8'))['zones'] for ore in zone['ores']}
    sold = {ident(good['item']) for file in (DATA / 'trtr/trader_goods').glob('*.json') for good in json.loads(file.read_text(encoding='utf-8'))['goods']}
    left = [item for item in WIKI['items'] if item not in crafted | processed | dug | sold and not loot.get(item)]
    print(len(WIKI['items']), 'items;', len(left), 'without a data source')
    for item in left:
        print(' ', item, item_name(item), '|', ', '.join(sorted(code.get(item, []))[:5]) or 'NOTHING IN CODE')
    print('untranslated', sorted(unknown)[:20])
elif __name__ == '__main__':
    main()

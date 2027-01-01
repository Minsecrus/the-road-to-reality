"""Exhibition world (docs/035): translations of the halls, rigs and commands, and the list of distinct block
appearances the gallery shows.

The appearance list is worked out from the block state files and the registry dump of the last game test run
(run/m0-gametest/trtr-registry-dump.json): run the game tests first when blocks were added. Without a dump the list
already in the resources is kept; blocks missing from it are shown with every property varied on its own.
"""
import json
from pathlib import Path

from trtr_gen import ROOT, lang, write

HALLS = {
    'stone': ('石器与打制', 'Stone age and knapping', '燧石、绳、皮、火种；一切从空手开始', 'Flint, cord, hide, fire: starting from bare hands'),
    'fire': ('火、炭、窑与铜', 'Fire, charcoal, kiln and copper', '柴堆烧炭，陶窑烧范，坩埚炉化铜', 'Charcoal heap, pottery kiln, crucible furnace'),
    'bronze': ('青铜', 'Bronze', '砂锡、砷铜矿、陶罐', 'Placer tin, arsenical copper, the jar'),
    'rockbreak': ('破岩', 'Rock breaking', '火烧法、楔裂、炮眼、支护', 'Fire-setting, wedges, shot holes, timbering'),
    'lime': ('石灰与玻璃', 'Lime and glass', '石灰窑、消化池、玻璃炉、退火炉', 'Lime kiln, slaking pit, glass furnace, annealing oven'),
    'forge': ('锻造', 'Forge', '锻炉、砧、渗碳、淬火', 'Hearth, anvil, carburising, quenching'),
    'bloomery': ('块炼铁', 'Bloomery', '砂浆砌的竖炉、风口、出渣口', 'A mortared shaft, tuyere and tap hole'),
    'leadsilver': ('铅银锌汞', 'Lead, silver, zinc, mercury', '铅锅、灰吹、蒸锌、风化床', 'Lead pan, cupellation, zinc retort, weathering bed'),
    'power': ('机械动力', 'Mechanical power', '水轮、轴、齿轮箱、锤、磨、风车', 'Wheels, shafts, gearbox, hammer, mill, windmill'),
    'dressing': ('选矿', 'Ore dressing', '破碎、跳汰、溜槽、摇床、浮选', 'Crushing, jig, sluice, table, flotation'),
    'mineworks': ('井巷', 'Mine works', '通风、安全灯、提升、轨道', 'Ventilation, safety lamp, hoisting, rails'),
    'fluid': ('流体与容器', 'Fluids and vessels', '管、泵、阀、槽、蒸馏、塔、储气柜', 'Pipes, pump, valves, vats, still, towers, gas holder'),
    'life': ('生活与农业', 'Life and agriculture', '作物、鞣皮、纺织、榨油、面包', 'Crops, tanning, weaving, oil, bread'),
    'geology': ('地质', 'Geology', '岩石、矿石、矿床分带、转石、指示植物', 'Rocks, ores, deposit zones, float, indicator plants'),
    'ironworks': ('铁厂与蒸汽', 'Ironworks and steam', '焦炉、高炉、转炉、锅炉、蒸汽机、轧机、机床', 'Coke ovens, blast furnace, converter, boiler, engines, mill, machine tools'),
    'chemworks': ('化工厂', 'Chemical works', '铅室、接触法、路布兰、索尔维、水泥', 'Lead chamber, contact process, Leblanc, Solvay, cement'),
    'electric': ('电', 'Electricity', '发电机、导线、开关、仪表、灯、电池、电解槽', 'Dynamo, wires, switchgear, meters, lamps, batteries, cells'),
    'synthesis': ('合成、铝与合金钢', 'Synthesis, aluminium, alloy steel', '合成氨、拜耳法、铝热、钢包', 'Ammonia loop, Bayer process, thermite, ladle'),
    'grid': ('交流电网', 'Alternating current', '交流发电机、变压器、高压线、并网', 'Alternators, transformers, high-voltage lines, bringing machines into step'),
    'organic': ('煤焦油', 'Coal tar', '焦油蒸馏、染料、药、电木', 'Tar distillation, dyes, medicine, Bakelite'),
    'petroleum': ('石油与内燃机', 'Petroleum and engines', '钻井、炼油、塑料橡胶、内燃机', 'Drilling, refining, plastics and rubber, engines'),
    'automation': ('自动控制', 'Automation', '调节器、程序卡、仪表线、记录纸', 'Controllers, program cards, instrument wire, charts'),
    'electronics': ('电子', 'Electronics', '电路板、电子管、收音机、晶体管', 'Circuit boards, valves, radio, transistors'),
    'nuclear': ('放射性与核能', 'Radioactivity and nuclear power', '铀矿、计数器、反应堆、废料', 'Uranium ore, counters, reactors, waste'),
    'environment': ('环境', 'Environment', '尾矿池、中和池、废渣利用', 'Tailings pond, neutralisation pond, waste put to use'),
    'settler': ('移民与经济', 'Settlers and economy', '旗、井、货摊、道路、码头、货币', 'Flags, well, stall, roads, dock, coin'),
    'knowledge': ('知识与仪器', 'Knowledge and instruments', '化验台、天平、试纸、温度计、笔记本', 'Assay bench, balance, test papers, thermometer, notebook'),
    'annex': ('新增内容', 'Annex', '尚未归入任何展厅的登记项', 'Registered content that no hall claims yet'),
}

# name -> (zh name, en name, zh hint, en hint). Keep in step with com.trtr.showcase.rigs.
RIGS = {}

MESSAGES = {
    'showcase.trtr.title': ('现实之路 · 展览', 'The Road to Reality · Exhibition'),
    'showcase.trtr.directory': ('沿街向东，按时代排列。讲台上的书可以点击前往各厅。',
                                'Walk east: the halls follow the eras. Click a line of the book on the lectern to go to a hall.'),
    'showcase.trtr.hall.counts': ('方块 %s · 物品 %s · 装置 %s', '%s blocks · %s items · %s rigs'),
    'showcase.trtr.reserved': ('预留地块', 'Reserved plot'),
    'showcase.trtr.appearances': ('共 %s 种样子', '%s appearances'),
    'showcase.trtr.failed': ('（这套装置没能搭起来）', '(this rig could not be assembled)'),
    'showcase.trtr.supplies': ('补给箱', 'Supplies'),
    'commands.trtr.showcase.started': ('开始在 %s 布展……', 'Building the exhibition at %s...'),
    'commands.trtr.showcase.done': ('布展完成：重建 %s 个展厅；方块 %s，状态样品 %s，物品 %s，装置 %s；问题 %s 个',
                                    'Exhibition built: %s hall(s) rebuilt; %s blocks, %s state samples, %s items, %s rigs; %s problem(s)'),
    'commands.trtr.showcase.busy': ('上一次布展还没有结束', 'The previous build is still running'),
    'commands.trtr.showcase.none': ('这个世界里还没有展览，先用 /trtr showcase build', 'This world has no exhibition yet: use /trtr showcase build first'),
    'commands.trtr.showcase.no_hall': ('没有这个展厅', 'No such hall'),
    'commands.trtr.showcase.clock.running': ('昼夜和天气开始走了：按天结算的事（吃饭、工钱、来人、行商、腐坏）和下雨都会发生',
                                             'Day cycle and weather are running: everything counted by the day, and rain, now happens'),
    'commands.trtr.showcase.clock.fixed': ('时间固定在正午，天气固定晴', 'Time fixed at noon, weather fixed fair'),
    'commands.trtr.showcase.claimed': ('已把你加入 %s 个展览聚落的授权名单，可以指派工人了',
                                       'You are now trusted in %s exhibition settlement(s) and can assign workers'),
}


def sentences(text, stop):
    """A sign with one sentence to a line; the stops that end a line are not needed."""
    return '\n'.join(part.strip() for part in text.split(stop) if part.strip())


def main():
    try:
        from showcase_rigs import RIGS as rigs
    except ImportError:
        rigs = RIGS
    translations = dict(MESSAGES)
    for key, (zh, en, zh_hint, en_hint) in HALLS.items():
        translations[f'showcase.trtr.hall.{key}'] = (zh, en)
        translations[f'showcase.trtr.hall.{key}.hint'] = (zh_hint, en_hint)
    for key, (zh, en, zh_hint, en_hint) in rigs.items():
        translations[f'showcase.trtr.rig.{key}'] = (zh, en)
        translations[f'showcase.trtr.rig.{key}.hint'] = (sentences(zh_hint, '。'), sentences(en_hint, '. '))
    # Keep the line endings the translation files already have: this script must not rewrite every line of them.
    files = [ROOT / f'assets/trtr/lang/{locale}.json' for locale in ('zh_cn', 'en_us')]
    crlf = [path.exists() and b'\r\n' in path.read_bytes() for path in files]
    lang(translations)
    for path, keep in zip(files, crlf):
        raw = path.read_bytes().replace(b'\r\n', b'\n')
        path.write_bytes(raw.replace(b'\n', b'\r\n') if keep else raw)

    appearances = block_appearances()
    if appearances:
        write('data/trtr/trtr/showcase/appearances.json', appearances)
        print(f'showcase: {len(appearances)} blocks, {sum(len(v) for v in appearances.values())} appearances')


# ---- distinct appearances of every block, worked out from the block state files.
# Two states look the same when they resolve to the same models with the same rotation; a model with a tinted face
# also looks different per liquid. Needs the registry dump of a game test run (the properties of every block); without
# one the list already in the resources is kept. The client check found the same lists (docs/032) but stops at 16 a block.

def block_appearances():
    import itertools
    dump = ROOT.parents[2] / 'run/m0-gametest/trtr-registry-dump.json'
    if not dump.exists():
        return None
    blocks = json.loads(dump.read_text(encoding='utf-8'))['blocks']
    models = {}

    def model(name):
        if not name.startswith('trtr:'):
            return {}
        if name not in models:
            path = ROOT / f'assets/trtr/models/{name[5:]}.json'
            models[name] = json.loads(path.read_text(encoding='utf-8')) if path.exists() else {}
        return models[name]

    def tinted(name, seen=()):
        data = model(name)
        if not data or name in seen:
            return False
        if 'tintindex' in json.dumps(data):
            return True
        return tinted(data['parent'], seen + (name,)) if data.get('parent') else False

    def applied(value):
        return tuple((one['model'], one.get('x', 0), one.get('y', 0)) for one in (value if isinstance(value, list) else [value]))

    def matches(when, state):
        if when is None:
            return True
        if 'OR' in when:
            return any(matches(one, state) for one in when['OR'])
        if 'AND' in when:
            return all(matches(one, state) for one in when['AND'])
        return all(state.get(key) in str(value).split('|') for key, value in when.items())

    result = {}
    for block_id, block in sorted(blocks.items()):
        path = ROOT / f'assets/trtr/blockstates/{block_id[5:]}.json'
        if not path.exists():
            continue
        definition = json.loads(path.read_text(encoding='utf-8'))
        properties = block['properties']
        names = sorted(properties)
        states = [dict(zip(names, values)) for values in itertools.product(*[properties[name] for name in names])]
        states.sort(key=lambda state: state.get('waterlogged') == 'true')
        seen = {}
        for state in states:
            if 'variants' in definition:
                look = None
                for key, value in definition['variants'].items():
                    wanted = dict(part.split('=') for part in key.split(',') if part)
                    if all(state.get(name) == text for name, text in wanted.items()):
                        look = (applied(value),)
                        break
            else:
                look = tuple(applied(part['apply']) for part in definition['multipart'] if matches(part.get('when'), state))
            used = [one[0] for part in (look or ()) for one in part]
            tint = tuple(state[name] for name in ('liquid', 'liquor') if name in state) if any(tinted(name) for name in used) else ()
            seen.setdefault((look, tint), state)
        result[block_id] = [block_id + ('[' + ','.join(f'{name}={state[name]}' for name in sorted(state)) + ']' if state else '')
                            for state in seen.values()]
    return result


if __name__ == '__main__':
    main()

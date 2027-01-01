"""Matter: metal that changes shape without changing its make-up, what is left of broken things, and sample tags (docs/012, docs/057)."""
from trtr_gen import item, item_model, lang, shapeless, tag, unlock, write

MC = 'minecraft:'


# ---- ingots, blocks and nuggets: vanilla's recipes, but the metal keeps what was in it (crafting.RecastRecipe)
def recast(name, ingredients, output, count=1, group=''):
    value = {'type': 'trtr:recast', 'category': 'misc', 'ingredients': [item(i) for i in ingredients],
             'result': {'id': output, 'count': count}}
    write(f'data/minecraft/recipe/{name}.json', {**value, **({'group': group} if group else {})})


for metal in ('copper', 'iron', 'gold'):
    ingot, block = f'{MC}{metal}_ingot', f'{MC}{metal}_block'
    recast(f'{metal}_block', [ingot] * 9, block)
    recast('copper_ingot' if metal == 'copper' else f'{metal}_ingot_from_{metal}_block', [block], ingot, 9, f'{metal}_ingot')
recast('copper_ingot_from_waxed_copper_block', [MC + 'waxed_copper_block'], MC + 'copper_ingot', 9, 'copper_ingot')
recast('waxed_copper_block_from_honeycomb', [MC + 'copper_block', MC + 'honeycomb'], MC + 'waxed_copper_block', 1, 'waxed_copper_block')
for metal in ('iron', 'gold'):
    recast(f'{metal}_nugget', [f'{MC}{metal}_ingot'], f'{MC}{metal}_nugget', 9)
    recast(f'{metal}_ingot_from_nuggets', [f'#c:nuggets/{metal}'] * 9, f'{MC}{metal}_ingot', 1, f'{metal}_ingot')

# ---- broken flint and broken pots, crushed into raw clay, do what sand does: they neither shrink nor soften
tag('item', 'temper', ['trtr:flint_chips', 'trtr:potsherd', 'trtr:grog'])
shapeless('tempered_clay_from_sherds', [MC + 'clay_ball'] * 3 + ['#trtr:temper'], output='tempered_clay', count=4)
unlock('tempered_clay_from_sherds', 'potsherd')

# ---- a tag on a string
shapeless('sample_tag', [MC + 'paper', MC + 'string'], count=8)
unlock('sample_tag', MC + 'paper')

for name in ('flint_chips', 'sample_tag'):
    item_model(name)

lang({
    'item.trtr.flint_chips': ('燧石碎片', 'Flint Chips'),
    'item.trtr.copper_turnings': ('铜屑', 'Copper Turnings'),
    'item.trtr.sample_tag': ('料签', 'Sample Tag'),
    'tooltip.trtr.flint_chips': ('敲坏的燧石。捣碎了掺进泥里，顶得了砂', 'What is left of a spoilt flint. Crushed into clay it does the work of sand'),
    'tooltip.trtr.sample_tag': ('另一只手拿着料，对着它出来的炉子、矿脉右键：写好系在那一叠上。潜行右键解下来',
                                'With the goods in the other hand, use it on the furnace or rock they came from: written and tied on. Sneak to untie'),
    'message.trtr.sample_tag.written': ('写好了。另一只手拿着料再右键，就系上', 'Written. Use it again with the goods in the other hand to tie it on'),
    'message.trtr.sample_tag.tied': ('系上了。这一叠和没系签的分开放', 'Tied on. This lot no longer mixes with the rest'),
    'message.trtr.sample_tag.removed': ('签解下来了', 'The tag is off'),
    'label.trtr.tag': ('料签：%s', 'Tag: %s'),
    'label.trtr.spot': ('野外', 'In the open'),
    'label.trtr.where': ('%s（%s, %s, %s）', '%s (%s, %s, %s)'),
    'label.trtr.when': ('第 %s 天 %s', 'day %s, %s'),
    'label.trtr.heat': ('第 %s 炉 · %s', 'heat %s · %s'),
    'label.trtr.none': ('样品没系料签，不知道是哪一批', 'The sample bore no tag: nobody can say which lot it was'),
    'label.trtr.assayed': ('化验：%s', 'Assayed %s'),
    'describe.trtr.unidentified': ('还有认不出的东西', 'and something nobody can identify'),
    'message.trtr.rolling_mill.blocked': ('先取走上一批', 'take the last lot away first'),
    'message.trtr.machine_tool.needs_steel': ('这是熟铁，里面一丝一丝的渣，受不住：换熔炼过的钢料', 'This is wrought iron, full of threads of slag: it needs steel that has been molten'),
    'message.trtr.machine_tool.white_iron': ('白口铁，刀啃不动：换灰口铁的铸件', 'White iron, too hard for the cutter: it takes a grey casting'),
})

"""The scribe (docs/048): which enchanted book follows from which deed, the ink, the tags he takes from the store, words.
Texture: paint_scribe_textures.py."""
from trtr_gen import WATER_PAIL, item_model, lang, shapeless, tag, unlock, write

MC = 'minecraft:'

# ---- ink: soot bound with glue boiled out of bone, hide or sinew, pressed into sticks (China, 3rd century at the latest).
item_model('ink_stick')
tag('item', 'scribe/soot', ['trtr:charcoal_powder', 'trtr:carbon_black'])
tag('item', 'scribe/glue', [MC + 'bone', 'trtr:sinew', 'trtr:hide', 'trtr:horn', MC + 'rabbit_hide'])
shapeless('ink_stick', ['#trtr:scribe/soot', '#trtr:scribe/soot', '#trtr:scribe/glue', WATER_PAIL], count=4)
unlock('ink_stick', 'charcoal_powder')
shapeless('writable_book_from_ink_stick', [MC + 'book', 'ink_stick', MC + 'feather'], output=MC + 'writable_book')
shapeless('black_dye_from_ink_stick', ['ink_stick'], output=MC + 'black_dye')

# ---- what the scribe takes from the store; packs add their own paper, ink and leather here
tag('item', 'scribe/sheets', [MC + 'paper'])
tag('item', 'scribe/ink', ['trtr:ink_stick', MC + 'ink_sac'])
tag('item', 'scribe/binding', [MC + 'leather', 'trtr:tanned_leather', 'trtr:tawed_leather'])

# ---- sugar cane for those who live far from the water (paper has no other source)
write('data/trtr/trtr/trader_goods/scribe.json', {'goods': [{'item': MC + 'sugar_cane', 'min_level': 1, 'count': 8, 'freight': 1.5}]})

# ---- what ink is worth: charcoal, a bone and a few minutes (the grid recipe is written with tags, which have no price)
write('data/trtr/trtr/economy/scribe.json', {'routes': [
    {'id': 'ink_stick', 'output': 'trtr:ink_stick', 'count': 4, 'inputs': {'trtr:charcoal_powder': 2, MC + 'bone': 1}, 'hours': 0.1, 'min_level': 0}]})

# ---- the deeds: id -> (Chinese, English, proofs). "What the player has done", in words that say what to do.
DEEDS = {
    'temper': ('把钢淬火再回火', 'quench a piece of steel and temper it', [{'milestone': 'iron/temper_colour'}]),
    'alloy_steel': ('炼出合金钢', 'make alloy steel', [{'item': 'trtr:alloy_steel_ingot'}]),
    'machine_tools': ('用机床加工一件零件', 'cut a part on a machine tool', [{'trade': 'machinist'}]),
    'pneumatic_drill': ('造出风钻', 'build a pneumatic drill', [{'item': 'trtr:pneumatic_drill'}]),
    'assaying': ('化验一份矿', 'assay an ore', [{'trade': 'assayer'}]),
    'ore_dressing': ('选出一份精矿', 'dress ore into concentrate', [{'trade': 'ore_dresser'}, {'milestone': 'copper/crush_and_wash'}]),
    'heat_proof': ('烧出耐火砖，或采到石棉', 'fire a refractory brick, or gather asbestos',
                   [{'milestone': 'iron/refractory'}, {'item': 'trtr:refractory_brick'}, {'item': 'trtr:asbestos_fibre'}, {'item': 'trtr:asbestos_cloth'}]),
    'ventilation': ('造出给矿井通风的通风炉或风机', 'build a ventilation furnace or a mine fan', [{'item': 'trtr:ventilation_furnace'}, {'item': 'trtr:mine_fan'}]),
    # The armour worker's node; until it is there nobody has done this, and Protection stays with the enchanting table.
    'plate': ('锻出一副板甲的胸甲', 'forge a plate cuirass', [{'item': 'trtr:plate_cuirass'}]),
    'repair': ('修好一件用旧的工具', 'repair a worn tool', [{'trade': 'repair'}]),
    'padding': ('擀出毡，或硫化出橡胶', 'make felt, or vulcanise rubber', [{'item': 'trtr:felt'}, {'item': 'trtr:vulcanised_rubber'}]),
    'safety_lamp': ('造出安全灯', 'make a safety lamp', [{'item': 'trtr:safety_lamp'}]),
    'rolling': ('轧出铁板', 'roll iron plate', [{'milestone': 'steam/rolling'}]),
    'hydraulic_lime': ('烧出在水里也能硬的石灰', 'burn a lime that sets under water', [{'item': 'trtr:hydraulic_lime'}]),
    'nails': ('打出铁钉', 'make iron nails', [{'item': 'trtr:iron_nails'}]),
    'waders': ('做出胶靴', 'make rubber boots', [{'item': 'trtr:rubber_boots'}]),
    'liquid_air': ('装到一瓶液态空气', 'fill a flask with liquid air', [{'item': 'trtr:liquid_air_flask'}]),
    'silver': ('灰吹出银', 'part silver from lead', [{'milestone': 'iron/cupellation'}]),
    'arsenic': ('烧含砷的矿，闻到蒜味', 'roast an arsenic ore and smell the garlic', [{'milestone': 'bronze/garlic_smell'}]),
    'river_power': ('让水轮带动机器', 'set a machine turning by water', [{'milestone': 'iron/river_power'}]),
    'black_powder': ('配出黑火药', 'mix black powder', [{'milestone': 'iron/black_powder'}]),
    'tanning': ('鞣出一张革', 'tan a hide', [{'item': 'trtr:tanned_leather'}, {'item': 'trtr:tawed_leather'}]),
    'sickle': ('锻出铁镰', 'forge an iron sickle', [{'item': 'trtr:iron_sickle'}]),
    'split_stone': ('做出劈整块石料的铁楔和羽楔', 'make plugs and feathers for splitting stone whole', [{'item': 'trtr:plug_and_feathers'}]),
    'cannon': ('镗出炮管', 'bore a cannon', [{'item': 'trtr:cannon_barrel'}]),
    'compressed_air': ('造出空压机', 'build an air compressor', [{'item': 'trtr:air_compressor'}]),
    'pitch': ('收到木焦油或煤沥青', 'collect wood tar or coal-tar pitch', [{'item': 'trtr:wood_tar'}, {'item': 'trtr:coal_tar_pitch'}]),
    'barge': ('造出驳船', 'build a barge', [{'item': 'trtr:barge'}]),
    'fish_weir': ('扎出鱼梁', 'build a fish weir', [{'item': 'trtr:fish_weir'}]),
    'wire_rope': ('绞出钢丝绳', 'lay a wire rope', [{'item': 'trtr:wire_rope'}]),
    'case_hardening': ('给铁渗碳', 'carburise iron', [{'milestone': 'iron/carbon_depth'}]),
    'turbine': ('造出水轮机', 'build a water turbine', [{'item': 'trtr:water_turbine'}]),
    'high_voltage': ('把电压升到高压', 'step a voltage up to high tension', [{'milestone': 'electric/high_voltage'}]),
    'camshaft': ('做出凸轮轴', 'make a camshaft', [{'item': 'trtr:camshaft'}]),
    'gearbox': ('做出齿轮箱', 'make a gearbox', [{'item': 'trtr:gearbox'}]),
    'sintering': ('把钨粉烧结成条', 'sinter tungsten powder into a bar', [{'item': 'trtr:sintered_metal_bar'}, {'milestone': 'electric/tungsten_light'}]),
    'lead': ('炼出铅', 'smelt lead', [{'item': 'trtr:lead_ingot'}, {'item': 'trtr:crude_lead'}]),
    'thermite': ('放一罐铝热剂', 'fire a pot of thermite', [{'item': 'trtr:thermite_regulus'}]),
}

# ---- the books: enchantment -> (deeds it takes, trades whose apprentices read it at a school). The first eight lines are the
# user's own list. Left out on purpose: infinity (no craft makes something out of nothing; the table still gives it), soul speed,
# swift sneak and wind burst (vanilla hides them in one place each, not even its table has them), and the two curses.
BOOKS = {
    'sharpness': (['temper'], ['smith']),
    'unbreaking': (['alloy_steel'], ['smith', 'machinist']),
    'efficiency': (['machine_tools', 'pneumatic_drill'], ['miner', 'machinist']),
    'fortune': (['assaying', 'ore_dressing'], ['ore_dresser', 'assayer']),
    'fire_protection': (['heat_proof'], ['potter', 'glassmaker', 'lime_burner', 'smelter']),
    'respiration': (['ventilation'], ['miner']),
    'protection': (['plate'], ['smith']),
    'mending': (['repair'], ['carpenter', 'smith']),
    'silk_touch': (['split_stone'], ['mason']),
    'looting': (['tanning'], ['tanner', 'herder']),
    'blast_protection': (['safety_lamp'], ['miner']),
    'projectile_protection': (['rolling'], ['smith']),
    'feather_falling': (['padding'], ['weaver']),
    'aqua_affinity': (['hydraulic_lime'], ['mason']),
    'depth_strider': (['waders'], []),
    'frost_walker': (['liquid_air'], ['chemist']),
    'thorns': (['nails'], []),
    'smite': (['silver'], ['smelter']),
    'bane_of_arthropods': (['arsenic'], ['farmer']),
    'knockback': (['river_power'], []),
    'sweeping_edge': (['sickle'], ['farmer']),
    'fire_aspect': (['black_powder'], []),
    'power': (['cannon'], []),
    'punch': (['compressed_air'], []),
    'flame': (['pitch'], ['charcoal_burner']),
    'luck_of_the_sea': (['barge'], ['boatman']),
    'lure': (['fish_weir'], []),
    'loyalty': (['wire_rope'], []),
    'impaling': (['case_hardening'], ['smith']),
    'riptide': (['turbine'], []),
    'channeling': (['high_voltage'], ['electrician']),
    'multishot': (['camshaft'], []),
    'quick_charge': (['gearbox'], []),
    'piercing': (['sintering'], []),
    'density': (['lead'], ['smelter']),
    'breach': (['thermite'], []),
}
assert all(deed in DEEDS for needs, _ in BOOKS.values() for deed in needs) and set(DEEDS) == {deed for needs, _ in BOOKS.values() for deed in needs}
write('data/trtr/trtr/scribe/vanilla.json', {
    'deeds': {name: {'text': f'deed.trtr.{name}', 'any': proofs} for name, (_, _, proofs) in DEEDS.items()},
    'books': {MC + name: {'needs': needs, 'read_by': readers} for name, (needs, readers) in BOOKS.items()}})

lang({f'deed.trtr.{name}': (zh, en) for name, (zh, en, _) in DEEDS.items()})
lang({
    'profession.trtr.scribe': ('抄书人', 'Scribe'),
    'item.trtr.ink_stick': ('墨锭', 'Ink Stick'),
    'tooltip.trtr.ink_stick': ('烟炱和骨胶捏成的，抄书人蘸着写', 'Soot and bone glue pressed hard; the scribe writes with it'),
    'tag.item.trtr.scribe.sheets': ('抄书用的纸', "Scribe's Sheets"),
    'tag.item.trtr.scribe.ink': ('墨', 'Ink'),
    'tag.item.trtr.scribe.binding': ('做封面的皮革', 'Leather for Binding'),
    'tag.item.trtr.scribe.soot': ('烟炱', 'Soot'),
    'tag.item.trtr.scribe.glue': ('熬得出胶的', 'Boils Down to Glue'),
    'message.trtr.scribe_no_shelves': ('讲台四周 %s 格以内没有书架，抄书人无从抄起', 'No bookshelf within %s blocks of the lectern: a scribe has nothing to work from'),
    'message.trtr.scribe_taken': ('这张讲台已经有抄书人了，再放一张', 'This lectern has its scribe already: set down another'),
    'message.trtr.scribe_shelves_gone': ('%s 停了笔：讲台四周的书架没了', '%s has stopped writing: the bookshelves round the lectern are gone'),
    'message.trtr.scribe_short': ('%s 停了笔：仓库里的纸、墨或皮革不够。空手右键讲台看差多少',
                                  '%s has stopped writing: the store is short of paper, ink or leather. Use the lectern with an empty hand to see how much'),
    'message.trtr.scribe_done': ('%s 抄好了你订的《%s》，放进了仓库', '%s has finished the book you ordered, %s, and put it in the store'),
    'message.trtr.scribe_learnt': ('记在笔记本里了。抄书人现在写得出：%s', 'Written down in your notebook. A scribe can now copy: %s'),
    'screen.trtr.scribe': ('抄书', 'Books to Copy'),
    'screen.trtr.scribe.shelves': ('书架 %s（%s 架到顶）', '%s shelves (%s is full)'),
    'screen.trtr.scribe.need_shelves': ('要 %s 架书，现有 %s', 'Takes %s shelves; there are %s'),
    'screen.trtr.scribe.cost': ('用料：纸 %s、墨 %s、皮革 %s', 'Uses paper %s, ink %s, leather %s'),
    'screen.trtr.scribe.stock': ('仓库里有：纸 %s、墨 %s、皮革 %s', 'Stored: paper %s, ink %s, leather %s'),
    'screen.trtr.scribe.days': ('大约 %s 天', 'About %s days'),
    'screen.trtr.scribe.read_by': ('学堂里照着学得快：%s', 'School: %s'),
    'screen.trtr.scribe.missing': ('还没做成过：%s', 'Not done yet: %s'),
    'screen.trtr.scribe.and': ('；', '; '),
    'screen.trtr.scribe.order': ('订一本', 'Order a Copy'),
    'screen.trtr.scribe.cancel': ('点一下撤掉这一本', 'Click to take this off the list'),
    'screen.trtr.scribe.writing': ('%s 正在抄《%s》，还要约 %s 天', '%s is copying %s, about %s days to go'),
    'screen.trtr.scribe.idle': ('%s 手上没有书在抄', '%s has no book in hand'),
    'screen.trtr.scribe.nobody': ('还没有抄书人：拿工牌右键一位居民，再右键讲台', 'No scribe here: use a work tag on a settler, then on the lectern'),
    'screen.trtr.scribe.no_orders': ('没有订单，他自己挑仓库里没有的抄', 'Nothing ordered: he copies what the store lacks'),
    'screen.trtr.notebook.chapter.crafts': ('手艺', 'Crafts'),
    'screen.trtr.notebook.craft': ('抄书人用得上：%s', 'A scribe can use it for: %s'),
    'compat.trtr.category.scribe': ('抄书', 'Copying Books'),
    'compat.trtr.cond.scribe_level': ('一级的用料；每高一级，纸和墨各加一份', 'For level I; every level more takes as much paper and ink again'),
    'compat.trtr.cond.scribe_shelves': ('讲台四周 %s 格以内的书架越多，级数越高、写得越快，%s 架到顶', 'The more shelves within %s blocks of the lectern, the higher the level and the faster the work; %s is full'),
    'compat.trtr.cond.scribe_deed': ('聚落的主人做成过相应的事才写得出，空手右键讲台看', 'The owner must have done the deed behind it: use the lectern with an empty hand'),
})

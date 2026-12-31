"""The coal-tar chapter (com.trtr.organic): docs/038. Column, retort, press, tarmac, dyes, bakelite."""
from model_kit.fire import Model, Solid, facing_states, masonry, plain_states
from trtr_gen import (block_item_model, drops_self, ident, item_model, lang, shaped, shapeless, tag, unlock, write)


# ---- fractionating column: one cast-iron section of a bubble-cap column, stacked on the still.
# Ribbed shell between two flanges, a bolt ring at each, the sight glass looking out of the shell.
# The outline is com.trtr.organic.FractionatingColumnBlock.SHAPE.

def fractionating_column():
    model = Model('fire/cast_iron_ribbed')
    model.box(2.5, 0, 2.5, 13.5, 1, 13.5, 'fire/cast_iron')
    model.box(2.5, 15, 2.5, 13.5, 16, 13.5, 'fire/cast_iron')
    model.cyl('y', 8, 8, 4.5, 1, 15, 'fire/cast_iron_ribbed', ends='')
    for y in (1, 14.2):  # bolt rings against the flanges
        model.cyl('y', 8, 8, 4.8, y, y + 0.8, 'fire/steel', ends='')
    model.box(6.5, 6.5, 2.9, 9.5, 9.5, 3.5, 'trim:brass', n='fit:sight_glass')
    return model


fractionating_column().write('fractionating_column')
plain_states('fractionating_column', {'': 'fractionating_column'})
block_item_model('fractionating_column')
tag('block', 'mineable/pickaxe', ['trtr:fractionating_column'], 'minecraft')
drops_self('fractionating_column')
shaped('fractionating_column', ['P', 'G', 'P'], {'P': 'iron_plate', 'G': 'gas_pipe'})
unlock('fractionating_column', 'gas_pipe')

# ---- wood retort: a cast-iron drum bedded in sooted brick, the fire hole under it, the charging door on the
# front cap, the vapour neck on top going to the condenser beside. Outline: OrganicModule.RETORT_SHAPE.

def wood_retort(running):
    looks = masonry('fire/soot_brick', 'fire/soot_brick', 'fire/soot_brick',
                    'fire/firebrick_hot' if running else 'fire/firebrick_soot', floor='fire/embers' if running else None)
    looks['dark'], looks['flames'] = {'in': 'trim:black'}, {'in': 'fire/flames', 'glow': True}
    setting = Solid(**looks).fill(0, 0, 1, 16, 9, 15, 'wall')
    setting.carve(5, 0, 2, 11, 3, 7).line(5, 0, 2, 11, 3, 7, 'lining').fill(5, 0, 7, 11, 3, 8, 'flames' if running else 'dark')
    model = Model('fire/soot_brick').add(setting)
    model.cyl('z', 8, 11.5, 3.5, 2, 14, 'fire/cast_iron', ends='')
    model.cyl('z', 8, 11.5, 2.75, 1.25, 2, 'fire/cast_iron', cap='fit:hinge', fit=True)  # the charging door
    model.cyl('z', 8, 11.5, 2.75, 14, 14.75, 'fire/cast_iron')
    for z in (4, 11):  # straps that hold the drum down
        model.cyl('z', 8, 11.5, 3.85, z, z + 1, 'fire/wrought_iron')
    model.cyl('y', 8, 12, 1.25, 14.5, 16, 'fire/copper')  # vapour neck to the condenser
    return model


for running in (False, True):
    wood_retort(running).write('wood_retort' + '_running' * running)
facing_states('wood_retort', {'running=false': 'wood_retort', 'running=true': 'wood_retort_running'})
block_item_model('wood_retort')
tag('block', 'mineable/pickaxe', ['trtr:wood_retort'], 'minecraft')
drops_self('wood_retort')
shaped('wood_retort', ['PPP', 'RPR', 'RRR'], {'P': 'iron_plate', 'R': 'refractory_brick'})
unlock('wood_retort', 'refractory_brick')

# ---- moulding press: lower platen on a cast base, four columns, the moving platen (down while it presses,
# a ghostless two-state machine), screw and handwheel above the crown. Outline: OrganicModule.PRESS_SHAPE.

def moulding_press(running):
    model = Model('fire/cast_iron')
    model.box(1, 0, 1, 15, 3, 15, 'fire/cast_iron')
    for x in (3, 13):
        for z in (3, 13):
            model.cyl('y', x, z, 1, 3, 12.5, 'fire/steel')
    platen = 4.5 if running else 8.5  # down on the charge while it cures
    model.box(2.5, platen, 2.5, 13.5, platen + 2.5, 13.5, 'fire/cast_iron')
    model.box(2, 12.5, 2, 14, 14.5, 14, 'fire/cast_iron')  # crown
    model.cyl('y', 8, 8, 1.1, platen + 2.5, 12.5, 'fire/screw_thread', ends='')
    model.cyl('y', 8, 8, 2.4, 14.5, 15.5, 'fire/steel', cap='fit:handwheel', fit=True)
    model.box(14, 3, 6.5, 16, 4.5, 9.5, 'trim:brass', e='fit:gauge')  # the steam jacket's gauge
    return model


for running in (False, True):
    moulding_press(running).write('moulding_press' + '_running' * running)
facing_states('moulding_press', {'running=false': 'moulding_press', 'running=true': 'moulding_press_running'})
block_item_model('moulding_press')
tag('block', 'mineable/pickaxe', ['trtr:moulding_press'], 'minecraft')
drops_self('moulding_press')
shaped('moulding_press', ['PBP', 'PIP', 'PPP'], {'P': 'iron_plate', 'B': 'bearing', 'I': 'minecraft:iron_ingot'})
unlock('moulding_press', 'bearing')

# ---- tarmac: pitch binds crushed stone into a road settlers walk fast on (tag settler/road/paved).
write('assets/trtr/models/block/tarmac.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/tarmac'}})
write('assets/trtr/blockstates/tarmac.json', {'variants': {'': {'model': 'trtr:block/tarmac'}}})
block_item_model('tarmac')
tag('block', 'mineable/pickaxe', ['trtr:tarmac'], 'minecraft')
tag('block', 'settler/road/paved', ['trtr:tarmac'])
drops_self('tarmac')
shapeless('tarmac', ['coal_tar_pitch'] + ['minecraft:gravel'] * 8, count=8)
unlock('tarmac', 'coal_tar_pitch')

# ---- items
for name in ['naphthalene', 'carbolic_acid', 'mauveine', 'alizarin', 'salicylic_acid', 'bakelite_resin', 'bakelite',
             'mauve_cloth', 'turkey_red_cloth']:
    item_model(name)

# the dyes at work: a packet dyes wool outright, alizarin needs its mordant; cloth the same way
shapeless('purple_wool_from_mauveine', ['mauveine'] + ['minecraft:white_wool'] * 8, 'minecraft:purple_wool', 8)
unlock('purple_wool_from_mauveine', 'mauveine')
shapeless('red_wool_from_alizarin', ['alizarin', 'alum'] + ['minecraft:white_wool'] * 7, 'minecraft:red_wool', 7)
unlock('red_wool_from_alizarin', 'alizarin')
shapeless('mauve_cloth', ['mauveine', 'cloth'])
unlock('mauve_cloth', 'mauveine')
shapeless('turkey_red_cloth', ['alizarin', 'alum', 'cloth'])
unlock('turkey_red_cloth', 'alizarin')

# bakelite stands wherever porcelain stands (the conductor recipe and the electric bench take the tag)
tag('item', 'insulators', ['trtr:porcelain_insulator', 'trtr:bakelite'])
# salicylic acid is medicine the settlers buy
tag('item', 'settler/market/medicine', ['trtr:salicylic_acid'])

# ---- economy: seeds per mol for the new substances; items with compositions are priced by contents.
write('data/trtr/trtr/economy/organic.json', {'values': {
    '~benzene': {'7': 1.5}, '~toluene': {'7': 1.2}, '~phenol': {'7': 3.0}, '~naphthalene': {'7': 1.0},
    '~creosote_oil': {'7': 0.8}, '~anthracene': {'7': 4.0}, '~methanol': {'6': 1.0}, '~formaldehyde': {'7': 1.5},
    '~nitrobenzene': {'7': 2.0}, '~aniline': {'7': 4.0}, '~mauveine': {'7': 40.0}, '~alizarin': {'7': 25.0},
    '~anthraquinone': {'7': 6.0}, '~phthalic_anhydride': {'7': 3.0}, '~sodium_phenolate': {'7': 2.0},
    '~sodium_salicylate': {'7': 8.0}, '~salicylic_acid': {'7': 20.0}, '~phenolic_resin': {'7': 5.0},
    'trtr:mauve_cloth': {'7': 30.0}, 'trtr:turkey_red_cloth': {'7': 30.0}, 'trtr:bakelite': {'7': 12.0},
    'trtr:tarmac': {'7': 0.5},
}})
# the dyed cloth and the medicine travel well
write('data/trtr/trtr/trader_goods/organic.json', {'goods': [
    {'item': 'trtr:mauve_cloth', 'min_level': 7, 'count': 4, 'freight': 0.5},
    {'item': 'trtr:turkey_red_cloth', 'min_level': 7, 'count': 4, 'freight': 0.5},
    {'item': 'trtr:salicylic_acid', 'min_level': 7, 'count': 8, 'freight': 0.2},
]})

# ---- the notebook's organic page (advancement tree; triggers are inventory items, bakelite fires from the press)
ORGANIC_NODES = [
    ('naphthalene', 'naphthalene', '雪白的鳞片', 'White Flakes', '中油冷下来，萘自己析出来。', 'Cool the middle oil and the naphthalene comes out by itself.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:naphthalene'}]}}),
    ('carbolic', 'carbolic_acid', '石炭酸', 'Carbolic Acid', '碱液洗出来，二氧化碳顶出来。', 'Washed out with caustic, sprung with carbon dioxide.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:carbolic_acid'}]}}),
    ('mauve', 'mauveine', '苯胺紫', 'Mauve', '1856 年，染坊从煤焦油开始。', 'In 1856 the dye-house began at the coal-tar barrel.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:mauveine'}]}}),
    ('alizarin', 'alizarin', '茜素', 'Alizarin', '茜草的红，从蒽合成出来，比种茜草便宜。', 'The madder red, made from anthracene cheaper than any field of madder.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:alizarin'}]}}),
    ('salicylic', 'salicylic_acid', '水杨酸', 'Salicylic Acid', '柳树皮里的药，如今从酚来。', 'The willow-bark medicine, now made from phenol.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:salicylic_acid'}]}}),
    ('bakelite', 'bakelite', '不再熔化', 'It Will Not Melt Again', '热压固化：和沥青、虫胶的根本区别。', 'Cured under heat and pressure: the whole difference from pitch and shellac.', None),
]


def organic_page():
    translations = {
        'advancement.trtr.organic.root': ('煤焦油', 'Coal Tar'),
        'advancement.trtr.organic.root.desc': ('焦炉的废料里有一门工业。', 'There is an industry in the oven\'s waste.'),
    }
    write('data/trtr/advancement/trtr/organic/root.json', {
        'display': {'icon': {'id': ident('coal_tar_pitch')},
                    'title': {'translate': 'advancement.trtr.organic.root'},
                    'description': {'translate': 'advancement.trtr.organic.root.desc'},
                    'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False,
                    'background': 'minecraft:textures/block/blackstone.png'},
        'criteria': {'pitch': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': ident('coal_tar_pitch')}]}}},
        'requirements': [['pitch']]})
    previous = 'root'
    for name, icon, zh, en, zh_desc, en_desc, criteria in ORGANIC_NODES:
        translations[f'advancement.trtr.organic.{name}'] = (zh, en)
        translations[f'advancement.trtr.organic.{name}.desc'] = (zh_desc, en_desc)
        if criteria is None:
            criteria = {'trigger': 'trtr:milestone', 'conditions': {'id': f'organic/{name}'}}
        write(f'data/trtr/advancement/trtr/organic/{name}.json', {
            'parent': f'trtr:trtr/organic/{previous}',
            'display': {'icon': {'id': ident(icon)},
                        'title': {'translate': f'advancement.trtr.organic.{name}'},
                        'description': {'translate': f'advancement.trtr.organic.{name}.desc'},
                        'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False},
            'criteria': {'done': criteria}, 'requirements': [['done']]})
        previous = name
    lang(translations)


organic_page()

# ---- translations
lang({
    'substance.trtr.benzene': ('苯', 'Benzene'),
    'substance.trtr.toluene': ('甲苯', 'Toluene'),
    'substance.trtr.phenol': ('酚', 'Phenol'),
    'substance.trtr.naphthalene': ('萘', 'Naphthalene'),
    'substance.trtr.creosote_oil': ('杂酚油', 'Creosote Oil'),
    'substance.trtr.anthracene': ('蒽', 'Anthracene'),
    'substance.trtr.coal_tar': ('煤沥青', 'Coal-Tar Pitch'),
    'substance.trtr.methanol': ('甲醇', 'Methanol'),
    'substance.trtr.formaldehyde': ('甲醛', 'Formaldehyde'),
    'substance.trtr.phenolic_resin': ('酚醛树脂', 'Phenolic Resin'),
    'substance.trtr.nitrobenzene': ('硝基苯', 'Nitrobenzene'),
    'substance.trtr.aniline': ('苯胺', 'Aniline'),
    'substance.trtr.mauveine': ('苯胺紫', 'Mauveine'),
    'substance.trtr.anthraquinone': ('蒽醌', 'Anthraquinone'),
    'substance.trtr.alizarin': ('茜素', 'Alizarin'),
    'substance.trtr.phthalic_anhydride': ('苯酐', 'Phthalic Anhydride'),
    'substance.trtr.sodium_phenolate': ('酚钠', 'Sodium Phenolate'),
    'substance.trtr.sodium_salicylate': ('水杨酸钠', 'Sodium Salicylate'),
    'substance.trtr.salicylic_acid': ('水杨酸', 'Salicylic Acid'),
    'substance.trtr.chromium_sulfate': ('硫酸铬', 'Chromium Sulfate'),

    'reaction.trtr.benzene_nitration': ('混酸把苯硝化成硝基苯', 'Mixed acid nitrates benzene to nitrobenzene'),
    'reaction.trtr.bechamp_reduction': ('铁屑和盐酸把硝基苯还原成苯胺', 'Iron filings and a little acid reduce nitrobenzene to aniline'),
    'reaction.trtr.mauveine_oxidation': ('铬酸盐冷着氧化苯胺，沉出苯胺紫', 'Chromate oxidises cold aniline and the mauve comes down'),
    'reaction.trtr.phenol_caustic': ('碱液把酚从油里洗成酚钠', 'Caustic washes the phenol out of the oil as phenolate'),
    'reaction.trtr.phenolate_springing': ('二氧化碳把酚从酚钠里顶出来', 'Carbon dioxide springs the phenol from its salt'),
    'reaction.trtr.kolbe_schmitt': ('干酚钠吃下二氧化碳成水杨酸钠', 'Dry phenolate takes up carbon dioxide to sodium salicylate'),
    'reaction.trtr.salicylate_acidification': ('硫酸游离出水杨酸', 'Sulfuric acid frees the salicylic acid'),
    'reaction.trtr.bakelite_condensation': ('酚和甲醛缩合成酚醛树脂', 'Phenol and formaldehyde condense to resin'),
    'reaction.trtr.methanol_oxidation': ('甲醇蒸气带空气过银网成甲醛', 'Methanol vapour over the silver gauze makes formaldehyde'),
    'reaction.trtr.anthraquinone_oxidation': ('铬酸盐把蒽氧化成蒽醌', 'Chromate oxidises anthracene to anthraquinone'),
    'reaction.trtr.alizarin_fusion': ('蒽醌在烧碱里熔融氧化成茜素', 'Anthraquinone fuses in caustic to alizarin'),
    'reaction.trtr.phthalic_oxidation': ('萘带空气过五氧化二钒成苯酐', 'Naphthalene over vanadia burns part-way to phthalic anhydride'),
    'reaction.trtr.anthraquinone_from_phthalic': ('苯酐与苯缩合成蒽醌', 'Phthalic anhydride and benzene close the ring to anthraquinone'),

    'item.trtr.naphthalene': ('萘饼', 'Naphthalene'),
    'tooltip.trtr.naphthalene': ('中油冷却析出的白鳞片；带空气过五氧化二钒成苯酐', 'White flakes that crystallise from the cooling middle oil; over vanadia with air they burn to phthalic anhydride'),
    'item.trtr.carbolic_acid': ('石炭酸', 'Carbolic Acid'),
    'tooltip.trtr.carbolic_acid': ('酚的针晶。碱液从中油里洗出，二氧化碳顶出来；电木和水杨酸从它开始', 'Needle crystals of phenol, washed from the middle oil with caustic and sprung with carbon dioxide; bakelite and salicylic acid both begin here'),
    'item.trtr.mauveine': ('苯胺紫', 'Mauveine'),
    'tooltip.trtr.mauveine': ('第一种合成染料（1856）：一包直接染紫八块羊毛或一匹布', 'The first synthetic dye (1856): one packet dyes eight wool, or a bolt of cloth, purple outright'),
    'item.trtr.alizarin': ('茜素', 'Alizarin'),
    'tooltip.trtr.alizarin': ('合成的茜草红（1869）：要明矾媒染才咬得住毛和布', 'Synthetic madder red (1869): it only bites wool and cloth over an alum mordant'),
    'item.trtr.salicylic_acid': ('水杨酸', 'Salicylic Acid'),
    'tooltip.trtr.salicylic_acid': ('退热镇痛。居民会在集市上买它（医务室的药）', 'Against fever and aches. Settlers buy it at the market stall as medicine'),
    'item.trtr.bakelite_resin': ('酚醛树脂', 'Bakelite Resin'),
    'tooltip.trtr.bakelite_resin': ('酚和甲醛缩出的琥珀色团；还会熔，装进热压模才成器', 'The amber lump phenol and formaldehyde condense to; it still melts, until the hot press has had it'),
    'item.trtr.bakelite': ('电木板', 'Bakelite'),
    'tooltip.trtr.bakelite': ('热压固化，不再熔化；瓷瓶顶用的地方它都顶用（绝缘件）', 'Cured hot under pressure, it will not melt again; serves wherever a porcelain insulator serves'),
    'item.trtr.mauve_cloth': ('紫布', 'Mauve Cloth'),
    'tooltip.trtr.mauve_cloth': ('苯胺紫染的布，行商出好价', 'Cloth dyed with mauveine; traders pay well for it'),
    'item.trtr.turkey_red_cloth': ('土耳其红布', 'Turkey Red Cloth'),
    'tooltip.trtr.turkey_red_cloth': ('茜素加明矾媒染的红布，行商出好价', 'Cloth dyed turkey red with alizarin over alum; traders pay well for it'),

    'block.trtr.fractionating_column': ('精馏柱', 'Fractionating Column'),
    'tooltip.trtr.fractionating_column': ('砌在甑的正上方，一节摞一节；柱越高馏分越纯、出得越慢。冷凝器架在柱顶那节的旁边',
                                          'Stack it straight above a still; the taller the column the cleaner the cut and the slower it comes. Set the condenser beside the top section'),
    'block.trtr.wood_retort': ('木干馏釜', 'Wood Retort'),
    'tooltip.trtr.wood_retort': ('装原木，下面生火（600 K 起）；木醋液凝进旁边冷凝器下的容器，木炭和木焦油留在釜里',
                                 'Charge it with logs and fire it from below (600 K and up); the liquor condenses into the vessel under the condenser beside, charcoal and wood tar stay in the retort'),
    'message.trtr.wood_retort.status': ('原木 %s/%s · 木炭 %s · 木焦油 %s · 还要 %s 秒', 'Logs %s/%s · charcoal %s · wood tar %s · %s s to go'),
    'block.trtr.moulding_press': ('热压模', 'Moulding Press'),
    'tooltip.trtr.moulding_press': ('装酚醛树脂，下面生火；蒸汽夹层把平台压在 460 K。到 410 K 树脂固化成电木板，从此不熔',
                                    'Charge it with resin and fire it from below; the steam jacket holds the platen at 460 K. From 410 K the resin cures to bakelite, and bakelite does not melt'),
    'message.trtr.moulding_press.status': ('%s K · 树脂 %s · 电木板 %s · %s', '%s K · resin %s · sheets %s · %s'),
    'message.trtr.moulding_press.empty': ('料不够', 'short of resin'),
    'message.trtr.moulding_press.cold': ('平台还不热', 'the platen is cold'),
    'message.trtr.moulding_press.pressing': ('在压', 'pressing'),
    'block.trtr.tarmac': ('沥青路面', 'Tarmac'),
    'tooltip.trtr.tarmac': ('煤沥青拌碎石（1902）：居民认的硬化路，雨天也不烂', 'Pitch-bound crushed stone (1902): a paved road to the settlers, and it does not rot in the rain'),

    'message.trtr.gas_benzene': ('一股甜味，头开始晕：屋里是苯气', 'A sweet smell and the head swims: benzene in the air'),
})

print('Organic chemistry generated.')

"""The medicine chapter (com.trtr.pharma): docs/050. Fermenter, aspirin, sulfanilamide, penicillin."""
from model_kit.fire import Model, facing_states
from trtr_gen import (STAINLESS_STEEL, block_item_model, drops_self, ident, item_model, lang, shaped, tag, unlock, write)


# ---- fermenter: a stainless tank on a plate base, two copper jacket hoops round its waist, the agitator drive
# on the crown, the cotton air filter beside it, the sight glass looking into the broth. Outline: FermenterBlock.SHAPE.

def fermenter(running):
    model = Model('fire/steel')
    model.cyl('y', 8, 8, 5, 0, 1, 'fire/steel_plate')
    model.cyl('y', 8, 8, 6, 1, 13, 'fire/steel', ends='')
    for y in (3, 9):  # the cooling jacket: cold water (or brine) round the waist
        model.cyl('y', 8, 8, 6.4, y, y + 1, 'fire/copper', ends='')
    model.cyl('y', 8, 8, 5, 13, 15, 'fire/steel_bright')
    # the agitator: a blurred disc while it stirs
    model.cyl('y', 8, 8, 1.5, 15, 16, 'look/spin/fire/steel_disc' if running else 'fire/steel_disc',
              cap='fit:handwheel', fit=True)
    model.box(10, 13.5, 6.5, 13, 15.5, 9.5, 'trim:leather', n='fit:grate')  # the cotton air filter
    model.box(6.5, 5, 1.7, 9.5, 9, 2.3, 'trim:brass', n='fit:water' if running else 'fit:sight_glass')
    return model


for running in (False, True):
    fermenter(running).write('fermenter' + '_running' * running)
facing_states('fermenter', {'running=false': 'fermenter', 'running=true': 'fermenter_running'})
block_item_model('fermenter')
tag('block', 'mineable/pickaxe', ['trtr:fermenter'], 'minecraft')
drops_self('fermenter')
# Stainless for the shell (nothing else keeps a batch clean), a bearing for the agitator, a pipe for the air line.
shaped('fermenter', ['SBS', 'SPS', 'SSS'], {'S': STAINLESS_STEEL, 'B': 'bearing', 'P': 'gas_pipe'})
unlock('fermenter', 'bearing')

# ---- items
for name in ['acetanilide', 'aspirin', 'sulfanilamide', 'penicillin', 'mould_culture']:
    item_model(name)

# ---- tags
# The broth's carbon: flour for now. Another module with a starchy or sugary feed appends itself here.
tag('item', 'fermenter_feed', ['trtr:flour'])
# Cold for the fermenter. Refrigeration (ammonia compression, cold stores) is another worker's chapter; an ice
# house does the job on its own, and their cold store joins the tag when it lands (docs/050).
tag('block', 'machines/cold_store', ['minecraft:ice', 'minecraft:packed_ice', 'minecraft:blue_ice'])  # the cold module adds its coil
# The fermenter takes water from a pipe and gives the finished broth back to one.
tag('block', 'liquid_ports', ['trtr:fermenter'])
# Medicine the settlers buy at the stall; the infirmary itself takes sulfanilamide and penicillin out of the store.
tag('item', 'settler/market/medicine', ['trtr:aspirin', 'trtr:sulfanilamide', 'trtr:penicillin'])

# ---- economy: seeds per mol; items with compositions are priced by contents.
write('data/trtr/trtr/economy/pharma.json', {'values': {
    '~acetic_acid': {'7': 0.5}, '~ketene': {'7': 2.0}, '~acetic_anhydride': {'7': 2.5},
    '~starch': {'7': 0.3}, '~aspirin': {'7': 30.0}, '~acetanilide': {'7': 6.0}, '~chlorosulfonic_acid': {'7': 4.0},
    '~acetsulfanilyl_chloride': {'7': 10.0}, '~acetsulfanilamide': {'7': 14.0}, '~sulfanilamide': {'7': 60.0},
    '~penicillin': {'7': 10000.0}, '~penicilloic_acid': {'7': 0.1},
    'trtr:mould_culture': {'7': 5.0},
    # 发酵罐用的是自定义配料（trtr:stainless_steel），路线推不出来，直接给个种子：不锈钢罐身加一套搅拌。
    'trtr:fermenter': {'7': 60.0},
}})

# ---- the notebook's medicine page
MEDICINE_NODES = [
    ('aspirin', 'aspirin', '乙酰一下', 'One Acetyl Group', '水杨酸烧胃，乙酰上去就不烧了。', 'Salicylic acid burns the stomach; one acetyl group and it does not.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:aspirin'}]}}),
    ('acetanilide', 'acetanilide', '先把氨基护起来', 'Protect the Amine First', '不护住，磺化会磺到不该磺的地方。', 'Unprotected, the sulfonation lands where it should not.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:acetanilide'}]}}),
    ('sulfanilamide', 'sulfanilamide', '染料厂里出来的药', 'A Drug Out of the Dye Works', '1935 年，百浪多息真正管用的是拆下来的这一半。', 'In 1935 the half that actually worked was this one.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:sulfanilamide'}]}}),
    ('mould', 'mould_culture', '一碟青霉', 'A Dish of Penicillium', '1928 年弗莱明没扔掉的那只培养皿。', 'The plate Fleming did not throw away, in 1928.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:mould_culture'}]}}),
    ('penicillin', 'penicillin', '不是合成的，是长出来的', 'Not Made, Grown', '1942 年：深层发酵、全程冷着，一支救一条命。', 'In 1942: deep fermentation, cold all the way, one vial for one life.',
     {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': 'trtr:penicillin'}]}}),
]


def medicine_page():
    translations = {
        'advancement.trtr.medicine.root': ('药', 'Medicine'),
        'advancement.trtr.medicine.root.desc': ('这个工厂发了一身的病，总得有药。', 'The works hands out illness; something had better hand out cures.'),
    }
    write('data/trtr/advancement/trtr/medicine/root.json', {
        'display': {'icon': {'id': ident('salicylic_acid')},
                    'title': {'translate': 'advancement.trtr.medicine.root'},
                    'description': {'translate': 'advancement.trtr.medicine.root.desc'},
                    'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False,
                    'background': 'minecraft:textures/block/white_terracotta.png'},
        'criteria': {'salicylic': {'trigger': 'minecraft:inventory_changed',
                                   'conditions': {'items': [{'items': ident('salicylic_acid')}]}}},
        'requirements': [['salicylic']]})
    previous = 'root'
    for name, icon, zh, en, zh_desc, en_desc, criteria in MEDICINE_NODES:
        translations[f'advancement.trtr.medicine.{name}'] = (zh, en)
        translations[f'advancement.trtr.medicine.{name}.desc'] = (zh_desc, en_desc)
        write(f'data/trtr/advancement/trtr/medicine/{name}.json', {
            'parent': f'trtr:trtr/medicine/{previous}',
            'display': {'icon': {'id': ident(icon)},
                        'title': {'translate': f'advancement.trtr.medicine.{name}'},
                        'description': {'translate': f'advancement.trtr.medicine.{name}.desc'},
                        'frame': 'task', 'show_toast': True, 'announce_to_chat': False, 'hidden': False},
            'criteria': {'done': criteria}, 'requirements': [['done']]})
        previous = name
    lang(translations)


medicine_page()

# ---- the recipe viewers' category and condition lines (docs/028; the entries are PharmaProcesses)
VIEWER = {
    'compat.trtr.category.medicine': ('药：醋酸、阿司匹林、磺胺、青霉素', 'Medicine: Acetic Acid, Aspirin, Sulfanilamide, Penicillin'),
    'emi.category.trtr.medicine': ('药：醋酸、阿司匹林、磺胺、青霉素', 'Medicine: Acetic Acid, Aspirin, Sulfanilamide, Penicillin'),
    'compat.trtr.cond.acetic_cut': ('木醋液在甑上分馏：甲醇 %s K 先跑、水次之，醋酸（%s K）留在釜底；每根原木约 %s 份',
                                   'Fractionate the liquor: methanol goes over at %s K, then the water, and the acetic acid (%s K) stays in the pot; about %s mol a log'),
    'compat.trtr.cond.ketene': ('醋酸蒸气过 %s～%s K 的管式炉裂解成乙烯酮，通进 %s K 以下的醋酸里一步成酐',
                                'Acetic-acid vapour cracks to ketene in a tube furnace at %s–%s K; led into acetic acid below %s K it closes to the anhydride'),
    'compat.trtr.cond.acetylation': ('水杨酸和乙酸酐加一滴硫酸，%s～%s K；凉下来结晶，一包 %s mol',
                                     'Salicylic acid and the anhydride with a drop of sulfuric acid, %s–%s K; it crystallises on cooling, %s mol a packet'),
    'compat.trtr.cond.acetanilide': ('苯胺和醋酸烧开回流（%s K 以上）成乙酰苯胺：氨基护住了，磺化才磺在对位',
                                    'Aniline and acetic acid refluxed (%s K and up) give acetanilide: with the amine protected the sulfonation lands para'),
    'compat.trtr.cond.chlorosulfonation': ('乙酰苯胺和一块木炭装进管式炉的料舟，底下**不**生火：三氧化硫和干氯化氢两股气进来，%s K 以下就地成氯磺酸，%s K 以下就地把乙酰苯胺磺上氯。粗磺酰氯留在舟里，空手取出一包。沾一点水，氯磺酸先水解光，什么也做不成',
                                          'Charge the boat of a tube furnace with acetanilide and a lump of charcoal and light **no** fire: sulfur trioxide and dry hydrogen chloride make chlorosulfonic acid in place below %s K and it chlorosulfonates the acetanilide below %s K. The crude chloride stays in the boat; take it out by hand. A trace of water and the acid hydrolyses away first'),
    'compat.trtr.cond.sulfanilamide': ('倒进 %s K 以下的氨水氨解，再在稀盐酸里 %s K 回流水解掉乙酰基；一盒 %s mol',
                                      'Amidated in ammonia below %s K, then refluxed at %s K in dilute acid to strip the acetyl; %s mol a tin'),
    'compat.trtr.cond.ferment': ('料液烧到 %s K 保 %s 秒灭菌，撤火凉到 %s K 以下接种；冷库边上 %s 秒一炉，只有水套 %s 秒，两样都没有 %s 秒就烧坏',
                                'Sterilise the broth at %s K for %s s, draw the fire and cool below %s K to seed; beside a cold store a batch takes %s s, on a water jacket %s s, and with neither it cooks itself in %s s'),
    'compat.trtr.cond.penicillin_recovery': ('滤掉菌丝，在蒸发锅里不生火地晾着浓缩：%s K 以上就水解成废物。结晶刮成一支 %s mol',
                                            'Filter off the mycelium and concentrate in an open pan with no fire: above %s K it hydrolyses to nothing. %s mol a vial'),
    'compat.trtr.cond.infirmary_care': ('医馆：仓库里一包磺胺少躺 %s 天；还要躺 %s 天以上的，一支青霉素下去全好。阿司匹林只管症状',
                                       'The infirmary: a tin of sulfanilamide from the store takes %s day off; anyone still laid up %s days or more is cured outright by one vial of penicillin. Aspirin only eases the symptoms'),
}
lang(VIEWER)

# ---- translations
lang({
    'substance.trtr.acetic_acid': ('醋酸', 'Acetic Acid'),
    'substance.trtr.ketene': ('乙烯酮', 'Ketene'),
    'substance.trtr.acetic_anhydride': ('乙酸酐', 'Acetic Anhydride'),
    'substance.trtr.aspirin': ('乙酰水杨酸', 'Acetylsalicylic Acid'),
    'substance.trtr.acetanilide': ('乙酰苯胺', 'Acetanilide'),
    'substance.trtr.chlorosulfonic_acid': ('氯磺酸', 'Chlorosulfonic Acid'),
    'substance.trtr.acetsulfanilyl_chloride': ('对乙酰氨基苯磺酰氯', 'Acetsulfanilyl Chloride'),
    'substance.trtr.acetsulfanilamide': ('对乙酰氨基苯磺酰胺', 'Acetsulfanilamide'),
    'substance.trtr.sulfanilamide': ('磺胺', 'Sulfanilamide'),
    'substance.trtr.starch': ('淀粉', 'Starch'),
    'substance.trtr.penicillin': ('青霉素', 'Penicillin'),
    'substance.trtr.penicilloic_acid': ('青霉噻唑酸', 'Penicilloic Acid'),

    'reaction.trtr.acetic_cracking': ('醋酸蒸气在热管里裂解成乙烯酮和水', 'Acetic-acid vapour cracks in a hot tube to ketene and water'),
    'reaction.trtr.acetic_anhydride_formation': ('乙烯酮通进冷醋酸里成乙酸酐', 'Ketene led into cold acetic acid closes to the anhydride'),
    'reaction.trtr.aspirin_acetylation': ('乙酸酐把水杨酸乙酰化成阿司匹林', 'The anhydride acetylates salicylic acid to aspirin'),
    'reaction.trtr.acetanilide_acetylation': ('苯胺和醋酸回流成乙酰苯胺', 'Aniline and acetic acid reflux to acetanilide'),
    'reaction.trtr.acetic_decarboxylation': ('管子烧过头，醋酸脱羧成甲烷和二氧化碳', 'Too hot a tube and the acid decarboxylates to methane and carbon dioxide'),
    'reaction.trtr.chlorosulfonic_formation': ('三氧化硫和干氯化氢在冷管里碰成氯磺酸', 'Sulfur trioxide and dry hydrogen chloride combine in a cold tube to chlorosulfonic acid'),
    'reaction.trtr.chlorosulfonic_hydrolysis': ('氯磺酸见水水解回硫酸和氯化氢', 'Water hydrolyses chlorosulfonic acid straight back'),
    'reaction.trtr.sulfanilamide_chlorosulfonation': ('氯磺酸把乙酰苯胺磺上氯', 'Chlorosulfonic acid chlorosulfonates acetanilide'),
    'reaction.trtr.sulfanilamide_amidation': ('氨把磺酰氯换成磺酰胺', 'Ammonia turns the sulfonyl chloride into the sulfonamide'),
    'reaction.trtr.sulfanilamide_hydrolysis': ('稀酸水解掉乙酰基，磺胺游离出来', 'Dilute acid strips the acetyl and frees the sulfanilamide'),
    'reaction.trtr.penicillin_fermentation': ('青霉吃淀粉和铵盐，通气长出青霉素', 'The mould eats starch and ammonium salt under air and grows penicillin'),
    'reaction.trtr.starch_respiration': ('霉把其余的淀粉烧成二氧化碳', 'The mould burns the rest of the starch to carbon dioxide'),
    'reaction.trtr.penicillin_hydrolysis': ('受热的水把青霉素的内酰胺环打开', 'Warm water opens the lactam ring and the penicillin is gone'),

    'item.trtr.acetanilide': ('乙酰苯胺', 'Acetanilide'),
    'tooltip.trtr.acetanilide': ('苯胺和醋酸回流出的白片。1886 年当退热药卖过（毒性太大），这里是磺胺的中间体',
                                'White flakes from aniline refluxed with acetic acid. Sold as a fever drug in 1886 (too toxic); here it is the step before sulfanilamide'),
    'item.trtr.aspirin': ('阿司匹林', 'Aspirin'),
    'tooltip.trtr.aspirin': ('退热镇痛（1897）：按下酸软、发昏、挖不动，病根还在，离开烟和源头才算数。空腹吃烧胃',
                            'Fever and aches (1897): it puts down the weakness, the swimming head and the leaden arms. The cause stays; walk away from the fumes. On an empty stomach it burns'),
    'item.trtr.sulfanilamide': ('磺胺粉', 'Sulfanilamide'),
    'tooltip.trtr.sulfanilamide': ('撒在伤口上（1935）：不让伤口烂下去，伤慢慢长好。医馆的仓库里备着，病人少躺一天',
                                  'Dusted on a wound (1935): it stops the wound going bad and the flesh mends. Kept in the store, an infirmary takes a day off the lay-up'),
    'item.trtr.penicillin': ('青霉素', 'Penicillin'),
    'tooltip.trtr.penicillin': ('救命的那一支（1942）：人快撑不住时才用得上。医馆的仓库里备着，躺两天以上的病人一支全好',
                               'The vial that saves a life (1942): only worth using on someone who cannot hold on. Kept in the store, it cures outright anyone laid up two days or more'),
    'item.trtr.mould_culture': ('霉种', 'Mould Culture'),
    'tooltip.trtr.mould_culture': ('一碟青霉。拿一块长了霉的坏食物对着灭过菌、放凉的发酵罐右键也能接种；每出一炉还能再刮一碟',
                                   'A dish of Penicillium. A spoiled, mouldy food will seed a sterilised and cooled fermenter just as well, and every finished batch yields another dish'),

    'block.trtr.fermenter': ('发酵罐', 'Fermenter'),
    'tooltip.trtr.fermenter': ('倒水、投面粉和硫酸铵、装滤布；下面生火烧开灭菌，撤火放凉到 303 K 接种。长菌全程要冷：旁边两格内有冰窖或冷库最快，贴着水的慢一倍，都没有就烧坏',
                              'Water, flour, ammonium sulfate and a filter cloth; fire it to boiling to sterilise, draw the fire and cool below 303 K to seed. It must stay cold while it grows: an ice house or cold store within two blocks is fastest, water against the shell is half speed, neither cooks the batch'),
    'message.trtr.fermenter.status': ('%s · 料液 %s mB · %s K · 冷源：%s · 料 %s · 铵盐 %s · %s · 还要 %s 秒',
                                     '%s · broth %s mB · %s K · cooling: %s · feed %s · salt %s · %s · %s s to go'),
    'message.trtr.fermenter.charging': ('配料', 'charging'),
    'message.trtr.fermenter.sterile': ('灭过菌，等着放凉接种', 'sterile, cooling to seed'),
    'message.trtr.fermenter.growing': ('在长菌', 'growing'),
    'message.trtr.fermenter.done': ('长好了，可以出料', 'finished, draw it off'),
    'message.trtr.fermenter.spoiled': ('这一炉废了，倒掉重来', 'batch spoiled; tip it out and start again'),
    'message.trtr.fermenter.cooling.cold_store': ('冰窖／冷库', 'ice house or cold store'),
    'message.trtr.fermenter.cooling.water': ('只有水套', 'water jacket only'),
    'message.trtr.fermenter.cooling.none': ('没有', 'none'),
    'message.trtr.fermenter.filter_on': ('滤布已装', 'filter fitted'),
    'message.trtr.fermenter.filter_off': ('缺滤布', 'no filter'),

    'message.trtr.aspirin.done': ('酸软下去了。病根还在，离开烟和源头', 'The ache goes down. The cause has not; get away from the fumes'),
    'message.trtr.aspirin.eased': ('现在没什么好镇的', 'There is nothing to ease just now'),
    'message.trtr.aspirin.gastric': ('空腹吃的，烧胃', 'On an empty stomach it burns'),
    'message.trtr.aspirin.settler.healthy': ('%s 没病没伤', '%s is neither sick nor hurt'),
    'message.trtr.aspirin.settler.not_infirmary': ('把%s带到有顶、挂着医馆牌的屋里', 'Take %s to a roofed room with an infirmary sign'),
    'message.trtr.aspirin.settler.symptoms': ('%s 好受些了，可一天也没少躺：阿司匹林压不住病根', '%s feels better, but lies there just as long: aspirin does not touch the cause'),
    'message.trtr.sulfanilamide.done': ('伤口撒上药，开始长了', 'The wound is dusted and starts to close'),
    'message.trtr.sulfanilamide.well': ('没有伤口要撒，留着', 'No wound to dress; keep it'),
    'message.trtr.sulfanilamide.settler.healthy': ('%s 没病没伤', '%s is neither sick nor hurt'),
    'message.trtr.sulfanilamide.settler.not_infirmary': ('把%s带到有顶、挂着医馆牌的屋里', 'Take %s to a roofed room with an infirmary sign'),
    'message.trtr.sulfanilamide.settler.again': ('%s 今天已经用过药了', '%s has had a dose today'),
    'message.trtr.sulfanilamide.settler.done': ('给%s撒了药，少躺一天', '%s is dusted and will lie a day less'),
    'message.trtr.penicillin.done': ('一针下去，人缓过来了', 'The shot goes in and he comes back'),
    'message.trtr.penicillin.well': ('还撑得住，留着救命', 'You can still hold on; save it for a life'),
    'message.trtr.penicillin.settler.healthy': ('%s 没病没伤', '%s is neither sick nor hurt'),
    'message.trtr.penicillin.settler.not_infirmary': ('把%s带到有顶、挂着医馆牌的屋里', 'Take %s to a roofed room with an infirmary sign'),
    'message.trtr.penicillin.settler.again': ('%s 今天已经打过一针了', '%s has had a shot today'),
    'message.trtr.penicillin.settler.done': ('%s 好了，明天就能上工', '%s is well; he is back at work tomorrow'),
})

print('Medicine generated.')

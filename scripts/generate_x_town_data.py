"""Town life, works in stages and recovery (docs/021): standpipe, town board, survey drawing, works board, builder.

The blocks are in com.trtr.town; what the settlers do is in com.trtr.settler.
"""
from model_kit.mech import Band, Beam, Boards, Shape
from model_kit.world import block_item, variants
from trtr_gen import drops_self, item_model, lang, shaped, shapeless, tag, unlock

MC = 'minecraft:'
TURN = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}
OAK, DARK, PALE, BOARDS, IRON, CAST = 'mech_oak', 'mech_dark', 'mech_pale', 'mech_oak_boards', 'mech_iron', 'mech_cast'

# ---- standpipe: a cast-iron pillar with a spout and a lever over a stone drain; the drain is wet while it runs
for wet in (False, True):
    m = Shape('standpipe' + '_wet' * wet, 'mech_cast_beam', cutout=True)
    m.box((1, 0, 1), (15, 2, 15), 'mech_stone')
    m.box((3, 2, 1.6), (13, 2.1, 6.4), 'mech_water' if wet else 'mech_wet_boards')
    m.box((5.5, 2, 6.5), (10.5, 14, 11.5), Beam(CAST, 'y'))
    for y in (2, 12.4):
        m.box((5, y, 6), (11, y + 1, 12), Band(CAST, 'y'))
    m.box((6.2, 14, 7.2), (9.8, 15.4, 10.8), Band(CAST, 'y'))
    m.box((7.2, 10, 2.4), (8.8, 11.4, 6.5), Beam(IRON, 'z'))
    m.box((7.2, 8.4, 2.4), (8.8, 10, 3.8), Beam(IRON, 'y'))
    m.box((7.5, 11.4, 4.2), (8.5, 12.2, 5.2), Beam(IRON, 'y'))
    m.box((5.4, 12.2, 4.3), (10.6, 12.8, 5.1), Beam(IRON, 'x'))
    m.save()
variants('standpipe', {f'facing={facing},wet={str(wet).lower()}': ('standpipe' + '_wet' * wet, turn) for facing, turn in TURN.items() for wet in (False, True)})
block_item('standpipe')
drops_self('standpipe')
shaped('standpipe', [' L ', 'NP ', ' S '], {'L': MC + 'lever', 'N': MC + 'iron_nugget', 'P': 'cast_iron_pipe', 'S': '#minecraft:stone_crafting_materials'})
unlock('standpipe', 'cast_iron_pipe')
tag('block', 'mineable/pickaxe', ['trtr:standpipe'], 'minecraft')
tag('block', 'liquid_ports', ['trtr:standpipe'])

# ---- town board: two tall posts with a small roof and a board between them; the writing is drawn by the game
m = Shape('town_board', BOARDS, cutout=True)
for x in (0, 14):
    m.beam((x, 0, 7), (x + 2, 32, 9), 'y', wood=DARK)
m.box((0, 12, 6.5), (16, 22, 7), 'mech_dark_boards')
m.box((0, 22, 6.5), (16, 31.4, 7), 'mech_dark_boards')
m.box((0, 11.4, 6.2), (16, 12, 7.8), Beam(PALE, 'x'))
for x in (-1, 8):
    m.box((x, 31.2, 4.6), (x + 9, 31.9, 11.4), Boards(BOARDS, 'z'))
m.save()
variants('town_board', {f'facing={facing}': ('town_board', turn) for facing, turn in TURN.items()})
block_item('town_board')
drops_self('town_board')
shaped('town_board', ['PPP', 'SWS', 'S S'], {'P': '#minecraft:planks', 'S': MC + 'stick', 'W': 'work_tag'})
unlock('town_board', 'work_tag')

# ---- works board: a board on posts with a drawing pinned to its top corner
m = Shape('works_board', BOARDS, cutout=True)
for x in (1, 13):
    m.box((x, 0, 7), (x + 2, 16, 9), Beam(OAK, 'y'))
m.box((0, 3, 6.5), (16, 16, 7), 'mech_dark_boards')
for y in (2.6, 15.6):
    m.box((0, y, 6.2), (16, y + 0.6, 7.2), Beam(OAK, 'x'))
m.box((1, 5, 7), (15, 15, 7.3), 'mech_canvas')
m.save()
variants('works_board', {f'facing={facing}': ('works_board', turn) for facing, turn in TURN.items()})
block_item('works_board')
drops_self('works_board')
shapeless('works_board', ['survey_drawing', '#minecraft:planks', '#minecraft:planks', MC + 'stick', MC + 'stick'])
unlock('works_board', 'survey_drawing')
item_model('survey_drawing')
shapeless('survey_drawing', ['work_tag', 'cloth', MC + 'charcoal', 'rope'])
unlock('survey_drawing', 'work_tag')
tag('block', 'mineable/axe', ['trtr:town_board', 'trtr:works_board'], 'minecraft')

# ---- the towns beyond: a name from two halves, the same wherever it is heard
FIRST = [('柳', 'Willow'), ('石', 'Stone'), ('白', 'White'), ('青', 'Green'), ('长', 'Long'), ('枫', 'Maple'), ('清', 'Clear'), ('高', 'High'),
         ('双', 'Twin'), ('黄', 'Amber'), ('云', 'Cloud'), ('松', 'Pine'), ('沙', 'Sand'), ('老', 'Old'), ('红', 'Red'), ('冷', 'Cold')]
LAST = [('桥', 'bridge'), ('坪', 'field'), ('沟', 'dale'), ('岗', 'hill'), ('湾', 'mere'), ('集', 'market'), ('窑', 'kiln'), ('井', 'well'),
        ('庄', 'stead'), ('渡', 'ford'), ('坡', 'bank'), ('口', 'gate')]
lang({'town.trtr.name': ('%s%s', '%s%s')} | {f'town.trtr.name.first.{i}': name for i, name in enumerate(FIRST)}
     | {f'town.trtr.name.last.{i}': name for i, name in enumerate(LAST)})

lang({
    'message.trtr.town_heard': ('在%s听说：%s（%s, %s）也有一座镇子，离家 %s 格，出%s', 'Heard at %s: there is a town called %s at %s, %s too, %s blocks from home. It makes %s'),
    'message.trtr.town_rumour': ('听说过%s（%s, %s），出%s，还没有人去过', 'Known by name: %s at %s, %s. It makes %s, and nobody has been there yet'),
    'message.trtr.town_ordered': ('车夫在%s订下了%s ×%s：他们先做这个，做出来了下一趟取', 'Your carter has left an order at %s: %s ×%s. They make that first, and the next trip fetches what is ready'),
    'message.trtr.route_town': ('这面旗去%s（%s, %s），%s 格，%s', 'This flag goes to %s at %s, %s, %s blocks, %s'),
    'message.trtr.route_way.known': ('路走通过', 'by a way somebody has gone'),
    'message.trtr.route_way.wild': ('还没有人走通，照野地算', 'nobody has gone it yet: reckoned as open country'),
    'message.trtr.route_way.no_water': ('水路还没有人走通', 'nobody has gone it by water yet'),
    'message.trtr.route_lacking': (' · 家里还缺 %s ×%s，重 %s kg，去了就买', ' · short at home: %s ×%s, %s kg; to be bought there'),
    'message.trtr.route_ordered': (' · 家里还缺 %s ×%s，重 %s kg，已经订下', ' · short at home: %s ×%s, %s kg; on order there'),
    'message.trtr.route_trips': (' · 照上一趟带回来的重量，还要跑 %s 趟，一趟 %s 秒', ' · at the weight of the last trip it takes %s more, %s s each'),
    'message.trtr.route_choose': ('认识 %s 座镇子，潜行空手右键换一座', '%s towns known: sneak and use with an empty hand for another'),
})

lang({
    'block.trtr.standpipe': ('公用水龙头', 'Standpipe'),
    'message.trtr.standpipe.dry': ('拧开了，没有水：管子里没有水头', 'Opened, and nothing comes: there is no head in the pipe'),
    'message.trtr.standpipe.good': ('里面有 %s 升清水', '%s litres of clear water in it'),
    'message.trtr.standpipe.foul': ('里面有 %s 升水，混着别的东西，不能喝', '%s litres in it, with something else in the water: not fit to drink'),
    'block.trtr.town_board': ('告示牌', 'Town Board'),
    'town.trtr.nowhere': ('这里不是聚落的地界', 'This is no settlement\'s ground'),
    'town.trtr.people': ('%s 口人，%s 张床', '%s people, %s beds'),
    'town.trtr.water': ('水：%s 处打得上，一天用 %s 升', 'Water: %s places to draw it, %s litres a day'),
    'town.trtr.water_foul': ('水：%s 处打得上，可是都脏', 'Water: %s places, and all of it foul'),
    'town.trtr.water_dry': ('水：打不上来了，%s 人渴着', 'Water: nothing comes up; %s go thirsty'),
    'town.trtr.water_none': ('水：没有井，也没有溪', 'Water: neither a well nor a brook'),
    'town.trtr.food': ('粮：%s 天', 'Food: %s days'),
    'town.trtr.warmth': ('柴：%s 天（外面 %s ℃）', 'Firing: %s days (%s °C outside)'),
    'town.trtr.warmth_no_need': ('柴：天暖，不用烧', 'Firing: warm enough without'),
    'town.trtr.light': ('灯：%s 天', 'Light: %s days'),
    'town.trtr.medicine': ('药：%s 天', 'Medicine: %s days'),
    'town.trtr.power_out': ('电：%s 处没有电，最要紧的是%s：%s', 'Power: out in %s places, worst at the %s: %s'),
    'town.trtr.plight': ('%s 人%s', '%s %s'),
    'town.trtr.fire': ('着火了：%s 处', 'Fire: %s places'),
    'town.trtr.flood_now': ('发水了：河水高出岸 %s 格', 'Flood: river %s blocks over the bank'),
    'town.trtr.flood_coming': ('河水上涨：约 %s 分钟后漫岸', 'River rising: over the bank in %s min'),
    'town.trtr.repair': ('塌了 %s 块（%s），%s', '%s blocks gone (%s); %s'),
    'town.trtr.repair_ready': ('料齐了，正在补', 'the stuff is there, being mended'),
    'town.trtr.repair_lacks': ('缺%s ×%s', 'short of %s ×%s'),
    'town.trtr.dark_at': (' · %s（%s, %s, %s）没有电 · %s：%s', ' · %s (%s, %s, %s) has no power · %s: %s'),
    'plight.trtr.sick': ('病着', 'ill'), 'plight.trtr.thirsty': ('没水喝', 'without water'), 'plight.trtr.hungry': ('饿着', 'hungry'),
    'plight.trtr.cold': ('屋里没火，冻着', 'cold, with no fire at home'), 'plight.trtr.dark': ('夜里没有灯', 'without a light at night'), 'plight.trtr.none': ('都好', 'well'),
    'message.trtr.settler_plight': ('%s · %s', '%s · %s'),
    'message.trtr.water_short': ('井里打不上水，%s 个人没喝够；一连三天没水，人就走了', 'The wells give out: %s people went short. Three days without and they leave'),
    'message.trtr.water_foul_tap': ('%s, %s 的水龙头里出来的水不能喝，%s 人喝病了。查查管子里混进了什么', 'What comes out of the standpipe at %s, %s is not fit to drink: %s people are ill. See what has got into the pipe'),
    'message.trtr.settler_left_thirsty': ('%s 三天没水喝，走了', '%s has gone three days without water and left'),
    'message.trtr.town_fire': ('着火了！%s, %s, %s。有水的话大家会提着桶去', 'Fire! At %s, %s, %s. If there is water they will go with their pails'),
    'message.trtr.town_flood': ('发水了！%s, %s 一带河水漫岸，居民正往高处躲，低处的存粮会受潮', 'Flood! The river is over its banks near %s, %s: settlers are making for higher ground, and grain stored low will get damp'),
    'message.trtr.town_flood_coming': ('河水在涨，照这雨势约 %s 分钟后漫岸', 'The river is rising: at this rain it will top the bank in about %s min'),

    'message.trtr.load_switch.behind': ('后面最要紧的：%s，%s', 'The most that hangs on it: %s, %s'),
    'stake.trtr.life': ('性命交关', 'lives hang on it'), 'stake.trtr.work': ('活会断', 'work stops'), 'stake.trtr.comfort': ('日子难过', 'life is harder'), 'stake.trtr.later': ('晚一天也行', 'it can wait'),
    'stake.trtr.why.later': ('停一停不要紧', 'nothing is lost by a pause'),
    'stake.trtr.why.infirmary_light': ('医馆的灯，躺着 %s 个病人', 'the infirmary\'s light, with %s lying ill'),
    'stake.trtr.why.home_light': ('照着 %s 张床', 'it lights %s beds'),
    'stake.trtr.why.mine_air': ('井下 %s 个矿工靠它喘气', '%s miners below breathe by it'),
    'stake.trtr.why.mine_water': ('井下有 %s 个矿工，停了就淹', '%s miners below; without it they drown'),
    'stake.trtr.why.drinking_water': ('%s 个人喝的水', 'the drinking water of %s people'),
    'stake.trtr.why.air': ('那里的空气会变坏', 'the air there goes bad'),
    'stake.trtr.why.pumping': ('水会涨上来，或者送不到', 'the water rises, or does not arrive'),
    'stake.trtr.why.cold': ('冻着的东西会化、会坏', 'what is kept cold thaws and spoils'),
    'stake.trtr.why.cell': ('停久了一槽料就冻住', 'left long, the bath freezes'),
    'stake.trtr.why.furnace': ('炉里的料会凝住', 'the charge sets in the furnace'),

    'item.trtr.survey_drawing': ('测绘图', 'Survey Drawing'),
    'tooltip.trtr.drawing.blank': ('空白。右键一座房子的一角，再右键斜对着的另一角，就照着量下来', 'Blank. Use it on one corner of a building and then on the far one, and it is drawn as it stands'),
    'tooltip.trtr.drawing.half': ('量了一角，再右键斜对着的另一角', 'One corner taken; use it on the far corner'),
    'tooltip.trtr.drawing': ('宽 %s 高 %s 深 %s，%s 块，图角在 %s, %s, %s。右键地面挪到别处，对空潜行右键转方向，右键工程牌挂上', '%s wide, %s high, %s deep, %s blocks, its corner at %s, %s, %s. Use it on the ground to lay it out elsewhere, sneak-use in the air to turn it, on a works board to hang it'),
    'message.trtr.drawing.corner': ('这一角记下了，再去右键斜对着的另一角', 'This corner is taken; now the far one'),
    'message.trtr.drawing.too_far': ('两角之间有的地方没加载，走近一点量', 'Part of it lies out of sight: measure from closer by'),
    'message.trtr.drawing.nothing': ('这一块里没有造出来的东西，只有土石草木', 'There is nothing built in there, only ground and growth'),
    'message.trtr.drawing.done': ('画好了：宽 %s 高 %s 深 %s，%s 块', 'Drawn: %s wide, %s high, %s deep, %s blocks'),
    'message.trtr.drawing.placed': ('图角放到了 %s, %s, %s', 'The corner now stands at %s, %s, %s'),
    'message.trtr.drawing.turned': ('转到 %s 度', 'Turned to %s degrees'),

    'block.trtr.works_board': ('工程牌', 'Works Board'),
    'profession.trtr.builder': ('营造匠', 'Builder'),
    'works.trtr.title_none': ('工程', 'Works'),
    'works.trtr.none': ('还没有挂图', 'no drawing hung up'),
    'works.trtr.title': ('工程：%s / %s 期完工', 'Works: %s of %s stages done'),
    'works.trtr.sound': ('都好好的', 'all standing'),
    'works.trtr.out_of_sight': ('%s离得太远，看不见', '%s lies out of sight'),
    'works.trtr.title_damage': ('%s坏了', '%s is damaged'),
    'works.trtr.title_stage': ('第 %s / %s 期：%s', 'Stage %s of %s: %s'),
    'works.trtr.damage': ('少了 %s 块，最要紧的：%s', '%s blocks gone; the worst: %s'),
    'works.trtr.progress': ('完成 %s%%，还差 %s 块', '%s%% done, %s blocks to go'),
    'works.trtr.lacks': ('缺 %s ×%s', 'wanted: %s ×%s'),
    'works.trtr.lacks_more': ('还缺 %s 样', 'and %s more kinds'),
    'works.trtr.blocked': ('有 %s 格被别的东西占着', '%s places are taken by something else'),
    'works.trtr.blocked_at': (' · %s, %s, %s 那里该是%s，被别的东西占着，要你来清', ' · at %s, %s, %s there should be %s; what stands there is yours to clear'),
    'works.trtr.sold_at': (' · %s：%s有', ' · %s: to be had at %s'),
    'works.trtr.ordered': ('（订着 ×%s）', ' (×%s on order)'),
    'works.trtr.next': ('下一期：%s', 'next: %s'),
    'works.trtr.row_done': (' %s. %s（%s, %s, %s）：完工，养护着', ' %s. %s (%s, %s, %s): done, and kept up'),
    'works.trtr.row_damaged': (' %s. %s（%s, %s, %s）：坏了，正在补', ' %s. %s (%s, %s, %s): damaged, being mended'),
    'works.trtr.row_now': (' %s. %s（%s, %s, %s）：正在造', ' %s. %s (%s, %s, %s): being built'),
    'works.trtr.row_later': (' %s. %s（%s, %s, %s）：等前面的', ' %s. %s (%s, %s, %s): waits its turn'),
    'message.trtr.works.hung': ('挂上第 %s 期：%s', 'Stage %s hung up: %s'),
    'message.trtr.works.blank': ('这张是空白的，先去量一座房子', 'This one is blank: measure a building first'),
    'message.trtr.works.redrawn': ('完工的都照现在的样子重画了，少掉的不再补', 'What is finished has been drawn again as it stands; what is gone stays gone'),
    'message.trtr.works.lost': ('这张图的底稿不在这个世界里', 'The original of this drawing is not in this world'),
    'message.trtr.works.not_yours': ('牌子或者工地在别人的聚落里', 'The board, or the site, lies in a settlement you do not manage'),
    'message.trtr.works.empty': ('牌子上没有图', 'There is no drawing on the board'),
    'message.trtr.works.taken': ('摘下了 %s', 'Taken down: %s'),
    'message.trtr.works.given': ('交进仓库：%s ×%s', 'Into the store: %s ×%s'),
    'message.trtr.works.damaged': ('%s塌了 %s 块，看工程牌', '%s has lost %s blocks: see the works board'),
    'message.trtr.works.stage_done': ('%s完工了，接着造下一期，还有 %s 期', '%s is finished; on to the next, %s to go'),
    'message.trtr.works.all_done': ('%s完工，整个工程造完了', '%s is finished, and with it the whole of the works'),
    'message.trtr.builder_no_material': ('%s 缺料，工程牌上写着缺什么；四格以上的高处还要脚手架', '%s is short of material: the works board says of what. Above four blocks he needs scaffolding too'),
})

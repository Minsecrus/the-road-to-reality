"""Sizes and fits: what a machined part says of itself, the micrometer and the limit gauge, and how a bearing feels (docs/014, com.trtr.fit)."""
from trtr_gen import item_model, lang, tag, write

# ---- what goes where. A cylinder out of the sand fits the engine as well as a bored one does; how much steam it holds is another matter.
tag('item', 'cylinders', ['trtr:bored_cylinder', 'trtr:rough_cylinder'])
tag('item', 'journal_bearings', ['trtr:turned_bushing', 'trtr:bearing'])

write('data/trtr/recipe/gauge_filing.json', {'type': 'trtr:gauge_filing', 'category': 'misc'})
for name in ('micrometer', 'limit_gauge'):
    item_model(name)

lang({
    'item.trtr.micrometer': ('千分尺', 'Micrometer'), 'instrument.trtr.micrometer': ('千分尺', 'Micrometer'),
    'item.trtr.limit_gauge': ('极限量规', 'Limit Gauge'), 'instrument.trtr.limit_gauge': ('极限量规', 'Limit Gauge'),
    'tooltip.trtr.knowledge.micrometer': ('一手拿它，一手拿零件，右键：读到百分之一毫米。卡在量规上是对零。挂到机床上，零件就切得近尺寸，只是每件要停下来量',
                                          'With a part in the other hand, use it to read to a hundredth of a millimetre; on a limit gauge it is set to zero. Hung on a machine tool it brings the work near to size, at the cost of stopping to measure'),
    'tooltip.trtr.limit_gauge': ('一头该通，一头该止。挂到机床上，做出来的零件件件一样，拿来就配得上；机床自己要够准',
                                 'One end must go and the other must not. Hung on a machine tool it makes every part alike, and any one fits any other; the tool must be true enough for it'),
    'message.trtr.knowledge.micrometer.no_sample': ('另一只手拿着要量的零件', 'Hold the part to be measured in the other hand'),
    'message.trtr.knowledge.micrometer.zeroed': ('卡在量规上对了零', 'Set to zero on the gauge'),
    'message.trtr.knowledge.micrometer.over': ('%s：比标准大 %s mm，不圆 %s mm', '%s: %s mm over size, %s mm out of round'),
    'message.trtr.knowledge.micrometer.under': ('%s：比标准小 %s mm，不圆 %s mm', '%s: %s mm under size, %s mm out of round'),
    'message.trtr.knowledge.micrometer.form': ('%s：高低差 %s mm', '%s: %s mm out of true'),
    'sense.trtr.mm.form': ('不圆 %s mm', '%s mm out of true'), 'sense.trtr.mm.play': ('旷 %s mm', '%s mm of play'),
    'sense.trtr.mm.thick': ('粗了 %s mm', '%s mm too thick'), 'sense.trtr.mm.thick_not': ('细了 %s mm', '%s mm too thin'),
    'sense.trtr.mm.small': ('孔小了 %s mm', 'bore %s mm too small'), 'sense.trtr.mm.small_not': ('孔大了 %s mm', 'bore %s mm too large'),
    # the look of a cut face
    'sense.trtr.finish.cast': ('铸出来的毛面，眼睛就看得出不圆', 'Rough from the sand, out of round to the naked eye'),
    'sense.trtr.finish.coarse': ('刀纹一道一道的，手一摸就觉得出高低', 'Ridged by the tool; the hand feels high and low'),
    'sense.trtr.finish.turned': ('刀纹又密又匀', 'Fine, even tool marks'),
    'sense.trtr.finish.fine': ('光滑，要斜着对光才看得见刀纹', 'Smooth; the marks show only against the light'),
    'sense.trtr.finish.mirror': ('照得见人影', 'Bright as a mirror'),
    # where a machine tool's error comes from
    'sense.trtr.error.bed': ('床身只能准到这里', 'the bed is the limit'),
    'sense.trtr.error.feed': ('走刀不匀', 'the feed is uneven'),
    'sense.trtr.error.speed': ('刀在颤，轴转得太快', 'the tool chatters, the shaft runs too fast'),
    'sense.trtr.error.spindle': ('主轴在晃', 'the spindle shakes'),
    'sense.trtr.gauge.goes': ('量规过得去', 'passes the gauge'), 'sense.trtr.gauge.stops': ('量规塞不进，机床还不够准', 'the gauge will not go, the tool is not true enough'),
    'tooltip.trtr.gauge.passes': ('量规：合格', 'Gauge: passes'), 'tooltip.trtr.gauge.full': ('量规：还有料，要再切', 'Gauge: metal still to come off'),
    'tooltip.trtr.gauge.under': ('量规：切过头了，配上就旷', 'Gauge: cut too far, it will be loose'), 'tooltip.trtr.gauge.crooked': ('量规：不圆，塞不进', 'Gauge: out of round, it will not go'),
    # how the shaft turns in its bearing
    'tooltip.trtr.fit.bearing': ('轴和轴瓦：%s', 'Shaft in bearing: %s'), 'tooltip.trtr.fit.cylinder': ('气缸：%s', 'Cylinder: %s'),
    'tooltip.trtr.fit.parts': ('按住 Shift 看用了哪些零件', 'Hold Shift for the parts it is made of'),
    'sense.trtr.fit.stuck': ('太紧，转不动，要锉', 'too tight to turn, it wants filing'), 'sense.trtr.fit.tight': ('紧，转快了会发烫', 'tight, it will run hot at speed'),
    'sense.trtr.fit.right': ('转得轻快，不晃', 'turns freely without shake'), 'sense.trtr.fit.loose': ('有点旷', 'a little loose'),
    'sense.trtr.fit.knocking': ('旷得咯噔响', 'loose enough to knock'), 'sense.trtr.fit.worn_out': ('轴瓦磨穿了，要换', 'the bearing is worn out, fit another'),
    'sense.trtr.fit.seized': ('轴抱死了，要锉开', 'seized, it must be filed free'), 'sense.trtr.fit.hot': ('轴承烫得冒烟', 'the bearing is smoking hot'),
    'message.trtr.fit.nothing_to_file': ('这里没有要锉的配合', 'Nothing here wants filing'), 'message.trtr.fit.stop_first': ('先让它停下来', 'Stop it first'),
    'message.trtr.fit.file_easy': ('转得动了，再锉就旷了', 'It turns; more filing would only make it loose'),
    'message.trtr.fit.file_loose': ('旷了的瓦越锉越旷，拿一副新轴瓦来换', 'Filing makes a loose bearing looser: bring a new one'),
    'message.trtr.fit.needs_more': ('这台机器有 %s 副轴瓦，要一起换', 'This machine has %s bearings, and they are changed together'),
    'message.trtr.fit.too_wide': ('这台机器的轴当初照着原来的瓦车细了，这副的孔太大，装上更旷', 'The shaft was turned down to suit the bearing it has; this one is too wide for it and would only shake more'),
    'message.trtr.fit.no_better': ('现在的轴瓦还好，换上这一副也不会更准', 'The bearing in it is sound, and this one is no truer'),
    'message.trtr.fit.not_apart': ('拆不成零件', 'It does not come apart'),
    'message.trtr.steam_engine.leaks': (' · %s', ' · %s'), 'message.trtr.steam_engine.leaks.some': ('活塞边上在漏汽', 'steam leaks past the piston'),
    'message.trtr.steam_engine.leaks.much': ('汽漏掉一大半，气缸不圆', 'half the steam is lost, the cylinder is out of round'),
    'message.trtr.steam_engine.leaks.all': ('汽全从活塞边上跑了，这气缸要镗', 'the steam all goes past the piston: this cylinder wants boring'),
    'message.trtr.engine.no_compression': ('气缸漏气，压不起来', 'No compression: the cylinder leaks'), 'message.trtr.engine.blows_by': ('活塞边上窜气', 'gas blows past the piston'),
    'message.trtr.machine_tool.status': ('%s · 活 %s · 料 %s · 成品 %s · 进度 %s%%', '%s · making %s · stock %s · done %s · progress %s%%'),
    'message.trtr.machine_tool.nothing': ('无', 'nothing'),
    'message.trtr.machine_tool.needs_screw': ('没有丝杠走不了刀：装一根', 'It has no lead screw to feed the tool: fit one'),
})

"""Readings (com.trtr.measure, com.trtr.knowledge.Senses): the names of the quantities, how a device looks and feels when
there is no instrument at hand, and what a dial or a label says. Translations only.

`sense.trtr.*` is what anyone can see, hear or feel; the numbers after it come from an instrument.
"""
from trtr_gen import lang

lang({
    # com.trtr.measure.Quantity
    'quantity.trtr.temperature': ('温度', 'Temperature'), 'quantity.trtr.pressure': ('压力', 'Pressure'),
    'quantity.trtr.level': ('液位', 'Level'), 'quantity.trtr.flow': ('流量', 'Flow'),
    'quantity.trtr.speed': ('转速', 'Speed'), 'quantity.trtr.torque': ('扭矩', 'Torque'),
    'quantity.trtr.power': ('功率', 'Power'), 'quantity.trtr.energy': ('累计能量', 'Energy'),
    'quantity.trtr.voltage': ('电压', 'Voltage'), 'quantity.trtr.current': ('电流', 'Current'),
    'quantity.trtr.frequency': ('频率', 'Frequency'), 'quantity.trtr.mass': ('重量', 'Mass'),
    'quantity.trtr.density': ('比重', 'Density'), 'quantity.trtr.acidity': ('酸碱度', 'Acidity'),
    'quantity.trtr.turbidity': ('浑浊度', 'Turbidity'), 'quantity.trtr.humidity': ('湿度', 'Humidity'),
    'quantity.trtr.radiation': ('剂量率', 'Dose rate'),
    'quantity.trtr.nitrogen': ('氮', 'Nitrogen'), 'quantity.trtr.phosphorus': ('磷', 'Phosphorus'), 'quantity.trtr.potassium': ('钾', 'Potassium'),
    'stamp.trtr.when': ('第 %s 天 %s（%s, %s, %s）', 'Day %s, %s (%s, %s, %s)'),

    # below a dull red heat: what the hand and a drop of water tell
    'sense.trtr.heat.frosted': ('结着霜', 'frosted over'), 'sense.trtr.heat.cold': ('冰手', 'cold to the hand'),
    'sense.trtr.heat.mild': ('不冷不热', 'neither warm nor cold'), 'sense.trtr.heat.warm': ('温手', 'warm to the hand'),
    'sense.trtr.heat.hot': ('手放不住', 'too hot to hold'), 'sense.trtr.heat.steaming': ('冒热气', 'steaming'),
    'sense.trtr.heat.hissing': ('水滴上去滋滋响', 'a drop of water hisses on it'),
    'sense.trtr.heat.dancing': ('水滴成珠乱跑，还没发红', 'water drops dance on it, not yet glowing'),
    # a handful of soil and a look at the leaves (com.trtr.life.SoilSample)
    'sense.trtr.soil.tilth.black': ('土色发黑', 'dark, crumbly soil'), 'sense.trtr.soil.tilth.brown': ('土色褐黄', 'brown soil'),
    'sense.trtr.soil.tilth.pale': ('土色灰白', 'pale, lean soil'),
    'sense.trtr.soil.moisture.wet': ('攥得成团', 'holds together in the fist'), 'sense.trtr.soil.moisture.damp': ('有点潮', 'slightly damp'),
    'sense.trtr.soil.moisture.dry': ('干得起灰', 'dry as dust'),
    'sense.trtr.soil.crust': ('土面上一层白霜，肥料化不开', 'a white crust of fertiliser lies on it'),
    'sense.trtr.soil.leaf.green': ('叶子浓绿', 'the leaves are a deep green'), 'sense.trtr.soil.leaf.yellow': ('老叶发黄', 'the old leaves are yellow'),
    'sense.trtr.soil.leaf.purple': ('叶子暗，泛着紫', 'the leaves are dull and purplish'), 'sense.trtr.soil.leaf.scorched': ('叶边焦枯', 'the leaf edges are scorched'),
    'sense.trtr.soil.leaf.stunted': ('苗矮根短', 'the plants are stunted, their roots short'),
    'sense.trtr.soil.leaf.veined': ('叶子发黄，只有叶脉是绿的', 'the leaves are yellow between green veins'),
    'sense.trtr.water.rusty': ('清得见底，石头上结着黄锈', 'clear to the bottom, with yellow rust on the stones'),
    'sense.trtr.water.barren': ('清得没有水草也没有虫', 'clear, and nothing grows or swims in it'),
    'sense.trtr.water.plain': ('和平常的水一样', 'looks like any other water'),
    'sense.trtr.water.slippery': ('摸着滑腻', 'slippery to the fingers'),

    # steelmaking, puddling, slag: what the furnaceman reads the heat by
    'sense.trtr.bath.empty': ('空池', 'empty'), 'sense.trtr.bath.pasty': ('还没化平', 'not yet melted down'),
    'sense.trtr.bath.rolling': ('滚着大泡', 'boiling hard'), 'sense.trtr.bath.bubbling': ('冒着碎泡', 'bubbling'),
    'sense.trtr.bath.winking': ('零星几个泡', 'a bubble here and there'), 'sense.trtr.bath.flat': ('平得像镜子', 'flat as a mirror'),
    'sense.trtr.puddle.empty': ('空炉', 'empty'), 'sense.trtr.puddle.pasty': ('生铁没化开，搅不动', 'the pig is not melted: it will not stir'),
    'sense.trtr.puddle.waiting': ('化开了，等人搅', 'melted, waiting for the rabble'),
    'sense.trtr.puddle.fluid': ('铁水还稀', 'the iron is still thin'),
    'sense.trtr.puddle.candles': ('沸腾，满池蓝火苗', 'on the boil, blue candles all over'),
    'sense.trtr.puddle.thick': ('发稠了，挑得起亮粒', 'thickening, bright grains on the bar'),
    'sense.trtr.puddle.balled': ('收成一团了，空手取出来', 'come to nature: take it out with an empty hand'),
    'sense.trtr.crucible.empty': ('空坩埚', 'empty pot'), 'sense.trtr.crucible.solid': ('料还是整块的', 'the charge is still in lumps'),
    'sense.trtr.crucible.melting': ('正在熔，还有没化的块', 'melting, lumps still showing'),
    'sense.trtr.crucible.quiet': ('熔平了，液面不冒泡', 'melted flat, no bubbles'),
    'sense.trtr.slag.none': ('还没有渣', 'no slag yet'), 'sense.trtr.slag.glassy': ('渣拉得出长丝，冷了像玻璃（偏酸）', 'slag draws out in long threads and sets like glass (acid)'),
    'sense.trtr.slag.runny': ('渣流得顺', 'slag runs freely'), 'sense.trtr.slag.stony': ('渣丝短，冷了像石头、自己散成粉（偏碱）', 'slag breaks short, sets like stone and falls to powder (basic)'),
    'message.trtr.converter.bath.fluid': ('稀得像水', 'thin as water'), 'message.trtr.converter.bath.skinning': ('面上结皮了：再加冷料就要凝死', 'skinning over: any more cold metal and it freezes'),
    'sense.trtr.scale.clean': ('没有水垢', 'no scale'), 'sense.trtr.scale.thin': ('薄薄一层水垢', 'a thin coat of scale'),
    'sense.trtr.scale.thick': ('水垢结厚了，汽来得慢', 'thick scale, slow to steam'), 'sense.trtr.scale.caked': ('水垢糊死了，快拿稀盐酸洗', 'caked with scale: wash it with dilute acid soon'),

    # electricity
    'sense.trtr.line.dead': ('线上没有电', 'the line is dead'), 'sense.trtr.line.full': ('电够用，灯是亮的', 'plenty of current, the lamps burn bright'),
    'sense.trtr.line.low': ('电压低了，灯发暗', 'the voltage is down, the lamps are dim'),
    'sense.trtr.line.sagging': ('电压塌了，灯丝只有暗红', 'the voltage has collapsed, the filaments barely glow'),
    'sense.trtr.wire.cool': ('导线是凉的', 'the wire is cool'), 'sense.trtr.wire.warm': ('导线温热', 'the wire is warm'),
    'sense.trtr.wire.hot': ('导线烫手', 'the wire is hot'), 'sense.trtr.wire.smoking': ('导线冒烟，快烧断了', 'the wire is smoking, about to burn through'),
    'sense.trtr.machine.still': ('没有转', 'standing still'), 'sense.trtr.machine.idle': ('空转，声音轻', 'turning light'),
    'sense.trtr.machine.dead': ('转得太慢，磁场撑不起来，没有电', 'turning too slowly to hold its field: no current'),
    'sense.trtr.machine.easy': ('带着轻负荷', 'lightly loaded'), 'sense.trtr.machine.working': ('带着重负荷，嗡嗡响', 'humming under a good load'),
    'sense.trtr.machine.straining': ('声音发沉，出到头了', 'labouring, giving all it has'),
    'sense.trtr.cell.still': ('没有动静', 'nothing stirs'), 'sense.trtr.cell.slow': ('极板上稀稀几个泡', 'a few bubbles on the plates'),
    'sense.trtr.cell.steady': ('极板上冒着细泡', 'fine bubbles all over the plates'), 'sense.trtr.cell.full': ('槽面翻着泡，开足了', 'the cell froths: running full'),
    'sense.trtr.pile.fresh': ('锌片发亮，劲头足', 'the zinc is bright: full strength'), 'sense.trtr.pile.filmed': ('铜片上蒙着一层气泡，劲头小了', 'a film of bubbles on the copper: weakening'),
    'sense.trtr.pile.smothered': ('铜片裹满了气泡，歇一会儿再用', 'the copper is smothered in bubbles: rest it'),
    'sense.trtr.battery.resting': ('灌好酸了，歇着', 'filled and at rest'), 'sense.trtr.battery.flat': ('放空了，极板发白', 'flat: the plates have gone white'),
    'sense.trtr.battery.charging': ('正在充，外壳微温：四分之一变成了热', 'charging, the case slightly warm: a quarter goes to heat'),
    'sense.trtr.battery.gassing': ('液面翻着细泡，快充满了', 'the acid is gassing: nearly full'),
    'sense.trtr.battery.giving': ('正在往外放', 'giving current'),
    'sense.trtr.sun.dark': ('没有太阳', 'no sun on it'), 'sense.trtr.sun.dull': ('天阴，只有一点', 'dull: a little'),
    'sense.trtr.sun.slant': ('太阳斜照', 'the sun is low'), 'sense.trtr.sun.full': ('太阳直晒', 'in full sun'),

    # dials and samples
    'message.trtr.sensor.reads': ('%s', '%s'), 'message.trtr.sensor.named': ('%s %s', '%s %s'),
    'instrument.trtr.process_controller': ('调节器', 'Controller'), 'instrument.trtr.programmable_controller': ('可编程控制器', 'Programmable controller'),
    'instrument.trtr.ammeter': ('电流表', 'Ammeter'), 'instrument.trtr.voltmeter': ('电压表', 'Voltmeter'), 'message.trtr.sensor.nothing': ('指针垂着：贴着的那一面没有它量得了的东西', 'The pointer hangs dead: nothing it can read on that side'),
    'message.trtr.sensor.range': ('换了一根弹簧管，满刻度 %s', 'Fitted another tube: full scale %s'),
    'instrument.trtr.float_switch': ('液位浮子', 'Float'), 'instrument.trtr.hydrometer_switch': ('比重计开关', 'Hydrometer switch'),
    'instrument.trtr.pressure_switch': ('压力开关', 'Pressure switch'), 'instrument.trtr.thermo_plug': ('测温塞', 'Thermo plug'),
    'message.trtr.current_relay.over': ('超过了，已经动作', 'over it: tripped'), 'message.trtr.current_relay.under': ('没到', 'below it'),
    'item.trtr.metal_sample': ('钢样', 'Steel Sample'),
    'message.trtr.sample.nothing': ('舀不起来：料没化开，或者剩得太少', 'Nothing to dip: not melted, or too little left'),
    'message.trtr.sample.blowing': ('正在吹风，勺子伸不进去：停了风再取', 'It is blowing: shut the blast off before you dip'),
    'message.trtr.knowledge.below_scale': ('比 %s %s 还低，指针顶到头了', 'Below %s %s: the pointer is against the stop'),
    'message.trtr.knowledge.above_scale': ('比 %s %s 还高，指针顶到头了', 'Above %s %s: the pointer is against the stop'),
    'message.trtr.knowledge.calibrated': ('读到 %s %s，正好是 %s：零点是准的', 'Reads %s %s where it should be %s: the zero is true'),
    'message.trtr.knowledge.calibrating': ('读到 %s %s，该是 %s：零点拨正了', 'Reads %s %s where it should be %s: the zero is set right'),
    'menu.trtr.control.range': ('量程', 'Range'),
    'menu.trtr.control.range_hint': ('换一档满刻度。量程越小分得越细，守得越紧；超出量程指针就顶到头',
                                     'Change the full scale. The smaller the range the finer it reads and the closer it holds; past the end the pointer just stops'),
})
print('Measure translations generated.')

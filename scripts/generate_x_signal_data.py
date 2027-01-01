"""Signals on wires (com.trtr.signal and the instruments of com.trtr.control that hang on them): the instrument wire in
sixteen colours, the transmitter, the impulse sender, the chart recorder, the actuator, the test leads and the torn-off strip.

Recipes, models, loot, tags, translations. Textures: scripts/paint_signal_textures.py.
"""
from model_kit.fire import Model, facing_states
from model_kit.states import FACING_ANY, apply, write_multipart, write_variants
from trtr_gen import block_item_model, block_loot, drops_self, item_model, lang, shaped, shapeless, state_is, tag, unlock, write

WHOLE = [0, 0, 16, 16]
STEEL, BRASS, BLACK, COPPER = 'trim:steel', 'trim:brass', 'trim:black', 'trim:copper'
COLOURS = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan', 'purple', 'blue', 'brown',
           'green', 'red', 'black']

# ---- recipes
# Two spools of thirty metres each, one core out and one back, twisted and sheathed: thirty metres of pair.
shapeless('signal_wire', ['magnet_wire', 'magnet_wire', 'rubber_sheet'], count=30)
unlock('signal_wire', 'magnet_wire')
for colour in COLOURS:
    wire = {'id': 'trtr:signal_wire', 'count': 8}
    if colour != 'gray':  # the sheath as it comes
        wire['components'] = {'minecraft:block_state': {'color': colour}}
    write(f'data/trtr/recipe/signal_wire_{colour}.json', {
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'group': 'signal_wire', 'pattern': ['WWW', 'WDW', 'WWW'],
        'key': {'W': {'item': 'trtr:signal_wire'}, 'D': {'item': f'minecraft:{colour}_dye'}}, 'result': wire})
    unlock(f'signal_wire_{colour}', 'signal_wire')
# Two wires feed it and carry its signal at once, so it has to live on less than 4 mA: no heated filament can, transistors do.
shaped('transmitter', ['BAB', 'TRT', ' I '],
       {'B': 'brass_fitting', 'A': 'ammeter', 'T': 'alloy_transistor', 'R': 'resistor', 'I': 'iron_plate'})
unlock('transmitter', 'alloy_transistor')
shaped('impulse_sender', ['BCB', ' R ', ' I '], {'B': 'brass_fitting', 'C': 'minecraft:clock', 'R': 'relay', 'I': 'iron_plate'})
unlock('impulse_sender', 'relay')
shaped('chart_recorder', ['IAI', 'PCP', 'IFI'],
       {'I': 'iron_plate', 'A': 'ammeter', 'P': 'minecraft:paper', 'C': 'minecraft:clock', 'F': 'machine_frame'})
unlock('chart_recorder', 'ammeter')
shaped('positioner', ['WRW', 'IBI', 'IFI'], {'W': 'magnet_wire', 'R': 'relay', 'B': 'bearing', 'I': 'iron_plate', 'F': 'machine_frame'})
unlock('positioner', 'relay')
shaped('test_leads', [' A ', 'RCD', 'W W'], {'A': 'ammeter', 'R': 'resistor', 'C': 'brass_fitting', 'D': 'dry_cell', 'W': 'signal_wire'})
unlock('test_leads', 'signal_wire')

# ---- the wire: a sheath in its own colour, one arm for each side it goes to


def tinted(model):
    for element in model.elements:
        for face in element['faces'].values():
            face['tintindex'] = 0
    return model


core = tinted(Model('signal/wire').box(6.5, 6.5, 6.5, 9.5, 9.5, 9.5, 'signal/wire'))
core.write('signal_wire_core')
arm = tinted(Model('signal/wire').box(6.75, 6.75, 0, 9.25, 9.25, 6.5, 'signal/wire', hide='s'))
arm.write('signal_wire_arm')
whole = Model('signal/wire')  # a coil of it, for the hand
for turn in (4, 7.5, 11):
    whole.tube('y', 8, 8, 6.5, 2, turn - 1.5, turn + 1.5, 'signal/wire')
tinted(whole)
whole.box(6.75, 2, 1, 9.25, 13, 2, 'trim:leather')
whole.write('signal_wire')
write_multipart('signal_wire', [(apply('signal_wire_core'), None)] + [(apply('signal_wire_arm', **turn), {side: 'true'}) for side, turn in FACING_ANY.items()])
block_item_model('signal_wire')
# Undyed wire comes up as it was crafted, with no colour written on it, or it would not stack with the rest.
block_loot('signal_wire', [{'rolls': 1, 'entries': [{'type': 'minecraft:alternatives', 'children': [
    {'type': 'minecraft:item', 'name': 'trtr:signal_wire', 'conditions': [state_is('signal_wire', color='gray')]},
    {'type': 'minecraft:item', 'name': 'trtr:signal_wire', 'functions': [
        {'function': 'minecraft:copy_state', 'block': 'trtr:signal_wire', 'properties': ['color']}]}]}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}])

# ---- screwed into the plant: modelled with the plant to the north, the wire leaving to the south


def transmitter():
    model = Model('signal/case')
    model.cyl('z', 8, 8, 2, 0, 3, BRASS, ends='').cyl('z', 8, 8, 3, 1, 2, BRASS)  # the stem and its hexagon
    model.cyl('z', 8, 8, 5, 3, 11, 'signal/case', cap='signal/case')
    for side in 'neswud':
        if side not in 'ns':
            at = {'e': (13, 5, 4.5, 13.3, 11, 10), 'w': (2.7, 5, 4.5, 3, 11, 10), 'u': (5, 13, 4.5, 11, 13.3, 10), 'd': (5, 2.7, 4.5, 11, 3, 10)}[side]
            model.box(*at, 'signal/case', **{side: ('signal/dial', WHOLE)})
    model.cyl('z', 8, 8, 2, 11, 12, BLACK)  # the gland
    return model


def impulse_sender(on):
    model = Model('signal/case')
    model.cyl('z', 8, 8, 2, 0, 3, BRASS, ends='')
    model.box(3.5, 3.5, 3, 12.5, 12.5, 10, 'signal/case')
    for side, at in {'e': (12.5, 4.5, 3.5, 12.8, 11.5, 9.5), 'w': (3.2, 4.5, 3.5, 3.5, 11.5, 9.5)}.items():
        model.box(*at, BRASS, **{side: ('signal/clockwork', WHOLE)})
    # the contact on top: a brass spring over a stud, touching when it is closed
    model.box(7, 12.5, 4, 9, 13.25, 5.5, BLACK, hide='d').box(7.5, 13.25 if on else 13.75, 4.5, 8.5, 13.6 if on else 14.1, 9, COPPER)
    model.box(7.4, 12.5, 7.8, 8.6, 13.25, 9, BRASS, hide='d')
    model.cyl('z', 8, 8, 2, 10, 12, BLACK)
    return model


transmitter().write('transmitter')
for on in (False, True):
    impulse_sender(on).write('impulse_sender' + '_closed' * on)
write_variants('transmitter', {f'facing={side},powered={on}': apply('transmitter', **turn) for side, turn in FACING_ANY.items() for on in ('false', 'true')})
write_variants('impulse_sender', {f'facing={side},powered={on}': apply('impulse_sender' + '_closed' * (on == 'true'), **turn)
                                  for side, turn in FACING_ANY.items() for on in ('false', 'true')})


# ---- the cabinets


def recorder(on):
    model = Model('circuit/cabinet_side')
    model.box(0, 0, 1, 16, 16, 16, 'circuit/cabinet_side', n='fire/boiler_plate', u='circuit/cabinet_top', d='circuit/cabinet_top')
    model.box(0.75, 0.75, 0.25, 15.25, 15.25, 1, 'circuit/cabinet_side', hide='s', n=('signal/recorder_front' + '_on' * on, WHOLE))
    for y in (2.5, 12.25):
        model.box(0.5, y, 0, 1.25, y + 1.75, 0.75, STEEL)
    model.box(3, 2, -0.75, 13, 3, 0.25, BLACK)  # the bar the paper is torn off against
    return model


def positioner(on):
    """The valve is behind it, to the south: the screw goes through the back to turn it."""
    model = Model('signal/case')
    model.box(2, 0, 2, 14, 1.5, 14, 'fire/boiler_plate')
    model.box(3, 1.5, 3, 13, 9, 12, 'signal/case', n=('signal/positioner_front', WHOLE))
    model.cyl('x', 11.5, 7.5, 2.5, 3.5, 12.5, 'trim:paint', cap=STEEL)  # the motor across the top
    model.cyl('z', 8, 6, 1.5, 12, 16, STEEL).cyl('z', 8, 6, 2.5, 12.5, 14, BRASS)
    model.box(7, 9, 4, 9, 14, 6, BLACK, hide='d')
    model.box(6.5, 2.5, 2.25, 9.5, 3.25, 3, 'trim:ember' if on else BLACK, glow=on)
    return model


for name, build in (('chart_recorder', recorder), ('positioner', positioner)):
    for on in (False, True):
        build(on).write(name + '_running' * on)
    facing_states(name, {'running=false': name, 'running=true': f'{name}_running'})
for name in ('transmitter', 'impulse_sender', 'chart_recorder', 'positioner'):
    block_item_model(name)
    drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in ('transmitter', 'impulse_sender', 'chart_recorder', 'positioner')], 'minecraft')
tag('item', 'settler/not_tradeable', ['trtr:chart_strip'])  # worth something only to whoever wants to know what happened there
item_model('test_leads')
item_model('chart_strip')

# ---- translations
lang({
    'block.trtr.signal_wire': ('仪表线', 'Instrument Wire'),
    'tooltip.trtr.signal_wire': ('一格一格接；同色的才相连，几路线可以并排走。别拖在牛马车辆走的地上，别挨着明火',
                                 'Laid block by block; only the same colour joins, so several lines can run side by side. Keep it off ground that '
                                 'cattle and carts use, and away from open fire'),
    'block.trtr.transmitter': ('变送器', 'Transmitter'),
    'tooltip.trtr.transmitter': ('旋在设备上量一个数，变成 4～20 mA 从背面送上仪表线；电从收信号的那台表来',
                                 'Screwed into the plant; sends what it measures down instrument wire from its back as 4-20 mA. Its power '
                                 'comes from the instrument at the other end'),
    'block.trtr.impulse_sender': ('发讯器', 'Impulse Sender'),
    'tooltip.trtr.impulse_sender': ('旋在设备上，用触点一通一断报数；触点接仪表线、红石、电报机、无线电发射机都行，走多远也不走样',
                                    'Screwed into the plant; tells what it measures by opening and closing a contact, over instrument wire, redstone, a '
                                    'telegraph or a radio transmitter: no distance distorts it'),
    'block.trtr.chart_recorder': ('长图记录仪', 'Chart Recorder'),
    'tooltip.trtr.chart_recorder': ('背面来什么画什么：贴着设备、接仪表线、听触点；柜顶再送出 4～20 mA；柜底进线，8 W。拿一张纸右键，换下画好的那张',
                                    'Draws whatever comes in at the back: the plant itself, an instrument wire, or a contact; gives it out again at the top '
                                    'as 4-20 mA; the supply comes in at the bottom; 8 W. Use paper on it to take off the strip it has drawn'),
    'block.trtr.positioner': ('电动执行机构', 'Actuator'),
    'tooltip.trtr.positioner': ('背面顶着手轮阀、汽门、油门或风门，按柜顶或正面仪表线上的信号把它停在任意开度；没接线就听红石强度；柜底进线，走动时 60 W',
                                'Its back against a hand valve, an engine throttle or a damper, it sets it to any opening the instrument wire at its top '
                                'or front asks for; without a wire it follows redstone strength; the supply comes in at the bottom; 60 W while it moves'),
    'item.trtr.test_leads': ('万用表', 'Test Leads'),
    'tooltip.trtr.test_leads': ('搭在仪表线、端子、导线上读伏数和电流。蹲下点一格仪表线夹上蜂鸣器，再点别处，同一路线就响；蹲下点变送器，对零点',
                                'Touch wire or terminals to read volts and current. Sneak-use on an instrument wire to clip the buzzer there, then touch '
                                'other places: the same line rings. Sneak-use on a transmitter to set its zero'),
    'tooltip.trtr.test_leads.clipped': ('蜂鸣器夹在 (%s, %s, %s)', 'Buzzer clipped at (%s, %s, %s)'),
    'item.trtr.chart_strip': ('记录纸', 'Chart Strip'),
    'tooltip.trtr.chart_strip': ('右键摊开；两手各拿一张，叠起来对着看', 'Use to spread it out; hold one in each hand to lay one over the other'),
    'tooltip.trtr.chart_strip.scale': ('%s，刻度 %s–%s %s', '%s, scale %s-%s %s'),
    'tooltip.trtr.chart_strip.between': ('画到过 %s～%s', 'Went between %s and %s'),
    'tooltip.trtr.chart_strip.torn': ('%s，撕下', '%s, torn off'),
    'instrument.trtr.test_leads': ('万用表', 'Test leads'), 'instrument.trtr.chart_recorder': ('记录仪', 'Recorder'),

    # the test leads
    'message.trtr.test_leads.clipped': ('蜂鸣器夹好了：再拿表笔去碰别处', 'The buzzer is clipped on: now touch other places with the lead'),
    'message.trtr.test_leads.unclipped': ('蜂鸣器取下来了', 'The buzzer is off'),
    'message.trtr.test_leads.rings': ('响（%s Ω）', 'rings (%s Ω)'), 'message.trtr.test_leads.silent': ('不响', 'silent'),
    'side.trtr.up': ('顶上', 'Top'), 'side.trtr.down': ('底下', 'Bottom'), 'side.trtr.north': ('北面', 'North'), 'side.trtr.south': ('南面', 'South'),
    'side.trtr.east': ('东面', 'East'), 'side.trtr.west': ('西面', 'West'),

    # what the instruments say
    'message.trtr.signal.below_zero': ('表针掉到零以下：线上只有 %s mA', 'The needle is below zero: only %s mA on the line'),
    'message.trtr.signal.pinned': ('表针顶死在头上：线上有 %s mA', 'The needle is against the top stop: %s mA on the line'),
    'message.trtr.control.by_wire': ('柜顶接着仪表线，开度走电流：%s mA。继电器歇着', 'A wire is on the top terminal: the opening goes out as %s mA, the relay rests'),
    'message.trtr.transmitter.pointing': ('%s指着 %s', '%s stands at %s'),
    'message.trtr.transmitter.broken': ('测头坏了：超过量程太多，撑的时间太长。换一只黄铜配件，量程选大一档',
                                        'The element is gone: too far over its range for too long. Put in a new brass fitting and choose a larger range'),
    'message.trtr.transmitter.element_good': ('测头是好的，不用换', 'The element is sound: no need to change it'),
    'message.trtr.transmitter.element_new': ('换上了新测头', 'A new element is in'),
    'message.trtr.transmitter.no_supply': ('线上没有电：收信号的那台表没开、没接，或者线断了', 'No supply on the line: the instrument at the other end is off or not connected, or the wire is broken'),
    'message.trtr.transmitter.sending': ('正往线上送 %s mA', 'Sending %s mA down the line'),
    'message.trtr.transmitter.scale': ('刻度 %s，收信号的那一头要拨到同一档', 'Scale %s; the instrument at the other end must be set to the same'),
    'message.trtr.transmitter.cannot_compare': ('这会儿对不了：那里读不到，或者超出了手上仪器的量程', 'Cannot compare now: nothing to read there, or outside the range of what you hold'),
    'message.trtr.transmitter.compared': ('手上的仪器读 %s，变送器读 %s %s：照手上的拨正了', 'Yours reads %s, the transmitter %s %s: set to agree with yours'),
    'message.trtr.transmitter.no_zero': ('%s的刻度不从零起，没有现成的零点：拿手上的温度计或高温计点它来对', 'The %s scale does not start at zero: use a thermometer or pyrometer on it to compare'),
    'message.trtr.transmitter.trimmed': ('隔开设备放到零点，原来送 %s mA，拧到了 4.00 mA', 'Shut off from the plant and vented to zero it sent %s mA; now set to 4.00 mA'),
    'message.trtr.impulse.cycle': ('每 %s 秒合一次，合得越久读数越大', 'Closes once every %s s; the longer it stays closed the higher the reading'),
    'message.trtr.impulse.each': ('每过 %s 合一下', 'Closes once for every %s'),
    'message.trtr.impulse.behind': ('来得太快，触点跟不上，还欠 %s 下：换大一档量程', 'Coming too fast for the contact, %s behind: choose a larger range'),
    'message.trtr.recorder.no_contact': ('触点没有动静：线断了，那头停了，或者两头的制式不一样', 'No contact coming in: the line is broken, the sender has stopped, or the two are set to different systems'),
    'message.trtr.recorder.total': ('累计 %s：来了 %s 下，一下算 %s', 'Total %s: %s pulses, %s each'),
    'message.trtr.chart.needs_paper': ('身上没有白纸可换', 'You have no blank paper to put in'),
    'message.trtr.chart.nothing_yet': ('纸上还什么都没有', 'There is nothing on the paper yet'),
    'message.trtr.positioner.nothing': ('背面顶着的东西没有开度可拨', 'There is nothing behind it that can be set to an opening'),
    'message.trtr.positioner.governed': ('那台机器装了调速器，汽门归调速器管', 'That engine has a governor, and the governor has the throttle'),
    'message.trtr.positioner.at': ('停在 %s%%', 'Stands at %s%%'),
    'message.trtr.positioner.told': ('信号 %s mA，要 %s%%', 'The signal is %s mA: %s%% wanted'),
    'message.trtr.positioner.lost': ('信号没了（%s mA），照断线的规矩办', 'The signal is gone (%s mA): doing what it is set to do then'),
    'message.trtr.positioner.redstone': ('没接仪表线，听红石：强度 %s', 'No instrument wire: following redstone, strength %s'),
    'message.trtr.positioner.no_power': ('没有电，停在原处', 'No power: it stays where it is'),
    'message.trtr.valve.at': ('阀开 %s%%', 'Valve %s%% open'),

    # the panels
    'menu.trtr.control.feed': ('信号制式', 'Kind of signal'),
    'menu.trtr.control.feed_hint': ('左起：读数、触点合多久、触点合几下。后两样要和发讯器拨成一样', 'From the left: a reading, how long a contact stays closed, how often it closes. The last two must match the impulse sender'),
    'menu.trtr.control.impulse': ('触点制式', 'What the contact tells'),
    'menu.trtr.control.impulse_hint': ('左边：合多久是读数。右边：过一份合一下，只有流量、功率、转速数得起来', 'Left: how long it stays closed is the reading. Right: one closing for each portion; only flow, power and speed add up'),
    'menu.trtr.control.pace': ('走纸快慢', 'Paper speed'), 'menu.trtr.control.pace_hint': ('左边走得快，看得细；右边走得慢，一张管得久。换一档就换一张白纸', 'Fast on the left for detail, slow on the right to cover a longer time. Changing it starts a fresh sheet'),
    'menu.trtr.control.counter': ('计数器', 'Counter'), 'menu.trtr.control.counter_hint': ('数触点的时候是累计，别的时候是此刻的读数', 'The running total while it counts a contact, otherwise the reading now'),
    'menu.trtr.control.zero_total': ('归零按钮', 'Zero button'), 'menu.trtr.control.zero_total_hint': ('把数过的都清掉，从头数', 'Forgets what has been counted and starts again'),
    'menu.trtr.control.line': ('线上的电流', 'Current on the line'), 'menu.trtr.control.line_hint': ('绿的一段是读数。比 4 mA 小是断了线或者短了路，红的一段是测头坏了', 'The green part is a reading. Under 4 mA the line is broken or shorted; the red part means the element has failed'),
    'menu.trtr.control.contact': ('发讯触点', 'Sending contact'), 'menu.trtr.control.contact_hint': ('合上的时候，线另一头的触点也算合上', 'While it is closed, whatever listens at the far end of the wire sees it closed'),
    'menu.trtr.control.gate': ('阀的开度', 'The opening'), 'menu.trtr.control.gate_hint': ('红虚线是信号要的开度。闸板走完全程要好一会儿', 'The red dashes are the opening asked for. The gate takes a while to travel the whole way'),
    'menu.trtr.control.failing': ('断线以后怎么办', 'When the signal is lost'), 'menu.trtr.control.failing_hint': ('左起：停在原处、关死、全开。想想这只阀是开着危险还是关着危险', 'From the left: stay put, shut, open wide. Think whether this valve is dangerous open or shut'),
    'menu.trtr.chart.minutes': ('%s 分钟', '%s minutes'), 'menu.trtr.chart.hours': ('%s 小时', '%s hours'),
    'sense.trtr.battery.strained': ('拖得太狠：瓶壁发热，再大的电流也给不出了', 'pulled too hard: the jars run warm and will give no more'),
})
print('Signal data generated.')

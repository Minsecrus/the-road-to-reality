"""The control wall (com.trtr.control.WallBlock: meter, lamp, button, hand station, event recorder, mimic panel), the auxiliary relay, and the
protection gear that goes with it (com.trtr.electric: leakage relay, earth electrode, insulation tester).

Recipes, models, loot, tags, translations. Textures: scripts/paint_wall_textures.py.
"""
from model_kit.fire import Model, facing_states
from model_kit.states import FACING_FLAT, apply, write_multipart, write_variants
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, tag, unlock

WHOLE = [0, 0, 16, 16]
BRASS, BLACK, STEEL, COPPER = 'trim:brass', 'trim:black', 'trim:steel', 'trim:copper'
SIDE = 'control/wall_side'
TINTS = ['red', 'yellow', 'green', 'blue', 'white']
PANELS = ['wall_meter', 'signal_lamp', 'wall_button', 'hand_station', 'event_recorder', 'mimic_panel']

# ---- recipes: a panel is four plates bent into a box, with what the instrument makers sell behind it
for name, heart in {'wall_meter': ('ammeter', 'brass_fitting'), 'signal_lamp': ('minecraft:glass_pane', 'incandescent_lamp'), 'wall_button': ('#minecraft:buttons', 'brass_fitting'),
                    'hand_station': ('slider_coil', 'triode'), 'mimic_panel': ('iron_plate', 'minecraft:white_dye')}.items():
    shaped(name, ['IAI', 'IBI'], {'I': 'iron_plate', 'A': heart[0], 'B': heart[1]}, count={'mimic_panel': 4}.get(name, 1))
unlock('wall_meter', 'ammeter')
for name in ('signal_lamp', 'wall_button', 'hand_station', 'mimic_panel'):
    unlock(name, 'wall_meter')
# The first of them had to remember what went before the trouble, and that took stores made of chips.
shaped('event_recorder', ['ICI', 'PKP', 'IFI'], {'I': 'iron_plate', 'C': 'integrated_circuit', 'P': 'minecraft:paper', 'K': 'minecraft:clock', 'F': 'machine_frame'})
unlock('event_recorder', 'integrated_circuit')
shaped('auxiliary_relay', ['G', 'R', 'I'], {'G': 'minecraft:glass_pane', 'R': 'relay', 'I': 'iron_plate'})
unlock('auxiliary_relay', 'relay')
# Both wires of the circuit through one ring of sheet, and a fine winding on it that feels only the difference.
shaped('leakage_relay', ['IWI', 'WRW', 'IWI'], {'I': 'iron_plate', 'W': 'magnet_wire', 'R': 'relay'})
unlock('leakage_relay', 'relay')
shaped('earth_electrode', ['W', 'C', 'I'], {'W': 'overhead_wire', 'C': 'minecraft:copper_ingot', 'I': 'minecraft:iron_ingot'})
unlock('earth_electrode', 'overhead_wire')
# A tuned reed or a potential coil to feel the line, a clockwork to wait, and a contactor for the two of them to work.
shaped('load_switch', ['GKG', 'RCR', 'III'], {'G': 'minecraft:glass_pane', 'K': 'minecraft:clock', 'R': 'relay', 'C': 'contactor', 'I': 'iron_plate'})
unlock('load_switch', 'relay')
# Thomson's meter, 1889: a little motor that the current itself turns, geared to a counter.
shaped('energy_meter', ['GGG', 'WMW', 'PRP'], {'G': 'minecraft:glass', 'W': 'overhead_wire', 'M': 'cut_gear', 'P': '#minecraft:planks', 'R': '#trtr:insulators'})
unlock('energy_meter', 'ammeter')
# A hand-cranked magneto and a moving-coil meter in one wooden box.
shaped('insulation_tester', ['PAP', 'WGW', 'PBP'], {'P': '#minecraft:planks', 'A': 'ammeter', 'W': 'overhead_wire', 'G': 'cut_gear', 'B': 'wrought_iron_bar'})
unlock('insulation_tester', 'ammeter')


# ---- the panels: a shallow steel box, its face to the north
def panel(face):
    model = Model(SIDE)
    model.box(0, 0, 0.5, 16, 16, 16, SIDE, n='fire/boiler_plate')
    model.box(0.25, 0.25, 0, 15.75, 15.75, 0.5, SIDE, hide='s', n=(f'control/{face}', WHOLE))
    return model


for look in ('dark', 'lit', 'flashing'):
    panel(f'wall_meter_{look}').write(f'wall_meter_{look}')
facing_states('wall_meter', {f'look={look}': f'wall_meter_{look}' for look in ('dark', 'lit', 'flashing')})
for tint in TINTS:
    for look, glass in (('dark', f'lens_{tint}'), ('lit', f'lens_{tint}_lit'), ('flashing', f'lens_{tint}_flashing')):
        model = panel('wall_lamp')
        model.cyl('z', 8, 9.5, 3.5, -1.5, 0.25, f'control/{glass}', cap=f'control/{glass}', ends='a', fit=True, glow=look != 'dark')
        model.write(f'signal_lamp_{tint}_{look}')
    for down in (False, True):
        model = panel('wall_button')
        model.cyl('z', 8, 9.5, 2.75, -0.6 if down else -1.75, 0.25, f'control/lens_{tint}', cap=f'control/lens_{tint}_lit', ends='a', fit=True)
        model.write(f'wall_button_{tint}' + '_in' * down)
facing_states('signal_lamp', {f'look={look},tint={tint}': f'signal_lamp_{tint}_{look}' for tint in TINTS for look in ('dark', 'lit', 'flashing')})
facing_states('wall_button', {f'powered={str(down).lower()},tint={tint}': f'wall_button_{tint}' + '_in' * down for tint in TINTS for down in (False, True)})
panel('wall_setter').write('hand_station')
facing_states('hand_station', {'': 'hand_station'})
panel('event_recorder').write('event_recorder')
facing_states('event_recorder', {'': 'event_recorder'})
# The mimic: enamelled strip screwed on, from the middle to whichever edge it is wanted.
panel('mimic_panel').write('mimic_panel')
arms = {'up': (7, 9, 9, 16), 'down': (7, 0, 9, 7), 'left': (9, 7, 16, 9), 'right': (0, 7, 7, 9)}  # seen from the north the viewer's left is east
for name, (x0, y0, x1, y1) in arms.items():
    Model(SIDE).box(x0, y0, -0.25, x1, y1, 0.25, 'trim:copper', hide='s').write(f'mimic_panel_{name}')
Model(SIDE).box(7, 7, -0.3, 9, 9, 0.25, 'trim:copper', hide='s').write('mimic_panel_joint')
parts = []
for side, turn in FACING_FLAT.items():
    parts.append((apply('mimic_panel', **turn), {'facing': side}))
    parts.append((apply('mimic_panel_joint', **turn), {'AND': [{'facing': side}, {'OR': [{name: 'true'} for name in arms]}]}))
    parts += [(apply(f'mimic_panel_{name}', **turn), {'facing': side, name: 'true'}) for name in arms]
write_multipart('mimic_panel', parts)
for name, shown in {'wall_meter': 'wall_meter_dark', 'signal_lamp': 'signal_lamp_red_lit', 'wall_button': 'wall_button_green', 'hand_station': None, 'event_recorder': None}.items():
    block_item_model(name, shown)
whole = panel('mimic_panel')  # for the hand: with its strip across
whole.box(0, 7, -0.25, 16, 9, 0.25, 'trim:copper', hide='s')
whole.write('mimic_panel_item')
block_item_model('mimic_panel', 'mimic_panel_item')


# ---- the auxiliary relay: coil terminals behind (south), the cover, two terminals on top
def auxiliary_relay(pulled):
    model = Model('control/relay_case')
    model.box(2, 0, 2, 14, 1.5, 14, 'fire/boiler_plate')
    model.box(3, 1.5, 3, 13, 10.5, 13, 'control/relay_case', u='trim:black', **{side: ('control/relay_case', WHOLE) for side in 'nsew'})
    for x in (5, 9.5):
        model.box(x, 10.5, 7, x + 1.5, 12, 9, BRASS, hide='d')
        model.box(x, 2, 13, x + 1.5, 4, 14, BRASS, hide='n')
    model.box(7, 2, 2, 9, 4, 3, 'trim:ember' if pulled else BLACK, hide='s', glow=pulled)
    return model


for pulled in (False, True):
    auxiliary_relay(pulled).write('auxiliary_relay' + '_pulled' * pulled)
facing_states('auxiliary_relay', {f'powered={str(pulled).lower()}': 'auxiliary_relay' + '_pulled' * pulled for pulled in (False, True)})
block_item_model('auxiliary_relay')

# ---- the leakage relay: in the outline of the meters, the ring core facing out
model = Model('control/leak_core')
model.box(1, 0, 3, 15, 2, 14, 'current_relay').box(2, 2, 11, 14, 14, 13.5, 'current_relay')
model.tube('z', 8, 8, 5.5, 1.75, 4.5, 11, 'relay_coil', rim='relay_coil')
for x in (6.5, 8.5):
    model.box(x, 7.4, 2, x + 1, 8.6, 11, 'trim:copper', hide='s')
model.box(3, 13.25, 9, 13, 14.25, 12, BLACK)
model.write('leakage_relay')
facing_states('leakage_relay', {'': 'leakage_relay'})
block_item_model('leakage_relay')

# ---- the load switch: dial on the face, lugs at either hand, the blade on top lying in its jaws or standing open
def load_switch(opened):
    model = Model(SIDE)
    model.box(1, 0, 1, 15, 11, 15, SIDE, n=('control/load_switch', WHOLE))
    for x0, x1 in ((0, 1), (15, 16)):
        model.box(x0, 4, 6, x1, 8, 10, COPPER, hide='e' if x0 == 0 else 'w')
    for x in (3, 11.5):  # the jaws
        model.box(x, 11, 6.5, x + 1.5, 13.5, 7.25, BRASS, hide='d').box(x, 11, 8.75, x + 1.5, 13.5, 9.5, BRASS, hide='d')
    model.box(2.5, 12, 7.3, 13.5, 12.8, 8.7, COPPER, rot=('z', -22.5, (12.5, 12.4, 8)) if opened else None)
    model.box(7, 11, 6.25, 9, 11.75, 9.75, BLACK, hide='d')
    return model


for opened in (False, True):
    load_switch(opened).write('load_switch' + '_open' * opened)
facing_states('load_switch', {f'open={str(opened).lower()}': 'load_switch' + '_open' * opened for opened in (False, True)})
block_item_model('load_switch')

# ---- the energy meter: a glazed case on a board, both lines through it
model = Model('current_relay')
model.box(1, 0, 3, 15, 2, 14, 'current_relay').box(2, 2, 11, 14, 14, 13.5, 'current_relay')
model.box(3, 2, 5, 13, 13.5, 11, 'trim:black', n=('control/energy_meter', WHOLE))
for x in (0, 14):
    model.box(x, 7, 8, x + 2, 9, 10, COPPER)
model.write('energy_meter')
facing_states('energy_meter', {'': 'energy_meter'})
block_item_model('energy_meter')

# ---- the earth electrode: what shows of it above the ground, the clamp and the strap
model = Model('fire/copper')
model.cyl('y', 8, 8, 1, 0, 9, 'fire/copper', cap=STEEL)
model.box(5.75, 5.5, 6.25, 10.25, 7.5, 9.75, BRASS).box(4.75, 6, 7.25, 5.75, 7, 8.75, STEEL)
model.box(7.25, 0, 9.75, 8.75, 6.5, 10.25, 'trim:copper').box(7.25, 0, 10.25, 8.75, 0.5, 11, 'trim:copper')
model.write('earth_electrode')
facing_states('earth_electrode', {'': 'earth_electrode'})
block_item_model('earth_electrode')
item_model('insulation_tester')

ALL = PANELS + ['auxiliary_relay', 'leakage_relay', 'earth_electrode', 'load_switch', 'energy_meter']
for name in ALL:
    drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in ALL], 'minecraft')

# ---- translations
lang({
    'block.trtr.wall_meter': ('屏装表头', 'Panel Meter'),
    'tooltip.trtr.wall_meter': ('控制屏上的一块。屏后接变送器来的仪表线，指针跟着走；点开拨两只红针，越过去就报警，顶上的触点也合上',
                                'One panel of a control wall. An instrument wire from a transmitter goes in at the back and the needle follows. Open it to set two red '
                                'pointers: past either it gives the alarm and closes the contact on top'),
    'block.trtr.signal_lamp': ('信号灯', 'Signal Lamp'),
    'tooltip.trtr.signal_lamp': ('屏后的触点合上就亮。拿染料换颜色：红、黄是报警灯，同一面屏上先亮的那盏闪；绿、蓝、白只说通没通。按一下算看过',
                                 'Lights when the contact behind it closes. Dye it: red and yellow are alarms, and of all on one wall the first to go flashes; green, blue and '
                                 'white only tell what is on. Press it to say you have seen it'),
    'block.trtr.wall_button': ('控制按钮', 'Panel Button'),
    'tooltip.trtr.wall_button': ('按下去，屏后那条仪表线上的触点就合上，接触器吸合、断路器跳闸。蹲下点它，换成按一下锁住的那种',
                                 'Pressed, it closes a contact on the instrument wire behind it: contactors pull in, breakers trip. Sneak-use changes it to the kind that locks'),
    'block.trtr.hand_station': ('手操器', 'Hand Station'),
    'tooltip.trtr.hand_station': ('点刻度的哪里，就往屏后的线上送多少：下头 4 mA，上头 20 mA。执行机构、控制棒传动都听它',
                                  'Click the scale where you want it and it sends that down the wire behind: 4 mA at the bottom, 20 at the top. Actuators and rod drives follow it'),
    'block.trtr.event_recorder': ('事件记录仪', 'Event Recorder'),
    'tooltip.trtr.event_recorder': ('装进控制屏，屏上每只表、每盏灯它都记着。停了机来看：谁先动的，后面的各晚几秒',
                                    'Set into a control wall it keeps every meter and lamp on it. After a shutdown it shows which moved first and how long after it the others came'),
    'block.trtr.mimic_panel': ('模拟屏', 'Mimic Panel'),
    'tooltip.trtr.mimic_panel': ('画线路图的屏面。点哪一边，哪一边就接出一段线', 'The panel the diagram is laid out on. Click towards an edge to run a strip to it'),
    'block.trtr.auxiliary_relay': ('中间继电器', 'Auxiliary Relay'),
    'tooltip.trtr.auxiliary_relay': ('背后来红石，或者仪表线那头的触点合上，它就吸合：正面送红石，顶上的触点接仪表线。浮子、压力开关靠它把消息送上仪表线',
                                     'Pulls in on redstone at its back, or a contact closing on an instrument wire there; gives redstone at the front and a contact on top. It is '
                                     'how a float or a pressure switch gets on to an instrument wire'),
    'block.trtr.leakage_relay': ('漏电继电器', 'Earth Leakage Relay'),
    'tooltip.trtr.leakage_relay': ('串进电路：来去的电流差出整定那么多，就是漏到地里去了，输出红石 15。要先打接地极，漏的电才有路走。蹲下空手换档',
                                   'In the circuit: when what goes out and what comes back differ by its setting, the rest is going to earth, and it gives redstone 15. An earth '
                                   'electrode has to be in first, or the leak has nowhere to go. Sneak-use with an empty hand changes the setting'),
    'block.trtr.earth_electrode': ('接地极', 'Earth Electrode'),
    'tooltip.trtr.earth_electrode': ('打进土里，挨着导线：这张网上的机器外壳就都接了地，漏了电不咬人。湿黏土最好，干沙、石头上不管用，几根并起来更好',
                                     'Driven into the ground beside a wire it earths the frame of every machine on that net, and a leak no longer bites. Wet clay is best, dry sand '
                                     'and rock are no use, and several together are better'),
    'block.trtr.load_switch': ('减载开关', 'Load Switch'),
    'tooltip.trtr.load_switch': ('串在一路负载前头，电从左右两头走。电不够了按整定的先后断开，电够了等够时间再合上。点开挑一级用户还是三级用户；蹲下空手直接扳。顶上的触点断开时合上，'
                                 '背面接仪表线，那头按着就不让合',
                                 'In front of one load, the line in at one hand and out at the other. When there is not enough to go round it lets go in its turn, and when there is it waits its time and comes back. Open it to choose the grade; '
                                 'sneak-use throws it by hand. The contact on top closes when it is open; an instrument wire at the back holds it off'),
    'message.trtr.load_switch.closed': ('合着，%s', 'Closed, %s'), 'message.trtr.load_switch.held': ('有人在远处按着不让合，%s', 'Held off from elsewhere, %s'),
    'message.trtr.load_switch.off': ('拉开了，%s', 'Thrown off, %s'), 'message.trtr.load_switch.waits_for_hand': ('断了，等人来合，%s', 'Open until somebody closes it, %s'),
    'message.trtr.load_switch.counting': ('够了，再站稳 %2$s 秒就合（%1$s）', 'Enough again: closes in %2$s s if it lasts (%1$s)'), 'message.trtr.load_switch.waiting': ('断着，等电够（%s）', 'Open, waiting for there to be enough (%s)'),
    'message.trtr.flag.shed': ('电不够，先让出来', 'not enough to go round'),
    'menu.trtr.control.thresholds': ('断和合的两只针', 'The two pointers'), 'menu.trtr.control.thresholds_hint': ('黑针掉过红针就断，回到绿针上面、站够时间才合。交流看频率，直流看电压', 'Past the red one it opens; above the green one, and staying there long enough, it closes again. Frequency on alternating current, volts on direct'),
    'menu.trtr.control.grade': ('几级用户', 'Grade'),
    'menu.trtr.control.grade.first': ('一级 · 死保', 'First: to the last'), 'menu.trtr.control.grade.second': ('二级 · 要紧', 'Second'), 'menu.trtr.control.grade.third': ('三级 · 先让', 'Third: goes early'),
    'menu.trtr.control.grade.spare': ('四级 · 有富余才开', 'Spare power only'), 'menu.trtr.control.grade.own': ('自己拨的', 'Set by hand'),
    'menu.trtr.control.grade_hint.first': ('水泵、医馆、冷库：停一会儿就出大事。点一下换一级', 'Pumps, infirmary, cold store: harm is done within minutes. Click for the next grade'),
    'menu.trtr.control.grade_hint.second': ('住家的灯、关键的机器。点一下换一级', 'Lamps at home, machines that matter. Click for the next grade'),
    'menu.trtr.control.grade_hint.third': ('车间、电炉：停了只是晚点出活。点一下换一级', 'Workshops and furnaces: stopped, they are only late. Click for the next grade'),
    'menu.trtr.control.grade_hint.spare': ('抽水蓄能、充电、电解：电厂有余力才开。点一下换一级', 'Pumping up a reservoir, charging, electrolysis: only while the station has power to spare. Click for the next grade'),
    'menu.trtr.control.grade_hint.own': ('两只针和旋钮都是自己定的。点一下换成现成的一级', 'Pointers and knob are your own. Click for a ready-made grade'),
    'menu.trtr.control.wait': ('站稳多久才合', 'How long it must last'), 'menu.trtr.control.wait_hint': ('几路错开，别一起合上来：电动机一起起步，总闸又要跳', 'Keep the branches apart: if all the motors start at once the main breaker goes again'),
    'menu.trtr.control.reclose': ('合闸按钮', 'Closing button'), 'menu.trtr.control.reclose_hint': ('不等了，现在就合', 'Closes it now without waiting'),
    'menu.trtr.control.lever': ('扳手', 'Lever'), 'menu.trtr.control.lever_hint.0': ('断开：不让它自己合。检修的时候推到这里', 'Off: it will not close by itself. Put it here while you work on the line'),
    'menu.trtr.control.lever_hint.1': ('自动：不够就断，够了就合', 'Automatic: opens when short, closes when there is enough'), 'menu.trtr.control.lever_hint.2': ('断了就停着，等人来按合闸按钮', 'Opens by itself but waits for somebody to press the button'),
    'block.trtr.energy_meter': ('电度表', 'Energy Meter'),
    'tooltip.trtr.energy_meter': ('串在一路上，记它用了多少电、最大多少、停过多久。蹲下空手抄完归零。变送器、表头读得到', 'In a branch, it counts what the branch has used, the most it drew and how long it went short. Sneak-use with an empty hand to take the reading and start again. Transmitters and panel meters can read it'),
    'message.trtr.energy_meter': ('用了 %s MJ · 最大 %s W · 没供上 %s 分钟', '%s MJ used · %s W at most · short for %s minutes'), 'message.trtr.energy_meter.noted': ('用了 %s MJ', '%s MJ used'), 'message.trtr.energy_meter.zeroed': ('抄下 %s MJ，归零了', 'Read at %s MJ and set back to nought'),
    'instrument.trtr.energy': ('电度表', 'Energy meter'),
    'message.trtr.dynamo.flashed': ('拿干电池碰了一下磁场绕组，铁芯又有磁了', 'Touched the field winding with a dry cell: the iron has its magnetism again'), 'message.trtr.dynamo.has_field': ('铁芯里有剩磁，不用起励', 'The iron still has its magnetism: no need'),
    'sense.trtr.machine.unmagnetised': ('转得够快，可是没有电：剩磁让短路洗掉了，拿干电池碰一下', 'fast enough, yet no current: a short has wiped the magnetism out of the iron; touch it with a dry cell'),
    'message.trtr.insulation.needs_wire': ('拿 %s 段导线重绕', 'rewind it with %s lengths of wire'), 'message.trtr.insulation.rewound': ('重绕好了', 'Rewound'),
    'item.trtr.insulation_tester': ('摇表', 'Insulation Tester'),
    'tooltip.trtr.insulation_tester': ('拉了闸再摇：量绕组和电缆对地漏不漏。连着的一片并在一起量，要找坏的就拆开一段一段摇。搭在接地极上量接地电阻',
                                       'Open the switch first, then crank: it tells how well windings and cables are insulated from earth. All that is joined is measured together, so '
                                       'take it apart piece by piece to find the bad one. On an earth electrode it reads the earth resistance'),
    'instrument.trtr.insulation_tester': ('摇表', 'Insulation tester'), 'instrument.trtr.wall_meter': ('屏装表头', 'Panel meter'), 'instrument.trtr.event_recorder': ('事件记录仪', 'Event recorder'),

    # what the wall says
    'message.trtr.wall.at': ('%s (%s, %s)', '%s (%s, %s)'), 'message.trtr.wall.measured': ('%s · %s', '%s · %s'),
    'message.trtr.wall.lamp.dead': ('屏上没有电', 'no supply on the wall'), 'message.trtr.wall.lamp.closed': ('那头的触点合着', 'the contact is closed'),
    'message.trtr.wall.lamp.open': ('那头的触点断着', 'the contact is open'),
    'message.trtr.wall.acknowledged': ('看过了', 'seen'), 'message.trtr.wall.acknowledged_first': ('它先动的。看过了', 'this one went first; seen'),
    'message.trtr.wall.button.locks': ('按一下锁住，再按一下才松开', 'Locks when pressed, lets go at the next press'), 'message.trtr.wall.button.springs': ('松手就弹回来', 'Springs back when let go'),
    'message.trtr.wall.setter': ('推到 %s%%', 'set to %s%%'), 'message.trtr.wall.setter_dead': ('推到 %s%%，可是屏上没有电', 'set to %s%%, but there is no supply on the wall'),
    'message.trtr.events.quiet': ('没有出过事', 'Nothing has happened'), 'message.trtr.events.first': ('先动的是%s，%s', '%s went first, %s'),
    'message.trtr.events.held': ('录满了，停在这里。按了复归再往下记', 'The record is full and stands still until it is reset'),
    'message.trtr.events.noted': ('先动的是%s', '%s went first'),
    'message.trtr.auxiliary_relay.pulled': ('吸合着', 'Pulled in'), 'message.trtr.auxiliary_relay.dropped': ('松开着', 'Dropped out'),
    'menu.trtr.control.limits': ('报警的红针', 'Alarm pointers'), 'menu.trtr.control.limits_hint': ('拖着走。越过去就报警，顶上的触点合上。拨到头是不管', 'Drag them. Past either one the alarm goes and the contact on top closes. At the end of the scale it is out of use'),
    'menu.trtr.control.lane': ('%s', '%s'), 'menu.trtr.control.lane_first': ('首发：%s', 'First: %s'),
    'menu.trtr.control.lane_later': ('首发以后 %s 秒', '%s s after the first'), 'menu.trtr.control.lane_quiet': ('没有动过', 'Did not move'),
    'menu.trtr.control.reset_events': ('复归', 'Reset'), 'menu.trtr.control.reset_events_hint': ('看过了，把闪着的都按住，接着往下记', 'Seen: stops the flashing and lets the record run on'),

    # protection
    'message.trtr.flag': ('上次动作：%s，%s', 'last went: %s, %s'),
    'message.trtr.flag.overload': ('过流', 'overcurrent'), 'message.trtr.flag.short': ('下面短路', 'short circuit below it'), 'message.trtr.flag.clash': ('两路电对不上', 'two supplies at odds'),
    'message.trtr.flag.hand': ('手拉的', 'by hand'), 'message.trtr.flag.remote': ('别处叫它断', 'told to from elsewhere'), 'message.trtr.flag.leakage': ('漏电', 'earth leakage'),
    'message.trtr.leakage_relay': ('漏电整定 %s', 'Leakage set to %s'), 'message.trtr.leakage_relay.now': ('此刻漏 %s', 'leaking %s now'),
    'message.trtr.leakage_relay.unearthed': ('这张网没有接地极，漏的电没有路走', 'no earth electrode on this net: a leak has nowhere to go'),
    'message.trtr.earth.good': ('地打得好', 'A good earth'), 'message.trtr.earth.fair': ('地还凑合：再打一根，或者找湿一点的土', 'A fair earth: drive another, or find wetter ground'),
    'message.trtr.earth.poor': ('这里的土不导电，地等于没打', 'This ground hardly conducts: as good as no earth at all'),
    'message.trtr.insulation_tester.nothing': ('这里没有绕组，也没有电缆皮可量', 'No winding and no cable here to measure'),
    'message.trtr.insulation_tester.live': ('线上有电，不能摇：先拉闸', 'The line is live: open the switch before you crank'),
    'message.trtr.insulation_tester.reads': ('绝缘电阻 %s', 'Insulation resistance %s'), 'message.trtr.insulation_tester.earth': ('接地电阻 %s', 'Earth resistance %s'),
    'message.trtr.insulation_tester.together': ('连着的 %s 样并在一起', '%s things joined, all together'),
    'message.trtr.insulation.crackling': ('%s噼啪作响：绝缘快撑不住了，停下来烘干', '%s is crackling: the insulation is about to give way; stop it and dry it out'),
    'message.trtr.insulation.punctured': ('%s的绕组击穿了，保护切断了它', 'A winding of %s has broken down; the protection cut it off'),
    'message.trtr.insulation.burnt': ('%s的绕组击穿了，没有保护切断，整只烧掉了', 'A winding of %s has broken down; nothing cut it off and it has burnt out'),
    'message.trtr.insulation.shock': ('外壳带电！绝缘坏了，又没有接地', 'The frame is live! Its insulation is bad and it is not earthed'),
    'message.trtr.insulation.tingle': ('手上一麻：外壳有一点漏电', 'A tingle in the hand: the frame is leaking a little'),
    'sense.trtr.insulation.wet': ('绕组上挂着水珠，受潮了', 'beads of water on the windings: damp'), 'sense.trtr.insulation.brittle': ('绕组焦黄发脆', 'the windings have gone brown and brittle'),
    'sense.trtr.insulation.punctured': ('绕组上有个烧穿的黑点，要重绕', 'a black hole burnt in the windings: to be rewound'), 'sense.trtr.insulation.burnt': ('绕组烧成了炭，要重绕', 'the windings are charcoal: to be rewound'),
    'sense.trtr.insulation.crazed': ('电缆皮上起了细裂纹', 'fine cracks all over the sheath'), 'sense.trtr.insulation.cracked': ('电缆皮裂到见铜了，碰不得', 'the sheath is cracked down to the copper: do not touch'),
    'message.trtr.transformer.strip_first': ('先把旧线拆下来：蹲下空手右键', 'strip the old wire off first: sneak-use with an empty hand'),
})
print('Control wall data generated.')

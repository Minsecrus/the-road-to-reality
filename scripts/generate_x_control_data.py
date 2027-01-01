"""Automatic control (com.trtr.control): the process controller, the programmable controller and its program card.

Recipes, models, loot, tags, translations. The cabinets are built like the control cabinet of the circuit module,
because that is what they are: an instrument case bolted to the plant, with the dial facing the aisle.
"""
from model_kit.fire import Model, facing_states
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

WHOLE = [0, 0, 16, 16]
STEEL = 'trim:steel'

# ---- recipes
item_model('program_card')
# A potentiometric controller: a meter movement to read the thermocouple, two valves to amplify the difference,
# a relay for the output contact (Taylor and Foxboro were building them just like this in the 1940s).
shaped('process_controller', ['IAI', 'TVT', 'IFI'],
       {'I': 'iron_plate', 'A': 'ammeter', 'T': 'triode', 'V': 'relay', 'F': 'machine_frame'})
unlock('process_controller', 'triode')
# A rack of logic boards: integrated circuits on a printed board, the whole thing in a steel case.
shaped('programmable_controller', ['ICI', 'CPC', 'IFI'],
       {'I': 'iron_plate', 'C': 'integrated_circuit', 'P': 'printed_circuit_board', 'F': 'machine_frame'})
unlock('programmable_controller', 'integrated_circuit')
shapeless('program_card', ['printed_circuit_board', 'integrated_circuit'])  # 卡不叠放，一次只做一张
unlock('program_card', 'integrated_circuit')
write('data/trtr/recipe/program_card_copy.json', {'type': 'trtr:program_card_copy', 'category': 'misc'})
unlock('program_card_copy', 'program_card')


# ---- what a card is worth: a chip and a board, and it falls once chips are made in quantity
write('data/trtr/trtr/economy/control.json', {'values': {'trtr:program_card': {'0': 90.0, '10': 20.0}}})


# ---- models: a steel instrument case, front plate one step proud, cable glands down the sides
def cabinet(front, on, knobs):
    model = Model('circuit/cabinet_side')
    model.box(0, 0, 1, 16, 16, 16, 'circuit/cabinet_side', n='fire/boiler_plate', u='circuit/cabinet_top', d='circuit/cabinet_top')
    model.box(0.75, 0.75, 0.25, 15.25, 15.25, 1, 'circuit/cabinet_side', hide='s', n=(f'control/{front}' + '_on' * on, WHOLE))
    for y in (2.5, 12.25):  # the hinges
        model.box(0.5, y, 0, 1.25, y + 1.75, 0.75, STEEL)
    for x in knobs:  # the setting knobs stand out of the plate
        model.cyl('z', x, 3.2, 0.9, -0.5, 0.3, 'trim:black', ends='a')
    return model


for name, front, knobs in (('process_controller', 'controller_front', (4.5, 8, 11.5)), ('programmable_controller', 'sequencer_front', (12.5,))):
    for on in (False, True):
        cabinet(front, on, knobs).write(name + ('_running' if on else ''))
    facing_states(name, {'running=false': name, 'running=true': f'{name}_running'})
    block_item_model(name)
    drops_self(name)

tag('block', 'mineable/pickaxe', ['trtr:process_controller', 'trtr:programmable_controller'], 'minecraft')

# ---- translations
lang({
    'block.trtr.process_controller': ('过程调节器', 'Process Controller'),
    'tooltip.trtr.process_controller': (
        '背面贴着设备读一个数，和设定值比，按比例积分算出开度，摊成通断从正面、上面和左右送出去；柜底进线，25 W',
        'Reads one value off the plant behind it, compares it with the setpoint, works out an opening by proportional and '
        'integral action and gives it out at the front, the top and the two sides as on and off; the supply comes in at the '
        'bottom; 25 W'),
    'block.trtr.programmable_controller': ('可编程控制器', 'Programmable Controller'),
    'tooltip.trtr.programmable_controller': (
        '插程序卡，照卡上的步序表走：正面出 1、上面出 2、右面出 3，左面收信号，背面贴着设备读数，柜底进线；每秒走一步，40 W',
        'Takes a program card and walks its list of steps: output 1 at the front, 2 above, 3 at the right, a signal in at the '
        'left, the plant read off its back, the supply in at the bottom; one step a second, 40 W'),
    'item.trtr.program_card': ('程序卡', 'Program Card'),
    'item.trtr.program_card.written': ('程序卡（%s 步）', 'Program Card (%s steps)'),
    'tooltip.trtr.program_card': ('空白的；插进可编程控制器里写，写好了可以在合成格里照着抄',
                                  'Blank; write it in a programmable controller, and copy it on the crafting grid once it works'),

    # the panels: seen while the inspect key is held
    'menu.trtr.control.power': ('电源扳手', 'Power switch'),
    'menu.trtr.control.power_hint': ('往上是通。旁边的灯亮着，柜子里就有电', 'Up is on. The lamp beside it is lit while the cabinet has power'),
    'menu.trtr.control.paper': ('记录纸', 'Chart'),
    'menu.trtr.control.paper_hint': ('蓝线是测得的值，黄线是开度，红虚线是设定值', 'Blue: what was measured. Amber: the opening. Red dashes: the setpoint'),
    'menu.trtr.control.opening': ('开度', 'Opening'),
    'menu.trtr.control.measure': ('测量的量', 'What it measures'),
    'menu.trtr.control.measure_hint': ('点一下换一样。背后那台设备报得出几样就有几样', 'Click for the next one. It offers whatever the plant behind it can give'),
    'menu.trtr.control.range': ('量程', 'Range'),
    'menu.trtr.control.range_hint': ('点一下换一档。量程放得太大，读数就粗', 'Click for the next one. A range too wide reads coarsely'),
    'menu.trtr.control.setpoint': ('设定指针', 'Setpoint pointer'),
    'menu.trtr.control.setpoint_hint': ('拖着走，滚轮一格一格拨。要守住的就是它指的那个数', 'Drag it, or roll it a notch at a time. This is the value to hold'),
    'menu.trtr.control.band': ('比例带', 'Proportional band'),
    'menu.trtr.control.band_hint': ('偏差差到量程的百分之几时开度就到满。越小越急，小到头就是通断控制',
                                    'How far off, as a percentage of the span, drives the opening full over. Smaller is sharper; '
                                    'at the smallest it is plain on-off control'),
    'menu.trtr.control.reset': ('积分时间', 'Reset time'),
    'menu.trtr.control.reset_hint': ('偏差不变时，积分部分要多久再攒出一个比例部分那么多。转到最左是关掉：守不到设定值，只守在它旁边一截',
                                     'How long the integral action takes to add as much again as the proportional action. Fully left turns '
                                     'it off, and the loop settles to one side of the setpoint'),
    'menu.trtr.control.cycle': ('通断周期', 'Cycle time'),
    'menu.trtr.control.cycle_hint': ('开度摊成通断的周期。周期长，触点省；周期短，守得稳',
                                     'The period the opening is spread over as on and off. A long cycle spares the contacts, '
                                     'a short one holds closer'),
    'menu.trtr.control.action': ('作用方向', 'Direction of action'),
    'menu.trtr.control.direct_hint': ('正作用：测低了开大，给加热和进料用', 'Direct: opens as the reading falls, for heating and filling'),
    'menu.trtr.control.reverse_hint': ('反作用：测高了开大，给放料和冷却用', 'Reverse: opens as the reading rises, for draining and cooling'),
    'menu.trtr.control.relay': ('输出继电器，触点还剩 %s%%', 'Output relay, contacts %s%% good'),
    'menu.trtr.control.relay_hint': ('一通一断就烧掉一点。烧黑了拿一只新继电器点它', 'Every switching burns a little away. When they are black, click it with a new relay'),
    'menu.trtr.control.relay_rests': ('柜顶接着仪表线，开度走电流，继电器歇着', 'The instrument wire on top carries the opening as a current; the relay rests'),
    'menu.trtr.control.tear': ('撕纸的刀口', 'Tearing edge'),
    'menu.trtr.control.tear_hint': ('撕下画好的这张，装上身上的一张白纸', 'Tears off what has been drawn and puts in a blank sheet from your pack'),
    'menu.trtr.control.card': ('程序卡插槽', 'Card slot'),
    'menu.trtr.control.card_hint': ('拿着卡点它是插，空手点它是拔。步序记在卡上，跟着卡走', 'Click with a card to put it in, empty-handed to take it out. The steps live on the card'),
    'menu.trtr.control.reads': ('测得的值', 'The reading'),
    'menu.trtr.control.step': ('第 %s 步', 'Step %s'),
    'menu.trtr.control.step_hint': ('右键拆掉这一步', 'Right-click takes this step out'),
    'menu.trtr.control.add_step': ('添一步', 'Add a step'),
    'menu.trtr.control.peg': ('第 %s 路输出的销子', 'Peg for output %s'),
    'menu.trtr.control.peg_hint.0': ('插着，走到这一步时柜面这一路就通着', 'While it is in, the output at the front is held on during this step'),
    'menu.trtr.control.peg_hint.1': ('插着，走到这一步时柜顶这一路就通着', 'While it is in, the output on the top is held on during this step'),
    'menu.trtr.control.peg_hint.2': ('插着，走到这一步时右面这一路就通着', 'While it is in, the output on the right is held on during this step'),
    'menu.trtr.control.test_hint': ('这一步什么时候走完。点一下换一种', 'What ends this step. Click for the next kind'),
    'menu.trtr.control.test.wait': ('等这么久', 'Wait this long'),
    'menu.trtr.control.test.above': ('读数高过它', 'The reading goes over this'),
    'menu.trtr.control.test.below': ('读数低过它', 'The reading goes under this'),
    'menu.trtr.control.test.input': ('左面来的信号够这么强', 'The signal on the left is this strong'),
    'menu.trtr.control.test.always': ('不等，走一下就过', 'No wait: straight on'),
    'menu.trtr.control.value_hint': ('左键加，右键减，滚轮也行；按住 Shift 一次十格', 'Left adds, right takes away, and so does the wheel; Shift moves ten at a time'),
    'menu.trtr.control.next': ('走完去第 %s 步', 'Then to step %s'),
    'menu.trtr.control.next_hint': ('左键往后挑，右键往前挑。右边的线画着绕成什么圈', 'Left for a later step, right for an earlier one. The lines on the right show the loop'),

    # what the instruments say
    'message.trtr.control.no_reading': ('背面那一格读不到%s：换一样来量，或者把柜子贴到报得出这个数的设备上', 'Nothing behind it gives a %s: measure something else, or set the cabinet against a device that has one'),
    'message.trtr.control.holding': ('%s %s，设定 %s，开度 %s%%', '%s %s, setpoint %s, opening %s%%'),
    'message.trtr.control.switched_off': ('已停', 'Switched off'),
    'message.trtr.control.tuning': ('比例带 %s%%，积分 %s，周期 %s s', 'Band %s%%, reset %s, cycle %s s'),
    'message.trtr.control.no_reset': ('关', 'off'),
    'message.trtr.control.wound_up': ('积分已经攒满：够不着设定值，等够得着了会冲过头',
                                      'The integral has wound up: out of reach for now, and it will overshoot when it comes back'),
    'message.trtr.control.contacts_burnt': ('输出继电器的触点烧蚀了：拿一只继电器右键换上',
                                            'The output relay contacts are burnt out: right-click a relay in'),
    'message.trtr.control.contacts_worn': ('触点还剩 %s%%：周期越短，拨得越勤，烧得越快',
                                           'Contacts %s%% left: the shorter the cycle, the more often they work and the sooner they go'),
    'message.trtr.control.contacts_good': ('触点还剩 %s%%，还不用换', 'Contacts %s%% left; no need yet'),
    'message.trtr.control.contacts_new': ('换上了新继电器', 'A new relay is in'),
    'message.trtr.control.no_card': ('没插程序卡', 'No program card in it'),
    'message.trtr.control.empty_card': ('卡上还没有步序', 'Nothing written on the card yet'),
    'message.trtr.control.card_steps': ('卡上 %s 步', '%s steps on the card'),
    'message.trtr.control.at_step': ('第 %s/%s 步：%s（已走 %s 秒）', 'Step %s of %s: %s (%s s in)'),
    'message.trtr.control.step': ('按住输出 %s，%s，然后去第 %s 步', 'Hold %s, %s, then go to step %s'),
    'message.trtr.control.step_line': ('%s. %s', '%s. %s'),
    'message.trtr.control.outputs': ('%s', '%s'),
    'message.trtr.control.outputs_none': ('全断', 'nothing'),
    'message.trtr.control.test.wait': ('等 %s 秒', 'wait %s s'),
    'message.trtr.control.test.above': ('直到读数到 %s', 'until the reading is over %s'),
    'message.trtr.control.test.below': ('直到读数降到 %s', 'until the reading is under %s'),
    'message.trtr.control.test.input': ('直到左面的信号到 %s 格', 'until the signal in reaches %s'),
    'message.trtr.control.test.always': ('马上', 'at once'),
})
print('Control data generated.')

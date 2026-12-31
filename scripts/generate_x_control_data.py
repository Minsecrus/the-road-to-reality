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

    # the panel
    'menu.trtr.control.on': ('运行中', 'Running'),
    'menu.trtr.control.off': ('已停', 'Stopped'),
    'menu.trtr.control.no_power': ('没有电', 'No power'),
    'menu.trtr.control.reading': ('测得 %s', 'Reads %s'),
    'menu.trtr.control.setpoint_is': ('设定 %s', 'Setpoint %s'),
    'menu.trtr.control.output_is': ('开度 %s%%', 'Opening %s%%'),
    'menu.trtr.control.two_minutes': ('两分钟', 'two minutes'),
    'menu.trtr.control.contact_life': ('触点 %s%%', 'Contacts %s%%'),
    'menu.trtr.control.measure': ('测量', 'Measure'),
    'menu.trtr.control.measure_hint': ('量背面那台设备的哪一项', 'Which reading to take off the plant behind it'),
    'menu.trtr.control.setpoint': ('设定值 +/−', 'Setpoint +/-'),
    'menu.trtr.control.setpoint_hint': ('要守住的那个数；按住 Shift 是减', 'The value to hold; hold Shift to lower it'),
    'menu.trtr.control.band': ('比例带 +/−', 'Prop. band +/-'),
    'menu.trtr.control.band_hint': ('偏差差到量程的百分之几时开度就到满。越小越急，小到头就是通断控制',
                                    'How far off, as a percentage of the span, drives the opening full over. Smaller is sharper; '
                                    'at the smallest it is plain on-off control'),
    'menu.trtr.control.reset': ('积分时间 +/−', 'Reset time +/-'),
    'menu.trtr.control.reset_hint': ('偏差不变时，积分部分要多久再攒出一个比例部分那么多。没有积分就守不到设定值，只守在它下面一截',
                                     'How long the integral action takes to add as much again as the proportional action. Without it '
                                     'the loop settles short of the setpoint'),
    'menu.trtr.control.cycle': ('输出周期 +/−', 'Cycle time +/-'),
    'menu.trtr.control.cycle_hint': ('开度摊成通断的周期。周期长，触点省；周期短，守得稳',
                                     'The period the opening is spread over as on and off. A long cycle spares the contacts, '
                                     'a short one holds closer'),
    'menu.trtr.control.action': ('作用方向', 'Action'),
    'menu.trtr.control.action_hint': ('正作用：测低了开大（加热、进料）。反作用：测高了开大（放料、制冷）',
                                      'Direct: the opening rises as the reading falls (heating, filling). Reverse: it rises as the '
                                      'reading rises (draining, cooling)'),
    'menu.trtr.control.direct': ('正作用', 'Direct'),
    'menu.trtr.control.reverse': ('反作用', 'Reverse'),
    'menu.trtr.control.rewind': ('回到第一步', 'Back to step 1'),
    'menu.trtr.control.add_step': ('添一步', 'Add a step'),
    'menu.trtr.control.no_card': ('没插程序卡：空手拿一张右键插进去', 'No program card: right-click one in'),
    'menu.trtr.control.at_step_short': ('第 %s 步，已走 %s 秒', 'Step %s, %s s in'),
    'menu.trtr.control.rounds_short': ('走完 %s 轮', '%s rounds'),
    'menu.trtr.control.input_is': ('左面信号 %s', 'Signal in %s'),
    'menu.trtr.control.measure.level': ('液位', 'Level'),
    'menu.trtr.control.measure.temperature': ('温度', 'Temperature'),
    'menu.trtr.control.measure.pressure': ('压力', 'Pressure'),
    'menu.trtr.control.test.wait': ('等', 'Wait'),
    'menu.trtr.control.test.above': ('读数高于', 'Reads over'),
    'menu.trtr.control.test.below': ('读数低于', 'Reads under'),
    'menu.trtr.control.test.input': ('左面信号到', 'Signal in at'),
    'menu.trtr.control.test.always': ('不等', 'At once'),

    # what the instruments say
    'message.trtr.control.measure.level': ('液位', 'level'),
    'message.trtr.control.measure.temperature': ('温度', 'temperature'),
    'message.trtr.control.measure.pressure': ('压力', 'pressure'),
    'message.trtr.control.no_reading': ('背面那一格读不到%s：调节器要贴在炉窑、容器或储气柜上，或者贴着一只传感器',
                                        'Nothing behind it gives a %s: hang it on a furnace, a vessel or a gas holder, or against a sensor'),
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
    'message.trtr.control.rounds': ('走完 %s 轮', 'Finished %s rounds'),
    'message.trtr.control.reading': ('%s %s', '%s %s'),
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

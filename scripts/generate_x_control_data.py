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
item_model('memory_board')
item_model('punched_tape')
# 256 bits a chip (Intel 1101, 1969): four of them are sixty-four numbers of four digits.
shapeless('memory_board', ['printed_circuit_board'] + ['integrated_circuit'] * 4 + ['brass_fitting'])
unlock('memory_board', 'programmable_controller')
# A tape reader, racks of transistor boards and a motor for the lead screw and the slide.
shaped('numeric_controller', ['IGI', 'TPT', 'MFM'],
       {'I': 'iron_plate', 'G': 'cut_gear', 'T': 'planar_transistor', 'P': 'printed_circuit_board', 'M': 'electric_motor', 'F': 'machine_frame'})
unlock('numeric_controller', 'planar_transistor')
write('data/trtr/recipe/program_card_copy.json', {'type': 'trtr:program_card_copy', 'category': 'misc'})
unlock('program_card_copy', 'program_card')


# ---- the manipulator: a hydraulic arm taught by leading it round (Unimate, 1961), and what goes on the end of it
for name in ('teach_pendant', 'jaw_gripper', 'suction_gripper', 'magnet_gripper'):
    item_model(name)
shaped('robot_arm', ['SCS', 'PMP', 'BFB'], {'S': 'steel_shaft', 'C': 'bored_cylinder', 'P': 'programmable_controller', 'M': 'electric_motor', 'B': 'bearing', 'F': 'machine_frame'})
unlock('robot_arm', 'programmable_controller')
shaped('teach_pendant', ['SWS', 'IPI', ' W '], {'S': 'minecraft:stone_button', 'W': 'insulated_cable', 'I': 'iron_plate', 'P': 'printed_circuit_board'})
unlock('teach_pendant', 'robot_arm')
shaped('jaw_gripper', [' S ', 'GSG', 'I I'], {'S': 'steel_shaft', 'G': 'cut_gear', 'I': 'wrought_iron_bar'})
shaped('suction_gripper', [' P ', ' F ', 'RRR'], {'P': 'iron_pipe', 'F': 'brass_fitting', 'R': 'rubber_sheet'})
shaped('magnet_gripper', [' S ', 'WIW', 'WIW'], {'S': 'steel_shaft', 'W': 'magnet_wire', 'I': 'wrought_iron_bar'})
for name in ('jaw_gripper', 'suction_gripper', 'magnet_gripper'):
    unlock(name, 'robot_arm')
PAINT, CAST = 'control/robot_paint', 'fire/cast_iron_ribbed'
for on in (False, True):
    base = Model(PAINT)
    base.box(1, 0, 1, 15, 2.5, 15, 'control/hazard_stripe').box(2, 2.5, 2, 14, 13, 14, PAINT, n=('fire/cast_iron_ribbed', [2, 3, 14, 13]))
    base.cyl('y', 8, 8, 5.5, 13, 16, CAST)
    base.box(3.5, 10, 1.5, 6.5, 12, 2, 'trim:black', hide='s').box(4.5, 10.6, 1.25, 5.5, 11.6, 1.5, 'trim:ember' if on else 'trim:steel', hide='s')
    for x in (1.25, 14):
        base.box(x, 4, 5, x + 0.75, 10, 11, 'trim:steel')
    base.write('robot_arm' + ('_running' if on else ''))
shoulder = Model(PAINT)
shoulder.cyl('y', 8, 8, 5, 16, 17.5, 'trim:steel')
for x in (3.5, 10.75):
    shoulder.box(x, 17.5, 5, x + 1.75, 23, 11, PAINT, hide='d')
shoulder.cyl('x', 20, 8, 1.5, 3, 13, 'trim:steel')
shoulder.write('robot_arm_shoulder')
boom = Model(PAINT)
boom.box(5.5, 17.5, 0, 10.5, 22.5, 20, PAINT).box(5, 17, 18.5, 11, 23, 19.5, CAST).box(6.5, 22.5, 2, 9.5, 24, 9, 'trim:black', hide='d')
boom.write('robot_arm_boom')
sleeve = Model(CAST)
sleeve.box(6, 6, -8, 10, 10, 8, 'trim:steel').box(5.75, 5.75, 6.75, 10.25, 10.25, 7.75, CAST)
sleeve.write('robot_arm_sleeve')
rod = Model(CAST)
rod.cyl('z', 8, 8, 1.4, -12, 7.5, 'fire/planed_table').cyl('z', 8, 8, 2.3, 7.5, 9, 'trim:black')
rod.write('robot_arm_rod')
jaws = Model(CAST)
jaws.box(4.5, 6.5, 9, 11.5, 9.5, 10.5, CAST)
for x in (4.5, 10.25):
    jaws.box(x, 6.75, 10.5, x + 1.25, 9.25, 14.5, 'trim:steel')
jaws.write('robot_arm_jaws')
cup = Model(CAST)
cup.cyl('z', 8, 8, 0.9, 9, 11, 'trim:steel').cyl('z', 8, 8, 2, 11, 12.25, 'trim:black').cyl('z', 8, 8, 3.2, 12.25, 14, 'trim:black')
cup.write('robot_arm_suction')
coil = Model('contactor_coil')
coil.cyl('z', 8, 8, 1, 9, 10, 'trim:steel').cyl('z', 8, 8, 2.8, 10, 12.5, 'contactor_coil', ends='').cyl('z', 8, 8, 3.2, 12.5, 14, 'trim:steel')
coil.write('robot_arm_magnet')
facing_states('robot_arm', {'running=false': 'robot_arm', 'running=true': 'robot_arm_running'})
block_item_model('robot_arm')
drops_self('robot_arm')
# What a rubber cup seals on: plate, and sheets of glass.
tag('item', 'flat', ['trtr:iron_plate', 'trtr:copper_clad_board', 'trtr:printed_circuit_board', 'minecraft:glass_pane'])


# ---- what a card is worth: a chip and a board, and it falls once chips are made in quantity. A tape is a sheet of paper and the trouble of punching it
write('data/trtr/trtr/economy/control.json', {'values': {'trtr:program_card': {'0': 90.0, '10': 20.0}, 'trtr:punched_tape': {'0': 3.0}}})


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


for name, front, knobs in (('process_controller', 'controller_front', (4.5, 8, 11.5)), ('programmable_controller', 'sequencer_front', (12.5,)), ('numeric_controller', 'numeric_front', (4, 11.5))):
    for on in (False, True):
        cabinet(front, on, knobs).write(name + ('_running' if on else ''))
    facing_states(name, {'running=false': name, 'running=true': f'{name}_running'})
    block_item_model(name)
    drops_self(name)

tag('block', 'mineable/pickaxe', ['trtr:process_controller', 'trtr:programmable_controller', 'trtr:numeric_controller', 'trtr:robot_arm'], 'minecraft')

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
    'item.trtr.memory_board': ('存储板', 'Memory Board'),
    'tooltip.trtr.memory_board': ('插进可编程控制器：能数件数、记读数，停了电从原处接着走。插进数控柜：纸带只读一遍，刀钝了自己补。板上再夹一节干电池，没有电池，停电就忘光',
                                  'In a programmable controller it counts pieces, keeps readings and goes on from where it stood after a power cut. In a numerical control the tape is read once and tool wear is made '
                                  'good. Clip a dry cell on it as well: without one it forgets everything when the power goes'),
    'item.trtr.punched_tape': ('穿孔纸带', 'Punched Tape'),
    'tooltip.trtr.punched_tape': ('空白的。在数控柜上写，和一张纸摆在一起照着打一条新的', 'Blank. Write it at a numerical control; laid with a sheet of paper it is punched again'),
    'tooltip.trtr.punched_tape.soft': ('边上起毛了', 'The edges are going soft'), 'tooltip.trtr.punched_tape.ragged': ('快读不出来了，照着打一条新的', 'Hardly readable: punch a new one from it'),
    'block.trtr.numeric_controller': ('数控柜', 'Numerical Control'),
    'tooltip.trtr.numeric_controller': (
        '背面贴着机床（脚踏的不行），照纸带一段一段做，不停车量尺寸。机床上要有丝杠和刀。左面来信号就开始，右面在干活时有信号，上面干完或者出了毛病有信号；柜底进线，800 W。放张纸进去就能写纸带',
        'Its back against a machine tool (not the treadle lathe), it makes what the tape says, block by block, and never stops to measure. The machine needs a lead screw and a cutter. A signal at the left starts it, '
        'the right is on while it works, the top when it has finished or something is wrong; the supply at the bottom, 800 W. Put in a sheet of paper to punch a tape'),

    'block.trtr.robot_arm': ('机械手', 'Manipulator'),
    'tooltip.trtr.robot_arm': ('拿示教盒教它去哪里取、往哪里放，它就一遍一遍照着做。先装一只夹具。够得着两格多远，转身那一圈要空着。接到红石信号就停住：围栏的门接到这里。走动时吃 4.5 kW',
                               'Teach it with the pendant where to take and where to put, and it does so over and over. Fit a gripper first. It reaches a little over two blocks, and the ring it swings round in must be '
                               'clear. A redstone signal stops it: wire the gate of its fence to it. 4.5 kW on the move'),
    'item.trtr.teach_pendant': ('示教盒', 'Teach Pendant'),
    'tooltip.trtr.teach_pendant': ('先点机械手，再照顺序点它要去的地方：头一处取，下一处放，轮着来；蹲着点是按一下。最后再点一次机械手。撞歪了也拿它点，找正',
                                   'Click the arm, then the places it is to go, in order: the first it takes from, the next it puts to, turn about; sneak-click to have it press. Click the arm again to finish. '
                                   'An arm knocked crooked is trued the same way'),
    'item.trtr.jaw_gripper': ('钢爪', 'Jaw Gripper'), 'item.trtr.suction_gripper': ('吸盘', 'Suction Gripper'), 'item.trtr.magnet_gripper': ('电磁吸头', 'Magnet Gripper'),
    'tooltip.trtr.gripper.jaws': ('什么都夹得住，烧红的也行。最重 %s kg，停了电也不松', 'Holds anything, red-hot or not, up to %s kg, and does not let go when the power does'),
    'tooltip.trtr.gripper.suction': ('只吸又平又光的：铁板、玻璃板、线路板。最重 %s kg，八十度以上胶就坏，停电就掉', 'For what is flat and smooth: plate, glass, circuit boards. Up to %s kg, nothing over 80 °C, and it drops what it holds when the power goes'),
    'tooltip.trtr.gripper.magnet': ('只吸铁和钢，烧到樱桃红就吸不住。最重 %s kg，停电就掉', 'For iron and steel, and not once they are cherry-red. Up to %s kg, and it drops what it holds when the power goes'),
    'message.trtr.robot_arm.teaching': ('正在教。照顺序点它要去的地方，最后再点它一下', 'Teaching: click the places in order, then the arm again'), 'message.trtr.robot_arm.not_teaching': ('先点一下机械手，再教', 'Click the arm first'),
    'message.trtr.robot_arm.which': ('教哪一台？先点一下机械手', 'Which arm? Click it first'), 'message.trtr.robot_arm.taught': ('教完了，一圈 %s 处', 'Taught: %s places to a round'), 'message.trtr.robot_arm.kept': ('没教新的，还照原来的做', 'Nothing new taught: it goes on as before'),
    'message.trtr.robot_arm.out_of_reach': ('够不着，或者那一面背着它', 'Out of reach, or that face is turned away from it'), 'message.trtr.robot_arm.trued': ('找正了，从头做起', 'Trued: it begins again from the first place'),
    'message.trtr.robot_arm.step.grab': ('第 %s 处：从%s取', 'Place %s: take from %s'), 'message.trtr.robot_arm.step.put': ('第 %s 处：放到%s', 'Place %s: put to %s'), 'message.trtr.robot_arm.step.press': ('第 %s 处：按一下%s', 'Place %s: press %s'),
    'message.trtr.robot_arm.no_gripper': ('头上没装夹具', 'There is no gripper on it'), 'message.trtr.robot_arm.untaught': ('还没教过，拿示教盒点它', 'Not taught yet: click it with a teach pendant'),
    'message.trtr.robot_arm.at': ('%s/%s：%s%s', '%s of %s: %s %s'), 'message.trtr.robot_arm.act.grab': ('取，', 'taking from'), 'message.trtr.robot_arm.act.put': ('放，', 'putting to'), 'message.trtr.robot_arm.act.press': ('按，', 'pressing'),
    'message.trtr.robot_arm.waits.nothing_there': (' · 等那里有东西', ' · waiting for something to be there'), 'message.trtr.robot_arm.waits.not_taken': (' · 那里放不下，等着', ' · it is not taken there, waiting'),
    'message.trtr.robot_arm.waits.too_heavy': (' · 太沉，提不动', ' · too heavy to lift'), 'message.trtr.robot_arm.waits.no_grip': (' · 这种夹具抓不住它', ' · this gripper does not hold on it'), 'message.trtr.robot_arm.waits.too_hot': (' · 太烫，吸盘受不了', ' · too hot for the rubber'),
    'message.trtr.robot_arm.waits.signal': (' · 有信号，停着', ' · held by a signal'), 'message.trtr.robot_arm.waits.no_power': (' · 没有电', ' · no power'), 'message.trtr.robot_arm.waits.let_go': (' · 停电松了手，东西掉在地上', ' · it let go when the power went'),
    'message.trtr.robot_arm.fault.blocked': ('撞上东西，夹具歪了。把挡路的挪开，拿示教盒点它找正', 'It ran into something and the gripper is bent. Clear the way and click it with the pendant to true it'),
    'message.trtr.robot_arm.fault.struck': ('打着人了，停在这里。叫人走开，拿示教盒点它', 'It has struck somebody and stopped. Stand clear and click it with the pendant'), 'message.trtr.robot_arm.struck_you': ('机械手扫到你了：它看不见人，用围栏围起来', 'The arm swept into you: it sees nobody. Fence it in'),

    'menu.trtr.control.memory': ('存储板', 'Memory board'),
    'menu.trtr.control.memory_none': ('空着。插上存储板，就能数数、记数', 'Empty. With a memory board in it the cabinet can count and remember'),
    'menu.trtr.control.memory_no_cell': ('没夹电池：一停电就忘光', 'No battery in its clip: it forgets all at a power cut'),
    'menu.trtr.control.memory_cell': ('电池还剩 %s%%。搁着自己也在走，一年要换一回', 'Battery %s%% good. It runs down by itself and wants changing once a year'),
    'menu.trtr.control.memory_hint': ('空手点一下先取电池，再点取板子。板子一拔，记的就没了', 'An empty hand takes the battery first and then the board. Pull the board and what it held is gone'),
    'menu.trtr.control.test.reached': ('寄存器里的数够了', 'The register has come to this'),
    'menu.trtr.control.next_reached': ('够了去这一步，不够就走下一行', 'Enough: to this step. Not yet: on to the next line'),
    'menu.trtr.control.op.none': ('走完不动寄存器', 'Leaves the registers alone'), 'menu.trtr.control.op.count': ('走完，%s 号加一', 'Then adds one to register %s'),
    'menu.trtr.control.op.clear': ('走完，%s 号清零', 'Then clears register %s'), 'menu.trtr.control.op.store': ('走完，把此刻的读数记进 %s 号', 'Then keeps the reading in register %s'),
    'menu.trtr.control.op_hint': ('这一步走完时顺手做的事。点一下换一样', 'What is done as the step ends. Click for the next kind'),
    'menu.trtr.control.register': ('%s 号寄存器，现在是 %s', 'Register %s, now %s'), 'menu.trtr.control.register_hint': ('左键换后一个，右键换前一个。只存四位整数', 'Left for the next, right for the one before. Whole numbers of four digits only'),
    'message.trtr.control.test.reached': ('%s 号寄存器够 %s 了没有', 'whether register %s has reached %s'),
    'message.trtr.control.op.count': ('；%s 号加一', '; register %s counts one'), 'message.trtr.control.op.clear': ('；%s 号清零', '; register %s is cleared'), 'message.trtr.control.op.store': ('；读数记进 %s 号', '; the reading goes to register %s'),
    'message.trtr.control.no_memory': ('这一步要存储板，柜子里没有：停在这里了', 'This step needs a memory board and there is none: it stands here'),
    'message.trtr.control.forgot': ('停电时电池撑不住，存的数全忘了', 'The battery did not hold through the power cut: everything kept is gone'),
    'message.trtr.control.no_cell': ('存储板上没有电池', 'There is no battery on the memory board'), 'message.trtr.control.low_cell': ('存储板的电池只剩 %s%%', 'The battery on the memory board is down to %s%%'),
    'message.trtr.control.memory_in': ('先插存储板，再夹电池；已经有一块了就不用再插', 'The board first, then its battery; one board is all it takes'),

    'menu.trtr.control.tape': ('纸带', 'Tape'), 'menu.trtr.control.tape_none': ('放一张纸进来，就能在上面写', 'Put a sheet of paper in and write on it'),
    'menu.trtr.control.tape_hint': ('空手点一下取出来。没有存储板，做一件就要读一遍', 'An empty hand takes it out. Without a memory board it is read once for every piece'),
    'menu.trtr.control.tape_worn': ('读得多了，边上起毛。和一张纸摆在一起打条新的', 'Read many times, it frays. Lay it with a sheet of paper to punch a new one'),
    'menu.trtr.control.offset': ('刀补，毫米', 'Tool offset, mm'),
    'menu.trtr.control.offset_hint': ('拿千分尺量做出来的一件：多留了 0.12，就往减的方向拨 0.12。往右是多留料', 'Measure a piece with the micrometer: with 0.12 too much left on it, turn this down by 0.12. To the right it leaves more metal on'),
    'menu.trtr.control.block': ('第 %s 段', 'Block %s'), 'menu.trtr.control.block_hint': ('右键去掉这一段', 'Right-click takes it out'), 'menu.trtr.control.block_part': ('点一下换一样零件', 'Click for another part'),
    'menu.trtr.control.block_count': ('做几件', 'How many'), 'menu.trtr.control.add_block': ('添一段', 'Add a block'),
    'menu.trtr.control.key.home': ('回零', 'Home'), 'menu.trtr.control.key.home_hint': ('断过电、撞过刀，它就不知道刀在哪里。退回行程开关，从头数', 'After a power cut or a crash it does not know where the tool is. Runs back to the limit switch and counts again'),
    'menu.trtr.control.key.touch': ('对刀', 'Touch off'), 'menu.trtr.control.key.touch_hint': ('换过刀就要对。床边挂着千分尺、量规，对得准十几倍；拿卡钳比，差十几丝', 'Wanted after every change of tool. With a micrometer or a gauge hung on the machine it is a good ten times closer than with callipers'),
    'menu.trtr.control.key.dry_run': ('空走', 'Dry run'), 'menu.trtr.control.key.dry_run_hint': ('不上料走一遍，会不会撞刀，看得出来', 'Goes through it in the air: you see whether the tool would crash'),
    'menu.trtr.control.key.survey': ('量丝杠', 'Survey the screw'), 'menu.trtr.control.key.survey_hint': ('把丝杠各处的误差量一遍记下来，以后照着补。要存储板，床边要挂千分尺或量规。丝杠又磨松了要重量', 'Measures the errors of the lead screw and allows for them from then on. Needs a memory board and a micrometer or gauge on the machine; as the screw wears it wants doing again'),
    'menu.trtr.control.key.start': ('开始', 'Start'), 'menu.trtr.control.key.start_hint': ('左面来信号也一样', 'A signal at the left does the same'), 'menu.trtr.control.key.hold': ('停', 'Hold'), 'menu.trtr.control.key.hold_hint': ('切着的这一件停在半路，再按开始接着切', 'The piece stands half cut; start goes on with it'),

    'message.trtr.numeric.line': ('%s × %s', '%s x %s'), 'message.trtr.numeric.no_machine': ('背面没有贴着机床', 'There is no machine tool at its back'),
    'message.trtr.numeric.fault.misread': ('纸带读错了，停下来了。打条新的，再按开始', 'The tape was misread and it has stopped. Punch a new one and press start'),
    'message.trtr.numeric.fault.crash': ('撞刀了：刀碎了，毛坯废了。换刀、回零、对刀，再开始', 'It has crashed: the cutter is broken and the blank spoilt. New cutter, home, touch off, then start'),
    'message.trtr.numeric.no_cutter': ('机床上没有刀', 'There is no cutter in the machine'), 'message.trtr.numeric.no_screw': ('机床上没有丝杠', 'There is no lead screw in the machine'),
    'message.trtr.numeric.not_homed': ('不知道刀在哪里：先回零', 'It does not know where the tool is: home it first'), 'message.trtr.numeric.not_touched': ('换过刀还没对', 'The tool was changed and not touched off'),
    'message.trtr.numeric.no_tape': ('没有纸带', 'No tape'), 'message.trtr.numeric.blank': ('纸带上还没写', 'Nothing on the tape yet'),
    'message.trtr.numeric.cutting': ('正在做%s，%s/%s', 'Making %s, %s of %s'), 'message.trtr.numeric.no_blank': ('等毛坯，要做%s，%s/%s', 'Waiting for a blank to make %s, %s of %s'),
    'message.trtr.numeric.ready': ('停着，下一段是%s，%s/%s', 'Standing; next is %s, %s of %s'), 'message.trtr.numeric.finished': ('都做完了。再按开始从头来', 'All done. Start goes round again'),
    'message.trtr.numeric.dry.crash': ('空走：刀尖扎进料里几毫米，真切就撞了', 'In the air: the tip would be millimetres inside the metal. This would crash'),
    'message.trtr.numeric.dry.close': ('空走：不会撞，可是刀没对过，尺寸说不准', 'In the air: no crash, but the tool was never touched off and the size is anybody\'s guess'), 'message.trtr.numeric.dry.clear': ('空走：走得通', 'In the air: all clear'),
    'message.trtr.numeric.surveyed': ('丝杠的误差记下来了', 'The errors of the screw are on record'), 'message.trtr.numeric.survey_needs_memory': ('记在哪里？先插存储板', 'There is nowhere to keep them: put in a memory board'),
    'message.trtr.numeric.survey_needs_gauge': ('床边要挂千分尺或量规，还要有丝杠', 'The machine needs a screw in it and a micrometer or gauge hung on it'),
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

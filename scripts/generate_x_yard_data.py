"""Railway line, transfer yard and repair shop (docs/018): token post, brake gear, yard board, derrick crane, repair board.

The blocks are in com.trtr.haulage, com.trtr.yard and com.trtr.upkeep.
"""
from model_kit.mech import At, Band, Beam, Boards, Shape
from model_kit.world import block_item, variants
from trtr_gen import drops_self, item_model, lang, shaped, shapeless, tag, unlock

MC = 'minecraft:'
TURN = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}
OAK, DARK, PALE, BOARDS, IRON, CORD = 'mech_oak', 'mech_dark', 'mech_pale', 'mech_oak_boards', 'mech_iron', 'mech_rope_coil'

# ---- token post: a mast with an arm that hangs when the line is open and stands out level when it is not; the staff on its hook
for clear in (False, True):
    for staff in (False, True):
        m = Shape(f'token_post{"_clear" * clear}{"_staff" * staff}', 'mech_dark_beam', cutout=True)
        m.box((5, 0, 5), (11, 1.5, 11), Beam(DARK, 'x'))
        m.box((7, 1.5, 7), (9, 16, 9), Beam(DARK, 'y'))
        m.box((6.6, 11.4, 6.4), (9.4, 14, 7), Band(IRON, 'z'))
        arm = {'rot': ('z', -45, (8, 12.7, 6))} if clear else {}
        m.box((8, 11.7, 5.6), (17, 13.7, 6.3), Boards(BOARDS, 'x'), **arm)
        m.box((14, 11.6, 5.5), (15.2, 13.8, 6.4), 'mech_pale_beam', **arm)
        m.box((6.4, 5, 5.8), (9.6, 5.8, 7), Beam(IRON, 'x'))
        if staff:
            m.box((4, 5.8, 5.9), (12, 6.9, 6.9), Beam(PALE, 'x'))
            m.box((3.2, 5.6, 5.7), (4, 7.1, 7.1), Band(IRON, 'x'))
            m.box((12, 5.6, 5.7), (12.8, 7.1, 7.1), Band(IRON, 'x'))
        m.save()
variants('token_post', {f'clear={str(clear).lower()},facing={facing},staff={str(staff).lower()}': (f'token_post{"_clear" * clear}{"_staff" * staff}', turn)
                        for facing, turn in TURN.items() for clear in (False, True) for staff in (False, True)})
block_item('token_post', 'token_post_clear_staff')
drops_self('token_post')
shapeless('token_post', ['work_tag', '#minecraft:logs', '#minecraft:planks', 'rope', MC + 'stick'])
unlock('token_post', 'work_tag')

item_model('brake_gear')
shaped('brake_gear', ['PBP', 'P P'], {'P': '#minecraft:planks', 'B': 'wrought_iron_bar'})
unlock('brake_gear', 'wrought_iron_bar')

# ---- yard board: a wide board between two posts; the writing on it is drawn by the game
for loading in (False, True):
    m = Shape('yard_board' + '_loading' * loading, BOARDS, cutout=True)
    for x in (1, 13):
        m.box((x, 0, 7), (x + 2, 16, 9), Beam(DARK, 'y'))
    m.box((0, 4, 6.5), (16, 16, 7), 'mech_dark_boards')
    for y in (3.6, 15.6):
        m.box((0, y, 6.2), (16, y + 0.6, 7.2), Beam(PALE, 'x'))
    m.save()
variants('yard_board', {f'facing={facing},loading={str(loading).lower()}': ('yard_board' + '_loading' * loading, turn) for facing, turn in TURN.items() for loading in (False, True)})
block_item('yard_board')
drops_self('yard_board')
shapeless('yard_board', ['work_tag', '#minecraft:planks', '#minecraft:planks', MC + 'stick', MC + 'charcoal'])
unlock('yard_board', 'work_tag')

# ---- repair board: a slate in a frame, hung on a wall
m = Shape('repair_board', BOARDS, cutout=True)
m.box((0.5, 1.5, 15), (15.5, 14.5, 16), 'mech_dark_boards')
for y in (1, 14):
    m.box((0, y, 14.4), (16, y + 1, 16), Beam(OAK, 'x'))
for x in (0, 15):
    m.box((x, 2, 14.4), (x + 1, 14, 16), Beam(OAK, 'y'))
m.box((11, 0.4, 13.6), (15, 1, 15), Beam(OAK, 'x'))
m.box((12, 1, 14), (13.4, 1.5, 14.5), 'mech_pale_beam')
m.save()
variants('repair_board', {f'facing={facing}': ('repair_board', turn) for facing, turn in TURN.items()})
block_item('repair_board')
drops_self('repair_board')
shapeless('repair_board', ['work_tag', '#minecraft:planks', '#minecraft:planks', MC + 'charcoal', 'rope'])
unlock('repair_board', 'work_tag')

# ---- derrick: a turning mast on a stone foot with its winch; the boom is its own model, swung by the renderer
for running in (False, True):
    m = Shape('derrick_crane' + '_running' * running, 'mech_oak_beam', cutout=True)
    m.box((0, 0, 0), (16, 3, 16), Boards('mech_dark_boards', 'x'))
    m.box((6, 3, 6), (10, 16, 10), Beam(OAK, 'y'))
    m.disc('x', (8, 7), 6, 1.5, 5, CORD, CORD)
    m.box((1, 3, 7.2), (1.8, 8, 8.8), Beam(DARK, 'y'))
    m.box((5, 3, 7.2), (5.8, 8, 8.8), Beam(DARK, 'y'))
    m.hoop('y', 5, 13, 14.2, metal=IRON, centre=(8, 8))
    m.save()
variants('derrick_crane', {f'facing={facing},running={str(running).lower()}': ('derrick_crane' + '_running' * running, turn) for facing, turn in TURN.items() for running in (False, True)})
block_item('derrick_crane')
drops_self('derrick_crane')
m = Shape('derrick_boom', 'mech_oak_beam', cutout=True)  # stands on top of the mast, the boom out to the north
m.beam((6.5, 0, 6.5), (9.5, 24, 9.5), 'y')
m.beam((7, 2, -16), (9, 4, 6.5), 'z')
m.beam((7.6, 11, -14), (8.4, 11.8, 9), 'z', wood='mech_iron', rot=('x', -45, (8, 11.4, -3)))
m.beam((7.7, -14, -15.2), (8.3, 2, -14.6), 'y', wood='mech_iron')
m.box((6.6, -15.6, -16), (9.4, -14, -13.8), Band(IRON, 'y'))
m.save()
shaped('derrick_crane', ['LLY', 'L R', 'GPP'], {'L': '#minecraft:logs', 'Y': 'pulley', 'R': 'rope', 'G': 'wooden_gear', 'P': '#minecraft:planks'})
unlock('derrick_crane', 'pulley')
tag('block', 'mineable/axe', [f'trtr:{name}' for name in ('token_post', 'yard_board', 'repair_board', 'derrick_crane')], 'minecraft')

lang({
    'block.trtr.token_post': ('路签架', 'Token Post'),
    'item.trtr.brake_gear': ('闸具', 'Brake Gear'),
    'tooltip.trtr.brake_gear': ('右键矿车装上：挂在列车里跟着机车一起刹，摘下来自己停住。磨光了换一副', 'Use on a minecart to fit it: in a train it brakes with the engine, left by itself it stays put. Worn through, it wants another'),
    'message.trtr.brake.fitted': ('这辆车的闸比手里的还厚', 'The blocks on this cart are thicker than these'),
    'message.trtr.brake.done': ('闸装好了', 'Brake fitted'),
    'message.trtr.locomotive.brakes': ('挂着 %s 辆车，%s 辆有闸；这时候关汽门要滑 %s 格', '%s carts, %s of them braked; shut off now it would run on for %s blocks'),
    'message.trtr.locomotive.name': ('%s（%s 辆）', '%s (%s carts)'),
    'message.trtr.locomotive.gate': ('前面 %s 格的臂板落着，不许进；照现在这样要 %s 格才停得住', 'The arm %s blocks ahead is down; as you are, you need %s blocks to stop'),
    'message.trtr.locomotive.trespassing': ('你没有路签就进了单线：对面可能有车正开过来', 'You are on the single line without the staff: something may be coming the other way'),
    'message.trtr.locomotive.ran_into': ('%s 撞上了停在线上的%s', '%s has run into %s standing on the line'),
    'message.trtr.locomotive.collided': ('%s 和 %s 在一段轨上撞了', '%s and %s have met on one track'),
    'message.trtr.token.marked': ('这一头记下了，拿着它去区间的另一头放下，或者右键那头的路签架', 'This end noted: put it down at the other end of the line, or use it on the post there'),
    'message.trtr.token.linked': ('区间接通了，%s 格轨道，一次只进一列车；路签挂在先立的那一头', 'The section is made, %s rails long, for one train at a time; the staff hangs at the post set up first'),
    'message.trtr.token.gone': ('那一头的路签架不在了', 'The post at the other end is gone'),
    'message.trtr.token.no_rail': ('路签架要挨着轨道，两格以内', 'The post has to stand within two blocks of the rails'),
    'message.trtr.token.no_track': ('顺着轨道走不到那一头：轨道断了，或者道岔扳在别处', 'The rails do not lead there: the track is broken, or a switch is set the other way'),
    'message.trtr.token.loose': ('还没接通：拿另一座路签架右键它，再放到区间的另一头', 'Not joined yet: use another token post on it, then put that down at the other end'),
    'message.trtr.token.open': ('区间空着（%s 格），路签在这一头：可以进', 'The section (%s rails) is empty and the staff is here: a train may go in'),
    'message.trtr.token.open_wired': ('区间空着（%s 格），仪表线通着，哪一头都能取路签：可以进', 'The section (%s rails) is empty and the posts are wired: either end may take a staff'),
    'message.trtr.token.far_end': ('区间空着（%s 格），可是路签在那一头：等对面来车带回来，或者在两座架子之间拉仪表线', 'The section (%s rails) is empty, but the staff is at the other end: wait for a train to bring it, or run instrument wire between the posts'),
    'message.trtr.token.claimed': ('%2$s 已经拿了路签，正要进去', '%2$s has taken the staff and is about to go in'),
    'message.trtr.token.taken': ('%2$s 在区间里，进去 %3$s 秒了', '%2$s is in the section, %3$s s now'),
    'message.trtr.token.left_behind': ('%2$s 走了，可是有车丢在里面，区间还不能放行', '%2$s is through, but left something standing in there; the section stays shut'),
    'message.trtr.token.stray': ('区间里停着%s（%s, %s, %s），挪走它才放行', '%s is standing in the section (%s, %s, %s); nothing goes in until it is moved'),
    'message.trtr.token.intruded': ('有车没拿路签就进了区间', 'Something is in the section without the staff'),
    'message.trtr.token.danger': ('危险：%s 闯了进去，%s 正在里面', 'Danger: %s has gone in, and %s is in there'),
    'message.trtr.token.trespasser': ('闯进去的是 %s', 'It is %s'),
    'message.trtr.token.last': ('上一次闯进去的是 %s，%s 分钟前', 'The last to go in without it was %s, %s minutes ago'),
    'message.trtr.token.waits_here': ('%s 在这一头等着进，%s 秒了', '%s is waiting at this end, %s s now'),
    'message.trtr.token.waits_there': ('%s 在那一头等着进，%s 秒了', '%s is waiting at the other end, %s s now'),

    'block.trtr.yard_board': ('货场牌', 'Yard Board'),
    'block.trtr.derrick_crane': ('桅杆吊', 'Derrick Crane'),
    'profession.trtr.stevedore': ('装卸工', 'Stevedore'),
    'message.trtr.crane.no_board': ('够得着的六格里没有货场牌：吊车照牌子干活', 'No yard board within six blocks: the crane works to the boards'),
    'yard.trtr.loading': ('%s · 装车', '%s · loading'),
    'yard.trtr.unloading': ('%s · 卸车', '%s · unloading'),
    'yard.trtr.or': ('、', ', '),
    'yard.trtr.kind.train': ('矿车', 'wagon'), 'yard.trtr.kind.cart': ('牛车', 'ox cart'), 'yard.trtr.kind.lorry': ('汽车', 'lorry'),
    'yard.trtr.kind.barge': ('驳船', 'barge'), 'yard.trtr.kind.bucket': ('吊斗', 'cableway bucket'),
    'yard.trtr.state.idle': ('空着，等%s', 'empty; for a %s'),
    'yard.trtr.state.working': ('正在搬：%s', 'working: %s'),
    'yard.trtr.state.no_vehicle': ('货在等%s', 'goods wait for a %s'),
    'yard.trtr.state.no_goods': ('%s在等货', '%s waits for goods'),
    'yard.trtr.state.emptied': ('%s卸空了', '%s is empty'),
    'yard.trtr.state.no_hands': ('%s在等人搬', '%s waits for hands'),
    'yard.trtr.state.vehicle_full': ('%s装满了，该走了', '%s is full and should go'),
    'yard.trtr.state.full': ('堵住了：货位满，%s卸不下', 'Blocked: no room to unload the %s'),
    'yard.trtr.waiting': ('%s，等了 %s 分钟', '%s, %s min waiting'),
    'yard.trtr.moved': ('一共过手 %s', '%s handled in all'),
    'yard.trtr.only': ('只管 %s', 'only %s'),
    'yard.trtr.berth': (' · %s：%s／%s 格', ' · %s: %s of %s slots'),
    'message.trtr.route_carter': (' · %s：%s', ' · %s: %s'),
    'message.trtr.route.no_goods': ('等货', 'waiting for goods'),
    'message.trtr.route.no_room_there': ('到了，那头的箱子满了，卸不下', 'there, but the chests are full'),
    'message.trtr.route.no_room_here': ('回来了，这头的箱子满了，卸不下', 'back, but the chests here are full'),
    'message.trtr.route.far_end_still': ('那一头停着没人，等它开', 'the other end stands still; waiting for it'),
    'message.trtr.route.no_fuel': ('汽车没油了', 'the lorry is out of fuel'),
    'message.trtr.route.on_the_way': ('在路上', 'on the way'),
    'message.trtr.route.out': ('正往那头去', 'going out'),
    'message.trtr.route.back': ('正往回走', 'coming back'),
    'message.trtr.route.loading': ('正在装车', 'loading'),

    'block.trtr.repair_board': ('检修牌', 'Repair Board'),
    'profession.trtr.fitter': ('维修工', 'Fitter'),
    'upkeep.trtr.title': ('检修：%s 处', 'Repairs: %s'),
    'upkeep.trtr.sound': ('都好好的', 'all sound'),
    'upkeep.trtr.fault': ('%s：%s', '%s: %s'),
    'upkeep.trtr.fault_lacking': ('%s：%s，缺%s ×%s', '%s: %s, no %s ×%s'),
    'upkeep.trtr.more': ('还有 %s 处', 'and %s more'),
    'upkeep.trtr.at': (' · %s（%s, %s, %s）：%s，该%s', ' · %s (%s, %s, %s): %s; %s'),
    'upkeep.trtr.at_lacking': (' · %s（%s, %s, %s）：%s，该%s，仓里没有%s ×%s', ' · %s (%s, %s, %s): %s; %s, but no %s ×%s in store'),
    'upkeep.trtr.nobody': ('没人守着：用工牌派一位居民', 'Nobody minds it: post a settler here with a work tag'),
    # com.trtr.upkeep.Fault: what is the matter, as anyone sees or hears it ...
    'sign.trtr.bearing.through': ('轴瓦磨穿了，轴掉了下来', 'the brass is worn through and the shaft has dropped'),
    'sign.trtr.bearing.seized': ('轴抱死了', 'the shaft has seized'),
    'sign.trtr.bearing.stuck': ('轴太紧，转不动', 'the shaft is too tight to turn'),
    'sign.trtr.bearing.hot': ('轴承发烫冒烟，配得太紧', 'the bearing smokes: it is too tight'),
    'sign.trtr.bearing.dry': ('轴承干了，吱吱尖叫', 'the bearing is dry and squeals'),
    'sign.trtr.bearing.low': ('轴承缺油，隔一会儿叫一声', 'the bearing wants oil and squeaks now and then'),
    'sign.trtr.bearing.off': ('轴没找正，一转抖两下', 'the shaft is out of true and shakes twice a turn'),
    'sign.trtr.bearing.knocking': ('轴瓦旷了，咯噔响', 'the bearing knocks'),
    'sign.trtr.bearing.weeping': ('轴瓦开始旷了，往外滴黑油', 'the brass is getting slack and weeps black oil'),
    'sign.trtr.part.gear': ('齿轮崩了牙，卡住了', 'a gear has stripped and jammed'),
    'sign.trtr.part.frame': ('机架断了', 'the frame has broken'),
    'sign.trtr.part.journal': ('轴断了', 'the shaft has broken'),
    'sign.trtr.pins': ('剪切销断了', 'the shear pins have gone'),
    'sign.trtr.pins.again': ('剪切销刚换上又断了', 'the new shear pins went at once'),
    'sign.trtr.rolls.wearing': ('轧辊快磨薄了', 'the rolls are nearly worn down'),
    'sign.trtr.rolls.thin': ('轧辊磨薄了', 'the rolls are worn thin'),
    'sign.trtr.rolls.missing': ('缺轧辊', 'a roll is missing'),
    'sign.trtr.jaws.worn': ('颚板的齿快磨平了', 'the jaw plates are nearly smooth'),
    'sign.trtr.jaws.gone': ('颚板磨光了，用光板慢慢碎', 'the jaw plates are gone, and it crushes slowly on bare jaws'),
    'sign.trtr.balls.low': ('钢球快磨光了', 'the grinding balls are nearly gone'),
    'sign.trtr.balls.gone': ('钢球磨光了，不出料', 'the grinding balls are gone, and nothing is ground'),
    'sign.trtr.cutter.blunt': ('刀钝了，面上拉毛', 'the cutter is blunt and tears the work'),
    'sign.trtr.cutter.wheel': ('砂轮快磨光了', 'the grinding wheel is nearly worn away'),
    'sign.trtr.brake': ('闸瓦快磨光了', 'the brake blocks are worn through'),
    'sign.trtr.tyres': ('胎快磨穿了', 'the tyres are nearly through'),
    'sign.trtr.engine.dry': ('机油快没了', 'it is nearly out of oil'),
    'sign.trtr.engine.worn': ('活塞漏气，没劲', 'the piston leaks'),
    'sign.trtr.engine.seized': ('活塞抱在缸里', 'the piston has seized in its cylinder'),
    'sign.trtr.brushes.sparks': ('电刷短了，冒火花', 'the brushes are short and spark'),
    'sign.trtr.brushes.gone': ('电刷磨到头了，接不上电', 'the brushes are worn away and make no contact'),
    'sign.trtr.contacts.worn': ('继电器触点烧毛了', 'the relay contacts are pitted'),
    'sign.trtr.contacts.burnt': ('继电器触点烧坏了', 'the relay contacts are burnt out'),
    'sign.trtr.vessel.thin': ('壁蚀薄了', 'its wall is eaten thin'),
    'sign.trtr.vessel.through': ('壁蚀穿了', 'its wall is eaten through'),
    'sign.trtr.boiler.scaled': ('锅里结了水垢', 'there is scale in the boiler'),
    'sign.trtr.lining': ('炉衬吃薄了', 'the lining is eaten thin'),
    'sign.trtr.packing.steam': ('活塞边上漏汽，喷白汽，光烧煤不出力', 'steam blows past the piston: it burns coal and gives little'),
    'sign.trtr.packing.air': ('活塞边上漏气，打不进去', 'air blows past the piston, and little is delivered'),
    'sign.trtr.packing.water': ('活塞边上漏水，提不上来', 'water runs back past the piston'),
    'sign.trtr.shaft.shudders': ('整根轴一阵阵地哆嗦，踩在临界转速上', 'the whole shaft shudders at its critical speed'),
    'sign.trtr.gears.thin': ('齿轮箱的齿磨薄了，哗啦响', 'the cogs of the gearbox are worn thin and rattle'),
    'sign.trtr.bushes': ('法兰里的软圈压烂了', 'the soft collars in the flange are crushed'),
    'sign.trtr.belt.gone': ('皮带断了', 'the belt has parted'), 'sign.trtr.belt.frayed': ('皮带磨薄了，边上起毛', 'the belt is worn thin and frayed'),
    'sign.trtr.die.worn': ('锻模快磨秃了', 'the die is nearly worn smooth'), 'sign.trtr.die.split': ('锻模裂成两半了', 'the die has split'),
    'sign.trtr.electrode.short': ('电极烧得只剩一截', 'the electrode is burnt down to a stub'), 'sign.trtr.electrode.gone': ('电极烧光了，弧断了', 'the electrodes are burnt away and the arc is out'),
    'sign.trtr.flywheel': ('飞轮转得太快，轮缘绷得嗡嗡响', 'the flywheel turns so fast that its rim hums with the strain'),
    'sign.trtr.winding.crackling': ('绝缘快撑不住了，噼啪响', 'the insulation crackles and will not hold long'),
    'sign.trtr.winding.punctured': ('绕组击穿了一点', 'the winding has broken down at one spot'), 'sign.trtr.winding.burnt': ('绕组烧成了炭', 'the winding is burnt to charcoal'),
    'sign.trtr.screw': ('丝杠的牙磨松了，车出来不匀', 'the lead screw has worn slack and cuts unevenly'),
    'sign.trtr.crucible': ('坩埚裂了', 'the crucible is cracked'),
    'sign.trtr.oiler': ('滴油杯空了', 'the oiler is empty'),
    # ... and what is to be done about it
    'job.trtr.shell': ('换瓦、找正、上油', 'fit a new brass, true the shaft and oil it'),
    'job.trtr.shell_full': ('换瓦：轴细了，要一只没车到尺寸的瓦来锉，或者拆开换根轴', 'fit a brass left full and file it to the shaft, which has worn thin; or take it apart for a new shaft'),
    'job.trtr.file': ('锉到转得动', 'file it till it turns'), 'job.trtr.oil': ('上油', 'oil it'),
    'job.trtr.true': ('拿锤子找正', 'true the shaft with a hammer'), 'job.trtr.rebuild': ('拆开换一件', 'take it apart and fit another'),
    'job.trtr.pins': ('换剪切销', 'fit new shear pins'), 'job.trtr.clear': ('清掉后面卡住的东西；要是起步就重，多穿几根', 'clear what is jammed behind them; or if it is only heavy to start, fit more of them'),
    'job.trtr.rolls': ('换轧辊', 'change the rolls'), 'job.trtr.jaws': ('换颚板', 'fit new jaw plates'), 'job.trtr.balls': ('添钢球', 'add balls'),
    'job.trtr.cutter': ('换一把快的', 'fit a keen one'), 'job.trtr.brake': ('换闸具', 'fit new brake gear'), 'job.trtr.tyres': ('换胎', 'change the tyres'),
    'job.trtr.engine_oil': ('加机油', 'top up its oil'), 'job.trtr.piston': ('换活塞', 'fit a new piston'), 'job.trtr.brushes': ('换电刷', 'fit new brushes'),
    'job.trtr.relay': ('换继电器', 'fit a new relay'), 'job.trtr.patch': ('放空了铆一块补上', 'empty it and rivet a patch on'),
    'job.trtr.descale': ('熄了火拿稀盐酸洗', 'draw the fire and wash it out with dilute acid'), 'job.trtr.line': ('停炉出空，拿砖补', 'let it go cold and empty, and patch it with brick'),
    'job.trtr.packing': ('换填料', 'pack the piston afresh'), 'job.trtr.bore': ('拆下气缸去镗圆', 'take the cylinder out and bore it true'),
    'job.trtr.retune': ('换一档转速，或者给法兰垫皮圈、把飞轮挪到机器旁边', 'run it at another speed, put leather or rubber in a flange, or move the flywheel up to the engine'),
    'job.trtr.slow_down': ('赶紧减速', 'slow it down at once'), 'job.trtr.dry': ('拉闸，搭个棚，烘干了再开', 'switch it off, put a roof over it and dry it out'),
    'job.trtr.rewind': ('拿导线重绕', 'rewind it with wire'), 'job.trtr.rewind_bench': ('拆下来上工作台重绕', 'take it down and rewind it at a bench'),
    'job.trtr.gears': ('换一只齿轮', 'fit a fresh gear'), 'job.trtr.bushes': ('换一副软圈', 'fit fresh collars'), 'job.trtr.belt': ('挂一条新的', 'hang a new one'),
    'job.trtr.die': ('换一副一样的', 'fit another like it'), 'job.trtr.electrode': ('接一根电极', 'add an electrode'), 'job.trtr.screw': ('换一根准的', 'fit a truer one'),
    'job.trtr.crucible': ('换一只', 'set in another'), 'job.trtr.fill': ('加油', 'fill it'),
    'upkeep.trtr.fault_waits': ('%s：%s，等下回停机', '%s: %s, when it next stands'),
    'message.trtr.reline.wrong_brick': ('补内衬要用和炉墙一样耐火、一样酸碱的砖', 'The lining wants brick as refractory as the walls, and as acid or as basic'),
    'message.trtr.reline.not_empty': ('人还进不去：熄了火，凉透，出空了再补', 'Nobody can get in yet: let the fire out, let it cool and empty it first'),
    'message.trtr.store.wanted': ('检修要：%s', 'wanted for repairs: %s'),
    'message.trtr.fitter_no_spare': ('%s 仓库里没有备件，缺什么写在检修牌上了', '%s has no spares; what is missing is on the repair board'),
    'upkeep.trtr.fault_turning': ('%s：%s，停不下来：轴上要一只离合器，旁边立拉杆', '%s: %s, and it cannot be stopped: its shaft wants a clutch with a lever beside it'),
    'message.trtr.fitter_cannot_stop': ('%s 停不下要修的机器：给它的轴上装一只离合器，旁边立一根拉杆', '%s cannot stop the machine: put a clutch on its shaft with a lever beside it'),
    'message.trtr.fitter_cannot_start': ('%s 修好了，可是发动机盘不着：看看油和水', '%s has mended it, but the engine will not start: look to its fuel and water'),
    'message.trtr.steam_engine.shut': ('停汽阀关着，潜行空手右键打开', 'the stop valve is shut; sneak-use empty-handed to open it'),
})

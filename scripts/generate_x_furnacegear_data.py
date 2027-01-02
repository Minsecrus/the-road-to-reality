"""Furnace fittings (docs/018 "高炉附件"): the damper, the machines round a blast furnace and the solenoid that works them. Recipes, models, loot, tags, translations."""
from model_kit.fire import Model, facing_states
from trtr_gen import block_item_model, drops_self, lang, shaped, tag, unlock

BRICKS, CAST = 'mortared_bricks', 'fire/cast_iron'

# ---- damper: a brick frame with an iron plate sliding in it; the higher the plate, the wider the gap under it.
shaped('furnace_damper', ['BPB', 'B B'], {'B': 'minecraft:brick', 'P': 'iron_plate'})
unlock('furnace_damper', 'iron_plate')


def damper(setting):
    gap = (0.5, 3, 6, 9.5)[setting]
    model = Model(BRICKS).box(0, 0, 4, 16, 16, 16, BRICKS, n='trim:black')
    model.box(0, 0, 0, 3, 16, 4, BRICKS, hide='s').box(13, 0, 0, 16, 16, 4, BRICKS, hide='s')
    model.box(3, 0, 0, 13, 2, 4, BRICKS, hide='sew').box(3, 13, 0, 13, 16, 4, BRICKS, hide='sew')
    for x in (3, 12):  # the grooves the plate slides in
        model.box(x, 2, 0.75, x + 1, 13, 3, 'trim:cast', hide='ud')
    model.box(3.5, 2 + gap, 1.5, 12.5, 13, 2.5, CAST, hide='uew')
    model.box(6.5, 2.4 + gap, 0.6, 9.5, 3.2 + gap, 1.5, 'trim:steel', hide='s')
    return model


for setting in range(4):
    damper(setting).write(f'furnace_damper_{setting}')
facing_states('furnace_damper', {f'setting={setting}': f'furnace_damper_{setting}' for setting in range(4)})
block_item_model('furnace_damper', 'furnace_damper_2')
drops_self('furnace_damper')
tag('block', 'mineable/pickaxe', ['trtr:furnace_damper'], 'minecraft')
tag('block', 'chimney', ['trtr:furnace_damper'])

# ---- clay gun: a swinging boom with the clay barrel on it, aimed low at the tap hole (north); at work, barrel and ram are
# pushed forward into the hole.
shaped('clay_gun', ['PB', ' F'], {'P': 'iron_pipe', 'B': 'bored_cylinder', 'F': 'machine_frame'})
unlock('clay_gun', 'bored_cylinder')


def clay_gun(run=False):
    model = Model('fire/boiler_plate')
    model.box(1, 0, 4, 15, 1.25, 16, CAST).box(1.5, 1.25, 4.5, 14.5, 2, 15.5, CAST, hide='d')
    model.cyl('y', 3.5, 12, 1.75, 2, 13, CAST).cyl('y', 3.5, 12, 2.4, 12, 13.5, 'trim:steel')  # the post it swings on
    model.box(3.5, 9.5, 10.75, 9.5, 11.5, 13.25, 'fire/cast_iron_ribbed')  # the boom
    model.box(7.5, 7, 11, 9.5, 9.5, 13, CAST, hide='u')

    def barrel(z):
        model.cyl('z', 8.5, 5, 2.4, z + 4, z + 13, 'fire/boiler_plate', cap='fire/cylinder_head', fit=True)
        model.cyl('z', 8.5, 5, 1.4, z, z + 4, 'fire/wrought_iron').cyl('z', 8.5, 5, 2.8, z + 8, z + 9.5, 'trim:brass')

    out = -3 if run else 2
    barrel(out)
    model.box(7, 7, out + 5, 10, 9, out + 8, 'trim:cast', hide='d', u='minecraft:block/clay')  # the clay hopper
    if run:
        with model.ghost():
            barrel(-1.5)
    model.cyl('z', 8.5, 5, 0.8, 10 if run else 15, 16, 'trim:steel')
    model.wheel('x', 5, 12, 2.6, 13.25, 14.5, 'trim:paint', rim=0.7, hub=0.9, arm=0.5, n=4)
    model.cyl('x', 5, 12, 0.7, 10.5, 16, 'trim:steel')
    return model


clay_gun().write('clay_gun')
Model.spinning = True
clay_gun(run=True).write('clay_gun_running')
Model.spinning = False
facing_states('clay_gun', {'running=false': 'clay_gun', 'running=true': 'clay_gun_running'})
block_item_model('clay_gun')
drops_self('clay_gun')
tag('block', 'mineable/pickaxe', ['trtr:clay_gun'], 'minecraft')

# ---- slag stopper: a long bar with an iron cone on its end, on a pivot, pressed into the notch (north).
shaped('slag_stopper', ['PPI', ' F '], {'P': 'iron_pipe', 'I': 'iron_plate', 'F': 'machine_frame'})
unlock('slag_stopper', 'machine_frame')


def slag_stopper(run=False):
    model = Model('fire/boiler_plate')
    model.box(2, 0, 5, 14, 1.5, 16, CAST).box(3, 1.5, 6, 13, 2.25, 15, CAST, hide='d')
    for x in (4.5, 10):  # the cheeks that carry the pivot
        model.box(x, 2.25, 8, x + 1.5, 10.5, 12, 'fire/cast_iron_ribbed', hide='d')
    model.cyl('x', 9, 10, 0.9, 3.75, 12.25, 'trim:steel')

    def bar(z):
        model.cyl('z', 8, 8, 1.1, z + 3, z + 14, 'fire/wrought_iron')
        model.cyl('z', 8, 8, 2.6, z + 1.5, z + 4, CAST).cyl('z', 8, 8, 1.7, z, z + 1.5, CAST)

    bar(2 if run else -1)
    if run:
        with model.ghost():
            bar(0.5)
    model.wheel('x', 9, 10, 2.8, 12.25, 13.5, 'trim:paint', rim=0.7, hub=0.9, arm=0.5, n=4)
    return model


def running_pair(name, build):
    """The model at rest and its running twin, with the states that pick between them."""
    build().write(name)
    Model.spinning = True
    build(run=True).write(f'{name}_running')
    Model.spinning = False
    facing_states(name, {'running=false': name, 'running=true': f'{name}_running'})
    block_item_model(name)


running_pair('slag_stopper', slag_stopper)

# ---- skip hoist: a winding drum in an iron frame with the skip standing in front of it; the track goes on top.
shaped('skip_hoist', ['PCP', ' F '], {'P': 'iron_plate', 'C': 'minecraft:chain', 'F': 'machine_frame'})
unlock('skip_hoist', 'machine_frame')
shaped('skip_track', ['BPB', 'BPB'], {'B': 'wrought_iron_bar', 'P': '#minecraft:planks'}, count=4)
unlock('skip_track', 'wrought_iron_bar')


def rails(model, low=0):
    for x in (2, 12.5):
        model.box(x, low, 1, x + 1.5, 16, 2.5, 'trim:steel', hide='ud' if not low else 'u')
    for y in (3, 11):
        if y >= low:
            model.box(1, y, 0, 15, y + 2, 1, 'minecraft:block/oak_planks')


def skip(model, y):
    model.box(3.75, y, 2.5, 12.25, y + 1, 8.5, CAST)
    model.box(3.75, y + 1, 2.5, 4.75, y + 8, 8.5, 'fire/boiler_plate', hide='d').box(11.25, y + 1, 2.5, 12.25, y + 8, 8.5, 'fire/boiler_plate', hide='d')
    model.box(4.75, y + 1, 2.5, 11.25, y + 8, 3.5, 'fire/boiler_plate', hide='dew').box(4.75, y + 1, 7.5, 11.25, y + 8, 8.5, 'fire/boiler_plate', hide='dew')
    model.box(4.75, y + 1, 3.5, 11.25, y + 6.5, 7.5, 'minecraft:block/coal_block', only='u')


def skip_hoist(run=False):
    model = Model('fire/boiler_plate')
    model.box(0, 0, 0, 16, 1.5, 16, CAST)
    rails(model, 1.5)
    for x in (0.5, 14):
        model.box(x, 1.5, 9, x + 1.5, 11, 15, 'fire/cast_iron_ribbed', hide='d')
    model.cyl('x', 7.5, 12, 3, 3, 13, 'fire/wrought_iron').cyl('x', 7.5, 12, 3.8, 2.2, 3, CAST).cyl('x', 7.5, 12, 3.8, 13, 13.8, CAST)
    model.cyl('x', 7.5, 12, 0.8, 0, 16, 'trim:steel')
    model.box(7.5, 9, 9, 8.5, 16, 10, 'trim:black', hide='u')  # the chain going up
    if not run:
        skip(model, 1.5)
    return model


running_pair('skip_hoist', skip_hoist)
for car in (False, True):
    model = Model('fire/boiler_plate')
    rails(model)
    model.box(7.5, 0, 9, 8.5, 16, 10, 'trim:black', hide='ud')
    if car:
        skip(model, 3)
    model.write('skip_track' + '_car' * car)
facing_states('skip_track', {'car=false': 'skip_track', 'car=true': 'skip_track_car'})
block_item_model('skip_track')

# ---- pig casting machine: cast moulds on an endless chain, the spray pipe over them; pigs drop off the front (north).
shaped('pig_caster', ['GCG', 'PFP'], {'G': 'pig_iron', 'C': 'minecraft:chain', 'P': 'iron_pipe', 'F': 'machine_frame'})
unlock('pig_caster', 'machine_frame')


def pig_caster(run=False):
    model = Model('fire/boiler_plate')
    for x in (0, 14.5):
        model.box(x, 0, 1, x + 1.5, 7, 15, 'fire/cast_iron_ribbed')
    for z in (3, 13):
        model.cyl('x', 5, z, 2, 1.5, 14.5, CAST)
    model.box(2, 6.75, 2, 14, 7.5, 14, 'trim:black')
    for i, z in enumerate((1.5, 4.75, 8, 11.25)):
        z += 1.2 if run else 0
        model.box(2.5, 7.5, z, 13.5, 9.25, z + 2.75, CAST, hide='d', u='trim:ember' if run and i > 1 else 'trim:cast')
    for x in (1, 14):  # the spray pipe on two legs
        model.box(x, 7, 6, x + 1, 11, 7, 'trim:steel', hide='d')
    model.cyl('x', 11, 6.5, 0.9, 1, 15, 'fire/wrought_iron')
    model.cyl('x', 5, 13, 0.7, 14.5, 16.1, 'trim:steel').cyl('x', 5, 13, 0.7, -0.1, 1.5, 'trim:steel')
    return model


running_pair('pig_caster', pig_caster)

# ---- solenoid: a wound coil lying between two iron cheeks, the plunger coming out of its end.
shaped('solenoid', ['WIW', 'WIW', ' B '], {'W': 'overhead_wire', 'I': 'wrought_iron_bar', 'B': 'porcelain_insulator'})
unlock('solenoid', 'overhead_wire')
model = Model('contactor')
model.box(2, 0, 2, 14, 1.5, 14, 'contactor')
for z in (3, 11.5):
    model.box(4, 1.5, z, 12, 9, z + 1.5, 'contactor', hide='d')
model.cyl('z', 8, 5.25, 3.2, 4.5, 11.5, 'contactor_coil', ends='')
model.cyl('z', 8, 5.25, 1, 0.5, 3, 'trim:steel').cyl('z', 8, 5.25, 1.8, 0, 0.5, 'trim:brass')
for x in (3, 11.5):
    model.box(x, 1.5, 12.75, x + 1.5, 3, 14, 'trim:copper', hide='d')
model.write('solenoid')
facing_states('solenoid', {'': 'solenoid'})
block_item_model('solenoid')

MACHINES = ['slag_stopper', 'skip_hoist', 'skip_track', 'pig_caster', 'solenoid']
for name in MACHINES:
    drops_self(name)
tag('block', 'mineable/pickaxe', [f'trtr:{name}' for name in MACHINES], 'minecraft')

lang({
    'block.trtr.slag_stopper': ('堵渣机', 'Slag Stopper'),
    'tooltip.trtr.slag_stopper': ('接轴，0.5 kW；紧挨出渣口、面朝它放；空手右键放渣，放完自己堵上；渣块落进下面的漏斗或箱子',
                                  'Shaft-driven, 0.5 kW; next to the slag notch, facing it; an empty hand lets the slag run, and it closes again by itself; the slag falls into a hopper or chest below'),
    'message.trtr.slag_stopper.no_notch': ('塞杆前面不是高炉的出渣口', 'The bar does not point at the slag notch of a blast furnace'),
    'message.trtr.slag_stopper.phase.ready': ('出渣口堵着', 'Notch closed'),
    'message.trtr.slag_stopper.phase.opening': ('正在拔开塞头', 'Drawing the stopper'),
    'message.trtr.slag_stopper.phase.running': ('正在放渣', 'Slag running'),
    'message.trtr.slag_stopper.phase.closing': ('正在堵上', 'Closing the notch'),
    'block.trtr.skip_hoist': ('上料机', 'Skip Hoist'),
    'tooltip.trtr.skip_hoist': ('接轴，1 kW；面朝炉子放，上面叠料车轨到料钟那么高；头一车亲手装，它照着配；空手右键上一批，蹲下重新配',
                                'Shaft-driven, 1 kW; facing the furnace, with skip track stacked on it up to the bell; load the first skip by hand and it copies that; an empty hand sends a skip up, sneaking starts the batch over'),
    'block.trtr.skip_track': ('料车轨', 'Skip Track'),
    'tooltip.trtr.skip_track': ('叠在上料机上面，最上一格和料钟一样高', 'Stack it on a skip hoist; the top one level with the charging bell'),
    'message.trtr.skip_hoist.no_bell': ('轨顶前面四格之内没有料钟：轨要叠到和料钟一样高', 'No charging bell within four blocks of the top of the track: stack the track level with the bell'),
    'message.trtr.skip_hoist.no_batch': ('料车是空的：先亲手装一车，矿、焦炭、石灰石各放多少由你定', 'The skip is empty: load the first one by hand, ore, coke and limestone as you see fit'),
    'message.trtr.skip_hoist.short': ('料仓里的%s不够一批', 'Not enough %s in the bins for a batch'),
    'message.trtr.skip_hoist.ore': ('矿', 'ore'), 'message.trtr.skip_hoist.fuel': ('焦炭', 'coke'), 'message.trtr.skip_hoist.flux': ('石灰石', 'limestone'),
    'message.trtr.skip_hoist.full': ('料面还高，装不下一批', 'The stock line is still high: no room for a batch'),
    'message.trtr.skip_hoist.cleared': ('样板抹掉了，重新装一车', 'Batch cleared: load a new skip'),
    'message.trtr.skip_hoist.sample': ('正在配第一车：矿 %s、焦炭 %s、石灰石 %s · 配好了空手右键', 'First skip: ore %s, coke %s, limestone %s; use an empty hand when it is right'),
    'message.trtr.skip_hoist.status': ('%s · 每批矿 %s、焦炭 %s、石灰石 %s · 料仓 %s/%s/%s', '%s, batch ore %s, coke %s, limestone %s, bins %s/%s/%s'),
    'message.trtr.skip_hoist.phase.ready': ('料车在底下', 'Skip at the bottom'),
    'message.trtr.skip_hoist.phase.rising': ('正在上料', 'Skip going up'),
    'message.trtr.skip_hoist.phase.lowering': ('空车下来', 'Skip coming down'),
    'block.trtr.pig_caster': ('铸铁机', 'Pig Casting Machine'),
    'tooltip.trtr.pig_caster': ('接轴，1.5 kW；挨着砂沟尽头放，旁边要有水或装水的容器；铁锭从正面掉进箱子',
                                'Shaft-driven, 1.5 kW; at the end of the runner, with water or a vessel of water beside it; the pigs drop from its front into a chest'),
    'message.trtr.pig_caster.frozen': ('铁水冻在槽里了，已敲出来', 'The metal had set in the trough; chipped out'),
    'message.trtr.pig_caster.no_power': ('轴不转，不接铁水', 'The shaft is not turning: it takes no metal'),
    'message.trtr.pig_caster.no_water': ('旁边没有水，浇不了', 'No water beside it: it cannot cast'),
    'message.trtr.pig_caster.casting': ('正在铸锭', 'Casting'),
    'message.trtr.pig_caster.waiting': ('等铁水', 'Waiting for metal'),
    'block.trtr.solenoid': ('电磁开关', 'Solenoid'),
    'tooltip.trtr.solenoid': ('贴着泥炮、堵渣机或上料机放；拿干电池右键装上，或者接电线，20 W；有红石信号就拨动它，信号不断就一直拨',
                              'Against a clay gun, slag stopper or skip hoist; fit a dry cell or run a wire to it, 20 W; a redstone signal works the machine, over and over while it lasts'),
    'message.trtr.solenoid.no_machine': ('旁边没有它能拨的机器', 'Nothing beside it that it can work'),
    'message.trtr.solenoid.waiting': ('等红石信号', 'Waiting for a redstone signal'),
    'message.trtr.solenoid.pulled': ('铁芯吸着', 'Plunger pulled in'),
    'message.trtr.solenoid.no_current': ('有信号，但线圈没有电：装一节干电池，或者接电线', 'Signal, but no current in the coil: fit a dry cell or run a wire to it'),
})

lang({
    'block.trtr.clay_gun': ('泥炮', 'Clay Gun'),
    'tooltip.trtr.clay_gun': ('接轴，1 kW；炮口对着出铁口，隔一格也够得着；装黏土球，空手右键开口，出完铁自己堵上',
                              'Shaft-driven, 1 kW; aim it at the tap hole, next to it or one block off; load clay balls; an empty hand opens the hole, and it plugs it when the iron has run out'),
    'message.trtr.clay_gun.no_hole': ('炮口前面两格之内没有高炉的出铁口', 'No tap hole of a blast furnace within two blocks of the nozzle'),
    'message.trtr.clay_gun.no_clay': ('炮里没有黏土球，开了口堵不上', 'No clay in the gun: the hole could not be plugged again'),
    'message.trtr.clay_gun.no_power': ('轴不转，没有动力', 'The shaft is not turning'),
    'message.trtr.clay_gun.status': ('%s · 黏土 %s/%s', '%s, clay %s/%s'),
    'message.trtr.clay_gun.phase.ready': ('出铁口堵着', 'Tap hole plugged'),
    'message.trtr.clay_gun.phase.drilling': ('正在钻开出铁口', 'Drilling the tap hole'),
    'message.trtr.clay_gun.phase.running': ('正在出铁', 'Iron running'),
    'message.trtr.clay_gun.phase.plugging': ('正在打泥堵口', 'Plugging the hole'),
    'compat.trtr.cond.kiln_smothered': ('风门关死：窑温 %s 以上，保温 %s 秒', 'Damper shut: kiln at %s or hotter, soak %s s'),
    'block.trtr.furnace_damper': ('风门', 'Furnace Damper'),
    'tooltip.trtr.furnace_damper': ('贴着炉子侧面放，或叠进烟囱、砌进窑壁；空手右键开大，蹲下右键关小',
                                    'Place against the side of a furnace, in its chimney or in a kiln wall; empty hand opens it, sneaking closes it'),
    'message.trtr.damper.0': ('风门关死：闷着烧，炉温低，一份燃料顶将近三份，炉料见不到空气',
                              'Damper shut: a smothered fire, cooler, one piece of fuel lasts for nearly three, no air reaches the charge'),
    'message.trtr.damper.1': ('风门半开：炉温低一些，省三成燃料', 'Damper half open: a little cooler, a third less fuel'),
    'message.trtr.damper.2': ('风门平常：和没装一样', 'Damper at normal: as if there were none'),
    'message.trtr.damper.3': ('风门全开：炉温高几十度，多烧四分之一燃料', 'Damper wide open: some tens of degrees hotter, a quarter more fuel'),
})
print('Furnace gear data generated.')

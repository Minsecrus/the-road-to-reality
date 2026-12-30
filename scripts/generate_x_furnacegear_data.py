"""Furnace fittings (docs/018 "高炉附件"): the damper and the clay gun. Recipes, models, loot, tags, translations."""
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

lang({
    'block.trtr.clay_gun': ('泥炮', 'Clay Gun'),
    'tooltip.trtr.clay_gun': ('接轴，1 kW；炮口对着出铁口，隔一格也够得着；装黏土球，红石信号或空手右键开口，出完铁自己堵上',
                              'Shaft-driven, 1 kW; aim it at the tap hole, next to it or one block off; load clay balls; a redstone pulse or an empty hand opens the hole, and it plugs it when the iron has run out'),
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

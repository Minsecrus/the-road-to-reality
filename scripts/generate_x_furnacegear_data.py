"""Furnace fittings (docs/018 "高炉附件"): the damper. Recipes, models, loot, tags, translations."""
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

lang({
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

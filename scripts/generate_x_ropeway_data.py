"""The cableway (docs/018 solid logistics, com.trtr.ropeway): tower, bucket, wire rope."""
from model_kit.fire import Model, facing_states
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, tag, unlock

# ---- recipes
shaped('wire_rope', ['I', 'R', 'I'], {'I': 'minecraft:iron_ingot', 'R': 'rope'})
shaped('cableway_tower', ['BPB', 'BLB'], {'B': 'i_beam', 'P': 'pulley', 'L': 'iron_plate'})
unlock('wire_rope', 'rope')
unlock('cableway_tower', 'i_beam')


# ---- models. The line runs north and south; it lies on the top of the sheave, 12.8 pixels up (RopewayTowerBlockEntity.grip).
def tower(running):
    m = Model('fire/wrought_iron')
    m.box(0, 0, 0, 16, 2, 16, 'fire/cast_iron')
    for x in (1.5, 12.5):
        for z in (2.5, 11.5):  # posts
            m.box(x, 2, z, x + 2, 14, z + 2, 'fire/wrought_iron')
        m.box(x + 0.4, 6.5, 4.5, x + 1.6, 8, 11.5, 'fire/wrought_iron')
        m.box(x - 0.2, 14, 2, x + 2.2, 15.2, 14, 'fire/cast_iron')
        m.box(x, 8, 6.5, x + 2, 10.6, 9.5, 'trim:brass')
    m.cyl('x', 9.2, 8, 0.8, 0, 16, 'fire/steel_bright')
    m.wheel('x', 9.2, 8, 3.6, 6.6, 9.4, 'fire/cast_iron', rim=0.9, hub=1.2, arm=0.8)
    for z in (2.6, 12.2):  # tie bars between the frames, below the rope
        m.box(3.5, 4, z, 12.5, 5.2, z + 1.2, 'fire/wrought_iron')
    return m


for running in (False, True):
    Model.spinning = running
    tower(running).write('cableway_tower' + '_running' * running)
Model.spinning = False
facing_states('cableway_tower', {'running=false': 'cableway_tower', 'running=true': 'cableway_tower_running'})
block_item_model('cableway_tower')

# The bucket hangs from the rope at (8, 16, 8); drawn by RopewayClient, turned so that the line runs along z.
m = Model('fire/wrought_iron')
for z in (5.2, 10.8):
    m.cyl('x', 15.2, z, 1.2, 7.4, 8.6, 'fire/cast_iron')
m.box(8.6, 13.6, 4.4, 9.2, 15.6, 11.6, 'fire/wrought_iron')
m.box(7.4, 13, 7.2, 9.2, 13.6, 8.8, 'fire/wrought_iron').box(7.5, 10.4, 7.5, 8.5, 13, 8.5, 'fire/wrought_iron')
m.box(1.6, 9.6, 7.4, 14.4, 10.4, 8.6, 'fire/wrought_iron')
for x in (1.6, 13.6):
    m.box(x, 4.4, 7.4, x + 0.8, 9.6, 8.6, 'fire/wrought_iron')
m.box(2.8, 0, 2, 13.2, 0.8, 14, 'fire/boiler_plate')
m.box(2.4, 0.8, 1.6, 3.2, 7, 14.4, 'fire/boiler_plate').box(12.8, 0.8, 1.6, 13.6, 7, 14.4, 'fire/boiler_plate')
m.box(3.2, 0.8, 1.6, 12.8, 7, 2.4, 'fire/boiler_plate').box(3.2, 0.8, 13.6, 12.8, 7, 14.4, 'fire/boiler_plate')
m.write('cableway_bucket')

item_model('wire_rope')
drops_self('cableway_tower')
tag('block', 'mineable/pickaxe', ['trtr:cableway_tower'], 'minecraft')

lang({
    'block.trtr.cableway_tower': ('索道塔架', 'Cableway Tower'),
    'item.trtr.wire_rope': ('钢丝绳', 'Wire Rope'),
    'tooltip.trtr.cableway_tower': ('两座隔谷相对，用钢丝绳连上，任一头接轴；漏斗往里装，从下面卸',
                                    'Two of them face each other across the valley, joined by wire rope, a shaft at either end; hoppers load and unload them'),
    'tooltip.trtr.wire_rope': ('先后右键两座索道塔架；一卷 16 格', 'Use on one cableway tower, then on the other; 16 blocks a coil'),
    'message.trtr.cableway_tied': ('绳头系好了，去右键另一座塔架', 'The end is made fast; now use the rope on the other tower'),
    'message.trtr.cableway_untied': ('绳头解开了', 'The end is cast off'),
    'message.trtr.cableway_taken': ('这座塔架已经架着一条索道', 'This tower already carries a line'),
    'message.trtr.cableway_end_gone': ('系着绳头的那座塔架不在了，或者太远没有加载', 'The tower the rope is tied to is gone, or too far away to be loaded'),
    'message.trtr.cableway_span': ('相隔 %s 格；索道要 %s～%s 格', '%s blocks apart; a line spans %s to %s'),
    'message.trtr.cableway_coils': ('要 %s 卷钢丝绳', 'This takes %s coils of wire rope'),
    'message.trtr.cableway_blocked': ('缆绳或吊斗被挡住：%s, %s, %s', 'Rope or bucket is blocked at %s, %s, %s'),
    'message.trtr.cableway_linked': ('索道架好了：%s 格，空载 %s W', 'The line is up: %s blocks, %s W running empty'),
    'message.trtr.cableway_no_rope': ('还没架缆：拿钢丝绳先后右键两座塔架', 'No rope yet: use wire rope on one tower, then on the other'),
    'message.trtr.cableway_far_end': ('另一头没有加载，吊斗停着', 'The far end is not loaded; the bucket stands still'),
    'message.trtr.cableway_moving': ('吊斗在路上', 'Bucket under way'),
    'message.trtr.cableway_unload': ('吊斗卸不下：出料仓满了', 'Bucket cannot unload: the station is full'),
    'message.trtr.cableway_waiting': ('吊斗在站上等货', 'Bucket waiting for a load'),
    'message.trtr.cableway_gives': ('%s · 满斗往下坠，给轴 %s W · %s', '%s · the full bucket sinks and gives the shaft %s W · %s'),
    'message.trtr.cableway_status': ('%s · 走一趟要 %s W · %s', '%s · %s W for the trip · %s'),
})
print('Cableway generated.')

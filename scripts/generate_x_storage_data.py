"""Storage and supply (docs/053; docs/055 items 264-265, 271, 274): stick shelf, tote, stock card, supply contract.

The blocks are in com.trtr.storage, the store's book and the contracts in com.trtr.settler.
"""
from model_kit.mech import Beam, Boards, Shape
from model_kit.world import block_item, variants
from trtr_gen import block_loot, drops_self, item_model, lang, shaped, shapeless, tag, unlock

MC = 'minecraft:'
TURN = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}
OAK, BOARDS, CORD = 'mech_oak', 'mech_oak_boards', 'mech_rope_coil'

# ---- shelf: four posts and three trays of sticks, lashed at the corners; it stands with its back (south) to a wall
m = Shape('storage_shelf', 'mech_oak_beam', cutout=True)
for x in (0, 15):
    for z in (8.2, 14.8):
        m.box((x, 0, z), (x + 1, 16, z + 1), Beam(OAK, 'y'))
for y in (0.4, 5.7, 11):
    for z in (8.6, 10.6, 12.6, 14.4):
        m.box((0.2, y, z), (15.8, y + 0.8, z + 1), Beam(OAK, 'x'))
    for x in (-0.1, 14.9):
        m.box((x, y - 0.1, 8.1), (x + 1.2, y + 0.9, 9.3), CORD)
m.box((0.5, 15, 14.9), (15.5, 15.8, 15.7), Beam(OAK, 'x'))
m.save()
variants('storage_shelf', {f'facing={facing}': ('storage_shelf', turn) for facing, turn in TURN.items()})
block_item('storage_shelf')
drops_self('storage_shelf')
shaped('storage_shelf', ['SSS', 'S S', 'SSS'], {'S': MC + 'stick'})
unlock('storage_shelf', MC + 'stick')

# ---- tote: a boarded box with battens and a lid; a cord and a tag when it is sealed or somebody's own
for name, tagged in (('tote', False), ('tote_labelled', True)):
    m = Shape(name, BOARDS, cutout=True)
    m.box((1.5, 0, 2.5), (14.5, 9, 13.5), Boards(BOARDS, 'x'))
    m.box((1, 9, 2), (15, 10.4, 14), Boards(BOARDS, 'x'))
    for x in (2.6, 12):
        m.box((x, 0, 2), (x + 1.4, 9, 2.5), Beam(OAK, 'y'))
        m.box((x, 0, 13.5), (x + 1.4, 9, 14), Beam(OAK, 'y'))
    for x in (1, 14.5):
        m.box((x, 5.6, 5), (x + 0.5, 7, 11), Beam(OAK, 'z'))
    if tagged:
        m.box((7.4, 10.4, 1.7), (8.6, 10.9, 14.3), CORD)
        for z in (1.6, 13.9):
            m.box((7.4, 0.4, z), (8.6, 10.4, z + 0.5), CORD)
        m.box((5.4, 3.2, 1.2), (8, 6.8, 1.6), 'mech_pale_beam')
    m.save()
variants('tote', {f'facing={facing},labelled={str(on).lower()}': ('tote_labelled' if on else 'tote', turn)
                  for facing, turn in TURN.items() for on in (False, True)})
block_item('tote')
# What is in it, its name and its label stay with the box.
block_loot('tote', [{'rolls': 1, 'bonus_rolls': 0, 'entries': [{'type': 'minecraft:item', 'name': 'trtr:tote', 'functions': [
    {'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:custom_name', 'minecraft:container', 'minecraft:lock', 'trtr:tote_label']}]}]}])
shaped('tote', ['PRP', 'PPP'], {'P': '#minecraft:planks', 'R': 'rope'})
unlock('tote', 'rope')
tag('block', 'mineable/axe', ['trtr:storage_shelf', 'trtr:tote'], 'minecraft')
tag('item', 'settler/not_tradeable', ['trtr:supply_contract'])

# ---- what hangs on the storage flag
item_model('stock_card')
item_model('supply_contract')
shapeless('stock_card', ['work_tag', MC + 'charcoal', MC + 'stick'])
unlock('stock_card', 'work_tag')

lang({
    'block.trtr.storage_shelf': ('简易置物架', 'Stick Shelf'),
    'tooltip.trtr.storage_shelf': ('对着一格右键，放上或拿下；潜行右键看件数。旁边的工作台用得上架上的料',
                                   'Use a place on it to put something there or take it down; sneak-use to see the counts. A crafting table beside it works from what is on it'),
    'block.trtr.tote': ('周转箱', 'Tote'),
    'tooltip.trtr.tote': ('拆下来连货一起走，在车上只占一格。潜行空手右键封箱，封着的整箱运到；写了名字的工牌右键，就是他的工具箱',
                          'Breaks with its load inside and takes one place on a cart. Sneak-use empty-handed to seal it: sealed, it travels whole. Use a filled-in work tag on it to make it that worker\'s own box'),
    'tooltip.trtr.tote.line': ('%s ×%s', '%s ×%s'),
    'tooltip.trtr.tote.more': ('还有 %s 样', 'and %s more'),
    'tooltip.trtr.tote.sealed': ('封签：%s，第 %s 天在 %s, %s 封', 'Seal: %s, closed on day %s at %s, %s'),
    'tooltip.trtr.tote.holder': ('%s 的工具箱', 'The tool box of %s'),
    'message.trtr.tote.sealed': ('封好了：整箱运到，路上谁也不动', 'Sealed: it goes whole, and nobody touches it on the way'),
    'message.trtr.tote.unsealed': ('标签取下了', 'The label is off'),
    'message.trtr.tote.holder': ('这只箱子归 %s 用：里面的东西只有他领，用完还回这里', 'This box is %s\'s: only he draws on it, and what he had from it he brings back'),
    'item.trtr.stock_card': ('常备牌', 'Stock Card'),
    'tooltip.trtr.stock_card': ('常备 %s，%s 件', 'Keep in stock: %s, %s'),
    'tooltip.trtr.stock_card.blank': ('空白。另一只手拿着要常备的东西，对空右键写上；再点就加，潜行右键减',
                                      'Blank. Hold what is to be kept in stock in the other hand and use this in the air to write it down; again to add, sneak-use to take off'),
    'tooltip.trtr.stock_card.hang': ('右键仓库旗挂上；潜行空手右键旗摘下', 'Use it on a storage flag to hang it up; sneak-use the flag empty-handed to take it down'),
    'message.trtr.card_hung': ('挂上了：常备 %s，%s 件', 'Hung up: keep %s, %s in stock'),
    'item.trtr.supply_contract': ('供货合同', 'Supply Contract'),
    'tooltip.trtr.supply_contract.goods': ('%s ×%s，每件 %s，共 %s', '%s ×%s at %s each, %s in all'),
    'tooltip.trtr.supply_contract.terms': ('签字后 %s 天内送到 %s, %s；可以分几次送，送一次付一次', 'To be at %2$s, %3$s within %1$s days of signing; in as many loads as you like, each paid for as it comes'),
    'tooltip.trtr.supply_contract.quality': ('顶得上样品 %s%% 的都收，别种东西能顶同样用处的也收；成色好的一件顶一件多',
                                             'Anything that serves at least %s%% as well is taken, other goods for the same use too; better pieces count for more than one'),
    'tooltip.trtr.supply_contract.sign': ('右键自家的仓库旗签字。误期没交的部分赔一成', 'Use it on your own storage flag to sign. What is late costs you a tenth of its price'),
    'message.trtr.contract.elsewhere': ('这张合同是哪座镇子的，这处聚落没听说过', 'This settlement has never heard of the town this contract comes from'),
    'message.trtr.contract.gone': ('晚了一步，这张单子已经作废', 'Too late: this offer no longer stands'),
    'message.trtr.contract.wary': ('上回误了期，他们 %s 天里不和你签', 'You were late last time: they will not sign with you for %s days'),
    'message.trtr.contract.signed': ('签了：%s ×%s，%s 天内送到 %s, %s。货先留着，车夫凑够了就送', 'Signed: %s ×%s, due within %s days at %s, %s. The goods are set aside, and a carter takes them when there are enough'),
    'message.trtr.contract.done': ('合同交齐了：%s ×%s', 'Contract fulfilled: %s ×%s'),
    'message.trtr.contract.broken': ('合同误期：%s 还差 %s 件，赔了 %s，往后 %s 天他们不再和你签', 'Contract broken: %s short by %s. It cost you %s, and they will not sign with you for %s days'),
    'message.trtr.contract.line': ('合同要 %s 件，已交 %s 件，还有 %s 天，每件 %s', 'contract for %s, %s delivered, %s days left, %s each'),
    'message.trtr.contract.offer': ('他们想订 %s ×%s，每件 %s：在集市摊位上拿合同', 'They would order %s ×%s at %s each: the contract is on your market stall'),
    'message.trtr.claimed_by': ('%s（%s）', '%s (%s)'),
    'message.trtr.store.card': ('常备 %s，现有 %s', 'keep %s, there are %s'),
    'message.trtr.store.held': (' · %s ×%s：%s', ' · %s ×%s: %s'),
    'tooltip.trtr.held': ('留着 %s 件：%s', '%s set aside: %s'),
    'message.trtr.nearby.taken': ('取自旁边：%s', 'Taken from nearby: %s'),
    'message.trtr.nearby.taken_one': ('%s ×%s（%s %s, %s, %s）', '%s ×%s (%s at %s, %s, %s)'),
    'gui.trtr.nearby': ('旁边架上、箱里另有 %s 样料可用', '%s more kinds of material on the shelves and in the chests around'),
    'message.trtr.route': ('路线：%s 格，那一头在 %s, %s', 'Route: %s blocks, the other end at %s, %s'),
    'message.trtr.route_loose': ('没连线的路线旗。立在集市摊位旁，就是去别的镇子的商路', 'A route flag on its own. Beside a market stall it is the road to another town'),
    'message.trtr.route_run': ('上一个来回：去 %s kg，回 %s kg，%s 秒，每 100 kg 工钱 %s', 'Last round trip: %s kg out, %s kg back, %s s; %s in wages per 100 kg'),
    'message.trtr.route_empty': ('要是空着回来，每 100 kg 是 %s', 'Coming back empty it would have been %s per 100 kg'),
})

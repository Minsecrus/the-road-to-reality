"""Clay and castings: kneading clay to measure, test tiles, the potter's wheel, risers and holes in castings (docs/012, docs/014)."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from model_kit.fire import Model, facing_states
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

# ---- kneading: any number of clay and any number of grit; the 3 : 1 mixture keeps its ordinary recipe for the recipe book
write('data/trtr/recipe/clay_mixing.json', {'type': 'trtr:clay_mixing', 'category': 'misc'})
tag('item', 'greenware', ['trtr:mold_blank', 'trtr:raw_brick', 'trtr:raw_crucible', 'trtr:raw_jar', 'trtr:raw_crock', 'trtr:raw_clay_pot', 'trtr:raw_steamer', 'trtr:raw_oil_lamp',
                          'trtr:raw_stoneware_vat', 'trtr:raw_ceramic_pipe', 'trtr:raw_test_tile', 'trtr:raw_coin_mold']
    + [f'trtr:raw_{shape}_mold' for shape in ('ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'bell', 'sword', 'plate')])
shapeless('raw_test_tile', ['tempered_clay'], count=4)
unlock('raw_test_tile', 'tempered_clay')

# ---- gang brick molds (docs/055 #49) and cracked-jar dry goods (docs/055 #54)
item_model('raw_brick')
for mold_name in ('brick_mold', 'large_brick_mold'):
    item_model(f'{mold_name}_filled')
    write(f'assets/trtr/models/item/{mold_name}.json', {
        'parent': 'minecraft:item/generated',
        'textures': {'layer0': f'trtr:item/{mold_name}'},
        'overrides': [{'predicate': {'trtr:mold_filled': 1.0}, 'model': f'trtr:item/{mold_name}_filled'}],
    })
shaped('brick_mold', ['PPP', 'S S', 'PPP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
unlock('brick_mold', 'tempered_clay')
shaped('large_brick_mold', ['PNP', 'N N', 'PNP'], {'P': '#minecraft:planks', 'N': 'iron_nails'})
unlock('large_brick_mold', 'iron_nails')
tag('item', 'jar_dry_goods', [
    'trtr:quicklime', 'trtr:slaked_lime', 'trtr:wood_ash', 'trtr:grog', 'trtr:crushed_ore', 'trtr:ore_concentrate',
    'trtr:salt', 'trtr:flour', 'trtr:black_powder', 'minecraft:wheat_seeds', 'minecraft:clay_ball',
    'minecraft:sand', 'minecraft:red_sand', 'minecraft:sugar', 'minecraft:bone_meal', 'minecraft:gunpowder',
])

# ---- test tiles: trtr:tile is (3 x cracks + pores) / 100; layer 0 takes the colour of the clay, layer 1 shows the pores
for name, pores in (('raw_test_tile', (0,)), ('test_tile', (0, 1, 2))):
    overrides = []
    for crack in range(4):
        for pore in pores:
            look = f'{name}_{crack}{pore}'
            write(f'assets/trtr/models/item/{look}.json', {'parent': 'minecraft:item/generated', 'textures': {
                'layer0': f'trtr:item/tile/body_{crack}', 'layer1': f'trtr:item/tile/edge_{crack}', **({'layer2': f'trtr:item/tile/pores_{pore}'} if pore else {})}})
            overrides.append({'predicate': {'trtr:tile': (3 * crack + pore) / 100}, 'model': f'trtr:item/{look}'})
    write(f'assets/trtr/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {
        'layer0': 'trtr:item/tile/body_0', 'layer1': 'trtr:item/tile/edge_0'}, 'overrides': overrides})

# ---- the potter's wheel: a heavy wheel to kick below, a small head to throw on above, a plank to sit on behind
OAK, POST = 'fire/oak', 'fire/oak_upright'


def wheel(run=False):
    model = Model(OAK)
    for x in (1, 13.5):
        model.box(x, 0, 12.5, x + 1.5, 9, 15, POST, hide='u')
        model.box(x, 0, 1, x + 1.5, 9, 2.5, POST, hide='u')
        model.box(x, 7.5, 2.5, x + 1.5, 9, 12.5, OAK, hide='ns')
    model.box(0.5, 9, 11.5, 15.5, 10, 15.5, OAK)                         # the seat
    model.box(2.5, 7.75, 5.5, 13.5, 8.75, 6.5, OAK, hide='ew')            # the bar that steadies the spindle
    model.cyl('y', 8, 6, 5.5, 1, 3, OAK).cyl('y', 8, 6, 0.7, 0, 10.5, 'trim:wrought')
    model.cyl('y', 8, 6, 3.4, 10.5, 11.5, OAK)
    if run:                                                              # a jar going up between the potter's hands
        model.cyl('y', 8, 6, 2, 11.5, 13, 'trim:leather').cyl('y', 8, 6, 2.5, 13, 14.5, 'trim:leather').cyl('y', 8, 6, 1.6, 14.5, 15.5, 'trim:leather')
    return model


wheel().write('potters_wheel')
Model.spinning = True
wheel(run=True).write('potters_wheel_running')
Model.spinning = False
facing_states('potters_wheel', {'running=false': 'potters_wheel', 'running=true': 'potters_wheel_running'})
block_item_model('potters_wheel')
drops_self('potters_wheel')
tag('block', 'mineable/axe', ['trtr:potters_wheel'], 'minecraft')
shaped('potters_wheel', ['S', 'I', 'P'], {'S': '#minecraft:wooden_slabs', 'I': 'minecraft:stick', 'P': '#minecraft:logs'})
unlock('potters_wheel', 'tempered_clay')

# ---- a wooden pattern can be cut to a tool as well as to a casting (ironworks.CastLooks.TOOLS)
import json
PATTERN = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr/models/item/wooden_pattern.json'
pattern = json.loads(PATTERN.read_text(encoding='utf-8'))
for place, tool in enumerate(('ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'sword', 'plate')):
    look = f'wooden_pattern_{tool}'
    item_model(look)
    pattern['overrides'].append({'predicate': {'trtr:casting': (20 + place) / 100}, 'model': f'trtr:item/{look}'})
write('assets/trtr/models/item/wooden_pattern.json', pattern)

lang({
    'item.trtr.raw_brick': ('砖坯', 'Unfired Brick'),
    'item.trtr.brick_mold': ('木质连排砖模', 'Wooden Gang Brick Mold'),
    'item.trtr.large_brick_mold': ('铁箍六连砖模', 'Iron-Bound Gang Brick Mold'),
    'tooltip.trtr.raw_brick': ('连排砖模压出的湿砖坯，晾干后进窑烧成砖', 'Molded unfired brick; dry and fire in a kiln into brick'),
    'tooltip.trtr.brick_mold': ('空模右键压入 %s 份陶泥或黏土；满模对空晾架右键整板脱模上架，或对空脱模收进身上',
                                'Empty: use to press %s tempered clay or clay balls. Full: use on an empty drying rack to demold a batch, or in air to collect wet bricks'),
    'tooltip.trtr.brick_mold.filled': ('已压满 %s 块湿砖坯，可对晾架或空中右键脱模', 'Packed with %s wet bricks: use on a drying rack or in air to demold'),
    'message.trtr.brick_mold.needs_clay': ('身上至少需要 %s 份夹砂陶泥或黏土球', 'Needs at least %s tempered clay or clay balls'),
    'message.trtr.brick_mold.filled': ('压满一板 %s 块砖坯，可对空晾架脱模', 'Pressed a batch of %s bricks: demold onto an empty drying rack'),
    'tooltip.trtr.glaze.dry_reuse': ('釉裂漏液，但潜行右键仍可装干散料（生石灰、面粉、盐等）防潮',
                                     'Cracked glaze leaks liquids, but sneak-use still packs dry goods (quicklime, flour, salt) out of the rain'),
    'tooltip.trtr.jar_dry': ('装干料：%s ×%s/%s（潜行右键倒出）', 'Dry goods: %s ×%s/%s (sneak-use to empty)'),
    'item.trtr.raw_test_tile': ('泥料试片坯', 'Unfired Test Tile'), 'item.trtr.test_tile': ('泥料试片', 'Test Tile'), 'block.trtr.potters_wheel': ("陶轮", "Potter's Wheel"),
    'tooltip.trtr.raw_test_tile': ('晾干了看它裂不裂，再放进窑里', 'Let it dry and see whether it cracks, then fire it'),
    'tooltip.trtr.test_tile': ('裂纹、颜色和气孔都在面上。对着水右键，看它渗不渗', 'Cracks, colour and pores are there to see. Use it on water to see how it drinks'),
    'tooltip.trtr.potters_wheel': ('放上陶泥，空手蹬轮；潜行空手换一种器形。也能接作坊的轴。壁薄而匀，省泥，要用肥泥',
                                   'Put clay on it and kick the wheel with an empty hand; sneak to change the shape. A mill shaft can turn it too. Its walls are thin and even and save clay, but the clay must be rich'),
    'message.trtr.test_tile.drinks_0': ('水珠停在面上，不往里走', 'The drop stands on the face and does not go in'),
    'message.trtr.test_tile.drinks_1': ('水慢慢洇进去', 'The water soaks in slowly'),
    'message.trtr.test_tile.drinks_2': ('水一下子就吸干了', 'The water is drunk at once'),
    'message.trtr.potters_wheel.status': ('拉%s，一次用 %s 份泥 · 泥 %s · 坯 %s', 'Throwing %s, %s clay each · clay %s · pots %s'),
    'message.trtr.potters_wheel.lean': ('这团泥太瘦，一提就撕开：少掺些', 'This clay is too lean and tears as it is drawn up: temper it less'),
    'screen.trtr.kiln.slot.wet': ('还湿着，这就点火要炸。搁着晾，窑里也晾得干', 'Still wet: fired now it would burst. Leave it to dry, in the kiln if you like'),
    'message.trtr.kiln_sherds': (' · 碎陶 %s', ' · sherds %s'),
    'clay.trtr.river': ('河泥', 'River clay'), 'clay.trtr.fire': ('耐火黏土', 'Fireclay'),
    'clay.trtr.temper.sand': ('沙', 'sand'), 'clay.trtr.temper.flint': ('碎燧石', 'flint'), 'clay.trtr.temper.grog': ('碎陶', 'grog'),
    'tooltip.trtr.clay_body': ('%s，掺%s %s%%', '%s with %s, %s%%'), 'tooltip.trtr.clay_body.thrown': ('轮上拉的，壁薄', 'Thrown on the wheel, thin-walled'),
    'tooltip.trtr.drying.wet': ('还湿着，进窑会炸', 'Still wet: in the kiln it would burst'), 'tooltip.trtr.drying.leather': ('半干，按得出手印', 'Leather-hard'),
    'tooltip.trtr.drying.nearly': ('快干透了', 'Nearly dry'),
    'compat.trtr.cond.thrown': ('放上陶泥，空手蹬轮；泥里掺料不能过三成', 'Clay on the wheel, kicked round with an empty hand; no more than three parts of grit in ten'),
    'compat.trtr.cond.sand_mold': ('放进合成格，木模留下；添一到三根木棍扎冒口，木棍也留下', 'In the crafting grid, the pattern stays; add one to three sticks for risers, they stay too'),
    'compat.trtr.cond.sand_cast': ('砂型放在出铁口外的铸床上接 %s 锭的铁水，每只冒口多要四分之一；厚件等砂型干了再浇', 'On the casting bed outside the tap hole it takes %s ingots of molten iron, a quarter more for each riser; let the sand dry first for anything thick'),
    # castings
    'tooltip.trtr.risers': ('扎了 %s 只冒口', '%s risers'),
    'message.trtr.sand_bed.needs': (' · 连冒口要 %s 锭', ' · takes %s ingots with its risers'),
    'message.trtr.sand_bed.sand_wet': (' · 砂型还湿，厚件要起气孔', ' · the sand is wet, a thick casting would blow'), 'message.trtr.sand_bed.sand_damp': (' · 砂型快干了', ' · the sand is drying'),
    'message.trtr.sand_bed.sand_dry': (' · 砂型干透', ' · the sand is dry'),
    'message.trtr.casting.sounds_clear': ('声音清亮，拖得长', 'It rings clear and long'), 'message.trtr.casting.sounds_dull': ('闷的，里头是空的', 'A dull note: it is hollow inside'),
    'message.trtr.casting.sounds_cracked': ('沙哑，裂了', 'A rattle: it is cracked'),
    'message.trtr.radiograph.shrink': ('最厚的地方一团黑，缩孔占 %s%%。', 'A black patch in the thickest part, a shrinkage hole of %s%%. '),
    'message.trtr.radiograph.gas': ('散着小圆点，气孔占 %s%%。', 'Scattered round spots, blowholes of %s%%. '),
    'message.trtr.radiograph.crack': ('从孔边上伸出一道细线，裂了 %s%%。', 'A fine line runs out from a hole, cracked %s%% through. '),
})

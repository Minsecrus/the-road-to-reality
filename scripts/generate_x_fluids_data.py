"""Fluids module (docs/018 fluids, gases, automation; docs/027): vessels, unit operations, pipes, gas
handling, sensors.

Recipes, models, loot, tags and translations of the `fluids` module (com.trtr.fluid).
Every model references one texture, trtr:block/<id> or trtr:item/<id>; see texture_requests/fluids.md.
"""
from trtr_gen import block_item_model, block_loot, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

SURVIVES = [{'condition': 'minecraft:survives_explosion'}]


def faces(texture):
    return {face: {'texture': texture} for face in ['north', 'south', 'east', 'west', 'up', 'down']}


def element(start, end):
    return {'from': start, 'to': end, 'faces': faces('#all')}


def tub(x0, x1, height, wall=1, floor=1):
    """An open-topped tub: a floor and four walls."""
    return [element([x0, 0, x0], [x1, floor, x1]),
            element([x0, floor, x0], [x1, height, x0 + wall]), element([x0, floor, x1 - wall], [x1, height, x1]),
            element([x0, floor, x0 + wall], [x0 + wall, height, x1 - wall]),
            element([x1 - wall, floor, x0 + wall], [x1, height, x1 - wall])]


def block_model(name, elements):
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/block', 'textures': {'all': f'trtr:block/{name}', 'particle': f'trtr:block/{name}'},
        'elements': elements})


def cube(name):
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})


def simple_state(name):
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})


# name -> (tool tag, model elements or None for a full cube)
PIPE = [element([5, 5, 5], [11, 11, 11]), element([6, 0, 6], [10, 16, 10]),
        element([0, 6, 6], [16, 10, 10]), element([6, 6, 0], [10, 10, 16])]
BLOCKS = {
    'earthen_jar': ('pickaxe', tub(4, 12, 10)),
    'glazed_jar': ('pickaxe', tub(4, 12, 10)),
    'wooden_bucket': ('axe', tub(3, 13, 12)),
    'large_barrel': ('axe', tub(0, 16, 16, 2, 2)),
    'stoneware_vat': ('pickaxe', tub(1, 15, 14, 2, 2)),
    'lead_tank': ('pickaxe', tub(0, 16, 16, 1, 1)),
    'iron_tank': ('pickaxe', tub(0, 16, 16, 1, 1)),
    'leaching_tank': ('axe', tub(0, 16, 14, 2, 2)),
    'evaporating_pan': ('pickaxe', tub(0, 16, 5, 1, 1)),
    'crystallising_pond': ('pickaxe', tub(0, 16, 8, 2, 2)),
    'filter_rack': ('axe', [element([0, 0, 0], [2, 16, 2]), element([14, 0, 0], [16, 16, 2]),
                            element([0, 0, 14], [2, 16, 16]), element([14, 0, 14], [16, 16, 16]),
                            element([0, 10, 0], [16, 12, 16])]),
    'settling_tank': ('axe', tub(0, 16, 12, 2, 2)),
    'retort': ('pickaxe', [element([2, 0, 2], [14, 11, 14]), element([5, 11, 5], [11, 14, 11]),
                           element([6, 12, 11], [10, 15, 16])]),
    'condenser': ('pickaxe', [element([4, 0, 4], [12, 16, 12]), element([2, 2, 2], [14, 4, 14]),
                              element([2, 7, 2], [14, 9, 14]), element([2, 12, 2], [14, 14, 14])]),
    'absorption_tower': ('pickaxe', None),
    'wooden_trough': ('axe', [element([4, 4, 0], [12, 5, 16]), element([4, 5, 0], [5, 9, 16]),
                              element([11, 5, 0], [12, 9, 16]), element([0, 4, 4], [16, 5, 12])]),
    'ceramic_pipe': ('pickaxe', PIPE), 'lead_pipe': ('pickaxe', PIPE), 'cast_iron_pipe': ('pickaxe', PIPE),
    'pump': ('pickaxe', [element([2, 0, 2], [14, 12, 14]), element([5, 5, 0], [11, 11, 16]),
                         element([6, 12, 6], [10, 16, 10])]),
    'valve': ('pickaxe', PIPE + [element([7, 11, 7], [9, 15, 9]), element([4, 14, 7], [12, 16, 9])]),
    'redstone_valve': ('pickaxe', PIPE + [element([6, 11, 6], [10, 14, 10])]),
    'chimney': ('pickaxe', [element([2, 0, 2], [14, 16, 4]), element([2, 0, 12], [14, 16, 14]),
                            element([2, 0, 4], [4, 16, 12]), element([12, 0, 4], [14, 16, 12])]),
    'flue': ('pickaxe', None),
    'gas_pipe': ('pickaxe', PIPE),
    'gas_holder': ('pickaxe', [element([0, 0, 0], [16, 6, 16]), element([2, 6, 2], [14, 16, 14])]),
    'float_switch': ('axe', [element([5, 5, 5], [11, 11, 11]), element([7, 11, 7], [9, 15, 9])]),
    'hydrometer_switch': ('pickaxe', [element([5, 5, 5], [11, 11, 11]), element([7, 11, 7], [9, 16, 9])]),
    'pressure_switch': ('pickaxe', [element([5, 5, 5], [11, 11, 11]), element([4, 11, 4], [12, 13, 12])]),
}
PORTABLE = ['glazed_jar', 'wooden_bucket']
FACING = {'down': {'x': 180}, 'up': {}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180},
          'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}

for name, (tool, elements) in BLOCKS.items():
    if elements is None:
        cube(name)
    else:
        block_model(name, elements)
    if name == 'pump':
        write('assets/trtr/blockstates/pump.json', {'variants': {
            f'facing={facing}': {'model': 'trtr:block/pump', **rotation} for facing, rotation in FACING.items()}})
    else:
        simple_state(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
    if name == 'earthen_jar':
        continue
    block_item_model(name)
    if name in PORTABLE:
        block_loot(name, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
            'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid']}]}]}])
    elif name in ('iron_tank', 'lead_tank'):
        # Metal tanks can be electroplated (electric module): the coat stays with the tank when it is taken up.
        block_loot(name, [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
            'type': 'minecraft:item', 'name': f'trtr:{name}', 'functions': [{
                'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:plating']}]}]}])
    else:
        drops_self(name)

# The earthen jar block is the bronze module's jar put down: it breaks back into that item, with its contents.
block_loot('earthen_jar', [{'rolls': 1, 'conditions': SURVIVES, 'entries': [{
    'type': 'minecraft:item', 'name': 'trtr:jar', 'functions': [{
        'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['trtr:fluid']}]}]}])

for name in ['crystals', 'unfired_glazed_jar']:
    item_model(name)

tag('block', 'chimney', ['trtr:chimney'])

# ---- recipes (crafting table)
LEAD = '#c:ingots/lead'
shaped('wooden_bucket', ['P P', 'P P', ' P '], {'P': '#minecraft:planks'})
shaped('large_barrel', ['PIP', 'P P', 'PIP'], {'P': '#minecraft:planks', 'I': 'minecraft:iron_ingot'})
shaped('stoneware_vat', ['B B', 'B B', 'BBB'], {'B': 'minecraft:brick'})
shaped('lead_tank', ['LPL', 'L L', 'LPL'], {'L': LEAD, 'P': '#minecraft:planks'})
shaped('iron_tank', ['III', 'I I', 'III'], {'I': 'minecraft:iron_ingot'})
shaped('leaching_tank', ['P P', 'PSP', 'PPP'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
shaped('evaporating_pan', ['B B', 'BBB'], {'B': 'minecraft:brick'})
shaped('crystallising_pond', ['BSB', 'BBB'], {'B': 'minecraft:brick', 'S': 'minecraft:stick'})
shaped('filter_rack', ['S S', 'SPS', 'S S'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'})
shaped('settling_tank', ['P P', 'P P', 'PBP'], {'P': '#minecraft:planks', 'B': 'minecraft:brick'})
shaped('retort', ['BBB', 'B B', ' BB'], {'B': 'minecraft:brick'})
shaped('condenser', ['CCC', 'B B', 'CCC'], {'C': 'minecraft:copper_ingot', 'B': 'minecraft:brick'})
shaped('absorption_tower', ['BKB', 'BKB', 'BKB'], {'B': 'minecraft:brick', 'K': 'minecraft:charcoal'})
shaped('wooden_trough', ['P P', ' P '], {'P': '#minecraft:planks'}, count=4)
shaped('ceramic_pipe', ['BCB'], {'B': 'minecraft:brick', 'C': 'minecraft:clay_ball'}, count=2)
shaped('lead_pipe', ['LLL', '   ', 'LLL'], {'L': LEAD}, count=4)
shaped('cast_iron_pipe', ['III', '   ', 'III'], {'I': 'minecraft:iron_ingot'}, count=4)
shaped('pump', ['ICI', 'PRP', 'ICI'],
       {'I': 'minecraft:iron_ingot', 'C': 'minecraft:copper_ingot', 'P': 'cast_iron_pipe', 'R': 'minecraft:redstone'})
shaped('valve', ['S', 'I', 'B'], {'S': 'minecraft:stick', 'I': 'minecraft:iron_ingot', 'B': 'minecraft:brick'})
shapeless('redstone_valve', ['valve', 'minecraft:redstone'])
shaped('chimney', ['B B', 'B B'], {'B': 'minecraft:brick'}, count=2)
shaped('flue', ['BBB', '   ', 'BBB'], {'B': 'minecraft:brick'}, count=2)
shaped('gas_pipe', ['I I'], {'I': 'minecraft:iron_ingot'}, count=4)
shaped('gas_holder', ['III', 'I I', 'P P'], {'I': 'minecraft:iron_ingot', 'P': '#minecraft:planks'})
shaped('float_switch', ['S', 'P', 'R'], {'S': 'minecraft:stick', 'P': '#minecraft:planks', 'R': 'minecraft:redstone'})
shaped('hydrometer_switch', ['G', 'S', 'R'], {'G': 'minecraft:glass', 'S': 'minecraft:stick', 'R': 'minecraft:redstone'})
shaped('pressure_switch', ['C', 'I', 'R'],
       {'C': 'minecraft:copper_ingot', 'I': 'minecraft:iron_ingot', 'R': 'minecraft:redstone'})
shapeless('unfired_glazed_jar', ['jar', 'wood_ash'])
# Wood ash from a log left on the campfire: the same item the lime module's kilns collect.
write('data/trtr/recipe/wood_ash_from_campfire.json', {
    'type': 'minecraft:campfire_cooking', 'category': 'misc', 'ingredient': {'tag': 'minecraft:logs_that_burn'},
    'result': {'id': 'trtr:wood_ash'}, 'cookingtime': 600, 'experience': 0.0})
for recipe, ingredient in [('wooden_bucket', 'minecraft:oak_planks'), ('leaching_tank', 'minecraft:oak_planks'),
                           ('evaporating_pan', 'minecraft:brick'), ('crystallising_pond', 'minecraft:brick'),
                           ('unfired_glazed_jar', 'wood_ash')]:
    unlock(recipe, ingredient)

# ---- translations
t = {
 'block.trtr.earthen_jar': ('陶罐', 'Pottery Jar'), 'block.trtr.glazed_jar': ('釉陶罐', 'Glazed Jar'),
 'block.trtr.wooden_bucket': ('木桶', 'Wooden Bucket'), 'block.trtr.large_barrel': ('大木桶', 'Large Barrel'),
 'block.trtr.stoneware_vat': ('陶缸', 'Stoneware Vat'), 'block.trtr.lead_tank': ('铅槽', 'Lead-lined Tank'),
 'block.trtr.iron_tank': ('铁罐', 'Iron Tank'), 'block.trtr.leaching_tank': ('浸出槽', 'Leaching Tank'),
 'block.trtr.evaporating_pan': ('蒸发锅', 'Evaporating Pan'),
 'block.trtr.crystallising_pond': ('结晶池', 'Crystallising Pond'),
 'block.trtr.filter_rack': ('滤布架', 'Filter Rack'), 'block.trtr.settling_tank': ('沉降池', 'Settling Tank'),
 'block.trtr.retort': ('甑', 'Retort'), 'block.trtr.condenser': ('冷凝器', 'Condenser'),
 'block.trtr.absorption_tower': ('填料塔', 'Packed Tower'), 'block.trtr.wooden_trough': ('木槽', 'Wooden Trough'),
 'block.trtr.ceramic_pipe': ('陶管', 'Ceramic Pipe'), 'block.trtr.lead_pipe': ('铅管', 'Lead Pipe'),
 'block.trtr.cast_iron_pipe': ('铸铁管', 'Cast Iron Pipe'), 'block.trtr.pump': ('泵', 'Pump'),
 'block.trtr.valve': ('阀门', 'Valve'), 'block.trtr.redstone_valve': ('红石阀门', 'Redstone Valve'),
 'block.trtr.chimney': ('烟囱', 'Chimney'), 'block.trtr.flue': ('烟道', 'Flue'),
 'block.trtr.gas_pipe': ('气管', 'Gas Pipe'), 'block.trtr.gas_holder': ('储气柜', 'Gas Holder'),
 'block.trtr.float_switch': ('液位浮子', 'Float Switch'),
 'block.trtr.hydrometer_switch': ('比重计开关', 'Hydrometer Switch'),
 'block.trtr.pressure_switch': ('压力开关', 'Pressure Switch'),
 'item.trtr.crystals': ('晶体', 'Crystals'),
 'item.trtr.crystals.of': ('%s晶体', '%s Crystals'),
 'item.trtr.unfired_glazed_jar': ('上釉的陶罐坯', 'Unfired Glazed Jar'),
 'gamerule.trtrGasHazards': ('TRTR：有毒气体伤害玩家', 'TRTR: toxic gases harm players'),
 'message.trtr.vessel': ('%s/%s mB，%s K', '%s/%s mB, %s K'),
 'message.trtr.vessel_full': ('装不下一整桶', 'No room for a whole bucket'),
 'message.trtr.vessel_turbid': ('浑浊', 'turbid'),
 'message.trtr.vessel_sediment': ('沉淀 %s mol', 'sediment %s mol'),
 'message.trtr.vessel_pierced': ('已蚀穿', 'eaten through'),
 'message.trtr.acid_spatter': ('酸液喷溅！应把酸倒进水里', 'The acid spatters! Pour acid into water, never water into acid'),
 'message.trtr.flue_clean': ('烟道里是干净的', 'The flue is clean'),
 'message.trtr.gas_holder': ('%s mol，%s atm', '%s mol, %s atm'),
 'message.trtr.gas_sulfur_dioxide': ('呛人的硫磺味，咳个不停', 'A choking smell of burning sulfur'),
 'message.trtr.gas_chlorine': ('黄绿色的气体刺得睁不开眼', 'A yellow-green gas stings your eyes and throat'),
 'tooltip.trtr.fluid': ('%s/%s mB', '%s/%s mB'),
}
SUBSTANCES = {
 'sodium_chloride': ('食盐', 'Salt'), 'potassium_nitrate': ('硝石', 'Saltpetre'),
 'calcium_nitrate': ('硝酸钙', 'Calcium nitrate'), 'sodium_sulfate': ('芒硝', 'Sodium sulfate'),
 'copper_sulfate': ('胆矾', 'Blue vitriol'), 'ferrous_sulfate': ('绿矾', 'Green vitriol'),
 'lead_sulfate': ('硫酸铅', 'Lead sulfate'), 'gypsum': ('石膏', 'Gypsum'), 'anhydrite': ('硫酸钙', 'Calcium sulfate'),
 'calcium_chloride': ('氯化钙', 'Calcium chloride'), 'magnesium_chloride': ('氯化镁', 'Magnesium chloride'),
 'cupric_chloride': ('氯化铜', 'Cupric chloride'), 'sodium_carbonate': ('纯碱', 'Soda ash'),
 'sodium_bicarbonate': ('小苏打', 'Baking soda'), 'potassium_carbonate': ('钾碱', 'Potash'),
 'sodium_hydroxide': ('烧碱', 'Caustic soda'), 'potassium_hydroxide': ('苛性钾', 'Caustic potash'),
 'alum': ('明矾', 'Alum'), 'sulfuric_acid': ('硫酸', 'Sulfuric acid'),
 'hydrochloric_acid': ('盐酸', 'Hydrochloric acid'), 'nitric_acid': ('硝酸', 'Nitric acid'),
 'sulfur_trioxide': ('三氧化硫', 'Sulfur trioxide'), 'ammonia': ('氨', 'Ammonia'), 'chlorine': ('氯气', 'Chlorine'),
 'nitrogen': ('氮气', 'Nitrogen'), 'lead': ('铅', 'Lead'),
}
for name, values in SUBSTANCES.items():
    t['substance.trtr.' + name] = values
lang(t)
print('Fluids data generated.')

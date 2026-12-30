"""Rare metals (com.trtr.raremetals; docs/014 alloy steel, docs/016): tungsten by the wet route, molybdenum, selenium."""
from model_kit.states import FACING_ANY
from model_kit.world import block_item, block_model, cuboid, display, variants
from trtr_gen import drops_self, item_model, lang, shaped, tag, unlock

SUBSTANCES = {
    'sodium_tungstate': ('钨酸钠', 'Sodium tungstate'), 'tungstic_acid': ('钨酸', 'Tungstic acid'),
    'molybdenum_trioxide': ('三氧化钼', 'Molybdenum trioxide'), 'molybdenum': ('钼', 'Molybdenum'),
    'ammonium_molybdate': ('钼酸铵', 'Ammonium molybdate'),
    'copper_selenide': ('硒化亚铜', 'Copper selenide'), 'selenium_dioxide': ('二氧化硒', 'Selenium dioxide'), 'selenium': ('硒', 'Selenium'),
}
lang({f'substance.trtr.{name}': words for name, words in SUBSTANCES.items()})

item_model('ammonium_molybdate')
lang({
    'item.trtr.ammonium_molybdate': ('钼酸铵', 'Ammonium Molybdate'),
    'tooltip.trtr.ammonium_molybdate': ('化验台上另一只手拿着它，只测含磷多少', 'Held in the other hand at the assay bench it tells the phosphorus alone'),
    'item.trtr.ferroalloy.mo': ('钼铁', 'Ferromolybdenum'),
})

# ---- selenium photocell: an iron plate under a brass ring, the coated disc inside; two terminals at the edge.
# Modelled on the wall to the north, looking south; FACING is the way it looks, so the turn is that of the wall behind.
item_model('selenium')
OPPOSITE = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west', 'up': 'down', 'down': 'up'}
plate = {'south': 'face', 'all': 'edge'}
rim = {'side': [2, 0, 14, 1], 'end': [2, 0, 14, 1]}
block_model('selenium_cell', [
    cuboid([2, 2, 0], [14, 14, 1.5], plate, uv={**rim, 'south': [2, 2, 14, 14], 'north': [2, 0, 14, 1]}),
    cuboid([3, 3, 1.5], [13, 4.5, 2.5], 'edge', uv={'all': [3, 1, 13, 2]}), cuboid([3, 11.5, 1.5], [13, 13, 2.5], 'edge', uv={'all': [3, 1, 13, 2]}),
    cuboid([3, 4.5, 1.5], [4.5, 11.5, 2.5], 'edge', uv={'all': [3, 1, 10, 2]}), cuboid([11.5, 4.5, 1.5], [13, 11.5, 2.5], 'edge', uv={'all': [3, 1, 10, 2]}),
    cuboid([5, 1, 0.5], [6.5, 2, 2], 'edge', uv={'all': [0, 0, 2, 2]}), cuboid([9.5, 1, 0.5], [11, 2, 2], 'edge', uv={'all': [0, 0, 2, 2]})],
    {'face': 'selenium_cell', 'edge': 'selenium_cell_edge'})
variants('selenium_cell', {f'facing={facing},power={power}': ('selenium_cell', FACING_ANY[OPPOSITE[facing]]) for facing in OPPOSITE for power in range(16)})
block_item('selenium_cell', shown=display(1.25, -0.5, 45, 2))
tag('block', 'mineable/pickaxe', ['trtr:selenium_cell'], 'minecraft')
drops_self('selenium_cell')
shaped('selenium_cell', ['G', 'S', 'P'], {'G': 'minecraft:glass_pane', 'S': 'selenium', 'P': 'iron_plate'})
unlock('selenium_cell', 'selenium')
lang({
    'item.trtr.selenium': ('硒', 'Selenium'), 'block.trtr.selenium_cell': ('硒光电池', 'Selenium Cell'),
    'tooltip.trtr.selenium': ('做光电池；丢进熔玻璃的窑，出红玻璃', 'Makes a photocell; dropped in the glass pot it turns the glass ruby red'),
    'tooltip.trtr.selenium_cell': ('读正面的光，灯光也算；有多亮，红石就有多强', 'Reads the light in front of it, lamps included: the brighter, the stronger the redstone'),
})

# What the notebook writes down when a reaction is first seen.
NOTES = {
    'wolframite_digestion': ('热碱液溶开了黑钨矿，锡石留在底下', 'Hot lye opened the wolframite and left the tin stone behind'),
    'tungstic_precipitation': ('酸一加，黄色的钨酸沉了下来', 'Acid brought down yellow tungstic acid'),
    'tungstic_calcination': ('钨酸烧成了三氧化钨', 'Tungstic acid burned to the oxide'),
    'molybdenite_roasting': ('辉钼矿焙成了黄白的氧化钼', 'Molybdenite roasted to a pale oxide'),
    'molybdenum_reduction': ('氢气把氧化钼变成了灰粉', 'Hydrogen turned the oxide to grey powder'),
    'ammonium_molybdate_formation': ('三氧化钼溶进了氨水', 'The oxide dissolved in ammonia water'),
    'selenide_roasting': ('烧阳极泥时冒出一股烂萝卜味的白烟', 'Roasting the slime gave a white smoke that stank of horseradish'),
    'selenium_precipitation': ('二氧化硫让水里沉出了红色的硒', 'Sulfur dioxide brought red selenium out of the water'),
    'magnetite_carbon_reduction': ('电弧下的木炭把磁铁矿还原成了铁', 'Under the arc, charcoal reduced magnetite to iron'),
}
lang({f'reaction.trtr.{name}': words for name, words in NOTES.items()})

print('Rare metals data generated.')

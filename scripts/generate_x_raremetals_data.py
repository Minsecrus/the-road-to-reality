"""Rare metals (com.trtr.raremetals; docs/014 alloy steel, docs/016): tungsten by the wet route, molybdenum."""
from trtr_gen import item_model, lang

SUBSTANCES = {
    'sodium_tungstate': ('钨酸钠', 'Sodium tungstate'), 'tungstic_acid': ('钨酸', 'Tungstic acid'),
    'molybdenum_trioxide': ('三氧化钼', 'Molybdenum trioxide'), 'molybdenum': ('钼', 'Molybdenum'),
    'ammonium_molybdate': ('钼酸铵', 'Ammonium molybdate'),
}
lang({f'substance.trtr.{name}': words for name, words in SUBSTANCES.items()})

item_model('ammonium_molybdate')
lang({
    'item.trtr.ammonium_molybdate': ('钼酸铵', 'Ammonium Molybdate'),
    'tooltip.trtr.ammonium_molybdate': ('化验台上另一只手拿着它，只测含磷多少', 'Held in the other hand at the assay bench it tells the phosphorus alone'),
    'item.trtr.ferroalloy.mo': ('钼铁', 'Ferromolybdenum'),
})

# What the notebook writes down when a reaction is first seen.
NOTES = {
    'wolframite_digestion': ('热碱液溶开了黑钨矿，锡石留在底下', 'Hot lye opened the wolframite and left the tin stone behind'),
    'tungstic_precipitation': ('酸一加，黄色的钨酸沉了下来', 'Acid brought down yellow tungstic acid'),
    'tungstic_calcination': ('钨酸烧成了三氧化钨', 'Tungstic acid burned to the oxide'),
    'molybdenite_roasting': ('辉钼矿焙成了黄白的氧化钼', 'Molybdenite roasted to a pale oxide'),
    'molybdenum_reduction': ('氢气把氧化钼变成了灰粉', 'Hydrogen turned the oxide to grey powder'),
    'ammonium_molybdate_formation': ('三氧化钼溶进了氨水', 'The oxide dissolved in ammonia water'),
    'magnetite_carbon_reduction': ('电弧下的木炭把磁铁矿还原成了铁', 'Under the arc, charcoal reduced magnetite to iron'),
}
lang({f'reaction.trtr.{name}': words for name, words in NOTES.items()})

print('Rare metals data generated.')

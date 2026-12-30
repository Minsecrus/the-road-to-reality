"""Rare metals (com.trtr.raremetals; docs/014 alloy steel, docs/016): tungsten by the wet route."""
from trtr_gen import lang

SUBSTANCES = {
    'sodium_tungstate': ('钨酸钠', 'Sodium tungstate'), 'tungstic_acid': ('钨酸', 'Tungstic acid'),
}
lang({f'substance.trtr.{name}': words for name, words in SUBSTANCES.items()})

# What the notebook writes down when a reaction is first seen.
NOTES = {
    'wolframite_digestion': ('热碱液溶开了黑钨矿，锡石留在底下', 'Hot lye opened the wolframite and left the tin stone behind'),
    'tungstic_precipitation': ('酸一加，黄色的钨酸沉了下来', 'Acid brought down yellow tungstic acid'),
    'tungstic_calcination': ('钨酸烧成了三氧化钨', 'Tungstic acid burned to the oxide'),
    'magnetite_carbon_reduction': ('电弧下的木炭把磁铁矿还原成了铁', 'Under the arc, charcoal reduced magnetite to iron'),
}
lang({f'reaction.trtr.{name}': words for name, words in NOTES.items()})

print('Rare metals data generated.')

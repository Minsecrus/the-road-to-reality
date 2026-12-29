"""Cross-module data: tags that tie one module's items into another module's rules."""
from trtr_gen import tag

# Mined ore lumps: what the bloomery's "break up a lump" recipe applies to.
tag('item', 'ore_lumps', ['trtr:ore_chunk', 'minecraft:raw_iron', 'minecraft:raw_copper', 'minecraft:raw_gold',
                          'trtr:malachite_chunk', 'trtr:tennantite_chunk', 'trtr:roasted_iron_ore'])
print('Cross-module links generated.')

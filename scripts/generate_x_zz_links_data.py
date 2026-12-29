"""Cross-module data: tags and texts that tie one module's items into another module's rules."""
from trtr_gen import lang, tag

lang({
    # The crucible furnace melts more than copper (lead, tin, silver, zinc): say which metal it is.
    'message.trtr.crucible_molten_other': ('%s液约 %s 锭', 'about %2$s ingots of molten %1$s'),
})

# Mined ore lumps: what the bloomery's "break up a lump" recipe applies to.
tag('item', 'ore_lumps', ['trtr:ore_chunk', 'minecraft:raw_iron', 'minecraft:raw_copper', 'minecraft:raw_gold',
                          'trtr:malachite_chunk', 'trtr:tennantite_chunk', 'trtr:roasted_iron_ore'])
# Coke is as good a carbon filler for electrodes as charcoal or coal (docs/014: anthracite or coke, with pitch).
tag('item', 'materials/carbon_filler', ['trtr:coke'])
print('Cross-module links generated.')

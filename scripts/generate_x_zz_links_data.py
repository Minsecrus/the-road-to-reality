"""Cross-module data: tags, texts and recipes that tie one module's items into another module's rules."""
from trtr_gen import lang, shapeless, tag, unlock, write

# Some thirty machine recipes (power, dressing, fluids, electric) ask for minecraft:iron_ingot, but the iron line ends in
# trtr:wrought_iron_bar (bloomery, forge, converter) and vanilla smelting is off: a bar trims to an ingot, 10 mol each.
# There is no way back from ingot to bar, so nothing can be laundered through it.
# The ingot keeps the bar's composition (latechem.IngotTrimRecipe), so trimming launders neither phosphorus nor slag.
write('data/trtr/recipe/iron_ingot_from_wrought_iron_bar.json', {'type': 'trtr:ingot_trim', 'category': 'misc'})
unlock('iron_ingot_from_wrought_iron_bar', 'wrought_iron_bar')

lang({
    # The crucible furnace melts more than copper (lead, tin, silver, zinc): say which metal it is.
    'message.trtr.crucible_molten_other': ('%s液约 %s 锭', 'about %2$s ingots of molten %1$s'),
})

# Mined ore lumps: what the bloomery's "break up a lump" recipe applies to.
tag('item', 'ore_lumps', ['trtr:ore_chunk', 'minecraft:raw_iron', 'minecraft:raw_copper', 'minecraft:raw_gold',
                          'trtr:malachite_chunk', 'trtr:tennantite_chunk', 'trtr:roasted_iron_ore'])
# Coke is as good a carbon filler for electrodes as charcoal or coal (docs/014: anthracite or coke, with pitch).
tag('item', 'materials/carbon_filler', ['trtr:coke'])
# Protective gear of the life module into the protective-equipment tags (docs/020 section 4, docs/029): with a
# trinket-slot mod installed these are what its slots accept, and life.Protection recognises tagged items of other mods.
tag('item', 'protective/apron', ['trtr:leather_apron'])
tag('item', 'protective/gloves', ['trtr:leather_gloves'])
tag('item', 'protective/mask', ['trtr:cloth_mask'])
# Geology's ore chunk and the vanilla raw ores it drops are ore chunks for the dressing chain (jaw crusher, edge runner,
# stone hammer). Sneaking with the hammer still assays instead of crushing: DressingEvents.hammer steps aside.
tag('item', 'ore_chunks', ['trtr:ore_chunk', 'minecraft:raw_iron', 'minecraft:raw_gold'])
print('Cross-module links generated.')

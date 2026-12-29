// The Road to Reality - KubeJS example (startup script).
// Copy to <instance>/kubejs/startup_scripts/. Startup scripts run once per game launch;
// everything here stays in effect until the game is restarted.
// Full reference: docs/029-integrations-world.md

// (a) Substances: id, formula, melting point K, boiling point K, colour, density g/cm3 (NaN = unknown).
//     Use ids of your own; an id that a TRTR module also defines returns the existing substance.
TRTR.substance('trtr:example_zinc', 'Zn', 693, 1180, 0xb8c0c8, 7.14)
TRTR.substance('trtr:example_zinc_oxide', 'ZnO', 2247, NaN, 0xf4f4f0, 5.61)

//     Reactions: integer coefficients, and both sides must balance or the reaction is refused.
//     crucibleReaction also adds it to the crucible's table, after the built-in reactions.
//     Temperature window in K; a maximum of 0 means "no upper limit".
TRTR.crucibleReaction('example_zinc_oxide_reduction',
  { 'trtr:example_zinc_oxide': 1, 'trtr:carbon': 1 },
  { 'trtr:example_zinc': 1, 'trtr:carbon_monoxide': 1 },
  1220, 0)
TRTR.crucibleMetal('trtr:example_zinc') // it pours with the metal instead of staying in the slag

// (b) Default composition of an item that carries no composition component, in mol per item.
TRTR.composition('minecraft:amethyst_shard', { 'trtr:silica': 1.0 })

// (c) Kiln: held at or above the temperature (K), the input becomes the same number of outputs.
TRTR.kiln('minecraft:cactus', 'minecraft:green_dye', 600)

// (d) Hardness on the Mohs-like scale of docs/003. '#' means a tag.
TRTR.rockHardness('minecraft:obsidian', 6.0)
TRTR.rockHardness('#minecraft:terracotta', 3.5)
TRTR.toolHardness('minecraft:golden_pickaxe', 2.8)
TRTR.toolSpeed('minecraft:golden_pickaxe', 1.5)

// (f) Disabled recipes: ids added here are removed on every data load; enableRecipe takes an id
//     back out of the list, including ids listed by data packs.
TRTR.disableRecipe('minecraft:blast_furnace')

// The same object is handed to this event, fired once after all startup scripts have loaded.
TRTREvents.register(event => {
  event.trtr.toolHardness('minecraft:golden_shovel', 2.8)
})

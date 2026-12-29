// The Road to Reality - KubeJS example (server script).
// Copy to <instance>/kubejs/server_scripts/. Server scripts run again on every /reload, and the
// recipe edits made here are recomputed each time, so this is the place to iterate on them.

TRTR.disableRecipe('minecraft:smoker')
// TRTR ships minecraft:furnace_minecart in its disabled list (data/trtr/trtr/disabled_recipes); bring it back:
TRTR.enableRecipe('minecraft:furnace_minecart')

// Rules registered with TRTR.composition / kiln / rockHardness / toolHardness are permanent for the
// session and would pile up on every /reload: keep those in startup scripts.

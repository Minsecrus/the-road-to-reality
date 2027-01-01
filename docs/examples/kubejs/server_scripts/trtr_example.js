// The Road to Reality - KubeJS example (server script).
// Copy to <instance>/kubejs/server_scripts/. Server scripts run again on every /reload, and the
// recipe edits made here are recomputed each time, so this is the place to iterate on them.

TRTR.disableRecipe('minecraft:smoker')
// Restore the amethyst spyglass from data/trtr/trtr/disabled_recipes/progression.json.
TRTR.enableRecipe('minecraft:spyglass')

// Rules registered with TRTR.composition / kiln / rockHardness / toolHardness are permanent for the
// session and would pile up on every /reload: keep those in startup scripts.

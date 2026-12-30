# Texture requests: fluids module

The textures of the fluids module painted by `scripts/paint_power_group_textures.py`, 16x16. The vessels, pipes,
valves, pump, gas holder and sensors have several textures or packed regions each; those are painted by
`scripts/paint_upgrade_world_textures.py`, which describes the regions next to each painter.

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/block/chimney.png` | block and item `chimney` | Sooty red brick, darker towards the inside edges. |
| `assets/trtr/textures/block/flue.png` | block and item `flue` | Brickwork with a square iron cleaning door, white dust around its edges. |
| `assets/trtr/textures/item/filter_cloth.png` | item `filter_cloth` | A folded square of coarse off-white woven cloth. |
| `assets/trtr/textures/item/form/<form>.png` | item `crystals` (salt, potash, saltpetre, filter cake, flue dust: one item, composition varies) | Grey shapes picked and tinted by composition; see electric.md. |
| `assets/trtr/textures/item/unfired_glazed_jar.png` | item `unfired_glazed_jar` | The `raw_jar` shape dusted with a grey ash slurry. |

Liquid surfaces share one grey sheet, `trtr:block/look/liquid`, tinted by the class of the liquid (docs/033); it is painted by
`scripts/paint_looks_textures.py`.

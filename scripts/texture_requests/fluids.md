# Texture requests: fluids module

The textures of the fluids module painted by `scripts/paint_power_group_textures.py`, 16x16. The vessels, pipes,
valves, pump, gas holder and sensors have several textures or packed regions each; those are painted by
`scripts/paint_upgrade_world_textures.py`, which describes the regions next to each painter.

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/block/chimney.png` | block and item `chimney` | Sooty red brick, darker towards the inside edges. |
| `assets/trtr/textures/block/flue.png` | block and item `flue` | Brickwork with a square iron cleaning door, white dust around its edges. |
| `assets/trtr/textures/item/filter_cloth.png` | item `filter_cloth` | A folded square of coarse off-white woven cloth. |
| `assets/trtr/textures/item/crystals.png` | item `crystals` (salt, potash, saltpetre, filter cake, flue dust: one item, composition varies) | A small heap of colourless to white angular crystals; neutral enough to stand for any salt. |
| `assets/trtr/textures/item/hearth_ash.png` | item `hearth_ash` | A heap of pale grey wood ash with a few black charcoal flecks. |
| `assets/trtr/textures/item/unfired_glazed_jar.png` | item `unfired_glazed_jar` | The `raw_jar` shape dusted with a grey ash slurry. |

Not requested: liquid surfaces. Vessels have no renderer for their contents yet; when one is added it
should tint a shared `trtr:block/liquid_still` texture by the solution.

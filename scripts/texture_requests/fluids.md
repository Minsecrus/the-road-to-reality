# Texture requests: fluids module

Every texture path the models of `scripts/generate_x_fluids_data.py` reference. None of them exist yet.
All are 16x16. Each block model uses its one texture on every face of every element, so the texture
should read as a plain material surface rather than a drawn picture of the object.

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/block/earthen_jar.png` | block `earthen_jar` (the bronze module's jar set down) | Matte orange-red unglazed earthenware, slightly sooty, matching the `jar` item. |
| `assets/trtr/textures/block/glazed_jar.png` | block and item `glazed_jar` | The same earthenware under a glossy greenish-brown ash glaze with a few drip streaks. |
| `assets/trtr/textures/block/wooden_bucket.png` | block and item `wooden_bucket` | Pale vertical wooden staves with one darker hoop band across the middle. |
| `assets/trtr/textures/block/large_barrel.png` | block and item `large_barrel` | Dark oak staves with two rusty iron hoops. |
| `assets/trtr/textures/block/stoneware_vat.png` | block and item `stoneware_vat` | Grey-brown salt-glazed stoneware, faintly speckled. |
| `assets/trtr/textures/block/lead_tank.png` | block and item `lead_tank` | Dull blue-grey lead sheet with soft dents and a soldered seam. |
| `assets/trtr/textures/block/iron_tank.png` | block and item `iron_tank` | Dark riveted wrought-iron plate, rivets along the edges. |
| `assets/trtr/textures/block/leaching_tank.png` | block and item `leaching_tank` | Rough pale planks stained grey by lye, with wooden pegs. |
| `assets/trtr/textures/block/evaporating_pan.png` | block and item `evaporating_pan` | Flat stoneware in warm grey with a white salt crust along the edges. |
| `assets/trtr/textures/block/crystallising_pond.png` | block and item `crystallising_pond` | Smooth grey stoneware with a few glints of small colourless crystals. |
| `assets/trtr/textures/block/filter_rack.png` | block and item `filter_rack` | Light wooden lath; the middle band of the texture is coarse off-white cloth weave. |
| `assets/trtr/textures/block/settling_tank.png` | block and item `settling_tank` | Planks with a muddy brown tide line a third of the way up. |
| `assets/trtr/textures/block/retort.png` | block and item `retort` | Heat-darkened stoneware, sooty towards the bottom. |
| `assets/trtr/textures/block/condenser.png` | block and item `condenser` | Bright copper coil turns over a darker copper background, a little green verdigris. |
| `assets/trtr/textures/block/absorption_tower.png` | block and item `absorption_tower` | Stoneware cylinder wall with a square grille through which dark coke packing shows. |
| `assets/trtr/textures/block/wooden_trough.png` | block and item `wooden_trough` | Wet, darkened planks running lengthwise. |
| `assets/trtr/textures/block/ceramic_pipe.png` | block and item `ceramic_pipe` | Brown salt-glazed stoneware pipe with a lighter collar ring. |
| `assets/trtr/textures/block/lead_pipe.png` | block and item `lead_pipe` | Soft grey lead with a wiped solder joint. |
| `assets/trtr/textures/block/cast_iron_pipe.png` | block and item `cast_iron_pipe` | Black cast iron with a bolted flange ring. |
| `assets/trtr/textures/block/pump.png` | block and item `pump` | Cast-iron pump body, a brass cylinder band and a bolt circle. |
| `assets/trtr/textures/block/valve.png` | block and item `valve` | Cast-iron body with a red-painted handwheel. |
| `assets/trtr/textures/block/redstone_valve.png` | block and item `redstone_valve` | The same body with a small redstone-red actuator box instead of the wheel. |
| `assets/trtr/textures/block/chimney.png` | block and item `chimney` | Sooty red brick, darker towards the inside edges. |
| `assets/trtr/textures/block/flue.png` | block and item `flue` | Brickwork with a square iron cleaning door, white dust around its edges. |
| `assets/trtr/textures/block/gas_pipe.png` | block and item `gas_pipe` | Thin dark iron tube with a tarred joint, visibly slimmer than `cast_iron_pipe`. |
| `assets/trtr/textures/block/gas_holder.png` | block and item `gas_holder` | Riveted iron bell plate above a band of dark water seal. |
| `assets/trtr/textures/block/float_switch.png` | block and item `float_switch` | Small wooden box with a cork float and a redstone dot. |
| `assets/trtr/textures/block/hydrometer_switch.png` | block and item `hydrometer_switch` | Glass tube with a graduated paper scale and a redstone dot. |
| `assets/trtr/textures/block/pressure_switch.png` | block and item `pressure_switch` | Brass diaphragm box with a round gauge face and a redstone dot. |
| `assets/trtr/textures/item/filter_cloth.png` | item `filter_cloth` | A folded square of coarse off-white woven cloth. |
| `assets/trtr/textures/item/crystals.png` | item `crystals` (salt, potash, saltpetre, filter cake, flue dust: one item, composition varies) | A small heap of colourless to white angular crystals; neutral enough to stand for any salt. |
| `assets/trtr/textures/item/hearth_ash.png` | item `hearth_ash` | A heap of pale grey wood ash with a few black charcoal flecks. |
| `assets/trtr/textures/item/unfired_glazed_jar.png` | item `unfired_glazed_jar` | The `raw_jar` shape dusted with a grey ash slurry. |

Not requested: liquid surfaces. Vessels have no renderer for their contents yet; when one is added it
should tint a shared `trtr:block/liquid_still` texture by the solution.

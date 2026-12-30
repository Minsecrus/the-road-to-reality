# Texture requests: ironworks module (M4a)

The item sprites of `scripts/generate_m4a_ironworks_data.py`. Block models and the textures they use come from
`scripts/ironworks_models.py`, `scripts/paint_ironworks_textures.py` and `scripts/paint_upgrade_fire_textures.py`.
All are 16x16, under `assets/trtr/textures/`.

| Path | Used by | Description |
|---|---|---|
| `item/coke.png` | item `coke` | A silvery-grey, porous, angular lump; lighter and more metallic than coal. |
| `item/coal_tar_pitch.png` | item `coal_tar_pitch` | A glossy black lump with a conchoidal break, like dull obsidian. |
| `item/raw_silica_brick.png` | item `raw_silica_brick` | An unfired pale grey-white brick of crushed quartz bonded with lime. |
| `item/silica_brick.png` | item `silica_brick` | A fired straw-yellow brick with a fine sugary grain. |
| `item/raw_dolomite_brick.png` | item `raw_dolomite_brick` | An unfired grey brick, slightly crumbly. |
| `item/dolomite_brick.png` | item `dolomite_brick` | A fired chalky grey-white brick. |
| `item/spiegeleisen.png` | item `spiegeleisen` | A pig like pig iron but with bright, mirror-like crystal facets on the break. |
| `item/blast_furnace_slag.png` | item `blast_furnace_slag` | A glassy grey-green lump with bubbles, like dull obsidian. |
| `item/molding_sand.png` | item `molding_sand` | A small heap of dark, damp, coal-blackened sand. |
| `item/molding_flask.png` | item `molding_flask` | An open wooden frame with two handles, seen from above at an angle. |
| `item/wooden_pattern.png` | item `wooden_pattern` | A smooth pale wooden shape (a small wheel) with a lifting peg. |
| `item/sand_mold.png` | item `sand_mold` | A wooden flask filled with dark sand, a cavity and pouring hole in the top. |
| `item/cast_iron_pot.png` | item `cast_iron_pot` | A round-bellied black iron pot with three stubby legs. |
| `item/fire_grate.png` | item `fire_grate` | A square dark iron grid of parallel bars. |
| `item/gear_blank.png` | item `gear_blank` | A thick dark iron disc with a hub and no teeth yet. |
| `item/mill_roll.png` | item `mill_roll` | A thick grey iron cylinder with a narrower neck at each end. |
| `item/rough_cylinder.png` | item `rough_cylinder` | A hollow dark iron cylinder with flanges and a rough sandy bore. |
| `item/machine_frame.png` | item `machine_frame` | A dark cast-iron bed casting with two legs and ribbed sides. |
| `item/jaw_plate.png` | item `jaw_plate` | A slab of steel with a row of sharp vertical teeth on its face. |
| `item/rabble.png` | item `rabble` | A long iron bar with a hooked, flattened end. |
| `item/sampling_spoon.png` | item `sampling_spoon` | A small iron ladle on a long thin handle. |
| `item/angle_iron.png` | item `angle_iron` | A length of L-section steel seen end-on at an angle. |
| `item/i_beam.png` | item `i_beam` | A length of I-section steel seen end-on at an angle. |
| `item/steel_rail.png` | item `steel_rail` | A length of flat-bottomed rail section with a bright running surface. |
| `item/safety_valve.png` | item `safety_valve` | A small brass valve with a lever and a weight on its end. |
| `item/pressure_gauge.png` | item `pressure_gauge` | A round brass-cased dial with a needle. |
| `item/water_gauge.png` | item `water_gauge` | A vertical glass tube between two brass fittings, half full of water. |
| `item/turned_bushing.png` | item `turned_bushing` | A short bright copper tube with clean turned ends. |
| `item/crude_lead_screw.png` | item `crude_lead_screw` | An iron rod with a coarse, slightly uneven hand-cut thread. |
| `item/lead_screw.png` | item `lead_screw` | An iron rod with an even machine-cut thread. |
| `item/precision_lead_screw.png` | item `precision_lead_screw` | A bright steel rod with a fine, perfectly even thread. |
| `item/steel_shaft.png` | item `steel_shaft` | A bright turned steel shaft with a keyway. |
| `item/bored_cylinder.png` | item `bored_cylinder` | The cylinder casting with a mirror-bright bore. |
| `item/cut_gear.png` | item `cut_gear` | A dark iron gear with crisp machined teeth. |
| `item/machined_frame.png` | item `machined_frame` | The frame casting with bright planed ways along the top. |
| `item/bearing.png` | item `bearing` | A bright steel ring inside a split housing. |
| `item/valve_gear.png` | item `valve_gear` | A small steel slide valve with ground faces and a rod. |

Not requested: pig iron is the `pig_iron` of the bloomery module; steel bars, plates and pipes are the forge module's `wrought_iron_bar`, `iron_plate` and
`iron_pipe` carrying a steel composition; cast iron pipe and the cast anvil are the fluids and forge modules' items.
Patterns and sand moulds have one sprite per casting, painted by `scripts/paint_upgrade_fire_textures.py`.

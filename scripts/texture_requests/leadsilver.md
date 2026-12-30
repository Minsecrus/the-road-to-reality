# Texture requests: leadsilver module (M3d)

Every texture path the models of `scripts/generate_m3d_leadsilver_data.py` reference. None of them exist yet.
All are 16x16.

## Items

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/item/lead_ingot.png` | item `lead_ingot` | A cast ingot in the shape of the vanilla copper ingot: dull blue-grey, soft-looking, with a darker tarnished top edge. |
| `assets/trtr/textures/item/crude_lead.png` | item `crude_lead` | The same ingot, rougher: a pitted grey surface with a few bright silvery specks (the silver it still holds). |
| `assets/trtr/textures/item/lead_sheet.png` | item `lead_sheet` | A flat rolled sheet seen at an angle, matte blue-grey with one curled corner. |
| `assets/trtr/textures/item/solder.png` | item `solder` | A thin cast stick, brighter and whiter than lead, with a soft sheen. |
| `assets/trtr/textures/item/tint/liquation_cake.png` (grey body, tinted by composition; `tint/liquation_cake_outline.png` over it) | item `liquation_cake` | A round flat cake of metal, copper-brown mottled with grey lead patches. |
| `assets/trtr/textures/item/silver_button.png` | item `silver_button` | A small bright silver bead, slightly flattened underneath, with one white highlight. |
| `assets/trtr/textures/item/silver_ingot.png` | item `silver_ingot` | A cast ingot in the vanilla ingot shape, bright white silver, cooler and lighter than iron. |
| `assets/trtr/textures/item/zinc_ingot.png` | item `zinc_ingot` | A cast ingot, pale bluish-white with a faint crystalline (spangled) surface. |
| `assets/trtr/textures/item/brass_ingot.png` | item `brass_ingot` | A cast ingot, bright yellow, yellower and less red than bronze or gold. |
| `assets/trtr/textures/item/bone_ash.png` | item `bone_ash` | A small heap of chalky white-grey powder with a few unburnt bone flecks. |
| `assets/trtr/textures/item/cupel.png` | item `cupel` | A shallow, thick-walled dish pressed from bone ash: off-white, matte, seen slightly from above. |
| `assets/trtr/textures/item/spent_cupel.png` | item `spent_cupel` | The same dish stained yellow-orange to brown where it has soaked up litharge, darker in the bowl. |
| `assets/trtr/textures/item/mercury_flask.png` | item `mercury_flask` | The vanilla glass bottle, half full of mirror-bright liquid metal with a sharp convex meniscus, stoppered. |
| `assets/trtr/textures/item/sulfur.png` | item `sulfur` | A lump of bright lemon-yellow crystals, slightly translucent at the edges. |
| `assets/trtr/textures/item/green_vitriol.png` | item `green_vitriol` | A cluster of pale blue-green crystals with a little rusty yellow-brown crust. |
| `assets/trtr/textures/item/cementation_crucible.png` | item `cementation_crucible` | The `crucible` item with a clay lid luted on: a grey-brown clay seam around the rim. One texture serves sealed and fired. |

## Blocks

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/block/lead_pan.png` | block `lead_pan`: bottom and the four low walls of a shallow pan (14x6x14), and particles | Dark forged iron, soot-blackened, with a few hammer marks. |
| `assets/trtr/textures/block/lead_pan_melt.png` | block `lead_pan`: the surface inside the pan (model uses `cutout`) | Looking down into the pan: a dull grey skin of lead with a brighter patch in the middle. Fully transparent pixels are fine around the edge. |
| `assets/trtr/textures/block/cupellation_hearth_front.png` | block `cupellation_hearth`, front, unlit | Brickwork with an arched fire-mouth, dark and empty; like `annealing_oven_front` but squatter. |
| `assets/trtr/textures/block/cupellation_hearth_front_lit.png` | block `cupellation_hearth`, front, lit | The same with a bright orange-white fire in the mouth. |
| `assets/trtr/textures/block/cupellation_hearth_side.png` | block `cupellation_hearth`, sides and back | Plain red brickwork, sooty towards the top. |
| `assets/trtr/textures/block/cupellation_hearth_top.png` | block `cupellation_hearth`, top, `flash=false` | Brick rim around a shallow hearth with the off-white cupel dish sitting in the middle. |
| `assets/trtr/textures/block/cupellation_hearth_top_flash.png` | block `cupellation_hearth`, top, `flash=true` | The same, with a bright white-silver bead shining in the cupel: the flash that ends cupellation. |
| `assets/trtr/textures/block/zinc_retort_front.png` | block `zinc_retort`, front, unlit | Brickwork with a small fire-mouth at mid height and, below it, a dark opening showing the lip of the condensing pot. |
| `assets/trtr/textures/block/zinc_retort_front_lit.png` | block `zinc_retort`, front, lit | The same with fire in the mouth. |
| `assets/trtr/textures/block/zinc_retort_side.png` | block `zinc_retort`, sides and back | Red brickwork with a band of clay luting near the bottom. |
| `assets/trtr/textures/block/zinc_retort_top.png` | block `zinc_retort`, top | Brick rim around the round clay bottom of an inverted pot, with a small luted charging hole. |
| `assets/trtr/textures/block/weathering_bed_frame.png` | block `weathering_bed`: floor and the four walls of a low open box (16x8x16), and particles | Weathered grey-brown planks, stained rusty yellow near the bottom. |
| `assets/trtr/textures/block/weathering_bed_heap.png` | block `weathering_bed`: the surface inside the box | Looking down on a heap of broken brassy-yellow ore, rusty and crusted with pale green and blue-white bloom. |

Not requested: `lead_pipe` is the fluids module's block and is already listed in `fluids.md`. Crude lead, solder,
brass and liquation cakes carry their composition as a component and use one texture each.

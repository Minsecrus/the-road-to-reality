# Texture requests: chemworks module

Every texture path the models of `scripts/generate_m4b_chemworks_data.py` reference. All are 16x16 and painted: the
cement items, formwork boards and concrete by `scripts/paint_metals_group_textures.py`, everything else by
`scripts/paint_upgrade_chem_textures.py`.

Device sprites are elevations: the machine seen straight on at one pixel per model unit, so row r shows height 16 - r.
The model takes each face from the part of the elevation in front of it. Check changes with
`python scripts/render_models.py chemworks`, which draws every model from two corners and verifies all references.

| Path | Description |
|---|---|
| `assets/trtr/textures/block/formwork.png` | Rough planks braced with a cross batten, grey cement stains. |
| `assets/trtr/textures/block/fresh_concrete.png` | Wet dark grey slurry with pebbles showing through. |
| `assets/trtr/textures/block/fresh_reinforced_concrete.png` | The same slurry with rusty bar ends poking out in a grid. |
| `assets/trtr/textures/block/cast_concrete.png` | Pale grey concrete with faint board marks and a few air holes. |
| `assets/trtr/textures/block/reinforced_concrete.png` | The same concrete, slightly darker, with four small bar ends near the corners. |
| `assets/trtr/textures/item/cement_raw_mix.png` | A heap of coarse pale stone chips mixed with brown clay. |
| `assets/trtr/textures/item/cement_raw_meal.png` | A smooth heap of pale beige powder. |
| `assets/trtr/textures/item/tint/cement_clinker.png` (grey body, tinted by composition; `tint/cement_clinker_outline.png` over it) | A few dark grey-green rounded nodules. |
| `assets/trtr/textures/item/ground_clinker.png` | A heap of dark grey powder. |
| `assets/trtr/textures/item/cement.png` | A tied paper-brown sack with grey powder at the mouth. |
| `assets/trtr/textures/item/reinforcing_bar.png` | A diagonal ribbed iron bar, lightly rusted. |
| `assets/trtr/textures/item/nitre_dirt.png` | A crumbly heap of grey-brown earth with white crystalline crusts. |
| `assets/trtr/textures/item/saltpeter.png` | A heap of long white needle crystals. |
| `assets/trtr/textures/item/salt_cake.png` | A broken greyish-white salt cake, dense and dull. |
| `assets/trtr/textures/item/black_ash_charge.png` | Mixed lumps: white salt, pale stone and black coal dust. |
| `assets/trtr/textures/item/black_ash.png` | A fused dark grey-black porous lump. |
| `assets/trtr/textures/item/soda_ash.png` | A heap of fine white powder, slightly grey. |
| `assets/trtr/textures/item/caustic_soda.png` | White waxy pellets, faintly wet-looking. |
| `assets/trtr/textures/item/bleaching_powder.png` | A small hooped tub heaped with off-white powder with a greenish cast. |
| `assets/trtr/textures/item/platinum_net.png` | A folded square of fine silvery wire gauze. |
| `assets/trtr/textures/item/vanadium_catalyst.png` | Small orange-brown extruded pellets. |
| `assets/trtr/textures/item/vanadium_slag.png` | A dense near-black slag lump with bronze glints. |
| `assets/trtr/textures/item/ground_vanadium_slag.png` | A heap of the same slag ground to dark powder. |
| `assets/trtr/textures/item/vanadium_charge.png` | Dark slag powder mixed with white soda. |
| `assets/trtr/textures/item/roasted_vanadium_slag.png` | The lump fired brick-brown with yellow specks. |
| `assets/trtr/textures/block/formwork_top.png` | The shuttering from above: board edges on two sides, struts wedged between them. |
| `assets/trtr/textures/block/cement_kiln_front.png` | Iron firing hood with a round mouth lined with firebrick, black bore; the girth gear shows beyond it. |
| `assets/trtr/textures/block/cement_kiln_side.png` | Hood, red-leaded drum, toothed girth gear, riding tyre on its roller, meal hopper, bed beam (hood on the left). |
| `assets/trtr/textures/block/cement_kiln_back.png` | Bolted end plate of the drum with the drive coupling, hopper above. |
| `assets/trtr/textures/block/cement_kiln_top.png` | The same from above, open hopper with meal dust, grey dust on the drum. |
| `assets/trtr/textures/block/nitre_bed_side.png` | Grey weathered boards between corner posts, damp at the foot, white bloom at the seams. |
| `assets/trtr/textures/block/nitre_bed_top.png` | Dark compost with straw, white bloom creeping in from the board edges. |
| `assets/trtr/textures/block/bell_jar_glass.png` | Translucent greenish glass: knob, shoulder, wall with a window reflection, thick ground foot. |
| `assets/trtr/textures/block/bell_jar_dish.png` | Stoneware dish on a stem, scorched floor with a rim of sublimed sulfur. |
| `assets/trtr/textures/block/sulfur_burner_front.png` | Refractory brick face, arch over the mouth, iron sill (`_lit`: blue and yellow light on the edges). |
| `assets/trtr/textures/block/sulfur_burner_front_lit.png` | See above. |
| `assets/trtr/textures/block/sulfur_burner_side.png` | Refractory brickwork with an iron tie band and yellow sulfur stains. |
| `assets/trtr/textures/block/sulfur_burner_top.png` | Brick crown around an iron gas outlet. |
| `assets/trtr/textures/block/sulfur_burner_hearth.png` | Sooty back wall (rows 0-6), floor with a spent iron tray (rows 8-14), tray edge (row 15). |
| `assets/trtr/textures/block/sulfur_burner_hearth_lit.png` | The same lit blue, molten sulfur in the tray. |
| `assets/trtr/textures/block/sulfur_burner_flame.png` | Cutout: two strips of blue sulfur flame with pale tips. |
| `assets/trtr/textures/block/lead_chamber_front.png` | Lead sheet in a timber frame, sight glass stained brown, draw-off spout. |
| `assets/trtr/textures/block/lead_chamber_side.png` | Lead sheet with wiped solder seams in a timber frame, round gas flange. |
| `assets/trtr/textures/block/lead_chamber_top.png` | The same from above, gas flange in the middle. |
| `assets/trtr/textures/block/glover_tower_front.png` | Lead shaft on dark acid bricks, opening onto wet broken flint, dark acid runs. |
| `assets/trtr/textures/block/glover_tower_side.png` | The same wall closed, with a pipe stub. |
| `assets/trtr/textures/block/glover_tower_top.png` | Open lead tank of brown acid with drip holes and a feed pipe. |
| `assets/trtr/textures/block/gay_lussac_tower_front.png` | Slim round lead shaft in iron hoops, painted gauge scale, pale yellow acid runs. |
| `assets/trtr/textures/block/gay_lussac_tower_side.png` | The same with a pipe stub. |
| `assets/trtr/textures/block/gay_lussac_tower_top.png` | Tray, hoops, domed cap and vent from above. |
| `assets/trtr/textures/block/gay_lussac_tower_glass.png` | Cutout gauge tube: clear above, amber acid below. |
| `assets/trtr/textures/block/contact_converter_front.png` | Riveted iron shell with bolted flanges, catalyst drawer with a brass pull, manhole with a mica peephole. |
| `assets/trtr/textures/block/contact_converter_side.png` | The same shell with a pipe stub, heat colours towards the bottom, sooty legs. |
| `assets/trtr/textures/block/contact_converter_top.png` | Bolted flange, stepped dome and vent from above. |
| `assets/trtr/textures/block/carbonating_tower_front.png` | Stoneware rings with cooling ribs, white soda crusts, wooden scraping door and a trough. |
| `assets/trtr/textures/block/carbonating_tower_side.png` | The same rings with a pipe stub. |
| `assets/trtr/textures/block/carbonating_tower_top.png` | Perforated tray inside the rim, soda crusts, a dusting of soda in the trough. |
| `assets/trtr/textures/block/bleach_chamber_front.png` | Tarred boards between posts, pale door in a lead frame, white powder sifting out under it. |
| `assets/trtr/textures/block/bleach_chamber_side.png` | Tarred boards with a gas flange, lead eaves. |
| `assets/trtr/textures/block/bleach_chamber_top.png` | Overlapping lead sheets stepping up to a ridge. |
| `assets/trtr/textures/block/lead_evaporating_pan_side.png` | Rolled lead rim with white sulfate runs, sooty bottom, iron bearer bars. |
| `assets/trtr/textures/block/lead_evaporating_pan_top.png` | Inside of the pan: dull lead with white tide marks around a damp middle. |

# Texture requests: environment module

Every texture path the models of `scripts/generate_x_environment_data.py` reference. None of them exist yet.
All are 16x16.

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/block/pond_side.png` | blocks `neutralization_pond`, `tailings_pond` (sides) | A low basin wall of fired brick, mortar joints stained by a pale tide mark two thirds of the way up. |
| `assets/trtr/textures/block/pond_bottom.png` | both ponds (bottom) | Plain fired brick laid flat, darker and damp. |
| `assets/trtr/textures/block/neutralization_pond_top.png` | block `neutralization_pond` (top) | A brick rim two pixels wide around milky, whitish lime water with a few undissolved white lumps. |
| `assets/trtr/textures/block/tailings_pond_top.png` | block `tailings_pond` (top) | The same brick rim around grey-brown muddy water, with a paler band of settled silt along one edge. |
| `assets/trtr/textures/block/sulfide_waste.png` | block `sulfide_waste` | A heap of dull grey-yellow caked waste (Leblanc "galligu"), crumbly, with darker damp patches and a few sulfur-yellow specks. |
| `assets/trtr/textures/block/slag_bricks.png` | block `slag_bricks` | Cast slag bricks in a running bond: glassy dark grey-black with a faint bluish sheen and small gas pits, thin pale joints. |
| `assets/trtr/textures/block/slag_paving.png` | block `slag_paving` | Rolled road metal: crushed dark slag and lighter gravel packed flat, like a darker, tighter `minecraft:gravel`. |
| `assets/trtr/textures/item/ground_slag.png` | item `ground_slag` | A small heap of fine grey powder, slightly glassy, in the style of the other powder items. |
| `assets/trtr/textures/item/iron_red_pigment.png` | item `iron_red_pigment` | A small heap of deep brick-red powder (iron oxide red), darker and redder than `ochre`. |

池子内壁、石灰堆、尾矿水面、硫化钙废渣的顶面和铺路料的侧面由 `scripts/paint_upgrade_world_textures.py` 绘制。

# rockbreak 模块贴图需求

模型由 `scripts/generate_m2c_rockbreak_data.py` 生成，以下贴图尚未绘制（均为 16×16）。
岩石裂纹不需要贴图：用的是原版的方块破坏进度覆盖层。

炮眼、支柱、棚梁和拱的顶面、底面由 `scripts/paint_upgrade_mech_textures.py` 绘制（`block/mech_*`），模型由 `scripts/model_kit/mech.py` 拼出。
下面只列仍由 `scripts/paint_forge_group_textures.py` 绘制的贴图。

## 方块 `assets/trtr/textures/block/`

| 路径 | 画面 |
|---|---|
| `trtr:block/rubble` | 碎石堆：大小不一的灰色棱角碎石挤在一起，缝隙深色，四方连续（顶面和侧面共用） |
| `trtr:block/masonry_arch` | 石砌拱：楔形方石错缝砌成的弧形砌体，灰白石料、深灰砂浆缝，四方连续 |

## 物品 `assets/trtr/textures/item/`

| 路径 | 画面 |
|---|---|
| `trtr:item/wooden_wedge` | 木楔：一头厚一头薄的浅色木片，斜放 |
| `trtr:item/black_powder` | 黑火药：一小堆炭黑色粗粉，带几点灰白和淡黄颗粒 |
| `trtr:item/fuse` | 引线：盘成一圈的灰白细绳，一端散开 |
| `trtr:item/creative_rock_drill` | 测试钎子：一根斜放的钢钎，尖端发亮，带紫色高光以示是创造模式物品（handheld 持握） |
| `trtr:item/stone_blank` | 石坯：沿层理劈下的不规整厚石板，边缘毛糙，灰黄色 |
| `trtr:item/squared_stone` | 方石：凿平六面的长方石块，棱角分明，表面有细密凿痕 |
| `trtr:item/cut_stone_slab` | 石板：薄而平的方形石板，斜视可见厚度 |
| `trtr:item/millstone_wheel` | 磨盘：圆形石盘，中心有方孔，盘面放射状凿槽 |

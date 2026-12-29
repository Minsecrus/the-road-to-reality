# rockbreak 模块贴图需求

模型由 `scripts/generate_m2c_rockbreak_data.py` 生成，以下贴图尚未绘制（均为 16×16）。
岩石裂纹不需要贴图：用的是原版的方块破坏进度覆盖层。

## 方块 `assets/trtr/textures/block/`

| 路径 | 画面 |
|---|---|
| `trtr:block/rubble` | 碎石堆：大小不一的灰色棱角碎石挤在一起，缝隙深色，四方连续（顶面和侧面共用） |
| `trtr:block/drill_hole` | 带炮眼的岩石：普通石头纹理，正中一个 3×3 像素的深色圆孔，孔沿略亮 |
| `trtr:block/drill_hole_tamped` | 同上，圆孔被灰褐色黏土（炮泥）塞平，中间露出一小截浅色引线头 |
| `trtr:block/drill_hole_lit` | 同 tamped，引线头是橙黄色火星，周围一圈暗红微光 |
| `trtr:block/timber_prop_side` | 木支柱/木棚梁侧面：去皮原木的纵向木纹，浅褐色，有几道裂纹和节疤 |
| `trtr:block/timber_prop_end` | 木支柱/木棚梁端面：原木横截面，年轮，边缘一圈深色（只用到中间 6×6 与 8×6 的区域） |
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

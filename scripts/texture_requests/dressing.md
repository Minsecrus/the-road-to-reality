# 贴图需求：选矿模块（dressing）

模型由 `scripts/generate_x_dressing_data.py` 生成，全部是静态方块模型（运转时靠粒子和声音提示）。
下列贴图尚未绘制，均为 16×16，路径相对 `src/main/resources/assets/trtr/textures/`。

选矿设备的方块贴图大多由 `scripts/paint_upgrade_mech_textures.py` 绘制（`block/mech_*`），模型由 `scripts/model_kit/mech.py` 拼出并写明 UV。
尾矿的图标也在那里：灰度沙堆 `item/tailings` 按成分染色，描边和杂粒在 `item/tailings_outline`。
下面只列仍由 `scripts/paint_lime_group_textures.py` 绘制的贴图。

## 方块

| 路径 | 画面 |
|---|---|
| `block/ore_sorting_table_top.png` | 分拣台台面：磨平的灰石板，上面散着几粒碎石屑和一道刮痕 |
| `block/ore_mortar_side.png` | 石臼外壁：凿痕粗糙的灰色花岗岩 |
| `block/ore_sluice.png` | 溜槽木板：被水泡深的湿木板，顺纹，板缝处有泥沙 |
| `block/roast_heap_side.png` | 焙烧垛侧面：下面一层横码的木柴端头，上面压着灰褐色碎矿 |
| `block/roast_heap_top.png` | 焙烧垛顶面：堆满的碎矿，夹着几点黄色硫化物闪光 |
| `block/roast_heap_side_lit.png` | 点着的焙烧垛侧面：柴层烧红，矿层的缝里透出橙色火光 |
| `block/roast_heap_top_lit.png` | 点着的焙烧垛顶面：矿块发暗红，表面结着一圈圈黄白色的硫华 |

## 物品

| 路径 | 画面 |
|---|---|
| `item/flotation_reagent.png` | 浮选药剂：小陶罐，罐口露出琥珀色的稠膏 |
| `item/gold_pan.png` | 淘金盘：浅口木盘，盘底有一道深色重砂 |
| `item/hand_lodestone.png` | 天然磁石：一块黑灰色的磁铁矿，一端吸着一撮铁砂 |

# settlers（移民与经济）模块贴图需求

模型由 `scripts/generate_x_settlers_data.py` 生成，以下贴图尚未绘制。除居民皮肤外均为 16×16。

## 物品 `assets/trtr/textures/item/`

| 路径 | 画面 |
|---|---|
| `trtr:item/work_tag` | 工牌：一块竖长的小木牌，顶端穿孔系一小段麻绳，牌面有两三道刀刻的短横线 |
| `trtr:item/charge_sheet` | 配料单：一片浅色薄木板（或树皮），上面用炭条画着几行短记号和一个小炉子的轮廓 |
| `trtr:item/coin` | 铜币：两三枚叠在一起的圆形铜钱，中间方孔，铜红色，边缘略亮 |
| `trtr:item/raw_coin_mold` | 币范生坯：灰褐色湿黏土方板，面上压出一排四五个带浇道相连的圆形币腔 |
| `trtr:item/coin_mold` | 币范：同上形状，烧成后的砖红色陶板，币腔内颜色略深 |
| `trtr:item/storage_flag` | 仓库旗：细木杆上一面小旗，土黄色旗面，中间一个深色箱子记号 |
| `trtr:item/gather_flag` | 采集旗：同样的杆和旗，草绿色旗面，中间一个篮子记号 |
| `trtr:item/field_flag` | 田旗：麦黄色旗面，中间一株麦穗记号 |
| `trtr:item/forest_flag` | 林旗：深绿色旗面，中间一棵树记号 |
| `trtr:item/heap_flag` | 柴堆场旗：炭灰色旗面，中间一团橙色火苗记号 |
| `trtr:item/work_order` | 订单：一张浅色薄木板，上端钉着一截麻绳，板面炭笔画着一个小锤子和两道短横线（未绘制） |

## 方块 `assets/trtr/textures/block/`

| 路径 | 画面 |
|---|---|
| `trtr:block/flag_pole` | 旗杆与摊位立柱：去皮的浅色原木杆，竖向木纹，可平铺 |
| `trtr:block/market_stall_counter` | 集市摊位柜台：横向拼接的旧木板，有木纹和两条深色接缝 |
| `trtr:block/market_stall_awning` | 集市摊位棚顶：红白相间的宽条纹粗布 |

## 实体 `assets/trtr/textures/entity/`

| 路径 | 画面 |
|---|---|
| `trtr:textures/entity/settler.png` | 居民：64×64，原版玩家皮肤布局（宽臂）。**衣服部分画成浅灰到白的灰度**（渲染时整张乘上居民的衣色，行商是暗红色），所以皮肤和头发也会被染色：脸和手用中性的浅灰，五官用深灰线条；短上衣、长裤、系带的简单轮廓，袖口和下摆有一道较深的边 |

旗面、摊位的正面、檐边和货物由 `scripts/paint_upgrade_world_textures.py` 绘制，分区写在脚本里。

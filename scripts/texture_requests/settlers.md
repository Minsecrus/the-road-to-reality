# settlers（移民与经济）模块贴图需求

模型由 `scripts/generate_x_settlers_data.py` 生成，贴图由 `scripts/paint_settlement_group_textures.py` 绘制。除居民皮肤和界面外均为 16×16。

## 物品 `assets/trtr/textures/item/`

| 路径 | 画面 |
|---|---|
| `trtr:item/work_tag` | 工牌：一块竖长的小木牌，顶端穿孔系一小段麻绳，牌面有两三道刀刻的短横线 |
| `trtr:item/charge_sheet` | 配料单：一片浅色薄木板（或树皮），上面用炭条画着几行短记号和一个小炉子的轮廓 |
| `trtr:item/coin` | 铜币：两三枚叠在一起的圆形铜钱，中间方孔，铜红色，边缘略亮 |
| `trtr:item/coin_silver` | 银币：和铜币同形，银白色 |
| `trtr:item/coin_gold` | 金币：和铜币同形，金黄色 |
| `trtr:item/raw_coin_mold` | 币范生坯：灰褐色湿黏土方板，面上压出一排四五个带浇道相连的圆形币腔 |
| `trtr:item/coin_mold` | 币范：同上形状，烧成后的砖红色陶板，币腔内颜色略深 |
| `trtr:item/storage_flag` | 仓库旗：细木杆上一面小旗，土黄色旗面，中间一个深色箱子记号 |
| `trtr:item/gather_flag` | 采集旗：同样的杆和旗，草绿色旗面，中间一个篮子记号 |
| `trtr:item/field_flag` | 田旗：麦黄色旗面，中间一株麦穗记号 |
| `trtr:item/forest_flag` | 林旗：深绿色旗面，中间一棵树记号 |
| `trtr:item/heap_flag` | 柴堆场旗：炭灰色旗面，中间一团橙色火苗记号 |
| `trtr:item/work_order` | 订单：一张浅色薄木板，上端钉着一截麻绳，板面炭笔画着一个小锤子和两道短横线 |
| `trtr:item/stock_card` | 常备牌：挂在钉子上的薄木板，炭笔画着一只箱子，下面四竖一斜的计数 |
| `trtr:item/supply_contract` | 供货合同：一张写了字的纸，末尾两处签名，右下角一枚红火漆 |
| `trtr:item/blueprint` | 图纸：摊开的浅色树皮纸，炭笔画着一道砌了几层的墙的侧面和两个端点记号 |
| `trtr:item/copper_ring` | 铜环：三四个用细绳串在一起的小铜环，铜红色，环口没有焊死 |
| `trtr:item/brake_gear` | 闸具：左右各两块弯成弧的硬木闸瓦，中间一根熟铁拉杆连着 |
| `trtr:item/survey_drawing` | 测绘图：一张平摊的纸，炭笔画的房屋平面，两个对角各点一下，斜着拉一根量绳 |
| `trtr:item/mine_flag` | 矿旗：同别的旗的杆和旗，深灰色旗面，中间一把镐的记号 |
| `trtr:item/quarry_flag` | 采石旗：浅灰色旗面，中间一块方石和一个楔子的记号 |
| `trtr:item/route_flag` | 路线旗：靛蓝色旗面，中间一个车轮记号 |

## 方块 `assets/trtr/textures/block/`

| 路径 | 画面 |
|---|---|
| `trtr:block/flag_pole` | 旗杆与摊位立柱：去皮的浅色原木杆，竖向木纹，可平铺 |
| `trtr:block/market_stall_counter` | 集市摊位柜台：横向拼接的旧木板，有木纹和两条深色接缝 |
| `trtr:block/market_stall_awning` | 集市摊位棚顶：红白相间的宽条纹粗布 |
| `trtr:block/ashlar` | 料石：凿平的浅灰色方石错缝砌成，两道横缝、交错的竖缝，石面有细密的凿痕（可平铺） |
| `trtr:block/packed_earth_road` | 夯土路：压实的黄褐色土，比泥土平整，带零星小石子和几道浅浅的车辙（可平铺） |
| `trtr:block/gravel_road` | 碎石路：灰色碎石铺面，石子大小不一、压得紧密，缝里是黄土（可平铺） |
| `trtr:block/stone_slab_road` | 石板路：三四块不规则的大石板拼成，板缝深色，板面磨得发亮（可平铺） |
| `trtr:block/mooring_post` | 系船柱：粗圆木柱的树皮面，下半截颜色深（常年泡水），顶面是年轮 |
| `trtr:block/infirmary_sign` | 医馆牌的牌面：旧木板，中间画一片草药叶和一只研钵 |
| `trtr:block/school_sign` | 学堂牌的牌面：旧木板，中间画一块写着三道横线的小木板和一截炭条 |
| `trtr:block/well_curb` | 井栏：粗凿的灰色石块砌成，石缝里有青苔，顶面磨圆（可平铺） |
| `trtr:block/watchman_clock` | 值班钟：旧橡木匣子，正面一只黄铜表盘，盘沿插一圈小销子；顶上油灯的灭和亮两样玻璃、黄铜件。分区写在脚本里 |
| `trtr:block/watch_drum` | 更鼓的鼓身：展开的红漆木板条，两头翻下来的皮边钉着木钉，中间一道麻绳把鼓捆在架上。横向是从前到后 |
| `trtr:block/watch_drum_head` | 更鼓的鼓面：浅色的皮，一圈木钉，中间敲得发暗；四周空处是鼓架的木头、鼓槌、陶碟和香，香头灭和亮两样。分区写在脚本里 |

## 实体 `assets/trtr/textures/entity/`

| 路径 | 画面 |
|---|---|
| `trtr:textures/entity/settler.png` | 居民：64×64，原版玩家皮肤布局（宽臂）。**衣服部分画成浅灰到白的灰度**（渲染时整张乘上居民的衣色，行商是暗红色），所以皮肤和头发也会被染色：脸和手用中性的浅灰，五官用深灰线条；短上衣、长裤、系带的简单轮廓，袖口和下摆有一道较深的边 |

## 界面 `assets/trtr/textures/gui/`

交易界面的底图 `container/trade.png`：256×256 的图，左上角 176×219 是原版容器样式的底板，格子框与 `TradeMenu` 里的格子位置一一对应，货架格下面各有一张价签。

旗面、摊位的正面、檐边和货物由 `scripts/paint_upgrade_world_textures.py` 绘制，分区写在脚本里。

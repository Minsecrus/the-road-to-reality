# mineworks 模块贴图需求

模型由 `scripts/generate_x_mineworks_data.py` 生成，以下贴图尚未绘制（均为 16×16）。模型未经客户端运行。

成形的模型（通风炉、风机、鸟笼、安全灯、辘轳、手推车）的贴图由 `scripts/paint_upgrade_mech_textures.py` 绘制（`block/mech_*`），
模型由 `scripts/model_kit/mech.py` 拼出并写明 UV。下面只列仍由 `scripts/paint_settlement_group_textures.py` 绘制的贴图。

## 方块 `assets/trtr/textures/block/`

| 路径 | 画面 |
|---|---|
| `trtr:block/brattice` | 风墙：竖排的粗木板，板缝用涂了焦油的深色帆布条封住，四方连续 |
| `trtr:block/spent_torch` | 燃尽的火把：与原版火把同样的版式（中间 2 像素宽的木棍），顶端是焦黑的炭头，没有火焰；物品图标也用这张 |
| `trtr:block/sump_gauge` | 水位标尺：一根竖直的木标杆，白底上每两像素一道黑色刻度，底部一截被水浸成深色 |
| `trtr:block/wooden_rail` | 木轨（直轨）：与原版铁轨同样的版式，两条浅色方木轨条压在深色的枕木上，背景透明 |
| `trtr:block/wooden_rail_corner` | 木轨（弯轨）：与原版弯轨同样的版式，木轨条分几段折成弧形 |
| `trtr:block/ore_chute` | 溜矿槽：槽底和两侧挡板共用；顺槽方向的旧木板，表面被矿石磨出浅色的划痕 |
| `trtr:block/waste_rock` | 废石充填：大小不一的灰色碎石压实在一起，缝里填着土色的细渣，比碎石堆更密实，四方连续 |

## 物品 `assets/trtr/textures/item/`

| 路径 | 画面 |
|---|---|
| `trtr:item/copper_gauze` | 铜丝网：一小块方形的细铜丝网，橙红色，经纬线清楚，一角微微卷起 |
| `trtr:item/candle_cap` | 烛帽：草帽（同 `straw_hat` 的造型），帽檐前面用泥巴粘着一支点着的短脂烛，烛焰橙黄 |

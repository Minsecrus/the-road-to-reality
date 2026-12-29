# 贴图需求：动力模块（power）

模型由 `scripts/generate_m3c_power_data.py` 生成，全部是静态方块模型（没有旋转渲染器；运转时靠粒子和声音提示）。
下列贴图尚未绘制，均为 16×16，路径相对 `src/main/resources/assets/trtr/textures/`。

## 方块

| 路径 | 画面 |
|---|---|
| `block/wooden_shaft.png` | 木轴表面：顺纹的浅褐色圆木，两端略深；也用作各机器上的木杆、曲柄、横梁 |
| `block/iron_shaft.png` | 铁轴表面：灰黑色锻铁，带几道纵向反光 |
| `block/camshaft_cam.png` | 凸轮：深色硬木块，端面有磨亮的弧形接触面 |
| `block/flywheel.png` | 飞轮：厚重的木轮辋，外圈包铁箍，侧面可见辐条 |
| `block/clutch.png` | 离合器的两片爪盘：木质圆盘，相对的一面有齿 |
| `block/pulley.png` | 皮带轮：木轮，轮缘中间一道被皮带磨亮的凹槽 |
| `block/gearbox_side.png` | 齿轮箱侧面：木框箱体，中央露出一只木齿轮 |
| `block/gearbox_end.png` | 齿轮箱顶底：木板面，中央一个轴孔 |
| `block/hand_crank.png` | 曲柄座：粗木桩，顶面有轴承孔 |
| `block/animal_whim.png` | 绞盘立柱：粗圆木，缠着几圈绳 |
| `block/undershot_wheel_face.png` | 下击水轮正面：轮辐从中心放射，外圈是平直的桨板 |
| `block/undershot_wheel_rim.png` | 下击水轮轮缘：一排平桨板的侧视，湿木色 |
| `block/overshot_wheel_face.png` | 上击水轮正面：轮辐加外圈一圈斜向水斗 |
| `block/overshot_wheel_rim.png` | 上击水轮轮缘：一格格水斗的开口，湿木色 |
| `block/windmill_sail.png` | 风车叶面：四片斜十字帆布翼，木格骨架 |
| `block/windmill_frame.png` | 风车叶的侧边：细木条 |
| `block/trip_hammer_head.png` | 锻锤头：方铁块套在木柄上，底面磨亮 |
| `block/stamp_mill_top.png` | 捣矿机顶面：木框里三根捣杆的端头 |
| `block/stamp_mill_side.png` | 捣矿机侧面：木架，可见捣杆和提杆的横档 |
| `block/stamp_mill_front.png` | 捣矿机正面：三根包铁头的捣杆落在石臼里 |
| `block/millstone_side.png` | 磨盘侧面：灰色粗石，上下两扇之间一道缝 |
| `block/millstone_top.png` | 磨盘顶面：石面，中央进料孔，放射状磨纹 |
| `block/saw_table.png` | 锯台：厚木板台面，中间一道锯缝 |
| `block/saw_blade.png` | 锯条：直锯片，灰铁色，一侧是锯齿 |
| `block/chain_pump_top.png` | 链泵顶面：木框里一只链轮 |
| `block/chain_pump_side.png` | 链泵侧面：木板箱体，铁箍 |
| `block/chain_pump_front.png` | 链泵出水口：木槽嘴，带水渍 |
| `block/winch_top.png` | 提升机顶面：卷筒的俯视，缠满绳 |
| `block/winch_side.png` | 提升机侧面：木架支着卷筒的端板 |
| `block/winch_front.png` | 提升机卸料口：木框开口，一只吊钩 |
| `block/woodworking_bench_top.png` | 木工台台面：厚木板，刨花、划线痕，一角有木工夹 |
| `block/woodworking_bench_side.png` | 木工台侧面：台腿和横撑，挂着锯和凿 |
| `block/barrel_side.png` | 大木桶侧面：竖向桶板，上下两道铁箍 |
| `block/barrel_end.png` | 大木桶顶底：拼合的圆桶盖，中间一个桶塞 |

复用已有贴图：水力风箱用 `block/bellows_board.png`、`block/bellows_bag.png`、`block/bellows_nozzle.png`；木工台底面用原版 `minecraft:block/oak_planks`。

## 物品

| 路径 | 画面 |
|---|---|
| `item/wooden_gear.png` | 木齿轮：八齿，中心方孔 |
| `item/wheel_spoke.png` | 轮辐：两根一头削榫的木条 |
| `item/wheel_paddle.png` | 轮叶：一块带榫头的宽木板 |
| `item/barrel_stave.png` | 桶板：两片微弯、两头收窄的木板 |
| `item/barrel_hoop.png` | 铁箍：一只灰黑色铁环 |
| `item/drive_belt.png` | 传动皮带：卷成一圈的宽皮带，可见缝合的接头 |

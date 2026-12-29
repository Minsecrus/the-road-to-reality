# 贴图需求：动力模块（power）

模型由 `scripts/generate_m3c_power_data.py` 生成，全部是静态方块模型（没有旋转渲染器；运转时靠粒子和声音提示）。
下列贴图尚未绘制，均为 16×16，路径相对 `src/main/resources/assets/trtr/textures/`。

机器与传动件的方块贴图由 `scripts/paint_upgrade_mech_textures.py` 绘制（`block/mech_*`：木、铁等材料各一套梁、端面、板面，加各机器独有的面），
模型由 `scripts/model_kit/mech.py` 拼出并写明 UV。下面只列仍由 `scripts/paint_power_group_textures.py` 绘制的贴图。

## 物品

| 路径 | 画面 |
|---|---|
| `item/wooden_gear.png` | 木齿轮：八齿，中心方孔 |
| `item/wheel_spoke.png` | 轮辐：两根一头削榫的木条 |
| `item/wheel_paddle.png` | 轮叶：一块带榫头的宽木板 |
| `item/barrel_stave.png` | 桶板：两片微弯、两头收窄的木板 |
| `item/barrel_hoop.png` | 铁箍：一只灰黑色铁环 |
| `item/drive_belt.png` | 传动皮带：卷成一圈的宽皮带，可见缝合的接头 |

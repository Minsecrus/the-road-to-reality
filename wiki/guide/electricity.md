---
title: 电
order: 400
icon: trtr:dynamo
---

电让动力能走很远，也是电解、电炉、电灯、电报的前提。发电机或电池接导线，导线接用电器，挨着就算连上。用电器都按 110 V 做。这一篇讲直流；要送得远，或者想用几百几千伏，见[交流电与变压器](/guide/alternating-current)。要准备：一两组铜锭、几块燧石和耐火黏土或高岭土（瓷瓶）、铁锭、玻璃，以及一台能出几千瓦的动力（水轮机或蒸汽机）。

## 导线

<Recipe id="trtr:raw_porcelain_insulator" />

瓷瓶坯放进窑膛，烧到 1650 K 成瓷瓶。窑膛至少三格高，用勾过灰浆的耐火砖砌，烧木炭，拿皮风箱对着它一直鼓风，能到 1670 K。干砌的窑差几十度，陶窑只到 1420 K，都烧不成；红砖耐不住这个温度，烧几炉就塌。

<Recipe id="trtr:draw_plate" />

在工作台上放一块金属、一块 <Item id="trtr:draw_plate" />、一个 <Item id="trtr:porcelain_insulator" />，拉出 8 段 <Item id="trtr:overhead_wire" />，拉丝板留下。三块同样的金属加一个瓷瓶，打出 2 段 <Item id="trtr:busbar" />。铜锭、粗铜、电解铜、铝、铁都能拉，线带着金属的成分：

- 纯铜最好。坩埚里炼出来的铜带一点铁，电阻就高好几倍；电解精炼过的铜和纯铜一样。
- 铝的电阻是纯铜的 1.6 倍，铁 6 倍。
- 空手右键一段导线，第一项就是它的“相对电阻”，后面是流过的电流和这一段发热的瓦数。

**一段导线最多走 100 A**（110 V 下约 11 kW）。超了先冒烟，超一点能撑几分钟，超三倍只有几秒，然后烧断；旁边有木头之类会着火。大电流的地方用母线：电阻只有导线的二十分之一，能走 2000 A。

**导线是裸的**：带电时走进去会挨电，电流越大越疼。导线架高，别铺在走道上。要送出几十格以上，立杆架线，见[架空输电线](/guide/power-lines)。

## 发电

<Recipe id="trtr:dynamo" />

<Recipe id="trtr:water_turbine" />

<Item id="trtr:dynamo" />（发电机）接在轴上，另一面接导线。它要每分钟一百五十转，慢到七成以下就撑不起自己的磁场，一点电也没有；水轮、风车带它要用 <Item id="trtr:gearbox" /> 加快五倍，蒸汽机、水轮机直接接就行。电解铜绕的把轴功率的 85% 变成电，最多吃 120 kW；电网要多少它就从轴上取多少，轴带不动时慢下来，它自己少发一些。发电机要一个精度 4 的零件（轴承或阀件），见蒸汽那篇的机床。

**发电机和电动机记着绕它们的是什么铜。** 合成时放进去的导线就是绕组，坩埚铜绕的只有三分之一的功率变成电，其余变成热。第一台只能用坩埚铜，先拿它带精炼槽；有了电解铜，把三段新导线排在机器上面重绕一次，效率就到 85%。

<Recipe id="trtr:dynamo_rewinding" />

动力源可以是：

- **水轮、风车**：一只满水的上击水轮只有 1.6 kW，电解铜绕的发电机发出来一千三百多瓦，点几盏灯还行。
- **蒸汽机**：瓦特机 10 kW，高压机 30 kW。汽轮机只能带发电机。
- **<Item id="trtr:water_turbine" />**：要一道坝。水轮机正上方是一根连续的水柱（压力钢管），最多算 16 格高；水柱顶上那片水里的水源格数是流量，最多算 8。功率 = 水头 × 流量 × 约 780 W，不到 20 kW 就不转，封顶 100 kW。空手右键看水头、流量和功率。它自带调速器，负载轻重转速都稳在每分钟一百五十转。冷到下雪的地方会冻住。

## 电池

<Recipe id="trtr:voltaic_pile" />

<Recipe id="trtr:daniell_cell" />

<Recipe id="trtr:lead_acid_battery" />

| 电池 | 装什么 | 出多少 |
|---|---|---|
| <Item id="trtr:voltaic_pile" /> | 拿锌锭右键装锌 | 10 W，带上负载十秒就掉一半 |
| <Item id="trtr:daniell_cell" /> | 装锌，再倒硫酸铜溶液 | 稳定 30 W，锌慢慢消耗，铜析出来 |
| <Item id="trtr:lead_acid_battery" /> | 灌一次 250 mB、浓度三成以上的硫酸 | 存 200 kJ，可充可放 |

### 干电池

上面几种都摆在外面。<Item id="trtr:dry_cell" /> 装在机器里：一只 <Item id="trtr:zinc_ingot" />、一块软锰矿、一份木炭（煤、焦炭也行）和氯化铵晶体，在工作台上随便摆，氯化铵够 6 mol 就出四节，少了就少出几节。

<Recipe id="trtr:hand_lamp" />

- 拿着右键 <Item id="trtr:solenoid" /> 装上，蹲下空手取出。
- <Item id="trtr:hand_lamp" />：右键开关，蹲下右键从身上拿一节换上，一节能亮九个多小时。没有明火，有瓦斯的巷道里也能用。

用完不能再充，剩下 <Item id="trtr:spent_dry_cell" />。四节放进 <Item id="trtr:zinc_retort" />，配上木炭，能收回一锭锌。

蓄电池接在发电机的电网上，电有富余时自己充电（存进去四分之三），发电机停了它接着供电。空手右键看存了多少。

## 用电、开关和保护

<Recipe id="trtr:knife_switch" />

<Recipe id="trtr:fuse_box" />

<Recipe id="trtr:fuse_link" />

<Recipe id="trtr:electric_motor" />

- <Item id="trtr:knife_switch" />：串在线上，空手右键开合。
- <Item id="trtr:fuse_box" />：串在线上，额定 60 A，过载时总比导线先断，保住后面的线。电动机起步那一下它扛得住。断了以后拿 <Item id="trtr:fuse_link" /> 右键换一根。
- <Item id="trtr:ammeter" />、<Item id="trtr:voltmeter" />：右键读电流、电压；比较器读得出它们的信号，可以做自动控制。
- <Item id="trtr:incandescent_lamp" /> 60 W，电不够就变暗。<Item id="trtr:arc_lamp" /> 500 W，更亮，电压不到一半点不着。
- <Item id="trtr:electric_motor" />：把电变回轴功率，电解铜绕的 85%，最多 10 kW。在远处用电带一台锯或泵，比拉一条长轴省事。通着电它就转，轴上没活也要一点电顶着摩擦，不用时拉闸。

**电网状态**：空手右键发电机、导线、灯或电池，状态行里都有整网的这一段：

> 发电 8400 W · 用电 9000 W · 供电 88% · 线损 300 W

电不够时所有用电器按同一比例少拿电：灯变暗，电解槽电流变小，电炉升温变慢。电网不会像轴那样停住不转。线损高就是线太长、太细或者铜不纯，换母线或电解铜。

## 碳丝灯

<Recipe id="trtr:filament_pack" />

<Recipe id="trtr:air_filled_lamp" />

<Recipe id="trtr:mercury_vacuum_pump" />

碳丝在空气里一通电就烧断，所以灯泡要先抽真空：

1. 把线和木炭用黏土封成 <Item id="trtr:filament_pack" />，入窑烧到 1000 K，得 <Item id="trtr:carbon_filament" />。
2. 碳丝、玻璃（或 <Item id="trtr:lamp_chimney" />）和瓷瓶合成 <Item id="trtr:air_filled_lamp" />。这时候别接电，接上闪一下就碎，只剩一个瓷瓶。
3. <Item id="trtr:mercury_vacuum_pump" />接在轴上（60 W，曲柄直接带得动），把灯放进去，半分钟抽好一只，空手取出 <Item id="trtr:incandescent_lamp" />，再接上电网。泵里的汞不消耗；漏斗能送灯进去、从下面接走。

碳丝灯亮满 25 天就烧断，拿一只新的右键换上，瓷灯座退给你；空手右键看它还剩多少。钨丝灯更省也更耐（见“灯丝、真空、电子管”）。

## 自动控制和电报

<Recipe id="trtr:current_relay" />

<Recipe id="trtr:contactor" />

<Recipe id="trtr:telegraph" />

- <Item id="trtr:current_relay" />：串在线上，这一段电流超过设定值就输出红石信号。潜行空手右键换档（10、30、60、100、300、600 A）。
- <Item id="trtr:contactor" />：串在线上，有红石信号就合上，没有就断开。和电流继电器配着用，就能做过载自动跳闸、按需开机。
- <Item id="trtr:solenoid" />：贴着高炉的上料机、堵渣机、泥炮放，有红石信号就替你按一下（见高炉那篇）。用干电池或电网，20 W。
- <Item id="trtr:telegraph" />：同一个电网上的电报机互相收到电键信号，不论多远。空手右键按下或松开电键，或者在它下面接红石输入；收报的那台发出红石信号、咔哒响。线路上没电时提示“线路上没有电”。让它在线断了、远处停了的时候响铃，接法见[断线报警](/guide/power-lines#断线报警)。

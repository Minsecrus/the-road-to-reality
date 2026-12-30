---
title: 蒸汽
order: 130
icon: trtr:watt_engine
---

蒸汽机不挑地方，有煤有水就能出力。一台瓦特机 10 kW，顶二十多只上击水轮，带得动轧机、机床和鼓风机。要准备：一座出灰口铁的高炉（铸气缸、机架、齿轮坯、轧辊）、两三组铜锭、十几根熟铁条、一组以上的煤，和一口能接水的井或水池。

## 机床：做出蒸汽机的零件

蒸汽机的气缸要镗过，靠手艺做不出来，所以先要机床。机床做的零件都要**灰口铁**铸件：拿着铸件看提示，写“灰口铁……可切削”的才能上机床，“白口铁”的上不了。高炉里焦炭足、炉缸热，出的铁含硅多，就是灰口；冷炉出白口。热风炉开着更容易出灰口。

| 机床 | 动力 | 做什么 |
|---|---|---|
| <Item id="trtr:treadle_lathe" /> | 空手右键踩踏板，每踩一下顶 2 秒 | 铜锭 → <Item id="trtr:turned_bushing" />；熟铁条 → <Item id="trtr:crude_lead_screw" /> |
| <Item id="trtr:boring_mill" /> | 600 W | <Item id="trtr:rough_cylinder" /> → <Item id="trtr:bored_cylinder" /> |
| <Item id="trtr:screw_lathe" /> | 500 W | 先装一根丝杠；熟铁条 → 更好的丝杠，最后是 <Item id="trtr:steel_shaft" /> |
| <Item id="trtr:planer" /> | 800 W | <Item id="trtr:gear_blank" /> → <Item id="trtr:cut_gear" />；<Item id="trtr:machine_frame" /> → <Item id="trtr:machined_frame" /> |
| <Item id="trtr:grinder" /> | 500 W | 钢轴 → <Item id="trtr:bearing" />；镗过的气缸 → <Item id="trtr:valve_gear" /> |

<Recipe id="trtr:treadle_lathe" />

<Recipe id="trtr:boring_mill" />

每台机床拿料右键放进去，8 秒一件，空手右键取出成品。拿一把铁凿头右键可以装成刀具，钢好的刀切得快。丝杠车床是一代代把自己升上去的：装粗丝杠车出丝杠，换上丝杠车出精密丝杠，换上精密丝杠才车得出钢轴。状态行第一项“精度”就是它现在的档次。

瓦特机只要镗床；高压机、复胀机要刨床和丝杠车床；汽轮机还要磨床。

## 锅炉

<Recipe id="trtr:copper_boiler" />

<Recipe id="trtr:safety_valve" />

<Recipe id="trtr:pressure_gauge" />

<Recipe id="trtr:water_gauge" />

<Recipe id="trtr:boiler_feed_pump" />

| 锅炉 | 额定压力 | 带什么机器 |
|---|---|---|
| <Item id="trtr:copper_boiler" /> | 0.5 atm | 大气式、瓦特机 |
| <Item id="trtr:iron_boiler" /> | 5 atm | 再加高压机 |
| <Item id="trtr:steel_boiler" /> | 15 atm | 全部 |

锅炉身上的四件附件都是拿着它右键装上去，装上就不用再管：

- **安全阀**：没有它，机器一停或负载一下子变轻，压力就一路涨到额定的一倍半，锅炉炸掉。**点火前一定装。**
- **压力表、水位计**：没装时状态行里压力和水位显示“?”。
- **给水泵**：锅炉挨着水（水方块，或者装水的桶、罐）时，水位低于一半自己开泵补到九成。要有一点汽压才打得进去，所以第一次的水得自己加。

点火：

1. 拿水桶右键加水（木桶装的水也行，或者从管子接进来），一口锅装 4 桶。
2. 拿煤右键加燃料，一块一块加。无烟煤用火把点不着，先放几块普通煤或木柴把火烧起来。
3. 火把右键点火。空手右键看状态：

> 烧着 · 燃料 33 MJ · 压力 0.42 atm · 水位 88% · 有安全阀 · 水垢 0%

**会炸的三种情况**：没有安全阀又超压；烧干了 30 秒；水垢积到一半。水方块抽上来的是硬水，烧久了结垢，状态行最后一项就是水垢。往锅里加一点纯碱让水变软，或者从一只溶了纯碱的桶里给水；结了垢用稀盐酸冲一次就洗掉。

## 蒸汽机

<Recipe id="trtr:watt_engine" />

<Recipe id="trtr:centrifugal_governor" />

| 机器 | 功率 | 效率 | 锅炉 | 另外要 |
|---|---|---|---|---|
| <Item id="trtr:atmospheric_engine" /> | 4 kW | 1% | 铜 | |
| <Item id="trtr:watt_engine" /> | 10 kW | 4% | 铜 | 飞轮 |
| <Item id="trtr:high_pressure_engine" /> | 30 kW | 8% | 铁 | 飞轮 |
| <Item id="trtr:compound_engine" /> | 60 kW | 12% | 钢 | 飞轮 |
| <Item id="trtr:steam_turbine" /> | 150 kW | 18% | 钢 | 只带发电机 |

效率低就是吃煤多：大气式一块木炭只够十秒，瓦特机满负荷一块煤也就一分来钟。

1. 蒸汽机紧挨锅炉放（任意一面），面朝要出轴的那一侧。
2. 蒸汽机是机械网络里的动力源，往下接轴、齿轮箱，和水轮一样。瓦特机以上，同一个网络里要有一只 <Item id="trtr:flywheel" />。
3. **装调速器**：拿 <Item id="trtr:centrifugal_governor" /> 右键蒸汽机。没装调速器的机器汽门是死的，负载轻了就越转越快，超速一分钟脱扣停车。装了以后汽门跟着负载走，负载轻就少耗汽。
4. 空手右键蒸汽机看状态：

| 状态 | 怎么办 |
|---|---|
| 旁边没有锅炉 | 贴着锅炉放 |
| 锅炉压力档次不够 | 换更高一档的锅炉 |
| 锅炉没水 / 汽不够 | 加水；刚点火时等压力上来，汽包存到两成以上才转 |
| 传动里要有飞轮 | 在轴线上串一只飞轮 |
| 汽轮机只带发电机 | 汽轮机的网络里要有发电机 |
| 超速脱扣；空手复位 | 空手右键一下复位。然后装调速器，或者潜行空手右键把手定汽门调小一档（100%、75%、50%、25%） |

没装调速器时手定汽门也就是“只开这么大”：机器只出这一档的功率，却一直按这一档耗汽，负载不到开度的四分之三就会超速。

## 轧机

<Recipe id="trtr:rolling_mill" />

<Item id="trtr:rolling_mill" /> 3 kW，接在蒸汽机的轴线上。

1. 拿两根 <Item id="trtr:mill_roll" />（铸件）右键装上。
2. 空手右键（里面没料时）换孔型：板、角钢、管、工字梁、钢轨。
3. 拿烧热的钢条或熟铁条右键喂进去，三秒轧一件。坯料要在 1100 K 以上：刚出转炉、平炉的钢条正好，凉了就放回锻炉烧。工字梁和钢轨一件要两根，而且坯里夹渣不能超过百分之一，搅炼来的熟铁不行，要用转炉或平炉钢。
4. 空手右键取成品。状态行最后一项写着为什么不轧（不够热、不够料、夹渣、没装轧辊）。

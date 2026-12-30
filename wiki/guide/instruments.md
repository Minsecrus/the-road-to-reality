---
title: 仪器与笔记本
order: 200
icon: trtr:notebook
---

一开始你只看得出“主要是孔雀石，有些石英，还有杂质”和“炉火橙黄”。手边仪器越多，看到的数越准：一块矿的成分到百分之几，炉温到几度。仪器带在背包里，或放在身边 4 格以内都算。

## 成分：从说法到数字

拿着有成分的东西（矿块、碎矿、金属锭、炉渣、晶体），提示里按住 Shift 看成分。看到多少由你手边的仪器决定：

| 手边有 | 看到的 |
|---|---|
| 什么都没有 | “主要是……、有些……、还有杂质” |
| <Item id="trtr:sample_bars" />、<Item id="trtr:touchstone" /> 或 <Item id="trtr:blowpipe_kit" /> | 再说出少量和微量的成分 |
| <Item id="trtr:balance" />（或 4 格内有一张化验台） | 每样到整百分数 |
| 这一叠在化验台上化验过 | 精确到小数，以后不带仪器也看得见 |

<Recipe id="trtr:sample_bars" />

<Recipe id="trtr:touchstone" />

<Recipe id="trtr:blowpipe_kit" />

**化验台**：

<Recipe id="trtr:assay_bench" />

1. 背包里放 <Item id="trtr:assay_reagent" />：一只玻璃瓶和一件盛着硝酸（至少 1 mol）的容器在工作台上配，一次出四份。
2. 拿着要化验的一叠右键 <Item id="trtr:assay_bench" />。用掉一份试剂，整叠都标上“化验过”，你还得到一张 <Item id="trtr:assay_slip" />，笔记本里也记下了里面各物质的化学式。

天平、比重计、温度计、高温计是在工作台上用零件装的（例如天平：黄铜锭、铁刀头、再加一块铅、黄铜或银锭当砝码，砝码越好仪器越准）。

## 拿在手里用的

| 仪器 | 怎么用 | 看到什么 |
|---|---|---|
| 样品条 | 拿着右键，另一只手拿金属 | 和纯铜、青铜条比颜色：更红、更白、分不出来 |
| 试金石 | 同上 | 金银成色，±5% |
| 吹管 | 同上 | 小样里有哪些金属 |
| <Item id="trtr:flame_test_wire" /> | 另一只手拿样品，对着火右键 | 焰色。身上带 <Item id="trtr:blue_glass" /> 能滤掉钠黄，看出钾紫 |
| <Item id="trtr:hydrometer" /> | 对着液体右键 | 比重 |
| <Item id="trtr:litmus_paper" /> | 对着液体或耕地右键，用一张少一张 | 变红是酸，变蓝是碱 |
| <Item id="trtr:mercury_thermometer" /> | 对着设备右键 | 温度，只在 240～630 K 有读数 |
| <Item id="trtr:pyrometer" /> | 带在身上；也能对着炉子右键 | 炉况直接显示炉温，±5 K |
| <Item id="trtr:barometer" /> | 右键 | 汞柱降了要下雨，升了要放晴 |
| <Item id="trtr:magnifier" /> | 另一只手拿矿物，右键 | 细看它的组成 |

<Recipe id="trtr:flame_test_wire" />

<Recipe id="trtr:litmus_paper" />

## 炉温

炉子的状态行第一项是火色。手边：

- 什么都没有：一个颜色词（暗红、樱红、橙黄、亮黄、白……）。
- <Item id="trtr:fire_colour_card" />：读成一个 100 K 的范围。
- 高温计：精确到 5 K。

<Item id="trtr:pyrometric_cone" />（测温锥）放进陶窑跟着一起烧，出窑后右键它，看记下的最高窑温；没到 800 K 时它还直立着。

<Recipe id="trtr:fire_colour_card" />

<Recipe id="trtr:pyrometric_cone" />

## 笔记本

<Recipe id="trtr:notebook" />

按 **N**（可在按键设置里改）或右键 <Item id="trtr:notebook" /> 打开。它自己记，你不用写：

- **物质**：你拿过、见过的物质；化验过的标出化学式。
- **反应**：你身边 8 格内的设备里发生过的反应。
- **炉次**：每一炉坩埚的装料、用时、最高火色和产物。
- **矿点**：标记过的矿迹和坐标。
- **读数**：每一次仪器读数。

死了笔记本也不丢，跟着你走。

## 井下的警报

身边 4 格以内有点着的 <Item id="trtr:safety_lamp" />，瓦斯和缺氧会在屏幕下方报警；有 <Item id="trtr:caged_bird" />，一氧化碳会报警。锅炉装了水位计和压力表，走近时水位过低、压力过高也会报警。

---
title: 液态空气
order: 168
icon: trtr:air_liquefier
---

<Item id="trtr:air_liquefier" />把空气冷成液体再分开，不用原料，只要动力，一直出纯氧和纯氮。

<Recipe id="trtr:air_liquefier" />

<Recipe id="trtr:gas_holder" />

## 接起来

1. 分馏机放下时面朝要出氧的方向：**氧从正面出，氮从背面出**。两侧或上下接轴。
2. 轴上要有 15 kW。水轮和风车带不动，用 <Item id="trtr:water_turbine" /> 或高压蒸汽机。动力不足三成就停转，三成以上按比例少出。
3. 正面和背面各贴一只 <Item id="trtr:gas_holder" />，或者接气管通到要用气的设备。**哪一面没有东西接，那边的气就放空**；只要氧，背面空着就行。

满功率每秒出 0.42 mol 氧、1.56 mol 氮。一只储气柜装 40 mol：氮半分钟装满，氧要一分半。空手右键分馏机，看一共分出了多少。

储气柜挨着红石信号就往外放气，每秒 2 mol，断了信号又收气。

## 用在哪里

- **氮**：合成氨的原料气，三份氢配一份氮。
- **氧**：通进 <Item id="trtr:deacon_reactor" /> 的进气管，多出几个百分点的氯，气里不掺氮。
- **氧**：通进 <Item id="trtr:tube_furnace" />，把氧化钡烧成过氧化钡。

氧和氢不能进同一只储气柜，进了就炸。

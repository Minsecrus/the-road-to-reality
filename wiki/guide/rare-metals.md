---
title: 钨与高速钢
order: 172
icon: trtr:tube_furnace
---

高速钢含钨 18%，车刀红热了也不软，机床切削快三倍。钨来自锡石脉里夹的黑钨矿，炼锡之前先把它溶出来，锡一点不少。

下面按两锭高速钢算：15 份含锡石的 <Item id="trtr:crushed_ore" />、5 份 <Item id="trtr:caustic_soda" />、10 mol 盐酸、15 mol 氢气。

## 一、碱溶

1. <Item id="trtr:stoneware_vat" /> 架在点着的篝火上，倒两桶水，投进烧碱。
2. 投碎矿，等液体烧热。温度到 350 K 就开始溶，沸着更省事。
3. 缸里的清液接管子流进另一口凉缸。留在底下的是锡石和石英，照常拿去炼锡。

<Reaction id="wolframite_digestion" />

## 二、酸沉

凉缸里倒盐酸，水马上变黄、变浑。用滤布架滤，空手刮下黄色的钨酸。不见浑就是碱还没中和完，接着加酸。

<Reaction id="tungstic_precipitation" />

钨酸进陶窑烧到 600 K 以上，成三氧化钨。

## 三、通氢还原

<Item id="trtr:tube_furnace" /> 架在点着的炉子上，篝火不够热。拿三氧化钨右键放进料舟，再通氢气。空手右键取出钨粉。

<Reaction id="tungsten_reduction" />

<Item id="trtr:scheelite_ore" /> 更省事：碎矿投进盐酸，直接得三氧化钨，从第三步接着做。

## 四、炼钢

1. <Item id="trtr:arc_furnace" /> 正下方放一只 <Item id="trtr:steel_ladle" />。炉里投两根钢条和全部钨粉，设 2000 K，断电出炉，钢水流进钢包。
2. 马上空手右键钢包，浇成 <Item id="trtr:alloy_steel_ingot" />。
3. 锭进锻炉烧红，打成凿头，拿着右键 <Item id="trtr:screw_lathe" /> 装上当车刀。

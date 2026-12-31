---
title: 钨、钼、硒
order: 172
icon: trtr:tube_furnace
---

钨炼高速钢做车刀，钼和铬炼成的钢做合成塔的内筒，硒做光电池。

## 钨

高速钢含钨 18%，机床切削快三倍。钨来自锡石脉里夹的黑钨矿，炼锡之前先把它溶出来，锡一点不少。

钨很重，按重量占 18%，用量并不多。下面这些料出五份钨，够炼七锭高速钢：15 份含锡石的 <Item id="trtr:crushed_ore" />、5 份 <Item id="trtr:caustic_soda" />、10 mol 盐酸、15 mol 氢气。

### 一、碱溶

1. <Item id="trtr:stoneware_vat" /> 架在点着的篝火上，倒两桶水，投进烧碱。
2. 投碎矿，等液体烧热。温度到 350 K 就开始溶，沸着更省事。
3. 缸里的清液接管子流进另一口凉缸。留在底下的是锡石和石英，照常拿去炼锡。

<Reaction id="wolframite_digestion" />

### 二、酸沉

凉缸里倒盐酸，水马上变黄、变浑。用滤布架滤，空手刮下黄色的钨酸。不见浑就是碱还没中和完，接着加酸。

<Reaction id="tungstic_precipitation" />

钨酸进陶窑烧到 600 K 以上，成三氧化钨。

### 三、通氢还原

<Item id="trtr:tube_furnace" /> 架在点着的炉子上，篝火不够热。拿三氧化钨右键放进料舟，再通氢气。空手右键取出钨粉。

<Reaction id="tungsten_reduction" />

<Item id="trtr:scheelite_ore" /> 更省事：碎矿投进盐酸，直接得三氧化钨，从第三步接着做。

### 四、炼钢

1. <Item id="trtr:arc_furnace" /> 正下方放一只 <Item id="trtr:steel_ladle" />。炉里投七根钢条和全部钨粉，设 2000 K，断电出炉，钢水流进钢包。
2. 马上空手右键钢包，浇成 <Item id="trtr:alloy_steel_ingot" />。
3. 锭进锻炉烧红，打成凿头，拿着右键 <Item id="trtr:screw_lathe" /> 装上当车刀。

## 钼

<Item id="trtr:molybdenite_ore" /> 在斑岩铜矿里，地面下十五格起，每五六块黄铜矿夹着一块，铅灰色发亮。

1. 矿块砸碎进陶窑焙烧，800 K 以上变成三氧化钼。别过 1400 K，它会升华跑光。窑气是二氧化硫，要通风。
2. 焙砂放进管式炉，做法同钨：架在点着的炉子上，通氢气，取出钼粉。

<Reaction id="molybdenum_reduction" />

**铬钼钢**：电弧炉下放钢包，投 10 根钢条、一两块铬铁和一份矿出的钼粉，出炉浇锭。含铬 1%、钼 0.2% 以上就能装进合成塔当内筒，不怕氢脆。

**验磷**：焙砂投进氨水，三氧化钼溶开，矿渣沉底。清液蒸干，空手刮出 <Item id="trtr:ammonium_molybdate" />。另一只手拿着它，拿矿或铁右键 <Item id="trtr:assay_bench" />，读出含磷多少。

## 硒

硫化铜矿里带一丝硒，跟着粗铜走，电解精炼时落进 <Item id="trtr:anode_slime" />。氧化铜矿炼的铜没有。

1. 处理阳极泥的 <Item id="trtr:resistance_furnace" /> 旁边紧挨着放一口装了水的陶缸。硒烧成白烟进水里；没有水就全跑了。
2. 缸里倒进二氧化硫水：<Item id="trtr:absorption_tower" /> 吸了硫磺炉的气就是。红色的硒沉下来。
3. 液体舀走，空手右键缸底刮出 <Item id="trtr:selenium" />。

<Reaction id="selenium_precipitation" />

<Recipe id="trtr:selenium_cell" />

<Item id="trtr:selenium_cell" /> 贴在哪面上都行，读正面那一格的光，每秒一次。日光、电灯、炉火都算，亮度多少，红石信号就多强。后面接一支红石火把反相，再接 <Item id="trtr:contactor" />，电灯就天黑自己亮、天亮自己灭；光电池朝天放，别让它照到那盏灯。

**红玻璃**：往玻璃窑里多加一份硒，吹出的圆筒退火后是红玻璃板。

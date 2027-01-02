---
title: 纯碱、烧碱与漂白粉
order: 305
icon: trtr:soda_ash
---

<Item id="trtr:soda_ash" />（纯碱）用来做玻璃、软化锅炉水、苛化成 <Item id="trtr:caustic_soda" />（烧碱），而烧碱是炼铝溶出铝土矿要的碱液。少量的从草木里来，大量的要用路布兰法（吃硫酸和盐）或索尔维法（吃盐和石灰石，氨循环用）。

所有这些都在容器里做：<Item id="trtr:stoneware_vat" />、<Item id="trtr:leaching_tank" /> 这类“溶解槽”可以直接拿固体右键投进去，桶和罐子舀进舀出，<Item id="trtr:evaporating_pan" /> 架在篝火上煮干以后空手刮出 <Item id="trtr:crystals" />。晶体放进工作台的一格就整理成成品，成分太杂整理不出来。

<Recipe id="trtr:leaching_tank" />

## 最省事的纯碱：碱灰

盐湖边长着 <Item id="trtr:saltwort" />（盐角草）。采回来放进陶窑烧成 <Item id="trtr:barilla" />，三份碱灰加一桶水在工作台上淋出一份纯碱。

<Recipe id="trtr:soda_ash_from_barilla" />

## 路布兰法

要：硫酸（见上一篇）、<Item id="trtr:salt" />、石灰岩、木炭，一座陶窑，几只容器。

1. **盐饼**：<Item id="trtr:retort" />（甑）架在篝火上，把盐放进去：先在陶缸里溶成盐水再舀进去，或者在甑上方放一只漏斗投盐（手投不进去）。再倒浓硫酸。水熬干以后酸才和盐反应，冒出氯化氢。甑旁边接气管通到 <Item id="trtr:absorption_tower" />（填料塔，上面倒水），就收成了盐酸；不接塔，刺鼻的气直接散在空气里。熬干后空手刮出硫酸氢钠和剩下的盐，送进陶窑烧到 800 K 以上，就是 <Item id="trtr:salt_cake" />。陶窑旁也可以接气管和塔，收第二次放出的氯化氢。
2. **黑灰**：盐饼、石灰岩、木炭在工作台上合成 <Item id="trtr:black_ash_charge" />，进陶窑烧到 1150 K 以上，出 <Item id="trtr:black_ash" />。

<Recipe id="trtr:black_ash_charge" />

3. **浸出**：浸出槽里倒一桶水，把黑灰投进去，泡几秒，碱就进了水。空手右键浸出槽刮出沉在底下的渣，整理成 <Item id="trtr:sulfide_waste" />。
4. **蒸干**：用木桶舀出碱水倒进蒸发锅，煮干，刮出晶体整理成纯碱。

硫化钙废渣露天堆着会放出硫化氢，臭而且有毒，找个远处的坑埋掉。

<Reaction id="salt_cake_first" />

<Reaction id="leblanc_exchange" />

## 索尔维法

<Recipe id="trtr:carbonating_tower" />

<Recipe id="trtr:raw_ceramic_pipe" />

陶管坯和 <Item id="trtr:raw_stoneware_vat" /> 都要进窑膛烧到 1500 K，窑的砌法见[石灰、砂浆与耐火砖](/guide/lime)。

要：盐、氨（焦炉冷凝下来的粗氨水，或者合成氨）、石灰岩、一座陶窑、<Item id="trtr:carbonating_tower" />、甑和填料塔。

1. **氨盐水**：陶缸里一桶水，投六份盐，再把副产焦炉冷凝器下面那只桶里的粗氨水舀过来倒进去。
2. 用木桶舀出来，右键倒进碳化塔。
3. 陶窑里烧石灰岩，窑旁接一段气管通到碳化塔，烧石灰放出的二氧化碳顺着管子进塔。
4. 塔里的液温要在 310 K 以下才析出小苏打：摸着不过是温手，手放得住。空手右键看状态里的冷热和“沉淀”，要准数拿温度计点它。**吸二氧化碳会放很多热**，一塔浓盐水自己能热上好几十度，热了就停：让塔紧挨着河、池子，或者一座小[冷却塔](/guide/heating#冷却塔)。
5. 空手右键刮出小苏打晶体，放进陶窑烧，就成了纯碱，放出的二氧化碳可以用储气柜收回来再用。
6. **回收氨**：塔里剩下的母液舀进火上的甑，加熟石灰，蒸出来的氨顺着气管进一座五格高、上面倒了水的填料塔，收回大部分，接着配下一批盐水。

<Reaction id="solvay_carbonation" />

<Reaction id="ammonia_recovery" />

## 烧碱

<Recipe id="trtr:filter_rack" />

<Recipe id="trtr:filter_cloth" />

1. 陶缸里一桶水，投两份纯碱、一份熟石灰，泡几秒，就成了烧碱液，白色的垩泥悬在里面。
2. 用陶管把陶缸接到低一格的 <Item id="trtr:filter_rack" />（拿 <Item id="trtr:filter_cloth" /> 右键装上），滤布架正下方再放一口陶缸接清液。液体只往低处自流。泥留在布上，滤布会用掉。
3. 清液舀进蒸发锅煮干，刮出晶体整理成烧碱。

烧碱液慢慢吃木头和陶器，久存用 <Item id="trtr:iron_tank" />。

## 漂白粉

<Recipe id="trtr:bleach_chamber" />

1. <Item id="trtr:bleach_chamber" /> 里拿熟石灰右键摊上几份。
2. 一口陶缸架在篝火上，倒进盐酸，投软锰矿（<Item id="trtr:pyrolusite_ore" /> 的矿块），陶缸旁接 <Item id="trtr:flue" /> 通到漂白粉室，放出的氯气顺着烟道过去。别用铁气管：湿的氯气会把它蚀穿。
3. 空手右键取出 <Item id="trtr:bleaching_powder" />。

<Recipe id="trtr:bleached_wool" />

<Recipe id="trtr:chlorinated_water" />

漂白粉室不能热：过了 320 K 石灰就不吃氯，氯气从室里漏出来。氯气比空气重，在低处和封闭的屋里积起来，非常危险。

<Reaction id="weldon_chlorine" />

<Reaction id="bleaching_powder" />

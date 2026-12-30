---
title: 合成氨与化肥
order: 170
icon: trtr:ammonia_converter
---

从焦炭、水和空气里做出氨，再把氨烧成硝酸、做成硝铵和硫铵。这是最重的一套设备：要两三组铁板、一组铁块、几十块焦炭或木炭，30 kW 的动力（六格水头的水轮机，或高压蒸汽机），压缩机和空气分馏机各用一半，四只 <Item id="trtr:gas_holder" />。

本篇的设备大多有一个“出口”：放下时面朝哪边，气就往哪边送。出口紧挨着下一台设备、储气柜或气管，气就过去；什么都没挨着就放空。设备排成一行、都面朝同一个方向，最省事。

## 一、造气：氢

<Recipe id="trtr:gas_producer" />

<Recipe id="trtr:shift_converter" />

<Recipe id="trtr:shift_catalyst" />

<Recipe id="trtr:gas_scrubber" />

一排五格，都面朝同一个方向：<Item id="trtr:gas_producer" /> → <Item id="trtr:shift_converter" /> → <Item id="trtr:gas_scrubber" /> → <Item id="trtr:gas_scrubber" /> → 气管，气管通到三只储气柜。

1. **变换炉**：下面垫一堆篝火，装 <Item id="trtr:shift_catalyst" />，倒满水。篝火刚好把它保持在 600～750 K；垫一座点着的炉子就太热。**空手右键看到“温度合适”再去点发生炉**，从冷的算起要两分钟。炉子还冷的时候水煤气原样穿过去，带着一氧化碳进储气柜，后面没有东西能把它除掉。
2. **洗涤塔**：每座三桶水，投十份 <Item id="trtr:caustic_soda" />，再投 <Item id="trtr:slaked_lime" />，前一座多投些，后一座几份就够。碱液把二氧化碳吸成纯碱，熟石灰又把纯碱变回烧碱，所以耗的只是熟石灰：每份管 36 mol 氢，装满三只储气柜用掉三四份。只有烧碱、没有熟石灰，十份碱二十来 mol 氢就用尽了。一座塔漏过一成，所以要两座串着。
3. **发生炉**：拿木炭或焦炭右键装满（木炭十六块），倒满水，打火石点着。旁边放一只皮风箱或水力风箱对着它，正上方立几节 <Item id="trtr:chimney" />。
4. **鼓风**：拉风箱，空手右键发生炉看床温，状态是“鼓风”。鼓风气从炉顶走，里面有一氧化碳，别站在旁边。床温到 1200 K 左右就停。
5. **制气**：停风以后炉子自己通蒸汽，状态变“制气”，出来的是水煤气，过了变换炉和两座塔就是氢。床温掉到 1100 K 以下状态变成“床温不够，要鼓风”，再拉一两下。

一块木炭连鼓风带制气，出五六十 mol 氢。水要一直有：发生炉和变换炉装满水够做六只储气柜的氢，用水泵接一根管子通到两台上最省事。

<Reaction id="water_gas" />

<Reaction id="water_gas_shift" />

<Reaction id="caustic_carbonation" />

<Reaction id="causticizing_soda" />

## 二、造气：氮

用 <Item id="trtr:air_liquefier" />，背面紧贴一只储气柜，半分钟装满。

只有 15 kW 就用发生炉的鼓风气：炉顶不立烟囱，改接气管，过两座同样的洗涤塔进储气柜。这时**床温不能过 1200 K**：不到 1200 K 鼓风气里只有氮和二氧化碳，洗得干净；过了就掺一氧化碳。每次只拉一下风箱，等状态变成“床温不够”再拉下一下。

## 三、配气

三只储气柜装氢，一只装氮，各自装满 40 mol，再一起放空，正好三比一。

1. 四只储气柜排成一排，旁边沿着这一排铺一根气管通到压缩机。放气时储气柜先找上方的气管，再找北、南、东、西，最后找下方，**所以进氢的管子从储气柜底下走**，通压缩机的管子贴在侧面。两根管子不能相碰；通压缩机的那根两头都要顶着储气柜或压缩机，露出一截空管就从那里漏光。
2. 四只顶上铺一条红石线，接一根拉杆。拉杆断开时收气。四只都满了合上拉杆，每只都往外放；压缩机每秒收 0.75 mol，三分半钟放空。四只都是 0 mol 再断开，等下一轮装满。**没装满就放、没放完就停，氢氮比就偏了**，多出来的那种气会越积越多，占住合成塔。
3. 第一轮的 160 mol 只够把合成塔压到 150 atm，从第二轮起每轮出 80 mol 左右的氨。

要它自己转：每只储气柜侧面贴一只 <Item id="trtr:pressure_switch" />，有气就有红石信号，四只都没信号了再断开。放气时让风箱停下（<Item id="trtr:clutch" /> 接同一个信号），免得白烧炭。

## 四、合成

<Recipe id="trtr:gas_compressor" />

<Recipe id="trtr:ammonia_converter" />

<Recipe id="trtr:raw_iron_catalyst" />

<Recipe id="trtr:soft_iron_liner" />

<Recipe id="trtr:ammonia_condenser" />

<Recipe id="trtr:lead_scrubber" />

一排，都面朝同一个方向：<Item id="trtr:gas_compressor" /> → <Item id="trtr:ammonia_converter" /> → <Item id="trtr:ammonia_condenser" /> → <Item id="trtr:lead_scrubber" />（装满清水）。一座塔收六十来 mol 氨就饱和，多出来的跑掉，所以多串几座，或者勤舀。

1. **压缩机**接 15 kW 的轴。没有气进来时不耗功。满功率每秒打进 0.75 mol。
2. **合成塔**：下面垫一堆篝火；拿 <Item id="trtr:iron_catalyst" /> 右键装进去（铁触媒生料进窑烧到 1250 K 得来）；**装 <Item id="trtr:soft_iron_liner" />**，或者一块铬钼钢锭（含铬 1%、钼 0.2% 以上）。普通钢壳在高压氢里泡二十分钟就氢脆爆裂，爆炸很猛。
3. 空手右键合成塔：

> 720 K · 155 atm · 活性 100% · 软铁内衬 · 已出氨 33.6 mol

温度要在 650～800 K、压力 150 atm 以上。篝火刚好把它带进窗口，反应放热以后它自己保温。

4. 氨冷器把氨从回路里分出来，送进洗涤塔，变成氨水。没有氨冷器，回路里的氨到 15% 就不再反应。**它也要接轴**：2 kW 带动冷冻机，每秒凝得下 0.4 mol，跟得上压缩机。不接轴时，旁边贴着水凝一半；什么冷源都没有，只靠空气，产量只剩四分之一。空手右键看它现在靠什么冷。

**触媒中毒**：回路里的一氧化碳到 2% 触媒就停工，温度、压力都够也不出氨。它不会自己走掉：潜行空手右键合成塔，把回路放空，触媒同时回到手里，装回去重新进气就恢复。气里带硫，每份硫永久扣掉一成活性。所以造气用焦炭或木炭，别用含硫的煤。合成塔底下垫炉子会过热，过了 850 K 铁触媒烧结，活性永远回不来。

<Reaction id="haber" />

## 五、氨变硝酸、化肥

<Recipe id="trtr:ammonia_burner" />

<Recipe id="trtr:stoneware_scrubber" />

1. <Item id="trtr:ammonia_burner" /> 面朝一座装了清水的 <Item id="trtr:stoneware_scrubber" />。拿 <Item id="trtr:platinum_gauze" /> 右键装进去（铂粒合够分量在工作台上织成，不用拉丝板），打火石点着。
2. 氨送进去（氨冷器的出口直接对着它，或者用储气柜放），烧成氮氧化物，在炻器塔里被水吸收成硝酸。十份氨出九份硝酸。没有氨来，铂网就凉了熄掉。
3. **硝酸铵**：往装着硝酸的炻器塔里再通氨，就成了硝酸铵溶液。舀出来蒸干，晶体在工作台上整理成 <Item id="trtr:ammonium_nitrate" />。
4. **硫酸铵**：铅衬洗涤塔里装稀硫酸，通氨，蒸干后整理成 <Item id="trtr:ammonium_sulfate" />。

硝酸也能用硝石加浓硫酸在甑里蒸，不过量小。

<Reaction id="ammonia_oxidation" />

<Reaction id="nitric_absorption" />

## 化肥怎么用

硝酸铵、硫酸铵、过磷酸钙、托马斯磷肥、硝肥、钾肥都对着耕地右键施用，补的是土里的氮、磷、钾。种田那篇讲土壤读数和什么作物缺什么。

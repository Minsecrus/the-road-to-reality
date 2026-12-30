---
title: 合成氨与化肥
order: 170
icon: trtr:ammonia_converter
---

从焦炭、水和空气里做出氨，再把氨烧成硝酸、做成硝铵和硫铵。这是最重的一套设备：要两三组铁板、一组铁块、几十块焦炭或木炭，一台 15 kW 的动力（水轮机或高压蒸汽机），好几只 <Item id="trtr:gas_holder" />。

本篇的设备大多有一个“出口”：放下时面朝哪边，气就往哪边送。出口紧挨着下一台设备、储气柜或气管，气就过去；什么都没挨着就放空。设备排成一行、都面朝同一个方向，最省事。

## 一、造气：氢

<Recipe id="trtr:gas_producer" />

<Recipe id="trtr:shift_converter" />

<Recipe id="trtr:shift_catalyst" />

<Recipe id="trtr:gas_scrubber" />

一排四格，都面朝东（或同一个方向）：<Item id="trtr:gas_producer" /> → <Item id="trtr:shift_converter" /> → <Item id="trtr:gas_scrubber" /> → 储气柜。

1. **发生炉**：拿木炭或焦炭右键装三十块左右，倒一桶水，打火石点着。正上方放一只储气柜（这只收的是氮）。旁边放一只皮风箱或水力风箱对着它。
2. **变换炉**：下面垫一堆篝火，装 <Item id="trtr:shift_catalyst" />，倒一桶水。篝火刚好把它保持在 600～750 K；垫一座点着的炉子就太热。
3. **洗涤塔**：倒满浓烧碱液（三千 mB 里溶三十份）。碱液把二氧化碳吸成纯碱，沉在塔底。
4. **鼓风**：拉风箱，空手右键发生炉看床温，状态是“鼓风”。鼓风气（氮和碳的氧化物，没有氢）从炉顶进上面那只储气柜。床温到 1250 K 左右就停。
5. **制气**：停风以后炉子自己通蒸汽，状态变“制气”，出来的是水煤气，经变换炉、洗涤塔，进最后那只储气柜，九成以上是氢。床温掉到 1100 K 以下状态变成“床温不够，要鼓风”，再拉一阵。

每块炭出两份氢。

<Reaction id="water_gas" />

<Reaction id="water_gas_shift" />

**氮**也可以从 <Item id="trtr:air_liquefier" /> 来：接 15 kW 的轴，正面出氧、背面出氮，各接一段气管到储气柜。它比发生炉的鼓风气干净，鼓风气里还掺着一氧化碳和二氧化碳。

## 二、配气

合成塔要的是三份氢、一份氮。最直接的做法：

1. 储气柜挨着红石信号时往外放气，沿气管走，每秒 2 mol；没信号时收气。用这个办法把氢和氮按三比一放进同一组储气柜。空手右键储气柜看里面有多少 mol。
2. 合成塔要压到 150 atm 才出氨，一座合成塔大约要 150 mol 的混合气才压得上去。**一只储气柜最多 40 mol**，所以要四只以上，最好六只，围着一段气管、各挨一块红石块，一起往压缩机里放。
3. 往压缩机送气的管子**不能挨着造气那一排的洗涤塔和储气柜**，否则气会倒灌回去。

## 三、合成

<Recipe id="trtr:gas_compressor" />

<Recipe id="trtr:ammonia_converter" />

<Recipe id="trtr:raw_iron_catalyst" />

<Recipe id="trtr:soft_iron_liner" />

<Recipe id="trtr:ammonia_condenser" />

<Recipe id="trtr:lead_scrubber" />

一排，都面朝同一个方向：<Item id="trtr:gas_compressor" /> → <Item id="trtr:ammonia_converter" /> → <Item id="trtr:ammonia_condenser" /> → <Item id="trtr:lead_scrubber" />（装清水）。

1. **压缩机**接 15 kW 的轴。没有气进来时不耗功。满功率每秒打进 0.75 mol。
2. **合成塔**：下面垫一堆篝火；拿 <Item id="trtr:iron_catalyst" /> 右键装进去（铁触媒生料进窑烧到 1250 K 得来）；**装 <Item id="trtr:soft_iron_liner" />**，或者一块含铬的合金钢锭。普通钢壳在高压氢里泡二十分钟就氢脆爆裂，爆炸很猛。
3. 空手右键合成塔：

> 720 K · 155 atm · 活性 100% · 在窗口里 · 已出氨 33.6 mol

温度要在 650～800 K、压力 150 atm 以上。篝火刚好把它带进窗口，反应放热以后它自己保温。

4. 氨冷器把氨从回路里分出来，送进洗涤塔，变成氨水。没有氨冷器，回路里的氨到 15% 就不再反应。**它也要接轴**：2 kW 带动冷冻机，每秒凝得下 0.4 mol，跟得上压缩机。不接轴时，旁边贴着水凝一半；什么冷源都没有，只靠空气，产量只剩四分之一。空手右键看它现在靠什么冷。

**触媒中毒**：气里有一氧化碳（洗涤不干净）时触媒暂时失活，状态行的活性掉到零，潜行空手右键合成塔放空回路再重新进气就恢复。气里带硫，每份硫永久扣掉一成活性。所以造气用焦炭或木炭，别用含硫的煤。

<Reaction id="haber" />

## 四、氨变硝酸、化肥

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

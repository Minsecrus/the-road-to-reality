---
title: 铀、镭与射线
order: 600
icon: trtr:geiger_counter
---

铀矿自己会发出看不见的射线。这一页讲怎么找它、怎么量它、怎么不被它伤着，和镭能做什么。拿铀发电看[核电](/guide/nuclear-power)。

## 射线怎么伤人

三样东西决定受多少：**离多远、待多久、中间隔着什么**。远一倍弱到四分之一。隔着东西，越重越管用：一格铅砖几乎全挡住，一格岩石、砖或混凝土剩不到十万分之一，一格水剩不到百分之一，木头和玻璃不顶事。

身上记着还没养好的剂量，离开以后慢慢消：

| 剂量 | 会怎样 |
|---|---|
| 100 mSv | 没有感觉，提醒一次 |
| 500 mSv | 乏力，容易饿，挖得慢 |
| 1000 mSv | 恶心，使不上劲 |
| 2500 mSv | 走都走不快 |

不会死。养好一半约要半个小时；待在有顶、挂着 <Item id="trtr:infirmary_sign" /> 的屋里快四倍。嘴里发金属味，就是此刻强得危险，转身就走。

这里的时间压缩过：**一分钟当一天**。一个游戏日受 3 mSv 以内可以天天干。

另有两样要当心：

- **沾染**：挖铀矿的尘土、破了的燃料会沾在身上、落在地上，走到哪带到哪。下水站十几秒洗掉；地上用 <Item id="trtr:jar" /> 泼水冲。挖矿戴 <Item id="trtr:cloth_mask" /> 和 <Item id="trtr:leather_gloves" />。
- **氡**：铀矿巷道的空气里会攒这种放射性气体，口罩挡不住。打通两个出口，或者装一台 <Item id="trtr:mine_fan" />，它就攒不起来。

游戏规则 `trtrRadiation` 关掉以后射线不伤人，仪器照常能用。

## 找铀矿

两种矿：

- <Item id="trtr:pitchblende_ore" />：花岗岩里的窄脉，又黑又重，常和银、方铅矿在一起。地面上有 <Item id="trtr:pitchblende_float" />。
- <Item id="trtr:carnotite_ore" />：砂岩里的黄粉，埋得浅，铀少，带着钒。地面上没有痕迹，只能靠仪器。

<Item id="trtr:electroscope" /> 放在地上，空手右键充电，看金箔多久合拢。底下埋着矿，氡从土里冒上来，金箔合得快。十几格挪一次，往快的方向走。有了计数器更省事：拿在手上低头对着地面走。

捡到黑石头不确定是不是，压一张照相干版就知道。

## 仪器

| 仪器 | 怎么用 | 看出什么 |
|---|---|---|
| <Item id="trtr:photographic_plate" /> | 另一只手拿石头右键，过几分钟再右键冲洗 | 有没有放射性 |
| <Item id="trtr:electroscope" /> | 空手右键充电 | 这一处强不强 |
| <Item id="trtr:scintillation_screen" /> | 在黑处右键；另一只手拿样品就数样品 | 弱的样品差多少 |
| <Item id="trtr:geiger_counter" /> | 右键开关，蹲下右键装 <Item id="trtr:dry_cell" /> | 拿着就报读数和今天受了多少，越强响得越密 |
| <Item id="trtr:film_badge" /> | 带在身上，右键冲洗 | 这一片戴上以来一共受了多少 |
| <Item id="trtr:radiation_monitor" /> | 接电网或装干电池，潜行空手换定值 | 正常时给红石信号，超限响铃、断信号 |

干版的 <Item id="trtr:silver_nitrate" /> 由银溶在硝酸里蒸干得来。闪烁屏和夜光漆要 <Item id="trtr:zinc_sulfide" />：硫酸锌溶液里加硫化钠，沉出白粉。这两样都是把刮下来的那一堆单独放进合成格，自动分成一份一份。计数管正中间要一卷 <Item id="trtr:fine_wire" />。

<Reaction id="zinc_sulfide_precipitation" />

## 从矿到黄饼

1. **浸出**：<Item id="trtr:stoneware_vat" /> 里倒硫酸（木槽会被酸蚀穿），投碎铀矿和 <Item id="trtr:pyrolusite_ore" />。一块沥青铀矿要 1.5 份软锰矿里的二氧化锰、6 mol 硫酸。液体变黄绿，渣留在底下，**别扔，镭在渣里**。钾钒铀矿不用软锰矿，渣里是五氧化二钒。

<Reaction id="pitchblende_leaching" />

<Reaction id="carnotite_leaching" />

2. **沉淀**：清液放进 <Item id="trtr:settling_tank" />，倒氨水，沉到底的就是 <Item id="trtr:yellowcake" />。剩的硫酸先吃氨，氨要多备一些。

<Reaction id="yellowcake_precipitation" />

这样出的黄饼里混着锰。它不妨碍卖钱，但做不了反应堆燃料，提纯见[核电](/guide/nuclear-power)。

## 镭

镭在浸出剩的渣里，跟着钡。

1. 渣投进架在火上的缸，加纯碱溶液煮到 353 K 以上，硫酸钡换成碳酸钡。

<Reaction id="radium_metathesis" />

2. 倒掉液体，沉淀换一口缸，用盐酸溶开，蒸干，刮出 <Item id="trtr:radium_barium_chloride" />。

<Reaction id="radium_dissolution" />

3. 四份加一桶水重结晶，得 <Item id="trtr:radium_concentrate" />；再加一桶水和一只烧瓶结晶一次，得四份 <Item id="trtr:radium_salt" />，每份 0.3 毫克。

一块中等的沥青铀矿差不多出一份。镭盐能卖大价钱。成叠的别揣在身上，放进箱子，前面砌铅砖。

### 用处

- <Item id="trtr:luminous_plate" />：自己发光，不烧空气，瓦斯里也能挂。**调漆和做牌子要戴口罩**，不然会把镭吃进去。
- <Item id="trtr:radium_tube" /> 照相：身上带干版，一只手拿镭管，另一只手拿铸件右键（炮管、气缸、轧辊、颚板都行），看出里面有没有缩孔、气孔和裂纹；炮管还告诉你满药打一炮会不会炸膛。
- <Item id="trtr:radium_tube" /> 治病：在医馆里对着停工养病的居民右键，他少躺一天，一人一天一次。
- <Item id="trtr:gamma_gauge" />：隔着壁量里面装了几成，沉淀池、箱子、炉子、锅炉都行，输出红石信号。

## 剂量员

文明 8 级、你做出过盖革计数器，就能派一个居民当剂量员，工位是 <Item id="trtr:radiation_monitor" />。他每天早上给全聚落发徽章，谁今天受够了就下工；巡视周围，把沾脏的地面冲干净；还把水池里凉透的燃料挪进干贮罐。

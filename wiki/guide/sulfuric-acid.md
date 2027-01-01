---
title: 硝石与硫酸
order: 300
icon: trtr:lead_chamber
---

硫酸是后面一切化工的钥匙：盐饼、纯碱、过磷酸钙、硫酸铵、电池、提纯。它要 <Item id="trtr:sulfur" />（或者黄铁矿）和 <Item id="trtr:saltpeter" />。装酸的东西要挑：木头、铁、陶器都会被吃掉，用釉陶、玻璃或铅。

## 硝石

**挖现成的**：石灰岩、白云岩的洞里和崖壁上有 <Item id="trtr:nitre_earth" />（硝土），挖下来的矿块和沤出来的硝土一样投进陶缸淋洗。

**自己沤**：

<Recipe id="trtr:nitre_bed" />

1. 放下 <Item id="trtr:nitre_bed" />，拿着东西右键依次装：2 份 <Item id="trtr:manure" />、1 份熟石灰（或农用石灰）、1 份草木灰。状态行写着还缺什么。
2. 装齐以后沤 3 个游戏日，状态变成“熟了，空手挖出硝土”。空手右键取出 4 块 <Item id="trtr:nitre_dirt" />。

**淋洗成硝石**：

<Recipe id="trtr:raw_stoneware_vat" />

1. 先烧一口 <Item id="trtr:stoneware_vat" />：缸坯进窑膛烧到 1500 K，窑的砌法见[石灰、砂浆与耐火砖](/guide/lime)。把它架在篝火上，倒一桶水，把硝土一块块右键投进去，泡二十秒左右。
2. 投一份 <Item id="trtr:potash" />（或一包钾碱晶体），水里的硝酸钙就换成硝酸钾，白色的垩沉下去。
3. 用木桶从缸里舀出清液，倒进篝火上的 <Item id="trtr:evaporating_pan" />，煮干。舀在桶里的热液会凉，凉透了晶体就析在桶里，趁热倒。
4. 空手右键蒸发锅刮出 <Item id="trtr:crystals" />，放进工作台单独一格，整理成硝石。成分太杂整理不出来。

<Recipe id="trtr:evaporating_pan" />

硝石还能做黑火药、引线和硝肥；行商也卖。

## 硫

- <Item id="trtr:sulfur_ore" />（自然硫）在安山岩、玄武岩、凝灰岩这类火山岩里，盐丘顶上也有。挖下来的矿块就能进硫炉。
- <Item id="trtr:pyrite_ore" />（黄铁矿）长在页岩里，量大得多，但烧出来的炉气带砷，会毒坏铂网（见下）。
- 锌蒸馏罐烧黄铁矿或朱砂时，冷凝室里也攒得出硫磺。

## 先做一点：钟罩

<Recipe id="trtr:bell_jar" />

实验室的量，一次只出两份稀酸，但不用砌任何东西。

1. 一只盛水的容器（陶缸、釉陶罐都行，至少 250 mB 水）上面放 <Item id="trtr:bell_jar" />。状态行写“水封好了”。
2. 拿硫磺右键装进去，再装硝石，火把点着。
3. 十秒后烧完，下面容器里就是稀硫酸。

## 铅室法：成批的稀硫酸

<Recipe id="trtr:sulfur_burner" />

<Recipe id="trtr:lead_chamber" />

<Recipe id="trtr:glover_tower" />

<Recipe id="trtr:gay_lussac_tower" />

1. **硫炉**：放下 <Item id="trtr:sulfur_burner" />，挨着它（上面或侧面）接一段 <Item id="trtr:gas_pipe" />，气管另一头贴着 <Item id="trtr:lead_chamber" />。
2. **铅室**：拿水桶右键加两桶水，再拿硝石右键加硝。
3. 硫炉里右键加硫磺（一次一块，加到装满）、加两块木炭引火，火把点着。硫磺烧起来自己够热，木炭烧完了也不灭，只要硫磺不断。炉气顺着气管进铅室。
4. 空手右键铅室：

> 1820/4000 mB，48% · SO₂ 12 mol · 硝石 0.62 mol · 没有回收塔：棕烟跑掉

百分数是酸的浓度，室酸最浓到 65%。用桶、罐子从铅室舀，或者接管子放到更低的容器里（浓到六成以上才往外流）。

**加两座回收塔**：<Item id="trtr:glover_tower" /> 和 <Item id="trtr:gay_lussac_tower" /> 各一座贴着铅室砌，状态变成“两座回收塔都在”，硝的消耗降到十分之一，也不再冒棕烟。没有塔时每出一份酸要吃掉十分之一份硝，冒出来的二氧化氮有毒。

硫炉也接漏斗：侧面的漏斗送燃料和硫，底下的漏斗把烧剩的铁红接走。

## 浓缩：铅锅到七成八，再上甑

<Recipe id="trtr:lead_evaporating_pan" />

<Recipe id="trtr:retort" />

1. 室酸倒进架在篝火上的 <Item id="trtr:lead_evaporating_pan" />，蒸到 78% **就停**，舀出来。再浓，酸开始吃铅锅：锅边冒烟、嘶嘶响，锅会被蚀穿，酸洒一地。
2. 要更浓的，倒进篝火上的 <Item id="trtr:retort" />（甑，釉陶的，不怕酸），能蒸到 96%。

## 接触法：直接出浓酸

<Recipe id="trtr:contact_converter" />

<Recipe id="trtr:absorption_tower" />

1. 硫炉 → 气管 → <Item id="trtr:contact_converter" /> → 气管 → <Item id="trtr:absorption_tower" />。转化器正下方架一堆篝火。
2. 拿 <Item id="trtr:platinum_net" /> 或 <Item id="trtr:vanadium_catalyst" /> 右键装进转化器。铂网可以从行商那里买，也可以用铂粒和拉丝板自己拉；钒触媒的做法见下一节。
3. 填料塔叠三格以上，最上一格倒水。塔底那一格下面放一口陶缸接酸。
4. 空手右键转化器：要在 700～900 K 之间，状态行写“在温度窗口里”，那时外壳刚要发红。篝火正好；架在点着的熔炉上就太热，一份也不转。

**砷**：烧黄铁矿时炉气里带砷，铂网的活性一点点掉，取下来再装回去也回不来。烧黄铁矿就换钒触媒，它不怕砷，只是活性只有七成。

**烧结**：转化器太热，触媒就永远变钝，状态行会红字提醒。钒触媒过 900 K、铂网过 1000 K 开始掉，越热掉得越快。

## 自己做钒触媒

世上有了接触法（文明 7 级），行商也卖钒触媒；自己做要从磁铁矿里提钒：

1. **钒渣**：用 <Item id="trtr:magnetite_ore" /> 炼出的生铁含钒。这样的铁水进转炉，**不加石灰**吹完出钢，炉前落下的渣就是 <Item id="trtr:vanadium_slag" />。
2. **配料**：钒渣放进磨盘磨成 <Item id="trtr:ground_vanadium_slag" />，和纯碱一起在工作台上合成 <Item id="trtr:vanadium_charge" />。渣里钒越多，要的纯碱越多，纯碱不够就合成不出来。
3. **焙烧**：提钒料进陶窑烧到 1000 K 以上，出 <Item id="trtr:roasted_vanadium_slag" />。
4. **浸出**：熟料投进装水的 <Item id="trtr:leaching_tank" />，钒溶进水里，铁红沉在底下。
5. **沉钒**：清液舀进陶缸，投硫酸铵（氯化铵也行），液体变浑。浑液流过装了滤布的滤布架，或者倒进沉降池放一会儿，空手刮出沉淀。
6. **煅烧**：沉淀进陶窑烧到 650 K 以上，出五氧化二钒晶体。
7. **成型**：晶体、一份钾碱、一份 <Item id="trtr:diatomite" /> 在工作台上合成钒触媒。每 0.5 mol 五氧化二钒出一份，一次最多 8 份。硅藻土长在沼泽里和河边。

五氧化二钒晶体也能炼金属钒：和铝粉一起装进 <Item id="trtr:thermite_pot" />，拿含镁的东西引燃，下面接着装钢水的 <Item id="trtr:steel_ladle" />。钢里有 1% 的钒，硬度加 0.4。

<Reaction id="sulfur_combustion" />

<Reaction id="contact_oxidation" />

## 用酸做肥料

- **过磷酸钙**：一只 <Item id="trtr:settling_tank" /> 里倒稀硫酸，投骨灰，沉一分钟，空手刮出晶体，整理成 <Item id="trtr:superphosphate" />。
- **硫酸铵**：焦炉的粗氨水和硫酸倒进篝火上的蒸发锅煮干，刮出晶体整理成 <Item id="trtr:ammonium_sulfate" />。

<Recipe id="trtr:settling_tank" />

<Reaction id="superphosphate" />

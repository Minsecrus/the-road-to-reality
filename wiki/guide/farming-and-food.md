---
title: 种田与食物
order: 700
icon: trtr:wooden_plough
---

在这个模组里，地会越种越瘦，食物放久了会坏，天天吃同一样东西也得不到好处。这一篇讲怎么让田一直有收成、粮食怎么变成面包和粥、肉怎么存得住。

## 种子从哪来

打草、蕨（不用剪刀）时偶尔掉种子：<Item id="trtr:barley" />、<Item id="trtr:bean" />、<Item id="trtr:flax_seeds" />、<Item id="trtr:hemp_seeds" />、<Item id="trtr:gourd_seeds" />，以及黍、油菜、芝麻、甜菜。河边、沼泽、丛林里的草掉 <Item id="trtr:rice" />，暖和的地方掉棉籽。原版的小麦照旧。

| 作物 | 吃地 | 特点 |
|---|---|---|
| 小麦 | 氮磷中等，钾少 | |
| 大麦、黍 | 都少 | 耐贫瘠、耐酸碱，产量稳 |
| 豆 | 不吃氮，**反而加氮** | 和粮食轮着种 |
| 水稻 | 中等 | 只在水田里长：耕地湿透，旁边一格是水 |
| 麻 | 氮多 | 出麻纤维 |
| 甜菜 | 氮钾多 | 在篝火上熬成糖 |

## 耕地

<Recipe id="trtr:wooden_plough" />

<Recipe id="trtr:flint_sickle" />

- <Item id="trtr:wooden_plough" /> 对着泥土或草方块右键，朝你面对的方向一次耕一行五格。铜铧犁七格，铁铧犁九格。用拴绳牵着一头牛或马（六格以内）时一次耕四倍长。
- <Item id="trtr:flint_sickle" /> 收一株成熟的作物，周围一圈成熟的一起倒；铁镰两圈。没熟的不动。
- **刀耕火种**：拿火把右键地上的草、蕨、灌木，烧掉植被，这一格土加钾、加磷、pH 升一点。每块地只能烧一次。

## 看懂地力

潜行、空手右键耕地（或耕地上的作物），屏幕下方显示：

> 氮 52  磷 66  钾 59  pH 6.6

满是 100。草原、河边的地开头最肥；沙地和针叶林的地又酸又瘦；丛林的表土一开始很好，但一季就耗光。

- 每收一茬成熟的作物，按作物扣掉氮磷钾。没熟就拔的不扣。
- 产量 = 氮、磷、钾里最缺的那一样的满足程度 × pH 是否合适。一块麦地连收五茬以后，产量只剩五分之一。
- **休耕**：收完不种，每过一季（4 个游戏日）回 8 点氮，下次种下去时一次算上。

## 施肥

拿着肥料对着耕地右键（种着作物的也行）：

| 肥料 | 补什么 | 从哪来 |
|---|---|---|
| <Item id="trtr:manure" /> | 氮、磷、钾都补一些 | <Item id="trtr:manure_pen" /> 放在牲畜旁边，每头每天一份，隔天来空手收 |
| <Item id="trtr:wood_ash" /> | 钾，pH 稍升 | 炉灶、窑里攒的 |
| 骨粉 | 磷 | 骨头上磨盘或石磨盘。施在作物上**不再催熟** |
| <Item id="trtr:river_mud" /> | 氮、磷一点 | 挖掘棒在水下挖 |
| <Item id="trtr:agricultural_lime" /> | pH 升一整点 | 方解石磨，或熟石灰 |
| 石膏粉 | 只把偏碱的地拉回中性 | 石膏岩磨 |
| 硝肥、硫酸铵、硝酸铵 | 大量的氮；硫酸铵让地变酸 | 化工那几篇 |
| 过磷酸钙、托马斯磷肥 | 大量的磷 | 同上 |
| 钾肥 | 大量的钾 | 钾碱合成 |

超过 100 的部分浪费掉，还会随水流走污染下游。

## 水

- <Item id="trtr:irrigation_channel" />（土渠）从贴着水的一格开始，一格一格接出去，渠里有水，周围四格的耕地照常湿润。土渠渗漏，最多引五格；<Item id="trtr:lined_irrigation_channel" />（衬砌的）引十五格。
- 种水稻就把耕地挖在渠边或水边。

<Recipe id="trtr:irrigation_channel" />

## 粮食变成能吃的

<Recipe id="trtr:quern" />

<Recipe id="trtr:flail" />

<Recipe id="trtr:threshing_floor" />

<Recipe id="trtr:brick_oven" />

1. **脱粒**：<Item id="trtr:flail" /> 拿在一只手，谷物拿在另一只手，对着 <Item id="trtr:threshing_floor" /> 右键，一下打四份 <Item id="trtr:threshed_grain" />，还得一捆秸秆。捣矿机也能脱粒。
2. **磨粉**：拿着谷物右键 <Item id="trtr:quern" />（石磨盘）磨出 <Item id="trtr:flour" />。脱过粒的多出一份；水力磨盘再多一份。
3. **面包**：面粉一份份右键放进 <Item id="trtr:brick_oven" />（一炉八份），再拿一块柴或炭右键点着，烤一会儿后空手取出面包，顺带一份草木灰。
4. **陶釜**：<Item id="trtr:clay_pot" /> 放在燃着的篝火上，倒一份水（皮囊、水桶、葫芦都行），放食材，等半分钟，拿碗右键盛：有肉的是炖菜，只有粮食的是粥，放几样出几碗。不放水只放生脂肪，熬出牛油。釜上加一只 <Item id="trtr:steamer" />（陶甑），放面粉，蒸出蒸饼。

<Recipe id="trtr:raw_clay_pot" />

<Recipe id="trtr:raw_steamer" />

## 肉和鱼存得住

生肉、鱼放进背包或掉在地上那一刻就记下日子，到期就坏，提示里写“还能放几天”。坏了的吃了会饥饿。

| 怎么处理 | 能放多久 |
|---|---|
| 生的 | 3 天 |
| 烤熟、炖菜 | 5 天 |
| 晾架晾干 | 30 天 |
| 晾架下面有燃着的篝火：熏肉 | 60 天 |
| 腌：一块生肉加一份盐在工作台上合成 | 120 天 |
| 陶缸油封 | 200 天 |

<Recipe id="trtr:meat_rack" />

<Recipe id="trtr:lean_to" />

<Recipe id="trtr:salted_meat" />

**晾架**：拿生肉右键挂上一块，过一阵自己晾好，空手取下。淋雨时不干，在上方两格处架一个 <Item id="trtr:lean_to" />（窝棚）挡雨。下面的篝火一直燃着才成熏肉，中途灭了只是肉干。

**盐**：陶釜对着海水右键舀一釜卤水，放到篝火上熬，得两份 <Item id="trtr:salt" />，釜还给你。

**冰窖**：<Item id="trtr:ice_box" /> 里放着冰或雪块时，生鲜能放十倍久。平原上冰每天化掉一块，越热化得越快，终年结冰的地方不化。这个十倍就是温度标尺在 0 ℃ 稍下那一点的值；要更冷、要不化的冰，见[制冷](/guide/refrigeration)。

<Recipe id="trtr:ice_box" />

## 吃杂一点

最近十顿里吃过四种以上不同的食物，就多两点生命上限，还回一阵血。一直吃一样的，好处就没了，但没有惩罚。

## 鱼梁

<Item id="trtr:fish_weir" /> 插在流动的水边，鱼自己进来，最多攒四条，空手收。水被污染时进鱼少。

<Recipe id="trtr:fish_weir" />

腐坏和地力都有对应的游戏规则（`trtrFoodSpoilage`、`trtrSoilFertility`），服主可以关掉。

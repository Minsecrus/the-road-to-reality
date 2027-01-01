---
title: 武器与盔甲
order: 720
icon: trtr:iron_sword
---

原版的铁剑、铁甲、盾和弩在这里做不出来，换成自己锻的。剑的伤害看刃口多硬，越硬涨得越快；盔甲看最软的那片料。把鼠标放在物品上，写的就是这一件的数。

## 一张表看完

热处理都做对时的数。攻击速度：剑和矛 1.6，斧 0.9，刀 2.2。铁剑、钢剑、弹簧钢剑、高速钢剑是同一种剑条用不同的料锻的，做出来名字会变；斧、矛、刀、镐、锹也一样。

| | 伤害 | 护甲 | 韧性 | 减速 | 耐久 |
|---|---|---|---|---|---|
| <Item id="trtr:copper_sword" name="青铜剑" look="bronze_sword" />（锡一成，锻满） | 6 | | | | 320 |
| <Item id="trtr:iron_sword" /> | 6 | | | | 350 |
| <Item id="trtr:iron_sword" name="钢剑" look="steel_sword" />（紫回火） | 10 | | | | 600 |
| <Item id="trtr:iron_sword" name="弹簧钢剑" look="steel_sword" /> | 11 | | | | 4000 |
| <Item id="trtr:iron_sword" name="高速钢剑" look="steel_sword" /> | 15 | | | | 5000 |
| <Item id="trtr:carbide_sword" /> | 18 | | | | 8000 |
| <Item id="trtr:iron_axe" name="斧" /> | 剑的 1.3 倍，铁的 9 | | | | 同剑 |
| <Item id="trtr:iron_spear" name="矛" />（多够 1.5 格，不能横扫） | 剑的 0.9 倍，铁的 5.5 | | | | 剑的九成 |
| <Item id="trtr:iron_knife" name="刀" /> | 剑的 0.6 倍，铁的 5 | | | | 剑的八成 |
| <Item id="trtr:iron_crossbow" name="钢弩" />（紫回火，张弦 1.8 秒） | 平均 14 | | | | 480 |
| <Item id="trtr:compound_crossbow" />（张弦 1.25 秒） | 平均 22 | | | | 3200 |
| <Item id="trtr:quilted_jacket" name="棉甲" />一套 | | 8 | 0 | | 90～130 |
| <Item id="trtr:bronze_cuirass" name="青铜甲" />一套 | | 13 | 0 | 4% | 150～220 |
| <Item id="trtr:mail_hauberk" name="锁子甲" />一套 | | 15 | 1 | 3% | 熟铁丝 130～190，钢丝翻倍 |
| <Item id="trtr:plate_cuirass" name="板甲" />一套 | | 19 | 6 | 8% | 360～530，合金钢翻倍 |
| <Item id="trtr:nylon_vest" /> | | 6 | 2 | | 1000 |
| <Item id="trtr:plate_vest" />一套 | | 20 | 16 | 3% | 1300～1800 |
| <Item id="trtr:carbide_pickaxe" />（硬度 9.5，速度 12） | | | | | 8000 |
| <Item id="trtr:iron_shovel" name="高锰钢锹" look="steel_shovel" />（速度 12） | | | | | 8000 |
| <Item id="trtr:iron_pickaxe" name="铬钢、高速钢工具" look="steel_pickaxe" /> | | | | | 1800 / 5000 |

插板背心一套在护甲以外再挡掉物理伤害的 35%、箭和爆炸的 60%，四件各担一份，少穿一件少一份。尼龙背心另外挡掉箭和爆炸的 40%。

## 青铜

1. 拿 <Item id="trtr:mold_blank" /> 对着空中右键，[照着轮廓刻出](/guide/fire-and-pottery#做陶范)剑范和甲片范，进窑烧成陶范。有了剑条就拿它往范坯上压，不用再刻；甲片范也能拿木碗压。
2. 和铸工具一样浇：剑条、甲片各用两锭的料。
3. 另一只手拿石锤冷锻，动作栏数着次数，锻满就停，再锤会裂。锡一成的青铜能锻五下，锡多了一下就裂。
4. 剑条配绳和木棍；甲片配皮革：头盔一片，胸甲两片，胫甲一片，靴一片。

## 棉甲

布和羊毛一层层缝起来，没有金属也能挡八点，和皮甲比还多一点，走路不慢。

<Recipe id="trtr:quilted_jacket" />

## 锻剑、矛和弩

锻法和锻工具头一样，落点见 [锻造与钢](/guide/forging)。

| 锻件 | 用料 | 锤法 |
|---|---|---|
| 剑条 | 两根条锻合 | 拔长三下 |
| 矛头 | 一根条 | 拔长两下，弯折一下 |
| 弩臂 | 两根条锻合 | 拔长三下，弯折一下 |

定形以后淬火、回火到紫，再装柄。不回火的更硬，但用不到三成的寿命就断；没淬火的软，弩臂也没力气。

<Recipe id="trtr:iron_crossbow" />

<Recipe id="trtr:boarded_shield" />

盾的挡法和原版一样，配方里的铁箍是箍木桶的那种。

## 锁子甲和板甲

**锁子甲**：两根熟铁条、一份动物脂和 <Item id="trtr:draw_plate" /> 放进合成格，拉出六卷 <Item id="trtr:iron_wire" />，拉丝板留下。丝拉过就硬了，不用淬火。丝加铁钉编成四件，一套二十一卷。

<Recipe id="trtr:mail_hauberk" />

**板甲**：每件甲片从一块 <Item id="trtr:iron_plate" /> 敲起。

| 甲片 | 锤法 | 拼成 |
|---|---|---|
| <Item id="trtr:iron_helmet_bowl" /> | 拔长一下，弯折一下 | 盔 |
| <Item id="trtr:iron_breastplate" />（要两片） | 拔长一下，弯折两下 | 胸甲 |
| <Item id="trtr:iron_cuisses" /> | 拔长两下，弯折一下 | 腿甲 |
| <Item id="trtr:iron_sabatons" /> | 镦粗一下，弯折一下 | 靴 |

用渗过碳的板或者平炉、转炉的钢板来敲，淬火回火到紫，再配鞣制革和铁钉。几片里只要有一片没淬火，整件就按软的算。

## 合金钢：每种钢要自己的火

合金钢锭从 <Item id="trtr:steel_ladle" /> 里来，放进锻炉就是条料。提示框的名字会写明是哪种钢。

| 钢 | 成分（按重量） | 热处理 | 用在 |
|---|---|---|---|
| 弹簧钢 | 碳 0.8%，铬 1% 以上，钒 0.15% 以上 | 油淬，回火到紫 | 剑、弩臂、板甲 |
| 高速钢 | 钨 18% 以上，铬 4%，钒 1% | 油淬，再烧到刚刚暗红（800～900 K）就夹出来；没红不算数，再热就软了 | 剑、斧、镐、机床刀具 |
| 高锰钢 | 碳 1.2%，锰 13% 以上 | 樱红淬水，不回火；淬过别再烧热 | 锹、钢盔 |

- 合金钢的锄头一次锄三乘三格，蹲下只锄一格。
- 滑轮弩的弩臂要弹簧钢的，油锯的锯头要高速钢的，都得淬过火、回过火。

<Recipe id="trtr:compound_crossbow" />

## 硬质合金

1. 钨粉和炭黑按一比一装进 <Item id="trtr:tube_furnace" />，通氢，架在鼓着风的炉火上，1400 K 以上渗成碳化钨。钨粉怎么来见 [钨、钼、硒](/guide/rare-metals)。
2. 一份碳化钨、一撮镍和 <Item id="trtr:pressing_mold" /> 压出两对 <Item id="trtr:carbide_blank" />，压模留下。
3. 坯放进通着氢的 <Item id="trtr:sintering_bottle" />，它自己通电烧到 1720 K，镍化开把粉粒粘住，成 <Item id="trtr:carbide_tip" />。
4. 用黄铜和硼砂钎焊在钢镐头、钢剑条上。

<Recipe id="trtr:carbide_pickaxe" />

<Recipe id="trtr:carbide_sword" />

## 尼龙背心和插板背心

- **尼龙背心**：八块尼龙布。
- **插板**：碳化硅、硅、炭黑、酚醛树脂和压模压成 <Item id="trtr:green_ceramic_plate" />，放进 <Item id="trtr:resistance_furnace" />，炉子自己烧到 1750 K 保温，成 <Item id="trtr:ceramic_plate" />。两块插进芳纶背心。它不会碎，不用换。
- **锰钢盔**：一块高锰钢板、压模、鞣制革和一块芳纶布，一次压成。
- **护腿和靴**：芳纶布，靴子再加鞣制革和硫化橡胶。

<Recipe id="trtr:plate_vest" />

<Recipe id="trtr:combat_helmet" />

## 油锯

<Recipe id="trtr:chainsaw" />

拿着它对装汽油的容器右键灌满，或者把汽油罐拿在另一只手里右键。500 mB 能锯五十段原木。锯断树脚，上面连着的原木全下来；蹲下只锯一段。没油的油锯锯不动东西。汽油见 [石油](/guide/petroleum)，零件见 [内燃机](/guide/engines)。

## 附魔

所有带耐久的工具、兵器和盔甲都能放上附魔台，附哪种和原版同类一样。材料越好越容易出高等级：燧石最差，硬质合金和芳纶最好。附魔书在铁砧上贴：<Item id="trtr:iron_anvil" /> 空着时空手右键，打开的就是铁砧界面。

## 修

工具用掉三分之一寿命，刃口就钝了；用掉三分之二，刃上崩出缺口。图标上看得见，不用等它断在手里。

- **铁砧上**：和同一种料放在一起。熟铁配熟铁条，钢配钢条，合金钢要同一个牌号的锭或条，青铜配青铜锭，硬质合金配刀头，背心配它的布。
- **重锻**：把用旧的铁家伙和锤子放进合成格，拆出锻件，磨损记在上面。烧到锻造温度在砧上锤一下，就和新的一样；再淬火、回火、装回去。附魔还在。板甲也这样修。只费一副绳柄或皮革，不花金属，也不花经验。
- 铁、钢的刃具照旧能用 <Item id="trtr:iron_file" /> 锉回四分之一。

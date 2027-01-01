---
title: 电弧炉与碳化硅
order: 410
icon: trtr:arc_furnace
---

电弧炉烧得到 3300 K，木炭和焦炭够不着的还原都在这里做：铁合金、电石、白磷。电阻炉装上砂和炭烧出碳化硅。两种炉子一开就是二三十千瓦，电流两三百安，一路都要用 <Item id="trtr:busbar" />：架空导线过 100 A 就熔断，熔断器过 60 A 就断。

## 先烧石墨电极

<Recipe id="trtr:green_electrode" />

1. <Item id="trtr:resistance_furnace" /> 里只放 <Item id="trtr:green_electrode" />，拿着右键一根根放。混进别的料就不会石墨化。
2. 空手右键开机，它自己要 20 kW，往 2800 K 升。
3. 到温后保温一分钟，空手右键取出 <Item id="trtr:graphite_electrode" />。

空手右键看状态：“通电 · 表上 2800 K → 2800 K · 电够用，灯是亮的”。炉子自带一只测温表，箭头后面是要去的温度。电给得不足时炉温停在半路，保温就不算数。

## 开电弧炉

<Recipe id="trtr:arc_furnace" />

1. 拿石墨电极右键装上，一根烧 10 分钟，最多装三根。状态行末尾是还剩多少秒。
2. **潜行空手右键调温**，每次加 100 K，过了 3300 K 回到 1500 K。温度越高越费电：2000 K 要 34 kW，2400 K 要 42 kW。
3. 拿料右键一件件投进去。
4. 空手右键通电，一分多钟到温。
5. **先断电，再空手右键一次出炉**。通着电时右键只是开关。金属出成一块，剩下的出成一件 <Item id="trtr:slag" />。炉子正下方放一只 <Item id="trtr:steel_ladle" />，金属就直接流进钢包，还是钢水。

炉子往外冒一氧化碳，放在露天或者通风的地方。

## 炼什么

| 炉料 | 设定温度 | 出什么 |
|---|---|---|
| 铬铁矿矿块 1 : 木炭 2 | 2000 K | 铬铁 |
| 软锰矿矿块 1 : 木炭 1 | 2000 K | 锰铁 |
| 硅镁镍矿矿块 1 : 木炭 1 | 2000 K | 镍铁 |
| 沙子 2 : 木炭 2 : 铁锭 1 | 2000 K | 硅铁 |
| <Item id="trtr:lime_flux" /> 4 : 木炭 2 | 2400 K | 含电石的渣 |
| 磷块岩矿块 1 : 沙子 3 : 木炭 3 | 2000 K | 白磷 |

- **铬铁**：<Item id="trtr:chromite_ore" /> 在辉长岩里。铬铁投进装着钢水的钢包，炼出含铬的合金钢。铬在 2944 K 沸腾，别把温度调到头。

  <Reaction id="chromite_reduction" />

- **锰铁**：<Item id="trtr:pyrolusite_ore" /> 热到 808 K 先放掉一半的氧，再被木炭还原。锰在 2334 K 沸腾，设 2000 K 正好。

  <Reaction id="manganous_reduction" />

- **镍铁**：<Item id="trtr:garnierite_ore" /> 直接投，矿里的铁一起还原。

- **硅铁**：炭要给够，少了硅石留在渣里。

  <Reaction id="silica_reduction" />

- **电石**：设 2300 K 不够，炉温总差一点点。整件渣拿去右键 <Item id="trtr:carbide_lamp" />，亮度 14。一件渣添一次，最多亮一小时，料再多也是一小时，所以一炉只烧上面这点。电石灯是明火，有瓦斯的地方不能点。

  <Reaction id="carbide_formation" />

- **白磷**：炉子旁边紧挨一口装了水的 <Item id="trtr:stoneware_vat" />，磷蒸气进水里凝成沉淀，断电后空手刮出来。没有水，磷就跟着烟气跑掉。

  <Reaction id="phosphorus_furnace" />

<Recipe id="trtr:carbide_lamp" />

## 硅钢片

含硅 3% 的钢做发电机和电动机的铁芯，铁损少一半，效率从 85% 到 88%。

1. 电弧炉正下方放一只空钢包，投 10 锭铁、2 份沙子、2 份木炭，设 2000 K，烧到温后断电，空手右键出炉。
2. 马上空手右键钢包，浇成 <Item id="trtr:alloy_steel_ingot" />。
3. 锭放进锻炉烧红，过 <Item id="trtr:rolling_mill" /> 轧成板。板上写着“硅钢片”就成了。
4. 合成发电机或电动机时，四角的铁换成这种板。

<Recipe id="trtr:dynamo" />

## 碳化硅

1. 电阻炉里放 5 份沙子、8 份木炭，拿着右键放。
2. 空手右键开机。有沙又有炭时它自己往 2500 K 升，不管你设的是多少，要 20 kW。
3. 大约两分钟后空手右键取出碳化硅粉。

拿碳化硅右键 <Item id="trtr:grinder" />，装上当砂轮，磨轴承和阀面快三倍。

<Reaction id="carborundum" />

# 物质与反应总表

化学引擎的全部种子数据。反应表里的方程式用 ASCII 化学式书写，`scripts/check_reactions.py` 会逐条解析并检查配平；改动本表后运行该脚本。

## 求解规则

1. **确定性**（ADR-002）：条件满足，就按限制反应物完全转化。
2. **优先级**：同一体系里可发生多个反应时，按表中顺序，先到先得。顺序依据热力学次序（Ellingham 图上氧化物越不稳定越先被还原，越稳定越先生成）。
3. **求解到稳态**：每个热力步内反复求解，直到没有反应可发生或达到 32 次上限。
4. **条件轴**：温度窗口、催化剂（存在即可，不消耗）、相（要求某物质为液或气）、电位（电解反应，只在电解槽里生效）、压力（M4d）。
5. **可逆反应**不做平衡计算，写成两条温度窗口不重叠的单向反应；唯一的例外是迪肯法，`process.Deacon` 按平衡常数算转化率。
6. **速率**由设备决定：每步供给的反应物（空气、鼓风、电量）就是速率上限。
7. **气体**在敞开设备里每步结束时排入环境；密闭设备里留存并计压力。

## 物质

列：化学式 / 熔点 K / 沸点或分解 K / 密度 g·cm⁻³ / 备注。`—` 表示不适用或不用。密度用于重力选矿，熔点用于判断炉内是固是液。

### 单质

| id | 式 | 熔 | 沸 | 密度 | 备注 |
|---|---|---|---|---|---|
| carbon | C | 3800 | 4300 | 1.6 | 木炭、焦炭；石墨另记 |
| graphite | C | 3800 | 4300 | 2.26 | 石墨；与木炭分开记，不参与燃烧反应 |
| sulfur | S | 388 | 718 | 2.07 | |
| phosphorus | P4 | 317 | 553 | 1.82 | 白磷，自燃 |
| iron | Fe | 1811 | 3134 | 7.87 | |
| copper | Cu | 1358 | 2835 | 8.96 | |
| tin | Sn | 505 | 2875 | 7.29 | |
| lead | Pb | 600 | 2022 | 11.34 | |
| zinc | Zn | 693 | 1180 | 7.14 | 沸点低 |
| beta_brass | CuZn | 1153 | — | 8.4 | β 黄铜：溶在铜里的锌，不随锌的沸点挥发 |
| silver | Ag | 1235 | 2435 | 10.49 | |
| gold | Au | 1337 | 3243 | 19.3 | |
| mercury | Hg | 234 | 630 | 13.53 | 常温液态 |
| selenium | Se | 494 | 958 | 4.81 | 红硒 |
| arsenic | As | — | 887 | 5.73 | 升华 |
| antimony | Sb | 904 | 1860 | 6.70 | |
| nickel | Ni | 1728 | 3003 | 8.90 | |
| chromium | Cr | 2180 | 2944 | 7.19 | |
| manganese | Mn | 1519 | 2334 | 7.21 | |
| tungsten | W | 3695 | 6203 | 19.25 | |
| molybdenum | Mo | 2896 | 4912 | 10.28 | |
| vanadium | V | 2183 | 3680 | 6.11 | 合金元素（017） |
| aluminum | Al | 933 | 2743 | 2.70 | |
| magnesium | Mg | 923 | 1363 | 1.74 | |
| sodium | Na | 371 | 1156 | 0.97 | |
| silicon | Si | 1687 | 3538 | 2.33 | |
| platinum | Pt | 2041 | 4098 | 21.45 | |
| oxygen | O2 | 54 | 90 | — | 气 |
| hydrogen | H2 | 14 | 20 | — | 气 |
| nitrogen | N2 | 63 | 77 | — | 气 |
| chlorine | Cl2 | 172 | 239 | — | 气，重于空气 |

### 氧化物

| id | 式 | 熔 | 沸/分解 | 密度 | 备注 |
|---|---|---|---|---|---|
| water | H2O | 273 | 373 | 1.0 | |
| carbon_monoxide | CO | 68 | 81 | — | 气，毒 |
| carbon_dioxide | CO2 | — | 195 | — | 气 |
| methane | CH4 | 91 | 112 | — | 气；瓦斯。只为井下浓度和爆后气记账，不展开有机化学（mineworks） |
| sulfur_dioxide | SO2 | 201 | 263 | — | 气，毒 |
| hydrogen_sulfide | H2S | 187 | 213 | — | 气，毒；硫化物废渣遇潮放出 |
| sulfur_trioxide | SO3 | 290 | 318 | — | |
| nitric_oxide | NO | 109 | 121 | — | 气 |
| nitrogen_dioxide | NO2 | 262 | 294 | — | 气，棕色 |
| silica | SiO2 | 1986 | 2503 | 2.65 | 石英 |
| alumina | Al2O3 | 2345 | 3250 | 3.95 | |
| calcium_oxide | CaO | 2854 | 3125 | 3.34 | 生石灰 |
| magnesium_oxide | MgO | 3125 | 3870 | 3.58 | |
| copper_oxide | CuO | 1599 | — | 6.31 | 黑 |
| cuprous_oxide | Cu2O | 1505 | — | 6.0 | 红 |
| wustite | FeO | 1650 | — | 5.74 | |
| hematite | Fe2O3 | 1838 | — | 5.26 | |
| magnetite | Fe3O4 | 1870 | — | 5.17 | 磁性 |
| cassiterite | SnO2 | 1903 | — | 6.95 | |
| litharge | PbO | 1161 | 1750 | 9.53 | |
| minium | Pb3O4 | — | 770 | 8.3 | 红丹，颜料 |
| lead_dioxide | PbO2 | — | 563 | 9.38 | 蓄电池 |
| zinc_oxide | ZnO | 2248 | — | 5.61 | |
| arsenic_trioxide | As2O3 | 585 | 738 | 3.74 | 砒霜，剧毒 |
| copper_arsenate | Cu3(AsO4)2 | — | — | 5.2 | 砷酸铜；含砷矿焙砂里的残砷 |
| pyrolusite | MnO2 | — | 808 | 5.03 | |
| manganous_oxide | MnO | 2218 | — | 5.43 | |
| chromia | Cr2O3 | 2708 | — | 5.22 | |
| tungsten_trioxide | WO3 | 1746 | — | 7.16 | |
| selenium_dioxide | SeO2 | — | 588 | 3.95 | 升华；易溶于水 |
| molybdenum_trioxide | MoO3 | 1068 | 1428 | 4.69 | 高温升华 |
| nickel_oxide | NiO | 2228 | — | 6.67 | |
| phosphorus_pentoxide | P2O5 | 613 | 633 | 2.39 | |
| boron_trioxide | B2O3 | 723 | 2133 | 2.46 | |
| barium_peroxide | BaO2 | 723 | 1073 | 4.96 | |
| barium_oxide | BaO | 2190 | — | 5.72 | Brin 法原料 |
| vanadium_pentoxide | V2O5 | 963 | 2023 | 3.36 | 接触法的耐砷催化剂 |
| coulsonite | FeV2O4 | 2020 | — | 5.2 | 钒尖晶石；磁铁矿的伴生钒，转炉钒渣的主角 |
| silicon_carbide | SiC | 3100 | — | 3.21 | 碳化硅（金刚砂），磨料，硬度 9.5 |

### 硫化物

| id | 式 | 熔 | 密度 | 备注 |
|---|---|---|---|---|
| chalcocite | Cu2S | 1403 | 5.6 | 辉铜矿 |
| chalcopyrite | CuFeS2 | 1223 | 4.2 | 黄铜矿 |
| troilite | FeS | 1467 | 4.84 | |
| pyrite | FeS2 | — | 5.0 | 黄铁矿；820 K 分解 |
| galena | PbS | 1391 | 7.6 | |
| copper_selenide | Cu2Se | 1386 | 6.84 | 硫化铜矿里的硒；跟着粗铜进阳极泥 |
| molybdenite | MoS2 | — | 4.8 | 辉钼矿；斑岩铜矿深部 |
| sphalerite | ZnS | 1973 | 4.1 | |
| cinnabar | HgS | — | 8.1 | 853 K 升华 |
| acanthite | Ag2S | 1098 | 7.2 | 辉银矿；银脉的主矿物 |
| arsenopyrite | FeAsS | — | 6.1 | 毒砂 |
| pentlandite | Fe9Ni9S16 | — | 4.8 | 镍黄铁矿；硫化型镍矿 |
| tennantite | Cu12As4S13 | — | 4.65 | 砷黝铜矿；900 K 起焙烧 |
| copper_arsenide | Cu3As | 1100 | 7.5 | 砷化铜；溶在铜液里的砷，算金属相 |
| sodium_sulfide | Na2S | 1449 | 1.86 | |
| barium_sulfide | BaS | 2500 | 4.25 | 重晶石还原产物 |
| calcium_sulfide | CaS | 2798 | 2.59 | 路布兰废渣 |
| potassium_sulfide | K2S | 1113 | 1.74 | |

### 碳酸盐、硅酸盐、氢氧化物

| id | 式 | 熔/分解 | 密度 | 备注 |
|---|---|---|---|---|
| malachite | Cu2CO3(OH)2 | 620 分解 | 4.0 | 孔雀石 |
| azurite | Cu3(CO3)2(OH)2 | 620 分解 | 3.8 | 蓝铜矿 |
| calcium_carbonate | CaCO3 | 1170 分解 | 2.71 | 石灰岩 |
| dolomite | CaMg(CO3)2 | 1100 分解 | 2.85 | |
| siderite | FeCO3 | 800 分解 | 3.9 | |
| smithsonite | ZnCO3 | 570 分解 | 4.4 | 炉甘石 |
| sodium_carbonate | Na2CO3 | 1124 | 2.54 | 纯碱 |
| sodium_bicarbonate | NaHCO3 | 420 分解 | 2.2 | |
| potassium_carbonate | K2CO3 | 1164 | 2.43 | 草木灰碱 |
| barium_carbonate | BaCO3 | 1633 分解 | 4.29 | 毒重石 |
| calcium_hydroxide | Ca(OH)2 | 853 分解 | 2.21 | 熟石灰 |
| sodium_hydroxide | NaOH | 591 | 2.13 | 烧碱 |
| potassium_hydroxide | KOH | 633 | 2.04 | |
| goethite | FeO(OH) | 600 分解 | 4.3 | 褐铁矿、沼铁 |
| gibbsite | Al(OH)3 | 500 分解 | 2.42 | 铝土矿主成分 |
| kaolinite | Al2Si2O5(OH)4 | 820 分解 | 2.6 | 黏土 |
| serpentine | Mg3Si2O5(OH)4 | 870 分解 | 2.55 | 蛇纹石；蛇纹岩的主成分，纤维状的是温石棉 |
| metakaolin | Al2Si2O7 | — | 2.5 | 低温陶 |
| mullite | Al6Si2O13 | 2110 | 3.1 | 耐火相 |
| calcium_silicate | CaSiO3 | 1817 | 2.9 | 炉渣 |
| fayalite | Fe2SiO4 | 1478 | 4.39 | 块炼渣 |
| alite | Ca3SiO5 | 2340 | 3.15 | 水泥熟料 |
| sodium_silicate | Na2SiO3 | 1361 | 2.4 | 水玻璃 |
| potassium_silicate | K2SiO3 | 1249 | 2.3 | |
| sodium_aluminate | NaAlO2 | 1923 | 1.5 | 溶液 |

### 盐与酸

| id | 式 | 熔/沸/分解 | 密度 | 备注 |
|---|---|---|---|---|
| sodium_chloride | NaCl | 1074 | 2.16 | |
| sylvite | KCl | 1043 | 1.98 | 钾盐；岩盐层顶部 |
| potassium_nitrate | KNO3 | 607；670 分解 | 2.11 | 硝石 |
| calcium_nitrate | Ca(NO3)2 | 834 | 2.5 | 硝土主成分 |
| sodium_sulfate | Na2SO4 | 1157 | 2.66 | 芒硝、盐饼 |
| sodium_bisulfate | NaHSO4 | 588 | 2.74 | |
| potassium_bisulfate | KHSO4 | 470 | 2.24 | |
| copper_sulfate | CuSO4 | 833 分解 | 3.6 | 胆矾 |
| ferrous_sulfate | FeSO4 | 950 分解 | 3.65 | 绿矾 |
| zinc_sulfate | ZnSO4 | 953 分解 | 3.54 | |
| nickel_sulfate | NiSO4 | 1113 分解 | 3.68 | 镀镍液；精炼铜电解液里的镍 |
| silver_nitrate | AgNO3 | 485；713 分解 | 4.35 | 镀银液 |
| lead_sulfate | PbSO4 | 1360 | 6.29 | |
| gypsum | CaSO4(H2O)2 | 400 脱水 | 2.32 | |
| plaster | (CaSO4)2H2O | — | 2.7 | 熟石膏 |
| anhydrite | CaSO4 | 1733 | 2.96 | |
| barite | BaSO4 | 1853 | 4.5 | 重晶石 |
| calcium_chloride | CaCl2 | 1045 | 2.15 | |
| ammonium_chloride | NH4Cl | 611 升华 | 1.52 | |
| ammonium_sulfate | (NH4)2SO4 | 508 分解 | 1.77 | 氮肥 |
| ammonium_nitrate | NH4NO3 | 443；483 分解 | 1.72 | 硝铵，氮肥 |
| ammonium_molybdate | (NH4)2MoO4 | 460 分解 | 2.28 | 验磷的试剂 |
| manganese_chloride | MnCl2 | 927 | 2.98 | |
| magnesium_chloride | MgCl2 | 987 | 2.32 | |
| magnesium_hydroxide | Mg(OH)2 | 623 分解 | 2.34 | 苦卤加石灰乳沉下；镁砂的原料（lime 模块 `Magnesia`） |
| calcium_hypochlorite | Ca(ClO)2 | 373 分解 | 2.35 | 漂白粉有效成分 |
| fluorite | CaF2 | 1691 | 3.18 | |
| cryolite | Na3AlF6 | 1285 | 2.95 | |
| tricalcium_phosphate | Ca3(PO4)2 | 1943 | 3.14 | 骨灰、磷灰石 |
| monocalcium_phosphate | Ca(H2PO4)2 | 382 分解 | 2.22 | 过磷酸钙有效成分 |
| chromite | FeCr2O4 | 2450 | 4.8 | |
| sodium_chromate | Na2CrO4 | 1065 | 2.70 | 铬料熟料里可溶的那一份，黄色 |
| basic_chromium_sulfate | Cr(OH)SO4 | — | 2.50 | 铬盐，铬鞣用（chemworks 模块 `ChromeSalts`） |
| sodium_metavanadate | NaVO3 | 903 | 2.84 | 钒渣熟料里可溶的那一份 |
| ammonium_metavanadate | NH4VO3 | 650 分解 | 2.33 | 淡黄沉淀，煅烧成五氧化二钒 |
| wolframite | FeWO4 | — | 7.4 | 黑钨矿；锡石脉里带一点 |
| sodium_tungstate | Na2WO4 | 969 | 4.18 | 黑钨矿碱溶液里的钨 |
| tungstic_acid | H2WO4 | 370 起失水 | 5.5 | 黄色沉淀，烧成三氧化钨 |
| cementite | Fe3C | — | 7.69 | 钢里的碳以此计 |
| sulfuric_acid | H2SO4 | 283；610 | 1.83 | |
| hydrochloric_acid | HCl | 159；188 | — | 气体；水溶液为盐酸 |
| nitric_acid | HNO3 | 231；356 | 1.51 | |
| hydrofluoric_acid | HF | 190；293 | — | |
| phosphoric_acid | H3PO4 | 315 | 1.88 | |
| hydrogen_peroxide | H2O2 | 273；423 | 1.45 | 漂白 |
| cupric_chloride | CuCl2 | 771 | 3.39 | 迪肯法催化剂 |
| ammonia | NH3 | 195；240 | — | 气 |
| chloroauric_acid | HAuCl4 | — | — | 金溶于王水 |
| chloroplatinic_acid | H2PtCl6 | 333 | 2.43 | 氯铂酸；铂溶于热王水，橙红色 |
| ammonium_chloroplatinate | (NH4)2PtCl6 | 700 分解 | 3.07 | 氯铂酸铵；黄色沉淀，灼烧成海绵铂 |
| cellulose | C6H10O5 | 550 分解 | 0.6 | 木材的计量替身 |
| glucose | C6H12O6 | 419 | 1.54 | 糖水解得来；镀银镜的还原剂 |
| gluconic_acid | C6H12O7 | 404 | 1.23 | 葡萄糖酸；镀完银镜留在废液里 |
| methane | CH4 | 91；112 | — | 气；焦炉煤气里的燃料气，只记热值，不展开有机化学 |
| coal_tar | C10H8 | 353；491 | 1.15 | 煤焦油；以萘计的计量替身 |
| alum | KAl(SO4)2(H2O)12 | 365 | 1.76 | 明矾；溶解度随温度变化极大（018） |
| alunite | KAl3(SO4)2(OH)6 | 800 分解 | 2.75 | 明矾石；火山岩蚀变带 |
| burnt_alum | KAl(SO4)2 | 1150 分解 | 2.75 | 烧明矾；明矾石焙砂里可溶的那一份 |
| scheelite | CaWO4 | 1893 | 6.1 | 白钨矿 |
| garnierite | Ni3Si2O5(OH)4 | 900 分解 | 3.2 | 硅镁镍矿；红土型镍矿 |
| borax | Na2B4O7(H2O)10 | 1016 | 1.73 | 硼砂；盐湖结壳，硼硅玻璃的硼源 |
| calcium_carbide | CaC2 | 2433 | 2.22 | 电石；遇水放乙炔 |
| acetylene | C2H2 | 192；189 | — | 气；只作为电石灯里的气，不展开有机化学 |

## 反应

列：id / 方程式 / 条件 / 发生地。温度单位 K；`cat` 为催化剂；`E` 为实际槽电压；`<`、`≥` 为温度窗口。

### 燃烧与燃料气

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `wood_pyrolysis` | `C6H10O5 -> 6C + 5H2O` | ≥550，缺氧 | 柴堆 |
| `wood_combustion` | `C6H10O5 + 6O2 -> 6CO2 + 5H2O` | ≥550 | 一切烧柴处 |
| `carbon_combustion` | `C + O2 -> CO2` | 700～1200 | 篝火、窑 |
| `co_formation` | `2C + O2 -> 2CO` | ≥1200 | 风口 |
| `boudouard` | `C + CO2 -> 2CO` | ≥1000 | 料柱 |
| `co_combustion` | `2CO + O2 -> 2CO2` | ≥900 | 炉顶、热风炉 |
| `firedamp_combustion` | `CH4 + 2O2 -> CO2 + 2H2O` | 遇明火，瓦斯 5～15% | 井下瓦斯爆炸 |
| `firedamp_afterdamp` | `2CH4 + 3O2 -> 2CO + 4H2O` | 同上，缺氧的那三成 | 爆后气 |
| `water_gas` | `C + H2O -> CO + H2` | ≥1100 | 水煤气炉 |
| `water_gas_shift` | `CO + H2O -> CO2 + H2` | 600～750，cat Fe3O4 | 变换炉 |
| `hydrogen_combustion` | `2H2 + O2 -> 2H2O` | ≥800 | |
| `sulfur_combustion` | `S + O2 -> SO2` | ≥520 | 硫磺炉 |
| `carbide_formation` | `CaO + 3C -> CaC2 + CO` | ≥2300 | 电弧炉 |
| `acetylene_generation` | `CaC2 + 2H2O -> C2H2 + Ca(OH)2` | 常温，遇水 | 电石灯 |
| `acetylene_combustion` | `2C2H2 + 5O2 -> 4CO2 + 2H2O` | ≥600 | 电石灯的火焰 |

### 陶瓷、石灰、玻璃、水泥

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `kaolinite_firing` | `Al2Si2O5(OH)4 -> Al2Si2O7 + 2H2O` | ≥1050（含烧结） | 陶窑 |
| `mullite_formation` | `3Al2Si2O7 -> Al6Si2O13 + 4SiO2` | ≥1250 | 陶窑 |
| `lime_calcination` | `CaCO3 -> CaO + CO2` | ≥1170 | 石灰窑、高炉 |
| `dolomite_calcination` | `CaMg(CO3)2 -> CaO + MgO + 2CO2` | ≥1100 | |
| `lime_slaking` | `CaO + H2O -> Ca(OH)2` | <700 | 消化坑 |
| `lime_carbonation` | `Ca(OH)2 + CO2 -> CaCO3 + H2O` | <600 | 砂浆硬化 |
| `slag_formation` | `CaO + SiO2 -> CaSiO3` | ≥1400 | 高炉 |
| `gypsum_calcination` | `2CaSO4(H2O)2 -> (CaSO4)2H2O + 3H2O` | 400～450 | 石膏锅 |
| `soda_glass` | `Na2CO3 + SiO2 -> Na2SiO3 + CO2` | ≥1100 | 玻璃窑 |
| `potash_glass` | `K2CO3 + SiO2 -> K2SiO3 + CO2` | ≥1100 | 玻璃窑 |
| `clinker` | `3CaO + SiO2 -> Ca3SiO5` | ≥1700 | 水泥窑 |
| `lime_dehydration` | `Ca(OH)2 -> CaO + H2O` | ≥853 | 玻璃窑：熟石灰入窑先脱水 |
| `borax_glass` | `Na2B4O7(H2O)10 + SiO2 -> Na2SiO3 + 2B2O3 + 10H2O` | ≥1100 | 玻璃窑：硼硅玻璃 |
| `pyrolusite_decomposition` | `2MnO2 -> 2MnO + O2` | ≥808 | 玻璃窑：软锰矿脱色；电弧炉：先放氧成 MnO |
| `salt_glazing` | `2NaCl + H2O + SiO2 -> Na2SiO3 + 2HCl` | ≥1500 | 窑膛：盐釉，放出氯化氢 |

### 铜

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `malachite_decomposition` | `Cu2CO3(OH)2 -> 2CuO + CO2 + H2O` | ≥620 | 窑、坩埚 |
| `azurite_decomposition` | `Cu3(CO3)2(OH)2 -> 3CuO + 2CO2 + H2O` | ≥620 | 同上；铜脉、斑岩铜矿氧化带的蓝铜矿（收尾轮实现） |
| `chalcocite_roasting` | `Cu2S + 2O2 -> 2CuO + SO2` | 900～1400 | 焙烧 |
| `chalcopyrite_roasting` | `4CuFeS2 + 13O2 -> 4CuO + 2Fe2O3 + 8SO2` | 900～1400 | 焙烧 |
| `troilite_roasting` | `4FeS + 7O2 -> 2Fe2O3 + 4SO2` | ≥900 | 焙烧 |
| `pyrite_roasting` | `4FeS2 + 11O2 -> 2Fe2O3 + 8SO2` | ≥700 | 焙烧、硫酸厂 |
| `cupric_reduction` | `2CuO + C -> 2Cu + CO2` | ≥1000 | 坩埚 |
| `cuprous_reduction` | `2Cu2O + C -> 4Cu + CO2` | ≥1000 | 坩埚 |
| `cupric_reduction_co` | `CuO + CO -> Cu + CO2` | ≥600 | 竖炉 |
| `hematite_carbothermal` | `2Fe2O3 + 3C -> 4Fe + 3CO2` | ≥1200 | 坩埚（配炭过量时）；电弧炉：矿里带的铁进铁合金 |
| `matte_converting` | `Cu2S + O2 -> 2Cu + SO2` | ≥1500 | 吹炼冰铜 |
| `roast_reaction_copper` | `Cu2S + 2Cu2O -> 6Cu + SO2` | ≥1400 | 同上 |
| `refining_carbon` | `C + O2 -> CO2` | ≥700，开盖 | 坩埚吹炼第一步 |
| `refining_iron` | `4Fe + 3O2 -> 2Fe2O3` | ≥1300，液态铜中 | 坩埚吹炼 |
| `refining_copper` | `4Cu + O2 -> 2Cu2O` | ≥1300 | 吹过头 |
| `copper_cementation` | `Fe + CuSO4 -> FeSO4 + Cu` | 常温，溶液 | 胆水炼铜 |
| `copper_sulfate_from_oxide` | `CuO + H2SO4 -> CuSO4 + H2O` | 常温 | 浸出 |
| `cupric_chloride_from_oxide` | `CuO + 2HCl -> CuCl2 + H2O` | 常温，溶液 | 盐酸浸氧化铜；蒸干得迪肯法的催化剂 |
| `magnesia_precipitation` | `MgCl2 + Ca(OH)2 -> Mg(OH)2 + CaCl2` | 常温，溶液 | 海水苦卤加熟石灰，氢氧化镁沉在槽底 |

### 锡、铅、锌、汞、砷、贵金属

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `tin_reduction` | `SnO2 + 2C -> Sn + 2CO` | ≥1200 | 坩埚 |
| `tin_oxidation` | `Sn + O2 -> SnO2` | ≥1300，开盖 | 坩埚吹炼（锡先于铜烧损） |
| `galena_roasting` | `2PbS + 3O2 -> 2PbO + 2SO2` | 900～1100 | 焙烧 |
| `litharge_reduction` | `2PbO + C -> 2Pb + CO2` | ≥900 | 炉 |
| `roast_reaction_lead` | `PbS + 2PbO -> 3Pb + SO2` | ≥1100 | 炉 |
| `cupellation` | `2Pb + O2 -> 2PbO` | ≥1170，鼓风 | 灰吹炉 |
| `minium_formation` | `6PbO + O2 -> 2Pb3O4` | 700～770 | 颜料窑 |
| `smithsonite_decomposition` | `ZnCO3 -> ZnO + CO2` | ≥570 | 焙烧 |
| `sphalerite_roasting` | `2ZnS + 3O2 -> 2ZnO + 2SO2` | ≥1100 | 焙烧 |
| `zinc_reduction` | `ZnO + C -> Zn + CO` | ≥1220 | 蒸馏罐、渗锌坩埚 |
| `brass_alloying` | `Cu + Zn -> CuZn` | ≥700 | 坩埚、渗锌坩埚（锌溶进铜；渗锌法上限 28% Zn） |
| `cinnabar_roasting` | `HgS + O2 -> Hg + SO2` | ≥850 | 汞炉 |
| `arsenopyrite_roasting` | `2FeAsS + 5O2 -> Fe2O3 + As2O3 + 2SO2` | ≥800 | 焙烧（毒烟） |
| `tennantite_roasting` | `4Cu12As4S13 + 89O2 -> 45CuO + Cu3(AsO4)2 + 7As2O3 + 52SO2` | ≥900 | 焙烧（毒烟）；八分之一的砷留在焙砂里 |
| `arsenate_reduction` | `Cu3(AsO4)2 + 3Cu + 4C -> 2Cu3As + 4CO2` | ≥1000 | 坩埚（砷进入铜液） |
| `arsenide_oxidation` | `4Cu3As + 3O2 -> 12Cu + 2As2O3` | ≥1300，开盖 | 坩埚吹炼除砷 |
| `silver_in_nitric` | `3Ag + 4HNO3 -> 3AgNO3 + NO + 2H2O` | 常温 | 硝酸银；分银 |
| `silver_mirror` | `2AgNO3 + 2NH3 + C6H12O6 + H2O -> 2Ag + C6H12O7 + 2NH4NO3` | 常温，氨水里 | 给玻璃镀银 |
| `gold_in_aqua_regia` | `Au + HNO3 + 4HCl -> HAuCl4 + NO + 2H2O` | 常温 | 分金 |
| `platinum_in_aqua_regia` | `3Pt + 4HNO3 + 18HCl -> 3H2PtCl6 + 4NO + 8H2O` | 330～373，溶液 | 热王水溶铂（回收旧催化剂） |
| `chloroplatinate_precipitation` | `H2PtCl6 + 2NH4Cl -> (NH4)2PtCl6 + 2HCl` | 溶液 | 加氯化铵沉铂 |
| `chloroplatinate_ignition` | `3(NH4)2PtCl6 -> 3Pt + 2NH4Cl + 16HCl + 2N2` | ≥700 | 陶窑；灼烧成海绵铂 |

### 铁与钢

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `goethite_dehydration` | `2FeO(OH) -> Fe2O3 + H2O` | ≥600 | 焙烧 |
| `magnesia_calcination` | `Mg(OH)2 -> MgO + H2O` | ≥620 | 陶窑：氢氧化镁烧成镁砂，做镁砖 |
| `siderite_decomposition` | `FeCO3 -> FeO + CO2` | ≥800 | 焙烧 |
| `wustite_roasting` | `4FeO + O2 -> 2Fe2O3` | ≥800 | 焙烧（菱铁矿焙砂接着氧化） |
| `magnetite_roasting` | `4Fe3O4 + O2 -> 6Fe2O3` | ≥850 | 焙烧（整块磁铁矿） |
| `phosphorus_roasting` | `P4 + 5O2 -> 2P2O5` | ≥600 | 焙烧（矿里的磷留在焙砂里） |
| `hematite_to_magnetite` | `3Fe2O3 + CO -> 2Fe3O4 + CO2` | ≥700 | 炉身上部；关死风门的陶窑 |
| `magnetite_to_wustite` | `Fe3O4 + CO -> 3FeO + CO2` | ≥850 | 炉身中部 |
| `wustite_reduction` | `FeO + CO -> Fe + CO2` | ≥1000 | 炉身下部 |
| `direct_reduction` | `FeO + C -> Fe + CO` | ≥1500 | 高炉炉腹；搅炼脱碳 |
| `silica_reduction` | `SiO2 + 2C -> Si + 2CO` | ≥1750 | 高炉炉缸；炉温越高进铁的硅越多；电弧炉：炭多时得硅铁 |
| `manganous_reduction` | `MnO + C -> Mn + CO` | ≥1500 | 高炉炉缸；电弧炉（锰铁） |
| `slag_desulfurization` | `FeS + CaO + C -> Fe + CaS + CO` | ≥1600 | 高炉；碱性渣脱硫 |
| `fayalite_formation` | `2FeO + SiO2 -> Fe2SiO4` | ≥1450 | 块炼渣 |
| `fayalite_fluxing` | `Fe2SiO4 + CaO -> CaSiO3 + 2FeO` | ≥1500 | 加石灰回收铁 |
| `slag_decarburization` | `Fe3C + FeO -> 4Fe + CO` | ≥1400 | 块炼炉炉缸：含 FeO 的渣烧掉铁里的碳 |
| `phosphorus_reduction` | `2P2O5 + 10C -> P4 + 10CO` | ≥1400 | 块炼炉、高炉炉缸：磷进铁 |
| `carburization` | `3Fe + C -> Fe3C` | ≥1200，缺氧 | 渗碳盒、高炉 |
| `silicon_blow` | `Si + O2 -> SiO2` | ≥1500 | 转炉硅期 |
| `manganese_blow` | `2Mn + O2 -> 2MnO` | ≥1500 | 转炉 |
| `vanadium_reduction` | `FeV2O4 + 4C -> Fe + 2V + 4CO` | ≥1500 | 高炉炉缸；钒进铁水 |
| `vanadium_blow` | `Fe + 2V + 2O2 -> FeV2O4` | ≥1500 | 转炉硅锰期；钒渣 |
| `phosphorus_blow` | `P4 + 5O2 -> 2P2O5` | ≥1500 | 碱性转炉后吹 |
| `phosphate_slag` | `P2O5 + 3CaO -> Ca3(PO4)2` | ≥1500 | 碱性转炉 |
| `iron_blow` | `2Fe + O2 -> 2FeO` | ≥1500 | 转炉硅锰期、过吹；搅炼 |
| `manganese_deoxidation` | `FeO + Mn -> Fe + MnO` | ≥1500 | 镜铁回碳脱氧 |
| `manganese_reduction` | `MnO2 + 2C -> Mn + 2CO` | ≥1500 | 块炼炉的木炭床：料里配软锰矿，铁带锰、多渗碳 |
| `chromite_reduction` | `FeCr2O4 + 4C -> Fe + 2Cr + 4CO` | ≥1900 | 电弧炉 |
| `magnetite_carbon_reduction` | `Fe3O4 + 4C -> 3Fe + 4CO` | ≥1500 | 电弧炉 |
| `nickel_reduction` | `NiO + C -> Ni + CO` | ≥1300 | 坩埚炉；电弧炉（镍铁） |
| `garnierite_roasting` | `Ni3Si2O5(OH)4 -> 3NiO + 2SiO2 + 2H2O` | ≥900 | 陶窑；红土镍矿脱水 |
| `pentlandite_roasting` | `4Fe9Ni9S16 + 109O2 -> 36NiO + 18Fe2O3 + 64SO2` | ≥900 | 陶窑、多膛炉 |
| `scheelite_digestion` | `CaWO4 + 2HCl -> WO3 + CaCl2 + H2O` | 溶液 | 盐酸分解白钨矿（钨酸按 WO3 计） |
| `wolframite_digestion` | `FeWO4 + 2NaOH -> Na2WO4 + FeO + H2O` | 350～373，溶液 | 溶解槽：热烧碱液溶黑钨矿，锡石不溶；铁按 FeO 计 |
| `tungstic_precipitation` | `Na2WO4 + 2HCl -> H2WO4 + 2NaCl` | 溶液 | 加盐酸沉出黄色钨酸 |
| `tungstic_calcination` | `H2WO4 -> WO3 + H2O` | ≥600 | 陶窑 |
| `tungsten_reduction` | `WO3 + 3H2 -> W + 3H2O` | ≥1100 | 管式炉 |
| `molybdenite_roasting` | `2MoS2 + 7O2 -> 2MoO3 + 4SO2` | 800～1400 | 陶窑、多膛炉 |
| `molybdenum_reduction` | `MoO3 + 3H2 -> Mo + 3H2O` | ≥1100 | 管式炉 |
| `ammonium_molybdate_formation` | `MoO3 + 2NH3 + H2O -> (NH4)2MoO4` | 溶液 | 三氧化钼溶进氨水 |
| `selenide_roasting` | `Cu2Se + 2O2 -> 2CuO + SeO2` | ≥700 | 电阻炉处理阳极泥；SeO2 收进相邻的水 |
| `selenium_precipitation` | `SeO2 + 2SO2 + 2H2O -> Se + 2H2SO4` | 溶液 | 二氧化硫水沉出红硒 |
| `thermite_iron` | `Fe2O3 + 2Al -> 2Fe + Al2O3` | 引燃 | 铝热焊 |
| `thermite_chromium` | `Cr2O3 + 2Al -> 2Cr + Al2O3` | 引燃 | 无碳铬 |
| `thermite_manganese` | `3MnO2 + 4Al -> 3Mn + 2Al2O3` | 引燃 | 无碳锰 |
| `thermite_chromite` | `3FeCr2O4 + 8Al -> 3Fe + 6Cr + 4Al2O3` | 引燃 | 铬铁矿直接出无碳铬铁 |
| `thermite_vanadium` | `3V2O5 + 10Al -> 6V + 5Al2O3` | 引燃 | 无碳钒；加进钢包，1% 就硬 0.4 |
| `wolframite_reduction` | `FeWO4 + 4H2 -> Fe + W + 4H2O` | ≥1100 | 管式炉；黑钨矿直接出钨铁粉 |

### 酸

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `pyrite_weathering` | `2FeS2 + 7O2 + 2H2O -> 2FeSO4 + 2H2SO4` | 常温，露天，慢 | 矿堆；酸性矿水 |
| `sulfide_waste_weathering` | `CaS + CO2 + H2O -> CaCO3 + H2S` | 常温，露天，慢 | 废渣堆；放 H₂S |
| `mercury_fixation` | `Hg + S -> HgS` | 常温 | 中和池投硫磺，收水里的汞 |
| `chalcopyrite_weathering` | `CuFeS2 + 4O2 -> CuSO4 + FeSO4` | 常温，露天，慢 | 矿堆；蓝色矿坑水（胆水） |
| `pyrite_decomposition` | `FeS2 -> FeS + S` | ≥820，隔绝空气 | 蒸馏罐（硫升华） |
| `vitriol_distillation` | `2FeSO4 -> Fe2O3 + SO2 + SO3` | ≥950 | 绿矾干馏 |
| `chamber_oxidation` | `SO2 + NO2 + H2O -> H2SO4 + NO` | <400 | 铅室 |
| `nitric_oxide_oxidation` | `2NO + O2 -> 2NO2` | <420 | 铅室、硝酸塔 |
| `contact_oxidation` | `2SO2 + O2 -> 2SO3` | 700～900，cat Pt 或 V2O5 | 转化器 |
| `vanadium_roasting` | `4FeV2O4 + 4Na2CO3 + 5O2 -> 8NaVO3 + 2Fe2O3 + 4CO2` | ≥1000 | 陶窑；钒渣钠化焙烧 |
| `chromite_roasting` | `4FeCr2O4 + 8Na2CO3 + 7O2 -> 8Na2CrO4 + 2Fe2O3 + 8CO2` | ≥1300 | 陶窑；铬料碱焙 |
| `chromate_reduction` | `2Na2CrO4 + 3SO2 + H2SO4 -> 2Cr(OH)SO4 + 2Na2SO4` | 溶液 | 铬酸钠还原成鞣皮的铬盐 |
| `vanadate_precipitation` | `NaVO3 + NH4Cl -> NH4VO3 + NaCl` | 溶液 | 浸出液沉钒 |
| `vanadate_precipitation_sulfate` | `2NaVO3 + (NH4)2SO4 -> 2NH4VO3 + Na2SO4` | 溶液 | 用硫酸铵沉钒 |
| `metavanadate_calcination` | `2NH4VO3 -> V2O5 + 2NH3 + H2O` | ≥650 | 陶窑 |
| `sulfur_trioxide_hydration` | `SO3 + H2O -> H2SO4` | <500 | 吸收塔 |
| `salt_cake_first` | `NaCl + H2SO4 -> NaHSO4 + HCl` | 380～800 | 盐饼锅（熬干的浓酸浇盐；稀盐水煮不出来） |
| `salt_cake_second` | `NaCl + NaHSO4 -> Na2SO4 + HCl` | ≥800 | 盐饼炉 |
| `nitric_from_nitre` | `KNO3 + H2SO4 -> KHSO4 + HNO3` | ≥400 | 硝酸甑 |
| `ammonia_oxidation` | `4NH3 + 5O2 -> 4NO + 6H2O` | 1000～1200，cat Pt | 氧化炉 |
| `nitric_absorption` | `3NO2 + H2O -> 2HNO3 + NO` | <330 | 吸收塔 |
| `hydrogen_chloride_synthesis` | `H2 + Cl2 -> 2HCl` | ≥500 | 合成炉 |
| `hydrofluoric_from_fluorite` | `CaF2 + H2SO4 -> CaSO4 + 2HF` | ≥450 | 铅甑 |
| `copper_in_hot_acid` | `Cu + 2H2SO4 -> CuSO4 + SO2 + 2H2O` | ≥450，浓酸 | |
| `zinc_in_acid` | `Zn + H2SO4 -> ZnSO4 + H2` | 常温 | 制氢、电池 |
| `iron_in_acid` | `Fe + H2SO4 -> FeSO4 + H2` | 常温，稀酸 | 酸洗 |
| `zinc_oxide_leaching` | `ZnO + H2SO4 -> ZnSO4 + H2O` | 常温 | 电积锌前 |

### 碱、氯、氮、磷

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `nitre_conversion` | `Ca(NO3)2 + K2CO3 -> CaCO3 + 2KNO3` | 溶液 | 硝田淋液 |
| `black_powder` | `2KNO3 + 3C + S -> K2S + N2 + 3CO2` | 引燃 | 爆破 |
| `leblanc_reduction` | `Na2SO4 + 2C -> Na2S + 2CO2` | ≥1150 | 黑灰炉 |
| `leblanc_exchange` | `Na2S + CaCO3 -> Na2CO3 + CaS` | ≥1150 | 黑灰炉 |
| `solvay_carbonation` | `NaCl + NH3 + CO2 + H2O -> NaHCO3 + NH4Cl` | <310，溶液 | 碳化塔 |
| `bicarbonate_calcination` | `2NaHCO3 -> Na2CO3 + H2O + CO2` | ≥420 | 煅烧炉 |
| `ammonia_recovery` | `2NH4Cl + Ca(OH)2 -> CaCl2 + 2NH3 + 2H2O` | ≥350 | 蒸氨塔 |
| `causticizing_soda` | `Na2CO3 + Ca(OH)2 -> 2NaOH + CaCO3` | 溶液 | 苛化锅 |
| `causticizing_potash` | `K2CO3 + Ca(OH)2 -> 2KOH + CaCO3` | 溶液 | 苛化锅 |
| `weldon_chlorine` | `MnO2 + 4HCl -> MnCl2 + Cl2 + 2H2O` | ≥330 | 氯气发生器 |
| `deacon_chlorine` | `4HCl + O2 -> 2Cl2 + 2H2O` | 650～750，cat CuCl2；可逆，按平衡转化（700 K 约 71%） | 迪肯炉 |
| `bleaching_powder` | `2Ca(OH)2 + 2Cl2 -> Ca(ClO)2 + CaCl2 + 2H2O` | <320 | 漂白粉室 |
| `ammonium_chloride_formation` | `NH3 + HCl -> NH4Cl` | <500 | 白烟（检漏） |
| `ammonium_sulfate_formation` | `2NH3 + H2SO4 -> (NH4)2SO4` | 溶液 | 饱和器 |
| `ammonium_nitrate_formation` | `NH3 + HNO3 -> NH4NO3` | 溶液 | 饱和器、洗涤塔 |
| `haber` | `N2 + 3H2 -> 2NH3` | 650～800，≥150 atm，cat Fe | 合成塔 |
| `superphosphate` | `Ca3(PO4)2 + 2H2SO4 -> Ca(H2PO4)2 + 2CaSO4` | 常温 | 混合槽 |
| `phosphoric_acid_wet` | `Ca3(PO4)2 + 3H2SO4 -> 3CaSO4 + 2H3PO4` | 350 | 反应槽 |
| `phosphorus_furnace` | `2Ca3(PO4)2 + 6SiO2 + 10C -> 6CaSiO3 + P4 + 10CO` | ≥1700 | 电弧炉 |
| `barium_peroxide_acid` | `BaO2 + H2SO4 -> BaSO4 + H2O2` | <310 | 过氧化氢（溶液，凉的容器） |
| `barite_reduction` | `BaSO4 + 4C -> BaS + 4CO` | ≥1300 | 电弧炉配炭还原重晶石 |
| `barium_carbonate_metathesis` | `BaS + Na2CO3 -> BaCO3 + Na2S` | 溶液 | 容器：硫化钡液加纯碱沉碳酸钡 |
| `witherite_calcination` | `BaCO3 -> BaO + CO2` | ≥1450 | 窑膛（焦炭鼓风） |
| `brin_process` | `2BaO + O2 -> 2BaO2` | 500～900 | 管式炉通氧（Brin 法） |
| `carborundum` | `SiO2 + 3C -> SiC + 2CO` | ≥2500 | 电阻炉（阿奇逊炉） |
| `sodium_in_water` | `2Na + 2H2O -> 2NaOH + H2` | 常温，遇水即炸 | 危险物：落水的钠、投进盛水容器的钠 |

### 铝

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `bayer_digestion` | `Al(OH)3 + NaOH -> NaAlO2 + 2H2O` | ≥420，加压，溶液 | 溶出器 |
| `bayer_precipitation` | `NaAlO2 + 2H2O -> Al(OH)3 + NaOH` | <340，加晶种 | 分解槽 |
| `alumina_calcination` | `2Al(OH)3 -> Al2O3 + 3H2O` | ≥1300 | 回转窑 |
| `cryolite_synthesis` | `Al(OH)3 + 6HF + 3NaOH -> Na3AlF6 + 6H2O` | 溶液 | 铅槽 |
| `alunite_roasting` | `2KAl3(SO4)2(OH)6 -> 2KAl(SO4)2 + 2Al2O3 + 6H2O` | ≥800 | 陶窑；明矾石焙烧 |
| `alum_hydration` | `KAl(SO4)2 + 12H2O -> KAl(SO4)2(H2O)12` | 溶液 | 焙砂水浸，冷却结晶得明矾 |

### 电化学

`n` 为每个方程式转移的电子 mol 数，耗电 = n × 96.5 kJ × E。

| id | 方程式 | n | E（实际） | 发生地 |
|---|---|---|---|---|
| `water_electrolysis` | `2H2O -> 2H2 + O2` | 4 | 2.0 V | 碱液槽 |
| `chlor_alkali` | `2NaCl + 2H2O -> 2NaOH + Cl2 + H2` | 2 | 3.5 V | 隔膜槽 |
| `hall_heroult` | `2Al2O3 + 3C -> 4Al + 3CO2` | 12 | 4.2 V | 铝电解槽，1230 K |
| `downs_sodium` | `2NaCl -> 2Na + Cl2` | 2 | 7.0 V | 熔盐槽，870 K |
| `magnesium_electrolysis` | `MgCl2 -> Mg + Cl2` | 2 | 6.0 V | 熔盐槽，1000 K |
| `zinc_electrowinning` | `2ZnSO4 + 2H2O -> 2Zn + O2 + 2H2SO4` | 4 | 3.5 V | 电积槽 |
| `daniell_cell` | `Zn + CuSO4 -> ZnSO4 + Cu` | 2 | 放电 1.1 V | 丹尼尔电池 |
| `lead_acid_discharge` | `Pb + PbO2 + 2H2SO4 -> 2PbSO4 + 2H2O` | 2 | 放电 2.05 V | 蓄电池 |
| `lead_acid_charge` | `2PbSO4 + 2H2O -> Pb + PbO2 + 2H2SO4` | 2 | 充电 2.4 V | 蓄电池 |
| `copper_plating` | `2CuSO4 + 2H2O -> 2Cu + O2 + 2H2SO4` | 4 | 2.0 V | 电镀槽（惰性阳极） |
| `nickel_plating` | `2NiSO4 + 2H2O -> 2Ni + O2 + 2H2SO4` | 4 | 2.0 V | 电镀槽 |
| `silver_plating` | `4AgNO3 + 2H2O -> 4Ag + O2 + 4HNO3` | 4 | 2.0 V | 电镀槽 |
| `gold_plating` | `2HAuCl4 -> 2Au + 3Cl2 + 2HCl` | 6 | 2.0 V | 电镀槽 |

电解精炼铜没有净反应：粗铜阳极溶解、纯铜在阴极析出，耗电按 n = 2、E = 0.3 V 计。比铜活泼的杂质（Fe、Zn、Ni）留在溶液，比铜惰性的（Ag、Au、Pt）落入阳极泥。

### 水溶液

容器里两种溶液汇流、或溶液遇到投入的固体时发生（018「溶液」）。条件一律是液态水的温度范围 273～373 K。顺序即优先级：先中和，再酸与碳酸盐，然后是上面各表里条件为"溶液""常温"的行（`sulfur_trioxide_hydration`、`lime_slaking`、`copper_sulfate_from_oxide`、`copper_cementation`、`iron_in_acid`、`nitre_conversion`、`causticizing_soda`、`causticizing_potash`）。强酸强碱中和每 mol H⁺ 放热 57 kJ。

| id | 方程式 | 条件 | 发生地 |
|---|---|---|---|
| `neutralisation_soda_sulfuric` | `2NaOH + H2SO4 -> Na2SO4 + 2H2O` | 溶液 | 中和池 |
| `neutralisation_soda_hydrochloric` | `NaOH + HCl -> NaCl + H2O` | 溶液 | 中和池、碱液洗涤塔 |
| `neutralisation_potash_nitric` | `KOH + HNO3 -> KNO3 + H2O` | 溶液 | |
| `neutralisation_lime_sulfuric` | `Ca(OH)2 + H2SO4 -> CaSO4 + 2H2O` | 溶液 | 石灰中和池；析出石膏 |
| `neutralisation_lime_hydrochloric` | `Ca(OH)2 + 2HCl -> CaCl2 + 2H2O` | 溶液 | 石灰中和池 |
| `neutralisation_lime_nitric` | `Ca(OH)2 + 2HNO3 -> Ca(NO3)2 + 2H2O` | 溶液 | |
| `soda_ash_sulfuric` | `Na2CO3 + H2SO4 -> Na2SO4 + H2O + CO2` | 溶液 | |
| `soda_ash_hydrochloric` | `Na2CO3 + 2HCl -> 2NaCl + H2O + CO2` | 溶液 | |
| `limestone_sulfuric` | `CaCO3 + H2SO4 -> CaSO4 + H2O + CO2` | 溶液 | 酸水过石灰石 |
| `limestone_hydrochloric` | `CaCO3 + 2HCl -> CaCl2 + H2O + CO2` | 溶液 | |
| `caustic_carbonation` | `2NaOH + CO2 -> Na2CO3 + H2O` | 溶液 | 碱液洗涤塔脱 CO₂；废液加石灰苛化再生 |

## 混合物与非计量物料

这些不是纯物质，以成分表记：

| 物料 | 成分（每单位） | 说明 |
|---|---|---|
| 空气 | O₂ 0.21、N₂ 0.79 | 鼓风按 mol 空气计，早期设备忽略 N₂ |
| 烟煤（每块） | C 8、挥发分折 H₂ 3、S 0.05～0.4、灰分 SiO₂ 0.5 | 硫随煤田 |
| 草木灰（每份） | K₂CO₃ 0.3、CaCO₃ 1.2、SiO₂ 0.5 | 每烧 8 份木柴得 1 份 |
| 骨灰（每份） | Ca₃(PO₄)₂ 1、CaCO₃ 0.3 | 骨头入窑 900 K |
| 碱灰（每份） | Na₂CO₃ 0.33、CaCO₃ 1.2、SiO₂ 0.5 | 盐角草入窑 800 K；三份淋洗出一份纯碱 |
| 木焦油（每罐） | 不计成分 | 封严的柴堆脚下的陶罐接的；只作物料（ADR-004） |
| 汞齐（每份） | Hg 10、矿里九成的金银 | 进蒸馏罐蒸掉汞 |
| 硝土（每块） | Ca(NO₃)₂ 0.5、其余为土 | 硝田产物 |
| 海水（每桶） | NaCl 0.6、MgCl₂ 0.05、CaSO₄ 0.01 | 先析石膏，后析盐，苦卤含镁 |
| 发生炉煤气 | CO 0.3、N₂ 0.6、CO₂ 0.1 | |
| 焦炉煤气 | H₂ 0.5、CH₄ 记作燃料气 0.3、CO 0.1 | 甲烷不展开，只记热值 |
| 焦炭（每块） | C 10、灰分 SiO₂ 0.71、FeS 0.17 | 0.7 块焦炭带着 1 块烟煤的灰分和六成的硫；3.9 MJ |
| 褐煤（每块） | C 5、挥发分折 H₂ 2.5、H₂O 3、黄铁矿 0.05、灰分 SiO₂ 0.8 | 水分 31%；2.1 MJ；不结焦 |
| 无烟煤（每块） | C 11、挥发分折 H₂ 0.6、黄铁矿 0.03、灰分 SiO₂ 0.5 | 3.8 MJ；炉膛 700 K 以上才着；不结焦 |
| 洗煤（每块） | C 7.52、H₂ 2.82、黄铁矿 0.04、灰分 SiO₂ 0.25 | 烟煤过跳汰机：硫 −60%、灰 −50%、煤损 6%；3.1 MJ |
| 矸石（每份） | C 0.48、H₂ 0.18、黄铁矿 0.06、SiO₂ 0.25 | 洗一块烟煤沉下来的；洗煤 + 矸石 = 原煤 |
| 洗煤焦（每块） | C 10、灰分 SiO₂ 0.36、FeS 0.069 | 洗煤炼的焦，物品带成分 |
| 副产焦炉的副产（每块烟煤） | 煤气 3（H₂ 1.5、CH₄ 0.9、CO 0.3、N₂ 0.3）、煤焦油 0.18（20 mB）、NH₃ 0.2 | 煤的挥发分是折算值，副产的碳氢不与煤逐原子对账 |
| 镜铁（每件） | Fe 10、Mn 1.9（15%）、C 2.9（5%） | 含锰 8% 以上的生铁 |
| 标准生铁（每锭） | Fe 10、C 4%、Si 1%、P 0.1% | 没有成分记录的生铁锭按它算 |
| 普通玻璃 | Na₂SiO₃ 1、CaSiO₃ 1、SiO₂ 4 | |

## 危险物

| 物质 | 危害 | 游戏表现 | 防护 |
|---|---|---|---|
| CO | 无色无味，与血红蛋白结合 | 封闭空间内浓度累积：先视野发暗，再持续伤害；没有气味提示 | 通风、金丝雀（鸟笼方块，鸟先倒下） |
| SO₂ | 刺激 | 咳嗽音效、轻微伤害；植物枯黄 | 烟囱、吸收塔 |
| HCl、Cl₂ | 腐蚀、窒息 | 伤害；Cl₂ 往低处流；铁器加速生锈 | 吸收塔、密闭 |
| NO₂ | 迟发性肺损伤 | 棕烟；≥ 0.002 mol/格记剂量，六个游戏小时后发作 | 回收塔、口罩减半 |
| As₂O₃ | 剧毒 | 焙烧含砷矿时 4 格内累积砷负荷 | 长烟道沉降室（顺带回收白砒） |
| 铅、汞蒸气 | 慢性中毒 | 累积负荷，降速、手抖 | 烟囱、冷凝器 |
| HF | 深部灼伤 | 延迟伤害，不可用玻璃盛装 | 铅器、蜡 |
| 生石灰 | 遇水放热 | 淋雨烫伤 | 密封储存 |
| 浓硫酸 | 脱水、放热 | 向酸里加水会喷溅；溅到伤害并损衣物耐久 | 应把酸倒入水 |
| 钠 | 遇水爆炸 | 落水、淋雨、投进盛水的容器即炸，威力 1 + √mol；放出氢；带在身上弄湿了先冒泡再着 | 蜡封；浸在油罐里 |
| 氢 + 空气 | 爆鸣 | 密闭空间里 4%～75% 遇明火（`trtr:open_flames`，手里举着的也算）爆炸 | 分开收集、排空；安全灯先探 |
| 瓦斯 | 爆炸 | 煤矿内明火引爆 | 通风、安全灯（铜网灯罩） |
| 白磷 | 自燃 | 暴露空气即燃 | 水下保存 |
| 黑火药 | 爆炸 | 明火、火星引爆；湿法研磨才安全 | 木质工具、远离锻炉 |

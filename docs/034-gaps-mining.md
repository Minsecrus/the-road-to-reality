# 采矿线的设计与实现差距（015 / 019 / 022 / 018 动力与炉窑）

逐节对照规格与代码得到的清单。状态：**有** = 代码里有并有测试；**部分** = 有但与规格有出入；**缺** = 没有；**补** = 本轮补上（见文末"本轮实现"）；**不做** = 规格自己划在边界外或本轮放弃，写明原因。
证据列写文件或测试名（`*GameTests` 在 `src/gameTest/java/com/trtr/`，`*Test` 在 `src/test/java/com/trtr/`）。

## 015 地质与矿床

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 原则 5：关闭原版煤铁铜金，保留红石等四种 | 有 | `remove_vanilla_ores.json`、`ChunkGeology`；`WorldgenCheck` |
| 岩石表 12 种新方块与硬度 | 有 | `RockType`、`GeologyGameTests.rocksAreRegisteredWithTableHardnessAndDropThemselves` |
| 岩性省 300～600 格、垂向分层 | 有 | `Lithology`、`LithologyTest`、`WorldgenCheck` |
| 蛇纹岩（砂铂、铬铁矿的围岩） | 不做 | 辉长岩代替；再加一种岩石要重排岩性省份额 |
| 铜：脉状（四带）、砂岩、斑岩 | 有 | `copper_vein.json` 等；`copperVeinGeneratesZonedWithGradesFloatAndGradedDrops` |
| 铜：氧化带蓝铜矿 | 不做 | 与孔雀石同为碱式碳酸铜，玩法上无区别 |
| 铜：砷黝铜矿段落 | 有 | `copper_vein.json` oxide 带；031 第二轮 |
| 铜：矿坑积水蓝绿色 | 补 | 水色迹象，见 `GeologySigns` |
| 锡：云英岩脉 + 黑钨矿伴生 | 有 | `greisen_tin.json`、`OreType.CASSITERITE_QUARTZ` |
| 锡：砂锡（淘洗产出） | 有 | `Prospecting.panSample` → `CrossModuleLinks.panPlacer` |
| 铁：沼铁、铁帽、沉积赤铁矿、条带状、矽卡岩、菱铁矿 | 有 | 六份 deposit json；`depositDataMatchesTheDesignTables` |
| 铁：沼铁可再生 | 不做 | 要给方块加随机刻生长；出生点保底已解决早期供应 |
| 铁：磁铁矿 20 格内偏转罗盘 | 有 | `Prospecting.nearestMagnetite`；`heavySandPointsUpstreamAndMagnetiteDeflectsTheCompass` |
| 铅锌银：MVT、热液脉、银脉 | 有 | 三份 deposit json |
| 铅锌银：热液脉含银 0.2～0.5% | 补 | `hydrothermal_lead_vein` 加银矿石权重 |
| 金：石英脉金、砂金 0.5% / 5% | 部分 | 脉金有；砂金按上游丰度出，不是固定 0.5%/5%（015 出入已记） |
| 砂铂（超基性岩下游） | 有 | `CrossModuleLinks.panPlacer`：铬铁矿重砂里偶尔带一粒自然铂（015 状态过时） |
| 燃料：泥炭、褐煤、烟煤、无烟煤；底板耐火黏土、顶板菱铁矿 | 有 | 四份 deposit json；`coalSeamSitsOnFireclayAndSpawnOutcropReachesTheSurface` |
| 化工：石灰岩、白云岩、岩盐、钾盐、石膏、自然硫、黄铁矿、萤石、磷块岩、重晶石、朱砂、铝土矿、高岭土、石墨、软锰矿、铬铁矿 | 有 | `OreType`、deposit json、`GeoMaterials` |
| 化工：盐泉（岩盐的地表迹象） | 补 | 方块 `salt_spring`，岩盐层/盐丘上方 |
| 化工：盐湖按湖而异（天然碱、硼砂、芒硝） | 补 | 三种结壳方块 + 三类盐湖 |
| 化工：硝土（溶洞地面、干旱区崖壁下） | 补 | 方块 `nitre_earth` + 矿床 `nitre_cave_earth`、`nitre_cliff_earth` |
| 化工：明矾石（火山岩蚀变带） | 补 | `alunite_ore` + 矿床 `alunite_zone` |
| 化工：石英砂（白沙出无色玻璃，黄沙出绿玻璃） | 补 | `quartz_sand` + 矿床 `quartz_sand_beach`；黄沙含铁已有（`LimeModule` 沙子 Fe） |
| 化工：黑钨矿、白钨矿（矽卡岩） | 补 | `scheelite_ore` + 矿床 `skarn_scheelite`；黑钨矿仍伴生于锡脉 |
| 化工：镍矿（红土型、硫化型） | 补 | `garnierite_ore`、`pentlandite_ore` + 两类矿床 |
| 化工：冰晶石（伟晶岩，极罕见） | 补 | `cryolite_ore` + 矿床 `cryolite_pegmatite` |
| 分布与距离表、出生点保底 | 有 | `SpawnCorrection`；`WorldgenCheck` 距离表 |
| 找矿：看地表（转石、铁帽、指示植物 6 种） | 有 | `GeologyModule.FLOATS / PLANTS` |
| 找矿：盐泉、水色 | 补 | 同上两行 |
| 找矿：淘河砂（黑、黄、红） | 有 | `Prospecting.heavyMinerals` |
| 找矿：敲样看断口 | 有 | `hammerAssaysWhenSneakingAndCrushesGenericChunks` |
| 找矿：吹管（Pb 黄、Zn 热黄冷白、As 蒜臭、Sb 白烟） | 补 | 原来只列金属名；补升华圈与气味 |
| 找矿：焰色（Na K Cu Ca Ba Li B；K 要隔蓝玻璃） | 部分→补 | 七种颜色已有（`Describing.flameColour`）；补"钠盖住钾，要蓝玻璃" |
| 找矿：磁针 | 有 | 见上 |
| 找矿：试金石 ±5% | 有 | `InstrumentItem.touchstone`、`DescribingTest` |
| 找矿：钻探（冲击钻取岩芯） | 补 | 方块 `percussion_drill`：一列方块的记录 |
| 找矿：化验 | 有 | `assayBenchConsumesReagentAndMarksTheStack` |
| 矿石数据表示：通用矿块 + 成分；品位三档；表中 mol | 有 | `OreTypeTest`、`oreBlocksDropChunksCarryingTheGradeComposition` |
| 环境后果：酸性矿水、SO₂ 熏害 | 有 | `EnvironmentGameTests` |
| 环境后果：砂矿开采搅浑河水 | 补 | 筛、淘金盘在水边淘洗记废水 |
| 生成实现：矿床索引的区块附加数据 | 不做 | 由种子重算，结果相同 |

## 019 一、破岩

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 损伤池、三阶段、采掘加速 | 有 | `RockDamage`、`RockBreakGameTests` |
| 石锤 0.5、木楔 6、火烧淬冷、自然冷却 1/3、蒸汽烫伤 | 有 | 同上 |
| 火烧法对石灰岩：煅烧成生石灰，遇水爆沸 | 补 | `RockBreak` 石灰岩分支 |
| 铁楔、羽楔 12（先凿一排孔，可控开裂 → 石材） | 补 | 物品 `plug_and_feathers` |
| 钢钎 4/击、20 击成炮眼 | 部分→补 | 规则有；标签 `trtr:rock_drills` 是空的 → 物品 `drill_steel` |
| 黑火药爆破、哑炮 | 有 | `blastStrengthFallsOffWithDistanceAndSurfaceChargesAreWeak` |
| 风钻 20/秒，需压缩空气 | 补 | `air_receiver`（压缩空气罐）+ `pneumatic_drill` |
| 石材：石坯 → 方石等；铜凿只凿软岩，花岗岩要钢凿 | 部分 | 凿石配方有，`trtr:chisels` 已有铁凿；没有按岩石分凿子（石坯不记岩种） |

## 019 二、井巷

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 顶板跨度表、塌落概率、预兆、规则开关 | 有 | `RoofStability`、`RockBreakGameTests` |
| 新岩石进顶板分级标签 | 补 | 地质的石英岩、页岩等没进 `roof/*`（都按石头一档） |
| 木支柱、木棚子、石砌拱、矿柱、充填 | 有 | `timberPropTimberSetAndMasonryArchHoldTheRoof` |
| 铁、钢支架（跨 5） | 补 | 方块 `steel_support` |
| 木支护腐朽 5%/20 日，涂焦油不腐 | 补 | 木支柱、木棚梁加 `tarred` 状态与随机刻 |
| 碎石堆滑塌成堆角（007） | 补 | `RubbleBlock` 向低处摊开 |
| 通风：记账、开口、自然风流、通风炉、风机、风墙 | 有 | `MineWorksGameTests` |
| O₂ < 17% 火把变暗 | 补 | 方块 `dim_torch`（亮度 7） |
| O₂ < 12% 熄灭；CO、CO₂、瓦斯、安全灯、笼中鸟 | 有 | `MineWorksGameTests` |
| 排水：提桶、平硐、辘轳、链泵 | 有 | `workingsBelowTheWaterTableFloodAndAnAditDrainsThem`、`chainPumpLiftsWaterAgainstItsHead` |
| 排水：阿基米德螺旋（每级 8 格） | 补 | 方块 `screw_pump` |
| 排水：活塞泵组（多级接力） | 补 | 方块 `piston_pump` |
| 含水层判定 | 补 | `MineWater.aquifer`：按岩石的透水性折算渗水量 |
| 提升：辘轳 10 → 畜力 → 水力 → 蒸汽 | 有 | `WinchBlockEntity`（深度按功率） |
| 斜井：矿车 + 绞车 | 补 | 方块 `incline_winder` |
| 巷道：木轨人推 | 有 | `WoodenRailBlock` |
| 巷道：马拉、机车 | 补 | 马拉：拴绳牵矿车；机车：`mine_locomotive`（烧煤的矿车） |
| 露天台阶、牛车坡道 | 不做 | 是玩法而非机制；牛车属 021 |
| 照明：火把、油灯、蜡烛、安全灯 | 有 | `MineLighting`、life 模块 |
| 照明：电石灯 | 补 | 规格写"有机边界，不做"，任务书要求做：`carbide_lamp`，乙炔只作为灯里的气 |
| 照明：弧光灯、白炽灯 | 有 | `electric.LampBlock`（019 状态过时） |

## 019 三、选矿

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 手选 30% / 2% | 有 | `handPickStampAndSluiceReproduceTheDocumentedRecovery` |
| 废石堆是真实的方块 | 补 | 分拣台吐 `waste_rock_pile`（分层，算固体废物） |
| 破碎六种设备、三档粒度、解离、细粒 8% | 有 | `DressingRulesTest`、`crushersSetTheGrainAndFlotationNeedsReagent` |
| 球磨机钢球消耗 | 补 | `grinding_balls` |
| 重选表六种设备、摇床分界 | 有 | `DressingRulesTest` |
| 磁选：天然磁石、电磁选机 95/5 | 部分→补 | 规则有；电磁选机仍靠红石 → 接真电网；磁石没有来源 → 配方 |
| 浮选 92/6、药剂 | 部分→补 | 有；药剂没有配方 → 松脂 + 烧碱 |
| 焙烧：堆烧、窑 | 有 | `roastHeapBurnsInTheOpenAndReleasesSulfurDioxide` |
| 焙烧：堆烧方圆寸草不生 | 部分 | SO₂ 走污染模块的熏害，不直接改地表 |
| 焙烧：窑内脱硫报 SO₂ | 补 | 铅银矿已报（`Fumes.kilnFired`）；本模块的四种硫化矿没报 |
| 焙烧：多膛炉（M4，尾气制酸） | 补 | 方块 `multiple_hearth_roaster`，SO₂ 走气管 |
| 焙烧：脱水、脱 CO₂ | 有 | `IronChemistry`、`LeadSilverReactions` |
| 焙烧：脱砷 + 沉降烟道 | 部分→补 | 砷黝铜矿、烟道有（fluids）；毒砂反应在 016 但没实现 → 多膛炉里实现 |
| 焙烧：磁化；过烧 | 补 | `Roasting.magnetise` 加过烧成方铁矿 |
| 回收率累积例 | 有 | `DressingRulesTest` |
| 尾矿：带成分可再选 | 有 | `finesLoseMaterialInEveryWetStep` |
| 尾矿：排进河里记污染 | 部分→补 | 掉落物泡水才算；溜槽尾直接对着水 → 直接记账 |
| 尾矿：尾矿池，清水回用 | 部分→补 | 池子只能手放；溜槽/机器尾矿自动进池，池子给相邻湿法设备供水 |

## 019 四、采矿方法

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 捡拾淘洗、露天、竖井平巷、房柱 | 有 | 由上面的机制支持 |
| 长壁法 | 不做 | 顶板随采随垮已由顶板规则自然出现，没有专门设备 |
| 岩盐钻井注水溶采 | 补 | 方块 `brine_well` |
| 弗拉施法 | 补 | 方块 `frasch_well`（过热水 + 压缩空气） |

## 022 信息与仪器

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 五个层次、描述器、4 格内仪器 | 有 | `KnowledgeGameTests`、`DescribingTest` |
| 火色表 → 炉口亮度 | 部分 | `SensoryCues.fireLight` 有，没接到炉窑方块亮度（要改各炉方块，属各模块） |
| 烟色表、声音表 | 部分 | `Cues` 有；只有柴堆和砷烟在用 |
| 水和地的颜色 | 部分→补 | 污染粒子有；铜的蓝绿水补 |
| 仪器：样品条、试金石、吹管、焰色丝、火色卡、测温锥、天平、比重计、石蕊、温度计、高温计、化验台 | 有 | `KnowledgeModule`；后五种 + 试金石、天平没有配方 → 补 |
| 仪器：蓝玻璃片 | 补 | 物品 `blue_glass` |
| 仪器：气压计 | 补 | 物品 `barometer`（报天气） |
| 仪器：压力表、电流表、电压表 | 有 | ironworks、electric |
| 仪器：滴定管、分光镜、显微镜 | 不做 | 分项化验与金相没有对应机制，化验台已给全成分 |
| 仪器精度随制造质量 | 补 | 组件 `trtr:instrument_quality`（粗、标准、精） |
| 化验：分项试剂 | 不做 | 化验台一次给全成分（022 状态已说明） |
| 笔记本六章 | 部分 | 配料单章属 021；性质栏只有接口 |
| 进度树八页 + 隐藏 | 有 | `ProgressionCoverageTest` |
| 界面：炉况动作栏 | 有 | `fireColorText` |
| 界面：多方块悬浮信息 / 核心上方状态 | 补 | `CoreStatus`：核心上方的文字显示实体 |
| 界面：警告在动作栏 | 补 | `Warnings`：CO、缺氧、瓦斯、锅炉水位压力 |
| 界面：JEI/EMI 反应类别 | 有 | `ProcessCategory.REACTION`、`ProcessCatalog.visible`（022 状态过时） |

## 018 机械动力、炉窑

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 自由砌筑扫描、通用炉窑模型 | 有 | `MasonryScannerTest`、`FurnaceModelTest` |
| 扫描失败时核心上方显示原因 | 补 | 同 `CoreStatus` |
| 炉窑谱系 | 有 | 各模块（lime、bloomery、leadsilver、ironworks、chemworks、electric）；龙窑/馒头窑并入窑膛 |
| 机械网络、损耗、30% 停转、飞轮、离合、皮带、凸轮 | 有 | `PowerSettlementTest`、`PowerGameTests` |
| 调速器 | 有 | ironworks |
| 动力源：曲柄、畜力、下击、上击、风车 | 有 | `PowerGameTests` |
| 动力源：蒸汽机四种、汽轮机 | 有 | ironworks `SteamEngineBlockEntity` |
| 动力源：水轮机 20～100 kW、电动机 | 有 | electric `TurbineBlockEntity`、`MotorBlockEntity`（018 状态过时） |
| 负载：风箱、活塞鼓风机、锻锤、捣矿机、颚破、球磨、磨、锯、链泵、提升机、轧机、机床、压缩机、回转窑、发电机 | 有 | power、ironworks、dressing、synthesis、electric |
| 负载：活塞泵 | 补 | 见排水 |
| 负载：带式输送机 | 有（工业线） | 由工业分支的 `conveyor_belt`（`com.trtr.ironworks.ConveyorBlockEntity`）提供；本分支不重复实现 |
| 木工台配方数据化 | 补 | `data/trtr/trtr/woodworking/*.json` |
| 木工台要铁锯、刨、凿 | 补 | 标签 `trtr:woodworking_tools/*`，工具在背包里并磨损 |
| 转动同步到客户端 | 有 | `RunningState`、`turningPartsShowRunningWhileTheNetworkTurns` |
| 污染四个量、治理、废物利用 | 有 | `EnvironmentGameTests`、`PollutionRulesTest` |

## 统计

见文末"本轮实现"与最终报告。

# 采矿线的设计与实现差距（015 / 019 / 022 / 018 动力与炉窑）

逐节对照规格与代码得到的清单。状态：**有** = 代码里有并有测试；**部分** = 有但与规格有出入；**缺** = 没有；**补** = 本轮补上（见文末"本轮实现"）；**不做** = 规格自己划在边界外或本轮放弃，写明原因。
证据列写文件或测试名（`*GameTests` 在 `src/gameTest/java/com/trtr/`，`*Test` 在 `src/test/java/com/trtr/`）。

## 015 地质与矿床

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 原则 5：关闭原版煤铁铜金，保留红石等四种 | 有 | `remove_vanilla_ores.json`、`ChunkGeology`；`WorldgenCheck` |
| 岩石表 12 种新方块与硬度 | 有 | `RockType`、`GeologyGameTests.rocksAreRegisteredWithTableHardnessAndDropThemselves` |
| 岩性省 300～600 格、垂向分层 | 有 | `Lithology`、`LithologyTest`、`WorldgenCheck` |
| 蛇纹岩（砂铂、铬铁矿的围岩） | 补 | 岩石 `serpentinite`（深成岩省），里面有石棉脉 `asbestos_vein`；铬铁矿、硫化镍矿可以产在里面 |
| 铜：脉状（四带）、砂岩、斑岩 | 有 | `copper_vein.json` 等；`copperVeinGeneratesZonedWithGradesFloatAndGradedDrops` |
| 铜：氧化带蓝铜矿 | 补 | `azurite_ore`：铜脉和斑岩铜矿的氧化带，每 mol 三个铜，比孔雀石富 |
| 铜：砷黝铜矿段落 | 有 | `copper_vein.json` oxide 带；031 第二轮 |
| 铜：矿坑积水蓝绿色 | 补 | 水色迹象，见 `GeologySigns` |
| 锡：云英岩脉 + 黑钨矿伴生 | 有 | `greisen_tin.json`、`OreType.CASSITERITE_QUARTZ` |
| 锡：砂锡（淘洗产出） | 有 | `Prospecting.panSample` → `CrossModuleLinks.panPlacer` |
| 铁：沼铁、铁帽、沉积赤铁矿、条带状、矽卡岩、菱铁矿 | 有 | 六份 deposit json；`depositDataMatchesTheDesignTables` |
| 铁：沼铁可再生 | 补 | `BogIronRegrowth`：挖掉的沼铁结壳，原地还潮湿时一个游戏年长回来 |
| 铁：磁铁矿 20 格内偏转罗盘 | 有 | `Prospecting.nearestMagnetite`；`heavySandPointsUpstreamAndMagnetiteDeflectsTheCompass` |
| 铅锌银：MVT、热液脉、银脉 | 有 | 三份 deposit json |
| 铅锌银：热液脉含银 0.2～0.5% | 补 | `hydrothermal_lead_vein` 加银矿石权重 |
| 金：石英脉金、砂金 0.5% / 5% | 有 | 脉金有。砂金按上游丰度出，不用固定的 0.5%；富集点做了：河湾内侧的岸边、比四周深两格的河底坑三倍富（`Prospecting.trap`），淘空时动作栏会说"这里水流慢"。用三倍不用十倍：基础概率比 0.5% 高得多，十倍就回回有 |
| 砂铂（超基性岩下游） | 有 | `CrossModuleLinks.panPlacer`：铬铁矿重砂里偶尔带一粒自然铂（015 状态过时） |
| 燃料：泥炭、褐煤、烟煤、无烟煤；底板耐火黏土、顶板菱铁矿 | 有 | 四份 deposit json；`coalSeamSitsOnFireclayAndSpawnOutcropReachesTheSurface` |
| 化工：石灰岩、白云岩、岩盐、钾盐、石膏、自然硫、黄铁矿、萤石、磷块岩、重晶石、朱砂、铝土矿、高岭土、石墨、软锰矿、铬铁矿 | 有 | `OreType`、deposit json、`GeoMaterials` |
| 化工：盐泉（岩盐的地表迹象） | 补 | 方块 `salt_spring`，岩盐层/盐丘上方 |
| 化工：盐湖按湖而异（天然碱、硼砂、芒硝） | 补 | 三种结壳方块 + 三类盐湖 |
| 化工：硝土（溶洞地面、干旱区崖壁下） | 补 | 方块 `nitre_earth` + 矿床 `nitre_cave_earth`、`nitre_cliff_earth` |
| 化工：明矾石（火山岩蚀变带） | 补 | `alunite_ore` + 矿床 `alunite_zone` |
| 化工：石英砂（白沙出无色玻璃，黄沙出绿玻璃） | 补 | `quartz_sand` + 矿床 `quartz_sand_beach` + 配方 `glass_batch_quartz_sand`；黄沙含铁出绿玻璃已有（`GlassRules`） |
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
| 生成实现：矿床索引的区块附加数据 | 不做 | 由种子重算，结果相同；存一份只会让存档变大，玩家看不出区别 |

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
| 石材：石坯 → 方石等；铜凿只凿软岩，花岗岩要钢凿 | 补 | 石坯记软硬（组件 `trtr:stone_grade`，`StoneGrade`）：砂岩、石灰岩、大理岩用新物品 `copper_chisel` 就行，花岗岩、辉长岩、石英岩要钢凿，其余铁凿。没有标记的旧石坯按中等 |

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
| 巷道：马拉、机车 | 补 | 马拉：拴绳把牛马套到矿车上（`MineGearEvents`）；机车：`trtr:steam_locomotive`（018“运输的实现状态”），取代了原先的动力矿车配方 |
| 露天台阶、牛车坡道 | 不做 | 台阶和坡道玩家用镐就能挖出来，顶板和滑塌规则已经让陡壁危险；牛车见 018“运输的实现状态” |
| 照明：火把、油灯、蜡烛、安全灯 | 有 | `MineLighting`、life 模块 |
| 照明：电石灯 | 补 | 规格写"有机边界，不做"，任务书要求做：`carbide_lamp`，乙炔只作为灯里的气 |
| 照明：弧光灯、白炽灯 | 有 | `electric.LampBlock`（019 状态过时） |

## 019 三、选矿

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 手选 30% / 2% | 有 | `handPickStampAndSluiceReproduceTheDocumentedRecovery` |
| 废石堆是真实的方块 | 补 | 分拣台把废石堆在旁边：`waste_rock_dump`（分层、会滑塌，算固体废物） |
| 破碎六种设备、三档粒度、解离、细粒 8% | 有 | `DressingRulesTest`、`crushersSetTheGrainAndFlotationNeedsReagent` |
| 球磨机钢球消耗 | 补 | `grinding_balls` |
| 重选表六种设备、摇床分界 | 有 | `DressingRulesTest` |
| 磁选：天然磁石、电磁选机 95/5 | 部分→补 | 规则有；电磁选机已由电网收编（`ElectricNetwork.links` 的 adopt，红石不再顶替）；磁石没有来源 → 补：磁铁矿转石四块出一块 |
| 浮选 92/6、药剂 | 部分→补 | 有；药剂没有配方 → 松脂 + 烧碱 |
| 焙烧：堆烧、窑 | 有 | `roastHeapBurnsInTheOpenAndReleasesSulfurDioxide` |
| 焙烧：堆烧方圆寸草不生 | 补 | `RoastHeapBlockEntity.scorch`：烧含硫矿时每秒熏一格，六格内花草庄稼枯死、树叶落尽、草皮成土，三格内成砂土；受污染的游戏规则控制 |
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
| 长壁法 | 不做 | 是一种布置法，不是设备：不留矿柱往后退着采，顶板规则自己就会随采随垮；再加一台"长壁机"没有别的作用 |
| 岩盐钻井注水溶采 | 补 | 方块 `brine_well` |
| 弗拉施法 | 补 | 方块 `frasch_well`（过热水 + 压缩空气） |

## 022 信息与仪器

| 规格 | 状态 | 证据 / 缺什么 |
|---|---|---|
| 五个层次、描述器、4 格内仪器 | 有 | `KnowledgeGameTests`、`DescribingTest` |
| 火色表 → 炉口亮度 | 补 | `FireGlow`：陶窑、坩埚炉、锻炉和所有炉窑核心（石灰窑、块炼炉、高炉、反射炉、灰吹炉……）的方块亮度跟着炉温走 4～15；刚点着是火苗的 5；火灭了炉膛还热也还亮。面包炉、灯、锅炉没有炉温，不接 |
| 烟色表、声音表 | 补 | `DeviceCues`：炉窑（白烟赶水汽、黑烟缺氧、高温呼呼）、没接烟囱的铅炉和汞蒸气、转炉各期的声音、放到露天的 SO₂ / NO₂ / Cl₂ / 砒霜的颜色、气管敞口的嘶声。敲陶器听声没做：模组里没有"生烧的陶器"这种成品，敲了也只有一种声音 |
| 水和地的颜色 | 部分→补 | 污染粒子有；铜的蓝绿水补 |
| 仪器：样品条、试金石、吹管、焰色丝、火色卡、测温锥、天平、比重计、石蕊、温度计、高温计、化验台 | 有 | `KnowledgeModule`；后五种 + 试金石、天平没有配方 → 补 |
| 仪器：蓝玻璃片 | 补 | 物品 `blue_glass` |
| 仪器：气压计 | 补 | 物品 `barometer`（报天气） |
| 仪器：压力表、电流表、电压表 | 有 | ironworks、electric |
| 仪器：滴定管、分光镜、显微镜 | 补 | `LabReadings`。滴定管：溶液的精确酸碱度和中和要多少料（化验台不收液体），用一张石蕊。分光镜：不耗试剂认出微量元素（吹管现在看不见 0.5% 以下的）；对着转炉读火焰里剩的碳、硅、锰。显微镜：铁件的组织、热脆冷脆；矿石要碾到多细才解离。不带这些仪器，容器里的浓度和铁件的含碳只给约数 |
| 仪器精度随制造质量 | 补 | 组件 `trtr:instrument_quality`（粗、标准、精） |
| 化验：分项试剂 | 补 | 化验台上另一只手拿试剂只测一种：灰皿测金银、熟石灰测碳、石蕊测硫、铁钉测铜，精确到 0.001%，不用化验试剂、不标记样品。铁和磷没做：高锰酸钾、钼酸铵模组里没有，铁用天平就看得到，磷看显微镜的冷脆 |
| 笔记本六章 | 补 | 配料单章：录完的配料单逐步抄进笔记本（最近 10 张）。性质栏：由引发过的反应和焰色检验推出（`SubstanceNotes`），旧存档打开时补齐 |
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

对照了 125 项：原来就有的 59 项（其中一些只是状态小节过时：水轮机、电动机、汽轮机、活塞鼓风机、弧光灯与白炽灯、JEI/EMI 反应类别、化验试剂配方、凿子标签、砂铂、电磁选机接电网）；
上一轮补上 52 项；收尾轮又补上 11 项；不做的 3 项（原因写在各行）。

## 本轮实现

按提交顺序。快速模式：没有为这些内容新写测试；全量构建与游戏测试最后跑一遍（`All N required tests passed`），真实世界生成检查跑默认种子一遍。

| 内容 | 在哪 |
|---|---|
| 铁楔与羽楔（12，沿一排炮眼裂下石坯）、钢钎（填上 `trtr:rock_drills`）、钢支架（跨 5）、木支护腐朽与涂焦油、石灰岩火烧成生石灰遇水爆沸、碎石堆滑塌 | `rockbreak`：`RockBreak.splitRow / slake`、`SteelSupportBlock`、`TimberRot`、`RubbleBlock.slump`；规则 `RockDamage`、`RoofStability`、`FireSetting` |
| 昏暗的火把、电石灯（电石：电弧炉 CaO + 3C）、空压机 + 储气罐 + 风钻、螺旋泵、活塞泵、斜井绞车、马拉矿车、机车配方、含水层、冲击钻取岩芯、卤水井、弗拉施井 | `mineworks`：`MineGearModule / MineGearBlocks / MineGearEntities / MineGearEvents / MineGearChemistry`；规则 `MineWater` |
| 多膛炉（SO₂ 与砒霜走气路）、磁化焙烧过烧、废石堆、钢球、浮选药剂配方、天然磁石来源、窑内焙烧报 SO₂、溜槽尾矿进尾矿池或直接排河、尾矿池给湿法设备供水、淘砂搅浑河水 | `dressing`：`HearthRoasterBlockEntity`、`Roasting.hearth / magnetise`、`SortingTableBlock.dump`、`SluiceBlockEntity.registerTailingsSink`；`environment`：`EnvironmentModule.init` |
| 硝土、明矾石、冰晶石、白钨矿、红土镍矿、硫化镍矿、天然碱 / 硼砂 / 芒硝盐湖、石英砂、盐泉、铜的蓝绿水、热液铅脉带银；各自的焙烧、水浸、还原反应 | `geology`：`OreType`、`GeoReactions`、`SaltSpringBlock`、`GeologySigns`；11 类新矿床在 `scripts/generate_x_geology_data.py` |
| 吹管的升华圈与气味、钠盖住钾（蓝玻璃片）、仪器制造质量、其余仪器的配方、气压计、动作栏警告、核心上方的悬浮状态 | `knowledge`：`Describing`、`InstrumentItem`、`InstrumentRecipe`、`BarometerItem`、`Warnings`、`CoreStatus` |
| 木工台配方数据化、木工台要锯刨凿、刨 | `power`：`WoodworkingLoader`、`WoodworkingRecipes`、`WoodworkingBenchBlockEntity`；数据 `data/trtr/trtr/woodworking/` |

## 实现时定下的数值（规格没有给）

- 铁楔：从下楔的炮眼往两边各带动 3 个同一直线上的空炮眼。钢钎手打一秒一击（原来的冷却是 4 刻），耐久 480；铁楔耐久 96。
- 风钻：每 4 刻一击、每击 4（合 20/秒），打炮眼一击顶钢钎 4 下（一秒一个眼）；每击耗 0.1 mol 压缩空气。空压机 4 kW、每秒 0.5 mol；储气罐 200 mol；风管 16 格。
- 木支护腐朽按随机刻折算（每 20 游戏日 5%）；"潮湿" = 不见天，且低于海平面或 3 格内有水。
- 碎石堆比旁边高出 6 层以上滑一层（约 37°）。石灰岩岩面烧到 800 K 算煅烧，爆沸烫伤 4（蒸汽是 2）。
- 昏暗的火把亮度 7。电石灯每 mol 电石烧 15 分钟，一次最多 1 小时；电石在电弧炉 2300 K 以上生成。
- 含水层岩面渗水 ×3，隔水层 ×0.25；含水层里比海平面高 12 格以内也渗水。
- 螺旋泵一级 8 格、每秒 100 mB；活塞泵最深 128 格、每秒 200 mB、每 8 格 400 W。斜井绞车够 32 格、车速 0.3 格/刻、功率同提升机。
- 马拉：车离牲口 2.5 格以外才拉，12 格脱钩，车速 0.2 格/刻。
- 钻井：机械 300 W 每 5 秒一格，手打五下一格，最深 64 格；卤水每桶水 6.16 mol 盐，一块岩盐 28 mol，井内水箱 4000 mB，采空半径 6 格。
- 弗拉施：每 mol 硫 400 mB 过热水 + 0.5 mol 压缩空气，锅炉表压 ≥ 3 atm，每秒 1.25 mol，一块自然硫 10 mol。
- 多膛炉：500 W、20 秒一份，上层 1000 K、下层 1150 K，烧透（堆烧是 85%）。磁化焙烧 1100 K 以上、炭有富余才过烧。钢球一份磨 64 份料，最多装 4 份。
- 磁铁矿转石四块出一块天然磁石。淘一次砂记 0.1 个废水当量。
- 新矿床的频率（每平方千米）：溶洞硝土 0.6、崖下硝土 0.8、明矾石 0.3、冰晶石 0.03、白钨矿 0.15、红土镍矿 0.6、硫化镍矿 0.08、天然碱湖 0.3、硼砂湖 0.15、芒硝湖 0.3、石英砂 0.8；钨、镍、冰晶石离原点 2000 格以外。各矿物组合的成分见 `OreType`。盐泉卤水 5 mol/L。
- 仪器质量：粗 = 读数步长 ×4，精 = ×0.5；什么料出什么质量见 `InstrumentRecipe`。气压计提前 5 分钟看出变天。
- 警告：锅炉水位 < 40%、表压 > 额定；瓦斯 ≥ 1%、氧气 < 17%、CO 到笼中鸟的阈值；每 2 秒报一次。
- 悬浮状态：看向核心 5 格内出现，移开 3 秒后消失。
- 木工：零件要锯、刨、凿三样，装配只要锯和凿；每做一件各磨 1 点；刨耐久 250。

## 收尾轮补上的（`docs/briefs/final_round.md` B）

蛇纹岩与石棉脉、蓝铜矿、沼铁再生、砂金富集点、按岩种分凿子、堆烧熏地、炉口亮度、设备的烟和声音、滴定管 / 分光镜 / 显微镜、分项化验、笔记本的配料单章和性质栏。测试两条：`GeologyGameTests` 的沼铁再生，`KnowledgeGameTests.laboratoryInstrumentsAndChisels`；烟、声音、亮度和笔记本界面未经客户端运行。

顺带修的：仪器对着容器、炉子右键时，原来被方块自己的右键抢先，读不出数；比重计和石蕊原来也不认容器里的溶液。

## 没做的

矿床索引附加数据、露天台阶、长壁法；化验里铁和磷的分项、敲陶器听声。原因见各行。
带式输送机由工业分支的 `conveyor_belt` 提供，本分支做过的同类方块已删除。

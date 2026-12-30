# 工业线差距清单（docs/014、018、021、025～030 对照实现）

逐节走查规格与代码的结果（基线：401 条游戏测试全绿）。"证据"列是代码文件或测试名。
本轮按项目方要求以快速模式实施：● 的项不另写新测试，证据是实现文件；全量游戏测试在收尾跑一次。
状态：✅ 已实现且有测试；🔶 部分实现（备注里写缺什么）；❌ 未实现。
本轮补上的项在"本轮"列标 ●，证据列写新测试。

## docs/014 M4a 铁水与蒸汽（ironworks）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 焦炭三法（煤堆/蜂窝/副产）、副产品三样 | ✅ | `process.Coking`，`IronworksGameTests`，`cokeOvenTarBecomesThePitch…` |
| 鼓风炉（砌筑、层还原、碱度、出铁出渣、热风炉、炉顶煤气、风口烧毁、冻结） | ✅ | `BlastFurnaceRules`、`BlastFurnaceBlockEntity`，`IronworksRulesTest`、`HeavyIndustryGameTests` |
| 铸铁（型砂、砂箱、木模、十二种铸件、灰口白口） | ✅ | `process.CastIron`、`SandBedBlockEntity` |
| 炮、铁弹、轨枕座铸件 | ✅ | `ordnance` 模块，`MetalTailGameTests` |
| 炼钢五法（搅炼、坩埚钢、酸碱转炉、平炉）、镜铁回碳、托马斯磷肥、冷料重熔 | ✅ | `Steelmaking`、`ColdCharge`、`ThomasSlag`，各 BlockEntity 与 `HeavyIndustryGameTests` |
| 轧制（板/角钢/梁/轨/管/顶板大梁）；钢轨解锁铁路 | ✅ | `RollingMillBlockEntity`；大梁熟铁跨 8、钢跨 10，`LastGapsGameTests`；`rail_from_steel_rail` 配方出 `minecraft:rail`（`generate_m4a_ironworks_data.py:257`） |
| 钢筋 | ✅ | chemworks 的 `reinforcing_bar`（`generate_m4b_chemworks_data.py`） |
| 蒸汽五档、锅炉三档、安全阀、给水、水垢、爆炸、调速器、给水泵 | ✅ | `SteamRules`、`EngineGoverning`、`BoilerBlockEntity`，`HeavyIndustryGameTests` |
| 机床五种、精度标签 | ✅ | `MachineTools`、`MachineToolBlockEntity` |
| 煤的档次（褐煤/烟煤/无烟煤/洗煤） | ✅ | `CoalGrades`、`CoalWashing`，`CoalGradesTest` |

## docs/014 M4b 酸与碱（chemworks）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 硫酸四法（干馏、钟罩、铅室、接触）、催化剂中毒与烧结、塔回收 | ✅ | `AcidRules`、`Sintering`、各 BlockEntity，`ChemWorksGameTests`、`PipingGameTests` |
| 盐酸与芒硝、硝酸、王水、纯碱两法、苛化、漂白、化肥、黑火药 | ✅ | `SodaRules`、`NitreRules`，`ChemWorksGameTests` |
| 迪肯法（平衡计算、氯化铜、温度窗口） | ✅ | `process.Deacon`、`DeaconReactorBlockEntity`，`LateChemGameTests` |
| 迪肯炉的可见状态（运转换模型发光） | ●✅ | `DeaconReactorBlock`（running 状态 + 发光），模型变体由生成脚本写 |
| 水泥、混凝土、钢筋混凝土梁与悬挑 | ✅ | `CementRules`、`CastConcreteBlock`，`CementRulesTest` |
| 素混凝土拱（chemworks 状态自认"拱形没做，一律按不能悬空"） | ●✅ | `CastConcreteBlock.archStep`：斜下方一格实心算支点，平挑仍塌 |

## docs/014 M4c 电（electric）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 五种电源（电堆、丹尼尔、铅酸、发电机、水轮机+发电机） | ✅ | `BatteryBlockEntity`、`DynamoBlockEntity`、`TurbineBlockEntity`，`ElectricGameTests` |
| 导线、母线、瓷瓶、开关、熔断器、仪表、线损、电击、烧线 | ✅ | `ConductorBlockEntity`、`SwitchBlock`，`ElectricRulesTest` |
| 电解八行表、槽压随电流密度与浓度（M4e 修正）、电镀、阳极泥 | ✅ | `Electrolysis`、`CellVoltage`、`CellBlockEntity`，`ElectricGameTests`、`LateChemGameTests` |
| 电阻炉、电弧炉、石墨电极、电报、白炽灯、弧光灯 | ✅ | `ElectricFurnaceBlockEntity`、`ApplianceBlockEntity` |
| 电池、电堆的进料口（规格的产线预期连续运转） | ●✅ | `BatteryBlockEntity` 实现 `ItemPort.Device`（投锌）+`LiquidPort`（进液），`DevicePorts` 登记 |
| 发电机、电动机绕组成分（坩埚铜 34%，电解铜 85%） | ✅ | `MachineLosses`、`WoundMachineRecipe` |
| 汞柱真空泵、碳丝灯（没抽气的通电即断） | ✅ | `VacuumPumpBlockEntity`、`LampBlock` |
| 硒：阳极泥回收，光电池、红玻璃 | ✅ | `chem.RareMetals`、`raremetals.SeleniumCellBlock`、`GlassRules.color`，`MetalsGameTests` |

## docs/014 M4d 合成与轻金属（synthesis）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 水煤气、变换、洗涤、压缩、合成塔（氢脆）、氨氧化、拜耳、回转窑、铅甑、铝热、钢包、管式炉 | ✅ | `SynGas`…`Thermite` 规则 + 各 BlockEntity，`SynthesisGameTests`、`PipingGameTests` |
| 氢氟酸、冰晶石、氮肥、碳阳极、合金钢（AlloySteel） | ✅ | `SynthesisRulesTest`、`alloySteelIngotsForgeIntoToolsAndCutters` |
| 合金钢的出路：高锰钢颚板、不锈钢罐、钒（铝热还原五氧化二钒） | ✅ | `JawPlates`、`StainlessSteel`、`thermite_vanadium`，`LastGapsGameTests` |
| 铁触媒、变换触媒烧结 | ✅ | `process.Sintering`，状态行有红字；触媒烧结的测试走的是转化器里的钒触媒 |
| 管式炉、氨氧化炉的固体料口 | ●✅ | 两者实现 `ItemPort.Device`（投料舟料、换铂网），`DevicePorts` 登记 |
| 氨冷器制冷功耗 | ✅ | `AmmoniaCondenserBlockEntity`，`SynthesisGameTests.compressorAndConverterMakeAmmonia` |
| 铝热焊轨（直道快一倍） | ✅ | `WeldedRailBlock`，展区 `welded_rails` |
| 湿法钨酸；钼（矿、焙烧、还原、铬钼钢、验磷） | ✅ | `chem.RareMetals`、`raremetals.RareMetalsModule`，`MetalsGameTests` |
| 镍/锰/铬/硅铁冶炼；硅钢片铁芯 | ✅ | `ElectricReactions.arcFurnace`、`WoundMachineRecipe`，`MetalsGameTests` |

## docs/014 M4e 后期化学补缺（latechem）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 原版锭成分、空桶取整、铜矿贵金属痕量、王水回收铂、迪肯炉、槽压、危险物四种 | ✅ | `LateChemRulesTest`、`LateChemGameTests` |
| 碳化硅（阿奇逊炉：石英 + 焦炭，电阻炉） | ●✅ | `carborundum` 反应（016）；`ElectricFurnaceBlockEntity.acheson()` 2500 K 保温 60 秒 |
| 过氧化氢（缺过氧化钡来路） | ●✅ | 钡链五步（016 的 `barite_reduction`…`barium_peroxide_acid`），接线在 `LateChemModule.init`（电弧炉、窑、管式炉、容器水溶液表） |
| 液态空气分馏（纯氧、纯氮） | ●✅ | `process.AirSeparation` + `AirLiquefierBlockEntity`（15 kW，氧正面、氮背面沿气路走）。氩不做：元素表没有 Ar |
| 浮选回收贵金属 | ●✅ | `Dressing.flotation`：游离态 Ag/Au/Pt 按硫化物保留率（92%）进精矿 |
| 钠在背包里遇水、手持火把引爆氢、居民吸 NO₂、酸雾伤塔边的人 | ✅ | 后来补上（014「后来补上的危险」）：湿着才翻背包，每秒一次；居民和玩家同一笔迟发的账 |

## docs/018 机器、动力与物流

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 自由砌筑扫描、通用炉窑模型、炉窑谱系 | ✅ | `MasonryScanner`、`FurnaceModel`（025），`FurnaceModelTest` |
| 陶窑、坩埚炉迁到 `FurnaceModel` 上 | ✅ | 连同锻炉一起迁了，共用 `SmallFurnaceBlockEntity`；旧存档的炉温、燃料、炉料、进度读得回来，有测试 |
| 机械网络、全部 M3 动力源与负载 | ✅ | 018 状态（power 模块） |
| 水轮机、电动机（018 状态写"未实现"——已过时） | ✅ | `TurbineBlockEntity`、`MotorBlockEntity`，`ElectricGameTests.turbineUnderAPenstock…`、`motorTurnsElectricityBackIntoShaftPower`；018 状态本轮改正 |
| 水轮机带发电机 | ✅ | `ElectricGameTests`（水轮机 → 铁轴 → 发电机） |
| 导线等电气方块（018 状态写"未实现"——已过时） | ✅ | `ElectricModule`；018 状态本轮改正 |
| 带式输送机（018 负载表里唯一没有的负载） | ●✅ | `ironworks.ConveyorBlockEntity`：同向连成线（≤64），每 16 格 100 W、每秒 1 件 |
| 固体物流：溜槽、手推车、木轨矿车、提升机、漏斗、钢轨 | ✅ | mineworks `ore_chute`、`wheelbarrow`、`wooden_rail`、power `WinchBlockEntity`、ironworks `steel_rail`→原版铁轨 |
| 背篓、牛车、机车 | ✅ | 见 018“运输的实现状态” |
| 索道 | ✅ | `ropeway` 包，`WaterwayGameTests.cablewayCarriesALoadAcross`（018 状态） |
| 驳船运河 | ✅ | `barge` 包，`WaterwayGameTests.bargeIsTowedAndDriftsWithItsCargo`（018 状态） |
| 堆场（散料堆、淋雨受损、自燃） | ✅ | `stockpile.PileBlock` / `PileBlockEntity`，规则见 018“堆场”（最后十二项，`StockpileGameTests`） |
| 传感器：液位浮子、比重计、压力开关 | ✅ | `SensorBlock`（fluid） |
| 测温塞 | ●✅ | `fluid.ThermoPlugBlock`：贴在炉上，过设定档（600…1800 K）输出红石 15 |
| 料位探杆 | ●✅ | `SensorBlock.Kind.STOCK`：读物品容器的充满度 0～15 |
| 电流继电器 | ●✅ | `ConductorBlockEntity.Kind.RELAY`：过设定档（10…600 A）输出红石 15 |
| 接触器（红石通断电路） | ●✅ | `ConductorBlockEntity.Kind.CONTACTOR`：有红石信号合闸 |
| 给料机 | ●✅ | `fluid.FeederBlock`：红石上升沿向面前的料口投一件 |
| 风门 | ✅ | `furnacegear` 模块 `furnace_damper`，风量进通用炉窑模型（025“风门”），高炉上是慢风，有测试 |
| 出铁口塞机械化 | ✅ | `furnacegear` 模块 `clay_gun`（014“泥炮”），接轴，红石、空手、居民照配料单都能开口，有测试 |
| 污染与环境 | ✅ | environment 模块（018 状态） |

## docs/021 移民与经济（settler）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 文明等级、世界生成、聚落核心、需求、22 种职业、配料单、行商、铸币、价值 | ✅ | 021 状态两节，48 条游戏测试 |
| 牧人挤奶 | ●✅ | `HerderJob`：栏里有成年奶牛、仓库有空桶，一天一桶入库 |
| 工棚（雨天不停工） | ●✅ | `SettlerEntity.planTask`：下雨时露天工位歇工，上方有顶照常干 |
| 玩家之间的集市挂单 | ●✅ | `MarketStallBlock`：潜行右键挂单（押货、按本地价，随聚落存盘），别人潜行空手买走，货款走各自的账 |
| 邻近聚落是真实的地方（建筑与居民） | ●✅ | `Neighbours.materialise`：玩家走到 128 格内就地生成小村（广场、三间房、仓库旗 + 专长货、摊位、3 个居民实体） |
| 铁路连接邻近聚落（运费趋近零） | ●✅ | `Facilities.railLink` + `RoadRules.RAIL_FREIGHT`：连续铁轨 → 运费系数 1.05、往返时间减半 |
| 船工寻路 | ●✅ | `CarterJob.plan`：Task 的位置改为码头旗，WorkGoal 带他走过去再开船 |
| 矿工只会一条直巷 | ●✅ | `MinerJob`：巷道掘完后接力尽头 4 格内的下一面矿旗（可拐弯） |
| 石匠只会直墙 | ●✅ | `BlueprintItem.Wall.cells`：两角斜对就是围圈，砌矩形四面墙 |
| 电工只会两种槽 | ●✅ | `ElectricianJob.chargeWanted`：熔盐槽（钠、镁）缺料投料；全部槽满 10 mol 出槽（原有） |
| 安全按围合判断（规格："夜间居住区有照明、围墙"） | ●✅ | `Facilities.enclosed`：从床位沿地面洪泛，走不出聚落半径（≤400 格）才算围住 |
| 车、船载具实体 | ✅ | `haulage.OxCart`、`SteamLocomotive`、`barge.BargeEntity` |

## docs/025～027 接口文档

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 025 扫描器、炉窑模型、方块实体基类 | ✅ | `MasonryScannerTest`、`FurnaceModelTest`、`LimeGameTests` |
| 026 网络框架、机械结算、电气结算 | ✅ | `NetworkGraphTest`、`PowerSettlementTest`、`ElectricSettlementTest` |
| 027 溶液、耐蚀、容器、管道、气体、传感器 | ✅ | `SolutionsTest`、`FluidGameTests`、`PipingGameTests` |
| 027 末尾"没做的"（砌筑铅槽、酸坛方块、管道耐压、风向、液位渲染等） | 🔶 | 后来做了管道耐压和爆管、湿氯蚀铁气管、露天气体随风、手里的热溶液会凉；其余在 027 末尾逐条写了原因 |

## docs/028～030 集成

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 描述层 19 类 289 条、信息门槛、知识同步、Jade 服务端文字 | ✅ | `CompatViewerGameTests` |
| M4 设备的查看器类别（028 写成时还没有这些设备） | ●✅ | 11 个新类别（`ProcessCategory` + `IndustryProcesses`），每台设备一条代表性条目，数值取规则类常量 |
| Jade 与模拟玩家的包冲突（030 验证缺口） | ●✅ | 测试侧 `TestPlayers.mock`：放进玩家列表前 `NetworkRegistry.configureMockConnection`，什么包都收得下 |
| KubeJS：新登记器的绑定 | ●✅ | `ScriptApi`：`addToAqueous`、`solubility`、`stamping/milling/sawing`、`quern`、`economyRoute` |
| 030"移民新职业"行 | ✅ | settlers 模块已做矿工、锻工、石匠等（021 状态）；030 本轮划掉 |
| 030"木桶残液 0.01 mB"行 | ✅ | latechem `ContainerRounding` 已修（`aPouredOutBucketIsEmpty`）；030 本轮划掉 |
| 030"铁锭没有默认成分"行 | ✅ | latechem 已给原版锭默认成分（`vanillaIngotsHaveCompositions`）；030 本轮划掉 |
| 030 真实世界生成、客户端运行、RockBreak 偶发 | ✅ | `runWorldgenCheck` 两个种子；隐藏桌面的客户端检查（docs/032），配方查看器用 `-Viewer jei` / `-Viewer emi` 拍；偶发失败见 030 |

## 汇总

- 走查条目：118（上表合并行按规格条目拆开计）。
- 原已实现：84。
- 本轮实现：22（上表标 ● 的行）。
- 之后又补：高锰钢颚板、不锈钢罐、金属钒、轧制大梁、银镜、触媒烧结（明细在 034-gaps-early 的“最后补上的六项”），不计入上面的数。
- 当初没做的 12 项后来全部做了，任务书是 `docs/briefs/last_twelve.md`，做法见各行。

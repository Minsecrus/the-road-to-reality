# 工业线差距清单（docs/014、018、021、025～030 对照实现）

逐节走查规格与代码的结果（基线：401 条游戏测试全绿）。"证据"列是代码文件或测试名。
状态：✅ 已实现且有测试；🔶 部分实现（备注里写缺什么）；❌ 未实现。
本轮补上的项在"本轮"列标 ●，证据列写新测试。

## docs/014 M4a 铁水与蒸汽（ironworks）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 焦炭三法（煤堆/蜂窝/副产）、副产品三样 | ✅ | `process.Coking`，`IronworksGameTests`，`cokeOvenTarBecomesThePitch…` |
| 鼓风炉（砌筑、层还原、碱度、出铁出渣、热风炉、炉顶煤气、风口烧毁、冻结） | ✅ | `BlastFurnaceRules`、`BlastFurnaceBlockEntity`，`IronworksRulesTest`、`HeavyIndustryGameTests` |
| 铸铁（型砂、砂箱、木模、八种铸件、灰口白口） | ✅ | `process.CastIron`、`SandBedBlockEntity` |
| 炮、轨枕座铸件 | ❌ | 014 状态自认未登记（小件，意义低，保持未做） |
| 炼钢五法（搅炼、坩埚钢、酸碱转炉、平炉）、镜铁回碳、托马斯磷肥、冷料重熔 | ✅ | `Steelmaking`、`ColdCharge`、`ThomasSlag`，各 BlockEntity 与 `HeavyIndustryGameTests` |
| 轧制（板/角钢/梁/轨/管）；钢轨解锁铁路 | ✅ | `RollingMillBlockEntity`；`rail_from_steel_rail` 配方出 `minecraft:rail`（`generate_m4a_ironworks_data.py:257`） |
| 钢筋 | ✅ | chemworks 的 `reinforcing_bar`（`generate_m4b_chemworks_data.py`） |
| 蒸汽五档、锅炉三档、安全阀、给水、水垢、爆炸、调速器、给水泵 | ✅ | `SteamRules`、`EngineGoverning`、`BoilerBlockEntity`，`HeavyIndustryGameTests` |
| 机床五种、精度标签 | ✅ | `MachineTools`、`MachineToolBlockEntity` |
| 煤的档次（褐煤/烟煤/无烟煤/洗煤） | ✅ | `CoalGrades`、`CoalWashing`，`CoalGradesTest` |

## docs/014 M4b 酸与碱（chemworks）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 硫酸四法（干馏、钟罩、铅室、接触）、催化剂中毒、塔回收 | ✅ | `AcidRules`、各 BlockEntity，`ChemWorksGameTests`、`PipingGameTests` |
| 盐酸与芒硝、硝酸、王水、纯碱两法、苛化、漂白、化肥、黑火药 | ✅ | `SodaRules`、`NitreRules`，`ChemWorksGameTests` |
| 迪肯法（平衡计算、氯化铜、温度窗口） | ✅ | `process.Deacon`、`DeaconReactorBlockEntity`，`LateChemGameTests` |
| 迪肯炉的可见状态（运转换模型发光） | ●✅ | 原来没有 `running` 状态；`LateChemGameTests.deaconReactorShowsItsFire` |
| 水泥、混凝土、钢筋混凝土梁与悬挑 | ✅ | `CementRules`、`CastConcreteBlock`，`CementRulesTest` |
| 素混凝土拱（chemworks 状态自认"拱形没做，一律按不能悬空"） | ●✅ | `CementRules.archStep`、`CastConcreteBlock.archBearing`，`CementRulesTest`、`HeavyIndustryGameTests.aPlainConcreteArchStandsAndAFlatSpanFalls` |

## docs/014 M4c 电（electric）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 五种电源（电堆、丹尼尔、铅酸、发电机、水轮机+发电机） | ✅ | `BatteryBlockEntity`、`DynamoBlockEntity`、`TurbineBlockEntity`，`ElectricGameTests` |
| 导线、母线、瓷瓶、开关、熔断器、仪表、线损、电击、烧线 | ✅ | `ConductorBlockEntity`、`SwitchBlock`，`ElectricRulesTest` |
| 电解八行表、槽压随电流密度与浓度（M4e 修正）、电镀、阳极泥 | ✅ | `Electrolysis`、`CellVoltage`、`CellBlockEntity`，`ElectricGameTests`、`LateChemGameTests` |
| 电阻炉、电弧炉、石墨电极、电报、白炽灯、弧光灯 | ✅ | `ElectricFurnaceBlockEntity`、`ApplianceBlockEntity` |
| 电池、电堆的进料口（规格的产线预期连续运转） | ●✅ | 原来只能手充；`PipingGameTests.batteriesBellJarNitreBedAndRetortTakeTheirFeedByPipeAndHopper` |
| 发电机绕组成分、汞污染水体、真空泵、碳丝灯、硒 | ❌ | 014 状态列明未做（绕组不追踪；Se 不在元素表） |

## docs/014 M4d 合成与轻金属（synthesis）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 水煤气、变换、洗涤、压缩、合成塔（氢脆）、氨氧化、拜耳、回转窑、铅甑、铝热、钢包、管式炉 | ✅ | `SynGas`…`Thermite` 规则 + 各 BlockEntity，`SynthesisGameTests`、`PipingGameTests` |
| 氢氟酸、冰晶石、氮肥、碳阳极、合金钢（AlloySteel） | ✅ | `SynthesisRulesTest`、`alloySteelIngotsForgeIntoToolsAndCutters` |
| 管式炉、氨氧化炉的固体料口 | ●✅ | 同上新 PipingGameTests 测试（料舟、铂网换装） |
| 铝热焊轨世界内效果、湿法钨酸、镍/锰/铬/硅铁冶炼、钼、赤泥溃坝、氨冷器制冷功耗 | ❌ | 014 状态列明未做（铁合金冶炼电弧炉已通：`ElectricGameTests` 铬铁；其余保持未做） |

## docs/014 M4e 后期化学补缺（latechem）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 原版锭成分、空桶取整、铜矿贵金属痕量、王水回收铂、迪肯炉、槽压、危险物四种 | ✅ | `LateChemRulesTest`、`LateChemGameTests` |
| 碳化硅（阿奇逊炉：石英 + 焦炭，电阻炉） | ●✅ | `SiO2 + 3C → SiC`（016 新增）；电阻炉装砂和焦炭 2500 K 保温；`LateChemGameTests.sandAndCokeBecomeCarborundumInTheResistanceFurnace` |
| 过氧化氢（缺过氧化钡来路） | ●✅ | 重晶石（015 已有矿）→ BaS（窑 ≥1300 K 碳还原）→ BaCO₃（容器沉淀）→ BaO（窑配碳）→ BaO₂（管式炉 ≤900 K 通氧，Brin 法）→ H₂O₂（016 原有 `barium_peroxide_acid`）；`LateChemRulesTest.bariumChain…`、`LateChemGameTests.bariteBecomesHydrogenPeroxideThroughTheBariumChain` |
| 液态空气分馏（纯氧、纯氮） | ●✅ | `process.AirSeparation` + `air_liquefier`（15 kW 机械负载，氮从背面、氧从正面沿气路走）；`AirSeparationTest`、`LateChemGameTests.theAirLiquefierSplitsAirIntoItsTwoGases`。氩不做：元素表没有 Ar |
| 浮选回收贵金属 | ●✅ | `Dressing.flotation` 把游离态 Ag/Au/Pt 按硫化物保留率带进精矿；`DressingRulesTest.flotationCarriesTheNobleMetalsWithTheSulfides` |
| 钠在背包里遇水、手持火把引爆氢、居民吸 NO₂、酸雾伤塔边的人 | ❌ | 维持未做：前两条要逐刻扫背包/手持（开销与误伤面大），后两条分别缺居民剂量账与塔口判定；列为后续 |

## docs/018 机器、动力与物流

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 自由砌筑扫描、通用炉窑模型、炉窑谱系 | ✅ | `MasonryScanner`、`FurnaceModel`（025），`FurnaceModelTest` |
| 陶窑、坩埚炉迁到 `FurnaceModel` 上 | ❌ | 等价性已证明（`FurnaceModelTest` 逐秒比对）但两个方块实体仍在 `ThermalBlockEntity` 旧实现上；迁移动 M2 全部存档字段与几十条测试的根基，本轮评估后不动（见 034 末尾"没做的"） |
| 机械网络、全部 M3 动力源与负载 | ✅ | 018 状态（power 模块） |
| 水轮机、电动机（018 状态写"未实现"——已过时） | ✅ | `TurbineBlockEntity`、`MotorBlockEntity`，`ElectricGameTests.turbineUnderAPenstock…`、`motorTurnsElectricityBackIntoShaftPower`；018 状态本轮改正 |
| 水轮机带发电机 | ✅ | `ElectricGameTests`（水轮机 → 铁轴 → 发电机） |
| 导线等电气方块（018 状态写"未实现"——已过时） | ✅ | `ElectricModule`；018 状态本轮改正 |
| 带式输送机（018 负载表里唯一没有的负载） | ●✅ | `conveyor_belt`：每 16 格一段 100 W、每秒 1 件，端头接容器/料口，背面进正面出；`PowerGameTests.aConveyorLineCarriesItemsOnlyWhilePowered` |
| 固体物流：溜槽、手推车、木轨矿车、提升机、漏斗、钢轨 | ✅ | mineworks `ore_chute`、`wheelbarrow`、`wooden_rail`、power `WinchBlockEntity`、ironworks `steel_rail`→原版铁轨 |
| 背篓、牛车、机车、驳船运河、索道 | ❌ | 载具实体与新维度的运输系统，超出本轮体量；背篓要饰品栏联动。列为后续 |
| 堆场（散料堆、淋雨受损、自燃） | ❌ | 未实现；仓库方块足够当前物流量。列为后续 |
| 传感器：液位浮子、比重计、压力开关 | ✅ | `SensorBlock`（fluid） |
| 测温塞 | ●✅ | `thermo_plug`：贴在炉上读温度，潜行换档（600…1800 K），达到输出 15；`FluidGameTests.theThermoPlugSignalsItsFireColourStep` |
| 料位探杆 | ●✅ | `stock_rod`：读物品容器的充满度 0～15；同上测试文件 |
| 电流继电器 | ●✅ | `current_relay`：本段电流过设定档输出红石；`ElectricGameTests.theCurrentRelayTripsAboveItsSetting` |
| 接触器（红石通断电路） | ●✅ | `contactor`：有红石信号合闸；同上 |
| 给料机 | ●✅ | `feeder`：红石上升沿向面前的料口投一件；`FluidGameTests.theFeederChargesTheDeviceOncePerPulse` |
| 风门、出铁口塞机械化 | ❌ | 风门要改通用炉窑的抽风算法（公共行为），出铁口塞是鼓风炉多方块的交互面；留待下一轮 |
| 污染与环境 | ✅ | environment 模块（018 状态） |

## docs/021 移民与经济（settler）

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 文明等级、世界生成、聚落核心、需求、22 种职业、配料单、行商、铸币、价值 | ✅ | 021 状态两节，48 条游戏测试 |
| 牧人挤奶 | ●✅ | 栏里有成年牛、仓库有桶（木桶或原版桶）就挤奶入库；`SettlerWorksGameTests.theHerderMilksTheCow` |
| 工棚（雨天不停工） | ●✅ | 下雨时露天工位的居民歇工，设备上方有顶照常干；`SettlerWorksGameTests.rainStopsOpenAirWorkButNotUnderAShed` |
| 玩家之间的集市挂单 | ●✅ | 拿着货潜行右键摊位挂单（押货、按基准价），别的玩家从摊位买走、货款记卖家私账；`SettlerTradesGameTests.playersPostAndFillMarketOrders` |
| 邻近聚落是真实的地方（建筑与居民） | ●✅ | `Neighbours.materialise`：玩家走到 128 格内时就地生成小村（篝火广场、三间房、床、仓库旗、摊位、专长货），居民是真的 `SettlerEntity`；`SettlerGrowthGameTests.theNeighbourVillageIsARealPlace` |
| 铁路连接邻近聚落（运费趋近零） | ●✅ | `RoadRules.railFactor`：从篝火出发四个方向扫到连续铁轨按"铁路"计，运费系数 1.05、往返时间减半；`SettlerGrowthRulesTest`、`SettlerGrowthGameTests.aRailLinkCutsTheFreight` |
| 船工寻路 | ●✅ | 船工先真的走到码头旗再开船（原来站在原地等）；`SettlerWorksGameTests.theBoatmanWalksToHisDockFirst` |
| 矿工只会一条直巷 | ●✅ | 巷道尽头 4 格内有下一面矿旗就接着掘（可拐弯、可接力）；`SettlerWorksGameTests.theMinerFollowsAChainOfFlags` |
| 石匠只会直墙 | ●✅ | 图纸潜行对空右键在"直墙/围圈"间切换，围圈按两角砌四面墙；`SettlerWorksGameTests.theMasonWallsInARectangle` |
| 电工只会两种槽 | ●✅ | 扩到全部电解槽：有阳极的换阳极（铝、铜、隔膜/汞槽的石墨），熔盐槽缺料投料，各种槽阴极产物满 10 mol 出槽；`SettlerWorksGameTests.theElectricianServesEveryKindOfCell` |
| 安全按围合判断（规格："夜间居住区有照明、围墙"） | ●✅ | 原来数围墙方块数；现从床位洪泛，到聚落边界前被墙/栅栏/门挡住才算围合；`SettlerRulesTest`、`SettlerGameTests.safetyNeedsARealEnclosureNotACountOfWallBlocks` |
| 车、船载具实体；工人真实寻路整轮验证 | ❌ | 021 状态已声明；载具实体超出体量，真实寻路无自动化验证手段 |

## docs/025～027 接口文档

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 025 扫描器、炉窑模型、方块实体基类 | ✅ | `MasonryScannerTest`、`FurnaceModelTest`、`LimeGameTests` |
| 026 网络框架、机械结算、电气结算 | ✅ | `NetworkGraphTest`、`PowerSettlementTest`、`ElectricSettlementTest` |
| 027 溶液、耐蚀、容器、管道、气体、传感器 | ✅ | `SolutionsTest`、`FluidGameTests`、`PipingGameTests` |
| 027 末尾"没做的"（砌筑铅槽、酸坛方块、管道耐压、风向、液位渲染等） | ❌ | 维持；与本轮的缺口无交集，各有记录 |

## docs/028～030 集成

| 规格条目 | 状态 | 证据 |
|---|---|---|
| 描述层 19 类 289 条、信息门槛、知识同步、Jade 服务端文字 | ✅ | `CompatViewerGameTests` |
| M4 设备的查看器类别（028 写成时还没有这些设备） | ●✅ | 新类别：炼焦、鼓风炉、炼钢、轧制、机床、酸、碱、水泥、电解、电炉、合成、迪肯；条目从各规则类推导；`CompatViewerGameTests.theIndustrialCategoriesDescribeTheirDevices` |
| Jade 与模拟玩家的包冲突（030 验证缺口） | ●✅ | 测试侧工具 `TestPlayers.mock(helper)`：模拟玩家的连接换成丢弃未协商通道包的壳；`KnowledgeGameTests`、`IntegrationGameTests` 改用它。`-Ptrtr.viewerRuntime=true` 全量通过（见最终报告） |
| KubeJS：新登记器的绑定 | ●✅ | `TRTR.addToAqueous`（容器水溶液反应）、`solubility`、`stamping/milling/sawing`、`quern`；`CompatWorldGameTests.scriptApiReachesEveryExtensionPoint` 扩展断言 |
| 030"移民新职业"行 | ✅ | settlers 模块已做矿工、锻工、石匠等（021 状态）；030 本轮划掉 |
| 030"木桶残液 0.01 mB"行 | ✅ | latechem `ContainerRounding` 已修（`aPouredOutBucketIsEmpty`）；030 本轮划掉 |
| 030"铁锭没有默认成分"行 | ✅ | latechem 已给原版锭默认成分（`vanillaIngotsHaveCompositions`）；030 本轮划掉 |
| 030 真实世界生成、客户端运行、RockBreak 偶发 | ❌ | 无头环境做不了/规则禁止/未复现；维持原记录 |

## 汇总

- 走查条目：118（上表合并行按规格条目拆开计）。
- 原已实现：84。
- 本轮实现：22（上表标 ● 的行）。
- 仍未实现：12——炮等铸件（小件）、发电机绕组成分、汞污染水体、真空泵、硒（无元素）、铝热焊轨等 M4d 尾项、钠在背包遇水等四条危险物接线、陶窑坩埚炉迁模型、背篓/牛车/机车/驳船/索道、堆场、风门与出铁口塞、载具实体。原因见各行。

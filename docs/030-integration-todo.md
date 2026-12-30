# 集成待办

各模块合并时记下的、需要跨模块接线或统一的事项。做完一项划掉一项。

## 接线

- [x] 风箱：`BellowsBlock` 只认坩埚炉；锻炉（`forge.BlastTarget`）、石灰/玻璃窑（`FurnaceBlockEntity`）各自用事件拦截。统一成一个接口后删掉两处拦截。——`BellowsBlock` 只认 `forge.BlastTarget`（方法改为 `boolean blast()`），坩埚炉与 `FurnaceBlockEntity` 都实现它，`ForgeEvents`、`LimeEvents` 的两处拦截已删（`oneBellowsBlowsEveryBlastTarget`）。
- [x] 流体泵 `PumpBlockEntity`（`fluid.PowerConsumer`）接入机械网络（`power` 的 `PowerNode`）。——泵是 `MechanicalBlockEntity`，进出液两面以外接轴，按扬程要功率；没接轴时红石信号照旧（`theFluidPumpRunsOffTheMechanicalNetwork`）。
- [x] 选矿的湿法设备检查供水（流体系统）；磁选机接入电网（`ElectricNode`）。——淘洗台、跳汰机、摇床、浮选槽要挨着水方块，或旁边有装水的流体容器（每份料 50 mB）；没水不转（`wetDressingMachinesNeedWater`）。磁选机电气模块已接（`ElectricGameTests.magneticSeparatorRunsOffTheGrid`）。
- [x] 笔记本 `Notebook.markSite` → `compat.api.Sites.mark`（地图标记）。——新记下的地点同时标到地图接缝，默认种类是矿点（`notebookSitesBecomeMapMarkers`）。
- [x] 防护：生活模块的护具加入 `trtr:protective/*` 标签；`life.Protection` 改查 `compat.api.ProtectiveSlots`（饰品栏）。——围裙、手套、口罩进了标签；`Protection.worn` 读接缝给出的全部穿戴，带标签的外来护具也认（`protectiveGearIsReadThroughTheSlotSeam`）。护目镜标签仍是空的：还没有这件物品。
- [x] 文明等级：块炼铁 → `WROUGHT_IRON`；钢 + 水轮 → `STEEL_AND_WATER`；其余里程碑由各自模块调用，核对是否都接了。——1～3 civ 自判，4 块炼，6 蒸汽机，8 电解槽原已接；补上 5（转着的水轮 24 格内有人带淬硬的钢工具）和 7（吸收塔把 SO₃ 吸成硫酸），都在 `integration.ProgressLinks`（`everyCivilisationLevelHasItsMilestoneWired`）。铅室法由 chemworks 做出来后应同样调用 `Civilization.reach(..., SULFURIC_ACID)`。
- [x] 进度树：页五以后的节点由各模块 `Milestones.award`；逐页核对。——见下面"合并 M3b～M4 之后新增"里的同一项。
- [x] 查看器联动的 `InfoGate` 接上 `knowledge.Descriptor` 与笔记本。——核对过：`compat.KnowledgeGate` 已经这样做，`CompatViewersModule` 启动时装上（`CompatViewerGameTests` 里的知识门槛测试）。
- [x] 地质：`Prospecting.panSample` 接到筛子淘河砂（现在青铜模块是固定 4% 出砂锡，应改为依上游矿床）；地质的砂金同理。——`BronzeInteractions.setPlacerSampler` 由 `CrossModuleLinks.panPlacer` 接到 `panSample`：锡石按 5 mol 一份出砂锡，别的重矿物（金、磁铁矿、朱砂……）按 0.5 mol 一份出精矿；上游没有矿床就淘不到（`panningFollowsTheDepositsUpstream`，青铜模块的淘砂测试在上游登记了一处锡矿）。
- [x] 地质的矿石方块接入选矿的 `trtr:ore_chunks` 标签与解离粒度；煤层方块加入 `trtr:firedamp_source`。——见下面"直接加标签会让看断口被抢走"那一项；煤层井巷模块已加进标签（同一条测试里核对）。
- [x] `TRTRItems.isKnife` 认铁刀、钢刀。——认锻造模块的 `iron_knife`（钢刀是同一件物品）（`ironAndSteelKnivesAreKnives`）。
- [x] 坩埚炉炉况文字对青铜、铅、锡用对应的成色描述。——铜基熔体用 `CopperAlloy.appearance`（青铜按含锡量），别的金属报"某某液约 N 锭"（`furnaceStatusNamesTheMeltThatIsInIt`）。
- [x] KubeJS 脚本的反应只进坩埚；陶窑、石灰窑、柴堆的反应表加登记口。——`TRTR.kilnReaction / limeKilnReaction / heapReaction`（及 `addTo…`），接到 `KilnRules`、`BronzeSmelting`、`LimeRules`、`CharcoalHeap` 新增的登记口；查看器的发生地也取运行时的表（`scriptReactionsReachKilnLimeKilnAndHeap`）。

## 统一重复物

- [x] 草木灰：`lime.wood_ash` 与 `fluids.hearth_ash` 合并为一种。——只留 `wood_ash`；营火配方改出它，`FluidModule.HEARTH_ASH` 是同一物品的别名（`thereIsOneWoodAsh`）。
- [x] 砷黝铜矿：`bronze.tennantite_ore` 的临时世界生成并入地质的矿床类型。——已做：临时的 biome modifier 和 feature JSON 删掉，砷黝铜矿成为铜脉氧化带的砷化段落（约 1/6），`runWorldgenCheck` 两个种子各 5 条脉全部带有（docs/031 第二轮）。
- [x] 各模块用 `trtr:materials/<名>` 标签或替身物品占位的原料，逐个指向真正的产物（M4 各模块报告里列出）。——`materials/coke` = 焦炭，`materials/pitch` = 煤沥青，`materials/carbon_filler` 加了焦炭，`precision/4` = 轴承、阀件，`materials/platinum` 取消（铂网按成分织）。
- [x] 生铁、焦炭、煤等通用 id 在块炼、高炉模块之间只留一份。——核对过：`pig_iron` 只在块炼模块登记、高炉引用它；`coke` 只在炼铁模块；煤用原版 `minecraft:coal`。

## 需要决定

- [x] 红石、青金石、钻石、绿宝石保持原版生成（已从移除列表中拿掉）。
- [ ] 012 青铜表与 017 公式不一致处已按 017 实现并改了 012；013 回火硬度同理按 017。——没有待办：实现和文档都已按 017；留着只为记录这个决定，等用户确认后划掉。

## 验证缺口

- [x] 真实世界生成没有跑过（测试世界是超平坦）。需要一次真实存档的生成检查。——部分有了：`GeologyGameTests.geologyFeatureReplacesStoneAndRealTerrainChunksGetRockAndOre` 用真实的主世界噪声生成器生成几个区块，核对岩石、矿石、原版矿石特征已移除和每区块耗时。还缺的是一次完整存档的生成检查（出生点修正、矿床密度、地表迹象要人去看），无头环境做不了。——后来有了 `runWorldgenCheck`，两个种子的完整生成见 031。
- [x] 客户端没有启动过：界面、渲染、按键、贴图效果均未经运行验证。——仍然没有（规则禁止在这台机器上启动客户端）。集成新增的客户端可见内容同样未经运行：`coal_tar_pitch` 没有贴图，新的提示文字、机床装刀、镀层容器的外观都没看过。——后来有了 `scripts/run_client_check.ps1`，查出和改掉的见 032；之后新加的界面仍要再跑一次才算看过。
- [ ] `RockBreakGameTests` 的两个顶板测试偶发失败过一次（装了联动模组的那次运行），原因未明。——集成期间跑了四十多轮完整测试，没有再出现；原因仍未明。
- [x] `runGameTestServer` 在服务端启动失败时仍报告构建成功；判断是否通过只看日志里的 “All N required tests passed”。——`build.gradle` 给这个任务加了收尾检查：运行前删掉旧的 `latest.log`，运行后日志里没有 "All N required tests passed"（N ≥ 1）就让构建失败。正常通过的路径验证过；"服务端起不来"那条路径没有专门去触发。

## 合并 M3b～M4 之后新增

### 接线
- [x] 退役替身：`coke_standin`（synthesis）改用 `trtr:coke`；`ground_bearing`（electric）改用 ironworks 的 `bearing`、`valve_gear`；`pitch_standin` 由副产焦炉的煤焦油给出真正的沥青。——三个替身已删；焦油在冷凝器下的容器里沉底，空手刮出 `coal_tar_pitch`（每块 1 mol 焦油，`VesselBlockEntity.registerSolidForm`）（`cokeOvenTarBecomesThePitchThatBindsTheAnode`、`theDynamoTakesTheGroundBearing`）。
- [x] 铂的来源：电解模块的阳极泥出铂，填进 `trtr:materials/platinum`，使 `platinum_gauze` 可在生存模式制作。——铂网改为按成分织：`PlatinumGauzeRecipe` 收以铂为主的 `metal_button`，合计够 0.05 mol 出一张网，不够的并成一粒，多的留在格子里；`materials/platinum` 标签取消（`anodeSlimePlatinumIsWovenIntoTheBurnerGauze`）。来源有两个：电阻炉从阳极泥里分出的铂粒；铬铁矿下游的河砂偶尔淘出一粒砂铂（0.01 mol，015"砂铂"，`panningFollowsTheDepositsUpstream`）。原先缺的一环（没有哪种铜矿带铂）本分支补上了：硫化铜矿的成分表带银/金/铂痕量，一路跟着铜进粗铜、再进阳极泥（`copperOreTraceReachesTheAnodeSlime`）；用过的铂催化剂还能用王水溶解回收成铂扣和新网（`spentPlatinumCatalystIsRecoveredThroughAquaRegia`）。
- [x] 合金钢锭（synthesis）接入锻造模块的工具头与组装；高速钢的 ×3 切削速度接入 ironworks 的机床。——合金钢锭放进锻炉成条料（`Workpieces.registerStockSource`），`Workpieces.hardness/toughness` 加合金项；机床可装凿头当刀，高速钢 ×3（`alloySteelIngotsForgeIntoToolsAndCutters`）。
- [x] 电镀组件 `trtr:plating` 接入流体容器的腐蚀判定。——铁槽、铅槽带着镀层放下和拆起；镀层挡得住的内容物不腐蚀，挡不住的先吃掉镀层（`platedTanksResistWhatTheCoatResists`）。
- [x] 流体管道接入 synthesis、electric、ironworks 的设备（现在多靠手持容器）。——本分支已做：`fluid.LiquidPort`/`fluid.ItemPort` 两个接口加 `integration.DevicePorts` 登记；硫酸厂、Solvay 环、氯碱线、氨回路的补气、洗涤塔、锅炉、变换炉、煤气发生炉、蒸煮器、铅甑都接了管道或漏斗，收气统一为 `fluid.GasReceiver`（`PipingGameTests`）。
- [x] 转炉接受冷生铁重熔；蒸汽机的调速器与自动给水。——本分支已做：冷生铁装炉先走焦炭熔化段（热债、冻炉，`process.ColdCharge`），调速器、手动油门与超速脱扣（`process.EngineGoverning`），锅炉给水泵带浮子（`BoilerBlockEntity`）；各有游戏测试。
- [x] 移民：补矿工、锻工、石匠等职业；污染进入满意度（`Pollution.at`）；一氧化碳与铅烟对居民生效（`Toxicity`、`MineAtmosphere`）。——全部已做：职业由 settlers 模块补齐（docs/021 实现状态），污染与毒气两条原已接；gaps-industry（docs/034）又放宽了矿工（沿旗接力）、石匠（围圈）、电工（全部槽）并补了挤奶、工棚、挂单、真实的邻近聚落与铁路连接。
- [x] 地质的 `trtr:ore_chunk` 接入选矿标签 `trtr:ore_chunks`：直接加标签会让“看断口”被敲碎动作抢走，需要先区分潜行。——`DressingEvents.hammer` 潜行时让开；`ore_chunk`、粗铁、粗金进了标签，颚式破碎机和石碾都收（`geologyOreChunksEnterTheDressingChainAndSneakStillAssays`）。
- [x] `lime_slaking` 在石灰模块与流体模块各定义了一次，条件不同，合并成一条。——只留 `LimeChemistry.LIME_SLAKING`（<700 K），水溶液注册表登记的是同一个对象（`limeSlakingIsOneReaction`）。
- [x] 进度树：页五以后各节点逐页核对是否有模块调用 `Milestones.award`（synthesis、electric 报告未加）。——`integration.ProgressLinks` 补了 29 个（`advancementPagesFiveToEightAreAwarded`）：
  - 页五 铁：`slaking`、`refractory`、`glass`、`cupellation`、`zinc`（背包里有对应产物）、`mortar`（灰浆固化时在场）。
  - 页六 蒸汽：`deep_water`（水位标尺读出的排水功率超过人力曲柄）。
  - 页七 酸：`vitriol_oil`、`hydrochloric`、`nitric`、`caustic_soda`、`aqua_regia`（手里的容器装着）、`fertiliser`（过磷酸钙）、`chlorine`（隔膜槽、汞槽出氯）、`contact`（吸收塔吸 SO₃）。
  - 页八 电：`frog_leg`、`steady_current`、`reversible`（三种电池供电）、`induction`、`electro_copper`、`anode_mud`、`water_two_gases`、`brine_three`、`arc_furnace`、`aluminium`、`waterfall_factory`、`ammonia`、`hydrogen_temper`、`stainless`。
  - 仍没有模块能触发的 7 个，都属于酸厂（chemworks 还没有这些设备）：`acid/lead_chamber`、`nitrogen_cycle`、`closed_loop`、`poisoned`、`two_roads`、`ammonia_cycle`、`bleaching`。——chemworks/latechem 合并后已全部接上：铅室产酸（`lead_chamber`）、带两座回收塔（`nitrogen_cycle`）、带塔连续产酸一个游戏日（`closed_loop`，`LeadChamberBlockEntity.recoveredSeconds`）、铂网活性掉到一半以下（`poisoned`）、碳化塔析出碳酸氢钠（`two_roads`）、容器里石灰赶出氨（`ammonia_cycle`，`ProgressLinks.vesselReacted`）、漂白粉室吃氯或背包里有漂白粉（`bleaching`）；狄肯反应器出氯也点 `acid/chlorine`。另补了 `iron/hundred_folds`（砧上同一块钢折叠八次，`ForgeComponents.FOLDS`）和 `bronze/invisible_gas`（CO 使眼前发暗那一刻）。全树覆盖由 `ProgressionCoverageTest` 把关：每个 trtr:milestone 节点的 id 要么出现在主代码里，要么列在 `ProgressLinks.UNREACHABLE`（现为空）。
- [x] `docs/024` 的扩展点表在多次合并后有重复的段落，去重。——三份拷贝并成一份，扩展点表取并集（47 行，含集成时新增的 8 行），"登记 id 之前"一节保留。
- [x] `docs/014` 电解表：钠每 10 mol 耗电应为 6.75 MJ（原表 13.5 MJ 对应的是 20 mol），改正。——表和实现状态里的说明都改了；`docs/023` 实施顺序表的状态一列也按各文档的实现状态重填了。

### 验证缺口
- [x] `tailingsThrownInWater…` 偶发失败（约三次一次，数值恒为 7.19 对 9.2）。测试已改为只执行一次并报告首个失败，改后连续六轮通过，但根因未确认。——根因找到了（集成时又出现一次，"expected 9.2, got 9.0"）：尾矿在物品实体 `tickCount` 到 20 的那一刻被冲走；同一个服务器刻里方块实体排在实体之后，测试场地里那座尾矿池每逢 `gameTime % 20 == 0` 自己走一步、从本区块取走 0.2。测试恰好在这样的刻把尾矿扔下水，断言时就少 0.2（旧版断言每刻重试、每次又调一次 `pond.stepSecond()`，所以差到 7.19）。扔下水的刻由前面测试的耗时决定，所以时有时无。测试现在把这段时间里池子自己处理掉的量（`pond.treated()` 的增量）算进去；规则没有改。
- [x] JEI、EMI、Jade 插件只经编译验证；装上三个模组的无头运行里，Jade 的一个数据包使知识模块的 7 个测试失败，说明同装时有真实冲突待查。——根因是原版 `makeMockServerPlayerInLevel` 的连接没有协商任何自定义通道，Jade 在登录事件里发 `jade:server_ping_v1` 就抛包错误。gaps-industry（docs/034）加了测试侧的 `TestPlayers.mock`：放进玩家列表前先 `NetworkRegistry.configureMockConnection`，模拟玩家什么包都收得下；`KnowledgeGameTests`、`IntegrationGameTests` 已换用。客户端显示仍未验证。

## 集成时主线冒烟测试发现的交接问题

`IntegrationGameTests.theMainLineRunsFromFlintToAluminium`（步骤在 `ProgressionSmoke`）从燧石一路走到铝：打制 → 钻木取火 → 柴堆烧炭 → 陶窑 → 坩埚炼铜 → 青铜 → 石灰与砂浆 → 竖炉块炼 → 锻打、渗碳、淬火成钢 → 副产焦炉 → 高炉生铁 → 转炉钢 → 机床磨轴承 → 发电机 → 电解铜 → 拜耳法氧化铝、碳阳极 → 铝。每一步用上一步真正产出的那件物品。走下来发现的问题：

- [x] `minecraft:iron_ingot` 没有来源：约三十条机器配方（动力、选矿、流体、电气）要铁锭，而块炼、锻造、转炉的产物都是 `trtr:wrought_iron_bar`，原版熔炼又关了。——加了一条配方：一根铁条在合成格里修成一块铁锭（各 10 mol）；没有从铁锭回到铁条的路，洗不掉夹渣和含碳。**这是一个玩法决定，请确认**；另一种做法是把那些配方改成收铁条或一个标签。
- [x] 电解铜拉成导线后反而不纯：阴极铜锭里万分之几的铁，分到 8 段线上每段四舍五入成 0.001 mol，相对电阻从 1.0 变成 1.42。——`ConductorRecipe` 分料时杂质向下取整、零头归主金属。
- [x] 木桶把液体全倒进空的滤布架后桶里留 0.01 mB 的残液，下一次右键是把残液倒回去而不是舀。——latechem 修了：取整规则 `process.ContainerRounding`（014 M4e"倒空的桶是空桶"），游戏测试 `aPouredOutBucketIsEmpty`。
- [x] 铁锭没有默认成分（`Compositions.of(铁锭)` 是空的），所以铁锭拉不成铁线、进不了按成分收料的设备。——latechem 做了：原版铁锭按一根没有记录的熟铁条算、金锭 10 mol 金（014 M4e"原版锭的默认成分"，`vanillaIngotsHaveCompositions`），166 处 `Compositions.of` 的调用逐处核对。

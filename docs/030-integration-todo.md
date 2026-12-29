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
- [ ] 砷黝铜矿：`bronze.tennantite_ore` 的临时世界生成并入地质的矿床类型。——未做：要改矿床类型表和世界生成，只能在真实地形里验证，超平坦的测试世界证明不了。
- [x] 各模块用 `trtr:materials/<名>` 标签或替身物品占位的原料，逐个指向真正的产物（M4 各模块报告里列出）。——`materials/coke` = 焦炭，`materials/pitch` = 煤沥青，`materials/carbon_filler` 加了焦炭，`precision/4` = 轴承、阀件，`materials/platinum` 取消（铂网按成分织）。
- [x] 生铁、焦炭、煤等通用 id 在块炼、高炉模块之间只留一份。——核对过：`pig_iron` 只在块炼模块登记、高炉引用它；`coke` 只在炼铁模块；煤用原版 `minecraft:coal`。

## 需要决定

- [x] 红石、青金石、钻石、绿宝石保持原版生成（已从移除列表中拿掉）。
- [ ] 012 青铜表与 017 公式不一致处已按 017 实现并改了 012；013 回火硬度同理按 017。

## 验证缺口

- [ ] 真实世界生成没有跑过（测试世界是超平坦）。需要一次真实存档的生成检查。
- [ ] 客户端没有启动过：界面、渲染、按键、贴图效果均未经运行验证。
- [ ] `RockBreakGameTests` 的两个顶板测试偶发失败过一次（装了联动模组的那次运行），原因未明。
- [ ] `runGameTestServer` 在服务端启动失败时仍报告构建成功；判断是否通过只看日志里的 “All N required tests passed”。

## 合并 M3b～M4 之后新增

### 接线
- [x] 退役替身：`coke_standin`（synthesis）改用 `trtr:coke`；`ground_bearing`（electric）改用 ironworks 的 `bearing`、`valve_gear`；`pitch_standin` 由副产焦炉的煤焦油给出真正的沥青。——三个替身已删；焦油在冷凝器下的容器里沉底，空手刮出 `coal_tar_pitch`（每块 1 mol 焦油，`VesselBlockEntity.registerSolidForm`）（`cokeOvenTarBecomesThePitchThatBindsTheAnode`、`theDynamoTakesTheGroundBearing`）。
- [ ] 铂的来源：电解模块的阳极泥出铂，填进 `trtr:materials/platinum`，使 `platinum_gauze` 可在生存模式制作。
- [x] 合金钢锭（synthesis）接入锻造模块的工具头与组装；高速钢的 ×3 切削速度接入 ironworks 的机床。——合金钢锭放进锻炉成条料（`Workpieces.registerStockSource`），`Workpieces.hardness/toughness` 加合金项；机床可装凿头当刀，高速钢 ×3（`alloySteelIngotsForgeIntoToolsAndCutters`）。
- [x] 电镀组件 `trtr:plating` 接入流体容器的腐蚀判定。——铁槽、铅槽带着镀层放下和拆起；镀层挡得住的内容物不腐蚀，挡不住的先吃掉镀层（`platedTanksResistWhatTheCoatResists`）。
- [ ] 流体管道接入 synthesis、electric、ironworks 的设备（现在多靠手持容器）。
- [ ] 转炉接受冷生铁重熔；蒸汽机的调速器与自动给水。
- [ ] 移民：补矿工、锻工、石匠等职业；污染进入满意度（`Pollution.at`）；一氧化碳与铅烟对居民生效（`Toxicity`、`MineAtmosphere`）。——后两条已做：聚落中心区块污染超标当天 −20；居民每秒走 `Atmosphere.afflict`（CO、SO₂、Cl₂）、井下缺氧、`Fumes.exposure` 的铅负荷，出症状当天也按污染扣（`settlersSufferPollutionGasAndLeadFumes`）。新职业没做：每个职业是一整套找料、干活、交货的行为，不是接线，留给移民模块。
- [x] 地质的 `trtr:ore_chunk` 接入选矿标签 `trtr:ore_chunks`：直接加标签会让“看断口”被敲碎动作抢走，需要先区分潜行。——`DressingEvents.hammer` 潜行时让开；`ore_chunk`、粗铁、粗金进了标签，颚式破碎机和石碾都收（`geologyOreChunksEnterTheDressingChainAndSneakStillAssays`）。
- [x] `lime_slaking` 在石灰模块与流体模块各定义了一次，条件不同，合并成一条。——只留 `LimeChemistry.LIME_SLAKING`（<700 K），水溶液注册表登记的是同一个对象（`limeSlakingIsOneReaction`）。
- [x] 进度树：页五以后各节点逐页核对是否有模块调用 `Milestones.award`（synthesis、electric 报告未加）。——`integration.ProgressLinks` 补了 29 个（`advancementPagesFiveToEightAreAwarded`）：
  - 页五 铁：`slaking`、`refractory`、`glass`、`cupellation`、`zinc`（背包里有对应产物）、`mortar`（灰浆固化时在场）。
  - 页六 蒸汽：`deep_water`（水位标尺读出的排水功率超过人力曲柄）。
  - 页七 酸：`vitriol_oil`、`hydrochloric`、`nitric`、`caustic_soda`、`aqua_regia`（手里的容器装着）、`fertiliser`（过磷酸钙）、`chlorine`（隔膜槽、汞槽出氯）、`contact`（吸收塔吸 SO₃）。
  - 页八 电：`frog_leg`、`steady_current`、`reversible`（三种电池供电）、`induction`、`electro_copper`、`anode_mud`、`water_two_gases`、`brine_three`、`arc_furnace`、`aluminium`、`waterfall_factory`、`ammonia`、`hydrogen_temper`、`stainless`。
  - 仍没有模块能触发的 7 个，都属于酸厂（chemworks 还没有这些设备）：`acid/lead_chamber`、`nitrogen_cycle`、`closed_loop`、`poisoned`、`two_roads`、`ammonia_cycle`、`bleaching`。
- [x] `docs/024` 的扩展点表在多次合并后有重复的段落，去重。——三份拷贝并成一份，扩展点表取并集（47 行，含集成时新增的 8 行），"登记 id 之前"一节保留。
- [x] `docs/014` 电解表：钠每 10 mol 耗电应为 6.75 MJ（原表 13.5 MJ 对应的是 20 mol），改正。——表和实现状态里的说明都改了；`docs/023` 实施顺序表的状态一列也按各文档的实现状态重填了。

### 验证缺口
- [ ] `tailingsThrownInWater…` 偶发失败（约三次一次，数值恒为 7.19 对 9.2）。测试已改为只执行一次并报告首个失败，改后连续六轮通过，但根因未确认。
- [ ] JEI、EMI、Jade 插件只经编译验证；装上三个模组的无头运行里，Jade 的一个数据包使知识模块的 7 个测试失败，说明同装时有真实冲突待查。

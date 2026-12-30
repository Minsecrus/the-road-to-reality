# 早期模块：设计与实现的差距清单

范围：`com.trtr` 的 M2 基础内容、`bronze`、`lime`、`forge`、`bloomery`、`leadsilver`、`life`、`civ`，对应规格 012、013、017、020。

做法：逐节走规格正文，每一条机制、物品、方块、配方、数值、危害都到代码里核对。规格末尾的"实现状态"不作依据，它们过时的地方单列在每节之后。

- 第一部分是核对时的状态，基准是集成分支 `feat/full-chain` 的 `16c26b6`。核对是读代码和测试得出的，没有逐条运行；"有测试"指测试里有这条断言。
- 第二部分是这一轮补上的内容和证明它的测试，以及仍然没做的和原因。

状态用词：**已做**；**部分**（做了一半，或只有规则没有接线）；**不同**（做了，但数值或做法与正文不一致，写明代码里的实际情况）；**未做**。

路径简写：`J/` = `src/main/java/com/trtr/`，`P/` = `J/process/`，`C/` = `J/chem/`，`BE/` = `J/block/entity/`，`D/` = `src/main/resources/data/trtr/`。测试写成 `类.方法`，JUnit 在 `src/test/java/com/trtr/`，游戏测试在 `src/gameTest/java/com/trtr/`。

## 第一部分：核对

### 012 火与铜

| 规格 | 状态 | 证据 |
|---|---|---|
| 计量：一锭 10 mol | 已做 | `J/component/Compositions.java:16,42` |
| 一块木炭 10 mol C | 已做 | `P/CharcoalHeap.java:19` |
| 一份木柴 2 mol 纤维素当量 | 已做 | `P/CharcoalHeap.java:15` |
| 环境 293 K，步长 20 刻 | 已做 | `C/Heat.java:8`；`multiblock/FurnaceBlockEntity.java` |
| 木材只出 C 和 H₂O | 已做 | `C/TRTRReactions.java:60-64` |
| 热模型：升温 0.06、降温 0.03 | 已做 | `C/Heat.java:9-10`；`HeatTest.coolingIsSlowerThanHeating` |
| 目标温度 = 火温 + 烟囱 + 鼓风，熄火 293 K | 已做 | `C/Heat.java:73-80` |
| 木柴 40 秒 / 1150 K / +100 K | 已做 | `C/Heat.java:15`；燃烧时间没有断言 |
| 木炭 90 秒 / 1300 K / +250 K | 已做 | `C/Heat.java:16`；燃烧时间没有断言 |
| 烟囱每节 +40 K，最多三节，只对陶窑 | 已做 | `C/Heat.java:11-12`；`BE/KilnBlockEntity.java:36-45`；`HeatTest.firewoodNeedsThreeChimneySectionsForCrucibles` |
| 烟囱是砖块类方块 | 已做 | `D/tags/block/chimney.json` |
| 风箱一次 5 秒，最多 10 秒 | 已做 | `BE/CrucibleFurnaceBlockEntity.java:21-22,63-66` |
| 鼓风"只对坩埚炉有效" | 不同 | 任何 `forge.BlastTarget` 都接：锻炉、风口、砌筑炉窑（`J/block/BellowsBlock.java:63`）。陶窑仍不接 |
| 熔铜要木炭加鼓风 | 已做 | `HeatTest.copperMeltsOnlyWithCharcoalAndBlast`；`M2GameTests.smeltingCastingAndRefiningCopper` |
| 火色六档 | 已做 | `C/Heat.java:42-43`；`HeatTest.fireColorFollowsBlackBodyBands` |
| 没有温度计只显示火色 | 已做 | `J/knowledge/Descriptor.java:90-97` |
| 劈柴：斧右键去皮原木得 4 份，斧耗 1 | 已做 | `J/interaction/SurvivalInteractions.java:43,115-123`；`M2GameTests.axeSplitsDebarkedLogsIntoFirewood` |
| 刮刀去皮仍得木棍 | 已做 | `SurvivalInteractions.java:124-136`；`M0GameTests.scrapingCannotRepeatOnOneLog` |
| 柴堆：2×2 木柴，48 mol C | 已做 | `D/recipe/firewood_stack.json`；`P/CharcoalHeap.java:15` |
| 火把点燃 | 已做 | `J/block/FirewoodStackBlock.java:60-77` |
| 每 15 秒引燃相邻柴堆 | 已做 | `FirewoodStackBlock.java:111-117`；`M2GameTests.torchLightsStackAndFireSpreadsToNeighbours` |
| 不可燃的完整方块遮盖 | 已做 | `FirewoodStackBlock.java:86-94` |
| 柴堆互相算遮盖 | 已做 | `FirewoodStackBlock.java:89-91`；没有测试 |
| 8 步 × 15 秒成木炭堆 | 已做 | `P/CharcoalHeap.java:13-14` |
| O₂ 渗漏 2.25 mol，每个敞开面 +1.5 | 已做 | `P/CharcoalHeap.java:17-18`；`CharcoalHeapTest.oxygenBurnsOneCarbonWhetherWoodOrChar` |
| 敞开 0/1/2 面出炭 3/1/0 | 已做 | `CharcoalHeapTest.sealedHeapYieldsThreePieces`、`everyOpenFaceCostsCharcoal` |
| 夹砂陶泥、坩埚坯、范坯、陶窑配方 | 已做 | `D/recipe/{tempered_clay,raw_crucible,mold_blank,kiln}.json`；`M2GameTests.m2RecipesAreUniqueAndHandCraftable` |
| 压范：另一只手持样板，不消耗 | 已做 | `J/item/MoldBlankItem.java:21-33`；`M2GameTests.patternsPressMoldsWithoutBeingConsumed` |
| 六种样板与用铜量 10/10/10/20/30/30 | 已做 | `J/TRTRItems.java:147-152,239-245`；整张表没有断言 |
| 铜工具也可以当样板 | 已做 | `TRTRItems.java:246`；没有测试 |
| 陶范浇 8 次 | 已做 | `TRTRItems.java:154,169`；测试只查第一次 |
| 陶窑四格、每格 16、燃料 16 | 已做 | `BE/KilnBlockEntity.java:23-24,78` |
| 装、加燃料、点火、取出（先取成品）、看火色 | 已做 | `J/block/KilnBlock.java:80-135` |
| 每秒求解，保温 30 秒，降温清零 | 已做 | `KilnBlockEntity.java:53-63`；`P/KilnRules.java:10` |
| 黏土球、陶范坯 ≥ 1050 K | 已做 | `J/crafting/KilnRecipes.java:75-81`；`OreAndKilnTest.ceramicStagesFollowKilnTemperature` |
| 坩埚坯 ≥ 1250 K | 已做 | `KilnRecipes.java:82-84` |
| 硫化铜碎矿 ≥ 900 K 焙烧 | 不同 | Cu₂S 焙烧有 900～1400 K 的窗口（`C/TRTRReactions.java:97-102`）；木炭加三节烟囱 1420 K，热窑里投进去的硫化矿不焙烧 |
| 孔雀石 ≥ 620 K 分解 | 已做 | `TRTRReactions.java:89-94`；`OreAndKilnTest.malachiteCalcinesWellBelowBrickTemperature` |
| 铜工具头 ≥ 700 K 退火 | 已做 | `KilnRecipes.java:95-100`；`M2GameTests.kilnRoastsOreAnnealsHeadsAndDropsContents` |
| 坩埚两条路 1270 K、1300 K | 已做 | `M2GameTests.firewoodKilnNeedsAChimneyForCrucibles` |
| 孔雀石浅、有绿色转石 | 已做 | `scripts/generate_x_geology_data.py:172-185` |
| 孔雀石软、辉铜矿硬 | 已做 | `J/mining/RockHardness.java:37,55` |
| 孔雀石三个品位的成分 | 已做 | `P/Ores.java:17-23` |
| 粗铜矿 4 Cu₂S、1.5 FeS、10 SiO₂ | 不同 | 另带 Ag 0.03、Au 0.002、Pt 0.002，贫富品位 Cu₂S ×0.6/×1.4（`J/latechem/LateChemModule.java:118`；`P/geo/OreType.java:20-21`） |
| 碎矿：石锤 + 矿块，成分不变，锤耗 1 | 已做 | `J/item/HammerItem.java:46-50`；`M2GameTests.hammerCrushesAndSieveWashesOnlyAtWater` |
| 整块矿放不进坩埚 | 部分 | 含方铅矿、密陀僧、银的通用矿块可以直接装（`J/leadsilver/LeadSilverModule.java:152-155`，013 状态里写明） |
| 石锤配方，耐久 120 | 已做 | `D/recipe/stone_hammer.json`；`TRTRItems.java:100` |
| 淘洗：对着水，筛耗 1 | 已做 | `J/item/SieveItem.java:36-58` |
| 密度 3.5 为界，保留 95% / 15% | 已做 | `P/OreDressing.java:12-14`；`OreAndKilnTest.washingKeepsHeavyMineralsAndShedsQuartz` |
| 矿物密度 | 已做 | `C/TRTRSubstances.java:36-49` |
| 精矿不能再洗 | 不同 | 筛子不收（`SieveItem.java:39`）；后来的淘金盘收（`J/dressing/PanItem.java:38`） |
| 筛子配方，耐久 64 | 已做 | `D/recipe/sieve.json`；`TRTRItems.java:102` |
| 坩埚炉配方，容量 160 mol | 已做 | `P/Crucible.java:18`；`CrucibleTest.capacityIsEnforced` |
| 风箱配方，出风口朝炉子 | 已做 | `BellowsBlock.java:46-63` |
| 侧面加燃料（16 份），任意面点火 | 已做 | `J/block/CrucibleFurnaceBlock.java:121-127,158-164` |
| 顶面开盖装料，每次一件 | 已做 | `CrucibleFurnaceBlock.java:165-179` |
| 空手：顶面开合盖，侧面看炉况 | 已做 | `CrucibleFurnaceBlock.java:190-201` |
| 锹从顶面扒渣，未熔化时清空 | 不同 | 任意面都行（`CrucibleFurnaceBlock.java:145-157`） |
| 任意面开盖用陶范浇铸 | 已做 | `CrucibleFurnaceBlock.java:128-144` |
| 同一块木炭：侧面是燃料，顶面是还原剂 | 已做 | `M2GameTests.smeltingCastingAndRefiningCopper` |
| 每秒求解的次序，开盖 0.15 mol O₂ | 已做 | `P/FurnaceModel.java`（`step`、`react`） |
| 夺炭、夺氧的优先级 | 已做 | `TRTRReactions.java:172-177`；`BronzeSmeltingTest.insertedReactionsKeepTheThermodynamicOrder` |
| 5 : 2 得铜 40 mol，余 7.5 mol CuO | 已做 | `CrucibleTest.shortCarbonGivesPureCopperButLeavesOxideInTheSlag` |
| 2 : 1 得铜 19 mol，含铁约 3.4% | 已做 | `CrucibleTest.twoConcentratesPerCharcoalGivesFullYieldWithALittleIron` |
| 吹 3～5 秒 | 已做 | `CrucibleTest.blowingRemovesIronBeforeCopper`（容许 2～6 秒） |
| 炉况从"略显灰暗"到"色泽红亮" | 不同 | 3.4% 的铁超过 3% 的线，起点是"含铁偏高，质脆"（`C/MaterialProperties.java:77-83`） |
| 吹过头每秒烧 0.6 mol 铜，补炭还原 | 已做 | `CrucibleTest.overblowingBurnsCopperAndCharcoalBringsItBack` |
| 每 mol 渣裹 0.1 mol 金属，炉渣可回炉 | 已做 | `P/Crucible.java:20,99-101`；`CrucibleTest.slagIsRechargeable` |
| 不淘洗损失大 | 已做 | `CrucibleTest.unwashedOreLosesFarMoreCopperToSlag` |
| 到液相线且金属够才能浇，陶范耗 1 | 已做 | `P/Crucible.java:103-117` |
| 液相线 1358 K，铁每 1% +3 K，超 3% 每 1% +25 K | 已做 | `MaterialProperties.java:62-65`；`MaterialPropertiesTest.liquidusRisesSlowlyThenSteeply` |
| 铜 ≥ 98% 得原版铜锭，否则粗铜 | 不同 | 线是对的；含贵金属 ≥ 0.001 mol 的锭带成分组件，不与素锭堆叠（`LateChemModule.java:103-105`）。其余的锭不带成分，读回来是纯铜 |
| 其他范得工具头，成分保留 | 已做 | `CrucibleFurnaceBlockEntity.java:129` |
| 冷锻 +1，锤耗 1 | 已做 | `HammerItem.java:52-66`；`M2GameTests.coldWorkingHardensThenCracks` |
| 硬度、冷锻上限公式 | 已做 | `MaterialProperties.java:33-42`；`MaterialPropertiesTest` |
| 韧性、耐久（180，锄刀 0.8）公式 | 已做 | `MaterialProperties.java:45-54` |
| 速度 5.0 × (1 + 0.1 × (H − 4)) | 已做 | `MaterialProperties.java:57-59`；`J/mining/MiningHooks.java:34-39` |
| 过上限再锤开裂成粗铜 | 已做 | `HammerItem.java:54-58` |
| 组装配方，成分随工具头，耐久写入 | 已做 | `J/crafting/ToolAssemblyRecipe.java:46-56` |
| 铜镐采石头不如粗石镐 | 已做 | `RockHardness.java:35`；`J/mining/HardnessModel.java:16-28` |
| "耐久 180 对 45～55" | 不同 | 锄、刀是 144（正文自己的 0.8 系数） |
| 回炉 1 − 0.2 × 磨损，返还木柄 | 已做 | `CrucibleFurnaceBlockEntity.java:23,97-104`；`M2GameTests.wornCopperToolsGoBackIntoTheCrucible` |
| 砂锡：筛子对着沙砾河床上的水，筛耗 1 | 已做 | 青铜模块先接淘洗的点击（第二部分"砂锡淘不到"） |
| 河床在水下 3 格内或水平相邻 | 已做 | `BronzeInteractions.java:55,132-149`；`D/tags/block/placer_bed.json` |
| 锡矿下游 200 格内才有，越近越多 | 不同 | 范围和衰减对；正下方的矿床也给 30%（`J/integration/CrossModuleLinks.java:37-58`） |
| 紧挨矿床每百筛两三份 | 已做 | `IntegrationGameTests.panningFollowsTheDepositsUpstream` |
| 别的重矿物出精矿，偶有砂铂 | 已做 | `CrossModuleLinks.java:41-55` |
| 一份砂锡 5 mol SnO₂ | 已做 | `P/BronzeSmelting.java:22` |
| SnO₂ + 2C，1200 K，不鼓风 | 已做 | `C/BronzeReactions.java:12-17`；`BronzeGameTests.tinSmeltsAndAlloysWithCopperIntoBronzeTools` |
| 锡锭（≥ 98%），锡料从炉口装 | 已做 | `J/bronze/BronzeModule.java:87-88,122-125` |
| 夺炭、夺氧次序（含锡、砷） | 已做 | `P/BronzeSmelting.java:83-91` |
| 青铜：锡 ≥ 5% 取 320 / 5.5 / 5.5，名称、青铜锭 | 已做 | `C/CopperAlloy.java:13-17,36-38` |
| 青铜表：硬度增量、冷锻上限、韧性 | 已做 | `CopperAlloyTest.bronzeTableFromTheSpec`、`highTinShrinksTheColdWorkLimit` |
| 液相线每 1% 锡 −8 K | 已做 | `CopperAlloy.java:130-136` |
| 断口描述 | 已做 | `CopperAlloyTest.appearanceFollowsTheFractureTable` |
| 22% 钟青铜"可铸钟" | 已做 | 失蜡法铸钟（第二部分） |
| 砷黝铜矿成分，硬度 4.0 | 已做 | `P/BronzeSmelting.java:47-52`；`BronzeModule.java:77` |
| 生成在 Y 8～44 的散点矿囊 | 不同 | 已换成矿床生成器：铜矿脉的氧化带（`generate_x_geology_data.py:181-182`） |
| 焙烧方程式，八分之一的砷留下 | 已做 | `BronzeReactions.java:30-37`；`BronzeSmeltingTest.roastingTennantiteDrivesOffMostOfTheArsenic` |
| 毒烟 4 格、每秒 5 秒中毒，三节烟囱免 | 已做 | `BronzeInteractions.java:52-53,205-247`；`BronzeGameTests.tennantiteOreIsMinedCrushedAndRoastedWithPoisonousFumes` |
| 砷酸铜 ≥ 1000 K 还原，含砷 4% / 约 3% | 已做 | `BronzeSmeltingTest.residualArsenicStaysInTheCopperAndHardensIt` |
| 砷每 1% +0.10，−10 K，"色泽银灰" | 已做 | `CopperAlloyTest.copperBaseHardnessTable` |
| 吹炼除砷 | 已做 | `BronzeSmeltingTest.blowingTakesTheArsenicOutAgain`（只有规则测试） |
| 火烧法：岩面旁点燃柴堆或木柴 | 已做 | 木柴蹲下对地面放成一抱，点着一份烧 40 秒，烤旁边的岩面（`LifeFinal.FirewoodPileBlock`） |
| 60 秒内升到 700 K 以上 | 已做 | `P/FireSetting.java:10-11`；`RockBreakRulesTest.fireHeatsFourPercentTowards900AndCoolsOnePercent` |
| 受热的方块显示发红裂纹 | 已做 | 温度分档同步到客户端，裸露面叠一层发光裂纹（`J/rockbreak/RockGlowClient.java`） |
| 泼水淬冷（桶、陶罐、水流） | 已做 | `J/rockbreak/RockBreakEvents.java:137-147` |
| 脉冲随温差和岩石硬度增大 | 不同 | 随温差增大，随硬度的平方减小（`P/FireSetting.java:50-61`） |
| 石头两次，花岗岩和深板岩三次 | 已做 | `RockBreakGameTests.fireSettingAndQuenchBreakStoneInTwoCyclesAndGraniteInThree` |
| 矿石碎为矿块 | 已做 | 砷黝铜矿等进了 `natural_rock`、`ore_rock` 标签（第二部分） |
| 水汽伤人 | 已做 | `RockBreak.java:409,420-427`；没有测试 |
| 封闭巷道里积累 CO | 已做 | `J/mineworks/MineAtmosphere.java:228-232`；`P/MineAir.java:105-110` |
| 陶罐：配方、1050 K、堆 16 | 已做 | `BronzeModule.java:60-61,165-176` |
| 250 mB，灌水不耗水源，有水不堆叠，水量条 | 已做 | `J/bronze/JarItem.java:30,74-139`；`BronzeGameTests.jarIsFiredFilledAndPouredWithoutPlacingWater` |
| 泼水灭火，不放水方块 | 已做 | `JarItem.java:54-67` |
| `pourWater`、`registerPourListener` | 已做 | `JarItem.java:46,54` |
| 陶罐接柴堆焦油 | 已做 | 空罐点火前塞进柴堆，封得严（出满 3 块炭）的一窑得一罐木焦油，否则罐子还回来（`J/block/FirewoodStackBlock.java:80-92,143-147`）；收尾轮核对过，没有缺口 |
| 储盐水 | 已做 | 陶罐对着海灌的是海水（第二部分） |
| 素陶渗水 | 部分 | 放下后每分钟渗 1%（`P/Corrosion.java:26`）。背在身上的不渗：要每刻改写背包里的物品，玩家得到的只是麻烦，不做 |
| 上釉 | 已做 | 陶罐 + 草木灰，1250 K（`J/fluid/FluidModule.java:104,148-156`） |
| 物品与方块清单 | 已做 | `TRTRItems.java`、`J/TRTRBlocks.java:46-79`、`BronzeModule.java:53-66` |
| 先烧木炭再烧木柴；扒渣不多倒金属 | 已做 | `P/FurnaceModel.java`；`P/Crucible.java:103-105` |
| （011 的要求）陶窑、坩埚炉烧木柴出草木灰 | 已做 | 见第二部分"陶窑、坩埚炉出草木灰" |

012 状态小节过时的地方：火烧法和岩石损伤（258、296、321、349 行）早已由破岩模块实现；陶罐储盐水、渗水、上釉（310、322 行）已有；炉况提示按含锡量写（326 行）；青铜、砷铜有自己的贴图（326 行）；矿脉生成已不是临时散点（289、346 行）；成分数值已由仪器解锁（351 行）。"每张参考值表都有断言"（351 行）说多了：燃烧时间和整张用铜量表没有断言。

### 013 炉体耐温、M3a 石灰与玻璃

| 规格 | 状态 | 证据 |
|---|---|---|
| 从 M3 起炉温上限看炉体 | 部分 | 只有扫描砌筑的炉窑有耐温（`P/FurnaceParams.java:118-124`）。陶窑、坩埚炉是单方块，火最高 1550 K，烧不坏自己 |
| 超温每秒按幅度损耗 | 已做 | `P/FurnaceModel.java:256-258`；`FurnaceModelTest.liningWearsByTheOvershootAndFailsWhenSpent` |
| 耗尽后碎一块壁，炉料洒出 | 已做 | `J/multiblock/MultiblockCoreBlockEntity.java:105-134`；`LimeGameTests.refractoryBrickNeedsBellowsAndWearsARedBrickKiln` |
| 夯土散石 1350、红砖 1500、耐火砖 1850 K | 已做 | `J/multiblock/RefractoryTier.java:6-10`；`D/tags/block/refractory/tier_1..3.json` |
| 硅砖 2000 K | 已做 | `RefractoryTier.java:12`；`J/ironworks/IronworksModule.java:137` |
| 硅砖 = 石英 + 2% 石灰 | 不同 | 3 石英 + 1 石灰膏出 4 块，1700 K 烧成（`D/recipe/raw_silica_brick.json`） |
| 白云石砖 2100 K，碱性 | 已做 | `D/tags/block/refractory/tier_5.json`、`lining/basic.json` |
| 镁砖 | 已做 | 苦卤加熟石灰沉氢氧化镁，烧成镁砂，配黏土压坯，1700 K 烧成；2100 K 碱性炉衬（`J/lime/Magnesia.java`） |
| 酸碱性，相克的渣吃炉衬 | 已做 | `P/SlagChemistry.java:33-40`；`FurnaceModelTest.slagEatsALiningOfTheOppositeChemistry` |
| 炉衬决定 M4 脱磷路线 | 已做 | `J/ironworks/ConverterBlockEntity.java:242-244` |
| 煅烧 ≥ 1170 K | 已做 | `C/TRTRReactions.java:10-15`；`LimeRulesTest.limestoneBurnsToQuicklimeFrom1170K` |
| 煅烧 60 秒 | 不同 | 窑膛 60 秒；陶窑 30 秒也能烧石灰岩（`J/chemworks/ChemWorksModule.java`），留作没砌石灰窑时的小批量做法，一次至多 64 块 |
| 石灰窑：3 格高砖砌竖窑 | 不同 | "窑膛"核心 + 自由砌筑的竖井，至多 11×11×16（`J/lime/KilnHearthBlockEntity.java:41-43`） |
| 一层石灰岩一层木炭装料 | 已做 | 见第二部分"分层装料、底部出灰" |
| 底部出灰（连续） | 已做 | 见第二部分"分层装料、底部出灰" |
| 消化坑：地面挖坑放水 | 不同 | 是一个合成的方块，4 桶水、16 份（`J/lime/SlakingPitBlockEntity.java:18-19`） |
| 常温消化 | 已做 | `C/LimeChemistry.java:28-32`；`LimeRulesTest.slakingNeedsWaterMolForMolAndGivesOffHeat` |
| 放热 | 部分 | 放热表现为烫伤和冒汽；没有别的设备要这点热，不接 |
| 周围 2 格烫伤 | 已做 | `J/lime/Scald.java:23-26` |
| 陈伏 5 分钟 | 已做 | `LimeRulesTest.puttyAgesFiveMinutesFromTheLastCharge` |
| 未陈伏的石灰膏砌墙会爆裂 | 已做 | 没陈伏的石灰膏拌成生灰砂浆（`raw_lime_mortar`），勾缝后几分钟崩掉并烫人 |
| 生石灰淋雨落水自行消化 | 已做 | `J/lime/QuicklimeItem.java:23-29`；`LimeGameTests.quicklimeDroppedInWaterSlakes`（只测落水） |
| 背包里遇雨有概率烫伤 | 已做 | `QuicklimeItem.java:32-44`，每秒十分之一；没有测试 |
| 要用陶罐或桶装 | 已做 | 见第二部分"生石灰用陶缸装" |
| 砂浆 = 石灰膏 1 + 沙 3 | 已做 | `D/recipe/lime_mortar.json` |
| 砌砖 | 已做 | 对着砌好的砖勾缝（`J/lime/MortarItem.java:28-50`） |
| 10 分钟内硬化 | 已做 | 每次随机刻九分之一，期望约 614 秒（`J/lime/MortaredBlock.java:36-41`） |
| 吸 CO₂ 硬化 | 部分 | 规则在（`P/LimeRules.java:124-127`），方块只掷随机刻，不看周围的 CO₂：露天空气里总有，密闭处才有差别，玩家看不出来，不做 |
| 石灰浆 = 石灰膏 1 + 水 | 已做 | `D/recipe/limewash.json` |
| 石灰浆刷墙（白色方块变体） | 已做 | 见第二部分 |
| 石灰浆鞣皮脱毛 | 已做 | 见第二部分 |
| 石灰浆改土 | 已做 | 见第二部分 |
| 三合土 = 石灰膏 1 + 黏土 1 + 沙 2 | 已做 | `D/recipe/tabby.json` |
| 三合土夯实地面 | 部分 | 普通方块，可当一级炉壁。没有地面承重、泥泞这类机制，夯不夯没有差别，不做 |
| 三合土水池防渗 | 已做 | 原版的水不渗，防渗落在模组自己的池子上：中和池、尾矿池坐在三合土上清水快一半（`PondBlockEntity.lined`）；水渠见第二部分"灌渠" |
| 水硬石灰：含黏土 10～20% 的石灰岩 | 已做 | `LimeRulesTest.clayContentDecidesBetweenQuicklimeAndHydraulicLime` |
| 水下硬化 | 已做 | 见第二部分 |
| 水坝和码头 | 未做 | 原版的水不会冲垮方块，也没有水位、水压和船舶停靠的机制，造出来只是一堵墙 |
| 干砌漏风，烟囱加成减半 | 已做 | `FurnaceModelTest.dryLaidMasonryHalvesTheDraught` |
| 竖炉必须砂浆砌筑 | 已做 | `BloomeryGameTests.unmortaredOrMisbuiltShaftIsRefusedWithTheReason` |
| 石灰窑必须砂浆砌筑 | 不同 | 故意不要求，否则第一窑石灰无从烧起 |
| 耐火黏土产于煤层底板 | 部分 | 烟煤、褐煤底板有；无烟煤没有。烟煤遍地都有，补上不改变玩法，却要重过两个种子的矿床检查，不做 |
| 熟料：烧一遍再碾碎 | 已做 | `J/lime/LimeModule.java:206-214`；`J/lime/LimeEvents.java:46-67` |
| 耐火砖 = 黏土 2 + 熟料 2，≥ 1500 K | 已做 | `LimeRulesTest.refractoryBrickNeedsTheRedBrickLimit` |
| 第一窑在红砖窑里烧，窑折寿 | 已做 | `LimeGameTests.refractoryBrickNeedsBellowsAndWearsARedBrickKiln` |
| 钾玻璃 6:1:1，1500 K，绿 | 已做 | `GlassRulesTest.potashBatchMeltsToPotashLimeGlass`、`ironDecidesTheColour` |
| 森林玻璃"软" | 未做 | 玻璃方块没有硬度、软化的用处；钾玻璃与钠玻璃的差别已在炉温和配方上 |
| 钠钙玻璃 6:1:1，1550 K | 已做 | 见第二部分 |
| 铅玻璃 1350 K | 已做 | 见第二部分 |
| 铅玻璃折射率高，做透镜 | 已做 | 放大镜的铅玻璃镜片看得出多少（第二部分"透镜"） |
| 硼硅玻璃 1850 K | 已做 | 见第二部分 |
| 不加石灰照常熔成吹成 | 已做 | `GlassRulesTest.wrongRecipesDoNotFailLoudly` |
| 水玻璃雨天消失 | 部分 | 只查玩家背包；窗玻璃丢了成分，不会溶。要给每块窗玻璃记成分，原版玻璃方块放不下，不做 |
| 铁含量决定绿、淡绿 | 已做 | `P/GlassRules.java:26-27,238` |
| MnO₂ 脱色，过量变紫 | 已做 | 见第二部分 |
| 草木灰淋洗得 K₂CO₃ | 已做 | `D/recipe/potash.json`；`FluidGameTests.woodAshIsLeachedAndBoiledDownToPotash` |
| 沙漠干盐湖有天然碱 | 已做 | 天然碱结壳矿点（`scripts/generate_x_geology_data.py` 的 `natron_lake`） |
| M4 工业纯碱 | 已做 | `trtr:soda_ash`（`ChemWorksModule.java:65`） |
| 吹管是铁管 | 不同 | 两锭铜 |
| 圆筒摊平法 | 已做 | `LimeGameTests.glassIsMeltedGatheredBlownAndAnnealed` |
| 按住吹、松开定形，时机决定壁厚 | 已做 | `GlassRulesTest.blowingTimeDecidesWallThicknessAndThicknessOnlyUses` |
| 厚薄影响耐用次数 | 部分 | 只决定放大镜的耐久（镜片次数 × 8）；其余玻璃器皿没有使用次数可减 |
| 退火 800 K，60 秒 | 已做 | `J/lime/AnnealingOvenBlockEntity.java:38-42` |
| 不退火随机炸裂 | 部分 | 只查玩家背包，每 5 秒 2%。放进箱子就不查：查全部容器太贵，玩家拿出来时照样会裂 |
| 窗玻璃、瓶、烧瓶、导管 | 已做 | 都有用途（接汞、试剂、水位计） |
| 整块的玻璃方块 | 已做 | 见第二部分 |
| 曲颈甑 | 已做 | 做蒸馏釜（第二部分） |
| 透镜 | 已做 | 放大镜、望远镜、压力表（第二部分） |
| 透镜 → 望远镜、放大镜看矿物 | 已做 | 见第二部分 |
| 灯罩 | 已做 | 做白炽灯（第二部分） |
| 上釉后不渗水、耐弱酸 | 部分 | 流体模块的釉陶罐是这样；陶缸只装石灰和油封的肉，不装液体，釉只看铅、盐 |
| 灰釉 = 草木灰 + 黏土，1500 K | 已做 | `D/recipe/ash_glaze.json`；`LimeRulesTest.glazesMatureAtTheirOwnTemperatures` |
| 铅釉 = PbO + 石英，1150 K | 已做 | 密陀僧（第二部分） |
| 铅釉盛酸性食物铅中毒 | 已做 | 铅釉缸油封的肉吃一罐铅负荷 +15（第二部分） |
| 盐釉：窑内投食盐，1500 K | 已做 | 窑到 1500 K 时手拿盐右键窑膛；合成格里也能给坯挂盐，标签 `trtr:glaze/salt` 有食盐 |
| 盐釉放出 HCl，窑周围植物枯死 | 已做 | 见第二部分 |
| 清单：石灰、耐火、玻璃、三种方块 | 已做 | `LimeModule.java:53-152`；"玻璃料块"是吹管上的组件 |

013 M3a 状态小节过时的地方：硅砖、白云石砖方块已有（396 行）；石灰岩是岩性，耐火黏土是煤层底板，只剩泥灰岩是临时团块（397 行）；草木灰也出自烤炉和篝火（405 行）；纯碱已有来源（406 行）；铁管已有，吹管配方没改（409 行）；瓶、烧瓶、导管、透镜、圆筒已有用途（411 行）；铅和盐都有了来源，标签仍空（412 行）；"M3b～M3d 未实现"（416 行）与紧接着的三节相矛盾。

### 013 M3b 块炼铁、M3c 钢与水力

| 规格 | 状态 | 证据 |
|---|---|---|
| 五条反应及温度 | 已做 | `C/IronChemistry.java:66-110`；`BloomeryRulesTest.everyReactionConservesAtomsAndSubstancesAreRegistered` |
| 每 mol SiO₂ 带走 2 mol 铁；石灰顶替 | 已做 | `BloomeryRulesTest.slagTakesTwoIronForEverySilica`、`limeFluxRaisesRecoveryAndUnroastedOreLowersIt` |
| 内膛 1×1，高 3～5 | 不同 | 上限 6 格（`P/BloomeryRules.java:22-23`） |
| 砖或耐火砖加砂浆 | 已做 | `J/bloomery/BloomeryBlockEntity.java:75` |
| 风口对侧留出渣口 | 部分 | 部件都有；任何一面炉缸壁都行。强求相对只会让已砌好的炉子失效，不做 |
| 每层 1 炭 + 1 矿 | 不同 | 每层至多 2 炭、2 矿、2 熔剂（`BloomeryRules.java:25-27`） |
| 每格高 4 层；20 秒一层 | 已做 | `BloomeryRulesTest.burdenDescendsOneLayerEveryTwentySecondsUnderBlastOnly` |
| 风口 1550 K，每只风箱 +50，上限 1700；炉身每格 −250 | 已做 | `BloomeryRulesTest.tuyereAndShaftTemperatures` |
| 回收率 35 / 50 / 60%，逐层求解 | 已做 | `BloomeryRulesTest.recoveryRisesWithShaftHeightAsInTheReferenceTable`；`BloomeryGameTests.tallerShaftRecoversMoreIron` |
| 炭矿比的四种结果 | 已做 | `BloomeryRulesTest.charcoalToOreRatioGivesTheFourOutcomes`；`BloomeryGameTests.overFuelledHotRunGivesPigIronThatTheForgeRefuses` |
| 点火预热 60 秒 | 已做 | 见第二部分 |
| 手拉风箱 5 秒；不放渣堵风口；拆炉门取坯 | 已做 | `BloomeryGameTests.untappedSlagChokesTheTuyereAndFreezes` |
| 水力风箱接风口 | 已做 | `J/bloomery/TuyereBlockEntity.java:14`；没有用真的水力风箱方块测 |
| 沼铁矿：含磷、铲子可采、冷脆 | 已做 | `BloomeryRulesTest.bogIronMakesPhosphoricIronUnlessLimed` |
| 沼铁矿每个游戏年长回来 | 已做 | `J/geology/BogIronRegrowth.java`：挖掉的结壳，原地还潮湿就长回来 |
| 赤铁矿、磁铁矿（要焙烧）、菱铁矿、铁帽 | 已做 | `P/geo/OreType.java:26-31` |
| 磁铁矿：罗盘指向它 | 已做 | `J/geology/GeologyClient.java:32-47` |
| 含锰菱铁矿天然出钢 | 已做 | 见第二部分 |
| 焙烧 900 K | 不同 | 850 K（`BloomeryRules.java:319`） |
| 不焙烧降 15 个百分点 | 不同 | 4、5 格炉约 15 个百分点，3 格炉 4.7：是料柱求解的结果，改它要重调整张参考表 |
| 锻炉、石砧（每 50 锤可能开裂）、铁砧 | 已做 | `P/Forging.java:27-28`；开裂只有规则测试 |
| 锻锤，石锤 3 倍耗损；铁钳、木钳 | 已做 | `ForgeGameTests.pickaxeHeadIsForgedThroughItsTargetStateAndAssembled` |
| 离火每秒冷却 3% | 已做 | `ForgingTest.pieceCoolsThreePercentASecondTowardsAmbient` |
| 熟铁焊合 1500～1650 K | 不同 | 从 1500 K 焊到过烧的 1700 K，没有单独的上限（`P/ForgeHeat.java`） |
| 其余温区（熟铁、高碳钢） | 已做 | `ForgingTest.temperatureWindowsOfWroughtIron`、`temperatureWindowsOfHighCarbonSteel` |
| 过冷硬化、过限开裂；过烧 | 已做 | `ForgeGameTests.coldStrikingHardensThenCracks`、`overheatingBurnsThePiece` |
| 焊合、过烧时冒火星 | 已做 | 见第二部分；玩家在焊合温度下锤、浇铸时还会被溅出的金属烫着，皮围裙挡住（`L/Protection.hotWork`） |
| 四种锤法 | 已做 | `J/forge/ForgeAnvilBlock.java:93-100` |
| 到达目标状态即成形 | 不同 | 要蹲下再敲一锤定形（013 状态里写明） |
| 密实化：30%，折叠减半，< 2% 成条 | 已做 | `ForgingTest.slagExpulsion`；`ForgeGameTests.bloomIsHeatedWithBlastAndConsolidatedIntoBars` |
| 成品表九行 | 已做 | `ForgingTest.productTable` |
| 链环 | 已做 | 3 份链环合 3 条锁链（第二部分） |
| 熟铁硬度 4.5 / 5.0，耐久 350 | 已做 | `IronPropertiesTest.hardnessTableOfDoc017` |
| 采铁矿（5.5）稍慢 | 不同 | 按采掘公式只有约 3% 的速度（`J/mining/HardnessModel.java:16-33`，采掘模块） |
| 锯、锉、凿有用途 | 已做 | 见第二部分 |
| 渗碳：木炭粉、骨粉、陶盒泥封 | 不同 | 收整块木炭，不收木炭粉；泥封有，窑温过 1450 K 开裂漏气（`Carburising.sealHolds`） |
| 1200 K 保温，渗层随 √t，渗碳表，骨粉减 30% | 已做 | `CarburisingTest.carburisingTable`、`boneMealCutsTheTimeByThirtyPercent` |
| 盒子漏气则炭烧光、工件氧化 | 已做 | 见第二部分 |
| 奥氏体化 ≥ 1050 K | 已做 | `ForgeHeat.java:17` |
| 可用磁铁试：失磁即到温 | 已做 | 见第二部分 |
| 淬火介质表 | 已做 | `IronPropertiesTest.quenchMediaTable`；盐水、淬裂只有规则测试 |
| 回火色表 | 已做 | `IronPropertiesTest.temperColourTable` |
| 0.8% 碳紫回火 6.5 | 不同 | 7.06，即 017 表里的 7.1（013 状态里写明） |
| 合金元素的硬度项 | 已做 | 见第二部分 |
| 下击、上击水轮的功率 | 已做 | `PowerGameTests.overshotWheelDrivesBellowsThroughAShaftLine` |
| 水轮直径 3、3～5 | 不同 | 单格方块，模型画得大（动力模块） |
| 木轴每格 1%；木齿轮 | 不同 | 齿轮箱 3%（动力模块） |
| 凸轮轴带锤和风箱 | 已做 | `PowerGameTests.tripHammerCrushesOreKeepingItsComposition` |
| 水力风箱 150 W | 已做 | 见第二部分 |
| 水力锻锤 300 W，每秒 1 锤 | 已做 | 同上测试，只锤矿块 |
| 自动锤击砧上工件 | 已做 | 见第二部分 |
| 渣一次挤出 45% | 已做 | 见第二部分 |
| 捣矿机、水力锯、磨的功率与产能 | 已做 | `PowerGameTests.stampMillMillstoneAndFlywheel`、`sawYieldsSixPlanksPerLog` |
| 磨：谷物成粉 | 已做 | 见第二部分"水磨" |
| 磨：矿物、熟料、骨成粉 | 已做 | 骨、砾石、水泥料、熟料、石膏、炉渣、钒渣、岩盐（`ChemWorksModule`、`J/life/Provisions.java`） |
| 链泵每 8 格 200 W | 已做 | `PowerGameTests.chainPumpLiftsWaterAgainstItsHead` |
| 提水轮 | 未做 | 链泵已经是用轴提水的机器，再加一种只是换个外形 |
| 冬季封冻水轮停转 | 已做 | `CompatWorldGameTests.waterWheelAndWindmillAskTheClimate` |
| 木工台由铁锯、刨、凿解锁 | 不同 | 两块木板加两根原木（动力模块） |
| 桶 = 桶板 + 铁箍，不渗漏的大容器 | 部分 | 能装液体的大桶在流体模块，不用桶板铁箍；木工台做的桶是中间件。合并两条配方会动动力、流体两处的进度，不做 |

013 锻造、块炼小节过时的地方："块炼炉尚未实现"（329 行）；凿已有用途（341 行）；水力锻锤方块已有，只差接砧（346 行）；合金硬度项已接了一半（347 行）；风箱已直接认 `BlastTarget`（380 行）；磁铁矿的磁性已做（456 行）。

### 013 M3d 铅银锌与支线

| 规格 | 状态 | 证据 |
|---|---|---|
| 方铅矿产于石灰岩，软、重 | 已做 | `D/trtr/deposit/mvt_lead_zinc.json` |
| 淘洗回收率 97% | 不同 | 淘金盘、摇床 0.97；筛子 0.95（`P/OreDressing.java:13`）：筛子粗，留着差别才有理由换淘金盘 |
| 三条铅反应及温度 | 已做 | `LeadSilverRulesTest.galenaRoastsOnlyInItsWindow`、`panRoastsAndReducesGalenaOverACampfire`、`crucibleReducesLithargeAndRunsTheRoastReaction` |
| 篝火就能熔铅 | 已做 | `LeadSilverGameTests.galenaRoastsAndSmeltsToLeadInAPanOverACampfire` |
| 用途：铅板、铅管、蓄电池 | 已做 | `D/recipe/{lead_chamber,lead_pipe,lead_acid_battery}.json` |
| 用途：焊料、铅玻璃、铅釉、配重 | 已做 | 焊料焊铅管、焊罐头；铅玻璃、铅釉用密陀僧（第二部分） |
| 铅烟：3 格内且无烟囱 | 已做 | 见第二部分 |
| 铅釉陶、铅管饮水累积铅负荷 | 已做 | 铅釉缸的食物；玻璃瓶从铅槽、接着铅管的容器里灌的水（`J/leadsilver/LeadWater.java`） |
| 到阈值变慢，缓慢消退，不致死 | 已做 | `LeadSilverGameTests.leadFumesBuildUpWithoutAChimneyAndNotWithOne` |
| 方铅矿含银 0.1～0.5% | 已做 | `LeadSilverRulesTest.silverYieldOfEveryGalenaGradeIsWithinTheDocumentedRange` |
| 骨灰压灰皿；1200 K 鼓风 | 不同 | 1170 K（016 的反应条件） |
| PbO 被吸走，闪光，银扣，灰皿回炉 | 已做 | `LeadSilverGameTests.cupellationLeavesASilverButtonAndTheCupelGivesTheLeadBack` |
| 金银不氧化 | 已做 | 见第二部分 |
| 铜里的银：熔析 | 已做 | `LeadSilverGameTests.panAlloysSolderAndSweatsSilverBearingLeadOutOfCopper` |
| 银的用途：货币、镜子、焊料、硝酸银、电触点 | 部分 | 焊料、硝酸银（银溶于硝酸，镀银和银镜都用它）、银镜（`J/mineworks/SunMirrorBlock.java`，把日光引进巷道）、精级天平的砝码（`J/knowledge/InstrumentRecipe.java:59`）。银币、金币做了：币范浇坩埚里化开的任何币材，币值按各自的锭算（`SettlerModule.init`、`CoinItem.metal`） |
| 渗锌法 1200 K，上限 28% | 不同 | 1220 K（016）；`LeadSilverGameTests.cementationBrassTopsOutAt28PercentZinc` |
| 下行蒸馏回收 60% | 已做 | `LeadSilverGameTests.retortDistilsZincAtSixtyPercent` |
| 黄铜做仪器、阀门、轴瓦、管件 | 已做 | 见第二部分 |
| 朱砂焙烧得汞，汞负荷手抖 | 已做 | `LeadSilverGameTests.cinnabarDistilsIntoAFlaskOfMercuryAndTheLeakShakesTheHand` |
| 温度计、气压计 | 已做 | 知识模块的仪器配方与气压计（`J/knowledge/InstrumentRecipe.java`、`BarometerItem.java`） |
| 汞齐法提金银 | 已做 | 见第二部分 |
| 硝田、黑火药 | 已做 | `ChemWorksGameTests.nitreBedLeachesToSaltpeterAndBlackPowder`；配比按物品量约 73/7/19（化工模块） |
| 硫：火山口自然硫 | 已做 | 见第二部分 |
| 硫：黄铁矿升华；绿矾油 | 已做 | `LeadSilverGameTests.pyriteWeathersToVitriolWhichDistilsToAcidAndSublimesSulfur` |
| 胆水炼铜 | 已做 | `LeadSilverGameTests.blueVitriolWaterGivesUpItsCopperToScrapIron`；胆矾来自风化床，不是矿坑水 |
| 明矾：明矾石焙烧淋洗 | 已做 | 明矾石矿点（`alunite_zone`）焙烧、水浸、结晶 |
| 盐：海水日晒、卤水熬煮 | 已做 | 陶釜熬海水；岩盐在手磨、水磨上碾成盐，一块 4 份（`J/life/Provisions.java`） |
| 清单 | 已做 | 粗硝是通用晶体；明矾无来源 |

leadsilver 状态小节仍然准确。

### 017 材料属性

017 没有状态小节。共核对 134 条：已做 70，部分 33，不同 15，未做 16。属于本轮模块的列在下面；其余的归属写在最后一栏，本轮不动。

| 规格 | 状态 | 证据 / 归属 |
|---|---|---|
| 三个数据组件 | 已做 | `J/TRTRComponents.java:17-24`；`J/forge/ForgeComponents.java:104-106`。"正火"不单独记录 |
| 成分在浇铸时写入 | 不同 | ≥ 98% 的铜浇出来是不带成分的原版铜锭（`BE/CrucibleFurnaceBlockEntity.cast`）：带成分的锭不与原版铜锭堆叠，电气、移民模块都按原版铜锭算 |
| 耐久在组装时写入 | 已做 | `J/crafting/ToolAssemblyRecipe.java:52`；`J/forge/IronToolAssemblyRecipe.java:41` |
| 速度、攻击在组装时写入 | 不同 | 速度每次挖掘时现算；攻击按物品固定 |
| 取整到 0.001 mol | 已做 | `J/component/Composition.java:29-38` |
| 常数存放在 `data/trtr/trtr/material/*.json` | 未做 | 都是代码常量（023 也这样写）。改成数据玩家看不见差别，脚本接口已能登记自己的合金 |
| 铜基硬度公式与表 | 已做 | `CopperAlloyTest.copperBaseHardnessTable`、`arsenicAndZincContributionsAreCapped` |
| 铁基硬度公式与表 | 已做 | `IronPropertiesTest.hardnessTableOfDoc017`（表面渗碳一行按公式是 6.1，表里写 6.0） |
| 生铁 5.5 不能做刃 | 部分 | 锻炉不收生铁，自然做不出刃；常数没有用到 |
| Mn 1% +0.2，抵消硫 | 已做 | `C/AlloySteel.java` 的 `hardnessBonus`；不到 1% 按比例加 |
| Mn 13% 冲击硬化 | 已做 | 颚式破碎机可换的颚板：寿命按 `AlloySteel.impactHardness` 算，高锰钢约是低碳钢的八倍（`P/JawPlates.java`、`LastGapsGameTests`） |
| Cr 1% 油淬不裂；Ni 3% 韧性 | 已做 | `IntegrationGameTests.alloySteelIngotsForgeIntoToolsAndCutters` |
| Cr ≥ 13% 不锈 | 已做 | 不锈钢罐 `stainless_tank`，16000 mB，八份 Cr ≥ 13% 的钢合成，按耐蚀表不锈钢一行（`LastGapsGameTests`） |
| W 18% 红硬性、刀具 ×3 | 已做 | 见第二部分 |
| V 1% | 已做 | 五氧化二钒加铝粉进铝热罐出钒，流进钢包（`thermite_vanadium`，`LastGapsGameTests`） |
| 手、木、粗石、燧石 | 已做 | `J/mining/RockHardness.java:33-42` |
| 碳化硅磨料 9.5 | 已做 | 电阻炉出碳化硅（电气模块 `carborundum`） |
| 韧性范围、铜基公式（含铅项） | 已做 | `CopperAlloyTest.toughnessPenalties` |
| 铁基韧性公式 | 已做 | `IronPropertiesTest.toughnessFormula` |
| 冷脆只在寒冷处；含磷高的铁断裂 | 已做 | 断裂概率只看磷：不含磷的钢天再冷也不会断（`ForgeEvents.onColdBreak`） |
| 热脆表现为锻裂概率 | 已做 | `ForgeGameTests.blisterSteelIsFoldedEvenAndSulphurousIronCracksHot` |
| 工具数值公式 | 已做 | `C/CopperAlloy.java:117-124`；`C/IronProperties.java:207-214` |
| 材料族：铜、青铜、熟铁、钢 | 已做 | `CopperAlloyTest.bronzeFamilyNumbers` |
| 材料族：燧石 50 | 不同 | 斧、铲 55，刀、锄 45（M0） |
| 材料族：合金钢 1200 / 8.0 / 7.5 | 已做 | `J/forge/Workpieces.java` 的 `durability`、`miningSpeed` |
| 工具系数 | 已做 | `J/forge/ToolKind.java:26-60` |
| 铜液相线 | 已做 | `CopperAlloyTest.alloyingLowersTheLiquidus` |
| 铁液相线：C | 已做 | `AlloySteel.java:158-160` |
| 铁液相线：P 每 1% −30 K | 已做 | 见第二部分 |
| 铅锡共晶 | 已做 | `LeadSilverRulesTest.solderFollowsTheEutectic` |
| 铝 933 K，Cu 4% −15 K | 部分 | 熔点对；含铜的降低没有接。铝合金没有浇铸的件，降不降看不出来 |
| 电阻率公式与表 | 不同 | 系数对，百分数按质量算（电气模块）；坩埚铜的锭不带成分，拉线时按含铁 1% 算，相对电阻 7 |
| 耐蚀表 156 格、最高温 | 已做 | `MaterialCompatibilityTest.theWholeMatrixMatchesTheDocument`；玻璃、硼硅玻璃、铜、铂、石墨没有对应的容器（流体模块） |
| 铅"✓毒" | 已做 | 熔炼铅烟、铅釉缸的食物、铅管和铅槽里的水都累积铅负荷 |
| △ 每分钟 1 点，✗ 蚀穿 | 已做 | `FluidGameTests.acidEatsAnIronTankButNotAGlazedVat` |
| 耐火表：温度、酸碱 | 已做 | 见 013 炉体耐温；镁砖、碳砖、铬砖没有（钢铁模块） |
| 强度：多方块高度上限 | 未做 | 上限按设备定，不按材料；按材料算会让现有炉窑和塔的尺寸全部重定 |
| 结构材料与梁跨 | 已做 | 木支护 3 格、拱和钢支架 5 格、轧机轧的熟铁大梁 8 格、钢大梁 10 格、钢筋混凝土 12 格（`P/RoofStability.java`、`LastGapsGameTests`）；钢 10 格不是原先写的 16 格，好让钢筋混凝土仍是最长的一档 |
| 催化剂六种 | 部分 | 铂、铁触媒、Fe₃O₄、V₂O₅（怕不怕砷）已做；床温过界烧结、活性不可恢复（`P/Sintering.java`，`LastGapsGameTests`）；氯酸钾制氧、纯度上限没有 |
| 土器 1050 K 渗水 | 已做 | `OreAndKilnTest.ceramicStagesFollowKilnTemperature` |
| 硬陶 1250 K：坩埚、炊具 | 不同 | 坩埚 1250 K；陶釜、陶甑 1050 K，让木柴窑就烧得出炊具 |
| 炻器 1500 K | 已做 | 陶缸、流体模块的溶解缸和陶管都是先做坯，1500 K 烧成（`FluidModule.StonewareFiring`） |
| 瓷器 1650 K | 已做 | 瓷瓶坯用耐火黏土或高岭土加燧石，窑膛烧到 1650 K 成瓷（`ElectricModule.PORCELAIN_K`）。勾缝的耐火砖窑膛烧木炭加风箱到 1670 K 就够，不必等焦炭；`LimeGameTests.porcelainNeedsAPointedRefractoryKilnUnderBlast` |
| 抗热震：坩埚 20 次 | 已做 | 寿命记在坩埚炉上，不给物品加耐久，配方不受影响：炉温过 1000 K 再凉到 450 K 算一次，一直不熄火不磨损；第 20 次裂，拿新坩埚对着炉子换（`BE/CrucibleFurnaceBlockEntity.wearCrucible`），冶炼工自己从仓库拿一只换 |
| 细泥坯体急冷即裂 | 已做 | 黏土球烧的砖（没掺砂）：窑温高过 800 K 用手掏，约一半裂掉；凉了再掏、用漏斗慢慢出不裂（`J/block/KilnBlock.java`） |
| 断口描述：铜各行 | 不同 | "色泽红亮"不看铜是否 ≥ 99.5%，只看铁 < 1%、硫 ≤ 0.5% |
| 断口描述：青铜、熟铁、钢 | 已做 | `C/CopperAlloy.java:142-164`；`IronProperties.java:216-226` |
| 断口描述：生铁灰口、白口 | 不同 | 显示的是成分和可否切削（钢铁模块） |

### 020 生活与农业

路径：`L/` = `J/life/`。`LRT` = `LifeRulesTest`，`LGT` = `LifeGameTests`。

| 规格 | 状态 | 证据 |
|---|---|---|
| 骨 → 骨针 | 已做 | `L/LifeEvents.java:207`；`LGT.stoneAgeRecipesAndHandProcesses` |
| 骨锥、骨铲 | 已做 | `J/life/LifeFinal.java` |
| 骨灰 → 灰皿、磷肥 | 已做 | `J/leadsilver/LeadSilverModule.java:225`；`ChemWorksGameTests.fertilisersComeOutOfTheAcidWorks` |
| 筋腱：大型动物掉落；绑绳耐久 +20% | 已做 | `L/LifeEvents.java:231-235`；`LRT.groundAxeTableAndSinewBonus` |
| 角（牛半数掉）；打制时撤销一次 | 已做 | `LGT.knappingShapesByproductsAndTheSingleUndo` |
| 树皮：刮刀去皮时得到 | 已做 | `LGT.resinIsTappedFromSpruceAndBarkComesOffWithTheSticks` |
| 树皮绳 | 已做 | `J/life/LifeFinal.java` |
| 树皮做鞣料、容器 | 已做 | `L/LifeBlocks.java:864` |
| 藤、柳条：藤蔓、河边灌木 | 不同 | 藤蔓或枯灌木，半数掉（`L/LifeEvents.java:256`） |
| 树脂：割口、等、收 | 已做 | 只认竖立的云杉，2400 刻（`P/StoneAge.java:26`） |
| 树脂 + 木炭粉熬胶 | 已做 | `D/recipe/pitch_glue.json` |
| 胶装柄更牢 | 已做 | 见第二部分 |
| 黑曜石片 | 已做 | 见第二部分 |
| 赭石：铁帽、红土 | 不同 | 红沙、陶瓦四分之一掉（`L/LifeEvents.java:252`） |
| 赭石 → 红颜料 | 已做 | `L/LifeModule.java:337` |
| 赭石刮皮防腐 | 已做 | 见第二部分 |
| 手斧 | 已做 | `L/LifeItems.java:87-103` |
| 石矛：可投掷 | 已做 | `L/ThrownSpear.java:15`；飞行没有游戏测试 |
| 石矛：远距近战 | 已做 | 攻击距离多 1 格（`LifeFinal.withReach`） |
| 投矛器距离 ×2 | 已做 | `LRT.spearThrowerDoublesRange` |
| 弓、箭的新配方 | 已做 | `L/LifeRecipes.java:22` |
| 鱼钩、鱼梁 | 已做 | 见第二部分 |
| 磨制石斧：两分钟，耐久 ×3，砍树 ×1.5 | 已做 | `LGT.roughAxeIsGroundOnWetSandstoneInTwoMinutes` |
| 石磨盘：谷物、赭石、木炭 | 已做 | `L/LifeModule.java:335-338` |
| 骨针缝皮衣、皮囊 | 已做 | `L/LifeItems.java:231` |
| 挖掘棒：挖根茎、黏土 | 已做 | 蹲下右键草地、泥土挖野根茎，四次约一次（`J/life/LifeFinal.java`） |
| 打制界面四种新形状，边角料出箭镞 | 已做 | `LRT.everyKnappingShapeCanBeChippedFromTheEdge` |
| 树皮盒：9 格的一半 | 已做 | 5 格 |
| 树皮盒只装干货 | 已做 | 不收液体容器、会坏的食物（`LifeFinal.dryGoods`） |
| 藤筐 9 格 | 已做 | `LGT.grassBedDoesNotSetSpawnAndStorageKeepsItsContents` |
| 藤筐可背 | 已做 | 背篓（`haulage/BackBasketItem`，docs/018“运输的实现状态”） |
| 皮囊 1000 mB；葫芦 500 mB | 已做 | `L/LifeModule.java:97-99` |
| 石煮法 | 已做 | `LGT.campfireCraftsHotStonesDiggingSticksAndEmbers` |
| 篝火添柴（可选），每份 5 分钟 | 已做 | 规则 `trtrCampfireFuel`，默认关 |
| 灰烬保留火种 1 日，拨开即复燃 | 不同 | 要添一份新柴才复燃（`L/LifeEvents.java:151`） |
| 火种罐：树皮筒 | 已做 | `L/LifeItems.java:397-429` |
| 火种罐：陶罐 | 已做 | 存两个游戏日，用 8 次（`J/life/LifeFinal.java`） |
| 窝棚算遮蔽；草铺不设重生点 | 已做 | `LGT.meatDriesOnTheRackRainPausesItAndALeanToCoversIt` |
| 皮褥设重生点 | 已做 | 见第二部分 |
| 新鲜度，腐坏的吃了饥饿；可用规则关闭 | 已做 | `LGT.foodSpoilsByMadeDaySaltKeepsItAndTheRuleSwitchesItOff` |
| 对肉、鱼、奶生效 | 已做 | 酸败的奶桶喝了也闹肚子（第二部分） |
| 生鲜 3、熟食 5、风干 30、烟熏 60、盐腌 120 | 已做 | `LRT.shelfLifeTable` |
| 冰窖 ×10 | 已做 | 见第二部分 |
| 陶罐封存 200 | 已做 | 见第二部分 |
| 罐头不坏；镀锡铁皮 | 已做 | 热浸镀锡：铁板对着化着纯锡液的坩埚炉右键成马口铁（一张 0.5 mol 锡）；两张加焊料出六只罐；罐 + 熟肉封口，篝火上煮透成肉罐头，不坏；没煮的按熟食坏（`J/life/Provisions.java`） |
| 篝火烤 | 已做 | 原版篝火 |
| 石板烙饼 | 不同 | 篝火直接烙（第二部分），没有单独的石板 |
| 陶釜、陶甑 | 已做 | `LGT.clayPotBoilsStewSteamsBunsAndRendersTallow` |
| 面包要面粉加烤炉，一次 8 个 | 已做 | `LGT.brickOvenBakesFlourIntoBread` |
| 铁锅：炒、炸，需油脂 | 已做 | 见第二部分 |
| 铜器煮酸食溶出铜绿，挂锡后安全 | 已做 | 铜锅能煎肉、熬浆果酱；没挂锡的熬出来的果酱"泛着一层绿"，吃了反胃中毒；铜锅蘸锡液挂锡后安全（`J/life/Provisions.java`） |
| 铅釉陶同理 | 已做 | 见第二部分"陶罐封存" |
| 最近 10 次进食 ≥ 4 种的加成，单吃无罚 | 已做 | `LRT.dietBonusNeedsFourKindsInTheLastTen` |
| 饮用污染水中毒，煮沸或明矾澄清 | 已做 | 玻璃瓶从废水或富营养超过起点的区块灌水得脏水瓶，喝了中毒、饥饿；篝火煮开或加明矾变回干净的水。喝干净的水解除饥饿、反胃（`J/life/Provisions.java`） |
| 土壤四个量，最小因子律 | 已做 | `LRT.yieldIsTheMinimumFactorTimesPh` |
| 每收获一次减带走量 | 已做 | 玩家、居民收的走同一条结算：折产、耗肥（`L/SoilEvents.settleHarvest`、`J/settler/Work.java`） |
| 群系初始肥力 | 已做 | `LRT.biomeClassesDiffer` |
| 连种 4～5 季掉到三成 | 已做 | `LRT.unfertilisedFieldFallsToAThirdAfterFourToFiveHarvests` |
| 休耕、轮作豆类 | 已做 | `LRT.legumeRotationAndFallowRestoreNitrogen` |
| 刀耕火种 | 已做 | `LRT.slashAndBurnWorksOnce` |
| 粪肥、草木灰、骨粉、河泥、硝石 | 已做 | `LRT.restorationTable` |
| 堆肥（原版堆肥桶） | 已做 | 堆肥桶满了空手掏出堆肥，养分同粪肥（`J/life/LifeFinal.java`） |
| 石灰、石灰石粉 pH +1.0，来自石灰窑 | 已做 | 见第二部分"石灰浆改土" |
| 石膏：改良盐碱地；补硫 | 部分 | 把偏碱的地往 7.5 拉；补硫没有：土壤只记氮磷钾和 pH，多记一项硫玩家要多管一个数，换不来新做法 |
| 鸟粪石 | 已做 | 改成蝙蝠粪：倒挂的蝙蝠不时掉在洞底，氮 30、磷 30（`J/life/Provisions.java`） |
| 过磷酸钙、硫酸铵、托马斯磷肥 | 已做 | `HeavyIndustryGameTests.basicSlagOfHighPhosphorusIronFeedsTheField` |
| 钾盐 K +50，来自钾盐矿 | 不同 | 用草木灰的钾碱做（`D/recipe/potash_fertilizer.json`）；钾石盐矿没有用途 |
| 合成氨系氮肥 | 已做 | `SynthesisGameTests.ammoniaBurnsToNitricAcidAndFertilizer` |
| 硫酸铵变酸，配石灰 | 已做 | `LRT.ammoniumSulfateAcidifiesUntilLimed` |
| 过量的部分随雨水流走 | 不同 | 施肥当时就放出，不等下雨（`L/Soils.java:175-181`） |
| 藻华：水变绿、鱼减少 | 已做 | `EnvironmentGameTests.dustMetalsSpillsRunOffAndWasteHeapsAreAllCounted` |
| 小麦、大麦、豆、亚麻、麻、葫芦 | 已做 | `P/CropNeeds.java:21-26`（葫芦的键写成 `trtr:gourd`，方块是 `gourd_vine`，落到相同的默认值） |
| 黍 | 已做 | 见第二部分 |
| 水稻、水田 | 已做 | 见第二部分 |
| 亚麻 → 绳，比草纤维强 3 倍 | 已做 | 见第二部分 |
| 棉（暖区） | 已做 | 见第二部分 |
| 甜菜 | 已做 | 原版甜菜根按这一行的需求算 |
| 甘蔗 | 已做 | 每收一节按根下那块土折产（每节至少掉一根）、耗肥（氮 5、磷 2、钾 4）；拿肥料点甘蔗就施在根下（`L/SoilEvents.java`、`P/CropNeeds.java`） |
| 油菜 | 已做 | 见第二部分 |
| 芝麻 | 已做 | 见第二部分 |
| 原版其余作物按默认 | 已做 | 西瓜、南瓜在收瓜时按藤脚下的耕地结算（`L/SoilEvents.java`） |
| 牲畜圈累积粪肥 | 已做 | `LGT.fallowSlashAndBurnPloughAndSickle` |
| 牛马拉犁（×4）、拉车 | 已做 | 拉犁见第二部分；牛车是 `haulage.OxCart` |
| 牛马转绞盘 | 已做 | `PowerGameTests.whimNeedsALeashedAnimalAndFodderAndWindmillNeedsOpenSky` |
| 盐块放在圈里，繁殖冷却减半 | 已做 | 见第二部分 |
| 灌溉沿用原版 4 格 | 已做 | |
| 水渠用三合土或陶管防渗 | 已做 | 见第二部分 |
| 木犁（畜拉），一次一行 | 已做 | 手持 5 格；牵着牛马 ×4（第二部分） |
| 铜犁铧、铁犁铧 | 已做 | 见第二部分 |
| 燧石镰范围收割 | 已做 | 3×3（`L/SoilEvents.java:90-98`） |
| 铁镰 | 已做 | 见第二部分 |
| 连枷、扬场；M3c 水力打谷 | 已做 | 连枷、打谷场、捣矿机脱粒（第二部分）；扬场没有单独一步 |
| 手磨 | 已做 | |
| 水磨 | 已做 | 见第二部分 |
| 皮衣皮靴：寒冷群系减速免疫 | 已做 | 见第二部分 |
| 皮围裙：火星溅射 −80% | 已做 | 玩家浇铸、焊合温度下锤打时五次里约一次被溅出的金属烫伤，系围裙就挡住（`L/Protection.hotWork`） |
| 皮手套：拿 600 K 以下的工件 | 已做 | 见第二部分 |
| 厚底靴：热渣、生石灰 | 已做 | `L/LifeEvents.java:286` |
| 木屐 | 已做 | `J/life/LifeFinal.java` |
| 草帽落石 −50%；矿帽带灯 | 已做 | `LGT.workGearReducesTheHazardsItIsMadeFor`；`MineWorksGameTests.candleCapLightsTheWayAndBurnsDown` |
| 湿布口罩：粉尘负荷 −50% | 部分 | 挡 NO₂（减半）和织石棉的粉尘。没有给玩家另记尘肺：累积几十小时才发作的病，玩家对不上原因 |
| 口罩对 CO 无效 | 已做 | `P/ProtectionRules.java:38` |
| 木炭滤罐面具 | 已做 | 见第二部分 |
| 护目镜；蓝玻璃镜 | 部分 | 护目镜：看白热炉火、电弧，碎石、碱液溅眼都挡（`L/EyeHazards.java`）；蓝玻璃镜没有：火色由炉况文字给出，没有要滤掉的焰色 |
| 涂蜡帆布围裙 | 已做 | 见第二部分 |
| 刮 → 晾得皮革 | 已做 | `M0GameTests.hideCanBeScrapedDriedAndCollected` |
| 浸灰 3 日、植鞣 10 日 | 已做 | `LGT.hidesAreLimedDelimedTannedAndTawedInThePit` |
| 脱灰：清水或弱酸 | 部分 | 只有清水，已经不用等；弱酸快不了什么 |
| 明矾鞣 1 日 | 已做 | 明矾来自明矾石 |
| 铬鞣；加脂 | 已做 | 铬盐：碎铬铁矿配纯碱入窑 1300 K，水浸得铬酸钠，加硫酸和 SO₂ 水还原，蒸干刮出；一份一池，脱灰皮 6 小时成鞣制革，鞣皮工会优先用它（`J/chemworks/ChromeSalts.java`、`P/TanningRules.java`）。加脂见第二部分 |
| 鞣制革寿命 ×3 | 部分 | 围裙、手套、靴是；皮甲用的是原版配方和材质，风箱、皮带没有耐久 |
| 传动皮带必须用鞣制革 | 不同 | 鞣制革一次出 3 条，普通皮革仍出 1 条（第二部分） |
| 植物绳；麻绳 | 已做 | 麻纤维纺出同一种绳 |
| 合股成缆 | 已做 | 三条绳一条缆，绞车、畜力绞盘用（`J/life/LifeFinal.java`） |
| 线：亚麻、棉、毛，纺锤 | 已做 | 亚麻、棉、毛（第二部分） |
| 纺车 | 已做 | 见第二部分 |
| 织机出布 | 已做 | `LGT.fibreIsSpunWovenAndPressedAndLampsBurnOil` |
| 布做帆、袋 | 部分 | 帆布做风箱；风车仍用羊毛，袋没有做（箱子、陶缸已够） |
| 毡；帆布；石棉布 | 已做 | 见第二部分 |
| 滤布用于过滤 | 已做 | `J/fluid/VesselBlockEntity.java:299,494` |
| 滤布用于压滤、布袋除尘 | 部分 | 滤布装在过滤槽里；没有压滤机、布袋除尘这两种设备（化工、冶炼模块） |
| 动物脂：掉落、熬炼，油灯、蜡烛 | 已做 | 同上 `LGT` 两条 |
| 动物脂做淬火油、润滑、加脂 | 已做 | 见第二部分 |
| 植物油：楔式榨机 | 已做 | 亚麻籽、油菜籽、芝麻（标签 `trtr:oil_seeds`） |
| 植物油烹饪 | 已做 | 煎肉、油封肉可用植物油（第二部分） |
| 蜂蜡：封口、涂布、失蜡铸造 | 部分 | 涂布（涂蜡帆布围裙）、失蜡铸造已做；封口由油脂代替 |
| 失蜡法：钟、阀门、雕像、齿轮 | 部分 | 只有钟。阀门、齿轮已有别的做法，雕像没有用处 |
| 粮养活移民 | 已做 | `J/settler/Settlements.java:154` |

020 状态小节过时的地方：贴图已画（248 行）；腐坏的奶并不致饥饿（271 行）；溢出不只是回调，环境模块把它变成藻华（283、317 行）；围裙和手套只保护居民（287 行）；赭石有石磨盘这一个去处（308 行）；合成氨氮肥已接入（316 行）；畜力绞盘已有（318 行）；磨盘方块已有，只差谷物配方（319 行）；玻璃和酸气、氯气的危害来源已有，帆布没有（320 行）；石膏粉已有来源（324 行）。

## 第二部分：这一轮补上的

**验证程度。** 按项目方中途的要求，这一轮不写新测试：下面每一项只经过编译、服务端加载、原有 401 条游戏测试和 571 条单元测试全绿、`check_reactions.py`（166 条反应）与 `check_resources.py`（0 问题）。新机制本身没有测试，也没有在客户端里跑过。原有断言只改了一处：`CopperAlloyTest.appearanceFollowsTheFractureTable` 里含锡 4% 的铜从"色泽红亮"改成"暗红"（017 要求红亮须铜 ≥ 99.5%）。

### 已补

| 规格 | 做法 | 代码 |
|---|---|---|
| 013 水力锻锤锤砧上工件，挤渣 45% | 砧实现 `power.HammerTarget`：焊合温度的铁坯锤实切条、码好的一摞锻合；成形不管；凉了空转 | `forge/ForgeAnvilBlockEntity`、`Forging.expelFraction` |
| 013 水力风箱 | 凡 `forge.BlastTarget`（锻炉、灰吹炉、石灰窑、玻璃窑）都吹 | `power/PoweredBellowsBlockEntity` |
| 013 盒子漏气 | 窑温过 1450 K 泥封裂：渗碳停住，之后每轮表面脱碳、铁烧损 2% | `Carburising.leaked / metalLeft` |
| 013 失磁试温 | 火钳夹着工件，另一只手拿磁石右键：吸不吸 | `forge/TongsItem` |
| 017 合金钢族、合金硬度项、红硬性 | 合金 ≥ 1% 的钢取 1200 / 8.0 / 7.5；硬度项按含量比例；高速钢 850 K 以下不回火 | `forge/Workpieces` |
| 017 冷脆 | 断裂概率只看磷那一项 | `IronProperties.coldShortFactor` |
| 017 铁液相线的磷项 | −30 K / 1% | `AlloySteel.liquidusK` |
| 013 锯、锉、链环、淬火油 | 锯：合成格里原木出 5 板；锉：补回四分之一耐久；3 份链环 = 3 条锁链；淬火油可用 2 份动物脂 | `forge/ToolUseRecipe`、锻造生成脚本 |
| 013 焊合火星 | 焊合、过烧时砧上溅火星 | `ForgeAnvilBlockEntity.sparks` |
| 013 点火预热 60 秒 | 没热透时炉缸至多低 150 K（按欠的秒数），状态里显示 | `BloomeryRules.coldStartPenaltyK` |
| 013 含锰菱铁矿出钢 | 炉缸里 30% 的 MnO₂ 还原进铁，每 mol 锰带进 1 mol 碳 | `ShaftFurnace.hearth` |
| 013 分层装料、底部出灰 | 石灰岩和木炭从窑口扔进（或漏斗送进）料柱，每 20 秒下行一份；一份炭烧透后面 4 块石头；窑底空手或漏斗取 | `lime/KilnHearthBlockEntity` |
| 013 生石灰用陶缸装 | 陶缸蹲下右键封进 16 份生石灰，不怕雨 | `lime/CrockItem` |
| 013 石灰浆刷墙、改土、鞣皮 | 砖、石、木板三种刷白方块；熟石灰和石灰浆是石灰肥；鞣池认标签 `trtr:tanning_lime` | `lime/LimewashItem`、`LimeModule.init` |
| 013 未陈伏的石灰膏爆裂 | 新石灰膏拌"生灰砂浆"，勾缝后 2～5 分钟崩掉并烫人；新石灰膏可放回坑里 | `lime/MortarItem`、`MortaredBlock.tick` |
| 013 水下硬化 | 普通砂浆泡在水里不硬化 | `MortaredBlock.wet` |
| 013 钠钙、铅、硼硅玻璃 | 三种配合料配方；硼砂熔成 B₂O₃；`GlassType.BOROSILICATE` 1850 K | `GlassRules`、`LimeChemistry` |
| 013 天然碱 | 盐角草入窑烧成碱灰，三份淋洗出一份纯碱 | `LimeModule.BARILLA` |
| 013 MnO₂ 脱色、过量变紫 | "玻璃匠的肥皂"（软锰矿块拣出），抵铁；多了紫 | `GlassRules.color` |
| 013 熟石灰进玻璃窑不反应（缺陷） | 加 `lime_dehydration` | `LimeChemistry` |
| 013 透镜、曲颈甑、灯罩的用途 | 放大镜（看矿物组成；铅玻璃镜片看得出多少）；望远镜改用两片透镜；曲颈甑做蒸馏釜；灯罩做白炽灯 | `lime/MagnifierItem`、石灰生成脚本 |
| 013 玻璃方块 | 四片窗玻璃合一块 | 石灰生成脚本 |
| 013 吹管是铁管 | 铁管 + 陶泥的配方（铜的保留） | 石灰生成脚本 |
| 013 盐釉、HCl、草木枯死 | 标签填盐；窑到 1500 K 时投盐上釉，放 HCl，4 格内草木枯死（有烟囱不枯） | `KilnHearthBlockEntity.throwSalt`、`LimeModule.saltFumes` |
| 013 铅釉、铅玻璃的铅源 | 密陀僧物品：吹铅时用锹从灰皿边耙出，每份 1.35 mol | `leadsilver/CupellationHearthBlockEntity.rake` |
| 013 金不氧化 | 灰吹终点认金、铂 | `Cupellation.noble` |
| 013 汞齐法 | 汞瓶 + 含金银的碎矿成汞齐（收九成），进蒸馏罐蒸汞，清罐得金银 | `leadsilver/AmalgamationRecipe` |
| 013 黄铜、焊料的用途 | 黄铜件（阀门、压力表、水位计、望远镜的替代配方）；焊料焊铅管 | 铅银生成脚本 |
| 013 自然硫 | 蒸馏罐收含硫的矿块 | `RetortRules.distillable` |
| 013 熔铅的铅烟 | 装着铅水的坩埚炉也算 | `leadsilver/Fumes` |
| 012 铸钟（失蜡法） | 蜂蜡模 → 裹泥 → 入窑成钟范（只浇一次，40 mol）；锡 20～25% 出钟，否则哑钟 | `TRTRItems.CastShape.BELL`、`BronzeModule` |
| 012 陶罐接焦油 | 空罐塞进柴堆，出满 3 块炭的一窑得一罐木焦油；熬胶、扎火把 | `block/FirewoodStackBlock` |
| 012 储盐水 | 陶罐对着海灌的是海水（成分照 016） | `bronze/JarItem` |
| 012 砂锡淘不到（缺陷） | 青铜模块抢在地质的"看重砂"前面接这次点击，提示照旧 | `BronzeInteractions.onPanBlock` |
| 012 火烧法对砷黝铜矿无效（缺陷） | 矿石进 `natural_rock`、`ore_rock` 标签；石锤认它的矿块 | 青铜生成脚本、`HammerItem` |
| 011 陶窑、坩埚炉出草木灰 | 每 8 份木柴 1 份，空手掏 | `block/entity/SmallFurnaceBlockEntity` |
| 017 色泽红亮 | 铜 ≥ 99.5% 才红亮，否则"暗红" | `MaterialProperties.copperAppearance` |
| 020 鱼钩、鱼梁 | 骨钩对水垂钓（5 秒一竿，四成）；鱼梁挨着流水攒鱼，至多 4 条；都按污染打折 | `life/LifeGaps` |
| 020 水稻、棉、黍、油菜、芝麻、甜菜 | 六种作物；稻要水田（耕地湿透且邻水），棉要暖区；种子打草得 | `life/LifeGaps`、`LifeGapEvents` |
| 020 连枷、打谷场、水力打谷 | 连枷一次脱 4 份并得秸秆；捣矿机也脱粒 | `LifeGaps.ThreshingFloorBlock` |
| 020 水磨 | 磨盘磨谷物：带壳 2 份粉、脱粒 3 份（手磨 1、2） | `LifeGaps.init` |
| 020 灌渠 | 土渠引 5 格，三合土或陶管衬的引 15 格；有水的渠照原版规则润田 | `LifeGaps.ChannelBlock` |
| 020 毡、帆布、石棉布、纺车 | 配方；帆布代皮做风箱；石棉布做隔膜槽；织石棉不戴口罩会呛；纺车多纺一份 | `life/LifeGaps`、生活生成脚本 |
| 020 奶制品 | 黄油（30 天）、奶酪（120 天）；酸败的奶桶喝了也闹肚子 | `life/LifeGaps`、`FoodEvents` |
| 020 陶罐封存、铁锅、烙饼、糖 | 封存的肉 200 天（铅釉缸吃一罐铅负荷 +15）；铁锅煎肉；篝火烙饼、熬甜菜糖 | `LifeGaps.Potting / Frying` |
| 020 冰窖 | 九格的冰窖，有冰雪时生鲜 ×10，冰一天化一块；按过去的游戏时间结算，睡觉和没加载的日子都算 | `LifeGaps.IceBoxBlock` |
| 020 皮褥、盐块 | 皮褥设重生点；盐块 5 格内繁殖冷却 6000 → 3000 刻 | `LifeGaps`、`LifeGapEvents.onBaby` |
| 020 黑曜石片、赭石、树脂胶、亚麻绳、加脂 | 黑曜石片刮削快一倍、16 次；赭石鞣生皮；树脂胶重装柄耐久 +30%；亚麻一份纤维一条绳；白鞣革加脂成鞣制革；铁帽、红土掉赭石 | 生活生成脚本 |
| 020 鞣制革做皮带 | 鞣制革的皮带配方一次出 3 条 | 生活生成脚本 |
| 020 犁铧、铁镰、畜力拉犁 | 铜铧 7 格、铁铧 9 格；牵着牛马 ×4；铁镰收两圈 | `LifeItems.PloughItem / SickleItem` |
| 020 防护 | 皮手套对玩家生效；滤罐面具挡酸气和氯（耗滤罐）；涂蜡围裙挡酸溅；露天寒冷处不穿皮衣皮靴减速 | `forge/HotItem`、`fluid/Atmosphere`、`fluid/VesselBlockEntity`、`LifeGapEvents` |

### 收尾轮补上的（A 线）

验证程度：编译、数据生成、`check_reactions.py`、全量游戏测试；新机制没有逐条测试，也没有在客户端里跑过。

| 规格 | 做法 | 代码 |
|---|---|---|
| 012 受热岩石的红裂纹、散放木柴做火源 | 温度分档同步，裸露面叠发光裂纹；一抱木柴放地上点着，烤旁边的岩面 | `rockbreak/RockGlowClient`、`life/LifeFinal` |
| 013 镁砖 | 苦卤加熟石灰 → 氢氧化镁 → 镁砂 → 镁砖 | `lime/Magnesia` |
| 017 坩埚寿命、细泥坯急冷开裂 | 寿命记在坩埚炉上，物品不带耐久，配方照旧；红窑里掏砖先拦一下，潜行硬掏四块裂一块 | `block/entity/CrucibleFurnaceBlockEntity`、`block/KilnBlock` |
| 013 岩盐成盐 | 手磨、水磨碾岩盐，一块 4 份盐 | `life/Provisions` |
| 020 骨锥骨铲、树皮绳、石矛远距、挖根茎、盒子只装干货、陶罐火种罐、木屐、缆、堆肥 | 见第一部分各行 | `life/LifeFinal` |
| 020 罐头、铜绿、饮用污染水 | 坩埚炉里的锡液蘸铁板、铜锅；封罐煮透；没挂锡的铜锅熬果酱出铜绿；脏水瓶煮开或加明矾 | `life/Provisions` |
| 020 铬鞣 | 铬料碱焙、水浸、SO₂ 还原，铬盐六小时鞣一池 | `chemworks/ChromeSalts` |
| 020 居民收获结算土壤，甘蔗、西瓜、南瓜 | 收获结算抽成一条，谁收都走它 | `life/SoilEvents.settleHarvest` |
| 020 鸟粪石 | 蝙蝠粪 | `life/Provisions` |
| 020 玩家的火星伤害、护目镜 | 浇铸、焊合锤打溅出金属，皮围裙挡；看白热炉火、电弧、碎石、碱液，护目镜挡 | `life/Protection.hotWork`、`life/EyeHazards` |

### 最后补上的六项

早先判为“只是多一道等待”或“已有更好的一档”，项目方要求补上。一条游戏测试走一遍（`LastGapsGameTests`），没有在客户端里跑过。

| 规格 | 做法 | 代码 |
|---|---|---|
| 017 高锰钢颚板 | 颚板的砂型，钢包浇钢、铸床浇生铁；装上碎得快一倍，磨完为止；不装就是原来的光板，不磨损 | `process/JawPlates`、`dressing/DressingMachineBlockEntity` |
| 017 不锈钢容器 | 不锈钢罐；合成原料 `trtr:stainless_steel` 只认 Cr ≥ 13% 的整锭、条、板 | `fluid/StainlessSteel`、`fluid/VesselKind` |
| 017 金属钒 | 五氧化二钒的铝热还原 | `chem/SynthesisReactions` |
| 017 铁梁钢梁 | 轧机加大梁孔型，三根条出一格；熟铁跨 8，无渣的钢跨 10 | `rockbreak/SteelSupportBlock`、`process/Rolling` |
| 013 银镜 | 银溶于硝酸得硝酸银，兑氨水，糖还原到玻璃上；镜子把日光一面传一面引进巷道，不是明火 | `mineworks/SunMirrorBlock`、`mineworks/SilveringRecipe` |
| 017 触媒烧结 | 钒 900 K、铂 1000 K、铁 850 K、变换触媒 800 K 以上每分钟掉 1%，每高 50 K 快一倍 | `process/Sintering` |

### 仍然没做

逐行的原因写在第一部分对应的行里，这里只归类。都是和设计稿不同的取舍，不是故障，现在这样能正常玩。

| 规格 | 原因 |
|---|---|
| 012、017 浇出的铜锭带成分；017 材料常数数据化；017 铝液相线 | 玩家看不出差别，却要动别的模块的假设 |
| 013 三合土夯实、水坝码头；森林玻璃"软"；石灰砂浆看 CO₂；熟化热 | 原版没有水压、渗漏、地面承重这类机制，没有可挂的地方 |
| 013 箱子和窗上的玻璃炸裂、溶解；背着的素陶渗水 | 要持续扫描容器或给每块方块记成分，代价大，玩家得到的只是损失 |
| 013 风口须对着出渣口；3 格炉不焙烧只降 4.7 点；无烟煤底板的耐火黏土 | 改了要重调参考表或重过矿床检查，玩法不变 |
| 013 提水轮；桶合并；熟铁采铁矿的速度 | 链泵、大桶已有；速度是采掘模块的硬度公式 |
| 017 高度上限、催化剂纯度上限 | 别的模块的进度和数值，补上多半只是多一道等待 |
| 020 蓝玻璃镜；弱酸脱灰；石膏补硫；粉尘慢性负荷 | 没有对应的判断可做，见各行 |
| 020 失蜡法的阀门、雕像、齿轮；压滤机、布袋除尘 | 已有别的做法，或没有这种设备 |

### 正文没给、这一轮定下的数

- 锻造：泥封 1450 K 开裂；漏气每 30 秒表面碳 −0.01%、铁损 2%（至多损一半）；红硬性 850 K；锯一根原木 5 板；锉补 25% 耐久、自损 2。
- 块炼：预热欠满时炉缸至多 −150 K；凉到 500 K 以下重新预热；锰入铁份额 0.3，每 mol 锰带 1 mol 碳。
- 石灰：料柱每格高 4 份，20 秒下行一份，一份炭管 4 块石头；陶缸 16 份；生灰砂浆 2400～6000 刻爆裂；盐釉熏 4 格；一份碱灰含 Na₂CO₃ 1/3 mol；一份肥皂 0.5 mol MnO₂，抵 0.04 mol Fe₂O₃，多出 0.2% 发紫；硼砂每份 0.44 mol；密陀僧每份 1.35 mol；放大镜耐久 = 镜片次数 × 8。
- 青铜：钟 40 mol，钟青铜锡 20～25%；焦油要出满 3 块炭。
- 铅银：汞齐收九成贵金属；黄铜一锭出两件。
- 生活：骨钩 5 秒一竿、四成；鱼梁每随机刻 25%、存 4 条；打草 5% 掉新种子；棉要群系温度 ≥ 0.8；稻收 3～5；土渠每格掉 3 档、衬砌掉 1 档（共 16 档）；纺车多 1 份；黄油按风干、奶酪按盐腌的保质期；铅釉缸一罐 +15 铅负荷；盐块 5 格、冷却 3000 刻；铜铧 7 格、铁铧 9 格；铁镰半径 2；滤罐 300 次；树脂胶 +30%；黑曜石片 16 次。

- 收尾轮：坩埚 20 次冷热（过 1000 K 再凉到 450 K 算一次）；砖在 800 K 以上要潜行才掏得出，四块裂一块，点窑火时也有提醒；蘸锡一次 0.5 mol，锡液须 ≥ 95% 锡；两张马口铁加焊料出 6 只罐；铜绿反胃 15 秒、中毒 6 秒；脏水瓶的起点是废水 5 或养分 50；铬料 1300 K，铬盐一份 2 mol、鞣 6 小时；甘蔗每节带走氮 5、磷 2、钾 4；蝙蝠每分钟四分之一机会掉粪，附近满 8 份不再掉；溅出的金属五次里一次、伤 1 点；岩盐一块出 4 份盐。

### 替身

- `trtr:borax`（标签 `trtr:materials/borax`）：行商 5 级起带。合并后硼砂盐湖（geology）也出硼砂，两边统一为十水合物 Na2B4O7(H2O)10；溶解重结晶得到的晶体按成分直接进玻璃窑。
- `trtr:asbestos_fibre`（标签 `trtr:materials/asbestos`）：现在有矿点：蛇纹岩里的石棉脉（`serpentinite_asbestos`）；行商 6 级起也带。

### 动过的公共文件（都是追加）

`power/PoweredBellowsBlockEntity`（认 `BlastTarget`）；`fluid/Atmosphere.afflict`、`fluid/VesselBlockEntity`（酸溅）问防护；`integration/DevicePorts`（窑膛的料口）；`TRTRItems.CastShape` 加 `BELL`；`item/HammerItem.isOreChunk` 认砷黝铜矿块；`chem/IronProperties`、`AlloySteel`、`MaterialProperties` 各加一个函数或一项；`process/Freshness.Kind.POTTED`、`ProtectionRules` 的两种危害和两种装备；`CropNeeds` 三行。

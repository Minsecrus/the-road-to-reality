# 模块开发约定

给写模块的人（或代理）的规则，目的是让多条线并行而不互相冲突。分层的理由见 [023](023-architecture.md)。

**代码和生成的数据是唯一的事实来源**：数值、配方、行为只在那里。玩家看的写进 `wiki/guide`。`docs/` 只写别处看不出的：为什么这样做，依据什么化学、物理或历史，以及怎么用接口。代码里已有的数不要抄进来。

## 一个模块包含什么

| 部分 | 位置 | 说明 |
|---|---|---|
| 规则 | `com.trtr.chem`、`com.trtr.process` 下的**新文件** | 纯 Java，不依赖 Minecraft；数值进、数值出 |
| 内容登记 | `com.trtr.<模块名>` 包，入口类带 `@Module` | 物品、方块、方块实体、组件、事件 |
| 数据生成 | `scripts/generate_<序号>_<模块名>_data.py` | 配方、模型、战利品、标签、世界生成、译文；用 `scripts/trtr_gen.py` 的助手 |
| 单元测试 | `src/test/java/com/trtr/...` 新文件 | 守恒、失败模式、关键的边界 |
| 游戏测试 | `src/gameTest/java/com/trtr/<模块名>GameTests.java` | 一条产线、一台设备至多一条端到端测试 |
| 贴图清单 | `scripts/texture_requests/<模块名>.md` | 还没画的贴图，路径加一句外观 |
| 理由 | 对应主题的文档（012～022） | 数值的真实依据、为什么简化、为什么不做某样 |

## 入口

```java
@Module
public final class BronzeModule {
    public static final DeferredItem<Item> TIN_INGOT = TRTRItems.ITEMS.registerItem("tin_ingot", Item::new);

    public static void init(IEventBus modBus) {
        // 接入扩展点；需要事件就用 @EventBusSubscriber 写在别的类里，或在这里 addListener
    }
}
```

`Modules.initAll` 在模组构造时扫描全部 `@Module` 类并调用 `init`，不需要改 `TRTR.java`。登记内容一律使用共享的登记器：`TRTRItems.ITEMS`、`TRTRBlocks.BLOCKS`、`TRTRBlockEntities.TYPES`、`TRTRComponents.COMPONENTS`、`TRTRRecipes.SERIALIZERS`、`TRTRMenus.MENUS`。创造模式物品栏自动列出 `TRTRItems.ITEMS` 的全部物品。

## 扩展点

| 需要 | 用 |
|---|---|
| 新物质 | `TRTRSubstances.define(id, 化学式, 熔, 沸, 颜色, 密度)`，写在模块自己的物质类里 |
| 新反应 | 模块自己的类里 `Reaction.of(...)`；在模块自己的 `*RulesTest` 里断言原子守恒；名字写进两种语言（`reaction.trtr.<id>`），`scripts/check_reactions.py` 会查；不在各炉反应表里的，在 `compat/recipes/ReactionDevices.java` 登记发生地 |
| 工具硬度、岩石硬度、速度系数 | `RockHardness.registerTool / registerRock / registerSpeedFactor` |
| 陶窑里的新转变 | `KilnRecipes.register(Rule)` |
| 不带组件的物品的默认成分 | `Compositions.registerDefault` |
| 坩埚里的新金属、新反应、可装入的新物品 | `Crucible.registerMetalPhase`、`Crucible.setReactions`、`CrucibleFurnaceBlockEntity.registerChargeable` |
| 一份料多重、多会导热、热了胀多少、拉多大力断、几度化开 | `chem.MaterialProperties.density / specificHeat / conductivity / expansion / tensileMPa / relativeResistance / liquidus`，只由成分算；别在自己的模块里另写常数 |
| 某元素、某物质占多少（一律按重量） | `Mixture.weightPercent(元素)`、`Mixture.purityOf(物质)`；钢铁只看金属部分用 `IronProperties.metalWeightPercent` |
| 新零件有尺寸要配 | `fit.Parts.feature` 里说它是轴、孔、气缸还是别的，`usualForm` 里给没有记录时的误差；机床做出来的自动带上。要按机床误差切别的东西用 `MachineTools.Setup`、`MachineTools.cut` |
| 机器是用哪些零件拼的 | `fit.Assembly.parts(物品或方块实体)`；合成时自动记，方块有方块实体、一次出一台就行。重量、拆开都不用另写 |
| 轴上的机器松紧、发热、磨损 | 什么也不用写：配方里有轴、轴套、轴承或刨好的机架，`MechanicalBlockEntity.bearing()` 就有，摩擦、卡死、锉、换瓦都在基类。旷到多少不能用覆写 `wornOut()` |
| 气缸、泵漏多少 | `cylinderForm()` 交给 `process.Fits.kept(不圆, 填料跟得上多少, 缝里每平方米每秒漏多少, 每秒正经用多少)` |
| 从一锅料里取一份做成物品 | 一锅接连地浇：留一个 `chem.Portions`，`pour(锅, mol)` 取出来，锅里 `Mixture.minus` 掉；一次全浇完：`Portions.graded(锅)` 再按比例分，零头留在锅里。平分给几件就各得 1/n，别丢余数 |
| 浇成有标准成分的锭 | `Compositions.ingot(物品, 成分)`：和没有记录的一样就不写组件，好叠在一起 |
| 刚出炉、烫手的东西 | `Workpieces.hot(物品, K, level, pos)`；连着冷热读回来用 `Workpieces.contents(物品, 刻, 气温)`；凉、烫手、捡不起来、落水都由 `forge.HotItems` 管，不看是哪种物品。会发红、自己没染色的铸件加进 `integration.HotCastings` |
| 存档里读到的物质 id | `TRTRSubstances.orUnknown(id)`：不认识的也给一个占位的，别丢 |
| 锭、块、粒之间改个样子 | 配方类型 `trtr:recast`，写法同无序合成，成分取平均 |
| 砸坏的陶器、石器留下什么 | `handwork.Sherds`；能掺进陶泥的加进 `trtr:clay_temper` |
| 某种金属液浇进某种范得到的物品 | `CrucibleFurnaceBlockEntity.registerCastResult` |
| 组装成品工具时改写组件（按合金重算耐久等） | `ToolAssemblyRecipe.registerFinisher` |
| 往方块上泼水、泼水后的回调 | `JarItem.pourWater`、`JarItem.registerPourListener`（青铜模块） |
| 物品提示 | 模块自己订阅 `ItemTooltipEvent` |
| 捣矿机、磨盘、锯的新配方；水力锻锤和捣矿机碎出的料出机前再加工（标粒度） | `PowerRecipes.registerStamping / registerMilling / registerSawing`、`PowerRecipes.registerCrushFinisher`（选矿模块） |
| 多个模块都会用到的物质 | `TRTRSubstances.defineIfAbsent(...)`：已登记则返回已有的，不抛重复 id |
| 新的炉窑（单方块或自由砌筑） | 继承 `FurnaceBlockEntity` 或 `MultiblockCoreBlockEntity`，见 [025](025-furnace-api.md) |
| 新炉子点火前能试算（缺几份燃料、多久成、够不够热） | `process.FurnaceTrial`：给 `Setup` 和 `Charge`，一件件保温的用 `WareFiring`；说明文字用 `scene.client.TrialWords`（[025](025-furnace-api.md#点火前的试算)） |
| 给机器做一个界面 | 先看该不该做（[022](022-knowledge-and-instruments.md#哪些机器要界面)）。服务端继承 `scene.SceneMenu`，客户端继承 `scene.client.SceneScreen`，画法写成只用 JDK 的 `scene.XxxScene`，在测试目录的 `SceneSheets` 里登记几个关键状态离线画出来看。动作走 `SceneMenu.useInWorld`；没做成就记一次，客户端让那个部位亮一下。没有界面的核心方块空手打开界面：`FurnaceStation.open` |
| 热着取出来会裂的成品 | `WareFiring.Wares.shockK`，陶窑的写在 `crafting.KilnWares` |
| 掺进陶泥防裂的料 | 物品标签 `trtr:clay_temper`（沙子、碎陶、碎燧石、熟料），哪一种掺料在 `clay.Clays.temper` 里说 |
| 新的陶坯 | 物品标签 `trtr:greenware`：合成时自动记泥料、要晾、烧坏的成碎陶；不从合成格里出来的用 `clay.Clays.shaped(泥, 坯, level, pos)`。成品的好坏读 `Clays.body(物品)` |
| 坯、砂型干没干 | `clay.Clays.wetness(物品, 刻)`；放进设备里接着晾用 `Clays.startDrying` |
| 新的铸件 | `process.CastForm` 加一行（料、件数、模数、哪种范），物品写进 `IronworksModule.castingItem` 或 `TRTRItems.CastShape` |
| 玻璃、釉、搪瓷熔在别的东西上，或者封着金属 | `process.Fusing.coat / seals`；膨胀用 `MaterialProperties.expansion`、`glassExpansion`，不要另写表 |
| 容器的内壁会变（剥瓷、开片） | `clay.Glazing.wall(种类, 组件)`；`VesselBlockEntity.wall()` 就是它，耐蚀、耐热都按它算 |
| 炼出钢水的设备出钢 | `steel.Tapping.into(level, 炉口旁的格子, 钢水, K)`：有钢包先进包，返回没地方去的；剩下的交给 `IronworksModule.steelBars`，锭头、气孔它会管 |
| 趁热吃钢条的机器 | 实现 `steel.HotStock`，连铸机直接推进去 |
| 淋在红热东西上的水 | `fluid.Cooling.available / take` |
| 两格管路拧不拧得上 | `steel.Threading.joined(level, 这格, 那格)`；没有螺纹的（法兰、承插口）总接得上。继承 `fluid.ConnectedBlock` 的管件自动问；要认螺纹，方块实体用 `steel.ThreadedBlockEntity`，掉落表抄上 `trtr:thread` |
| 一件东西里有什么金属、能不能回炉 | `steel.Scrap.metal(物品)`、`Scrap.charge(物品)`；池子里的锌用 `Scrap.fume` 放掉 |
| 一池钢水的读数（冒泡、渣色、碳磷硫铬） | 炉子实现 `steel.SteelBath`，问 `reading()`；一秒里氧归谁、磷硫往哪边走归 `process.Refining` |
| 量具、夹具自己偏多少 | `fit.Parts.deviation(量具)`，折成零件的余量用 `Parts.spareOf(配合, 微米)`；要上刨床、镗床找正的新零件加进 `fit.FixtureRecipe.held()` |
| 一件钢多硬、多韧、多经弯 | `Workpieces.hardness / toughness / endurance(物品)`；零件扛着负载裂多快看 `fit.Parts.weakness` |
| 钢件能进锻炉、淬火、回火 | 物品用 `forge.HotItem`；车好的零件用 `forge.TreatedPart`。从毛坯切出来的件自动带上毛坯的热处理 |
| 这块钢适合做什么 | `process.SteelUse` 加一项，只读硬度和韧性 |
| 分拣工领哪些废料 | 物品标签 `trtr:scrap` |
| 热着加工会不会裂 | `forge.Workpieces.hotShortness(物品)`，硫、铜、锡都算在里面；规则在 `process.Residuals` |
| 蹭得出火花的砂轮 | 方块标签 `trtr:spark_wheels` |
| 模锻得出的新零件 | `steel.Dies`：锻打成品（`Forging.Product`）不用焊合的自动就有 |
| 铸件里的空洞 | `ironworks.Castings.flaw(物品)`；受多大力裂多快写在 `process.Soundness` |
| 新燃料（焦炭、煤） | `FurnaceFuel.register` + `FurnaceBlockEntity.registerFuel(燃料, 物品)` |
| 难着火的燃料（无烟煤） | `FurnaceFuel.registerKindling(燃料, 炉膛温度)`；热值由成分算，炉窑和锅炉是同一份；煤的档次查 `process.CoalGrades` |
| 架在火上的设备：下面有没有火、多热、取多少焦耳 | `heat.Fires.under(level, pos)` 返回 `process.Flame`（没有火是 null）；要升温的直接用 `Fires.warm(...)`，火给得出多少就热多少。不要自己看 `LIT` |
| 会当火用的方块 | 继承 `FurnaceBlockEntity` 就有（`flame()`，架不了锅的返回 null）；别的在 `Fires.at` 里加一行 |
| 自己烧燃料的设备放烟气 | 留一个 `heat.Flue`，每秒 `second(level, 出口, Combustion.flueGas(...))` |
| 不要的热往哪里去；想接别人的余热 | `heat.WasteHeat.shed`（先给挨着的设备，再给天然水，余下进空气）、`offer`（只问设备）；接热的方块实体实现 `WasteHeat.Taker` |
| 要用汽的设备：加热釜、汽锤、汽泵；想往汽管里送汽 | 方块实体实现 `heat.SteamPort`，每秒末尾叫 `SteamMains.second`，挨着汽管就接上（[059](059-steam-and-heating.md)）；只要低温热的实现 `WasteHeat.Taker`，挨着乏汽管也收得到 |
| 往屋里散热的设备 | 实现 `heat.RoomHeater`：居民省柴、暖房升温、架子干得快都算上了 |
| 炉子、容器外面的保温 | 方块标签 `trtr:heat/lagging`，读 `heat.Lagging.bare`；液体管看 `PipeBlock.LAGGED` |
| 电热、余热送进炉子 | `FurnaceModel.heat(焦)`，要多少问 `wantedJoules(参数, K)`（[025](025-furnace-api.md)） |
| 选矿设备收一种不按矿物粒度分选的料（洗煤） | `DressingMachineBlockEntity.registerSpecialFeed`（先于选矿自己的规则） |
| 炉料的酸碱性 | `SlagChemistry.register(物质 id, 每 mol 碱度)` |
| 新的炉壁材料、炉门、内膛里允许的方块 | 生成脚本里往方块标签 `trtr:refractory/tier_1..5`、`trtr:lining/acidic\|basic`、`trtr:mortar_bonded`、`trtr:furnace_opening`、`trtr:furnace_interior` 追加 |
| 界面里推得久的试算 | `scene.client.Ahead`：放到后台推，问的东西变了才重推，没推完先给上一回的。交给它的工作只碰抄出来的状态 |
| 界面按别处给的位置读方块（服务端发来的、扫描记下的） | 先认方块再读状态：方块更新可能还没到，也可能刚被人拆了。风箱用 `BellowsView.at` |
| 又一种炼钢的炉子 | 把炉里的一切和它的一秒写成纯类（照 `process.ConverterBath`），给 `SteelTrial` 加一个 `Bath`，在 `scene.BathState` 里登记；出钢口放钢包的位置由方块实体的 `ladlePlaces` 给 |
| 打制界面的新形状、撤销用的工具 | `KnappingMenu.registerShape(Shape)`、`KnappingMenu.setUndoTool`（序号 0 永远是刃）；样式栏和石头都照 `mask` 画，不用另画图 |
| 石磨盘能碾的东西 | `Quern.register(输入, 产物)`（生活模块） |
| 会腐坏的食物及其保质期类别 | `Perishables.register(物品, Freshness.Kind)`（生活模块） |
| 做出会坏的东西 | 成品过一遍 `Perishables.made(成品, 原料)`：记上今天，料坏了成品也坏；数据包配方用 `trtr:tainted_smelting / smoking / cooking / mixing` |
| 自己管着温度的柜子 | 方块实体实现 `measure.Heated` 就行；自己算这段时间坏得多快的（冰窖）让方块实现 `Larder.Cellar`。别的容器不用登记，`Larder` 隔十秒看一遍，按当地气温算 |
| 能撒在地里的肥料、改良剂 | `Soils.registerFertilizer(物品)`；撒下去是什么由它的成分定（`PlantFood.dose`），没有化学成分的登记重量和氮磷钾百分数：`PlantMatter.register(物品 id, kg, 干物质, N%, P%, K%)` |
| 一件东西里有多少氮磷钾；往一格地里添东西 | `PlantFood.of(stack)`，摩尔；`Soils.add(level, pos, dose)` |
| 新作物的养分需求、耐盐、哪一科、多冷不长；新作物和草料有多重、含多少 | `CropNeeds.register(方块 id, SoilRules.needs(...).salt(起减的 dS/m, 每 1 dS/m 减百分之几).kin(科, 起始生长的 K))`；`PlantMatter.register`，牲口吃的再加进物品标签 `trtr:fodder` |
| 机器、居民自己种、自己收 | 收用 `SoilEvents.settleHarvest`（折产、扣地力、带秸秆），种完调 `SoilEvents.sown(level, pos, 种子)`，带上种子，品种才接得下去 |
| 机器、居民砍树 | 砍倒树根以后调 `life.Woodland.coppice(level, 根, 原木)`：阔叶树留下会发枝的树桩，返回 false 才补树苗 |
| 割脂、割胶一类从活树上取东西的割口 | 割一刀 `Woodland.cut(level, 割口, Tapping.Kind)`，取 `Woodland.take`，样子 `Woodland.look`（杯里够不够、割面干没干），规则在 `process.Tapping`；树龄 `Woodland.ageYears` |
| 屋里比外面热、比外面潮（玻璃房、暖房） | 什么也不用写：`Atmosphere.ambientK / dailyK / humidity` 已经算上了（生活模块用 `Atmosphere.setShelter` 装的 `life.Greenhouses`）；透光的围护是方块标签 `trtr:greenhouse/glazing`，送热进屋用 `life.HeatingPipe`（它是 `WasteHeat.Taker`） |
| 面粉分成几段、各带多少养分 | `process.Milling`；重量和成分只在 `PlantMatter` |
| 菌干的活（酒、奶酪、以后的腌菜、药的发酵）：谁长得过谁 | `process.Culture`（`Germ` 的基数温度、`Kind`、`step`）；东西吃了会病，带组件 `trtr:germs`（`LifeWorks.GERMS`） |
| 水里有多少鱼、打走一条 | `life.Fisheries.settle / take / capacity`，规则在 `process.Fishery`；喂塘的东西进物品标签 `trtr:pond_feed` |
| 危害结算前查询玩家的防护 | `Protection.reduces(Player, Hazard)`、`Protection.canHandle(Player, 温度)`（生活模块） |
| 从气管收气的设备 | 方块实体实现 `fluid.GasReceiver`（`Mixture receiveGas(Mixture)`，返回没收下的）；`Atmosphere.release` 沿气路经过时交给它。全模组只有这一个收气接口 |
| 接液体管道的设备 | 方块实体实现 `fluid.LiquidPort`（`freeMb / fill` 进液，`outflowMb / peek / drain` 出液），要往外送的在自己的步进里调 `FluidTransport.push(this)`；方块 id 加进生成脚本里的方块标签 `trtr:liquid_ports`（管子朝它伸出一段）。架在容器上的设备要留住下面容器的液体：实现 `LiquidPort.Gate` |
| 接漏斗的设备（投固体料、取固体成品） | 方块实体实现 `fluid.ItemPort.Device`，在 `integration.DevicePorts` 里登记一行 |
| 存着气的设备往气路里送气、收不下的要留着 | `Atmosphere.offer(level, pos, gas)`：管路末端贴着收气设备时返回没收下的，不放空（储气柜用它） |
| 往别的设备送气 | `synthesis.GasRouting.send(方块实体, 出口方向, 气体)`（合成模块） |
| 容器里的新水溶液反应 | `FluidReactions.append(反应)`，在模块 `init` 里调用 |
| 把钢水交给钢包合金化、浇锭 | `synthesis.LadleBlockEntity.pour(金属, K)`；合金钢的性能查 `chem.AlloySteel` |
| 气体散到露天时的回调（污染记账） | `Atmosphere.registerOpenAirListener`（流体模块） |
| 蚀穿的容器漏液时的回调 | `VesselBlockEntity.registerLeakListener`（流体模块） |
| 作物产量的外加乘数 | `Soils.registerYieldModifier`（生活模块） |
| 某处的污染量与各项后果；铅、砷负荷的出口 | `Pollution.at(level, pos)`、`Pollution.rustFactor / fishFactor / waterPh`、`Pollution.registerMetalLoadListener`（环境模块） |
| 算作固体废物、放 H₂S、流酸性矿水的方块；弄脏水的物品 | 方块标签 `trtr:waste/solid`、`trtr:waste/sulfide`、`trtr:waste/acid_generating`，物品标签 `trtr:waste/fouls_water` |
| 陶窑里一格物品转变那一刻的通知（排烟） | `KilnRecipes.registerFiredListener(FiredListener)` |
| 给玩家累加铅、汞、砷的慢性负荷 | `Toxicity.add(player, ChronicLoad.Kind, amount)`（铅银模块；受 `trtrChronicPoison` 控制） |
| 自己的设备冒铅烟、汞蒸气 | 方块实体实现 `Fumes.Source`；正上方有烟囱、烟道或气管就不伤人（铅银模块） |
| 接住本来要散到露天的气体、往浓度读数里加自己记的气体 | `Atmosphere.registerInterceptor`、`Atmosphere.registerSource`；`Atmosphere.take / amountIn / hasGas` 读写密闭空间 |
| 岩石被损伤打碎时的回调 | `RockBreak.registerShatterListener` |
| 井下空气：查含氧、瓦斯比例，取所在的井下空间 | `MineAtmosphere.oxygenAt / methaneAt / spaceAt`；明火加进方块标签 `trtr:open_flames`（大火另加 `open_flames/large`），放瓦斯的方块加进 `trtr:firedamp_source` |
| 登记会渗水的采空区、读渗水量 | `MineDrainage.registerWorking / reading`；地下水面在哪里问 `Waters.table` |
| 风箱能吹的设备 | 方块实体实现 `forge.BlastTarget`（`boolean blow(多少 mol 空气, 风温 K)`，皮风箱一个冲程是 `blast()`）；`takesBlast()` 说有没有地方接风嘴，风箱的接缝和放置时的轮廓照它画；风送不进去时压的人看到 `status()`；像风口那样把风转给别的设备的，再用 `blownInto` 说出是哪台，配料单才录得下；通用炉窑模型的炉子（`FurnaceBlockEntity`）已经实现 |
| 风箱的新压法；知道玩家压了一下（手压、脚踏都算） | 方块实现 `block.Bellows`，压一下都走 `Bellows.stroke`；事件 `Bellows.StrokeEvent`。工人守炉用 `Bellows.against / tend` |
| 沉淀里某种物质够整份时刮出一件有名字的物品（煤焦油 → 煤沥青） | `VesselBlockEntity.registerSolidForm(物质, 物品, 每件 mol)` |
| 整份沉淀是一种有名字的混合物时按件取出（赤泥） | `VesselBlockEntity.registerMixedForm(判断, 物品, 每件 mol, 标准成分)` |
| 倒进水里的汞；从含汞的水里来的吃喝 | `Pollution.addMercury(level, pos, mol)`；`MercuryTaint.fromWater(物品, level, pos)`，烤煮配方用 `trtr:tainted_cooking`、`trtr:tainted_mixing` 把汞带给成品 |
| 任何活物的防护（居民也算） | `Protection.reduces(LivingEntity, Hazard)` |
| 别的模块的钢锭进锻炉时换成条料 | `Workpieces.registerStockSource(规则)`、`Workpieces.barOf(成分)` |
| 筛子淘河砂淘出什么 | `BronzeInteractions.setPlacerSampler`；现由 `integration.CrossModuleLinks.panPlacer` 接到地质的 `Prospecting.panSample` |
| 陶窑、石灰窑、柴堆反应表里加反应 | `KilnRules.registerReaction` + `BronzeSmelting.registerKilnReaction`、`LimeRules.registerKilnReaction`、`CharcoalHeap.registerReaction` |
| 风门关死、闷着烧的窑里才有的还原转变 | `KilnRecipes.registerSmothered(Rule)`；炉子此刻的风量 `FurnaceBlockEntity.air()`、是否闷着 `smothered()` |
| 设备做成某件事时点亮进度树节点（页五～八） | `integration.ProgressLinks.near(level, pos, "页/节点")`；手里有某物就点亮的节点加在 `ProgressLinks.proves` |
| 机床的刀具、切削速度 | 锻造模块的凿头装进机床（`MachineToolBlockEntity.installCutter`），倍数查 `chem.AlloySteel.cuttingSpeedFactor` |
| 容器壁上的镀层 | 物品组件 `trtr:plating`（电气模块）；`VesselBlockEntity.plating / coatHolds` |
| 会坏、要人修的东西 | 方块实体、车船实现 `upkeep.Serviced`，`due()` 返回一处 `Fault`：看得见的样子、做什么、多急、动手前还差哪一步、要哪几样备件和工具、修多久、怎么修（一串 `Mender.click`，和玩家右键是同一段；修不了的给 null，只写给主人看）。轴上的机器轴承已经有了，自己还有别的会坏就覆写 `ailment()`。原版的、别的模组的东西用 `Upkeep.register` 替它看。译文写 `sign.trtr.<毛病>`、`job.trtr.<活>` |
| 想知道哪台该修 | 只问 `Upkeep.due(方块实体或实体)`，好好的返回 null。不要自己看油、看磨损来判断 |
| 手里拿着合适的东西靠近时，让能下手的部位显出轮廓 | 方块实现 `interaction.WorkSpots.Source`，返回那个部位的外形，条件和真正动手时用同一个判断；还没有方块的空处（矿往石面上放）和原版方块用 `WorkSpots.registerTarget`，只认准星指着的地方。客户端统一画，不弹字 |
| 让模型画出方块实体的状态（装了多少、有没有某个部件、在不在转） | 方块实现 `block.Looks.Source`，用 `Looks.FILL / LIQUID / FITTED / MOLTEN / RUNNING`、小炉的 `HEAT / FUEL / ASH` 或自己的属性；方块实体在 `setChanged()` 里调 `Looks.refresh(this)`；模型用 `trtr_gen.py` 的 `overlay_states / split_states / running_states`；往复动作的机器另搭一个运转模型，残影用 `model.ghost()`，见下节 |
| 坩埚里看上去是哪一步、化过又凝住多少金属 | `process.ChargeLook.of(坩埚, 温度)`，客户端从 `CrucibleFurnaceBlockEntity.look()` 取，`client.FurnaceContents.charge` 画，界面按 `ChargeLook.parts` 画；`Crucible.onceMolten / frozen` |
| 坩埚换个地方加热：料、余温、化过多少、受过几次冷热一起交接 | `Crucible.state(温度)`、`Crucible.restore(State)` |
| 手头的金属浇得满哪只范；炉边摆范、铸件留在范里凝固 | `process.PourEstimate`（不认金属）；`block.entity.CastingDies`，画法 `scene.CastArt` |
| 按邻居画连接臂的方块，旧存档读入后要补算连接 | 方块实现 `block.Reconnecting`，在 `tick` 里调 `Reconnecting.repair` |
| 模型不是实心立方体、碰撞箱却是整块 | 覆写 `getShadeBrightness` 返回 `block.OpenModel.SHADE`，否则周围有整块方块的暗影；客户端自检会报（[032](032-client-verification.md)） |
| 通用物品按成分染色 | 在 `integration.ProductTints` 加一行，生成脚本里用 `tinted_item_model(名)` |
| 物品按状态换贴图，或一张图里几种东西各染各的 | 取值和各层颜色在 `integration.ItemLooks`，登记在 `client.ProductClient`；贴图在 `scripts/paint_state_textures.py`，模型在 `scripts/generate_x_zz_looks_data.py`（最后跑，往别的脚本写好的模型上加 `overrides`）。会磨损的工具、会裂的范、会烧红的锻件只要在 `scripts/state_shapes.py` 里添上名字和崩口的位置 |
| 热东西发什么颜色的光 | `process.Incandescence.colour(K)`，火色分档与 `Heat.FireColor` 一致 |
| 设备有什么可量的（温度、液位、压力、转速、流量、电压……） | 方块实体实现 `measure.Heated`（一个温度）、`measure.Filled`（一份溶液和容量）、`measure.Wired`（一对端子）、`measure.Turning`（轴上的功率、转速、扭矩），别的用 `measure.Measured`；可以叠着实现。报真值，量不到报 NaN。手持仪器、传感器、调节器、面板自动接得上（[022](022-knowledge-and-instruments.md#读数只有一本账)） |
| 进口和出口读数不一样的设备 | 覆写 `Heated.measuredK(side)`，或在 `Measured.quantities / measure` 里看 `side`；只用模型里本来就有的数 |
| 能停在半开的东西（阀、汽门、油门、风门），让执行机构拨得动 | 方块实体实现 `control.Throttled`；没有方块实体的用 `control.Throttles.register` |
| 往仪表线上送、从仪表线上收 | 方块实现 `signal.SignalPort` 说哪一面有端子，方块实体每秒用 `SignalLines.set` 报它在圈里当什么，用 `milliamps` 读；方块拆掉时 `SignalLines.detach`。要听触点的再实现 `SignalLines.Listener`。数值的规矩在 `process.CurrentLoop`、`Impulses` |
| 开关一类的设备，顶上报动作、旁边听命令 | `signal.Contacts.tell(level, pos, 合没合)`，状态一变就叫；`Contacts.told` 问有没有哪条线那头按着 |
| 新的用电机器，绝缘会潮、会漏电 | 电网节点实现 `electric.Insulated`，带一份 `DeviceInsulation`。继承 `ElectricBlockEntity` 的声明一声就够，不是绕组的用 `insulatedAs()` 说明是哪一种，别的都不用写；自己拿着节点的，每次结算叫 `skin.settled`，存档叫 `save/load`。烧坏了的（`working()` 为假）结算时拿不到电；物品带 `trtr:insulation_state` |
| 装进控制屏、上事件记录 | 方块实体实现 `control.Watched`（铭牌、此刻的百分数）；会报警的另给一份 `Alarm` |
| 机械手来取活的设备 | 空手右键取得走、取早了会坏事的，方块实体实现 `block.Served` 说做好了没有；别的不用写，玩家右键得了的它都用得上 |
| 替机床走刀的柜子 | 方块实体实现 `MachineToolBlockEntity.Guide`：做什么、切成多大、一件做完了怎么办都听它的 |
| 要存数、停电不忘的柜子 | `control.Memory`（存储板和电池）加 `process.Registers` |
| 仪表柜面 | 服务端实现 `control.Panel`，菜单共用 `ControlMenu`；画面用 `scene.PanelArt`，界面继承 `control.client.PanelScreen`（旋钮、指针、横杆的手法都在里面） |
| 用万用表调得准零点的仪表 | 方块实体实现 `signal.TestLeadsItem.Trimmed` |
| 放电有限度的储能 | `network.EnergyBuffer.dischargeWatts()` |
| 不是设备、也量得出来的东西（河水、土、冰） | `measure.Measures.register((level, pos, 量) -> 值或 NaN)`，后登记的先问 |
| 自己做一件仪器、一只表 | 取真值只用 `measure.Measures`，变成读数用 `measure.Gauge`；现成的量程在 `measure.Gauges` |
| 状态行里要写冷热、酸碱、电压、电流、比重 | `knowledge.Senses` 的同名方法，不直接写数；设备自带的表用 `Senses.dial / atmDial / atmText` |
| 试样、一叠料、读数要记来历（时间、地点、第几炉） | `measure.Stamps.at(level, pos)`，炉子的炉次自己带上；记在物品上用组件 `KnowledgeModule.SAMPLED`（料签、取样勺写的都是它），化验单会抄过去 |
| 看一遍存着气体的密闭空间（格子、气体），按里面的东西做事（爆鸣） | `Atmosphere.forEachPocket(level, visitor)`；取走气体用 `Atmosphere.take` |
| 动仓库里的东西 | 工人用他走得到的那几处：`Profession` 的 `fetch`、`deposit`、`equip`、`available`，要自己挑就 `worker.stores()` 加 `visit`；整个聚落的账（口粮、工钱、集市、价格）才用 `settlement.store(level)` |
| 问一个区块此刻有没有人值班（当作有玩家在旁边） | `settler.Watches.watched(level, 区块)` |
| 新职业 | 继承 `settler.Profession`，`Professions.register`；工位、`plan` 返回下一步；夜里也干活、一个工位要几个人、别的不能指派的理由各有一个方法；"带徒弟"的凭据物覆写 `proof(ItemStack)`，或直接调 `Mastery.grant / grantNear`（移民模块） |
| 工人操作只收 `Player` 的设备 | `settler.Hands.click / with`：借假玩家走玩家点击的同一段代码（移民模块） |
| 抄书人写得出的书：附魔、要做成过的事、学堂里谁照着学 | 数据 `data/<ns>/trtr/scribe/*.json`，格式见 `settler.ScribeBooks`；没有物品可以作证的事，做成时调 `Mastery.grant(level, player, "<名字>")`，数据里写 `{"trade": "<名字>"}`。他用的纸、墨、皮革是物品标签 `trtr:scribe/sheets`、`ink`、`binding`（[048](048-scribe.md)） |
| 自己的设备也能录配料单 | `settler.ChargeSheets.registerDevice(谓词)`；`FurnaceBlockEntity` 派生的炉窑和容器默认就能录（移民模块） |
| 能灌油断路器的油（以后变压器也用） | 物品标签 `trtr:insulating_oil` |
| 物品的价值 | 数据 `data/<ns>/trtr/economy/*.json`：`values` 里写物品、`#标签`、`~物质 id`（每 mol）、`~~元素符号`（每 mol 游离态）的种子，`routes` 里写工艺路线；合成配方自动成为路线；代码里 `Economy.registerRoute`。带成分的物品按成分定价，不用另写（移民模块） |
| 行商货物 | 数据 `data/<ns>/trtr/trader_goods/*.json`（`item`、`count`；可带 `contents`：物质 id → mol，`distance`：从多少格外来，`since`：工业制品从哪个文明等级起世上才有），或 `TraderGoods.register`（移民模块）；行商牵来的牲畜写在同一个文件的 `animals`（`entity`、`count`、`distance`），价值种子的键是 `entity:<实体 id>`。这一趟带不带由 `settler.Trading.pack` 定 |
| 居民和邻镇用得上的东西 | 物品标签 `trtr:settler/market/light`、`tools`、`metal`、`medicine`、`repair`，以及 `trtr:settler/clothing`、`pottery`、`salt`；`market/food` 是有余钱时买的好吃的，`settler/meat` 是自带盐分的肉鱼奶。口粮和柴火不用登记。用掉多快在 `process.HouseholdRules` |
| 一件东西有多重 | `component.Weights.kg / kgEach`，车、船、索道、搬运只问它。没有成分也没有合成配方的东西用 `ItemWeights.raw(物品, 千克)` 报一个 |
| 运费、一条路有多长多好走 | `process.Freight.cheapest(Way)`、`process.Way`；聚落去邻镇的路 `Settlement.landWay / waterWay` |
| 邻镇缺什么、有什么、付得起多少 | `settler.Towns.wants / stock / ask / bid / means`；买卖用 `sell / buy / payOut`，账自己会平 |
| 聚落认识哪些镇子、去那里的路、哪座镇子出这样东西、订了几件 | `Settlement.towns / landWay(town) / waterWay(town)`，`settler.Towns.sellers / ordered / name` |
| 一样用电、带动的设备停了会怎样，落在几个人头上；塌了的哪块先修 | `town.Stakes.of(level, pos)`、`ofBlock(state)`；自己的设备 `Stakes.register(Judge)`。说的是后果，不是拉闸的次序 |
| 聚落里哪儿打得上水、有哪些床 | `settler.Amenities.of(level, settlement)`，一分钟扫一遍；刚盖好要马上算数就 `forget` |
| 照着一块地方的样子再造一座、对比少了哪块 | `town.Drawing.survey / matches / cost`，存在 `town.Drawings` |
| 牌子上写字，逐行上色 | 方块实体实现 `yard.Notice`，在 `YardClient` 登记一行 |
| 铸币从一处到另一处 | `settler.Purse`：里面是真的物品，`put / draw` 只搬不生 |
| 道路、围墙、找零、防护 | 方块标签 `trtr:settler/road/earth\|gravel\|paved`、`trtr:settler/walls`；物品标签 `trtr:settler/small_change`、`trtr:settler/priced_by_contents`、`trtr:settler/not_tradeable`；居民认 `trtr:protective/apron\|gloves\|mask`（移民模块） |
| 水力锻锤能锤的东西 | 方块实体实现 `power.HammerTarget`（锻造模块的砧已实现）；水力风箱吹任何 `forge.BlastTarget` |
| 鞣池的石灰、榨机的油料、打谷磨粉的谷物、铅釉与铅玻璃的铅、盐釉的盐 | 物品标签 `trtr:tanning_lime`、`trtr:oil_seeds`、`trtr:grain`、`trtr:glaze/lead_flux`、`trtr:glaze/salt`，各模块在自己的生成脚本里追加 |
| 失蜡法的新形状 | `TRTRItems.CastShape` 加一项（`BELL` 是先例），`CrucibleFurnaceBlockEntity.registerCastResult` 决定浇出什么 |
| 一桶清水、一桶奶 | 原版铁桶在这里做不出来。代码里用 `fluid.WaterPails.full / empty / emptied / filled` 和 `life.MilkPails.isMilk`，不要直接比 `Items.WATER_BUCKET`；配方里用 `trtr_gen.WATER_PAIL`、`MILK_PAIL` |
| 电弧炉反应表里加反应 | `ElectricReactions.registerArcReaction` |
| 电阻炉里装齐了、烧到某个温度保温一分钟的活（石英玻璃） | `ElectricFurnaceBlockEntity.registerSoak` |
| 窑和多膛炉里跟着一起烧的硫化物 | `Roasting.registerRoasting` |
| 把一块接好线的电路板认成芯片的图纸 | `semiconductor.ChipDesign.registerSource`，见 [044](044-semiconductors.md) |
| 管式炉料舟通别的气也能做的反应（Brin 法通氧） | `TubeFurnaceBlockEntity.registerGasReaction` |
| 能倒在地上成堆的散料；堆里的粗细、怕水、自热 | 物品标签 `trtr:bulk`，`trtr:bulk/grains`、`bulk/powder`、`bulk/washes_away`、`bulk/self_heating`；颜色取物品成分或 `stockpile.PileLooks` 的表（堆场模块） |
| 机器往空地上倒料 | `stockpile.Piles.tip(level, pos, stack)`，返回 false 就照旧抛掉落物（堆场模块） |
| 问"这里冷不冷、是不是冬天、风大不大"；换掉气候实现（季节模组） | `compat.api.Climate.isFreezing / isWinter / windFactor / seasonK`（要问几度用 `Atmosphere`，同一把尺）、`Climate.set(Service)` |
| 遍历玩家随身的东西（自动取料、找工具、认仪器），把成品交给玩家 | `haulage.Carried.of(player)`：物品栏接着背包，一个 `Container`，每样只出现一次，就地改了物品再调 `setChanged()`；`Carried.give`。不要直接遍历 `player.getInventory()` |
| 一张台子用料时，把旁边架上、箱里的也算上 | `storage.Nearby.of(player, pos)`，用法和 `Carried.of` 一样，当场用、不要留着；界面要显示旁边有什么，再登记一次 `Nearby.bench(菜单类, 菜单 -> 台子的位置)` |
| 从聚落的仓库里取东西 | `settler.Store`：`settlement.store(level)`，工人用 `SettlerEntity.stores()`。别人预留的、合同要的它自己会扣掉，不要绕过它去翻箱子。行当里整份领料用 `Profession.kit`，单样用 `fetch` |
| 列出一处地方拿得走的货（运输工具自己装货） | `settler.Store.around(level, pos, reach, height, 谁, 许不许进这个聚落, 箱子能不能用, 是不是往外运)` |
| 邻镇把哪座矿床挖掉了几成 | `settler.Workings.taken(level.dimension(), deposit.seed())`，0～1，任何线程都能问 |
| 在界面里放玩家的背包 | 带随身 36 格的容器界面自动就有，摆在右边。要自己安排位置：菜单构造里 `PackSlot.all(player).forEach(this::addSlot)`，界面里 `haulage.client.ScrollSlots`（用法在类注释里），窄窗口的列数用 `PackLayout` 算。只要读写内容就用 `PackContainer.of(player)` |
| 另一种背包 | 在 `HaulageModule` 里加一行 `pack(名字, 格数)`，再写生成脚本里的模型、配方和译文。界面、拾取、取料、背上的样子都不用改（物品组件里最多存 256 格，这是原版的格式） |
| 玩家穿着什么、是否穿着某类防护；在玩家地图上记一个地点 | `ProtectiveSlots.worn / wearing`（标签 `trtr:protective/*`）；`Sites.mark(player, pos, kind[, label])` |
| 一抽一封就成的玻璃器 | `VacuumPumpBlockEntity.registerBlank(毛坯, 成品)`（汞柱真空泵） |
| X 射线的剂量 | `vacuum.XRays.registerBeamListener`；登记以后默认的烫伤就不再结算 |
| 按成分取料、只用掉一份的合成 | 原料 `trtr:holds`（物质、mol、占比），配方类型 `trtr:portioned`（剩的退回来） |
| 有寿命的灯 | 方块实体实现 `electric.LampBlock.Worn`，烧断后电工会换 |
| 新的电路元件 | 物品带 `circuit.Part` 组件，电工台、机器、图纸都认；屏极散热按 `Parts.ratedWatts` |
| 读完数据包后再增删禁用配方 | `DisabledRecipes.registerAdjuster` |
| 能烧的新物质（油田气、烯烃、油雾） | `Combustion.register(物质, J/mol)`：碳硫按化学式变 CO₂、SO₂ |
| 接轴的机器、动力源；额定转速、阻力矩、惯量 | 继承 `power.MechanicalBlockEntity`，怎么写见 [026](026-network-api.md#机械结算)；常数在 `process.Shafting` |
| 新皮带拉得动多少 | `PulleyBlockEntity.registerBelt(物品 id, N)`，物品另加标签 `trtr:drive_belts` |
| 会磨的东西 | 规律只在 `process.Wear`：滑动 `rubbed`，啃料 `ground`，炉衬 `brick`；机器自己只记失去了多少。刀刃钝了写 `forge.Workpieces.setWear`，有尺寸的零件磨松了直接改它的尺寸 `fit.Parts.sized` |
| 接轴机器的轴承：上油、磨损、拆修 | 继承 `MechanicalBlockEntity` 就有（`journal()`）。泵和气缸覆写 `leaks()`，松了就少出活；自己有油底壳的覆写 `sump()`。铁机器换得上的瓦加标签 `trtr:bearing_shells`，滚动的再加 `trtr:rolling_bearings` |
| 活塞一下一下推着轴的机器 | 覆写 `pulses()`，给出一转推几下的那几档（`process.Torsion` 里有四冲程、单作用、双作用、双曲柄四种现成的）；轴系共振、物品提示、听棒的敲击声都从这里来。大转子覆写 `inertia()`，特别软、特别硬的部件覆写 `stiffness()` |
| 有活塞的机器 | 覆写 `piston()`，给出 `process.Packing.Duty`：缝里漏得多快、每秒正经送多少、多热、出厂塞的是哪一种。磨损、漏、换填料、检修牌都在基类；`leaks()` 为真的自动少出活，自己算汽耗的读 `kept()`。漏的不是气就覆写 `leaking()` |
| 机器自己会抖（锤、单缸机） | 覆写 `beat()`，合轴跳几毫米；听棒和振动测点（`Quantity.VIBRATION`）都从 `MechanicalBlockEntity.heard()` 来 |
| 直流电机的电刷 | 继承 `WoundMachineBlockEntity`，`commutated()` 返回 true，每秒调 `wearBrushes()`，`brushesSpent()` 时断电 |
| 靠人推、牲口拉的东西走多快、费多少饭 | `process.Muscle.Beast.paceAgainst(阻力)`，乘 `Muscle.STRIDE` 是格每秒；功换疲劳用 `Muscle.exhaustion`；哪种动物是哪种牲口问 `SourceBlockEntity.beast(实体)` |
| 凸轮轴带的机器 | `pushedBy()` 是顶着它的凸块，`lifted(ratio)` 是这一秒顶了几次，阻力用 `Cam.torque` |
| 被腐蚀的金属容器能补 | 实现 `fluid.Patching.Walled` |
| 人手、牲口干的活累多少 | `process.Muscle.exhaustion(焦, 手臂或腿)`；牲口的力和步子在 `Muscle.Beast` |
| 甑上算精馏柱节的方块 | `VesselBlockEntity.registerColumn(谓词)`；分离度见 `process.Fractionation`，连续塔另见 `process.FractionatingTower` |
| 新轮胎 | `engine.Tyres.register(物品, Tyre)` |
| 能当机油的物品；液体油按沸点和热值自动认作汽油、柴油、机油 | 物品标签 `trtr:engine_lubricants`；`process.EngineRules.isFuel / isLubricant / unsuited` |
| 头顶排气、侧面进气的设备放废气 | `Atmosphere.releaseUp(level, pos, 气体)` |
| 另一种机车 | 继承 `haulage.Locomotive` |
| wiki 里新矿床的名字；没有配方和工序的物品怎么来 | `scripts/export_wiki.py` 的 `DEPOSITS`、`BY_HAND` |
| 自己的东西有放射性；报一个源，或一束射线（X 光管）；某处的剂量率 | `radiation.Radioactivity.register(物品, 一米外 mSv/h)`；`RadiationField.report(level, pos, 强度, 刻)`，`RadiationField.beam(level, pos, 方向, 强度)` 每秒报一次；`RadiationField.at`。照到的人自动记剂量（[045](045-nuclear.md)） |
| 射线照相看得出什么 | `radiation.Radiography.register(工件, 看见什么)`；X 光管直接调 `expose` |
| 一堆散料在合成格里分成一份一份有名字的物品 | `radiation.PortioningRecipe.register` |
| 自己的带耐久的物品能附魔、能修 | 覆写 `getEnchantmentValue(ItemStack)`、`isValidRepairItem`，都交给 `arms.Upkeep`；再把物品加进原版的 `minecraft:enchantable/*` 或 `minecraft:swords` 一类标签（ADR-008） |
| 新的锻件（甲片一类，不是工具头） | `process.Forging.Product` 加一行，`Workpieces.registerProduct(成品, 物品)`；物品用 `forge.HotItem` |
| 合成里要某个牌号的合金钢锻件 | 原料 `trtr:steel_stock`（`item`、`grade`：steel、alloy、spring、high_speed、manganese；`tempered`：要淬火、回火过） |
| 拼起来的成品按最软的那片料定好坏 | 配方类型 `trtr:arms_assembly` |
| 自热烧结瓶里烧别的压坯；电阻炉里一件换一件地烧成 | `SinteringBottleBlockEntity.registerBlank`；`ElectricFurnaceBlockEntity.registerFiring(坯, 温度, 成品)` |
| 不生火、从外面给锅炉送热 | `SteamRules.Boiler.heat(焦耳)`，返回收下的 |
| 锭子能纺（或冷拉）的新纤维 | `LifeItems.SpindleItem.registerSpun(纤维, 产物)`（聚合物模块的尼龙丝在用） |
| 织机织的新纱 | `LifeBlocks.BatchBlock.registerWeave(纱, 布)`；一批只装一种，方块状态 `kind` 记着装的是哪种 |
| 居民过夜时替他治病（医馆拿仓库里的药） | `settler.SettlerEntity.registerNightCare`：养好、记新伤之后结算，返回替他好掉的天数（移民模块） |
| 自己的设备算冷源；发酵罐收的淀粉料 | 方块标签 `trtr:machines/cold_store`，问某一格此刻冷不冷用 `ColdRooms.coldSource`；物品标签 `trtr:fermenter_feed`（药品模块，[050](050-medicine.md)） |
| 这里几度：设备向哪个温度趋近、没记温度的料的初温、仪器的读数 | `Atmosphere.ambientK(level, pos)`，含冷库和盘管（制冷模块用 `setCoolant` 装上，[051](051-refrigeration.md)）；水溶液用 `liquorK`（停在冰点）；按天结算的（化冰、腐坏、作物）用 `dailyK`；冷却水和清水用 `waterK`；不看冷源的自然气温 `naturalK`。没有世界时用 `process.AirTemperature`。`Heat.AMBIENT_K` 只当物料入库的标称温度，意思是“和周围一样” |
| 这里多潮、东西晾得多快、水靠蒸发最多凉到几度 | `Atmosphere.humidity`（相对湿度 0～1）、`dryingPower`（平原平均的天气是 1）、`wetBulbK`（冷却塔、喷淋的底线）；没有世界时用 `process.AirTemperature` 里的同名公式 |
| 在任意气温下试算一座炉子 | `FurnaceParams.withAmbient(K)`，再用 `FurnaceModel.startAt(K)` 定初温；`FurnaceBlockEntity.ambientK()` 是它周围此刻的气温 |
| 热工件在多冷的空气里凉 | `Workpieces.setTemperature(物品, K, 刻, 气温)` |
| 自己的设备能让蒸发器盘管当夹套冷；自己的材料算保温墙 | 方块标签 `trtr:cold/jacketed`、`trtr:cold/insulation` |
| 问一个地方算不算在开着的冷库里、库温多少 | `cold.ColdRooms.coldStore(level, pos)`、`ColdRooms.temperatureK`；物品标签 `trtr:machines/cold_store` 是认得出的那件机器 |
| 取水、放水、往水里排热；流量、流速、上下游、咸淡、封冻、水质 | `water.Waters`，见 [058](058-water.md)。不要自己数水源格。污染仍走 `Pollution.spill / addWastewater / addSludge / addNutrients / addMercury`，它们记进同一本账 |

缺扩展点时，在公共类里**加一个新的登记方法**（追加，不改已有行为），并在本表补一行。

## 外观的做法

- **外观取自设备的实际状态。** 方块实现 `block.Looks.Source`，方块实体在 `setChanged()` 里调用 `Looks.refresh(this)`。液位、冷热、部件装卸和启停等能分档辨认的状态，只在换档时更新方块并通知客户端。精确读数留给仪器。
- **不用原版的 `lit` 表示“在运转”**：下面的方块带 `lit` 会被上面的设备当成火。
- **看得出的差别先分档进方块状态，几样东西任意混着的才用方块实体渲染器。** 每样分几档，与朝向、火色一乘就是几千种状态。坩埚里的矿、渣、炭、金属比例连续，金属又各有颜色，陶窑四格各装各的，这两处由服务端算出粗略的图样，变了才发一次。
- **按玩家要判断的事选画法。** 只需区分启停时，沿用运动模糊或行程残影贴图。要看轴的快慢、皮带打滑或风箱行程时，让相应部件随工况运动（转动件用 `turning_states` 和 `power.client.ShaftClient`）。客户端按需补间，避免每刻同步整台设备的数据。
- **持续状态在特效结束后仍要看得见。** 例如火星散尽后还能从柴堆断面辨认炭化程度。见[物体如何表现状态](022-knowledge-and-instruments.md#物体如何表现状态)和[状态反馈的手动验收](032-client-verification.md#状态反馈的手动验收)。
- **成分决定颜色**的物品，一张灰度的物体加一层不染色的描边，颜色取主要物质。金属块和散料再由成分决定是锭、块、罐还是晶体（`process.ProductForm`）。
- 旧存档里没有的属性按默认值读入，下一次 `setChanged` 补上，所以新增属性的默认值要取“空、无、停”。

## 登记 id 之前

各模块共用 `trtr` 命名空间，id 不能重复，重复会让整个模组加载失败。登记前先在集成分支上搜一遍：

```
git grep -n '"<id>"' feat/full-chain -- 'src/main/java'
```

通用名（`millstone`、`salt`、`barrel`、`flour`、`ochre` 这类）最容易撞。已有同名物品时直接引用对方的公共字段；对方还没合并时，起一个带本模块语义的名字。

## 不要做的事

- 不改已有公共文件的既有逻辑、格式和顺序；不重排 import；不重命名已有 id。
- 不手改 `assets/trtr/lang/*.json` 和共享标签文件，它们由生成脚本写。译文和标签写在自己的生成脚本里。
- 不改别的模块的测试来让自己的通过。
- 不新增外部依赖。
- 没有贴图时模型照常引用 `trtr:item/<id>`、`trtr:block/<id>`，贴图另行绘制；不复制原版贴图文件。

## 测试

- 写少写宽。只测会真坏掉的功能：流程走通、守恒、存档读回、随机生成可复现。
- 不测：某个具体数值、配方逐条能合成、朝向和外形、贴图和排版，以及本来就随机的结果。为了让测试通过而改数值或挑种子，说明这条测试该删。
- 规则先用 JUnit 跑通（几秒），再接方块。
- 游戏测试参考 `M2GameTests`：用 `FakePlayer`，直接调用 `stepSecond()` 推进，不等真实时间。
- **跑没跑通只看日志里的 `All N required tests passed`。**

## 完成标准

```
./gradlew.bat build runGameTestServer --console=plain
python scripts/check_reactions.py
python scripts/check_resources.py
```

三条都通过，且日志里没有本模块资源的加载错误。按这个次序跑：`check_resources.py` 要读游戏测试写出的登记表。改了文档再跑 `python scripts/check_doc_links.py`。

不要直接启动游戏客户端：要看画面用 [032](032-client-verification.md) 的隐藏桌面。

NeoForge 与 Minecraft 的签名查 `build/moddev/artifacts/neoforge-<版本>-sources.jar`（首次构建后生成），不凭记忆。

# 模块开发约定

011～023 的内容分模块实现。本文件是给实现者（人或代理）的规则，目的是让多条线并行而不互相冲突。

## 一个模块包含什么

| 部分 | 位置 | 说明 |
|---|---|---|
| 规则 | `com.trtr.chem`、`com.trtr.process` 下的**新文件** | 纯 Java，不依赖 Minecraft；数值进、数值出 |
| 内容登记 | `com.trtr.<模块名>` 包，入口类带 `@Module` | 物品、方块、方块实体、组件、事件 |
| 数据生成 | `scripts/generate_<序号>_<模块名>_data.py` | 配方、模型、战利品、标签、世界生成、译文；用 `scripts/trtr_gen.py` 的助手 |
| 单元测试 | `src/test/java/com/trtr/...` 新文件 | 设计文档里的每张参考值表对应断言 |
| 游戏测试 | `src/gameTest/java/com/trtr/<模块名>GameTests.java` | 每台设备一条完整流程，加防复制、防丢料检查 |
| 文档 | 对应规格文档末尾的"实现状态" | 只写已实现并有测试的部分 |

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
| 新物质 | `TRTRSubstances.define(id, 化学式, 熔, 沸, 颜色, 密度)`，写在模块自己的物质类里；同步加进 016 的物质表 |
| 新反应 | 模块自己的类里 `Reaction.of(...)`；同步加进 016 的反应表并跑 `scripts/check_reactions.py` |
| 工具硬度、岩石硬度、速度系数 | `RockHardness.registerTool / registerRock / registerSpeedFactor` |
| 陶窑里的新转变 | `KilnRecipes.register(Rule)` |
| 不带组件的物品的默认成分 | `Compositions.registerDefault` |
| 坩埚里的新金属、新反应、可装入的新物品 | `Crucible.registerMetalPhase`、`Crucible.setReactions`、`CrucibleFurnaceBlockEntity.registerChargeable` |
| 金属液的液相线公式 | `Crucible.setLiquidus` |
| 某种金属液浇进某种范得到的物品 | `CrucibleFurnaceBlockEntity.registerCastResult` |
| 组装成品工具时改写组件（按合金重算耐久等） | `ToolAssemblyRecipe.registerFinisher` |
| 往方块上泼水、泼水后的回调 | `JarItem.pourWater`、`JarItem.registerPourListener`（青铜模块） |
| 物品提示 | 模块自己订阅 `ItemTooltipEvent` |
| 捣矿机、磨盘、锯的新配方；水力锻锤和捣矿机碎出的料出机前再加工（标粒度） | `PowerRecipes.registerStamping / registerMilling / registerSawing`、`PowerRecipes.registerCrushFinisher`（选矿模块） |

缺扩展点时，在公共类里**加一个新的登记方法**（追加，不改已有行为），并在本表补一行。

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

## 完成标准

```
python scripts/check_reactions.py
./gradlew.bat build runGameTestServer
```

两条都通过，且游戏测试日志里没有本模块资源的加载错误。报告时分别说明：已实现并有测试的、已实现但只有规则测试的、设计里有但没做的。

## 验证手段

- NeoForge 与 Minecraft 源码：`build/moddev/artifacts/neoforge-21.1.248-sources.jar`（首次构建后生成）。接口签名以它为准，不凭记忆。
- 规则先用 JUnit 跑通（几秒），再接方块。
- 游戏测试参考 `M2GameTests`：用 `FakePlayer`，直接调用 `stepSecond()` 推进炉窑，不等真实时间。
# 模块开发约定

011～023 的内容分模块实现。本文件是给实现者（人或代理）的规则，目的是让多条线并行而不互相冲突。

## 一个模块包含什么

| 部分 | 位置 | 说明 |
|---|---|---|
| 规则 | `com.trtr.chem`、`com.trtr.process` 下的**新文件** | 纯 Java，不依赖 Minecraft；数值进、数值出 |
| 内容登记 | `com.trtr.<模块名>` 包，入口类带 `@Module` | 物品、方块、方块实体、组件、事件 |
| 数据生成 | `scripts/generate_<序号>_<模块名>_data.py` | 配方、模型、战利品、标签、世界生成、译文；用 `scripts/trtr_gen.py` 的助手 |
| 单元测试 | `src/test/java/com/trtr/...` 新文件 | 设计文档里的每张参考值表对应断言 |
| 游戏测试 | `src/gameTest/java/com/trtr/<模块名>GameTests.java` | 每台设备一条完整流程，加防复制、防丢料检查 |
| 文档 | 对应规格文档末尾的"实现状态" | 只写已实现并有测试的部分 |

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
| 新物质 | `TRTRSubstances.define(id, 化学式, 熔, 沸, 颜色, 密度)`，写在模块自己的物质类里；同步加进 016 的物质表 |
| 新反应 | 模块自己的类里 `Reaction.of(...)`；同步加进 016 的反应表并跑 `scripts/check_reactions.py` |
| 工具硬度、岩石硬度、速度系数 | `RockHardness.registerTool / registerRock / registerSpeedFactor` |
| 陶窑里的新转变 | `KilnRecipes.register(Rule)` |
| 不带组件的物品的默认成分 | `Compositions.registerDefault` |
| 坩埚里的新金属、新反应、可装入的新物品 | `Crucible.registerMetalPhase`、`Crucible.setReactions`、`CrucibleFurnaceBlockEntity.registerChargeable` |
| 物品提示 | 模块自己订阅 `ItemTooltipEvent` |
| 多个模块都会用到的物质 | `TRTRSubstances.defineIfAbsent(...)`：已登记则返回已有的，不抛重复 id |
| 新的炉窑（单方块或自由砌筑） | 继承 `FurnaceBlockEntity` 或 `MultiblockCoreBlockEntity`，见 025 |
| 新燃料（焦炭、煤） | `FurnaceFuel.register` + `FurnaceBlockEntity.registerFuel(燃料, 物品)` |
| 炉料的酸碱性 | `SlagChemistry.register(物质 id, 每 mol 碱度)` |
| 新的炉壁材料、炉门、内膛里允许的方块 | 生成脚本里往方块标签 `trtr:refractory/tier_1..5`、`trtr:lining/acidic\|basic`、`trtr:mortar_bonded`、`trtr:furnace_opening`、`trtr:furnace_interior` 追加 |

缺扩展点时，在公共类里**加一个新的登记方法**（追加，不改已有行为），并在本表补一行。

## 不要做的事

- 不改已有公共文件的既有逻辑、格式和顺序；不重排 import；不重命名已有 id。
- 不手改 `assets/trtr/lang/*.json` 和共享标签文件，它们由生成脚本写。译文和标签写在自己的生成脚本里。
- 不改别的模块的测试来让自己的通过。
- 不新增外部依赖。
- 没有贴图时模型照常引用 `trtr:item/<id>`、`trtr:block/<id>`，贴图另行绘制；不复制原版贴图文件。

## 完成标准

```
python scripts/check_reactions.py
./gradlew.bat build runGameTestServer
```

两条都通过，且游戏测试日志里没有本模块资源的加载错误。报告时分别说明：已实现并有测试的、已实现但只有规则测试的、设计里有但没做的。

## 验证手段

- NeoForge 与 Minecraft 源码：`build/moddev/artifacts/neoforge-21.1.248-sources.jar`（首次构建后生成）。接口签名以它为准，不凭记忆。
- 规则先用 JUnit 跑通（几秒），再接方块。
- 游戏测试参考 `M2GameTests`：用 `FakePlayer`，直接调用 `stepSecond()` 推进炉窑，不等真实时间。
# 模块开发约定

011～023 的内容分模块实现。本文件是给实现者（人或代理）的规则，目的是让多条线并行而不互相冲突。

## 一个模块包含什么

| 部分 | 位置 | 说明 |
|---|---|---|
| 规则 | `com.trtr.chem`、`com.trtr.process` 下的**新文件** | 纯 Java，不依赖 Minecraft；数值进、数值出 |
| 内容登记 | `com.trtr.<模块名>` 包，入口类带 `@Module` | 物品、方块、方块实体、组件、事件 |
| 数据生成 | `scripts/generate_<序号>_<模块名>_data.py` | 配方、模型、战利品、标签、世界生成、译文；用 `scripts/trtr_gen.py` 的助手 |
| 单元测试 | `src/test/java/com/trtr/...` 新文件 | 设计文档里的每张参考值表对应断言 |
| 游戏测试 | `src/gameTest/java/com/trtr/<模块名>GameTests.java` | 每台设备一条完整流程，加防复制、防丢料检查 |
| 文档 | 对应规格文档末尾的"实现状态" | 只写已实现并有测试的部分 |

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
| 新物质 | `TRTRSubstances.define(id, 化学式, 熔, 沸, 颜色, 密度)`，写在模块自己的物质类里；同步加进 016 的物质表 |
| 新反应 | 模块自己的类里 `Reaction.of(...)`；同步加进 016 的反应表并跑 `scripts/check_reactions.py` |
| 工具硬度、岩石硬度、速度系数 | `RockHardness.registerTool / registerRock / registerSpeedFactor` |
| 陶窑里的新转变 | `KilnRecipes.register(Rule)` |
| 不带组件的物品的默认成分 | `Compositions.registerDefault` |
| 坩埚里的新金属、新反应、可装入的新物品 | `Crucible.registerMetalPhase`、`Crucible.setReactions`、`CrucibleFurnaceBlockEntity.registerChargeable` |
| 金属液的液相线公式 | `Crucible.setLiquidus` |
| 某种金属液浇进某种范得到的物品 | `CrucibleFurnaceBlockEntity.registerCastResult` |
| 组装成品工具时改写组件（按合金重算耐久等） | `ToolAssemblyRecipe.registerFinisher` |
| 往方块上泼水、泼水后的回调 | `JarItem.pourWater`、`JarItem.registerPourListener`（青铜模块） |
| 物品提示 | 模块自己订阅 `ItemTooltipEvent` |
| 打制界面的新形状、撤销用的工具 | `KnappingMenu.registerShape(Shape)`、`KnappingMenu.setUndoTool`（序号 0 永远是刃） |
| 石磨盘能碾的东西 | `Quern.register(输入, 产物)`（生活模块） |
| 会腐坏的食物及其保质期类别 | `Perishables.register(物品, Freshness.Kind)`（生活模块） |
| 肥料与土壤改良剂、肥力溢出的回调 | `Soils.registerFertilizer(物品, SoilRules.Fertilizer)`、`Soils.registerOverflowListener`（生活模块） |
| 新作物的养分需求 | `CropNeeds.register(方块 id, SoilRules.needs(...))` |
| 危害结算前查询玩家的防护 | `Protection.reduces(Player, Hazard)`、`Protection.canHandle(Player, 温度)`（生活模块） |
| 从气管收气的设备 | 方块实体实现 `fluid.GasReceiver`；`Atmosphere.release` 沿气路经过时交给它（合成模块追加） |
| 往气管放气的设备：让旁边的气管画出接头 | 方块标签 `trtr:gas_outlets`（流体模块）；收气的设备不用加。只影响外观 |
| 有正面的方块：朝向玩家、轮廓跟着转 | 继承 `life.FacingBlock(属性, 朝北时的轮廓)` |
| 往别的设备送气 | `synthesis.GasRouting.send(方块实体, 出口方向, 气体)`（合成模块） |
| 容器里的新水溶液反应 | `FluidReactions.AQUEOUS.register(反应)`，在模块 `init` 里调用（合成模块的做法见 `SynthesisReactions.installAqueous`） |
| 把钢水交给钢包合金化、浇锭 | `synthesis.LadleBlockEntity.pour(金属, K)`；合金钢的性能查 `chem.AlloySteel` |
| 气体散到露天时的回调（污染记账） | `Atmosphere.registerOpenAirListener`（流体模块） |
| 蚀穿的容器漏液时的回调 | `VesselBlockEntity.registerLeakListener`（流体模块） |
| 作物产量的外加乘数 | `Soils.registerYieldModifier`（生活模块） |
| 某处的污染量与各项后果；铅、砷负荷的出口 | `Pollution.at(level, pos)`、`Pollution.rustFactor / fishFactor / waterPh`、`Pollution.registerMetalLoadListener`（环境模块） |
| 算作固体废物、放 H₂S、流酸性矿水的方块；弄脏水的物品 | 方块标签 `trtr:waste/solid`、`trtr:waste/sulfide`、`trtr:waste/acid_generating`，物品标签 `trtr:waste/fouls_water` |
| 陶窑里一格物品转变那一刻的通知（排烟） | `KilnRecipes.registerFiredListener(FiredListener)` |
| 给玩家累加铅、汞、砷的慢性负荷 | `Toxicity.add(player, ChronicLoad.Kind, amount)`（铅银模块；受 `trtrChronicPoison` 控制） |
| 自己的设备冒铅烟、汞蒸气 | 方块实体实现 `Fumes.Source`；正上方有烟囱、烟道或气管就不伤人（铅银模块） |
| 接住本来要散到露天的气体、往浓度读数里加自己记的气体 | `Atmosphere.registerInterceptor`、`Atmosphere.registerSource`；`Atmosphere.take / amountIn / hasGas` 读写密闭空间（井巷模块追加） |
| 岩石被损伤打碎时的回调 | `RockBreak.registerShatterListener`（井巷模块追加） |
| 井下空气：查含氧、瓦斯比例，取所在的井下空间 | `MineAtmosphere.oxygenAt / methaneAt / spaceAt`；明火加进方块标签 `trtr:open_flames`（大火另加 `open_flames/large`），放瓦斯的方块加进 `trtr:firedamp_source` |
| 登记会渗水的采空区、读渗水量 | `MineDrainage.registerWorking / inflowPerMinute / reading` |
| 往容器默认反应表追加一条水溶液反应 | `FluidReactions.append(Reaction)`（化工模块追加） |
| 贴着气路收气的设备（铅室、转化器、碳化塔、漂白粉室） | 方块实体实现 `Atmosphere.GasAcceptor`（化工模块追加） |
| 设备运转时换模型、发光，但不算火源 | 方块状态 `block.RunningState.RUNNING`，方块实体里调 `RunningState.show(this, 是否运转)` |
| 只靠成分区分的物品：成分 → 形态（锭、珠、块、粉、晶体、罐、瓶）与颜色 | `process.ProductForm`；模型用 `trtr_gen.product_item_model`，在 `client.ProductClient` 登记 |
| 带几何和逐面 UV 的方块模型；不开客户端看模型、查引用 | `scripts/trtr_models.py`；`scripts/render_models.py`（`--check` 严格检查全部引用） |

缺扩展点时，在公共类里**加一个新的登记方法**（追加，不改已有行为），并在本表补一行。

## 不要做的事

- 不改已有公共文件的既有逻辑、格式和顺序；不重排 import；不重命名已有 id。
- 不手改 `assets/trtr/lang/*.json` 和共享标签文件，它们由生成脚本写。译文和标签写在自己的生成脚本里。
- 不改别的模块的测试来让自己的通过。
- 不新增外部依赖。
- 没有贴图时模型照常引用 `trtr:item/<id>`、`trtr:block/<id>`，贴图另行绘制；不复制原版贴图文件。

## 完成标准

```
python scripts/check_reactions.py
./gradlew.bat build runGameTestServer
```

两条都通过，且游戏测试日志里没有本模块资源的加载错误。报告时分别说明：已实现并有测试的、已实现但只有规则测试的、设计里有但没做的。

## 验证手段

- NeoForge 与 Minecraft 源码：`build/moddev/artifacts/neoforge-21.1.248-sources.jar`（首次构建后生成）。接口签名以它为准，不凭记忆。
- 规则先用 JUnit 跑通（几秒），再接方块。
- 游戏测试参考 `M2GameTests`：用 `FakePlayer`，直接调用 `stepSecond()` 推进炉窑，不等真实时间。

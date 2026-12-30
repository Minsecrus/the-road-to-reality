# 炉窑接口：自由砌筑扫描与通用炉窑模型

018 的"自由砌筑"和"通用炉窑模型"落到代码上的接口。竖炉、高炉、铅室、储气柜等后续模块在这上面搭，不要另写一套。M3a 的窑膛、玻璃窑、退火窑（`com.trtr.lime`）是三个现成的例子。

## 一、分层

| 层 | 类 | 依赖 Minecraft |
|---|---|---|
| 几何 | `com.trtr.multiblock`：`Cell`、`CellLookup`、`RefractoryTier`、`MasonryScanner`、`MasonryScan` | 否 |
| 热工 | `com.trtr.process`：`FurnaceFuel`、`FurnaceParams`、`FurnaceModel`、`SlagChemistry` | 否 |
| 接线 | `com.trtr.multiblock`：`MasonryTags`、`LevelCellLookup`、`StructureWatch`、`FurnaceBlockEntity`、`MultiblockCoreBlockEntity` | 是 |

前两层用 JUnit 测（`MasonryScannerTest`、`FurnaceModelTest`），第三层用 GameTest（`LimeGameTests`）。

## 二、扫描器

```java
MasonryScan scan = MasonryScanner.scan(cellLookup, seeds, options);
```

- `CellLookup.at(x, y, z)` 返回一格的 `Cell`：`OPEN`（可作内膛）、`WALL`（带耐温、酸碱性、是否砂浆）、`OPENING`（壁上的开口部件）、`SOLID`（不合格的实心方块）。`Cell.CORE` 是核心部件自身：算壁，但不参与耐温、砂浆、酸碱的统计。
- `seeds`：内膛的候选起点，按优先级排列。返回第一个成功的结果；都失败时返回第一个"有内膛但不合格"的失败。
- `Options`：`closed()` 要求六面封闭；`shaft()` 允许顶部敞口。再用 `withMinRating(K)`、`withMortarRequired(true)`、`withLimits(宽, 高)` 收紧。默认上限 11 × 11 × 16。

**洪泛**是六向的，从种子格出发，只进入 `OPEN` 格。越出"种子 ± (上限 + 1)"的范围即判为漏气。

**敞口**：允许敞口而不封顶的洪泛漏气时，从高到低给内膛加一个虚拟盖子，取仍然封闭的最高一层作为窑口，盖子以上不算内膛。所以竖井的有效高度是四周都砌齐的那一层；壁上某一层缺了一块，内膛就只算到缺口下面。底层有缺口或没有底，才是"没有封闭"。

**结果**（`MasonryScan`，不可变）：

| 字段 | 含义 |
|---|---|
| `failure`、`failureAt` | `NONE` 或失败原因；出问题的那一格 |
| `volume`、`height`、`widthX`、`widthZ` | 内膛格数与外廓 |
| `layerAreas`、`crossSection` | 每层面积（自下而上）；最宽一层的面积 |
| `openings`、`mouthArea`、`totalOpenings()` | 壁上的开口部件数；顶口面积；合计（顶口算一个） |
| `wallCount`、`surfaceArea` | 壁方块数；内膛朝外的面数 |
| `minRatingK`、`lining`、`mortared`、`doubleWalled` | 最低耐温；酸碱性（酸碱混砌记中性）；是否全部砂浆砌筑；每块壁后面是否还有一层壁 |
| `interior`、`walls` | 内膛和壁的坐标表 |
| `watches(x, y, z)` | 该格是否在失效监听范围内（成功时为内膛外扩两格，失败时为整个搜索范围） |

| 失败原因 | 判定 | 提示键 |
|---|---|---|
| `NO_INTERIOR` | 种子格都不是空格 | `message.trtr.masonry.no_interior` |
| `NOT_ENCLOSED` | 洪泛漏出搜索范围 | `…not_enclosed` |
| `WALL_NOT_RATED` | 围住内膛的方块没有耐温等级，或低于 `minRatingK` | `…wall_not_rated` |
| `TOO_LARGE` | 封闭，但超过尺寸上限 | `…too_large` |
| `NOT_MORTARED` | 要求砂浆而有干砌的壁 | `…not_mortared` |

### 方块标签

壁材属性全部来自方块标签，在生成脚本里用 `tag('block', …)` 追加：

| 标签 | 含义 |
|---|---|
| `trtr:refractory/tier_1` … `tier_5` | 耐温 1350 / 1500 / 1850 / 2000 / 2100 K；一个方块取它带的最高一级 |
| `trtr:lining/acidic`、`trtr:lining/basic` | 酸碱性；都不带是中性 |
| `trtr:mortar_bonded` | 砂浆砌筑。方块若有 `cured` 属性且为 false，暂不算 |
| `trtr:furnace_opening` | 开口部件（炉门、风口、观火孔）：挡住洪泛，计入开口数 |
| `trtr:furnace_interior` | 除空气外可算内膛的方块（火） |

## 三、通用炉窑模型

`FurnaceModel` 是可变状态，`FurnaceParams` 是不可变参数，`model.step(params, open)` 走一秒：

```
1 供气    自然抽风（烟囱格数）+ 鼓风（pump() 一次 5 秒，最多攒 10 秒）
2 燃烧    燃料层按份烧，火温最高的先烧；烧完的份数记入 burntCount
3 热平衡  T ← T + (目标 − T) × k，升温 k = 0.06，降温 k = 0.03
4 化学    内容物在 T 和进入炉料的 O2 下用 params.reactions 求解到稳态
5 相分离  气体排入 offGas()（密闭设备留在内容物里）；phase(SOLID/LIQUID/GAS) 按熔沸点分相
6 炉衬    T 超过耐温：每秒损耗 (T − 耐温)；T ≥ 1500 K 且炉料与炉衬酸碱相克：每秒再损耗相克的 mol 数
```

**目标温度** = 环境 + 净热功率 ÷ 散热系数，再取燃料冷风极限和设备上限中较小的：

```
净热功率 = 燃料火温 − 293 + 40 × 抽风格数 × 干砌系数 + 鼓风增量      （以参考散热下的温升计）
抽风格数 = min(烟囱或内膛高度, 设备上限, 燃料上限)
散热系数 = (0.7 + 0.3 × 双层壁 ? 0.7 : 1) × (1 + 0.05 × 多余的开口数)   （固定设备为 1）
```

| 燃料 | 单份燃烧 | 火温 | 鼓风增量 | 抽风上限 | 冷风极限 |
|---|---|---|---|---|---|
| 木柴 | 40 秒 | 1150 K | +100 K | 4 格 | 1400 K |
| 木炭 | 90 秒 | 1300 K | +250 K | 8 格 | 1750 K |

前四列就是 012 的燃料表。新燃料用 `FurnaceFuel.register` 登记，再用 `FurnaceBlockEntity.registerFuel(燃料, 物品)` 接上物品。

**参考值**（砂浆砌筑、单层壁、没有多余开口的竖井）：

| 内膛高度 | 木柴 | 木炭 | 木炭 + 鼓风 |
|---|---|---|---|
| 1 | 1190 | 1340 | 1590 |
| 3 | 1270 | 1420 | 1670 |
| 4 | 1310 | 1460 | 1710 |
| 5 | 1310 | 1500 | 1750 |
| 6 | 1310 | 1540 | 1750 |
| 8 及以上 | 1310 | 1620 | 1750 |

干砌时抽风减半：三格高的木炭窑是 1360 K。双层壁的三格木炭窑是 293 + 1127 ÷ 0.91 ≈ 1531 K。

**炉衬**：寿命 12000 K·秒（超温 40 K 撑 5 分钟）。`liningLeft(params)` 给出余量，`liningFailed(params)` 为真时由方块实体处置。碱度表在 `SlagChemistry`：CaO、MgO 每 mol +1，FeO、MnO +0.5，SiO₂ −1，P₂O₅ −3；已化合的硅酸盐为 0；用 `SlagChemistry.register` 追加。

**气氛**：`atmosphere()` 只分三档。有空气进入炉料为氧化；否则炉料里有 C 或 CO、或者风门关死闷着烧为还原；否则中性。

### 风门

`furnace_damper` 给一个风量系数 a（`FurnaceParams.Builder.damper`），没装是 1。炉子由 `FurnaceBlockEntity.air()` 找它：单方块炉子看四个侧面和正上方的烟囱柱（风门带标签 `trtr:chimney`，照样算一节），自由砌筑的看炉壁（算作壁，不算开口，不拉低壁材等级）；装了几扇以关得最小的为准。

| 档 | a | 净温升 × a^0.2 | 木炭陶窑（无烟囱） | 一份木炭 |
|---|---|---|---|---|
| 0 关死 | 0.35 | 0.81 | 1109 K | 257 秒 |
| 1 半开 | 0.7 | 0.93 | 1231 K | 129 秒 |
| 2 平常 | 1 | 1 | 1300 K | 90 秒 |
| 3 全开 | 1.25 | 1.05 | 1346 K | 72 秒 |

- a < 0.5 时炉料得不到氧（`chargeOxygenMol` 为 0），炉子冒黑烟（`smothered()`）。陶窑、窑膛里要空气的转变（按氧平衡判断，`KilnRules.needsAir`）停下，`KilnRecipes.registerSmothered` 登记的还原转变才进行：赤铁矿碎矿、精矿不掺炭就变磁铁矿。
- 鼓着风的时候风从风箱来，风门不起作用。块炼炉停风闷烧时，炭按 a 倍的速度烧。
- 高炉上 a 乘在鼓风机送来的风上，最多 1：关小就是慢风，料下得慢、铁出得慢，炉子不凉。
- 红石信号分四段摆四档；没有信号时由手调。电炉不受影响。

### 三种构造方式

```java
FurnaceParams.potteryKiln(烟囱节数)      // M2 陶窑：每节 +40 K，最多三节，不鼓风，充足空气
FurnaceParams.crucibleFurnace()          // M2 坩埚炉：可鼓风，开盖每步 0.15 mol O2，160 mol
FurnaceParams.masonry(scan)              // 自由砌筑：返回 Builder，几何与壁材已填好
        .blast(true)                     // 接受风箱
        .air(开门时 O2, 关门时 O2)        // FurnaceParams.EXCESS_AIR_MOL 表示充足空气
        .reactions(反应表)                // 不给则不做化学，物品由方块实体自己处理
        .contentsCapacity(mol)
        .sealed(true)                    // 密闭：气体留存
        .maxTarget(K)                    // 设备自己的温度上限
        .build();
```

陶窑、坩埚炉、锻炉（`forgeHearth(猛吹)`）就是前几组固定参数，共用基类 `SmallFurnaceBlockEntity`：只烧木柴和木炭，木柴一着就算进草木灰（`FurnaceModel.litCount / takeLit`），迁移以前写的存档照样读得进来（`furnacesFromBeforeTheSharedModelLoad`）。陶窑里装的是一件件物品，转变仍按件走 `KilnRules`；坩埚 `Crucible` 是模型内容物的一层看法（分相、倒铜、扒渣），单独算例用 `FurnaceModel.react(参数, 温度, 开口)` 走同一步。

## 四、方块实体基类

### `FurnaceBlockEntity`

单方块炉窑。持有一个 `FurnaceModel`（字段 `furnace`），负责存取档、每秒一步（`serverTick` 按位置错开）、`LIT` 方块状态同步、燃料物品。子类实现：

```java
public abstract FurnaceParams params();     // 当前参数
protected abstract void process();          // 模型步进之后处理物品
protected boolean isOpen()                  // 炉门或盖是否开着，默认 true
protected boolean canRun()                  // 返回 false 时炉子熄灭冷却
```

对外：`addFuel(fuel)`、`ignite()`、`pump()`、`stepSecond()`（测试直接调用）、`temperature()`、`fireColorText()`、`dropFuel()`。方块必须带 `BlockStateProperties.LIT`。

风箱：`com.trtr.lime.LimeEvents` 监听右键事件，出风口对着任何 `FurnaceBlockEntity` 的风箱都会调用它的 `pump()`，新炉子不用再接。

### `MultiblockCoreBlockEntity`

自由砌筑设备的核心。在上面的基础上加扫描器：

```java
protected abstract MasonryScanner.Options scanOptions();
protected abstract FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry);
protected abstract void spill();            // 炉衬耗尽或拆除时把炉料变成掉落物
protected List<BlockPos> seeds()            // 默认：核心上方，再四周，再下方
protected void onRescan(MasonryScan scan)   // 重扫后的回调
```

对外：`scan()`（缓存的结果，脏了就重扫）、`structureValid()`、`structureStatus()`（一行文字：失败原因，或内膛、耐温、砂浆、炉衬余量）、`markStructureDirty()`。

- **缓存与失效**：`StructureWatch` 监听 `BlockEvent.NeighborNotifyEvent`，更新落在 `scan.watches` 范围内就标脏，下次用到时重扫；另外每 60 步无条件重扫一次。用不发邻居更新的方式改方块的代码，自己调 `StructureWatch.blockChanged(level, pos)`。
- **结构无效**：`canRun()` 为假，炉子熄灭、冷却，`params()` 退回 `idleParams()`。
- **炉衬耗尽**：最不耐热的一块壁碎裂，调用 `spill()`，炉衬重置。

### 最小例子

```java
public class BloomeryBlockEntity extends MultiblockCoreBlockEntity {
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.shaft().withMortarRequired(true);
    }

    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.blast(true).air(0, 0).reactions(BloomeryRules.registry())
                .contentsCapacity(40 * scan.volume()).build();
    }

    protected void process() { /* furnace.contents() → 铁坯、渣 */ }

    protected void spill() { /* furnace.dump() → 掉落物 */ }
}
```

方块可以直接用 `com.trtr.lime.FurnaceCoreBlock`（朝向 + LIT + 燃料、点火、取放的交互），方块实体实现 `FurnaceStation` 即可。

## 五、没有做的

| 项 | 说明 |
|---|---|
| 散热系数按表面积 × 壁材导热 | 现在只区分单双层壁和开口数；`MasonryScan` 已经给出 `surfaceArea`、`volume`，要细化时改 `FurnaceParams.masonry` 一处 |
| 气氛按 O₂ : C 计算 | 现在是三档；燃料层的碳量（`FurnaceFuel.carbonMol`）已备好 |
| 热风、蓄热室 | 高炉的热风炉做了（炼铁模块自己算，`HotBlastStoveBlockEntity`）；通用炉窑的 `FurnaceFuel.ceilingK` 仍是冷风极限 |
| 结构强度（017 的"多方块高度上限"） | 未做，只有 11 × 11 × 16 的统一上限 |
| 核心上方悬浮显示失败原因 | 后来做了：知识模块的 `CoreStatus`，看向核心时显示结构和炉况；右键的提示照旧 |
| 陶窑、坩埚炉、锻炉迁到模型上 | 已实现，有测试；`ThermalBlockEntity` 已删 |

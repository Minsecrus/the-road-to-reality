# 炉窑接口：自由砌筑扫描与通用炉窑模型

自由砌筑和通用炉窑模型的接口（理由见 [018](018-machines-power-logistics.md)）。新炉窑都在这上面搭，不要另写一套。现成的例子：窑膛、玻璃窑（`com.trtr.lime`）、块炼炉（`com.trtr.bloomery`）、高炉（`com.trtr.ironworks`）。

## 一、分层

| 层 | 类 | 依赖 Minecraft |
|---|---|---|
| 几何 | `com.trtr.multiblock`：`Cell`、`CellLookup`、`RefractoryTier`、`MasonryScanner`、`MasonryScan` | 否 |
| 热工 | `com.trtr.process`：`FurnaceFuel`、`FurnaceParams`、`FurnaceModel`、`SlagChemistry` | 否 |
| 接线 | `com.trtr.multiblock`：`MasonryTags`、`LevelCellLookup`、`StructureWatch`、`FurnaceBlockEntity`、`MultiblockCoreBlockEntity` | 是 |

## 二、扫描器

```java
MasonryScan scan = MasonryScanner.scan(cellLookup, seeds, options);
```

- `CellLookup.at(x, y, z)` 返回一格的 `Cell`：`OPEN`（可作内膛）、`WALL`（带耐温、酸碱性、是否砂浆）、`OPENING`（壁上的开口部件）、`SOLID`（不合格的实心方块）。`Cell.CORE` 是核心部件自身：算壁，但不参与耐温、砂浆、酸碱的统计。
- `seeds`：内膛的候选起点，按优先级排列。返回第一个成功的结果；都失败时返回第一个"有内膛但不合格"的失败。
- `Options`：`closed()` 要求六面封闭；`shaft()` 允许顶部敞口。再用 `withMinRating(K)`、`withMortarRequired(true)`、`withLimits(宽, 高)` 收紧。默认尺寸上限在 `Options` 里。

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

失败原因分五种：没有内膛、漏气、壁材不合格、太大、没有砂浆。提示键是 `message.trtr.masonry.<小写的原因>`。

### 方块标签

壁材属性全部来自方块标签，在生成脚本里用 `tag('block', …)` 追加：

| 标签 | 含义 |
|---|---|
| `trtr:refractory/tier_1` … `tier_5` | 耐温等级（`RefractoryTier`）；一个方块取它带的最高一级 |
| `trtr:lining/acidic`、`trtr:lining/basic` | 酸碱性；都不带是中性 |
| `trtr:mortar_bonded` | 砂浆砌筑。方块若有 `cured` 属性且为 false，暂不算 |
| `trtr:furnace_opening` | 开口部件（炉门、风口、观火孔）：挡住洪泛，计入开口数 |
| `trtr:furnace_interior` | 除空气外可算内膛的方块（火） |

## 三、通用炉窑模型

`FurnaceModel` 是可变状态，`FurnaceParams` 是不可变参数，`model.step(params, open)` 走一秒：

```
1 供气    自然抽风（烟囱格数）+ 鼓风（pump() 攒几秒风量）
2 燃烧    燃料层按份烧，火温最高的先烧；烧完的份数记入 burntCount
3 热平衡  T 向目标温度弛豫；熄了火，目标就是周围的气温
4 化学    内容物在 T 和进入炉料的 O2 下用 params.reactions 求解到稳态
5 相分离  气体排入 offGas()（密闭设备留在内容物里）；phase(SOLID/LIQUID/GAS) 按熔沸点分相
6 炉衬    超过耐温、或与炉料酸碱相克，都损耗
```

环境由 `FurnaceParams.ambientK()` 给：默认 293 K，方块实体每秒换成当地气温，试算可以用 `withAmbient(K)` 填任意值。

**目标温度** = 环境 + 净热功率 ÷ 散热系数，再取燃料冷风极限和设备上限中较小的：

```
净热功率 = 燃料火温 − 环境 + 每格抽风 × 抽风格数 × 干砌系数 + 鼓风增量      （以参考散热下的温升计）
抽风格数 = min(烟囱或内膛高度, 设备上限, 燃料上限)
散热系数 = 烟气份额 + 炉壁份额（双层壁打折）+ 每个多余的开口
```

常数在 `FurnaceParams` 和 `FurnaceFuel`。新燃料用 `FurnaceFuel.register` 登记，再用 `FurnaceBlockEntity.registerFuel(燃料, 物品)` 接上物品。

**炉衬**：`liningLeft(params)` 给出余量，`liningFailed(params)` 为真时由方块实体处置。碱度表在 `SlagChemistry`，用 `SlagChemistry.register` 追加；已化合的硅酸盐是中性。

**气氛**：`atmosphere()` 只分三档。有空气进入炉料为氧化；否则炉料里有 C 或 CO、或者风门关死闷着烧为还原；否则中性。

### 风门

`furnace_damper` 给一个风量系数 a（`FurnaceParams.Builder.damper`），没装是 1。炉子由 `FurnaceBlockEntity.air()` 找它：单方块炉子看四个侧面和正上方的烟囱柱（风门带标签 `trtr:chimney`，照样算一节），自由砌筑的看炉壁（算作壁，不算开口，不拉低壁材等级）；装了几扇以关得最小的为准。

- 关到 `smothered()` 时炉料得不到氧（`chargeOxygenMol` 为 0），炉子冒黑烟。陶窑、窑膛里要空气的转变（按氧平衡判断，`KilnRules.needsAir`）停下，`KilnRecipes.registerSmothered` 登记的还原转变才进行。
- 鼓着风的时候风从风箱来，风门不起作用。
- 高炉上 a 乘在鼓风机送来的风上，最多 1：关小就是慢风，铁出得慢，炉子不凉。
- 红石信号分四段摆四档；没有信号时由手调。电炉不受影响。

### 三种构造方式

```java
FurnaceParams.potteryKiln(烟囱节数)      // 陶窑：不鼓风，充足空气
FurnaceParams.crucibleFurnace()          // 坩埚炉：可鼓风，开盖才进空气
FurnaceParams.masonry(scan)              // 自由砌筑：返回 Builder，几何与壁材已填好
        .blast(true)                     // 接受风箱
        .air(开门时 O2, 关门时 O2)        // FurnaceParams.EXCESS_AIR_MOL 表示充足空气
        .reactions(反应表)                // 不给则不做化学，物品由方块实体自己处理
        .contentsCapacity(mol)
        .sealed(true)                    // 密闭：气体留存
        .maxTarget(K)                    // 设备自己的温度上限
        .build();
```

陶窑、坩埚炉、锻炉（`forgeHearth(猛吹)`）就是前几组固定参数，共用基类 `SmallFurnaceBlockEntity`：只烧木柴和木炭，木柴一着就算进草木灰（`FurnaceModel.litCount / takeLit`），旧格式的存档也由它读。陶窑里装的是一件件物品，转变仍按件走 `KilnRules`；坩埚 `Crucible` 是模型内容物的一层看法（分相、倒铜、扒渣），单独算例用 `FurnaceModel.react(参数, 温度, 开口)` 走同一步。

### 点火前的试算

`process.FurnaceTrial` 给所有用 `FurnaceModel` 的炉子：把此刻的炉子抄一份（`FurnaceModel.copy`），照实际的步进推到火灭炉凉，答出成不成、还缺几份燃料、多久成、多久后凉到能取。它只认模型，没有另外的公式，所以改了热模型、气温或化学，试算不用跟着改。陶窑是第一个用它的，接别的炉子要给三样：

1. **怎么烧**：`FurnaceTrial.Setup`，参数用 `FurnaceBlockEntity.stepParams()`（每秒的步进也用它），要一直压风箱的给 `Tending.BLOWN`。
2. **装的什么、怎样算成**：`FurnaceTrial.Charge`。一件件保温的东西（坯、砖、石灰岩、玻璃）用 `WareFiring.load`，规则写成 `WareFiring.Wares`，实烧也走 `WareFiring.soak`。料化在炉膛里的（熔铜、炼钢）看着 `furnace.contents()` 写一个，`FurnaceTrialTest` 里有坩埚化铜的例子。
3. **改到最好是什么样**：给了它，才分得清“再改改”和“要换一种炉子”。

够不着要分开说，玩家的对策不同：`SHORT` 添柴就行，`TOO_COOL` 要改窑或换燃料，`TOO_HOT` 是只在一段炉温里焙得动的矿（方铅矿、辉铜矿）和再热就升华的焙砂（三氧化钼），`NO_AIR` 要开风门，`BEYOND` 要换炉子。界面上的话由 `scene.client.TrialWords` 统一说。

界面在客户端算，炉子用 `FurnaceNbt` 发过去，和存档是同一份写法。工人也问它：陶工按试算添柴，烧不到就不点火。

“烧成”的标准是 `KilnRecipes.finished`，它要在几个窑温上都问一遍，只问最热的会把上面那类生矿当成成品，漏斗一装进去就又抽走。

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

风箱：`FurnaceBlockEntity` 实现了 `forge.BlastTarget`，皮风箱和水力风箱都能吹，新炉子不用再接。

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

## 五、有意不做细的

| 项 | 理由和改法 |
|---|---|
| 散热按表面积 × 壁材导热 | 单双层壁和开口数已经分得出好坏。要细化时，`MasonryScan` 已经给出 `surfaceArea`、`volume`，只改 `FurnaceParams.masonry` 一处 |
| 气氛按 O₂ : C 计算 | 三档够用；需要更细的炉子（块炼炉、高炉）自己逐层求解 |
| 热风 | 高炉的热风炉自己算（`HotBlastStoveBlockEntity`），通用模型只有冷风极限 |
| 按材料强度限制高度 | 见 [017](017-materials.md) |

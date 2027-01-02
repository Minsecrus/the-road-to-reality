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
1 供气    自然抽风（炉排、烟囱、风门）+ 鼓风（pump() 一个冲程，blow(mol, K) 任意多、可以是热风）
2 燃烧    进来多少空气烧多少燃料，火焰最热的先烧；烧完的件数记入 burntCount
3 热平衡  燃料放的热 + 外来的热 − 烟气带走的 − 散掉的，剩下的加热炉体、装料（ware）和内容物
4 化学    内容物在 T 和进入炉料的 O2 下用 params.reactions 求解，吸多少热、放多少热当场记进炉子
5 相分离  炉料放的气进 offGas()，燃料的烟气进 flueGas()；phase(SOLID/LIQUID/GAS) 按熔沸点分相
6 炉衬    超过耐温、或与炉料酸碱相克，都损耗
```

热按焦耳走，没有“目标温度”这个设定：`params.targetK(燃料, 鼓不鼓风)` 只是把同一本账推到不再变化时的解，给界面和说明用。要紧的几样：

- **燃料**只有一份定义 `FurnaceFuel`：一件的成分和送多少空气。热值、火焰温度、烧多久、烟气都由成分算出来，锅炉和炉窑用的是同一块木柴。新燃料用 `FurnaceFuel.register` 登记，再用 `FurnaceBlockEntity.registerFuel(燃料, 物品)` 接上物品。能烧的物质（煤气、油气）在 `Combustion.register(物质, J/mol)` 登记热值。
- **装料的热容**由方块实体的 `ware()` 报：炉膛内容物以外还装着什么（坯、工件、坩埚里另记的料）。基类每步称一次，多出来的当冷料算，炉温跟着掉。成分记不全的东西用 `component.HeatLoad` 换算。
- **外来的热**用 `FurnaceModel.heat(焦)`：电热、弧光、别处送来的余热。`wantedJoules(params, K)` 说这一秒要多少热才顶到 K，电炉照它要电。不抽风的炉子把 `grate` 设成 0。
- **反应热**由生成焓相减得来（`chem.Enthalpies`，J/mol；别的模块用 `Enthalpies.register` 报自己的物质），不给每条反应另写一个数。吸热的反应要从炉子里取热：热只够转化一部分就只走那么多，炉温停在反应起头的那一点上，石灰岩分解、矿石还原因此会把炉温拖住一阵。查不到生成焓的物质不编，它参加的反应不计热。一件件保温的东西走 `WareFiring.Wares.heat`，同一个道理：给不出热，保温的进度就走得慢，不会白变。
- **窑膛分层**：`params.tiers(n)`，第 0 层挨着火，烟气逐层往上走，把热留给窑壁和坯，越高越凉、越晚热。陶窑两层，砌筑的窑每格高一层。一件东西在第几层由设备说（`soak` 的 `tiers`），读炉温用 `temperature(层)`，烟出窑时的温度是 `exhaustK()`。不分层的炉子照旧。
- **架在上面的东西**用 `FurnaceModel.draw(焦, 最低 K)` 取热，方块实体对外给的是 `flame()`，由 `heat.Fires` 找到。
- **没人在场**：存档记着时刻，回来时 `FurnaceBlockEntity.catchUp` 把中间那段按同一个模型走完。没人时电网和鼓风机也停着：电炉断着电凉下去，高炉靠炉缸里存的热撑着，撑不住就冻住。自己没有火、凭余温待着的设备（锅、反应器、锅炉）实现 `heat.Away.Cools`，区块读回来时按隔了多久一次凉到位。

环境由 `FurnaceParams.ambientK()` 给：默认 293 K，方块实体每秒换成当地气温，试算可以用 `withAmbient(K)` 填任意值。

**炉衬**：`liningLeft(params)` 给出余量，`liningFailed(params)` 为真时由方块实体处置。碱度表在 `SlagChemistry`，用 `SlagChemistry.register` 追加；已化合的硅酸盐是中性。

**单格的窑也有炉衬**。陶窑的身子是河泥，超过泥的耐火度就按同一条 `Wear.brick` 软下去，裂纹和咯咯声先报信，软透才塌。从前陶窑怎么烧都不坏，加了换热器就成了一座不要钱的耐火砖窑。

**电炉的功率随电极走**，不写死。电变成热是一比一，写死一个小瓦数，炉料越多就只是越慢，玩家没有办法可想。真实的电炉按发热体的表面负荷、按几根电极定功率，要快就多装，电网供得起才行。保温、预热、连着烧，省下的都是同一本账上的焦耳。

**气氛**：`atmosphere()` 只分三档。有空气进入炉料为氧化；否则炉料里有 C 或 CO、或者风门关死闷着烧为还原；否则中性。

### 风门

`furnace_damper` 给一个风量系数 a（`FurnaceParams.Builder.damper`），没装是 1。炉子由 `FurnaceBlockEntity.air()` 找它：单方块炉子看四个侧面和正上方的烟囱柱（风门带标签 `trtr:chimney`，照样算一节），自由砌筑的看炉壁（算作壁，不算开口，不拉低壁材等级）；装了几扇以关得最小的为准。

- 关到 `smothered()` 时炉料得不到氧（`chargeOxygenMol` 为 0），炉子冒黑烟。陶窑、窑膛里要空气的转变（按氧平衡判断，`KilnRules.needsAir`）停下，`KilnRecipes.registerSmothered` 登记的还原转变才进行。
- 风门只管自然抽进来的那一份，风箱吹进来的不归它管。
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
        .maxTarget(K)                    // 有人看着火：到了这么热就把风收小，只烧够保温的
        .airAt(K)                        // 进炉的空气预热过（蓄热室、热熟料）
        .build();
```

陶窑、坩埚炉、锻炉（`forgeHearth()`）就是前几组固定参数，共用基类 `SmallFurnaceBlockEntity`：只烧木柴和木炭，木柴一着就算进草木灰（`FurnaceModel.litCount / takeLit`），旧格式的存档也由它读。陶窑里装的是一件件物品，转变仍按件走 `KilnRules`；坩埚 `Crucible` 是模型内容物的一层看法（分相、倒铜、扒渣），单独算例用 `FurnaceModel.react(参数, 温度, 开口)` 走同一步。

### 点火前的试算

`process.FurnaceTrial` 给所有用 `FurnaceModel` 的炉子：把此刻的炉子抄一份（`FurnaceModel.copy`），照实际的步进推到火灭炉凉，答出成不成、还缺几份燃料、多久成、多久后凉到能取。它只认模型，没有另外的公式，所以改了热模型、气温或化学，试算不用跟着改。逐秒的循环只有 `FurnaceTrial.drive` 一处，坩埚炉的 `CrucibleTrial` 也走它。试算前先把装料报给抄出来的那一份（`setWare`），刚放进去的冷料才算得进。给模型加状态时要连 `copy()` 一起加。陶窑是第一个用它的，接别的炉子要给三样：

1. **怎么烧**：`FurnaceTrial.Setup`，参数用 `FurnaceBlockEntity.stepParams()`（每秒的步进也用它），要一直压风箱的给 `Tending.BLOWN`。
2. **装的什么、怎样算成**：`FurnaceTrial.Charge`。一件件保温的东西（坯、砖、石灰岩、玻璃）用 `WareFiring.load`，规则写成 `WareFiring.Wares`，实烧也走 `WareFiring.soak`。料化在炉膛里的（熔铜、炼钢）看着 `furnace.contents()` 写一个，`FurnaceTrialTest` 里有坩埚化铜的例子。
3. **改到最好是什么样**：给了它，才分得清“再改改”和“要换一种炉子”。

料一层层往下走的竖炉另有一份，仍然只推真的那一步，不写公式：

- **块炼炉** `BloomeryTrial`：抄下炉缸和料柱（`ShaftFurnace.copy`），风箱按五秒一下接着压，渣到七成当有人放掉，走 `FurnaceTrial.drive` 到料走完。答得出会得到哪种铁、多少、几层料会落进冷炉缸、还缺几块炭。料柱只能从顶上添，埋在下面的那几层救不回来，所以拿着料还没放的时候就要算给玩家看：界面把手里的料码在抄出来的那一份上再推一遍。
- **高炉** `BlastTrial`：炉膛里的一切和它的一秒都在 `BlastHearth`，方块实体每秒走的也是它。抄一份，点着，推到料走完，铁水和渣满了当有人放掉。已经下去的改不动，要紧的是开炉前底焦够不够烧透炉缸（不够，烘炉就把上面几批的焦也搭进去，那几批铁出得冷），和最上面那一批差几块焦、几块石灰石。后两样互相牵着（焦里的灰要石灰石，石灰石分解要热），来回配两三轮就定下来。
- **石灰竖窑** `LimeTrial`：料柱和它的一秒在 `LimeShaft`，窑每秒走的也是它。料柱盖着窑口，散热每秒在变，所以 `Charge.params` 让装着的东西改这一秒的参数。省不省炭不写公式，是量出来的：同一座窑，凉着烧一柱就停，和一直添着烧，各推一遍，烧掉的炭除以出的灰。
- **炼钢** `SteelTrial`：搅炼炉、转炉、平炉、电弧炉都是一个 `Bath`，不同的只是这一秒怎么走（`PuddleBath`、`ConverterBath`、`OpenHearthBath`、`ArcBath`）。推出来的是一路上每一刻倒出来会是什么，不是一个答案，因为什么时候停由人定。倒进钢包以后接着推（`LadleTrial`）：钢包凉一秒、连铸机拉一秒，也是它们自己的那一步。电弧炉化平以后的精炼也在 `ArcBath.refine` 里，方块和试算走同一步，所以“现在加铬会烧掉多少、不扒渣磷回来多少”推得出来；要改这一秒，改 `Refining` 或 `ArcBath`，不改方块。溶在铁里的磷不当气跑掉（`FurnaceModel.staying`）。
- **反应堆** `PileTrial`：堆、控制棒、风机、锅炉各抄一份，照控制台的规矩（`PileControl`，控制台方块也问它）一秒一秒走。同一座堆推两遍，第二遍当作冷却这会儿就没了，两条线的差就是冷却余量。汽轮机当它还照上一秒那样取汽：它忽然甩了负荷，推的就不准了。
- **电解槽** `CellTrial`：槽在 `ElectrolyticCell`，电解液在下面的容器里，每秒递进递出。电流、槽温、浓度、极板不用另外写怎么牵连，一秒一秒推下去自己就牵上了。
- **锅炉** `BoilerTrial`：抄一份 `SteamRules.Boiler`，机器照上一秒那样取汽，看水和煤哪个先完；再假设机器忽然停下推一遍，没有安全阀会炸的在点火前就看得出来。

够不着要分开说，玩家的对策不同：`SHORT` 添柴就行，`LONG` 是火色够、料吃热太多，要边烧边添或者少装，`TOO_COOL` 要改窑、换燃料，或者从凉的那一层挪下来，`TOO_HOT` 是只在一段炉温里焙得动的矿（方铅矿、辉铜矿）和再热就升华的焙砂（三氧化钼），`NO_AIR` 要开风门，`BEYOND` 要换炉子。界面上的话由 `scene.client.TrialWords` 统一说。

界面在客户端算，炉子用 `FurnaceNbt` 发过去，和存档是同一份写法，参数也用它发；推得久的放到后台（`scene.client.Ahead`）。工人也问它：陶工、石灰工按试算添柴，烧不到就不点火。

“烧成”的标准是 `KilnRecipes.finished`，它要在几个窑温上都问一遍，只问最热的会把上面那类生矿当成成品，漏斗一装进去就又抽走。

## 四、方块实体基类

### `FurnaceBlockEntity`

单方块炉窑。持有一个 `FurnaceModel`（字段 `furnace`），负责存取档、每秒一步（`serverTick` 按位置错开）、`LIT` 方块状态同步、燃料物品。子类实现：

```java
public abstract FurnaceParams params();     // 当前参数
protected abstract void process();          // 模型步进之后处理物品
protected boolean isOpen()                  // 炉门或盖是否开着，默认 true
protected boolean canRun()                  // 返回 false 时炉子熄灭冷却
protected Mixture ware()                    // 炉膛内容物以外还装着什么，要吃多少热
protected BlockPos flueAt()                 // 烟气从哪一格出去，默认是炉子自己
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
- **炉衬耗尽**：最不耐热的一块壁碎裂，调用 `spill()`，炉衬重置。没耗尽以前，停炉、凉透、出空了可以拿同样的砖补（`multiblock.Relining`），吃掉多少补多少。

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
| 散热按表面积 × 壁材导热 | 散热按炉排大小算，单双层壁、封不封顶和开口数已经分得出好坏。要细化时，`MasonryScan` 已经给出 `surfaceArea`、`volume`，只改 `FurnaceParams.masonry` 一处 |
| 气氛按 O₂ : C 计算 | 三档够用；需要更细的炉子（块炼炉、高炉）自己逐层求解 |
| 窑膛一层之内的冷热 | 一层里处处一样热。真窑同一层也有几十度的差别，可是玩家看不出也调不了，分上下已经够说明“火口近的先熟” |
| 按材料强度限制高度 | 见 [017](017-materials.md) |

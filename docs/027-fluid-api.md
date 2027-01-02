# 流体层接口

写给在流体模块上做酸、碱、盐、电解、烟气的人：有哪些类，怎么调用。数值在代码里，这样设计的理由在 [018](018-machines-power-logistics.md)。

## 分层

| 层 | 包 | 内容 |
|---|---|---|
| 规则 | `com.trtr.chem` | `Solution`、`Solubility`、`GasMixture`、`FluidSubstances`、`FluidReactions` |
| 规则 | `com.trtr.process` | `Solutions`、`Distillation`、`Absorption`、`MaterialCompatibility`、`Corrosion`、`GasRules`、`Brines` |
| 接线 | `com.trtr.fluid` | 组件、容器、管道、泵、气路、空气、传感器；入口 `FluidModule` |

规则层不依赖 Minecraft，全部是不可变值和纯函数。

## 溶液

`Solution` = 水 mB + 溶质（`Mixture`，mol）+ 悬浮物（`Mixture`，mol）+ 温度 K。1 mB = 1 mL，水按 1 g/mL。

| 视图 | 定义 |
|---|---|
| `volumeMb()` | 水 + 溶质与悬浮物各自按密度折算的体积（理想混合；没有密度的物质，如溶进去的气体，不占体积）。容器容量按它算 |
| `concentration(s)` | mol/L，按清液体积 |
| `density()` | 清液 g/mL |
| `massFraction(s)` | 清液里的质量分数；`isConcentratedSulfuric()` 判断算不算浓硫酸 |
| `pH()` | 强酸（H₂SO₄ 二元、HCl、HNO₃）与强碱（NaOH、KOH、Ca(OH)₂ 二元）完全电离，净值取对数，限制在 0～14；弱酸弱碱忽略 |

**悬浮物**是随液体走的细固体（反应生成的沉淀、腐蚀下来的锈）。它与"沉在容器底的固体"是两回事：后者不在 `Solution` 里，由容器另存，不随液体流走。过滤和沉降把前者变成后者。

构造：`Solution.water(mB)`、`Solution.of(mB, 溶质, mol)`、`Solution.of(mB, 溶质表, 悬浮物表, K)`；`portion(mB)` 按体积取一份，`scaled(f)` 按比例。

### 溶解度

`Solubility`：g/100 g 水，冷、热两点线性内插，两端截平；不在表里的物质不溶。

新物质用 `Solubility.register(物质, 冷, 热[, 潮解])` 登记，带结晶水的用 `registerHydrate(溶解态, 晶体, 结晶水数)`。

### 单元操作

`Solutions` 的每个函数都是"溶液进，溶液和分出来的东西出"。

| 函数 | 规则 |
|---|---|
| `dissolve(溶液, 固体)` | 可溶物溶到饱和为止，其余和不溶物作为残渣返回 |
| `precipitate(溶液)` | 超过饱和的溶质全部析出，不夹带 |
| `evaporate(溶液, mB, 蒸干?)` | 减水后析出；先饱和者先出。不蒸干（日晒）时停在苦卤：潮解性的盐各自留住维持溶解所需的水，自己不析出 |
| `crystallise(溶液, K)` | 结晶池的降温：过饱和溶质析出一大半，没有过饱和的固体溶质按析出比例被少量夹带 |
| `chill(溶液, K)` | 普通容器的降温：过饱和量全部析出，杂质按同样比例一起下来，不提纯 |
| `react(溶液, 沉底固体, 反应表)` | 连同固体求解到稳态；新生成的不溶物进悬浮物，不溶的气体逸出，中和放热 |
| `mix(原有, 倒入, 反应表)` | 合并 + 硫酸稀释热 + `react`。原有的是浓硫酸而倒入的不是：`spatter` |
| `recrystallise(粗品, 产品)` | 刚好够的沸水溶解 → 滤去不溶物 → `crystallise` 到常温 |

硫酸稀释热按质量分数的下降折算，升温到水的沸点为止。

`Distillation.step(甑内溶液, 火温, 每步 mol)`：液体升温到最低的沸点就停住，蒸完这种成分再继续。沸点取物质表的值，溶在水里的气体稍热就跑。`condense(蒸气, K)` 把蒸气变回溶液。

`Absorption.pass(气体, 淋液, 段数, 反应表)`：每段吸收剩余可溶气体的固定份额，不超过淋液的饱和量；SO₃ 不看饱和，遇水成酸。没有淋液就不吸收。

`Brines.seaWater(mB)`、`Brines.woodAsh()` 是现成的海水和草木灰。

### 反应

`FluidReactions.AQUEOUS` 是容器默认用的反应表。让容器里发生新反应，在模块 `init` 里调 `FluidReactions.append(Reaction)`：排在既有各条之后，条件窗口自带，不限于液态水的范围（盐饼、蒸氨这几条在水烧干后或热锅里才发生）。只在自己的设备里用的反应，另建一张 `ReactionRegistry`，把 `FluidReactions.all()` 放在前面，再直接调 `Solutions.react / mix`。

`VesselBlockEntity.registerSlow(Slow)` 是另一条路：要靠火候和时间的变化（皂化一锅要煮几个钟头，见 [020](020-life-and-agriculture.md) 制皂）每秒调用一次，给出这一刻的液和底渣。瞬时的反应走 `FluidReactions.append`，不要把一条"慢反应"硬塞进反应表里用温度窗口凑。

`Solutions.react` 的三条规则：反应放出的可溶气体（HCl、Cl₂、NH₃）只溶到饱和，多出来的冒出液面；溶解的气体从不结晶，由加热赶出；没有水的干锅里新生成的固体全部落底，不悬浮。

## 耐蚀

`MaterialCompatibility` 是一张 `Material` × `Content` → `Rating`（OK、SEEP、SLOW、FAIL）的表，依据见 [017](017-materials.md)。

- `cell(材质, 类别)`：表里的一格。
- `rating(材质, 类别, K, 硝酸质量分数)`：带上两个附加条件（铜装浓硫酸要热才蚀穿；铁遇浓硝酸钝化）。
- `classify(溶液)`：溶液落在哪几列；浓度太低的不算，什么都不沾才算水。
- `rating(材质, 溶液)`：各列里最坏的一格。
- `Material.maxTemperatureK()`：最高使用温度。

`Corrosion.minute(材质, 溶液)` 是一分钟的结算：素陶（SEEP）漏掉一点液体，SLOW 和 FAIL 扣完好度，并把相应的壁材放进内容物里反应，所以产品会带上器壁的杂质。完好度到 0 就蚀穿，一直漏，也装不进新的。壁材溶成什么见代码注释。内容物超过材质的最高温也扣完好度。

## 物品上的溶液

组件 `trtr:fluid`（`FluidModule.FLUID`，值类型 `FluidContent`）：水 mB、溶质表、悬浮物表、温度。不可变，水量取整到 0.01 mB，物质的量和别的物品记得一样细。取整由 `process.ContainerRounding` 做：各项四舍五入后体积若比原来多，多的从水里扣掉，所以物品里记的体积不超过舀起来的（否则满桶浆液倒进同样大的空容器会剩下一点）；倒剩下的是不是空容器，按取整之后的内容判断。

`FluidItems.capacity(stack) / content(stack) / setContent(stack, 溶液)` 统一读写手里的容器。陶罐是青铜模块的物品：清水仍写在它自己的 `trtr:jar_water` 里（泼水、淬冷照常工作），别的液体写 `trtr:fluid`。`FluidItems.crystals(Mixture)` 生成一件带成分的 `trtr:crystals`，名字取其中最多的那种物质。

## 容器

`VesselBlockEntity`（方块 `VesselBlock`，种类 `VesselKind`）是全部容器共用的方块实体。

容量、材质和用途写在 `VesselKind` 里，新容器加一项即可。几种有自己动作的：

| 种类 | 每步做什么 |
|---|---|
| 蒸发锅、铅锅 | 下面有火就蒸干；露天白天无雨慢慢晒，停在苦卤 |
| 结晶池 | 降温出一茬干净的晶体 |
| 滤布架 | 悬浮物成滤饼，清液漏到正下方的容器 |
| 沉降池 | 悬浮物慢慢沉底 |
| 甑 | 下面有火就蒸馏，蒸气进相邻的冷凝器，凝液落进冷凝器正下方的容器；没有冷凝器就散失 |
| 吸收塔 | 竖直叠放；淋液流到底段，气体进底段，尾气从塔顶排出 |

对外的方法：

```java
double  fill(Solution in)      // 倒入；返回收下的体积。与原有内容汇流反应，放气、喷溅都在这里发生
Solution peek(double mB)       // 将要取出的那一份
Solution drain(double mB)      // 取出；悬浮物随液体走，沉底的不走
void    addSolids(Mixture m)   // 投入固体（沉底）
Mixture takeSediment()         // 取走沉底的固体；scrape() 直接给成晶体物品
void    acceptGas(Mixture g)   // 吸收塔进气
Solution solution();  Mixture sediment();  int integrity();  double freeMb();
MaterialCompatibility.Rating rating();
void    stepSecond()           // 一步 = 一秒；测试直接调用
void    corrodeMinute()        // 一分钟的腐蚀；平时每 60 步自动结算
double  takeHeat(double J, K)  // 接旁边冷凝器、烟道、乏汽的余热；下面的火由 heat.Fires 找，容器向它要焦耳
```

转移液体的标准写法：`source.drain(destination.fill(source.peek(amount)))`。

每一步的顺序：蚀穿则漏 → 沉底固体与悬浮物溶解、反应 → 受热或冷却（从下面的火里取热；水开了以后，多的热按汽化热把水蒸掉，甑蒸馏也这样付；有水时不超过沸点）→ 降温造成的过饱和带着杂质析出（结晶池除外），其余原因造成的干净析出 → 按用途的动作 → 每 60 步腐蚀一次 → 沿管道送出一秒的量。

玩家交互：水桶倒入一桶；陶罐、釉陶罐、木桶有液体则倒入，没有则舀出；带成分的固体物品投入浸出槽和陶缸；滤布铺在滤布架上；空手取走沉底的晶体并显示状态。

## 管道、泵、阀

管、槽的内径和材质写在 `PipeBlock` 里。木槽敞口，只能往下自流；管子受不住水头会爆（`PipeBlock.maxHead`）；泵背面进、正面出。过多少水怎么算、为什么这样算，见 [058](058-water.md#管路)。手轮阀停得住任意开度（`ValveBlockEntity`），开得越小越费水头；过了多少水阀自己记着，就是流量的测点。

`FluidTransport.push(容器)`：每个源头每秒把自己够得着的管网解一遍，按落差、长短、粗细分给各个去处。收不下、不认这种液体的去处当作堵着，别处重新分。自流只往水头低的地方；路上经过运转的泵则不论高低。管道不存液体。管材对所送液体是 FAIL 时，那一段管子坏掉，这一秒的量洒掉（SLOW 和 SEEP 对管道不计）；水头超过 `PipeBlock.maxHead()` 也一样，附近的人会看到原因（`FluidTransport.burst`）。自流的管子按源头的液面算，阀关着也顶着这么多；泵后面按泵出口的水头算。

管路浸在天然的水里、往外放水，用管口（`PipeMouthBlock`）；泵背面直接贴着水也行。设备不要自己从管子旁边找水。

### 设备上的液口

`LiquidPort` 是液路的端点：`freeMb()`、`fill(溶液)` 进液，`outflowMb()`、`peek`、`drain` 出液。容器是其中一种；别的模块的设备让方块实体实现它，流动规则与容器之间完全相同。工艺设备只放做好了的液体（没做好 `outflowMb()` 返回 0），不认的液体 `fill` 返回 0。`headY()` 是里面的液面、`inletY()` 是进水口的高度，默认分别当作满的、从顶上进；液面会变的设备应当照实报，流得快慢就看它。

有几条约定：

- 塔底要留一部分洗液，只放超过的那部分。
- 锅炉、变换炉这类只收清水的，对别的液体 `fill` 返回 0。
- 电解槽里还有料可电解、甑里还没烧到沸点时，下面的容器不该放液：设备实现 `LiquidPort.Gate`。

`ItemPort` 把"投一件料、取一份成品"包成物品处理器，漏斗就能用。登记在 `integration.DevicePorts`。漏斗先模拟再真投：模拟时答应了就必须真的收下，否则东西会丢；取成品绝不多给，漏斗只记它要的那几件。

泵是机械网络的负载（[026](026-network-api.md)），转多快送多少，送得越高越沉。红石带不动它。

## 气体

`GasMixture(气体表, 容积格, K)`：`pressureAtm()` 按理想气体算，常温常压下每格 40 mol；`room(压力上限)`、`take(mol)`、`minus(...)`。

### 空气

```java
Atmosphere.release(ServerLevel level, BlockPos pos, Substance gas, double mol)
Atmosphere.release(ServerLevel level, BlockPos pos, Mixture gases)
double Atmosphere.concentration(ServerLevel level, BlockPos pos, Substance gas)   // mol/格；纯气体常压为 40
boolean Atmosphere.isEnclosed(level, pos)      // 现算：这里围得住吗
int Atmosphere.afflict(level, player)          // 对一个玩家结算一次毒性，返回 0/1/2
```

`release` 的 `pos` 是放气的设备所在的格子。气体先找气路：设备正上方的烟囱（标签 `trtr:chimney`，与陶窑共用，所以砖块也算）或气管烟道，或四周、下方的气管烟道。沿气路走：

| 经过 | 效果 |
|---|---|
| `flue` 烟道 | 每格截下一部分常温下是固体的成分（As₂O₃、ZnO、PbO 这类升华物和粉尘），空手右键清扫成 `trtr:crystals` |
| `gas_pipe` 气管 | 只是通路；螺纹对不上的两节之间过不去 |
| 相邻的 `absorption_tower` | 全部进塔 |
| 相邻的 `gas_holder` 储气柜 | 装到常压，多余的继续走 |
| 相邻的、实现了 `GasReceiver` 的方块实体 | `receiveGas` 收下一部分，剩下的继续走。这是唯一的收气接口 |
| 烟囱 | 只向上；每格把到达地面的量打一次折（只对露天出口生效） |

出了气路（或根本没有气路）就进空气：从出口洪泛，气体能进的格子是空气和没有碰撞箱的方块。在上限以内围得住是**密闭空间**：气体留在里面，浓度 = mol ÷ 格数，重气体（Cl₂、CO₂、SO₂）往低处浓、总量守恒；隔几秒重新洪泛，墙开了里面的气体转为露天。围不住是**露天**：只在源头附近有效，很快散掉，并顺盛行风飘；头顶不见天或前面挡着就停在原地。状态只在内存里，不存档。

储气柜有红石信号时放气，沿相邻的气路走。它用的是 `Atmosphere.offer`：气路走到头的那一节管子贴着收气的设备（`GasReceiver`、别的储气柜，也在放气的也算）时，这是一条封闭的管线，对方收不下的留在柜里；末端敞着（或中途进了吸收塔）才和 `release` 一样全部放出去。别的设备（炉子、塔）没有地方存气，仍用 `release`，收不下的从管口散掉。

气路一次走一条：每到一节管子，先把气交给六面相邻的塔、柜、收气设备，再找下一节——先看正上方，然后北、南、东、西、下，取第一节没走过的。走到头还有剩的，就退回最近的岔口走另一边；各条都走完了，剩下的从第一个到头的地方出去（遇到烟囱就从烟囱走）。所以设备的排气口放在顶上、进气管接在侧面；几台设备共用一条集气管时，收气的一端在哪头都行。

毒性（`GasRules`，游戏规则 `trtrGasHazards`）每秒按玩家头部位置结算，先给征兆再伤人；一氧化碳没有征兆文字，是故意的（[016](016-substances-and-reactions.md)）。

**湿氯与干氯**（`WetChlorine`）：从水溶液里冒出来或水洗过的氯带着水汽，按湿氯腐蚀铁的气管和储气柜，每次经过都有机会蚀穿一处；熔盐槽出的氯是干的。湿氯过一座装浓硫酸的填料塔就干了。砖砌的烟道不怕。

炉窑、矿井模块要排烟时调用 `Atmosphere.release(level, 自己的位置, 物质, mol)`，烟囱、烟道、吸收塔就都接上了。

## 传感器

`SensorBlock`：贴在哪个面上就测那个方块，每秒读一次，按自己的量程向四周输出 0～15。它不认识设备，只问 `measure.Measures` 那里有没有自己这一种量：液位、比重、压力、温度（见 [022](022-knowledge-and-instruments.md#读数只有一本账)）。料位探杆例外，它数箱子里的东西。执行器是 `redstone_valve` 和给料机。

测的量读不到时输出 0，和读到 0 一样：红石分不开这两件事，表盘分得开，指针垂着。

## 外观用的方块状态

都只影响模型和轮廓，流动规则不看它们。

- 管、木槽、阀门、气管：六个布尔属性 `north/south/east/west/up/down`（`ConnectedBlock`），放下时和邻居变化时重算。
  液路接管、槽、阀、容器、泵的两端，以及标签 `trtr:liquid_ports` 里的设备（别的模块里实现了 `LiquidPort` 的）；气路接气管、烟道、竖直方向的烟囱、容器、储气柜、`GasReceiver`，以及标签
  `trtr:gas_outlets` 里的设备。用 `setBlock` 直接放管子时自己的属性不会重算，要再调 `Block.updateFromNeighbourShapes`。
- 甑 `facing`：鹤嘴的朝向，旁边有冷凝器就对着它。烟道 `facing`：清灰门的朝向。
- 传感器的指针、浮球、比重计按 `power` 分三档显示：0、1～7、8～15。

## 没有做的

| 项 | 原因 |
|---|---|
| 自由砌筑的铅槽、储罐 | 固定大小的容器可以并排接管，容量够用；砌筑还要另写一套多方块的液体结算 |
| 酸坛、玻璃管、竹管 | 陶缸、陶管、木槽、铸铁管已经覆盖耐酸、自流、高压三种需要 |
| 压滤机、钢瓶、风机 | 滤布架并排；气体沿气路走不要动力；高压只在合成塔的压缩机里用到 |
| 管道耐温、管道的缓慢腐蚀 | 液体不够热；管道没有方块实体，记不住完好度 |
| 箱子里、掉在地上的热溶液变凉 | 要扫描全部容器。玩家身上的会凉（`FluidItems.cool`） |
| 空气状态存档 | 存下来换来的只是重进世界后接着中毒 |
| 液位按量连续显示 | 分档的液位和几类颜色（`Looks`）就认得出 |

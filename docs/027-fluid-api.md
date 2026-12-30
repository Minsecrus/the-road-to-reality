# 流体层接口

018 的「流体」「气体」和「自动化」里与流体有关的部分，由 `fluids` 模块实现。本文件写给在它上面做酸、碱、盐、电解、冶金烟气的模块：有哪些类、怎么调用、数值从哪来。规则数值以代码常量为准，改动时同步修改本文件和 018 末尾的实现状态。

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
| `massFraction(s)` | 清液里的质量分数；`isConcentratedSulfuric()` 为 H₂SO₄ ≥ 78% |
| `pH()` | 强酸（H₂SO₄ 二元、HCl、HNO₃）与强碱（NaOH、KOH、Ca(OH)₂ 二元）完全电离，净值取对数，限制在 0～14；弱酸弱碱忽略 |

**悬浮物**是随液体走的细固体（反应生成的沉淀、腐蚀下来的锈）。它与"沉在容器底的固体"是两回事：后者不在 `Solution` 里，由容器另存，不随液体流走。过滤和沉降把前者变成后者。

构造：`Solution.water(mB)`、`Solution.of(mB, 溶质, mol)`、`Solution.of(mB, 溶质表, 悬浮物表, K)`；`portion(mB)` 按体积取一份，`scaled(f)` 按比例。

### 溶解度

`Solubility`：g/100 g 水，293 K 与 373 K 两点线性内插，两端截平；不在表里的物质不溶。

| 物质 | 293 K | 373 K | 来源 |
|---|---|---|---|
| KNO₃ | 32 | 246 | 018 |
| NaCl | 36 | 39 | 018 |
| CuSO₄ | 21 | 75 | 018 |
| Na₂CO₃ | 22 | 45 | 018 |
| NaHCO₃ | 10 | 10 | 018（分解不在这里做） |
| 明矾 | 6 | 150 | 018 |
| Ca(OH)₂ | 0.17 | 0.08 | 018 |
| CaSO₄ | 0.2 | 0.2 | 018；析出时成石膏，带走 2 个结晶水 |
| K₂CO₃ | 111 | 156 | 本模块补充 |
| Ca(NO₃)₂ | 129 | 363 | 同上 |
| Na₂SO₄ | 19 | 42 | 同上 |
| FeSO₄ | 26 | 40 | 同上 |
| NaOH | 109 | 340 | 同上；潮解 |
| KOH | 112 | 178 | 同上；潮解 |
| MgCl₂ | 54 | 73 | 同上；潮解 |
| CaCl₂ | 74 | 159 | 同上；潮解 |
| CuCl₂ | 73 | 107 | 同上 |
| H₂SO₄、HNO₃ | 混溶 | 混溶 | |
| HCl（气） | 72 | 56 | 吸收用 |
| NH₃（气） | 53 | 7 | 吸收用 |
| SO₂（气） | 11 | 2 | 吸收用 |
| Cl₂（气） | 0.7 | 0.2 | 吸收用 |

新物质用 `Solubility.register(物质, 冷, 热[, 潮解])` 登记，带结晶水的用 `registerHydrate(溶解态, 晶体, 结晶水数)`。

### 单元操作

`Solutions` 的每个函数都是"溶液进，溶液和分出来的东西出"。

| 函数 | 规则 |
|---|---|
| `dissolve(溶液, 固体)` | 可溶物溶到饱和为止，其余和不溶物作为残渣返回 |
| `precipitate(溶液)` | 超过饱和的溶质全部析出，不夹带 |
| `evaporate(溶液, mB, 蒸干?)` | 减水后析出；先饱和者先出。不蒸干（日晒）时停在苦卤：潮解性的盐各自留住维持溶解所需的水，自己不析出 |
| `crystallise(溶液, K)` | 结晶池的降温：每种过饱和溶质析出 min(过饱和量, 85%)，没有过饱和的固体溶质被夹带 20% ×（析出比例 ÷ 85%） |
| `chill(溶液, K)` | 普通容器的降温：过饱和量全部析出，杂质按同样比例一起下来，不提纯 |
| `react(溶液, 沉底固体, 反应表)` | 连同固体求解到稳态；新生成的不溶物进悬浮物，不溶的气体逸出，中和放热 57 kJ/mol H⁺ |
| `mix(原有, 倒入, 反应表)` | 合并 + 硫酸稀释热 + `react`。原有的是浓硫酸而倒入的不是：`spatter` |
| `recrystallise(粗品, 产品)` | 刚好够的沸水溶解 → 滤去不溶物 → `crystallise` 到 293 K |

重结晶的参考值（018）：KNO₃ 10 mol + NaCl 1 mol → 晶体 KNO₃ 8.5、NaCl 0.2；纯度 87% → 97.7%。溶解度曲线不够陡的物质（CuSO₄）析出量由溶解度决定，低于 85%。

硫酸稀释热：各股里的酸，质量分数每下降 1 放 74 kJ/mol；1 mol 纯酸倒进 1 桶水升温约 15 K。溶液比热一律 4.18 J/(g·K)，升温到 373 K 为止。

`Distillation.step(甑内溶液, 火温, 每步 mol)`：液体升温到最低的沸点就停住，蒸完这种成分再继续。沸点取物质表的值，溶在水里的气体按 330 K。`condense(蒸气, K)` 把蒸气变回溶液。

`Absorption.pass(气体, 淋液, 段数, 反应表)`：每段吸收剩余可溶气体的 40%，共 1 − 0.6ⁿ，不超过淋液的饱和量；SO₃ 不看饱和，遇水成酸。没有淋液就不吸收。

`Brines.seaWater(mB)`、`Brines.woodAsh()` 是 016「混合物」里的海水和草木灰。

### 反应

`FluidReactions.AQUEOUS` 是容器默认用的反应表（016「水溶液」）。别的模块需要更多水溶液反应时自己建一张 `ReactionRegistry`，把 `FluidReactions.all()` 放在前面再追加自己的，然后直接调 `Solutions.react / mix`。方块实体目前固定用 `AQUEOUS`；要让容器里发生新反应，用 `FluidReactions.append(Reaction)` 追加（chemworks 加的扩展点：追加的排在既有各条之后，条件窗口自带，不限于 273～373——盐饼、蒸氨、韦尔登氯这几条在甑里水烧干后或热锅里才发生）。

`Solutions.react` 的三条补充规则（chemworks）：反应放出的可溶气体（HCl、Cl₂、NH₃）只溶到饱和，多出来的冒出液面；
溶解的气体从不结晶（过饱和的留在液里，由加热赶出）；没有水的干锅里新生成的固体全部落底，不悬浮。

## 耐蚀

`MaterialCompatibility`：017 的表原样成为数据。`Material`（木、素陶、釉陶炻器、玻璃、硼硅玻璃、铜、铅、熟铁钢、铸铁、不锈钢、铂、石墨、镀锌铁）× `Content`（水、盐水、稀硫酸、浓硫酸、盐酸、硝酸、氢氟酸、烧碱、湿氯、干氯、氨水、熔盐）→ `Rating`（OK、SEEP、SLOW、FAIL）。

- `cell(材质, 类别)`：表里的一格。
- `rating(材质, 类别, K, 硝酸质量分数)`：带上两个附加条件（铜装浓硫酸 ≥ 450 K 才蚀穿；铁装硝酸 ≥ 65% 钝化）。
- `classify(溶液)`：溶液落在哪几列。酸、碱、氯、氨超过 0.01 mol/L 才算；氯化物合计超过 0.1 mol/L 算盐水；什么都不沾才算水。浓稀硫酸以 78% 分界。
- `rating(材质, 溶液)`：各列里最坏的一格。
- `Material.maxTemperatureK()`：最高使用温度。

`Corrosion.minute(材质, 溶液)` 是一分钟的结算：

| 等级 | 完好度 | 内容物 |
|---|---|---|
| OK | 不变 | 不变 |
| SEEP（素陶渗） | 不变 | 漏掉 1% |
| SLOW（△） | −1 | 0.05 mol 壁材进入并反应 |
| FAIL（✗） | −20 | 1 mol 壁材进入并反应 |

完好度 100，到 0 蚀穿：之后每秒漏 100 mB，也装不进新的。壁材：铁在酸里是 Fe（成 FeSO₄ 放 H₂），在水和盐水里是锈（Fe₂O₃ 悬浮）；铜在盐水和盐酸里是 CuCl₂；铅在浓硫酸里是 PbSO₄；陶和玻璃是 SiO₂；木是纤维素。内容物温度超过材质的最高温每秒 −5。

## 物品上的溶液

组件 `trtr:fluid`（`FluidModule.FLUID`，值类型 `FluidContent`）：水 mB、溶质表、悬浮物表、温度。不可变，水量取整到 0.01 mB、物质的量到 0.001 mol。取整由 `process.ContainerRounding` 做：各项四舍五入后体积若比原来多，多的从水里扣掉，所以物品里记的体积不超过舀起来的（否则满桶浆液倒进同样大的空容器会剩 0.01 mB）；倒剩下的是不是空容器，按取整之后的内容判断。

`FluidItems.capacity(stack) / content(stack) / setContent(stack, 溶液)` 统一读写手里的容器：木桶 1000、釉陶罐 250、陶罐 250。陶罐是青铜模块的物品：清水仍写在它自己的 `trtr:jar_water` 里（泼水、淬冷照常工作），别的液体写 `trtr:fluid`。`FluidItems.crystals(Mixture)` 生成一件带成分的 `trtr:crystals`，名字取其中最多的那种物质。

## 容器

`VesselBlockEntity`（方块 `VesselBlock`，种类 `VesselKind`）是全部容器共用的方块实体。

| 方块 | 容量 mB | 材质 | 用途 |
|---|---|---|---|
| `earthen_jar` | 250 | 素陶 | 储存；潜行拿陶罐右键放下，拆下来还是陶罐 |
| `glazed_jar` | 250 | 釉陶 | 储存，可手持 |
| `wooden_bucket` | 1000 | 木 | 储存，可手持；对着水舀，海洋和海滩是海水 |
| `large_barrel` | 8000 | 木 | 储存 |
| `stoneware_vat` | 4000 | 炻器 | 储存；可投固体，可架在火上做热溶解 |
| `lead_tank` | 1000 | 铅 | 储存（固定 1 格，不做自由砌筑） |
| `iron_tank` | 16000 | 熟铁 | 储存 |
| `leaching_tank` | 4000 | 木 | 浸出：可投固体 |
| `evaporating_pan` | 1000 | 炻器 | 下面有火：最多 20 mB/秒，蒸干。露天白天无雨：2 mB/秒，停在苦卤 |
| `crystallising_pond` | 2000 | 炻器 | 冷到 300 K 出一茬干净的晶体，每批一茬 |
| `filter_rack` | 1000 | 木 | 铺了滤布：悬浮物成滤饼，清液 50 mB/秒漏到正下方的容器；一块滤布 64 次 |
| `settling_tank` | 4000 | 木 | 悬浮物每秒沉下十分之一 |
| `lead_evaporating_pan` | 1000 | 铅 | 铅锅（chemworks 追加）：行为同蒸发锅；室酸蒸过 78% 就被腐蚀矩阵蚀穿 |
| `retort` | 1000 | 炻器 | 下面有火就蒸馏，每秒 5 mol；蒸气进相邻的 `condenser`，凝液落进冷凝器正下方的容器，没有冷凝器则散失 |
| `absorption_tower` | 每段 1000 | 炻器 | 竖直叠放；淋液从任何一段倒入都流到底段，气体进底段，每秒处理 5 mol，尾气从塔顶排出 |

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
double  heatSourceK()          // 下面的火：篝火 900 K，陶窑、坩埚炉、锻炉（SmallFurnaceBlockEntity）取其炉温，其余点着的炉子 1100 K
```

转移液体的标准写法：`source.drain(destination.fill(source.peek(amount)))`。

每一步的顺序：蚀穿则漏 → 沉底固体与悬浮物溶解、反应 → 受热或冷却（蒸发锅蒸发，甑蒸馏；有水时不超过 373 K）→ 降温造成的过饱和带着杂质析出（结晶池除外），其余原因造成的干净析出 → 按用途的动作 → 每 60 步腐蚀一次 → 沿管道送出一秒的量。

玩家交互：水桶倒入一桶；陶罐、釉陶罐、木桶有液体则倒入，没有则舀出；带成分的固体物品投入浸出槽和陶缸；滤布铺在滤布架上；空手取走沉底的晶体并显示状态。

## 管道、泵、阀

| 方块 | 流量 mB/秒 | 材质 | 备注 |
|---|---|---|---|
| `wooden_trough` | 50 | 木 | 不能往上走 |
| `ceramic_pipe` | 100 | 炻器 | |
| `lead_pipe` | 100 | 铅 | |
| `cast_iron_pipe` | 300 | 铸铁 | |
| `valve` / `redstone_valve` | 不限 | — | 手动右键开关 / 有红石信号才开 |
| `pump` | 100 × 转速比 | — | 背面进、正面出 |

`FluidTransport.push(容器)`：每个容器每秒沿相连的管道（六面相接，最多 256 段）找去处，先灌最低的，送出 min(沿途最细一段的流量, 自己的液量, 对方的空余)；这一秒的量它装不完，剩下的给下一个去处。自流只流向 Y 更低的容器；路上经过运转的泵则不论高低。管道不存液体。管材对所送液体是 ✗ 时，那一段管子坏掉，这一秒的量洒掉（△ 和渗对管道不计）。

### 设备上的液口

`LiquidPort` 是液路的端点：`freeMb()`、`fill(溶液)` 进液，`outflowMb()`、`peek`、`drain` 出液。容器是其中一种；别的模块的设备让方块实体实现它，流动规则与容器之间完全相同。工艺设备只放做好了的液体（没做好 `outflowMb()` 返回 0），不认的液体 `fill` 返回 0。`FluidTransport.push(端点)` 把一秒的量按去处从低到高分下去：最低的不收或者装不完，剩下的接着给下一个，总量不超过路上最细一段的流量。

| 设备 | 进 | 出 |
|---|---|---|
| 铅室 | 水、稀酸 | 室酸 ≥ 60% 才放 |
| 碳化塔 | 氨盐水（NH₃ : NaCl ≥ 0.8 才收） | 盐或氨用尽后的母液 |
| 洗涤塔（三种） | 洗液 | 超过半塔的那部分（塔底总留半塔） |
| 拜耳溶出器 | 碱液 | 通红石信号时的料浆 |
| 铅甑 | 酸 | 不出 |
| 变换炉、煤气发生炉 | 清水 | — |
| 锅炉（三种） | 清水，或只溶着纯碱、钾碱、盐酸的水 | — |
| 电解槽下面的容器 | 照常 | 槽里还有料可电解时不放（`LiquidPort.Gate`） |
| 下面生着火的甑 | 照常 | 烧到 373 K 才放釜液（溶着的气体赶完之前留着） |

`ItemPort` 把"投一件料、取一份成品"包成物品处理器，漏斗就能用：硫磺炉（燃料、硫磺、黄铁矿；取铁红）、铅室（硝石）、碳化塔（取碳酸氢钠）、漂白粉室（熟石灰；取漂白粉）、煤气发生炉（炭）、铅甑（萤石）、溶出器（矿粉）、容器（溶解槽和甑收带成分的固体，沉底至多 40 mol；结晶池、沉降池、蒸发锅、储存容器沉底的晶体满 1 mol 由下面的漏斗取走）。汞阴极槽背面那一格是容器时，烧碱直接落进去。登记在 `integration.DevicePorts`。

泵需要机械动力。本模块只定义接口，不依赖机械网络：

```java
public interface PowerConsumer { double requestedWatts(); void supplied(double ratio); }
```

`PumpBlockEntity` 实现它：需求 200 W ×（最近一次扬程 ÷ 8，向上取整，至少 1）；`supplied` 给出 0～1 的转速比，低于 0.3 停转，2 秒内没有再收到就当作没有动力。**机械网络模块接入时**：对网络里实现了 `PowerConsumer` 的方块实体每秒调用这两个方法即可。没有机械网络时，泵有红石信号也全速运转。

## 气体

`GasMixture(气体表, 容积格, K)`：`pressureAtm()` = mol ÷（40 × 格）× K ÷ 293；`room(压力上限)`、`take(mol)`、`minus(...)`。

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
| `flue` 烟道 | 每格截下 25% 常温下是固体的成分（As₂O₃、ZnO、PbO 这类升华物和粉尘），空手右键清扫成 `trtr:crystals` |
| `gas_pipe` 气管 | 只是通路 |
| 相邻的 `absorption_tower` | 全部进塔 |
| 相邻的 `gas_holder` 储气柜 | 装到常压（每格 40 mol），多余的继续走 |
| 相邻的、实现了 `GasReceiver` 的方块实体 | `receiveGas` 收下一部分，剩下的继续走。这是唯一的收气接口：洗涤塔、变换炉、压缩机、管式炉、氨氧化炉（合成模块），铅室、转化器、碳化塔、漂白粉室（chemworks，原来的 `Atmosphere.GasAcceptor` 已并入并删除） |
| 烟囱 | 只向上；每格把到达地面的量乘 0.85（只对露天出口生效） |

出了气路（或根本没有气路）就进空气：从出口洪泛，气体能进的格子是空气和没有碰撞箱的方块。4096 格以内围得住是**密闭空间**：气体留在里面，浓度 = mol ÷ 格数，重气体（摩尔质量 > 40：Cl₂、CO₂、SO₂）每高一层减半、总量守恒；每 5 秒重新洪泛，墙开了里面的气体转为露天。围不住是**露天**：只在出口周围 4 格内有效（按半径 4 的球体积稀释），每秒散掉四分之一。不做风向。状态只在内存里，不存档。

储气柜有红石信号时每秒放出 2 mol，沿相邻的气路走。它用的是 `Atmosphere.offer`：气路走到头的那一节管子贴着收气的设备（`GasReceiver`、别的储气柜，也在放气的也算）时，这是一条封闭的管线，对方收不下的留在柜里；末端敞着（或中途进了吸收塔）才和 `release` 一样全部放出去。别的设备（炉子、塔）没有地方存气，仍用 `release`，收不下的从管口散掉。

气路一次走一条：每到一节管子，先把气交给六面相邻的塔、柜、收气设备，再找下一节——先看正上方，然后北、南、东、西、下，取第一节没走过的。走到头还有剩的，就退回最近的岔口走另一边；各条都走完了，剩下的从第一个到头的地方出去（遇到烟囱就从烟囱走）。所以设备的排气口放在顶上、进气管接在侧面；几台设备共用一条集气管时，收气的一端在哪头都行。

毒性（016 危险物；游戏规则 `trtrGasHazards`，默认开）每秒按玩家头部位置结算：

| 气体 | 征兆 mol/格 | 伤害 mol/格 | 表现 |
|---|---|---|---|
| CO | 0.02 | 0.08 | 视野发暗（黑暗效果），没有提示；伤害每秒 1 |
| SO₂ | 0.004 | 0.02 | 咳嗽声与提示；伤害每秒 1 |
| Cl₂ | 0.001 | 0.004 | 反胃与提示；伤害每秒 2 |

炉窑、矿井模块要排烟时调用 `Atmosphere.release(level, 自己的位置, 物质, mol)`，烟囱、烟道、吸收塔就都接上了。

## 传感器

`SensorBlock`：贴在哪个面上就测那个方块，每秒读一次，向四周输出 0～15。

| 方块 | 读数 |
|---|---|
| `float_switch` 液位浮子 | 15 × 液量 ÷ 容量，有液体至少为 1 |
| `hydrometer_switch` 比重计开关 | （密度 − 1.0）× 15：盐水 1.17 → 2，浓硫酸 1.83 → 12 |
| `pressure_switch` 压力开关 | 储气柜压力 × 15，1 atm 为 15 |

执行器是 `redstone_valve` 和泵的红石驱动。

## 外观用的方块状态

都只影响模型和轮廓，流动规则不看它们。

- 管、木槽、阀门、气管：六个布尔属性 `north/south/east/west/up/down`（`ConnectedBlock`），放下时和邻居变化时重算。
  液路接管、槽、阀、容器、泵的两端，以及标签 `trtr:liquid_ports` 里的设备（别的模块里实现了 `LiquidPort` 的）；气路接气管、烟道、竖直方向的烟囱、容器、储气柜、`GasReceiver`，以及标签
  `trtr:gas_outlets` 里的设备。用 `setBlock` 直接放管子时自己的属性不会重算，要再调 `Block.updateFromNeighbourShapes`。
- 甑 `facing`：鹤嘴的朝向，旁边有冷凝器就对着它。烟道 `facing`：清灰门的朝向。
- 传感器的指针、浮球、比重计按 `power` 分三档显示：0、1～7、8～15。

## 没做的

- 自由砌筑的铅槽、储罐（018 表里"砌筑，每格 1000"）：现在是固定 1 格的方块。
- 酸坛、玻璃管、竹管、钢管、压滤机、钢瓶、压缩机、风机、洗涤塔的独立方块。
- 管道耐压、耐温；管道的缓慢腐蚀。
- 气体设备的耐蚀（表里的湿氯、干氯两列有数据，没有设备去查它）。
- 露天气体的风向偏移；空气状态存档。
- 其余危险物（白磷自燃、浓硫酸加水喷溅以外的灼伤等）。NO₂ 的迟发伤害、氢气与空气的爆鸣、钠遇水、SO₃ 的酸雾由 latechem 模块做了（014 M4e）；HF 在合成模块。
- 容器的液位、颜色渲染（没有客户端渲染器，液量也不同步到客户端）；贴图见 `scripts/texture_requests/fluids.md`。
- 物品形态的溶液不随时间冷却。

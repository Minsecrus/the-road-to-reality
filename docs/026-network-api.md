# 网络接口

机械网络和电网共用的图维护与结算框架，在 `com.trtr.network`。使用者是 `com.trtr.power` 和 `com.trtr.electric`。流体和气体不走这里：它们每次从端点出发找路（[027](027-fluid-api.md)）。

## 分层

| 类 | 依赖 Minecraft | 作用 |
|---|---|---|
| `NetworkGraph<K, N, E>` | 否 | 图：节点按键存放，连接带类型，增量维护连通分量 |
| `NetworkGraph.Component<K>` | 否 | 一个连通分量 = 一个网络；带编号和随拓扑作废的缓存 |
| `NetworkPaths<K>` | 否 | 从一组源出发的最小代价路径（Dijkstra） |
| `PowerNode`、`PowerLink`、`TorqueCurve`、`PowerSettlement` | 否 | 机械网络的节点接口与每秒结算 |
| `ElectricNode`、`SeriesCellGroup`、`ElectricSettlement` | 否 | 电网的节点接口与每秒结算 |
| `NetworkType<N, E>` | 是 | 一种网络在游戏里的接线：每个世界一张图，每秒结算 |
| `NetworkNodeBlockEntity<N, E>` | 是 | 节点方块实体基类：加载时加入，移除或卸载时退出 |
| `NetworkTicker` | 是 | 订阅世界刻，驱动全部 `NetworkType` |

## 图

```java
NetworkGraph<BlockPos, MyNode, MyLink> graph = new NetworkGraph<>();   // 上限 MAX_NODES
AddResult result = graph.add(pos, node, links);   // links: 对端位置 → 连接类型
graph.remove(pos);
graph.connect(a, b, link);  graph.disconnect(a, b);
Component<BlockPos> network = graph.component(pos);   // network.nodes()、size()、id()
graph.node(pos);  graph.links(pos);  graph.components();
```

规则：

- **连接是对称的**。`add` 时 `links` 里不在图中的对端被忽略；对端以后加入时由它带上这条连接。所以加入顺序无关紧要，两边各自声明"我连着谁"即可。
- **增量维护**。加入节点时把它碰到的分量并入其中最大的一个；移除节点或连接时只从原来的邻居出发在本分量内洪泛，分裂出的碎片里最大的一块保留原来的 `Component` 对象（编号不变，结算相位不变），其余成为新分量。
- **上限**。合并后的分量会超过上限时，`add` 返回 `TOO_LARGE`、`connect` 返回 `false`，图保持原样。上限按单个网络计，不是全图。
- **未加载即不存在**。图里只有在场的节点：区块卸载时节点退出，加载时再加入。图不存档，重进世界后由方块实体陆续加入自然重建。
- **重新加入**。同一个键再次 `add` 等于先移除再加入，用来表达连接状况的改变（离合器通断、阀门开关）。
- **缓存**。`component.cached(key, compute)` 存一条依附于拓扑的结果（路径效率、线路电阻树）；成员或连接一变就作废，`key` 不同也重算。

## 接入一种新网络

1. 定义节点类型 `N`（通常是方块实体实现的接口）和连接类型 `E`（枚举即可）。
2. 登记网络类型，给出每秒结算函数：

```java
public static final NetworkType<PipeNode, PipeLink> TYPE = NetworkType.register("pipe",
        (level, graph, component) -> PipeSettlement.settle(graph, component));
```

3. 方块实体继承 `NetworkNodeBlockEntity<N, E>`，实现三个方法：

```java
protected NetworkType<N, E> networkType();      // 属于哪种网络
protected N networkNode();                      // 放进图里的对象，通常 return this
protected Map<BlockPos, E> networkLinks();      // 此刻连着哪些位置
```

`networkLinks()` 里访问邻居前先 `level.isLoaded(pos)`，不要触发区块加载；可以返回尚未加入网络的位置。
基类处理 `onLoad`、`setRemoved`、`onChunkUnloaded`。连接状况改变后调用 `rejoinNetwork()`。
`ensureJoined()` 立即加入（`onLoad` 晚一刻才来，游戏测试和放置反馈需要它）；`networkRefused()` 表示因上限被拒；`networkComponent()` 取所在网络。

4. 结算函数遍历 `component.nodes()`，汇总供需，把结果写回各端点。结算中端点可能改动世界进而改动图，所以先把键复制一份再遍历（`PowerSettlement` 即如此）。

`NetworkTicker` 每刻调用各 `NetworkType`，按 `(gameTime + component.id()) % 20 == 0` 把网络错开，每个网络每 20 刻结算一次。
`type.settle(level, pos)` 立即结算 `pos` 所在的网络一秒，游戏测试用它推进。

## 机械结算

`PowerSettlement.settle(graph, component, faces)`，节点实现 `PowerNode`，连接实现 `PowerLink`。`belt()` 为假的连接把两头咬死，一组咬死的节点是一根轴（`ShaftLayout`）；皮带连着两根轴。`faces` 给出节点朝某个邻居的那一面比自己的轴快几倍，游戏里是 `MechanicalBlockEntity.faceRatio(side)`。

```
每根轴：惯量 × 转速的变化 = Σ drive − Σ resistance ÷ 齿轮效率 − Σ drag ± 皮带拉力     （力按秒末的转速取）
皮带：  拉力 = 最大拉力 × 带速差 ÷ 弹性滑动，封顶在最大拉力，过了就是打滑
每秒：  动力源做的功 = 机器吃的功 + 热 + 轴上动能的增减
```

转速是节点自己的状态：`speed()` 读，`spin()` 写，存档。轴断开时各自带着转速走，接上时按动量合成一份，所以拼拼拆拆不会多出能量。转动惯量不许随工况变。

**写一台机器**：继承 `MechanicalBlockEntity`，给出
- `demandWatts()`：手上这点活按额定转速干要多少功率，没活干报 0。活重了就多报：切得快、轧得厚、提得重。
- `ratedSpeed()`：缺省是天轴 `Shafting.LINE`；水轮、人畜直接带的慢机器覆写成 `Shafting.MILL`。
- `work(ratio)`：干一秒的活，`ratio` 是转速比额定转速，可以大于 1，封顶 `Shafting.USEFUL_OVERSPEED`。按周期出活的用 `MechanicalPower.advance(进度, ratio, 周期秒)`。
- 阻力随转速变的（风扇、发电机）再覆写 `resistance()`，曲线见 `TorqueCurve`。

**写一个动力源**：覆写 `drive()` 返回这一秒的扭矩曲线，没力可出返回 null；越快必须越小。在 `work` 里按 `lastResult().watts()` 扣燃料、水、汽，用掉的就是真正做的功。转子重的覆写 `inertia()`。

`drive()`、`resistance()` 每次结算各问一次，可以在里面读世界。齿轮效率（`loss()`）取从最近动力源走来损失最小的那条路，只在拓扑或出力的源换了时重算。

`Result` 是一个节点的结果：自己的 `speed`、`ratio`、`torque`、`watts()`，和它那根轴的账 `line`（动力源做的功、最多给得出多少、机器吃的、变成热的、皮带送来的、存着的动能、顶得出和要多大扭矩才起步、齿轮别死没有）。`stalled()` 是有力在顶却转不动。

皮带两头的 `beltRadius()`、`beltPull()` 定传动比和拉力，`beltRan(丢速, 热, 打滑)` 每秒告诉它跑得怎样。新皮带用 `PulleyBlockEntity.registerBelt(物品 id, 拉力)` 登记。

每个机械部件都实现 `measure.Turning`：轴速、扭矩、功率；齿轮箱各面转得不一样快，按面报。状态行走 `knowledge.Senses.turning / straining`，先说看得见的快慢，带着测功仪才有数。水轮机另有 `gate()`，导叶开了几成，就是水头、流量给得出的用掉了几成。

**画面**：`turnsInView()` 为真的部件，转速变了才由 `ShaftMotion` 发给客户端，`power.client.ShaftClient` 按转速画；方块状态 `running=true` 的模型只留不动的架子（生成脚本的 `turning_states`）。

## 电气结算

`ElectricSettlement.settle(graph, component)`，节点实现 `ElectricNode`，连接类型不限。一张网一种电（`ElectricSupply`：电压和频率，频率 0 是直流），由网上第一个报 `supply()` 的电源定；碰上合不来的（直流碰交流、电压差两成以上）这一秒谁也送不出电。

```
每个用电器的电流 = √(demandWatts()² + reactiveVars()²) ÷ 线电压，沿电阻最小的路径从最近的发电机（或有电的蓄电池）取电
线损 = Σ 每段电流² × resistanceOhm()；共用线段上电流相加
P供 − 线损 ≥ P需：ratio = 1，富余的给蓄电池充电，充电有损失，再富余就没有发出来
否则：全部用电器按同一 ratio 降电流，ratio 解 ratio·P需 + ratio²·线损 = P供
```

**电的账两头对得上。** `generationWatts()` 是这一秒给得出多少，不是送了多少。结算把用掉的、线上发热的、存进电池的加起来，按各电源给得出的多少分摊，用 `supplied(W)` 告诉每一台，`Result.generation()` 就是这个和。太阳电池板一类 `unregulated()` 的先用：它没有阀门可关。蓄电池这一秒给得出多少，由它的内阻和终止电压定（`EnergyBuffer.dischargeWatts()`、`ElectricSources.leadAcidDischargeWatts`），拖得再狠也不会把一天的电一秒倒空。

**轴、线、铁芯另一侧各按自己的拍子结算，先后差一秒。** 这一秒收下没送完的记在 `Unspent` 里，下一秒先用、少收这么多。真机器里它是转子的动能（机组的惯性常数约二到九秒），所以发电机从轴上取走的功，不是上了线，就是绕组的热，或者还在转子里。从前这一段差额和发电机多要的百分之五直接消失。

**漏电也在这本账里。** 节点报 `leakOhms()`（对地的绝缘电阻），接地极报 `earthOhms()`。网上有接地极，漏的电流 = 电压 ÷（绝缘电阻 + 接地电阻），沿着同一棵树从电源流过来，要有人发，也让线发热；每一段往下一共漏了多少由 `leaking(A, Ω)` 告诉它。没有接地极，漏不出电流。会潮会老的绕组和电缆把这些交给 `electric.DeviceInsulation`（规则在 `process.Insulation`），节点实现 `Insulated` 就行，摇表、触电、击穿都不用再写。

**断开归 `electric.Faults` 管。** 结算之后它看谁热够了、谁先够，同一条路上先断的救下后断的；短路用 `Faults.shortCircuit(level, pos)`，从那里往电源找。会断的实现 `ElectricNetwork.Protective`：`opensAt()` 是这一秒里的先后，`letsThrough()` 是上下两级比大小用的。断的时候会收到原因（`Faults.Cause`），留一块 `Faults.Flag`。

电网没有停转一说，只会越来越暗。每个节点是一段导体，自己给出这一段的电阻：`ElectricSettlement.segmentResistance(长度, 材料相对电阻, 截面系数)`，母线乘 `BUSBAR_FACTOR`。结算后 `settled(result, ratio, 流过本段的电流)` 被调用，熔断器、电流表从这里取数。

| 接口 | 用途 |
|---|---|
| `LineLink` | 自己有电阻的连接（一档架空线，[041](041-power-lines.md)）：线损和选路都算它，结算后告诉它流过多少电流。别的连接不损耗 |
| `ElectricNode` | 通用：`supply()` 送的是什么电、`accepts(电)` 用不用得了（默认 110 V 上下两成，直流交流都行）、`reactiveVars()` 无功、`resistanceOhm()`、`generationWatts()` 给得出多少、`supplied(W)` 实际送出多少、`demandWatts()`、`battery()`、`settled(...)` |
| `ElectricNetwork.GridAware` | 调得动出力的电源：`capacityWatts()` 开口要的话最多拿得出多少，`gridWants(W)` 下一秒该由它送多少。全网要的按各台拿得出多少分，弱的不会先垮，强的补上；变压器把这个数隔着铁芯传过去（`gridSpares`） |
| `ElectricNode.Generator` | 发电机：`shaftWatts()` 乘机器自己的效率 |
| `ElectricNode.Motor` | 电动机：`Motor.shaftWatts(电功率)` |
| `ElectricNode.CellGroup` | 串联电解槽组：需求来自 `SeriesCellGroup` |

`SeriesCellGroup(单槽电压, 槽数, 额定电流)`：`idealCount(单槽电压)` 是正好吃满母线的槽数；槽组电压不超过母线才通电（`runs()`）；通电时从母线取 母线电压 × 额定电流，其中 `usefulFraction()` 用在电解上，其余 `wastedWatts()` 耗在电阻上；电网吃紧时每槽电流 `cellAmperes(ratio)`，产量与它成正比。

发电机同时是轴上的负载和电网的 `Generator`：只取电网用得上的轴功率，慢到临界转速就不发电，所以不会把轴拖停。它拿得出多少（`capacityWatts()`）看轴上的动力源此刻还余多少，同一根轴上有几台发电机时由它们分，谁也不把全部余量当成自己的。电动机按自己的转速向电网要电，下一秒用得到的电换成扭矩。

`ElectricEndpoint.connects(side)` 说哪一面接线。两台交流发电机进了同一张网，由 `electric.Synchronism` 管同步：节点实现 `Synchronism.Machine`，差着拍子合到一起的被甩出去。变压器线圈把两张网的功率和无功互相转达，晚一秒。

## 性能

- 结算 O(节点数)：遍历一次问力和阻力，再遍历一次写回。机械网络另要解出各轴的转速，只有皮带多时才看得见：几百条皮带连成一张网也就几十毫秒。
- 分轴和路径（Dijkstra）的结果缓存在分量上，只在拓扑或源集合变化时重算。
- 增删节点的代价限于受影响的分量，最坏 O(分量大小)。
- 图只在服务端线程访问，不加锁。

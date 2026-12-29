# 网络接口

机械、电、流体、气体四种网络共用的图维护与结算框架（023 四、通用系统 网络）。代码在 `com.trtr.network`。
机械网络（`com.trtr.power`）是第一个使用者，电、流体、气体模块照同样的方式接入。

## 分层

| 类 | 依赖 Minecraft | 作用 |
|---|---|---|
| `NetworkGraph<K, N, E>` | 否 | 图：节点按键存放，连接带类型，增量维护连通分量 |
| `NetworkGraph.Component<K>` | 否 | 一个连通分量 = 一个网络；带编号和随拓扑作废的缓存 |
| `NetworkPaths<K>` | 否 | 从一组源出发的最小代价路径（Dijkstra） |
| `PowerNode`、`PowerLink`、`EnergyBuffer`、`PowerSettlement` | 否 | 机械网络的节点接口与每秒结算 |
| `ElectricNode`、`SeriesCellGroup`、`ElectricSettlement` | 否 | 电网的节点接口与每秒结算（尚无电气方块） |
| `NetworkType<N, E>` | 是 | 一种网络在游戏里的接线：每个世界一张图，每秒结算 |
| `NetworkNodeBlockEntity<N, E>` | 是 | 节点方块实体基类：加载时加入，移除或卸载时退出 |
| `NetworkTicker` | 是 | 订阅世界刻，驱动全部 `NetworkType` |

纯 Java 的部分由 JUnit 覆盖：`NetworkGraphTest`、`PowerSettlementTest`、`ElectricSettlementTest`。

## 图

```java
NetworkGraph<BlockPos, MyNode, MyLink> graph = new NetworkGraph<>();   // 上限 MAX_NODES = 4096
AddResult result = graph.add(pos, node, links);   // links: 对端位置 → 连接类型
graph.remove(pos);
graph.connect(a, b, link);  graph.disconnect(a, b);
Component<BlockPos> network = graph.component(pos);   // network.nodes()、size()、id()
graph.node(pos);  graph.links(pos);  graph.components();
```

规则：

- **连接是对称的**。`add` 时 `links` 里不在图中的对端被忽略；对端以后加入时由它带上这条连接。所以加入顺序无关紧要，两边各自声明"我连着谁"即可。
- **增量维护**。加入节点时把它碰到的分量并入其中最大的一个；移除节点或连接时只从原来的邻居出发在本分量内洪泛，分裂出的碎片里最大的一块保留原来的 `Component` 对象（编号不变，结算相位不变），其余成为新分量。
- **上限**。合并后的分量会超过 4096 个节点时，`add` 返回 `TOO_LARGE`、`connect` 返回 `false`，图保持原样。上限按单个网络计，不是全图。
- **未加载即不存在**。图里只有在场的节点：区块卸载时节点退出，加载时再加入。图不存档，重进世界后由方块实体陆续加入自然重建。
- **重新加入**。同一个键再次 `add` 等于先移除再加入，用来表达连接状况的改变（离合器通断、阀门开关）。
- **缓存**。`component.cached(key, compute)` 存一条依附于拓扑的结果（路径效率、线路电阻树）；成员或连接一变就作废，`key` 不同也重算。

## 接入一种新网络

1. 定义节点类型 `N`（通常是方块实体实现的接口）和连接类型 `E`（枚举即可）。
2. 登记网络类型，给出每秒结算函数：

```java
public static final NetworkType<PipeNode, PipeLink> TYPE = NetworkType.register("fluid",
        (level, graph, component) -> FluidSettlement.settle(graph, component));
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

`PowerSettlement.settle(graph, component)`，节点实现 `PowerNode`，连接实现 `PowerLink`。

```
供给 = Σ supplyWatts()（+ 飞轮放出的）
需求 = Σ demandWatts() ÷ 该负载到最近动力源的传动效率
供给 ≥ 需求：ratio = 1，富余的存进 EnergyBuffer
否则：ratio = 供给 ÷ 需求；低于 0.3 时 ratio = 0
没有负载：源空转，ratio = 1（供给为零则为 0）
```

传动效率 = 路径上每个节点和每条连接的 `(1 − loss())` 连乘，取效率最高的路径。损耗常数：木轴 0.01、铁轴 0.003、齿轮箱 0.03、皮带 0.05（`PowerSettlement.*_LOSS`）。路径只在拓扑或"正在出力的源的集合"改变时重算。

`supplyWatts()`、`demandWatts()` 每次结算各调用一次，可以在里面读世界（水轮查水、风车查天气）。结算后每个节点的 `settled(Result)` 被调用一次，`Result` 含 `supply`、`ratedDemand`、`grossDemand`、`bufferWatts`、`ratio`。端点在 `settled` 里按 `ratio` 干一秒的活；按周期出活的机器用 `MechanicalPower.advance(进度, ratio, 周期秒)`。

飞轮等储能件实现 `EnergyBuffer` 并从 `PowerNode.buffer()` 返回。一步是一秒，焦耳与瓦一比一折算。飞轮不会为一个反正要停转的网络放能。

## 电气结算

`ElectricSettlement.settle(graph, component)`，节点实现 `ElectricNode`，连接类型不限。直流、单一电压 110 V（`BUS_VOLTS`）。

```
每个用电器的电流 = demandWatts() ÷ 110，沿电阻最小的路径从最近的发电机（或有电的蓄电池）取电
线损 = Σ 每段电流² × resistanceOhm()；共用线段上电流相加
P供 − 线损 ≥ P需：ratio = 1，富余的给蓄电池充电（存入 75%）
否则：全部用电器按同一 ratio 降电流，ratio 解 ratio·P需 + ratio²·线损 = P供
```

电网没有 30% 停转一说。每个节点是一段导体，自己给出这一段的电阻：`ElectricSettlement.segmentResistance(长度, 材料相对电阻, 截面系数)`，母线乘 `BUSBAR_FACTOR`（1/20）。结算后 `settled(result, ratio, 流过本段的电流)` 被调用，熔断器、电流表从这里取数。

| 接口 | 用途 |
|---|---|
| `ElectricNode` | 通用：`resistanceOhm()`、`generationWatts()`、`demandWatts()`、`battery()`、`settled(...)` |
| `ElectricNode.Generator` | 发电机：`shaftWatts()` × 85% |
| `ElectricNode.Motor` | 电动机：`Motor.shaftWatts(电功率)` = × 85% |
| `ElectricNode.CellGroup` | 串联电解槽组：需求来自 `SeriesCellGroup` |

`SeriesCellGroup(单槽电压, 槽数, 额定电流)`：`idealCount(单槽电压)` = ⌊110 ÷ 单槽电压⌋；槽数 × 单槽电压 ≤ 110 才通电（`runs()`）；通电时从母线取 110 × 额定电流，其中 `usefulFraction()` = 槽组电压 ÷ 110 用在电解上，其余 `wastedWatts()` 耗在电阻上；电网吃紧时每槽电流 `cellAmperes(ratio)`，产量与它成正比。

电气方块（发电机、导线、电解槽）由后续模块实现：登记一个 `NetworkType<ElectricNode, …>`，方块实体继承 `NetworkNodeBlockEntity`，发电机同时是机械网络的负载（`PowerNode.demandWatts()`）和电网的 `Generator`。

## 性能

- 结算 O(节点数)：遍历一次取供需，再遍历一次写回。传动件的默认方法直接返回 0。
- 路径（Dijkstra）结果缓存在分量上，只在拓扑或源集合变化时重算。
- 增删节点的代价限于受影响的分量，最坏 O(分量大小)，上限 4096。
- 图只在服务端线程访问，不加锁。

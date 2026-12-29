# settlers：移民与经济

包 `com.trtr.settler`，规则放 `com.trtr.process` 新文件。规格：`docs/021` 三（移民）、四（经济）、五（聚落设施）及末尾实现状态；ADR-015。用 `com.trtr.civ` 的接口（`Civilization.level`、`CivilizationEvent.LevelChanged`、`CivModule.settlersRule()`）。
先读的代码：工人要操作的设备 `KilnBlockEntity`、`CrucibleFurnaceBlockEntity`、`FirewoodStackBlock`、`com.trtr.forge`、`com.trtr.lime`、`com.trtr.power`、`com.trtr.life`（粮食、盐、床铺）、`com.trtr.environment` 若已存在（`Pollution.at`）。

按顺序交付，每层测试通过再做下一层：
1. 纯规则与 JUnit：吸引力公式与人口上限；每日需求与满意度表；效率（满意度、熟练度）；物品基准价值沿最便宜工艺路线递归计算，稀缺系数 0.5～3，提供 `Economy.registerRoute`；铸币价值按金属含量。
2. 聚落：营火广场判定（常燃篝火 + 8 格内 ≥3 张有顶床位），存为 SavedData（建立者与授权名单）；仓库旗；每 5 个游戏日的到来判定，受 `trtrSettlers` 控制；`settler` 实体（复用原版人形模型加可染色简单贴图，持久化，需要床和仓库里的食物，断粮 3 日或满意度低于 20 持续 5 日离开）。
3. 工作：工牌指派；`Profession` 登记表，每个职业是基于现有方块接口的小状态机。至少端到端实现并测试：采集者、农夫、樵夫、烧炭工（用真实柴堆：码、点、封、开、收）、陶工、冶工（按配料单操作坩埚炉）。工人只能做主人亲手做成过的工序（说明用的是自己的事件观察还是文明等级粗门槛）。
4. 配料单：可书写物品，记录一炉的操作序列，冶工原样重放；录制靠观察交互事件，确需在 `CrucibleFurnaceBlock` 追加监听列表时只加一个静态列表并写明。
5. 行商与货币：人口 ≥12 时定期到访，货物按文明等级取自数据（只用集成分支里存在的原料，缺的列出）；按计算价值易货；币范与钱币，成色由试金石钩子检查；集市摊位显示本地价格。邻近聚落、道路码头、学堂医馆在以上全部完成后才做，没做要写明。
游戏测试 `SettlerGameTests`：每个职业在小场景里跑通（用公开的 `workStep()` 推进，正常游戏仍用真实寻路）；需求、满意度、离开；到来受游戏规则和床位限制；配料单录制与重放得到相同的熔体；行商货物随等级，易货价值平衡。生成脚本 `scripts/generate_x_settlers_data.py`。在 021 末尾追加 `### 移民与经济（settlers 模块）`。实体类型需要模块内自建一个 DeferredRegister；渲染器等客户端类与公共类隔离。

# environment：污染与环境

包 `com.trtr.environment`。规格：`docs/018` 污染与环境（四个量、后果、治理、废物利用表）与气体；`docs/015` 环境后果；ADR-014（局部、可逆、可关）。规则用已登记的 `com.trtr.civ.CivModule.pollutionRule()`，不另登记。
先读的代码：`com.trtr.fluid.Atmosphere` 与气体设备、`com.trtr.dressing`（`Emissions` 已接入 Atmosphere；尾矿物品）、`com.trtr.life.Soils`（溢出回调、土壤 pH、产量）、`com.trtr.rockbreak`（区块附加数据的登记写法）、`com.trtr.lime`、`com.trtr.geology`、`com.trtr.compat.api.Climate`、`com.trtr.knowledge`（`Probes`、`Milestones`）。

交付：
1. 每区块的污染状态（数据附加）：酸性气体、粉尘与金属烟、废水、固体废物四个量；来源累积，按游戏日指数衰减；下风向最多 3 个区块的扩散（每个世界一个盛行风向加天气）。纯规则与 JUnit。
2. 来源：观察实际到达露天的气体（`Atmosphere` 没有监听口时只追加一个，如 `registerOpenAirListener`），按物质分类；废水（从容器倒到地面或水体的液体、丢进水里的尾矿、雨中裸露黄铁矿与煤矸石的酸性矿水）；固体废物（按方块标签 `trtr:waste/solid` 计，`trtr:waste/sulfide` 放 H₂S）。
3. 后果，全部局部、可逆、受 `trtrPollution` 控制：酸性气体下草叶变色、作物减产（需要时在 `Soils` 或 `CropNeeds` 追加乘数登记口）；裸铁生锈系数；土壤 pH 漂移；废水使下游水色改变、鱼变少；用污染的水灌溉减产；化肥溢出引起藻华；公开 `Pollution.at(level, pos)` 供移民模块用；金属与砷负荷通过公开监听口交给慢性中毒接口。客户端表现选最稳妥的做法并说明，必须对专用服务端安全。
4. 治理：石灰中和池；沉淀与尾矿池（尾矿沉为可再选的沉积物）；高烟囱稀释以 Atmosphere 的结果为准；烟道灰回收接上流体模块；废物利用表里只需现有物品的配方（渣砖、铺路料、矿渣水泥原料、黄铁矿烧渣制铁红）。
5. 读数：经 `Probes` 的水与土壤酸碱检查；`/trtr pollution` 调试命令（权限 2）；隐藏成就“无烟城”的钩子。
游戏测试 `EnvironmentGameTests`：露天放 SO₂ 使下风向酸性气体升高、作物减产；烟囱加吸收塔可避免；随模拟天数衰减；湿黄铁矿的酸水降低水质、石灰池恢复；尾矿入水与入池的差别；关闭规则后无后果；渣类配方唯一。生成脚本 `scripts/generate_x_environment_data.py`。在 018 末尾追加 `### 污染与环境（environment 模块）`。每刻开销有上限。

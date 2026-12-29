# compat-viewers：JEI、EMI、Jade

包 `com.trtr.compat.jei`、`com.trtr.compat.emi`、`com.trtr.compat.jade`、`com.trtr.compat.recipes`。规格：`docs/022` 一、六（联动不得透露超过玩家信息层次的内容）；`docs/029-integrations-world.md` 是另一组联动的写法，照它的方式做依赖与可选加载。
1. 依赖：自己联网查证 1.21.1 NeoForge 的 Maven 坐标与版本，不猜；每个模组一份 `gradle/compat/<模组>.gradle`（compileOnly，绝不做硬依赖）；不改 `build.gradle`；在 `neoforge.mods.toml` 追加可选依赖。三个模组都不在时模组照常加载、测试通过；联动类只经各模组自己的插件发现机制加载。
2. 与查看器无关的描述层 `com.trtr.compat.recipes`（纯数据，不引用 JEI/EMI）：每种世界内工序生成展示条目（类别、输入及数量、条件文字、输出），**从游戏实际使用的同一段代码推导**（调用 `KilnRecipes.result`、各规则类、登记表），不手抄表格。类别：打制、陶窑、柴堆、碎矿与淘洗、坩埚熔炼、浇铸、冷锻、组装、青铜、锻造目标、渗碳、淬火回火、石灰与砂浆、玻璃、捣碎磨锯与木工、选矿各设备、破岩方法，以及由代码里登记的反应生成的“反应”类别。
3. JEI 与 EMI 插件渲染这些条目。信息门槛接 `com.trtr.knowledge`：反应类别只列笔记本里已记录的反应；没有对应仪器时只显示火色词，不显示温度数值（用 `Descriptor` 与 `Notebook` 的现有接口）。
4. Jade 插件：陶窑、坩埚炉、柴堆（定性阶段）、炭堆、锻炉、石灰与玻璃窑及自由砌筑核心（结构是否有效及原因）、动力网络成员、晾架。数值同样过信息门槛。
5. 测试：描述层的 JUnit（每个类别非空；陶窑条目与 `KilnRecipes.result` 一致；坩埚示例与 `Crucible` 一致）；游戏测试 `CompatViewerGameTests` 确认描述层在服务端可构建且不触碰客户端类。**不得启动客户端**：插件只做到对真实 API 编译通过，并在报告里写明未经客户端运行。
生成脚本 `scripts/generate_x_compat_viewers_data.py`（类别标题等译文）。新文档 `docs/028-integrations.md`。

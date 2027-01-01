# 可选模组接入：JEI、EMI、Jade

两个配方查看器（JEI、EMI）和一个准星信息模组（Jade）怎么接、怎么加内容。季节、饰品栏、地图、脚本见 [029](029-integrations-world.md)。

三个模组**全部可选**，一个都不装时模组照常加载。

## 一、结构

| 层 | 位置 | 约束 |
|---|---|---|
| 描述层 | `com.trtr.compat.recipes` | 不引用 JEI、EMI、Jade，不引用客户端类；专用服务器上可以整个建出来 |
| 信息门槛 | `compat.recipes.InfoGate`（接口）、`compat.KnowledgeGate`（实现） | 查看器的一切显示只问这个接口 |
| 知识同步 | `compat.ViewerKnowledgeSync`、`ViewerKnowledgePayload`、`recipes.ViewerKnowledge` | 可选通道 `trtr:viewer_knowledge` |
| 入口 | `compat.CompatViewersModule`（`@Module`） | 只装门槛、登记通道；不引用任何插件类 |
| 插件 | `compat.jei`、`compat.emi`、`compat.jade` | 第三方类型只在这里；只由各模组自己的注解发现机制加载 |
| 构建 | `gradle/compat/{jei,emi,jade}.gradle` | 一律 `compileOnly`；不改 `build.gradle` |

模组自己的代码没有一处引用三个插件包里的类：`@JeiPlugin`、`@EmiEntrypoint`、`@WailaPlugin` 由对应模组扫描注解后加载，模组不在就没人加载它们。

### 依赖

坐标和版本写在 `gradle/compat/*.gradle`，版本范围写在 `neoforge.mods.toml`，都是 `optional`。升级时注意：

- JEI 只编译 API 构件，`neoforge.mods.toml` 的下限取用到的接口最早出现的版本。
- EMI 用 `api` 分类器的构件。
- Jade 在 NeoForge 上没有单独的 API 构件，只能对着模组 jar 编译，按 Modrinth 版本 id 钉住。Modrinth 仓库只在 `xaero.gradle` 里声明一次。

### 带着模组跑测试服务器

```
./gradlew.bat runGameTestServer -Ptrtr.viewerRuntime=true
```

只用于无窗口的测试服务器，检查三个模组同装时能不能加载。看画面用 `pwsh scripts/run_client_check.ps1 -Viewer jei`（或 `emi`），在隐藏桌面上把每个类别拍一张（[032](032-client-verification.md)）。

用模拟玩家的测试要用 `TestPlayers.mock`：原版的模拟连接没有协商自定义通道，Jade 在登录事件里发包就会报错。

## 二、描述层

每种世界内工序生成若干条 `ProcessEntry`：类别、输入格位（物品及数量，可有多个可互换的选项）、输出格位、若干行条件文字（语言键加参数）、工作温度、对应的反应 id。入口是 `ProcessCatalog.build(level)`。

条目**从游戏实际使用的代码推导**，不手抄表格：窑的转变问 `KilnRecipes`，温度用二分法向规则问出来；坩埚拿例子炉料真的跑一遍；选矿真的建一台设备调它的 `process`；锻造的步数在 `Forging.State` 上搜出来。这样规则一改，查看器跟着变，不会说假话。按时间推进、结算写在 tick 里的设备，调它们用的同一条规则。

加内容的办法：

- 给已有工序加东西，走它原来的登记口，条目自动出现。
- 新类别：`ProcessCategory` 加一项，在 `PureProcesses`、`GameProcesses` 或 `IndustryProcesses` 里写怎么推导，译文由 `scripts/generate_x_compat_viewers_data.py` 写。
- 新反应：登记进 `Notebook.registerReactions(...)`；设备不在各炉反应表里的，在 `ReactionDevices` 写发生地。
- 溶液的溶解、结晶、过滤没有固定的投入产出，不做条目，反应条目写明了在容器里发生。

一个类别构建时抛异常不会拖垮其余类别：记一条错误日志，那个类别为空（游戏测试会因此失败）。

## 三、信息门槛

查看器不得透露超过玩家信息层次的内容，理由见 [022](022-knowledge-and-instruments.md)。`InfoGate` 有三问，`KnowledgeGate` 用知识模块的现有接口回答：

| 问 | 回答 |
|---|---|
| 这条反应玩家知道吗 | 服务端：`Notebook.of(player).knowsReaction(id)`。客户端：同步来的摘要 |
| 它的方程式能显示吗 | 与笔记本界面同一条规则（`NotebookData.equationVisible`）：两边每种物质的化学式都已知 |
| 玩家手边有哪些仪器 | `Descriptor.instruments(player)`（背包里或 4 格内，两端各算各的） |

效果：

- **"反应"类别只列笔记本里记了的反应。** 其余类别照列。没有玩家（预加载）时一条反应也不列。
- **方程式**在化学式没认全时显示为"方程式未知"。反应名用 `reaction.trtr.<id>`，没有译文时显示 id，与笔记本相同。
- **窑炉和锻造的温度**交给 `Descriptor.fire`：没有测温手段只显示火色词（或"还没烧红""烫手"这类词）；火色卡给区间；水银温度计在量程内、高温计在任何温度给数值。每次绘制现问，拿到仪器后不用重载查看器。 工业工序的窗口（接触法、电炉、裂化、染料）直接写开尔文：那是操作规程里的定值，窗口只有几十度，火色词分不出来。
- 数量、秒数、次数这类玩家自己数得出来的数照常显示。

笔记本平时不同步到客户端，而 JEI、EMI 在客户端筛选，所以服务端把"记了哪些反应、各自的方程式能否显示"这份摘要发给玩家自己的客户端：登录时发一次，之后每秒比一次、变了才发。通道可选，没装本模组的客户端照常连接。

JEI 收到新摘要后把刚变成可见的条目补进去（`IRecipeManager.addRecipes`），不用重载。EMI 的公开接口没有"运行中追加配方"或触发重载的入口，所以 **EMI 只在它自己重载时（进世界、F3+T）按当时的摘要筛一次**，之后新记下的反应要到下次重载才出现。

## 四、Jade

文字在服务端由 `compat.jade.DeviceStatus` 按**提问的那位玩家**生成，客户端只负责显示；读不到数值的玩家的客户端根本收不到数值。

| 方块 | 显示 |
|---|---|
| 陶窑、坩埚炉、锻炉 | 空手右键本来就显示的那行状态；正在鼓风；有读数仪器时状态行里带着温度 |
| 柴堆 | 定性阶段（没点燃、冒白烟还在脱水、冒黄烟出焦油、青烟稀薄快成了）；盖得严不严。不报步数 |
| 炭堆、晾架 | 状态就在方块状态里，客户端直接读 |
| 石灰窑、玻璃窑及其他自由砌筑核心 | 结构是否有效，无效时给出原因；有效时火色与燃料数、玻璃料的状态；有读数仪器（火色卡、温度计、高温计）时才加砌体参数那一行 |
| 退火窑、消化坑 | 状态行 |
| 动力网络成员（含选矿机械） | 运转、转得慢、带不动、齿轮别死、没有力；加上空手右键的轴速 |

状态行里的冷热、酸碱、电压都由 `knowledge.Senses` 写：先写看得见的样子，看的人手边有仪器才添上读数。Jade 提问时用 `Senses.askedBy(玩家, …)` 说明是谁在看，别处取离设备最近的人。

## 五、扩展点

| 需要 | 用 |
|---|---|
| 换掉查看器的信息门槛 | `InfoGate.set(实现)`；传 `null` 恢复全部放行 |
| 知识变了时让打开着的查看器刷新 | `InfoGate.changed()`（客户端线程）；插件用 `InfoGate.addListener` 接 |

## 六、限制

- EMI 运行中不能追加新学到的反应，要等它下次重载：公开接口没有入口。
- `CompatViewerGameTests` 放在自己的测试批里，因为它会临时换掉全局的信息门槛。

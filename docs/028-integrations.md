# 可选模组接入：JEI、EMI、Jade

本文件记录 `compat-viewers` 模块：两个配方查看器（JEI、EMI）和一个准星信息模组（Jade）。季节、饰品栏、地图、脚本见 029。

三个模组**全部可选**。一个都不装时模组照常加载，`./gradlew.bat build runGameTestServer` 就是在这种状态下跑的。

**验证程度先说清楚：三个插件只做到"对着真实构件编译通过"，没有在客户端里运行过。** 界面排版、图标、翻页、悬浮提示的实际效果都未经验证。能在无窗口的测试服务器上验证的部分（描述层、信息门槛、Jade 服务端那一半的文字）有游戏测试。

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

### 依赖坐标

2026-12-29 联网查证（各仓库的 `maven-metadata.xml` 与 Modrinth 的版本接口）。

| 模组 | 仓库 | 坐标（compileOnly） | 说明 |
|---|---|---|---|
| JEI | `https://maven.blamejared.com/` | `mezz.jei:jei-1.21.1-common-api:19.76.1.484`、`mezz.jei:jei-1.21.1-neoforge-api:19.76.1.484` | 只有 API。用到的接口（`IRecipeCategory.getWidth/getHeight`、`setStandardSlotBackground`、`addItemStacks`、`IRecipeManager.addRecipes`）在 19.19.0 的 API 里已经有，所以 `neoforge.mods.toml` 写 `[19.19,)` |
| EMI | `https://maven.terraformersmc.com/releases/` | `dev.emi:emi-neoforge:1.1.24+1.21.1:api` | `api` 分类器的构件 |
| Jade | `https://api.modrinth.com/maven` | `maven.modrinth:jade:j3kLnyzH`（= Jade-1.21.1-NeoForge-15.11.0） | Jade 在 NeoForge 上没有单独的 API 构件，API 在模组 jar 里；按 Modrinth 版本 id 钉住。Modrinth 仓库（组 `maven.modrinth`）只在 `xaero.gradle` 里声明一次，`jade.gradle` 依赖它 |

`-Ptrtr.viewerRuntime=true` 另把三个模组本体加进运行类路径：`mezz.jei:jei-1.21.1-neoforge:19.76.1.484`（连同它要求的 `net.mezzdev.config:mezz_config-1.21.1-neoforge:0.7.1` 和 `mezz_config_gui-1.21.1-neoforge:mc1.21.1-0.7.1`）、`dev.emi:emi-neoforge:1.1.24+1.21.1`、`maven.modrinth:jade:j3kLnyzH`。

`neoforge.mods.toml` 追加了三条 `type = "optional"`：`jei [19.19,)`（客户端）、`emi [1.1,)`（客户端）、`jade [15,)`（两端）。

### 带着模组跑测试服务器

```
./gradlew.bat runGameTestServer -Ptrtr.viewerRuntime=true
```

只用于无窗口的测试服务器，**不要拿它跑客户端**。这次运行的结果：三个模组与本模组一起加载成功，Jade 找到并加载了 `com.trtr.compat.jade.TrtrJadePlugin`（服务端登记那一半真的执行了），`CompatViewerGameTests` 的 10 条全部通过。但当时的 155 条里有 7 条失败，全是 `KnowledgeGameTests` 里用模拟玩家的测试：Jade 在玩家登录事件里给模拟玩家发 `jade:server_ping_v1`，模拟连接不接受这个包。这是 Jade 与测试用模拟玩家之间的问题，与本模块的代码无关，但也因此**这个开关下拿不到"All N required tests passed"**，它只是一次加载检查，不是通过标准。

## 二、描述层

每种世界内工序生成若干条 `ProcessEntry`：类别、输入格位（物品及数量，可有多个可互换的选项）、输出格位、若干行条件文字（语言键加参数）、工作温度、对应的反应 id。入口是 `ProcessCatalog.build(level)`。

条目**从游戏实际使用的代码推导**，不手抄表格：

| 类别 | 条目怎么来 |
|---|---|
| 打制 | 遍历 `KnappingMenu.shapes()`；要敲掉的格数用 `KnappingPattern.offcuts` |
| 陶窑 | 把全部本模组物品、配方产出的带组件物品、各种碎矿和精矿、冷锻过的铜件逐个问 `KilnRecipes.accepts / result`；转变温度用二分法向 `KilnRecipes.result` 问出来（`Thresholds.lowest`），更高窑温结果不同的再列一条；燃料和烟囱节数由 `Heat.kilnTarget` 反推 |
| 柴堆 | `CharcoalHeap.simulate(敞开面数)` |
| 碎矿与淘洗 | `PowerRecipes.crush`、`OreDressing.wash` |
| 选矿 | 每种矿块（`Grains.isChunk`）过一遍每台设备：`SortingTableBlock.pick`、`MortarBlock.grind`、`PanItem.pan`、真的建一个 `DressingMachineBlockEntity` 调它的 `process`、`LodestoneItem.separate`；溜槽、电磁选机、堆烧的结算写在各自的 tick 里，这里调它们用的同一条规则（`Dressing.gravity / magnetic`、`Roasting.heap`）。给料取碎到该矿解离粒度的碎矿 |
| 坩埚熔炼、青铜 | 拿例子炉料真的跑一遍 `Crucible.step`，产物、炉渣、欠炭或过炭的说明都取自跑完的坩埚 |
| 浇铸 | 建一个 `CrucibleFurnaceBlockEntity`，装上金属液，调它的 `cast(形状)` |
| 冷锻 | `MaterialProperties.copperWorkLimit` |
| 组装 | 遍历配方管理器里的 `ToolAssemblyRecipe`，成品由配方自己的 `assemble` 算 |
| 锻造目标 | 遍历 `Forging.Product`；各锤法的次数在 `Forging.State.after` 上广度优先搜出来；温度窗口取 `ForgeHeat.windows` |
| 渗碳 | `CarburisingBoxItem.pack` → 设保温秒数 → `unpacked`，与玩家走的是同一段 |
| 淬火回火 | `Workpieces.quench`、`Treatment.heatedTo` |
| 石灰与砂浆 | `KilnHearthBlockEntity.result`（温度同样二分问出）、真的建一个消化坑实体加水投料、`MortarItem.mortared` |
| 玻璃 | `GlassRules.melt / fining / type / color`、`Glassware.blown / annealed` |
| 捣、磨、锯 | 全部物品逐个问 `ProcessorBlockEntity.Kind.result` |
| 木工 | `WoodworkingRecipes.all()` |
| 破岩 | `RockDamage.actionsToBreak`、`FireSetting`、`Blasting`，以普通石头的硬度为例 |
| 反应 | 各设备实际求解用的反应表（坩埚取运行时的表）、各模块的反应清单、笔记本的反应目录 `Notebook.catalog()`；每条注明发生地 |

一个类别构建时抛异常不会拖垮其余类别：记一条错误日志，那个类别为空（游戏测试会因此失败）。

服务器刚启动时一共 289 条（登记的窑规则、形状、矿块增加时条目跟着增加）：打制 5、陶窑 32、柴堆 3、碎矿与淘洗 7、选矿 35、坩埚 5、浇铸 18、冷锻 5、组装 14、青铜 3、锻造 15、渗碳 4、淬火回火 9、石灰 8、玻璃 4、捣磨锯 46、木工 23、破岩 4、反应 49。

后来加了鞣皮、石磨盘（在捣磨锯里）、零活（蘸锡、熬酱、过氧化氢漂白）和磨床换砂轮。没有做成条目的：流体容器里的溶液操作（反应条目写明了发生地）、风箱与动力源本身。

## 三、信息门槛（022 一、六）

查看器不得透露超过玩家信息层次的内容。`InfoGate` 有三问，`KnowledgeGate` 用知识模块的现有接口回答：

| 问 | 回答 |
|---|---|
| 这条反应玩家知道吗 | 服务端：`Notebook.of(player).knowsReaction(id)`。客户端：同步来的摘要 |
| 它的方程式能显示吗 | 与笔记本界面同一条规则（`NotebookData.equationVisible`）：两边每种物质的化学式都已知 |
| 玩家手边有哪些仪器 | `Descriptor.instruments(player)`（背包里或 4 格内，两端各算各的） |

效果：

- **"反应"类别只列笔记本里记了的反应。** 其余类别照列。没有玩家（预加载）时一条反应也不列。
- **方程式**在化学式没认全时显示为"方程式未知"。反应名用 `reaction.trtr.<id>`，没有译文时显示 id，与笔记本相同。
- **温度**一律交给 `Descriptor.fire`：没有测温手段只显示火色词（或"还没烧红""烫手"这类词）；火色卡给 100 K 的区间；水银温度计在量程内、高温计在任何温度给数值。每次绘制现问，拿到仪器后不用重载查看器。
- 数量、秒数、次数这类玩家自己数得出来的数照常显示。

笔记本平时不同步到客户端，而 JEI、EMI 在客户端筛选，所以服务端把"记了哪些反应、各自的方程式能否显示"这份摘要发给玩家自己的客户端：登录时发一次，之后每秒比一次、变了才发。通道可选，没装本模组的客户端照常连接。

JEI 收到新摘要后把刚变成可见的条目补进去（`IRecipeManager.addRecipes`），不用重载。EMI 的公开接口没有"运行中追加配方"或触发重载的入口，所以 **EMI 只在它自己重载时（进世界、F3+T）按当时的摘要筛一次**，之后新记下的反应要到下次重载才出现。

## 四、Jade

文字在服务端由 `compat.jade.DeviceStatus` 按**提问的那位玩家**生成，客户端只负责显示；读不到数值的玩家的客户端根本收不到数值。

| 方块 | 显示 |
|---|---|
| 陶窑、坩埚炉、锻炉 | 空手右键本来就显示的那行状态；正在鼓风；有读数仪器时加一行温度 |
| 柴堆 | 定性阶段（没点燃、冒白烟还在脱水、冒黄烟出焦油、青烟稀薄快成了）；盖得严不严。不报步数 |
| 炭堆、晾架 | 状态就在方块状态里，客户端直接读 |
| 石灰窑、玻璃窑及其他自由砌筑核心 | 结构是否有效，无效时给出原因；有效时火色与燃料数、玻璃料的状态；有读数仪器（火色卡、温度计、高温计）时才加砌体参数那一行和温度 |
| 退火窑、消化坑 | 状态行 |
| 动力网络成员（含选矿机械） | 运转、动力不足、过载停转、没有动力；加上空手右键的网络读数 |

状态行里的火色词经过 `StatusDecorators`，那是按离炉子最近的玩家修饰的（知识模块的既有行为）；单独加的温度行按提问的玩家算。

## 五、扩展点

| 需要 | 用 |
|---|---|
| 换掉查看器的信息门槛 | `InfoGate.set(实现)`；传 `null` 恢复全部放行 |
| 知识变了时让打开着的查看器刷新 | `InfoGate.changed()`（客户端线程）；插件用 `InfoGate.addListener` 接 |
| 给"反应"类别加反应 | 登记进笔记本目录：`Notebook.registerReactions(...)`，条目自动出现 |
| 让新矿块出现在选矿条目里 | 加进物品标签 `trtr:ore_chunks` |
| 新的打制形状、窑规则、捣磨锯规则、木工图样 | 用各自原有的登记口，条目自动出现 |

这几行还没有抄进 024 的扩展点表（多条线同时改那张表会冲突），合并时补上。

## 六、已知问题

- `CompatViewerGameTests` 放在自己的测试批 `compat_viewers` 里。原因之一是它们会临时换掉全局的信息门槛；原因之二是把这 10 条放进默认批会改变默认批的分组，这时 `SettlerGameTests.farmerTillsSowsAndReaps` 稳定失败（"Eight sheaves in the store: 0"）。那条测试与本模块的代码无关：在服务器启动时就把整个描述层建三遍、测试分组不变，169 条全部通过。它对"和哪些测试分在同一批"敏感，原因没有查。

- `lime_slaking` 这个反应 id 有两份定义（`LimeChemistry` 的有 700 K 上限，`FluidReactions` 的没有）。笔记本按 id 记，条目也按 id 只列先登记的那条，发生地两处都标。
- 地质模块的通用矿块 `trtr:ore_chunk` 还没进 `trtr:ore_chunks` 标签，所以选矿条目现在只有孔雀石、辉铜矿（原版粗铜）、砷黝铜矿三种矿；磁选条目要等有磁性矿物的矿块进标签后才会出现。
- 陶窑、坩埚等状态行里的火色按最近的玩家修饰，见上。

## 实现状态

| 内容 | 状态 |
|---|---|
| 描述层：19 个类别、289 条 | 已实现。纯规则部分有 JUnit（`ProcessDescriptionTest`，柴堆、淘洗、坩埚、青铜、破岩、反应逐项与规则类对账）；其余有游戏测试（每个类别非空、每个格位都是登记过的物品、陶窑条目与 `KilnRecipes.result` 一致且低 2 K 不成立、石灰条目与窑床一致、选矿条目与 `Dressing` 一致、打制每种形状一条）。gaps-industry（docs/034）又加了 11 个 M4 类别（炼焦、鼓风炉、炼钢、轧制、机床、酸、碱、水泥、电解、电热、合成；`IndustryProcesses`，每台设备一条代表性条目） |
| 信息门槛接知识模块 | 已实现，有游戏测试（空笔记本不列反应、记一条列一条、化学式认全才有方程式、无仪器没有数值、火色卡给区间、高温计给数值） |
| 笔记本摘要同步 | 已实现；摘要内容与包的编码解码有游戏测试。真实客户端收包没有测过 |
| 每个语言键有中英文 | 已实现，有游戏测试 |
| Jade 服务端文字 | 已实现，有游戏测试（直接调用 `DeviceStatus`，不经过 Jade）。装着 Jade 的测试服务器上插件加载成功 |
| JEI 插件、EMI 插件、Jade 客户端显示 | 已实现，**只验证到对着真实构件编译通过；没有在客户端里运行过** |
| EMI 运行中追加新学到的反应 | 没做（EMI 公开接口没有入口） |
| 生活模块的工序条目 | 鞣皮、石磨盘、蘸锡、熬酱、漂白有条目；腌制本来就是合成配方 |
| 流体容器里的溶液操作 | 没做：溶解、结晶、过滤没有固定的投入产出，反应条目写明了在容器里发生 |

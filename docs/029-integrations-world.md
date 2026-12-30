# 可选模组接入：季节、饰品栏、地图、脚本

本文件记录 `compat-world` 模块：Serene Seasons、Curios、Xaero's Minimap / World Map、JourneyMap、KubeJS。JEI、EMI、Jade 见 028。

这些模组**全部可选**。一个都不装时，模组照常加载，行为与接入之前相同；`./gradlew.bat build runGameTestServer` 就是在这种状态下跑的。

## 一、结构

| 层 | 位置 | 约束 |
|---|---|---|
| 规则 | `process.ClimateRules`、`process.SiteKinds`、`chem.ScriptChemistry` | 纯 Java，JUnit 测 |
| 接缝 | `com.trtr.compat.api`：`Climate`、`ProtectiveSlots`、`MapMarkers`、`Sites` | 不出现第三方类型；每个接缝有默认实现和一个 `set(...)` |
| 接入 | `com.trtr.compat.<模组>` | 第三方类型只在这里；只有该模组存在时才加载 |
| 入口 | `com.trtr.compat.CompatWorldModule`（`@Module`） | 把玩法接到接缝上；`ModList.isLoaded` 为真才触碰接入类 |
| 构建 | `gradle/compat/<模组>.gradle` | 一律 `compileOnly`；不改 `build.gradle` |

别的模块只用 `com.trtr.compat.api`，不要引用 `com.trtr.compat.<模组>` 里的类。

### 依赖坐标

| 模组 | 仓库 | 坐标 | 说明 |
|---|---|---|---|
| Serene Seasons | `https://maven.minecraftforge.net/` | `com.github.glitchfiend:SereneSeasons-neoforge:1.21.1-10.1.0.9` | 运行时还需要 `GlitchCore-neoforge:1.21.1-2.1.0.0` |
| Curios API | `https://maven.theillusivec4.top/` | `top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1:api` | 9.6.x 要求 NeoForge ≥ 21.1.265，本项目是 21.1.248，所以停在 9.5.1；用到的接口两个版本相同 |
| JourneyMap API | `https://jm.gserv.me/repository/maven-public/` | `info.journeymap:journeymap-api-neoforge:2.0.0-1.21.1-SNAPSHOT` | 只有 API；JourneyMap 本体（6.0.x）自带同一份 API |
| Xaero's Minimap | `https://api.modrinth.com/maven` | `maven.modrinth:xaeros-minimap:irjR7dHk`（= 26.6.0） | Xaero 没有 API 构件也没有 Maven 仓库，只能对着发布的模组 jar 编译 |
| KubeJS | `https://maven.latvian.dev/releases` | `dev.latvian.mods:kubejs-neoforge:2101.7.2-build.382`、`dev.latvian.mods:rhino:2101.2.7-build.81` | |

Xaero's World Map 自己不存路径点，它显示的是小地图的路径点，所以没有单独的接入，也没有单独的依赖。

### 带着模组跑测试

```
./gradlew.bat runGameTestServer -Ptrtr.compatRuntime=true
```

这个开关把 Serene Seasons（连同 GlitchCore）、Curios、KubeJS（连同 Rhino）加进运行类路径，并把 `docs/examples/kubejs` 复制到 `run/m0-gametest/kubejs`。`CompatWorldGameTests.integrationsActivateExactlyWhenTheirModIsPresent` 这时验证三者真的接上了（示例脚本的每一项效果都有断言）。两个地图模组是客户端模组，专用测试服务器上跑不了，只做到"对着真实构件编译通过"。

注意：服务器启动失败时 `runGameTestServer` 任务仍可能显示成功，要以日志里的 `All N required tests passed` 为准。

## 二、气候接缝与 Serene Seasons

`Climate.isFreezing(level, pos)`、`Climate.isWinter(level, pos)`、`Climate.windFactor(level, pos)`。

| 用到的地方 | 问的是 | 默认（不装季节模组） | 装了 Serene Seasons |
|---|---|---|---|
| 下击、上击水轮封冻（013、018） | `isFreezing` | 群系冷到会下雪 | 同左，或有四季的群系处于冬季 |
| 含磷铁冷脆（017） | `isFreezing` | 群系冷到会下雪 | 同上 |
| 风车功率（018） | `windFactor` | 1 | 冬 1.15、春 1.05、夏 0.9、秋 1.0 |
| 链泵 | 单独的判据 | 从不封冻 | 有四季的群系处于冬季，且进水口上方露天；井下的水不冻 |

"有四季"指：主世界类维度（`natural`）、群系不在 `#sereneseasons:blacklisted_biomes` 里、不是 Serene Seasons 的热带群系。热带群系和其他维度完全按默认规则走。终年寒冷的群系一年四季都封冻。

规则表在 `ClimateRules`，`ClimateRulesTest` 逐条断言。

**已有代码的改动**（都是"加一个静态登记方法，原来的判据作默认值"）：

- `power.SourceBlockEntity`：新增 `setFreezeTest`、`setWindFactor`；`frozen()` 改为调用判据；风车功率乘上风力系数。
- `power.ChainPumpBlockEntity`：新增 `setFreezeTest`、`frozen()`；`demandWatts()` 和 `work()` 各加一个封冻条件。默认判据恒为假，所以不装季节模组时链泵行为不变。
- `forge.ForgeEvents`：新增 `setColdTest`；`onColdBreak` 改为调用判据。

未做：封冻时链泵的右键提示没有专门的"结冰"文字；水轮所在水体不会真的变成冰方块（那是 Serene Seasons 自己的事）。

## 三、防护栏位与 Curios

`ProtectiveSlots.worn(player)` 给出玩家穿着的全部物品；`ProtectiveSlots.wearing(player, 标签)` 判断是否穿着某类防护。默认只有四个盔甲栏；装了 Curios 后加上全部饰品栏。

防护物品（020 四）由生活模块提供，这里只用物品标签认定，不依赖任何物品类：

| 标签 | 含义 | Curios 栏位 |
|---|---|---|
| `trtr:protective/goggles` | 护目镜 | `head` |
| `trtr:protective/mask` | 面罩、口罩 | `face`（本模组定义） |
| `trtr:protective/gloves` | 手套 | `hands` |
| `trtr:protective/apron` | 围裙 | `body` |

四个标签现在是空的。生活模块在自己的生成脚本里 `tag('item', 'protective/gloves', [...])` 往里加物品，物品就自动能放进对应的 Curios 栏位，也自动被 `ProtectiveSlots.wearing` 认出来。做成盔甲的防护物品（占盔甲栏）同样有效。

数据文件（`scripts/generate_x_compat_world_data.py` 生成）：

- `data/trtr/curios/slots/face.json`：新栏位类型。
- `data/trtr/curios/entities/protective.json`：给玩家加 `head`、`face`、`hands`、`body` 四个栏位。
- `data/curios/tags/item/{head,face,hands,body}.json`：各引用上表对应的 `#trtr:protective/...`。

## 四、地图标记

```java
Sites.mark(serverPlayer, pos, Sites.ORE_SITE);              // 名字 = 种类名 + 坐标
Sites.mark(serverPlayer, pos, Sites.FURNACE, "石灰窑");      // 自己给名字
```

种类：`ore_site`（矿点）、`settlement`（聚落）、`furnace`（炉窑）；不认识的种类归为 `site`，标记照加。颜色和小地图符号在 `SiteKinds`。

地图模组的路径点都存在客户端，所以流程是：服务端发 `trtr:site_marker` 小包（位置、名字、种类）→ 客户端 `ClientSiteMarkers` → 装着哪个地图模组就记到哪个里，两个都装就都记，同名同坐标不重复。通道是可选的，对方没有这个通道（没装本模组的客户端、测试里的假玩家）就不发。

| 地图模组 | 做法 | 状态 |
|---|---|---|
| JourneyMap | 公开 API v2：`WaypointFactory.createWaypoint` + `IClientAPI.addWaypoint`，持久路径点，颜色按种类 | 只验证到编译 |
| Xaero's Minimap | 没有公开 API，用内部类把路径点加进当前世界的当前路径点组并存盘；版本不合时接住异常、记一条警告、之后不再尝试 | 只验证到编译（对照 26.6.0） |
| Xaero's World Map | 显示小地图的路径点，无需接入 | — |

笔记本模块（022 四"矿点"）落地时调用 `Sites.mark` 即可，不需要知道装了什么地图模组。

## 五、KubeJS

插件类 `com.trtr.compat.kubejs.TrtrKubeJSPlugin` 登记在 `src/main/resources/kubejs.plugins.txt`。脚本侧有一个全局对象 `TRTR`（启动脚本和服务端脚本里都有）和一个启动事件 `TRTREvents.register`（全部启动脚本载入后触发一次，`event.trtr` 就是 `TRTR`）。

物品和方块一律写字符串：`'minecraft:flint'` 是 id，`'#c:ingots/iron'` 是标签。温度单位 K。

| 调用 | 作用 | 对应扩展点 |
|---|---|---|
| `TRTR.substance(id, 化学式, 熔点, 沸点, 颜色, 密度)`；`TRTR.substance(id, 化学式)` | 定义物质；id 已存在则返回已有的 | `TRTRSubstances.defineIfAbsent` |
| `TRTR.reaction(id, {反应物: 系数}, {产物: 系数}, 最低温, 最高温)` | 定义反应；最高温写 0 表示无上限 | `Reaction.of` |
| `TRTR.catalysedReaction(…, 催化剂 id)` | 同上，带催化剂 | |
| `TRTR.crucibleReaction(…)`、`TRTR.addToCrucible(反应)` | 定义并接到坩埚反应表末尾 | `Crucible.setReactions` |
| `TRTR.kilnReaction(…)`、`TRTR.addToKiln(反应)` | 定义并接到陶窑反应表末尾（烧坯、焙烧矿石） | `KilnRules.registerReaction`、`BronzeSmelting.registerKilnReaction`（新增） |
| `TRTR.limeKilnReaction(…)`、`TRTR.addToLimeKiln(反应)` | 定义并接到石灰窑反应表末尾 | `LimeRules.registerKilnReaction`（新增） |
| `TRTR.heapReaction(…)`、`TRTR.addToHeap(反应)` | 定义并接到柴堆闷烧反应表末尾 | `CharcoalHeap.registerReaction`（新增） |
| `TRTR.crucibleMetal(物质 id)` | 算进坩埚金属相 | `Crucible.registerMetalPhase` |
| `TRTR.composition(物品, {物质: mol})` | 不带成分组件的物品的默认成分 | `Compositions.registerDefault` |
| `TRTR.kiln(输入, 输出物品 id, 最低窑温)` | 陶窑转变，数量不变 | `KilnRecipes.register` |
| `TRTR.rockHardness(方块, h)` | 岩石硬度 | `RockHardness.registerRock` |
| `TRTR.toolHardness(物品, h)`、`TRTR.toolSpeed(物品, 系数)` | 工具硬度、速度系数 | `RockHardness.registerTool`、`registerSpeedFactor` |
| `TRTR.disableRecipe(配方 id)`、`TRTR.enableRecipe(配方 id)` | 往禁用清单里加、从清单里拿掉（含数据包列出的） | `DisabledRecipes.registerAdjuster`（新增） |
| `TRTR.disabledRecipes()` | 当前生效的清单 | `DisabledRecipes.current` |

规则：

- **反应必须配平**，系数必须是正整数，物质必须已定义，否则抛错、不登记（`ScriptChemistryTest`）。
- 脚本定义的物质请用自己的 id（示例用 `example_` 前缀）。启动脚本先于本模组的模块运行；如果脚本抢先占了某个模块后来要用 `define` 登记的 id，模块会因重复 id 加载失败。
- 物质、反应、成分、窑规则、硬度**只在启动脚本里写**：它们登记后在本次运行内一直有效，写在服务端脚本里每次 `/reload` 会重复登记一遍。
- 配方增删两处都能写：启动脚本里的一直有效；服务端脚本里的每次 `/reload` 重新计算，适合调试。先应用启动脚本的，再应用服务端脚本的。
- 脚本反应能接到坩埚、陶窑、石灰窑、柴堆和容器里的水溶液（上表）。其余设备的反应表没有开给脚本。
- **矿石品位成分没有接**：`process.Ores` 是按品位 `switch` 的静态方法，没有登记点。矿石物品的成分可以用 `TRTR.composition` 给。

示例脚本在 `docs/examples/kubejs/`：

- `startup_scripts/trtr_example.js`：定义锌和氧化锌、一条坩埚还原反应、一个默认成分、一条窑规则、几项硬度、禁用一条配方，并演示 `TRTREvents.register`。
- `server_scripts/trtr_example.js`：禁用一条配方、恢复一条被数据包禁用的配方。

把它们复制到整合包的 `kubejs/` 下对应目录即可。用 `-Ptrtr.compatRuntime=true` 跑游戏测试时这两个脚本会被真的执行并逐项断言。

`ScriptApi`（`TRTR` 背后的类）不引用 KubeJS，所以不装 KubeJS 也能测：`CompatWorldGameTests.scriptApiReachesEveryExtensionPoint`。

## 六、新增的扩展点

| 需要 | 用 |
|---|---|
| 问"这里冷不冷、是不是冬天、风大不大" | `Climate.isFreezing / isWinter / windFactor` |
| 换掉气候实现（季节模组） | `Climate.set(Service)` |
| 玩家穿着什么、是否穿着某类防护 | `ProtectiveSlots.worn / wearing`，标签 `trtr:protective/*` |
| 在玩家地图上记一个地点 | `Sites.mark(player, pos, kind[, label])` |
| 读完数据包后再增删禁用配方 | `DisabledRecipes.registerAdjuster` |
| 水轮封冻判据、风车气候系数、链泵封冻判据、冷脆判据 | `SourceBlockEntity.setFreezeTest / setWindFactor`、`ChainPumpBlockEntity.setFreezeTest`、`ForgeEvents.setColdTest`（通常不用直接调，走 `Climate`） |

这几行已抄进 024 的扩展点表。

## 实现状态

| 内容 | 状态 |
|---|---|
| 接缝默认实现（气候、防护栏位、地图标记） | 已实现，有规则测试和游戏测试 |
| 水轮、风车、冷脆、链泵接到接缝 | 已实现，有游戏测试 |
| Serene Seasons | 已实现；`-Ptrtr.compatRuntime=true` 下游戏测试实际运行通过 |
| Curios（栏位数据、饰品算作穿着） | 已实现；同上，实际运行通过（栏位存在；防护物品本身待生活模块） |
| KubeJS（除矿石品位外的各项） | 已实现；同上，示例脚本实际执行并逐项断言。gaps-industry（docs/034）补了 `TRTR.addToAqueous`（容器水溶液反应）、`solubility`、`stamping / milling / sawing`、`quern`、`economyRoute` |
| JourneyMap、Xaero's Minimap | 已实现，只验证到对着真实构件编译通过；没有在客户端里实测 |
| 矿石品位成分的脚本接口 | 没做：品位是矿床生成时定的，矿石物品的成分用 `TRTR.composition` 就能给 |
| 陶窑、石灰窑、柴堆的脚本反应 | 集成时补上了：`kilnReaction / limeKilnReaction / heapReaction`；其余设备没做 |

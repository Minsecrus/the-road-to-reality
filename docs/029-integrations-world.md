# 可选模组接入：季节、饰品栏、地图、脚本

Serene Seasons、Curios、Xaero's Minimap / World Map、JourneyMap、KubeJS 怎么接、怎么用。JEI、EMI、Jade 见 [028](028-integrations.md)。

这些模组**全部可选**，一个都不装时行为不变。

## 一、结构

| 层 | 位置 | 约束 |
|---|---|---|
| 规则 | `process.ClimateRules`、`process.SiteKinds`、`chem.ScriptChemistry` | 纯 Java |
| 接缝 | `com.trtr.compat.api`：`Climate`、`ProtectiveSlots`、`MapMarkers`、`Sites` | 不出现第三方类型；每个接缝有默认实现和一个 `set(...)` |
| 接入 | `com.trtr.compat.<模组>` | 第三方类型只在这里；只有该模组存在时才加载 |
| 入口 | `com.trtr.compat.CompatWorldModule`（`@Module`） | 把玩法接到接缝上；`ModList.isLoaded` 为真才触碰接入类 |
| 构建 | `gradle/compat/<模组>.gradle` | 一律 `compileOnly`；不改 `build.gradle` |

别的模块只用 `com.trtr.compat.api`，不要引用 `com.trtr.compat.<模组>` 里的类。

### 依赖

坐标和版本写在 `gradle/compat/*.gradle`。升级时注意：

- Curios 较新的版本要求更新的 NeoForge，升级前先看它的要求。
- Serene Seasons 运行时还要 GlitchCore，KubeJS 还要 Rhino。
- JourneyMap 只编译 API。Xaero 没有 API 构件也没有 Maven 仓库，只能对着发布的模组 jar 编译。
- Xaero's World Map 自己不存路径点，显示的是小地图的，所以没有单独的接入。

### 带着模组跑测试

```
./gradlew.bat runGameTestServer -Ptrtr.compatRuntime=true
```

这个开关把 Serene Seasons（连同 GlitchCore）、Curios、KubeJS（连同 Rhino）加进运行类路径，并把 `docs/examples/kubejs` 复制到 `run/m0-gametest/kubejs`。`CompatWorldGameTests` 这时验证三者真的接上了，示例脚本的每一项效果都有断言。两个地图模组是客户端模组，专用测试服务器上跑不了。

## 二、气候接缝与 Serene Seasons

`Climate.isFreezing(level, pos)`、`Climate.isWinter(level, pos)`、`Climate.windFactor(level, pos)`。

默认实现只看群系冷不冷，没有季节。装了 Serene Seasons，有四季的群系在冬天也算冷，风力随季节变。水轮封冻、含磷铁冷脆、风车、链泵都问这个接缝。链泵另有判据：进水口露天才会冻，井下的水不冻。

"有四季"指：主世界类维度（`natural`）、群系不在 `#sereneseasons:blacklisted_biomes` 里、不是 Serene Seasons 的热带群系。热带群系和其他维度完全按默认规则走。终年寒冷的群系一年四季都封冻。

规则表在 `ClimateRules`。

## 三、防护栏位与 Curios

`ProtectiveSlots.worn(player)` 给出玩家穿着的全部物品；`ProtectiveSlots.wearing(player, 标签)` 判断是否穿着某类防护。默认只有四个盔甲栏；装了 Curios 后加上全部饰品栏。背包有自己的背部栏，不进饰品栏（[理由](053-inventory.md#按-e-就能用)），两种情形下都由 `worn` 给出一次。

这里只用物品标签认定，不依赖任何物品类：

| 标签 | 含义 | Curios 栏位 |
|---|---|---|
| `trtr:protective/goggles` | 护目镜 | `head` |
| `trtr:protective/mask` | 面罩、口罩 | `face`（本模组定义） |
| `trtr:protective/gloves` | 手套 | `hands` |
| `trtr:protective/apron` | 围裙 | `body` |

在自己的生成脚本里 `tag('item', 'protective/gloves', [...])` 往里加物品，物品就能放进对应的 Curios 栏位，也被 `ProtectiveSlots.wearing` 认出来。做成盔甲的防护物品（占盔甲栏）同样有效。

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

JourneyMap 走公开 API。Xaero 没有公开 API，用内部类把路径点加进当前路径点组并存盘；版本不合时接住异常、记一条警告、之后不再尝试。

## 五、KubeJS

插件类 `com.trtr.compat.kubejs.TrtrKubeJSPlugin` 登记在 `src/main/resources/kubejs.plugins.txt`。脚本侧有一个全局对象 `TRTR`（启动脚本和服务端脚本里都有）和一个启动事件 `TRTREvents.register`（全部启动脚本载入后触发一次，`event.trtr` 就是 `TRTR`）。

物品和方块一律写字符串：`'minecraft:flint'` 是 id，`'#c:ingots/iron'` 是标签。温度单位 K。

| 调用 | 作用 | 对应扩展点 |
|---|---|---|
| `TRTR.substance(id, 化学式, 熔点, 沸点, 颜色, 密度)`；`TRTR.substance(id, 化学式)` | 定义物质；id 已存在则返回已有的 | `TRTRSubstances.defineIfAbsent` |
| `TRTR.reaction(id, {反应物: 系数}, {产物: 系数}, 最低温, 最高温)` | 定义反应；最高温写 0 表示无上限 | `Reaction.of` |
| `TRTR.catalysedReaction(…, 催化剂 id)` | 同上，带催化剂 | |
| `TRTR.crucibleReaction(…)`、`TRTR.addToCrucible(反应)` | 定义并接到坩埚反应表末尾 | `Crucible.setReactions` |
| `TRTR.kilnReaction(…)`、`TRTR.addToKiln(反应)` | 定义并接到陶窑反应表末尾（烧坯、焙烧矿石） | `KilnRules.registerReaction`、`BronzeSmelting.registerKilnReaction` |
| `TRTR.limeKilnReaction(…)`、`TRTR.addToLimeKiln(反应)` | 定义并接到石灰窑反应表末尾 | `LimeRules.registerKilnReaction` |
| `TRTR.heapReaction(…)`、`TRTR.addToHeap(反应)` | 定义并接到柴堆闷烧反应表末尾 | `CharcoalHeap.registerReaction` |
| `TRTR.crucibleMetal(物质 id)` | 算进坩埚金属相 | `Crucible.registerMetalPhase` |
| `TRTR.composition(物品, {物质: mol})` | 不带成分组件的物品的默认成分 | `Compositions.registerDefault` |
| `TRTR.kiln(输入, 输出物品 id, 最低窑温)` | 陶窑转变，数量不变 | `KilnRecipes.register` |
| `TRTR.rockHardness(方块, h)` | 岩石硬度 | `RockHardness.registerRock` |
| `TRTR.toolHardness(物品, h)`、`TRTR.toolSpeed(物品, 系数)` | 工具硬度、速度系数 | `RockHardness.registerTool`、`registerSpeedFactor` |
| `TRTR.disableRecipe(配方 id)`、`TRTR.enableRecipe(配方 id)` | 往禁用清单里加、从清单里拿掉（含数据包列出的） | `DisabledRecipes.registerAdjuster` |
| `TRTR.disabledRecipes()` | 当前生效的清单 | `DisabledRecipes.current` |
| `TRTR.addToAqueous(反应)` | 接到容器里水溶液反应表末尾 | `FluidReactions.append` |
| `TRTR.solubility(物质 id, 冷, 热[, 潮解])` | 溶解度，g/100 g 水 | `Solubility.register` |
| `TRTR.stamping / milling / sawing(输入, 输出, 件数)`、`TRTR.quern(…)` | 捣矿机、磨盘、锯、石磨盘的配方 | `PowerRecipes.register…`、`Quern.register` |
| `TRTR.economyRoute(产物, 件数, {原料: 件数}, 工时, 起始等级)` | 给物品定价用的工艺路线 | `Economy.registerRoute` |

规则：

- **反应必须配平**，系数必须是正整数，物质必须已定义，否则抛错、不登记：脚本写错不能让物质凭空出现。
- 脚本定义的物质请用自己的 id（示例用 `example_` 前缀）。启动脚本先于本模组的模块运行；如果脚本抢先占了某个模块后来要用 `define` 登记的 id，模块会因重复 id 加载失败。
- 物质、反应、成分、窑规则、硬度**只在启动脚本里写**：它们登记后在本次运行内一直有效，写在服务端脚本里每次 `/reload` 会重复登记一遍。
- 配方增删两处都能写：启动脚本里的一直有效；服务端脚本里的每次 `/reload` 重新计算，适合调试。先应用启动脚本的，再应用服务端脚本的。
- 脚本反应能接到上表里的几处。其余设备的反应表没有开给脚本。
- 矿石品位的成分没有接：品位是矿床生成时定的。矿石物品的成分可以用 `TRTR.composition` 给。

示例脚本在 `docs/examples/kubejs/`：

- `startup_scripts/trtr_example.js`：定义锌和氧化锌、一条坩埚还原反应、一个默认成分、一条窑规则、几项硬度、禁用一条配方，并演示 `TRTREvents.register`。
- `server_scripts/trtr_example.js`：禁用一条配方、恢复一条被数据包禁用的配方。

把它们复制到整合包的 `kubejs/` 下对应目录即可。`ScriptApi`（`TRTR` 背后的类）不引用 KubeJS，所以不装 KubeJS 也能测。

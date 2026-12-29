# 客户端验证

030 的验证缺口里有一条“客户端没有启动过”。本文件记录补这条缺口的三件工具、它们查出了什么、改了什么、还剩什么。

## 一、静态资源检查 `scripts/check_resources.py`

不启动客户端。先跑一次游戏测试（`./gradlew.bat runGameTestServer`），其中的 `ResourceDumpGameTests` 把登记表写到
`run/m0-gametest/trtr-registry-dump.json`：每个方块的全部状态属性、每个物品、译名键、模块归属，以及服务端实际载入的
配方、进度、战利品表和标签。脚本拿这份登记表对照 `src/main/resources`：

| 类别 | 查什么 |
|---|---|
| `blockstate` | 每个方块有方块状态文件；变体键里的属性名和取值真实存在；方块的每个状态都有变体；引用的模型存在 |
| `model` | 父模型链能走到底（原版父模型到 `build/moddev/artifacts` 的资源包里查）；没有环 |
| `texture_ref` | 模型面上用的 `#变量` 沿父链有定义 |
| `texture_missing` | 贴图引用指向的 PNG 存在；**不存在且没有列进 `scripts/texture_requests/*.md` 的才算错** |
| `texture_pending` | 不存在、但已在贴图需求单里登记的贴图：只计数，不算错（任务书规则 7，模块不画贴图） |
| `item_model` | 每个物品有物品模型；`overrides` 指向的模型存在 |
| `texture_size` | PNG 为 16×16，或带 `.mcmeta` 的动画条；`textures/entity`、`textures/gui` 不限 |
| `lang` | 方块、物品、实体的译名键，Java 里出现的 `xxx.trtr.yyy` 字面量与 `Component.translatable("…")` 的键，数据文件里的 `"translate"`，在 `zh_cn.json` 和 `en_us.json` 里都有；两份文件的键集合相同。以 `.` 或 `_` 结尾的字面量是运行时拼接的前缀，只查该前缀下有键 |
| `loot`、`loot_missing` | 战利品表引用的物品、标签存在，且被服务端载入；每个需要战利品表的方块都有一张 |
| `recipe` | 配方引用的物品、标签、配方类型存在，且被服务端载入 |
| `advancement` | 进度的父节点、图标、条件里的物品、奖励的配方存在，且被服务端载入 |
| `tag` | 标签文件的必需条目存在（一个不存在的必需条目会让整个标签失效） |
| `data` | 矿床、经济、世界生成等自有数据里的 `trtr:` 引用指向真实的 id、标签或数据文件 |

有问题时退出码为 1。确认不是缺陷的条目写进 `scripts/check_resources_exceptions.json`（类别 → 条目 → 原因），
报告里单列，不影响退出码。`--notes` 列出全部提示项，`--pending` 列出全部待画贴图，`--json 文件` 另存结果。
没有登记表时脚本退回按方块状态、物品模型、译文文件推断 id，此时查不出“完全没有文件”的方块。

### 首次运行的结果（274 方块、573 物品、2 实体）

- 方块状态、模型、父链、贴图变量、物品模型、贴图尺寸、战利品、配方、进度、标签、自有数据：全部通过。
- 译文：通过；一条登记为例外——`describe.trtr.join` 是 `Describing.JOIN` 的内部标记，不是译文键。
- 待画贴图 205 张，全部在贴图需求单里。游戏里这些面显示紫黑格。
- 提示项：`trtr:block/loose_stone` 没有 `particle` 贴图（破坏粒子显示紫黑格）；`textures/item/wood_stick.png` 没有模型引用；
  需求单里的 `block/liquid_still`、`block/stone` 没有模型使用；`message.trtr.gas_holder`、`tooltip.trtr.metal_amount`
  的中文值只有单位符号（`mol`、`atm`），属正常。

这一步没有需要修的数据。

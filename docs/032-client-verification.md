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

## 二、隐藏桌面启动器 `scripts/run_client_hidden.ps1`

客户端会用 `ClipCursor` 锁住鼠标指针并抢键盘焦点，而这台机器有人在用。所以客户端不允许在用户看得见的桌面上开窗口，
任何时候都不直接运行 `gradlew runClient`。

启动器的做法：

1. `CreateDesktop`（user32）在同一个窗口站里另建一个桌面，名字是 `trtr_hidden_<pid>_<tick>`。这个桌面从不被切换到前台，
   上面的窗口不显示、收不到输入、也抢不走交互桌面的焦点。
2. `CreateProcess` 启动命令，`STARTUPINFO.lpDesktop` 指向这个桌面；进程先挂起，放进带 `KILL_ON_JOB_CLOSE` 的作业对象后才恢复。
   子进程继承桌面，也都在作业里；启动器无论怎么结束（包括被杀），整棵进程树一起死。
3. 看门狗每 250 毫秒检查一次：
   - `GetClipCursor` 取到的指针限制矩形与启动前记录的不同、并且小于整个虚拟屏幕——有人锁了指针；
   - 交互桌面上出现属于作业内进程的可见窗口，或出现启动前没有的 java/javaw 窗口——客户端跑出来了；
   - 超时。
   违规时立即 `TerminateJobObject`，并调用 `ClipCursor(NULL)` 放开指针；超时只杀进程树。
4. 结束后确认作业里没有剩余进程，再 `CloseDesktop`。

退出码：命令自己的退出码；250 超时；251 看门狗违规；252 启动器自身失败。结果以 JSON 输出，含启动前后的限制矩形、
检查次数、作业内最多进程数、剩余进程数。

### 自检

`pwsh scripts/run_client_hidden.ps1 -SelfTest` 在隐藏桌面上启动一个无害的带窗口程序，5 秒后列出两边桌面的窗口再杀掉它，
全部满足才算通过：隐藏桌面上有它的窗口；交互桌面上没有它的窗口；`Get-Process | Where MainWindowTitle` 没有新增它的条目；
没有违规；没有残留进程；指针限制矩形前后相同。

默认程序是 `charmap.exe` 而不是 `notepad.exe`：Windows 11 的 `notepad.exe` 是个转交给应用商店版记事本的存根，后者由激活
代理启动，不是子进程，测不出 `CreateProcess` 的桌面归属，还可能在用户桌面上真的弹出一个窗口。

本机的自检结果（第一次真实启动之前执行）：通过。隐藏桌面上列出了 `[#32770] "字符映射表"` 等 13 个窗口，交互桌面 0 个，
启动器所在桌面与结束时的输入桌面都是 `Default`，限制矩形前后都是 `0,0 1536x960`，残留进程 0。

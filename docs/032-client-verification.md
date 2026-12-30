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
- 提示项：`trtr:block/loose_stone` 没有 `particle` 贴图（破坏粒子显示紫黑格）——**已修**，模型里补了 `particle`；
  `textures/item/wood_stick.png` 没有模型引用；需求单里的 `block/liquid_still`、`block/stone` 没有模型使用；
  `message.trtr.gas_holder`、`tooltip.trtr.metal_amount` 的中文值只有单位符号（`mol`、`atm`），属正常。

除 `loose_stone` 的粒子贴图外，这一步没有需要修的数据。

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

## 三、客户端自检（自动摆场、截图）

### 组成

| 文件 | 作用 |
|---|---|
| `src/gameTest/java/com/trtr/clientcheck/ClientCheck.java` | 自检脚本本身：只在 `-Dtrtr.clientCheck=true` 时启用，订阅客户端刻和帧事件，按步骤推进 |
| `…/clientcheck/CheckScreens.java` | 三个界面：占位界面（把标注投影到截图上）、物品表、提示框表 |
| `…/clientcheck/DesktopGuard.java` | 启动时用 user32 查进程所在的桌面；不是启动器建的那个隐藏桌面就立刻 `halt` |
| `…/check/RegistryDump.java` | 登记表与模块归属，静态检查和客户端自检共用 |
| `build.gradle` 的 `clientCheck` 运行配置 | 客户端类型，游戏目录 `run/client-check`；`writeClientCheckOptions` 写 `options.txt` 和 `config/fml.toml` |
| `scripts/run_client_check.ps1` | 一条命令：Gradle 生成启动文件 → 启动器自检 → 隐藏桌面上直接用 java 启动 → 查残留进程 → 出报告 |
| `scripts/client_check_report.py` | 把 `logs/latest.log` 和客户端写的清单整理成 `run/client-check/report.md` |

这些类都在 `gameTest` 源集里，`jar` 任务只打 `main`，发布的 jar 里没有它们（`unzip -l build/libs/trtr-0.1.0.jar` 里搜不到
`clientcheck`、`check/RegistryDump`）。

运行：

```
pwsh scripts/run_client_check.ps1            # 约 80 秒，默认超时 600 秒
```

`./gradlew.bat runClientCheck` 被 `build.gradle` 直接拦下（抛异常）：从 Gradle 或 IDE 启动会把窗口开在用户桌面上。
任务书通用规则 6（不启动客户端）对其他执行者照旧有效；这套脚本是唯一允许的方式。

### 不让鼠标被抓的四层

1. 进程在隐藏桌面上（第二节），`DesktopGuard` 在模组构造时核对桌面名，对不上就结束进程。
2. 每帧、每刻调用 `Minecraft.setWindowActive(false)`：`MouseHandler.grabMouse` 第一句就是“窗口不在前台则返回”。
3. 在世界里始终开着一个空界面（`HoldScreen`）：有界面时游戏不抓鼠标。
4. 每帧检查 GLFW 的光标模式，不是 `NORMAL` 就改回去并记一条错误（五次运行里这个计数始终是 0）。

外面还有启动器的看门狗和超时。`options.txt` 里关了失焦暂停、声音、旁白、领域通知，窗口固定 1280×720（FML 的早期窗口
从 `config/fml.toml` 取大小，`options.txt` 的 `overrideWidth` 在这里不起作用）。

### 流程（进游戏后没有任何输入）

1. 等标题界面出现，删掉上次的存档，用 `WorldOpenFlows.createFreshLevel` 新建创造模式、和平难度的超平坦世界
   （不生成结构，昼夜、天气、刷怪关闭）。没有用快速进入（`--quickPlaySingleplayer`）：它要求存档已经存在。
2. 在原点铺一块浅灰混凝土地面，玩家改为旁观模式，`/tick freeze` 的等价调用冻结世界刻——否则没有燃料的炉子会在下一刻
   把 `lit` 改回去，没有支撑的方块会掉。
3. **方块**：按模块分组；每个方块取所有“烘焙模型不同”的状态（同一模型的含水/不含水只取不含水），每页 6×3 个，
   用不触发邻居更新的标志放置，等区块重建完、再画 4 帧后用原版 `Screenshot.grab` 存盘。每个方块下面标 id 和
   有差别的属性。没有一张贴图画好的方块只摆一个状态。
4. **居民**：解冻，生成三个不同衣色的居民（无 AI），正面、背面各一张。
5. **物品**：每个模块一张或几张表，物品放大两倍，下面是 id。
6. **提示框**：每个模块取提示最长的两件物品，四件一页。
7. **界面**：打制界面（初始、敲掉三格之后）；笔记本（空的、记了八条反应一炉一处矿点一条读数之后的五章）；
   创造模式物品栏里模组自己的那页；把模组的进度全部授予后，进度界面的八个标签页。
8. 写 `client-check-manifest.json`，`Minecraft.stop()` 正常退出。

客户端在摆场时顺便做了几项截图看不全的检查，结果进清单和报告：
方块状态、物品是否落到“缺失模型”上；烘焙出的四边形是否用了缺失贴图；物品名和**全部 573 个物品的提示框**里
有没有没翻译的键或没填的格式符；会遮挡邻面的方块（`isSolidRender`）其模型是否把立方体六个面都铺满
（漏了 `noOcclusion` 的方块会让旁边的方块面被剔除，看穿地面）；放下去的状态有没有被方块自己改掉。

### 实际运行的结果

在隐藏桌面上完整跑了五次（每次约 75 秒），每次都是：退出码 0，看门狗约 290 次检查无违规，指针限制矩形前后都是
`0,0 1536x960`（等于整个虚拟屏幕），无残留进程，客户端内光标模式重置 0 次。最后一次：

- 274 个方块、568 种外观、573 个物品，共 **91 张截图**（43 张方块、21 张物品表、8 张提示框、17 张界面、
  2 张居民）。全部看过（没画贴图的几页和几张小的物品表是拼成一张图看的）。
- 日志：模型错误 0，方块状态错误 0，异常 0。贴图类警告 401 条，全部是 `Missing textures in model`，对应那 205 张
  待画贴图。着色器警告 1 条（`rendertype_entity_translucent_emissive … Sampler2`）是原版自带的。其余是原版的
  命令歧义、音效缺失提示。
- 客户端自查：没有方块或物品落到缺失模型上；没有未翻译的物品名或提示；573 个物品的提示框没有抛异常；
  没有会遮挡邻面却没铺满的方块；没有放置出错。

### 渲染出来确认没问题的

- 有贴图的 200 个方块：模型形状、朝向旋转（四个或六个朝向都对着该对的方向）、`lit` / `open` / `occupied` /
  `flash` / `cured` / `ready` / `alive` 等状态的贴图切换、矿石三个品位、作物各生长阶段、碎石堆 1～8 层、
  木轨十种形状、三个轴向的传动件。
- 444 个有贴图的物品图标；铜、铁工具和各种范的图标；方块物品在物品栏里的立体图标。
- 中文字体下的打制界面、笔记本五章（含化学式和方程式）、提示框（成分、粒度、电阻、冷锻次数等动态行）、
  创造栏页名“现实之路”、八页进度树的标题、图标和背景。
- 居民：玩家模型、灰度皮肤按衣色整体染色，正面背面都正常；五种旗和货摊。

### 修掉的

| 问题 | 怎么发现的 | 修法 |
|---|---|---|
| `loose_stone` 的物品图标只有两三个像素（创造栏第一页、物品表、进度树第一页的页签图标都几乎看不见） | 截图 | 物品模型加 `display.gui`（放大并上移）；方块模型不变 |
| `loose_stone` 破坏粒子是紫黑格 | 静态检查的提示项 | 方块模型的 `textures` 里补 `particle` |

`loose_stone` 的两个模型是手写的，不属于任何生成脚本，所以直接改了文件。

自检工具自己的毛病（不是模组的缺陷，记在这里免得以后误判）：物品表里把物品非等比放大会压扁法线，方块物品发暗；
并排画的宽提示框会互相盖住；进度界面换页不通知服务端会被回包改回去；居民截图和 `settler` 模块的方块页重名。都已改掉。

### 没修、留给作者决定的

属于观感或设计取舍，不是明确的缺陷：

- **205 张贴图没画**：`electric`（26 个方块全部）、`ironworks`（33 个方块全部）、`synthesis`（15 个方块全部）
  以及这三个模块的大部分物品，共 74 个方块、129 个物品显示紫黑格。清单见 `python scripts/check_resources.py --pending`
  和报告里的 `block_with_missing_texture`、`item_with_missing_texture`。这些方块的模型形状已经渲染确认。
- `brick_oven`：没有朝向属性，用 `cube_all`，炉口贴图出现在六个面上，包括顶面。
- 四种转石的方块物品（`cassiterite_float`、`galena_float`、`hematite_float`、`magnetite_float`）共用同一张灰色
  `ore_chunk` 图标，在物品栏里分不出来；方块本身颜色各不相同。
- 小模型的方块物品图标偏小但看得清：`oil_lamp`、`tallow_candle`、`float_switch`、`hydrometer_switch`、
  `pressure_switch`、`glazed_jar`、`spent_torch`。
- 各种管道（`ceramic_pipe`、`lead_pipe`、`cast_iron_pipe`、`gas_pipe`）只有一个六向都伸出的固定模型，不随连接变化。
- `hand_loom`、`oil_press` 等非整块模型在地面上投下一圈整块方块那样的环境光遮蔽阴影。
- 居民的皮肤连脸一起被衣色染色。
- 化学式里的数字没有下标（`CaCO3`）。

### 这套自检没有覆盖的

- 语言只跑了 `zh_cn`；`en_us` 由静态检查保证键齐全，没有实际渲染。
- 真实地形的世界生成（030 的另一条验证缺口）。
- 需要操作的东西：按键绑定、方块的右键交互与其提示消息、粒子、声音、手持与第三人称的物品姿态、投掷的矛。
- 装了 JEI、EMI、Jade 时它们各自的界面。
- 多人。

### 截图

见文末“第三轮”的截图表（第一轮挑的 20 张已被模型升级和第二轮的截图替换）。

## 四、第二轮（docs/033 之后）

模型升级和第二轮集成之后重跑，仍然只用 `pwsh scripts/run_client_check.ps1`。

### 自检本身的改动

- **新增 `open_model_lit_as_full_cube`**：模型没有把立方体六面铺满，而方块状态 `canOcclude()`、`getShadeBrightness` 小于 1
  （按整块算环境光遮蔽）或 `getLightBlock` 大于 1。原有的 `occluding_block_with_open_faces` 只查 `isSolidRender`，查不出下面这种情形。
- **按样子分状态**：原来按烘焙模型对象区分“不同外观”，多部件模型每个状态一个对象，空容器的四种液体类别会各占一格。
  现在按烘焙出的四边形（顶点、贴图）和染色后的颜色比较，画出来一样的状态只摆一个。

### 结果

- 284 个方块、1563 种外观、591 个物品，144 张截图；退出码 0，看门狗约 490 次检查无违规，指针限制矩形前后相同，无残留进程。
- 第一次带新检查运行：`open_model_lit_as_full_cube` 报出 44 个方块，全部是“碰撞箱整块 → 按整块算环境光遮蔽”
  （各种槽罐、滤布架、储气柜、泵、电解槽、电机、合成设备、齿轮箱、木桶、熔炉门、砖烤炉、柴垛、碎石堆……）。
  这就是“没修”清单里“非整块模型在地面上投下一圈整块方块那样的环境光遮蔽阴影”的原因。
  改法：这些方块的类覆写 `getShadeBrightness` 返回 1（`com.trtr.block.OpenModel`）。重跑：0 个。
  截图对比：`fluid_5.png` 里滤布架脚下不再有方形暗影。
- 模型错误 0，方块状态错误 0，异常 0；缺贴图只剩 `item/coal_tar_pitch` 一张（已在贴图需求单里）。
- 提示项 `state_changed_on_placement`：`manure_pen` 的 `fill=1/2` 放下后变回 0——粪槽的量是按时间算的，放下那一刻就是空的，属正常。

### 看过的东西

- 敞口容器的液面：清水蓝、卤水青灰、酸黄绿、碱褐，两档高度；空容器没有液面（`fluid_3.png`、`fluid_5.png`）。
- 鞣池的四种液和泡着的皮（`life_9.png`）；陶釜的水、料、蒸屉；粪槽、池、坑、床、锅的三档。
- 导线和母线只朝连着的面伸臂（`electric_8.png`）；管道按连接拼（`fluid_7.png`）。
- 转动件 `running=true` 的糊模型与静止模型并排（`power_1.png`、`power_3.png`）。
- 物品表里碎矿、精矿、炉渣、粗铜等按“平常的颜色”显示（创造栏里的样品没有成分）；有成分的在游戏里按成分染色（`core_items_1.png`）。

### “没修”清单的现状

- 贴图：205 张待画的已由模型升级画完；`coal_tar_pitch` 在第三轮画完。
- `brick_oven`：已有朝向和分面的模型（模型升级）。
- 四种转石的物品图标：已各不相同（模型升级）。
- 管道：已按连接拼模型；旧存档里的管道在区块载入时补算连接（第二轮）。
- 非整块模型的整块暗影：已修（第二轮，见上）。
- 仍未动：小模型的方块物品图标偏小；居民的脸随衣色染色；化学式数字没有下标。

### 截图

见文末“第三轮”的截图表。

## 五、第三轮：运转模型、可染色的物品、移民模块的贴图与交易界面

### 自检和静态检查的改动

- 交易界面的第一张截图把鼠标位置设在第一件货上，提示框也拍得到。只改游戏内部记的坐标，不动系统指针。
- `check_resources.py` 现在也查 NeoForge 复合模型每一层的贴图；以前这些面不查。把一张残影贴图移走试过，会报 `texture_missing`。

### 结果

- 295 个方块、1647 种外观、605 个物品，151 张截图；退出码 0，看门狗约 420 次检查无违规，指针限制矩形前后相同，无残留进程。
- 模型错误 0，方块状态错误 0，贴图错误 0，异常 0；没有缺贴图的方块或物品。

### 看过的东西

- 16 种机器的静止与运转（docs/033“往复动作的运转模型”），把截图里的成对方块裁出来放大比较。残影在真实客户端里是半透明的，没有遮挡错乱。
  畜力绞盘、锻锤、风箱、刨床、纽科门机、曲柄一眼可辨。
  复式机、轧机、镗床的运动部分藏在机架里，正面看差别小：复式机看盖上的尾杆，轧机看辊面和辊端，镗床看缸口。
- 十种按成分染色的物品和 `coal_tar_pitch`（`core_items_1.png`、`ironworks_items_1.png`、`bloomery_items_1.png` 等）。
  创造栏里的样品没有成分，看到的是平常的颜色；别的颜色只在离线色卡上看过。
- 移民模块的 17 张新贴图（`settler_2.png`、`settler_items_1.png` 等）。
- 交易界面：货架十二格各有价签，买不起的价钱是红字；提示框写单价和能不能买；放进铜锭后显示值多少，“卖出”按钮才亮。
  只截了中文界面；集市那一面（公共仓库）和“还没开张”的提示没有截图。

### 截图

全部 151 张在 `run/client-check/screenshots/`（不入库，重跑即得），内容清单在 `run/client-check/report.md`。
放进 `docs/screenshots/` 的一组，连同这次运行的报告 `client-check-report.md`：

| 文件 | 内容 |
|---|---|
| `core_1.png`、`core_items_1.png` | 风箱、炭堆、坩埚炉；核心物品（碎矿、精矿、炉渣、粗铜已接染色） |
| `bloomery_1.png`、`forge_1.png`、`lime_1.png` | 块炼炉的门、出渣口、风口；锻炉与砧；退火炉、玻璃炉、石灰窑 |
| `leadsilver_1.png`、`leadsilver_2.png` | 灰吹炉有无灰皿、点火、闪光；铅锅的冷料与熔铅；风化床三档 |
| `life_1.png`、`life_9.png` | 作物、皮褥、煮坑；芝麻、甜菜、纺车四个朝向、鞣池的液与皮 |
| `life_items_2.png`、`lime_items_1.png` | 034 补缺的物品与方块图标：新作物、织物、食物、犁镰、防护、鱼梁、水渠、冰窖、盐块；石灰与玻璃、刷白的墙 |
| `environment_1.png` | 中和池、尾矿池三档 |
| `fluid_3.png`、`fluid_5.png`、`fluid_7.png` | 结晶池、陶罐、蒸发锅的液位与颜色；滤布架有无滤布（脚下没有方形暗影）；气管按连接拼 |
| `power_1.png`、`power_2.png`、`power_3.png` | 畜力绞盘、凸轮轴、链泵、离合器、飞轮、齿轮箱、手摇曲柄的静止与运转 |
| `power_5.png`、`power_7.png`、`dressing_2.png` | 水力风箱；捣矿机、锻锤；颚式破碎机的静止与运转 |
| `dressing_1.png`、`mineworks_1.png`、`rockbreak_1.png` | 球磨机、圆池、碾磨机；风门、鸟笼、风扇；炮眼、拱、碎石堆 |
| `ironworks_1.png`、`ironworks_11.png`、`ironworks_12.png` | 纽科门机；鼓风机、刨床；轧机的静止与运转 |
| `ironworks_6.png`、`ironworks_10.png` | 复式机、带式输送机的静止与运转；锅炉水位表、出铁口点燃 |
| `ironworks_items_1.png`、`bloomery_items_1.png` | 煤沥青、调速器、给水泵、洗煤、矸石；焙烧铁矿、生铁 |
| `latechem_1.png`、`fluid_4.png` | 液态空气分馏机的静止与结霜、迪肯炉的装料与冷热；给料机的推杆 |
| `electric_2.png`、`electric_3.png`、`electric_6.png`、`electric_8.png`、`electric_items_1.png` | 弧光灯、母线；接触器的分合与电流继电器；熔断器与电解槽；导线按连接；电气物品 |
| `synthesis_2.png`、`synthesis_items_1.png` | 压缩机的静止与运转、煤气发生炉；合成物品（铂网已接活性染色） |
| `geology_1.png`、`settler_entity_1.png` | 矿石品位；居民 |
| `settler_2.png`、`settler_items_1.png` | 医馆牌、系船柱、夯土路、矿旗、采石旗、路线旗；移民模块的物品 |
| `screen_trade_1.png`、`screen_trade_2.png` | 交易界面：货架、价签和提示框；卖出格里放着铜锭 |
| `screen_knapping_2.png`、`screen_notebook_3.png`、`screen_advancements_3.png` | 打制界面、笔记本、进度树 |

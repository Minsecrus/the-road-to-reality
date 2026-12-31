# 检查资源和画面

两件工具：不启动客户端的静态检查，和在隐藏桌面上启动客户端拍照。

## 一、静态检查

```
./gradlew.bat runGameTestServer        # 写出登记表 run/m0-gametest/trtr-registry-dump.json
python scripts/check_resources.py
```

拿登记表对照 `src/main/resources`：方块状态、模型、贴图、译文、战利品、配方、进度、标签和自有数据里的引用是否都指向真实的东西。查哪些类别写在脚本开头。

- 有问题时退出码为 1。确认不是缺陷的写进 `scripts/check_resources_exceptions.json`（类别 → 条目 → 原因），不影响退出码。
- 贴图还没画、但已列进 `scripts/texture_requests/*.md` 的只计数，不算错。
- `--notes` 列出全部提示项，`--pending` 列出待画贴图，`--json 文件` 另存结果。
- 没有登记表时脚本按资源文件推断 id，此时查不出“完全没有文件”的方块。

单看某个模块的模型：`python scripts/render_models.py <模块名>` 离线画出每个方块的静止状态和各个外观属性的取值；`--check` 查引用，`--overlaps` 查会闪烁的重叠面。

反应的名字由 `python scripts/check_reactions.py` 查：每条反应在两种语言里都要有名字，否则笔记本只显示 id。配平由单元测试查。

## 二、在隐藏桌面上启动客户端

客户端会锁住鼠标并抢键盘焦点。开发用的机器有人在用，所以**任何时候都不直接运行 `gradlew runClient`**，只用：

```
pwsh scripts/run_client_check.ps1                # 摆出全部方块、物品、提示框、界面，逐页截图
pwsh scripts/run_client_check.ps1 -Showcase      # 布好展览世界，沿街拍一遍（035）
pwsh scripts/run_client_check.ps1 -Viewer jei    # 或 emi：拍配方查看器的每个类别
```

另有 `-TimeoutSeconds` 和 `-SkipBuild`。结果在 `run/client-check/`：`report.md`、`screenshots/`、日志。都不入库。

### 怎么保证不打扰人

1. `scripts/run_client_hidden.ps1` 用 `CreateDesktop` 另建一个桌面，客户端开在上面：不显示，收不到输入，也抢不走焦点。整棵进程树放在一个作业对象里，启动器无论怎么结束都一起死。
2. 看门狗不断检查：指针被限制、交互桌面上出现客户端的窗口、超时，都立刻杀掉进程树并放开指针。退出码 250 超时，251 违规，252 启动器自身失败。
3. 每次先跑自检（`-SelfTest`）：拿一个无害的带窗口程序验证隐藏桌面真的有效，不通过就不启动客户端。
4. 客户端里 `DesktopGuard` 核对自己所在的桌面，对不上就结束进程；始终开着一个空界面，窗口始终标成不在前台，游戏就不会抓鼠标。
5. `./gradlew.bat runClientCheck` 被 `build.gradle` 拦下，因为从 Gradle 启动会把窗口开在用户桌面上。

### 自检做什么

代码在 `src/gameTest/java/com/trtr/clientcheck/`，不进发布的 jar。它新建一个冻结的超平坦世界，按模块把每个方块画法不同的状态摆出来，再依次拍居民、物品、提示框和各个界面。截图看不全的几项直接查：

- 落到“缺失模型”“缺失贴图”上的方块和物品；没有翻译的名字和提示。
- 会遮挡邻面、模型却没把六个面铺满的方块：旁边的面会被剔除，看穿地面。漏了 `noOcclusion`。
- `open_model_lit_as_full_cube`：碰撞箱是整块、模型却敞着的方块，周围会有一圈整块方块的暗影。用 `block.OpenModel`（[024](024-module-guide.md)）。
- 放下去就被自己改掉的状态。

加了新界面，在 `ClientCheck` 里加一步去打开并拍下它。

### 查不到的

按键、右键交互和提示消息、粒子、声音、手持姿态、多人。语言只跑中文，英文靠静态检查保证键齐全。

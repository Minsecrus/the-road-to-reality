# 展览世界

一张长期保留的地图：一条街，按时代一厅一厅排下去，每个方块（连同它每种不同的样子）和物品都摆出来并标上名字，每种机制有一套搭好、装好料的装置。用来进游戏一眼看全，也用来长时间挂着看东西会不会自己坏掉。

代码在 `com.trtr.showcase`。译文和外观清单由 `scripts/generate_x_showcase_data.py` 生成，装置的名字和说明在 `scripts/showcase_rigs.py`。

## 怎么生成、怎么打开

```
./gradlew.bat buildShowcaseWorld                         # 没有存档就新建，有就原地更新
./gradlew.bat buildShowcaseWorld -PshowcaseRebuild=true  # 每个展厅的地块原地重建（装置改了以后用）
./gradlew.bat buildShowcaseWorld -PshowcaseSoakMinutes=N # 之后保持全部地块加载，快进 N 游戏分钟，报告变化
./gradlew.bat buildShowcaseWorld -PshowcaseFresh=true    # 另起一张新图；旧图改名备份，不删除
./gradlew.bat buildShowcaseWorld -PshowcaseClock=running # 让昼夜和天气走起来（fixed 改回正午晴天）
./gradlew.bat proveShowcaseHazards                       # 另建一张扔掉的图，把每个危险展品触发一遍
```

- 无窗口的专用服务端在 `run/showcase/world` 里干活，结束后把存档复制到 `run/saves/trtr-showcase`，`./gradlew runClient` 的单人菜单里就能看到。
- **不删存档。** 两处存档里 `level.dat` 较新的那份算当前的，在它上面更新再复制回去。`run/saves` 下别的文件夹不碰。存档正被游戏打开时任务直接报错。
- 更新时拿当前登记表对比，某厅的 id 清单变了才重建那一厅。
- 重建只清地块内部。**地块以内自己加的东西会在那个厅重建时被清掉。**

命令（权限 2）：

| 命令 | 作用 |
|---|---|
| `/trtr showcase build` | 在脚下布展；已有展览时在原点整体重建 |
| `/trtr showcase update` | 只重建登记内容变了的展厅 |
| `/trtr showcase reset <厅>` | 重建一个厅，重新装料 |
| `/trtr showcase goto <厅>` | 传送到厅门口 |
| `/trtr showcase list` | 各厅的方块、物品、装置数 |
| `/trtr showcase claim` | 把自己加进展览聚落的授权名单，不然指派不了工人 |
| `/trtr showcase clock running` / `fixed` | 昼夜和天气开或关 |

时间默认停在正午晴天，方便看。吃饭、工钱、行商、腐坏、休耕和下雨的后果只有时钟走着才发生。原版的时间是整个世界一份，做不到只让一块区域走，所以只有一个总开关。

## 布局

街头有总目录牌和一本书，书里点一行就传送。整条街分五段：石与火、窑与铁、动力与矿山、工业、土地与人，每段的地面和门楼用料不同（`Hall.Era`）。厅的地面铺到最后一排装置为止，后面是留着的草地。每个厅从街边往里依次是：

1. **方块**：每个方块摆一个真的，右边缩小的样品是它其余每种不同的样子，下面写着和默认状态不同的属性。
2. **物品**：矮墙上的展示框。
3. **装置**：走玩家右键的同一段代码搭好、装好料，前面有说明牌和补给箱。危险的围在栅栏里，牌子红底；会爆炸的四周是黑曜石墙。

样子的清单从方块状态文件算出，要先跑一遍游戏测试得到登记表。

## 新内容怎么进展览

- 方块和物品自动进它所属模块的厅。归属写在 `Hall.java`；没人认领的模块落在最后的“新增内容”厅。
- 一条游戏测试（`ShowcaseGameTests`）把整个展览建出来，有登记了却没摆出来的就失败。
- 新装置写在 `EarlyRigs`、`MidRigs`、`LateRigs`、`WorksRigs` 等类里，名字和说明加进 `showcase_rigs.py`，再跑生成脚本。
- 要人照看才安全的（高炉、炼钢炉、锅炉）装好料不点火，标牌写开炉步骤，补给箱里备齐料。能自己转的用漏斗续燃料。
- 单数厅朝北、双数厅朝南，装置本身不翻转：要让人看见的一面放在靠街的那边。
- 危险展品在 `ShowcaseHazards` 里写怎么触发、看什么算成了。

## 看报告

`run/showcase/showcase-report.txt`。先找这几种行：

| 行 | 意思 |
|---|---|
| `RIG CHANGED` | 装置的方块变了：坏了、炸了或被邻居改了 |
| `ACTIVE` / `STOPPED` | 快进前后还点着、还转着的装置 |
| `STATUS` | 设备右键时会说的那行状态 |
| `STORE` | 箱子、储气柜、容器里有什么 |
| `CHECK` | 没有状态行的装置干到哪了：井深、出水口、矿车位置 |
| `SETTLEMENT` / `SETTLER` | 聚落仓库和每个居民 |

一炉烧完就停的装置（块炼炉、焦炉）停下是正常的。

## 搭装置时容易踩的

- 水轮带快机器（发电机、机床、压缩机）要用 `gearbox[axis=…,ratio=5]` 加快，直接接转不够快。
- 普通导线有载流上限，电解车间要用母线。
- 设备下面是火就接不了漏斗，成品只能手取。
- 没人在的井下空间几分钟后不再记账，瓦斯巷要有人进去。
- 废渣和酸性矿水只对玩家附近的区块清点，没有玩家的图里不会变。
- 没有 AI 的实体站在带电的裸线里不挨电。
- 超平坦世界只有几格深，泵的扬程、钻井的深度演示不了。

# 模型升级之后的后续事项

模型与贴图升级各组报告里列出、需要代码配合才能表现的东西。030 是第一轮集成的清单，这里是第二轮。
每一项后面的 ✅ 表示已做并有测试，⏸ 表示没做及原因。做法见文末“第二轮集成的实现”。

## 状态没有同步到客户端，所以模型表现不出来

| 模块 | 看不出来的状态 | 现在 |
|---|---|---|
| 流体 | 所有容器的液位与颜色 | ✅ `fill`（空、有、满）+ `liquid`（清水、卤水、酸、碱四类，液面按类别染色）。封闭的铁罐只在满时从人孔看见液面，甑和填料塔没有可见的液面 |
| 流体 | 过滤架是否装了滤布 | ✅ `fitted` |
| 流体 | 储气柜钟罩高度 | ✅ `fill`：钟罩落底、半高、顶到导轨 |
| 流体 | 泵是否在运转 | ✅ `running`（机械网络带动或红石信号） |
| 流体 | 木槽里的水 | ⏸ 木槽是管道，没有方块实体，液体当刻流过不停留，没有可同步的量 |
| 生活 | 鞣皮坑里的药液和皮 | ✅ `liquor`（无、清水、灰浆、树皮液、矾液，按种类染色）+ `hides` |
| 生活 | 陶釜里的内容与蒸屉 | ✅ `contents`（空、清水、有料）+ `steamer` |
| 生活 | 粪槽里的量 | ✅ `fill`；量按时间和牲畜数算，靠随机刻和收取时更新 |
| 环境 | 中和池与尾矿池的充满程度 | ✅ `fill`：石灰堆、尾矿滩的大小 |
| 石灰 | 消化坑永远显示为满 | ✅ `fill`：空坑、坑底有浆、满 |
| 铅银锌 | 铅锅、风化床永远显示为满 | ✅ 铅锅 `fill` + `molten`（冷料／发亮的熔铅）；风化床 `fill` |
| 铅银锌 | 灰吹炉里有没有灰皿 | ✅ `fitted` |
| 高炉蒸汽 | 锅炉水位 | ✅ `fill`：正面水位表里的水柱（水管锅炉补了一只水位表） |
| 高炉蒸汽 | 砂床上有没有模子 | ✅ `fitted`：压了砂型时床上扣着型箱 |
| 高炉蒸汽 | 窑内装了什么 | ✅ 焦炉 `charge`（空、煤、焦），从装料孔看得见 |
| 高炉蒸汽 | 蒸汽机没有“运转中”状态 | ✅ 所有机械件都有 `running`；瓦特机、高压机、脚踏车床的飞轮转起来轮辐糊成一片。✅ 纽科门机、复式机、鼓风机、镗床、丝杠车床、刨床，以及磨床、轧机、汽轮机，各有一个运转模型（见下面“往复动作的运转模型”） |
| 高炉蒸汽 | 风口、出铁口、出渣口有点燃的模型，但游戏逻辑从不把它们切到点燃状态 | ✅ 炉缸点着它们跟着亮，停炉就灭 |
| 电 | 导线不看邻居，总是画出六个方向的臂 | ✅ 导线、母线按六面连接属性拼（多部件），只伸向电网真正连上的邻居 |
| 化工、合成 | 转化器里有没有触媒（新增） | ✅ `fitted`：接触法转化器没装时炉门敞着；变换炉从视镜看得见触媒；合成塔没装时顶盖卸在一边 |
| 化工 | 硝田堆了多少（新增） | ✅ `fill` |
| 动力、选矿、井巷 | 轴、轮、帆、机器是否在转（新增） | ✅ `running`：整体转动的（轴、离合器、皮带轮、飞轮、水轮、风车）整件画成糊的；机器只糊动的那部分（磨盘、锯片、风扇叶、球磨筒、碾轮、摇床面、圆池、跳汰床、磁选滚筒、绞盘绳、链泵的水、发电机电枢、电动机转子、水轮机转轮、水泥窑筒体）。✅ 锻锤、捣矿机、风箱、手摇曲柄、畜力绞盘、颚式破碎机、压缩机是往复动作，各有一个运转模型（见下面“往复动作的运转模型”） |

做法：能用少量方块状态属性表达的（空、半、满；冷、热；有、无）加属性并在方块实体状态变化时更新；连续量（液体颜色、精确液位）用方块实体渲染器或模型数据，另行评估。
——连续量没有做：三档液位和四类颜色已经够认，方块实体渲染器留到确有需要时。

### 往复动作的运转模型

没有轮子可糊的 16 种机器，`running=true` 用另一个模型：活动件画在行程的另一头，原来的位置和中间位置留半透明的残影。
残影由 `model_kit` 三种写法的 `with model.ghost():`（更早的位置用 `faint=True`）画出，进 NeoForge 复合模型的半透明层；
贴图 `block/look/ghost/`、`block/look/trace/` 由 `paint_looks_textures.py` 从原图导出。模型是静止的，不是动画。

| 机器 | 运转时看见什么 |
|---|---|
| 手摇曲柄 | 摇臂转到斜下方，经过的三个位置留残影 |
| 畜力绞盘 | 长杆转过 45°，后面两道残影；绳鼓和灯笼齿轮糊成一片 |
| 水力风箱 | 皮囊压扁、摇杆翘起，张开时的上板和皮囊是残影 |
| 水力锻锤 | 锤头扬起 22.5°，下面是落点的残影 |
| 捣矿机 | 三根杵一根刚落、一根在顶、一根正落，各拖残影 |
| 颚式破碎机 | 动颚合上，张开的位置是残影；两只飞轮糊成圆盘 |
| 压缩机 | 十字头推到汽缸端，后面两道残影；飞轮糊成圆盘 |
| 鼓风机 | 横梁压到汽缸盖上，上面两道残影；进气阀瓣掀起 |
| 纽科门机 | 横梁倾向汽缸，活塞下行、泵杆上提，横梁另两个位置是残影 |
| 复式机 | 汽缸盖上新加了尾杆：运转时两根尾杆高低互换；曲柄扫成圆盘，齿轮糊掉 |
| 镗床 | 刀头从缸口出来转成一圈黄铜色的晕，齿轮糊掉 |
| 丝杠车床 | 刀架走到主轴箱一侧，后面两道残影；卡盘和齿轮糊掉 |
| 刨床 | 工作台移到行程另一头，后面两道残影 |
| 磨床 | 工作台移到另一头；砂轮和皮带轮外有一圈晕 |
| 轧机 | 静止时轧辊上有氧化皮斑、辊端是四翼梅花头；运转时都糊成光滑的圆 |
| 汽轮机 | 静止时联轴节露出螺栓；运转时联轴节是一圈晕，汽阀手轮升起 |

测试：`LooksGameTests.runningNeverLooksLikeIdle` 逐个核对所有带 `running` 的方块，两个状态的模型文件和内容都必须不同。

## 缺陷

- ✅ 石灰模块的消化坑与生活模块的鞣皮坑共用译文键 `message.trtr.pit_water`，消化坑显示的是鞣皮坑的话。
  鞣池的五条状态改用 `message.trtr.tanning_pit_*`，`pit_water` 归消化坑。测试：`LooksGameTests.slakingPitAndTanningPitSpeakForThemselves`。
- ✅ 旧存档里已有的管道在邻居变化之前显示为未连接。区块载入时给一面都没接的管、槽、阀、导线、母线排一个计划刻，
  由方块自己重算连接（`com.trtr.block.Reconnecting`）。测试：`LooksGameTests.connectionsFromOldSavesAreRepairedWhenTheChunkLoads`。
- ✅ `GeologyGameTests.copperVeinGeneratesZoned…` 偶发失败。原因确认：测试落在一处天然铜矿床里时，
  `GeologyWorld.gradeAt` 先问到天然矿床。现在指定位置生成的矿床先问。
  测试：`GeologyGameTests.forcedDepositDecidesTheGradeInsideANaturalOne`（专找一处天然铜矿脉去重叠）。
- ✅ 客户端截图里非整块模型（齿轮箱、滤布架等）周围一圈整块方块那样的暗影。原因：碰撞箱是整块的方块按整块给邻面算环境光遮蔽。
  客户端自检新增一项 `open_model_lit_as_full_cube`（模型有敞开的面，而方块状态 `canOcclude()`、按整块算环境光遮蔽或挡光），
  第一次运行查出 44 个方块，全部改为不遮蔽（`com.trtr.block.OpenModel`），重跑为 0。`nitre_bed` 的碰撞箱本来就不是整块，没有被报出。
  测试：`LooksGameTests.openModelsDoNotShadeTheirNeighboursLikeFullCubes`。
- ⏸ 旧存档里的金属粒与晶体保留旧名字，和新产出的不能堆叠。没做：要在读档时改写物品组件（数据修复器或登录时扫背包），
  牵涉所有容器里的物品，这一轮没有安排；玩家把旧的重新熔一次或溶一次即可得到新名字的。

## 待接到“成分 → 形态与染色”机制的物品

✅ 碎矿、精矿、炉渣、粗铜、焙烧铁矿、生铁、玻璃配合料、熔析饼、阳极泥、水泥熟料按成分染色；铂网（硝酸）和铂网（硫酸）按剩余活性从铂白变到中毒的灰褐。
尾矿此前已接。物品表在 `com.trtr.integration.ProductTints`，颜色规则在 `ProductForm`（新增 `tintOfCatalyst`）；
物品模型第 0 层是灰度的物体（`textures/item/tint/<物品>.png`），第 1 层是描边和不染色的细节。
原先两层都由有颜色的原图拆出，明暗是颜色折算来的，有几件看不出是什么；前十种（碎矿到水泥熟料）已按材料的形状直接画成灰度：
带棱的碎块、细砂堆、玻璃质渣块、带气孔的铜饼、开裂的焙烧矿、断口朝前的铸铁条、混料堆、带孔的圆饼、泥团、圆球。
画在 `scripts/paint_looks_parts.py` 的 `PRODUCTS` 里，原来的十张彩色图没有别处用，已删。两种铂网仍由原图拆出。
这些物品保持各自的外形，只接染色，不接“形态”：它们各有名字和用途，形状不随成分变。
测试：`ProductTintGameTests`、`ProductFormTest.catalystDarkensAsItIsPoisoned`。

## 工具重复

✅ 模型工具合成一个包 `scripts/model_kit/`：`fire`、`world`、`boxes`、`mech` 四种搭模型的写法（原 `model_kit.py`、`world_model_kit.py`、
`trtr_models.py`、`mech_shapes.py`）共用 `states`（方块状态文件只在这一处写）。四种写法没有再揉成一种：那要重写全部生成脚本里的几何，
而且逐字节复现现有模型的风险大于收益。合并后 `python scripts/generate_all.py` 的输出与合并前逐字节相同。

✅ 离线渲染器只剩 `scripts/render_models.py` 一个（原来五个：`render_block_models.py`、旧 `render_models.py`、`preview_world_models.py`、
`preview_mech_models.py`、`preview_chem_models.py`）。它认变体和多部件方块状态、NeoForge 复合模型、镂空与半透明、染色面；
`python scripts/render_models.py <模块名>` 按登记表画出该模块每个方块的静止状态和每个外观属性的各个取值；`--check` 查引用，`--overlaps` 查会闪烁的重叠面。
⏸ 没有带过来的：旧 `render_models.py --products`（产物形态色卡）和化工组的场景图，需要时从 git 历史取。

## 文档

✅ `docs/032-client-verification.md` 已按重新截图的结果更新（“第二轮”一节与截图表）。

## 第二轮集成的实现

- **外观属性**：`com.trtr.block.Looks`。方块实现 `Looks.Source.look(state, entity)`，把方块实体的状态投影成方块状态；
  方块实体在 `setChanged()` 里调用 `Looks.refresh(this)`。只在投影变了时 `setBlock`，只带 `UPDATE_CLIENTS`，不逐刻写。
  公共属性：`fill`（0～2）、`liquid`、`fitted`、`molten`、`running`。机械件的 `running` 由 `MechanicalBlockEntity.settled` 每秒结算时对上
  （`showsRunning` 可改写，回转窑的 running 仍然是“烧着”）。
- **旧存档**：方块状态里没有的属性读入时取默认值（空、无、停），方块实体下一次 `setChanged`（容器每秒一次）时补上。
  测试：`LooksGameTests.oldSavedStatesStillLoad`。
- **模型**：各模块的生成脚本在原模型上加部件或加变体，用 `trtr_gen.py` 里的 `overlay_states`（变体转多部件并叠加）、
  `split_states`（按一个属性把变体翻倍）、`surface_model`、`liquid_levels`、`running_states`。贴图在 `scripts/paint_looks_textures.py`
  （在别的绘制脚本和生成脚本之后运行；转动件的糊贴图 `block/look/spin/` 和染色物品的两层贴图 `item/tint/` 由它从原图导出）。
- **液面颜色**：`com.trtr.client.LooksClient` 按方块状态的 `liquid`、`liquor` 给 tintindex 0 上色，不读方块实体，所以不需要另外同步。
- **测试**：`LooksGameTests`（容器、生活、坑锅床炉、炼铁、转化器与硝田与磁选机、导线、旧存档、暗影）、
  `PowerGameTests.turningPartsShowRunningWhileTheNetworkTurns`、`IronworksGameTests.blastFurnaceWallPartsGlowWithTheHearth`、
  `IronworksGameTests.cokeOvenShowsItsCharge`。`check_resources.py` 现在也核对多部件方块状态的条件（属性名、取值、每个状态至少显示一个部件）。

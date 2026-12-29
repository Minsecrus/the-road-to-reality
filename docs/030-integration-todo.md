# 集成待办

各模块合并时记下的、需要跨模块接线或统一的事项。做完一项划掉一项。

## 接线

- [ ] 风箱：`BellowsBlock` 只认坩埚炉；锻炉（`forge.BlastTarget`）、石灰/玻璃窑（`FurnaceBlockEntity`）各自用事件拦截。统一成一个接口后删掉两处拦截。
- [ ] 流体泵 `PumpBlockEntity`（`fluid.PowerConsumer`）接入机械网络（`power` 的 `PowerNode`）。
- [ ] 选矿的湿法设备检查供水（流体系统）；磁选机接入电网（`ElectricNode`）。
- [ ] 笔记本 `Notebook.markSite` → `compat.api.Sites.mark`（地图标记）。
- [ ] 防护：生活模块的护具加入 `trtr:protective/*` 标签；`life.Protection` 改查 `compat.api.ProtectiveSlots`（饰品栏）。
- [ ] 文明等级：块炼铁 → `WROUGHT_IRON`；钢 + 水轮 → `STEEL_AND_WATER`；其余里程碑由各自模块调用，核对是否都接了。
- [ ] 进度树：页五以后的节点由各模块 `Milestones.award`；逐页核对。
- [ ] 查看器联动的 `InfoGate` 接上 `knowledge.Descriptor` 与笔记本。
- [ ] 地质：`Prospecting.panSample` 接到筛子淘河砂（现在青铜模块是固定 4% 出砂锡，应改为依上游矿床）；地质的砂金同理。
- [ ] 地质的矿石方块接入选矿的 `trtr:ore_chunks` 标签与解离粒度；煤层方块加入 `trtr:firedamp_source`。
- [ ] `TRTRItems.isKnife` 认铁刀、钢刀。
- [ ] 坩埚炉炉况文字对青铜、铅、锡用对应的成色描述。
- [ ] KubeJS 脚本的反应只进坩埚；陶窑、石灰窑、柴堆的反应表加登记口。

## 统一重复物

- [ ] 草木灰：`lime.wood_ash` 与 `fluids.hearth_ash` 合并为一种。
- [ ] 砷黝铜矿：`bronze.tennantite_ore` 的临时世界生成并入地质的矿床类型。
- [ ] 各模块用 `trtr:materials/<名>` 标签或替身物品占位的原料，逐个指向真正的产物（M4 各模块报告里列出）。
- [ ] 生铁、焦炭、煤等通用 id 在块炼、高炉模块之间只留一份。

## 需要决定

- [x] 红石、青金石、钻石、绿宝石保持原版生成（已从移除列表中拿掉）。
- [ ] 012 青铜表与 017 公式不一致处已按 017 实现并改了 012；013 回火硬度同理按 017。

## 验证缺口

- [ ] 真实世界生成没有跑过（测试世界是超平坦）。需要一次真实存档的生成检查。
- [x] 客户端没有启动过：界面、渲染、按键、贴图效果均未经运行验证。——界面、渲染、贴图已在隐藏桌面上自动跑过并截图（见 `docs/032-client-verification.md`）；按键与交互、英文界面、205 张未画的贴图仍未验证。
- [ ] `RockBreakGameTests` 的两个顶板测试偶发失败过一次（装了联动模组的那次运行），原因未明。
- [ ] `runGameTestServer` 在服务端启动失败时仍报告构建成功；判断是否通过只看日志里的 “All N required tests passed”。
# 集成待办

各模块合并时记下的、需要跨模块接线或统一的事项。做完一项划掉一项。

## 接线

- [ ] 风箱：`BellowsBlock` 只认坩埚炉；锻炉（`forge.BlastTarget`）、石灰/玻璃窑（`FurnaceBlockEntity`）各自用事件拦截。统一成一个接口后删掉两处拦截。
- [ ] 流体泵 `PumpBlockEntity`（`fluid.PowerConsumer`）接入机械网络（`power` 的 `PowerNode`）。
- [ ] 选矿的湿法设备检查供水（流体系统）；磁选机接入电网（`ElectricNode`）。
- [ ] 笔记本 `Notebook.markSite` → `compat.api.Sites.mark`（地图标记）。
- [ ] 防护：生活模块的护具加入 `trtr:protective/*` 标签；`life.Protection` 改查 `compat.api.ProtectiveSlots`（饰品栏）。
- [ ] 文明等级：块炼铁 → `WROUGHT_IRON`；钢 + 水轮 → `STEEL_AND_WATER`；其余里程碑由各自模块调用，核对是否都接了。
- [ ] 进度树：页五以后的节点由各模块 `Milestones.award`；逐页核对。
- [ ] 查看器联动的 `InfoGate` 接上 `knowledge.Descriptor` 与笔记本。
- [ ] 地质：`Prospecting.panSample` 接到筛子淘河砂（现在青铜模块是固定 4% 出砂锡，应改为依上游矿床）；地质的砂金同理。
- [ ] 地质的矿石方块接入选矿的 `trtr:ore_chunks` 标签与解离粒度；煤层方块加入 `trtr:firedamp_source`。
- [ ] `TRTRItems.isKnife` 认铁刀、钢刀。
- [ ] 坩埚炉炉况文字对青铜、铅、锡用对应的成色描述。
- [ ] KubeJS 脚本的反应只进坩埚；陶窑、石灰窑、柴堆的反应表加登记口。

## 统一重复物

- [ ] 草木灰：`lime.wood_ash` 与 `fluids.hearth_ash` 合并为一种。
- [ ] 砷黝铜矿：`bronze.tennantite_ore` 的临时世界生成并入地质的矿床类型。
- [ ] 各模块用 `trtr:materials/<名>` 标签或替身物品占位的原料，逐个指向真正的产物（M4 各模块报告里列出）。
- [ ] 生铁、焦炭、煤等通用 id 在块炼、高炉模块之间只留一份。

## 需要决定

- [x] 红石、青金石、钻石、绿宝石保持原版生成（已从移除列表中拿掉）。
- [ ] 012 青铜表与 017 公式不一致处已按 017 实现并改了 012；013 回火硬度同理按 017。

## 验证缺口

- [x] 真实世界生成没有跑过（测试世界是超平坦）。需要一次真实存档的生成检查。——已做：`./gradlew.bat runWorldgenCheck`，结果与遗留偏差见 `docs/031-worldgen-verification.md`。
- [ ] 客户端没有启动过：界面、渲染、按键、贴图效果均未经运行验证。
- [ ] `RockBreakGameTests` 的两个顶板测试偶发失败过一次（装了联动模组的那次运行），原因未明。
- [ ] `runGameTestServer` 在服务端启动失败时仍报告构建成功；判断是否通过只看日志里的 “All N required tests passed”。

## 合并 M3b～M4 之后新增

### 接线
- [ ] 退役替身：`coke_standin`（synthesis）改用 `trtr:coke`；`ground_bearing`（electric）改用 ironworks 的 `bearing`、`valve_gear`；`pitch_standin` 由副产焦炉的煤焦油给出真正的沥青。
- [ ] 铂的来源：电解模块的阳极泥出铂，填进 `trtr:materials/platinum`，使 `platinum_gauze` 可在生存模式制作。
- [ ] 合金钢锭（synthesis）接入锻造模块的工具头与组装；高速钢的 ×3 切削速度接入 ironworks 的机床。
- [ ] 电镀组件 `trtr:plating` 接入流体容器的腐蚀判定。
- [ ] 流体管道接入 synthesis、electric、ironworks 的设备（现在多靠手持容器）。
- [ ] 转炉接受冷生铁重熔；蒸汽机的调速器与自动给水。
- [ ] 移民：补矿工、锻工、石匠等职业；污染进入满意度（`Pollution.at`）；一氧化碳与铅烟对居民生效（`Toxicity`、`MineAtmosphere`）。
- [ ] 地质的 `trtr:ore_chunk` 接入选矿标签 `trtr:ore_chunks`：直接加标签会让“看断口”被敲碎动作抢走，需要先区分潜行。
- [ ] `lime_slaking` 在石灰模块与流体模块各定义了一次，条件不同，合并成一条。
- [ ] 进度树：页五以后各节点逐页核对是否有模块调用 `Milestones.award`（synthesis、electric 报告未加）。
- [ ] `docs/024` 的扩展点表在多次合并后有重复的段落，去重。
- [ ] `docs/014` 电解表：钠每 10 mol 耗电应为 6.75 MJ（原表 13.5 MJ 对应的是 20 mol），改正。

### 验证缺口
- [ ] `tailingsThrownInWater…` 偶发失败（约三次一次，数值恒为 7.19 对 9.2）。测试已改为只执行一次并报告首个失败，改后连续六轮通过，但根因未确认。
- [ ] JEI、EMI、Jade 插件只经编译验证；装上三个模组的无头运行里，Jade 的一个数据包使知识模块的 7 个测试失败，说明同装时有真实冲突待查。

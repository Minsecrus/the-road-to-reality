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

- [ ] 原版红石、青金石、钻石、绿宝石矿的生成已随原版矿石一起移除，015 没有给它们定义矿床。红石属于保留的信号层（008），需要补一种矿床类型。
- [ ] 012 青铜表与 017 公式不一致处已按 017 实现并改了 012；013 回火硬度同理按 017。

## 验证缺口

- [ ] 真实世界生成没有跑过（测试世界是超平坦）。需要一次真实存档的生成检查。
- [ ] 客户端没有启动过：界面、渲染、按键、贴图效果均未经运行验证。
- [ ] `RockBreakGameTests` 的两个顶板测试偶发失败过一次（装了联动模组的那次运行），原因未明。
- [ ] `runGameTestServer` 在服务端启动失败时仍报告构建成功；判断是否通过只看日志里的 “All N required tests passed”。

# bloomery：块炼铁竖炉（M3b）

包 `com.trtr.bloomery`，规则放 `com.trtr.process` 新文件。规格：`docs/013` 的“炉体耐温”“M3b 块炼铁”（原理、竖炉、铁矿）；反应见 `docs/016` 铁与钢；接口见 `docs/025`。
先读的代码：`com.trtr.multiblock.*`、`process.FurnaceModel/FurnaceParams`、`com.trtr.lime.*`（自由砌筑窑与风箱拦截的写法）、`com.trtr.forge.Blooms`/`ForgeSubstances`、`com.trtr.power`（`BlastReceiver`）、`com.trtr.geology.GeoOres`（铁矿成分、`bog_iron`）、`com.trtr.civ.Civilization`、`com.trtr.knowledge.Milestones`。

交付：
1. 纯规则：料层每 20 秒下行一层；风口 1550 K，每多一只风箱 +50 K，上限 1700 K；炉身每格 −250 K；风口生成 CO，上行途中三步间接还原；铁橄榄石造渣与石灰助熔；按炭矿比得出 013 表中的四种结果（冷炉结瘤、熟铁坯、钢质坯、生铁水）；不放渣则渣面升到风口堵死。回收率必须由逐层求解得出，并落在参考值附近（富矿不加熔剂，炉高 3/4/5 → 35%/50%/60%；加石灰更高；未焙烧 −15 个百分点）。调常数直到 JUnit 场景测试在声明的容差内通过，把最终常数和结果写进 013。
2. 方块：砖或耐火砖砌的自由竖炉（按文档要求砂浆，用扫描器选项）；风口核心（接手拉与动力风箱，多风口叠加）；出渣口（捅开放渣，渣带成分；生铁水也从这里流出成生铁块）；可拆炉门取热铁坯（要火钳）；炉顶交替投木炭和焙烧矿；炉况读数与其他炉一致。
3. 矿料：按成分通用接收（含赤铁矿、磁铁矿、针铁矿、菱铁矿的任何物品）；铁矿石用地质模块的；焙烧走 `KilnRecipes.register`。
4. 产物：`Blooms.createHot` 生成带渣、碳、磷的热铁坯，现有锻造链能把它打成铁条；生铁块可回炉、锻炉拒收。首次出铁坯时调用 `Civilization.reach(..., Milestone.WROUGHT_IRON)` 和对应的 `Milestones.award`。
5. 游戏测试 `BloomeryGameTests`：在测试里砌 4 格高带砂浆的竖炉，装料、鼓风、放渣、取坯，并用锻造模块打成铁条（端到端出铁）；3 格与 5 格产率的先后；不放渣堵风口；过量燃料高温出生铁；无砂浆被拒并显示原因。生成脚本 `scripts/generate_m3b_bloomery_data.py`。在 013 末尾追加 `### 块炼炉（bloomery 模块）`。

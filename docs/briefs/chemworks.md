# chemworks：无机化工（M4b）

包 `com.trtr.chemworks`。这是一个 Minecraft 模组的游戏内容：方块、物品和数值规则，内容对应中学与大学无机化学教材中的工业流程。规格：`docs/014` 计量与 M4b；`docs/016` 的“酸”“碱、氯、氮、磷”两张反应表；`docs/017` 耐蚀与催化剂。全部建立在 `docs/027` 的流体接口之上。
不做：电解（electric 模块）。原料按 README 第 10 条处理。
先读的代码：`com.trtr.fluid.*`、`com.trtr.multiblock` 与 `com.trtr.lime`、`com.trtr.life.LifeModule`（SALT 与各化肥物品、土壤接口）、`com.trtr.rockbreak.RockBreakModule`（已有待配方的物品）、`com.trtr.geology.GeoOres`、`com.trtr.civ`（`Milestone.SULFURIC_ACID`）、`com.trtr.knowledge`（`ASSAY_REAGENT` 待配方、`Milestones`）。

按 014 的 M4b 各小节逐条交付，每条链端到端并有测试再加宽：硝田与硝石；硫酸的四种方法（含铅室法的两座回收塔与接触法的催化剂、温度窗口、中毒）；盐酸与芒硝；硝酸；纯碱的两条路线（路布兰与索尔维，按文档里每 10 mol 的投入数字做 JUnit 场景断言）；苛化制烧碱；漂白用品；化肥进入生活模块的物品；水泥与混凝土（回转窑为动力负载，混凝土按惰性时间戳硬化）。容器材料限制由已有的腐蚀矩阵强制。首次产出硫酸时调用 `Civilization.reach(..., Milestone.SULFURIC_ACID)`。
游戏测试 `ChemWorksGameTests`：每条链用一座小型装置跑通，并各有一条体现文档里“做错会怎样”的测试（回收塔有无的消耗差别、铅锅浓缩超过上限、催化剂温度窗口内外与中毒、索尔维循环的氨回收）。生成脚本 `scripts/generate_m4b_chemworks_data.py`。在 014 末尾追加 `### M4b（chemworks 模块）`。

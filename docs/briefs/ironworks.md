# ironworks：焦炭、鼓风炉、炼钢、蒸汽、机床（M4a）

包 `com.trtr.ironworks`。规格：`docs/014` 计量与 M4a 全部；`docs/016` 铁与钢；`docs/017`（铁基合金项、耐火与结构、炉衬酸碱性）；`docs/018` 动力表。
先读的代码：`com.trtr.multiblock.*`、`process.FurnaceModel/FurnaceParams/FurnaceFuel/SlagChemistry`、`com.trtr.lime`（耐火等级、石灰石）、`com.trtr.forge`（钢铁物品族与碳分布、`IronProperties`、Blooms）、`com.trtr.bloomery` 若已存在（`pig_iron`，有则复用）、`com.trtr.power`（`PowerNode`、飞轮）、`com.trtr.fluid`（容器、管、`GasMixture`、储气柜）、`com.trtr.geology`（煤层与煤的物品、成分）、`com.trtr.life.LifeModule.THOMAS_PHOSPHATE`、`com.trtr.civ`（`Milestone.STEAM`）、`com.trtr.knowledge.Milestones`。

按顺序交付，每层端到端并有测试：
1. 焦炭：堆焦、蜂窝焦炉（自由砌筑）、副产焦炉（煤气总管与冷凝器，经流体接口产出焦炭、煤气、煤焦油、粗氨水）；焦炭登记为燃料。
2. 鼓风炉：自由砌筑竖炉（内膛 3×3，高 7～11，耐火衬，砂浆），炉缸、风口、出铁口与出渣口、料钟；连续分层炉料；冷风与热风对照表（焦比、产量、活塞鼓风机功率）；碱度窗口 1.0～1.3 及两侧失效；生铁成分（C、Si、P、S、Mn）来自矿、焦、熔剂；定时出铁入砂沟；炉渣；炉顶煤气放散或收集；成对蓄热式热风炉。数值由逐层求解得出，JUnit 断言，常数写进 014。
3. 铸铁：型砂、砂箱、木模、砂型，铸件（锅、管、齿轮坯、机架、气缸、砧、炉篦），灰口与白口随含硅量。
4. 炼钢：反射炉搅炼；坩埚钢；酸性转炉（火焰阶段时间线与过吹）；碱性转炉（白云石衬，磷进渣，渣即托马斯磷肥）；镜铁回碳；平炉。产物进入锻造模块的钢物品族，不新造钢物品。
5. 轧机（动力）：板、角钢、工字梁、钢轨、管。
6. 蒸汽：三档锅炉（压力、水位、硬水结垢与纯碱软化、安全阀、水位计、压力表、爆炸规则）；蒸汽机作为 `PowerNode` 动力源，效率与功率按表（大气式 4 kW/1%、瓦特 10 kW/4%、高压 30 kW/8%、复胀 60 kW/12%；汽轮机 150 kW/18% 只带发电机，登记其动力节点即可）；燃料消耗按 014 计量的热值。机床按精度档位（车床、镗床、丝杠车床、刨铣、磨床）产出带精度标记的零件，并填充物品标签 `trtr:precision/1..4`。
游戏测试 `IronworksGameTests`：煤 → 焦；砌一座小鼓风炉并出铁；搅炼成锻炉可用的铁坯；转炉吹成低碳钢及一次过吹；瓦特机带锅炉驱动负载、缺水停机；轧出钢轨。生成脚本 `scripts/generate_m4a_ironworks_data.py`。在 014 末尾追加 `### M4a（ironworks 模块）`。

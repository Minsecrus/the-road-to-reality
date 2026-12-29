# electric：电与电解（M4c）

包 `com.trtr.electric`。规格：`docs/014` 计量与 M4c 全部，加上 M4d 铝一节里的电解槽段落（霍尔—埃鲁槽归本模块，氧化铝生产不归）；`docs/016` 电化学表（耗电 = n × 96.5 kJ × E）；`docs/017` 电阻率与耐蚀；`docs/018` 电。
先读的代码：`docs/026` 与 `com.trtr.network.*`（电的纯规则已实现：`ElectricNode`、`ElectricSettlement`、`SeriesCellGroup`、110 V 母线，在其上建方块，不重写）、`com.trtr.power`、`com.trtr.fluid`（`Solution`、容器、储气柜、腐蚀）、`com.trtr.bronze` 与 `process.Crucible`（铜的成分与纯度）、`com.trtr.dressing.MagneticSeparatorBlockEntity`（已实现 `ElectricNode`，接上电网）、`com.trtr.civ`（`Milestone.ELECTROLYSIS`）、`com.trtr.knowledge.Milestones`。

按顺序交付：
1. 电网方块：瓷瓶导线（电阻按导线物品的成分算：电解铜 1.0、坩埚铜约 7、铝 1.6、铁 6）、母线（1/20）、开关、熔断器（没有熔断器时过载烧线并可能引燃木头）、电流表与电压表、裸线电击。
2. 电源：伏打电堆（很快极化）、丹尼尔电池（消耗锌和硫酸铜溶液）、铅酸蓄电池（每格 200 kJ，往返 75%）、直流发电机（机械负载，85%；需精度 4 的零件，用标签 `trtr:precision/4`）、水轮机（20～100 kW，按水头与流量，机械动力源）、电动机（85%）。
3. 电解，按法拉第定律与串联槽组：014 表的每一行各一种槽，使用流体容器与气体收集。铜精炼（粗铜阳极按成分 → 99.95% 阴极铜，贵杂质入阳极泥，贱杂质留在电解液）；电积锌；电解水（氢氧分开收集，混合即爆鸣）；隔膜槽与汞阴极槽氯碱；熔盐钠、镁；霍尔—埃鲁铝槽（冰晶石熔体 1230 K，碳阳极每 10 mol 铝耗 7.5 mol C，缺料时阳极效应，每锭 12.2 MJ）。表中耗电数字由 JUnit 复现。
4. 电镀（铜、镍、银、金、锌），写入 `trtr:plating` 组件；阳极泥处理回收银、金，铂为稀有副产。
5. 电热：电阻炉（精确控温）；电弧炉（石墨电极，3000 K 级，基于 `FurnaceModel`，能跑铬铁矿、锰、黄磷这类还原反应）；石墨电极。
6. 电报、弧光灯、白炽灯。发电机供电的电解槽首次出产品时调用 `Civilization.reach(..., Milestone.ELECTROLYSIS)`。
游戏测试 `ElectricGameTests`：曲柄或水轮 → 轴 → 发电机 → 导线 → 铜精炼槽，得纯铜与阳极泥；粗铜线与电解铜线的线损不同；过载烧熔断器或烧线；电解水充满两个储气柜；氯碱三产物；铝槽出铝并在缺料时出现阳极效应；蓄电池充电后点灯；电报传信号。生成脚本 `scripts/generate_m4c_electric_data.py`。在 014 末尾追加 `### M4c（electric 模块）`。

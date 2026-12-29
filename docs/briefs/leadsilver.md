# leadsilver：铅、银、锌、汞（M3d）

包 `com.trtr.leadsilver`。规格：`docs/013` M3d 全部，以及 M3 支线表里的绿矾油、胆水炼铜、明矾、硫；`docs/016` 对应反应与危险物；`docs/017` 黄铜。
先读的代码：`process.Crucible`、`com.trtr.bronze`（`CopperAlloy` 已有 Zn 项、`registerCastResult`）、`com.trtr.lime` 与 `com.trtr.multiblock`、`KilnRecipes`、`com.trtr.fluid`（`Atmosphere.release`、烟道收集升华物、`Solution`）、`com.trtr.geology.GeoOres`（方铅矿、闪锌矿、炉甘石、朱砂、黄铁矿的矿块与成分，直接用）、`com.trtr.life.LifeModule`（ALUM、骨）、`com.trtr.civ.CivModule.chronicPoisonRule()`。

交付：
1. 铅：方铅矿焙烧（窑规则，SO₂ 进大气）、还原与自还原熔炼（坩埚炉，以及篝火上就能用的 `lead_pan`，因为铅 600 K 就熔）；粗铅带银；铅锭、铅板、铅管（先查流体模块是否已有 `lead_pipe`，有则复用）；焊料按共晶液相线计算。
2. 慢性负荷：玩家附加数据，铅烟（3 格内熔铅且无烟囱）累积，到阈值减速，缓慢消退；受 `trtrChronicPoison` 控制；公开 `Toxicity.add(player, kind, amount)` 供汞和砷使用。
3. 灰吹：骨 → 骨灰 → 灰皿；灰吹炉鼓风，铅氧化成密陀僧被灰皿吸走，剩银扣（“闪光”终点用状态变化表示）；灰皿回炉收铅；银锭；含银铜的熔析。每 100 mol 铅得银 0.1～0.5 mol。
4. 锌：炉甘石焙烧；密封坩埚渗锌法黄铜（上限 28% Zn，走青铜模块的合金计算）；下行蒸馏罐得锌，回收 60%；锌锭、黄铜锭，黄铜可铸。
5. 汞：朱砂焙烧，冷凝进汞瓶；汞负荷表现为准星晃动；汞齐提金为可选。
6. 支线：黄铁矿堆风化得绿矾，干馏得少量硫酸（罐中的 `Solution`）；蓝色矿坑水加废铁置换出铜；黄铁矿升华得硫。
游戏测试 `LeadSilverGameTests`：方铅矿 → 焙烧 → 铅；灰吹出银扣并从灰皿收回铅；渗锌黄铜封顶 28%；蒸馏锌产率；汞瓶；无烟囱时铅负荷累积、有烟囱不累积。生成脚本 `scripts/generate_m3d_leadsilver_data.py`。在 013 末尾追加 `### 铅银锌汞（leadsilver 模块）`。

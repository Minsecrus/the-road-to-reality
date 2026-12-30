package com.trtr.integration;

import com.trtr.bronze.JarItem;
import com.trtr.module.Module;
import com.trtr.rockbreak.RockBreak;
import net.neoforged.bus.api.IEventBus;

/** 模块之间的连接：各模块只暴露接口，谁用谁的在这里接上。 */
@Module
public final class CrossModuleLinks {
    public static void init(IEventBus modBus) {
        // 陶罐泼水 → 火烧法淬冷（docs/012、019）
        JarItem.registerPourListener((level, pos, milliBuckets) -> RockBreak.quench(level, pos));
        // 筛子淘河砂 → 地质的上游矿床（docs/015）：取代青铜模块固定的 4% 砂锡
        com.trtr.bronze.BronzeInteractions.setPlacerSampler(CrossModuleLinks::panPlacer);
        // 选矿焙烧的废气 → 大气系统（docs/018、019）
        com.trtr.dressing.Emissions.setSink((level, pos, substanceId, mol) -> {
            var substance = com.trtr.chem.TRTRSubstances.byId(substanceId);
            if (substance != null && level instanceof net.minecraft.server.level.ServerLevel server) {
                com.trtr.fluid.Atmosphere.release(server, pos, substance, mol);
            }
        });
    }

    /** 淘砂时一份重砂的量，mol：砂锡沿用青铜模块的一份（5 mol 锡石），别的重矿物 0.5 mol 连同等量的石英。 */
    public static final double PLACER_LOT_MOL = 0.5;
    /** 一粒砂铂的量，mol（约 2 g）；五粒够织一张铂网。 */
    public static final double PLACER_PLATINUM_MOL = 0.01;
    /** 这一筛每 mol 铬铁矿重砂带出一粒砂铂的概率。 */
    public static final double PLACER_PLATINUM_PER_CHROMITE_MOL = 0.05;

    /**
     * 筛子淘河砂的产出（docs/015 找矿）：地质模块按上游矿床给出这一筛的重砂成分（Prospecting.panSample），
     * 这里折成整份的物品——每种重矿物以"这一筛的量 ÷ 一份的量"为概率出一份，期望产量与成分一致，物品仍然能叠。
     * 上游没有矿床的河段什么也淘不到。
     */
    public static net.minecraft.world.item.ItemStack panPlacer(net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos water, net.minecraft.util.RandomSource random) {
        com.trtr.chem.Mixture sample = com.trtr.geology.Prospecting.panSample(level, water, random);
        // 砂矿开采搅浑河水（docs/015 环境后果）
        com.trtr.dressing.Emissions.foul(level, water, com.trtr.process.PollutionRules.PLACER_TURBIDITY);
        // 砂铂（docs/015 金、铂）：与铬铁矿同区，更罕见。铬铁矿重砂里偶尔有一粒自然铂，是阳极泥之外铂的另一个来源。
        double chromite = sample.amountOf(com.trtr.process.geo.GeoSubstances.get("chromite"));
        if (chromite > 0 && random.nextDouble() < chromite * PLACER_PLATINUM_PER_CHROMITE_MOL) {
            return com.trtr.electric.ElectricModule.metal(com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K,
                    com.trtr.chem.ElectricSubstances.PLATINUM, PLACER_PLATINUM_MOL));
        }
        for (var entry : sample.asMap().entrySet()) {
            com.trtr.chem.Substance mineral = entry.getKey();
            if (mineral == com.trtr.chem.TRTRSubstances.SILICA) continue;
            boolean tin = mineral == com.trtr.chem.BronzeSubstances.CASSITERITE;
            double lot = tin ? com.trtr.process.BronzeSmelting.TIN_CONCENTRATE_MOL : PLACER_LOT_MOL;
            if (random.nextDouble() < entry.getValue() / lot) {
                return tin ? new net.minecraft.world.item.ItemStack(com.trtr.bronze.BronzeModule.TIN_CONCENTRATE.get())
                        : com.trtr.dressing.Grains.concentrate(com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K, mineral, lot)
                                .plus(com.trtr.chem.TRTRSubstances.SILICA, lot), com.trtr.process.GrainSize.FINE);
            }
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    private CrossModuleLinks() {}
}

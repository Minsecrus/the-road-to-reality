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
        // 选矿焙烧的废气 → 大气系统（docs/018、019）
        com.trtr.dressing.Emissions.setSink((level, pos, substanceId, mol) -> {
            var substance = com.trtr.chem.TRTRSubstances.byId(substanceId);
            if (substance != null && level instanceof net.minecraft.server.level.ServerLevel server) {
                com.trtr.fluid.Atmosphere.release(server, pos, substance, mol);
            }
        });
    }

    private CrossModuleLinks() {}
}

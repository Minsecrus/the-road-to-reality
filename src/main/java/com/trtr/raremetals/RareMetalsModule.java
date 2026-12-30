package com.trtr.raremetals;

import com.trtr.chem.FluidReactions;
import com.trtr.chem.RareMetals;
import com.trtr.chem.Solubility;
import com.trtr.module.Module;
import com.trtr.process.SodaRules;
import net.neoforged.bus.api.IEventBus;

/** 稀有金属（docs/014 合金钢）：黑钨矿湿法。规则都在 {@link RareMetals}，这里接到容器和窑上。 */
@Module
public final class RareMetalsModule {
    public static void init(IEventBus modBus) {
        Solubility.register(RareMetals.SODIUM_TUNGSTATE, 73, 97);
        FluidReactions.append(RareMetals.WOLFRAMITE_DIGESTION);
        FluidReactions.append(RareMetals.TUNGSTIC_PRECIPITATION);
        SodaRules.kilnRegistry().register(RareMetals.TUNGSTIC_CALCINATION);
    }

    private RareMetalsModule() {}
}

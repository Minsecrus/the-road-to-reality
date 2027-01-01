package com.trtr.heat;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * 烟道口（docs/057 热）：燃料烧出来的烟气从这里出去。炉子上头有烟囱就从烟囱走，接着烟道、气管就进去，
 * 什么都没有就散在炉子旁边；关着门窗的屋子里会越积越多，木炭和闷着的火放的一氧化碳要人命。
 *
 * <p>空气里本来就有的氮、氧和水汽不记账，记二氧化碳、一氧化碳、二氧化硫。攒十秒放一次：找烟囱、看屋子围没围住都不便宜。
 */
public final class Flue {
    private static final int EVERY_SECONDS = 10;

    private Mixture held = Mixture.empty(Heat.AMBIENT_K);
    private int seconds;

    /** 每秒一次：这一秒的烟气，和它从哪儿出去。 */
    public void second(ServerLevel level, BlockPos at, Mixture gas) {
        Mixture smoke = gas.filter(part -> part != FluidSubstances.NITROGEN && part != TRTRSubstances.OXYGEN && part != TRTRSubstances.WATER);
        if (!smoke.isEmpty()) held = held.isEmpty() ? smoke : held.mixedWith(smoke);
        if (++seconds < EVERY_SECONDS) return;
        seconds = 0;
        if (held.isEmpty()) return;
        Atmosphere.release(level, at, held);
        held = Mixture.empty(Heat.AMBIENT_K);
    }
}

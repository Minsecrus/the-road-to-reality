package com.trtr.fluid;

import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** 淋在红热东西上的水：挨着的水面、井渠，或者挨着的容器里装的。淋下去就成了汽，不往回收。 */
public final class Cooling {
    /** 现在取得到几 mB（至多 wanted），不取走。 */
    public static double available(Level level, BlockPos device, double wanted) {
        return water(level, device, wanted, false);
    }

    /** 取走，返回真正取到的 mB。 */
    public static double take(Level level, BlockPos device, double wanted) {
        return water(level, device, wanted, true);
    }

    private static double water(Level level, BlockPos device, double wanted, boolean take) {
        if (wanted <= 0) return 0;
        BlockPos open = Waters.beside(level, device);
        if (open != null) {
            if (!(level instanceof ServerLevel server)) return wanted;
            return take ? Waters.draw(server, open, wanted, device).waterMb() : Waters.reserve(server, open, wanted, device);
        }
        double got = 0;
        for (Direction side : Direction.values()) {
            BlockPos next = device.relative(side);
            if (got >= wanted || !level.isLoaded(next) || !(level.getBlockEntity(next) instanceof VesselBlockEntity vessel)) continue;
            double here = Math.min(wanted - got, vessel.solution().waterMb());
            if (here <= 0) continue;
            if (take) vessel.drain(here);
            got += here;
        }
        return got;
    }

    private Cooling() {}
}

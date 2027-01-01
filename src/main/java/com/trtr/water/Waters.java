package com.trtr.water;

import com.trtr.chem.Solution;
import com.trtr.environment.Pollution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;

/**
 * 开阔的水：河、湖、海、池、渠和矿坑里的水，都从这里取、往这里还（docs/057）。谁也不自己数水源格、自己判断咸淡。
 * 取到的带着那里的成分和温度，还回去的也是。不够取就给得少，给多少用多少。
 */
public final class Waters {
    /** 从 pos 那格水里取 milliBuckets，返回真正取到的；没有水返回空。 */
    public static Solution draw(ServerLevel level, BlockPos pos, double milliBuckets) {
        if (milliBuckets <= 0 || !level.isLoaded(pos) || !level.getFluidState(pos).is(FluidTags.WATER)) return Solution.EMPTY;
        return VesselBlockItem.naturalWater(level, pos, milliBuckets).atTemperature(Atmosphere.waterK(level, pos));
    }

    /** 把一份液体放进 pos 那里的水（没有水就是淌在地上，往低处去）。带来的热和脏都留在水里。 */
    public static void discharge(ServerLevel level, BlockPos pos, Solution liquid) {
        if (!liquid.isEmpty()) Pollution.spill(level, pos, liquid);
    }

    private Waters() {}
}

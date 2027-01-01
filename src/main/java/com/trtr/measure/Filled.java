package com.trtr.measure;

import com.trtr.chem.Solution;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/** 盛着液体的设备：报出那一份溶液和容量，液面、液温、比重、酸碱都由 {@link Measures} 从里面算。 */
public interface Filled {
    Solution measuredLiquor();

    double measuredCapacityMb();

    /** 容器一格高，合一米深；水柱一米压 9.8 kPa。 */
    private static double headKpa(Filled tank, Solution liquor) {
        return 9.80665 * liquor.density() * Math.min(1, liquor.volumeMb() / tank.measuredCapacityMb());
    }

    /** 从这一面量不量得到压力：只有装在底下的压力表感得到上面那柱液体有多重。 */
    static boolean weighs(Quantity quantity, @Nullable Direction side) {
        return quantity == Quantity.PRESSURE && side == Direction.DOWN;
    }

    /** 空着的时候液位是 0，别的量不到。 */
    static double measure(Filled tank, Quantity quantity, @Nullable Direction side) {
        Solution liquor = tank.measuredLiquor();
        if (quantity == Quantity.LEVEL) return tank.measuredCapacityMb() <= 0 ? Double.NaN : 100 * liquor.volumeMb() / tank.measuredCapacityMb();
        if (weighs(quantity, side) && tank.measuredCapacityMb() > 0) return liquor.isEmpty() ? 0 : headKpa(tank, liquor);
        if (liquor.isEmpty()) return Double.NaN;
        return switch (quantity) {
            case TEMPERATURE -> liquor.temperatureK();
            case DENSITY -> liquor.density();
            case ACIDITY -> liquor.pH();
            default -> Double.NaN;
        };
    }
}

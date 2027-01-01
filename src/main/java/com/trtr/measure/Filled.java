package com.trtr.measure;

import com.trtr.chem.Solution;

/** 盛着液体的设备：报出那一份溶液和容量，液面、液温、比重、酸碱都由 {@link Measures} 从里面算。 */
public interface Filled {
    Solution measuredLiquor();

    double measuredCapacityMb();

    /** 空着的时候液位是 0，别的量不到。 */
    static double measure(Filled tank, Quantity quantity) {
        Solution liquor = tank.measuredLiquor();
        if (quantity == Quantity.LEVEL) return tank.measuredCapacityMb() <= 0 ? Double.NaN : 100 * liquor.volumeMb() / tank.measuredCapacityMb();
        if (liquor.isEmpty()) return Double.NaN;
        return switch (quantity) {
            case TEMPERATURE -> liquor.temperatureK();
            case DENSITY -> liquor.density();
            case ACIDITY -> liquor.pH();
            default -> Double.NaN;
        };
    }
}

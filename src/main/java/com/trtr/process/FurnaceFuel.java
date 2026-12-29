package com.trtr.process;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.chem.Heat;

/**
 * 通用炉窑模型的燃料（docs/018、025）。前四项与 {@link Heat.Fuel} 相同；后三项是自由砌筑炉才用到的：
 * 抽风加成的上限（"上限随燃料"）、冷风下能达到的最高炉温、每份燃料的碳量。
 */
public record FurnaceFuel(String id, int burnSeconds, double flameK, double blastBonusK,
        int maxDraughtCells, double ceilingK, double carbonMol) {
    private static final Map<String, FurnaceFuel> BY_ID = new ConcurrentHashMap<>();

    /** 一份木柴 = 2 mol 纤维素当量 = 12 mol C（docs/012 计量约定）。 */
    public static final FurnaceFuel FIREWOOD = register(new FurnaceFuel("firewood",
            Heat.Fuel.FIREWOOD.burnSeconds(), Heat.Fuel.FIREWOOD.flameK(), Heat.Fuel.FIREWOOD.blastBonusK(), 4, 1400, 12));
    public static final FurnaceFuel CHARCOAL = register(new FurnaceFuel("charcoal",
            Heat.Fuel.CHARCOAL.burnSeconds(), Heat.Fuel.CHARCOAL.flameK(), Heat.Fuel.CHARCOAL.blastBonusK(), 8, 1750, 10));

    /** 扩展点：后续模块登记焦炭、煤等。id 全局唯一。 */
    public static FurnaceFuel register(FurnaceFuel fuel) {
        if (BY_ID.putIfAbsent(fuel.id(), fuel) != null) {
            throw new IllegalStateException("重复的燃料 id: " + fuel.id());
        }
        return fuel;
    }

    public static FurnaceFuel byId(String id) {
        return BY_ID.get(id);
    }

    public static FurnaceFuel of(Heat.Fuel fuel) {
        return fuel == null ? null : fuel == Heat.Fuel.CHARCOAL ? CHARCOAL : FIREWOOD;
    }
}

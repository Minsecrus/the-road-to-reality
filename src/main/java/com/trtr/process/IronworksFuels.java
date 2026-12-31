package com.trtr.process;

/**
 * M4a 的燃料（docs/014 计量：焦炭 3.9 MJ/块，烟煤 3.3 MJ，木炭 3.9 MJ，木柴 2.6 MJ/份）。
 * 焦炭火温高、撑得住高料柱（抽风上限 12 格），冷风极限 1900 K；烟煤烟大火软，1700 K。
 */
public final class IronworksFuels {
    public static final double COKE_JOULES = 3.9e6;
    public static final double COAL_JOULES = 3.3e6;
    public static final double CHARCOAL_JOULES = 3.9e6;
    /** 2 mol 纤维素单元完全燃烧 5.6 MJ，扣掉木柴里水分蒸发带走的。 */
    public static final double FIREWOOD_JOULES = 4.8e6;

    public static final FurnaceFuel COKE = FurnaceFuel.register(new FurnaceFuel("coke", 100, 1400, 300, 12, 1900, 10));
    public static final FurnaceFuel COAL = FurnaceFuel.register(new FurnaceFuel("bituminous_coal", 80, 1250, 200, 10, 1700, 8));

    private static final java.util.Map<String, Double> JOULES = new java.util.concurrent.ConcurrentHashMap<>();

    /** 扩展点：登记一种燃料的热值（褐煤、无烟煤、洗煤在 CoalGrades 里登记）。 */
    public static void registerJoules(FurnaceFuel fuel, double joules) {
        JOULES.put(fuel.id(), joules);
    }

    /** 一份燃料的热值，焦耳；不认识的燃料按木柴。 */
    public static double joules(FurnaceFuel fuel) {
        Double registered = fuel == null ? null : JOULES.get(fuel.id());
        if (registered != null) return registered;
        if (fuel == COKE) return COKE_JOULES;
        if (fuel == COAL) return COAL_JOULES;
        if (fuel == FurnaceFuel.CHARCOAL) return CHARCOAL_JOULES;
        return FIREWOOD_JOULES;
    }

    public static void bootstrap() {}

    private IronworksFuels() {}
}

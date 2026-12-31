package com.trtr.process;

import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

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

    // 煤气的低热值，J/mol：CO 283 kJ，H2 242 kJ，CH4 802 kJ（标准燃烧焓，水按蒸汽算）。
    private static final java.util.Map<Substance, Double> GAS = java.util.Map.of(
            TRTRSubstances.CARBON_MONOXIDE, 283e3, TRTRSubstances.HYDROGEN, 242e3, IronworksChemistry.METHANE, 802e3);

    /** 扩展点：别的模块登记一种可烧的气（油田气、烯烃、油雾）。碳按化学式变 CO2，硫变 SO2，氢成水汽散去。 */
    private static final java.util.Map<Substance, Double> MORE_GAS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void registerGasFuel(Substance gas, double joulesPerMol) {
        MORE_GAS.put(gas, joulesPerMol);
    }

    private static double joulesOf(Substance gas) {
        Double base = GAS.get(gas);
        return base != null ? base : MORE_GAS.getOrDefault(gas, 0.0);
    }

    /** 一份煤气烧尽放的热，J。 */
    public static double gasJoules(Mixture gas) {
        double total = 0;
        for (var entry : gas.asMap().entrySet()) total += entry.getValue() * joulesOf(entry.getKey());
        return total;
    }

    /** 煤气里能烧的烧掉 fraction：碳变成二氧化碳，硫变成二氧化硫，氢变成水汽散去，别的气体原样留下。 */
    public static Mixture burnGas(Mixture gas, double fraction) {
        Mixture left = gas;
        double carbon = 0;
        double sulfur = 0;
        for (var entry : gas.asMap().entrySet()) {
            Substance fuel = entry.getKey();
            if (joulesOf(fuel) <= 0) continue;
            double burnt = entry.getValue() * fraction;
            if (burnt <= 0) continue;
            left = left.plus(fuel, -burnt);
            carbon += burnt * fuel.formula().atoms().getOrDefault(com.trtr.chem.Element.C, 0);
            sulfur += burnt * fuel.formula().atoms().getOrDefault(com.trtr.chem.Element.S, 0);
        }
        if (carbon > 0) left = left.plus(TRTRSubstances.CARBON_DIOXIDE, carbon);
        if (sulfur > 0) left = left.plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur);
        return left;
    }

    public static void bootstrap() {}

    private IronworksFuels() {}
}

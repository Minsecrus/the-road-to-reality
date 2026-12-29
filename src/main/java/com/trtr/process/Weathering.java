package com.trtr.process;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverReactions;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 硫化矿露天堆放风化（docs/013 M3 支线：绿矾油、胆水炼铜）：黄铁矿成绿矾，黄铜矿成胆矾与绿矾。纯 Java。
 */
public final class Weathering {
    /** 每次风化（一次随机刻）转化的硫化物份额；下雨时三倍。 */
    public static final double FRACTION = 0.05;
    public static final double RAIN_FACTOR = 3;
    /** 剩得不多就一次风化完，免得永远剩个尾巴。 */
    public static final double TAIL_MOL = 0.2;
    public static final int CAPACITY_ITEMS = 16;
    /** 一份绿矾（mol FeSO4）。 */
    public static final double VITRIOL_MOL = 2;
    private static final double EXCESS = 1.0e6;

    /** 一次风化：剩下的矿、新长出来的矾、随雨水流走的酸（mol H2SO4）。 */
    public record Step(Mixture ore, Mixture salts, double acidRunoff) {}

    public static boolean isSalt(Substance substance) {
        return substance == FERROUS_SULFATE || substance == COPPER_SULFATE;
    }

    public static boolean weatherable(Mixture ore) {
        return ore.contains(PYRITE) || ore.contains(CHALCOPYRITE);
    }

    public static Step step(Mixture ore, boolean raining) {
        double fraction = Math.min(1, FRACTION * (raining ? RAIN_FACTOR : 1));
        Mixture acting = Mixture.empty(Heat.AMBIENT_K);
        for (Substance sulfide : new Substance[] {PYRITE, CHALCOPYRITE}) {
            double present = ore.amountOf(sulfide);
            if (present > 0) acting = acting.plus(sulfide, present <= TAIL_MOL ? present : present * fraction);
        }
        if (acting.isEmpty()) {
            return new Step(ore, Mixture.empty(Heat.AMBIENT_K), 0);
        }
        Mixture wet = acting.plus(TRTRSubstances.OXYGEN, EXCESS).plus(TRTRSubstances.WATER, EXCESS);
        wet = LeadSilverReactions.PYRITE_WEATHERING.solve(wet).output();
        wet = LeadSilverReactions.CHALCOPYRITE_WEATHERING.solve(wet).output();
        Mixture rest = ore;
        for (var entry : acting.asMap().entrySet()) rest = rest.plus(entry.getKey(), -entry.getValue());
        return new Step(rest, wet.filter(Weathering::isSalt), wet.amountOf(SULFURIC_ACID));
    }

    private Weathering() {}
}

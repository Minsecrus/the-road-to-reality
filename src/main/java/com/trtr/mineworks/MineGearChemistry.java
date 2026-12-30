package com.trtr.mineworks;

import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 电石与乙炔（docs/016）：电石在电弧炉里由石灰和焦炭得到，遇水放出乙炔，乙炔在灯嘴上烧。
 * 乙炔只作为电石灯里的气出现，不展开有机化学（ADR-004）。
 */
public final class MineGearChemistry {
    public static final Substance CALCIUM_CARBIDE = TRTRSubstances.defineIfAbsent("calcium_carbide", "CaC2", 2433, Double.NaN, 0x5a5650, 2.22);
    public static final Substance ACETYLENE = TRTRSubstances.defineIfAbsent("acetylene", "C2H2", 192, 189, 0xf0f0f0, 0.0011);

    /** CaO + 3C → CaC2 + CO，电弧炉 2300 K 以上。 */
    public static final Reaction CARBIDE_FORMATION = Reaction.of("carbide_formation")
            .reactant(TRTRSubstances.CALCIUM_OXIDE, 1).reactant(TRTRSubstances.CARBON, 3)
            .product(CALCIUM_CARBIDE, 1).product(TRTRSubstances.CARBON_MONOXIDE, 1)
            .condition(new Reaction.Condition(2300, Double.MAX_VALUE, null)).build();
    /** CaC2 + 2H2O → C2H2 + Ca(OH)2，灯里滴水。 */
    public static final Reaction ACETYLENE_GENERATION = Reaction.of("acetylene_generation")
            .reactant(CALCIUM_CARBIDE, 1).reactant(TRTRSubstances.WATER, 2)
            .product(ACETYLENE, 1).product(TRTRSubstances.CALCIUM_HYDROXIDE, 1)
            .condition(new Reaction.Condition(273, 373, null)).build();
    /** 2C2H2 + 5O2 → 4CO2 + 2H2O。 */
    public static final Reaction ACETYLENE_COMBUSTION = Reaction.of("acetylene_combustion")
            .reactant(ACETYLENE, 2).reactant(TRTRSubstances.OXYGEN, 5)
            .product(TRTRSubstances.CARBON_DIOXIDE, 4).product(TRTRSubstances.WATER, 2)
            .condition(new Reaction.Condition(600, Double.MAX_VALUE, null)).build();

    /** 一次添的电石，mol；每 mol 烧 15 分钟（一份 2 mol 烧半小时，同一份油脂的油灯）。 */
    public static final double CHARGE_MOL = 1.0;
    public static final int BURN_TICKS_PER_MOL = 18000;

    public static void init() {
        com.trtr.chem.ElectricReactions.registerArcReaction(CARBIDE_FORMATION);
    }

    public static java.util.List<Reaction> all() {
        return java.util.List.of(CARBIDE_FORMATION, ACETYLENE_GENERATION, ACETYLENE_COMBUSTION);
    }

    private MineGearChemistry() {}
}

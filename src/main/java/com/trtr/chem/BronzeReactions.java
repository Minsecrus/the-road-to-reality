package com.trtr.chem;

import java.util.List;

/** 青铜模块的反应（docs/016「锡、铅、锌、汞、砷、贵金属」）。 */
public final class BronzeReactions {
    private static Reaction.Condition above(double minTempK) {
        return new Reaction.Condition(minTempK, Double.MAX_VALUE, null);
    }

    /** SnO2 + 2C → Sn + 2CO。 */
    public static final Reaction TIN_REDUCTION = Reaction.of("tin_reduction")
            .reactant(BronzeSubstances.CASSITERITE, 1)
            .reactant(TRTRSubstances.CARBON, 2)
            .product(TRTRSubstances.TIN, 1)
            .product(TRTRSubstances.CARBON_MONOXIDE, 2)
            .condition(above(1200)).build();

    /** Sn + O2 → SnO2（开盖吹炼时锡先于铜烧损）。 */
    public static final Reaction TIN_OXIDATION = Reaction.of("tin_oxidation")
            .reactant(TRTRSubstances.TIN, 1)
            .reactant(TRTRSubstances.OXYGEN, 1)
            .product(BronzeSubstances.CASSITERITE, 1)
            .condition(above(1300)).build();

    /**
     * 4Cu12As4S13 + 89O2 → 45CuO + Cu3(AsO4)2 + 7As2O3 + 52SO2。
     * 八分之七的砷成砒霜随烟走，八分之一成砷酸铜留在焙砂里。
     */
    public static final Reaction TENNANTITE_ROASTING = Reaction.of("tennantite_roasting")
            .reactant(BronzeSubstances.TENNANTITE, 4)
            .reactant(TRTRSubstances.OXYGEN, 89)
            .product(TRTRSubstances.COPPER_OXIDE, 45)
            .product(BronzeSubstances.COPPER_ARSENATE, 1)
            .product(BronzeSubstances.ARSENIC_TRIOXIDE, 7)
            .product(TRTRSubstances.SULFUR_DIOXIDE, 52)
            .condition(above(900)).build();

    /** Cu3(AsO4)2 + 3Cu + 4C → 2Cu3As + 4CO2（砷进入铜液）。 */
    public static final Reaction ARSENATE_REDUCTION = Reaction.of("arsenate_reduction")
            .reactant(BronzeSubstances.COPPER_ARSENATE, 1)
            .reactant(TRTRSubstances.COPPER, 3)
            .reactant(TRTRSubstances.CARBON, 4)
            .product(BronzeSubstances.COPPER_ARSENIDE, 2)
            .product(TRTRSubstances.CARBON_DIOXIDE, 4)
            .condition(above(1000)).build();

    /** 4Cu3As + 3O2 → 12Cu + 2As2O3（吹炼除砷）。 */
    public static final Reaction ARSENIDE_OXIDATION = Reaction.of("arsenide_oxidation")
            .reactant(BronzeSubstances.COPPER_ARSENIDE, 4)
            .reactant(TRTRSubstances.OXYGEN, 3)
            .product(TRTRSubstances.COPPER, 12)
            .product(BronzeSubstances.ARSENIC_TRIOXIDE, 2)
            .condition(above(1300)).build();

    public static List<Reaction> all() {
        return List.of(TIN_REDUCTION, TIN_OXIDATION, TENNANTITE_ROASTING, ARSENATE_REDUCTION, ARSENIDE_OXIDATION);
    }

    private BronzeReactions() {}
}

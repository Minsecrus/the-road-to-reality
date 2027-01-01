package com.trtr.chem;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.List;

/** 铅银锌汞模块的反应（docs/016「锡、铅、锌、汞、砷、贵金属」与「硫与硫酸」）。 */
public final class LeadSilverReactions {
    private static Reaction.Condition above(double minTempK) {
        return new Reaction.Condition(minTempK, Double.MAX_VALUE, null);
    }

    /** 2PbO + C → 2Pb + CO2。 */
    public static final Reaction LITHARGE_REDUCTION = Reaction.of("litharge_reduction")
            .reactant(LITHARGE, 2).reactant(TRTRSubstances.CARBON, 1)
            .product(LEAD, 2).product(TRTRSubstances.CARBON_DIOXIDE, 1).condition(above(870)).build();

    /** PbS + 2PbO → 3Pb + SO2（半焙烧后自还原）。 */
    public static final Reaction ROAST_REACTION_LEAD = Reaction.of("roast_reaction_lead")
            .reactant(GALENA, 1).reactant(LITHARGE, 2)
            .product(LEAD, 3).product(TRTRSubstances.SULFUR_DIOXIDE, 1).condition(above(1100)).build();

    /** 2Pb + O2 → 2PbO（灰吹；敞口坩埚里铅也这样烧损）。 */
    public static final Reaction CUPELLATION = Reaction.of("cupellation")
            .reactant(LEAD, 2).reactant(TRTRSubstances.OXYGEN, 1).product(LITHARGE, 2).condition(above(1170)).build();

    /** ZnCO3 → ZnO + CO2。 */
    public static final Reaction SMITHSONITE_DECOMPOSITION = Reaction.of("smithsonite_decomposition")
            .reactant(SMITHSONITE, 1).product(ZINC_OXIDE, 1).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(570)).build();

    /** ZnO + C → Zn + CO。 */
    public static final Reaction ZINC_REDUCTION = Reaction.of("zinc_reduction")
            .reactant(ZINC_OXIDE, 1).reactant(TRTRSubstances.CARBON, 1)
            .product(ZINC, 1).product(TRTRSubstances.CARBON_MONOXIDE, 1).condition(above(1220)).build();

    /** Cu + Zn → CuZn（锌溶进铜）。 */
    public static final Reaction BRASS_ALLOYING = Reaction.of("brass_alloying")
            .reactant(TRTRSubstances.COPPER, 1).reactant(ZINC, 1).product(BETA_BRASS, 1).condition(above(700)).build();

    /** HgS + O2 → Hg + SO2。 */
    public static final Reaction CINNABAR_ROASTING = Reaction.of("cinnabar_roasting")
            .reactant(CINNABAR, 1).reactant(TRTRSubstances.OXYGEN, 1)
            .product(MERCURY, 1).product(TRTRSubstances.SULFUR_DIOXIDE, 1).condition(above(850)).build();

    /** FeS2 → FeS + S（隔绝空气，硫升华）。 */
    public static final Reaction PYRITE_DECOMPOSITION = Reaction.of("pyrite_decomposition")
            .reactant(PYRITE, 1).product(TRTRSubstances.TROILITE, 1).product(SULFUR, 1).condition(above(820)).build();

    /** 2FeS2 + 7O2 + 2H2O → 2FeSO4 + 2H2SO4（露天风化，慢）。 */
    public static final Reaction PYRITE_WEATHERING = Reaction.of("pyrite_weathering")
            .reactant(PYRITE, 2).reactant(TRTRSubstances.OXYGEN, 7).reactant(TRTRSubstances.WATER, 2)
            .product(FERROUS_SULFATE, 2).product(SULFURIC_ACID, 2).build();

    /** CuFeS2 + 4O2 → CuSO4 + FeSO4（露天风化；蓝色矿坑水的来源）。 */
    public static final Reaction CHALCOPYRITE_WEATHERING = Reaction.of("chalcopyrite_weathering")
            .reactant(CHALCOPYRITE, 1).reactant(TRTRSubstances.OXYGEN, 4)
            .product(COPPER_SULFATE, 1).product(FERROUS_SULFATE, 1).build();

    /** 2FeSO4 → Fe2O3 + SO2 + SO3（绿矾干馏）。 */
    public static final Reaction VITRIOL_DISTILLATION = Reaction.of("vitriol_distillation")
            .reactant(FERROUS_SULFATE, 2)
            .product(TRTRSubstances.HEMATITE, 1).product(TRTRSubstances.SULFUR_DIOXIDE, 1).product(SULFUR_TRIOXIDE, 1)
            .condition(above(950)).build();

    public static List<Reaction> all() {
        return List.of(LITHARGE_REDUCTION, ROAST_REACTION_LEAD, CUPELLATION, SMITHSONITE_DECOMPOSITION, ZINC_REDUCTION,
                BRASS_ALLOYING, CINNABAR_ROASTING, PYRITE_DECOMPOSITION, PYRITE_WEATHERING, CHALCOPYRITE_WEATHERING,
                VITRIOL_DISTILLATION);
    }

    private LeadSilverReactions() {}
}

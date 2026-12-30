package com.trtr.chem;

/** 污染与环境模块用到的物质（docs/016）。别的模块可能先登记，所以都用 defineIfAbsent。 */
public final class EnvironmentSubstances {
    /** 硫化氢：硫化物废渣遇潮放出，算酸性气体。 */
    public static final Substance HYDROGEN_SULFIDE =
            TRTRSubstances.defineIfAbsent("hydrogen_sulfide", "H2S", 187, 213, 0xd8dca0, Double.NaN);
    /** 硫化钙：路布兰废渣。 */
    public static final Substance CALCIUM_SULFIDE =
            TRTRSubstances.defineIfAbsent("calcium_sulfide", "CaS", 2798, Double.NaN, 0xb8b49a, 2.59);

    /** 废渣遇潮：CaS + CO2 + H2O → CaCO3 + H2S。 */
    public static final Reaction SULFIDE_WASTE_WEATHERING = Reaction.of("sulfide_waste_weathering")
            .reactant(CALCIUM_SULFIDE, 1).reactant(TRTRSubstances.CARBON_DIOXIDE, 1).reactant(TRTRSubstances.WATER, 1)
            .product(TRTRSubstances.CALCIUM_CARBONATE, 1).product(HYDROGEN_SULFIDE, 1).build();

    /** 硫磺收汞：Hg + S → HgS，常温就成，不溶，沉在池底（中和池里投硫磺）。 */
    public static final Reaction MERCURY_FIXATION = Reaction.of("mercury_fixation")
            .reactant(LeadSilverSubstances.MERCURY, 1).reactant(LeadSilverSubstances.SULFUR, 1)
            .product(LeadSilverSubstances.CINNABAR, 1).build();

    /** 触发类加载。 */
    public static void init() {}

    private EnvironmentSubstances() {}
}

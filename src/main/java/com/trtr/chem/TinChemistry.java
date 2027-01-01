package com.trtr.chem;

/** 从镀锡铁上把锡收回来（docs/014 废钢）：热烧碱溶锡不溶铁，加酸又沉出氧化锡。 */
public final class TinChemistry {
    public static final Substance SODIUM_STANNATE = TRTRSubstances.defineIfAbsent("sodium_stannate", "Na2SnO3", 1413, Double.NaN, 0xeeeee6, 4.68);

    /** Sn + 2 NaOH + H2O → Na2SnO3 + 2 H2；真实的厂里加硝石，让氢不冒出来，快得多。 */
    public static final Reaction DETINNING = Reaction.of("detinning").reactant(TRTRSubstances.TIN, 1).reactant(FluidSubstances.SODIUM_HYDROXIDE, 2).reactant(TRTRSubstances.WATER, 1)
            .product(SODIUM_STANNATE, 1).product(TRTRSubstances.HYDROGEN, 2).condition(new Reaction.Condition(340, 373, null)).build();
    public static final Reaction STANNATE_HYDROCHLORIC = Reaction.of("stannate_hydrochloric").reactant(SODIUM_STANNATE, 1).reactant(FluidSubstances.HYDROCHLORIC_ACID, 2)
            .product(BronzeSubstances.CASSITERITE, 1).product(FluidSubstances.SODIUM_CHLORIDE, 2).product(TRTRSubstances.WATER, 1).condition(new Reaction.Condition(273, 373, null)).build();
    public static final Reaction STANNATE_SULFURIC = Reaction.of("stannate_sulfuric").reactant(SODIUM_STANNATE, 1).reactant(FluidSubstances.SULFURIC_ACID, 1)
            .product(BronzeSubstances.CASSITERITE, 1).product(FluidSubstances.SODIUM_SULFATE, 1).product(TRTRSubstances.WATER, 1).condition(new Reaction.Condition(273, 373, null)).build();

    private static boolean added;

    /** 沉锡的两条加进容器的反应表，只加一次。 */
    public static synchronized void register() {
        if (added) return;
        added = true;
        Solubility.register(SODIUM_STANNATE, 60, 50);
        FluidReactions.append(STANNATE_HYDROCHLORIC);
        FluidReactions.append(STANNATE_SULFURIC);
    }

    private TinChemistry() {}
}

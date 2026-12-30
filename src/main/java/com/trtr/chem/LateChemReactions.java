package com.trtr.chem;

import static com.trtr.chem.LateChemSubstances.*;

import java.util.List;

/** 后期化学补缺模块的反应（docs/016）。 */
public final class LateChemReactions {
    private static final double HOT = Double.POSITIVE_INFINITY;

    /** Au + HNO3 + 4HCl → HAuCl4 + NO + 2H2O（王水分金，常温）。 */
    public static final Reaction GOLD_IN_AQUA_REGIA = Reaction.of("gold_in_aqua_regia")
            .condition(new Reaction.Condition(273, 373, null))
            .reactant(GOLD, 1).reactant(FluidSubstances.NITRIC_ACID, 1).reactant(FluidSubstances.HYDROCHLORIC_ACID, 4)
            .product(ElectricSubstances.CHLOROAURIC_ACID, 1).product(NITRIC_OXIDE, 1).product(TRTRSubstances.WATER, 2).build();
    /** 3Pt + 4HNO3 + 18HCl → 3H2PtCl6 + 4NO + 8H2O（热王水，≥ 330 K；冷的几乎不动）。 */
    public static final Reaction PLATINUM_IN_AQUA_REGIA = Reaction.of("platinum_in_aqua_regia")
            .condition(new Reaction.Condition(330, 373, null))
            .reactant(PLATINUM, 3).reactant(FluidSubstances.NITRIC_ACID, 4).reactant(FluidSubstances.HYDROCHLORIC_ACID, 18)
            .product(CHLOROPLATINIC_ACID, 3).product(NITRIC_OXIDE, 4).product(TRTRSubstances.WATER, 8).build();
    /** H2PtCl6 + 2NH4Cl → (NH4)2PtCl6↓ + 2HCl（加氯化铵沉铂）。 */
    public static final Reaction CHLOROPLATINATE_PRECIPITATION = Reaction.of("chloroplatinate_precipitation")
            .condition(new Reaction.Condition(273, 373, null))
            .reactant(CHLOROPLATINIC_ACID, 1).reactant(AMMONIUM_CHLORIDE, 2)
            .product(AMMONIUM_CHLOROPLATINATE, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 2).build();
    /** 3(NH4)2PtCl6 → 3Pt + 2NH4Cl + 16HCl + 2N2（灼烧成海绵铂，≥ 700 K）。 */
    public static final Reaction CHLOROPLATINATE_IGNITION = Reaction.of("chloroplatinate_ignition")
            .condition(new Reaction.Condition(700, HOT, null))
            .reactant(AMMONIUM_CHLOROPLATINATE, 3)
            .product(PLATINUM, 3).product(AMMONIUM_CHLORIDE, 2).product(FluidSubstances.HYDROCHLORIC_ACID, 16)
            .product(FluidSubstances.NITROGEN, 2).build();

    /** CuO + 2HCl → CuCl2 + H2O（焙烧过的铜矿投进盐酸；蒸干得氯化铜，迪肯法的催化剂）。 */
    public static final Reaction CUPRIC_CHLORIDE_FROM_OXIDE = Reaction.of("cupric_chloride_from_oxide")
            .condition(new Reaction.Condition(273, 373, null))
            .reactant(TRTRSubstances.COPPER_OXIDE, 1).reactant(FluidSubstances.HYDROCHLORIC_ACID, 2)
            .product(FluidSubstances.CUPRIC_CHLORIDE, 1).product(TRTRSubstances.WATER, 1).build();
    /** 4HCl + O2 → 2Cl2 + 2H2O（迪肯法；平衡转化率在 process.Deacon 里算，这里只有计量式）。 */
    public static final Reaction DEACON_CHLORINE = Reaction.of("deacon_chlorine")
            .condition(new Reaction.Condition(650, 750, FluidSubstances.CUPRIC_CHLORIDE))
            .reactant(FluidSubstances.HYDROCHLORIC_ACID, 4).reactant(TRTRSubstances.OXYGEN, 1)
            .product(FluidSubstances.CHLORINE, 2).product(TRTRSubstances.WATER, 2).build();

    /** 加进容器默认反应表的几条（灼烧在窑里，迪肯法在迪肯炉里）。 */
    public static List<Reaction> aqueous() {
        return List.of(GOLD_IN_AQUA_REGIA, PLATINUM_IN_AQUA_REGIA, CHLOROPLATINATE_PRECIPITATION, CUPRIC_CHLORIDE_FROM_OXIDE);
    }

    public static List<Reaction> all() {
        return List.of(GOLD_IN_AQUA_REGIA, PLATINUM_IN_AQUA_REGIA, CHLOROPLATINATE_PRECIPITATION, CHLOROPLATINATE_IGNITION,
                CUPRIC_CHLORIDE_FROM_OXIDE, DEACON_CHLORINE);
    }

    private LateChemReactions() {}
}

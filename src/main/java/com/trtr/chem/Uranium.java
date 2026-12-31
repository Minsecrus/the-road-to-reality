package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.List;

/**
 * 铀和镭的物质与反应（docs/045）。
 *
 * <pre>
 * 浸出    硫酸加软锰矿（把四价的铀氧化成溶得开的六价）→ 硫酸铀酰；镭跟着钡留在渣里
 * 黄饼    通氨沉出重铀酸铵；锰一起沉下来，它吃中子
 * 提纯    黄饼用硫酸重新溶开，加过氧化氢：只有铀沉下来
 * 燃料    煅烧成三氧化铀，管式炉通氢还原成二氧化铀；再用镁还原得金属
 * 镭      渣用热纯碱液换成碳酸盐，盐酸溶开，蒸浓出晶；镭的氯化物比钡的难溶，一次次重结晶就浓了
 * </pre>
 */
public final class Uranium {
    private static final double NA = Double.NaN;
    private static final double MAX = Double.MAX_VALUE;

    private static Substance s(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    private static Reaction.Builder aqueous(String id, double fromK) {
        return Reaction.of(id).condition(new Reaction.Condition(fromK, 373, null));
    }

    // 熔点、密度、溶解度取 CRC 手册；NA 是熔化前就分解。
    /** 沥青铀矿：理想式 UO2，天然的都氧化了一部分，按 U3O8 计。 */
    public static final Substance PITCHBLENDE = s("pitchblende", "U3O8", NA, NA, 0x2a2c30, 8.4);
    /** 钾钒铀矿：砂岩里的黄粉。 */
    public static final Substance CARNOTITE = s("carnotite", "K2(UO2)2(VO4)2(H2O)3", NA, NA, 0xe6c832, 4.7);
    /**
     * 含镭的重晶石。每吨铀配着三分之一克镭，按 mol 记远在成分表能记的最小量以下，所以只记带着它走的钡，
     * 镭有多少毫克由 {@link com.trtr.process.RadiationRules#RADIUM_MG_PER_MOL_BARIUM} 折算。
     */
    public static final Substance RADIUM_BARITE = s("radium_barite", "BaSO4", 1853, NA, 0xe4dcc8, 4.5);
    public static final Substance RADIUM_BARIUM_CARBONATE = s("radium_barium_carbonate", "BaCO3", 1633, NA, 0xe8e2d2, 4.29);
    public static final Substance RADIUM_BARIUM_CHLORIDE = s("radium_barium_chloride", "BaCl2", 1235, NA, 0xf0eee6, 3.86);
    public static final Substance URANYL_SULFATE = s("uranyl_sulfate", "UO2SO4", NA, NA, 0xd8d43c, 3.28);
    public static final Substance MANGANESE_SULFATE = s("manganese_sulfate", "MnSO4", 973, NA, 0xf0d8dc, 3.25);
    public static final Substance MANGANESE_HYDROXIDE = s("manganese_hydroxide", "Mn(OH)2", NA, NA, 0xc8a890, 3.26);
    public static final Substance AMMONIUM_DIURANATE = s("ammonium_diuranate", "(NH4)2U2O7", NA, NA, 0xe6bc1e, 4.4);
    public static final Substance URANIUM_PEROXIDE = s("uranium_peroxide", "UO4(H2O)4", NA, NA, 0xf0e68c, 5.15);
    public static final Substance URANIUM_TRIOXIDE = s("uranium_trioxide", "UO3", NA, NA, 0xe07a24, 7.29);
    public static final Substance URANIUM_DIOXIDE = s("uranium_dioxide", "UO2", 3138, NA, 0x3a322c, 10.97);
    public static final Substance URANIUM = s("uranium", "U", 1405, 4404, 0x9a9890, 19.1);
    /** 电极石墨里的硼，从焦炭和坩埚带来。 */
    public static final Substance BORON_CARBIDE = s("boron_carbide", "B4C", 2723, 3773, 0x26282c, 2.52);
    public static final Substance BORON_TRICHLORIDE = s("boron_trichloride", "BCl3", 166, 286, 0xf0f0f0, NA);

    // —— 浸出 ——
    /** U3O8 + MnO2 + 4H2SO4 → 3UO2SO4 + MnSO4 + 4H2O。 */
    public static final Reaction PITCHBLENDE_LEACHING = aqueous("pitchblende_leaching", 273)
            .reactant(PITCHBLENDE, 1).reactant(ElectricSubstances.PYROLUSITE, 1).reactant(SULFURIC_ACID, 4)
            .product(URANYL_SULFATE, 3).product(MANGANESE_SULFATE, 1).product(WATER, 4).build();
    /** K2(UO2)2(VO4)2·3H2O + 3H2SO4 → 2UO2SO4 + K2SO4 + V2O5 + 6H2O；五氧化二钒留在渣里，照钒渣处理。 */
    public static final Reaction CARNOTITE_LEACHING = aqueous("carnotite_leaching", 273)
            .reactant(CARNOTITE, 1).reactant(SULFURIC_ACID, 3)
            .product(URANYL_SULFATE, 2).product(s("potassium_sulfate", "K2SO4", 1342, NA, 0xf2f2ee, 2.66), 1)
            .product(s("vanadium_pentoxide", "V2O5", 963, 2023, 0xc8842a, 3.36), 1).product(WATER, 6).build();

    // —— 黄饼与提纯 ——
    /** 2UO2SO4 + 6NH3 + 3H2O → (NH4)2U2O7 + 2(NH4)2SO4。 */
    public static final Reaction YELLOWCAKE_PRECIPITATION = aqueous("yellowcake_precipitation", 273)
            .reactant(URANYL_SULFATE, 2).reactant(AMMONIA, 6).reactant(WATER, 3)
            .product(AMMONIUM_DIURANATE, 1).product(SynthesisSubstances.AMMONIUM_SULFATE, 2).build();
    /** MnSO4 + 2NH3 + 2H2O → Mn(OH)2 + (NH4)2SO4。 */
    public static final Reaction MANGANESE_COPRECIPITATION = aqueous("manganese_coprecipitation", 273)
            .reactant(MANGANESE_SULFATE, 1).reactant(AMMONIA, 2).reactant(WATER, 2)
            .product(MANGANESE_HYDROXIDE, 1).product(SynthesisSubstances.AMMONIUM_SULFATE, 1).build();
    /** (NH4)2U2O7 + 3H2SO4 → 2UO2SO4 + (NH4)2SO4 + 3H2O。 */
    public static final Reaction YELLOWCAKE_DISSOLUTION = aqueous("yellowcake_dissolution", 273)
            .reactant(AMMONIUM_DIURANATE, 1).reactant(SULFURIC_ACID, 3)
            .product(URANYL_SULFATE, 2).product(SynthesisSubstances.AMMONIUM_SULFATE, 1).product(WATER, 3).build();
    /** Mn(OH)2 + H2SO4 → MnSO4 + 2H2O。 */
    public static final Reaction MANGANESE_DISSOLUTION = aqueous("manganese_dissolution", 273)
            .reactant(MANGANESE_HYDROXIDE, 1).reactant(SULFURIC_ACID, 1).product(MANGANESE_SULFATE, 1).product(WATER, 2).build();
    /** UO2SO4 + H2O2 + 4H2O → UO4·4H2O + H2SO4。锰、铁、钒都不沉。 */
    public static final Reaction PEROXIDE_PRECIPITATION = aqueous("uranium_peroxide_precipitation", 273)
            .reactant(URANYL_SULFATE, 1).reactant(LateChemSubstances.HYDROGEN_PEROXIDE, 1).reactant(WATER, 4)
            .product(URANIUM_PEROXIDE, 1).product(SULFURIC_ACID, 1).build();

    // —— 煅烧与还原 ——
    public static final double CALCINATION_K = 650;
    public static final double REDUCTION_K = 1000;
    /** (NH4)2U2O7 → 2UO3 + 2NH3 + H2O。 */
    public static final Reaction DIURANATE_CALCINATION = Reaction.of("diuranate_calcination")
            .condition(new Reaction.Condition(CALCINATION_K, MAX, null))
            .reactant(AMMONIUM_DIURANATE, 1).product(URANIUM_TRIOXIDE, 2).product(AMMONIA, 2).product(WATER, 1).build();
    /** 2UO4·4H2O → 2UO3 + O2 + 8H2O。 */
    public static final Reaction PEROXIDE_CALCINATION = Reaction.of("uranium_peroxide_calcination")
            .condition(new Reaction.Condition(CALCINATION_K, MAX, null))
            .reactant(URANIUM_PEROXIDE, 2).product(URANIUM_TRIOXIDE, 2).product(OXYGEN, 1).product(WATER, 8).build();
    /** UO3 + H2 → UO2 + H2O。 */
    public static final Reaction TRIOXIDE_REDUCTION = Reaction.of("uranium_trioxide_reduction")
            .condition(new Reaction.Condition(REDUCTION_K, MAX, null))
            .reactant(URANIUM_TRIOXIDE, 1).reactant(HYDROGEN, 1).product(URANIUM_DIOXIDE, 1).product(WATER, 1).build();
    /** UO2 + 2Mg → U + 2MgO。 */
    public static final Reaction METAL_REDUCTION = Reaction.of("uranium_metal_reduction")
            .reactant(URANIUM_DIOXIDE, 1).reactant(SynthesisSubstances.MAGNESIUM, 2)
            .product(URANIUM, 1).product(IronworksChemistry.MAGNESIUM_OXIDE, 2).build();

    // —— 镭 ——
    /** BaSO4 + Na2CO3 → BaCO3 + Na2SO4：碱液煮沸、又远远过量，才推得过去。 */
    public static final Reaction RADIUM_METATHESIS = aqueous("radium_metathesis", 353)
            .reactant(RADIUM_BARITE, 1).reactant(SODIUM_CARBONATE, 1)
            .product(RADIUM_BARIUM_CARBONATE, 1).product(SODIUM_SULFATE, 1).build();
    /** BaCO3 + 2HCl → BaCl2 + H2O + CO2。 */
    public static final Reaction RADIUM_DISSOLUTION = aqueous("radium_dissolution", 273)
            .reactant(RADIUM_BARIUM_CARBONATE, 1).reactant(HYDROCHLORIC_ACID, 2)
            .product(RADIUM_BARIUM_CHLORIDE, 1).product(WATER, 1).product(CARBON_DIOXIDE, 1).build();

    // —— 荧光屏、相版、堆用石墨 ——
    /** ZnSO4 + Na2S → ZnS + Na2SO4：沉出来的硫化锌一见射线就闪光。 */
    public static final Reaction ZINC_SULFIDE_PRECIPITATION = aqueous("zinc_sulfide_precipitation", 273)
            .reactant(ElectricSubstances.ZINC_SULFATE, 1).reactant(ChemWorksSubstances.SODIUM_SULFIDE, 1)
            .product(LeadSilverSubstances.SPHALERITE, 1).product(SODIUM_SULFATE, 1).build();
    /** B4C + 6Cl2 → 4BCl3 + C：硼成气体走了，石墨留下。工业上在 2800 K 上下通氯；这里取管式炉够得着的温度。 */
    public static final Reaction GRAPHITE_PURIFICATION = Reaction.of("graphite_purification")
            .condition(new Reaction.Condition(1300, MAX, null))
            .reactant(BORON_CARBIDE, 1).reactant(FluidSubstances.CHLORINE, 6)
            .product(BORON_TRICHLORIDE, 4).product(ElectricSubstances.GRAPHITE, 1).build();

    /** 容器里的反应。提纯排在沉黄饼前面：先加了过氧化氢，铀就归它。 */
    public static final List<Reaction> AQUEOUS = List.of(PITCHBLENDE_LEACHING, CARNOTITE_LEACHING, YELLOWCAKE_DISSOLUTION,
            MANGANESE_DISSOLUTION, PEROXIDE_PRECIPITATION, YELLOWCAKE_PRECIPITATION, MANGANESE_COPRECIPITATION, RADIUM_METATHESIS,
            RADIUM_DISSOLUTION, ZINC_SULFIDE_PRECIPITATION);

    public static List<Reaction> all() {
        List<Reaction> all = new java.util.ArrayList<>(AQUEOUS);
        all.addAll(List.of(DIURANATE_CALCINATION, PEROXIDE_CALCINATION, TRIOXIDE_REDUCTION, METAL_REDUCTION, GRAPHITE_PURIFICATION));
        return all;
    }

    /** 一份料里有多少 mol 铀。 */
    public static double uraniumMol(Mixture mixture) {
        double mol = 0;
        for (var entry : mixture.asMap().entrySet()) mol += entry.getValue() * entry.getKey().formula().atoms().getOrDefault(Element.U, 0);
        return mol;
    }

    /** 罐里的二氧化铀还缺镁：再投进来的镁是料，不是引火的。 */
    public static boolean wantsMagnesium(Mixture charge) {
        return charge.amountOf(SynthesisSubstances.MAGNESIUM) < 2 * charge.amountOf(URANIUM_DIOXIDE) - 1e-6;
    }

    private Uranium() {}
}

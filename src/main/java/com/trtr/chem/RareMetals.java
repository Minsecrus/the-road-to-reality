package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.SynthesisSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.List;

/**
 * 稀有金属的物质和反应（docs/014 合金钢、docs/016）。
 *
 * <pre>
 * 黑钨矿湿法  热碱液溶出钨酸钠，加盐酸沉出黄色的钨酸，入窑烧成 WO3，管式炉通氢还原
 * 钼          辉钼矿焙烧成 MoO3，管式炉通氢还原成钼粉；MoO3 溶进氨水得钼酸铵，是验磷的试剂
 * 硒          铜矿里的硒跟着粗铜走，电解时落进阳极泥；焙烧成二氧化硒，收进水里，通二氧化硫沉出红硒
 * </pre>
 */
public final class RareMetals {
    private static final double NA = Double.NaN;
    private static final double MAX = Double.MAX_VALUE;

    private static Substance s(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    private static Reaction.Condition window(double min, double max) {
        return new Reaction.Condition(min, max, null);
    }

    // —— 钨 ——
    public static final Substance SODIUM_TUNGSTATE = s("sodium_tungstate", "Na2WO4", 969, NA, 0xf0f0ea, 4.18);
    public static final Substance TUNGSTIC_ACID = s("tungstic_acid", "H2WO4", NA, NA, 0xe8d040, 5.5);
    /** 碱液要烧热才溶得开黑钨矿。 */
    public static final double WOLFRAMITE_DIGESTION_K = 350;
    public static final double TUNGSTIC_CALCINATION_K = 600;

    /** FeWO4 + 2NaOH → Na2WO4 + FeO + H2O（铁沉在槽底，按 FeO 计）。锡石和石英不溶，留在底下。 */
    public static final Reaction WOLFRAMITE_DIGESTION = Reaction.of("wolframite_digestion").condition(window(WOLFRAMITE_DIGESTION_K, 373))
            .reactant(WOLFRAMITE, 1).reactant(SODIUM_HYDROXIDE, 2)
            .product(SODIUM_TUNGSTATE, 1).product(IronworksChemistry.WUSTITE, 1).product(WATER, 1).build();
    /** Na2WO4 + 2HCl → H2WO4 + 2NaCl。 */
    public static final Reaction TUNGSTIC_PRECIPITATION = Reaction.of("tungstic_precipitation").condition(window(273, 373))
            .reactant(SODIUM_TUNGSTATE, 1).reactant(HYDROCHLORIC_ACID, 2)
            .product(TUNGSTIC_ACID, 1).product(SODIUM_CHLORIDE, 2).build();
    /** H2WO4 → WO3 + H2O。 */
    public static final Reaction TUNGSTIC_CALCINATION = Reaction.of("tungstic_calcination").condition(window(TUNGSTIC_CALCINATION_K, MAX))
            .reactant(TUNGSTIC_ACID, 1).product(TUNGSTEN_TRIOXIDE, 1).product(WATER, 1).build();

    // —— 钼 ——
    public static final Substance MOLYBDENITE = s("molybdenite", "MoS2", NA, NA, 0x8a94a8, 4.8);
    public static final Substance MOLYBDENUM_TRIOXIDE = s("molybdenum_trioxide", "MoO3", 1068, 1428, 0xe6ecd4, 4.69);
    public static final Substance MOLYBDENUM = s("molybdenum", "Mo", 2896, 4912, 0xa8b0ba, 10.28);
    public static final Substance AMMONIUM_MOLYBDATE = s("ammonium_molybdate", "(NH4)2MoO4", NA, NA, 0xf2f4ee, 2.28);

    /** 2MoS2 + 7O2 → 2MoO3 + 4SO2。炉温再高，三氧化钼就升华跑掉。 */
    public static final Reaction MOLYBDENITE_ROASTING = Reaction.of("molybdenite_roasting").condition(window(800, 1400))
            .reactant(MOLYBDENITE, 2).reactant(OXYGEN, 7).product(MOLYBDENUM_TRIOXIDE, 2).product(SULFUR_DIOXIDE, 4).build();
    /** MoO3 + 3H2 → Mo + 3H2O。 */
    public static final Reaction MOLYBDENUM_REDUCTION = Reaction.of("molybdenum_reduction").condition(window(1100, MAX))
            .reactant(MOLYBDENUM_TRIOXIDE, 1).reactant(HYDROGEN, 3).product(MOLYBDENUM, 1).product(WATER, 3).build();
    /** MoO3 + 2NH3 + H2O → (NH4)2MoO4。 */
    public static final Reaction MOLYBDATE_FORMATION = Reaction.of("ammonium_molybdate_formation").condition(window(273, 373))
            .reactant(MOLYBDENUM_TRIOXIDE, 1).reactant(AMMONIA, 2).reactant(WATER, 1).product(AMMONIUM_MOLYBDATE, 1).build();

    // —— 硒 ——
    /** 硫化铜矿里替了硫的硒；熔在粗铜里，不溶于电解液，成阳极泥。 */
    public static final Substance COPPER_SELENIDE = s("copper_selenide", "Cu2Se", 1386, NA, 0x3c3a4a, 6.84);
    public static final Substance SELENIUM_DIOXIDE = s("selenium_dioxide", "SeO2", NA, 588, 0xf4f4f0, 3.95);
    public static final Substance SELENIUM = s("selenium", "Se", 494, 958, 0x9a3f38, 4.81);

    /** Cu2Se + 2O2 → 2CuO + SeO2（气）。 */
    public static final Reaction SELENIDE_ROASTING = Reaction.of("selenide_roasting").condition(window(700, MAX))
            .reactant(COPPER_SELENIDE, 1).reactant(OXYGEN, 2).product(COPPER_OXIDE, 2).product(SELENIUM_DIOXIDE, 1).build();
    /** SeO2 + 2SO2 + 2H2O → Se + 2H2SO4。 */
    public static final Reaction SELENIUM_PRECIPITATION = Reaction.of("selenium_precipitation").condition(window(273, 373))
            .reactant(SELENIUM_DIOXIDE, 1).reactant(SULFUR_DIOXIDE, 2).reactant(WATER, 2)
            .product(SELENIUM, 1).product(SULFURIC_ACID, 2).build();

    public static List<Reaction> all() {
        return List.of(SELENIDE_ROASTING, SELENIUM_PRECIPITATION, MOLYBDENITE_ROASTING, MOLYBDENUM_REDUCTION, MOLYBDATE_FORMATION, WOLFRAMITE_DIGESTION, TUNGSTIC_PRECIPITATION, TUNGSTIC_CALCINATION);
    }

    private RareMetals() {}
}

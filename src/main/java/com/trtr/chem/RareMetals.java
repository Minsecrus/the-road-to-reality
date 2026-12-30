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

    public static List<Reaction> all() {
        return List.of(WOLFRAMITE_DIGESTION, TUNGSTIC_PRECIPITATION, TUNGSTIC_CALCINATION);
    }

    private RareMetals() {}
}

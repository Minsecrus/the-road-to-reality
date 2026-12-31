package com.trtr.semiconductor;

import static com.trtr.chem.TRTRSubstances.defineIfAbsent;

import java.util.List;

import com.trtr.chem.Oils;
import com.trtr.chem.Solubility;
import com.trtr.chem.Substance;

/**
 * 半导体用到的物质。熔点、沸点、密度取自 CRC 手册。
 *
 * <p>氯化物（四氯化锗、三氯氢硅……）是不带水的液体：在 {@link Oils} 里登记成不溶于水的液体，溶解度记成无限，
 * 容器里没有水也不会把它当晶体析出来。它们一见水就水解，见 {@link SemiconductorReactions}。
 */
public final class SemiconductorSubstances {
    private static final double NA = Double.NaN;

    /**
     * 锗、铟、镓不自成矿，占着闪锌矿晶格里锌的位置。这里登记成闪锌矿的密度，破碎、重选、浮选一路跟着它走。
     */
    public static final Substance GERMANIUM_SULFIDE = defineIfAbsent("germanium_sulfide", "GeS2", NA, NA, 0x8a8070, 4.1);
    public static final Substance INDIUM_SULFIDE = defineIfAbsent("indium_sulfide", "In2S3", NA, NA, 0x9a5a3a, 4.1);
    public static final Substance GALLIUM_SULFIDE = defineIfAbsent("gallium_sulfide", "Ga2S3", NA, NA, 0xc8c090, 4.1);

    public static final Substance GERMANIUM_DIOXIDE = defineIfAbsent("germanium_dioxide", "GeO2", 1389, NA, 0xf4f4f0, 4.25);
    public static final Substance INDIUM_OXIDE = defineIfAbsent("indium_oxide", "In2O3", 2185, NA, 0xe0d890, 7.18);
    public static final Substance GALLIUM_OXIDE = defineIfAbsent("gallium_oxide", "Ga2O3", 2080, NA, 0xf0f0ec, 5.95);

    public static final Substance GERMANIUM = defineIfAbsent("germanium", "Ge", 1211, 3106, 0x9a9ea8, 5.323);
    public static final Substance SILICON = defineIfAbsent("silicon", "Si", 1687, 3538, 0x5a5f6a, 2.33);
    public static final Substance INDIUM = defineIfAbsent("indium", "In", 430, 2345, 0xd8dce4, 7.31);
    public static final Substance GALLIUM = defineIfAbsent("gallium", "Ga", 303, 2477, 0xc8d0dc, 5.91);

    public static final Substance GERMANIUM_TETRACHLORIDE = chloride("germanium_tetrachloride", "GeCl4", 222, 357, 1.88);
    public static final Substance TRICHLOROSILANE = chloride("trichlorosilane", "SiHCl3", 145, 305, 1.34);
    public static final Substance SILICON_TETRACHLORIDE = chloride("silicon_tetrachloride", "SiCl4", 204, 331, 1.48);
    public static final Substance ARSENIC_TRICHLORIDE = chloride("arsenic_trichloride", "AsCl3", 257, 403, 2.15);

    public static final Substance INDIUM_CHLORIDE = defineIfAbsent("indium_chloride", "InCl3", 856, NA, 0xf4f0e0, 3.46);
    public static final Substance GALLIUM_CHLORIDE = defineIfAbsent("gallium_chloride", "GaCl3", 351, NA, 0xf4f4f0, 2.47);
    public static final Substance ZINC_CHLORIDE = defineIfAbsent("zinc_chloride", "ZnCl2", 563, NA, 0xf4f4f4, 2.91);
    public static final Substance ALUMINUM_CHLORIDE = defineIfAbsent("aluminum_chloride", "AlCl3", NA, 453, 0xf0ecd0, 2.44);
    public static final Substance FLUOROSILICIC_ACID = defineIfAbsent("fluorosilicic_acid", "H2SiF6", NA, NA, 0xf0f4f0, 1.33);
    public static final Substance FLUOROGERMANIC_ACID = defineIfAbsent("fluorogermanic_acid", "H2GeF6", NA, NA, 0xf0f4f0, 1.5);
    public static final Substance BORIC_ACID = defineIfAbsent("boric_acid", "H3BO3", 444, NA, 0xf8f8f8, 1.44);

    private static Substance chloride(String id, String formula, double meltK, double boilK, double density) {
        return Oils.register(defineIfAbsent(id, formula, meltK, boilK, 0xe4ecec, density));
    }

    /** 溶解度，g/100 g 水，293 K 与 373 K。 */
    static void bootstrap() {
        double any = Double.POSITIVE_INFINITY;
        for (Substance liquid : List.of(GERMANIUM_TETRACHLORIDE, TRICHLOROSILANE, SILICON_TETRACHLORIDE, ARSENIC_TRICHLORIDE,
                FLUOROSILICIC_ACID, FLUOROGERMANIC_ACID)) {
            soluble(liquid, any, any);
        }
        soluble(INDIUM_CHLORIDE, 195, 370);
        soluble(GALLIUM_CHLORIDE, 180, 800);
        soluble(ZINC_CHLORIDE, 395, 615);
        soluble(ALUMINUM_CHLORIDE, 46, 49);
        soluble(BORIC_ACID, 4.7, 40);
    }

    private static void soluble(Substance substance, double cold, double hot) {
        if (!Solubility.isSoluble(substance)) Solubility.register(substance, cold, hot);
    }

    private SemiconductorSubstances() {}
}

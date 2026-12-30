package com.trtr.chem;

import java.util.List;

/** 后期化学补缺模块用到的物质（docs/016）。全部用 defineIfAbsent：别的模块先登记了同名物质就用它的。 */
public final class LateChemSubstances {
    private static final double NA = Double.NaN;

    public static final Substance PLATINUM = ElectricSubstances.PLATINUM;
    public static final Substance GOLD = ElectricSubstances.GOLD;
    public static final Substance NITRIC_OXIDE = ChemWorksSubstances.NITRIC_OXIDE;
    public static final Substance NITROGEN_DIOXIDE = shared("nitrogen_dioxide", "NO2", 262, 294, 0x9a5a2a, NA);
    /** 取 chemworks 的那一份：它的类初始化时登记了氯化铵的溶解度。 */
    public static final Substance AMMONIUM_CHLORIDE = ChemWorksSubstances.AMMONIUM_CHLORIDE;
    /** 氯铂酸：铂溶于热王水；橙红色，极易溶。 */
    public static final Substance CHLOROPLATINIC_ACID = shared("chloroplatinic_acid", "H2PtCl6", 333, NA, 0xd8742a, 2.43);
    /** 氯铂酸铵：黄色沉淀，几乎不溶于水；烧到 700 K 分解成海绵铂。 */
    public static final Substance AMMONIUM_CHLOROPLATINATE =
            shared("ammonium_chloroplatinate", "(NH4)2PtCl6", NA, NA, 0xe8cc3a, 3.07);

    // ---- M4e 补缺：碳化硅、过氧化氢（钡链）、液态空气（docs/014 其他、docs/016）
    public static final Substance BARITE = shared("barite", "BaSO4", 1853, NA, 0xeae6da, 4.5);
    public static final Substance BARIUM_SULFIDE = shared("barium_sulfide", "BaS", 2500, NA, 0x9a9486, 4.25);
    public static final Substance BARIUM_CARBONATE = shared("barium_carbonate", "BaCO3", 1633, NA, 0xe8e4da, 4.29);
    public static final Substance BARIUM_OXIDE = shared("barium_oxide", "BaO", 2190, NA, 0xd8d4c8, 5.72);
    public static final Substance BARIUM_PEROXIDE = shared("barium_peroxide", "BaO2", 723, 1073, 0xc8c4b4, 4.96);
    public static final Substance HYDROGEN_PEROXIDE = shared("hydrogen_peroxide", "H2O2", 273, 423, 0xd8e8ec, 1.45);
    public static final Substance SILICON_CARBIDE = shared("silicon_carbide", "SiC", 3100, NA, 0x3a3e46, 3.21);

    static {
        // g per 100 g of water at 293 K and 373 K. The chloroplatinate is left unregistered: it is the precipitate.
        if (!Solubility.isSoluble(CHLOROPLATINIC_ACID)) Solubility.register(CHLOROPLATINIC_ACID, 140, 140);
        // Same figures as the electric module's plating bath; whichever class loads first registers them.
        if (!Solubility.isSoluble(ElectricSubstances.CHLOROAURIC_ACID)) Solubility.register(ElectricSubstances.CHLOROAURIC_ACID, 350, 350);
        // The barium chain: the sulfide and the peroxide product dissolve, the carbonate and the sulfate do not.
        if (!Solubility.isSoluble(BARIUM_SULFIDE)) Solubility.register(BARIUM_SULFIDE, 8, 60);
        if (!Solubility.isSoluble(HYDROGEN_PEROXIDE)) Solubility.register(HYDROGEN_PEROXIDE, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        if (!Solubility.isSoluble(ChemWorksSubstances.SODIUM_SULFIDE)) Solubility.register(ChemWorksSubstances.SODIUM_SULFIDE, 19, 57);
    }

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    public static List<Substance> all() {
        return List.of(PLATINUM, GOLD, NITRIC_OXIDE, NITROGEN_DIOXIDE, AMMONIUM_CHLORIDE, CHLOROPLATINIC_ACID,
                AMMONIUM_CHLOROPLATINATE, BARITE, BARIUM_SULFIDE, BARIUM_CARBONATE, BARIUM_OXIDE, BARIUM_PEROXIDE,
                HYDROGEN_PEROXIDE, SILICON_CARBIDE);
    }

    private LateChemSubstances() {}
}

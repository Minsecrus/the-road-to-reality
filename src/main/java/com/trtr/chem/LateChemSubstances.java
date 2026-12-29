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

    static {
        // g per 100 g of water at 293 K and 373 K. The chloroplatinate is left unregistered: it is the precipitate.
        if (!Solubility.isSoluble(CHLOROPLATINIC_ACID)) Solubility.register(CHLOROPLATINIC_ACID, 140, 140);
        // Same figures as the electric module's plating bath; whichever class loads first registers them.
        if (!Solubility.isSoluble(ElectricSubstances.CHLOROAURIC_ACID)) Solubility.register(ElectricSubstances.CHLOROAURIC_ACID, 350, 350);
    }

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    public static List<Substance> all() {
        return List.of(PLATINUM, GOLD, NITRIC_OXIDE, NITROGEN_DIOXIDE, AMMONIUM_CHLORIDE, CHLOROPLATINIC_ACID,
                AMMONIUM_CHLOROPLATINATE);
    }

    private LateChemSubstances() {}
}

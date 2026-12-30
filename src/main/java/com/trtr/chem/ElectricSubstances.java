package com.trtr.chem;

import java.util.List;

/**
 * 电与电解模块用到的物质（docs/016）。全部用 defineIfAbsent：别的模块先登记了同名物质就用它的。
 */
public final class ElectricSubstances {
    private static final double NA = Double.NaN;

    public static final Substance ZINC = shared("zinc", "Zn", 693, 1180, 0x9cb4c8, 7.14);
    public static final Substance SILVER = shared("silver", "Ag", 1235, 2435, 0xe4e6ea, 10.49);
    public static final Substance GOLD = shared("gold", "Au", 1337, 3243, 0xf2c744, 19.3);
    public static final Substance PLATINUM = shared("platinum", "Pt", 2041, 4098, 0xd2cdbc, 21.45);
    public static final Substance NICKEL = shared("nickel", "Ni", 1728, 3003, 0xd0c294, 8.90);
    public static final Substance MERCURY = shared("mercury", "Hg", 234, 630, 0xc8ccd2, 13.53);
    public static final Substance ALUMINUM = shared("aluminum", "Al", 933, 2743, 0xdfe8f0, 2.70);
    public static final Substance MAGNESIUM = shared("magnesium", "Mg", 923, 1363, 0xb4bcae, 1.74);
    public static final Substance SODIUM = shared("sodium", "Na", 371, 1156, 0xe0d8bc, 0.97);
    public static final Substance CHROMIUM = shared("chromium", "Cr", 2180, 2944, 0xa4c8e8, 7.19);
    public static final Substance MANGANESE = shared("manganese", "Mn", 1519, 2334, 0xb89890, 7.21);
    public static final Substance PHOSPHORUS = shared("phosphorus", "P4", 317, 553, 0xf0e8b0, 1.82);
    public static final Substance GRAPHITE = shared("graphite", "C", 3800, 4300, 0x33363a, 2.26);

    public static final Substance ALUMINA = shared("alumina", "Al2O3", 2345, 3250, 0xf4f4f0, 3.95);
    public static final Substance CRYOLITE = shared("cryolite", "Na3AlF6", 1285, NA, 0xd2e6f2, 2.95);
    public static final Substance LEAD_DIOXIDE = shared("lead_dioxide", "PbO2", NA, 563, 0x4a3a30, 9.38);
    public static final Substance PYROLUSITE = shared("pyrolusite", "MnO2", NA, 808, 0x2b2b30, 5.03);
    public static final Substance CHROMITE = shared("chromite", "FeCr2O4", 2450, NA, 0x2a2a2e, 4.8);
    public static final Substance TRICALCIUM_PHOSPHATE = shared("tricalcium_phosphate", "Ca3(PO4)2", 1943, NA, 0xd8d0b8, 3.14);

    public static final Substance ZINC_SULFATE = shared("zinc_sulfate", "ZnSO4", NA, NA, 0xf2f2f2, 3.54);
    public static final Substance NICKEL_SULFATE = shared("nickel_sulfate", "NiSO4", NA, NA, 0x4fb58c, 3.68);
    public static final Substance SILVER_NITRATE = shared("silver_nitrate", "AgNO3", 485, 713, 0xf0f0f0, 4.35);
    public static final Substance CHLOROAURIC_ACID = shared("chloroauric_acid", "HAuCl4", NA, NA, 0xe0b040, 3.9);

    /** 镀银镜用的还原剂（糖水解得来）和它被氧化后的东西。 */
    public static final Substance GLUCOSE = shared("glucose", "C6H12O6", 419, NA, 0xf8f4e8, 1.54);
    public static final Substance GLUCONIC_ACID = shared("gluconic_acid", "C6H12O7", 404, NA, 0xf0ecdc, 1.23);

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    public static List<Substance> all() {
        return List.of(ZINC, SILVER, GOLD, PLATINUM, NICKEL, MERCURY, ALUMINUM, MAGNESIUM, SODIUM, CHROMIUM, MANGANESE,
                PHOSPHORUS, GRAPHITE, ALUMINA, CRYOLITE, LEAD_DIOXIDE, PYROLUSITE, CHROMITE, TRICALCIUM_PHOSPHATE,
                ZINC_SULFATE, NICKEL_SULFATE, SILVER_NITRATE, CHLOROAURIC_ACID, GLUCOSE, GLUCONIC_ACID);
    }

    private ElectricSubstances() {}
}

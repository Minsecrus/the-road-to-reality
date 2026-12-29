package com.trtr.chem;

import java.util.List;

/**
 * 铅银锌汞模块的物质（docs/016）。这些 id 多数也被地质、选矿、流体模块用到，
 * 一律 {@link TRTRSubstances#defineIfAbsent}：谁先加载谁登记，其余拿到同一个对象。
 */
public final class LeadSilverSubstances {
    private static final double NA = Double.NaN;

    public static final Substance LEAD = shared("lead", "Pb", 600, 2022, 0x6c7078, 11.34);
    /** 锌：沸点 1180 K，低于 ZnO 被碳还原的温度，所以还原出来就是蒸气。 */
    public static final Substance ZINC = shared("zinc", "Zn", 693, 1180, 0xb8c4cc, 7.14);
    public static final Substance SILVER = shared("silver", "Ag", 1235, 2435, 0xe4e6ea, 10.49);
    public static final Substance MERCURY = shared("mercury", "Hg", 234, 630, 0xc8ccd2, 13.53);
    public static final Substance SULFUR = shared("sulfur", "S", 388, 718, 0xe6d24a, 2.07);
    public static final Substance LITHARGE = shared("litharge", "PbO", 1161, 1750, 0xd9a03a, 9.53);
    public static final Substance ZINC_OXIDE = shared("zinc_oxide", "ZnO", 2248, NA, 0xf2f2ea, 5.61);
    public static final Substance GALENA = shared("galena", "PbS", 1391, NA, 0x6e7480, 7.6);
    public static final Substance SPHALERITE = shared("sphalerite", "ZnS", 1973, NA, 0x6b4a2c, 4.1);
    public static final Substance CINNABAR = shared("cinnabar", "HgS", NA, NA, 0xc0392b, 8.1);
    public static final Substance SMITHSONITE = shared("smithsonite", "ZnCO3", NA, NA, 0xbfd8c8, 4.4);
    public static final Substance PYRITE = shared("pyrite", "FeS2", NA, NA, 0xc9b458, 5.0);
    public static final Substance CHALCOPYRITE = shared("chalcopyrite", "CuFeS2", 1223, NA, 0xb9a23a, 4.2);
    public static final Substance FERROUS_SULFATE = shared("ferrous_sulfate", "FeSO4", NA, NA, 0x8fc9a0, 3.65);
    public static final Substance COPPER_SULFATE = shared("copper_sulfate", "CuSO4", NA, NA, 0x2a6fd6, 3.6);
    public static final Substance SULFURIC_ACID = shared("sulfuric_acid", "H2SO4", 283, 610, 0xd8d2a8, 1.83);
    public static final Substance SULFUR_TRIOXIDE = shared("sulfur_trioxide", "SO3", 290, 318, 0xf0f0f0, NA);
    /** 骨灰的主成分（016 混合物表：骨灰每份 Ca3(PO4)2 1、CaCO3 0.3）。 */
    public static final Substance TRICALCIUM_PHOSPHATE = shared("tricalcium_phosphate", "Ca3(PO4)2", 1943, NA, 0xd8d0b8, 3.14);
    /** β 黄铜：溶在铜里的锌。单独成一种物质，免得合金一过 1180 K 锌就按气体排走。 */
    public static final Substance BETA_BRASS = shared("beta_brass", "CuZn", 1153, NA, 0xd8b450, 8.4);

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    public static List<Substance> all() {
        return List.of(LEAD, ZINC, SILVER, MERCURY, SULFUR, LITHARGE, ZINC_OXIDE, GALENA, SPHALERITE, CINNABAR,
                SMITHSONITE, PYRITE, CHALCOPYRITE, FERROUS_SULFATE, COPPER_SULFATE, SULFURIC_ACID, SULFUR_TRIOXIDE,
                TRICALCIUM_PHOSPHATE, BETA_BRASS);
    }

    private LeadSilverSubstances() {}
}

package com.trtr.chem;

import java.util.List;

/**
 * 无机化工模块（M4b）的物质（docs/016）。与别的模块共用的 id 一律
 * {@link TRTRSubstances#defineIfAbsent}：谁先加载谁登记，其余拿到同一个对象。
 * 新增溶质的溶解度也在这里登记（docs/027「溶解度」的追加规则）。
 */
public final class ChemWorksSubstances {
    private static final double NA = Double.NaN;

    // —— 氮氧化物：铅室法的载体 ——
    public static final Substance NITRIC_OXIDE = shared("nitric_oxide", "NO", 109, 121, 0xc8ccd4, NA);
    /** 棕色，重于空气。 */
    public static final Substance NITROGEN_DIOXIDE = shared("nitrogen_dioxide", "NO2", 262, 294, 0x9c5a28, NA);

    // —— 盐饼与硝酸的中间盐 ——
    public static final Substance SODIUM_BISULFATE = shared("sodium_bisulfate", "NaHSO4", 588, NA, 0xf0ede4, 2.74);
    public static final Substance POTASSIUM_BISULFATE = shared("potassium_bisulfate", "KHSO4", 470, NA, 0xf0ede4, 2.24);

    // —— 索尔维与化肥 ——
    public static final Substance AMMONIUM_CHLORIDE = shared("ammonium_chloride", "NH4Cl", NA, 611, 0xf4f4f0, 1.52);
    public static final Substance AMMONIUM_SULFATE = shared("ammonium_sulfate", "(NH4)2SO4", NA, NA, 0xeef0f4, 1.77);
    public static final Substance MONOCALCIUM_PHOSPHATE = shared("monocalcium_phosphate", "Ca(H2PO4)2", NA, NA, 0xe8e4da, 2.22);

    // —— 路布兰 ——
    public static final Substance SODIUM_SULFIDE = shared("sodium_sulfide", "Na2S", 1449, NA, 0xb8a874, 1.86);
    public static final Substance CALCIUM_SULFIDE = shared("calcium_sulfide", "CaS", 2798, NA, 0xb0b09a, 2.59);
    /** 黑火药燃气里的硫化钾。 */
    public static final Substance POTASSIUM_SULFIDE = shared("potassium_sulfide", "K2S", 1113, NA, 0xb8a060, 1.74);

    // —— 氯与漂白 ——
    public static final Substance PYROLUSITE = shared("pyrolusite", "MnO2", NA, 808, 0x2b2b30, 5.03);
    public static final Substance MANGANESE_CHLORIDE = shared("manganese_chloride", "MnCl2", 927, NA, 0xf0c8d0, 2.98);
    public static final Substance CALCIUM_HYPOCHLORITE = shared("calcium_hypochlorite", "Ca(ClO)2", NA, 373, 0xf2f6f0, 2.35);

    // —— 催化剂 ——
    public static final Substance PLATINUM = shared("platinum", "Pt", 2041, 4098, 0xe2e4e8, 21.45);
    public static final Substance VANADIUM_PENTOXIDE = shared("vanadium_pentoxide", "V2O5", 963, 2023, 0xc8842a, 3.36);

    // —— 提钒 ——
    public static final Substance SODIUM_METAVANADATE = shared("sodium_metavanadate", "NaVO3", 903, NA, 0xe8dcae, 2.84);
    /** 偏钒酸铵：白色微黄的沉淀，几乎不溶于含铵盐的冷液（不登记溶解度）。 */
    public static final Substance AMMONIUM_METAVANADATE = shared("ammonium_metavanadate", "NH4VO3", NA, NA, 0xf2ecc8, 2.33);

    static {
        Solubility.register(SODIUM_METAVANADATE, 21, 40);
        // 盐饼、硝酸、索尔维、氯化锰的溶解度（g/100 g 水，293 K 与 373 K）。
        Solubility.register(SODIUM_BISULFATE, 28.5, 100);
        Solubility.register(POTASSIUM_BISULFATE, 49, 122);
        Solubility.register(AMMONIUM_CHLORIDE, 37, 77);
        Solubility.register(AMMONIUM_SULFATE, 76, 104);
        Solubility.register(MANGANESE_CHLORIDE, 73, 115);
    }

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    public static List<Substance> all() {
        return List.of(NITRIC_OXIDE, NITROGEN_DIOXIDE, SODIUM_BISULFATE, POTASSIUM_BISULFATE, AMMONIUM_CHLORIDE,
                AMMONIUM_SULFATE, MONOCALCIUM_PHOSPHATE, SODIUM_SULFIDE, CALCIUM_SULFIDE, POTASSIUM_SULFIDE,
                PYROLUSITE, MANGANESE_CHLORIDE, CALCIUM_HYPOCHLORITE, PLATINUM, VANADIUM_PENTOXIDE,
                SODIUM_METAVANADATE, AMMONIUM_METAVANADATE);
    }

    private ChemWorksSubstances() {}
}

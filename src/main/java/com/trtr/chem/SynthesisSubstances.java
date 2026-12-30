package com.trtr.chem;

import java.util.List;

/**
 * 合成与轻金属模块（docs/014 M4d）用到的物质，id 与数值取自 docs/016。
 * 全部用 {@link TRTRSubstances#defineIfAbsent}：别的模块先登记了就用它的。
 */
public final class SynthesisSubstances {
    private static final double NA = Double.NaN;

    // —— 气体 ——
    public static final Substance NITRIC_OXIDE = s("nitric_oxide", "NO", 109, 121, 0xd0d8e0, NA);
    public static final Substance NITROGEN_DIOXIDE = s("nitrogen_dioxide", "NO2", 262, 294, 0xa0522d, NA);
    /** 氟化氢：293 K 沸腾，按气体计；溶在水里是氢氟酸。 */
    public static final Substance HYDROFLUORIC_ACID = s("hydrofluoric_acid", "HF", 190, 293, 0xe6f0e0, NA);

    // —— 铝 ——
    public static final Substance GIBBSITE = s("gibbsite", "Al(OH)3", NA, NA, 0xd8b8a0, 2.42);
    public static final Substance ALUMINA = s("alumina", "Al2O3", 2345, 3250, 0xf4f4f0, 3.95);
    public static final Substance SODIUM_ALUMINATE = s("sodium_aluminate", "NaAlO2", 1923, NA, 0xeef0e8, 1.5);
    public static final Substance FLUORITE = s("fluorite", "CaF2", 1691, NA, 0xa58ad8, 3.18);
    public static final Substance CRYOLITE = s("cryolite", "Na3AlF6", 1285, NA, 0xd2e6f2, 2.95);
    public static final Substance ALUMINUM = s("aluminum", "Al", 933, 2743, 0xdfe8f0, 2.70);
    public static final Substance MAGNESIUM = s("magnesium", "Mg", 923, 1363, 0xb4bcae, 1.74);

    // —— 合金元素与它们的矿 ——
    public static final Substance CHROMIUM = s("chromium", "Cr", 2180, 2944, 0xa4c8e8, 7.19);
    public static final Substance MANGANESE = s("manganese", "Mn", 1519, 2334, 0xb89890, 7.21);
    public static final Substance NICKEL = s("nickel", "Ni", 1728, 3003, 0xd0c294, 8.90);
    public static final Substance TUNGSTEN = s("tungsten", "W", 3695, 6203, 0x70747c, 19.25);
    public static final Substance VANADIUM = s("vanadium", "V", 2183, 3680, 0x8c9cb4, 6.11);
    public static final Substance SILICON = s("silicon", "Si", 1687, 3538, 0x5a6068, 2.33);
    public static final Substance PLATINUM = s("platinum", "Pt", 2041, 4098, 0xd2cdbc, 21.45);
    public static final Substance SULFUR = s("sulfur", "S", 388, 718, 0xe6d24a, 2.07);
    public static final Substance CHROMIA = s("chromia", "Cr2O3", 2708, NA, 0x4f8f50, 5.22);
    public static final Substance PYROLUSITE = s("pyrolusite", "MnO2", NA, 808, 0x2b2b30, 5.03);
    public static final Substance VANADIUM_PENTOXIDE = s("vanadium_pentoxide", "V2O5", 963, 2023, 0xc8842a, 3.36);
    public static final Substance TUNGSTEN_TRIOXIDE = s("tungsten_trioxide", "WO3", 1746, NA, 0xd8d040, 7.16);
    public static final Substance CHROMITE = s("chromite", "FeCr2O4", 2450, NA, 0x2a2a2e, 4.8);
    public static final Substance WOLFRAMITE = s("wolframite", "FeWO4", NA, NA, 0x3a3030, 7.4);

    // —— 氮肥 ——
    public static final Substance AMMONIUM_SULFATE = s("ammonium_sulfate", "(NH4)2SO4", NA, NA, 0xf0f0ec, 1.77);
    public static final Substance AMMONIUM_NITRATE = s("ammonium_nitrate", "NH4NO3", 443, NA, 0xf6f6f6, 1.72);

    private static Substance s(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, color, density);
    }

    private static boolean solubilityDone;

    /** 触发加载并登记溶解度（g/100 g 水，293 K 与 373 K）。可重复调用。 */
    public static synchronized List<Substance> all() {
        if (!solubilityDone) {
            solubilityDone = true;
            // 铝酸钠只在碱液里稳定；这里按易溶计，析出由 bayer_precipitation 负责
            Solubility.register(SODIUM_ALUMINATE, 80, 120);
            // 氢氟酸与水混溶
            Solubility.register(HYDROFLUORIC_ACID, 400, 400);
            Solubility.register(AMMONIUM_SULFATE, 75, 103);
            Solubility.register(AMMONIUM_NITRATE, 192, 871, true);
        }
        return List.of(NITRIC_OXIDE, NITROGEN_DIOXIDE, HYDROFLUORIC_ACID, GIBBSITE, ALUMINA, SODIUM_ALUMINATE, FLUORITE,
                CRYOLITE, ALUMINUM, MAGNESIUM, CHROMIUM, MANGANESE, NICKEL, TUNGSTEN, VANADIUM, SILICON, PLATINUM, SULFUR,
                CHROMIA, PYROLUSITE, VANADIUM_PENTOXIDE, TUNGSTEN_TRIOXIDE, CHROMITE, WOLFRAMITE, AMMONIUM_SULFATE, AMMONIUM_NITRATE);
    }

    private SynthesisSubstances() {}
}

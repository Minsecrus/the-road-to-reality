package com.trtr.chem;

import java.util.List;

/**
 * 煤焦油化学的物质（docs/038）。高温炼焦的焦油取六种代表讲清楚：苯、甲苯、酚、萘、杂酚油、蒽，
 * 釜底是沥青（ironworks 的 coal_tar 就是它）。熔沸点、密度为手册值；杂酚油是 230～270 ℃ 的整段馏分，
 * 取甲基萘 C11H10 代表，倾点 253 K 是为玩法选的（真实杂酚油在常温是流动的液体）。
 * 燃料的低热值 J/mol 为手册值。
 */
public final class OrganicSubstances {
    private static final double NA = Double.NaN;

    // ---- 焦油的馏分（全部按 Oils 登记：不溶于水，静置分层）
    public static final Substance BENZENE = Oils.register(s("benzene", "C6H6", 279, 353, 0xf2eeda, 0.876), 3.136e6);
    public static final Substance TOLUENE = Oils.register(s("toluene", "C7H8", 178, 384, 0xf0ecd6, 0.867), 3.734e6);
    /** 石炭酸。微溶于水（Solubility 8.3/50），碱洗就是靠这一点把它从油里拿出来。 */
    public static final Substance PHENOL = Oils.register(s("phenol", "C6H6O", 314, 455, 0xf6ecdf, 1.07));
    public static final Substance NAPHTHALENE = Oils.register(s("naphthalene", "C10H8", 353, 491, 0xf6f6ee, 1.145), 4.98e6);
    public static final Substance CREOSOTE = Oils.register(s("creosote_oil", "C11H10", 253, 505, 0x6b4a26, 1.05), 5.2e6);
    public static final Substance ANTHRACENE = Oils.register(s("anthracene", "C14H10", 489, 613, 0xf0eadc, 1.28));

    // ---- 木干馏与电木
    /** 木精。与水混溶（Solubility 无穷），所以不是油；沸点 338 K，比水先蒸出来。 */
    public static final Substance METHANOL = s("methanol", "CH4O", 175, 338, 0xeef2f4, 0.792);
    /** 常温是气体，极易溶于水（福尔马林）。 */
    public static final Substance FORMALDEHYDE = s("formaldehyde", "CH2O", 181, 254, 0xf0f4f4, NA);
    /** 线型酚醛（novolak）：热了会软、会熔的中间体。热压固化后才是不熔的电木。 */
    public static final Substance PHENOLIC_RESIN = Oils.register(s("phenolic_resin", "C7H6O", 350, NA, 0xa8743c, 1.25));

    // ---- 苯 → 苯胺 → 染料
    public static final Substance NITROBENZENE = Oils.register(s("nitrobenzene", "C6H5NO2", 279, 484, 0xc8b43c, 1.20));
    public static final Substance ANILINE = Oils.register(s("aniline", "C6H7N", 267, 457, 0x8a6a4a, 1.02));
    /** 苯胺紫（1856，珀金）：取母体 pseudo-mauveine C24H20N4 记账。 */
    public static final Substance MAUVEINE = s("mauveine", "C24H20N4", NA, NA, 0x7c2f84, 1.30);

    // ---- 蒽（或萘经苯酐）→ 茜素
    public static final Substance ANTHRAQUINONE = s("anthraquinone", "C14H8O2", 559, 650, 0xf0e8c8, 1.43);
    /** 茜素（1869，格雷贝与利伯曼）：茜草根里的红，第一种人工合成的天然染料。 */
    public static final Substance ALIZARIN = s("alizarin", "C14H8O4", 562, NA, 0xc23c2a, 1.54);
    public static final Substance PHTHALIC_ANHYDRIDE = s("phthalic_anhydride", "C8H4O3", 404, 568, 0xf4f2e8, 1.53);

    // ---- 酚 → 水杨酸（Kolbe-Schmitt，1874）
    public static final Substance SODIUM_PHENOLATE = s("sodium_phenolate", "C6H5NaO", 658, NA, 0xf0ead8, 1.30);
    public static final Substance SODIUM_SALICYLATE = s("sodium_salicylate", "C7H5NaO3", NA, NA, 0xf4f0e4, 1.80);
    public static final Substance SALICYLIC_ACID = s("salicylic_acid", "C7H6O3", 432, NA, 0xf8f6f0, 1.44);

    /** 染料氧化这一步的铬渣：硫酸铬。鞣革用的碱式盐（chemworks）另有登记。 */
    public static final Substance CHROMIUM_SULFATE = s("chromium_sulfate", "Cr2(SO4)3", NA, NA, 0x3c7a4a, 3.10);
    /** chemworks 铬盐一章的铬酸钠：同一常数再 defineIfAbsent 一次，免得 chem 层去碰 chemworks 的类。 */
    public static final Substance SODIUM_CHROMATE = s("sodium_chromate", "Na2CrO4", 1065, NA, 0xf0d020, 2.70);

    private static Substance s(String id, String formula, double meltK, double boilK, int colour, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, colour, density);
    }

    /** 溶解度（g/100 g 水，冷/热，手册值）和沥青的油性。模块 init 时调用一次。 */
    public static void bootstrap() {
        // 沥青也是油：在热甑里化开、随油走；凝固点以下沉底，刮出来还是煤沥青（ironworks）。
        Oils.register(IronworksChemistry.COAL_TAR);
        Solubility.register(PHENOL, 8.3, 50);
        // 二氧化碳的那一点溶解度：酚钠液里通它顶出酚（springing）靠这个。
        Solubility.register(TRTRSubstances.CARBON_DIOXIDE, 0.33, 0.06);
        Solubility.register(METHANOL, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        Solubility.register(FORMALDEHYDE, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        Solubility.register(SODIUM_PHENOLATE, 80, 120);
        Solubility.register(SODIUM_SALICYLATE, 100, 125);
        Solubility.register(SALICYLIC_ACID, 0.2, 6.7);
        Solubility.register(CHROMIUM_SULFATE, 60, 120);
    }

    public static List<Substance> all() {
        return List.of(BENZENE, TOLUENE, PHENOL, NAPHTHALENE, CREOSOTE, ANTHRACENE, METHANOL, FORMALDEHYDE,
                PHENOLIC_RESIN, NITROBENZENE, ANILINE, MAUVEINE, ANTHRAQUINONE, ALIZARIN, PHTHALIC_ANHYDRIDE,
                SODIUM_PHENOLATE, SODIUM_SALICYLATE, SALICYLIC_ACID, CHROMIUM_SULFATE);
    }

    private OrganicSubstances() {}
}

package com.trtr.chem;

import java.util.List;

/**
 * 药的物质（docs/050）。熔沸点、密度为手册值；溶解度 g/100 g 水（冷/热）同样取手册值，
 * 个别为了让一条链在同一只缸里走完而放宽的，各自注明。
 *
 * <p>三条链各自的起点都已在模组里：水杨酸（{@link OrganicSubstances#SALICYLIC_ACID}，酚经 Kolbe-Schmitt）、
 * 苯胺（{@link OrganicSubstances#ANILINE}，硝基苯经贝尚还原）、面粉里的淀粉。
 */
public final class PharmaSubstances {
    private static final double NA = Double.NaN;

    // ---- 乙酸一系（木干馏的木醋液 → 乙酸酐）
    /** 醋酸。冰点 16.6 ℃：冷库里真会冻成冰醋酸。与水混溶。 */
    public static final Substance ACETIC_ACID = s("acetic_acid", "C2H4O2", 290, 391, 0xf4f2e4, 1.049);
    /** 乙烯酮：醋酸在 700 ℃ 以上裂解出来的气体，剧毒，见醋酸就成酐。 */
    public static final Substance KETENE = s("ketene", "C2H2O", 122, 217, 0xe4eee8, NA);
    /** 乙酸酐：乙酰化的试剂。遇水慢慢水解回醋酸，这一步从简（docs/050）。 */
    public static final Substance ACETIC_ANHYDRIDE = s("acetic_anhydride", "C4H6O3", 200, 413, 0xf2eee0, 1.082);

    // ---- 阿司匹林（1897，拜耳）
    /** 乙酰水杨酸。 */
    public static final Substance ASPIRIN = s("aspirin", "C9H8O4", 408, NA, 0xfbfbf7, 1.40);

    // ---- 磺胺（1935，拜耳的百浪多息拆出来的那一半）
    /** 乙酰苯胺：1886 年当退热冰卖过，这里只当中间体。 */
    public static final Substance ACETANILIDE = s("acetanilide", "C8H9NO", 387, 577, 0xf6f4ee, 1.219);
    /** 氯磺酸：干氯化氢通进发烟硫酸做出来的。见水就炸着水解，所以凡是用它的缸都得是干的。 */
    public static final Substance CHLOROSULFONIC_ACID = s("chlorosulfonic_acid", "HSO3Cl", 193, 424, 0xece8d0, 1.753);
    /** 对乙酰氨基苯磺酰氯：真实的它不溶于水、遇水慢慢水解；这里按可溶登记，好让磺化、胺化、水解在同一只缸里
     *  接着走（工业上也是粗品不分离直接氨解）。溶解度为玩法选的。密度为估计值。 */
    public static final Substance ACETSULFANILYL_CHLORIDE = s("acetsulfanilyl_chloride", "C8H8ClNO3S", 422, NA, 0xf0ece0, 1.5);
    /** 对乙酰氨基苯磺酰胺：氨解出来的粗品，水解掉乙酰基才是药。密度为估计值。 */
    public static final Substance ACETSULFANILAMIDE = s("acetsulfanilamide", "C8H10N2O3S", 492, NA, 0xf6f4ec, 1.4);
    /** 磺胺（对氨基苯磺酰胺）。 */
    public static final Substance SULFANILAMIDE = s("sulfanilamide", "C6H8N2O2S", 438, NA, 0xfaf8f4, 1.08);

    // ---- 青霉素（1928 发现，1942 量产）
    /** 面粉里的淀粉：按葡萄糖残基记账。不熔，烧到 570 K 以上炭化。 */
    public static final Substance STARCH = s("starch", "C6H10O5", NA, NA, 0xf6f2e6, 1.5);
    /** 青霉素 G（苄青霉素）的游离酸。不熔，受热即坏：这就是它非冷不可的原因。 */
    public static final Substance PENICILLIN = s("penicillin", "C16H18N2O4S", NA, NA, 0xf2eecc, 1.41);
    /** 青霉噻唑酸：β-内酰胺环开了的青霉素，一点药效也没有。 */
    public static final Substance PENICILLOIC_ACID = s("penicilloic_acid", "C16H20N2O5S", NA, NA, 0xe8e2cc, 1.4);

    private static Substance s(String id, String formula, double meltK, double boilK, int colour, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, colour, density);
    }

    /** 溶解度（g/100 g 水，293 K / 373 K）。模块 init 时调用一次。 */
    public static void bootstrap() {
        Solubility.register(ACETIC_ACID, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        // 乙酸酐遇水水解，这里按"溶得下"记，数为玩法选的；乙烯酮按气体收进吸收塔的量记。
        Solubility.register(ACETIC_ANHYDRIDE, 12, 12);
        Solubility.register(KETENE, 20, 4);
        Solubility.register(ASPIRIN, 0.3, 1.0);
        Solubility.register(ACETANILIDE, 0.56, 5.0);
        // 氯磺酸和硫酸一样当混溶记（干缸里才留得住；碰上水按反应水解掉）。
        Solubility.register(CHLOROSULFONIC_ACID, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        Solubility.register(ACETSULFANILYL_CHLORIDE, 20, 40);
        Solubility.register(ACETSULFANILAMIDE, 2, 25);
        Solubility.register(SULFANILAMIDE, 0.75, 10);
        // 淀粉是糊，不是真溶液；按可溶记账，好让发酵罐按摩尔算料（为玩法选的）。
        Solubility.register(STARCH, 20, 40);
        Solubility.register(PENICILLIN, 0.5, 5.0);
        Solubility.register(PENICILLOIC_ACID, 20, 40);
    }

    public static List<Substance> all() {
        return List.of(ACETIC_ACID, KETENE, ACETIC_ANHYDRIDE, ASPIRIN, ACETANILIDE, CHLOROSULFONIC_ACID,
                ACETSULFANILYL_CHLORIDE, ACETSULFANILAMIDE, SULFANILAMIDE, STARCH, PENICILLIN, PENICILLOIC_ACID);
    }

    private PharmaSubstances() {}
}

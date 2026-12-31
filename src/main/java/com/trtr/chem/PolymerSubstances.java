package com.trtr.chem;

/**
 * 橡胶与塑料的物质（docs/046）。高分子按单体单元计 mol：一份"polyethylene"是一个 C2H4 链节，
 * 聚合反应 1 单体 → 1 链节，原子自然守恒，成分组件照常记账。熔点、沸点、密度为手册值；
 * 不熔化只分解的（橡胶、PVC）把开始分解的温度当熔点用，注明。
 */
public final class PolymerSubstances {
    private static final double NA = Double.NaN;

    // —— 天然橡胶。顺式聚异戊二烯链节 C5H8（68.1 g/mol），密度 0.92。
    /** 胶乳里的橡胶：悬在水里的胶体微粒，稳定不沉，当可溶处理（Solubility 里登记，数为玩法选的）。 */
    public static final Substance LATEX_RUBBER =
            TRTRSubstances.defineIfAbsent("latex_rubber", "C5H8", 453, NA, 0xf2efe2, 0.92);
    /** 凝固的生胶：不溶，沉淀刮出成件。约 470 K 开始分解，当熔点用。 */
    public static final Substance NATURAL_RUBBER =
            TRTRSubstances.defineIfAbsent("natural_rubber", "C5H8", 453, NA, 0xb08d57, 0.92);

    // —— 合成橡胶。丁钠橡胶（Buna，1929）：丁二烯在金属钠上聚合。链节 C4H6（54.1 g/mol）。
    public static final Substance POLYBUTADIENE =
            TRTRSubstances.defineIfAbsent("polybutadiene", "C4H6", 453, NA, 0x3c3c44, 0.91);

    // —— 丁苯橡胶（GR-S，乳液法量产 1942）。链段按配方记：6 丁二烯 + 1 苯乙烯 = C32H44（428.7 g/mol），
    // 苯乙烯质量分数 24.3%，正是胎面胶的 23.5/76.5 配方。和天然胶一样只分解不熔，分解起点当熔点。
    public static final Substance SBR =
            TRTRSubstances.defineIfAbsent("sbr", "C32H44", 453, NA, 0x46464e, 0.94);
    /** 苯乙烯：熔 243 K 沸 418 K，密度 0.906，LHV 4.219 MJ/mol（CRC/NIST）。蒸气发甜，高浓度麻醉（见 GasRules）。 */
    public static final Substance STYRENE = Oils.register(
            TRTRSubstances.defineIfAbsent("styrene", "C8H8", 243, 418, 0xf0ead2, 0.906), 4.219e6);

    // —— 聚乙烯（ICI 1933–1939）。链节 C2H4；LDPE 熔 378～388 K（手册），取 383。
    public static final Substance POLYETHYLENE =
            TRTRSubstances.defineIfAbsent("polyethylene", "C2H4", 383, NA, 0xe9ece6, 0.92);
    /** 低压（高密度）聚乙烯（Phillips 1951）：链节同 C2H4，链直所以结晶多——熔 403～413 K（手册）取 408，密度 0.95。 */
    public static final Substance HDPE =
            TRTRSubstances.defineIfAbsent("hdpe", "C2H4", 408, NA, 0xf2f4ee, 0.95);

    // —— 聚氯乙烯。氯乙烯 CH2=CHCl：熔 119 K，沸 260 K（CRC）；吸入有害，高浓度麻醉，致癌。
    public static final Substance VINYL_CHLORIDE =
            TRTRSubstances.defineIfAbsent("vinyl_chloride", "C2H3Cl", 119, 260, 0xe4ecf0, NA);
    /** PVC 链节。不熔化：约 480 K 起分解放出氯化氢，当熔点用；密度 1.4。 */
    public static final Substance PVC =
            TRTRSubstances.defineIfAbsent("pvc", "C2H3Cl", 480, NA, 0xd9d5c6, 1.40);

    // —— 聚四氟乙烯（Plunkett 1938）。路线：萤石 → HF（已有）→ 氯仿 → 一氯二氟甲烷 → 四氟乙烯。
    /** 氯仿：甲烷热氯化而来。比水重，沉在水下（登记为油）。熔 209.5 K 沸 334.3 K，密度 1.489（CRC）。 */
    public static final Substance CHLOROFORM = Oils.register(
            TRTRSubstances.defineIfAbsent("chloroform", "CHCl3", 210, 334, 0xdfe8ec, 1.489));
    /** 一氯二氟甲烷（R-22）：熔 97 K 沸 232 K（CRC）。 */
    public static final Substance CHLORODIFLUOROMETHANE =
            TRTRSubstances.defineIfAbsent("chlorodifluoromethane", "CHClF2", 97, 232, 0xdef0ec, NA);
    /** 四氟乙烯：熔 131 K 沸 197 K（CRC）。无初始剂也会自聚——Plunkett 的钢瓶就是这样堵死的。 */
    public static final Substance TETRAFLUOROETHYLENE =
            TRTRSubstances.defineIfAbsent("tetrafluoroethylene", "C2F4", 131, 197, 0xd8ecec, NA);
    /** PTFE 链节：熔 600 K（327 ℃，手册），密度 2.2。什么都蚀不动它，氢氟酸也不行。 */
    public static final Substance PTFE =
            TRTRSubstances.defineIfAbsent("ptfe", "C2F4", 600, NA, 0xf4f6f8, 2.20);

    /** 乙炔：与矿灯模块（MineGearChemistry）同一登记，谁先到谁定义。 */
    public static final Substance ACETYLENE =
            TRTRSubstances.defineIfAbsent("acetylene", "C2H2", 192, 189, 0xf0f0f0, 0.0011);

    // —— 催化剂。氯化汞（升汞）：熔 549 K 沸 577 K，密度 5.43（CRC）；电石法氯乙烯的触媒。
    public static final Substance MERCURIC_CHLORIDE =
            TRTRSubstances.defineIfAbsent("mercuric_chloride", "HgCl2", 549, 577, 0xe8e8ee, 5.43);
    /** 无水氯化铝：Friedel–Crafts 烷基化的触媒。453 K 升华，加压下熔 466 K（CRC），密度 2.48；留在料舟里按熔点记。 */
    public static final Substance ALUMINUM_CHLORIDE =
            TRTRSubstances.defineIfAbsent("aluminum_chloride", "AlCl3", 466, NA, 0xf0ecda, 2.48);

    public static void bootstrap() {
        // 胶乳是稳定的胶体：按"可溶"记在溶质里，直到酸把它凝出来。数是胶体的替身，为玩法选的。
        Solubility.register(LATEX_RUBBER, 60, 60);
    }

    private PolymerSubstances() {}
}

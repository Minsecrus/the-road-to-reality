package com.trtr.chem;

import java.util.List;

import static com.trtr.chem.OrganicSubstances.ALIZARIN;
import static com.trtr.chem.OrganicSubstances.ANILINE;
import static com.trtr.chem.OrganicSubstances.ANTHRACENE;
import static com.trtr.chem.OrganicSubstances.ANTHRAQUINONE;
import static com.trtr.chem.OrganicSubstances.BENZENE;
import static com.trtr.chem.OrganicSubstances.FORMALDEHYDE;
import static com.trtr.chem.OrganicSubstances.MAUVEINE;
import static com.trtr.chem.OrganicSubstances.METHANOL;
import static com.trtr.chem.OrganicSubstances.NITROBENZENE;
import static com.trtr.chem.OrganicSubstances.PHENOL;
import static com.trtr.chem.OrganicSubstances.PHENOLIC_RESIN;
import static com.trtr.chem.OrganicSubstances.PHTHALIC_ANHYDRIDE;
import static com.trtr.chem.OrganicSubstances.NAPHTHALENE;
import static com.trtr.chem.OrganicSubstances.SALICYLIC_ACID;
import static com.trtr.chem.OrganicSubstances.SODIUM_PHENOLATE;
import static com.trtr.chem.OrganicSubstances.SODIUM_SALICYLATE;
import static com.trtr.chem.OrganicSubstances.CHROMIUM_SULFATE;

/**
 * 煤焦油化学的反应（docs/038）。条件照本模组别处的写法：计量比 + 温度窗口 + 催化剂；
 * 窗口取各反应工业化时的操作温度（来源见各条注释）。氧化剂用本模组已有的铬酸钠（chemworks 铬盐一章）。
 */
public final class OrganicReactions {
    private static Reaction.Condition at(double minK, double maxK) {
        return new Reaction.Condition(minK, maxK, null);
    }

    private static Reaction.Condition at(double minK, double maxK, Substance catalyst) {
        return new Reaction.Condition(minK, maxK, catalyst);
    }

    // ---- 苯 → 硝基苯 → 苯胺 → 苯胺紫（珀金，1856）

    /** 混酸硝化，保持在 60 ℃ 以下（放热，过热就直奔二硝基苯）。硫酸是催化剂（脱水剂），不消耗。 */
    public static final Reaction NITRATION = Reaction.of("benzene_nitration")
            .reactant(BENZENE, 1).reactant(FluidSubstances.NITRIC_ACID, 1)
            .product(NITROBENZENE, 1).product(TRTRSubstances.WATER, 1)
            .condition(at(283, 333, FluidSubstances.SULFURIC_ACID)).build();

    /** 贝尚还原（1854）：铁屑和一点盐酸，回流的温度。4 C6H5NO2 + 9 Fe + 4 H2O → 4 C6H7N + 3 Fe3O4。 */
    public static final Reaction BECHAMP = Reaction.of("bechamp_reduction")
            .reactant(NITROBENZENE, 4).reactant(TRTRSubstances.IRON, 9).reactant(TRTRSubstances.WATER, 4)
            .product(ANILINE, 4).product(TRTRSubstances.MAGNETITE, 3)
            .condition(at(340, 373, FluidSubstances.HYDROCHLORIC_ACID)).build();

    /** 珀金的氧化（1856）：苯胺冷着用铬酸盐氧化。按 pseudo-mauveine C24H20N4 配平；铬渣是硫酸铬。 */
    public static final Reaction MAUVEINE_OXIDATION = Reaction.of("mauveine_oxidation")
            .reactant(ANILINE, 12).reactant(OrganicSubstances.SODIUM_CHROMATE, 8)
            .reactant(FluidSubstances.SULFURIC_ACID, 20)
            .product(MAUVEINE, 3).product(CHROMIUM_SULFATE, 4)
            .product(FluidSubstances.SODIUM_SULFATE, 8).product(TRTRSubstances.WATER, 32)
            .condition(at(278, 310)).build();

    // ---- 酚：碱洗、二氧化碳顶出、Kolbe-Schmitt、电木

    /** 碱洗：焦油酸是酸，碱液把它从油里拿出来成酚钠。 */
    public static final Reaction PHENOL_CAUSTIC = Reaction.of("phenol_caustic")
            .reactant(PHENOL, 1).reactant(FluidSubstances.SODIUM_HYDROXIDE, 1)
            .product(SODIUM_PHENOLATE, 1).product(TRTRSubstances.WATER, 1)
            .condition(at(273, 373)).build();

    /** 比酚更弱的酸顶不出它，碳酸正好够：通二氧化碳，酚游离出来。 */
    public static final Reaction PHENOL_SPRINGING = Reaction.of("phenolate_springing")
            .reactant(SODIUM_PHENOLATE, 1).reactant(TRTRSubstances.CARBON_DIOXIDE, 1).reactant(TRTRSubstances.WATER, 1)
            .product(PHENOL, 1).product(FluidSubstances.SODIUM_BICARBONATE, 1)
            .condition(at(273, 373)).build();

    /** Kolbe-Schmitt（1874）：干酚钠通二氧化碳，390～440 K（工业 120～160 ℃ 加压；压力这一级从简）。 */
    public static final Reaction KOLBE_SCHMITT = Reaction.of("kolbe_schmitt")
            .reactant(SODIUM_PHENOLATE, 1).reactant(TRTRSubstances.CARBON_DIOXIDE, 1)
            .product(SODIUM_SALICYLATE, 1)
            .condition(at(390, 440)).build();

    /** 水杨酸钠加硫酸游离出水杨酸。 */
    public static final Reaction SALICYLIC = Reaction.of("salicylate_acidification")
            .reactant(SODIUM_SALICYLATE, 2).reactant(FluidSubstances.SULFURIC_ACID, 1)
            .product(SALICYLIC_ACID, 2).product(FluidSubstances.SODIUM_SULFATE, 1)
            .condition(at(273, 373)).build();

    /** 酚醛缩合（贝克兰，1907）：酸催化出线型树脂，还会熔；热压固化才是电木。 */
    public static final Reaction NOVOLAK = Reaction.of("bakelite_condensation")
            .reactant(PHENOL, 1).reactant(FORMALDEHYDE, 1)
            .product(PHENOLIC_RESIN, 1).product(TRTRSubstances.WATER, 1)
            .condition(at(330, 373, FluidSubstances.HYDROCHLORIC_ACID)).build();

    // ---- 甲醇 → 甲醛（银网，1890 年代的工业做法）

    /** 甲醇蒸气带空气过银网：氧化脱氢。银是催化剂。 */
    public static final Reaction FORMOX = Reaction.of("methanol_oxidation")
            .reactant(METHANOL, 2).reactant(TRTRSubstances.OXYGEN, 1)
            .product(FORMALDEHYDE, 2).product(TRTRSubstances.WATER, 2)
            .condition(at(800, 950, ElectricSubstances.SILVER)).build();

    // ---- 蒽（或萘经苯酐）→ 蒽醌 → 茜素（格雷贝与利伯曼 1869，工业化 1871）

    /** 铬酸氧化蒽成蒽醌：BASF 最初的工业做法。 */
    public static final Reaction ANTHRAQUINONE_OXIDATION = Reaction.of("anthraquinone_oxidation")
            .reactant(ANTHRACENE, 1).reactant(OrganicSubstances.SODIUM_CHROMATE, 2)
            .reactant(FluidSubstances.SULFURIC_ACID, 5)
            .product(ANTHRAQUINONE, 1).product(CHROMIUM_SULFATE, 1)
            .product(FluidSubstances.SODIUM_SULFATE, 2).product(TRTRSubstances.WATER, 6)
            .condition(at(330, 373)).build();

    /** 碱熔氧化成茜素：磺化、碱熔、氧化并作一步记总账（C14H8O2 + O2 → C14H8O4），烧碱是熔剂。 */
    public static final Reaction ALIZARIN_FUSION = Reaction.of("alizarin_fusion")
            .reactant(ANTHRAQUINONE, 1).reactant(TRTRSubstances.OXYGEN, 1)
            .product(ALIZARIN, 1)
            .condition(at(450, 550, FluidSubstances.SODIUM_HYDROXIDE)).build();

    /** 萘带空气过五氧化二钒（1916 年代的接触氧化）：蒽缺的时候苯酐补上蒽醌的来路。 */
    public static final Reaction PHTHALIC_OXIDATION = Reaction.of("phthalic_oxidation")
            .reactant(NAPHTHALENE, 2).reactant(TRTRSubstances.OXYGEN, 9)
            .product(PHTHALIC_ANHYDRIDE, 2).product(TRTRSubstances.CARBON_DIOXIDE, 4).product(TRTRSubstances.WATER, 4)
            .condition(at(600, 700, ChemWorksSubstances.VANADIUM_PENTOXIDE)).build();

    /** 苯酐与苯缩合成蒽醌（代 AlCl3 的那一步，总账记在硫酸名下）。 */
    public static final Reaction ANTHRAQUINONE_FROM_PHTHALIC = Reaction.of("anthraquinone_from_phthalic")
            .reactant(PHTHALIC_ANHYDRIDE, 1).reactant(BENZENE, 1)
            .product(ANTHRAQUINONE, 1).product(TRTRSubstances.WATER, 1)
            .condition(at(300, 350, FluidSubstances.SULFURIC_ACID)).build();

    /** 容器里走的反应（FluidReactions.append）；炉里走的另在管式炉登记。 */
    public static List<Reaction> aqueous() {
        return List.of(NITRATION, BECHAMP, MAUVEINE_OXIDATION, PHENOL_CAUSTIC, PHENOL_SPRINGING, SALICYLIC,
                NOVOLAK, ANTHRAQUINONE_OXIDATION, ANTHRAQUINONE_FROM_PHTHALIC);
    }

    /** 管式炉的料舟里通气走的反应。 */
    public static List<Reaction> tubeFurnace() {
        return List.of(KOLBE_SCHMITT, FORMOX, ALIZARIN_FUSION, PHTHALIC_OXIDATION);
    }

    public static List<Reaction> all() {
        return java.util.stream.Stream.concat(aqueous().stream(), tubeFurnace().stream()).toList();
    }

    public static void bootstrap() {}

    private OrganicReactions() {}
}

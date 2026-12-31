package com.trtr.chem;

import java.util.List;

import static com.trtr.chem.PharmaSubstances.ACETANILIDE;
import static com.trtr.chem.PharmaSubstances.ACETIC_ACID;
import static com.trtr.chem.PharmaSubstances.ACETIC_ANHYDRIDE;
import static com.trtr.chem.PharmaSubstances.ACETSULFANILAMIDE;
import static com.trtr.chem.PharmaSubstances.ACETSULFANILYL_CHLORIDE;
import static com.trtr.chem.PharmaSubstances.ASPIRIN;
import static com.trtr.chem.PharmaSubstances.CHLOROSULFONIC_ACID;
import static com.trtr.chem.PharmaSubstances.KETENE;
import static com.trtr.chem.PharmaSubstances.PENICILLIN;
import static com.trtr.chem.PharmaSubstances.PENICILLOIC_ACID;
import static com.trtr.chem.PharmaSubstances.STARCH;
import static com.trtr.chem.PharmaSubstances.SULFANILAMIDE;

/**
 * 药的反应（docs/050）。温度窗口取各步工业化时的操作温度，来源写在每条上面。
 */
public final class PharmaReactions {
    private static Reaction.Condition at(double minK, double maxK) {
        return new Reaction.Condition(minK, maxK, null);
    }

    private static Reaction.Condition at(double minK, double maxK, Substance catalyst) {
        return new Reaction.Condition(minK, maxK, catalyst);
    }

    // ---- 醋酸 → 乙烯酮 → 乙酸酐（瓦克法，1922）

    /**
     * 醋酸蒸气过 700～750 ℃ 的热管裂解成乙烯酮和水。真实的瓦克炉往里滴磷酸三乙酯助催化，
     * 本模组没有它，料舟里铺一层磷酸三钙代它——同样是磷酸盐，而且这个温度下不会跑掉。
     */
    public static final Reaction ACETIC_CRACKING = Reaction.of("acetic_cracking")
            .reactant(ACETIC_ACID, 1)
            .product(KETENE, 1).product(TRTRSubstances.WATER, 1)
            .condition(at(973, 1023, ElectricSubstances.TRICALCIUM_PHOSPHATE)).build();

    /**
     * 管子烧过头（750 ℃ 以上）醋酸就走另一条路：脱羧成甲烷和二氧化碳，一点乙烯酮也不剩。
     * 所以炉温要压住：陶窑、锻炉的火正合适，烧旺的炼炉（1100 K）太热。
     */
    public static final Reaction ACETIC_DECARBOXYLATION = Reaction.of("acetic_decarboxylation")
            .reactant(ACETIC_ACID, 1)
            .product(IronworksChemistry.METHANE, 1).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(at(1023, 1500)).build();

    /** 乙烯酮通进冷的醋酸里，一步成酐。热了反而分解，所以塔要冷着。 */
    public static final Reaction ACETIC_ANHYDRIDE_FORMATION = Reaction.of("acetic_anhydride_formation")
            .reactant(KETENE, 1).reactant(ACETIC_ACID, 1)
            .product(ACETIC_ANHYDRIDE, 1)
            .condition(at(273, 313)).build();

    // ---- 阿司匹林（霍夫曼，1897）

    /**
     * 水杨酸加乙酸酐，一滴硫酸，60～100 ℃（拜耳的做法是 90 ℃）；冷下来乙酰水杨酸自己结晶，醋酸留在母液里回收。
     * 缸里有水就封在沸点 373 K，正好是窗口上沿：架在篝火上的水浴缸就是这一步该待的地方。
     */
    public static final Reaction ASPIRIN_ACETYLATION = Reaction.of("aspirin_acetylation")
            .reactant(OrganicSubstances.SALICYLIC_ACID, 1).reactant(ACETIC_ANHYDRIDE, 1)
            .product(ASPIRIN, 1).product(ACETIC_ACID, 1)
            .condition(at(333, 373, FluidSubstances.SULFURIC_ACID)).build();

    // ---- 磺胺（染料厂的那条链：苯胺 → 乙酰苯胺 → 磺酰氯 → 酰胺 → 水解）

    /**
     * 苯胺和醋酸回流成乙酰苯胺：先把氨基护起来，磺化才不会乱磺。真实的回流温度是 110～150 ℃，
     * 窗口下沿放到 90 ℃：缸里只要还有水就封在 373 K，玩家把它烧开就行。
     */
    public static final Reaction ACETANILIDE_ACETYLATION = Reaction.of("acetanilide_acetylation")
            .reactant(OrganicSubstances.ANILINE, 1).reactant(ACETIC_ACID, 1)
            .product(ACETANILIDE, 1).product(TRTRSubstances.WATER, 1)
            .condition(at(363, 423)).build();

    /**
     * 三氧化硫和干氯化氢两股气在填着炭的管里一碰就成氯磺酸（工业上就是这么做的，放热，所以要冷着）。
     * 必须冷：管子底下一生火就过了窗口。成品沸点 424 K，在管里是液体，留在料舟里，空手取出来。
     * 不走水相：一碰水它就水解回去（{@link #CHLOROSULFONIC_HYDROLYSIS}）。
     */
    public static final Reaction CHLOROSULFONIC_FORMATION = Reaction.of("chlorosulfonic_formation")
            .reactant(FluidSubstances.SULFUR_TRIOXIDE, 1).reactant(FluidSubstances.HYDROCHLORIC_ACID, 1)
            .product(CHLOROSULFONIC_ACID, 1)
            .condition(at(273, 333, TRTRSubstances.CARBON)).build();

    /** 氯磺酸见水就水解回硫酸和氯化氢：凡是要用它的缸，先把水赶干净。 */
    public static final Reaction CHLOROSULFONIC_HYDROLYSIS = Reaction.of("chlorosulfonic_hydrolysis")
            .reactant(CHLOROSULFONIC_ACID, 1).reactant(TRTRSubstances.WATER, 1)
            .product(FluidSubstances.SULFURIC_ACID, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 1)
            .condition(at(273, 500)).build();

    /**
     * 氯磺化：氯磺酸把乙酰苯胺的对位磺上氯，C8H9NO + 2 HSO3Cl → C8H8ClNO3S + H2SO4 + HCl。
     * 和上一条在同一只料舟里接着走：乙酰苯胺和炭一起装进管子，两股气进来，酸一成就把它磺上。
     * 工业上也是粗品不分离直接往下做。沾一点水，氯磺酸先水解光，什么也做不成。
     */
    public static final Reaction SULFANILAMIDE_CHLOROSULFONATION = Reaction.of("sulfanilamide_chlorosulfonation")
            .reactant(ACETANILIDE, 1).reactant(CHLOROSULFONIC_ACID, 2)
            .product(ACETSULFANILYL_CHLORIDE, 1).product(FluidSubstances.SULFURIC_ACID, 1)
            .product(FluidSubstances.HYDROCHLORIC_ACID, 1)
            .condition(at(273, 343)).build();

    /** 粗磺酰氯倒进冷氨水，磺酰氯换成磺酰胺，氯化铵留在液里。 */
    public static final Reaction SULFANILAMIDE_AMIDATION = Reaction.of("sulfanilamide_amidation")
            .reactant(ACETSULFANILYL_CHLORIDE, 1).reactant(FluidSubstances.AMMONIA, 2)
            .product(ACETSULFANILAMIDE, 1).product(ChemWorksSubstances.AMMONIUM_CHLORIDE, 1)
            .condition(at(273, 313)).build();

    /** 稀盐酸里回流（90～100 ℃）水解掉乙酰基，护身符卸下来就是磺胺；醋酸又回来了。 */
    public static final Reaction SULFANILAMIDE_HYDROLYSIS = Reaction.of("sulfanilamide_hydrolysis")
            .reactant(ACETSULFANILAMIDE, 1).reactant(TRTRSubstances.WATER, 1)
            .product(SULFANILAMIDE, 1).product(ACETIC_ACID, 1)
            .condition(at(363, 378, FluidSubstances.HYDROCHLORIC_ACID)).build();

    // ---- 青霉素（弗莱明 1928，皮奥里亚的深层发酵 1942）

    /**
     * 深层发酵的总账：霉吃淀粉，硫酸铵供氮和硫，通气供氧，长出青霉素，其余碳烧成二氧化碳。
     * 24～30 ℃ 才长（真实为 24～25 ℃）。只在发酵罐里走。
     */
    public static final Reaction PENICILLIN_FERMENTATION = Reaction.of("penicillin_fermentation")
            .reactant(STARCH, 8).reactant(ChemWorksSubstances.AMMONIUM_SULFATE, 2).reactant(TRTRSubstances.OXYGEN, 11)
            .product(PENICILLIN, 2).product(TRTRSubstances.CARBON_DIOXIDE, 16).product(TRTRSubstances.WATER, 30)
            .condition(at(293, 303)).build();

    /** 同一罐里绝大部分淀粉只是被霉烧掉供自己生长：糖的碳只有百分之几变成药。 */
    public static final Reaction STARCH_RESPIRATION = Reaction.of("starch_respiration")
            .reactant(STARCH, 1).reactant(TRTRSubstances.OXYGEN, 6)
            .product(TRTRSubstances.CARBON_DIOXIDE, 6).product(TRTRSubstances.WATER, 5)
            .condition(at(285, 313)).build();

    /** 40 ℃ 以上，水就把 β-内酰胺环打开，青霉素变成一点用也没有的青霉噻唑酸。所以不能加热浓缩。 */
    public static final Reaction PENICILLIN_HYDROLYSIS = Reaction.of("penicillin_hydrolysis")
            .reactant(PENICILLIN, 1).reactant(TRTRSubstances.WATER, 1)
            .product(PENICILLOIC_ACID, 1)
            .condition(at(313, 2000)).build();

    /**
     * 容器里走的反应（FluidReactions.append）。顺序即优先级：水解排在前面，
     * 所以带水的缸里氯磺酸先水解光、热液里的青霉素先毁掉，玩家因此非把水和热管住不可。
     */
    public static List<Reaction> aqueous() {
        return List.of(CHLOROSULFONIC_HYDROLYSIS, PENICILLIN_HYDROLYSIS,
                ACETIC_ANHYDRIDE_FORMATION, ASPIRIN_ACETYLATION, ACETANILIDE_ACETYLATION,
                SULFANILAMIDE_AMIDATION, SULFANILAMIDE_HYDROLYSIS);
    }

    /** 管式炉的料舟里通气走的反应。氯磺酸一成就磺上，所以两条挨着登记。 */
    public static List<Reaction> tubeFurnace() {
        return List.of(ACETIC_CRACKING, ACETIC_DECARBOXYLATION, CHLOROSULFONIC_FORMATION,
                SULFANILAMIDE_CHLOROSULFONATION);
    }

    /** 发酵罐自己推进的（不进水相反应表，否则随便哪只缸里都会走）。 */
    public static List<Reaction> fermenter() {
        return List.of(PENICILLIN_FERMENTATION, STARCH_RESPIRATION);
    }

    public static List<Reaction> all() {
        return java.util.stream.Stream.of(aqueous(), tubeFurnace(), fermenter()).flatMap(List::stream).toList();
    }

    public static void bootstrap() {}

    private PharmaReactions() {}
}

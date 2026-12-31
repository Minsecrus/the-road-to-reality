package com.trtr.chem;

import java.util.List;

/**
 * 裂化与加氢脱硫（docs/039）。计量比配平到整数，原子守恒由 PetroleumRulesTest 断言。
 *
 * <p>热裂化（伯顿法，1913）：铆接铁釜加压到 620 K 以上，长链断成汽油段和烯烃气。
 * 催化裂化（胡德利法，1936）：烧过的黏土（偏高岭土）当催化剂，570 K 就走，汽油出得多，
 * 还多出丁二烯和氢，代价是焦炭糊在催化剂上——真实装置靠烧焦再生，这里黏土会慢慢耗掉。
 * 加氢脱硫：钴钼催化前身的"加氢精制"，600 K 下苯并噻吩加氢成乙苯，硫变成硫化氢出去。
 */
public final class PetroleumReactions {
    private static Reaction.Condition above(double minK) {
        return new Reaction.Condition(minK, Double.MAX_VALUE, null);
    }

    private static Reaction.Condition catalysed(double minK, Substance catalyst) {
        return new Reaction.Condition(minK, Double.MAX_VALUE, catalyst);
    }

    /** C16H34 → C8H18 + C2H4 + 2 C3H6（热裂化，620 K 以上）。 */
    public static final Reaction CRACK_HEXADECANE = Reaction.of("cracking_hexadecane")
            .reactant(Oils.HEXADECANE, 1)
            .product(Oils.OCTANE, 1)
            .product(PetroleumSubstances.ETHYLENE, 1)
            .product(PetroleumSubstances.PROPYLENE, 2)
            .condition(above(620)).build();

    /** C20H42 → C8H18 + 4 C3H6。 */
    public static final Reaction CRACK_ICOSANE = Reaction.of("cracking_icosane")
            .reactant(PetroleumSubstances.ICOSANE, 1)
            .product(Oils.OCTANE, 1)
            .product(PetroleumSubstances.PROPYLENE, 4)
            .condition(above(620)).build();

    /** C25H52 → 2 C8H18 + C2H4 + C3H6 + C4H6。 */
    public static final Reaction CRACK_PENTACOSANE = Reaction.of("cracking_pentacosane")
            .reactant(PetroleumSubstances.PENTACOSANE, 1)
            .product(Oils.OCTANE, 2)
            .product(PetroleumSubstances.ETHYLENE, 1)
            .product(PetroleumSubstances.PROPYLENE, 1)
            .product(PetroleumSubstances.BUTADIENE, 1)
            .condition(above(620)).build();

    /** 2 C16H34 → 3 C8H18 + C2H4 + C4H6 + 2 C + 2 H2（偏高岭土催化，570 K）。 */
    public static final Reaction CAT_CRACK_HEXADECANE = Reaction.of("cat_cracking_hexadecane")
            .reactant(Oils.HEXADECANE, 2)
            .product(Oils.OCTANE, 3)
            .product(PetroleumSubstances.ETHYLENE, 1)
            .product(PetroleumSubstances.BUTADIENE, 1)
            .product(TRTRSubstances.CARBON, 2)
            .product(TRTRSubstances.HYDROGEN, 2)
            .condition(catalysed(570, TRTRSubstances.METAKAOLIN)).build();

    /** 2 C20H42 → 3 C8H18 + 2 C3H6 + 2 C4H6 + 2 C + 3 H2。 */
    public static final Reaction CAT_CRACK_ICOSANE = Reaction.of("cat_cracking_icosane")
            .reactant(PetroleumSubstances.ICOSANE, 2)
            .product(Oils.OCTANE, 3)
            .product(PetroleumSubstances.PROPYLENE, 2)
            .product(PetroleumSubstances.BUTADIENE, 2)
            .product(TRTRSubstances.CARBON, 2)
            .product(TRTRSubstances.HYDROGEN, 3)
            .condition(catalysed(570, TRTRSubstances.METAKAOLIN)).build();

    /** C50H62 → 2 C8H18 + C12H26 + 22 C（延迟焦化，720 K）：沥青出轻油和石油焦。 */
    public static final Reaction COKE_BITUMEN = Reaction.of("coking_bitumen")
            .reactant(PetroleumSubstances.BITUMEN, 1)
            .product(Oils.OCTANE, 2)
            .product(Oils.DODECANE, 1)
            .product(TRTRSubstances.CARBON, 22)
            .condition(above(720)).build();

    /** C8H6S + 3 H2 → C8H10 + H2S（加氢脱硫，600 K）。 */
    public static final Reaction HYDRODESULFURIZATION = Reaction.of("hydrodesulfurization")
            .reactant(PetroleumSubstances.BENZOTHIOPHENE, 1)
            .reactant(TRTRSubstances.HYDROGEN, 3)
            .product(PetroleumSubstances.ETHYLBENZENE, 1)
            .product(PetroleumSubstances.HYDROGEN_SULFIDE, 1)
            .condition(above(600)).build();

    public static final List<Reaction> THERMAL_CRACKING = List.of(CRACK_HEXADECANE, CRACK_ICOSANE, CRACK_PENTACOSANE,
            COKE_BITUMEN);
    public static final List<Reaction> CATALYTIC_CRACKING = List.of(CAT_CRACK_HEXADECANE, CAT_CRACK_ICOSANE,
            CRACK_PENTACOSANE, COKE_BITUMEN);
    public static final List<Reaction> ALL = List.of(CRACK_HEXADECANE, CRACK_ICOSANE, CRACK_PENTACOSANE,
            CAT_CRACK_HEXADECANE, CAT_CRACK_ICOSANE, COKE_BITUMEN, HYDRODESULFURIZATION);

    public static void bootstrap() {}

    private PetroleumReactions() {}
}

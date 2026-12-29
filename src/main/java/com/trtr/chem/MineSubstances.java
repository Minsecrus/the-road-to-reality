package com.trtr.chem;

import java.util.List;

/**
 * 井下气体（docs/019 通风、016 危险物）：瓦斯按甲烷记账，只为算浓度和爆后气，不展开有机化学。
 */
public final class MineSubstances {
    public static final Substance METHANE = TRTRSubstances.defineIfAbsent("methane", "CH4", 91, 112, 0xd8e6f0, Double.NaN);

    private static final Reaction.Condition IGNITED = new Reaction.Condition(900, Double.MAX_VALUE, null);

    /** 瓦斯完全燃烧。 */
    public static final Reaction FIREDAMP_COMBUSTION = Reaction.of("firedamp_combustion").condition(IGNITED)
            .reactant(METHANE, 1).reactant(TRTRSubstances.OXYGEN, 2)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1).product(TRTRSubstances.WATER, 2).build();
    /** 缺氧的瓦斯爆炸：爆后气里的一氧化碳。 */
    public static final Reaction FIREDAMP_AFTERDAMP = Reaction.of("firedamp_afterdamp").condition(IGNITED)
            .reactant(METHANE, 2).reactant(TRTRSubstances.OXYGEN, 3)
            .product(TRTRSubstances.CARBON_MONOXIDE, 2).product(TRTRSubstances.WATER, 4).build();

    public static List<Reaction> all() {
        return List.of(FIREDAMP_COMBUSTION, FIREDAMP_AFTERDAMP);
    }

    private MineSubstances() {}
}

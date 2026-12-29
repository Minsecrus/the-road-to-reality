package com.trtr.chem;

/**
 * 基准反应（种子数据）。后续改为 JSON 数据加载（ADR-003）。
 */
public final class TRTRReactions {
    private TRTRReactions() {}

    /** CaCO3 → CaO + CO2（煅烧，约 1170 K 起明显分解）。 */
    public static final Reaction LIME_CALCINATION = Reaction.of("lime_calcination")
            .reactant(TRTRSubstances.CALCIUM_CARBONATE, 1)
            .product(TRTRSubstances.CALCIUM_OXIDE, 1)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(new Reaction.Condition(1170, Double.MAX_VALUE, null))
            .build();

    /** CaO + SiO2 → CaSiO3（造渣，003/M3 主反应）。 */
    public static final Reaction SLAG_FORMATION = Reaction.of("slag_formation")
            .reactant(TRTRSubstances.CALCIUM_OXIDE, 1)
            .reactant(TRTRSubstances.SILICA, 1)
            .product(TRTRSubstances.CALCIUM_SILICATE, 1)
            .condition(new Reaction.Condition(1400, Double.MAX_VALUE, null))
            .build();

    /** Fe2O3 + 3CO → 2Fe + 3CO2（竖炉还原）。 */
    public static final Reaction IRON_REDUCTION = Reaction.of("iron_reduction")
            .reactant(TRTRSubstances.HEMATITE, 1)
            .reactant(TRTRSubstances.CARBON_MONOXIDE, 3)
            .product(TRTRSubstances.IRON, 2)
            .product(TRTRSubstances.CARBON_DIOXIDE, 3)
            .condition(new Reaction.Condition(1000, Double.MAX_VALUE, null))
            .build();

    /**
     * C + O2 → CO2（完全燃烧，低温窗口：篝火/柴堆）。
     * 高温富碳环境走 CO_FORMATION（Boudouard 平衡的确定性简化）。
     */
    public static final Reaction CARBON_COMBUSTION = Reaction.of("carbon_combustion")
            .reactant(TRTRSubstances.CARBON, 1)
            .reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(new Reaction.Condition(700, 1200, null))
            .build();

    /** 2C + O2 → 2CO（高温富碳：竖炉/鼓风炉生成还原剂）。 */
    public static final Reaction CO_FORMATION = Reaction.of("co_formation")
            .reactant(TRTRSubstances.CARBON, 2)
            .reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.CARBON_MONOXIDE, 2)
            .condition(new Reaction.Condition(1200, Double.MAX_VALUE, null))
            .build();

    // —— M2（docs/012、016）——

    private static Reaction.Condition above(double minTempK) {
        return new Reaction.Condition(minTempK, Double.MAX_VALUE, null);
    }

    /** C6H10O5 → 6C + 5H2O（缺氧热解；木材以纤维素计量）。 */
    public static final Reaction WOOD_PYROLYSIS = Reaction.of("wood_pyrolysis")
            .reactant(TRTRSubstances.CELLULOSE, 1)
            .product(TRTRSubstances.CARBON, 6)
            .product(TRTRSubstances.WATER, 5)
            .condition(above(550)).build();

    /** C6H10O5 + 6O2 → 6CO2 + 5H2O。 */
    public static final Reaction WOOD_COMBUSTION = Reaction.of("wood_combustion")
            .reactant(TRTRSubstances.CELLULOSE, 1)
            .reactant(TRTRSubstances.OXYGEN, 6)
            .product(TRTRSubstances.CARBON_DIOXIDE, 6)
            .product(TRTRSubstances.WATER, 5)
            .condition(above(550)).build();

    /** Al2Si2O5(OH)4 → Al2Si2O7 + 2H2O（脱羟基并烧结成土器）。 */
    public static final Reaction KAOLINITE_FIRING = Reaction.of("kaolinite_firing")
            .reactant(TRTRSubstances.KAOLINITE, 1)
            .product(TRTRSubstances.METAKAOLIN, 1)
            .product(TRTRSubstances.WATER, 2)
            .condition(above(1050)).build();

    /** 3Al2Si2O7 → Al6Si2O13 + 4SiO2（莫来石化，硬陶）。 */
    public static final Reaction MULLITE_FORMATION = Reaction.of("mullite_formation")
            .reactant(TRTRSubstances.METAKAOLIN, 3)
            .product(TRTRSubstances.MULLITE, 1)
            .product(TRTRSubstances.SILICA, 4)
            .condition(above(1250)).build();

    /** Cu2CO3(OH)2 → 2CuO + CO2 + H2O。 */
    public static final Reaction MALACHITE_DECOMPOSITION = Reaction.of("malachite_decomposition")
            .reactant(TRTRSubstances.MALACHITE, 1)
            .product(TRTRSubstances.COPPER_OXIDE, 2)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .product(TRTRSubstances.WATER, 1)
            .condition(above(620)).build();

    /** Cu2S + 2O2 → 2CuO + SO2（焙烧脱硫）。 */
    public static final Reaction CHALCOCITE_ROASTING = Reaction.of("chalcocite_roasting")
            .reactant(TRTRSubstances.CHALCOCITE, 1)
            .reactant(TRTRSubstances.OXYGEN, 2)
            .product(TRTRSubstances.COPPER_OXIDE, 2)
            .product(TRTRSubstances.SULFUR_DIOXIDE, 1)
            .condition(new Reaction.Condition(900, 1400, null)).build();

    /** 4FeS + 7O2 → 2Fe2O3 + 4SO2。 */
    public static final Reaction TROILITE_ROASTING = Reaction.of("troilite_roasting")
            .reactant(TRTRSubstances.TROILITE, 4)
            .reactant(TRTRSubstances.OXYGEN, 7)
            .product(TRTRSubstances.HEMATITE, 2)
            .product(TRTRSubstances.SULFUR_DIOXIDE, 4)
            .condition(above(900)).build();

    /** 2CuO + C → 2Cu + CO2。 */
    public static final Reaction CUPRIC_REDUCTION = Reaction.of("cupric_reduction")
            .reactant(TRTRSubstances.COPPER_OXIDE, 2)
            .reactant(TRTRSubstances.CARBON, 1)
            .product(TRTRSubstances.COPPER, 2)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(1000)).build();

    /** 2Cu2O + C → 4Cu + CO2。 */
    public static final Reaction CUPROUS_REDUCTION = Reaction.of("cuprous_reduction")
            .reactant(TRTRSubstances.CUPROUS_OXIDE, 2)
            .reactant(TRTRSubstances.CARBON, 1)
            .product(TRTRSubstances.COPPER, 4)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(1000)).build();

    /** 2Fe2O3 + 3C → 4Fe + 3CO2（配炭过量时铁进入铜液）。 */
    public static final Reaction HEMATITE_CARBOTHERMAL = Reaction.of("hematite_carbothermal")
            .reactant(TRTRSubstances.HEMATITE, 2)
            .reactant(TRTRSubstances.CARBON, 3)
            .product(TRTRSubstances.IRON, 4)
            .product(TRTRSubstances.CARBON_DIOXIDE, 3)
            .condition(above(1200)).build();

    /** C + O2 → CO2（开盖吹炼第一步：空气先烧炭）。 */
    public static final Reaction REFINING_CARBON = Reaction.of("refining_carbon")
            .reactant(TRTRSubstances.CARBON, 1)
            .reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(700)).build();

    /** 4Fe + 3O2 → 2Fe2O3（铁先于铜氧化成渣）。 */
    public static final Reaction REFINING_IRON = Reaction.of("refining_iron")
            .reactant(TRTRSubstances.IRON, 4)
            .reactant(TRTRSubstances.OXYGEN, 3)
            .product(TRTRSubstances.HEMATITE, 2)
            .condition(above(1300)).build();

    /** 4Cu + O2 → 2Cu2O（吹过头）。 */
    public static final Reaction REFINING_COPPER = Reaction.of("refining_copper")
            .reactant(TRTRSubstances.COPPER, 4)
            .reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.CUPROUS_OXIDE, 2)
            .condition(above(1300)).build();

    /** 柴堆：漏进来的氧先烧木再烧炭，两者都是每 mol O2 耗 1 mol C。 */
    public static ReactionRegistry heapRegistry() {
        return new ReactionRegistry().register(WOOD_COMBUSTION).register(CARBON_COMBUSTION);
    }

    /** 陶窑：氧化气氛下的烧成、分解与焙烧。 */
    public static ReactionRegistry kilnRegistry() {
        return new ReactionRegistry().register(KAOLINITE_FIRING).register(MULLITE_FORMATION)
                .register(MALACHITE_DECOMPOSITION).register(CHALCOCITE_ROASTING).register(TROILITE_ROASTING);
    }

    /**
     * 坩埚：注册顺序即优先级（016 求解规则 2，Ellingham 次序）。
     * 夺炭：CuO → Cu2O → Fe2O3；夺氧：C → 硫化物 → Fe → Cu。
     */
    public static ReactionRegistry crucibleRegistry() {
        return new ReactionRegistry().register(MALACHITE_DECOMPOSITION)
                .register(CUPRIC_REDUCTION).register(CUPROUS_REDUCTION).register(HEMATITE_CARBOTHERMAL)
                .register(REFINING_CARBON).register(CHALCOCITE_ROASTING).register(TROILITE_ROASTING)
                .register(REFINING_IRON).register(REFINING_COPPER);
    }

    /** 本类定义的全部反应，供配平测试遍历。 */
    public static java.util.List<Reaction> all() {
        return java.util.List.of(LIME_CALCINATION, SLAG_FORMATION, IRON_REDUCTION, CARBON_COMBUSTION, CO_FORMATION,
                WOOD_PYROLYSIS, WOOD_COMBUSTION, KAOLINITE_FIRING, MULLITE_FORMATION, MALACHITE_DECOMPOSITION,
                CHALCOCITE_ROASTING, TROILITE_ROASTING, CUPRIC_REDUCTION, CUPROUS_REDUCTION, HEMATITE_CARBOTHERMAL,
                REFINING_CARBON, REFINING_IRON, REFINING_COPPER);
    }

    public static ReactionRegistry seedRegistry() {
        ReactionRegistry registry = new ReactionRegistry();
        registry.register(CARBON_COMBUSTION);
        registry.register(CO_FORMATION);
        registry.register(LIME_CALCINATION);
        registry.register(SLAG_FORMATION);
        registry.register(IRON_REDUCTION);
        return registry;
    }
}

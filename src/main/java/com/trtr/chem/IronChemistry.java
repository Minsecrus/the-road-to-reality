package com.trtr.chem;

import java.util.List;

/**
 * 块炼铁的物质与反应（docs/013 M3b、docs/016 铁与钢）。方程式与条件同 016 的反应表。
 * 物质用 defineIfAbsent 登记：方铁矿、针铁矿、渗碳体等后面的高炉、转炉模块也会用到。
 */
public final class IronChemistry {
    public static final Substance WUSTITE =
            TRTRSubstances.defineIfAbsent("wustite", "FeO", 1650, Double.NaN, 0x3a3432, 5.74);
    public static final Substance GOETHITE =
            TRTRSubstances.defineIfAbsent("goethite", "FeO(OH)", Double.NaN, Double.NaN, 0x8a5a2a, 4.3);
    public static final Substance SIDERITE =
            TRTRSubstances.defineIfAbsent("siderite", "FeCO3", Double.NaN, Double.NaN, 0xb09a70, 3.9);
    public static final Substance CEMENTITE =
            TRTRSubstances.defineIfAbsent("cementite", "Fe3C", Double.NaN, Double.NaN, 0x8a8a90, 7.69);
    public static final Substance FAYALITE =
            TRTRSubstances.defineIfAbsent("fayalite", "Fe2SiO4", 1478, Double.NaN, 0x3b3a36, 4.39);
    public static final Substance PHOSPHORUS =
            TRTRSubstances.defineIfAbsent("phosphorus", "P4", 317, 553, 0xe8e0b0, 1.82);
    public static final Substance PHOSPHORUS_PENTOXIDE =
            TRTRSubstances.defineIfAbsent("phosphorus_pentoxide", "P2O5", 613, 633, 0xf4f4f4, 2.39);
    public static final Substance TRICALCIUM_PHOSPHATE =
            TRTRSubstances.defineIfAbsent("tricalcium_phosphate", "Ca3(PO4)2", 1943, Double.NaN, 0xeeeadc, 3.14);

    private static Reaction.Condition above(double minTempK) {
        return new Reaction.Condition(minTempK, Double.MAX_VALUE, null);
    }

    // —— 焙烧（氧化气氛，陶窑）——

    /** 2FeO(OH) → Fe2O3 + H2O。 */
    public static final Reaction GOETHITE_DEHYDRATION = Reaction.of("goethite_dehydration")
            .reactant(GOETHITE, 2)
            .product(TRTRSubstances.HEMATITE, 1).product(TRTRSubstances.WATER, 1)
            .condition(above(600)).build();

    /** FeCO3 → FeO + CO2。 */
    public static final Reaction SIDERITE_DECOMPOSITION = Reaction.of("siderite_decomposition")
            .reactant(SIDERITE, 1)
            .product(WUSTITE, 1).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(800)).build();

    /** 4FeO + O2 → 2Fe2O3（菱铁矿焙砂在空气里接着氧化）。 */
    public static final Reaction WUSTITE_ROASTING = Reaction.of("wustite_roasting")
            .reactant(WUSTITE, 4).reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.HEMATITE, 2)
            .condition(above(800)).build();

    /** 4Fe3O4 + O2 → 6Fe2O3（磁铁矿焙烧成多孔的赤铁矿）。 */
    public static final Reaction MAGNETITE_ROASTING = Reaction.of("magnetite_roasting")
            .reactant(TRTRSubstances.MAGNETITE, 4).reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.HEMATITE, 6)
            .condition(above(850)).build();

    /** P4 + 5O2 → 2P2O5（矿里的磷在焙烧时氧化，留在焙砂里）。 */
    public static final Reaction PHOSPHORUS_ROASTING = Reaction.of("phosphorus_roasting")
            .reactant(PHOSPHORUS, 1).reactant(TRTRSubstances.OXYGEN, 5)
            .product(PHOSPHORUS_PENTOXIDE, 2)
            .condition(above(600)).build();

    // —— 炉身：间接还原三步 ——

    /** 3Fe2O3 + CO → 2Fe3O4 + CO2。 */
    public static final Reaction HEMATITE_TO_MAGNETITE = Reaction.of("hematite_to_magnetite")
            .reactant(TRTRSubstances.HEMATITE, 3).reactant(TRTRSubstances.CARBON_MONOXIDE, 1)
            .product(TRTRSubstances.MAGNETITE, 2).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(700)).build();

    /** Fe3O4 + CO → 3FeO + CO2。 */
    public static final Reaction MAGNETITE_TO_WUSTITE = Reaction.of("magnetite_to_wustite")
            .reactant(TRTRSubstances.MAGNETITE, 1).reactant(TRTRSubstances.CARBON_MONOXIDE, 1)
            .product(WUSTITE, 3).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(850)).build();

    /** FeO + CO → Fe + CO2。 */
    public static final Reaction WUSTITE_REDUCTION = Reaction.of("wustite_reduction")
            .reactant(WUSTITE, 1).reactant(TRTRSubstances.CARBON_MONOXIDE, 1)
            .product(TRTRSubstances.IRON, 1).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(1000)).build();

    /** 3Fe + C → Fe3C（渗碳）。 */
    public static final Reaction CARBURIZATION = Reaction.of("carburization")
            .reactant(TRTRSubstances.IRON, 3).reactant(TRTRSubstances.CARBON, 1)
            .product(CEMENTITE, 1)
            .condition(above(1200)).build();

    // —— 炉缸 ——

    /** FeO + C → Fe + CO（直接还原）。 */
    public static final Reaction DIRECT_REDUCTION = Reaction.of("direct_reduction")
            .reactant(WUSTITE, 1).reactant(TRTRSubstances.CARBON, 1)
            .product(TRTRSubstances.IRON, 1).product(TRTRSubstances.CARBON_MONOXIDE, 1)
            .condition(above(1500)).build();

    /** Fe3C + FeO → 4Fe + CO（含 FeO 的渣把铁里的碳烧掉：块炼铁含碳低的原因）。 */
    public static final Reaction SLAG_DECARBURIZATION = Reaction.of("slag_decarburization")
            .reactant(CEMENTITE, 1).reactant(WUSTITE, 1)
            .product(TRTRSubstances.IRON, 4).product(TRTRSubstances.CARBON_MONOXIDE, 1)
            .condition(above(1400)).build();

    /** 2FeO + SiO2 → Fe2SiO4。 */
    public static final Reaction FAYALITE_FORMATION = Reaction.of("fayalite_formation")
            .reactant(WUSTITE, 2).reactant(TRTRSubstances.SILICA, 1)
            .product(FAYALITE, 1)
            .condition(above(1450)).build();

    /** Fe2SiO4 + CaO → CaSiO3 + 2FeO。 */
    public static final Reaction FAYALITE_FLUXING = Reaction.of("fayalite_fluxing")
            .reactant(FAYALITE, 1).reactant(TRTRSubstances.CALCIUM_OXIDE, 1)
            .product(TRTRSubstances.CALCIUM_SILICATE, 1).product(WUSTITE, 2)
            .condition(above(1500)).build();

    /** P2O5 + 3CaO → Ca3(PO4)2。 */
    public static final Reaction PHOSPHATE_SLAG = Reaction.of("phosphate_slag")
            .reactant(PHOSPHORUS_PENTOXIDE, 1).reactant(TRTRSubstances.CALCIUM_OXIDE, 3)
            .product(TRICALCIUM_PHOSPHATE, 1)
            .condition(above(1500)).build();

    /** 2P2O5 + 10C → P4 + 10CO（没被石灰固定的磷还原进铁里）。 */
    public static final Reaction PHOSPHORUS_REDUCTION = Reaction.of("phosphorus_reduction")
            .reactant(PHOSPHORUS_PENTOXIDE, 2).reactant(TRTRSubstances.CARBON, 10)
            .product(PHOSPHORUS, 1).product(TRTRSubstances.CARBON_MONOXIDE, 10)
            .condition(above(1400)).build();

    /** 陶窑里的铁矿焙烧：脱水、脱 CO2，再氧化成赤铁矿。 */
    public static ReactionRegistry roastingRegistry() {
        return new ReactionRegistry().register(GOETHITE_DEHYDRATION).register(SIDERITE_DECOMPOSITION)
                .register(WUSTITE_ROASTING).register(MAGNETITE_ROASTING).register(PHOSPHORUS_ROASTING);
    }

    /** 碎粒的焙烧：同上，但磨细的磁铁矿不必再氧化（选矿模块磁化焙烧出来的磁铁矿精矿要保持原样）。 */
    public static ReactionRegistry calciningRegistry() {
        return new ReactionRegistry().register(GOETHITE_DEHYDRATION).register(SIDERITE_DECOMPOSITION)
                .register(WUSTITE_ROASTING).register(PHOSPHORUS_ROASTING);
    }

    public static List<Substance> substances() {
        return List.of(WUSTITE, GOETHITE, SIDERITE, CEMENTITE, FAYALITE, PHOSPHORUS, PHOSPHORUS_PENTOXIDE,
                TRICALCIUM_PHOSPHATE);
    }

    public static List<Reaction> all() {
        return List.of(GOETHITE_DEHYDRATION, SIDERITE_DECOMPOSITION, WUSTITE_ROASTING, MAGNETITE_ROASTING, PHOSPHORUS_ROASTING,
                HEMATITE_TO_MAGNETITE, MAGNETITE_TO_WUSTITE, WUSTITE_REDUCTION, CARBURIZATION, DIRECT_REDUCTION,
                SLAG_DECARBURIZATION, FAYALITE_FORMATION, FAYALITE_FLUXING, PHOSPHATE_SLAG, PHOSPHORUS_REDUCTION);
    }

    private IronChemistry() {}
}

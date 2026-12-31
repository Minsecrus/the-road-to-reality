package com.trtr.chem;

import java.util.List;

/**
 * M4a 铁水与蒸汽的物质和反应（docs/014、016「铁与钢」）。方程式与 016 的反应表一致。
 * 物质一律 defineIfAbsent：硫、磷、锰等别的模块（地质、块炼）也会登记。
 */
public final class IronworksChemistry {
    private static final double NA = Double.NaN;

    public static final Substance SULFUR = TRTRSubstances.defineIfAbsent("sulfur", "S", 388, 718, 0xe6d24a, 2.07);
    public static final Substance PHOSPHORUS = TRTRSubstances.defineIfAbsent("phosphorus", "P4", 317, 553, 0xe8e2c0, 1.82);
    public static final Substance MANGANESE = TRTRSubstances.defineIfAbsent("manganese", "Mn", 1519, 2334, 0xb89890, 7.21);
    public static final Substance SILICON = TRTRSubstances.defineIfAbsent("silicon", "Si", 1687, 3538, 0x5a5f6a, 2.33);
    public static final Substance NITROGEN = TRTRSubstances.defineIfAbsent("nitrogen", "N2", 63, 77, 0xdde4ee, NA);
    public static final Substance AMMONIA = TRTRSubstances.defineIfAbsent("ammonia", "NH3", 195, 240, 0xd8e8f0, NA);
    public static final Substance WUSTITE = TRTRSubstances.defineIfAbsent("wustite", "FeO", 1650, NA, 0x2a2a2c, 5.74);
    public static final Substance MANGANOUS_OXIDE = TRTRSubstances.defineIfAbsent("manganous_oxide", "MnO", 2218, NA, 0x4a6a4a, 5.43);
    public static final Substance PYROLUSITE = TRTRSubstances.defineIfAbsent("pyrolusite", "MnO2", NA, 808, 0x2b2b30, 5.03);
    public static final Substance MAGNESIUM_OXIDE = TRTRSubstances.defineIfAbsent("magnesium_oxide", "MgO", 3125, 3870, 0xf4f4f0, 3.58);
    public static final Substance PHOSPHORUS_PENTOXIDE =
            TRTRSubstances.defineIfAbsent("phosphorus_pentoxide", "P2O5", 613, 633, 0xf2f2f2, 2.39);
    public static final Substance TRICALCIUM_PHOSPHATE =
            TRTRSubstances.defineIfAbsent("tricalcium_phosphate", "Ca3(PO4)2", 1943, NA, 0xd8d0b8, 3.14);
    public static final Substance CALCIUM_SULFIDE = TRTRSubstances.defineIfAbsent("calcium_sulfide", "CaS", 2798, NA, 0xe8e0c8, 2.59);
    public static final Substance PYRITE = TRTRSubstances.defineIfAbsent("pyrite", "FeS2", NA, NA, 0xd8c56a, 5.0);
    public static final Substance DOLOMITE = TRTRSubstances.defineIfAbsent("dolomite", "CaMg(CO3)2", NA, NA, 0xe6dccb, 2.85);
    public static final Substance SIDERITE = TRTRSubstances.defineIfAbsent("siderite", "FeCO3", NA, NA, 0xa98a5a, 3.9);
    public static final Substance GOETHITE = TRTRSubstances.defineIfAbsent("goethite", "FeO(OH)", NA, NA, 0x8a5a2a, 4.3);
    public static final Substance FAYALITE = TRTRSubstances.defineIfAbsent("fayalite", "Fe2SiO4", 1478, NA, 0x3b3a36, 4.39);
    /** 焦炉煤气里的甲烷，只记热值，不展开有机化学（016 混合物表「燃料气」）。 */
    public static final Substance METHANE = TRTRSubstances.defineIfAbsent("methane", "CH4", 91, 112, 0xd0d8e0, NA);
    /** 煤沥青：焦油的釜底（docs/038）。挥发的馏分如今各记各的（chem.OrganicSubstances），这个 id 留给
     * 不挥发的那一半，旧存档里的煤焦油读进来就是它。以 C18H12（屈）计；软化点 373 K 取拿来铺路的中温沥青。 */
    public static final Substance COAL_TAR = TRTRSubstances.defineIfAbsent("coal_tar", "C18H12", 373, NA, 0x16130f, 1.30);

    public static final Substance VANADIUM = TRTRSubstances.defineIfAbsent("vanadium", "V", 2183, 3680, 0x8c9cb4, 6.11);
    /** 钒尖晶石：磁铁矿里的伴生钒，也是转炉钒渣里钒的存在形式。 */
    public static final Substance COULSONITE = TRTRSubstances.defineIfAbsent("coulsonite", "FeV2O4", 2020, NA, 0x3a3230, 5.2);

    private static Reaction.Condition above(double minTempK) {
        return new Reaction.Condition(minTempK, Double.MAX_VALUE, null);
    }

    /** SiO2 + 2C → Si + 2CO：炉缸越热，进铁的硅越多。 */
    public static final Reaction SILICA_REDUCTION = Reaction.of("silica_reduction")
            .reactant(TRTRSubstances.SILICA, 1).reactant(TRTRSubstances.CARBON, 2)
            .product(SILICON, 1).product(TRTRSubstances.CARBON_MONOXIDE, 2).condition(above(1750)).build();
    /** MnO + C → Mn + CO。 */
    public static final Reaction MANGANOUS_REDUCTION = Reaction.of("manganous_reduction")
            .reactant(MANGANOUS_OXIDE, 1).reactant(TRTRSubstances.CARBON, 1)
            .product(MANGANESE, 1).product(TRTRSubstances.CARBON_MONOXIDE, 1).condition(above(1500)).build();
    /** FeS + CaO + C → Fe + CaS + CO：碱性渣脱硫。 */
    public static final Reaction SLAG_DESULFURIZATION = Reaction.of("slag_desulfurization")
            .reactant(TRTRSubstances.TROILITE, 1).reactant(TRTRSubstances.CALCIUM_OXIDE, 1).reactant(TRTRSubstances.CARBON, 1)
            .product(TRTRSubstances.IRON, 1).product(CALCIUM_SULFIDE, 1).product(TRTRSubstances.CARBON_MONOXIDE, 1)
            .condition(above(1600)).build();
    /** FeO + C → Fe + CO：高炉炉腹的直接还原，也是搅炼和转炉碳期的脱碳。 */
    public static final Reaction DIRECT_REDUCTION = Reaction.of("direct_reduction")
            .reactant(WUSTITE, 1).reactant(TRTRSubstances.CARBON, 1)
            .product(TRTRSubstances.IRON, 1).product(TRTRSubstances.CARBON_MONOXIDE, 1).condition(above(1500)).build();
    /** 2Fe + O2 → 2FeO：吹炼和搅炼时铁先氧化，过吹时铁烧损。 */
    public static final Reaction IRON_BLOW = Reaction.of("iron_blow")
            .reactant(TRTRSubstances.IRON, 2).reactant(TRTRSubstances.OXYGEN, 1)
            .product(WUSTITE, 2).condition(above(1500)).build();
    public static final Reaction SILICON_BLOW = Reaction.of("silicon_blow")
            .reactant(SILICON, 1).reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.SILICA, 1).condition(above(1500)).build();
    public static final Reaction MANGANESE_BLOW = Reaction.of("manganese_blow")
            .reactant(MANGANESE, 2).reactant(TRTRSubstances.OXYGEN, 1)
            .product(MANGANOUS_OXIDE, 2).condition(above(1500)).build();
    /** FeV2O4 + 4C → Fe + 2V + 4CO：钒随铁进铁水。 */
    public static final Reaction VANADIUM_REDUCTION = Reaction.of("vanadium_reduction")
            .reactant(COULSONITE, 1).reactant(TRTRSubstances.CARBON, 4)
            .product(TRTRSubstances.IRON, 1).product(VANADIUM, 2).product(TRTRSubstances.CARBON_MONOXIDE, 4)
            .condition(above(1500)).build();
    /** Fe + 2V + 2O2 → FeV2O4：转炉硅锰期，钒先于碳氧化，进渣成钒渣。 */
    public static final Reaction VANADIUM_BLOW = Reaction.of("vanadium_blow")
            .reactant(TRTRSubstances.IRON, 1).reactant(VANADIUM, 2).reactant(TRTRSubstances.OXYGEN, 2)
            .product(COULSONITE, 1).condition(above(1500)).build();
    public static final Reaction PHOSPHORUS_BLOW = Reaction.of("phosphorus_blow")
            .reactant(PHOSPHORUS, 1).reactant(TRTRSubstances.OXYGEN, 5)
            .product(PHOSPHORUS_PENTOXIDE, 2).condition(above(1500)).build();
    public static final Reaction PHOSPHATE_SLAG = Reaction.of("phosphate_slag")
            .reactant(PHOSPHORUS_PENTOXIDE, 1).reactant(TRTRSubstances.CALCIUM_OXIDE, 3)
            .product(TRICALCIUM_PHOSPHATE, 1).condition(above(1500)).build();
    /** FeO + Mn → Fe + MnO：镜铁里的锰夺走钢水里的氧。 */
    public static final Reaction MANGANESE_DEOXIDATION = Reaction.of("manganese_deoxidation")
            .reactant(WUSTITE, 1).reactant(MANGANESE, 1)
            .product(TRTRSubstances.IRON, 1).product(MANGANOUS_OXIDE, 1).condition(above(1500)).build();

    public static List<Reaction> all() {
        return List.of(SILICA_REDUCTION, MANGANOUS_REDUCTION, SLAG_DESULFURIZATION, DIRECT_REDUCTION, IRON_BLOW,
                SILICON_BLOW, MANGANESE_BLOW, PHOSPHORUS_BLOW, PHOSPHATE_SLAG, MANGANESE_DEOXIDATION,
                VANADIUM_REDUCTION, VANADIUM_BLOW);
    }

    private IronworksChemistry() {}
}

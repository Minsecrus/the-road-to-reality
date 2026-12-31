package com.trtr.chem;

import java.util.List;

/**
 * M3a 石灰与玻璃的物质和反应（docs/013、016）。方程式与 016 的反应表一致。
 * 物质用 defineIfAbsent 登记：碳酸钾、纯碱等别的模块也会用到。
 */
public final class LimeChemistry {
    public static final Substance POTASSIUM_CARBONATE =
            TRTRSubstances.defineIfAbsent("potassium_carbonate", "K2CO3", 1164, Double.NaN, 0xe9e6dc, 2.43);
    public static final Substance SODIUM_CARBONATE =
            TRTRSubstances.defineIfAbsent("sodium_carbonate", "Na2CO3", 1124, Double.NaN, 0xf0f0ee, 2.54);
    public static final Substance POTASSIUM_SILICATE =
            TRTRSubstances.defineIfAbsent("potassium_silicate", "K2SiO3", 1249, Double.NaN, 0xcfe3d6, 2.3);
    public static final Substance SODIUM_SILICATE =
            TRTRSubstances.defineIfAbsent("sodium_silicate", "Na2SiO3", 1361, Double.NaN, 0xd6e6e3, 2.4);

    /** 氧化硼：硼硅玻璃的网络形成体（016 氧化物表）。 */
    public static final Substance BORON_TRIOXIDE =
            TRTRSubstances.defineIfAbsent("boron_trioxide", "B2O3", 723, 2133, 0xf2f2ee, 2.46);
    /** 硼砂（无水）：硼的来源。 */
    public static final Substance BORAX =
            TRTRSubstances.defineIfAbsent("borax", "Na2B4O7(H2O)10", 1016, Double.NaN, 0xf4f4f0, 1.73);
    /** 软锰矿：玻璃匠的肥皂。别的模块也登记它，id 相同。 */
    public static final Substance PYROLUSITE =
            TRTRSubstances.defineIfAbsent("pyrolusite", "MnO2", Double.NaN, 808, 0x2b2b30, 5.03);

    public static final Substance MANGANIC_OXIDE =
            TRTRSubstances.defineIfAbsent("manganic_oxide", "Mn2O3", Double.NaN, Double.NaN, 0x3a2418, 4.5);

    public static final Substance MANGANOUS_OXIDE =
            TRTRSubstances.defineIfAbsent("manganous_oxide", "MnO", 2218, Double.NaN, 0x4a6a4a, 5.43);

    private static Reaction.Condition above(double minTempK) {
        return new Reaction.Condition(minTempK, Double.MAX_VALUE, null);
    }

    private static Reaction.Condition below(double maxTempK) {
        return new Reaction.Condition(0, maxTempK, null);
    }

    /** CaO + H2O → Ca(OH)2（消化，放热；700 K 以上熟石灰反而分解，所以有上限）。 */
    public static final Reaction LIME_SLAKING = Reaction.of("lime_slaking")
            .reactant(TRTRSubstances.CALCIUM_OXIDE, 1)
            .reactant(TRTRSubstances.WATER, 1)
            .product(TRTRSubstances.CALCIUM_HYDROXIDE, 1)
            .condition(below(700)).build();

    /** Ca(OH)2 + CO2 → CaCO3 + H2O（砂浆吸收空气里的 CO2 硬化）。 */
    public static final Reaction LIME_CARBONATION = Reaction.of("lime_carbonation")
            .reactant(TRTRSubstances.CALCIUM_HYDROXIDE, 1)
            .reactant(TRTRSubstances.CARBON_DIOXIDE, 1)
            .product(TRTRSubstances.CALCIUM_CARBONATE, 1)
            .product(TRTRSubstances.WATER, 1)
            .condition(below(600)).build();

    /** Na2CO3 + SiO2 → Na2SiO3 + CO2。 */
    public static final Reaction SODA_GLASS = Reaction.of("soda_glass")
            .reactant(SODIUM_CARBONATE, 1)
            .reactant(TRTRSubstances.SILICA, 1)
            .product(SODIUM_SILICATE, 1)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(1100)).build();

    /** K2CO3 + SiO2 → K2SiO3 + CO2。 */
    public static final Reaction POTASH_GLASS = Reaction.of("potash_glass")
            .reactant(POTASSIUM_CARBONATE, 1)
            .reactant(TRTRSubstances.SILICA, 1)
            .product(POTASSIUM_SILICATE, 1)
            .product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(1100)).build();

    /** Ca(OH)2 → CaO + H2O（熟石灰进了玻璃窑先脱水，853 K 分解）。 */
    public static final Reaction LIME_DEHYDRATION = Reaction.of("lime_dehydration")
            .reactant(TRTRSubstances.CALCIUM_HYDROXIDE, 1)
            .product(TRTRSubstances.CALCIUM_OXIDE, 1).product(TRTRSubstances.WATER, 1)
            .condition(above(853)).build();

    /** Na2B4O7·10H2O + SiO2 → Na2SiO3 + 2B2O3 + 10H2O（硼砂先失去结晶水，再熔进石英，放出氧化硼）。 */
    public static final Reaction BORAX_GLASS = Reaction.of("borax_glass")
            .reactant(BORAX, 1).reactant(TRTRSubstances.SILICA, 1)
            .product(SODIUM_SILICATE, 1).product(BORON_TRIOXIDE, 2).product(TRTRSubstances.WATER, 10)
            .condition(above(1100)).build();

    /** 2MnO2 → 2MnO + O2（软锰矿在玻璃液里放氧，把绿色的亚铁氧化掉；锰留在玻璃里）。 */
    public static final Reaction PYROLUSITE_DECOMPOSITION = Reaction.of("pyrolusite_decomposition")
            .reactant(PYROLUSITE, 4)
            .product(MANGANIC_OXIDE, 2).product(TRTRSubstances.OXYGEN, 1)
            .condition(above(808)).build();

    /** 2Mn2O3 → 4MnO + O2：在炉渣、玻璃液的温度，锰以二价溶在里面最稳。 */
    public static final Reaction MANGANIC_DECOMPOSITION = Reaction.of("manganic_decomposition")
            .reactant(MANGANIC_OXIDE, 2)
            .product(MANGANOUS_OXIDE, 4).product(TRTRSubstances.OXYGEN, 1)
            .condition(above(1350)).build();

    /** 2NaCl + H2O + SiO2 → Na2SiO3 + 2HCl（盐釉：盐蒸气和窑气里的水汽在坯体表面成釉，放出氯化氢）。 */
    public static final Reaction SALT_GLAZING = Reaction.of("salt_glazing")
            .reactant(TRTRSubstances.defineIfAbsent("sodium_chloride", "NaCl", 1074, Double.NaN, 0xf4f4f4, 2.16), 2)
            .reactant(TRTRSubstances.WATER, 1).reactant(TRTRSubstances.SILICA, 1)
            .product(SODIUM_SILICATE, 1)
            .product(TRTRSubstances.defineIfAbsent("hydrochloric_acid", "HCl", 159, 188, 0xe8f0d8, Double.NaN), 2)
            .condition(above(1500)).build();

    /** 石灰窑：黏土杂质照常烧成，方解石分解。 */
    public static ReactionRegistry limeKilnRegistry() {
        return new ReactionRegistry().register(TRTRReactions.KAOLINITE_FIRING).register(TRTRReactions.MULLITE_FORMATION)
                .register(TRTRReactions.LIME_CALCINATION);
    }

    /** 玻璃窑：碱先与石英化合，石灰石分解，氧化钙再进入硅酸盐。 */
    public static ReactionRegistry glassRegistry() {
        return new ReactionRegistry().register(PYROLUSITE_DECOMPOSITION).register(MANGANIC_DECOMPOSITION).register(POTASH_GLASS).register(SODA_GLASS).register(BORAX_GLASS)
                .register(TRTRReactions.LIME_CALCINATION).register(LIME_DEHYDRATION)
                .register(TRTRReactions.SLAG_FORMATION);
    }

    public static List<Reaction> all() {
        return List.of(LIME_SLAKING, LIME_CARBONATION, SODA_GLASS, POTASH_GLASS, LIME_DEHYDRATION, BORAX_GLASS, PYROLUSITE_DECOMPOSITION, MANGANIC_DECOMPOSITION, SALT_GLAZING);
    }

    private LimeChemistry() {}
}

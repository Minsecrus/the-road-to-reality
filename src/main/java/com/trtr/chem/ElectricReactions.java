package com.trtr.chem;

import static com.trtr.chem.ElectricSubstances.*;
import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.List;

/**
 * 电化学与电炉反应（docs/016「电化学」和电弧炉的还原反应）。电化学反应只在电解槽里、有电流时发生，
 * 所以不进任何自发反应表：由 process.Electrolysis 按法拉第定律推进。
 */
public final class ElectricReactions {
    public static final Reaction WATER_ELECTROLYSIS = Reaction.of("water_electrolysis")
            .reactant(WATER, 2).product(HYDROGEN, 2).product(OXYGEN, 1).build();
    public static final Reaction CHLOR_ALKALI = Reaction.of("chlor_alkali")
            .reactant(SODIUM_CHLORIDE, 2).reactant(WATER, 2)
            .product(SODIUM_HYDROXIDE, 2).product(CHLORINE, 1).product(HYDROGEN, 1).build();
    public static final Reaction HALL_HEROULT = Reaction.of("hall_heroult")
            .reactant(ALUMINA, 2).reactant(CARBON, 3).product(ALUMINUM, 4).product(CARBON_DIOXIDE, 3).build();
    public static final Reaction DOWNS_SODIUM = Reaction.of("downs_sodium")
            .reactant(SODIUM_CHLORIDE, 2).product(SODIUM, 2).product(CHLORINE, 1).build();
    public static final Reaction MAGNESIUM_ELECTROLYSIS = Reaction.of("magnesium_electrolysis")
            .reactant(MAGNESIUM_CHLORIDE, 1).product(MAGNESIUM, 1).product(CHLORINE, 1).build();
    public static final Reaction ZINC_ELECTROWINNING = Reaction.of("zinc_electrowinning")
            .reactant(ZINC_SULFATE, 2).reactant(WATER, 2)
            .product(ZINC, 2).product(OXYGEN, 1).product(SULFURIC_ACID, 2).build();

    // —— 电镀（惰性阳极：金属从镀液里来）——
    public static final Reaction COPPER_PLATING = Reaction.of("copper_plating")
            .reactant(COPPER_SULFATE, 2).reactant(WATER, 2)
            .product(COPPER, 2).product(OXYGEN, 1).product(SULFURIC_ACID, 2).build();
    public static final Reaction NICKEL_PLATING = Reaction.of("nickel_plating")
            .reactant(NICKEL_SULFATE, 2).reactant(WATER, 2)
            .product(NICKEL, 2).product(OXYGEN, 1).product(SULFURIC_ACID, 2).build();
    public static final Reaction SILVER_PLATING = Reaction.of("silver_plating")
            .reactant(SILVER_NITRATE, 4).reactant(WATER, 2)
            .product(SILVER, 4).product(OXYGEN, 1).product(NITRIC_ACID, 4).build();
    public static final Reaction GOLD_PLATING = Reaction.of("gold_plating")
            .reactant(CHLOROAURIC_ACID, 2)
            .product(GOLD, 2).product(CHLORINE, 3).product(HYDROCHLORIC_ACID, 2).build();

    /** 银溶于稀硝酸：硝酸银的来路，也是把银和金分开的办法。 */
    public static final Reaction SILVER_IN_NITRIC = Reaction.of("silver_in_nitric")
            .reactant(SILVER, 3).reactant(NITRIC_ACID, 4)
            .product(SILVER_NITRATE, 3).product(SynthesisSubstances.NITRIC_OXIDE, 1).product(WATER, 2)
            .condition(new Reaction.Condition(273, 373, null)).build();
    /** 银镜反应：糖在氨水里把硝酸银还原成银，附在玻璃上（mineworks.SilveringRecipe）。 */
    public static final Reaction SILVER_MIRROR = Reaction.of("silver_mirror")
            .reactant(SILVER_NITRATE, 2).reactant(AMMONIA, 2).reactant(GLUCOSE, 1).reactant(WATER, 1)
            .product(SILVER, 2).product(GLUCONIC_ACID, 1).product(SynthesisSubstances.AMMONIUM_NITRATE, 2)
            .condition(new Reaction.Condition(273, 373, null)).build();

    // —— 电弧炉（docs/016 铁合金与磷）——
    public static final Reaction CHROMITE_REDUCTION = Reaction.of("chromite_reduction")
            .reactant(CHROMITE, 1).reactant(CARBON, 4)
            .product(IRON, 1).product(CHROMIUM, 2).product(CARBON_MONOXIDE, 4)
            // Chromic oxide gives way to carbon from about 1500 K, the spinel a little later: before manganese, and well before silica,
            // or the sand in the ore would eat the coke first.
            .condition(new Reaction.Condition(1650, Double.MAX_VALUE, null)).build();
    /** 块炼炉的木炭床上做（process.ShaftFurnace 按份额推进）。电弧炉里分两步：软锰矿 808 K 放氧成 MnO，MnO 再被碳还原。 */
    public static final Reaction MANGANESE_REDUCTION = Reaction.of("manganese_reduction")
            .reactant(PYROLUSITE, 1).reactant(CARBON, 2)
            .product(MANGANESE, 1).product(CARBON_MONOXIDE, 2)
            .condition(new Reaction.Condition(1500, Double.MAX_VALUE, null)).build();
    /** 电弧炉里铁矿直接被碳还原（赤铁矿用坩埚的那一条）：红土镍矿、软锰矿里带的铁就这样进铁合金。 */
    public static final Reaction MAGNETITE_CARBON_REDUCTION = Reaction.of("magnetite_carbon_reduction")
            .reactant(MAGNETITE, 1).reactant(CARBON, 4).product(IRON, 3).product(CARBON_MONOXIDE, 4)
            .condition(new Reaction.Condition(1500, Double.MAX_VALUE, null)).build();
    public static final Reaction PHOSPHORUS_FURNACE = Reaction.of("phosphorus_furnace")
            .reactant(TRICALCIUM_PHOSPHATE, 2).reactant(SILICA, 6).reactant(CARBON, 10)
            .product(CALCIUM_SILICATE, 6).product(PHOSPHORUS, 1).product(CARBON_MONOXIDE, 10)
            .condition(new Reaction.Condition(1700, Double.MAX_VALUE, null)).build();

    /** 合金废钢里的铬，氧化期烧进渣，渣发绿。 */
    public static final Reaction CHROMIUM_BLOW = Reaction.of("chromium_blow")
            .reactant(ElectricSubstances.CHROMIUM, 4).reactant(TRTRSubstances.OXYGEN, 3)
            .product(SynthesisSubstances.CHROMIA, 2).condition(new Reaction.Condition(1500, Double.MAX_VALUE, null)).build();

    /** 扩展点：往电弧炉的反应表末尾加一条（latechem 的重晶石还原、mineworks 的电石用）。 */
    private static final java.util.List<Reaction> ARC_EXTRAS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerArcReaction(Reaction reaction) {
        ARC_EXTRAS.add(reaction);
    }

    /**
     * 电弧炉里自发进行的反应，好还原的排前面：先脱水分解，再还原镍、铁、锰、铬，磷，最后才轮到硅——
     * 炭给得刚好时硅石留在渣里，炭多了才进金属（硅铁）。
     */
    public static ReactionRegistry arcFurnace() {
        ReactionRegistry registry = new ReactionRegistry();
        for (Reaction reaction : List.of(IronChemistry.GOETHITE_DEHYDRATION, IronChemistry.SIDERITE_DECOMPOSITION,
                LimeChemistry.PYROLUSITE_DECOMPOSITION, LimeChemistry.MANGANIC_DECOMPOSITION, com.trtr.process.geo.GeoReactions.GARNIERITE_ROASTING,
                com.trtr.process.geo.GeoReactions.NICKEL_REDUCTION, TRTRReactions.HEMATITE_CARBOTHERMAL, MAGNETITE_CARBON_REDUCTION,
                IronChemistry.DIRECT_REDUCTION, IronworksChemistry.MANGANOUS_REDUCTION, CHROMITE_REDUCTION, PHOSPHORUS_FURNACE)) {
            registry.register(reaction);
        }
        for (Reaction reaction : ARC_EXTRAS) {
            registry.register(reaction);
        }
        registry.register(IronworksChemistry.SILICA_REDUCTION);
        return registry;
    }

    /** 不用碳、受热自己就分解的。 */
    public static ReactionRegistry decompositions() {
        ReactionRegistry registry = new ReactionRegistry();
        for (Reaction reaction : List.of(IronChemistry.GOETHITE_DEHYDRATION, IronChemistry.SIDERITE_DECOMPOSITION, LimeChemistry.PYROLUSITE_DECOMPOSITION,
                LimeChemistry.MANGANIC_DECOMPOSITION)) registry.register(reaction);
        return registry;
    }

    public static List<Reaction> all() {
        return List.of(WATER_ELECTROLYSIS, CHLOR_ALKALI, HALL_HEROULT, DOWNS_SODIUM, MAGNESIUM_ELECTROLYSIS,
                ZINC_ELECTROWINNING, COPPER_PLATING, NICKEL_PLATING, SILVER_PLATING, GOLD_PLATING,
                SILVER_IN_NITRIC, SILVER_MIRROR,
                CHROMITE_REDUCTION, MANGANESE_REDUCTION, MAGNETITE_CARBON_REDUCTION, PHOSPHORUS_FURNACE, CHROMIUM_BLOW);
    }

    private ElectricReactions() {}
}

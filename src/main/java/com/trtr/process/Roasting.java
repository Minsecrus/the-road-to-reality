package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 焙烧（docs/019 焙烧；反应见 docs/016）：脱硫、磁化，以及最原始的堆烧。
 * 陶窑自带的规则只认孔雀石、辉铜矿和陨硫铁，这里补上黄铜矿、黄铁矿、方铅矿、闪锌矿。
 */
public final class Roasting {
    /** 4CuFeS2 + 13O2 → 4CuO + 2Fe2O3 + 8SO2。 */
    public static final Reaction CHALCOPYRITE_ROASTING = Reaction.of("chalcopyrite_roasting")
            .reactant(DressingSubstances.CHALCOPYRITE, 4).reactant(TRTRSubstances.OXYGEN, 13)
            .product(TRTRSubstances.COPPER_OXIDE, 4).product(TRTRSubstances.HEMATITE, 2)
            .product(TRTRSubstances.SULFUR_DIOXIDE, 8)
            .condition(new Reaction.Condition(900, 1400, null)).build();

    /** 4FeS2 + 11O2 → 2Fe2O3 + 8SO2。 */
    public static final Reaction PYRITE_ROASTING = Reaction.of("pyrite_roasting")
            .reactant(DressingSubstances.PYRITE, 4).reactant(TRTRSubstances.OXYGEN, 11)
            .product(TRTRSubstances.HEMATITE, 2).product(TRTRSubstances.SULFUR_DIOXIDE, 8)
            .condition(new Reaction.Condition(700, Double.MAX_VALUE, null)).build();

    /** 2PbS + 3O2 → 2PbO + 2SO2。 */
    public static final Reaction GALENA_ROASTING = Reaction.of("galena_roasting")
            .reactant(DressingSubstances.GALENA, 2).reactant(TRTRSubstances.OXYGEN, 3)
            .product(DressingSubstances.LITHARGE, 2).product(TRTRSubstances.SULFUR_DIOXIDE, 2)
            .condition(new Reaction.Condition(870, 1100, null)).build(); // it catches at about 600 °C: a campfire will do

    /** 2ZnS + 3O2 → 2ZnO + 2SO2。 */
    public static final Reaction SPHALERITE_ROASTING = Reaction.of("sphalerite_roasting")
            .reactant(DressingSubstances.SPHALERITE, 2).reactant(TRTRSubstances.OXYGEN, 3)
            .product(DressingSubstances.ZINC_OXIDE, 2).product(TRTRSubstances.SULFUR_DIOXIDE, 2)
            .condition(new Reaction.Condition(1100, Double.MAX_VALUE, null)).build();

    /** 2FeAsS + 5O2 → Fe2O3 + As2O3 + 2SO2（016 arsenopyrite_roasting；砒霜随烟走，要沉降烟道）。 */
    public static final Substance ARSENOPYRITE = TRTRSubstances.defineIfAbsent("arsenopyrite", "FeAsS", Double.NaN, Double.NaN, 0xb8b8b0, 6.1);
    public static final Substance ARSENIC_TRIOXIDE = TRTRSubstances.defineIfAbsent("arsenic_trioxide", "As2O3", 585, 738, 0xf4f4f0, 3.74);
    public static final Reaction ARSENOPYRITE_ROASTING = Reaction.of("arsenopyrite_roasting")
            .reactant(ARSENOPYRITE, 2).reactant(TRTRSubstances.OXYGEN, 5)
            .product(TRTRSubstances.HEMATITE, 1).product(ARSENIC_TRIOXIDE, 1).product(TRTRSubstances.SULFUR_DIOXIDE, 2)
            .condition(new Reaction.Condition(800, Double.MAX_VALUE, null)).build();

    private static final double EXCESS_AIR_MOL = 1.0e6;
    private static final ReactionRegistry REGISTRY = TRTRReactions.kilnRegistry()
            .register(CHALCOPYRITE_ROASTING).register(PYRITE_ROASTING)
            .register(GALENA_ROASTING).register(SPHALERITE_ROASTING)
            .register(com.trtr.process.geo.GeoReactions.PENTLANDITE_ROASTING)
            .register(com.trtr.chem.RareMetals.MOLYBDENITE_ROASTING);

    /** 扩展点：窑和多膛炉里都要跟着烧的硫化物（闪锌矿里的锗、铟、镓）。 */
    public static void registerRoasting(Reaction reaction) {
        REGISTRY.register(reaction);
        HEARTH.register(reaction);
    }

    // —— 多膛炉（019 焙烧：M4，尾气够浓可制酸） ——
    /** 耙臂的驱动功率与每份料走完各层炉膛的秒数。 */
    public static final double HEARTH_WATTS = 500;
    public static final double HEARTH_SECONDS = 20;
    /** 上层炉膛 1000 K（方铅矿、黄铜矿脱硫），下层 1150 K（闪锌矿）。料层薄、逐层耙落，烧得透。 */
    public static final double HEARTH_UPPER_K = 1000;
    public static final double HEARTH_LOWER_K = 1150;
    private static final ReactionRegistry HEARTH = TRTRReactions.kilnRegistry()
            .register(CHALCOPYRITE_ROASTING).register(PYRITE_ROASTING)
            .register(GALENA_ROASTING).register(SPHALERITE_ROASTING).register(ARSENOPYRITE_ROASTING)
            .register(com.trtr.chem.BronzeReactions.TENNANTITE_ROASTING)
            .register(com.trtr.process.geo.GeoReactions.PENTLANDITE_ROASTING)
            .register(com.trtr.chem.RareMetals.MOLYBDENITE_ROASTING);

    /** 多膛炉的结果：焙砂，和从炉顶出去的烟气（SO2 与升华的 As2O3）。 */
    public record HearthRoast(Mixture calcine, Mixture gas) {}

    /** 含硫化物（含硫不含氧的矿物）才烧得起来。 */
    public static boolean selfBurning(Mixture ore) {
        return hasNewSulfide(ore) || ore.contains(ARSENOPYRITE) || ore.contains(com.trtr.chem.BronzeSubstances.TENNANTITE) || ore.contains(com.trtr.process.geo.GeoSubstances.get("pentlandite")) || ore.contains(TRTRSubstances.byId("chalcocite"))
                || ore.contains(TRTRSubstances.byId("troilite"));
    }

    /** 多膛炉：先过 1000 K 的上层，再过 1150 K 的下层，全部烧透。 */
    public static HearthRoast hearth(Mixture ore) {
        Mixture gas = Mixture.empty(Heat.AMBIENT_K);
        Mixture solids = ore;
        for (double kelvin : new double[] {HEARTH_UPPER_K, HEARTH_LOWER_K}) {
            Mixture settled = HEARTH.settle(solids.atTemperature(kelvin).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL));
            gas = gas.plus(TRTRSubstances.SULFUR_DIOXIDE, settled.amountOf(TRTRSubstances.SULFUR_DIOXIDE))
                    .plus(ARSENIC_TRIOXIDE, settled.amountOf(ARSENIC_TRIOXIDE));
            solids = settled.filter(substance -> substance != TRTRSubstances.OXYGEN && substance != ARSENIC_TRIOXIDE)
                    .withoutGases().atTemperature(Heat.AMBIENT_K);
        }
        return new HearthRoast(solids, gas);
    }

    /**
     * 磁化焙烧的过烧（019 焙烧·磁化）：1100 K 以上、炭又有富余时，磁铁矿接着被还原成没有磁性的方铁矿
     * （2Fe3O4 + C → 6FeO + CO2，即 016 的 boudouard 与 magnetite_to_wustite）。
     */
    public static final double OVER_ROAST_K = 1100;
    public static final double MAGNETITE_PER_CARBON = 2;

    /** 磁化焙烧的温度下限（016 hematite_to_magnetite）。 */
    public static final double MAGNETISE_K = 700;
    /** 6Fe2O3 + C → 4Fe3O4 + CO2（016 的 boudouard 与 hematite_to_magnetite 相加）：一份炭带得动六份赤铁矿。 */
    public static final double HEMATITE_PER_CARBON = 6;

    // —— 堆烧 ——
    /** 矿垛靠自己的硫烧着，温度到不了闪锌矿脱硫的 1100 K。 */
    public static final double HEAP_K = 950;
    /** 垛的外壳烧不透。 */
    public static final double HEAP_COMPLETENESS = 0.85;
    /** 粗粒矿垛烧完的秒数；粒度越细越快。 */
    public static final int HEAP_SECONDS = 600;
    /** 一份木柴引得着这么多份矿。 */
    public static final int HEAP_ORE_PER_FIREWOOD = 4;
    public static final int HEAP_CAPACITY = 16;

    /** 焙烧结果：留下的固体和放出的 SO2（mol）。 */
    public record Roast(Mixture solids, double sulfurDioxide) {}

    public static java.util.List<Reaction> all() {
        return java.util.List.of(CHALCOPYRITE_ROASTING, PYRITE_ROASTING, GALENA_ROASTING, SPHALERITE_ROASTING, com.trtr.chem.RareMetals.MOLYBDENITE_ROASTING);
    }

    /** 这份料里有没有本类新增的硫化矿（窑里的规则据此接管）。 */
    public static boolean hasNewSulfide(Mixture ore) {
        return ore.contains(DressingSubstances.CHALCOPYRITE) || ore.contains(DressingSubstances.PYRITE)
                || ore.contains(DressingSubstances.GALENA) || ore.contains(DressingSubstances.SPHALERITE)
                || ore.contains(com.trtr.chem.RareMetals.MOLYBDENITE);
    }

    /** 充足空气里在该温度下烧到稳态。 */
    public static Roast fire(Mixture charge, double temperatureK) {
        Mixture hot = charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL);
        Mixture settled = REGISTRY.settle(hot);
        Mixture solids = settled.filter(substance -> substance != TRTRSubstances.OXYGEN).withoutGases()
                .atTemperature(Heat.AMBIENT_K);
        return new Roast(solids, settled.amountOf(TRTRSubstances.SULFUR_DIOXIDE));
    }

    /** 堆烧：85% 的料在 950 K 烧透，其余原样留下。 */
    public static Roast heap(Mixture ore) {
        Roast burnt = fire(ore.scaled(HEAP_COMPLETENESS), HEAP_K);
        return new Roast(burnt.solids().plusAll(ore.scaled(1 - HEAP_COMPLETENESS)), burnt.sulfurDioxide());
    }

    public static int heapSeconds(GrainSize grain) {
        return (int) Math.ceil(HEAP_SECONDS / grain.reactionRate());
    }

    public static int heapFirewoodNeeded(int oreItems) {
        return Math.max(1, (oreItems + HEAP_ORE_PER_FIREWOOD - 1) / HEAP_ORE_PER_FIREWOOD);
    }

    /**
     * 磁化焙烧：掺了炭的料在 700 K 以上，赤铁矿还原成磁铁矿。炭不够就只变一部分；
     * 剩下的炭在窑里烧掉。温度不够原样返回（炭也留着）。
     */
    public static Mixture magnetise(Mixture charge, double temperatureK) {
        double carbon = charge.amountOf(TRTRSubstances.CARBON);
        if (temperatureK < MAGNETISE_K || carbon <= 0) {
            return charge;
        }
        double converted = Math.min(charge.amountOf(TRTRSubstances.HEMATITE), carbon * HEMATITE_PER_CARBON);
        Mixture roasted = charge.plus(TRTRSubstances.HEMATITE, -converted)
                .plus(TRTRSubstances.MAGNETITE, converted * 2 / 3)
                .plus(TRTRSubstances.CARBON, -carbon);
        double spare = carbon - converted / HEMATITE_PER_CARBON;
        if (temperatureK < OVER_ROAST_K || spare <= 1e-9) {
            return roasted;
        }
        double reduced = Math.min(roasted.amountOf(TRTRSubstances.MAGNETITE), spare * MAGNETITE_PER_CARBON);
        return roasted.plus(TRTRSubstances.MAGNETITE, -reduced).plus(com.trtr.chem.IronChemistry.WUSTITE, reduced * 3);
    }

    private Roasting() {}
}

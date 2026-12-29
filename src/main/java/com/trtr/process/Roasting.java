package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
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
            .condition(new Reaction.Condition(900, 1100, null)).build();

    /** 2ZnS + 3O2 → 2ZnO + 2SO2。 */
    public static final Reaction SPHALERITE_ROASTING = Reaction.of("sphalerite_roasting")
            .reactant(DressingSubstances.SPHALERITE, 2).reactant(TRTRSubstances.OXYGEN, 3)
            .product(DressingSubstances.ZINC_OXIDE, 2).product(TRTRSubstances.SULFUR_DIOXIDE, 2)
            .condition(new Reaction.Condition(1100, Double.MAX_VALUE, null)).build();

    private static final double EXCESS_AIR_MOL = 1.0e6;
    private static final ReactionRegistry REGISTRY = TRTRReactions.kilnRegistry()
            .register(CHALCOPYRITE_ROASTING).register(PYRITE_ROASTING)
            .register(GALENA_ROASTING).register(SPHALERITE_ROASTING);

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
        return java.util.List.of(CHALCOPYRITE_ROASTING, PYRITE_ROASTING, GALENA_ROASTING, SPHALERITE_ROASTING);
    }

    /** 这份料里有没有本类新增的硫化矿（窑里的规则据此接管）。 */
    public static boolean hasNewSulfide(Mixture ore) {
        return ore.contains(DressingSubstances.CHALCOPYRITE) || ore.contains(DressingSubstances.PYRITE)
                || ore.contains(DressingSubstances.GALENA) || ore.contains(DressingSubstances.SPHALERITE);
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
        return charge.plus(TRTRSubstances.HEMATITE, -converted)
                .plus(TRTRSubstances.MAGNETITE, converted * 2 / 3)
                .plus(TRTRSubstances.CARBON, -carbon);
    }

    private Roasting() {}
}

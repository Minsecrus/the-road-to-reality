package com.trtr.vacuum;

import static com.trtr.chem.TRTRSubstances.*;

import java.util.List;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;

/** 做灯丝和电子管要添的物质和反应。钨、钼、钡、镍各有来路，这里只补氩和钍。 */
public final class VacuumChemistry {
    private static final double NA = Double.NaN;
    /** 空气里 0.93% 是氩，液态空气分馏时从中段抽出来。 */
    public static final Substance ARGON = defineIfAbsent("argon", "Ar", 84, 87, 0xc8b8e8, NA);
    /** 做煤气灯纱罩的大宗商品；掺进三氧化钨里，还原时变成二氧化钍，拉出的丝不长粗晶，也发射得早。 */
    public static final Substance THORIUM_NITRATE = defineIfAbsent("thorium_nitrate", "Th(NO3)4", NA, NA, 0xf2f2ec, 2.8);
    public static final Substance THORIUM_DIOXIDE = defineIfAbsent("thorium_dioxide", "ThO2", 3663, NA, 0xf4f4f0, 10.0);
    public static final Substance CALCIUM_TUNGSTATE = com.trtr.process.geo.GeoSubstances.get("scheelite");

    /** Th(NO3)4 → ThO2 + 4NO2 + O2。 */
    public static final Reaction THORIUM_NITRATE_CALCINATION = Reaction.of("thorium_nitrate_calcination")
            .condition(new Reaction.Condition(750, Double.MAX_VALUE, null))
            .reactant(THORIUM_NITRATE, 1).product(THORIUM_DIOXIDE, 1).product(SynthesisSubstances.NITROGEN_DIOXIDE, 4).product(OXYGEN, 1).build();
    /** 2W + 3O2 → 2WO3：红热的钨条断了氢气。 */
    public static final Reaction TUNGSTEN_BURNING = Reaction.of("tungsten_burning").condition(new Reaction.Condition(700, Double.MAX_VALUE, null))
            .reactant(SynthesisSubstances.TUNGSTEN, 2).reactant(OXYGEN, 3).product(SynthesisSubstances.TUNGSTEN_TRIOXIDE, 2).build();
    /** 2Mo + 3O2 → 2MoO3。 */
    public static final Reaction MOLYBDENUM_BURNING = Reaction.of("molybdenum_burning").condition(new Reaction.Condition(700, Double.MAX_VALUE, null))
            .reactant(RareMetals.MOLYBDENUM, 2).reactant(OXYGEN, 3).product(RareMetals.MOLYBDENUM_TRIOXIDE, 2).build();

    private static final Reaction.Condition LIQUOR = new Reaction.Condition(273, 373, null);
    /** WO3 + 2NaOH → Na2WO4 + H2O。白钨矿来的三氧化钨，要做荧光粉先溶进碱里。 */
    public static final Reaction TUNGSTATE_LIQUOR = Reaction.of("tungstate_liquor").condition(LIQUOR)
            .reactant(SynthesisSubstances.TUNGSTEN_TRIOXIDE, 1).reactant(FluidSubstances.SODIUM_HYDROXIDE, 2)
            .product(RareMetals.SODIUM_TUNGSTATE, 1).product(WATER, 1).build();
    /** Na2WO4 + CaCl2 → CaWO4↓ + 2NaCl：沉出来的钨酸钙就是荧光屏上的粉。 */
    public static final Reaction CALCIUM_TUNGSTATE_PRECIPITATION = Reaction.of("calcium_tungstate_precipitation").condition(LIQUOR)
            .reactant(RareMetals.SODIUM_TUNGSTATE, 1).reactant(FluidSubstances.CALCIUM_CHLORIDE, 1)
            .product(CALCIUM_TUNGSTATE, 1).product(FluidSubstances.SODIUM_CHLORIDE, 2).build();

    public static List<Reaction> all() {
        return List.of(TUNGSTATE_LIQUOR, CALCIUM_TUNGSTATE_PRECIPITATION, THORIUM_NITRATE_CALCINATION, TUNGSTEN_BURNING, MOLYBDENUM_BURNING);
    }

    /** 红热的钨、钼条敞在空气里烧成氧化物；氧化钍不动。 */
    public static Mixture burnt(Mixture bar) {
        double tungsten = bar.amountOf(SynthesisSubstances.TUNGSTEN), molybdenum = bar.amountOf(RareMetals.MOLYBDENUM);
        return bar.plus(SynthesisSubstances.TUNGSTEN, -tungsten).plus(SynthesisSubstances.TUNGSTEN_TRIOXIDE, tungsten)
                .plus(RareMetals.MOLYBDENUM, -molybdenum).plus(RareMetals.MOLYBDENUM_TRIOXIDE, molybdenum);
    }

    /** 能点得着、烧得热的气：氢、一氧化碳、甲烷，焦炉煤气、水煤气都行。 */
    public static double fuel(Mixture gas) {
        return gas.amountOf(HYDROGEN) + gas.amountOf(CARBON_MONOXIDE) + gas.amountOf(IronworksChemistry.METHANE);
    }

    private VacuumChemistry() {}
}

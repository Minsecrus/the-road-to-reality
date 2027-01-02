package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.ANHYDRITE;
import static com.trtr.chem.FluidSubstances.CALCIUM_CHLORIDE;
import static com.trtr.chem.FluidSubstances.COPPER_SULFATE;
import static com.trtr.chem.FluidSubstances.FERROUS_SULFATE;
import static com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID;
import static com.trtr.chem.FluidSubstances.SODIUM_BICARBONATE;
import static com.trtr.chem.FluidSubstances.SODIUM_CARBONATE;
import static com.trtr.chem.FluidSubstances.SODIUM_SULFATE;
import static com.trtr.chem.FluidSubstances.SULFURIC_ACID;
import static com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE;
import static com.trtr.chem.TRTRSubstances.CALCIUM_HYDROXIDE;
import static com.trtr.chem.TRTRSubstances.CARBON_DIOXIDE;
import static com.trtr.chem.TRTRSubstances.COPPER_OXIDE;
import static com.trtr.chem.TRTRSubstances.WATER;

import java.util.List;

/**
 * 天然水里的钙和它怎么除掉，废水里的重金属怎么沉下来（docs/058 水质）。
 *
 * <p>硬度分两半。碳酸盐的那一半是重碳酸钙：烧开就分解，或者加石灰沉掉。硫酸盐的那一半烧不掉，要加纯碱。镁不分开记，折在钙里。
 * 重金属遇石灰成氢氧化物沉下；氢氧化物晾一晾、烤一烤就脱水，这里直接记成氧化物。
 */
public final class WaterChemistry {
    /** 只在水里有：水一干就分解。 */
    public static final Substance CALCIUM_BICARBONATE = shared("calcium_bicarbonate", "Ca(HCO3)2", 0xf4f4ee, 2.7);

    private static final Reaction.Condition IN_WATER = new Reaction.Condition(273, 373, null);

    /** Ca(HCO3)2 + Ca(OH)2 → 2CaCO3 + 2H2O（Clark 1841 年的石灰软化法）。 */
    public static final Reaction LIME_SOFTENING = Reaction.of("lime_softening").condition(IN_WATER)
            .reactant(CALCIUM_BICARBONATE, 1).reactant(CALCIUM_HYDROXIDE, 1).product(CALCIUM_CARBONATE, 2).product(WATER, 2).build();
    /** Ca(HCO3)2 + Na2CO3 → CaCO3 + 2NaHCO3。 */
    public static final Reaction SODA_SOFTENING = Reaction.of("soda_softening").condition(IN_WATER)
            .reactant(CALCIUM_BICARBONATE, 1).reactant(SODIUM_CARBONATE, 1).product(CALCIUM_CARBONATE, 1).product(SODIUM_BICARBONATE, 2).build();
    /** CaSO4 + Na2CO3 → CaCO3 + Na2SO4（Porter 1876 年的石灰纯碱法）。 */
    public static final Reaction GYPSUM_SOFTENING = Reaction.of("gypsum_softening").condition(IN_WATER)
            .reactant(ANHYDRITE, 1).reactant(SODIUM_CARBONATE, 1).product(CALCIUM_CARBONATE, 1).product(SODIUM_SULFATE, 1).build();
    /** Ca(HCO3)2 → CaCO3 + CO2 + H2O：水壶里的水垢。 */
    public static final Reaction BOILED_SCALE = Reaction.of("boiled_scale").condition(new Reaction.Condition(345, 373, null))
            .reactant(CALCIUM_BICARBONATE, 1).product(CALCIUM_CARBONATE, 1).product(CARBON_DIOXIDE, 1).product(WATER, 1).build();
    /** 天然水自己带的碱：中和掉最先来的那点酸。 */
    public static final Reaction ALKALINITY_SULFURIC = Reaction.of("alkalinity_sulfuric").condition(IN_WATER)
            .reactant(CALCIUM_BICARBONATE, 1).reactant(SULFURIC_ACID, 1).product(ANHYDRITE, 1).product(CARBON_DIOXIDE, 2).product(WATER, 2).build();
    public static final Reaction ALKALINITY_HYDROCHLORIC = Reaction.of("alkalinity_hydrochloric").condition(IN_WATER)
            .reactant(CALCIUM_BICARBONATE, 1).reactant(HYDROCHLORIC_ACID, 2).product(CALCIUM_CHLORIDE, 1).product(CARBON_DIOXIDE, 2).product(WATER, 2).build();

    public static final Reaction COPPER_LIMED = Reaction.of("copper_limed").condition(IN_WATER)
            .reactant(COPPER_SULFATE, 1).reactant(CALCIUM_HYDROXIDE, 1).product(COPPER_OXIDE, 1).product(ANHYDRITE, 1).product(WATER, 1).build();
    public static final Reaction ZINC_LIMED = Reaction.of("zinc_limed").condition(IN_WATER)
            .reactant(zincSulfate(), 1).reactant(CALCIUM_HYDROXIDE, 1).product(zincOxide(), 1).product(ANHYDRITE, 1).product(WATER, 1).build();
    public static final Reaction IRON_LIMED = Reaction.of("iron_limed").condition(IN_WATER)
            .reactant(FERROUS_SULFATE, 1).reactant(CALCIUM_HYDROXIDE, 1).product(IronworksChemistry.WUSTITE, 1).product(ANHYDRITE, 1).product(WATER, 1).build();

    static {
        Solubility.register(CALCIUM_BICARBONATE, 16, 16);
        all().forEach(FluidReactions::append);
    }

    private static Substance zincSulfate() {
        return ElectricSubstances.ZINC_SULFATE;
    }

    private static Substance zincOxide() {
        return LeadSilverSubstances.ZINC_OXIDE;
    }

    private static Substance shared(String id, String formula, int color, double density) {
        Substance existing = TRTRSubstances.byId(id);
        return existing != null ? existing : TRTRSubstances.define(id, formula, Double.NaN, Double.NaN, color, density);
    }

    public static List<Reaction> all() {
        return List.of(ALKALINITY_SULFURIC, ALKALINITY_HYDROCHLORIC, LIME_SOFTENING, SODA_SOFTENING, GYPSUM_SOFTENING, BOILED_SCALE, COPPER_LIMED, ZINC_LIMED, IRON_LIMED);
    }

    /** 装载类，登记物质和反应。 */
    public static void init() {}

    private WaterChemistry() {}
}

package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.SynthesisSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 合成与轻金属模块的反应（docs/016）。每台设备有自己的注册表；顺序即优先级。
 * 压力条件（合成氨 ≥ 150 atm）不在 {@link Reaction.Condition} 里，由 process.AmmoniaLoop 判断。
 */
public final class SynthesisReactions {
    private static final List<Reaction> ALL = new ArrayList<>();
    private static final double MAX = Double.MAX_VALUE;

    private static Reaction add(Reaction reaction) {
        ALL.add(reaction);
        return reaction;
    }

    private static Reaction.Condition window(double min, double max) {
        return new Reaction.Condition(min, max, null);
    }

    // —— 合成气 ——
    public static final double WATER_GAS_K = 1100;
    public static final double SHIFT_MIN_K = 600;
    public static final double SHIFT_MAX_K = 750;
    public static final Reaction WATER_GAS = add(Reaction.of("water_gas").condition(window(WATER_GAS_K, MAX))
            .reactant(CARBON, 1).reactant(WATER, 1).product(CARBON_MONOXIDE, 1).product(HYDROGEN, 1).build());
    public static final Reaction CARBON_COMBUSTION = add(Reaction.of("carbon_combustion").condition(window(700, 1200))
            .reactant(CARBON, 1).reactant(OXYGEN, 1).product(CARBON_DIOXIDE, 1).build());
    public static final Reaction CO_FORMATION = add(Reaction.of("co_formation").condition(window(1200, MAX))
            .reactant(CARBON, 2).reactant(OXYGEN, 1).product(CARBON_MONOXIDE, 2).build());
    public static final Reaction WATER_GAS_SHIFT = add(Reaction.of("water_gas_shift")
            .condition(new Reaction.Condition(SHIFT_MIN_K, SHIFT_MAX_K, MAGNETITE))
            .reactant(CARBON_MONOXIDE, 1).reactant(WATER, 1).product(CARBON_DIOXIDE, 1).product(HYDROGEN, 1).build());
    /** 碱液吸收 CO2。 */
    public static final Reaction CAUSTIC_CARBONATION = add(Reaction.of("caustic_carbonation").condition(window(273, 373))
            .reactant(SODIUM_HYDROXIDE, 2).reactant(CARBON_DIOXIDE, 1).product(SODIUM_CARBONATE, 1).product(WATER, 1).build());

    // —— 氨与硝酸 ——
    public static final double HABER_MIN_K = 650;
    public static final double HABER_MAX_K = 800;
    public static final double HABER_MIN_ATM = 150;
    public static final Reaction HABER = add(Reaction.of("haber").condition(new Reaction.Condition(HABER_MIN_K, HABER_MAX_K, IRON))
            .reactant(NITROGEN, 1).reactant(HYDROGEN, 3).product(AMMONIA, 2).build());
    public static final double BURNER_MIN_K = 1000;
    public static final double BURNER_MAX_K = 1200;
    public static final Reaction AMMONIA_OXIDATION = add(Reaction.of("ammonia_oxidation")
            .condition(new Reaction.Condition(BURNER_MIN_K, BURNER_MAX_K, PLATINUM))
            .reactant(AMMONIA, 4).reactant(OXYGEN, 5).product(NITRIC_OXIDE, 4).product(WATER, 6).build());
    public static final Reaction NITRIC_OXIDE_OXIDATION = add(Reaction.of("nitric_oxide_oxidation").condition(window(0, 420))
            .reactant(NITRIC_OXIDE, 2).reactant(OXYGEN, 1).product(NITROGEN_DIOXIDE, 2).build());
    public static final Reaction NITRIC_ABSORPTION = add(Reaction.of("nitric_absorption").condition(window(273, 330))
            .reactant(NITROGEN_DIOXIDE, 3).reactant(WATER, 1).product(NITRIC_ACID, 2).product(NITRIC_OXIDE, 1).build());
    public static final Reaction AMMONIUM_NITRATE_FORMATION = add(Reaction.of("ammonium_nitrate_formation").condition(window(273, 373))
            .reactant(AMMONIA, 1).reactant(NITRIC_ACID, 1).product(AMMONIUM_NITRATE, 1).build());
    public static final Reaction AMMONIUM_SULFATE_FORMATION = add(Reaction.of("ammonium_sulfate_formation").condition(window(273, 373))
            .reactant(AMMONIA, 2).reactant(SULFURIC_ACID, 1).product(AMMONIUM_SULFATE, 1).build());

    // —— 铝 ——
    public static final double DIGESTION_K = 420;
    public static final double PRECIPITATION_MAX_K = 340;
    public static final double CALCINATION_K = 1300;
    public static final double FLUORITE_K = 450;
    public static final Reaction BAYER_DIGESTION = add(Reaction.of("bayer_digestion").condition(window(DIGESTION_K, MAX))
            .reactant(GIBBSITE, 1).reactant(SODIUM_HYDROXIDE, 1).product(SODIUM_ALUMINATE, 1).product(WATER, 2).build());
    /** 晶种（已有的氢氧化铝）在场才析出。 */
    public static final Reaction BAYER_PRECIPITATION = add(Reaction.of("bayer_precipitation")
            .condition(new Reaction.Condition(273, PRECIPITATION_MAX_K, GIBBSITE))
            .reactant(SODIUM_ALUMINATE, 1).reactant(WATER, 2).product(GIBBSITE, 1).product(SODIUM_HYDROXIDE, 1).build());
    public static final Reaction ALUMINA_CALCINATION = add(Reaction.of("alumina_calcination").condition(window(CALCINATION_K, MAX))
            .reactant(GIBBSITE, 2).product(ALUMINA, 1).product(WATER, 3).build());
    public static final Reaction HYDROFLUORIC_FROM_FLUORITE = add(Reaction.of("hydrofluoric_from_fluorite").condition(window(FLUORITE_K, MAX))
            .reactant(FLUORITE, 1).reactant(SULFURIC_ACID, 1).product(ANHYDRITE, 1).product(HYDROFLUORIC_ACID, 2).build());
    public static final Reaction CRYOLITE_SYNTHESIS = add(Reaction.of("cryolite_synthesis").condition(window(273, 373))
            .reactant(GIBBSITE, 1).reactant(HYDROFLUORIC_ACID, 6).reactant(SODIUM_HYDROXIDE, 3)
            .product(CRYOLITE, 1).product(WATER, 6).build());

    // —— 铝热与钨 ——
    public static final double THERMITE_K = 2700;
    public static final double TUNGSTEN_REDUCTION_K = 1100;
    public static final Reaction THERMITE_IRON = add(Reaction.of("thermite_iron")
            .reactant(HEMATITE, 1).reactant(ALUMINUM, 2).product(IRON, 2).product(ALUMINA, 1).build());
    public static final Reaction THERMITE_CHROMIUM = add(Reaction.of("thermite_chromium")
            .reactant(CHROMIA, 1).reactant(ALUMINUM, 2).product(CHROMIUM, 2).product(ALUMINA, 1).build());
    public static final Reaction THERMITE_MANGANESE = add(Reaction.of("thermite_manganese")
            .reactant(PYROLUSITE, 3).reactant(ALUMINUM, 4).product(MANGANESE, 3).product(ALUMINA, 2).build());
    public static final Reaction THERMITE_CHROMITE = add(Reaction.of("thermite_chromite")
            .reactant(CHROMITE, 3).reactant(ALUMINUM, 8).product(IRON, 3).product(CHROMIUM, 6).product(ALUMINA, 4).build());
    public static final Reaction THERMITE_VANADIUM = add(Reaction.of("thermite_vanadium")
            .reactant(VANADIUM_PENTOXIDE, 3).reactant(ALUMINUM, 10).product(VANADIUM, 6).product(ALUMINA, 5).build());
    public static final Reaction TUNGSTEN_REDUCTION = add(Reaction.of("tungsten_reduction").condition(window(TUNGSTEN_REDUCTION_K, MAX))
            .reactant(TUNGSTEN_TRIOXIDE, 1).reactant(HYDROGEN, 3).product(TUNGSTEN, 1).product(WATER, 3).build());
    /** 黑钨矿直接氢还原成钨铁粉。 */
    public static final Reaction WOLFRAMITE_REDUCTION = add(Reaction.of("wolframite_reduction").condition(window(TUNGSTEN_REDUCTION_K, MAX))
            .reactant(WOLFRAMITE, 1).reactant(HYDROGEN, 4).product(IRON, 1).product(TUNGSTEN, 1).product(WATER, 4).build());

    private static ReactionRegistry registry(Reaction... reactions) {
        ReactionRegistry registry = new ReactionRegistry();
        for (Reaction reaction : reactions) {
            registry.register(reaction);
        }
        return registry;
    }

    /** 铝热剂点着后：铬铁矿、氧化铬、软锰矿、赤铁矿依次被铝还原。 */
    public static final ReactionRegistry THERMITE = registry(THERMITE_CHROMITE, THERMITE_CHROMIUM, THERMITE_MANGANESE, THERMITE_IRON,
            THERMITE_VANADIUM);
    /** 管式炉里的氢还原。 */
    public static final ReactionRegistry HYDROGEN_REDUCTION = registry(TUNGSTEN_REDUCTION, WOLFRAMITE_REDUCTION);
    /** 溶出器：只有加压碱溶。 */
    public static final ReactionRegistry DIGESTER = registry(BAYER_DIGESTION);
    /** 铅甑。 */
    public static final ReactionRegistry FLUORITE_RETORT = registry(HYDROFLUORIC_FROM_FLUORITE);
    /** 本模块加进容器默认反应表（FluidReactions.AQUEOUS）的水溶液反应。 */
    public static final List<Reaction> AQUEOUS_ADDITIONS = List.of(CAUSTIC_CARBONATION, AMMONIUM_NITRATE_FORMATION,
            AMMONIUM_SULFATE_FORMATION, CRYOLITE_SYNTHESIS, BAYER_PRECIPITATION);

    private static ReactionRegistry scrubber;
    private static boolean installed;

    /** 把 {@link #AQUEOUS_ADDITIONS} 追加进 FluidReactions.AQUEOUS（只做一次）。 */
    public static synchronized void installAqueous() {
        if (!installed) {
            installed = true;
            AQUEOUS_ADDITIONS.forEach(FluidReactions.AQUEOUS::register);
        }
    }

    /** 洗涤塔液相：容器的全部水溶液反应，加上 NO2 成酸。 */
    public static synchronized ReactionRegistry scrubber() {
        if (scrubber == null) {
            installAqueous();
            scrubber = new ReactionRegistry();
            FluidReactions.AQUEOUS.all().forEach(scrubber::register);
            scrubber.register(NITRIC_ABSORPTION);
        }
        return scrubber;
    }

    public static List<Reaction> all() {
        return List.copyOf(ALL);
    }

    private SynthesisReactions() {}
}

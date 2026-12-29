package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 水溶液里的反应（docs/016「水溶液」与各表里条件为"溶液""常温"的行）。
 * {@link #AQUEOUS} 是容器、管道汇流、吸收塔默认使用的注册表；顺序即优先级：
 * 先中和（强酸强碱最快），再酸与碳酸盐、氧化物、金属，最后复分解与置换。
 */
public final class FluidReactions {
    /** 水溶液反应只在液态水的温度范围内发生。 */
    private static final Reaction.Condition AQUEOUS_CONDITION = new Reaction.Condition(273, 373, null);

    private static final List<Reaction> ALL = new ArrayList<>();

    private static Reaction.Builder of(String id) {
        return Reaction.of(id).condition(AQUEOUS_CONDITION);
    }

    private static Reaction add(Reaction reaction) {
        ALL.add(reaction);
        return reaction;
    }

    // —— 中和 ——
    public static final Reaction NEUTRALISATION_SODA_SULFURIC = add(of("neutralisation_soda_sulfuric")
            .reactant(SODIUM_HYDROXIDE, 2).reactant(SULFURIC_ACID, 1)
            .product(SODIUM_SULFATE, 1).product(WATER, 2).build());
    public static final Reaction NEUTRALISATION_SODA_HYDROCHLORIC = add(of("neutralisation_soda_hydrochloric")
            .reactant(SODIUM_HYDROXIDE, 1).reactant(HYDROCHLORIC_ACID, 1)
            .product(SODIUM_CHLORIDE, 1).product(WATER, 1).build());
    public static final Reaction NEUTRALISATION_POTASH_NITRIC = add(of("neutralisation_potash_nitric")
            .reactant(POTASSIUM_HYDROXIDE, 1).reactant(NITRIC_ACID, 1)
            .product(POTASSIUM_NITRATE, 1).product(WATER, 1).build());
    public static final Reaction NEUTRALISATION_LIME_SULFURIC = add(of("neutralisation_lime_sulfuric")
            .reactant(CALCIUM_HYDROXIDE, 1).reactant(SULFURIC_ACID, 1)
            .product(ANHYDRITE, 1).product(WATER, 2).build());
    public static final Reaction NEUTRALISATION_LIME_HYDROCHLORIC = add(of("neutralisation_lime_hydrochloric")
            .reactant(CALCIUM_HYDROXIDE, 1).reactant(HYDROCHLORIC_ACID, 2)
            .product(CALCIUM_CHLORIDE, 1).product(WATER, 2).build());
    public static final Reaction NEUTRALISATION_LIME_NITRIC = add(of("neutralisation_lime_nitric")
            .reactant(CALCIUM_HYDROXIDE, 1).reactant(NITRIC_ACID, 2)
            .product(CALCIUM_NITRATE, 1).product(WATER, 2).build());

    // —— 酸与碳酸盐 ——
    public static final Reaction SODA_ASH_SULFURIC = add(of("soda_ash_sulfuric")
            .reactant(SODIUM_CARBONATE, 1).reactant(SULFURIC_ACID, 1)
            .product(SODIUM_SULFATE, 1).product(WATER, 1).product(CARBON_DIOXIDE, 1).build());
    public static final Reaction SODA_ASH_HYDROCHLORIC = add(of("soda_ash_hydrochloric")
            .reactant(SODIUM_CARBONATE, 1).reactant(HYDROCHLORIC_ACID, 2)
            .product(SODIUM_CHLORIDE, 2).product(WATER, 1).product(CARBON_DIOXIDE, 1).build());
    public static final Reaction LIMESTONE_SULFURIC = add(of("limestone_sulfuric")
            .reactant(CALCIUM_CARBONATE, 1).reactant(SULFURIC_ACID, 1)
            .product(ANHYDRITE, 1).product(WATER, 1).product(CARBON_DIOXIDE, 1).build());
    public static final Reaction LIMESTONE_HYDROCHLORIC = add(of("limestone_hydrochloric")
            .reactant(CALCIUM_CARBONATE, 1).reactant(HYDROCHLORIC_ACID, 2)
            .product(CALCIUM_CHLORIDE, 1).product(WATER, 1).product(CARBON_DIOXIDE, 1).build());

    // —— 水合 ——
    /** SO3 + H2O → H2SO4（吸收塔）。 */
    public static final Reaction SULFUR_TRIOXIDE_HYDRATION = add(of("sulfur_trioxide_hydration")
            .reactant(SULFUR_TRIOXIDE, 1).reactant(WATER, 1).product(SULFURIC_ACID, 1).build());
    /** CaO + H2O → Ca(OH)2（消化）。 */
    public static final Reaction LIME_SLAKING = add(of("lime_slaking")
            .reactant(CALCIUM_OXIDE, 1).reactant(WATER, 1).product(CALCIUM_HYDROXIDE, 1).build());

    // —— 酸与氧化物、金属 ——
    public static final Reaction COPPER_SULFATE_FROM_OXIDE = add(of("copper_sulfate_from_oxide")
            .reactant(COPPER_OXIDE, 1).reactant(SULFURIC_ACID, 1)
            .product(COPPER_SULFATE, 1).product(WATER, 1).build());
    /** Fe + CuSO4 → FeSO4 + Cu（胆水炼铜）。排在铁溶于酸之前：铜离子先被置换。 */
    public static final Reaction COPPER_CEMENTATION = add(of("copper_cementation")
            .reactant(IRON, 1).reactant(COPPER_SULFATE, 1)
            .product(FERROUS_SULFATE, 1).product(COPPER, 1).build());
    public static final Reaction IRON_IN_ACID = add(of("iron_in_acid")
            .reactant(IRON, 1).reactant(SULFURIC_ACID, 1)
            .product(FERROUS_SULFATE, 1).product(HYDROGEN, 1).build());

    // —— 复分解 ——
    public static final Reaction NITRE_CONVERSION = add(of("nitre_conversion")
            .reactant(CALCIUM_NITRATE, 1).reactant(POTASSIUM_CARBONATE, 1)
            .product(CALCIUM_CARBONATE, 1).product(POTASSIUM_NITRATE, 2).build());
    public static final Reaction CAUSTICIZING_SODA = add(of("causticizing_soda")
            .reactant(SODIUM_CARBONATE, 1).reactant(CALCIUM_HYDROXIDE, 1)
            .product(SODIUM_HYDROXIDE, 2).product(CALCIUM_CARBONATE, 1).build());
    public static final Reaction CAUSTICIZING_POTASH = add(of("causticizing_potash")
            .reactant(POTASSIUM_CARBONATE, 1).reactant(CALCIUM_HYDROXIDE, 1)
            .product(POTASSIUM_HYDROXIDE, 2).product(CALCIUM_CARBONATE, 1).build());

    /** 容器里默认发生的全部水溶液反应。 */
    public static final ReactionRegistry AQUEOUS = registry();

    private static ReactionRegistry registry() {
        ReactionRegistry registry = new ReactionRegistry();
        ALL.forEach(registry::register);
        return registry;
    }

    public static List<Reaction> all() {
        return List.copyOf(ALL);
    }

    /**
     * 扩展点（docs/027「反应」）：别的模块往容器默认反应表追加一条水溶液反应。
     * 追加的排在既有各条之后（优先级最低），条件窗口自带，不限于 273～373。
     */
    public static void append(Reaction reaction) {
        ALL.add(reaction);
        AQUEOUS.register(reaction);
    }

    private FluidReactions() {}
}

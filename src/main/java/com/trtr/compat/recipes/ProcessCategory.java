package com.trtr.compat.recipes;

import java.util.List;
import java.util.Locale;

/**
 * 配方查看器里的工艺类别（docs/028）。纯数据：图标与工位只写物品 id，由 {@link Stacks} 解析。
 * 第一个工位同时用作类别图标。
 */
public enum ProcessCategory {
    KNAPPING("trtr:flint_blade"),
    KILN("trtr:kiln", "trtr:kiln_hearth"),
    CHARCOAL_HEAP("trtr:firewood_stack", "trtr:fire_drill"),
    DRESSING("trtr:stone_hammer", "trtr:sieve"),
    ORE_DRESSING("trtr:ore_sluice", "trtr:ore_sorting_table", "trtr:ore_mortar", "trtr:gold_pan", "trtr:jaw_crusher",
            "trtr:edge_runner_mill", "trtr:ball_mill", "trtr:buddle", "trtr:ore_jig", "trtr:shaking_table",
            "trtr:flotation_cell", "trtr:hand_lodestone", "trtr:magnetic_separator", "trtr:roast_heap"),
    CRUCIBLE("trtr:crucible_furnace", "trtr:crucible", "trtr:bellows"),
    CASTING("trtr:ingot_mold", "trtr:crucible_furnace", "trtr:mold_blank"),
    COLD_WORKING("trtr:stone_hammer"),
    TOOL_ASSEMBLY("minecraft:crafting_table"),
    BRONZE("trtr:bronze_ingot", "trtr:crucible_furnace", "trtr:bellows"),
    FORGING("trtr:forging_hammer", "trtr:forge_hearth", "trtr:stone_anvil", "trtr:iron_anvil", "trtr:punch"),
    CARBURISING("trtr:carburising_box", "trtr:kiln", "trtr:kiln_hearth"),
    QUENCH_TEMPER("trtr:iron_tongs", "trtr:wooden_tongs", "trtr:quench_oil", "trtr:forge_hearth"),
    LIME("trtr:quicklime", "trtr:kiln_hearth", "trtr:slaking_pit"),
    GLASS("trtr:blowpipe", "trtr:glass_furnace", "trtr:annealing_oven"),
    MACHINING("trtr:stamp_mill", "trtr:millstone", "trtr:saw", "trtr:quern", "trtr:mercury_vacuum_pump"),
    WOODWORKING("trtr:woodworking_bench"),
    TANNING("trtr:tanning_pit"),
    /** 拿着东西对着设备点一下、或在合成格里做的零活。 */
    HANDWORK("trtr:cast_iron_pot", "trtr:copper_pot", "trtr:tinned_copper_pot", "trtr:crucible_furnace", "trtr:stoneware_vat"),
    ROCK_BREAKING("trtr:rubble", "trtr:stone_hammer", "trtr:wooden_wedge", "trtr:black_powder"),
    // —— M4（028 写成时还没有这些设备）——
    COKING("trtr:coke", "trtr:coal_heap", "trtr:beehive_oven", "trtr:byproduct_oven"),
    BLAST_FURNACE("trtr:blast_furnace_hearth", "trtr:blast_tuyere", "trtr:charging_bell"),
    STEELMAKING("trtr:puddling_furnace", "trtr:crucible_steel_furnace", "trtr:acid_converter", "trtr:basic_converter",
            "trtr:open_hearth"),
    ROLLING("trtr:rolling_mill"),
    MACHINE_TOOLS("trtr:treadle_lathe", "trtr:boring_mill", "trtr:screw_lathe", "trtr:planer", "trtr:grinder"),
    ACID_WORKS("trtr:sulfur_burner", "trtr:bell_jar", "trtr:lead_chamber", "trtr:contact_converter", "trtr:deacon_reactor"),
    ALKALI_WORKS("trtr:soda_ash", "trtr:carbonating_tower", "trtr:bleach_chamber", "trtr:nitre_bed"),
    CEMENT("trtr:cement", "trtr:cement_kiln", "trtr:formwork"),
    ELECTROLYSIS("trtr:copper_refining_cell", "trtr:zinc_electrowinning_cell", "trtr:water_electrolyser",
            "trtr:diaphragm_cell", "trtr:mercury_cell", "trtr:downs_cell", "trtr:magnesium_cell", "trtr:hall_heroult_cell",
            "trtr:plating_bath"),
    ELECTRIC_HEAT("trtr:resistance_furnace", "trtr:arc_furnace"),
    SYNTHESIS("trtr:ammonia_converter", "trtr:gas_producer", "trtr:shift_converter", "trtr:gas_compressor",
            "trtr:ammonia_burner", "trtr:bayer_digester", "trtr:rotary_kiln", "trtr:tube_furnace", "trtr:steel_ladle"),
    CIRCUITS("trtr:electrician_bench"),
    VACUUM("trtr:valve_bench", "trtr:exhaust_bench", "trtr:sintering_bottle", "trtr:swaging_machine", "trtr:rotary_vacuum_pump",
            "trtr:diffusion_pump", "trtr:mcleod_gauge", "trtr:mercury_vacuum_pump"),
    ORGANIC("trtr:fractionating_column", "trtr:byproduct_oven", "trtr:absorption_tower", "trtr:retort", "trtr:stoneware_vat",
            "trtr:settling_tank", "trtr:tube_furnace", "trtr:wood_retort", "trtr:moulding_press", "trtr:condenser"),
    PETROLEUM("trtr:oil_derrick", "trtr:oil_separator", "trtr:column_reboiler", "trtr:column_tray", "trtr:cracking_still",
            "trtr:hydrotreater", "trtr:oil_burner", "trtr:kerosene_lamp", "trtr:kerosene_heater", "trtr:oil_can"),
    ENGINES("trtr:petrol_engine", "trtr:gas_engine", "trtr:diesel_engine", "trtr:lorry", "trtr:tractor", "trtr:motor_locomotive"),
    SEMICONDUCTOR("trtr:crystal_puller", "trtr:chlorination_bed", "trtr:rectifying_column", "trtr:siemens_reactor", "trtr:zone_refiner",
            "trtr:wafer_saw", "trtr:diffusion_furnace", "trtr:etching_sink", "trtr:clean_bench", "trtr:mask_aligner"),
    NUCLEAR("trtr:metal_fuel_slug", "trtr:pile_console", "trtr:tube_furnace", "trtr:heavy_water_cell"),
    POLYMER("trtr:autoclave", "trtr:extruder", "trtr:calender", "trtr:vulcanising_pan", "trtr:soot_channel"),
    /** 药（docs/050）。 */
    MEDICINE("trtr:fermenter", "trtr:stoneware_vat", "trtr:tube_furnace", "trtr:absorption_tower", "trtr:retort",
            "trtr:settling_tank", "trtr:filter_rack", "trtr:evaporating_pan"),
    REFRIGERATION("trtr:ammonia_compressor", "trtr:refrigerant_condenser", "trtr:expansion_valve", "trtr:evaporator_coil",
            "trtr:ice_plant", "trtr:refrigerator"),
    /** 抄书人（docs/048）。 */
    SCRIBE("minecraft:lectern", "minecraft:bookshelf"),
    REACTION("trtr:crucible");

    private final List<String> workstations;

    ProcessCategory(String... workstations) {
        this.workstations = List.of(workstations);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 类别标题的语言键。 */
    public String titleKey() {
        return "compat.trtr.category." + key();
    }

    public String icon() {
        return workstations.get(0);
    }

    /** 工位（设备方块、手持工具）的物品 id。 */
    public List<String> workstations() {
        return workstations;
    }
}

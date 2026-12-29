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
    MACHINING("trtr:stamp_mill", "trtr:millstone", "trtr:saw"),
    WOODWORKING("trtr:woodworking_bench"),
    ROCK_BREAKING("trtr:rubble", "trtr:stone_hammer", "trtr:wooden_wedge", "trtr:black_powder"),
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

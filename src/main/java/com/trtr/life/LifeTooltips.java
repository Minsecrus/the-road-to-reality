package com.trtr.life;

import java.util.Set;

/** 有一行说明的物品 id（译文键 tooltip.trtr.<id>，由 generate_x_life_data.py 写）。两边的清单要一致。 */
public final class LifeTooltips {
    public static final Set<String> DESCRIBED = Set.of(
            "sinew", "horn", "bark", "resin", "ochre", "withe", "pitch_glue", "hand_axe", "flint_scraper", "flint_spear",
            "spear_thrower", "rough_stone_axe", "ground_stone_axe", "bone_needle", "digging_stick", "water_skin", "gourd",
            "hot_stone", "ember_jar", "quern", "bark_box", "wicker_basket", "boiling_pit", "lean_to", "grass_bed",
            "salt", "meat_rack", "clay_pot", "raw_clay_pot", "brine_pot", "steamer", "brick_oven", "flour",
            "bean", "manure", "river_mud", "wooden_plough", "flint_sickle", "manure_pen",
            "field_stake", "drain_tile", "sluice_gate", "latrine", "hay_bale", "mouldy_hay",
            "leather_apron", "leather_gloves", "thick_boots", "straw_hat", "cloth_mask", "tanning_pit", "alum",
            "spindle", "hand_loom", "filter_cloth", "raw_fat", "oil_press", "oil_lamp", "tanned_leather");

    private LifeTooltips() {}
}

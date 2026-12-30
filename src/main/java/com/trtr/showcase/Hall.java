package com.trtr.showcase;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The halls of the exhibition street, in progression order (docs/011). One slot of the street each. */
public enum Hall {
    STONE, FIRE("core"), BRONZE("bronze"), ROCKBREAK("rockbreak"), LIME("lime"), FORGE("forge"), BLOOMERY("bloomery"),
    LEADSILVER("leadsilver"), POWER("power"), DRESSING("dressing"), MINEWORKS("mineworks", "haulage", "ropeway"), FLUID("fluid"), LIFE("life"),
    GEOLOGY("geology"), IRONWORKS("ironworks", "ordnance"), CHEMWORKS("chemworks", "latechem"), ELECTRIC("electric"),
    SYNTHESIS("synthesis", "raremetals"), ENVIRONMENT("environment"), SETTLER("settler", "civ", "barge"), KNOWLEDGE("knowledge"),
    /** Whatever belongs to a module no hall claims: content added after this layout was written. */
    ANNEX;

    /** Stone-age things registered by the core and life modules. */
    private static final Set<String> STONE_AGE = Set.of(
            "loose_stone", "soft_rock", "drying_rack", "flint_axe", "flint_blade", "flint_hoe", "flint_knife", "flint_shard",
            "flint_shovel", "crude_stone_pickaxe", "fire_drill", "grass_bundle", "hide", "scraped_hide", "plant_fiber", "rope",
            "stone_hammer", "hand_axe", "rough_stone_axe", "ground_stone_axe", "flint_scraper", "flint_sickle", "flint_spear",
            "spear_point", "spear_thrower", "arrowhead", "digging_stick", "bone_needle", "sinew", "horn", "withe", "bark",
            "resin", "pitch_glue", "hot_stone", "ember_jar", "raw_fat", "water_skin", "grass_bed", "lean_to", "wicker_basket",
            "bark_box", "meat_rack", "boiling_pit", "tapped_spruce_log");

    private final List<String> modules;

    Hall(String... modules) {
        this.modules = Arrays.asList(modules);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Hall byKey(String key) {
        for (Hall hall : values()) {
            if (hall.key().equals(key)) return hall;
        }
        return null;
    }

    /** The hall that shows a registry entry of the given module. */
    public static Hall of(String module, String path) {
        if (STONE_AGE.contains(path) && (module.equals("core") || module.equals("life"))) return STONE;
        for (Hall hall : values()) {
            if (hall.modules.contains(module)) return hall;
        }
        return ANNEX;
    }
}

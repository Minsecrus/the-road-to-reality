package com.trtr.showcase;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The halls of the exhibition street, in progression order. One slot of the street each. */
public enum Hall {
    STONE("handwork"), FIRE("core"), BRONZE("bronze"), ROCKBREAK("rockbreak"), LIME("lime", "furnacegear"), FORGE("forge"), BLOOMERY("bloomery"),
    LEADSILVER("leadsilver"), POWER("power"), DRESSING("dressing"), MINEWORKS("mineworks", "haulage", "ropeway", "stockpile", "yard"), FLUID("fluid"), LIFE("life", "pharma"),
    GEOLOGY("geology"), IRONWORKS("ironworks", "ordnance"), CHEMWORKS("chemworks", "latechem", "cold"), ELECTRIC("electric"),
    SYNTHESIS("synthesis", "raremetals"),
    /** Alternating current: its machines are registered by the electric module, see {@link #GRID_BLOCKS}. */
    GRID("grid"), ORGANIC("organic"), PETROLEUM("petroleum", "polymer", "engine"), ELECTRONICS("circuit", "vacuum", "semiconductor"),
    AUTOMATION("control", "signal"),
    NUCLEAR("radiation", "reactor"),
    ENVIRONMENT("environment"), SETTLER("settler", "civ", "barge", "storage", "upkeep", "town"), KNOWLEDGE("knowledge", "arms"),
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

    /** The stretches of the street, each with its own ground and gates, so that a visitor sees where one age ends. */
    public enum Era {
        STONE_AND_FIRE(Blocks.WHITE_TERRACOTTA, Blocks.STRIPPED_OAK_WOOD, Blocks.OAK_PLANKS),
        KILN_AND_IRON(Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.BRICKS, Blocks.BRICKS),
        POWER_AND_MINE(Blocks.LIGHT_GRAY_CONCRETE, Blocks.STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS),
        INDUSTRY(Blocks.WHITE_CONCRETE, Blocks.POLISHED_DEEPSLATE, Blocks.WAXED_CUT_COPPER),
        MODERN(Blocks.CYAN_TERRACOTTA, Blocks.WHITE_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE),
        LAND_AND_PEOPLE(Blocks.MOSS_BLOCK, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);

        public final Block floor, pillar, lintel;

        Era(Block floor, Block pillar, Block lintel) {
            this.floor = floor;
            this.pillar = pillar;
            this.lintel = lintel;
        }
    }

    public Era era() {
        return switch (this) {
            case STONE, FIRE, BRONZE, ROCKBREAK -> Era.STONE_AND_FIRE;
            case LIME, FORGE, BLOOMERY, LEADSILVER -> Era.KILN_AND_IRON;
            case POWER, DRESSING, MINEWORKS, FLUID -> Era.POWER_AND_MINE;
            case IRONWORKS, CHEMWORKS, ELECTRIC, SYNTHESIS, GRID, ORGANIC -> Era.INDUSTRY;
            case PETROLEUM, ELECTRONICS, AUTOMATION, NUCLEAR -> Era.MODERN;
            case LIFE, GEOLOGY, ENVIRONMENT, SETTLER, KNOWLEDGE, ANNEX -> Era.LAND_AND_PEOPLE;
        };
    }

    private static final Set<String> GRID_BLOCKS = Set.of("alternator", "induction_motor", "transformer_coil", "mercury_rectifier",
            "capacitor_bank", "synchroscope");

    /** Polymer vessels registered by the fluid module (docs/046): shown with the plastics, not the vats. */
    private static final Set<String> POLYMER_BLOCKS = Set.of("plastic_pail", "plastic_tank", "ptfe_lined_tank");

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
        if (GRID_BLOCKS.contains(path)) return GRID;
        if (POLYMER_BLOCKS.contains(path)) return PETROLEUM;
        for (Hall hall : values()) {
            if (hall.modules.contains(module)) return hall;
        }
        return ANNEX;
    }
}

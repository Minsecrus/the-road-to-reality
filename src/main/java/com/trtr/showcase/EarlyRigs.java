package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;

import com.trtr.TRTRItems;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.dressing.Grains;
import com.trtr.geology.GeoOres;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.power.TripHammerBlockEntity;
import com.trtr.process.GlassRules;
import com.trtr.process.GrainSize;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Rigs of the halls from the stone age to ore dressing. */
final class EarlyRigs {
    private static ItemStack chunk(OreType type) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM);
    }

    private static ItemStack concentrate() {
        return Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), OreDressing.wash(Ores.malachite(Ores.Grade.RICH)));
    }

    private static ItemStack crushed(OreType type, GrainSize grain) {
        return Grains.set(Compositions.with(TRTRItems.CRUSHED_ORE.get(), GeoOres.composition(type, Ores.Grade.MEDIUM)), grain);
    }

    private static final String CURED_BRICK = "mortared_bricks[cured=true]";
    private static final String CURED_FIREBRICK = "mortared_refractory_bricks[cured=true]";

    static void register() {
        // ---- stone age
        add(Hall.STONE, "camp", 9, 5, rig -> {
            rig.campfire(1, 0, 2);
            rig.set(3, 0, 2, "drying_rack");
            rig.use(3, 0, 2, rig.stack("scraped_hide"), UP);
            rig.set(5, 0, 2, "meat_rack");
            rig.use(5, 0, 2, new ItemStack(Items.BEEF), UP);
            rig.set(7, 0, 2, "grass_bed");
            rig.set(1, 0, 4, "boiling_pit");
            rig.set(3, 0, 4, "wicker_basket");
            rig.set(5, 0, 4, "bark_box");
            rig.set(7, 0, 4, "lean_to");
            rig.chain(0, 0, "minecraft:flint", "flint_shard", "flint_blade", "plant_fiber", "rope", "flint_knife", "flint_axe", "fire_drill");
            rig.supply("minecraft:flint", 16);
            rig.supply("plant_fiber", 32);
            rig.supply("minecraft:stick", 32);
            rig.supply("hide", 8);
            rig.supply("fire_drill", 1);
            rig.supply("flint_knife", 1);
            rig.supply("minecraft:beef", 8);
            rig.supply("tool_pouch", 1);
            rig.supply("leather_pack", 1);
            rig.supply("canvas_pack", 1);
            rig.supply("frame_pack", 1);
        });
        add(Hall.STONE, "knapping_ground", 8, 3, rig -> {
            for (int x = 0; x < 3; x++) rig.set(1 + 2 * x, 0, 1, "loose_stone");
            rig.set(7, 0, 1, "soft_rock");
            rig.chain(0, 0, "hide", "scraped_hide", "minecraft:leather", "loose_stone", "stone_hammer", "crude_stone_pickaxe");
            rig.supply("minecraft:flint", 16);
            rig.supply("loose_stone", 16);
            rig.supply("stone_hammer", 1);
        });

        // ---- fire, charcoal, kiln, copper
        add(Hall.FIRE, "charcoal_heap", 9, 4, rig -> {
            rig.loose(1, 0, 2, "firewood_stack");
            BlockPos heap = rig.p(1, 0, 2);
            FirewoodStackBlock.ignite(rig.stage.level, heap, rig.stage.level.getBlockState(heap));
            for (int[] d : new int[][] {{0, 0, 2}, {2, 0, 2}, {1, 0, 1}, {1, 0, 3}, {1, 1, 2}}) rig.loose(d[0], d[1], d[2], "minecraft:dirt");
            rig.set(4, 0, 2, "firewood_stack");
            rig.set(5, 0, 2, "charcoal_kiln[facing=north,open=true]");
            rig.use(2, 5, 0, 2, "firewood_stack", NORTH);
            rig.use(5, 0, 2, rig.stack("jar"), NORTH);
            rig.use(5, 0, 2, new ItemStack(Items.TORCH), NORTH);
            rig.use(5, 0, 2, ItemStack.EMPTY, NORTH);
            rig.loose(7, 0, 2, "charcoal_heap");
            rig.chain(3, 0, "minecraft:oak_log", "firewood", "firewood_stack", "charcoal_kiln", "minecraft:torch", "minecraft:charcoal");
            rig.supply("firewood_stack", 8);
            rig.supply("minecraft:torch", 4);
            rig.supply("minecraft:dirt", 16);
            rig.supply("jar", 4);
        });
        add(Hall.FIRE, "pottery_kiln", 8, 3, rig -> {
            rig.set(1, 0, 1, "kiln");
            rig.set(1, 1, 1, "chimney");
            rig.set(1, 2, 1, "furnace_damper[facing=north,setting=2]");
            rig.use(1, 0, 1, new ItemStack(Items.CLAY_BALL, 8), NORTH);
            rig.use(1, 0, 1, rig.stack("raw_crucible"), NORTH);
            rig.use(1, 0, 1, rig.stack("raw_ingot_mold"), NORTH);
            rig.use(2, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            // A hopper of charcoal on the kiln's east side keeps it burning; the fired ware stays inside until taken.
            rig.hopper(2, 0, 1, "west", rig.charcoal());
            rig.chain(3, 0, "brick_mold", "large_brick_mold", "raw_brick", "pyrometric_cone");
            rig.chain(3, 1, "minecraft:clay_ball", "tempered_clay", "raw_crucible", "crucible", "mold_blank");
            rig.chain(3, 2, "raw_ingot_mold", "ingot_mold", "raw_pickaxe_mold", "pickaxe_mold", "minecraft:brick");
            rig.supply("tempered_clay", 32);
            rig.supply("raw_crucible", 2);
            rig.supply("mold_blank", 8);
            rig.supply("brick_mold", 1);
            rig.supply("large_brick_mold", 1);
            rig.supply("pyrometric_cone", 4);
            rig.supply("potsherd", 4);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.FIRE, "drying_wood", 9, 4, rig -> {
            // Green firewood drying: against a kiln with a recuperator on its back, on a rack in the same warmth, and out in the wind.
            // The damper over the recuperator stands half shut: with that much heat coming back, a clay kiln at full draught would slump.
            rig.set(2, 0, 2, "kiln");
            rig.set(2, 1, 2, "recuperator");
            rig.set(2, 2, 2, "furnace_damper[facing=north,setting=1]");
            ItemStack wood = rig.stack("firewood", 64);
            rig.hopper(2, 0, 3, "north", wood.copy(), wood.copy(), wood.copy(), wood.copy(), wood.copy());
            rig.use(4, 2, 0, 2, "firewood", NORTH);
            rig.use(2, 0, 2, new ItemStack(Items.CLAY_BALL, 16), NORTH);
            rig.use(2, 0, 2, new ItemStack(Items.TORCH), NORTH);
            rig.set(1, 0, 2, "green_firewood_stack[axis=x]");
            rig.set(3, 0, 2, "drying_rack[facing=north]");
            rig.use(3, 0, 2, rig.stack("green_firewood", 4), NORTH);
            rig.set(6, 0, 2, "green_firewood_stack[axis=z]");
            rig.set(8, 0, 2, "chopping_block[facing=north]");
            rig.use(8, 0, 2, new ItemStack(Items.OAK_LOG, 4), UP);
            rig.chain(5, 1, "green_firewood", "green_firewood_stack", "firewood_stack", "firewood");
            rig.supply("green_firewood", 32);
            rig.supply("drying_rack", 2);
            rig.supply("firewood", 64);
            rig.supply("minecraft:oak_log", 16);
            rig.supply("flint_axe", 1);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.FIRE, "crucible_furnace", 10, 3, rig -> {
            rig.set(1, 0, 1, "crucible_furnace");
            rig.set(1, 0, 2, "bellows[facing=north]");
            rig.use(4, 1, 0, 1, "minecraft:charcoal", EAST);
            rig.use(1, 0, 1, ItemStack.EMPTY, UP);
            for (int i = 0; i < 6; i++) rig.use(1, 0, 1, concentrate(), UP);
            rig.use(4, 1, 0, 1, "minecraft:charcoal", UP);
            rig.use(1, 0, 1, ItemStack.EMPTY, UP);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), EAST);
            rig.check(rig.state(1, 0, 1).getValue(com.trtr.block.CrucibleFurnaceBlock.LIT), "the crucible furnace did not light");
            // Charcoal from a hopper on the west keeps the fire in; melting down takes the bellows, casting a hand.
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.chain(3, 0, rig.stack("malachite_ore"), rig.stack("malachite_chunk"), rig.stack("crushed_ore"), concentrate(),
                    rig.stack("crude_copper"), new ItemStack(Items.COPPER_INGOT), rig.stack("copper_pickaxe_head"));
            rig.chain(3, 2, "slag", "copper_pickaxe", "copper_axe", "copper_knife", "copper_shovel", "copper_hoe");
            rig.supply(concentrate().copyWithCount(16));
            rig.supply("minecraft:charcoal", 32);
            rig.supply("ingot_mold", 1);
            rig.supply("pickaxe_mold", 1);
            rig.supply("minecraft:torch", 4);
        });

        // ---- bronze
        add(Hall.BRONZE, "bronze_melt", 9, 4, rig -> {
            rig.set(1, 0, 1, "crucible_furnace");
            rig.set(1, 0, 2, "bellows[facing=north]");
            rig.use(4, 1, 0, 1, "minecraft:charcoal", EAST);
            rig.use(1, 0, 1, ItemStack.EMPTY, UP);
            rig.use(7, 1, 0, 1, "minecraft:copper_ingot", UP);
            rig.use(2, 1, 0, 1, "tin_concentrate", UP);
            rig.use(2, 1, 0, 1, "minecraft:charcoal", UP);
            rig.use(1, 0, 1, ItemStack.EMPTY, UP);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), EAST);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.chain(3, 0, "tin_concentrate", "tin_ingot", "minecraft:copper_ingot", "bronze_ingot", "tennantite_chunk");
            // Placer ground: a gravel bed under water, panned with the sieve.
            rig.stage.set(rig.p(6, -2, 2), Blocks.GRAVEL.defaultBlockState());
            rig.stage.set(rig.p(7, -2, 2), Blocks.GRAVEL.defaultBlockState());
            rig.water(6, -1, 2);
            rig.water(7, -1, 2);
            rig.set(4, 0, 2, "tennantite_ore");
            rig.supply("sieve", 1);
            rig.supply("tin_concentrate", 8);
            rig.supply("minecraft:copper_ingot", 16);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("ingot_mold", 1);
            rig.supply("jar", 1);
        });

        // ---- rock breaking
        add(Hall.ROCKBREAK, "fire_setting", 7, 3, rig -> {
            for (int x = 1; x <= 5; x++) {
                // side by side: common stone, granite (its quartz spalls), quartzite, basalt (dark and tough), slate
                for (int y = 0; y < 3; y++) rig.loose(x, y, 0, new String[] {"minecraft:stone", "minecraft:granite", "quartzite", "minecraft:basalt", "slate"}[x - 1]);
            }
            for (int x = 1; x <= 5; x += 2) rig.loose(x, 0, 1, "firewood_stack");
            rig.supply("minecraft:torch", 4);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("firewood_stack", 8);
            rig.supply("jar", 1);
        });
        add(Hall.ROCKBREAK, "wedge_quarry", 6, 3, rig -> {
            rig.loose(1, 0, 1, "minecraft:sandstone");
            rig.loose(2, 0, 1, "minecraft:sandstone");
            rig.use(1, 0, 1, rig.stack("wooden_wedge", 4), UP);
            rig.chain(3, 0, "wooden_wedge", "stone_blank", "squared_stone", "cut_stone_slab", "millstone_wheel");
            rig.supply("wooden_wedge", 16);
            rig.supply("stone_hammer", 1);
            rig.supply("minecraft:water_bucket", 1);
        });
        add(Hall.ROCKBREAK, "timbering", 11, 5, rig -> {
            // Three ways to hold a weak roof: props, a set (beam on two props), an arch between abutments. Soft rock hangs two blocks and no more,
            // so the middle row is held all along and one block is left over on either side.
            for (int x = 0; x <= 10; x++) {
                for (int z = 1; z <= 3; z++) rig.set(x, 3, z, "soft_rock");
            }
            for (int x = 0; x <= 10; x += 10) rig.fill(x, 0, 1, x, 2, 3, "minecraft:stone");
            for (int y = 0; y < 3; y++) rig.set(2, y, 2, "timber_prop");
            for (int x = 4; x <= 6; x++) rig.set(x, 2, 2, "timber_set[axis=x]");
            for (int y = 0; y < 2; y++) {
                rig.set(4, y, 2, "timber_prop");
                rig.set(6, y, 2, "timber_prop");
            }
            rig.fill(7, 0, 2, 7, 2, 2, "minecraft:stone_bricks");
            for (int x = 8; x <= 9; x++) rig.set(x, 2, 2, "masonry_arch");
            rig.supply("timber_prop", 16);
            rig.supply("timber_set", 8);
            rig.supply("masonry_arch", 8);
        });
        Rigs.blast(Hall.ROCKBREAK, "shot_hole", 5, 3, rig -> {
            for (int x = 0; x < 5; x++) {
                rig.loose(x, 0, 1, "minecraft:stone");
                rig.loose(x, 1, 1, "minecraft:stone");
            }
            rig.use(2, 0, 1, rig.stack("creative_rock_drill"), NORTH);
            rig.use(2, 0, 1, rig.stack("black_powder"), NORTH);
            rig.use(2, 0, 1, new ItemStack(Items.CLAY_BALL), NORTH);
            rig.use(2, 0, 1, rig.stack("fuse"), NORTH);
            rig.check(rig.state(2, 0, 1).is(rig.s("drill_hole").getBlock()), "the shot hole was not drilled");
            rig.supply("minecraft:torch", 2);
            rig.supply("black_powder", 8);
            rig.supply("fuse", 8);
            rig.supply("creative_rock_drill", 1);
        });
        hazard(Hall.ROCKBREAK, "unsupported_roof", 5, 5, rig -> {
            for (int x = 0; x <= 4; x++) {
                for (int z = 0; z <= 4; z++) rig.loose(x, 3, z, "soft_rock");
            }
            for (int x = 0; x <= 4; x += 4) {
                for (int z = 0; z <= 4; z += 4) rig.fill(x, 0, z, x, 2, z, "minecraft:stone");
            }
            rig.loose(2, 0, 2, "minecraft:dirt");
            rig.loose(3, 0, 2, "rubble");
        });

        // ---- lime and glass
        add(Hall.LIME, "lime_kiln", 9, 3, rig -> {
            rig.set(1, 0, 1, "kiln_hearth");
            rig.ring(1, 0, 1, 3, rig.s("minecraft:bricks"));
            MultiblockCoreBlockEntity kiln = rig.be(1, 0, 1);
            rig.check(kiln.scan().valid(), "lime kiln shaft: " + kiln.scan().failure());
            rig.use(1, 0, 1, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 9), NORTH);
            rig.use(3, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            // Limestone and charcoal by a hopper on the east: the kiln takes them into its column in layers (two stones to a
            // piece of charcoal, which keeps the fire in), and the drawn lime goes down a hopper under the hearth into a chest.
            rig.hopper(2, 0, 1, "west", rig.stack("limestone", 64), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64),
                    new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64));
            rig.hopper(1, -1, 1, "west");
            rig.set(0, -1, 1, "minecraft:chest");
            rig.set(4, 0, 1, "slaking_pit");
            for (int i = 0; i < 4; i++) rig.use(4, 0, 1, new ItemStack(Items.WATER_BUCKET), UP);
            rig.use(6, 4, 0, 1, "quicklime", UP);
            rig.chain(3, 0, "limestone", "quicklime", "fresh_lime_putty", "lime_putty", "lime_mortar", "mortared_bricks");
            rig.chain(5, 2, "slaked_lime", "limewash", "hydraulic_lime", "hydraulic_mortar");
            rig.supply("limestone", 32);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("minecraft:torch", 4);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("minecraft:sand", 32);
        });
        add(Hall.LIME, "glass_house", 10, 4, rig -> {
            rig.set(1, 0, 1, "glass_furnace");
            rig.ring(1, 0, 1, 3, rig.s(CURED_FIREBRICK));
            rig.set(1, 0, 2, "bellows[facing=north]");
            MultiblockCoreBlockEntity furnace = rig.be(1, 0, 1);
            rig.check(furnace.scan().valid(), "glass furnace chamber: " + furnace.scan().failure());
            ItemStack batch = Compositions.with(LimeModule.GLASS_BATCH.get(), GlassRules.potashBatch(false));
            for (int i = 0; i < 3; i++) rig.use(1, 0, 1, batch.copy(), NORTH);
            rig.use(6, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.set(4, 0, 1, "annealing_oven");
            rig.use(4, 4, 0, 1, "firewood", NORTH);
            rig.use(4, 0, 1, new ItemStack(Items.TORCH), NORTH);
            rig.hopper(5, 0, 1, "west", rig.charcoal());
            rig.chain(4, 3, rig.stack("minecraft:sand"), rig.stack("potash"), batch, rig.stack("blowpipe"), rig.stack("glass_cylinder"),
                    rig.stack("glass_flask"));
            rig.supply(batch.copyWithCount(16));
            rig.supply("blowpipe", 1);
            rig.supply("minecraft:charcoal", 32);
            rig.supply("firewood", 16);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.LIME, "firebrick", 8, 2, rig -> {
            rig.set(0, 0, 1, "refractory_bricks");
            rig.set(1, 0, 1, CURED_FIREBRICK);
            rig.set(2, 0, 1, "tabby");
            rig.chain(3, 1, "fireclay_ball", "chamotte", "grog", "raw_refractory_brick", "refractory_brick");
            rig.supply("fireclay_ball", 16);
            rig.supply("lime_mortar", 32);
        });
        hazard(Hall.LIME, "quicklime_water", 3, 3, rig -> {
            rig.water(1, -1, 1);
            rig.supply("quicklime", 16);
        });

        // ---- forge
        add(Hall.FORGE, "smithy", 10, 4, rig -> {
            rig.set(1, 0, 1, "forge_hearth");
            rig.set(1, 0, 2, "bellows[facing=north]");
            rig.use(3, 1, 0, 1, "minecraft:charcoal", UP);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), UP);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.use(1, 0, 1, rig.stack("wrought_iron_bar"), UP);
            rig.set(3, 0, 1, "stone_anvil");
            rig.use(3, 0, 1, rig.stack("wrought_iron_bar"), UP);
            rig.set(5, 0, 1, "iron_anvil");
            rig.set(7, 0, 1, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            rig.set(8, 0, 1, "quench_oil");
            rig.chain(2, 3, "iron_bloom", "wrought_iron_bar", "iron_pickaxe_head", "carburising_box", "iron_pickaxe", "iron_plate", "iron_nails");
            rig.supply("wrought_iron_bar", 16);
            rig.supply("iron_bloom", 2);
            rig.supply("forging_hammer", 1);
            rig.supply("iron_tongs", 1);
            rig.supply("wooden_tongs", 1);
            rig.supply("carburising_box", 2);
            rig.supply("punch", 1);
            rig.supply("minecraft:charcoal", 32);
            rig.supply("minecraft:torch", 4);
        });

        // ---- bloomery
        add(Hall.BLOOMERY, "bloomery", 9, 5, rig -> {
            // Inside cell at (2, 1, 2): tap hole (the core) north, tuyere south, door west; a four-high mortared shaft.
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    rig.set(2 + dx, 0, 2 + dz, CURED_BRICK);
                    for (int dy = 1; dy <= 4; dy++) {
                        if (dx != 0 || dz != 0) rig.set(2 + dx, dy, 2 + dz, CURED_BRICK);
                    }
                }
            }
            rig.set(2, 1, 1, "bloomery_tap_hole[facing=north]");
            rig.set(2, 1, 3, "bloomery_tuyere[facing=south]");
            rig.set(1, 1, 2, "bloomery_door[facing=west]");
            rig.set(2, 0, 4, "minecraft:bricks");
            rig.set(2, 1, 4, "bellows[facing=north]");
            BloomeryBlockEntity furnace = rig.be(2, 1, 1);
            rig.check(furnace.scan().valid() && furnace.operable(), "bloomery shaft: " + furnace.scan().failure());
            ItemStack roasted = KilnRecipes.result(GeoOres.drop(OreType.HEMATITE, Ores.Grade.RICH), 1100);
            if (roasted == null || roasted.isEmpty()) roasted = rig.stack("roasted_iron_ore");
            rig.use(2, 1, 1, new ItemStack(Items.CHARCOAL), NORTH);
            rig.use(2, 1, 1, new ItemStack(Items.TORCH), NORTH);
            rig.use(2, 1, 1, rig.stack("lime_flux"), NORTH);
            for (int round = 0; round < 12; round++) {
                rig.use(2, 1, 1, new ItemStack(Items.CHARCOAL), NORTH);
                rig.use(2, 1, 1, roasted.copyWithCount(1), NORTH);
            }
            rig.check(furnace.shaft().layerCount() > 2, "the bloomery took no charge");
            rig.chain(5, 0, new ItemStack(Items.RAW_IRON), roasted.copyWithCount(1), rig.stack("lime_flux"), rig.stack("iron_bloom"));
            rig.chain(5, 2, "slag", "pig_iron", "wrought_iron_bar");
            rig.supply(roasted.copyWithCount(32));
            rig.supply("minecraft:charcoal", 64);
            rig.supply("lime_flux", 8);
            rig.supply("wooden_tongs", 1);
            rig.supply("minecraft:stick", 4);
            rig.supply("minecraft:torch", 4);
        });

        // ---- lead, silver, zinc, mercury
        add(Hall.LEADSILVER, "lead_pan", 8, 3, rig -> {
            rig.campfire(1, 0, 1);
            rig.set(1, 1, 1, "lead_pan");
            rig.use(1, 1, 1, chunk(OreType.GALENA), UP);
            rig.use(1, 1, 1, chunk(OreType.GALENA), UP);
            rig.use(1, 1, 1, new ItemStack(Items.CHARCOAL), UP);
            rig.chain(3, 1, chunk(OreType.GALENA), rig.stack("crude_lead"), rig.stack("lead_ingot"), rig.stack("lead_sheet"), rig.stack("solder"));
            rig.supply(chunk(OreType.GALENA).copyWithCount(16));
            rig.supply("minecraft:charcoal", 16);
        });
        add(Hall.LEADSILVER, "cupellation", 9, 3, rig -> {
            rig.set(1, 0, 1, "cupellation_hearth");
            rig.set(1, 1, 1, "chimney");
            rig.set(1, 2, 1, "chimney");
            rig.set(1, 0, 2, "bellows[facing=north]");
            rig.use(1, 0, 1, rig.stack("cupel"), UP);
            rig.use(2, 1, 0, 1, "crude_lead", UP);
            rig.use(4, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.chain(3, 1, "minecraft:bone", "bone_ash", "cupel", "crude_lead", "silver_button", "spent_cupel");
            rig.chain(3, 2, "liquation_cake", "silver_ingot");
            rig.supply("crude_lead", 8);
            rig.supply("cupel", 4);
            rig.supply("minecraft:charcoal", 16);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.LEADSILVER, "zinc_retort", 9, 3, rig -> {
            rig.set(1, 0, 1, "zinc_retort");
            for (int i = 0; i < 3; i++) rig.use(1, 0, 1, chunk(OreType.SMITHSONITE), UP);
            rig.use(2, 1, 0, 1, "minecraft:charcoal", UP);
            rig.use(4, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.chain(3, 1, chunk(OreType.SMITHSONITE), rig.stack("zinc_ingot"), rig.stack("cementation_crucible"), rig.stack("brass_ingot"));
            rig.chain(3, 2, chunk(OreType.CINNABAR), rig.stack("mercury_flask"));
            rig.supply(chunk(OreType.SMITHSONITE).copyWithCount(16));
            rig.supply(chunk(OreType.CINNABAR).copyWithCount(8));
            rig.supply("minecraft:charcoal", 32);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.LEADSILVER, "weathering_bed", 7, 3, rig -> {
            rig.set(1, 0, 1, "weathering_bed");
            rig.use(1, 0, 1, chunk(OreType.PYRITE), UP);
            rig.use(1, 0, 1, chunk(OreType.PYRITE), UP);
            rig.chain(3, 1, chunk(OreType.PYRITE), rig.stack("green_vitriol"), rig.stack("sulfur"));
            rig.supply(chunk(OreType.PYRITE).copyWithCount(16));
        });

        hazard(Hall.LEADSILVER, "lead_fume", 3, 3, rig -> {
            // Molten lead in an open pan with no chimney over it: stand within three blocks and the lead load builds up.
            rig.campfire(1, 0, 1);
            rig.set(1, 1, 1, "lead_pan");
            rig.use(4, 1, 1, 1, "lead_ingot", UP);
        });

        // ---- mechanical power
        add(Hall.POWER, "water_mill", 12, 10, rig -> {
            // Wheel, shaft, gearbox, camshaft with trip hammer and stamps, flywheel, millstone on the end of the line.
            rig.wheel(2, 1, 3); // less would not start them all at once
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(2, 0, 3, "gearbox");
            rig.set(3, 0, 3, "saw[facing=north]");
            rig.set(2, 0, 4, "camshaft[axis=z]");
            rig.set(3, 0, 4, "trip_hammer[facing=north]");
            rig.set(2, 0, 5, "camshaft[axis=z]");
            rig.set(3, 0, 5, "stamp_mill[facing=north]");
            rig.set(1, 0, 5, "powered_bellows[facing=west]");
            rig.set(0, 0, 5, "crucible_furnace");
            rig.set(2, 0, 6, "flywheel[axis=z]");
            rig.set(2, 0, 7, "iron_shaft[axis=z]");
            rig.set(2, 0, 8, "millstone[facing=north]");
            TripHammerBlockEntity hammer = rig.be(3, 0, 4);
            hammer.placeOre(Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Ores.malachite(Ores.Grade.RICH)).copyWithCount(8));
            rig.use(3, 0, 5, Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Ores.malachite(Ores.Grade.MEDIUM)).copyWithCount(16), UP);
            rig.use(2, 0, 8, new ItemStack(Items.BONE, 16), UP);
            rig.use(3, 0, 3, new ItemStack(Items.OAK_LOG, 8), UP);
            rig.supply("malachite_chunk", 32);
            rig.supply("minecraft:bone", 32);
            rig.supply("minecraft:oak_log", 32);
            rig.supply("minecraft:wheat", 32);
        });
        add(Hall.POWER, "windmill", 6, 3, rig -> {
            // The sails turn a horizontal axle; a gearbox turns it down a vertical shaft to the stones, at half the speed: the wind is light here.
            rig.posts(1, 1, 3);
            rig.set(1, 3, 1, "windmill[axis=x]");
            rig.set(2, 3, 1, "gearbox[axis=y,ratio=2]");
            rig.set(2, 2, 1, "wooden_shaft[axis=y]");
            rig.set(2, 1, 1, "wooden_shaft[axis=y]");
            rig.set(2, 0, 1, "gearbox");
            rig.set(3, 0, 1, "millstone[facing=north]");
            rig.use(3, 0, 1, new ItemStack(Items.WHEAT, 32), UP);
            rig.supply("minecraft:wheat", 64);
            rig.supply("minecraft:bone", 16);
            rig.supply("canvas", 4);
        });
        add(Hall.POWER, "animal_whim", 9, 5, rig -> {
            rig.set(2, 0, 2, "animal_whim");
            rig.use(2, 0, 2, new ItemStack(Items.HAY_BLOCK, 2), UP);
            rig.set(4, 0, 2, Blocks.OAK_FENCE.defaultBlockState());
            Cow cow = EntityType.COW.create(rig.stage.level);
            if (cow != null) {
                BlockPos at = rig.p(3, 0, 3);
                cow.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                cow.setNoAi(true);
                cow.setPersistenceRequired();
                rig.stage.level.addFreshEntity(cow);
                cow.setLeashedTo(LeashFenceKnotEntity.getOrCreateKnot(rig.stage.level, rig.p(4, 0, 2)), true);
            }
            // The whim turns a chain pump that lifts water from a well into a walled trough.
            rig.set(2, 0, 1, "gearbox");
            rig.set(3, 0, 1, "wooden_shaft[axis=x]");
            rig.set(4, 0, 1, "wooden_shaft[axis=x]");
            rig.set(5, 0, 1, "wooden_shaft[axis=x]");
            rig.set(6, 0, 1, "chain_pump[facing=east]");
            rig.spring(6, -1, 1);
            for (int[] d : new int[][] {{8, 0, 1}, {7, 0, 0}, {7, 0, 2}}) rig.set(d[0], d[1], d[2], "minecraft:stone_bricks");
            rig.supply("minecraft:wheat", 64);
            rig.supply("minecraft:hay_block", 8);
            rig.supply("minecraft:lead", 2);
        });
        add(Hall.POWER, "crank_and_belt", 10, 4, rig -> {
            rig.set(1, 0, 1, "hand_crank");
            rig.set(1, 0, 2, "pulley[axis=z]");
            rig.set(5, 0, 2, "pulley[axis=z]");
            rig.use(1, 0, 2, rig.stack("drive_belt", 4), UP);
            rig.use(5, 0, 2, rig.stack("drive_belt", 4), UP);
            rig.set(5, 0, 3, "clutch[axis=z]");
            rig.set(5, 0, 1, "winch[facing=north]");
            rig.set(7, 0, 1, "woodworking_bench");
            rig.set(8, 0, 1, "barrel");
            rig.chain(6, 3, "wheel_spoke", "wheel_paddle", "wooden_gear", "barrel_stave");
            rig.supply("drive_belt", 8);
            rig.supply("minecraft:spruce_planks", 32);
            rig.supply("minecraft:stick", 16);
            rig.supply("minecraft:lever", 2);
        });

        // ---- ore dressing
        add(Hall.DRESSING, "dressing_line", 13, 8, rig -> {
            // Two full wheels (3200 W) on one line: crusher and edge runner on the gearbox, jig and table on the camshaft.
            rig.wheel(3, 1, 4);
            rig.wheel(3, 6, 4);
            rig.set(3, 0, 2, "gearbox");
            rig.set(4, 0, 2, "jaw_crusher[facing=north]");
            rig.set(2, 0, 2, "edge_runner_mill[facing=north]");
            rig.set(3, 0, 3, "camshaft[axis=z]");
            rig.set(4, 0, 3, "ore_jig[facing=north]");
            rig.tub(4, 1, 3);
            rig.set(2, 0, 3, "shaking_table[facing=north]");
            rig.tub(2, 1, 3);
            rig.set(3, 0, 4, "gearbox");
            rig.set(4, 0, 4, "buddle[facing=north]");
            rig.tub(4, 1, 4);
            rig.set(3, 0, 5, "wooden_shaft[axis=z]");
            rig.use(4, 0, 2, chunk(OreType.CHALCOPYRITE).copyWithCount(16), UP);
            rig.use(2, 0, 2, crushed(OreType.CHALCOPYRITE, GrainSize.COARSE).copyWithCount(16), UP);
            rig.use(4, 0, 3, crushed(OreType.GALENA, GrainSize.MEDIUM).copyWithCount(16), UP);
            rig.use(2, 0, 3, crushed(OreType.GALENA, GrainSize.FINE).copyWithCount(16), UP);
            rig.use(4, 0, 4, crushed(OreType.CASSITERITE_QUARTZ, GrainSize.FINE).copyWithCount(16), UP);
            rig.supply(chunk(OreType.CHALCOPYRITE).copyWithCount(32));
            rig.supply(crushed(OreType.GALENA, GrainSize.MEDIUM).copyWithCount(32));
            rig.supply(crushed(OreType.GALENA, GrainSize.FINE).copyWithCount(32));
            rig.supply("minecraft:water_bucket", 1);
        });
        add(Hall.DRESSING, "grinding_and_flotation", 13, 8, rig -> {
            rig.wheel(3, 1, 4);
            rig.wheel(3, 6, 4);
            rig.set(3, 0, 2, "gearbox");
            rig.set(4, 0, 2, "ball_mill[facing=north]");
            rig.set(3, 0, 3, "wooden_shaft[axis=z]");
            rig.set(3, 0, 4, "gearbox");
            rig.set(4, 0, 4, "flotation_cell[facing=north]");
            rig.tub(4, 1, 4);
            rig.set(3, 0, 5, "wooden_shaft[axis=z]");
            rig.use(4, 0, 2, crushed(OreType.CHALCOPYRITE, GrainSize.MEDIUM).copyWithCount(16), UP);
            rig.use(4, 0, 4, rig.stack("flotation_reagent", 4), UP);
            rig.use(4, 0, 4, crushed(OreType.CHALCOPYRITE, GrainSize.FINE).copyWithCount(16), UP);
            rig.chain(6, 3, chunk(OreType.CHALCOPYRITE), crushed(OreType.CHALCOPYRITE, GrainSize.COARSE), crushed(OreType.CHALCOPYRITE, GrainSize.MEDIUM),
                    crushed(OreType.CHALCOPYRITE, GrainSize.FINE), rig.stack("ore_concentrate"), rig.stack("tailings"));
            rig.supply(crushed(OreType.CHALCOPYRITE, GrainSize.MEDIUM).copyWithCount(32));
            rig.supply("flotation_reagent", 16);
            rig.supply("minecraft:water_bucket", 1);
        });
        add(Hall.DRESSING, "continuous_line", 11, 4, rig -> {
            // Long-running: a chest of ore over a hopper feeds the stamps, a hopper under them fills the product chest.
            // 27 stacks at four seconds a piece keep it stamping for about two hours.
            // (the line runs one block clear of the wheel's trough, which overhangs z = 0..2)
            rig.wheel(1, 1, 1, 2);
            rig.posts(1, 2, 1);
            rig.set(1, 1, 2, "wooden_shaft[axis=z]");
            rig.posts(1, 3, 1);
            rig.set(1, 1, 3, "camshaft[axis=z]");
            rig.set(2, 1, 3, "stamp_mill[facing=north]");
            rig.set(2, 0, 3, "minecraft:hopper[facing=east]");
            rig.set(3, 0, 3, "minecraft:chest");
            rig.set(2, 2, 3, "minecraft:hopper[facing=down]");
            rig.set(2, 3, 3, "minecraft:chest");
            ItemStack ore = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Ores.malachite(Ores.Grade.MEDIUM)).copyWithCount(64);
            if (rig.stage.level.getBlockEntity(rig.p(2, 3, 3)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, ore.copy());
            }
            rig.supply(ore);
        });
        add(Hall.DRESSING, "hand_dressing", 9, 7, rig -> {
            rig.set(1, 0, 1, "ore_sorting_table");
            rig.set(3, 0, 1, "ore_mortar");
            // Sluice: a source and one block of running water behind the head, three boxes, tailings off the end.
            rig.set(6, 0, 0, "minecraft:stone_bricks");
            rig.set(5, 0, 1, "minecraft:stone_bricks");
            rig.set(7, 0, 1, "minecraft:stone_bricks");
            rig.set(5, 0, 2, "minecraft:stone_bricks");
            rig.set(7, 0, 2, "minecraft:stone_bricks");
            for (int z = 3; z <= 5; z++) rig.set(6, 0, z, "ore_sluice[facing=south]");
            rig.spring(6, 0, 1);
            rig.stage.level.setBlock(rig.p(6, 0, 2), Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 2), 3);
            rig.use(6, 0, 3, crushed(OreType.CHALCOPYRITE, GrainSize.MEDIUM).copyWithCount(4), UP);
            rig.set(1, 0, 4, "magnetic_separator");
            // The magnet runs off a charged battery over one wire.
            rig.wire(1, 0, 5, "overhead_wire");
            rig.set(1, 0, 6, "lead_acid_battery");
            if (rig.stage.level.getBlockEntity(rig.p(1, 0, 6)) instanceof com.trtr.electric.BatteryBlockEntity battery) {
                battery.fill();
                battery.setStoredJoules(battery.capacityJoules());
            }
            rig.use(1, 0, 4, crushed(OreType.MAGNETITE, GrainSize.FINE).copyWithCount(4), UP);
            rig.set(3, 0, 5, "roast_heap");
            for (int i = 0; i < 5; i++) rig.use(3, 0, 5, crushed(OreType.CHALCOPYRITE, GrainSize.MEDIUM), UP);
            rig.use(3, 0, 5, rig.stack("firewood"), UP);
            rig.supply(chunk(OreType.CHALCOPYRITE).copyWithCount(16));
            rig.supply(crushed(OreType.CHALCOPYRITE, GrainSize.MEDIUM).copyWithCount(32));
            rig.supply(crushed(OreType.MAGNETITE, GrainSize.FINE).copyWithCount(16));
            rig.supply("gold_pan", 1);
            rig.supply("hand_lodestone", 1);
            rig.supply("stone_hammer", 1);
            rig.supply("firewood", 8);
            rig.supply("minecraft:torch", 4);
        });
    }

    private EarlyRigs() {}
}

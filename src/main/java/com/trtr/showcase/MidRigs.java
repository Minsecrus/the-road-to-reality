package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.geology.GeoOres;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.life.Soils;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.Ores;
import com.trtr.process.SoilRules;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Rigs of the halls from mine works to the ironworks. */
final class MidRigs {
    /** A die blank marked out for gear blanks. */
    private static ItemStack stamped() {
        ItemStack blank = new ItemStack(com.trtr.steel.SteelModule.DIE_BLANK.get());
        blank.set(com.trtr.steel.SteelModule.DIE.get(), "gear_blank");
        return blank;
    }

    private static final String FIREBRICK = "mortared_refractory_bricks[cured=true]";

    private static ItemStack chunk(OreType type) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM);
    }

    /** Geology specimens in natural order: each row is one setting, read from the surface (left) downwards. */
    private static final String[][] SPECIMENS = {
            {"peat", "lignite_seam", "bituminous_coal_seam", "anthracite_seam", "fireclay", "graphite_ore"},
            {"conglomerate", "shale", "limestone", "marly_limestone", "dolomite", "gypsum_rock", "rock_salt", "sylvite_ore", "phosphorite"},
            {"slate", "schist", "quartzite", "marble", "gabbro", "chromite_ore"},
            {"laterite", "bauxite", "kaolin", "bog_iron", "banded_iron", "siderite_ore", "magnetite_ore"},
            {"copper_flower", "malachite_float", "gossan", "malachite_ore", "tennantite_ore", "chalcopyrite_ore", "pyrite_ore"},
            {"leadwort", "galena_float", "calamine_violet", "smithsonite_ore", "galena_ore", "sphalerite_ore", "silver_ore", "barite_ore", "fluorite_ore"},
            {"ironwort", "hematite_float", "magnetite_float", "thrift", "cassiterite_float", "cassiterite_quartz_ore"},
            {"saltwort", "cinnabar_ore", "sulfur_ore", "pyrolusite_ore"},
    };

    static void register() {
        // ---- mine works
        add(Hall.MINEWORKS, "timbered_heading", 10, 5, rig -> {
            // A stone gallery with the adit on the west and an upcast shaft over the ventilation furnace on the east.
            rig.shell(0, 0, 0, 9, 3, 4, rig.s("minecraft:stone"), true);
            rig.set(0, 1, 2, Blocks.AIR);
            rig.set(0, 2, 2, Blocks.AIR);
            rig.set(8, 3, 2, Blocks.AIR);
            rig.fill(7, 4, 1, 9, 6, 3, "minecraft:stone");
            rig.fill(8, 4, 2, 8, 6, 2, "minecraft:air");
            rig.set(8, 1, 2, "ventilation_furnace[facing=west]");
            rig.use(8, 1, 2, new ItemStack(Items.CHARCOAL, 2), UP);
            rig.use(8, 1, 2, new ItemStack(Items.TORCH), UP);
            for (int x = 1; x <= 6; x++) rig.set(x, 1, 2, "wooden_rail[shape=east_west]");
            for (int x = 2; x <= 6; x += 2) {
                rig.set(x, 1, 1, "timber_prop");
                rig.set(x, 1, 3, "timber_prop");
                for (int z = 1; z <= 3; z++) rig.set(x, 2, z, "timber_set[axis=z]");
            }
            rig.set(1, 1, 1, "safety_lamp");
            rig.use(1, 1, 1, rig.stack("tallow", 2), UP);
            rig.set(3, 1, 1, "caged_bird");
            rig.set(5, 1, 3, "wheelbarrow[facing=west]");
            rig.set(7, 1, 3, "sump_gauge");
            rig.set(7, 1, 1, "brattice");
            rig.set(1, 1, 3, "waste_rock");
            rig.supply("minecraft:charcoal", 16);
            rig.supply("tallow", 8);
            rig.supply("candle_cap", 1);
            rig.supply("copper_gauze", 2);
            rig.supply("timber_prop", 16);
            rig.supply("timber_set", 8);
            rig.supply("minecraft:torch", 8);
        });
        add(Hall.MINEWORKS, "hoisting", 11, 7, rig -> {
            // A wheel on posts turns the winch; it lifts out of the barrow below and tips into the chute to a chest.
            rig.wheel(1, 3, 1, 1);
            rig.set(1, 3, 2, "winch[facing=south]");
            rig.posts(1, 2, 3);
            rig.set(1, 0, 2, "wheelbarrow[facing=south]");
            if (rig.stage.level.getBlockEntity(rig.p(1, 0, 2)) instanceof com.trtr.mineworks.MineBlockEntities.WheelbarrowBlockEntity barrow) {
                barrow.container().setItem(0, rig.stack("crushed_ore", 32));
            }
            rig.set(1, 3, 3, "ore_chute[facing=south]");
            rig.posts(1, 3, 3);
            rig.set(1, 2, 4, "ore_chute[facing=south]");
            rig.posts(1, 4, 2);
            rig.set(1, 1, 5, "minecraft:chest");
            rig.set(1, 0, 5, "minecraft:stone_bricks");
            rig.set(4, 0, 5, "windlass[facing=north]");
            rig.set(6, 0, 5, "mine_fan[facing=south]");
            rig.set(6, 0, 4, "hand_crank");
            rig.set(8, 0, 5, "spent_torch");
            rig.supply("crushed_ore", 32);
            rig.supply("wheelbarrow", 1);
            rig.supply("minecraft:torch", 8);
        });
        add(Hall.MINEWORKS, "stockyard", 12, 7, rig -> {
            // Bulk goods on the ground in stone bays under a roof: coal kept shallow, quicklime, salt, malachite. At the end a
            // chest runs through a hopper onto a heap of ore, and a hopper beneath draws it off again into another chest.
            String[] goods = {"minecraft:coal", "quicklime", "salt", "malachite_chunk"};
            for (int bay = 0; bay < goods.length; bay++) {
                int x = 1 + 2 * bay;
                rig.fill(x - 1, 0, 2, x - 1, 1, 4, "minecraft:stone_bricks");
                rig.fill(x, 0, 4, x, 1, 4, "minecraft:stone_bricks");
                for (int i = 0; i < 3; i++) com.trtr.stockpile.Piles.pour(rig.stage.level, rig.p(x, 0, 3), rig.stack(goods[bay], 64));
            }
            rig.fill(8, 0, 2, 8, 1, 4, "minecraft:stone_bricks");
            for (int x = 0; x <= 8; x += 4) {
                rig.fill(x, 2, 2, x, 2, 2, "timber_prop");
                rig.fill(x, 2, 4, x, 2, 4, "timber_prop");
            }
            rig.fill(0, 3, 1, 8, 3, 5, "minecraft:spruce_slab[type=bottom]");
            rig.set(10, 0, 3, "minecraft:chest");
            rig.set(10, 1, 3, "minecraft:hopper[facing=down]");
            com.trtr.stockpile.Piles.pour(rig.stage.level, rig.p(10, 2, 3), rig.stack("malachite_chunk", 64));
            rig.set(10, 3, 3, "minecraft:hopper[facing=down]");
            rig.set(10, 4, 3, "minecraft:chest");
            if (rig.stage.level.getBlockEntity(rig.p(10, 4, 3)) instanceof net.minecraft.world.Container chest) {
                for (int slot = 0; slot < 9; slot++) chest.setItem(slot, rig.stack("malachite_chunk", 64));
            }
            for (String name : goods) rig.supply(name, 64);
            rig.supply("minecraft:iron_shovel", 1);
        });

        hazard(Hall.MINEWORKS, "bad_air", 7, 5, rig -> {
            // A sealed pocket in a coal seam: firedamp seeps in; the bird and the lamp show it. Do not bring a torch.
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 6, 3, 4)) {
                boolean wall = pos.getX() == 0 || pos.getX() == 6 || pos.getZ() == 0 || pos.getZ() == 4 || pos.getY() == 0 || pos.getY() == 3;
                if (wall) rig.loose(pos.getX(), pos.getY(), pos.getZ(), pos.getZ() == 0 && pos.getY() > 0 && pos.getY() < 3 ? "minecraft:glass" : "bituminous_coal_seam");
            }
            // A door in the glass: gas is only reckoned while somebody is in the heading (or was, less than five minutes ago).
            rig.loose(3, 1, 0, "minecraft:spruce_door[facing=south,half=lower]");
            rig.loose(3, 2, 0, "minecraft:spruce_door[facing=south,half=upper]");
            rig.loose(2, 1, 2, "safety_lamp");
            rig.use(2, 1, 2, rig.stack("tallow", 2), UP);
            rig.loose(4, 1, 2, "caged_bird");
            rig.supply("minecraft:torch", 2);
        });

        hazard(Hall.MINEWORKS, "foul_heading", 7, 5, rig -> {
            // A sealed stone heading with a fire burning in it: the fire eats the air and leaves carbon monoxide.
            // The caged bird falls first. Look through the glass; do not break in.
            for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 6, 3, 4)) {
                boolean wall = pos.getX() == 0 || pos.getX() == 6 || pos.getZ() == 0 || pos.getZ() == 4 || pos.getY() == 0 || pos.getY() == 3;
                if (wall) rig.loose(pos.getX(), pos.getY(), pos.getZ(), pos.getZ() == 0 && pos.getY() > 0 && pos.getY() < 3 ? "minecraft:glass" : "minecraft:stone");
            }
            rig.campfire(2, 1, 2);
            rig.loose(4, 1, 2, "caged_bird");
            rig.loose(5, 1, 2, "safety_lamp");
            rig.use(5, 1, 2, rig.stack("tallow", 2), UP);
        });

        // ---- fluids and vessels
        add(Hall.FLUID, "pipe_network", 12, 6, rig -> {
            // Header barrel on posts; down a pipe, through a valve, into a vat; a pump lifts it back up.
            rig.posts(1, 1, 3);
            rig.vessel(1, 3, 1, "large_barrel", Solution.water(8000));
            rig.set(2, 3, 1, "ceramic_pipe");
            rig.set(3, 3, 1, "valve[open=true]");
            rig.set(4, 3, 1, "ceramic_pipe");
            rig.set(4, 2, 1, "ceramic_pipe");
            rig.set(4, 1, 1, "ceramic_pipe");
            rig.vessel(4, 0, 1, "stoneware_vat", Solution.water(1000));
            rig.set(5, 0, 1, "float_switch[facing=west]");
            rig.vessel(7, 0, 1, "wooden_bucket", Solution.water(1000));
            rig.set(7, 1, 1, "pump[facing=up]");
            rig.set(6, 0, 1, "minecraft:stone_bricks");
            rig.set(6, 1, 1, "gearbox[axis=x,ratio=3]"); // straight on the pump a man cannot turn it
            rig.set(6, 1, 2, "hand_crank");
            rig.vessel(7, 2, 1, "stoneware_vat", null);
            rig.set(9, 0, 1, "lead_pipe");
            rig.set(10, 0, 1, "cast_iron_pipe");
            rig.set(9, 0, 2, "redstone_valve");
            rig.set(10, 0, 2, "wooden_trough");
            // Vats of every material in a row.
            rig.vessel(1, 0, 4, "glazed_jar", Solution.water(200));
            rig.vessel(2, 0, 4, "lead_tank", Solution.of(1000, FluidSubstances.SULFURIC_ACID, 2));
            rig.vessel(3, 0, 4, "iron_tank", Solution.water(1000));
            rig.vessel(4, 0, 4, "settling_tank", Solution.water(1000));
            rig.vessel(5, 0, 4, "leaching_tank", Solution.water(1000));
            rig.use(5, 0, 4, rig.stack("wood_ash", 4), UP);
            rig.vessel(7, 0, 4, "stoneware_vat", null);
            rig.set(7, 1, 4, "filter_rack");
            rig.use(7, 1, 4, rig.stack("filter_cloth"), UP);
            rig.set(8, 0, 4, "hydrometer_switch[facing=west]");
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("wooden_bucket", 2);
            rig.supply("glazed_jar", 2);
            rig.supply("filter_cloth", 4);
            rig.supply("wood_ash", 16);
            rig.supply("ceramic_pipe", 16);
            rig.supply("valve", 2);
        });
        add(Hall.FLUID, "water_works", 12, 9, rig -> {
            // Intake in a well, a pump on the wheel's own shaft close over the water, a tank up on a tower, and a main with two
            // taps on it that always run: the near one runs the harder.
            rig.wheel(1, 1, 3);
            rig.set(1, 1, 2, "wooden_shaft[axis=z]");
            rig.spring(1, -1, 4);
            rig.set(1, -1, 3, "pipe_mouth[facing=south,waterlogged=true]");
            rig.set(1, 0, 3, "ceramic_pipe");
            rig.set(1, 1, 3, "pump[facing=up]");
            for (int y = 2; y <= 4; y++) rig.set(1, y, 3, "ceramic_pipe");
            rig.vessel(1, 5, 3, "iron_tank", Solution.water(8000));
            for (int z = 4; z <= 5; z++) rig.set(1, 5, z, "cast_iron_pipe");
            for (int y = 4; y >= 0; y--) rig.set(1, y, 5, "cast_iron_pipe");
            for (int x = 2; x <= 9; x++) rig.set(x, 0, 5, "ceramic_pipe");
            for (int x : new int[] {3, 9}) {
                rig.set(x, 0, 6, "pipe_mouth[facing=south]");
                rig.stage.set(rig.p(x, -1, 7), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            }
            rig.supply("ceramic_pipe", 16);
            rig.supply("cast_iron_pipe", 8);
            rig.supply("pipe_mouth", 2);
            rig.supply("weir", 1);
            rig.supply("sump_gauge", 1);
        });
        add(Hall.FLUID, "treatment_line", 11, 7, rig -> {
            // Hard spring water through lime, sand and zeolite to an open tap; behind it, wash water with phenol in it over a bed of slimy stones.
            for (int[] at : new int[][] {{0, 1}, {2, 1}, {1, 0}, {0, 2}, {2, 2}, {1, 3}}) rig.set(at[0], 3, at[1], Blocks.GLASS.defaultBlockState());
            rig.set(1, 2, 1, Blocks.GLASS.defaultBlockState());
            rig.spring(1, 3, 1);
            rig.set(1, 3, 2, "pipe_mouth[facing=north,waterlogged=true]");
            for (int y = 2; y >= 0; y--) rig.set(1, y, 2, "cast_iron_pipe");
            for (int x : new int[] {2, 5, 7}) rig.set(x, 0, 2, "cast_iron_pipe");
            rig.set(3, 0, 2, "neutralization_pond[facing=east]");
            rig.set(4, 0, 2, "sand_filter[facing=east]");
            rig.set(6, 0, 2, "water_softener[facing=east]");
            rig.set(8, 0, 2, "pipe_mouth[facing=east]");
            rig.stage.set(rig.p(9, -1, 2), Blocks.AIR.defaultBlockState());
            rig.use(4, 3, 0, 2, "slaked_lime", UP);
            rig.use(16, 6, 0, 2, "salt", UP);
            rig.vessel(1, 1, 5, "iron_tank", Solution.of(8000, com.trtr.chem.OrganicSubstances.PHENOL, 0.05));
            rig.set(2, 1, 5, "ceramic_pipe");
            rig.set(3, 1, 5, "trickling_filter[facing=east]");
            rig.set(4, 1, 5, "ceramic_pipe");
            rig.set(4, 0, 5, "ceramic_pipe");
            rig.vessel(5, 0, 5, "iron_tank", null);
            rig.posts(3, 5, 1);
            if (rig.be(3, 1, 5) instanceof com.trtr.water.TreatmentBlockEntity stones) stones.ripen();
            rig.supply("slaked_lime", 16);
            rig.supply("salt", 16);
            rig.supply("zeolite", 4);
            rig.supply("tailings_pond", 1);
        });
        add(Hall.FLUID, "pumped_storage", 11, 9, rig -> {
            // The turbine on the spring has power to spare and a second one on its shaft takes it: lever on, it fills the glass tank
            // overhead out of the pit; lever off, that tank drives the shaft.
            rig.turbine(1, 1, 4);
            for (int z = 2; z <= 5; z++) rig.set(1, 0, z, "iron_shaft[axis=z]");
            rig.set(1, 0, 6, "water_turbine");
            BlockState glass = Blocks.GLASS.defaultBlockState();
            for (int y = 1; y <= 5; y++) for (Direction side : Direction.Plane.HORIZONTAL) rig.set(1 + side.getStepX(), y, 6 + side.getStepZ(), glass);
            for (int x = 0; x <= 4; x++) for (int z = 4; z <= 8; z++) {
                boolean wall = x == 0 || x == 4 || z == 4 || z == 8;
                if (x != 1 || z != 6) rig.set(x, 5, z, glass);
                if (wall) for (int y = 6; y <= 7; y++) rig.set(x, y, z, glass);
            }
            // One deep: a pump can only take the water down to its own mouth.
            for (int x = 1; x <= 6; x++) for (int z = 5; z <= 7; z++) rig.water(x, -1, z);
            rig.set(0, 0, 6, "minecraft:lever[face=wall,facing=west,powered=true]");
        });
        add(Hall.FLUID, "still_and_pans", 11, 5, rig -> {
            // Still: retort over a fire, beak to the condenser, receiver under it.
            rig.campfire(1, 0, 1);
            rig.vessel(1, 1, 1, "retort", Solution.of(800, FluidSubstances.SODIUM_CHLORIDE, 2));
            rig.set(2, 1, 1, "condenser");
            rig.vessel(2, 0, 1, "stoneware_vat", null);
            // Salt works: sea water in the sun, brine boiled down over a fire.
            // Only pans dry in the sun; the crystallising pond grows crystals from a liquor that is already strong.
            for (int x = 4; x <= 5; x++) rig.vessel(x, 0, 1, "evaporating_pan", Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 0.6));
            rig.vessel(6, 0, 1, "crystallising_pond", Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 5));
            rig.campfire(8, 0, 1);
            rig.vessel(8, 1, 1, "evaporating_pan", Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 4));
            // No fire under the lead pan and a roof over it: fire or sun concentrates the acid, and past 78 % it eats the lead
            // (that is the chemical works' own lesson; the first version of this exhibit was eaten through in ten minutes).
            rig.set(9, 0, 1, "minecraft:stone_bricks");
            rig.posts(10, 1, 3);
            rig.set(10, 3, 1, "minecraft:spruce_planks");
            rig.set(9, 3, 1, "minecraft:spruce_planks");
            rig.vessel(9, 1, 1, "lead_evaporating_pan", Solution.of(1000, FluidSubstances.SULFURIC_ACID, 3));
            rig.chain(3, 3, "wood_ash", "potash", "salt", "crystals", "unfired_glazed_jar", "glazed_jar");
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("wooden_bucket", 2);
            rig.supply("salt", 16);
        });
        add(Hall.FLUID, "towers_and_gas", 10, 4, rig -> {
            // Gas main into the foot of a three-segment tower; a flue with chimneys; a gas holder with its pressure switch.
            rig.set(0, 0, 1, "gas_pipe");
            rig.set(1, 0, 1, "gas_pipe");
            for (int y = 0; y < 3; y++) rig.set(2, y, 1, "absorption_tower");
            rig.liquid(2, 2, 1, Solution.water(200));
            rig.liquid(2, 0, 1, Solution.water(800));
            rig.set(4, 0, 1, "flue[facing=east]");
            rig.set(5, 0, 1, "flue[facing=east]");
            rig.set(5, 1, 1, "chimney");
            rig.set(5, 2, 1, "chimney");
            rig.set(5, 3, 1, "chimney");
            rig.set(5, 0, 2, "gas_holder");
            rig.set(5, 1, 2, "pressure_switch[facing=down]");
            rig.set(6, 0, 2, "minecraft:lever");
            rig.set(8, 0, 1, "gas_holder");
            rig.set(8, 0, 2, "gas_pipe");
            rig.supply("gas_pipe", 16);
            rig.supply("chimney", 8);
        });
        hazard(Hall.FLUID, "acid_in_iron", 3, 3, rig -> {
            // Sulfuric acid in a plain iron tank: it eats through and spills.
            rig.loose(1, 0, 1, "iron_tank");
            rig.liquid(1, 0, 1, Solution.of(1000, FluidSubstances.SULFURIC_ACID, 5));
        });

        // ---- life and agriculture
        add(Hall.LIFE, "fields", 12, 9, rig -> {
            // Every crop at every age, one row each, an irrigation ditch between the rows; three soils at the far end.
            String[] crops = {"barley", "bean", "flax", "hemp", "gourd_vine", "minecraft:wheat"};
            for (int row = 0; row < crops.length; row++) {
                int z = 1 + row + row / 2;
                for (int age = 0; age <= 7; age++) {
                    rig.loose(1 + age, -1, z, "minecraft:farmland[moisture=7]");
                    rig.show(1 + age, 0, z, crops[row] + "[age=" + age + "]");
                }
            }
            for (int ditch = 0; ditch < 3; ditch++) {
                for (int x = 1; x <= 8; x++) rig.water(x, -1, 3 + 3 * ditch);
            }
            SoilRules.Soil[] soils = {
                    SoilRules.Soil.filled(90, 60, 60, 6.5), SoilRules.Soil.filled(5, 5, 5, 6.5),
                    SoilRules.Soil.filled(60, 60, 60, 4.5), SoilRules.Soil.filled(40, 40, 40, 6.8)};
            for (int plot = 0; plot < soils.length; plot++) {
                rig.loose(10, -1, 1 + 2 * plot, "minecraft:farmland[moisture=7]");
                Soils.set(rig.stage.level, rig.p(10, -1, 1 + 2 * plot), soils[plot]);
                rig.show(10, 0, 1 + 2 * plot, "barley[age=3]");
                rig.water(11, -1, 1 + 2 * plot);
            }
            rig.supply("barley", 16);
            rig.supply("bean", 16);
            rig.supply("flax_seeds", 16);
            rig.supply("hemp_seeds", 16);
            rig.supply("manure", 16);
            rig.supply("agricultural_lime", 16);
            rig.supply("minecraft:bone_meal", 16);
            rig.supply("superphosphate", 8);
            rig.supply("potash_fertilizer", 8);
            rig.supply("nitre_fertilizer", 8);
            rig.supply("flint_sickle", 1);
            rig.supply("wooden_plough", 1);
            rig.supply("litmus_paper", 4);
        });
        add(Hall.LIFE, "tannery_and_weaving", 12, 4, rig -> {
            rig.set(1, 0, 1, "tanning_pit");
            rig.use(1, 0, 1, rig.stack("agricultural_lime", 2), UP);
            rig.use(1, 0, 1, new ItemStack(Items.WATER_BUCKET), UP);
            rig.use(1, 0, 1, rig.stack("scraped_hide", 2), UP);
            rig.set(3, 0, 1, "hand_loom[facing=north]");
            for (int i = 0; i < 3; i++) rig.use(3, 0, 1, rig.stack("thread", 2), UP);
            rig.set(5, 0, 1, "oil_press[facing=north]");
            rig.set(7, 0, 1, "minecraft:stone");
            rig.set(7, 1, 1, "oil_lamp");
            rig.use(7, 1, 1, rig.stack("plant_oil"), UP);
            rig.set(8, 0, 1, "minecraft:stone");
            rig.set(8, 1, 1, "tallow_candle");
            rig.set(10, 0, 1, "manure_pen");
            rig.use(10, 0, 1, rig.stack("plant_fiber", 16), UP);
            rig.chain(0, 3, "hide", "scraped_hide", "limed_hide", "delimed_hide", "bark", "tanned_leather", "alum", "tawed_leather");
            rig.chain(8, 3, "flax_fiber", "spindle", "thread", "cloth");
            rig.supply("scraped_hide", 8);
            rig.supply("agricultural_lime", 8);
            rig.supply("bark", 16);
            rig.supply("alum", 8);
            rig.supply("salt", 8);
            rig.supply("flax_fiber", 16);
            rig.supply("spindle", 1);
            rig.supply("thread", 16);
            rig.supply("plant_oil", 4);
            rig.supply("water_skin", 1);
        });
        add(Hall.LIFE, "kitchen", 10, 4, rig -> {
            rig.set(1, 0, 1, "quern");
            rig.set(3, 0, 1, "brick_oven[facing=north]");
            rig.use(2, 3, 0, 1, "firewood", NORTH);
            rig.use(3, 0, 1, rig.stack("flour", 12), NORTH); // three measures to a loaf: four loaves of dough in one go
            rig.campfire(5, 0, 1);
            rig.set(5, 1, 1, "clay_pot");
            rig.set(7, 0, 1, "meat_rack");
            rig.use(7, 0, 1, new ItemStack(Items.BEEF), UP);
            rig.chain(0, 3, "barley", "flour", "steamer", "steamed_bun", "porridge", "stew", "dried_meat", "smoked_meat", "salted_meat");
            rig.supply("flour", 16);
            rig.supply("firewood", 16);
            rig.supply("barley", 16);
            rig.supply("minecraft:beef", 8);
            rig.supply("raw_fat", 4);
            rig.supply("salt", 8);
            rig.supply("water_skin", 1);
            rig.supply("minecraft:bowl", 8);
            rig.supply("minecraft:torch", 4);
        });

        // ---- geology
        add(Hall.GEOLOGY, "specimen_wall", 20, 10, rig -> {
            java.util.Set<String> placed = new java.util.HashSet<>();
            int z = 1;
            for (String[] row : SPECIMENS) {
                specimenRow(rig, z, List.of(row));
                placed.addAll(List.of(row));
                z++;
            }
            // Whatever geology registers later that this list does not know yet.
            List<String> rest = new java.util.ArrayList<>();
            for (String id : ShowcaseData.get(rig.stage.level).hallIds(Hall.GEOLOGY)) {
                if (id.startsWith("block/" + TRTR.MODID + ":") && !placed.contains(id.substring(11))) rest.add(id.substring(11));
            }
            // (the hall's id list is written after the rigs; on the first build this row is filled by the next update)
            if (!rest.isEmpty()) specimenRow(rig, z, rest.subList(0, Math.min(rest.size(), 18)));
            rig.supply("gold_pan", 1);
            rig.supply("stone_hammer", 1);
            rig.supply("hand_lodestone", 1);
            rig.supply("minecraft:compass", 1);
        });
        add(Hall.GEOLOGY, "vein_section", 9, 3, rig -> {
            // A copper vein cut open: the flower and float on the grass, the iron hat, the green ore, the rich zone, the primary ore.
            String[] column = {"gossan", "malachite_ore[grade=medium]", "malachite_ore[grade=rich]", "chalcopyrite_ore[grade=medium]", "pyrite_ore"};
            for (int depth = 0; depth < column.length; depth++) {
                for (int x = 0; x < 9; x++) {
                    boolean vein = Math.abs(x - 4) <= 1;
                    rig.show(x, column.length - 1 - depth, 1, vein ? column[depth] : depth == 0 ? "minecraft:dirt" : "schist");
                }
            }
            for (int x = 0; x < 9; x++) rig.show(x, column.length, 1, "minecraft:grass_block");
            rig.show(4, column.length + 1, 1, "copper_flower");
            rig.show(6, column.length + 1, 1, "malachite_float");
            rig.chain(1, 0, chunk(OreType.MALACHITE), chunk(OreType.CHALCOCITE), chunk(OreType.CHALCOPYRITE), chunk(OreType.PYRITE),
                    rig.stack("ore_chunk"), rig.stack("lignite"), rig.stack("anthracite"));
        });

        // ---- ironworks and steam
        add(Hall.IRONWORKS, "coke_ovens", 12, 4, rig -> {
            rig.set(1, 0, 1, "beehive_oven[facing=north]");
            rig.chamber(1, 0, 1, "minecraft:bricks", 0);
            for (int i = 0; i < 10; i++) rig.use(1, 0, 1, new ItemStack(Items.COAL), NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            // By-product oven: its chamber above the core, the gas main through the condenser into a holder, tar into the barrel.
            rig.set(4, 0, 1, FIREBRICK);
            rig.set(4, 1, 1, "byproduct_oven[facing=north]");
            for (int[] d : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) rig.set(4 + d[0], 2, 1 + d[1], FIREBRICK);
            rig.set(4, 3, 1, FIREBRICK);
            rig.set(5, 1, 1, "condenser");
            rig.set(5, 0, 1, "large_barrel");
            rig.set(6, 1, 1, "gas_pipe");
            rig.set(7, 1, 1, "gas_holder");
            rig.set(6, 0, 1, "minecraft:stone_bricks");
            rig.set(7, 0, 1, "minecraft:stone_bricks");
            CokeOvenBlockEntity oven = rig.be(4, 1, 1);
            rig.check(oven.structureValid(), "by-product oven chamber: " + oven.scan().failure());
            for (int i = 0; i < 10; i++) oven.chargeCoal();
            rig.use(4, 1, 1, new ItemStack(Items.TORCH), NORTH);
            rig.loose(9, 0, 1, "coal_heap");
            rig.loose(10, 0, 1, "coked_heap");
            rig.chain(1, 3, "minecraft:coal", "washed_coal", "coke", "coal_tar_pitch", "coal_refuse");
            rig.supply("minecraft:coal", 64);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.IRONWORKS, "blast_furnace", 16, 9, rig -> {
            // 3x3 inside, seven high, in mortared firebrick; hearth in the middle of the floor. It runs by itself:
            // hoist, slag stopper, clay gun and pig machine on one shaft line, each worked by a solenoid.
            int c = 4;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) rig.set(c + dx, 0, c + dz, FIREBRICK);
            }
            rig.set(c, 0, c, "blast_furnace_hearth");
            for (int y = 1; y <= 7; y++) {
                for (int a = -1; a <= 1; a++) {
                    rig.set(c + a, y, c - 2, FIREBRICK);
                    rig.set(c + a, y, c + 2, FIREBRICK);
                    rig.set(c - 2, y, c + a, FIREBRICK);
                    rig.set(c + 2, y, c + a, FIREBRICK);
                }
                for (int[] corner : new int[][] {{-2, -2}, {-2, 2}, {2, -2}, {2, 2}}) rig.set(c + corner[0], y, c + corner[1], FIREBRICK);
            }
            rig.set(c + 2, 1, c, "blast_tuyere[facing=east]");
            rig.set(c, 1, c - 2, "iron_tap_hole[facing=north]");
            rig.set(c - 2, 1, c, "slag_notch[facing=west]");
            rig.set(c, 8, c, "charging_bell");
            rig.set(c, 8, c - 1, "gas_pipe");
            rig.set(c, 8, c - 2, "gas_holder");
            MultiblockCoreBlockEntity furnace = rig.be(c, 0, c);
            rig.check(furnace.scan().valid(), "blast furnace stack: " + furnace.scan().failure());
            rig.use(c, 8, c, rig.stack("coke", 24), UP); // the bed: it heats the hearth before the first ore comes down
            for (int round = 0; round < 10; round++) {
                rig.use(c, 8, c, chunk(OreType.HEMATITE), UP);
                rig.use(c, 8, c, rig.stack("coke", 12), UP);
                rig.use(c, 8, c, rig.stack("limestone"), UP);
            }
            // Blowing engine side: blower into the tuyere, a stove on either hand, driven by a four-block wheel.
            rig.set(c + 3, 0, c, "minecraft:stone_bricks");
            rig.set(c + 3, 1, c, "piston_blower[facing=west]");
            rig.set(c + 3, 0, c - 1, "minecraft:stone_bricks");
            rig.set(c + 3, 1, c - 1, "hot_blast_stove");
            rig.set(c + 3, 0, c + 1, "minecraft:stone_bricks");
            rig.set(c + 3, 1, c + 1, "hot_blast_stove");
            rig.set(c + 4, 0, c, "minecraft:stone_bricks");
            rig.set(c + 4, 1, c, "wooden_shaft[axis=x]");
            // A water turbine (25 kW): the blower takes 3 kW through its two stoves, more than a wheel gives.
            rig.turbine(c + 5, c + 1, 4);
            rig.set(c + 5, 0, c, "gearbox");
            rig.set(c + 5, 1, c, "gearbox");
            // Casting floor under the tap hole.
            rig.set(c, 0, c - 3, "sand_bed");
            rig.water(c + 1, -1, c - 3);
            rig.set(c + 1, 0, c - 3, "pig_caster[facing=east]");
            rig.set(c + 2, 0, c - 3, "minecraft:chest");
            // The clay gun over the runner, on the same turbine.
            rig.set(c, 1, c - 3, "clay_gun[facing=south]");
            rig.use(c, 1, c - 3, new ItemStack(Items.CLAY_BALL, 16), UP);
            for (int z = c - 1; z > c - 3; z--) rig.set(c + 5, 1, z, "wooden_shaft[axis=z]");
            rig.set(c + 5, 1, c - 3, "gearbox");
            rig.set(c + 4, 1, c - 3, "gearbox");
            for (int x = c + 2; x <= c + 3; x++) rig.set(x, 1, c - 3, "wooden_shaft[axis=x]");
            rig.set(c + 1, 1, c - 3, "gearbox"); // down to the pig machine, up to the line that goes round the furnace
            rig.set(c + 1, 2, c - 3, "gearbox");
            for (int x = 2; x <= c; x++) rig.set(x, 2, 1, "wooden_shaft[axis=x]");
            rig.set(1, 2, 1, "gearbox");
            for (int z : new int[] {2, 3, 5, 6}) rig.set(1, 2, z, "wooden_shaft[axis=z]");
            rig.set(1, 2, c, "gearbox");
            rig.set(1, 2, 7, "gearbox");
            rig.set(1, 1, 7, "wooden_shaft[axis=y]");
            rig.set(1, 0, 7, "gearbox");
            for (int x = 2; x <= 3; x++) rig.set(x, 0, 7, "wooden_shaft[axis=x]");
            // Slag: the stopper at the notch, a chest under it.
            rig.set(1, 0, c, "minecraft:chest");
            rig.set(1, 1, c, "slag_stopper[facing=east]");
            // Burden: the hoist against the back wall, its track up to the bell; the first skip loaded by hand.
            rig.set(c, 0, 7, "skip_hoist[facing=north]");
            for (int y = 1; y <= 8; y++) rig.set(c, y, 7, "skip_track[facing=north]");
            rig.use(c, 0, 7, chunk(OreType.HEMATITE), UP);
            rig.use(c, 0, 7, rig.stack("coke", 12), UP);
            rig.use(c, 0, 7, rig.stack("limestone"), UP);
            rig.hopper(c, 0, 8, "north");
            rig.set(c, 1, 8, "minecraft:chest[facing=south,type=left]");
            rig.set(c - 1, 1, 8, "minecraft:chest[facing=south,type=right]");
            for (int x = c - 1; x <= c; x++) {
                if (!(rig.stage.level.getBlockEntity(rig.p(x, 1, 8)) instanceof net.minecraft.world.Container chest)) continue;
                // Five batches to every three slots, so that the hopper never fills with one thing.
                for (int slot = 0; slot + 2 < chest.getContainerSize(); slot += 3) {
                    chest.setItem(slot, chunk(OreType.HEMATITE).copyWithCount(5));
                    chest.setItem(slot + 1, rig.stack("coke", 60));
                    chest.setItem(slot + 2, rig.stack("limestone", 5));
                }
            }
            // Orders: the comparator reads the hearth, and three steps of dust let a signal through from three up.
            for (int[] base : new int[][] {{3, 1}, {2, 1}, {2, 0}, {3, 0}, {c, 0}, {1, 3}, {1, 2}, {0, 2}, {0, 3}, {0, c}}) rig.set(base[0], 0, base[1], "minecraft:stone_bricks");
            rig.set(c, 1, 0, "solenoid[facing=south]");
            rig.set(3, 1, 1, "minecraft:comparator[facing=east]");
            for (int[] dust : new int[][] {{2, 1}, {2, 0}, {3, 0}, {1, 2}, {0, 2}, {0, 3}}) rig.set(dust[0], 1, dust[1], "minecraft:redstone_wire");
            rig.set(0, 1, c, "solenoid[facing=east]");
            rig.set(1, 1, 3, "minecraft:comparator[facing=south]");
            rig.set(c + 1, 0, 7, "solenoid[facing=west]"); // the hoist waits for the stock line by itself: a steady signal will do
            rig.set(c + 2, 0, 7, "minecraft:redstone_block");
            for (int[] coil : new int[][] {{c, 1, 0}, {0, 1, c}, {c + 1, 0, 7}}) rig.use(coil[0], coil[1], coil[2], rig.stack("dry_cell"), UP);
            rig.supply("dry_cell", 1);
            rig.use(c, 0, c, new ItemStack(Items.TORCH), UP);
            rig.check(furnace.isLit(), "the blast furnace did not light");
            rig.supply("minecraft:clay_ball", 16);
            rig.supply(chunk(OreType.HEMATITE).copyWithCount(32));
            rig.supply("coke", 64);
            rig.supply("coke", 64);
            rig.supply("limestone", 32);
            rig.supply("sand_mold", 4);
            rig.supply("molding_sand", 8);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.IRONWORKS, "strand_caster", 12, 6, rig -> {
            // A ladle of killed steel on a strand caster two rolls high, drawn by a water wheel. The bars, and the two heads among
            // them, lie in the barrel in front.
            rig.wheel(2, 1, 8);
            rig.set(2, 0, 2, "iron_shaft[axis=z]");
            rig.set(2, 0, 3, "strand_rolls[facing=west]");
            rig.set(1, 0, 3, "minecraft:barrel[facing=up]");
            for (int y = 1; y <= 2; y++) rig.set(2, y, 3, "strand_guide");
            rig.set(2, 3, 3, "strand_mould");
            rig.set(2, 4, 3, "steel_ladle");
            for (int y = 0; y <= 2; y++) rig.set(3, y, 3, "minecraft:spruce_fence");
            rig.vessel(3, 3, 3, "large_barrel", com.trtr.chem.Solution.water(8000));
            com.trtr.synthesis.LadleBlockEntity ladle = rig.be(2, 4, 3);
            ladle.pour(com.trtr.process.Steelmaking.pig(400, 0.3, 0.3, 0.6, 0), 1880);
            rig.supply("minecraft:copper_ingot", 4);
        });
        add(Hall.IRONWORKS, "drop_hammer", 12, 5, rig -> {
            // Gear blanks out of hot bars, two to a blank, as long as the heat lasts. The planer that sinks the dies stands by.
            rig.wheel(2, 1, 10);
            rig.set(2, 0, 2, "iron_shaft[axis=z]");
            rig.set(2, 0, 3, "drop_hammer[facing=west]");
            rig.set(4, 0, 3, "planer[facing=north]");
            com.trtr.steel.DropHammerBlockEntity hammer = rig.be(2, 0, 3);
            ItemStack die = com.trtr.steel.Dies.sunk(stamped(), com.trtr.component.Compositions.with(com.trtr.steel.SteelModule.FORGING_DIE.get(), com.trtr.process.Steelmaking.pig(32, 0.7, 0.3, 0.8, 0)));
            hammer.fit(die);
            ItemStack bars = com.trtr.forge.Workpieces.barOf(com.trtr.process.Steelmaking.pig(10, 0.3, 0.3, 0.6, 0)).copyWithCount(8);
            com.trtr.forge.Workpieces.setTemperature(bars, 1500, rig.stage.level.getGameTime() + 1200); // straight from the hearth when the wheel is up to speed
            hammer.insert(bars);
            rig.supply("wrought_iron_bar", 8);
        });
        add(Hall.IRONWORKS, "scrap_sorting", 12, 6, rig -> {
            // Mixed scrap from the hopper on top through a magnetic separator: iron to the chest on its left, copper, tin and
            // stainless to the one on its right. A grindstone stands by for what a magnet does not tell.
            rig.wheel(1, 1, 3);
            rig.set(1, 0, 2, "gearbox[axis=z,ratio=5]");
            rig.set(2, 0, 2, "dynamo");
            for (int x = 2; x <= 4; x++) rig.wire(x, 0, 3, "overhead_wire");
            rig.set(4, 0, 4, "magnetic_separator[facing=south]");
            rig.set(3, 0, 4, "minecraft:chest[facing=south]");
            rig.set(5, 0, 4, "minecraft:chest[facing=south]");
            ItemStack clean = com.trtr.ironworks.IronworksModule.chips(com.trtr.process.Steelmaking.pig(4, 0.2, 0.1, 0.4, 0)).copyWithCount(24);
            ItemStack stainless = com.trtr.ironworks.IronworksModule.chips(com.trtr.process.Steelmaking.pig(4, 0.1, 0.3, 0.6, 0).plus(com.trtr.chem.ElectricSubstances.CHROMIUM, 1).plus(com.trtr.chem.ElectricSubstances.NICKEL, 0.5)).copyWithCount(8);
            ItemStack turnings = com.trtr.ironworks.IronworksModule.chips(com.trtr.component.Compositions.plainCopper(3)).copyWithCount(12);
            rig.hopper(4, 1, 4, "down", turnings, clean, rig.stack("tinplate", 6), stainless, new ItemStack(Items.COPPER_INGOT, 4));
            rig.set(8, 0, 4, "minecraft:grindstone[face=floor,facing=south]");
            rig.chain(7, 2, rig.stack("iron_scrap"), turnings.copyWithCount(1), rig.stack("tin_can"), stainless.copyWithCount(1));
            rig.supply("hand_lodestone", 1);
            rig.supply("wrought_iron_bar", 4);
            rig.supply("pig_iron", 4);
        });
        add(Hall.IRONWORKS, "steam_plant", 12, 5, rig -> {
            // Boiler with all its fittings and a feed pump drawing from the cistern; Watt engine, flywheel, rolling mill.
            rig.water(1, -1, 1);
            rig.set(1, 0, 1, "copper_boiler");
            rig.set(2, 0, 1, "watt_engine[facing=north]");
            // Without a governor an engine this lightly loaded races and trips after a minute (process.EngineGoverning).
            rig.use(2, 0, 1, rig.stack("centrifugal_governor"), UP);
            rig.set(3, 0, 1, "flywheel[axis=x]");
            rig.set(4, 0, 1, "rolling_mill[facing=north]");
            rig.use(1, 0, 1, new ItemStack(Items.WATER_BUCKET), UP);
            rig.use(1, 0, 1, rig.stack("safety_valve"), UP);
            rig.use(1, 0, 1, rig.stack("pressure_gauge"), UP);
            rig.use(1, 0, 1, rig.stack("water_gauge"), UP);
            rig.use(1, 0, 1, rig.stack("boiler_feed_pump"), UP);
            for (int i = 0; i < 10; i++) rig.use(1, 0, 1, new ItemStack(Items.COAL), UP);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), UP);
            // Coal from a hopper on top keeps the firebox stocked; the feed pump keeps the water up.
            rig.hopper(1, 1, 1, "down", new ItemStack(Items.COAL, 64), new ItemStack(Items.COAL, 64), new ItemStack(Items.COAL, 64),
                    new ItemStack(Items.COAL, 64), new ItemStack(Items.COAL, 64));
            rig.use(4, 0, 1, rig.stack("mill_roll", 2), UP);
            rig.use(4, 0, 1, rig.stack("mill_roll", 1), UP);
            // Something for the engine to turn without a hand at it: a millstone geared to the same line.
            rig.set(4, 0, 2, "millstone[facing=north]");
            rig.use(4, 0, 2, new ItemStack(Items.BONE, 64), UP);
            // The other engines and boilers, standing cold.
            rig.set(6, 0, 1, "iron_boiler");
            rig.set(7, 0, 1, "high_pressure_engine[facing=north]");
            rig.set(8, 0, 1, "steel_boiler");
            rig.set(9, 0, 1, "compound_engine[facing=north]");
            rig.set(10, 0, 1, "steam_turbine[facing=north]");
            rig.set(6, 0, 3, "copper_boiler");
            rig.set(7, 0, 3, "atmospheric_engine[facing=north]");
            rig.set(8, 0, 3, "piston_blower[facing=east]");
            rig.set(9, 0, 3, "acid_converter");
            rig.chain(0, 4, "centrifugal_governor", "valve_gear", "bored_cylinder", "bearing", "steel_shaft", "fire_grate");
            rig.supply("minecraft:coal", 64);
            rig.supply("minecraft:water_bucket", 1);
            rig.supply("minecraft:torch", 4);
            rig.supply("wrought_iron_bar", 16);
            rig.supply("iron_tongs", 1);
            rig.supply("safety_valve", 2);
            rig.supply("pressure_gauge", 2);
            rig.supply("water_gauge", 2);
            rig.supply("spiegeleisen", 8);
        });
        add(Hall.IRONWORKS, "steel_furnaces", 12, 8, rig -> {
            rig.set(1, 0, 1, "puddling_furnace[facing=north]");
            rig.chamber(1, 0, 1, FIREBRICK, 10);
            MultiblockCoreBlockEntity puddler = rig.be(1, 0, 1);
            rig.check(puddler.scan().valid(), "puddling furnace chamber: " + puddler.scan().failure());
            rig.use(1, 0, 1, rig.stack("pig_iron", 5), NORTH);
            for (int i = 0; i < 8; i++) rig.use(1, 0, 1, new ItemStack(Items.COAL), NORTH);
            rig.set(4, 0, 1, "open_hearth[facing=north]");
            rig.chamber(4, 0, 1, "silica_bricks", 8);
            rig.set(3, 0, 1, "hot_blast_stove");
            rig.set(5, 0, 1, "hot_blast_stove");
            MultiblockCoreBlockEntity hearth = rig.be(4, 0, 1);
            rig.check(hearth.scan().valid(), "open hearth chamber: " + hearth.scan().failure());
            rig.use(4, 0, 1, rig.stack("pig_iron", 10), NORTH);
            rig.use(4, 0, 1, rig.stack("wrought_iron_bar", 10), NORTH);
            for (int i = 0; i < 8; i++) rig.use(4, 0, 1, rig.stack("coke"), NORTH);
            rig.set(7, 0, 1, "crucible_steel_furnace[facing=north]");
            for (int y = 1; y <= 6; y++) rig.set(7, y, 1, "refractory_bricks");
            rig.use(7, 0, 1, rig.stack("wrought_iron_bar", 2), NORTH);
            rig.use(7, 0, 1, rig.stack("pig_iron", 2), NORTH);
            for (int i = 0; i < 8; i++) rig.use(7, 0, 1, rig.stack("coke"), NORTH);
            // The crucible furnace wants a blast to reach 1850 K: a powered bellows off a wheel behind.
            rig.wheel(2, 6, 1);
            rig.set(2, 0, 5, "wooden_shaft[axis=z]");
            rig.set(2, 0, 4, "gearbox");
            for (int x = 3; x <= 8; x++) rig.set(x, 0, 4, "wooden_shaft[axis=x]");
            rig.set(9, 0, 4, "gearbox");
            rig.set(9, 0, 3, "wooden_shaft[axis=z]");
            rig.set(9, 0, 2, "wooden_shaft[axis=z]");
            rig.set(9, 0, 1, "camshaft[axis=z]");
            rig.set(8, 0, 1, "powered_bellows[facing=west]");
            rig.set(11, 0, 1, "basic_converter");
            rig.set(11, 0, 3, "silica_bricks");
            rig.set(11, 1, 3, "dolomite_bricks");
            rig.chain(0, 3, "pig_iron", "rabble", "iron_bloom", "wrought_iron_bar", "spiegeleisen", "sampling_spoon", "blast_furnace_slag");
            rig.supply("pig_iron", 32);
            rig.supply("wrought_iron_bar", 16);
            rig.supply("coke", 64);
            rig.supply("minecraft:coal", 64);
            rig.supply("rabble", 1);
            rig.supply("sampling_spoon", 1);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.IRONWORKS, "machine_shop", 12, 7, rig -> {
            // A two-block wheel, geared up five times, turns a line of gearboxes and shafts; one machine tool on each gearbox.
            rig.wheel(1, 1, 2);
            rig.set(1, 0, 2, "gearbox[axis=z,ratio=5]");
            String[] tools = {"boring_mill", "screw_lathe", "planer", "grinder"};
            for (int index = 0; index < tools.length; index++) {
                int x = 3 + 2 * index;
                rig.set(x - 1, 0, 2, "iron_shaft[axis=x]");
                rig.set(x, 0, 2, "gearbox");
                rig.bearing(x, 0, 2);
                rig.set(x, 0, 3, tools[index] + "[facing=north]");
            }
            // One barrel of oil beside the line: a pipe along over the tools, and a bottle to every third place, for the line and the tools both.
            for (int x = 3; x <= 9; x++) rig.set(x, 2, 3, "ceramic_pipe");
            for (int x = 3; x <= 9; x += 3) rig.set(x, 1, 3, "drip_oiler");
            for (int y = 0; y <= 1; y++) rig.set(2, y, 3, "minecraft:oak_fence");
            rig.vessel(2, 2, 3, "large_barrel", com.trtr.chem.Oils.of(com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K, com.trtr.chem.PetroleumSubstances.ICOSANE, 5)));
            rig.set(1, 0, 4, "treadle_lathe[facing=north]");
            rig.use(1, 0, 4, new ItemStack(Items.COPPER_INGOT), UP);
            // Try-fit bench between a chest of shafts and a chest of bushings: right-click to sample twelve pairs at random.
            rig.set(5, 0, 4, "trial_bench[facing=north]");
            rig.set(4, 0, 4, "minecraft:chest[facing=north]");
            rig.set(6, 0, 4, "minecraft:chest[facing=north]");
            if (rig.stage.level.getBlockEntity(rig.p(4, 0, 4)) instanceof net.minecraft.world.Container shafts) {
                shafts.setItem(0, rig.stack("steel_shaft", 16));
            }
            if (rig.stage.level.getBlockEntity(rig.p(6, 0, 4)) instanceof net.minecraft.world.Container seats) {
                seats.setItem(0, rig.stack("turned_bushing", 16));
            }
            ItemStack jig = rig.stack("fixture");
            jig.set(com.trtr.fit.FitModule.HOLDS.get(), "trtr:steel_shaft");
            rig.chain(0, 6, rig.stack("crude_lead_screw"), rig.stack("lead_screw"), rig.stack("precision_lead_screw"), rig.stack("rough_cylinder"),
                    rig.stack("bored_cylinder"), rig.stack("gear_blank"), rig.stack("cut_gear"), rig.stack("machine_frame"), rig.stack("machined_frame"),
                    rig.stack("turned_bushing"), rig.stack("steel_spring"), jig.copy());
            rig.supply("limit_gauge", 1);
            rig.supply("micrometer", 1);
            rig.supply("iron_file", 1);
            rig.supply("listening_rod", 1);
            rig.supply(jig);
            rig.supply("steel_spring", 4);
            rig.supply("crude_lead_screw", 2);
            rig.supply("rough_cylinder", 4);
            rig.supply("gear_blank", 8);
            rig.supply("machine_frame", 2);
            rig.supply("iron_chisel_head", 4);
            rig.supply("minecraft:copper_ingot", 8);
        });
        Rigs.blast(Hall.IRONWORKS, "dry_boiler", 3, 3, rig -> {
            // A fired boiler with no water, no gauge and no safety valve. Light it and step back.
            rig.loose(1, 0, 1, "copper_boiler");
            for (int i = 0; i < 10; i++) rig.use(1, 0, 1, new ItemStack(Items.COAL), UP);
            rig.supply("minecraft:torch", 2);
        });
    }

    private static void specimenRow(Rig rig, int z, List<String> names) {
        for (int index = 0; index < names.size(); index++) {
            String name = names.get(index);
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name));
            if (block == Blocks.AIR) continue;
            BlockPos at = rig.p(1 + index, 0, z);
            rig.stage.set(at, block.defaultBlockState());
            rig.stage.label(at.getX() + 0.5, at.getY() + (index % 2 == 0 ? 1.05 : 1.35), at.getZ() + 0.5, 0.25F, 0x90101418,
                    net.minecraft.network.chat.Component.translatable(block.getDescriptionId()));
        }
    }

    private MidRigs() {}
}

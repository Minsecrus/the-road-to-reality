package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;

import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Rigs of the final round (docs/035 section 4): lines that run on their own, material going in at one end and
 * product coming out at the other, fed by hoppers and driven by shafts or wires.
 */
final class FinalRigs {
    private static ItemStack chunk(OreType type) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM);
    }

    /** Fills every slot of the container at a rig position with copies of a stack. */
    static void stock(Rig rig, int x, int y, int z, ItemStack stack) {
        if (rig.stage.level.getBlockEntity(rig.p(x, y, z)) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) container.setItem(slot, stack.copy());
        }
    }

    /** Redstone dust, laid first and joined up afterwards, the way it joins when a player lays it. */
    static void dust(Rig rig, int[][] cells) {
        for (int[] c : cells) rig.set(c[0], c[1], c[2], "minecraft:redstone_wire");
        for (int[] c : cells) {
            var pos = rig.p(c[0], c[1], c[2]);
            rig.stage.level.setBlock(pos, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(
                    rig.stage.level.getBlockState(pos), rig.stage.level, pos), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

    static void register() {
        // ---- ore in, metal out: calamine from a chest through the stamps into a lit zinc retort, ingots into a chest
        add(Hall.LEADSILVER, "ore_to_metal", 10, 5, rig -> {
            // A wheel on posts turns the camshaft of the stamps, which stand over the retort.
            rig.wheel(1, 3, 1, 2);
            rig.posts(1, 2, 3);
            rig.set(1, 3, 2, "wooden_shaft[axis=z]");
            rig.posts(1, 3, 3);
            rig.set(1, 3, 3, "camshaft[axis=z]");
            rig.set(2, 3, 3, "stamp_mill[facing=north]");
            // Ore chest over the stamps; the crushed ore drops through a hopper into the charge hole of the retort.
            rig.set(2, 5, 3, "minecraft:chest");
            stock(rig, 2, 5, 3, chunk(OreType.SMITHSONITE).copyWithCount(64));
            rig.set(2, 4, 3, "minecraft:hopper[facing=down]");
            rig.set(2, 2, 3, "minecraft:hopper[facing=down]");
            rig.set(2, 1, 3, "zinc_retort");
            // Charcoal from the side: reductant while the charge still wants it, fuel the rest of the time.
            rig.set(2, 2, 2, "minecraft:chest");
            stock(rig, 2, 2, 2, new ItemStack(Items.CHARCOAL, 64));
            rig.set(2, 1, 2, "minecraft:hopper[facing=south]");
            // Zinc ingots and the spent charge (slag) out below, into the product chest.
            rig.set(2, 0, 3, "minecraft:hopper[facing=east]");
            rig.set(3, 0, 3, "minecraft:chest");
            rig.use(6, 2, 1, 3, "minecraft:charcoal", NORTH);
            rig.use(2, 1, 3, new ItemStack(Items.TORCH), NORTH);
            rig.check(rig.state(2, 1, 3).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT),
                    "the retort did not light");
            rig.supply(chunk(OreType.SMITHSONITE).copyWithCount(64));
            rig.supply("minecraft:charcoal", 64);
            rig.supply("minecraft:torch", 4);
        });

        // ---- the ammonia works: charcoal, water and air in, ammonia out, no gas put in by hand (docs/035)
        add(Hall.SYNTHESIS, "ammonia_works", 23, 14, rig -> {
            // One overshot wheel of one block (400 W) turns a line of 850 W: the powered bellows (150 W), the feed pump
            // (200 W) and the gas-house fan (500 W). Short of power, the bellows gives a stroke every eleven seconds or
            // so: five seconds of blast heat the bed, then it stands and steam goes through it and makes water gas.
            // The clutch before the camshaft lets go while the holders are being emptied: nothing would catch the gas.
            rig.wheel(2, 1, 1);
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(2, 0, 3, "gearbox");
            rig.set(3, 0, 3, "mine_fan[facing=east]");
            rig.set(2, 0, 4, "clutch[axis=z]");
            rig.set(2, 0, 5, "camshaft[axis=z]");
            com.trtr.power.TransmissionBlockEntity cams = rig.be(2, 0, 5);
            cams.setCam(new com.trtr.process.Cam(1, com.trtr.process.Cam.LIFTS, 0)); // one lobe: all a single wheel can press beside the fan and the pump
            rig.set(3, 0, 5, "powered_bellows[facing=east]");
            // Feed water: the pump lifts from a basin of three sources to the producer and the shift converter.
            for (int x = 0; x <= 2; x++) rig.water(x, -1, 3);
            rig.spring(1, -1, 3);
            rig.set(1, 0, 3, "pump[facing=up]");
            for (int x = 1; x <= 4; x++) rig.set(x, 1, 3, "ceramic_pipe");
            rig.set(4, 1, 4, "ceramic_pipe");
            rig.set(4, 0, 4, "ceramic_pipe");
            rig.set(5, 0, 4, "ceramic_pipe");
            // Producer, the blow gas up a stack; charcoal from a chest through a hopper on the south.
            rig.set(4, 0, 5, "gas_producer[facing=east]");
            for (int y = 1; y <= 3; y++) rig.set(4, y, 5, "chimney");
            rig.set(4, 1, 6, "minecraft:chest");
            stock(rig, 4, 1, 6, new ItemStack(Items.CHARCOAL, 64));
            rig.set(4, 0, 6, "minecraft:hopper[facing=north]");
            // Shift converter over a fire in the floor. The fire has been under it for two minutes before the producer is
            // lit: gas through a cold converter keeps its carbon monoxide, and that kills the iron catalyst.
            rig.campfire(5, -1, 5);
            rig.set(5, 0, 5, "shift_converter[facing=east]");
            rig.use(5, 0, 5, rig.stack("shift_catalyst"), UP);
            rig.<com.trtr.synthesis.ShiftConverterBlockEntity>be(5, 0, 5).setTemperatureK(690);
            // Two scrubbers in a row, each taking nine tenths of the carbon dioxide. The lye turns to soda, the slaked
            // lime on the bottom turns the soda back to lye: only lime is used up.
            for (int x = 6; x <= 7; x++) {
                rig.set(x, 0, 5, "gas_scrubber[facing=east]");
                rig.<com.trtr.synthesis.ScrubberBlockEntity>be(x, 0, 5).fill(
                        com.trtr.chem.Solution.of(3000, com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE, 20));
                rig.use(x == 6 ? 64 : 8, x, 0, 5, "slaked_lime", UP);
            }
            // The hydrogen main dives under a row of three holders (a holder lets its gas out sideways before it looks
            // down, so none goes back), then under the floor to a fourth: gas there means the three are quite full.
            // What nobody takes goes up the stack.
            rig.set(8, 0, 5, "gas_pipe");
            for (int x = 8; x <= 11; x++) rig.set(x, -1, 5, "gas_pipe");
            for (int z = 5; z <= 10; z++) rig.set(11, -2, z, "gas_pipe");
            for (int x = 6; x <= 10; x++) rig.set(x, -2, 10, "gas_pipe");
            rig.set(6, -1, 10, "gas_pipe");
            rig.set(5, -1, 10, "gas_pipe");
            for (int y = 0; y <= 3; y++) rig.set(5, y, 10, "chimney");
            rig.set(6, 0, 10, "gas_holder");
            for (int x = 9; x <= 12; x++) rig.set(x, 0, 5, "gas_holder");
            // Nitrogen out of the back of the air liquefier into the fourth holder of the row; the oxygen is let go.
            rig.set(13, 0, 5, "air_liquefier[facing=east]");
            // The make-up main behind the row, into the compressor; converter on a fire, condenser, two absorbers.
            for (int x = 9; x <= 12; x++) rig.set(x, 0, 4, "gas_pipe");
            // One turbine under six blocks of head (37 kW) for both: the liquefier takes its power through the compressor.
            rig.turbine(13, 1, 6);
            rig.set(13, 0, 2, "gearbox");
            rig.set(13, 0, 3, "gearbox");
            rig.set(13, 0, 4, "gas_compressor[facing=east]");
            rig.campfire(14, -1, 4);
            rig.set(14, 0, 4, "ammonia_converter[facing=east]");
            rig.use(14, 0, 4, rig.stack("iron_catalyst"), UP);
            rig.use(14, 0, 4, rig.stack("soft_iron_liner"), UP);
            rig.set(15, 0, 4, "ammonia_condenser");
            // The shaft on from the gearbox of the compressor turns the refrigerator of the condenser (2 kW).
            rig.set(14, 0, 3, "iron_shaft[axis=x]");
            rig.set(15, 0, 3, "gearbox");
            for (int x = 16; x <= 19; x++) {
                rig.set(x, 0, 4, "lead_scrubber[facing=east]");
                rig.liquid0(x, 0, 4);
                rig.liquid0(x, 0, 4);
            }

            // The controls. All four holders of the row (three hydrogen, one nitrogen) are opened together when they are
            // full and stay open until the last of them is empty, so three parts go in to one, exactly, every time.
            // Any gas left: a pressure switch and a repeater on each holder, then six repeaters (the last gas needs three
            // seconds more) to a comparator that lets the signal through only while the holders are already open.
            for (int x = 9; x <= 12; x++) {
                rig.set(x, 0, 6, "pressure_switch[facing=north]");
                rig.set(x, 0, 7, "minecraft:repeater[facing=north,delay=4]");
            }
            for (int x = 3; x <= 8; x++) rig.set(x, 0, 8, "minecraft:repeater[facing=east,delay=4]");
            rig.set(2, 0, 8, "minecraft:comparator[facing=east,mode=subtract]");
            rig.set(2, 0, 11, "minecraft:smooth_stone");
            rig.set(2, 0, 10, "minecraft:redstone_wall_torch[facing=north]");
            // Start: the switch on the overflow holder.
            rig.set(7, 0, 10, "pressure_switch[facing=west]");
            rig.set(7, 0, 11, "minecraft:repeater[facing=north]");
            // To the clutch, and over two steps of stone to the tops of the row.
            rig.set(1, 0, 4, "minecraft:repeater[facing=west]");
            rig.set(5, 0, 7, "minecraft:repeater[facing=west]");
            rig.set(8, 0, 6, "minecraft:smooth_stone");
            rig.set(8, 1, 5, "minecraft:smooth_stone");
            dust(rig, new int[][] {{9, 0, 8}, {10, 0, 8}, {11, 0, 8}, {12, 0, 8}, {2, 0, 9},
                    {1, 0, 8}, {0, 0, 8}, {0, 0, 9}, {0, 0, 10}, {0, 0, 11}, {1, 0, 11}, {0, 0, 12}, {0, 0, 13}, {1, 0, 13},
                    {2, 0, 13}, {3, 0, 13}, {4, 0, 13}, {5, 0, 13}, {5, 0, 12}, {6, 0, 12}, {7, 0, 12}, {6, 0, 11},
                    {0, 0, 7}, {0, 0, 6}, {0, 0, 5}, {0, 0, 4}, {1, 0, 6}, {2, 0, 6}, {3, 0, 6}, {3, 0, 7}, {4, 0, 7},
                    {6, 0, 7}, {7, 0, 7}, {7, 0, 6}, {8, 1, 6}, {8, 2, 5}, {9, 1, 5}, {10, 1, 5}, {11, 1, 5}, {12, 1, 5}});

            // Beside the line, not on it: ammonia burned over platinum for nitric acid.
            rig.set(21, 0, 4, "ammonia_burner[facing=east]");
            rig.use(21, 0, 4, rig.stack("platinum_gauze"), UP);
            rig.set(22, 0, 4, "stoneware_scrubber");
            rig.chain(15, 6, "raw_iron_catalyst", "iron_catalyst", "shift_catalyst", "soft_iron_liner", "platinum_gauze", "ammonium_nitrate");

            for (int n = 0; n < 4; n++) {
                rig.liquid0(4, 0, 5);
                rig.liquid0(5, 0, 5);
            }
            rig.use(16, 4, 0, 5, "minecraft:charcoal", UP);
            rig.use(4, 0, 5, new ItemStack(Items.FLINT_AND_STEEL), UP);
            rig.check(rig.<com.trtr.synthesis.GasProducerBlockEntity>be(4, 0, 5).isLit(), "the gas producer did not light");
            rig.supply("minecraft:charcoal", 64);
            rig.supply("slaked_lime", 64);
            rig.supply("caustic_soda", 16);
            rig.supply("shift_catalyst", 1);
            rig.supply("iron_catalyst", 2);
            rig.supply("soft_iron_liner", 1);
            rig.supply("platinum_gauze", 1);
            rig.supply("minecraft:flint_and_steel", 1);
        });
    }

    private FinalRigs() {}
}

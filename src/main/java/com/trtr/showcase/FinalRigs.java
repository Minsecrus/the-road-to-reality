package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.NORTH;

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

        // ---- the gas train of the ammonia works: producer, shift converter, scrubber, hydrogen into holders
        add(Hall.SYNTHESIS, "water_gas", 12, 9, rig -> {
            // One overshot wheel of one block (400 W) turns a line of 850 W: the powered bellows (150 W), the feed pump
            // (200 W) and the gas-house fan (500 W). Short of power, the line runs at under half speed, so the bellows
            // gives a stroke every eleven seconds or so: five seconds of blast heat the bed, then it stands, and with no
            // blast the producer runs steam through it and makes water gas. At full speed it would never stop blowing.
            rig.wheel(1, 7, 1);
            rig.set(1, 0, 6, "wooden_shaft[axis=z]");
            rig.set(1, 0, 5, "gearbox");
            rig.set(2, 0, 5, "mine_fan[facing=east]");
            rig.set(1, 0, 4, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "camshaft[axis=z]");
            rig.set(2, 0, 3, "powered_bellows[facing=east]");
            // Feed water: the pump lifts from a basin of three sources (the middle one refills) up a pipe to the
            // producer and the shift converter.
            for (int z = 4; z <= 6; z++) rig.water(0, -1, z);
            rig.set(0, 0, 5, "pump[facing=up]");
            for (int[] d : new int[][] {{0, 1, 5}, {0, 1, 4}, {1, 1, 4}, {2, 1, 4}, {3, 1, 4}, {3, 0, 4}, {4, 0, 4}}) {
                rig.set(d[0], d[1], d[2], "ceramic_pipe");
            }
            // Producer, blow gas into the holder on top; charcoal from a chest through a hopper on the north.
            rig.set(3, 0, 3, "gas_producer[facing=east]");
            rig.set(3, 1, 3, "gas_holder");
            rig.set(3, 1, 2, "minecraft:chest");
            stock(rig, 3, 1, 2, new ItemStack(Items.CHARCOAL, 64));
            rig.set(3, 0, 2, "minecraft:hopper[facing=south]");
            // Shift converter over a fire in the floor, the scrubber with water, and the washed gas along a main past
            // four holders; what they cannot take goes out of the open end.
            rig.campfire(4, -1, 3);
            rig.set(4, 0, 3, "shift_converter[facing=east]");
            rig.use(4, 0, 3, rig.stack("shift_catalyst"), net.minecraft.core.Direction.UP);
            // Lye in a glazed scrubber (an iron one rusts in plain water): it takes out the carbon dioxide of the shift.
            rig.set(5, 0, 3, "stoneware_scrubber[facing=east]");
            if (rig.stage.level.getBlockEntity(rig.p(5, 0, 3)) instanceof com.trtr.synthesis.ScrubberBlockEntity scrubber) {
                scrubber.fill(com.trtr.chem.Solution.of(1800, com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE, 30));
            }
            for (int x = 6; x <= 10; x++) rig.set(x, 0, 3, "gas_pipe");
            for (int x = 7; x <= 10; x += 3) {
                rig.set(x, 0, 2, "gas_holder");
                rig.set(x, 0, 4, "gas_holder");
            }
            rig.liquid0(3, 0, 3);
            rig.liquid0(4, 0, 3);
            for (int i = 0; i < 16; i++) rig.use(3, 0, 3, new ItemStack(Items.CHARCOAL), net.minecraft.core.Direction.UP);
            rig.use(3, 0, 3, new ItemStack(Items.FLINT_AND_STEEL), net.minecraft.core.Direction.UP);
            rig.check(rig.<com.trtr.synthesis.GasProducerBlockEntity>be(3, 0, 3).isLit(), "the gas producer did not light");
            rig.supply("minecraft:charcoal", 64);
            rig.supply("shift_catalyst", 1);
            rig.supply("caustic_soda", 16);
            rig.supply("minecraft:flint_and_steel", 1);
        });
    }

    private FinalRigs() {}
}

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
    }

    private FinalRigs() {}
}

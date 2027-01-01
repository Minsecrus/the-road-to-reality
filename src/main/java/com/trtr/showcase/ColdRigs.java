package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.cold.CompressionSetBlockEntity;
import com.trtr.cold.IcePlantBlockEntity;
import com.trtr.life.LifeModule;
import com.trtr.life.Perishables;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * The cold works (docs/051): one ammonia machine turning four coils at once — the brine jacket on a crystallising
 * pond, a cabinet, an insulated cold store with meat in it, and the ice plant whose cans go to the ice cellar.
 */
final class ColdRigs {
    /** Lines are laid first and joined up afterwards, the way they join when a player lays them. */
    private static void line(Rig rig, int[]... cells) {
        for (int[] cell : cells) rig.set(cell[0], cell[1], cell[2], "refrigerant_line");
        for (int[] cell : cells) {
            var pos = rig.p(cell[0], cell[1], cell[2]);
            rig.stage.level.setBlock(pos, Block.updateFromNeighbourShapes(rig.stage.level.getBlockState(pos), rig.stage.level, pos),
                    Block.UPDATE_ALL);
        }
    }

    private static int[] at(int x, int y, int z) {
        return new int[] {x, y, z};
    }

    /** Meat stamped with today's date, so that a visitor can compare what the cold kept with what it did not. */
    private static ItemStack today(Rig rig, net.minecraft.world.item.Item item) {
        ItemStack stack = new ItemStack(item, 8);
        stack.set(LifeModule.MADE_DAY.get(), Perishables.today(rig.stage.level));
        return stack;
    }

    private static void stock(Rig rig, int x, int y, int z, ItemStack stack) {
        if (rig.stage.level.getBlockEntity(rig.p(x, y, z)) instanceof Container container) container.setItem(0, stack);
    }

    static void register() {
        add(Hall.CHEMWORKS, "cold_works", 14, 9, rig -> {
            // ---- the machine: a turbine on the shaft, the cycle laid out west to east along z = 4
            rig.turbine(2, 1, 4);
            rig.set(2, 0, 2, "gearbox");
            rig.set(2, 0, 3, "gearbox");
            rig.set(2, 0, 4, "ammonia_compressor[facing=east]");
            rig.spring(4, -1, 4); // the condenser rejects its heat into the water under it: 30 °C, the best it gets
            rig.set(4, 0, 4, "refrigerant_condenser[facing=east]");
            rig.set(6, 0, 4, "expansion_valve[facing=east,setting=chill]");
            line(rig, at(3, 0, 4), at(5, 0, 4));

            // ---- the low-pressure header, running south past the coils and east to the cold store
            line(rig, at(7, 0, 3), at(7, 0, 4), at(7, 0, 5), at(7, 0, 6), at(7, 0, 7),
                    at(6, 0, 7), at(6, 1, 7), at(8, 0, 7), at(9, 0, 7), at(10, 0, 7));

            // ---- coil one: a brine jacket on the crystallising pond. Hot alum liquor cools in a third of the time
            // it would take in the open, and the crop comes down while a visitor is still watching.
            rig.set(8, 0, 3, "evaporator_coil[facing=east]");
            rig.vessel(8, 0, 2, "crystallising_pond",
                    Solution.of(1200, Mixture.of(360, FluidSubstances.ALUM, 7), 360));

            // ---- coil two: the kitchen cabinet
            rig.set(8, 0, 5, "evaporator_coil[facing=east]");
            rig.set(8, 0, 6, "refrigerator[facing=north]");
            stock(rig, 8, 0, 6, today(rig, Items.BEEF));

            // ---- coil three: the ice plant on its post, a pump keeping its cans full from a sunken pool, and a
            // hopper under it dropping the frozen cans into the ice cellar. An iron tank would do no good here:
            // its own rust hangs in the water and the plant will not freeze anything but clean water.
            for (int[] cell : new int[][] {{1, 5}, {2, 5}, {1, 6}, {2, 6}}) rig.water(cell[0], -1, cell[1]);
            rig.spring(2, -1, 5);
            rig.set(2, 0, 5, "pump[facing=up]"); // draws from the pool under it, delivers upward
            for (int z = 5; z <= 8; z++) rig.set(2, 1, z, "cast_iron_pipe");
            rig.set(3, 1, 8, "cast_iron_pipe");
            rig.set(4, 1, 8, "cast_iron_pipe");
            rig.set(5, 1, 7, "evaporator_coil[facing=west]");
            rig.set(5, 1, 8, "ice_plant[facing=south]");
            IcePlantBlockEntity plant = rig.be(5, 1, 8);
            plant.fill(Solution.water(com.trtr.process.Refrigeration.ICE_TANK_MB));
            rig.set(5, 0, 8, "minecraft:hopper[facing=north]");
            rig.set(5, 0, 7, "ice_box");
            line(rig, at(4, 1, 7), at(4, 2, 7), at(4, 3, 7),
                    at(5, 3, 7), at(6, 3, 7), at(7, 3, 7), at(8, 3, 7));

            // ---- coil four: the cold store, walled in insulating panel, with meat in a basket inside and the
            // same meat of the same day in a basket outside it
            rig.shell(10, -1, 5, 13, 2, 8, rig.s("insulating_panel"), true);
            rig.set(11, 0, 7, "evaporator_coil[facing=east]");
            line(rig, at(10, 0, 7), at(12, 0, 7), at(13, 0, 7), at(13, 1, 7), at(13, 2, 7), at(13, 3, 7));
            rig.set(11, 1, 6, "wicker_basket");
            stock(rig, 11, 1, 6, today(rig, Items.BEEF));
            rig.set(11, 0, 4, "wicker_basket");
            stock(rig, 11, 0, 4, today(rig, Items.BEEF));

            // ---- the return: every coil rises to a header at y = 3 and comes back to the compressor's suction
            line(rig, at(9, 0, 3), at(9, 1, 3), at(9, 2, 3), at(9, 3, 3),
                    at(9, 0, 5), at(9, 1, 5), at(9, 2, 5), at(9, 3, 5), at(9, 3, 4), at(9, 3, 6), at(9, 3, 7),
                    at(10, 3, 7), at(11, 3, 7), at(12, 3, 7),
                    at(8, 3, 3), at(7, 3, 3), at(6, 3, 3), at(5, 3, 3), at(4, 3, 3), at(3, 3, 3), at(2, 3, 3), at(1, 3, 3),
                    at(1, 3, 4), at(1, 2, 4), at(1, 1, 4), at(1, 0, 4));

            // ---- charge it: forty moles of ammonia through the gas main. The loop must be closed before it takes any.
            CompressionSetBlockEntity set = rig.be(2, 0, 4);
            set.receiveGas(Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, 60));

            rig.chain(11, 1, rig.stack("insulating_panel"), new ItemStack(Items.ICE));
            rig.supply("refrigerant_line", 16);
            rig.supply("insulating_panel", 16);
            rig.supply("evaporator_coil", 2);
            rig.supply("refrigerator", 1);
            rig.supply("ice_plant", 1);
        });
    }

    private ColdRigs() {}
}

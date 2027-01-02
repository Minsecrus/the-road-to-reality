package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;

import com.trtr.chem.Solution;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Steam mains, radiators and hot water (docs/059): one fire that turns a dynamo and then warms the street. */
final class HeatRigs {
    static void register() {
        add(Hall.IRONWORKS, "power_and_heat", 18, 8, rig -> {
            // The boiler house: coal from a hopper, feed from the tank the condensate comes home to.
            rig.vessel(1, 0, 3, "iron_tank", Solution.water(15_000));
            rig.water(2, -1, 3); // for what the condenser loses, when the tank has run out
            rig.set(2, 0, 3, "steel_boiler");
            for (String fitting : new String[] {"safety_valve", "pressure_gauge", "water_gauge", "boiler_feed_pump"}) rig.use(2, 0, 3, rig.stack(fitting), Direction.UP);
            for (int i = 0; i < 5; i++) rig.use(2, 0, 3, new ItemStack(Items.WATER_BUCKET), Direction.UP);
            for (int i = 0; i < 12; i++) rig.use(2, 0, 3, new ItemStack(Items.COAL), Direction.UP);
            rig.use(2, 0, 3, new ItemStack(Items.TORCH), Direction.UP);
            ItemStack coal = new ItemStack(Items.COAL, 64);
            rig.hopper(2, 1, 3, "down", coal.copy(), coal.copy(), coal.copy(), coal.copy(), coal.copy());
            // Live steam, thin pipe in felt, behind the machines: to the turbine and on to the reducing valve.
            for (int x = 2; x <= 7; x++) rig.set(x, 0, 2, "steam_pipe[lagged=true]");
            rig.set(8, 0, 2, "reducing_valve[facing=east]");
            rig.set(5, 0, 3, "steam_turbine[facing=north]");
            rig.use(5, 0, 3, rig.stack("centrifugal_governor"), Direction.UP);
            rig.set(6, 0, 3, "dynamo[facing=north]");
            // The steam nobody wants to heat with is condensed by a cooling tower standing in a pool against the turbine.
            rig.water(5, -1, 4);
            for (int y = 0; y <= 2; y++) rig.set(5, y, 4, "cooling_tower[facing=north]");
            rig.set(3, 0, 3, "cast_iron_pipe"); // the turbine's own condensate, straight back into the boiler
            rig.set(4, 0, 3, "cast_iron_pipe");
            // Exhaust, wide pipe: out of the top of the turbine, a stop valve, and the length of the street.
            for (int x = 5; x <= 14; x++) rig.set(x, 1, 3, x == 7 ? "steam_valve[open=true]" : "exhaust_pipe[lagged=true]");
            rig.set(9, 1, 2, "exhaust_pipe[lagged=true]");
            rig.set(9, 0, 2, "exhaust_pipe[lagged=true]");
            // A trap at the low end of each main, and one pipe home for both.
            rig.set(7, 0, 1, "steam_trap");
            rig.set(9, 0, 1, "steam_trap");
            for (int x = 1; x <= 9; x++) rig.set(x, 0, 0, "ceramic_pipe[lagged=true]");
            rig.set(1, 0, 1, "ceramic_pipe[lagged=true]");
            rig.set(1, 0, 2, "ceramic_pipe[lagged=true]");
            // Three radiators on steam, a rack of green wood drying over one, and a stack of it against the main itself.
            for (int x = 10; x <= 12; x++) {
                rig.set(x, 0, 4, Blocks.SPRUCE_PLANKS);
                rig.set(x, 1, 4, "cast_iron_radiator[facing=south]");
            }
            rig.set(11, 2, 4, "drying_rack[facing=south]");
            rig.use(11, 2, 4, rig.stack("green_firewood", 4), Direction.UP);
            rig.set(13, 2, 3, "green_firewood_stack");
            // Hot water: tank, pump, calorifier, a radiator, and home.
            rig.set(14, 0, 4, Blocks.SPRUCE_PLANKS);
            rig.set(14, 1, 4, "calorifier[facing=north]");
            rig.set(16, 0, 6, Blocks.BRICKS);
            rig.vessel(16, 1, 6, "iron_tank", Solution.water(6000));
            rig.set(15, 0, 6, "electric_motor[facing=north]");
            rig.set(15, 1, 6, "pump[facing=west]");
            for (BlockPos at : new BlockPos[] {new BlockPos(14, 1, 6), new BlockPos(13, 1, 6), new BlockPos(13, 1, 5), new BlockPos(13, 1, 4), new BlockPos(15, 1, 4), new BlockPos(17, 1, 4),
                    new BlockPos(17, 1, 5), new BlockPos(17, 1, 6)}) {
                rig.set(at.getX(), at.getY(), at.getZ(), "cast_iron_pipe[lagged=true]");
            }
            rig.set(16, 0, 4, Blocks.SPRUCE_PLANKS);
            rig.set(16, 1, 4, "cast_iron_radiator[facing=south]");
            // What the dynamo does with itself: the pump's motor, and a furnace that is never satisfied.
            rig.wire(6, 0, 4, "busbar");
            for (int x = 6; x <= 15; x++) rig.wire(x, 0, 5, "busbar");
            rig.set(8, 0, 6, "resistance_furnace");
            rig.use(8, 0, 6, rig.stack("graphite_electrode"), Direction.UP);
            ElectricFurnaceBlockEntity furnace = rig.be(8, 0, 6);
            furnace.setSetpoint(com.trtr.process.ElectricHeat.RESISTANCE_MAX_K);
            furnace.setOn(true);
            rig.check(rig.<SteamEngineBlockEntity>be(5, 0, 3).boiler() == null, "the turbine should stand away from the boiler");
            rig.supply("minecraft:coal", 64);
            rig.supply("felt", 16);
            rig.supply("steam_trap", 1);
            rig.supply("steam_pipe", 8);
            rig.supply("exhaust_pipe", 8);
            rig.supply("cast_iron_radiator", 2);
            rig.supply("green_firewood", 16);
        });
    }

    private HeatRigs() {}
}

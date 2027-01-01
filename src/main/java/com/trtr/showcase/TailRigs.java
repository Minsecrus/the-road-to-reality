package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.ordnance.OrdnanceModule;
import net.minecraft.world.level.block.Blocks;

/** Rigs for the metalwork and electricity left over from M4: exhausting lamps, the cannon, welded rails. */
final class TailRigs {
    static void register() {
        add(Hall.ELECTRIC, "lamp_works", 13, 5, rig -> {
            // The wheel turns the vacuum pump and a dynamo; lamps go in with their exhaust tubes open and come out sealed.
            rig.wheel(1, 1, 4);
            rig.set(1, 0, 2, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "gearbox[axis=z,ratio=5]"); // the pump on the slow side, the dynamo on the quick one
            rig.set(1, 0, 4, "mercury_vacuum_pump[facing=north]");
            rig.use(1, 0, 4, rig.stack("air_filled_lamp", 8), UP);
            rig.set(2, 0, 3, "dynamo[facing=north]");
            for (int x = 2; x <= 5; x++) rig.wire(x, 0, 4, "overhead_wire");
            rig.set(6, 0, 4, "incandescent_lamp");
            rig.chain(4, 2, "filament_pack", "carbon_filament", "air_filled_lamp", "incandescent_lamp");
            rig.supply("air_filled_lamp", 8);
            rig.supply("filament_pack", 8);
        });
        add(Hall.IRONWORKS, "gun", 13, 5, rig -> {
            // Loaded with two measures of powder, a ball and a fuse, and laid on a timber wall with sandstone and granite
            // behind it: a torch does the rest. The ball goes through the first two and stops at the granite.
            rig.set(1, 0, 2, "gun_carriage[facing=east]");
            rig.use(1, 0, 2, rig.stack("cannon_barrel"), UP);
            rig.use(2, 1, 0, 2, "black_powder", UP);
            rig.use(1, 0, 2, rig.stack("cannon_ball"), UP);
            rig.use(1, 0, 2, rig.stack("fuse"), UP);
            rig.check(rig.state(1, 0, 2).getValue(com.trtr.ordnance.GunCarriageBlock.BARREL) == 1, "the barrel is not on the carriage");
            rig.fill(9, 0, 1, 9, 1, 3, "minecraft:oak_planks");
            rig.fill(10, 0, 1, 10, 1, 3, "minecraft:sandstone");
            rig.fill(11, 0, 1, 12, 1, 3, "minecraft:granite");
            rig.chain(3, 4, "cannon_casting", "cannon_barrel", "cannon_ball", "rail_chair");
            rig.supply("cannon_ball", 8);
            rig.supply("black_powder", 32);
            rig.supply("fuse", 8);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.SYNTHESIS, "welded_rails", 13, 4, rig -> {
            // Thermite fired over the joint: 40 mol of iron runs down and welds nine rails into one.
            for (int x = 1; x <= 11; x++) rig.stage.set(rig.p(x, 0, 2), Blocks.RAIL.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RailBlock.SHAPE, net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST));
            rig.set(6, 1, 2, "thermite_pot[facing=north]");
            rig.use(6, 1, 2, rig.solid(TRTRSubstances.HEMATITE, 20), UP);
            rig.use(6, 1, 2, rig.solid(ElectricSubstances.ALUMINUM, 40), UP);
            rig.use(6, 1, 2, rig.solid(ElectricSubstances.MAGNESIUM, 0.1), UP);
            rig.check(rig.state(6, 0, 2).is(OrdnanceModule.WELDED_RAIL.get()), "the thermite did not weld the rails");
            rig.supply(rig.solid(TRTRSubstances.HEMATITE, 20).copyWithCount(4), rig.solid(ElectricSubstances.ALUMINUM, 40).copyWithCount(4),
                    rig.solid(ElectricSubstances.MAGNESIUM, 0.1).copyWithCount(4));
            rig.supply("minecraft:rail", 32);
            rig.supply("minecraft:minecart", 1);
        });
    }

    private TailRigs() {}
}

package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

/** Rigs for the metalwork and electricity left over from M4: exhausting lamps, the cannon, welded rails. */
final class TailRigs {
    static void register() {
        add(Hall.ELECTRIC, "lamp_works", 13, 5, rig -> {
            // The wheel turns the vacuum pump and a dynamo; lamps go in with their exhaust tubes open and come out sealed.
            rig.wheel(1, 1, 4);
            rig.set(1, 0, 2, "wooden_shaft[axis=z]");
            rig.set(1, 0, 3, "gearbox");
            rig.set(2, 0, 3, "mercury_vacuum_pump[facing=north]");
            rig.use(2, 0, 3, rig.stack("air_filled_lamp", 8), UP);
            rig.set(1, 0, 4, "dynamo[facing=north]");
            for (int x = 2; x <= 5; x++) rig.wire(x, 0, 4, "overhead_wire");
            rig.set(6, 0, 4, "incandescent_lamp");
            rig.chain(4, 2, "filament_pack", "carbon_filament", "air_filled_lamp", "incandescent_lamp");
            rig.supply("air_filled_lamp", 8);
            rig.supply("filament_pack", 8);
        });
    }

    private TailRigs() {}
}

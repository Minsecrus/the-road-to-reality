package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.TransformerCoilBlockEntity;
import net.minecraft.world.item.ItemStack;

/** Alternating current: the same power down two lines, a whole small grid, two machines waiting to be brought into step. */
final class GridRigs {
    private static final Mixture COPPER = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 1.25);
    private static final Mixture IRON = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 1.25);
    /** Lengths of wire on a coil, ten turns each: 110 V, 1100 V, and 143 V for the rectifier, whose arc keeps 20 V. */
    private static final int LOW = 2, HIGH = 20, FOR_ARC = 26;

    /** Iron wire: six times the resistance of copper, so a line of a few dozen blocks does for one of two hundred. */
    private static void iron(Rig rig, int x, int y, int z) {
        rig.set(x, y, z, "overhead_wire");
        rig.<ConductorBlockEntity>be(x, y, z).setComposition(Composition.of(IRON));
    }

    private static void coil(Rig rig, int x, int z, String facing, String kind, int wires) {
        rig.set(x, 0, z, kind + "[facing=" + facing + "]");
        rig.<TransformerCoilBlockEntity>be(x, 0, z).wind(wires, COPPER);
    }

    /** A transformer lying along x: its west side at x, the turns of either side given in lengths of wire. */
    private static void transformer(Rig rig, int x, int z, int west, int east) {
        coil(rig, x, z, "west", "transformer_coil", west);
        coil(rig, x + 1, z, "east", "transformer_coil", east);
    }

    /** Eight arc lamps, 4 kW, on both sides of a bus. */
    private static void lamps(Rig rig, int x, int z) {
        for (int i = 0; i < 4; i++) {
            rig.wire(x + i, 0, z, "overhead_wire");
            rig.set(x + i, 0, z - 1, "arc_lamp");
            rig.set(x + i, 0, z + 1, "arc_lamp");
        }
    }

    static void register() {
        add(Hall.GRID, "two_lines", 42, 10, rig -> {
            // One turbine turns two alternators. Both send 4 kW to eight arc lamps over the same length of the same iron wire
            // (2 ohm): the front line at 1100 V, the back line at 110 V as it comes. The meters stand at the foot of each line.
            rig.turbine(1, 8, 4);
            rig.set(1, 0, 1, "alternator[facing=south]");
            for (int z = 2; z <= 4; z++) rig.set(1, 0, z, "iron_shaft[axis=z]");
            rig.set(1, 0, 5, "alternator[facing=south]");
            for (int z = 6; z <= 7; z++) rig.set(1, 0, z, "iron_shaft[axis=z]");
            for (int z : new int[] {1, 5}) {
                rig.wire(2, 0, z, "overhead_wire");
                rig.wire(3, 0, z, "fuse_box");
                rig.wire(5, 1, z, "ammeter");
                rig.wire(5, 2, z, "voltmeter");
                iron(rig, 5, 3, z);
                for (int x = 5; x <= 36; x++) iron(rig, x, 4, z);
                for (int y = 1; y <= 3; y++) iron(rig, 36, y, z);
                for (int x = 12; x <= 30; x += 6) rig.posts(x, z, 4);
            }
            transformer(rig, 4, 1, LOW, HIGH);
            transformer(rig, 36, 1, HIGH, LOW);
            for (int x : new int[] {4, 5, 36, 37}) rig.wire(x, 0, 5, "overhead_wire");
            lamps(rig, 38, 1);
            lamps(rig, 38, 5);
            rig.supply("fuse_link", 8);
            rig.supply("overhead_wire", 64);
            rig.supply("transformer_coil", 2);
        });

        add(Hall.GRID, "substation", 37, 9, rig -> {
            // The turbine's alternator, up to 1100 V and down again, then a small works: an induction motor turns a line shaft with
            // two cement mills and a fan, capacitors beside it, and a rectifier feeds eighteen copper refining cells in series.
            rig.turbine(1, 7, 4);
            for (int z = 5; z <= 6; z++) rig.set(1, 0, z, "iron_shaft[axis=z]");
            rig.set(1, 0, 4, "alternator[facing=south]");
            rig.wire(2, 0, 4, "busbar"); // sixty amperes and more at 110 V: a fuse belongs where the works begin
            transformer(rig, 3, 4, LOW, HIGH);
            rig.wire(4, 1, 4, "ammeter");
            rig.wire(4, 2, 4, "voltmeter");
            rig.wire(4, 3, 4, "overhead_wire");
            for (int x = 4; x <= 14; x++) rig.wire(x, 4, 4, "overhead_wire");
            for (int y = 1; y <= 3; y++) rig.wire(14, y, 4, "overhead_wire");
            rig.posts(9, 4, 4);
            transformer(rig, 14, 4, HIGH, LOW);
            rig.wire(16, 0, 4, "ammeter");
            rig.wire(17, 0, 4, "voltmeter");
            rig.wire(18, 0, 4, "fuse_box");
            for (int x = 19; x <= 26; x++) rig.wire(x, 0, 4, "overhead_wire");
            rig.set(19, 0, 3, "incandescent_lamp");
            rig.set(24, 0, 3, "incandescent_lamp");

            // The works: motor, capacitors (two clicks: 4 kvar), and the line shaft at the height of the mills.
            rig.set(20, 0, 5, "induction_motor[facing=south]");
            rig.set(21, 0, 5, "capacitor_bank");
            for (int click = 0; click < 2; click++) rig.sneakUse(21, 0, 5, ItemStack.EMPTY, UP);
            // Mills and fan are built for thirty turns a minute, the motor makes a hundred and fifty: five to one down. Coupled
            // straight on, the fan asks for the cube of five times its power and the fuse goes before the shaft is up to speed.
            rig.set(20, 1, 5, "gearbox[axis=z,ratio=5]");
            rig.set(20, 1, 6, "gearbox");
            for (int x = 21; x <= 24; x++) rig.set(x, 1, 6, x % 2 == 0 ? "gearbox" : "iron_shaft[axis=x]");
            rig.set(25, 1, 6, "mine_fan[facing=east]");
            for (int x = 21; x <= 23; x += 2) rig.posts(x, 6, 1);
            for (int x = 22; x <= 24; x += 2) {
                rig.set(x, 1, 7, "millstone[facing=south]");
                rig.set(x, 2, 7, "minecraft:hopper[facing=down]");
                rig.set(x, 3, 7, "minecraft:barrel[facing=up]");
                if (rig.stage.level.getBlockEntity(rig.p(x, 3, 7)) instanceof net.minecraft.world.Container clinker) {
                    for (int slot = 0; slot < clinker.getContainerSize(); slot++) clinker.setItem(slot, rig.stack("cement_clinker", 64));
                }
                rig.set(x, 0, 7, "minecraft:hopper[facing=" + (x == 22 ? "west" : "east") + "]");
                rig.set(x == 22 ? 21 : 25, 0, 7, "minecraft:chest[facing=south]");
            }

            // The cell room: the arc keeps 20 V, so the coil it stands on has six lengths more than the bus asks for.
            coil(rig, 26, 3, "south", "transformer_coil", HIGH);
            coil(rig, 26, 2, "north", "mercury_rectifier", FOR_ARC);
            rig.wire(27, 0, 2, "ammeter");
            rig.wire(27, 1, 2, "voltmeter");
            ItemStack crude = Compositions.with(rig.i("crude_copper"), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 9.8).plus(com.trtr.chem.ElectricSubstances.SILVER, 0.02)
                    .plus(TRTRSubstances.IRON, 0.18));
            for (int z = 1; z <= 2; z++) {
                for (int x = 28; x <= 36; x++) {
                    rig.vessel(x, 0, z, "lead_tank", Solution.of(1000, Mixture.of(Heat.AMBIENT_K, FluidSubstances.COPPER_SULFATE, 0.8)
                            .plus(FluidSubstances.SULFURIC_ACID, 1.5), Heat.AMBIENT_K));
                    rig.set(x, 1, z, "copper_refining_cell");
                    for (int plate = 0; plate < 8; plate++) rig.use(x, 1, z, crude.copy(), UP);
                    rig.<CellBlockEntity>be(x, 1, z).setRating(1);
                }
            }
            rig.supply("cement_clinker", 64);
            rig.supply(crude.copyWithCount(16));
            rig.supply("fuse_link", 8);
            rig.supply("capacitor_bank", 1);
        });

        add(Hall.GRID, "in_step", 23, 7, rig -> {
            // Two wheels, two alternators, a lamp on each, and the switch between them open. The right-hand governor is set
            // 0.05 Hz fast, so the lamps swell and fade once in twenty seconds: close the switch when they are dark.
            int[] at = {2, 13};
            for (int x : at) {
                rig.wheel(x, 5, 4);
                rig.set(x, 0, 4, "gearbox[axis=z,ratio=5]");
                rig.set(x == 2 ? 3 : 12, 0, 4, "alternator[facing=south]");
            }
            for (int x : new int[] {3, 5, 7, 9, 11, 12}) rig.wire(x, 0, 3, "overhead_wire");
            rig.wire(4, 0, 3, "voltmeter");
            rig.wire(6, 0, 3, "fuse_box");
            rig.wire(8, 0, 3, "knife_switch");
            rig.use(8, 0, 3, ItemStack.EMPTY, UP);
            rig.wire(10, 0, 3, "fuse_box");
            rig.set(5, 0, 2, "arc_lamp");
            rig.set(11, 0, 2, "arc_lamp");
            rig.wire(7, 0, 2, "overhead_wire");
            rig.wire(9, 0, 2, "overhead_wire");
            rig.set(8, 0, 2, "synchroscope[facing=north]");
            rig.sneakUse(12, 0, 4, ItemStack.EMPTY, UP);
            rig.check(rig.<ConductorBlockEntity>be(8, 0, 3).isOpen(), "the switch between the alternators is not open");
            rig.supply("fuse_link", 16);
        });
    }

    private GridRigs() {}
}

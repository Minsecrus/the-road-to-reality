package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.circuit.Aerials;
import com.trtr.circuit.Board;
import com.trtr.circuit.CircuitBlueprintItem;
import com.trtr.circuit.CircuitModule;
import com.trtr.circuit.Etching;
import com.trtr.circuit.Examples;
import com.trtr.circuit.Hookup;
import com.trtr.circuit.Making;
import com.trtr.circuit.solve.Aerial;
import com.trtr.electric.ElectricModule;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The electronics hall: the bench with its boards, stations talking to each other, a cabinet that remembers. */
final class CircuitRigs {
    private static ItemStack board(Board board) {
        ItemStack stack = new ItemStack(switch (board.kind()) {
            case WOODEN -> CircuitModule.WOODEN_BOARD.get();
            case CHASSIS -> CircuitModule.CHASSIS_BOARD.get();
            case COPPER_CLAD -> CircuitModule.COPPER_CLAD_BOARD.get();
            case PRINTED -> CircuitModule.PRINTED_BOARD.get();
        });
        stack.set(CircuitModule.BOARD.get(), board);
        return stack;
    }

    /** The wire going straight up from the set below, a flat top of the given cells, and a mast under its far end. The hall's street is to the south. */
    private static Aerial aerial(Rig rig, int x, int z, int dx, int dz, int flat) {
        for (int y = 0; y < 7; y++) rig.set(x + dx * flat, y, z + dz * flat, "minecraft:spruce_fence");
        for (int y = 1; y <= 7; y++) rig.set(x, y, z, "aerial_wire");
        for (int k = 1; k <= flat; k++) rig.set(x + dx * k, 7, z + dz * k, "aerial_wire");
        return Aerials.measure(rig.stage.level, rig.p(x, 0, z));
    }

    /** Several things fitted into a machine, one right-click each. */
    private static void fit(Rig rig, int x, int z, ItemStack... things) {
        for (ItemStack thing : things) rig.use(x, 0, z, thing.copy(), Direction.NORTH);
    }

    static void register() {
        add(Hall.ELECTRONICS, "circuit_bench", 12, 5, rig -> {
            rig.set(1, 0, 2, "electrician_bench[facing=south]");
            BlockEntity bench = rig.stage.level.getBlockEntity(rig.p(1, 0, 2));
            if (bench instanceof com.trtr.circuit.BenchBlockEntity table) {
                table.items.setItem(com.trtr.circuit.BenchBlockEntity.BOARD, board(Examples.reactionSet(0.2)));
                table.items.setItem(com.trtr.circuit.BenchBlockEntity.BLUEPRINT, CircuitBlueprintItem.of(Examples.crystalSet(50)));
            }
            Board design = Examples.crystalSet(50), sheet = Board.empty(Board.Kind.COPPER_CLAD);
            Board traced = new Board(Board.Kind.COPPER_CLAD, design.volts(), java.util.List.of(), com.trtr.circuit.BenchBlockEntity.wires(design, sheet));
            rig.vessel(3, 0, 2, "stoneware_vat", Solution.of(1000, Mixture.of(Heat.AMBIENT_K, Etching.FERRIC_CHLORIDE, 2.5), Heat.AMBIENT_K));
            rig.chain(5, 2, board(design), CircuitBlueprintItem.of(design), board(traced),
                    board(new Board(Board.Kind.PRINTED, design.volts(), java.util.List.of(), traced.wires())), board(Examples.sender(Examples.sendingValve(), 250)),
                    board(Examples.flasher()));
            rig.supply(board(traced).copyWithCount(4), new ItemStack(CircuitModule.WOODEN_BOARD.get(), 4), new ItemStack(CircuitModule.CHASSIS_BOARD.get(), 4),
                    new ItemStack(CircuitModule.MAGNET_WIRE.get(), 32), new ItemStack(net.minecraft.world.item.Items.PAPER, 32));
            for (Board.Placed placed : design.parts()) rig.supply(placed.stack().copyWithCount(4));
        });
        add(Hall.ELECTRONICS, "wireless", 26, 6, rig -> {
            // One dynamo feeds two senders, each keyed by a flasher; three receivers at the other end, on masts of their own.
            // The wheel is slow, a dynamo wants five times its speed: a pair of gears between them.
            rig.wheel(1, 1, 3);
            rig.set(1, 0, 2, "gearbox[axis=z,ratio=5]");
            rig.set(2, 0, 2, "dynamo");
            for (int x = 2; x <= 10; x++) rig.wire(x, 0, 3, "overhead_wire");
            ItemStack key = new ItemStack(CircuitModule.MORSE_KEY.get());
            rig.set(3, 0, 4, "control_cabinet[facing=east]");
            fit(rig, 3, 4, board(Examples.flasher()));
            rig.set(4, 0, 4, "spark_transmitter[facing=south]");
            Aerial sparkWire = aerial(rig, 4, 4, -1, 0, 4);
            Board spark = Examples.loadedSpark(40);
            fit(rig, 4, 4, board(spark), key);
            double sparkHertz = Hookup.spark(spark, sparkWire).strike(100).hertz();
            rig.set(8, 0, 4, "control_cabinet[facing=east]");
            fit(rig, 8, 4, board(Examples.flasher()));
            rig.set(9, 0, 4, "radio_transmitter[facing=south]");
            Aerial valveWire = aerial(rig, 9, 4, 1, 0, 5);
            Board sender = Examples.sender(Examples.receivingValve(), 90);
            fit(rig, 9, 4, board(sender), key);
            double valveHertz = Hookup.transmitter(sender, 90, valveWire).send(false).swing().hertz();
            rig.set(10, 0, 4, "oscilloscope[facing=south]");

            ItemStack phones = new ItemStack(CircuitModule.HEADPHONES.get()), coherer = new ItemStack(CircuitModule.COHERER.get()), horn = new ItemStack(CircuitModule.LOUDSPEAKER.get());
            rig.set(17, 0, 4, "crystal_receiver[facing=south]");
            Aerial inker = aerial(rig, 17, 4, 0, -1, 4);
            fit(rig, 17, 4, board(Examples.tuned(Examples.cohererSet(30), 1, sparkHertz, 0, inker, coherer)), coherer);
            rig.set(16, 0, 4, "minecraft:redstone_lamp");
            rig.set(20, 0, 4, "crystal_receiver[facing=south]");
            Aerial crystal = aerial(rig, 20, 4, 0, -1, 4);
            fit(rig, 20, 4, board(Examples.tuned(Examples.crystalSet(30), 1, sparkHertz, 0, crystal, phones)), phones);
            rig.set(23, 0, 4, "radio_receiver[facing=south]");
            Aerial set = aerial(rig, 23, 4, 0, -1, 4);
            fit(rig, 23, 4, board(Examples.tuned(Examples.reactionSet(0.2), 3, valveHertz, 90, set, phones)), phones, new ItemStack(ElectricModule.DRY_CELL.get()));
            rig.supply(new ItemStack(ElectricModule.DRY_CELL.get(), 1), phones, horn, coherer, key, new ItemStack(CircuitModule.MICROPHONE.get()),
                    new ItemStack(CircuitModule.AERIAL_WIRE.get(), 32));
        });
        add(Hall.ELECTRONICS, "relay_memory", 6, 4, rig -> {
            rig.set(3, 0, 1, "control_cabinet[facing=south]");
            fit(rig, 3, 1, board(Examples.latch()), new ItemStack(ElectricModule.DRY_CELL.get()));
            rig.set(2, 0, 1, "minecraft:stone_button[face=floor]");
            rig.set(3, 0, 0, "minecraft:stone_button[face=floor]");
            rig.set(3, 1, 1, "minecraft:redstone_lamp");
            rig.supply(Making.RELAY.stack(3000).copyWithCount(8));
        });
    }

    private CircuitRigs() {}
}

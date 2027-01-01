package com.trtr;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.circuit.BenchBlockEntity;
import com.trtr.circuit.BenchMenu;
import com.trtr.circuit.Board;
import com.trtr.circuit.BoardMachineBlockEntity;
import com.trtr.circuit.CabinetBlockEntity;
import com.trtr.circuit.CircuitBlueprintItem;
import com.trtr.circuit.CircuitModule;
import com.trtr.circuit.Etching;
import com.trtr.circuit.Ether;
import com.trtr.circuit.Examples;
import com.trtr.circuit.Making;
import com.trtr.circuit.ReceiverBlockEntity;
import com.trtr.circuit.TransmitterBlockEntity;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Boards from the bench to the air: the solver has its own tests (circuit.SolverTest), these see that the machines ask it the right things. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CircuitGameTests {
    private static ItemStack stack(Board board) {
        ItemStack stack = new ItemStack(switch (board.kind()) {
            case WOODEN -> CircuitModule.WOODEN_BOARD.get();
            case CHASSIS -> CircuitModule.CHASSIS_BOARD.get();
            case COPPER_CLAD -> CircuitModule.COPPER_CLAD_BOARD.get();
            case PRINTED -> CircuitModule.PRINTED_BOARD.get();
        });
        stack.set(CircuitModule.BOARD.get(), board);
        return stack;
    }

    /** A machine with its board, fitting and dry cell, under an aerial eight blocks up and seven along. */
    private static <T extends BoardMachineBlockEntity> T machine(GameTestHelper helper, BlockPos pos, Block block, ItemStack fitting) {
        helper.setBlock(pos, block);
        T machine = helper.getBlockEntity(pos);
        machine.ensureElectricJoined();
        machine.setFitting(fitting);
        if (block != CircuitModule.CRYSTAL_RECEIVER.get()) machine.setCell(new ItemStack(ElectricModule.DRY_CELL.get()));
        if (block != CircuitModule.CONTROL_CABINET.get()) {
            for (int y = 1; y <= 8; y++) helper.setBlock(pos.above(y), CircuitModule.AERIAL_WIRE.get());
            for (int x = 1; x <= 7; x++) helper.setBlock(pos.above(8).east(x), CircuitModule.AERIAL_WIRE.get());
        }
        machine.refresh();
        return machine;
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(pos), state);
        return (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    /** The yard may be laid down turned round: a side of it as the world has it. */
    private static net.minecraft.core.Direction facing(GameTestHelper helper, net.minecraft.core.Direction side) {
        return helper.getTestRotation().rotate(side);
    }

    private static com.trtr.circuit.solve.Aerial aerial(GameTestHelper helper, BlockPos pos) {
        return com.trtr.circuit.Aerials.measure(helper.getLevel(), helper.absolutePos(pos));
    }

    @GameTest(template = "yard", timeoutTicks = 2400, skyAccess = true)
    public static void wordsCrossTheAir(GameTestHelper helper) {
        ItemStack key = new ItemStack(CircuitModule.MORSE_KEY.get());
        BlockPos sparkAt = new BlockPos(1, 2, 1), valveAt = new BlockPos(1, 2, 5), rivalAt = new BlockPos(1, 2, 9);
        BlockPos crystalAt = new BlockPos(16, 2, 13), valveSetAt = new BlockPos(16, 2, 17), cohererAt = new BlockPos(16, 2, 21), closeAt = new BlockPos(1, 2, 3);

        TransmitterBlockEntity spark = machine(helper, sparkAt, CircuitModule.SPARK_TRANSMITTER.get(), key);
        spark.setBoard(stack(Examples.loadedSpark(40)));
        spark.collect(true);
        helper.assertTrue(spark.onAir() == null, "Nothing goes out while the key is up");
        spark.hold(true);
        Ether.Signal buzz = spark.onAir();
        helper.assertTrue(buzz != null && buzz.halfWidth() > 1000, "A spark is broad: " + buzz + " " + spark.status().getString());

        ItemStack phones = new ItemStack(CircuitModule.HEADPHONES.get()), coherer = new ItemStack(CircuitModule.COHERER.get());
        ReceiverBlockEntity crystal = machine(helper, crystalAt, CircuitModule.CRYSTAL_RECEIVER.get(), phones);
        crystal.setBoard(stack(Examples.tuned(Examples.crystalSet(40), 1, buzz.hertz(), 0, aerial(helper, crystalAt), phones)));
        crystal.receiver(); // wait for the board to be worked out
        ReceiverBlockEntity.Reception heard = crystal.reception(spark);
        helper.assertTrue(heard.clear() > 0.9, "The crystal set hears the spark across the yard: " + heard);

        ReceiverBlockEntity inker = machine(helper, cohererAt, CircuitModule.CRYSTAL_RECEIVER.get(), coherer);
        inker.setBoard(stack(Examples.tuned(Examples.cohererSet(40), 1, buzz.hertz(), 0, aerial(helper, cohererAt), coherer)));
        inker.receiver();
        helper.assertTrue(inker.reception(spark).amperes() > 0, "Some voltage reaches the coherer: " + inker.reception(spark));

        // A second spark set in the same place on the same wavelength: neither can be read.
        TransmitterBlockEntity rival = machine(helper, rivalAt, CircuitModule.SPARK_TRANSMITTER.get(), key);
        rival.setBoard(stack(Examples.loadedSpark(40)));
        rival.collect(true);
        rival.hold(true);
        helper.assertTrue(crystal.reception(spark).clear() < 0.5, "Two stations at once drown each other: " + crystal.reception(spark));
        rival.hold(false);
        spark.hold(false);

        // The valve sender keeps to its own frequency; the reaction set is turned to it and hears it, the crystal set hears next to nothing.
        TransmitterBlockEntity sender = machine(helper, valveAt, CircuitModule.RADIO_TRANSMITTER.get(), key);
        sender.setBoard(stack(Examples.sender(Examples.receivingValve(), 90)));
        sender.collect(true);
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(valveAt));
        sender.collect(true);
        sender.hold(true);
        Ether.Signal carrier = sender.onAir();
        helper.assertTrue(carrier != null && carrier.watts() > 1e-4, "The valve oscillates: " + sender.status().getString());
        ReceiverBlockEntity set = machine(helper, valveSetAt, CircuitModule.RADIO_RECEIVER.get(), phones);
        set.setBoard(stack(Examples.tuned(Examples.reactionSet(0.1), 3, carrier.hertz(), 90, aerial(helper, valveSetAt), phones)));
        set.receiver();
        double dull = set.receiver().tuning().amperesPerSquareVolt();
        helper.assertTrue(set.reception(sender).clear() > 0.9, "The valve set hears it: " + set.reception(sender) + " " + set.status().getString());
        int reaction = 7;
        while (reaction < 100 && set.receiver() != null && set.receiver().howl() == null) set.turnKnob(7, reaction++ / 100F);
        helper.assertTrue(set.receiver() != null && set.receiver().howl() != null, "Turned too far, the reaction howls");
        set.turnKnob(7, (reaction - 3) / 100F);
        double keen = set.receiver().tuning().amperesPerSquareVolt();
        helper.assertTrue(keen > 3 * dull, "Just short of howling it is keener: " + keen + " against " + dull);
        set.turnKnob(7, 0.1F);
        sender.hold(false);

        helper.assertTrue(spark.send("CQ") == null, "The spark set takes a message");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(crystal.log().stream().anyMatch(line -> line.endsWith("CQ")), "CQ in the crystal set's book: " + crystal.log()))
                .thenExecute(() -> helper.assertTrue(sender.send("QRV") == null, "The valve set takes one too"))
                .thenWaitUntil(() -> helper.assertTrue(set.log().stream().anyMatch(line -> line.endsWith("QRV")), "QRV in the valve set's book: " + set.log()))
                .thenExecute(() -> helper.assertTrue(Civilization.level(helper.getLevel()) >= Milestone.ELECTRONICS.level(), "A valve has done its work"))
                // A reading goes the same way: an impulse sender holds the key down, the coherer's relay marks the far recorder's paper.
                // A coil on a dry cell carries only a few paces into a coherer.
                .thenExecute(() -> {
                    ReceiverBlockEntity close = machine(helper, closeAt, CircuitModule.CRYSTAL_RECEIVER.get(), coherer.copy());
                    close.setBoard(stack(Examples.tuned(Examples.cohererSet(40), 1, buzz.hertz(), 0, aerial(helper, closeAt), coherer)));
                    close.receiver();
                    com.trtr.fluid.VesselBlockEntity tank = place(helper, sparkAt.east(2), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL).defaultBlockState());
                    tank.fill(com.trtr.chem.Solution.water(0.6 * tank.freeMb()));
                    com.trtr.control.ImpulseBlockEntity meter = place(helper, sparkAt.east(), com.trtr.control.ControlModule.IMPULSE_SENDER.get().defaultBlockState()
                            .setValue(com.trtr.control.MountedBlock.FACING, facing(helper, net.minecraft.core.Direction.EAST)));
                    meter.dial(com.trtr.measure.Quantity.LEVEL, 0);
                    com.trtr.control.RecorderBlockEntity pen = place(helper, closeAt.west(), com.trtr.control.ControlModule.CHART_RECORDER.get().defaultBlockState()
                            .setValue(com.trtr.control.ControlBlock.FACING, facing(helper, net.minecraft.core.Direction.WEST)));
                    pen.settings(com.trtr.measure.Quantity.LEVEL, 0, com.trtr.control.RecorderBlockEntity.Feed.DURATION, 1);
                })
                .thenWaitUntil(() -> {
                    com.trtr.control.RecorderBlockEntity pen = helper.getBlockEntity(closeAt.west());
                    if (helper.getTick() % 20 == 0) pen.settled(new com.trtr.network.ElectricSettlement.Result(4000, 8, 0, 0, 1), 1, 1);
                    helper.assertTrue(Math.abs(pen.reading() - 60) < 1.5, "The level in the tank, read off across the air: " + pen.reading() + ", " + helper.<ReceiverBlockEntity>getBlockEntity(closeAt).reception(spark));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aCabinetRemembersAndCounts(GameTestHelper helper) {
        BlockPos at = new BlockPos(4, 2, 4), flashAt = new BlockPos(1, 2, 7);
        CabinetBlockEntity latch = machine(helper, at, CircuitModule.CONTROL_CABINET.get(), ItemStack.EMPTY);
        latch.setBoard(stack(Examples.latch()));
        latch.refresh();
        BlockPos set = at.relative(CabinetBlockEntity.side(helper.getBlockState(at), 0)), reset = at.relative(CabinetBlockEntity.side(helper.getBlockState(at), 1));
        CabinetBlockEntity flasher = machine(helper, flashAt, CircuitModule.CONTROL_CABINET.get(), ItemStack.EMPTY);
        flasher.setBoard(stack(Examples.flasher()));
        flasher.refresh();
        int[] changes = new int[2];
        for (int tick = 5; tick < 330; tick++) {
            helper.runAfterDelay(tick, () -> {
                int now = flasher.signal() > 0 ? 1 : 0;
                if (now != changes[1]) changes[0]++;
                changes[1] = now;
            });
        }
        helper.runAfterDelay(10, () -> helper.assertTrue(latch.signal() == 0, "Open to begin with: " + latch.status().getString()));
        helper.runAfterDelay(20, () -> helper.setBlock(set, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(30, () -> helper.setBlock(set, Blocks.AIR));
        // Off the cell and onto a line, which then sags for a second: another machine was switched on. The memory outlives it.
        helper.runAfterDelay(50, () -> {
            latch.settled(new com.trtr.network.ElectricSettlement.Result(200, 100, 0, 0, 1), 1, 1);
            latch.setCell(ItemStack.EMPTY);
            latch.settled(new com.trtr.network.ElectricSettlement.Result(80, 180, 0, 0, 0.45), 0.45, 1);
        });
        helper.runAfterDelay(62, () -> latch.setCell(new ItemStack(ElectricModule.DRY_CELL.get())));
        BlockPos front = at.relative(helper.getBlockState(at).getValue(com.trtr.circuit.CircuitBlock.FACING));
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(latch.signal() > 0, "It holds after the pulse is gone: " + latch.status().getString());
            helper.assertTrue(helper.getLevel().hasNeighborSignal(helper.absolutePos(front)) && !helper.getLevel().hasNeighborSignal(helper.absolutePos(set)),
                    "A solenoid in front of it would pull, the input side hears nothing");
        });
        helper.runAfterDelay(70, () -> helper.setBlock(reset, Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(80, () -> helper.setBlock(reset, Blocks.AIR));
        helper.runAfterDelay(100, () -> helper.assertTrue(latch.signal() == 0, "The second pulse lets go: " + latch.status().getString()));
        helper.runAfterDelay(340, () -> {
            helper.assertTrue(changes[0] >= 4 && changes[0] < 60, "The flasher goes on and off by itself, " + changes[0] + " times; " + flasher.status().getString());
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void aBoardIsLaidOutDrawnEtchedAndCopied(GameTestHelper helper) {
        BlockPos at = new BlockPos(4, 2, 4), vatAt = new BlockPos(6, 2, 4);
        helper.setBlock(at, CircuitModule.ELECTRICIAN_BENCH.get());
        BenchBlockEntity bench = helper.getBlockEntity(at);
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(helper.absolutePos(at).getCenter());
        BenchMenu menu = new BenchMenu(1, player.getInventory(), bench);
        Board wanted = Examples.crystalSet(40);
        bench.items.setItem(BenchBlockEntity.BOARD, new ItemStack(CircuitModule.WOODEN_BOARD.get()));
        for (Board.Placed placed : wanted.parts()) {
            menu.setCarried(placed.stack().copy());
            helper.assertTrue(menu.clickMenuButton(player, BenchMenu.place(placed.x(), placed.y(), placed.turn())), "Goes on the board: " + placed);
            helper.assertTrue(menu.getCarried().isEmpty(), "and out of the hand");
        }
        for (Board.Wire wire : wanted.wires()) helper.assertTrue(menu.clickMenuButton(player, BenchMenu.wire(wire.a(), wire.b())), "A wire: " + wire);
        for (int part = 0; part < wanted.parts().size(); part++) menu.clickMenuButton(player, BenchMenu.knob(part, 25));
        Board made = menu.board();
        helper.assertTrue(made.parts().size() == 4 && made.wires().equals(wanted.wires()), "The same circuit as laid out in code");

        // Saved and read back with everything on it.
        ItemStack board = menu.boardStack();
        ItemStack back = ItemStack.parseOptional(helper.getLevel().registryAccess(), (CompoundTag) board.save(helper.getLevel().registryAccess()));
        helper.assertTrue(ItemStack.matches(board, back), "A board survives being saved");

        // Drawn on paper, traced on a stack of copper-clad boards, etched, and the parts put on from the pockets.
        bench.items.setItem(BenchBlockEntity.BLUEPRINT, new ItemStack(Items.PAPER));
        helper.assertTrue(menu.clickMenuButton(player, BenchMenu.DRAW), "Drawn");
        Board design = CircuitBlueprintItem.design(bench.items.getItem(BenchBlockEntity.BLUEPRINT));
        helper.assertTrue(design != null && design.equals(made), "The drawing is of this board");
        ItemStack blanks = new ItemStack(CircuitModule.COPPER_CLAD_BOARD.get(), 3);
        ItemStack traced = BenchBlockEntity.assemble(design, blanks, player);
        helper.assertTrue(traced.getCount() == 3 && blanks.isEmpty(), "Three traced at one go");
        helper.setBlock(vatAt, FluidModule.block(VesselKind.GLAZED_JAR));
        VesselBlockEntity vat = helper.getBlockEntity(vatAt);
        double ferric = 1;
        vat.setSolution(Solution.of(500, Mixture.of(Heat.AMBIENT_K, Etching.FERRIC_CHLORIDE, ferric), Heat.AMBIENT_K));
        player.setItemInHand(InteractionHand.MAIN_HAND, traced);
        Etching.etch(helper.getLevel(), helper.absolutePos(vatAt), vat, traced, player);
        ItemStack etched = player.getInventory().items.stream().filter(stack -> stack.is(CircuitModule.PRINTED_BOARD.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(etched.getCount() == 3, "Three printed boards");
        double iron = vat.solution().solutes().amountOf(Etching.FERRIC_CHLORIDE) + vat.solution().solutes().amountOf(Etching.FERROUS_CHLORIDE);
        helper.assertTrue(Math.abs(iron - ferric) < 1e-6 && vat.solution().solutes().amountOf(Etching.FERRIC_CHLORIDE) < ferric, "The iron is all still in the bath, part of it spent");
        helper.assertTrue(BenchBlockEntity.assemble(design, etched, player).isEmpty(), "No parts, no board");
        for (Board.Placed placed : design.parts()) player.getInventory().add(placed.stack().copy());
        ItemStack copy = BenchBlockEntity.assemble(design, etched, player);
        helper.assertTrue(Board.of(copy) != null && Board.of(copy).parts().size() == 4 && etched.getCount() == 2, "The parts from the pockets are on it");
        List<ItemStack> left = player.getInventory().items.stream().filter(stack -> com.trtr.circuit.Part.of(stack) != null).toList();
        helper.assertTrue(left.isEmpty(), "and nowhere else: " + left);

        // A part made at the bench costs its wire, and poor copper makes a poor coil.
        Making.Recipe coil = Making.COIL.nearest(50, 8, 0);
        helper.assertTrue(coil.kind().make(player, com.trtr.haulage.Carried.of(player), coil).isEmpty(), "No wire, no coil");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theAssemblerWorksFromTheDrawing(GameTestHelper helper) {
        SettlerGameTests.floor(helper, Blocks.STONE);
        var owner = SettlerGameTests.player(helper, "circuit-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        BlockPos at = SettlerGameTests.CENTER;
        helper.setBlock(at, CircuitModule.ELECTRICIAN_BENCH.get());
        BenchBlockEntity bench = helper.getBlockEntity(at);
        Board design = Examples.crystalSet(50);
        bench.items.setItem(BenchBlockEntity.BLUEPRINT, CircuitBlueprintItem.of(design));
        var worker = SettlerGameTests.settler(helper, settlement);
        SettlerGameTests.civ(helper, 8);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, worker, at) != null, "Nobody has laid out a board here yet");
        owner.getInventory().add(stack(design));
        com.trtr.settler.Mastery.scan(helper.getLevel(), owner);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, worker, at) == null, "Now he may learn it");
        // Blanks for three, parts for two.
        SettlerGameTests.stock(helper, new ItemStack(CircuitModule.WOODEN_BOARD.get(), 3));
        for (Board.Placed placed : design.parts()) SettlerGameTests.stock(helper, placed.stack().copyWithCount(2));
        SettlerGameTests.work(helper, worker);
        int made = SettlerGameTests.stored(helper, stack -> Board.of(stack) != null && Board.of(stack).equals(design));
        helper.assertTrue(made == 2, "Two boards like the drawing in the store, " + made + "; " + com.trtr.settler.Profession.reported(worker));
        SettlerGameTests.finish(helper, settlement);
    }

    /** The same switch once laid out in single parts and once shrunk to a chip: a signal on input 1 draws the output coil in. */
    @GameTest(template = "empty")
    public static void aChipDoesWhatItsBoardDid(GameTestHelper helper) {
        com.trtr.circuit.Part germanium = new com.trtr.circuit.Part(com.trtr.circuit.Part.Kind.TRANSISTOR, 40, 1e-6, 0.15);
        com.trtr.circuit.Part planar = new com.trtr.circuit.Part(com.trtr.circuit.Part.Kind.TRANSISTOR, 120, 1e-14, 0.3);
        Board parts = new Examples.Draft(Board.Kind.WOODEN).volts(9).part(Making.RESISTOR.stack(10000), 3, 2, 0)
                .part(germanium.on(new ItemStack(com.trtr.semiconductor.SemiconductorModule.POINT_CONTACT_TRANSISTOR.get())), 6, 2, 0)
                .wire(Board.Terminal.INPUT_1, 202).wire(204, 205).wire(306, Board.Terminal.GROUND).wire(106, Board.Terminal.OUTPUT_2)
                .wire(Board.Terminal.OUTPUT_1, Board.Terminal.PLUS).board();
        var design = com.trtr.semiconductor.ChipDesign.read(stack(parts));
        helper.assertTrue(design != null && design.refusal() == null && design.count(com.trtr.circuit.Part.Kind.TRANSISTOR) == 1 && design.ohms() == 10000,
                "The mask aligner can read the board: " + design);
        ItemStack chip = new ItemStack(com.trtr.semiconductor.SemiconductorModule.INTEGRATED_CIRCUIT.get());
        chip.set(com.trtr.semiconductor.Chip.CHIP.get(), new com.trtr.semiconductor.Chip(design, planar));
        Board carrier = new Examples.Draft(Board.Kind.PRINTED).volts(9).part(chip, 8, 4, 0).wire(Board.Terminal.INPUT_1, 407)
                .wire(Board.Terminal.PLUS, 309).wire(Board.Terminal.OUTPUT_1, 409).wire(Board.Terminal.OUTPUT_2, 509).wire(Board.Terminal.GROUND, 609).board();
        for (Board board : List.of(parts, carrier)) {
            for (double signal : new double[] {0, 9}) {
                var hookup = com.trtr.circuit.Hookup.control(board, 9, new double[] {signal, 0, 0});
                var solver = new com.trtr.circuit.solve.Solver(hookup.net);
                helper.assertTrue(solver.operate(), "It settles");
                double amperes = Math.abs(solver.coilCurrent(hookup.output));
                helper.assertTrue(signal > 0 ? amperes > 4e-3 : amperes < 1e-3, board.kind() + " with " + signal + " V in: " + amperes);
            }
        }
        helper.succeed();
    }
}

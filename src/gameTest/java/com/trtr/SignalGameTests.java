package com.trtr;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.control.Chart;
import com.trtr.control.ControlBlock;
import com.trtr.control.ControlModule;
import com.trtr.control.ImpulseBlockEntity;
import com.trtr.control.MountedBlock;
import com.trtr.control.PositionerBlockEntity;
import com.trtr.control.ProcessControllerBlockEntity;
import com.trtr.control.RecorderBlockEntity;
import com.trtr.control.SenderBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.ValveBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import com.trtr.signal.SignalModule;
import com.trtr.signal.SignalWireBlock;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 走线的读数（docs/052）：从测头到表，从调节器到阀，隔着电报到另一头；线断、线短、表坏，量得出是哪一样。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SignalGameTests {
    private static final ElectricSettlement.Result LIVE = new ElectricSettlement.Result(4000, 25, 0, 0, 1);
    private static final ElectricSettlement.Result DEAD = new ElectricSettlement.Result(0, 25, 0, 0, 0);

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(pos), state);
        return (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static void wire(GameTestHelper helper, BlockPos pos) {
        place(helper, pos, SignalModule.SIGNAL_WIRE.get().defaultBlockState());
    }

    private static void second(ElectricBlockEntity device, boolean powered) {
        device.settled(powered ? LIVE : DEAD, powered ? 1 : 0, 0);
    }

    /** 柜子背对着 back 那一格。 */
    private static BlockState cabinet(GameTestHelper helper, net.minecraft.world.level.block.Block block, BlockPos at, BlockPos back) {
        BlockPos a = helper.absolutePos(at), b = helper.absolutePos(back);
        return block.defaultBlockState().setValue(ControlBlock.FACING, Direction.fromDelta(a.getX() - b.getX(), 0, a.getZ() - b.getZ()));
    }

    private static Direction towards(GameTestHelper helper, BlockPos from, BlockPos to) {
        BlockPos a = helper.absolutePos(from), b = helper.absolutePos(to);
        return Direction.fromDelta(b.getX() - a.getX(), b.getY() - a.getY(), b.getZ() - a.getZ());
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    @GameTest(template = "empty")
    public static void theProbesTellABrokenWireFromABrokenInstrument(GameTestHelper helper) {
        SignalLines lines = SignalLines.get(helper.getLevel());
        BlockPos boilerPos = new BlockPos(1, 1, 1), headPos = boilerPos.above();
        BoilerBlockEntity boiler = place(helper, boilerPos, IronworksModule.IRON_BOILER.get().defaultBlockState());
        boiler.boiler().restore(2000, 0.5 * boiler.boiler().drumJoules(), 0, 0, 0, false, true, false, 0);
        double kpa = Quantity.ATM_KPA * boiler.boiler().gaugeAtm();
        SenderBlockEntity head = place(helper, headPos, ControlModule.TRANSMITTER.get().defaultBlockState().setValue(MountedBlock.FACING, Direction.DOWN));
        head.dial(Quantity.PRESSURE, 1); // 0-1000 kPa
        // Up out of the head, along, and down behind the recorder; a red line beside it that must not join.
        for (int x = 1; x <= 6; x++) wire(helper, new BlockPos(x, 3, 1));
        wire(helper, new BlockPos(6, 2, 1));
        wire(helper, new BlockPos(6, 1, 1));
        for (int x = 2; x <= 5; x++) {
            place(helper, new BlockPos(x, 3, 2), SignalModule.SIGNAL_WIRE.get().defaultBlockState().setValue(SignalWireBlock.COLOUR, DyeColor.RED));
        }
        BlockPos recorderPos = new BlockPos(7, 1, 1);
        RecorderBlockEntity recorder = place(helper, recorderPos, cabinet(helper, ControlModule.CHART_RECORDER.get(), recorderPos, new BlockPos(6, 1, 1)));
        head.second();
        recorder.pickMeasure();
        for (int k = 0; k < 6; k++) {
            head.second();
            second(recorder, true);
        }
        near(helper, kpa, recorder.reading(), 6, "The far instrument takes up the sender's scale and reads the boiler");
        BlockPos middle = helper.absolutePos(new BlockPos(4, 3, 1)), nearHead = helper.absolutePos(new BlockPos(1, 3, 1)), nearDial = helper.absolutePos(new BlockPos(6, 2, 1));
        SignalLines.Probe sound = lines.probe(middle);
        near(helper, 4 + 16 * kpa / 1000, sound.milliamps(), 0.2, "The same current everywhere in the loop");
        helper.assertTrue(sound.volts() > 18 && sound.volts() < 23, "and what the dial's resistor leaves of the supply: " + sound);
        helper.assertTrue(lines.continuity(nearHead, nearDial) > 0 && lines.continuity(nearHead, helper.absolutePos(new BlockPos(3, 3, 2))) < 0, "The red line is another line");

        // A cart crushes the core inside the sheath: nothing to see, and the dial drops below zero, not to zero.
        SignalWireBlock.crush(helper.getLevel(), middle);
        for (int k = 0; k < 3; k++) {
            head.second();
            second(recorder, true);
        }
        helper.assertTrue(Double.isNaN(recorder.reading()) && recorder.milliamps() == 0, "No current, no reading: " + recorder.reading());
        helper.assertTrue(lines.probe(nearDial).volts() == CurrentLoop.SUPPLY_VOLTS && lines.probe(nearHead).volts() == 0, "Full volts this side of the break, none beyond");
        helper.assertTrue(lines.continuity(nearDial, nearHead) < 0, "and the buzzer is silent across it");

        // The book of lines outlives the chunks: what was broken is broken after a reload.
        CompoundTag saved = lines.save(new CompoundTag(), helper.getLevel().registryAccess());
        SignalLines loaded = SignalLines.FACTORY.deserializer().apply(saved, helper.getLevel().registryAccess());
        helper.assertTrue(loaded.fault(middle) == SignalLines.Fault.OPEN && loaded.fault(nearHead) == SignalLines.Fault.SOUND
                && loaded.save(new CompoundTag(), helper.getLevel().registryAccess()).getLongArray("wires").length == saved.getLongArray("wires").length, "Saved with its fault");

        // Dug out and laid again it is whole; melted together by a fire it is the opposite of broken.
        helper.setBlock(new BlockPos(4, 3, 1), Blocks.AIR);
        wire(helper, new BlockPos(4, 3, 1));
        second(recorder, true);
        near(helper, kpa, recorder.reading(), 6, "A new length of wire and it reads again");
        lines.spoil(middle, SignalLines.Fault.SHORT);
        second(recorder, true);
        helper.assertTrue(Double.isNaN(recorder.reading()) && recorder.milliamps() > 2 * CurrentLoop.FAULT_MA && lines.probe(nearHead).milliamps() == 0,
                "A short pins the needle and starves the sender: " + recorder.milliamps());
        helper.setBlock(new BlockPos(4, 3, 1), Blocks.AIR);
        wire(helper, new BlockPos(4, 3, 1));

        // The instrument itself: a drifted zero looks like a good line, an overstrained element does not.
        head.setZero(0.1);
        head.second();
        second(recorder, true);
        near(helper, kpa + 100, recorder.reading(), 6, "A tenth of the scale out, and nothing on the line to show it");
        head.trim(new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "signal-test")));
        head.second();
        second(recorder, true);
        near(helper, kpa, recorder.reading(), 6, "Vented and set to four milliamps");
        boiler.boiler().restore(2000, 0, 0, 0, 0, false, true, false, 0);
        head.dial(Quantity.PRESSURE, 4); // 0-20 kPa: far too small
        boiler.boiler().restore(2000, 0.5 * boiler.boiler().drumJoules(), 0, 0, 0, false, true, false, 0);
        for (int k = 0; k < 25; k++) head.second();
        second(recorder, true);
        helper.assertTrue(head.broken() && Math.abs(recorder.milliamps() - CurrentLoop.BROKEN_ELEMENT_MA) < 0.01 && Double.isNaN(recorder.reading()), "The element is strained past mending and says so");

        // The dial's own supply gone: no volts anywhere, which a broken wire never looks like from this end.
        for (int k = 0; k < 4; k++) second(recorder, false);
        helper.assertTrue(lines.probe(nearDial).volts() == 0, "No supply, no volts");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aControllerSetsAValveAndAThrottlePartWayOpen(GameTestHelper helper) {
        // One tank above, one below, a hand valve between them, and an actuator with its back to the valve.
        BlockPos tankPos = new BlockPos(1, 4, 3), valvePos = new BlockPos(3, 4, 3), vatPos = new BlockPos(5, 3, 3);
        VesselBlockEntity tank = place(helper, tankPos, FluidModule.block(VesselKind.LARGE_BARREL).defaultBlockState());
        place(helper, new BlockPos(2, 4, 3), FluidModule.CERAMIC_PIPE.get().defaultBlockState());
        ValveBlockEntity valve = place(helper, valvePos, FluidModule.VALVE.get().defaultBlockState());
        place(helper, new BlockPos(4, 4, 3), FluidModule.CERAMIC_PIPE.get().defaultBlockState());
        place(helper, new BlockPos(5, 4, 3), FluidModule.CERAMIC_PIPE.get().defaultBlockState());
        VesselBlockEntity vat = place(helper, vatPos, FluidModule.block(VesselKind.LARGE_BARREL).defaultBlockState());
        double capacity = tank.freeMb();
        tank.fill(Solution.water(capacity));
        valve.setOpening(1);
        tank.stepSecond();
        double wide = vat.volumeMb();
        valve.setOpening(0.25);
        tank.stepSecond();
        near(helper, wide / 4, vat.volumeMb() - wide, 0.05 * wide, "A quarter open lets about a quarter through");

        BlockPos motorPos = new BlockPos(3, 4, 4);
        PositionerBlockEntity motor = place(helper, motorPos, cabinet(helper, ControlModule.POSITIONER.get(), motorPos, valvePos));
        // The controller reads the lower tank and sends its opening from its top terminal to the actuator's.
        BlockPos cabinetPos = new BlockPos(5, 3, 4);
        ProcessControllerBlockEntity controller = place(helper, cabinetPos, cabinet(helper, ControlModule.PROCESS_CONTROLLER.get(), cabinetPos, vatPos));
        wire(helper, new BlockPos(5, 4, 4));
        wire(helper, new BlockPos(5, 5, 4));
        wire(helper, new BlockPos(4, 5, 4));
        wire(helper, new BlockPos(3, 5, 4));
        double wanted = 100 * vat.volumeMb() / capacity + 10;
        controller.settings(Quantity.LEVEL, wanted, 40, 0, 10, false);
        double least = 1, most = 0;
        for (int k = 0; k < 400; k++) {
            second(controller, true);
            second(motor, true);
            tank.stepSecond();
            if (k > 40) {
                least = Math.min(least, valve.opening());
                most = Math.max(most, valve.opening());
            }
        }
        helper.assertTrue(most > 0.02 && most < 0.5 && least < most, "Part way, and closing as the level comes up: " + least + " to " + most);
        helper.assertTrue(100 * vat.volumeMb() / capacity > wanted - 5 && 100 * vat.volumeMb() / capacity <= wanted + 0.5, "The level is held: " + 100 * vat.volumeMb() / capacity + " of " + wanted);
        near(helper, capacity, tank.volumeMb() + vat.volumeMb(), 1e-3, "Not a drop made or lost");

        // The line to the actuator is cut: it does what it was told to do then, not what a zero would mean.
        valve.setOpening(0.3);
        SignalWireBlock.crush(helper.getLevel(), helper.absolutePos(new BlockPos(4, 5, 4)));
        motor.setFailing(PositionerBlockEntity.Failing.HOLD);
        for (int k = 0; k < 30; k++) second(motor, true);
        near(helper, 0.3, valve.opening(), 1e-9, "Stays put");
        motor.setFailing(PositionerBlockEntity.Failing.OPEN);
        for (int k = 0; k < 5; k++) second(motor, true);
        helper.assertTrue(valve.opening() > 0.4 && valve.opening() < 0.8, "A screw takes its time: " + valve.opening());
        for (int k = 0; k < 20; k++) second(motor, false);
        helper.assertTrue(valve.opening() < 0.8, "and without power it stops where it is");
        for (int k = 0; k < 20; k++) second(motor, true);
        helper.assertTrue(valve.opening() == 1, "Wide open in the end");

        // The same actuator on a steam engine follows redstone when it has no wire.
        BlockPos enginePos = new BlockPos(1, 1, 6), handPos = new BlockPos(2, 1, 6);
        SteamEngineBlockEntity engine = place(helper, enginePos, IronworksModule.WATT_ENGINE.get().defaultBlockState());
        PositionerBlockEntity hand = place(helper, handPos, cabinet(helper, ControlModule.POSITIONER.get(), handPos, enginePos));
        for (int k = 0; k < 30; k++) second(hand, true);
        helper.assertTrue(engine.opening() == 0, "No signal, steam shut off: " + engine.opening());
        helper.setBlock(handPos.east(), Blocks.REDSTONE_BLOCK);
        for (int k = 0; k < 10; k++) second(hand, true);
        near(helper, 0.5, engine.opening(), 0.01, "Half way up after ten seconds");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1400)
    public static void aReadingCrossesTheTelegraphAndIsTornOffAsPaper(GameTestHelper helper) {
        // A tank 60% full, an impulse sender on it under a telegraph key; the far telegraph stands behind the recorder.
        BlockPos tankPos = new BlockPos(0, 1, 2), senderPos = new BlockPos(0, 1, 1), keyPos = new BlockPos(0, 2, 1), farPos = new BlockPos(6, 2, 1);
        VesselBlockEntity tank = place(helper, tankPos, FluidModule.block(VesselKind.LARGE_BARREL).defaultBlockState());
        tank.fill(Solution.water(0.6 * tank.freeMb()));
        ImpulseBlockEntity sender = place(helper, senderPos, ControlModule.IMPULSE_SENDER.get().defaultBlockState().setValue(MountedBlock.FACING, towards(helper, senderPos, tankPos)));
        sender.dial(Quantity.LEVEL, 0);
        place(helper, keyPos, ElectricModule.TELEGRAPH.get().defaultBlockState());
        for (int x = 1; x <= 5; x++) {
            ConductorBlockEntity wire = place(helper, new BlockPos(x, 2, 1), ElectricModule.OVERHEAD_WIRE.get().defaultBlockState());
            wire.setComposition(Composition.of(Mixture.of(293, TRTRSubstances.COPPER, 1.25)));
        }
        BatteryBlockEntity cells = place(helper, new BlockPos(3, 1, 1), ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        cells.fill();
        cells.setStoredJoules(cells.capacityJoules());
        place(helper, farPos, ElectricModule.TELEGRAPH.get().defaultBlockState());
        BlockPos recorderPos = new BlockPos(7, 2, 1);
        place(helper, recorderPos.below(), ElectricModule.BUSBAR.get().defaultBlockState());
        place(helper, farPos.below(), ElectricModule.BUSBAR.get().defaultBlockState());
        RecorderBlockEntity recorder = place(helper, recorderPos, cabinet(helper, ControlModule.CHART_RECORDER.get(), recorderPos, farPos));
        recorder.settings(Quantity.LEVEL, 0, RecorderBlockEntity.Feed.DURATION, 1);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 1), new BlockPos(7, 2, 1))) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        double level = Measures.truth(helper.getLevel(), helper.absolutePos(tankPos), Quantity.LEVEL, null);
        helper.startSequence().thenWaitUntil(() -> near(helper, level, recorder.reading(), 1.5, "Dot by dot the far pen finds the level")).thenExecuteAfter(40, () -> {
            FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "signal-test"));
            player.setGameMode(GameType.SURVIVAL);
            ItemStack blank = new ItemStack(Items.PAPER, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, blank);
            recorder.use(player, InteractionHand.MAIN_HAND, blank);
            helper.assertTrue(blank.getCount() == 1, "A blank sheet goes in");
            Chart chart = null;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (stack.is(ControlModule.CHART_STRIP.get())) chart = stack.get(Chart.CHART.get());
            }
            helper.assertTrue(chart != null && chart.quantity() == Quantity.LEVEL && chart.stamp().known(), "and the drawn one comes out, with its scale, time and place");
            byte[] points = Chart.points(chart.pen());
            helper.assertTrue(Math.abs(points[points.length - 1] - level) < 2 && points[0] == -1, "The curve at the end, blank before the line was up");
            // Nobody taps the key any more: half a minute on, the reading is gone, not stuck.
            helper.setBlock(senderPos, Blocks.AIR);
        }).thenWaitUntil(() -> helper.assertTrue(Double.isNaN(recorder.reading()), "Silence is not a reading")).thenExecute(() -> {
            byte[] after = recorder.trend();
            helper.assertTrue(after[after.length - 1] == -1, "and the pen is up");
        }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 900)
    public static void whatWentThroughTheValveIsCountedAtTheOtherEnd(GameTestHelper helper) {
        BlockPos tankPos = new BlockPos(1, 4, 3), valvePos = new BlockPos(3, 4, 3);
        VesselBlockEntity tank = place(helper, tankPos, FluidModule.block(VesselKind.LARGE_BARREL).defaultBlockState());
        place(helper, new BlockPos(2, 4, 3), FluidModule.CERAMIC_PIPE.get().defaultBlockState());
        ValveBlockEntity valve = place(helper, valvePos, FluidModule.VALVE.get().defaultBlockState());
        place(helper, new BlockPos(4, 4, 3), FluidModule.CERAMIC_PIPE.get().defaultBlockState());
        VesselBlockEntity vat = place(helper, new BlockPos(4, 3, 3), FluidModule.block(VesselKind.LARGE_BARREL).defaultBlockState());
        tank.fill(Solution.of(tank.freeMb(), FluidSubstances.SULFURIC_ACID, 0.1));
        BlockPos meterPos = new BlockPos(3, 5, 3), recorderPos = new BlockPos(5, 5, 3);
        ImpulseBlockEntity meter = place(helper, meterPos, ControlModule.IMPULSE_SENDER.get().defaultBlockState().setValue(MountedBlock.FACING, Direction.DOWN));
        meter.dial(Quantity.FLOW, 0); // 0.1 L a pulse
        meter.setCounting(true);
        helper.assertTrue(meter.counting(), "Flow adds up");
        // The wire leaves the sender's back (up) and comes round behind the recorder.
        for (BlockPos pos : new BlockPos[] {new BlockPos(3, 6, 3), new BlockPos(4, 6, 3), new BlockPos(4, 5, 3)}) wire(helper, pos);
        RecorderBlockEntity recorder = place(helper, recorderPos, cabinet(helper, ControlModule.CHART_RECORDER.get(), recorderPos, new BlockPos(4, 5, 3)));
        recorder.settings(Quantity.FLOW, 0, RecorderBlockEntity.Feed.COUNT, 1);
        Runnable powered = () -> {
            if (helper.getTick() % 20 == 0) second(recorder, true);
        };
        // Everything on and ticking first; then half a minute of flow; then the last of it has time to be counted.
        helper.startSequence().thenExecuteFor(60, powered).thenExecute(() -> valve.setOpening(0.5)).thenExecuteFor(600, powered).thenExecute(() -> {
            near(helper, valve.measure(Quantity.FLOW, Direction.UP), recorder.reading(), 0.01, "The rate at the other end is the rate at the valve");
            valve.setOpening(0);
        }).thenExecuteFor(80, powered).thenExecute(() -> {
            double litres = vat.volumeMb() / 1000;
            helper.assertTrue(litres > 1, "Something ran: " + litres);
            near(helper, litres, recorder.total(), 0.11, "Counted a pulse for every tenth of a litre");
        }).thenSucceed();
    }
}

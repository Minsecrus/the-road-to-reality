package com.trtr;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.control.AuxiliaryRelayBlock;
import com.trtr.control.ControlModule;
import com.trtr.control.EventRecorderBlockEntity;
import com.trtr.control.MountedBlock;
import com.trtr.control.SenderBlockEntity;
import com.trtr.control.WallBlock;
import com.trtr.control.WallButtonBlockEntity;
import com.trtr.control.WallLampBlockEntity;
import com.trtr.control.WallMeterBlockEntity;
import com.trtr.control.WallSetterBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.DeviceInsulation;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.Faults;
import com.trtr.electric.Insulated;
import com.trtr.electric.LiveFrames;
import com.trtr.electric.MotorBlockEntity;
import com.trtr.grid.GridModule;
import com.trtr.grid.OilBreakerBlockEntity;
import com.trtr.life.LifeModule;
import com.trtr.measure.Quantity;
import com.trtr.process.Insulation;
import com.trtr.signal.SignalModule;
import com.trtr.signal.SignalWireBlock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 分级保护、绝缘和接地、控制屏：坏一台电机，只停它那一路；屏上看得出谁先动的；人不触电。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ControlRoomGameTests {
    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(pos), state);
        return (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static void bar(GameTestHelper helper, BlockPos pos) {
        ConductorBlockEntity wire = place(helper, pos, ElectricModule.BUSBAR.get().defaultBlockState());
        wire.setComposition(Composition.of(Mixture.of(293, TRTRSubstances.COPPER, 25)));
    }

    private static void join(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(7, 7, 7))) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
    }

    private static BatteryBlockEntity battery(GameTestHelper helper, BlockPos pos) {
        BatteryBlockEntity cells = place(helper, pos, ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        cells.fill();
        cells.setStoredJoules(cells.capacityJoules());
        return cells;
    }

    private static void settle(GameTestHelper helper, BlockPos pos) {
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
    }

    private static DeviceInsulation skin(MotorBlockEntity motor) {
        return ((Insulated) motor.electricNode()).skin();
    }

    private static FakePlayer hand(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "room-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(4, 2, 7)));
        return player;
    }

    private static Direction side(GameTestHelper helper, Direction side) {
        return helper.getTestRotation().rotate(side);
    }

    private static BlockState wall(GameTestHelper helper, net.minecraft.world.level.block.Block block) {
        return block.defaultBlockState().setValue(WallBlock.FACING, side(helper, Direction.SOUTH));
    }

    private static void line(GameTestHelper helper, DyeColor colour, BlockPos... cells) {
        for (BlockPos pos : cells) place(helper, pos, SignalModule.SIGNAL_WIRE.get().defaultBlockState().setValue(SignalWireBlock.COLOUR, colour));
    }

    /**
     * Battery - main breaker - bar, three feeders with a fuse each; on the second a motor whose winding gives way.
     * A lamp on each of two fuses, a voltmeter and an event recorder on the wall behind.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void onlyTheSickBranchGoesDarkAndTheWallKnowsWhoWentFirst(GameTestHelper helper) {
        BlockPos mainAt = new BlockPos(1, 1, 5);
        battery(helper, new BlockPos(0, 1, 5));
        battery(helper, new BlockPos(0, 2, 5));
        OilBreakerBlockEntity main = place(helper, mainAt, GridModule.OIL_BREAKER.get().defaultBlockState());
        FakePlayer player = hand(helper);
        ItemStack oil = new ItemStack(LifeModule.PLANT_OIL.get(), OilBreakerBlockEntity.OIL);
        player.setItemInHand(InteractionHand.MAIN_HAND, oil);
        main.use(player, InteractionHand.MAIN_HAND, oil);
        for (int x = 2; x <= 6; x++) bar(helper, new BlockPos(x, 1, 5));
        ConductorBlockEntity[] fuses = new ConductorBlockEntity[3];
        MotorBlockEntity[] motors = new MotorBlockEntity[3];
        for (int k = 0; k < 3; k++) {
            fuses[k] = place(helper, new BlockPos(2 + 2 * k, 1, 6), ElectricModule.FUSE_BOX.get().defaultBlockState());
            motors[k] = place(helper, new BlockPos(2 + 2 * k, 1, 7), ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState());
        }
        join(helper);
        main.set(200);
        helper.assertTrue(main.command() == null, "The main goes in");
        settle(helper, mainAt);
        for (MotorBlockEntity motor : motors) helper.assertTrue(motor.measuredVolts() > 100, "Every branch is live");

        // The wall stands on the bar, its back to the north where the wires come up, and lives off a battery of its own.
        BlockPos lampOneAt = new BlockPos(2, 4, 3), lampTwoAt = new BlockPos(3, 4, 3), meterAt = new BlockPos(4, 4, 3), eventsAt = new BlockPos(5, 4, 3), cellAt = new BlockPos(6, 4, 3);
        WallLampBlockEntity lampOne = place(helper, lampOneAt, wall(helper, ControlModule.WALL_LAMP.get()));
        WallLampBlockEntity lampTwo = place(helper, lampTwoAt, wall(helper, ControlModule.WALL_LAMP.get()));
        WallMeterBlockEntity meter = place(helper, meterAt, wall(helper, ControlModule.WALL_METER.get()));
        EventRecorderBlockEntity events = place(helper, eventsAt, wall(helper, ControlModule.EVENT_RECORDER.get()));
        battery(helper, cellAt);
        // From the top of each fuse up and over the wall, down behind its lamp.
        line(helper, DyeColor.RED, new BlockPos(2, 2, 6), new BlockPos(2, 3, 6), new BlockPos(2, 4, 6), new BlockPos(2, 5, 6), new BlockPos(2, 5, 5), new BlockPos(2, 5, 4), new BlockPos(2, 6, 4),
                new BlockPos(2, 6, 3), new BlockPos(2, 6, 2), new BlockPos(2, 5, 2), new BlockPos(2, 4, 2));
        line(helper, DyeColor.BLUE, new BlockPos(4, 2, 6), new BlockPos(4, 3, 6), new BlockPos(3, 3, 6), new BlockPos(3, 4, 6), new BlockPos(3, 5, 6), new BlockPos(3, 5, 5), new BlockPos(3, 5, 4), new BlockPos(3, 6, 4),
                new BlockPos(3, 6, 3), new BlockPos(3, 6, 2), new BlockPos(3, 5, 2), new BlockPos(3, 4, 2));
        // The meter's wire comes from a transmitter on the last motor: volts at its terminals.
        BlockPos headAt = new BlockPos(6, 2, 7);
        SenderBlockEntity head = place(helper, headAt, ControlModule.TRANSMITTER.get().defaultBlockState().setValue(MountedBlock.FACING, Direction.DOWN));
        head.dial(Quantity.VOLTAGE, 0);
        line(helper, DyeColor.WHITE, new BlockPos(6, 3, 7), new BlockPos(6, 4, 7), new BlockPos(6, 5, 7), new BlockPos(6, 6, 7), new BlockPos(5, 6, 7), new BlockPos(4, 6, 7), new BlockPos(4, 6, 6), new BlockPos(4, 6, 5),
                new BlockPos(4, 6, 4), new BlockPos(4, 6, 3), new BlockPos(4, 6, 2), new BlockPos(4, 5, 2), new BlockPos(4, 4, 2));
        join(helper);
        settle(helper, mainAt);
        settle(helper, cellAt);
        head.second();
        meter.pickMeasure();
        meter.limits(0.5, 1);

        helper.startSequence().thenExecuteAfter(60, () -> {
            helper.assertTrue(Math.abs(meter.reading() - 110) < 3, "The far motor's volts on the wall: " + meter.reading());
            helper.assertTrue(!lampOne.closed() && !lampTwo.closed() && !events.log().triggered(), "All quiet");
            helper.assertTrue(!lampTwo.plate().getString().isEmpty(), "The lamp has found out what it is wired to");
            // Years of heat and a wet night: the second motor's winding lets go.
            skin(motors[1]).rules().restore(1, 1, 0, Insulation.Damage.NONE);
        }).thenWaitUntil(() -> helper.assertTrue(fuses[1].isOpen(), "Its own fuse clears it")).thenExecuteAfter(2, () -> {
            helper.assertTrue(!main.isOpen() && !fuses[0].isOpen() && !fuses[2].isOpen(), "and nobody else's");
            helper.assertTrue(fuses[1].flag() != null && fuses[1].flag().cause() == Faults.Cause.SHORT, "with a flag down to say why");
            helper.assertTrue(skin(motors[1]).rules().damage() == Insulation.Damage.PUNCTURED, "Cut off in time: a hole, not a cinder");
            helper.assertTrue(lampTwo.first() && !lampOne.closed(), "Its lamp flashes");
            helper.assertTrue(events.log().first() != null && events.log().first().equals(helper.absolutePos(lampTwoAt)), "and heads the record");
            settle(helper, mainAt);
            settle(helper, new BlockPos(4, 1, 7));
            helper.assertTrue(motors[0].measuredVolts() > 100 && motors[2].measuredVolts() > 100 && motors[1].measuredVolts() == 0, "The others run on");
            // Then the first branch goes too, by hand as it were, and the volts of the third with its fuse.
            fuses[0].trip(Faults.Cause.OVERLOAD);
        }).thenExecuteAfter(4, () -> fuses[2].trip(Faults.Cause.OVERLOAD)).thenWaitUntil(() -> helper.assertTrue(meter.reading() < 10, "The needle falls: " + meter.reading())).thenExecuteAfter(25, () -> {
            helper.assertTrue(lampTwo.first() && !lampOne.first() && !meter.first(), "Only the first one flashes, however many are lit");
            List<BlockPos> order = events.log().lanes().stream().filter(lane -> lane.getValue().order() > 0).map(Map.Entry::getKey).toList();
            helper.assertTrue(order.equals(List.of(helper.absolutePos(lampTwoAt), helper.absolutePos(lampOneAt), helper.absolutePos(meterAt))), "Lamp, lamp, needle: " + order);
            // The record survives the night.
            CompoundTag saved = events.saveWithoutMetadata(helper.getLevel().registryAccess());
            EventRecorderBlockEntity again = new EventRecorderBlockEntity(events.getBlockPos(), events.getBlockState());
            again.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(again.log().lanes().stream().map(Map.Entry::getKey).toList().equals(events.log().lanes().stream().map(Map.Entry::getKey).toList())
                    && again.log().firstAt() == events.log().firstAt() && again.first().equals(events.first()), "and the same order after a reload");
            press(lampTwo, player);
            helper.assertTrue(!lampTwo.first() && !events.log().triggered() && lampTwo.getBlockState().getValue(WallBlock.TINT) == WallBlock.Tint.RED, "Seen: nothing flashes");
        }).thenSucceed();
    }

    private static void press(BlockEntity panel, FakePlayer player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockState state = panel.getBlockState();
        Direction face = state.getValue(WallBlock.FACING);
        net.minecraft.world.phys.Vec3 at = net.minecraft.world.phys.Vec3.atCenterOf(panel.getBlockPos()).relative(face, 0.5);
        state.useWithoutItem(panel.getLevel(), player, new net.minecraft.world.phys.BlockHitResult(at, face, panel.getBlockPos(), false));
    }

    /** A wet motor on a line with no earth bites; earthed it does not, and the leakage relay throws it off. The megger says which it is. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void earthMakesALeakHarmlessAndFindable(GameTestHelper helper) {
        BlockPos breakerAt = new BlockPos(1, 2, 3), relayAt = new BlockPos(2, 2, 3), motorAt = new BlockPos(4, 2, 3), rodAt = new BlockPos(3, 2, 2);
        battery(helper, new BlockPos(0, 2, 3));
        OilBreakerBlockEntity breaker = place(helper, breakerAt, GridModule.OIL_BREAKER.get().defaultBlockState());
        FakePlayer player = hand(helper);
        ItemStack oil = new ItemStack(LifeModule.PLANT_OIL.get(), OilBreakerBlockEntity.OIL);
        player.setItemInHand(InteractionHand.MAIN_HAND, oil);
        breaker.use(player, InteractionHand.MAIN_HAND, oil);
        ConductorBlockEntity relay = place(helper, relayAt, ElectricModule.LEAKAGE_RELAY.get().defaultBlockState());
        bar(helper, new BlockPos(3, 2, 3));
        MotorBlockEntity motor = place(helper, motorAt, ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState());
        join(helper);
        helper.assertTrue(breaker.command() == null, "In it goes");
        // Soaked and no longer young: a thousand ohms to its frame.
        skin(motor).rules().restore(1, 0.34, 0, Insulation.Damage.NONE);
        settle(helper, motorAt);
        helper.assertTrue(relay.leakage() == 0 && !breaker.isOpen(), "Nowhere for a current to go, nothing to see");
        float before = player.getHealth();
        player.invulnerableTime = 0;
        LiveFrames.touch(player, helper.getLevel(), helper.absolutePos(motorAt));
        helper.assertTrue(skin(motor).touch() > 0.03, "but a hand on the frame closes the circuit: " + skin(motor).touch());

        // A rod driven into clay. Now the leak has a way home that is not a man.
        helper.setBlock(rodAt.below(), Blocks.CLAY);
        helper.setBlock(rodAt.below(2), Blocks.CLAY);
        place(helper, rodAt, ElectricModule.EARTH_ELECTRODE.get().defaultBlockState());
        join(helper);
        skin(motor).rules().restore(1, 0.34, 0, Insulation.Damage.NONE);
        settle(helper, motorAt);
        helper.assertTrue(relay.leakage() > 0.05 && relay.signal() == 15, "The relay sees it: " + relay.leakage());
        helper.assertTrue(skin(motor).touch() < 0.005, "and the frame is next to harmless: " + skin(motor).touch());
        helper.assertTrue(breaker.isOpen() && breaker.flag().cause() == Faults.Cause.REMOTE && relay.flag().cause() == Faults.Cause.LEAKAGE, "The relay beside it throws the breaker");

        // Dead now, so the megger can be put on it; taken off the line and looked at alone it is the motor and not the wire.
        settle(helper, motorAt);
        double wet = skin(motor).ohms();
        skin(motor).rules().pass(3 * 3600, 1, new Insulation.Air(false, 0.5, false));
        helper.assertTrue(wet < 5e3 && skin(motor).rules().damp() < 0.05 && skin(motor).ohms() > 1e6, "Dried out it is fit to run: " + wet + " to " + skin(motor).ohms());
        helper.assertTrue(breaker.command() == null, "Closed again");
        settle(helper, motorAt);
        helper.assertTrue(!breaker.isOpen() && relay.leakage() < 0.001, "and it stays in");

        // What happened to the winding goes with it, out of the world and back.
        List<ItemStack> drops = List.of(new ItemStack(ElectricModule.ELECTRIC_MOTOR.asItem()));
        skin(motor).rules().restore(0, 0.6, 0, Insulation.Damage.BURNT);
        drops.getFirst().applyComponents(motor.collectComponents());
        DeviceInsulation.State state = drops.getFirst().get(ElectricModule.INSULATION_STATE.get());
        helper.assertTrue(state != null && state.kind() == Insulation.Damage.BURNT, "A burnt motor is a burnt motor in the pack too: " + state);
        CompoundTag saved = motor.saveWithoutMetadata(helper.getLevel().registryAccess());
        skin(motor).rules().rewind();
        motor.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(!skin(motor).sound(), "and after a reload");
        helper.succeed();
    }

    /** A button on the wall works a contactor down the line; a lever on the wall draws a rod, and a cut wire drops it. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void theWallWorksWhatItIsWiredTo(GameTestHelper helper) {
        BlockPos buttonAt = new BlockPos(1, 3, 3), setterAt = new BlockPos(2, 3, 3), coilAt = new BlockPos(1, 1, 1), driveAt = new BlockPos(4, 4, 1), relayAt = new BlockPos(1, 5, 2);
        battery(helper, new BlockPos(3, 3, 3));
        WallButtonBlockEntity button = place(helper, buttonAt, wall(helper, ControlModule.WALL_BUTTON.get()));
        WallSetterBlockEntity setter = place(helper, setterAt, wall(helper, ControlModule.WALL_SETTER.get()));
        ConductorBlockEntity contactor = place(helper, coilAt, ElectricModule.CONTACTOR.get().defaultBlockState());
        line(helper, DyeColor.GREEN, new BlockPos(1, 3, 2), new BlockPos(1, 2, 2), new BlockPos(1, 1, 2), new BlockPos(1, 4, 2));
        BlockState relay = ControlModule.AUXILIARY_RELAY.get().defaultBlockState();
        // A relay over the same line, for what only answers to redstone: its back must meet the wire.
        line(helper, DyeColor.GREEN, new BlockPos(0, 4, 2), new BlockPos(0, 5, 2));
        place(helper, relayAt, relay.setValue(AuxiliaryRelayBlock.FACING, side(helper, Direction.EAST)));
        helper.setBlock(relayAt.east(), Blocks.REDSTONE_LAMP);
        for (int y = 2; y <= 3; y++) helper.setBlock(new BlockPos(4, y, 1), com.trtr.reactor.ReactorModule.ROD_CHANNEL.get());
        com.trtr.reactor.RodDriveBlockEntity drive = place(helper, driveAt, com.trtr.reactor.ReactorModule.ROD_DRIVE.get().defaultBlockState());
        battery(helper, new BlockPos(5, 4, 1));
        line(helper, DyeColor.YELLOW, new BlockPos(2, 3, 2), new BlockPos(3, 3, 2), new BlockPos(4, 3, 2), new BlockPos(4, 4, 2), new BlockPos(4, 5, 2), new BlockPos(4, 5, 1));
        join(helper);
        button.locking(true);
        setter.set(0.5);
        FakePlayer player = hand(helper);
        helper.startSequence().thenExecuteAfter(45, () -> {
            helper.assertTrue(contactor.isOpen(), "Nobody has pressed anything");
            press(button, player);
            helper.assertTrue(!contactor.isOpen(), "Pressed: the contactor is in, at once");
            helper.assertBlockProperty(relayAt, AuxiliaryRelayBlock.POWERED, true);
        }).thenExecuteAfter(45, () -> {
            helper.assertBlockProperty(relayAt.east(), net.minecraft.world.level.block.RedstoneLampBlock.LIT, true);
            helper.assertTrue(!contactor.isOpen(), "It locks");
            press(button, player);
            helper.assertTrue(contactor.isOpen(), "Pressed again: out");
            helper.assertTrue(drive.permitted() && drive.withdrawn() > 0 && drive.withdrawn() < 0.2, "The rod creeps up: " + drive.withdrawn());
            SignalWireBlock.crush(helper.getLevel(), helper.absolutePos(new BlockPos(4, 4, 2)));
        }).thenWaitUntil(() -> helper.assertTrue(drive.withdrawn() == 0 && !drive.permitted(), "The wire is cut and the rod is down: " + drive.withdrawn())).thenSucceed();
    }
}

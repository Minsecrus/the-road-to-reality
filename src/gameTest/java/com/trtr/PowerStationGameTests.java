package com.trtr;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.control.ControlModule;
import com.trtr.control.LoadSwitchBlock;
import com.trtr.control.LoadSwitchBlockEntity;
import com.trtr.electric.AlternatorBlockEntity;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.Faults;
import com.trtr.electric.MotorBlockEntity;
import com.trtr.electric.TurbineBlockEntity;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.PumpBlock;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.power.FlywheelBlockEntity;
import com.trtr.power.GearboxBlock;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.power.TransmissionBlockEntity;
import com.trtr.process.ElectricHeat;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.LoadShedding.Grade;
import com.trtr.process.WaterScale;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 一座电厂：不够的时候谁先让，全停了怎么再起来，存着的电顶多久。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PowerStationGameTests {
    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(pos), state);
        return (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static Direction turned(GameTestHelper helper, Direction side) {
        return helper.getTestRotation().rotate(side);
    }

    private static Direction.Axis turned(GameTestHelper helper, Direction.Axis axis) {
        return turned(helper, Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE)).getAxis();
    }

    private static void bar(GameTestHelper helper, int x, int y, int z) {
        ConductorBlockEntity wire = place(helper, new BlockPos(x, y, z), ElectricModule.BUSBAR.get().defaultBlockState());
        wire.setComposition(Composition.of(Mixture.of(293, TRTRSubstances.COPPER, 25)));
    }

    private static void join(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(14, 6, 8))) {
            var entity = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
            if (entity instanceof MechanicalBlockEntity machine) machine.rejoinNetwork();
            if (entity instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
    }

    private static LoadSwitchBlockEntity branch(GameTestHelper helper, int x, int y, int z, Direction face, Grade grade) {
        LoadSwitchBlockEntity made = place(helper, new BlockPos(x, y, z), ControlModule.LOAD_SWITCH.get().defaultBlockState().setValue(LoadSwitchBlock.FACING, turned(helper, face)));
        made.grade(grade);
        return made;
    }

    private static void stoke(BoilerBlockEntity boiler, int coal) {
        for (int k = 0; k < coal; k++) boiler.boiler().addFuel(FurnaceFuel.COAL);
    }

    /**
     * Tank, pump and boiler one above another; the boiler's engine turns an alternator whose current drives the pump. Town side: a lamp, a furnace, a row of furnaces.
     * The row asks for more than the engine has and lets go first. Then the boiler is dead and dry and everything is dark:
     * a battery and a second motor fill it, a fire is lit under it, and the branches come back one after another.
     */
    @GameTest(template = "plant", timeoutTicks = 12000)
    public static void aDeadStationIsBroughtBackFromABattery(GameTestHelper helper) {
        VesselBlockEntity tank = place(helper, new BlockPos(1, 1, 3), FluidModule.block(VesselKind.LARGE_BARREL).defaultBlockState());
        place(helper, new BlockPos(1, 2, 3), FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.UP));
        BoilerBlockEntity boiler = place(helper, new BlockPos(1, 3, 3), IronworksModule.IRON_BOILER.get().defaultBlockState());
        boiler.boiler().setSafetyValve(true);
        boiler.addWater(Solution.water(4000));
        stoke(boiler, 200);
        SteamEngineBlockEntity engine = place(helper, new BlockPos(2, 3, 3), IronworksModule.HIGH_PRESSURE_ENGINE.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        engine.fitGovernor();
        place(helper, new BlockPos(3, 3, 3), PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, turned(helper, Direction.Axis.X)));
        AlternatorBlockEntity alternator = place(helper, new BlockPos(4, 3, 3), ElectricModule.ALTERNATOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        // The pump's own shaft lies a block away from the engine: a gearbox takes hold of whatever touches it.
        TransmissionBlockEntity gears = place(helper, new BlockPos(1, 2, 4), PowerModule.GEARBOX.get().defaultBlockState().setValue(GearboxBlock.AXIS, turned(helper, Direction.Axis.Z)));
        gears.setRatio(5);
        place(helper, new BlockPos(2, 2, 4), ElectricModule.INDUCTION_MOTOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.WEST)));
        place(helper, new BlockPos(0, 2, 4), ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        ConductorBlockEntity knife = place(helper, new BlockPos(0, 2, 5), ElectricModule.KNIFE_SWITCH.get().defaultBlockState());
        knife.toggle();
        BatteryBlockEntity battery = place(helper, new BlockPos(0, 2, 6), ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        battery.fill();
        battery.setStoredJoules(battery.capacityJoules());

        bar(helper, 4, 2, 3);
        bar(helper, 4, 2, 4);
        LoadSwitchBlockEntity pump = branch(helper, 3, 2, 4, Direction.SOUTH, Grade.FIRST);
        for (int x = 5; x <= 10; x++) bar(helper, x, 2, 3);
        LoadSwitchBlockEntity infirmary = branch(helper, 6, 2, 4, Direction.EAST, Grade.FIRST), homes = branch(helper, 8, 2, 4, Direction.EAST, Grade.SECOND), works = branch(helper, 10, 2, 4, Direction.EAST, Grade.THIRD);
        ApplianceBlockEntity lamp = place(helper, new BlockPos(6, 2, 5), ElectricModule.INCANDESCENT_LAMP.get().defaultBlockState());
        ConductorBlockEntity meter = place(helper, new BlockPos(8, 2, 5), ElectricModule.ENERGY_METER.get().defaultBlockState());
        ElectricFurnaceBlockEntity[] furnaces = new ElectricFurnaceBlockEntity[6];
        for (int k = 0; k < furnaces.length; k++) {
            if (k > 0) bar(helper, 9 + k, 2, 5);
            furnaces[k] = place(helper, k == 0 ? new BlockPos(8, 2, 6) : new BlockPos(9 + k, 2, 6), ElectricModule.RESISTANCE_FURNACE.get().defaultBlockState());
            furnaces[k].setSetpoint(ElectricHeat.RESISTANCE_MAX_K);
        }
        furnaces[0].setOn(true);
        furnaces[1].setOn(true);
        join(helper);
        boiler.boiler().ignite();

        LoadSwitchBlockEntity[] switches = {pump, infirmary, homes, works};
        long[] back = new long[switches.length];
        boolean[] was = new boolean[switches.length];
        helper.onEachTick(() -> {
            tank.fill(Solution.water(tank.freeMb())); // a stream runs into it
            for (int k = 0; k < switches.length; k++) {
                if (switches[k].closed() && !was[k]) back[k] = helper.getTick();
                was[k] = switches[k].closed();
            }
        });
        double[] water = new double[1];
        helper.startSequence().thenExecuteAfter(3600, () -> {
            helper.assertTrue(pump.closed() && infirmary.closed() && homes.closed() && works.closed(), "There is enough for everybody: " + alternator.measuredHertz());
            helper.assertTrue(pump.behind().weight() == com.trtr.town.Stakes.Weight.WORK && homes.behind().why().toString().contains("furnace"),
                    "The switch says what hangs on it: " + pump.behind() + " / " + homes.behind());
            helper.assertTrue(boiler.boiler().waterMb() > 4000, "Her own current keeps water in the boiler: " + boiler.boiler().waterMb());
            for (ElectricFurnaceBlockEntity furnace : furnaces) furnace.setOn(true);
        }).thenExecuteAfter(400, () -> {
            helper.assertTrue(pump.closed() && infirmary.closed() && homes.closed() && lamp.light() > 12, "The works let go before anybody else was touched");
            helper.assertTrue(!works.closed() && works.flag().cause() == Faults.Cause.SHED && alternator.measuredHertz() > 50, "and that was enough: " + alternator.measuredHertz());
            var registries = helper.getLevel().registryAccess();
            var saved = (LoadSwitchBlockEntity) BlockEntity.loadStatic(works.getBlockPos(), works.getBlockState(), works.saveWithFullMetadata(registries), registries);
            helper.assertTrue(saved.grade() == Grade.THIRD && !saved.closed() && saved.flag().equals(works.flag()), "All of it is in the save");
            boiler.boiler().restore(0, 0, 0, 0, 0, false, true, false, 0); // burnt dry and raked out in time
        }).thenExecuteAfter(800, () -> {
            helper.assertTrue(!pump.closed() && !infirmary.closed() && !homes.closed() && !works.closed() && lamp.light() == 0, "Everything is dark and everything is off");
            water[0] = boiler.boiler().waterMb();
            knife.toggle();
        }).thenExecuteAfter(1000, () -> {
            double used = battery.capacityJoules() - battery.storedJoules(), lifted = boiler.boiler().waterMb() - water[0];
            helper.assertTrue(lifted > 3000 && used > 1000 && used < 0.1 * battery.capacityJoules(), "The battery alone fills the boiler: " + lifted + " mB for " + used + " J");
            knife.toggle();
            stoke(boiler, 200);
            boiler.boiler().ignite();
            java.util.Arrays.fill(back, 0);
            for (int k = 2; k < furnaces.length; k++) furnaces[k].setOn(false);
        }).thenExecuteAfter(3600, () -> {
            helper.assertTrue(back[0] > 0 && back[0] < back[2] - 400 && back[1] < back[2] - 400 && back[2] < back[3] - 1000, "First the pump and the infirmary, then the homes, the works last: " + java.util.Arrays.toString(back));
            helper.assertTrue(works.closed() && lamp.light() > 12 && alternator.measuredHertz() > 50, "And the station carries them all: " + alternator.measuredHertz());
            helper.assertTrue(meter.measuredJoules() > 6000 * 100 && meter.measuredJoules() < 6000 * helper.getTick() / 20.0, "The homes have their meter to read: " + meter.measuredJoules());
        }).thenSucceed();
    }

    /**
     * A motor, a flywheel geared up and a dynamo on one shaft: the lamps behind it do not see the mains go, for a few minutes.
     * Before that the dynamo has lost its magnetism in a short nobody cleared, and wants a dry cell.
     */
    @GameTest(template = "empty", timeoutTicks = 9000)
    public static void aFlywheelBridgesTheGapAndAShortWipesTheField(GameTestHelper helper) {
        BatteryBlockEntity mains = place(helper, new BlockPos(1, 2, 2), ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        mains.fill();
        ConductorBlockEntity knife = place(helper, new BlockPos(2, 2, 2), ElectricModule.KNIFE_SWITCH.get().defaultBlockState());
        place(helper, new BlockPos(3, 2, 2), ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        TransmissionBlockEntity gears = place(helper, new BlockPos(4, 2, 2), PowerModule.GEARBOX.get().defaultBlockState().setValue(GearboxBlock.AXIS, turned(helper, Direction.Axis.X)));
        gears.setRatio(3);
        FlywheelBlockEntity wheel = place(helper, new BlockPos(4, 3, 2), PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.Y));
        DynamoBlockEntity dynamo = place(helper, new BlockPos(5, 2, 2), ElectricModule.DYNAMO.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        bar(helper, 6, 2, 2);
        ApplianceBlockEntity lamp = place(helper, new BlockPos(7, 2, 2), ElectricModule.INCANDESCENT_LAMP.get().defaultBlockState());
        join(helper);
        helper.onEachTick(() -> mains.setStoredJoules(mains.capacityJoules())); // the mains: as much as anybody asks for, until the switch is thrown
        double[] held = new double[2];
        helper.startSequence().thenExecuteAfter(800, () -> helper.assertTrue(!Faults.shortCircuit(helper.getLevel(), helper.absolutePos(new BlockPos(6, 2, 2))) && !dynamo.magnetised(), "Nothing stood between the short and the dynamo"))
        .thenExecuteAfter(600, () -> {
            helper.assertTrue(wheel.joules() > 120_000 && lamp.light() == 0, "Up to speed and dead all the same: " + wheel.joules() + " " + dynamo.status().getString());
            var hand = new net.neoforged.neoforge.common.util.FakePlayer(helper.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "station-hand"));
            var cell = new net.minecraft.world.item.ItemStack(ElectricModule.DRY_CELL.get());
            hand.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, cell);
            helper.assertTrue(dynamo.wants(cell), "A dry cell is of use here");
            dynamo.use(hand, net.minecraft.world.InteractionHand.MAIN_HAND, cell);

            // Any other winding: burnt it is burnt in the hand too, and two lengths of wire put it right where it stands.
            BlockPos at = new BlockPos(1, 2, 6);
            com.trtr.control.PositionerBlockEntity actuator = place(helper, at, ControlModule.POSITIONER.get().defaultBlockState());
            actuator.skin().rules().breakDown(false); // nobody cut it off: charred right through
            var level = helper.getLevel();
            var won = net.minecraft.world.level.block.Block.getDrops(actuator.getBlockState(), level, actuator.getBlockPos(), actuator).getFirst();
            helper.assertTrue(won.has(ElectricModule.INSULATION_STATE.get()) && !actuator.working(), "Taken up it is no better: " + won);
            actuator.skin().rules().rewind();
            actuator.applyComponentsFromItemStack(won);
            helper.assertTrue(!actuator.working(), "nor put down again");
            var wire = new net.minecraft.world.item.ItemStack(ElectricModule.OVERHEAD_WIRE.get(), 3);
            hand.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, wire);
            actuator.getBlockState().useItemOn(wire, level, hand, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(actuator.getBlockPos().getCenter(), Direction.UP, actuator.getBlockPos(), false));
            helper.assertTrue(actuator.working() && wire.getCount() == 1, "Rewound: " + wire);
            helper.assertTrue(dynamo.magnetised(), "Touched with the cell it has a field again");
        }).thenExecuteAfter(100, () -> {
            helper.assertTrue(lamp.light() > 12, "and the lamp burns: " + lamp.light());
            held[0] = wheel.joules();
            knife.toggle();
        }).thenExecuteAfter(1200, () -> {
            held[1] = wheel.joules();
            helper.assertTrue(lamp.light() > 12 && held[1] < held[0] - 60 * 60, "A minute without mains, and the lamp burns on what the wheel gives up: " + held[0] + ", " + held[1]);
        }).thenExecuteAfter(6000, () -> helper.assertTrue(lamp.light() == 0 && wheel.joules() < held[1], "But not for ever: friction eats more of it than the lamp does")).thenSucceed();
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) helper.getLevel().setBlock(helper.absolutePos(pos), state, 2);
    }

    /**
     * Forty kilowatts of current pumped up a pond and let down again: four motors bolted end to end for the one way, a dynamo for the other, both with silicon
     * steel in them. What is lost in the windings is lost twice, and the water takes its own share between.
     */
    @GameTest(template = "plant", batch = "round_trip", timeoutTicks = 3000)
    public static void electricityPumpedUpComesBackForThreeFifths(GameTestHelper helper) {
        var level = helper.getLevel();
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(8, 9, 6), Blocks.STONE_BRICKS.defaultBlockState());
        fill(helper, new BlockPos(0, 6, 0), new BlockPos(15, 9, 15), Blocks.STONE_BRICKS.defaultBlockState());
        fill(helper, new BlockPos(0, 0, 6), new BlockPos(8, 5, 15), Blocks.STONE_BRICKS.defaultBlockState());
        BlockPos lowFrom = new BlockPos(1, 1, 1), lowTo = new BlockPos(3, 2, 14), highFrom = new BlockPos(1, 7, 1), highTo = new BlockPos(14, 9, 14), machine = new BlockPos(4, 1, 3);
        fill(helper, lowFrom, lowTo, Blocks.WATER.defaultBlockState());
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE_BRICKS);
        fill(helper, highFrom, highTo, Blocks.AIR.defaultBlockState());
        fill(helper, machine.above(), new BlockPos(4, 6, 3), Blocks.WATER.defaultBlockState());
        TurbineBlockEntity set = place(helper, machine, ElectricModule.WATER_TURBINE.get().defaultBlockState());
        for (int x = 5; x <= 8; x++) place(helper, new BlockPos(x, 1, 3), PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, turned(helper, Direction.EAST).getAxis()));
        List<MotorBlockEntity> motors = new ArrayList<>();
        List<BatteryBlockEntity> mains = new ArrayList<>();
        ItemStack silicon = new ItemStack(ElectricModule.ELECTRIC_MOTOR.get());
        silicon.set(ElectricModule.CORE_LOSS.get(), 0.5);
        for (int x = 9; x <= 12; x++) {
            MotorBlockEntity motor = place(helper, new BlockPos(x, 1, 3), ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.WEST)));
            motor.applyComponentsFromItemStack(silicon);
            motors.add(motor);
            place(helper, new BlockPos(x, 2, 3), ElectricModule.BUSBAR.get().defaultBlockState());
            BatteryBlockEntity battery = place(helper, new BlockPos(x, 3, 3), ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
            battery.fill();
            mains.add(battery);
        }
        DynamoBlockEntity dynamo = place(helper, new BlockPos(14, 1, 3), ElectricModule.DYNAMO.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.WEST)));
        dynamo.applyComponentsFromItemStack(silicon);
        place(helper, new BlockPos(13, 1, 3), PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, turned(helper, Direction.EAST).getAxis()));
        List<ElectricFurnaceBlockEntity> load = new ArrayList<>();
        for (int z = 3; z <= 7; z++) {
            place(helper, new BlockPos(14, 0, z), ElectricModule.BUSBAR.get().defaultBlockState());
            for (int x : new int[] {13, 15}) if (z > 3) load.add(place(helper, new BlockPos(x, 0, z), ElectricModule.RESISTANCE_FURNACE.get().defaultBlockState()));
        }
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 4, 8))) {
            var entity = level.getBlockEntity(helper.absolutePos(pos));
            if (entity instanceof MechanicalBlockEntity one) one.rejoinNetwork();
            if (entity instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        Waters.openSpring(level, helper.absolutePos(new BlockPos(1, 1, 1)), 4e7);
        Waters.recheck(level);
        helper.setBlock(machine.below(), Blocks.REDSTONE_BLOCK);
        double[] sum = new double[3], shaft = new double[1], up = new double[1];
        boolean[] back = new boolean[1];
        helper.onEachTick(() -> {
            for (BatteryBlockEntity battery : mains) battery.setStoredJoules(back[0] ? 0 : battery.capacityJoules());
            fill(helper, back[0] ? new BlockPos(1, 2, 1) : highFrom, back[0] ? lowTo : highTo, Blocks.AIR.defaultBlockState());
            if (back[0]) {
                fill(helper, highFrom, highTo, Blocks.WATER.defaultBlockState());
                fill(helper, machine.above(), new BlockPos(4, 6, 3), Blocks.WATER.defaultBlockState());
            } else {
                fill(helper, lowFrom, lowTo, Blocks.WATER.defaultBlockState());
            }
            helper.getLevel().setBlock(helper.absolutePos(new BlockPos(3, 2, 3)), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            Waters.recheck(level);
            if (helper.getTick() % 20 != 0) return;
            double in = motors.stream().mapToDouble(MotorBlockEntity::electricWatts).sum();
            if (!back[0]) sum[0] += in; else {
                sum[1] += dynamo.sentWatts();
                shaft[0] += set.supplyWatts() * set.gate();
            }
        });
        helper.startSequence().thenExecuteAfter(600, () -> {
            sum[0] = 0;
            sum[2] = set.spent();
        }).thenExecuteAfter(400, () -> {
            up[0] = (set.spent() - sum[2]) / sum[0];
            helper.assertTrue(motors.getFirst().efficiency() > 0.9 && up[0] > 0.89 && up[0] < motors.getFirst().efficiency(), "Four in one frame waste less than one by itself: " + motors.getFirst().efficiency() + ", on the shaft " + up[0]);
            back[0] = true;
            helper.setBlock(machine.below(), Blocks.STONE_BRICKS);
            for (ElectricFurnaceBlockEntity furnace : load) {
                furnace.setSetpoint(ElectricHeat.RESISTANCE_MAX_K);
                furnace.setOn(true);
            }
        }).thenExecuteAfter(600, () -> {
            sum[1] = 0;
            shaft[0] = 0;
        }).thenExecuteAfter(400, () -> {
            double whole = up[0] * WaterScale.TURBINE_PUMPING * WaterScale.TURBINE_EFFICIENCY * sum[1] / shaft[0];
            helper.assertTrue(sum[1] > 20 * 25_000 && whole > 0.6 && whole < 0.67, "From the line to the line: " + whole + " of it, " + sum[1] / 20 + " W");
        }).thenSucceed();
    }
}

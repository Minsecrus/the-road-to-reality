package com.trtr;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.electric.AlternatorBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.CapacitorBankBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.InductionMotorBlockEntity;
import com.trtr.electric.TransformerCoilBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 交流电从头到尾：发电、升压、降压、电动机、补功率因数、整流，和两台发电机并网。轴功率和每一秒都由测试直接给。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class AlternatingCurrentGameTests {
    /** 坩埚铜：相对电阻约 7，看得出线损。 */
    private static final Mixture WIRE = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 99 / 63.546).plus(TRTRSubstances.IRON, 1 / 55.845);

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) mechanical.ensureJoined();
        if (entity instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
        if (entity instanceof ConductorBlockEntity wire) wire.setComposition(Composition.of(WIRE));
        return (T) entity;
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        return place(helper, pos, block.defaultBlockState());
    }

    private static BlockPos at(int x, int z) {
        return new BlockPos(x, 1, z);
    }

    private static TransformerCoilBlockEntity coil(GameTestHelper helper, int x, int z, Direction core, int wires, Block block) {
        TransformerCoilBlockEntity coil = place(helper, at(x, z), block.defaultBlockState().setValue(ElectricBlock.FACING, core.getOpposite()));
        coil.wind(wires, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 1.25));
        return coil;
    }

    private static void rewire(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(8, 1, 8))) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
    }

    /** The last settlement, for the message when the next one finds nothing. */
    private static String history = "";

    private static ElectricSettlement.Result settle(GameTestHelper helper, BlockPos pos) {
        ElectricSettlement.Result result = ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
        helper.assertTrue(result != null, "No grid at " + pos + ", there is " + helper.getBlockState(pos) + " after " + (history.isEmpty() ? "nothing" : history));
        history = pos.toShortString() + " " + result;
        return result;
    }

    /** 轴上有 100 kW 可用，转速足。 */
    private static void turn(MechanicalBlockEntity machine) {
        double asked = machine.demandWatts();
        machine.settled(PowerSettlement.Result.turning(1, asked));
    }

    /** 电动机轴上挂着这么多负载：满载正好是额定转速，空载快 5%。 */
    private static void load(MechanicalBlockEntity motor, double watts) {
        motor.settled(PowerSettlement.Result.turning(1 + 0.05 * (1 - watts / com.trtr.process.ElectricSources.MOTOR_SHAFT_WATTS), watts));
    }

    @GameTest(template = "empty")
    public static void transformersCarryPowerOverALineThatWouldEatItAtLowVoltage(GameTestHelper helper) {
        Block transformer = ElectricModule.TRANSFORMER_COIL.get();
        AlternatorBlockEntity alternator = place(helper, at(0, 1), ElectricModule.ALTERNATOR.get());
        place(helper, at(1, 1), ElectricModule.OVERHEAD_WIRE.get());
        TransformerCoilBlockEntity up = coil(helper, 2, 1, Direction.EAST, 2, transformer);
        coil(helper, 3, 1, Direction.WEST, 20, transformer);
        ConductorBlockEntity line = place(helper, at(4, 1), ElectricModule.OVERHEAD_WIRE.get());
        place(helper, at(5, 1), ElectricModule.OVERHEAD_WIRE.get());
        coil(helper, 6, 1, Direction.EAST, 20, transformer);
        TransformerCoilBlockEntity down = coil(helper, 7, 1, Direction.WEST, 2, transformer);
        ConductorBlockEntity house = place(helper, at(8, 1), ElectricModule.OVERHEAD_WIRE.get());
        InductionMotorBlockEntity motor = place(helper, at(8, 2), ElectricModule.INDUCTION_MOTOR.get());
        rewire(helper);
        ElectricSettlement.Result high = null, low = null;
        for (int second = 0; second < 40; second++) {
            turn(alternator);
            load(motor, 5000);
            settle(helper, at(1, 1));
            high = settle(helper, at(4, 1));
            low = settle(helper, at(8, 1));
        }
        helper.assertTrue(up.role() == TransformerCoilBlockEntity.Role.PRIMARY && down.role() == TransformerCoilBlockEntity.Role.SECONDARY, "Power goes one way");
        helper.assertTrue(Math.abs(high.supply().volts() - 1100) < 1 && Math.abs(low.supply().volts() - 110) < 1 && Math.abs(low.supply().hertz() - 50) < 1e-6,
                "Ten times the turns, ten times the volts, and back: " + high.supply() + " " + low.supply());
        helper.assertTrue(motor.output() > 4900 && low.ratio() > 0.99, "The motor pulls its five kilowatts: " + motor.output());
        helper.assertTrue(line.amperes() > 4 && line.amperes() < 8 && house.amperes() > 9 * line.amperes(), "A tenth of the current on the line: "
                + line.amperes() + " A against " + house.amperes() + " A");
        double pf = low.powerFactor();
        helper.assertTrue(pf > 0.7 && pf < 0.88, "The motor's field takes current too, power factor " + pf);

        // Capacitors beside the motor take that current off the line; too many bring it back.
        double before = line.amperes();
        CapacitorBankBlockEntity capacitors = place(helper, at(8, 0), ElectricModule.CAPACITOR_BANK.get());
        rewire(helper);
        double[] current = new double[2];
        for (int step = 0; step < 2; step++) {
            for (int clicks = 0; clicks < 2 - step; clicks++) capacitors.nextStep();
            for (int second = 0; second < 6; second++) {
                turn(alternator);
                load(motor, 5000);
                settle(helper, at(1, 1));
                settle(helper, at(4, 1));
                low = settle(helper, at(8, 1));
            }
            current[step] = line.amperes();
            if (step == 0) helper.assertTrue(low.powerFactor() > 0.97, "Four kilovars make good what the field takes: " + low.powerFactor());
        }
        helper.assertTrue(current[0] < 0.9 * before && current[1] > 1.07 * current[0], "Line current " + before + " A, compensated " + current[0]
                + " A, overcompensated " + current[1] + " A");

        // Direct current does not get through an iron core.
        helper.setBlock(at(0, 1), net.minecraft.world.level.block.Blocks.AIR);
        BatteryBlockEntity battery = place(helper, at(0, 1), ElectricModule.LEAD_ACID_BATTERY.get());
        battery.fill();
        battery.setStoredJoules(100_000);
        rewire(helper);
        for (int second = 0; second < 6; second++) {
            settle(helper, at(1, 1));
            high = settle(helper, at(4, 1));
            settle(helper, at(8, 1));
            load(motor, 5000);
        }
        helper.assertTrue(high.sources() == 0 && motor.output() == 0 && battery.storedJoules() > 99_000, "A battery feeds nothing through a transformer");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rectifierChargesABatteryAndMachinesAreBroughtIntoStep(GameTestHelper helper) {
        // 20 turns to 30: 165 V a.c., less the arc, is 128 V d.c.
        AlternatorBlockEntity first = place(helper, at(0, 1), ElectricModule.ALTERNATOR.get());
        place(helper, at(1, 1), ElectricModule.OVERHEAD_WIRE.get());
        coil(helper, 2, 1, Direction.EAST, 2, ElectricModule.TRANSFORMER_COIL.get());
        coil(helper, 3, 1, Direction.WEST, 3, ElectricModule.MERCURY_RECTIFIER.get());
        place(helper, at(4, 1), ElectricModule.OVERHEAD_WIRE.get());
        BatteryBlockEntity battery = place(helper, at(5, 1), ElectricModule.LEAD_ACID_BATTERY.get());
        battery.fill();
        battery.setStoredJoules(1000);
        // a second machine behind an open switch
        BlockPos gate = at(1, 2);
        place(helper, gate, ElectricModule.KNIFE_SWITCH.get());
        place(helper, at(1, 3), ElectricModule.OVERHEAD_WIRE.get());
        AlternatorBlockEntity second = place(helper, at(0, 3), ElectricModule.ALTERNATOR.get());
        ConductorBlockEntity knife = helper.getBlockEntity(gate);
        if (!knife.isOpen()) knife.toggle();
        rewire(helper);
        for (int s = 0; s < 20; s++) {
            turn(first);
            turn(second);
            settle(helper, at(1, 1));
            settle(helper, at(4, 1));
            settle(helper, at(1, 3));
        }
        ElectricSettlement.Result direct = settle(helper, at(4, 1));
        helper.assertTrue(direct.generation() >= direct.demand() && direct.supply().near(110), "The arc's twenty volts are asked for too: " + direct);
        helper.assertTrue(battery.storedJoules() > 3000, "The rectifier charges the battery: " + battery.storedJoules());

        first.setPhase(0);
        second.setPhase(0.5);
        knife.toggle();
        rewire(helper);
        settle(helper, at(1, 1));
        helper.assertTrue(first.thrown() ^ second.thrown(), "Closed out of step: one of the two is thrown off");
        knife.toggle();
        rewire(helper);
        for (int s = 0; s < 12; s++) {
            turn(first);
            turn(second);
            settle(helper, at(1, 1));
            settle(helper, at(1, 3));
        }
        helper.assertTrue(!first.thrown() && !second.thrown(), "Both run again after a while");
        first.setPhase(0.02);
        second.setPhase(0.97);
        knife.toggle();
        rewire(helper);
        ElectricSettlement.Result joined = null;
        for (int s = 0; s < 5; s++) {
            turn(first);
            turn(second);
            joined = settle(helper, at(1, 1));
        }
        helper.assertTrue(!first.thrown() && !second.thrown() && joined.sources() == 2 && !joined.fault(), "Closed with the lamps dark they run together");
        // A direct-current machine on the same wire is a dead short.
        BatteryBlockEntity wrong = place(helper, at(2, 3), ElectricModule.LEAD_ACID_BATTERY.get());
        wrong.fill();
        wrong.setStoredJoules(1000);
        rewire(helper);
        helper.assertTrue(settle(helper, at(1, 1)).fault(), "A battery and an alternator on one wire do not go together");
        helper.succeed();
    }
}

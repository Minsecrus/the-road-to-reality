package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;

import com.trtr.electric.AlternatorBlockEntity;
import com.trtr.electric.CapacitorBankBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.InductionMotorBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 电工照看交流电网。电网本身的规则见 AlternatingCurrentGameTests。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class GridGameTests {
    private static BlockPos at(int x, int z) {
        return new BlockPos(x, 2, z);
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) mechanical.ensureJoined();
        if (entity instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
        @SuppressWarnings("unchecked") T made = (T) entity;
        return made;
    }

    /** One second of both lines, each machine with plenty of shaft power, the motor under a load of five kilowatts. */
    private static void second(GameTestHelper helper, AlternatorBlockEntity first, AlternatorBlockEntity other, InductionMotorBlockEntity motor) {
        for (AlternatorBlockEntity machine : new AlternatorBlockEntity[] {first, other}) {
            double asked = machine.demandWatts();
            machine.settled(PowerSettlement.Result.turning(1, asked));
        }
        motor.settled(PowerSettlement.Result.turning(1 + 0.05 * (1 - 5000 / com.trtr.process.ElectricSources.MOTOR_SHAFT_WATTS), 5000));
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(at(2, 4)));
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(at(6, 4)));
    }

    /** 左边一台发电机带着电动机，右边一台空转；灯亮着他不合闸，两边转得一般快他去调空转的那台，灯暗了才合，然后给电动机配电容器。 */
    @GameTest(template = "empty")
    public static void electricianClosesTheSwitchInTheDarkAndMatchesTheCapacitors(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "grid-owner");
        Settlement settlement = settlement(helper, owner);
        AlternatorBlockEntity running = place(helper, at(1, 4), ElectricModule.ALTERNATOR.get());
        for (int x : new int[] {2, 3, 5, 6}) place(helper, at(x, 4), ElectricModule.OVERHEAD_WIRE.get());
        AlternatorBlockEntity incoming = place(helper, at(7, 4), ElectricModule.ALTERNATOR.get());
        ConductorBlockEntity knife = place(helper, CENTER, ElectricModule.KNIFE_SWITCH.get());
        knife.toggle();
        for (int x : new int[] {3, 5}) place(helper, at(x, 3), ElectricModule.OVERHEAD_WIRE.get());
        helper.setBlock(at(4, 3), ElectricModule.SYNCHROSCOPE.get().defaultBlockState().setValue(ElectricBlock.FACING, Direction.NORTH));
        InductionMotorBlockEntity motor = place(helper, at(2, 5), ElectricModule.INDUCTION_MOTOR.get());
        CapacitorBankBlockEntity capacitors = place(helper, at(3, 5), ElectricModule.CAPACITOR_BANK.get());
        for (BlockPos pos : BlockPos.betweenClosed(at(1, 3), at(7, 5))) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        for (int s = 0; s < 6; s++) second(helper, running, incoming, motor);

        civ(helper, 8);
        SettlerEntity electrician = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, electrician, at(4, 3)) == null, "The lamps are a post for an electrician");

        // Half a turn apart and turning alike: the lamps will never go dark by themselves.
        running.setPhase(0);
        incoming.setPhase(0.5);
        helper.assertTrue(electrician.workStep() && knife.isOpen() && Math.abs(incoming.hertz() - running.hertz()) > 0.01 && Math.abs(running.hertz() - 50) < 1e-6,
                "He trims the idle machine, not the one that carries the load: " + running.hertz() + " and " + incoming.hertz());
        electrician.workStep();
        helper.assertTrue(knife.isOpen(), "He does not close it while the lamps burn");
        incoming.setPhase(0.95);
        electrician.workStep();
        helper.assertTrue(!knife.isOpen(), "Dark: he closes it");
        for (int s = 0; s < 6; s++) second(helper, running, incoming, motor);
        helper.assertTrue(!running.thrown() && !incoming.thrown(), "And both keep running");

        double before = capacitors.lastResult().powerFactor();
        electrician.workStep();
        for (int s = 0; s < 3; s++) second(helper, running, incoming, motor);
        double after = capacitors.lastResult().powerFactor();
        helper.assertTrue(before < 0.9 && after > 0.97 && capacitors.kvar() == capacitors.bestKvar(), "He sets the capacitors to the motor: power factor " + before + ", then " + after);
        helper.assertTrue(!electrician.workStep(), "And stands by");
        finish(helper, settlement);
    }
}

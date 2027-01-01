package com.trtr;

import java.util.List;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.control.ControlBlock;
import com.trtr.control.ControlModule;
import com.trtr.measure.Quantity;
import com.trtr.control.ProcessControllerBlockEntity;
import com.trtr.control.Program;
import com.trtr.control.SequencerBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.process.ControlRules;
import com.trtr.process.ElectricHeat;
import com.trtr.process.ElectricSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 自动控制（docs/052）：一台调节器守住炉温，一台可编程控制器照步序表一炉一炉地走。
 * 电网和炉子都按一秒一步手推，不等真实时间。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ControlGameTests {
    /** 电源、接触器和炉子的位置；仪表柜在 (4,2,1)，背后就是炉子。 */
    private static final BlockPos FURNACE = new BlockPos(3, 2, 1), CABINET = new BlockPos(4, 2, 1), CONTACTOR = new BlockPos(5, 2, 1),
            LIVE = new BlockPos(6, 2, 1), BATTERY = new BlockPos(7, 2, 1);

    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof ElectricEndpoint endpoint) helper.assertTrue(endpoint.ensureElectricJoined(), "Electric node joins at " + pos);
        @SuppressWarnings("unchecked")
        T typed = (T) entity;
        return typed;
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        return place(helper, pos, block.defaultBlockState());
    }

    private static void bus(GameTestHelper helper, BlockPos... positions) {
        for (BlockPos pos : positions) place(helper, pos, ElectricModule.BUSBAR.get());
    }

    private static void rewire(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(8, 4, 4))) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
    }

    /**
     * 一台电阻炉，电从接触器过；仪表柜贴在炉子背后，正面挨着接触器，柜底一段母线从带电的一侧取电。
     * 这正是鸡架和维基里画的那一套接法。
     */
    private static ElectricFurnaceBlockEntity plant(GameTestHelper helper, Block cabinet) {
        ElectricFurnaceBlockEntity furnace = place(helper, FURNACE, ElectricModule.RESISTANCE_FURNACE.get());
        // The cabinet's back must point at the furnace whatever way the template is turned.
        Direction back = Direction.fromDelta(FURNACE.getX() - CABINET.getX(), 0, FURNACE.getZ() - CABINET.getZ());
        helper.setBlock(CABINET, cabinet.defaultBlockState().setValue(ControlBlock.FACING, back.getOpposite()));
        place(helper, CONTACTOR, ElectricModule.CONTACTOR.get());
        bus(helper, LIVE);
        BatteryBlockEntity battery = place(helper, BATTERY, ElectricModule.LEAD_ACID_BATTERY.get());
        battery.fill();
        battery.setStoredJoules(ElectricSources.LEAD_ACID_JOULES);
        // The load side runs round the back of the cabinet to the furnace; the cabinet itself only joins downwards.
        bus(helper, CONTACTOR.south(), CABINET.south(), FURNACE.south());
        bus(helper, CABINET.below(), CONTACTOR.below(), LIVE.below());
        rewire(helper);
        furnace.setSetpoint(ElectricHeat.RESISTANCE_MAX_K);
        furnace.setOn(true);
        return furnace;
    }

    /** 电解槽底下刮出来的阳极泥：银多金少，其余是渣。 */
    static ItemStack slime(int count) {
        return Compositions.with(ElectricModule.ANODE_SLIME.get(), Mixture.of(Heat.AMBIENT_K, ElectricSubstances.SILVER, 1.5)
                .plus(ElectricSubstances.GOLD, 0.15).plus(TRTRSubstances.COPPER, 2)).copyWithCount(count);
    }

    /** 一秒：电池补满（台上的电源，不是这条测试要考的事），两边的电网各结算一次，炉子走一步。 */
    private static void second(GameTestHelper helper, ElectricFurnaceBlockEntity furnace) {
        if (helper.getBlockEntity(BATTERY) instanceof BatteryBlockEntity battery) battery.setStoredJoules(ElectricSources.LEAD_ACID_JOULES);
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(BATTERY));
        ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(FURNACE));
        furnace.stepSecond();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aLoopHoldsTheFurnaceAtItsSetpoint(GameTestHelper helper) {
        ElectricFurnaceBlockEntity furnace = plant(helper, ControlModule.PROCESS_CONTROLLER.get());
        ProcessControllerBlockEntity controller = helper.getBlockEntity(CABINET);
        ConductorBlockEntity contactor = helper.getBlockEntity(CONTACTOR);
        helper.assertTrue(controller.measuredPos().equals(helper.absolutePos(FURNACE)), "The cabinet reads the furnace behind it");

        // Proportional only: it climbs, then settles short of the setpoint. That droop is what the integral is for.
        controller.settings(Quantity.TEMPERATURE, 1300, 20, 0, 10, false);
        for (int tick = 0; tick < 600; tick++) second(helper, furnace);
        double droop = furnace.temperature();
        helper.assertTrue(droop > 800 && droop < 1270, "Pure proportional holds the furnace short of 1300 K, at " + Math.round(droop));

        // With reset it closes the gap and holds there; the contactor works away all the while.
        controller.settings(Quantity.TEMPERATURE, 1300, 20, 60, 10, false);
        int flips = 0;
        boolean open = contactor.isOpen();
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (int tick = 0; tick < 900; tick++) {
            second(helper, furnace);
            if (contactor.isOpen() != open) flips++;
            open = contactor.isOpen();
            if (tick > 600) {
                low = Math.min(low, furnace.temperature());
                high = Math.max(high, furnace.temperature());
            }
        }
        helper.assertTrue(Math.abs((low + high) / 2 - 1300) < 60, "It holds 1300 K, between " + Math.round(low) + " and " + Math.round(high));
        helper.assertTrue(flips > 10, "The contactor is working: " + flips + " changes");
        helper.assertTrue(controller.output() > 0.01 && controller.output() < 0.99, "and it is part open: " + controller.output());

        // Switched off, the output falls and the furnace is left cold: there is no holding without power.
        controller.switchOn(false);
        for (int tick = 0; tick < 800; tick++) second(helper, furnace);
        helper.assertTrue(contactor.isOpen(), "A stopped controller lets the contactor go");
        helper.assertTrue(furnace.temperature() < 600, "and the furnace cools: " + Math.round(furnace.temperature()));
        helper.succeed();
    }

    /** 攻略第一节说的那块板子：两路串成"与"，第三路用常闭触点做"非"。继电器逻辑不要新方块，控制柜就够。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void relayContactsMakeAnAndAndANot(GameTestHelper helper) {
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at, com.trtr.circuit.CircuitModule.CONTROL_CABINET.get());
        com.trtr.circuit.CabinetBlockEntity cabinet = helper.getBlockEntity(at);
        cabinet.ensureElectricJoined();
        cabinet.setCell(new ItemStack(ElectricModule.DRY_CELL.get()));
        ItemStack board = new ItemStack(com.trtr.circuit.CircuitModule.CHASSIS_BOARD.get());
        board.set(com.trtr.circuit.CircuitModule.BOARD.get(), com.trtr.circuit.Examples.interlock());
        cabinet.setBoard(board);
        cabinet.refresh();
        BlockPos first = at.relative(com.trtr.circuit.CabinetBlockEntity.side(helper.getBlockState(at), 0));
        BlockPos second = at.relative(com.trtr.circuit.CabinetBlockEntity.side(helper.getBlockState(at), 1));
        BlockPos third = at.relative(com.trtr.circuit.CabinetBlockEntity.side(helper.getBlockState(at), 2));
        helper.runAfterDelay(5, () -> helper.assertTrue(cabinet.signal() == 0, "Nothing in, nothing out: " + cabinet.status().getString()));
        helper.runAfterDelay(10, () -> helper.setBlock(first, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(30, () -> helper.assertTrue(cabinet.signal() == 0, "One of the two is not enough: " + cabinet.status().getString()));
        helper.runAfterDelay(35, () -> helper.setBlock(second, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(60, () -> helper.assertTrue(cabinet.signal() > 0, "Both in, and it passes: " + cabinet.status().getString()));
        helper.runAfterDelay(65, () -> helper.setBlock(third, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(90, () -> helper.assertTrue(cabinet.signal() == 0, "The third one breaks it on a closed contact: " + cabinet.status().getString()));
        helper.runAfterDelay(95, () -> helper.setBlock(third, net.minecraft.world.level.block.Blocks.AIR));
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(cabinet.signal() > 0, "and letting go lets it pass again: " + cabinet.status().getString());
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aSequencerRunsTheBatchByItself(GameTestHelper helper) {
        ElectricFurnaceBlockEntity furnace = plant(helper, ControlModule.PROGRAMMABLE_CONTROLLER.get());
        SequencerBlockEntity sequencer = helper.getBlockEntity(CABINET);
        sequencer.setQuantity(Quantity.TEMPERATURE);
        // Charge, heat, hold, cool, over again: the four steps a player now does by hand.
        ItemStack card = new Program(List.of(
                new Program.Step(0, ControlRules.Test.WAIT, 5, 1),
                new Program.Step(0b001, ControlRules.Test.ABOVE, 1350, 2),
                new Program.Step(0b001, ControlRules.Test.WAIT, 30, 3),
                new Program.Step(0, ControlRules.Test.BELOW, 900, 0))).on(new ItemStack(ControlModule.PROGRAM_CARD.get()));
        sequencer.load(card);
        helper.assertTrue(sequencer.signalOn(Direction.EAST) == 0, "Nothing is held to begin with");

        // The slime is charged by hand here; in the hall a hopper does it on step one.
        furnace.insert(slime(16));
        for (int tick = 0; tick < 1200; tick++) second(helper, furnace);
        helper.assertTrue(sequencer.rounds() >= 2, "It has been round the program at least twice: " + sequencer.rounds());
        helper.assertTrue(furnace.temperature() > 500 || sequencer.at() > 0, "and it is still going: " + sequencer.status().getString());
        boolean metal = furnace.outputs().stream().anyMatch(stack -> !stack.isEmpty());
        helper.assertTrue(metal, "A batch of slime was parted: " + furnace.outputs());

        // No power, no program: it drops everything and starts again from step one.
        sequencer.switchOn(false);
        for (int tick = 0; tick < 5; tick++) second(helper, furnace);
        helper.assertTrue(sequencer.at() == 0 && sequencer.signalOn(Direction.EAST) == 0, "A dead controller holds nothing and rewinds");
        helper.succeed();
    }
}

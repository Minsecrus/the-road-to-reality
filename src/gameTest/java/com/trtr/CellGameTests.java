package com.trtr;

import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.control.ControlBlock;
import com.trtr.control.ControlModule;
import com.trtr.control.NumericControllerBlockEntity;
import com.trtr.control.Program;
import com.trtr.control.RobotArmBlockEntity;
import com.trtr.control.RobotArmBlockEntity.Act;
import com.trtr.control.RobotArmBlockEntity.Move;
import com.trtr.control.SequencerBlockEntity;
import com.trtr.control.Tape;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.fit.Parts;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.ControlRules;
import com.trtr.process.MachineTools;
import com.trtr.process.Registers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 一间没有人的小车间：纸带说做什么，机械手上料下料，寄存器数数；断了电、撞了刀、挡了路，各是什么后果。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CellGameTests {
    private static final BlockPos LATHE = new BlockPos(5, 2, 5), CABINET = new BlockPos(5, 2, 6), ARM = new BlockPos(7, 2, 5), BLANKS = new BlockPos(7, 2, 3), DONE = new BlockPos(8, 2, 6);

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(pos), state);
        return (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static Direction turned(GameTestHelper helper, Direction side) {
        return side.getAxis().isVertical() ? side : helper.getTestRotation().rotate(side);
    }

    private static void bar(GameTestHelper helper, int x, int y, int z) {
        ConductorBlockEntity wire = place(helper, new BlockPos(x, y, z), ElectricModule.BUSBAR.get().defaultBlockState());
        wire.setComposition(Composition.of(Mixture.of(293, TRTRSubstances.COPPER, 25)));
    }

    private static Move move(GameTestHelper helper, BlockPos target, Direction face, Act act) {
        return new Move(helper.absolutePos(target).subtract(helper.absolutePos(ARM)), turned(helper, face), act);
    }

    /** 18-4-1 high-speed steel, tempered at a dull red: what such a machine is fed. A softer edge goes blunt within three shafts, and the sizes creep after it. */
    private static ItemStack keen() {
        ItemStack cutter = new ItemStack(ToolKind.CHISEL.head());
        Workpieces.setComposition(cutter, com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.IRON, 77 / 55.845).plus(com.trtr.chem.SynthesisSubstances.TUNGSTEN, 18 / 183.84)
                .plus(com.trtr.chem.ElectricSubstances.CHROMIUM, 4 / 51.996));
        Workpieces.setCarbon(cutter, Profile.uniform(0.75));
        Workpieces.setTreatment(cutter, new com.trtr.chem.IronProperties.Treatment(com.trtr.chem.IronProperties.Quench.OIL, 820));
        return cutter;
    }

    private static int count(Container box, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int slot = 0; slot < box.getContainerSize(); slot++) if (box.getItem(slot).is(item)) count += box.getItem(slot).getCount();
        return count;
    }

    @GameTest(template = "plant", timeoutTicks = 9000)
    public static void aCellTurnsShaftsWithNobodyInIt(GameTestHelper helper) {
        var level = helper.getLevel();
        BatteryBlockEntity mains = place(helper, new BlockPos(3, 1, 6), ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        mains.fill();
        for (int x = 4; x <= 7; x++) bar(helper, x, 1, 6);
        bar(helper, 4, 1, 5);
        bar(helper, 7, 1, 5);
        place(helper, new BlockPos(4, 2, 5), ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        MachineToolBlockEntity lathe = place(helper, LATHE, IronworksModule.SCREW_LATHE.get().defaultBlockState());
        NumericControllerBlockEntity cabinet = place(helper, CABINET, ControlModule.NUMERIC_CONTROLLER.get().defaultBlockState().setValue(ControlBlock.FACING, turned(helper, Direction.SOUTH)));
        RobotArmBlockEntity arm = place(helper, ARM, ControlModule.ROBOT_ARM.get().defaultBlockState());
        Container blanks = place(helper, BLANKS, Blocks.BARREL.defaultBlockState()), done = place(helper, DONE, Blocks.BARREL.defaultBlockState());
        helper.setBlock(new BlockPos(6, 1, 4), Blocks.STONE);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(3, 1, 3), new BlockPos(9, 3, 7))) {
            var entity = level.getBlockEntity(helper.absolutePos(pos));
            if (entity instanceof MechanicalBlockEntity machine) machine.rejoinNetwork();
            if (entity instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        ItemStack steel = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 12);
        Workpieces.setComposition(steel, Compositions.of(new ItemStack(IronworksModule.STEEL_SHAFT.get())).scaled(1 / MachineTools.SHAFT_KEPT));
        Workpieces.setCarbon(steel, Profile.uniform(0.45));
        Workpieces.setSlag(steel, 0);
        blanks.setItem(0, steel);
        lathe.installScrew(new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get()));
        lathe.installMeasure(new ItemStack(KnowledgeModule.MICROMETER.get()));
        lathe.installCutter(keen());
        cabinet.load(new Tape(List.of(new Tape.Line(IronworksModule.STEEL_SHAFT.get(), 3)), 0).on(new ItemStack(ControlModule.PUNCHED_TAPE.get())));
        arm.fit(new ItemStack(ControlModule.JAW_GRIPPER.get()));
        arm.teach(List.of(move(helper, BLANKS, Direction.UP, Act.GRAB), move(helper, LATHE, Direction.EAST, Act.PUT), move(helper, LATHE, Direction.EAST, Act.GRAB), move(helper, DONE, Direction.UP, Act.PUT)));
        helper.onEachTick(() -> mains.setStoredJoules(mains.capacityJoules()));
        double[] kept = new double[1];

        helper.assertTrue(cabinet.guides(helper.absolutePos(LATHE)) && cabinet.numeric().crashes(), "Put in place it knows neither where the tool is nor what it is");
        cabinet.start();
        helper.startSequence().thenExecuteAfter(700, () -> {
            helper.assertTrue(cabinet.fault() == NumericControllerBlockEntity.Fault.CRASH && lathe.cutter().isEmpty(), "Started without homing it ran the tool into the work: " + cabinet.status().getString() + " / " + arm.status().getString());
            helper.assertTrue(count(blanks, steel.getItem()) < 12, "on a blank the arm had put in");
            lathe.installCutter(keen());
        }).thenExecuteAfter(40, () -> {
            helper.assertTrue(!cabinet.numeric().touched(), "It sees that the tool was changed");
            helper.assertTrue(cabinet.attend() && cabinet.numeric().homed() && cabinet.attend() && cabinet.numeric().touched() && cabinet.attend() && cabinet.running() && !cabinet.attend(),
                    "Whoever minds it homes it, touches the tool off and starts it, one thing at a time");
        }).thenExecuteAfter(1400, () -> {
            helper.assertTrue(count(done, IronworksModule.STEEL_SHAFT.get()) == 3 && !cabinet.running(), "Three shafts as the tape says, and it stops: " + count(done, IronworksModule.STEEL_SHAFT.get()) + " " + cabinet.status().getString() + " / " + arm.status().getString());
            for (int slot = 0; slot < done.getContainerSize(); slot++) {
                ItemStack shaft = done.getItem(slot);
                if (shaft.is(IronworksModule.STEEL_SHAFT.get())) helper.assertTrue(Math.abs(Parts.size(shaft).spare()) <= 60, "All on size, nothing left on for safety: " + Parts.size(shaft));
            }
            java.util.Set<com.trtr.process.Size> sizes = new java.util.HashSet<>();
            for (int slot = 0; slot < done.getContainerSize(); slot++) if (done.getItem(slot).is(IronworksModule.STEEL_SHAFT.get())) sizes.add(Parts.size(done.getItem(slot)));
            helper.assertTrue(sizes.stream().allMatch(size -> size.spare() % 20 == 0), "Sizes fall into lots that stack: " + sizes);
            helper.assertTrue(!cabinet.needsHand() && !cabinet.attend(), "The tape is done: going round again is not the machinist's to decide");
            // The lights go out. Without a battery-backed memory nobody knows where the tool stands when they come back.
            cabinet.start();
            cabinet.switchOn(false);
        }).thenExecuteAfter(60, () -> {
            cabinet.switchOn(true);
            helper.assertTrue(!cabinet.numeric().homed() && !cabinet.running(), "A cut in the supply, and it is lost");
            cabinet.remember(new ItemStack(ControlModule.MEMORY_BOARD.get()), new ItemStack(ElectricModule.DRY_CELL.get()));
            cabinet.home();
            cabinet.touch();
            helper.assertTrue(cabinet.survey(), "With a memory and a micrometer the screw can be surveyed");
        }).thenExecuteAfter(40, () -> {
            cabinet.start();
            cabinet.switchOn(false);
        }).thenExecuteAfter(60, () -> {
            cabinet.switchOn(true);
            helper.assertTrue(cabinet.numeric().homed() && cabinet.running() && cabinet.numeric().surveyed(), "With one it goes on from where it was");
            helper.setBlock(new BlockPos(8, 3, 5), Blocks.STONE); // somebody leaves a crate beside the arm
        }).thenExecuteAfter(900, () -> {
            helper.assertTrue(arm.fault() == RobotArmBlockEntity.Fault.BLOCKED, "The arm swung into it: " + arm.status().getString());
            helper.setBlock(new BlockPos(8, 3, 5), Blocks.AIR);
            arm.pendant();
            helper.assertTrue(arm.fault() == RobotArmBlockEntity.Fault.NONE, "Trued with the pendant it starts again");
            LivingEntity cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(6, 2, 4));
            kept[0] = cow.getHealth();
            helper.onEachTick(() -> kept[0] = Math.min(kept[0], cow.getHealth()));
        }).thenExecuteAfter(600, () -> {
            helper.assertTrue(arm.fault() == RobotArmBlockEntity.Fault.STRUCK && kept[0] < 10, "It does not see who stands there: " + arm.status().getString() + " " + kept[0]);
            var registries = level.registryAccess();
            var saved = (RobotArmBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(arm.getBlockPos(), arm.getBlockState(), arm.saveWithFullMetadata(registries), registries);
            helper.assertTrue(saved.moves().equals(arm.moves()) && saved.fault() == arm.fault() && saved.grip() == arm.grip(), "What it was taught is in the save");
        }).thenSucceed();
    }

    /** Five pieces counted, then the third output: with a battery the count outlives a power cut, without one it starts from nothing. */
    @GameTest(template = "empty")
    public static void aCountOutlivesTheLightsWithABattery(GameTestHelper helper) {
        BlockPos battery = new BlockPos(1, 1, 2);
        BatteryBlockEntity mains = place(helper, battery, ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        mains.fill();
        bar(helper, 2, 1, 2);
        SequencerBlockEntity cabinet = place(helper, new BlockPos(2, 2, 2), ControlModule.PROGRAMMABLE_CONTROLLER.get().defaultBlockState());
        cabinet.load(new Program(List.of(
                new Program.Step(0b001, ControlRules.Test.WAIT, 1, 1, Registers.Op.COUNT, 3),
                new Program.Step(0, ControlRules.Test.REACHED, 5, 3, Registers.Op.NONE, 3),
                new Program.Step(0, ControlRules.Test.ALWAYS, 0, 0),
                new Program.Step(0b100, ControlRules.Test.WAIT, 5000, 0))).on(new ItemStack(ControlModule.PROGRAM_CARD.get())));
        for (BlockPos pos : BlockPos.betweenClosed(battery, new BlockPos(2, 2, 2))) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        java.util.function.IntConsumer seconds = count -> {
            for (int k = 0; k < count; k++) {
                mains.setStoredJoules(mains.capacityJoules());
                ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(battery));
            }
        };
        seconds.accept(10);
        helper.assertTrue(cabinet.at() == 0 && cabinet.registers().blank(), "Without a board it stands at the step that wants one: " + cabinet.status().getString());
        cabinet.remember(new ItemStack(ControlModule.MEMORY_BOARD.get()), new ItemStack(ElectricModule.DRY_CELL.get()));
        seconds.accept(8);
        int counted = cabinet.registers().get(3);
        helper.assertTrue(counted > 0 && counted < 5, "Counting: " + counted);
        cabinet.switchOn(false);
        seconds.accept(10);
        helper.assertTrue(cabinet.registers().get(3) == counted, "The lights go out and the battery keeps the count");
        cabinet.switchOn(true);
        seconds.accept(20);
        helper.assertTrue(cabinet.at() == 3 && cabinet.registers().get(3) == 5 && cabinet.signalOn(cabinet.side(1)) == 15, "Five, and on to the step it points to: " + cabinet.at() + " " + cabinet.registers().get(3));
        var registries = helper.getLevel().registryAccess();
        cabinet.loadWithComponents(cabinet.saveWithFullMetadata(registries), registries);
        helper.assertTrue(cabinet.registers().get(3) == 5 && cabinet.at() == 3, "All of it is in the save");
        cabinet.remember(new ItemStack(ControlModule.MEMORY_BOARD.get()), ItemStack.EMPTY);
        cabinet.switchOn(false);
        seconds.accept(10);
        helper.assertTrue(cabinet.registers().blank() && cabinet.at() == 0, "No battery, and the next cut wipes it clean");
        helper.succeed();
    }

    /** 机工看守数控车床：从仓库取毛坯、装丝杠千分尺和高速钢刀，回零、对刀、启动，量过成品后把车好的轴交回仓库。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aMachinistAttendsACncLathe(GameTestHelper helper) {
        SettlerGameTests.floor(helper, Blocks.STONE);
        var level = helper.getLevel();
        var owner = SettlerGameTests.player(helper, "cnc-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        SettlerGameTests.civ(helper, 10);
        com.trtr.settler.Mastery.grant(level, owner.getUUID(), "machinist");

        BlockPos battery = new BlockPos(2, 2, 4), motorPos = new BlockPos(3, 2, 4), lathePos = new BlockPos(4, 2, 4), cabinetPos = new BlockPos(4, 2, 5);
        BatteryBlockEntity mains = place(helper, battery, ElectricModule.LEAD_ACID_BATTERY.get().defaultBlockState());
        mains.fill();
        bar(helper, 3, 1, 4);
        bar(helper, 2, 1, 4);
        bar(helper, 4, 1, 4);
        bar(helper, 4, 1, 5);
        place(helper, motorPos, ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState().setValue(MachineBlock.FACING, turned(helper, Direction.EAST)));
        MachineToolBlockEntity lathe = place(helper, lathePos, IronworksModule.SCREW_LATHE.get().defaultBlockState());
        NumericControllerBlockEntity cabinet = place(helper, cabinetPos,
                ControlModule.NUMERIC_CONTROLLER.get().defaultBlockState().setValue(ControlBlock.FACING, turned(helper, Direction.SOUTH)));
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(2, 1, 4), new BlockPos(4, 2, 5))) {
            var entity = level.getBlockEntity(helper.absolutePos(pos));
            if (entity instanceof MechanicalBlockEntity machine) machine.rejoinNetwork();
            if (entity instanceof ElectricEndpoint endpoint) endpoint.refreshElectricLinks();
        }
        cabinet.load(new Tape(List.of(new Tape.Line(IronworksModule.STEEL_SHAFT.get(), 2)), 0).on(new ItemStack(ControlModule.PUNCHED_TAPE.get())));

        ItemStack blanks = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 6);
        Workpieces.setComposition(blanks, Compositions.of(new ItemStack(IronworksModule.STEEL_SHAFT.get())).scaled(1 / MachineTools.SHAFT_KEPT));
        Workpieces.setCarbon(blanks, Profile.uniform(0.45));
        Workpieces.setSlag(blanks, 0);
        SettlerGameTests.stock(helper, blanks, new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get()),
                new ItemStack(KnowledgeModule.MICROMETER.get()), keen());

        var machinist = SettlerGameTests.settler(helper, settlement);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, machinist, lathePos) == null, "Assigned machinist to CNC lathe");
        helper.assertTrue(cabinet.guides(helper.absolutePos(lathePos)) && !cabinet.numeric().homed(), "Unattended CNC starts unhomed");

        for (int second = 0; second < 400 && SettlerGameTests.stored(helper, IronworksModule.STEEL_SHAFT.get()) < 2; second++) {
            mains.setStoredJoules(mains.capacityJoules());
            ElectricNetwork.settle(level, helper.absolutePos(battery));
            com.trtr.power.MechanicalNetwork.settle(level, helper.absolutePos(motorPos));
            if (second % 2 == 0) {
                for (int step = 0; step < 6 && machinist.workStep(); step++) { }
            }
        }
        for (int step = 0; step < 12 && machinist.workStep(); step++) { }
        int made = SettlerGameTests.stored(helper, IronworksModule.STEEL_SHAFT.get());
        helper.assertTrue(made == 2, "Machinist attended CNC lathe to finish 2 shafts: " + made + " / " + cabinet.status().getString() + " / " + lathe.status().getString());
        helper.assertTrue(cabinet.numeric().homed() && !cabinet.running(), "Cabinet homed and stopped cleanly when tape finished");
        SettlerGameTests.finish(helper, settlement);
    }
}

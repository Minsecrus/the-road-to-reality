package com.trtr;

import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.control.ControlBlock;
import com.trtr.control.ControlModule;
import com.trtr.control.ProcessControllerBlockEntity;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.PressureSwitchBlock;
import com.trtr.fluid.SensorBlock;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.Notebook;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.NotebookData;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 读数只有一本账（docs/057）：设备报一次测点，手上的仪器、贴着的传感器、调节器、状态行读的是同一份。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MeasureGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "measure-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** 拿着仪器点一下，返回笔记本上记下的那一条。 */
    private static NotebookData.Reading point(GameTestHelper helper, FakePlayer player, ItemStack instrument, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, instrument);
        BlockPos at = helper.absolutePos(pos);
        instrument.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
        return Notebook.of(player).readings().getFirst();
    }

    private static double truth(GameTestHelper helper, BlockPos pos, Quantity quantity) {
        return Measures.truth(helper.getLevel(), helper.absolutePos(pos), quantity, null);
    }

    private static int signal(GameTestHelper helper, BlockPos pos, BlockState sensor) {
        return ((SensorBlock) sensor.getBlock()).read(helper.getLevel(), helper.absolutePos(pos), sensor);
    }

    private static void power(ProcessControllerBlockEntity controller) {
        controller.settled(new ElectricSettlement.Result(400, 25, 0, 0, 1), 1, 1);
    }

    @GameTest(template = "empty")
    public static void everyInstrumentReadsTheSameBoilerVesselAndKiln(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // A boiler with a float, a Bourdon tube and a controller on it: water and steam reach the age of automation.
        BlockPos boilerPos = new BlockPos(4, 1, 4);
        helper.setBlock(boilerPos, IronworksModule.IRON_BOILER.get());
        BoilerBlockEntity boiler = helper.getBlockEntity(boilerPos);
        boiler.boiler().restore(0.5 * com.trtr.process.SteamRules.WATER_CAPACITY_MB, 0.6 * boiler.boiler().drumJoules(), 0, 0, 0, false, true, false, 0);
        double kpa = Quantity.ATM_KPA * boiler.boiler().gaugeAtm();
        helper.assertTrue(Math.abs(truth(helper, boilerPos, Quantity.PRESSURE) - kpa) < 1e-9 && truth(helper, boilerPos, Quantity.LEVEL) == 50, "The boiler reports its water and its steam");
        BlockPos on = boilerPos.above();
        BlockState floating = FluidModule.FLOAT_SWITCH.get().defaultBlockState().setValue(SensorBlock.FACING, Direction.DOWN);
        BlockState tube = FluidModule.PRESSURE_SWITCH.get().defaultBlockState().setValue(SensorBlock.FACING, Direction.DOWN);
        helper.assertTrue(signal(helper, on, floating) == 8, "Half full: " + signal(helper, on, floating));
        int soft = signal(helper, on, tube), stiff = signal(helper, on, tube.setValue(PressureSwitchBlock.RANGE, 1));
        helper.assertTrue(soft == 15 && stiff > 3 && stiff < 6, "Three atmospheres bend the gas holder's tube to the stop and a stiffer one a third of the way: " + soft + ", " + stiff);

        BlockPos cabinet = boilerPos.east();
        Direction back = Direction.fromDelta(helper.absolutePos(boilerPos).getX() - helper.absolutePos(cabinet).getX(), 0,
                helper.absolutePos(boilerPos).getZ() - helper.absolutePos(cabinet).getZ());
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(cabinet), ControlModule.PROCESS_CONTROLLER.get().defaultBlockState().setValue(ControlBlock.FACING, back.getOpposite()));
        ProcessControllerBlockEntity controller = helper.getBlockEntity(cabinet);
        controller.pickMeasure();
        helper.assertTrue(controller.quantity() == Quantity.LEVEL, "It takes up the boiler's water by itself");
        for (int second = 0; second < 10; second++) power(controller);
        helper.assertTrue(Math.abs(controller.reading() - 50) < 1, "and reads it: " + controller.reading());

        // The line is cut: the pen lifts, it does not fall to zero. The paper survives a save.
        helper.setBlock(boilerPos, Blocks.AIR);
        for (int second = 0; second < 5; second++) power(controller);
        byte[] paper = controller.trend();
        helper.assertTrue(Double.isNaN(controller.reading()) && paper[paper.length - 1] == ProcessControllerBlockEntity.BLANK && paper[paper.length - 7] == 50,
                "Nothing there to read: a gap on the paper after " + paper[paper.length - 7]);
        CompoundTag saved = controller.saveWithFullMetadata(helper.getLevel().registryAccess());
        ProcessControllerBlockEntity loaded = (ProcessControllerBlockEntity) BlockEntity.loadStatic(controller.getBlockPos(), controller.getBlockState(), saved, helper.getLevel().registryAccess());
        helper.assertTrue(java.util.Arrays.equals(loaded.trend(), paper) && loaded.quantity() == Quantity.LEVEL, "The strip is kept with the cabinet");

        // Hot brine: one vessel, four instruments. The notebook has when and where.
        BlockPos vat = new BlockPos(1, 1, 1);
        helper.setBlock(vat, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vessel = helper.getBlockEntity(vat);
        vessel.setSolution(Solution.of(1000, FluidSubstances.SULFURIC_ACID, 3).atTemperature(341));
        ItemStack crude = new ItemStack(KnowledgeModule.MERCURY_THERMOMETER.get());
        crude.set(KnowledgeModule.INSTRUMENT_QUALITY.get(), "crude");
        crude.set(KnowledgeModule.INSTRUMENT_ZERO.get(), 20.0);
        NotebookData.Reading off = point(helper, player, crude, vat);
        helper.assertTrue(Double.parseDouble(off.args().getFirst()) > 350, "Out of the box it reads high: " + off.args());
        BlockPos ice = new BlockPos(1, 1, 6);
        helper.setBlock(ice, Blocks.PACKED_ICE);
        helper.assertTrue(point(helper, player, crude, ice).key().endsWith("calibrating"), "Melting ice shows it up");
        double sum = 0;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 40; i++) {
            NotebookData.Reading reading = point(helper, player, crude, vat);
            sum += Double.parseDouble(reading.args().getFirst());
            seen.add(reading.args().getFirst());
        }
        helper.assertTrue(seen.size() > 1 && Math.abs(sum / 40 - 341) < 10, // the one look at the ice was itself a crude reading
                "Set right it still scatters, about the truth: " + seen + ", mean " + sum / 40);
        NotebookData.Reading last = Notebook.of(player).readings().getFirst();
        BlockPos where = helper.absolutePos(vat);
        helper.assertTrue(last.stamp().known() && last.stamp().x() == where.getX() && last.stamp().z() == where.getZ() && last.stamp().subject().startsWith("block.trtr."),
                "Noted with time and place: " + last.stamp());
        NotebookData.Reading density = point(helper, player, new ItemStack(KnowledgeModule.HYDROMETER.get()), vat);
        helper.assertTrue(Math.abs(Double.parseDouble(density.args().getFirst()) - vessel.solution().density()) < 0.05, "The hydrometer in the same vat: " + density.args());
        helper.assertTrue(signal(helper, vat.above(), FluidModule.HYDROMETER_SWITCH.get().defaultBlockState().setValue(SensorBlock.FACING, Direction.DOWN))
                == Math.round(15 * (vessel.solution().density() - 1)), "And the switch on it");

        // A tube let in at the bottom feels the weight of what stands over it; at the top there is nothing to feel.
        double head = Measures.truth(helper.getLevel(), where, Quantity.PRESSURE, Direction.DOWN);
        helper.assertTrue(Math.abs(head - 9.80665 * vessel.solution().density() * truth(helper, vat, Quantity.LEVEL) / 100) < 1e-6
                && Double.isNaN(Measures.truth(helper.getLevel(), where, Quantity.PRESSURE, Direction.UP)), "Pressure at the foot of the vat: " + head);

        // No instrument, no number: the eye and the hand only. With the pyrometer in the bag the number is the pyrometer's.
        BlockPos hearth = new BlockPos(7, 1, 1);
        helper.setBlock(hearth, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(hearth);
        kiln.furnace().startAt(1287);
        player.getInventory().clearContent();
        String bare = Senses.askedBy(player, kiln::status).getString() + Senses.askedBy(player, vessel::status).getString();
        player.getInventory().add(new ItemStack(KnowledgeModule.PYROMETER.get()));
        String told = Senses.askedBy(player, () -> Senses.heat(kiln, kiln.temperature())).getString();
        helper.assertTrue(!bare.contains("1287") && !bare.contains(" K") && !bare.contains("341"), "Nothing but what can be seen: " + bare);
        helper.assertTrue(told.matches(".*1[23]\\d[05] K.*"), "The pyrometer's five-degree scale: " + told);
        helper.succeed();
    }
}

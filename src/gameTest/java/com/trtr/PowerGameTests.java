package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.GearboxBlock;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.PoweredBellowsBlockEntity;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.power.PulleyBlock;
import com.trtr.power.PulleyBlockEntity;
import com.trtr.power.ShaftBlock;
import com.trtr.power.SourceBlockEntity;
import com.trtr.power.TransmissionBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 动力模块接线测试（docs/018 机械动力）。数值规则由 JUnit 覆盖（NetworkGraphTest、PowerSettlementTest、
 * MechanicalPowerTest），这里验证方块、网络与规则的连接。用 MechanicalNetwork.settle 直接推进一秒，不等真实时间；
 * 服务器自己的每秒结算可能在测试中途多推一步，所以对累计量的断言都留出这一步的余地。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PowerGameTests {
    private static final BlockPos WHEEL = new BlockPos(1, 1, 1);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "power-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** Use the main-hand item (or an empty hand) on the block at pos, the way a click would. */
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    /** Place a block and make its node join the network at once (onLoad would only come next tick). */
    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            helper.assertTrue(mechanical.ensureJoined(), "Node joins its network at " + pos);
        }
        return (T) entity;
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        return place(helper, pos, block.defaultBlockState());
    }

    private static BlockState shaft(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(ShaftBlock.AXIS, axis);
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(MachineBlock.FACING, facing);
    }

    /**
     * An overshot wheel at WHEEL with its axle along Z: `head` blocks tall, fed by a row of `sources` water
     * sources running east from the top. 400 W per block of head at 8 sources, at 30 turns a minute. Returns the water positions.
     */
    private static List<BlockPos> wheel(GameTestHelper helper, BlockPos base, int head, int sources) {
        for (int i = 0; i < head; i++) {
            place(helper, base.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState()
                    .setValue(WheelBlock.AXIS, Direction.Axis.Z));
        }
        List<BlockPos> water = new ArrayList<>();
        for (int i = 0; i < sources; i++) {
            BlockPos pos = base.above(head).east(i);
            helper.setBlock(pos, Blocks.WATER);
            water.add(pos);
        }
        return water;
    }

    /** Take the water away again before it starts to flow over the neighbouring tests. */
    private static void drain(GameTestHelper helper, List<BlockPos> water) {
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
    }

    /** Run the network at pos for some seconds and return what the part there did in the last one. */
    private static PowerSettlement.Result settle(GameTestHelper helper, BlockPos pos, int seconds) {
        return MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pos), seconds);
    }

    private static int networkSize(GameTestHelper helper, BlockPos pos) {
        MechanicalBlockEntity entity = (MechanicalBlockEntity) helper.getBlockEntity(pos);
        return entity.networkComponent().size();
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 1e-6;
    }

    private static ProcessorBlockEntity stamps(GameTestHelper helper, BlockPos pos) {
        ProcessorBlockEntity stamps = place(helper, pos, PowerModule.STAMP_MILL.get());
        helper.assertTrue(stamps.insert(Compositions.with(TRTRItems.MALACHITE_CHUNK.get(),
                com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.MALACHITE, 4)).copyWithCount(32)) == 32, "Ore under the stamps");
        return stamps;
    }

    private static PoweredBellowsBlockEntity bellows(GameTestHelper helper, BlockPos pos, Direction facing) {
        helper.setBlock(pos.relative(facing), TRTRBlocks.CRUCIBLE_FURNACE.get());
        return place(helper, pos, facing(PowerModule.POWERED_BELLOWS.get(), facing));
    }

    @GameTest(template = "empty")
    public static void overshotWheelDrivesBellowsThroughAShaftLine(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, WHEEL, 2, 8);
        place(helper, new BlockPos(1, 1, 2), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        MechanicalBlockEntity shaft = place(helper, new BlockPos(1, 1, 3), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        place(helper, new BlockPos(1, 1, 4), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos bellowsPos = new BlockPos(2, 1, 4);
        PoweredBellowsBlockEntity bellows = place(helper, bellowsPos, facing(PowerModule.POWERED_BELLOWS.get(), Direction.EAST));
        helper.assertTrue(bellows.demandWatts() == 0, "Bellows with nothing to blow at take no power");
        helper.setBlock(new BlockPos(3, 1, 4), TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(new BlockPos(3, 1, 4));
        helper.assertTrue(networkSize(helper, WHEEL) == 6, "Two wheel blocks, two shafts, camshaft and bellows are one network");

        PowerSettlement.Result result = settle(helper, bellowsPos, 15);
        SourceBlockEntity lower = (SourceBlockEntity) helper.getBlockEntity(WHEEL);
        SourceBlockEntity upper = (SourceBlockEntity) helper.getBlockEntity(WHEEL.above());
        helper.assertTrue(near(lower.supplyWatts() + upper.supplyWatts(), 800), "Two blocks of head at full flow give 800 W at their best speed");
        helper.assertTrue(result.ratio() > 1 && shaft.speed() == bellows.speed() && shaft.speed() == lower.speed(), "One shaft, one speed: " + result);
        helper.assertTrue(near(result.line().sourceWatts(), lower.lastResult().watts() + upper.lastResult().watts())
                && result.line().sourceWatts() >= result.watts() + result.line().lossWatts() - 1e-3, "The wheel does no more work than is used up: " + result);
        helper.assertTrue(bellows.strokes() >= 3 && furnace.blastSeconds() > 0, "A stroke every few seconds blows into the furnace: " + bellows.strokes());
        BlockPos at = shaft.getBlockPos();
        helper.assertTrue(near(Measures.truth(helper.getLevel(), at, Quantity.SPEED, null), Shafting.toRpm(shaft.speed())) && near(
                Measures.truth(helper.getLevel(), at, Quantity.TORQUE, null) * shaft.speed(), Measures.truth(helper.getLevel(), at, Quantity.POWER, null)),
                "An instrument finds speed, torque and power");
        FakePlayer player = player(helper);
        String seen = Senses.askedBy(player, shaft::status).getString();
        player.getInventory().add(new ItemStack(KnowledgeModule.DYNAMOMETER.get()));
        String read = Senses.askedBy(player, shaft::status).getString();
        helper.assertTrue(!seen.contains("r/min") && read.contains(" r/min") && read.contains(" W"), "The eye counts turns, the dynamometer gives the numbers: " + seen + " / " + read);

        // Half the upstream water: half the flow, half the power; the light work still goes on, slower.
        for (int i = 4; i < 8; i++) helper.setBlock(water.get(i), Blocks.AIR);
        lower.recheckWater();
        upper.recheckWater();
        double full = shaft.speed();
        settle(helper, bellowsPos, 10);
        helper.assertTrue(near(lower.supplyWatts() + upper.supplyWatts(), 400) && shaft.speed() < full && shaft.speed() > 0, "Four sources upstream halve the output");
        // No water on the wheel: it runs down and stops.
        drain(helper, water);
        lower.recheckWater();
        upper.recheckWater();
        PowerSettlement.Result dry = settle(helper, bellowsPos, 20);
        helper.assertTrue(dry.speed() == 0 && !dry.stalled() && shaft.speed() == 0, "A dry wheel stands still: " + dry);
        int strokes = bellows.strokes();
        settle(helper, bellowsPos, 10);
        helper.assertTrue(bellows.strokes() == strokes, "and so do the bellows");
        helper.succeed();
    }

    /** A man at a crank cannot lift a row of stamps; geared down he can, slower. */
    @GameTest(template = "empty")
    public static void gearsLetAWeakArmMoveAHeavyMachine(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos crankPos = new BlockPos(3, 1, 1);
        BlockPos gearsPos = new BlockPos(3, 1, 2);
        SourceBlockEntity crank = place(helper, crankPos, PowerModule.HAND_CRANK.get());
        TransmissionBlockEntity gears = place(helper, gearsPos, PowerModule.GEARBOX.get().defaultBlockState().setValue(GearboxBlock.AXIS, Direction.Axis.X));
        place(helper, new BlockPos(4, 1, 2), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.X));
        ProcessorBlockEntity first = stamps(helper, new BlockPos(4, 1, 3));

        helper.assertTrue(settle(helper, crankPos, 1).push() == 0, "Nobody at the crank");
        float before = player.getFoodData().getExhaustionLevel();
        use(helper, player, crankPos, ItemStack.EMPTY);
        helper.assertTrue(player.getFoodData().getExhaustionLevel() > before, "Cranking costs hunger");
        PowerSettlement.Result stuck = settle(helper, crankPos, 1);
        helper.assertTrue(stuck.stalled() && first.speed() == 0, "Straight on the stamps the crank will not turn: " + stuck);

        player.setShiftKeyDown(true);
        for (int i = 0; i < 3; i++) use(helper, player, gearsPos, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        helper.assertTrue(helper.getBlockState(gearsPos).getValue(GearboxBlock.RATIO) == 4, "Three bigger wheels later it is four to one");
        PowerSettlement.Result turning = settle(helper, crankPos, 40);
        helper.assertTrue(turning.speed() > 0 && near(crank.speed(), 4 * first.speed()) && first.output().getCount() >= 1, "Geared down the stamps go, four times slower: " + turning);
        double slow = Measures.truth(helper.getLevel(), helper.absolutePos(gearsPos), Quantity.SPEED, Direction.EAST);
        helper.assertTrue(near(Measures.truth(helper.getLevel(), helper.absolutePos(gearsPos), Quantity.SPEED, Direction.NORTH), 4 * slow), "Each face of the box is read for itself: " + slow);
        helper.assertTrue(first.lastResult().torque() > 2 * turning.torque() && first.lastResult().watts() < turning.watts(), "more torque, no more power");

        ProcessorBlockEntity second = stamps(helper, new BlockPos(4, 2, 2));
        CompoundTag saved = gears.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(near(saved.getDouble("shaft_speed"), gears.speed()), "How fast a shaft turns is saved with it");
        com.trtr.power.FlywheelBlockEntity flywheel = place(helper, new BlockPos(6, 1, 6), shaft(PowerModule.FLYWHEEL.get(), Direction.Axis.Z));
        CompoundTag old = new CompoundTag();
        old.putDouble("stored", 12_000);
        flywheel.loadWithComponents(old, helper.getLevel().registryAccess());
        helper.assertTrue(near(flywheel.joules(), 12_000), "A flywheel from before shafts had a speed keeps its twelve kilojoules: " + flywheel.joules());
        PowerSettlement.Result heavy = settle(helper, crankPos, 20);
        helper.assertTrue(second.networkComponent() == first.networkComponent() && heavy.speed() < turning.speed(), "A second row makes it harder: " + heavy);
        helper.succeed();
    }

    /** Parallel shafts joined by a belt: hung, slackened, shifted on its cones; jammed behind, it slips, smokes and burns, and the front shaft runs on. */
    @GameTest(template = "empty")
    public static void aBeltCarriesShiftsSlipsAndBurns(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<BlockPos> water = wheel(helper, WHEEL, 4, 8);
        BlockPos nearPos = new BlockPos(1, 1, 2);
        BlockPos farPos = new BlockPos(5, 1, 2);
        PulleyBlockEntity near = place(helper, nearPos, shaft(PowerModule.PULLEY.get(), Direction.Axis.Z));
        PulleyBlockEntity far = place(helper, farPos, shaft(PowerModule.PULLEY.get(), Direction.Axis.Z));
        place(helper, new BlockPos(5, 1, 3), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos bellowsPos = new BlockPos(6, 1, 3);
        PoweredBellowsBlockEntity bellows = bellows(helper, bellowsPos, Direction.EAST);
        helper.assertTrue(settle(helper, bellowsPos, 2).speed() == 0, "Parallel shafts are not connected by themselves");

        ItemStack belts = new ItemStack(PowerModule.DRIVE_BELT.get(), 2);
        use(helper, player, nearPos, belts);
        helper.assertTrue(belts.getCount() == 1 && helper.absolutePos(farPos).equals(near.partner())
                && helper.absolutePos(nearPos).equals(far.partner()), "A belt joins the two pulleys and is used up");
        helper.assertTrue(networkSize(helper, bellowsPos) == 8, "Four wheels, two pulleys, camshaft and bellows are one network");
        settle(helper, bellowsPos, 20);
        helper.assertTrue(far.speed() < near.speed() && far.speed() > 0.98 * near.speed(), "It creeps a little: " + near.speed() + " against " + far.speed());
        use(helper, player, nearPos, belts);
        helper.assertTrue(belts.getCount() == 1, "One belt per pulley");

        use(helper, player, nearPos, ItemStack.EMPTY);
        helper.assertTrue(!helper.getBlockState(nearPos).getValue(PulleyBlock.ENGAGED) && networkSize(helper, bellowsPos) == 3,
                "The lever slackens the belt and cuts the far side off");
        player.setShiftKeyDown(true);
        for (int i = 0; i < 2; i++) use(helper, player, nearPos, ItemStack.EMPTY); // from the middle step past the smallest to the largest
        player.setShiftKeyDown(false);
        helper.assertTrue(near.step() == 0 && far.step() == 2, "Shifted to the big step here and the small one there");
        use(helper, player, nearPos, ItemStack.EMPTY);
        settle(helper, bellowsPos, 20);
        helper.assertTrue(far.speed() > 1.9 * near.speed() && far.speed() < 2 * near.speed(), "Now the far shaft turns nearly twice as fast: " + far.speed() + " / " + near.speed());

        // A crusher full of ore on the far shaft is more than the small step can pull: the belt slips, the near shaft does not stop.
        DressingMachineBlockEntity crusher = place(helper, new BlockPos(5, 1, 4), facing(DressingModule.JAW_CRUSHER.get(), Direction.NORTH));
        helper.assertTrue(crusher.insert(Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.MALACHITE, 4)).copyWithCount(8)) > 0, "Ore in the crusher");
        helper.assertTrue(crusher.demandWatts() >= 1500, "The crusher has work");
        settle(helper, bellowsPos, 20);
        helper.assertTrue(far.speed() == 0 && bellows.speed() == 0 && far.lastResult().stalled(), "Everything behind the belt stands: " + far.lastResult());
        helper.assertTrue(near.speed() > 0 && near.beltKelvin() > com.trtr.fluid.Atmosphere.ambientK(helper.getLevel(), helper.absolutePos(nearPos)) + 1,
                "The wheel turns on and the belt rubs itself warm: " + near.beltKelvin());

        // A quick shaft would burn it: ten kilowatts of rubbing for a few minutes.
        int seconds = 0;
        while (near.partner() != null && seconds++ < 1200) {
            near.beltRan(5, 20_000, true);
            if (near.beltKelvin() > Shafting.BELT_BURNS_K) settle(helper, nearPos, 1);
        }
        helper.assertTrue(near.partner() == null && far.partner() == null && seconds > 30, "Scorched through, the belt is gone after " + seconds + " s");

        helper.setBlock(farPos, Blocks.AIR);
        helper.assertTrue(helper.getEntities(net.minecraft.world.entity.EntityType.ITEM).stream().noneMatch(item -> item.getItem().is(PowerModule.DRIVE_BELT.get())), "and leaves nothing to pick up");
        drain(helper, water);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void removingAShaftSplitsTheNetwork(GameTestHelper helper) {
        for (int x = 1; x <= 5; x++) {
            place(helper, new BlockPos(x, 1, 1), shaft(x % 2 == 0 ? PowerModule.IRON_SHAFT.get() : PowerModule.WOODEN_SHAFT.get(), Direction.Axis.X));
        }
        place(helper, new BlockPos(6, 1, 1), PowerModule.GEARBOX.get());
        place(helper, new BlockPos(6, 2, 1), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Y));
        place(helper, new BlockPos(5, 1, 2), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.X));
        BlockPos left = new BlockPos(1, 1, 1);
        BlockPos right = new BlockPos(6, 1, 1);
        MechanicalBlockEntity leftEnd = (MechanicalBlockEntity) helper.getBlockEntity(left);
        MechanicalBlockEntity rightEnd = (MechanicalBlockEntity) helper.getBlockEntity(right);
        helper.assertTrue(networkSize(helper, left) == 7 && leftEnd.networkComponent() == rightEnd.networkComponent(),
                "Shafts in line, the gearbox and the shaft on top of it are one network");
        helper.assertTrue(networkSize(helper, new BlockPos(5, 1, 2)) == 1, "A shaft lying alongside is not connected");

        helper.setBlock(new BlockPos(3, 1, 1), Blocks.AIR);
        helper.assertTrue(networkSize(helper, left) == 2 && networkSize(helper, right) == 4
                && leftEnd.networkComponent() != rightEnd.networkComponent(), "Removing a shaft splits the network");

        place(helper, new BlockPos(3, 1, 1), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        helper.assertTrue(networkSize(helper, left) == 2, "A shaft set crosswise does not close the gap");
        helper.setBlock(new BlockPos(3, 1, 1), Blocks.AIR);
        place(helper, new BlockPos(3, 1, 1), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.X));
        helper.assertTrue(networkSize(helper, left) == 7 && leftEnd.networkComponent() == rightEnd.networkComponent(),
                "Put back in line, the network is whole again");
        helper.succeed();
    }
}

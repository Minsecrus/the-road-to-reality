package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.network.PowerSettlement;
import com.trtr.power.BarrelBlock;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.power.ClutchBlock;
import com.trtr.power.FlywheelBlockEntity;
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
import com.trtr.power.TripHammerBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.power.WinchBlockEntity;
import com.trtr.power.WoodworkingBenchBlockEntity;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Ores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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
     * sources running east from the top. 400 W per block of head at 8 sources. Returns the water positions.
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

    private static PowerSettlement.Result settle(GameTestHelper helper, BlockPos pos) {
        return MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
    }

    private static int networkSize(GameTestHelper helper, BlockPos pos) {
        MechanicalBlockEntity entity = (MechanicalBlockEntity) helper.getBlockEntity(pos);
        return entity.networkComponent().size();
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) < 1e-6;
    }

    @GameTest(template = "empty")
    public static void overshotWheelDrivesBellowsThroughAShaftLine(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, WHEEL, 2, 8);
        place(helper, new BlockPos(1, 1, 2), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        place(helper, new BlockPos(1, 1, 3), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        place(helper, new BlockPos(1, 1, 4), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos bellowsPos = new BlockPos(2, 1, 4);
        PoweredBellowsBlockEntity bellows = place(helper, bellowsPos, facing(PowerModule.POWERED_BELLOWS.get(), Direction.EAST));
        helper.assertTrue(bellows.demandWatts() == 0, "Bellows with nothing to blow at take no power");
        helper.setBlock(new BlockPos(3, 1, 4), TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(new BlockPos(3, 1, 4));
        helper.assertTrue(networkSize(helper, WHEEL) == 6, "Two wheel blocks, two shafts, camshaft and bellows are one network");

        PowerSettlement.Result result = settle(helper, bellowsPos);
        helper.assertTrue(near(result.supply(), 800), "Two blocks of head at full flow give 800 W, got " + result.supply());
        helper.assertTrue(near(result.ratedDemand(), MechanicalPower.BELLOWS_WATTS), "Bellows ask for 150 W");
        helper.assertTrue(near(result.grossDemand(), 150 / Math.pow(0.99, 3)),
                "Two shafts and a camshaft each lose 1 %, got " + result.grossDemand());
        helper.assertTrue(result.ratio() == 1.0 && bellows.ratio() == 1.0, "Ample power runs at rated speed");
        helper.assertTrue(bellows.strokes() >= 1 && furnace.blastSeconds() > 0, "The first stroke blows into the furnace");
        for (int i = 0; i < 5; i++) settle(helper, bellowsPos);
        helper.assertTrue(bellows.strokes() >= 2, "At full speed a stroke comes every five seconds");

        // Half the upstream water: half the flow, half the power.
        for (int i = 4; i < 8; i++) helper.setBlock(water.get(i), Blocks.AIR);
        SourceBlockEntity lower = (SourceBlockEntity) helper.getBlockEntity(WHEEL);
        SourceBlockEntity upper = (SourceBlockEntity) helper.getBlockEntity(WHEEL.above());
        lower.recheckWater();
        upper.recheckWater();
        helper.assertTrue(near(settle(helper, bellowsPos).supply(), 400), "Four sources upstream halve the output");
        // No water on the wheel: everything stops.
        drain(helper, water);
        lower.recheckWater();
        upper.recheckWater();
        PowerSettlement.Result dry = settle(helper, bellowsPos);
        helper.assertTrue(dry.supply() == 0 && bellows.ratio() == 0, "A dry wheel gives nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void overloadSlowsEverythingAndBelowThirtyPercentStops(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos crankPos = new BlockPos(3, 1, 1);
        SourceBlockEntity crank = place(helper, crankPos, PowerModule.HAND_CRANK.get());
        place(helper, new BlockPos(3, 1, 2), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        PoweredBellowsBlockEntity first = place(helper, new BlockPos(4, 1, 2), facing(PowerModule.POWERED_BELLOWS.get(), Direction.EAST));
        helper.setBlock(new BlockPos(5, 1, 2), TRTRBlocks.CRUCIBLE_FURNACE.get());

        helper.assertTrue(settle(helper, crankPos).supply() == 0, "Nobody at the crank: no power");
        float before = player.getFoodData().getExhaustionLevel();
        use(helper, player, crankPos, ItemStack.EMPTY);
        helper.assertTrue(player.getFoodData().getExhaustionLevel() > before, "Cranking costs hunger");
        PowerSettlement.Result slowed = settle(helper, crankPos);
        helper.assertTrue(near(slowed.supply(), MechanicalPower.CRANK_WATTS), "A crank gives 75 W while it is turned");
        helper.assertTrue(near(slowed.ratio(), 75 / (150 / 0.99)) && near(first.ratio(), slowed.ratio()),
                "75 W against 150 W runs at half speed, got " + slowed.ratio());
        helper.assertTrue(first.strokes() >= 1, "Half speed still works");
        helper.assertTrue(near(crank.ratio(), slowed.ratio()), "The ratio is written back to every endpoint");

        PoweredBellowsBlockEntity second = place(helper, new BlockPos(2, 1, 2), facing(PowerModule.POWERED_BELLOWS.get(), Direction.WEST));
        helper.setBlock(new BlockPos(1, 1, 2), TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(new BlockPos(1, 1, 2));
        use(helper, player, crankPos, ItemStack.EMPTY);
        PowerSettlement.Result stopped = settle(helper, crankPos);
        helper.assertTrue(near(stopped.ratedDemand(), 300) && stopped.ratio() == 0,
                "75 W against 300 W is 25 %: below 30 % everything stops, got " + stopped.ratio());
        helper.assertTrue(first.ratio() == 0 && second.ratio() == 0, "Both bellows stand still");
        helper.assertTrue(second.strokes() == 0 && furnace.blastSeconds() == 0, "A stalled network does no work");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void redstoneClutchDisconnectsAndReconnects(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, WHEEL, 1, 8);
        BlockPos clutchPos = new BlockPos(1, 1, 2);
        place(helper, clutchPos, shaft(PowerModule.CLUTCH.get(), Direction.Axis.Z));
        place(helper, new BlockPos(1, 1, 3), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos bellowsPos = new BlockPos(2, 1, 3);
        PoweredBellowsBlockEntity bellows = place(helper, bellowsPos, facing(PowerModule.POWERED_BELLOWS.get(), Direction.EAST));
        helper.setBlock(new BlockPos(3, 1, 3), TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.assertTrue(networkSize(helper, bellowsPos) == 4 && settle(helper, bellowsPos).ratio() == 1.0,
                "Engaged clutch passes the wheel's power on");

        helper.setBlock(new BlockPos(0, 1, 2), Blocks.REDSTONE_BLOCK);
        helper.assertTrue(helper.getBlockState(clutchPos).getValue(ClutchBlock.POWERED), "A redstone signal opens the clutch");
        helper.assertTrue(networkSize(helper, bellowsPos) == 2 && networkSize(helper, WHEEL) == 1 && networkSize(helper, clutchPos) == 1,
                "An open clutch cuts the network in two");
        PowerSettlement.Result cut = settle(helper, bellowsPos);
        helper.assertTrue(cut.supply() == 0 && bellows.ratio() == 0, "Nothing reaches the bellows through an open clutch");

        helper.setBlock(new BlockPos(0, 1, 2), Blocks.AIR);
        helper.assertTrue(!helper.getBlockState(clutchPos).getValue(ClutchBlock.POWERED) && networkSize(helper, bellowsPos) == 4,
                "Without the signal the clutch closes again");
        helper.assertTrue(settle(helper, bellowsPos).ratio() == 1.0, "And the bellows run");
        drain(helper, water);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beltLinksParallelShaftsAndItsLeverReleasesIt(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<BlockPos> water = wheel(helper, WHEEL, 1, 8);
        BlockPos nearPos = new BlockPos(1, 1, 2);
        BlockPos farPos = new BlockPos(5, 1, 2);
        PulleyBlockEntity near = place(helper, nearPos, shaft(PowerModule.PULLEY.get(), Direction.Axis.Z));
        PulleyBlockEntity far = place(helper, farPos, shaft(PowerModule.PULLEY.get(), Direction.Axis.Z));
        place(helper, new BlockPos(5, 1, 3), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos bellowsPos = new BlockPos(6, 1, 3);
        PoweredBellowsBlockEntity bellows = place(helper, bellowsPos, facing(PowerModule.POWERED_BELLOWS.get(), Direction.EAST));
        helper.setBlock(new BlockPos(7, 1, 3), TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.assertTrue(settle(helper, bellowsPos).supply() == 0, "Parallel shafts are not connected by themselves");

        ItemStack belts = new ItemStack(PowerModule.DRIVE_BELT.get(), 2);
        use(helper, player, nearPos, belts);
        helper.assertTrue(belts.getCount() == 1 && helper.absolutePos(farPos).equals(near.partner())
                && helper.absolutePos(nearPos).equals(far.partner()), "A belt joins the two pulleys and is used up");
        helper.assertTrue(networkSize(helper, bellowsPos) == 5, "Wheel, two pulleys, camshaft and bellows are one network");
        PowerSettlement.Result result = settle(helper, bellowsPos);
        helper.assertTrue(near(result.grossDemand(), 150 / (0.95 * 0.99)) && result.ratio() == 1.0,
                "The belt costs 5 % and the camshaft 1 %, got " + result.grossDemand());
        use(helper, player, nearPos, belts);
        helper.assertTrue(belts.getCount() == 1, "One belt per pulley");

        use(helper, player, nearPos, ItemStack.EMPTY);
        helper.assertTrue(!helper.getBlockState(nearPos).getValue(PulleyBlock.ENGAGED) && networkSize(helper, bellowsPos) == 3,
                "The lever slackens the belt and cuts the far side off");
        helper.assertTrue(settle(helper, bellowsPos).supply() == 0 && bellows.ratio() == 0, "A slack belt carries nothing");
        use(helper, player, nearPos, ItemStack.EMPTY);
        helper.assertTrue(networkSize(helper, bellowsPos) == 5 && settle(helper, bellowsPos).ratio() == 1.0,
                "Tightened, it carries power again");

        helper.setBlock(farPos, Blocks.AIR);
        helper.assertTrue(near.partner() == null && networkSize(helper, nearPos) == 2, "Breaking one pulley takes the belt off");
        helper.assertItemEntityPresent(PowerModule.DRIVE_BELT.get(), farPos, 2);
        drain(helper, water);
        helper.succeed();
    }

    private static List<ItemEntity> itemsAt(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(pos)).inflate(0.5));
    }

    private static int count(List<ItemEntity> entities, Item item) {
        return entities.stream().filter(entity -> entity.getItem().is(item)).mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    @GameTest(template = "empty")
    public static void tripHammerCrushesOreKeepingItsComposition(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, WHEEL, 1, 8);
        place(helper, new BlockPos(1, 1, 2), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        BlockPos hammerPos = new BlockPos(2, 1, 2);
        helper.setBlock(hammerPos.below(), Blocks.STONE);
        TripHammerBlockEntity hammer = place(helper, hammerPos, facing(PowerModule.TRIP_HAMMER.get(), Direction.NORTH));
        place(helper, new BlockPos(1, 1, 3), shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        TripHammerBlockEntity offCam = place(helper, new BlockPos(2, 1, 3), facing(PowerModule.TRIP_HAMMER.get(), Direction.NORTH));
        helper.assertTrue(networkSize(helper, hammerPos) == 4 && networkSize(helper, new BlockPos(2, 1, 3)) == 1,
                "A hammer works off a camshaft, not off a plain shaft");
        helper.assertTrue(settle(helper, hammerPos).ratedDemand() == 0 && hammer.blows() == 0, "With nothing under it the hammer idles");

        Mixture rich = Ores.malachite(Ores.Grade.RICH);
        ItemStack chunks = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), rich);
        chunks.setCount(3);
        hammer.placeOre(chunks);
        PowerSettlement.Result result = settle(helper, hammerPos);
        helper.assertTrue(near(result.ratedDemand(), MechanicalPower.TRIP_HAMMER_WATTS) && result.ratio() == 1.0,
                "Ore under the head: the hammer asks for 300 W and gets it");
        settle(helper, hammerPos);
        settle(helper, hammerPos);
        List<ItemEntity> lying = itemsAt(helper, hammerPos);
        helper.assertTrue(count(lying, TRTRItems.CRUSHED_ORE.get()) == 3 && count(lying, TRTRItems.MALACHITE_CHUNK.get()) == 0,
                "Three blows, three chunks crushed, none lost and none made from nothing");
        for (ItemEntity entity : lying) {
            helper.assertTrue(Composition.of(rich).equals(entity.getItem().get(TRTRComponents.COMPOSITION.get())),
                    "Crushed ore keeps the composition of its chunk");
        }
        helper.assertTrue(hammer.blows() == 3 && offCam.blows() == 0, "One blow a second at full speed");
        helper.assertTrue(settle(helper, hammerPos).ratedDemand() == 0 && hammer.blows() == 3, "Done: it idles again");
        lying.forEach(ItemEntity::discard);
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

    @GameTest(template = "empty")
    public static void sawYieldsSixPlanksPerLog(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<BlockPos> water = wheel(helper, WHEEL, 1, 8);
        BlockPos sawPos = new BlockPos(1, 1, 2);
        ProcessorBlockEntity saw = place(helper, sawPos, facing(PowerModule.SAW.get(), Direction.NORTH));
        helper.assertTrue(settle(helper, sawPos).ratedDemand() == 0, "An empty saw idles");
        ItemStack logs = new ItemStack(Items.OAK_LOG, 2);
        use(helper, player, sawPos, logs);
        helper.assertTrue(logs.isEmpty() && saw.input().getCount() == 2, "Logs go in by hand");
        ItemStack stone = new ItemStack(Items.COBBLESTONE);
        use(helper, player, sawPos, stone);
        helper.assertTrue(stone.getCount() == 1, "The saw takes only logs");

        PowerSettlement.Result result = settle(helper, sawPos);
        helper.assertTrue(near(result.ratedDemand(), MechanicalPower.SAW_WATTS) && result.ratio() == 1.0, "The saw asks for 300 W");
        for (int i = 0; i < 5; i++) settle(helper, sawPos);
        helper.assertTrue(saw.output().is(Items.OAK_PLANKS) && saw.output().getCount() == 6 && saw.input().getCount() == 1,
                "Six seconds: one log, six planks, got " + saw.output());
        for (int i = 0; i < 6; i++) settle(helper, sawPos);
        helper.assertTrue(saw.output().getCount() == 12 && saw.input().isEmpty(), "Two logs make twelve planks, no more");
        helper.assertTrue(settle(helper, sawPos).ratedDemand() == 0, "Out of logs it idles again");
        use(helper, player, sawPos, ItemStack.EMPTY);
        helper.assertTrue(player.getInventory().countItem(Items.OAK_PLANKS) == 12 && saw.output().isEmpty(), "Planks come out by hand");
        drain(helper, water);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stampMillMillstoneAndFlywheel(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, WHEEL, 2, 8); // 800 W
        BlockPos flywheelPos = new BlockPos(1, 1, 2);
        FlywheelBlockEntity flywheel = place(helper, flywheelPos, shaft(PowerModule.FLYWHEEL.get(), Direction.Axis.Z));
        place(helper, new BlockPos(1, 1, 3), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        ProcessorBlockEntity stamps = place(helper, new BlockPos(2, 1, 3), facing(PowerModule.STAMP_MILL.get(), Direction.NORTH));
        ProcessorBlockEntity mill = place(helper, new BlockPos(1, 1, 4), facing(PowerModule.MILLSTONE.get(), Direction.NORTH));
        helper.assertTrue(networkSize(helper, WHEEL) == 6, "Stamps on the camshaft's side, millstone on its end");

        PowerSettlement.Result idle = settle(helper, WHEEL);
        helper.assertTrue(near(idle.bufferWatts(), -800) && near(flywheel.storedJoules(), 800), "With nothing to drive, the flywheel spins up");

        Mixture medium = Ores.malachite(Ores.Grade.MEDIUM);
        ItemStack chunk = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), medium);
        helper.assertTrue(stamps.insert(chunk) == 1 && mill.insert(new ItemStack(Items.BONE)) == 1, "Ore to the stamps, bone to the mill");
        helper.assertTrue(mill.insert(chunk) == 0 && stamps.insert(new ItemStack(Items.BONE)) == 0, "Each machine takes only its own feed");
        PowerSettlement.Result result = settle(helper, WHEEL);
        helper.assertTrue(near(result.ratedDemand(), MechanicalPower.STAMP_MILL_WATTS + MechanicalPower.MILLSTONE_WATTS)
                && result.ratio() == 1.0, "Stamps 400 W and millstone 300 W on an 800 W wheel");
        for (int i = 0; i < 3; i++) settle(helper, WHEEL);
        helper.assertTrue(stamps.output().is(TRTRItems.CRUSHED_ORE.get()) && stamps.output().getCount() == 1 && stamps.input().isEmpty()
                && Composition.of(medium).equals(stamps.output().get(TRTRComponents.COMPOSITION.get())),
                "Four seconds: one chunk stamped, composition kept");
        helper.assertTrue(mill.output().is(Items.BONE_MEAL) && mill.output().getCount() == 4, "Four seconds: a bone ground to four bone meal");

        // The wheel runs dry: the flywheel carries a load for a moment.
        drain(helper, water);
        ((SourceBlockEntity) helper.getBlockEntity(WHEEL)).recheckWater();
        ((SourceBlockEntity) helper.getBlockEntity(WHEEL.above())).recheckWater();
        double stored = flywheel.storedJoules();
        helper.assertTrue(stored > 300, "Surplus went into the flywheel, got " + stored);
        mill.insert(new ItemStack(Items.BONE));
        PowerSettlement.Result coasting = settle(helper, WHEEL);
        helper.assertTrue(coasting.supply() == 0 && coasting.ratio() == 1.0 && flywheel.storedJoules() < stored,
                "The flywheel alone turns the millstone at full speed while it lasts");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void chainPumpLiftsWaterAgainstItsHead(GameTestHelper helper) {
        BlockPos wheelPos = new BlockPos(1, 3, 1);
        List<BlockPos> water = wheel(helper, wheelPos, 1, 8);
        BlockPos pumpPos = new BlockPos(1, 3, 2);
        BlockPos well = new BlockPos(1, 0, 2);
        BlockPos outlet = new BlockPos(1, 3, 3);
        ChainPumpBlockEntity pump = place(helper, pumpPos, facing(PowerModule.CHAIN_PUMP.get(), Direction.SOUTH));
        helper.assertTrue(pump.head() == 0 && settle(helper, pumpPos).ratedDemand() == 0, "No water below: nothing to pump");
        helper.setBlock(well, Blocks.WATER);
        helper.assertTrue(pump.head() == 3, "Head is the distance down to the water, got " + pump.head());
        PowerSettlement.Result result = settle(helper, pumpPos);
        helper.assertTrue(near(result.ratedDemand(), 200) && result.ratio() == 1.0, "Up to 8 blocks of head take 200 W");
        helper.assertTrue(near(pump.collectedMb(), MechanicalPower.PUMP_MB_PER_SECOND), "100 mB a second at full speed");
        helper.assertTrue(helper.getBlockState(outlet).isAir(), "Not a bucketful yet");
        for (int i = 0; i < 9; i++) settle(helper, pumpPos);
        helper.assertTrue(helper.getBlockState(outlet).is(Blocks.WATER) && helper.getBlockState(well).isAir(),
                "Ten seconds move one block of water from the well to the spout");
        helper.assertTrue(pump.head() == 0, "The well is dry");
        helper.setBlock(outlet, Blocks.AIR);
        drain(helper, water);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void winchHoistsItemsOutOfAShaft(GameTestHelper helper) {
        BlockPos wheelPos = new BlockPos(1, 3, 1);
        List<BlockPos> water = wheel(helper, wheelPos, 1, 8);
        BlockPos winchPos = new BlockPos(1, 3, 2);
        WinchBlockEntity winch = place(helper, winchPos, facing(PowerModule.WINCH.get(), Direction.SOUTH));
        helper.assertTrue(winch.height() == 0 && settle(helper, winchPos).ratedDemand() == 0, "Nothing below: the winch idles");
        helper.setBlock(new BlockPos(1, 0, 2), Blocks.CHEST);
        helper.setBlock(new BlockPos(1, 3, 3), Blocks.CHEST);
        ChestBlockEntity bottom = (ChestBlockEntity) helper.getBlockEntity(new BlockPos(1, 0, 2));
        ChestBlockEntity top = (ChestBlockEntity) helper.getBlockEntity(new BlockPos(1, 3, 3));
        helper.assertTrue(winch.height() == 3 && settle(helper, winchPos).ratedDemand() == 0, "An empty container below: still idle");
        bottom.setItem(4, new ItemStack(TRTRItems.CRUSHED_ORE.get(), 3));

        PowerSettlement.Result result = settle(helper, winchPos);
        helper.assertTrue(near(result.ratedDemand(), 300) && result.ratio() == 1.0, "Up to 10 blocks take 300 W");
        settle(helper, winchPos);
        helper.assertTrue(winch.lifted() == 1 && top.countItem(TRTRItems.CRUSHED_ORE.get()) == 1, "One item every two seconds");
        for (int i = 0; i < 4; i++) settle(helper, winchPos);
        helper.assertTrue(top.countItem(TRTRItems.CRUSHED_ORE.get()) == 3 && bottom.isEmpty() && winch.lifted() == 3,
                "Everything comes up, nothing is lost or doubled");
        helper.assertTrue(settle(helper, winchPos).ratedDemand() == 0, "Shaft bottom emptied: idle again");
        drain(helper, water);
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void whimNeedsALeashedAnimalAndFodderAndWindmillNeedsOpenSky(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos whimPos = new BlockPos(4, 1, 4);
        SourceBlockEntity whim = place(helper, whimPos, PowerModule.ANIMAL_WHIM.get());
        helper.setBlock(new BlockPos(6, 0, 4), Blocks.STONE);
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(6, 1, 4));
        ItemStack wheat = new ItemStack(Items.WHEAT, 2);
        use(helper, player, whimPos, wheat);
        helper.assertTrue(wheat.getCount() == 1 && whim.fodderSeconds() == MechanicalPower.FODDER_SECONDS_PER_WHEAT, "Wheat is fodder");
        helper.assertTrue(settle(helper, whimPos).supply() == 0, "A loose cow does not turn the whim");
        cow.setLeashedTo(player, false);
        helper.assertTrue(near(settle(helper, whimPos).supply(), MechanicalPower.WHIM_WATTS), "A leashed, fed ox gives 400 W");
        helper.assertTrue(whim.fodderSeconds() < MechanicalPower.FODDER_SECONDS_PER_WHEAT, "Working eats the fodder");
        cow.discard();
        helper.assertTrue(settle(helper, whimPos).supply() == 0, "No animal, no power");

        BlockPos millPos = new BlockPos(4, 4, 1);
        SourceBlockEntity windmill = place(helper, millPos, PowerModule.WINDMILL.get());
        double open = settle(helper, millPos).supply();
        helper.assertTrue(open > 0 && open <= MechanicalPower.WINDMILL_MAX_WATTS, "Under an open sky the windmill turns, got " + open);
        helper.setBlock(millPos.above(), Blocks.STONE);
        helper.assertTrue(settle(helper, millPos).supply() == 0 && windmill.output() == 0, "Roofed over it stands still");

        BlockPos undershotPos = new BlockPos(2, 3, 6);
        place(helper, undershotPos, PowerModule.UNDERSHOT_WHEEL.get());
        helper.assertTrue(settle(helper, undershotPos).supply() == 0, "An undershot wheel in the air gives nothing");
        helper.setBlock(undershotPos.below(), Blocks.WATER);
        helper.assertTrue(settle(helper, undershotPos).supply() == 0, "Nor does one over still water");
        helper.setBlock(undershotPos.below(), Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3));
        helper.assertTrue(near(settle(helper, undershotPos).supply(), MechanicalPower.UNDERSHOT_WATTS), "Its foot in flowing water gives 400 W");
        helper.setBlock(undershotPos.below(), Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void woodworkingBenchMakesPartsFromTheInventory(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos benchPos = new BlockPos(4, 1, 4);
        helper.setBlock(benchPos, PowerModule.WOODWORKING_BENCH.get());
        WoodworkingBenchBlockEntity bench = (WoodworkingBenchBlockEntity) helper.getBlockEntity(benchPos);
        helper.assertTrue(bench.recipe().id().equals("wooden_gear"), "The first pattern is the gear");
        // docs/013: the bench works with a saw, a plane and a chisel; they hang on it (docs/034)
        for (String tool : new String[] {"iron_saw", "hand_plane", "iron_chisel"}) {
            bench.hang(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, tool))));
        }

        player.getInventory().add(new ItemStack(Items.STICK, 1));
        ItemStack planks = new ItemStack(Items.SPRUCE_PLANKS, 3);
        use(helper, player, benchPos, planks);
        helper.assertTrue(planks.getCount() == 3 && player.getInventory().countItem(Items.STICK) == 1
                && player.getInventory().countItem(PowerModule.WOODEN_GEAR.get()) == 0, "Short of planks: nothing is made, nothing is taken");
        planks.setCount(5);
        use(helper, player, benchPos, planks);
        helper.assertTrue(planks.getCount() == 1 && player.getInventory().countItem(Items.STICK) == 0
                && player.getInventory().countItem(PowerModule.WOODEN_GEAR.get()) == 1, "Four planks and a stick make one gear");

        use(helper, player, benchPos, ItemStack.EMPTY);
        helper.assertTrue(bench.recipe().id().equals("wooden_shaft"), "An empty hand flips to the next pattern");
        ItemStack log = new ItemStack(Items.BIRCH_LOG);
        use(helper, player, benchPos, log);
        helper.assertTrue(log.isEmpty() && player.getInventory().countItem(PowerModule.WOODEN_SHAFT.get().asItem()) == 2, "A log turns into two shafts");

        bench.select("barrel");
        player.getInventory().add(new ItemStack(PowerModule.BARREL_HOOP.get(), 2));
        ItemStack staves = new ItemStack(PowerModule.BARREL_STAVE.get(), 8);
        use(helper, player, benchPos, staves);
        helper.assertTrue(staves.isEmpty() && player.getInventory().countItem(PowerModule.BARREL.get().asItem()) == 1
                && player.getInventory().countItem(PowerModule.BARREL_HOOP.get()) == 0, "Eight staves and two hoops make a barrel");
        helper.assertTrue(PowerModule.BARREL.get().capacityMb() == 8000 && BarrelBlock.CAPACITY_MB == 8000, "The barrel holds 8000 mB");
        helper.succeed();
    }

    /** docs/033：轴、轮、机器都有 running 外观属性，网络转起来就亮，水一断就灭；只在变化时写。 */
    @GameTest(template = "empty")
    public static void turningPartsShowRunningWhileTheNetworkTurns(GameTestHelper helper) {
        List<BlockPos> water = wheel(helper, WHEEL, 2, 8);
        BlockPos shaftPos = new BlockPos(1, 1, 2);
        place(helper, shaftPos, shaft(PowerModule.WOODEN_SHAFT.get(), Direction.Axis.Z));
        BlockPos gearPos = new BlockPos(1, 1, 3);
        place(helper, gearPos, PowerModule.GEARBOX.get().defaultBlockState());
        helper.assertTrue(!helper.getBlockState(shaftPos).getValue(com.trtr.block.RunningState.RUNNING), "At rest when placed");
        settle(helper, shaftPos);
        for (BlockPos pos : List.of(WHEEL, WHEEL.above(), shaftPos, gearPos)) {
            helper.assertTrue(helper.getBlockState(pos).getValue(com.trtr.block.RunningState.RUNNING), "Turning: " + helper.getBlockState(pos));
        }
        helper.assertTrue(helper.getBlockState(shaftPos).getValue(ShaftBlock.AXIS) == Direction.Axis.Z, "The axis is untouched");
        BlockState turning = helper.getBlockState(shaftPos);
        settle(helper, shaftPos);
        helper.assertTrue(helper.getBlockState(shaftPos) == turning, "A second settlement writes nothing new");
        drain(helper, water);
        settle(helper, shaftPos);
        for (BlockPos pos : List.of(WHEEL, shaftPos, gearPos)) {
            helper.assertTrue(!helper.getBlockState(pos).getValue(com.trtr.block.RunningState.RUNNING), "Stopped: " + helper.getBlockState(pos));
        }
        helper.succeed();
    }
}

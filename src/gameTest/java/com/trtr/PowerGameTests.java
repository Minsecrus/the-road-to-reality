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
     * sources running east from the top, fed by a spring. About 400 W per block of head at 30 turns a minute. Returns the water positions.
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
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(water.getFirst()), 400_000);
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
        helper.assertTrue(Math.abs(lower.supplyWatts() + upper.supplyWatts() - 800) < 2, "Two blocks of head at full flow give 800 W at their best speed");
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

        // No water on the wheel: it runs down and stops.
        drain(helper, water);
        lower.recheckWater();
        upper.recheckWater();
        PowerSettlement.Result dry = settle(helper, bellowsPos, 20);
        helper.assertTrue(dry.speed() == 0 && !dry.stalled() && shaft.speed() == 0, "A dry wheel stands still: " + dry);
        int strokes = bellows.strokes();
        settle(helper, bellowsPos, 10);
        helper.assertTrue(bellows.strokes() == strokes, "and so do the bellows");

        // At rest the cams can be carved: a chisel for their number, a plane for their height, a bare hand to shift them round.
        BlockPos camsPos = new BlockPos(1, 1, 4);
        TransmissionBlockEntity cams = (TransmissionBlockEntity) helper.getBlockEntity(camsPos);
        double heavy = bellows.demandWatts();
        for (int i = 0; i < 3; i++) use(helper, player, camsPos, new ItemStack(com.trtr.forge.ToolKind.CHISEL.tool()));
        use(helper, player, camsPos, new ItemStack(PowerModule.HAND_PLANE.get()));
        player.setShiftKeyDown(true);
        use(helper, player, camsPos, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        helper.assertTrue(cams.cam().equals(new com.trtr.process.Cam(1, 2, 1)) && near(bellows.demandWatts(), heavy / 3), "One lobe of two thirds the height asks a third of the power: " + cams.cam());
        TransmissionBlockEntity again = (TransmissionBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(cams.getBlockPos(), cams.getBlockState(),
                cams.saveWithFullMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        helper.assertTrue(again.cam().equals(cams.cam()), "and is saved so");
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

    private static void click(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        helper.getBlockState(relative).useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    private static double moles(FakePlayer player, net.minecraft.world.item.Item item) {
        double moles = 0;
        for (ItemStack stack : player.getInventory().items) if (stack.is(item)) moles += stack.getCount() * Compositions.of(stack).totalMoles();
        return moles;
    }

    /** Put the bearing of a machine into a state years of use would bring, by way of its save. */
    private static void wear(GameTestHelper helper, MechanicalBlockEntity machine, double share, double oil) {
        CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()), fit = saved.getCompound("bearing"), oiling = saved.getCompound("oiling");
        fit.putDouble("gap", com.trtr.process.Fits.CLEARANCE + share * (com.trtr.process.Fits.WORN_OUT - com.trtr.process.Fits.CLEARANCE) - machine.bearing().fit().form() / 2);
        fit.putDouble("form", machine.bearing().fit().form());
        fit.putDouble("kelvin", 293);
        oiling.putDouble("oil", oil);
        saved.put("bearing", fit);
        saved.put("oiling", oiling);
        machine.loadWithComponents(saved, helper.getLevel().registryAccess());
    }

    /**
     * A bearing nobody looks after: it drips dry, squeals, drags, and when it is through drops the shaft, and what is behind
     * stands still. Broken off and set down again it is no better. A new brass, tallow and a few taps with a hammer make it
     * good; the metal of the worn one comes back to the gram.
     */
    @GameTest(template = "empty")
    public static void aForgottenBearingDropsTheShaftUntilItIsMended(GameTestHelper helper) {
        FakePlayer player = player(helper);
        Vec3 near = Vec3.atCenterOf(helper.absolutePos(new BlockPos(3, 1, 2)));
        player.setPos(near.x, near.y, near.z);
        List<BlockPos> water = wheel(helper, WHEEL, 2, 8);
        BlockPos shaftPos = new BlockPos(1, 1, 2), stampsPos = new BlockPos(2, 1, 3);
        TransmissionBlockEntity shaft = place(helper, shaftPos, shaft(PowerModule.IRON_SHAFT.get(), Direction.Axis.Z));
        TransmissionBlockEntity cams = place(helper, new BlockPos(1, 1, 3), shaft(PowerModule.CAMSHAFT.get(), Direction.Axis.Z));
        ProcessorBlockEntity stamps = stamps(helper, stampsPos);
        settle(helper, shaftPos, 20);
        double oil = shaft.journal().oiling().oilMb(), easy = shaft.drag();
        helper.assertTrue(stamps.output().getCount() > 0 && oil < com.trtr.process.Oiling.OIL_MB && shaft.bearing().fit().gap() > com.trtr.process.Fits.CLEARANCE, "Turning drips oil and wears a little");

        wear(helper, shaft, 0.9, 0);
        settle(helper, shaftPos, 5);
        helper.assertTrue(shaft.speed() > 0 && shaft.drag() > 3 * easy, "Dry and slack it still turns, but drags: " + shaft.drag() + " against " + easy);
        String status = shaft.status().getString();
        helper.assertTrue(status.contains("squeals") && shaft.bearingFeel().equals("knocking"), "and can be heard: " + status);
        int seconds = 5;
        for (; !shaft.apart() && seconds < 2_000; seconds += 20) settle(helper, shaftPos, 20);
        helper.assertTrue(shaft.apart() && seconds > 50, "In the end it is through, after " + seconds + " s");
        settle(helper, stampsPos, 30);
        helper.assertTrue(cams.speed() == 0 && networkSize(helper, stampsPos) == 2, "What was behind it stands");
        helper.assertTrue(((MechanicalBlockEntity) helper.getBlockEntity(WHEEL)).speed() > 0, "and the wheel runs on without it");

        // Dug out and set down again it is the same old shaft.
        ItemStack dug = Block.getDrops(helper.getBlockState(shaftPos), helper.getLevel(), helper.absolutePos(shaftPos), shaft).getFirst();
        helper.setBlock(shaftPos, Blocks.AIR);
        BlockState laid = shaft(PowerModule.IRON_SHAFT.get(), Direction.Axis.Z);
        shaft = place(helper, shaftPos, laid);
        laid.getBlock().setPlacedBy(helper.getLevel(), helper.absolutePos(shaftPos), laid, player, dug);
        helper.assertTrue(shaft.apart() && networkSize(helper, stampsPos) == 2, "It carries its bearing with it: " + dug);

        ItemStack bronze = com.trtr.fit.Parts.sized(Compositions.with(com.trtr.ironworks.IronworksModule.TURNED_BUSHING.get(),
                com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.COPPER, 4.5).plus(com.trtr.chem.TRTRSubstances.TIN, 0.5)), new com.trtr.process.Size(0, 50));
        click(helper, player, shaftPos, bronze.copy(), Direction.UP);
        helper.assertTrue(!shaft.apart() && player.getMainHandItem().isEmpty() && shaft.journal().oiling().offMm() > 0.5 && shaft.journal().oiling().oilMb() == 0,
                "A new brass is in; the shaft sits crooked and dry");
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        int taps = 0;
        for (Direction side = Direction.UP; side != null && taps < 20; taps++) {
            click(helper, player, shaftPos, hammer, side);
            side = null;
            for (Direction each : Direction.values()) if (shaft.journal().off(each) >= com.trtr.process.Oiling.OFF_SEEN_MM) side = each;
        }
        helper.assertTrue(shaft.journal().oiling().offMm() < 0.3, "Tapped true in " + taps + " taps: " + shaft.journal().oiling().offMm());
        click(helper, player, shaftPos, new ItemStack(com.trtr.life.LifeModule.TALLOW.get()), Direction.UP);
        helper.assertTrue(shaft.journal().oiling().oilMb() == com.trtr.process.Oiling.OIL_MB && player.getMainHandItem().isEmpty(), "One lump of tallow greases what is within reach");
        while (!stamps.output().isEmpty() || !stamps.input().isEmpty()) use(helper, player, stampsPos, ItemStack.EMPTY);
        use(helper, player, stampsPos, Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.MALACHITE, 4)));
        settle(helper, stampsPos, 20);
        helper.assertTrue(stamps.output().getCount() == 1 && shaft.drag() < 1.4 * easy, "It runs again as easily as new: " + shaft.drag());

        // The brass wears down in its turn; opened in time it comes out whole, as turnings, and is kept over a save until then.
        wear(helper, shaft, 0.5, 20);
        click(helper, player, shaftPos, hammer, Direction.UP);
        helper.assertTrue(!shaft.apart(), "Nobody opens a turning bearing");
        drain(helper, water);
        for (int i = 0; i < 2; i++) ((SourceBlockEntity) helper.getBlockEntity(WHEEL.above(i))).recheckWater();
        settle(helper, shaftPos, 300);
        click(helper, player, shaftPos, hammer, Direction.UP);
        helper.assertTrue(shaft.apart(), "At rest it comes apart");
        click(helper, player, shaftPos, new ItemStack(com.trtr.ironworks.IronworksModule.BEARING.get()), Direction.UP);
        helper.assertTrue(!shaft.apart() && shaft.journal().oiling().rolling() && Math.abs(moles(player, TRTRItems.CRUDE_COPPER.get()) - 5) < 1e-6, "All five moles of the old brass come back: " + moles(player, TRTRItems.CRUDE_COPPER.get()));
        helper.succeed();
    }

    /**
     * Geared down three to one a wheel could tear anything apart. One nail through the flange goes first, and gears and shaft are
     * none the worse; four nails carry the load. The jaws the ore eats away are all there at the end, as plate and as filings.
     */
    @GameTest(template = "empty")
    public static void nailsInTheFlangeGoBeforeTheGears(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<BlockPos> water = wheel(helper, WHEEL, 4, 8);
        BlockPos gearsPos = new BlockPos(1, 1, 2), shaftPos = new BlockPos(2, 1, 2), crusherPos = new BlockPos(3, 1, 2);
        TransmissionBlockEntity gears = place(helper, gearsPos, PowerModule.GEARBOX.get().defaultBlockState().setValue(GearboxBlock.AXIS, Direction.Axis.X));
        gears.setRatio(3);
        TransmissionBlockEntity shaft = place(helper, shaftPos, shaft(PowerModule.IRON_SHAFT.get(), Direction.Axis.X));
        DressingMachineBlockEntity crusher = place(helper, crusherPos, facing(DressingModule.JAW_CRUSHER.get(), Direction.NORTH));
        ItemStack plate = com.trtr.ironworks.IronworksModule.castItem(com.trtr.process.CastIron.Casting.JAW_PLATE, com.trtr.process.Steelmaking.standardPig(20));
        double iron = com.trtr.chem.IronProperties.ironMol(Compositions.of(plate));
        crusher.fitPlate(plate);
        ItemStack ore = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), com.trtr.chem.Mixture.of(293, com.trtr.chem.TRTRSubstances.MALACHITE, 4)).copyWithCount(64);
        ItemStack nails = new ItemStack(com.trtr.forge.ForgeModule.IRON_NAILS.get(), 5);
        use(helper, player, shaftPos, nails);
        helper.assertTrue(shaft.pins() == 1 && nails.getCount() == 4 && shaft.pinTorque() > 300 && shaft.pinTorque() < 1500, "One nail holds " + shaft.pinTorque() + " N·m");
        helper.assertTrue(crusher.insert(ore.copy()) == 64, "A crusher full to the brim is hard to start");
        settle(helper, gearsPos, 5);
        settle(helper, crusherPos, 5);
        helper.assertTrue(shaft.sheared() && crusher.speed() == 0 && gears.speed() > 0 && !gears.apart(), "The nail is gone, nothing else: " + shaft.status().getString());

        drain(helper, water);
        for (int i = 0; i < 4; i++) ((SourceBlockEntity) helper.getBlockEntity(WHEEL.above(i))).recheckWater();
        settle(helper, gearsPos, 400);
        for (int i = 0; i < 4; i++) use(helper, player, shaftPos, nails);
        // While it stands: a true bearing in the wooden box, which then keeps its oil as iron machines do.
        click(helper, player, gearsPos, new ItemStack(TRTRItems.STONE_HAMMER.get()), Direction.UP);
        click(helper, player, gearsPos, new ItemStack(com.trtr.ironworks.IronworksModule.BEARING.get()), Direction.UP);
        helper.assertTrue(!gears.apart() && gears.journal().make() == com.trtr.process.Oiling.Make.METAL && gears.journal().oiling().rolling(), "A bearing goes into a wooden gearbox too");
        helper.assertTrue(shaft.pins() == 4 && !shaft.sheared() && nails.isEmpty() && moles(player, com.trtr.forge.ForgeModule.IRON_SCRAP.get()) > 1, "Four new ones in, the broken one comes out as scrap");
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.WATER);
        for (int i = 0; i < 4; i++) ((SourceBlockEntity) helper.getBlockEntity(WHEEL.above(i))).recheckWater();
        settle(helper, gearsPos, 60);
        helper.assertTrue(!shaft.sheared() && crusher.output().getCount() > 10, "They carry it: " + crusher.output().getCount() + " crushed at " + shaft.lastResult().twist() + " N·m");
        drain(helper, water);

        helper.destroyBlock(crusherPos);
        double left = 0;
        for (var item : helper.getEntities(net.minecraft.world.entity.EntityType.ITEM)) {
            if (item.getItem().is(com.trtr.ironworks.IronworksModule.JAW_PLATE.get()) || item.getItem().is(com.trtr.forge.ForgeModule.IRON_SCRAP.get())) {
                left += com.trtr.chem.IronProperties.ironMol(Compositions.of(item.getItem())) * item.getItem().getCount();
            }
        }
        helper.assertTrue(Math.abs(left - iron) < 1e-3, "Plate and filings together weigh what the plate weighed: " + left + " of " + iron);
        helper.succeed();
    }

    /** A laden cart let down an incline on a rope turns the shaft of the winder, and a flywheel keeps some of it; the pawl holds the cart where it stops. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void aCartLetDownAnInclineTurnsTheShaft(GameTestHelper helper) {
        BlockPos winderPos = new BlockPos(7, 6, 3);
        for (int step = 0; step < 10; step++) { // laid twice over: a rail bends to its neighbours when it is first put down
            BlockPos rail = new BlockPos(6 - step % 5, 5 - step % 5, 3);
            helper.setBlock(rail.below(), Blocks.STONE);
            helper.setBlock(rail, Blocks.RAIL.defaultBlockState().setValue(net.minecraft.world.level.block.RailBlock.SHAPE,
                    net.minecraft.world.level.block.state.properties.RailShape.ASCENDING_EAST));
        }
        MechanicalBlockEntity winder = place(helper, winderPos, facing(com.trtr.mineworks.MineGearModule.INCLINE_WINDER.get(), Direction.WEST));
        com.trtr.power.FlywheelBlockEntity wheel = place(helper, winderPos.south(), shaft(PowerModule.FLYWHEEL.get(), Direction.Axis.Z));
        helper.setBlock(winderPos.above(), Blocks.REDSTONE_BLOCK);
        Vec3 top = helper.absoluteVec(new Vec3(6.5, 5.6, 3.5));
        var cart = new net.minecraft.world.entity.vehicle.MinecartChest(helper.getLevel(), top.x, top.y, top.z);
        for (int slot = 0; slot < 27; slot++) cart.setItem(slot, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
        helper.getLevel().addFreshEntity(cart);
        double[] seen = {0, 0};
        helper.startSequence()
                .thenExecuteFor(60, () -> seen[0] = Math.max(seen[0], wheel.joules()))
                .thenExecute(() -> {
                    helper.assertTrue(cart.getY() < top.y - 0.7 && cart.getY() > top.y - 4, "Let down by the rope, not falling: " + (top.y - cart.getY()) + " m in three seconds");
                    helper.assertTrue(seen[0] > 200 && winder.speed() <= 1.25 * Shafting.MILL + 0.1, "and the flywheel took up " + seen[0] + " J");
                    helper.setBlock(winderPos.above(), Blocks.AIR);
                })
                .thenIdle(120)
                .thenExecute(() -> seen[1] = cart.getY())
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(winder.speed() == 0 && Math.abs(cart.getY() - seen[1]) < 0.1, "With the shaft at rest the pawl holds it on the slope: " + seen[1] + " then " + cart.getY());
                    cart.discard();
                })
                .thenSucceed();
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

package com.trtr;

import com.mojang.authlib.GameProfile;
import com.trtr.barge.BargeEntity;
import com.trtr.barge.BargeModule;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.WheelBlock;
import com.trtr.ropeway.RopewayModule;
import com.trtr.ropeway.RopewayTowerBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** 索道与驳船（docs/018 固体物流）：各一条从装货到卸货的完整流程。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class WaterwayGameTests {
    private static final String PLANT = "plant";

    private static FakePlayer player(GameTestHelper helper, BlockPos at) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "haulage-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 spot = Vec3.atBottomCenterOf(helper.absolutePos(at));
        player.setPos(spot.x, spot.y, spot.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        ItemStack held = player.getMainHandItem();
        helper.getBlockState(relative).useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static int dropped(GameTestHelper helper, Item item) {
        return helper.getEntities(EntityType.ITEM).stream().map(ItemEntity::getItem).filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static int taken(IItemHandler port) {
        int count = 0;
        for (int slot = 0; slot < port.getSlots(); slot++) count += port.extractItem(slot, 64, false).getCount();
        return count;
    }

    /**
     * Two towers three blocks apart in height, roped by hand, a water wheel on the lower one. A load goes up, the line is
     * saved and read back while the bucket hangs half way, and everything arrives. With the wheel dry a heavy load sinks by
     * itself and turns the shaft; then the far tower is broken with a load on the rope, and nothing is lost.
     */
    @GameTest(template = PLANT)
    public static void cablewayCarriesALoadAcross(GameTestHelper helper) {
        BlockPos low = new BlockPos(2, 2, 8);
        BlockPos high = new BlockPos(13, 5, 8);
        BlockPos wheel = low.south();
        helper.setBlock(low, RopewayModule.TOWER.get());
        helper.setBlock(high, RopewayModule.TOWER.get());
        helper.setBlock(wheel, PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z));
        for (int i = 0; i < 8; i++) helper.setBlock(wheel.above().east(i), Blocks.WATER);
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(wheel.above()), 400_000);
        for (BlockPos pos : new BlockPos[] {low, high, wheel}) ((MechanicalBlockEntity) helper.getBlockEntity(pos)).ensureJoined();

        FakePlayer player = player(helper, new BlockPos(4, 1, 4));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RopewayModule.WIRE_ROPE.get(), 3));
        use(helper, player, low);
        use(helper, player, high);
        RopewayTowerBlockEntity home = helper.getBlockEntity(low);
        RopewayTowerBlockEntity far = helper.getBlockEntity(high);
        helper.assertTrue(home.isHome() && helper.absolutePos(high).equals(home.partner()), "The two towers are roped together");
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Eleven blocks take one coil");

        ItemHandlerHelper.insertItemStacked(home.port(), new ItemStack(Items.COBBLESTONE, 30), false); // what one wheel can lift
        int seconds = 0;
        while (home.travelled() < 3 && seconds++ < 60) run(helper, low, high);
        helper.assertTrue(home.travelled() >= 3, "The bucket is on its way up, driven by the wheel");
        BlockEntity copy = BlockEntity.loadStatic(home.getBlockPos(), home.getBlockState(),
                home.saveWithFullMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        helper.getLevel().setBlockEntity(copy);
        home = helper.getBlockEntity(low);
        home.ensureJoined();
        while (far.port().getStackInSlot(9).isEmpty() && seconds++ < 60) run(helper, low, high);
        int arrived = taken(far.port());
        helper.assertTrue(arrived == 30, "All 30 stones came up, not " + arrived);

        // No water, but seven hundredweight of stone at the top: it goes down by its own weight, and the shaft below turns with it.
        for (int i = 0; i < 8; i++) helper.setBlock(wheel.above().east(i), Blocks.AIR);
        com.trtr.power.SourceBlockEntity dry = helper.getBlockEntity(wheel);
        dry.recheckWater();
        for (int i = 0; i < 300; i++) run(helper, low, high);
        helper.assertTrue(home.speed() == 0 && home.travelled() > 1, "Empty at the top with no water it hangs still");
        ItemHandlerHelper.insertItemStacked(far.port(), new ItemStack(Items.COBBLESTONE, 64), false);
        for (int i = 0; i < 8; i++) ItemHandlerHelper.insertItemStacked(far.port(), new ItemStack(Items.COBBLESTONE, 64), false);
        double quickest = 0;
        for (seconds = 0; home.port().getStackInSlot(9).isEmpty() && seconds < 60; seconds++) {
            run(helper, low, high);
            quickest = Math.max(quickest, dry.speed());
        }
        int sunk = taken(home.port());
        helper.assertTrue(sunk == 9 * 64 && quickest > 0.5 * com.trtr.process.Shafting.MILL, "All the stone came down, not " + sunk + ", and drove the shaft at " + quickest);
        helper.assertTrue(quickest <= 1.25 * com.trtr.process.Shafting.MILL + 1e-6, "with the brake holding it back");
        for (int i = 0; i < 8; i++) helper.setBlock(wheel.above().east(i), Blocks.WATER);
        dry.recheckWater();

        // The next load goes up again.
        ItemHandlerHelper.insertItemStacked(home.port(), new ItemStack(Items.COBBLESTONE, 30), false);
        for (int i = 0; i < 60 && !(home.port().getStackInSlot(0).isEmpty() && home.travelled() > 1 && home.travelled() < 6); i++) run(helper, low, high);
        helper.destroyBlock(high);
        int kept = taken(home.port()) + dropped(helper, Items.COBBLESTONE);
        helper.assertTrue(kept == 30, "With the far tower gone the load is still there: " + kept);
        helper.assertTrue(home.partner() == null && dropped(helper, RopewayModule.WIRE_ROPE.get()) == 1, "and so is the rope");
        for (int i = 0; i < 8; i++) helper.setBlock(wheel.above().east(i), Blocks.AIR);
        helper.succeed();
    }

    /** One second at both ends of the line. */
    private static void run(GameTestHelper helper, BlockPos low, BlockPos high) {
        MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(low));
        MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(high));
    }

    /**
     * A barge launched in a channel two blocks wide: loaded through its item handler, towed along by a cow on the bank,
     * saved and read back with cargo and tow line, then set adrift in running water, and broken up without losing a stone.
     */
    @GameTest(template = PLANT, timeoutTicks = 1000)
    public static void bargeIsTowedAndDriftsWithItsCargo(GameTestHelper helper) {
        for (int x = 0; x <= 15; x++) {
            for (int z = 6; z <= 9; z++) {
                boolean bank = z == 6 || z == 9 || x == 0 || x == 15;
                for (int y = 0; y <= (bank ? 2 : 1); y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
        for (int x = 1; x <= 14; x++) {
            for (int z = 7; z <= 8; z++) helper.setBlock(new BlockPos(x, 2, z), Blocks.WATER);
        }
        FakePlayer player = player(helper, new BlockPos(3, 3, 9));
        player.setYRot(180); // over the channel, looking down
        player.setXRot(60);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BargeModule.BARGE_ITEM.get()));
        BargeModule.BARGE_ITEM.get().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        BargeEntity launched = helper.getEntities(BargeModule.BARGE.get()).stream().findFirst().orElse(null);
        helper.assertTrue(launched != null && player.getMainHandItem().isEmpty(), "Looking at the water launches the barge");
        IItemHandler holds = launched.getCapability(Capabilities.ItemHandler.ENTITY_AUTOMATION, Direction.DOWN);
        helper.assertTrue(ItemHandlerHelper.insertItemStacked(holds, new ItemStack(Items.COBBLESTONE, 64), false).isEmpty(), "Hoppers can load it");
        launched.cargo().setItem(107, new ItemStack(Items.COBBLESTONE, 40));

        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(12, 3, 9));
        cow.setLeashedTo(player, true);
        player.setPos(cow.position());
        launched.setPos(launched.position().add(2, 0, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        launched.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(launched.getLeashHolder() == cow, "The cow on the player's lead is hitched to the barge");
        cow.dropLeash(true, false);

        BargeEntity[] barge = {launched};
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    CompoundTag saved = new CompoundTag();
                    helper.assertTrue(launched.save(saved), "The barge is saved with its chunk");
                    launched.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                    barge[0] = (BargeEntity) EntityType.create(saved, helper.getLevel()).orElseThrow();
                    helper.getLevel().addFreshEntity(barge[0]);
                    helper.assertTrue(stones(barge[0]) == 104, "Its cargo is read back");
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(barge[0].position()).x > 6.2 && barge[0].isInWater(),
                        "The cow tows the barge along the channel: " + helper.relativeVec(barge[0].position())))
                .thenExecute(() -> {
                    helper.assertTrue(barge[0].getLeashHolder() == cow, "and still does after a reload");
                    barge[0].dropLeash(true, false);
                    // Now a stream: two springs at the head of the channel, running down it and over a step half way.
                    for (int x = 1; x <= 14; x++) {
                        for (int z = 7; z <= 8; z++) {
                            helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                            if (x >= 8) helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
                        }
                    }
                    for (int z = 7; z <= 8; z++) helper.setBlock(new BlockPos(1, 2, z), Blocks.WATER);
                })
                .thenIdle(90)
                .thenExecute(() -> {
                    Vec3 head = helper.absoluteVec(new Vec3(3, 2.6, 8));
                    barge[0].setPos(head);
                    barge[0].setDeltaMovement(Vec3.ZERO);
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(barge[0].position()).x > 10,
                        "The barge drifts down the stream and over the step: " + helper.relativeVec(barge[0].position())))
                .thenExecute(() -> {
                    // a still basin, and a hopper over the water with one block between
                    for (int x = 8; x <= 14; x++) {
                        for (int z = 7; z <= 8; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
                    }
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    BlockPos hopper = barge[0].blockPosition().above(2);
                    helper.getLevel().setBlockAndUpdate(hopper, Blocks.HOPPER.defaultBlockState());
                    ((HopperBlockEntity) helper.getLevel().getBlockEntity(hopper)).setItem(0, new ItemStack(Items.COBBLESTONE));
                })
                .thenWaitUntil(() -> helper.assertTrue(stones(barge[0]) == 105, "The hopper loads the barge beneath it, at " + helper.relativeVec(barge[0].position())))
                .thenExecute(() -> {
                    barge[0].hurt(helper.getLevel().damageSources().playerAttack(player), 50);
                    helper.assertTrue(barge[0].isRemoved(), "The barge breaks up");
                    helper.assertTrue(dropped(helper, Items.COBBLESTONE) == 105, "All its cargo is left: " + dropped(helper, Items.COBBLESTONE));
                    helper.assertTrue(dropped(helper, BargeModule.BARGE_ITEM.get()) == 1, "and the barge itself");
                })
                .thenSucceed();
    }

    private static int stones(BargeEntity barge) {
        return barge.cargo().countItem(Items.COBBLESTONE);
    }
}

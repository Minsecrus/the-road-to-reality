package com.trtr;

import com.mojang.authlib.GameProfile;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** 索道与驳船（docs/018 固体物流）：各一条从装货到卸货的完整流程。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HaulageGameTests {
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
     * saved and read back while the bucket hangs half way, and everything arrives; then the far tower is broken with
     * a load on the rope, and nothing is lost.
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
        for (BlockPos pos : new BlockPos[] {low, high, wheel}) ((MechanicalBlockEntity) helper.getBlockEntity(pos)).ensureJoined();

        FakePlayer player = player(helper, new BlockPos(4, 1, 4));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RopewayModule.WIRE_ROPE.get(), 3));
        use(helper, player, low);
        use(helper, player, high);
        RopewayTowerBlockEntity home = helper.getBlockEntity(low);
        RopewayTowerBlockEntity far = helper.getBlockEntity(high);
        helper.assertTrue(home.isHome() && helper.absolutePos(high).equals(home.partner()), "The two towers are roped together");
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Eleven blocks take one coil");

        ItemHandlerHelper.insertItemStacked(home.port(), new ItemStack(Items.COBBLESTONE, 100), false);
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
        helper.assertTrue(arrived == 100, "All 100 stones came up, not " + arrived);

        // The empty bucket is fetched down again by goods waiting below, and goes up with them.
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
}

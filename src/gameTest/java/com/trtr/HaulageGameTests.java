package com.trtr;

import java.util.ArrayList;
import java.util.List;

import com.trtr.fluid.WaterPails;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.haulage.SteamLocomotive;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 运输：牛车、机车（docs/018“运输的实现状态”）。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HaulageGameTests {
    /** 牵牛套车、存盘读回、赶车走一段、漏斗卸货、打掉掉货，煤的总数不变。 */
    @GameTest(template = "empty", batch = "haulage_cart", timeoutTicks = 400)
    public static void anOxPullsALoadedCartAndNothingIsLost(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) helper.setBlock(new BlockPos(x, 0, z), SettlerModule.STONE_SLAB_ROAD.get());
        }
        ServerPlayer driver = TestPlayers.mock(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 4.5));
        driver.moveTo(start.x, start.y, start.z, -90, 0);

        OxCart made = new OxCart(HaulageModule.OX_CART.get(), helper.getLevel());
        made.moveTo(start.x, start.y, start.z, -90, 0);
        helper.getLevel().addFreshEntity(made);
        Cow cow = helper.spawn(EntityType.COW, new Vec3(3.6, 1, 4.5));
        cow.setLeashedTo(driver, true);
        made.interact(driver, InteractionHand.MAIN_HAND);
        helper.assertTrue(made.animal() == cow, "the led cow is hitched");
        for (int slot = 0; slot < OxCart.SLOTS; slot++) made.setItem(slot, new ItemStack(Items.COAL, 64));

        CompoundTag saved = made.saveWithoutId(new CompoundTag());
        made.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        OxCart cart = new OxCart(HaulageModule.OX_CART.get(), helper.getLevel());
        cart.load(saved);
        helper.getLevel().addFreshEntity(cart);
        cart.interact(driver, InteractionHand.MAIN_HAND);
        helper.assertTrue(driver.getVehicle() == cart && cart.animal() == cow, "the reloaded cart still has its cow, and takes a driver");

        BlockPos hopper = new BlockPos(1, 1, 1);
        helper.setBlock(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.NORTH));
        helper.onEachTick(() -> {
            driver.setYRot(-90);
            driver.zza = 1;
        });
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(cart.getX() > start.x + 3, "the cart rolls along the road"))
                .thenExecute(() -> {
                    driver.stopRiding();
                    cart.unhitch();
                    Vec3 over = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
                    cart.moveTo(over.x, over.y, over.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.<HopperBlockEntity>getBlockEntity(hopper).countItem(Items.COAL) >= 3, "a hopper empties the cart"))
                .thenExecute(() -> {
                    cart.hurt(helper.getLevel().damageSources().generic(), 100);
                    int coal = helper.<HopperBlockEntity>getBlockEntity(hopper).countItem(Items.COAL);
                    int carts = 0;
                    for (ItemEntity item : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(hopper)).inflate(4))) {
                        if (item.getItem().is(Items.COAL)) coal += item.getItem().getCount();
                        if (item.getItem().is(HaulageModule.OX_CART_ITEM.get())) carts++;
                    }
                    helper.assertTrue(cart.isRemoved() && carts == 1 && coal == OxCart.SLOTS * 64, "a broken cart drops itself and its load, got " + coal);
                    driver.getServer().getPlayerList().remove(driver);
                }).thenSucceed();
    }

    /**
     * 机车：煤、水、火把，挂上两辆满载的箱子矿车，拖过弯、上一道坡；存盘读回还挂着，也还有汽；通电的激活铁轨让它掉头开回来。
     * 轨道是 9×9 场地里的一段：沿 z=1 向东，拐弯沿 x=7 向南，上一格坡到头。
     */
    @GameTest(template = "empty", batch = "haulage_train", timeoutTicks = 900)
    public static void aLocomotiveHaulsTheTrainUpASlopeAndBack(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        for (int z = 6; z < 9; z++) helper.setBlock(new BlockPos(7, 1, z), Blocks.STONE);
        for (int x = 0; x < 7; x++) rail(helper, x, 1, 1, RailShape.EAST_WEST);
        rail(helper, 7, 1, 1, RailShape.SOUTH_WEST);
        for (int z = 2; z < 5; z++) rail(helper, 7, 1, z, RailShape.NORTH_SOUTH);
        rail(helper, 7, 1, 5, RailShape.ASCENDING_SOUTH);
        rail(helper, 7, 2, 6, RailShape.NORTH_SOUTH);
        helper.setBlock(new BlockPos(7, 2, 8), Blocks.REDSTONE_BLOCK);
        helper.setBlock(new BlockPos(7, 2, 7), Blocks.ACTIVATOR_RAIL.defaultBlockState()
                .setValue(PoweredRailBlock.SHAPE, RailShape.NORTH_SOUTH).setValue(PoweredRailBlock.POWERED, true));

        ServerLevel level = helper.getLevel();
        ServerPlayer driver = TestPlayers.mock(helper);
        SteamLocomotive[] engine = {SteamLocomotive.onRail(level, helper.absolutePos(new BlockPos(3, 1, 1)), -90)};
        level.addFreshEntity(engine[0]);
        List<MinecartChest> carts = new ArrayList<>();
        for (double x : new double[] {1.7, 0.5}) {
            MinecartChest cart = helper.spawn(EntityType.CHEST_MINECART, new Vec3(x, 1.0625, 1.5));
            for (int slot = 0; slot < 27; slot++) cart.setItem(slot, new ItemStack(Items.IRON_ORE, 64));
            carts.add(cart);
        }
        use(driver, engine[0], WaterPails.fullWooden());
        use(driver, engine[0], new ItemStack(Items.COAL, 16));
        use(driver, engine[0], new ItemStack(Items.TORCH));
        driver.setShiftKeyDown(true);
        use(driver, engine[0], ItemStack.EMPTY);
        driver.setShiftKeyDown(false);
        helper.assertTrue(engine[0].fired() || engine[0].boiler().lit(), "the torch lights the fire");
        helper.assertTrue(engine[0].trainLength() == 2, "both carts are coupled, got " + engine[0].trainLength());
        engine[0].setRegulator(1);

        double far = helper.absoluteVec(new Vec3(0, 0, 6)).z;
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(engine[0].getZ() > far && engine[0].regulator() == 1, "the train climbs the slope"))
                .thenExecute(() -> {
                    CompoundTag saved = engine[0].saveWithoutId(new CompoundTag());
                    engine[0].remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                    engine[0] = new SteamLocomotive(HaulageModule.STEAM_LOCOMOTIVE.get(), level);
                    engine[0].load(saved);
                    level.addFreshEntity(engine[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(engine[0].regulator() == -1 && helper.relativeVec(engine[0].position()).x < 5,
                        "the activator rail sends it back"))
                .thenExecute(() -> {
                    helper.assertTrue(engine[0].trainLength() == 2, "the train is still coupled");
                    for (MinecartChest cart : carts) helper.assertTrue(cart.countItem(Items.IRON_ORE) == 27 * 64, "the ore is still aboard");
                    engine[0].hurt(level.damageSources().generic(), 100);
                    boolean dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(engine[0].blockPosition()).inflate(3)).stream()
                            .anyMatch(item -> item.getItem().is(HaulageModule.STEAM_LOCOMOTIVE_ITEM.get()));
                    helper.assertTrue(engine[0].isRemoved() && dropped, "a broken locomotive drops itself");
                    driver.getServer().getPlayerList().remove(driver);
                }).thenSucceed();
    }

    private static SteamLocomotive engine(GameTestHelper helper, ServerPlayer driver, int x, int z, float yaw, String name) {
        SteamLocomotive engine = SteamLocomotive.onRail(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), yaw);
        engine.setCustomName(net.minecraft.network.chat.Component.literal(name));
        helper.getLevel().addFreshEntity(engine);
        use(driver, engine, WaterPails.fullWooden());
        use(driver, engine, new ItemStack(Items.COAL, 16));
        use(driver, engine, new ItemStack(Items.TORCH));
        return engine;
    }

    /**
     * 单线：第一列拿着路签过去，路签留在那一头，第二列在这头等着；两座架子接通仪表线就放行。司机不看臂板硬闯，两头响铃。
     * 装了闸的车摘下来停得住；没人看着的机车撞上丢在线上的空车，把它掀出轨道，货一件不少。区间记在存档里。
     */
    @GameTest(template = "plant", batch = "haulage_line", timeoutTicks = 3000)
    public static void oneTrainAtATimeOnASingleLine(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 6; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            if (x < 13) rail(helper, x, 2, 2, RailShape.EAST_WEST);
            else helper.setBlock(new BlockPos(x, 2, 2), Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST)); // a platform
        }
        BlockPos west = new BlockPos(5, 2, 1), east = new BlockPos(11, 2, 1);
        for (BlockPos post : new BlockPos[] {west, east}) helper.setBlock(post, HaulageModule.TOKEN_POST.get());
        com.trtr.haulage.Sections sections = com.trtr.haulage.Sections.get(level);
        helper.assertTrue(sections.link(level, helper.absolutePos(west), helper.absolutePos(east)) == null && sections.of(helper.absolutePos(west)).length() == 5,
                "Five rails between the posts: " + sections.tell(level, helper.absolutePos(west)));
        ServerPlayer driver = TestPlayers.mock(helper);
        SteamLocomotive[] trains = new SteamLocomotive[3];
        trains[0] = engine(helper, driver, 2, 2, -90, "First");
        trains[0].setRegulator(1);
        var clear = com.trtr.haulage.TokenPostBlock.CLEAR;
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(trains[0].position()).x > 6 && helper.relativeVec(trains[0].position()).x < 11,
                        "the first is in the section: " + helper.relativeVec(trains[0].position())))
                .thenExecute(() -> helper.assertTrue(!helper.getBlockState(west).getValue(clear) && !helper.getBlockState(east).getValue(clear), "both arms are down behind it"))
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(east).getValue(clear), "it is out at the far end, and the staff with it"))
                .thenWaitUntil(() -> helper.assertTrue(trains[0].speed() == 0, "it stands at the platform"))
                .thenExecute(() -> {
                    trains[0].discard();
                    trains[1] = engine(helper, driver, 1, 2, -90, "Second");
                    trains[1].setRegulator(1);
                })
                .thenWaitUntil(() -> helper.assertTrue(trains[1].speed() == 0 && helper.relativeVec(trains[1].position()).x > 3, "the second has pulled up: " + helper.relativeVec(trains[1].position())))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(helper.relativeVec(trains[1].position()).x < 6 && trains[1].regulator() == 1, "short of the post, still wanting to go: " + helper.relativeVec(trains[1].position()));
                    helper.assertTrue(sections.tell(level, helper.absolutePos(west)).size() == 2, "and the post says who waits: " + sections.tell(level, helper.absolutePos(west)));
                    for (int x = 6; x < 11; x++) helper.setBlock(new BlockPos(x, 2, 1), com.trtr.signal.SignalModule.SIGNAL_WIRE.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(trains[1].position()).x > 11.5 && trains[1].speed() == 0, "with a wire between the posts it goes through: " + helper.relativeVec(trains[1].position())))
                .thenExecute(() -> {
                    CompoundTag saved = new CompoundTag();
                    sections.save(saved, level.registryAccess());
                    helper.assertTrue(saved.getList("sections", 10).size() >= 1, "the section is in the save");
                    // ---- a brake on a cart: let go on the slope of nothing, it stays where it is left
                    for (int x = 6; x < 11; x++) helper.setBlock(new BlockPos(x, 2, 1), Blocks.AIR);
                    trains[1].discard();
                    MinecartChest stray = helper.spawn(EntityType.CHEST_MINECART, new Vec3(9.5, 2.0625, 2.5));
                    stray.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
                    com.trtr.haulage.Brakes.fit(stray, new ItemStack(HaulageModule.BRAKE_GEAR.get()));
                    stray.setDeltaMovement(0.3, 0, 0);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    MinecartChest stray = level.getEntitiesOfClass(MinecartChest.class, new AABB(helper.absolutePos(new BlockPos(9, 2, 2))).inflate(1)).getFirst();
                    helper.assertTrue(Math.abs(helper.relativeVec(stray.position()).x - 9.5) < 0.1, "a braked cart does not run away: " + helper.relativeVec(stray.position()));
                    helper.assertTrue(!helper.getBlockState(east).getValue(clear) && sections.tell(level, helper.absolutePos(east)).toString().contains("token.stray"),
                            "and with it standing there the section is shut, though the staff hangs at this end");
                    trains[2] = engine(helper, driver, 1, 2, -90, "Third");
                    driver.startRiding(trains[2], true);
                    trains[2].setRegulator(1);
                })
                .thenWaitUntil(() -> helper.assertTrue(sections.tell(level, helper.absolutePos(east)).stream().anyMatch(line -> line.toString().contains("token.trespasser")),
                        "the staff is at the far end, and he drives in without it: " + sections.tell(level, helper.absolutePos(east)) + helper.relativeVec(trains[2].position())))
                .thenWaitUntil(() -> {
                    MinecartChest stray = level.getEntitiesOfClass(MinecartChest.class, new AABB(helper.absolutePos(new BlockPos(9, 2, 2))).inflate(5)).getFirst();
                    helper.assertTrue(Math.abs(helper.relativeVec(stray.position()).z - 2.5) > 1, "he runs into the cart left on the line and throws it off: " + helper.relativeVec(stray.position()));
                    helper.assertTrue(stray.countItem(Items.IRON_INGOT) == 5 && trains[2].speed() == 0, "nothing is lost, and the engine is stopped dead");
                })
                .thenExecute(() -> {
                    trains[2].discard();
                    for (BlockPos post : new BlockPos[] {west, east}) helper.setBlock(post, Blocks.AIR);
                    helper.assertTrue(sections.of(helper.absolutePos(west)) == null && sections.of(helper.absolutePos(east)) == null, "No posts, no section");
                }).thenSucceed();
    }

    private static void rail(GameTestHelper helper, int x, int y, int z, RailShape shape) {
        helper.setBlock(new BlockPos(x, y, z), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape));
    }

    private static void use(ServerPlayer player, Entity target, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        target.interact(player, InteractionHand.MAIN_HAND);
    }
}

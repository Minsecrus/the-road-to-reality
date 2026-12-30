package com.trtr;

import com.trtr.haulage.BackBasketItem;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 运输：背篓、牛车（docs/018“运输的实现状态”）。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HaulageGameTests {
    /** 牵牛套车、存盘读回、赶车走一段、漏斗卸货、打掉掉货，煤的总数不变；背着的背篓收下背包装不下的。 */
    @GameTest(template = "empty", batch = "haulage_cart", timeoutTicks = 400)
    public static void anOxPullsALoadedCartAndNothingIsLost(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) helper.setBlock(new BlockPos(x, 0, z), SettlerModule.STONE_SLAB_ROAD.get());
        }
        ServerPlayer driver = TestPlayers.mock(helper);
        Vec3 start = helper.absoluteVec(new Vec3(1.5, 1, 4.5));
        driver.moveTo(start.x, start.y, start.z, -90, 0);

        driver.setItemSlot(EquipmentSlot.CHEST, new ItemStack(HaulageModule.BACK_BASKET.get()));
        for (int slot = 0; slot < 36; slot++) driver.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        ItemEntity dropped = new ItemEntity(helper.getLevel(), start.x, start.y, start.z, new ItemStack(Items.COAL, 5));
        dropped.setNoPickUpDelay();
        dropped.playerTouch(driver);
        helper.assertTrue(dropped.isRemoved() && BackBasketItem.contents(driver.getItemBySlot(EquipmentSlot.CHEST)).getFirst().getCount() == 5,
                "a full player's worn basket takes the pickup");
        driver.getInventory().clearContent();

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
}

package com.trtr.haulage;

import com.trtr.TRTR;
import com.trtr.component.Weights;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.process.HaulageRules;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 背篓和独轮车里的货有多重，人就走多慢；以及背包满了时捡进背篓。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class HaulageEvents {
    private static final ResourceLocation BURDEN = HaulageModule.id("back_basket");
    private static final ResourceLocation BARROW = HaulageModule.id("wheelbarrow");

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().tickCount % 10 == 0 && event.getEntity() instanceof ServerPlayer player) weigh(player);
    }

    public static void weigh(Player player) {
        slow(player, BURDEN, 1 / (1 + HaulageRules.BASKET_SLOWDOWN * BackBasketItem.burden(player)));
        double barrow = Math.max(barrowKg(player.getMainHandItem()), barrowKg(player.getOffhandItem()));
        slow(player, BARROW, HaulageRules.barrowPace(barrow));
    }

    /** 手里这件是独轮车的话，车上的货多重。 */
    private static double barrowKg(ItemStack held) {
        return !held.is(MineWorksModule.WHEELBARROW_ITEM.get()) ? 0
                : held.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().mapToDouble(Weights::kg).sum();
    }

    private static void slow(Player player, ResourceLocation why, double pace) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double amount = pace - 1;
        AttributeModifier current = speed.getModifier(why);
        if ((current == null ? 0 : current.amount()) == amount) return;
        speed.removeModifier(why);
        if (amount != 0) speed.addTransientModifier(new AttributeModifier(why, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        Player player = event.getPlayer();
        ItemEntity entity = event.getItemEntity();
        if (player.level().isClientSide() || event.canPickup() == TriState.FALSE || entity.hasPickUpDelay()
                || entity.getTarget() != null && !entity.getTarget().equals(player.getUUID())) {
            return;
        }
        ItemStack stack = entity.getItem();
        if (player.getInventory().getFreeSlot() >= 0 || player.getInventory().getSlotWithRemainingSpace(stack) >= 0) return;
        ItemStack basket = BackBasketItem.worn(player);
        if (basket.isEmpty()) return;
        int before = stack.getCount();
        ItemStack left = BackBasketItem.insert(basket, stack);
        if (left.getCount() == before) return;
        player.take(entity, before - left.getCount());
        if (left.isEmpty()) {
            event.setCanPickup(TriState.FALSE);
            entity.discard();
        } else {
            entity.setItem(left.copy());
        }
    }

    private HaulageEvents() {}
}

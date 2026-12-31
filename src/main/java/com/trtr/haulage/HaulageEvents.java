package com.trtr.haulage;

import com.trtr.TRTR;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 背篓的重量，以及背包满了时捡进背篓。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class HaulageEvents {
    private static final ResourceLocation BURDEN = HaulageModule.id("back_basket");
    /** 背篓里每占一格慢这么多；装满九格是 4.5%。 */
    private static final double SLOWDOWN = 1.0 / 200;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().tickCount % 10 == 0 && event.getEntity() instanceof ServerPlayer player) weigh(player);
    }

    public static void weigh(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double amount = -Math.min(0.6, SLOWDOWN * BackBasketItem.burden(player));
        AttributeModifier current = speed.getModifier(BURDEN);
        if ((current == null ? 0 : current.amount()) == amount) return;
        speed.removeModifier(BURDEN);
        if (amount != 0) speed.addTransientModifier(new AttributeModifier(BURDEN, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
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

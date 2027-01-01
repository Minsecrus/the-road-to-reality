package com.trtr.forge;

import com.trtr.TRTR;
import com.trtr.component.Compositions;
import com.trtr.haulage.Carried;
import com.trtr.life.Protection;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 烫手的东西，铁坯、钢条、铜铸件、渣、生铁都是一条规矩：离了火自己凉（{@link ForgeComponents.Temperature}）；光手拿不起来，
 * 掉在地上等它凉，或者用火钳夹、戴手套；扔进水里当场就凉。揣在身上的每秒烫一下。凉透了摘掉温度，和同样的归到一摞。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class HotItems {
    private static final int SECOND = 20;

    /** 这件东西他现在拿不得。工人借假玩家的手干活，烫不烫他们另有规矩（settler.HotHands）。 */
    public static boolean scalds(Player player, ItemStack stack) {
        if (player.hasInfiniteMaterials() || player instanceof net.neoforged.neoforge.common.util.FakePlayer || !stack.has(ForgeComponents.TEMPERATURE.get())) return false;
        double temperature = Workpieces.temperature(stack, player.level().getGameTime());
        return Workpieces.tooHotToTouch(temperature) && !Protection.canHandle(player, temperature);
    }

    /** 凉得能拿了就摘掉温度，好和同样的归到一摞；摘掉了返回 true。 */
    public static boolean settle(ItemStack stack, long gameTime) {
        if (!stack.has(ForgeComponents.TEMPERATURE.get()) || Workpieces.tooHotToTouch(Workpieces.temperature(stack, gameTime))) return false;
        stack.remove(ForgeComponents.TEMPERATURE.get());
        return true;
    }

    /** 手里有空着的火钳就夹走一件；夹走了返回 true，stack 少一件。 */
    public static boolean grip(Player player, ItemStack stack) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack tongs = player.getItemInHand(hand);
            if (!TongsItem.isTongs(tongs) || !TongsItem.held(tongs).isEmpty()) continue;
            if (!TongsItem.grab(tongs, player, hand, stack.copyWithCount(1), player.level().getGameTime())) return false;
            stack.shrink(1);
            return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        ItemStack stack = event.getItemEntity().getItem();
        Player player = event.getPlayer();
        if (!scalds(player, stack)) return;
        event.setCanPickup(TriState.FALSE);
        if (!event.getItemEntity().hasPickUpDelay() && grip(player, stack)) {
            player.containerMenu.broadcastChanges();
            if (stack.isEmpty()) event.getItemEntity().discard();
            return;
        }
        if (player.tickCount % SECOND == 0) player.displayClientMessage(Component.translatable("message.trtr.forge.too_hot"), true);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % SECOND != 0) return;
        Inventory inventory = player.getInventory();
        Container carried = Carried.of(player); // 前面的格子就是物品栏，后面是背包里的
        boolean burnt = false;
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (!stack.has(ForgeComponents.TEMPERATURE.get())) continue;
            if (settle(stack, player.level().getGameTime())) {
                if (slot < inventory.getContainerSize()) gather(inventory, slot);
                else carried.setChanged();
            } else {
                burnt |= scalds(player, stack);
            }
        }
        if (burnt) {
            player.hurt(player.level().damageSources().hotFloor(), 1.0F);
            player.displayClientMessage(Component.translatable("message.trtr.forge.burnt_hands"), true);
        }
    }

    /** 刚凉透的这一格并进身上同样的一摞；正拿在手里的不动。 */
    private static void gather(Inventory inventory, int slot) {
        ItemStack stack = inventory.getItem(slot);
        if (slot == inventory.selected || slot >= inventory.items.size()) return;
        for (int other = 0; other < inventory.items.size() && !stack.isEmpty(); other++) {
            ItemStack pile = inventory.getItem(other);
            if (other == slot || !ItemStack.isSameItemSameComponents(pile, stack)) continue;
            int moved = Math.min(stack.getCount(), pile.getMaxStackSize() - pile.getCount());
            pile.grow(moved);
            stack.shrink(moved);
        }
    }

    /** 掉进水里：嗤的一声凉透。铁件照淬火算（钢会硬，也可能淬裂），别的金属和渣不怕。 */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity dropped) || dropped.tickCount % 10 != 0 || !dropped.isInWater()
                || !(dropped.level() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = dropped.getItem();
        if (!stack.has(ForgeComponents.TEMPERATURE.get())) return;
        boolean hot = Workpieces.tooHotToTouch(Workpieces.temperature(stack, level.getGameTime()));
        ItemStack cooled = Workpieces.isPiece(stack) && !Compositions.of(stack).isEmpty()
                ? Workpieces.quench(stack, TongsItem.mediumOfWater(level, dropped.blockPosition()), level.getGameTime(), level.getRandom()).stack()
                : stack.copy();
        cooled.remove(ForgeComponents.TEMPERATURE.get());
        dropped.setItem(cooled);
        if (hot) {
            dropped.playSound(SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.4F);
            level.sendParticles(ParticleTypes.CLOUD, dropped.getX(), dropped.getY() + 0.3, dropped.getZ(), 6, 0.2, 0.1, 0.2, 0.02);
        }
    }

    private HotItems() {}
}

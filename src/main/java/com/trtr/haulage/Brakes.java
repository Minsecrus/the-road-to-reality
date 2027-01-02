package com.trtr.haulage;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.process.HaulageRules;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.BaseRailBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 矿车的闸（docs/018 铁路）：四块硬木闸瓦，连着一根拉杆。装上它的矿车挂在列车里，机车一关汽门就一起刹；没挂着、或者半路断开了的，
 * 自己抱死停在原地，上坡也溜不走。闸瓦越刹越薄，磨光了就刹不住，要换。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Brakes {
    private static final String WEAR = "trtr_brake_wear";
    private static final String PARKED = "trtr_brake_on";

    public static boolean fitted(AbstractMinecart cart) {
        return cart.getPersistentData().contains(WEAR);
    }

    /** 磨掉了几成，0 是新的，1 是磨光了。 */
    public static double wear(AbstractMinecart cart) {
        return cart.getPersistentData().getDouble(WEAR);
    }

    /** 这辆车的闸此刻抱得住多大的力，按顶多少吨的黏着算。 */
    static double grip(AbstractMinecart cart, double tonnes) {
        return fitted(cart) && wear(cart) < 1 ? HaulageRules.SHOES * tonnes : 0;
    }

    /** 这副闸瓦磨掉了 joules 焦的动能。 */
    static void rub(AbstractMinecart cart, double joules) {
        CompoundTag data = cart.getPersistentData();
        data.putDouble(WEAR, Math.min(1, data.getDouble(WEAR) + HaulageRules.shoeWear(joules)));
    }

    /** 抱死停着，或者松开。没有闸的不管。 */
    static void park(AbstractMinecart cart, boolean on) {
        if (on && fitted(cart)) cart.getPersistentData().putBoolean(PARKED, true);
        else cart.getPersistentData().remove(PARKED);
    }

    public static void fit(AbstractMinecart cart, ItemStack gear) {
        cart.getPersistentData().putDouble(WEAR, gear.getDamageValue() / (double) gear.getMaxDamage());
        park(cart, true);
    }

    private static ItemStack gear(AbstractMinecart cart) {
        ItemStack gear = new ItemStack(HaulageModule.BRAKE_GEAR.get());
        gear.setDamageValue((int) Math.min(gear.getMaxDamage() - 1, Math.round(wear(cart) * gear.getMaxDamage())));
        return gear;
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getItemStack().is(HaulageModule.BRAKE_GEAR.get()) || !(event.getTarget() instanceof AbstractMinecart cart) || cart instanceof Locomotive) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (event.getLevel().isClientSide()) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack(), old = fitted(cart) ? gear(cart) : ItemStack.EMPTY;
        boolean left = fitted(cart) && wear(cart) < 1; // worn right through there is nothing of the old set to give back
        if (!old.isEmpty() && old.getDamageValue() <= held.getDamageValue()) {
            player.displayClientMessage(Component.translatable("message.trtr.brake.fitted"), true);
            return;
        }
        fit(cart, held);
        held.consume(1, player);
        if (left) Carried.give(player, old);
        cart.playSound(SoundEvents.SMITHING_TABLE_USE, 0.6F, 0.9F);
        player.displayClientMessage(Component.translatable("message.trtr.brake.done"), true);
    }

    /** 抱死的车停在原地：推它、坡上都不动。 */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractMinecart cart) || cart.level().isClientSide() || !cart.getPersistentData().getBoolean(PARKED)) return;
        if (wear(cart) < 1 && BaseRailBlock.isRail(cart.level(), cart.getCurrentRailPosition())) cart.setDeltaMovement(0, cart.getDeltaMovement().y, 0);
    }

    /** 车拆了，闸还在。 */
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractMinecart cart) || !fitted(cart)) return;
        Entity.RemovalReason why = cart.getRemovalReason();
        if (why == Entity.RemovalReason.KILLED && wear(cart) < 1) cart.spawnAtLocation(gear(cart));
    }

    /** 闸具：一套四块闸瓦和拉杆，耐久就是还剩多厚。 */
    public static final class Gear extends Item {
        public Gear(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.trtr.brake_gear").withStyle(ChatFormatting.GRAY));
        }
    }

    private Brakes() {}
}

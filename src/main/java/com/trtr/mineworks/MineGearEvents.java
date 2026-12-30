package com.trtr.mineworks;

import java.util.UUID;

import com.trtr.TRTR;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 马拉矿车（docs/019 提升与运输：巷道里后期马拉）。牵着牛马，拿拴绳右键一辆矿车：牲口套上这辆车，
 * 此后它走到哪车跟到哪（车离它两格半以外就沿轨道被拉过去）。再右键一次解开；离开 12 格也自己脱钩。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class MineGearEvents {
    public static final String HAULS = "trtr_hauls";
    public static final double SLACK = 2.5;
    public static final double BREAK_AWAY = 12;
    /** 马拉的车速：木轨的上限（0.2 格/刻）以内。 */
    public static final double PULL = 0.2;

    public static boolean draught(Entity entity) {
        return entity instanceof AbstractHorse || entity instanceof Cow;
    }

    /** 把牲口套到车上；cart 为 null 是解开。 */
    public static void hitch(Mob animal, AbstractMinecart cart) {
        if (cart == null) animal.getPersistentData().remove(HAULS);
        else animal.getPersistentData().putUUID(HAULS, cart.getUUID());
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractMinecart cart) || !event.getItemStack().is(Items.LEAD)) return;
        Player player = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        Mob animal = null;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, cart.getBoundingBox().inflate(8), MineGearEvents::draught)) {
            if (mob.getPersistentData().hasUUID(HAULS) && mob.getPersistentData().getUUID(HAULS).equals(cart.getUUID())) {
                hitch(mob, null);
                player.displayClientMessage(Component.translatable("message.trtr.haulage_unhitched"), true);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
            if (mob.isLeashed() && mob.getLeashHolder() == player) animal = mob;
        }
        if (animal != null) {
            hitch(animal, cart);
            player.displayClientMessage(Component.translatable("message.trtr.haulage_hitched", animal.getName()), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.haulage_no_animal"), true);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.tickCount % 5 != 0 || !(entity instanceof Mob animal) || !draught(animal)
                || !(entity.level() instanceof ServerLevel level) || !animal.getPersistentData().hasUUID(HAULS)) {
            return;
        }
        UUID id = animal.getPersistentData().getUUID(HAULS);
        if (!(level.getEntity(id) instanceof AbstractMinecart cart) || cart.distanceTo(animal) > BREAK_AWAY) {
            hitch(animal, null);
            return;
        }
        pull(animal, cart);
    }

    /** 车离牲口超过两格半就朝它拉一把。返回是否拉了。 */
    public static boolean pull(Mob animal, AbstractMinecart cart) {
        Vec3 gap = animal.position().subtract(cart.position()).multiply(1, 0, 1);
        if (gap.length() <= SLACK) return false;
        Vec3 push = gap.normalize().scale(PULL);
        cart.setDeltaMovement(push.x, cart.getDeltaMovement().y, push.z);
        cart.hurtMarked = true;
        return true;
    }

    private MineGearEvents() {}
}

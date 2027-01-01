package com.trtr.mineworks;

import java.util.UUID;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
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

    private static final String ROPE_X = "trtr_rope_x", ROPE_Z = "trtr_rope_z", ROPE_UNTIL = "trtr_rope_until";
    /** 坡上的车每刻自己往下溜快这么多（原版矿车的斜坡加速度），绳子先把它抵住。 */
    private static final double SLIDES = 0.0078125;

    /** 绞车的绳子拴着这辆车，往 way 那边每秒走 speed 米；零是棘爪卡着不动。管到下一秒，绞车每秒续一次。 */
    public static void rope(AbstractMinecart cart, net.minecraft.core.Direction way, double speed) {
        net.minecraft.nbt.CompoundTag data = cart.getPersistentData();
        data.putDouble(ROPE_X, way.getStepX() * speed / 20);
        data.putDouble(ROPE_Z, way.getStepZ() * speed / 20);
        data.putLong(ROPE_UNTIL, cart.level().getGameTime() + 21);
    }

    @SubscribeEvent
    public static void onCartTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractMinecart cart) || cart.level().isClientSide() || !cart.getPersistentData().contains(ROPE_UNTIL)) return;
        net.minecraft.nbt.CompoundTag data = cart.getPersistentData();
        if (cart.level().getGameTime() > data.getLong(ROPE_UNTIL)) {
            data.remove(ROPE_X);
            data.remove(ROPE_Z);
            data.remove(ROPE_UNTIL);
            return;
        }
        double x = data.getDouble(ROPE_X), z = data.getDouble(ROPE_Z);
        BlockPos at = cart.blockPosition();
        net.minecraft.world.level.block.state.BlockState rail = cart.level().getBlockState(at);
        if (!net.minecraft.world.level.block.BaseRailBlock.isRail(rail)) rail = cart.level().getBlockState(at = at.below());
        if (!(rail.getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock track)) return;
        net.minecraft.world.level.block.state.properties.RailShape shape = track.getRailDirection(rail, cart.level(), at, cart);
        if (shape.isAscending()) {
            double level = Math.sqrt(0.5); // along a slope of forty-five degrees
            x *= level;
            z *= level;
            switch (shape) {
                case ASCENDING_EAST -> x += SLIDES;
                case ASCENDING_WEST -> x -= SLIDES;
                case ASCENDING_NORTH -> z -= SLIDES;
                default -> z += SLIDES;
            }
        }
        cart.setDeltaMovement(x, cart.getDeltaMovement().y, z);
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

package com.trtr.settler;

import com.trtr.TRTR;
import com.trtr.process.RoadRules;
import com.trtr.process.Way;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 去邻镇的路是走出来的：玩家从聚落走到（骑马、开车、坐矿车、划船都行）邻镇，或者从邻镇走回来，一路上每一段脚下是什么路面、
 * 绕了多远都记下来，走到了就是聚落的商路（{@link Way}）。车夫、行商以后走的就是这一条，花的时间和运费都按它算。
 * 修好了路，自己从头到尾再走一遍，账上才换成新的路。
 *
 * <p>飞过去、传送过去的不算，中途换了世界也不算。走到一半退出游戏，回来接着走。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Ways {
    private static final String KEY = "trtr_way";
    /** 一秒里最快的车也走不出这么多格：再远就是传送。 */
    private static final double LEAP = 48;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && player.tickCount % 20 == 0) {
            step(player.serverLevel(), player);
        }
    }

    /** 走了一秒。平时每秒对每个玩家调一次；测试直接调用。 */
    public static void step(ServerLevel level, Player player) {
        SettlementData data = SettlementData.get(level);
        if (data.towns().isEmpty()) return;
        CompoundTag trip = player.getPersistentData().getCompound(KEY);
        Settlement home = data.at(player.blockPosition());
        Town town = home == null ? Towns.at(level, player.blockPosition()) : null;
        boolean setOut = trip.contains("from_town");
        if (home != null || town != null) {
            if (setOut && trip.getString("world").equals(world(level))) arrive(level, data, player, trip, home, town);
            trip = new CompoundTag();
            trip.putBoolean("from_town", town != null);
            trip.putInt("id", town != null ? town.id() : home.id());
            trip.putString("world", world(level));
        } else if (!setOut) {
            return;
        } else if (!tread(level, player, trip)) {
            player.getPersistentData().remove(KEY);
            return;
        }
        trip.putDouble("x", player.getX());
        trip.putDouble("z", player.getZ());
        player.getPersistentData().put(KEY, trip);
    }

    private static String world(ServerLevel level) {
        return level.dimension().location().toString();
    }

    /** 记下这一秒走过的一段；不是一步步走的返回 false。 */
    private static boolean tread(ServerLevel level, Player player, CompoundTag trip) {
        double metres = Math.hypot(player.getX() - trip.getDouble("x"), player.getZ() - trip.getDouble("z"));
        if (metres > LEAP || player.isFallFlying() || player.getAbilities().flying || !trip.getString("world").equals(world(level))) return false;
        String under = under(level, player);
        trip.putDouble(under, trip.getDouble(under) + metres);
        return true;
    }

    private static String under(ServerLevel level, Player player) {
        Entity ride = player.getRootVehicle();
        if (ride instanceof AbstractMinecart) return "rail";
        if (ride instanceof Boat || ride.isInWater()) return "water";
        BlockPos at = ride.blockPosition();
        RoadRules.Surface surface = Facilities.ground(level, at);
        // Jumping along a road is still walking on it.
        for (int down = 1; down <= 2 && surface == RoadRules.Surface.NONE; down++) surface = Facilities.surface(level.getBlockState(at.below(down)));
        return switch (surface) {
            case NONE -> "wild";
            case EARTH -> "earth";
            case GRAVEL -> "gravel";
            case PAVED -> "paved";
        };
    }

    /** 走到了一头：是从另一头走来的，这条路就通了。 */
    private static void arrive(ServerLevel level, SettlementData data, Player player, CompoundTag trip, Settlement home, Town town) {
        boolean fromTown = trip.getBoolean("from_town");
        Settlement settlement = fromTown ? home : data.byId(trip.getInt("id"));
        Town there = !fromTown ? town : data.towns().stream().filter(each -> each.id() == trip.getInt("id")).findFirst().orElse(null);
        if (fromTown == (town != null) || settlement == null || there == null) return;
        Way way = new Way(trip.getDouble("wild"), trip.getDouble("earth"), trip.getDouble("gravel"), trip.getDouble("paved"),
                trip.getDouble("rail"), trip.getDouble("water"));
        settlement.walked(there, way);
        Towns.bringNews(level, settlement, there);
        Towns.hear(level, settlement, there, Integer.MAX_VALUE);
        if (settlement.canManage(player)) Mastery.grant(level, settlement.owner(), (way.navigable() ? Professions.BOATMAN : Professions.CARTER).id());
        player.displayClientMessage(Component.translatable(way.navigable() ? "message.trtr.way_by_water" : "message.trtr.way_by_land",
                Towns.name(there), Math.round(way.length()), Math.round(way.land() <= 0 ? 0 : 100 * (way.earth() + way.gravel() + way.paved()) / way.land())), false);
    }

    private Ways() {}
}

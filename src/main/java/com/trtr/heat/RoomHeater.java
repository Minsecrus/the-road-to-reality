package com.trtr.heat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** 往屋里散热的东西（暖气片、散热管）。屋子暖不暖、居民省了多少柴、架子上的东西干得快不快，都问它。方块实体实现它。 */
public interface RoomHeater {
    BlockPos getBlockPos();

    /** 此刻往屋里散多少，W。 */
    double watts();

    /** 上次来问以后一共散了多少，J；问过就清零。 */
    double collect();

    Map<ServerLevel, Set<RoomHeater>> ALL = new WeakHashMap<>();

    static void join(ServerLevel level, RoomHeater heater) {
        ALL.computeIfAbsent(level, key -> new HashSet<>()).add(heater);
        com.trtr.life.Greenhouses.join(level, heater.getBlockPos());
    }

    static void leave(ServerLevel level, RoomHeater heater) {
        Set<RoomHeater> known = ALL.get(level);
        if (known != null) known.remove(heater);
        com.trtr.life.Greenhouses.leave(level, heater.getBlockPos());
    }

    /** center 周围方圆 radius 格里加载着的。 */
    static List<RoomHeater> around(ServerLevel level, BlockPos center, int radius) {
        List<RoomHeater> found = new ArrayList<>();
        for (RoomHeater each : ALL.getOrDefault(level, Set.of())) {
            BlockPos at = each.getBlockPos();
            if (Math.abs(at.getX() - center.getX()) <= radius && Math.abs(at.getZ() - center.getZ()) <= radius && level.isLoaded(at)) found.add(each);
        }
        return found;
    }
}

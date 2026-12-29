package com.trtr.compat.journeymap;

import com.trtr.process.SiteKinds;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.common.waypoint.Waypoint;
import journeymap.api.v2.common.waypoint.WaypointFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * JourneyMap 接入（仅客户端）：用 JourneyMap API v2 建持久路径点。
 * API 对象由 {@link TrtrJourneyMapPlugin} 在 JourneyMap 初始化时交过来。只有在装了 journeymap 时才会加载本类。
 */
public final class JourneyMapWaypoints {
    static volatile IClientAPI api;

    public static boolean ready() {
        return api != null;
    }

    public static void add(BlockPos pos, String label, String kind, ResourceKey<Level> dimension) {
        IClientAPI client = api;
        if (client == null) return;
        for (Waypoint existing : client.getWaypoints("trtr")) {
            if (label.equals(existing.getName()) && pos.equals(existing.getBlockPos())) return;
        }
        Waypoint waypoint = WaypointFactory.createWaypoint("trtr", pos, label, dimension, true);
        waypoint.setColor(SiteKinds.color(kind));
        client.addWaypoint("trtr", waypoint);
    }

    private JourneyMapWaypoints() {}
}

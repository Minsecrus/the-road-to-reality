package com.trtr.compat.xaero;

import java.io.IOException;

import com.trtr.process.SiteKinds;
import net.minecraft.core.BlockPos;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

/**
 * Xaero's Minimap 接入（仅客户端）：把地点加进当前世界、当前路径点组并存盘。Xaero's World Map 显示的就是小地图的路径点。
 * Xaero 没有公开 API，这里用的是它的内部类（对照 xaerominimap-neoforge-1.21.1-26.6.0 核对过）；
 * 调用方接住一切 Throwable，版本不合时只是不加标记。只有在装了 xaerominimap 时才会加载本类。
 */
public final class XaeroWaypoints {
    public static void add(BlockPos pos, String label, String kind) throws IOException {
        MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
        if (session == null) return;
        MinimapWorld world = session.getWorldManager().getCurrentWorld();
        if (world == null) return;
        WaypointSet set = world.getCurrentWaypointSet();
        if (set == null) return;
        for (Waypoint existing : set.getWaypoints()) {
            if (existing.getX() == pos.getX() && existing.getY() == pos.getY() && existing.getZ() == pos.getZ()
                    && label.equals(existing.getName())) {
                return;
            }
        }
        set.add(new Waypoint(pos.getX(), pos.getY(), pos.getZ(), label, SiteKinds.symbol(kind), color(kind), WaypointPurpose.NORMAL));
        session.getWorldManagerIO().saveWorld(world);
    }

    private static WaypointColor color(String kind) {
        return switch (SiteKinds.normalize(kind)) {
            case SiteKinds.ORE_SITE -> WaypointColor.DARK_GREEN;
            case SiteKinds.SETTLEMENT -> WaypointColor.GOLD;
            case SiteKinds.FURNACE -> WaypointColor.RED;
            default -> WaypointColor.WHITE;
        };
    }

    private XaeroWaypoints() {}
}

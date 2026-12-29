package com.trtr.compat.api;

import com.trtr.process.SiteKinds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** 笔记本等模块的入口：记下一个地点，装了地图模组的玩家会在地图上看到它。 */
public final class Sites {
    public static final String ORE_SITE = SiteKinds.ORE_SITE;
    public static final String SETTLEMENT = SiteKinds.SETTLEMENT;
    public static final String FURNACE = SiteKinds.FURNACE;

    /** 标记一个地点，名字用种类名加坐标。 */
    public static void mark(ServerPlayer player, BlockPos pos, String kind) {
        mark(player, pos, kind, "");
    }

    /** 标记一个地点并给出名字（如"孔雀石露头"）。 */
    public static void mark(ServerPlayer player, BlockPos pos, String kind, String label) {
        MapMarkers.add(player, pos.immutable(), label, SiteKinds.normalize(kind));
    }

    private Sites() {}
}

package com.trtr.compat.api;

import java.util.Objects;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * 地图标记接缝（docs/022 四 笔记本"矿点"）：在玩家的地图模组里加一个路径点。
 * 默认什么也不做；调用方不需要知道装了哪个地图模组。入口见 {@link Sites}。
 */
public final class MapMarkers {
    public interface Service {
        /**
         * @param label 标记名；空串表示用种类名加坐标
         * @param kind  种类，见 com.trtr.process.SiteKinds
         */
        void add(ServerPlayer player, BlockPos pos, String label, String kind);

        default String name() {
            return "none";
        }
    }

    public static final Service NONE = (player, pos, label, kind) -> { };

    private static volatile Service service = NONE;

    public static void add(ServerPlayer player, BlockPos pos, String label, String kind) {
        service.add(player, pos, label == null ? "" : label, kind);
    }

    public static Service get() {
        return service;
    }

    public static void set(Service replacement) {
        service = Objects.requireNonNull(replacement);
    }

    private MapMarkers() {}
}

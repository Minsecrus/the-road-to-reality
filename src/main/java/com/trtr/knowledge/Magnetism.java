package com.trtr.knowledge;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * 磁石与罗盘的接口（docs/022：磁铁矿方位；钢的失磁点）。本模块只给出接口，没有物品：
 * 矿床模块登记"附近哪里有磁铁矿"，罗盘物品（届时由矿床或铁模块做）来这里问。
 */
public final class Magnetism {
    /** 钢的失磁点（居里点），K。烧到这个温度以上磁石不再吸它，正是淬火的火候。 */
    public static final double CURIE_POINT_K = 1043;

    public interface Source {
        /** from 周围 radius 格内最近的磁性矿体；没有返回空。 */
        Optional<BlockPos> nearest(ServerLevel level, BlockPos from, int radius);
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();

    public static void register(Source source) {
        SOURCES.add(source);
    }

    /** 各来源里离 from 最近的一处。 */
    public static Optional<BlockPos> nearest(ServerLevel level, BlockPos from, int radius) {
        BlockPos best = null;
        for (Source source : SOURCES) {
            Optional<BlockPos> found = source.nearest(level, from, radius);
            if (found.isPresent() && (best == null || found.get().distSqr(from) < best.distSqr(from))) {
                best = found.get();
            }
        }
        return Optional.ofNullable(best);
    }

    /** 磁石还吸不吸这块钢。 */
    public static boolean attracts(double temperatureK) {
        return temperatureK < CURIE_POINT_K;
    }

    private Magnetism() {}
}

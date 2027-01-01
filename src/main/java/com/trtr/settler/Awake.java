package com.trtr.settler;

import java.util.Comparator;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * 人只在运转着的区块里走动。踏进停着的区块，他就站在那里不动，直到有玩家来；所以停着的地方当作墙（{@link SettlerNavigation}），
 * 那边的活不去做，那边的仓库当作没有。
 */
final class Awake {
    /** 这里的实体动得了。 */
    static boolean at(ServerLevel level, BlockPos pos) {
        return level.isPositionEntityTicking(pos);
    }

    /** 从 from 到 to 有一串挨着的、都在运转的区块。只看区块，不看路通不通。 */
    static boolean joined(ServerLevel level, BlockPos from, BlockPos to) {
        ChunkPos start = new ChunkPos(from), goal = new ChunkPos(to);
        if (!at(level, to)) return false;
        // Nearest to the goal first: over open ground that is a straight line, and a gap is found out after going round one side of it.
        PriorityQueue<ChunkPos> open = new PriorityQueue<>(Comparator.comparingInt(goal::getChessboardDistance));
        Set<ChunkPos> seen = new HashSet<>();
        open.add(start);
        seen.add(start);
        while (!open.isEmpty()) {
            ChunkPos chunk = open.poll();
            if (chunk.equals(goal)) return true;
            for (int side = 0; side < 4; side++) {
                ChunkPos next = new ChunkPos(chunk.x + (side == 0 ? 1 : side == 1 ? -1 : 0), chunk.z + (side == 2 ? 1 : side == 3 ? -1 : 0));
                if (seen.add(next) && at(level, next.getWorldPosition())) open.add(next);
            }
        }
        return false;
    }

    private Awake() {}
}

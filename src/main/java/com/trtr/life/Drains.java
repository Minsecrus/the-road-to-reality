package com.trtr.life;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 一块地的水从哪里来、漏下去的水往哪里走（docs/020 盐碱）。
 *
 * <p>渠水从田面上进来，沟在田面下头接着：{@link #RANGE} 格以内，低一格的地方有一条敞着的沟、一片比田低的水面，
 * 或者埋着通到外头的暗管，漏下去的水就走得掉。坡地、台田的边上本来就低，不用挖。
 */
public final class Drains {
    /** 渠水润得到、沟也吸得到这么远，和原版耕地找水一样。 */
    public static final int RANGE = 4;
    /** 暗管顺着找这么多节还没到头，就当它通不到外头。 */
    private static final int LONGEST = 4096;

    /** 一次结算里反复问的答案：暗管的每一节通到哪里。 */
    private final Map<BlockPos, BlockPos> ends = new HashMap<>();
    private final Level level;

    Drains(Level level) {
        this.level = level;
    }

    /** 浇这块地的那格水：河、渠、水坑，最近的一格；没有返回 null。 */
    BlockPos supply(BlockPos plot) {
        BlockPos best = null;
        for (BlockPos near : BlockPos.betweenClosed(plot.offset(-RANGE, 0, -RANGE), plot.offset(RANGE, 1, RANGE))) {
            if ((best == null || near.distSqr(plot) < best.distSqr(plot)) && level.isLoaded(near) && level.getFluidState(near).is(FluidTags.WATER)) {
                best = near.immutable();
            }
        }
        return best;
    }

    /** 漏下去的水从哪里走掉；走不掉返回 null。 */
    BlockPos outlet(BlockPos plot) {
        BlockPos best = null;
        for (BlockPos near : BlockPos.betweenClosed(plot.offset(-RANGE, -1, -RANGE), plot.offset(RANGE, -1, RANGE))) {
            if (best != null && near.distSqr(plot) >= best.distSqr(plot) || !level.isLoaded(near)) continue;
            BlockPos out = level.getBlockState(near).getBlock() instanceof DrainTileBlock ? end(near.immutable()) : ditch(near) ? near.immutable() : null;
            if (out != null) best = out;
        }
        return best;
    }

    /** 田面下头敞着的一格：空的沟，或者水面比田面低一格的水。灌到和田一样高的渠不算。 */
    private boolean ditch(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        boolean open = state.isAir() || state.getFluidState().is(FluidTags.WATER) || state.getCollisionShape(level, pos).isEmpty();
        return open && !level.getFluidState(pos.above()).is(FluidTags.WATER) && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    /** 这节暗管连着的那一路通到哪里：哪一节的旁边或者底下敞着，水就从那里出去。 */
    private BlockPos end(BlockPos tile) {
        if (ends.containsKey(tile)) return ends.get(tile);
        Set<BlockPos> line = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        line.add(tile);
        queue.add(tile);
        BlockPos out = null;
        while (!queue.isEmpty() && out == null && line.size() < LONGEST) {
            BlockPos here = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = here.relative(side);
                if (side == Direction.UP || line.contains(next) || !level.isLoaded(next)) continue;
                BlockState state = level.getBlockState(next);
                if (state.getBlock() instanceof DrainTileBlock) {
                    line.add(next);
                    queue.add(next);
                } else if (state.isAir() || state.getFluidState().is(FluidTags.WATER)) {
                    out = next;
                    break;
                }
            }
        }
        for (BlockPos each : line) ends.put(each, out);
        return out;
    }
}

package com.trtr.settler;

import java.util.function.BiPredicate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 各职业共用的动作：找最近的目标方块、挖掉一个方块并收下掉落物。 */
public final class Work {
    /**
     * 以 center 为中心、水平 radius 垂直 height 的范围里，离 from 最近的符合条件的方块。
     * 停着的区块跳过（{@link Awake}）。
     */
    @Nullable
    public static BlockPos nearest(ServerLevel level, BlockPos center, int radius, int height, BlockPos from,
            BiPredicate<BlockPos, BlockState> filter) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))) {
            double distance = pos.distSqr(from);
            if (distance < bestDistance && Awake.at(level, pos) && filter.test(pos, level.getBlockState(pos))) {
                bestDistance = distance;
                best = pos.immutable();
            }
        }
        return best;
    }

    /** 同上，找到的每一处，由近到远。 */
    static java.util.List<BlockPos> all(ServerLevel level, BlockPos center, int radius, int height, BlockPos from, BiPredicate<BlockPos, BlockState> filter) {
        return BlockPos.betweenClosedStream(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))
                .filter(pos -> Awake.at(level, pos) && filter.test(pos, level.getBlockState(pos))).map(BlockPos::immutable)
                .sorted(java.util.Comparator.comparingDouble(pos -> pos.distSqr(from))).toList();
    }

    /** 挖掉一个方块，掉落物（按方块自己的战利品表，空手）直接到工人身上。 */
    public static void harvest(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        // 熟作物和玩家收的一样结算：按肥力折产、耗地力。
        for (ItemStack drop : com.trtr.life.SoilEvents.settleHarvest(level, pos, state,
                Block.getDrops(state, level, pos, level.getBlockEntity(pos), worker, ItemStack.EMPTY))) {
            worker.carry(drop);
        }
        level.destroyBlock(pos, false, worker);
    }

    private Work() {}
}

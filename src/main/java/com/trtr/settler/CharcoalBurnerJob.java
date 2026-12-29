package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.FirewoodStackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 烧炭工（docs/021 职业表）：码堆、点火、封土、出炭，用的就是玩家的柴堆方块（docs/012）。
 * 柴堆码在柴堆场旗面朝方向的第二格。四份木柴和封堆的土都取自仓库；土不消耗，开堆时只揭顶上那块。
 * 点火不要火把（玩家的火把也不消耗）。
 */
public final class CharcoalBurnerJob extends Profession {
    public static final int FIREWOOD_PER_STACK = 4;
    private static final Direction[] COVER_ORDER = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST,
            Direction.WEST, Direction.DOWN};
    private static final Predicate<ItemStack> FIREWOOD = stack -> stack.is(TRTRItems.FIREWOOD.get());
    private static final Predicate<ItemStack> DIRT = stack -> stack.is(Items.DIRT);

    CharcoalBurnerJob() {
        super("charcoal_burner", 1);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.HEAP_FLAG.get());
    }

    /** 柴堆的位置：旗面朝方向的第二格（旗紧挨着柴堆的话那一面永远封不住）。 */
    public static BlockPos heapCell(BlockPos flag, BlockState flagState) {
        return flag.relative(flagState.getValue(FlagBlock.FACING), 2);
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos cell = heapCell(station, level.getBlockState(station));
        BlockState state = level.getBlockState(cell);
        if (state.is(TRTRBlocks.CHARCOAL_HEAP.get())) {
            BlockPos top = cell.above();
            if (level.getBlockState(top).is(Blocks.DIRT)) {
                return new Task(top, 20, () -> Work.harvest(worker, level, top));
            }
            return new Task(cell, 20, () -> Work.harvest(worker, level, cell));
        }
        if (state.getBlock() instanceof FirewoodStackBlock) {
            if (!state.getValue(FirewoodStackBlock.LIT)) {
                return new Task(cell, 20, () -> FirewoodStackBlock.ignite(level, cell, level.getBlockState(cell)));
            }
            for (Direction side : COVER_ORDER) {
                BlockPos cover = cell.relative(side);
                if (FirewoodStackBlock.covered(level, cell, side) || !level.getBlockState(cover).canBeReplaced()) continue;
                if (worker.carried(DIRT) > 0) {
                    return new Task(cover, 10, () -> cover(worker, level, cover));
                }
                return fetch(worker, level, DIRT, COVER_ORDER.length);
            }
            return null; // sealed and smouldering: wait
        }
        if (worker.carried(DIRT.or(FIREWOOD).negate()) > 0) {
            return deposit(worker, level, DIRT.or(FIREWOOD));
        }
        if (!state.canBeReplaced()) {
            return null;
        }
        if (worker.carried(FIREWOOD) >= FIREWOOD_PER_STACK) {
            return new Task(cell, 40, () -> stack(worker, level, cell));
        }
        return fetch(worker, level, FIREWOOD, FIREWOOD_PER_STACK - worker.carried(FIREWOOD));
    }

    private static void stack(SettlerEntity worker, ServerLevel level, BlockPos cell) {
        if (!level.getBlockState(cell).canBeReplaced() || worker.carried(FIREWOOD) < FIREWOOD_PER_STACK) return;
        for (int i = 0; i < FIREWOOD_PER_STACK; i++) {
            worker.takeCarried(FIREWOOD);
        }
        level.setBlock(cell, TRTRBlocks.FIREWOOD_STACK.get().defaultBlockState(), 3);
    }

    private static void cover(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).canBeReplaced() && !worker.takeCarried(DIRT).isEmpty()) {
            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 3);
        }
    }
}
